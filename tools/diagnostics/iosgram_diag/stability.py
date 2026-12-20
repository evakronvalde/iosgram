"""Стабильность: crash, ANR, «тихие» перезапуски, зависшие экраны.

Источники доказательств (все без root):
  1. logcat: `FATAL EXCEPTION`, `ANR in …`, `Force finishing activity`, `Process … died`;
  2. `dumpsys activity exit-info <pkg>` — ApplicationExitInfo (Android 11+): REASON_CRASH,
     REASON_ANR, REASON_LOW_MEMORY, REASON_USER_REQUESTED… с трассировками. Это самый
     достоверный источник «приложение умерло и почему»;
  3. `dumpsys dropbox --print` — системные записи о падениях (может быть большим);
  4. смена PID процесса (значит приложение перезапустилось) — «тихий» сбой;
  5. текст диалога падения на экране (iOSGram копирует отчёт в буфер и показывает диалог) —
     снимаем через uiautomator, это даёт stack trace без root;
  6. скриншот + XML-дамп экрана на момент сбоя.

Модуль ничего не «исправляет» — он только фиксирует доказательства и классифицирует.
"""

from __future__ import annotations

import re
import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from .errors import AdbError

EXIT_REASONS = {
    0: "UNKNOWN", 1: "EXIT_SELF", 2: "SIGNALED", 3: "LOW_MEMORY", 4: "CRASH",
    5: "CRASH_NATIVE", 6: "ANR", 7: "INITIALIZATION_FAILURE", 8: "PERMISSION_CHANGE",
    9: "EXCESSIVE_RESOURCE_USAGE", 10: "USER_REQUESTED", 11: "USER_STOPPED",
    12: "DEPENDENCY_DIED", 13: "OTHER", 14: "FREEZER", 15: "PACKAGE_STATE_CHANGE",
    16: "PACKAGE_UPDATED",
}
REASON_CRITICAL = {2, 3, 4, 5, 6, 7, 9}


@dataclass
class Incident:
    """Один инцидент стабильности."""

    kind: str                     # crash | anr | restart | frozen_ui | native_crash
    at_utc: str
    summary: str
    reason: str = ""
    scenario: str = ""
    pid: int = 0
    evidence: dict[str, Any] = field(default_factory=dict)
    severity: str = "high"        # low | medium | high | critical
    suspected_cause: str = ""
    reproduce: str = ""

    def as_dict(self) -> dict[str, Any]:
        return {
            "kind": self.kind, "at_utc": self.at_utc, "summary": self.summary,
            "reason": self.reason, "scenario": self.scenario, "pid": self.pid,
            "severity": self.severity, "suspected_cause": self.suspected_cause,
            "reproduce": self.reproduce, "evidence": self.evidence,
        }


def parse_exit_info(text: str, package: str = "org.telegram.messenger") -> list[dict[str, Any]]:
    """Разбирает `dumpsys activity exit-info <pkg>` в список записей о завершении процесса."""
    entries: list[dict[str, Any]] = []
    current: dict[str, Any] | None = None
    trace_lines: list[str] = []
    for line in text.splitlines():
        if line.strip().startswith("ApplicationExitInfo"):
            if current:
                current["trace"] = "\n".join(trace_lines[:60])
                entries.append(current)
            current = {}
            trace_lines = []
            continue
        if current is None:
            continue
        m = re.search(r"timestamp=(?:(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d))?", line)
        if "timestamp=" in line and m and m.group(1):
            current["timestamp"] = m.group(1)
        m = re.search(r"(?<!sub)reason=(\d+)", line)
        if m:
            code = int(m.group(1))
            current["reason_code"] = code
            current["reason"] = EXIT_REASONS.get(code, f"UNKNOWN({code})")
        m = re.search(r"subreason=(\d+)", line)
        if m:
            current["subreason"] = int(m.group(1))
        m = re.search(r"importance=(\d+)", line)
        if m:
            current["importance"] = int(m.group(1))
        m = re.search(r"pss=(\d+)", line)
        if m:
            current["pss_kb"] = int(m.group(1))
        m = re.search(r"description=([^\n]+)", line)
        if m:
            current["description"] = m.group(1).strip()[:300]
        if "-----" in line or "stack" in line.lower():
            continue
        if re.match(r"\s+(at |Caused by|#\d|java\.|android\.|org\.telegram)", line):
            trace_lines.append(line.rstrip())
    if current:
        current["trace"] = "\n".join(trace_lines[:60])
        entries.append(current)
    return entries


