package org.telegram.ui.iosgram;

import android.net.Uri;
import android.text.TextUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R$drawable;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramChatMenu {
    public static final List<String> ACTIONS = null;
    public static final String A_ARCHIVE = "archive";
    public static final String A_CLEAR = "clear";
    public static final String A_COPY_LINK = "copylink";
    public static final String A_DELETE = "delete";
    public static final String A_EXPORT = "export";
    public static final String A_FOLDER = "folder";
    public static final String A_MUTE = "mute";
    public static final String A_OPEN_SAVED = "saved";
    public static final String A_PIN = "pin";
    public static final String A_PROFILE = "profile";
    public static final String A_READ = "read";
    public static final String A_STATS = "stats";
    private static final String KEY = "chat_menu";
    public static final String KIND_ACTION = "a";
    public static final String KIND_BOT = "b";
    public static final String KIND_LINK = "l";
    public static final String KIND_SETTING = "s";
    public static final String KIND_TAB = "t";
    public static final int MAX_ENTRIES = 16;
    public static final List<String> MENU_TABS = null;
    public static final List<String> SETTINGS = null;
    public static final List<String> STOCK = null;
    public static final String S_APPEARANCE = "appearance";
    public static final String S_DATA = "data";
    public static final String S_DEVICES = "devices";
    public static final String S_FOLDERS = "folders";
    public static final String S_IOSGRAM = "iosgram";
    public static final String S_LANGUAGE = "language";
    public static final String S_MY_MUSIC = "mymusic";
    public static final String S_NOTIFICATIONS = "notifications";
    public static final String S_POWER = "power";
    public static final String S_PRIVACY = "privacy";
    public static final String S_SAVED = "savedmsgs";
    public static final String S_STICKERS = "stickers";
    private static final String TAB_KEY = "tab_menu";
    public static final int TAB_MAX_ENTRIES = 12;
    public static final String T_CALL_CONTACTS = "k_contacts";
    public static final String T_CALL_NEW = "k_new";
    public static final String T_CONTACT_CALLS = "c_calls";
    public static final String T_CONTACT_INVITE = "c_invite";
    public static final String T_CONTACT_NEW = "c_new";
    public static final String T_CONTACT_SAVED = "c_saved";
    public static final String T_MUSIC_ALBUMS = "m_albums";
    public static final String T_MUSIC_ARTISTS = "m_artists";
    public static final String T_MUSIC_DOWNLOADED = "m_downloaded";
    public static final String T_MUSIC_FAVORITES = "m_favorites";
    public static final String T_MUSIC_PLAYLISTS = "m_playlists";
    public static final String T_MUSIC_SHUFFLE = "m_shuffle";
    public static final String T_MUSIC_SONGS = "m_songs";
    public static final String T_PROFILE_EDIT = "p_edit";
    public static final String T_PROFILE_LINK = "p_link";
    public static final String T_PROFILE_QR = "p_qr";
    public static final String T_PROFILE_SAVED = "p_saved";
    public static final String T_PROFILE_STATUS = "p_status";
    private static List<Entry> cached;
    private static boolean loaded;
    private static final HashMap<String, List<Entry>> otherTabs = null;
    private static List<Entry> tabCached;
    private static boolean tabLoaded;

    public static final class Entry {
        public final String key;
        public final String kind;
        public final String title;

        public Entry(String r1, String r2, String r3) {
            this.kind = r1;
            this.key = r2;
            this.title = r3;
        }

        public static Entry action(String r3) {
            return new Entry("a", r3, null);
        }

        public String id() {
            return this.kind + ":" + this.key;
        }

        public String title() {
            String r0 = this.kind;
            r0.hashCode();
            byte r2 = -1;
            switch(r0.hashCode()) {
                case 97: goto L12;
                case 115: goto L9;
                case 116: goto L6;
                default: goto L14;
            };
        L14:
            switch(r2) {
                case 0: goto L26;
                case 1: goto L24;
                case 2: goto L22;
                default: goto L16;
            };
        L16:
            if (TextUtils.isEmpty(this.title) == false) goto L20;
            return this.key;
        L20:
            return this.title;
        L22:
            return IosgramChatMenu.tabActionTitle(this.key);
        L24:
            return IosgramChatMenu.settingTitle(this.key);
        L26:
            return IosgramChatMenu.actionTitle(this.key);
        L6:
            if (r0.equals("t") == false) goto L14;
            r2 = 2;
            goto L14
        L9:
            if (r0.equals("s") == false) goto L14;
            r2 = 1;
            goto L14
        L12:
            if (r0.equals("a") == false) goto L14;
            r2 = 0;
            goto L14
        }

        public int icon() {
            String r0 = this.kind;
            r0.hashCode();
            byte r2 = -1;
            switch(r0.hashCode()) {
                case 97: goto L15;
                case 98: goto L12;
                case 115: goto L9;
                case 116: goto L6;
                default: goto L17;
            };
        L17:
            switch(r2) {
                case 0: goto L27;
                case 1: goto L25;
                case 2: goto L23;
                case 3: goto L21;
                default: goto L19;
            };
        L19:
            return R$drawable.msg_link;
        L21:
            return IosgramChatMenu.tabActionIcon(this.key);
        L23:
            return IosgramChatMenu.settingIcon(this.key);
        L25:
            return R$drawable.msg_bot;
        L27:
            return IosgramChatMenu.actionIcon(this.key);
        L6:
            if (r0.equals("t") == false) goto L17;
            r2 = 3;
            goto L17
        L9:
            if (r0.equals("s") == false) goto L17;
            r2 = 2;
            goto L17
        L12:
            if (r0.equals("b") == false) goto L17;
            r2 = 1;
            goto L17
        L15:
            if (r0.equals("a") == false) goto L17;
            r2 = 0;
            goto L17
        }

        public boolean equals(Object r2) {
            if ((r2 instanceof Entry) == true) goto L5;
            return false;
        L5:
            if (((Entry) r2).id().equals(id()) == false) goto L10;
            return true;
        L10:
            return false;
        }

        public int hashCode() {
            return id().hashCode();
        }
    }

    private IosgramChatMenu() {
    }

    public static List<Entry> tabPalette(String r12) {
        ArrayList r0 = new ArrayList();
        if (r12 != null) goto L5;
        r12 = "";
    L5:
        r12.hashCode();
        int r4 = 0;
        byte r5 = -1;
        switch(r12.hashCode()) {
            case -567451565: goto L21;
            case -309425751: goto L18;
            case 94425557: goto L15;
            case 104263205: goto L12;
            case 1434631203: goto L9;
            default: goto L24;
        };
    L9:
        if (r12.equals("settings") == false) goto L24;
        r5 = 4;
        goto L24
    L12:
        if (r12.equals("music") == false) goto L24;
        r5 = 3;
        goto L24
    L15:
        if (r12.equals("calls") == false) goto L24;
        r5 = 2;
        goto L24
    L18:
        if (r12.equals("profile") == false) goto L24;
        r5 = 1;
        goto L24
    L21:
        if (r12.equals("contacts") == false) goto L24;
        r5 = 0;
    L24:
        switch(r5) {
            case 0: goto L41;
            case 1: goto L37;
            case 2: goto L34;
            case 3: goto L30;
            case 4: goto L26;
            default: goto L44;
        };
    L26:
        Iterator<String> r13 = SETTINGS.iterator();
    L28:
        if (r13.hasNext() == false) goto L44;
        r0.add(new Entry("s", r13.next(), null));
        goto L28
    L30:
        String[] r2 = {"m_shuffle", "m_songs", "m_playlists", "m_albums", "m_artists", "m_favorites", "m_downloaded"};
    L32:
        if (r4 >= 7) goto L44;
        r0.add(new Entry("t", r2[r4], null));
        r4 = r4 + 1;
        goto L32
    L34:
        String[] r3 = {"k_new", "k_contacts"};
    L35:
        if (r4 >= 2) goto L44;
        r0.add(new Entry("t", r3[r4], null));
        r4 = r4 + 1;
        goto L35
    L37:
        String[] r6 = {"p_edit", "p_status", "p_qr", "p_link", "p_saved"};
    L39:
        if (r4 >= 5) goto L44;
        r0.add(new Entry("t", r6[r4], null));
        r4 = r4 + 1;
        goto L39
    L41:
        String[] r7 = {"c_new", "c_invite", "c_calls", "c_saved"};
    L42:
        if (r4 >= 4) goto L44;
        r0.add(new Entry("t", r7[r4], null));
        r4 = r4 + 1;
    L44:
        return r0;
    }

    static {
        MENU_TABS = Arrays.asList(new String[]{"chats", "calls", "contacts", "settings", "profile", "music"});
        ACTIONS = Arrays.asList(new String[]{"folder", "read", "pin", "mute", "archive", "clear", "profile", "stats", "export", "copylink", "delete"});
        STOCK = Arrays.asList(new String[]{"folder", "read", "pin", "mute", "delete"});
        SETTINGS = Arrays.asList(new String[]{"notifications", "privacy", "data", "appearance", "folders", "devices", "language", "power", "stickers", "savedmsgs", "mymusic", "iosgram"});
        otherTabs = new HashMap();
    }

    public static String tabActionTitle(String r3) {
        r3.hashCode();
        byte r1 = -1;
        switch(r3.hashCode()) {
            case -2113145798: goto L57;
            case -2030664091: goto L54;
            case -2013894666: goto L51;
            case -1653944433: goto L48;
            case -1573355259: goto L45;
            case -997659527: goto L42;
            case -997446039: goto L39;
            case -849822216: goto L36;
            case -557748575: goto L33;
            case -29042265: goto L30;
            case 3431504: goto L27;
            case 17601081: goto L24;
            case 94367684: goto L21;
            case 101755852: goto L18;
            case 482746105: goto L15;
            case 497531819: goto L12;
            case 691548455: goto L9;
            case 783043500: goto L6;
            default: goto L60;
        };
    L6:
        if (r3.equals("m_songs") == false) goto L60;
        r1 = 17;
        goto L60
    L9:
        if (r3.equals("m_shuffle") == false) goto L60;
        r1 = 16;
        goto L60
    L12:
        if (r3.equals("c_saved") == false) goto L60;
        r1 = 15;
        goto L60
    L15:
        if (r3.equals("c_calls") == false) goto L60;
        r1 = 14;
        goto L60
    L18:
        if (r3.equals("k_new") == false) goto L60;
        r1 = 13;
        goto L60
    L21:
        if (r3.equals("c_new") == false) goto L60;
        r1 = 12;
        goto L60
    L24:
        if (r3.equals("m_downloaded") == false) goto L60;
        r1 = 11;
        goto L60
    L27:
        if (r3.equals("p_qr") == false) goto L60;
        r1 = 10;
        goto L60
    L30:
        if (r3.equals("k_contacts") == false) goto L60;
        r1 = 9;
        goto L60
    L33:
        if (r3.equals("p_status") == false) goto L60;
        r1 = 8;
        goto L60
    L36:
        if (r3.equals("p_saved") == false) goto L60;
        r1 = 7;
        goto L60
    L39:
        if (r3.equals("p_link") == false) goto L60;
        r1 = 6;
        goto L60
    L42:
        if (r3.equals("p_edit") == false) goto L60;
        r1 = 5;
        goto L60
    L45:
        if (r3.equals("m_favorites") == false) goto L60;
        r1 = 4;
        goto L60
    L48:
        if (r3.equals("m_playlists") == false) goto L60;
        r1 = 3;
        goto L60
    L51:
        if (r3.equals("m_albums") == false) goto L60;
        r1 = 2;
        goto L60
    L54:
        if (r3.equals("c_invite") == false) goto L60;
        r1 = 1;
        goto L60
    L57:
        if (r3.equals("m_artists") == false) goto L60;
        r1 = 0;
    L60:
        switch(r1) {
            case 0: goto L97;
            case 1: goto L95;
            case 2: goto L93;
            case 3: goto L91;
            case 4: goto L89;
            case 5: goto L87;
            case 6: goto L85;
            case 7: goto L83;
            case 8: goto L81;
            case 9: goto L79;
            case 10: goto L77;
            case 11: goto L75;
            case 12: goto L73;
            case 13: goto L71;
            case 14: goto L69;
            case 15: goto L67;
            case 16: goto L65;
            case 17: goto L63;
            default: goto L61;
        };
    L61:
        return r3;
    L63:
        return IosgramConfig.t("Песни", "Songs");
    L65:
        return IosgramConfig.t("Перемешать всё", "Shuffle All");
    L67:
        return IosgramConfig.t("Избранное", "Saved Messages");
    L69:
        return IosgramConfig.t("Недавние звонки", "Recent Calls");
    L71:
        return IosgramConfig.t("Новый звонок", "New Call");
    L73:
        return IosgramConfig.t("Новый контакт", "New Contact");
    L75:
        return IosgramConfig.t("Загружено", "Downloaded");
    L77:
        return IosgramConfig.t("QR-код", "QR Code");
    L79:
        return IosgramConfig.t("Контакты", "Contacts");
    L81:
        return IosgramConfig.t("Сменить эмодзи-статус", "Change Emoji Status");
    L83:
        return IosgramConfig.t("Избранное", "Saved Messages");
    L85:
        return IosgramConfig.t("Скопировать ссылку", "Copy Link");
    L87:
        return IosgramConfig.t("Изменить профиль", "Edit Profile");
    L89:
        return IosgramConfig.t("Любимые песни", "Favourite Songs");
    L91:
        return IosgramConfig.t("Плейлисты", "Playlists");
    L93:
        return IosgramConfig.t("Альбомы", "Albums");
    L95:
        return IosgramConfig.t("Пригласить друзей", "Invite Friends");
    L97:
        return IosgramConfig.t("Артисты", "Artists");
    }

    public static int tabActionIcon(String r2) {
        r2.hashCode();
        byte r1 = -1;
        switch(r2.hashCode()) {
            case -2113145798: goto L57;
            case -2030664091: goto L54;
            case -2013894666: goto L51;
            case -1653944433: goto L48;
            case -1573355259: goto L45;
            case -997659527: goto L42;
            case -997446039: goto L39;
            case -849822216: goto L36;
            case -557748575: goto L33;
            case -29042265: goto L30;
            case 3431504: goto L27;
            case 17601081: goto L24;
            case 94367684: goto L21;
            case 101755852: goto L18;
            case 482746105: goto L15;
            case 497531819: goto L12;
            case 691548455: goto L9;
            case 783043500: goto L6;
            default: goto L59;
        };
    L59:
        switch(r1) {
            case 0: goto L95;
            case 1: goto L93;
            case 2: goto L91;
            case 3: goto L89;
            case 4: goto L87;
            case 5: goto L85;
            case 6: goto L83;
            case 7: goto L81;
            case 8: goto L79;
            case 9: goto L77;
            case 10: goto L75;
            case 11: goto L73;
            case 12: goto L71;
            case 13: goto L69;
            case 14: goto L67;
            case 15: goto L81;
            case 16: goto L65;
            case 17: goto L63;
            default: goto L61;
        };
    L61:
        return R$drawable.msg_customize;
    L63:
        return R$drawable.ios_item_list_icons_play;
    L65:
        return R$drawable.ios_item_list_icons_shuffle;
    L67:
        return R$drawable.msg_calls;
    L69:
        return R$drawable.menu_call_create;
    L71:
        return R$drawable.msg_contact_add;
    L73:
        return R$drawable.msg_download;
    L75:
        return R$drawable.msg_qrcode;
    L77:
        return R$drawable.msg_contacts;
    L79:
        return R$drawable.msg2_smile_status;
    L81:
        return R$drawable.msg_saved;
    L83:
        return R$drawable.msg_link;
    L85:
        return R$drawable.msg_edit;
    L87:
        return R$drawable.msg_fave;
    L89:
        return R$drawable.msg_list;
    L91:
        return R$drawable.msg_photos;
    L93:
        return R$drawable.msg_share;
    L95:
        return R$drawable.msg_openprofile;
    L6:
        if (r2.equals("m_songs") == false) goto L59;
        r1 = 17;
        goto L59
    L9:
        if (r2.equals("m_shuffle") == false) goto L59;
        r1 = 16;
        goto L59
    L12:
        if (r2.equals("c_saved") == false) goto L59;
        r1 = 15;
        goto L59
    L15:
        if (r2.equals("c_calls") == false) goto L59;
        r1 = 14;
        goto L59
    L18:
        if (r2.equals("k_new") == false) goto L59;
        r1 = 13;
        goto L59
    L21:
        if (r2.equals("c_new") == false) goto L59;
        r1 = 12;
        goto L59
    L24:
        if (r2.equals("m_downloaded") == false) goto L59;
        r1 = 11;
        goto L59
    L27:
        if (r2.equals("p_qr") == false) goto L59;
        r1 = 10;
        goto L59
    L30:
        if (r2.equals("k_contacts") == false) goto L59;
        r1 = 9;
        goto L59
    L33:
        if (r2.equals("p_status") == false) goto L59;
        r1 = 8;
        goto L59
    L36:
        if (r2.equals("p_saved") == false) goto L59;
        r1 = 7;
        goto L59
    L39:
        if (r2.equals("p_link") == false) goto L59;
        r1 = 6;
        goto L59
    L42:
        if (r2.equals("p_edit") == false) goto L59;
        r1 = 5;
        goto L59
    L45:
        if (r2.equals("m_favorites") == false) goto L59;
        r1 = 4;
        goto L59
    L48:
        if (r2.equals("m_playlists") == false) goto L59;
        r1 = 3;
        goto L59
    L51:
        if (r2.equals("m_albums") == false) goto L59;
        r1 = 2;
        goto L59
    L54:
        if (r2.equals("c_invite") == false) goto L59;
        r1 = 1;
        goto L59
    L57:
        if (r2.equals("m_artists") == false) goto L59;
        r1 = 0;
        goto L59
    }

    public static String actionTitle(String r2) {
        r2.hashCode();
        byte r1 = -1;
        switch(r2.hashCode()) {
            case -1335458389: goto L36;
            case -1289153612: goto L33;
            case -1268966290: goto L30;
            case -748101438: goto L27;
            case -505242385: goto L24;
            case -309425751: goto L21;
            case 110997: goto L18;
            case 3363353: goto L15;
            case 3496342: goto L12;
            case 94746189: goto L9;
            case 109757599: goto L6;
            default: goto L38;
        };
    L38:
        switch(r1) {
            case 0: goto L61;
            case 1: goto L59;
            case 2: goto L57;
            case 3: goto L55;
            case 4: goto L53;
            case 5: goto L51;
            case 6: goto L49;
            case 7: goto L47;
            case 8: goto L45;
            case 9: goto L43;
            case 10: goto L41;
            default: goto L39;
        };
    L39:
        return r2;
    L41:
        return IosgramConfig.t("Статистика диалога", "Chat Statistics");
    L43:
        return IosgramConfig.t("Очистить историю", "Clear History");
    L45:
        return IosgramConfig.t("Прочитано / Не прочитано", "Mark as Read / Unread");
    L47:
        return IosgramConfig.t("Звук вкл. / выкл.", "Mute / Unmute");
    L49:
        return IosgramConfig.t("Закрепить / Открепить", "Pin / Unpin");
    L51:
        return IosgramConfig.t("Открыть профиль", "Open Profile");
    L53:
        return IosgramConfig.t("Скопировать ссылку", "Copy Link");
    L55:
        return IosgramConfig.t("В архив / Из архива", "Archive / Unarchive");
    L57:
        return IosgramConfig.t("Добавить в папку", "Add to Folder");
    L59:
        return IosgramConfig.t("Экспорт чата", "Export Chat");
    L61:
        return IosgramConfig.t("Удалить", "Delete");
    L6:
        if (r2.equals("stats") == false) goto L38;
        r1 = 10;
        goto L38
    L9:
        if (r2.equals("clear") == false) goto L38;
        r1 = 9;
        goto L38
    L12:
        if (r2.equals("read") == false) goto L38;
        r1 = 8;
        goto L38
    L15:
        if (r2.equals("mute") == false) goto L38;
        r1 = 7;
        goto L38
    L18:
        if (r2.equals("pin") == false) goto L38;
        r1 = 6;
        goto L38
    L21:
        if (r2.equals("profile") == false) goto L38;
        r1 = 5;
        goto L38
    L24:
        if (r2.equals("copylink") == false) goto L38;
        r1 = 4;
        goto L38
    L27:
        if (r2.equals("archive") == false) goto L38;
        r1 = 3;
        goto L38
    L30:
        if (r2.equals("folder") == false) goto L38;
        r1 = 2;
        goto L38
    L33:
        if (r2.equals("export") == false) goto L38;
        r1 = 1;
        goto L38
    L36:
        if (r2.equals("delete") == false) goto L38;
        r1 = 0;
        goto L38
    }

    public static int actionIcon(String r2) {
        r2.hashCode();
        byte r1 = -1;
        switch(r2.hashCode()) {
            case -1335458389: goto L36;
            case -1289153612: goto L33;
            case -1268966290: goto L30;
            case -748101438: goto L27;
            case -505242385: goto L24;
            case -309425751: goto L21;
            case 110997: goto L18;
            case 3363353: goto L15;
            case 3496342: goto L12;
            case 94746189: goto L9;
            case 109757599: goto L6;
            default: goto L38;
        };
    L38:
        switch(r1) {
            case 0: goto L62;
            case 1: goto L60;
            case 2: goto L58;
            case 3: goto L56;
            case 4: goto L54;
            case 5: goto L52;
            case 6: goto L50;
            case 7: goto L48;
            case 8: goto L46;
            case 9: goto L44;
            case 10: goto L42;
            default: goto L40;
        };
    L40:
        return R$drawable.msg_customize;
    L42:
        return R$drawable.msg_stats;
    L44:
        return R$drawable.msg_clear;
    L46:
        return R$drawable.msg_markread;
    L48:
        return R$drawable.msg_mute;
    L50:
        return R$drawable.msg_pin;
    L52:
        return R$drawable.msg_openprofile;
    L54:
        return R$drawable.msg_link;
    L56:
        return R$drawable.msg_archive;
    L58:
        return R$drawable.msg_addfolder;
    L60:
        return R$drawable.iosgram_menu_export;
    L62:
        return R$drawable.msg_delete;
    L6:
        if (r2.equals("stats") == false) goto L38;
        r1 = 10;
        goto L38
    L9:
        if (r2.equals("clear") == false) goto L38;
        r1 = 9;
        goto L38
    L12:
        if (r2.equals("read") == false) goto L38;
        r1 = 8;
        goto L38
    L15:
        if (r2.equals("mute") == false) goto L38;
        r1 = 7;
        goto L38
    L18:
        if (r2.equals("pin") == false) goto L38;
        r1 = 6;
        goto L38
    L21:
        if (r2.equals("profile") == false) goto L38;
        r1 = 5;
        goto L38
    L24:
        if (r2.equals("copylink") == false) goto L38;
        r1 = 4;
        goto L38
    L27:
        if (r2.equals("archive") == false) goto L38;
        r1 = 3;
        goto L38
    L30:
        if (r2.equals("folder") == false) goto L38;
        r1 = 2;
        goto L38
    L33:
        if (r2.equals("export") == false) goto L38;
        r1 = 1;
        goto L38
    L36:
        if (r2.equals("delete") == false) goto L38;
        r1 = 0;
        goto L38
    }

    public static String settingTitle(String r2) {
        r2.hashCode();
        byte r1 = -1;
        switch(r2.hashCode()) {
            case -1613589672: goto L39;
            case -683249211: goto L36;
            case -314498168: goto L33;
            case 3076010: goto L30;
            case 106858757: goto L27;
            case 188554265: goto L24;
            case 1272354024: goto L21;
            case 1522043897: goto L18;
            case 1531715286: goto L15;
            case 1559801053: goto L12;
            case 1796717668: goto L9;
            case 1985827812: goto L6;
            default: goto L41;
        };
    L41:
        switch(r1) {
            case 0: goto L66;
            case 1: goto L64;
            case 2: goto L62;
            case 3: goto L60;
            case 4: goto L58;
            case 5: goto L56;
            case 6: goto L54;
            case 7: goto L52;
            case 8: goto L50;
            case 9: goto L48;
            case 10: goto L46;
            case 11: goto L44;
            default: goto L42;
        };
    L42:
        return r2;
    L44:
        return IosgramFeaturesActivity.title().toString();
    L46:
        return IosgramConfig.t("Оформление", "Appearance");
    L48:
        return IosgramConfig.t("Устройства", "Devices");
    L50:
        return IosgramConfig.t("Стикеры и эмодзи", "Stickers and Emoji");
    L52:
        return IosgramConfig.t("Моя музыка", "My Music");
    L54:
        return IosgramConfig.t("Уведомления и звуки", "Notifications and Sounds");
    L56:
        return IosgramConfig.t("Избранное", "Saved Messages");
    L58:
        return IosgramConfig.t("Энергосбережение", "Power Saving");
    L60:
        return IosgramConfig.t("Данные и память", "Data and Storage");
    L62:
        return IosgramConfig.t("Конфиденциальность", "Privacy and Security");
    L64:
        return IosgramConfig.t("Папки с чатами", "Chat Folders");
    L66:
        return IosgramConfig.t("Язык", "Language");
    L6:
        if (r2.equals("iosgram") == false) goto L41;
        r1 = 11;
        goto L41
    L9:
        if (r2.equals("appearance") == false) goto L41;
        r1 = 10;
        goto L41
    L12:
        if (r2.equals("devices") == false) goto L41;
        r1 = 9;
        goto L41
    L15:
        if (r2.equals("stickers") == false) goto L41;
        r1 = 8;
        goto L41
    L18:
        if (r2.equals("mymusic") == false) goto L41;
        r1 = 7;
        goto L41
    L21:
        if (r2.equals("notifications") == false) goto L41;
        r1 = 6;
        goto L41
    L24:
        if (r2.equals("savedmsgs") == false) goto L41;
        r1 = 5;
        goto L41
    L27:
        if (r2.equals("power") == false) goto L41;
        r1 = 4;
        goto L41
    L30:
        if (r2.equals("data") == false) goto L41;
        r1 = 3;
        goto L41
    L33:
        if (r2.equals("privacy") == false) goto L41;
        r1 = 2;
        goto L41
    L36:
        if (r2.equals("folders") == false) goto L41;
        r1 = 1;
        goto L41
    L39:
        if (r2.equals("language") == false) goto L41;
        r1 = 0;
        goto L41
    }

    public static int settingIcon(String r2) {
        r2.hashCode();
        byte r1 = -1;
        switch(r2.hashCode()) {
            case -1613589672: goto L39;
            case -683249211: goto L36;
            case -314498168: goto L33;
            case 3076010: goto L30;
            case 106858757: goto L27;
            case 188554265: goto L24;
            case 1272354024: goto L21;
            case 1522043897: goto L18;
            case 1531715286: goto L15;
            case 1559801053: goto L12;
            case 1796717668: goto L9;
            case 1985827812: goto L6;
            default: goto L41;
        };
    L41:
        switch(r1) {
            case 0: goto L67;
            case 1: goto L65;
            case 2: goto L63;
            case 3: goto L61;
            case 4: goto L59;
            case 5: goto L57;
            case 6: goto L55;
            case 7: goto L53;
            case 8: goto L51;
            case 9: goto L49;
            case 10: goto L47;
            case 11: goto L45;
            default: goto L43;
        };
    L43:
        return R$drawable.msg_settings;
    L45:
        return R$drawable.msg_settings;
    L47:
        return R$drawable.msg_theme;
    L49:
        return R$drawable.ios_item_list_icons_devices;
    L51:
        return R$drawable.msg_sticker;
    L53:
        return R$drawable.ios_item_list_icons_play;
    L55:
        return R$drawable.msg_notifications;
    L57:
        return R$drawable.msg_saved;
    L59:
        return R$drawable.ios_item_list_icons_powersaving;
    L61:
        return R$drawable.ios_item_list_icons_data;
    L63:
        return R$drawable.msg_secret;
    L65:
        return R$drawable.msg_folders;
    L67:
        return R$drawable.msg_language;
    L6:
        if (r2.equals("iosgram") == false) goto L41;
        r1 = 11;
        goto L41
    L9:
        if (r2.equals("appearance") == false) goto L41;
        r1 = 10;
        goto L41
    L12:
        if (r2.equals("devices") == false) goto L41;
        r1 = 9;
        goto L41
    L15:
        if (r2.equals("stickers") == false) goto L41;
        r1 = 8;
        goto L41
    L18:
        if (r2.equals("mymusic") == false) goto L41;
        r1 = 7;
        goto L41
    L21:
        if (r2.equals("notifications") == false) goto L41;
        r1 = 6;
        goto L41
    L24:
        if (r2.equals("savedmsgs") == false) goto L41;
        r1 = 5;
        goto L41
    L27:
        if (r2.equals("power") == false) goto L41;
        r1 = 4;
        goto L41
    L30:
        if (r2.equals("data") == false) goto L41;
        r1 = 3;
        goto L41
    L33:
        if (r2.equals("privacy") == false) goto L41;
        r1 = 2;
        goto L41
    L36:
        if (r2.equals("folders") == false) goto L41;
        r1 = 1;
        goto L41
    L39:
        if (r2.equals("language") == false) goto L41;
        r1 = 0;
        goto L41
    }

    public static int[] colored(Entry r18) {
        String r1 = r18.kind;
        r1.hashCode();
        switch(r1.hashCode()) {
            case 97: goto L18;
            case 98: goto L15;
            case 108: goto L12;
            case 115: goto L9;
            case 116: goto L6;
            default: goto L19;
        };
    L19:
        byte r2 = -1;
    L22:
        switch(r2) {
            case 0: goto L189;
            case 1: goto L188;
            case 2: goto L186;
            case 3: goto L119;
            case 4: goto L24;
            default: goto L229;
        };
    L24:
        String r0 = r18.key;
        r0.hashCode();
        switch(r0.hashCode()) {
            case -2113145798: goto L80;
            case -2030664091: goto L77;
            case -2013894666: goto L74;
            case -1653944433: goto L71;
            case -1573355259: goto L68;
            case -997659527: goto L65;
            case -997446039: goto L62;
            case -849822216: goto L59;
            case -557748575: goto L56;
            case -29042265: goto L53;
            case 3431504: goto L50;
            case 17601081: goto L46;
            case 94367684: goto L43;
            case 101755852: goto L40;
            case 482746105: goto L37;
            case 497531819: goto L34;
            case 691548455: goto L31;
            case 783043500: goto L28;
            default: goto L81;
        };
    L81:
        byte r17 = -1;
    L83:
        switch(r17) {
            case 0: goto L118;
            case 1: goto L116;
            case 2: goto L114;
            case 3: goto L112;
            case 4: goto L110;
            case 5: goto L108;
            case 6: goto L106;
            case 7: goto L104;
            case 8: goto L102;
            case 9: goto L100;
            case 10: goto L98;
            case 11: goto L96;
            case 12: goto L94;
            case 13: goto L92;
            case 14: goto L90;
            case 15: goto L104;
            case 16: goto L88;
            case 17: goto L86;
            default: goto L229;
        };
    L86:
        return new int[]{R$drawable.iosgram_settings_music, -384197, 26};
    L88:
        return new int[]{R$drawable.ios_item_list_icons_shuffle, -384197, 30};
    L90:
        return new int[]{R$drawable.ios_item_list_icons_phone, -13318311, 30};
    L92:
        return new int[]{R$drawable.ios_item_list_icons_phone, -13318311, 30};
    L94:
        return new int[]{R$drawable.ios_item_list_icons_add, -16087809, 30};
    L96:
        return new int[]{R$drawable.ios_item_list_icons_download, -13318311, 30};
    L98:
        return new int[]{R$drawable.ios_item_list_icons_icons, -7434605, 30};
    L100:
        return new int[]{R$drawable.ios_item_list_icons_profile, -24822, 30};
    L102:
        return new int[]{R$drawable.ios_item_list_icons_status, -10593050, 30};
    L104:
        return new int[]{R$drawable.ios_item_list_icons_savedmessages, -16087809, 30};
    L106:
        return new int[]{R$drawable.ios_item_list_icons_link, -24822, 30};
    L108:
        return new int[]{R$drawable.ios_item_list_icons_profile, -16087809, 30};
    L110:
        return new int[]{R$drawable.ios_item_list_icons_stars, -47814, 30};
    L112:
        return new int[]{R$drawable.ios_item_list_icons_messages, -24822, 30};
    L114:
        return new int[]{R$drawable.ios_item_list_icons_photo, -10593050, 30};
    L116:
        return new int[]{R$drawable.ios_item_list_icons_share, -13318311, 30};
    L118:
        return new int[]{R$drawable.ios_item_list_icons_member, -53931, 30};
    L28:
        if (r0.equals("m_songs") == false) goto L81;
        byte r3 = 17;
    L48:
        r17 = r3;
        goto L83
    L31:
        if (r0.equals("m_shuffle") == false) goto L81;
        r3 = 16;
        goto L48
    L34:
        if (r0.equals("c_saved") == false) goto L81;
        r3 = 15;
        goto L48
    L37:
        if (r0.equals("c_calls") == false) goto L81;
        r3 = 14;
        goto L48
    L40:
        if (r0.equals("k_new") == false) goto L81;
        r3 = 13;
        goto L48
    L43:
        if (r0.equals("c_new") == false) goto L81;
        r3 = 12;
        goto L48
    L46:
        if (r0.equals("m_downloaded") == false) goto L81;
        r3 = 11;
        goto L48
    L50:
        if (r0.equals("p_qr") == false) goto L81;
        r17 = 10;
        goto L83
    L53:
        if (r0.equals("k_contacts") == false) goto L81;
        r17 = 9;
        goto L83
    L56:
        if (r0.equals("p_status") == false) goto L81;
        r17 = 8;
        goto L83
    L59:
        if (r0.equals("p_saved") == false) goto L81;
        r17 = 7;
        goto L83
    L62:
        if (r0.equals("p_link") == false) goto L81;
        r17 = 6;
        goto L83
    L65:
        if (r0.equals("p_edit") == false) goto L81;
        r17 = 5;
        goto L83
    L68:
        if (r0.equals("m_favorites") == false) goto L81;
        r17 = 4;
        goto L83
    L71:
        if (r0.equals("m_playlists") == false) goto L81;
        r17 = 3;
        goto L83
    L74:
        if (r0.equals("m_albums") == false) goto L81;
        r17 = 2;
        goto L83
    L77:
        if (r0.equals("c_invite") == false) goto L81;
        r17 = 1;
        goto L83
    L80:
        if (r0.equals("m_artists") == false) goto L81;
        r17 = 0;
        goto L83
    L119:
        String r4 = r18.key;
        r4.hashCode();
        switch(r4.hashCode()) {
            case -1613589672: goto L156;
            case -683249211: goto L153;
            case -314498168: goto L150;
            case 3076010: goto L147;
            case 106858757: goto L144;
            case 188554265: goto L141;
            case 1272354024: goto L138;
            case 1522043897: goto L135;
            case 1531715286: goto L132;
            case 1559801053: goto L129;
            case 1796717668: goto L126;
            case 1985827812: goto L123;
            default: goto L157;
        };
    L157:
        byte r19 = -1;
    L159:
        switch(r19) {
            case 0: goto L184;
            case 1: goto L182;
            case 2: goto L180;
            case 3: goto L178;
            case 4: goto L176;
            case 5: goto L174;
            case 6: goto L172;
            case 7: goto L170;
            case 8: goto L168;
            case 9: goto L166;
            case 10: goto L164;
            case 11: goto L162;
            default: goto L229;
        };
    L162:
        return new int[]{R$drawable.iosgram_settings_features, -3903756, 26};
    L164:
        return new int[]{R$drawable.settings_chat, -1007845, 26};
    L166:
        return new int[]{R$drawable.settings_devices, -13451058, 26};
    L168:
        return new int[]{R$drawable.ios_item_list_icons_sticker, -24822, 30};
    L170:
        return new int[]{R$drawable.iosgram_settings_music, -384197, 26};
    L172:
        return new int[]{R$drawable.settings_sounds, -765355, 26};
    L174:
        return new int[]{R$drawable.ios_item_list_icons_savedmessages, -16087809, 30};
    L176:
        return new int[]{R$drawable.settings_power, -881871, 26};
    L178:
        return new int[]{R$drawable.settings_data, -11565578, 26};
    L180:
        return new int[]{R$drawable.settings_privacy, -11154873, 26};
    L182:
        return new int[]{R$drawable.settings_folders, -14899731, 26};
    L184:
        return new int[]{R$drawable.settings_language, -3903756, 26};
    L123:
        if (r4.equals("iosgram") == false) goto L157;
        r19 = 11;
        goto L159
    L126:
        if (r4.equals("appearance") == false) goto L157;
        r19 = 10;
        goto L159
    L129:
        if (r4.equals("devices") == false) goto L157;
        r19 = 9;
        goto L159
    L132:
        if (r4.equals("stickers") == false) goto L157;
        r19 = 8;
        goto L159
    L135:
        if (r4.equals("mymusic") == false) goto L157;
        r19 = 7;
        goto L159
    L138:
        if (r4.equals("notifications") == false) goto L157;
        r19 = 6;
        goto L159
    L141:
        if (r4.equals("savedmsgs") == false) goto L157;
        r19 = 5;
        goto L159
    L144:
        if (r4.equals("power") == false) goto L157;
        r19 = 4;
        goto L159
    L147:
        if (r4.equals("data") == false) goto L157;
        r19 = 3;
        goto L159
    L150:
        if (r4.equals("privacy") == false) goto L157;
        r19 = 2;
        goto L159
    L153:
        if (r4.equals("folders") == false) goto L157;
        r19 = 1;
        goto L159
    L156:
        if (r4.equals("language") == false) goto L157;
        r19 = 0;
        goto L159
    L189:
        String r5 = r18.key;
        r5.hashCode();
        switch(r5.hashCode()) {
            case -1335458389: goto L223;
            case -1289153612: goto L220;
            case -1268966290: goto L217;
            case -748101438: goto L214;
            case -505242385: goto L211;
            case -309425751: goto L208;
            case 110997: goto L205;
            case 3363353: goto L202;
            case 3496342: goto L199;
            case 94746189: goto L196;
            case 109757599: goto L193;
            default: goto L224;
        };
    L224:
        byte r110 = -1;
    L227:
        switch(r110) {
            case 0: goto L251;
            case 1: goto L249;
            case 2: goto L247;
            case 3: goto L245;
            case 4: goto L243;
            case 5: goto L241;
            case 6: goto L239;
            case 7: goto L237;
            case 8: goto L235;
            case 9: goto L233;
            case 10: goto L231;
            default: goto L229;
        };
    L231:
        return new int[]{R$drawable.ios_item_list_icons_stats, -10593050, 30};
    L233:
        return new int[]{R$drawable.ios_chat_context_menu_clear, -16726082, 22};
    L235:
        return new int[]{R$drawable.ios_item_list_icons_messages, -16087809, 30};
    L237:
        return new int[]{R$drawable.ios_item_list_icons_notifications, -47814, 30};
    L239:
        return new int[]{R$drawable.ios_chat_context_menu_pin, -24822, 22};
    L241:
        return new int[]{R$drawable.ios_item_list_icons_profile, -16087809, 30};
    L243:
        return new int[]{R$drawable.ios_item_list_icons_link, -24822, 30};
    L245:
        return new int[]{R$drawable.ios_chat_context_menu_archive, -7434605, 22};
    L247:
        return new int[]{R$drawable.ios_item_list_icons_folder, -13455898, 30};
    L249:
        return new int[]{R$drawable.ios_item_list_icons_download, -13318311, 30};
    L251:
        return new int[]{R$drawable.ios_chat_context_menu_delete, -47814, 22};
    L193:
        if (r5.equals("stats") == false) goto L224;
        r110 = 10;
        goto L227
    L196:
        if (r5.equals("clear") == false) goto L224;
        r110 = 9;
        goto L227
    L199:
        if (r5.equals("read") == false) goto L224;
        r110 = 8;
        goto L227
    L202:
        if (r5.equals("mute") == false) goto L224;
        r110 = 7;
        goto L227
    L205:
        if (r5.equals("pin") == false) goto L224;
        r110 = 6;
        goto L227
    L208:
        if (r5.equals("profile") == false) goto L224;
        r110 = 5;
        goto L227
    L211:
        if (r5.equals("copylink") == false) goto L224;
        r110 = 4;
        goto L227
    L214:
        if (r5.equals("archive") == false) goto L224;
        r110 = 3;
        goto L227
    L217:
        if (r5.equals("folder") == false) goto L224;
        r110 = 2;
        goto L227
    L220:
        if (r5.equals("export") == false) goto L224;
        r110 = 1;
        goto L227
    L223:
        if (r5.equals("delete") == false) goto L224;
        r110 = 0;
        goto L227
    L186:
        return new int[]{R$drawable.ios_item_list_icons_link, -24822, 30};
    L188:
        return new int[]{R$drawable.ios_item_list_icons_bot, -16087809, 30};
    L229:
        return new int[]{R$drawable.ios_item_list_icons_settings, -7434605, 30};
    L6:
        if (r1.equals("t") == false) goto L19;
        r2 = 4;
        goto L22
    L9:
        if (r1.equals("s") == false) goto L19;
        r2 = 3;
        goto L22
    L12:
        if (r1.equals("l") == false) goto L19;
        r2 = 2;
        goto L22
    L15:
        if (r1.equals("b") == false) goto L19;
        r2 = 1;
        goto L22
    L18:
        if (r1.equals("a") == false) goto L19;
        r2 = 0;
        goto L22
    }

    private static String tabKey(String r2) {
        return "tab_menu_" + r2;
    }

    public static synchronized List<Entry> tabEntries(String r5) {
        monitor-enter(IosgramChatMenu.class);
        if (r5 != null) goto L28;
    L21:
        List<Entry> r6 = tabEntries();     // Catch: Throwable -> L26
        monitor-exit(IosgramChatMenu.class);
        return r6;
    L28:
    L26:
        th = move-exception;
        throw th;
    L6:
        if ("chats".equals(r5) == true) goto L21;
        tabEntries();     // Catch: Throwable -> L26
        List<Entry> r1 = otherTabs.get(r5);     // Catch: Throwable -> L26
        if (r1 != null) goto L18;
        r1 = new ArrayList();     // Catch: Throwable -> L26
        String r2 = IosgramConfig.prefs().getString(tabKey(r5), null);     // Catch: Throwable -> L15
        if (TextUtils.isEmpty(r2) == true) goto L17;
        List<Entry> r3 = sanitizeFor(r5, parse(r2));     // Catch: Throwable -> L15
        if (r3 == null) goto L17;
        r1 = r3;
        goto L17
    L17:
        otherTabs.put(r5, r1);     // Catch: Throwable -> L26
    L15:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L26
    L18:
        ArrayList r7 = new ArrayList(r1);     // Catch: Throwable -> L26
        monitor-exit(IosgramChatMenu.class);
        return r7;
    }

    public static synchronized void saveTab(String r2, List<Entry> r3) {
        monitor-enter(IosgramChatMenu.class);
        if (r2 != null) goto L27;
    L20:
        saveTab(r3);     // Catch: Throwable -> L25
        monitor-exit(IosgramChatMenu.class);
        return;
    L27:
    L25:
        th = move-exception;
        throw th;
    L6:
        if ("chats".equals(r2) == true) goto L20;
        List<Entry> r4 = sanitizeFor(r2, r3);     // Catch: Throwable -> L25
        if (r4 != null) goto L10;
        r4 = new ArrayList();     // Catch: Throwable -> L25
    L10:
        otherTabs.put(r2, r4);     // Catch: Throwable -> L25
    L16:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L25
    L18:
        monitor-exit(IosgramChatMenu.class);
        return;
    L12:
        if (r4.isEmpty() == false) goto L14;
        IosgramConfig.prefs().edit().remove(tabKey(r2)).apply();     // Catch: Throwable -> L16
    L28:
    L14:
        IosgramConfig.prefs().edit().putString(tabKey(r2), toJson(r4)).apply();     // Catch: Throwable -> L16
        goto L28
    }

    public static List<Entry> sanitizeFor(String r6, List<Entry> r7) {
        if (r7 != null) goto L6;
        return null;
    L6:
        if ("chats".equals(r6) == true) goto L8;
        List<Entry> r8 = tabPalette(r6);
        ArrayList r1 = new ArrayList();
        Iterator<Entry> r9 = r7.iterator();
    L11:
        if (r9.hasNext() == false) goto L25;
        Entry r2 = r9.next();
        if (r2 == null) goto L11;
        Iterator<Entry> r3 = r8.iterator();
    L16:
        if (r3.hasNext() == false) goto L23;
        Entry r4 = r3.next();
        if (r4.equals(r2) == false) goto L16;
        if (r1.contains(r4) == true) goto L16;
        r1.add(r4);
    L23:
        if (r1.size() < 12) goto L11;
    L25:
        if (r1.isEmpty() == false) goto L27;
        return null;
    L27:
        return r1;
    L8:
        return sanitizeTab(r7);
    }

    public static synchronized List<Entry> tabEntries() {
        monitor-enter(IosgramChatMenu.class);
        custom();     // Catch: Throwable -> L39
        if (tabLoaded == true) goto L34;
        tabLoaded = true;     // Catch: Throwable -> L39
        tabCached = new ArrayList();     // Catch: Throwable -> L39
        String r1 = IosgramConfig.prefs().getString("tab_menu", null);     // Catch: Throwable -> L32
        if (TextUtils.isEmpty(r1) == true) goto L34;
        List<Entry> r2 = parse(r1);     // Catch: Throwable -> L32
        ArrayList r3 = new ArrayList();     // Catch: Throwable -> L32
        Iterator<Entry> r4 = r2.iterator();     // Catch: Throwable -> L32
    L11:
        if (r4.hasNext() == false) goto L17;
        Entry r5 = r4.next();     // Catch: Throwable -> L32
        if (r5 == null) goto L11;
        if ("s".equals(r5.kind) == false) goto L11;
        r3.add(r5);     // Catch: Throwable -> L32
        goto L11
    L17:
        List<Entry> r6 = sanitizeTab(r2);     // Catch: Throwable -> L32
        if (r6 == null) goto L21;
        tabCached = r6;     // Catch: Throwable -> L32
    L21:
        if (r3.isEmpty() == true) goto L34;
        if (IosgramConfig.prefs().getString(tabKey("settings"), null) != null) goto L28;
        List<Entry> r7 = sanitizeFor("settings", r3);     // Catch: Throwable -> L32
        if (r7 == null) goto L28;
        IosgramConfig.prefs().edit().putString(tabKey("settings"), toJson(r7)).apply();     // Catch: Throwable -> L32
    L28:
        if (tabCached.isEmpty() == false) goto L30;
        IosgramConfig.prefs().edit().remove("tab_menu").apply();     // Catch: Throwable -> L32
        goto L34
    L30:
        IosgramConfig.prefs().edit().putString("tab_menu", toJson(tabCached)).apply();     // Catch: Throwable -> L32
    L32:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L39
    L34:
        ArrayList r8 = new ArrayList(tabCached);     // Catch: Throwable -> L39
        monitor-exit(IosgramChatMenu.class);
        return r8;
    L39:
        th = move-exception;
        throw th;
    }

    public static synchronized void saveTab(List<Entry> r3) {
        monitor-enter(IosgramChatMenu.class);
        List<Entry> r4 = sanitizeTab(r3);     // Catch: Throwable -> L19
        tabLoaded = true;     // Catch: Throwable -> L19
        if (r4 != null) goto L7;
        r4 = new ArrayList();     // Catch: Throwable -> L19
    L7:
        tabCached = r4;     // Catch: Throwable -> L19
    L13:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L19
    L15:
        monitor-exit(IosgramChatMenu.class);
        return;
    L9:
        if (r4.isEmpty() == false) goto L11;
        IosgramConfig.prefs().edit().remove("tab_menu").apply();     // Catch: Throwable -> L13
    L21:
    L11:
        IosgramConfig.prefs().edit().putString("tab_menu", toJson(tabCached)).apply();     // Catch: Throwable -> L13
    L19:
        th = move-exception;
        throw th;
    }

    public static List<Entry> sanitizeTab(List<Entry> r4) {
        if (r4 != null) goto L5;
        return null;
    L5:
        ArrayList r0 = new ArrayList();
        Iterator<Entry> r5 = r4.iterator();
    L7:
        if (r5.hasNext() == false) goto L16;
        Entry r1 = r5.next();
        if (r1 == null) goto L7;
        if ("b".equals(r1.kind) == true) goto L14;
        if ("l".equals(r1.kind) == false) goto L7;
    L14:
        r0.add(r1);
        goto L7
    L16:
        return sanitizeAny(r0, 12);
    }

    private static List<Entry> parse(String r8) throws Exception {
        JSONArray r0 = new JSONArray(r8);
        ArrayList r9 = new ArrayList();
        int r1 = 0;
    L4:
        if (r1 >= r0.length()) goto L9;
        JSONObject r2 = r0.optJSONObject(r1);
        if (r2 == null) goto L8;
        r9.add(new Entry(r2.optString("k"), r2.optString("v"), r2.optString("t", null)));
    L8:
        r1 = r1 + 1;
        goto L4
    L9:
        return r9;
    }

    private static String toJson(List<Entry> r5) throws Exception {
        JSONArray r0 = new JSONArray();
        Iterator<Entry> r6 = r5.iterator();
    L4:
        if (r6.hasNext() == false) goto L10;
        Entry r1 = r6.next();
        JSONObject r2 = new JSONObject();
        r2.put("k", r1.kind);
        r2.put("v", r1.key);
        if (r1.title == null) goto L8;
        r2.put("t", r1.title);
    L8:
        r0.put(r2);
        goto L4
    L10:
        return r0.toString();
    }

    public static List<Entry> stock() {
        ArrayList r0 = new ArrayList();
        Iterator<String> r1 = STOCK.iterator();
    L4:
        if (r1.hasNext() == false) goto L6;
        r0.add(Entry.action(r1.next()));
        goto L4
    L6:
        return r0;
    }

    public static synchronized List<Entry> custom() {
        monitor-enter(IosgramChatMenu.class);
        ArrayList r2 = null;
        if (loaded == true) goto L35;
        loaded = true;     // Catch: Throwable -> L41
        cached = null;     // Catch: Throwable -> L41
        String r1 = IosgramConfig.prefs().getString("chat_menu", null);     // Catch: Throwable -> L30
        if (TextUtils.isEmpty(r1) == true) goto L35;
        List<Entry> r3 = parse(r1);     // Catch: Throwable -> L30
        ArrayList r4 = new ArrayList();     // Catch: Throwable -> L30
        Iterator<Entry> r5 = r3.iterator();     // Catch: Throwable -> L30
    L11:
        if (r5.hasNext() == false) goto L18;
        Entry r6 = r5.next();     // Catch: Throwable -> L30
        if (r6 == null) goto L11;
        if ("a".equals(r6.kind) == true) goto L11;
        r4.add(r6);     // Catch: Throwable -> L30
        goto L11
    L18:
        if (r4.isEmpty() == false) goto L20;
        cached = sanitize(r3);     // Catch: Throwable -> L30
        goto L35
    L20:
        if (IosgramConfig.prefs().getString("tab_menu", null) != null) goto L24;
        List<Entry> r7 = sanitizeTab(r4);     // Catch: Throwable -> L30
        if (r7 == null) goto L24;
        IosgramConfig.prefs().edit().putString("tab_menu", toJson(r7)).apply();     // Catch: Throwable -> L30
    L24:
        List<Entry> r8 = sanitize(r3);     // Catch: Throwable -> L30
        cached = r8;     // Catch: Throwable -> L30
        if (r8 != null) goto L27;
        IosgramConfig.prefs().edit().remove("chat_menu").apply();     // Catch: Throwable -> L30
        goto L35
    L27:
        IosgramConfig.prefs().edit().putString("chat_menu", toJson(cached)).apply();     // Catch: Throwable -> L30
    L30:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L41
        IosgramConfig.prefs().edit().remove("chat_menu").apply();     // Catch: Throwable -> L43
    L33:
        cached = null;     // Catch: Throwable -> L41
    L35:
        if (cached == null) goto L37;
        r2 = new ArrayList(cached);     // Catch: Throwable -> L41
    L37:
        monitor-exit(IosgramChatMenu.class);
        return r2;
    L41:
        th = move-exception;
        throw th;
    }

    public static List<Entry> current() {
        List<Entry> r0 = custom();
        if (r0 == null) goto L6;
        return r0;
    L6:
        return stock();
    }

    public static boolean isCustom() {
        if (custom() == null) goto L6;
        return true;
    L6:
        return false;
    }

    public static synchronized void save(List<Entry> r3) {
        monitor-enter(IosgramChatMenu.class);
        List<Entry> r4 = sanitize(r3);     // Catch: Throwable -> L25
        loaded = true;     // Catch: Throwable -> L25
        if (r4 == null) goto L16;
        if (r4.equals(stock()) == true) goto L16;
        cached = r4;     // Catch: Throwable -> L25
        IosgramConfig.prefs().edit().putString("chat_menu", toJson(r4)).apply();     // Catch: Throwable -> L11
    L13:
        monitor-exit(IosgramChatMenu.class);
        return;
    L11:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L25
    L16:
        cached = null;     // Catch: Throwable -> L25
        IosgramConfig.prefs().edit().remove("chat_menu").apply();     // Catch: Throwable -> L19
    L21:
        monitor-exit(IosgramChatMenu.class);
        return;
    L19:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L25
    L25:
        th = move-exception;
        throw th;
    }

    public static synchronized void reset() {
        monitor-enter(IosgramChatMenu.class);
        save(null);     // Catch: Throwable -> L10
        monitor-exit(IosgramChatMenu.class);
        return;
    L10:
        th = move-exception;
        throw th;
    }

    public static List<Entry> sanitize(List<Entry> r4) {
        if (r4 != null) goto L5;
        return null;
    L5:
        ArrayList r0 = new ArrayList();
        Iterator<Entry> r5 = r4.iterator();
    L7:
        if (r5.hasNext() == false) goto L14;
        Entry r1 = r5.next();
        if (r1 == null) goto L7;
        if ("a".equals(r1.kind) == false) goto L7;
        r0.add(r1);
        goto L7
    L14:
        return sanitizeAny(r0, 16);
    }

    private static List<Entry> sanitizeAny(List<Entry> r10, int r11) {
        if (r10 != null) goto L5;
        return null;
    L5:
        ArrayList r1 = new ArrayList();
        Iterator<Entry> r12 = r10.iterator();
    L7:
        if (r12.hasNext() == false) goto L57;
        Entry r2 = r12.next();
        if (r2 == null) goto L7;
        if (r2.kind == null) goto L7;
        if (r2.key == null) goto L7;
        String r3 = r2.kind;
        r3.hashCode();
        byte r8 = -1;
        switch(r3.hashCode()) {
            case 97: goto L27;
            case 98: goto L24;
            case 108: goto L21;
            case 115: goto L18;
            default: goto L30;
        };
    L18:
        if (r3.equals("s") == false) goto L30;
        r8 = 3;
        goto L30
    L21:
        if (r3.equals("l") == false) goto L30;
        r8 = 2;
        goto L30
    L24:
        if (r3.equals("b") == false) goto L30;
        r8 = 1;
        goto L30
    L27:
        if (r3.equals("a") == false) goto L30;
        r8 = 0;
    L30:
        switch(r8) {
            case 0: goto L47;
            case 1: goto L61;
            case 2: goto L35;
            case 3: goto L33;
            default: goto L49;
        };
    L35:
        String r4 = normalizeLink(r2.key);
        if (r4 == null) goto L49;
        if (TextUtils.isEmpty(r2.title) == false) goto L40;
        String r5 = r4;
    L41:
        Entry r6 = new Entry("l", r4, limit(r5, 40));
    L50:
        if (r6 == null) goto L55;
        if (r1.contains(r6) == true) goto L55;
        r1.add(r6);
    L55:
        if (r1.size() < r11) goto L7;
    L40:
        r5 = r2.title;
    L49:
        r6 = null;
        goto L50
    L61:
        if (Long.parseLong(r2.key) <= 0) goto L49;
        r6 = new Entry("b", r2.key, limit(r2.title, 40));     // Catch: NumberFormatException -> L60
        goto L50
    L33:
        if (SETTINGS.contains(r2.key) == false) goto L49;
        r6 = new Entry("s", r2.key, null);
        goto L50
    L47:
        if (ACTIONS.contains(r2.key) == false) goto L49;
        r6 = Entry.action(r2.key);
    L57:
        if (r1.isEmpty() == false) goto L59;
        return null;
    L59:
        return r1;
    }

    private static String limit(String r2, int r3) {
        if (r2 != null) goto L5;
        return null;
    L5:
        String r4 = r2.trim().replace('\n', ' ');
        if (r4.length() > r3) goto L8;
        return r4;
    L8:
        return r4.substring(0, r3);
    }

    public static String normalizeLink(String r5) {
        if (r5 != null) goto L5;
        return null;
    L5:
        String r6 = r5.trim();
        if (r6.isEmpty() == false) goto L8;
    L44:
        return null;
    L8:
        if (r6.length() > 1000) goto L44;
        if (r6.contains(" ") == true) goto L44;
        if (r6.startsWith("@") == true) goto L14;
    L16:
        String r1 = r6.toLowerCase(Locale.ROOT);
        if (r1.startsWith("t.me/") == false) goto L19;
    L25:
        r6 = "https://" + r6;
    L46:
        Uri r2 = Uri.parse(r6.replace("{id}", "0").replace("{username}", "x"));     // Catch: Throwable -> L45
        if (r2.getScheme() != null) goto L29;
        String r3 = "";
    L32:
        if (r3.equals("http") == true) goto L39;
        if (r3.equals("https") == true) goto L39;
        if (r3.equals("tg") == true) goto L39;
        return null;
    L39:
        if (r3.equals("tg") == true) goto L43;
        if (TextUtils.isEmpty(r2.getHost()) == false) goto L43;
        return null;
    L43:
        return r6;
    L29:
        r3 = r2.getScheme().toLowerCase(Locale.ROOT);     // Catch: Throwable -> L45
        goto L32
    L19:
        if (r1.startsWith("telegram.me/") == true) goto L25;
        if (r1.matches("^[a-z][a-z0-9+.-]*:.*") == true) goto L46;
        if (r1.matches("^[a-z0-9.-]+\\.[a-z]{2,}(/.*)?$") == false) goto L46;
        r6 = "https://" + r6;
        goto L46
    L14:
        if (r6.length() <= 1) goto L16;
        r6 = "https://t.me/" + r6.substring(1);
        goto L16
    }

    public static String fillLink(String r1, long r2, String r4) {
        String r3 = r1.replace("{id}", String.valueOf(r2));
        if (r4 != null) goto L5;
        String r5 = "";
    L7:
        return r3.replace("{username}", r5);
    L5:
        r5 = Uri.encode(r4);
        goto L7
    }
}
