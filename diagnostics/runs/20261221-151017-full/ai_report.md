# Отчёт диагностики iOSgram (для ИИ-разработчика)

Запуск: `20261221-151017-full` | режим: `full` | инструмент v1.0.0 | цель: 34.7 (build 7430), commit 3c5396e

## Как читать
- Статусы: **CONFIRMED** - наблюдалось в данных; **HYPOTHESIS** - вывод по косвенным признакам, нужна проверка; **NOT_MEASURED** - не измерялось (причина в тексте); **NOT_REPRODUCED** - в этом прогоне не воспроизвелось.
- «Разработано / проверено разработчиком / выполнено на устройстве»: все пробы ниже ВЫПОЛНЕНЫ на устройстве владельца, если не указано иное.
- Точка наблюдения: пробы без `via=` идут **с ПК** (не Private DNS телефона). Пробы `via_app_ws_proxy` и `via_byedpi` идут через ЛОКАЛЬНЫЕ порты приложения (adb forward) и проверяют реальное прохождение через встроенные механизмы, но «входом» служит ПК, а не Telegram-клиент.
- Сырые данные: `timeline.jsonl` (все события, epoch), `logs/`, `snapshots/`, `scenarios/`, `network/`, `performance/`.

## 1. Среда
- Устройство: samsung SM-A556E, Android 17 (SDK 37), build CP2A.260605.016.A556EXXUIEZJ1
- Пакет: `org.telegram.messenger.iosui` (установлен: True), ADB: Android Debug Bridge version 1.0.41, транспорт: usb
- Разница часов ПК/телефона: -1.38 с
- Private DNS до: `{'mode': 'hostname', 'specifier': 'free.pereval.top'}` -> после: `None` -> **не проверен**

## 2. Выводы (по важности)

### [F-RESTART] HIGH - Процесс приложения завершался без команды инструмента (краш/убит системой)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "events": [
  {
   "t": 1797856818.182,
   "iso": "2026-12-21T15:40:18",
   "kind": "pid_changed",
   "old": 3514,
   "new": null,
   "note": "процесс приложения перезапущен/завершён"
  },
  {
   "t": 1797857056.762,
   "iso": "2026-12-21T15:44:16",
   "kind": "pid_changed",
   "scenario": "STRESS",
   "old": 9010,
   "new": null,
   "note": "процесс приложения перезапущен/завершён"
  }
 ],
 "see": "logs/logcat_errors.txt, timeline.jsonl"
}
```
- Как воспроизвести/перепроверить: смотри строки logcat за ±10 с от t

### [F-ORDER] HIGH - Влияние порядка включения WS-прокси и ByeDPI: РАЗЛИЧИЕ НАБЛЮДАЕТСЯ
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "WS_then_DPI": {
  "ports": {
   "all_listen_ports": [],
   "ws_proxy": null,
   "byedpi": null,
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
   "via_app_ws_proxy": null,
   "via_byedpi": null,
   "failed_stages": [
    "dc2_tcp443:tcp",
    "dc2_ws_venus:tls",
    "dc4_tcp443:tcp",
    "dc4_ws_vesta:mtproto"
   ]
  }
 },
 "DPI_then_WS": {
  "ports": {
   "all_listen_ports": [],
   "ws_proxy": null,
   "byedpi": null,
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
   "via_app_ws_proxy": null,
   "via_byedpi": null,
   "failed_stages": [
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

### [F-RECOVERY] HIGH - После принудительного перезапуска локальный прокси не поднялся сам (3 из 3)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "restarts": [
  {
   "i": 1,
   "time_to_pid_s": 0.1,
   "time_to_listener_s": null
  },
  {
   "i": 2,
   "time_to_pid_s": 0.1,
   "time_to_listener_s": null
  },
  {
   "i": 3,
   "time_to_pid_s": null,
   "time_to_listener_s": null
  }
 ]
}
```
- Где смотреть в коде: IosgramWsProxy.java: start (nativeStart/nativeStartMt около стр. 1817), buildConfig() ~1445, port() 1174

### [F-RECOVERY-S12] HIGH - Нет автовосстановления после завершения процесса (S12)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "title": "Восстановление после завершения процесса",
 "status": "done",
 "before": {
  "pids": [
   12934
  ],
  "ws_port": null,
  "byedpi_port": null,
  "all_ports": [],
  "probe_summary": {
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
   "via_app_ws_proxy": null,
   "via_byedpi": null,
   "failed_stages": [
    "dc2_tcp443:tcp",
    "dc2_ws_venus:mtproto",
    "dc4_tcp443:tcp",
    "dc4_ws_vesta:mtproto"
   ]
  },
  "vpn_active": true,
  "conn_summary": {}
 },
 "time_to_pid_s": 0.2,
 "time_to_listener_s": null,
 "auto_recovered": false,
 "after": {
  "pids": [
   31286
  ],
  "ws_port": null,
  "byedpi_port": null,
  "all_ports": [],
  "probe_summary": {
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
   "via_app_ws_proxy": null,
   "via_byedpi": null,
   "failed_stages": [
    "dc2_tcp443:tcp",
    "dc2_ws_venus:mtproto",
    "dc4_tcp443:tcp",
    "dc4_ws_vesta:mtproto"
   ]
  },
  "vpn_active": true,
  "conn_summary": {}
 }
}
```

### [F-CPU] MEDIUM - Высокая средняя нагрузка CPU процесса: 71.3% (от одного ядра)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "avg": 71.3,
 "max": 151.5,
 "samples": 589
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
   "mtproto:timeout": 19,
   "tls:reset": 1
  },
  "hint(гипотеза)": "Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake."
 },
 "ws/dc2_ws_kws2": {
  "fails": {
   "tcp:timeout": 1
  },
  "hint(гипотеза)": "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса."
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
 }
}
```

