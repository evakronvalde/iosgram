"""Командная строка и мастер настройки.

Запуск (из каталога tools/diagnostics):
    python -m iosgram_diag.cli            # мастер настройки (простой путь для пользователя)
    python -m iosgram_diag.cli doctor     # проверить среду
    python -m iosgram_diag.cli run        # полный прогон
    python -m iosgram_diag.cli gui        # графический интерфейс

Команды не требуют прав администратора и ничего не меняют в системе, кроме временного
включения/выключения механизмов приложения, которое затем восстанавливается.
"""

from __future__ import annotations

import argparse
import json
import os
import sys
from pathlib import Path
from typing import Any

from . import version as V
from .config import PROFILES, Settings, find_adb_candidates, load_settings
from .errors import EnvProblem, SafeStop, UserAbort
from .interaction import ConsoleInteraction, HeadlessInteraction
from .log import Logger, ensure_utf8_console

CONSENT_KEYS = ("wifi_cycle", "airplane", "reboot", "settings_write", "app_permissions")


# ---------------------------------------------------------------------------
# вспомогательное
# ---------------------------------------------------------------------------
def _banner() -> None:
    print("=" * 74)
    print(f"  {V.SUITE_NAME} {V.SUITE_VERSION} — {V.SUITE_STAGE}")
    print(f"  исследование: {V.RELEASE_NAME} (тег {V.RELEASE_TAG})")
    print("=" * 74)


def _make_logger(settings: Settings, quiet: bool) -> Logger:
    logs_dir = settings.logs_dir
    logs_dir.mkdir(parents=True, exist_ok=True)
    stamp = __import__("datetime").datetime.now().strftime("%Y-%m-%d_%H-%M-%S")
    return Logger(run_dir=logs_dir / f"session_{stamp}",
                  echo=not quiet,
                  min_level=("WARN" if quiet else settings.get("logging.level", "INFO")))


def _settings_from_args(args: argparse.Namespace) -> Settings:
    overrides: dict[str, Any] = {}
    if getattr(args, "profile", None):
        overrides.setdefault("run", {})["profile"] = args.profile
    if getattr(args, "serial", None):
        overrides.setdefault("adb", {})["serial"] = args.serial
    if getattr(args, "adb", None):
        overrides.setdefault("adb", {})["path"] = args.adb
    if getattr(args, "workdir", None):
        overrides.setdefault("paths", {})["workdir"] = args.workdir
    if getattr(args, "package", None):
        overrides.setdefault("app", {})["package"] = args.package
    if getattr(args, "github_repo", None):
        overrides.setdefault("github", {})["repo"] = args.github_repo
    if getattr(args, "github_branch", None):
        overrides.setdefault("github", {})["branch"] = args.github_branch
    if getattr(args, "github", False):
        overrides.setdefault("github", {})["enabled"] = True
    if getattr(args, "yes", False):
        overrides.setdefault("safety", {})["consents"] = list(CONSENT_KEYS)
    settings = load_settings(overrides)
    # пакет приложения может быть другим (форк/другая сборка) — он в настройках
    V.set_package(settings.get("app.package", V.APP_PACKAGE))
    return settings


def _print_env(report) -> None:
    print("\nПроверка среды:")
    for c in report.checks:
        mark = "✓" if c.ok else ("!" if c.severity != "required" else "✗")
        print(f"  {mark} {c.title}: {c.detail}")
        if c.fix and not c.ok:
            print(f"      → {c.fix}")
    print(f"\nИтог: {'среда готова' if report.ok else 'есть проблемы, мешающие запуску'}")


def _ensure_utf8() -> None:
    ensure_utf8_console()


# ---------------------------------------------------------------------------
# команды
# ---------------------------------------------------------------------------
def cmd_doctor(args: argparse.Namespace) -> int:
    from .envcheck import run_env_check

    _make_logger(_settings_from_args(args), quiet=False)  # создаёт каталог журналов
    settings = _settings_from_args(args)
    settings.workdir.mkdir(parents=True, exist_ok=True)
    report = run_env_check(settings)
    _print_env(report)
    print("\nНайденные adb:")
    cands = find_adb_candidates()
    if not cands:
        print("  (не найдено — установите Platform-Tools и выполните мастер настройки)")
    for c in cands:
        print(f"  · {c}")
    print(f"\nРабочий каталог: {settings.workdir}")
    if args.json:
        out = settings.workdir / "logs" / "environment.json"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps({"checks": [c.as_dict() for c in report.checks],
                                   "facts": report.facts}, ensure_ascii=False, indent=2),
                       encoding="utf-8")
        print(f"Подробности: {out}")
    return 0 if report.ok else 2


