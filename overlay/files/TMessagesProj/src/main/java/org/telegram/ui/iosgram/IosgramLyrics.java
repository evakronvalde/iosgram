package org.telegram.ui.iosgram;

import android.text.TextUtils;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * F4.1 lyrics: first the tags of the file (ID3 USLT / MP4 ©lyr, may be LRC), otherwise LRCLIB (lrclib.net, open
 * database, synced lyrics when available). Requested only when the user opens the lyrics view.
 */
public final class IosgramLyrics {

    private IosgramLyrics() {
    }

    public static final int SOURCE_NONE = 0, SOURCE_FILE = 1, SOURCE_LRCLIB = 2;

    public static class Line {
        public final long timeMs; // -1 for unsynced lyrics
        public final String text;

        Line(long timeMs, String text) {
            this.timeMs = timeMs;
            this.text = text;
        }
    }

    public static class Result {
        public final ArrayList<Line> lines = new ArrayList<>();
        public boolean synced;
        public boolean instrumental;
        public int source;

        public boolean isEmpty() {
            return lines.isEmpty() && !instrumental;
        }

        /** Index of the line that is sung at {@code ms}, or -1. */
        public int indexAt(long ms) {
            if (!synced) return -1;
            int lo = 0, hi = lines.size() - 1, ans = -1;
            while (lo <= hi) {
                final int mid = (lo + hi) >>> 1;
                if (lines.get(mid).timeMs <= ms) {
                    ans = mid;
                    lo = mid + 1;
                } else {
                    hi = mid - 1;
                }
            }
            return ans;
        }
    }

    private static final LruCache<String, Result> cache = new LruCache<>(40);

    private static final Pattern TIME = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");
    private static final Pattern OFFSET = Pattern.compile("\\[offset:\\s*([+-]?\\d+)\\s*]", Pattern.CASE_INSENSITIVE);
    private static final Pattern TAG = Pattern.compile("^\\[[a-zA-Z]+:.*]$");

    /** Parses LRC (synced) or plain text. */
    public static Result parse(String raw, int source) {
        final Result r = new Result();
        r.source = source;
        if (TextUtils.isEmpty(raw)) return r;
        long offset = 0;
        final Matcher om = OFFSET.matcher(raw);
        if (om.find()) {
            try {
                offset = Long.parseLong(om.group(1));
            } catch (Exception ignore) {
            }
        }
        final String[] rows = raw.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        final ArrayList<Line> timed = new ArrayList<>();
        final ArrayList<Line> plain = new ArrayList<>();
        for (String row : rows) {
            final String trimmed = row.trim();
            final Matcher m = TIME.matcher(trimmed);
            int end = 0;
            final ArrayList<Long> times = new ArrayList<>();
            while (m.find() && m.start() == end) {
                final long min = Long.parseLong(m.group(1));
                final long sec = Long.parseLong(m.group(2));
                long frac = 0;
                if (m.group(3) != null) {
                    final String f = m.group(3);
                    frac = Long.parseLong(f);
                    if (f.length() == 1) frac *= 100;
                    else if (f.length() == 2) frac *= 10;
                }
                times.add(min * 60000 + sec * 1000 + frac);
                end = m.end();
            }
            if (!times.isEmpty()) {
                final String text = trimmed.substring(end).trim();
                for (long t : times) {
                    timed.add(new Line(Math.max(0, t - offset), text));
                }
            } else if (!TAG.matcher(trimmed).matches()) {
                plain.add(new Line(-1, trimmed));
            }
        }
        if (timed.size() >= 3) {
            Collections.sort(timed, (a, b) -> Long.compare(a.timeMs, b.timeMs));
            r.synced = true;
            // drop leading empty lines, keep inner empty ones as pauses («♪»)
            for (Line l : timed) {
                if (r.lines.isEmpty() && l.text.isEmpty()) continue;
                r.lines.add(l.text.isEmpty() ? new Line(l.timeMs, "♪") : l);
            }
        } else {
            // trim empty lines at both ends, collapse runs of empty lines
            boolean lastEmpty = true;
            for (Line l : plain) {
                if (l.text.isEmpty()) {
                    if (!lastEmpty) r.lines.add(l);
                    lastEmpty = true;
                } else {
                    r.lines.add(l);
                    lastEmpty = false;
                }
            }
            while (!r.lines.isEmpty() && r.lines.get(r.lines.size() - 1).text.isEmpty()) {
                r.lines.remove(r.lines.size() - 1);
            }
        }
        return r;
    }

