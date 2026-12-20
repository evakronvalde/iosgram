"""Сбор трасс Perfetto.

Что даёт: планировщик CPU, частоты, простой, активность процессов/потоков, дисковый ввод-вывод,
задержки Binder, кадры интерфейса. Это позволяет ответить на вопросы «кто жрёт CPU»,
«почему лагает», «что происходит в фоне», не прибегая к root.

Метод (Android 10+…17, без root):
  1) отправляем конфиг трассы в /data/local/tmp/iosgram_perfetto.cfg;
  2) запускаем `perfetto --txt -c <cfg> -o /data/misc/perfetto-traces/<name>`;
  3) ждём завершения (файл перестал расти / процесс завершился);
  4) скачиваем трассу и проверяем размер;
  5) при неудаче пробуем упрощённый путь `--atrace-categories`.

Трассы НЕ публикуются автоматически: они большие и могут содержать имена процессов.
По умолчанию они остаются локально (см. redact/packaging).
"""

from __future__ import annotations

import json
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from .config import CONFIG_DIR
from .errors import AdbError
from .version import APP_PACKAGE, get_package

REMOTE_DIR = "/data/misc/perfetto-traces"
REMOTE_FALLBACK_DIR = "/data/local/tmp"
REMOTE_CFG = "/data/local/tmp/iosgram_perfetto.cfg"


def default_config_text(duration_ms: int = 15000, buffers_kb: int = 24576,
                        package: str | None = None) -> str:
    package = package or get_package()
    """Текстовая конфигурация Perfetto (proto-text), проверенная на Android 10+."""
    return f"""
buffers: {{
  size_kb: {buffers_kb}
  fill_policy: RING_BUFFER
}}
data_sources: {{
  config {{
    name: "linux.ftrace"
    target_buffer: 0
    ftrace_config {{
      ftrace_events: "sched/sched_switch"
      ftrace_events: "sched/sched_wakeup"
      ftrace_events: "sched/sched_waking"
      ftrace_events: "power/cpu_frequency"
      ftrace_events: "power/cpu_idle"
      ftrace_events: "power/suspend_resume"
      ftrace_events: "binder/binder_transaction"
      ftrace_events: "binder/binder_transaction_received"
      ftrace_events: "kmem/rss_stat"
      ftrace_events: "f2fs/f2fs_sync_file_enter"
      ftrace_events: "f2fs/f2fs_sync_file_exit"
      atrace_categories: "am"
      atrace_categories: "wm"
      atrace_categories: "gfx"
      atrace_categories: "view"
      atrace_categories: "input"
      atrace_categories: "dalvik"
      atrace_categories: "res"
      atrace_categories: "binder_driver"
      atrace_categories: "power"
      atrace_categories: "freq"
      atrace_categories: "idle"
      atrace_apps: "{package}"
      buffer_size_kb: 8192
      drain_period_ms: 250
    }}
  }}
}}
data_sources: {{
  config {{
    name: "linux.process_stats"
    target_buffer: 0
    process_stats_config {{
      scan_all_processes_on_start: true
      proc_stats_poll_ms: 1000
    }}
  }}
}}
data_sources: {{
  config {{
    name: "android.sys_stats"
    target_buffer: 0
    sys_stats_config {{
      meminfo_period_ms: 1000
      vmstat_period_ms: 1000
      stat_period_ms: 1000
      cpufreq_period_ms: 500
    }}
  }}
}}
data_sources: {{
  config {{
    name: "android.package_list"
    target_buffer: 0
  }}
}}
data_sources: {{
  config {{
    name: "android.log"
    target_buffer: 0
    android_log_config {{
      min_prio: PRIO_INFO
    }}
  }}
}}
duration_ms: {duration_ms}
flush_period_ms: 1000
""".replace("{PACKAGE_PLACEHOLDER}", "org.telegram.messenger")


@dataclass
class TraceResult:
    name: str
    ok: bool
    remote_path: str = ""
    local_path: str = ""
    size_bytes: int = 0
    duration_s: float = 0.0
    error: str = ""
    method: str = ""
    at_utc: str = ""

    def as_dict(self) -> dict[str, Any]:
        return {
            "name": self.name, "ok": self.ok, "remote": self.remote_path,
            "local": self.local_path, "size_bytes": self.size_bytes,
            "duration_s": round(self.duration_s, 1), "error": self.error,
            "method": self.method, "at_utc": self.at_utc,
        }


