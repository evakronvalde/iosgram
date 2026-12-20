"""Типы исключений комплекса.

Смысл разделения: разные классы ошибок по-разному влияют на прогон.
- Диагностическая ошибка одного теста НЕ должна уничтожать результаты остальных.
- Нарушение безопасности (Private DNS, VPN, root) — немедленная остановка.
- Потеря ADB — пауза с попыткой переподключения, а не падение.
"""

from __future__ import annotations


class DiagError(Exception):
    """Базовая ошибка комплекса."""


class EnvProblem(DiagError):
    """Проблема окружения Windows: нет Python/ADB/папки и т.п."""


class AdbError(DiagError):
    """Команда ADB завершилась ошибкой."""

    def __init__(self, message: str, cmd: str = "", stderr: str = "", rc: int | None = None):
        super().__init__(message)
        self.cmd = cmd
        self.stderr = stderr
        self.rc = rc


class AdbLost(DiagError):
    """Устройство отключилось / ADB-сессия потеряна."""


class SafeStop(DiagError):
    """Сработала защита: действие запрещено правилами ТЗ (Private DNS, VPN, root...)."""


class StepFailed(DiagError):
    """Отдельный шаг диагностики провален; прогон продолжается."""


class StepSkipped(DiagError):
    """Шаг пропущен: нет ресурса/условия (например, на устройстве нет perfetto)."""


class UserAbort(DiagError):
    """Пользователь нажал «Стоп»."""
