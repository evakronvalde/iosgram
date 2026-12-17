package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * #73 N1: two menus — {@link #custom()} the chat long-press menu (chat actions only) and {@link #tabEntries()} the extra
 * items of the «Чаты» tab-button menu (settings sections, bots, links). Older saves that mixed both are split once.
 *
 * F6.3/F6.4: the user's chat-list long-press menu. An ordered list of entries — the stock actions, extra chat actions,
 * shortcuts to settings sections, bots and links — stored as JSON in the iOSgram prefs. Reading validates everything:
 * unknown kinds / keys, broken bots and links are dropped; an empty or unreadable list means the stock menu.
 */
public final class IosgramChatMenu {

    private IosgramChatMenu() {
    }

    public static final String KIND_ACTION = "a", KIND_SETTING = "s", KIND_BOT = "b", KIND_LINK = "l", KIND_TAB = "t";

    // #75 P1: actions of the other tab-button menus (one menu per tab, the key prefix tells the tab)
    public static final String T_CONTACT_NEW = "c_new", T_CONTACT_INVITE = "c_invite", T_CONTACT_CALLS = "c_calls",
        T_CONTACT_SAVED = "c_saved";
    public static final String T_CALL_NEW = "k_new", T_CALL_CONTACTS = "k_contacts";
    public static final String T_PROFILE_EDIT = "p_edit", T_PROFILE_QR = "p_qr", T_PROFILE_LINK = "p_link", T_PROFILE_SAVED = "p_saved",
        T_PROFILE_STATUS = "p_status";
    public static final String T_MUSIC_SHUFFLE = "m_shuffle", T_MUSIC_SONGS = "m_songs", T_MUSIC_PLAYLISTS = "m_playlists",
        T_MUSIC_ALBUMS = "m_albums", T_MUSIC_ARTISTS = "m_artists", T_MUSIC_FAVORITES = "m_favorites", T_MUSIC_DOWNLOADED = "m_downloaded";
    public static final String T_FEED_REFRESH = "f_refresh", T_FEED_MARK_READ = "f_read", T_FEED_CHANNELS = "f_channels";
    public static final String T_SAVED_OPEN = "sv_open", T_SAVED_VIEW_CHATS = "sv_chats", T_SAVED_SEARCH = "sv_search";
    public static final String T_MINIAPP_OPEN = "ma_open", T_MINIAPP_EDIT_TABS = "ma_tabs";

    /** #75 P1: what each tab-button menu can hold. Bots and links (not tied to a screen) stay in «Чаты». */
    public static List<Entry> tabPalette(String tab) {
        final ArrayList<Entry> r = new ArrayList<>();
        switch (tab == null ? "" : tab) {
            case IosgramTabs.CONTACTS:
                for (String k : new String[]{T_CONTACT_NEW, T_CONTACT_INVITE, T_CONTACT_CALLS, T_CONTACT_SAVED}) r.add(new Entry(KIND_TAB, k, null));
                break;
            case IosgramTabs.CALLS:
                for (String k : new String[]{T_CALL_NEW, T_CALL_CONTACTS}) r.add(new Entry(KIND_TAB, k, null));
                break;
            case IosgramTabs.SETTINGS:
                for (String k : SETTINGS) r.add(new Entry(KIND_SETTING, k, null));
                break;
            case IosgramTabs.PROFILE:
                for (String k : new String[]{T_PROFILE_EDIT, T_PROFILE_STATUS, T_PROFILE_QR, T_PROFILE_LINK, T_PROFILE_SAVED}) r.add(new Entry(KIND_TAB, k, null));
                break;
            case IosgramTabs.MUSIC:
                for (String k : new String[]{T_MUSIC_SHUFFLE, T_MUSIC_SONGS, T_MUSIC_PLAYLISTS, T_MUSIC_ALBUMS, T_MUSIC_ARTISTS, T_MUSIC_FAVORITES, T_MUSIC_DOWNLOADED}) {
                    r.add(new Entry(KIND_TAB, k, null));
                }
                break;
            case IosgramTabs.FEED:
                for (String k : new String[]{T_FEED_REFRESH, T_FEED_MARK_READ, T_FEED_CHANNELS}) r.add(new Entry(KIND_TAB, k, null));
                break;
            case IosgramTabs.SAVED:
                for (String k : new String[]{T_SAVED_OPEN, T_SAVED_VIEW_CHATS, T_SAVED_SEARCH}) r.add(new Entry(KIND_TAB, k, null));
                break;
            case IosgramTabs.MINIAPP:
                for (String k : new String[]{T_MINIAPP_OPEN, T_MINIAPP_EDIT_TABS}) r.add(new Entry(KIND_TAB, k, null));
                break;
        }
        return r;
    }

