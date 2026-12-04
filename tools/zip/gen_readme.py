#!/usr/bin/env python3
# Генерирует README.md архива исходников iOSgram: шапка (суть, функции, сборка) + полный список файлов.
import os, sys, collections
ROOT = sys.argv[1]            # .../zipstage/tg-ios2android
OUT = os.path.join(ROOT, 'README.md')
J = 'TMessagesProj/src/main/java/org/telegram/'

OUR = {
# ui/ios — дизайн-система
'ui/ios/IosActivityIndicatorDrawable.java': 'iOS-спиннер слева от «Соединение… / Обновление… / Ожидание сети…» в заголовке «Чаты».',
'ui/ios/IosBoldIcons.java': 'Утолщение иконок при «Жирном шрифте» (в iOS SF Symbols тоже толще): глиф рисуется со сдвигом.',
'ui/ios/IosCircleButtonDrawable.java': 'Круглая стеклянная кнопка панели 40 dp (✕, ‹, ⋯) как в iOS 26.',
'ui/ios/IosColorTokens.java': 'СГЕНЕРИРОВАН (tools/gen_android_themes.py): все цветовые токены тем Telegram-iOS. Руками не править.',
'ui/ios/IosColors.java': 'Доступ к цветам по имени iOS-токена, текущий акцент.',
'ui/ios/IosConfig.java': 'Переключатели вариантов iOS-порта («iOS UI»): отдельный файл настроек, не трогает настройки Telegram.',
'ui/ios/IosEdgeFadeDrawable.java': 'Затухание списка над таб-баром (iOS EdgeEffectView).',
'ui/ios/IosFonts.java': 'Шрифты SF Pro Text/Display/Rounded/Mono, трекинг iOS, «Жирный шрифт»; подмена системного шрифта во всём приложении.',
'ui/ios/IosGlass.java': 'Стекло iOS 26 поверх движка стекла Android: заливки, линза, размытие, цвета (по GlassBackgroundComponent.swift).',
'ui/ios/IosGlassForeground.java': 'Тени и ободок стеклянных кнопок из готовых масок (без размытия в каждом кадре).',
'ui/ios/IosIcons.java': 'Доступ к иконкам iOS, сконвертированным из PDF в векторы (res/drawable/ios_*.xml).',
'ui/ios/IosInsetGroups.java': 'Карточки «inset grouped» iOS для старых экранов на LinearLayout (создание/настройки канала и группы).',
'ui/ios/IosListIcons.java': 'Иконки строк списков: белый глиф на цветном скруглённом квадрате, как в Настройках iOS.',
'ui/ios/IosMetrics.java': 'Размеры iOS в точках (1 pt = 1 dp) со ссылками на исходники Telegram-iOS.',
'ui/ios/IosMotion.java': 'Кривые и пружины анимаций Telegram-iOS.',
'ui/ios/IosNotificationWarning.java': '«!» на вкладке «Настройки» и у «Уведомлений» при запрещённых уведомлениях и т.п., как в iOS.',
'ui/ios/IosSegmentedTitleView.java': 'Переключатель в заголовке панели («Все | Пропущ.» в звонках).',
'ui/ios/IosShapes.java': 'Скругления iOS: круговые и «continuous» (squircle).',
'ui/ios/IosStrings.java': 'Слой iOS-надписей (официальный пакет «ios») поверх андроидного языкового пакета, строчный режим.',
'ui/ios/IosThemeData.java': 'СГЕНЕРИРОВАН: акцентные палитры и обои встроенных тем iOS.',
'ui/ios/IosThemes.java': 'Встроенные темы iOS на движке тем Android.',
'ui/ios/IosUiScale.java': '«Масштаб интерфейса» (iPhone 393 / Pro Max 440 pt / свой) — подмена плотности экрана.',
'ui/ios/chat/IosAttach.java': 'Панель вложений в стиле iOS (стеклянная панель, сетка медиа).',
'ui/ios/chat/IosBubbleCheckDrawable.java': 'Галочки статуса в пузыре сообщения, как в iOS.',
'ui/ios/chat/IosChatInput.java': 'Раскладка панели ввода iOS: ＋, поле-капсула, микрофон.',
'ui/ios/chat/IosChatMetrics.java': 'Размеры экрана чата iOS: пузыри, хвостики, отступы, шрифты, высота панели эмодзи.',
'ui/ios/chat/IosContextMenu.java': 'Константы контекстного меню iOS 26: высота пунктов, разделители, подсветка, ширина.',
'ui/ios/chat/IosInputCloseDrawable.java': 'Крестик закрытия панели ответа / правки / пересылки над полем ввода.',
'ui/ios/chatlist/IosChatListMetrics.java': 'Размеры строки списка чатов iOS.',
'ui/ios/chatlist/IosChatListNavBar.java': 'Кнопки шапки списка чатов: стеклянные капсулы «Изм.» и значков.',
'ui/ios/chatlist/IosChatListSwipe.java': 'Свайп-действия строк списка чатов как в iOS (закрепить, без звука, удалить, архив).',
'ui/ios/chatlist/IosStatusChecksDrawable.java': 'Галочки «доставлено/прочитано» в списке чатов.',
'ui/ios/chatlist/IosStoriesMiniView.java': 'Мини-истории слева от «Чаты», когда ряд историй свёрнут.',
'ui/ios/tabbar/IosTabBarLayout.java': 'Математика раскладки таб-бара Telegram-iOS 13.2 (1:1).',
'ui/ios/tabbar/IosTabBarMetrics.java': 'Пиксельные помощники таб-бара (отступы, области захвата стекла).',
'ui/ios/tabbar/IosTabBarView.java': 'Нижний таб-бар iOS со стеклянной линзой, перетаскиванием и пружинами.',
'ui/ios/tabbar/IosTabItemView.java': 'Одна вкладка таб-бара: Lottie-иконка, подпись, бейдж.',
# ui/iosgram — функции
'ui/iosgram/IosgramAccent.java': 'Быстрый акцентный цвет: пресеты iOS или любой цвет.',
'ui/iosgram/IosgramAccentCell.java': 'Ряд кружков акцента под каруселью тем в «Оформлении».',
'ui/iosgram/IosgramAccountAge.java': 'ID и примерная дата регистрации в профиле (по опорным точкам ID→дата).',
'ui/iosgram/IosgramAccountProfiles.java': 'Отдельные настройки приложения (тема, iOS UI, переключатели) для каждого аккаунта.',
'ui/iosgram/IosgramAlertCheck.java': 'Строка с круглой галочкой внутри iOS-алерта.',
'ui/iosgram/IosgramAppIcon.java': 'Иконка приложения iOSgram: белая на чёрном, чёрная на белом или свои цвета.',
'ui/iosgram/IosgramAppIconCell.java': 'Выбор иконки приложения (три плитки).',
'ui/iosgram/IosgramAppIconPalette.java': 'СГЕНЕРИРОВАН (tools/gen_app_icons.py): палитра цветов иконки.',
'ui/iosgram/IosgramAppIconSheet.java': 'Лист «Свои цвета» для иконки с живым предпросмотром.',
'ui/iosgram/IosgramBrowser.java': 'Встроенный браузер в стиле Safari View Controller (F9).',
'ui/iosgram/IosgramCatalogUi.java': 'Общие элементы каталогов стикеров и NFT-подарков.',
'ui/iosgram/IosgramChatMenu.java': 'Пользовательские пункты меню по удержанию чата и меню вкладок.',
'ui/iosgram/IosgramChatMenuActivity.java': 'Экраны правки этих меню (iOS-список с «−»/«＋» и перетаскиванием).',
'ui/iosgram/IosgramCheckerboard.java': 'Шахматка под прозрачными картинками в просмотрщике медиа.',
'ui/iosgram/IosgramColorPicker.java': 'Пикер цвета iOS: сетка, спектр, ползунки, пипетка с лупой, «Применить».',
'ui/iosgram/IosgramConfig.java': 'Хранилище всех флагов iOSgram (версия схемы, защита от повреждений); номер этапа сборки STAGE.',
'ui/iosgram/IosgramCoverCache.java': 'Чёткие обложки музыки из тегов загруженного файла.',
'ui/iosgram/IosgramCrashLog.java': 'Запись последнего вылета и предложение отправить его при следующем запуске.',
'ui/iosgram/IosgramDeleted.java': 'Сохранение сообщений, удалённых собеседником (пометка «удалено»).',
'ui/iosgram/IosgramDiagSheet.java': 'Лист «Проверка соединения» (итоги диагностики прокси строками ✓/✗).',
'ui/iosgram/IosgramDialogStats.java': 'Движок статистики личного диалога (всё считается на устройстве).',
'ui/iosgram/IosgramEditHistory.java': 'Хранение прежних текстов изменённых сообщений.',
'ui/iosgram/IosgramEditHistorySheet.java': 'Лист «История правок».',
'ui/iosgram/IosgramExport.java': 'Движок экспорта диалога: загрузка истории, фильтры, оценка размера.',
'ui/iosgram/IosgramExportSheet.java': 'Лист настроек экспорта со сводкой перед сохранением.',
'ui/iosgram/IosgramExportWriters.java': 'Запись экспорта: HTML (вид чата + поиск + статистика), TXT, PDF, Markdown.',
'ui/iosgram/IosgramFeaturesActivity.java': 'Экран «Функции iOSgram» (все переключатели, по умолчанию выключены).',
'ui/iosgram/IosgramGhost.java': 'Режим призрака: прочитано / печатает / в сети / истории — каждое отдельно.',
'ui/iosgram/IosgramGiftArchive.java': 'Локальный архив подарков (в т.ч. снятых с витрины).',
'ui/iosgram/IosgramGiftArchiveSheet.java': 'Карточка подарка из архива и «Попробовать отправить».',
'ui/iosgram/IosgramGiftCatalogActivity.java': '«Каталог NFT-подарков» в Настройках.',
'ui/iosgram/IosgramHiddenChats.java': 'Ядро скрытых чатов: PBKDF2-SHA256 + AES-GCM, несколько фраз, скрытие везде.',
'ui/iosgram/IosgramHiddenChatsActivity.java': 'Экран открытого набора скрытых чатов, авто-выход.',
'ui/iosgram/IosgramHiddenChatsSetupActivity.java': 'Создание кодовой фразы (Конфиденциальность → «Скрытые чаты»).',
'ui/iosgram/IosgramHiddenInfoView.java': 'Карточка-подсказка скрытых чатов (как в macOS beta).',
'ui/iosgram/IosgramHiddenPickerSheet.java': 'Выбор чатов для скрытия.',
'ui/iosgram/IosgramHiddenSectionsActivity.java': '«Скрыть разделы» (Premium, Звёзды, Business, Подарки, Кошелёк).',
'ui/iosgram/IosgramHints.java': 'Подсказки «новое» (тултип iOS) и бейджи NEW, показываются один раз.',
'ui/iosgram/IosgramLocalPremium.java': '«Локальный Premium» — только на этом устройстве.',
'ui/iosgram/IosgramLyrics.java': 'Текст песни: теги файла или открытая база LRCLIB (синхронный построчно).',
'ui/iosgram/IosgramMarkdown.java': 'Конвертер Markdown → HTML для просмотрщика файлов.',
'ui/iosgram/IosgramMaterial.java': 'Материал стеклянных элементов: размытие / стекло / сплошной.',
'ui/iosgram/IosgramMaterialActivity.java': 'Экран «iOS UI → Материал».',
'ui/iosgram/IosgramMiniPlayerStrip.java': 'Мини-плеер-капсула во вложениях «Музыка».',
'ui/iosgram/IosgramMusicEditSheet.java': 'Правка своей копии трека или альбома (название, исполнитель, обложка).',
'ui/iosgram/IosgramMusicEdits.java': 'Хранение локальных правок треков (файл и сообщение не меняются).',
'ui/iosgram/IosgramMusicGlyph.java': 'Глифы в стиле SF Symbols для экранов «Моя музыка».',
'ui/iosgram/IosgramMusicLibrary.java': 'Библиотека «Моя музыка»: сбор всех треков аккаунта из базы и с сервера.',
'ui/iosgram/IosgramMusicLikes.java': 'Лайки ♥ треков.',
'ui/iosgram/IosgramMusicUi.java': 'Элементы плеера: глифы, ползунок-капсула, живой фон из обложки.',
'ui/iosgram/IosgramMyMusicActivity.java': 'Экраны «Моя музыка» (плейлисты, артисты, альбомы, песни, поиск).',
'ui/iosgram/IosgramNowPlaying.java': '«Сейчас играет» — полноэкранный плеер с текстом песни и очередью.',
'ui/iosgram/IosgramWalReadPool.java': 'Пул read-only соединений SQLite WAL (2 потока) для фоновых чтений без блокировки storageQueue (PERF-17).',
'ui/iosgram/IosgramSafMusic.java': 'Локальная музыка из папок устройства через SAF, авто-плейлисты и экспорт .m3u8/.json.',
'ui/iosgram/IosgramPerfMonitor.java': 'Экранный «Счётчик кадров» (частота, доля рывков).',
'ui/iosgram/IosgramQuickLook.java': 'Просмотрщик файлов в стиле Quick Look (F9).',
'ui/iosgram/IosgramQuickLookContent.java': 'Распознаёт файл и готовит страницу для просмотрщика (md, код, PDF, ZIP, DOCX…).',
'ui/iosgram/IosgramRoundCamera.java': 'Своя камера кружков (Camera2, до 640p/60 fps, быстрый переворот, камера при запуске, фильтры, цвет фронтальной вспышки).',
'ui/iosgram/IosgramRoundCameraControls.java': 'Ползунки зума и экспозиции вокруг кружка и всплывающая подпись (фильтр, цвет вспышки).',
'ui/iosgram/IosgramSegmented.java': 'Сегментный переключатель iOS (UISegmentedControl).',
'ui/iosgram/IosgramSheet.java': 'Компактный лист-форма iOS с заголовком и серым «✕».',
'ui/iosgram/IosgramSpeedScale.java': 'Шкала скорости 0,50–2,00× с шагом 0,05 и «менять высоту тона».',
'ui/iosgram/IosgramStatsCharts.java': 'Графики в стиле Swift Charts.',
'ui/iosgram/IosgramStatsSheet.java': 'Лист «Статистика» диалога.',
'ui/iosgram/IosgramStatsStorageActivity.java': '«Статистика сообщений» в «Данные и память» (хранить ли загруженную историю).',
'ui/iosgram/IosgramStatsWords.java': 'Стоп-слова RU/EN, слова-отрицания, исключения для статистики.',
'ui/iosgram/IosgramStickerCatalogActivity.java': '«Каталог стикеров» и эмодзи с поиском по всем наборам.',
'ui/iosgram/IosgramStickerSizeCell.java': 'Ползунок «Размер стикеров» 50–150 %.',
'ui/iosgram/IosgramTabEditor.java': 'Режим «изм.» таб-бара: тряска, перетаскивание, корзина, «Ещё вкладки».',
'ui/iosgram/IosgramTabMenu.java': 'Меню по удержанию каждой вкладки с пользовательскими пунктами.',
'ui/iosgram/IosgramTabs.java': 'Порядок вкладок с проверкой конфигурации.',
'ui/iosgram/IosgramThemeFromImage.java': '«Тема из картинки»: палитры из картинки, недавние картинки, сохранение темы.',
'ui/iosgram/IosgramUpdateActivity.java': 'Экран «Обновление ПО» iOSgram.',
'ui/iosgram/IosgramUpdates.java': 'Свои обновления по ссылке (APK или JSON-манифест).',
'ui/iosgram/IosgramUserApi.java': 'Применяет свой api_id/api_hash, введённый на телефоне (ключ хранится только на устройстве, в коде его нет).',
'ui/iosgram/IosgramDeletedFilterSheet.java': 'Лист настройки выборочного сохранения удалённых сообщений по чатам.',
'ui/iosgram/IosgramHolidayView.java': 'Сезонные эффекты (снег, сердечки, лепестки и интерактивный паучок на Хэллоуин 31 окт.) с режимом предпросмотра.',
'ui/iosgram/IosgramHttp.java': 'HTTP-клиент с автоматическим проксированием через активный SOCKS5-прокси Telegram.',
'ui/iosgram/IosgramInlineCalc.java': 'Вычисления математических выражений, более 180 мировых и криптовалют, единиц измерения и часовых поясов в поле ввода чата.',
'ui/iosgram/IosgramProfileV2Activity.java': 'Самостоятельный экран «Профиль v2» (ProfileScreen из Telegram для iOS 13.5) с морфингом аватара, карточками и закрепляемыми вкладками медиа.',
'ui/iosgram/IosgramProfileV2Effects.java': 'Визуальный движок «Профиля v2»: перемычка Безье при втягивании аватара, гауссово затухание шапки, клубный режим музыки и 3D-орбиты подарков.',
'ui/iosgram/IosgramProfileV2Views.java': 'Компоненты «Профиля v2»: стеклянные кнопки 44 и 54 dp, капсулы музыки и баланса, карточки iOS 26 и карточка личного канала.',
'ui/iosgram/IosgramLocalData.java': 'Управление локальными базами iOSgram аккаунта (неразрушающий выбор при выходе из аккаунта).',
'ui/iosgram/IosgramMusicBots.java': 'Пользовательские источники поиска музыки (@боты-парсеры, каналы) и поиск альбомов наряду с песнями.',
'ui/iosgram/IosgramMusicSession.java': 'Таймер сна и сохранение позиции воспроизведения музыки между запусками.',
'ui/iosgram/IosgramNoForwards.java': 'Снятие ограничений noforwards для владельцев/админов своих чатов и копирование с пометкой источника.',
'ui/iosgram/IosgramSettingsBackup.java': 'Экспорт и импорт всех настроек iOSgram и iOS UI в JSON-файл.',
'ui/iosgram/IosgramVoiceSpeech.java': 'Локальная офлайн-расшифровка голосовых и видеокружков на устройстве (Vosk RU/EN + MediaCodec).',
'ui/iosgram/IosgramViewerChrome.java': 'Стеклянные кнопки и капсулы просмотрщика и браузера.',
'ui/iosgram/IosgramWsProxy.java': 'Встроенный WS-прокси: запуск ядра (libtgwsproxy.so через JNI libiosgramws.so), режимы, маршруты.',
'ui/iosgram/IosgramWsProxyActivity.java': 'Экран «WS-прокси» в стиле Настроек iOS.',
'ui/iosgram/IosgramDeletedFilterActivity.java': 'Экран выбора чатов для сохранения удалённых сообщений в стиле iOS 26 Inset Grouped.',
'ui/iosgram/IosgramMusicSourcesActivity.java': 'Экран настройки источников музыкальных ботов в стиле iOS 26 Inset Grouped.',
'ui/iosgram/IosgramDeletedFilterActivity.java': 'Экран выбора чатов для сохранения удалённых сообщений в стиле iOS 26 Inset Grouped.',
'ui/iosgram/IosgramMusicSourcesActivity.java': 'Экран настройки источников музыкальных ботов в стиле iOS 26 Inset Grouped.',
'ui/iosgram/IosgramDeletedFilterActivity.java': 'Экран выбора чатов для сохранения удалённых сообщений в стиле iOS 26 Inset Grouped.',
'ui/iosgram/IosgramMusicSourcesActivity.java': 'Экран настройки источников музыкальных ботов в стиле iOS 26 Inset Grouped.',
'ui/iosgram/IosgramWsProxyWatchdog.java': 'Автоперезапуск прокси при зависании или смене сети.',
'ui/iosgram/IosgramAdBlock.java': 'Встроенный блокировщик рекламы и трекеров для браузера iOSgram (160+ рекламных сетей + CSS-скрытие баннеров).',
'ui/iosgram/IosgramComposerQuickPopup.java': 'Быстрая стеклянная панель 5 недавних стикеров и 5 последних фото/видео из галереи по удержанию кнопок ввода.',
'ui/iosgram/IosgramMiniAppTabFragment.java': 'Вкладка таб-бара Mini App / веб-приложения по пользовательской ссылке.',
'ui/iosgram/IosgramMiniAppTabSheet.java': 'Лист настройки вкладки Mini App (ссылка, название, сетка из 36 иконок SF Symbols без подписей).',
'ui/iosgram/IosgramTabGlyph.java': 'Векторные иконки SF Symbols для кастомных вкладок таб-бара («Новости» и 36 значков Mini App).',
'ui/iosgram/IosgramPhoneCountry.java': 'Определение страны и флага по коду номера телефона E.164 для профилей, контактов и регионального конвертера.',
'ui/iosgram/IosgramSafetyGuard.java': 'Быстрая локальная проверка ссылок и файлов (.apk, .zip, .html, омоглифы) на вредоносность и фишинг.',
'ui/iosgram/IosgramSavedTabFragment.java': 'Вкладка таб-бара «Избранное» со стеклянной шапкой, быстрой заметкой и фильтрами.',
'ui/iosgram/IosgramScreenshotSheet.java': 'Шит «Создать скриншот»: обои чата или градиент, цвета темы и размер текста Telegram, размытие выделенного текста, скрытие имён/аватаров/времени/контактов, экспорт PNG.',
'ui/iosgram/IosgramBotTerminalView.java': 'Терминал бота во вкладке мини-приложения: переписка с ботом без веб-приложения, inline-кнопки, команды, поле ввода.',
'ui/iosgram/IosgramSearchTags.java': 'Быстрые поисковые /-теги в стиле команд ботов (/admin, /owner, /muted, /unread и др.) со всплывающим автодополнением.',
'ui/iosgram/IosgramSharedMediaFilters.java': 'Фильтры «Общих медиа» по отправителю, подтипам файлов/голосовых и локальному кэшу.',
'ui/iosgram/IosgramVpnProxyGuard.java': 'Автоматическое отключение прокси при активном системном VPN и возврат прокси после отключения VPN.',
'ui/iosgram/IosgramWrappedSheet.java': 'Интерактивные 6-слайдовые «Итоги года» (Wrapped) по всем чатам аккаунта с экспортом карточки PNG.',
}
TOOLS = {
'apply_overlay.sh': 'Накладывает overlay (patches + files) на чистый клон Telegram Android.',
'autobuild.sh': 'Локальная автосборка: APK + update.json для «Обновления ПО».',
'bootstrap.sh': 'Полное восстановление с нуля: среда сборки, клон апстрима нужного коммита с сабмодулями, overlay.',
'build_apk.sh': 'Сборка APK (arm64-v8a) → builds/iOSgram-<этап>-arm64.apk; подпись со сменой ключа (keys/); натив собирается один раз и кэшируется.',
'build_wsproxy.sh': 'Сборка ядра WS-прокси (Go) в libtgwsproxy.so и JNI-моста libiosgramws.so.',
'extract_ios_theme.py': 'Вычисляет темы Telegram-iOS (Swift) в JSON-таблицы токенов.',
'fetch_langpacks.py': 'Скачивает облачные языковые пакеты ios/android (Telethon).',
'gen_android_themes.py': 'Генерирует IosColorTokens/IosThemeData и .attheme из токенов iOS.',
'gen_app_icons.py': 'Генерирует иконки приложения iOSgram (mipmap) и палитру.',
'gen_ios_strings.py': 'Генерирует слой iOS-надписей assets/ios_strings/<язык>.txt.',
'gen_lowercase_langpack.py': 'Генерирует языковой файл «Русский (iOS, строчные)».',
'gen_music_glyphs.py': 'Векторные глифы «Моей музыки» из iOS-ассетов.',
'gen_plural_fallback.py': 'Формы множественного числа для iOS-надписей.',
'make_source_zip.sh': 'Собирает этот архив исходников (вызывается из save_overlay.sh) и README к нему.',
'zip/gen_readme.py': 'Генератор README.md архива (список файлов с описаниями).',
'zip/readme_head.md': 'Начало README.md архива: суть, функции, сборка, ключи.',
'javac_check.sh': 'Быстрая проверка компиляции Java (без сборки APK).',
'pdf2vector.py': 'Конвертер iOS-иконок PDF → Android VectorDrawable.',
'pdftrace.py': 'Трассировщик PDF для pdf2vector.py.',
'restore_sources.sh': 'Клонирует исходники Telegram-iOS и Android, справочный APK и инструменты (jadx, ffmpeg).',
'save_overlay.sh': 'Сохраняет изменения клона обратно в overlay (patch + новые файлы) и пересобирает архив исходников.',
'save_wip.sh': 'Промежуточное сохранение текущей правки в research/wip.patch.',
'setup_build_env.sh': 'Ставит JDK 17, Android SDK 36, NDK 27, CMake (как Dockerfile DrKLO).',
'verify_vectors.py': 'Визуальная проверка сконвертированных векторов против PDF.',
'wsproxy_e2e.sh': 'Сквозной тест ядра WS-прокси на Linux (эмулирует клиент Telegram).',
'wsproxy_e2e/iosgram_e2e_test.go': 'Go-тест для wsproxy_e2e.sh.',
'wsproxy_jni.c': 'JNI-мост между Java (IosgramWsProxy) и Go-ядром прокси.',
}
UP = {
'AndroidManifest.xml': 'Манифест: экраны iOSgram, альтернативные иконки (activity-alias), имя приложения.',
'DispatchQueuePriority.java': 'Приоритет очередей (оптимизация 31i).',
'TMessagesProj/build.gradle': 'Сборка модуля: подключение шрифтового плагина, prebuilt-натив.',
'TMessagesProj_App/build.gradle': 'Сборка приложения: applicationId/имя, prebuilt-натив, подпись.',
'TMessagesProj_App/google-services.json': 'Firebase-конфиг под наш applicationId.',
'buildSrc/src/main/kotlin/org/telegram/plugin/TelegramBuildPlugin.kt': 'Плагин сборки: регистрирует IosFontTransform.',
}
UPDIR = {  # роль файла в Telegram по имени
'AndroidUtilities':'общие утилиты Android','ApplicationLoader':'старт приложения','BuildVars':'параметры сборки','DispatchQueuePoolBackground':'фоновые потоки',
'FileLoadOperation':'загрузка файлов (ускорение F7.4)','FileLoader':'загрузчик файлов','ImageLoader':'декодирование картинок','ImageReceiver':'показ картинок/аватарок',
'LiteMode':'режим энергосбережения','LocaleController':'языки и строки','MediaController':'медиа и музыка','MediaDataController':'стикеры, эмодзи, черновики',
'MessageObject':'модель сообщения','MessagesController':'логика сообщений и чатов','MessagesStorage':'локальная база','MusicPlayerService':'служба плеера',
'NotificationCenter':'шина событий','NotificationsController':'уведомления','ScreenReceiver':'блокировка экрана','SharedConfig':'общие настройки','SvgHelper':'SVG',
'TranslateController':'перевод','UserConfig':'аккаунты','Browser':'открытие ссылок','Camera2Session':'камера Camera2','BitmapsCache':'кэш кадров анимаций',
'RenderNodeEffects':'эффекты RenderNode','SearchTextWatcher':'поиск',
'ActionBar':'шапка экрана','ActionBarLayout':'навигация между экранами (push/pop)','ActionBarMenu':'меню шапки','ActionBarMenuItem':'кнопка меню шапки',
'ActionBarMenuSubItem':'пункт всплывающего меню','ActionBarPopupWindow':'всплывающее меню','AlertDialog':'алерты','BackDrawable':'стрелка назад','BottomSheet':'шторки',
'DrawerLayoutContainer':'контейнер экранов','EmojiThemes':'темы чатов','MessageDrawable':'пузырь сообщения','SimpleActionBar':'простая шапка','SimpleActionBarMenu':'меню простой шапки',
'SimpleActionBarMenuOverlay':'оверлей меню','SimpleTextView':'текст','Theme':'темы и цвета','ThemeBind':'привязка цветов',
'ChatActivity':'экран чата','DialogsActivity':'список чатов','ProfileActivity':'профиль','SettingsActivity':'настройки','ThemeActivity':'«Оформление»','LaunchActivity':'главная активность',
'MainTabsActivity':'нижние вкладки','LoginActivity':'вход','PhotoViewer':'просмотрщик медиа','ArticleViewer':'Instant View / .md','ChatEditActivity':'«Изменить» канала/группы',
'ChannelCreateActivity':'создание канала','ChatEditTypeActivity':'тип канала/группы','ContactsActivity':'контакты','CallLogActivity':'звонки','DataSettingsActivity':'«Данные и память»',
'FiltersSetupActivity':'папки','GroupCreateActivity':'создание группы','GroupCreateFinalActivity':'создание группы (шаг 2)','IntroActivity':'онбординг','LanguageSelectActivity':'выбор языка',
'LauncherIconController':'иконки приложения','LinkManager':'ссылки','LogoutActivity':'выход','NotificationPermissionDialog':'запрос уведомлений','NotificationsSettingsActivity':'уведомления',
'PasscodeActivity':'код-пароль','PeerColorActivity':'цвет имени/профиля','PhotoPickerActivity':'выбор фото','PopupNotificationActivity':'всплывающие уведомления','PremiumPreviewFragment':'Premium',
'PrivacySettingsActivity':'конфиденциальность','ProxyListActivity':'прокси','SelectAnimatedEmojiDialog':'выбор эмодзи-статуса','SessionBottomSheet':'сеанс','SessionsActivity':'устройства',
'ShareActivity':'поделиться','StickersActivity':'стикеры','ThemePreviewActivity':'предпросмотр темы/обоев','TopicCreateFragment':'новая тема форума','TopicsFragment':'темы форума',
'TwoStepVerificationActivity':'облачный пароль','TwoStepVerificationSetupActivity':'настройка облачного пароля','UserInfoActivity':'информация пользователя','UsersSelectActivity':'выбор чатов',
'ViewPagerActivity':'пейджер','VoIPFragment':'экран звонка','ActionIntroActivity':'вводные экраны','BasePermissionsActivity':'разрешения','ChooseChannelFragment':'выбор канала',
'CodeFieldContainer':'поле кода','DefaultThemesPreviewCell':'превью тем','ExternalActionActivity':'внешние действия',
'ChatActivityEnterView':'панель ввода','EmojiView':'панель эмодзи/стикеров/GIF','ChatAttachAlert':'вложения','AlertsCreator':'фабрика алертов','ItemOptions':'всплывающие меню',
'RecyclerListView':'список','SharedMediaLayout':'общие медиа','ShareAlert':'окно «Поделиться»','AudioPlayerAlert':'плеер музыки','FilterTabsView':'полоса папок','ChatAvatarContainer':'заголовок чата',
'UndoView':'плашка «Отменить»','Bulletin':'плашки','Switch':'переключатель','SizeNotifierFrameLayout':'корень экрана (клавиатура)','PasscodeView':'экран блокировки',
}
def updesc(path):
    if path in UP: return UP[path]
    base = os.path.basename(path); name = base.rsplit('.',1)[0]
    if '/res/mipmap' in path: return 'иконка приложения iOSgram'
    if base == 'strings.xml': return 'название приложения iOSgram'
    if base == 'styles.xml': return 'стили (тёмный фон, системные панели)'
    role = UPDIR.get(name)
    if not role:
        if '/Cells/' in path: role = 'ячейка списка'
        elif '/Stories/' in path: role = 'истории / камера историй'
        elif '/blur3/' in path or '/glass/' in path: role = 'движок стекла и размытия'
        elif '/voip/' in path: role = 'звонки'
        elif '/Premium/' in path: role = 'выбор пользователей (Premium/boost)'
        elif '/bots/' in path or '/web/' in path: role = 'мини-приложения'
        elif '/Gifts/' in path or '/Stars/' in path: role = 'подарки / звёзды'
        elif '/Adapters/' in path: role = 'адаптер списка'
        else: role = 'компонент интерфейса'
    return role + ' — доработки под iOS / функции iOSgram'

