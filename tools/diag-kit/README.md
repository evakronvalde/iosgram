# IosgramDiag kit

Встраиваемая диагностика сети, ТСПУ, встроенного ByeDPI, `ws-proxy`, конфликтов с VPN/сворачиванием и WARP + ПК-раннер на чистом Python 3 (без `pip install`).
По умолчанию **не** подключена к `overlay/`, чтобы не добавлять `exported="true"` receiver в обычные релизные сборки.

## Разделение ролей (рекомендуемая схема)
1. **Логи, тесты обхода, `run-as` настройки** → отдельная `debuggable`-сборка **`org.telegram.messenger.iosui.diag`** («iOSgram (debug)»): ставится рядом с обычным `iOSgram`, не сбрасывает его данные.
2. **Perfetto и `gfxinfo` (реальные FPS и джанк)** → обычная **релизная** сборка **`org.telegram.messenger.iosui`** (`debuggable=false`, `<profileable android:shell="true" />`), чтобы ART работал с полными JIT/AOT-оптимизациями.

## 1. Подключение при сборке диагностических APK

```bash
# Вариант A: параллельный debuggable APK для логов и run-as (iOSgram Diag)
python3 tools/diag-kit/install.py .
python3 overlay/diag_inject.py <android-repo-dir> --diag-pkg

# Вариант B: чистый релизный APK для реальных FPS/jank в Perfetto (только <profileable>)
python3 tools/diag-kit/diag_inject.py <android-repo-dir> --profileable-only
```

- Без флагов `diag_inject.py` добавляет `<profileable android:shell="true" />`, `<receiver>` (`android:permission="android.permission.DUMP"`) и R8 `-keep`.
- С `--diag-pkg` дополнительно меняет `applicationIdSuffix` на `".iosui.diag"`, включает `debuggable true` / `jniDebuggable true`, переименовывает `AppName` в `iOSgram (debug)` и отключает `processDebugGoogleServices` (т.к. `google-services.json` в секретах настроен на `.iosui`).
- С `--profileable-only` добавляет **только** `<profileable android:shell="true" />` — ноль изменений в логике, ресиверах и R8.

## 2. Запуск с ПК

- Windows: двойной щелчок по `run_diag_windows.bat` (или `python tools/diag-kit/run_diag.py`).
- Linux/macOS: `./tools/diag-kit/run_diag_unix.sh` (или `python3 tools/diag-kit/run_diag.py`).

В режиме `full` раннер автоматически:
1. гонит `snapshot`, `tspu`, `byedpi`, `proxy`, `warp`, `minimize`, `vpn` + `run-as` на `--logs-pkg` (авто: `.iosui.diag`);
2. затем снимает **Perfetto + `dumpsys gfxinfo framestats`** на `--perfetto-pkg` (авто: релизный `.iosui`).

Примеры:
```bash
python3 tools/diag-kit/run_diag.py --mode selftest
python3 tools/diag-kit/run_diag.py --mode full --repo автор/репозиторий --branch diag
python3 tools/diag-kit/run_diag.py --mode perfetto-release --seconds 90
python3 tools/diag-kit/run_diag.py --mode tspu,byedpi --keep-screen-on --no-upload
```

## 3. Загрузка в GitHub и дробление по размеру
Раннер запоминает `--repo` и `--branch` в `~/.iosgram_diag_config.json`, сам создаёт ветку (если её нет), блокирует запись в `main`/`master` и публичные репозитории (без явных флагов), скрывает секреты и учитывает лимиты GitHub:
- файлы **> 40 МБ** режутся на части по **35 МБ** (`.part001`, `.part002`, ...) с `*.SPLIT.json` (SHA-256 и команды склейки);
- `git push` делится на **отдельные батчи ≤ 75 МБ суммарно** за коммит (`--split-mb` и `--max-push-mb`), с `http.postBuffer=524288000` и 3 ретраями на сетевые сбои. Текстовые отчёты (`report.md`, `summary.json`, `*.jsonl`, `logcat_*.txt`) всегда отправляются первым батчем.

## Ограничения
- `<profileable android:shell="true" />` в релизе даёт полный Perfetto по FPS, jank, `FrameTimeline`, `sched`, `gfx`, `view`, `binder`, `power`, но без `debuggable` недоступны `java_hprof`, `heapprofd` по внутренним символам и `run-as` (они как раз берутся с `.iosui.diag`).
- На Android без root флаг `debuggable=true` даёт `run-as` только к своему пакету `.iosui.diag`, но не даёт системный `su`.
- В `proxy` режиме `worker_transport` перебирается только при настроенном `workerDomain`, а `cf_no_tls` не варьируется.
