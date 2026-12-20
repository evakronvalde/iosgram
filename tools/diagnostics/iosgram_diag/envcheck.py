"""Проверка среды Windows 11 перед запуском.

Модуль отвечает на вопросы новичка: «есть ли у меня Python нужной версии?», «найден ли ADB?»,
«хватает ли места на диске?», «установлен ли Git для публикации результатов?».

Ничего не устанавливает сам (ТЗ: без сомнительных загрузок). Вместо этого возвращает
структурированный список проблем с готовыми инструкциями: что скачать, с какого сайта,
куда положить, как проверить.
"""

from __future__ import annotations

import importlib.util
import os
import platform
import shutil
import sys
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

from .adb import adb_doctor, find_adb
from .errors import EnvProblem

MIN_PYTHON = (3, 9)

INSTRUCTIONS = {
    "python": (
        "Скачайте Python 3.11+ с официального сайта https://www.python.org/downloads/windows/ "
        "(кнопка «Download Python 3.x.x»). Запустите установщик и ОБЯЗАТЕЛЬНО поставьте галочку "
        "«Add python.exe to PATH» внизу первого экрана, затем «Install Now». Проверка: откройте "
        "«Командную строку» (Win+R → cmd → Enter) и введите `python --version` — должна появиться "
        "версия 3.11 или новее."
    ),
    "tkinter": (
        "Графический интерфейс требует модуль tkinter. Он входит в установщик Python с сайта "
        "python.org (пункт «tcl/tk and IDLE»). Если `python -m tkinter` выдаёт ошибку — "
        "переустановите Python по инструкции выше, не снимая галочку с «tcl/tk and IDLE». "
        "Работа без GUI возможна: консольный режим (файл run_cli.bat)."
    ),
    "adb": (
        "Скачайте «SDK Platform-Tools for Windows» со страницы "
        "https://developer.android.com/tools/releases/platform-tools (ссылка «Download SDK Platform-Tools "
        "for Windows»). Распакуйте архив, например в C:\\Android\\platform-tools (внутри должен лежать "
        "adb.exe). Затем либо добавьте эту папку в PATH, либо укажите путь к adb.exe в мастере "
        "настройки комплекса. Проверка: в командной строке `adb version`."
    ),
    "git": (
        "Git нужен только для автоматической публикации результатов в приватный репозиторий. "
        "Скачайте с https://git-scm.com/download/win, установите со стандартными настройками. "
        "Проверка: `git --version`. Без Git комплекс работает, но результаты останутся локально "
        "(загрузить их можно позже, нажав «Опубликовать» в GUI)."
    ),
    "disk": "Освободите место на диске: один прогон с bugreport и трассами Perfetto занимает "
            "десятки-сотни мегабайт.",
    "os": "Комплекс рассчитан на Windows 10/11. На другой ОС возможен консольный режим, но "
          "инструкции написаны для Windows.",
    "console_utf8": "Включите UTF-8 в консоли: `chcp 65001`. Комплекс делает это сам, но если "
                    "русский текст отображается «кракозябрами» — запускайте через run_*.bat.",
}


@dataclass
class Check:
    key: str
    title: str
    ok: bool
    detail: str = ""
    fix: str = ""
    severity: str = "required"  # required | recommended | optional

    def as_dict(self) -> dict[str, Any]:
        return {
            "key": self.key, "title": self.title, "ok": self.ok, "detail": self.detail,
            "fix": self.fix, "severity": self.severity,
        }


@dataclass
class EnvReport:
    checks: list[Check] = field(default_factory=list)
    facts: dict[str, Any] = field(default_factory=dict)

    @property
    def blocking(self) -> list[Check]:
        return [c for c in self.checks if not c.ok and c.severity == "required"]

    @property
    def ok(self) -> bool:
        return not self.blocking

    def as_dict(self) -> dict[str, Any]:
        return {
            "ok": self.ok,
            "facts": self.facts,
            "checks": [c.as_dict() for c in self.checks],
        }

    def text_report(self) -> str:
        lines = ["ПРОВЕРКА СРЕДЫ", "=" * 60]
        for c in self.checks:
            mark = "✓" if c.ok else ("✗" if c.severity == "required" else "!")
            lines.append(f"{mark} {c.title}: {c.detail}")
            if not c.ok and c.fix:
                lines.append(f"    Как исправить: {c.fix}")
        return "\n".join(lines)


