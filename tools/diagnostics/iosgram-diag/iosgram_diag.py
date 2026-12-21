#!/usr/bin/env python3
"""iosgram-diag: точка входа. Запуск: двойной щелчок по run_windows.bat (или python iosgram_diag.py)."""
import argparse, glob, hashlib, json, os, shutil, sys, time, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from diag import TARGET_PACKAGE, __version__
from diag.adb import Adb, find_adb, AdbError
from diag.session import Session, jdump
from diag import scenarios as sc, report as rep, byedpi_sweep as bd, netprobe as npb, github as gh

ROOT = os.path.dirname(os.path.abspath(__file__))
RESULTS = os.path.join(ROOT, "results")
STATE = os.path.join(ROOT, "state.json")


def load_state():
    try: return json.load(open(STATE, encoding="utf-8"))
    except Exception: return {}

def save_state(st): jdump(STATE, st)

def say(t=""): print(t, flush=True)


def ask(prompt, default=None):
    a = input(prompt + (" [%s]" % default if default else "") + ": ").strip()
    return a or (default or "")


ADB_HELP = """
ADB не найден. Нужен официальный набор Google «Platform Tools»:
  1) Открой в браузере: https://developer.android.com/tools/releases/platform-tools
  2) Нажми «Download SDK Platform-Tools for Windows» (файл platform-tools-latest-windows.zip), прими условия.
  3) Щёлкни по скачанному zip правой кнопкой -> «Извлечь всё...» и распакуй ПРЯМО В ЭТУ ПАПКУ (%s),
     чтобы получился путь  %s
  4) Запусти программу снова.
""" % (ROOT, os.path.join(ROOT, "platform-tools", "adb.exe"))

PAIR_HELP = """
Как включить отладку по Wi-Fi (телефон и ПК должны быть в ОДНОЙ сети Wi-Fi):
  1) Настройки -> Сведения о телефоне -> Сведения о ПО -> 7 раз нажми «Номер сборки» (режим разработчика).
  2) Настройки -> Параметры разработчика -> включи «Отладка по Wi-Fi».
  3) Нажми на ТЕКСТ «Отладка по Wi-Fi» (не на переключатель). Откроется экран с «IP-адрес и порт» (вид 192.168.1.15:37123).
  4) Если телефон ещё не сопряжён: нажми «Подключение устройства с помощью кода подключения» - появятся ДРУГОЙ IP:порт и 6-значный код.
"""


def setup_device(args, ui_log=say):
    path = find_adb(args.adb)
    if not path:
        say(ADB_HELP); return None
    adb = Adb(path)
    say("ADB: %s  (%s)" % (path, adb.version()))
    st = load_state()
    if args.connect: adb.connect(args.connect)
    elif st.get("last_endpoint"): adb.connect(st["last_endpoint"])
    for _ in range(3):
        devs = [d for d in adb.devices() if d["state"] == "device"]
        if devs: break
        bad = [d for d in adb.devices() if d["state"] != "device"]
        if bad and bad[0]["state"] == "unauthorized":
            say("Телефон просит разрешить отладку: на экране телефона нажми «Разрешить» (можно поставить «Всегда разрешать»)."); input("Enter, когда сделано...")
            continue
        say(PAIR_HELP)
        pr = ask("IP:порт для СОПРЯЖЕНИЯ (из шага 4; Enter - пропустить, если уже сопрягали)")
        if pr:
            code = ask("6-значный код")
            ok, msg = adb.pair(pr, code); say(("Сопряжено." if ok else "Не удалось: ") + ("" if ok else msg))
        ep = ask("Основной IP:порт из экрана «Отладка по Wi-Fi» (шаг 3)")
        if ep:
            ok, msg = adb.connect(ep); say(msg)
    devs = [d for d in adb.devices() if d["state"] == "device"]
    if not devs:
        say("Устройство не подключено. Проверь Wi-Fi (одна сеть), включённую «Отладку по Wi-Fi» и повтори."); return None
    if len(devs) > 1 and not adb.serial:
        for i, d in enumerate(devs): say("  %d) %s %s" % (i + 1, d["serial"], d["info"]))
        adb.serial = devs[int(ask("Номер устройства", "1")) - 1]["serial"]
    adb.serial = adb.serial or devs[0]["serial"]
    if ":" in adb.serial:
        adb.last_endpoint = adb.serial; st["last_endpoint"] = adb.serial; save_state(st)
    return adb


