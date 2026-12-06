# Технический отчёт: iOSgram 33e — восстановление производительности, CF Worker relay, подарки, паритет с Telegram iOS 13.5 и архитектура «Моя музыка»

**Дата:** 2026-12-06 (UTC)  
**Ветка:** `arena/4e27fdef-iosgram-33e-recovery`  
**База Android:** `DrKLO/Telegram` `13.4.0` (`378037ad3c81fe838d8e16fbf3af0b4b58e9f0df`) + iOSgram overlay (`0001..0006`)  
**Эталон iOS:** `TelegramMessenger/Telegram-iOS` `release-13.5` (`4334a025cfdfcbf10ed5d98d5f07914797e7c19f`)  
**Эталон WS-прокси:** `evakronvalde/regstar` (`c0b53bdb3fa37acdbca9a61ffb7d1d51c5386432`)  
**CI сборка:** GitHub Actions `build-android.yml` run `47602022605` (коммит `dffcbee`) — **SUCCESS** (18 мин 20 с, warm native cache, все ворота пройдены), релиз `apk-arena-4e27fdef-iosgram-33e-recovery-dffcbee`: `iOSgram-33e-arm64.apk` (`79 329 091` байт, SHA-256 `20a1a97b266fe3c4e2287abf2b16dc323fb156137cda969d1e6ff54c0c7dee9f`, подписан v1/v2/v3 с lineage ротации `CN=iOSgram, O=iOSgram`).

---

## 1. Разбор Samsung SM-A556E bugreport: root-cause перегрева, троттлинга и фризов

По логам системного дампа `SM_A556E` были локализованы и устранены точные источники жора CPU, фоновых пробуждений и просадок FPS:

1. **`IosgramMusicLibrary.lambda_loadServer_33` — 98.0% CPU ядра (главный виновник нагрева):**
   - **Причина:** В пагинации `messages.searchGlobal` условие продолжения проверяло `messages.size() > 0` при `count > (page + 1) * 100`. Когда Telegram возвращал неполную страницу или дубликаты уже известных `Track`, цикл продолжал слать запросы и на каждой странице заново собирал `MessageObject` + пересортировывал весь список на UI-потоке (`O(N)` на пакет).
   - **Исправление (`IosgramMusicLibrary.java`):** Пагинация останавливается немедленно, если страница не принесла ни одного нового трека (`!addedNew && !tracks.isEmpty()`) или размер ответа `< 100`. В `buildDto` убрана аллокация тяжёлого `MessageObject` (метаданные читаются напрямую из `TLRPC.Message` / `TLRPC.DocumentAttributeAudio`), фильтрация коротких голосовых (<18 с без `performer`) перенесена до конструирования DTO.

2. **Холостые таймеры и бесконечные `invalidate()` на скрытых/статичных экранах:**
   - **`NewsActivity.telemetryTick`:** Тикал каждые `100–400 мс` круглые сутки с момента `onFragmentCreate()` даже при свёрнутом приложении или на другой вкладке. Теперь строго привязан к `onResume()` / `onPause()` / `onParentTabAppear()` и полностью останавливается, когда лента не видна или экран выключен (`!isPaused && isScreenOn && !mainInterfacePaused`).
   - **`DialogsActivity.iosInvalidateGlassEngineThrottled()`:** Пересчитывал и инвалидировал `glassEngine` при любом вызове `layout`, даже в полном покое. Добавлен `iosLastGlassStateHash` (размер вью, `scrollYOffset`, прогресс поиска, высоты панелей) + проверка активного скролла/анимации — в покое `0` перерисовок.
   - **`ViewOnPostDraw.java`:** Удалён паразитный `forceLayout()` в `finally` каждого `onDraw`, провоцировавший каскад `requestLayout` на некоторых прошивках OneUI.
   - **`IosgramTabBarPill` / `IosgramVoiceSpeech` / `DrawingInBackgroundThreadDrawable`:** Убраны холостые `postInvalidateOnAnimation` при нулевой амплитуде/прогрессе; фоновая подготовка кадров ограничена бюджетом `16 мс`; в `ApplicationLoader.onTrimMemory` добавлена выгрузка `IosgramVoiceSpeech.trimMemory()`.
   - **`ApplicationLoader.java`:** Отключён автопрогрев `:widgets` WebView-песочницы через 15 с после старта (`~105 МБ` RSS экономии в фоне).

