package org.telegram.ui.ios;

import android.content.Context;
import android.text.TextUtils;
import android.util.SparseArray;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;

/**
 * iOS port (Stage 21): слой iOS-надписей.
 *
 * Telegram-iOS и Telegram-Android используют разные облачные языковые пакеты ("ios" и "android"),
 * поэтому одни и те же элементы подписаны по-разному («Уведомления» vs «Уведомления и звуки»,
 * «Копировать» vs «Скопировать», «Выкл. звук» vs «Убрать звук» и т.д.).
 *
 * assets/ios_strings/&lt;lang&gt;.txt генерируется tools/gen_ios_strings.py из официальных пакетов
 * langpack.getLangPack(lang_pack="ios") по карте research/strings/ios_key_map.tsv:
 *   "AndroidKey\tзначение"  — переопределяет LocaleController.getString(R.string.AndroidKey);
 *   "@iOS.Key\tзначение"    — iOS-only строка для {@link #ios(String, int)}.
 * Для языков без файла (и неофициальных пакетов) ничего не меняется.
 */
public final class IosStrings {

    public static final boolean ENABLED = org.telegram.ui.ios.chat.IosChatMetrics.ENABLED;

    private IosStrings() {
    }

    private static volatile String loadedLang;
    private static volatile HashMap<String, String> byKey = new HashMap<>();
    private static volatile SparseArray<String> byRes = new SparseArray<>();
    private static final Object lock = new Object();

    private static String lang() {
        try {
            final LocaleController.LocaleInfo info = LocaleController.getInstance().getCurrentLocaleInfo();
            if (info != null) {
                if (info.baseLangCode != null && !info.baseLangCode.isEmpty()) {
                    return info.baseLangCode.toLowerCase();
                }
                if (info.pluralLangCode != null && !info.pluralLangCode.isEmpty() && (info.isUnofficial() || info.isLocal())) {
                    return info.pluralLangCode.toLowerCase();
                }
                if (info.shortName != null) {
                    return info.getLangCode().toLowerCase();
                }
            }
        } catch (Throwable ignore) {
        }
        return "";
    }

    /**
     * #49: a local language file ("Применить файл локализации", e.g. langpacks/telegram-ios-ru-lowercase-*.xml)
     * owns the Android keys — the file already has the iOS values; its IosLowercase=first|all lowercases the
     * iOS-only (@) strings the same way. Part of the cache key.
     */
    private static String localMode() {
        try {
            final LocaleController lc = LocaleController.getInstance();
            final String extMode = lc.getExternalIosLowercaseMode();
            if (extMode != null) {
                return extMode.isEmpty() ? "local" : "local:" + extMode.trim();
            }
            final int inline = org.telegram.ui.iosgram.IosgramConfig.getLowercaseMode();
            if (inline == org.telegram.ui.iosgram.IosgramConfig.LOWERCASE_FIRST) {
                return "inline:first";
            }
            if (inline == org.telegram.ui.iosgram.IosgramConfig.LOWERCASE_ALL) {
                return "inline:all";
            }
        } catch (Throwable ignore) {
        }
        return "";
    }

    public static void invalidateCache() {
        synchronized (lock) {
            loadedLang = null;
            fallbackLang = null;
            lowerCache.evictAll();
        }
    }

    private static final java.util.HashSet<String> EN_PROPER = new java.util.HashSet<>(java.util.Arrays.asList(
        "Telegram", "iOS", "iOSgram", "iPhone", "iPad", "Mac", "macOS", "Apple", "Watch",
        "AirPlay", "FaceTime", "Siri", "iCloud", "Android", "Google", "Chrome", "Firefox",
        "Safari", "YouTube", "SoundCloud", "Audius", "Bandcamp", "Instagram", "Twitter", "WhatsApp", "TikTok", "Spotify",
        "Yandex", "VK", "Bluetooth", "Premium", "TON", "Fragment", "BotFather",
        "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday",
        "January", "February", "March", "April", "May", "June", "July", "August",
        "September", "October", "November", "December"
    ));

    private static final java.util.regex.Pattern PROTECT = java.util.regex.Pattern.compile(
        "(<[^>]*>|%%|%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z@]|https?://\\S+|t\\.me/\\S+|\\bun\\d\\b|\\*\\*|\\{[^}]*\\})");

    /** Same rules as tools/gen_lowercase_langpack.py: acronyms (2+ capitals), placeholders, tags and links stay. */
    static String toLower(String value, boolean all) {
        return toLower(value, all, "en".equals(lang()));
    }

