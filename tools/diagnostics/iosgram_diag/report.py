"""Итоговый отчёт на русском (ТЗ, раздел 23).

Собирает report.md, report.html, summary.json и папку recommendations/.

Принципы:
  * каждый вывод сопровождается ссылкой на файл-доказательство;
  * если данные не собирались — так и написано «не проверялось», без выдуманных чисел;
  * отдельно указано, какие тесты были автоматизированы, какие требовали человека,
    какие не выполнялись и почему;
  * отчёт не содержит личных данных (перед публикацией он ещё раз фильтруется).
"""

from __future__ import annotations

import html
import json
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from . import version as V

STATUS_LEGEND = (
    "**Обозначения статусов тестов:**\n"
    "- «выполнен» — сценарий реально запускался на устройстве, есть доказательства в файлах;\n"
    "- «частично» — выполнен, но часть проверок не удалась или данных не хватило;\n"
    "- «не выполнен» — запускался и завершился ошибкой (причина указана);\n"
    "- «пропущен» — не запускался: не было условия (например, нет perfetto) или это не нужно профилю;\n"
    "- «ожидает пользователя» — шаг спроектирован и готов, но требует действия человека "
    "на телефоне/ПК.\n"
)


def _load(path: Path, default: Any = None) -> Any:
    try:
        with open(path, "r", encoding="utf-8") as fh:
            return json.load(fh)
    except (OSError, json.JSONDecodeError):
        return default


def _fmt(value: Any, suffix: str = "") -> str:
    if value is None:
        return "—"
    if isinstance(value, float):
        return f"{value:.2f}{suffix}"
    return f"{value}{suffix}"


def _status_table(steps: list[Any]) -> list[str]:
    lines = ["| Шаг | Статус | Длительность | Что получилось |", "|---|---|---:|---|"]
    for s in steps:
        data = s.as_dict() if hasattr(s, "as_dict") else s
        detail = (data.get("detail") or data.get("error") or "").replace("|", "\\|")[:220]
        lines.append(f"| {data.get('title')} | {data.get('status')} | "
                     f"{data.get('duration_s')} с | {detail} |")
    return lines


