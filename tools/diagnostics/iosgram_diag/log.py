"""Журналирование комплекса.

Требование ТЗ (раздел 16): все данные имеют согласованные метки времени,
чтобы можно было сопоставить действие пользователя, переключение механизма,
изменение процесса, сетевую ошибку и изменение потребления ресурсов.

Поэтому:
- каждая запись пишется в консоль, в текстовый лог и в JSONL-«журнал событий»;
- метка времени содержит и локальное время с миллисекундами, и UTC, и
  монотонные секунды от старта прогона (для точной стыковки с logcat);
- событие может нести произвольные поля (JSON-безопасные).
"""

from __future__ import annotations

import json
import os
import sys
import threading
import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

LEVELS = {"DEBUG": 10, "INFO": 20, "STEP": 25, "WARN": 30, "ERROR": 40, "CRITICAL": 50}

_LEVEL_MARK = {
    "DEBUG": "·",
    "INFO": "•",
    "STEP": "→",
    "WARN": "!",
    "ERROR": "✗",
    "CRITICAL": "!!!",
}


@dataclass
class Event:
    """Одно событие журнала."""

    t_local: str
    t_utc: str
    t_mono: float
    level: str
    kind: str
    message: str
    fields: dict[str, Any] = field(default_factory=dict)

    def as_dict(self) -> dict[str, Any]:
        d = {
            "t_local": self.t_local,
            "t_utc": self.t_utc,
            "t_mono_s": round(self.t_mono, 3),
            "level": self.level,
            "kind": self.kind,
            "msg": self.message,
        }
        if self.fields:
            d["fields"] = self.fields
        return d


class Logger:
    """Потокобезопасный журнал прогона."""

    def __init__(
        self,
        run_dir: Path | None = None,
        echo: bool = True,
        min_level: str = "INFO",
        mirror: Any = None,
    ) -> None:
        self._lock = threading.Lock()
        self.echo = echo
        self.min_level = LEVELS.get(min_level.upper(), 20)
        self.start_monotonic = time.monotonic()
        self.start_wall = time.time()
        self.run_dir = Path(run_dir) if run_dir else None
        self.events: list[Event] = []
        self._txt_fh = None
        self._json_fh = None
        self._mirror = mirror  # callable(level:str, text:str) — для GUI
        if self.run_dir:
            self.run_dir.mkdir(parents=True, exist_ok=True)
            self._txt_fh = open(self.run_dir / "run.log", "a", encoding="utf-8", buffering=1)
            self._json_fh = open(self.run_dir / "events.jsonl", "a", encoding="utf-8", buffering=1)

    # -- внутреннее ------------------------------------------------------
    def _emit(self, level: str, kind: str, message: str, fields: dict[str, Any]) -> Event:
        now = datetime.now().astimezone()
        ev = Event(
            t_local=now.strftime("%Y-%m-%d %H:%M:%S.%f")[:-3],
            t_utc=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.%f")[:-3] + "Z",
            t_mono=time.monotonic() - self.start_monotonic,
            level=level,
            kind=kind,
            message=message,
            fields=dict(fields),
        )
        with self._lock:
            self.events.append(ev)
            line = f"[{ev.t_local}] [{ev.t_mono:8.3f}s] {_LEVEL_MARK.get(level, ' '):>3} {message}"
            if fields:
                line += "  " + json.dumps(fields, ensure_ascii=False, default=str)
            if self.echo and LEVELS.get(level, 20) >= self.min_level:
                try:
                    print(line, flush=True)
                except UnicodeEncodeError:  # консоль Windows в не-UTF8 кодовой странице
                    print(line.encode("ascii", "replace").decode("ascii"), flush=True)
            if self._txt_fh:
                try:
                    self._txt_fh.write(line + "\n")
                except OSError:
                    pass
            if self._json_fh:
                try:
                    self._json_fh.write(json.dumps(ev.as_dict(), ensure_ascii=False, default=str) + "\n")
                except OSError:
                    pass
            mirror = self._mirror
        if mirror:
            try:
                mirror(level, message)
            except Exception:
                pass
        return ev

    # -- публичный интерфейс --------------------------------------------
    def debug(self, msg: str, **fields: Any) -> Event:
        return self._emit("DEBUG", "debug", msg, fields)

    def info(self, msg: str, **fields: Any) -> Event:
        return self._emit("INFO", "info", msg, fields)

    def step(self, msg: str, **fields: Any) -> Event:
        return self._emit("STEP", "step", msg, fields)

    def warn(self, msg: str, **fields: Any) -> Event:
        return self._emit("WARN", "warn", msg, fields)

    def error(self, msg: str, **fields: Any) -> Event:
        return self._emit("ERROR", "error", msg, fields)

    def critical(self, msg: str, **fields: Any) -> Event:
        return self._emit("CRITICAL", "critical", msg, fields)

    def event(self, kind: str, msg: str, **fields: Any) -> Event:
        """Произвольное типизированное событие (например, kind="action")."""
        return self._emit("INFO", kind, msg, fields)

    def close(self) -> None:
        for fh in (self._txt_fh, self._json_fh):
            try:
                if fh:
                    fh.close()
            except OSError:
                pass
        self._txt_fh = None
        self._json_fh = None

    # -- удобные помощники ----------------------------------------------
    def section(self, title: str) -> None:
        self.step("═" * 8 + f" {title} " + "═" * 8)

    def exception(self, where: str, exc: BaseException) -> Event:
        import traceback

        return self.error(
            f"{where}: {type(exc).__name__}: {exc}",
            traceback=traceback.format_exc(limit=8),
        )


_LOG_SINGLETON: Logger | None = None


def get_logger() -> Logger:
    global _LOG_SINGLETON
    if _LOG_SINGLETON is None:
        _LOG_SINGLETON = Logger(run_dir=None, echo=True)
    return _LOG_SINGLETON


def set_logger(logger: Logger) -> Logger:
    global _LOG_SINGLETON
    _LOG_SINGLETON = logger
    return logger


def short_path(p: Path | str, base: Path | None = None) -> str:
    """Короткий путь для логов (не светим полный путь пользователя в отчётах)."""
    try:
        path = Path(p)
        if base:
            try:
                return str(path.relative_to(base))
            except ValueError:
                pass
        return path.name
    except Exception:
        return str(p)


def human_bytes(n: float) -> str:
    for unit in ("Б", "КБ", "МБ", "ГБ", "ТБ"):
        if abs(n) < 1024.0:
            return f"{n:.1f} {unit}"
        n /= 1024.0
    return f"{n:.1f} ПБ"


def ensure_utf8_console() -> None:
    """Windows-консоль: включаем UTF-8, чтобы русский текст и ✓/✗ не падали."""
    if os.name != "nt":
        return
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")  # type: ignore[attr-defined]
        sys.stderr.reconfigure(encoding="utf-8", errors="replace")  # type: ignore[attr-defined]
    except Exception:
        pass
    try:
        os.system("chcp 65001 >nul")
    except Exception:
        pass
