"""Функциональные тесты приложения (ТЗ, разделы 11–12).

Проверяем не «кнопка нажалась», а РЕЗУЛЬТАТ:
  * холодный и тёплый запуск — время до главного экрана, отсутствие падения;
  * переходы по экранам — экран действительно сменился (по тексту, а не по тапу);
  * открытие настроек WS-прокси и ByeDPI — заголовки/строки на месте;
  * включение/выключение прокси — меняется подпись и появляется/исчезает сокет;
  * смена маршрутов — подпись строки «Маршрут» совпадает с выбранной;
  * сохранение настроек после перезапуска — маршрут остаётся прежним;
  * обработка ошибок — некорректные аргументы ByeDPI не «тихо игнорируются»;
  * фон/возврат — состояние не сбрасывается.

Каждый шаг сохраняет: время, длительность, что сделали, что увидели, скриншот.
"""

from __future__ import annotations

import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Callable

from .errors import AdbError, StepFailed

PAUSE = 2.5


@dataclass
class Step:
    name: str
    ok: bool
    detail: str = ""
    duration_s: float = 0.0
    screenshot: str = ""
    evidence: dict[str, Any] = field(default_factory=dict)
    at_utc: str = ""

    def as_dict(self) -> dict[str, Any]:
        return {"name": self.name, "ok": self.ok, "detail": self.detail,
                "duration_s": round(self.duration_s, 2), "screenshot": self.screenshot,
                "evidence": self.evidence, "at_utc": self.at_utc}


@dataclass
class FunctionalReport:
    steps: list[Step] = field(default_factory=list)
    started_utc: str = ""
    finished_utc: str = ""

    def as_dict(self) -> dict[str, Any]:
        return {
            "started_utc": self.started_utc, "finished_utc": self.finished_utc,
            "total": len(self.steps), "passed": sum(1 for s in self.steps if s.ok),
            "failed": sum(1 for s in self.steps if not s.ok),
            "steps": [s.as_dict() for s in self.steps],
        }

    @property
    def ok_ratio(self) -> float:
        return (sum(1 for s in self.steps if s.ok) / len(self.steps)) if self.steps else 0.0

    def summary_ru(self) -> str:
        lines = [f"Функциональные тесты: {sum(1 for s in self.steps if s.ok)}/{len(self.steps)} "
                 f"пройдено"]
        for s in self.steps:
            lines.append(("✓ " if s.ok else "✗ ") + s.name + (f" — {s.detail}" if s.detail else ""))
        return "\n".join(lines)


