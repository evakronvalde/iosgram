# Отчёт диагностики iOSgram (для ИИ-разработчика)

Запуск: `20261221-200858-perf` | режим: `perf` | инструмент v1.0.0 | цель: 34.7 (build 7430), commit 3c5396e

## Как читать
- Статусы: **CONFIRMED** - наблюдалось в данных; **HYPOTHESIS** - вывод по косвенным признакам, нужна проверка; **NOT_MEASURED** - не измерялось (причина в тексте); **NOT_REPRODUCED** - в этом прогоне не воспроизвелось.
- «Разработано / проверено разработчиком / выполнено на устройстве»: все пробы ниже ВЫПОЛНЕНЫ на устройстве владельца, если не указано иное.
- Точка наблюдения: пробы без `via=` идут **с ПК** (не Private DNS телефона). Пробы `via_app_ws_proxy` и `via_byedpi` идут через ЛОКАЛЬНЫЕ порты приложения (adb forward) и проверяют реальное прохождение через встроенные механизмы, но «входом» служит ПК, а не Telegram-клиент.
- Сырые данные: `timeline.jsonl` (все события, epoch), `logs/`, `snapshots/`, `scenarios/`, `network/`, `performance/`.

## 1. Среда
- Устройство: samsung SM-A556E, Android 17 (SDK 37), build CP2A.260605.016.A556EXXUIEZJ1
- Пакет: `org.telegram.messenger.iosui` (установлен: True), ADB: Android Debug Bridge version 1.0.41, транспорт: usb
- Разница часов ПК/телефона: -1.63 с
- Private DNS до: `{'mode': 'hostname', 'specifier': 'free.pereval.top'}` -> после: `{'mode': 'hostname', 'specifier': 'free.pereval.top'}` -> **НЕ ИЗМЕНИЛСЯ**

## 2. Выводы (по важности)

### [F-RESTART] HIGH - Процесс приложения завершался без команды инструмента (краш/убит системой)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "events": [
  {
   "t": 1797873103.942,
   "iso": "2026-12-21T20:11:43",
   "kind": "pid_changed",
   "scenario": "STRESS",
   "old": 27613,
   "new": null,
   "note": "процесс приложения перезапущен/завершён"
  }
 ],
 "see": "logs/logcat_errors.txt, timeline.jsonl"
}
```
- Как воспроизвести/перепроверить: смотри строки logcat за ±10 с от t

### [F-CPU] MEDIUM - Высокая средняя нагрузка CPU процесса: 121.4% (от одного ядра)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "avg": 121.4,
 "max": 354.2,
 "samples": 57
}
```

### [F-KILLS] INFO - В системном логе есть записи об остановке/убийстве процесса приложения
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "lines": [
  "         1797873158.264  6580  6580 I adbd    : adbd service requested 'shell,v2,raw:am force-stop org.telegram.messenger.iosui'",
  "         1797873158.343  1256 10892 I ActivityManager: Force stopping org.telegram.messenger.iosui appid=10658 user=0: from pid 9852",
  "         1797873158.346  1256 10892 I ActivityManager: Killing 27613:org.telegram.messenger.iosui/u0a658 (adj 0): stop org.telegram.messenger.iosui due to from pid 9852",
  "         1797873166.465  6580  6580 I adbd    : adbd service requested 'shell,v2,raw:am force-stop org.telegram.messenger.iosui'",
  "         1797873166.555  1256  5252 I ActivityManager: Force stopping org.telegram.messenger.iosui appid=10658 user=0: from pid 10312",
  "         1797873166.557  1256  5252 I ActivityManager: Killing 9988:org.telegram.messenger.iosui/u0a658 (adj 0): stop org.telegram.messenger.iosui due to from pid 10312",
  "         1797873174.701  6580  6580 I adbd    : adbd service requested 'shell,v2,raw:am force-stop org.telegram.messenger.iosui'",
  "         1797873174.780  1256  1282 I ActivityManager: Force stopping org.telegram.messenger.iosui appid=10658 user=0: from pid 10706"
 ],
 "file": "logs/logcat_errors.txt"
}
```

### [F-NET-STAGES] INFO - Пробы, не прошедшие ни разу (с указанием стадии)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "direct/dc2_tcp443": {
  "fails": {
   "tcp:timeout": 1
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
 },
 "direct/dc4_tcp443": {
  "fails": {
   "tcp:timeout": 1
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
 },
 "ws/dc2_ws_venus": {
  "fails": {
   "mtproto:timeout": 1
  },
  "hint(гипотеза)": "Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake."
 },
 "ws/dc4_ws_vesta": {
  "fails": {
   "mtproto:timeout": 1
  },
  "hint(гипотеза)": "Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake."
 }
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
| NET_after_perf | ok | 1080 / None | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 2/2 |

## 4. Стадии соединений (агрегат по всем замерам)
| Группа | Проба | OK | FAIL | Где падает | Гипотеза |
|---|---|---|---|---|---|
| direct | dc2_tcp443 | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| direct | dc4_tcp443 | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| https | https_web.telegram.org | 1 | 0 | - | - |
| via_app_ws_proxy | app_mtproto_dc2 | 1 | 0 | - | - |
| via_app_ws_proxy | app_mtproto_dc4 | 1 | 0 | - | - |
| ws | dc2_ws_venus | 0 | 1 | {'mtproto:timeout': 1} | Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake. |
| ws | dc4_ws_vesta | 0 | 1 | {'mtproto:timeout': 1} | Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake. |

## 5. Производительность
Сэмплов: 67 (интервал ~3 с). Файл `performance/perf_samples.csv` (t, pid, cpu_pct, threads, rss_kb, pss_kb, temp_c, battery_pct).
- CPU %: avg 121.4, max 354.2, min 11.9 (n=57)
- RSS КБ: avg 610210.1, max 714256.0, min 337616.0 (n=62)
- PSS КБ: avg 628451.0, max 791104.0, min 360995.0 (n=62)
- потоки: avg 147.9, max 159.0, min 100.0 (n=62)
- темп. C: avg 30.9, max 31.2, min 30.7 (n=62)
- Стресс: PSS-наклон -1773.3 КБ/цикл; PSS после trim 563210 КБ (база 681607). Метод: Тренд PSS по линейной регрессии на 9 циклах + падение PSS после am send-trim-memory. Один прогон - не доказательство утечки.

## 8. Не выполнено / ограничения
- (явных ограничений не зафиксировано)
- Не проверялось по построению: содержимое переписок/медиа; прохождение трафика Telegram-клиента (UI) - только косвенно через локальные порты; влияние VPN (системные VPN не включались).
- Подключение к GitHub: из среды разработки недоступно; результаты передаются архивом.

## 9. Маскирование
```json
{
 "enabled": true,
 "replacements": {
  "secret_kv": 43,
  "workers_dev": 6
 },
 "note": "Переписки и медиа не читаются. Публичные IP Telegram/Cloudflare сохранены намеренно - они нужны для анализа."
}
```