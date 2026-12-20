"""Совместная работа TG-WS Proxy и ByeDPI — матрица из 14 сценариев (ТЗ, раздел 8).

Что именно проверяется (и почему именно так):

  Архитектура из исходников Release v34.7:
    Telegram  →  127.0.0.1:1443 (MTProto-фронтенд WS-прокси, внутри процесса iOSGram)
              →  Go-ядро libtgwsproxy.so: маршрут cf_worker_ws / cf_proxy_ws / direct_ws / awg_warp
              →  если включено «Worker через встроенный ByeDPI», исходящее TCP к Cloudflare
                 идёт в SOCKS5 ByeDPI 127.0.0.1:<порт> (libiosgramdpi.so, ciadpi, тот же процесс)
              →  интернет.

  Значит «одновременная работа» — это НЕ два независимых прокси, а ЛИБО
    (а) последовательная цепочка «WS-прокси → ByeDPI» (когда маршрут идёт через Worker),
    (б) два независимых пути для разных потребителей (ByeDPI используется музыкой/внешними
        HTTPS-коннекторами, WS-прокси — Telegram), и они лишь делят CPU/сеть,
    (в) конфликт/невозможность (например, ByeDPI перезапускается и порт меняется —
        тогда @worker_socks5 устаревает; приложение это лечит через notifyByeDpiPortChanged).

  Сценарии ниже фиксируют, какой из вариантов реализуется на практике, и НЕ делают вывод
  «работает» только потому, что оба переключателя включены.

Каждый сценарий возвращает:
  * состояния (UI) обоих механизмов;
  * состояние ядра: слушатели портов и соединения (по uid приложения);
  * доказательство цепочки (connections_to_byedpi + внешние соединения + лог ядра);
  * дельту трафика по uid (netstats) за окно наблюдения;
  * вердикт с расшифровкой, а не «ок/не ок».
"""

from __future__ import annotations

import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any

from .errors import AdbError, StepFailed

PAUSE = 3.0  # секунды между действиями (ТЗ: короткие паузы 2–4 с)


@dataclass
class Scenario:
    id: str
    title: str
    description: str
    kind: str = "basic"           # basic | ordering | interfere | resilience | lifecycle
    needs_consent: str | None = None
    steps: list[str] = field(default_factory=list)


