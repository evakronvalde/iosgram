package org.telegram.ui.iosgram.assistant;

import android.app.Activity;
import android.os.Build;
import android.text.TextUtils;

import org.telegram.messenger.BuildVars;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.DataSettingsActivity;
import org.telegram.ui.Dictation.SpeechSettingsActivity;
import org.telegram.ui.FiltersSetupActivity;
import org.telegram.ui.LanguageSelectActivity;
import org.telegram.ui.LiteModeSettingsActivity;
import org.telegram.ui.NewsActivity;
import org.telegram.ui.NotificationsSettingsActivity;
import org.telegram.ui.PrivacySettingsActivity;
import org.telegram.ui.StickersActivity;
import org.telegram.ui.ThemeActivity;
import org.telegram.ui.iosgram.IosgramAccountAge;
import org.telegram.ui.iosgram.IosgramAdBlock;
import org.telegram.ui.iosgram.IosgramByeDpiActivity;
import org.telegram.ui.iosgram.IosgramChatMenuActivity;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramCrashLog;
import org.telegram.ui.iosgram.IosgramDeleted;
import org.telegram.ui.iosgram.IosgramDpiBypass;
import org.telegram.ui.iosgram.IosgramEditHistory;
import org.telegram.ui.iosgram.IosgramFeaturesActivity;
import org.telegram.ui.iosgram.IosgramGhost;
import org.telegram.ui.iosgram.IosgramGiftCatalogActivity;
import org.telegram.ui.iosgram.IosgramHiddenChatsSetupActivity;
import org.telegram.ui.iosgram.IosgramHiddenSectionsActivity;
import org.telegram.ui.iosgram.IosgramLangCustomizerActivity;
import org.telegram.ui.iosgram.IosgramLocalPremium;
import org.telegram.ui.iosgram.IosgramMaterialActivity;
import org.telegram.ui.iosgram.IosgramMusicSourcesActivity;
import org.telegram.ui.iosgram.IosgramMyMusicActivity;
import org.telegram.ui.iosgram.IosgramPerfMonitor;
import org.telegram.ui.iosgram.IosgramRoundCamera;
import org.telegram.ui.iosgram.IosgramSafetyGuard;
import org.telegram.ui.iosgram.IosgramStickerCatalogActivity;
import org.telegram.ui.iosgram.IosgramSummaryBanner;
import org.telegram.ui.iosgram.IosgramUpdateActivity;
import org.telegram.ui.iosgram.IosgramVoiceSpeech;
import org.telegram.ui.iosgram.IosgramVpnProxyGuard;
import org.telegram.ui.iosgram.IosgramWrappedSetupSheet;
import org.telegram.ui.iosgram.IosgramWrappedSheet;
import org.telegram.ui.iosgram.IosgramWsProxy;
import org.telegram.ui.iosgram.IosgramWsProxyActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Offline catalog of iOSgram settings, quick toggles, screen openers, and diagnostics.
 */
public final class IosgramAssistantSettingsCatalog {

    private IosgramAssistantSettingsCatalog() {
    }

    public interface BoolGetter {
        boolean get();
    }

    public interface BoolSetter {
        void set(BaseFragment f, int account, boolean value);
    }

    public interface Opener {
        void open(BaseFragment f, int account);
    }

    public static final class Entry {
        public final String id;
        public final String titleRu;
        public final String titleEn;
        public final String descRu;
        public final String descEn;
        public final String[] keywords;
        public final BoolGetter getter;
        public final BoolSetter setter;
        public final Opener opener;

        public Entry(String id, String titleRu, String titleEn, String descRu, String descEn,
                     String[] keywords, BoolGetter getter, BoolSetter setter, Opener opener) {
            this.id = id;
            this.titleRu = titleRu;
            this.titleEn = titleEn;
            this.descRu = descRu;
            this.descEn = descEn;
            this.keywords = keywords;
            this.getter = getter;
            this.setter = setter;
            this.opener = opener;
        }

        public String title() {
            return IosgramConfig.t(titleRu, titleEn);
        }

        public String desc() {
            return IosgramConfig.t(descRu, descEn);
        }

        public boolean isToggle() {
            return getter != null && setter != null;
        }
    }

    private static final ArrayList<Entry> ENTRIES = new ArrayList<>();

