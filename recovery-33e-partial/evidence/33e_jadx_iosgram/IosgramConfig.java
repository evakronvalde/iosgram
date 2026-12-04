package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.widget.Toast;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.messenger.R$string;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.ios.IosStrings;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramConfig {
    public static final String APP_NAME = "iOSgram";
    public static final int DOUBLE_TAP_EDIT = 2;
    public static final int DOUBLE_TAP_NONE = 3;
    public static final int DOUBLE_TAP_REACTION = 0;
    public static final int DOUBLE_TAP_REPLY = 1;
    public static final int[] HEADER_BTNS = null;
    public static final int HEADER_BTN_CALL = 1;
    public static final int HEADER_BTN_DATE = 5;
    public static final int HEADER_BTN_FIRST = 4;
    public static final int HEADER_BTN_MUTE = 6;
    public static final int HEADER_BTN_NONE = 0;
    public static final int HEADER_BTN_SEARCH = 3;
    public static final int HEADER_BTN_VIDEO = 2;
    public static final int HOLIDAY_AUTO = 0;
    public static final int HOLIDAY_HALLOWEEN = 4;
    public static final int HOLIDAY_OFF = 1;
    public static final int HOLIDAY_SNOW = 2;
    public static final int HOLIDAY_VALENTINE = 3;
    public static final String IOS_BASE_VERSION = "13.5";
    private static final String KEY_BUBBLE_MODE = "bubble_mode_enabled";
    public static final String KEY_CONFIRM_CALLS = "confirm_calls";
    private static final String KEY_CROSSFADE_SECONDS = "music_crossfade_sec";
    public static final String KEY_DOWNLOAD_BOOST = "download_boost";
    public static final String KEY_HIDE_STORIES = "hide_stories";
    public static final String KEY_HIDE_STORIES_MINI = "hide_stories_mini";
    public static final String KEY_INAPP_BROWSER = "inapp_browser";
    public static final String KEY_INAPP_VIEWER = "inapp_viewer";
    private static final String KEY_LOWERCASE_MODE = "lowercase_ui_mode";
    private static final String KEY_SCHEMA = "schema";
    private static final String KEY_SERIF_MSG_FONT = "serif_message_font";
    public static final String KEY_STICKER_SCALE = "sticker_scale_pct";
    private static final String KEY_STRICT_MTPROTO_HTTP = "strict_no_http_mtproto";
    private static final String KEY_TAB_SWIPE = "tab_swipe_enabled";
    public static final int LOWERCASE_ALL = 2;
    public static final int LOWERCASE_FIRST = 1;
    public static final int LOWERCASE_OFF = 0;
    private static final String PREFS = "iosgram";
    private static final int SCHEMA = 1;
    public static final int[] SECTIONS = null;
    public static final int SECTION_BUSINESS = 4;
    public static final int SECTION_GIFTS = 8;
    public static final int SECTION_PREMIUM = 1;
    public static final int SECTION_STARS = 2;
    public static final int SECTION_WALLET = 16;
    public static final String STAGE = "33e";
    public static final int STICKER_SCALE_DEFAULT = 100;
    public static final int STICKER_SCALE_MAX = 150;
    public static final int STICKER_SCALE_MIN = 50;
    public static final int STICKER_SCALE_STEP = 5;
    private static volatile int bubbleModeCached = 0;
    private static volatile boolean confirmCalls = false;
    private static volatile int crossfadeCached = 0;
    private static volatile boolean downloadBoost = false;
    private static volatile Set<Integer> hiddenRows = null;
    private static volatile boolean hideStories = false;
    private static volatile int hideStoriesMini = -1;
    private static volatile int hqAvatars = 0;
    private static volatile boolean inAppBrowser = false;
    private static volatile boolean inAppViewer = false;
    private static volatile boolean loaded = false;
    private static volatile int serifFontCached = 0;
    private static volatile int stickerScalePct = 100;
    private static volatile int tabSwipeCached;

    private IosgramConfig() {
    }

    public static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram", 0);
    }

    public static void reloadCachedPrefs() {
        monitor-enter(IosgramConfig.class);
        loaded = false;     // Catch: Throwable -> L11
        monitor-exit(IosgramConfig.class);     // Catch: Throwable -> L11
        ensureLoaded();
        return;
    L11:
        th = move-exception;
        throw th;
    }

    private static void ensureLoaded() {
        if (loaded == false) goto L5;
        return;
    L5:
        monitor-enter(IosgramConfig.class);
    L29:
        th = move-exception;
        throw th;
    L7:
        if (loaded == false) goto L32;
        monitor-exit(IosgramConfig.class);     // Catch: Throwable -> L29
        return;
    L32:
        SharedPreferences r4 = prefs();     // Catch: Throwable -> L22
        if (safeInt(r4, "schema", 0) == 1) goto L14;
        r4.edit().putInt("schema", 1).apply();     // Catch: Throwable -> L22
    L14:
        hideStories = safeBool(r4, "hide_stories");     // Catch: Throwable -> L22
        confirmCalls = safeBool(r4, "confirm_calls");     // Catch: Throwable -> L22
        downloadBoost = safeBool(r4, "download_boost");     // Catch: Throwable -> L22
        if (r4.contains("inapp_viewer") == true) goto L17;
    L19:
        boolean r5 = true;
    L20:
        inAppViewer = r5;     // Catch: Throwable -> L22
        inAppBrowser = safeBool(r4, "inapp_browser");     // Catch: Throwable -> L22
        stickerScalePct = clampScale(safeInt(r4, "sticker_scale_pct", 100));     // Catch: Throwable -> L22
    L24:
        loaded = true;     // Catch: Throwable -> L29
        monitor-exit(IosgramConfig.class);     // Catch: Throwable -> L29
        return;
    L17:
        if (safeBool(r4, "inapp_viewer") == true) goto L19;
        r5 = false;
    L22:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L29
        inAppBrowser = false;     // Catch: Throwable -> L29
        inAppViewer = false;     // Catch: Throwable -> L29
        downloadBoost = false;     // Catch: Throwable -> L29
        confirmCalls = false;     // Catch: Throwable -> L29
        hideStories = false;     // Catch: Throwable -> L29
        stickerScalePct = 100;     // Catch: Throwable -> L29
        goto L24
    }

    private static boolean safeBool(SharedPreferences r1, String r2) {
        return r1.getBoolean(r2, false);
    L5:
        r1.edit().remove(r2).apply();     // Catch: Throwable -> L7
    L6:
        return false;
    }

    private static int safeInt(SharedPreferences r0, String r1, int r2) {
        return r0.getInt(r1, r2);
    L4:
        r0.edit().remove(r1).apply();     // Catch: Throwable -> L6
    L5:
        return r2;
    }

    private static void putBool(String r1, boolean r2) {
        prefs().edit().putBoolean(r1, r2).apply();     // Catch: Throwable -> L4
        return;
    L4:
        th = move-exception;
        FileLog.e(th);
    }

    public static boolean hideStoriesMini() {
        if (hideStoriesMini >= 0) goto L8;
        hideStoriesMini = prefs().getBoolean("hide_stories_mini", false) ? 1 : 0;     // Catch: Throwable -> L6
    L6:
        return false;
    L8:
        if (hideStoriesMini != 1) goto L10;
        return true;
    L10:
        return false;
    }

    public static void setHideStoriesMini(boolean r2) {
        hideStoriesMini = r2 ? 1 : 0;
        prefs().edit().putBoolean("hide_stories_mini", r2).apply();
    }

    public static boolean hideStories() {
        ensureLoaded();
        return hideStories;
    }

    public static void setHideStories(boolean r1) {
        ensureLoaded();
        hideStories = r1;
        putBool("hide_stories", r1);
    }

    public static boolean chatHeaderCall() {
        if (chatHeaderButton() != 1) goto L5;
        return true;
    L5:
        return false;
    }

    static {
        HEADER_BTNS = new int[]{0, 1, 2, 3, 4, 5, 6};
        SECTIONS = new int[]{1, 2, 4, 8, 16};
        hqAvatars = -1;
        tabSwipeCached = -1;
        crossfadeCached = -1;
        bubbleModeCached = -1;
        serifFontCached = -1;
    }

    public static int chatHeaderButton() {
        SharedPreferences r0 = prefs();
        if (r0.contains("chat_header_btn") == false) goto L5;
        int r1 = r0.getInt("chat_header_btn", 0);
        if (r1 >= 0) goto L9;
    L11:
        return 0;
    L9:
        if (r1 > 6) goto L11;
        return r1;
    L5:
        return r0.getBoolean("chat_header_call", false) ? 1 : 0;
    }

    public static void setChatHeaderButton(int r2) {
        prefs().edit().putInt("chat_header_btn", r2).apply();
    }

    public static boolean chatHeaderButtonCustom() {
        int r0 = chatHeaderButton();
        if (r0 != 0) goto L5;
        return false;
    L5:
        if (r0 != 1) goto L7;
        return false;
    L7:
        if (r0 == 2) goto L12;
        return true;
    L12:
        return false;
    }

    public static String chatHeaderButtonName(int r1) {
        switch(r1) {
            case 1: goto L16;
            case 2: goto L14;
            case 3: goto L12;
            case 4: goto L10;
            case 5: goto L8;
            case 6: goto L6;
            default: goto L4;
        };
    L4:
        return t("Нет", "None");
    L6:
        return t("Звук уведомлений", "Notification Sound");
    L8:
        return t("Перейти к дате", "Jump to Date");
    L10:
        return t("К первому сообщению", "Go to First Message");
    L12:
        return t("Поиск по чату", "Search in Chat");
    L14:
        return t("Видеозвонок", "Video Call");
    L16:
        return t("Звонок", "Call");
    }

    public static int chatHeaderButtonIcon(int r1) {
        if (r1 == 2) goto L23;
        if (r1 == 3) goto L21;
        if (r1 == 4) goto L19;
        if (r1 == 5) goto L17;
        if (r1 == 6) goto L15;
        return R$drawable.call;
    L15:
        return R$drawable.ios_chat_context_menu_muted;
    L17:
        return R$drawable.ios_chat_context_menu_calendar;
    L19:
        return R$drawable.msg_go_up;
    L21:
        return R$drawable.outline_header_search;
    L23:
        return R$drawable.ios_chat_context_menu_videocall;
    }

    public static int doubleTapAction() {
        int r0 = prefs().getInt("double_tap_action", 0);
        if (r0 >= 0) goto L5;
    L7:
        return 0;
    L5:
        if (r0 > 3) goto L7;
        return r0;
    }

    public static void setDoubleTapAction(int r2) {
        prefs().edit().putInt("double_tap_action", r2).apply();
    }

    public static String doubleTapActionName(int r1) {
        if (r1 == 1) goto L15;
        if (r1 == 2) goto L13;
        if (r1 == 3) goto L11;
        return t("Реакция", "Reaction");
    L11:
        return t("Ничего", "Nothing");
    L13:
        return t("Изменить (свои), иначе реакция", "Edit (own), else reaction");
    L15:
        return t("Ответить", "Reply");
    }

    public static boolean sectionHidden(int r3) {
        if ((prefs().getInt("hidden_sections", 0) & r3) == 0) goto L6;
        return true;
    L6:
        return false;
    }

    public static int hiddenSectionsCount() {
        int r2 = 0;
        int r0 = (Integer.bitCount(prefs().getInt("hidden_sections", 0) & 31) + hiddenSettingsRows().size()) + (hideStories() ? 1 : 0);
        if (hideStories() == true) goto L8;
        if (hideStoriesMini() == false) goto L8;
        r2 = 1;
    L8:
        return r0 + r2;
    }

    public static Set<Integer> hiddenSettingsRows() {
        Set<Integer> r0 = hiddenRows;
        if (r0 != null) goto L12;
        r0 = new HashSet();
        String[] r1 = prefs().getString("hidden_settings_rows", "").split(",");     // Catch: Throwable -> L13
        int r2 = r1.length;     // Catch: Throwable -> L13
        int r3 = 0;
    L6:
        if (r3 >= r2) goto L11;
        String r4 = r1[r3];     // Catch: Throwable -> L13
        if (r4.isEmpty() == true) goto L10;
        r0.add(Integer.valueOf(Integer.parseInt(r4)));     // Catch: Throwable -> L13
    L10:
        r3 = r3 + 1;
    L11:
        hiddenRows = r0;
    L12:
        return r0;
    }

    public static boolean settingsRowHidden(int r1) {
        if (r1 != 49) goto L7;
        return false;
    L7:
        return hiddenSettingsRows().contains(Integer.valueOf(r1));
    }

    public static void toggleSettingsRowHidden(int r4) {
        HashSet r0 = new HashSet(hiddenSettingsRows());
        if (r0.remove(Integer.valueOf(r4)) == true) goto L5;
        r0.add(Integer.valueOf(r4));
    L5:
        StringBuilder r5 = new StringBuilder();
        Iterator r1 = r0.iterator();
    L7:
        if (r1.hasNext() == false) goto L12;
        int r2 = ((Integer) r1.next()).intValue();
        if (r5.length() <= 0) goto L11;
        r5.append(',');
    L11:
        r5.append(r2);
        goto L7
    L12:
        prefs().edit().putString("hidden_settings_rows", r5.toString()).apply();
        hiddenRows = r0;
    }

    public static void toggleSectionHidden(int r3) {
        int r0 = prefs().getInt("hidden_sections", 0);
        prefs().edit().putInt("hidden_sections", r0 ^ r3).apply();
    }

    public static String sectionName(int r1) {
        if (r1 == 1) goto L23;
        if (r1 == 2) goto L21;
        if (r1 == 4) goto L19;
        if (r1 == 8) goto L17;
        if (r1 == 16) goto L15;
        return "";
    L15:
        return t("Кошелёк", "Wallet");
    L17:
        return t("Подарки", "Gifts");
    L19:
        return t("Telegram Business", "Telegram Business");
    L21:
        return t("Звёзды и Gram", "Stars and Gram");
    L23:
        return t("Telegram Premium", "Telegram Premium");
    }

    public static boolean showAccountsLimit(BaseFragment r3) {
        BulletinFactory.of(r3).createSimpleBulletin(R$raw.info, t("Можно добавить не больше 5 аккаунтов", "You can add up to 5 accounts")).show();     // Catch: Throwable -> L4
        return true;
    L4:
        th = move-exception;
        FileLog.e(th);
        return true;
    }

    public static boolean confirmSendMedia() {
        return prefs().getBoolean("confirm_send_media", false);
    }

    public static void setConfirmSendMedia(boolean r2) {
        prefs().edit().putBoolean("confirm_send_media", r2).apply();
    }

    public static boolean inputCharCounter() {
        return prefs().getBoolean("input_char_counter", false);
    }

    public static void setInputCharCounter(boolean r2) {
        prefs().edit().putBoolean("input_char_counter", r2).apply();
    }

    public static void confirmSend(Context r4, Theme.ResourcesProvider r5, String r6, final Runnable r7) {
        if (r4 != null) goto L13;
        Toast.makeText(ApplicationLoader.applicationContext, t("Не удалось открыть окно подтверждения — отправка отменена", "Could not open confirmation — sending cancelled"), 0).show();     // Catch: Throwable -> L12
        return;
    L13:
        new AlertDialog.Builder(r4, r5).setTitle(r6).setPositiveButton(t("Отправить", "Send"), new IosgramConfig$$ExternalSyntheticLambda0(r7)).setNegativeButton(LocaleController.getString(R$string.Cancel), null).show();     // Catch: Throwable -> L8
        return;
    L8:
        th = move-exception;
        FileLog.e(th);
        Toast.makeText(r4, t("Не удалось открыть окно подтверждения — отправка отменена", "Could not open confirmation — sending cancelled"), 0).show();     // Catch: Throwable -> L12
        return;
    }

    static /* synthetic */ void lambda$confirmSend$0(Runnable r0, AlertDialog r1, int r2) {
        r0.run();
    }

    public static int holidayEffectsMode() {
        int r0 = prefs().getInt("holiday_effects_mode", 0);
        if (r0 >= 0) goto L5;
    L7:
        return 0;
    L5:
        if (r0 > 4) goto L7;
        return r0;
    }

    public static void setHolidayEffectsMode(int r2) {
        prefs().edit().putInt("holiday_effects_mode", r2).apply();
    }

    public static String holidayEffectsModeName(int r1) {
        if (r1 == 1) goto L19;
        if (r1 == 2) goto L17;
        if (r1 == 3) goto L15;
        if (r1 == 4) goto L13;
        return t("По дате праздника", "Auto by Date");
    L13:
        return t("Всегда: Хэллоуин", "Always: Halloween");
    L15:
        return t("Всегда: 14 февраля", "Always: Valentine's Day");
    L17:
        return t("Всегда: Снег", "Always: Snow");
    L19:
        return t("Выключены", "Off");
    }

    public static boolean inlineCalcEnabled() {
        return prefs().getBoolean("inline_calc_enabled", true);
    }

    public static void setInlineCalcEnabled(boolean r2) {
        prefs().edit().putBoolean("inline_calc_enabled", r2).apply();
    }

    public static boolean offlineVoiceSpeechEnabled() {
        return prefs().getBoolean("offline_voice_speech", true);
    }

    public static void setOfflineVoiceSpeechEnabled(boolean r2) {
        prefs().edit().putBoolean("offline_voice_speech", r2).apply();
    }

    public static boolean musicSkipPrivateChats() {
        return prefs().getBoolean("music_skip_private_chats", false);
    }

    public static void setMusicSkipPrivateChats(boolean r2) {
        prefs().edit().putBoolean("music_skip_private_chats", r2).apply();
    }

    public static boolean holdForMessageMenu() {
        return prefs().getBoolean("hold_for_msg_menu", true);
    }

    public static boolean holdMenuOnly() {
        return holdForMessageMenu();
    }

    public static void setHoldMenuOnly(boolean r2) {
        prefs().edit().putBoolean("hold_for_msg_menu", r2).apply();
    }

    public static boolean holidayEffectsEnabled() {
        return prefs().getBoolean("holiday_effects_enabled", true);
    }

    public static void setHolidayEffectsEnabled(boolean r2) {
        prefs().edit().putBoolean("holiday_effects_enabled", r2).apply();
    }

    public static void setHoldForMessageMenu(boolean r2) {
        prefs().edit().putBoolean("hold_for_msg_menu", r2).apply();
    }

    public static boolean logsEnabled() {
        return BuildVars.LOGS_ENABLED;
    }

    public static void setLogsEnabled(boolean r3) {
        BuildVars.LOGS_ENABLED = r3;
        ApplicationLoader.applicationContext.getSharedPreferences("systemConfig", 0).edit().putBoolean("logsEnabled", r3).commit();     // Catch: Throwable -> L7
        if (r3 == false) goto L10;
        FileLog.d("iOSgram logs enabled, stage=33e");     // Catch: Throwable -> L7
        return;
    L10:
        return;
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r0v1 */
    /* JADX WARN: Type inference failed for: r0v2, types: [int] */
    /* JADX WARN: Type inference failed for: r0v5 */
    /* JADX WARN: Type inference failed for: r0v6 */
    /* JADX WARN: Type inference failed for: r0v7 */
    /* JADX WARN: Type inference failed for: r0v8 */
    public static boolean hqAvatars() {
        int r0 = hqAvatars;
        ?? r1 = r0;
        if (r0 >= 0) goto L9;
        ?? r2 = prefs().getBoolean("hq_avatars", false);     // Catch: Throwable -> L6
    L7:
        hqAvatars = r2;
        r1 = r2;
    L6:
        r2 = 0;
    L9:
        if (r1 == 1) goto L11;
        return false;
    L11:
        return true;
    }

    public static void setHqAvatars(boolean r2) {
        hqAvatars = r2 ? 1 : 0;
        prefs().edit().putBoolean("hq_avatars", r2).apply();
    }

    public static boolean confirmCalls() {
        ensureLoaded();
        return confirmCalls;
    }

    public static void setConfirmCalls(boolean r1) {
        ensureLoaded();
        confirmCalls = r1;
        putBool("confirm_calls", r1);
    }

    public static boolean downloadBoost() {
        ensureLoaded();
        return downloadBoost;
    }

    public static void setDownloadBoost(boolean r1) {
        ensureLoaded();
        downloadBoost = r1;
        putBool("download_boost", r1);
    }

    public static boolean inAppViewer() {
        ensureLoaded();
        return inAppViewer;
    }

    public static void setInAppViewer(boolean r1) {
        ensureLoaded();
        inAppViewer = r1;
        putBool("inapp_viewer", r1);
    }

    public static boolean inAppBrowser() {
        return MessagesController.getInstance(UserConfig.selectedAccount).isWebBrowserInAppEnabled();
    L4:
        return false;
    }

    public static void setInAppBrowser(boolean r1) {
        ensureLoaded();
        inAppBrowser = r1;
        putBool("inapp_browser", r1);
    }

    public static int stickerScalePct() {
        ensureLoaded();
        return stickerScalePct;
    }

    public static float stickerScale() {
        return stickerScalePct() / 100.0f;
    }

    public static void setStickerScalePct(int r2) {
        ensureLoaded();
        stickerScalePct = clampScale(r2);
        prefs().edit().putInt("sticker_scale_pct", stickerScalePct).apply();     // Catch: Throwable -> L5
        return;
    L5:
        th = move-exception;
        FileLog.e(th);
    }

    private static int clampScale(int r2) {
        if (r2 < 50) goto L6;
        if (r2 > 150) goto L6;
        return r2;
    L6:
        if (r2 > 0) goto L10;
        return 100;
    L10:
        return Math.max(50, Math.min(150, r2));
    }

    public static int getLowercaseMode() {
        return Math.max(0, Math.min(2, prefs().getInt("lowercase_ui_mode", 0)));
    }

    public static void setLowercaseMode(int r2) {
        int r3 = Math.max(0, Math.min(2, r2));
        prefs().edit().putInt("lowercase_ui_mode", r3).apply();
        IosStrings.invalidateCache();
    }

    public static boolean isTabSwipeEnabled() {
        int r0 = tabSwipeCached;
        if (r0 < 0) goto L5;
    L11:
        if (r0 != 1) goto L13;
        return true;
    L13:
        return false;
    L5:
        if (prefs().contains("tab_swipe_enabled") == true) goto L7;
    L9:
        r0 = 1;
    L10:
        tabSwipeCached = r0;
        goto L11
    L7:
        if (safeBool(prefs(), "tab_swipe_enabled") == true) goto L9;
        r0 = 0;
        goto L10
    }

    public static void setTabSwipeEnabled(boolean r2) {
        tabSwipeCached = r2 ? 1 : 0;
        prefs().edit().putBoolean("tab_swipe_enabled", r2).apply();
    }

    public static int getCrossfadeSeconds() {
        int r0 = crossfadeCached;
        if (r0 >= 0) goto L6;
        int r1 = Math.max(0, Math.min(12, prefs().getInt("music_crossfade_sec", 0)));
        crossfadeCached = r1;
        return r1;
    L6:
        return r0;
    }

    public static void setCrossfadeSeconds(int r2) {
        int r3 = Math.max(0, Math.min(12, r2));
        crossfadeCached = r3;
        prefs().edit().putInt("music_crossfade_sec", r3).apply();
    }

    public static boolean strictNoDirectHttpUnderMtproto() {
        return safeBool(prefs(), "strict_no_http_mtproto");
    }

    public static void setStrictNoDirectHttpUnderMtproto(boolean r2) {
        prefs().edit().putBoolean("strict_no_http_mtproto", r2).apply();
    }

    public static boolean bubbleModeEnabled() {
        int r0 = bubbleModeCached;
        if (r0 < 0) goto L5;
    L11:
        if (r0 != 1) goto L13;
        return true;
    L13:
        return false;
    L5:
        if (prefs().contains("bubble_mode_enabled") == true) goto L7;
    L9:
        r0 = 1;
    L10:
        bubbleModeCached = r0;
        goto L11
    L7:
        if (safeBool(prefs(), "bubble_mode_enabled") == true) goto L9;
        r0 = 0;
        goto L10
    }

    public static void setBubbleModeEnabled(boolean r2) {
        bubbleModeCached = r2 ? 1 : 0;
        prefs().edit().putBoolean("bubble_mode_enabled", r2).apply();
    }

    public static int bubblelessOutgoingFillColor(int r5, boolean r6) {
        float[] r0 = new float[3];
        int r7 = r5 | (-16777216);
        Color.colorToHSV(r7, r0);
        float r2 = r0[1];
        if (r2 >= 0.06f) goto L9;
        if (r6 == false) goto L6;
        return r7;
    L6:
        if (r0[2] <= 0.94f) goto L15;
        return -1315856;
    L15:
        return r7;
    L9:
        if (r6 == false) goto L11;
        r0[1] = Math.min(0.45f, Math.max(0.2f, r2));
        r0[2] = 0.3f;
    L13:
        return Color.HSVToColor(255, r0);
    L11:
        r0[1] = Math.min(0.28f, Math.max(0.14f, r2));
        r0[2] = 0.98f;
        goto L13
    }

    public static int bubblelessOutgoingAccentColor(int r4, int r5, boolean r6) {
        float[] r0 = new float[3];
        Color.colorToHSV(r4 | (-16777216), r0);
        float r2 = r0[1];
        if (r2 >= 0.06f) goto L15;
        int r7 = 16777215 & r5;
        if (r7 != 31487) goto L7;
    L10:
        if (r6 == false) goto L13;
        return -1;
    L13:
        return -16777216;
    L7:
        if (r7 == 689407) goto L10;
        return r5 | (-16777216);
    L15:
        if (r6 == false) goto L17;
        r0[1] = Math.min(0.55f, Math.max(0.35f, r2));
        r0[2] = 0.95f;
    L19:
        return Color.HSVToColor(255, r0);
    L17:
        r0[1] = Math.min(0.95f, Math.max(0.7f, r2));
        r0[2] = Math.min(0.62f, Math.max(0.35f, r0[2] * 0.7f));
        goto L19
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r0v1 */
    /* JADX WARN: Type inference failed for: r0v4, types: [boolean, int] */
    /* JADX WARN: Type inference failed for: r0v5 */
    /* JADX WARN: Type inference failed for: r0v6 */
    public static boolean serifMessageFontEnabled() {
        int r0 = serifFontCached;
        ?? r1 = r0;
        if (r0 >= 0) goto L6;
        ?? r2 = safeBool(prefs(), "serif_message_font");
        serifFontCached = r2;
        r1 = r2;
    L6:
        if (r1 != 1) goto L8;
        return true;
    L8:
        return false;
    }

    public static void setSerifMessageFontEnabled(boolean r2) {
        serifFontCached = r2 ? 1 : 0;
        prefs().edit().putBoolean("serif_message_font", r2).apply();
    }

    public static boolean isRussian() {
        return "ru".equals(LocaleController.getInstance().getCurrentLocale().getLanguage());
    L4:
        return true;
    }

    public static String t(String r1, String r2) {
        if (isRussian() == true) goto L6;
        r1 = r2;
    L6:
        return IosStrings.lowerServerText(r1);
    }
}
