"""Работа с интерфейсом Android без root: uiautomator dump → поиск → тап.

Почему так: приложение iOSGram — release-сборка (не debuggable), поэтому читать/править его
SharedPreferences напрямую нельзя. Единственный законный способ менять настройки и проверять
состояние — через сам интерфейс. `uiautomator dump` даёт XML-дерево экрана с текстами,
флажками и координатами; по нему мы:

  * находим элементы по тексту/описанию (русский и английский варианты);
  * тапаем по центру найденного прямоугольника;
  * читаем состояние переключателя (checked);
  * читаем «подпись значения» строки (например, «Работает (127.0.0.1:1443)»).

Это честная проверка: мы видим то же, что видит пользователь.
"""

from __future__ import annotations

import re
import time
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field
from typing import Sequence

from .errors import AdbError, StepFailed

_BOUNDS_RE = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")
CHECKED_WORDS_ON = ("вкл", "включ", "on", "да", "yes", "✓")
CHECKED_WORDS_OFF = ("выкл", "отключ", "off", "нет", "no", "✗", "—")


def parse_bounds(text: str) -> tuple[int, int, int, int] | None:
    m = _BOUNDS_RE.search(text or "")
    if not m:
        return None
    return (int(m.group(1)), int(m.group(2)), int(m.group(3)), int(m.group(4)))


def normalize(text: str | None) -> str:
    """Нормализация для сравнения: нижний регистр, без лишних пробелов и «ё»."""
    if not text:
        return ""
    s = re.sub(r"\s+", " ", text.replace("ё", "е").replace("Ё", "Е")).strip().lower()
    return s


