# Отчёт диагностики iOSgram (для ИИ-разработчика)

Запуск: `20261221-184101-sweep` | режим: `sweep` | инструмент v1.0.0 | цель: 34.7 (build 7430), commit 3c5396e

## Как читать
- Статусы: **CONFIRMED** - наблюдалось в данных; **HYPOTHESIS** - вывод по косвенным признакам, нужна проверка; **NOT_MEASURED** - не измерялось (причина в тексте); **NOT_REPRODUCED** - в этом прогоне не воспроизвелось.
- «Разработано / проверено разработчиком / выполнено на устройстве»: все пробы ниже ВЫПОЛНЕНЫ на устройстве владельца, если не указано иное.
- Точка наблюдения: пробы без `via=` идут **с ПК** (не Private DNS телефона). Пробы `via_app_ws_proxy` и `via_byedpi` идут через ЛОКАЛЬНЫЕ порты приложения (adb forward) и проверяют реальное прохождение через встроенные механизмы, но «входом» служит ПК, а не Telegram-клиент.
- Сырые данные: `timeline.jsonl` (все события, epoch), `logs/`, `snapshots/`, `scenarios/`, `network/`, `performance/`.

## 1. Среда
- Устройство: samsung SM-A556E, Android 17 (SDK 37), build CP2A.260605.016.A556EXXUIEZJ1
- Пакет: `org.telegram.messenger.iosui` (установлен: True), ADB: Android Debug Bridge version 1.0.41, транспорт: usb
- Разница часов ПК/телефона: -0.89 с
- Private DNS до: `{'mode': 'hostname', 'specifier': 'free.pereval.top'}` -> после: `{'mode': 'hostname', 'specifier': 'free.pereval.top'}` -> **НЕ ИЗМЕНИЛСЯ**

## 2. Выводы (по важности)

### [F-RESTART] HIGH - Процесс приложения завершался без команды инструмента (краш/убит системой)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "events": [
  {
   "t": 1797867683.04,
   "iso": "2026-12-21T18:41:23",
   "kind": "pid_changed",
   "scenario": "ROUTE_auto",
   "old": 25152,
   "new": null,
   "note": "процесс приложения перезапущен/завершён"
  },
  {
   "t": 1797868170.303,
   "iso": "2026-12-21T18:49:30",
   "kind": "pid_changed",
   "scenario": "ROUTE_cf_first",
   "old": 27613,
   "new": null,
   "note": "процесс приложения перезапущен/завершён"
  },
  {
   "t": 1797868219.041,
   "iso": "2026-12-21T18:50:19",
   "kind": "pid_changed",
   "scenario": "ROUTE_cf_first",
   "old": 27613,
   "new": null,
   "note": "процесс приложения перезапущен/завершён"
  },
  {
   "t": 1797868353.748,
   "iso": "2026-12-21T18:52:33",
   "kind": "pid_changed",
   "scenario": "ROUTE_cf_first",
   "old": 27613,
   "new": null,
   "note": "процесс приложения перезапущен/завершён"
  },
  {
   "t": 1797869270.294,
   "iso": "2026-12-21T19:07:50",
   "kind": "pid_changed",
   "scenario": "ROUTE_worker_only",
   "old": 27613,
   "new": null,
   "note": "процесс приложения перезапущен/завершён"
  }
 ],
 "see": "logs/logcat_errors.txt, timeline.jsonl"
}
```
- Как воспроизвести/перепроверить: смотри строки logcat за ±10 с от t

### [F-CPU] MEDIUM - Высокая средняя нагрузка CPU процесса: 32.6% (от одного ядра)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "avg": 32.6,
 "max": 127.7,
 "samples": 1189
}
```

