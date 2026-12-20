"""Производительность: CPU, память (PSS/RSS), потоки, GC-давление.

Источники на устройстве (без root):
  * `dumpsys cpuinfo` — доля CPU по процессам (средняя за последний интервал);
  * `/proc/<pid>/stat` — точные тики процесса (utime/stime) → %CPU за интервал;
  * `/proc/<pid>/task/*/stat` — нагрузка по потокам (видно JNI-потоки Go-ядра и ciadpi);
  * `dumpsys meminfo <pkg>` — PSS/RSS/Java Heap/Native Heap; `dumpsys meminfo -s` — кратко;
  * `/proc/meminfo` — общая память устройства;
  * `dumpsys gfxinfo <pkg>` — кадры/подтормаживания для UI.

Важное методическое правило: одно измерение НЕ доказывает утечку. Поэтому модуль умеет
серию измерений и оценку тренда (`metrics.trend`).
"""

from __future__ import annotations

import re
import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any

from .errors import AdbError
from .metrics import MetricsWriter, Sample, trend
from .procs import parse_meminfo, parse_proc_stat, parse_proc_status


def parse_cpuinfo(text: str, package: str = "org.telegram.messenger") -> dict[str, Any]:
    """Достаёт строку процесса приложения из `dumpsys cpuinfo`."""
    out: dict[str, Any] = {}
    for line in text.splitlines():
        if package in line and "%" in line:
            m = re.search(r"([\d.]+)%\s+(\d+)/(\S+)", line)
            if m:
                out["total_pct"] = float(m.group(1))
                out["user_pct"] = float(m.group(2))
                out["pid_name"] = m.group(3)
            nums = re.findall(r"([\d.]+)%", line)
            if nums:
                out["percents"] = [float(n) for n in nums]
            out["raw"] = line.strip()
    return out


def parse_meminfo_app(text: str) -> dict[str, Any]:
    """Разбирает `dumpsys meminfo <pkg>` в ключевые метрики (КБ)."""
    out: dict[str, Any] = {}
    patterns = {
        "pss_total": r"TOTAL PSS:\s*(\d+)",
        "pss_total_kb": r"TOTAL\s+(\d+)\s+\d+\s+\d+",
        # В `dumpsys meminfo <pkg>` куча приложения называется Dalvik Heap, а
        # `Java Heap:` встречается в других разрезах — поддерживаем оба варианта.
        "java_heap": r"(?:Java Heap|Dalvik Heap)\s*(?:\(PID\))?\s*:?\s+(\d+)",
        # В таблице `dumpsys meminfo <pkg>` двоеточия после названий строк нет.
        "native_heap": r"Native Heap\s*:?\s+(\d+)",
        "code": r"\bCode\s*:?\s+(\d+)",
        "stack": r"\bStack\s*:?\s+(\d+)",
        "graphics": r"Graphics\s*:?\s+(\d+)",
        "private_other": r"Private Other\s*:?\s+(\d+)",
        "system": r"\bSystem\s*:?\s+(\d+)",
        "total_pss_row": r"\bTOTAL\s*:?\s+(\d+)",
        "dalvik_pss": r"Dalvik Heap\s*\(PID\)?\s*(\d+)?",
    }
    for key, pattern in patterns.items():
        m = re.search(pattern, text)
        if m and m.group(1):
            try:
                out[key] = int(m.group(1))
            except (TypeError, ValueError):
                pass
    m = re.search(r"App Summary.*?TOTAL\s+(\d+)", text, re.S)
    if m:
        out["app_summary_total_kb"] = int(m.group(1))
    # RSS из строки процесса в `dumpsys meminfo` (если есть)
    m = re.search(r"RSS:\s*(\d+)", text)
    if m:
        out["rss_kb"] = int(m.group(1))
    return out


def parse_gfxinfo(text: str) -> dict[str, Any]:
    """Кадровая статистика (jank) из `dumpsys gfxinfo <pkg>`."""
    out: dict[str, Any] = {}
    m = re.search(r"Total frames rendered:\s*(\d+)", text)
    if m:
        out["frames"] = int(m.group(1))
    m = re.search(r"Janky frames:\s*(\d+)\s*\(([\d.]+)%\)", text)
    if m:
        out["janky"] = int(m.group(1))
        out["janky_pct"] = float(m.group(2))
    m = re.search(r"50th percentile:\s*(\d+)ms", text)
    if m:
        out["p50_ms"] = int(m.group(1))
    m = re.search(r"90th percentile:\s*(\d+)ms", text)
    if m:
        out["p90_ms"] = int(m.group(1))
    m = re.search(r"99th percentile:\s*(\d+)ms", text)
    if m:
        out["p99_ms"] = int(m.group(1))
    return out


@dataclass
class PerfSession:
    """Замер производительности в рамках одного сценария."""

    label: str
    pid: int = 0
    started_at: str = ""
    samples: list[dict[str, Any]] = field(default_factory=list)

    def as_dict(self) -> dict[str, Any]:
        return {"label": self.label, "pid": self.pid, "started_at": self.started_at,
                "samples": self.samples}


