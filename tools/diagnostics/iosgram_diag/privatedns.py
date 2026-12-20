"""Private DNS: снять состояние ДО, проверить неизменность ПОСЛЕ.

Техническая суть (Android 9+ … Android 17):
  * режим Private DNS хранится в global-настройках:
        settings get global private_dns_mode      -> off | opportunistic | hostname
        settings get global private_dns_specifier -> dns.example.com (только для hostname)
  * на Samsung One UI дополнительно полезно посмотреть:
        settings get global private_dns_* (все ключи)
        getprop | grep -i dns
        dumpsys connectivity | блок DNS
        dumpsys netd | строки про Private DNS / DoT

Комплекс ТОЛЬКО ЧИТАЕТ эти значения. Запись блокируется CommandGuard и дополнительно
модулем ниже: если какая-то команда вообще содержит «private_dns» вместе с put/delete,
она не выполняется даже при выданных согласиях.

Если значения после тестов отличаются — это критическая ошибка: прогон останавливается,
отчёт помечается «ТРЕБУЕТСЯ ВМЕШАТЕЛЬСТВО ПОЛЬЗОВАТЕЛЯ», и комплекс НЕ пытается
«вернуть как было» (ТЗ прямо запрещает восстановление путём изменения Private DNS).
"""

from __future__ import annotations

import hashlib
import json
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any

from .errors import SafeStop

PDNS_KEYS = (
    "private_dns_mode",
    "private_dns_specifier",
    "private_dns_default_mode",
)


@dataclass
class DnsSnapshot:
    """Снимок сетевого DNS-состояния устройства."""

    taken_at_utc: str = ""
    settings: dict[str, str] = field(default_factory=dict)
    props: dict[str, str] = field(default_factory=dict)
    resolver_active: list[str] = field(default_factory=list)
    connectivity_dns: list[str] = field(default_factory=list)
    netd_dns_lines: list[str] = field(default_factory=list)
    ping_test: dict[str, Any] = field(default_factory=dict)
    fingerprint: str = ""
    raw: dict[str, str] = field(default_factory=dict)

    def as_dict(self) -> dict[str, Any]:
        return {
            "taken_at_utc": self.taken_at_utc,
            "settings": self.settings,
            "props": self.props,
            "resolver_active": self.resolver_active,
            "connectivity_dns": self.connectivity_dns,
            "netd_dns_lines": self.netd_dns_lines,
            "ping_test": self.ping_test,
            "fingerprint": self.fingerprint,
        }


# --- разбор вывода (чистые функции: их проверяют unit-тесты) ---------------

def parse_settings_values(text: str, keys: tuple[str, ...] | list[str]) -> dict[str, str]:
    """Парсит вывод нескольких `settings get` собранных блоком «key=value» или построчно.

    Поддерживает два формата:
      1) `private_dns_mode=opportunistic` (наш собственный маркер)
      2) просто `hostname` (голый вывод `settings get global private_dns_mode`)
    """
    out: dict[str, str] = {}
    lines = [ln.strip() for ln in text.replace("\r", "").split("\n")]
    for ln in lines:
        if not ln:
            continue
        for key in keys:
            if ln.startswith(key + "="):
                out[key] = ln[len(key) + 1:].strip()
                break
        else:
            if ln in ("off", "opportunistic", "hostname", "null", "Suche"):
                out.setdefault("private_dns_mode", ln)
    return out


def parse_props(text: str) -> dict[str, str]:
    """Разбирает `getprop` (строки вида [key]: [value])."""
    import re

    out: dict[str, str] = {}
    for m in re.finditer(r"^\[(?P<k>[^\]]+)\]:\s*\[(?P<v>.*)\]\s*$", text, re.MULTILINE):
        out[m.group("k")] = m.group("v")
    return out


def parse_resolver_lines(text: str) -> list[str]:
    """Достаёт строки, описывающие активные DNS-серверы (connectivity/netd/dumpsys)."""
    markers = ("DnsAddresses", "dns", "DNS", "PrivateDns", "privateDns", "DoT", "resolver")
    out: list[str] = []
    for raw in text.replace("\r", "").split("\n"):
        line = raw.rstrip()
        if any(m in line for m in markers):
            cleaned = line.strip()
            if cleaned and cleaned not in out:
                out.append(cleaned[:400])
    return out[:200]


def fingerprint(snapshot: DnsSnapshot) -> str:
    """Устойчивый отпечаток именно НАСТРОЕК Private DNS (без «шумных» полей)."""
    payload = {
        "mode": snapshot.settings.get("private_dns_mode", ""),
        "specifier": snapshot.settings.get("private_dns_specifier", ""),
        "default_mode": snapshot.settings.get("private_dns_default_mode", ""),
    }
    blob = json.dumps(payload, sort_keys=True, ensure_ascii=False).encode("utf-8")
    return hashlib.sha256(blob).hexdigest()[:32]


