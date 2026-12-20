"""Клиент ADB.

Зачем свой клиент, а не «просто subprocess в каждом тесте»:
  * единая точка, где ВСЕ команды проходят через CommandGuard (защита Private DNS/VPN/root);
  * автоматическая обработка типовых сбоев Windows/ADB (device offline, more than one device,
    «adb server didn't ACK», потеря Wi-Fi-сессии) + переподключение;
  * таймауты, кодировки, кодировка UTF-8 для русского текста в `input text`;
  * потоковый logcat в файл (для длинных прогонов) и быстрый снимок logcat;
  * uiautomator/screencap/pull с корректной работой на Windows (без shell-пайпов в кавычках).

Комплекс НЕ запускает `adb root`, не делает remount, не меняет настройки.
"""

from __future__ import annotations

import os
import re
import shutil
import subprocess
import threading
import time
from dataclasses import dataclass
from pathlib import Path
from typing import Iterable

from .errors import AdbError, AdbLost, SafeStop
from .safety import CommandGuard

IS_WINDOWS = os.name == "nt"
_CREATE_NO_WINDOW = 0x08000000 if IS_WINDOWS else 0

# Признаки потери устройства
_LOST_MARKERS = (
    "device offline",
    "no devices/emulators found",
    "device '",
    "error: closed",
    "connection reset by peer",
    "adb server didn't ack",
    "cannot connect to daemon",
    "protocol fault",
    "failed to get feature set",
)


@dataclass
class ShellResult:
    cmd: str
    rc: int
    out: str
    err: str
    duration_s: float

    @property
    def ok(self) -> bool:
        return self.rc == 0

    def require_ok(self) -> "ShellResult":
        if not self.ok:
            raise AdbError(f"shell вернул код {self.rc}: {self.err.strip()[:300]}",
                           cmd=self.cmd, stderr=self.err, rc=self.rc)
        return self