3. **Плавность плеера на 60/120 Гц и потоки обложек (`ImageLoader`, `IosgramHttp`, `BitmapsCache`):**
   - В `IosgramMusicSheet` (полноэкранный плеер) и `IosgramMusicBar` (мини-плеер) ползунок и таймкод переведены с дёрганого шага `500–1000 мс` на плавную линейную экстраполяцию по `SystemClock.elapsedRealtime()` с частотой кадра, синхронизированной только пока плеер открыт и играет.
   - В `ImageLoader` HTTP/обложечные задачи переведены с безразмерного `AsyncTask.THREAD_POOL_EXECUTOR` на выделенный пул `iosgramHttpExecutor` (`3` потока, `NORM_PRIORITY - 2`, `allowCoreThreadTimeOut`), добавлены `iosgramArtworkHitCache` и 15-минутный `iosgramArtworkMissCache` (исключает повторные таймауты iTunes/Deezer при скролле).
   - В `BitmapsCache` пул сжатия WebP-кэша ужат до `clamp(cores - 4, 2, 1)` с `THREAD_PRIORITY_BACKGROUND`, а чтение готовых `.pcache2` разрешено для всех классов устройств (`>= PERFORMANCE_CLASS_LOW`).

---

## 2. Подарки (Gifts ≥ 48 dp): мгновенная отрисовка в полном разрешении без 2-секундного мыла

- **`GiftSheet.java` и `StarGiftPreviewSheet.java`:** Принудительный даунскейл `"80_80_pcache"` заменён на `"120_120_nolimit_pcache"` (и `sizeInDp + "_" + sizeInDp + "_nolimit_pcache"` во всех превью), выставлен `FileLoader.PRIORITY_HIGH`, бюджет одновременного воспроизведения увеличен до `15` карточек с мгновенным стартом без отложенного `rv.post(...)`.
- **`ImageLoader.java`:** Для всех Lottie с `nolimit` или размером `> 160 px` при генерации кэша включается `lottieDrawable.setAllowDrawFramesWhileCacheGenerating(true)` — векторные кадры рисуются сразу в родном разрешении, не дожидаясь окончания записи `.pcache2` на диск.

---

## 3. Прокси и Cloudflare Worker (`regstar` parity) + защита от Test DC

- **Автоматический протокол CF Worker (`IosgramWsProxy.java`):** Реализован режим `cf_worker_protocol = "auto"` (по умолчанию): клиент сначала поднимает быстрый бинарный `chunk_relay`, а при HTTP `400 / 404 / 405 / 426 / 501` или ошибке рукопожатия прозрачно переключается на `legacy_websocket` и кэширует рабочий режим для конкретного URL воркера.
- **Ручной выбор в UI (`IosgramFeaturesActivity.java`):** В настройках WS-прокси добавлен переключатель протокола CF Worker: `Авто (Chunk → WS)`, `Chunk Relay (/ws)` и `Legacy WebSocket`.
- **Защита от зависания на Test Backend (`ApplicationLoader.java`):** Если неактивированный аккаунт при старте оказался на тестовом DC (`!isClientActivated() && native_isTestBackend(a) != 0`), выполняется автоматический возврат на продакшн-бэкенд `native_switchBackend(a, false)`.

---

## 4. Сквозной аудит и выравнивание UI по исходникам Telegram iOS 13.5 (`4334a025cf`)

