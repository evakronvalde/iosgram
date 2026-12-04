package org.telegram.ui.iosgram;

import android.text.TextUtils;
import j$.util.List;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramPhoneCountry {
    private static final HashSet<String> CANADA_AREA_CODES = null;
    private static volatile ArrayList<Entry> entries;

    private static final class Entry {
        final String englishName;
        final String iso2;
        final String prefix;

        Entry(String r1, String r2, String r3) {
            this.prefix = r1;
            this.iso2 = r2;
            this.englishName = r3;
        }
    }

    static {
        CANADA_AREA_CODES = new HashSet(Arrays.asList(new String[]{"204", "226", "236", "249", "250", "263", "289", "306", "343", "354", "365", "367", "368", "382", "387", "403", "416", "418", "428", "431", "437", "438", "450", "468", "474", "506", "514", "519", "548", "579", "581", "584", "587", "604", "613", "639", "647", "672", "683", "705", "709", "742", "753", "778", "780", "782", "807", "819", "825", "867", "873", "879", "902", "905"}));
    }

    private IosgramPhoneCountry() {
    }

    private static ArrayList<Entry> ensureLoaded() {
        ArrayList<Entry> r0 = entries;
        if (r0 == null) goto L6;
        return r0;
    L6:
        monitor-enter(IosgramPhoneCountry.class);
    L37:
        th = move-exception;
        throw th;
    L8:
        if (entries == null) goto L12;
        ArrayList<Entry> r1 = entries;     // Catch: Throwable -> L37
        monitor-exit(IosgramPhoneCountry.class);     // Catch: Throwable -> L37
        return r1;
    L12:
        ArrayList<Entry> r2 = new ArrayList(260);     // Catch: Throwable -> L37
        BufferedReader r3 = new BufferedReader(new InputStreamReader(ApplicationLoader.applicationContext.getAssets().open("countries.txt"), StandardCharsets.UTF_8));     // Catch: Throwable -> L30
    L39:
        String r4 = r3.readLine();     // Catch: Throwable -> L24
        if (r4 == null) goto L22;
        String r5 = r4.trim();     // Catch: Throwable -> L24
        if (r5.isEmpty() == true) goto L39;
        String[] r6 = r5.split(";");     // Catch: Throwable -> L24
        if (r6.length < 3) goto L39;
        r2.add(new Entry(r6[0].trim(), r6[1].trim().toUpperCase(Locale.ROOT), r6[2].trim()));     // Catch: Throwable -> L24
    L22:
        r3.close();     // Catch: Throwable -> L30
    L32:
        List.-EL.sort(r2, new IosgramPhoneCountry$$ExternalSyntheticLambda0());     // Catch: Throwable -> L37
        entries = r2;     // Catch: Throwable -> L37
        monitor-exit(IosgramPhoneCountry.class);     // Catch: Throwable -> L37
        return r2;
    L24:
        th = move-exception;
        r3.close();     // Catch: Throwable -> L27
    L29:
        throw th;     // Catch: Throwable -> L30
    L27:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L30
    L30:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L37
        goto L32
    }

    static /* synthetic */ int lambda$ensureLoaded$0(Entry r0, Entry r1) {
        return Integer.compare(r1.prefix.length(), r0.prefix.length());
    }

    public static String digitsOnly(String r4) {
        if (TextUtils.isEmpty(r4) == false) goto L6;
        return "";
    L6:
        StringBuilder r0 = new StringBuilder(r4.length());
        int r1 = 0;
    L8:
        if (r1 >= r4.length()) goto L16;
        char r2 = r4.charAt(r1);
        if (r2 < '0') goto L14;
        if (r2 > '9') goto L14;
        r0.append(r2);
    L14:
        r1 = r1 + 1;
        goto L8
    L16:
        return r0.toString();
    }

    public static String iso2ForPhone(String r6) {
        String r7 = digitsOnly(r6);
        if (r7.isEmpty() == false) goto L5;
    L68:
        return null;
    L5:
        if (r7.startsWith("888") == true) goto L68;
        if (r7.startsWith("999") == true) goto L68;
        if (r7.startsWith("7") == false) goto L27;
        if (r7.startsWith("76") == false) goto L13;
        return "KZ";
    L13:
        if (r7.startsWith("77") == false) goto L15;
        return "KZ";
    L15:
        if (r7.startsWith("7336") == false) goto L17;
        return "KZ";
    L17:
        if (r7.startsWith("7840") == false) goto L19;
        return "GE";
    L19:
        if (r7.startsWith("7940") == true) goto L78;
        return "RU";
    L78:
        return "GE";
    L27:
        if (r7.startsWith("44") == true) goto L29;
        ArrayList<Entry> r0 = ensureLoaded();
        Iterator<Entry> r2 = r0.iterator();
    L44:
        if (r2.hasNext() == false) goto L52;
        Entry r3 = r2.next();
        if (r3.prefix.length() < 2) goto L44;
        if (r7.startsWith(r3.prefix) == false) goto L44;
        return r3.iso2;
    L52:
        if (r7.startsWith("1") == true) goto L54;
        Iterator<Entry> r1 = r0.iterator();
    L63:
        if (r1.hasNext() == false) goto L68;
        Entry r4 = r1.next();
        if (r7.startsWith(r4.prefix) == false) goto L63;
        return r4.iso2;
    L54:
        if (r7.length() >= 4) goto L56;
        return "US";
    L56:
        if (CANADA_AREA_CODES.contains(r7.substring(1, 4)) == false) goto L81;
        return "CA";
    L81:
        return "US";
    L29:
        if (r7.startsWith("441481") == false) goto L33;
        return "GG";
    L33:
        if (r7.startsWith("441534") == false) goto L37;
        return "JE";
    L37:
        if (r7.startsWith("441624") == false) goto L40;
        return "IM";
    L40:
        return "GB";
    }

    public static String flagEmoji(String r4) {
        if (r4 != null) goto L5;
    L14:
        return "";
    L5:
        if (r4.length() != 2) goto L14;
        char r1 = Character.toUpperCase(r4.charAt(0));
        char r5 = Character.toUpperCase(r4.charAt(1));
        if (r1 < 'A') goto L14;
        if (r1 > 'Z') goto L14;
        if (r5 < 'A') goto L14;
        if (r5 > 'Z') goto L14;
        return new StringBuilder(4).appendCodePoint(r1 - 3675).appendCodePoint(r5 - 3675).toString();
    }

    public static String countryDisplayName(String r3) {
        if (TextUtils.isEmpty(r3) == false) goto L6;
        return null;
    L6:
        boolean r0 = IosgramConfig.isRussian();
        if ("RU".equals(r3) == false) goto L14;
        if (r0 == false) goto L11;
        return "Россия";
    L11:
        return "Russia";
    L14:
        if ("KZ".equals(r3) == false) goto L21;
        if (r0 == false) goto L18;
        return "Казахстан";
    L18:
        return "Kazakhstan";
    L21:
        if ("BY".equals(r3) == false) goto L28;
        if (r0 == false) goto L25;
        return "Беларусь";
    L25:
        return "Belarus";
    L28:
        if ("UA".equals(r3) == false) goto L35;
        if (r0 == false) goto L32;
        return "Украина";
    L32:
        return "Ukraine";
    L35:
        if ("US".equals(r3) == false) goto L42;
        if (r0 == false) goto L39;
        return "США";
    L39:
        return "United States";
    L42:
        if ("GB".equals(r3) == false) goto L49;
        if (r0 == false) goto L46;
        return "Великобритания";
    L46:
        return "United Kingdom";
    L49:
        if ("AE".equals(r3) == false) goto L71;
        if (r0 == false) goto L53;
        return "ОАЭ";
    L53:
        return "United Arab Emirates";
    L71:
        if (r0 == false) goto L57;
        Locale r1 = new Locale("ru");     // Catch: Throwable -> L70
    L58:
        String r2 = new Locale("", r3).getDisplayCountry(r1);     // Catch: Throwable -> L70
        if (TextUtils.isEmpty(r2) == true) goto L63;
        if (r2.equalsIgnoreCase(r3) == true) goto L63;
        return r2;
    L57:
        r1 = Locale.ENGLISH;     // Catch: Throwable -> L70
    L63:
        Iterator<Entry> r4 = ensureLoaded().iterator();
    L65:
        if (r4.hasNext() == false) goto L76;
        Entry r5 = r4.next();
        if (r3.equals(r5.iso2) == false) goto L65;
        return r5.englishName;
    L76:
        return r3;
    }

    public static String subtitleForPhone(String r3) {
        String r4 = iso2ForPhone(r3);
        if (r4 != null) goto L5;
        return null;
    L5:
        String r1 = countryDisplayName(r4);
        if (TextUtils.isEmpty(r1) == false) goto L8;
        return null;
    L8:
        String r5 = flagEmoji(r4);
        if (TextUtils.isEmpty(r5) == true) goto L12;
        r1 = r5 + " " + r1;
    L12:
        return IosgramConfig.t("Страна: ", "Country: ") + r1;
    }

    public static String currentUserIso2() {
        TLRPC.User r0 = UserConfig.getInstance(UserConfig.selectedAccount).getCurrentUser();     // Catch: Throwable -> L20
        if (r0 == null) goto L22;
        if (TextUtils.isEmpty(r0.phone) == true) goto L22;
        String r1 = iso2ForPhone(r0.phone);     // Catch: Throwable -> L20
        if (r1 == null) goto L22;
        return r1;
    L22:
        String r2 = Locale.getDefault().getCountry();     // Catch: Throwable -> L21
        if (TextUtils.isEmpty(r2) == true) goto L16;
        if (r2.length() != 2) goto L16;
        return r2.toUpperCase(Locale.ROOT);
    L16:
        if (IosgramConfig.isRussian() == false) goto L18;
        return "RU";
    L18:
        return "US";
    }
}