def check_device(adb, pkg):
    from diag.device import Device
    d = Device(adb, pkg); info = d.device_info()
    say("\nУстройство: %s %s | Android %s (SDK %s) | %s" % (info["manufacturer"], info["model"], info["android"], info["sdk"], info["build"]))
    if "A556" not in (info["model"] or "").upper(): say("  Замечание: ожидался Galaxy A55 (SM-A556E), подключено другое устройство - тесты всё равно выполнятся.")
    if not info["installed"]:
        say("Приложение %s НЕ установлено. Установи APK iOSgram (релиз 34.7) на телефон и запусти программу снова." % pkg); return None
    vn = __import__("re").search(r"versionName=(\S+)", info["package_dump"])
    say("Приложение: %s, версия %s" % (pkg, vn.group(1) if vn else "?"))
    if vn and not vn.group(1).startswith("34.7"): say("  ВНИМАНИЕ: тесты написаны под 34.7; установлена %s - часть выводов может не совпасть с кодом." % vn.group(1))
    pd = d.private_dns(); say("Private DNS (только чтение): mode=%s specifier=%s" % (pd["mode"], pd["specifier"] or "-"))
    if not os.path.exists(os.path.join(ROOT, "state_baseline_private_dns.json")): jdump(os.path.join(ROOT, "state_baseline_private_dns.json"), pd)
    return info


def package_results(sess):
    man = {}
    for dp, _, fs in os.walk(sess.dir):
        for f in fs:
            p = os.path.join(dp, f); man[os.path.relpath(p, sess.dir)] = {"bytes": os.path.getsize(p), "sha256": hashlib.sha256(open(p, "rb").read()).hexdigest()}
    jdump(os.path.join(sess.dir, "MANIFEST.json"), man)
    zp = sess.dir + ".zip"
    with zipfile.ZipFile(zp, "w", zipfile.ZIP_DEFLATED) as z:
        for dp, _, fs in os.walk(sess.dir):
            for f in fs: z.write(os.path.join(dp, f), os.path.join(os.path.basename(sess.dir), os.path.relpath(os.path.join(dp, f), sess.dir)))
    return zp


def declare_initial_state():
    st = load_state()
    say("\nЧтобы вернуть всё как было, запомню текущие переключатели в приложении.")
    st["initial_ws"] = ask("WS-прокси сейчас включён? (да/нет)", "нет"); st["initial_dpi"] = ask("ByeDPI режим сейчас: Авто/Выкл", "Выкл")
    save_state(st)


def finish_notice():
    st = load_state()
    if st.get("initial_ws") is not None:
        say("\nВЕРНИ ПЕРЕКЛЮЧАТЕЛИ КАК БЫЛО: WS-прокси = %s, ByeDPI = %s. Private DNS программа не трогала." % (st["initial_ws"], st["initial_dpi"]))


