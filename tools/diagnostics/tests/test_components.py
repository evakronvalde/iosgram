"""Компоненты без устройства: селекторы, автоподбор, упаковка, CLI, версия."""

from __future__ import annotations

import hashlib
import json
import tempfile
import unittest
from pathlib import Path

from iosgram_diag import version as V
from iosgram_diag.autotune import Autotuner, Candidate, save_autotune
from iosgram_diag.byedpi import Preset
from iosgram_diag.cli import build_parser
from iosgram_diag.config import load_settings
from iosgram_diag.errors import EnvProblem
from iosgram_diag.log import Logger
from iosgram_diag.packaging import (prepare_for_publish, reassemble, split_file,
                                    verify_split)
from iosgram_diag.selectors import SelectorMap, guess_selector_candidates, load_selectors


class FakeByeDpi:
    def __init__(self) -> None:
        self.presets = [Preset(id="p1", name_ru="Пресет один", name_en="One", args="-Kt"),
                        Preset(id="p2", name_ru="Пресет два", name_en="Two", args="-At,r")]
        self.autotune_cfg = {
            "single_flags": {"-K": ["-Kt", "-Ku"], "-s": ["-s5", "-s25"]},
            "combinations": [{"id": "combo_a", "args": "-Kt -s5"}],
            "max_candidates": 6,
            "repeat_checks": 2,
        }


class SelectorTest(unittest.TestCase):
    def test_load_and_lookup(self) -> None:
        sel = load_selectors()
        self.assertIsInstance(sel, SelectorMap)
        self.assertIn("ws_toggle", sel.elements)
        self.assertEqual(sel.package, "org.telegram.messenger")
        self.assertTrue(sel.screen("ws_proxy").any)
        self.assertTrue(sel.element("ws_toggle").texts)

    def test_missing_element_gives_hint(self) -> None:
        sel = load_selectors()
        with self.assertRaises(EnvProblem) as ctx:
            sel.element("нет_такого")
        self.assertIn("калибровку", str(ctx.exception))

    def test_to_dict_roundtrip(self) -> None:
        sel = load_selectors()
        data = sel.to_dict()
        self.assertIn("elements", data)
        clone = SelectorMap(data)
        self.assertEqual(clone.element("ws_toggle").texts, sel.element("ws_toggle").texts)

    def test_guess_candidates(self) -> None:
        texts = ["Включить", "Отмена", "WS-прокси", "Авто"]
        cands = guess_selector_candidates(texts)
        self.assertIsInstance(cands, list)


