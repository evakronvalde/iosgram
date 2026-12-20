"""Предохранитель: запрещённые действия должны блокироваться всегда."""

from __future__ import annotations

import unittest

from iosgram_diag.errors import SafeStop
from iosgram_diag.safety import POLICY_RU, RULES, CommandGuard


class GuardTest(unittest.TestCase):
    def setUp(self) -> None:
        self.guard = CommandGuard()

    def assertBlocked(self, cmd: str, rule: str | None = None) -> None:
        with self.assertRaises(SafeStop, msg=cmd) as ctx:
            self.guard.check(cmd)
        if rule:
            self.assertIn(rule, str(ctx.exception))

    def test_private_dns_is_always_blocked(self) -> None:
        for cmd in ("settings put global private_dns_mode hostname",
                    "settings delete global private_dns_specifier",
                    "cmd netd resolver setnetdns 100 dns.example.com",
                    "iptables -t nat -A OUTPUT -p udp --dport 53 -j REDIRECT"):
            self.assertBlocked(cmd)

    def test_private_dns_blocked_even_with_settings_consent(self) -> None:
        guard = CommandGuard(consents={"settings_write"},
                             allow_settings_keys=("private_dns_mode",))
        with self.assertRaises(SafeStop):
            guard.check("settings put global private_dns_mode off")

    def test_vpn_root_and_wipes_blocked(self) -> None:
        for cmd in ("svc vpn start", "am start -n x/y$VpnService",
                    "adb root", "adb remount", "adb sideload update.zip",
                    "fastboot oem unlock", "pm clear org.telegram.messenger",
                    "pm uninstall org.telegram.messenger",
                    "mount -o rw,remount /system", "reboot"):
            self.assertBlocked(cmd)

    def test_wifi_cycle_needs_consent(self) -> None:
        with self.assertRaises(SafeStop):
            self.guard.check("svc wifi disable")
        allowed = CommandGuard(consents={"wifi_cycle"})
        allowed.check("svc wifi disable")  # не должно бросить
        self.assertEqual("wifi_off", self.guard.is_blocked("svc wifi disable"))

    def test_normal_commands_pass(self) -> None:
        for cmd in ("getprop ro.product.model",
                    "dumpsys meminfo org.telegram.messenger",
                    "cat /proc/net/tcp",
                    "settings get global private_dns_mode",
                    "uiautomator dump /sdcard/window_dump.xml",
                    "logcat -d -v threadtime"):
            self.guard.check(cmd)
            self.assertIsNone(self.guard.is_blocked(cmd))

    def test_settings_write_requires_whitelist(self) -> None:
        with self.assertRaises(SafeStop):
            CommandGuard().check("settings put secure some_key 1")
        guard = CommandGuard(allow_settings_keys=("some_key",))
        guard.check("settings put secure some_key 1")
        with self.assertRaises(SafeStop):
            guard.check("settings put secure other_key 1")

    def test_blocked_log_has_reason(self) -> None:
        with self.assertRaises(SafeStop):
            self.guard.check("pm clear org.telegram.messenger", context="тест")
        self.assertEqual(len(self.guard.blocked), 1)
        self.assertEqual(self.guard.blocked[0]["rule"], "app_wipe")
        self.assertEqual(self.guard.blocked[0]["context"], "тест")
        self.assertTrue(self.guard.blocked[0]["reason"])

    def test_policy_text_mentions_all_forbidden(self) -> None:
        for key in ("private_dns", "vpn", "root", "app_data", "app_source", "github", "secrets"):
            self.assertIn(key, POLICY_RU)
        self.assertGreaterEqual(len(RULES), 10)


if __name__ == "__main__":
    unittest.main()