    public interface Callback {
        void onLyrics(Result result);
    }

    /**
     * @param fileLyrics lyrics from the file tags (may be null)
     */
    public static void load(String key, String title, String artist, String album, int durationSec, String fileLyrics, Callback callback) {
        final Result cached = cache.get(key);
        if (cached != null) {
            callback.onLyrics(cached);
            return;
        }
        if (!TextUtils.isEmpty(fileLyrics)) {
            final Result r = parse(fileLyrics, SOURCE_FILE);
            if (!r.isEmpty()) {
                cache.put(key, r);
                callback.onLyrics(r);
                return;
            }
        }
        if (TextUtils.isEmpty(title)) {
            callback.onLyrics(new Result());
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            Result r = null;
            try {
                r = fetch(title, artist, album, durationSec);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            final Result res = r != null ? r : new Result();
            if (r != null && (!r.isEmpty() || r.instrumental)) {
                cache.put(key, res);
            }
            AndroidUtilities.runOnUIThread(() -> callback.onLyrics(res));
        });
    }

    private static Result fetch(String title, String artist, String album, int durationSec) throws Exception {
        final String cleanArtist = cleanArtist(artist);
        final String cleanTitle = cleanTitle(title);
        if (!TextUtils.isEmpty(cleanArtist)) {
            final StringBuilder url = new StringBuilder("https://lrclib.net/api/get?track_name=").append(enc(cleanTitle))
                .append("&artist_name=").append(enc(cleanArtist));
            if (!TextUtils.isEmpty(album)) url.append("&album_name=").append(enc(album));
            if (durationSec > 1) url.append("&duration=").append(durationSec);
            final String body = get(url.toString());
            if (body != null) {
                final Result r = fromJson(new JSONObject(body), false);
                if (r != null) return r;
            }
        }
        // search: prefer synced lyrics with the closest duration; fall back to title+artist match if video cut differs in length
        final String q = TextUtils.isEmpty(cleanArtist) ? cleanTitle : (cleanArtist + " " + cleanTitle);
        final String body = get("https://lrclib.net/api/search?q=" + enc(q));
        if (body == null) return new Result();
        final JSONArray arr = new JSONArray(body);
        JSONObject best = null;
        int bestScore = Integer.MIN_VALUE;
        JSONObject looseBest = null;
        int looseScore = Integer.MIN_VALUE;
        double looseBestDiff = Double.MAX_VALUE;
        final String normTitle = cleanTitle.toLowerCase(Locale.ROOT).trim();
        final String normArtist = cleanArtist.toLowerCase(Locale.ROOT).trim();
        for (int i = 0; i < arr.length() && i < 20; i++) {
            final JSONObject o = arr.getJSONObject(i);
            final String tn = o.optString("trackName", "").trim();
            final String an = o.optString("artistName", "").trim();
            final String tnLow = tn.toLowerCase(Locale.ROOT);
            final String anLow = an.toLowerCase(Locale.ROOT);
            final boolean titleEq = tnLow.equals(normTitle) || cleanTitle(tn).toLowerCase(Locale.ROOT).equals(normTitle);
            final boolean titleNear = titleEq || (!normTitle.isEmpty() && (tnLow.contains(normTitle) || normTitle.contains(tnLow)));
            final boolean artistMatch = normArtist.isEmpty() || anLow.contains(normArtist) || normArtist.contains(anLow);
            final boolean hasSynced = !TextUtils.isEmpty(o.optString("syncedLyrics", "")) && !"null".equals(o.optString("syncedLyrics"));
            final boolean hasPlain = !TextUtils.isEmpty(o.optString("plainLyrics", "")) && !"null".equals(o.optString("plainLyrics"));
            final boolean hasAny = hasSynced || hasPlain || o.optBoolean("instrumental", false);
            if (!hasAny) continue;

            final double d = o.optDouble("duration", 0);
            final double diff = (durationSec > 1 && d > 0) ? Math.abs(d - durationSec) : 0;

            if (durationSec <= 1 || d <= 0 || diff <= 10) {
                int score = (int) -(diff * 10);
                if (hasSynced) score += 100;
                if (titleEq) score += 40;
                else if (titleNear) score += 15;
                if (artistMatch && !normArtist.isEmpty()) score += 35;
                if (score > bestScore) {
                    bestScore = score;
                    best = o;
                }
            }
            if (titleNear && artistMatch && (durationSec <= 1 || d <= 0 || diff <= 120)) {
                int ls = (titleEq ? 60 : 20) + (!normArtist.isEmpty() && artistMatch ? 40 : 0) + (hasSynced ? 25 : 10) - (int) (diff * 0.5);
                if (ls > looseScore) {
                    looseScore = ls;
                    looseBest = o;
                    looseBestDiff = diff;
                }
            }
        }
        if (best != null) {
            final Result r = fromJson(best, false);
            if (r != null) return r;
        }
        if (looseBest != null) {
            // If duration differs significantly (e.g. music video intro/outro), prefer plain text over mis-synced timestamps
            final Result r = fromJson(looseBest, durationSec > 1 && looseBestDiff > 16);
            if (r != null) return r;
        }
        return new Result();
    }

