"""Снимки состояния телефона и парсеры вывода dumpsys/proc. Только чтение."""
import ipaddress, json, os, re, time

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DCS = json.load(open(os.path.join(HERE, "data", "telegram_dcs.json"), encoding="utf-8"))
_TG = [ipaddress.ip_network(c) for c in DCS["telegram_cidrs"]]
_CF = [ipaddress.ip_network(c) for c in DCS["cloudflare_cidrs"]]
TCP_STATES = {"01": "ESTABLISHED", "02": "SYN_SENT", "03": "SYN_RECV", "04": "FIN_WAIT1", "05": "FIN_WAIT2",
              "06": "TIME_WAIT", "07": "CLOSE", "08": "CLOSE_WAIT", "09": "LAST_ACK", "0A": "LISTEN", "0B": "CLOSING"}


def classify_ip(ip):
    try:
        a = ipaddress.ip_address(ip)
    except ValueError:
        return "unknown"
    if a.is_loopback:
        return "loopback"
    if a.version == 6 and a.ipv4_mapped:
        a = a.ipv4_mapped
        if a.is_loopback:
            return "loopback"
    for n in _TG:
        if a in n:
            return "telegram_dc"
    for n in _CF:
        if a in n:
            return "cloudflare"
    if a.is_private or a.is_link_local:
        return "lan"
    if a.is_unspecified:
        return "any"
    return "other"


def _hex_ip(h):
    if len(h) == 8:
        b = bytes.fromhex(h)[::-1]
        return str(ipaddress.IPv4Address(b))
    if len(h) == 32:  # tcp6: 4 слова little-endian
        words = [bytes.fromhex(h[i:i + 8])[::-1] for i in range(0, 32, 8)]
        a = ipaddress.IPv6Address(b"".join(words))
        return str(a.ipv4_mapped) if a.ipv4_mapped else str(a)
    return h


def parse_proc_net_tcp(text):
    rows = []
    for line in text.splitlines()[1:]:
        p = line.split()
        if len(p) < 10 or ":" not in p[1]:
            continue
        try:
            lh, lp = p[1].split(":"); rh, rp = p[2].split(":")
            rows.append({"local": _hex_ip(lh), "lport": int(lp, 16), "remote": _hex_ip(rh), "rport": int(rp, 16),
                         "state": TCP_STATES.get(p[3], p[3]), "uid": int(p[7]), "inode": p[9]})
        except Exception:
            continue
    return rows


def parse_proc_net_udp(text):
    rows = []
    for line in text.splitlines()[1:]:
        p = line.split()
        if len(p) < 10 or ":" not in p[1]:
            continue
        try:
            lh, lp = p[1].split(":"); rh, rp = p[2].split(":")
            rows.append({"local": _hex_ip(lh), "lport": int(lp, 16), "remote": _hex_ip(rh), "rport": int(rp, 16), "uid": int(p[7])})
        except Exception:
            continue
    return rows


def parse_meminfo(text):
    d = {}
    for key, rx in (("pss_kb", r"TOTAL PSS:\s+(\d+)"), ("rss_kb", r"TOTAL RSS:\s+(\d+)"), ("swap_pss_kb", r"TOTAL SWAP PSS:\s+(\d+)"),
                    ("java_heap_kb", r"Java Heap:\s+(\d+)"), ("native_heap_kb", r"Native Heap:\s+(\d+)"),
                    ("code_kb", r"\n\s*Code:\s+(\d+)"), ("graphics_kb", r"Graphics:\s+(\d+)"), ("stack_kb", r"Stack:\s+(\d+)"),
                    ("private_other_kb", r"Private Other:\s+(\d+)"), ("views", r"Views:\s+(\d+)"), ("activities", r"Activities:\s+(\d+)"),
                    ("local_sockets", r"Local Sockets:\s+(\d+)"), ("threads_total", r"\bThreads:\s+(\d+)")):
        m = re.search(rx, text)
        if m:
            d[key] = int(m.group(1))
    if "pss_kb" not in d:  # старый формат: строка "TOTAL   235584 ..."
        m = re.search(r"\n\s*TOTAL\s+(\d+)", text)
        if m:
            d["pss_kb"] = int(m.group(1))
    return d


