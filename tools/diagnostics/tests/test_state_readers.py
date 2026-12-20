"""Чтение состояния экранов WS-прокси и ByeDPI (то, что попадает в снимок и отчёт)."""

from __future__ import annotations

import unittest

from iosgram_diag.byedpi import ByeDpi
from iosgram_diag.log import Logger
from iosgram_diag.selectors import load_selectors
from iosgram_diag.ui import Ui
from iosgram_diag.wsproxy import WsProxy


def node(text="", bounds="[0,0][10,10]", cls="android.widget.TextView", checked=False,
         checkable=False, clickable=False, desc="", scrollable=False) -> str:
    return (f'<node text="{text}" resource-id="" class="{cls}" package="org.telegram.messenger" '
            f'content-desc="{desc}" checkable="{"true" if checkable else "false"}" '
            f'checked="{"true" if checked else "false"}" '
            f'clickable="{"true" if clickable else "false"}" enabled="true" '
            f'scrollable="{"true" if scrollable else "false"}" long-clickable="false" '
            f'bounds="{bounds}" />')


def screen_xml(header: str, rows: list[tuple[str, str]], switches: list[tuple[str, bool]],
               extra: list[str]) -> str:
    """Собирает правдоподобный дамп экрана: заголовок, строки «подпись → значение», флажки."""
    y = 150
    parts = [node(header, f"[40,{y}][900,{y + 50}]", cls="android.widget.TextView")]
    y += 80
    for label, value in rows:
        parts.append(node(label, f"[40,{y}][600,{y + 60}]"))
        if value:
            parts.append(node(value, f"[620,{y}][1040,{y + 60}]"))
        y += 100
    for label, checked in switches:
        parts.append(node(label, f"[40,{y}][600,{y + 60}]"))
        parts.append(node("", f"[900,{y}][1040,{y + 60}]", cls="android.widget.Switch",
                          checkable=True, checked=checked, clickable=True))
        y += 100
    for text in extra:
        parts.append(node(text, f"[40,{y}][1040,{y + 60}]"))
        y += 70
    return ("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?>\n<hierarchy rotation=\"0\">"
            + node("", "[0,0][1080,2400]", cls="android.widget.FrameLayout",
                   scrollable=True)
            .replace("/>", ">") + "".join(parts) + "</node></hierarchy>")


class FakeAdb:
    def __init__(self, xml: str) -> None:
        self.xml = xml
        self.taps: list[tuple[int, int]] = []

    def ui_dump(self, retries: int = 3) -> str:
        return self.xml

    def input_tap(self, x: int, y: int) -> None:
        self.taps.append((x, y))

    def input_swipe(self, *args) -> None:  # noqa: ANN002
        pass

    def keyevent(self, code) -> None:
        pass

    def screen_size(self) -> tuple[int, int]:
        return (1080, 2400)


class StubNav:
    """Навигация не нужна: экран уже открыт."""

    def __init__(self) -> None:
        self.opened = []

    def open_ws_proxy(self) -> bool:
        self.opened.append("ws")
        return True

    def open_byedpi(self) -> bool:
        self.opened.append("bye")
        return True

    def current_state(self):
        raise AssertionError("не должно вызываться в этом тесте")


class WsProxyStateTest(unittest.TestCase):
    def setUp(self) -> None:
        self.xml = screen_xml(
            "Локальный прокси",
            [("Маршрут", "Сначала CF Worker"), ("Тип", "MTProto"), ("Порт", "1443"),
             ("Соединений в запасе", "4"), ("Cloudflare Worker", "quiet-lab.workers.dev")],
            [("Worker через встроенный ByeDPI", True),
             ("CF без TLS (порт 80)", False),
             ("Отключать прокси при активном VPN", True)],
            ["Работает (127.0.0.1:1443)"])
        self.adb = FakeAdb(self.xml)
        self.log = Logger(echo=False)
        self.nav = StubNav()
        self.ws = WsProxy(self.nav, Ui(self.adb, self.log, pause=0.0), self.adb, self.log,
                          load_selectors())

    def test_state(self) -> None:
        st = self.ws.state()
        self.assertTrue(self.nav.opened)
        self.assertTrue(st.running)
        self.assertEqual(st.port, 1443)
        self.assertEqual(st.route_key, "worker_first")
        self.assertEqual(st.route_title, "Сначала CF Worker")
        self.assertEqual(st.frontend, "MTProto")
        self.assertEqual(st.pool, 4)
        self.assertEqual(st.worker, "quiet-lab.workers.dev")
        self.assertTrue(st.worker_byedpi)
        self.assertFalse(st.cf_no_tls)
        self.assertTrue(st.disable_on_vpn)
        self.assertIn("Работает (127.0.0.1:1443)", st.status_text)

    def test_state_serializable(self) -> None:
        data = self.ws.state().as_dict()
        self.assertEqual(data["port"], 1443)
        self.assertEqual(data["route_key"], "worker_first")

    def test_port_listening_uses_kernel(self) -> None:
        # без procs порт не подтверждается — честный False, а не «наверное да»
        self.assertFalse(self.ws.port_listening(1443))


class ByeDpiStateTest(unittest.TestCase):
    def setUp(self) -> None:
        self.xml = screen_xml(
            "Обход блокировок (ByeDPI)",
            [("Режим", "Авто (ByeDPI)"), ("Аргументы", "-Kt -s5"),
             ("Универсальная (6 групп, авто)", "✓")],
            [("Своя команда", False), ("Только IPv4 (-X)", True),
             ("DoH при подмене DNS", False), ("Отладочный лог (-x1)", False)],
            ["ciadpi 0.17.3+38 (ba53229) · 127.0.0.1:1089 ✓"])
        self.adb = FakeAdb(self.xml)
        self.log = Logger(echo=False)
        self.nav = StubNav()
        self.bye = ByeDpi(self.nav, Ui(self.adb, self.log, pause=0.0), self.adb, self.log,
                          load_selectors())

    def test_state(self) -> None:
        st = self.bye.state()
        self.assertTrue(st.running)
        self.assertEqual(st.port, 1089)
        self.assertEqual(st.mode_key, "auto")
        self.assertEqual(st.mode_title, "Авто (ByeDPI)")
        self.assertFalse(st.custom_enabled)
        self.assertTrue(st.ipv4_only)
        self.assertFalse(st.doh)
        self.assertFalse(st.debug_log)
        self.assertEqual(st.custom_preview, "-Kt -s5")
        self.assertIn("ciadpi", st.status_text)

    def test_presets_loaded(self) -> None:
        self.assertGreaterEqual(len(self.bye.presets), 16)
        self.assertTrue(all(p.args for p in self.bye.presets))

    def test_mode_key_mapping(self) -> None:
        from iosgram_diag.byedpi import mode_key_from_title
        self.assertEqual(mode_key_from_title("Авто (ByeDPI)"), "auto")
        self.assertEqual(mode_key_from_title("Выкл."), "off")
        self.assertEqual(mode_key_from_title("TCP OOB + TLS Split"), "oob")


if __name__ == "__main__":
    unittest.main()
