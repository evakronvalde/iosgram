"""Генератор отчёта для ИИ-разработчика приложения: факты, доказательства, указатели на код. Гипотезы помечены явно."""
import csv, glob, json, os, re, time
from .device import linreg_slope
from .session import jdump

CODE = {  # указатели на места в исходниках 34.7 (overlay/files/TMessagesProj/src/main/java/org/telegram/ui/iosgram/)
    "ws_start": "IosgramWsProxy.java: start (nativeStart/nativeStartMt около стр. 1817), buildConfig() ~1445, port() 1174",
    "dpi_port": "IosgramDpiBypass.java: ensureByeDpiPort() ~464 (порт выбирается случайно: pickFreeLoopbackPort), startByeDpiWithStrategy()",
    "notify": "IosgramWsProxy.notifyByeDpiPortChanged() - единственный канал передачи нового порта ByeDPI в Go-ядро (@worker_socks5)",
    "worker_dial": "build_wsproxy.sh -> worker_port80_iosgram.go: iosgramWorkerSocks5Addr, iosgramWorkerSocksSticky, dialWorkerTLSWithBypass()",
    "watchdog": "IosgramWsProxyWatchdog.java (WATCHDOG_RESTART)", "vpn_guard": "IosgramVpnProxyGuard.java (disable_proxy_on_vpn)",
}


def _load(p):
    try: return json.load(open(p, encoding="utf-8"))
    except Exception: return None


def find(findings, fid, sev, status, title, evidence, where=None, repro=None):
    findings.append({"id": fid, "severity": sev, "status": status, "title": title, "evidence": evidence, "code_pointers": where, "repro": repro})


def probe_sig(rec):
    if not rec: return None
    s = rec["probe_summary"] if "probe_summary" in rec else rec.get("probes", {}).get("summary")
    return s


def collect_obs(sess):
    obs = {}
    for f in sorted(glob.glob(os.path.join(sess.dir, "scenarios", "S*.json")) + glob.glob(os.path.join(sess.dir, "scenarios", "NET*.json")) + glob.glob(os.path.join(sess.dir, "scenarios", "QUICK*.json"))):
        d = _load(f)
        if d and "probes" in d: obs[d["name"]] = d
    return obs


def stage_table(obs):
    """Для каждой пробы: сколько раз OK и на какой стадии падала."""
    t = {}
    for o in obs.values():
        for grp in ("direct", "ws", "https", "via_app_ws_proxy", "via_byedpi"):
            for r in o["probes"].get(grp, []):
                if r.get("skipped"): continue
                e = t.setdefault((grp, r["name"]), {"ok": 0, "fail": 0, "stages": {}, "hint": None})
                if r["ok"]: e["ok"] += 1
                else:
                    e["fail"] += 1; k = "%s:%s" % (r["failed_stage"], next((s.get("err") for s in r["stages"] if not s["ok"]), "?"))
                    e["stages"][k] = e["stages"].get(k, 0) + 1; e["hint"] = e["hint"] or r.get("hint")
    return t