@dataclass
class UiNode:
    text: str = ""
    desc: str = ""
    resource_id: str = ""
    cls: str = ""
    package: str = ""
    clickable: bool = False
    long_clickable: bool = False
    checkable: bool = False
    checked: bool = False
    enabled: bool = True
    selected: bool = False
    scrollable: bool = False
    bounds: tuple[int, int, int, int] = (0, 0, 0, 0)
    depth: int = 0
    index: int = 0

    @property
    def label(self) -> str:
        return self.text or self.desc

    @property
    def center(self) -> tuple[int, int]:
        x1, y1, x2, y2 = self.bounds
        return ((x1 + x2) // 2, (y1 + y2) // 2)

    @property
    def area(self) -> int:
        x1, y1, x2, y2 = self.bounds
        return max(0, x2 - x1) * max(0, y2 - y1)

    def matches(self, needle: str, exact: bool = False) -> bool:
        n = normalize(needle)
        if not n:
            return False
        for candidate in (self.text, self.desc, self.resource_id):
            c = normalize(candidate)
            if not c:
                continue
            if (c == n) if exact else (n in c):
                return True
        return False


@dataclass
class UiTree:
    nodes: list[UiNode] = field(default_factory=list)
    raw_xml: str = ""
    package: str = ""

    # --- поиск ---------------------------------------------------------
    def find(self, needles: Sequence[str], exact: bool = False,
             clickable_only: bool = False) -> list[UiNode]:
        out = []
        for node in self.nodes:
            if clickable_only and not (node.clickable or node.long_clickable):
                continue
            if any(node.matches(n, exact=exact) for n in needles):
                out.append(node)
        return out

    def first(self, needles: Sequence[str], exact: bool = False,
              clickable_only: bool = False) -> UiNode | None:
        found = self.find(needles, exact=exact, clickable_only=clickable_only)
        return found[0] if found else None

    def has_any(self, needles: Sequence[str]) -> bool:
        return bool(self.find(needles))

    def texts(self) -> list[str]:
        out: list[str] = []
        for node in self.nodes:
            for value in (node.text, node.desc):
                if value and value not in out:
                    out.append(value)
        return out

    def dump_text(self) -> str:
        return "\n".join(self.texts())

    # --- состояние строки / переключателя ------------------------------
    def row_for(self, label_needles: Sequence[str], max_dy: int = 120,
                exact: bool = False) -> list[UiNode]:
        """Все узлы, попадающие в «строку» с искомой подписью.

        Строка определяется ПЕРЕСЕЧЕНИЕМ по вертикали, а не расстоянием между центрами:
        иначе соседняя строка списка (шаг между ними бывает меньше 120 px) попадает
        в «значение» и отчёт получает чужой текст. Для узлов с нулевой высотой
        (бывает у контейнеров) остаётся запасной вариант по расстоянию.
        """
        anchor = self.first(label_needles, exact=exact)
        if not anchor:
            return []
        x1, y1, _, y2 = anchor.bounds
        cy = (y1 + y2) // 2
        same_row = []
        for node in self.nodes:
            nx1, ny1, nx2, ny2 = node.bounds
            h_anchor = y2 - y1
            h_node = ny2 - ny1
            h_min = min(h_anchor, h_node)
            if h_min > 0:
                overlap = min(y2, ny2) - max(y1, ny1)
                if overlap >= 0.5 * h_min:
                    same_row.append(node)
            else:
                ncy = (ny1 + ny2) // 2
                if abs(ncy - cy) <= max_dy:
                    same_row.append(node)
        same_row.sort(key=lambda n: n.bounds[0])
        return same_row

    def label_and_value(self, label_needles: Sequence[str],
                        exact: bool = False) -> tuple[str, str]:
        """Возвращает (подпись, значение) для строки настроек.

        В интерфейсе iOSGram строка — это UItem.asCheck/asButton: слева название,
        справа значение (для переключателя значения может не быть — тогда читаем
        сам флажок).
        """
        anchor = self.first(label_needles, exact=exact)
        if not anchor:
            return "", ""
        label = anchor.label
        row = self.row_for(label_needles, exact=exact)
        candidates = [
            n for n in row
            if n is not anchor and n.label and normalize(n.label) != normalize(label)
            and n.bounds[0] >= anchor.bounds[0]
        ]
        # значение обычно правее и мельче; берём самый правый непустой текст
        candidates.sort(key=lambda n: n.bounds[0], reverse=True)
        value = candidates[0].label if candidates else ""
        return label, value

    def switch_state(self, label_needles: Sequence[str], exact: bool = False) -> str:
        """Возвращает "on" | "off" | "unknown" для переключателя строки."""
        row = self.row_for(label_needles, exact=exact)
        for node in row:
            if node.checkable:
                return "on" if node.checked else "off"
        for node in row:
            low = normalize(node.label)
            if not low:
                continue
            if any(low.startswith(w) or low == w for w in CHECKED_WORDS_ON):
                return "on"
            if any(low.startswith(w) or low == w for w in CHECKED_WORDS_OFF):
                return "off"
        return "unknown"

    def scrollable_node(self) -> UiNode | None:
        scrollables = [n for n in self.nodes if n.scrollable and n.area > 0]
        if not scrollables:
            return None
        scrollables.sort(key=lambda n: n.area, reverse=True)
        return scrollables[0]


def parse_dump(xml_text: str) -> UiTree:
    """Разбирает XML от uiautomator в плоский список узлов."""
    tree = UiTree(raw_xml=xml_text)
    if not xml_text or "<hierarchy" not in xml_text:
        return tree
    try:
        root = ET.fromstring(xml_text.strip())
    except ET.ParseError:
        # иногда uiautomator отдаёт лишний мусор до/после XML
        start = xml_text.find("<?xml")
        end = xml_text.rfind("</hierarchy>")
        if start < 0 or end < 0:
            return tree
        try:
            root = ET.fromstring(xml_text[start:end + len("</hierarchy>")])
        except ET.ParseError:
            return tree

    index = 0

    def walk(el: ET.Element, depth: int) -> None:
        nonlocal index
        attrs = el.attrib
        bounds = parse_bounds(attrs.get("bounds", "")) or (0, 0, 0, 0)
        node = UiNode(
            text=attrs.get("text", "") or "",
            desc=attrs.get("content-desc", "") or "",
            resource_id=attrs.get("resource-id", "") or "",
            cls=attrs.get("class", "") or "",
            package=attrs.get("package", "") or "",
            clickable=attrs.get("clickable") == "true",
            long_clickable=attrs.get("long-clickable") == "true",
            checkable=attrs.get("checkable") == "true",
            checked=attrs.get("checked") == "true",
            enabled=attrs.get("enabled", "true") == "true",
            selected=attrs.get("selected") == "true",
            scrollable=attrs.get("scrollable") == "true",
            bounds=bounds,
            depth=depth,
            index=index,
        )
        index += 1
        if node.text or node.desc or node.checkable or node.clickable or node.scrollable:
            tree.nodes.append(node)
        if not tree.package and node.package:
            tree.package = node.package
        for child in list(el):
            walk(child, depth + 1)

    walk(root, 0)
    return tree


class Ui:
    """Высокоуровневые действия над интерфейсом."""

    def __init__(self, adb, log, pause: float = 0.9) -> None:
        self.adb = adb
        self.log = log
        self.pause = pause
        self._last_tree: UiTree | None = None

    # --- чтение --------------------------------------------------------
    def dump(self, retries: int = 3) -> UiTree:
        xml_text = self.adb.ui_dump(retries=retries)
        tree = parse_dump(xml_text)
        self._last_tree = tree
        self.log.debug(f"UI: {len(tree.nodes)} узлов, пакет {tree.package or '?'}")
        return tree

    @property
    def last(self) -> UiTree:
        return self._last_tree or UiTree()

    def wait_for(self, needles: Sequence[str], timeout: float = 12.0,
                 poll: float = 1.0) -> UiTree | None:
        """Ждёт появления любого из текстов (экран загрузился)."""
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            tree = self.dump(retries=2)
            if tree.has_any(needles):
                return tree
            time.sleep(poll)
        return None

    def screen_contains(self, needles: Sequence[str]) -> bool:
        try:
            return self.dump(retries=1).has_any(needles)
        except AdbError:
            return False

    # --- действия ------------------------------------------------------
    def tap_node(self, node: UiNode, settle: float | None = None) -> None:
        x, y = node.center
        self.log.debug(f"тап «{node.label[:40]}» в ({x},{y})")
        self.adb.input_tap(x, y)
        time.sleep(settle if settle is not None else self.pause)

    def tap_text(self, needles: Sequence[str], exact: bool = False,
                 settle: float | None = None, required: bool = True) -> bool:
        tree = self.dump()
        node = tree.first(needles, exact=exact)
        if node is None and not exact:
            node = tree.first(needles, exact=True)
        if node is None:
            if required:
                raise StepFailed(f"На экране нет элемента: {list(needles)[:3]}")
            return False
        self.tap_node(node, settle=settle)
        return True

    def back(self, times: int = 1, settle: float | None = None) -> None:
        for _ in range(times):
            self.adb.keyevent("KEYCODE_BACK")
            time.sleep(settle if settle is not None else 0.6)

    def scroll_down(self, steps: int = 1) -> None:
        """Прокрутка списка вниз (свайп от нижней части к верхней)."""
        tree = self.dump()
        node = tree.scrollable_node()
        w, h = self.adb.screen_size()
        if node:
            x1, y1, x2, y2 = node.bounds
            cx = (x1 + x2) // 2
            self.adb.input_swipe(cx, int(y2 - (y2 - y1) * 0.2), cx, int(y1 + (y2 - y1) * 0.2), 400)
        else:
            self.adb.input_swipe(w // 2, int(h * 0.75), w // 2, int(h * 0.35), 400)
        time.sleep(self.pause)

    def scroll_until(self, needles: Sequence[str], max_scrolls: int = 8) -> UiNode | None:
        for _ in range(max_scrolls):
            tree = self.dump()
            node = tree.first(needles)
            if node:
                return node
            self.scroll_down()
        return None

    def find_scroll(self, needles: Sequence[str], max_scrolls: int = 8) -> UiNode | None:
        return self.scroll_until(needles, max_scrolls=max_scrolls)

    def type_text(self, text: str) -> None:
        self.adb.input_text(text)
        time.sleep(self.pause)

    def screenshot(self, path, name: str = "") -> str | None:
        try:
            p = self.adb.screenshot(path)
            return str(p) if p else None
        except AdbError:
            return None

    # --- диагностика селекторов ---------------------------------------
    def clickable_listing(self) -> list[dict[str, object]]:
        """Список кликабельных элементов — для «калибровки» селекторов пользователем."""
        tree = self.dump()
        out = []
        for node in tree.nodes:
            if node.clickable or node.long_clickable:
                out.append({
                    "label": node.label,
                    "class": node.cls.rsplit(".", 1)[-1],
                    "checkable": node.checkable,
                    "checked": node.checked,
                    "bounds": node.bounds,
                })
        return out