def run_mode(mode, args):
    adb = setup_device(args)
    if not adb: return 2
    if not check_device(adb, args.pkg): return 2
    ui = sc.UI(auto_yes=args.yes, log=say)
    if mode in ("matrix", "full") and not args.yes: declare_initial_state()
    sess = Session(adb, args.pkg, RESULTS, mode, redact=not args.no_redact, mt_secret=args.mt_secret, ws_port=args.ws_port, log=say)
    say("\nПапка результатов: %s" % sess.dir)
    sess.start()
    matrix = None; extras = {}
    try:
        if mode == "quick":
            say("Быстрая диагностика: ~3-4 минуты. Приложение должно быть запущено; WS-прокси/ByeDPI - в том состоянии, которое хочешь проверить.")
            sess.observe("QUICK_now", settle=2, full=False)
            say("Сбор метрик %d с (можно пользоваться приложением как обычно)..." % args.duration); time.sleep(args.duration)
            sess.observe("QUICK_after", settle=1, full=False)
        elif mode == "net":
            for i in range(args.repeats):
                say("Сетевая диагностика, проход %d/%d..." % (i + 1, args.repeats)); sess.observe("NET_full_%d" % (i + 1), settle=2, full=True); time.sleep(3)
        elif mode == "perf":
            say("Замер производительности %d с. Пользуйся приложением активно (листай чаты, открывай профиль, музыку)." % args.duration)
            sess.dev.adb.shell("dumpsys gfxinfo %s reset" % args.pkg, timeout=10)
            time.sleep(args.duration); jdump(os.path.join(sess.dir, "performance", "gfxinfo.json"), sess.dev.gfxinfo())
            sess.observe("NET_after_perf", settle=1)
            if not args.yes or True: extras["stress"] = sc.stress_cycles(sess, ui, cycles=args.repeats * 3)
        elif mode == "matrix":
            matrix = sc.run_matrix(sess, ui, which=args.only.split(",") if args.only else None)
        elif mode == "full":
            matrix = sc.run_matrix(sess, ui, which=args.only.split(",") if args.only else None)
            sess.observe("NET_full_final", settle=2, full=True)
            extras["stress"] = sc.stress_cycles(sess, ui, cycles=10)
            extras["perfetto"] = sc.perfetto_trace(sess, 30); jdump(os.path.join(sess.dir, "traces", "perfetto_result.json"), extras["perfetto"])
        elif mode == "byedpi":
            if not args.ciadpi or not os.path.exists(args.ciadpi):
                say("Для подбора на ПК нужен ciadpi.exe (оригинальный ByeDPI): https://github.com/hufrea/byedpi/releases -> файл byedpi-*-x86_64-w64.zip (или аналогичный для Windows) -> распакуй, укажи путь: --ciadpi C:\\путь\\ciadpi.exe")
                say("Продолжаю только проверкой на телефоне (по вашему выбору пресетов).")
                ids = [p["id"] for p in bd.PRESETS[:3]]
            else:
                res = bd.sweep_pc(args.ciadpi, sess.dir, repeats=args.repeats, log=say); extras["sweep"] = res
                prof = res.get("profiles", {}); ids = []
                for k in ("stability", "speed", "balanced"):
                    if isinstance(prof.get(k), dict) and prof[k]["id"] not in ids: ids.append(prof[k]["id"])
                ids = ids or [p["id"] for p in bd.PRESETS[:3]]
            if ui.ask("Проверить кандидатов (%s) на ТЕЛЕФОНЕ внутри приложения? Потребуется выбирать пресет в приложении." % ", ".join(ids)) != "skip":
                extras["device_verify"] = bd.device_verify(sess, ui, ids, repeats=3, log=say)
        elif mode == "wifi":
            if not adb.is_usb(): say("Этот режим требует ADB по USB: подключи телефон кабелем, на телефоне разреши отладку по USB, закрой программу и запусти снова с --connect не указывая Wi-Fi. (Wi-Fi-отладку на время режима лучше выключить.)"); sess.limitations.append("режим wifi не выполнен: нет USB")
            else: matrix = sc.run_matrix(sess, ui, which=["S10"])
        elif mode == "perfetto":
            say("Трасса Perfetto %d с. Пользуйся приложением." % args.duration); extras["perfetto"] = sc.perfetto_trace(sess, args.duration); jdump(os.path.join(sess.dir, "traces", "perfetto_result.json"), extras["perfetto"]); say(json.dumps(extras["perfetto"], ensure_ascii=False))
    except KeyboardInterrupt:
        sess.limitations.append("прервано пользователем (Ctrl+C)"); say("\nПрервано пользователем - сохраняю то, что собрано.")
    except Exception as e:
        sess.limitations.append("аварийное завершение режима %s: %s: %s" % (mode, type(e).__name__, e)); say("Ошибка: %s - сохраняю собранное." % e)
    finally:
        sess.stop()
        rep.build_report(sess, matrix, extras)
        zp = package_results(sess)
    say("\nГотово.\n  Отчёт: %s\n  Архив для отправки ИИ: %s\n  Private DNS: %s" % (os.path.join(sess.dir, "ai_report.md"), zp, {True: "не изменился", False: "ИЗМЕНИЛСЯ!", None: "не проверен"}[sess.private_dns_ok]))
    finish_notice()
    if not args.no_upload and not args.yes:
        if ask("\nЗагрузить результаты в GitHub (%s, ветка %s)? да/нет" % (args.repo, args.branch), "да").lower().startswith(("д", "y")): do_upload(args, sess.dir)
    return 0


