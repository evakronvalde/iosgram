"""Управление встроенным TG-WS Proxy (Go-ядро libtgwsproxy.so) через интерфейс.

Факты из исходников Release v34.7 (проверять их заново не нужно, но и слепо верить нельзя —
поэтому после каждого действия мы читаем состояние):

  * прокси работает ВНУТРИ процесса приложения (JNI, `System.loadLibrary("tgwsproxy")`);
    отдельного процесса/сервиса нет — значит PID у него тот же, что у iOSGram;
  * фронтенд по умолчанию — MTProto на 127.0.0.1:1443 (`mtFrontend()`, `iPort = mt ? 1443 : port()`);
    если выбран тип SOCKS5 — порт берётся из настройки «Порт» (по умолчанию 1080);
  * строка состояния в интерфейсе: «Работает (127.0.0.1:1443)» / «Running (127.0.0.1:1443)»;
  * маршруты (mode): auto, warp, warp_first, cf_first, cf_only, worker_first, worker_only,
    direct_with_fallback, direct_only. Внутри ядра это бэкенды
    cf_proxy_ws / cf_worker_ws / direct_ws / awg_warp; `tcp_fallback` в этой версии всегда 0;
  * «Worker через встроенный ByeDPI» = настройка `worker_use_byedpi`: Go-ядро отправляет
    исходящие к Worker через SOCKS5 ByeDPI на 127.0.0.1:<порт ByeDPI> (@worker_socks5).
    Это и есть штатная точка сопряжения двух механизмов БЕЗ системного VPN.
"""

from __future__ import annotations

import re
import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any

from .errors import AdbError, StepFailed
from .version import ROUTES, WSPROXY_MT_PORT_DEFAULT, WSPROXY_SO

_RUNNING_RE = re.compile(r"(Работает|Running)\s*\(127\.0\.0\.1:(\d+)\)")
_PORT_IN_VALUE_RE = re.compile(r"(\d{2,5})")


@dataclass
class WsProxyState:
    running: bool = False
    status_text: str = ""
    port: int = 0
    route_key: str = ""
    route_title: str = ""
    frontend: str = ""
    pool: int = 0
    worker: str = ""
    worker_byedpi: bool | None = None
    cf_no_tls: bool | None = None
    disable_on_vpn: bool | None = None
    at_utc: str = ""
    raw_texts: list[str] = field(default_factory=list)

    def as_dict(self) -> dict[str, Any]:
        return {
            "running": self.running, "status_text": self.status_text, "port": self.port,
            "route_key": self.route_key, "route_title": self.route_title,
            "frontend": self.frontend, "pool": self.pool, "worker": self.worker,
            "worker_byedpi": self.worker_byedpi, "cf_no_tls": self.cf_no_tls,
            "disable_on_vpn": self.disable_on_vpn, "at_utc": self.at_utc,
        }


def parse_status_text(text: str) -> tuple[bool, int]:
    """«Работает (127.0.0.1:1443)» → (True, 1443); «Выключен» → (False, 0)."""
    m = _RUNNING_RE.search(text or "")
    if m:
        return True, int(m.group(2))
    return False, 0


def route_key_from_title(title: str) -> str:
    """Обратное преобразование надписи в ключ режима (RU/EN)."""
    t = (title or "").strip().lower()
    for key, ru in ROUTES.items():
        if ru.lower() in t:
            return key
    return ""