def build_report(run_dir: Path, manifest: dict[str, Any], steps: list[Any],
                 artifacts: dict[str, Any] | None = None, settings=None) -> dict[str, Any]:
    run_dir = Path(run_dir)
    artifacts = artifacts or {}
    device = manifest.get("device", {}) or {}
    app = device.get("app", {}) or {}
    rel = manifest.get("release_under_test", {}) or {}
    comp = manifest.get("components", {}) or {}
    dns = manifest.get("private_dns", {}) or {}

    network = artifacts.get("network") or _load(run_dir / "network" / "stages.json", {}) or {}
    routes = artifacts.get("routes") or _load(run_dir / "proxy" / "routes.json", {}) or {}
    matrix = artifacts.get("matrix") or _load(run_dir / "proxy" / "interaction_matrix.json", {}) or {}
    byedpi_state = artifacts.get("byedpi") or _load(run_dir / "byedpi" / "state.json", {}) or {}
    autotune = artifacts.get("autotune") or _load(run_dir / "byedpi" / "autotune.json", {}) or {}
    perf = artifacts.get("performance") or _load(run_dir / "performance" / "series.json", {}) or {}
    battery = artifacts.get("battery") or _load(run_dir / "battery" / "series.json", {}) or {}
    functional = artifacts.get("functional") or _load(run_dir / "functional" / "report.json", {}) or {}
    stability = artifacts.get("stability") or _load(run_dir / "stability" / "incidents.json", {}) or {}
    stress = artifacts.get("stress") or _load(run_dir / "stress" / "report.json", {}) or {}
    restore = artifacts.get("restore") or _load(run_dir / "restore" / "restore_report.json", {}) or {}
    comparison = artifacts.get("comparison") or _load(run_dir / "analysis" / "comparison.json", {}) or {}
    perfetto_index = _load(run_dir / "traces" / "perfetto_index.json", {}) or {}
    github_sync = _load(run_dir / "runs_meta" / "github_sync.json", {}) or {}
    env = _load(run_dir / "runs_meta" / "environment.json", {}) or {}

    md: list[str] = []
    md.append(f"# Диагностический отчёт iOSGram — прогон {run_dir.name}")
    md.append("")
    md.append(f"Сформирован: {datetime.now(timezone.utc).strftime('%Y-%m-%d %H:%M UTC')} · "
              f"комплекс «{V.SUITE_NAME}» {V.SUITE_VERSION} ({V.SUITE_STAGE})")
    md.append("")
    md.append(STATUS_LEGEND)
    md.append("")

    # --- 1. Что исследовалось ------------------------------------------
    md.append("## 1. Исследованная версия и условия")
    md.append("")
    md.append("| Параметр | Значение |")
    md.append("|---|---|")
    md.append(f"| Приложение | iOSGram ({app.get('package', V.APP_PACKAGE)}) |")
    md.append(f"| Release | {rel.get('name', V.RELEASE_NAME)} |")
    md.append(f"| Тег | {rel.get('tag', V.RELEASE_TAG)} |")
    md.append(f"| Commit SHA | `{rel.get('commit', V.RELEASE_COMMIT)}` |")
    md.append(f"| Дата публикации | {rel.get('date_utc', V.RELEASE_DATE_UTC)} |")
    md.append(f"| Версия в приложении | {app.get('version_name', '—')} "
              f"({app.get('version_code', '—')}), targetSdk {app.get('target_sdk', '—')} |")
    md.append(f"| Устройство | {device.get('manufacturer', '—')} {device.get('model', '—')} |")
    md.append(f"| Android | {device.get('android_release', '—')} "
              f"(API {device.get('android_sdk', '—')}) |")
    md.append(f"| One UI | {device.get('oneui', '—')} |")
    md.append(f"| Сборка | {device.get('build_id', '—')} |")
    md.append(f"| ABI | {device.get('abi', '—')} |")
    md.append(f"| Private DNS (до) | режим `{dns.get('mode', '—')}`, сервер "
              f"`{dns.get('specifier') or '—'}`, отпечаток `{str(dns.get('fingerprint', ''))[:12]}…` |")
    ws_comp = comp.get("ws_proxy", {}) or {}
    bd_comp = comp.get("byedpi", {}) or {}
    md.append(f"| TG-WS Proxy | {ws_comp.get('upstream')} @ `{str(ws_comp.get('commit', ''))[:12]}` "
              f"({ws_comp.get('lib')}) |")
    md.append(f"| ByeDPI | {bd_comp.get('upstream')} @ `{str(bd_comp.get('commit', ''))[:12]}` — "
              f"{bd_comp.get('version')} |")
    md.append(f"| Профиль прогона | {manifest.get('profile')} |")
    md.append(f"| Среда | {((env.get('facts') or {}).get('platform') or '—')} |")
    md.append("")

    # --- 2. Статусы шагов ----------------------------------------------
    md.append("## 2. Что выполнено, а что нет")
    md.append("")
    md.extend(_status_table(steps))
    md.append("")
    skipped = [s.as_dict() if hasattr(s, "as_dict") else s for s in steps
               if (s.as_dict() if hasattr(s, "as_dict") else s).get("status")
               in ("пропущен", "ожидает пользователя")]
    if skipped:
        md.append("**Не выполнялось и почему:**")
        for s in skipped:
            md.append(f"- «{s.get('title')}»: {s.get('detail') or 'причина не указана'}")
        md.append("")

    # --- 3. Сетевые ограничения ----------------------------------------
    md.append("## 3. Сетевые ограничения по стадиям")
    md.append("")
    summary = network.get("summary", {}) or {}
    if summary:
        md.append("| Стадия | Проверок | Успешно | Ошибок | Медиана задержки | Коды ошибок |")
        md.append("|---|---:|---:|---:|---:|---|")
        for stage in ("dns", "tcp", "tls", "ws", "mtproto", "kernel", "route"):
            row = summary.get(stage)
            if not row:
                continue
            md.append(f"| {stage.upper()} | {row.get('checked')} | {row.get('ok')} | "
                      f"{row.get('failed')} | {_fmt(row.get('median_latency_ms'), ' мс')} | "
                      f"{', '.join(row.get('fail_codes') or []) or '—'} |")
        md.append("")
        md.append(f"**Первая сломанная стадия:** `{network.get('first_broken_stage', '—')}`")
        md.append("")
        if network.get("diagnosis_ru"):
            md.append(f"**Вывод:** {network['diagnosis_ru']}")
            md.append("")
        md.append("Доказательства: `network/stages.json`, `logs/logcat.txt`, "
                  "скриншоты в `screenshots/`.")
    else:
        md.append("_Сетевые стадии в этом прогоне не проверялись._")
    md.append("")

    # --- 4. Маршруты ---------------------------------------------------
    md.append("## 4. Маршруты TG-WS Proxy (реально проверенные)")
    md.append("")
    route_rows = routes.get("routes", []) or []
    if route_rows:
        md.append("| Маршрут | Вердикт | Трафик за окно | Стадии | Бэкенд (из журнала) |")
        md.append("|---|---|---|---|---|")
        for row in route_rows:
            traffic = row.get("traffic", {}) or {}
            total = (traffic.get("rx_bytes") or 0) + (traffic.get("tx_bytes") or 0)
            backend = (row.get("backend") or {}).get("actual_backend") or \
                      (row.get("backend") or {}).get("selected_backend") or "—"
            md.append(f"| {row.get('title')} (`{row.get('route')}`) | {row.get('verdict', '—')} | "
                      f"{total} Б | {row.get('ok_stages', '—')}/{row.get('total_stages', '—')} | "
                      f"{backend} |")
        md.append("")
        md.append("Вердикт маршрута ставится только при подтверждении трафика ядром "
                  "(сокеты + netstats) и встроенной проверкой приложения. "
                  "Просто включённый переключатель не считается доказательством.")
    else:
        md.append("_Маршруты в этом прогоне не проверялись._")
    md.append("")

    # --- 5. ByeDPI -----------------------------------------------------
    md.append("## 5. ByeDPI")
    md.append("")
    engine = byedpi_state.get("engine", {}) or {}
    st = byedpi_state.get("state", {}) or {}
    engine_name = " ".join(x for x in (engine.get("name", "ciadpi"),
                                       engine.get("version", "")) if x).strip()
    md.append(f"Движок: {engine_name or V.BYEDPI_VERSION_STRING}, "
              f"upstream `{engine.get('upstream', V.BYEDPI_UPSTREAM)}`, "
              f"коммит `{str(engine.get('commit', V.BYEDPI_UPSTREAM_COMMIT))[:12]}`. "
              f"Флаги, которые добавляет приложение: "
              f"{', '.join(engine.get('flags_added_by_app', []) or []) or '—'}.")
    md.append("")
    if st:
        md.append(f"Состояние на момент проверки: режим «{st.get('mode_title', '—')}», "
                  f"порт `{st.get('port', '—')}`, статус «{st.get('status_text', '—')}».")
        md.append("")
    evidence = byedpi_state.get("evidence_after_start", {}) or {}
    if evidence:
        md.append(f"Подтверждение запуска: слушатель в ядре — "
                  f"{'да' if evidence.get('kernel_listening') else 'нет'}, "
                  f"порт {evidence.get('port', '—')}, "
                  f"аргументы из журнала: `{(evidence.get('args_from_log') or '—')[:200]}`.")
        md.append("")
    builtin = byedpi_state.get("builtin_test", {}) or {}
    if builtin:
        md.append(f"Встроенный тест стратегии: строк получено {len(builtin.get('pairs', []))}, "
                  f"длительность {builtin.get('duration_s', '—')} с.")
        md.append("")
    if autotune:
        md.append("### Подбор стратегий")
        md.append("")
        profiles = autotune.get("profiles", {}) or {}
        md.append("| Профиль | Выбранная стратегия | Успех | Медиана | CPU (сред.) |")
        md.append("|---|---|---:|---:|---:|")
        for key, title in (("stability", "Стабильность"), ("speed", "Скорость"),
                           ("battery", "Экономия батареи"), ("balanced", "Сбалансированный")):
            block = profiles.get(key) or {}
            chosen = block.get("chosen") or {}
            metrics = block.get("metrics") or {}
            md.append(f"| {title} | {chosen.get('label', '—')} | "
                      f"{_fmt((metrics.get('success_rate') or 0) * 100, '%')} | "
                      f"{_fmt(metrics.get('median_latency_ms'), ' мс')} | "
                      f"{_fmt((metrics.get('cpu_pct') or {}).get('mean'), '%')} |")
        md.append("")
        md.append(f"Проверено кандидатов: "
                  f"{len(autotune.get('candidates', []) or [])}. "
                  f"Точные аргументы каждого кандидата — в `byedpi/autotune.json`.")
        md.append("")
        for limitation in autotune.get("limitations", []) or []:
            md.append(f"- {limitation}")
        md.append("")
    else:
        md.append("_Подбор стратегий в этом прогоне не выполнялся._")
        md.append("")

    # --- 6. Совместная работа ------------------------------------------
    md.append("## 6. Совместная работа TG-WS Proxy и ByeDPI")
    md.append("")
    if matrix:
        verdicts = matrix.get("verdicts", {}) or {}
        md.append("Сводка по сценариям: " + ", ".join(f"{k} — {v}" for k, v in verdicts.items()))
        md.append("")
        md.append("| Сценарий | Вердикт | Пояснение |")
        md.append("|---|---|---|")
        for scenario in matrix.get("scenarios", []) or []:
            md.append(f"| {scenario.get('title')} | {scenario.get('verdict')} | "
                      f"{(scenario.get('verdict_reason') or '').replace('|', '/')[:260]} |")
        md.append("")
        chain = matrix.get("chain_confirmed", []) or []
        md.append(f"**Цепочка «WS-прокси → ByeDPI» подтверждена в сценариях:** "
                  f"{', '.join(chain) if chain else 'ни в одном'}")
        md.append("")
        md.append("Как это установлено: проверялись сокеты ядра (`/proc/net/tcp`, uid "
                  "приложения) — наличие слушателей 127.0.0.1:1443 (WS-прокси) и "
                  "127.0.0.1:<порт ByeDPI>, соединений К порту ByeDPI и внешних соединений "
                  "наружу; плюс сообщения ядра WS-прокси (`via_byedpi=true`). "
                  "Одновременный запуск двух механизмов сам по себе доказательством не считается.")
        md.append("")
    else:
        md.append("_Матрица совместной работы в этом прогоне не выполнялась._")
    md.append("")

    # --- 7. Производительность -----------------------------------------
    md.append("## 7. Производительность")
    md.append("")
    if perf.get("series"):
        md.append("| Конфигурация | CPU сред. | CPU пик | PSS сред. | RSS сред. | Потоков |")
        md.append("|---|---:|---:|---:|---:|---:|")
        for label, block in perf["series"].items():
            summary_block = (block or {}).get("summary", {}) or {}
            cpu = summary_block.get("cpu_pct_exact") or summary_block.get("cpu_pct") or {}
            pss = summary_block.get("mem_pss_total") or {}
            rss = summary_block.get("rss_kb") or {}
            threads = summary_block.get("threads") or {}
            md.append(f"| {label} | {_fmt(cpu.get('mean'), '%')} | {_fmt(cpu.get('max'), '%')} | "
                      f"{_fmt(pss.get('mean'), ' КБ')} | {_fmt(rss.get('mean'), ' КБ')} | "
                      f"{_fmt(threads.get('mean'))} |")
        md.append("")
        trends = []
        for label, block in perf["series"].items():
            summary_block = (block or {}).get("summary", {}) or {}
            for key in ("mem_pss_total", "rss_kb"):
                tr = (summary_block.get(key) or {}).get("trend")
                if tr:
                    trends.append(f"- {label} / {key}: {tr.get('verdict')} "
                                  f"(Δ {tr.get('delta_pct')}%)")
        if trends:
            md.append("**Тренды памяти (внутри серии):**")
            md.extend(trends)
            md.append("")
        md.append("Метод: `/proc/<pid>/stat` и `dumpsys meminfo` — без root. "
                  "Один замер не доказывает утечку; поэтому смотрите тренд и повторяйте замеры.")
    else:
        md.append("_Замеры производительности в этом прогоне не выполнялись._")
    md.append("")

    if perfetto_index.get("traces"):
        md.append("### Трассы Perfetto")
        md.append("")
        md.append("| Трасса | Статус | Размер | Длительность | Файл |")
        md.append("|---|---|---:|---:|---|")
        for trace in perfetto_index["traces"]:
            md.append(f"| {trace.get('name')} | {'ок' if trace.get('ok') else 'неудача'} | "
                      f"{trace.get('size_bytes')} Б | {trace.get('duration_s')} с | "
                      f"`{Path(trace.get('local_path') or '').name}` |")
        md.append("")
    md.append("")

    # --- 8. Батарея ----------------------------------------------------
    md.append("## 8. Батарея, температура, сон")
    md.append("")
    if battery.get("series"):
        for label, block in battery["series"].items():
            sb = (block or {}).get("summary", {}) or {}
            level = sb.get("level") or {}
            temp = sb.get("temperature_c") or {}
            zones = sb.get("thermal_max_c") or {}
            level_text = (f"{level.get('start')}→{level.get('end')}%"
                          if level.get("start") is not None else "—")
            md.append(f"**{label}**: уровень {level_text}, "
                      f"температура макс. {_fmt(temp.get('max'), ' °C')}, "
                      f"максимум по зонам {_fmt(zones.get('max'), ' °C')}")
            stats = (block or {}).get("app_batterystats", {}) or {}
            est = (stats.get("estimated_power") or {}).get("total_mah")
            if est is not None:
                md.append(f"  - модельный расход по версии системы: {est} mAh")
            md.append("")
        md.append("Оценка «% в час» по короткому тесту недостоверна: уровень меняется шагом 1%. "
                  "Для сравнения используйте одинаковые по длительности прогоны и модельный "
                  "показатель batterystats.")
    else:
        md.append("_Замеры батареи в этом прогоне не выполнялись._")
    md.append("")

    # --- 9. Функциональность, UI, стабильность -------------------------
    md.append("## 9. Функциональные тесты, UI и стабильность")
    md.append("")
    if functional:
        md.append(f"Пройдено {functional.get('passed', 0)} из {functional.get('total', 0)} шагов.")
        md.append("")
        md.append("| Шаг | Результат | Детали |")
        md.append("|---|---|---|")
        for step in functional.get("steps", []) or []:
            md.append(f"| {step.get('name')} | {'✓' if step.get('ok') else '✗'} | "
                      f"{(step.get('detail') or '').replace('|', '/')[:220]} |")
        md.append("")
    else:
        md.append("_Функциональные тесты не выполнялись._")
    incidents = stability.get("incidents", []) or []
    if incidents:
        md.append("### Сбои, ANR и перезапуски")
        md.append("")
        md.append("| Тип | Время | Сценарий | Что произошло | Предполагаемая причина |")
        md.append("|---|---|---|---|---|")
        for inc in incidents[:25]:
            md.append(f"| {inc.get('kind')} | {inc.get('at_utc')} | {inc.get('scenario')} | "
                      f"{(inc.get('summary') or '').replace('|', '/')[:180]} | "
                      f"{inc.get('suspected_cause') or '—'} |")
        md.append("")
        md.append("Доказательства: `stability/incidents.json`, `logs/logcat.txt`, "
                  "скриншоты в `screenshots/`.")
    else:
        md.append("Записей о падениях и ANR за прогон не обнаружено (это утверждение "
                  "относится только к периоду прогона и к собираемым источникам).")
    md.append("")

    # --- 10. Стресс ----------------------------------------------------
    md.append("## 10. Нагрузочные тесты")
    md.append("")
    if stress:
        md.append(f"Циклов: {stress.get('total_cycles', 0)}, сбоев: "
                  f"{stress.get('failed_cycles', 0)}.")
        cleanup = stress.get("cleanup", {}) or {}
        md.append("")
        md.append(f"Очистка ресурсов после тестов: "
                  f"{'порты освобождены' if cleanup.get('ok') else cleanup.get('listening_after_stop')}")
        session = stress.get("long_session", {}) or {}
        if session:
            md.append(f"Длинная сессия: {session.get('samples', 0)} замеров, "
                      f"PID: {session.get('pids_seen')} — {session.get('note', '')}")
        md.append("")
    else:
        md.append("_Стресс-тесты не выполнялись._")
    md.append("")

    # --- 11. Лучшие конфигурации ---------------------------------------
    md.append("## 11. Лучшие найденные конфигурации")
    md.append("")
    if autotune.get("profiles"):
        profiles = autotune["profiles"]
        for key, title in (("stability", "Максимальная стабильность"),
                           ("speed", "Максимальная скорость"),
                           ("battery", "Минимальный расход"),
                           ("balanced", "Сбалансированный режим")):
            block = profiles.get(key) or {}
            chosen = block.get("chosen") or {}
            if not chosen:
                md.append(f"- **{title}**: не определён ({block.get('reason', 'нет данных')})")
                continue
            md.append(f"- **{title}**: {chosen.get('label')} — "
                      f"`{chosen.get('args', '')[:160]}` "
                      f"({block.get('reason', '')})")
        md.append("")
        md.append("Условия: сеть и время указаны в `byedpi/autotune.json` → `environment`. "
                  "Эти профили НЕ универсальны: при смене оператора или точки доступа "
                  "подбор нужно повторить.")
    else:
        md.append("_Профили не определялись: подбор стратегий не выполнялся._")
    md.append("")

    # --- 12. Восстановление и приватность ------------------------------
    md.append("## 12. Восстановление исходного состояния и Private DNS")
    md.append("")
    if restore:
        md.append(f"Результат восстановления: "
                  f"{'успешно' if restore.get('success') else 'требуется внимание'}")
        md.append("")
        md.append(f"- Private DNS не изменён: "
                  f"{'да' if restore.get('private_dns_ok') else 'НЕТ (см. ниже)'}")
        diffs = restore.get("private_dns_diff", []) or []
        for diff in diffs:
            md.append(f"  - {diff.get('key')}: «{diff.get('before')}» → «{diff.get('after')}»")
        control = restore.get("control_diff", []) or []
        if control:
            md.append("- Изменения контрольных настроек: " +
                      ", ".join(f"{c['key']} {c['before']}→{c['after']}" for c in control))
        leftovers = restore.get("leftovers", {}) or {}
        if leftovers:
            md.append(f"- Остатки: {leftovers}")
        md.append("")
        md.append("Подробности по каждому шагу: `restore/restore_report.md`.")
    else:
        md.append("_Шаг восстановления в этом прогоне не выполнялся (проверьте профиль)._")
    md.append("")

    # --- 13. Сравнение --------------------------------------------------
    md.append("## 13. Сравнение с прошлыми прогонами")
    md.append("")
    if comparison.get("vs_previous"):
        block = comparison["vs_previous"]
        md.append(f"Сравнение с `{block.get('old_run')}`: та же сеть — "
                  f"{'да' if block.get('same_network') else 'нет'}, "
                  f"то же устройство — {'да' if block.get('same_device') else 'нет'}.")
        md.append("")
        if block.get("metrics"):
            md.append("| Метрика | Было | Стало | Δ | Δ% |")
            md.append("|---|---:|---:|---:|---:|")
            for key, values in block["metrics"].items():
                md.append(f"| {key} | {values.get('before')} | {values.get('after')} | "
                          f"{values.get('delta')} | {values.get('pct')} |")
            md.append("")
        md.append("Полная таблица: `analysis/comparison.md`.")
    else:
        md.append("_Предыдущих прогонов с данными нет — это первый прогон._")
    md.append("")

    # --- 14. GitHub -----------------------------------------------------
    md.append("## 14. Публикация результатов")
    md.append("")
    if github_sync:
        md.append(f"- Репозиторий: `{github_sync.get('repository')}` "
                  f"(ветка `{github_sync.get('branch')}`)")
        md.append(f"- Приватность подтверждена: "
                  f"{'да' if github_sync.get('private') else 'нет/неизвестно'}")
        md.append(f"- Commit: `{str(github_sync.get('commit_sha', ''))[:12]}`")
        md.append(f"- Проверено файлов на стороне GitHub: {github_sync.get('verified_files')}")
        redaction = github_sync.get("redaction", {}) or {}
        counts = redaction.get("counts", {}) or {}
        if counts:
            md.append("- Фильтрация перед публикацией (сколько замен): " +
                      ", ".join(f"{k}: {v}" for k, v in sorted(counts.items())))
        if github_sync.get("failed_files"):
            md.append(f"- Не подтверждены: {', '.join(github_sync['failed_files'][:8])}")
        md.append("")
        md.append("Локальные оригиналы не удалялись.")
    else:
        md.append("_Публикация не выполнялась (выключена в настройках или прогон локальный)._")
    md.append("")

    # --- 15. Ограничения и рекомендации --------------------------------
    md.append("## 15. Ограничения этого прогона и рекомендации")
    md.append("")
    limitations = [
        "Все измерения относятся к конкретной сети, устройству и версии приложения.",
        "Встроенная диагностика приложения используется как источник стадий TLS/WS/MTProto: "
        "на release-сборке без root нет другого способа сделать настоящий TLS-обход из shell.",
        "Приложение не debuggable — файлы настроек не читаются напрямую; состояние снимается "
        "через интерфейс, журналы и таблицы сокетов ядра.",
        "Оценка батареи на коротком отрезке времени грубая (шаг 1% и модельный расчёт системы).",
        "Отчёт не заменяет собой ручную проверку «на глаз»: часть UI-проверок зависит от "
        "актуальности карты селекторов.",
    ]
    for limitation in limitations:
        md.append(f"- {limitation}")
    md.append("")
    merged_artifacts = {
        "network": network, "routes": routes, "matrix": matrix, "byedpi": byedpi_state,
        "autotune": autotune, "performance": perf, "battery": battery,
        "functional": functional, "stability": stability, "stress": stress,
        "restore": restore, "comparison": comparison,
    }
    recs = _recommendations(merged_artifacts)
    if recs:
        md.append("### Рекомендации")
        for rec in recs:
            md.append(f"- {rec}")
        md.append("")
    md.append("### Файлы-доказательства")
    md.append("")
    for rel_path in ("manifest.json", "summary.json", "metrics/metrics.csv",
                     "network/stages.json", "proxy/routes.json",
                     "proxy/interaction_matrix.json", "byedpi/autotune.json",
                     "performance/series.json", "battery/series.json",
                     "functional/report.json", "stability/incidents.json",
                     "stress/report.json", "restore/restore_report.md",
                     "analysis/comparison.md", "logs/logcat.txt"):
        if (run_dir / rel_path).exists():
            md.append(f"- `{rel_path}`")
    md.append("")

    report_md = "\n".join(md) + "\n"
    (run_dir / "report.md").write_text(report_md, encoding="utf-8")
    (run_dir / "report.html").write_text(_html_report(report_md), encoding="utf-8")

    summary = {
        "run_id": run_dir.name,
        "generated_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "app_version": app.get("version_name"),
        "release_tag": rel.get("tag"),
        "release_commit": rel.get("commit"),
        "device": f"{device.get('manufacturer')} {device.get('model')}".strip(),
        "android": device.get("android_release"),
        "oneui": device.get("oneui"),
        "first_broken_stage": network.get("first_broken_stage"),
        "routes": {r.get("route"): r.get("verdict") for r in route_rows},
        "interaction_verdicts": (matrix or {}).get("verdicts", {}),
        "byedpi_best": (((autotune or {}).get("profiles") or {}).get("balanced") or {}).get("chosen"),
        "functional": {"passed": functional.get("passed"), "total": functional.get("total")},
        "stability_incidents": len(incidents),
        "stress_failed_cycles": stress.get("failed_cycles"),
        "private_dns_unchanged": restore.get("private_dns_ok"),
        "restore_success": restore.get("success"),
        "github": {"repo": github_sync.get("repository"),
                   "commit": github_sync.get("commit_sha"),
                   "published": github_sync.get("published")},
        "recommendations": recs,
    }
    (run_dir / "summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2),
                                          encoding="utf-8")
    rec_dir = run_dir / "recommendations"
    rec_dir.mkdir(parents=True, exist_ok=True)
    (rec_dir / "recommendations.md").write_text(
        "# Рекомендации\n\n" + "\n".join(f"- {r}" for r in recs) + "\n", encoding="utf-8")
    return {"files": ["report.md", "report.html", "summary.json",
                      "recommendations/recommendations.md"],
            "summary": summary, "recommendations": recs}


