"""Использование ВСТРОЕННОЙ диагностики iOSGram как настоящего сетевого пробника.

Почему это правильный путь:
  * приложение — release-сборка, root нет, сторонних openssl/curl на телефоне нет;
  * зато внутри приложения уже есть проверки, которые делают реальные DNS-запросы,
    настоящие TLS-рукопожатия (WSS 443), WebSocket-апгрейд (/apiws), проверку CF Worker,
    пробу MTProto-секрета и тест каждой стратегии ByeDPI;
  * все результаты печатаются на экране структурированными строками «ключ: ✓ значение»,
    а `uiautomator dump` отдаёт нам этот текст. Значит, мы можем читать настоящие
    результаты без root и без модификации приложения.

Что делает модуль:
  1) открывает нужный экран (WS-прокси / ByeDPI);
  2) нажимает «Проверить соединение» / «Проверить CF Worker» / «Проверить стратегию»;
  3) ждёт появления результата (а не «нажал и забыл»);
  4) снимает текст экрана + скриншот + logcat за это время;
  5) разбирает строки в структурированные результаты по стадиям.
"""

from __future__ import annotations

import re
import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any, Callable

from .errors import AdbError, StepFailed
from .netprobe import StageResult
from .ui import UiTree, normalize

OK_MARKS = ("✓", "✔", "ok", "успеш")
FAIL_MARKS = ("✗", "×", "failed", "ошибка", "error", "timeout", "таймаут")


@dataclass
class AppReport:
    """Захваченный отчёт встроенной диагностики."""

    name: str
    texts: list[str] = field(default_factory=list)
    pairs: list[dict[str, Any]] = field(default_factory=list)
    screenshot: str = ""
    at_utc: str = ""
    duration_s: float = 0.0
    raw_text: str = ""

    def as_dict(self) -> dict[str, Any]:
        return {
            "name": self.name,
            "texts": self.texts,
            "pairs": self.pairs,
            "screenshot": self.screenshot,
            "at_utc": self.at_utc,
            "duration_s": round(self.duration_s, 2),
        }

    def find(self, needle: str) -> list[dict[str, Any]]:
        n = normalize(needle)
        return [p for p in self.pairs if n in normalize(p["key"]) or n in normalize(p["value"])]


def classify_value(value: str) -> bool | None:
    """Определяет, успех это или провал, по маркерам в значении."""
    low = normalize(value)
    if any(m in low for m in (normalize(x) for x in OK_MARKS)):
        return True
    if any(m in low for m in (normalize(x) for x in FAIL_MARKS)):
        return False
    return None


def parse_kv_lines(texts: list[str], max_key_len: int = 48) -> list[dict[str, Any]]:
    """Разбирает строки вида «ключ: значение» из листа диагностики.

    IosgramDiagSheet строит строки ровно как «title: value», поэтому правило простое:
    делим по первому «: » и отбрасываем длинные «ключи» (это уже текст-пояснение).
    """
    pairs: list[dict[str, Any]] = []
    for raw in texts:
        line = raw.strip()
        if not line:
            continue
        if ": " not in line:
            continue
        key, value = line.split(": ", 1)
        if not key or len(key) > max_key_len:
            continue
        pairs.append({
            "key": key.strip(),
            "value": value.strip(),
            "ok": classify_value(value),
        })
    return pairs


def stage_from_key(key: str) -> str | None:
    """Сопоставляет подпись строки со стадией соединения."""
    k = normalize(key)
    if "dns" in k:
        return "dns"
    if "websocket" in k or " ws " in f" {k} " or "wss" in k:
        return "ws"
    if "tls" in k or "сертификат" in k or "cert" in k:
        return "tls"
    if "mtproto" in k or "секрет" in k or "secret" in k:
        return "mtproto"
    if "tcp" in k:
        return "tcp"
    if "worker" in k or "domen" in k or "домен" in k or "прокси" in k:
        return "route"
    return None


