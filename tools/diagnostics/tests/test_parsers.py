"""Чистые функции разбора: сокеты, стадии, метрики, батарея, сбои, фильтрация."""

from __future__ import annotations

import unittest

from iosgram_diag import battery, metrics, netprobe, perf, procs, redact, stability

PROC_TCP = """\
  sl  local_address rem_address   st tx_queue rx_queue tr tm->when retrnsmt   uid  timeout inode
   0: 0100007F:05A3 00000000:0000 0A 00000000:00000000 00:00000000 00000000  10234        0 123456 1
   1: 0100007F:0441 0100007F:05A3 01 00000000:00000000 00:00000000 00000000  10234        0 123457 1
   2: 0101A8C0:CDB4 2244D9A1:01BB 01 00000010:00000000 00:00000000 00000000  10234        0 123458 1
   3: 00000000000000000000000000000000:1F90 00000000000000000000000000000000:0000 0A 00000000:00000000 00:00000000 00000000  10234        0 123459 1
"""

NETSTATS = """\
  ident = [0, 1234]
  uid=10234 set=DEFAULT tag=0x0 rxBytes=1500 rxPackets=10 txBytes=2500 txPackets=12
  uid=10234 set=DEFAULT tag=0x0 rxBytes=500 rxPackets=2 txBytes=100 txPackets=1
  uid=1000 set=DEFAULT tag=0x0 rxBytes=9999 rxPackets=99 txBytes=9999 txPackets=99
"""


class ProcSocketsTest(unittest.TestCase):
    def setUp(self) -> None:
        self.sockets = procs.parse_proc_net_tcp(PROC_TCP)

    def test_parse_all_rows(self) -> None:
        self.assertEqual(len(self.sockets), 4)

    def test_listener_detected(self) -> None:
        ls = procs.listeners_for(self.sockets, 1443, uid=10234)
        self.assertEqual(len(ls), 1)
        self.assertEqual(ls[0].local_ip, "127.0.0.1")
        self.assertEqual(ls[0].state, "LISTEN")

    def test_connection_to_byedpi(self) -> None:
        conns = procs.connections_to(self.sockets, 1443, uid=10234)
        self.assertEqual(len(conns), 1)
        self.assertEqual(conns[0].remote_port, 1443)

    def test_external_connection(self) -> None:
        ext = procs.external_connections(self.sockets, uid=10234)
        self.assertTrue(any(s.remote_port == 443 for s in ext))
        self.assertTrue(all(s.uid == 10234 for s in ext))

    def test_uid_filter(self) -> None:
        self.assertEqual(procs.listeners_for(self.sockets, 1443, uid=1), [])

    def test_port_summary_keys(self) -> None:
        summary = procs.port_summary(self.sockets, uid=10234)
        self.assertEqual(summary["total"], 4)
        self.assertIn(1443, summary["loopback_listen_ports"])
        self.assertEqual(summary["states"].get("LISTEN"), 2)
        self.assertIn(443, summary["remote_ports"])

    def test_hex_ip(self) -> None:
        self.assertEqual(procs.hex_ip_to_str("0100007F"), "127.0.0.1")