L = []
w = L.append
w(open(os.path.join(os.path.dirname(__file__), 'readme_head.md'), encoding='utf-8').read())
w('\n## 5. Файлы архива\n')
w('Пути — от корня архива `tg-ios2android/`.\n')
w('\n### 5.1. Корень\n')
for f, d in [
 ('README.md', 'Этот файл: суть форка, функции, сборка, список файлов.'),
 ('ОТСТУПЛЕНИЯ_ОТ_IOS.md', 'Где интерфейс осознанно отличается от Telegram iOS и почему.'),
 ('ИСТОРИЯ_ПРОЕКТА.md', 'История проекта по этапам (что делалось в каждой сборке).'),
 ('keys/iosgram-release.jks', 'ЗАКРЫТЫЙ ключ подписи iOSgram (с 31m). Не публиковать. Потеря = обновлять iOSgram больше нельзя (только переустановка с потерей локальных данных).'),
 ('keys/iosgram-release.password', 'Пароль к нему (хранилище и ключ, alias iosgram).'),
 ('keys/iosgram-lineage.bin', 'Подтверждение смены ключа: старый публичный → новый закрытый (у старого rollback=false).'),
 ('release.keystore', 'Старый ПУБЛИЧНЫЙ ключ из репозитория Telegram (alias androidkey, пароли android). Нужен для цепочки смены ключа и подписи для Android < 9.'),
 ('README_KESTORE.txt', 'Параметры старого ключа.'),
 ('отчёты/ОТЧЁТ_*.md', 'Отчёты по каждой сборке (29k … 31l).'),
]: w(f'- `{f}` — {d}\n')
w('\n### 5.2. `overlay/` — весь код форка (то, что накладывается на Telegram Android)\n')
w('- `overlay/patches/0001-upstream.patch` — все изменения в существующих файлах Telegram Android (git diff от коммита 21f7d109, 13.2.2). Применяется `tools/apply_overlay.sh`.\n')
w('- `overlay/files/` — все новые файлы (наш код, шрифты, иконки, ресурсы). Копируются в дерево как есть.\n')
files_root = os.path.join(ROOT, 'overlay/files')
allf = []
for dp, dn, fn in os.walk(files_root):
    for f in fn: allf.append(os.path.relpath(os.path.join(dp, f), files_root))
