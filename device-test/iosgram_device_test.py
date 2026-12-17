#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
iOSgram Device Diagnostic & Performance Test Suite (ADB / Wi-Fi, no root).

Runs a safe, guided benchmark on a real Android device (works on release APKs
without root or `run-as`), collecting:
  - Device, display (refresh rate), SoC, RAM, ART dexopt status, thermal, network
  - Cold (x2) and warm/hot (x1) startup timings (`am start -W`)
  - Per-scene `dumpsys gfxinfo framestats` (jank %, percentiles, GPU time,
    and per-stage RenderThread/UI pipeline breakdown parsed from PROFILEDATA)
  - Per-scene `dumpsys meminfo -d` (PSS/RSS, Java/Native/Graphics, Views/Activities/WebViews)
  - Per-scene thread snapshots & PID-change (crash) detection
  - Background telemetry timeseries (CPU %, memory, temperature, battery current/level)
  - Filtered, privacy-redacted logcat streams (errors/crashes/ANR/Davey, TgWsProxy/ByeDPI,
    ART GC, HWUI/RenderThread/GPU)
  - BatteryStats, power/wakelocks, alarms, jobscheduler, procstats, ApplicationExitInfo, dropbox
  - Automated `SUMMARY.md` + `summary.json` with diagnostic flags for performance tuning
  - Single portable `.zip` archive ready to share back for analysis

