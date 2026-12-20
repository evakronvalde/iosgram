"""Сравнение прогонов и метрики: формат metrics_summary.json должен совпадать с чтением."""

from __future__ import annotations

import json
import tempfile
import unittest
from pathlib import Path

from iosgram_diag.compare import (RunDigest, compare_two, compare_with_history,
                                  digest_run, list_runs, markdown_comparison)
from iosgram_diag.metrics import MetricsWriter, Sample


def write(path: Path, data) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")


def make_run(runs: Path, name: str, cpu: float, pss: float, route_verdict: str) -> Path:
    run = runs / name
    run.mkdir(parents=True)
    write(run / "manifest.json", {
        "run_id": name, "finished_utc": "2026-12-20T12:00:00Z", "profile": "полный",
        "device": {"manufacturer": "Samsung", "model": "SM-A556E",
                   "android_release": "15", "oneui": "7.0",
                   "app": {"version_name": "13.4.6"}}})
    write(run / "summary.json", {"private_dns_unchanged": True, "restore_success": True})
    write(run / "network" / "stages.json", {"summary": {"tls": {"checked": 3, "ok": 1}},
                                            "first_broken_stage": "tls"})
    write(run / "network" / "network_state.json", {"wifi": True, "cellular": False,
                                                   "vpn": False, "validated": True})
    write(run / "proxy" / "routes.json", {"routes": [
        {"route": "worker_first", "verdict": route_verdict, "traffic": {"rx_bytes": 1,
                                                                        "tx_bytes": 2}}]})
    write(run / "functional" / "report.json", {"passed": 9, "total": 11, "steps": []})
    write(run / "stability" / "incidents.json", {"incidents": []})
    write(run / "stress" / "report.json", {"total_cycles": 6, "failed_cycles": 0})
    write(run / "restore" / "restore_report.json", {"success": True, "private_dns_ok": True})
    writer = MetricsWriter(run / "metrics")
    for value in (cpu - 0.1, cpu, cpu + 0.1):
        writer.add(Sample(metric="cpu_pct", value=value, unit="%"))
    for value in (pss, pss + 1000, pss + 2000):
        writer.add(Sample(metric="mem_pss_total", value=value, unit="KB"))
    writer.write_summary()
    writer.close()
    return run


class CompareTest(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.runs = Path(self.tmp.name) / "runs"
        self.old = make_run(self.runs, "2026-12-19_10-00-00", 1.0, 200000, "не работает")
        self.new = make_run(self.runs, "2026-12-20_12-00-00", 1.5, 210000, "работает")

    def tearDown(self) -> None:
        self.tmp.cleanup()

    def test_metrics_summary_format_matches_digest(self) -> None:
        data = json.loads((self.new / "metrics" / "metrics_summary.json").read_text("utf-8"))
        self.assertIn("by_metric", data)
        self.assertIn("mean", data["by_metric"]["cpu_pct"])
        digest = digest_run(self.new)
        self.assertAlmostEqual(digest.metrics["cpu_pct"]["mean"], 1.5, places=2)

    def test_digest_fields(self) -> None:
        d = digest_run(self.new)
        self.assertEqual(d.profile, "полный")
        self.assertEqual(d.device, "Samsung SM-A556E")
        self.assertEqual(d.app_version, "13.4.6")
        self.assertEqual(d.first_broken_stage, "tls")
        self.assertAlmostEqual(d.functional_ratio, 0.818, places=3)
        self.assertTrue(d.restore_ok)
        self.assertTrue(d.private_dns_ok)
        self.assertEqual(d.stress_failed, 0)

    def test_compare_two(self) -> None:
        data = compare_two(digest_run(self.old), digest_run(self.new))
        self.assertTrue(data["same_device"])
        self.assertTrue(data["same_network"])
        self.assertIn("cpu_pct", data["metrics"])
        self.assertAlmostEqual(data["metrics"]["cpu_pct"]["delta"], 0.5, places=2)
        self.assertAlmostEqual(data["metrics"]["cpu_pct"]["pct"], 50.0, places=1)
        self.assertTrue(any(r["route"] == "worker_first" and r["changed"]
                            for r in data["routes"]))

    def test_markdown_comparison(self) -> None:
        result = compare_with_history(self.new, self.runs)
        text = markdown_comparison(result)
        self.assertIn("2026-12-19_10-00-00", text)
        self.assertIn("cpu_pct", text)
        self.assertIn("|", text)
        self.assertIn("work", text.lower())  # worker_first фигурирует в таблице маршрутов

    def test_compare_with_history_writes_files(self) -> None:
        result = compare_with_history(self.new, self.runs)
        self.assertTrue(result)
        self.assertTrue((self.new / "analysis" / "comparison.json").exists())
        self.assertTrue((self.new / "analysis" / "comparison.md").exists())
        saved = json.loads((self.new / "analysis" / "comparison.json").read_text("utf-8"))
        self.assertIn("vs_previous", saved)

    def test_compare_without_history(self) -> None:
        result = compare_with_history(self.old, self.runs / "empty")
        self.assertNotIn("vs_previous", result)
        self.assertIn("warnings", result)
        self.assertTrue((self.old / "analysis" / "comparison.json").exists())

    def test_list_runs_order(self) -> None:
        runs = list_runs(self.runs)
        self.assertEqual([r.name for r in runs][:2],
                         ["2026-12-20_12-00-00", "2026-12-19_10-00-00"])

    def test_missing_metrics_do_not_crash(self) -> None:
        d = RunDigest(run_id="x", path="x")
        self.assertEqual(d.metrics, {})
        data = compare_two(d, d)
        self.assertEqual(data["metrics"], {})


if __name__ == "__main__":
    unittest.main()
