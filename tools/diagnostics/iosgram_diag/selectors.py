"""Селекторы интерфейса: загрузка, объединение, калибровка, проверка.

Зачем отдельный модуль: тексты интерфейса могут отличаться (другая сборка, другой язык,
обновление приложения). Комплекс не должен «ломаться молча» — он должен сказать, что именно
не найдено, и предложить калибровку.
"""

from __future__ import annotations

import json
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Iterable

from .config import CONFIG_DIR
from .errors import EnvProblem


@dataclass
class Screen:
    key: str
    any: list[str] = field(default_factory=list)

    def detect(self, texts: Iterable[str]) -> bool:
        from .ui import normalize

        haystack = [normalize(t) for t in texts if t]
        return any(any(normalize(n) in h for h in haystack) for n in self.any)


@dataclass
class Element:
    key: str
    texts: list[str] = field(default_factory=list)
    kind: str = "button"          # switch | value_row | button | text
    values: dict[str, list[str]] = field(default_factory=dict)

    def alternatives(self, logical_value: str | None = None) -> list[str]:
        if logical_value and logical_value in self.values:
            return self.values[logical_value]
        return list(self.texts)


class SelectorMap:
    """Карта экранов и элементов + локальные правки пользователя."""

    def __init__(self, data: dict[str, Any]) -> None:
        self.raw = data
        self.app: dict[str, Any] = data.get("app", {})
        self.screens: dict[str, Screen] = {
            k: Screen(key=k, any=list(v.get("any", [])))
            for k, v in data.get("screens", {}).items()
        }
        self.elements: dict[str, Element] = {
            k: Element(
                key=k,
                texts=list(v.get("texts", [])),
                kind=v.get("kind", "button"),
                values={vk: list(vv) for vk, vv in (v.get("values") or {}).items()},
            )
            for k, v in data.get("elements", {}).items()
        }
        self.nav: dict[str, Any] = data.get("nav", {})
        self.status_patterns: dict[str, list[str]] = {
            k: list(v) for k, v in data.get("status_patterns", {}).items()
        }

    # --- доступ --------------------------------------------------------
    @property
    def package(self) -> str:
        return self.app.get("package", "org.telegram.messenger")

    @property
    def launch_component(self) -> str:
        return self.app.get("launch_component",
                            "org.telegram.messenger/org.telegram.ui.LaunchActivity")

    def dialog_ok(self) -> list[str]:
        return list(self.app.get("dialogs_ok", ["Готово", "Done", "OK"]))

    def dialog_cancel(self) -> list[str]:
        return list(self.app.get("dialogs_cancel", ["Отмена", "Cancel"]))

    def screen(self, key: str) -> Screen:
        return self.screens.get(key, Screen(key=key, any=[]))

    def element(self, key: str) -> Element:
        if key not in self.elements:
            raise EnvProblem(f"В карте селекторов нет элемента «{key}». "
                             f"Запустите калибровку: python -m iosgram_diag.cli calibrate")
        return self.elements[key]

    def has(self, key: str) -> bool:
        return key in self.elements

    def update_element_text(self, key: str, texts: list[str]) -> None:
        el = self.elements.setdefault(key, Element(key=key, texts=list(texts)))
        el.texts = list(texts)

    def to_dict(self) -> dict[str, Any]:
        data = json.loads(json.dumps(self.raw))  # глубокая копия
        elems = data.setdefault("elements", {})
        for key, el in self.elements.items():
            node = elems.setdefault(key, {})
            node["texts"] = list(el.texts)
            node["kind"] = el.kind
            if el.values:
                node["values"] = {k: list(v) for k, v in el.values.items()}
        return data

    def save_local(self) -> Path:
        path = CONFIG_DIR / "selectors.local.json"
        with open(path, "w", encoding="utf-8") as fh:
            json.dump(self.to_dict(), fh, ensure_ascii=False, indent=2)
        return path


def load_selectors(log=None) -> SelectorMap:
    """Читает selectors.json, затем накладывает selectors.local.json."""
    base_path = CONFIG_DIR / "selectors.json"
    try:
        with open(base_path, "r", encoding="utf-8") as fh:
            base = json.load(fh)
    except FileNotFoundError as e:
        raise EnvProblem(f"Не найден файл селекторов {base_path}") from e
    except json.JSONDecodeError as e:
        raise EnvProblem(f"Повреждён selectors.json: {e}") from e
    local_path = CONFIG_DIR / "selectors.local.json"
    if local_path.exists():
        try:
            with open(local_path, "r", encoding="utf-8") as fh:
                local = json.load(fh)
            base.setdefault("elements", {}).update(local.get("elements", {}))
            base.setdefault("screens", {}).update(local.get("screens", {}))
            base.setdefault("nav", {}).update(local.get("nav", {}))
            if log:
                log.info("Применены локальные правки селекторов (selectors.local.json)")
        except json.JSONDecodeError as e:
            if log:
                log.warn(f"selectors.local.json повреждён, игнорирую: {e}")
    return SelectorMap(base)


def guess_selector_candidates(screen_texts: list[str]) -> list[str]:
    """Подсказка при калибровке: какие новые тексты появились на экране."""
    skip = ("", " ", "\u200b")
    out: list[str] = []
    for t in screen_texts:
        if t in skip:
            continue
        if len(t) > 80:
            continue
        if t not in out:
            out.append(t)
    return out
