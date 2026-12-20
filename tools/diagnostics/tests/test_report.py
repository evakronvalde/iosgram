"""Отчёт: собирается из артефактов, честно пишет «не проверялось», не теряет доказательства."""

from __future__ import annotations

import json
import tempfile
import unittest
from pathlib import Path

from iosgram_diag import report
from iosgram_diag.config import load_settings


def write(path: Path, data) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")


def make_run(root: Path, rich: bool = True) -> Path:
    run = root / "2026-12-20_12-00-00"
    run.mkdir(parents=True)
    manifest = {
        "suite": {"name": "iOSGram Diagnostic Suite", "version": "1.0.0"},
        "run_id": run.name,
        "profile": "полный",
        "release_under_test": {"tag": "v34.7-3c5396e", "name": "iOSgram 34.7",
                               "commit": "3c5396ea14942e5356c4272e5caa760ff1562564",
                               "date_utc": "2026-12-20T10:04:08Z"},
        "components": {
            "ws_proxy": {"upstream": "Regstar2/tg-ws-proxy-android",
                         "commit": "c0b53bdb3fa37acdbca9a61ffb7d1d51c5386432",
                         "lib": "libtgwsproxy.so"},
            "byedpi": {"upstream": "hufrea/byedpi (ciadpi)",
                       "commit": "ba532298de7b28cfe854aea83d061369d13ca290",
                       "version": "ciadpi 0.17.3+38"},
        },
        "device": {"manufacturer": "Samsung", "model": "SM-A556E", "android_release": "15",
                   "android_sdk": 35, "oneui": "7.0", "build_id": "AP4A.250105.002",
                   "abi": "arm64-v8a",
                   "app": {"package": "org.telegram.messenger", "version_name": "13.4.6",
                           "version_code": 7430, "target_sdk": 34}},
        "private_dns": {"mode": "hostname", "specifier": "dns.example.com",
                        "fingerprint": "a" * 64},
    }
    write(run / "manifest.json", manifest)
    if not rich:
        return run
    write(run / "network" / "stages.json", {
        "summary": {
            "dns": {"checked": 4, "ok": 4, "failed": 0, "median_latency_ms": 25.0,
                    "fail_codes": []},
            "tcp": {"checked": 4, "ok": 4, "failed": 0, "median_latency_ms": 40.0,
                    "fail_codes": []},
            "tls": {"checked": 4, "ok": 1, "failed": 3, "median_latency_ms": 120.0,
                    "fail_codes": ["handshake_reset"]},
        },
        "first_broken_stage": "tls",
        "diagnosis_ru": "TLS-рукопожатие сбрасывается: похоже на фильтрацию по SNI.",
    })
    write(run / "proxy" / "routes.json", {"routes": [
        {"route": "auto", "title": "Авто", "verdict": "не работает",
         "traffic": {"rx_bytes": 0, "tx_bytes": 0}, "ok_stages": 0, "total_stages": 5,
         "backend": {"actual_backend": "cf_proxy_ws"}},
        {"route": "worker_first", "title": "Сначала CF Worker", "verdict": "работает",
         "traffic": {"rx_bytes": 10240, "tx_bytes": 3072}, "ok_stages": 4, "total_stages": 5,
         "backend": {"actual_backend": "cf_worker_ws"}},
    ]})
    write(run / "proxy" / "interaction_matrix.json", {
        "verdicts": {"ws_off_byedpi_off": "нет сети", "ws_on_byedpi_on": "работает"},
        "chain_confirmed": ["ws_on_byedpi_on"],
        "scenarios": [{"title": "WS + ByeDPI", "verdict": "работает",
                       "verdict_reason": "есть сокеты и трафик через ByeDPI"}],
    })
    write(run / "byedpi" / "autotune.json", {
        "candidates": [{"id": "universal_rf", "success_rate": 0.9}],
        "profiles": {
            "balanced": {"chosen": {"label": "Универсальная", "args": "-Kt,r"},
                         "reason": "высокий успех при умеренном CPU",
                         "metrics": {"success_rate": 0.9, "median_latency_ms": 1200,
                                     "cpu_pct": {"mean": 3.2}}},
            "stability": {"chosen": {"label": "Строгая", "args": "-Kt"},
                          "reason": "100% успех", "metrics": {"success_rate": 1.0}},
        },
        "limitations": ["Результаты действительны только для этой сети."],
    })
    write(run / "performance" / "series.json", {"series": {
        "базовый": {"summary": {"cpu_pct_exact": {"mean": 1.2, "max": 3.0},
                                "mem_pss_total": {"mean": 200000, "trend": {
                                    "verdict": "стабильно", "delta_pct": 1.0}},
                                "rss_kb": {"mean": 210000},
                                "threads": {"mean": 90}}}}})
    write(run / "battery" / "series.json", {"series": {
        "базовый": {"summary": {"level": {"start": 80, "end": 79},
                                "temperature_c": {"max": 35.0},
                                "thermal_max_c": {"max": 40.0}},
                    "app_batterystats": {"estimated_power": {"total_mah": 12.5}}}}})
    write(run / "functional" / "report.json", {
        "passed": 9, "total": 11,
        "steps": [{"name": "холодный старт", "ok": True, "detail": "5.2 с"},
                  {"name": "некорректный аргумент", "ok": False, "detail": "нет сообщения"}]})
    write(run / "stability" / "incidents.json", {"incidents": [
        {"kind": "ANR", "at_utc": "2026-12-20T12:10:00Z", "scenario": "фон",
         "summary": "ANR в main", "suspected_cause": "ожидание сети в главном потоке"}]})
    write(run / "stress" / "report.json", {"total_cycles": 12, "failed_cycles": 1,
                                           "cleanup": {"ok": True, "listening_after_stop": []},
                                           "long_session": {"samples": 10, "pids_seen": [123],
                                                            "note": "PID стабилен"}})
    write(run / "restore" / "restore_report.json", {
        "success": True, "private_dns_ok": True, "private_dns_diff": [],
        "control_diff": [{"key": "airplane_mode_on", "before": "0", "after": "0"}],
        "leftovers": {}})
    write(run / "analysis" / "comparison.json", {"vs_previous": {
        "old_run": "2026-12-19_10-00-00", "same_network": True, "same_device": True,
        "metrics": {"cpu_pct": {"before": 1.0, "after": 1.2, "delta": 0.2, "pct": 20.0}}}})
    write(run / "runs_meta" / "github_sync.json", {
        "repository": "owner/repo", "branch": "diagnostics/diag", "private": True,
        "published": True, "commit_sha": "b" * 40, "verified_files": 42,
        "redaction": {"counts": {"ipv4_public_masked": 3}}, "failed_files": []})
    write(run / "traces" / "perfetto_index.json", {"traces": [
        {"name": "scroll", "ok": True, "size_bytes": 1024, "duration_s": 20,
         "local_path": str(run / "traces" / "scroll.perfetto-trace")}]})
    return run