class Perfetto:
    def __init__(self, adb, log, out_dir: Path) -> None:
        self.adb = adb
        self.log = log
        self.out_dir = Path(out_dir)
        try:
            cfg = json.loads((CONFIG_DIR / "perfetto.json").read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError):
            cfg = {}
        self.cfg = cfg
        self.results: list[TraceResult] = []

    def available(self, caps: dict[str, bool]) -> bool:
        return bool(caps.get("perfetto"))

    # ------------------------------------------------------------------
    def capture(self, name: str, duration_s: float = 15.0) -> TraceResult:
        """Записать трассу заданной длительности."""
        ts = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
        remote = f"{REMOTE_DIR}/iosgram_{name}_{ts}.perfetto-trace"
        local = self.out_dir / f"perfetto_{name}_{ts}.perfetto-trace"
        res = TraceResult(name=name, ok=False, remote_path=remote, local_path=str(local),
                          at_utc=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"))
        duration_ms = int(duration_s * 1000)
        text = default_config_text(duration_ms)
        cfg_local = self.out_dir / f"perfetto_{name}_{ts}.cfg"
        self.out_dir.mkdir(parents=True, exist_ok=True)
        cfg_local.write_text(text, encoding="utf-8")
        try:
            self.adb.push(cfg_local, REMOTE_CFG)
        except AdbError as e:
            res.error = f"не удалось отправить конфиг: {e}"
            self.results.append(res)
            self.log.warn(res.error)
            return res

        import time

        start = time.monotonic()
        try:
            self.adb.shell_bg(
                f"perfetto --txt -c {REMOTE_CFG} -o {remote} --background",
                timeout=20)
        except AdbError as e:
            # старые/урезанные сборки: запускаем синхронно (adb-call сам дождётся)
            self.log.warn(f"запуск perfetto в фоне не удался ({e}); пробую синхронно")
        # ждём, пока трасса допишется
        deadline = start + duration_s + 60
        last_size = -1
        while time.monotonic() < deadline:
            time.sleep(3)
            size_txt = self.adb.shell(f"stat -c %s {remote} 2>/dev/null", check=False, timeout=20)
            size = int(size_txt.strip()) if size_txt.strip().isdigit() else 0
            if size > 0 and size == last_size and time.monotonic() - start > duration_s:
                break
            last_size = size
        res.duration_s = time.monotonic() - start
        try:
            self.adb.pull(remote, local, timeout=600)
            res.size_bytes = local.stat().st_size
            res.ok = res.size_bytes > 1024
            res.method = "perfetto --txt (полный конфиг)"
        except AdbError as e:
            res.error = f"не удалось скачать трассу: {e}"
            self.log.warn(res.error)
        if not res.ok:
            # упрощённый вариант: atrace-категории напрямую
            alt = self._capture_atrace(name, ts, duration_s)
            if alt.ok:
                alt.error = res.error
                self.results.append(alt)
                return alt
        self.results.append(res)
        (self.log.info if res.ok else self.log.warn)(
            f"Perfetto «{name}»: {'ок' if res.ok else 'неудача'}, "
            f"{res.size_bytes / 1024:.0f} КБ за {res.duration_s:.0f} с")
        try:
            self.adb.shell(f"rm -f {remote} {REMOTE_CFG}", check=False, timeout=20)
        except AdbError:
            pass
        return res

    def _capture_atrace(self, name: str, ts: str, duration_s: float) -> TraceResult:
        """Запасной способ: `perfetto -a` (быстрые категории atrace)."""
        remote = f"{REMOTE_DIR}/iosgram_{name}_{ts}_atrace.perfetto-trace"
        local = self.out_dir / f"perfetto_{name}_{ts}_atrace.perfetto-trace"
        res = TraceResult(name=name + "_atrace", ok=False, remote_path=remote,
                          local_path=str(local), method="perfetto -a (упрощённый)",
                          at_utc=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"))
        cats = "sched freq idle am wm gfx view binder_driver dalvik"
        try:
            self.adb.shell(f"perfetto -a {cats} -o {remote} -t {int(duration_s)}s", timeout=60)
            import time

            time.sleep(2)
            self.adb.pull(remote, local, timeout=600)
            res.size_bytes = local.stat().st_size
            res.ok = res.size_bytes > 1024
        except AdbError as e:
            res.error = str(e)[:300]
        return res

    # ------------------------------------------------------------------
    def capture_series(self, label: str, durations: list[float]) -> list[TraceResult]:
        out = []
        for idx, dur in enumerate(durations, 1):
            out.append(self.capture(f"{label}_{idx}", duration_s=dur))
        return out

    def as_list(self) -> list[dict[str, Any]]:
        return [r.as_dict() for r in self.results]