    public static final List<String> MENU_TABS = Arrays.asList(IosgramTabs.CHATS, IosgramTabs.CALLS, IosgramTabs.CONTACTS,
        IosgramTabs.SETTINGS, IosgramTabs.PROFILE, IosgramTabs.MUSIC, IosgramTabs.FEED, IosgramTabs.SAVED, IosgramTabs.MINIAPP);

    public static String tabActionTitle(String key) {
        switch (key) {
            case T_CONTACT_NEW: return t("Новый контакт", "New Contact");
            case T_CONTACT_INVITE: return t("Пригласить друзей", "Invite Friends");
            case T_CONTACT_CALLS: return t("Недавние звонки", "Recent Calls");
            case T_CONTACT_SAVED: return t("Избранное", "Saved Messages");
            case T_CALL_NEW: return t("Новый звонок", "New Call");
            case T_CALL_CONTACTS: return t("Контакты", "Contacts");
            case T_PROFILE_EDIT: return t("Изменить профиль", "Edit Profile");
            case T_PROFILE_STATUS: return t("Сменить эмодзи-статус", "Change Emoji Status");
            case T_PROFILE_QR: return t("QR-код", "QR Code");
            case T_PROFILE_LINK: return t("Скопировать ссылку", "Copy Link");
            case T_PROFILE_SAVED: return t("Избранное", "Saved Messages");
            case T_MUSIC_SHUFFLE: return t("Перемешать всё", "Shuffle All");
            case T_MUSIC_SONGS: return t("Песни", "Songs");
            case T_MUSIC_PLAYLISTS: return t("Плейлисты", "Playlists");
            case T_MUSIC_ALBUMS: return t("Альбомы", "Albums");
            case T_MUSIC_ARTISTS: return t("Артисты", "Artists");
            case T_MUSIC_FAVORITES: return t("Любимые песни", "Favourite Songs");
            case T_MUSIC_DOWNLOADED: return t("Загружено", "Downloaded");
            case T_FEED_REFRESH: return t("Обновить ленту", "Refresh Feed");
            case T_FEED_MARK_READ: return t("Прочитать всё", "Mark All Read");
            case T_FEED_CHANNELS: return t("Настроить вкладки", "Edit Tabs");
            case T_SAVED_OPEN: return t("Открыть чат Избранного", "Open Saved Chat");
            case T_SAVED_VIEW_CHATS: return t("Переключить вид (чаты/список)", "Toggle View (Chats/List)");
            case T_SAVED_SEARCH: return t("Поиск в Избранном", "Search Saved Messages");
            case T_MINIAPP_OPEN: return t("Открыть мини-приложение", "Open Mini App");
            case T_MINIAPP_EDIT_TABS: return t("Настроить вкладку", "Configure Tab");
        }
        return key;
    }

    /** Menu icon (outline; the menus map it to the iOS outline set). */
    public static int tabActionIcon(String key) {
        switch (key) {
            case T_CONTACT_NEW: return R.drawable.msg_contact_add;
            case T_CONTACT_INVITE: return R.drawable.msg_share;
            case T_CONTACT_CALLS: return R.drawable.msg_calls;
            case T_CONTACT_SAVED:
            case T_PROFILE_SAVED: return R.drawable.msg_saved;
            case T_CALL_NEW: return R.drawable.menu_call_create;
            case T_CALL_CONTACTS: return R.drawable.msg_contacts;
            case T_PROFILE_EDIT: return R.drawable.msg_edit;
            case T_PROFILE_STATUS: return R.drawable.msg2_smile_status;
            case T_PROFILE_QR: return R.drawable.msg_qrcode;
            case T_PROFILE_LINK: return R.drawable.msg_link;
            case T_MUSIC_SHUFFLE: return R.drawable.ios_item_list_icons_shuffle;
            case T_MUSIC_SONGS: return R.drawable.ios_item_list_icons_play;
            case T_MUSIC_PLAYLISTS: return R.drawable.msg_list;
            case T_MUSIC_ALBUMS: return R.drawable.msg_photos;
            case T_MUSIC_ARTISTS: return R.drawable.msg_openprofile;
            case T_MUSIC_FAVORITES: return R.drawable.msg_fave;
            case T_MUSIC_DOWNLOADED: return R.drawable.msg_download;
            case T_FEED_REFRESH: return R.drawable.msg_retry;
            case T_FEED_MARK_READ: return R.drawable.msg_markread;
            case T_FEED_CHANNELS: return R.drawable.msg_customize;
            case T_SAVED_OPEN: return R.drawable.msg_saved;
            case T_SAVED_VIEW_CHATS: return R.drawable.msg_topics;
            case T_SAVED_SEARCH: return R.drawable.msg_search;
            case T_MINIAPP_OPEN: return R.drawable.msg_openin;
            case T_MINIAPP_EDIT_TABS: return R.drawable.msg_edit;
        }
        return R.drawable.msg_customize;
    }

