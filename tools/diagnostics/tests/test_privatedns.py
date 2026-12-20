"""Private DNS: снимок, отпечаток, обнаружение изменений и запрет на запись."""

from __future__ import annotations

import unittest

from iosgram_diag.errors import SafeStop
from iosgram_diag.log import Logger
from iosgram_diag.privatedns import (DnsSnapshot, PrivateDns, describe_mode, diff_snapshots,
                                     fingerprint, parse_props, parse_settings_values)


class FakeSettingsAdb:
    def __init__(self, values: dict[str, str]) -> None:
        self.values = values
        self.commands: list[str] = []

    def shell(self, cmd: str, check: bool = True, timeout: float | None = None,
              context: str = "") -> str:
        self.commands.append(cmd)
        for key, value in self.values.items():
            if f"settings get global {key}" in cmd:
                return value
        if cmd.startswith("getprop"):
            return "[ro.product.model]: [SM-A556E]\n[ro.build.version.release]: [15]\n"
        return ""


class ParseTest(unittest.TestCase):
    def test_settings_block_and_bare(self) -> None:
        block = "private_dns_mode=hostname\nprivate_dns_specifier=dns.example.com"
        self.assertEqual(parse_settings_values(block, ("private_dns_mode",
                                                       "private_dns_specifier")),
                         {"private_dns_mode": "hostname",
                          "private_dns_specifier": "dns.example.com"})
        self.assertEqual(parse_settings_values("opportunistic", ("private_dns_mode",)),
                         {"private_dns_mode": "opportunistic"})
        self.assertEqual(parse_settings_values("null", ("private_dns_mode",)),
                         {"private_dns_mode": "null"})

    def test_parse_props(self) -> None:
        props = parse_props("[ro.product.model]: [SM-A556E]\n[ro.build.version.release]: [15]")
        self.assertEqual(props["ro.product.model"], "SM-A556E")
        self.assertEqual(props["ro.build.version.release"], "15")

    def test_fingerprint_stable(self) -> None:
        a = DnsSnapshot(settings={"private_dns_mode": "hostname",
                                  "private_dns_specifier": "dns.example.com"})
        b = DnsSnapshot(settings={"private_dns_mode": "hostname",
                                  "private_dns_specifier": "dns.example.com",
                                  "other": "x"})
        self.assertEqual(fingerprint(a), fingerprint(b))
        c = DnsSnapshot(settings={"private_dns_mode": "off"})
        self.assertNotEqual(fingerprint(a), fingerprint(c))

    def test_diff(self) -> None:
        before = DnsSnapshot(settings={"private_dns_mode": "hostname",
                                       "private_dns_specifier": "dns.example.com"})
        after = DnsSnapshot(settings={"private_dns_mode": "off",
                                      "private_dns_specifier": ""})
        diffs = diff_snapshots(before, after)
        self.assertEqual({d["key"] for d in diffs},
                         {"private_dns_mode", "private_dns_specifier"})
        self.assertEqual(diff_snapshots(before, before), [])

    def test_describe_mode(self) -> None:
        self.assertIn("hostname", describe_mode("hostname", "dns.example.com"))
        self.assertIn("dns.example.com", describe_mode("hostname", "dns.example.com"))
        self.assertTrue(describe_mode("off", ""))
        self.assertTrue(describe_mode("opportunistic", ""))


class SnapshotTest(unittest.TestCase):
    def test_snapshot_reads_values(self) -> None:
        adb = FakeSettingsAdb({"private_dns_mode": "hostname",
                               "private_dns_specifier": "dns.example.com",
                               "private_dns_default_mode": "opportunistic"})
        pdns = PrivateDns(adb, Logger(echo=False))
        snap = pdns.snapshot(with_network_probe=False)
        self.assertEqual(snap.settings.get("private_dns_mode"), "hostname")
        self.assertEqual(snap.settings.get("private_dns_specifier"), "dns.example.com")
        self.assertTrue(snap.fingerprint)
        self.assertTrue(any("settings get global private_dns_mode" in c for c in adb.commands))

    def test_verify_unchanged_detects_change(self) -> None:
        adb = FakeSettingsAdb({"private_dns_mode": "hostname",
                               "private_dns_specifier": "dns.example.com"})
        pdns = PrivateDns(adb, Logger(echo=False))
        before = pdns.snapshot(with_network_probe=False)
        adb.values["private_dns_mode"] = "off"
        with self.assertRaises(SafeStop) as ctx:
            pdns.verify_unchanged(before)
        self.assertIn("Private DNS изменился", str(ctx.exception))

    def test_verify_unchanged_ok(self) -> None:
        adb = FakeSettingsAdb({"private_dns_mode": "off", "private_dns_specifier": ""})
        pdns = PrivateDns(adb, Logger(echo=False))
        before = pdns.snapshot(with_network_probe=False)
        result = pdns.verify_unchanged(before)
        self.assertTrue(result.get("unchanged"))

    def test_policy_state(self) -> None:
        policy = PrivateDns(FakeSettingsAdb({}), Logger(echo=False)).policy_statement()
        self.assertIn("rule", policy)
        text = " ".join(str(v) for v in policy.values()).lower()
        self.assertIn("не измен", text)
        self.assertIn("settings put", " ".join(policy["forbidden_operations"]))

    def test_guard_blocks_writes(self) -> None:
        from iosgram_diag.safety import CommandGuard
        with self.assertRaises(SafeStop):
            CommandGuard().check("settings put global private_dns_mode off")


if __name__ == "__main__":
    unittest.main()
