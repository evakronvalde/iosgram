"""Сравнение прогонов (ТЗ, раздел 19).

Что сравнивается:
  * «базовый» прогон против прогона с WS-прокси / ByeDPI / обоими — по стадиям сети,
    задержкам, CPU, памяти, батарее;
  * разные маршруты между собой;
  * разные стратегии ByeDPI (autotune-файлы);
  * прогон до и после изменений (по времени: текущий против предыдущего и первого).

Как показываем: абсолютные значения + разница (Δ) + относительная разница (%).
Никогда не объявляем единичный результат закономерностью: рядом печатается число прогонов
и предупреждение о вариативности.
"""

from __future__ import annotations

import json
from dataclasses import dataclass, field
from datetime import datetime
from pathlib import Path
from typing import Any, Iterable

METRIC_KEYS = (
    "cpu_pct", "cpu_pct_exact", "rss_kb", "mem_pss_total", "mem_java_heap",
    "mem_native_heap", "battery_level", "battery_temperature_c",
    "traffic_rx_bytes_both_on", "traffic_tx_bytes_both_on",
)


def load_json(path: Path, default: Any = None) -> Any:
    try:
        with open(path, "r", encoding="utf-8") as fh:
            return json.load(fh)
    except (OSError, json.JSONDecodeError):
        return default


@dataclass
class RunDigest:
    """Сжатое представление прогона для сравнения."""

    run_id: str
    path: str
    finished_utc: str = ""
    profile: str = ""
    app_version: str = ""
    device: str = ""
    android: str = ""
    one_ui: str = ""
    network: dict[str, Any] = field(default_factory=dict)
    stages_summary: dict[str, Any] = field(default_factory=dict)
    first_broken_stage: str = ""
    metrics: dict[str, Any] = field(default_factory=dict)
    routes: list[dict[str, Any]] = field(default_factory=list)
    byedpi_profiles: dict[str, Any] = field(default_factory=dict)
    matrix_verdicts: dict[str, Any] = field(default_factory=dict)
    functional_ratio: float | None = None
    stability_total: int | None = None
    stress_failed: int | None = None
    restore_ok: bool | None = None
    private_dns_ok: bool | None = None

    def as_dict(self) -> dict[str, Any]:
        return {
            "run_id": self.run_id, "path": self.path, "finished_utc": self.finished_utc,
            "profile": self.profile, "app_version": self.app_version, "device": self.device,
            "android": self.android, "one_ui": self.one_ui, "network": self.network,
            "stages_summary": self.stages_summary,
            "first_broken_stage": self.first_broken_stage,
            "metrics": self.metrics, "routes": self.routes,
            "byedpi_profiles": self.byedpi_profiles,
            "matrix_verdicts": self.matrix_verdicts,
            "functional_ratio": self.functional_ratio,
            "stability_total": self.stability_total,
            "stress_failed": self.stress_failed,
            "restore_ok": self.restore_ok, "private_dns_ok": self.private_dns_ok,
        }


def digest_run(run_dir: Path) -> RunDigest:
    run_dir = Path(run_dir)
    manifest = load_json(run_dir / "manifest.json", {}) or {}
    summary = load_json(run_dir / "summary.json", {}) or {}
    device = manifest.get("device", {}) or {}
    d = RunDigest(run_id=run_dir.name, path=str(run_dir),
                  finished_utc=manifest.get("finished_utc", ""),
                  profile=manifest.get("profile", ""),
                  app_version=(device.get("app", {}) or {}).get("version_name", ""),
                  device=f"{device.get('manufacturer', '')} {device.get('model', '')}".strip(),
                  android=str(device.get("android_release", "")),
                  one_ui=str(device.get("oneui", "")))
    network = load_json(run_dir / "network" / "stages.json", {}) or {}
    d.stages_summary = network.get("summary", {}) or {}
    d.first_broken_stage = network.get("first_broken_stage", "")
    state = load_json(run_dir / "network" / "network_state.json", {}) or {}
    d.network = {k: state.get(k) for k in ("wifi", "cellular", "vpn", "validated",
                                           "tun_interface")}
    metrics = load_json(run_dir / "metrics" / "metrics_summary.json", {}) or {}
    d.metrics = metrics.get("by_metric", {}) or {}
    routes = load_json(run_dir / "proxy" / "routes.json", {}) or {}
    d.routes = routes.get("routes", []) or []
    autotune = load_json(run_dir / "byedpi" / "autotune.json", {}) or {}
    d.byedpi_profiles = autotune.get("profiles", {}) or {}
    matrix = load_json(run_dir / "proxy" / "interaction_matrix.json", {}) or {}
    d.matrix_verdicts = matrix.get("verdicts", {}) or {}
    functional = load_json(run_dir / "functional" / "report.json", {}) or {}
    if functional.get("total"):
        d.functional_ratio = round(functional.get("passed", 0) / functional["total"], 3)
    stability = load_json(run_dir / "stability" / "incidents.json", {}) or {}
    if stability:
        d.stability_total = len(stability.get("incidents", []))
    stress = load_json(run_dir / "stress" / "report.json", {}) or {}
    if stress:
        d.stress_failed = stress.get("failed_cycles")
    restore = load_json(run_dir / "restore" / "restore_report.json", {}) or {}
    d.restore_ok = restore.get("success")
    d.private_dns_ok = restore.get("private_dns_ok", summary.get("private_dns_unchanged"))
    return d