SCENARIOS: list[Scenario] = [
    Scenario("A_baseline", "Все механизмы выключены",
             "Опорный срез: WS-прокси и ByeDPI выключены. Нужен как база для сравнения.",
             steps=["выключить оба", "снять состояние", "измерить сеть"]),
    Scenario("B_ws_only", "Только TG-WS Proxy",
             "Включён только WS-прокси (маршрут по умолчанию «Авто»).", kind="basic",
             steps=["выключить оба", "включить WS-прокси", "проверить слушатель", "измерить сеть"]),
    Scenario("C_byedpi_only", "Только ByeDPI",
             "Включён только ByeDPI (режим «Авто»), WS-прокси выключен.", kind="basic",
             steps=["выключить оба", "включить ByeDPI", "проверить порт", "измерить сеть"]),
    Scenario("D_ws_then_byedpi", "Сначала WS-прокси, затем ByeDPI",
             "Проверяет гипотезу «порядок включения влияет»: WS-прокси запускается первым.",
             kind="ordering",
             steps=["выключить оба", "включить WS-прокси", "пауза", "включить ByeDPI",
                    "проверить цепочку", "измерить сеть"]),
    Scenario("E_byedpi_then_ws", "Сначала ByeDPI, затем WS-прокси",
             "Обратный порядок включения — второе плечо гипотезы о порядке.",
             kind="ordering",
             steps=["выключить оба", "включить ByeDPI", "пауза", "включить WS-прокси",
                    "проверить цепочку", "измерить сеть"]),
    Scenario("F_simultaneous", "Оба механизма включаются почти одновременно",
             "Минимальная пауза между включениями: проверяем гонку за порты и инициализацию.",
             kind="ordering",
             steps=["выключить оба", "включить ByeDPI", "сразу включить WS-прокси",
                    "проверить цепочку"]),
    Scenario("G_stop_byedpi_under_ws", "Остановить ByeDPI при работающем WS-прокси",
             "Что происходит с маршрутом WS-прокси, если исчез SOCKS5 ByeDPI.",
             kind="interfere",
             steps=["включить WS-прокси", "включить ByeDPI", "выключить ByeDPI",
                    "проверить состояние WS-прокси"]),
    Scenario("H_restart_byedpi_under_ws", "Перезапустить ByeDPI при работающем WS-прокси",
             "Проверяем, обновляется ли порт SOCKS5 в Go-ядре (notifyByeDpiPortChanged).",
             kind="interfere",
             steps=["включить WS-прокси", "включить ByeDPI", "перезапустить ByeDPI",
                    "проверить, что цепочка восстановилась"]),
    Scenario("I_stop_ws_under_byedpi", "Остановить WS-прокси при работающем ByeDPI",
             "Изолируем влияние: WS-прокси гаснет, ByeDPI должен остаться работоспособным.",
             kind="interfere",
             steps=["включить ByeDPI", "включить WS-прокси", "выключить WS-прокси",
                    "проверить порт ByeDPI"]),
    Scenario("J_restart_both", "Остановить и запустить оба повторно",
             "Повторный запуск: освободились ли порты, нет ли зависших сокетов.",
             kind="resilience",
             steps=["включить оба", "выключить оба", "включить оба снова", "проверить порты"]),
    Scenario("K_wifi_cycle", "Отключение и подключение Wi-Fi",
             "Сценарий 11 из ТЗ. ВНИМАНИЕ: ADB по Wi-Fi отключится вместе с сетью — "
             "комплекс предупредит и попробует переподключиться.",
             kind="resilience", needs_consent="wifi_cycle",
             steps=["включить оба", "выключить Wi-Fi", "включить Wi-Fi", "дождаться сети",
                    "проверить восстановление"]),
    Scenario("L_background_foreground", "Приложение в фон и обратно",
             "Проверяем, не убивает ли система процессы и не рвётся ли цепочка.",
             kind="lifecycle",
             steps=["включить оба", "уйти на главный экран", "вернуть приложение",
                    "проверить состояние"]),
    Scenario("M_process_kill", "Принудительное завершение процесса приложения",
             "am force-stop: проверяем, что после запуска механизмы не «зомби».",
             kind="lifecycle",
             steps=["включить оба", "force-stop", "запустить приложение", "проверить состояние"]),
    Scenario("N_app_restart_keep", "Перезапуск приложения с сохранением настроек",
             "Настройки механизмов должны сохраниться и примениться после перезапуска.",
             kind="lifecycle",
             steps=["включить оба", "force-stop", "запуск", "проверить, что настройки на месте"]),
]


@dataclass
class ScenarioResult:
    id: str
    title: str
    started_utc: str = ""
    finished_utc: str = ""
    duration_s: float = 0.0
    states: list[dict[str, Any]] = field(default_factory=list)
    evidence: dict[str, Any] = field(default_factory=dict)
    verdict: str = "не выполнялся"
    verdict_reason: str = ""
    traffic: dict[str, Any] = field(default_factory=dict)
    errors: list[str] = field(default_factory=list)
    needs_user: bool = False

    def as_dict(self) -> dict[str, Any]:
        return {
            "id": self.id, "title": self.title, "started_utc": self.started_utc,
            "finished_utc": self.finished_utc, "duration_s": round(self.duration_s, 1),
            "verdict": self.verdict, "verdict_reason": self.verdict_reason,
            "states": self.states, "evidence": self.evidence, "traffic": self.traffic,
            "errors": self.errors, "needs_user": self.needs_user,
        }


