"""Процессы, порты и сокеты — доказательная база «трафик реально идёт этим путём».

Почему это важно (ТЗ, раздел 8): «сам факт, что два механизма запущены, ещё не означает,
что один и тот же трафик проходит через оба». Поэтому мы смотрим ядро:

  * `/proc/net/tcp` — таблица TCP-сокетов с полями local/remote/state/uid/inode.
    Формат: `sl local_address rem_address st tx_queue:rx_queue tr tm->when retrnsmt uid timeout inode`.
    Адреса — hex, little-endian: `0100007F:05A1` = 127.0.0.1:1441.
  * UID в таблице = владелец сокета. Приложение и его JNI-потоки имеют ОДИН uid,
    поэтому по uid мы точно знаем, что сокет принадлежит iOSGram.
  * Если в таблице есть сокет с `rem_address` = 127.0.0.1:<порт ByeDPI>, это значит,
    что кто-то (в нашем случае — Go-ядро WS-прокси внутри того же процесса) реально
    подключался к локальному SOCKS5 ByeDPI. Это и есть доказательство связки.

Плюс собираем /proc/<pid>/stat и /proc/<pid>/status для CPU/RSS по потокам.
"""

from __future__ import annotations

import re
from dataclasses import dataclass, field
from typing import Iterable

TCP_STATES = {
    "01": "ESTABLISHED",
    "02": "SYN_SENT",
    "03": "SYN_RECV",
    "04": "FIN_WAIT1",
    "05": "FIN_WAIT2",
    "06": "TIME_WAIT",
    "07": "CLOSE",
    "08": "CLOSE_WAIT",
    "09": "LAST_ACK",
    "0A": "LISTEN",
    "0B": "CLOSING",
}


def hex_ip_to_str(hex_ip: str) -> str:
    """`0100007F` → `127.0.0.1`; `00000000` → `0.0.0.0`; IPv6 (32 hex) — сокращённо."""
    h = hex_ip.strip()
    if len(h) == 8:
        b = bytes.fromhex(h)
        return ".".join(str(x) for x in reversed(b))
    if len(h) == 32:
        # IPv6 в /proc/net/tcp6 тоже little-endian по 32-битным словам
        words = [h[i:i + 8] for i in range(0, 32, 8)]
        raw = b"".join(bytes.fromhex(w)[::-1] for w in words)
        groups = [raw.hex()[i:i + 4] for i in range(0, 32, 4)]
        return ":".join(groups)
    return h


@dataclass
class TcpSocket:
    local_ip: str
    local_port: int
    remote_ip: str
    remote_port: int
    state: str
    uid: int
    inode: str
    retransmits: int = 0
    tx_queue: int = 0
    rx_queue: int = 0

    @property
    def is_loopback(self) -> bool:
        return self.local_ip.startswith("127.") or self.remote_ip.startswith("127.")

    @property
    def key(self) -> tuple[str, int, str, int]:
        return (self.local_ip, self.local_port, self.remote_ip, self.remote_port)

    def as_dict(self) -> dict[str, object]:
        return {
            "local": f"{self.local_ip}:{self.local_port}",
            "remote": f"{self.remote_ip}:{self.remote_port}",
            "state": self.state,
            "uid": self.uid,
            "inode": self.inode,
            "retransmits": self.retransmits,
        }


def parse_proc_net_tcp(text: str) -> list[TcpSocket]:
    """Разбирает объединённый вывод `cat /proc/net/tcp /proc/net/tcp6`."""
    sockets: list[TcpSocket] = []
    for raw in text.replace("\r", "").splitlines():
        line = raw.strip()
        if not line or line.startswith("sl") or "local_address" in line:
            continue
        parts = line.split()
        if len(parts) < 10:
            continue
        try:
            local_hex, local_port_hex = parts[1].split(":")
            rem_hex, rem_port_hex = parts[2].split(":")
            state = TCP_STATES.get(parts[3].upper(), parts[3].upper())
            txrx = parts[4].split(":")
            tx_queue = int(txrx[0], 16) if len(txrx) == 2 else 0
            rx_queue = int(txrx[1], 16) if len(txrx) == 2 else 0
            retransmits = int(parts[6], 16) if re.fullmatch(r"[0-9A-Fa-f]+", parts[6]) else 0
            uid = int(parts[7])
            inode = parts[9]
            sockets.append(TcpSocket(
                local_ip=hex_ip_to_str(local_hex),
                local_port=int(local_port_hex, 16),
                remote_ip=hex_ip_to_str(rem_hex),
                remote_port=int(rem_port_hex, 16),
                state=state,
                uid=uid,
                inode=inode,
                retransmits=retransmits,
                tx_queue=tx_queue,
                rx_queue=rx_queue,
            ))
        except (ValueError, IndexError):
            continue
    return sockets