def _delta(a: float | None, b: float | None) -> dict[str, Any]:
    if a is None or b is None:
        return {"before": a, "after": b, "delta": None, "pct": None}
    delta = b - a
    pct = (delta / a * 100) if a else None
    return {"before": round(a, 3), "after": round(b, 3), "delta": round(delta, 3),
            "pct": round(pct, 2) if pct is not None else None}


def compare_two(old: RunDigest, new: RunDigest) -> dict[str, Any]:
    metrics_cmp: dict[str, Any] = {}
    for key in sorted(set(old.metrics) | set(new.metrics)):
        a = (old.metrics.get(key) or {}).get("mean")
        b = (new.metrics.get(key) or {}).get("mean")
        if a is None and b is None:
            continue
        metrics_cmp[key] = _delta(a, b)
    routes_old = {r.get("route"): r.get("verdict") for r in old.routes}
    routes_new = {r.get("route"): r.get("verdict") for r in new.routes}
    routes_cmp = []
    for route in sorted(set(routes_old) | set(routes_new)):
        routes_cmp.append({"route": route, "before": routes_old.get(route),
                           "after": routes_new.get(route),
                           "changed": routes_old.get(route) != routes_new.get(route)})
    return {
        "old_run": old.run_id, "new_run": new.run_id,
        "same_network": old.network.get("wifi") == new.network.get("wifi"),
        "same_device": old.device == new.device,
        "first_broken_stage": {"before": old.first_broken_stage,
                               "after": new.first_broken_stage},
        "metrics": metrics_cmp,
        "routes": routes_cmp,
        "matrix_verdicts": {"before": old.matrix_verdicts, "after": new.matrix_verdicts},
        "functional_ratio": _delta(old.functional_ratio, new.functional_ratio),
        "stability_total": _delta(old.stability_total, new.stability_total),
        "byedpi_profiles": {
            "before": (old.byedpi_profiles.get("balanced") or {}).get("chosen"),
            "after": (new.byedpi_profiles.get("balanced") or {}).get("chosen"),
        },
    }


def list_runs(runs_dir: Path, limit: int = 12) -> list[Path]:
    runs_dir = Path(runs_dir)
    if not runs_dir.exists():
        return []
    runs = [p for p in runs_dir.iterdir() if p.is_dir() and (p / "manifest.json").exists()]
    runs.sort(key=lambda p: p.name, reverse=True)
    return runs[:limit]