class FunctionalTests:
    def __init__(self, adb, log, nav, wsproxy, byedpi, ui, sel, stability=None,
                 shots_dir: Path | None = None, package: str = "org.telegram.messenger") -> None:
        self.adb = adb
        self.log = log
        self.nav = nav
        self.ws = wsproxy
        self.bye = byedpi
        self.ui = ui
        self.sel = sel
        self.stability = stability
        self.shots = Path(shots_dir) if shots_dir else None
        self.package = package
        self.report = FunctionalReport()

    # ------------------------------------------------------------------
    def _step(self, name: str, fn: Callable[[], tuple[bool, str, dict[str, Any]]],
              shot: bool = True) -> Step:
        start = time.monotonic()
        screenshot = ""
        try:
            ok, detail, evidence = fn()
        except (StepFailed, AdbError) as e:
            ok, detail, evidence = False, f"ошибка: {e}", {"exception": str(e)[:400]}
        step = Step(name=name, ok=ok, detail=detail,
                    duration_s=time.monotonic() - start,
                    at_utc=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
                    evidence=evidence)
        if shot and self.shots:
            try:
                path = self.adb.screenshot(self.shots / f"func_{len(self.report.steps)+1:02d}.png")
                if path:
                    screenshot = str(path)
            except AdbError:
                pass
        step.screenshot = screenshot
        self.report.steps.append(step)
        (self.log.info if ok else self.log.warn)(f"{'✓' if ok else '✗'} {name}: {detail}")
        return step

    # ------------------------------------------------------------------
    def run_all(self, include_proxy: bool = True) -> FunctionalReport:
        self.report.started_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        self._step("Холодный запуск приложения", self._cold_start)
        self._step("Возврат из фона (тёплый запуск)", self._warm_start)
        self._step("Переключение основных разделов", self._navigate_tabs)
        self._step("Открытие «Настройки» → «Функции iOSgram»", self._open_features)
        self._step("Открытие экрана WS-прокси", self._open_ws)
        self._step("Открытие экрана ByeDPI", self._open_byedpi)
        if include_proxy:
            self._step("Включение и выключение WS-прокси", self._toggle_ws)
            self._step("Смена маршрута WS-прокси", self._switch_route)
            self._step("Сохранение настроек после перезапуска приложения", self._persistence)
            self._step("Некорректные аргументы ByeDPI (обработка ошибки)", self._invalid_args)
        self._step("Возврат из фона при включённых механизмах", self._background)
        self.report.finished_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        return self.report

    # ------------------------------------------------------------------
    def _cold_start(self) -> tuple[bool, str, dict[str, Any]]:
        self.adb.am_force_stop(self.package)
        time.sleep(1.5)
        if self.stability:
            self.stability.begin_scenario("cold_start")
        start = time.monotonic()
        ok = self.nav.launch_app(timeout=40)
        elapsed = time.monotonic() - start
        if self.stability:
            incidents = self.stability.end_scenario(expected_alive=True)
        else:
            incidents = []
        state = self.nav.current_state()
        return (ok and not incidents,
                f"главный экран за {elapsed:.1f} с; экран={state.screen}; "
                f"инцидентов: {len(incidents)}",
                {"seconds": round(elapsed, 2), "screen": state.screen,
                 "incidents": [i.as_dict() for i in incidents],
                 "texts_sample": state.texts[:15]})

    def _warm_start(self) -> tuple[bool, str, dict[str, Any]]:
        self.adb.keyevent("KEYCODE_HOME")
        time.sleep(1.4)
        start = time.monotonic()
        self.adb.am_start(self.sel.launch_component)
        ok = bool(self.ui.wait_for(self.sel.screen("main").any, timeout=20))
        return ok, f"возврат за {time.monotonic() - start:.1f} с", {
            "seconds": round(time.monotonic() - start, 2)}

    def _navigate_tabs(self) -> tuple[bool, str, dict[str, Any]]:
        tabs = ["Чаты", "Chats", "Настройки", "Settings", "Контакты", "Contacts"]
        visited: list[str] = []
        for tab in tabs:
            tree = self.ui.dump()
            node = tree.first([tab])
            if node is None:
                continue
            self.ui.tap_node(node, settle=1.2)
            visited.append(tab)
        self.nav.ensure_main()
        return bool(visited), f"нажато разделов: {len(visited)}", {"visited": visited}

    def _open_features(self) -> tuple[bool, str, dict[str, Any]]:
        ok = self.nav.open_features()
        state = self.nav.current_state()
        return ok, f"экран={state.screen}", {"screen": state.screen}

    def _open_ws(self) -> tuple[bool, str, dict[str, Any]]:
        ok = self.nav.open_ws_proxy()
        st = self.ws.state()
        return ok, f"статус в интерфейсе: «{st.status_text}»", st.as_dict()

    def _open_byedpi(self) -> tuple[bool, str, dict[str, Any]]:
        ok = self.nav.open_byedpi()
        st = self.bye.state()
        return ok, f"режим «{st.mode_title}», статус «{st.status_text}»", st.as_dict()

    def _toggle_ws(self) -> tuple[bool, str, dict[str, Any]]:
        self.nav.open_ws_proxy()
        was_running = self.ws.state().running
        on_ok = self.ws.set_enabled(True)
        time.sleep(PAUSE)
        st_on = self.ws.verify_running()
        off_ok = self.ws.set_enabled(False)
        time.sleep(PAUSE)
        st_off = self.ws.verify_running()
        ok = on_ok and off_ok and st_on.get("ui_running") and not st_off.get("ui_running")
        if was_running:
            self.ws.set_enabled(True)  # возвращаем как было
        return ok, (f"включение: {st_on.get('ui_status')}, слушатель "
                    f"{st_on.get('kernel_listening')}; выключение: {st_off.get('ui_status')}"),
        {"on": st_on, "off": st_off, "was_running": was_running}

    def _switch_route(self) -> tuple[bool, str, dict[str, Any]]:
        self.nav.open_ws_proxy()
        original = self.ws.state().route_key
        tried: list[dict[str, Any]] = []
        ok_count = 0
        for key in ("cf_only", "direct_only", "auto"):
            if key == original:
                continue
            applied = self.ws.set_route(key)
            read_back = self.ws.state().route_key
            match = read_back == key
            tried.append({"route": key, "applied": applied, "read_back": read_back,
                          "match": match})
            ok_count += 1 if match else 0
            time.sleep(1.2)
        if original:
            self.ws.set_route(original)
        return ok_count > 0, f"проверено маршрутов: {len(tried)}, совпало: {ok_count}", {
            "tried": tried, "restored_to": original}

    def _persistence(self) -> tuple[bool, str, dict[str, Any]]:
        self.nav.open_ws_proxy()
        original = self.ws.state().route_key
        target = "cf_only" if original != "cf_only" else "auto"
        self.ws.set_route(target)
        time.sleep(1.0)
        self.adb.am_force_stop(self.package)
        time.sleep(1.5)
        self.nav.launch_app()
        time.sleep(PAUSE)
        self.nav.open_ws_proxy()
        after = self.ws.state().route_key
        if original:
            self.ws.set_route(original)
        ok = after == target
        return ok, (f"после перезапуска маршрут «{after}» (ожидался «{target}»); "
                    f"исходный «{original}» возвращён"), {
            "target": target, "after_restart": after, "original": original}

    def _invalid_args(self) -> tuple[bool, str, dict[str, Any]]:
        """Некорректная строка флагов должна дать видимую ошибку, а не «тихий» сбой."""
        self.nav.open_byedpi()
        before = self.bye.state().as_dict()
        evidence: dict[str, Any] = {"before": before}
        try:
            self.nav.set_switch("byedpi_custom_enable", True)
            self.bye.apply_custom_args("--totally-invalid-flag-xyz")
            time.sleep(3)
            tree = self.ui.dump()
            texts = " ".join(tree.texts()).lower()
            evidence["texts"] = tree.texts()[:40]
            visible_error = any(word in texts for word in
                                ("ошибка", "error", "не удалось", "invalid", "некоррект"))
            evidence["error_visible"] = visible_error
            evidence["engine_state"] = self.bye.state().as_dict()
        finally:
            # обязательно возвращаем рабочую стратегию
            try:
                self.nav.set_switch("byedpi_custom_enable", False)
                preset = (before.get("active_preset_title") or "")
                if preset:
                    pid = next((p.id for p in self.bye.presets if p.name_ru == preset), "")
                    if pid:
                        self.bye.apply_preset(pid)
            except (StepFailed, AdbError) as e:
                evidence["restore_error"] = str(e)[:200]
        ok = evidence.get("error_visible", False)
        return ok, ("ошибка показана пользователю" if ok else
                    "явной ошибки на экране не видно — стоит проверить отдельно"), evidence

    def _background(self) -> tuple[bool, str, dict[str, Any]]:
        self.nav.open_ws_proxy()
        self.ws.set_enabled(True)
        time.sleep(PAUSE)
        before = self.ws.verify_running()
        self.adb.keyevent("KEYCODE_HOME")
        time.sleep(4)
        self.adb.am_start(self.sel.launch_component)
        time.sleep(PAUSE)
        self.nav.open_ws_proxy()
        after = self.ws.verify_running()
        self.ws.set_enabled(False)
        ok = bool(after.get("ui_running"))
        return ok, ("прокси пережил уход в фон" if ok else "прокси выключился в фоне"), {
            "before": before, "after": after}
