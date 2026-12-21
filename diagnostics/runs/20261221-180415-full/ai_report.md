# Отчёт диагностики iOSgram (для ИИ-разработчика)

Запуск: `20261221-180415-full` | режим: `full` | инструмент v1.0.0 | цель: 34.7 (build 7430), commit 3c5396e

## Как читать
- Статусы: **CONFIRMED** - наблюдалось в данных; **HYPOTHESIS** - вывод по косвенным признакам, нужна проверка; **NOT_MEASURED** - не измерялось (причина в тексте); **NOT_REPRODUCED** - в этом прогоне не воспроизвелось.
- «Разработано / проверено разработчиком / выполнено на устройстве»: все пробы ниже ВЫПОЛНЕНЫ на устройстве владельца, если не указано иное.
- Точка наблюдения: пробы без `via=` идут **с ПК** (не Private DNS телефона). Пробы `via_app_ws_proxy` и `via_byedpi` идут через ЛОКАЛЬНЫЕ порты приложения (adb forward) и проверяют реальное прохождение через встроенные механизмы, но «входом» служит ПК, а не Telegram-клиент.
- Сырые данные: `timeline.jsonl` (все события, epoch), `logs/`, `snapshots/`, `scenarios/`, `network/`, `performance/`.

## 1. Среда
- Устройство: samsung SM-A556E, Android 17 (SDK 37), build CP2A.260605.016.A556EXXUIEZJ1
- Пакет: `org.telegram.messenger.iosui` (установлен: True), ADB: Android Debug Bridge version 1.0.41, транспорт: usb
- Разница часов ПК/телефона: -1.62 с
- Private DNS до: `{'mode': 'hostname', 'specifier': 'free.pereval.top'}` -> после: `None` -> **не проверен**

## 2. Выводы (по важности)

### [F-RESTART] HIGH - Процесс приложения завершался без команды инструмента (краш/убит системой)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "events": [
  {
   "t": 1797866895.738,
   "iso": "2026-12-21T18:28:15",
   "kind": "pid_changed",
   "scenario": "S12",
   "old": 28956,
   "new": null,
   "note": "процесс приложения перезапущен/завершён"
  },
  {
   "t": 1797867453.253,
   "iso": "2026-12-21T18:37:33",
   "kind": "pid_changed",
   "old": 25152,
   "new": null,
   "note": "процесс приложения перезапущен/завершён"
  }
 ],
 "see": "logs/logcat_errors.txt, timeline.jsonl"
}
```
- Как воспроизвести/перепроверить: смотри строки logcat за ±10 с от t

### [F-NET-FLAKY] MEDIUM - Нестабильные пробы (иногда проходят, иногда нет)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "https/https_web.telegram.org": {
  "ok": 19,
  "fail": 1,
  "fails": {
   "tls:reset": 1
  }
 },
 "via_app_ws_proxy/app_mtproto_dc2": {
  "ok": 14,
  "fail": 2,
  "fails": {
   "mtproto:closed_by_peer": 2
  }
 },
 "via_app_ws_proxy/app_mtproto_dc4": {
  "ok": 15,
  "fail": 1,
  "fails": {
   "mtproto:closed_by_peer": 1
  }
 }
}
```

