"""Батарея, температура, wakelocks, doze и оценка расхода энергии.

Что реально доступно БЕЗ root на Android 17 / One UI 9:
  * `dumpsys battery` — уровень, температура, напряжение, статус;
  * `dumpsys batterystats <pkg>` — модельная оценка расхода (mAh) по uid, wakelocks,
    время CPU, счётчики радио/сети. Это НЕ «физическое» измерение энергии, а расчёт
    системы по своим моделям — так и пишем в отчёте;
  * `dumpsys thermalservice` — температуры зон устройства;
  * `dumpsys deviceidle` — статус Doze (сон) и whitelist;
  * `dumpsys power` — активные wake lock-и;
  * `dumpsys netstats` — байты по uid (косвенно: больше трафика → больше радио).

Battery Historian в этой системе не обязателен: его можно открыть позже по bugreport.
Комплекс складывает batterystats-срез и, при желании, bugreport — этого достаточно
для Historian без root.

Важно (ТЗ, раздел 10): один замер ничего не доказывает. Поэтому здесь есть серийные
замеры с паузами и явное указание, что оценка «% в час» при коротком тесте грубая.
"""

from __future__ import annotations

import re
import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any

from .device import parse_battery
from .errors import AdbError
from .metrics import MetricsWriter, Sample, trend


def parse_estimated_power(text: str) -> dict[str, Any]:
    """`dumpsys batterystats <pkg>`: «Estimated power use (mAh): …» и разбивка по компонентам."""
    out: dict[str, Any] = {}
    m = re.search(r"Estimated power use \(mAh\):\s*([\d.]+)", text)
    if m:
        out["total_mah"] = float(m.group(1))
    else:
        # В реальном выводе цифра стоит на следующей строке: «Computed drain: N».
        m = re.search(r"Estimated power use \(mAh\):[^\n]*\n[^\n]*?Computed drain:\s*([\d.]+)",
                      text)
        if m:
            out["total_mah"] = float(m.group(1))
    breakdown: dict[str, float] = {}
    for line in text.splitlines():
        mm = re.match(r"\s+([A-Za-z][\w /()+-]{2,40}):\s*([\d.]+)\s*(mAh)?\s*$", line)
        if mm and mm.group(3):
            try:
                breakdown[mm.group(1).strip()] = float(mm.group(2))
            except ValueError:
                continue
    if breakdown:
        out["breakdown_mah"] = breakdown
    m = re.search(r"Uid\s+\d+:\s*([\d.]+)\s*mAh", text) or re.search(r"([\d.]+)\s*mAh", text)
    if m:
        out.setdefault("first_mah", float(m.group(1)))
    return out


def parse_wakelocks(text: str) -> dict[str, Any]:
    """Активные wake lock-и из `dumpsys power` и статистику из batterystats."""
    out: dict[str, Any] = {}
    m = re.search(r"Wake Locks: size=(\d+)", text)
    if m:
        out["active_count"] = int(m.group(1))
    names = re.findall(r"^\s+(\S+)\s+'([^']+)'", text, re.MULTILINE)
    if names:
        out["active"] = [{"tag": n[0], "name": n[1]} for n in names[:20]]
    return out


def parse_wakelock_stats(text: str) -> list[dict[str, Any]]:
    """Строки статистики wakelock-ов из `dumpsys batterystats` (имя + время)."""
    rows: list[dict[str, Any]] = []
    for line in text.splitlines():
        m = re.match(r"\s+([\w.:-]{3,60})\s+\(([\w.]+)\):\s*([\d.]+)\s*(ms|s)\b", line)
        if m:
            value = float(m.group(3))
            ms = value if m.group(4) == "ms" else value * 1000
            rows.append({"name": m.group(1), "package": m.group(2), "ms": ms})
    rows.sort(key=lambda r: r["ms"], reverse=True)
    return rows[:20]


def parse_thermalservice(text: str) -> dict[str, Any]:
    """Температуры и статусы зон из `dumpsys thermalservice`."""
    out: dict[str, Any] = {"temperatures": [], "throttling": [], "status": None}
    m = re.search(r"Thermal Status:\s*(\d+)", text)
    if m:
        out["status"] = int(m.group(1))
    for m in re.finditer(r"Temperature\{([^}]*)\}", text):
        body = m.group(1)
        name = re.search(r"mName=([^,\s]+)", body)
        value = re.search(r"mValue=([-\d.]+)", body)
        if name and value:
            out["temperatures"].append({"name": name.group(1), "celsius": float(value.group(1))})
    for m in re.finditer(r"ThrottlingStatus\{([^}]*)\}", text):
        out["throttling"].append(m.group(1))
    temps = [t["celsius"] for t in out["temperatures"] if isinstance(t.get("celsius"), float)]
    if temps:
        out["max_celsius"] = max(temps)
        out["avg_celsius"] = round(sum(temps) / len(temps), 2)
    return out


def parse_deviceidle(text: str) -> dict[str, Any]:
    """Статус Doze и whitelist (важно для фоновой работы прокси)."""
    out: dict[str, Any] = {}
    m = re.search(r"mState=(\w+)", text)
    if m:
        out["state"] = m.group(1)
    m = re.search(r"mLightState=(\w+)", text)
    if m:
        out["light_state"] = m.group(1)
    out["whitelisted"] = "org.telegram.messenger" in text
    idle_whitelist = re.findall(r"^\s+([a-z][\w.]+)\s*$", text, re.MULTILINE)
    if idle_whitelist:
        out["whitelist_sample"] = idle_whitelist[:15]
    return out


