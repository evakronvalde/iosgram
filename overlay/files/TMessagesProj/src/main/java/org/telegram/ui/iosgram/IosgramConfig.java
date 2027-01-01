package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

/**
 * IOSgram extra features (research/IOSGRAM_FEATURES_TODO.md).
 *
 * Every switch that changes the app's behaviour is OFF by default. Values live in their own preferences file
 * ("iosgram") with a schema version; every read is guarded — a damaged or foreign value falls back to the default
 * instead of crashing (F0.1). Hot paths (chat cells, file loader) read cached volatile fields.
 */
public final class IosgramConfig {

    private IosgramConfig() {}

    /** The app's own name (F0.4). */
    public static final String APP_NAME = "iOSgram";
    /** #72 M4: the build stage, compared with the «version» of an update manifest. Bump with every stage. */
    public static final String STAGE = "34.7";
    /** 33h5: версия оригинального Telegram для Android, на котором основан форк (строка «Telegram для Android» в настройках). */
    public static final String UPSTREAM_VERSION = "13.4.6";
    public static final int UPSTREAM_CODE = 7421;
    /** iOS Telegram release whose UI this build mirrors (33e). */
    public static final String IOS_BASE_VERSION = "13.5";

    private static final String PREFS = "iosgram";
    private static final int SCHEMA = 1;
    private static final String KEY_SCHEMA = "schema";

    public static final String KEY_HIDE_STORIES = "hide_stories";
    public static final String KEY_CONFIRM_CALLS = "confirm_calls";
    public static final String KEY_DOWNLOAD_BOOST = "download_boost";
    public static final String KEY_STICKER_SCALE = "sticker_scale_pct";
    public static final String KEY_INAPP_VIEWER = "inapp_viewer";
    public static final String KEY_INAPP_BROWSER = "inapp_browser";

    public static final int STICKER_SCALE_MIN = 50, STICKER_SCALE_MAX = 150, STICKER_SCALE_DEFAULT = 100, STICKER_SCALE_STEP = 5;

    private static volatile boolean loaded;
    private static volatile boolean hideStories, confirmCalls, downloadBoost, inAppViewer, inAppBrowser;
    private static volatile int stickerScalePct = STICKER_SCALE_DEFAULT;

    public static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void reloadCachedPrefs() {
        synchronized (IosgramConfig.class) {
            loaded = false;
        }
        ensureLoaded();
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        synchronized (IosgramConfig.class) {
            if (loaded) {
                return;
            }
            try {
                final SharedPreferences p = prefs();
                final int schema = safeInt(p, KEY_SCHEMA, 0);
                if (schema != SCHEMA) {
                    // first run or an older/newer layout: keep what parses, write the current schema
                    p.edit().putInt(KEY_SCHEMA, SCHEMA).apply();
                }
                hideStories = safeBool(p, KEY_HIDE_STORIES);
                confirmCalls = safeBool(p, KEY_CONFIRM_CALLS);
                downloadBoost = safeBool(p, KEY_DOWNLOAD_BOOST);
                inAppViewer = !p.contains(KEY_INAPP_VIEWER) || safeBool(p, KEY_INAPP_VIEWER);
                inAppBrowser = safeBool(p, KEY_INAPP_BROWSER);
                stickerScalePct = clampScale(safeInt(p, KEY_STICKER_SCALE, STICKER_SCALE_DEFAULT));
            } catch (Throwable e) {
                FileLog.e(e);
                hideStories = confirmCalls = downloadBoost = inAppViewer = inAppBrowser = false;
                stickerScalePct = STICKER_SCALE_DEFAULT;
            }
            loaded = true;
        }
    }

    private static boolean safeBool(SharedPreferences p, String key) {
        try {
            return p.getBoolean(key, false);
        } catch (Throwable e) {
            // a value of another type under the key — drop it
            try { p.edit().remove(key).apply(); } catch (Throwable ignore) {}
            return false;
        }
    }

    private static int safeInt(SharedPreferences p, String key, int def) {
        try {
            return p.getInt(key, def);
        } catch (Throwable e) {
            try { p.edit().remove(key).apply(); } catch (Throwable ignore) {}
            return def;
        }
    }