def listeners_for(sockets: Iterable[TcpSocket], port: int, uid: int | None = None) -> list[TcpSocket]:
    out = []
    for s in sockets:
        if s.state != "LISTEN" or s.local_port != port:
            continue
        if uid is not None and s.uid != uid:
            continue
        out.append(s)
    return out


def connections_to(sockets: Iterable[TcpSocket], port: int, uid: int | None = None) -> list[TcpSocket]:
    """Соединения, у которых удалённый порт = port (например, подключение к SOCKS5 ByeDPI)."""
    out = []
    for s in sockets:
        if s.remote_port != port:
            continue
        if uid is not None and s.uid != uid:
            continue
        out.append(s)
    return out


def external_connections(sockets: Iterable[TcpSocket], uid: int | None = None,
                         only_established: bool = True) -> list[TcpSocket]:
    """Исходящие соединения наружу (не loopback)."""
    out = []
    for s in sockets:
        if s.is_loopback:
            continue
        if only_established and s.state not in ("ESTABLISHED", "SYN_SENT", "SYN_RECV"):
            continue
        if uid is not None and s.uid != uid:
            continue
        out.append(s)
    return out


def port_summary(sockets: Iterable[TcpSocket], uid: int | None = None) -> dict[str, object]:
    """Сводка: какие локальные порты слушаются и сколько соединений в каждом состоянии."""
    sockets = list(sockets)
    if uid is not None:
        sockets = [s for s in sockets if s.uid == uid]
    listen_ports = sorted({s.local_port for s in sockets if s.state == "LISTEN" and s.is_loopback})
    states: dict[str, int] = {}
    for s in sockets:
        states[s.state] = states.get(s.state, 0) + 1
    return {
        "total": len(sockets),
        "loopback_listen_ports": listen_ports,
        "states": states,
        "retransmits_total": sum(s.retransmits for s in sockets),
        "remote_ports": sorted({s.remote_port for s in sockets if not s.is_loopback}),
        "remote_hosts": sorted({s.remote_ip for s in sockets if not s.is_loopback})[:40],
    }


def chain_evidence(sockets: list[TcpSocket], byedpi_port: int, ws_port: int,
                   uid: int | None = None) -> dict[str, object]:
    """Проверяет, есть ли ФАКТИЧЕСКАЯ цепочка «WS-прокси → ByeDPI → наружу».

    Критерии (все проверяются отдельно и попадают в отчёт):
      * слушает ли WS-прокси свой порт (127.0.0.1:<ws_port>);
      * слушает ли ByeDPI свой SOCKS5-порт (127.0.0.1:<byedpi_port>);
      * есть ли соединение К byedpi_port (значит кто-то в устройстве реально им пользуется);
      * есть ли у того же uid исходящие соединения наружу (значит трафик идёт дальше).
    Соединение «к byedpi_port» само по себе НЕ доказывает, что через ByeDPI идёт трафик
    именно WS-прокси (в устройстве есть и другие потребители) — поэтому в отчёте рядом
    используется лог ядра WS-прокси (`via_byedpi=true`) как второе подтверждение.
    """
    ws_listen = listeners_for(sockets, ws_port, uid)
    bye_listen = listeners_for(sockets, byedpi_port, uid)
    to_bye = connections_to(sockets, byedpi_port, uid)
    out = external_connections(sockets, uid)
    return {
        "ws_listening": bool(ws_listen),
        "byedpi_listening": bool(bye_listen),
        "connections_to_byedpi": len(to_bye),
        "byedpi_sockets": [s.as_dict() for s in to_bye[:10]],
        "external_connections": len(out),
        "external_hosts": sorted({f"{s.remote_ip}:{s.remote_port}" for s in out})[:20],
        "chain_possible": bool(ws_listen and bye_listen and to_bye and out),
    }


def parse_proc_stat(text: str) -> dict[str, int]:
    """Разбирает /proc/<pid>/stat → utime/stime/threads/rss (в тиках и страницах)."""
    out: dict[str, int] = {}
    try:
        close = text.rfind(")")
        rest = text[close + 2:].split()
        out["state"] = 0
        fields = {
            "utime": 13, "stime": 14, "num_threads": 19, "rss_pages": 23,
        }
        for name, idx in fields.items():
            pos = idx - 3  # после comm остаются поля с 3-го
            if pos < len(rest):
                try:
                    out[name] = int(rest[pos])
                except ValueError:
                    out[name] = 0
    except (ValueError, IndexError):
        pass
    return out


def parse_proc_status(text: str) -> dict[str, object]:
    """VmRSS/VmHWM/Threads из /proc/<pid>/status (в килобайтах)."""
    out: dict[str, object] = {}
    for line in text.splitlines():
        if ":" not in line:
            continue
        key, value = line.split(":", 1)
        key = key.strip()
        value = value.strip()
        if key in ("VmRSS", "VmHWM", "VmSize", "VmSwap"):
            num = value.split()[0] if value.split() else "0"
            out[key] = int(num) if num.isdigit() else 0
        elif key in ("Threads", "voluntary_ctxt_switches", "nonvoluntary_ctxt_switches"):
            out[key] = int(value) if value.isdigit() else 0
    return out