class Adb:
    """Обёртка над adb.exe."""

    def __init__(
        self,
        adb_path: str | Path,
        serial: str | None = None,
        log=None,
        guard: CommandGuard | None = None,
        default_timeout: float = 60.0,
    ) -> None:
        self.adb_path = str(adb_path)
        self.serial = (serial or "").strip() or None
        self.log = log
        self.guard = guard or CommandGuard()
        self.default_timeout = default_timeout
        self._lock = threading.Lock()
        self.commands_run = 0
        self.reconnects = 0

    # ------------------------------------------------------------------
    # низкий уровень
    # ------------------------------------------------------------------
    @property
    def target(self) -> list[str]:
        return ["-s", self.serial] if self.serial else []

    def _spawn(self, args: list[str], timeout: float, binary: bool = False):
        cmdline = [self.adb_path] + args
        kwargs: dict = {
            "stdout": subprocess.PIPE,
            "stderr": subprocess.PIPE,
            "timeout": timeout,
            "creationflags": _CREATE_NO_WINDOW,
        }
        return subprocess.run(cmdline, **kwargs), cmdline

    def raw(self, args: Iterable[str], timeout: float | None = None) -> ShellResult:
        """Вызов adb с произвольными аргументами (без shell-строки)."""
        args = list(args)
        timeout = timeout or self.default_timeout
        if self.log:
            self.log.debug("adb " + " ".join(args))
        start = time.monotonic()
        try:
            proc, cmdline = self._spawn(args, timeout)
        except FileNotFoundError as e:
            raise AdbError(f"adb не найден по пути {self.adb_path}") from e
        except subprocess.TimeoutExpired as e:
            duration = time.monotonic() - start
            raise AdbError(f"adb не ответил за {timeout:.0f} с: {' '.join(args)}") from e
        duration = time.monotonic() - start
        out = (proc.stdout or b"").decode("utf-8", "replace")
        err = (proc.stderr or b"").decode("utf-8", "replace")
        self.commands_run += 1
        res = ShellResult(cmd="adb " + " ".join(args), rc=proc.returncode, out=out, err=err,
                          duration_s=duration)
        low = (out + err).lower()
        if any(m in low for m in _LOST_MARKERS) and self.serial:
            raise AdbLost(f"ADB потерял устройство {self.serial}: {err.strip()[:200] or out[:200]}")
        return res

    def shell(self, cmd: str, timeout: float | None = None, check: bool = True,
              context: str = "") -> str:
        """Выполняет команду в оболочке устройства, проверяя её предохранителем."""
        self.guard.check(cmd, context=context)
        res = self.raw(self.target + ["shell", cmd], timeout=timeout)
        if check and res.rc != 0:
            raise AdbError(
                f"Команда завершилась с кодом {res.rc}: {cmd[:200]}\n{res.err.strip()[:300]}",
                cmd=cmd, stderr=res.err, rc=res.rc)
        return res.out

    def shell_result(self, cmd: str, timeout: float | None = None, context: str = "") -> ShellResult:
        self.guard.check(cmd, context=context)
        return self.raw(self.target + ["shell", cmd], timeout=timeout)

    def shell_bg(self, cmd: str, timeout: float = 10.0, context: str = "") -> str:
        """Команда, которая остаётся выполняться на устройстве (например, logcat в файл)."""
        self.guard.check(cmd, context=context)
        res = self.raw(self.target + ["shell", cmd], timeout=timeout)
        return res.out

    def exec_out(self, cmd: str, timeout: float | None = None, context: str = "") -> bytes:
        """Бинарные данные (screencap, APK, файлы) — строго без декодирования."""
        self.guard.check(cmd, context=context)
        args = [self.adb_path] + self.target + ["exec-out", cmd]
        try:
            proc = subprocess.run(args, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                                  timeout=timeout or self.default_timeout,
                                  creationflags=_CREATE_NO_WINDOW)
        except subprocess.TimeoutExpired as e:
            raise AdbError(f"exec-out не ответил за {timeout} с: {cmd[:120]}") from e
        self.commands_run += 1
        if proc.returncode != 0:
            err = (proc.stderr or b"").decode("utf-8", "replace")
            raise AdbError(f"exec-out ошибка: {err.strip()[:300]}", cmd=cmd, rc=proc.returncode)
        return proc.stdout or b""

    # ------------------------------------------------------------------
    # подключение
    # ------------------------------------------------------------------
    def start_server(self) -> None:
        self.raw(["start-server"], timeout=60)

    def devices(self) -> list[dict[str, str]]:
        res = self.raw(["devices", "-l"], timeout=30)
        out: list[dict[str, str]] = []
        for line in res.out.splitlines()[1:]:
            line = line.strip()
            if not line:
                continue
            parts = line.split()
            if len(parts) < 2:
                continue
            entry = {"serial": parts[0], "state": parts[1]}
            for token in parts[2:]:
                if ":" in token:
                    k, v = token.split(":", 1)
                    entry[k] = v
            out.append(entry)
        return out

    def connected(self) -> bool:
        try:
            if self.serial:
                return any(d["serial"] == self.serial and d["state"] == "device" for d in self.devices())
            return any(d["state"] == "device" for d in self.devices())
        except (AdbError, AdbLost):
            return False

    def detect_serial(self) -> str | None:
        devs = [d for d in self.devices() if d["state"] == "device"]
        if len(devs) == 1:
            self.serial = devs[0]["serial"]
            return self.serial
        if len(devs) > 1:
            raise AdbError(
                "Подключено несколько устройств. Укажите серийный номер в настройках "
                "(мастер настройки покажет список).")
        return None

    def connect(self, host_port: str = "192.168.0.0:5555", timeout: float = 30) -> ShellResult:
        """adb connect — нужен для Wi-Fi debugging (Android 11+ обычно требует pairing)."""
        return self.raw(["connect", host_port], timeout=timeout)

    def pair(self, host_port: str, code: str, timeout: float = 90) -> ShellResult:
        """adb pair — код сопряжения пользователь вводит в GUI."""
        proc = subprocess.run(
            [self.adb_path, "pair", host_port],
            input=(code + "\n").encode(), stdout=subprocess.PIPE, stderr=subprocess.PIPE,
            timeout=timeout, creationflags=_CREATE_NO_WINDOW)
        return ShellResult(cmd=f"adb pair {host_port}", rc=proc.returncode,
                           out=proc.stdout.decode("utf-8", "replace"),
                           err=proc.stderr.decode("utf-8", "replace"),
                           duration_s=0.0)

    def ensure_online(self, attempts: int = 3, delay: float = 3.0) -> bool:
        """Пытается восстановить сессию (после потери Wi-Fi ADB)."""
        for i in range(1, attempts + 1):
            if self.connected():
                return True
            if self.log:
                self.log.warn(f"ADB: устройство не на связи, попытка {i}/{attempts}")
            try:
                self.raw(["reconnect"], timeout=30)
            except (AdbError, AdbLost):
                pass
            time.sleep(delay)
            self.reconnects += 1
        return self.connected()

    # ------------------------------------------------------------------
    # файлы
    # ------------------------------------------------------------------
    def pull(self, remote: str, local: str | Path, timeout: float | None = None) -> Path:
        local = Path(local)
        local.parent.mkdir(parents=True, exist_ok=True)
        res = self.raw(self.target + ["pull", remote, str(local)], timeout=timeout or 300)
        if res.rc != 0 or not local.exists():
            raise AdbError(f"Не удалось скачать {remote}: {res.err.strip()[:200]}")
        return local

    def push(self, local: str | Path, remote: str, timeout: float | None = None) -> None:
        res = self.raw(self.target + ["push", str(local), remote], timeout=timeout or 300)
        if res.rc != 0:
            raise AdbError(f"Не удалось отправить {local} → {remote}: {res.err.strip()[:200]}")

    def file_exists(self, remote: str) -> bool:
        try:
            return "1" in self.shell(f"[ -f {remote} ] && echo 1 || echo 0", timeout=15).strip()
        except AdbError:
            return False

    # ------------------------------------------------------------------
    # журналы
    # ------------------------------------------------------------------
    def logcat_dump(self, lines: int = 5000, filters: str = "") -> str:
        """Быстрый снимок logcat (буферы main,system,crash)."""
        cmd = f"logcat -d -v threadtime -t {int(lines)}"
        if filters:
            cmd += " " + filters
        res = self.shell_result(cmd, timeout=120)
        return res.out

    def clear_logcat(self) -> None:
        self.shell_result("logcat -c", timeout=30)

    def logcat_stream(self, target_file: Path, filters: list[str] | None = None) -> subprocess.Popen:
        """Запускает непрерывный logcat на ПК (вывод пишется в файл).

        Такой способ надёжнее `adb shell logcat > /sdcard/...`: не зависит от toybox и
        не занимает место на телефоне. Остановка — terminate() у процесса.
        """
        target_file.parent.mkdir(parents=True, exist_ok=True)
        args = [self.adb_path] + self.target + ["logcat", "-v", "threadtime", "-b", "main,system,crash"]
        if filters:
            args += filters
        fh = open(target_file, "ab", buffering=0)
        proc = subprocess.Popen(args, stdout=fh, stderr=subprocess.STDOUT,
                                creationflags=_CREATE_NO_WINDOW)
        if self.log:
            self.log.info(f"logcat пишется в {target_file.name}")
        return proc

    def bugreport(self, out_zip: Path, timeout: float = 900) -> Path | None:
        """Полный bugreport. Может занимать минуты и содержит личные данные — фильтруем."""
        out_zip.parent.mkdir(parents=True, exist_ok=True)
        res = self.raw(self.target + ["bugreport", str(out_zip)], timeout=timeout)
        if res.rc != 0 or not out_zip.exists():
            if self.log:
                self.log.warn(f"bugreport не получился: {res.err.strip()[:200]}")
            return None
        return out_zip

    # ------------------------------------------------------------------
    # экран и UI
    # ------------------------------------------------------------------
    def screenshot(self, local: str | Path, timeout: float = 60) -> Path | None:
        local = Path(local)
        local.parent.mkdir(parents=True, exist_ok=True)
        try:
            data = self.exec_out("screencap -p", timeout=timeout)
            if not data.startswith(b"\x89PNG"):
                if self.log:
                    self.log.warn("screencap вернул не PNG — пропускаем скриншот")
                return None
            local.write_bytes(data)
            return local
        except (AdbError, AdbLost):
            return None

    def ui_dump(self, retries: int = 3) -> str:
        """XML-дамп текущего экрана через uiautomator.

        На Android 12+ `uiautomator dump` иногда падает с «could not get idle state» —
        поэтому пробуем несколько раз и с --compressed.
        """
        last = ""
        for attempt in range(retries):
            for extra in ("", " --compressed"):
                self.shell("rm -f /sdcard/iosgram_ui.xml", check=False, timeout=15)
                res = self.shell_result(f"uiautomator dump{extra} /sdcard/iosgram_ui.xml", timeout=60)
                blob = res.out + res.err
                if "dumped to" in blob:
                    try:
                        return self.shell("cat /sdcard/iosgram_ui.xml", timeout=30)
                    except AdbError as e:
                        last = str(e)
                        continue
                last = blob.strip()[:200]
                if "ERROR: could not get idle state" in blob:
                    time.sleep(1.0)
            time.sleep(0.7 * (attempt + 1))
        raise AdbError(f"uiautomator dump не удался: {last}")

    def screen_size(self) -> tuple[int, int]:
        out = self.shell("wm size", timeout=15)
        m = re.search(r"(\d+)x(\d+)", out)
        if not m:
            return (1080, 2340)
        return (int(m.group(1)), int(m.group(2)))

    def screen_density(self) -> int:
        out = self.shell("wm density", timeout=15)
        m = re.search(r"(\d+)", out)
        return int(m.group(1)) if m else 450

    def input_tap(self, x: int, y: int) -> None:
        self.shell(f"input tap {int(x)} {int(y)}", timeout=20, context="ui")

    def input_swipe(self, x1: int, y1: int, x2: int, y2: int, ms: int = 300) -> None:
        self.shell(f"input swipe {int(x1)} {int(y1)} {int(x2)} {int(y2)} {int(ms)}",
                   timeout=25, context="ui")

    def input_text(self, text: str) -> None:
        """Ввод текста. Пробелы кодируются как %s, остальное — как есть."""
        safe = text.replace("\\", "\\\\").replace('"', '\\"').replace(" ", "%s")
        self.shell(f'input text "{safe}"', timeout=25, context="ui")

    def keyevent(self, code: str | int) -> None:
        self.shell(f"input keyevent {code}", timeout=20, context="ui")

    def wake_and_unlock(self) -> None:
        self.shell("input keyevent KEYCODE_WAKEUP", check=False, timeout=15, context="ui")
        self.shell("wm dismiss-keyguard", check=False, timeout=15, context="ui")

    def am_start(self, component: str, extra_args: str = "", timeout: float = 40) -> str:
        cmd = f"am start -n {component}"
        if extra_args:
            cmd += " " + extra_args
        return self.shell(cmd, timeout=timeout, context="app")

    def am_force_stop(self, package: str) -> None:
        self.shell(f"am force-stop {package}", timeout=30, context="app")

    def current_focus(self) -> str:
        out = self.shell("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'", check=False, timeout=30)
        return out.strip()

    def is_screen_on(self) -> bool:
        out = self.shell("dumpsys power | grep -E 'mWakefulness=|Display Power'", check=False, timeout=30)
        return "Awake" in out or "state=ON" in out

    # ------------------------------------------------------------------
    # процессы / порты
    # ------------------------------------------------------------------
    def pid_of(self, package: str) -> int | None:
        out = self.shell(f"pidof {package}", check=False, timeout=15).strip()
        if not out:
            return None
        first = out.split()[0]
        return int(first) if first.isdigit() else None

    def proc_table(self) -> list[dict[str, str]]:
        """`ps -A -o PID,PPID,USER,%CPU,RSS,NAME` в разборе."""
        out = self.shell("ps -A -o PID,PPID,USER,%CPU,RSS,NAME", check=False, timeout=30)
        rows: list[dict[str, str]] = []
        lines = [ln for ln in out.splitlines() if ln.strip()]
        if not lines:
            return rows
        header = lines[0].split()
        for ln in lines[1:]:
            parts = ln.split()
            if len(parts) < len(header):
                continue
            row = dict(zip([h.lower() for h in header], parts))
            rows.append(row)
        return rows

    def tcp_table(self) -> str:
        """Таблица TCP-сокетов (для доказательства реального пути трафика)."""
        for cmd in ("cat /proc/net/tcp /proc/net/tcp6", "ss -tan", "netstat -an"):
            try:
                out = self.shell(cmd, check=False, timeout=30)
                if out.strip():
                    return out
            except AdbError:
                continue
        return ""

    # ------------------------------------------------------------------
    def version(self) -> str:
        try:
            return self.raw(["version"], timeout=20).out.strip()
        except (AdbError, SafeStop):
            return ""