class AutotunePlanTest(unittest.TestCase):
    def setUp(self) -> None:
        self.log = Logger(echo=False)
        self.settings = load_settings()
        self.tuner = Autotuner(FakeByeDpi(), probes=None, log=self.log, settings=self.settings)

    def test_plan_order_and_limit(self) -> None:
        plan = self.tuner.plan()
        self.assertLessEqual(len(plan), 6)
        self.assertEqual(plan[0].kind, "preset")
        self.assertEqual(plan[0].id, "p1")
        kinds = [c.kind for c in plan]
        self.assertIn("flag", kinds)

    def test_plan_ids_unique(self) -> None:
        plan = self.tuner.plan()
        ids = [c.id for c in plan]
        self.assertEqual(len(ids), len(set(ids)), ids)

    def test_plan_interleaves_axes(self) -> None:
        tuner = Autotuner(FakeByeDpi(), None, self.log, self.settings)
        plan = tuner.plan()
        flags = [c.label.split()[0] for c in plan if c.kind == "flag"]
        self.assertEqual(flags[:2], ["-K", "-s"], "оси должны чередоваться, а не идти подряд")

    def test_quality_score_prefers_success(self) -> None:
        good = Candidate(id="a", label="a", kind="flag", checks=[{}] * 4)
        good.success_count = 4
        good.latencies_ms = [500, 600, 700, 800]
        bad = Candidate(id="b", label="b", kind="flag", checks=[{}] * 4)
        bad.success_count = 1
        bad.latencies_ms = [300, 300, 300, 300]
        self.assertGreater(good.quality_score(), bad.quality_score())

    def test_quality_score_without_checks(self) -> None:
        self.assertEqual(Candidate(id="x", label="x", kind="flag").quality_score(), 0.0)

    def test_save_autotune(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            result = self.tuner.result
            result.candidates = self.tuner.plan()
            path = save_autotune(result, Path(tmp) / "autotune.json")
            data = json.loads(path.read_text(encoding="utf-8"))
            self.assertIn("candidates", data)
            self.assertIn("profiles", data)
            self.assertEqual(len(data["candidates"]), len(result.candidates))


class PackagingTest(unittest.TestCase):
    def test_split_verify_reassemble(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            payload = bytes(range(256)) * 4000  # ~1 МБ
            src = root / "trace.perfetto-trace"
            src.write_bytes(payload)
            res = split_file(src, root / "parts", chunk_size=100_000)
            self.assertGreater(len(res.parts), 1)
            check = verify_split(root / "parts" / (src.name + ".manifest.json"))
            self.assertTrue(check.get("ok"), check)
            restored = reassemble(root / "parts" / (src.name + ".manifest.json"),
                                  root / "restored.bin")
            self.assertEqual(hashlib.sha256(restored.read_bytes()).hexdigest(),
                             hashlib.sha256(payload).hexdigest())

    def test_prepare_for_publish_reports_small_files_untouched(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / "report.md").write_text("ok", encoding="utf-8")
            data = prepare_for_publish(root)
            self.assertIsInstance(data, dict)
            self.assertTrue((root / "report.md").exists())

    def test_manifest_records_sizes(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            src = root / "big.bin"
            src.write_bytes(b"0123456789" * 100)
            res = split_file(src, root / "out", chunk_size=300)
            manifest = json.loads((root / "out" / (src.name + ".manifest.json")).read_text("utf-8"))
            self.assertEqual(manifest["original"], "big.bin")
            self.assertEqual(manifest["original_size"], 1000)
            self.assertEqual(sum(p["size"] for p in manifest["parts"]), 1000)
            self.assertEqual(len(res.parts), len(manifest["parts"]))


class CliParserTest(unittest.TestCase):
    def test_parser_builds(self) -> None:
        parser = build_parser()
        args = parser.parse_args(["run", "--profile", "сеть", "--autopilot"])
        self.assertEqual(args.cmd, "run")
        self.assertEqual(args.profile, "сеть")
        self.assertTrue(args.autopilot)

    def test_all_commands_have_handlers(self) -> None:
        parser = build_parser()
        for cmd in ("doctor", "devices", "pair", "run", "calibrate", "restore",
                    "history", "compare", "publish", "report", "selftest", "gui",
                    "wizard", "menu", "apps"):
            sub = parser._subparsers._group_actions[0].choices[cmd]  # type: ignore[attr-defined]
            self.assertTrue(callable(getattr(sub, "get_default", lambda x: None)("func")))

    def test_pair_requires_addr_and_code(self) -> None:
        parser = build_parser()
        with self.assertRaises(SystemExit):
            parser.parse_args(["pair"])

    def test_profiles_listed(self) -> None:
        from iosgram_diag.config import PROFILES
        parser = build_parser()
        args = parser.parse_args(["--profile", "минимум", "run"])
        self.assertEqual(args.profile, "минимум")
        self.assertIn("минимум", PROFILES)


class VersionTest(unittest.TestCase):
    def test_release_metadata(self) -> None:
        self.assertEqual(V.RELEASE_TAG, "v34.7-3c5396e")
        self.assertEqual(len(V.RELEASE_COMMIT), 40)
        self.assertEqual(len(V.RELEASE_APK_SHA256), 64)
        self.assertEqual(V.WSPROXY_MT_PORT_DEFAULT, 1443)
        self.assertEqual(V.BYEDPI_PORT_PREFERRED, 1089)
        self.assertFalse(V.TCP_FALLBACK_ENABLED_IN_RELEASE)
        for route in ("auto", "worker_first", "direct_only"):
            self.assertIn(route, V.ROUTES)

    def test_ports_consistent_with_readme_values(self) -> None:
        self.assertEqual(V.APP_PACKAGE, "org.telegram.messenger")
        self.assertIn(V.WSPROXY_SO, V.NATIVE_LIBS)
        self.assertIn(V.BYEDPI_SO, V.NATIVE_LIBS)


if __name__ == "__main__":
    unittest.main()


class AutotuneProfilesTest(unittest.TestCase):
    def make_tuner(self):
        log = Logger(echo=False)
        tuner = Autotuner(FakeByeDpi(), None, log, load_settings())
        return tuner

    @staticmethod
    def candidate(cid, successes, total, latencies, cpu):
        c = Candidate(id=cid, label=f"кандидат {cid}", kind="flag", args=f"-{cid}")
        c.checks = [{} for _ in range(total)]
        c.success_count = successes
        c.latencies_ms = list(latencies)
        c.cpu_pct = list(cpu)
        return c

    def test_profiles_choose_predictably(self) -> None:
        tuner = self.make_tuner()
        full = self.candidate("stable", 4, 4, [1500, 1600, 1400, 1550], [5.0])
        fast = self.candidate("fast", 3, 4, [400, 420, 380, 390], [4.0])
        cheap = self.candidate("cheap", 2, 4, [2000, 2100, 1900, 2050], [0.5])
        tuner.result.candidates = [full, fast, cheap]
        profiles = tuner._build_profiles({"success": True})
        self.assertEqual(profiles["stability"]["chosen"]["id"], "stable")
        self.assertEqual(profiles["speed"]["chosen"]["id"], "fast")
        self.assertEqual(profiles["battery"]["chosen"]["id"], "cheap")
        self.assertIn("интегральный", profiles["balanced"]["reason"])
        self.assertEqual(profiles["comparison"]["candidates_tested"], 3)

    def test_profile_requires_full_success_for_stability(self) -> None:
        tuner = self.make_tuner()
        tuner.result.candidates = [self.candidate("partial", 1, 4, [1000], [1.0])]
        profiles = tuner._build_profiles({})
        self.assertIsNone(profiles["stability"]["chosen"])
        self.assertEqual(profiles["speed"]["chosen"]["id"], "partial")

    def test_no_candidates_note(self) -> None:
        tuner = self.make_tuner()
        profiles = tuner._build_profiles({})
        self.assertIn("не построены", profiles["note"])
