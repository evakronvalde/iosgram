"""Фоновые мониторы: запись logcat (epoch-метки), сэмплер CPU/RAM/потоков/температуры, разбор логов приложения."""
import csv, os, re, threading, time
from .device import parse_meminfo, parse_battery, parse_proc_stat_ticks

LOG_RX = re.compile(r"^(\d{9,}\.\d+)\s+(?:\d+\s+(?=\d+\s+\d+\s+[VDIWEF]\s))?(\d+)\s+(\d+)\s+([VDIWEF])\s+(.+?)\s*:\s(.*)$")
APP_TAGS = ("TgWsProxy", "IosgramByeDPI", "IosgramWsProxy", "proxy", "AWG", "iosgram")
CRASH_RX = re.compile(r"FATAL EXCEPTION|ANR in |Fatal signal|SIGSEGV|SIGABRT|tombstone|has died|Process .* \(pid \d+\) has died|am_crash|am_anr|panic: |runtime: ", re.I)


class LogcatRecorder:
    def __init__(self, adb, path):
        self.adb, self.path, self.proc, self.th = adb, path, None, None

    def start(self):
        self.f = open(self.path, "wb")
        try:
            self.proc = self.adb.popen_logcat(["-v", "threadtime", "-v", "epoch", "-b", "main,system,crash", "-T", "1"])
        except Exception:
            self.proc = None; return False
        def pump():
            for line in iter(self.proc.stdout.readline, b""):
                self.f.write(line); self.f.flush()
        self.th = threading.Thread(target=pump, daemon=True); self.th.start()
        return True

    def stop(self):
        if self.proc:
            try: self.proc.terminate(); self.proc.wait(timeout=5)
            except Exception: pass
        if self.th: self.th.join(timeout=3)
        try: self.f.close()
        except Exception: pass


def iter_log(path):
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        for line in f:
            m = LOG_RX.match(line)
            if m:
                yield {"t": float(m.group(1)), "pid": int(m.group(2)), "tid": int(m.group(3)), "lvl": m.group(4),
                       "tag": m.group(5).strip(), "msg": m.group(6), "raw": line.rstrip("\n")}
            else:
                yield {"t": None, "raw": line.rstrip("\n"), "tag": "", "msg": line.rstrip("\n"), "lvl": "?", "pid": 0, "tid": 0}


def split_logs(raw_path, out_dir, pkg, redactor):
    """Разложить сырой logcat на тематические файлы (с маскированием) и вернуть статистику."""
    files = {n: open(os.path.join(out_dir, n), "w", encoding="utf-8") for n in
             ("logcat_proxy.txt", "logcat_errors.txt", "logcat_app.txt", "logcat_network.txt")}
    stats = {"lines": 0, "fatal": 0, "anr": 0, "native_crash": 0, "proxy_lines": 0, "byedpi_lines": 0, "pids_seen": {}, "crashes": []}
    app_pids = set()
    net_rx = re.compile(r"ConnectivityService|NetworkMonitor|netd|dnsresolver|PrivateDns|WifiHealth|VPN|Vpn", re.I)
    try:
        for e in iter_log(raw_path):
            stats["lines"] += 1
            raw, msg, tag = e["raw"], e["msg"], e["tag"]
            if pkg in raw and ("Start proc" in raw or "ActivityManager" in tag):
                m = re.search(r"Start proc (\d+):%s" % re.escape(pkg), raw)
                if m: app_pids.add(int(m.group(1)))
            is_app = e["pid"] in app_pids or pkg in raw
            if any(t in tag for t in APP_TAGS) or re.search(r"TgWsProxy|IosgramByeDPI|WATCHDOG_|awg_warp|ProbeAWG", raw):
                files["logcat_proxy.txt"].write(redactor.text(raw) + "\n"); stats["proxy_lines"] += 1
                if "ByeDPI" in tag or "ciadpi" in raw: stats["byedpi_lines"] += 1
            if CRASH_RX.search(raw) and (is_app or pkg in raw or "FATAL" in raw):
                files["logcat_errors.txt"].write(redactor.text(raw) + "\n")
                if "FATAL EXCEPTION" in raw: stats["fatal"] += 1; stats["crashes"].append({"t": e["t"], "type": "java_fatal", "line": redactor.text(raw[:300])})
                if "ANR in" in raw: stats["anr"] += 1; stats["crashes"].append({"t": e["t"], "type": "anr", "line": redactor.text(raw[:300])})
                if "Fatal signal" in raw or "SIGSEGV" in raw or "SIGABRT" in raw: stats["native_crash"] += 1; stats["crashes"].append({"t": e["t"], "type": "native", "line": redactor.text(raw[:300])})
            elif e["lvl"] in ("E", "F") and is_app:
                files["logcat_errors.txt"].write(redactor.text(raw) + "\n")
            if is_app:
                files["logcat_app.txt"].write(redactor.text(raw) + "\n")
            if net_rx.search(tag):
                files["logcat_network.txt"].write(redactor.text(raw) + "\n")
    finally:
        for f in files.values(): f.close()
    stats["app_pids"] = sorted(app_pids)
    return stats