def cmd_devices(args: argparse.Namespace) -> int:
    from .adb import Adb, find_adb

    settings = _settings_from_args(args)
    path = find_adb(settings.get("adb.path"))
    if not path:
        raise EnvProblem("ADB не найден. Укажите путь: --adb <путь к adb.exe>")
    adb = Adb(str(path))
    devices = adb.devices()
    if not devices:
        print("Подключённых устройств нет. Включите отладку по USB и разрешите доступ на телефоне.")
        return 1
    for d in devices:
        print(f"  {d.get('serial')}  {d.get('state')}")
        if d.get("state") == "device":
            model = adb.raw(["-s", d["serial"], "shell", "getprop", "ro.product.model"]).out.strip()
            rel = adb.raw(["-s", d["serial"], "shell", "getprop", "ro.build.version.release"]).out
            print(f"      {model}, Android {rel.strip()}")
    return 0


def cmd_pair(args: argparse.Namespace) -> int:
    from .adb import Adb, find_adb

    settings = _settings_from_args(args)
    path = find_adb(settings.get("adb.path"))
    if not path:
        raise EnvProblem("ADB не найден.")
    adb = Adb(str(path))
    res = adb.pair(args.addr, args.code)
    print(res.out or res.err)
    if not res.ok:
        print("Не удалось сопрячься. Проверьте, что на телефоне открыт экран "
              "«Беспроводная отладка → Сопряжение по коду», и код введён верно.")
        return 1
    if args.connect:
        res2 = adb.connect(args.connect)
        print(res2.out or res2.err)
        if not res2.ok:
            return 1
    print("Готово. Теперь укажите устройство командой: run --serial <адрес:порт>")
    return 0


def cmd_run(args: argparse.Namespace) -> int:
    from .runner import Runner

    settings = _settings_from_args(args)
    settings.workdir.mkdir(parents=True, exist_ok=True)
    if args.steps:
        steps = [s.strip() for s in args.steps.split(",") if s.strip()]
    else:
        steps = None
    interaction = HeadlessInteraction() if args.autopilot else ConsoleInteraction()
    runner = Runner(settings, interaction, progress=_console_progress)
    try:
        result = runner.run(steps)
    except SafeStop as e:
        print(f"\nБЕЗОПАСНАЯ ОСТАНОВКА: {e}")
        print("Диагностика прервана, состояние не изменялось.")
        return 90
    except UserAbort:
        print("\nПрогон остановлен пользователем.")
        return 130
    except EnvProblem as e:
        print(f"\nНе удалось начать: {e}")
        return 2
    counts: dict[str, int] = {}
    for step in result.steps:
        counts[step.status] = counts.get(step.status, 0) + 1
    print(f"\nПрогон завершён: {result.run_dir}")
    print("  " + ", ".join(f"{k}: {v}" for k, v in counts.items()))
    for step in result.steps:
        print(f"  {step.status:<22} {step.title}")
    report_md = result.run_dir / "report.md"
    if report_md.exists():
        print(f"\nОтчёт: {report_md}")
        print(f"HTML:  {result.run_dir / 'report.html'}")
        if args.open_report:
            _open_path(result.run_dir / "report.html")
    return 0 if result.ok_count else 1


def _console_progress(title: str, fraction: float, status: str = "") -> None:
    bar = "█" * int(fraction * 30)
    print(f"\r  [{bar:<30}] {int(fraction * 100):3d}%  {title} {status}          ",
          end="", flush=True)
    if fraction >= 1.0:
        print()


def _open_path(path: Path) -> None:
    try:
        if os.name == "nt":
            os.startfile(str(path))  # type: ignore[attr-defined]
        elif sys.platform == "darwin":
            import subprocess

            subprocess.run(["open", str(path)], check=False)
        else:
            import subprocess

            subprocess.run(["xdg-open", str(path)], check=False)
    except OSError:
        pass