class NetProbeParseTest(unittest.TestCase):
    def test_netstats_sums_only_uid(self) -> None:
        data = netprobe.parse_netstats(NETSTATS, 10234)
        self.assertEqual(data["rx_bytes"], 2000)
        self.assertEqual(data["tx_bytes"], 2600)
        self.assertEqual(data["rx_packets"], 12)
        self.assertEqual(data["tx_packets"], 13)

    def test_netstats_absent_uid(self) -> None:
        self.assertEqual(netprobe.parse_netstats(NETSTATS, 4242), {})

    def test_ping_ok(self) -> None:
        out = netprobe.parse_ping_output(
            "PING www.google.com (142.250.74.36) 56(84) bytes of data.\n"
            "64 bytes from 142.250.74.36: icmp_seq=1 ttl=115 time=24.3 ms\n")
        self.assertTrue(out["resolved"])
        self.assertTrue(out["replied"])
        self.assertEqual(out["time_ms"], 24.3)

    def test_ping_dns_error(self) -> None:
        out = netprobe.parse_ping_output("ping: unknown host example.com")
        self.assertTrue(out.get("dns_error"))
        self.assertFalse(out["resolved"])

    def test_ping_packet_loss(self) -> None:
        out = netprobe.parse_ping_output(
            "PING 1.1.1.1 (1.1.1.1) 56(84) bytes of data.\n"
            "--- 1.1.1.1 ping statistics ---\n1 packets transmitted, 0 received, 100% packet loss")
        self.assertTrue(out.get("packet_loss"))
        self.assertFalse(out["replied"])

    def test_telegram_dc_ranges(self) -> None:
        self.assertTrue(netprobe.is_telegram_dc("149.154.167.51"))
        self.assertTrue(netprobe.is_telegram_dc("91.108.56.130"))
        self.assertFalse(netprobe.is_telegram_dc("8.8.8.8"))

    def test_stage_summary_and_diagnosis(self) -> None:
        S = netprobe.StageResult
        def st(stage, ok, latency=None, code=""):
            return S(stage=stage, target="test", ok=ok, method="unit",
                     latency_ms=latency, code=code)
        results = [
            st("dns", True, 20), st("dns", True, 30), st("tcp", True, 40),
            st("tls", False, code="handshake_reset"),
            st("tls", False, code="handshake_reset"),
        ]
        summary = netprobe.summarize_stages(results)
        self.assertEqual(summary["dns"]["checked"], 2)
        self.assertEqual(summary["dns"]["median_latency_ms"], 30)
        self.assertEqual(summary["tls"]["failed"], 2)
        self.assertEqual(netprobe.diagnose_failure_stage(results), "tls")

    def test_diagnosis_ok(self) -> None:
        S = netprobe.StageResult
        results = [S(stage=s, target="test", ok=True, method="unit")
                   for s in ("dns", "tcp", "tls", "mtproto")]
        self.assertEqual(netprobe.diagnose_failure_stage(results), "ok")


class MetricsTest(unittest.TestCase):
    def test_summarize(self) -> None:
        s = metrics.summarize([1, 2, 3, 4, 100])
        self.assertEqual(s["n"], 5)
        self.assertEqual(s["min"], 1)
        self.assertEqual(s["max"], 100)
        self.assertEqual(s["median"], 3)
        self.assertEqual(s["p95"], 100)

    def test_summarize_empty(self) -> None:
        self.assertEqual(metrics.summarize([]), {})

    def test_trend_growth(self) -> None:
        t = metrics.trend(list(range(0, 100, 5)))
        self.assertIn("verdict", t)
        self.assertGreater(t["delta_pct"], 0)

    def test_trend_flat(self) -> None:
        t = metrics.trend([50] * 20)
        self.assertLessEqual(abs(t["delta_pct"]), 1)

    def test_trend_needs_data(self) -> None:
        self.assertEqual(metrics.trend([1, 2]).get("trend"), "недостаточно данных")


class MemoryParseTest(unittest.TestCase):
    MEMINFO = """\
** MEMINFO in pid 1234 [org.telegram.messenger] **
                   Pss  Private  Private  SwapPss
                 Total    Dirty    Clean    Dirty
  Native Heap    41234    41000        0        0
  Dalvik Heap    12345    12000        0        0
        Code     23456    23000        0        0
       Stack       1234     1200        0        0
     Graphics     3456     3400        0        0
 Private Other     7890     7000        0        0
       System     4567        0     4000        0
        TOTAL    90182    88000     4000        0
"""

    def test_parse_meminfo(self) -> None:
        data = perf.parse_meminfo_app(self.MEMINFO)
        self.assertEqual(data.get("java_heap"), 12345)
        self.assertEqual(data.get("native_heap"), 41234)
        self.assertEqual(data.get("total_pss_row"), 90182)


