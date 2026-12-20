"""Защита от опасных действий.

ТЗ (раздел 7, 17, 25) требует жёстких запретов. Программный «предохранитель» надёжнее
человеческой дисциплины, поэтому КАЖДАЯ shell-команда проходит через CommandGuard.

Что запрещено всегда:
  * любое изменение Private DNS (settings put/delete global private_dns_*);
  * любые записи в settings без явного разрешения в конфиге;
  * VPNService/системный VPN/TUN (svc vpn, cmd connectivity vpn, tun-интерфейсы);
  * root/разблокировка/remount/setenforce;
  * удаление данных приложения (pm clear), удаление/отключение пакетов;
  * запись в iptables/ip route/netd resolver;
  * reboot/stop/start, fastboot, прошивка.

Часть действий (перезагрузка, отключение Wi-Fi) может быть НУЖНА по ТЗ, но только
с отдельным согласием пользователя: для них есть «квитанции» (consent), которые
выдаёт GUI после явного подтверждения. Без квитанции команда блокируется.
"""

from __future__ import annotations

import re
from dataclasses import dataclass
from typing import Iterable

from .errors import SafeStop


@dataclass(frozen=True)
class Rule:
    rule_id: str
    pattern: re.Pattern[str]
    reason: str
    needs_consent: str | None = None  # id квитанции, если действие допустимо с согласием


def _r(rule_id: str, pattern: str, reason: str, needs_consent: str | None = None) -> Rule:
    return Rule(rule_id, re.compile(pattern, re.IGNORECASE), reason, needs_consent)


RULES: tuple[Rule, ...] = (
    # --- Private DNS: абсолютный запрет, согласие невозможно -----------
    _r("pdns_write", r"\bsettings\s+(put|delete|reset)\b[^\n]*private_dns",
       "Изменение Private DNS запрещено ТЗ при любых обстоятельствах (раздел 7)."),
    _r("pdns_reset", r"\bcmd\s+netd\s+resolver\b|\bndc\s+resolver\b|\bresolver\s+setnetdns\b",
       "Подмена системного DNS/resolver запрещена ТЗ (раздел 7)."),
    _r("dns_route", r"\biptables\b[^\n]*\b(dns|53)\b|\bnft\b",
       "Перехват DNS через правила фаервола запрещён ТЗ (раздел 7)."),
    # --- любые записи в settings (по умолчанию) ------------------------
    _r("settings_write", r"\bsettings\s+(put|delete|reset)\b",
       "Запись в системные настройки по умолчанию запрещена: комплекс не должен менять "
       "постоянные настройки устройства.", needs_consent="settings_write"),
    # --- VPN / TUN -----------------------------------------------------
    _r("vpn", r"\bsvc\s+vpn\b|\bcmd\s+connectivity\s+vpn\b|\bam\s+start\b[^\n]*VpnService",
       "Включение системного VPN/VpnService запрещено без отдельного разрешения (раздел 8)."),
    _r("tun", r"\bip\s+link\s+(add|set)\b[^\n]*\b(tun|wg)\d*\b|\bip\s+tuntap\b",
       "Создание TUN/WireGuard-интерфейса запрещено без отдельного разрешения (раздел 8)."),
    # --- root / загрузчик ---------------------------------------------
    _r("root", r"\badb\s+root\b|\badb\s+unroot\b|\badb\s+remount\b|\badb\s+sideload\b"
                r"|(^|\s)su(\s+-c)?\s|\bmagisk\b|\bksud\b|\bapd\b\s",
       "Root/remount запрещены: ТЗ требует работать без root (раздел 25.12)."),
    _r("bootloader", r"\bfastboot\b|\boem\s+unlock\b|\bflashing\s+unlock\b|\bsetenforce\s+0\b",
       "Разблокировка загрузчика и смена SELinux запрещены (раздел 25.12)."),
    _r("mount_rw", r"\bmount\s+-o\s+rw|\bmount\s+-o\s+remount",
       "Перемонтирование системных разделов запрещено (раздел 25.12)."),
    # --- данные приложения --------------------------------------------
    _r("app_wipe", r"\bpm\s+clear\b|\bpm\s+uninstall\b|\bpm\s+disable\b|\bpm\s+disable-user\b"
                   r"|\bcmd\s+package\s+(uninstall|clear)\b",
       "Удаление данных/пакетов запрещено: откат не должен удалять данные приложения (раздел 17)."),
    _r("app_grant", r"\bpm\s+(grant|revoke)\b|\bappops\s+set\b",
       "Изменение разрешений/AppOps приложения по умолчанию запрещено (может изменить поведение).",
       needs_consent="app_permissions"),
    # --- сетевые переключатели ----------------------------------------
    _r("airplane", r"\bcmd\s+connectivity\s+airplane-mode\b|\bsvc\s+data\s+(disable|enable)\b",
       "Переключение авиарежима/мобильных данных не требуется и может оборвать диагностику.",
       needs_consent="airplane"),
    _r("wifi_off", r"\bsvc\s+wifi\s+(disable|enable)\b|\bcmd\s+wifi\s+set-wifi-enabled\b",
       "Отключение Wi-Fi обрывает ADB по Wi-Fi. Нужно отдельное согласие и готовность "
       "переподключиться (раздел 8, сценарий 11).", needs_consent="wifi_cycle"),
    _r("net_config", r"\bip\s+(route|addr|rule)\s+(add|del|replace|flush)\b|\bifconfig\s+\w+\s+(up|down)\b",
       "Изменение сетевой конфигурации устройства запрещено (раздел 7)."),
    # --- система -------------------------------------------------------
    _r("reboot", r"\breboot\b|\bshutdown\b|\bsvc\s+power\s+reboot\b",
       "Перезагрузка устройства выполняется только с явным согласием пользователя.",
       needs_consent="reboot"),
    _r("system_server", r"\bsetprop\s+(persist|ro)\.|\bcmd\s+deviceidle\b[^\n]*force",
       "Запись системных свойств и принудительный doze запрещены.",
       needs_consent="system_props"),
    _r("emulator_override", r"\bwm\s+(size|density)\s+\d",
       "Принудительная смена размера/плотности экрана меняет интерфейс устройства.",
       needs_consent="display_override"),
)