    // chat actions (the first five are the stock menu)
    public static final String A_FOLDER = "folder", A_READ = "read", A_PIN = "pin", A_MUTE = "mute", A_DELETE = "delete",
        A_ARCHIVE = "archive", A_CLEAR = "clear", A_PROFILE = "profile", A_STATS = "stats", A_EXPORT = "export",
        A_COPY_LINK = "copylink", A_OPEN_SAVED = "saved";
    public static final List<String> ACTIONS = Arrays.asList(A_FOLDER, A_READ, A_PIN, A_MUTE, A_ARCHIVE, A_CLEAR, A_PROFILE,
        A_STATS, A_EXPORT, A_COPY_LINK, A_DELETE);
    public static final List<String> STOCK = Arrays.asList(A_FOLDER, A_READ, A_PIN, A_MUTE, A_DELETE);

    // settings sections
    public static final String S_NOTIFICATIONS = "notifications", S_PRIVACY = "privacy", S_DATA = "data", S_APPEARANCE = "appearance",
        S_FOLDERS = "folders", S_DEVICES = "devices", S_LANGUAGE = "language", S_POWER = "power", S_STICKERS = "stickers",
        S_IOSGRAM = "iosgram", S_ASSISTANT = "assistant", S_MY_MUSIC = "mymusic", S_SAVED = "savedmsgs";
    public static final List<String> SETTINGS = Arrays.asList(S_NOTIFICATIONS, S_PRIVACY, S_DATA, S_APPEARANCE, S_FOLDERS, S_DEVICES,
        S_LANGUAGE, S_POWER, S_STICKERS, S_SAVED, S_MY_MUSIC, S_ASSISTANT, S_IOSGRAM);

    public static final int MAX_ENTRIES = 16;
    private static final String KEY = "chat_menu";

    public static final class Entry {
        public final String kind;
        public final String key;   // action / setting key, bot user id, link url
        public final String title; // bots and links only

        public Entry(String kind, String key, String title) {
            this.kind = kind;
            this.key = key;
            this.title = title;
        }

        public static Entry action(String key) {
            return new Entry(KIND_ACTION, key, null);
        }

        public String id() {
            return kind + ":" + key;
        }

        public String title() {
            switch (kind) {
                case KIND_ACTION: return actionTitle(key);
                case KIND_SETTING: return settingTitle(key);
                case KIND_TAB: return tabActionTitle(key);
                default: return TextUtils.isEmpty(title) ? key : title;
            }
        }

        public int icon() {
            switch (kind) {
                case KIND_ACTION: return actionIcon(key);
                case KIND_SETTING: return settingIcon(key);
                case KIND_TAB: return tabActionIcon(key);
                case KIND_BOT: return R.drawable.msg_bot;
                default: return R.drawable.msg_link;
            }
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Entry && ((Entry) o).id().equals(id());
        }

        @Override
        public int hashCode() {
            return id().hashCode();
        }
    }

    public static String actionTitle(String key) {
        switch (key) {
            case A_FOLDER: return t("Добавить в папку", "Add to Folder");
            case A_READ: return t("Прочитано / Не прочитано", "Mark as Read / Unread");
            case A_PIN: return t("Закрепить / Открепить", "Pin / Unpin");
            case A_MUTE: return t("Звук вкл. / выкл.", "Mute / Unmute");
            case A_DELETE: return t("Удалить", "Delete");
            case A_ARCHIVE: return t("В архив / Из архива", "Archive / Unarchive");
            case A_CLEAR: return t("Очистить историю", "Clear History");
            case A_PROFILE: return t("Открыть профиль", "Open Profile");
            case A_STATS: return t("Статистика диалога", "Chat Statistics");
            case A_EXPORT: return t("Экспорт чата", "Export Chat");
            case A_COPY_LINK: return t("Скопировать ссылку", "Copy Link");
        }
        return key;
    }