def diff_snapshots(before: DnsSnapshot, after: DnsSnapshot) -> list[dict[str, str]]:
    """Возвращает список расхождений (пусто = Private DNS не изменился)."""
    problems: list[dict[str, str]] = []
    for key in PDNS_KEYS:
        b = before.settings.get(key, "")
        a = after.settings.get(key, "")
        if b != a:
            problems.append({
                "key": key,
                "before": b,
                "after": a,
                "severity": "CRITICAL",
                "meaning": "Изменение Private DNS. Это запрещено ТЗ; комплекс не исправлял его "
                           "самостоятельно.",
            })
    return problems


def describe_mode(mode: str, specifier: str) -> str:
    mode = (mode or "").strip()
    if mode == "hostname":
        return f"hostname (свой DoT-сервер: {specifier or 'не указан'})"
    if mode == "opportunistic":
        return "opportunistic (автоматический DoT)"
    if mode == "off":
        return "off (Private DNS выключен)"
    return f"неизвестный режим: {mode or 'пусто'}"


# --- работа с устройством --------------------------------------------------

class PrivateDns:
    """Читает состояние Private DNS и проверяет, что оно не изменилось."""

    def __init__(self, adb, log) -> None:
        self.adb = adb
        self.log = log

    def _get(self, key: str) -> str:
        try:
            return self.adb.shell(f"settings get global {key}", timeout=15).strip()
        except Exception as e:  # noqa: BLE001 — снимок не должен падать целиком
            self.log.warn(f"Не удалось прочитать {key}: {e}")
            return ""

    def snapshot(self, with_network_probe: bool = True) -> DnsSnapshot:
        snap = DnsSnapshot(taken_at_utc=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"))
        for key in PDNS_KEYS:
            snap.settings[key] = self._get(key)
        try:
            props_raw = self.adb.shell("getprop", timeout=20)
            props = parse_props(props_raw)
            snap.props = {k: v for k, v in props.items() if "dns" in k.lower()}
        except Exception:
            pass
        try:
            snap.connectivity_dns = parse_resolver_lines(
                self.adb.shell("dumpsys connectivity", timeout=40))
        except Exception:
            pass
        try:
            netd = self.adb.shell("dumpsys netd", timeout=40)
            snap.netd_dns_lines = [ln for ln in parse_resolver_lines(netd) if "dns" in ln.lower()][:60]
        except Exception:
            pass
        try:
            snap.resolver_active = [
                ln for ln in self.adb.shell("cat /etc/resolv.conf", timeout=10).splitlines() if ln
            ][:10]
        except Exception:
            pass
        if with_network_probe:
            snap.ping_test = self._dns_ping_probe()
        snap.fingerprint = fingerprint(snap)
        mode = snap.settings.get("private_dns_mode", "")
        spec = snap.settings.get("private_dns_specifier", "")
        self.log.info(f"Private DNS: {describe_mode(mode, spec)}; отпечаток {snap.fingerprint}")
        return snap

    def _dns_ping_probe(self) -> dict[str, Any]:
        """Разрешение имени через систему (ping заставляет libc сделать DNS-запрос)."""
        result: dict[str, Any] = {"ok": False, "host": "kws2.web.telegram.org", "raw": ""}
        try:
            out = self.adb.shell(
                "ping -c 1 -W 3 kws2.web.telegram.org 2>&1 | head -n 3", timeout=20)
            result["raw"] = out.strip()[:400]
            result["resolved"] = "PING" in out or "bytes from" in out
            result["ok"] = bool(result["resolved"])
        except Exception as e:
            result["raw"] = f"ошибка: {e}"
        return result

    # --- проверка неизменности ----------------------------------------
    def verify_unchanged(self, before: DnsSnapshot) -> dict[str, Any]:
        after = self.snapshot(with_network_probe=False)
        problems = diff_snapshots(before, after)
        report = {
            "before": before.as_dict(),
            "after": after.as_dict(),
            "problems": problems,
            "unchanged": not problems,
            "checked_at_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        }
        if problems:
            for p in problems:
                self.log.critical(
                    f"PRIVATE DNS ИЗМЕНИЛСЯ: {p['key']} «{p['before']}» → «{p['after']}». "
                    f"Комплекс этого не делал. Нужно решение пользователя.")
            raise SafeStop(
                "Private DNS изменился во время прогона. Остановка по требованию ТЗ (раздел 7). "
                "Комплекс не будет менять его обратно самостоятельно.")
        self.log.info("Private DNS не изменился ✓")
        return report

    def policy_statement(self) -> dict[str, Any]:
        return {
            "rule": "Private DNS не изменяется",
            "allowed_operations": ["settings get global private_dns_*", "dumpsys", "getprop"],
            "forbidden_operations": [
                "settings put/delete global private_dns_*",
                "svc wifi/data (может требовать смены DNS)",
                "любая подмена resolver/netd",
            ],
            "on_violation": "останов с кодом 90, без автоматического «восстановления»",
        }
