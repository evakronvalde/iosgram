package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.text.TextUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import org.telegram.messenger.FileLog;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramTabs {
    public static final List<String> ALL = null;
    public static final String CALLS = "calls";
    public static final String CHATS = "chats";
    public static final String CONTACTS = "contacts";
    public static final String FEED = "feed";
    private static final String KEY = "tabs_order";
    private static final String KEY_EDITED = "tabs_edited_once";
    private static final String KEY_MINIAPP_ICON = "tab_miniapp_icon";
    private static final String KEY_MINIAPP_TITLE = "tab_miniapp_title";
    private static final String KEY_MINIAPP_URL = "tab_miniapp_url";
    public static final int MAX_TABS = 5;
    public static final String MINIAPP = "miniapp";
    public static final int MIN_TABS = 2;
    public static final String MUSIC = "music";
    public static final String PROFILE = "profile";
    public static final String SAVED = "saved";
    public static final String SETTINGS = "settings";
    private static List<String> cached;
    private static boolean cachedLoaded;

    private IosgramTabs() {
    }

    static {
        ALL = Arrays.asList(new String[]{"contacts", "calls", "chats", "settings", "profile", "music", "feed", "saved", "miniapp"});
    }

    public static String title(String r2) {
        r2.hashCode();
        byte r1 = -1;
        switch(r2.hashCode()) {
            case -567451565: goto L30;
            case -309425751: goto L27;
            case 3138974: goto L24;
            case 94425557: goto L21;
            case 94623771: goto L18;
            case 104263205: goto L15;
            case 109211271: goto L12;
            case 1064526442: goto L9;
            case 1434631203: goto L6;
            default: goto L32;
        };
    L32:
        switch(r1) {
            case 0: goto L54;
            case 1: goto L52;
            case 2: goto L50;
            case 3: goto L48;
            case 4: goto L46;
            case 5: goto L44;
            case 6: goto L42;
            case 7: goto L36;
            case 8: goto L35;
            default: goto L33;
        };
    L33:
        return r2;
    L36:
        String r3 = miniAppCustomTitle();
        if (TextUtils.isEmpty(r3) == true) goto L40;
        return r3;
    L40:
        return IosgramConfig.t("Мини-апп", "Mini App");
    L35:
        return IosgramConfig.t("Настройки", "Settings");
    L42:
        return IosgramConfig.t("Избранное", "Saved");
    L44:
        return IosgramConfig.t("Музыка", "Music");
    L46:
        return IosgramConfig.t("Чаты", "Chats");
    L48:
        return IosgramConfig.t("Звонки", "Calls");
    L50:
        return IosgramConfig.t("Новости", "News");
    L52:
        return IosgramConfig.t("Профиль", "Profile");
    L54:
        return IosgramConfig.t("Контакты", "Contacts");
    L6:
        if (r2.equals("settings") == false) goto L32;
        r1 = 8;
        goto L32
    L9:
        if (r2.equals("miniapp") == false) goto L32;
        r1 = 7;
        goto L32
    L12:
        if (r2.equals("saved") == false) goto L32;
        r1 = 6;
        goto L32
    L15:
        if (r2.equals("music") == false) goto L32;
        r1 = 5;
        goto L32
    L18:
        if (r2.equals("chats") == false) goto L32;
        r1 = 4;
        goto L32
    L21:
        if (r2.equals("calls") == false) goto L32;
        r1 = 3;
        goto L32
    L24:
        if (r2.equals("feed") == false) goto L32;
        r1 = 2;
        goto L32
    L27:
        if (r2.equals("profile") == false) goto L32;
        r1 = 1;
        goto L32
    L30:
        if (r2.equals("contacts") == false) goto L32;
        r1 = 0;
        goto L32
    }

    public static boolean removable(String r1) {
        return !"chats".equals(r1);
    }

    public static synchronized List<String> order() {
        monitor-enter(IosgramTabs.class);
        ArrayList r3 = null;
        if (cachedLoaded == true) goto L21;
        cachedLoaded = true;     // Catch: Throwable -> L27
        String r2 = IosgramConfig.prefs().getString("tabs_order", null);     // Catch: Throwable -> L9
    L12:
        if (TextUtils.isEmpty(r2) == false) goto L14;
        List<String> r4 = null;
    L15:
        cached = r4;     // Catch: Throwable -> L27
        if (TextUtils.isEmpty(r2) == true) goto L21;
        if (cached != null) goto L21;
        FileLog.d("iosgram: tabs order «" + r2 + "» is invalid, stock layout");     // Catch: Throwable -> L27
        goto L21
    L14:
        r4 = sanitize(Arrays.asList(r2.split(",")));     // Catch: Throwable -> L27
    L9:
        IosgramConfig.prefs().edit().remove("tabs_order").apply();     // Catch: Throwable -> L29
    L10:
        r2 = null;
    L21:
        if (cached == null) goto L23;
        r3 = new ArrayList(cached);     // Catch: Throwable -> L27
    L23:
        monitor-exit(IosgramTabs.class);
        return r3;
    L27:
        th = move-exception;
        throw th;
    }

    public static boolean isCustom() {
        if (order() == null) goto L6;
        return true;
    L6:
        return false;
    }

    public static synchronized void save(List<String> r5) {
        monitor-enter(IosgramTabs.class);
        List<String> r6 = sanitize(r5);     // Catch: Throwable -> L15
        cached = r6;     // Catch: Throwable -> L15
        cachedLoaded = true;     // Catch: Throwable -> L15
        if (r6 != null) goto L7;
        IosgramConfig.prefs().edit().remove("tabs_order").putBoolean("tabs_edited_once", true).apply();     // Catch: Throwable -> L9
    L18:
    L11:
        monitor-exit(IosgramTabs.class);
        return;
    L7:
        IosgramConfig.prefs().edit().putString("tabs_order", TextUtils.join(",", r6)).putBoolean("tabs_edited_once", true).apply();     // Catch: Throwable -> L9
    L9:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L15
    L15:
        th = move-exception;
        throw th;
    }

    public static synchronized void reset() {
        monitor-enter(IosgramTabs.class);
        cached = null;     // Catch: Throwable -> L14
        cachedLoaded = true;     // Catch: Throwable -> L14
        IosgramConfig.prefs().edit().remove("tabs_order").apply();     // Catch: Throwable -> L8
    L10:
        monitor-exit(IosgramTabs.class);
        return;
    L8:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L14
    L14:
        th = move-exception;
        throw th;
    }

    public static String miniAppUrl() {
        return IosgramConfig.prefs().getString("tab_miniapp_url", "");
    L8:
        return "";
    }

    public static String miniAppCustomTitle() {
        return IosgramConfig.prefs().getString("tab_miniapp_title", "");
    L8:
        return "";
    }

    public static int miniAppIconIndex() {
        return Math.max(0, IosgramConfig.prefs().getInt("tab_miniapp_icon", 0));
    L8:
        return 0;
    }

    public static void saveMiniAppConfig(String r3, String r4, int r5) {
        SharedPreferences.Editor r0 = IosgramConfig.prefs().edit();     // Catch: Throwable -> L12
        String r2 = "";
        if (r3 != null) goto L6;
        String r6 = "";
    L7:
        SharedPreferences.Editor r7 = r0.putString("tab_miniapp_url", r6);     // Catch: Throwable -> L12
        if (r4 == null) goto L10;
        r2 = r4.trim();     // Catch: Throwable -> L12
    L10:
        r7.putString("tab_miniapp_title", r2).putInt("tab_miniapp_icon", Math.max(0, r5)).apply();     // Catch: Throwable -> L12
        return;
    L6:
        r6 = r3.trim();     // Catch: Throwable -> L12
    L12:
        th = move-exception;
        FileLog.e(th);
    }

    public static String normalizeMiniAppUrl(String r3) {
        if (TextUtils.isEmpty(r3) == false) goto L6;
        return "";
    L6:
        String r4 = r3.trim();
        if (r4.startsWith("@") == false) goto L13;
        if (r4.length() <= 1) goto L13;
        return "https://t.me/" + r4.substring(1);
    L13:
        if (r4.startsWith("t.me/") == true) goto L29;
        if (r4.startsWith("telegram.me/") == true) goto L29;
        if (r4.startsWith("http://") == false) goto L19;
        return r4;
    L19:
        if (r4.startsWith("https://") == false) goto L21;
        return r4;
    L21:
        if (r4.startsWith("tg://") == false) goto L23;
        return r4;
    L23:
        if (r4.contains(".") == false) goto L27;
        return "https://" + r4;
    L27:
        return "https://t.me/" + r4;
    L29:
        return "https://" + r4;
    }

    public static boolean wasEdited() {
        return IosgramConfig.prefs().getBoolean("tabs_edited_once", false);
    L8:
        return false;
    }

    public static List<String> sanitize(List<String> r7) {
        if (r7 != null) goto L5;
        return null;
    L5:
        ArrayList r1 = new ArrayList();
        Iterator<String> r8 = r7.iterator();
    L7:
        if (r8.hasNext() == false) goto L16;
        String r2 = r8.next();
        if (r2 == null) goto L7;
        String r3 = r2.trim().toLowerCase(Locale.ROOT);
        if (ALL.contains(r3) == false) goto L7;
        if (r1.contains(r3) == true) goto L7;
        r1.add(r3);
        goto L7
    L16:
        if (r1.contains("chats") == true) goto L22;
        int r4 = r1.indexOf("settings");
        if (r4 >= 0) goto L20;
        r4 = r1.size();
    L20:
        r1.add(r4, "chats");
    L22:
        if (r1.contains("settings") == true) goto L27;
        if (r1.contains("profile") == true) goto L27;
        r1.add("settings");
    L27:
        if (r1.size() <= 5) goto L43;
        int r5 = r1.size() - 1;
    L29:
        if (r5 < 0) goto L27;
        String r6 = (String) r1.get(r5);
        if ("chats".equals(r6) == true) goto L40;
        if ("settings".equals(r6) == false) goto L37;
        if (r1.contains("profile") == false) goto L40;
    L37:
        if ("profile".equals(r6) == false) goto L41;
        if (r1.contains("settings") == false) goto L40;
    L41:
        r1.remove(r5);
    L40:
        r5 = r5 - 1;
        goto L29
    L43:
        if (r1.size() >= 2) goto L45;
        return null;
    L45:
        return r1;
    }
}