def cmd_calibrate(args: argparse.Namespace) -> int:
    """Калибровка карты селекторов: показать, что сейчас на экране."""
    from .adb import Adb, find_adb
    from .selectors import load_selectors
    from .ui import Ui

    settings = _settings_from_args(args)
    log = Logger(echo=True)
    path = find_adb(settings.get("adb.path"))
    if not path:
        raise EnvProblem("ADB не найден.")
    serial = settings.get("adb.serial") or None
    adb = Adb(str(path), serial=serial, log=log)
    if not adb.connected():
        print("Телефон не подключён. Проверьте кабель/отладку.")
        return 1
    sel = load_selectors(log)
    ui = Ui(adb, log)
    print("Откройте на телефоне нужный экран iOSGram и нажмите Enter "
          "(пустая строка — выход).")
    changed = False
    screens = list(sel.screens) or ["main", "features", "ws_proxy", "byedpi"]
    for screen in screens:
        answer = input(f"\n[{screen}] Enter — снять экран, «s» — пропустить, «q» — выход: ").strip()
        if answer.lower() in ("q", "й"):
            break
        if answer.lower() in ("s", "ы", ""):
            continue
        dump = ui.dump()
        texts = [t for t in dump.visible_texts() if t.strip()]
        print("  Видимые тексты:")
        for t in texts[:40]:
            print(f"    · {t}")
        matches = [t for t in texts
                   if any(t.lower() == pat.lower() for pat in sel.screen(screen).any)]
        if matches:
            print(f"  ✓ Экран распознан: {matches[:3]}")
        else:
            print("  ✗ Экран НЕ распознан по текущим правилам.")
            new = input("      Введите подстроку для распознавания (или Enter — пропустить): ").strip()
            if new:
                data = sel.to_dict()
                data.setdefault("screens", {}).setdefault(screen, {"any": []})
                data["screens"][screen]["any"].append(new)
                sel = type(sel)(data)
                changed = True
                print("      Правило добавлено (будет сохранено локально).")
        if args.write and changed:
            p = sel.save_local()
            print(f"  Сохранено: {p}")
            changed = False
    if changed and not args.write:
        print("\nЕсть несохранённые правки. Повторите с --write, чтобы сохранить.")
    print("\nГотово. Локальные правки не затрагивают основной selectors.json.")
    return 0


def cmd_restore(args: argparse.Namespace) -> int:
    from .adb import Adb, find_adb
    from .byedpi import ByeDpi
    from .nav import Navigator
    from .privatedns import PrivateDns
    from .procs import ProcProbe
    from .restore import Restorer, write_restore_files
    from .selectors import load_selectors
    from .snapshot import StateSnapshot
    from .ui import Ui
    from .wsproxy import WsProxy

    settings = _settings_from_args(args)
    log = _make_logger(settings, quiet=False)
    path = find_adb(settings.get("adb.path"))
    if not path:
        raise EnvProblem("ADB не найден.")
    adb = Adb(str(path), serial=settings.get("adb.serial") or None, log=log,
              default_timeout=float(settings.get("adb.timeout_s", 60)))
    if not adb.connected():
        print("Телефон не подключён.")
        return 1
    sel = load_selectors(log)
    ui = Ui(adb, log, pause=float(settings.get("ui.pause_s", 0.9)))
    interaction = ConsoleInteraction()
    nav = Navigator(adb, ui, sel, log, interaction=interaction)
    procs = ProcProbe(adb, log)
    ws = WsProxy(nav, ui, adb, log, sel, procs=procs)
    bye = ByeDpi(nav, ui, adb, log, sel, procs=procs)
    pdns = PrivateDns(adb, log)
    snapshot = None
    if args.snapshot:
        snapshot = StateSnapshot.load(Path(args.snapshot))
    else:
        candidates: list[Path] = []
        if settings.snapshots_dir.exists():
            candidates += sorted(settings.snapshots_dir.glob("*.json"))
        if settings.runs_dir.exists():
            candidates += sorted(settings.runs_dir.glob("*/configurations/state_snapshot.json"))
        if candidates:
            snapshot = StateSnapshot.load(candidates[-1])
            print(f"Использую последний снимок: {candidates[-1]}")
    if snapshot is None:
        print("Снимок не найден: будет только остановка механизмов и проверка настроек.")
    restorer = Restorer(adb, log, nav, ws, bye, pdns, procs=procs)
    report = restorer.run(snapshot, dry_run=args.dry_run, interaction=interaction)
    out_dir = settings.workdir / "restore"
    js, md = write_restore_files(report, out_dir)
    print(f"\n{'[ТОЛЬКО ПОКАЗ] ' if args.dry_run else ''}"
          f"Восстановление: {'успешно' if report.success else 'есть замечания'}")
    print(f"Отчёт: {md}")
    return 0 if report.success or args.dry_run else 1


def cmd_apps(args: argparse.Namespace) -> int:
    """Показывает профили телефона и похожие приложения — если имя пакета неизвестно."""
    from .adb import Adb, find_adb
    from .device import DeviceProbe

    settings = _settings_from_args(args)
    path = find_adb(settings.get("adb.path"))
    if not path:
        raise EnvProblem("ADB не найден.")
    adb = Adb(str(path), serial=settings.get("adb.serial") or None,
              default_timeout=float(settings.get("adb.timeout_s", 60)))
    if not adb.connected():
        print("Телефон не подключён.")
        return 1
    probe = DeviceProbe(adb, _make_logger(settings, quiet=True))
    configured = settings.get("app.package") or V.APP_PACKAGE
    print(f"Настроенный пакет: {configured} — "
          + ("установлен" if probe.package_installed(configured) else "не найден"))
    print("\nПрофили:")
    for user in probe.users():
        print(f"  • {user['id']}: {user['name']}")
    related = probe.find_related()
    if related:
        print("\nПохожие приложения на телефоне:")
        for item in related:
            print(f"  • {item['package']} — профиль {item['user_id']} ({item['user_name']})")
        print("\nЧтобы комплекс работал с другим пакетом, укажите его в config/local.json:")
        print('  {"app": {"package": "%s"}}' % related[0]["package"])
    else:
        print("\nПохожих приложений (telegram/iosgram/messenger) не найдено.")
    third = probe.third_party_packages(limit=40)
    if third:
        print("\nСторонние приложения (до 40):")
        for name in third:
            print(f"  • {name}")
    return 0