class CommandGuard:
    """Проверяет shell-команды перед выполнением."""

    def __init__(self, consents: Iterable[str] | None = None, strict: bool = True,
                 allow_settings_keys: Iterable[str] | None = None) -> None:
        self.consents = set(consents or ())
        self.strict = strict
        self.allow_settings_keys = tuple(allow_settings_keys or ())
        # журнал проверок (для отчёта: «какие команды блокировались»)
        self.blocked: list[dict[str, str]] = []

    def grant(self, consent_id: str) -> None:
        self.consents.add(consent_id)

    def revoke(self, consent_id: str) -> None:
        self.consents.discard(consent_id)

    def check(self, cmd: str, context: str = "") -> None:
        """Бросает SafeStop, если команда запрещена."""
        text = " ".join(cmd.split())
        for rule in RULES:
            if not rule.pattern.search(text):
                continue
            if rule.rule_id == "settings_write":
                # разрешаем, только если ключ явно внесён в белый список и он не private_dns
                if self._settings_allowed(text):
                    continue
            if rule.needs_consent and rule.needs_consent in self.consents:
                continue  # пользователь выдал согласие на этот класс действий
            self.blocked.append({
                "cmd": text[:400],
                "rule": rule.rule_id,
                "reason": rule.reason,
                "context": context,
            })
            hint = ""
            if rule.needs_consent:
                hint = (f" Действие возможно только с отдельным согласием "
                        f"«{rule.needs_consent}» (его выдаёт пользователь в интерфейсе).")
            raise SafeStop(f"Команда заблокирована правилом «{rule.rule_id}»: {rule.reason}{hint}")

    def is_blocked(self, cmd: str) -> str | None:
        """Возвращает id правила, если команда запрещена; иначе None."""
        text = " ".join(cmd.split())
        for rule in RULES:
            if rule.pattern.search(text):
                if rule.rule_id == "settings_write" and self._settings_allowed(text):
                    continue
                if rule.needs_consent and rule.needs_consent in self.consents:
                    continue
                return rule.rule_id
        return None

    def _settings_allowed(self, text: str) -> bool:
        if not self.allow_settings_keys:
            return False
        if "private_dns" in text:
            return False
        return any(key in text for key in self.allow_settings_keys)

    def summary(self) -> dict[str, object]:
        return {
            "consents": sorted(self.consents),
            "blocked": list(self.blocked),
            "allow_settings_keys": list(self.allow_settings_keys),
            "strict": self.strict,
        }


# --- статический «манифест политики» для отчётов --------------------------
POLICY_RU = {
    "private_dns": "Не изменяется никогда. Снимается до тестов, проверяется после. "
                   "Любое расхождение = немедленная остановка с кодом выхода 90.",
    "vpn": "Android VPNService / системный туннель / TUN не включаются автоматически. "
           "awg_warp внутри приложения — userspace-маршрут внутри процесса, не системный VPN.",
    "root": "Не используется. Разблокировка загрузчика не выполняется.",
    "app_data": "Данные приложения не удаляются. Физический сброс невозможен.",
    "app_source": "Исходники и APK приложения не изменяются: диагностика живёт отдельно.",
    "github": "Только приватный репозиторий, только ветка diagnostics/diag, без force push.",
    "secrets": "Перед публикацией выполняется фильтрация: IP, MAC, SSID, токены, WARP-ключи, "
               "содержимое переписки, содержимое bugreport по умолчанию не публикуется.",
}