@dataclass
class BatterySession:
    label: str
    started_utc: str = ""
    samples: list[dict[str, Any]] = field(default_factory=list)

    def as_dict(self) -> dict[str, Any]:
        return {"label": self.label, "started_utc": self.started_utc, "samples": self.samples}


class BatteryProbe:
    def __init__(self, adb, log, package: str, metrics: MetricsWriter | None = None,
                 uid: int = 0) -> None:
        self.adb = adb
        self.log = log
        self.package = package
        self.metrics = metrics
        self.uid = uid

    # --- разовые срезы ------------------------------------------------
    def status(self) -> dict[str, Any]:
        try:
            return parse_battery(self.adb.shell("dumpsys battery", check=False, timeout=30))
        except AdbError:
            return {}

    def thermals(self) -> dict[str, Any]:
        try:
            return parse_thermalservice(
                self.adb.shell("dumpsys thermalservice", check=False, timeout=40))
        except AdbError:
            return {}

    def deviceidle(self) -> dict[str, Any]:
        try:
            return parse_deviceidle(self.adb.shell("dumpsys deviceidle", check=False, timeout=40))
        except AdbError:
            return {}

    def power(self) -> dict[str, Any]:
        try:
            return parse_wakelocks(self.adb.shell("dumpsys power", check=False, timeout=40))
        except AdbError:
            return {}

    def app_batterystats(self) -> dict[str, Any]:
        """Расход и wakelock-и по приложению (модельная оценка системы)."""
        try:
            text = self.adb.shell(f"dumpsys batterystats {self.package}", check=False, timeout=90)
        except AdbError:
            return {}
        if not text.strip():
            return {}
        power = parse_estimated_power(text)
        return {
            "estimated_power": power,
            "wakelocks": parse_wakelock_stats(text),
            "raw_size": len(text),
        }

    def checkin_snapshot(self) -> str:
        """`batterystats --checkin` — компактный машиночитаемый срез (для истории)."""
        try:
            return self.adb.shell("dumpsys batterystats --checkin | head -n 400", check=False,
                                  timeout=90)
        except AdbError:
            return ""

    # --- серия ---------------------------------------------------------
    def sample_once(self, label: str) -> dict[str, Any]:
        row: dict[str, Any] = {
            "label": label,
            "t_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        }
        bat = self.status()
        if bat:
            row["level"] = bat.get("level")
            row["temperature_c"] = bat.get("temperature_c")
            row["voltage_mv"] = bat.get("voltage_mv")
        th = self.thermals()
        if th:
            row["thermal_max_c"] = th.get("max_celsius")
            row["thermal_avg_c"] = th.get("avg_celsius")
            row["thermal_status"] = th.get("status")
        wl = self.power()
        if wl:
            row["wakelocks_active"] = wl.get("active_count")
        if self.metrics:
            for key, unit in (("level", "%"), ("temperature_c", "C"), ("thermal_max_c", "C"),
                              ("thermal_status", ""), ("wakelocks_active", "")):
                if isinstance(row.get(key), (int, float)):
                    self.metrics.add(Sample(metric=f"battery_{key}", value=float(row[key]),
                                            unit=unit, extra={"label": label}))
        return row

    def series(self, label: str, duration_s: float = 300.0, interval_s: float = 30.0) -> dict[str, Any]:
        self.log.step(f"Наблюдение за батареей «{label}»: {duration_s:.0f} с, шаг {interval_s:.0f} с")
        session = BatterySession(label=label,
                                 started_utc=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"))
        deadline = time.monotonic() + duration_s
        while time.monotonic() < deadline:
            session.samples.append(self.sample_once(label))
            time.sleep(interval_s)
        data = session.as_dict()
        data["summary"] = self.summarize(session.samples)
        return data

    @staticmethod
    def summarize(samples: list[dict[str, Any]]) -> dict[str, Any]:
        out: dict[str, Any] = {}
        levels = [float(s["level"]) for s in samples if isinstance(s.get("level"), (int, float))]
        temps = [float(s["temperature_c"]) for s in samples
                 if isinstance(s.get("temperature_c"), (int, float))]
        thermal = [float(s["thermal_max_c"]) for s in samples
                   if isinstance(s.get("thermal_max_c"), (int, float))]
        if levels:
            out["level"] = {"start": levels[0], "end": levels[-1],
                            "delta": round(levels[-1] - levels[0], 2)}
            if len(levels) > 1:
                out["level"]["trend"] = trend(levels)
        if temps:
            out["temperature_c"] = {"min": min(temps), "max": max(temps),
                                    "avg": round(sum(temps) / len(temps), 2)}
        if thermal:
            out["thermal_max_c"] = {"min": min(thermal), "max": max(thermal),
                                    "avg": round(sum(thermal) / len(thermal), 2)}
        out["note"] = ("Уровень батареи меняется шагом 1%: короткий тест не даёт точной "
                       "оценки «% в час». Для оценки расхода используйте модельный показатель "
                       "batterystats (mAh) и сравнение одинаковых по длительности прогонов.")
        return out