def _recommendations(artifacts: dict[str, Any]) -> list[str]:
    recs: list[str] = []
    network = artifacts.get("network") or {}
    first_broken = network.get("first_broken_stage")
    if first_broken == "tls":
        recs.append("TLS рвётся: начните с ByeDPI-пресетов с разбиением SNI "
                    "(«Better-ByeDPI (строгий ТСПУ)», «Disorder SNI + TLS (быстрый)»), "
                    "затем подберите автоподбором.")
    elif first_broken == "tcp":
        recs.append("TCP не устанавливается: смена стратегии ByeDPI тут не поможет — "
                    "нужен маршрут через Cloudflare Worker/WARP, либо другая сеть.")
    elif first_broken == "dns":
        recs.append("Проблема на уровне DNS: проверьте свой DoT-сервер в Private DNS "
                    "(менять его комплекс не будет). Обход через Worker с явным "
                    "Cloudflare IP в приложении может помочь.")
    elif first_broken == "ws":
        recs.append("WebSocket-апгрейд не проходит: попробуйте «CF без TLS (порт 80)» "
                    "или смену протокола Worker (WebSocket /apiws ↔ Chunk Relay).")
    matrix = artifacts.get("matrix") or {}
    if matrix.get("chain_confirmed"):
        recs.append("Цепочка «WS-прокси → ByeDPI» подтверждена: можно использовать "
                    "маршрут через Worker с включённым «Worker через встроенный ByeDPI» "
                    "как штатную комбинацию.")
    elif matrix:
        recs.append("Цепочка «WS-прокси → ByeDPI» не подтверждена: вероятно, маршрут не "
                    "использует Worker. Проверьте, что маршрут = «Сначала CF Worker» и "
                    "включено «Worker через встроенный ByeDPI».")
    autotune = artifacts.get("autotune") or {}
    best = ((autotune.get("profiles") or {}).get("balanced") or {}).get("chosen")
    if best:
        recs.append(f"Лучшая сбалансированная стратегия по итогам подбора: "
                    f"{best.get('label')} — повторите прогон, чтобы подтвердить.")
    stress = artifacts.get("stress") or {}
    if stress.get("failed_cycles"):
        recs.append("В стресс-тесте были сбои циклов: смотрите `stress/report.json`, "
                    "это указывает на нестабильность переключения механизмов.")
    restore = artifacts.get("restore") or {}
    if restore and not restore.get("success"):
        recs.append("Восстановление завершилось с замечаниями — проверьте "
                    "`restore/restore_report.md` и верните настройки вручную.")
    if not recs:
        recs.append("Явных проблем не выявлено; для уверенных выводов повторите прогон "
                    "2–3 раза в одинаковых условиях.")
    return recs


