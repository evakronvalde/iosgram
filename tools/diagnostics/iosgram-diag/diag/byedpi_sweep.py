"""Подбор стратегий ByeDPI. Часть 1 (ПК): запускает ОРИГИНАЛЬНЫЙ ciadpi (hufrea/byedpi) с 16 пресетами из приложения
и меряет доступ к целям. Часть 2 (телефон): проверка лучших пресетов ВНУТРИ приложения (встроенный движок) через adb forward.
Результат части 1 - подсказка: в приложении движок собран с Android-правками, а сеть ПК может отличаться от сети телефона."""
import json, os, shlex, socket, statistics, subprocess, sys, time
from . import netprobe as npb
from .session import jdump

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PRESETS = json.load(open(os.path.join(HERE, "data", "byedpi_presets.json"), encoding="utf-8"))
DEFAULT_TARGETS = ["web.telegram.org", "telegram.org", "t.me"]


def free_port():
    s = socket.socket(); s.bind(("127.0.0.1", 0)); p = s.getsockname()[1]; s.close(); return p


def start_ciadpi(path, args, port):
    argv = [path, "-i", "127.0.0.1", "-p", str(port)] + shlex.split(args)
    p = subprocess.Popen(argv, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    for _ in range(40):
        if p.poll() is not None:
            return p, (p.stderr.read() or b"").decode("utf-8", "replace")[:300]
        try:
            socket.create_connection(("127.0.0.1", port), timeout=0.3).close(); return p, None
        except OSError:
            time.sleep(0.1)
    return p, "порт не открылся за 4 с"


def cpu_seconds(p):
    try:
        import psutil
        t = psutil.Process(p.pid).cpu_times(); return t.user + t.system
    except Exception:
        return None


def run_targets(proxy, targets, repeats, pause=0.4):
    rows = []
    for r in range(repeats):
        for t in targets:
            res = npb.probe_https("x", t, timeout=7, via_socks=proxy) if proxy else npb.probe_https("x", t, timeout=7)
            tls = next((st for st in res["stages"] if st["stage"] == "tls"), None)
            rows.append({"target": t, "ok": res["ok"], "failed_stage": res["failed_stage"], "tls_ms": tls["ms"] if tls and tls["ok"] else None,
                         "err": next((st.get("err") for st in res["stages"] if not st["ok"]), None)})
            time.sleep(pause)
    return rows


def metrics(rows):
    ok = [r for r in rows if r["ok"]]; ms = [r["tls_ms"] for r in ok if r["tls_ms"]]
    fails = {}
    for r in rows:
        if not r["ok"]:
            k = "%s:%s" % (r["failed_stage"], r["err"]); fails[k] = fails.get(k, 0) + 1
    return {"n": len(rows), "success_rate": round(len(ok) / len(rows), 3) if rows else 0, "tls_ms_median": round(statistics.median(ms), 1) if ms else None,
            "tls_ms_stdev": round(statistics.pstdev(ms), 1) if len(ms) > 1 else None, "fails": fails}


def sweep_pc(ciadpi_path, out_dir, targets=None, repeats=3, only=None, log=print, throughput=True):
    targets = targets or DEFAULT_TARGETS
    res = {"tool": "ciadpi (оригинальный hufrea/byedpi) на ПК", "ciadpi": ciadpi_path, "targets": targets, "repeats": repeats,
           "date": time.strftime("%Y-%m-%d %H:%M"), "caveat": "Сеть ПК и движок ПК могут отличаться от телефона и встроенного движка приложения - это отбор кандидатов, а не итог.",
           "baseline": metrics(run_targets(None, targets, repeats)), "presets": []}
    log("Baseline без ByeDPI: %s" % res["baseline"])
    for pr in PRESETS:
        if only and pr["id"] not in only: continue
        port = free_port(); p, err = start_ciadpi(ciadpi_path, pr["args"], port)
        entry = {"id": pr["id"], "name": pr["name_ru"], "args": pr["args"], "groups": pr["args"].count("-A") + 1}
        if err:
            entry["start_error"] = err; log("  %-20s не запустился: %s" % (pr["id"], err))
        else:
            c0 = cpu_seconds(p); rows = run_targets(("127.0.0.1", port), targets, repeats); m = metrics(rows); entry.update(m)
            if throughput and m["success_rate"] >= 0.8:
                tp = npb.throughput_via_socks(("127.0.0.1", port)); st = [x for x in tp["stages"] if x["stage"] == "download"]
                entry["kbps"] = st[0].get("kbps") if st else None
            c1 = cpu_seconds(p); entry["proxy_cpu_s"] = round(c1 - c0, 2) if (c0 is not None and c1 is not None) else None
            log("  %-20s успех %.0f%%  TLS медиана %s мс  %s кбит/с" % (pr["id"], m["success_rate"] * 100, m["tls_ms_median"], entry.get("kbps")))
        try: p.terminate(); p.wait(timeout=3)
        except Exception: p.kill()
        res["presets"].append(entry); time.sleep(0.5)
    res["profiles"] = pick_profiles(res)
    jdump(os.path.join(out_dir, "byedpi", "sweep_pc.json"), res)
    return res


def pick_profiles(res, min_ok=0.9):
    good = [e for e in res["presets"] if not e.get("start_error") and e.get("success_rate", 0) > 0]
    if not good: return {"note": "Ни один пресет не дал успешных соединений в условиях проверки."}
    base = res["baseline"]["success_rate"]
    strong = [e for e in good if e["success_rate"] >= min_ok]
    def key_stab(e): return (-e["success_rate"], e.get("tls_ms_stdev") or 9e9, e["groups"])
    def key_speed(e): return (-(e.get("kbps") or 0), e.get("tls_ms_median") or 9e9)
    def key_batt(e): return (e.get("proxy_cpu_s") if e.get("proxy_cpu_s") is not None else 9e9, e["groups"], e.get("tls_ms_median") or 9e9)
    def key_bal(e):
        return -(e["success_rate"] * 100 - (e.get("tls_ms_median") or 1000) / 50.0 + (e.get("kbps") or 0) / 2000.0)
    pool = strong or good
    pick = lambda k: dict(sorted(pool, key=k)[0])
    out = {"stability": pick(key_stab), "speed": pick(key_speed), "battery_heuristic": pick(key_batt), "balanced": pick(key_bal),
           "conditions": "baseline успех %.0f%%; цели %s; повторов %d; %s" % (base * 100, res["targets"], res["repeats"], res["date"]),
           "disclaimer": "Профиль 'battery' на ПК - эвристика (CPU процесса ciadpi или число групп). Реальный расход батареи измеряется только на телефоне. Профили не универсальны для всех сетей."}
    if base >= 0.99: out["warning"] = "Без ByeDPI всё доступно с ПК - блокировка в момент проверки не воспроизведена, выбор профилей малоинформативен."
    return out


# ---------- часть 2: проверка на телефоне ----------
def device_verify(s, ui, preset_ids, repeats=3, log=print):
    """Для каждого пресета: человек выбирает его в приложении -> инструмент по строке лога 'args=' УБЕЖДАЕТСЯ, что пресет применился -> пробы через встроенный ByeDPI."""
    by_id = {p["id"]: p for p in PRESETS}; out = []
    for pid in preset_ids:
        pr = by_id[pid]; s.tl.scenario = "DPI_VERIFY_" + pid
        if ui.ask("Проверка на ТЕЛЕФОНЕ. В приложении открой «Обход блокировок (ByeDPI)», выбери стратегию:\n  «%s»\nи нажми «Перезапустить» (если есть)." % pr["name_ru"]) == "skip":
            out.append({"id": pid, "status": "skipped_by_user"}); continue
        time.sleep(4); applied = False
        for e in reversed(s.refresh_events()):
            if e["kind"] == "byedpi_listen":
                applied = pr["args"] in e["match"] or pr["args"] in open(os.path.join(s.dir, "logs", "_raw_logcat.tmp"), encoding="utf-8", errors="replace").read()[-60000:]
                break
        runs = []
        for i in range(repeats):
            b = s.probe_bundle("dpi_%s_%d" % (pid, i + 1), full=(i == 0))
            runs.append({"run": i + 1, "summary": b["summary"], "via_byedpi": b["via_byedpi"], "ports": b["ports"]}); time.sleep(3)
        succ = [r["summary"]["via_byedpi"] for r in runs if r["summary"]["via_byedpi"]]
        rate = round(sum(x["ok"] for x in succ) / max(1, sum(x["total"] for x in succ)), 3) if succ else None
        out.append({"id": pid, "args": pr["args"], "args_confirmed_in_log": applied, "success_rate": rate, "runs": runs})
        s.tl.scenario = None
    jdump(os.path.join(s.dir, "byedpi", "device_verify.json"), out)
    return out
