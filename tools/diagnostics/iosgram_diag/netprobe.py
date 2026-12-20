"""Сетевая диагностика по стадиям: DNS → TCP → TLS → WebSocket → MTProto.

Принцип честности (ТЗ, разделы 6 и 21): у каждой проверки указан МЕТОД.
  * `shell:*`   — выполнено на устройстве через adb shell (ping/nc) — реальный трафик телефона;
  * `app:*`     — выполнено внутри приложения (встроенная диагностика iOSGram) — реальный
                  код приложения, реальные TLS/WebSocket-рукопожатия;
  * `kernel:*`  — прочитано из ядра (/proc/net/tcp, netstats) — доказательство факта трафика;
  * `synthetic` — расчёт/сопоставление, не измерение (в отчёте помечается отдельно).

Без root у нас НЕТ универсального способа сделать «сырой» TLS ClientHello из shell
(на Android нет openssl/curl по умолчанию). Поэтому стадии TLS/WS/MTProto проверяются
через приложение: его собственная диагностика шлёт настоящие запросы и печатает стадии.
Это НЕ имитация: проверка идёт тем же кодом, что и рабочее соединение.
"""

from __future__ import annotations

import ipaddress
import re
import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any, Iterable

from .errors import AdbError
from .procs import TcpSocket, connections_to, external_connections, listeners_for

# Официальные диапазоны Telegram DC (используются для проверки «есть ли реальные
# соединения с дата-центрами Telegram»). Это публично известные подсети MTProto.
TELEGRAM_DC_NETS = [
    "91.108.4.0/22", "91.108.8.0/22", "91.108.12.0/22", "91.108.16.0/22",
    "91.108.56.0/22", "95.161.64.0/20", "149.154.160.0/20", "185.76.151.0/24",
    "91.105.192.0/23", "2001:b28:f23d::/48", "2001:67c:4e8::/48", "2001:b28:f23f::/48",
]
_DC_NETS = [ipaddress.ip_network(n) for n in TELEGRAM_DC_NETS]


def is_telegram_dc(ip: str) -> bool:
    try:
        addr = ipaddress.ip_address(ip)
    except ValueError:
        return False
    for net in _DC_NETS:
        try:
            if addr.version == net.version and addr in net:
                return True
        except TypeError:
            continue
    return False


@dataclass
class StageResult:
    """Один результат проверки стадии."""

    stage: str                 # dns | tcp | tls | ws | mtproto | route | kernel
    target: str
    ok: bool
    method: str                # shell:ping, app:worker-check, kernel:sockets ...
    latency_ms: float | None = None
    detail: str = ""
    code: str = ""             # короткий код причины сбоя
    extra: dict[str, Any] = field(default_factory=dict)
    at_utc: str = ""
    synthetic: bool = False

    def __post_init__(self) -> None:
        if not self.at_utc:
            self.at_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.%f")[:-3] + "Z"

    def as_dict(self) -> dict[str, Any]:
        d = {
            "stage": self.stage, "target": self.target, "ok": self.ok, "method": self.method,
            "latency_ms": self.latency_ms, "detail": self.detail, "code": self.code,
            "at_utc": self.at_utc, "synthetic": self.synthetic,
        }
        if self.extra:
            d["extra"] = self.extra
        return d

    def line_ru(self) -> str:
        mark = "✓" if self.ok else "✗"
        lat = f" {self.latency_ms:.0f} мс" if self.latency_ms is not None else ""
        det = f" — {self.detail}" if self.detail else ""
        return f"{mark} [{self.stage.upper()}] {self.target}{lat}{det} ({self.method})"


# --- разбор netstats -------------------------------------------------------

def parse_netstats(text: str, uid: int) -> dict[str, int]:
    """Суммирует rx/tx байты и пакеты по uid из `dumpsys netstats`."""
    rx = tx = rxp = txp = 0
    found = False
    for line in text.splitlines():
        if f"uid={uid}" not in line:
            continue
        found = True
        for key, target in (("rxBytes", "rx"), ("txBytes", "tx"),
                           ("rxPackets", "rxp"), ("txPackets", "txp")):
            m = re.search(rf"{key}=(\d+)", line)
            if not m:
                continue
            val = int(m.group(1))
            if target == "rx":
                rx += val
            elif target == "tx":
                tx += val
            elif target == "rxp":
                rxp += val
            else:
                txp += val
    if not found:
        return {}
    return {"rx_bytes": rx, "tx_bytes": tx, "rx_packets": rxp, "tx_packets": txp}