### [F-CPU] MEDIUM - Высокая средняя нагрузка CPU процесса: 63.7% (от одного ядра)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "avg": 63.7,
 "max": 170.3,
 "samples": 578
}
```

### [F-KILLS] INFO - В системном логе есть записи об остановке/убийстве процесса приложения
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "lines": [
  "         1797866893.200  1256  1415 I ActivityManager: Killing 28956:org.telegram.messenger.iosui/u0a658 (adj 900): remove task",
  "         1797866978.307 29643 29643 I adbd    : adbd service requested 'shell,v2,raw:am force-stop org.telegram.messenger.iosui'",
  "         1797866978.389  1256  7675 I ActivityManager: Force stopping org.telegram.messenger.iosui appid=10658 user=0: from pid 19278",
  "         1797866978.397  1256  7675 I ActivityManager: Killing 17938:org.telegram.messenger.iosui/u0a658 (adj 0): stop org.telegram.messenger.iosui due to from pid 19278",
  "         1797867051.810 29643 29643 I adbd    : adbd service requested 'shell,v2,raw:am force-stop org.telegram.messenger.iosui'",
  "         1797867051.903  1256  5062 I ActivityManager: Force stopping org.telegram.messenger.iosui appid=10658 user=0: from pid 20455",
  "         1797867051.911  1256  5062 I ActivityManager: Killing 19439:org.telegram.messenger.iosui/u0a658 (adj 0): stop org.telegram.messenger.iosui due to from pid 20455",
  "         1797867060.018 29643 29643 I adbd    : adbd service requested 'shell,v2,raw:am force-stop org.telegram.messenger.iosui'"
 ],
 "file": "logs/logcat_errors.txt"
}
```

