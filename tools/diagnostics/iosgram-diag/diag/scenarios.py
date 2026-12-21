"""Сценарии. Автоматически выполняется всё, что можно сделать через ADB без правок приложения
(фон/возврат, принудительный перезапуск, замеры). Переключатели внутри приложения нажимает человек:
у приложения нет ADB-интерфейса управления, а root/правка приложения запрещены условиями задачи."""
import json, os, subprocess, time
from .device import linreg_slope
from .session import jdump

WS_PATH = "iOSgram -> Настройки iOSgram -> «Сеть и прокси» -> «WS-прокси» (верхний переключатель «WS-прокси»)"
DPI_PATH = "iOSgram -> строка «Обход блокировок (ByeDPI)» (в Настройках iOSgram / Источниках музыки). Режим «Авто» = включён, «Выкл.» = выключен"


class UI:
    def __init__(self, auto_yes=False, log=print):
        self.auto_yes, self.log = auto_yes, log

    def ask(self, text, allow_skip=True):
        self.log("\n" + "-" * 70 + "\n" + text)
        if self.auto_yes:
            return "ok"
        hint = "  [Enter - сделано%s]: " % (", s - пропустить этот сценарий" if allow_skip else "")
        a = input(hint).strip().lower()
        return "skip" if a in ("s", "ы", "skip", "п") else "ok"


# ---------- автоматические действия ----------
def home(s): s.adb.shell("input keyevent KEYCODE_HOME", timeout=8); s.tl.event("action", what="HOME")
def launch(s): s.adb.shell("monkey -p %s -c android.intent.category.LAUNCHER 1 2>&1 | tail -1" % s.pkg, timeout=20); s.tl.event("action", what="launch")
def force_stop(s):
    s.log_change("состояние процесса", "запущен", "остановлен (am force-stop)", "сценарий", "запускается снова командой launch; настройки приложения не затрагиваются")
    s.adb.shell("am force-stop %s" % s.pkg, timeout=15); s.tl.event("action", what="force-stop")


def wait_listeners(s, timeout=25, want_any=True):
    t0 = time.time()
    while time.time() - t0 < timeout:
        snap = s.dev.listeners_and_conns()
        if snap["listeners"]:
            return round(time.time() - t0, 1), snap
        time.sleep(1.0)
    return None, None


def wait_pid(s, timeout=20):
    t0 = time.time()
    while time.time() - t0 < timeout:
        p = s.dev.pids()
        if p: return round(time.time() - t0, 1), p
        time.sleep(0.7)
    return None, []


def facts_of(rec):
    p = rec["ports"] or {}
    return {"pids": rec["pids"], "ws_port": p.get("ws_proxy"), "byedpi_port": p.get("byedpi"), "all_ports": p.get("all_listen_ports"),
            "probe_summary": rec["probes"]["summary"], "vpn_active": rec["vpn_active"], "conn_summary": rec["conn_summary"]}