def parse_battery(text):
    d = {}
    for k in ("level", "temperature", "status", "voltage", "AC powered", "USB powered", "Wireless powered", "Charge counter", "health"):
        m = re.search(r"^\s*%s:\s*(\S+)" % re.escape(k), text, re.M)
        if m:
            v = m.group(1)
            d[k.replace(" ", "_").lower()] = int(v) if v.lstrip("-").isdigit() else v
    if "temperature" in d and isinstance(d["temperature"], int):
        d["temp_c"] = d["temperature"] / 10.0
    return d


def parse_gfxinfo(text):
    d = {}
    m = re.search(r"Total frames rendered:\s+(\d+)", text)
    if m: d["frames"] = int(m.group(1))
    m = re.search(r"Janky frames:\s+(\d+)\s+\(([\d.]+)%\)", text)
    if m: d["janky"] = int(m.group(1)); d["janky_pct"] = float(m.group(2))
    for k, rx in (("p50_ms", r"50th percentile:\s+(\d+)ms"), ("p90_ms", r"90th percentile:\s+(\d+)ms"),
                  ("p95_ms", r"95th percentile:\s+(\d+)ms"), ("p99_ms", r"99th percentile:\s+(\d+)ms")):
        m = re.search(rx, text)
        if m: d[k] = int(m.group(1))
    return d


def parse_ping(text):
    d = {"resolved_ip": None, "unknown_host": False}
    m = re.search(r"PING\s+\S+\s+\(([\da-fA-F.:]+)\)", text)
    if m: d["resolved_ip"] = m.group(1)
    if re.search(r"unknown host|Name or service not known|bad address|Temporary failure", text, re.I):
        d["unknown_host"] = True
    m = re.search(r"(\d+) packets transmitted, (\d+) (?:packets )?received", text)
    if m: d["tx"], d["rx"] = int(m.group(1)), int(m.group(2))
    m = re.search(r"time=([\d.]+) ms", text)
    if m: d["rtt_ms"] = float(m.group(1))
    return d


def parse_private_dns(mode, spec):
    return {"mode": (mode or "").strip(), "specifier": (spec or "").strip()}


def parse_proc_stat_ticks(text):
    try:
        after = text.rsplit(")", 1)[1].split()
        return int(after[11]) + int(after[12])  # utime + stime
    except Exception:
        return None


def linreg_slope(xs, ys):
    n = len(xs)
    if n < 3:
        return None
    mx, my = sum(xs) / n, sum(ys) / n
    den = sum((x - mx) ** 2 for x in xs)
    return None if den == 0 else sum((x - mx) * (y - my) for x, y in zip(xs, ys)) / den


