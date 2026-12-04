# iOSgram 33e — частичное восстановление по APK и исходникам 32d

## Краткий результат

Я декомпилировал переданный APK `33e` с JADX 1.5.7 и сопоставил его с overlay 32d. Это восстановило надёжные ориентиры и часть исходников, но **не полный build-ready исходный код**.

**Важное несовпадение баз:** README/`tools/bootstrap.sh` 32d указывает Telegram Android 13.2.2, commit `21f7d109da6ab3506c9e9577f98c6a38771ab335`; декодированный manifest APK 33e указывает `versionName=13.4.0`, `versionCode=73809`. Значит, это не прямая пара «исходники того же upstream → APK». В более позднем артефакте 33h8 есть заметка, что 32d overlay отдельно портировали на upstream `378037ad` (13.4.0), разрешив 20 конфликтов (`r8_audit_project/tg-ios2android/research/recovery/STATUS.md:2-4`). Для точного восстановления 33e сначала нужен этот 13.4.0 port; приложенные supplemental-патчи ниже проверены только на уже наложенном 32d/13.2.2 дереве.

### Подтверждённые изменения между 32d и APK 33e

1. **19 новых реальных верхнеуровневых классов iOSgram** есть в DEX 33e и отсутствуют в overlay 32d. Все 19 найдены в более позднем исходном архиве 33h8 и скопированы в `candidate_overlay/files/...` как донорские реализации. Два класса, существующие в 33h8, но отсутствующие в APK 33e (`IosgramBotTerminalView`, `IosgramMusicTitles`), намеренно не добавлялись.
2. **Таб-бар изменён с 6 на 9 вкладок.** Декомпилированный `MainTabsActivity` показывает `TABS_COUNT = 9`, `FEED=6`, `SAVED=7`, `MINIAPP=8`; для них создаются `NewsActivity`, `IosgramSavedTabFragment` и `IosgramMiniAppTabFragment`. В исходнике 32d было 6 вкладок. Точный декомпилированный класс сохранён в `evidence/MainTabsActivity.33e.jadx.java`.
3. **Иконки лаунчера сокращены с 386 alias в исходнике 32d до 80 в APK 33e** (73 курируемых iOSgram-варианта + 7 штатных). Набор из 80 имён в APK полностью совпадает с manifest источника 33h8. Supplemental-патч удаляет ровно 306 лишних alias и проверен: после применения набор имён совпадает с APK. В 32d overlay также 380 `iosgram_ic_*.xml`, а в APK/33h8 source — 73; pack включает curated 73-файловую папку на замену и список 307 неиспользуемых XML.
4. В DEX 33e видны стадия `33e`, ключи `bubble_mode_enabled` и `tab_swipe_enabled`. Стадия 32d в переданном исходнике оставалась `32d`.

## Что находится в пакете

- `evidence/AndroidManifest.33e.xml` — декодированный manifest APK.
- `evidence/33e_jadx_iosgram/` — JADX simple-mode reference по DEX с iOSgram; это справочный декомпилят, не компилируемые исходники.
- `evidence/MainTabsActivity.33e.jadx.java` — декомпилированная реализация 9 вкладок.
- `evidence/class_inventory.tsv` — таблица 19 APK-классов, отсутствующих в 32d.
- `evidence/ported_33h8_sources/` — более читаемые реализации этих классов из позднего исходника 33h8, а также обновлённые классы вкладок/иконок.
- `candidate_overlay/files/` — те же 19 донорских файлов плюс обновлённые `IosgramAppIcon`, `IosgramAppIconPalette` и `IosgramTabs`.
- `candidate_overlay/tools/gen_app_icons.py` — генератор из 33h8, который создаёт курируемый набор alias.
- `candidate_overlay/files/TMessagesProj/src/main/res/mipmap-anydpi-v26/` — 73 curated icon XML; использовать как **замену** папки 32d (не просто накладывать поверх). `evidence/obsolete_icon_resources_32d.txt` перечисляет удаляемые 307 uncurated XML.
- `candidate_overlay/patches/0002-33e-curated-icon-aliases.patch` — точечное удаление 306 лишних alias из уже наложенного overlay 32d.
- `candidate_overlay/patches/0003-33e-stage-marker.patch` — замена маркера стадии `32d` на `33e`.

## Ограничения восстановления

- Полная декомпиляция APK остановилась с ошибками JADX после частичного вывода 11 074 Java-файлов. Отдельный simple-mode проход по `classes8.dex` выдал полный набор iOSgram-классов, но не восстановил три метода: `IosgramExportSheet.buildOptions`, `IosgramExportWriters.pdfBubble`, `IosgramProfileV2Effects.HeaderBackdropView.onDraw`. В обычном режиме дополнительно не восстановились `IosgramMarkdown.blocks` и `IosgramNowPlaying.show`; список есть в `evidence/jadx_iosgram_errors.txt`.
- Донорские Java-файлы взяты из более позднего 33h8 overlay. Их наличие/классы подтверждены APK 33e, но код мог получить исправления после 33e и **не считается побайтно восстановленным исходником 33e**.
- Самые важные upstream-изменения тоже не исчерпываются добавлением классов: в частности, `MainTabsActivity` имеет крупный 9-tab port. Декомпилированный класс сохранён как ориентир, но я не заменял им исходный файл 32d, потому что без Android toolchain нельзя проверить компиляцию. Другие upstream-дельты требуют отдельного method-level переноса.
- Пакет **не собран**. В этой среде отсутствуют Android SDK/NDK tools, `adb` и полноценный доступ для включения swap, необходимого штатному скрипту сборки. Исходники 32d и переданный APK не изменялись.

## Использование патчей

Для проверки самих supplemental-патчей: сначала наложить исходный 32d overlay на его upstream-коммит `21f7d109da6ab3506c9e9577f98c6a38771ab335`, затем применить `0002-33e-curated-icon-aliases.patch` к `TMessagesProj/src/main/AndroidManifest.xml` и `0003-33e-stage-marker.patch` к `IosgramConfig.java`. Это **не** создаёт точную сборку 33e, поскольку APK собран на 13.4.0; сначала требуется 3-way port базы на соответствующий upstream. Перед сборкой заменить `overlay/files/TMessagesProj/src/main/res/mipmap-anydpi-v26/` на curated-папку из `candidate_overlay/files/` (иначе лишние XML останутся в overlay), затем применить донорские Java-файлы только после проверки/портирования зависимостей.

## Идентификаторы переданных артефактов

- 32d source ZIP SHA-256: `f6e00292271aca7d5bc594992c68020314fdb18ce8d01eeb839ae96f770df300`
- 33e APK SHA-256: `a32d66e63f80f5354d1b05df8cdab510968d74875570e9f660fa8078212af861`
- APK содержит 9 DEX; decompiler/manifest и class inventory входят в этот пакет.