# ---------- матрица ----------
def run_matrix(s, ui, which=None, full_probes=False):
    results = {}
    def obs(name, settle=4): return facts_of(s.observe(name, settle=settle, full=full_probes))
    def guard(sid, title, fn):
        if which and sid not in which: return
        if not which and sid == "S10": return   # S10 (Wi-Fi) - отдельный режим по USB, чтобы не портить замеры батареи
        s.tl.scenario = sid
        s.tl.event("scenario_start", title=title)
        s.log("\n=== %s: %s ===" % (sid, title))
        try:
            r = fn()
            results[sid] = {"title": title, "status": r.get("status", "done") if isinstance(r, dict) else "done", **(r if isinstance(r, dict) else {})}
        except Exception as e:
            results[sid] = {"title": title, "status": "error", "error": "%s: %s" % (type(e).__name__, e)}
            s.tl.event("scenario_error", error=str(e)[:200])
        s.tl.event("scenario_end", status=results[sid]["status"]); s.tl.scenario = None
        jdump(os.path.join(s.dir, "scenarios", "_matrix.json"), results)

    def need(text):
        return ui.ask(text) == "skip"

    # 1
    def s01():
        if need("Выключи ОБА механизма:\n  1) %s -> выключи.\n  2) %s -> поставь «Выкл.».\nУбедись, что системный VPN не включён (значок ключа в строке состояния)." % (WS_PATH, DPI_PATH)): return {"status": "skipped_by_user"}
        return {"state": obs("S01_all_off")}
    guard("S01", "Все механизмы выключены (baseline)", s01)

    def s02():
        if need("Включи ТОЛЬКО WS-прокси: %s. ByeDPI оставь выключенным." % WS_PATH): return {"status": "skipped_by_user"}
        wait_listeners(s); return {"state": obs("S02_ws_only")}
    guard("S02", "Только WS-прокси", s02)

    def s03():
        if need("Выключи WS-прокси, затем включи ТОЛЬКО ByeDPI (%s).\nЕсли порт ByeDPI не появится - на экране ByeDPI нажми «Перезапустить»." % DPI_PATH): return {"status": "skipped_by_user"}
        wait_listeners(s); return {"state": obs("S03_byedpi_only")}
    guard("S03", "Только ByeDPI", s03)

    def s04():
        if need("Выключи оба. Потом включи СНАЧАЛА WS-прокси, подожди 5 секунд, ПОТОМ включи ByeDPI."): return {"status": "skipped_by_user"}
        s.tl.event("action", what="ws_on_first"); wait_listeners(s, 15); a = obs("S04a_ws_then_byedpi_ws_up")
        ui.ask("Теперь включи ByeDPI (%s)." % DPI_PATH, allow_skip=False); s.tl.event("action", what="byedpi_on_second")
        return {"after_ws": a, "after_both": obs("S04b_ws_then_byedpi_both")}
    guard("S04", "WS-прокси, затем ByeDPI", s04)

    def s05():
        if need("Выключи оба. Потом включи СНАЧАЛА ByeDPI, подожди 5 секунд, ПОТОМ включи WS-прокси."): return {"status": "skipped_by_user"}
        s.tl.event("action", what="byedpi_on_first"); wait_listeners(s, 15); a = obs("S05a_byedpi_then_ws_dpi_up")
        ui.ask("Теперь включи WS-прокси.", allow_skip=False); s.tl.event("action", what="ws_on_second")
        return {"after_dpi": a, "after_both": obs("S05b_byedpi_then_ws_both")}
    guard("S05", "ByeDPI, затем WS-прокси", s05)

    def s06():
        if need("Выключи оба. Потом включи WS-прокси и ByeDPI КАК МОЖНО БЫСТРЕЕ ПОДРЯД (одно за другим, без пауз)."): return {"status": "skipped_by_user"}
        s.tl.event("action", what="both_on_fast"); wait_listeners(s, 20); return {"state": obs("S06_simultaneous")}
    guard("S06", "Почти одновременный запуск", s06)

    def s07():
        if need("Включи ОБА. Затем выключи ТОЛЬКО WS-прокси (ByeDPI не трогай)."): return {"status": "skipped_by_user"}
        a = obs("S07a_ws_off_dpi_on")
        ui.ask("Включи WS-прокси обратно. Затем выключи ТОЛЬКО ByeDPI.", allow_skip=False)
        return {"ws_off": a, "dpi_off": obs("S07b_dpi_off_ws_on")}
    guard("S07", "Выключение одного при работающем втором", s07)

    def s08():
        if need("Включи ОБА. Затем «перезапусти» ТОЛЬКО WS-прокси (выключи и сразу включи). ByeDPI не трогай."): return {"status": "skipped_by_user"}
        a = obs("S08a_ws_restart")
        ui.ask("Теперь перезапусти ТОЛЬКО ByeDPI (кнопка «Перезапустить» на его экране, либо выкл/вкл). WS-прокси не трогай.", allow_skip=False)
        return {"ws_restart": a, "dpi_restart": obs("S08b_dpi_restart")}
    guard("S08", "Перезапуск одного при работающем втором", s08)

    def s09():
        if need("Выключи ОБА, подожди 3 секунды, включи ОБА снова."): return {"status": "skipped_by_user"}
        a = obs("S09a_both_off_check") if False else None
        wait_listeners(s, 20); return {"state": obs("S09_both_restart")}
    guard("S09", "Оба остановлены и запущены повторно", s09)

    def s10():
        if not s.adb.is_usb():
            return {"status": "skipped", "reason": "Выключение Wi-Fi рвёт ADB по Wi-Fi. Запусти отдельный режим «Wi-Fi (по USB)» с кабелем - основные замеры (батарея) при этом остаются по Wi-Fi."}
        if need("Оба механизма включены? Сейчас инструмент выключит Wi-Fi на 8 секунд и включит снова (ADB идёт по USB)."): return {"status": "skipped_by_user"}
        before = obs("S10a_before_wifi_cycle")
        s.adb.allow_wifi_toggle = True
        s.log_change("Wi-Fi", "включён", "выключен на 8 с (svc wifi)", "сценарий S10", "включается этим же сценарием; если сорвалось - включи Wi-Fi вручную")
        try:
            s.adb.shell("svc wifi disable", timeout=10); s.tl.event("action", what="wifi_off"); time.sleep(8)
            s.adb.shell("svc wifi enable", timeout=10); s.tl.event("action", what="wifi_on")
        finally:
            s.adb.allow_wifi_toggle = False
        time.sleep(12); s.adb.ensure(3)
        return {"before": before, "after": obs("S10b_after_wifi_cycle", settle=6)}
    guard("S10", "Отключение и подключение Wi-Fi", s10)

    def s11():
        if need("Оба механизма включены? Сейчас приложение уйдёт в фон на 20 секунд и вернётся."): return {"status": "skipped_by_user"}
        a = obs("S11a_before_background"); home(s); s.tl.event("action", what="background_20s"); time.sleep(20)
        b = obs("S11b_in_background", settle=0); launch(s); time.sleep(4)
        return {"before": a, "in_background": b, "after_return": obs("S11c_after_return")}
    guard("S11", "Фон и возврат", s11)

    def s12():
        if need("Оба механизма включены? Сейчас инструмент принудительно остановит процесс приложения и запустит его снова (am force-stop). Данные не удаляются."): return {"status": "skipped_by_user"}
        a = obs("S12a_before_kill"); force_stop(s); time.sleep(3)
        launch(s); tp, pids = wait_pid(s); tl_, _ = wait_listeners(s, 40)
        return {"before": a, "time_to_pid_s": tp, "time_to_listener_s": tl_, "auto_recovered": tl_ is not None, "after": obs("S12b_after_kill_recovery", settle=5)}
    guard("S12", "Восстановление после завершения процесса", s12)

    def s13():
        if need("Сейчас приложение будет перезапущено 3 раза подряд (force-stop + запуск) для проверки сохранения настроек. Данные не удаляются."): return {"status": "skipped_by_user"}
        runs = []
        for i in range(3):
            force_stop(s); time.sleep(3); launch(s); tl_, snap = wait_listeners(s, 40)
            runs.append({"i": i + 1, "time_to_listener_s": tl_, "ports": sorted({l["lport"] for l in (snap or {}).get("listeners", [])})})
            time.sleep(3)
        same = len({tuple(r["ports"]) for r in runs}) == 1
        return {"runs": runs, "listener_set_consistent": same, "after": obs("S13_after_restarts")}
    guard("S13", "Перезапуск самого приложения", s13)

    jdump(os.path.join(s.dir, "scenarios", "_matrix.json"), results)
    return results