def do_upload(args, run_dir):
    """Загрузка папки запуска в приватный репозиторий (ветка diag). Ничего не делает с main."""
    say("\n=== Загрузка в GitHub: %s, ветка %s ===" % (args.repo, args.branch))
    try:
        res = gh.full_upload(args.repo, args.branch, run_dir, ROOT, os.path.join(ROOT, "gh_repo"), log=say)
    except gh.UploadError as e:
        say("\nЗагрузка НЕ выполнена: %s\nРезультаты целы локально: %s (можно повторить позже: пункт меню 10)." % (e, run_dir)); return False
    except Exception as e:
        say("\nЗагрузка прервалась: %s: %s\nРезультаты целы локально: %s" % (type(e).__name__, e, run_dir)); return False
    say("\nЗагружено и проверено (содержимое прочитано обратно, SHA-256 совпал).\n  Папка:  %s\n  Коммит: %s\n  Отчёт:  %s" % (res["dir_url"], res["commit_url"], res["report_raw"]))
    if res.get("split_files"): say("  Большие файлы разрезаны на части: %s (инструкция склейки лежит рядом, *.SPLIT.json)" % res["split_files"])
    if res.get("extra_redactions_before_upload"): say("  Перед отправкой дополнительно скрыто: %s" % res["extra_redactions_before_upload"])
    say("\nСкажи ИИ: «результаты в %s, ветка %s, папка diagnostics/runs/%s»" % (args.repo, args.branch, os.path.basename(run_dir)))
    return True


def latest_run():
    runs = sorted(d for d in glob.glob(os.path.join(RESULTS, "*")) if os.path.isdir(d)); return runs[-1] if runs else None


def cmd_compare(args):
    runs = sorted(d for d in glob.glob(os.path.join(RESULTS, "*")) if os.path.isdir(d))
    if args.compare: a, b = args.compare
    else:
        if len(runs) < 2: say("Нужно минимум два запуска в папке results."); return 1
        a, b = runs[-2], runs[-1]
    out = []
    for n, d in (("A", a), ("B", b)):
        s = json.load(open(os.path.join(d, "summary.json"), encoding="utf-8")); out.append(s)
    fa = {f["id"]: f for f in out[0]["findings"]}; fb = {f["id"]: f for f in out[1]["findings"]}
    say("A: %s\nB: %s" % (os.path.basename(a), os.path.basename(b)))
    say("Только в A: %s" % sorted(set(fa) - set(fb))); say("Только в B: %s" % sorted(set(fb) - set(fa)))
    sa = {os.path.basename(p)[:-5]: json.load(open(p, encoding="utf-8")) for p in glob.glob(os.path.join(a, "scenarios", "S*.json"))}
    sb = {os.path.basename(p)[:-5]: json.load(open(p, encoding="utf-8")) for p in glob.glob(os.path.join(b, "scenarios", "S*.json"))}
    for k in sorted(set(sa) & set(sb)):
        x, y = sa[k]["probes"]["summary"], sb[k]["probes"]["summary"]
        if x != y: say("  Различие в %s:\n    A: %s\n    B: %s" % (k, x, y))
    return 0


def cmd_restore(args):
    say("Что делает этот инструмент: он НИЧЕГО не меняет в настройках телефона (Private DNS, DNS, Wi-Fi, VPN, настройки приложения). Единственные «следы»: adb forward и перезапуск процесса приложения.")
    path = find_adb(args.adb)
    if not path: say(ADB_HELP); return 2
    adb = Adb(path); st = load_state()
    if st.get("last_endpoint"): adb.connect(st["last_endpoint"])
    rc, out, _ = adb.run(["forward", "--list"], with_serial=False)
    ours = [l.split()[1] for l in out.splitlines() if len(l.split()) >= 2 and l.split()[1].startswith("tcp:4") ]
    for l in ours: adb.run(["forward", "--remove", l], with_serial=False)
    say("Снято наших adb forward: %d" % len(ours))
    base = None
    try: base = json.load(open(os.path.join(ROOT, "state_baseline_private_dns.json"), encoding="utf-8"))
    except Exception: pass
    devs = [d for d in adb.devices() if d["state"] == "device"]
    if devs and base:
        adb.serial = devs[0]["serial"]
        from diag.device import Device
        now = Device(adb, args.pkg).private_dns()
        say("Private DNS сохранён при первом запуске: %s\nСейчас: %s\nРезультат: %s" % (base, now, "СОВПАДАЕТ" if base == now else "ОТЛИЧАЕТСЯ - вероятно, ты менял его сама; программа его не меняла"))
    finish_notice(); return 0