def parse_ping_output(text: str) -> dict[str, Any]:
    """Разбирает вывод `ping -c 1` (Linux/Android toybox)."""
    out: dict[str, Any] = {"resolved": False, "replied": False, "ip": "", "time_ms": None}
    m = re.search(r"PING\s+\S+\s+\(([^)]+)\)", text)
    if m:
        out["resolved"] = True
        out["ip"] = m.group(1)
    m = re.search(r"time[=<]([\d.]+)\s*ms", text)
    if m:
        out["time_ms"] = float(m.group(1))
        out["replied"] = True
    if "bytes from" in text:
        out["replied"] = True
    if "unknown host" in text.lower() or "bad address" in text.lower():
        out["dns_error"] = True
    if "100% packet loss" in text or "0 received" in text:
        out["packet_loss"] = True
    return out


class NetProbe:
    """Стадийные сетевые проверки."""

    def __init__(self, adb, log, caps: dict[str, bool], package: str = "org.telegram.messenger",
                 uid: int = 0) -> None:
        self.adb = adb
        self.log = log
        self.caps = caps
        self.package = package
        self.uid = uid
        self.results: list[StageResult] = []

    # --- запись результатов -------------------------------------------
    def _add(self, res: StageResult) -> StageResult:
        self.results.append(res)
        (self.log.info if res.ok else self.log.warn)(res.line_ru())
        return res

    def by_stage(self, stage: str) -> list[StageResult]:
        return [r for r in self.results if r.stage == stage]

    def as_list(self) -> list[dict[str, Any]]:
        return [r.as_dict() for r in self.results]

    # --- окружение сети ------------------------------------------------
    def network_state(self) -> dict[str, Any]:
        from .device import parse_network

        text = self.adb.shell("dumpsys connectivity", check=False, timeout=60)
        state = parse_network(text)
        routes = self.adb.shell("ip route show table all", check=False, timeout=30)
        state["default_routes"] = [ln.strip() for ln in routes.splitlines()
                                   if ln.strip().startswith("default")][:6]
        state["ipv6_default"] = any("default" in ln and ":" in ln for ln in routes.splitlines())
        dns_props = self.adb.shell("getprop | grep -i 'net.dns\\|dns'", check=False, timeout=20)
        state["dns_props"] = [ln.strip() for ln in dns_props.splitlines()][:12]
        return state

    # --- DNS -----------------------------------------------------------
    def dns_stage(self, hosts: Iterable[str]) -> list[StageResult]:
        out: list[StageResult] = []
        for host in hosts:
            start = time.monotonic()
            try:
                text = self.adb.shell(f"ping -c 1 -W 3 {host} 2>&1", check=False, timeout=20)
            except AdbError as e:
                out.append(self._add(StageResult("dns", host, False, "shell:ping",
                                                detail=str(e)[:200])))
                continue
            elapsed = (time.monotonic() - start) * 1000
            parsed = parse_ping_output(text)
            if parsed.get("dns_error") or (not parsed["resolved"]):
                out.append(self._add(StageResult(
                    "dns", host, False, "shell:ping", latency_ms=round(elapsed),
                    detail="имя не разрешилось (NXDOMAIN/сбой DNS)", code="dns_fail",
                    extra={"raw": text.strip()[:200]})))
            elif not parsed["replied"]:
                out.append(self._add(StageResult(
                    "dns", host, True, "shell:ping", latency_ms=round(elapsed),
                    detail=f"разрешилось в {parsed['ip']}, но ICMP не ответил "
                           f"(это нормально: ICMP часто фильтруют)", code="icmp_blocked",
                    extra={"ip": parsed["ip"]})))
            else:
                out.append(self._add(StageResult(
                    "dns", host, True, "shell:ping", latency_ms=parsed["time_ms"] or round(elapsed),
                    detail="IP получен, ICMP ok", extra={"ip": parsed["ip"]})))
        return out

    # --- TCP -----------------------------------------------------------
    def tcp_stage(self, targets: Iterable[tuple[str, int]]) -> list[StageResult]:
        out: list[StageResult] = []
        have_nc = self.caps.get("nc", False)
        for host, port in targets:
            if not have_nc:
                out.append(self._add(StageResult(
                    "tcp", f"{host}:{port}", False, "shell:nc", code="tool_missing",
                    detail="на устройстве нет toybox nc — TCP-проба из shell недоступна; "
                           "используем проверки приложения")))
                continue
            start = time.monotonic()
            res = self.adb.shell_result(
                f"toybox nc -w 4 {host} {port} </dev/null >/dev/null 2>&1; echo rc=$?", timeout=25)
            elapsed = (time.monotonic() - start) * 1000
            ok = "rc=0" in res.out
            out.append(self._add(StageResult(
                "tcp", f"{host}:{port}", ok, "shell:nc",
                latency_ms=round(elapsed), detail="" if ok else "соединение не установлено",
                code="" if ok else "tcp_fail")))
        return out

    # --- ядро: что реально открыто -------------------------------------
    def kernel_stage(self, ws_port: int, byedpi_port: int) -> list[StageResult]:
        from .procs import parse_proc_net_tcp

        text = self.adb.shell("cat /proc/net/tcp /proc/net/tcp6", check=False, timeout=30)
        sockets: list[TcpSocket] = parse_proc_net_tcp(text)
        out: list[StageResult] = []
        ws_l = listeners_for(sockets, ws_port, self.uid or None)
        bye_l = listeners_for(sockets, byedpi_port, self.uid or None)
        out.append(self._add(StageResult(
            "kernel", f"listener 127.0.0.1:{ws_port}", bool(ws_l), "kernel:proc_net_tcp",
            detail=f"сокетов: {len(ws_l)}", code="" if ws_l else "no_listener")))
        out.append(self._add(StageResult(
            "kernel", f"listener 127.0.0.1:{byedpi_port}", bool(bye_l), "kernel:proc_net_tcp",
            detail=f"сокетов: {len(bye_l)}", code="" if bye_l else "no_listener")))
        to_bye = connections_to(sockets, byedpi_port, self.uid or None)
        out.append(self._add(StageResult(
            "kernel", f"соединения к ByeDPI :{byedpi_port}", bool(to_bye), "kernel:proc_net_tcp",
            detail=f"{len(to_bye)} соединений", code="" if to_bye else "no_chain")))
        dc = [s for s in external_connections(sockets, self.uid or None)
              if is_telegram_dc(s.remote_ip)]
        out.append(self._add(StageResult(
            "kernel", "соединения с DC Telegram", bool(dc), "kernel:proc_net_tcp",
            detail=f"{len(dc)} соединений: " + ", ".join(
                sorted({f'{s.remote_ip}:{s.remote_port}' for s in dc}))[:300],
            code="" if dc else "no_dc")))
        return out

    # --- объём трафика по uid ------------------------------------------
    def netstats(self) -> dict[str, int]:
        if not self.uid:
            return {}
        for cmd in ("dumpsys netstats detail", "dumpsys netstats --poll", "dumpsys netstats"):
            try:
                text = self.adb.shell(cmd, check=False, timeout=60)
            except AdbError:
                continue
            parsed = parse_netstats(text, self.uid)
            if parsed:
                return parsed
        return {}

    def traffic_delta(self, before: dict[str, int], after: dict[str, int]) -> dict[str, int]:
        keys = ("rx_bytes", "tx_bytes", "rx_packets", "tx_packets")
        return {k: max(0, after.get(k, 0) - before.get(k, 0)) for k in keys}