class Device:
    def __init__(self, adb, pkg):
        self.adb, self.pkg = adb, pkg
        self._uid = None

    def pids(self):
        out = self.adb.shell("pidof %s" % self.pkg, timeout=8).split()
        return [int(x) for x in out if x.isdigit()]

    def uid(self):
        if self._uid is None:
            out = self.adb.shell("dumpsys package %s | grep -m1 userId=" % self.pkg, timeout=15)
            m = re.search(r"userId=(\d+)", out)
            if m: self._uid = int(m.group(1))
        return self._uid

    def device_info(self):
        g = self.adb.getprop
        pk = self.adb.shell("dumpsys package %s | grep -E 'versionName|versionCode|firstInstallTime|lastUpdateTime|installerPackageName'" % self.pkg, timeout=20)
        return {"manufacturer": g("ro.product.manufacturer"), "model": g("ro.product.model"), "device": g("ro.product.device"),
                "android": g("ro.build.version.release"), "sdk": g("ro.build.version.sdk"), "build": g("ro.build.display.id"),
                "oneui_api": g("ro.build.version.oneui"), "security_patch": g("ro.build.version.security_patch"),
                "abi": g("ro.product.cpu.abi"), "package": self.pkg, "package_dump": pk.strip(),
                "installed": bool(pk.strip()), "uid": self.uid()}

    def private_dns(self):
        mode = self.adb.shell("settings get global private_dns_mode", timeout=8)
        spec = self.adb.shell("settings get global private_dns_specifier", timeout=8)
        return parse_private_dns(mode, spec)

    def listeners_and_conns(self):
        t4 = self.adb.shell("cat /proc/net/tcp", timeout=15)
        t6 = self.adb.shell("cat /proc/net/tcp6", timeout=15)
        rows = parse_proc_net_tcp(t4) + parse_proc_net_tcp(t6)
        uid = self.uid()
        mine = [r for r in rows if uid is not None and r["uid"] == uid]
        listen = [r for r in mine if r["state"] == "LISTEN"]
        conns = [r for r in mine if r["state"] not in ("LISTEN",)]
        for r in conns:
            r["class"] = classify_ip(r["remote"])
        summary = {}
        for r in conns:
            k = "%s/%s" % (r["class"], r["state"])
            summary[k] = summary.get(k, 0) + 1
        other = [r for r in rows if r["state"] == "LISTEN" and r["uid"] != uid and r["local"] in ("127.0.0.1", "::1") ]
        return {"app_uid": uid, "listeners": listen, "connections": conns, "conn_summary": summary,
                "other_apps_loopback_listeners_count": len(other), "ok": bool(t4.strip())}

    def vpn_state(self):
        c = self.adb.shell("dumpsys connectivity | grep -iE 'VPN|tun[0-9]|Active default network'", timeout=20)
        link = self.adb.shell("ls /sys/class/net", timeout=8)
        tun = [x for x in link.split() if x.startswith(("tun", "ppp", "wg", "tap"))]
        vpn_active = bool(re.search(r"type: VPN|transports=\[?VPN|VPN CONNECTED|VpnTransportInfo", c)) or bool(tun)
        return {"vpn_active": vpn_active, "tun_like_interfaces": tun, "raw": c.strip()[:1500]}

    def threads(self, pid):
        out = self.adb.shell("top -H -b -n 1 -m 60 -p %d 2>/dev/null | head -80" % pid, timeout=20)
        names = self.adb.shell("cat /proc/%d/task/*/comm 2>/dev/null | sort | uniq -c | sort -rn | head -40" % pid, timeout=15)
        return {"top_threads": out.strip(), "thread_name_counts": names.strip(),
                "thread_total": self.adb.shell("ls /proc/%d/task 2>/dev/null | wc -l" % pid, timeout=8).strip()}

    def fd_count(self, pid):
        out = self.adb.shell("ls /proc/%d/fd 2>/dev/null | wc -l" % pid, timeout=8).strip()
        return int(out) if out.isdigit() and int(out) > 0 else None

    def meminfo(self):
        return parse_meminfo(self.adb.shell("dumpsys meminfo %s" % self.pkg, timeout=40))

    def battery(self):
        return parse_battery(self.adb.shell("dumpsys battery", timeout=10))

    def gfxinfo(self):
        return parse_gfxinfo(self.adb.shell("dumpsys gfxinfo %s" % self.pkg, timeout=20))

    def cpu_ticks(self, pid):
        return parse_proc_stat_ticks(self.adb.shell("cat /proc/%d/stat" % pid, timeout=8))

    def foreground(self):
        out = self.adb.shell("dumpsys activity activities | grep -m3 -E 'ResumedActivity|topResumedActivity'", timeout=15)
        return self.pkg in out

    def snapshot(self, label, deep=True):
        t0 = time.time()
        pids = self.pids()
        s = {"label": label, "t": round(t0, 3), "iso": time.strftime("%Y-%m-%dT%H:%M:%S"), "pids": pids,
             "private_dns": self.private_dns(), "battery": self.battery(), "net": self.listeners_and_conns()}
        if deep:
            s["vpn"] = self.vpn_state()
            s["foreground"] = self.foreground()
        if pids:
            pid = pids[0]
            s["meminfo"] = self.meminfo()
            s["threads"] = self.threads(pid)
            s["fd_count"] = self.fd_count(pid)
            s["cpu_ticks"] = self.cpu_ticks(pid)
        return s