def cmd_history(args: argparse.Namespace) -> int:
    from .compare import digest_run, list_runs

    settings = _settings_from_args(args)
    runs = list_runs(settings.runs_dir, limit=args.limit)
    if not runs:
        print(f"Прогонов пока нет ({settings.runs_dir}).")
        return 0
    print(f"Прогоны в {settings.runs_dir}:\n")
    for run_dir in runs:
        d = digest_run(run_dir)
        print(f"  {run_dir.name}")
        print(f"      профиль: {d.profile}; устройство: {d.device or '—'}; "
              f"сеть: {d.network or '—'}")
        print(f"      шагов: {len(d.steps)}; есть отчёт: {'да' if d.has_report else 'нет'}")
    return 0


def cmd_compare(args: argparse.Namespace) -> int:
    from .compare import compare_two, digest_run, list_runs

    settings = _settings_from_args(args)
    runs = list_runs(settings.runs_dir, limit=50)
    if args.old and args.new:
        old, new = Path(args.old), Path(args.new)
    elif len(runs) >= 2:
        old, new = runs[1], runs[0]
    else:
        print("Нужно минимум два прогона (или укажите --old и --new).")
        return 1
    data = compare_two(digest_run(old), digest_run(new))
    print(json.dumps(data, ensure_ascii=False, indent=2))
    if args.save:
        out = new / "analysis" / "manual_compare.json"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
        print(f"Сохранено: {out}")
    return 0


def cmd_publish(args: argparse.Namespace) -> int:
    from .githubsync import GithubSync

    settings = _settings_from_args(args)
    settings.set("github.enabled", True)
    log = _make_logger(settings, quiet=False)
    run_dir = Path(args.run) if args.run else _latest_run(settings)
    if run_dir is None or not run_dir.exists():
        print("Не найден прогон для публикации.")
        return 1
    sync = GithubSync(log, settings)
    info = sync.check_environment()
    print(json.dumps(info, ensure_ascii=False, indent=2))
    if not info.get("git") or not info.get("gh") or not info.get("gh_auth"):
        print("\nПубликация невозможна: не выполнены предварительные условия (см. выше).")
        return 1
    if info.get("private") is not True:
        print("\nПубликация запрещена: репозиторий не подтверждён как приватный.")
        return 1
    report = sync.publish_run(run_dir)
    print(f"\nОпубликовано: {'да' if report.published else 'нет'}; "
          f"commit {report.commit_sha[:12]}; подтверждено файлов {report.verified_files}")
    for note in report.notes:
        print(f"  · {note}")
    return 0 if report.published else 1


def _latest_run(settings: Settings) -> Path | None:
    from .compare import list_runs

    runs = list_runs(settings.runs_dir, limit=1)
    return runs[0] if runs else None


def cmd_report(args: argparse.Namespace) -> int:
    from . import report as report_mod

    settings = _settings_from_args(args)
    run_dir = Path(args.run) if args.run else _latest_run(settings)
    if run_dir is None or not run_dir.exists():
        print("Прогон не найден.")
        return 1
    manifest = json.loads((run_dir / "manifest.json").read_text(encoding="utf-8"))
    steps = manifest.get("steps", [])
    result = report_mod.build_report(run_dir, manifest, steps, settings=settings)
    print(f"Отчёт: {run_dir / 'report.md'}\nHTML: {run_dir / 'report.html'}")
    print(f"Сводка: {json.dumps(result['summary'], ensure_ascii=False)[:600]}…")
    return 0


def cmd_selftest(args: argparse.Namespace) -> int:
    import unittest

    here = Path(__file__).resolve().parent
    tests_dir = here.parent / "tests"
    loader = unittest.TestLoader()
    suite = loader.discover(str(tests_dir), pattern="test_*.py") if tests_dir.exists() else None
    if suite is None or suite.countTestCases() == 0:
        print(f"Автотесты не найдены в {tests_dir}")
        return 1
    runner = unittest.TextTestRunner(verbosity=2)
    res = runner.run(suite)
    return 0 if res.wasSuccessful() else 1


def cmd_gui(args: argparse.Namespace) -> int:
    from .gui import main as gui_main

    return gui_main(settings=_settings_from_args(args))


