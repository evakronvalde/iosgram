"""Разбор uiautomator-дампа и поиск элементов — основа всей автоматизации интерфейса."""

from __future__ import annotations

import unittest

from iosgram_diag.log import Logger
from iosgram_diag.ui import Ui, UiNode, normalize, parse_bounds, parse_dump

XML = """<?xml version='1.0' encoding='UTF-8' standalone='yes' ?>
<hierarchy rotation="0">
  <node index="0" text="" resource-id="" class="android.widget.FrameLayout"
        package="org.telegram.messenger" content-desc="" checkable="false" checked="false"
        clickable="false" enabled="true" focusable="false" focused="false"
        scrollable="false" long-clickable="false" password="false" selected="false"
        bounds="[0,0][1080,2400]">
    <node index="0" text="Сеть и прокси" resource-id="" class="android.widget.TextView"
          package="org.telegram.messenger" content-desc="" checkable="false" checked="false"
          clickable="false" enabled="true" scrollable="false" long-clickable="false"
          bounds="[40,200][600,260]" />
    <node index="1" text="WS-прокси" resource-id="" class="android.widget.TextView"
          package="org.telegram.messenger" content-desc="" checkable="false" checked="false"
          clickable="true" enabled="true" scrollable="false" long-clickable="false"
          bounds="[40,300][600,360]" />
    <node index="2" text="Включить WS-прокси" resource-id="" class="android.widget.TextView"
          package="org.telegram.messenger" content-desc="" checkable="false" checked="false"
          clickable="false" enabled="true" scrollable="false" long-clickable="false"
          bounds="[40,400][600,460]" />
    <node index="3" text="" resource-id="org.telegram.messenger:id/switchWidget"
          class="android.widget.Switch" package="org.telegram.messenger" content-desc=""
          checkable="true" checked="true" clickable="true" enabled="true" scrollable="false"
          long-clickable="false" bounds="[900,400][1040,460]" />
    <node index="4" text="Работает (127.0.0.1:1443)" resource-id=""
          class="android.widget.TextView" package="org.telegram.messenger" content-desc=""
          checkable="false" checked="false" clickable="false" enabled="true" scrollable="false"
          long-clickable="false" bounds="[40,470][800,520]" />
    <node index="5" text="Маршрут" resource-id="" class="android.widget.TextView"
          package="org.telegram.messenger" content-desc="" checkable="false" checked="false"
          clickable="false" enabled="true" scrollable="false" long-clickable="false"
          bounds="[40,560][400,610]" />
    <node index="6" text="Авто (ByeDPI)" resource-id="" class="android.widget.TextView"
          package="org.telegram.messenger" content-desc="" checkable="false" checked="false"
          clickable="true" enabled="true" scrollable="false" long-clickable="false"
          bounds="[420,560][900,610]" />
    <node index="7" text="" resource-id="" class="android.widget.ScrollView"
          package="org.telegram.messenger" content-desc="" checkable="false" checked="false"
          clickable="false" enabled="true" scrollable="true" long-clickable="false"
          bounds="[0,150][1080,2300]" />
  </node>
</hierarchy>
"""


class ParseTest(unittest.TestCase):
    def test_parse_nodes(self) -> None:
        tree = parse_dump(XML)
        self.assertEqual(tree.package, "org.telegram.messenger")
        self.assertGreaterEqual(len(tree.nodes), 8)
        self.assertIn("Сеть и прокси", tree.texts())

    def test_find_partial_and_exact(self) -> None:
        tree = parse_dump(XML)
        self.assertTrue(tree.find(["прокси"]))
        self.assertFalse(tree.find(["прокси"], exact=True))
        self.assertTrue(tree.find(["WS-прокси"], exact=True))

    def test_find_clickable(self) -> None:
        tree = parse_dump(XML)
        node = tree.first(["WS-прокси"], clickable_only=True)
        self.assertIsNotNone(node)
        self.assertEqual(node.center, ((40 + 600) // 2, (300 + 360) // 2))

    def test_switch_state(self) -> None:
        tree = parse_dump(XML)
        self.assertEqual(tree.switch_state(["Включить WS-прокси"]), "on")

    def test_label_and_value(self) -> None:
        tree = parse_dump(XML)
        label, value = tree.label_and_value(["Маршрут"])
        self.assertEqual(label, "Маршрут")
        self.assertEqual(value, "Авто (ByeDPI)")

    def test_value_when_no_value(self) -> None:
        tree = parse_dump(XML)
        label, value = tree.label_and_value(["Включить WS-прокси"])
        self.assertEqual(label, "Включить WS-прокси")
        self.assertEqual(value, "")

    def test_scrollable(self) -> None:
        tree = parse_dump(XML)
        node = tree.scrollable_node()
        self.assertIsNotNone(node)
        self.assertTrue(node.scrollable)

    def test_missing_text(self) -> None:
        tree = parse_dump(XML)
        self.assertEqual(tree.label_and_value(["Такого нет"]), ("", ""))
        self.assertEqual(tree.switch_state(["Такого нет"]), "unknown")

    def test_bad_xml_is_not_crash(self) -> None:
        tree = parse_dump("мусор вместо xml")
        self.assertEqual(tree.nodes, [])
        tree2 = parse_dump("<hierarchy><node text='x' bounds='[0,0][10,10]'/></hierarchy>")
        self.assertTrue(tree2.nodes)

    def test_helpers(self) -> None:
        self.assertEqual(parse_bounds("[10,20][30,40]"), (10, 20, 30, 40))
        self.assertIsNone(parse_bounds("нет"))
        self.assertEqual(normalize("  Ёлка   тест "), "елка тест")
        node = UiNode(text="Кнопка", bounds=(0, 0, 100, 50))
        self.assertEqual(node.center, (50, 25))
        self.assertTrue(node.matches("кноп"))


class FakeAdb:
    def __init__(self, xml: str) -> None:
        self.xml = xml
        self.taps: list[tuple[int, int]] = []

    def ui_dump(self, retries: int = 3) -> str:
        return self.xml

    def input_tap(self, x: int, y: int) -> None:
        self.taps.append((x, y))

    def input_swipe(self, *a) -> None:  # noqa: ANN002, D401
        pass

    def keyevent(self, code) -> None:
        pass

    def input_text(self, text: str) -> None:
        pass


class UiActionsTest(unittest.TestCase):
    def setUp(self) -> None:
        self.adb = FakeAdb(XML)
        self.ui = Ui(self.adb, Logger(echo=False), pause=0.0)

    def test_dump_cached(self) -> None:
        tree = self.ui.dump()
        self.assertGreater(len(tree.nodes), 0)
        self.assertIs(self.ui.last, tree)

    def test_tap_text(self) -> None:
        self.assertTrue(self.ui.tap_text(["WS-прокси"]))
        self.assertEqual(self.adb.taps, [((40 + 600) // 2, (300 + 360) // 2)])

    def test_tap_missing_not_required(self) -> None:
        self.assertFalse(self.ui.tap_text(["Нет такого"], required=False))

    def test_wait_for_immediate(self) -> None:
        self.assertIsNotNone(self.ui.wait_for(["Сеть и прокси"], timeout=1.0))

    def test_clickable_listing(self) -> None:
        listing = self.ui.clickable_listing()
        self.assertTrue(any("WS-прокси" in (row.get("label") or "") for row in listing))


if __name__ == "__main__":
    unittest.main()