def _html_report(markdown_text: str) -> str:
    """Простой HTML без зависимостей: заголовки, таблицы, списки, код."""
    lines = markdown_text.splitlines()
    out: list[str] = [
        "<!DOCTYPE html><html lang='ru'><head><meta charset='utf-8'>",
        "<title>Диагностический отчёт iOSGram</title>",
        "<style>body{font-family:system-ui,Segoe UI,Arial,sans-serif;max-width:1100px;"
        "margin:32px auto;padding:0 16px;line-height:1.5;color:#1b1b1f}"
        "table{border-collapse:collapse;margin:12px 0;width:100%;font-size:14px}"
        "th,td{border:1px solid #d7d7db;padding:6px 8px;text-align:left;vertical-align:top}"
        "th{background:#f3f3f5}code{background:#f3f3f5;padding:1px 4px;border-radius:4px}"
        "h1,h2,h3{line-height:1.25}li{margin:2px 0}</style></head><body>",
    ]
    in_table = False
    in_list = False
    for raw in lines:
        line = raw.rstrip()
        if line.startswith("|"):
            cells = [c.strip() for c in line.strip("|").split("|")]
            if all(set(c) <= set("-: ") for c in cells):
                continue
            tag = "th" if not in_table else "td"
            if not in_table:
                out.append("<table>")
                in_table = True
            out.append("<tr>" + "".join(f"<{tag}>{_inline(c)}</{tag}>" for c in cells) + "</tr>")
            continue
        if in_table:
            out.append("</table>")
            in_table = False
        if line.startswith("- "):
            if not in_list:
                out.append("<ul>")
                in_list = True
            out.append(f"<li>{_inline(line[2:])}</li>")
            continue
        if in_list:
            out.append("</ul>")
            in_list = False
        if line.startswith("### "):
            out.append(f"<h3>{_inline(line[4:])}</h3>")
        elif line.startswith("## "):
            out.append(f"<h2>{_inline(line[3:])}</h2>")
        elif line.startswith("# "):
            out.append(f"<h1>{_inline(line[2:])}</h1>")
        elif not line:
            out.append("<p></p>")
        else:
            out.append(f"<p>{_inline(line)}</p>")
    if in_table:
        out.append("</table>")
    if in_list:
        out.append("</ul>")
    out.append("</body></html>")
    return "\n".join(out)


def _inline(text: str) -> str:
    import re

    escaped = html.escape(text)
    escaped = re.sub(r"`([^`]+)`", r"<code>\1</code>", escaped)
    escaped = re.sub(r"\*\*([^*]+)\*\*", r"<b>\1</b>", escaped)
    return escaped