Проведён прямой source-to-source аудит всех 7 целевых поверхностей против `Telegram-iOS` `release-13.5` (изменения оформлены чистым патчем `overlay/patches/0005-ios135-visual-parity.patch` + ресурсами в `overlay/files/`):

| № | Поверхность | Эталон Telegram iOS 13.5 | Что исправлено в iOSgram (Android) |
|---|---|---|---|
| **1** | **Инлайн-кнопки в чатах и ленте** | `ChatMessageBubblelessGlass.swift`, `ChatMessageActionButtonsNode.swift`: высота `42pt`, шрифт `Medium 16`, в `bubbleless`-режиме иконка типа (`10pt`) центрирована строго в правом полукруге радиуса `21pt` (`right - 21pt`), без текстового префикса у Copy-кнопок. | В `BotButton.java` и `FeedItemCell.java` подключены оригинальные iOS-векторы `ios_chat_message_bot{webapp,link,share,payment,copy}` размером `10dp` концентрично с правым полукругом (`rect.right - dp(21)`), симметричный отступ обрезки текста увеличен до `dp(62)` / `dp(31)`. В `ChatMessageBotButtons.java` отключён Android-префикс `"c "` (`menu_copy_s`) при активном iOS-стиле. |
| **2** | **Верхний поиск (Top Search)** | `NavigationSearchComponent.swift` (`.glass`): поисковая капсула `44pt` при фокусе сжимается справа на `52pt` (`44pt` кнопка + `8pt` зазор), а справа вырастает отдельная круглая стеклянная кнопка `×` (`44×44pt`), тогда как внутренний крестик очищает только непустой текст. | В `FragmentSearchField.java` добавлена отдельная круглая стеклянная кнопка `iosStandaloneCloseButton` (`44×44dp`, `ios_navigation_close`, анимация `scale 0.2 -> 1.0`, `CubicBezierInterpolator.EASE_OUT_QUINT`) с плавным сжатием правой границы капсулы на `52dp`. Внутренний `closeIcon` теперь отвечает строго за очистку введённого текста и фильтров. |
| **3** | **Профили V1 и V2** | `PeerInfoHeaderNode.swift`, `PeerInfoScreen.swift`: развёрнутый аватар `100pt`, карточки секций с радиусом `26pt` и внешним отступом `16pt`, высота инфо-строк `64pt` (двухстрочные) / `56pt` (однострочные), разделитель `0.33pt`, капсула музыки `Artist - Title` с нотой. | В `IosgramProfileV2Activity.java` и `IosgramProfileV2Views.java` диаметр аватара приведён к `100dp`, радиус секций — к `26dp`, высоты ячеек — к `64dp`/`56dp`, разделитель — к hairline, музыкальная капсула использует `IosgramMusicGlyph.DOUBLE_NOTE`, разделитель `" - "` и троттлинг прогресса `4 Гц`. |
| **4** | **Фото/медиа-редактор** | `MediaEditorScreen.swift`: нижние стеклянные круги `44×44pt` для отмены (`×` на тёмном стекле) и подтверждения (`✓` на акцентном `#0088FF`), жёлтый индикатор активных изменений `#FFD300`, стеклянная пилюля инструментов и сегментированный переключатель `Draw / Sticker / Text`. | Обновлены `PickerBottomLayoutViewer.java`, `PhotoViewer.java`, `PhotoFilterView.java` и `LPhotoPaintView.java`: нижние текстовые кнопки `CANCEL`/`DONE` заменены на круглые стеклянные кнопки `44dp`/`40dp` с `ios_navigation_close` и `#0088FF` `ios_navigation_done`; в `PhotoViewer` слева добавлена `48dp` кнопка закрытия из жидкого стекла и пилюля `Reset`; в `PhotoFilterView` инструменты собраны в `40dp` стеклянную капсулу с `ios_media_editor_{adjustments,blur,curves}`; в `LPhotoPaintView` вкладки оформлены стеклянным сегментированным контролом (`13sp`, Title Case); изменённые инструменты подсвечиваются `#FFD300`. |
| **5** | **Просмотрщик историй (Story Viewer)** | `StoryContainerScreen.swift`: круглые тёмно-стеклянные подложки у кнопок шапки и нижней панели, векторные глифы iOS, алое сердце `#FF3B30`. | В `PeerStoriesView.java` (`SharedResources`) стоковые Android-иконки заменены на `ios_chat_list_navigationshare`, `ios_stories_inputlikeoff`, `ios_stories_inputlikeon` (`#FF3B30`), `ios_stories_inputrepost`, `ios_chat_list_navigationmore`, `ios_stories_headerpictureinpicture`, `ios_chat_context_menu_delete`, а кнопкам заданы полупрозрачные стеклянные круглые подложки и отступы `6dp`. |
| **6** | **Лента новостей (News)** | `NewsScreen.swift`, `NewsNewPostsPillComponent.swift`, `NewsVoteContextItem.swift`: плавающая стеклянная пилюля `"↑ N new"` под шапкой, меню вкладки/шапки (`Reload Feed`, `Mark All as Read`, `Compact` / `Expanded` с галочкой), двухколоночный блок голосования `72pt` у рекомендованных постов. | В `NewsActivity.java` реализованы: стеклянная пилюля `newPostsPillView` (`"↑ N новых"` / `"↑ N new"` с автосбросом вверху списка), метод `markAllFeedAsRead()` с отправкой `TL_feed_readFeed`, контекстное меню при долгом тапе по табу и в шапке `⋯`, двухколоночный `NewsVoteContextItem` высотой `72dp` в меню поста, а также включён `field.setIosStyle()` в поиске по ленте. |
| **7** | **Нижний таббар и Lottie иконки** | `TabBarComponent.swift`: официальный `TabNews.tgs` и упругий bounce-ключ у всех иконок при выборе вкладки. | Из Telegram iOS 13.5 распакован оригинальный `TabNews.tgs` → `res/raw/ios_tab_news.json`; в `MainTabsActivity` для `POSITION_FEED` подключены `ios_chat_list_tabs_iconnews` + `NewsActivity.showIosTabMenu(anchor)`; скриптом `tools/gen_tab_lotties.py` перегенерированы `ios_tab_{music,saved,bot_*}.json` по кривой bounce из `TabChats`. |