def parse_meminfo(text: str) -> dict[str, int]:
    """MemTotal/MemAvailable из /proc/meminfo (килобайты)."""
    out: dict[str, int] = {}
    for line in text.splitlines():
        parts = line.split()
        if len(parts) >= 2 and parts[1].isdigit():
            out[parts[0].rstrip(":")] = int(parts[1])
    return out


@dataclass
class ProcessSnapshot:
    pid: int
    package: str
    sockets: dict[str, object] = field(default_factory=dict)
    stat: dict[str, int] = field(default_factory=dict)
    status: dict[str, object] = field(default_factory=dict)
    threads: list[dict[str, object]] = field(default_factory=list)
    taken_at_utc: str = ""

    def as_dict(self) -> dict[str, object]:
        return {
            "pid": self.pid,
            "package": self.package,
            "sockets": self.sockets,
            "stat": self.stat,
            "status": self.status,
            "threads": self.threads[:40],
            "taken_at_utc": self.taken_at_utc,
        }


class ProcProbe:
    """Снимки процессов/сокетов конкретного приложения."""

    def __init__(self, adb, log) -> None:
        self.adb = adb
        self.log = log
        self._clock_ticks = 100  # Android: USER_HZ = 100

    def tcp_sockets(self) -> list[TcpSocket]:
        text = self.adb.shell("cat /proc/net/tcp /proc/net/tcp6", check=False, timeout=30)
        return parse_proc_net_tcp(text)

    def app_pid(self, package: str) -> int | None:
        out = self.adb.shell(f"pidof {package}", check=False, timeout=15).strip()
        for token in out.split():
            if token.isdigit():
                return int(token)
        return None

    def snapshot(self, package: str, uid: int | None = None) -> ProcessSnapshot:
        from datetime import datetime, timezone

        pid = self.app_pid(package) or 0
        snap = ProcessSnapshot(pid=pid, package=package)
        snap.taken_at_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        socks = self.tcp_sockets()
        snap.sockets = port_summary(socks, uid)
        if pid:
            stat = self.adb.shell(f"cat /proc/{pid}/stat", check=False, timeout=15)
            snap.stat = parse_proc_stat(stat)
            status = self.adb.shell(f"cat /proc/{pid}/status", check=False, timeout=15)
            snap.status = parse_proc_status(status)
            snap.threads = self._threads(pid)
        return snap

    def _threads(self, pid: int, limit: int = 40) -> list[dict[str, object]]:
        """Топ потоков по CPU (utime+stime)."""
        out = self.adb.shell(f"ls /proc/{pid}/task", check=False, timeout=15)
        tids = [t for t in out.split() if t.isdigit()][:200]
        threads: list[dict[str, object]] = []
        for tid in tids:
            stat = self.adb.shell(f"cat /proc/{pid}/task/{tid}/stat", check=False, timeout=10)
            parsed = parse_proc_stat(stat)
            if not parsed:
                continue
            name = ""
            m = re.search(r"\((.*)\)", stat)
            if m:
                name = m.group(1)[:24]
            threads.append({
                "tid": int(tid),
                "name": name,
                "utime": parsed.get("utime", 0),
                "stime": parsed.get("stime", 0),
                "ticks": parsed.get("utime", 0) + parsed.get("stime", 0),
            })
        threads.sort(key=lambda t: int(t["ticks"]), reverse=True)
        return threads[:limit]

    def cpu_percent(self, pid: int, interval_s: float = 1.0) -> float:
        """CPU процесса в процентах за интервал (по /proc/<pid>/stat)."""
        import time

        def sample() -> tuple[int, float]:
            stat = self.adb.shell(f"cat /proc/{pid}/stat", check=False, timeout=10)
            parsed = parse_proc_stat(stat)
            return parsed.get("utime", 0) + parsed.get("stime", 0), time.monotonic()

        t1, w1 = sample()
        time.sleep(interval_s)
        t2, w2 = sample()
        dt = max(w2 - w1, 0.001)
        return round((t2 - t1) / self._clock_ticks / dt * 100.0, 2)


def libs_mapped(pid: int, adb, pattern: str = "") -> list[str]:
    """Какие .so отображены в процесс (без root: /proc/<pid>/maps читается для своего uid? нет).

    На release-сборках shell НЕ может читать /proc/<pid>/maps чужого uid — поэтому метод
    возвращает пусто и НЕ используется как доказательство. Оставлен как «если получится».
    """
    try:
        text = adb.shell(f"cat /proc/{pid}/maps", check=False, timeout=15)
    except Exception:  # noqa: BLE001
        return []
    if "Permission denied" in text:
        return []
    out = []
    for line in text.splitlines():
        if ".so" in line:
            name = line.split()[-1]
            if not pattern or pattern in name:
                if name not in out:
                    out.append(name)
    return out