code = sorted(p for p in allf if p.endswith(('.java', '.kt', '.agsl')))
w('\n#### Наш код (overlay/files/…)\n\n| Файл | Что делает |\n|---|---|\n')
for p in code:
    k = p.replace(J, '')
    if p.endswith('IosFontTransform.kt'): d = 'Плагин сборки: в байткоде подменяет системные шрифты на SF Pro (надёжнее, чем подмена во время работы).'
    elif p.endswith('.agsl'): d = 'AGSL-шейдер линзы жидкого стекла (Android 13+).'
    else: d = OUR.get(k, '')
    if not d: print('NO DESC', k, file=sys.stderr)
    w(f'| `{k if k != p else p}` | {d} |\n')
w('\n(`ui/…` = `TMessagesProj/src/main/java/org/telegram/ui/…`)\n')
res = [p for p in allf if p not in code]
groups = collections.OrderedDict()
def g(p):
    b = os.path.basename(p)
    if '/res/drawable' in p and b.startswith('ios_'): return ('res/drawable*/ios_*.xml', 'Иконки Telegram-iOS, сконвертированные из PDF в векторы (tools/pdf2vector.py): меню, списки, чат, плеер и т.д.')
    if '/res/drawable' in p and b.startswith('iosgram_'): return ('res/drawable*/iosgram_*', 'Иконки функций iOSgram (настройки, музыка, меню).')
    if '/res/drawable' in p: return ('res/drawable*/ (прочие)', 'Прочие векторные/растровые ресурсы iOS-вида (фоны, маски, глифы).')
    if '/res/mipmap' in p: return ('res/mipmap*/', 'Альтернативные иконки приложения iOSgram (tools/gen_app_icons.py).')
    if '/assets/fonts/sf/' in p: return ('assets/fonts/sf/', 'Шрифты SF Pro Text / Display / Rounded / Mono (лицензия Apple — fonts-src/).')
    if '/res/font/' in p: return ('res/font/', 'SF Pro для XML-разметки и тем (те же шрифты, что в assets).')
    if '/assets/ios_strings/' in p: return ('assets/ios_strings/', 'iOS-надписи для 19 языков и формы множественного числа (tools/gen_ios_strings.py).')
    if '/res/raw/' in p: return ('res/raw/', 'Lottie-анимации иконок, шейдер, звуки iOS-вида.')
    if '/assets/' in p: return ('assets/ (прочее)', 'Темы .attheme iOS и прочие данные.')
    if '/res/values' in p: return ('res/values*/', 'Цвета/шрифтовые семейства iOS.')
    return ('прочее', 'Прочие файлы.')
