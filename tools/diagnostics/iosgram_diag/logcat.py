"""Потоковый сбор logcat и поиск по нему.

Зачем свой класс:
  * длинные прогоны не должны держать в памяти весь лог — пишем в файл и ищем по нему;
  * нужны «маркеры»: отметить момент действия пользователя и потом взять только то,
    что произошло после (сопоставление действий и событий — требование ТЗ, раздел 16);
  * нужен поиск по шаблону с ожиданием (например, «дождаться строки args=… от ciadpi»).

Теги, которые нас интересуют (из исходников Release v34.7):
  * `IosgramDpiBypass` — запуск/остановка ciadpi, «listening 127.0.0.1:N», «args=…»;
  * `proxy`           — собственные сообщения ciadpi (LOG/uniperror → __android_log_print);
  * `IosgramWsProxy`  — управление WS-прокси, маршруты, WARP;
  * `tgwsproxy`/`GoLog`— журнал Go-ядра;
  * `AndroidRuntime`, `ActivityManager`, `DEBUG` — падения и ANR.
"""

from __future__ import annotations

import re
import subprocess
import threading
import time
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path

from .errors import AdbError

INTERESTING_TAGS = (
    "IosgramDpiBypass", "proxy", "IosgramWsProxy", "IosgramWsProxyLog", "tgwsproxy",
    "GoLog", "AndroidRuntime", "ActivityManager", "DEBUG", "libc", "iamsgram",
)

# Строка logcat в формате threadtime: "12-20 10:04:08.123  1234  1250 I Tag     : text"
_LINE_RE = re.compile(
    r"^(?P<date>\d\d-\d\d)\s+(?P<time>\d\d:\d\d:\d\d\.\d+)\s+(?P<pid>\d+)\s+(?P<tid>\d+)\s+"
    r"(?P<level>[VDIWEFA])\s+(?P<tag>[^:]*?)\s*:\s(?P<msg>.*)$")


@dataclass
class LogLine:
    raw: str
    date: str = ""
    time: str = ""
    pid: int = 0
    tid: int = 0
    level: str = ""
    tag: str = ""
    msg: str = ""

    @property
    def sort_key(self) -> str:
        return f"{self.date} {self.time}"


def parse_line(raw: str) -> LogLine:
    m = _LINE_RE.match(raw.rstrip("\n"))
    if not m:
        return LogLine(raw=raw.rstrip("\n"))
    g = m.groupdict()
    return LogLine(raw=raw.rstrip("\n"), date=g["date"], time=g["time"], pid=int(g["pid"]),
                   tid=int(g["tid"]), level=g["level"], tag=g["tag"].strip(), msg=g["msg"])