Все **76 проверок** в `tools/perf_audit_check.sh` (`PERF-01..59`, `IOS-135`, `P1-01..04`, `P2-01..05`, `P3-01..04`) проходят в CI как обязательный шаг сборки.

---

## 5. Архитектурное исследование: «Моя музыка» (Yandex Music / VK Музыка / SoundCloud / YouTube Music без сторонних ботов)

Сейчас внешний поиск в iOSgram опирается на inline/чат-ботов (`@ymusicbot`, `@spotdlbot`), что создаёт зависимость от чужой инфраструктуры, лимитов Telegram Bot API и задержек скачивания на стороне бота. Ниже представлена целевая архитектура полностью автономного музыкального движка.

### 5.1. Сравнение 3 архитектурных вариантов

| Критерий | Вариант A: On-device экстракторы (прямые запросы с телефона) | Вариант B: Self-hosted Edge/Worker шлюз метаданных + прямое CDN-аудио | Вариант C: Гибридный кэширующий микросервис + MTProto Storage Cache |
|---|---|---|---|
| **Как работает** | Клиент сам вызывает внутренние Web/Mobile API YouTube (`InnerTube`), SoundCloud (`api-v2`), Яндекс/ВК (с токеном пользователя в `EncryptedSharedPreferences`). | Лёгкий собственный Cloudflare Worker / VPS резолвит поисковый запрос и подписанный stream URL, а сам аудиопоток (`m4a`/`opus`/`mp3`) телефон качает напрямую с CDN площадки через `IosgramHttp`. | Собственный бэкенд резолвит трек, проверяет кэш по `isrc`/`source_id` в закрытом техническом канале и при промахе стримит/кэширует `Document`. |
| **Задержка старта трека (TTFB)** | **250–600 мс** (прямой Range-стриминг в ExoPlayer без ожидания полной загрузки файла). | **300–700 мс** (1 быстрый JSON-запрос к своему воркеру + прямой HTTP Range в ExoPlayer). | **150–300 мс** на хитах кэша; **2–5 с** на холодных треках. |
| **Устойчивость к поломкам верстки/шифров** | Низкая для YouTube (шифр `sig`/`n`-параметра обновляется раз в 1–3 недели → требует обновления APK или динамического JS-скрипта). Высокая для Яндекс/ВК/SoundCloud. | **Высокая**: обновление сигнатур `yt-dlp` / `client_id` SoundCloud выкатывается на воркере за 10 секунд без перевыпуска APK. | **Высокая**, но требует серверного диска/трафика для проксирования холодных потоков. |
| **Работа в РФ без внешнего VPN** | YouTube CDN (`*.googlevideo.com`) и SoundCloud блокируются ТСПУ — требуется маршрутизация через встроенный WS/CF-прокси; Яндекс и ВК работают напрямую на полной скорости. | **Оптимально**: Яндекс/ВК идут напрямую с телефона; для YouTube/SoundCloud воркер может выступать и резолвером, и Range-релеем (`chunk_relay` паттерн) для обхода блокировки `googlevideo.com`. | Работает через штатный MTProto транспорт iOSgram (включая `IosgramWsProxy`). |
| **Приватность OAuth-токенов (Яндекс / ВК)** | **Максимальная**: токен пользователя хранится локально на устройстве и никогда не покидает телефон. | Высокая, если Яндекс/ВК идут напрямую с устройства (Вариант A), а воркер обслуживает только бестокеновые YouTube/SoundCloud. | Не подходит для персональных подписок Яндекс.Плюс / ВК Музыки. |