def parse_dropbox(text: str, package: str = "org.telegram.messenger") -> list[dict[str, Any]]:
    """Кратко: записи dropbox, связанные с приложением (data_app_crash / anr)."""
    out: list[dict[str, Any]] = []
    if package not in text:
        return out
    blocks = re.split(r"\n(?=20\d\d-\d\d-\d\d )", text)
    for block in blocks:
        if package not in block:
            continue
        head = block.splitlines()[0][:200] if block.strip() else ""
        out.append({"head": head, "size": len(block), "excerpt": block[:1500]})
    return out[:20]


def classify(text: str) -> tuple[str, str, str]:
    """Определяет тип и предполагаемую причину по тексту журнала."""
    low = text.lower()
    if "fatal exception" in low:
        if "outofmemoryerror" in low:
            return "crash", "high", "нехватка памяти (OutOfMemoryError)"
        if "native" in low and "sigsegv" in low:
            return "native_crash", "critical", "падение в нативном коде (SIGSEGV)"
        if "jni" in low:
            return "crash", "high", "ошибка JNI-вызова (возможно, нативный движок)"
        return "crash", "high", "исключение Java/Kotlin"
    if "anr in " in low:
        if "input dispatching timed out" in low:
            return "anr", "critical", "главный поток занят (input dispatching timed out)"
        return "anr", "high", "ANR: приложение не отвечает"
    if "sigsegv" in low or "sigabrt" in low:
        return "native_crash", "critical", "нативный сигнал (SIGSEGV/SIGABRT)"
    return "unknown", "low", ""


