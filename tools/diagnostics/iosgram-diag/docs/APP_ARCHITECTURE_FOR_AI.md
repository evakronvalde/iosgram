# Архитектура iOSgram 34.7 в части сети (факты из исходников архива iosgram-34.7-3c5396e)

Это сводка для ИИ/разработчика, правящего приложение. Каждый пункт - то, что **видно в коде архива**; чего в архиве нет - помечено.

## Что за приложение
- Патч-оверлей поверх DrKLO/Telegram 13.4.6 (коммит 4a0740d). Пакет **`org.telegram.messenger.iosui`** (сборка `assembleAfatDebug`, но `debuggable false`, R8 включён). Следствие: `run-as` недоступен, SharedPreferences без root не прочитать - состояние берётся из logcat, /proc/net/tcp, dumpsys.
- Только arm64-v8a. Нативные библиотеки: `libtgwsproxy.so` (Go, c-shared), `libiosgramws.so` (JNI-мост, `tools/wsproxy_jni.c`), `libiosgramdpi.so` (ByeDPI + JNI, `tools/byedpi_jni.c`).

## Все механизмы работают в ОДНОМ процессе
- Отдельных процессов/PID нет. Go-рантайм и поток `ciadpi_main` живут внутри процесса приложения. «Процессы и PID» в тестах = один PID + имена потоков (`/proc/PID/task/*/comm`).
- Системный VPN (VpnService/TUN) приложение не поднимает. `IosgramVpnProxyGuard` лишь отключает прокси, если ОС сообщает про чужой VPN (`disable_proxy_on_vpn`).

## WS-прокси (Regstar2/tg-ws-proxy-android, коммит c0b53bd..., + патчи `tools/build_wsproxy.sh`)
- Go-ядро слушает `127.0.0.1:<port>` (по умолчанию **1080**, prefs `iosgram_wsproxy` ключ `port`). Фронтенд: `frontend` = `mtproto` (по умолчанию; секрет `dd`+`mt_secret`) или SOCKS5.
- Telegram-клиент направляется на него как на обычный прокси: `SharedConfig.addProxy(...127.0.0.1:port...)`, `ConnectionsManager.setProxySettings`.
- Маршруты в `IosgramWsProxy.buildConfig()` (токены `@route_*`): `direct_ws`, `cf_proxy_ws`, `awg_warp`, `worker_ws` (в коде называется так, не `cf_worker_ws`), `tcp_fallback` всегда `=0` (выключен). Режимы `mode`: auto, direct_with_fallback, cf_first, cf_only, worker_first, worker_only, direct_only, warp, warp_first. В `auto`: cf_proxy_ws -> awg_warp (если профиль готов) -> worker_ws (если задан домен) -> direct_ws (только на Wi-Fi).
- AWG/WARP: userspace (amneziawg-go + gVisor netstack внутри Go-ядра), **не** системный VPN. Колокации `DME/LED/KJA` отбраковываются (`isBlockedRuWarpColo`).
- Исходники самого Go-кода **в архиве отсутствуют** (клонируются при сборке из Regstar2) - выводы о нём только по патчам `build_wsproxy.sh` и логам.

## ByeDPI (hufrea/byedpi @ ba53229, как в ByeByeDPI 1.7.5-1.8.3) - ключевое для вопроса «совместимости»
- Слушает **случайный** свободный loopback-порт (`pickFreeLoopbackPort`), SOCKS5 + HTTP CONNECT. Порт меняется при каждом (пере)запуске движка.
- Запускается **лениво**: `ensureByeDpiPort()` вызывается, когда он нужен (музыка/веб-запросы `IosgramHttp`, либо маршрут Worker). Включённый режим «Авто» не гарантирует наличие listener - до первого запроса или перезапуска на экране ByeDPI порта может не быть.
- Режимы `music_dpi_bypass_mode`: 0 Авто (вкл.), 1 RECORD_SPLIT, 2 TCP_SPLIT, 3 Выкл., 4 OOB_SPLIT. 16 пресетов (`data/byedpi_presets.json`, идентичны `PRESETS[]`).
- **ByeDPI не стоит перед MTProto-потоком Telegram.** Он связан с WS-прокси единственным способом: если включено `worker_use_byedpi` и есть домен Worker, Java вызывает `nativeSetWorkerSocks5("127.0.0.1:<порт ByeDPI>")`, и Go-ядро дозванивается до `*.workers.dev` через этот SOCKS5 (`dialWorkerTLSWithBypass`, fallback direct<->ByeDPI с «липким» `iosgramWorkerSocksSticky`). Новый порт доставляется в ядро только через `IosgramWsProxy.notifyByeDpiPortChanged()`.
- Поэтому «оба включены» != «трафик идёт через оба»: цепочка Telegram -> Go-прокси -> (SOCKS5 ByeDPI) -> Cloudflare Worker реальна только для маршрута `worker_ws`. Для `cf_proxy_ws`/`awg_warp`/`direct_ws` ByeDPI в пути нет.
- Во время авто-подбора стратегии `setProbeMode(true)` ставит порт 0 для Go-ядра (пауза форварда) - потенциальный источник «зависимости от порядка».

## Рабочие гипотезы по «порядку включения» (НЕ доказаны; проверяются матрицей S04-S09)
1. Go-ядро получает адрес SOCKS5 при старте/через notify; если ByeDPI поднялся позже или перезапущен (новый случайный порт), старый адрес остаётся в `iosgramWorkerSocks5Addr`.
2. «Липкий» флаг `iosgramWorkerSocksSticky=1` после неудачи через ByeDPI переключает на direct и не возвращается до смены адреса.
3. Ленивый старт ByeDPI: при включении «Авто» listener ещё нет -> `@worker_socks5` пуст при формировании конфига.
Все три - проверять по `logs/logcat_proxy.txt`: строки `listening 127.0.0.1:`, `Worker TLS switched path`, `Policy changed`, и по `scenarios/S04*/S05*.json` (порты, пробы).

## Диагностика, уже встроенная в приложение (можно использовать как источник)
- `IosgramWsProxyLog`/`IosgramDiagSheet`: отчёт «Диагностика прокси» (экран WS-прокси) со скрытием секретов; `IosgramCrashLog` -> `files/iosgram_last_crash.txt`; `IosgramPerfMonitor`.
- Логи Go-ядра: logcat тег **TgWsProxy**; ByeDPI: тег **IosgramByeDPI** (и `proxy` при `-DANDROID_APP`).