for p in res:
    k, d = g(p); groups.setdefault(k, [d, []])[1].append(p)
w('\n#### Ресурсы (overlay/files/TMessagesProj/src/main/…)\n\n| Папка / шаблон | Файлов | Что это |\n|---|---|---|\n')
for k, (d, ps) in groups.items(): w(f'| `{k}` | {len(ps)} | {d} |\n')
w('\nПолные имена ресурсов: `overlay/FILES.txt`.\n')
w('\n### 5.3. Файлы Telegram Android, изменённые патчем\n')
w('Все правки — в `overlay/patches/0001-upstream.patch`. Готовые изменённые файлы целиком появляются после `tools/bootstrap.sh` в `~/.cache/repos/android` (оригинал для сравнения — коммит 21f7d109 на GitHub DrKLO/Telegram). В скобках — сколько строк изменено.\n\n| Файл | Роль в Telegram и что изменено |\n|---|---|\n')
ns = dict(l.rstrip('\n').split('\t') for l in open(os.path.join(os.path.dirname(__file__), 'numstat.tsv'), encoding='utf-8'))
for p in sorted(open(os.path.join(os.path.dirname(__file__), 'modified.txt'), encoding='utf-8').read().split()):
    short = p.replace(J, '').replace('TMessagesProj/src/main/', '')
    w(f'| `{short}` ({ns.get(p, "?")}) | {updesc(short)} |\n')
