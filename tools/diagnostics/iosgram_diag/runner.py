"""Движок прогона: собирает модули вместе, ведёт прогон, пишет артефакты.

Принципы:
  * модульность: каждый шаг (`env`, `network`, `byedpi`, …) можно запустить отдельно;
  * изоляция ошибок: падение одного шага не уничтожает результаты остальных;
  * честные статусы: `выполнен`, `частично`, `не выполнен`, `пропущен (нет условия)`,
    `ожидает пользователя`;
  * всё пишется в `runs/<дата_время>/`: manifest.json, summary.json, report.md,
    metrics/, logs/, screenshots/, network/, byedpi/, proxy/, performance/, battery/,
    traces/, configurations/, recommendations/;
  * в самом конце всегда выполняется восстановление состояния и проверка Private DNS.
"""

from __future__ import annotations

import json
import platform
import shutil
import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Callable

from . import version as V
from .adb import Adb, find_adb
from .battery import BatteryProbe
from .byedpi import ByeDpi
from .combos import InteractionMatrix
from .config import STEP_TITLES, Settings, profile_steps
from .device import DeviceProbe, DeviceInfo
from .envcheck import run_env_check
from .errors import AdbError, AdbLost, EnvProblem, SafeStop, StepFailed, StepSkipped, UserAbort
from .functional import FunctionalTests
from .githubsync import GithubSync
from .log import Logger
from .logcat import LogcatSession
from .metrics import MetricsWriter
from .nav import Navigator
from .netprobe import NetProbe, summarize_stages, diagnose_failure_stage
from .perf import PerfProbe
from .perfetto import Perfetto
from .procs import ProcProbe
from .privatedns import PrivateDns
from .probes_app import AppProbes
from .restore import Restorer, write_restore_files
from .safety import CommandGuard
from .selectors import SelectorMap, load_selectors
from .snapshot import Snapshotter, StateSnapshot
from .stability import StabilityWatcher
from .stress import StressTests
from .ui import Ui
from .wsproxy import WsProxy

STATUS_DONE = "выполнен"
STATUS_PARTIAL = "частично"
STATUS_FAIL = "не выполнен"
STATUS_SKIP = "пропущен"
STATUS_USER = "ожидает пользователя"


@dataclass
class StepOutcome:
    step: str
    title: str
    status: str = STATUS_SKIP
    started_utc: str = ""
    finished_utc: str = ""
    duration_s: float = 0.0
    detail: str = ""
    artifacts: list[str] = field(default_factory=list)
    error: str = ""

    def as_dict(self) -> dict[str, Any]:
        return {"step": self.step, "title": self.title, "status": self.status,
                "started_utc": self.started_utc, "finished_utc": self.finished_utc,
                "duration_s": round(self.duration_s, 1), "detail": self.detail,
                "artifacts": self.artifacts, "error": self.error}


@dataclass
class RunResult:
    run_id: str
    run_dir: Path
    profile: str
    steps: list[StepOutcome] = field(default_factory=list)
    manifest: dict[str, Any] = field(default_factory=dict)
    summary: dict[str, Any] = field(default_factory=dict)
    aborted: bool = False

    def as_dict(self) -> dict[str, Any]:
        return {"run_id": self.run_id, "profile": self.profile,
                "steps": [s.as_dict() for s in self.steps],
                "manifest": self.manifest, "summary": self.summary,
                "aborted": self.aborted}

    @property
    def ok_count(self) -> int:
        return sum(1 for s in self.steps if s.status in (STATUS_DONE, STATUS_PARTIAL))