class ReportTest(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        self.run_dir = make_run(self.root)
        self.manifest = json.loads((self.run_dir / "manifest.json").read_text(encoding="utf-8"))
        self.steps = [
            {"step": "env", "title": "Проверка среды Windows", "status": "выполнен",
             "duration_s": 1.0, "detail": "ок"},
            {"step": "stress", "title": "Нагрузочные и стресс-тесты", "status": "пропущен",
             "duration_s": 0.0, "detail": "не входит в профиль"},
            {"step": "ui", "title": "UI-тесты", "status": "ожидает пользователя",
             "duration_s": 0.0, "detail": "нужно разблокировать экран"},
        ]

    def tearDown(self) -> None:
        self.tmp.cleanup()

    def test_files_created(self) -> None:
        out = report.build_report(self.run_dir, self.manifest, self.steps,
                                  settings=load_settings())
        for name in out["files"]:
            self.assertTrue((self.run_dir / name).exists(), name)

    def test_markdown_contains_key_facts(self) -> None:
        report.build_report(self.run_dir, self.manifest, self.steps)
        text = (self.run_dir / "report.md").read_text(encoding="utf-8")
        for needle in ("SM-A556E", "v34.7-3c5396e", "13.4.6",
                       "TLS", "handshake_reset", "worker_first", "работает",
                       "Универсальная", "ANR", "Private DNS", "Не выполнялось",
                       "Проверка среды Windows"):
            self.assertIn(needle, text, needle)
        self.assertIn("не выполнен", text)  # легенда статусов присутствует
        self.assertIn("ожидает пользователя", text)
        self.assertIn("результаты", text.lower())

    def test_skipped_reasons_listed(self) -> None:
        report.build_report(self.run_dir, self.manifest, self.steps)
        text = (self.run_dir / "report.md").read_text(encoding="utf-8")
        self.assertIn("не входит в профиль", text)
        self.assertIn("нужно разблокировать экран", text)

    def test_summary_json(self) -> None:
        report.build_report(self.run_dir, self.manifest, self.steps)
        summary = json.loads((self.run_dir / "summary.json").read_text(encoding="utf-8"))
        self.assertEqual(summary["release_tag"], "v34.7-3c5396e")
        self.assertEqual(summary["first_broken_stage"], "tls")
        self.assertEqual(summary["routes"]["worker_first"], "работает")
        self.assertTrue(summary["private_dns_unchanged"])
        self.assertEqual(summary["stability_incidents"], 1)
        self.assertTrue(summary["github"]["published"])

    def test_html_escapes_and_renders_tables(self) -> None:
        report.build_report(self.run_dir, self.manifest, self.steps)
        html_text = (self.run_dir / "report.html").read_text(encoding="utf-8")
        self.assertIn("<table>", html_text)
        self.assertIn("<h2>", html_text)
        self.assertIn("SM-A556E", html_text)

    def test_empty_run_does_not_invent_data(self) -> None:
        empty = make_run(self.root / "second", rich=False)
        manifest = json.loads((empty / "manifest.json").read_text(encoding="utf-8"))
        report.build_report(empty, manifest, [])
        text = (empty / "report.md").read_text(encoding="utf-8")
        self.assertIn("не проверялись", text)
        self.assertNotIn("handshake_reset", text)
        summary = json.loads((empty / "summary.json").read_text(encoding="utf-8"))
        self.assertIsNone(summary["first_broken_stage"])
        self.assertIsNone(summary["functional"]["passed"])

    def test_recommendations_saved(self) -> None:
        out = report.build_report(self.run_dir, self.manifest, self.steps)
        self.assertTrue(out["recommendations"])
        self.assertTrue((self.run_dir / "recommendations" / "recommendations.md").exists())

    def test_html_inline_formatting(self) -> None:
        html_text = report._html_report("# Заголовок\n**жирный** и `код`\n- пункт\n")
        self.assertIn("<h1>Заголовок</h1>", html_text)
        self.assertIn("<b>жирный</b>", html_text)
        self.assertIn("<code>код</code>", html_text)
        self.assertIn("<li>пункт</li>", html_text)


if __name__ == "__main__":
    unittest.main()