# --- статистика по latencies для baseline/сравнения -----------------------

def summarize_stages(results: list[StageResult]) -> dict[str, Any]:
    """Сводка «какие стадии работают» — то, что попадает в отчёт и в сравнение."""
    summary: dict[str, Any] = {}
    for stage in ("dns", "tcp", "tls", "ws", "mtproto", "route", "kernel"):
        items = [r for r in results if r.stage == stage]
        if not items:
            continue
        ok = [r for r in items if r.ok]
        lats = [r.latency_ms for r in ok if r.latency_ms is not None]
        summary[stage] = {
            "checked": len(items),
            "ok": len(ok),
            "failed": len(items) - len(ok),
            "median_latency_ms": sorted(lats)[len(lats) // 2] if lats else None,
            "fail_codes": sorted({r.code for r in items if not r.ok and r.code}),
        }
    return summary


def diagnose_failure_stage(results: list[StageResult]) -> str:
    """Определяет ПЕРВУЮ сломанную стадию — «где именно рвётся» (ТЗ, раздел 6)."""
    order = ("dns", "tcp", "tls", "ws", "mtproto")
    for stage in order:
        items = [r for r in results if r.stage == stage]
        if items and not any(r.ok for r in items):
            return stage
    if not any(r.stage == "mtproto" for r in results):
        return "unknown (MTProto-стадия не проверялась)"
    return "ok"