class LogcatSession:
    """Непрерывная запись logcat в файл + поиск."""

    def __init__(self, adb, log, target_file: Path) -> None:
        self.adb = adb
        self.log = log
        self.path = Path(target_file)
        self._proc: subprocess.Popen | None = None
        self._lock = threading.Lock()
        self._marker = 0
        self.started_at_utc = ""

    # ------------------------------------------------------------------
    def start(self) -> None:
        self.path.parent.mkdir(parents=True, exist_ok=True)
        try:
            self.adb.shell("logcat -c", check=False, timeout=15)
        except AdbError:
            pass
        self._proc = self.adb.logcat_stream(self.path)
        self.started_at_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        self.log.info(f"logcat: запись начата → {self.path.name}")

    def stop(self) -> None:
        proc = self._proc
        self._proc = None
        if proc is None:
            return
        try:
            proc.terminate()
            try:
                proc.wait(timeout=8)
            except subprocess.TimeoutExpired:
                proc.kill()
        except Exception:  # noqa: BLE001
            pass
        self.log.info(f"logcat: запись остановлена ({self.size()} байт)")

    @property
    def running(self) -> bool:
        return self._proc is not None and self._proc.poll() is None

    def size(self) -> int:
        try:
            return self.path.stat().st_size
        except OSError:
            return 0

    # ------------------------------------------------------------------
    def lines(self) -> list[LogLine]:
        try:
            text = self.path.read_text(encoding="utf-8", errors="replace")
        except OSError:
            return []
        return [parse_line(ln) for ln in text.splitlines()]

    def mark(self) -> int:
        """Ставит маркер: возвращает текущее количество строк."""
        with self._lock:
            self._marker = len(self.lines())
            return self._marker

    def since_mark(self) -> list[LogLine]:
        return self.lines()[self._marker:]

    def grep(self, pattern: str, since_mark: bool = False, limit: int = 500,
             ignore_case: bool = True) -> list[LogLine]:
        flags = re.IGNORECASE if ignore_case else 0
        rx = re.compile(pattern, flags)
        source = self.since_mark() if since_mark else self.lines()
        out = [ln for ln in source if rx.search(ln.raw)]
        return out[-limit:]

    def grep_text(self, pattern: str, since_mark: bool = False, limit: int = 500) -> list[str]:
        return [ln.raw for ln in self.grep(pattern, since_mark=since_mark, limit=limit)]

    def wait_for(self, pattern: str, timeout_s: float = 30.0, since_mark: bool = True,
                 poll_s: float = 0.7) -> LogLine | None:
        """Ждёт появления строки (например, «listening 127.0.0.1:1089»)."""
        deadline = time.monotonic() + timeout_s
        rx = re.compile(pattern, re.IGNORECASE)
        while time.monotonic() < deadline:
            source = self.since_mark() if since_mark else self.lines()
            for line in reversed(source):
                if rx.search(line.raw):
                    return line
            time.sleep(poll_s)
        return None

    # --- типовые выборки ----------------------------------------------
    def byedpi_args(self, since_mark: bool = True) -> list[str]:
        """Аргументы ciadpi, реально применённые при последнем запуске.

        IosgramDpiBypass пишет: «listening 127.0.0.1:<port> ipv4=<b> debug=<b> args=<строка>».
        Это ДОКАЗАТЕЛЬСТВО, что применились именно те параметры стратегии, которые мы задали.
        """
        out = []
        for line in self.grep(r"listening 127\.0\.0\.1:\d+", since_mark=since_mark):
            m = re.search(r"args=(.*)$", line.msg)
            out.append(m.group(1).strip() if m else line.msg)
        return out

    def byedpi_port(self, since_mark: bool = True) -> int | None:
        for line in reversed(self.grep(r"listening 127\.0\.0\.1:\d+", since_mark=since_mark)):
            m = re.search(r"listening 127\.0\.0\.1:(\d+)", line.msg)
            if m:
                return int(m.group(1))
        return None

    def wsproxy_events(self, since_mark: bool = False) -> list[str]:
        return [ln.raw for ln in self.grep(
            r"actual_backend=|selected_backend=|listening 127\.0\.0\.1|proxy (started|stopped)|"
            r"route|WARP|worker|Worker", since_mark=since_mark, limit=800)]

    def errors(self, since_mark: bool = False) -> list[str]:
        return [ln.raw for ln in self.grep(r"\b(E/|F/)|FATAL|Exception|ANR in",
                                           since_mark=since_mark, limit=400)]

    def crashes(self, since_mark: bool = False) -> list[dict[str, str]]:
        """Падения и ANR: строки AndroidRuntime/ActivityManager + контекст."""
        out: list[dict[str, str]] = []
        lines = self.lines()
        start = self._marker if since_mark else 0
        for idx, line in enumerate(lines[start:], start):
            if ("FATAL EXCEPTION" in line.raw or "ANR in " in line.raw
                    or "Process: " in line.raw and "FATAL" in "".join(
                        l.raw for l in lines[max(0, idx - 3):idx])):
                context = "\n".join(l.raw for l in lines[idx:idx + 30])
                out.append({
                    "at": line.sort_key,
                    "kind": "ANR" if "ANR in " in line.raw else "CRASH",
                    "line": line.raw,
                    "context": context,
                })
        return out