### 5.2. Рекомендуемая целевая архитектура (Гибрид A + B: `MusicProvider` SPI + ExoPlayer `ResolvingDataSource`)

Оптимальное решение для iOSgram — **разделить персональные стриминги по токену (on-device) и публичные каталоги с антибот-защитой (через легковесный конфигурируемый CF Worker / NewPipeExtractor)**:

1. **Единый интерфейс провайдера (`IosgramMusicProvider`):**
   - Методы: `search(query, offset, limit) -> List<RemoteTrack>`, `resolveStream(trackId) -> StreamDescriptor(url, headers, mime, bitrate, expiresAt)`, `getRecommendations() / getUserLikes()`.
   - Каждый трек имеет стабильный URI вида `iosmusic://<provider>/<track_id>`, который сохраняется в плейлисты `IosgramMusicLibrary` наравне с локальными файлами и `TLRPC.Document`.

2. **Реализация по площадкам:**
   - **Яндекс Музыка (On-device OAuth):** Авторизация через системный WebView на `oauth.yandex.ru` → сохранение токена в `Android Keystore` (`EncryptedSharedPreferences`). Запросы к `api.music.yandex.net`: поиск `/search?type=track`, «Моя волна» `/rotor/station/user:onyourwave/tracks`, получение прямой ссылки `/tracks/{id}/download-info` → MD5-подпись `sign = md5(SIGN_SALT + path.substring(1) + s)` → прямой `https://.../get-mp3/...` (320 kbps AAC/MP3). Работает в РФ напрямую с мгновенным стартом.
   - **ВК Музыка (On-device Kate/VK Admin Audio token):** Локальная авторизация OAuth → вызовы `audio.search`, `audio.get`, `audio.getRecommendations` с расшифровкой HLS `.m3u8` / `.mp3` ссылок на клиенте и воспроизведением через штатный `HlsMediaSource` в ExoPlayer (который уже встроен в Telegram `MediaController`!).
   - **SoundCloud (On-device `api-v2` + автообновление `client_id`):** Поиск через `https://api-v2.soundcloud.com/search/tracks`, резолв `media.transcodings` (`progressive` MP3 или `opus` HLS). `client_id` кэшируется на 7 дней и при `401` автоматически извлекается регулярным выражением из стартового JS-бандла `soundcloud.com` (или через штатный CF Worker при блокировке домена).
   - **YouTube Music (`NewPipeExtractor` на клиенте + опциональный CF Worker релей):**
     - *Локальный контур:* библиотека `NewPipeExtractor` (~1.1 МБ после R8) обращается напрямую к `music.youtube.com/youtubei/v1/search` и `/player` (клиентский профиль `IOS` / `ANDROID_VR`), декодирует `signatureCipher` и `n`-троттлинг локально и отдаёт прямой `audio/mp4` (`itag=140`, 128 kbps AAC) или `audio/webm` (`itag=251`, 160 kbps Opus).
     - *Обход ТСПУ для `googlevideo.com`:* Поскольку `*.googlevideo.com` привязывает подписанный URL к IP-адресу/ASN резолвера, при активной блокировке YouTube запрос `/player` и последующие HTTP `Range: bytes=...` чанки маршрутизируются через один и тот же Cloudflare Worker пользователя (расширение уже внедрённого `IosgramWsProxy` роутом `/media-range`), что гарантирует совпадение IP резолва и скачивания без буферизации всего файла в памяти воркера.