# ---------- стресс ----------
def stress_cycles(s, ui, cycles=10, pause=3.0, restarts=3):
    """Фон/возврат N раз + принудительные перезапуски. Рост памяти оценивается по тренду PSS и после trim-memory."""
    s.tl.scenario = "STRESS"; xs, ys, rows = [], [], []
    base = s.dev.meminfo(); t0 = time.time()
    for i in range(cycles):
        home(s); time.sleep(pause); launch(s); time.sleep(pause)
        m = s.dev.meminfo()
        rows.append({"cycle": i + 1, "pss_kb": m.get("pss_kb"), "native_kb": m.get("native_heap_kb"), "java_kb": m.get("java_heap_kb"),
                     "threads": (s.dev.threads(s.dev.pids()[0])["thread_total"] if s.dev.pids() else None), "views": m.get("views"), "activities": m.get("activities")})
        if m.get("pss_kb"): xs.append(i); ys.append(m["pss_kb"])
    slope = linreg_slope(xs, ys)
    s.adb.shell("am send-trim-memory %s MODERATE" % s.pkg, timeout=10); time.sleep(5)
    after_trim = s.dev.meminfo()
    rec = []
    for i in range(restarts):
        force_stop(s); time.sleep(pause); launch(s); tp, _ = wait_pid(s); tl_, _ = wait_listeners(s, 30)
        rec.append({"i": i + 1, "time_to_pid_s": tp, "time_to_listener_s": tl_}); time.sleep(pause)
    res = {"bg_fg_cycles": rows, "baseline_pss_kb": base.get("pss_kb"), "pss_slope_kb_per_cycle": round(slope, 1) if slope is not None else None,
           "pss_after_trim_kb": after_trim.get("pss_kb"), "restarts": rec, "duration_s": round(time.time() - t0, 1),
           "method": "Тренд PSS по линейной регрессии на %d циклах + падение PSS после am send-trim-memory. Один прогон - не доказательство утечки." % cycles,
           "interpretation_hint": "slope > ~500 КБ/цикл И PSS не падает после trim -> подозрение на утечку (гипотеза, требует повтора); падение после trim -> кэш."}
    jdump(os.path.join(s.dir, "performance", "stress.json"), res); s.tl.scenario = None
    return res


