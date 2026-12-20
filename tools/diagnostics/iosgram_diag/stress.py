"""Нагрузочные и стресс-тесты (ТЗ, раздел 13).

Виды нагрузки (каждый включается настройкой, чтобы не гонять всё подряд):
  * циклы «включить/выключить WS-прокси» — N раз, пауза 2–4 с;
  * циклы «включить/выключить ByeDPI»;
  * последовательная смена маршрутов (все 9 режимов);
  * длинная сессия с включёнными механизмами + регулярные замеры CPU/RAM/батареи;
  * «много коротких соединений» — реализуется через частые перезапуски прокси и
    встроенные проверки приложения (это единственный способ создать реальные короткие
    соединения из приложения без модификации его кода);
  * повторный вход после длительного простоя;
  * проверка очистки ресурсов в конце (порты, PID, память).

Важное правило ТЗ: не делать искусственно длинных пауз ради «длительности теста».
Паузы между действиями — 2–4 с; длительность задаётся числом циклов и минутами сессии.
"""

from __future__ import annotations

import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any, Callable

from .errors import AdbError, StepFailed
from .version import ROUTES


@dataclass
class CycleRecord:
    index: int
    action: str
    ok: bool
    duration_s: float
    detail: str = ""
    pid: int = 0
    ports: dict[str, Any] = field(default_factory=dict)
    cpu_pct: float | None = None
    pss_kb: int | None = None

    def as_dict(self) -> dict[str, Any]:
        return {"index": self.index, "action": self.action, "ok": self.ok,
                "duration_s": round(self.duration_s, 2), "detail": self.detail,
                "pid": self.pid, "ports": self.ports, "cpu_pct": self.cpu_pct,
                "pss_kb": self.pss_kb}


@dataclass
class StressReport:
    started_utc: str = ""
    finished_utc: str = ""
    cycles: list[CycleRecord] = field(default_factory=list)
    long_session: dict[str, Any] = field(default_factory=dict)
    cleanup: dict[str, Any] = field(default_factory=dict)
    notes: list[str] = field(default_factory=list)

    def as_dict(self) -> dict[str, Any]:
        failed = [c for c in self.cycles if not c.ok]
        return {
            "started_utc": self.started_utc, "finished_utc": self.finished_utc,
            "total_cycles": len(self.cycles), "failed_cycles": len(failed),
            "cycles": [c.as_dict() for c in self.cycles],
            "long_session": self.long_session, "cleanup": self.cleanup,
            "notes": self.notes,
            "ok": len(failed) == 0,
        }

    def summary_ru(self) -> str:
        failed = [c for c in self.cycles if not c.ok]
        lines = [f"Стресс-тест: циклов {len(self.cycles)}, сбоев {len(failed)}"]
        for c in failed[:12]:
            lines.append(f"✗ #{c.index} {c.action}: {c.detail}")
        if self.cleanup:
            lines.append(f"Очистка ресурсов: {self.cleanup}")
        return "\n".join(lines)


