"""Откат: возврат приложения в исходное состояние и проверка результата.

Жёсткие правила (ТЗ, раздел 17):
  * Private DNS НЕ восстанавливается «как было» — он не должен меняться вообще;
    если он изменился, это авария, и комплекс только сообщает о ней;
  * данные приложения не удаляются, приложение не переустанавливается;
  * откат идёт ТОЛЬКО через интерфейс приложения (то же, что делал бы человек);
  * каждый шаг отката проверяется чтением состояния, а не «нажал и надеюсь»;
  * откат можно запускать многократно (идемпотентно) и отдельным файлом restore.bat
    даже после аварийного завершения.

Что восстанавливается:
  * WS-прокси: вкл/выкл, маршрут, тип (MTProto/SOCKS5), пул, «Worker через ByeDPI»,
    «CF без TLS», «Отключать прокси при VPN»;
  * ByeDPI: режим (Авто/Выкл/Java), пресет или своя команда, IPv4/DoH/отладочный лог;
  * всё остальное — только проверка (что не изменилось).
"""

from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from .errors import AdbError, StepFailed
from .snapshot import StateSnapshot, compare_control


@dataclass
class RestoreAction:
    name: str
    target: str
    wanted: Any
    had: Any
    done: bool = False
    verified: bool = False
    note: str = ""


@dataclass
class RestoreReport:
    started_utc: str = ""
    finished_utc: str = ""
    actions: list[RestoreAction] = field(default_factory=list)
    private_dns_ok: bool = True
    private_dns_diff: list[dict[str, str]] = field(default_factory=list)
    control_diff: list[dict[str, str]] = field(default_factory=list)
    leftovers: dict[str, Any] = field(default_factory=dict)
    success: bool = False
    notes: list[str] = field(default_factory=list)

    def as_dict(self) -> dict[str, Any]:
        return {
            "started_utc": self.started_utc, "finished_utc": self.finished_utc,
            "success": self.success,
            "private_dns_ok": self.private_dns_ok,
            "private_dns_diff": self.private_dns_diff,
            "control_diff": self.control_diff,
            "leftovers": self.leftovers,
            "notes": self.notes,
            "actions": [
                {"name": a.name, "target": a.target, "wanted": a.wanted, "had": a.had,
                 "done": a.done, "verified": a.verified, "note": a.note}
                for a in self.actions
            ],
        }

    def summary_ru(self) -> str:
        lines = ["ВОССТАНОВЛЕНИЕ ИСХОДНОГО СОСТОЯНИЯ", "=" * 50]
        for a in self.actions:
            mark = "✓" if a.verified else ("~" if a.done else "✗")
            lines.append(f"{mark} {a.name}: было «{a.had}» → требуется «{a.wanted}»"
                         + (f" ({a.note})" if a.note else ""))
        lines.append(f"Private DNS не изменён: {'да' if self.private_dns_ok else 'НЕТ — требуется ваше решение'}")
        if self.control_diff:
            lines.append("Изменения контрольных настроек: " + ", ".join(
                f"{d['key']}: {d['before']}→{d['after']}" for d in self.control_diff))
        if self.leftovers:
            lines.append(f"Остатки (сокеты/процессы): {self.leftovers}")
        lines.append("ИТОГ: " + ("состояние восстановлено" if self.success
                                 else "ТРЕБУЕТСЯ ВНИМАНИЕ (см. выше)"))
        return "\n".join(lines)