def _resolve_package(probe, settings: Settings) -> str | None:
    """Определяет пакет приложения: настроенный, найденный похожий или введённый вручную."""
    configured = settings.get("app.package") or V.APP_PACKAGE
    if probe.package_installed(configured):
        print(f"Приложение найдено: {configured}")
        return configured

    found = probe.find_related()
    names: list[str] = []
    for item in found:
        if item["package"] not in names:
            names.append(item["package"])

    if names:
        print(f"\nПакет {configured} на телефоне не найден, но есть похожие приложения.")
        if len(names) == 1:
            name = names[0]
            where = ", ".join(f"профиль {i['user_id']} ({i['user_name']})"
                              for i in found if i["package"] == name)
            answer = input(f"Использовать {name} ({where})? [Y/n]: ").strip().lower()
            if answer in ("", "y", "yes", "н", "да"):
                return name
        else:
            for i, name in enumerate(names, 1):
                where = ", ".join(f"профиль {x['user_id']}" for x in found
                                  if x["package"] == name)
                print(f"  {i}. {name} ({where})")
            raw = input("Номер приложения (Enter — ввести имя пакета вручную): ").strip()
            if raw.isdigit() and 1 <= int(raw) <= len(names):
                return names[int(raw) - 1]

    manual = input("\nИмя пакета приложения (например org.telegram.messenger), "
                   "Enter — выйти: ").strip()
    if manual:
        if probe.package_installed(manual):
            return manual
        print(f"Пакет {manual} на телефоне не найден.")
    hint = probe.third_party_packages(limit=25)
    if hint:
        print("\nУстановленные сторонние приложения (для справки):")
        for name in hint:
            print(f"  • {name}")
    return None