    static {
        ENTRIES.add(new Entry(
            "ghost_read",
            "Не читать сообщения (личные)", "Don't read messages (private)",
            "Собеседник не увидит две галочки, пока ты сам не ответишь или не отключишь режим.",
            "Hides read receipts in private chats until you reply or disable ghost mode.",
            new String[]{"призрак", "не читал", "прочтен", "галочк", "невидимк", "ghost", "read receipt", "скрыть прочтен"},
            IosgramGhost::noRead,
            (f, a, v) -> IosgramGhost.set("ghost_read", v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "ghost_read_ch",
            "Не читать группы и каналы", "Don't read groups & channels",
            "Отключает отправку прочтений в группах и каналах.",
            "Suppresses read receipts in groups and channels.",
            new String[]{"не читать канал", "не читать групп", "призрак канал", "ghost channel"},
            IosgramGhost::noReadChannels,
            (f, a, v) -> IosgramGhost.set("ghost_read_channels", v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "ghost_typing",
            "Скрыть «печатает»", "Hide typing status",
            "Не показывает индикаторы набора текста, записи голосовых и отправки фото.",
            "Hides typing, recording, and uploading indicators.",
            new String[]{"печатает", "набирает", "typing", "призрак", "скрыть набор", "записывает"},
            IosgramGhost::noTyping,
            (f, a, v) -> IosgramGhost.set("ghost_typing", v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "ghost_online",
            "Скрыть статус «в сети»", "Hide online status",
            "Скрывает статус «в сети» в режиме призрака.",
            "Suppresses online status updates in ghost mode.",
            new String[]{"онлайн", "в сети", "online", "офлайн", "призрак", "скрыть онлайн"},
            IosgramGhost::noOnline,
            (f, a, v) -> IosgramGhost.set("ghost_online", v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "ghost_stories",
            "Скрыть просмотр историй", "Hide story views",
            "Позволяет смотреть чужие истории без отметки о просмотре.",
            "Suppresses story view notifications.",
            new String[]{"просмотр истор", "анонимно сторис", "анонимно истор", "story view", "призрак"},
            IosgramGhost::noStories,
            (f, a, v) -> IosgramGhost.set("ghost_stories", v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "keep_deleted",
            "Сохранять удалённые сообщения", "Keep deleted messages",
            "Локально оставляет сообщения, удалённые собеседником.",
            "Keeps messages deleted by others on this device.",
            new String[]{"удален", "удалён", "deleted", "сохранять удал", "вернуть сообщ"},
            IosgramDeleted::enabled,
            (f, a, v) -> IosgramDeleted.setEnabled(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "edit_history",
            "История правок сообщений", "Message edit history",
            "Сохраняет прежние версии отредактированных сообщений.",
            "Records previous versions of edited messages.",
            new String[]{"правк", "редактир", "изменен", "edit history", "история измен"},
            IosgramEditHistory::enabled,
            (f, a, v) -> IosgramEditHistory.setEnabled(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "hide_stories",
            "Скрыть истории", "Hide stories",
            "Убирает ленту историй из списка чатов и кольца вокруг аватаров.",
            "Hides the stories bar and avatar rings.",
            new String[]{"скрыть истор", "убрать сторис", "убрать истор", "выключить сторис", "hide stories"},
            IosgramConfig::hideStories,
            (f, a, v) -> {
                IosgramConfig.setHideStories(v);
                for (int i = 0; i < 5; i++) {
                    if (UserConfig.getInstance(i).isClientActivated()) {
                        NotificationCenter.getInstance(i).postNotificationName(NotificationCenter.storiesUpdated);
                        NotificationCenter.getInstance(i).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
                    }
                }
            },
            (f, a) -> f.presentFragment(new IosgramHiddenSectionsActivity())
        ));
        ENTRIES.add(new Entry(
            "lowercase_ui",
            "Лапслок интерфейса (строчные)", "Lowercase UI",
            "Переводит подписи интерфейса iOSgram в строчные буквы.",
            "Displays iOSgram UI strings in lowercase.",
            new String[]{"лапслок интерфейс", "лапслок приложен", "лапслок в тг", "строчные интерфейс", "маленькие буквы в приложен", "lowercase ui"},
            () -> IosgramConfig.getLowercaseMode() != IosgramConfig.LOWERCASE_OFF,
            (f, a, v) -> IosgramConfig.setLowercaseMode(v ? IosgramConfig.LOWERCASE_ALL : IosgramConfig.LOWERCASE_OFF),
            (f, a) -> f.presentFragment(new IosgramLangCustomizerActivity())
        ));
        ENTRIES.add(new Entry(
            "bubble_mode",
            "Пузыри сообщений", "Message bubbles",
            "Включает или убирает классические пузыри вокруг сообщений в чатах.",
            "Toggles bubble or bubbleless message layout.",
            new String[]{"пузыр", "без пузыр", "bubble", "облачк"},
            IosgramConfig::bubbleModeEnabled,
            (f, a, v) -> IosgramConfig.setBubbleModeEnabled(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "serif_font",
            "Шрифт с засечками в чатах", "Serif message font",
            "Переключает текст сообщений на шрифт с засечками.",
            "Uses a serif typeface for chat messages.",
            new String[]{"засечк", "serif", "шрифт сообщ", "шрифт в чатах"},
            IosgramConfig::serifMessageFontEnabled,
            (f, a, v) -> IosgramConfig.setSerifMessageFontEnabled(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "holiday",
            "Праздничные эффекты", "Holiday effects",
            "Снег, гирлянды, сакура, сердечки и другие сезонные эффекты.",
            "Seasonal effects in headers and chat backgrounds.",
            new String[]{"праздн", "снег", "гирлянд", "сакур", "эффект", "holiday", "новый год", "сезон"},
            IosgramConfig::holidayEffectsEnabled,
            (f, a, v) -> IosgramConfig.setHolidayEffectsEnabled(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "confirm_calls",
            "Подтверждение звонков", "Confirm calls",
            "Спрашивает подтверждение перед началом голосового или видеозвонка.",
            "Asks for confirmation before placing a call.",
            new String[]{"звонк", "подтвержд", "confirm call", "случайн"},
            IosgramConfig::confirmCalls,
            (f, a, v) -> IosgramConfig.setConfirmCalls(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "confirm_send",
            "Подтверждение отправки медиа", "Confirm sending media",
            "Показывает подтверждение перед отправкой ГС, стикеров и GIF.",
            "Confirms before sending voice notes, stickers, and GIFs.",
            new String[]{"подтвержд отправ", "случайно отправ", "confirm send"},
            IosgramConfig::confirmSendMedia,
            (f, a, v) -> IosgramConfig.setConfirmSendMedia(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "download_boost",
            "Ускорение загрузок", "Download boost",
            "Увеличивает размер частей и число параллельных потоков скачивания.",
            "Uses larger chunks and parallel requests for faster downloads.",
            new String[]{"ускор", "загрузк", "скорость скач", "download boost", "быстр"},
            IosgramConfig::downloadBoost,
            (f, a, v) -> IosgramConfig.setDownloadBoost(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "hq_avatars",
            "Аватары в высоком качестве", "High-quality avatars",
            "Загружает аватары 640 px в списке чатов вместо 160 px.",
            "Loads 640 px avatars in the chat list.",
            new String[]{"аватар", "качеств", "четк", "чётк", "hq avatar"},
            IosgramConfig::hqAvatars,
            (f, a, v) -> IosgramConfig.setHqAvatars(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "voice_speech",
            "Офлайн-расшифровка речи (Vosk)", "Offline voice transcription",
            "Локальный перевод голосовых и кружков в текст без Telegram Premium.",
            "On-device speech-to-text for voice and video notes.",
            new String[]{"расшифровк", "голос в текст", "vosk", "воск", "транскриб", "voice"},
            IosgramConfig::offlineVoiceSpeechEnabled,
            (f, a, v) -> IosgramConfig.setOfflineVoiceSpeechEnabled(v),
            (f, a) -> {
                if (f.getParentActivity() != null) {
                    IosgramVoiceSpeech.showSettingsSheet(f.getParentActivity(), null);
                }
            }
        ));
        ENTRIES.add(new Entry(
            "inline_calc",
            "Встроенный калькулятор", "Inline calculator",
            "Считает выражения, валюты, единицы и часовые пояса прямо в поле ввода.",
            "Evaluates math, currencies, units, and timezones in the input bar.",
            new String[]{"калькулятор", "вычисл", "конвертер", "calc"},
            IosgramConfig::inlineCalcEnabled,
            (f, a, v) -> IosgramConfig.setInlineCalcEnabled(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "adblock",
            "Блокировщик рекламы в браузере", "Browser AdBlock",
            "Режет рекламные и трекинговые скрипты во встроенном браузере iOSgram.",
            "Blocks ads and trackers inside the built-in browser.",
            new String[]{"реклам", "adblock", "адблок", "трекер", "браузер"},
            IosgramAdBlock::enabled,
            (f, a, v) -> IosgramAdBlock.setEnabled(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "safety_guard",
            "Проверка ссылок и файлов", "Link & file safety guard",
            "Предупреждает о подозрительных ссылках и вложениях.",
            "Warns about suspicious links and attachments.",
            new String[]{"безопасн", "фишинг", "проверк ссыл", "угроз", "safety"},
            IosgramSafetyGuard::enabled,
            (f, a, v) -> IosgramSafetyGuard.setEnabled(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "local_premium",
            "Локальный Premium", "Local Premium",
            "Включает клиентские функции Premium (видно только тебе).",
            "Enables client-side Premium perks on this device only.",
            new String[]{"премиум", "premium", "локальн премиум"},
            IosgramLocalPremium::enabled,
            (f, a, v) -> IosgramLocalPremium.setEnabled(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "round_camera",
            "Улучшенная камера кружков", "Enhanced round camera",
            "60 FPS, стабилизация, быстрое переключение камер и слайдеры.",
            "60 FPS, stabilization, fast flip, and manual sliders.",
            new String[]{"кружк", "камер", "60 fps", "round camera"},
            IosgramRoundCamera::enabled,
            (f, a, v) -> IosgramRoundCamera.setEnabled(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "account_age",
            "ID и дата регистрации", "ID and join date",
            "Показывает примерную дату регистрации и ID при удержании @username.",
            "Shows estimated join date and ID on holding @username.",
            new String[]{"дата регистр", "возраст аккаунт", "айди", "show id", "account age"},
            IosgramAccountAge::enabled,
            (f, a, v) -> IosgramAccountAge.setEnabled(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "tab_swipe",
            "Свайп между вкладками", "Swipe between tabs",
            "Переключение нижних вкладок горизонтальным свайпом.",
            "Horizontal swipe switching between bottom tabs.",
            new String[]{"свайп вклад", "вкладк", "tab swipe"},
            IosgramConfig::isTabSwipeEnabled,
            (f, a, v) -> IosgramConfig.setTabSwipeEnabled(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "char_counter",
            "Счётчик символов", "Character counter",
            "Показывает число символов при наборе сообщения.",
            "Displays a character counter in the composer.",
            new String[]{"счетчик", "счётчик", "символ", "char count"},
            IosgramConfig::inputCharCounter,
            (f, a, v) -> IosgramConfig.setInputCharCounter(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "perf_hud",
            "Монитор FPS", "FPS monitor",
            "Показывает счётчик кадров поверх интерфейса.",
            "Shows a live FPS overlay.",
            new String[]{"fps", "фпс", "кадр", "производительн"},
            IosgramPerfMonitor::enabled,
            (f, a, v) -> {
                final Activity act = f.getParentActivity();
                if (act != null) IosgramPerfMonitor.setEnabled(v, act);
            },
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "vpn_guard",
            "Защита VPN и прокси", "VPN / proxy guard",
            "Контролирует работу прокси при активном VPN.",
            "Coordinates proxy handling when a VPN is active.",
            new String[]{"vpn", "впн", "защита прокси"},
            IosgramVpnProxyGuard::enabled,
            (f, a, v) -> IosgramVpnProxyGuard.setEnabled(v),
            (f, a) -> f.presentFragment(new IosgramWsProxyActivity())
        ));
        ENTRIES.add(new Entry(
            "summary_banner",
            "Баннер сводок", "Summary banner",
            "Напоминания о готовых сводках дня/недели/месяца в списке чатов.",
            "Shows periodic summary banners in the chat list.",
            new String[]{"баннер сводок", "сводк баннер"},
            IosgramSummaryBanner::isEnabled,
            (f, a, v) -> IosgramSummaryBanner.setEnabled(v),
            (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));

        // ---- Screens (non-toggle openers) ----
        ENTRIES.add(new Entry(
            "screen_features", "Функции iOSgram", "iOSgram Features",
            "Главный экран всех настроек и модулей iOSgram.", "All iOSgram features and switches.",
            new String[]{"функции iosgram", "все настройки", "настройки iosgram"},
            null, null, (f, a) -> f.presentFragment(new IosgramFeaturesActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_music", "Моя музыка", "My Music",
            "Все треки, альбомы, плейлисты и любимые песни.", "Tracks, albums, playlists, and likes.",
            new String[]{"моя музыка", "плейлист", "медиатек", "my music"},
            null, null, (f, a) -> f.presentFragment(new IosgramMyMusicActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_music_sources", "Источники музыки и прокси", "Music sources & proxy",
            "Настройка YouTube, SoundCloud, VK, Yandex и внешнего HTTP-прокси.",
            "Configure music providers and external HTTP proxy.",
            new String[]{"источники музык", "прокси музык", "youtube music", "soundcloud"},
            null, null, (f, a) -> f.presentFragment(new IosgramMusicSourcesActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_wsproxy", "Прокси и WARP (WS-Proxy)", "Proxy & WARP (WS-Proxy)",
            "Встроенный обход и маршрутизация Telegram (Auto, WARP, Cloudflare, Worker).",
            "Built-in Telegram proxy routing (Auto, WARP, Cloudflare, Worker).",
            new String[]{"прокси", "proxy", "warp", "варп", "обход", "блокировк", "cloudflare", "wsproxy", "не грузит", "связь"},
            null, null, (f, a) -> f.presentFragment(new IosgramWsProxyActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_byedpi", "ByeDPI (обход DPI)", "ByeDPI (DPI bypass)",
            "Стратегии обхода DPI для внешних сервисов и музыки.",
            "DPI bypass strategies for external HTTP and music.",
            new String[]{"byedpi", "dpi", "дпи", "байдипи"},
            null, null, (f, a) -> f.presentFragment(new IosgramByeDpiActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_material", "Материал и стекло (Liquid Glass)", "Material & Liquid Glass",
            "Переключение между Glass и Classic оформлением iOS.",
            "Switch between Liquid Glass and Classic iOS material.",
            new String[]{"стекло", "glass", "материал", "блюр", "оформлен", "размыт"},
            null, null, (f, a) -> f.presentFragment(new IosgramMaterialActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_hidden_chats", "Скрытые чаты", "Hidden chats",
            "Чаты, открывающиеся по секретной фразе в поиске.",
            "Chats unlocked by a secret phrase.",
            new String[]{"скрытые чат", "секретная фраз", "hidden chat"},
            null, null, (f, a) -> f.presentFragment(new IosgramHiddenChatsSetupActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_hidden_sections", "Скрыть разделы", "Hide sections",
            "Скрытие Premium, Звёзд, Подарков, Кошелька, историй и строк настроек.",
            "Hide Premium, Stars, Gifts, Wallet, stories, and Settings rows.",
            new String[]{"скрыть раздел", "звезд", "звёзд", "кошелек", "кошелёк", "убрать раздел"},
            null, null, (f, a) -> f.presentFragment(new IosgramHiddenSectionsActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_lang_custom", "Свой язык (редактор строк)", "Custom language editor",
            "Переименование вкладок и настройка регистра интерфейса.",
            "Rename tabs and adjust UI casing.",
            new String[]{"свой язык", "переименовать вклад", "редактор строк"},
            null, null, (f, a) -> f.presentFragment(new IosgramLangCustomizerActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_stickers", "Каталог стикеров", "Sticker catalog",
            "Встроенный каталог стикеров iOSgram.", "Built-in sticker catalog.",
            new String[]{"каталог стикер", "найти стикер"},
            null, null, (f, a) -> f.presentFragment(new IosgramStickerCatalogActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_gifts", "Каталог подарков", "Gift catalog",
            "Встроенный каталог подарков.", "Built-in gift catalog.",
            new String[]{"каталог подарк", "подарк"},
            null, null, (f, a) -> f.presentFragment(new IosgramGiftCatalogActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_updates", "Обновление ПО", "Software Update",
            "Проверка и установка новых версий iOSgram.", "Check and install iOSgram updates.",
            new String[]{"обновлен", "update", "новая версия", "релиз"},
            null, null, (f, a) -> f.presentFragment(new IosgramUpdateActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_wrapped", "Итоги года (Wrapped)", "Year in Review (Wrapped)",
            "Твои карточки статистики за год.", "Your yearly Wrapped story cards.",
            new String[]{"итоги года", "wrapped", "враппед", "статистик года"},
            null, null, (f, a) -> {
                if (f.getParentActivity() != null) new IosgramWrappedSheet(f.getParentActivity(), a).show();
            }
        ));
        ENTRIES.add(new Entry(
            "screen_wrapped_ai", "Ключи ИИ для Итогов года", "Wrapped AI keys",
            "Настройка ключей Gemini, Z.AI GLM, OpenRouter, Groq и Cloudflare для сводок.",
            "Manage AI keys used by Year in Review.",
            new String[]{"ключи итогов", "ии итог", "wrapped ai"},
            null, null, (f, a) -> f.presentFragment(new IosgramWrappedSetupSheet.SettingsFragment(null))
        ));
        ENTRIES.add(new Entry(
            "screen_chat_menu", "Меню чата и вкладок", "Chat & tab menus",
            "Настройка пунктов долгого нажатия.", "Customize hold menus for chats and tabs.",
            new String[]{"меню чата", "меню вклад", "долг нажати"},
            null, null, (f, a) -> f.presentFragment(new IosgramChatMenuActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_news", "Лента новостей каналов", "Channel news feed",
            "Единая лента постов из выбранных каналов.", "Unified feed of channel posts.",
            new String[]{"лента новост", "новости канал", "news feed"},
            null, null, (f, a) -> f.presentFragment(new NewsActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_privacy", "Конфиденциальность", "Privacy & Security",
            "Стандартные настройки приватности Telegram.", "Standard Telegram privacy settings.",
            new String[]{"конфиденциальн", "приватн", "пароль", "сеанс", "privacy"},
            null, null, (f, a) -> f.presentFragment(new PrivacySettingsActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_theme", "Оформление и темы", "Appearance & Themes",
            "Темы, обои, акценты и ночной режим.", "Themes, wallpapers, accents, and night mode.",
            new String[]{"темы", "обои", "ночной режим", "акцент", "appearance"},
            null, null, (f, a) -> f.presentFragment(new ThemeActivity(ThemeActivity.THEME_TYPE_BASIC))
        ));
        ENTRIES.add(new Entry(
            "screen_data", "Данные и память (кэш)", "Data & Storage",
            "Очистка кэша, автозагрузка и сеть.", "Cache cleanup, auto-download, and network.",
            new String[]{"кэш", "кеш", "память", "очистить кэш", "данные", "storage", "cache"},
            null, null, (f, a) -> f.presentFragment(new DataSettingsActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_notif", "Уведомления и звуки", "Notifications & Sounds",
            "Звуки, вибрация и бейджи.", "Sounds, vibration, and badges.",
            new String[]{"уведомлен", "звук", "вибрац", "notification"},
            null, null, (f, a) -> f.presentFragment(new NotificationsSettingsActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_folders", "Папки с чатами", "Chat Folders",
            "Группировка чатов по папкам.", "Organize chats into folders.",
            new String[]{"папки", "папок", "folder"},
            null, null, (f, a) -> f.presentFragment(new FiltersSetupActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_lang", "Язык", "Language",
            "Выбор языка интерфейса и перевода.", "App language and translation settings.",
            new String[]{"язык", "language"},
            null, null, (f, a) -> f.presentFragment(new LanguageSelectActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_power", "Энергосбережение", "Power Saving",
            "Отключение лишних анимаций и экономия батареи.", "Reduce animations and save battery.",
            new String[]{"энергосбер", "батаре", "анимац", "лаги", "тормоз", "power"},
            null, null, (f, a) -> f.presentFragment(new LiteModeSettingsActivity())
        ));
        ENTRIES.add(new Entry(
            "screen_stickers_sys", "Стикеры и эмодзи", "Stickers & Emoji",
            "Наборы стикеров и настройки эмодзи.", "Sticker packs and emoji settings.",
            new String[]{"наборы стикер", "эмодзи"},
            null, null, (f, a) -> f.presentFragment(new StickersActivity(MediaDataController.TYPE_IMAGE, null))
        ));
        ENTRIES.add(new Entry(
            "screen_speech", "Диктовка и речь", "Speech & Dictation",
            "Системные параметры диктовки и распознавания.", "Speech and dictation settings.",
            new String[]{"диктовк", "речь", "dictation"},
            null, null, (f, a) -> f.presentFragment(new SpeechSettingsActivity())
        ));
    }

    public static Entry byId(String id) {
        if (TextUtils.isEmpty(id)) return null;
        for (Entry e : ENTRIES) {
            if (e.id.equals(id)) return e;
        }
        return null;
    }

    public static List<Entry> all() {
        return Collections.unmodifiableList(ENTRIES);
    }

    private static final class Scored {
        final Entry entry;
        final int score;
        Scored(Entry entry, int score) {
            this.entry = entry;
            this.score = score;
        }
    }

    public static ArrayList<Entry> search(String rawQuery, int max) {
        final ArrayList<Entry> out = new ArrayList<>();
        if (TextUtils.isEmpty(rawQuery)) return out;
        final String q = rawQuery.toLowerCase(new Locale("ru")).trim();
        if (q.length() < 2) return out;
        final String[] tokens = q.split("[\\s,?!.;:()\"«»]+");
        final ArrayList<Scored> scored = new ArrayList<>();

        final int minScore = tokens.length >= 6 ? 14 : 8;
        for (Entry e : ENTRIES) {
            int sc = 0;
            final String title = (e.titleRu + " " + e.titleEn).toLowerCase(new Locale("ru"));
            final String desc = (e.descRu + " " + e.descEn).toLowerCase(new Locale("ru"));
            for (String kw : e.keywords) {
                if (q.contains(kw)) {
                    sc += kw.contains(" ") ? 18 : (kw.length() >= 6 ? 12 : 8);
                }
            }
            for (String tok : tokens) {
                if (tok.length() < 3) continue;
                // Avoid matching short Russian stop-words / generic nouns inside multi-word titles (e.g. "сети" -> "в сети")
                if ("для".equals(tok) || "моей".equals(tok) || "мне".equals(tok) || "мой".equals(tok)
                    || "его".equals(tok) || "это".equals(tok) || "как".equals(tok) || "где".equals(tok)
                    || "или".equals(tok) || "что".equals(tok) || "все".equals(tok) || "всё".equals(tok)
                    || "тут".equals(tok) || "там".equals(tok) || "the".equals(tok) || "for".equals(tok)
                    || "and".equals(tok) || "with".equals(tok)) {
                    continue;
                }
                if ("сети".equals(tok) && !q.contains("в сети")) {
                    continue;
                }
                if (title.contains(tok)) sc += 6;
                else if (desc.contains(tok)) sc += 2;
                for (String kw : e.keywords) {
                    if (!kw.contains(" ") && kw.contains(tok) && !q.contains(kw)) sc += 4;
                }
            }
            if (sc >= minScore) {
                scored.add(new Scored(e, sc));
            }
        }
        Collections.sort(scored, (a, b) -> Integer.compare(b.score, a.score));
        for (int i = 0; i < Math.min(max, scored.size()); i++) {
            out.add(scored.get(i).entry);
        }
        return out;
    }

    public static boolean looksLikeSettingIntent(String lower) {
        if (lower == null || lower.length() > 90) return false;
        // Never hijack proxy/WARP/network-tuning or file/track requests as generic privacy settings.
        if (lower.contains("прокси") || lower.contains("proxy") || lower.contains("warp") || lower.contains("варп")
            || lower.contains("byedpi") || lower.contains("конфиг") || lower.contains("config")
            || lower.contains("стратег") || lower.contains("strategy") || lower.contains("worker") || lower.contains("воркер")
            || lower.contains("эндпоинт") || lower.contains("endpoint") || lower.contains("amnezia") || lower.contains("амнези")
            || lower.contains("awg") || lower.contains("mtu") || lower.contains("моей сети") || lower.contains("для сети")
            || lower.contains("проверь сеть") || lower.contains("по лог") || lower.contains("логи ")) {
            return false;
        }
        // Avoid hijacking everyday chat or media-playback phrases into local settings search.
        if (lower.contains("как дела") || lower.contains("как ты") || lower.contains("как жизнь")
            || lower.contains("как сам") || lower.contains("как настроение") || lower.contains("как погода")
            || lower.contains("как приготовить") || lower.contains("как написать")
            || lower.contains("включи музык") || lower.contains("включи трек") || lower.contains("включи песн")
            || lower.contains("how are you") || lower.contains("how's it going") || lower.contains("play music")) {
            return false;
        }
        return lower.contains("как ") || lower.contains("где ") || lower.contains("включ")
            || lower.contains("выключ") || lower.contains("отключ") || lower.contains("убрат")
            || lower.contains("убери") || lower.contains("скрой") || lower.contains("скрыть")
            || lower.contains("настройк") || lower.contains("настроить") || lower.contains("открой") || lower.contains("открыть")
            || lower.contains("не работает") || lower.contains("не грузит")
            || lower.contains("enable") || lower.contains("disable") || lower.contains("turn on")
            || lower.contains("turn off") || lower.contains("where is") || lower.contains("how to")
            || lower.contains("open ") || lower.contains("setting");
    }

    public static String buildDiagnosticsReport() {
        final StringBuilder sb = new StringBuilder();
        sb.append("**").append(IosgramConfig.t("Диагностика iOSgram", "iOSgram Diagnostics")).append("**\n");
        sb.append("- ").append(IosgramConfig.t("Версия", "Version")).append(": `")
            .append(IosgramConfig.STAGE).append("` (build `").append(BuildVars.BUILD_VERSION_STRING)
            .append("`, TG `").append(IosgramConfig.UPSTREAM_VERSION).append("`)\n");
        sb.append("- ").append(IosgramConfig.t("Устройство", "Device")).append(": ")
            .append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
            .append(" (Android ").append(Build.VERSION.RELEASE).append(", API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("- WS-Proxy: ")
            .append(IosgramWsProxy.enabled()
                ? (IosgramWsProxy.isRunning()
                    ? IosgramConfig.t("включён, активен", "enabled, running")
                    : IosgramConfig.t("включён, остановлен", "enabled, stopped"))
                : IosgramConfig.t("выключен", "off"))
            .append(" (").append(IosgramWsProxy.modeTitle(IosgramWsProxy.mode())).append(")\n");
        sb.append("- ByeDPI: ").append(IosgramDpiBypass.shortStatusLabel()).append("\n");
        final String extProxy = IosgramConfig.musicProxyUrl();
        sb.append("- ").append(IosgramConfig.t("Внешний HTTP-прокси", "External HTTP proxy")).append(": ")
            .append(extProxy.isEmpty() ? IosgramConfig.t("не задан", "not set") : IosgramConfig.t("настроен", "configured")).append("\n");
        sb.append("- ").append(IosgramConfig.t("ИИ ассистента", "Assistant AI")).append(": ")
            .append(IosgramAssistantConfig.providerTitle(IosgramAssistantConfig.getProvider()))
            .append(" (").append(IosgramAssistantConfig.shortModelLabel()).append(")\n");
        sb.append("- Vosk (").append(IosgramConfig.t("речь офлайн", "offline speech")).append("): ")
            .append("RU ").append(IosgramVoiceSpeech.isModelInstalled(IosgramVoiceSpeech.LANG_RU) ? "OK" : IosgramConfig.t("нет", "no"))
            .append(", EN ").append(IosgramVoiceSpeech.isModelInstalled(IosgramVoiceSpeech.LANG_EN) ? "OK" : IosgramConfig.t("нет", "no")).append("\n");
        sb.append("- ").append(IosgramConfig.t("Режим призрака", "Ghost mode")).append(": ")
            .append(IosgramGhost.any() ? IosgramConfig.t("активен", "active") : IosgramConfig.t("выключен", "off")).append("\n");
        sb.append("- AdBlock: ").append(IosgramAdBlock.enabled()
            ? IosgramConfig.t("вкл, заблокировано ", "on, blocked ") + IosgramAdBlock.sessionBlockedCount()
            : IosgramConfig.t("выкл", "off")).append("\n");
        sb.append("- ").append(IosgramConfig.t("Файлы ассистента", "Assistant media")).append(": ")
            .append(IosgramAssistantConfig.formatBytes(IosgramAssistantConfig.mediaDirSizeBytes())).append("\n");
        sb.append("- ").append(IosgramConfig.t("Краш-лог", "Crash log")).append(": ")
            .append(IosgramCrashLog.hasSavedReport()
                ? IosgramConfig.t("есть сохранённый отчёт", "saved report available")
                : IosgramConfig.t("чисто", "clean"));
        return sb.toString();
    }
}
