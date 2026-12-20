"""Взаимодействие с пользователем (единый интерфейс для консоли и GUI).

Зачем: у ТЗ есть требование «если для теста нужно моё действие — объясни только этот шаг,
остальное автоматизируй». Поэтому все возможные ручные шаги идут через один интерфейс:

  * console-реализация читает ввод из терминала;
  * GUI-реализация показывает диалог и ждёт нажатия кнопки;
  * «автопилот» (headless/CI) отвечает значениями по умолчанию и НИЧЕГО не делает
    деструктивного, а шаг помечает как «требует пользователя».

Это позволяет запускать один и тот же сценарий в трёх режимах и честно писать в отчёте,
что именно было автоматизировано, а что ждало человека.
"""

from __future__ import annotations

import threading
from dataclasses import dataclass, field
from typing import Callable

from .errors import UserAbort


@dataclass
class Question:
    title: str
    message: str
    options: list[tuple[str, str]] = field(default_factory=list)  # (id, подпись)
    default: str | None = None
    free_text: bool = False
    danger: bool = False


class Interaction:
    """Базовый интерфейс. По умолчанию — «неинтерактивный» режим."""

    def __init__(self) -> None:
        self.log: list[str] = []
        self.answers: dict[str, str] = {}
        self._abort = threading.Event()
        self.headless = True

    # --- уведомления ---------------------------------------------------
    def notify(self, title: str, message: str, level: str = "info") -> None:
        self.log.append(f"{title}: {message}")

    def ask(self, q: Question) -> str | None:
        """Возвращает id выбранного варианта, свободный текст или None."""
        if q.default is not None:
            self.answers[q.title] = q.default
            return q.default
        self.answers[q.title] = "(нет ответа: неинтерактивный режим)"
        return None

    def confirm(self, title: str, message: str, danger: bool = False) -> bool:
        return self.ask(Question(title=title, message=message,
                                 options=[("yes", "Да"), ("no", "Нет")],
                                 default="no", danger=danger)) == "yes"

    def wait_for_user(self, title: str, message: str,
                      verify: Callable[[], bool] | None = None,
                      timeout_s: float = 300.0, poll_s: float = 2.0) -> bool:
        """Просит пользователя выполнить действие и проверить результат.

        headless-режим возвращает False (шаг честно помечается «ожидает пользователя»).
        """
        if self.headless:
            self.answers[title] = "headless: шаг требует пользователя"
            return False
        return self._wait(title, message, verify, timeout_s, poll_s)

    # --- отмена --------------------------------------------------------
    def request_abort(self) -> None:
        self._abort.set()

    @property
    def aborted(self) -> bool:
        return self._abort.is_set()

    def check_abort(self) -> None:
        if self._abort.is_set():
            raise UserAbort("Пользователь остановил прогон")

    # --- переопределяемая часть ---------------------------------------
    def _wait(self, title: str, message: str, verify: Callable[[], bool] | None,
              timeout_s: float, poll_s: float) -> bool:
        return False


class ConsoleInteraction(Interaction):
    """Консольный режим: понятные вопросы на русском, ввод с клавиатуры."""

    def __init__(self) -> None:
        super().__init__()
        self.headless = False

    def notify(self, title: str, message: str, level: str = "info") -> None:
        mark = {"info": "•", "warn": "!", "error": "✗", "ok": "✓"}.get(level, "•")
        print(f"\n{mark} {title}\n{message}\n", flush=True)
        self.log.append(f"{title}: {message}")

    def ask(self, q: Question) -> str | None:
        self.notify(q.title, q.message, "warn" if q.danger else "info")
        if not q.options:
            raw = input("Введите ответ (или пустую строку, чтобы пропустить): ").strip()
            self.answers[q.title] = raw
            return raw or None
        for i, (oid, label) in enumerate(q.options, 1):
            print(f"  {i}. {label}")
        if q.free_text:
            print("  (можно ввести свой вариант текстом)")
        while True:
            raw = input(f"Выберите номер [1-{len(q.options)}]"
                        + (f" или Enter — по умолчанию «{q.default}»:" if q.default else ": ")).strip()
            if not raw:
                if q.default:
                    self.answers[q.title] = q.default
                    return q.default
                continue
            if q.free_text and not raw.isdigit():
                self.answers[q.title] = raw
                return raw
            if raw.isdigit() and 1 <= int(raw) <= len(q.options):
                oid = q.options[int(raw) - 1][0]
                self.answers[q.title] = oid
                return oid
            print("  Не понял ответ, попробуйте ещё раз.")

    def _wait(self, title: str, message: str, verify: Callable[[], bool] | None,
              timeout_s: float, poll_s: float) -> bool:
        import time

        self.notify(title, message + "\n\nКогда сделаете — нажмите Enter. Чтобы пропустить шаг, "
                                    "введите «пропустить».", "warn")
        raw = input().strip().lower()
        if raw in ("пропустить", "skip", "s", "н"):
            self.answers[title] = "пропущено пользователем"
            return False
        if verify is None:
            self.answers[title] = "выполнено (без автопроверки)"
            return True
        deadline = time.monotonic() + timeout_s
        while time.monotonic() < deadline:
            self.check_abort()
            try:
                if verify():
                    self.answers[title] = "подтверждено автоматической проверкой"
                    print("✓ Проверка подтвердила результат.")
                    return True
            except Exception as e:  # noqa: BLE001
                print(f"  проверка пока не проходит: {e}")
            print(f"  ждём подтверждения… (осталось {int(deadline - time.monotonic())} с)")
            time.sleep(poll_s)
        self.answers[title] = "не подтверждено за отведённое время"
        return False


class HeadlessInteraction(Interaction):
    """Без пользователя: для автотестов и проверки логики разработчиком."""

    def __init__(self, answers: dict[str, str] | None = None) -> None:
        super().__init__()
        self.headless = True
        self.answers = dict(answers or {})


class ScriptedInteraction(Interaction):
    """Отвечает заранее заданной последовательностью (для тестов GUI/сценариев)."""

    def __init__(self, script: list[str]) -> None:
        super().__init__()
        self.headless = False
        self.script = list(script)
        self.calls: list[Question] = []

    def ask(self, q: Question) -> str | None:
        self.calls.append(q)
        if not self.script:
            self.answers[q.title] = "(скрипт исчерпан)"
            return q.default
        val = self.script.pop(0)
        self.answers[q.title] = val
        return val