def analyse(sess, matrix, obs, extras):
    F = []
    # 1. Private DNS
    if sess.private_dns_ok is False:
        find(F, "F-DNS", "CRITICAL", "CONFIRMED", "Private DNS изменился во время диагностики", {"before": sess.private_dns0, "after": sess.private_dns1}, None, "Инструмент не содержит команд записи DNS - проверь действия вручную")
    # 2. падения
    ls = getattr(sess, "log_stats", {}) or {}
    if ls.get("fatal") or ls.get("anr") or ls.get("native_crash"):
        find(F, "F-CRASH", "HIGH", "CONFIRMED", "Обнаружены краши/ANR в logcat", {"fatal": ls.get("fatal"), "anr": ls.get("anr"), "native": ls.get("native_crash"), "examples": ls.get("crashes", [])[:5], "file": "logs/logcat_errors.txt"})
    acts = [e for e in sess.tl.events if e["kind"] == "action" and e.get("what") == "force-stop"]
    unexpected = []
    for e in sess.tl.events:
        if e["kind"] == "pid_changed" and e.get("old") and not any(0 <= e["t"] - a["t"] <= 40 for a in acts):
            unexpected.append(e)
    if unexpected:
        find(F, "F-RESTART", "HIGH", "CONFIRMED", "Процесс приложения завершался без команды инструмента (краш/убит системой)", {"events": unexpected[:6], "see": "logs/logcat_errors.txt, timeline.jsonl"}, None, "смотри строки logcat за ±10 с от t")
    wd = [e for e in getattr(sess, "app_events", []) if e["kind"] == "watchdog_restart"]
    if wd:
        find(F, "F-WATCHDOG", "MEDIUM", "CONFIRMED", "Сработал watchdog прокси (%d раз): ядро считало прокси нездоровым" % len(wd), {"examples": wd[:5]}, CODE["watchdog"])
    # 3. стадии сети
    tab = stage_table(obs)
    broken = {k: v for k, v in tab.items() if v["fail"] and not v["ok"]}
    flaky = {k: v for k, v in tab.items() if v["fail"] and v["ok"]}
    if broken:
        find(F, "F-NET-STAGES", "INFO", "CONFIRMED", "Пробы, не прошедшие ни разу (с указанием стадии)", {"%s/%s" % k: {"fails": v["stages"], "hint(гипотеза)": v["hint"]} for k, v in broken.items()})
    if flaky:
        find(F, "F-NET-FLAKY", "MEDIUM", "CONFIRMED", "Нестабильные пробы (иногда проходят, иногда нет)", {"%s/%s" % k: {"ok": v["ok"], "fail": v["fail"], "fails": v["stages"]} for k, v in flaky.items()})
    # 4. сравнение сценариев
    def sig(n): return probe_sig(obs.get(n))
    def ok_count(n, grp):
        o = obs.get(n); 
        if not o: return None
        a = o["probes"]["summary"].get(grp); return a["ok"] if a else None
    base = obs.get("S01_all_off"); ws = obs.get("S02_ws_only")
    if base and ws:
        d0 = ok_count("S01_all_off", "direct_dc_tcp"); w = ok_count("S02_ws_only", "via_app_ws_proxy")
        find(F, "F-WS-EFFECT", "INFO", "CONFIRMED" if w is not None else "NOT_MEASURED", "Эффект WS-прокси: MTProto-handshake напрямую vs через локальный прокси приложения",
             {"baseline_direct_dc_tcp_ok": d0, "via_app_ws_proxy_ok": w, "frontend": ws["probes"].get("ws_proxy_frontend_guess"),
              "note": "Если via_app_ws_proxy=None - не задан --mt-secret (для MTProto-фронтенда) или порт не найден."})
    a, b = obs.get("S04b_ws_then_byedpi_both"), obs.get("S05b_byedpi_then_ws_both")
    if a and b:
        sa, sb = a["probes"]["summary"], b["probes"]["summary"]
        diffs = {k: (sa.get(k), sb.get(k)) for k in ("via_app_ws_proxy", "via_byedpi", "ws", "direct_dc_tcp") if sa.get(k) != sb.get(k)}
        pa, pb = a["ports"] or {}, b["ports"] or {}
        pdiff = {k: (pa.get(k), pb.get(k)) for k in ("ws_proxy", "byedpi") if pa.get(k) != pb.get(k)}
        order = bool(diffs) or pa.get("ws_proxy") is None or pb.get("ws_proxy") is None or pa.get("byedpi") is None or pb.get("byedpi") is None
        find(F, "F-ORDER", "HIGH" if order else "INFO", "CONFIRMED" if order else "NOT_REPRODUCED",
             "Влияние порядка включения WS-прокси и ByeDPI: %s" % ("РАЗЛИЧИЕ НАБЛЮДАЕТСЯ" if order else "различий в этом прогоне нет (не доказывает отсутствие проблемы - повтори)"),
             {"WS_then_DPI": {"ports": pa, "summary": sa}, "DPI_then_WS": {"ports": pb, "summary": sb}, "result_diffs": diffs, "port_diffs(порт ByeDPI случаен, различие нормально)": pdiff},
             "%s; %s; %s" % (CODE["notify"], CODE["dpi_port"], CODE["worker_dial"]),
             "Повторить S04/S05 3 раза; смотреть logs/logcat_proxy.txt вокруг переключения: 'listening 127.0.0.1:', 'Worker TLS switched path', 'Policy changed'.")
    # 5. архитектурное свидетельство цепочки
    chain = []
    for sn in sess.snaps:
        dp = None
        ports = (obs.get(sn["label"].replace("probe:", "")) or {}).get("ports") or {}
        dp = ports.get("byedpi")
        if dp:
            n = sum(1 for c in sn["net"].get("connections", []) if c["remote"] in ("127.0.0.1", "::1") and c["rport"] == dp)
            chain.append({"snapshot": sn["label"], "byedpi_port": dp, "loopback_conns_to_byedpi_port": n})
    find(F, "F-CHAIN", "INFO", "CONFIRMED" if chain else "NOT_MEASURED", "Реальная схема трафика (не по переключателям): все компоненты в ОДНОМ процессе; ByeDPI получает трафик только если Go-ядро открывает соединения на его SOCKS5-порт",
         {"pids_seen": sorted({p for sn in sess.snaps for p in sn.get("pids", [])}), "loopback_connections_into_byedpi": chain[:8],
          "static_facts": "ByeDPI не стоит перед MTProto-потоком Telegram. Он используется (а) музыкой/веб-запросами IosgramHttp и (б) как SOCKS5-апстрим Go-ядра для маршрута Worker (@worker_socks5). См. docs/APP_ARCHITECTURE_FOR_AI.md"}, CODE["worker_dial"])
    # 6. производительность
    p = _load(os.path.join(sess.dir, "performance", "summary.json")) or {}
    rows = list(csv.DictReader(open(os.path.join(sess.dir, "performance", "perf_samples.csv"), encoding="utf-8"))) if os.path.exists(os.path.join(sess.dir, "performance", "perf_samples.csv")) else []
    def col(k): return [float(r[k]) for r in rows if r.get(k) not in ("", None)]
    temp, cpu, thr, pss = col("temp_c"), col("cpu_pct"), col("threads"), col("pss_kb")
    if temp and max(temp) >= 42: find(F, "F-TEMP", "MEDIUM", "CONFIRMED", "Температура батареи достигала %.1f C" % max(temp), {"max_c": max(temp), "start_c": temp[0]})
    if cpu and sum(cpu) / len(cpu) > 25: find(F, "F-CPU", "MEDIUM", "CONFIRMED", "Высокая средняя нагрузка CPU процесса: %.1f%% (от одного ядра)" % (sum(cpu) / len(cpu)), {"avg": round(sum(cpu) / len(cpu), 1), "max": max(cpu), "samples": len(cpu)})
    if len(thr) > 10 and thr[-1] > thr[0] * 1.5 + 10: find(F, "F-THREADS", "MEDIUM", "HYPOTHESIS", "Число потоков выросло: %d -> %d (возможна утечка потоков)" % (thr[0], thr[-1]), {"series_first_last": [thr[0], thr[-1]], "see": "snapshots/*.json -> threads.thread_name_counts"})
    st = _load(os.path.join(sess.dir, "performance", "stress.json"))
    if st and st.get("pss_slope_kb_per_cycle") is not None and st["pss_slope_kb_per_cycle"] > 500 and (st.get("pss_after_trim_kb") or 0) > (st.get("baseline_pss_kb") or 0) * 1.1:
        find(F, "F-LEAK", "HIGH", "HYPOTHESIS", "Подозрение на утечку памяти: PSS растёт на %.0f КБ/цикл и не падает после trim" % st["pss_slope_kb_per_cycle"], st, None, "Повторить stress 2-3 раза; сравнить native_heap_kb vs java_heap_kb по циклам")
    if st:
        slow = [r for r in st.get("restarts", []) if r.get("time_to_listener_s") is None]
        if slow: find(F, "F-RECOVERY", "HIGH", "CONFIRMED", "После принудительного перезапуска локальный прокси не поднялся сам (%d из %d)" % (len(slow), len(st["restarts"])), {"restarts": st["restarts"]}, CODE["ws_start"])
    for sid in ("S12", "S13"):
        m = (matrix or {}).get(sid)
        if m and m.get("auto_recovered") is False: find(F, "F-RECOVERY-" + sid, "HIGH", "CONFIRMED", "Нет автовосстановления после завершения процесса (%s)" % sid, m)
        if m and m.get("listener_set_consistent") is False: find(F, "F-PERSIST", "HIGH", "CONFIRMED", "Набор слушающих портов различается между перезапусками - настройки применяются нестабильно", m.get("runs"))
    if base and base.get("vpn_active") or any(o.get("vpn_active") for o in obs.values()):
        find(F, "F-VPN", "INFO", "CONFIRMED", "Во время замеров был активен VPN-интерфейс (результаты не отражают режим без VPN)", {"scenarios": [n for n, o in obs.items() if o.get("vpn_active")]})
    # расход батареи (дельта mAh по uid)
    b0, b1 = getattr(sess, "bat0", None), getattr(sess, "bat1", None)
    if b0 is not None and b1 is not None:
        find(F, "F-BATTERY", "INFO", "MEASURED", "Дельта оценки расхода батарей приложением (batterystats, mAh) за сеанс", {"start": b0, "end": b1, "delta_mah": round(b1 - b0, 2), "caveat": "оценка ОС, грубая; сравнивай только между прогонами одинаковой длины"})
    return F, tab, rows