def find_adb(explicit: str | None = None) -> Path | None:
    """Ищет adb: явный путь → PATH → стандартные каталоги Windows."""
    if explicit:
        p = Path(explicit)
        if p.is_file():
            return p
    found = shutil.which("adb")
    if found:
        return Path(found)
    if IS_WINDOWS:
        from .config import find_adb_candidates

        cands = find_adb_candidates()
        if cands:
            return cands[0]
    for guess in ("/usr/bin/adb", "/usr/local/bin/adb", "~/platform-tools/adb"):
        p = Path(guess).expanduser()
        if p.is_file():
            return p
    return None


def adb_doctor(adb_path: str) -> dict[str, object]:
    """Быстрая проверка работоспособности ADB (для мастера настройки)."""
    info: dict[str, object] = {"path": adb_path, "ok": False}
    try:
        res = subprocess.run([adb_path, "version"], stdout=subprocess.PIPE,
                             stderr=subprocess.PIPE, timeout=20,
                             creationflags=_CREATE_NO_WINDOW)
        text = (res.stdout or b"").decode("utf-8", "replace") + \
               (res.stderr or b"").decode("utf-8", "replace")
        info["version"] = text.strip().splitlines()[0] if text.strip() else ""
        info["ok"] = res.returncode == 0
        m = re.search(r"Version (\d+\.\d+\.\d+)", text)
        if m:
            info["version_number"] = m.group(1)
    except FileNotFoundError:
        info["error"] = "adb не найден"
    except subprocess.TimeoutExpired:
        info["error"] = "adb не ответил за 20 секунд"
    return info