### [F-NET-STAGES] INFO - Пробы, не прошедшие ни разу (с указанием стадии)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "direct/dc1_tcp443": {
  "fails": {
   "tcp:timeout": 1
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
 },
 "direct/dc2_tcp443": {
  "fails": {
   "tcp:timeout": 20
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
 },
 "direct/dc3_tcp443": {
  "fails": {
   "tcp:timeout": 1
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
 },
 "direct/dc4_tcp443": {
  "fails": {
   "tcp:timeout": 20
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
 },
 "direct/dc5_tcp443": {
  "fails": {
   "tcp:timeout": 1
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
 },
 "ws/dc1_ws_pluto": {
  "fails": {
   "tcp:timeout": 1
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
 },
 "ws/dc1_ws_kws1": {
  "fails": {
   "tcp:timeout": 1
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
 },
 "ws/dc2_ws_venus": {
  "fails": {
   "mtproto:timeout": 20
  },
  "hint(гипотеза)": "Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake."
 },
 "ws/dc2_ws_kws2": {
  "fails": {
   "mtproto:timeout": 1
  },
  "hint(гипотеза)": "Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake."
 },
 "ws/dc3_ws_aurora": {
  "fails": {
   "tcp:timeout": 1
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
 },
 "ws/dc3_ws_kws3": {
  "fails": {
   "tcp:timeout": 1
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
 },
 "ws/dc4_ws_vesta": {
  "fails": {
   "mtproto:timeout": 20
  },
  "hint(гипотеза)": "Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake."
 },
 "ws/dc4_ws_kws4": {
  "fails": {
   "mtproto:timeout": 1
  },
  "hint(гипотеза)": "Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake."
 },
 "ws/dc5_ws_flora": {
  "fails": {
   "tcp:timeout": 1
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
 },
 "ws/dc5_ws_kws5": {
  "fails": {
   "tcp:timeout": 1
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
 },
 "via_byedpi/byedpi_https_web.telegram.org": {
  "fails": {
   "socks5_connect:refused": 12
  },
  "hint(гипотеза)": null
 },
 "via_byedpi/byedpi_https_telegram.org": {
  "fails": {
   "socks5_connect:refused": 12
  },
  "hint(гипотеза)": null
 },
 "via_byedpi/byedpi_dc2_tcp": {
  "fails": {
   "socks5_connect:refused": 12
  },
  "hint(гипотеза)": null
 }
}
```

### [F-WS-EFFECT] INFO - Эффект WS-прокси: MTProto-handshake напрямую vs через локальный прокси приложения
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "baseline_direct_dc_tcp_ok": 0,
 "via_app_ws_proxy_ok": 2,
 "frontend": "mtproto/other",
 "note": "Если via_app_ws_proxy=None - не задан --mt-secret (для MTProto-фронтенда) или порт не найден."
}
```

### [F-ORDER] INFO - Влияние порядка включения WS-прокси и ByeDPI: различий в этом прогоне нет (не доказывает отсутствие проблемы - повтори)
- Статус: **NOT_REPRODUCED**
- Доказательства: ```json
{
 "WS_then_DPI": {
  "ports": {
   "all_listen_ports": [
    1080,
    1089
   ],
   "ws_proxy": 1080,
   "byedpi": 1089,
   "unattributed": []
  },
  "summary": {
   "direct_dc_tcp": {
    "ok": 0,
    "total": 2
   },
   "ws": {
    "ok": 0,
    "total": 2
   },
   "https": {
    "ok": 1,
    "total": 1
   },
   "via_app_ws_proxy": {
    "ok": 2,
    "total": 2
   },
   "via_byedpi": {
    "ok": 0,
    "total": 3
   },
   "failed_stages": [
    "byedpi_dc2_tcp:socks5_connect",
    "byedpi_https_telegram.org:socks5_connect",
    "byedpi_https_web.telegram.org:socks5_connect",
    "dc2_tcp443:tcp",
    "dc2_ws_venus:mtproto",
    "dc4_tcp443:tcp",
    "dc4_ws_vesta:mtproto"
   ]
  }
 },
 "DPI_then_WS": {
  "ports": {
   "all_listen_ports": [
    1080,
    1089
   ],
   "ws_proxy": 1080,
   "byedpi": 1089,
   "unattributed": []
  },
  "summary": {
   "direct_dc_tcp": {
    "ok": 0,
    "total": 2
   },
   "ws": {
    "ok": 0,
    "total": 2
   },
   "https": {
    "ok": 1,
    "total": 1
   },
   "via_app_ws_proxy": {
    "ok": 2,
    "total": 2
   },
   "via_byedpi": {
    "ok": 0,
    "total": 3
   },
   "failed_stages": [
    "byedpi_dc2_tcp:socks5_connect",
    "byedpi_https_telegram.org:socks5_connect",
    "byedpi_https_web.telegram.org:socks5_connect",
    "dc2_tcp443:tcp",
    "dc2_ws_venus:mtproto",
    "dc4_tcp443:tcp",
    "dc4_ws_vesta:mtproto"
   ]
  }
 },
 "result_diffs": {},
 "port_diffs(порт ByeDPI случаен, различие нормально)": {}
}
```
- Где смотреть в коде: IosgramWsProxy.notifyByeDpiPortChanged() - единственный канал передачи нового порта ByeDPI в Go-ядро (@worker_socks5); IosgramDpiBypass.java: ensureByeDpiPort() ~464 (порт выбирается случайно: pickFreeLoopbackPort), startByeDpiWithStrategy(); build_wsproxy.sh -> worker_port80_iosgram.go: iosgramWorkerSocks5Addr, iosgramWorkerSocksSticky, dialWorkerTLSWithBypass()
- Как воспроизвести/перепроверить: Повторить S04/S05 3 раза; смотреть logs/logcat_proxy.txt вокруг переключения: 'listening 127.0.0.1:', 'Worker TLS switched path', 'Policy changed'.

### [F-CHAIN] INFO - Реальная схема трафика (не по переключателям): все компоненты в ОДНОМ процессе; ByeDPI получает трафик только если Go-ядро открывает соединения на его SOCKS5-порт
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "pids_seen": [
  17938,
  19439,
  21208,
  28956
 ],
 "loopback_connections_into_byedpi": [
  {
   "snapshot": "S03_byedpi_only",
   "byedpi_port": 1089,
   "loopback_conns_to_byedpi_port": 0
  },
  {
   "snapshot": "probe:S03_byedpi_only",
   "byedpi_port": 1089,
   "loopback_conns_to_byedpi_port": 0
  },
  {
   "snapshot": "S04b_ws_then_byedpi_both",
   "byedpi_port": 1089,
   "loopback_conns_to_byedpi_port": 0
  },
  {
   "snapshot": "probe:S04b_ws_then_byedpi_both",
   "byedpi_port": 1089,
   "loopback_conns_to_byedpi_port": 0
  },
  {
   "snapshot": "S05a_byedpi_then_ws_dpi_up",
   "byedpi_port": 1089,
   "loopback_conns_to_byedpi_port": 0
  },
  {
   "snapshot": "probe:S05a_byedpi_then_ws_dpi_up",
   "byedpi_port": 1089,
   "loopback_conns_to_byedpi_port": 0
  },
  {
   "snapshot": "S05b_byedpi_then_ws_both",
   "byedpi_port": 1089,
   "loopback_conns_to_byedpi_port": 0
  },
  {
   "snapshot": "probe:S05b_byedpi_then_ws_both",
   "byedpi_port": 1089,
   "loopback_conns_to_byedpi_port": 0
  }
 ],
 "static_facts": "ByeDPI не стоит перед MTProto-потоком Telegram. Он используется (а) музыкой/веб-запросами IosgramHttp и (б) как SOCKS5-апстрим Go-ядра для маршрута Worker (@worker_socks5). См. docs/APP_ARCHITECTURE_FOR_AI.md"
}
```
- Где смотреть в коде: build_wsproxy.sh -> worker_port80_iosgram.go: iosgramWorkerSocks5Addr, iosgramWorkerSocksSticky, dialWorkerTLSWithBypass()

## 3. Матрица сценариев
| Сценарий | Статус | Порты (WS/ByeDPI) | Итог проб |
|---|---|---|---|
| NET_full_final | ok | 1080 / None | direct_dc_tcp 0/5; ws 0/10; https 3/3; via_app_ws_proxy 5/5 |
| S01_all_off | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S02_ws_only | ok | 1080 / None | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 2/2 |
| S03_byedpi_only | ok | None / 1089 | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_byedpi 0/3 |
| S04a_ws_then_byedpi_ws_up | ok | 1080 / None | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 2/2 |
| S04b_ws_then_byedpi_both | ok | 1080 / 1089 | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 2/2; via_byedpi 0/3 |
| S05a_byedpi_then_ws_dpi_up | ok | None / 1089 | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_byedpi 0/3 |
| S05b_byedpi_then_ws_both | ok | 1080 / 1089 | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 2/2; via_byedpi 0/3 |
| S06_simultaneous | ok | 1080 / 1089 | direct_dc_tcp 0/2; ws 0/2; https 0/1; via_app_ws_proxy 2/2; via_byedpi 0/3 |
| S07a_ws_off_dpi_on | ok | None / 1089 | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_byedpi 0/3 |
| S07b_dpi_off_ws_on | ok | 1080 / None | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 2/2 |
| S08a_ws_restart | ok | 1080 / 1089 | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 2/2; via_byedpi 0/3 |
| S08b_dpi_restart | ok | 1080 / 1089 | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 2/2; via_byedpi 0/3 |
| S09_both_restart | ok | 1080 / 1089 | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 2/2; via_byedpi 0/3 |
| S11a_before_background | ok | 1080 / 1089 | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 2/2; via_byedpi 0/3 |
| S11b_in_background | ok | 1080 / 1089 | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 0/2; via_byedpi 0/3 |
| S11c_after_return | ok | 1080 / 1089 | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 1/2; via_byedpi 0/3 |
| S12a_before_kill | ok | 1080 / None | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 2/2 |
| S12b_after_kill_recovery | ok | 1080 / None | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 2/2 |
| S13_after_restarts | ok | 1080 / None | direct_dc_tcp 0/2; ws 0/2; https 1/1; via_app_ws_proxy 2/2 |

## 4. Стадии соединений (агрегат по всем замерам)
| Группа | Проба | OK | FAIL | Где падает | Гипотеза |
|---|---|---|---|---|---|
| direct | dc1_tcp443 | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| direct | dc2_tcp443 | 0 | 20 | {'tcp:timeout': 20} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| direct | dc3_tcp443 | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| direct | dc4_tcp443 | 0 | 20 | {'tcp:timeout': 20} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| direct | dc5_tcp443 | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| https | https_t.me | 1 | 0 | - | - |
| https | https_telegram.org | 1 | 0 | - | - |
| https | https_web.telegram.org | 19 | 1 | {'tls:reset': 1} | TCP прошёл, RST сразу после ClientHello: типично для DPI, сбрасывающего по SNI. |
| via_app_ws_proxy | app_mtproto_dc1 | 1 | 0 | - | - |
| via_app_ws_proxy | app_mtproto_dc2 | 14 | 2 | {'mtproto:closed_by_peer': 2} | Сервер/прокси закрыл поток после первого пакета (неверный секрет, режим или маршрут не работает). |
| via_app_ws_proxy | app_mtproto_dc3 | 1 | 0 | - | - |
| via_app_ws_proxy | app_mtproto_dc4 | 15 | 1 | {'mtproto:closed_by_peer': 1} | Сервер/прокси закрыл поток после первого пакета (неверный секрет, режим или маршрут не работает). |
| via_app_ws_proxy | app_mtproto_dc5 | 1 | 0 | - | - |
| via_byedpi | byedpi_dc2_tcp | 0 | 12 | {'socks5_connect:refused': 12} | - |
| via_byedpi | byedpi_https_telegram.org | 0 | 12 | {'socks5_connect:refused': 12} | - |
| via_byedpi | byedpi_https_web.telegram.org | 0 | 12 | {'socks5_connect:refused': 12} | - |
| ws | dc1_ws_kws1 | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| ws | dc1_ws_pluto | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| ws | dc2_ws_kws2 | 0 | 1 | {'mtproto:timeout': 1} | Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake. |
| ws | dc2_ws_venus | 0 | 20 | {'mtproto:timeout': 20} | Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake. |
| ws | dc3_ws_aurora | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| ws | dc3_ws_kws3 | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| ws | dc4_ws_kws4 | 0 | 1 | {'mtproto:timeout': 1} | Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake. |
| ws | dc4_ws_vesta | 0 | 20 | {'mtproto:timeout': 20} | Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake. |
| ws | dc5_ws_flora | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| ws | dc5_ws_kws5 | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |

## 5. Производительность
Сэмплов: 596 (интервал ~3 с). Файл `performance/perf_samples.csv` (t, pid, cpu_pct, threads, rss_kb, pss_kb, temp_c, battery_pct).
- CPU %: avg 63.7, max 170.3, min 0.0 (n=578)
- RSS КБ: avg 421693.8, max 475016.0, min 202340.0 (n=587)
- PSS КБ: avg 390211.9, max 505641.0, min 297572.0 (n=584)
- потоки: avg 121.2, max 136.0, min 88.0 (n=587)
- темп. C: avg 30.1, max 30.6, min 29.8 (n=587)
- Стресс: PSS-наклон 274.4 КБ/цикл; PSS после trim 354933 КБ (база 352089). Метод: Тренд PSS по линейной регрессии на 10 циклах + падение PSS после am send-trim-memory. Один прогон - не доказательство утечки.

## 8. Не выполнено / ограничения
- (явных ограничений не зафиксировано)
- Не проверялось по построению: содержимое переписок/медиа; прохождение трафика Telegram-клиента (UI) - только косвенно через локальные порты; влияние VPN (системные VPN не включались).
- Подключение к GitHub: из среды разработки недоступно; результаты передаются архивом.

## 9. Маскирование
```json
{
 "enabled": true,
 "replacements": {
  "secret_kv": 99,
  "lan_ip": 2
 },
 "note": "Переписки и медиа не читаются. Публичные IP Telegram/Cloudflare сохранены намеренно - они нужны для анализа."
}
```