    private static Result fromJson(JSONObject o, boolean preferPlain) {
        if (o.optBoolean("instrumental", false)) {
            final Result r = new Result();
            r.instrumental = true;
            r.source = SOURCE_LRCLIB;
            return r;
        }
        final String plain = o.isNull("plainLyrics") ? null : o.optString("plainLyrics", null);
        final String synced = o.isNull("syncedLyrics") ? null : o.optString("syncedLyrics", null);
        if (preferPlain && !TextUtils.isEmpty(plain)) {
            final Result r = parse(plain, SOURCE_LRCLIB);
            if (!r.isEmpty()) return r;
        }
        if (!TextUtils.isEmpty(synced)) {
            final Result r = parse(synced, SOURCE_LRCLIB);
            if (!r.isEmpty()) return r;
        }
        if (!TextUtils.isEmpty(plain)) {
            final Result r = parse(plain, SOURCE_LRCLIB);
            if (!r.isEmpty()) return r;
        }
        return null;
    }

    private static String cleanArtist(String artist) {
        if (TextUtils.isEmpty(artist)) return "";
        String a = artist.replaceAll("(?i)\\s*-\\s*topic$", "").trim();
        a = a.replaceAll("(?i)\\s+(VEVO|Official)$", "").trim();
        final int comma = a.indexOf(',');
        if (comma > 1) a = a.substring(0, comma).trim();
        return a;
    }

    /** «Song (Official Video) [Remastered 2011]» → «Song». */
    public static String cleanTitle(String title) {
        if (TextUtils.isEmpty(title)) return "";
        String t = title.replaceAll("(?i)\\s*[(\\[](official|lyrics?|audio|video|music\\s+video|mv|hd|hq|4k|remaster|explicit|clean|album\\s+version|single\\s+version|radio\\s+edit|feat\\.?|ft\\.?|prod\\.?)[^)\\]]*[)\\]]", "");
        t = t.replaceAll("\\s*\\.(mp3|m4a|flac|ogg|wav|opus)$", "");
        return t.trim().isEmpty() ? title.trim() : t.trim();
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = null;
        try {
            c = IosgramHttp.open(url, 8000, 10000);
            c.setRequestProperty("User-Agent", "iOSgram/1.0 (Android; lyrics)");
            c.setRequestProperty("Accept", "application/json");
            final int code = c.getResponseCode();
            if (code != 200) return null;
            try (InputStream in = c.getInputStream()) {
                final ByteArrayOutputStream out = new ByteArrayOutputStream();
                final byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > 2_000_000) break;
                }
                return out.toString("UTF-8");
            }
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