    public static int actionIcon(String key) {
        switch (key) {
            case A_FOLDER: return R.drawable.msg_addfolder;
            case A_READ: return R.drawable.msg_markread;
            case A_PIN: return R.drawable.msg_pin;
            case A_MUTE: return R.drawable.msg_mute;
            case A_DELETE: return R.drawable.msg_delete;
            case A_ARCHIVE: return R.drawable.msg_archive;
            case A_CLEAR: return R.drawable.msg_clear;
            case A_PROFILE: return R.drawable.msg_openprofile;
            case A_STATS: return R.drawable.msg_stats;
            case A_EXPORT: return R.drawable.iosgram_menu_export;
            case A_COPY_LINK: return R.drawable.msg_link;
        }
        return R.drawable.msg_customize;
    }

    public static String settingTitle(String key) {
        switch (key) {
            case S_NOTIFICATIONS: return t("Уведомления и звуки", "Notifications and Sounds");
            case S_PRIVACY: return t("Конфиденциальность", "Privacy and Security");
            case S_DATA: return t("Данные и память", "Data and Storage");
            case S_APPEARANCE: return t("Оформление", "Appearance");
            case S_FOLDERS: return t("Папки с чатами", "Chat Folders");
            case S_DEVICES: return t("Устройства", "Devices");
            case S_LANGUAGE: return t("Язык", "Language");
            case S_POWER: return t("Энергосбережение", "Power Saving");
            case S_STICKERS: return t("Стикеры и эмодзи", "Stickers and Emoji");
            case S_SAVED: return t("Избранное", "Saved Messages");
            case S_MY_MUSIC: return t("Моя музыка", "My Music");
            case S_ASSISTANT: return t("iOSgram (ассистент)", "iOSgram Assistant");
            case S_IOSGRAM: return IosgramFeaturesActivity.title().toString();
        }
        return key;
    }

    public static int settingIcon(String key) {
        switch (key) {
            case S_NOTIFICATIONS: return R.drawable.msg_notifications;
            case S_PRIVACY: return R.drawable.msg_secret;
            case S_DATA: return R.drawable.ios_item_list_icons_data;
            case S_APPEARANCE: return R.drawable.msg_theme;
            case S_FOLDERS: return R.drawable.msg_folders;
            case S_DEVICES: return R.drawable.ios_item_list_icons_devices;
            case S_LANGUAGE: return R.drawable.msg_language;
            case S_POWER: return R.drawable.ios_item_list_icons_powersaving;
            case S_STICKERS: return R.drawable.msg_sticker;
            case S_SAVED: return R.drawable.msg_saved;
            case S_MY_MUSIC: return R.drawable.ios_item_list_icons_play;
            case S_ASSISTANT: return R.drawable.iosgram_settings_features;
            case S_IOSGRAM: return R.drawable.msg_settings;
        }
        return R.drawable.msg_settings;
    }

