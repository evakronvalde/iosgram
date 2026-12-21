"""Сессия диагностики: папка результатов, мониторы, журнал изменений, контроль Private DNS, общий набор проб."""
import hashlib, json, os, time
from . import netprobe as npb
from .device import Device, DCS, parse_ping, classify_ip
from .monitor import LogcatRecorder, PerfSampler, extract_app_events, split_logs, summarize_window
from .redact import Redactor
from .timeline import Timeline

SUBDIRS = ["snapshots", "scenarios", "network", "byedpi", "performance", "logs", "traces", "bugreports", "screenshots", "config"]


def jdump(path, obj):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1, default=str)


class Session:
    def __init__(self, adb, pkg, root, mode, redact=True, mt_secret=None, ws_port=None, log=print, extra_secret_literals=None):
        self.adb, self.pkg, self.mode, self.log = adb, pkg, mode, log
        self.stamp = time.strftime("%Y%m%d-%H%M%S")
        self.dir = os.path.join(root, "%s-%s" % (self.stamp, mode))
        for d in SUBDIRS: os.makedirs(os.path.join(self.dir, d), exist_ok=True)
        self.tl = Timeline(os.path.join(self.dir, "timeline.jsonl"))
        adb.tl = self.tl
        self.dev = Device(adb, pkg)
        self.redactor = Redactor(redact, extra_secret_literals)
        self.mt_secret = mt_secret
        self.ws_port_hint = ws_port
        self.logcat = self.sampler = None
        self.snaps = []; self.limitations = []; self.change_log = []
        self.forwards = set(); self.private_dns0 = None; self.clock_offset = None
        self.log_events_cache = []; self._tcount = 0

    # ---------- жизненный цикл ----------
    def start(self):
        self.private_dns0 = self.dev.private_dns()
        jdump(os.path.join(self.dir, "private_dns_before.json"), self.private_dns0)
        self.tl.event("private_dns_before", **self.private_dns0)
        try:
            dev_now = float(self.adb.shell("date +%s", timeout=8).strip()); self.clock_offset = round(dev_now - time.time(), 2)
        except Exception:
            self.clock_offset = None
        self.info = self.dev.device_info(); self.info["clock_offset_s"] = self.clock_offset
        self.info["adb_version"] = self.adb.version(); self.info["adb_transport"] = "usb" if self.adb.is_usb() else "wifi"
        jdump(os.path.join(self.dir, "meta.json"), {"tool_version": __import__("diag").__version__, "target": __import__("diag").TARGET_VERSION,
                                                    "started": time.strftime("%Y-%m-%dT%H:%M:%S"), "mode": self.mode, "device": self.info})
        self.logcat = LogcatRecorder(self.adb, os.path.join(self.dir, "logs", "_raw_logcat.tmp"))
        if not self.logcat.start(): self.limitations.append("logcat не запустился")
        self.sampler = PerfSampler(self.adb, self.pkg, os.path.join(self.dir, "performance", "perf_samples.csv"), self.tl)
        self.sampler.start()
        self.bat0 = self.battery_uid_mah()
        self.tl.event("session_start", mode=self.mode)

    def stop(self):
        self.tl.event("session_stop")
        if self.sampler: self.sampler.stop()
        if self.logcat: self.logcat.stop()
        for p in list(self.forwards):
            self.adb.forward_remove(p)
        self.forwards.clear()
        pd1 = self.dev.private_dns() if self.adb.ensure(2) else None
        self.private_dns1 = pd1
        jdump(os.path.join(self.dir, "private_dns_after.json"), pd1)
        self.private_dns_ok = (pd1 == self.private_dns0) if pd1 else None
        self.tl.event("private_dns_after", unchanged=self.private_dns_ok, **(pd1 or {}))
        self.bat1 = self.battery_uid_mah()
        if any(str((sn.get("battery") or {}).get(k)).lower() == "true" for sn in self.snaps for k in ("ac_powered", "usb_powered", "wireless_powered")):
            self.limitations.append("Во время теста телефон был подключён к питанию/заряжался: данные по батарее и температуре недостоверны для сравнения (для замеров батареи отключи зарядку и USB)")
        raw = os.path.join(self.dir, "logs", "_raw_logcat.tmp")
        self.log_stats = {}
        if os.path.exists(raw):
            self.log_stats = split_logs(raw, os.path.join(self.dir, "logs"), self.pkg, self.redactor)
            os.remove(raw)
        self.app_events = extract_app_events(os.path.join(self.dir, "logs", "logcat_proxy.txt"))
        jdump(os.path.join(self.dir, "logs", "app_events.json"), self.app_events)
        self.tl.close()   # Windows не даёт перемещать/удалять папку с открытым файлом

    # ---------- изменения ----------
    def log_change(self, what, before, after, why, restore):
        rec = {"time": time.strftime("%H:%M:%S"), "what": what, "before": before, "after": after, "initiated_by": why, "restore": restore}
        self.change_log.append(rec); self.tl.event("change", **rec)
        with open(os.path.join(self.dir, "changes.log"), "a", encoding="utf-8") as f:
            f.write(json.dumps(rec, ensure_ascii=False) + "\n")

    # ---------- батарея по uid (без сброса статистики: берём дельту) ----------
    def battery_uid_mah(self):
        uid = self.dev.uid()
        if uid is None: return None
        out = self.adb.shell("dumpsys batterystats --charged | grep -E 'Estimated power use|Uid u0a%d|Uid %d' | head -5" % (uid - 10000, uid), timeout=40)
        import re
        m = re.search(r"Uid (?:u0a%d|%d):\s*([\d.]+)" % (uid - 10000, uid), out)
        return float(m.group(1)) if m else None

    # ---------- порты ----------
    def refresh_events(self):
        """Читаем «живой» logcat (файл ещё пишется) - нужен порт ByeDPI."""
        raw = os.path.join(self.dir, "logs", "_raw_logcat.tmp")
        self.log_events_cache = extract_app_events(raw) if os.path.exists(raw) else []
        return self.log_events_cache

    def identify_ports(self, snap):
        listeners = [l for l in snap["net"]["listeners"] if l["local"] in ("127.0.0.1", "::1", "0.0.0.0", "::")]
        ports = sorted({l["lport"] for l in listeners})
        dpi = None
        for e in reversed(self.refresh_events()):
            if e["kind"] == "byedpi_listen":
                p = int(__import__("re").search(r"(\d+)$", e["match"]).group(1))
                if p in ports: dpi = p
                break
        ws = None
        if self.ws_port_hint and self.ws_port_hint in ports: ws = self.ws_port_hint
        elif 1080 in ports: ws = 1080
        else:
            rest = [p for p in ports if p != dpi]
            ws = rest[0] if len(rest) == 1 else None
        return {"all_listen_ports": ports, "ws_proxy": ws, "byedpi": dpi, "unattributed": [p for p in ports if p not in (ws, dpi)]}

    def forward(self, remote_port):
        local = 40000 + (remote_port % 20000)
        if local not in self.forwards:
            if self.adb.forward(local, remote_port): self.forwards.add(local)
            else: return None
        return local

    # ---------- общий набор проб ----------
    def device_dns_checks(self, hosts):
        res = []
        for h in hosts:
            out = self.adb.shell("ping -c 1 -W 3 %s 2>&1 | head -6" % h, timeout=12)
            d = parse_ping(out); d["host"] = h; res.append(d)
        return res

    def probe_bundle(self, label, full=False, ports=None):
        t0 = time.time(); self.tl.event("probe_start", label=label)
        dcs = DCS["dcs"]; sel = list(dcs) if full else ["2", "4"]
        out = {"label": label, "vantage_note": "TCP/TLS/WS/MTProto пробы без пометки via=... идут с ПК (та же сеть, но НЕ Private DNS телефона); via=127.0.0.1 идут через локальные порты приложения по adb forward.",
               "device_dns": self.device_dns_checks(["web.telegram.org", dcs["2"]["ws"][0], dcs["2"]["ws"][1], "telegram.org", "cloudflare.com"]),
               "direct": [], "ws": [], "https": [], "via_app_ws_proxy": [], "via_byedpi": []}
        for dc in sel:
            out["direct"].append(npb.probe_dc_tcp("dc%s_tcp443" % dc, dcs[dc]["ip"], int(dc)))
            for i, host in enumerate(dcs[dc]["ws"][: (2 if full else 1)]):
                out["ws"].append(npb.probe_ws("dc%s_ws_%s" % (dc, host.split(".")[0]), host, int(dc)))
        for h in (DCS["https_targets"] if full else DCS["https_targets"][:1]):
            out["https"].append(npb.probe_https("https_" + h, h))
        snap = self.snapshot("probe:" + label, deep=False)
        pm = self.identify_ports(snap) if snap.get("pids") else {"ws_proxy": None, "byedpi": None}
        out["ports"] = pm
        if pm.get("ws_proxy"):
            lp = self.forward(pm["ws_proxy"])
            if lp:
                is_s5 = npb.socks5_probe_only(("127.0.0.1", lp))
                out["ws_proxy_frontend_guess"] = "socks5" if is_s5 else "mtproto/other"
                for dc in sel:
                    if is_s5: out["via_app_ws_proxy"].append(npb.probe_app_socks("app_socks_dc%s" % dc, lp, int(dc), dcs[dc]["ip"]))
                    else: out["via_app_ws_proxy"].append(npb.probe_app_mtproto("app_mtproto_dc%s" % dc, lp, int(dc), self.mt_secret))
        if pm.get("byedpi"):
            lp = self.forward(pm["byedpi"])
            if lp:
                for h in (DCS["https_targets"] if full else DCS["https_targets"][:2]):
                    out["via_byedpi"].append(npb.probe_https("byedpi_https_" + h, h, via_socks=("127.0.0.1", lp)))
                out["via_byedpi"].append(npb.probe_dc_tcp("byedpi_dc2_tcp", dcs["2"]["ip"], 2, via_socks=("127.0.0.1", lp)))
                if full: out["via_byedpi"].append(npb.throughput_via_socks(("127.0.0.1", lp)))
        out["duration_s"] = round(time.time() - t0, 1)
        out["summary"] = summarize_bundle(out)
        self.tl.event("probe_done", label=label, summary=out["summary"])
        return out

    def snapshot(self, label, deep=True):
        if not self.adb.ensure(2):
            self.limitations.append("потеряна связь ADB на снимке '%s'" % label); return {"label": label, "pids": [], "net": {"listeners": [], "connections": []}, "error": "adb_lost"}
        s = self.dev.snapshot(label, deep=deep)
        self._tcount += 1
        jdump(os.path.join(self.dir, "snapshots", "%03d_%s.json" % (self._tcount, "".join(c if c.isalnum() else "_" for c in label)[:40])), s)
        self.snaps.append(s)
        return s

    def observe(self, name, settle=4, full=False):
        """Главный «замер состояния»: пауза -> снимок -> пробы -> окно метрик."""
        time.sleep(settle); t0 = time.time()
        snap = self.snapshot(name)
        bundle = self.probe_bundle(name, full=full)
        win = summarize_window(self.sampler.window(t0 - 10, time.time())) if self.sampler else {}
        rec = {"name": name, "snapshot_ref": snap.get("label"), "pids": snap.get("pids"), "ports": bundle.get("ports"),
               "listeners": snap["net"]["listeners"], "conn_summary": snap["net"].get("conn_summary"),
               "vpn_active": (snap.get("vpn") or {}).get("vpn_active"), "foreground": snap.get("foreground"),
               "thread_total": (snap.get("threads") or {}).get("thread_total"), "thread_names": (snap.get("threads") or {}).get("thread_name_counts"),
               "meminfo": snap.get("meminfo"), "probes": bundle, "perf_window": win}
        jdump(os.path.join(self.dir, "scenarios", "%s.json" % name), rec)
        jdump(os.path.join(self.dir, "network", "%s.json" % name), bundle)
        return rec


def summarize_bundle(b):
    def ok(lst): return [r["ok"] for r in lst if not r.get("skipped")]
    def agg(lst):
        v = ok(lst)
        return {"ok": sum(v), "total": len(v)} if v else None
    return {"direct_dc_tcp": agg(b["direct"]), "ws": agg(b["ws"]), "https": agg(b["https"]), "via_app_ws_proxy": agg(b["via_app_ws_proxy"]),
            "via_byedpi": agg(b["via_byedpi"]),
            "failed_stages": sorted({"%s:%s" % (r["name"], r["failed_stage"]) for k in ("direct", "ws", "https", "via_app_ws_proxy", "via_byedpi") for r in b[k] if r.get("failed_stage")})}