### [F-KILLS] INFO - В системном логе есть записи об остановке/убийстве процесса приложения
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "lines": [
  "         1797867680.259  1256  1415 I ActivityManager: Killing 25152:org.telegram.messenger.iosui/u0a658 (adj 900): remove task"
 ],
 "file": "logs/logcat_errors.txt"
}
```

### [F-CHAIN] INFO - Реальная схема трафика (не по переключателям): все компоненты в ОДНОМ процессе; ByeDPI получает трафик только если Go-ядро открывает соединения на его SOCKS5-порт
- Статус: **NOT_MEASURED**
- Доказательства: ```json
{
 "pids_seen": [
  27613
 ],
 "loopback_connections_into_byedpi": [],
 "static_facts": "ByeDPI не стоит перед MTProto-потоком Telegram. Он используется (а) музыкой/веб-запросами IosgramHttp и (б) как SOCKS5-апстрим Go-ядра для маршрута Worker (@worker_socks5). См. docs/APP_ARCHITECTURE_FOR_AI.md"
}
```
- Где смотреть в коде: build_wsproxy.sh -> worker_port80_iosgram.go: iosgramWorkerSocks5Addr, iosgramWorkerSocksSticky, dialWorkerTLSWithBypass()

## 3. Матрица сценариев
| Сценарий | Статус | Порты (WS/ByeDPI) | Итог проб |
|---|---|---|---|

## 4. Стадии соединений (агрегат по всем замерам)
| Группа | Проба | OK | FAIL | Где падает | Гипотеза |
|---|---|---|---|---|---|

## 5. Производительность
Сэмплов: 1284 (интервал ~3 с). Файл `performance/perf_samples.csv` (t, pid, cpu_pct, threads, rss_kb, pss_kb, temp_c, battery_pct).
- CPU %: avg 32.6, max 127.7, min 0.0 (n=1189)
- RSS КБ: avg 465088.2, max 695856.0, min 246036.0 (n=1195)
- PSS КБ: avg 480250.9, max 639311.0, min 353214.0 (n=1193)
- потоки: avg 117.4, max 136.0, min 106.0 (n=1195)
- темп. C: avg 30.1, max 31.2, min 28.1 (n=1193)

## 5b. Перебор режимов маршрута WS-прокси (измерено через локальный прокси приложения)
| Режим | Применён по логу | Маршруты из лога | Успех | MTProto медиана, мс | CPU % ср. |
|---|---|---|---|---|---|
| auto | НЕТ (возможно, уже был выбран) | None | 6/6 | 603.3 | 71.7 |
| direct_with_fallback | НЕТ (возможно, уже был выбран) | None | 5/6 | 637.7 | 73.6 |
| cf_first | НЕТ (возможно, уже был выбран) | None | 2/2 | 435.7 | 73.7 |
| cf_only | НЕТ (возможно, уже был выбран) | None | 6/6 | 437.4 | 75.2 |
| direct_only | НЕТ (возможно, уже был выбран) | None | 0/6 | None | 72.9 |
| worker_first | НЕТ (возможно, уже был выбран) | None | 6/6 | 692.5 | 75.6 |
| worker_only | НЕТ (возможно, уже был выбран) | None | 4/4 | 741.4 | 73.1 |
| warp_first | НЕТ (возможно, уже был выбран) | None | не измерено (нужен секрет MTProto) | None | None |
| warp | НЕТ (возможно, уже был выбран) | None | 0/6 | None | 70.9 |

Рейтинг (успех, затем скорость): ```json
[
 {
  "mode": "cf_first",
  "title": "Сначала Cloudflare",
  "success": "2/2",
  "mtproto_ms_median": 435.7,
  "cpu_avg": 73.7,
  "temp_max": 30.9
 },
 {
  "mode": "cf_only",
  "title": "Только Cloudflare",
  "success": "6/6",
  "mtproto_ms_median": 437.4,
  "cpu_avg": 75.2,
  "temp_max": 31.0
 },
 {
  "mode": "auto",
  "title": "Авто",
  "success": "6/6",
  "mtproto_ms_median": 603.3,
  "cpu_avg": 71.7,
  "temp_max": 30.7
 },
 {
  "mode": "worker_first",
  "title": "Сначала CF Worker",
  "success": "6/6",
  "mtproto_ms_median": 692.5,
  "cpu_avg": 75.6,
  "temp_max": 31.2
 },
 {
  "mode": "worker_only",
  "title": "Только CF Worker",
  "success": "4/4",
  "mtproto_ms_median": 741.4,
  "cpu_avg": 73.1,
  "temp_max": 31.2
 },
 {
  "mode": "direct_with_fallback",
  "title": "WebSocket, затем запасные",
  "success": "5/6",
  "mtproto_ms_median": 637.7,
  "cpu_avg": 73.6,
  "temp_max": 30.7
 },
 {
  "mode": "direct_only",
  "title": "Только WebSocket",
  "success": "0/6",
  "mtproto_ms_median": null,
  "cpu_avg": 72.9,
  "temp_max": 31.1
 },
 {
  "mode": "warp",
  "title": "Только WARP (AmneziaWG)",
  "success": "0/6",
  "mtproto_ms_median": null,
  "cpu_avg": 70.9,
  "temp_max": 31.1
 }
]
```
Условия: сеть/время этого запуска; один прогон - не закономерность, лучшие режимы нужно перепроверить.

## 6. Подбор ByeDPI (ПК, оригинальный ciadpi)
База без ByeDPI: {'n': 9, 'success_rate': 1.0, 'tls_ms_median': 79.5, 'tls_ms_stdev': 328.6, 'fails': {}}
Профили: ```json
{
 "stability": {
  "id": "mts_fake_tls",
  "name": "МТС / YouTube 2026 (Fake TLS)",
  "args": "-o1 -r-5+se -a1 -At,r,s -d1 -n google.com -Qr -f-1 -r2 -a1 -An",
  "groups": 3,
  "n": 9,
  "success_rate": 1.0,
  "tls_ms_median": 140.9,
  "tls_ms_stdev": 15.8,
  "fails": {},
  "kbps": null,
  "proxy_cpu_s": null
 },
 "speed": {
  "id": "classic_t2_big4",
  "name": "Т2 / Мегафон / Билайн / МТС / Yota",
  "args": "-T 1 -s0 -o1 -d1 -r1+s -At,r,s -o1 -r-5+se -At,r,s -d1 -s1+s -r1+s -As",
  "groups": 4,
  "n": 9,
  "success_rate": 1.0,
  "tls_ms_median": 91.3,
  "tls_ms_stdev": 54.3,
  "fails": {},
  "kbps": null,
  "proxy_cpu_s": null
 },
 "battery_heuristic": {
  "id": "fake_sni_ttl5",
  "name": "Fake SNI google.com (TTL 5)",
  "args": "-n www.google.com -q1+s -O1 -s25+s -t5",
  "groups": 1,
  "n": 9,
  "success_rate": 1.0,
  "tls_ms_median": 219.2,
  "tls_ms_stdev": 167.9,
  "fails": {},
  "kbps": null,
  "proxy_cpu_s": null
 },
 "balanced": {
  "id": "classic_t2_big4",
  "name": "Т2 / Мегафон / Билайн / МТС / Yota",
  "args": "-T 1 -s0 -o1 -d1 -r1+s -At,r,s -o1 -r-5+se -At,r,s -d1 -s1+s -r1+s -As",
  "groups": 4,
  "n": 9,
  "success_rate": 1.0,
  "tls_ms_median": 91.3,
  "tls_ms_stdev": 54.3,
  "fails": {},
  "kbps": null,
  "proxy_cpu_s": null
 },
 "conditions": "baseline успех 100%; цели ['web.telegram.org', 'telegram.org', 't.me']; повторов 3; 2026-12-21 19:14",
 "disclaimer": "Профиль 'battery' на ПК - эвристика (CPU процесса ciadpi или число групп). Реальный расход батареи измеряется только на телефоне. Профили не универсальны для всех сетей.",
 "warning": "Без ByeDPI всё доступно с ПК - блокировка в момент проверки не воспроизведена, выбор профилей малоинформативен."
}
```

## 7. Проверка пресетов на телефоне (встроенный движок)
| Пресет | args подтверждён в логе | успех |
|---|---|---|
| universal_rf | False | None |
| classic_t2_big4 | False | None |
| byebyedpi_default | False | None |
| better_byedpi | False | None |
| rostelecom_end | None | skipped_by_user |
| rostelecom_oob25 | None | skipped_by_user |
| megafon_2026 | None | skipped_by_user |
| megafon_yota_sack | None | skipped_by_user |
| mts_fake_tls | None | skipped_by_user |
| ladder_aggressive | None | skipped_by_user |
| fake_sni_ttl5 | None | skipped_by_user |
| soundcloud_ttl7 | None | skipped_by_user |
| disorder3_split25 | None | skipped_by_user |
| oob_http_mix | None | skipped_by_user |
| tlsrec_auto_2026 | None | skipped_by_user |
| disorder_sni_fast | None | skipped_by_user |

## 8. Не выполнено / ограничения
- потеряна связь ADB на снимке 'probe:route_warp_first_1'
- потеряна связь ADB на снимке 'probe:route_warp_first_2'
- потеряна связь ADB на снимке 'probe:route_warp_first_3'
- Во время теста телефон был подключён к питанию/заряжался: данные по батарее и температуре недостоверны для сравнения (для замеров батареи отключи зарядку и USB)
- Не проверялось по построению: содержимое переписок/медиа; прохождение трафика Telegram-клиента (UI) - только косвенно через локальные порты; влияние VPN (системные VPN не включались).
- Подключение к GitHub: из среды разработки недоступно; результаты передаются архивом.

## 9. Маскирование
```json
{
 "enabled": true,
 "replacements": {
  "secret_kv": 9,
  "workers_dev": 132
 },
 "note": "Переписки и медиа не читаются. Публичные IP Telegram/Cloudflare сохранены намеренно - они нужны для анализа."
}
```