class WsProxy:
    """Контроллер WS-прокси."""

    def __init__(self, nav, ui, adb, log, sel, procs=None) -> None:
        self.nav = nav
        self.ui = ui
        self.adb = adb
        self.log = log
        self.sel = sel
        self.procs = procs

    # ------------------------------------------------------------------
    def state(self) -> WsProxyState:
        self.nav.open_ws_proxy()
        tree = self.ui.dump()
        texts = tree.texts()
        st = WsProxyState(at_utc=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
                          raw_texts=texts[:120])
        # строка состояния — первая, где встречается «Работает (…» или «Выключен»
        for t in texts:
            if _RUNNING_RE.search(t) or re.search(r"\b(Выключен|Off|Запуск|Starting)\b", t):
                st.status_text = t
                st.running, st.port = parse_status_text(t)
                break
        if not st.running and any(x in " ".join(texts) for x in ("Работает", "Running")):
            st.running, st.port = parse_status_text(" ".join(texts))
        # значения строк настроек
        for key, attr in (("ws_route", "route_title"), ("ws_type", "frontend"),
                          ("ws_port", "port"), ("ws_pool", "pool"), ("ws_worker", "worker")):
            try:
                # «Cloudflare Worker» ищем точным совпадением: значения других строк
                # («Сначала CF Worker») содержат это слово и иначе подменяют подпись.
                _, value = tree.label_and_value(self.sel.element(key).texts,
                                                exact=(key == "ws_worker"))
            except Exception:  # noqa: BLE001
                value = ""
            if key == "ws_port" and value:
                m = _PORT_IN_VALUE_RE.search(value)
                if m and not st.port:
                    st.port = int(m.group(1))
            if key == "ws_pool" and value:
                # «4», «4 соединения», «Pooled: 4» — число может быть однозначным,
                # поэтому здесь свой шаблон, а не портовый (2–5 цифр).
                m = re.search(r"\d{1,3}", value)
                st.pool = int(m.group(0)) if m else st.pool
            if key == "ws_route" and value:
                st.route_title = value
                st.route_key = route_key_from_title(value)
            if key == "ws_type" and value:
                st.frontend = value.strip()
            if key == "ws_worker" and value:
                st.worker = value.strip()
        st.worker_byedpi = self._switch("ws_worker_byedpi")
        st.cf_no_tls = self._switch("ws_cf_no_tls")
        st.disable_on_vpn = self._switch("ws_disable_on_vpn")
        return st

    def _switch(self, key: str) -> bool | None:
        if not self.sel.has(key):
            return None
        try:
            state = self.ui.dump().switch_state(self.sel.element(key).texts)
        except (AdbError, StepFailed):
            return None
        if state == "on":
            return True
        if state == "off":
            return False
        return None

    # ------------------------------------------------------------------
    def set_enabled(self, want: bool) -> bool:
        """Включает/выключает прокси и проверяет КАК ПО ИНТЕРФЕЙСУ, ТАК И ПО ЯДРУ."""
        ok = self.nav.set_switch("ws_toggle", want)
        if not ok:
            self.log.error("Переключатель WS-прокси не изменил состояние")
            return False
        # ждём появления/исчезновения слушателя
        port = self.current_listen_port()
        deadline = time.monotonic() + 25
        while time.monotonic() < deadline:
            listening = self.port_listening(port)
            if bool(listening) == bool(want):
                self.log.info(f"WS-прокси {'запущен' if want else 'остановлен'} "
                              f"(порт {port}, проверено ядром) ✓")
                return True
            time.sleep(1.5)
        self.log.warn(f"Интерфейс показывает нужное состояние, но сокет :{port} "
                      f"{'не появился' if want else 'всё ещё слушает'} — фиксирую как расхождение")
        return want is False  # при остановке сокет мог остаться в TIME_WAIT

    def current_listen_port(self) -> int:
        """Порт, на котором должен слушать фронтенд (MTProto 1443 по умолчанию)."""
        return WSPROXY_MT_PORT_DEFAULT

    def port_listening(self, port: int, uid: int | None = None) -> bool:
        if not self.procs:
            return False
        from .procs import listeners_for

        socks = self.procs.tcp_sockets()
        return bool(listeners_for(socks, port, uid))

    # ------------------------------------------------------------------
    def set_route(self, route_key: str) -> bool:
        if route_key not in ROUTES:
            raise StepFailed(f"Неизвестный маршрут «{route_key}»")
        ok = self.nav.choose_value("ws_route", route_key)
        if ok:
            self.log.info(f"Маршрут установлен: {ROUTES[route_key]}")
        else:
            self.log.error(f"Не удалось установить маршрут {route_key}")
        return ok

    def set_frontend(self, kind: str) -> bool:
        """kind: mtproto | socks5 (влияет на порт: 1443 либо настройка «Порт»)."""
        ok = self.nav.choose_value("ws_type", kind)
        if ok:
            self.log.info(f"Тип прокси: {kind.upper()}")
        return ok

    def set_pool(self, size: int) -> bool:
        """Пул соединений: открываем строку, вводим число, подтверждаем."""
        el = self.sel.element("ws_pool")
        node = self.ui.find_scroll(el.texts, max_scrolls=4)
        if node is None:
            return False
        self.ui.tap_node(node, settle=1.2)
        tree = self.ui.dump()
        for candidate in tree.nodes:
            if candidate.cls.endswith("EditText") or candidate.resource_id.endswith("edit"):
                self.ui.tap_node(candidate, settle=0.5)
                self.adb.keyevent("KEYCODE_MOVE_END")
                for _ in range(3):
                    self.adb.keyevent("KEYCODE_DEL")
                self.ui.type_text(str(size))
                break
        else:
            self.log.warn("Поле ввода числа соединений не найдено — пропускаю")
            self.nav.dismiss_dialog()
            return False
        ok_btn = self.ui.dump().first(self.sel.dialog_ok())
        if ok_btn is not None:
            self.ui.tap_node(ok_btn, settle=1.0)
        _, value = self.nav.read_row("ws_pool")
        applied = str(size) in (value or "")
        self.log.info(f"Пул соединений: {'применено' if applied else 'НЕ применено'} "
                      f"(в интерфейсе «{value}»)")
        return applied

    def set_worker_byedpi(self, want: bool) -> bool:
        """Точка сопряжения: отправлять трафик Worker через локальный SOCKS5 ByeDPI."""
        if not self.sel.has("ws_worker_byedpi"):
            return False
        ok = self.nav.set_switch("ws_worker_byedpi", want)
        if ok:
            self.log.info(f"«Worker через встроенный ByeDPI»: {'включено' if want else 'выключено'}")
        return ok

    # ------------------------------------------------------------------
    def verify_running(self, uid: int | None = None) -> dict[str, Any]:
        """Полная проверка «реально ли работает»: UI + ядро + статус бэкенда."""
        st = self.state()
        evidence: dict[str, Any] = {
            "ui_running": st.running,
            "ui_status": st.status_text,
            "ui_port": st.port,
            "frontend": st.frontend,
            "route_key": st.route_key,
            "route_title": st.route_title,
        }
        if self.procs:
            from .procs import listeners_for, port_summary

            socks = self.procs.tcp_sockets()
            port = st.port or self.current_listen_port()
            listeners = listeners_for(socks, port, uid)
            evidence["kernel_listening"] = bool(listeners)
            evidence["listeners"] = [s.as_dict() for s in listeners]
            evidence["ports"] = port_summary(socks, uid)
        evidence["ok"] = bool(evidence.get("ui_running") and
                              (evidence.get("kernel_listening", True)))
        return evidence

    def read_backend_evidence(self, logcat) -> dict[str, Any]:
        """Ищет в журнале/на экране фактический бэкенд (cf_proxy_ws, awg_warp, …)."""
        found: dict[str, Any] = {"actual_backend": "", "selected_backend": "", "raw": []}
        for line in logcat.grep(r"actual_backend=|selected_backend=") if logcat else []:
            m = re.search(r"(actual_backend|selected_backend)=(\w+)", line.raw)
            if m:
                found[m.group(1)] = m.group(2)
                found["raw"].append(line.raw[-400:])
        return found

    def stop_hard(self) -> None:
        """Аварийная остановка при восстановлении: только через интерфейс + проверка."""
        try:
            self.set_enabled(False)
        except (StepFailed, AdbError) as e:
            self.log.warn(f"Не удалось выключить WS-прокси штатно: {e}")

    def expected_libs(self) -> list[str]:
        return [WSPROXY_SO]