# ---------- события приложения из лога (для отчёта) ----------
EVENT_PATTERNS = [
    ("byedpi_listen", re.compile(r"listening 127\.0\.0\.1:(\d+)")),
    ("byedpi_start_failed", re.compile(r"start failed: (.*)")),
    ("byedpi_probe_mode", re.compile(r"probeMode=(true|false)")),
    ("watchdog_restart", re.compile(r"WATCHDOG_[A-Z_]+")),
    ("route_selected", re.compile(r"(selected_backend|actual_backend)=(\w+)")),
    ("worker_path_switch", re.compile(r"Worker TLS switched path.*")),
    ("worker_dns_fallback", re.compile(r"Worker DNS failed.*")),
    ("worker_port80", re.compile(r"Worker WS port 443 failed.*|Worker WS connected via port 80.*")),
    ("warp_colo_blocked", re.compile(r"blocked_ru_colo_\w+")),
    ("warp_promoted", re.compile(r"AWG/WARP promoted.*")),
    ("policy_changed", re.compile(r"Policy changed.*", re.I)),
    ("ws_stage_error", re.compile(r"(tcp_dial|tls_handshake|ws_handshake|tcp_dial_port80)\b.*")),
]


def extract_app_events(proxy_log_path):
    ev = []
    if not os.path.exists(proxy_log_path):
        return ev
    for e in iter_log(proxy_log_path):
        for kind, rx in EVENT_PATTERNS:
            m = rx.search(e["msg"])
            if m:
                ev.append({"t": e["t"], "kind": kind, "match": m.group(0)[:200], "lvl": e["lvl"]}); break
    return ev


# ---------- сэмплер ----------
class PerfSampler(threading.Thread):
    """Каждые `interval` сек: pid, %CPU (по тикам /proc/pid/stat), потоки, RSS; раз в `mem_every` сек PSS; температура/уровень батареи."""
    def __init__(self, adb, pkg, csv_path, timeline, interval=3.0, mem_every=15.0):
        super().__init__(daemon=True)
        self.adb, self.pkg, self.csv_path, self.tl = adb, pkg, csv_path, timeline
        self.interval, self.mem_every = interval, mem_every
        self.stop_ev = threading.Event(); self.rows = []; self.last_pid = None
        self.prev = None; self.last_mem = 0; self.pss = None; self.temp = None; self.level = None; self.last_bat = 0
        self.paused = False

    def run(self):
        cols = ["t", "pid", "cpu_pct", "threads", "rss_kb", "pss_kb", "temp_c", "battery_pct"]
        with open(self.csv_path, "w", newline="", encoding="utf-8") as f:
            w = csv.writer(f); w.writerow(cols)
            while not self.stop_ev.wait(self.interval):
                if self.paused: continue
                try:
                    row = self.sample()
                    if row: w.writerow([row.get(c, "") for c in cols]); f.flush()
                except Exception as e:
                    self.tl.event("sampler_error", error=str(e)[:150])

    def sample(self):
        t = time.time()
        out = self.adb.shell("P=$(pidof -s %s); echo PID=$P; [ -n \"$P\" ] && { cat /proc/$P/stat; grep -E '^(VmRSS|Threads)' /proc/$P/status; }" % self.pkg, timeout=10)
        m = re.search(r"PID=(\d*)", out)
        pid = int(m.group(1)) if m and m.group(1) else None
        if pid != self.last_pid:
            self.tl.event("pid_changed", old=self.last_pid, new=pid, note="процесс приложения перезапущен/завершён" if self.last_pid else "процесс появился")
            self.last_pid = pid; self.prev = None
        if pid is None:
            row = {"t": round(t, 2), "pid": ""}; self.rows.append(row); return row
        ticks = parse_proc_stat_ticks(out)
        cpu = None
        if ticks is not None and self.prev:
            dt = t - self.prev[0]
            if dt > 0: cpu = round((ticks - self.prev[1]) / 100.0 / dt * 100.0, 1)
        if ticks is not None: self.prev = (t, ticks)
        rss = re.search(r"VmRSS:\s+(\d+)", out); thr = re.search(r"Threads:\s+(\d+)", out)
        if t - self.last_mem >= self.mem_every:
            self.pss = parse_meminfo(self.adb.shell("dumpsys meminfo %s" % self.pkg, timeout=40)).get("pss_kb"); self.last_mem = t
        if t - self.last_bat >= 15:
            b = parse_battery(self.adb.shell("dumpsys battery", timeout=10)); self.temp = b.get("temp_c"); self.level = b.get("level"); self.last_bat = t
        row = {"t": round(t, 2), "pid": pid, "cpu_pct": cpu if cpu is not None else "", "threads": int(thr.group(1)) if thr else "",
               "rss_kb": int(rss.group(1)) if rss else "", "pss_kb": self.pss or "", "temp_c": self.temp or "", "battery_pct": self.level or ""}
        self.rows.append(row)
        return row

    def stop(self):
        self.stop_ev.set(); self.join(timeout=5)

    def window(self, t0, t1):
        return [r for r in self.rows if t0 <= r["t"] <= t1]


def summarize_window(rows):
    def col(k): return [r[k] for r in rows if r.get(k) not in ("", None)]
    cpu, rss, pss, thr, tmp = col("cpu_pct"), col("rss_kb"), col("pss_kb"), col("threads"), col("temp_c")
    def stat(v): return {"avg": round(sum(v) / len(v), 1), "max": max(v), "min": min(v), "n": len(v)} if v else None
    return {"cpu_pct": stat(cpu), "rss_kb": stat(rss), "pss_kb": stat(pss), "threads": stat(thr), "temp_c": stat(tmp)}