class StressTests:
    def __init__(self, adb, log, wsproxy, byedpi, procs, perf=None, battery=None,
                 metrics=None, inter=None, package: str = "org.telegram.messenger") -> None:
        self.adb = adb
        self.log = log
        self.ws = wsproxy
        self.bye = byedpi
        self.procs = procs
        self.perf = perf
        self.battery = battery
        self.metrics = metrics
        self.package = package
        self.report = StressReport()

    # ------------------------------------------------------------------
    def run(self, proxy_cycles: int = 5, byedpi_cycles: int = 5, route_cycles: int = 1,
            long_session_minutes: float = 0.0, session_interval_s: float = 30.0,
            progress: Callable[[str, float], None] | None = None) -> StressReport:
        self.report.started_utc = now()
        total = max(1, proxy_cycles + byedpi_cycles + route_cycles * len(ROUTES))
        done = 0

        for i in range(1, proxy_cycles + 1):
            self.report.cycles.append(self._toggle_cycle(i, "ws_proxy"))
            done += 1
            if progress:
                progress(f"WS-прокси цикл {i}/{proxy_cycles}", done / total)
        for i in range(1, byedpi_cycles + 1):
            self.report.cycles.append(self._toggle_cycle(i, "byedpi"))
            done += 1
            if progress:
                progress(f"ByeDPI цикл {i}/{byedpi_cycles}", done / total)
        for round_no in range(1, route_cycles + 1):
            for route in ROUTES:
                self.report.cycles.append(self._route_cycle(f"{round_no}:{route}", route))
                done += 1
                if progress:
                    progress(f"маршрут {route} ({round_no}/{route_cycles})", done / total)

        if long_session_minutes > 0:
            self.report.long_session = self._long_session(long_session_minutes,
                                                          session_interval_s)
        self.report.cleanup = self._cleanup_check()
        self.report.finished_utc = now()
        return self.report

    # ------------------------------------------------------------------
    def _snapshot(self) -> dict[str, Any]:
        from .procs import listeners_for

        socks = self.procs.tcp_sockets()
        ports = {str(p): bool(listeners_for(socks, p)) for p in (1080, 1089, 1443)}
        pid = self.procs.app_pid(self.package) or 0
        cpu = pss = None
        if self.perf and pid:
            try:
                cpu = self.perf.cpu_percent(pid, interval_s=1.0)
            except Exception:  # noqa: BLE001
                cpu = None
            mem = self.perf.meminfo()
            pss = mem.get("pss_total")
        return {"ports": ports, "pid": pid, "cpu": cpu, "pss": pss}

    def _toggle_cycle(self, index: int, kind: str) -> CycleRecord:
        start = time.monotonic()
        ok = True
        detail = ""
        try:
            if kind == "ws_proxy":
                on = self.ws.set_enabled(True)
                time.sleep(3.0)
                state_on = self.ws.verify_running()
                off = self.ws.set_enabled(False)
                time.sleep(3.0)
                state_off = self.ws.verify_running()
                ok = bool(on and off and state_on.get("ui_running")
                          and not state_off.get("ui_running"))
                detail = (f"вкл: {state_on.get('ui_status')}, "
                          f"выкл: {state_off.get('ui_status')}")
            else:
                on = self.bye.start()
                time.sleep(3.0)
                port = self.bye.effective_port()
                listening_on = self.bye.port_listening(port)
                off = self.bye.set_mode("off")
                time.sleep(3.0)
                listening_off = self.bye.port_listening(port)
                ok = bool(on and off and listening_on)
                detail = (f"порт {port}: слушал {listening_on}, после выключения {listening_off}")
        except (StepFailed, AdbError) as e:
            ok = False
            detail = str(e)[:300]
        snap = self._snapshot()
        rec = CycleRecord(index=index, action=kind, ok=ok,
                          duration_s=time.monotonic() - start, detail=detail,
                          pid=snap["pid"], ports=snap["ports"], cpu_pct=snap["cpu"],
                          pss_kb=snap["pss"])
        (self.log.info if ok else self.log.warn)(
            f"цикл {kind} #{index}: {'ок' if ok else 'СБОЙ'} — {detail}")
        if self.metrics and snap["cpu"] is not None:
            from .metrics import Sample

            self.metrics.add(Sample("stress_cpu_pct", float(snap["cpu"]), "%",
                                    {"cycle": f"{kind}#{index}"}))
        return rec

    def _route_cycle(self, label: str, route: str) -> CycleRecord:
        start = time.monotonic()
        ok = False
        detail = ""
        try:
            applied = self.ws.set_route(route)
            time.sleep(1.5)
            read_back = self.ws.state().route_key
            ok = bool(applied and read_back == route)
            detail = f"установлено «{read_back}» (ожидалось «{route}»)"
        except (StepFailed, AdbError) as e:
            detail = str(e)[:300]
        snap = self._snapshot()
        return CycleRecord(index=0, action=f"route {label}", ok=ok,
                           duration_s=time.monotonic() - start, detail=detail,
                           pid=snap["pid"], ports=snap["ports"], cpu_pct=snap["cpu"],
                           pss_kb=snap["pss"])

    # ------------------------------------------------------------------
    def _long_session(self, minutes: float, interval_s: float) -> dict[str, Any]:
        """Длинная сессия: механизмы включены, метрики снимаются периодически."""
        self.log.step(f"Длинная сессия: {minutes:.0f} мин с шагом {interval_s:.0f} с")
        try:
            self.ws.set_enabled(True)
            self.bye.start()
        except (StepFailed, AdbError) as e:
            return {"ok": False, "note": f"не удалось включить механизмы: {e}"}
        samples: list[dict[str, Any]] = []
        deadline = time.monotonic() + minutes * 60
        idx = 0
        while time.monotonic() < deadline:
            idx += 1
            row: dict[str, Any] = {"n": idx, "t_utc": now()}
            snap = self._snapshot()
            row.update({"pid": snap["pid"], "cpu_pct": snap["cpu"], "pss_kb": snap["pss"],
                        "ports": snap["ports"]})
            if self.battery:
                try:
                    bat = self.battery.status()
                    row["battery_level"] = bat.get("level")
                    row["temperature_c"] = bat.get("temperature_c")
                except AdbError:
                    pass
            samples.append(row)
            if self.metrics:
                from .metrics import Sample

                for key, unit in (("cpu_pct", "%"), ("pss_kb", "KB"),
                                  ("battery_level", "%"), ("temperature_c", "C")):
                    if isinstance(row.get(key), (int, float)):
                        self.metrics.add(Sample(f"session_{key}", float(row[key]), unit,
                                                {"n": idx}))
            time.sleep(min(interval_s, max(5.0, deadline - time.monotonic())))
        pids = {s["pid"] for s in samples if s.get("pid")}
        result = {
            "ok": len(pids) <= 1,
            "samples": len(samples),
            "pids_seen": sorted(pids),
            "note": ("PID не менялся — приложение не перезапускалось."
                     if len(pids) <= 1 else
                     f"PID менялся ({sorted(pids)}) — были перезапуски процесса."),
            "series": samples,
        }
        try:
            self.ws.set_enabled(False)
            self.bye.set_mode("off")
        except (StepFailed, AdbError):
            pass
        return result

    def _cleanup_check(self) -> dict[str, Any]:
        """После тестов не должно остаться слушателей и «зомби»-процессов."""
        time.sleep(3)
        snap = self._snapshot()
        leftover = {port: state for port, state in snap["ports"].items() if state}
        return {
            "listening_after_stop": leftover,
            "pid": snap["pid"],
            "ok": not leftover,
            "note": ("Слушатели закрыты." if not leftover else
                     "Остались слушатели: порты могут закрываться с задержкой; "
                     "если держатся дольше 10 с — это утечка сокета."),
        }


def now() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
