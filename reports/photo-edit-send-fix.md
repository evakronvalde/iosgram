# Отчёт: обрезанное/отредактированное фото не отправляется («Неподдерживаемый тип файла»)

**Дата:** 2026-12-08 (UTC)
**Ветка:** `arena/a71b2c69-iosgram-33e-recovery`
**База Android:** `DrKLO/Telegram` `13.4.0` (`378037ad3c81fe838d8e16fbf3af0b4b58e9f0df`) + iOSgram overlay (`0001..0024`)
**Патч:** `overlay/patches/0024-photo-edit-send.patch`

---

## 1. Канал отказа

`ChatActivity.didPressedButton` берёт `info.path = photoEntry.imagePath`, если тот не `null`, иначе — исходный
`photoEntry.path`. Дальше `SendMessagesHelper.prepareSendingMedia` → `generatePhotoSizes` → при `sizes.isEmpty()`
(или `photo == null`) вызывается `handleError(ERROR_TYPE_UNSUPPORTED)` — это и есть тост
`R.string.UnsupportedAttachment` («Неподдерживаемый тип файла»), а элемент **молча выпадает** из отправки.

То есть достаточно, чтобы `MediaEditState.imagePath` указывал на **несуществующий или пустой** файл — и фото,
которое пользователь только что обрезал, уже не отправить: путь не `null`, поэтому fallback на исходник не
срабатывает.

## 2. Корневые причины

1. **`PhotoViewer.mergeImages`** (склейка «кроп + живопись») при `thumbPath == null` падал с NPE на
   `thumb.getWidth()` — исключение глоталось `catch (Throwable)`, файл не создавался, а `entry.imagePath`
   к этому моменту уже был присвоен. Компрессия писалась напрямую в целевой файл, поэтому при сбое на диске
   оставался **пустой, но существующий** файл.
2. **`ImageLoader.scaleAndSaveImage(...) == null`** (например, `w == 0 || h == 0`, OOM при масштабировании или
   несериализуемый `Bitmap.Config.HARDWARE`) → `FileLoader.getPathToAttach(null, true).toString()` давал
   **пустую строку** (`new File("")` = `""`), которая записывалась в `entry.imagePath`.
   `getPathToAttach(...)` для `PhotoSize` без `location` возвращал `new File(dir, "")` — **сам каталог** кэша:
   путь существует, но это не файл.
3. **`applyCurrentEditMode`** (CROP / FILTER / PAINT / STICKER) удалял прежние `imagePath`/`thumbPath`
   **до** записи новых и сохранял результат без проверки, что файл действительно появился. Любой сбой
   (`createCroppedBitmap == null`, `decodeFile == null`, сбой записи) оставлял entry с мёртвым путём, и
   повторная отправка/повторное редактирование уже не могли восстановиться.
4. **`PhotoViewer.getTempFileAbsolutePath()`** возвращал путь внутри `MEDIA_DIR_CACHE` без проверки, что каталог
   существует, доступен на запись и не пуст; при недоступном кэше все результаты редактора «тихо» не писались.
5. **`MediaController.MediaEditState.rebuildPhoto`** (HD-пересборка перед отправкой, `groupMediaFinal &&
   highQuality`) удалял `imagePath` перед декодированием, а при `BitmapFactory.decodeFile(...) == null`,
   провале кропа или неудачном `compress()` оставлял `imagePath == null` **или** указывающим на пустой файл.
   `SendMessagesHelper` затем подставлял этот путь в `info.path`.

## 3. Что изменено

### `PhotoViewer`
- `mergeImages(...)` → `public static boolean`: guard `finalPath == null || bitmap == null`, thumb берётся из
  `thumbPath` только если тот не `null`, без thumb размеры берутся по `bitmap`, запись идёт в `<path>.tmp` +
  `renameTo` (с `delete` существующего таргета), `return false` при `compress() == false` или пустом файле.
  Удалён старый `void`-wrapper.
- Новые помощники: `mergeImagesToFile(...)` (временный файл или `null` с уборкой мусора),
  `photoSizePath(account, PhotoSize)` (`null` для пустого/отсутствующего файла),
  `scaleAndSavePhotoPath(...)` (сохранение с ретраем на 800 px), `fileHasContent(path)`,
  `applyEditResult(entry, previousImagePath, previousThumbPath)`.