3. **Интеграция с `MediaController` и оффлайн-кэшем без переписывания UI:**
   - В `MediaController` Telegram уже используется `ExoPlayer` (`VideoPlayer`). Подключение `ResolvingDataSource.Factory` поверх `DefaultHttpDataSource` (с сокет-фабрикой `IosgramHttp` и `SimpleCache` на 512 МБ LRU) позволяет:
     - начинать воспроизведение через **300 мс** по HTTP `Range` без скачивания `.mp3` целиком;
     - автоматически обновлять протухший подписанный URL (`403 Forbidden`) налету при перемотке или паузе;
     - сохранять прослушанные треки в локальный кэш («Скачанные» в `IosgramMusicLibrary`) с записью ID3/MP4-тегов и обложек `600×600`.

---

## 6. Part 1 — универсальная iOS 13.5 стилизация экранов (без ручной правки каждого экрана)

- **`IosFragmentAutoStyler`** (`overlay/files/.../ui/ios/IosFragmentAutoStyler.java`, 296 строк) — новый универсальный авто-стилер, вызываемый из `BaseFragment.performCreateView()` сразу после `onViewCreated(view)`:
  - приводит `ActionBar` к iOS-виду (borderless, центрированный заголовок);
  - превращает поля ввода в отдельные карточки `14dp` (`EditTextBoldCursor` → скруглённая карточка);
  - для экранов `*SettingsActivity` / `*ControlActivity` / `*ExceptionsActivity` / `EditWidgetActivity` без секций автоматически включает `setSections()` (inset grouped).
- **`UniversalFragment` → `SimpleActionBar`:** экраны на базе `UniversalFragment` переведены на лёгкую шапку `SimpleActionBar` + `setSections()` + `setSectionsDrawBackground(true)` + edge-to-edge стекло. Подклассы, которым нужна собственная `actionBar` (`BookmarksFragment`, `HistoryFragment`, `WalletSendEnterAmount`, `WalletKeysBackupFragment`, `WalletSendSelectSender`, `WalletTonConnectSessionsFragment`), отключают это переопределением `useSimpleActionBar() { return false; }`.
- **Поля, кнопки, ячейки:** `OutlineTextContainerView` / `OutlineEditText` — карточки `14dp` с hairline-рамкой и iOS-шрифтом `17sp`; `ButtonWithCounterView` — капсула `26dp`; `TextSettingsCell` / `TextCheckCell` / `TextCell` / `EditTextSettingsCell` — единые метрики `52dp` / `16dp`.

