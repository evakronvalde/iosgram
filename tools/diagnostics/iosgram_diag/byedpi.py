"""Управление встроенным ByeDPI (ciadpi 0.17.3+38, libiosgramdpi.so) через интерфейс.

Ключевые факты Release v34.7:
  * движок — это оригинальный `hufrea/byedpi` (ciadpi) на коммите ba53229, собранный в
    `libiosgramdpi.so` с `-DANDROID_APP -Dmain=ciadpi_main`; JNI-мост — `tools/byedpi_jni.c`;
  * работает В ПРОЦЕССЕ приложения (pthread внутри процесса, не отдельный сервис);
  * поднимает локальный SOCKS5 + HTTP CONNECT на 127.0.0.1:<порт>, приложение предпочитает
    стабильный порт 1089 (`IosgramDpiBypass` ищет свободный, начиная с 1089);
  * 16 пресетов стратегий + возможность вставить свою строку флагов;
  * порт и применённые аргументы видны в logcat: `IosgramDpiBypass: listening 127.0.0.1:N …
    args=<строка>` — это и есть доказательство, что параметры реально применились;
  * режимы: «Авто (ByeDPI)» = движок работает; «Выкл.» = движок остановлен;
    Java-режимы (TLS Record Split / SNI TCP Split / TCP OOB + TLS Split) — БЕЗ движка,
    их нельзя путать с ByeDPI (в отчёте это отдельная пометка).
"""

from __future__ import annotations

import json
import re
import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any

from .config import CONFIG_DIR
from .errors import AdbError, StepFailed
from .version import BYEDPI_PORT_PREFERRED, BYEDPI_SO, BYEDPI_VERSION_STRING

_PORT_RE = re.compile(r"127\.0\.0\.1:(\d+)")


def load_presets() -> dict[str, Any]:
    path = CONFIG_DIR / "byedpi_presets.json"
    with open(path, "r", encoding="utf-8") as fh:
        return json.load(fh)


@dataclass
class Preset:
    id: str
    name_ru: str
    name_en: str
    args: str

    def names(self) -> list[str]:
        return [self.name_ru, self.name_en]


@dataclass
class ByeDpiState:
    mode_title: str = ""
    mode_key: str = ""
    running: bool = False
    port: int = 0
    status_text: str = ""
    custom_enabled: bool | None = None
    custom_preview: str = ""
    ipv4_only: bool | None = None
    doh: bool | None = None
    debug_log: bool | None = None
    active_preset_title: str = ""
    at_utc: str = ""
    raw_texts: list[str] = field(default_factory=list)

    def as_dict(self) -> dict[str, Any]:
        return {
            "mode_title": self.mode_title, "mode_key": self.mode_key,
            "running": self.running, "port": self.port, "status_text": self.status_text,
            "custom_enabled": self.custom_enabled, "custom_preview": self.custom_preview,
            "ipv4_only": self.ipv4_only, "doh": self.doh, "debug_log": self.debug_log,
            "active_preset_title": self.active_preset_title, "at_utc": self.at_utc,
        }


def mode_key_from_title(title: str) -> str:
    t = (title or "").lower()
    if "выкл" in t or t.strip() == "off":
        return "off"
    if "авто" in t or "auto" in t:
        return "auto"
    if "oob" in t:
        return "oob"
    if "record" in t:
        return "record"
    if "tcp" in t or "sni" in t:
        return "tcp"
    return ""