class PerfProbe:
    def __init__(self, adb, log, package: str, metrics: MetricsWriter | None = None,
                 uid: int = 0) -> None:
        self.adb = adb
        self.log = log
        self.package = package
        self.metrics = metrics
        self.uid = uid
        self._ticks_hz = 100

    # --- разовые срезы ------------------------------------------------
    def cpuinfo(self) -> dict[str, Any]:
        try:
            text = self.adb.shell("dumpsys cpuinfo", check=False, timeout=40)
        except AdbError as e:
            self.log.warn(f"dumpsys cpuinfo недоступен: {e}")
            return {}
        return parse_cpuinfo(text, self.package)

    def meminfo(self) -> dict[str, Any]:
        try:
            text = self.adb.shell(f"dumpsys meminfo {self.package}", check=False, timeout=60)
        except AdbError as e:
            self.log.warn(f"dumpsys meminfo недоступен: {e}")
            return {}
        return parse_meminfo_app(text)

    def gfxinfo(self) -> dict[str, Any]:
        try:
            text = self.adb.shell(f"dumpsys gfxinfo {self.package}", check=False, timeout=40)
        except AdbError:
            return {}
        return parse_gfxinfo(text)

    def meminfo_device(self) -> dict[str, int]:
        try:
            return parse_meminfo(self.adb.shell("cat /proc/meminfo", check=False, timeout=15))
        except AdbError:
            return {}

    # --- точный CPU по тикам ------------------------------------------
    def cpu_percent(self, pid: int, interval_s: float = 2.0) -> float:
        def ticks() -> int:
            stat = self.adb.shell(f"cat /proc/{pid}/stat", check=False, timeout=15)
            parsed = parse_proc_stat(stat)
            return parsed.get("utime", 0) + parsed.get("stime", 0)

        t1 = ticks()
        start = time.monotonic()
        time.sleep(interval_s)
        t2 = ticks()
        dt = max(time.monotonic() - start, 0.001)
        return round((t2 - t1) / self._ticks_hz / dt * 100.0, 2)

    def threads(self, pid: int, limit: int = 20) -> list[dict[str, Any]]:
        out = self.adb.shell(f"ls /proc/{pid}/task", check=False, timeout=15)
        tids = [t for t in out.split() if t.isdigit()][:120]
        rows: list[dict[str, Any]] = []
        for tid in tids:
            stat = self.adb.shell(f"cat /proc/{pid}/task/{tid}/stat", check=False, timeout=10)
            parsed = parse_proc_stat(stat)
            if not parsed:
                continue
            name = ""
            m = re.search(r"\((.*)\)", stat)
            if m:
                name = m.group(1)[:28]
            rows.append({"tid": int(tid), "name": name,
                         "cpu_ticks": parsed.get("utime", 0) + parsed.get("stime", 0)})
        rows.sort(key=lambda r: int(r["cpu_ticks"]), reverse=True)
        return rows[:limit]

    # --- серия измерений ---------------------------------------------
    def sample_once(self, label: str, pid: int | None = None) -> dict[str, Any]:
        pid = pid or self._pid()
        row: dict[str, Any] = {
            "label": label,
            "t_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "pid": pid,
        }
        cpu = self.cpuinfo()
        if cpu:
            row["cpu_pct"] = cpu.get("total_pct")
            row["cpu_user_pct"] = cpu.get("user_pct")
        if pid:
            try:
                row["cpu_pct_exact"] = self.cpu_percent(pid, interval_s=1.5)
            except AdbError:
                pass
            status = self.adb.shell(f"cat /proc/{pid}/status", check=False, timeout=15)
            st = parse_proc_status(status)
            row["rss_kb"] = st.get("VmRSS")
            row["rss_peak_kb"] = st.get("VmHWM")
            row["threads"] = st.get("Threads")
        mem = self.meminfo()
        if mem:
            row.update({f"mem_{k}": v for k, v in mem.items()})
        if self.metrics:
            for key in ("cpu_pct", "cpu_pct_exact", "rss_kb", "mem_pss_total", "mem_java_heap",
                        "mem_native_heap", "threads"):
                if row.get(key) is not None:
                    self.metrics.add(Sample(metric=key, value=float(row[key]),
                                            unit="%" if "cpu" in key else "KB", extra={"label": label}))
        return row

    def series(self, label: str, duration_s: float = 60.0, interval_s: float = 5.0) -> dict[str, Any]:
        """Серия замеров + оценка тренда памяти."""
        self.log.step(f"Замер производительности «{label}»: {duration_s:.0f} с, шаг {interval_s:.0f} с")
        session = PerfSession(label=label, pid=self._pid() or 0,
                             started_at=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"))
        deadline = time.monotonic() + duration_s
        while time.monotonic() < deadline:
            session.samples.append(self.sample_once(label))
            time.sleep(interval_s)
        data = session.as_dict()
        data["summary"] = self.summarize(session.samples)
        return data

    @staticmethod
    def summarize(samples: list[dict[str, Any]]) -> dict[str, Any]:
        def collect(key: str) -> list[float]:
            return [float(s[key]) for s in samples if isinstance(s.get(key), (int, float))]

        out: dict[str, Any] = {}
        for key in ("cpu_pct", "cpu_pct_exact", "rss_kb", "mem_pss_total", "threads"):
            vals = collect(key)
            if not vals:
                continue
            out[key] = {
                "n": len(vals),
                "mean": round(sum(vals) / len(vals), 2),
                "max": round(max(vals), 2),
                "min": round(min(vals), 2),
            }
            if key in ("rss_kb", "mem_pss_total", "threads"):
                out[key]["trend"] = trend(vals)
        return out

    def _pid(self) -> int | None:
        try:
            out = self.adb.shell(f"pidof {self.package}", check=False, timeout=15).strip()
        except AdbError:
            return None
        for token in out.split():
            if token.isdigit():
                return int(token)
        return None