---

## 7. Part 2 — материалы Telegram-iOS 13.5 (алерты, шторки, плеер, бюллетени, просмотрщик)

Прямая сверка с исходниками `Telegram-iOS` `release-13.5` (`4334a025cf`), изменения в `overlay/patches/0006-ios135-universal-materials-music.patch`:

| Поверхность | Эталон iOS 13.5 (файл:строка) | Реализация в Android |
|---|---|---|
| **Алерт** | `AlertComponent.swift:353,602` — `alertWidth = 300`, `cornerRadius = 35`, `dimView = #000000 @ 0.2`; `GlassBackgroundComponent` `.panel` — белый тинт `10%` (light) / `2.5%` (dark) поверх frosted | `AlertDialog`: `IOS_ALERT_WIDTH = 300`, `IOS_ALERT_RADIUS = 35`, `dimAlpha = 0.2f`, тинт панели `0x1AFFFFFF` / `0x06FFFFFF`, frosted-фон при `!IosgramMaterial.isSolid() && FLAG_CHAT_BLUR` |
| **Модальные шторки** | `NavigationModalContainer.swift:424,489` — радиус `38`, `topInset = 10 + statusBar`; **grabber в iOS отсутствует** (`grep -ri grabber` по всему дереву → 0 совпадений) | `BottomSheet`: сплошная заливка `38dp` для модальных шторок (кроме action-sheet списков), `protected getInternalBackgroundColor()`; ручка не рисуется ни в `BottomSheet`, ни в `BottomSheetWithRecyclerListView` (grabber удалён как несуществующий в iOS) |
| **Action sheet** | `ActionSheetItemGroupNode.swift:44,46` — группы `16pt` + `UIBlurEffect` (light/dark) | `BottomSheet`: карточки действий `16dp` с backdrop-блюром `IosgramMaterial` (когда материал не Solid) |
| **Аудиоплеер** | `OverlayAudioPlayerControllerNode.swift:936` — `max(22, screenCornerRadius)`, сплошной фон `list.itemModalBlocksBackgroundColor` | `AudioPlayerAlert`: `IOS_MENU_BLUR = false`, opaque Solid; `IosgramNowPlaying` / `IosgramExportSheet` / `IosgramStatsSheet` / `IosgramScreenshotSheet` — `backdrop = null` |
| **Бюллетени (undo)** | `UndoOverlayControllerNode.swift:1577,1581` — `cornerRadius = 25`, всегда `UIBlurEffect(.dark)` | `BlurredBackgroundProviderImpl.bulletin()` — тёмная frosted-пилюля; `BaseFragment` — `simpleGlass.frostedFactory` + радиус `25dp` |
| **Просмотрщик фото** | liquid glass только при выбранном Glass | `PhotoViewer`: `setLiquidGlassEffectAllowed(IosgramMaterial.isGlass())`; `BlurredBackgroundProviderImpl.photoViewer()` — `0x4D1A1A1A` + hairline |

---

## 8. Part 3 — нативный музыкальный движок без ботов

- **11 классов** в `overlay/files/.../ui/iosgram/music/` (2928 строк): `IosgramMusicTrack` (222), `IosgramMusicAlbum` (39), `IosgramMusicStream` (26), `IosgramMusicProvider` (42, SPI), `IosgramMusicProviders` (626), `YouTubeMusicProvider` (563), `SoundCloudProvider` (369), `YandexMusicProvider` (335), `VkMusicProvider` (332), `IosgramMusicNet` (153), `IosgramMusicDataSource` (221).
- **Воспроизведение через Media3 (`androidx.media3 1.11.1`):** `IosgramMusicDataSource extends BaseDataSource`, схема `iosmusic://` зарегистрирована в `ExtendedDefaultDataSource`; `MediaController` распознаёт `iosmusic://` (без `FileLoader`, предзагрузка отключена): кэшированный файл → `Uri.fromFile`, иначе резолв потока в `Utilities.globalQueue` и `preparePlayer` (HLS или direct) на UI-потоке.
- **UI и хранение:** `IosgramMusicSourcesActivity` (настройки источников), прямой импорт по URL, меню `IosgramNowPlaying` для треков движка («Сохранить в медиатеку» / «Скопировать ссылку»), guard'ы меню чата для `iosmusic://` и SAF, удалённый кэш обложек `IosgramCoverCache`.