- `applyCurrentEditMode`: прежние пути больше не удаляются заранее — они передаются в `applyEditResult`,
  который принимает только реально записанный файл, иначе возвращает предыдущий результат и показывает
  ошибку, если отправлять вообще нечего. Все ветки (CROP, FILTER, PAINT, STICKER_MASK) переведены на
  `scaleAndSavePhotoPath` / `mergeImagesToFile` и получили fallback на необрезанный битмап, если кроп
  отрендерить не удалось (`createCroppedBitmap == null`), плюс `try/finally` с `AndroidUtilities.recycleBitmap`.
- `getTempFileAbsolutePath()`: при недоступном/незаписываемом `MEDIA_DIR_CACHE` переключается на
  `AndroidUtilities.getCacheDir()`.

### `MediaController`
- `rebuildPhoto`: сохраняет `previousImagePath`, возвращает управление при `bitmap == null` (декодирование в
  `try/catch`), при провале кропа отправляет некропнутое фото, проверяет `mergedFile.length() > 0`, при пустом
  результате оставляет прежний `imagePath` и не удаляет его.

### `SendMessagesHelper`
- `prepareSendingMedia` (HD-rebuild): запоминает `pathBeforeRebuild`/`imagePathBeforeRebuild` и применяет
  rebuilt-путь только если `new File(rebuiltPath).length() > 0`.
- Фото без пути и без `uri` → явная ошибка вместо `null` в декодер.
- Если `generatePhotoSizes` ничего не вернул (или у `PhotoSize` не появился файл), файл уходит **документом**
  вместо тихого выпадения; если файла нет вовсе — явная ошибка. В цикле документов пустой путь пропускается
  (`mediaCount--`, флаг `final` ставится на последний реально отправленный элемент, чтобы альбом не «завис»).
- `prepareSendingDocumentInternal` логирует, какой именно файл не найден; `getDirectory(MEDIA_DIR_CACHE)` для
  временных видео/cover больше не может дать `null` (`AndroidUtilities.getCacheDir()`).

### `FileLoader`
- `getPathToAttach(...)`: `null`-attach и пустое имя вложения возвращают `new File("")` вместо каталога кэша —
  `getPathToAttach(null, true).toString()` больше не даёт «существующий каталог вместо файла».

## 4. Проверки

- `overlay/patches/0024-photo-edit-send.patch` применяется и откатывается на дереве `378037ad` + overlay `0001..0023`
  (`git apply`, `git apply -R`) — оба направления чистые; результат побайтово совпадает с проверенной копией.
- Синтаксис всех изменённых файлов (`PhotoViewer`, `MediaController`, `SendMessagesHelper`, `FileLoader`)
  проверен парсером `javalang` — OK (локального `javac` в рабочем окружении нет, компиляция — в CI).
- `python3 tools/gen_year_review.py --check` — без расхождений.
- `REPO=<дерево с overlay> bash tools/perf_audit_check.sh` — 0 FAIL.

## 5. Сборка

- CI `build-android.yml` run `48157514990` (коммит `eddab97`) — **SUCCESS**, все ворота пройдены
  (`Compile Java & Android resources (Javac)`, R8, подпись v3 + lineage, perf/parity gates).
- Релиз `apk-arena-a71b2c69-iosgram-33e-recovery-eddab97`: `iOSgram-33e-arm64.apk` (86 901 333 байт) и
  `iOSgram-33e-arm64-upgrade-lineage.apk` (86 901 335 байт), с `.sha256`.

## 6. Ручная регрессия (после установки сборки)

1. Обрезка JPEG → отправить (с подписью и без): уходит обрезанное фото, не исходное.
2. Обрезка PNG/прозрачного PNG (стикер-режим) → отправить: файл на месте, альфа сохранена.
3. Обрезка + живопись (склейка слоёв) → отправить; затем «назад в редактор» и повторная отправка.
4. Галерея из 3–10 фото, часть обрезана: альбом собирается целиком, без «Неподдерживаемый тип файла».
5. HD/«Высокое качество» включено: `rebuildPhoto` не теряет результат (проверить по логам
   `applyEditResult`/`rebuildPhoto: no image was written`).
6. Отмена редактора («назад») → отправляется исходный файл; повторное открытие редактора работает.
7. WEBP/GIF и отправка «файлом»: поведение не изменилось.