Zero external dependencies (Python 3.8+ stdlib only).
Works on Windows, macOS, Linux, and Termux.
"""

from __future__ import annotations

import argparse
import csv
import datetime as dt
import json
import os
import platform
import re
import shutil
import statistics
import subprocess
import sys
import threading
import time
import zipfile
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

SCRIPT_VERSION = "1.0.0"
DEFAULT_PACKAGE = "org.telegram.messenger.iosui"
TARGET_BUILD_LABEL = "iOSgram 34.7 (a4a7982+)"

# Enable ANSI & UTF-8 on Windows consoles
if os.name == "nt":
    try:
        os.system("")
        if hasattr(sys.stdout, "reconfigure"):
            sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        if hasattr(sys.stderr, "reconfigure"):
            sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass


def c_text(s: str, code: str) -> str:
    if not sys.stdout.isatty() and os.environ.get("FORCE_COLOR") != "1":
        return s
    return f"\033[{code}m{s}\033[0m"


def bold(s: str) -> str:
    return c_text(s, "1")


def green(s: str) -> str:
    return c_text(s, "32")


def yellow(s: str) -> str:
    return c_text(s, "33")


def red(s: str) -> str:
    return c_text(s, "31")


def cyan(s: str) -> str:
    return c_text(s, "36")


def hr(char: str = "=", width: int = 72) -> str:
    return char * width


def now_iso() -> str:
    return dt.datetime.now().strftime("%Y-%m-%d %H:%M:%S")


def safe_input(prompt: str = "") -> str:
    try:
        return input(prompt)
    except EOFError:
        return ""
    except KeyboardInterrupt:
        print("\n" + yellow("Тест прерван пользователем (Ctrl+C)."))
        raise


def write_text(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text if text is not None else "", encoding="utf-8", errors="replace")


# ---------------------------------------------------------------------------
# Privacy redaction (enabled by default; strips tokens/keys/phones/emails)
# ---------------------------------------------------------------------------
REDACT_RULES: List[Tuple[re.Pattern[str], str]] = [
    (re.compile(r"\b\d{8,11}:[A-Za-z0-9_-]{30,}\b"), "[REDACTED_BOT_TOKEN]"),
    (re.compile(r"\b(sk-(?:proj-|ant-|live-|test-)?[A-Za-z0-9_-]{16,}|AIza[0-9A-Za-z_-]{20,}|gsk_[A-Za-z0-9_-]{16,}|gh[pousr]_[A-Za-z0-9]{20,})\b"), "[REDACTED_API_KEY]"),
    (re.compile(r"(?i)(Bearer\s+)[A-Za-z0-9._~+/=-]{12,}"), r"\1[REDACTED_BEARER]"),
    (re.compile(r"(?i)(PrivateKey\s*=\s*)[A-Za-z0-9+/=]{20,}"), r"\1[REDACTED_WG_KEY]"),
    (re.compile(r"(?i)(HeaderProtectionKey\s*=\s*)[A-Za-z0-9+/=]{20,}"), r"\1[REDACTED_HPK]"),
    (re.compile(r"(?i)(\b(?:secret|token|password|passwd|api_key|apikey|access_token|refresh_token|authorization|auth_key|cookie)\s*[:=]\s*)([^\s,;\"'&}]{6,})"), r"\1[REDACTED]"),
    (re.compile(r"\b[a-zA-Z0-9-]+\.[a-zA-Z0-9-]+\.workers\.dev\b"), "[REDACTED_WORKER].workers.dev"),
    (re.compile(r"\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b"), "[REDACTED_EMAIL]"),
    # International phone numbers (avoid matching timestamps or long IDs without +)
    (re.compile(r"(?<!\w)\+[1-9]\d{9,14}\b"), "[REDACTED_PHONE]"),
    # Home Wi-Fi / LAN IPv4 is useful, keep 127.0.0.1 and 10./192.168., redact only session secrets
]


def redact(text: str, enabled: bool = True) -> str:
    if not enabled or not text:
        return text
    out = text
    for pat, repl in REDACT_RULES:
        out = pat.sub(repl, out)
    return out


# ---------------------------------------------------------------------------
# ADB helper
# ---------------------------------------------------------------------------
class AdbError(RuntimeError):
    pass


def find_adb(explicit: Optional[str] = None) -> Optional[str]:
    if explicit:
        p = Path(explicit).expanduser()
        if p.is_file():
            return str(p)
        return None
    which = shutil.which("adb")
    if which:
        return which
    exe = "adb.exe" if os.name == "nt" else "adb"
    here = Path(__file__).resolve().parent
    cwd = Path.cwd()
    home = Path.home()
    candidates = [
        here / exe,
        here / "platform-tools" / exe,
        here.parent / "platform-tools" / exe,
        cwd / exe,
        cwd / "platform-tools" / exe,
        home / "platform-tools" / exe,
        home / "Downloads" / "platform-tools" / exe,
        home / "Desktop" / "platform-tools" / exe,
        Path("C:/platform-tools") / exe,
        home / "Android" / "Sdk" / "platform-tools" / exe,
        home / "Library" / "Android" / "sdk" / "platform-tools" / exe,
        Path("/usr/bin/adb"),
        Path("/usr/local/bin/adb"),
        Path("/opt/homebrew/bin/adb"),
    ]
    local_app = os.environ.get("LOCALAPPDATA")
    if local_app:
        candidates.append(Path(local_app) / "Android" / "Sdk" / "platform-tools" / exe)
    android_home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if android_home:
        candidates.append(Path(android_home) / "platform-tools" / exe)
    for c in candidates:
        if c.is_file():
            return str(c)
    return None


class Adb:
    def __init__(self, adb_path: str, serial: Optional[str] = None) -> None:
        self.adb_path = adb_path
        self.serial = serial

    def _base(self, with_serial: bool = True) -> List[str]:
        cmd = [self.adb_path]
        if with_serial and self.serial:
            cmd += ["-s", self.serial]
        return cmd

    def run(
        self,
        args: List[str],
        timeout: int = 30,
        with_serial: bool = True,
        check: bool = False,
    ) -> Tuple[int, str, str]:
        cmd = self._base(with_serial) + args
        try:
            proc = subprocess.run(
                cmd,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
                timeout=timeout,
            )
            out = proc.stdout.decode("utf-8", errors="replace").replace("\r\n", "\n")
            err = proc.stderr.decode("utf-8", errors="replace").replace("\r\n", "\n")
            if check and proc.returncode != 0:
                raise AdbError(f"Command failed ({proc.returncode}): {' '.join(cmd)}\n{err or out}")
            return proc.returncode, out, err
        except subprocess.TimeoutExpired:
            if check:
                raise AdbError(f"Command timed out ({timeout}s): {' '.join(cmd)}")
            return 124, "", f"timeout after {timeout}s"
        except OSError as e:
            if check:
                raise AdbError(str(e))
            return 127, "", str(e)

    def shell(self, cmd_str: str, timeout: int = 30) -> str:
        rc, out, err = self.run(["shell", cmd_str], timeout=timeout)
        if rc == 0:
            return out
        return out + (f"\n[adb rc={rc} stderr={err.strip()}]" if err.strip() else "")

    def shell_ok(self, cmd_str: str, timeout: int = 30) -> Tuple[bool, str]:
        rc, out, err = self.run(["shell", cmd_str], timeout=timeout)
        return rc == 0, (out if rc == 0 else (out + "\n" + err).strip())

    def devices(self) -> List[Tuple[str, str, str]]:
        rc, out, _ = self.run(["devices", "-l"], timeout=15, with_serial=False)
        res: List[Tuple[str, str, str]] = []
        if rc != 0:
            return res
        for line in out.splitlines():
            line = line.strip()
            if not line or line.startswith("List of devices") or line.startswith("*"):
                continue
            parts = line.split(None, 2)
            if len(parts) >= 2:
                res.append((parts[0], parts[1], parts[2] if len(parts) > 2 else ""))
        return res

    def pidof(self, pkg: str) -> Optional[str]:
        out = self.shell(f"pidof -s {pkg} 2>/dev/null || pidof {pkg} 2>/dev/null", timeout=10).strip()
        for tok in out.split():
            if tok.isdigit():
                return tok
        return None


def connect_wizard(adb: Adb, args: argparse.Namespace) -> str:
    adb.run(["start-server"], timeout=20, with_serial=False)

    if args.pair:
        hp, code = args.pair[0], args.pair[1]
        print(f"Привязка (pair) {hp}...")
        rc, out, err = adb.run(["pair", hp, code], timeout=25, with_serial=False)
        print((out or err).strip())

    if args.connect:
        print(f"Подключение {args.connect}...")
        rc, out, err = adb.run(["connect", args.connect], timeout=20, with_serial=False)
        print((out or err).strip())

    if args.serial:
        return args.serial

    while True:
        devs = adb.devices()
        online = [d for d in devs if d[1] == "device"]
        if len(online) == 1:
            s, _, info = online[0]
            print(green(f"Найдено устройство: {s}") + (f"  ({info})" if info else ""))
            if args.non_interactive:
                return s
            ans = safe_input("Использовать его? [Enter = да / n = подключить другое по Wi-Fi]: ").strip().lower()
            if ans in ("", "y", "yes", "д", "да"):
                return s
        elif len(online) > 1:
            if args.non_interactive:
                return online[0][0]
            print("\nНайдено несколько устройств:")
            for i, (s, st, info) in enumerate(online, 1):
                print(f"  {i}) {s}  [{st}]  {info}")
            print("  w) Подключить другое по Wi-Fi")
            pick = safe_input("Выберите номер [1]: ").strip().lower() or "1"
            if pick.isdigit() and 1 <= int(pick) <= len(online):
                return online[int(pick) - 1][0]
        else:
            unauth = [d for d in devs if d[1] == "unauthorized"]
            if unauth:
                print(yellow(f"\nУстройство {unauth[0][0]} в статусе UNAUTHORIZED."))
                print("Посмотрите на экран телефона и нажмите «Разрешить отладку».")
            if args.non_interactive:
                raise AdbError("No online ADB device found. Pass --connect IP:PORT or --serial.")

        print("\n" + hr("-"))
        print(bold("Подключение телефона по Wi-Fi (Android 11-17):"))
        print("1. Телефон и компьютер должны быть в ОДНОЙ сети Wi-Fi.")
        print("2. На телефоне: Настройки -> Параметры разработчика -> Отладка по Wi-Fi -> ВКЛ.")
        print("   (Нажмите прямо на текст «Отладка по Wi-Fi», чтобы открыть экран с IP и портом.)")
        print(hr("-"))
        need_pair = safe_input("Этот компьютер уже привязан к телефону раньше? [Enter = нет, сделать pair / y = уже привязан / r = обновить список]: ").strip().lower()
        if need_pair == "r":
            continue
        if need_pair in ("", "n", "no", "н", "нет"):
            print("\nНа телефоне нажмите «Подключение устройства с помощью кода подключения».")
            hp = safe_input("Введите IP и порт ИЗ ЭТОГО ОКНА (например 192.168.1.42:37123): ").strip()
            code = safe_input("Введите 6-значный код подключения: ").strip()
            if hp and code:
                rc, out, err = adb.run(["pair", hp, code], timeout=25, with_serial=False)
                msg = (out + " " + err).strip()
                if "successfully paired" in msg.lower():
                    print(green("Успешно привязано! " + msg))
                else:
                    print(red("Не удалось привязать: " + msg))
                    continue
        print("\nТеперь посмотрите на ГЛАВНЫЙ экран «Отладка по Wi-Fi» (строка «IP-адрес и порт»).")
        print(yellow("Важно: порт здесь ДРУГОЙ, не тот что был в окне с 6-значным кодом!"))
        chp = safe_input("Введите IP:порт (например 192.168.1.42:41567): ").strip()
        if chp:
            rc, out, err = adb.run(["connect", chp], timeout=20, with_serial=False)
            msg = (out + " " + err).strip()
            if "connected to" in msg.lower():
                print(green("Подключено! " + msg))
            else:
                print(red("Ошибка подключения: " + msg))


# ---------------------------------------------------------------------------
# Background telemetry & logcat
# ---------------------------------------------------------------------------
class TelemetrySampler:
    def __init__(self, adb: Adb, pkg: str, csv_path: Path, interval_s: float = 2.0) -> None:
        self.adb = adb
        self.pkg = pkg
        self.csv_path = csv_path
        self.interval_s = interval_s
        self._stop = threading.Event()
        self._lock = threading.Lock()
        self._scene = "init"
        self._thread: Optional[threading.Thread] = None
        self.rows: List[Dict[str, Any]] = []
        self.pid_history: List[Tuple[str, str, Optional[str]]] = []
        self._last_pid: Optional[str] = None
        self._tick = 0

    def set_scene(self, scene: str) -> None:
        with self._lock:
            self._scene = scene

    def start(self) -> None:
        self.csv_path.parent.mkdir(parents=True, exist_ok=True)
        with self.csv_path.open("w", newline="", encoding="utf-8") as f:
            w = csv.writer(f)
            w.writerow([
                "ts", "elapsed_s", "scene", "pid", "cpu_pct", "threads",
                "pss_kb", "rss_kb", "java_heap_kb", "native_heap_kb", "graphics_kb",
                "views", "activities", "webviews",
                "batt_level", "batt_temp_c", "batt_current_raw", "batt_status",
            ])
        self._t0 = time.monotonic()
        self._thread = threading.Thread(target=self._loop, name="telemetry", daemon=True)
        self._thread.start()

    def stop(self) -> None:
        self._stop.set()
        if self._thread:
            self._thread.join(timeout=6.0)

    def _loop(self) -> None:
        while not self._stop.is_set():
            t_start = time.monotonic()
            try:
                self._sample_once()
            except Exception:
                pass
            spent = time.monotonic() - t_start
            wait = max(0.2, self.interval_s - spent)
            self._stop.wait(wait)

    def _sample_once(self) -> None:
        self._tick += 1
        with self._lock:
            scene = self._scene
        ts = now_iso()
        elapsed = round(time.monotonic() - self._t0, 2)
        want_mem = (self._tick % 3 == 1)

        # Single batched shell command to minimize ADB overhead on device CPU/FPS
        sh_cmd = (
            f"P=$(pidof -s {self.pkg} 2>/dev/null || pidof {self.pkg} 2>/dev/null | tr ' ' '\\n' | head -n 1); "
            f"echo PID:$P; "
            f"if [ -n \"$P\" ]; then "
            f"  echo THR:$(ps -T -p $P 2>/dev/null | wc -l); "
            f"  echo TOP:$(top -b -n 1 -p $P -o PID,%CPU,RSS 2>/dev/null | tail -n 1); "
            f"fi; "
            f"dumpsys battery 2>/dev/null | grep -E 'level:|temperature:|current now:|status:'; "
        )
        if want_mem:
            sh_cmd += (
                f"echo MEMBEGIN; "
                f"dumpsys meminfo {self.pkg} 2>/dev/null | "
                f"grep -E 'Java Heap:|Native Heap:|Graphics:|TOTAL PSS:|Views:|Activities:|WebViews:'; "
                f"echo MEMEND; "
            )
        raw = self.adb.shell(sh_cmd, timeout=12)

        pid: Optional[str] = None
        threads: Optional[int] = None
        cpu_pct: Optional[float] = None
        top_rss_kb: Optional[int] = None
        batt_level: Optional[int] = None
        batt_temp_c: Optional[float] = None
        batt_curr: Optional[str] = None
        batt_status: Optional[str] = None
        mem: Dict[str, int] = {}

        in_mem = False
        for line in raw.splitlines():
            s = line.strip()
            if s == "MEMBEGIN":
                in_mem = True
                continue
            if s == "MEMEND":
                in_mem = False
                continue
            if in_mem:
                _parse_mem_summary_line(s, mem)
                continue
            if s.startswith("PID:"):
                v = s[4:].strip()
                if v.isdigit():
                    pid = v
            elif s.startswith("THR:"):
                v = s[4:].strip()
                if v.isdigit():
                    threads = max(0, int(v) - 1)  # minus header row
            elif s.startswith("TOP:"):
                parts = s[4:].split()
                if len(parts) >= 2 and parts[0].isdigit():
                    try:
                        cpu_pct = float(parts[1].replace(",", ".").rstrip("%"))
                    except ValueError:
                        pass
                if len(parts) >= 3:
                    top_rss_kb = _parse_size_kb(parts[2])
            elif s.startswith("level:"):
                v = s.split(":", 1)[1].strip()
                if v.isdigit():
                    batt_level = int(v)
            elif s.startswith("temperature:"):
                v = s.split(":", 1)[1].strip()
                try:
                    batt_temp_c = round(int(v) / 10.0, 1)
                except ValueError:
                    pass
            elif s.startswith("current now:"):
                batt_curr = s.split(":", 1)[1].strip()
            elif s.startswith("status:"):
                batt_status = s.split(":", 1)[1].strip()

        if pid != self._last_pid:
            self.pid_history.append((ts, scene, pid))
            self._last_pid = pid

        row = {
            "ts": ts,
            "elapsed_s": elapsed,
            "scene": scene,
            "pid": pid or "",
            "cpu_pct": cpu_pct,
            "threads": threads,
            "pss_kb": mem.get("pss_kb"),
            "rss_kb": mem.get("rss_kb") or top_rss_kb,
            "java_heap_kb": mem.get("java_heap_kb"),
            "native_heap_kb": mem.get("native_heap_kb"),
            "graphics_kb": mem.get("graphics_kb"),
            "views": mem.get("views"),
            "activities": mem.get("activities"),
            "webviews": mem.get("webviews"),
            "batt_level": batt_level,
            "batt_temp_c": batt_temp_c,
            "batt_current_raw": batt_curr or "",
            "batt_status": batt_status or "",
        }
        with self._lock:
            self.rows.append(row)
        with self.csv_path.open("a", newline="", encoding="utf-8") as f:
            w = csv.writer(f)
            w.writerow([
                row["ts"], row["elapsed_s"], row["scene"], row["pid"],
                "" if cpu_pct is None else f"{cpu_pct:.1f}",
                "" if threads is None else threads,
                "" if row["pss_kb"] is None else row["pss_kb"],
                "" if row["rss_kb"] is None else row["rss_kb"],
                "" if row["java_heap_kb"] is None else row["java_heap_kb"],
                "" if row["native_heap_kb"] is None else row["native_heap_kb"],
                "" if row["graphics_kb"] is None else row["graphics_kb"],
                "" if row["views"] is None else row["views"],
                "" if row["activities"] is None else row["activities"],
                "" if row["webviews"] is None else row["webviews"],
                "" if batt_level is None else batt_level,
                "" if batt_temp_c is None else batt_temp_c,
                row["batt_current_raw"],
                row["batt_status"],
            ])


def _parse_size_kb(tok: str) -> Optional[int]:
    m = re.match(r"^(\d+(?:\.\d+)?)([KMGkmg]?)$", tok.strip())
    if not m:
        return None
    val = float(m.group(1))
    unit = m.group(2).upper()
    if unit == "G":
        return int(val * 1024 * 1024)
    if unit == "M":
        return int(val * 1024)
    return int(val)


def _parse_mem_summary_line(s: str, mem: Dict[str, int]) -> None:
    m = re.match(r"^Java Heap:\s*(\d+)", s)
    if m:
        mem["java_heap_kb"] = int(m.group(1))
        return
    m = re.match(r"^Native Heap:\s*(\d+)", s)
    if m:
        mem["native_heap_kb"] = int(m.group(1))
        return
    m = re.match(r"^Graphics:\s*(\d+)", s)
    if m:
        mem["graphics_kb"] = int(m.group(1))
        return
    m = re.match(r"^TOTAL PSS:\s*(\d+)\s+TOTAL RSS:\s*(\d+)", s)
    if m:
        mem["pss_kb"] = int(m.group(1))
        mem["rss_kb"] = int(m.group(2))
        return
    m = re.search(r"\bViews:\s*(\d+)", s)
    if m:
        mem["views"] = int(m.group(1))
    m = re.search(r"\bViewRootImpl:\s*(\d+)", s)
    if m:
        mem["view_root_impl"] = int(m.group(1))
    m = re.search(r"\bActivities:\s*(\d+)", s)
    if m:
        mem["activities"] = int(m.group(1))
    m = re.search(r"\bWebViews:\s*(\d+)", s)
    if m:
        mem["webviews"] = int(m.group(1))
    m = re.search(r"\bAppContexts:\s*(\d+)", s)
    if m:
        mem["app_contexts"] = int(m.group(1))


class LogcatRecorder:
    def __init__(self, adb: Adb, out_path: Path) -> None:
        self.adb = adb
        self.out_path = out_path
        self._proc: Optional[subprocess.Popen[bytes]] = None
        self._fh = None

    def start(self) -> None:
        self.adb.run(["logcat", "-b", "all", "-G", "4M"], timeout=10)
        self.adb.run(["logcat", "-b", "all", "-c"], timeout=10)
        self.out_path.parent.mkdir(parents=True, exist_ok=True)
        self._fh = self.out_path.open("wb")
        cmd = self.adb._base(True) + ["logcat", "-b", "main,system,crash", "-v", "threadtime"]
        try:
            self._proc = subprocess.Popen(cmd, stdout=self._fh, stderr=subprocess.DEVNULL)
        except OSError:
            self._proc = None

    def stop(self) -> None:
        if self._proc is not None:
            try:
                self._proc.terminate()
                self._proc.wait(timeout=3)
            except Exception:
                try:
                    self._proc.kill()
                except Exception:
                    pass
            self._proc = None
        if self._fh is not None:
            try:
                self._fh.flush()
                self._fh.close()
            except Exception:
                pass
            self._fh = None


# ---------------------------------------------------------------------------
# Parsers: gfxinfo framestats, meminfo, startup, display, logcat
# ---------------------------------------------------------------------------
def percentile(vals: List[float], p: float) -> Optional[float]:
    if not vals:
        return None
    s = sorted(vals)
    if len(s) == 1:
        return round(s[0], 2)
    k = (len(s) - 1) * (p / 100.0)
    f = int(k)
    c = min(len(s) - 1, f + 1)
    return round(s[f] + (s[c] - s[f]) * (k - f), 2)


def parse_gfxinfo(text: str) -> Dict[str, Any]:
    info: Dict[str, Any] = {
        "total_frames": 0,
        "janky_frames": 0,
        "janky_pct": 0.0,
        "janky_legacy_frames": None,
        "p50_ms": None,
        "p90_ms": None,
        "p95_ms": None,
        "p99_ms": None,
        "gpu_p50_ms": None,
        "gpu_p90_ms": None,
        "gpu_p95_ms": None,
        "gpu_p99_ms": None,
        "missed_vsync": 0,
        "high_input_latency": 0,
        "slow_ui_thread": 0,
        "slow_bitmap_uploads": 0,
        "slow_issue_draw": 0,
        "deadline_missed": 0,
        "pipeline_stages_ms": {},
        "profiledata_rows": 0,
    }
    if not text:
        return info

    def grab_int(pat: str) -> Optional[int]:
        m = re.search(pat, text)
        return int(m.group(1)) if m else None

    tf = grab_int(r"Total frames rendered:\s*(\d+)")
    if tf is not None:
        info["total_frames"] = tf
    mj = re.search(r"Janky frames:\s*(\d+)\s*\(([\d.,]+)%\)", text)
    if mj:
        info["janky_frames"] = int(mj.group(1))
        info["janky_pct"] = float(mj.group(2).replace(",", "."))
    mjl = re.search(r"Janky frames \(legacy\):\s*(\d+)\s*\(([\d.,]+)%\)", text)
    if mjl:
        info["janky_legacy_frames"] = int(mjl.group(1))

    for k, pat in [
        ("p50_ms", r"50th percentile:\s*(\d+)ms"),
        ("p90_ms", r"90th percentile:\s*(\d+)ms"),
        ("p95_ms", r"95th percentile:\s*(\d+)ms"),
        ("p99_ms", r"99th percentile:\s*(\d+)ms"),
        ("gpu_p50_ms", r"50th gpu percentile:\s*(\d+)ms"),
        ("gpu_p90_ms", r"90th gpu percentile:\s*(\d+)ms"),
        ("gpu_p95_ms", r"95th gpu percentile:\s*(\d+)ms"),
        ("gpu_p99_ms", r"99th gpu percentile:\s*(\d+)ms"),
        ("missed_vsync", r"Number Missed Vsync:\s*(\d+)"),
        ("high_input_latency", r"Number High input latency:\s*(\d+)"),
        ("slow_ui_thread", r"Number Slow UI thread:\s*(\d+)"),
        ("slow_bitmap_uploads", r"Number Slow bitmap uploads:\s*(\d+)"),
        ("slow_issue_draw", r"Number Slow issue draw commands:\s*(\d+)"),
        ("deadline_missed", r"Number Frame deadline missed:\s*(\d+)"),
    ]:
        v = grab_int(pat)
        if v is not None:
            info[k] = v

    # Parse ---PROFILEDATA--- CSV using header names (compatible with Android 11..17)
    lines = text.splitlines()
    in_pd = False
    header: Optional[List[str]] = None
    buckets: Dict[str, List[float]] = {
        "vsync_delay": [],
        "input": [],
        "animation": [],
        "layout_measure": [],
        "draw_ui": [],
        "sync_queue_wait": [],
        "sync_upload": [],
        "issue_draw_cmds": [],
        "swap_buffers": [],
        "total_cpu": [],
        "gpu_total": [],
    }
    valid_rows = 0
    for line in lines:
        s = line.strip()
        if s == "---PROFILEDATA---":
            in_pd = not in_pd
            header = None
            continue
        if not in_pd or not s:
            continue
        if s.startswith("Flags,"):
            header = [h.strip() for h in s.rstrip(",").split(",")]
            continue
        if header is None:
            continue
        parts = s.rstrip(",").split(",")
        if len(parts) < 10:
            continue
        idx = {name: i for i, name in enumerate(header) if i < len(parts)}

        def col(name: str) -> Optional[int]:
            i = idx.get(name)
            if i is None:
                return None
            try:
                return int(parts[i])
            except ValueError:
                return None

        flags = col("Flags")
        if flags is None or (flags & 1) != 0:
            continue
        valid_rows += 1

        def diff_ms(a: str, b: str, target: str, cap_ms: float = 2000.0) -> None:
            va, vb = col(a), col(b)
            if va is not None and vb is not None and va > 0 and vb >= va:
                d = (vb - va) / 1_000_000.0
                if 0.0 <= d <= cap_ms:
                    buckets[target].append(d)

        diff_ms("IntendedVsync", "Vsync", "vsync_delay")
        diff_ms("HandleInputStart", "AnimationStart", "input")
        diff_ms("AnimationStart", "PerformTraversalsStart", "animation")
        diff_ms("PerformTraversalsStart", "DrawStart", "layout_measure")
        diff_ms("DrawStart", "SyncQueued", "draw_ui")
        diff_ms("SyncQueued", "SyncStart", "sync_queue_wait")
        diff_ms("SyncStart", "IssueDrawCommandsStart", "sync_upload")
        diff_ms("IssueDrawCommandsStart", "SwapBuffers", "issue_draw_cmds")
        diff_ms("SwapBuffers", "FrameCompleted", "swap_buffers")
        diff_ms("IntendedVsync", "FrameCompleted", "total_cpu")
        if "GpuCompleted" in idx:
            diff_ms("IssueDrawCommandsStart", "GpuCompleted", "gpu_total")

    info["profiledata_rows"] = valid_rows
    stages_out: Dict[str, Dict[str, Any]] = {}
    for name, vals in buckets.items():
        if vals:
            stages_out[name] = {
                "p50": percentile(vals, 50),
                "p90": percentile(vals, 90),
                "max": round(max(vals), 2),
                "avg": round(statistics.mean(vals), 2),
            }
    info["pipeline_stages_ms"] = stages_out
    return info


def parse_meminfo(text: str) -> Dict[str, Any]:
    mem: Dict[str, int] = {}
    for line in text.splitlines():
        _parse_mem_summary_line(line.strip(), mem)
    # Also grab EGL/GL mtrack / Dalvik Heap from table if present
    for key, pat in [
        ("egl_mtrack_kb", r"(?m)^\s+EGL mtrack\s+(\d+)"),
        ("gl_mtrack_kb", r"(?m)^\s+GL mtrack\s+(\d+)"),
        ("gfx_dev_kb", r"(?m)^\s+Gfx dev\s+(\d+)"),
        ("code_kb", r"(?m)^\s*Code:\s*(\d+)"),
        ("stack_kb", r"(?m)^\s*Stack:\s*(\d+)"),
        ("system_kb", r"(?m)^\s*System:\s*(\d+)"),
    ]:
        m = re.search(pat, text)
        if m:
            mem[key] = int(m.group(1))
    return mem


def parse_am_start(text: str) -> Dict[str, Any]:
    res: Dict[str, Any] = {"raw": text.strip()}
    for k in ("Status", "LaunchState", "Activity", "TotalTime", "WaitTime"):
        m = re.search(rf"^{k}:\s*(.+)$", text, re.MULTILINE)
        if m:
            v = m.group(1).strip()
            res[k] = int(v) if v.isdigit() else v
    return res


def parse_display_refresh(text: str) -> Dict[str, Any]:
    res: Dict[str, Any] = {}
    m = re.search(r"mActiveModeId=(\d+)", text)
    if m:
        res["active_mode_id"] = int(m.group(1))
    modes = re.findall(r"DisplayModeRecord\{mMode=\{id=(\d+),\s*width=(\d+),\s*height=(\d+),\s*fps=([\d.]+)", text)
    if modes:
        res["modes"] = [
            {"id": int(a), "w": int(b), "h": int(c), "fps": round(float(d), 1)}
            for a, b, c, d in modes[:12]
        ]
        if "active_mode_id" in res:
            for md in res["modes"]:
                if md["id"] == res["active_mode_id"]:
                    res["active_fps"] = md["fps"]
                    break
    if "active_fps" not in res:
        mf = re.search(r"renderFrameRate=([\d.]+)", text) or re.search(r"fps=([\d.]+)", text)
        if mf:
            res["active_fps"] = round(float(mf.group(1)), 1)
    return res


def split_and_redact_logcat(
    raw_path: Path,
    out_dir: Path,
    pkg: str,
    known_pids: List[str],
    do_redact: bool,
) -> Dict[str, int]:
    counts = {
        "total_lines": 0,
        "errors_lines": 0,
        "fatal_count": 0,
        "anr_count": 0,
        "native_crash_count": 0,
        "davey_count": 0,
        "davey_max_ms": 0,
        "choreographer_skipped_lines": 0,
        "choreographer_max_skipped": 0,
        "strictmode_count": 0,
        "proxy_lines": 0,
        "proxy_warp_rotate_count": 0,
        "proxy_warp_upgrade_count": 0,
        "proxy_warp_duplex_stall_hits": 0,
        "gc_lines": 0,
        "hwui_lines": 0,
        "app_lines": 0,
    }
    if not raw_path.exists():
        return counts

    pid_set = set(p for p in known_pids if p and p.isdigit())
    err_lines: List[str] = []
    proxy_lines: List[str] = []
    gc_lines: List[str] = []
    hwui_lines: List[str] = []
    app_lines: List[str] = []

    pat_err = re.compile(
        r"FATAL EXCEPTION|AndroidRuntime|SIGSEGV|SIGABRT|SIGBUS|Build fingerprint:|"
        r"ANR in|OutOfMemoryError|StrictMode|Watchdog|tombstoned|DEBUG\s*:|"
        r"System\.err|SQLite|DeadObjectException|TransactionTooLargeException|"
        r"ClassNotFoundException|NoSuchMethodError|VerifyError|UnsatisfiedLinkError|"
        r"Davey!|Skipped \d+ frames!|Failed to load|crash"
    )
    pat_proxy = re.compile(
        r"TgWsProxy|IosgramByeDPI|iosgram ws-proxy|AWG/WARP|awg_warp|WATCHDOG_WARP|"
        r"WARP_UPGRADE|WARP_INIT|WARP_DUPLEX|WARP_CONFIG|ConfigureAWGWarp|byedpi|chunk_relay",
        re.IGNORECASE,
    )
    pat_gc = re.compile(r"\b(GC|WaitForGcToComplete|ProfileSaver|dex2oat|Alloc concurrent|Background concurrent|Explicit concurrent)\b")
    pat_hwui = re.compile(r"OpenGLRenderer|HWUI|RenderThread|Skia|BlastBufferQueue|Davey!|SurfaceFlinger|Xclipse|Mali|Adreno|Vulkan|GraphicBuffer|Choreographer|ViewRootImpl|InputDispatcher")
    pat_davey = re.compile(r"Davey!\s*duration=(\d+)ms")
    pat_skip = re.compile(r"Skipped\s+(\d+)\s+frames!")

    with raw_path.open("r", encoding="utf-8", errors="replace") as f:
        for line in f:
            counts["total_lines"] += 1
            parts = line.split(None, 5)
            pid = parts[2] if len(parts) >= 3 else ""
            is_app_pid = pid in pid_set
            is_app_text = pkg in line

            if pat_proxy.search(line):
                counts["proxy_lines"] += 1
                if "WATCHDOG_WARP_ROTATE" in line:
                    counts["proxy_warp_rotate_count"] += 1
                if "WARP_UPGRADE_AWG31" in line:
                    counts["proxy_warp_upgrade_count"] += 1
                if "bytes_down=0" in line and "mtproto_duplex_verified=false" in line:
                    counts["proxy_warp_duplex_stall_hits"] += 1
                proxy_lines.append(line)

            if is_app_pid or is_app_text or "AndroidRuntime" in line or "DEBUG" in line or "ANR in" in line:
                if is_app_pid or is_app_text:
                    counts["app_lines"] += 1
                    if len(app_lines) < 25000:
                        app_lines.append(line)
                if pat_err.search(line):
                    counts["errors_lines"] += 1
                    if "FATAL EXCEPTION" in line:
                        counts["fatal_count"] += 1
                    if "ANR in" in line:
                        counts["anr_count"] += 1
                    if "SIGSEGV" in line or "SIGABRT" in line or "SIGBUS" in line:
                        counts["native_crash_count"] += 1
                    if "StrictMode" in line:
                        counts["strictmode_count"] += 1
                    md = pat_davey.search(line)
                    if md and (is_app_pid or is_app_text):
                        counts["davey_count"] += 1
                        counts["davey_max_ms"] = max(counts["davey_max_ms"], int(md.group(1)))
                    ms = pat_skip.search(line)
                    if ms and (is_app_pid or is_app_text):
                        counts["choreographer_skipped_lines"] += 1
                        counts["choreographer_max_skipped"] = max(counts["choreographer_max_skipped"], int(ms.group(1)))
                    if len(err_lines) < 8000:
                        err_lines.append(line)
                if (is_app_pid or is_app_text) and pat_gc.search(line):
                    counts["gc_lines"] += 1
                    if len(gc_lines) < 5000:
                        gc_lines.append(line)
                if (is_app_pid or is_app_text) and pat_hwui.search(line):
                    counts["hwui_lines"] += 1
                    if len(hwui_lines) < 8000:
                        hwui_lines.append(line)

    write_text(out_dir / "logcat_errors.txt", redact("".join(err_lines), do_redact))
    write_text(out_dir / "logcat_proxy.txt", redact("".join(proxy_lines[-6000:]), do_redact))
    write_text(out_dir / "logcat_art_gc.txt", redact("".join(gc_lines[-4000:]), do_redact))
    write_text(out_dir / "logcat_hwui_pipeline.txt", redact("".join(hwui_lines[-6000:]), do_redact))
    write_text(out_dir / "logcat_app_tail.txt", redact("".join(app_lines[-12000:]), do_redact))
    return counts


# ---------------------------------------------------------------------------
# Guided scenes definition
# ---------------------------------------------------------------------------
SCENES: List[Dict[str, Any]] = [
    {
        "id": "01_chats_scroll",
        "title": "Список чатов и вкладки/папки",
        "quick": True,
        "auto_wait_s": 0,
        "instructions": (
            "Откройте главный экран чатов.\n"
            "  - Быстро полистайте список чатов вверх-вниз ~10 секунд.\n"
            "  - Переключитесь между 2-3 вкладками/папками и нижней панелью.\n"
            "Когда закончите, нажмите Enter."
        ),
    },
    {
        "id": "02_chat_heavy",
        "title": "Тяжёлый чат/канал (фото, видео, стикеры, подарки)",
        "quick": True,
        "auto_wait_s": 0,
        "instructions": (
            "Откройте активный канал/чат с медиа, стикерами или подарками.\n"
            "  - Полистайте ленту вверх-вниз ~15 секунд.\n"
            "  - Откройте 1-2 фото и закройте свайпом.\n"
            "Когда закончите, нажмите Enter."
        ),
    },
    {
        "id": "03_profile_v2_avatars",
        "title": "Профиль (Profile v2), свайп аватарок и PhotoViewer",
        "quick": True,
        "auto_wait_s": 0,
        "instructions": (
            "Откройте профиль с несколькими аватарками (можно свой).\n"
            "  - Свайпните аватарки влево-вправо (проверьте, нет ли вспышки инициалов).\n"
            "  - Нажмите на аватарку (PhotoViewer), свайпните там и закройте (не чёрная ли?).\n"
            "  - Полистайте профиль вверх-вниз (проверьте зазор между аватаркой и вкладками).\n"
            "  - Если есть профиль без аватарки, загляните и туда на секунду.\n"
            "Когда закончите, нажмите Enter."
        ),
    },
    {
        "id": "04_media_music",
        "title": "Музыка / плеер / аудио",
        "quick": False,
        "auto_wait_s": 0,
        "instructions": (
            "Включите любой трек или голосовое (можно в разделе Музыка).\n"
            "  - Перемотайте ползунком 2-3 раза, откройте/закройте мини-плеер.\n"
            "  - Поставьте на паузу в конце.\n"
            "Когда закончите, нажмите Enter (или 's', если хотите пропустить)."
        ),
    },
    {
        "id": "05_assistant_dialog",
        "title": "Ассистент iOSgram (нативный диалог-бот)",
        "quick": False,
        "auto_wait_s": 0,
        "instructions": (
            "Откройте диалог «iOSgram Ассистент» (в списке чатов или меню).\n"
            "  - Проверьте баннер/описание, откройте меню команд, откройте профиль ассистента.\n"
            "  - Вернитесь в список чатов.\n"
            "Когда закончите, нажмите Enter (или 's', если пропустить)."
        ),
    },
    {
        "id": "06_browser_quicklook",
        "title": "Встроенный браузер и AdBlock",
        "quick": False,
        "auto_wait_s": 0,
        "instructions": (
            "Откройте любую веб-ссылку внутри iOSgram (желательно сайт с рекламой).\n"
            "  - Поскролльте страницу ~10 секунд, нажмите кнопки панели и закройте браузер.\n"
            "Когда закончите, нажмите Enter (или 's', если пропустить)."
        ),
    },
    {
        "id": "07_proxy_warp",
        "title": "WS-прокси / WARP (AWG 3.1)",
        "quick": True,
        "auto_wait_s": 0,
        "instructions": (
            "Откройте настройки WS-прокси.\n"
            "  - Посмотрите статус WARP и «Маскировка WARP» (должно быть AWG 3.1).\n"
            "  - Нажмите «Проверить соединение» (или «Проверить и автоподобрать», если не работает).\n"
            "  - Необязательно: нажмите «Сохранить лог в файл (.txt)».\n"
            "Когда закончите, нажмите Enter."
        ),
    },
    {
        "id": "08_idle_foreground",
        "title": "Простой на открытом экране (паразитная отрисовка/CPU)",
        "quick": False,
        "auto_wait_s": 15,
        "instructions": (
            "Оставьте открытым обычный список чатов и НЕ ТРОГАЙТЕ экран.\n"
            "Нажмите Enter — скрипт сам подождёт 15 секунд."
        ),
    },
    {
        "id": "09_background_doze",
        "title": "Фоновая работа (свёрнутое приложение)",
        "quick": False,
        "auto_wait_s": 20,
        "is_background": True,
        "instructions": (
            "Нажмите Enter — скрипт сам свернёт iOSgram на рабочий стол,\n"
            "подождёт 20 секунд (проверит CPU/потоки/будильники в фоне) и вернёт обратно."
        ),
    },
]


# ---------------------------------------------------------------------------
# Summary & automated diagnostic flags
# ---------------------------------------------------------------------------
def mb(kb: Optional[int]) -> str:
    if kb is None:
        return "-"
    return f"{kb / 1024.0:.1f} MB"


def build_summary(report: Dict[str, Any]) -> Tuple[List[Dict[str, str]], str]:
    flags: List[Dict[str, str]] = []
    env = report.get("env", {})
    startup = report.get("startup", {})
    scenes = report.get("scenes", [])
    logs = report.get("log_stats", {})
    mem_delta = report.get("memory_delta", {})
    active_fps = env.get("display", {}).get("active_fps") or 60.0
    jank_warn = 8.0 if active_fps >= 90 else 5.0

    dex = (env.get("dexopt_status") or "").lower()
    if any(tok in dex for tok in ("verify", "extract", "run-from-apk", "quicken")):
        flags.append({
            "severity": "WARN",
            "code": "ART_NOT_COMPILED",
            "detail": f"Профиль ART ещё не скомпилирован ({env.get('dexopt_status', '').strip()[:120]}). После свежей установки APK возможны лаги и долгий старт; выполните: adb shell cmd package compile -m speed-profile -f {report['package']}",
        })

    if env.get("batt_charging_at_start"):
        flags.append({
            "severity": "INFO",
            "code": "ON_CHARGER",
            "detail": "Телефон был на зарядке — счётчики расхода батареи batterystats могут быть неполными (для точного теста батареи запускайте без кабеля).",
        })

    if env.get("power_save_mode") == "1":
        flags.append({
            "severity": "INFO",
            "code": "POWER_SAVE_ON",
            "detail": "Включён режим энергосбережения — частоты CPU и 120 Гц могут быть ограничены системой.",
        })

    cold_times = [c.get("TotalTime") for c in startup.get("cold", []) if isinstance(c.get("TotalTime"), int)]
    if cold_times and min(cold_times) > 1200:
        flags.append({
            "severity": "WARN",
            "code": "SLOW_COLD_START",
            "detail": f"Холодный старт {cold_times} мс (> 1200 мс).",
        })

    for sc in scenes:
        if sc.get("skipped"):
            continue
        gfx = sc.get("gfx", {})
        sid = sc["id"]
        tf = gfx.get("total_frames", 0)
        jp = gfx.get("janky_pct", 0.0)
        if sid == "08_idle_foreground":
            if tf > 20:
                flags.append({
                    "severity": "WARN",
                    "code": "IDLE_REDRAW",
                    "detail": f"В статичном простое за {sc.get('duration_s')} с отрисовано {tf} кадров — возможен паразитный invalidate() / анимация.",
                })
            avg_cpu = sc.get("telemetry", {}).get("cpu_avg")
            if avg_cpu is not None and avg_cpu > 6.0:
                flags.append({
                    "severity": "WARN",
                    "code": "IDLE_CPU_HIGH",
                    "detail": f"Высокий CPU в простое на переднем плане: средн. {avg_cpu:.1f}%.",
                })
        elif sid == "09_background_doze":
            avg_cpu = sc.get("telemetry", {}).get("cpu_avg")
            if avg_cpu is not None and avg_cpu > 3.5:
                flags.append({
                    "severity": "WARN",
                    "code": "BG_CPU_HIGH",
                    "detail": f"Высокий CPU в фоне (свёрнуто): средн. {avg_cpu:.1f}%.",
                })
        elif tf >= 30 and jp >= jank_warn:
            stages = gfx.get("pipeline_stages_ms", {})
            top_stage = ""
            if stages:
                ranked = sorted(
                    ((k, v.get("p90", 0) or 0) for k, v in stages.items() if k not in ("total_cpu", "gpu_total")),
                    key=lambda x: x[1],
                    reverse=True,
                )
                if ranked:
                    top_stage = f", самая тяжёлая стадия p90: {ranked[0][0]}={ranked[0][1]} ms"
            flags.append({
                "severity": "WARN" if jp < 20 else "ERROR",
                "code": f"HIGH_JANK_{sid.upper()}",
                "detail": f"{sc['title']}: jank {jp:.1f}% ({gfx.get('janky_frames')}/{tf}), p95={gfx.get('p95_ms')} ms, p99={gfx.get('p99_ms')} ms{top_stage}.",
            })

        if sc.get("user_note"):
            flags.append({
                "severity": "USER_BUG",
                "code": f"USER_REPORT_{sid.upper()}",
                "detail": f"{sc['title']}: {sc['user_note']}",
            })

    pss_d = mem_delta.get("pss_kb")
    if isinstance(pss_d, int) and pss_d > 140 * 1024:
        flags.append({
            "severity": "WARN",
            "code": "MEMORY_GROWTH",
            "detail": f"TOTAL PSS вырос на +{mb(pss_d)} за время теста (Graphics: {mem_delta.get('graphics_kb', 0) // 1024:+d} MB, Native: {mem_delta.get('native_heap_kb', 0) // 1024:+d} MB).",
        })
    wv_end = report.get("mem_final", {}).get("webviews")
    if isinstance(wv_end, int) and wv_end >= 2:
        flags.append({
            "severity": "INFO",
            "code": "WEBVIEWS_ALIVE",
            "detail": f"К концу теста в памяти осталось {wv_end} WebView (проверить освобождение IosgramBrowser).",
        })

    if logs.get("fatal_count", 0) > 0 or logs.get("anr_count", 0) > 0 or logs.get("native_crash_count", 0) > 0:
        flags.append({
            "severity": "ERROR",
            "code": "CRASH_OR_ANR",
            "detail": f"Найдены сбои в logcat: FATAL={logs.get('fatal_count')}, ANR={logs.get('anr_count')}, native={logs.get('native_crash_count')} (см. logcat_errors.txt).",
        })
    if logs.get("davey_count", 0) > 0:
        flags.append({
            "severity": "WARN",
            "code": "DAVEY_FREEZE",
            "detail": f"Зафиксировано {logs.get('davey_count')} длинных фризов Davey! (макс. {logs.get('davey_max_ms')} мс).",
        })
    if logs.get("proxy_warp_duplex_stall_hits", 0) > 0 or logs.get("proxy_warp_rotate_count", 0) > 0:
        flags.append({
            "severity": "INFO",
            "code": "WARP_ACTIVITY",
            "detail": f"WARP в логе: upgrades={logs.get('proxy_warp_upgrade_count')}, auto-rotates={logs.get('proxy_warp_rotate_count')}, zero-downlink_hits={logs.get('proxy_warp_duplex_stall_hits')}.",
        })
    max_temp = report.get("telemetry_overall", {}).get("temp_max_c")
    if isinstance(max_temp, (int, float)) and max_temp >= 42.0:
        flags.append({
            "severity": "WARN",
            "code": "THERMAL_HIGH",
            "detail": f"Температура батареи достигала {max_temp:.1f}°C (возможен троттлинг).",
        })

    # Markdown rendering
    md: List[str] = []
    md.append(f"# iOSgram Device Diagnostic Report")
    md.append("")
    md.append(f"- **Generated:** {report['generated_at']} (script v{SCRIPT_VERSION})")
    md.append(f"- **Package:** `{report['package']}` (`{env.get('version_name', '?')}`, code `{env.get('version_code', '?')}`)")
    md.append(f"- **Device:** `{env.get('manufacturer', '')} {env.get('model', '')}` (Android `{env.get('android_release', '?')}`, API `{env.get('sdk_int', '?')}`, SoC `{env.get('soc', '?')}`)")
    md.append(f"- **Display:** `{active_fps} Hz`, `{env.get('wm_size', '?')}`, `{env.get('wm_density', '?')}`")
    md.append(f"- **HWUI / Renderer:** `{env.get('hwui_renderer', 'default')}`")
    md.append(f"- **ART dexopt:** `{env.get('dexopt_status', 'unknown')}`")
    md.append(f"- **Standby bucket:** `{env.get('standby_bucket', '?')}`, battery optimization whitelisted: `{env.get('doze_whitelisted', '?')}`, power save: `{env.get('power_save_mode', '?')}`")
    md.append(f"- **Privacy redaction:** `{report['redacted']}`")
    md.append("")

    md.append("## Automated Findings")
    if not flags:
        md.append("- **OK:** Критических просадок, крашей, ANR и явных утечек не обнаружено.")
    else:
        for fl in flags:
            md.append(f"- **[{fl['severity']}] `{fl['code']}`:** {fl['detail']}")
    md.append("")

    md.append("## Startup Times")
    md.append(f"- Launcher component: `{startup.get('component', '?')}`")
    for i, c in enumerate(startup.get("cold", []), 1):
        md.append(f"- Cold #{i}: `TotalTime={c.get('TotalTime', '?')} ms`, `WaitTime={c.get('WaitTime', '?')} ms`, `LaunchState={c.get('LaunchState', '?')}`")
    w = startup.get("warm")
    if w:
        md.append(f"- Warm/Hot: `TotalTime={w.get('TotalTime', '?')} ms`, `WaitTime={w.get('WaitTime', '?')} ms`, `LaunchState={w.get('LaunchState', '?')}`")
    md.append("")

    md.append("## Scene Rendering & Resource Summary")
    md.append("| Scene | Dur (s) | Frames | Jank % | P50/P90/P95/P99 (ms) | GPU P90/P99 | CPU avg/max % | PSS end | Graphics | Top pipeline stage (p90 ms) | Note |")
    md.append("|---|---:|---:|---:|---|---|---|---:|---:|---|---|")
    for sc in scenes:
        if sc.get("skipped"):
            md.append(f"| `{sc['id']}` | - | - | - | skipped | - | - | - | - | - | skipped |")
            continue
        g = sc.get("gfx", {})
        t = sc.get("telemetry", {})
        m_end = sc.get("mem_after", {})
        stages = g.get("pipeline_stages_ms", {})
        top_st = "-"
        if stages:
            ranked = sorted(
                ((k, v.get("p90") or 0) for k, v in stages.items() if k not in ("total_cpu", "gpu_total")),
                key=lambda x: x[1],
                reverse=True,
            )[:2]
            top_st = ", ".join(f"{k}={v}" for k, v in ranked)
        pcts = f"{g.get('p50_ms','-') if g.get('p50_ms') is not None else '-'}/{g.get('p90_ms','-') if g.get('p90_ms') is not None else '-'}/{g.get('p95_ms','-') if g.get('p95_ms') is not None else '-'}/{g.get('p99_ms','-') if g.get('p99_ms') is not None else '-'}"
        gpcts = f"{g.get('gpu_p90_ms') if g.get('gpu_p90_ms') is not None else '-'}/{g.get('gpu_p99_ms') if g.get('gpu_p99_ms') is not None else '-'}"
        cpu_s = f"{t.get('cpu_avg') if t.get('cpu_avg') is not None else '-'}/{t.get('cpu_max') if t.get('cpu_max') is not None else '-'}"
        note = (sc.get("user_note") or "").replace("|", "/")
        md.append(
            f"| `{sc['id']}` | {sc.get('duration_s','-')} | {g.get('total_frames',0)} | {g.get('janky_pct',0):.1f}% | "
            f"{pcts} | {gpcts} | {cpu_s} | {mb(m_end.get('pss_kb'))} | {mb(m_end.get('graphics_kb'))} | {top_st} | {note} |"
        )
    md.append("")

    md.append("## Jank Causes Breakdown")
    md.append("| Scene | MissedVsync | HighInput | SlowUI | SlowBitmapUpload | SlowIssueDraw | DeadlineMissed |")
    md.append("|---|---:|---:|---:|---:|---:|---:|")
    for sc in scenes:
        if sc.get("skipped"):
            continue
        g = sc.get("gfx", {})
        md.append(
            f"| `{sc['id']}` | {g.get('missed_vsync',0)} | {g.get('high_input_latency',0)} | "
            f"{g.get('slow_ui_thread',0)} | {g.get('slow_bitmap_uploads',0)} | {g.get('slow_issue_draw',0)} | {g.get('deadline_missed',0)} |"
        )
    md.append("")

    md.append("## Memory & Battery Delta")
    md.append(f"- Baseline PSS: `{mb(report.get('mem_baseline', {}).get('pss_kb'))}` -> Final PSS: `{mb(report.get('mem_final', {}).get('pss_kb'))}` (delta `{mem_delta.get('pss_kb', 0) // 1024:+d} MB`)")
    md.append(f"- Graphics: `{mb(report.get('mem_baseline', {}).get('graphics_kb'))}` -> `{mb(report.get('mem_final', {}).get('graphics_kb'))}`")
    md.append(f"- Native Heap: `{mb(report.get('mem_baseline', {}).get('native_heap_kb'))}` -> `{mb(report.get('mem_final', {}).get('native_heap_kb'))}`")
    md.append(f"- Java Heap: `{mb(report.get('mem_baseline', {}).get('java_heap_kb'))}` -> `{mb(report.get('mem_final', {}).get('java_heap_kb'))}`")
    md.append(f"- Views / Activities / WebViews (final): `{report.get('mem_final', {}).get('views', '?')}` / `{report.get('mem_final', {}).get('activities', '?')}` / `{report.get('mem_final', {}).get('webviews', '?')}`")
    ov = report.get("telemetry_overall", {})
    md.append(f"- Battery: `{ov.get('batt_start', '?')}%` -> `{ov.get('batt_end', '?')}%`, Temp: `{ov.get('temp_start_c', '?')}°C` -> `{ov.get('temp_end_c', '?')}°C` (max `{ov.get('temp_max_c', '?')}°C`)")
    md.append("")

    md.append("## Logcat & Proxy Counters")
    md.append("```json")
    md.append(json.dumps(logs, ensure_ascii=False, indent=2))
    md.append("```")
    md.append("")

    md.append("## PID History (checks unexpected restarts/crashes)")
    for ts, sc, pid in report.get("pid_history", []):
        md.append(f"- `{ts}` [{sc}]: PID `{pid or 'NONE'}`")
    md.append("")

    md.append("## Files Included")
    md.append("- `SUMMARY.md`, `summary.json` — overview & parsed metrics")
    md.append("- `00_device_env.txt` — device, display, ART dexopt, thermal, network, permissions")
    md.append("- `01_startup.txt` — cold/warm startup raw output")
    md.append("- `scenes/<id>_{gfxinfo,meminfo_after,threads,window}.txt` — per-scene raw dumps + PROFILEDATA")
    md.append("- `telemetry_timeseries.csv` — 2s CPU/threads/temp/battery + 6s meminfo samples")
    md.append("- `logcat_{errors,proxy,art_gc,hwui_pipeline,app_tail}.txt` — filtered, redacted logs")
    md.append("- `10_{batterystats,batterystats_checkin,cpuinfo,power,alarms,jobs,procstats,exit_info,dropbox,meminfo_final}.txt`")
    md.append("- `iosgram-proxy-diag-*.txt` — latest exported WARP diag report (if found in Download)")
    md.append("")

    return flags, "\n".join(md)


# ---------------------------------------------------------------------------
# Environment & helpers
# ---------------------------------------------------------------------------
def resolve_package(adb: Adb, requested: str, non_interactive: bool) -> str:
    out = adb.shell(f"pm list packages {requested}", timeout=15)
    if f"package:{requested}" in out.splitlines():
        return requested
    print(yellow(f"Пакет {requested} не найден. Ищу установленные версии Telegram/iOSgram..."))
    all_tg = adb.shell("pm list packages | grep -iE 'iosui|iosgram|telegram'", timeout=15)
    pkgs = sorted(ln.replace("package:", "").strip() for ln in all_tg.splitlines() if ln.startswith("package:"))
    if not pkgs:
        raise AdbError(f"Пакет {requested} не установлен на устройстве. Сначала установите APK.")
    if len(pkgs) == 1 or non_interactive:
        print(f"Выбран пакет: {pkgs[0]}")
        return pkgs[0]
    for i, p in enumerate(pkgs, 1):
        print(f"  {i}) {p}")
    pick = safe_input("Выберите номер [1]: ").strip() or "1"
    if pick.isdigit() and 1 <= int(pick) <= len(pkgs):
        return pkgs[int(pick) - 1]
    return pkgs[0]


def resolve_launcher_component(adb: Adb, pkg: str) -> str:
    out = adb.shell(f"cmd package resolve-activity --brief -c android.intent.category.LAUNCHER {pkg}", timeout=10)
    lines = [ln.strip() for ln in out.splitlines() if "/" in ln and pkg in ln]
    if lines:
        return lines[-1]
    return f"{pkg}/org.telegram.ui.LaunchActivity"


def collect_env(adb: Adb, pkg: str, out_dir: Path, do_redact: bool) -> Dict[str, Any]:
    props_raw = adb.shell(
        "echo MF=$(getprop ro.product.manufacturer); "
        "echo MODEL=$(getprop ro.product.model); "
        "echo DEV=$(getprop ro.product.device); "
        "echo REL=$(getprop ro.build.version.release); "
        "echo SDK=$(getprop ro.build.version.sdk); "
        "echo INC=$(getprop ro.build.version.incremental); "
        "echo ABI=$(getprop ro.product.cpu.abi); "
        "echo SOC=$(getprop ro.soc.model); "
        "echo HW=$(getprop ro.hardware); "
        "echo PLAT=$(getprop ro.board.platform); "
        "echo GL=$(getprop ro.opengles.version); "
        "echo HWUI=$(getprop debug.hwui.renderer); "
        "echo WMSIZE=$(wm size | tail -n 1); "
        "echo WMDENS=$(wm density | tail -n 1); "
        "echo LOWPOW=$(settings get global low_power); "
        "echo ANIMS=$(settings get global window_animation_scale)/$(settings get global transition_animation_scale)/$(settings get global animator_duration_scale); "
        "echo RRM=$(settings get system refresh_rate_mode); "
        "echo BUCKET=$(am get-standby-bucket " + pkg + " 2>/dev/null); ",
        timeout=20,
    )
    kv: Dict[str, str] = {}
    for ln in props_raw.splitlines():
        if "=" in ln:
            k, v = ln.split("=", 1)
            kv[k.strip()] = v.strip()

    pkg_dump = adb.shell(f"dumpsys package {pkg}", timeout=25)
    vname = (re.search(r"versionName=([^\s]+)", pkg_dump) or [None, "?"])[1]
    vcode = (re.search(r"versionCode=(\d+)", pkg_dump) or [None, "?"])[1]
    first_inst = (re.search(r"firstInstallTime=(.+)", pkg_dump) or [None, "?"])[1].strip()
    last_upd = (re.search(r"lastUpdateTime=(.+)", pkg_dump) or [None, "?"])[1].strip()
    flags_ln = (re.search(r"pkgFlags=\[([^\]]+)\]", pkg_dump) or [None, "?"])[1]

    # Extract dexopt status line
    dexopt_lines: List[str] = []
    capture = False
    for ln in pkg_dump.splitlines():
        if "Dexopt state:" in ln:
            capture = True
            dexopt_lines.append(ln)
            continue
        if capture:
            dexopt_lines.append(ln)
            if len(dexopt_lines) >= 14 or (ln.strip() and not ln.startswith(" ")):
                break
    dex_status = ""
    for ln in dexopt_lines:
        if "status=" in ln:
            dex_status = ln.strip()
            break
    if not dex_status:
        dex_alt = adb.shell(f"dumpsys package dexopt | grep -A 3 {pkg}", timeout=15).strip()
        dex_status = dex_alt.splitlines()[0] if dex_alt else "unknown"
        if dex_alt:
            dexopt_lines.append(dex_alt)

    disp_raw = adb.shell("dumpsys display | grep -E 'mActiveModeId|DisplayModeRecord|renderFrameRate|mBaseDisplayInfo|mRefreshRate|mPhysicalDisplayInfo' | head -n 60", timeout=15)
    disp = parse_display_refresh(disp_raw)

    batt_raw = adb.shell("dumpsys battery", timeout=10)
    charging = bool(re.search(r"(AC|USB|Wireless) powered:\s*true", batt_raw))
    thermal_raw = adb.shell("dumpsys thermalservice 2>/dev/null | head -n 60", timeout=10)
    mem_raw = adb.shell("cat /proc/meminfo 2>/dev/null | head -n 15", timeout=10)
    df_raw = adb.shell("df -h /data 2>/dev/null", timeout=10)
    doze_raw = adb.shell("dumpsys deviceidle whitelist 2>/dev/null", timeout=10)
    doze_wl = pkg in doze_raw
    appops_raw = adb.shell(f"appops get {pkg} RUN_ANY_IN_BACKGROUND RUN_IN_BACKGROUND WAKE_LOCK POST_NOTIFICATION 2>/dev/null", timeout=10)
    conn_raw = adb.shell("dumpsys connectivity 2>/dev/null | grep -E 'NetworkAgentInfo|Active default network|Validated|TRANSPORT_VPN|TRANSPORT_WIFI|TRANSPORT_CELLULAR' | head -n 30", timeout=15)
    apk_path = adb.shell(f"pm path {pkg}", timeout=10).replace("\r", "").strip()
    libs_raw = adb.shell(f"ls -la $(dirname $(pm path {pkg} | head -n 1 | cut -d: -f2 | tr -d '\\r'))/lib/arm64 2>/dev/null", timeout=10)
    sf_raw = adb.shell("dumpsys SurfaceFlinger --display-id 2>/dev/null; dumpsys SurfaceFlinger 2>/dev/null | grep -E 'refresh-rate|GLES:|VSYNC|Wide-color' | head -n 20", timeout=15)

    dump = "\n\n".join([
        "=== PROPS ===\n" + props_raw,
        f"=== PACKAGE ===\nversionName={vname}\nversionCode={vcode}\nfirstInstall={first_inst}\nlastUpdate={last_upd}\npkgFlags=[{flags_ln}]\n{apk_path}\n--- native libs ---\n{libs_raw}",
        "=== DEXOPT ===\n" + "\n".join(dexopt_lines),
        "=== DISPLAY ===\n" + disp_raw,
        "=== SURFACEFLINGER ===\n" + sf_raw,
        "=== MEMORY ===\n" + mem_raw,
        "=== STORAGE ===\n" + df_raw,
        "=== BATTERY ===\n" + batt_raw,
        "=== THERMAL ===\n" + thermal_raw,
        f"=== DOZE WHITELISTED: {doze_wl} ===\n=== APPOPS ===\n" + appops_raw,
        "=== CONNECTIVITY ===\n" + conn_raw,
    ])
    write_text(out_dir / "00_device_env.txt", redact(dump, do_redact))

    return {
        "manufacturer": kv.get("MF", ""),
        "model": kv.get("MODEL", ""),
        "device": kv.get("DEV", ""),
        "android_release": kv.get("REL", ""),
        "sdk_int": kv.get("SDK", ""),
        "abi": kv.get("ABI", ""),
        "soc": kv.get("SOC") or kv.get("PLAT") or kv.get("HW") or "?",
        "opengl": kv.get("GL", ""),
        "hwui_renderer": kv.get("HWUI", "default") or "default",
        "wm_size": kv.get("WMSIZE", ""),
        "wm_density": kv.get("WMDENS", ""),
        "power_save_mode": kv.get("LOWPOW", ""),
        "anim_scales": kv.get("ANIMS", ""),
        "refresh_rate_mode": kv.get("RRM", ""),
        "standby_bucket": kv.get("BUCKET", ""),
        "doze_whitelisted": doze_wl,
        "version_name": vname,
        "version_code": vcode,
        "dexopt_status": dex_status,
        "display": disp,
        "batt_charging_at_start": charging,
    }


def summarize_telemetry_for_scene(rows: List[Dict[str, Any]], scene_id: str) -> Dict[str, Any]:
    sub = [r for r in rows if r["scene"] == scene_id]
    cpus = [r["cpu_pct"] for r in sub if isinstance(r.get("cpu_pct"), (int, float))]
    thrs = [r["threads"] for r in sub if isinstance(r.get("threads"), int)]
    temps = [r["batt_temp_c"] for r in sub if isinstance(r.get("batt_temp_c"), (int, float))]
    return {
        "samples": len(sub),
        "cpu_avg": round(statistics.mean(cpus), 1) if cpus else None,
        "cpu_max": round(max(cpus), 1) if cpus else None,
        "threads_max": max(thrs) if thrs else None,
        "temp_max_c": max(temps) if temps else None,
    }


def pull_latest_proxy_diag(adb: Adb, out_dir: Path, do_redact: bool) -> List[str]:
    copied: List[str] = []
    listing = adb.shell(
        "ls -t /sdcard/Download/iosgram-proxy-diag-*.txt /sdcard/Documents/iosgram-proxy-diag-*.txt 2>/dev/null | head -n 2",
        timeout=10,
    )
    for ln in listing.splitlines():
        remote = ln.strip()
        if not remote or not remote.startswith("/"):
            continue
        name = Path(remote).name
        local = out_dir / name
        rc, _, _ = adb.run(["pull", remote, str(local)], timeout=20)
        if rc == 0 and local.exists():
            if do_redact:
                write_text(local, redact(local.read_text(encoding="utf-8", errors="replace"), True))
            copied.append(name)
    return copied


def countdown(seconds: int, label: str) -> None:
    for rem in range(seconds, 0, -1):
        sys.stdout.write(f"\r  {label}: осталось {rem:2d} с... ")
        sys.stdout.flush()
        time.sleep(1)
    sys.stdout.write(f"\r  {label}: готово!          \n")
    sys.stdout.flush()


def main() -> int:
    ap = argparse.ArgumentParser(description=f"iOSgram Device Diagnostic & Performance Suite v{SCRIPT_VERSION}")
    ap.add_argument("--adb", help="Путь к adb/adb.exe")
    ap.add_argument("--serial", help="ADB serial устройства")
    ap.add_argument("--pair", nargs=2, metavar=("IP:PORT", "CODE"), help="Привязать устройство по Wi-Fi")
    ap.add_argument("--connect", metavar="IP:PORT", help="Подключиться к устройству по Wi-Fi")
    ap.add_argument("--pkg", default=DEFAULT_PACKAGE, help=f"Имя пакета (по умолчанию {DEFAULT_PACKAGE})")
    ap.add_argument("--quick", action="store_true", help="Быстрый режим (4 главных сцены + старт)")
    ap.add_argument("--skip-startup", action="store_true", help="Пропустить тест холодного старта")
    ap.add_argument("--no-reset-battery", action="store_true", help="Не сбрасывать batterystats перед тестом")
    ap.add_argument("--no-redact", action="store_true", help="Не скрывать токены/ключи/телефоны в логах")
    ap.add_argument("--non-interactive", action="store_true", help="Без вопросов (авто-ожидание, только базовые замеры)")
    ap.add_argument("--out", help="Папка для сохранения результатов")
    args = ap.parse_args()

    do_redact = not args.no_redact

    print(hr())
    print(bold(f"  iOSgram — тест производительности и диагностики (v{SCRIPT_VERSION})"))
    print(f"  Цель: {TARGET_BUILD_LABEL}   |   OS ПК: {platform.system()} {platform.release()}")
    print(hr())

    adb_path = find_adb(args.adb)
    if not adb_path:
        print(red("\nНе найден adb (Android Platform-Tools)!"))
        print("Как установить:")
        print("  1. Скачайте: https://developer.android.com/tools/releases/platform-tools")
        print("  2. Распакуйте папку platform-tools прямо рядом с этим скриптом (или в C:\\platform-tools).")
        print("  3. Запустите скрипт снова.")
        return 2
    print(f"ADB: {adb_path}")

    adb = Adb(adb_path)
    try:
        serial = connect_wizard(adb, args)
    except AdbError as e:
        print(red(f"\nОшибка подключения: {e}"))
        return 3
    adb.serial = serial

    try:
        pkg = resolve_package(adb, args.pkg, args.non_interactive)
    except AdbError as e:
        print(red(f"\n{e}"))
        return 4

    stamp = dt.datetime.now().strftime("%Y%m%d-%H%M%S")
    base_results = Path(args.out).expanduser() if args.out else (Path(__file__).resolve().parent / "results")
    out_dir = base_results / f"iosgram-diag-{stamp}"
    scenes_dir = out_dir / "scenes"
    scenes_dir.mkdir(parents=True, exist_ok=True)
    print(f"Папка отчёта: {out_dir}\n")

    print(cyan("[1/5] Сбор информации об устройстве и системе..."))
    env = collect_env(adb, pkg, out_dir, do_redact)
    print(
        f"  Устройство: {env['manufacturer']} {env['model']} | Android {env['android_release']} (API {env['sdk_int']}) | "
        f"SoC: {env['soc']} | Экран: {env['display'].get('active_fps', '?')} Hz"
    )
    print(f"  Приложение: {pkg} {env['version_name']} (code {env['version_code']})")
    print(f"  ART dexopt: {env['dexopt_status']}")
    if env["batt_charging_at_start"]:
        print(yellow("  Подсказка: телефон на зарядке — для самого точного теста батареи лучше отключить кабель."))

    component = resolve_launcher_component(adb, pkg)

    if not args.no_reset_battery:
        adb.shell("dumpsys batterystats --reset", timeout=15)

    # Start logcat & background telemetry
    raw_logcat = out_dir / "_raw_logcat.tmp"
    logcat = LogcatRecorder(adb, raw_logcat)
    logcat.start()
    sampler = TelemetrySampler(adb, pkg, out_dir / "telemetry_timeseries.csv", interval_s=2.0)
    sampler.start()

    startup_info: Dict[str, Any] = {"component": component, "cold": [], "warm": None}
    scene_results: List[Dict[str, Any]] = []
    mem_baseline: Dict[str, Any] = {}
    mem_final: Dict[str, Any] = {}

    try:
        # Step 2: Startup benchmark
        if not args.skip_startup:
            print("\n" + cyan("[2/5] Тест холодного и тёплого старта (не трогайте экран ~20 с)..."))
            startup_log: List[str] = [f"component={component}"]
            sampler.set_scene("startup")
            for i in range(1, 3):
                adb.shell(f"am force-stop {pkg}", timeout=15)
                time.sleep(2.0)
                adb.shell(f"dumpsys gfxinfo {pkg} reset", timeout=10)
                raw = adb.shell(f"am start -W -S -n {component}", timeout=30)
                parsed = parse_am_start(raw)
                startup_info["cold"].append(parsed)
                startup_log.append(f"--- COLD #{i} ---\n{raw}")
                print(f"  Холодный старт #{i}: TotalTime={parsed.get('TotalTime', '?')} ms ({parsed.get('LaunchState', '?')})")
                time.sleep(4.0)
                if i == 1:
                    mb_raw = adb.shell(f"dumpsys meminfo -d {pkg}", timeout=20)
                    write_text(out_dir / "01_meminfo_baseline.txt", redact(mb_raw, do_redact))
                    mem_baseline = parse_meminfo(mb_raw)
            # Warm/hot start
            adb.shell("input keyevent KEYCODE_HOME", timeout=10)
            time.sleep(2.5)
            raw_w = adb.shell(f"am start -W -n {component}", timeout=25)
            parsed_w = parse_am_start(raw_w)
            startup_info["warm"] = parsed_w
            startup_log.append(f"--- WARM/HOT ---\n{raw_w}")
            print(f"  Тёплый/горячий старт: TotalTime={parsed_w.get('TotalTime', '?')} ms ({parsed_w.get('LaunchState', '?')})")
            write_text(out_dir / "01_startup.txt", redact("\n\n".join(startup_log), do_redact))
            time.sleep(2.0)
        else:
            print("\n" + cyan("[2/5] Тест старта пропущен (--skip-startup)."))
            mb_raw = adb.shell(f"dumpsys meminfo -d {pkg}", timeout=20)
            write_text(out_dir / "01_meminfo_baseline.txt", redact(mb_raw, do_redact))
            mem_baseline = parse_meminfo(mb_raw)

        # Step 3: Interactive guided scenes
        selected = [s for s in SCENES if (s["quick"] if args.quick else True)]
        print("\n" + cyan(f"[3/5] Пошаговая проверка экранов ({len(selected)} сцен)"))
        print("  Личные данные (токены, ключи, пароли, телефоны, email) автоматически скрываются.")
        if not args.non_interactive:
            print("  В любой сцене: Enter = начать/закончить, s = пропустить, b = отметить баг/лаг.")

        for idx, sc in enumerate(selected, 1):
            sid = sc["id"]
            print("\n" + hr("-"))
            print(bold(f"Сцена {idx}/{len(selected)}: {sc['title']}  [{sid}]"))
            print(sc["instructions"])
            if not args.non_interactive:
                go = safe_input("Готовы? [Enter = старт замера / s = пропустить]: ").strip().lower()
                if go in ("s", "skip", "п"):
                    scene_results.append({"id": sid, "title": sc["title"], "skipped": True})
                    continue

            pid_before = adb.pidof(pkg)
            adb.shell(f"dumpsys gfxinfo {pkg} reset", timeout=10)
            adb.shell("dumpsys SurfaceFlinger --latency-clear 2>/dev/null", timeout=10)
            sampler.set_scene(sid)
            t0 = time.monotonic()

            if sc.get("is_background"):
                adb.shell("input keyevent KEYCODE_HOME", timeout=10)
                countdown(int(sc["auto_wait_s"]), "В фоне")
                adb.shell(f"am start -W -n {component}", timeout=25)
                time.sleep(1.5)
            elif sc.get("auto_wait_s", 0) > 0:
                countdown(int(sc["auto_wait_s"]), "Простой")
            elif args.non_interactive:
                countdown(5, "Авто-ожидание")
            else:
                safe_input(green(">>> Замер идёт! Выполните действия и нажмите Enter... "))

            dur = round(time.monotonic() - t0, 1)
            sampler.set_scene("between")
            pid_after = adb.pidof(pkg)

            gfx_raw = adb.shell(f"dumpsys gfxinfo {pkg} framestats", timeout=20)
            mem_raw = adb.shell(f"dumpsys meminfo -d {pkg}", timeout=20)
            thr_raw = adb.shell(f"if [ -n \"{pid_after or ''}\" ]; then ps -T -p {pid_after} -o TID,STAT,PCY,COMM,TNAME 2>/dev/null || ps -T -p {pid_after} -o TID,STAT,PCY,COMM 2>/dev/null; fi", timeout=10)
            win_raw = adb.shell("dumpsys window displays 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp|mTopFullscreen' | head -n 10", timeout=10)

            write_text(scenes_dir / f"{sid}_gfxinfo.txt", redact(gfx_raw, do_redact))
            write_text(scenes_dir / f"{sid}_meminfo_after.txt", redact(mem_raw, do_redact))
            write_text(scenes_dir / f"{sid}_threads.txt", redact(thr_raw, do_redact))
            write_text(scenes_dir / f"{sid}_window.txt", redact(win_raw, do_redact))

            gfx = parse_gfxinfo(gfx_raw)
            mem_after = parse_meminfo(mem_raw)
            t_sum = summarize_telemetry_for_scene(sampler.rows, sid)

            print(
                f"  Итог: {gfx['total_frames']} кадров, jank {gfx['janky_pct']:.1f}%, "
                f"p95={gfx['p95_ms']} ms, CPU ср={t_sum['cpu_avg']}%, PSS={mb(mem_after.get('pss_kb'))}"
            )
            if pid_before and pid_after and pid_before != pid_after:
                print(red(f"  ВНИМАНИЕ: PID сменился ({pid_before} -> {pid_after}) — приложение могло перезапуститься/упасть!"))

            user_note = ""
            if not args.non_interactive and not sc.get("auto_wait_s"):
                fb = safe_input("  Как прошло? [Enter = ОК / b = был баг или лаг / k = баг + скриншот]: ").strip().lower()
                if fb in ("b", "б", "k", "к"):
                    user_note = safe_input("  Кратко опишите баг/лаг: ").strip() or "Отмечен баг/лаг"
                    if fb in ("k", "к"):
                        # Direct subprocess pipe preserves raw binary PNG bytes (avoids UTF-8/CRLF corruption)
                        try:
                            png = subprocess.check_output(adb._base(True) + ["exec-out", "screencap", "-p"], timeout=15)
                            if png.startswith(b"\x89PNG\r\n\x1a\n"):
                                (scenes_dir / f"{sid}_screenshot.png").write_bytes(png)
                                print(green("  Скриншот сохранён."))
                            else:
                                print(yellow("  Скриншот не получен (пустой или не PNG, возможно FLAG_SECURE)."))
                        except Exception as e:
                            print(yellow(f"  Не удалось сделать скриншот: {e}"))

            scene_results.append({
                "id": sid,
                "title": sc["title"],
                "skipped": False,
                "duration_s": dur,
                "pid_before": pid_before,
                "pid_after": pid_after,
                "gfx": gfx,
                "mem_after": mem_after,
                "telemetry": t_sum,
                "user_note": user_note,
            })

        # Step 4: Final OS, battery, crashes, logs
        print("\n" + cyan("[4/5] Сбор итоговой статистики ОС, батареи, памяти и логов..."))
        sampler.set_scene("post")
        mem_final_raw = adb.shell(f"dumpsys meminfo -d {pkg}", timeout=20)
        write_text(out_dir / "10_meminfo_final.txt", redact(mem_final_raw, do_redact))
        mem_final = parse_meminfo(mem_final_raw)

        post_cmds = [
            ("10_batterystats.txt", f"dumpsys batterystats {pkg}", 25),
            ("10_batterystats_checkin.txt", f"dumpsys batterystats --checkin {pkg}", 25),
            ("10_cpuinfo.txt", "dumpsys cpuinfo", 20),
            ("10_power.txt", "dumpsys power | grep -E 'Wake Locks|WAKE_LOCK|mWakefulness|mDeviceIdle|mLowPower|Display Power' | head -n 80", 15),
            ("10_alarms.txt", f"dumpsys alarm | grep -i -C 1 {pkg} | head -n 120", 15),
            ("10_jobs.txt", f"dumpsys jobscheduler | grep -i -A 15 {pkg} | head -n 200", 15),
            ("10_procstats.txt", f"dumpsys procstats --hours 1 {pkg}", 15),
            ("10_activity_proc.txt", f"dumpsys activity processes {pkg}", 15),
            ("10_activity_services.txt", f"dumpsys activity services {pkg}", 15),
            ("10_exit_info.txt", f"dumpsys activity exit-info {pkg}", 15),
            ("10_dropbox.txt", f"dumpsys dropbox | grep -iE '{pkg}|data_app_crash|data_app_anr|data_app_native_crash|SYSTEM_TOMBSTONE' | tail -n 80", 15),
            ("10_thermal_after.txt", "dumpsys thermalservice 2>/dev/null | head -n 60", 10),
        ]
        for fname, cmd_s, to in post_cmds:
            write_text(out_dir / fname, redact(adb.shell(cmd_s, timeout=to), do_redact))

        # Pull latest exported WARP diag .txt if user saved one
        copied_diags = pull_latest_proxy_diag(adb, out_dir, do_redact)
        if copied_diags:
            print(f"  Подхвачены отчёты прокси из Download: {', '.join(copied_diags)}")

    finally:
        sampler.stop()
        logcat.stop()

    known_pids = sorted(set(p for _, _, p in sampler.pid_history if p))
    log_stats = split_and_redact_logcat(raw_logcat, out_dir, pkg, known_pids, do_redact)
    try:
        raw_logcat.unlink()
    except OSError:
        pass

    # Compute overall telemetry & memory delta
    rows = sampler.rows
    batt_vals = [r["batt_level"] for r in rows if isinstance(r.get("batt_level"), int)]
    temp_vals = [r["batt_temp_c"] for r in rows if isinstance(r.get("batt_temp_c"), (int, float))]
    tel_overall = {
        "total_samples": len(rows),
        "batt_start": batt_vals[0] if batt_vals else None,
        "batt_end": batt_vals[-1] if batt_vals else None,
        "temp_start_c": temp_vals[0] if temp_vals else None,
        "temp_end_c": temp_vals[-1] if temp_vals else None,
        "temp_max_c": max(temp_vals) if temp_vals else None,
    }
    mem_delta: Dict[str, int] = {}
    for k in ("pss_kb", "rss_kb", "java_heap_kb", "native_heap_kb", "graphics_kb", "views", "activities", "webviews"):
        a = mem_baseline.get(k)
        b = mem_final.get(k)
        if isinstance(a, int) and isinstance(b, int):
            mem_delta[k] = b - a

    report: Dict[str, Any] = {
        "script_version": SCRIPT_VERSION,
        "generated_at": now_iso(),
        "package": pkg,
        "redacted": do_redact,
        "env": env,
        "startup": startup_info,
        "scenes": scene_results,
        "mem_baseline": mem_baseline,
        "mem_final": mem_final,
        "memory_delta": mem_delta,
        "telemetry_overall": tel_overall,
        "log_stats": log_stats,
        "pid_history": sampler.pid_history,
    }
    flags, summary_md = build_summary(report)
    report["flags"] = flags
    write_text(out_dir / "SUMMARY.md", summary_md)
    write_text(out_dir / "summary.json", json.dumps(report, ensure_ascii=False, indent=2))

    # Step 5: Pack into one portable ZIP
    print("\n" + cyan("[5/5] Упаковка отчёта в ZIP..."))
    zip_path = base_results / f"{out_dir.name}.zip"
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
        for p in sorted(out_dir.rglob("*")):
            if p.is_file():
                zf.write(p, arcname=str(Path(out_dir.name) / p.relative_to(out_dir)))

    size_kb = zip_path.stat().st_size / 1024.0
    print("\n" + hr())
    print(green(bold("  ГОТОВО! Тест завершён.")))
    print(f"  Файл для отправки: {bold(str(zip_path))}  ({size_kb:.0f} KB)")
    print(f"  Краткая сводка:    {out_dir / 'SUMMARY.md'}")
    print(hr())
    if flags:
        print("\nЧто заметил авто-анализ:")
        for fl in flags:
            col_fn = red if fl["severity"] == "ERROR" else (yellow if fl["severity"] in ("WARN", "USER_BUG") else cyan)
            print(f"  {col_fn('[' + fl['severity'] + ']')} {fl['code']}: {fl['detail']}")
    else:
        print(green("\nАвто-анализ не нашёл критических проблем."))

    if os.name == "nt" and not args.non_interactive:
        try:
            subprocess.Popen(["explorer", "/select,", str(zip_path)])
        except Exception:
            pass

    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        sys.exit(130)