class InteractionMatrix:
    """Выполняет матрицу сценариев и собирает доказательства."""

    def __init__(self, adb, log, nav, wsproxy, byedpi, procs, netprobe, logcat=None,
                 interaction=None, metrics=None, uid: int | None = None,
                 observe_s: float = 12.0) -> None:
        self.adb = adb
        self.log = log
        self.nav = nav
        self.ws = wsproxy
        self.bye = byedpi
        self.procs = procs
        self.net = netprobe
        self.logcat = logcat
        self.interaction = interaction
        self.metrics = metrics
        self.uid = uid
        self.observe_s = observe_s
        self.results: list[ScenarioResult] = []

    # ------------------------------------------------------------------
    def run_all(self, only: list[str] | None = None) -> list[ScenarioResult]:
        out: list[ScenarioResult] = []
        for scenario in SCENARIOS:
            if only and scenario.id not in only:
                continue
            if scenario.needs_consent and not self._has_consent(scenario.needs_consent):
                res = ScenarioResult(id=scenario.id, title=scenario.title,
                                     verdict="требует согласия",
                                     verdict_reason=(
                                         "Сценарий не выполнялся: для него нужно отдельное "
                                         "согласие (отключение Wi-Fi обрывает ADB). Запустите "
                                         "его через GUI и подтвердите предупреждение."),
                                     needs_user=True)
                out.append(res)
                self.results.append(res)
                self.log.warn(f"Сценарий «{scenario.title}» пропущен: нет согласия пользователя")
                continue
            out.append(self.run(scenario))
        return out

    def _has_consent(self, consent: str) -> bool:
        guard = getattr(self.adb, "guard", None)
        if guard is not None and consent in getattr(guard, "consents", set()):
            return True
        return False

    # ------------------------------------------------------------------
    def run(self, scenario: Scenario) -> ScenarioResult:
        res = ScenarioResult(id=scenario.id, title=scenario.title,
                             started_utc=now(), )
        start = time.monotonic()
        self.log.section(f"Сценарий {scenario.id}: {scenario.title}")
        try:
            self._execute(scenario, res)
        except (StepFailed, AdbError) as e:
            res.errors.append(str(e)[:400])
            res.verdict = "не выполнен"
            res.verdict_reason = f"Ошибка выполнения: {e}"
            self.log.error(f"Сценарий {scenario.id} прерван: {e}")
        res.finished_utc = now()
        res.duration_s = time.monotonic() - start
        self.results.append(res)
        self.log.info(f"Вердикт {scenario.id}: {res.verdict} — {res.verdict_reason}")
        return res

    # ------------------------------------------------------------------
    def _execute(self, scenario: Scenario, res: ScenarioResult) -> None:
        sid = scenario.id
        # --- A: всё выключено -----------------------------------------
        if sid == "A_baseline":
            self._both_off(res)
            self._snapshot_states(res, "baseline")
            res.traffic = self._traffic_window("baseline")
            res.verdict = "выполнен"
            res.verdict_reason = "Опорный срез снят: оба механизма выключены."
            return

        if sid == "B_ws_only":
            self._both_off(res)
            self._ws_on(res)
            self._snapshot_states(res, "ws_only")
            res.traffic = self._traffic_window("ws_only")
            res.verdict, res.verdict_reason = self._judge_single(res, ws_expected=True,
                                                                 bye_expected=False)
            return

        if sid == "C_byedpi_only":
            self._both_off(res)
            self._byedpi_on(res)
            self._snapshot_states(res, "byedpi_only")
            res.traffic = self._traffic_window("byedpi_only")
            res.verdict, res.verdict_reason = self._judge_single(res, ws_expected=False,
                                                                 bye_expected=True)
            return

        if sid in ("D_ws_then_byedpi", "E_byedpi_then_ws", "F_simultaneous"):
            self._both_off(res)
            if sid == "D_ws_then_byedpi":
                self._ws_on(res)
                time.sleep(PAUSE)
                self._byedpi_on(res)
            elif sid == "E_byedpi_then_ws":
                self._byedpi_on(res)
                time.sleep(PAUSE)
                self._ws_on(res)
            else:
                self._byedpi_on(res, settle=0.3)
                self._ws_on(res, settle=0.3)
            res.evidence["order"] = "ws→bye" if sid == "D_ws_then_byedpi" else (
                "bye→ws" if sid == "E_byedpi_then_ws" else "одновременно")
            self._snapshot_states(res, "both_on")
            res.traffic = self._traffic_window("both_on")
            res.verdict, res.verdict_reason = self._judge_chain(res)
            return

        if sid == "G_stop_byedpi_under_ws":
            self._both_off(res)
            self._ws_on(res)
            self._byedpi_on(res)
            self._snapshot_states(res, "both_on")
            self.log.step("Выключаю ByeDPI при работающем WS-прокси")
            try:
                self.bye.stop()
            except (StepFailed, AdbError) as e:
                res.errors.append(f"остановка ByeDPI: {e}")
            time.sleep(PAUSE)
            self._snapshot_states(res, "bye_stopped")
            ws_state = self.ws.verify_running(self.uid)
            res.evidence["ws_after_bye_stop"] = ws_state
            res.verdict = "выполнен" if ws_state.get("ui_running") else "частично"
            res.verdict_reason = (
                "WS-прокси продолжает работать после выключения ByeDPI; маршрут через Worker "
                "теперь идёт напрямую (это ожидаемое поведение: цепочка разорвана)."
                if ws_state.get("ui_running") else
                "WS-прокси перестал работать после выключения ByeDPI — зафиксирован конфликт.")
            return

        if sid == "H_restart_byedpi_under_ws":
            self._both_off(res)
            self._ws_on(res)
            self._byedpi_on(res)
            self._snapshot_states(res, "both_on")
            before_port = self.bye.effective_port()
            self.log.step("Перезапускаю ByeDPI при работающем WS-прокси")
            try:
                self.bye.restart()
            except (StepFailed, AdbError) as e:
                res.errors.append(f"перезапуск ByeDPI: {e}")
            time.sleep(PAUSE + 2)
            after_port = self.bye.effective_port()
            self._snapshot_states(res, "bye_restarted")
            res.evidence["port_before"] = before_port
            res.evidence["port_after"] = after_port
            res.evidence["port_changed"] = before_port != after_port
            res.evidence["chain_after_restart"] = self._chain_view()
            if before_port == after_port:
                res.verdict = "выполнен"
                res.verdict_reason = (f"Порт ByeDPI не изменился ({after_port}), цепочка "
                                      f"сохраняется автоматически.")
            else:
                ok = bool(res.evidence["chain_after_restart"].get("chain_possible"))
                res.verdict = "выполнен" if ok else "частично"
                res.verdict_reason = (
                    f"Порт изменился {before_port}→{after_port}; "
                    + ("цепочка восстановилась (ядро получило новый порт)."
                       if ok else "цепочка НЕ восстановилась — возможен устаревший @worker_socks5."))
            return

        if sid == "I_stop_ws_under_byedpi":
            self._both_off(res)
            self._byedpi_on(res)
            self._ws_on(res)
            self._snapshot_states(res, "both_on")
            port_before = self.bye.effective_port()
            self.log.step("Выключаю WS-прокси, ByeDPI должен остаться")
            try:
                self.ws.set_enabled(False)
            except (StepFailed, AdbError) as e:
                res.errors.append(f"остановка WS: {e}")
            time.sleep(PAUSE)
            self._snapshot_states(res, "ws_stopped")
            listening = self.bye.port_listening(port_before, self.uid)
            res.evidence["byedpi_port_after_ws_stop"] = {
                "port": port_before, "listening": listening}
            res.verdict = "выполнен" if listening else "частично"
            res.verdict_reason = ("ByeDPI остался работоспособным после остановки WS-прокси."
                                  if listening else
                                  "Порт ByeDPI пропал после остановки WS-прокси — конфликт.")
            return

        if sid == "J_restart_both":
            self._both_off(res)
            self._ws_on(res)
            self._byedpi_on(res)
            self._snapshot_states(res, "both_on_1")
            self._both_off(res)
            res.evidence["ports_after_stop"] = self._port_view()
            time.sleep(PAUSE)
            self._ws_on(res)
            self._byedpi_on(res)
            self._snapshot_states(res, "both_on_2")
            res.evidence["ports_after_restart"] = self._port_view()
            res.verdict, res.verdict_reason = self._judge_chain(res)
            return

        if sid == "K_wifi_cycle":
            self._wifi_cycle(res)
            return

        if sid == "L_background_foreground":
            self._both_off(res)
            self._ws_on(res)
            self._byedpi_on(res)
            self._snapshot_states(res, "before_background")
            self.log.step("Ухожу на главный экран (Home) и возвращаюсь")
            self.adb.keyevent("KEYCODE_HOME")
            time.sleep(PAUSE + 2)
            self.adb.am_start(self.nav.sel.launch_component)
            time.sleep(PAUSE)
            self.nav.open_ws_proxy()
            self._snapshot_states(res, "after_background")
            res.verdict, res.verdict_reason = self._judge_chain(res)
            return

        if sid == "M_process_kill":
            self._both_off(res)
            self._ws_on(res)
            self._byedpi_on(res)
            pid_before = self.procs.app_pid("org.telegram.messenger")
            self.log.warn("Принудительно завершаю процесс приложения (am force-stop)")
            self.adb.am_force_stop("org.telegram.messenger")
            time.sleep(2)
            self.nav.launch_app()
            time.sleep(PAUSE)
            self._snapshot_states(res, "after_kill")
            pid_after = self.procs.app_pid("org.telegram.messenger")
            res.evidence["pid_before"] = pid_before
            res.evidence["pid_after"] = pid_after
            res.evidence["ports_after"] = self._port_view()
            ws_state = self.ws.verify_running(self.uid)
            res.evidence["ws_after_kill"] = ws_state
            res.verdict = "выполнен"
            res.verdict_reason = (
                f"После завершения процесса (PID {pid_before}→{pid_after}) состояние "
                f"WS-прокси: {'восстановлено' if ws_state.get('ui_running') else 'выключено'}; "
                f"порты: {res.evidence['ports_after']}")
            return

        if sid == "N_app_restart_keep":
            self._both_off(res)
            self._set_route("cf_only")
            route_before = self.ws.state().route_key
            self._ws_on(res)
            self.adb.am_force_stop("org.telegram.messenger")
            time.sleep(2)
            self.nav.launch_app()
            time.sleep(PAUSE)
            self.nav.open_ws_proxy()
            state = self.ws.state()
            res.evidence["route_before"] = route_before
            res.evidence["route_after"] = state.route_key
            res.evidence["persisted"] = state.route_key == route_before
            res.verdict = "выполнен" if state.route_key == route_before else "частично"
            res.verdict_reason = (
                "Настройки сохраняются и применяются после перезапуска приложения."
                if state.route_key == route_before else
                f"Маршрут не сохранился: {route_before} → {state.route_key}")
            return

        raise StepFailed(f"Сценарий {sid} не реализован")

    # ------------------------------------------------------------------
    # элементарные действия
    # ------------------------------------------------------------------
    def _both_off(self, res: ScenarioResult) -> None:
        self.log.step("Выключаю оба механизма")
        try:
            self.bye.stop()
        except (StepFailed, AdbError) as e:
            res.errors.append(f"ByeDPI off: {e}")
        try:
            self.ws.set_enabled(False)
        except (StepFailed, AdbError) as e:
            res.errors.append(f"WS off: {e}")
        time.sleep(PAUSE)

    def _ws_on(self, res: ScenarioResult, settle: float = PAUSE) -> None:
        if self.logcat:
            self.logcat.mark()  # точка отсчёта для последующего grep по журналу
        ok = self.ws.set_enabled(True)
        res.evidence.setdefault("ws_on_ok", ok)
        if self.logcat:
            res.evidence.setdefault("log_ws_start", [
                ln.raw for ln in self.logcat.grep(r"listening 127\.0\.0\.1|proxy started",
                                                  since_mark=False, limit=5)])
        time.sleep(settle)

    def _byedpi_on(self, res: ScenarioResult, settle: float = PAUSE) -> None:
        ok = self.bye.start()
        res.evidence.setdefault("byedpi_on_ok", ok)
        res.evidence.setdefault("byedpi_port", self.bye.effective_port())
        res.evidence.setdefault("byedpi_args", self.logcat.byedpi_args()[-1] if self.logcat else "")
        time.sleep(settle)

    def _set_route(self, route_key: str) -> None:
        try:
            self.ws.set_route(route_key)
        except (StepFailed, AdbError) as e:
            self.log.warn(f"маршрут {route_key} не установлен: {e}")

    # ------------------------------------------------------------------
    # измерения
    # ------------------------------------------------------------------
    def _snapshot_states(self, res: ScenarioResult, label: str) -> None:
        entry: dict[str, Any] = {"label": label,
                                 "at_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")}
        try:
            entry["wsproxy"] = self.ws.state().as_dict()
        except (StepFailed, AdbError) as e:
            entry["wsproxy_error"] = str(e)[:200]
        try:
            entry["byedpi"] = self.bye.state().as_dict()
        except (StepFailed, AdbError) as e:
            entry["byedpi_error"] = str(e)[:200]
        entry["ports"] = self._port_view()
        entry["chain"] = self._chain_view()
        res.states.append(entry)

    def _port_view(self) -> dict[str, Any]:
        from .procs import listeners_for, port_summary

        socks = self.procs.tcp_sockets()
        out: dict[str, Any] = {"summary": port_summary(socks, self.uid)}
        for name, port in (("ws_mt_1443", 1443), ("ws_socks_1080", 1080), ("byedpi_1089", 1089)):
            out[name] = bool(listeners_for(socks, port, self.uid))
        try:
            out["byedpi_effective_port"] = self.bye.effective_port()
        except Exception:  # noqa: BLE001
            pass
        return out

    def _chain_view(self) -> dict[str, Any]:
        from .procs import chain_evidence

        socks = self.procs.tcp_sockets()
        try:
            bye_port = self.bye.effective_port()
        except Exception:  # noqa: BLE001
            bye_port = 1089
        ws_port = 1443
        try:
            st = self.ws.state()
            ws_port = st.port or 1443
        except Exception:  # noqa: BLE001
            pass
        ev = chain_evidence(socks, bye_port, ws_port, self.uid)
        ev["windows"] = {"byedpi_port": bye_port, "ws_port": ws_port}
        if self.logcat:
            via = self.logcat.grep(r"via_byedpi=(true|1)", limit=5)
            ev["log_via_byedpi"] = [ln.raw[-300:] for ln in via]
            ev["log_actual_backend"] = [
                ln.raw[-300:] for ln in self.logcat.grep(r"actual_backend=", limit=5)]
        return ev

    def _traffic_window(self, label: str) -> dict[str, Any]:
        """Дельта трафика по uid за окно наблюдения (доказывает, что данные шли)."""
        before = self.net.netstats()
        started = time.monotonic()
        time.sleep(self.observe_s)
        after = self.net.netstats()
        delta = self.net.traffic_delta(before, after) if before and after else {}
        res = {
            "label": label,
            "window_s": round(time.monotonic() - started, 1),
            "rx_bytes": delta.get("rx_bytes"), "tx_bytes": delta.get("tx_bytes"),
            "rx_packets": delta.get("rx_packets"), "tx_packets": delta.get("tx_packets"),
            "method": "kernel:netstats (по uid приложения)",
            "note": ("Ненулевые значения означают, что приложение реально передавало данные "
                     "в этом режиме. Нули — повод проверить активность Telegram."),
        }
        if self.metrics and delta:
            from .metrics import Sample

            for key in ("rx_bytes", "tx_bytes"):
                if delta.get(key) is not None:
                    self.metrics.add(Sample(metric=f"traffic_{key}_{label}",
                                            value=float(delta[key]), unit="B",
                                            extra={"window_s": res["window_s"]}))
        return res

    # ------------------------------------------------------------------
    # вердикты
    # ------------------------------------------------------------------
    def _judge_single(self, res: ScenarioResult, ws_expected: bool,
                      bye_expected: bool) -> tuple[str, str]:
        state = res.states[-1] if res.states else {}
        ws = state.get("wsproxy", {}) or {}
        bye = state.get("byedpi", {}) or {}
        ports = state.get("ports", {}) or {}
        problems = []
        if ws_expected:
            if not ws.get("running"):
                problems.append("WS-прокси не запустился (по интерфейсу)")
            if not ports.get("ws_mt_1443") and not ports.get("ws_socks_1080"):
                problems.append("нет слушателя WS-прокси в ядре")
        else:
            if ws.get("running"):
                problems.append("WS-прокси остался включённым")
        if bye_expected:
            if not bye.get("running"):
                problems.append("ByeDPI не запустился (по интерфейсу)")
            if not ports.get("byedpi_1089") and not bye.get("port"):
                problems.append("нет слушателя ByeDPI в ядре")
        else:
            if bye.get("running"):
                problems.append("ByeDPI остался включённым")
        if problems:
            return "не работает", "; ".join(problems)
        return "работает", "Состояние интерфейса и сокеты ядра согласованы."

    def _judge_chain(self, res: ScenarioResult) -> tuple[str, str]:
        state = res.states[-1] if res.states else {}
        chain = state.get("chain", {}) or {}
        ws = state.get("wsproxy", {}) or {}
        bye = state.get("byedpi", {}) or {}
        if not ws.get("running") or not bye.get("running"):
            return "частично", (f"Один из механизмов не работает: WS={ws.get('running')}, "
                                f"ByeDPI={bye.get('running')}")
        if chain.get("chain_possible"):
            extra = ("; в журнале есть подтверждение ядра via_byedpi=true"
                     if chain.get("log_via_byedpi") else
                     "; прямого лог-подтверждения via_byedpi нет — проверьте маршрут Worker")
            return "работает (цепочка подтверждена ядром)", (
                f"Оба механизма работают, есть соединение к SOCKS5 ByeDPI и внешние соединения "
                f"({chain.get('connections_to_byedpi')} / {chain.get('external_connections')})"
                + extra)
        if chain.get("ws_listening") and chain.get("byedpi_listening"):
            return "работает раздельно, цепочка не подтверждена", (
                "Оба механизма слушают свои порты, но соединений «WS-прокси → ByeDPI» не "
                "обнаружено. Это нормально, если маршрут не использует Worker, либо "
                "«Worker через встроенный ByeDPI» выключен. Одновременный запуск ≠ общая цепочка.")
        return "не работает", "Нет слушателей/соединений — механизмы фактически не работают."

    # ------------------------------------------------------------------
    def _wifi_cycle(self, res: ScenarioResult) -> None:
        """Сценарий 11: Wi-Fi выключить/включить. Требует согласия и терпения."""
        self._both_off(res)
        self._ws_on(res)
        self._byedpi_on(res)
        self._snapshot_states(res, "before_wifi_off")
        self.log.warn("Отключаю Wi-Fi. ADB по Wi-Fi пропадёт — комплекс будет переподключаться.")
        try:
            self.adb.shell("svc wifi disable", timeout=30, context="wifi_cycle")
        except (AdbError, StepFailed) as e:
            res.errors.append(f"не удалось отключить Wi-Fi: {e}")
            res.verdict = "не выполнен"
            res.verdict_reason = ("Команда отключения Wi-Fi заблокирована или не сработала: "
                                 f"{e}")
            return
        time.sleep(8)
        self.log.warn("Включаю Wi-Fi обратно")
        ok_reconnect = False
        try:
            self.adb.shell("svc wifi enable", timeout=30, context="wifi_cycle")
        except (AdbError, StepFailed) as e:
            res.errors.append(f"не удалось включить Wi-Fi через ADB: {e}. "
                              f"Включите Wi-Fi вручную на телефоне.")
            if self.interaction:
                self.interaction.wait_for_user(
                    "Включите Wi-Fi на телефоне",
                    "Комплекс не смог включить Wi-Fi командой. Пожалуйста, включите Wi-Fi "
                    "вручную (шторка → Wi-Fi), дождитесь подключения и нажмите «Готово».",
                    verify=lambda: self.adb.ensure_online(attempts=1, delay=0.1),
                    timeout_s=300)
        ok_reconnect = self.adb.ensure_online(attempts=12, delay=5.0)
        res.evidence["adb_reconnected"] = ok_reconnect
        if not ok_reconnect:
            res.verdict = "не выполнен"
            res.verdict_reason = ("ADB не восстановился после Wi-Fi. Подключите устройство "
                                 "снова (или по USB) и запустите сценарий повторно.")
            return
        time.sleep(5)
        self.nav.launch_app()
        time.sleep(PAUSE)
        self._snapshot_states(res, "after_wifi_on")
        res.verdict, res.verdict_reason = self._judge_chain(res)
        res.verdict_reason = "После цикла Wi-Fi: " + res.verdict_reason

    # ------------------------------------------------------------------
    def summary(self) -> dict[str, Any]:
        verdicts: dict[str, int] = {}
        for r in self.results:
            verdicts[r.verdict] = verdicts.get(r.verdict, 0) + 1
        return {
            "scenarios": [r.as_dict() for r in self.results],
            "verdicts": verdicts,
            "chain_confirmed": [r.id for r in self.results if "цепочка подтверждена" in r.verdict],
            "note": ("Одновременный запуск двух механизмов сам по себе не считается "
                     "доказательством совместной обработки трафика: вердикт выставляется по "
                     "сокетам ядра (соединение к SOCKS5 ByeDPI + внешние соединения) и "
                     "сообщениям ядра WS-прокси."),
        }


def now() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