def check_python() -> Check:
    v = sys.version_info
    ok = (v.major, v.minor) >= MIN_PYTHON
    return Check(
        key="python", title="Python", ok=ok,
        detail=f"{v.major}.{v.minor}.{v.micro} ({sys.executable})",
        fix="" if ok else INSTRUCTIONS["python"],
    )


def check_tkinter() -> Check:
    have = importlib.util.find_spec("tkinter") is not None
    return Check(
        key="tkinter", title="Графический интерфейс (tkinter)", ok=have,
        detail="доступен" if have else "не найден — останется консольный режим",
        fix="" if have else INSTRUCTIONS["tkinter"], severity="recommended",
    )


def check_os() -> Check:
    osname = platform.system()
    ok = osname in ("Windows", "Linux", "Darwin")
    return Check(key="os", title="Операционная система", ok=ok,
                 detail=f"{osname} {platform.release()} ({platform.machine()})",
                 fix="" if ok else INSTRUCTIONS["os"], severity="recommended")


def check_disk(workdir: Path, min_free_mb: int = 2048) -> Check:
    try:
        workdir.mkdir(parents=True, exist_ok=True)
        free = shutil.disk_usage(workdir).free
        ok = free > min_free_mb * 1024 * 1024
        return Check(key="disk", title="Свободное место на диске", ok=ok,
                     detail=f"{free / (1024 ** 3):.1f} ГБ свободно в {workdir}",
                     fix="" if ok else INSTRUCTIONS["disk"])
    except OSError as e:
        return Check(key="disk", title="Свободное место на диске", ok=False,
                     detail=f"нет доступа к папке {workdir}: {e}", fix=INSTRUCTIONS["disk"])


def check_adb(configured_path: str | None) -> tuple[Check, dict[str, Any]]:
    path = find_adb(configured_path)
    if not path:
        return (Check(key="adb", title="ADB (Android Debug Bridge)", ok=False,
                      detail="не найден: PATH, стандартные папки, реестр, дерево рядом с комплексом",
                      fix=INSTRUCTIONS["adb"]), {})
    info = adb_doctor(str(path))
    ok = bool(info.get("ok"))
    detail = f"{path}"
    if info.get("version"):
        detail += f" — {info['version']}"
    if not ok and info.get("error"):
        detail += f" ({info['error']})"
    return (Check(key="adb", title="ADB (Android Debug Bridge)", ok=ok, detail=detail,
                  fix="" if ok else INSTRUCTIONS["adb"]), info)


def check_git() -> Check:
    git = shutil.which("git")
    if not git:
        return Check(key="git", title="Git (для публикации результатов)", ok=False,
                     detail="не найден в PATH", fix=INSTRUCTIONS["git"], severity="optional")
    try:
        import subprocess

        out = subprocess.run([git, "--version"], stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                             timeout=20).stdout.decode("utf-8", "replace").strip()
    except Exception:  # noqa: BLE001
        out = git
    return Check(key="git", title="Git (для публикации результатов)", ok=True, detail=out,
                 severity="optional")


def check_console() -> Check:
    enc = (getattr(sys.stdout, "encoding", "") or "").lower()
    ok = "utf" in enc or os.name != "nt"
    return Check(key="console_utf8", title="Кодировка консоли", ok=ok, detail=enc or "неизвестно",
                 fix="" if ok else INSTRUCTIONS["console_utf8"], severity="optional")


def run_env_check(settings, log=None) -> EnvReport:
    report = EnvReport()
    workdir = settings.workdir
    report.checks.append(check_os())
    report.checks.append(check_python())
    report.checks.append(check_tkinter())
    report.checks.append(check_console())
    adb_check, adb_info = check_adb(settings.get("adb.path"))
    report.checks.append(adb_check)
    report.checks.append(check_disk(workdir))
    report.checks.append(check_git())
    report.facts = {
        "python": sys.version,
        "executable": sys.executable,
        "platform": platform.platform(),
        "adb": adb_info,
        "workdir": str(workdir),
        "cwd": Path.cwd().name,
        "pid": os.getpid(),
    }
    if log:
        for c in report.checks:
            (log.info if c.ok else (log.warn if c.severity != "required" else log.error))(
                f"{c.title}: {c.detail}")
        log.info(f"Среда: {'готова' if report.ok else 'есть блокирующие проблемы'}")
    return report


def require_env(settings, log=None) -> EnvReport:
    report = run_env_check(settings, log)
    if not report.ok:
        raise EnvProblem("Среда не готова: " + "; ".join(c.title for c in report.blocking))
    return report
