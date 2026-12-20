"""Вердикты матрицы «WS-прокси × ByeDPI»: одновременный запуск ≠ совместная работа."""

from __future__ import annotations

import unittest

from iosgram_diag.combos import InteractionMatrix, ScenarioResult
from iosgram_diag.log import Logger
from iosgram_diag.procs import TcpSocket, chain_evidence, parse_proc_net_tcp

PROC_TCP = """\
  sl  local_address rem_address   st tx_queue rx_queue tr tm->when retrnsmt   uid  timeout inode
   0: 0100007F:05A3 00000000:0000 0A 00000000:00000000 00:00000000 00000000  10234        0 1001 1
   1: 0100007F:0441 00000000:0000 0A 00000000:00000000 00:00000000 00000000  10234        0 1002 1
   2: 0100007F:CDB4 0100007F:0441 01 00000000:00000000 00:00000000 00000000  10234        0 1003 1
   3: 0101A8C0:CDB4 2244D9A1:01BB 01 00000010:00000000 00:00000000 00000000  10234        0 1004 1
"""


def matrix() -> InteractionMatrix:
    log = Logger(echo=False)
    return InteractionMatrix(adb=None, log=log, nav=None, wsproxy=None, byedpi=None,
                             procs=None, netprobe=None, uid=10234)


def result_with(ws_running=True, bye_running=True, chain=None, ports=None) -> ScenarioResult:
    res = ScenarioResult(id="E_both", title="Оба механизма")
    res.states.append({
        "wsproxy": {"running": ws_running, "port": 1443},
        "byedpi": {"running": bye_running, "port": 1089},
        "ports": ports or {"ws_mt_1443": ws_running, "byedpi_1089": bye_running},
        "chain": chain or {},
    })
    return res


class ChainEvidenceTest(unittest.TestCase):
    def setUp(self) -> None:
        self.sockets = parse_proc_net_tcp(PROC_TCP)

    def test_chain_detected(self) -> None:
        ev = chain_evidence(self.sockets, byedpi_port=1089, ws_port=1443, uid=10234)
        self.assertTrue(ev["ws_listening"])
        self.assertTrue(ev["byedpi_listening"])
        self.assertEqual(ev["connections_to_byedpi"], 1)
        self.assertGreaterEqual(ev["external_connections"], 1)
        self.assertTrue(ev["chain_possible"])

    def test_no_external_means_no_chain(self) -> None:
        local_only = [s for s in self.sockets if s.remote_ip in ("127.0.0.1", "0.0.0.0")]
        ev = chain_evidence(local_only, 1089, 1443, 10234)
        self.assertFalse(ev["chain_possible"])

    def test_wrong_uid(self) -> None:
        ev = chain_evidence(self.sockets, 1089, 1443, uid=1)
        self.assertFalse(ev["chain_possible"])
        self.assertEqual(ev["connections_to_byedpi"], 0)


class VerdictTest(unittest.TestCase):
    def test_single_ok(self) -> None:
        m = matrix()
        verdict, reason = m._judge_single(result_with(ws_running=True, bye_running=False),
                                          ws_expected=True, bye_expected=False)
        self.assertEqual(verdict, "работает")
        self.assertIn("согласованы", reason)

    def test_ui_says_on_but_no_socket(self) -> None:
        m = matrix()
        verdict, reason = m._judge_single(
            result_with(ws_running=True, bye_running=False,
                        ports={"ws_mt_1443": False, "ws_socks_1080": False}),
            ws_expected=True, bye_expected=False)
        self.assertEqual(verdict, "не работает")
        self.assertIn("слушателя", reason)

    def test_left_on_when_should_be_off(self) -> None:
        m = matrix()
        verdict, reason = m._judge_single(result_with(ws_running=True, bye_running=True),
                                          ws_expected=False, bye_expected=False)
        self.assertEqual(verdict, "не работает")
        self.assertIn("остался включённым", reason)

    def test_chain_confirmed(self) -> None:
        m = matrix()
        res = result_with(chain={
            "chain_possible": True, "connections_to_byedpi": 2, "external_connections": 5,
            "log_via_byedpi": ["via_byedpi=true"], "ws_listening": True,
            "byedpi_listening": True})
        verdict, reason = m._judge_chain(res)
        self.assertIn("цепочка подтверждена", verdict)
        self.assertIn("via_byedpi", reason)

    def test_both_on_but_separate(self) -> None:
        m = matrix()
        res = result_with(chain={"chain_possible": False, "ws_listening": True,
                                 "byedpi_listening": True, "connections_to_byedpi": 0,
                                 "external_connections": 3})
        verdict, reason = m._judge_chain(res)
        self.assertIn("раздельно", verdict)
        self.assertIn("не подтверждена", verdict)
        self.assertIn("Одновременный запуск", reason)

    def test_chain_one_mechanism_down(self) -> None:
        m = matrix()
        res = result_with(ws_running=False, chain={"chain_possible": True})
        verdict, _ = m._judge_chain(res)
        self.assertEqual(verdict, "частично")

    def test_summary_counts(self) -> None:
        m = matrix()
        ok = result_with(chain={"chain_possible": True, "ws_listening": True,
                                "byedpi_listening": True, "connections_to_byedpi": 1,
                                "external_connections": 2})
        ok.verdict, ok.verdict_reason = m._judge_chain(ok)
        bad = result_with()
        bad.verdict = "не работает"
        m.results = [ok, bad]
        summary = m.summary()
        self.assertEqual(summary["verdicts"]["не работает"], 1)
        self.assertIn("E_both", summary["chain_confirmed"])
        self.assertIn("не считается", summary["note"])


class ScenarioListTest(unittest.TestCase):
    def test_scenarios_unique_and_described(self) -> None:
        from iosgram_diag.combos import SCENARIOS
        ids = [s.id for s in SCENARIOS]
        self.assertEqual(len(ids), len(set(ids)))
        for s in SCENARIOS:
            self.assertTrue(s.title)
            self.assertTrue(s.description)
            if s.needs_consent:
                self.assertIn(s.needs_consent, ("wifi_cycle", "airplane", "reboot"))


if __name__ == "__main__":
    unittest.main()