    private static void putBool(String key, boolean value) {
        try {
            prefs().edit().putBoolean(key, value).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** #83 X7: no mini story avatars next to «Чаты» when the stories row collapses (the row itself stays). */
    public static final String KEY_HIDE_STORIES_MINI = "hide_stories_mini";
    private static volatile int hideStoriesMini = -1;

    public static boolean hideStoriesMini() {
        if (hideStoriesMini < 0) {
            try {
                hideStoriesMini = prefs().getBoolean(KEY_HIDE_STORIES_MINI, false) ? 1 : 0;
            } catch (Throwable e) {
                return false;
            }
        }
        return hideStoriesMini == 1;
    }

    public static void setHideStoriesMini(boolean value) {
        hideStoriesMini = value ? 1 : 0;
        prefs().edit().putBoolean(KEY_HIDE_STORIES_MINI, value).apply();
    }

    /** F7.1: no stories row in the chat list, no story rings, no stories in profiles. */
    public static boolean hideStories() {
        ensureLoaded();
        return hideStories;
    }

    public static void setHideStories(boolean value) {
        ensureLoaded();
        hideStories = value;
        putBool(KEY_HIDE_STORIES, value);
    }

    /** F7.3: an iOS alert before a voice / video call starts. */
    /** #86 (9): iOS has no call button in the chat header (only the avatar); the Android call icon is an opt-in. */
    public static boolean chatHeaderCall() {
        return chatHeaderButton() == HEADER_BTN_CALL;
    }

    // ---- #97: «Своя кнопка в чате» — one round button left of the avatar with a quick action of the user's choice ----
    public static final int HEADER_BTN_NONE = 0, HEADER_BTN_CALL = 1, HEADER_BTN_VIDEO = 2, HEADER_BTN_SEARCH = 3,
        HEADER_BTN_FIRST = 4, HEADER_BTN_DATE = 5, HEADER_BTN_MUTE = 6;
    public static final int[] HEADER_BTNS = {HEADER_BTN_NONE, HEADER_BTN_CALL, HEADER_BTN_VIDEO, HEADER_BTN_SEARCH, HEADER_BTN_FIRST, HEADER_BTN_DATE, HEADER_BTN_MUTE};

    public static int chatHeaderButton() {
        final SharedPreferences p = prefs();
        if (!p.contains("chat_header_btn")) {
            return p.getBoolean("chat_header_call", false) ? HEADER_BTN_CALL : HEADER_BTN_NONE; // the old switch
        }
        final int v = p.getInt("chat_header_btn", HEADER_BTN_NONE);
        return v < HEADER_BTN_NONE || v > HEADER_BTN_MUTE ? HEADER_BTN_NONE : v;
    }

    public static void setChatHeaderButton(int value) {
        prefs().edit().putInt("chat_header_btn", value).apply();
    }

    /** A button that works in any chat (not only with a person who accepts calls). */
    public static boolean chatHeaderButtonCustom() {
        final int b = chatHeaderButton();
        return b != HEADER_BTN_NONE && b != HEADER_BTN_CALL && b != HEADER_BTN_VIDEO;
    }

    public static String chatHeaderButtonName(int v) {
        switch (v) {
            case HEADER_BTN_CALL: return t("Звонок", "Call");
            case HEADER_BTN_VIDEO: return t("Видеозвонок", "Video Call");
            case HEADER_BTN_SEARCH: return t("Поиск по чату", "Search in Chat");
            case HEADER_BTN_FIRST: return t("К первому сообщению", "Go to First Message");
            case HEADER_BTN_DATE: return t("Перейти к дате", "Jump to Date");
            case HEADER_BTN_MUTE: return t("Звук уведомлений", "Notification Sound");
            default: return t("Нет", "None");
        }
    }

    public static int chatHeaderButtonIcon(int v) {
        switch (v) {
            case HEADER_BTN_VIDEO: return org.telegram.messenger.R.drawable.ios_chat_context_menu_videocall;
            case HEADER_BTN_SEARCH: return org.telegram.messenger.R.drawable.outline_header_search;
            case HEADER_BTN_FIRST: return org.telegram.messenger.R.drawable.msg_go_up;
            case HEADER_BTN_DATE: return org.telegram.messenger.R.drawable.ios_chat_context_menu_calendar;
            case HEADER_BTN_MUTE: return org.telegram.messenger.R.drawable.ios_chat_context_menu_muted;
            default: return org.telegram.messenger.R.drawable.call;
        }
    }

    // ---- #88 F8.6 / F8.7 / F8.9 ----
    public static final int DOUBLE_TAP_REACTION = 0, DOUBLE_TAP_REPLY = 1, DOUBLE_TAP_EDIT = 2, DOUBLE_TAP_NONE = 3;

    public static int doubleTapAction() {
        final int v = prefs().getInt("double_tap_action", DOUBLE_TAP_REACTION);
        return v < DOUBLE_TAP_REACTION || v > DOUBLE_TAP_NONE ? DOUBLE_TAP_REACTION : v;
    }

    public static void setDoubleTapAction(int value) {
        prefs().edit().putInt("double_tap_action", value).apply();
    }

    public static String doubleTapActionName(int v) {
        switch (v) {
            case DOUBLE_TAP_REPLY: return t("Ответить", "Reply");
            case DOUBLE_TAP_EDIT: return t("Изменить (свои), иначе реакция", "Edit (own), else reaction");
            case DOUBLE_TAP_NONE: return t("Ничего", "Nothing");
            default: return t("Реакция", "Reaction");
        }
    }

    // ---- #88 F8.12: hide sections from Settings and profiles (stories have their own switch) ----
    public static final int SECTION_PREMIUM = 1, SECTION_STARS = 2, SECTION_BUSINESS = 4, SECTION_GIFTS = 8, SECTION_WALLET = 16;
    public static final int[] SECTIONS = {SECTION_PREMIUM, SECTION_STARS, SECTION_BUSINESS, SECTION_GIFTS, SECTION_WALLET};

    public static boolean sectionHidden(int section) {
        return (prefs().getInt("hidden_sections", 0) & section) != 0;
    }

    /** Everything hidden on the «Скрыть разделы» screen: stories, Telegram sections and any Settings rows. */
    public static int hiddenSectionsCount() {
        return Integer.bitCount(prefs().getInt("hidden_sections", 0) & 31) + hiddenSettingsRows().size()
            + (hideStories() ? 1 : 0) + (!hideStories() && hideStoriesMini() ? 1 : 0);
    }

    // ---- #97: hide any row of «Настройки» (ids = SettingsActivity row ids) ----
    private static volatile java.util.Set<Integer> hiddenRows;

    public static java.util.Set<Integer> hiddenSettingsRows() {
        java.util.Set<Integer> r = hiddenRows;
        if (r == null) {
            r = new java.util.HashSet<>();
            try {
                for (String sId : prefs().getString("hidden_settings_rows", "").split(",")) {
                    if (!sId.isEmpty()) r.add(Integer.parseInt(sId));
                }
            } catch (Throwable ignore) {
            }
            hiddenRows = r;
        }
        return r;
    }

    public static boolean settingsRowHidden(int id) {
        if (id == 49) return false; // 32b UXP-02: never allow hiding «Функции iOSgram» so user cannot lock out
        return hiddenSettingsRows().contains(id);
    }

    public static void toggleSettingsRowHidden(int id) {
        final java.util.Set<Integer> r = new java.util.HashSet<>(hiddenSettingsRows());
        if (!r.remove(id)) r.add(id);
        final StringBuilder b = new StringBuilder();
        for (int v : r) {
            if (b.length() > 0) b.append(',');
            b.append(v);
        }
        prefs().edit().putString("hidden_settings_rows", b.toString()).apply();
        hiddenRows = r;
    }

    public static void toggleSectionHidden(int section) {
        final int v = prefs().getInt("hidden_sections", 0);
        prefs().edit().putInt("hidden_sections", v ^ section).apply();
    }

    public static String sectionName(int section) {
        switch (section) {
            case SECTION_PREMIUM: return t("Telegram Premium", "Telegram Premium");
            case SECTION_STARS: return t("Звёзды и Gram", "Stars and Gram");
            case SECTION_BUSINESS: return t("Telegram Business", "Telegram Business");
            case SECTION_GIFTS: return t("Подарки", "Gifts");
            case SECTION_WALLET: return t("Кошелёк", "Wallet");
        }
        return "";
    }

    /** #88 F8.4: all slots are used (5 without Premium) — a bulletin instead of the Premium upsell. */
    public static boolean showAccountsLimit(org.telegram.ui.ActionBar.BaseFragment fragment) {
        try {
            org.telegram.ui.Components.BulletinFactory.of(fragment).createSimpleBulletin(org.telegram.messenger.R.raw.info,
                t("Можно добавить не больше " + org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT + " аккаунтов", "You can add up to " + org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT + " accounts")).show();
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return true;
    }

    public static boolean confirmSendMedia() {
        return prefs().getBoolean("confirm_send_media", false);
    }

    public static void setConfirmSendMedia(boolean value) {
        prefs().edit().putBoolean("confirm_send_media", value).apply();
    }

    public static boolean inputCharCounter() {
        return prefs().getBoolean("input_char_counter", false);
    }

    public static void setInputCharCounter(boolean value) {
        prefs().edit().putBoolean("input_char_counter", value).apply();
    }

    /** iOS-style «Send …?» alert used by F8.7; cancel or UI error keeps whatever state the caller left (fail-safe). */
    public static void confirmSend(Context context, org.telegram.ui.ActionBar.Theme.ResourcesProvider rp, String title, Runnable send) {
        if (context == null) {
            try {
                android.widget.Toast.makeText(ApplicationLoader.applicationContext,
                    t("Не удалось открыть окно подтверждения — отправка отменена", "Could not open confirmation — sending cancelled"),
                    android.widget.Toast.LENGTH_SHORT).show();
            } catch (Throwable ignore) {}
            return;
        }
        try {
            new org.telegram.ui.ActionBar.AlertDialog.Builder(context, rp)
                .setTitle(title)
                .setPositiveButton(t("Отправить", "Send"), (d, w) -> send.run())
                .setNegativeButton(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.Cancel), null)
                .show();
        } catch (Throwable e) {
            FileLog.e(e);
            try {
                android.widget.Toast.makeText(context,
                    t("Не удалось открыть окно подтверждения — отправка отменена", "Could not open confirmation — sending cancelled"),
                    android.widget.Toast.LENGTH_SHORT).show();
            } catch (Throwable ignore) {}
        }
    }

    // ---- 32a: Inline math/unit/timezone calculator in chat input, Holiday effects, Tap vs Hold menu, Logs ----
    public static final int HOLIDAY_AUTO = 0, HOLIDAY_OFF = 1, HOLIDAY_SNOW = 2, HOLIDAY_VALENTINE = 3, HOLIDAY_HALLOWEEN = 4;

    public static int holidayEffectsMode() {
        final int v = prefs().getInt("holiday_effects_mode", HOLIDAY_AUTO);
        return v < HOLIDAY_AUTO || v > HOLIDAY_HALLOWEEN ? HOLIDAY_AUTO : v;
    }

    public static void setHolidayEffectsMode(int mode) {
        prefs().edit().putInt("holiday_effects_mode", mode).apply();
    }

    public static String holidayEffectsModeName(int mode) {
        switch (mode) {
            case HOLIDAY_OFF: return t("Выключены", "Off");
            case HOLIDAY_SNOW: return t("Всегда: Снег", "Always: Snow");
            case HOLIDAY_VALENTINE: return t("Всегда: 14 февраля", "Always: Valentine's Day");
            case HOLIDAY_HALLOWEEN: return t("Всегда: Хэллоуин", "Always: Halloween");
            default: return t("По дате праздника", "Auto by Date");
        }
    }

    public static boolean inlineCalcEnabled() {
        return prefs().getBoolean("inline_calc_enabled", true);
    }

    public static void setInlineCalcEnabled(boolean v) {
        prefs().edit().putBoolean("inline_calc_enabled", v).apply();
    }

    /** User Req #8 / X1: Offline on-device Vosk speech-to-text for voice & round video notes */
    public static boolean offlineVoiceSpeechEnabled() {
        return prefs().getBoolean("offline_voice_speech", true);
    }

    public static void setOfflineVoiceSpeechEnabled(boolean v) {
        prefs().edit().putBoolean("offline_voice_speech", v).apply();
    }

    /** C4-06: Skip private 1-on-1 chat audio forwards in My Music library if enabled */
    public static boolean musicSkipPrivateChats() {
        return prefs().getBoolean("music_skip_private_chats", false);
    }

    public static void setMusicSkipPrivateChats(boolean v) {
        prefs().edit().putBoolean("music_skip_private_chats", v).apply();
    }

    /** A1 / A8: 0 = hold opens menu (as in iOS), 1 = single tap opens menu */
    public static boolean holdForMessageMenu() {
        return prefs().getBoolean("hold_for_msg_menu", true);
    }

    public static boolean holdMenuOnly() {
        return holdForMessageMenu();
    }

    public static void setHoldMenuOnly(boolean v) {
        prefs().edit().putBoolean("hold_for_msg_menu", v).apply();
    }

    public static boolean holidayEffectsEnabled() {
        return prefs().getBoolean("holiday_effects_enabled", true);
    }

    public static void setHolidayEffectsEnabled(boolean v) {
        prefs().edit().putBoolean("holiday_effects_enabled", v).apply();
    }

    public static void setHoldForMessageMenu(boolean v) {
        prefs().edit().putBoolean("hold_for_msg_menu", v).apply();
    }

    public static boolean logsEnabled() {
        return org.telegram.messenger.BuildVars.LOGS_ENABLED;
    }

    public static void setLogsEnabled(boolean enabled) {
        org.telegram.messenger.BuildVars.LOGS_ENABLED = enabled;
        try {
            SharedPreferences sp = ApplicationLoader.applicationContext.getSharedPreferences("systemConfig", Context.MODE_PRIVATE);
            sp.edit().putBoolean("logsEnabled", enabled).commit();
            if (enabled) {
                FileLog.d("iOSgram logs enabled, stage=" + STAGE);
            }
        } catch (Throwable ignore) {}
    }

    // #95: «Аватары в высоком качестве» — the chat list loads the 640 px avatar (small 160 px one as the thumb)
    private static volatile int hqAvatars = -1;

    public static boolean hqAvatars() {
        int v = hqAvatars;
        if (v < 0) {
            try {
                v = prefs().getBoolean("hq_avatars", false) ? 1 : 0;
            } catch (Throwable e) {
                v = 0;
            }
            hqAvatars = v;
        }
        return v == 1;
    }

    public static void setHqAvatars(boolean value) {
        hqAvatars = value ? 1 : 0;
        prefs().edit().putBoolean("hq_avatars", value).apply();
    }

    public static boolean confirmCalls() {
        ensureLoaded();
        return confirmCalls;
    }

    public static void setConfirmCalls(boolean value) {
        ensureLoaded();
        confirmCalls = value;
        putBool(KEY_CONFIRM_CALLS, value);
    }

    /** F7.4: bigger parts and more parallel requests / connections for file downloads (as forks do). */
    public static boolean downloadBoost() {
        ensureLoaded();
        return downloadBoost;
    }

    public static void setDownloadBoost(boolean value) {
        ensureLoaded();
        downloadBoost = value;
        putBool(KEY_DOWNLOAD_BOOST, value);
    }

    /** F9: files tapped in chats open in the iOSgram Quick Look viewer (when it can show them). */
    public static boolean inAppViewer() {
        ensureLoaded();
        return inAppViewer;
    }

    public static void setInAppViewer(boolean value) {
        ensureLoaded();
        inAppViewer = value;
        putBool(KEY_INAPP_VIEWER, value);
    }

    /** F9: web links open in the iOSgram browser (Safari View Controller style). */
    public static boolean inAppBrowser() {
        // #70 J7: follows Telegram's «Встроенный браузер» (Appearance) — the in-app browser is simply Safari-styled
        try {
            return org.telegram.messenger.MessagesController.getInstance(org.telegram.messenger.UserConfig.selectedAccount).isWebBrowserInAppEnabled();
        } catch (Throwable e) {
            return false;
        }
    }

    public static void setInAppBrowser(boolean value) {
        ensureLoaded();
        inAppBrowser = value;
        putBool(KEY_INAPP_BROWSER, value);
    }

    /** F7.2: sticker size in chats, percent of the stock size (50…150, 100 = unchanged). */
    public static int stickerScalePct() {
        ensureLoaded();
        return stickerScalePct;
    }

    public static float stickerScale() {
        return stickerScalePct() / 100f;
    }

    public static void setStickerScalePct(int pct) {
        ensureLoaded();
        stickerScalePct = clampScale(pct);
        try {
            prefs().edit().putInt(KEY_STICKER_SCALE, stickerScalePct).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static int clampScale(int pct) {
        if (pct < STICKER_SCALE_MIN || pct > STICKER_SCALE_MAX) {
            return pct <= 0 ? STICKER_SCALE_DEFAULT : Math.max(STICKER_SCALE_MIN, Math.min(STICKER_SCALE_MAX, pct));
        }
        return pct;
    }

    public static final int LOWERCASE_OFF = 0;
    public static final int LOWERCASE_FIRST = 1;
    public static final int LOWERCASE_ALL = 2;
    private static final String KEY_LOWERCASE_MODE = "lowercase_ui_mode";

    public static int getLowercaseMode() {
        return Math.max(0, Math.min(2, prefs().getInt(KEY_LOWERCASE_MODE, LOWERCASE_OFF)));
    }

    public static void setLowercaseMode(int mode) {
        final int clamped = Math.max(0, Math.min(2, mode));
        prefs().edit().putInt(KEY_LOWERCASE_MODE, clamped).apply();
        org.telegram.ui.ios.IosStrings.invalidateCache();
    }

    // 32d UXP-04: horizontal swipe between root tabs (OFF by default like iOS UITabBarController)
    private static final String KEY_TAB_SWIPE = "tab_swipe_enabled";
    private static volatile int tabSwipeCached = -1;

    public static boolean isTabSwipeEnabled() {
        int c = tabSwipeCached;
        if (c < 0) {
            c = safeBool(prefs(), KEY_TAB_SWIPE) ? 1 : 0;
            tabSwipeCached = c;
        }
        return c == 1;
    }

    public static void setTabSwipeEnabled(boolean enabled) {
        tabSwipeCached = enabled ? 1 : 0;
        prefs().edit().putBoolean(KEY_TAB_SWIPE, enabled).apply();
    }

    // 32d C8-01: dual-player crossfade duration (0, 2, 4, 6 seconds)
    private static final String KEY_CROSSFADE_SECONDS = "music_crossfade_sec";
    private static volatile int crossfadeCached = -1;

    public static int getCrossfadeSeconds() {
        int c = crossfadeCached;
        if (c < 0) {
            c = Math.max(0, Math.min(12, prefs().getInt(KEY_CROSSFADE_SECONDS, 0)));
            crossfadeCached = c;
        }
        return c;
    }

    public static void setCrossfadeSeconds(int seconds) {
        int clamped = Math.max(0, Math.min(12, seconds));
        crossfadeCached = clamped;
        prefs().edit().putInt(KEY_CROSSFADE_SECONDS, clamped).apply();
    }

    public static boolean isRussian() {
        try {
            final org.telegram.messenger.LocaleController lc = org.telegram.messenger.LocaleController.getInstance();
            final org.telegram.messenger.LocaleController.LocaleInfo info = lc.getCurrentLocaleInfo();
            if (info != null) {
                if (isRussianLangCode(info.baseLangCode) || isRussianLangCode(info.pluralLangCode) || isRussianLangCode(info.shortName)) {
                    return true;
                }
                if (info.baseLangCode != null && !info.baseLangCode.isEmpty()) {
                    return false;
                }
            }
            final java.util.Locale loc = lc.getCurrentLocale();
            return loc != null && "ru".equalsIgnoreCase(loc.getLanguage());
        } catch (Throwable e) {
            return true;
        }
    }

    private static boolean isRussianLangCode(String code) {
        if (code == null || code.isEmpty()) return false;
        final String lower = code.toLowerCase(java.util.Locale.ROOT);
        return "ru".equals(lower) || lower.startsWith("ru-") || lower.startsWith("ru_");
    }

    /** Russian / English text of the IOSgram screens (the language packs know nothing of them). */
    // External HTTP under an MTProto-only proxy: allowed by default because MTProto / WS-Proxy
    // only tunnels Telegram DCs and cannot carry YouTube/SoundCloud/Bandcamp HTTPS traffic.
    // Users who want strict fail-closed isolation can opt in from Music Sources.
    private static final String KEY_STRICT_MTPROTO_HTTP = "strict_no_http_mtproto";
    private static final String KEY_MUSIC_PROXY_URL = "music_proxy_url";
    private static final String KEY_MUSIC_DPI_BYPASS_MODE = "music_dpi_bypass_mode";
    private static final String KEY_BYEDPI_PRESET_ID = "byedpi_preset_id";
    private static final String KEY_BYEDPI_CUSTOM_ARGS = "byedpi_custom_args";
    private static final String KEY_BYEDPI_USE_CUSTOM = "byedpi_use_custom";
    private static final String KEY_BYEDPI_IPV4_ONLY = "byedpi_ipv4_only";
    private static final String KEY_BYEDPI_DOH_ENABLED = "byedpi_doh_enabled";
    private static final String KEY_BYEDPI_PROXY_ALL = "byedpi_proxy_all";
    private static final String KEY_BYEDPI_DEBUG_LOG = "byedpi_debug_log";

    /** Built-in DPI bypass mode (0=Auto/ByeDPI, 1=TLS Record Split, 2=SNI TCP Split, 3=Off, 4=OOB+TLS Split). */
    public static int musicDpiBypassMode() {
        try {
            return prefs().getInt(KEY_MUSIC_DPI_BYPASS_MODE, IosgramDpiBypass.MODE_AUTO);
        } catch (Throwable ignore) {
            return IosgramDpiBypass.MODE_AUTO;
        }
    }

    public static void setMusicDpiBypassMode(int mode) {
        // Phase 9 #6: MODE_OOB_SPLIT is 4 (> MODE_OFF=3), so validate explicitly instead of clamping to MODE_OFF
        final int safe = (mode == IosgramDpiBypass.MODE_AUTO
            || mode == IosgramDpiBypass.MODE_RECORD_SPLIT
            || mode == IosgramDpiBypass.MODE_TCP_SPLIT
            || mode == IosgramDpiBypass.MODE_OFF
            || mode == IosgramDpiBypass.MODE_OOB_SPLIT) ? mode : IosgramDpiBypass.MODE_AUTO;
        prefs().edit().putInt(KEY_MUSIC_DPI_BYPASS_MODE, safe).apply();
    }

    public static String byeDpiPresetId() {
        try {
            final String v = prefs().getString(KEY_BYEDPI_PRESET_ID, IosgramDpiBypass.DEFAULT_PRESET_ID);
            return TextUtils.isEmpty(v) ? IosgramDpiBypass.DEFAULT_PRESET_ID : v;
        } catch (Throwable ignore) {
            return IosgramDpiBypass.DEFAULT_PRESET_ID;
        }
    }

    public static void setByeDpiPresetId(String id) {
        prefs().edit().putString(KEY_BYEDPI_PRESET_ID, TextUtils.isEmpty(id) ? IosgramDpiBypass.DEFAULT_PRESET_ID : id).apply();
    }

    public static String byeDpiCustomArgs() {
        try {
            final String v = prefs().getString(KEY_BYEDPI_CUSTOM_ARGS, "");
            return v != null ? v.trim() : "";
        } catch (Throwable ignore) {
            return "";
        }
    }

    public static void setByeDpiCustomArgs(String args) {
        prefs().edit().putString(KEY_BYEDPI_CUSTOM_ARGS, args != null ? args.trim() : "").apply();
    }

    public static boolean byeDpiUseCustomArgs() {
        try {
            return prefs().getBoolean(KEY_BYEDPI_USE_CUSTOM, false);
        } catch (Throwable ignore) {
            return false;
        }
    }

    public static void setByeDpiUseCustomArgs(boolean v) {
        prefs().edit().putBoolean(KEY_BYEDPI_USE_CUSTOM, v).apply();
    }

    public static boolean byeDpiIpv4Only() {
        try {
            return prefs().getBoolean(KEY_BYEDPI_IPV4_ONLY, true);
        } catch (Throwable ignore) {
            return true;
        }
    }

    public static void setByeDpiIpv4Only(boolean v) {
        prefs().edit().putBoolean(KEY_BYEDPI_IPV4_ONLY, v).apply();
    }

    public static boolean byeDpiDohEnabled() {
        try {
            return prefs().getBoolean(KEY_BYEDPI_DOH_ENABLED, true);
        } catch (Throwable ignore) {
            return true;
        }
    }

    public static void setByeDpiDohEnabled(boolean v) {
        prefs().edit().putBoolean(KEY_BYEDPI_DOH_ENABLED, v).apply();
    }

    public static boolean byeDpiProxyAllHosts() {
        try {
            return prefs().getBoolean(KEY_BYEDPI_PROXY_ALL, false);
        } catch (Throwable ignore) {
            return false;
        }
    }

    public static void setByeDpiProxyAllHosts(boolean v) {
        prefs().edit().putBoolean(KEY_BYEDPI_PROXY_ALL, v).apply();
    }

    public static boolean byeDpiDebugLog() {
        try {
            return prefs().getBoolean(KEY_BYEDPI_DEBUG_LOG, false);
        } catch (Throwable ignore) {
            return false;
        }
    }

    public static void setByeDpiDebugLog(boolean v) {
        prefs().edit().putBoolean(KEY_BYEDPI_DEBUG_LOG, v).apply();
    }

    public static boolean strictNoDirectHttpUnderMtproto() {
        try {
            return prefs().getBoolean(KEY_STRICT_MTPROTO_HTTP, false);
        } catch (Throwable ignore) {
            return false;
        }
    }

    public static void setStrictNoDirectHttpUnderMtproto(boolean v) {
        prefs().edit().putBoolean(KEY_STRICT_MTPROTO_HTTP, v).apply();
    }

    /** Optional dedicated proxy for music & external HTTP (e.g. socks5://user:pass@host:1080 or http://host:8080). */
    public static String musicProxyUrl() {
        try {
            final String v = prefs().getString(KEY_MUSIC_PROXY_URL, "");
            return v != null ? v.trim() : "";
        } catch (Throwable ignore) {
            return "";
        }
    }

    public static void setMusicProxyUrl(String url) {
        final String clean = url != null ? url.trim() : "";
        if (clean.isEmpty()) {
            prefs().edit().remove(KEY_MUSIC_PROXY_URL).apply();
        } else {
            prefs().edit().putString(KEY_MUSIC_PROXY_URL, clean).apply();
        }
    }

    // ---- 33c: bubble / bubbleless message layout (default: bubbles on) ----
    private static final String KEY_BUBBLE_MODE = "bubble_mode_enabled";
    private static volatile int bubbleModeCached = -1;

    public static boolean bubbleModeEnabled() {
        int v = bubbleModeCached;
        if (v < 0) {
            try {
                v = prefs().getBoolean(KEY_BUBBLE_MODE, true) ? 1 : 0;
            } catch (Throwable ignore) {
                v = 1;
            }
            bubbleModeCached = v;
        }
        return v == 1;
    }

    public static void setBubbleModeEnabled(boolean v) {
        bubbleModeCached = v ? 1 : 0;
        prefs().edit().putBoolean(KEY_BUBBLE_MODE, v).apply();
    }

    /** Bubbleless mode: soft tinted strip behind outgoing messages, derived from the outgoing bubble color. */
    public static int bubblelessOutgoingFillColor(int bubbleColor, boolean dark) {
        final float[] hsv = new float[3];
        final int opaque = bubbleColor | 0xFF000000;
        android.graphics.Color.colorToHSV(opaque, hsv);
        if (hsv[1] < 0.06f) {
            return !dark && hsv[2] > 0.94f ? 0xFFEBEBF0 : opaque;
        }
        if (dark) {
            hsv[1] = Math.min(0.45f, Math.max(0.2f, hsv[1]));
            hsv[2] = 0.3f;
        } else {
            hsv[1] = Math.min(0.28f, Math.max(0.14f, hsv[1]));
            hsv[2] = 0.98f;
        }
        return android.graphics.Color.HSVToColor(255, hsv);
    }

    /** Bubbleless mode: accent (name/links) color for outgoing messages. */
    public static int bubblelessOutgoingAccentColor(int bubbleColor, int fallback, boolean dark) {
        final float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(bubbleColor | 0xFF000000, hsv);
        if (hsv[1] < 0.06f) {
            final int rgb = fallback & 0xFFFFFF;
            if (rgb == 0x007AFF || rgb == 0x0A84FF) {
                return dark ? 0xFFFFFFFF : 0xFF000000;
            }
            return fallback | 0xFF000000;
        }
        if (dark) {
            hsv[1] = Math.min(0.55f, Math.max(0.35f, hsv[1]));
            hsv[2] = 0.95f;
        } else {
            hsv[1] = Math.min(0.95f, Math.max(0.7f, hsv[1]));
            hsv[2] = Math.min(0.62f, Math.max(0.35f, hsv[2] * 0.7f));
        }
        return android.graphics.Color.HSVToColor(255, hsv);
    }

    // ---- 33c: serif (New York-like) message font ----
    private static final String KEY_SERIF_MSG_FONT = "serif_message_font";
    private static volatile int serifFontCached = -1;

    public static boolean serifMessageFontEnabled() {
        int v = serifFontCached;
        if (v < 0) {
            try {
                v = prefs().getBoolean(KEY_SERIF_MSG_FONT, false) ? 1 : 0;
            } catch (Throwable ignore) {
                v = 0;
            }
            serifFontCached = v;
        }
        return v == 1;
    }

    public static void setSerifMessageFontEnabled(boolean v) {
        serifFontCached = v ? 1 : 0;
        prefs().edit().putBoolean(KEY_SERIF_MSG_FONT, v).apply();
    }

    private static volatile String i18nCachedLang;
    private static volatile java.util.HashMap<String, String> i18nCachedMap;

    private static String normalizeI18nLang(String code) {
        if (code == null || code.isEmpty()) return null;
        final String l = code.toLowerCase(java.util.Locale.ROOT).replace('_', '-');
        if (l.equals("ru") || l.startsWith("ru-")) return "ru";
        if (l.equals("en") || l.startsWith("en-")) return "en";
        if (l.equals("pt") || l.startsWith("pt-")) return "pt-br";
        if (l.equals("uk") || l.startsWith("uk-")) return "uk";
        if (l.equals("be") || l.startsWith("be-")) return "be";
        if (l.equals("kk") || l.startsWith("kk-")) return "kk";
        if (l.equals("uz") || l.startsWith("uz-")) return "uz";
        if (l.equals("de") || l.startsWith("de-")) return "de";
        if (l.equals("es") || l.startsWith("es-")) return "es";
        if (l.equals("fr") || l.startsWith("fr-")) return "fr";
        if (l.equals("it") || l.startsWith("it-")) return "it";
        if (l.equals("pl") || l.startsWith("pl-")) return "pl";
        if (l.equals("tr") || l.startsWith("tr-")) return "tr";
        if (l.equals("ar") || l.startsWith("ar-")) return "ar";
        if (l.equals("fa") || l.startsWith("fa-")) return "fa";
        if (l.equals("ko") || l.startsWith("ko-")) return "ko";
        if (l.equals("nl") || l.startsWith("nl-")) return "nl";
        if (l.equals("id") || l.startsWith("id-") || l.equals("in") || l.startsWith("in-")) return "id";
        return null;
    }

    public static String currentLangCode() {
        try {
            // Must honour isRussian() first so custom Russian lowercase packs whose baseLangCode is "en"
            // (with pluralLangCode="ru" or shortName="ru...") NEVER fall back to English!
            if (isRussian()) {
                return "ru";
            }
            final org.telegram.messenger.LocaleController lc = org.telegram.messenger.LocaleController.getInstance();
            final org.telegram.messenger.LocaleController.LocaleInfo info = lc.getCurrentLocaleInfo();
            if (info != null) {
                String n = normalizeI18nLang(info.shortName);
                if (n != null && !"en".equals(n)) return n;
                n = normalizeI18nLang(info.pluralLangCode);
                if (n != null && !"en".equals(n)) return n;
                n = normalizeI18nLang(info.baseLangCode);
                if (n != null) return n;
            }
            final java.util.Locale loc = lc.getCurrentLocale();
            if (loc != null) {
                final String n = normalizeI18nLang(loc.getLanguage());
                if (n != null) return n;
            }
        } catch (Throwable ignore) {
        }
        return "en";
    }

    private static java.util.HashMap<String, String> getI18nMap(String lang) {
        if (lang.equals(i18nCachedLang) && i18nCachedMap != null) {
            return i18nCachedMap;
        }
        synchronized (IosgramConfig.class) {
            if (lang.equals(i18nCachedLang) && i18nCachedMap != null) {
                return i18nCachedMap;
            }
            final java.util.HashMap<String, String> map = new java.util.HashMap<>();
            final Context ctx = ApplicationLoader.applicationContext;
            if (ctx != null) {
                try (java.io.InputStream is = ctx.getAssets().open("iosgram_i18n/" + lang + ".tsv");
                     java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(is, java.nio.charset.StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        final int tab = line.indexOf('\t');
                        if (tab <= 0) continue;
                        final String key = line.substring(0, tab).replace("\\n", "\n").replace("\\t", "\t");
                        final String val = line.substring(tab + 1).replace("\\n", "\n").replace("\\t", "\t");
                        if (!val.isEmpty()) map.put(key, val);
                    }
                } catch (Throwable ignore) {
                }
            }
            i18nCachedLang = lang;
            i18nCachedMap = map;
            return map;
        }
    }

    /** Phase 8 #10: when true, hide non-stock iOSgram rows in stock Telegram settings screens (except Debug) and consolidate them inside «Функции iOSgram». */
    public static boolean consolidateSettings() {
        return prefs().getBoolean("consolidate_settings", false);
    }

    public static void setConsolidateSettings(boolean value) {
        prefs().edit().putBoolean("consolidate_settings", value).apply();
    }

    public static String t(String ru, String en) {
        final String lang = currentLangCode();
        final String resolved;
        if ("ru".equals(lang)) {
            resolved = ru;
        } else if ("en".equals(lang) || en == null || en.isEmpty()) {
            resolved = en;
        } else {
            final java.util.HashMap<String, String> map = getI18nMap(lang);
            final String hit = map.get(en);
            resolved = hit != null ? hit : en;
        }
        final String custom = IosgramLangCustomizer.overrideText(en, resolved);
        if (custom != null) {
            return custom;
        }
        // follows the user's lowercase language file (IosStrings, #51/#54) like the rest of the UI
        return org.telegram.ui.ios.IosStrings.lowerServerText(resolved);
    }
}
