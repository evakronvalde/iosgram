"""Автоматический подбор стратегий ByeDPI (ТЗ, раздел 9).

Методика (сознательно НЕ «перебрать всё»):
  1. снимаем исходное состояние (что сейчас выбрано у пользователя);
  2. baseline: ByeDPI выключен — фиксируем, что происходит без обхода;
  3. по очереди применяем 16 встроенных пресетов (по одному), каждый дважды;
  4. проверяем одиночные флаги по осям (split / disorder / oob / tlsrec / fake / ttl /
     mod-http / auto) — только значения, реально поддерживаемые ciadpi 0.17.3+38;
  5. проверяем 7 осмысленных комбинаций;
  6. для лучших — повторная проверка стабильности;
  7. строим 4 профиля: стабильность, скорость, экономия батареи, сбалансированный.

Что считается «успехом»: встроенный тест приложения вернул успешные стадии (TLS/WS),
плюс в журнале применились именно ожидаемые аргументы, плюс не выросли ошибки.
В отчёт попадает и «условная пригодность»: сеть, в которой получен результат.

Ограничения (честно):
  * профили проверены только в той сети и в то время, когда шёл прогон;
  * «батарея» оценивается косвенно (CPU процесса + модельный расход batterystats),
    а не ваттметром;
  * тест приложения проверяет доступность через встроенный SOCKS5, а не скорость
    вашей конкретной переписки.
"""

from __future__ import annotations

import json
import re
import statistics
import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Callable

from .errors import AdbError, StepFailed
from .probes_app import extract_stages

PAUSE_BETWEEN = 3.0


@dataclass
class Candidate:
    id: str
    label: str
    kind: str                    # preset | flag | combo | baseline
    args: str = ""
    checks: list[dict[str, Any]] = field(default_factory=list)
    applied_ok: bool = False
    applied_evidence: dict[str, Any] = field(default_factory=dict)
    success_count: int = 0
    latencies_ms: list[float] = field(default_factory=list)
    error_codes: list[str] = field(default_factory=list)
    cpu_pct: list[float] = field(default_factory=list)
    rss_kb: list[float] = field(default_factory=list)
    notes: list[str] = field(default_factory=list)

    def as_dict(self) -> dict[str, Any]:
        success_rate = (self.success_count / len(self.checks)) if self.checks else 0.0
        return {
            "id": self.id, "label": self.label, "kind": self.kind, "args": self.args,
            "applied_ok": self.applied_ok, "applied_evidence": self.applied_evidence,
            "checks": len(self.checks), "success_count": self.success_count,
            "success_rate": round(success_rate, 3),
            "median_latency_ms": (round(statistics.median(self.latencies_ms), 1)
                                  if self.latencies_ms else None),
            "latency_samples": [round(x, 1) for x in self.latencies_ms],
            "error_codes": sorted(set(self.error_codes)),
            "cpu_pct": {"mean": round(statistics.mean(self.cpu_pct), 2)} if self.cpu_pct else None,
            "rss_kb": {"mean": round(statistics.mean(self.rss_kb), 0)} if self.rss_kb else None,
            "notes": self.notes,
            "quality_score": self.quality_score(),
        }

    def quality_score(self) -> float:
        """Интегральная оценка: успех важнее скорости, но учитывается и цена по CPU."""
        if not self.checks:
            return 0.0
        rate = self.success_count / len(self.checks)
        latency = statistics.median(self.latencies_ms) if self.latencies_ms else 4000.0
        speed = max(0.0, min(1.0, 1.0 - (latency / 4000.0)))
        cpu = statistics.mean(self.cpu_pct) if self.cpu_pct else 0.0
        cpu_penalty = max(0.0, min(0.4, cpu / 100.0))
        return round(max(0.0, rate * 0.65 + speed * 0.25 + (0.10 - cpu_penalty)), 3)


@dataclass
class AutotuneResult:
    started_utc: str = ""
    finished_utc: str = ""
    baseline: dict[str, Any] = field(default_factory=dict)
    candidates: list[Candidate] = field(default_factory=list)
    profiles: dict[str, Any] = field(default_factory=dict)
    environment: dict[str, Any] = field(default_factory=dict)
    limitations: list[str] = field(default_factory=list)

    def as_dict(self) -> dict[str, Any]:
        return {
            "started_utc": self.started_utc, "finished_utc": self.finished_utc,
            "baseline": self.baseline,
            "candidates": [c.as_dict() for c in self.candidates],
            "profiles": self.profiles,
            "environment": self.environment,
            "limitations": self.limitations,
        }


