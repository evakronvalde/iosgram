package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.text.TextUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.telegram.messenger.FileLog;

public final class IosgramTabs {
    private static final String KEY = "tabs_order";
    private static final String KEY_EDITED = "tabs_edited_once";
    private static final String KEY_MINIAPP_ICON = "tab_miniapp_icon";
    private static final String KEY_MINIAPP_TITLE = "tab_miniapp_title";
    private static final String KEY_MINIAPP_URL = "tab_miniapp_url";
    public static final int MAX_TABS = 5;
    public static final int MIN_TABS = 2;
    public static final String PROFILE = "profile";
    public static final String SAVED = "saved";
    private static List<String> cached;
    private static boolean cachedLoaded;
    public static final String CONTACTS = "contacts";
    public static final String CALLS = "calls";
    public static final String CHATS = "chats";
    public static final String SETTINGS = "settings";
    public static final String MUSIC = "music";
    public static final String FEED = "feed";
    public static final String MINIAPP = "miniapp";
    public static final String ASSISTANT = "assistant";
    public static final List<String> ALL = Arrays.asList(CONTACTS, CALLS, CHATS, SETTINGS, "profile", MUSIC, FEED, "saved", MINIAPP, ASSISTANT);

    private IosgramTabs() {
    }

    public static String title(String str) {
        final String customTab = IosgramLangCustomizer.overrideTab(str);
        if (!TextUtils.isEmpty(customTab)) {
            return customTab;
        }
        str.hashCode();
        switch (str) {
            case "contacts":
                return IosgramConfig.t("Контакты", "Contacts");
            case "profile":
                return IosgramConfig.t("Профиль", "Profile");
            case "feed":
                return IosgramConfig.t("Новости", "News");
            case "calls":
                return IosgramConfig.t("Звонки", "Calls");
            case "chats":
                return IosgramConfig.t("Чаты", "Chats");
            case "music":
                return IosgramConfig.t("Музыка", "Music");
            case "saved":
                return IosgramConfig.t("Избранное", "Saved");
            case "miniapp":
                String strMiniAppCustomTitle = miniAppCustomTitle();
                return !TextUtils.isEmpty(strMiniAppCustomTitle) ? strMiniAppCustomTitle : IosgramConfig.t("Мини-апп", "Mini App");
            case "assistant":
                return IosgramConfig.t("Ассистент", "Assistant");
            case "settings":
                return IosgramConfig.t("Настройки", "Settings");
            default:
                return str;
        }
    }

    public static boolean removable(String str) {
        return !CHATS.equals(str);
    }

                public static synchronized List<String> order() {
        String string;
        List<String> listSanitize;
        if (!cachedLoaded) {
            cachedLoaded = true;
            try {
                try {
                    string = IosgramConfig.prefs().getString(KEY, null);
                } catch (Throwable unused) {
                    IosgramConfig.prefs().edit().remove(KEY).apply();
                    string = null;
                    if (TextUtils.isEmpty(string)) {
                        listSanitize = null;
                    } else {
                        listSanitize = sanitize(Arrays.asList(string.split(",")));
                    }
                    cached = listSanitize;
                    if (!TextUtils.isEmpty(string)) {
                        FileLog.d("iosgram: tabs order «" + string + "» is invalid, stock layout");
                    }
                    return cached != null ? new ArrayList(cached) : null;
                }
            } catch (Throwable unused2) {
                string = null;
            }
            if (TextUtils.isEmpty(string)) {
                listSanitize = null;
            } else {
                listSanitize = sanitize(Arrays.asList(string.split(",")));
            }
            cached = listSanitize;
            if (!TextUtils.isEmpty(string) && cached == null) {
                FileLog.d("iosgram: tabs order «" + string + "» is invalid, stock layout");
            }
        }
        return cached != null ? new ArrayList(cached) : null;
    }

    public static boolean isCustom() {
        return order() != null;
    }

