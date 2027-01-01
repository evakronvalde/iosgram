package org.telegram.ui.iosgram;

import android.text.TextUtils;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import org.telegram.tlgen.*;

/**
 * Resolves E.164 phone numbers to ISO-3166-1 alpha-2 country, localized name and flag emoji
 * for the context menu shown on holding a phone number row or link.
 */
public final class IosgramPhoneCountry {

    private static final class Entry {
        final String prefix;
        final String iso2;
        final String englishName;

        Entry(String prefix, String iso2, String englishName) {
            this.prefix = prefix;
            this.iso2 = iso2;
            this.englishName = englishName;
        }
    }

    private static volatile ArrayList<Entry> entries;

    private static final HashSet<String> CANADA_AREA_CODES = new HashSet<>(Arrays.asList(
        "204", "226", "236", "249", "250", "263", "289", "306", "343", "354", "365", "367", "368",
        "382", "387", "403", "416", "418", "428", "431", "437", "438", "450", "468", "474", "506",
        "514", "519", "548", "579", "581", "584", "587", "604", "613", "639", "647", "672", "683",
        "705", "709", "742", "753", "778", "780", "782", "807", "819", "825", "867", "873", "879",
        "902", "905"
    ));

    private IosgramPhoneCountry() {
    }

    private static ArrayList<Entry> ensureLoaded() {
        ArrayList<Entry> list = entries;
        if (list != null) return list;
        synchronized (IosgramPhoneCountry.class) {
            if (entries != null) return entries;
            final ArrayList<Entry> loaded = new ArrayList<>(260);
            try (BufferedReader br = new BufferedReader(new InputStreamReader(
                ApplicationLoader.applicationContext.getAssets().open("countries.txt"), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) continue;
                    final String[] parts = line.split(";");
                    if (parts.length >= 3) {
                        loaded.add(new Entry(parts[0].trim(), parts[1].trim().toUpperCase(Locale.ROOT), parts[2].trim()));
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            loaded.sort((a, b) -> Integer.compare(b.prefix.length(), a.prefix.length()));
            entries = loaded;
            return loaded;
        }
    }

    public static String digitsOnly(String phone) {
        if (TextUtils.isEmpty(phone)) return "";
        final StringBuilder sb = new StringBuilder(phone.length());
        for (int i = 0; i < phone.length(); i++) {
            final char c = phone.charAt(i);
            if (c >= '0' && c <= '9') sb.append(c);
        }
        return sb.toString();
    }

    /** Returns ISO-3166-1 alpha-2 code (e.g. "RU", "KZ", "DE", "US") or null if unknown / anonymous 888. */
    public static String iso2ForPhone(String rawPhone) {
        final String d = digitsOnly(rawPhone);
        if (d.isEmpty() || d.startsWith("888") || d.startsWith("999")) return null;

        // Shared +7 zone: Kazakhstan (+7 6xx, +7 7xx, +7 336 Baikonur), Abkhazia (+7 840, +7 940), else Russia
        if (d.startsWith("7")) {
            if (d.startsWith("76") || d.startsWith("77") || d.startsWith("7336")) {
                return "KZ";
            }
            if (d.startsWith("7840") || d.startsWith("7940")) {
                return "GE";
            }
            return "RU";
        }

        // Shared +44 Crown Dependencies vs UK
        if (d.startsWith("44")) {
            if (d.startsWith("441481")) return "GG";
            if (d.startsWith("441534")) return "JE";
            if (d.startsWith("441624")) return "IM";
            return "GB";
        }

        final ArrayList<Entry> list = ensureLoaded();
        for (Entry e : list) {
            if (e.prefix.length() >= 2 && d.startsWith(e.prefix)) {
                return e.iso2;
            }
        }

        if (d.startsWith("1")) {
            if (d.length() >= 4 && CANADA_AREA_CODES.contains(d.substring(1, 4))) {
                return "CA";
            }
            return "US";
        }

        for (Entry e : list) {
            if (d.startsWith(e.prefix)) {
                return e.iso2;
            }
        }
        return null;
    }

    public static String flagEmoji(String iso2) {
        if (iso2 == null || iso2.length() != 2) return "";
        final char c0 = Character.toUpperCase(iso2.charAt(0));
        final char c1 = Character.toUpperCase(iso2.charAt(1));
        if (c0 < 'A' || c0 > 'Z' || c1 < 'A' || c1 > 'Z') return "";
        return new StringBuilder(4)
            .appendCodePoint(0x1F1E6 + (c0 - 'A'))
            .appendCodePoint(0x1F1E6 + (c1 - 'A'))
            .toString();
    }

    public static String countryDisplayName(String iso2) {
        if (TextUtils.isEmpty(iso2)) return null;
        final boolean ru = IosgramConfig.isRussian();
        if ("RU".equals(iso2)) return ru ? "Россия" : "Russia";
        if ("KZ".equals(iso2)) return ru ? "Казахстан" : "Kazakhstan";
        if ("BY".equals(iso2)) return ru ? "Беларусь" : "Belarus";
        if ("UA".equals(iso2)) return ru ? "Украина" : "Ukraine";
        if ("US".equals(iso2)) return ru ? "США" : "United States";
        if ("GB".equals(iso2)) return ru ? "Великобритания" : "United Kingdom";
        if ("AE".equals(iso2)) return ru ? "ОАЭ" : "United Arab Emirates";
        try {
            final Locale target = ru ? new Locale("ru") : Locale.ENGLISH;
            final String name = new Locale("", iso2).getDisplayCountry(target);
            if (!TextUtils.isEmpty(name) && !name.equalsIgnoreCase(iso2)) {
                return name;
            }
        } catch (Throwable ignore) {
        }
        for (Entry e : ensureLoaded()) {
            if (iso2.equals(e.iso2)) return e.englishName;
        }
        return iso2;
    }

    /** Formats context-menu header line, e.g. "🇷🇺 Россия" / "🇷🇺 Russia", or null if hidden/anonymous. */
    public static String subtitleForPhone(String rawPhone) {
        final String iso2 = iso2ForPhone(rawPhone);
        if (iso2 == null) return null;
        final String name = countryDisplayName(iso2);
        if (TextUtils.isEmpty(name)) return null;
        final String flag = flagEmoji(iso2);
        return IosgramConfig.t("Страна: ", "Country: ") + (TextUtils.isEmpty(flag) ? name : (flag + " " + name));
    }

    /** Best-effort ISO-2 country for the current logged-in user (phone prefix -> system locale fallback). */
    public static String currentUserIso2() {
        try {
            final TLGen_User self = UserConfig.getInstance(UserConfig.selectedAccount).getCurrentUser();
            if (self != null && !TextUtils.isEmpty(self.phone)) {
                final String iso = iso2ForPhone(self.phone);
                if (iso != null) return iso;
            }
        } catch (Throwable ignore) {
        }
        try {
            final String country = Locale.getDefault().getCountry();
            if (!TextUtils.isEmpty(country) && country.length() == 2) {
                return country.toUpperCase(Locale.ROOT);
            }
        } catch (Throwable ignore) {
        }
        return IosgramConfig.isRussian() ? "RU" : "US";
    }
}
