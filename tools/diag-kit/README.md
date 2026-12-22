# IosgramDiag kit

Встраиваемая диагностика сети, ТСПУ, встроенного ByeDPI, `ws-proxy` и WARP с выводом в JSONL.
По умолчанию **не** подключена к `overlay/`, чтобы не добавлять `exported="true"` receiver в обычные релизные сборки.

## Подключение к диагностической ветке

```bash
python3 tools/diag-kit/install.py .
```

Скрипт:
- копирует `java/IosgramDiag.java` и `java/IosgramDiagReceiver.java` в `overlay/files/.../iosgram/`;
- добавляет их в `overlay/FILES.txt`;
- копирует `diag_inject.py` в `overlay/diag_inject.py` и вызывает его из `tools/apply_overlay.sh` (добавляет `<profileable android:shell="true" />`, `<receiver>` с `android:permission="android.permission.DUMP"` и `-keep`-правила R8 для рефлексивных вызовов).

## Запуск через ADB

Держите приложение открытым на экране во время длинных проверок (`tspu`, `byedpi`, `proxy`, `warp`), чтобы Samsung OneUI `MARs` / система не усыпили фоновый поток (`goAsync()` намеренно не используется из-за ~10-секундного ANR-лимита).

```bash
adb logcat -c
adb shell am broadcast -a org.iosgram.DIAG -n org.telegram.messenger.iosui/org.telegram.ui.iosgram.IosgramDiagReceiver --es cmd tspu --es run r1 --ei seconds 120
adb logcat -s IosgramDiag
```

Доступные значения `cmd`: `snapshot`, `watch`, `tspu`, `byedpi`, `proxy`, `warp`.

Результат пишется в:
`/sdcard/Android/data/org.telegram.messenger.iosui/files/iosgram_diag/<run>_<cmd>.jsonl`

Забрать файл:
```bash
adb pull /sdcard/Android/data/org.telegram.messenger.iosui/files/iosgram_diag/r1_tspu.jsonl .
```

## Ограничения текущей версии
- Нет ПК-раннера, который автоматически шлёт broadcast, ждёт `IGDIAG|END`, скачивает `.jsonl` и строит сводку.
- В `proxy` режиме `worker_transport` (`chunk_relay` / `legacy_websocket`) перебирается только при настроенном `workerDomain`, а `cf_no_tls` не варьируется.
- Нет foreground-сервиса / wake-lock для длинных прогонов при выключенном экране.
