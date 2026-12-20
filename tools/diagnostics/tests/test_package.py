"""Пакет приложения может отличаться от эталонного: форк, другая сборка, другой профиль."""

from __future__ import annotations

import unittest
from unittest import mock

from iosgram_diag import version as V
from iosgram_diag.cli import _resolve_package
from iosgram_diag.device import DeviceProbe
from iosgram_diag.log import Logger


class FakeSettings:
    def __init__(self, package: str) -> None:
        self.package = package

    def get(self, dotted: str, default=None):
        return self.package if dotted == "app.package" else default


class FakeProbe:
    def __init__(self, installed=(), related=(), third=()) -> None:
        self.installed = set(installed)
        self.related = list(related)
        self.third = list(third)

    def package_installed(self, name: str) -> bool:
        return name in self.installed

    def find_related(self):
        return list(self.related)

    def third_party_packages(self, limit: int = 40):
        return list(self.third)[:limit]


class ResolvePackageTest(unittest.TestCase):
    def test_configured_package_is_used(self):
        probe = FakeProbe(installed={"org.telegram.messenger"})
        self.assertEqual(_resolve_package(probe, FakeSettings("org.telegram.messenger")),
                         "org.telegram.messenger")

    def test_single_similar_package_after_confirmation(self):
        probe = FakeProbe(installed={"org.telegram.messenger.web"},
                          related=[{"user_id": 0, "user_name": "Owner",
                                    "package": "org.telegram.messenger.web"}])
        with mock.patch("builtins.input", return_value=""):
            got = _resolve_package(probe, FakeSettings("org.telegram.messenger"))
        self.assertEqual(got, "org.telegram.messenger.web")

    def test_several_similar_packages_choose_by_number(self):
        probe = FakeProbe(installed={"a.telegram.x", "b.telegram.y"},
                          related=[{"user_id": 0, "user_name": "Owner", "package": "a.telegram.x"},
                                   {"user_id": 150, "user_name": "Secure Folder",
                                    "package": "b.telegram.y"}])
        with mock.patch("builtins.input", side_effect=["2"]):
            got = _resolve_package(probe, FakeSettings("org.telegram.messenger"))
        self.assertEqual(got, "b.telegram.y")

    def test_manual_name_that_exists(self):
        probe = FakeProbe(installed={"com.example.iosgram"}, third=["com.example.iosgram"])
        with mock.patch("builtins.input", side_effect=["com.example.iosgram"]):
            got = _resolve_package(probe, FakeSettings("org.telegram.messenger"))
        self.assertEqual(got, "com.example.iosgram")

    def test_nothing_found_returns_none(self):
        probe = FakeProbe(third=["com.example.other"])
        with mock.patch("builtins.input", return_value=""):
            got = _resolve_package(probe, FakeSettings("org.telegram.messenger"))
        self.assertIsNone(got)


class FakeAdb:
    serial = "test"

    def __init__(self, responses: dict[str, str]) -> None:
        self.responses = responses

    def shell(self, cmd: str, check: bool = False, timeout: float = 30) -> str:
        return self.responses.get(cmd, "")


class ProbePackageTest(unittest.TestCase):
    def test_package_installed_uses_pm_path(self):
        adb = FakeAdb({"pm path org.telegram.messenger": "package:/data/app/base.apk"})
        self.assertTrue(DeviceProbe(adb, Logger(echo=False)).package_installed(
            "org.telegram.messenger"))
        self.assertFalse(DeviceProbe(adb, Logger(echo=False)).package_installed("x.y"))

    def test_find_related_across_users(self):
        adb = FakeAdb({
            "pm list users": "Users:\n\tUserInfo{0:Owner:10} running\n"
                             "\tUserInfo{150:Secure Folder:100c0130}\n",
            "pm list packages --user 0": "package:com.android.settings\n",
            "pm list packages --user 150": "package:org.telegram.messenger\n",
        })
        found = DeviceProbe(adb, Logger(echo=False)).find_related()
        self.assertEqual(found, [{"user_id": 150, "user_name": "Secure Folder",
                                  "package": "org.telegram.messenger"}])


class ActivePackageTest(unittest.TestCase):
    def tearDown(self) -> None:
        V.set_package(None)

    def test_set_and_get(self):
        V.set_package("org.example.fork")
        self.assertEqual(V.get_package(), "org.example.fork")

    def test_empty_falls_back_to_reference(self):
        V.set_package("  ")
        self.assertEqual(V.get_package(), V.APP_PACKAGE)