w('\n(`ui/…`, `messenger/…` = `TMessagesProj/src/main/java/org/telegram/…`; `res/…` = `TMessagesProj/src/main/res/…`)\n')
w('\n### 5.4. `tools/` — скрипты\n\n| Файл | Что делает |\n|---|---|\n')
for k in sorted(TOOLS): w(f'| `tools/{k}` | {TOOLS[k]} |\n')
w('\n### 5.5. Прочие папки\n\n| Папка | Что это |\n|---|---|\n')
for k, d in [
 ('langpacks/', 'Языковые файлы «Русский (iOS, строчные)»: все слова строчные / только первое (применяются в Telegram через «Применить файл локализации»).'),
 ('fonts-src/', 'Лицензии и копирайты шрифтов SF Pro / SF Mono.'),
 ('research/MISMATCHES.md', 'Журнал несовпадений с iOS по этапам (🔒 — сознательные).'),
 ('research/IOSGRAM_FEATURES_TODO.md', 'Чеклист функций iOSgram (F0–F9) с описанием реализации.'),
 ('research/STAGE*_REPORT.md, STAGE*_TODO.md', 'Технические отчёты и планы этапов (какие исходники iOS, какие классы, какие числа).'),
 ('research/AUTOBUILD_LOCAL.md', 'Как устроена локальная автосборка.'),
 ('research/design-system/', 'Описание дизайн-системы порта, сопоставление тем, индекс иконок.'),
 ('research/ios-theme-tokens/', 'Цветовые токены тем Telegram-iOS в JSON (вход для gen_android_themes.py).'),
 ('research/strings/', 'Карта ключей iOS ↔ Android (ios_key_map.tsv) и языковые данные.'),
 ('research/visual/', 'Эталонные скриншоты iOS (App Store 13.3 и др.) для замеров.'),
 ('research/ios-internal-docs/', 'Заметки разработчиков из репозитория Telegram-iOS (стекло, навигация, списки).'),
 ('research/static-glass-ref/, tabbar/, chatlist/, icon/, hidden_chats/', 'Эталоны и заготовки: стекло, таб-бар, список чатов (копии исходных классов до правок), исходник иконки, скриншот скрытых чатов macOS.'),
]: w(f'| `{k}` | {d} |\n')
open(OUT, 'w', encoding='utf-8').write(''.join(L))
print('README', OUT, len(''.join(L)))
