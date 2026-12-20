"""Проверки конфигов и перечня шагов.

Эти тесты ловят самую дорогую ошибку: опечатку в имени шага, из-за которой профиль
молча теряет проверку (или падает в середине прогона).
"""

from __future__ import annotations

import json
import os
import tempfile
import unittest
from pathlib import Path

from iosgram_diag import version as V
from iosgram_diag.config import (CONFIG_DIR, PROFILES, STEP_TITLES, load_settings,
                                 load_json_config, profile_steps)
from iosgram_diag.errors import EnvProblem


class SettingsTest(unittest.TestCase):
    def test_load_default_settings(self) -> None:
        s = load_settings()
        self.assertEqual(s.get("run.profile"), "полный")
        self.assertTrue(s.workdir.name)
        self.assertIn("safety", s.data)

    def test_dotted_set_and_get(self) -> None:
        s = load_settings()
        s.set("run.profile", "минимум")
        self.assertEqual(s.get("run.profile"), "минимум")
        self.assertIsNone(s.get("нет.такого.ключа"))

    def test_unknown_profile(self) -> None:
        with self.assertRaises(EnvProblem):
            profile_steps("нет такого профиля")

    def test_env_override_wins(self) -> None:
        base = load_settings()
        over = load_settings({"run": {"profile": "сеть"}})
        self.assertNotEqual(base.get("run.profile") if base.get("run.profile") != "сеть" else "x",
                            over.get("run.profile"))


class ProfilesTest(unittest.TestCase):
    def test_every_step_has_title(self) -> None:
        for name, prof in PROFILES.items():
            self.assertTrue(prof.get("title"), name)
            self.assertTrue(prof.get("description"), name)
            for step in prof["steps"]:
                self.assertIn(step, STEP_TITLES, f"профиль {name}: шаг {step} без названия")

    def test_required_final_steps_present(self) -> None:
        """Private DNS и восстановление должны быть в каждом полном профиле."""
        for name in ("полный", "сеть", "батарея", "производительность", "стабильность"):
            steps = PROFILES[name]["steps"]
            self.assertIn("privatedns_after", steps, name)
            self.assertIn("restore", steps, name)
            self.assertIn("report", steps, name)

    def test_profiles_have_no_duplicates(self) -> None:
        for name, prof in PROFILES.items():
            self.assertEqual(len(prof["steps"]), len(set(prof["steps"])), name)


class ConfigFilesTest(unittest.TestCase):
    def test_diag_json_valid(self) -> None:
        data = load_json_config("diag.json")
        self.assertIn("paths", data)
        for key in ("adb", "network", "performance", "battery", "perfetto", "stress",
                    "safety", "github", "privacy"):
            self.assertIn(key, data, key)
        self.assertFalse(data["github"]["enabled"], "публикация по умолчанию выключена")
        self.assertTrue(data["safety"]["never_touch_private_dns"])
        self.assertTrue(data["safety"]["never_enable_vpn"])

    def test_selectors_have_required_elements(self) -> None:
        data = load_json_config("selectors.json")
        need = {"ws_toggle", "ws_route", "byedpi_status", "byedpi_mode",
                "byedpi_test_strategy", "byedpi_autopick", "ws_worker_byedpi"}
        missing = need - set(data.get("elements", {}))
        self.assertFalse(missing, f"нет элементов: {missing}")
        for key, node in data["elements"].items():
            self.assertTrue(node.get("texts"), key)
        for key in ("launcher", "settings", "features", "ws_proxy", "byedpi"):
            self.assertIn(key, data.get("screens", {}), key)
            self.assertTrue(data["screens"][key].get("any"), key)

    def test_byedpi_presets_valid(self) -> None:
        data = load_json_config("byedpi_presets.json")
        presets = data.get("presets", [])
        self.assertGreaterEqual(len(presets), 16)
        ids = [p["id"] for p in presets]
        self.assertEqual(len(ids), len(set(ids)), "повторяющиеся id пресетов")
        for p in presets:
            self.assertTrue(p["args"].strip(), p["id"])
            self.assertNotIn("'", p["args"], f"{p['id']}: одинарные кавычки ломают argv")
        engine = data["engine"]
        self.assertTrue(engine["commit"])
        self.assertIn("ciadpi", engine["name"])

    def test_autotune_config_is_bounded(self) -> None:
        data = load_json_config("byedpi_presets.json")["autotune"]
        self.assertLessEqual(data["max_candidates"], 60)
        self.assertEqual(len(data["single_flags"]), 8)
        self.assertGreaterEqual(len(data["combinations"]), 5)
        for axis, flags in data["single_flags"].items():
            self.assertTrue(flags, axis)
        for combo in data["combinations"]:
            self.assertTrue(combo.get("id"), combo)
            self.assertTrue(combo.get("args"), combo["id"])

    def test_version_constants_consistent(self) -> None:
        self.assertEqual(V.APP_PACKAGE, "org.telegram.messenger")
        self.assertIn(V.WSPROXY_SO, V.NATIVE_LIBS or [V.WSPROXY_SO])
        self.assertTrue(V.RELEASE_APK_SHA256)
        self.assertEqual(len(V.BYEDPI_PRESETS), len(load_json_config("byedpi_presets.json")["presets"]))


if __name__ == "__main__":
    unittest.main()

class FindAdbTest(unittest.TestCase):
    """ADB, распакованный рядом с комплексом, должен находиться без правки PATH."""

    def test_scan_finds_adb_in_sibling_folder(self):
        from iosgram_diag.config import _scan_for_adb

        with tempfile.TemporaryDirectory() as tmp:
            base = Path(tmp)
            tools = base / "platform-tools"
            tools.mkdir()
            adb = tools / ("adb.exe" if os.name == "nt" else "adb")
            adb.write_text("", encoding="utf-8")
            found = _scan_for_adb(base, max_depth=3)
            self.assertIn(adb, found)

    def test_scan_skips_system_folders_and_depth(self):
        from iosgram_diag.config import _scan_for_adb

        with tempfile.TemporaryDirectory() as tmp:
            base = Path(tmp)
            deep = base / "Windows" / "platform-tools"
            deep.mkdir(parents=True)
            (deep / "adb.exe").write_text("", encoding="utf-8")
            self.assertEqual(_scan_for_adb(base, max_depth=3), [])

    def test_scan_respects_depth_limit(self):
        from iosgram_diag.config import _scan_for_adb

        with tempfile.TemporaryDirectory() as tmp:
            base = Path(tmp)
            far = base / "a" / "b" / "platform-tools"
            far.mkdir(parents=True)
            (far / "adb.exe").write_text("", encoding="utf-8")
            self.assertEqual(_scan_for_adb(base, max_depth=1), [])
            self.assertTrue(_scan_for_adb(base, max_depth=4))

    def test_hints_are_existing_directories(self):
        from iosgram_diag.config import _adb_scan_hints

        hints = _adb_scan_hints()
        self.assertTrue(hints)
        for root, depth in hints:
            self.assertTrue(root.is_dir())
            self.assertGreaterEqual(depth, 1)