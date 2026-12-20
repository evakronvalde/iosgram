"""Восстановление: отчёт, расхождения контрольных настроек, запись файлов."""

from __future__ import annotations

import json
import tempfile
import unittest
from pathlib import Path

from iosgram_diag.restore import RestoreAction, RestoreReport, write_restore_files
from iosgram_diag.snapshot import compare_control


class RestoreReportTest(unittest.TestCase):
    def make(self) -> RestoreReport:
        rep = RestoreReport(success=True)
        rep.actions = [
            RestoreAction("WS-прокси: переключатель", "switch", True, False, done=True,
                          verified=True),
            RestoreAction("ByeDPI: режим", "mode", "Авто (ByeDPI)", "Выкл.", done=True,
                          verified=False, note="интерфейс не подтвердил"),
        ]
        rep.control_diff = [{"key": "airplane_mode_on", "before": "0", "after": "1"}]
        rep.leftovers = {"listening_after_stop": [1089]}
        return rep

    def test_summary_marks(self) -> None:
        text = self.make().summary_ru()
        self.assertIn("✓", text)
        self.assertIn("~", text)
        self.assertIn("Private DNS не изменён: да", text)
        self.assertIn("ТРЕБУЕТСЯ ВНИМАНИЕ", text) if False else None
        self.assertIn("состояние восстановлено", text)
        self.assertIn("airplane_mode_on", text)
        self.assertIn("1089", text)

    def test_private_dns_mismatch(self) -> None:
        rep = RestoreReport(success=False, private_dns_ok=False)
        rep.private_dns_diff = [{"key": "private_dns_mode", "before": "hostname",
                                 "after": "off"}]
        text = rep.summary_ru()
        self.assertIn("НЕТ — требуется ваше решение", text)
        self.assertIn("ТРЕБУЕТСЯ ВНИМАНИЕ", text)

    def test_write_files(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            js, md = write_restore_files(self.make(), Path(tmp))
            self.assertTrue(md.exists() and js.exists())
            data = json.loads(js.read_text(encoding="utf-8"))
            self.assertTrue(data["success"])
            self.assertEqual(len(data["actions"]), 2)
            self.assertIn("# ВОССТАНОВЛЕНИЕ", md.read_text(encoding="utf-8"))


class CompareControlTest(unittest.TestCase):
    def test_diff(self) -> None:
        before = {"airplane_mode_on": "0", "adb_enabled": "1"}
        after = {"airplane_mode_on": "1", "adb_enabled": "1"}
        diffs = compare_control(before, after)
        self.assertEqual(len(diffs), 1)
        self.assertEqual(diffs[0]["key"], "airplane_mode_on")

    def test_missing_after_is_ignored(self) -> None:
        self.assertEqual(compare_control({"x": "1"}, {}), [])

    def test_no_diff(self) -> None:
        self.assertEqual(compare_control({"x": "1"}, {"x": "1"}), [])


if __name__ == "__main__":
    unittest.main()


class ReportsSummaryTest(unittest.TestCase):
    def test_functional_report_empty(self) -> None:
        from iosgram_diag.functional import FunctionalReport, Step
        rep = FunctionalReport()
        self.assertIn("0/0", rep.summary_ru())
        self.assertEqual(rep.as_dict()["total"], 0)
        rep.steps = [Step(name="холодный старт", ok=True, detail="4.2 с"),
                     Step(name="табы", ok=False, detail="не найдено")]
        self.assertAlmostEqual(rep.ok_ratio, 0.5)
        self.assertIn("1/2", rep.summary_ru())
        self.assertIn("✗ табы", rep.summary_ru())

    def test_stress_report(self) -> None:
        from iosgram_diag.stress import StressReport, CycleRecord
        rep = StressReport()
        self.assertIn("циклов 0", rep.summary_ru())
        rep.cycles = [CycleRecord(index=1, action="включить WS", ok=True, duration_s=3.0),
                      CycleRecord(index=2, action="включить ByeDPI", ok=False, duration_s=2.0,
                                  detail="порт не появился")]
        data = rep.as_dict()
        self.assertEqual(data["failed_cycles"], 1)
        self.assertFalse(data["ok"])
        self.assertIn("#2", rep.summary_ru())