    /** #73 N1: {glyph res, colour, glyph size dp} — the coloured settings square of an entry (rows of the edit screens). */
    public static int[] colored(Entry e) {
        final int red = 0xFFFF453A, green = 0xFF34C759, blue = 0xFF0A84FF, lightBlue = 0xFF32ADE6, teal = 0xFF00C7BE,
            orange = 0xFFFF9F0A, purple = 0xFFAF52DE, gray = 0xFF8E8E93, violet = 0xFF5E5CE6;
        switch (e.kind) {
            case KIND_ACTION:
                switch (e.key) {
                    case A_FOLDER: return new int[]{R.drawable.ios_item_list_icons_folder, lightBlue, 30};
                    case A_READ: return new int[]{R.drawable.ios_item_list_icons_messages, blue, 30};
                    case A_PIN: return new int[]{R.drawable.ios_chat_context_menu_pin, orange, 22};
                    case A_MUTE: return new int[]{R.drawable.ios_item_list_icons_notifications, red, 30};
                    case A_DELETE: return new int[]{R.drawable.ios_chat_context_menu_delete, red, 22};
                    case A_ARCHIVE: return new int[]{R.drawable.ios_chat_context_menu_archive, gray, 22};
                    case A_CLEAR: return new int[]{R.drawable.ios_chat_context_menu_clear, teal, 22};
                    case A_PROFILE: return new int[]{R.drawable.ios_item_list_icons_profile, blue, 30};
                    case A_STATS: return new int[]{R.drawable.ios_item_list_icons_stats, violet, 30};
                    case A_EXPORT: return new int[]{R.drawable.ios_item_list_icons_download, green, 30};
                    case A_COPY_LINK: return new int[]{R.drawable.ios_item_list_icons_link, orange, 30};
                }
                break;
            case KIND_SETTING:
                switch (e.key) {
                    case S_NOTIFICATIONS: return new int[]{R.drawable.settings_sounds, 0xFFF45255, 26};
                    case S_PRIVACY: return new int[]{R.drawable.settings_privacy, 0xFF55CA47, 26};
                    case S_DATA: return new int[]{R.drawable.settings_data, 0xFF4F85F6, 26};
                    case S_APPEARANCE: return new int[]{R.drawable.settings_chat, 0xFFF09F1B, 26};
                    case S_FOLDERS: return new int[]{R.drawable.settings_folders, 0xFF1CA5ED, 26};
                    case S_DEVICES: return new int[]{R.drawable.settings_devices, 0xFF32C0CE, 26};
                    case S_LANGUAGE: return new int[]{R.drawable.settings_language, 0xFFC46EF4, 26};
                    case S_POWER: return new int[]{R.drawable.settings_power, 0xFFF28B31, 26};
                    case S_STICKERS: return new int[]{R.drawable.ios_item_list_icons_sticker, orange, 30};
                    case S_SAVED: return new int[]{R.drawable.ios_item_list_icons_savedmessages, blue, 30};
                    case S_MY_MUSIC: return new int[]{R.drawable.iosgram_settings_music, 0xFFFA233B, 26};
                    case S_ASSISTANT: return new int[]{R.drawable.iosgram_settings_features, org.telegram.ui.ios.IosColors.accent(), 28};
                    case S_IOSGRAM: return new int[]{R.drawable.iosgram_settings_features, 0xFFC46EF4, 26};
                }
                break;
            case KIND_BOT: return new int[]{R.drawable.ios_item_list_icons_bot, blue, 30};
            case KIND_LINK: return new int[]{R.drawable.ios_item_list_icons_link, orange, 30};
            case KIND_TAB:
                switch (e.key) {
                    case T_CONTACT_NEW: return new int[]{R.drawable.ios_item_list_icons_add, blue, 30};
                    case T_CONTACT_INVITE: return new int[]{R.drawable.ios_item_list_icons_share, green, 30};
                    case T_CONTACT_CALLS: return new int[]{R.drawable.ios_item_list_icons_phone, green, 30};
                    case T_CONTACT_SAVED:
                    case T_PROFILE_SAVED: return new int[]{R.drawable.ios_item_list_icons_savedmessages, blue, 30};
                    case T_CALL_NEW: return new int[]{R.drawable.ios_item_list_icons_phone, green, 30};
                    case T_CALL_CONTACTS: return new int[]{R.drawable.ios_item_list_icons_profile, orange, 30};
                    case T_PROFILE_EDIT: return new int[]{R.drawable.ios_item_list_icons_profile, blue, 30};
                    case T_PROFILE_STATUS: return new int[]{R.drawable.ios_item_list_icons_status, violet, 30};
                    case T_PROFILE_QR: return new int[]{R.drawable.ios_item_list_icons_icons, gray, 30};
                    case T_PROFILE_LINK: return new int[]{R.drawable.ios_item_list_icons_link, orange, 30};
                    case T_MUSIC_SHUFFLE: return new int[]{R.drawable.ios_item_list_icons_shuffle, 0xFFFA233B, 30};
                    case T_MUSIC_SONGS: return new int[]{R.drawable.iosgram_settings_music, 0xFFFA233B, 26};
                    case T_MUSIC_PLAYLISTS: return new int[]{R.drawable.ios_item_list_icons_messages, orange, 30};
                    case T_MUSIC_ALBUMS: return new int[]{R.drawable.ios_item_list_icons_photo, violet, 30};
                    case T_MUSIC_ARTISTS: return new int[]{R.drawable.ios_item_list_icons_member, 0xFFFF2D55, 30};
                    case T_MUSIC_FAVORITES: return new int[]{R.drawable.ios_item_list_icons_stars, red, 30};
                    case T_MUSIC_DOWNLOADED: return new int[]{R.drawable.ios_item_list_icons_download, green, 30};
                    case T_FEED_REFRESH: return new int[]{R.drawable.ios_item_list_icons_data, blue, 30};
                    case T_FEED_MARK_READ: return new int[]{R.drawable.ios_item_list_icons_chat, green, 30};
                    case T_FEED_CHANNELS: return new int[]{R.drawable.ios_item_list_icons_settings, orange, 30};
                    case T_SAVED_OPEN: return new int[]{R.drawable.ios_item_list_icons_savedmessages, blue, 30};
                    case T_SAVED_VIEW_CHATS: return new int[]{R.drawable.ios_item_list_icons_folder, violet, 30};
                    case T_SAVED_SEARCH: return new int[]{R.drawable.ios_peer_info_buttonsearch, gray, 30};
                    case T_MINIAPP_OPEN: return new int[]{R.drawable.ios_item_list_icons_play, blue, 30};
                    case T_MINIAPP_EDIT_TABS: return new int[]{R.drawable.ios_item_list_icons_settings, gray, 30};
                }
                break;
        }
        return new int[]{R.drawable.ios_item_list_icons_settings, gray, 30};
    }