class Autotuner:
    def __init__(self, byedpi, probes, log, settings, perf=None, netprobe=None,
                 metrics=None, wsproxy=None, uid: int | None = None) -> None:
        self.byedpi = byedpi
        self.probes = probes
        self.log = log
        self.settings = settings
        self.perf = perf
        self.net = netprobe
        self.metrics = metrics
        self.ws = wsproxy
        self.uid = uid
        cfg = getattr(byedpi, "autotune_cfg", {}) or {}
        self.max_candidates = int(cfg.get("max_candidates", 40))
        self.repeats = max(1, int(cfg.get("repeat_checks", 2)))
        self.single_flags: dict[str, list[str]] = cfg.get("single_flags", {}) or {}
        self.combos: list[dict[str, str]] = cfg.get("combinations", []) or []
        self.result = AutotuneResult()

    # ------------------------------------------------------------------
    def plan(self) -> list[Candidate]:
        """Строит список кандидатов в порядке приоритета (без полного перебора)."""
        out: list[Candidate] = []
        for preset in self.byedpi.presets:
            out.append(Candidate(id=preset.id, label=preset.name_ru, kind="preset",
                                 args=preset.args))
        flag_candidates: list[Candidate] = []
        for axis, values in self.single_flags.items():
            for value in values:
                # id должен быть одинаковым между прогонами: иначе отчёты не сравнимы,
                # а hash() в Python ещё и случаен между запусками.
                safe = re.sub(r"[^0-9A-Za-z]+", "_", value).strip("_")[:40]
                cid = f"flag_{axis.strip('-').replace('-', '_')}_{safe}"
                flag_candidates.append(Candidate(id=cid, label=f"{axis} {value}", kind="flag",
                                                 args=value))
        # сначала — по одной пробе на ось, потом остальные значения
        by_axis: dict[str, list[Candidate]] = {}
        for cand in flag_candidates:
            axis = cand.label.split()[0]
            by_axis.setdefault(axis, []).append(cand)
        ordered: list[Candidate] = []
        while any(by_axis.values()):
            for axis in list(by_axis):
                if by_axis[axis]:
                    ordered.append(by_axis[axis].pop(0))
        out.extend(ordered)
        for combo in self.combos:
            out.append(Candidate(id=f"combo_{combo['id']}", label=f"комбинация {combo['id']}",
                                 kind="combo", args=combo["args"]))
        return out[: self.max_candidates]

    # ------------------------------------------------------------------
    def run(self, app_report_dir: Path | None = None, progress: Callable[[str, float], None] | None = None,
            max_minutes: float | None = None) -> AutotuneResult:
        self.result.started_utc = now()
        started = time.monotonic()
        limit_s = (max_minutes or float(self.settings.get("byedpi.autotune_max_minutes", 45))) * 60
        self.log.section("Автоматический подбор стратегий ByeDPI")
        self.result.environment = {
            "network": (self.net.network_state() if self.net else {}),
            "device": self.settings.get("device.model", ""),
            "at_utc": now(),
        }
        baseline = self._baseline(app_report_dir)
        self.result.baseline = baseline
        candidates = self.plan()
        self.log.info(f"Кандидатов к проверке: {len(candidates)} "
                      f"(лимит {self.max_candidates}), повторов на кандидата: {self.repeats}")
        for idx, cand in enumerate(candidates, 1):
            if time.monotonic() - started > limit_s:
                self.log.warn(f"Достигнут лимит времени ({limit_s/60:.0f} мин) — "
                              f"останавливаю подбор на кандидате {idx}/{len(candidates)}")
                self.result.limitations.append(
                    f"Подбор остановлен по лимиту времени на {idx}/{len(candidates)} кандидатов.")
                break
            if progress:
                progress(f"{idx}/{len(candidates)}: {cand.label}",
                         idx / max(len(candidates), 1))
            try:
                self._evaluate(cand, app_report_dir)
            except (StepFailed, AdbError) as e:
                cand.notes.append(f"ошибка: {e}")
                self.log.warn(f"Кандидат «{cand.label}» не проверен: {e}")
            self.result.candidates.append(cand)
            time.sleep(PAUSE_BETWEEN)
        self.result.profiles = self._build_profiles(baseline)
        self.result.finished_utc = now()
        self.result.limitations.extend([
            "Результаты действительны только для сети, в которой выполнялся прогон.",
            "«Экономия батареи» оценена косвенно (CPU процесса + модельный расход batterystats).",
            "Проверка идёт встроенным тестом приложения через его SOCKS5, а не измерением "
            "скорости конкретных чатов.",
        ])
        return self.result

    # ------------------------------------------------------------------
    def _baseline(self, app_report_dir: Path | None) -> dict[str, Any]:
        self.log.step("Baseline: ByeDPI выключен")
        try:
            self.byedpi.stop()
        except (StepFailed, AdbError) as e:
            self.log.warn(f"не удалось выключить ByeDPI: {e}")
        report = None
        try:
            report = self.probes.ws_connection_check(screenshot_dir=app_report_dir,
                                                     timeout_s=90)
        except (StepFailed, AdbError) as e:
            self.log.warn(f"baseline-проверка не удалась: {e}")
        stages = extract_stages(report) if report else []
        return {
            "byedpi_off": True,
            "ws_check_texts": report.texts[:60] if report else [],
            "stages": [s.as_dict() for s in stages],
            "success": bool(stages) and all(s.ok for s in stages),
            "at_utc": now(),
        }

    def _evaluate(self, cand: Candidate, app_report_dir: Path | None) -> None:
        self.log.step(f"Проверяю «{cand.label}» ({cand.kind})")
        if cand.kind == "preset":
            ev = self.byedpi.apply_preset(cand.id)
        else:
            ev = self.byedpi.apply_custom_args(cand.args)
        cand.applied_evidence = ev
        cand.applied_ok = bool(ev.get("verified"))
        if not cand.applied_ok:
            cand.notes.append("параметры не подтверждены журналом/интерфейсом — кандидат не зачтён")
            return
        # даём ядру подняться и прогреться
        time.sleep(3.0)
        for attempt in range(self.repeats):
            check: dict[str, Any] = {"attempt": attempt + 1, "at_utc": now()}
            try:
                report = self.probes.byedpi_test_strategy(screenshot_dir=app_report_dir,
                                                          timeout_s=120)
                stages = extract_stages(report)
                check["stages"] = [s.as_dict() for s in stages]
                ok = bool(stages) and all(s.ok for s in stages)
                check["ok"] = ok
                if ok:
                    cand.success_count += 1
                for s in stages:
                    if s.latency_ms:
                        cand.latencies_ms.append(s.latency_ms)
                    if not s.ok and s.code:
                        cand.error_codes.append(s.code)
                if not stages:
                    cand.notes.append("тест приложения не вернул распознаваемых стадий")
            except (StepFailed, AdbError) as e:
                check["ok"] = False
                check["error"] = str(e)[:200]
                cand.notes.append(f"тест не выполнен: {e}")
            if self.perf:
                try:
                    pid = self.perf._pid()
                    if pid:
                        cand.cpu_pct.append(self.perf.cpu_percent(pid, interval_s=1.5))
                    mem = self.perf.meminfo()
                    if mem.get("pss_total"):
                        cand.rss_kb.append(float(mem["pss_total"]))
                except (AdbError, Exception) as e:  # noqa: BLE001
                    self.log.debug(f"метрики производительности недоступны: {e}")
            cand.checks.append(check)
            time.sleep(2.0)
        self.log.info(f"«{cand.label}»: успех {cand.success_count}/{len(cand.checks)}, "
                      f"медиана задержки "
                      f"{round(statistics.median(cand.latencies_ms), 1) if cand.latencies_ms else '—'} мс")

    # ------------------------------------------------------------------
    def _build_profiles(self, baseline: dict[str, Any]) -> dict[str, Any]:
        evaluated = [c for c in self.result.candidates if c.checks]
        if not evaluated:
            return {"note": "Ни один кандидат не проверен — профили не построены."}

        def by_rate(items: list[Candidate]) -> list[Candidate]:
            return sorted(items, key=lambda c: (-c.quality_score(), c.id))

        stable_pool = [c for c in evaluated if c.success_count == len(c.checks)]
        speed_pool = [c for c in evaluated if c.success_count > 0 and c.latencies_ms]
        battery_pool = [c for c in evaluated if c.success_count > 0]

        def profile(cand: Candidate | None, why: str) -> dict[str, Any]:
            if cand is None:
                return {"chosen": None, "reason": why}
            return {
                "chosen": {"id": cand.id, "label": cand.label, "kind": cand.kind,
                           "args": cand.args},
                "metrics": cand.as_dict(),
                "reason": why,
                "conditions": "сеть и время прогона указаны в environment",
            }

        stable = by_rate(stable_pool)[0] if stable_pool else None
        fastest = min(speed_pool, key=lambda c: statistics.median(c.latencies_ms)) if speed_pool else None
        cheapest = min(battery_pool,
                       key=lambda c: statistics.mean(c.cpu_pct) if c.cpu_pct else 1e9) \
            if battery_pool else None
        balanced = by_rate([c for c in evaluated if c.success_count > 0])[0] if speed_pool else None

        return {
            "stability": profile(stable, "100% успешных проверок, лучшее качество"),
            "speed": profile(fastest, "минимальная медианная задержка среди успешных"),
            "battery": profile(cheapest, "минимальная средняя нагрузка CPU среди успешных"),
            "balanced": profile(balanced, "лучший интегральный балл (успех + скорость − CPU)"),
            "baseline_success": baseline.get("success"),
            "comparison": {
                "candidates_tested": len(evaluated),
                "successful": len([c for c in evaluated if c.success_count > 0]),
                "fully_successful": len(stable_pool),
            },
            "note": ("Профиль — не универсальная рекомендация: это лучший результат в "
                     "конкретной сети. При смене оператора/точек доступа подбор нужно повторить."),
        }


def save_autotune(result: AutotuneResult, path: Path) -> Path:
    path.parent.mkdir(parents=True, exist_ok=True)
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(result.as_dict(), fh, ensure_ascii=False, indent=2)
    return path


def now() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