### [F-WS-EFFECT] INFO - Эффект WS-прокси: MTProto-handshake напрямую vs через локальный прокси приложения
- Статус: **NOT_MEASURED**
- Доказательства: ```json
{
 "baseline_direct_dc_tcp_ok": 0,
 "via_app_ws_proxy_ok": null,
 "frontend": null,
 "note": "Если via_app_ws_proxy=None - не задан --mt-secret (для MTProto-фронтенда) или порт не найден."
}
```

### [F-CHAIN] INFO - Реальная схема трафика (не по переключателям): все компоненты в ОДНОМ процессе; ByeDPI получает трафик только если Go-ядро открывает соединения на его SOCKS5-порт
- Статус: **NOT_MEASURED**
- Доказательства: ```json
{
 "pids_seen": [
  3514,
  12934,
  31286
 ],
 "loopback_connections_into_byedpi": [],
 "static_facts": "ByeDPI не стоит перед MTProto-потоком Telegram. Он используется (а) музыкой/веб-запросами IosgramHttp и (б) как SOCKS5-апстрим Go-ядра для маршрута Worker (@worker_socks5). См. docs/APP_ARCHITECTURE_FOR_AI.md"
}
```
- Где смотреть в коде: build_wsproxy.sh -> worker_port80_iosgram.go: iosgramWorkerSocks5Addr, iosgramWorkerSocksSticky, dialWorkerTLSWithBypass()

### [F-VPN] INFO - Во время замеров был активен VPN-интерфейс (результаты не отражают режим без VPN)
- Статус: **CONFIRMED**
- Доказательства: ```json
{
 "scenarios": [
  "NET_full_final",
  "S01_all_off",
  "S02_ws_only",
  "S03_byedpi_only",
  "S04a_ws_then_byedpi_ws_up",
  "S04b_ws_then_byedpi_both",
  "S05a_byedpi_then_ws_dpi_up",
  "S05b_byedpi_then_ws_both",
  "S06_simultaneous",
  "S07a_ws_off_dpi_on",
  "S07b_dpi_off_ws_on",
  "S08a_ws_restart",
  "S08b_dpi_restart",
  "S09_both_restart",
  "S11a_before_background",
  "S11b_in_background",
  "S11c_after_return",
  "S12a_before_kill",
  "S12b_after_kill_recovery",
  "S13_after_restarts"
 ]
}
```

## 3. Матрица сценариев
| Сценарий | Статус | Порты (WS/ByeDPI) | Итог проб |
|---|---|---|---|
| NET_full_final | ok | None / None | direct_dc_tcp 0/5; ws 0/10; https 3/3 |
| S01_all_off | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S02_ws_only | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S03_byedpi_only | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S04a_ws_then_byedpi_ws_up | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S04b_ws_then_byedpi_both | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S05a_byedpi_then_ws_dpi_up | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S05b_byedpi_then_ws_both | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S06_simultaneous | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S07a_ws_off_dpi_on | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S07b_dpi_off_ws_on | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S08a_ws_restart | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S08b_dpi_restart | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S09_both_restart | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S11a_before_background | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S11b_in_background | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S11c_after_return | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S12a_before_kill | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S12b_after_kill_recovery | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |
| S13_after_restarts | ok | None / None | direct_dc_tcp 0/2; ws 0/2; https 1/1 |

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
| https | https_web.telegram.org | 20 | 0 | - | - |
| ws | dc1_ws_kws1 | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| ws | dc1_ws_pluto | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| ws | dc2_ws_kws2 | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| ws | dc2_ws_venus | 0 | 20 | {'mtproto:timeout': 19, 'tls:reset': 1} | Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake. |
| ws | dc3_ws_aurora | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| ws | dc3_ws_kws3 | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| ws | dc4_ws_kws4 | 0 | 1 | {'mtproto:timeout': 1} | Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake. |
| ws | dc4_ws_vesta | 0 | 20 | {'mtproto:timeout': 20} | Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake. |
| ws | dc5_ws_flora | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |
| ws | dc5_ws_kws5 | 0 | 1 | {'tcp:timeout': 1} | SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса. |

## 5. Производительность
Сэмплов: 626 (интервал ~3 с). Файл `performance/perf_samples.csv` (t, pid, cpu_pct, threads, rss_kb, pss_kb, temp_c, battery_pct).
- CPU %: avg 71.3, max 151.5, min 0.0 (n=589)
- RSS КБ: avg 485280.8, max 581408.0, min 189940.0 (n=597)
- PSS КБ: avg 457955.1, max 641990.0, min 296259.0 (n=597)
- потоки: avg 130.5, max 150.0, min 64.0 (n=597)
- темп. C: avg 29.5, max 30.5, min 28.2 (n=596)
- Стресс: PSS-наклон 86.4 КБ/цикл; PSS после trim 353828 КБ (база 342142). Метод: Тренд PSS по линейной регрессии на 10 циклах + падение PSS после am send-trim-memory. Один прогон - не доказательство утечки.

## 8. Не выполнено / ограничения
- (явных ограничений не зафиксировано)
- Не проверялось по построению: содержимое переписок/медиа; прохождение трафика Telegram-клиента (UI) - только косвенно через локальные порты; влияние VPN (системные VPN не включались).
- Подключение к GitHub: из среды разработки недоступно; результаты передаются архивом.

## 9. Маскирование
```json
{
 "enabled": true,
 "replacements": {
  "secret_kv": 86,
  "lan_ip": 1
 },
 "note": "Переписки и медиа не читаются. Публичные IP Telegram/Cloudflare сохранены намеренно - они нужны для анализа."
}
```