def cmd_wizard(args: argparse.Namespace) -> int:
    """Мастер настройки: вопросы простыми словами, ничего не нужно редактировать руками."""
    from .adb import Adb, find_adb
    from .device import DeviceProbe
    from .envcheck import run_env_check

    _banner()
    print("\nЭтот мастер настроит комплекс и проверит, что всё готово к работе.")
    print("Он ничего не меняет на телефоне: только смотрит и запоминает настройки.\n")
    settings = _settings_from_args(args)

    # 1. среда
    report = run_env_check(settings)
    _print_env(report)
    if not report.ok:
        # ADB — единственная проблема, которую можно решить прямо здесь: спросим путь.
        blocking = report.blocking
        if not all(c.key == "adb" for c in blocking):
            print("\nСначала устраните отмеченные проблемы (✗), затем запустите мастер снова.")
            print("Подсказки по установке есть в docs/УСТАНОВКА.md.")
            return 2
        print("\nВсё готово, кроме ADB. Укажу путь вручную — остальное мастер сделает сам.")

    # 2. adb
    adb_path = find_adb(settings.get("adb.path"))
    if not adb_path:
        print("\nADB не найден автоматически.")
        manual = input("Вставьте путь к adb.exe или к папке platform-tools (Enter — выйти): ").strip()
        manual = manual.strip('"').strip("'")
        if manual and Path(manual).is_dir():
            manual = str(Path(manual) / ("adb.exe" if os.name == "nt" else "adb"))
        if not manual:
            print("Без ADB работа невозможна. Установите Platform-Tools и повторите.")
            return 2
        settings.save_local({"adb": {"path": manual}})
        settings = load_settings()
        adb_path = find_adb(manual)
        if not adb_path:
            print("По этому пути adb не найден. Проверьте, что внутри папки есть adb.exe.")
            return 2
    adb = Adb(str(adb_path))
    adb.start_server()
    devices = adb.devices()
    if not devices:
        print("\nТелефон не виден. Проверьте:")
        print("  1) кабель подключён, на телефоне выбран режим «Передача файлов»;")
        print("  2) «Настройки → О телефоне → Номер сборки» нажато 7 раз;")
        print("  3) «Параметры разработчика → Отладка по USB» включена;")
        print("  4) на экране телефона появился запрос — нажмите «Разрешить».")
        input("Когда сделаете — нажмите Enter, чтобы проверить снова…")
        devices = adb.devices()
        if not devices:
            print("Телефон всё ещё не виден. Мастер остановлен — запустите его снова, "
                  "когда подключите телефон.")
            return 2
    online = [d for d in devices if d.get("state") == "device"]
    if not online:
        print(f"Устройства есть, но не готовы: {devices}")
        print("На телефоне подтвердите отладку (окно «Разрешить отладку по USB»).")
        return 2
    serial = online[0]["serial"]
    if len(online) > 1:
        print("\nНайдено несколько устройств:")
        for i, d in enumerate(online, 1):
            print(f"  {i}. {d['serial']}")
        choice = input("Выберите номер: ").strip()
        if choice.isdigit() and 1 <= int(choice) <= len(online):
            serial = online[int(choice) - 1]["serial"]
    settings.save_local({"adb": {"path": str(adb_path), "serial": serial}})
    settings = load_settings()
    print(f"\nИспользую устройство: {serial}")

    # 3. телефон и приложение
    log = Logger(echo=False)
    adb2 = Adb(str(adb_path), serial=serial, log=log)
    probe = DeviceProbe(adb2, log)
    package = _resolve_package(probe, settings)
    if not package:
        print("\nБез установленного приложения работать не с чем. Мастер остановлен.")
        return 2
    if package != settings.get("app.package"):
        settings.save_local({"app": {"package": package}})
        settings = load_settings()
        print(f"Запомнил пакет приложения: {package}")
    V.set_package(package)
    print("\nСобираю сведения о телефоне (10–20 секунд)…")
    try:
        info = probe.collect(package)
    except EnvProblem as e:
        print(f"Не удалось собрать сведения: {e}")
        return 1
    print()
    print(info.summary_ru())
    if not info.app_installed:
        if info.app_in_other_profiles:
            print("\nПриложение есть на телефоне, но не в основном профиле:")
            for line in info.app_in_other_profiles:
                print(f"  • {line}")
            print("Комплекс управляет тем профилем, где рабочий стол и «Настройки» (основной).")
            print("Поставьте APK в основной профиль — или продублируйте приложение туда "                   "и запустите мастер снова.")
        else:
            print("\nПриложение iOSGram не найдено ни в одном профиле телефона.")
            print("Установите APK релиза и запустите мастер снова.")
            print("Если приложение точно установлено — пришлите вывод команды:")
            print("  adb shell pm list packages | findstr /i telegram")
        return 2
    if info.app_version_code and info.app_version_code != V.APP_VERSION_CODE:
        print(f"\nВнимание: версия приложения {info.app_version_code}, ожидался "
              f"{V.APP_VERSION_CODE} ({V.APP_VERSION_NAME}).")
        if input("Продолжить всё равно? [y/N]: ").strip().lower() not in ("y", "н", "да"):
            return 2

    # 4. профиль
    print("\nЧто будете делать комплексом?")
    for i, (key, prof) in enumerate(PROFILES.items(), 1):
        print(f"  {i}. {prof['title']} — {prof['description']}")
    raw = input("Номер профиля [1 — полная диагностика]: ").strip()
    profile = list(PROFILES)[0]
    if raw.isdigit() and 1 <= int(raw) <= len(PROFILES):
        profile = list(PROFILES)[int(raw) - 1]
    settings.save_local({"run": {"profile": profile}})
    settings = load_settings()

    # 5. GitHub (необязательно)
    print("\nПубликовать результаты в приватный GitHub? (необязательно)")
    print("  1. Нет, только локально — отчёт останется в work\\runs\\<дата>")
    print("  2. Да, в ветку diagnostics/diag репозитория (отдельный репозиторий не нужен)")
    gh = input("Номер [1]: ").strip()
    if gh == "2":
        repo = input("Репозиторий вида «владелец/имя»: ").strip()
        branch = input("Ветка [diagnostics/diag]: ").strip() or "diagnostics/diag"
        if not branch.startswith("diagnostics"):
            print("Ветка должна начинаться с «diagnostics» — это защита от попадания "
                  "в основную ветку. Использую diagnostics/diag.")
            branch = "diagnostics/diag"
        settings.save_local({"github": {"enabled": True, "repo": repo, "branch": branch}})
        print("Проверю доступ к GitHub (нужен установленный gh и вход `gh auth login`).")
        print("Если проверка не пройдёт — результаты останутся локально, "
              "публикацию можно запустить позже командой publish.")
        settings = load_settings()

    # 6. запомнить «паспорт» телефона
    settings.save_local({"device": {"model": info.model, "android": info.android_release,
                                    "note": "заполнено мастером"}})
    print("\nНастройки сохранены в config/local.json (его можно не трогать руками).")
    print(f"Рабочий каталог: {settings.workdir}")
    print("\nВсё готово. Что дальше?")
    print("  1. Запустить диагностику сейчас")
    print("  2. Открыть графический интерфейс")
    print("  3. Выйти (запущу позже)")
    action = input("Номер [1]: ").strip()
    if action == "2":
        return cmd_gui(argparse.Namespace(**{**vars(args), "profile": profile}))
    if action == "3":
        return 0
    return cmd_run(argparse.Namespace(**{**vars(args), "profile": profile, "autopilot": False,
                                         "steps": None, "open_report": True}))


# ---------------------------------------------------------------------------
def _ns(args: argparse.Namespace, **kw: Any) -> argparse.Namespace:
    """Копия аргументов с добавками — чтобы пункты меню вызывали те же команды."""
    data = vars(args).copy()
    data.update(kw)
    return argparse.Namespace(**data)