class BatteryParseTest(unittest.TestCase):
    THERMAL = """\
Thermal Status: 0
Temperature{mValue=31.5, mType=0, mName=CPU, mStatus=0}
Temperature{mValue=29.0, mType=0, mName=BATTERY, mStatus=0}
"""

    def test_thermals(self) -> None:
        data = battery.parse_thermalservice(self.THERMAL)
        self.assertEqual(data["status"], 0)
        self.assertEqual(data["max_celsius"], 31.5)
        self.assertEqual(len(data["temperatures"]), 2)

    def test_deviceidle(self) -> None:
        text = "mState=ACTIVE\nmLightState=INACTIVE\n  org.telegram.messenger\n"
        data = battery.parse_deviceidle(text)
        self.assertEqual(data["state"], "ACTIVE")
        self.assertTrue(data["whitelisted"])

    def test_estimated_power(self) -> None:
        text = ("Estimated power use (mAh):\n"
                "  Capacity: 5000, Computed drain: 120, actual drain: 100\n"
                "  Uid u0a123: 45.6 ( cpu=30.0 )\n")
        data = battery.parse_estimated_power(text)
        self.assertIn("total_mah", data)


class StabilityParseTest(unittest.TestCase):
    EXIT = """\
ApplicationExitInfo #0:
  timestamp=2026-12-20 10:00:00
  reason=6
  subreason=0
  importance=100
  pss=120000
  description=crash
    at org.telegram.ui.LaunchActivity.onCreate(LaunchActivity.java:123)
ApplicationExitInfo #1:
  timestamp=2026-12-20 10:05:00
  reason=4
  subreason=1
  importance=100
  pss=110000
"""

    def test_parse_exit_info(self) -> None:
        entries = stability.parse_exit_info(self.EXIT)
        self.assertEqual(len(entries), 2)
        self.assertEqual(entries[0]["reason_code"], 6)
        self.assertIn("LaunchActivity", entries[0]["trace"])
        self.assertEqual(entries[1]["reason_code"], 4)

    def test_classify_crash(self) -> None:
        kind, severity, _hint = stability.classify("FATAL EXCEPTION: main\njava.lang.NullPointerException")
        self.assertIn(kind, ("crash", "java"))
        self.assertTrue(severity)

    def test_classify_anr(self) -> None:
        kind, _sev, _hint = stability.classify("ANR in org.telegram.messenger")
        self.assertEqual(kind, "anr")


class RedactTest(unittest.TestCase):
    def test_masks_public_ip_and_keeps_hash(self) -> None:
        text = ("Подключение к 142.250.74.36; локально 127.0.0.1:1443; "
                "sha256 943aea3b099d7cfc21e0f3e421a31e76f3e27214ab781aad656e5382146fbc67")
        out, stats = redact.redact_text(text, redact_public_ips=True)
        self.assertNotIn("142.250.74.36", out)
        self.assertIn("127.0.0.1", out)          # локальные адреса остаются читаемыми
        self.assertIn("943aea3b099d7cfc", out)   # хеш APK не маскируется
        self.assertGreater(stats.counts.get("ipv4_public_masked", 0), 0)
        self.assertGreater(stats.counts.get("ipv4_loopback_kept", 0), 0)

    def test_masks_tokens_and_links(self) -> None:
        text = ("Authorization: Bearer abcdefghijklmnopqrstuvwxyz012345 "
                "ghp_0123456789abcdefghijklmnopqrstuvwx "
                "tg://proxy?server=1.2.3.4&port=443&secret=deadbeef "
                "user@example.com +79001234567")
        out, _ = redact.redact_text(text, redact_public_ips=True)
        for secret in ("abcdefghijklmnopqrstuvwxyz012345", "ghp_0123456789",
                       "deadbeef", "user@example.com", "+79001234567"):
            self.assertNotIn(secret, out)

    def test_masks_ssid_and_mac(self) -> None:
        text = 'SSID: "HomeWiFi", BSSID=aa:bb:cc:dd:ee:ff, MAC 11:22:33:44:55:66'
        out, stats = redact.redact_text(text)
        self.assertNotIn("HomeWiFi", out)
        self.assertNotIn("aa:bb:cc:dd:ee:ff", out)
        self.assertNotIn("11:22:33:44:55:66", out)
        self.assertTrue(stats.counts)


if __name__ == "__main__":
    unittest.main()