def build_report(sess, matrix, extras=None):
    extras = extras or {}
    obs = collect_obs(sess)
    F, tab, rows = analyse(sess, matrix, obs, extras)
    sev_order = {"CRITICAL": 0, "HIGH": 1, "MEDIUM": 2, "INFO": 3}
    F.sort(key=lambda f: sev_order.get(f["severity"], 9))
    summary = {"run": os.path.basename(sess.dir), "device": sess.info, "private_dns_unchanged": sess.private_dns_ok, "findings": [{k: f[k] for k in ("id", "severity", "status", "title")} for f in F],
               "scenarios": {k: {"status": v.get("status")} for k, v in (matrix or {}).items()}, "limitations": sess.limitations, "redaction": sess.redactor.report(), "log_stats": {k: v for k, v in (getattr(sess, "log_stats", {}) or {}).items() if k != "crashes"}}
    jdump(os.path.join(sess.dir, "summary.json"), summary)
    jdump(os.path.join(sess.dir, "findings.json"), F)
    L = []
    w = L.append
    w("# Отчёт диагностики iOSgram (для ИИ-разработчика)\n")
    w("Запуск: `%s` | режим: `%s` | инструмент v%s | цель: %s\n" % (os.path.basename(sess.dir), sess.mode, __import__("diag").__version__, __import__("diag").TARGET_VERSION))
    w("## Как читать\n- Статусы: **CONFIRMED** - наблюдалось в данных; **HYPOTHESIS** - вывод по косвенным признакам, нужна проверка; **NOT_MEASURED** - не измерялось (причина в тексте); **NOT_REPRODUCED** - в этом прогоне не воспроизвелось.\n- «Разработано / проверено разработчиком / выполнено на устройстве»: все пробы ниже ВЫПОЛНЕНЫ на устройстве владельца, если не указано иное.\n- Точка наблюдения: пробы без `via=` идут **с ПК** (не Private DNS телефона). Пробы `via_app_ws_proxy` и `via_byedpi` идут через ЛОКАЛЬНЫЕ порты приложения (adb forward) и проверяют реальное прохождение через встроенные механизмы, но «входом» служит ПК, а не Telegram-клиент.\n- Сырые данные: `timeline.jsonl` (все события, epoch), `logs/`, `snapshots/`, `scenarios/`, `network/`, `performance/`.\n")
    d = sess.info
    w("## 1. Среда\n- Устройство: %s %s, Android %s (SDK %s), build %s\n- Пакет: `%s` (установлен: %s), ADB: %s, транспорт: %s\n- Разница часов ПК/телефона: %s с\n- Private DNS до: `%s` -> после: `%s` -> **%s**\n" % (
        d.get("manufacturer"), d.get("model"), d.get("android"), d.get("sdk"), d.get("build"), d.get("package"), d.get("installed"), d.get("adb_version"), d.get("adb_transport"), d.get("clock_offset_s"),
        sess.private_dns0, sess.private_dns1, {True: "НЕ ИЗМЕНИЛСЯ", False: "ИЗМЕНИЛСЯ (!)", None: "не проверен"}[sess.private_dns_ok]))
    w("## 2. Выводы (по важности)\n")
    if not F: w("Автоматических находок нет.\n")
    for f in F:
        w("### [%s] %s - %s\n- Статус: **%s**" % (f["id"], f["severity"], f["title"], f["status"]))
        w("- Доказательства: ```json\n%s\n```" % json.dumps(f["evidence"], ensure_ascii=False, indent=1, default=str)[:3500])
        if f.get("code_pointers"): w("- Где смотреть в коде: %s" % f["code_pointers"])
        if f.get("repro"): w("- Как воспроизвести/перепроверить: %s" % f["repro"])
        w("")
    w("## 3. Матрица сценариев\n| Сценарий | Статус | Порты (WS/ByeDPI) | Итог проб |\n|---|---|---|---|")
    for n, o in obs.items():
        s = o["probes"]["summary"]; p = o.get("ports") or {}
        brief = "; ".join("%s %s/%s" % (k, v["ok"], v["total"]) for k, v in s.items() if isinstance(v, dict) and v)
        w("| %s | ok | %s / %s | %s |" % (n, p.get("ws_proxy"), p.get("byedpi"), brief))
    for sid, m in (matrix or {}).items():
        if m.get("status") not in ("done",): w("| %s | **%s** | - | %s |" % (sid, m.get("status"), m.get("reason") or m.get("error") or ""))
    w("\n## 4. Стадии соединений (агрегат по всем замерам)\n| Группа | Проба | OK | FAIL | Где падает | Гипотеза |\n|---|---|---|---|---|---|")
    for (g, n), v in sorted(tab.items()):
        w("| %s | %s | %d | %d | %s | %s |" % (g, n, v["ok"], v["fail"], v["stages"] or "-", v["hint"] or "-"))
    w("\n## 5. Производительность\nСэмплов: %d (интервал ~3 с). Файл `performance/perf_samples.csv` (t, pid, cpu_pct, threads, rss_kb, pss_kb, temp_c, battery_pct)." % len(rows))
    def col(k): return [float(r[k]) for r in rows if r.get(k) not in ("", None)]
    for k, nm in (("cpu_pct", "CPU %"), ("rss_kb", "RSS КБ"), ("pss_kb", "PSS КБ"), ("threads", "потоки"), ("temp_c", "темп. C")):
        v = col(k)
        if v: w("- %s: avg %.1f, max %.1f, min %.1f (n=%d)" % (nm, sum(v) / len(v), max(v), min(v), len(v)))
    sd = _load(os.path.join(sess.dir, "performance", "stress.json"))
    if sd: w("- Стресс: PSS-наклон %s КБ/цикл; PSS после trim %s КБ (база %s). Метод: %s" % (sd.get("pss_slope_kb_per_cycle"), sd.get("pss_after_trim_kb"), sd.get("baseline_pss_kb"), sd.get("method")))
    ex = _load(os.path.join(sess.dir, "byedpi", "sweep_pc.json"))
    if ex:
        w("\n## 6. Подбор ByeDPI (ПК, оригинальный ciadpi)\nБаза без ByeDPI: %s\nПрофили: ```json\n%s\n```" % (ex["baseline"], json.dumps(ex.get("profiles"), ensure_ascii=False, indent=1)[:3000]))
    dv = _load(os.path.join(sess.dir, "byedpi", "device_verify.json"))
    if dv:
        w("\n## 7. Проверка пресетов на телефоне (встроенный движок)\n| Пресет | args подтверждён в логе | успех |\n|---|---|---|")
        for r in dv: w("| %s | %s | %s |" % (r["id"], r.get("args_confirmed_in_log"), r.get("success_rate", r.get("status"))))
    w("\n## 8. Не выполнено / ограничения\n" + ("\n".join("- " + x for x in sess.limitations) if sess.limitations else "- (явных ограничений не зафиксировано)") + "\n- Не проверялось по построению: содержимое переписок/медиа; прохождение трафика Telegram-клиента (UI) - только косвенно через локальные порты; влияние VPN (системные VPN не включались).\n- Подключение к GitHub: из среды разработки недоступно; результаты передаются архивом.\n")
    w("## 9. Маскирование\n```json\n%s\n```" % json.dumps(sess.redactor.report(), ensure_ascii=False, indent=1))
    open(os.path.join(sess.dir, "ai_report.md"), "w", encoding="utf-8").write("\n".join(L))
    return summary