def extract_stages(report: AppReport, default_target: str = "") -> list[StageResult]:
    """Превращает строки отчёта в StageResult-ы (с указанием метода app:<name>)."""
    out: list[StageResult] = []
    section = ""
    for pair in report.pairs:
        key = pair["key"]
        value = str(pair["value"])
        if key.startswith("—") or key.startswith("-"):
            section = key.strip("—- ").strip()
            continue
        stage = stage_from_key(key)
        if stage is None:
            continue
        ok = pair["ok"]
        if ok is None:
            ok = not any(m in normalize(value) for m in ("✗", "fail", "ошиб"))
        target = default_target
        m = re.search(r"(\d{2,3})\s*мс", value)
        latency = float(m.group(1)) if m else None
        label = key if not section else f"{key} [{section}]"
        out.append(StageResult(
            stage=stage, target=f"{target} {label}".strip(), ok=bool(ok),
            method=f"app:{report.name}", latency_ms=latency, detail=value[:300]))
    return out


class AppProbes:
    """Нажатия на кнопки встроенной диагностики + чтение результата."""

    def __init__(self, nav, ui, adb, log, sel, settings=None) -> None:
        self.nav = nav
        self.ui = ui
        self.adb = adb
        self.log = log
        self.sel = sel
        self.settings = settings
        self.reports: list[AppReport] = []

    # ------------------------------------------------------------------
    # общий механизм «нажать и дождаться результата»
    # ------------------------------------------------------------------
    def _capture(self, name: str, button_key: str, wait_markers: list[str],
                 timeout_s: float = 60.0, screenshot_dir=None,
                 pre_wait_markers: list[str] | None = None) -> AppReport:
        el = self.sel.element(button_key)
        report = AppReport(name=name)
        start = time.monotonic()
        node = self.ui.find_scroll(el.texts, max_scrolls=6)
        if node is None:
            raise StepFailed(f"Кнопка «{el.texts[0]}» не найдена на экране")
        self.log.step(f"Нажимаю «{el.texts[0]}» и жду результат…")
        self.ui.tap_node(node, settle=0.8)

        if pre_wait_markers:
            self.ui.wait_for(pre_wait_markers, timeout=6)

        deadline = start + timeout_s
        tree: UiTree | None = None
        found = False
        while time.monotonic() < deadline:
            tree = self.ui.dump(retries=2)
            texts = tree.texts()
            if any(any(normalize(m) in normalize(t) for t in texts) for m in wait_markers):
                found = True
                break
            time.sleep(1.5)
        if tree is None:
            tree = self.ui.dump()
        report.texts = tree.texts()
        report.pairs = parse_kv_lines(report.texts)
        report.raw_text = "\n".join(report.texts)
        report.duration_s = time.monotonic() - start
        report.at_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.%f")[:-3] + "Z"
        if screenshot_dir:
            try:
                shot = self.adb.screenshot(screenshot_dir / f"{name}.png")
                report.screenshot = str(shot) if shot else ""
            except AdbError:
                pass
        if not found:
            self.log.warn(f"Отчёт «{name}» не появился за {timeout_s:.0f} с "
                          f"(получено строк: {len(report.texts)})")
        else:
            self.log.info(f"Отчёт «{name}» получен: {len(report.pairs)} строк «ключ: значение»")
        self.reports.append(report)
        return report

    def dismiss(self) -> None:
        """Закрывает лист диагностики (кнопки «Отмена»/назад)."""
        try:
            tree = self.ui.dump(retries=1)
        except AdbError:
            return
        for label in self.sel.dialog_cancel() + ["Скопировать отчёт", "Copy Report"]:
            node = tree.first([label])
            if node is not None:
                # «Скопировать отчёт» тоже закрывает лист — это допустимо
                try:
                    self.ui.tap_node(node, settle=0.8)
                    return
                except AdbError:
                    pass
        self.ui.back(times=1, settle=0.8)

    # ------------------------------------------------------------------
    # конкретные проверки
    # ------------------------------------------------------------------
    def ws_connection_check(self, screenshot_dir=None, timeout_s: float = 90.0) -> AppReport:
        """«Проверить соединение» в экране WS-прокси — полный отчёт по соединению."""
        self.nav.open_ws_proxy()
        report = self._capture(
            "ws_connection_check", "ws_test_connection",
            wait_markers=["Скопировать отчёт", "Copy Report", "Поделиться отчётом",
                          "Share Report", "✓", "✗"],
            timeout_s=timeout_s, screenshot_dir=screenshot_dir)
        self.dismiss()
        return report

    def worker_check(self, screenshot_dir=None, timeout_s: float = 90.0) -> AppReport:
        """«Проверить CF Worker» — реальные DNS/TLS/WS-пробы, в т.ч. через ByeDPI."""
        self.nav.open_ws_proxy()
        if self.ui.find_scroll(self.sel.element("ws_worker_check").texts, max_scrolls=6) is None:
            self.dismiss()
            raise StepFailed("Кнопка «Проверить CF Worker» недоступна: не настроен Worker "
                             "(это ожидаемо, если вы не используете Cloudflare Worker)")
        report = self._capture(
            "ws_worker_check", "ws_worker_check",
            wait_markers=["DNS:", "WebSocket WSS", "WebSocket WS", "— Напрямую",
                          "— Через встроенный ByeDPI", "Закрыть"],
            timeout_s=timeout_s, screenshot_dir=screenshot_dir)
        self.dismiss()
        return report

    def ws_route_test(self, screenshot_dir=None, timeout_s: float = 90.0) -> AppReport:
        """Отчёт «Просмотр отчёта и причин» — что ядро думает о последнем запуске."""
        self.nav.open_ws_proxy()
        return self._capture(
            "ws_report", "ws_diag_report",
            wait_markers=["Скопировать отчёт", "Copy Report", "Закрыть", "Close"],
            timeout_s=timeout_s, screenshot_dir=screenshot_dir)

    def byedpi_test_strategy(self, screenshot_dir=None, timeout_s: float = 120.0) -> AppReport:
        """«Проверить стратегию» в экране ByeDPI — живой тест текущего пресета."""
        self.nav.open_byedpi()
        report = self._capture(
            "byedpi_test_strategy", "byedpi_test_strategy",
            wait_markers=["✓", "✗", "мс", "ms", "Проверить стратегию", "Test Strategy"],
            timeout_s=timeout_s, screenshot_dir=screenshot_dir)
        return report

    def byedpi_autopick(self, screenshot_dir=None, timeout_s: float = 600.0) -> AppReport:
        """«Автоподбор» внутри приложения — собственный перебор его 16 пресетов."""
        self.nav.open_byedpi()
        report = self._capture(
            "byedpi_autopick", "byedpi_autopick",
            wait_markers=["Автоподбор", "Auto-Pick", "Автоподбор завершён", "✓"],
            timeout_s=timeout_s, screenshot_dir=screenshot_dir)
        return report

    def save_error_log(self) -> AppReport:
        """«Сохранить лог в файл (.txt)» — открывает системный лист «Поделиться».

        Файл лежит в приватной папке приложения; мы не пытаемся его достать (root нет).
        Вместо этого фиксируем сам факт и тексты экрана, чтобы было видно, что кнопка работает.
        """
        self.nav.open_ws_proxy()
        el = self.sel.element("ws_diag_save")
        node = self.ui.find_scroll(el.texts, max_scrolls=6)
        if node is None:
            raise StepFailed("Кнопка сохранения лога не найдена")
        self.ui.tap_node(node, settle=2.0)
        tree = self.ui.dump(retries=2)
        report = AppReport(name="ws_save_log", texts=tree.texts(),
                           screenshot="", at_utc=datetime.now(timezone.utc).strftime(
                               "%Y-%m-%dT%H:%M:%SZ"))
        self.ui.back(times=1, settle=1.0)
        self.reports.append(report)
        return report

    # ------------------------------------------------------------------
    def merged_stage_results(self) -> list[StageResult]:
        """Все стадии из всех захваченных отчётов (для сводки и сравнения)."""
        out: list[StageResult] = []
        for report in self.reports:
            out.extend(extract_stages(report))
        return out

    def as_list(self) -> list[dict[str, Any]]:
        return [r.as_dict() for r in self.reports]


def wait_until(predicate: Callable[[], bool], timeout_s: float, poll_s: float = 1.5,
               log=None, what: str = "") -> bool:
    """Универсальное ожидание с логом (используется в UI-сценариях)."""
    deadline = time.monotonic() + timeout_s
    while time.monotonic() < deadline:
        try:
            if predicate():
                return True
        except Exception as e:  # noqa: BLE001
            if log:
                log.debug(f"ожидание «{what}»: {e}")
        time.sleep(poll_s)
    if log:
        log.warn(f"Не дождались: {what or 'условие'} за {timeout_s:.0f} с")
    return False
