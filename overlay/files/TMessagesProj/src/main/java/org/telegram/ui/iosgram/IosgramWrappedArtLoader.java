package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.Utilities;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Proxy- and ByeDPI-aware artist portrait &amp; album cover resolver for iOSgram Wrapped.
 * <ul>
 *   <li>Artist avatars: queries Deezer Artist Search ({@code picture_medium}) for real artist/band
 *       portraits, falling back to iTunes Search artwork and local {@link IosgramCoverCache}.</li>
 *   <li>Track covers: checks local {@link IosgramMusicLibrary} embedded ID3 covers first, then
 *       queries iTunes Song Search ({@code 300x300bb}) and Deezer Track Search.</li>
 *   <li>Caches decoded bitmaps in an in-memory {@link LruCache} and compressed JPEGs under
 *       {@code filesDir/iosgram_wrapped_art/}, deduplicating concurrent requests.</li>
 *   <li>Renders a crisp, deterministic vinyl/monogram gradient badge while loading or offline.</li>
 * </ul>
 */
public final class IosgramWrappedArtLoader {

    private IosgramWrappedArtLoader() {
    }

    private static final String UA = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1";

    private static final LruCache<String, Bitmap> MEM_CACHE = new LruCache<String, Bitmap>(96) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return 1;
        }
    };

    private static final Set<String> NEGATIVE_CACHE = new HashSet<>();
    private static final ConcurrentHashMap<String, List<WeakReference<ImageView>>> IN_FLIGHT = new ConcurrentHashMap<>();

    private static final ExecutorService POOL = Executors.newFixedThreadPool(3, r -> {
        final Thread t = new Thread(r, "iosgram-wrapped-art");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.setDaemon(true);
        return t;
    });

    private static final int[][] GRADIENT_PAIRS = {
        {0xFF3A5A98, 0xFF1A2948},
        {0xFF6B3FA0, 0xFF281948},
        {0xFF2C7A68, 0xFF143832},
        {0xFFA44A58, 0xFF3D1A24},
        {0xFF8C6232, 0xFF332312},
        {0xFF2E6B8E, 0xFF132C3D},
        {0xFF5A4E96, 0xFF211C3D},
        {0xFF3E7852, 0xFF183222}
    };

    public static View makeArtistAvatar(Context ctx, int account, String artist, int sizeDp, int accentRingColor) {
        final String cleanArtist = cleanQueryToken(artist);
        final FrameLayout wrap = new FrameLayout(ctx);

        final ImageView iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        iv.setClipToOutline(true);
        final MusicFallbackDrawable fallback = new MusicFallbackDrawable(cleanArtist, true);
        iv.setBackground(fallback);

        final int pad = accentRingColor != 0 ? AndroidUtilities.dp(2f) : 0;
        if (accentRingColor != 0) {
            wrap.setBackground(new RingDrawable(accentRingColor));
        }
        wrap.addView(iv, LayoutHelper.createFrame(
            LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT,
            android.view.Gravity.CENTER,
            accentRingColor != 0 ? 2f : 0f,
            accentRingColor != 0 ? 2f : 0f,
            accentRingColor != 0 ? 2f : 0f,
            accentRingColor != 0 ? 2f : 0f));

        if (!cleanArtist.isEmpty()) {
            final String key = "artist_v6:" + cleanArtist.toLowerCase(Locale.ROOT);
            bindOrFetch(iv, key, true, account, cleanArtist, "", Math.max(200, AndroidUtilities.dp(sizeDp * 2f)));
        }
        return wrap;
    }

    /** Fetches an artist portrait bitmap asynchronously (reuses artist_v6 RAM & disk cache). */
    public static void fetchArtistBitmapAsync(int account, String artist, int targetPx,
                                              Utilities.Callback<Bitmap> cb) {
        if (cb == null) return;
        final String clean = cleanQueryToken(artist);
        if (clean.isEmpty()) {
            AndroidUtilities.runOnUIThread(() -> cb.run(null));
            return;
        }
        final String key = "artist_v6:" + clean.toLowerCase(Locale.ROOT);
        synchronized (MEM_CACHE) {
            final Bitmap hit = MEM_CACHE.get(key);
            if (hit != null && !hit.isRecycled()) {
                AndroidUtilities.runOnUIThread(() -> cb.run(hit));
                return;
            }
        }
        synchronized (NEGATIVE_CACHE) {
            if (NEGATIVE_CACHE.contains(key)) {
                AndroidUtilities.runOnUIThread(() -> cb.run(null));
                return;
            }
        }
        final int px = Math.max(180, targetPx);
        POOL.execute(() -> {
            Bitmap result = null;
            try {
                final File disk = diskFileForKey(key);
                if (disk != null && disk.exists() && disk.length() > 128) {
                    result = decodeScaledFile(disk.getAbsolutePath(), px);
                }
                if (result == null) {
                    final String remoteUrl = lookupRemoteArtistAvatarUrl(account, clean);
                    if (!TextUtils.isEmpty(remoteUrl)) {
                        final byte[] bytes = downloadImageBytes(remoteUrl);
                        if (bytes != null && bytes.length > 128) {
                            result = decodeScaledBytes(bytes, px);
                            if (result != null && disk != null) saveToDisk(disk, result);
                        }
                    }
                }
                if (result == null) {
                    result = resolveLocalLibraryCover(account, clean, "", px);
                }
            } catch (Throwable ignore) {}
            if (result != null) {
                synchronized (MEM_CACHE) { MEM_CACHE.put(key, result); }
            } else {
                synchronized (NEGATIVE_CACHE) {
                    if (NEGATIVE_CACHE.size() > 512) NEGATIVE_CACHE.clear();
                    NEGATIVE_CACHE.add(key);
                }
            }
            final Bitmap finalBmp = result;
            AndroidUtilities.runOnUIThread(() -> cb.run(finalBmp));
        });
    }

    public static View makeTrackCover(Context ctx, int account, String artist, String title, int sizeDp, float cornerDp) {
        final String cleanArtist = cleanQueryToken(artist);
        final String cleanTitle = cleanQueryToken(title);
        final ImageView iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), AndroidUtilities.dp(cornerDp));
            }
        });
        iv.setClipToOutline(true);
        final String seedLabel = !cleanTitle.isEmpty() ? cleanTitle : cleanArtist;
        iv.setBackground(new MusicFallbackDrawable(seedLabel, false));

        if (!cleanArtist.isEmpty() || !cleanTitle.isEmpty()) {
            final String key = "track_v2:" + (cleanArtist + "|" + cleanTitle).toLowerCase(Locale.ROOT);
            bindOrFetch(iv, key, false, account, cleanArtist, cleanTitle, Math.max(140, AndroidUtilities.dp(sizeDp * 2f)));
        }
        return iv;
    }

    private static void bindOrFetch(ImageView iv, String key, boolean isArtist, int account,
                                    String artist, String title, int targetPx) {
        iv.setTag(key);
        final Bitmap cached;
        synchronized (MEM_CACHE) {
            cached = MEM_CACHE.get(key);
        }
        if (cached != null && !cached.isRecycled()) {
            iv.setImageBitmap(cached);
            return;
        }
        synchronized (NEGATIVE_CACHE) {
            if (NEGATIVE_CACHE.contains(key)) {
                return;
            }
        }

        final List<WeakReference<ImageView>> waiters = new ArrayList<>();
        waiters.add(new WeakReference<>(iv));
        final List<WeakReference<ImageView>> existing = IN_FLIGHT.putIfAbsent(key, waiters);
        if (existing != null) {
            synchronized (existing) {
                existing.add(new WeakReference<>(iv));
            }
            return;
        }

        POOL.execute(() -> {
            Bitmap result = null;
            try {
                final File disk = diskFileForKey(key);
                if (disk != null && disk.exists() && disk.length() > 128) {
                    result = decodeScaledFile(disk.getAbsolutePath(), targetPx);
                }
                if (result == null && !isArtist) {
                    result = resolveLocalLibraryCover(account, artist, title, targetPx);
                }
                if (result == null) {
                    final String remoteUrl = isArtist
                        ? lookupRemoteArtistAvatarUrl(account, artist)
                        : lookupRemoteTrackCoverUrl(account, artist, title);
                    if (!TextUtils.isEmpty(remoteUrl)) {
                        final byte[] bytes = downloadImageBytes(remoteUrl);
                        if (bytes != null && bytes.length > 128) {
                            result = decodeScaledBytes(bytes, targetPx);
                            if (result != null && disk != null) {
                                saveToDisk(disk, result);
                            }
                        }
                    }
                }
                if (result == null && isArtist) {
                    result = resolveLocalLibraryCover(account, artist, "", targetPx);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }

            if (result != null) {
                synchronized (MEM_CACHE) {
                    MEM_CACHE.put(key, result);
                }
            } else {
                synchronized (NEGATIVE_CACHE) {
                    if (NEGATIVE_CACHE.size() > 512) NEGATIVE_CACHE.clear();
                    NEGATIVE_CACHE.add(key);
                }
            }

            final Bitmap finalBmp = result;
            final List<WeakReference<ImageView>> list = IN_FLIGHT.remove(key);
            if (list != null && finalBmp != null) {
                AndroidUtilities.runOnUIThread(() -> {
                    synchronized (list) {
                        for (WeakReference<ImageView> ref : list) {
                            final ImageView target = ref.get();
                            if (target != null && key.equals(target.getTag())) {
                                target.setAlpha(0.25f);
                                target.setImageBitmap(finalBmp);
                                target.animate().alpha(1f).setDuration(160L).start();
                            }
                        }
                    }
                });
            }
        });
    }

    private static IosgramMusicLibrary.Track findMatchingLibraryTrack(int account, String artist, String title, int minScore) {
        try {
            final IosgramMusicLibrary lib = IosgramMusicLibrary.get(account);
            if (lib == null) return null;
            IosgramMusicLibrary.Track best = null;
            int bestSc = minScore - 1;
            if (!TextUtils.isEmpty(artist)) {
                final ArrayList<IosgramMusicLibrary.Track> songs = lib.songsOf(artist);
                if (songs != null) {
                    for (IosgramMusicLibrary.Track t : songs) {
                        if (t == null) continue;
                        if (TextUtils.isEmpty(title)) {
                            if (!TextUtils.isEmpty(t.artist) && isExactArtistMatch(artist, t.artist)) return t;
                            if (best == null) best = t;
                        } else if (!TextUtils.isEmpty(t.title)) {
                            final String ca = !TextUtils.isEmpty(t.artist) ? t.artist : artist;
                            final int sc = scoreTrackCandidate(artist, title, ca, t.title);
                            if (sc > bestSc) {
                                bestSc = sc;
                                best = t;
                            }
                        }
                    }
                }
            }
            if (best == null && !TextUtils.isEmpty(title)) {
                final ArrayList<IosgramMusicLibrary.Track> all = lib.songs();
                if (all != null) {
                    final String wantNorm = normalizeTrackTitleForMatch(title);
                    for (IosgramMusicLibrary.Track t : all) {
                        if (t == null || TextUtils.isEmpty(t.title)) continue;
                        final int sc = scoreTrackCandidate(artist, title, t.artist != null ? t.artist : "", t.title);
                        if (sc > bestSc) {
                            bestSc = sc;
                            best = t;
                        } else if (TextUtils.isEmpty(artist) && !wantNorm.isEmpty()
                                && wantNorm.equals(normalizeTrackTitleForMatch(t.title)) && best == null) {
                            best = t;
                        }
                    }
                }
            }
            return best;
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static org.telegram.ui.iosgram.music.IosgramMusicTrack findMatchingNativeTrack(int account, String artist, String title) {
        try {
            final IosgramMusicLibrary.Track lt = findMatchingLibraryTrack(account, artist, title, 200);
            if (lt != null) {
                final org.telegram.ui.iosgram.music.IosgramMusicTrack byId =
                    org.telegram.ui.iosgram.music.IosgramMusicProviders.findTrack(lt.docId);
                if (byId != null) return byId;
                final MessageObject mo = lt.mo();
                if (mo != null && mo.messageOwner != null && !TextUtils.isEmpty(mo.messageOwner.attachPath)) {
                    final org.telegram.ui.iosgram.music.IosgramMusicTrack byUri =
                        org.telegram.ui.iosgram.music.IosgramMusicProviders.findTrackByUri(mo.messageOwner.attachPath);
                    if (byUri != null) return byUri;
                }
            }
            final ArrayList<org.telegram.ui.iosgram.music.IosgramMusicTrack> saved =
                org.telegram.ui.iosgram.music.IosgramMusicProviders.savedTracks();
            if (saved != null) {
                org.telegram.ui.iosgram.music.IosgramMusicTrack best = null;
                int bestSc = TextUtils.isEmpty(artist) ? 550 : 220;
                for (org.telegram.ui.iosgram.music.IosgramMusicTrack mt : saved) {
                    if (mt == null || TextUtils.isEmpty(mt.title)) continue;
                    final int sc = scoreTrackCandidate(artist, title, mt.artist != null ? mt.artist : "", mt.title);
                    if (sc > bestSc) {
                        bestSc = sc;
                        best = mt;
                    }
                }
                return best;
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    private static java.util.Set<String> collectUserTrackTitlesForArtist(int account, String artist) {
        final java.util.HashSet<String> out = new java.util.HashSet<>();
        if (TextUtils.isEmpty(artist)) return out;
        try {
            final IosgramMusicLibrary lib = IosgramMusicLibrary.get(account);
            if (lib != null) {
                final ArrayList<IosgramMusicLibrary.Track> songs = lib.songsOf(artist);
                if (songs != null) {
                    for (IosgramMusicLibrary.Track t : songs) {
                        if (t != null && !TextUtils.isEmpty(t.title)) {
                            final String nt = normalizeTrackTitleForMatch(t.title);
                            if (nt.length() >= 3) out.add(nt);
                        }
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        try {
            out.addAll(IosgramWrappedStore.getInstance(account).findTrackTitlesByArtist(artist));
        } catch (Throwable ignore) {
        }
        return out;
    }

    private static Bitmap resolveLocalLibraryCover(int account, String artist, String title, int targetPx) {
        if (TextUtils.isEmpty(artist) && TextUtils.isEmpty(title)) return null;
        try {
            final IosgramMusicLibrary.Track best = findMatchingLibraryTrack(account, artist, title, 220);
            if (best != null) {
                final MessageObject mo = best.mo();
                if (mo != null) {
                    final String coverPath = IosgramCoverCache.get(mo, null);
                    if (!TextUtils.isEmpty(coverPath) && !"none".equals(coverPath)) {
                        final File f = new File(coverPath);
                        if (f.exists() && f.length() > 128) {
                            return decodeScaledFile(f.getAbsolutePath(), targetPx);
                        }
                    }
                }
            }
            // Also check native streaming track artwork URL (YT Music / SoundCloud / Yandex / VK)
            if (!TextUtils.isEmpty(title)) {
                final org.telegram.ui.iosgram.music.IosgramMusicTrack mt = findMatchingNativeTrack(account, artist, title);
                if (mt != null && !TextUtils.isEmpty(mt.coverUrl)) {
                    final byte[] bytes = downloadImageBytes(mt.coverUrl);
                    if (bytes != null && bytes.length > 128) {
                        return decodeScaledBytes(bytes, targetPx);
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    public static String normalizeArtistMatchKey(String s) {
        return IosgramWrappedMusic.normalizeArtistMatchKey(s);
    }

    public static boolean isExactArtistMatch(String wantArtist, String candidateArtist) {
        return IosgramWrappedMusic.isExactArtistMatch(wantArtist, candidateArtist);
    }

    public static int scoreDeezerArtistCandidate(String wantArtist, String candidateName, int nbFan) {
        return IosgramWrappedMusic.scoreDeezerArtistCandidate(wantArtist, candidateName, nbFan);
    }

    public static boolean hasCyrillicChars(String s) {
        return IosgramWrappedMusic.hasCyrillicChars(s);
    }

    private static String lookupRemoteArtistAvatarUrl(int account, String artist) {
        if (TextUtils.isEmpty(artist)) return null;
        final java.util.Set<String> userTitles = collectUserTrackTitlesForArtist(account, artist);
        // 1. Deezer Artist API: search up to 25 candidates, pick highest-scoring exact match by continuous nb_fan
        //    (and when user has local tracks for this artist, disambiguate homonyms like "Korn" by checking top tracks)
        try {
            final String q = URLEncoder.encode(artist, "UTF-8");
            final String json = fetchJson("https://api.deezer.com/search/artist?limit=50&q=" + q);
            if (!TextUtils.isEmpty(json)) {
                final JSONObject root = new JSONObject(json);
                final JSONArray data = root.optJSONArray("data");
                if (data != null && data.length() > 0) {
                    final ArrayList<JSONObject> exacts = new ArrayList<>();
                    JSONObject bestCand = null;
                    int bestScore = -1;
                    for (int i = 0; i < data.length(); i++) {
                        final JSONObject cand = data.optJSONObject(i);
                        if (cand == null) continue;
                        final String nm = cand.optString("name", "");
                        final int fans = cand.optInt("nb_fan", 0);
                        final String pic = pickDeezerArtistPic(cand);
                        if (TextUtils.isEmpty(pic)) continue;
                        final int sc = scoreDeezerArtistCandidate(artist, nm, fans);
                        if (sc >= 0) exacts.add(cand);
                        if (sc > bestScore) {
                            bestScore = sc;
                            bestCand = cand;
                        }
                    }
                    // If multiple artists share the exact same name (e.g. "Korn"), cross-check user's saved/chat track titles
                    if (exacts.size() >= 2 && !userTitles.isEmpty()) {
                        java.util.Collections.sort(exacts, (a, b) -> Integer.compare(b.optInt("nb_fan", 0), a.optInt("nb_fan", 0)));
                        JSONObject verified = null;
                        int bestHits = 0;
                        final int lim = Math.min(5, exacts.size());
                        for (int i = 0; i < lim; i++) {
                            final JSONObject c = exacts.get(i);
                            final long aid = c.optLong("id", 0L);
                            if (aid <= 0L) continue;
                            final String topJson = fetchJson("https://api.deezer.com/artist/" + aid + "/top?limit=25");
                            if (TextUtils.isEmpty(topJson)) continue;
                            final JSONArray tarr = new JSONObject(topJson).optJSONArray("data");
                            if (tarr == null) continue;
                            int hits = 0;
                            for (int j = 0; j < tarr.length(); j++) {
                                final JSONObject tr = tarr.optJSONObject(j);
                                if (tr == null) continue;
                                final String nt = normalizeTrackTitleForMatch(tr.optString("title", ""));
                                if (userTitles.contains(nt)) hits++;
                            }
                            if (hits > bestHits) {
                                bestHits = hits;
                                verified = c;
                            }
                        }
                        if (verified != null && bestHits > 0) {
                            final String pic = pickDeezerArtistPic(verified);
                            if (!TextUtils.isEmpty(pic)) return pic;
                        }
                    }
                    if (bestCand != null) {
                        final int fans = bestCand.optInt("nb_fan", 0);
                        if (exacts.size() > 1 || (fans < 100_000 && !hasCyrillicChars(artist))) {
                            final String wikiEarly = lookupWikipediaArtistImageUrl(artist);
                            if (!TextUtils.isEmpty(wikiEarly)) return wikiEarly;
                        }
                        final String pic = pickDeezerArtistPic(bestCand);
                        if (!TextUtils.isEmpty(pic)) return pic;
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        // 2. Wikipedia REST summary (strictly verified as a music act via description; great for real artist portraits)
        final String wiki = lookupWikipediaArtistImageUrl(artist);
        if (!TextUtils.isEmpty(wiki)) {
            return wiki;
        }
        // 3. Fallback: iTunes Artist/Song disambiguated by artistId popularity & user's saved track overlap
        return lookupItunesArtistArtworkUrl(artist, userTitles);
    }

    private static String pickDeezerArtistPic(JSONObject cand) {
        if (cand == null) return null;
        String pic = cand.optString("picture_big", "");
        if (TextUtils.isEmpty(pic)) pic = cand.optString("picture_xl", "");
        if (TextUtils.isEmpty(pic)) pic = cand.optString("picture_medium", "");
        if (TextUtils.isEmpty(pic) || pic.contains("/artist//") || pic.endsWith("/default.jpg")) return null;
        return pic;
    }

    private static String lookupWikipediaArtistImageUrl(String artist) {
        if (TextUtils.isEmpty(artist) || artist.length() < 2) return null;
        final boolean cyr = hasCyrillicChars(artist);
        final String wantNorm = normalizeArtistMatchKey(artist);
        final String[] langs = cyr ? new String[]{"ru", "en"} : new String[]{"en", "ru"};
        final String[] suffixes = new String[]{" (band)", "", " (musician)", " (singer)"};
        final String musicDescRe = "(?is).*(band|singer|rapper|musician|group|duo|trio|dj|producer|composer|rock|metal|pop|hip.?hop|electronic|punk|indie|artist|songwriter|певец|певица|группа|музыкант|рэпер|исполнител|диджей|композитор).*";
        for (String lang : langs) {
            final int maxSuf = "en".equals(lang) ? suffixes.length : 1;
            for (int si = 0; si < maxSuf; si++) {
                try {
                    final String page = URLEncoder.encode((artist.trim() + suffixes[si]).replace(' ', '_'), "UTF-8");
                    final String json = fetchJson("https://" + lang + ".wikipedia.org/api/rest_v1/page/summary/" + page);
                    if (TextUtils.isEmpty(json)) continue;
                    final JSONObject obj = new JSONObject(json);
                    if ("disambiguation".equals(obj.optString("type", ""))) continue;
                    final String titleNorm = normalizeArtistMatchKey(obj.optString("title", "").replaceAll("\\s*\\([^)]*\\)\\s*$", ""));
                    if (!wantNorm.isEmpty() && !titleNorm.isEmpty() && !titleNorm.equals(wantNorm) && !("the " + wantNorm).equals(titleNorm)) {
                        continue;
                    }
                    final String desc = obj.optString("description", "") + " " + obj.optString("extract", "");
                    if (!desc.matches(musicDescRe)) continue;
                    final JSONObject thumb = obj.optJSONObject("thumbnail");
                    if (thumb != null) {
                        final String src = thumb.optString("source", "");
                        if (!TextUtils.isEmpty(src) && !src.endsWith(".svg.png")) {
                            return src;
                        }
                    }
                } catch (Throwable ignore) {
                }
            }
        }
        return null;
    }

    private static String lookupRemoteTrackCoverUrl(int account, String artist, String title) {
        // 0. Native streaming track cover (YT Music / SoundCloud / Yandex / VK)
        final org.telegram.ui.iosgram.music.IosgramMusicTrack mt = findMatchingNativeTrack(account, artist, title);
        if (mt != null && !TextUtils.isEmpty(mt.coverUrl)) {
            return mt.coverUrl;
        }
        final String term = (!TextUtils.isEmpty(artist) && !TextUtils.isEmpty(title))
            ? (artist + " " + title)
            : (!TextUtils.isEmpty(title) ? title : artist);
        if (TextUtils.isEmpty(term)) return null;

        final String itunes = lookupItunesTrackArtworkUrl(artist, title);
        if (!TextUtils.isEmpty(itunes)) {
            return itunes;
        }
        // Fallback: Deezer Track Search album cover (scored by artist + title)
        try {
            final String q = URLEncoder.encode(term, "UTF-8");
            final String json = fetchJson("https://api.deezer.com/search/track?limit=10&q=" + q);
            if (!TextUtils.isEmpty(json)) {
                final JSONObject root = new JSONObject(json);
                final JSONArray data = root.optJSONArray("data");
                if (data != null && data.length() > 0) {
                    String bestCov = null;
                    int bestSc = TextUtils.isEmpty(artist) ? 500 : 220;
                    for (int i = 0; i < data.length(); i++) {
                        final JSONObject tr = data.optJSONObject(i);
                        if (tr == null) continue;
                        final JSONObject ar = tr.optJSONObject("artist");
                        final String arName = ar != null ? ar.optString("name", "") : "";
                        final String trTitle = tr.optString("title", "");
                        final int sc = scoreTrackCandidate(artist, title, arName, trTitle);
                        if (sc > bestSc) {
                            final JSONObject alb = tr.optJSONObject("album");
                            final String cov = alb != null ? alb.optString("cover_big", alb.optString("cover_medium", "")) : "";
                            if (!TextUtils.isEmpty(cov)) {
                                bestSc = sc;
                                bestCov = cov;
                            }
                        }
                    }
                    if (!TextUtils.isEmpty(bestCov)) return bestCov;
                }
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    private static String lookupItunesArtistArtworkUrl(String artist, java.util.Set<String> userTitles) {
        if (TextUtils.isEmpty(artist)) return null;
        final boolean cyr = hasCyrillicChars(artist);
        final String[] countries = cyr ? new String[]{"ru", "us"} : new String[]{"us", "ru"};
        try {
            final String q = URLEncoder.encode(artist, "UTF-8");
            // Rank exact-match artistIds by total hits + bonus for matching the user's own tracks
            final java.util.HashMap<Long, Integer> scores = new java.util.HashMap<>();
            final java.util.HashMap<Long, String> artById = new java.util.HashMap<>();
            for (String country : countries) {
                final String songJson = fetchJson("https://itunes.apple.com/search?entity=song&limit=25&country=" + country + "&term=" + q);
                accumulateItunesArtistScores(songJson, artist, userTitles, scores, artById, true);
                final String albumJson = fetchJson("https://itunes.apple.com/search?entity=album&attribute=artistTerm&limit=15&country=" + country + "&term=" + q);
                accumulateItunesArtistScores(albumJson, artist, userTitles, scores, artById, false);
                if (!scores.isEmpty() && "us".equals(country)) break;
            }
            long bestId = -1L;
            int bestScore = 0;
            for (java.util.Map.Entry<Long, Integer> e : scores.entrySet()) {
                if (e.getValue() > bestScore && !TextUtils.isEmpty(artById.get(e.getKey()))) {
                    bestScore = e.getValue();
                    bestId = e.getKey();
                }
            }
            if (bestId != -1L) {
                return artById.get(bestId);
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    private static void accumulateItunesArtistScores(String json, String requiredArtist, java.util.Set<String> userTitles,
                                                     java.util.HashMap<Long, Integer> scores,
                                                     java.util.HashMap<Long, String> artById, boolean isSong) {
        if (TextUtils.isEmpty(json)) return;
        try {
            final JSONArray arr = new JSONObject(json).optJSONArray("results");
            if (arr == null) return;
            for (int i = 0; i < arr.length(); i++) {
                final JSONObject it = arr.optJSONObject(i);
                if (it == null) continue;
                final String candArtist = it.optString("artistName", "");
                if ((candArtist.contains("&") || candArtist.toLowerCase(Locale.ROOT).contains("feat"))
                        && !requiredArtist.contains("&") && !requiredArtist.toLowerCase(Locale.ROOT).contains("feat")) {
                    continue;
                }
                if (!isExactArtistMatch(requiredArtist, candArtist)) continue;
                final long aid = it.optLong("artistId", -1L);
                if (aid <= 0L) continue;
                final String art = it.optString("artworkUrl100", "");
                final int trackCount = it.optInt("trackCount", 0);
                if (!TextUtils.isEmpty(art) && (!artById.containsKey(aid) || (!isSong && trackCount >= 8))) {
                    artById.put(aid, art.replace("100x100bb", "300x300bb"));
                }
                int delta = isSong ? 2 : (trackCount <= 1 ? 1 : 3);
                if (isSong && userTitles != null && !userTitles.isEmpty()) {
                    final String nt = normalizeTrackTitleForMatch(it.optString("trackName", ""));
                    if (userTitles.contains(nt)) delta += 25;
                }
                if (!isSong) {
                    if (trackCount >= 12) delta += 14;
                    else if (trackCount >= 8) delta += 9;
                }
                final Integer prev = scores.get(aid);
                scores.put(aid, (prev != null ? prev : 0) + delta);
            }
        } catch (Throwable ignore) {
        }
    }

    private static String lookupItunesTrackArtworkUrl(String artist, String title) {
        final String term = (!TextUtils.isEmpty(artist) && !TextUtils.isEmpty(title))
            ? (primaryArtistToken(artist) + " " + title)
            : (!TextUtils.isEmpty(title) ? title : artist);
        if (TextUtils.isEmpty(term)) return null;
        final boolean cyr = hasCyrillicChars(term);
        final String[] countries = cyr ? new String[]{"ru", "us", "gb"} : new String[]{"us", "gb", "ru"};
        try {
            final String q = URLEncoder.encode(term.trim(), "UTF-8");
            String bestArt = null;
            int bestSc = TextUtils.isEmpty(artist) ? 500 : 220;
            for (String country : countries) {
                final String json = fetchJson("https://itunes.apple.com/search?entity=song&limit=12&country=" + country + "&term=" + q);
                if (TextUtils.isEmpty(json)) continue;
                final JSONArray arr = new JSONObject(json).optJSONArray("results");
                if (arr == null) continue;
                for (int i = 0; i < arr.length(); i++) {
                    final JSONObject it = arr.optJSONObject(i);
                    if (it == null) continue;
                    final String art = it.optString("artworkUrl100", "");
                    if (TextUtils.isEmpty(art)) continue;
                    final int sc = scoreTrackCandidate(artist, title, it.optString("artistName", ""), it.optString("trackName", ""));
                    if (sc > bestSc) {
                        bestSc = sc;
                        bestArt = art.replace("100x100bb", "300x300bb");
                    }
                }
                if (bestSc >= 900) break;
            }
            return bestArt;
        } catch (Throwable ignore) {
        }
        return null;
    }

    private static String fetchJson(String url) {
        HttpURLConnection conn = null;
        try {
            conn = IosgramHttp.open(url, 4200, 5200);
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Accept", "application/json");
            final int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                final byte[] buf = new byte[4096];
                int n, total = 0;
                while ((n = is.read(buf)) > 0 && total < 262_144) {
                    bos.write(buf, 0, n);
                    total += n;
                }
                return new String(bos.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (Throwable ignore) {
            return null;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    private static byte[] downloadImageBytes(String url) {
        HttpURLConnection conn = null;
        try {
            final String norm = url.startsWith("//") ? ("https:" + url) : url;
            conn = IosgramHttp.open(norm, 4500, 6000);
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", UA);
            final int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                final byte[] buf = new byte[8192];
                int n, total = 0;
                while ((n = is.read(buf)) > 0 && total < 2_200_000) {
                    bos.write(buf, 0, n);
                    total += n;
                }
                return bos.toByteArray();
            }
        } catch (Throwable ignore) {
            return null;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, String> PREVIEW_CACHE =
        new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.Map<String, String>> PREVIEW_HEADERS =
        new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, Long> PREVIEW_MISS_AT =
        new java.util.concurrent.ConcurrentHashMap<>();
    private static final long PREVIEW_MISS_TTL_MS = 20_000L;

    public static java.util.Map<String, String> getPreviewHeaders(String source) {
        return source != null ? PREVIEW_HEADERS.get(source) : null;
    }

    /**
     * Resolves a playable local file path or streaming URL for a track preview:
     * (1) locally downloaded audio file in {@link IosgramMusicLibrary} or native music cache,
     * (2) 30-second iTunes Search {@code previewUrl} (RU/US/GB),
     * (3) 30-second Deezer Search {@code preview},
     * (4) native streaming provider stream URL if the track exists in the user's library.
     * Transient misses expire after 20s so retrying after network recovery works.
     */
    public static void resolveTrackPreviewAsync(int account, String artist, String title,
                                                Utilities.Callback<String> cb) {
        if (cb == null) return;
        final String a = artist != null ? artist.trim() : "";
        final String t = title != null ? title.trim() : "";
        if (a.isEmpty() && t.isEmpty()) {
            AndroidUtilities.runOnUIThread(() -> cb.run(""));
            return;
        }
        final String key = (account + "|" + a + "|" + t).toLowerCase(Locale.ROOT);
        final String cached = PREVIEW_CACHE.get(key);
        if (!TextUtils.isEmpty(cached)) {
            if (cached.startsWith("http://") || cached.startsWith("https://") || new File(cached).exists()) {
                AndroidUtilities.runOnUIThread(() -> cb.run(cached));
                return;
            }
            PREVIEW_CACHE.remove(key);
        }
        final Long missAt = PREVIEW_MISS_AT.get(key);
        if (missAt != null && (android.os.SystemClock.elapsedRealtime() - missAt) < PREVIEW_MISS_TTL_MS) {
            AndroidUtilities.runOnUIThread(() -> cb.run(""));
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            final String resolved = resolveTrackPreviewBlocking(account, a, t);
            if (!TextUtils.isEmpty(resolved)) {
                PREVIEW_CACHE.put(key, resolved);
                PREVIEW_MISS_AT.remove(key);
            } else {
                PREVIEW_MISS_AT.put(key, android.os.SystemClock.elapsedRealtime());
            }
            AndroidUtilities.runOnUIThread(() -> cb.run(resolved != null ? resolved : ""));
        });
    }

    private static final String[] VARIANT_PENALTY_WORDS = {
        "karaoke", "tribute", "cover", "slowed", "sped up", "speed up", "nightcore",
        "8d", "remix", "reverb", "instrumental", "lullaby", "piano version", "acoustic version",
        "live", "backing track", "made famous", "ringtone", "pitched", "mashup",
        "караоке", "кавер", "минус", "минусовка", "ремикс"
    };

    private static boolean containsWholeWord(String haystack, String needle) {
        if (TextUtils.isEmpty(haystack) || TextUtils.isEmpty(needle)) return false;
        int from = 0;
        while ((from = haystack.indexOf(needle, from)) >= 0) {
            final boolean leftOk = from == 0 || !Character.isLetterOrDigit(haystack.charAt(from - 1));
            final int end = from + needle.length();
            final boolean rightOk = end >= haystack.length() || !Character.isLetterOrDigit(haystack.charAt(end));
            if (leftOk && rightOk) return true;
            from = end;
        }
        return false;
    }

    private static String primaryArtistToken(String artist) {
        if (artist == null) return "";
        String s = artist.trim();
        s = s.replaceAll("(?i)\\s+(feat\\.?|ft\\.?|featuring|vs\\.?|x)\\s+.*$", "");
        final int comma = s.indexOf(',');
        if (comma > 1) s = s.substring(0, comma);
        final int amp = s.indexOf(" & ");
        if (amp > 1) s = s.substring(0, amp);
        return s.trim();
    }

    static String normalizeTrackTitleForMatch(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT)
            .replaceAll("['\u2018\u2019`]", "")
            .replaceAll("\\s*[\\(\\[]\\s*(feat|ft|featuring|with|official|video|audio|lyric|lyrics|remaster|remastered|hd|hq|explicit|radio edit|version|single|album|deluxe|bonus)[^\\)\\]]*[\\)\\]]", " ")
            .replaceAll("\\s+(feat\\.?|ft\\.?)\\s+.*$", " ")
            .replaceAll("[^\\p{L}\\p{N}\\s]", " ")
            .replaceAll("\\s+", " ")
            .trim();
    }

    private static int scoreTrackCandidate(String wantArtist, String wantTitle, String candArtist, String candTitle) {
        final String wa = wantArtist != null ? wantArtist.trim() : "";
        final String wtRaw = wantTitle != null ? wantTitle.trim().toLowerCase(Locale.ROOT) : "";
        final String ctRaw = candTitle != null ? candTitle.trim().toLowerCase(Locale.ROOT) : "";
        final String wt = normalizeTrackTitleForMatch(wantTitle);
        final String ct = normalizeTrackTitleForMatch(candTitle);
        if (wt.isEmpty() && wa.isEmpty()) return -1;

        int score = 0;
        if (!wa.isEmpty()) {
            final String wp = primaryArtistToken(wa);
            final String cp = primaryArtistToken(candArtist);
            if (isExactArtistMatch(wa, candArtist) || (!wp.isEmpty() && isExactArtistMatch(wp, cp))) {
                score += 420;
            } else {
                final String wn = normalizeArtistMatchKey(wp.isEmpty() ? wa : wp);
                final String cn = normalizeArtistMatchKey(candArtist);
                if (!wn.isEmpty() && !cn.isEmpty()
                        && (cn.contains(wn) || wn.contains(cn))) {
                    score += 220;
                } else {
                    return -1000;
                }
            }
        }
        if (!wt.isEmpty()) {
            if (ct.equals(wt)) {
                score += 620;
            } else if (!ct.isEmpty() && (ct.startsWith(wt + " ") || ct.endsWith(" " + wt) || wt.startsWith(ct + " "))) {
                score += 380;
            } else if (wt.length() >= 4 && (ct.contains(wt) || (ct.length() >= 4 && wt.contains(ct)))) {
                score += 240;
            } else {
                return -1000;
            }
        }
        final String caLow = candArtist != null ? candArtist.toLowerCase(Locale.ROOT) : "";
        for (String bad : VARIANT_PENALTY_WORDS) {
            if ((containsWholeWord(ctRaw, bad) || containsWholeWord(caLow, bad))
                    && !containsWholeWord(wtRaw, bad)) {
                score -= 360;
            }
        }
        return score;
    }

    private static String resolveTrackPreviewBlocking(int account, String artist, String title) {
        // 1. Local downloaded file from Telegram music library or native provider audio cache
        try {
            final IosgramMusicLibrary.Track bestTr = findMatchingLibraryTrack(account, artist, title, 220);
            if (bestTr != null) {
                final File nativeCached = org.telegram.ui.iosgram.music.IosgramMusicProviders.getCachedAudioFile(bestTr.docId);
                if (nativeCached != null && nativeCached.exists() && nativeCached.length() > 4096) {
                    return nativeCached.getAbsolutePath();
                }
                final MessageObject mo = bestTr.mo();
                if (mo != null && mo.messageOwner != null) {
                    final File f = FileLoader.getInstance(account).getPathToMessage(mo.messageOwner);
                    if (f != null && f.exists() && f.length() > 2048) {
                        return f.getAbsolutePath();
                    }
                    if (!TextUtils.isEmpty(mo.messageOwner.attachPath)
                            && !org.telegram.ui.iosgram.music.IosgramMusicTrack.isMusicUri(mo.messageOwner.attachPath)) {
                        final File af = new File(mo.messageOwner.attachPath);
                        if (af.exists() && af.length() > 2048) {
                            return af.getAbsolutePath();
                        }
                    }
                }
            }
        } catch (Throwable ignore) {}

        final org.telegram.ui.iosgram.music.IosgramMusicTrack nativeTrack =
            findMatchingNativeTrack(account, artist, title);
        if (nativeTrack != null) {
            final File nativeCached = org.telegram.ui.iosgram.music.IosgramMusicProviders.getCachedAudioFile(nativeTrack.docId);
            if (nativeCached != null && nativeCached.exists() && nativeCached.length() > 4096) {
                return nativeCached.getAbsolutePath();
            }
        }

        // 2. Cached 30s preview file (v4 prefix invalidates older mismatched previews)
        final File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "wrapped_preview");
        if (!dir.exists()) dir.mkdirs();
        final String hash = previewHash("v4|" + artist + "|" + title);
        final File cachedM4a = new File(dir, hash + ".m4a");
        if (cachedM4a.exists() && cachedM4a.length() > 4096) return cachedM4a.getAbsolutePath();
        final File cachedMp3 = new File(dir, hash + ".mp3");
        if (cachedMp3.exists() && cachedMp3.length() > 4096) return cachedMp3.getAbsolutePath();

        final String searchQuery = (primaryArtistToken(artist) + " " + normalizeTrackTitleForMatch(title)).trim();
        final String fallbackQuery = (artist + " " + title).trim();
        final String[] queries = searchQuery.equalsIgnoreCase(fallbackQuery) || searchQuery.isEmpty()
            ? new String[]{fallbackQuery}
            : new String[]{fallbackQuery, searchQuery};
        final int minScore = TextUtils.isEmpty(artist) ? 550 : 240;

        // 3. iTunes Search 30s AAC preview (RU -> US -> GB; also allows direct streaming if download times out)
        String bestItunesUrl = "";
        try {
            int bestScore = minScore - 1;
            for (String q : queries) {
                if (q.isEmpty()) continue;
                final String enc = URLEncoder.encode(q, "UTF-8");
                for (String country : new String[]{"ru", "us", "gb"}) {
                    final String json = IosgramHttp.getString(
                        "https://itunes.apple.com/search?entity=song&limit=15&country=" + country + "&term=" + enc,
                        5500, 128_000);
                    if (TextUtils.isEmpty(json)) continue;
                    final JSONArray arr = new JSONObject(json).optJSONArray("results");
                    if (arr == null) continue;
                    for (int i = 0; i < arr.length(); i++) {
                        final JSONObject it = arr.optJSONObject(i);
                        if (it == null) continue;
                        final String pUrl = it.optString("previewUrl", "").trim();
                        if (pUrl.isEmpty()) continue;
                        final int sc = scoreTrackCandidate(artist, title,
                            it.optString("artistName", ""), it.optString("trackName", ""));
                        if (sc > bestScore) {
                            bestScore = sc;
                            bestItunesUrl = pUrl;
                        }
                    }
                    if (bestScore >= 900) break;
                }
                if (bestScore >= 900) break;
            }
            if (!bestItunesUrl.isEmpty() && IosgramHttp.downloadToFile(bestItunesUrl, null, cachedM4a, 10_000, 3_500_000)) {
                return cachedM4a.getAbsolutePath();
            }
        } catch (Throwable ignore) {}

        // 4. Deezer Search 30s MP3 preview
        String bestDeezerUrl = "";
        try {
            int bestScore = minScore - 1;
            for (String q : queries) {
                if (q.isEmpty()) continue;
                final String enc = URLEncoder.encode(q, "UTF-8");
                final String json = IosgramHttp.getString(
                    "https://api.deezer.com/search/track?limit=15&q=" + enc, 5500, 128_000);
                if (TextUtils.isEmpty(json)) continue;
                final JSONArray arr = new JSONObject(json).optJSONArray("data");
                if (arr == null) continue;
                for (int i = 0; i < arr.length(); i++) {
                    final JSONObject it = arr.optJSONObject(i);
                    if (it == null) continue;
                    final String pUrl = it.optString("preview", "").trim();
                    if (pUrl.isEmpty()) continue;
                    final JSONObject ao = it.optJSONObject("artist");
                    final int sc = scoreTrackCandidate(artist, title,
                        ao != null ? ao.optString("name", "") : "", it.optString("title", ""));
                    if (sc > bestScore) {
                        bestScore = sc;
                        bestDeezerUrl = pUrl;
                    }
                }
                if (bestScore >= 900) break;
            }
            if (!bestDeezerUrl.isEmpty() && IosgramHttp.downloadToFile(bestDeezerUrl, null, cachedMp3, 10_000, 3_500_000)) {
                return cachedMp3.getAbsolutePath();
            }
        } catch (Throwable ignore) {}

        // 5. Stream directly from native provider if the track lives in YT Music / SoundCloud / Yandex / VK
        if (nativeTrack != null) {
            try {
                final org.telegram.ui.iosgram.music.IosgramMusicStream stream =
                    org.telegram.ui.iosgram.music.IosgramMusicProviders.resolveStreamBlocking(nativeTrack);
                if (stream != null && !stream.isHls && !TextUtils.isEmpty(stream.streamUrl)) {
                    if (!stream.headers.isEmpty()) {
                        PREVIEW_HEADERS.put(stream.streamUrl, new java.util.HashMap<>(stream.headers));
                    }
                    return stream.streamUrl;
                }
            } catch (Throwable ignore) {}
        }

        // 6. Direct stream fallback for iTunes / Deezer preview URL if local download failed
        if (!bestItunesUrl.isEmpty()) return bestItunesUrl;
        if (!bestDeezerUrl.isEmpty()) return bestDeezerUrl;

        return "";
    }

    private static String previewHash(String s) {
        try {
            final MessageDigest md = MessageDigest.getInstance("SHA-256");
            final byte[] b = md.digest(s.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
            final StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 8; i++) sb.append(String.format(Locale.US, "%02x", b[i] & 0xFF));
            return sb.toString();
        } catch (Throwable t) {
            return String.valueOf(Math.abs(s.hashCode()));
        }
    }

    private static Bitmap decodeScaledBytes(byte[] bytes, int targetPx) {
        final BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null;
        int sample = 1;
        final int maxDim = Math.max(opts.outWidth, opts.outHeight);
        while (maxDim / sample > targetPx * 2) sample *= 2;
        opts.inJustDecodeBounds = false;
        opts.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
    }

    private static Bitmap decodeScaledFile(String path, int targetPx) {
        final BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, opts);
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null;
        int sample = 1;
        final int maxDim = Math.max(opts.outWidth, opts.outHeight);
        while (maxDim / sample > targetPx * 2) sample *= 2;
        opts.inJustDecodeBounds = false;
        opts.inSampleSize = sample;
        return BitmapFactory.decodeFile(path, opts);
    }

    private static File cacheDir() {
        return new File(ApplicationLoader.getFilesDirFixed(), "iosgram_wrapped_art");
    }

    public static long cacheSizeBytes() {
        long sum = 0L;
        try {
            final File[] files = cacheDir().listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile()) sum += f.length();
                }
            }
        } catch (Throwable ignore) {}
        return sum;
    }

    public static void trimMemory() {
        try {
            MEM_CACHE.evictAll();
            PREVIEW_CACHE.clear();
            synchronized (NEGATIVE_CACHE) {
                NEGATIVE_CACHE.clear();
            }
        } catch (Throwable ignore) {
        }
    }

    public static void clearCache() {
        try {
            MEM_CACHE.evictAll();
            PREVIEW_CACHE.clear();
            synchronized (NEGATIVE_CACHE) {
                NEGATIVE_CACHE.clear();
            }
            final File[] files = cacheDir().listFiles();
            if (files != null) {
                for (File f : files) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
            final File pDir = new File(ApplicationLoader.applicationContext.getCacheDir(), "wrapped_preview");
            final File[] pFiles = pDir.listFiles();
            if (pFiles != null) {
                for (File f : pFiles) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        } catch (Throwable ignore) {}
    }

    private static File diskFileForKey(String key) {
        try {
            final File dir = cacheDir();
            if (!dir.exists() && !dir.mkdirs()) return null;
            final MessageDigest md = MessageDigest.getInstance("SHA-1");
            final byte[] dig = md.digest(key.getBytes(StandardCharsets.UTF_8));
            final StringBuilder hex = new StringBuilder(40);
            for (byte b : dig) {
                hex.append(String.format(Locale.US, "%02x", b & 0xFF));
            }
            return new File(dir, hex.toString() + ".jpg");
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static void saveToDisk(File f, Bitmap bmp) {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            bmp.compress(Bitmap.CompressFormat.JPEG, 86, fos);
        } catch (Throwable ignore) {
        }
    }

    private static String cleanQueryToken(String s) {
        if (s == null) return "";
        String out = s.trim();
        if ("Неизвестный исполнитель".equalsIgnoreCase(out) || "Unknown Artist".equalsIgnoreCase(out)) {
            return "";
        }
        // Strip file extensions if raw audio filename leaked into title
        out = out.replaceAll("(?i)\\.(mp3|flac|m4a|ogg|wav|opus)$", "").trim();
        return out;
    }

    // ---- Stylized Vinyl / Monogram Fallback Drawables -----------------------------------------

    private static final class RingDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        RingDrawable(int color) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, AndroidUtilities.dp(1.6f)));
            paint.setColor(color);
        }

        @Override
        public void draw(Canvas canvas) {
            final Rect b = getBounds();
            final float inset = paint.getStrokeWidth() * 0.6f;
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
            canvas.drawOval(rect, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class MusicFallbackDrawable extends Drawable {
        private final String initials;
        private final boolean circular;
        private final int c1;
        private final int c2;
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

        MusicFallbackDrawable(String label, boolean circular) {
            this.circular = circular;
            final int hash = label != null ? Math.abs(label.toLowerCase(Locale.ROOT).hashCode()) : 0;
            final int[] pair = GRADIENT_PAIRS[hash % GRADIENT_PAIRS.length];
            this.c1 = pair[0];
            this.c2 = pair[1];
            this.initials = computeInitials(label);

            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setColor(0x26FFFFFF);
            ringPaint.setStrokeWidth(Math.max(1f, AndroidUtilities.dp(1f)));

            textPaint.setColor(0xF2FFFFFF);
            textPaint.setTypeface(IosFonts.bold());
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        private static String computeInitials(String s) {
            if (TextUtils.isEmpty(s)) return "♪";
            final String[] parts = s.trim().split("\\s+");
            final StringBuilder sb = new StringBuilder(2);
            for (String p : parts) {
                for (int i = 0; i < p.length(); i++) {
                    final char ch = p.charAt(i);
                    if (Character.isLetterOrDigit(ch)) {
                        sb.append(Character.toUpperCase(ch));
                        break;
                    }
                }
                if (sb.length() >= 2) break;
            }
            return sb.length() > 0 ? sb.toString() : "♪";
        }

        @Override
        public void draw(Canvas canvas) {
            final Rect b = getBounds();
            final float w = b.width();
            final float h = b.height();
            if (w <= 0 || h <= 0) return;

            bgPaint.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, c1, c2, Shader.TileMode.CLAMP));
            canvas.drawRect(b, bgPaint);

            final float cx = b.exactCenterX();
            final float cy = b.exactCenterY();
            final float r = Math.min(w, h) * 0.36f;
            canvas.drawCircle(cx, cy, r, ringPaint);
            if (!circular) {
                canvas.drawCircle(cx, cy, r * 0.62f, ringPaint);
            }

            textPaint.setTextSize(Math.min(w, h) * 0.35f);
            final float ty = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f;
            canvas.drawText(initials, cx, ty, textPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