@dataclass
class StabilityWatcher:
    adb: object
    log: object
    package: str = "org.telegram.messenger"
    logcat: object | None = None
    incidents: list[Incident] = field(default_factory=list)
    _last_pid: int = 0
    _scenario: str = ""
    _marker: int = 0

    # --- контекст сценария --------------------------------------------
    def begin_scenario(self, name: str) -> None:
        self._scenario = name
        if self.logcat:
            self._marker = self.logcat.mark()
        self._last_pid = self.current_pid() or self._last_pid
        if self.log:
            self.log.info(f"Стабильность: начало сценария «{name}», PID={self._last_pid}")

    def end_scenario(self, expected_alive: bool = True) -> list[Incident]:
        """Проверяет, не случилось ли сбоя за время сценария."""
        found: list[Incident] = []
        if self.logcat:
            for crash in self.logcat.crashes(since_mark=True):
                kind, severity, cause = classify(crash["context"])
                if kind == "unknown":
                    continue
                found.append(Incident(
                    kind=kind, at_utc=crashes_time_to_utc(crash.get("at", "")),
                    summary=crash["line"][:300], reason=crash["kind"],
                    scenario=self._scenario, pid=self._last_pid,
                    severity=severity, suspected_cause=cause,
                    reproduce=f"повторить сценарий «{self._scenario}»",
                    evidence={"logcat": crash["context"][:4000]},
                ))
        pid_now = self.current_pid()
        if expected_alive and self._last_pid and pid_now and pid_now != self._last_pid:
            found.append(Incident(
                kind="restart", at_utc=now_utc(),
                summary=f"процесс перезапустился: PID {self._last_pid} → {pid_now}",
                reason="перезапуск процесса", scenario=self._scenario, pid=pid_now,
                severity="high",
                suspected_cause="приложение было выгружено системой или упало без явной трассировки",
                reproduce=f"повторить «{self._scenario}» и следить за PID",
                evidence={"pid_before": self._last_pid, "pid_after": pid_now},
            ))
            self._last_pid = pid_now
        elif expected_alive and self._last_pid and pid_now is None:
            found.append(Incident(
                kind="crash", at_utc=now_utc(),
                summary="процесс приложения исчез", reason="процесс завершился",
                scenario=self._scenario, pid=self._last_pid, severity="critical",
                suspected_cause="падение или принудительная остановка",
                reproduce=f"повторить «{self._scenario}»",
                evidence={},
            ))
        self.incidents.extend(found)
        if self.log:
            for inc in found:
                self.log.error(f"Инцидент: {inc.kind} — {inc.summary[:160]}")
        return found

    # --- вспомогательное ----------------------------------------------
    def current_pid(self) -> int | None:
        try:
            out = self.adb.shell(f"pidof {self.package}", check=False, timeout=15).strip()
        except AdbError:
            return None
        for token in out.split():
            if token.isdigit():
                return int(token)
        return None

    def exit_info(self) -> list[dict[str, Any]]:
        try:
            text = self.adb.shell(f"dumpsys activity exit-info {self.package}", check=False,
                                  timeout=60)
        except AdbError:
            return []
        return parse_exit_info(text, self.package)

    def exit_info_incidents(self, since_epoch_ms: int | None = None) -> list[Incident]:
        """Инциденты из ApplicationExitInfo (за всё время, но с фильтром по времени)."""
        out: list[Incident] = []
        for entry in self.exit_info():
            code = int(entry.get("reason_code", 0) or 0)
            if code not in REASON_CRITICAL:
                continue
            ts = entry.get("timestamp", "")
            if since_epoch_ms and ts:
                try:
                    epoch = time.mktime(time.strptime(ts, "%Y-%m-%d %H:%M:%S")) * 1000
                    if epoch < since_epoch_ms:
                        continue
                except ValueError:
                    pass
            trace = entry.get("trace", "")
            kind, severity, cause = classify(trace or entry.get("description", ""))
            if kind == "unknown":
                kind = "crash" if code in (4, 5) else ("anr" if code == 6 else "unknown")
            out.append(Incident(
                kind=kind if kind != "unknown" else "crash",
                at_utc=ts or now_utc(),
                summary=entry.get("description", "") or EXIT_REASONS.get(code, str(code)),
                reason=EXIT_REASONS.get(code, str(code)),
                scenario="(из ApplicationExitInfo)", pid=0,
                severity=severity, suspected_cause=cause,
                evidence={"trace": trace[:4000], "pss_kb": entry.get("pss_kb")},
            ))
        return out

    def crash_dialog_text(self) -> str:
        """Если на экране диалог падения iOSGram — забираем его текст (stack trace без root)."""
        try:
            from .ui import parse_dump

            xml_text = self.adb.ui_dump(retries=1)
        except Exception:  # noqa: BLE001
            return ""
        tree = parse_dump(xml_text)
        joined = "\n".join(tree.texts())
        if ("Crash" in joined or "падени" in joined.lower()
                or "Exception" in joined or "Отчёт о падении" in joined):
            return joined[:8000]
        return ""

    def as_list(self) -> list[dict[str, Any]]:
        return [i.as_dict() for i in self.incidents]

    def summary(self) -> dict[str, Any]:
        by_kind: dict[str, int] = {}
        for inc in self.incidents:
            by_kind[inc.kind] = by_kind.get(inc.kind, 0) + 1
        return {"total": len(self.incidents), "by_kind": by_kind,
                "critical": sum(1 for i in self.incidents if i.severity in ("critical", "high"))}


def now_utc() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def crashes_time_to_utc(logcat_time: str) -> str:
    """`12-20 10:04:08.123` → ISO-время текущего года (для отчёта)."""
    if not logcat_time:
        return now_utc()
    try:
        year = datetime.now().year
        dt = datetime.strptime(f"{year}-{logcat_time[:18]}", "%Y-%m-%d %H:%M:%S.%f")
        return dt.strftime("%Y-%m-%dT%H:%M:%S")
    except ValueError:
        return now_utc()


def snapshot_evidence(adb, out_dir: Path, tag: str, name: str) -> dict[str, str]:
    """Скриншот + XML-дамп экрана для доказательства инцидента."""
    out: dict[str, str] = {}
    try:
        shot = adb.screenshot(out_dir / f"{tag}_{name}.png")
        if shot:
            out["screenshot"] = str(shot)
    except AdbError:
        pass
    try:
        xml_text = adb.ui_dump(retries=1)
        path = out_dir / f"{tag}_{name}_ui.xml"
        path.write_text(xml_text, encoding="utf-8")
        out["ui_dump"] = str(path)
    except Exception:  # noqa: BLE001
        pass
    return out