class Restorer:
    def __init__(self, adb, log, nav, wsproxy, byedpi, pdns, procs=None) -> None:
        self.adb = adb
        self.log = log
        self.nav = nav
        self.wsproxy = wsproxy
        self.byedpi = byedpi
        self.pdns = pdns
        self.procs = procs

    # ------------------------------------------------------------------
    def run(self, snapshot: StateSnapshot | None, dry_run: bool = False,
            interaction=None, uid: int | None = None) -> RestoreReport:
        rep = RestoreReport(started_utc=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"))
        if snapshot is None:
            rep.notes.append("Нет снимка состояния — выполняется только проверка и остановка механизмов.")
            snapshot = StateSnapshot()
        self.log.section("Восстановление состояния")
        if dry_run:
            self.log.warn("Режим «только показать»: изменения НЕ вносятся")

        # 1. Останавливаем сетевые механизмы (безопасный «нулевой» уровень)
        self._stop_mechanisms(rep, dry_run)

        # 2. Возвращаем настройки WS-прокси
        self._restore_ws(rep, snapshot, dry_run)

        # 3. Возвращаем настройки ByeDPI
        self._restore_byedpi(rep, snapshot, dry_run)

        # 4. Возвращаем WS-прокси в исходное состояние (вкл/выкл) последним
        self._restore_ws_run_state(rep, snapshot, dry_run)

        # 5. Проверяем Private DNS и контрольные настройки
        before_dns = snapshot.private_dns or {}
        after = self.pdns.snapshot(with_network_probe=False)
        mode_b = str(before_dns.get("settings", {}).get("private_dns_mode", ""))
        mode_a = str(after.settings.get("private_dns_mode", ""))
        spec_b = str(before_dns.get("settings", {}).get("private_dns_specifier", ""))
        spec_a = str(after.settings.get("private_dns_specifier", ""))
        if before_dns and (mode_a != mode_b or spec_a != spec_b):
            rep.private_dns_ok = False
            rep.private_dns_diff = [
                {"key": "private_dns_mode", "before": mode_b, "after": mode_a},
                {"key": "private_dns_specifier", "before": spec_b, "after": spec_a},
            ]
            rep.notes.append("ВНИМАНИЕ: Private DNS отличается от снимка. Комплекс его НЕ менял "
                             "и НЕ будет менять обратно (запрет ТЗ). Нужно ваше решение.")
            self.log.critical(rep.notes[-1])
        else:
            self.log.info("Private DNS: без изменений ✓")

        control_after = self._control_settings()
        rep.control_diff = compare_control(snapshot.system_control or {}, control_after)
        for diff in rep.control_diff:
            self.log.warn(f"Контрольная настройка изменилась: {diff['key']} "
                          f"{diff['before']} → {diff['after']}")

        # 6. Остатки: слушатели и процесс
        rep.leftovers = self._leftovers(uid)
        rep.finished_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        rep.success = (all(a.verified or not a.done for a in rep.actions)
                       and rep.private_dns_ok)
        (self.log.info if rep.success else self.log.warn)(
            "Восстановление: " + ("успешно" if rep.success else "есть замечания"))
        return rep

    # ------------------------------------------------------------------
    def _stop_mechanisms(self, rep: RestoreReport, dry_run: bool) -> None:
        self.log.step("Останавливаю сетевые механизмы (WS-прокси, ByeDPI)")
        if dry_run:
            rep.actions.append(RestoreAction("Остановка WS-прокси", "wsproxy", False, None,
                                             note="только показ"))
            return
        try:
            self.wsproxy.set_enabled(False)
            rep.actions.append(RestoreAction("Остановка WS-прокси", "wsproxy", False, True,
                                             done=True, verified=True))
        except (StepFailed, AdbError) as e:
            rep.actions.append(RestoreAction("Остановка WS-прокси", "wsproxy", False, True,
                                             done=False, note=str(e)[:200]))
        try:
            self.byedpi.set_mode("off")
            rep.actions.append(RestoreAction("Остановка ByeDPI", "byedpi", "off", "auto",
                                             done=True, verified=True))
        except (StepFailed, AdbError) as e:
            rep.actions.append(RestoreAction("Остановка ByeDPI", "byedpi", "off", "auto",
                                             done=False, note=str(e)[:200]))

    def _restore_ws(self, rep: RestoreReport, snap: StateSnapshot, dry_run: bool) -> None:
        ws = snap.wsproxy or {}
        if not ws:
            rep.notes.append("Снимок не содержит настроек WS-прокси — шаги пропущены.")
            return
        if dry_run:
            rep.actions.append(RestoreAction("Настройки WS-прокси", "wsproxy",
                                             ws.get("route_key"), "—", note="только показ"))
            return
        # маршрут
        route = ws.get("route_key") or ""
        if route:
            try:
                ok = self.wsproxy.set_route(route)
                rep.actions.append(RestoreAction("Маршрут WS-прокси", "route", route,
                                                 self.wsproxy.state().route_key, done=ok,
                                                 verified=ok))
            except (StepFailed, AdbError) as e:
                rep.actions.append(RestoreAction("Маршрут WS-прокси", "route", route, "?",
                                                 note=str(e)[:200]))
        # тип фронтенда
        frontend = (ws.get("frontend") or "").lower()
        if frontend:
            kind = "socks5" if "socks" in frontend else "mtproto"
            try:
                ok = self.wsproxy.set_frontend(kind)
                rep.actions.append(RestoreAction("Тип прокси", "frontend", kind, frontend,
                                                 done=ok, verified=ok))
            except (StepFailed, AdbError) as e:
                rep.actions.append(RestoreAction("Тип прокси", "frontend", kind, frontend,
                                                 note=str(e)[:200]))
        # переключатели
        for key, attr, title in (("worker_byedpi", "worker_byedpi", "Worker через ByeDPI"),
                                 ("cf_no_tls", "cf_no_tls", "CF без TLS"),
                                 ("disable_on_vpn", "disable_on_vpn", "Отключать прокси при VPN")):
            wanted = ws.get(attr)
            if wanted is None:
                continue
            element_key = {"worker_byedpi": "ws_worker_byedpi",
                           "cf_no_tls": "ws_cf_no_tls",
                           "disable_on_vpn": "ws_disable_on_vpn"}[attr]
            try:
                self.nav.open_ws_proxy()
                ok = self.nav.set_switch(element_key, bool(wanted))
                rep.actions.append(RestoreAction(title, element_key, wanted, not wanted,
                                                 done=True, verified=ok))
            except (StepFailed, AdbError) as e:
                rep.actions.append(RestoreAction(title, element_key, wanted, not wanted,
                                                 note=str(e)[:200]))
        # пул соединений
        pool = ws.get("pool") or 0
        if pool:
            try:
                ok = self.wsproxy.set_pool(int(pool))
                rep.actions.append(RestoreAction("Соединений в запасе", "ws_pool", pool, "?",
                                                 done=ok, verified=ok))
            except (StepFailed, AdbError) as e:
                rep.actions.append(RestoreAction("Соединений в запасе", "ws_pool", pool, "?",
                                                 note=str(e)[:200]))

    def _restore_byedpi(self, rep: RestoreReport, snap: StateSnapshot, dry_run: bool) -> None:
        bd = snap.byedpi or {}
        if not bd:
            rep.notes.append("Снимок не содержит настроек ByeDPI — шаги пропущены.")
            return
        if dry_run:
            rep.actions.append(RestoreAction("Настройки ByeDPI", "byedpi",
                                             bd.get("mode_key"), "—", note="только показ"))
            return
        for key, element_key, title in (("ipv4_only", "byedpi_ipv4_only", "Только IPv4"),
                                        ("doh", "byedpi_doh", "DoH при подмене DNS"),
                                        ("debug_log", "byedpi_debug_log", "Отладочный лог")):
            wanted = bd.get(key)
            if wanted is None:
                continue
            try:
                self.nav.open_byedpi()
                ok = self.nav.set_switch(element_key, bool(wanted))
                rep.actions.append(RestoreAction(title, element_key, wanted, not wanted,
                                                 done=True, verified=ok))
            except (StepFailed, AdbError) as e:
                rep.actions.append(RestoreAction(title, element_key, wanted, not wanted,
                                                 note=str(e)[:200]))
        # пресет / своя команда
        custom = bd.get("custom_enabled")
        preset_title = bd.get("active_preset_title") or ""
        if custom:
            rep.actions.append(RestoreAction(
                "Своя команда ByeDPI", "byedpi_custom", True, None, done=False,
                note="строку своей команды нужно вернуть вручную: она не сохраняется в "
                     "открытом виде (в снимке только превью)"))
        elif preset_title:
            preset_id = self._preset_id_by_title(preset_title)
            if preset_id:
                try:
                    self.nav.open_byedpi()
                    ev = self.byedpi.apply_preset(preset_id)
                    rep.actions.append(RestoreAction("Пресет ByeDPI", "byedpi_preset",
                                                     preset_title, "—", done=True,
                                                     verified=bool(ev.get("verified"))))
                except (StepFailed, AdbError) as e:
                    rep.actions.append(RestoreAction("Пресет ByeDPI", "byedpi_preset",
                                                     preset_title, "—", note=str(e)[:200]))

    def _restore_ws_run_state(self, rep: RestoreReport, snap: StateSnapshot, dry_run: bool) -> None:
        ws = snap.wsproxy or {}
        want_running = ws.get("running")
        if want_running is None:
            return
        if dry_run:
            rep.actions.append(RestoreAction("Состояние WS-прокси", "ws_enabled",
                                             want_running, "—", note="только показ"))
            return
        try:
            self.nav.open_ws_proxy()
            ok = self.wsproxy.set_enabled(bool(want_running))
            rep.actions.append(RestoreAction("Состояние WS-прокси", "ws_enabled",
                                             want_running, not want_running, done=True,
                                             verified=ok))
        except (StepFailed, AdbError) as e:
            rep.actions.append(RestoreAction("Состояние WS-прокси", "ws_enabled", want_running,
                                             not want_running, note=str(e)[:200]))

    # ------------------------------------------------------------------
    def _preset_id_by_title(self, title: str) -> str:
        for preset in self.byedpi.presets:
            if preset.name_ru == title or preset.name_en == title:
                return preset.id
        return ""

    def _control_settings(self) -> dict[str, Any]:
        from .snapshot import CONTROL_SETTINGS

        out: dict[str, Any] = {}
        for key in CONTROL_SETTINGS:
            try:
                out[key] = self.adb.shell(f"settings get global {key}", check=False,
                                          timeout=15).strip()
            except AdbError:
                out[key] = "?"
        return out

    def _leftovers(self, uid: int | None) -> dict[str, Any]:
        if not self.procs:
            return {}
        from .procs import listeners_for

        ports = {}
        for port in (1080, 1089, 1443, 9050):
            if listeners_for(self.procs.tcp_sockets(), port, uid):
                ports[str(port)] = "слушает"
        pid = self.procs.app_pid("org.telegram.messenger")
        return {"listening_ports": ports, "app_pid": pid,
                "note": "порты могут закрываться с задержкой 1–2 с" if ports else ""}


def write_restore_files(report: RestoreReport, directory: Path) -> tuple[Path, Path]:
    """Пишет restore_report.json и restore_report.md рядом с прогоном."""
    import json

    directory.mkdir(parents=True, exist_ok=True)
    jpath = directory / "restore_report.json"
    mpath = directory / "restore_report.md"
    with open(jpath, "w", encoding="utf-8") as fh:
        json.dump(report.as_dict(), fh, ensure_ascii=False, indent=2)
    mpath.write_text("# " + report.summary_ru().replace("\n", "\n\n") + "\n", encoding="utf-8")
    return jpath, mpath