    public static synchronized void save(List<String> list) {
        List<String> listSanitize = sanitize(list);
        cached = listSanitize;
        cachedLoaded = true;
        try {
            if (listSanitize == null) {
                IosgramConfig.prefs().edit().remove(KEY).putBoolean(KEY_EDITED, true).apply();
            } else {
                IosgramConfig.prefs().edit().putString(KEY, TextUtils.join(",", listSanitize)).putBoolean(KEY_EDITED, true).apply();
            }
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    public static synchronized void reset() {
        cached = null;
        cachedLoaded = true;
        try {
            IosgramConfig.prefs().edit().remove(KEY).apply();
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    public static String miniAppUrl() {
        try {
            return IosgramConfig.prefs().getString(KEY_MINIAPP_URL, "");
        } catch (Throwable unused) {
            return "";
        }
    }

    public static String miniAppCustomTitle() {
        try {
            return IosgramConfig.prefs().getString(KEY_MINIAPP_TITLE, "");
        } catch (Throwable unused) {
            return "";
        }
    }

    public static int miniAppIconIndex() {
        try {
            return Math.max(0, IosgramConfig.prefs().getInt(KEY_MINIAPP_ICON, 0));
        } catch (Throwable unused) {
            return 0;
        }
    }

    public static void saveMiniAppConfig(String str, String str2, int i) {
        try {
            String strTrim = "";
            SharedPreferences.Editor editorPutString = IosgramConfig.prefs().edit().putString(KEY_MINIAPP_URL, str == null ? "" : str.trim());
            if (str2 != null) {
                strTrim = str2.trim();
            }
            editorPutString.putString(KEY_MINIAPP_TITLE, strTrim).putInt(KEY_MINIAPP_ICON, Math.max(0, i)).apply();
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    public static String normalizeMiniAppUrl(String str) {
        if (TextUtils.isEmpty(str)) {
            return "";
        }
        String strTrim = str.trim();
        if (strTrim.startsWith("@") && strTrim.length() > 1) {
            return "https://t.me/" + strTrim.substring(1);
        }
        if (strTrim.startsWith("t.me/") || strTrim.startsWith("telegram.me/")) {
            return "https://" + strTrim;
        }
        if (strTrim.startsWith("http://") || strTrim.startsWith("https://") || strTrim.startsWith("tg://")) {
            return strTrim;
        }
        if (strTrim.contains(".")) {
            return "https://" + strTrim;
        }
        return "https://t.me/" + strTrim;
    }

    public static boolean wasEdited() {
        try {
            return IosgramConfig.prefs().getBoolean(KEY_EDITED, false);
        } catch (Throwable unused) {
            return false;
        }
    }

    public static List<String> sanitize(List<String> list) {
        if (list == null) {
            return null;
        }
        ArrayList arrayList = new ArrayList();
        for (String str : list) {
            if (str != null) {
                String lowerCase = str.trim().toLowerCase(Locale.ROOT);
                if (ALL.contains(lowerCase) && !arrayList.contains(lowerCase)) {
                    arrayList.add(lowerCase);
                }
            }
        }
        if (!arrayList.contains(CHATS)) {
            int iIndexOf = arrayList.indexOf(SETTINGS);
            if (iIndexOf < 0) {
                iIndexOf = arrayList.size();
            }
            arrayList.add(iIndexOf, CHATS);
        }
        if (!arrayList.contains(SETTINGS) && !arrayList.contains("profile")) {
            arrayList.add(SETTINGS);
        }
        while (arrayList.size() > 5) {
            for (int size = arrayList.size() - 1; size >= 0; size--) {
                String str2 = (String) arrayList.get(size);
                if (!CHATS.equals(str2) && ((!SETTINGS.equals(str2) || arrayList.contains("profile")) && (!"profile".equals(str2) || arrayList.contains(SETTINGS)))) {
                    arrayList.remove(size);
                    break;
                }
            }
        }
        if (arrayList.size() < 2) {
            return null;
        }
        return arrayList;
    }
}
