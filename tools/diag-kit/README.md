# IosgramDiag kit

Встраиваемая диагностика сети, ТСПУ, встроенного ByeDPI, `ws-proxy`, конфликтов с VPN/сворачиванием и WARP с выводом в JSONL + ПК-раннер на чистом Python 3 (без `pip install`).
По умолчанию **не** подключена к `overlay/`, чтобы не добавлять `exported="true"` receiver в обычные релизные сборки.

## 1. Подключение к диагностической ветке

```bash
python3 tools/diag-kit/install.py .
```

Скрипт:
- копирует `java/IosgramDiag.java` и `java/IosgramDiagReceiver.java` в `overlay/files/.../iosgram/`;
- добавляет их в `overlay/FILES.txt`;
- копирует `diag_inject.py` в `overlay/diag_inject.py` и вызывает его из `tools/apply_overlay.sh` (добавляет `<profileable android:shell="true" />`, `<receiver>` с `android:permission="android.permission.DUMP"` и `-keep`-правила R8 для рефлексивных вызовов).

## 2. Запуск с ПК (рекомендуемый способ)

- Windows: двойной щелчок по `run_diag_windows.bat` (или `python tools/diag-kit/run_diag.py`).
- Linux/macOS: `./tools/diag-kit/run_diag_unix.sh` (или `python3 tools/diag-kit/run_diag.py`).

Раннер без аргументов показывает понятное меню на русском. Доступные режимы `--mode`:
- `snapshot` — быстрый снимок состояния (`ws-proxy`, `ByeDPI`, `watchdog`, `Private DNS`, `connStates`, а при `debuggable=true` также `run-as` чтение `iosgram_wsproxy.xml` с редактированием секретов);
- `tspu` — DNS vs DoH, SNI (обычный/нейтральный/без SNI/split), Telegram DC × `443/80/5222`, обрыв после 16 КБ, UDP/STUN/DNS/QUIC;
- `byedpi` — контроль напрямую + все пресеты ByeDPI + `aliveAfter` + `E/proxy` errno-логи;
- `proxy` — все режимы `ws-proxy` (`chunk_relay`/`legacy_websocket`) + конфликт `worker_only byedpi=true/false` и перезапуск ByeDPI под активным прокси;
- `warp` — все `WARP_OBF_MODES` + проверка встроенных эндпоинтов;
- `minimize` — интерактивный тест сворачивания (поиск заморозок `MARs` и ложного «подключение прокси»);
- `vpn` — интерактивный тест включения/выключения VPN;
- `perfetto` — запись полной трассы Perfetto (`.perfetto-trace` открывается на https://ui.perfetto.dev);
- `full` — весь набор сразу вместе с Perfetto;
- `selftest` — проверка скрипта без телефона;
- `gh-test` / `upload` — проверка и загрузка результатов через GitHub CLI (`gh`).

Примеры:
```bash
python3 tools/diag-kit/run_diag.py --mode selftest
python3 tools/diag-kit/run_diag.py --mode full --perfetto --repo автор/репозиторий --branch diag
python3 tools/diag-kit/run_diag.py --mode tspu,byedpi --keep-screen-on --no-upload
```

Раннер запоминает `--repo` и `--branch` в `~/.iosgram_diag_config.json`, сам создаёт ветку (если её нет), блокирует запись в `main`/`master` и публичные репозитории (без явного флага), скрывает секреты перед отправкой и режет файлы > 45 МБ (например, крупные `.perfetto-trace`) на части по 40 МБ с `*.SPLIT.json`.

## 3. Ручной запуск через ADB (без раннера)

Держите приложение открытым на экране во время длинных проверок (`tspu`, `byedpi`, `proxy`, `warp`), чтобы Samsung OneUI `MARs` / система не усыпили фоновый поток (`goAsync()` намеренно не используется из-за ~10-секундного ANR-лимита).

```bash
adb logcat -c
adb shell am broadcast -a org.iosgram.DIAG -n org.telegram.messenger.iosui/org.telegram.ui.iosgram.IosgramDiagReceiver --es cmd tspu --es run r1 --ei seconds 120
adb logcat -s IosgramDiag
```

Результат пишется в:
`/sdcard/Android/data/<pkg>/files/iosgram_diag/<run>_<cmd>.jsonl`

## Ограничения текущей версии
- В `proxy` режиме `worker_transport` (`chunk_relay` / `legacy_websocket`) перебирается только при настроенном `workerDomain`, а `cf_no_tls` не варьируется.
- На Android без root флаг `debuggable=true` даёт `run-as` доступ к данным своего пакета и полный Perfetto, но не даёт системный `su` (`tcpdump`/`iptables`/чужие `/data/data/*`).
- Нет foreground-сервиса / wake-lock для длинных прогонов при выключенном экране.