MENU_ITEMS: tuple[tuple[str, str], ...] = (
    ("1", "Мастер настройки (первый запуск: компьютер, телефон, профиль)"),
    ("2", "Проверить компьютер, ADB и диск"),
    ("3", "Подключить телефон по Wi-Fi (сопряжение по коду)"),
    ("4", "Запустить диагностику (выбрать профиль)"),
    ("5", "Восстановить состояние после тестов"),
    ("6", "История прогонов"),
    ("7", "Сравнить последние два прогона"),
    ("8", "Опубликовать отчёт в приватный GitHub"),
    ("9", "Графический интерфейс"),
    ("10", "Автотесты комплекса (телефон не нужен)"),
    ("11", "Приложения на телефоне: профили и похожие пакеты"),
    ("0", "Выход"),
)


def cmd_menu(args: argparse.Namespace) -> int:
    """Единая точка входа: одно окно консоли, понятные пункты на русском."""
    _banner()
    while True:
        print("\nЧто делаем?")
        for key, title in MENU_ITEMS:
            print(f"  {key:>2}. {title}")
        choice = input("Номер пункта [1]: ").strip() or "1"
        try:
            if choice in ("0", "q", "й", "выход"):
                print("До встречи.")
                return 0
            if choice == "1":
                rc = cmd_wizard(_ns(args))
            elif choice == "2":
                rc = cmd_doctor(_ns(args, json=False))
            elif choice == "3":
                addr = input("Адрес сопряжения с телефона (пример 192.168.1.5:37123): ").strip()
                code = input("Шестизначный код: ").strip()
                connect = input("Адрес для подключения (пример 192.168.1.5:5555): ").strip()
                if not addr or not code:
                    print("Без адреса и кода сопряжение невозможно.")
                    continue
                rc = cmd_pair(_ns(args, addr=addr, code=code, connect=connect or None))
            elif choice == "4":
                names = list(PROFILES)
                print("\nПрофили:")
                for i, name in enumerate(names, 1):
                    print(f"  {i}. {PROFILES[name]['title']} — {PROFILES[name]['description']}")
                raw = input("Номер профиля [1]: ").strip() or "1"
                profile = names[int(raw) - 1] if raw.isdigit() and 1 <= int(raw) <= len(names) \
                    else names[0]
                rc = cmd_run(_ns(args, profile=profile, steps=None, autopilot=False,
                                 open_report=True))
            elif choice == "5":
                dry = input("Сначала показать план без изменений? [y/N]: ").strip().lower()
                rc = cmd_restore(_ns(args, snapshot=None, dry_run=dry in ("y", "н", "да")))
            elif choice == "6":
                rc = cmd_history(_ns(args, limit=10))
            elif choice == "7":
                rc = cmd_compare(_ns(args, old=None, new=None, save=True))
            elif choice == "8":
                repo = input("Репозиторий вида «владелец/имя» (Enter — взять из настроек): ").strip()
                rc = cmd_publish(_ns(args, run=None, github_repo=repo or None,
                                     github_branch=None))
            elif choice == "9":
                rc = cmd_gui(_ns(args))
            elif choice == "10":
                rc = cmd_selftest(_ns(args))
            elif choice == "11":
                rc = cmd_apps(_ns(args))
            else:
                print("Нет такого пункта. Введите число из списка.")
                continue
            if rc not in (0, None):
                print(f"\nКоманда завершилась с кодом {rc}. Подробности выше.")
        except KeyboardInterrupt:
            print("\nПрервано. Возврат в меню.")
        except SafeStop as e:
            print(f"\nБЕЗОПАСНАЯ ОСТАНОВКА: {e}")
        except EnvProblem as e:
            print(f"\nОшибка: {e}")
        input("\nНажмите Enter, чтобы вернуться в меню…")