# ---------- Perfetto ----------
PERFETTO_CFG = """buffers: { size_kb: 65536 fill_policy: RING_BUFFER }
buffers: { size_kb: 8192 fill_policy: RING_BUFFER }
data_sources: { config { name: "linux.process_stats" target_buffer: 1 process_stats_config { scan_all_processes_on_start: true proc_stats_poll_ms: 1000 } } }
data_sources: { config { name: "linux.ftrace" ftrace_config {
  ftrace_events: "sched/sched_switch" ftrace_events: "sched/sched_wakeup" ftrace_events: "sched/sched_process_exit"
  ftrace_events: "power/cpu_frequency" ftrace_events: "power/suspend_resume" ftrace_events: "block/block_rq_issue" ftrace_events: "block/block_rq_complete"
  ftrace_events: "task/task_newtask" ftrace_events: "task/task_rename"
  atrace_categories: "view" atrace_categories: "am" atrace_categories: "wm" atrace_categories: "binder_driver" atrace_categories: "network" atrace_categories: "dalvik"
  atrace_apps: "%s" } } }
duration_ms: %d
"""

def perfetto_trace(s, seconds=30):
    dev_path = "/data/misc/perfetto-traces/iosgram_diag.pftrace"
    cfg = PERFETTO_CFG % (s.pkg, seconds * 1000)
    s.tl.event("perfetto_start", seconds=seconds)
    try:
        p = subprocess.run(s.adb._base() + ["shell", "perfetto -c - --txt -o %s" % dev_path], input=cfg, capture_output=True, encoding="utf-8", errors="replace", timeout=seconds + 40)
        log = (p.stdout + p.stderr)[-600:]
    except Exception as e:
        return {"ok": False, "error": str(e)}
    local = os.path.join(s.dir, "traces", "iosgram_diag.pftrace")
    ok, msg = s.adb.pull(dev_path, local, timeout=180)
    if ok: s.adb.shell("rm -f %s" % dev_path, timeout=10)
    return {"ok": ok, "file": "traces/iosgram_diag.pftrace" if ok else None, "log": log, "pull": msg[:200],
            "how_to_open": "Открой https://ui.perfetto.dev и перетащи файл (анализ локальный, файл никуда не отправляется)."}
