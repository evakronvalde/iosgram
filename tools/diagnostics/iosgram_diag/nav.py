"""Навигация по приложению и «ручки» управления через интерфейс.

Главная идея: ни одно нажатие не считается успешным, пока мы не ПРОЧИТАЛИ экран и не
убедились, что состояние изменилось. Поэтому каждая операция возвращает не «я нажал»,
а подтверждённое состояние (например, «WS-прокси: включён», «Маршрут: Только Cloudflare»).

Если автоматика не смогла пройти шаг, вызывается «страховка» — просьба к пользователю
выполнить ровно одно действие; после этого комплекс сам продолжает (ТЗ, раздел 14).
"""

from __future__ import annotations

import time
from dataclasses import dataclass
from typing import Sequence

from .errors import AdbError, StepFailed
from .selectors import SelectorMap
from .ui import Ui, UiTree, normalize


@dataclass
class ScreenState:
    screen: str
    texts: list[str]
    dump: UiTree


class Navigator:
    def __init__(self, adb, ui: Ui, sel: SelectorMap, log, interaction=None) -> None:
        self.adb = adb
        self.ui = ui
        self.sel = sel
        self.log = log
        self.interaction = interaction

    # ------------------------------------------------------------------
    # определение экрана
    # ------------------------------------------------------------------
    def detect_screen(self, tree: UiTree | None = None) -> str:
        tree = tree or self.ui.dump()
        texts = tree.texts()
        # порядок важен: более специфичные экраны проверяем раньше
        for key in ("byedpi", "ws_proxy", "features", "proxy_list", "settings", "main", "launcher"):
            if self.sel.screen(key).detect(texts):
                return key
        return "unknown"

    def current_state(self) -> ScreenState:
        tree = self.ui.dump()
        return ScreenState(screen=self.detect_screen(tree), texts=tree.texts(), dump=tree)

    # ------------------------------------------------------------------
    # базовые переходы
    # ------------------------------------------------------------------
    def launch_app(self, timeout: float = 25.0) -> bool:
        comp = self.sel.launch_component
        self.log.step(f"Открываю приложение: {comp}")
        try:
            self.adb.am_start(comp)
        except AdbError as e:
            raise StepFailed(f"Не удалось запустить приложение: {e}") from e
        markers = self.sel.screen("main").any + ["Чаты", "Chats", "Настройки", "Settings"]
        if self.ui.wait_for(markers, timeout=timeout):
            return True
        # иногда приложение открывается на экране входа/заставки — не считаем это фатальным
        self.log.warn("Главный экран не определился за отведённое время")
        return False

    def ensure_main(self, attempts: int = 4) -> bool:
        for _ in range(attempts):
            state = self.current_state()
            if state.screen in ("main", "settings"):
                return True
            self.ui.back(times=1, settle=0.7)
        return self.launch_app()

    def open_settings(self) -> bool:
        state = self.current_state()
        if state.screen == "settings":
            return True
        if state.screen != "main":
            self.ensure_main()
            state = self.current_state()
        labels = self.sel.screen("settings").any + ["Настройки", "Settings"]
        node = self.ui.find_scroll(labels, max_scrolls=1)
        if node:
            self.ui.tap_node(node)
        else:
            # запасной вариант: правая нижняя вкладка (в iOS-подобном UI это «Настройки»)
            w, h = self.adb.screen_size()
            self.log.warn("Кнопка «Настройки» не найдена по тексту — нажимаю правую нижнюю вкладку")
            self.adb.input_tap(int(w * 0.88), int(h * 0.96))
            time.sleep(1.2)
        return bool(self.ui.wait_for(self.sel.screen("settings").any, timeout=12))

    def open_features(self) -> bool:
        if self.current_state().screen == "features":
            return True
        if not self.open_settings():
            self.log.warn("Не удалось открыть «Настройки»")
        labels = ["Функции iOSgram", "iOSgram Features"]
        node = self.ui.find_scroll(labels, max_scrolls=6)
        if node is None:
            # через поиск настроек
            if self._settings_search("iOSgram"):
                node = self.ui.find_scroll(labels, max_scrolls=3)
        if node is None:
            raise StepFailed(
                "Не нашёл пункт «Функции iOSgram» в настройках. Проверьте, что установлена "
                "сборка iOSGram (не обычный Telegram), и запустите калибровку селекторов.")
        self.ui.tap_node(node)
        if not self.ui.wait_for(self.sel.screen("features").any, timeout=12):
            raise StepFailed("Экран «Функции iOSgram» не открылся")
        return True

    def _settings_search(self, query: str) -> bool:
        search_labels = ["Поиск", "Search", "Найти"]
        node = self.ui.dump().first(search_labels)
        if node is None:
            return False
        self.ui.tap_node(node)
        time.sleep(0.8)
        self.ui.type_text(query)
        time.sleep(1.5)
        return True

    def open_ws_proxy(self) -> bool:
        state = self.current_state()
        if state.screen == "ws_proxy":
            return True
        self.open_features()
        node = self.ui.find_scroll(["WS-прокси", "WS Proxy"], max_scrolls=6)
        if node is None:
            raise StepFailed("Не нашёл пункт «WS-прокси» на экране «Функции iOSgram».")
        self.ui.tap_node(node)
        if not self.ui.wait_for(self.sel.screen("ws_proxy").any, timeout=12):
            raise StepFailed("Экран WS-прокси не открылся")
        return True

    def open_byedpi(self) -> bool:
        state = self.current_state()
        if state.screen == "byedpi":
            return True
        if state.screen in ("ws_proxy",):
            self.ui.back(times=1)
        self.open_features()
        node = self.ui.find_scroll(["Обход блокировок (ByeDPI)", "DPI Bypass (ByeDPI)"], max_scrolls=6)
        if node is None:
            raise StepFailed("Не нашёл пункт «Обход блокировок (ByeDPI)» на экране «Функции iOSgram».")
        self.ui.tap_node(node)
        if not self.ui.wait_for(self.sel.screen("byedpi").any, timeout=12):
            raise StepFailed("Экран ByeDPI не открылся")
        return True

    def back_to_features(self) -> None:
        for _ in range(2):
            if self.detect_screen() == "features":
                return
            self.ui.back(times=1, settle=0.8)

    # ------------------------------------------------------------------
    # чтение / установка строк настроек
    # ------------------------------------------------------------------
    def read_row(self, element_key: str) -> tuple[str, str]:
        el = self.sel.element(element_key)
        tree = self.ui.dump()
        node = tree.first(el.texts)
        if node is None:
            node = self.ui.find_scroll(el.texts, max_scrolls=4)
            if node is None:
                raise StepFailed(f"Строка «{el.texts[0]}» не найдена на экране")
            tree = self.ui.last
        label, value = tree.label_and_value(el.texts)
        return label or (el.texts[0] if el.texts else ""), value

    def read_switch(self, element_key: str) -> str:
        el = self.sel.element(element_key)
        tree = self.ui.dump()
        state = tree.switch_state(el.texts)
        if state == "unknown":
            node = self.ui.find_scroll(el.texts, max_scrolls=4)
            if node is not None:
                state = self.ui.last.switch_state(el.texts)
        return state

    def set_switch(self, element_key: str, want_on: bool, verify_attempts: int = 3) -> bool:
        """Включает/выключает переключатель и ПРОВЕРЯЕТ результат чтением экрана."""
        el = self.sel.element(element_key)
        target = "on" if want_on else "off"
        for attempt in range(1, verify_attempts + 1):
            state = self.read_switch(element_key)
            if state == target:
                self.log.info(f"{el.texts[0]}: {'включено' if want_on else 'выключено'} ✓")
                return True
            if state == "unknown":
                self.log.warn(f"Не удалось прочитать состояние «{el.texts[0]}» — пробую нажать")
            node = self.ui.find_scroll(el.texts, max_scrolls=4)
            if node is None:
                raise StepFailed(f"Переключатель «{el.texts[0]}» не найден")
            self.ui.tap_node(node, settle=1.6)
            for _ in range(6):
                time.sleep(0.9)
                if self.read_switch(element_key) == target:
                    self.log.info(f"{el.texts[0]}: применено ✓ (попытка {attempt})")
                    return True
        self.log.error(f"Не удалось переключить «{el.texts[0]}» в положение "
                       f"{'вкл' if want_on else 'выкл'} после {verify_attempts} попыток")
        return False

    def choose_value(self, element_key: str, value_key: str, verify_attempts: int = 2) -> bool:
        """Выбирает значение в диалоге (Маршрут, Тип, Режим ByeDPI) и проверяет подпись."""
        el = self.sel.element(element_key)
        wanted = el.alternatives(value_key)
        for attempt in range(1, verify_attempts + 1):
            node = self.ui.find_scroll(el.texts, max_scrolls=4)
            if node is None:
                raise StepFailed(f"Строка «{el.texts[0]}» не найдена")
            self.ui.tap_node(node, settle=1.4)
            option = self.ui.dump().first(wanted, exact=False)
            if option is None:
                self.log.warn(f"В диалоге нет варианта {wanted}. Доступные: "
                              f"{self.ui.last.texts()[:12]}")
                self.ui.back(times=1)
                continue
            self.ui.tap_node(option, settle=1.4)
            time.sleep(0.5)
            _, value = self.read_row(element_key)
            if any(normalize(w) in normalize(value) for w in wanted):
                self.log.info(f"{el.texts[0]}: выбрано «{wanted[0]}» ✓")
                return True
            self.log.warn(f"После выбора подпись «{value}» не совпала с «{wanted[0]}» "
                          f"(попытка {attempt})")
        return False

    def open_dialog_and_read(self, element_key: str, settle: float = 1.2) -> list[str]:
        """Открывает диалог/шит по строке и возвращает тексты, затем закрывает."""
        el = self.sel.element(element_key)
        node = self.ui.find_scroll(el.texts, max_scrolls=4)
        if node is None:
            raise StepFailed(f"Строка «{el.texts[0]}» не найдена")
        self.ui.tap_node(node, settle=settle)
        texts = self.ui.dump().texts()
        return texts

    def dismiss_dialog(self) -> None:
        tree = self.ui.dump()
        btn = tree.first(self.sel.dialog_ok(), exact=False)
        if btn is not None and btn.clickable:
            self.ui.tap_node(btn, settle=0.8)
        else:
            self.ui.back(times=1, settle=0.6)

    # ------------------------------------------------------------------
    # «страховка»: попросить пользователя, если автоматика не справилась
    # ------------------------------------------------------------------
    def rescue(self, title: str, message: str, verify_markers: Sequence[str],
               timeout_s: float = 240.0) -> bool:
        """Просит пользователя выполнить действие и ждёт, пока экран не станет нужным."""
        if self.interaction is None:
            return False
        want = list(verify_markers)

        def verify() -> bool:
            return self.ui.screen_contains(want)

        ok = self.interaction.wait_for_user(title, message, verify=verify, timeout_s=timeout_s)
        if ok:
            self.log.info(f"Пользователь подтвердил шаг: {title}")
        else:
            self.log.warn(f"Шаг «{title}» остался невыполненным (ожидает пользователя)")
        return ok

    def save_screenshot(self, path, name: str) -> str | None:
        try:
            shot = self.adb.screenshot(path / name)
            return str(shot) if shot else None
        except AdbError as e:
            self.log.debug(f"скриншот не получился: {e}")
            return None