def cmd_selftest(args):
    from diag import selftest
    return selftest.run()


MENU = """
==================  iOSgram diag v%s  ==================
 1  Быстрая диагностика (~4 мин)
 2  Полная диагностика (матрица WS-прокси + ByeDPI, стресс, Perfetto; ~30-40 мин)
 3  Только сеть (стадии DNS/TCP/TLS/WS/MTProto)
 4  Только производительность, память, батарея, температура
 5  Только матрица совместной работы WS-прокси + ByeDPI
 6  Подбор стратегий ByeDPI
 7  Трасса Perfetto
 8  Сравнить два последних запуска
 9  Проверка/восстановление (Private DNS, adb forward)
 0  Выход
"""
CHOICES = {"1": "quick", "2": "full", "3": "net", "4": "perf", "5": "matrix", "6": "byedpi", "7": "perfetto", "11": "wifi"}


def main():
    ap = argparse.ArgumentParser(description="Диагностика iOSgram 34.7")
    ap.add_argument("--mode", choices=list(CHOICES.values()) + ["compare", "restore", "selftest", "upload", "gh-test"])
    ap.add_argument("--pkg", default=TARGET_PACKAGE); ap.add_argument("--adb"); ap.add_argument("--connect", help="ip:port для adb connect")
    ap.add_argument("--mt-secret", help="секрет MTProto-прокси из приложения (32 hex или dd+32 hex) - для проверки через локальный прокси")
    ap.add_argument("--ws-port", type=int, help="локальный порт WS-прокси (по умолчанию 1080/автоопределение)")
    ap.add_argument("--duration", type=int, default=60); ap.add_argument("--repeats", type=int, default=3)
    ap.add_argument("--ciadpi", help="путь к ciadpi.exe (оригинальный ByeDPI) для подбора на ПК")
    ap.add_argument("--only", help="список сценариев, например S04,S05"); ap.add_argument("--compare", nargs=2, metavar=("A", "B"))
    ap.add_argument("--repo", default="evakronvalde/iosgram"); ap.add_argument("--branch", default="diag")
    ap.add_argument("--no-upload", action="store_true", help="не предлагать загрузку в GitHub"); ap.add_argument("--run-dir", help="папка запуска для --mode upload (по умолчанию последняя)")
    ap.add_argument("--no-redact", action="store_true"); ap.add_argument("--yes", action="store_true", help="без вопросов (для автотестов)")
    args = ap.parse_args()
    os.makedirs(RESULTS, exist_ok=True)
    if args.mode == "selftest": return cmd_selftest(args)
    if args.mode == "compare": return cmd_compare(args)
    if args.mode == "restore": return cmd_restore(args)
    if args.mode == "upload":
        d = args.run_dir or latest_run()
        if not d: say("В папке results нет запусков."); return 1
        return 0 if do_upload(args, d) else 1
    if args.mode == "gh-test":
        try:
            u = gh.Uploader(args.repo, args.branch, os.path.join(ROOT, "gh_repo")); u.ensure_tools(); u.ensure_auth(); u.check_repo(); u.prepare_clone(); u.safe_test(); return 0
        except gh.UploadError as e: say("Не получилось: %s" % e); return 1
    if args.mode: return run_mode(args.mode, args)
    while True:
        print(MENU % __version__); c = input("Выбери номер: ").strip()
        if c == "0": return 0
        if c == "8": cmd_compare(args); continue
        if c == "9": cmd_restore(args); continue
        if c == "10":
            d = latest_run(); do_upload(args, d) if d else say("Запусков пока нет."); input("\nEnter - в меню..."); continue
        if c in CHOICES:
            if c in ("1", "4", "7") and not args.mt_secret: pass
            if c in ("2", "3", "5", "1"):
                if not args.mt_secret:
                    s = input("Секрет MTProto-прокси из приложения (Настройки -> Данные -> Прокси -> твой 127.0.0.1 -> секрет). Enter - пропустить: ").strip()
                    args.mt_secret = s or None
            run_mode(CHOICES[c], args); input("\nEnter - в меню...")


if __name__ == "__main__":
    sys.exit(main() or 0)