class Runner:
    """Один прогон диагностики."""

    def __init__(self, settings: Settings, interaction, log: Logger | None = None,
                 progress: Callable[[str, float, str], None] | None = None) -> None:
        self.settings = settings
        self.interaction = interaction
        self.progress_cb = progress
        self.run_id = datetime.now().strftime("%Y-%m-%d_%H-%M-%S")
        self.run_dir = settings.runs_dir / self.run_id
        self.relay_dir = self.run_dir / "logs" / "device"
        for sub in ("logs", "logs/device", "network", "proxy", "byedpi", "performance",
                    "memory", "battery", "traces", "screenshots", "bugreports", "metrics",
                    "configurations", "recommendations", "functional", "ui", "stability",
                    "stress", "runs_meta"):
            (self.run_dir / sub).mkdir(parents=True, exist_ok=True)
        log = log or Logger(run_dir=self.run_dir,
                           mirror=(interaction.notify if hasattr(interaction, "notify") else None))
        self.log = log
        self.metrics = MetricsWriter(self.run_dir / "metrics")
        self.guard = CommandGuard(
            consents=settings.get("safety.consents", []) or [],
            allow_settings_keys=settings.get("safety.allow_settings_keys", []) or [])
        self.adb: Adb | None = None
        self.device: DeviceInfo | None = None
        self.result = RunResult(run_id=self.run_id, run_dir=self.run_dir,
                                profile=settings.get("run.profile", "полный"))
        self._steps: dict[str, Callable[[], StepOutcome]] = {
            "env": self.step_env,
            "adb": self.step_adb,
            "device": self.step_device,
            "privatedns_before": self.step_privatedns_before,
            "app_info": self.step_app_info,
            "snapshot": self.step_snapshot,
            "collect_baseline": self.step_collect_baseline,
            "network": self.step_network,
            "network_basic": self.step_network_basic,
            "routes": self.step_routes,
            "byedpi": self.step_byedpi,
            "byedpi_autotune": self.step_byedpi_autotune,
            "interaction_matrix": self.step_interaction_matrix,
            "functional": self.step_functional,
            "ui": self.step_ui,
            "performance": self.step_performance,
            "battery": self.step_battery,
            "perfetto": self.step_perfetto,
            "stability": self.step_stability,
            "stress": self.step_stress,
            "privatedns_after": self.step_privatedns_after,
            "restore": self.step_restore,
            "analysis": self.step_analysis,
            "report": self.step_report,
            "github": self.step_github,
        }
        # общее состояние между шагами
        self.pdns: PrivateDns | None = None
        self.dns_before = None
        self.snapshot: StateSnapshot | None = None
        self.logcat: LogcatSession | None = None
        self.nav: Navigator | None = None
        self.ui: Ui | None = None
        self.sel: SelectorMap | None = None
        self.ws: WsProxy | None = None
        self.bye: ByeDpi | None = None
        self.procs: ProcProbe | None = None
        self.net: NetProbe | None = None
        self.probes: AppProbes | None = None
        self.perf: PerfProbe | None = None
        self.battery: BatteryProbe | None = None
        self.perfetto: Perfetto | None = None
        self.stability: StabilityWatcher | None = None
        self.restore_report = None
        self.artifacts: dict[str, Any] = {}

    # ------------------------------------------------------------------
    def _notify(self, title: str, fraction: float, status: str = "") -> None:
        if self.progress_cb:
            try:
                self.progress_cb(title, fraction, status)
            except Exception:  # noqa: BLE001
                pass

    def _check_abort(self) -> None:
        if getattr(self.interaction, "aborted", False):
            raise UserAbort("Прогон остановлен пользователем")

    # ------------------------------------------------------------------
    def run(self, steps: list[str] | None = None) -> RunResult:
        profile = self.settings.get("run.profile", "полный")
        wanted = steps or profile_steps(profile)
        total = len(wanted)
        self.log.section(f"Прогон {self.run_id}: профиль «{profile}» ({total} шагов)")
        self.result.manifest = self._manifest_header(wanted)
        fatal: str = ""
        for idx, step in enumerate(wanted, 1):
            title = STEP_TITLES.get(step, step)
            self._notify(title, (idx - 1) / total, f"шаг {idx}/{total}")
            try:
                self._check_abort()
            except UserAbort as e:
                self.log.warn(str(e))
                self.result.aborted = True
                self.result.steps.append(StepOutcome(step=step, title=title, status=STATUS_SKIP,
                                                     detail="остановлено пользователем"))
                break
            outcome = self._run_step(step, title)
            self.result.steps.append(outcome)
            if outcome.status in (STATUS_FAIL,) and step in ("adb", "device"):
                fatal = outcome.error or outcome.detail
                self.log.error(f"Критичный шаг «{title}» провален — дальнейшие шаги невозможны: "
                               f"{fatal}")
                break
        # обязательные финальные шаги, даже если профиль их не содержал
        self._notify("Завершение", 0.98, "финальные шаги")
        if "privatedns_after" not in wanted and self.dns_before is not None:
            self._safe_final(self.step_privatedns_after)
        if "restore" not in wanted and self.adb is not None and self.dns_before is not None:
            self._safe_final(self.step_restore)
        self._finish()
        self._notify("Готово", 1.0, "прогон завершён")
        return self.result

    def _safe_final(self, fn: Callable[[], StepOutcome]) -> None:
        try:
            self.result.steps.append(fn())
        except (SafeStop, UserAbort):
            raise
        except Exception as e:  # noqa: BLE001
            self.log.exception("финальный шаг", e)

    def _run_step(self, step: str, title: str) -> StepOutcome:
        fn = self._steps.get(step)
        if fn is None:
            return StepOutcome(step=step, title=title, status=STATUS_SKIP,
                               detail="неизвестный шаг (проверьте профиль)")
        self.log.section(f"{title} [{step}]")
        start = time.monotonic()
        outcome = StepOutcome(step=step, title=title,
                              started_utc=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"))
        try:
            result = fn()
            result.title = title
            result.step = step
            result.started_utc = outcome.started_utc
            result.finished_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
            result.duration_s = time.monotonic() - start
            return result
        except StepSkipped as e:
            outcome.status, outcome.detail = STATUS_SKIP, str(e)
            self.log.warn(f"Шаг «{title}» пропущен: {e}")
        except SafeStop as e:
            outcome.status, outcome.error = STATUS_FAIL, str(e)
            self.log.critical(f"Шаг «{title}» остановлен защитой: {e}")
            raise
        except UserAbort:
            outcome.status, outcome.detail = STATUS_SKIP, "остановлено пользователем"
            self.result.aborted = True
            raise
        except (StepFailed, AdbLost, AdbError) as e:
            outcome.status, outcome.error = STATUS_FAIL, str(e)[:1000]
            self.log.error(f"Шаг «{title}» не выполнен: {e}")
        except Exception as e:  # noqa: BLE001
            outcome.status, outcome.error = STATUS_FAIL, f"{type(e).__name__}: {e}"
            self.log.exception(f"Шаг «{title}»", e)
        outcome.finished_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        outcome.duration_s = time.monotonic() - start
        return outcome

    # ==================================================================
    # служебные
    # ==================================================================
    def _manifest_header(self, steps: list[str]) -> dict[str, Any]:
        return {
            "suite": {"name": V.SUITE_NAME, "version": V.SUITE_VERSION, "stage": V.SUITE_STAGE},
            "run_id": self.run_id,
            "started_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "profile": self.settings.get("run.profile", "полный"),
            "planned_steps": steps,
            "release_under_test": {
                "tag": V.RELEASE_TAG, "name": V.RELEASE_NAME, "commit": V.RELEASE_COMMIT,
                "date_utc": V.RELEASE_DATE_UTC, "apk": V.RELEASE_APK,
                "apk_sha256": V.RELEASE_APK_SHA256, "branch": V.RELEASE_BRANCH,
            },
            "components": {
                "ws_proxy": {"upstream": V.WSPROXY_UPSTREAM,
                             "commit": V.WSPROXY_UPSTREAM_COMMIT, "lib": V.WSPROXY_SO,
                             "ports": {"mtproto": V.WSPROXY_MT_PORT_DEFAULT,
                                       "socks5": V.WSPROXY_SOCKS_PORT_DEFAULT}},
                "byedpi": {"upstream": V.BYEDPI_UPSTREAM, "commit": V.BYEDPI_UPSTREAM_COMMIT,
                           "version": V.BYEDPI_VERSION_STRING, "lib": V.BYEDPI_SO,
                           "preferred_port": V.BYEDPI_PORT_PREFERRED},
            },
            "host": {"platform": platform.platform(), "python": platform.python_version()},
            "policy": {
                "private_dns": "не изменяется",
                "vpn": "не включается",
                "root": "не используется",
                "github": "только private, ветка diagnostics",
            },
        }

    def _ensure_adb(self) -> Adb:
        if self.adb is not None:
            return self.adb
        path = find_adb(self.settings.get("adb.path"))
        if not path:
            raise EnvProblem("ADB не найден. Установите Platform-Tools и укажите путь в мастере.")
        self.adb = Adb(str(path), serial=self.settings.get("adb.serial"), log=self.log,
                       guard=self.guard,
                       default_timeout=float(self.settings.get("adb.timeout_s", 90)))
        return self.adb

    def _ensure_ui_stack(self) -> None:
        """Собирает UI-зависимые модули (один раз)."""
        if self.nav is not None:
            return
        adb = self._ensure_adb()
        self.sel = load_selectors(self.log)
        self.ui = Ui(adb, self.log, pause=float(self.settings.get("ui.pause_s", 0.9)))
        self.nav = Navigator(adb, self.ui, self.sel, self.log, interaction=self.interaction)
        self.procs = ProcProbe(adb, self.log)
        self.ws = WsProxy(self.nav, self.ui, adb, self.log, self.sel, procs=self.procs)
        self.bye = ByeDpi(self.nav, self.ui, adb, self.log, self.sel, procs=self.procs,
                          logcat=self.logcat)
        self.pdns = self.pdns or PrivateDns(adb, self.log)
        uid = self.device.app_uid if self.device else (self.settings.get("app.uid", 0) or 0)
        self.net = NetProbe(adb, self.log, self.device.capabilities if self.device else {},
                            package=V.get_package(), uid=int(uid or 0))
        self.perf = PerfProbe(adb, self.log, V.get_package(), metrics=self.metrics, uid=int(uid or 0))
        self.battery = BatteryProbe(adb, self.log, V.get_package(), metrics=self.metrics,
                                    uid=int(uid or 0))
        self.perfetto = Perfetto(adb, self.log, self.run_dir / "traces")
        self.stability = StabilityWatcher(adb=adb, log=self.log, package=V.get_package(),
                                          logcat=self.logcat)
        self.probes = AppProbes(self.nav, self.ui, adb, self.log, self.sel, self.settings)

    def _start_logcat(self) -> None:
        if self.logcat and self.logcat.running:
            return
        adb = self._ensure_adb()
        self.logcat = LogcatSession(adb, self.log, self.run_dir / "logs" / "logcat.txt")
        self.logcat.start()
        if self.bye is not None:
            self.bye.logcat = self.logcat
        if self.stability is not None:
            self.stability.logcat = self.logcat

    def _stop_logcat(self) -> None:
        if self.logcat:
            self.logcat.stop()

    def _save_json(self, rel: str, data: Any) -> str:
        path = self.run_dir / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        with open(path, "w", encoding="utf-8") as fh:
            json.dump(data, fh, ensure_ascii=False, indent=2, default=str)
        return str(path.relative_to(self.run_dir))

    # ==================================================================
    # шаги
    # ==================================================================
    def step_env(self) -> StepOutcome:
        report = run_env_check(self.settings, self.log)
        self._save_json("runs_meta/environment.json", report.as_dict())
        if not report.ok:
            out = StepOutcome(step="env", title=STEP_TITLES["env"], status=STATUS_FAIL,
                              detail="среда не готова")
            out.error = "; ".join(f"{c.title}: {c.detail}" for c in report.blocking)
            out.artifacts.append("runs_meta/environment.json")
            return out
        return StepOutcome(step="env", title=STEP_TITLES["env"], status=STATUS_DONE,
                           detail="среда готова", artifacts=["runs_meta/environment.json"])

    def step_adb(self) -> StepOutcome:
        adb = self._ensure_adb()
        adb.start_server()
        if not adb.connected():
            devs = adb.devices()
            if not devs:
                return StepOutcome(step="adb", title=STEP_TITLES["adb"], status=STATUS_FAIL,
                                   detail="устройство не подключено",
                                   error=("ADB не видит ни одного устройства. Включите "
                                          "«Отладку по Wi-Fi» на телефоне и выполните "
                                          "сопряжение в мастере настройки."))
            adb.detect_serial()
        if not adb.ensure_online(attempts=3, delay=2.0):
            return StepOutcome(step="adb", title=STEP_TITLES["adb"], status=STATUS_FAIL,
                               detail="устройство не отвечает", error="устройство offline")
        info = {"serial": adb.serial, "adb_version": adb.version(), "devices": adb.devices()}
        self._save_json("runs_meta/adb.json", info)
        return StepOutcome(step="adb", title=STEP_TITLES["adb"], status=STATUS_DONE,
                           detail=f"подключено: {adb.serial}", artifacts=["runs_meta/adb.json"])

    def step_device(self) -> StepOutcome:
        adb = self._ensure_adb()
        probe = DeviceProbe(adb, self.log)
        self.device = probe.collect(V.get_package())
        self.settings.set("device.model", self.device.model)
        self.settings.set("device.android", self.device.android_release)
        self.settings.set("app.uid", self.device.app_uid)
        self._save_json("runs_meta/device.json", self.device.as_dict())
        (self.run_dir / "runs_meta" / "device_summary.txt").write_text(
            self.device.summary_ru(), encoding="utf-8")
        self.result.manifest["device"] = self.device.as_dict()
        status = STATUS_DONE
        detail = (f"{self.device.manufacturer} {self.device.model}, Android "
                  f"{self.device.android_release} (API {self.device.sdk})")
        if not self.device.is_expected_device:
            detail += " — ВНИМАНИЕ: это не SM-A556E"
            status = STATUS_PARTIAL
        if not self.device.app_installed:
            return StepOutcome(step="device", title=STEP_TITLES["device"], status=STATUS_FAIL,
                               detail=detail,
                               error=f"{V.get_package()} не установлен на устройстве")
        return StepOutcome(step="device", title=STEP_TITLES["device"], status=status,
                           detail=detail, artifacts=["runs_meta/device.json",
                                                     "runs_meta/device_summary.txt"])

    def step_privatedns_before(self) -> StepOutcome:
        adb = self._ensure_adb()
        self.pdns = self.pdns or PrivateDns(adb, self.log)
        self.dns_before = self.pdns.snapshot()
        self._save_json("network/private_dns_before.json", self.dns_before.as_dict())
        self._save_json("network/private_dns_policy.json", self.pdns.policy_statement())
        mode = self.dns_before.settings.get("private_dns_mode", "")
        spec = self.dns_before.settings.get("private_dns_specifier", "")
        self.result.manifest["private_dns"] = {
            "mode": mode, "specifier": spec, "fingerprint": self.dns_before.fingerprint}
        return StepOutcome(step="privatedns_before", title=STEP_TITLES["privatedns_before"],
                           status=STATUS_DONE,
                           detail=f"режим «{mode}», сервер «{spec or '—'}», "
                                  f"отпечаток {self.dns_before.fingerprint[:12]}…",
                           artifacts=["network/private_dns_before.json"])

    def step_app_info(self) -> StepOutcome:
        adb = self._ensure_adb()
        dev = self.device
        if dev is None:
            return StepOutcome(step="app_info", title=STEP_TITLES["app_info"],
                               status=STATUS_SKIP, detail="нет данных устройства")
        expected = self.settings.get("app.expected_version_code", 0)
        detail = (f"версия {dev.app_version_name} ({dev.app_version_code}), "
                  f"targetSdk {dev.app_target_sdk}, libs: {', '.join(dev.native_libs) or '—'}")
        status = STATUS_DONE
        problems = []
        if expected and int(dev.app_version_code) != int(expected):
            problems.append(f"версия сборки {dev.app_version_code} ≠ ожидаемой {expected}")
        for lib in (V.WSPROXY_SO, V.BYEDPI_SO):
            if dev.native_libs and lib not in dev.native_libs:
                problems.append(f"в APK нет {lib}")
        if problems:
            status = STATUS_PARTIAL
            detail += " | " + "; ".join(problems)
        self._save_json("runs_meta/app_info.json", {
            "version_name": dev.app_version_name, "version_code": dev.app_version_code,
            "target_sdk": dev.app_target_sdk, "debuggable": dev.app_debuggable,
            "native_libs": dev.native_libs, "problems": problems})
        return StepOutcome(step="app_info", title=STEP_TITLES["app_info"], status=status,
                           detail=detail, artifacts=["runs_meta/app_info.json"])

    def step_snapshot(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        self.pdns = self.pdns or PrivateDns(adb, self.log)
        snap_dir = self.run_dir / "configurations"
        snap = Snapshotter(adb, self.log, device_info=self.device, nav=self.nav,
                           wsproxy=self.ws, byedpi=self.bye, pdns=self.pdns).capture()
        path = snap.save(snap_dir)
        self.snapshot = snap
        self._save_json("configurations/state_snapshot_meta.json",
                        {"path": str(path.relative_to(self.run_dir)),
                         "checksums": snap.checksums, "notes": snap.notes})
        ws = snap.wsproxy or {}
        bye = snap.byedpi or {}
        return StepOutcome(
            step="snapshot", title=STEP_TITLES["snapshot"], status=STATUS_DONE,
            detail=(f"WS-прокси: {'вкл' if ws.get('running') else 'выкл'}, "
                    f"маршрут «{ws.get('route_title') or '—'}»; ByeDPI: «{bye.get('mode_title') or '—'}»"),
            artifacts=[str(path.relative_to(self.run_dir)),
                       "configurations/state_snapshot_meta.json"])

    def step_collect_baseline(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._start_logcat()
        state = {}
        if self.net:
            self.net = NetProbe(adb, self.log, self.device.capabilities if self.device else {},
                                package=V.get_package(),
                                uid=int((self.device.app_uid if self.device else 0) or 0))
            state = self.net.network_state()
        self._save_json("network/network_state.json", state)
        if self.battery:
            self._save_json("battery/batterystats_checkin.txt", self.battery.checkin_snapshot())
            self._save_json("battery/initial.json", {
                "status": self.battery.status(), "thermals": self.battery.thermals(),
                "deviceidle": self.battery.deviceidle(), "power": self.battery.power()})
        proc = ProcProbe(adb, self.log)
        self._save_json("logs/proc_sockets_initial.json",
                        proc.snapshot(V.get_package(), self.device.app_uid if self.device else None).as_dict())
        logtail = adb.logcat_dump(2000)
        (self.run_dir / "logs" / "logcat_initial.txt").write_text(logtail, encoding="utf-8")
        want_bugreport = bool(self.settings.get("collection.bugreport", False))
        if want_bugreport:
            self.log.warn("Собираю bugreport (может занять несколько минут; в GitHub по "
                          "умолчанию попадёт только выжимка без личных данных)")
            adb.bugreport(self.run_dir / "bugreports" / "bugreport.zip",
                          timeout=float(self.settings.get("collection.bugreport_timeout_s", 900)))
        return StepOutcome(step="collect_baseline", title=STEP_TITLES["collect_baseline"],
                           status=STATUS_DONE, detail="исходные журналы и метрики сняты",
                           artifacts=["logs/logcat_initial.txt", "network/network_state.json"])

    # ------------------------------------------------------------------
    def step_network_basic(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        dns = self.net.dns_stage(self.settings.get("network.dns_hosts", [])[:6])
        tcp = self.net.tcp_stage([tuple(x) for x in self.settings.get("network.tcp_targets", [])][:4])
        self._save_json("network/basic.json", {
            "dns": [r.as_dict() for r in dns], "tcp": [r.as_dict() for r in tcp]})
        bad = [r for r in dns + tcp if not r.ok]
        return StepOutcome(step="network_basic", title=STEP_TITLES["network_basic"],
                           status=STATUS_DONE if not bad else STATUS_PARTIAL,
                           detail=f"проверок {len(dns)+len(tcp)}, провалов {len(bad)}",
                           artifacts=["network/basic.json"])

    def step_network(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        self._start_logcat()
        hosts = self.settings.get("network.dns_hosts", [])
        targets = [tuple(x) for x in self.settings.get("network.tcp_targets", [])]
        dns = self.net.dns_stage(hosts)
        tcp = self.net.tcp_stage(targets)
        kernel = self.net.kernel_stage(V.WSPROXY_MT_PORT_DEFAULT, V.BYEDPI_PORT_PREFERRED)
        reports = []
        try:
            reports.append(self.probes.ws_connection_check(
                screenshot_dir=self.run_dir / "screenshots", timeout_s=90).as_dict())
        except (StepFailed, AdbError) as e:
            self.log.warn(f"встроенная проверка соединения недоступна: {e}")
        worker = None
        if self.ws and (self.ws.state().worker or "").strip() not in ("", "Нет", "None"):
            try:
                worker = self.probes.worker_check(self.run_dir / "screenshots").as_dict()
            except (StepFailed, AdbError) as e:
                self.log.warn(f"проверка CF Worker не выполнена: {e}")
        app_stages = self.probes.merged_stage_results()
        all_stages = dns + tcp + kernel + app_stages
        summary = summarize_stages(all_stages)
        first_broken = diagnose_failure_stage(all_stages)
        data = {
            "stages": [r.as_dict() for r in all_stages],
            "summary": summary,
            "first_broken_stage": first_broken,
            "app_reports": reports,
            "worker_check": worker,
            "kernel": kernel and [k.as_dict() for k in kernel],
            "diagnosis_ru": self._diagnose_ru(first_broken, summary),
        }
        self._save_json("network/stages.json", data)
        self.artifacts["network"] = data
        ok_count = sum(1 for s in all_stages if s.ok)
        return StepOutcome(
            step="network", title=STEP_TITLES["network"],
            status=STATUS_DONE if first_broken in ("ok", "unknown (MTProto-стадия не проверялась)")
            else STATUS_PARTIAL,
            detail=f"стадий: {len(all_stages)}, успешных {ok_count}; первая сломанная: {first_broken}",
            artifacts=["network/stages.json"])

    @staticmethod
    def _diagnose_ru(first_broken: str, summary: dict[str, Any]) -> str:
        if first_broken == "dns":
            return ("Имена не разрешаются: сбой на стадии DNS. Проверьте Private DNS "
                    "(не меняя его!) и доступность DoT-сервера у оператора.")
        if first_broken == "tcp":
            return ("DNS работает, но TCP-соединение не устанавливается: похоже на блокировку "
                    "по IP/порту или чёрную дыру (drop).")
        if first_broken == "tls":
            return ("TCP проходит, но TLS-рукопожатие срывается: типичный признак DPI с "
                    "инспекцией SNI (сброс/подмена).")
        if first_broken == "ws":
            return ("TLS проходит, но WebSocket-апгрейд не завершается: ограничение на "
                    "HTTP Upgrade/порт или проблема маршрута Cloudflare/Worker.")
        if first_broken == "mtproto":
            return ("Соединение до прокси есть, но MTProto-обмен не работает: проверьте "
                    "секрет/тип прокси и выбранный маршрут.")
        return "Все проверенные стадии прошли; смотрите детали по маршрутам и стратегиям."

    def step_routes(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        self._start_logcat()
        results: list[dict[str, Any]] = []
        routes = self.settings.get("network.routes", list(V.ROUTES.keys()))
        for route in routes:
            self._check_abort()
            entry: dict[str, Any] = {"route": route, "title": V.ROUTES.get(route, route)}
            try:
                if not self.ws.set_route(route):
                    entry["error"] = "маршрут не установился"
                    results.append(entry)
                    continue
                self.ws.set_enabled(True)
                time.sleep(3)
                before = self.net.netstats()
                state = self.ws.verify_running(self.device.app_uid if self.device else None)
                entry["state"] = state
                try:
                    report = self.probes.ws_connection_check(
                        screenshot_dir=self.run_dir / "screenshots", timeout_s=75)
                    entry["check_texts"] = report.texts[:40]
                    from .probes_app import extract_stages
                    stages = extract_stages(report)
                    entry["stages"] = [s.as_dict() for s in stages]
                    entry["ok_stages"] = sum(1 for s in stages if s.ok)
                    entry["total_stages"] = len(stages)
                except (StepFailed, AdbError) as e:
                    entry["check_error"] = str(e)[:300]
                after = self.net.netstats()
                entry["traffic"] = self.net.traffic_delta(before, after) if before else {}
                backend = self.ws.read_backend_evidence(self.logcat)
                entry["backend"] = backend
                self.ws.set_enabled(False)
                time.sleep(2)
                entry["verdict"] = self._route_verdict(entry)
            except (StepFailed, AdbError, SafeStop) as e:
                entry["error"] = str(e)[:400]
                entry["verdict"] = "не проверен"
            results.append(entry)
            self.log.info(f"Маршрут {route}: {entry.get('verdict')}")
        # возвращаем исходный маршрут
        original = (self.snapshot.wsproxy.get("route_key") if self.snapshot else "") or ""
        if original:
            try:
                self.ws.set_route(original)
            except (StepFailed, AdbError):
                pass
        data = {"routes": results, "note": ("Вердикт по маршруту ставится по комбинации: "
                                            "интерфейс + сокеты ядра + стадии встроенной "
                                            "проверки + фактический трафик по uid.")}
        self._save_json("proxy/routes.json", data)
        self.artifacts["routes"] = data
        good = [r for r in results if r.get("verdict") == "работает"]
        return StepOutcome(step="routes", title=STEP_TITLES["routes"],
                           status=STATUS_DONE if good else STATUS_PARTIAL,
                           detail=f"маршрутов проверено {len(results)}, рабочих {len(good)}",
                           artifacts=["proxy/routes.json"])

    @staticmethod
    def _route_verdict(entry: dict[str, Any]) -> str:
        state = entry.get("state", {}) or {}
        if not state.get("ui_running"):
            return "не работает (не запустился)"
        traffic = entry.get("traffic", {}) or {}
        total_traffic = (traffic.get("rx_bytes") or 0) + (traffic.get("tx_bytes") or 0)
        ok_stages = entry.get("ok_stages", 0)
        total_stages = entry.get("total_stages", 0)
        if ok_stages and total_stages and ok_stages == total_stages and total_traffic > 0:
            return "работает"
        if ok_stages and ok_stages == total_stages:
            return "работает (трафик не зафиксирован — проверьте активность Telegram)"
        if total_traffic > 0:
            return "частично (трафик есть, проверки неполные)"
        return "не работает (нет подтверждения трафика)"

    # ------------------------------------------------------------------
    def step_byedpi(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        self._start_logcat()
        st = self.bye.state()
        data: dict[str, Any] = {
            "engine": self.bye.engine_info,
            "state": st.as_dict(),
            "presets": [{"id": p.id, "name_ru": p.name_ru, "name_en": p.name_en, "args": p.args}
                        for p in self.bye.presets],
            "port_preferred_from_source": V.BYEDPI_PORT_PREFERRED,
        }
        try:
            self.bye.start()
            time.sleep(3)
            data["evidence_after_start"] = self.bye.evidence(
                self.device.app_uid if self.device else None)
            if self.logcat:
                data["args_from_log"] = self.logcat.byedpi_args()[-3:]
        except (StepFailed, AdbError) as e:
            data["start_error"] = str(e)[:400]
        try:
            report = self.probes.byedpi_test_strategy(
                screenshot_dir=self.run_dir / "screenshots", timeout_s=120)
            data["builtin_test"] = report.as_dict()
        except (StepFailed, AdbError) as e:
            data["builtin_test_error"] = str(e)[:300]
        self._save_json("byedpi/state.json", data)
        self.artifacts["byedpi"] = data
        running = (data.get("evidence_after_start") or {}).get("kernel_listening")
        return StepOutcome(step="byedpi", title=STEP_TITLES["byedpi"],
                           status=STATUS_DONE if running else STATUS_PARTIAL,
                           detail=(f"движок {V.BYEDPI_VERSION_STRING}; "
                                   f"порт {(data.get('evidence_after_start') or {}).get('port')}; "
                                   f"слушатель {running}"),
                           artifacts=["byedpi/state.json"])

    def step_byedpi_autotune(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        self._start_logcat()
        from .autotune import Autotuner, save_autotune

        tuner = Autotuner(self.bye, self.probes, self.log, self.settings, perf=self.perf,
                          netprobe=self.net, metrics=self.metrics, wsproxy=self.ws,
                          uid=self.device.app_uid if self.device else None)
        result = tuner.run(app_report_dir=self.run_dir / "screenshots",
                           progress=lambda msg, frac: self._notify(f"Подбор ByeDPI: {msg}", frac))
        path = save_autotune(result, self.run_dir / "byedpi" / "autotune.json")
        self.artifacts["autotune"] = result.as_dict()
        best = (result.profiles.get("balanced") or {}).get("chosen")
        return StepOutcome(step="byedpi_autotune", title=STEP_TITLES["byedpi_autotune"],
                           status=STATUS_DONE if result.candidates else STATUS_PARTIAL,
                           detail=(f"кандидатов проверено {len(result.candidates)}; "
                                   f"сбалансированный: {best.get('label') if best else '—'}"),
                           artifacts=[str(path.relative_to(self.run_dir))])

    def step_interaction_matrix(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        self._start_logcat()
        matrix = InteractionMatrix(adb, self.log, self.nav, self.ws, self.bye, self.procs,
                                   self.net, logcat=self.logcat, interaction=self.interaction,
                                   metrics=self.metrics,
                                   uid=self.device.app_uid if self.device else None,
                                   observe_s=float(self.settings.get("network.observe_s", 12)))
        results = matrix.run_all()
        data = matrix.summary()
        self._save_json("proxy/interaction_matrix.json", data)
        self.artifacts["matrix"] = data
        done = [r for r in results if r.verdict != "требует согласия"]
        chain = data.get("chain_confirmed", [])
        return StepOutcome(
            step="interaction_matrix", title=STEP_TITLES["interaction_matrix"],
            status=STATUS_DONE if done else STATUS_USER,
            detail=(f"сценариев выполнено {len(done)} из {len(results)}; "
                    f"цепочка подтверждена в: {', '.join(chain) or '—'}"),
            artifacts=["proxy/interaction_matrix.json"])

    # ------------------------------------------------------------------
    def step_functional(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        self._start_logcat()
        tests = FunctionalTests(adb, self.log, self.nav, self.ws, self.bye, self.ui, self.sel,
                                stability=self.stability,
                                shots_dir=self.run_dir / "screenshots", package=V.get_package())
        report = tests.run_all(include_proxy=True)
        self._save_json("functional/report.json", report.as_dict())
        self.artifacts["functional"] = report.as_dict()
        return StepOutcome(step="functional", title=STEP_TITLES["functional"],
                           status=STATUS_DONE if report.ok_ratio >= 0.8 else STATUS_PARTIAL,
                           detail=f"пройдено {sum(1 for s in report.steps if s.ok)}/"
                                  f"{len(report.steps)}",
                           artifacts=["functional/report.json"])

    def step_ui(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        shots = self.run_dir / "screenshots"
        data: dict[str, Any] = {}
        try:
            self.nav.ensure_main()
            adb.screenshot(shots / "ui_main.png")
            self.nav.open_ws_proxy()
            adb.screenshot(shots / "ui_ws_proxy.png")
            ws_tree = self.ui.dump()
            data["ws_texts"] = ws_tree.texts()[:60]
            self.nav.open_byedpi()
            adb.screenshot(shots / "ui_byedpi.png")
            data["byedpi_texts"] = self.ui.dump().texts()[:60]
        except (StepFailed, AdbError) as e:
            data["error"] = str(e)[:400]
        if self.perf:
            data["gfx"] = self.perf.gfxinfo()
        self._save_json("ui/screens.json", data)
        mismatch = []
        # сверка «что написано» с «что слушает ядро»
        try:
            st = self.ws.state()
            listening = self.ws.port_listening(st.port or V.WSPROXY_MT_PORT_DEFAULT)
            if st.running != listening:
                mismatch.append(f"интерфейс говорит running={st.running}, "
                                f"а слушатель={listening}")
        except (StepFailed, AdbError):
            pass
        data["mismatch"] = mismatch
        self._save_json("ui/screens.json", data)
        return StepOutcome(step="ui", title=STEP_TITLES["ui"],
                           status=STATUS_DONE if not mismatch else STATUS_PARTIAL,
                           detail=("расхождений интерфейса и ядра нет" if not mismatch
                                   else "; ".join(mismatch)),
                           artifacts=["ui/screens.json"])

    def step_performance(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        self._start_logcat()
        duration = float(self.settings.get("performance.series_s", 45))
        data: dict[str, Any] = {"series": {}}
        configs = [
            ("both_off", lambda: (self.bye.set_mode("off"), self.ws.set_enabled(False))),
            ("ws_only", lambda: (self.bye.set_mode("off"), self.ws.set_enabled(True))),
            ("byedpi_only", lambda: (self.ws.set_enabled(False), self.bye.start())),
            ("both_on", lambda: (self.bye.start(), self.ws.set_enabled(True))),
        ]
        for label, setup in configs:
            self._check_abort()
            try:
                setup()
            except (StepFailed, AdbError) as e:
                data["series"][label] = {"error": str(e)[:300]}
                continue
            time.sleep(2)
            data["series"][label] = self.perf.series(label, duration_s=duration,
                                                     interval_s=5.0)
        data["threads"] = self.perf.threads(self.perf._pid() or 0) if self.perf._pid() else []
        data["meminfo_device"] = self.perf.meminfo_device()
        try:
            self.bye.set_mode("off")
            self.ws.set_enabled(False)
        except (StepFailed, AdbError):
            pass
        self._save_json("performance/series.json", data)
        self.artifacts["performance"] = data
        series_ok = [k for k, v in data["series"].items() if "summary" in v]
        return StepOutcome(step="performance", title=STEP_TITLES["performance"],
                           status=STATUS_DONE if series_ok else STATUS_PARTIAL,
                           detail=f"серии сняты: {', '.join(series_ok) or '—'}",
                           artifacts=["performance/series.json"])

    def step_battery(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        duration = float(self.settings.get("battery.series_s", 240))
        data: dict[str, Any] = {"initial": {"status": self.battery.status(),
                                            "thermals": self.battery.thermals(),
                                            "deviceidle": self.battery.deviceidle()},
                                "series": {}}
        for label, setup in (
            ("idle_both_off", lambda: (self.bye.set_mode("off"), self.ws.set_enabled(False))),
            ("both_on", lambda: (self.bye.start(), self.ws.set_enabled(True))),
        ):
            self._check_abort()
            try:
                setup()
            except (StepFailed, AdbError) as e:
                data["series"][label] = {"error": str(e)[:300]}
                continue
            data["series"][label] = self.battery.series(label, duration_s=duration,
                                                        interval_s=max(30.0, duration / 8))
            data["series"][label]["app_batterystats"] = self.battery.app_batterystats()
        try:
            self.bye.set_mode("off")
            self.ws.set_enabled(False)
        except (StepFailed, AdbError):
            pass
        self._save_json("battery/series.json", data)
        checkin = self.battery.checkin_snapshot()
        (self.run_dir / "battery" / "batterystats_checkin_after.txt").write_text(checkin,
                                                                                encoding="utf-8")
        self.artifacts["battery"] = data
        return StepOutcome(step="battery", title=STEP_TITLES["battery"],
                           status=STATUS_DONE if data["series"] else STATUS_PARTIAL,
                           detail=f"серии: {', '.join(data['series'].keys()) or '—'}",
                           artifacts=["battery/series.json"])

    def step_perfetto(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        caps = self.device.capabilities if self.device else {}
        if not self.perfetto.available(caps):
            return StepOutcome(step="perfetto", title=STEP_TITLES["perfetto"],
                               status=STATUS_SKIP, detail="perfetto недоступен на устройстве")
        traces = []
        durations = self.settings.get("perfetto.durations_s", [12, 12])
        # 1) трасса запуска приложения
        try:
            self.adb.am_force_stop(V.get_package())
            time.sleep(1)
            traces.append(self.perfetto.capture("startup", duration_s=durations[0]).as_dict())
            self.nav.launch_app()
        except (StepFailed, AdbError) as e:
            self.log.warn(f"трасса запуска не снята: {e}")
        # 2) трасса при включённых механизмах
        try:
            self.ws.set_enabled(True)
            self.bye.start()
            time.sleep(2)
            traces.append(self.perfetto.capture("both_on", duration_s=durations[-1]).as_dict())
        except (StepFailed, AdbError) as e:
            self.log.warn(f"трасса «оба включены» не снята: {e}")
        finally:
            try:
                self.bye.set_mode("off")
                self.ws.set_enabled(False)
            except (StepFailed, AdbError):
                pass
        self._save_json("traces/perfetto_index.json", {"traces": traces})
        ok = [t for t in traces if t.get("ok")]
        return StepOutcome(step="perfetto", title=STEP_TITLES["perfetto"],
                           status=STATUS_DONE if ok else STATUS_PARTIAL,
                           detail=f"трасс записано {len(ok)} из {len(traces)}",
                           artifacts=["traces/perfetto_index.json"])

    def step_stability(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        self._start_logcat()
        incidents = self.stability.exit_info_incidents()
        if self.logcat:
            for crash in self.logcat.crashes(since_mark=False):
                from .stability import classify

                kind, severity, cause = classify(crash["context"])
                if kind == "unknown":
                    continue
                from .stability import Incident, crashes_time_to_utc

                incidents.append(Incident(kind=kind, at_utc=crashes_time_to_utc(crash.get("at", "")),
                                          summary=crash["line"][:300], scenario="logcat",
                                          severity=severity, suspected_cause=cause,
                                          evidence={"logcat": crash["context"][:4000]}))
        dialog_text = self.stability.crash_dialog_text()
        if dialog_text:
            from .stability import Incident

            incidents.append(Incident(kind="crash", at_utc=self.stability.incidents and "" or
                                      datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
                                      summary="на экране диалог отчёта о падении",
                                      scenario="ui", severity="high",
                                      evidence={"dialog": dialog_text[:6000]}))
        data = {"incidents": [i.as_dict() for i in incidents],
                "summary": {"total": len(incidents)},
                "exit_info": self.stability.exit_info()[:20]}
        self._save_json("stability/incidents.json", data)
        self.artifacts["stability"] = data
        critical = [i for i in incidents if i.severity in ("critical", "high")]
        return StepOutcome(step="stability", title=STEP_TITLES["stability"],
                           status=STATUS_DONE if not critical else STATUS_PARTIAL,
                           detail=f"инцидентов: {len(incidents)} (значимых {len(critical)})",
                           artifacts=["stability/incidents.json"])

    def step_stress(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        self._start_logcat()
        cfg = self.settings.get("stress", {}) or {}
        tests = StressTests(adb, self.log, self.ws, self.bye, self.procs, perf=self.perf,
                            battery=self.battery, metrics=self.metrics, package=V.get_package())
        report = tests.run(proxy_cycles=int(cfg.get("proxy_cycles", 3)),
                           byedpi_cycles=int(cfg.get("byedpi_cycles", 3)),
                           route_cycles=int(cfg.get("route_rounds", 1)),
                           long_session_minutes=float(cfg.get("session_minutes", 0)),
                           session_interval_s=float(cfg.get("session_interval_s", 30)),
                           progress=lambda msg, frac: self._notify(f"Стресс: {msg}", frac))
        self._save_json("stress/report.json", report.as_dict())
        self.artifacts["stress"] = report.as_dict()
        failed = sum(1 for c in report.cycles if not c.ok)
        return StepOutcome(step="stress", title=STEP_TITLES["stress"],
                           status=STATUS_DONE if failed == 0 else STATUS_PARTIAL,
                           detail=f"циклов {len(report.cycles)}, сбоев {failed}",
                           artifacts=["stress/report.json"])

    # ------------------------------------------------------------------
    def step_privatedns_after(self) -> StepOutcome:
        if self.dns_before is None:
            return StepOutcome(step="privatedns_after", title=STEP_TITLES["privatedns_after"],
                               status=STATUS_SKIP, detail="не было исходного снимка Private DNS")
        adb = self._ensure_adb()
        self.pdns = self.pdns or PrivateDns(adb, self.log)
        try:
            report = self.pdns.verify_unchanged(self.dns_before)
        except SafeStop as e:
            self._save_json("network/private_dns_after.json",
                            {"error": str(e), "before": self.dns_before.as_dict()})
            return StepOutcome(step="privatedns_after", title=STEP_TITLES["privatedns_after"],
                               status=STATUS_FAIL, error=str(e),
                               detail="PRIVATE DNS ИЗМЕНИЛСЯ — требуется ваше решение",
                               artifacts=["network/private_dns_after.json"])
        self._save_json("network/private_dns_after.json", report)
        return StepOutcome(step="privatedns_after", title=STEP_TITLES["privatedns_after"],
                           status=STATUS_DONE, detail="Private DNS не изменился ✓",
                           artifacts=["network/private_dns_after.json"])

    def step_restore(self) -> StepOutcome:
        adb = self._ensure_adb()
        self._ensure_ui_stack()
        restorer = Restorer(adb, self.log, self.nav, self.ws, self.bye,
                            self.pdns or PrivateDns(adb, self.log), procs=self.procs)
        report = restorer.run(self.snapshot, dry_run=False, interaction=self.interaction,
                              uid=self.device.app_uid if self.device else None)
        jpath, mpath = write_restore_files(report, self.run_dir / "restore")
        self.restore_report = report
        self.artifacts["restore"] = report.as_dict()
        return StepOutcome(step="restore", title=STEP_TITLES["restore"],
                           status=STATUS_DONE if report.success else STATUS_PARTIAL,
                           detail=("состояние восстановлено" if report.success
                                   else "есть замечания — см. restore/restore_report.md"),
                           artifacts=[str(jpath.relative_to(self.run_dir)),
                                      str(mpath.relative_to(self.run_dir))])

    def step_analysis(self) -> StepOutcome:
        from .compare import compare_with_history

        comparison = compare_with_history(self.run_dir, self.settings.runs_dir, self.log)
        self._save_json("analysis/comparison.json", comparison)
        (self.run_dir / "analysis").mkdir(parents=True, exist_ok=True)
        self.artifacts["comparison"] = comparison
        runs = comparison.get("runs", [])
        return StepOutcome(step="analysis", title=STEP_TITLES["analysis"],
                           status=STATUS_DONE,
                           detail=f"сравнение с {max(0, len(runs) - 1)} прошлыми прогонами",
                           artifacts=["analysis/comparison.json"])

    def step_report(self) -> StepOutcome:
        from .report import build_report

        paths = build_report(self.run_dir, self.result.manifest, self.result.steps,
                            artifacts=self.artifacts, settings=self.settings)
        self.result.summary = paths.get("summary", {})
        return StepOutcome(step="report", title=STEP_TITLES["report"], status=STATUS_DONE,
                           detail="отчёт собран", artifacts=paths.get("files", []))

    def step_github(self) -> StepOutcome:
        if not self.settings.get("github.enabled", False):
            return StepOutcome(step="github", title=STEP_TITLES["github"], status=STATUS_SKIP,
                               detail="публикация выключена в настройках")
        sync = GithubSync(self.log, self.settings)
        pre = sync.check_environment()
        if pre.get("problem"):
            return StepOutcome(step="github", title=STEP_TITLES["github"], status=STATUS_FAIL,
                               detail="нет доступа к GitHub", error=pre["problem"])
        if pre.get("private") is not True:
            return StepOutcome(step="github", title=STEP_TITLES["github"], status=STATUS_FAIL,
                               detail="репозиторий не подтверждён как приватный",
                               error=("Публикация заблокирована: репозиторий должен быть Private. "
                                      "Смените видимость в настройках GitHub."))
        # сохраняем отчёт ДО публикации
        self._save_json("runs_meta/github_env.json", pre)
        report = sync.publish_run(self.run_dir)
        self._save_json("runs_meta/github_sync.json", report.as_dict())
        if report.published:
            return StepOutcome(step="github", title=STEP_TITLES["github"], status=STATUS_DONE,
                               detail=(f"опубликовано в {report.repository}@{report.branch}, "
                                       f"commit {report.commit_sha[:10]}, проверено файлов "
                                       f"{report.verified_files}"),
                               artifacts=["runs_meta/github_sync.json"])
        return StepOutcome(step="github", title=STEP_TITLES["github"], status=STATUS_PARTIAL,
                           detail="публикация не завершена",
                           error="; ".join(report.notes[:3]),
                           artifacts=["runs_meta/github_sync.json"])

    # ==================================================================
    def _finish(self) -> None:
        self._stop_logcat()
        (self.run_dir / "metrics").mkdir(parents=True, exist_ok=True)
        self.metrics.write_summary()
        self.metrics.close()
        self.result.manifest.update({
            "finished_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "steps": [s.as_dict() for s in self.result.steps],
            "artifacts": {k: (v if isinstance(v, (str, int, float, bool)) else "см. файлы")
                          for k, v in self.artifacts.items()},
            "aborted": self.result.aborted,
        })
        with open(self.run_dir / "manifest.json", "w", encoding="utf-8") as fh:
            json.dump(self.result.manifest, fh, ensure_ascii=False, indent=2, default=str)
        # краткая сводка: отчёт (шаг report) уже мог записать summary.json со своими
        # выводами — не затираем их, а дополняем счётчиками шагов.
        summary: dict[str, Any] = {}
        summary_path = self.run_dir / "summary.json"
        try:
            if summary_path.exists():
                summary = json.loads(summary_path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError):
            summary = {}
        summary.update({
            "run_id": self.run_id,
            "profile": self.result.profile,
            "steps_total": len(self.result.steps),
            "steps_done": sum(1 for s in self.result.steps if s.status == STATUS_DONE),
            "steps_partial": sum(1 for s in self.result.steps if s.status == STATUS_PARTIAL),
            "steps_failed": sum(1 for s in self.result.steps if s.status == STATUS_FAIL),
            "steps_skipped": sum(1 for s in self.result.steps if s.status in (STATUS_SKIP, STATUS_USER)),
            "statuses": {s.step: s.status for s in self.result.steps},
            "private_dns_unchanged": (self.restore_report.private_dns_ok
                                      if self.restore_report else None),
            "restore_success": (self.restore_report.success if self.restore_report else None),
            "finished_utc": self.result.manifest.get("finished_utc"),
        })
        self.result.summary = summary
        with open(summary_path, "w", encoding="utf-8") as fh:
            json.dump(summary, fh, ensure_ascii=False, indent=2)
        # «последний прогон» для GUI
        link = self.settings.workdir / "current"
        try:
            if link.exists() or link.is_symlink():
                if link.is_dir() and not link.is_symlink():
                    shutil.rmtree(link, ignore_errors=True)
                else:
                    link.unlink()
            if hasattr(Path, "symlink_to"):
                try:
                    link.symlink_to(self.run_dir, target_is_directory=True)
                except (OSError, NotImplementedError):
                    (self.settings.workdir / "CURRENT_RUN.txt").write_text(
                        str(self.run_dir), encoding="utf-8")
        except OSError:
            (self.settings.workdir / "CURRENT_RUN.txt").write_text(str(self.run_dir),
                                                                   encoding="utf-8")
        self.log.close()
