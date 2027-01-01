package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.text.TextUtils;
import android.util.SparseIntArray;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.tgnet.SerializedData;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.ios.IosStrings;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.ref.SoftReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Quick in-app UI language customizer stored in {@code SharedPreferences("iosgram_custom_strings")}
 * (automatically included in {@link IosgramSettingsBackup} v2 exports/imports).
 *
 * Hooked at the top of {@code LocaleController.getStringV2}, {@link IosStrings#ios(String, int)},
 * and {@link IosgramTabs#title(String)}. When empty, lookup is a single volatile boolean read.
 */
public final class IosgramLangCustomizer {

    public static final String PREFS_NAME = "iosgram_custom_strings";
    private static final String KEY_ENABLED = "__enabled";
    private static final String KEY_PREFIX = "k:";
    private static final String UNDO_FILE_NAME = "iosgram_lang_undo.json";
    public static final int MAX_ENTRIES = 30000;

    private static final ConcurrentHashMap<String, String> byKey = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, String> byKeyHash = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, String> byRes = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Integer> resIdCache = new ConcurrentHashMap<>();
    private static volatile SparseIntArray resIdToHash;
    private static volatile boolean resIdBindingsAttempted;
    private static volatile boolean initialized;
    private static volatile boolean enabled = true;
    private static volatile boolean empty = true;
    private static volatile boolean hasTextOverrides;
    private static volatile boolean bypassForDefaultLookup;

    private static final Object dictLock = new Object();
    private static String dictCacheKey;
    private static SoftReference<LinkedHashMap<String, String>> dictCacheRef = new SoftReference<>(null);

    private static final Pattern FMT_TOKEN_PAT = Pattern.compile(
        "%%|%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z@]|\\bun\\d\\b"
    );

    private IosgramLangCustomizer() {
    }

    public static final class StringEntry {
        public final String key;       // Telegram LocaleController key, "@iOS.Key", or "tab:<id>"
        public final String hintRu;    // Clear short RU descriptor if needed
        public final String hintEn;    // Clear short EN descriptor
        public final String[] aliases; // Extra LocaleController keys synced simultaneously

        public StringEntry(String key, String hintRu, String hintEn, String... aliases) {
            this.key = key;
            this.hintRu = hintRu;
            this.hintEn = hintEn;
            this.aliases = aliases != null ? aliases : new String[0];
        }

        public String hint() {
            return IosgramConfig.isRussian() ? hintRu : hintEn;
        }
    }

    public static final class Category {
        public final String id;
        public final String titleRu;
        public final String titleEn;
        public final String subtitleRu;
        public final String subtitleEn;
        public final boolean pinnedExpanded;
        public final StringEntry[] entries;

        public Category(String id, String titleRu, String titleEn, String subtitleRu, String subtitleEn, boolean pinnedExpanded, StringEntry... entries) {
            this.id = id;
            this.titleRu = titleRu;
            this.titleEn = titleEn;
            this.subtitleRu = subtitleRu;
            this.subtitleEn = subtitleEn;
            this.pinnedExpanded = pinnedExpanded;
            this.entries = entries;
        }

        public String title() {
            return IosgramConfig.isRussian() ? titleRu : titleEn;
        }

        public String subtitle() {
            return IosgramConfig.isRussian() ? subtitleRu : subtitleEn;
        }
    }

    /** Most visible UI labels pinned expanded at the top; remaining sections collapse smoothly below. */
    public static final Category[] CATEGORIES = new Category[]{
        new Category(
            "tabs",
            "Вкладки внизу (таббар)", "Bottom Tab Bar",
            "Главные подписи нижней панели навигации", "Primary labels on the bottom tab bar",
            true,
            new StringEntry("MainTabsChats", "Вкладка «Чаты»", "Chats tab", "tab:chats"),
            new StringEntry("MainTabsContacts", "Вкладка «Контакты»", "Contacts tab", "tab:contacts"),
            new StringEntry("MainTabsCalls", "Вкладка «Звонки»", "Calls tab", "tab:calls"),
            new StringEntry("Settings", "Вкладка и экран «Настройки»", "Settings tab & title", "tab:settings"),
            new StringEntry("tab:saved", "Вкладка «Избранное»", "Saved tab", "SavedMessages"),
            new StringEntry("tab:music", "Вкладка «Музыка»", "Music tab"),
            new StringEntry("tab:feed", "Вкладка «Новости»", "News tab"),
            new StringEntry("tab:profile", "Вкладка «Профиль»", "Profile tab")
        ),
        new Category(
            "statuses",
            "Статусы собеседников", "Peer Statuses",
            "То, что видно под именем в чате и профиле", "Shown right beneath names in chats & profiles",
            true,
            new StringEntry("Online", "В сети", "Online status"),
            new StringEntry("Lately", "Был(а) недавно", "Last seen recently"),
            new StringEntry("WithinAWeek", "Был(а) на этой неделе", "Last seen within a week"),
            new StringEntry("WithinAMonth", "Был(а) в этом месяце", "Last seen within a month"),
            new StringEntry("ALongTimeAgo", "Был(а) давно", "Last seen a long time ago"),
            new StringEntry("Offline", "Не в сети", "Offline"),
            new StringEntry("Bot", "Подпись бота", "Bot label"),
            new StringEntry("HiddenName", "Удалённый аккаунт", "Deleted account"),
            new StringEntry("ServiceNotifications", "Служебные уведомления", "Service notifications")
        ),
        new Category(
            "actions",
            "Действия в чате («печатает…»)", "Live Chat Actions",
            "Живые статусы, когда собеседник что-то делает", "Live typing & upload indicators",
            true,
            new StringEntry("Typing", "Печатает сообщение", "Typing indicator"),
            new StringEntry("RecordingAudio", "Записывает голосовое", "Recording voice"),
            new StringEntry("RecordingRound", "Записывает видеокружок", "Recording video note"),
            new StringEntry("SendingPhoto", "Отправляет фото", "Sending photo"),
            new StringEntry("SendingVideo", "Отправляет видео", "Sending video"),
            new StringEntry("SendingFile", "Отправляет файл", "Sending file"),
            new StringEntry("ChoosingSticker", "Выбирает стикер", "Choosing sticker")
        ),
        new Category(
            "chatlist",
            "Список чатов и сеть", "Chat List & Network",
            "Заголовки, поиск, статус подключения", "Headers, search bar, connection states",
            false,
            new StringEntry("AppName", "Название приложения", "App name"),
            new StringEntry("@Common.Edit", "Кнопка «Изм.» в шапке", "Short «Edit» button in header"),
            new StringEntry("Search", "Поле поиска", "Search placeholder"),
            new StringEntry("FilterAllChats", "Вкладка «Все чаты»", "All Chats folder"),
            new StringEntry("ArchivedChats", "Архив чатов", "Archived chats"),
            new StringEntry("Connecting", "Соединение…", "Connecting state"),
            new StringEntry("Updating", "Обновление…", "Updating state"),
            new StringEntry("WaitingForNetwork", "Ожидание сети…", "Waiting for network"),
            new StringEntry("ConnectingToProxy", "Подключение к прокси…", "Connecting to proxy"),
            new StringEntry("Draft", "Метка «Черновик»", "Draft badge"),
            new StringEntry("You", "Метка «Вы»", "«You» prefix"),
            new StringEntry("NoChats", "Пустой список чатов", "Empty chat list")
        ),
        new Category(
            "chat",
            "Чат, ввод и меню сообщения", "Chat, Input & Message Menu",
            "Поле ввода и основные пункты контекстного меню", "Composer & context menu actions",
            false,
            new StringEntry("Message", "Подсказка в поле ввода", "Message input placeholder"),
            new StringEntry("Send", "Кнопка «Отправить»", "Send action"),
            new StringEntry("Reply", "Ответить", "Reply"),
            new StringEntry("Forward", "Переслать", "Forward"),
            new StringEntry("Copy", "Скопировать", "Copy"),
            new StringEntry("Edit", "Изменить", "Edit"),
            new StringEntry("Delete", "Удалить", "Delete"),
            new StringEntry("PinMessage", "Закрепить", "Pin message"),
            new StringEntry("UnpinMessage", "Открепить", "Unpin message"),
            new StringEntry("Select", "Выбрать", "Select"),
            new StringEntry("SaveToGallery", "Сохранить в галерею", "Save to gallery"),
            new StringEntry("EditedMessage", "Метка «изменено»", "Edited stamp"),
            new StringEntry("ForwardedMessage", "Пересланное сообщение", "Forwarded header"),
            new StringEntry("MuteNotifications", "Выключить звук", "Mute notifications"),
            new StringEntry("UnmuteNotifications", "Включить звук", "Unmute notifications")
        ),
        new Category(
            "settings",
            "Разделы настроек", "Settings Sections",
            "Названия пунктов внутри экрана «Настройки»", "Row titles inside Settings",
            false,
            new StringEntry("MyProfile", "Мой профиль", "My Profile"),
            new StringEntry("NotificationsAndSounds", "Уведомления и звуки", "Notifications & Sounds"),
            new StringEntry("PrivacySettings", "Конфиденциальность", "Privacy & Security"),
            new StringEntry("DataSettings", "Данные и память", "Data & Storage"),
            new StringEntry("ChatSettings", "Оформление / Настройки чатов", "Appearance / Chat Settings"),
            new StringEntry("Filters", "Папки с чатами", "Chat Folders"),
            new StringEntry("Devices", "Устройства", "Devices"),
            new StringEntry("PowerSaving", "Энергосбережение", "Power Saving"),
            new StringEntry("Language", "Язык", "Language"),
            new StringEntry("TelegramPremium", "Telegram Premium", "Telegram Premium"),
            new StringEntry("TelegramStars", "Звёзды Telegram", "Telegram Stars"),
            new StringEntry("AskAQuestion", "Задать вопрос", "Ask a Question"),
            new StringEntry("TelegramFAQ", "Вопросы о Telegram", "Telegram FAQ"),
            new StringEntry("LogOut", "Выйти", "Log Out")
        ),
        new Category(
            "common",
            "Кнопки, диалоги и создание", "Buttons, Alerts & Creation",
            "Общие кнопки подтверждения и заголовки", "Shared action buttons & titles",
            false,
            new StringEntry("OK", "ОК", "OK"),
            new StringEntry("Cancel", "Отмена", "Cancel"),
            new StringEntry("Done", "Готово", "Done"),
            new StringEntry("Save", "Сохранить", "Save"),
            new StringEntry("Close", "Закрыть", "Close"),
            new StringEntry("Back", "Назад", "Back"),
            new StringEntry("Next", "Далее", "Next"),
            new StringEntry("Continue", "Продолжить", "Continue"),
            new StringEntry("Apply", "Применить", "Apply"),
            new StringEntry("Reset", "Сбросить", "Reset"),
            new StringEntry("ShareFile", "Поделиться", "Share"),
            new StringEntry("ClearHistory", "Очистить историю", "Clear history"),
            new StringEntry("BlockContact", "Заблокировать", "Block contact"),
            new StringEntry("NewGroup", "Новая группа", "New group"),
            new StringEntry("NewChannel", "Новый канал", "New channel"),
            new StringEntry("NewSecretChat", "Секретный чат", "New secret chat")
        )
    };

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static void ensureLoaded() {
        if (!initialized) {
            reload();
        }
    }

    /** Reloads custom strings from SharedPreferences (also called by {@link IosgramSettingsBackup}). */
    public static synchronized void reload() {
        byKey.clear();
        byKeyHash.clear();
        byRes.clear();
        boolean anyText = false;
        try {
            final Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) {
                empty = true;
                hasTextOverrides = false;
                return;
            }
            final SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            enabled = sp.getBoolean(KEY_ENABLED, true);
            final Map<String, ?> all = sp.getAll();
            final boolean bulk = all.size() > 96;
            for (Map.Entry<String, ?> e : all.entrySet()) {
                final String rawK = e.getKey();
                if (rawK == null || !rawK.startsWith(KEY_PREFIX)) continue;
                if (!(e.getValue() instanceof String)) continue;
                final String val = (String) e.getValue();
                if (val.isEmpty()) continue;
                final String k = rawK.substring(KEY_PREFIX.length());
                if (k.startsWith("i18n:") || k.startsWith("txt:")) anyText = true;
                putInMemory(ctx, k, val, bulk);
            }
            empty = byKey.isEmpty();
            hasTextOverrides = anyText;
            initialized = true;
        } catch (Throwable e) {
            FileLog.e(e);
            empty = true;
            hasTextOverrides = false;
            initialized = true;
        }
    }

    private static void putInMemory(Context ctx, String key, String val, boolean skipResLookup) {
        byKey.put(key, val);
        if (!key.startsWith("@") && !key.startsWith("tab:") && !key.startsWith("i18n:") && !key.startsWith("txt:")) {
            byKeyHash.put(key.hashCode(), val);
            if (!skipResLookup && ctx != null) {
                final int id = resolveStringResId(ctx, key);
                if (id != 0) {
                    byRes.put(id, val);
                }
            }
        }
    }

    private static SparseIntArray getResIdToHash(Context ctx) {
        final SparseIntArray cached = resIdToHash;
        if (cached != null || resIdBindingsAttempted || ctx == null) return cached;
        synchronized (dictLock) {
            if (resIdToHash != null || resIdBindingsAttempted) return resIdToHash;
            resIdBindingsAttempted = true;
            try (InputStream stream = new BufferedInputStream(ctx.getResources().getAssets().open("string_resource_ids.bin"))) {
                final SerializedData data = new SerializedData(stream);
                final int count = data.readInt32(true);
                final SparseIntArray map = new SparseIntArray(Math.max(16, count));
                for (int a = 0; a < count; a++) {
                    final int resId = data.readInt32(true);
                    final int resHash = data.readInt32(true);
                    map.append(resId, resHash);
                }
                resIdToHash = map;
            } catch (Throwable e) {
                FileLog.e(e);
            }
            return resIdToHash;
        }
    }

    private static int resolveStringResId(Context ctx, String key) {
        final Integer cached = resIdCache.get(key);
        if (cached != null) return cached;
        int id = 0;
        try {
            id = ctx.getResources().getIdentifier(key, "string", ctx.getPackageName());
        } catch (Throwable ignore) {
        }
        resIdCache.put(key, id);
        return id;
    }

    public static boolean isEnabled() {
        ensureLoaded();
        return enabled;
    }

    public static void setEnabled(boolean value) {
        ensureLoaded();
        enabled = value;
        prefs().edit().putBoolean(KEY_ENABLED, value).apply();
    }

    /** Fast O(1) override called from {@code LocaleController.getStringV2} and plural helpers. */
    public static String override(String key, int res) {
        if (bypassForDefaultLookup) return null;
        if (!initialized) {
            if (ApplicationLoader.applicationContext == null) return null;
            reload();
        }
        if (!enabled || empty) return null;
        if (key != null) {
            final String v = byKey.get(key);
            if (v != null) return v;
        }
        if (res != 0) {
            final String cached = byRes.get(res);
            if (cached != null) return cached;
            if (!byKeyHash.isEmpty()) {
                final SparseIntArray map = getResIdToHash(ApplicationLoader.applicationContext);
                if (map != null) {
                    final int h = map.get(res);
                    if (h != 0) {
                        final String hv = byKeyHash.get(h);
                        if (hv != null) {
                            byRes.put(res, hv);
                            return hv;
                        }
                    }
                }
            }
        }
        return null;
    }

    /** Fast O(1) override called from {@link IosgramConfig#t(String, String)}. */
    public static String overrideText(String enKey, String resolved) {
        if (bypassForDefaultLookup) return null;
        if (!initialized) {
            if (ApplicationLoader.applicationContext == null) return null;
            reload();
        }
        if (!enabled || !hasTextOverrides) return null;
        if (enKey != null && !enKey.isEmpty()) {
            final String v = byKey.get("i18n:" + enKey);
            if (v != null) return v;
        }
        if (resolved != null && !resolved.isEmpty()) {
            return byKey.get("txt:" + resolved);
        }
        return null;
    }

    /** Fast O(1) override called from {@link IosStrings#ios(String, int)}. */
    public static String overrideIos(String iosKey) {
        if (bypassForDefaultLookup || iosKey == null) return null;
        ensureLoaded();
        if (!enabled || empty) return null;
        return byKey.get("@" + iosKey);
    }

    /** Fast O(1) override called from {@link IosgramTabs#title(String)}. */
    public static String overrideTab(String tabId) {
        if (bypassForDefaultLookup || tabId == null) return null;
        ensureLoaded();
        if (!enabled || empty) return null;
        return byKey.get("tab:" + tabId);
    }

    public static String getCustom(String key) {
        ensureLoaded();
        return byKey.get(key);
    }

    public static void setEntry(StringEntry entry, String rawValue) {
        final String trimmed = rawValue == null ? "" : rawValue.trim();
        final SharedPreferences.Editor ed = prefs().edit();
        applyKeyEdit(ed, entry.key, trimmed);
        for (String alias : entry.aliases) {
            applyKeyEdit(ed, alias, trimmed);
        }
        ed.apply();
        empty = byKey.isEmpty();
    }

    public static void setRawKey(String key, String rawValue) {
        if (TextUtils.isEmpty(key)) return;
        final String trimmed = rawValue == null ? "" : rawValue.trim();
        final SharedPreferences.Editor ed = prefs().edit();
        applyKeyEdit(ed, key.trim(), trimmed);
        ed.apply();
        empty = byKey.isEmpty();
    }

    public static void setBatch(Map<String, String> edits) {
        if (edits == null || edits.isEmpty()) return;
        ensureLoaded();
        final SharedPreferences.Editor ed = prefs().edit();
        final boolean bulk = edits.size() > 64;
        int written = 0;
        for (Map.Entry<String, String> e : edits.entrySet()) {
            final String rawK = e.getKey();
            if (TextUtils.isEmpty(rawK)) continue;
            final String k = rawK.trim();
            final String v = e.getValue() == null ? "" : e.getValue().trim();
            if (v.isEmpty()) {
                applyKeyEdit(ed, k, "", bulk);
            } else if (byKey.containsKey(k) || byKey.size() < MAX_ENTRIES) {
                applyKeyEdit(ed, k, v, bulk);
                written++;
            }
        }
        if (written > 0) ed.putBoolean(KEY_ENABLED, true);
        ed.apply();
        enabled = enabled || written > 0;
        empty = byKey.isEmpty();
        recomputeHasTextOverrides();
    }

    public static Map<String, String> getAllCustom() {
        ensureLoaded();
        return new LinkedHashMap<>(byKey);
    }

    private static void recomputeHasTextOverrides() {
        for (String k : byKey.keySet()) {
            if (k.startsWith("i18n:") || k.startsWith("txt:")) {
                hasTextOverrides = true;
                return;
            }
        }
        hasTextOverrides = false;
    }

    private static void applyKeyEdit(SharedPreferences.Editor ed, String key, String value) {
        applyKeyEdit(ed, key, value, false);
        if (key.startsWith("i18n:") || key.startsWith("txt:")) {
            if (!value.isEmpty()) hasTextOverrides = true;
            else recomputeHasTextOverrides();
        }
    }

    private static void applyKeyEdit(SharedPreferences.Editor ed, String key, String value, boolean skipResLookup) {
        final Context ctx = ApplicationLoader.applicationContext;
        if (value.isEmpty()) {
            ed.remove(KEY_PREFIX + key);
            byKey.remove(key);
            byKeyHash.remove(key.hashCode());
            if (ctx != null && !key.startsWith("@") && !key.startsWith("tab:") && !key.startsWith("i18n:") && !key.startsWith("txt:")) {
                final Integer cached = resIdCache.get(key);
                if (cached != null && cached != 0) byRes.remove(cached);
                else if (!skipResLookup) {
                    final int id = resolveStringResId(ctx, key);
                    if (id != 0) byRes.remove(id);
                }
            }
        } else {
            ed.putString(KEY_PREFIX + key, value);
            if (ctx != null) putInMemory(ctx, key, value, skipResLookup);
            else byKey.put(key, value);
        }
    }

    public static void resetAll() {
        final SharedPreferences sp = prefs();
        final SharedPreferences.Editor ed = sp.edit();
        for (String k : sp.getAll().keySet()) {
            if (k != null && k.startsWith(KEY_PREFIX)) {
                ed.remove(k);
            }
        }
        ed.apply();
        byKey.clear();
        byKeyHash.clear();
        byRes.clear();
        empty = true;
        hasTextOverrides = false;
    }

    /** Counts distinct user-modified logical entries (collapsing synced aliases). */
    public static int customCount() {
        ensureLoaded();
        if (byKey.isEmpty()) return 0;
        final java.util.HashSet<String> aliasSet = new java.util.HashSet<>();
        for (Category c : CATEGORIES) {
            for (StringEntry se : c.entries) {
                for (String a : se.aliases) aliasSet.add(a);
            }
        }
        int cnt = 0;
        for (String k : byKey.keySet()) {
            if (!aliasSet.contains(k)) cnt++;
        }
        return cnt;
    }

    public static int customCountInCategory(Category cat) {
        ensureLoaded();
        int cnt = 0;
        for (StringEntry se : cat.entries) {
            if (byKey.containsKey(se.key)) cnt++;
        }
        return cnt;
    }

    /** Returns the un-overridden string in the user's currently active base language. */
    public static String resolveBaseDefault(String key) {
        if (TextUtils.isEmpty(key)) return "";
        bypassForDefaultLookup = true;
        try {
            if (key.startsWith("tab:")) {
                final String tid = key.substring(4);
                switch (tid) {
                    case "contacts": return t("Контакты", "Contacts");
                    case "calls": return t("Звонки", "Calls");
                    case "chats": return t("Чаты", "Chats");
                    case "settings": return t("Настройки", "Settings");
                    case "saved": return t("Избранное", "Saved");
                    case "music": return t("Музыка", "Music");
                    case "feed": return t("Новости", "News");
                    case "profile": return t("Профиль", "Profile");
                    default: return tid;
                }
            }
            if (key.startsWith("@")) {
                final String v = IosStrings.ios(key.substring(1), 0);
                return !TextUtils.isEmpty(v) ? v : key;
            }
            if (key.startsWith("i18n:")) {
                final String en = key.substring(5);
                return t(en, en);
            }
            if (key.startsWith("txt:")) {
                return key.substring(4);
            }
            final Context ctx = ApplicationLoader.applicationContext;
            final int id = ctx != null ? resolveStringResId(ctx, key) : 0;
            final String v = id != 0 ? LocaleController.getString(key, id) : LocaleController.getString(key);
            return !TextUtils.isEmpty(v) ? v : key;
        } catch (Throwable ignore) {
            return key;
        } finally {
            bypassForDefaultLookup = false;
        }
    }

    /** Returns non-curated custom keys added manually or via the full dictionary browser. */
    public static Map<String, String> getExtraCustomKeys() {
        ensureLoaded();
        final java.util.HashSet<String> known = new java.util.HashSet<>();
        for (Category c : CATEGORIES) {
            for (StringEntry se : c.entries) {
                known.add(se.key);
                for (String a : se.aliases) known.add(a);
            }
        }
        final LinkedHashMap<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : byKey.entrySet()) {
            if (!known.contains(e.getKey())) {
                out.put(e.getKey(), e.getValue());
            }
        }
        return out;
    }

    public static void clearDictionaryCache() {
        synchronized (dictLock) {
            dictCacheKey = null;
            dictCacheRef = new SoftReference<>(null);
        }
    }

    /** Keys whose format must stay intact during bulk find-replace / style transforms. */
    public static boolean isProtectedKey(String key) {
        if (TextUtils.isEmpty(key)) return true;
        return key.startsWith("formatter")
            || key.startsWith("chatDate")
            || "chatFullDate".equals(key)
            || "formatDateAtTime".equals(key)
            || "LanguageCode".equals(key)
            || "PluralCode".equals(key)
            || "BaseLangCode".equals(key)
            || "LanguageName".equals(key)
            || "LanguageNameInEnglish".equals(key)
            || "IosLowercase".equals(key)
            || "Timeformat".equals(key)
            || key.startsWith("Timeformat");
    }

    /** Checks that every printf/plural placeholder token present in {@code baseVal} is preserved in {@code newVal}. */
    public static boolean validatePlaceholders(String baseVal, String newVal) {
        if (TextUtils.isEmpty(baseVal)) return true;
        if (TextUtils.isEmpty(newVal)) return false;
        final HashMap<String, Integer> a = new HashMap<>();
        final HashMap<String, Integer> b = new HashMap<>();
        final Matcher ma = FMT_TOKEN_PAT.matcher(baseVal);
        while (ma.find()) {
            final String tok = ma.group();
            a.put(tok, a.getOrDefault(tok, 0) + 1);
        }
        if (a.isEmpty()) return true;
        final Matcher mb = FMT_TOKEN_PAT.matcher(newVal);
        while (mb.find()) {
            final String tok = mb.group();
            b.put(tok, b.getOrDefault(tok, 0) + 1);
        }
        return a.equals(b);
    }

    private static String activeLangCode() {
        try {
            final LocaleController.LocaleInfo li = LocaleController.getInstance().getCurrentLocaleInfo();
            if (li != null && !TextUtils.isEmpty(li.shortName)) {
                return li.shortName.toLowerCase(Locale.ROOT);
            }
        } catch (Throwable ignore) {
        }
        return "en";
    }

    /**
     * Builds (and softly caches) the full dictionary of UI strings for the active language:
     * active Telegram XML pack (incl. plurals), all compiled {@code R.string} entries via
     * {@code string_resource_ids.bin}, {@code assets/ios_strings/<lang>.txt},
     * {@code assets/iosgram_i18n/<lang>.tsv}, and curated {@link #CATEGORIES} (incl. {@code tab:*}).
     */
    public static LinkedHashMap<String, String> loadFullDictionary() {
        final Context ctx = ApplicationLoader.applicationContext;
        if (ctx == null) return new LinkedHashMap<>();
        final String lang = activeLangCode();
        long mtime = 0L;
        try {
            final LocaleController.LocaleInfo li = LocaleController.getInstance().getCurrentLocaleInfo();
            final File f = li != null ? li.getPathToFile() : null;
            if (f != null && f.isFile()) mtime = f.lastModified();
        } catch (Throwable ignore) {}
        final String cacheKey = lang + ":" + mtime + ":" + IosgramConfig.getLowercaseMode();

        synchronized (dictLock) {
            if (cacheKey.equals(dictCacheKey)) {
                final LinkedHashMap<String, String> cached = dictCacheRef.get();
                if (cached != null) return cached;
            }
        }

        final LinkedHashMap<String, String> dict = new LinkedHashMap<>(12000);
        // 1. Active Telegram external/local/cloud XML pack (all ~10k+ keys + plural forms)
        try {
            final HashMap<String, String> ext = LocaleController.getInstance().getCurrentLocaleStrings();
            if (ext != null) dict.putAll(ext);
        } catch (Throwable e) {
            FileLog.e(e);
        }

        // 2. All compiled R.string keys (fills gaps and handles built-in English without XML file)
        final SparseIntArray idMap = getResIdToHash(ctx);
        if (idMap != null && idMap.size() > 0) {
            final Resources res = ctx.getResources();
            bypassForDefaultLookup = true;
            try {
                for (int i = 0, n = idMap.size(); i < n; i++) {
                    final int resId = idMap.keyAt(i);
                    try {
                        final String name = res.getResourceEntryName(resId);
                        if (TextUtils.isEmpty(name) || dict.containsKey(name)) continue;
                        final String val = LocaleController.getString(name, resId);
                        if (val != null && !val.startsWith("LOC_ERR:")) {
                            dict.put(name, val);
                        }
                    } catch (Throwable ignore) {}
                }
            } finally {
                bypassForDefaultLookup = false;
            }
        }

        // 3. iOS overrides & @iOS.* keys (if active language has an asset file)
        final String[] iosCandidates = { "ios_strings/" + lang + ".txt", "ios_strings/en.txt" };
        for (String path : iosCandidates) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(ctx.getAssets().open(path), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    final int tab = line.indexOf('\t');
                    if (tab <= 0) continue;
                    final String k = line.substring(0, tab).trim();
                    final String v = line.substring(tab + 1).replace("\\n", "\n").replace("\\t", "\t");
                    if (!k.isEmpty()) dict.put(k, v);
                }
                break;
            } catch (Throwable ignore) {}
        }

        // 4. iOSgram custom UI strings (assets/iosgram_i18n/<lang>.tsv -> key "i18n:<en>")
        final String[] igCandidates = { "iosgram_i18n/" + lang + ".tsv", "iosgram_i18n/ru.tsv", "iosgram_i18n/en.tsv" };
        for (String path : igCandidates) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(ctx.getAssets().open(path), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    final int tab = line.indexOf('\t');
                    if (tab <= 0) continue;
                    final String en = line.substring(0, tab).trim();
                    final String tr = line.substring(tab + 1).replace("\\n", "\n");
                    if (!en.isEmpty()) {
                        dict.putIfAbsent("i18n:" + en, path.endsWith("/" + lang + ".tsv") ? tr : en);
                    }
                }
                break;
            } catch (Throwable ignore) {}
        }

        // 5. Curated entries (incl. tab:* and aliases)
        for (Category c : CATEGORIES) {
            for (StringEntry se : c.entries) {
                dict.putIfAbsent(se.key, resolveBaseDefault(se.key));
                for (String a : se.aliases) {
                    dict.putIfAbsent(a, resolveBaseDefault(a));
                }
            }
        }

        synchronized (dictLock) {
            dictCacheKey = cacheKey;
            dictCacheRef = new SoftReference<>(dict);
        }
        return dict;
    }

    /** Searches across the entire app string dictionary (key, base value, and current custom value). */
    public static List<String[]> searchAllStrings(String query, int limit) {
        final ArrayList<String[]> out = new ArrayList<>();
        if (TextUtils.isEmpty(query) || query.trim().length() < 1) return out;
        ensureLoaded();
        final String q = query.trim().toLowerCase(Locale.ROOT);
        final int cap = Math.max(1, limit);
        final LinkedHashMap<String, String> dict = loadFullDictionary();
        final HashSet<String> curated = new HashSet<>();
        for (Category c : CATEGORIES) {
            for (StringEntry se : c.entries) curated.add(se.key);
        }
        final ArrayList<String[]> exact = new ArrayList<>();
        final ArrayList<String[]> starts = new ArrayList<>();
        final ArrayList<String[]> curatedHits = new ArrayList<>();
        final ArrayList<String[]> rest = new ArrayList<>();
        for (Map.Entry<String, String> e : dict.entrySet()) {
            final String k = e.getKey();
            final String v = e.getValue() == null ? "" : e.getValue();
            final String cur = byKey.get(k);
            final String kl = k.toLowerCase(Locale.ROOT);
            final String vl = v.toLowerCase(Locale.ROOT);
            final String cl = cur != null ? cur.toLowerCase(Locale.ROOT) : "";
            if (kl.equals(q) || vl.equals(q) || (!cl.isEmpty() && cl.equals(q))) {
                exact.add(new String[]{k, v});
            } else if (kl.startsWith(q) || vl.startsWith(q) || (!cl.isEmpty() && cl.startsWith(q))) {
                starts.add(new String[]{k, v});
            } else if (curated.contains(k) && (kl.contains(q) || vl.contains(q) || cl.contains(q))) {
                curatedHits.add(new String[]{k, v});
            } else if (kl.contains(q) || vl.contains(q) || cl.contains(q)) {
                rest.add(new String[]{k, v});
            }
        }
        for (String[] r : exact) { if (out.size() < cap) out.add(r); }
        for (String[] r : starts) { if (out.size() < cap) out.add(r); }
        for (String[] r : curatedHits) { if (out.size() < cap) out.add(r); }
        for (String[] r : rest) { if (out.size() < cap) out.add(r); }
        return out;
    }

    /** Searches the full app string dictionary for extra keys matching {@code query}. */
    public static List<String[]> searchAssetDictionary(String query, int limit) {
        if (TextUtils.isEmpty(query) || query.trim().length() < 2) return new ArrayList<>();
        return searchAllStrings(query, limit);
    }

    private static File undoFile() {
        return new File(ApplicationLoader.getFilesDirFixed(), UNDO_FILE_NAME);
    }

    public static void saveUndoSnapshot() {
        try {
            final byte[] bytes = exportJson().getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream fos = new FileOutputStream(undoFile())) {
                fos.write(bytes);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static boolean hasUndoSnapshot() {
        final File f = undoFile();
        return f.isFile() && f.length() > 2;
    }

    public static int restoreUndoSnapshot() {
        final File f = undoFile();
        if (!f.isFile()) return -1;
        try (FileInputStream fis = new FileInputStream(f)) {
            final byte[] buf = new byte[(int) Math.min(f.length(), 16L * 1024 * 1024)];
            int off = 0, n;
            while (off < buf.length && (n = fis.read(buf, off, buf.length - off)) > 0) off += n;
            final String raw = new String(buf, 0, off, StandardCharsets.UTF_8);
            resetAll();
            return importJson(raw);
        } catch (Throwable e) {
            FileLog.e(e);
            return -1;
        }
    }

    public static String summaryBadge() {
        final int n = customCount();
        if (n <= 0) return t("По умолчанию", "Default");
        if (!isEnabled()) return t("Выкл. (", "Off (") + n + ")";
        return n + t(" изм.", " edited");
    }

    public static String exportJson() {
        ensureLoaded();
        try {
            final JSONObject root = new JSONObject();
            root.put("format", "iosgram-custom-lang-v1");
            final LocaleController.LocaleInfo li = LocaleController.getInstance().getCurrentLocaleInfo();
            root.put("baseLang", li != null ? li.shortName : "ru");
            final JSONObject strings = new JSONObject();
            for (Map.Entry<String, String> e : byKey.entrySet()) {
                strings.put(e.getKey(), e.getValue());
            }
            root.put("strings", strings);
            return root.toString(2);
        } catch (Throwable e) {
            return "{}";
        }
    }

    public static int importJson(String raw) {
        if (TextUtils.isEmpty(raw)) return -1;
        try {
            final JSONObject root = new JSONObject(raw.trim());
            final JSONObject strings = root.optJSONObject("strings") != null ? root.getJSONObject("strings") : root;
            final SharedPreferences.Editor ed = prefs().edit();
            int count = 0;
            final Iterator<String> it = strings.keys();
            while (it.hasNext() && count < MAX_ENTRIES) {
                final String k = it.next();
                if (k == null || k.startsWith("__") || "format".equals(k) || "baseLang".equals(k)) continue;
                final Object v = strings.opt(k);
                if (v instanceof String && !((String) v).trim().isEmpty()) {
                    ed.putString(KEY_PREFIX + k, ((String) v).trim());
                    count++;
                }
            }
            ed.putBoolean(KEY_ENABLED, true);
            ed.apply();
            reload();
            return count;
        } catch (Throwable e) {
            return -1;
        }
    }

    /** Flushes caches and immediately refreshes all open fragments & bottom tabbar labels. */
    public static void applyAndRefresh(INavigationLayout layout) {
        reload();
        IosStrings.invalidateCache();
        AndroidUtilities.runOnUIThread(() -> {
            try {
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                final MainTabsActivity mta = MainTabsActivity.iosgramCurrent();
                if (mta != null) {
                    mta.onIosConfigChanged();
                }
                if (layout != null) {
                    layout.rebuildAllFragmentViews(false, false);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }
}
