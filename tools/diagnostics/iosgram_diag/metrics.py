"""Единый формат временных рядов: CSV + JSON + сводки.

Все измерения (CPU, RAM, батарея, сеть) пишутся в один и тот же формат:
    t_mono_s, t_utc, metric, value, unit, extra{json}

Это позволяет строить графики и сравнивать прогоны без знания деталей каждого модуля.
"""

from __future__ import annotations

import csv
import json
import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from statistics import mean, median
from typing import Any, Iterable


@dataclass
class Sample:
    metric: str
    value: float
    unit: str = ""
    extra: dict[str, Any] = field(default_factory=dict)
    t_mono_s: float = 0.0
    t_utc: str = ""

    def __post_init__(self) -> None:
        if not self.t_utc:
            self.t_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.%f")[:-3] + "Z"
        if not self.t_mono_s:
            self.t_mono_s = time.monotonic()

    def as_dict(self) -> dict[str, Any]:
        d = {"t_mono_s": round(self.t_mono_s, 3), "t_utc": self.t_utc,
             "metric": self.metric, "value": self.value, "unit": self.unit}
        if self.extra:
            d["extra"] = self.extra
        return d


class MetricsWriter:
    """Пишет метрики в metrics.csv и metrics.jsonl по мере поступления."""

    FIELDS = ("t_utc", "t_mono_s", "metric", "value", "unit", "extra")

    def __init__(self, directory: Path) -> None:
        self.dir = Path(directory)
        self.dir.mkdir(parents=True, exist_ok=True)
        self.csv_path = self.dir / "metrics.csv"
        self.jsonl_path = self.dir / "metrics.jsonl"
        self._csv_fh = open(self.csv_path, "w", encoding="utf-8", newline="")
        self._csv = csv.DictWriter(self._csv_fh, fieldnames=list(self.FIELDS))
        self._csv.writeheader()
        self._jsonl_fh = open(self.jsonl_path, "w", encoding="utf-8", buffering=1)
        self.samples: list[Sample] = []

    def add(self, sample: Sample) -> Sample:
        self.samples.append(sample)
        row = sample.as_dict()
        row["extra"] = json.dumps(row.get("extra", {}), ensure_ascii=False) if row.get("extra") else ""
        self._csv.writerow(row)
        self._csv_fh.flush()
        self._jsonl_fh.write(json.dumps(sample.as_dict(), ensure_ascii=False) + "\n")
        return sample

    def add_many(self, samples: Iterable[Sample]) -> None:
        for s in samples:
            self.add(s)

    def close(self) -> None:
        for fh in (self._csv_fh, self._jsonl_fh):
            try:
                fh.close()
            except Exception:  # noqa: BLE001
                pass

    # --- сводки --------------------------------------------------------
    def by_metric(self) -> dict[str, dict[str, Any]]:
        groups: dict[str, list[float]] = {}
        for s in self.samples:
            groups.setdefault(s.metric, []).append(float(s.value))
        out: dict[str, Any] = {}
        for metric, values in groups.items():
            if not values:
                continue
            out[metric] = summarize(values)
        return out

    def write_summary(self, name: str = "metrics_summary.json") -> Path:
        path = self.dir / name
        with open(path, "w", encoding="utf-8") as fh:
            json.dump({"count": len(self.samples), "by_metric": self.by_metric()},
                      fh, ensure_ascii=False, indent=2)
        return path


def summarize(values: list[float]) -> dict[str, Any]:
    """Среднее/медиана/пик/минимум + «хвост» (p95) — без внешних зависимостей."""
    vals = sorted(float(v) for v in values)
    n = len(vals)
    if n == 0:
        return {}
    p95 = vals[min(n - 1, int(round(0.95 * (n - 1))))]
    return {
        "n": n,
        "mean": round(mean(vals), 3),
        "median": round(median(vals), 3),
        "min": round(vals[0], 3),
        "max": round(vals[-1], 3),
        "p95": round(p95, 3),
    }


def load_run_metrics(run_dir: Path) -> dict[str, dict[str, Any]]:
    """Читает metrics.jsonl прогона и возвращает сводку по метрикам."""
    path = Path(run_dir) / "metrics" / "metrics.jsonl"
    groups: dict[str, list[float]] = {}
    if not path.exists():
        return {}
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        try:
            row = json.loads(line)
        except json.JSONDecodeError:
            continue
        groups.setdefault(row.get("metric", "?"), []).append(float(row.get("value", 0)))
    return {k: summarize(v) for k, v in groups.items()}


def trend(values: list[float]) -> dict[str, Any]:
    """Оценка тренда (рост памяти = возможная утечка)."""
    if len(values) < 4:
        return {"trend": "недостаточно данных", "slope": 0.0}
    n = len(values)
    xs = list(range(n))
    mean_x = mean(xs)
    mean_y = mean(values)
    num = sum((x - mean_x) * (y - mean_y) for x, y in zip(xs, values))
    den = sum((x - mean_x) ** 2 for x in xs) or 1
    slope = num / den
    first_half = mean(values[: n // 2])
    second_half = mean(values[n // 2:])
    delta_pct = (second_half - first_half) / first_half * 100 if first_half else 0
    direction = "рост" if slope > 0 else ("снижение" if slope < 0 else "стабильно")
    return {
        "trend": direction,
        "slope_per_sample": round(slope, 4),
        "delta_pct": round(delta_pct, 2),
        "verdict": ("похоже на утечку: память устойчиво растёт"
                    if slope > 0 and delta_pct > 12 else
                    "нормальное поведение с кэшированием" if slope > 0 else "стабильно"),
    }