    // ---- #73 N1: the «Чаты» tab-button menu --------------------------------------------------------------------

    private static final String TAB_KEY = "tab_menu";
    public static final int TAB_MAX_ENTRIES = 12;
    private static List<Entry> tabCached;
    private static boolean tabLoaded;

    // ---- #75 P1: one menu per tab ---------------------------------------------------------------------------------

    private static final java.util.HashMap<String, List<Entry>> otherTabs = new java.util.HashMap<>();

    private static String tabKey(String tab) {
        return "tab_menu_" + tab;
    }

    /** The user's items of a tab-button menu; «Чаты» = bots and links, the others = their own actions. */
    public static synchronized List<Entry> tabEntries(String tab) {
        if (tab == null || IosgramTabs.CHATS.equals(tab)) return tabEntries();
        tabEntries(); // runs the move of settings sections out of «Чаты» first
        List<Entry> list = otherTabs.get(tab);
        if (list == null) {
            list = new ArrayList<>();
            try {
                final String raw = IosgramConfig.prefs().getString(tabKey(tab), null);
                if (raw == null) {
                    // Provide sensible default context-menu entries for the new tabs (Saved, News/Feed, Mini App)
                    if (IosgramTabs.SAVED.equals(tab) || IosgramTabs.FEED.equals(tab) || IosgramTabs.MINIAPP.equals(tab)) {
                        list.addAll(tabPalette(tab));
                    }
                } else if (!TextUtils.isEmpty(raw)) {
                    final List<Entry> clean = sanitizeFor(tab, parse(raw));
                    if (clean != null) list = clean;
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            otherTabs.put(tab, list);
        }
        return new ArrayList<>(list);
    }

    public static synchronized void saveTab(String tab, List<Entry> list) {
        if (tab == null || IosgramTabs.CHATS.equals(tab)) {
            saveTab(list);
            return;
        }
        final List<Entry> clean = sanitizeFor(tab, list);
        final List<Entry> value = clean == null ? new ArrayList<>() : clean;
        otherTabs.put(tab, value);
        try {
            if (value.isEmpty()) IosgramConfig.prefs().edit().remove(tabKey(tab)).apply();
            else IosgramConfig.prefs().edit().putString(tabKey(tab), toJson(value)).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** Keeps only what the tab's palette allows (null when nothing is left). */
    public static List<Entry> sanitizeFor(String tab, List<Entry> in) {
        if (in == null) return null;
        if (IosgramTabs.CHATS.equals(tab)) return sanitizeTab(in);
        final List<Entry> palette = tabPalette(tab);
        final ArrayList<Entry> out = new ArrayList<>();
        for (Entry e : in) {
            if (e == null) continue;
            for (Entry p : palette) {
                if (p.equals(e) && !out.contains(p)) {
                    out.add(p);
                    break;
                }
            }
            if (out.size() >= TAB_MAX_ENTRIES) break;
        }
        return out.isEmpty() ? null : out;
    }

    /** Extra items of the «Чаты» tab-button menu (bots, links); empty = none. */
    public static synchronized List<Entry> tabEntries() {
        custom(); // runs the split of an old mixed save first
        if (!tabLoaded) {
            tabLoaded = true;
            tabCached = new ArrayList<>();
            try {
                final String raw = IosgramConfig.prefs().getString(TAB_KEY, null);
                if (!TextUtils.isEmpty(raw)) {
                    final List<Entry> parsed = parse(raw);
                    // #75 P1: settings sections belong to the «Настройки» tab menu now — moved there once
                    final ArrayList<Entry> sections = new ArrayList<>();
                    for (Entry e : parsed) if (e != null && KIND_SETTING.equals(e.kind)) sections.add(e);
                    final List<Entry> list = sanitizeTab(parsed);
                    if (list != null) tabCached = list;
                    if (!sections.isEmpty()) {
                        if (IosgramConfig.prefs().getString(tabKey(IosgramTabs.SETTINGS), null) == null) {
                            final List<Entry> moved = sanitizeFor(IosgramTabs.SETTINGS, sections);
                            if (moved != null) IosgramConfig.prefs().edit().putString(tabKey(IosgramTabs.SETTINGS), toJson(moved)).apply();
                        }
                        if (tabCached.isEmpty()) IosgramConfig.prefs().edit().remove(TAB_KEY).apply();
                        else IosgramConfig.prefs().edit().putString(TAB_KEY, toJson(tabCached)).apply();
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return new ArrayList<>(tabCached);
    }

    public static synchronized void saveTab(List<Entry> list) {
        final List<Entry> clean = sanitizeTab(list);
        tabLoaded = true;
        tabCached = clean == null ? new ArrayList<>() : clean;
        try {
            if (tabCached.isEmpty()) IosgramConfig.prefs().edit().remove(TAB_KEY).apply();
            else IosgramConfig.prefs().edit().putString(TAB_KEY, toJson(tabCached)).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static List<Entry> sanitizeTab(List<Entry> in) {
        if (in == null) return null;
        // #75 P1: «Чаты» keeps the items not tied to a screen — bots and links
        final ArrayList<Entry> shortcuts = new ArrayList<>();
        for (Entry e : in) if (e != null && (KIND_BOT.equals(e.kind) || KIND_LINK.equals(e.kind))) shortcuts.add(e);
        final List<Entry> clean = sanitizeAny(shortcuts, TAB_MAX_ENTRIES);
        return clean;
    }

    private static List<Entry> parse(String raw) throws Exception {
        final JSONArray arr = new JSONArray(raw);
        final ArrayList<Entry> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            final JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            list.add(new Entry(o.optString("k"), o.optString("v"), o.optString("t", null)));
        }
        return list;
    }

    private static String toJson(List<Entry> list) throws Exception {
        final JSONArray arr = new JSONArray();
        for (Entry e : list) {
            final JSONObject o = new JSONObject();
            o.put("k", e.kind);
            o.put("v", e.key);
            if (e.title != null) o.put("t", e.title);
            arr.put(o);
        }
        return arr.toString();
    }

    public static List<Entry> stock() {
        final ArrayList<Entry> r = new ArrayList<>();
        for (String k : STOCK) r.add(Entry.action(k));
        return r;
    }

    private static List<Entry> cached;
    private static boolean loaded;

    /** Validated custom menu, or null for the stock one. */
    public static synchronized List<Entry> custom() {
        if (!loaded) {
            loaded = true;
            cached = null;
            try {
                final String raw = IosgramConfig.prefs().getString(KEY, null);
                if (!TextUtils.isEmpty(raw)) {
                    final List<Entry> list = parse(raw);
                    // #73 N1: an old save mixed shortcuts into the chat menu — they move to the «Чаты» tab menu once
                    final ArrayList<Entry> shortcuts = new ArrayList<>();
                    for (Entry e : list) if (e != null && !KIND_ACTION.equals(e.kind)) shortcuts.add(e);
                    if (!shortcuts.isEmpty()) {
                        if (IosgramConfig.prefs().getString(TAB_KEY, null) == null) {
                            final List<Entry> tab = sanitizeTab(shortcuts);
                            if (tab != null) IosgramConfig.prefs().edit().putString(TAB_KEY, toJson(tab)).apply();
                        }
                        cached = sanitize(list);
                        if (cached == null) IosgramConfig.prefs().edit().remove(KEY).apply();
                        else IosgramConfig.prefs().edit().putString(KEY, toJson(cached)).apply();
                    } else {
                        cached = sanitize(list);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
                try {
                    IosgramConfig.prefs().edit().remove(KEY).apply();
                } catch (Throwable ignore) {
                }
                cached = null;
            }
        }
        return cached == null ? null : new ArrayList<>(cached);
    }

    public static List<Entry> current() {
        final List<Entry> c = custom();
        return c != null ? c : stock();
    }

    public static boolean isCustom() {
        return custom() != null;
    }

    public static synchronized void save(List<Entry> list) {
        final List<Entry> clean = sanitize(list);
        loaded = true;
        if (clean == null || clean.equals(stock())) {
            cached = null;
            try {
                IosgramConfig.prefs().edit().remove(KEY).apply();
            } catch (Throwable e) {
                FileLog.e(e);
            }
            return;
        }
        cached = clean;
        try {
            IosgramConfig.prefs().edit().putString(KEY, toJson(clean)).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static synchronized void reset() {
        save(null);
    }

    /** The chat menu: chat actions only (#73 N1); null when nothing usable is left. */
    public static List<Entry> sanitize(List<Entry> in) {
        if (in == null) return null;
        final ArrayList<Entry> actions = new ArrayList<>();
        for (Entry e : in) if (e != null && KIND_ACTION.equals(e.kind)) actions.add(e);
        return sanitizeAny(actions, MAX_ENTRIES);
    }

    /** Drops unknown kinds and keys, duplicates, bad bot ids and links; null when nothing usable is left. */
    private static List<Entry> sanitizeAny(List<Entry> in, int max) {
        if (in == null) return null;
        final ArrayList<Entry> out = new ArrayList<>();
        for (Entry e : in) {
            if (e == null || e.kind == null || e.key == null) continue;
            Entry clean = null;
            switch (e.kind) {
                case KIND_ACTION:
                    if (ACTIONS.contains(e.key)) clean = Entry.action(e.key);
                    break;
                case KIND_SETTING:
                    if (SETTINGS.contains(e.key)) clean = new Entry(KIND_SETTING, e.key, null);
                    break;
                case KIND_BOT:
                    try {
                        if (Long.parseLong(e.key) > 0) clean = new Entry(KIND_BOT, e.key, limit(e.title, 40));
                    } catch (NumberFormatException ignore) {
                    }
                    break;
                case KIND_LINK: {
                    final String url = normalizeLink(e.key);
                    if (url != null) clean = new Entry(KIND_LINK, url, limit(TextUtils.isEmpty(e.title) ? url : e.title, 40));
                    break;
                }
            }
            if (clean != null && !out.contains(clean)) out.add(clean);
            if (out.size() >= max) break;
        }
        return out.isEmpty() ? null : out;
    }

    private static String limit(String s, int max) {
        if (s == null) return null;
        s = s.trim().replace('\n', ' ');
        return s.length() > max ? s.substring(0, max) : s;
    }

    /** http(s) / tg links, «t.me/…» and «@name» become full links; anything else is rejected. */
    public static String normalizeLink(String in) {
        if (in == null) return null;
        String s = in.trim();
        if (s.isEmpty() || s.length() > 1000 || s.contains(" ")) return null;
        if (s.startsWith("@") && s.length() > 1) s = "https://t.me/" + s.substring(1);
        final String lower = s.toLowerCase(Locale.ROOT);
        if (lower.startsWith("t.me/") || lower.startsWith("telegram.me/")) s = "https://" + s;
        else if (!lower.matches("^[a-z][a-z0-9+.-]*:.*") && lower.matches("^[a-z0-9.-]+\\.[a-z]{2,}(/.*)?$")) s = "https://" + s;
        try {
            final Uri u = Uri.parse(s.replace("{id}", "0").replace("{username}", "x"));
            final String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
            if (!(scheme.equals("http") || scheme.equals("https") || scheme.equals("tg"))) return null;
            if (!scheme.equals("tg") && TextUtils.isEmpty(u.getHost())) return null;
        } catch (Throwable e) {
            return null;
        }
        return s;
    }

    /** {id} and {username} in a link become the long-pressed chat's id / username. */
    public static String fillLink(String url, long dialogId, String username) {
        return url.replace("{id}", String.valueOf(dialogId)).replace("{username}", username == null ? "" : Uri.encode(username));
    }
}
