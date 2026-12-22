#!/usr/bin/env python3
"""ПК-раннер для диагностического комплекта IosgramDiag.

Работает на чистом Python 3 (без внешних библиотек):
- проверяет adb, устройство, пакет (iosui или iosui.diag) и флаг DEBUGGABLE;
- запускает тесты внутри приложения через IosgramDiagReceiver с прогресс-баром;
- параллельно собирает фильтрованный logcat (включая E/proxy с errno) и, по выбору, Perfetto;
- при debuggable=true читает prefs через `adb shell run-as` (с обязательным редактированием секретов);
- проводит интерактивные проверки «сворачивание» и «включение VPN» с понятными инструкциями;
- строит человекочитаемый report.md + summary.json;
- загружает результаты через GitHub CLI (`gh`) в выбранный репозиторий и ветку (с запоминанием).
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import pathlib
import queue
import re
import shutil
import signal
import subprocess
import sys
import tempfile
import threading
import time
from datetime import datetime, timezone
from typing import Any, Callable, Dict, List, Optional, Tuple

DEFAULT_PKG = "org.telegram.messenger.iosui"
DIAG_PKG = "org.telegram.messenger.iosui.diag"
RECEIVER = "org.telegram.ui.iosgram.IosgramDiagReceiver"
ACTION = "org.iosgram.DIAG"
TAG = "IosgramDiag"
CONFIG_PATH = pathlib.Path.home() / ".iosgram_diag_config.json"
SPLIT_THRESHOLD_BYTES = 45 * 1024 * 1024
SPLIT_CHUNK_BYTES = 40 * 1024 * 1024
LOGCAT_TAGS = [
    "IosgramDiag:I",
    "IosgramWsProxy:V",
    "IosgramWsProxyLog:V",
    "IosgramWsProxyWatchdog:V",
    "IosgramDpiBypass:V",
    "proxy:I",
    "byedpi:V",
    "AndroidRuntime:E",
    "DEBUG:F",
    "libc:F",
    "*:S",
]
APP_MODES = ("snapshot", "watch", "tspu", "byedpi", "proxy", "warp")
ALL_MODES = APP_MODES + ("minimize", "vpn", "perfetto", "full", "selftest", "gh-test", "upload")

DEFAULT_SECONDS = {
    "snapshot": 30,
    "watch": 120,
    "tspu": 180,
    "byedpi": 240,
    "proxy": 300,
    "warp": 360,
    "minimize": 60,
    "vpn": 90,
    "perfetto": 60,
}

# Регулярки для скрытия секретов перед сохранением копий и отправкой в GitHub.
REDACT_RULES: List[Tuple[re.Pattern[str], str, str]] = [
    (
        re.compile(r'(?i)(PrivateKey|PresharedKey|mt_secret|secret|token|password|apikey)(\\?"?\s*[=:]\s*\\?"?)[A-Za-z0-9+/=._-]{12,}'),
        r"\1\2<скрыто>",
        "key_value_secret",
    ),
    (re.compile(r"(?i)(authorization\s*:\s*bearer\s+)[A-Za-z0-9._~+/-]+=*"), r"\1<скрыто>", "bearer_token"),
    (re.compile(r"\b[a-zA-Z0-9][a-zA-Z0-9._-]{0,62}\.workers\.dev\b", re.IGNORECASE), "<worker>.workers.dev", "worker_domain"),
    (re.compile(r"\b[0-9a-f]{32}\b"), "<hex32>", "hex32"),
    (re.compile(r"\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b"), "<email>", "email"),
    (re.compile(r"\b(?:\+?\d[\d\s()-]{9,}\d)\b"), "<phone>", "phone"),
    (re.compile(r"\b(?:[0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}\b"), "<mac>", "mac"),
    (re.compile(r"(?i)(wifiInfo|ssid)\s*[:=]\s*\"?([^\",\s}]+)\"?"), r"\1=<ssid>", "ssid"),
    (re.compile(r"eyJ[A-Za-z0-9_-]{10,}\.eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}"), "<jwt>", "jwt"),
]

# ---------- утилиты ----------


def now_stamp() -> str:
    return datetime.now().strftime("%Y%m%d-%H%M%S")


def utc_iso() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def safe_run_id(raw: Optional[str]) -> str:
    if not raw:
        return now_stamp()
    cleaned = re.sub(r"[^A-Za-z0-9_-]", "", raw)
    return cleaned or now_stamp()


def render_bar(done: int, total: int, width: int = 24) -> str:
    total = max(1, total)
    done = max(0, min(done, total))
    filled = int(round(width * done / total))
    pct = int(round(100 * done / total))
    return f"[{'#' * filled}{'.' * (width - filled)}] {done}/{total} ({pct}%)"


def print_step(done: int, total: int, label: str) -> None:
    print(f"  {render_bar(done, total)} — {label}", flush=True)


def redact_text(text: str, extra_secrets: Optional[List[str]] = None) -> Tuple[str, Dict[str, int]]:
    counts: Dict[str, int] = {}
    out = text
    for s in extra_secrets or []:
        if s and len(s) >= 5 and s in out:
            n = out.count(s)
            out = out.replace(s, "<custom_secret>")
            counts["custom_secret"] = counts.get("custom_secret", 0) + n
    for pat, repl, name in REDACT_RULES:
        out, n = pat.subn(repl, out)
        if n:
            counts[name] = counts.get(name, 0) + n
    return out, counts


def redact_xml_prefs(xml_text: str) -> Tuple[str, List[str]]:
    """Маскирует чувствительные значения в shared_prefs/iosgram_wsproxy.xml."""
    sensitive_keys = ("mt_secret", "worker", "cf_domains", "warp", "token", "secret", "key", "password", "auth")
    extracted: List[str] = []

    def repl_string(m: re.Match[str]) -> str:
        key = m.group(1)
        val = m.group(2)
        if any(k in key.lower() for k in sensitive_keys) and val.strip():
            if len(val.strip()) >= 5:
                extracted.append(val.strip())
            return f'<string name="{key}">&lt;скрыто len={len(val)}&gt;</string>'
        return m.group(0)

    out = re.sub(r'<string\s+name="([^"]+)"[^>]*>([^<]*)</string>', repl_string, xml_text)
    out, _ = redact_text(out)
    return out, extracted


def sha256_file(path: pathlib.Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def split_large_file(path: pathlib.Path, chunk_size: int = SPLIT_CHUNK_BYTES) -> Optional[pathlib.Path]:
    """Если файл больше SPLIT_THRESHOLD_BYTES — режет на части .part001... и создаёт *.SPLIT.json."""
    size = path.stat().st_size
    if size <= SPLIT_THRESHOLD_BYTES:
        return None
    full_sha = sha256_file(path)
    parts = []
    with path.open("rb") as src:
        idx = 1
        while True:
            data = src.read(chunk_size)
            if not data:
                break
            part_path = path.with_name(f"{path.name}.part{idx:03d}")
            part_path.write_bytes(data)
            parts.append({
                "name": part_path.name,
                "size": len(data),
                "sha256": sha256_file(part_path),
            })
            idx += 1
    manifest = path.with_name(f"{path.name}.SPLIT.json")
    manifest.write_text(
        json.dumps(
            {
                "original_name": path.name,
                "original_size": size,
                "original_sha256": full_sha,
                "parts": parts,
                "reassemble_unix": f"cat {path.name}.part* > {path.name}",
                "reassemble_windows": f'copy /b "{path.name}.part*" "{path.name}"',
            },
            indent=2,
            ensure_ascii=False,
        )
        + "\n",
        encoding="utf-8",
    )
    path.unlink()
    return manifest


def load_config() -> Dict[str, Any]:
    if CONFIG_PATH.exists():
        try:
            data = json.loads(CONFIG_PATH.read_text(encoding="utf-8"))
            if isinstance(data, dict):
                return data
        except Exception:
            pass
    return {}


def save_config(cfg: Dict[str, Any]) -> None:
    CONFIG_PATH.write_text(json.dumps(cfg, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


# ---------- adb ----------


def find_adb() -> Optional[str]:
    found = shutil.which("adb")
    if found:
        return found
    script_dir = pathlib.Path(__file__).resolve().parent
    candidates = [
        script_dir / "platform-tools" / ("adb.exe" if os.name == "nt" else "adb"),
        script_dir.parent / "platform-tools" / ("adb.exe" if os.name == "nt" else "adb"),
    ]
    local_app = os.environ.get("LOCALAPPDATA")
    if local_app:
        candidates.append(pathlib.Path(local_app) / "Android" / "Sdk" / "platform-tools" / "adb.exe")
    for c in candidates:
        if c.exists():
            return str(c)
    return None


class Adb:
    def __init__(self, adb_bin: str, serial: Optional[str] = None):
        self.adb_bin = adb_bin
        self.serial = serial

    def base_cmd(self) -> List[str]:
        cmd = [self.adb_bin]
        if self.serial:
            cmd += ["-s", self.serial]
        return cmd

    def run(self, args: List[str], timeout: int = 30, check: bool = False) -> subprocess.CompletedProcess[str]:
        proc = subprocess.run(
            self.base_cmd() + args,
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=timeout,
        )
        if check and proc.returncode != 0:
            raise RuntimeError(f"adb {' '.join(args)} завершился с кодом {proc.returncode}: {proc.stderr.strip()}")
        return proc

    def shell(self, cmd: str, timeout: int = 30) -> subprocess.CompletedProcess[str]:
        return self.run(["shell", cmd], timeout=timeout)

    def devices(self) -> List[Tuple[str, str]]:
        proc = subprocess.run([self.adb_bin, "devices"], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=15)
        rows = []
        for line in proc.stdout.splitlines()[1:]:
            parts = line.strip().split()
            if len(parts) >= 2:
                rows.append((parts[0], parts[1]))
        return rows

    def package_installed(self, pkg: str) -> bool:
        r = self.shell(f"pm path {pkg}", timeout=10)
        return r.returncode == 0 and "package:" in r.stdout

    def is_debuggable(self, pkg: str) -> bool:
        r = self.shell(f"dumpsys package {pkg}", timeout=15)
        return "DEBUGGABLE" in r.stdout

    def has_diag_receiver(self, pkg: str) -> bool:
        r = self.shell(f"dumpsys package {pkg}", timeout=15)
        return RECEIVER in r.stdout


def build_broadcast_args(pkg: str, cmd: str, run_id: str, seconds: int) -> List[str]:
    return [
        "shell",
        "am",
        "broadcast",
        "-a",
        ACTION,
        "-n",
        f"{pkg}/{RECEIVER}",
        "--es",
        "cmd",
        cmd,
        "--es",
        "run",
        run_id,
        "--ei",
        "seconds",
        str(int(seconds)),
    ]


def build_perfetto_config(duration_ms: int) -> str:
    """Полноценный pbtxt-конфиг Perfetto для диагностики UI, binder, сети и фоновых заморозок."""
    duration_ms = max(5000, int(duration_ms))
    return f"""buffers: {{
  size_kb: 65536
  fill_policy: RING_BUFFER
}}
buffers: {{
  size_kb: 8192
  fill_policy: RING_BUFFER
}}
data_sources: {{
  config {{
    name: "linux.ftrace"
    ftrace_config {{
      ftrace_events: "sched/sched_switch"
      ftrace_events: "sched/sched_wakeup"
      ftrace_events: "sched/sched_blocked_reason"
      ftrace_events: "sched/sched_process_exit"
      ftrace_events: "sched/sched_process_free"
      ftrace_events: "power/cpu_frequency"
      ftrace_events: "power/cpu_idle"
      ftrace_events: "binder/binder_transaction"
      ftrace_events: "binder/binder_transaction_received"
      ftrace_events: "binder/binder_lock"
      ftrace_events: "binder/binder_locked"
      ftrace_events: "binder/binder_unlock"
      atrace_categories: "sched"
      atrace_categories: "freq"
      atrace_categories: "idle"
      atrace_categories: "am"
      atrace_categories: "wm"
      atrace_categories: "gfx"
      atrace_categories: "view"
      atrace_categories: "binder_driver"
      atrace_categories: "binder_lock"
      atrace_categories: "network"
      atrace_categories: "ss"
      atrace_categories: "hal"
      atrace_categories: "memory"
      atrace_categories: "input"
      atrace_categories: "dalvik"
      atrace_apps: "*"
      symbolize_ksyms: false
    }}
  }}
}}
data_sources: {{
  config {{
    name: "linux.process_stats"
    target_buffer: 1
    process_stats_config {{
      scan_all_processes_on_start: true
      proc_stats_poll_ms: 1000
    }}
  }}
}}
data_sources: {{
  config {{
    name: "linux.sys_stats"
    target_buffer: 1
    sys_stats_config {{
      meminfo_period_ms: 1000
      stat_period_ms: 1000
    }}
  }}
}}
data_sources: {{
  config {{
    name: "android.packages_list"
    target_buffer: 1
  }}
}}
data_sources: {{
  config {{
    name: "android.log"
    android_log_config {{
      log_ids: LID_DEFAULT
      log_ids: LID_SYSTEM
      log_ids: LID_CRASH
    }}
  }}
}}
data_sources: {{
  config {{
    name: "android.surfaceflinger.frametimeline"
  }}
}}
data_sources: {{
  config {{
    name: "android.power"
    android_power_config {{
      battery_poll_ms: 1000
      collect_power_rails: true
    }}
  }}
}}
duration_ms: {duration_ms}
flush_period_ms: 5000
write_into_file: true
file_write_period_ms: 2500
max_file_size_bytes: 209715200
"""


class PerfettoSession:
    def __init__(self, adb: Adb, run_id: str, out_dir: pathlib.Path, duration_sec: int):
        self.adb = adb
        self.run_id = run_id
        self.out_dir = out_dir
        self.duration_sec = max(10, duration_sec)
        self.remote_path = f"/data/misc/perfetto-traces/iosgram_{run_id}.perfetto-trace"
        self.local_path = out_dir / f"{run_id}.perfetto-trace"
        self.proc: Optional[subprocess.Popen[bytes]] = None
        self.stderr_chunks: List[str] = []
        self._reader: Optional[threading.Thread] = None

    def start(self) -> bool:
        cfg_text = build_perfetto_config(self.duration_sec * 1000)
        (self.out_dir / f"{self.run_id}_perfetto.pbtxt").write_text(cfg_text, encoding="utf-8")
        check = self.adb.shell("which perfetto", timeout=10)
        if check.returncode != 0 or "perfetto" not in check.stdout:
            print("  [!] На устройстве не найден бинарник perfetto — запись трассы пропущена.")
            return False
        cmd = self.adb.base_cmd() + ["shell", "perfetto", "--txt", "-c", "-", "-o", self.remote_path]
        self.proc = subprocess.Popen(cmd, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
        assert self.proc.stdin is not None
        self.proc.stdin.write(cfg_text.encode("utf-8"))
        self.proc.stdin.close()

        def drain() -> None:
            assert self.proc is not None and self.proc.stderr is not None
            for line in iter(self.proc.stderr.readline, b""):
                self.stderr_chunks.append(line.decode("utf-8", errors="replace").rstrip())

        self._reader = threading.Thread(target=drain, daemon=True)
        self._reader.start()
        time.sleep(1.2)
        if self.proc.poll() is not None:
            err = " | ".join(self.stderr_chunks[-5:])
            print(f"  [!] Perfetto не запустился: {err or 'неизвестная ошибка'}")
            print("      Подсказка: на некоторых телефонах помогает `adb shell setprop persist.traced.enable 1`.")
            return False
        print(f"  [*] Perfetto запущен (макс. {self.duration_sec} с) -> {self.remote_path}")
        return True

    def stop_and_pull(self) -> Optional[pathlib.Path]:
        if self.proc is None:
            return None
        try:
            if self.proc.poll() is None:
                self.adb.shell("pkill -INT perfetto", timeout=10)
                try:
                    self.proc.wait(timeout=15)
                except subprocess.TimeoutExpired:
                    self.proc.terminate()
                    self.proc.wait(timeout=5)
        except Exception as exc:
            print(f"  [!] Остановка Perfetto: {exc}")
        time.sleep(0.8)
        pull = self.adb.run(["pull", self.remote_path, str(self.local_path)], timeout=180)
        if pull.returncode == 0 and self.local_path.exists() and self.local_path.stat().st_size > 0:
            mb = self.local_path.stat().st_size / (1024 * 1024)
            print(f"  [+] Трасса Perfetto сохранена: {self.local_path.name} ({mb:.1f} МБ)")
            self.adb.shell(f"rm -f {self.remote_path}", timeout=10)
            return self.local_path
        err = " | ".join(self.stderr_chunks[-5:])
        print(f"  [!] Не удалось забрать трассу Perfetto: {pull.stderr.strip() or err}")
        return None


def collect_device_info(adb: Adb, pkg: str, out_dir: pathlib.Path, debuggable: bool) -> Dict[str, Any]:
    commands = {
        "model": "getprop ro.product.model",
        "manufacturer": "getprop ro.product.manufacturer",
        "android_release": "getprop ro.build.version.release",
        "sdk": "getprop ro.build.version.sdk",
        "oneui": "getprop ro.build.version.oneui",
        "security_patch": "getprop ro.build.version.security_patch",
        "abi": "getprop ro.product.cpu.abi",
        "private_dns_mode": "settings get global private_dns_mode",
        "private_dns_specifier": "settings get global private_dns_specifier",
        "standby_bucket": f"am get-standby-bucket {pkg}",
    }
    info: Dict[str, Any] = {"pkg": pkg, "debuggable": debuggable, "collected_at": utc_iso()}
    lines = [f"pkg={pkg}", f"debuggable={debuggable}", f"collected_at={info['collected_at']}"]
    for key, cmd in commands.items():
        r = adb.shell(cmd, timeout=10)
        val = (r.stdout or "").strip()
        info[key] = val
        lines.append(f"{key}={val}")
    pkg_dump = adb.shell(f"dumpsys package {pkg}", timeout=15).stdout
    m_ver = re.search(r"versionName=([^\s]+)", pkg_dump)
    m_code = re.search(r"versionCode=([^\s]+)", pkg_dump)
    info["versionName"] = m_ver.group(1) if m_ver else ""
    info["versionCode"] = m_code.group(1) if m_code else ""
    lines.append(f"versionName={info['versionName']}")
    lines.append(f"versionCode={info['versionCode']}")
    (out_dir / "device_info.txt").write_text("\n".join(lines) + "\n", encoding="utf-8")

    # Краткие снимки системного состояния (полезны для VPN/MARs/freeze).
    for fname, cmd in (
        ("dumpsys_connectivity.txt", "dumpsys connectivity"),
        ("dumpsys_deviceidle.txt", "dumpsys deviceidle"),
        ("dumpsys_activity_processes.txt", f"dumpsys activity processes {pkg}"),
    ):
        raw = adb.shell(cmd, timeout=20).stdout
        red, _ = redact_text(raw)
        (out_dir / fname).write_text(red, encoding="utf-8")

    # Если сборка debuggable — напрямую читаем prefs через run-as (без root!).
    if debuggable:
        prefs_info: Dict[str, Any] = {}
        r_ws = adb.shell(f"run-as {pkg} cat shared_prefs/iosgram_wsproxy.xml", timeout=15)
        if r_ws.returncode == 0 and "<map" in r_ws.stdout:
            safe_xml, _ = redact_xml_prefs(r_ws.stdout)
            (out_dir / "runas_iosgram_wsproxy.xml").write_text(safe_xml, encoding="utf-8")
            prefs_info["iosgram_wsproxy_xml"] = "saved_redacted"
        r_warp = adb.shell(f"run-as {pkg} ls -l files/iosgram_warp.conf", timeout=10)
        prefs_info["iosgram_warp_conf"] = (r_warp.stdout or r_warp.stderr).strip()
        info["run_as"] = prefs_info
        (out_dir / "runas_info.json").write_text(json.dumps(prefs_info, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return info


def run_app_mode(adb: Adb, pkg: str, mode: str, run_id: str, seconds: int, out_dir: pathlib.Path, extra_hint: Optional[str] = None) -> Optional[pathlib.Path]:
    print(f"\n=== Режим: {mode} (run={run_id}) ===", flush=True)
    if extra_hint:
        print(extra_hint, flush=True)
    adb.run(["logcat", "-c"], timeout=10)
    log_path = out_dir / f"logcat_{run_id}_{mode}.txt"
    end_event = threading.Event()
    result_queue: "queue.Queue[Tuple[str, str]]" = queue.Queue()

    lc_cmd = adb.base_cmd() + ["logcat", "-v", "time"] + LOGCAT_TAGS
    lc_proc = subprocess.Popen(lc_cmd, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True, encoding="utf-8", errors="replace")

    def reader() -> None:
        assert lc_proc.stdout is not None
        with log_path.open("w", encoding="utf-8") as lf:
            for line in lc_proc.stdout:
                lf.write(line)
                if "IGDIAG|" in line:
                    idx = line.find("IGDIAG|")
                    parts = line[idx:].strip().split("|")
                    if len(parts) >= 3:
                        kind = parts[1]
                        if kind == "P" and len(parts) >= 5:
                            try:
                                d, t = int(parts[2]), int(parts[3])
                            except ValueError:
                                d, t = 0, 1
                            print_step(d + 1, max(1, t), "|".join(parts[4:]))
                        elif kind == "BUSY":
                            result_queue.put(("BUSY", parts[2]))
                            end_event.set()
                        elif kind == "ERR":
                            result_queue.put(("ERR", "|".join(parts[2:])))
                            end_event.set()
                        elif kind == "END" and len(parts) >= 4:
                            if parts[2] == run_id:
                                result_queue.put(("END", parts[3]))
                                end_event.set()

    th = threading.Thread(target=reader, daemon=True)
    th.start()

    # Убеждаемся, что приложение запущено (на некоторых Samsung broadcast лучше доходит к живому процессу).
    bc = adb.run(build_broadcast_args(pkg, mode, run_id, seconds), timeout=20)
    if bc.returncode != 0:
        print(f"  [!] Ошибка отправки broadcast: {bc.stderr.strip() or bc.stdout.strip()}")

    deadline = time.time() + max(180, seconds + 360)
    status, payload = "TIMEOUT", ""
    try:
        while not end_event.is_set() and time.time() < deadline:
            end_event.wait(0.5)
        if not result_queue.empty():
            status, payload = result_queue.get_nowait()
    except KeyboardInterrupt:
        status = "INTERRUPTED"
    finally:
        try:
            lc_proc.terminate()
            lc_proc.wait(timeout=3)
        except Exception:
            pass
        th.join(timeout=2)

    if status == "BUSY":
        print("  [!] Приложение уже выполняет другой тест (IGDIAG|BUSY). Дождись завершения и повтори.")
        return None
    if status == "ERR":
        print(f"  [!] Ошибка внутри приложения: {payload}")
        return None
    if status == "TIMEOUT":
        print("  [!] Не дождались IGDIAG|END. Проверь, что экран был включён и установлен APK с IosgramDiagReceiver.")
        return None
    if status == "INTERRUPTED":
        print("  [!] Остановлено пользователем (Ctrl+C). Логкат сохранён.")
        return None
    if not payload or payload == "-":
        print("  [!] Приложение не вернуло путь к JSONL-файлу.")
        return None

    local_jsonl = out_dir / f"{run_id}_{mode}.jsonl"
    pull = adb.run(["pull", payload, str(local_jsonl)], timeout=60)
    if pull.returncode != 0 or not local_jsonl.exists():
        print(f"  [!] Не удалось забрать {payload}: {pull.stderr.strip() or pull.stdout.strip()}")
        return None
    print(f"  [+] JSONL сохранён: {local_jsonl.name} ({local_jsonl.stat().st_size} байт)")
    return local_jsonl


def run_interactive_minimize(adb: Adb, pkg: str, run_id: str, seconds: int, out_dir: pathlib.Path) -> Optional[pathlib.Path]:
    print("\n=== Интерактивный тест: сворачивание (проверка отвала прокси и заморозки MARs) ===")
    print("  1. Убедись, что приложение iOSgram сейчас ОТКРЫТО на экране.")
    input("  Нажми Enter, когда будешь готов... ")
    adb.shell(f"monkey -p {pkg} -c android.intent.category.LAUNCHER 1", timeout=10)
    hint = (
        f"  2. Сейчас я запущу наблюдение на {seconds} с.\n"
        "     Через ~5 секунд НАЖМИ «Домой» (сверни приложение, НЕ смахивай из недавних).\n"
        f"     Подожди ~{max(15, seconds - 15)} с и СНОВА открой iOSgram."
    )
    jsonl = run_app_mode(adb, pkg, "watch", f"{run_id}min", seconds, out_dir, extra_hint=hint)
    for fname, cmd in (
        (f"after_minimize_processes_{run_id}.txt", f"dumpsys activity processes {pkg}"),
        (f"after_minimize_bucket_{run_id}.txt", f"am get-standby-bucket {pkg}"),
    ):
        red, _ = redact_text(adb.shell(cmd, timeout=15).stdout)
        (out_dir / fname).write_text(red, encoding="utf-8")
    return jsonl


def run_interactive_vpn(adb: Adb, pkg: str, run_id: str, seconds: int, out_dir: pathlib.Path) -> Optional[pathlib.Path]:
    print("\n=== Интерактивный тест: включение/выключение VPN ===")
    print("  1. Сейчас VPN должен быть ВЫКЛЮЧЕН, приложение iOSgram открыто.")
    input("  Нажми Enter, когда будешь готов... ")
    red_b, _ = redact_text(adb.shell("dumpsys connectivity", timeout=15).stdout)
    (out_dir / f"vpn_connectivity_before_{run_id}.txt").write_text(red_b, encoding="utf-8")
    hint = (
        f"  2. Запущено наблюдение на {seconds} с.\n"
        "     - Сразу ВКЛЮЧИ свой VPN и вернись в iOSgram на ~25 с (посмотри, пишет ли «подключение прокси»).\n"
        "     - Затем ВЫКЛЮЧИ VPN и снова вернись в iOSgram до окончания теста."
    )
    jsonl = run_app_mode(adb, pkg, "watch", f"{run_id}vpn", seconds, out_dir, extra_hint=hint)
    red_a, _ = redact_text(adb.shell("dumpsys connectivity", timeout=15).stdout)
    (out_dir / f"vpn_connectivity_after_{run_id}.txt").write_text(red_a, encoding="utf-8")
    return jsonl


# ---------- анализ JSONL -> summary.json + report.md ----------


def load_events(jsonl_paths: List[pathlib.Path]) -> List[Dict[str, Any]]:
    events: List[Dict[str, Any]] = []
    for p in jsonl_paths:
        if not p.exists():
            continue
        for line in p.read_text(encoding="utf-8", errors="replace").splitlines():
            line = line.strip()
            if not line:
                continue
            try:
                ev = json.loads(line)
                ev["_file"] = p.name
                events.append(ev)
            except json.JSONDecodeError:
                events.append({"type": "parse_error", "_file": p.name, "data": {"raw": line[:200]}})
    return events


def analyze_events(events: List[Dict[str, Any]], device_info: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
    summary: Dict[str, Any] = {
        "generated_at": utc_iso(),
        "device": device_info or {},
        "total_events": len(events),
        "snapshots": [],
        "freeze_gaps": [],
        "false_proxy_hints": [],
        "tspu": {"dns": [], "sni": [], "telegram_tcp": [], "volume": [], "udp": []},
        "byedpi": {"direct": [], "presets": []},
        "proxy": {"trials": [], "conflicts": [], "slow_stops": []},
        "warp": {"obf": [], "endpoints": []},
        "fatals": [],
    }
    for ev in events:
        etype = ev.get("type")
        data = ev.get("data") or {}
        if etype in ("snapshot_before", "snapshot_after"):
            summary["snapshots"].append({"kind": etype, "file": ev.get("_file"), "data": data})
        elif etype == "freeze_gap":
            summary["freeze_gaps"].append({"file": ev.get("_file"), "ms": data.get("ms")})
        elif etype == "watch":
            # Ловим подозрительное состояние: tgProxyEnabled=true или connStates != 3, когда wsEnabled=false.
            ws_en = data.get("wsEnabled")
            tg_en = data.get("tgProxyEnabled")
            conn = data.get("connStates") or []
            if ws_en is False and (tg_en is True or any(s in (4, 5) for s in conn if isinstance(s, int))):
                summary["false_proxy_hints"].append({
                    "file": ev.get("_file"),
                    "up": ev.get("up"),
                    "wsEnabled": ws_en,
                    "tgProxyEnabled": tg_en,
                    "tgProxy": data.get("tgProxy"),
                    "connStates": conn,
                    "wdRestarting": data.get("wdRestarting"),
                })
        elif etype in ("dns", "sni", "telegram_tcp", "volume", "udp"):
            summary["tspu"][etype].append(data)
        elif etype == "direct":
            summary["byedpi"]["direct"].append(data)
        elif etype == "byedpi":
            summary["byedpi"]["presets"].append(data)
        elif etype == "proxy":
            summary["proxy"]["trials"].append({
                "name": data.get("name"),
                "start": data.get("start"),
                "running": data.get("running"),
                "dc2": data.get("dc2"),
                "dc4": data.get("dc4"),
                "wdRestarts": (data.get("state") or {}).get("wdRestarts"),
                "wdReason": (data.get("state") or {}).get("wdReason"),
                "wdRestarting": (data.get("state") or {}).get("wdRestarting"),
                "coreLogTail": str(data.get("coreLog") or "")[-400:],
            })
        elif etype == "conflict":
            summary["proxy"]["conflicts"].append(data)
        elif etype == "stop":
            res = str(data.get("result") or "")
            m_ms = re.search(r"\((\d+)\s*мс\)", res)
            ms = int(m_ms.group(1)) if m_ms else 0
            if ms >= 5000 or "нет ответа" in res or "занята" in res:
                summary["proxy"]["slow_stops"].append({"name": data.get("name"), "result": res, "ms": ms})
        elif etype == "warp_obf":
            summary["warp"]["obf"].append(data)
        elif etype == "warp_endpoint":
            summary["warp"]["endpoints"].append(data)
        elif etype == "fatal":
            summary["fatals"].append(data)

    # Сортируем WARP эндпоинты: сначала без ошибки / быстрее.
    def ep_key(row: Dict[str, Any]) -> Tuple[int, int]:
        core = str(row.get("core") or "").lower()
        ok = 0 if ('"ok":true' in core or '"ok": true' in core) else 1
        return (ok, int(row.get("ms") or 999999))

    summary["warp"]["endpoints"].sort(key=ep_key)
    return summary


def render_report_md(summary: Dict[str, Any], log_highlights: Optional[List[str]] = None) -> str:
    lines: List[str] = ["# Отчёт диагностики iOSgram", ""]
    dev = summary.get("device") or {}
    if dev:
        lines.append(
            f"- **Устройство**: {dev.get('manufacturer', '')} {dev.get('model', '')} "
            f"(Android {dev.get('android_release', '?')}, SDK {dev.get('sdk', '?')}, OneUI {dev.get('oneui', '?')})"
        )
        lines.append(f"- **Пакет**: `{dev.get('pkg', '?')}` v`{dev.get('versionName', '?')}` (debuggable={dev.get('debuggable')})")
        lines.append(f"- **Private DNS**: mode=`{dev.get('private_dns_mode', '?')}` host=`{dev.get('private_dns_specifier', '')}`")
        lines.append("")

    if summary["fatals"]:
        lines += ["## Критические ошибки", ""]
        for f in summary["fatals"]:
            lines.append(f"- `{str(f.get('error', f))[:300]}`")
        lines.append("")

    if summary["freeze_gaps"] or summary["false_proxy_hints"]:
        lines += ["## Заморозки и ложное «подключение прокси»", ""]
        if summary["freeze_gaps"]:
            lines.append(f"- Обнаружено пауз процесса (> 6 с): **{len(summary['freeze_gaps'])}**")
            for g in summary["freeze_gaps"][:10]:
                lines.append(f"  - `{g['file']}`: пауза **{g['ms']} мс**")
        if summary["false_proxy_hints"]:
            lines.append(f"- Кадров с подозрением на ложное состояние прокси (`wsEnabled=false`, но `tgProxyEnabled=true` или reconnect): **{len(summary['false_proxy_hints'])}**")
            for h in summary["false_proxy_hints"][:10]:
                lines.append(f"  - `{h['file']}` up={h['up']}: tgProxy={h['tgProxy']} connStates={h['connStates']} wdRestarting={h['wdRestarting']}")
        lines.append("")

    tspu = summary["tspu"]
    if any(tspu.values()):
        lines += ["## Проверки ТСПУ", ""]
        if tspu["sni"]:
            lines += ["| Сайт | Вердикт | Что помогает |", "|---|---|---|"]
            for s in tspu["sni"]:
                lines.append(f"| {s.get('host')} | {s.get('verdict')} | {(s.get('splitHelps') or '').strip() or '—'} |")
            lines.append("")
        if tspu["telegram_tcp"]:
            ok_dc = sum(1 for r in tspu["telegram_tcp"] if r.get("result") == "OK")
            lines.append(f"- Telegram DC TCP: **{ok_dc}/{len(tspu['telegram_tcp'])}** успешно.")
            bad = [f"{r.get('ip')}:{r.get('port')}={r.get('result')}" for r in tspu["telegram_tcp"] if r.get("result") != "OK"]
            if bad:
                lines.append("  - Ошибки: " + ", ".join(bad[:15]))
        if tspu["volume"]:
            freezes = [v.get("url") for v in tspu["volume"] if v.get("freeze16k")]
            lines.append(f"- Тест 16 КБ: проверено {len(tspu['volume'])}, подозрение на обрыв 10–30 КБ: **{len(freezes)}**")
        if tspu["udp"]:
            lines.append("- UDP/QUIC: " + ", ".join(f"{u.get('test')}({u.get('host')}:{u.get('port')})={u.get('result')}" for u in tspu["udp"]))
        lines.append("")

    if summary["byedpi"]["presets"]:
        lines += ["## ByeDPI (пресеты)", ""]
        d_ok = sum(1 for d in summary["byedpi"]["direct"] if d.get("ok"))
        lines.append(f"- Контроль без обхода: **{d_ok}/{len(summary['byedpi']['direct'])}**")
        lines += ["| Пресет | OK | Жив после | Ошибка / аргументы |", "|---|---|---|---|"]
        for p in sorted(summary["byedpi"]["presets"], key=lambda x: (-int(x.get("ok") or 0), str(x.get("preset")))):
            err = p.get("error") or p.get("args") or ""
            lines.append(f"| `{p.get('preset')}` | {p.get('ok', 0)}/{p.get('of', 0)} | {p.get('aliveAfter', False)} | `{str(err)[:80]}` |")
        lines.append("")

    if summary["proxy"]["trials"] or summary["proxy"]["conflicts"] or summary["proxy"]["slow_stops"]:
        lines += ["## WS-прокси, конфликт с ByeDPI и сторож", ""]
        if summary["proxy"]["trials"]:
            lines += ["| Режим | Старт | Running | DC2 | DC4 | Рестартов сторожа |", "|---|---|---|---|---|---|"]
            for t in summary["proxy"]["trials"]:
                lines.append(f"| `{t['name']}` | {t['start']} | {t['running']} | {t['dc2']} | {t['dc4']} | {t['wdRestarts']} |")
            lines.append("")
        if summary["proxy"]["conflicts"]:
            lines.append("### Конфликт: перезапуск ByeDPI под активным ws-proxy")
            for c in summary["proxy"]["conflicts"]:
                lines.append(f"- start=`{c.get('start')}` before=`{c.get('before')}` byePort=`{c.get('byePort')}` after=`{c.get('after')}`")
            lines.append("")
        if summary["proxy"]["slow_stops"]:
            lines.append("### Медленная остановка / занятая очередь (> 5 с)")
            for s in summary["proxy"]["slow_stops"]:
                lines.append(f"- `{s['name']}`: {s['result']}")
            lines.append("")

    if summary["warp"]["obf"] or summary["warp"]["endpoints"]:
        lines += ["## WARP", ""]
        if summary["warp"]["obf"]:
            lines.append("- Режимы обфускации: " + ", ".join(f"`{o.get('mode')}` ({o.get('applied')})" for o in summary["warp"]["obf"]))
        if summary["warp"]["endpoints"]:
            lines += ["| Endpoint | мс | Ответ ядра |", "|---|---|---|"]
            for e in summary["warp"]["endpoints"][:15]:
                lines.append(f"| `{e.get('endpoint')}` | {e.get('ms')} | `{str(e.get('core'))[:80]}` |")
            lines.append("")

    if log_highlights:
        lines += ["## Выдержки из logcat (E/proxy, ошибки, краши)", ""]
        for row in log_highlights[:30]:
            lines.append(f"- `{row[:200]}`")
        lines.append("")

    text = "\n".join(lines).rstrip() + "\n"
    red, _ = redact_text(text)
    return red


def extract_log_highlights(out_dir: pathlib.Path) -> List[str]:
    found: List[str] = []
    pat = re.compile(r"(E/proxy|connect failed|errno=|FATAL EXCEPTION|Watchdog|restart #|ALREADY_RUNNING|code -)", re.IGNORECASE)
    for lf in sorted(out_dir.glob("logcat_*.txt")):
        for line in lf.read_text(encoding="utf-8", errors="replace").splitlines():
            if pat.search(line):
                red, _ = redact_text(line.strip())
                found.append(f"[{lf.name}] {red}")
                if len(found) >= 40:
                    return found
    return found


# ---------- GitHub CLI загрузка ----------


def check_gh() -> Tuple[bool, str]:
    if not shutil.which("gh"):
        return False, "Не найден GitHub CLI (gh). Установи: https://cli.github.com/ (Windows: `winget install --id GitHub.cli`)."
    if not shutil.which("git"):
        return False, "Не найден git. Установи: https://git-scm.com/."
    auth = subprocess.run(["gh", "auth", "status"], capture_output=True, text=True, encoding="utf-8", errors="replace")
    if auth.returncode != 0:
        return False, "GitHub CLI не авторизован. Выполни в терминале: `gh auth login`."
    return True, "OK"


def ensure_branch(repo: str, branch: str, allow_default: bool) -> Tuple[bool, str]:
    info = subprocess.run(
        ["gh", "repo", "view", repo, "--json", "isPrivate,defaultBranchRef"],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    if info.returncode != 0:
        return False, f"Не удалось открыть репозиторий {repo}: {info.stderr.strip()}"
    meta = json.loads(info.stdout)
    default_branch = (meta.get("defaultBranchRef") or {}).get("name") or "main"
    if branch in ("main", "master", default_branch) and not allow_default:
        return False, f"Загрузка в основную ветку `{branch}` заблокирована. Выбери отдельную ветку (например `diag`)."
    if not meta.get("isPrivate", False):
        return False, f"Репозиторий {repo} публичный! Чтобы не выложить логи наружу, используй приватный репозиторий или флаг --allow-public."
    ref = subprocess.run(["gh", "api", f"repos/{repo}/git/ref/heads/{branch}"], capture_output=True, text=True, encoding="utf-8", errors="replace")
    if ref.returncode == 0:
        return True, f"ветка `{branch}` уже существует"
    base_ref = subprocess.run(["gh", "api", f"repos/{repo}/git/ref/heads/{default_branch}"], capture_output=True, text=True, encoding="utf-8", errors="replace")
    if base_ref.returncode != 0:
        return False, f"Не удалось получить SHA базовой ветки `{default_branch}`: {base_ref.stderr.strip()}"
    sha = json.loads(base_ref.stdout)["object"]["sha"]
    create = subprocess.run(
        ["gh", "api", "--method", "POST", f"repos/{repo}/git/refs", "-f", f"ref=refs/heads/{branch}", "-f", f"sha={sha}"],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    if create.returncode != 0:
        return False, f"Не удалось создать ветку `{branch}`: {create.stderr.strip()}"
    return True, f"создана ветка `{branch}` от `{default_branch}`"


def upload_results_gh(run_dir: pathlib.Path, repo: str, branch: str, allow_default: bool = False, allow_public: bool = False) -> Tuple[bool, str]:
    ok, msg = check_gh()
    if not ok:
        return False, msg
    if not allow_public:
        ok_b, msg_b = ensure_branch(repo, branch, allow_default)
        if not ok_b:
            return False, msg_b
    else:
        # Даже для публичного проверим существование ветки.
        ref = subprocess.run(["gh", "api", f"repos/{repo}/git/ref/heads/{branch}"], capture_output=True, text=True)
        if ref.returncode != 0:
            info = subprocess.run(["gh", "repo", "view", repo, "--json", "defaultBranchRef"], capture_output=True, text=True)
            default_branch = (json.loads(info.stdout).get("defaultBranchRef") or {}).get("name") or "main"
            if branch in ("main", "master", default_branch) and not allow_default:
                return False, f"Загрузка в `{branch}` заблокирована."
            sha = json.loads(subprocess.check_output(["gh", "api", f"repos/{repo}/git/ref/heads/{default_branch}"], text=True))["object"]["sha"]
            subprocess.run(["gh", "api", "--method", "POST", f"repos/{repo}/git/refs", "-f", f"ref=refs/heads/{branch}", "-f", f"sha={sha}"], check=True)

    run_name = run_dir.name
    with tempfile.TemporaryDirectory(prefix="iosgram_gh_") as tmp:
        wt = pathlib.Path(tmp) / "repo"
        clone = subprocess.run(
            ["gh", "repo", "clone", repo, str(wt), "--", "--depth", "1", "--branch", branch],
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
        )
        if clone.returncode != 0:
            return False, f"Ошибка клонирования {repo}@{branch}: {clone.stderr.strip()}"
        dst = wt / "diagnostics" / "runs" / run_name
        dst.mkdir(parents=True, exist_ok=True)
        redact_stats: Dict[str, int] = {}
        for src in sorted(run_dir.iterdir()):
            if not src.is_file():
                continue
            target = dst / src.name
            if src.suffix.lower() in (".txt", ".md", ".json", ".jsonl", ".xml", ".pbtxt", ".log"):
                red, cnt = redact_text(src.read_text(encoding="utf-8", errors="replace"))
                target.write_text(red, encoding="utf-8")
                for k, v in cnt.items():
                    redact_stats[k] = redact_stats.get(k, 0) + v
            else:
                shutil.copy2(src, target)
                split_large_file(target)
        (dst / "UPLOAD_INFO.json").write_text(
            json.dumps({"uploaded_at": utc_iso(), "repo": repo, "branch": branch, "redactions": redact_stats}, indent=2, ensure_ascii=False) + "\n",
            encoding="utf-8",
        )
        subprocess.run(["git", "-C", str(wt), "add", str(dst.relative_to(wt))], check=True)
        status = subprocess.run(["git", "-C", str(wt), "status", "--porcelain"], capture_output=True, text=True, check=True)
        if not status.stdout.strip():
            return True, "Нет новых файлов для коммита."
        subprocess.run(["git", "-C", str(wt), "commit", "-m", f"diag: add run {run_name}"], check=True)
        push = subprocess.run(["git", "-C", str(wt), "push", "origin", branch], capture_output=True, text=True, encoding="utf-8", errors="replace")
        if push.returncode != 0:
            return False, f"Ошибка push: {push.stderr.strip()}"
        return True, f"https://github.com/{repo}/tree/{branch}/diagnostics/runs/{run_name}"


def resolve_upload_target(args: argparse.Namespace, cfg: Dict[str, Any]) -> Tuple[Optional[str], Optional[str]]:
    repo = args.repo or cfg.get("repo")
    branch = args.branch or cfg.get("branch")
    if args.no_upload:
        return None, None
    if not repo and sys.stdin.isatty():
        repo = input("Репозиторий GitHub (формат автор/название, Enter — пропустить): ").strip() or None
    if repo and not branch:
        if sys.stdin.isatty():
            branch = input("Ветка для отчётов [diag]: ").strip() or "diag"
        else:
            branch = "diag"
    if repo and branch:
        cfg["repo"] = repo
        cfg["branch"] = branch
        save_config(cfg)
    return repo, branch


# ---------- selftest ----------


def run_selftest() -> int:
    print("=== Selftest IosgramDiag runner ===")
    with tempfile.TemporaryDirectory(prefix="iosgram_diag_self_") as td:
        tmp = pathlib.Path(td)
        # 1. redact
        sample = 'PrivateKey = AbCdEf0123456789+/==\nmy.workers.dev\nuser@example.com\n'
        red, counts = redact_text(sample)
        assert "AbCdEf" not in red and "my.workers.dev" not in red and "user@example.com" not in red, red
        assert counts, counts
        print("  [OK] redact_text:", counts)

        # 2. redact_xml_prefs
        xml = '<map><string name="mt_secret">0123456789abcdef0123456789abcdef</string><string name="mode">auto</string></map>'
        safe_xml, _ = redact_xml_prefs(xml)
        assert "0123456789abcdef" not in safe_xml and "auto" in safe_xml, safe_xml
        print("  [OK] redact_xml_prefs")

        # 3. jsonl -> summary.json + report.md
        jpath = tmp / "self_test.jsonl"
        sample_events = [
            {"type": "snapshot_before", "up": 1000, "data": {"wsEnabled": True, "wsMode": "auto"}},
            {"type": "freeze_gap", "up": 9000, "data": {"ms": 7500}},
            {"type": "watch", "up": 10000, "data": {"wsEnabled": False, "tgProxyEnabled": True, "tgProxy": "127.0.0.1:1443", "connStates": [5]}},
            {"type": "sni", "up": 12000, "data": {"host": "www.youtube.com", "verdict": "похоже на фильтр по SNI", "splitHelps": " TCP-split;"}},
            {"type": "telegram_tcp", "up": 13000, "data": {"ip": "149.154.167.51", "port": 443, "result": "OK"}},
            {"type": "byedpi", "up": 15000, "data": {"preset": "oob1", "ok": 4, "of": 5, "aliveAfter": True, "args": "-o1"}},
            {"type": "proxy", "up": 20000, "data": {"name": "worker_only / chunk_relay", "start": "OK (800 мс)", "running": True, "dc2": "OK", "dc4": "OK", "state": {"wdRestarts": 0}}},
            {"type": "conflict", "up": 22000, "data": {"start": "OK", "before": "OK", "byePort": 1080, "after": "TIMEOUT"}},
            {"type": "stop", "up": 23000, "data": {"name": "worker_only", "result": "OK (6200 мс)"}},
            {"type": "warp_endpoint", "up": 25000, "data": {"endpoint": "162.159.192.1:2408", "ms": 320, "core": '{"ok":true}'}},
            {"type": "warp_endpoint", "up": 25500, "data": {"endpoint": "162.159.195.1:2408", "ms": 6000, "core": '{"ok":false}'}},
        ]
        jpath.write_text("\n".join(json.dumps(e, ensure_ascii=False) for e in sample_events) + "\n", encoding="utf-8")
        summary = analyze_events(load_events([jpath]), {"pkg": DIAG_PKG, "debuggable": True, "model": "SM-A556E"})
        md = render_report_md(summary, ["[logcat] E/proxy: connect failed errno=113"])
        assert "SM-A556E" in md and "7500" in md and "oob1" in md and "162.159.192.1:2408" in md and "6200" in md, md
        assert summary["warp"]["endpoints"][0]["endpoint"] == "162.159.192.1:2408"
        print("  [OK] analyze_events + render_report_md")

        # 4. perfetto config & broadcast args
        pcfg = build_perfetto_config(15000)
        assert "duration_ms: 15000" in pcfg and "linux.ftrace" in pcfg and "android.surfaceflinger.frametimeline" in pcfg
        bargs = build_broadcast_args(DIAG_PKG, "tspu", "r1", 120)
        assert f"{DIAG_PKG}/{RECEIVER}" in bargs and "tspu" in bargs
        print("  [OK] build_perfetto_config + build_broadcast_args")

        # 5. split_large_file (порог временно эмулируем маленьким chunk_size на копии >= 1 байт — проверяем SHA256 вручную)
        big = tmp / "fake.bin"
        big.write_bytes(b"A" * 1024 + b"B" * 1024)
        orig_sha = sha256_file(big)
        global SPLIT_THRESHOLD_BYTES
        old_thr = SPLIT_THRESHOLD_BYTES
        try:
            SPLIT_THRESHOLD_BYTES = 1000
            manifest = split_large_file(big, chunk_size=1024)
            assert manifest is not None and manifest.exists() and not big.exists()
            meta = json.loads(manifest.read_text(encoding="utf-8"))
            joined = b"".join((tmp / p["name"]).read_bytes() for p in meta["parts"])
            assert hashlib.sha256(joined).hexdigest() == orig_sha
        finally:
            SPLIT_THRESHOLD_BYTES = old_thr
        print("  [OK] split_large_file SHA-256")

    print("ВСЁ В ПОРЯДКЕ: selftest пройден.")
    return 0


# ---------- точка входа ----------


def pick_mode_interactive() -> str:
    print("\n=== Диагностика iOSgram ===")
    print("  1) snapshot  — быстрый снимок состояния (~10 с)")
    print("  2) tspu      — проверка ТСПУ: DNS/DoH, SNI, Telegram DC, 16 КБ, UDP/QUIC (~3 мин)")
    print("  3) byedpi    — перебор всех пресетов ByeDPI (~4 мин)")
    print("  4) proxy     — перебор режимов WS-прокси + конфликт с ByeDPI (~5 мин)")
    print("  5) warp      — перебор обфускаций и эндпоинтов WARP (~6 мин)")
    print("  6) minimize  — интерактивно: сворачивание приложения и MARs (~1 мин)")
    print("  7) vpn       — интерактивно: включение/выключение VPN (~1.5 мин)")
    print("  8) perfetto  — только запись полной трассы Perfetto (~1 мин)")
    print("  9) full      — ВСЁ сразу + Perfetto (~20 мин)")
    print("  0) selftest  — проверить скрипт без телефона")
    mapping = {
        "1": "snapshot",
        "2": "tspu",
        "3": "byedpi",
        "4": "proxy",
        "5": "warp",
        "6": "minimize",
        "7": "vpn",
        "8": "perfetto",
        "9": "full",
        "0": "selftest",
    }
    choice = input("Выбери номер [1]: ").strip() or "1"
    return mapping.get(choice, choice)


def main() -> int:
    parser = argparse.ArgumentParser(description="ПК-раннер для IosgramDiag")
    parser.add_argument("--mode", help="Режим: snapshot,watch,tspu,byedpi,proxy,warp,minimize,vpn,perfetto,full,selftest,gh-test,upload")
    parser.add_argument("--pkg", help=f"Пакет приложения (авто: {DIAG_PKG} или {DEFAULT_PKG})")
    parser.add_argument("--serial", help="Серийный номер устройства adb")
    parser.add_argument("--seconds", type=int, help="Длительность для watch/minimize/vpn/perfetto")
    parser.add_argument("--out", default="diag-out", help="Папка для результатов (по умолчанию diag-out)")
    parser.add_argument("--run-id", help="Идентификатор прогона")
    parser.add_argument("--perfetto", action="store_true", help="Писать трассу Perfetto параллельно с тестом")
    parser.add_argument("--skip-interactive", action="store_true", help="В режиме full пропустить minimize/vpn")
    parser.add_argument("--keep-screen-on", action="store_true", help="Временно включить stay-on по USB на время прогона")
    parser.add_argument("--repo", help="GitHub репозиторий автор/название (запоминается)")
    parser.add_argument("--branch", help="Ветка GitHub для загрузки (создаётся, если нет; запоминается)")
    parser.add_argument("--no-upload", action="store_true", help="Не загружать результаты в GitHub")
    parser.add_argument("--allow-default-branch", action="store_true", help="Разрешить запись в основную ветку")
    parser.add_argument("--allow-public", action="store_true", help="Разрешить загрузку в публичный репозиторий")
    parser.add_argument("--upload-dir", help="Папка существующего прогона для --mode upload")
    parser.add_argument("--reset-config", action="store_true", help="Сбросить сохранённые репозиторий/ветку")
    args = parser.parse_args()

    cfg = {} if args.reset_config else load_config()
    if args.reset_config:
        save_config(cfg)
        print("Сохранённые настройки GitHub сброшены.")

    mode_str = args.mode or (pick_mode_interactive() if sys.stdin.isatty() else "snapshot")
    if mode_str == "selftest":
        return run_selftest()
    if mode_str == "gh-test":
        repo, branch = resolve_upload_target(args, cfg)
        if not repo or not branch:
            print("Укажи --repo автор/название --branch ветка.")
            return 1
        ok, msg = check_gh()
        print("gh:", msg)
        if not ok:
            return 1
        ok_b, msg_b = ensure_branch(repo, branch, args.allow_default_branch)
        print("branch:", msg_b)
        return 0 if ok_b else 1
    if mode_str == "upload":
        base = pathlib.Path(args.upload_dir) if args.upload_dir else None
        if base is None:
            out_root = pathlib.Path(args.out)
            runs = sorted(p for p in out_root.iterdir() if p.is_dir()) if out_root.exists() else []
            if not runs:
                print("Нет готовых папок с результатами в", out_root)
                return 1
            base = runs[-1]
        repo, branch = resolve_upload_target(args, cfg)
        if not repo or not branch:
            print("Загрузка отменена (не заданы репозиторий/ветка).")
            return 1
        ok, msg = upload_results_gh(base, repo, branch, args.allow_default_branch, args.allow_public)
        print(("Готово: " if ok else "Ошибка: ") + msg)
        return 0 if ok else 1

    adb_bin = find_adb()
    if not adb_bin:
        print("Не найден adb. Скачай platform-tools и добавь в PATH или положи папку platform-tools рядом со скриптом.")
        return 1
    adb = Adb(adb_bin, args.serial)
    devs = adb.devices()
    ready = [d for d in devs if d[1] == "device"]
    if not ready:
        print("Устройство adb не подключено или не авторизовано. Текущий список:", devs)
        print("Подсказка: включи «Отладку по USB» или «Отладку по Wi-Fi» и подтверди запрос на экране телефона.")
        return 1
    if not args.serial:
        adb.serial = ready[0][0]
    print(f"Устройство: {adb.serial}")

    pkg = args.pkg
    if not pkg:
        if adb.package_installed(DIAG_PKG):
            pkg = DIAG_PKG
        elif adb.package_installed(DEFAULT_PKG):
            pkg = DEFAULT_PKG
        else:
            print(f"Не найдены ни {DIAG_PKG}, ни {DEFAULT_PKG}. Укажи пакет через --pkg.")
            return 1
    debuggable = adb.is_debuggable(pkg)
    has_rx = adb.has_diag_receiver(pkg)
    print(f"Пакет: {pkg} | debuggable={debuggable} | IosgramDiagReceiver={has_rx}")
    if not has_rx and mode_str != "perfetto":
        print("ВНИМАНИЕ: в этом APK нет IosgramDiagReceiver — команды приложению не дойдут.")
        print("Собери диагностический APK с `python3 tools/diag-kit/install.py .` (см. tools/diag-kit/README.md).")

    run_id = safe_run_id(args.run_id)
    out_dir = pathlib.Path(args.out) / f"{run_id}-{mode_str.replace(',', '_')}"
    out_dir.mkdir(parents=True, exist_ok=True)
    device_info = collect_device_info(adb, pkg, out_dir, debuggable)

    modes = [m.strip() for m in mode_str.split(",") if m.strip()]
    if modes == ["full"]:
        modes = ["snapshot", "tspu", "byedpi", "proxy", "warp"]
        if not args.skip_interactive and sys.stdin.isatty():
            modes += ["minimize", "vpn"]
        args.perfetto = True

    stayon_changed = False
    perfetto_session: Optional[PerfettoSession] = None
    jsonls: List[pathlib.Path] = []
    try:
        if args.keep_screen_on:
            adb.shell("svc power stayon usb", timeout=10)
            stayon_changed = True
        if args.perfetto or modes == ["perfetto"]:
            total_dur = (args.seconds or DEFAULT_SECONDS["perfetto"]) if modes == ["perfetto"] else 1200
            ps = PerfettoSession(adb, run_id, out_dir, total_dur)
            if ps.start():
                perfetto_session = ps
        if modes == ["perfetto"]:
            dur = args.seconds or DEFAULT_SECONDS["perfetto"]
            for i in range(dur):
                print_step(i + 1, dur, "запись трассы Perfetto")
                time.sleep(1)
        else:
            for idx, m in enumerate(modes, 1):
                if m == "perfetto":
                    continue
                secs = args.seconds or DEFAULT_SECONDS.get(m, 120)
                print(f"\n[{idx}/{len(modes)}] Запуск шага `{m}`...")
                if m == "minimize":
                    res = run_interactive_minimize(adb, pkg, run_id, secs, out_dir)
                elif m == "vpn":
                    res = run_interactive_vpn(adb, pkg, run_id, secs, out_dir)
                else:
                    res = run_app_mode(adb, pkg, m, f"{run_id}_{idx}", secs, out_dir)
                if res:
                    jsonls.append(res)
    finally:
        if perfetto_session is not None:
            perfetto_session.stop_and_pull()
        if stayon_changed:
            adb.shell("svc power stayon false", timeout=10)

    events = load_events(jsonls)
    summary = analyze_events(events, device_info)
    highlights = extract_log_highlights(out_dir)
    (out_dir / "summary.json").write_text(json.dumps(summary, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    (out_dir / "report.md").write_text(render_report_md(summary, highlights), encoding="utf-8")
    print(f"\nГотово! Результаты сохранены в: {out_dir}")
    print(f"  - краткий отчёт: {out_dir / 'report.md'}")
    print(f"  - сводка JSON:   {out_dir / 'summary.json'}")

    repo, branch = resolve_upload_target(args, cfg)
    if repo and branch:
        ask = True
        if sys.stdin.isatty() and not args.repo:
            ans = input(f"\nЗагрузить результаты в GitHub {repo} (ветка {branch})? [Д/н]: ").strip().lower()
            ask = ans in ("", "д", "да", "y", "yes")
        if ask:
            ok, msg = upload_results_gh(out_dir, repo, branch, args.allow_default_branch, args.allow_public)
            print(("Загружено: " if ok else "Ошибка загрузки: ") + msg)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