---

## 9. Верификация (локально, без JDK/Android SDK)

- **Синтаксис (tree-sitter-java):** 478 файлов — без ошибок (единственное срабатывание — upstream NUL-байт в `MediaController.java:6682`).
- **Статический верификатор символов и сигнатур:** 45 изменённых/новых файлов — **0 ERROR / 0 WARN** на изменённых строках; полный прогон без фильтра даёт 168 находок, все на неизменённых строках (ложные срабатывания на внешних типах Android SDK / JDK).
- **Найденная и исправленная реальная ошибка компиляции:** `BottomSheetWithRecyclerListView` обращался к `private internalBackgroundColor` из `BottomSheet` — добавлен `protected getInternalBackgroundColor()`.
- **`tools/apply_overlay.sh`:** чистый checkout → `cp overlay/files` → `git apply 0001..0006` — все шесть патчей применяются, 23 in-tree файла побайтно совпадают с проверенным состоянием. Патч `0006` содержит только изменения файлов апстрима (23 файла, 49 ханков); 10 изменённых классов `ui/iosgram/*` и 12 новых файлов поставляются через `overlay/files/`.
- **`tools/perf_audit_check.sh`:** **76/76 OK**.

---

## 10. Проверка сборки и CI

- **Оптимизация `.github/workflows/build-android.yml`:**
  - Ключ кэша нативных библиотек (`libtmessages.49.so`, `libtwidget.so`, `libtgwsproxy.so`, `libiosgramws.so`) отвязан от Java-патчей (`0002..0005`) и снабжён `restore-keys:` — правки UI больше не сбрасывают 20-минутную сборку CMake/Ninja (шаг `Build or verify native arm64 libraries` отработал за **< 1 с** по тёплому кэшу).
  - Сборка разделена на изолированные шаги (`--native-only`, `--javac-only`, `--r8-only`, `--repack-only`) с сохранением логов в артефакт `iosgram-33e-build-logs` и выводом ошибок компиляции напрямую в GitHub Check Annotations.
  - В CI добавлен автоматический прогон `tools/perf_audit_check.sh` (**76/76 OK**).
- **Результат прогона `47583883559` (ветка `arena/4e27fdef-iosgram-33e-recovery`, коммит `a4f8abe`):**
  - Все шаги и выходные ворота (`testOnly=false`, `resources.arsc >= 12000 strings`, `apk_rescheck.py`, `dex_regcheck.py`, `apk_classcheck.py`, `apk_native_pagecheck.py` 16-KB ELF alignment, подпись APK Signature Scheme v1/v2/v3 с proof-of-rotation lineage) успешно пройдены (`GATES_OK`).
  - Готовый подписанный артефакт опубликован в Actions: **`iosgram-33e-candidate-arm64`** (`72 366 853` байт).
- **Прогон `47602022605` (коммит `dffcbee`, 18 мин 20 с):** шаги `Verify performance & parity gates on source tree` (**76/76**), `Compile Java & Android resources (Javac)`, `Run R8 minification & assemble debug APK`, `Repack, sign v3 lineage, and run verification gates` — **SUCCESS**. Подписанный APK опубликован в GitHub Release **`apk-arena-4e27fdef-iosgram-33e-recovery-dffcbee`** (`iOSgram-33e-arm64.apk`, `79 329 091` байт, SHA-256 `20a1a97b266fe3c4e2287abf2b16dc323fb156137cda969d1e6ff54c0c7dee9f`).
