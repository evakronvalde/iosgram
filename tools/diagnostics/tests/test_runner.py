"""Планировщик: покрытие шагов, безопасное поведение при сбоях, финализация прогона."""

from __future__ import annotations

import json
import tempfile
import unittest
from pathlib import Path

from iosgram_diag import version as V
from iosgram_diag.config import PROFILES, STEP_TITLES, load_settings
from iosgram_diag.interaction import HeadlessInteraction
from iosgram_diag.log import Logger
from iosgram_diag.runner import STATUS_FAIL, Runner


def write(path: Path, data) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")


class RunnerSetupTest(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.settings = load_settings({"paths": {"workdir": self.tmp.name}})
        self.runner = Runner(self.settings, HeadlessInteraction(),
                             log=Logger(echo=False))

    def tearDown(self) -> None:
        self.runner.metrics.close()
        self.runner.log.close()
        self.tmp.cleanup()

    def test_every_profile_step_is_implemented(self) -> None:
        implemented = set(self.runner._steps)
        for name, prof in PROFILES.items():
            for step in prof["steps"]:
                self.assertIn(step, implemented, f"{name}: шаг {step} не реализован")
                self.assertIn(step, STEP_TITLES, f"{name}: шаг {step} без названия")

    def test_all_titles_present(self) -> None:
        self.assertEqual(set(self.runner._steps), set(STEP_TITLES))

    def test_artifact_dirs_created(self) -> None:
        for sub in ("logs", "network", "proxy", "byedpi", "performance", "battery",
                    "traces", "screenshots", "metrics", "recommendations",
                    "functional", "ui", "stability", "stress", "runs_meta"):
            self.assertTrue((self.runner.run_dir / sub).is_dir(), sub)

    def test_manifest_header_has_policy(self) -> None:
        header = self.runner._manifest_header(["env", "report"])
        self.assertIn("policy", header)
        self.assertEqual(header["release_under_test"]["commit"], V.RELEASE_COMMIT)
        self.assertEqual(header["components"]["byedpi"]["preferred_port"], 1089)
        self.assertIn("не изменяется", header["policy"]["private_dns"])

    def test_unknown_step_is_skipped(self) -> None:
        outcome = self.runner._run_step("нет_такого_шага", "Неизвестно")
        self.assertEqual(outcome.status, "пропущен")
        self.assertIn("неизвестный шаг", outcome.detail)

    def test_step_exception_becomes_failed_outcome(self) -> None:
        def broken() -> None:
            raise ValueError("поломка для теста")

        self.runner._steps["broken"] = broken  # type: ignore[assignment]
        outcome = self.runner._run_step("broken", "Сломанный шаг")
        self.assertEqual(outcome.status, STATUS_FAIL)
        self.assertIn("ValueError", outcome.error)
        self.assertGreaterEqual(outcome.duration_s, 0.0)

    def test_progress_callback(self) -> None:
        calls: list[tuple[str, float, str]] = []
        runner = Runner(self.settings, HeadlessInteraction(),
                        progress=lambda t, f, s: calls.append((t, f, s)))
        runner._notify("Тест", 0.5, "шаг 1/2")
        self.assertEqual(calls, [("Тест", 0.5, "шаг 1/2")])
        runner.metrics.close()
        runner.log.close()


class FinalizeTest(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.settings = load_settings({"paths": {"workdir": self.tmp.name}})
        self.runner = Runner(self.settings, HeadlessInteraction(), log=Logger(echo=False))
        self.run_dir = self.runner.run_dir
        self.runner.result.manifest = self.runner._manifest_header(["analysis", "report"])
        self.runner.result.manifest["device"] = {
            "manufacturer": "Samsung", "model": "SM-A556E", "android_release": "15",
            "android_sdk": 35, "oneui": "7.0", "abi": "arm64-v8a",
            "app": {"package": V.APP_PACKAGE, "version_name": "13.4.6", "version_code": 7430,
                    "target_sdk": 34}}
        write(self.run_dir / "network" / "stages.json",
              {"summary": {"dns": {"checked": 2, "ok": 2, "failed": 0,
                                   "median_latency_ms": 20, "fail_codes": []}},
               "first_broken_stage": "ok"})
        write(self.run_dir / "proxy" / "routes.json", {"routes": []})
        write(self.run_dir / "restore" / "restore_report.json",
              {"success": True, "private_dns_ok": True})

    def tearDown(self) -> None:
        try:
            self.runner.metrics.close()
        except Exception:  # noqa: BLE001
            pass
        self.tmp.cleanup()

    def test_analysis_and_report_chain(self) -> None:
        analysis = self.runner.step_analysis()
        self.assertEqual(analysis.status, "выполнен")
        self.assertTrue((self.run_dir / "analysis" / "comparison.json").exists())
        report = self.runner.step_report()
        self.assertEqual(report.status, "выполнен")
        self.assertTrue((self.run_dir / "report.md").exists())
        self.assertTrue((self.run_dir / "report.html").exists())
        self.runner.result.steps.extend([analysis, report])
        self.runner._finish()
        manifest = json.loads((self.run_dir / "manifest.json").read_text(encoding="utf-8"))
        self.assertIn("steps", manifest)
        summary = json.loads((self.run_dir / "summary.json").read_text(encoding="utf-8"))
        # счётчики шагов и содержательные выводы отчёта живут в одном файле
        self.assertIn("steps_done", summary)
        self.assertEqual(summary["release_tag"], V.RELEASE_TAG)
        self.assertIn("private_dns_unchanged", summary)

    def test_current_pointer(self) -> None:
        self.runner._finish()
        pointer = self.settings.workdir / "current"
        marker = self.settings.workdir / "CURRENT_RUN.txt"
        self.assertTrue(pointer.exists() or marker.exists())
        if marker.exists():
            self.assertIn(self.run_dir.name, marker.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