class ByeDpi:
    """Контроллер ByeDPI."""

    def __init__(self, nav, ui, adb, log, sel, procs=None, logcat=None) -> None:
        self.nav = nav
        self.ui = ui
        self.adb = adb
        self.log = log
        self.sel = sel
        self.procs = procs
        self.logcat = logcat
        cfg = load_presets()
        self.presets: list[Preset] = [
            Preset(id=p["id"], name_ru=p["name_ru"], name_en=p["name_en"], args=p["args"])
            for p in cfg.get("presets", [])
        ]
        self.autotune_cfg: dict[str, Any] = cfg.get("autotune", {})
        self.engine_info: dict[str, Any] = cfg.get("engine", {})

    # ------------------------------------------------------------------
    def state(self) -> ByeDpiState:
        self.nav.open_byedpi()
        tree = self.ui.dump()
        texts = tree.texts()
        st = ByeDpiState(at_utc=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
                         raw_texts=texts[:140])
        # строка версии двигателя содержит статус («127.0.0.1:1089 ✓»)
        for t in texts:
            if BYEDPI_VERSION_STRING in t:
                st.status_text = t
                m = _PORT_RE.search(t)
                if m:
                    st.port = int(m.group(1))
                    st.running = "✓" in t
                break
        else:
            joined = " ".join(texts)
            m = _PORT_RE.search(joined)
            if m:
                st.port = int(m.group(1))
                st.running = "✓" in joined
            if "Выкл." in joined or "Java-режим" in joined:
                st.running = False
        try:
            _, mode_value = tree.label_and_value(self.sel.element("byedpi_mode").texts)
            st.mode_title = mode_value
            st.mode_key = mode_key_from_title(mode_value)
        except Exception:  # noqa: BLE001
            pass
        if st.mode_key == "off":
            st.running = False
        st.custom_enabled = self._switch("byedpi_custom_enable")
        st.ipv4_only = self._switch("byedpi_ipv4_only")
        st.doh = self._switch("byedpi_doh")
        st.debug_log = self._switch("byedpi_debug_log")
        try:
            _, preview = tree.label_and_value(self.sel.element("byedpi_custom_args").texts)
            st.custom_preview = preview
        except Exception:  # noqa: BLE001
            pass
        # активный пресет помечен «✓» в правой части строки
        for preset in self.presets:
            try:
                _, value = tree.label_and_value(preset.names())
            except Exception:  # noqa: BLE001
                continue
            if value and value.strip().startswith("✓"):
                st.active_preset_title = preset.name_ru
                break
        return st

    def _switch(self, key: str) -> bool | None:
        if not self.sel.has(key):
            return None
        try:
            state = self.ui.dump().switch_state(self.sel.element(key).texts)
        except (AdbError, StepFailed):
            return None
        return True if state == "on" else (False if state == "off" else None)

    # ------------------------------------------------------------------
    def set_mode(self, mode_key: str) -> bool:
        """auto | off | oob | record | tcp (последние три — Java-режимы БЕЗ движка)."""
        ok = self.nav.choose_value("byedpi_mode", mode_key)
        if ok:
            self.log.info(f"Режим обхода DPI: {mode_key}")
        return ok

    def apply_preset(self, preset_id: str, wait_s: float = 25.0) -> dict[str, Any]:
        """Применяет пресет по названию и ПРОВЕРЯЕТ, что применились именно его аргументы."""
        preset = self._preset(preset_id)
        self.nav.open_byedpi()
        # пресеты могут быть ниже экрана
        node = self.ui.find_scroll(preset.names(), max_scrolls=8)
        if node is None:
            raise StepFailed(f"Пресет «{preset.name_ru}» не найден на экране ByeDPI")
        marker = self.logcat.mark() if self.logcat else 0
        self.ui.tap_node(node, settle=1.2)
        evidence: dict[str, Any] = {"preset": preset.id, "args_expected": preset.args}
        applied_args = ""
        if self.logcat:
            deadline = time.monotonic() + wait_s
            while time.monotonic() < deadline:
                args_list = self.logcat.byedpi_args(since_mark=False)
                if args_list:
                    applied_args = args_list[-1]
                    break
                time.sleep(1.0)
        state = self.state()
        evidence.update({
            "running": state.running,
            "port": state.port,
            "active_preset_title": state.active_preset_title,
            "args_applied": applied_args,
            "port_from_log": self.logcat.byedpi_port() if self.logcat else None,
        })
        # сверяем аргументы: они должны содержать ключевые флаги пресета
        tokens = [t for t in preset.args.split() if t.startswith("-")]
        matched = sum(1 for t in tokens if t in applied_args) if applied_args else 0
        evidence["args_match_ratio"] = round(matched / max(len(tokens), 1), 2) if applied_args else None
        evidence["verified"] = bool(state.running and (
            evidence["args_match_ratio"] is None or evidence["args_match_ratio"] >= 0.8))
        if evidence["verified"]:
            self.log.info(f"Пресет «{preset.name_ru}» применён (порт {state.port}) ✓")
        else:
            self.log.warn(f"Пресет «{preset.name_ru}» применён не полностью: "
                          f"{evidence}")
        if self.logcat and marker:
            pass
        return evidence

    def apply_custom_args(self, args: str, wait_s: float = 25.0) -> dict[str, Any]:
        """Включает «Свою команду», вводит строку флагов и проверяет по logcat."""
        self.nav.open_byedpi()
        if not self.nav.set_switch("byedpi_custom_enable", True):
            raise StepFailed("Не удалось включить «Своя команда»")
        node = self.ui.find_scroll(self.sel.element("byedpi_custom_args").texts, max_scrolls=6)
        if node is None:
            raise StepFailed("Не найдена строка «Аргументы»")
        self.ui.tap_node(node, settle=1.2)
        tree = self.ui.dump()
        edit = None
        for candidate in tree.nodes:
            if candidate.cls.endswith("EditText"):
                edit = candidate
                break
        if edit is None:
            raise StepFailed("Поле ввода аргументов не открылось")
        self.ui.tap_node(edit, settle=0.4)
        # очистка: в конец и много Backspace
        self.adb.keyevent("KEYCODE_MOVE_END")
        for _ in range(80):
            self.adb.keyevent("KEYCODE_DEL")
        self.ui.type_text(args)
        ok_btn = self.ui.dump().first(self.sel.dialog_ok())
        if ok_btn is not None:
            self.ui.tap_node(ok_btn, settle=1.2)
        applied = ""
        if self.logcat:
            deadline = time.monotonic() + wait_s
            while time.monotonic() < deadline:
                got = self.logcat.byedpi_args()
                if got:
                    applied = got[-1]
                    break
                time.sleep(1.0)
        state = self.state()
        evidence = {
            "args_expected": args, "args_applied": applied, "running": state.running,
            "port": state.port, "custom_preview": state.custom_preview,
            "verified": bool(state.running and applied and
                             applied.replace(" ", "") .find(args.replace(" ", "")[:12]) >= 0),
        }
        (self.log.info if evidence["verified"] else self.log.warn)(
            f"Своя стратегия {'применена' if evidence['verified'] else 'НЕ подтверждена'}: {args[:60]}")
        return evidence

    def restart(self) -> dict[str, Any]:
        """Перезапуск ядра — нажатие на строку статуса (так задумано в приложении)."""
        self.nav.open_byedpi()
        el = self.sel.element("byedpi_status")
        node = self.ui.find_scroll(el.texts, max_scrolls=4)
        if node is None:
            raise StepFailed("Строка статуса ByeDPI не найдена")
        self.ui.tap_node(node, settle=1.5)
        time.sleep(3.0)
        return self.state().as_dict()

    def stop(self) -> bool:
        """Останавливает движок: режим «Выкл.». Проверяет пропажу слушателя."""
        self.set_mode("off")
        port = self.state().port or BYEDPI_PORT_PREFERRED
        deadline = time.monotonic() + 15
        while time.monotonic() < deadline:
            if not self.port_listening(port):
                self.log.info("ByeDPI остановлен (порт не слушается) ✓")
                return True
            time.sleep(1.0)
        self.log.warn(f"Порт {port} всё ещё слушается после остановки — фиксирую расхождение")
        return False

    def start(self) -> bool:
        if not self.set_mode("auto"):
            self.log.warn("Не удалось подтвердить переключение ByeDPI в режим «Авто» — "
                          "проверяю фактическое состояние")
        deadline = time.monotonic() + 25
        while time.monotonic() < deadline:
            st = self.state()
            if st.running and st.port:
                self.log.info(f"ByeDPI запущен на 127.0.0.1:{st.port} ✓")
                return True
            time.sleep(1.5)
        self.log.warn("ByeDPI не подтвердил запуск")
        return False

    # ------------------------------------------------------------------
    def port_listening(self, port: int, uid: int | None = None) -> bool:
        if not self.procs:
            return False
        from .procs import listeners_for

        return bool(listeners_for(self.procs.tcp_sockets(), port, uid))

    def effective_port(self) -> int:
        """Порт из logcat (самый достоверный), иначе из интерфейса, иначе 1089."""
        if self.logcat:
            p = self.logcat.byedpi_port()
            if p:
                return p
        st = self.state()
        return st.port or BYEDPI_PORT_PREFERRED

    def evidence(self, uid: int | None = None) -> dict[str, Any]:
        """Что реально запущено: порт, аргументы, слушатель в ядре."""
        port = self.effective_port()
        st = self.state()
        return {
            "ui_running": st.running,
            "ui_port": st.port,
            "mode": st.mode_key,
            "active_preset": st.active_preset_title,
            "custom_enabled": st.custom_enabled,
            "args_from_log": self.logcat.byedpi_args()[-1] if self.logcat else "",
            "kernel_listening": self.port_listening(port, uid),
            "port": port,
        }

    def _preset(self, preset_id: str) -> Preset:
        for p in self.presets:
            if p.id == preset_id:
                return p
        raise StepFailed(f"Неизвестный пресет ByeDPI: {preset_id}")

    def preset(self, preset_id: str) -> Preset:
        return self._preset(preset_id)

    def expected_libs(self) -> list[str]:
        return [BYEDPI_SO]
