package org.telegram.ui.iosgram;

import android.text.TextUtils;
import android.util.LruCache;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramLyrics {
    private static final Pattern OFFSET = null;
    public static final int SOURCE_FILE = 1;
    public static final int SOURCE_LRCLIB = 2;
    public static final int SOURCE_NONE = 0;
    private static final Pattern TAG = null;
    private static final Pattern TIME = null;
    private static final LruCache<String, Result> cache = null;

    public interface Callback {
        void onLyrics(Result r1);
    }

    public static class Line {
        public final String text;
        public final long timeMs;

        Line(long r1, String r3) {
            this.timeMs = r1;
            this.text = r3;
        }
    }

    public static class Result {
        public boolean instrumental;
        public final ArrayList<Line> lines;
        public int source;
        public boolean synced;

        public Result() {
            this.lines = new ArrayList();
        }

        public boolean isEmpty() {
            if (this.lines.isEmpty() == true) goto L5;
            return false;
        L5:
            if (this.instrumental == true) goto L10;
            return true;
        L10:
            return false;
        }

        public int indexAt(long r7) {
            int r1 = -1;
            if (this.synced == true) goto L5;
            return -1;
        L5:
            int r0 = this.lines.size() - 1;
            int r2 = 0;
        L6:
            if (r2 > r0) goto L11;
            int r3 = (r2 + r0) >>> 1;
            if (this.lines.get(r3).timeMs <= r7) goto L9;
            r0 = r3 - 1;
            goto L6
        L9:
            r2 = r3 + 1;
            r1 = r3;
            goto L6
        L11:
            return r1;
        }
    }

    private IosgramLyrics() {
    }

    static {
        cache = new LruCache(40);
        TIME = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");
        OFFSET = Pattern.compile("\\[offset:\\s*([+-]?\\d+)\\s*]", 2);
        TAG = Pattern.compile("^\\[[a-zA-Z]+:.*]$");
    }

    public static Result parse(String r24, int r25) {
        Result r1 = new Result();
        r1.source = r25;
        if (TextUtils.isEmpty(r24) == true) goto L65;
        Matcher r2 = OFFSET.matcher(r24);
        if (r2.find() == true) goto L67;
    L8:
        long r3 = 0;
    L9:
        String[] r0 = r24.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        ArrayList r7 = new ArrayList();
        ArrayList r8 = new ArrayList();
        int r9 = r0.length;
        int r11 = 0;
    L10:
        int r12 = 3;
        if (r11 >= r9) goto L39;
        String r13 = r0[r11].trim();
        Matcher r14 = TIME.matcher(r13);
        ArrayList r15 = new ArrayList();
        int r10 = 0;
    L14:
        if (r14.find() == false) goto L29;
        if (r14.start() != r10) goto L29;
        long r4 = Long.parseLong(r14.group(1));
        long r17 = Long.parseLong(r14.group(2));
        if (r14.group(r12) == null) goto L26;
        String r19 = r14.group(r12);
        long r20 = Long.parseLong(r19);
        if (r19.length() != 1) goto L24;
        long r22 = 100;
    L22:
        r20 = r20 * r22;
    L27:
        r15.add(Long.valueOf(((r4 * 60000) + (r17 * 1000)) + r20));
        r10 = r14.end();
        r12 = 3;
        goto L14
    L24:
        if (r19.length() != 2) goto L27;
        r22 = 10;
        goto L22
    L26:
        r20 = 0;
    L29:
        if (r15.isEmpty() == true) goto L35;
        String r5 = r13.substring(r10).trim();
        Iterator r6 = r15.iterator();
    L32:
        if (r6.hasNext() == false) goto L37;
        r7.add(new Line(Math.max(0, ((Long) r6.next()).longValue() - r3), r5));
    L37:
        r11 = r11 + 1;
        goto L10
    L35:
        if (TAG.matcher(r13).matches() == true) goto L37;
        r8.add(new Line(-1, r13));
        goto L37
    L39:
        if (r7.size() < 3) goto L51;
        Collections.sort(r7, new IosgramLyrics$$ExternalSyntheticLambda2());
        r1.synced = true;
        Iterator r16 = r7.iterator();
    L42:
        if (r16.hasNext() == false) goto L65;
        Line r18 = (Line) r16.next();
        if (r1.lines.isEmpty() == false) goto L47;
        if (r18.text.isEmpty() == true) goto L42;
    L47:
        ArrayList<Line> r21 = r1.lines;
        if (r18.text.isEmpty() == false) goto L50;
        r18 = new Line(r18.timeMs, "♪");
    L50:
        r21.add(r18);
        goto L42
    L51:
        Iterator r23 = r8.iterator();
    L52:
        boolean r26 = true;
    L54:
        if (r23.hasNext() == false) goto L61;
        Line r27 = (Line) r23.next();
        if (r27.text.isEmpty() == true) goto L57;
        r1.lines.add(r27);
        r26 = false;
        goto L54
    L57:
        if (r26 == true) goto L52;
        r1.lines.add(r27);
    L61:
        if (r1.lines.isEmpty() == true) goto L65;
        if (r1.lines.get(r1.lines.size() - 1).text.isEmpty() == false) goto L65;
        r1.lines.remove(r1.lines.size() - 1);
        goto L61
    L67:
        r3 = Long.parseLong(r2.group(1));     // Catch: Exception -> L66
    L65:
        return r1;
    }

    static /* synthetic */ int lambda$parse$0(Line r2, Line r3) {
        return Long.compare(r2.timeMs, r3.timeMs);
    }

    public static void load(final String r7, final String r8, final String r9, final String r10, final int r11, String r12, final Callback r13) {
        LruCache<String, Result> r0 = cache;
        Result r1 = r0.get(r7);
        if (r1 == null) goto L7;
        r13.onLyrics(r1);
        return;
    L7:
        if (TextUtils.isEmpty(r12) == true) goto L13;
        Result r14 = parse(r12, 1);
        if (r14.isEmpty() == true) goto L13;
        r0.put(r7, r14);
        r13.onLyrics(r14);
        return;
    L13:
        if (TextUtils.isEmpty(r8) == false) goto L16;
        r13.onLyrics(new Result());
        return;
    L16:
        Utilities.globalQueue.postRunnable(new IosgramLyrics$$ExternalSyntheticLambda0(r8, r9, r10, r11, r7, r13));
    }

    static /* synthetic */ void lambda$load$2(String r0, String r1, String r2, int r3, String r4, final Callback r5) {
        Result r6 = fetch(r0, r1, r2, r3);     // Catch: Throwable -> L4
    L6:
        if (r6 == null) goto L8;
        final Result r7 = r6;
    L9:
        if (r6 != null) goto L11;
    L15:
        AndroidUtilities.runOnUIThread(new IosgramLyrics$$ExternalSyntheticLambda1(r5, r7));
        return;
    L11:
        if (r6.isEmpty() == true) goto L13;
    L14:
        cache.put(r4, r7);
        goto L15
    L13:
        if (r6.instrumental == false) goto L15;
    L8:
        r7 = new Result();
    L4:
        th = move-exception;
        FileLog.e(th);
        r6 = null;
        goto L6
    }

    static /* synthetic */ void lambda$load$1(Callback r0, Result r1) {
        r0.onLyrics(r1);
    }

    private static Result fetch(String r11, String r12, String r13, int r14) throws Exception {
        String r15 = cleanTitle(r11);
        if (TextUtils.isEmpty(r12) == true) goto L15;
        StringBuilder r0 = new StringBuilder("https://lrclib.net/api/get?track_name=");
        r0.append(enc(r15));
        r0.append("&artist_name=");
        r0.append(enc(r12));
        if (TextUtils.isEmpty(r13) == true) goto L7;
        r0.append("&album_name=");
        r0.append(enc(r13));
    L7:
        if (r14 <= 0) goto L9;
        r0.append("&duration=");
        r0.append(r14);
    L9:
        String r16 = get(r0.toString());
        if (r16 == null) goto L15;
        Result r17 = fromJson(new JSONObject(r16));
        if (r17 == null) goto L15;
        return r17;
    L15:
        if (TextUtils.isEmpty(r12) == false) goto L17;
        String r18 = r15;
    L18:
        String r19 = get("https://lrclib.net/api/search?q=" + enc(r18));
        if (r19 == null) goto L21;
        JSONArray r1 = new JSONArray(r19);
        JSONObject r2 = null;
        int r3 = Integer.MIN_VALUE;
        int r4 = 0;
    L24:
        if (r4 >= r1.length()) goto L50;
        if (r4 >= 20) goto L50;
        JSONObject r5 = r1.getJSONObject(r4);
        double r9 = r5.optDouble("duration", 0.0d);
        if (r14 > 0) goto L30;
    L34:
        int r6 = 0;
    L36:
        if (TextUtils.isEmpty(r5.optString("syncedLyrics", "")) == true) goto L41;
        if ("null".equals(r5.optString("syncedLyrics")) == true) goto L41;
        r6 = r6 + 100;
    L41:
        if (r5.optString("trackName", "").equalsIgnoreCase(r15) == false) goto L43;
        r6 = r6 + 30;
    L43:
        if (r12 != null) goto L45;
    L47:
        if (r6 <= r3) goto L49;
        r2 = r5;
        r3 = r6;
    L49:
        r4 = r4 + 1;
        goto L24
    L45:
        if (r5.optString("artistName", "").toLowerCase(Locale.ROOT).contains(r12.toLowerCase(Locale.ROOT)) == false) goto L47;
        r6 = r6 + 30;
        goto L47
    L30:
        if (r9 <= 0.0d) goto L34;
        double r7 = Math.abs(r9 - ((double) r14));
        if (r7 > 8.0d) goto L49;
        r6 = 0 - ((int) (r7 * 10.0d));
    L50:
        if (r2 == null) goto L68;
        Result r110 = fromJson(r2);
        if (r110 == null) goto L68;
        return r110;
    L68:
        if (TextUtils.isEmpty(r12) == true) goto L66;
        if (TextUtils.isEmpty(r15) == true) goto L66;
        String r111 = get("https://api.lyrics.ovh/v1/" + enc(r12) + "/" + enc(r15));     // Catch: Throwable -> L67
        if (TextUtils.isEmpty(r111) == true) goto L66;
        String r112 = new JSONObject(r111).optString("lyrics", "");     // Catch: Throwable -> L67
        if (TextUtils.isEmpty(r112) == true) goto L66;
        Result r113 = parse(r112, 2);     // Catch: Throwable -> L67
        if (r113.isEmpty() == true) goto L66;
        return r113;
    L66:
        return new Result();
    L21:
        return new Result();
    L17:
        r18 = r12 + " " + r15;
        goto L18
    }

    private static Result fromJson(JSONObject r6) {
        if (r6.optBoolean("instrumental", false) == false) goto L7;
        Result r7 = new Result();
        r7.instrumental = true;
        r7.source = 2;
        return r7;
    L7:
        if (r6.isNull("syncedLyrics") == false) goto L9;
        String r2 = null;
    L11:
        if (TextUtils.isEmpty(r2) == true) goto L16;
        Result r3 = parse(r2, 2);
        if (r3.isEmpty() == true) goto L16;
        return r3;
    L16:
        if (r6.isNull("plainLyrics") == false) goto L18;
        String r4 = null;
    L20:
        if (TextUtils.isEmpty(r4) == true) goto L37;
        Result r5 = parse(r4, 2);
        if (r5.isEmpty() == true) goto L37;
        return r5;
    L37:
        String r8 = r6.optString("artistName", "");     // Catch: Throwable -> L36
        String r9 = r6.optString("trackName", "");     // Catch: Throwable -> L36
        if (TextUtils.isEmpty(r8) == true) goto L35;
        if (TextUtils.isEmpty(r9) == true) goto L35;
        String r10 = get("https://api.lyrics.ovh/v1/" + enc(r8) + "/" + enc(cleanTitle(r9)));     // Catch: Throwable -> L36
        if (TextUtils.isEmpty(r10) == true) goto L35;
        String r11 = new JSONObject(r10).optString("lyrics", "");     // Catch: Throwable -> L36
        if (TextUtils.isEmpty(r11) == true) goto L35;
        Result r12 = parse(r11, 2);     // Catch: Throwable -> L36
        if (r12.isEmpty() == true) goto L35;
        return r12;
    L35:
        return null;
    L18:
        r4 = r6.optString("plainLyrics", null);
        goto L20
    L9:
        r2 = r6.optString("syncedLyrics", null);
        goto L11
    }

    static String cleanTitle(String r3) {
        String r0 = r3.replaceAll("(?i)\\s*[(\\[](official|lyrics?|audio|video|hd|hq|remaster|explicit|clean|prod\\.?)[^)\\]]*[)\\]]", "").replaceAll("\\s*\\.(mp3|m4a|flac|ogg|wav|opus)$", "");
        if (r0.trim().isEmpty() == false) goto L7;
        return r3.trim();
    L7:
        return r0.trim();
    }

    private static String enc(String r1) throws Exception {
        return URLEncoder.encode(r1, "UTF-8");
    }

    private static String get(String r5) throws Exception {
        HttpURLConnection r2 = null;
        HttpURLConnection r6 = IosgramHttp.open(r5, 8000, 10000);     // Catch: Throwable -> L31
        r6.setRequestProperty("User-Agent", "iOSgram/1.0 (Android; lyrics)");     // Catch: Throwable -> L29
        r6.setRequestProperty("Accept", "application/json");     // Catch: Throwable -> L29
        if (r6.getResponseCode() == 200) goto L10;
        if (r6 == null) goto L9;
        r6.disconnect();
    L9:
        return null;
    L10:
        InputStream r0 = r6.getInputStream();     // Catch: Throwable -> L29
        ByteArrayOutputStream r1 = new ByteArrayOutputStream();     // Catch: Throwable -> L22
        byte[] r3 = new byte[8192];     // Catch: Throwable -> L22
    L12:
        int r4 = r0.read(r3);     // Catch: Throwable -> L22
        if (r4 <= 0) goto L16;
        r1.write(r3, 0, r4);     // Catch: Throwable -> L22
        if (r1.size() <= 2000000) goto L12;
    L16:
        String r7 = r1.toString("UTF-8");     // Catch: Throwable -> L22
        if (r0 == null) goto L19;
        r0.close();     // Catch: Throwable -> L29
    L19:
        if (r6 == null) goto L21;
        r6.disconnect();
    L21:
        return r7;
    L22:
        th = move-exception;
        if (r0 != null) goto L40;
    L28:
        throw th;     // Catch: Throwable -> L29
    L40:
        r0.close();     // Catch: Throwable -> L26
    L26:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L29
    L29:
        th = th;
        r2 = r6;
    L32:
        if (r2 == null) goto L34;
        r2.disconnect();
    L34:
        throw th;
    L31:
        th = th;
        goto L32
    }
}