def build_parser() -> argparse.ArgumentParser:
    # Общие ключи можно писать и до, и после команды: пользователи пишут по-разному,
    # и «run --profile сеть» не должно падать с ошибкой разбора.
    common = argparse.ArgumentParser(add_help=False)
    common.add_argument("--profile", choices=list(PROFILES), help="профиль прогона",
                        default=argparse.SUPPRESS)
    common.add_argument("--serial", help="серийный номер/адрес устройства (adb)",
                        default=argparse.SUPPRESS)
    common.add_argument("--adb", help="путь к adb.exe", default=argparse.SUPPRESS)
    common.add_argument("--package", help="имя пакета приложения, если оно отличается "
                                          "от org.telegram.messenger", default=argparse.SUPPRESS)
    common.add_argument("--workdir", help="рабочий каталог для результатов",
                        default=argparse.SUPPRESS)
    common.add_argument("--yes", action="store_true",
                        help="разрешить действия, требующие подтверждения "
                             "(перезагрузка, Wi-Fi и т.п.)", default=argparse.SUPPRESS)

    p = argparse.ArgumentParser(
        prog="iosgram-diag", parents=[common],
        description="Диагностический комплекс для iOSGram (Android, Samsung A55). "
                    "Работает без root, не меняет Private DNS и не включает VPN.")
    sub = p.add_subparsers(dest="cmd")

    sp = sub.add_parser("doctor", parents=[common], help="проверить среду и adb")
    sp.add_argument("--json", action="store_true", help="сохранить отчёт в workdir/logs")
    sp.set_defaults(func=cmd_doctor)

    sp = sub.add_parser("devices", parents=[common], help="список подключённых устройств")
    sp.set_defaults(func=cmd_devices)

    sp = sub.add_parser("pair", parents=[common], help="сопряжение по Wi-Fi (Android 11+: код)")
    sp.add_argument("--addr", required=True, help="адрес: порт сопряжения (например 192.168.1.5:37123)")
    sp.add_argument("--code", required=True, help="шестизначный код с телефона")
    sp.add_argument("--connect", help="адрес: порт для подключения после сопряжения")
    sp.set_defaults(func=cmd_pair)

    sp = sub.add_parser("run", parents=[common], help="запустить прогон")
    sp.add_argument("--steps", help="свой список шагов через запятую (для отладки)")
    sp.add_argument("--autopilot", action="store_true",
                    help="без вопросов: ручные шаги помечаются как «ожидает пользователя»")
    sp.add_argument("--open-report", action="store_true", help="открыть отчёт после прогона")
    sp.add_argument("--github", action="store_true", help="включить публикацию")
    sp.add_argument("--github-repo", help="владелец/имя приватного репозитория")
    sp.add_argument("--github-branch", help="ветка публикации (начинается с diagnostics)")
    sp.set_defaults(func=cmd_run)

    sp = sub.add_parser("calibrate", parents=[common], help="калибровка карты селекторов")
    sp.add_argument("--write", action="store_true", help="сохранить правки в selectors.local.json")
    sp.set_defaults(func=cmd_calibrate)

    sp = sub.add_parser("restore", parents=[common], help="вернуть состояние после тестов")
    sp.add_argument("--snapshot", help="путь к снимку состояния")
    sp.add_argument("--dry-run", action="store_true", help="только показать план, ничего не менять")
    sp.set_defaults(func=cmd_restore)

    sp = sub.add_parser("apps", parents=[common],
                        help="профили телефона и похожие приложения")
    sp.set_defaults(func=cmd_apps)

    sp = sub.add_parser("history", parents=[common], help="список прогонов")
    sp.add_argument("--limit", type=int, default=10)
    sp.set_defaults(func=cmd_history)

    sp = sub.add_parser("compare", parents=[common], help="сравнить два прогона")
    sp.add_argument("--old")
    sp.add_argument("--new")
    sp.add_argument("--save", action="store_true")
    sp.set_defaults(func=cmd_compare)

    sp = sub.add_parser("publish", parents=[common], help="опубликовать результаты в приватный GitHub")
    sp.add_argument("--run", help="каталог прогона (по умолчанию последний)")
    sp.add_argument("--github-repo")
    sp.add_argument("--github-branch")
    sp.set_defaults(func=cmd_publish)

    sp = sub.add_parser("report", parents=[common], help="пересобрать отчёт по прогону")
    sp.add_argument("--run", help="каталог прогона")
    sp.set_defaults(func=cmd_report)

    sp = sub.add_parser("selftest", parents=[common], help="прогнать автотесты комплекса")
    sp.set_defaults(func=cmd_selftest)

    sp = sub.add_parser("gui", parents=[common], help="графический интерфейс")
    sp.set_defaults(func=cmd_gui)

    sp = sub.add_parser("wizard", parents=[common], help="мастер настройки")
    sp.set_defaults(func=cmd_wizard)

    sp = sub.add_parser("menu", parents=[common],
                        help="меню: все действия в одном окне (по умолчанию)")
    sp.set_defaults(func=cmd_menu)
    return p


def main(argv: list[str] | None = None) -> int:
    _ensure_utf8()
    parser = build_parser()
    args = parser.parse_args(argv)
    if not getattr(args, "cmd", None):
        # Без аргументов — меню: пользователю не нужно помнить имена команд.
        args = parser.parse_args((argv or []) + ["menu"])
    try:
        return args.func(args)
    except KeyboardInterrupt:
        print("\nПрервано пользователем.")
        return 130
    except SafeStop as e:
        print(f"\nБЕЗОПАСНАЯ ОСТАНОВКА: {e}")
        return 90
    except EnvProblem as e:
        print(f"\nОшибка: {e}")
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