    static String toLower(String value, boolean all, boolean english) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        final StringBuilder out = new StringBuilder(value.length());
        final boolean[] need = {true};
        final java.util.regex.Matcher m = PROTECT.matcher(value);
        int pos = 0;
        while (m.find()) {
            lowerSegment(value.substring(pos, m.start()), all, english, need, out);
            out.append(m.group());
            pos = m.end();
        }
        lowerSegment(value.substring(pos), all, english, need, out);
        return out.toString();
    }

    private static void lowerSegment(String text, boolean all, boolean english, boolean[] need, StringBuilder out) {
        int i = 0;
        final int n = text.length();
        while (i < n) {
            final char c = text.charAt(i);
            if (!Character.isLetter(c)) {
                if (c == '\n' && !all) {
                    need[0] = true;
                }
                out.append(c);
                i++;
                continue;
            }
            int j = i;
            while (j < n && Character.isLetter(text.charAt(j))) {
                j++;
            }
            final String w = text.substring(i, j);
            boolean acronym = w.length() >= 2;
            for (int k = 0; k < w.length() && acronym; k++) {
                if (!Character.isUpperCase(w.charAt(k))) {
                    acronym = false;
                }
            }
            final boolean isFirst = need[0];
            if (all) {
                out.append(acronym ? w : w.toLowerCase());
                need[0] = false;
            } else if (english) {
                // Preserve Wi-Fi hyphenated compound and internal-caps brands (iOS, iPhone, YouTube)
                if ("Wi".equals(w) && j + 3 <= n && "-Fi".equals(text.substring(j, j + 3))) {
                    out.append("Wi-Fi");
                    need[0] = false;
                    i = j + 3;
                    continue;
                }
                boolean innerUpper = false;
                for (int k = 1; k < w.length(); k++) {
                    if (Character.isUpperCase(w.charAt(k))) {
                        innerUpper = true;
                        break;
                    }
                }
                if (acronym || innerUpper || (!isFirst && EN_PROPER.contains(w))) {
                    out.append(w);
                } else {
                    out.append(w.toLowerCase());
                }
                need[0] = false;
            } else if (isFirst) {
                out.append(acronym ? w : Character.toLowerCase(w.charAt(0)) + w.substring(1));
                need[0] = false;
            } else {
                out.append(w);
            }
            i = j;
        }
    }

    private static void ensureLoaded() {
        final String mode = localMode();
        final String lang = lang() + "|" + mode;
        if (lang.equals(loadedLang)) {
            return;
        }
        synchronized (lock) {
            if (lang.equals(loadedLang)) {
                return;
            }
            final HashMap<String, String> keys = new HashMap<>();
            final SparseArray<String> res = new SparseArray<>();
            final Context context = ApplicationLoader.applicationContext;
            final boolean localFile = mode.startsWith("local");
            final boolean lowerAll = mode.endsWith(":all");
            final boolean lowerFirst = mode.endsWith(":first");
            final String langCode = lang.substring(0, lang.indexOf('|'));
            final boolean isEn = "en".equals(langCode);
            if (context != null && !TextUtils.isEmpty(langCode)) {
                InputStream is = null;
                try {
                    is = context.getAssets().open("ios_strings/" + langCode + ".txt");
                    final BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                    String line;
                    while ((line = reader.readLine()) != null) {
                        final int tab = line.indexOf('\t');
                        if (tab <= 0) {
                            continue;
                        }
                        final String key = line.substring(0, tab);
                        String value = unescape(line.substring(tab + 1));
                        if (localFile && key.charAt(0) != '@') {
                            continue; // the language file decides
                        }
                        if (lowerAll || lowerFirst) {
                            value = toLower(value, lowerAll, isEn);
                        }
                        keys.put(key, value);
                        if (key.charAt(0) != '@') {
                            final int id = resolveRes(context, key);
                            if (id != 0) {
                                res.put(id, value);
                            }
                        }
                    }
                } catch (java.io.FileNotFoundException ignore) {
                    // нет iOS-файла для этого языка
                } catch (Throwable e) {
                    FileLog.e(e);
                } finally {
                    if (is != null) {
                        try {
                            is.close();
                        } catch (Throwable ignore) {
                        }
                    }
                }
            }
            byKey = keys;
            byRes = res;
            loadedLang = lang;
        }
    }

    private static int resolveRes(Context context, String key) {
        try {
            return R.string.class.getField(key).getInt(null);
        } catch (Throwable ignore) {
        }
        try {
            int id = context.getResources().getIdentifier(key, "string", "org.telegram.messenger");
            if (id == 0) {
                id = context.getResources().getIdentifier(key, "string", context.getPackageName());
            }
            return id;
        } catch (Throwable ignore) {
        }
        return 0;
    }

    private static String unescape(String s) {
        if (s.indexOf('\\') < 0) {
            return s;
        }
        final StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                final char n = s.charAt(++i);
                sb.append(n == 'n' ? '\n' : n);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    // #55 (29g): plural forms / keys the active language file does not have («1 subscriber», «0 members» in a
    // Russian UI). The built-in localization_<lang>.bin carries ~250 strings only, so a missing «Key_one» used to fall
    // through to English. assets/ios_strings/plurals_<lang>.txt holds the cloud Android pack plural forms.
    private static volatile String fallbackLang;
    private static volatile HashMap<String, String> fallbackKeys;

    public static String missingFallback(String key) {
        if (!ENABLED || key == null) {
            return null;
        }
        try {
            final String mode = localMode();
            final String lang = lang() + "|" + mode;
            HashMap<String, String> map = fallbackKeys;
            if (map == null || !lang.equals(fallbackLang)) {
                synchronized (lock) {
                    map = new HashMap<>();
                    final String langCode = lang.substring(0, lang.indexOf('|'));
                    final boolean lowerAll = mode.endsWith(":all"), lowerFirst = mode.endsWith(":first");
                    final boolean isEn = "en".equals(langCode);
                    final Context context = ApplicationLoader.applicationContext;
                    if (context != null && !TextUtils.isEmpty(langCode) && !"en".equals(langCode)) {
                        try (InputStream is = context.getAssets().open("ios_strings/plurals_" + langCode + ".txt")) {
                            final BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                            String line;
                            while ((line = reader.readLine()) != null) {
                                final int tab = line.indexOf('\t');
                                if (tab <= 0) continue;
                                String value = unescape(line.substring(tab + 1));
                                if (lowerAll || lowerFirst) {
                                    value = toLower(value, lowerAll, isEn);
                                }
                                map.put(line.substring(0, tab), value);
                            }
                        } catch (java.io.FileNotFoundException ignore) {
                        } catch (Throwable e) {
                            FileLog.e(e);
                        }
                    }
                    fallbackKeys = map;
                    fallbackLang = lang;
                }
            }
            return map.get(key);
        } catch (Throwable e) {
            return null;
        }
    }

    /** Вызывается из LocaleController.getStringV2: iOS-вариант строки или null. */
    public static String override(String key, int res) {
        if (!ENABLED) {
            return null;
        }
        try {
            ensureLoaded();
            String value = null;
            if (key != null) {
                value = byKey.get(key);
            }
            if (value == null && res != 0) {
                value = byRes.get(res);
            }
            return value;
        } catch (Throwable e) {
            return null;
        }
    }

    /** iOS-only строка по iOS-ключу (например "Profile.Username"), иначе Android-строка fallbackRes. */
    public static String ios(String iosKey, int fallbackRes) {
        final String custom = org.telegram.ui.iosgram.IosgramLangCustomizer.overrideIos(iosKey);
        if (custom != null) {
            return custom;
        }
        if (ENABLED) {
            try {
                ensureLoaded();
                final String value = byKey.get("@" + iosKey);
                if (value != null) {
                    return value;
                }
            } catch (Throwable ignore) {
            }
        }
        return fallbackRes != 0 ? LocaleController.getString(fallbackRes) : "";
    }

    /**
     * #51: server-provided UI text (e.g. the chat-list suggestion «Последний день») follows the lowercase language
     * file too. Returns the text unchanged when no lowercase file is active or the length would change (entities).
     */
    private static final android.util.LruCache<String, String> lowerCache = new android.util.LruCache<>(512);

    public static String lowerServerText(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        final String mode = localMode();
        final boolean all = mode.endsWith(":all");
        if (!all && !mode.endsWith(":first")) {
            return text;
        }
        final String lc = lang();
        final boolean isEn = "en".equals(lc);
        if (text.length() <= 160) {
            final String ck = (all ? "1:" : "0:") + lc + ":" + text;
            final String hit = lowerCache.get(ck);
            if (hit != null) return hit;
            final String lower = toLower(text, all, isEn);
            final String res = lower != null && lower.length() == text.length() ? lower : text;
            lowerCache.put(ck, res);
            return res;
        }
        final String lower = toLower(text, all, isEn);
        return lower != null && lower.length() == text.length() ? lower : text;
    }

    /**
     * #54: UI text that may be hardcoded or come from the server (alert titles/buttons, toasts) follows the lowercase
     * language file. Spans (links, bold, emoji) survive: only the changed letters are replaced in place.
     */
    public static CharSequence lowerUiText(CharSequence text) {
        if (text == null || text.length() == 0 || !ENABLED) {
            return text;
        }
        final String src = text.toString();
        final String lower = lowerServerText(src);
        if (lower == null || lower.equals(src) || lower.length() != src.length()) {
            return text;
        }
        if (!(text instanceof android.text.Spanned)) {
            return text instanceof String ? lower : (CharSequence) lower;
        }
        final android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(text);
        for (int i = 0; i < src.length(); i++) {
            if (src.charAt(i) != lower.charAt(i)) {
                sb.replace(i, i + 1, String.valueOf(lower.charAt(i)));
            }
        }
        return sb;
    }

    /** Phase 8 #3d: true when either the built-in lowercase UI setting or a lowercase langpack is active. */
    public static boolean isLowercaseActive() {
        if (!ENABLED) return false;
        if (org.telegram.ui.iosgram.IosgramConfig.getLowercaseMode() > 0) {
            return true;
        }
        try {
            final LocaleController lc = LocaleController.getInstance();
            final String extMode = lc != null ? lc.getExternalIosLowercaseMode() : null;
            return "all".equals(extMode) || "first".equals(extMode);
        } catch (Throwable ignore) {
            return false;
        }
    }

    /** iOS Common.Edit в навбаре списка чатов: «Изм.» / "Edit". */
    public static String editShort() {
        return ios("Common.Edit", R.string.Edit);
    }
}