class AppReportParseTest(unittest.TestCase):
    def test_parse_kv_and_classify(self) -> None:
        from iosgram_diag.probes_app import AppReport, classify_value, extract_stages, parse_kv_lines

        self.assertIs(classify_value("ok ✓"), True)
        self.assertIs(classify_value("FAIL ✗"), False)
        self.assertIsNone(classify_value("просто текст"))
        pairs = parse_kv_lines(["DNS: ok 24 мс", "TLS: fail", "не пара", ""])
        self.assertEqual(len(pairs), 2)
        self.assertEqual(pairs[0]["key"], "DNS")
        self.assertTrue(pairs[0]["ok"])
        self.assertFalse(pairs[1]["ok"])

    def test_extract_stages(self) -> None:
        from iosgram_diag.probes_app import AppReport, parse_kv_lines, extract_stages

        texts = ["DNS: ok 20 мс", "TCP: ok 40 мс", "TLS: fail handshake",
                 "WS: fail", "MTProto: fail"]
        report = AppReport(name="ws_check", texts=texts, pairs=parse_kv_lines(texts))
        stages = extract_stages(report, default_target="web.telegram.org")
        names = [s.stage for s in stages]
        self.assertEqual(names[:3], ["dns", "tcp", "tls"])
        self.assertTrue(stages[0].ok)
        self.assertFalse(stages[2].ok)
        self.assertEqual(stages[0].method, "app:ws_check")
        self.assertEqual(stages[0].latency_ms, 20.0)

    def test_stage_from_key(self) -> None:
        from iosgram_diag.probes_app import stage_from_key
        self.assertEqual(stage_from_key("DNS"), "dns")
        self.assertEqual(stage_from_key("WebSocket"), "ws")
        self.assertIsNone(stage_from_key("Комментарий"))

class ProfilesAndPackagesTest(unittest.TestCase):
    """Приложение могло оказаться в другом профиле: разбор профилей и поиск пакетов."""

    def test_parse_users(self):
        from iosgram_diag.device import parse_users

        text = ("Users:\n"
                "\tUserInfo{0:Owner:10} running\n"
                "\tUserInfo{10:Рабочий профиль:30}\n"
                "\tUserInfo{150:Secure Folder:100c0130}\n")
        users = parse_users(text)
        self.assertEqual([u["id"] for u in users], [0, 10, 150])
        self.assertEqual(users[2]["name"], "Secure Folder")

    def test_parse_users_empty(self):
        from iosgram_diag.device import parse_users

        self.assertEqual(parse_users("Error: no users"), [])

    def test_parse_packages(self):
        from iosgram_diag.device import parse_packages

        text = "package:org.telegram.messenger\npackage:com.android.settings\n\n"
        self.assertEqual(parse_packages(text),
                         ["org.telegram.messenger", "com.android.settings"])

    def test_related_packages(self):
        from iosgram_diag.device import related_packages

        names = ["org.telegram.messenger", "com.android.settings", "org.telegram.messenger.web"]
        found = related_packages(names)
        self.assertIn("org.telegram.messenger", found)
        self.assertIn("org.telegram.messenger.web", found)
        self.assertNotIn("com.android.settings", found)
        self.assertEqual(related_packages(["com.android.settings"]), [])

class CapabilitiesTest(unittest.TestCase):
    """«usage:» — признак того, что инструмент есть; отсутствие — только «not found»."""

    def test_usage_means_available(self):
        from iosgram_diag.device import parse_capabilities

        caps = parse_capabilities({"screencap": "usage: screencap [-hp] [FILENAME]",
                                   "monkey": "usage: monkey [-p PORT] ...",
                                   "ss": "Usage: ss [ OPTIONS ]"})
        self.assertTrue(caps["screencap"])
        self.assertTrue(caps["monkey"])
        self.assertTrue(caps["ss"])

    def test_missing_tool_is_detected(self):
        from iosgram_diag.device import parse_capabilities

        caps = parse_capabilities({"perfetto": "/system/bin/sh: perfetto: not found",
                                   "nc": "toybox: Unknown command nc"})
        self.assertFalse(caps["perfetto"])
        self.assertFalse(caps["nc"])

    def test_empty_output_is_unavailable(self):
        from iosgram_diag.device import parse_capabilities

        self.assertFalse(parse_capabilities({"ip": "   "})["ip"])