def compare_with_history(run_dir: Path, runs_dir: Path, log=None) -> dict[str, Any]:
    """Сравнивает текущий прогон с историей и пишет analysis/comparison.json + .md."""
    run_dir = Path(run_dir)
    current = digest_run(run_dir)
    history = [r for r in list_runs(runs_dir, limit=15) if r.name != run_dir.name]
    digests = [digest_run(p) for p in history]
    result: dict[str, Any] = {
        "generated_utc": datetime.utcnow().strftime("%Y-%m-%dT%H:%M:%SZ"),
        "runs": [d.as_dict() for d in [current] + digests],
        "current": current.as_dict(),
        "comparisons": [],
        "warnings": [
            "Результаты одного прогона не являются закономерностью. Для выводов нужно "
            "минимум 2–3 прогона в одинаковых условиях.",
            "Сравнение корректно только при одинаковой сети и одинаковой версии приложения — "
            "это проверяется полями same_network / same_device.",
        ],
    }
    prev = digests[0] if digests else None
    if prev:
        result["vs_previous"] = compare_two(prev, current)
    if len(digests) >= 2:
        result["vs_oldest"] = compare_two(digests[-1], current)
    (run_dir / "analysis").mkdir(parents=True, exist_ok=True)
    with open(run_dir / "analysis" / "comparison.json", "w", encoding="utf-8") as fh:
        json.dump(result, fh, ensure_ascii=False, indent=2)
    (run_dir / "analysis" / "comparison.md").write_text(markdown_comparison(result),
                                                        encoding="utf-8")
    if log:
        if prev:
            log.info(f"Сравнение с предыдущим прогоном ({prev.run_id}) готово")
        else:
            log.info("Предыдущих прогонов нет — сравнение будет доступно со второго запуска")
    return result


def markdown_comparison(data: dict[str, Any]) -> str:
    lines = ["# Сравнение прогонов", ""]
    cur = data.get("current", {})
    lines.append(f"Текущий прогон: **{cur.get('run_id')}** "
                 f"({cur.get('app_version')}, {cur.get('device')}, Android {cur.get('android')})")
    lines.append("")
    for block_name, block in (("С предыдущим прогоном", data.get("vs_previous")),
                              ("С самым ранним прогоном", data.get("vs_oldest"))):
        if not block:
            continue
        lines.append(f"## {block_name} ({block['old_run']} → {block['new_run']})")
        lines.append("")
        lines.append(f"Та же сеть: {'да' if block.get('same_network') else 'нет (сравнение ограничено)'}; "
                     f"то же устройство: {'да' if block.get('same_device') else 'нет'}")
        lines.append("")
        stage = block.get("first_broken_stage", {})
        if stage:
            lines.append(f"Первая сломанная стадия: было «{stage.get('before')}», "
                         f"стало «{stage.get('after')}»")
            lines.append("")
        if block.get("metrics"):
            lines.append("| Метрика | Было | Стало | Δ | Δ% |")
            lines.append("|---|---:|---:|---:|---:|")
            for key, values in block["metrics"].items():
                lines.append(f"| {key} | {values['before']} | {values['after']} | "
                             f"{values['delta']} | {values['pct']} |")
            lines.append("")
        if block.get("routes"):
            lines.append("| Маршрут | Было | Стало | Изменилось |")
            lines.append("|---|---|---|---|")
            for row in block["routes"]:
                lines.append(f"| {row['route']} | {row.get('before')} | {row.get('after')} | "
                             f"{'да' if row.get('changed') else 'нет'} |")
            lines.append("")
    lines.append("## Предупреждения")
    for warning in data.get("warnings", []):
        lines.append(f"- {warning}")
    return "\n".join(lines) + "\n"


def compare_router_results(runs: Iterable[RunDigest]) -> dict[str, Any]:
    """Сводная таблица «маршрут → вердикт» по нескольким прогонам (для отчёта)."""
    table: dict[str, dict[str, str]] = {}
    for digest in runs:
        for row in digest.routes:
            route = row.get("route", "?")
            table.setdefault(route, {})[digest.run_id] = row.get("verdict", "?")
    return table


def compare_strategies(run_dir: Path) -> dict[str, Any]:
    """Сравнение стратегий ByeDPI внутри одного прогона (по autotune.json)."""
    data = load_json(Path(run_dir) / "byedpi" / "autotune.json", {}) or {}
    candidates = data.get("candidates", []) or []
    rows = []
    for cand in candidates:
        if not cand.get("checks"):
            continue
        rows.append({
            "id": cand.get("id"), "label": cand.get("label"), "kind": cand.get("kind"),
            "success_rate": cand.get("success_rate"),
            "median_latency_ms": cand.get("median_latency_ms"),
            "cpu_mean": (cand.get("cpu_pct") or {}).get("mean"),
            "quality": cand.get("quality_score"),
        })
    rows.sort(key=lambda r: (-(r["quality"] or 0), r["median_latency_ms"] or 99999))
    return {
        "strategies": rows,
        "profiles": data.get("profiles", {}),
        "best_overall": rows[0] if rows else None,
        "note": "Сравнение относится только к сети текущего прогона.",
    }
