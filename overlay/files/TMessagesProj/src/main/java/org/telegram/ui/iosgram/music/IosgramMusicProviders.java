package org.telegram.ui.iosgram.music;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.iosgram.IosgramHttp;
import org.telegram.ui.iosgram.IosgramMusicLibrary;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Native Multi-Source Music Engine coordinator (Yandex Music, VK Music, SoundCloud, YouTube Music).
 * Zero Telegram bots: federated parallel search, direct link import, persistent saved catalog,
 * stream URL TTL cache, and a bounded 512 MB LRU audio file cache.
 */
public final class IosgramMusicProviders {

    public static final long MAX_AUDIO_CACHE_BYTES = 512L * 1024L * 1024L;
    private static final String PREF_NAME = "iosgram_music_providers";
    private static final String KEY_SAVED_TRACKS_FILE = "iosgram_native_tracks_v1.json";

    private static final List<IosgramMusicProvider> PROVIDERS = Arrays.asList(
        new YandexMusicProvider(),
        new VkMusicProvider(),
        new SoundCloudProvider(),
        new YouTubeMusicProvider()
    );

    private static final ExecutorService SEARCH_POOL = Executors.newFixedThreadPool(4);
    private static final DispatchQueue IO_QUEUE = new DispatchQueue("iosgramMusicEngineIo");

    private static final ConcurrentHashMap<Long, IosgramMusicTrack> runtimeTracks = new ConcurrentHashMap<>();
    private static final LinkedHashMap<Long, IosgramMusicTrack> savedTracks = new LinkedHashMap<>();
    private static volatile boolean savedLoaded;

    private static final LruCache<Long, IosgramMusicStream> streamCache = new LruCache<>(64);
    private static final LruCache<String, FederatedResult> searchCache = new LruCache<>(24);

    public static final class FederatedResult {
        public final ArrayList<IosgramMusicTrack> tracks = new ArrayList<>();
        public final ArrayList<IosgramMusicAlbum> albums = new ArrayList<>();
        public String errorSummary;
    }

    private IosgramMusicProviders() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static List<IosgramMusicProvider> all() {
        return PROVIDERS;
    }

    public static IosgramMusicProvider get(String providerId) {
        if (TextUtils.isEmpty(providerId)) return null;
        final String id = providerId.trim().toLowerCase(Locale.ROOT);
        for (IosgramMusicProvider p : PROVIDERS) {
            if (p.id().equals(id)) return p;
        }
        return null;
    }

    public static boolean isProviderEnabled(String providerId) {
        if (TextUtils.isEmpty(providerId)) return false;
        final String id = providerId.toLowerCase(Locale.ROOT);
        // SoundCloud, YouTube Music, and Yandex Music work out-of-the-box; VK Music defaults to enabled (uses token when set)
        return prefs().getBoolean("enabled_" + id, true);
    }

    public static void setProviderEnabled(String providerId, boolean enabled) {
        if (TextUtils.isEmpty(providerId)) return;
        prefs().edit().putBoolean("enabled_" + providerId.toLowerCase(Locale.ROOT), enabled).apply();
        searchCache.evictAll();
    }

    public static String getToken(String providerId) {
        if (TextUtils.isEmpty(providerId)) return "";
        return prefs().getString("token_" + providerId.toLowerCase(Locale.ROOT), "").trim();
    }

    public static void setToken(String providerId, String token) {
        if (TextUtils.isEmpty(providerId)) return;
        prefs().edit().putString("token_" + providerId.toLowerCase(Locale.ROOT), token == null ? "" : token.trim()).apply();
        streamCache.evictAll();
        searchCache.evictAll();
    }

    public static boolean telegramChannelSearchEnabled() {
        return prefs().getBoolean("tg_channel_search", true);
    }

    public static void setTelegramChannelSearchEnabled(boolean enabled) {
        prefs().edit().putBoolean("tg_channel_search", enabled).apply();
    }

    public static boolean hasAnyActiveProvider() {
        for (IosgramMusicProvider p : PROVIDERS) {
            if (!isProviderEnabled(p.id())) continue;
            if (!p.requiresToken() || !TextUtils.isEmpty(getToken(p.id()))) {
                return true;
            }
        }
        return false;
    }

    // ---- Track registry & persistence -----------------------------------------------------------------------

    public static void registerTrack(IosgramMusicTrack track) {
        if (track == null) return;
        final long did = track.ensureDocId();
        runtimeTracks.put(did, track);
    }

    public static IosgramMusicTrack findTrack(long docId) {
        ensureSavedLoaded();
        IosgramMusicTrack t = runtimeTracks.get(docId);
        if (t != null) return t;
        synchronized (savedTracks) {
            return savedTracks.get(docId);
        }
    }

    public static IosgramMusicTrack findTrackByUri(String uri) {
        if (!IosgramMusicTrack.isMusicUri(uri)) return null;
        final String pid = IosgramMusicTrack.parseProviderId(uri);
        final String tid = IosgramMusicTrack.parseTrackId(uri);
        if (TextUtils.isEmpty(pid) || TextUtils.isEmpty(tid)) return null;
        final long did = IosgramMusicTrack.computeDocId(pid, tid);
        IosgramMusicTrack existing = findTrack(did);
        if (existing != null) return existing;
        final IosgramMusicTrack stub = new IosgramMusicTrack(pid, tid, tid, "", null, 180, null, null);
        runtimeTracks.put(did, stub);
        return stub;
    }

    public static synchronized void ensureSavedLoaded() {
        if (savedLoaded) return;
        savedLoaded = true;
        final File f = savedTracksFile();
        if (!f.exists()) return;
        try (FileInputStream fis = new FileInputStream(f)) {
            final byte[] data = new byte[(int) Math.min(f.length(), 8 * 1024 * 1024L)];
            int off = 0;
            while (off < data.length) {
                final int n = fis.read(data, off, data.length - off);
                if (n <= 0) break;
                off += n;
            }
            final JSONArray arr = new JSONArray(new String(data, 0, off, StandardCharsets.UTF_8));
            synchronized (savedTracks) {
                for (int i = 0; i < arr.length(); i++) {
                    final IosgramMusicTrack tr = IosgramMusicTrack.fromJson(arr.optJSONObject(i));
                    if (tr != null) {
                        final long did = tr.ensureDocId();
                        savedTracks.put(did, tr);
                        runtimeTracks.put(did, tr);
                    }
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static ArrayList<IosgramMusicTrack> savedTracks() {
        ensureSavedLoaded();
        synchronized (savedTracks) {
            return new ArrayList<>(savedTracks.values());
        }
    }

    public static boolean isTrackSaved(long docId) {
        ensureSavedLoaded();
        synchronized (savedTracks) {
            return savedTracks.containsKey(docId);
        }
    }

    public static void saveTrackToLibrary(IosgramMusicTrack track) {
        if (track == null) return;
        ensureSavedLoaded();
        final long did = track.ensureDocId();
        if (track.addedDateSec <= 0) {
            track.addedDateSec = (int) (System.currentTimeMillis() / 1000L);
        }
        runtimeTracks.put(did, track);
        synchronized (savedTracks) {
            savedTracks.put(did, track);
        }
        persistSavedTracksAsync();
        syncLibrariesOnUiThread();
    }

    public static void saveTracksToLibrary(List<IosgramMusicTrack> list) {
        if (list == null || list.isEmpty()) return;
        ensureSavedLoaded();
        final int now = (int) (System.currentTimeMillis() / 1000L);
        synchronized (savedTracks) {
            for (IosgramMusicTrack track : list) {
                if (track == null) continue;
                final long did = track.ensureDocId();
                if (track.addedDateSec <= 0) track.addedDateSec = now;
                runtimeTracks.put(did, track);
                savedTracks.put(did, track);
            }
        }
        persistSavedTracksAsync();
        syncLibrariesOnUiThread();
    }

    public static void removeSavedTrack(long docId) {
        ensureSavedLoaded();
        boolean changed;
        synchronized (savedTracks) {
            changed = savedTracks.remove(docId) != null;
        }
        if (changed) {
            persistSavedTracksAsync();
            syncLibrariesOnUiThread();
        }
    }

    private static void syncLibrariesOnUiThread() {
        AndroidUtilities.runOnUIThread(() -> {
            for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
                if (UserConfig.getInstance(i).isClientActivated()) {
                    IosgramMusicLibrary.get(i).syncNativeProviderEntries();
                }
            }
        });
    }

    private static File savedTracksFile() {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), KEY_SAVED_TRACKS_FILE);
    }

    private static void persistSavedTracksAsync() {
        final ArrayList<IosgramMusicTrack> snapshot = savedTracks();
        IO_QUEUE.postRunnable(() -> {
            try {
                final JSONArray arr = new JSONArray();
                for (IosgramMusicTrack t : snapshot) {
                    arr.put(t.toJson());
                }
                final File target = savedTracksFile();
                final File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    fos.write(arr.toString().getBytes(StandardCharsets.UTF_8));
                }
                tmp.renameTo(target);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    // ---- Federated search & direct link import --------------------------------------------------------------

    public static boolean looksLikeSupportedUrl(String text) {
        if (TextUtils.isEmpty(text)) return false;
        final String trimmed = text.trim();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return false;
        for (IosgramMusicProvider p : PROVIDERS) {
            if (p.canResolveUrl(trimmed)) return true;
        }
        return false;
    }

    public static void searchFederated(String query, Utilities.Callback<FederatedResult> callback) {
        if (callback == null) return;
        if (TextUtils.isEmpty(query)) {
            callback.run(new FederatedResult());
            return;
        }
        final String clean = query.trim();
        if (looksLikeSupportedUrl(clean)) {
            resolveUrlAsync(clean, callback);
            return;
        }
        final String cacheKey = clean.toLowerCase(Locale.ROOT);
        final FederatedResult cached = searchCache.get(cacheKey);
        if (cached != null) {
            callback.run(cached);
            return;
        }
        IO_QUEUE.postRunnable(() -> {
            final ArrayList<IosgramMusicProvider> active = new ArrayList<>();
            for (IosgramMusicProvider p : PROVIDERS) {
                if (!isProviderEnabled(p.id())) continue;
                final String tok = getToken(p.id());
                if (p.requiresToken() && TextUtils.isEmpty(tok)) continue;
                active.add(p);
            }
            final FederatedResult merged = new FederatedResult();
            if (active.isEmpty()) {
                AndroidUtilities.runOnUIThread(() -> callback.run(merged));
                return;
            }
            @SuppressWarnings("unchecked")
            final IosgramMusicProvider.SearchPage[] pages = new IosgramMusicProvider.SearchPage[active.size()];
            final String[] errors = new String[active.size()];
            final CountDownLatch latch = new CountDownLatch(active.size());
            for (int i = 0; i < active.size(); i++) {
                final int idx = i;
                final IosgramMusicProvider provider = active.get(i);
                final String tok = getToken(provider.id());
                SEARCH_POOL.execute(() -> {
                    try {
                        pages[idx] = provider.search(clean, 15, tok);
                    } catch (Throwable e) {
                        errors[idx] = e.getMessage();
                    } finally {
                        latch.countDown();
                    }
                });
            }
            try {
                latch.await(11, TimeUnit.SECONDS);
            } catch (InterruptedException ignore) {
            }
            // Interleave top hits from each enabled provider so all active sources are visible immediately
            int maxTracks = 0;
            int maxAlbums = 0;
            for (IosgramMusicProvider.SearchPage sp : pages) {
                if (sp != null) {
                    maxTracks = Math.max(maxTracks, sp.tracks.size());
                    maxAlbums = Math.max(maxAlbums, sp.albums.size());
                }
            }
            final LinkedHashMap<String, IosgramMusicTrack> dedupTracks = new LinkedHashMap<>();
            for (int row = 0; row < maxTracks; row++) {
                for (IosgramMusicProvider.SearchPage sp : pages) {
                    if (sp == null || row >= sp.tracks.size()) continue;
                    final IosgramMusicTrack tr = sp.tracks.get(row);
                    if (tr == null) continue;
                    registerTrack(tr);
                    final String sig = dedupSignature(tr.artist, tr.title, tr.durationSec);
                    if (!dedupTracks.containsKey(sig)) {
                        dedupTracks.put(sig, tr);
                    }
                }
            }
            merged.tracks.addAll(dedupTracks.values());

            final LinkedHashMap<String, IosgramMusicAlbum> dedupAlbums = new LinkedHashMap<>();
            for (int row = 0; row < maxAlbums; row++) {
                for (IosgramMusicProvider.SearchPage sp : pages) {
                    if (sp == null || row >= sp.albums.size()) continue;
                    final IosgramMusicAlbum al = sp.albums.get(row);
                    if (al == null) continue;
                    final String sig = (al.artist == null ? "" : al.artist.toLowerCase(Locale.ROOT).trim())
                        + "|" + (al.title == null ? "" : al.title.toLowerCase(Locale.ROOT).trim());
                    if (!dedupAlbums.containsKey(sig)) {
                        dedupAlbums.put(sig, al);
                    }
                }
            }
            merged.albums.addAll(dedupAlbums.values());

            if (merged.tracks.isEmpty() && merged.albums.isEmpty()) {
                for (String err : errors) {
                    if (!TextUtils.isEmpty(err)) {
                        merged.errorSummary = err;
                        break;
                    }
                }
            } else {
                searchCache.put(cacheKey, merged);
            }
            AndroidUtilities.runOnUIThread(() -> callback.run(merged));
        });
    }

    public static void resolveUrlAsync(String url, Utilities.Callback<FederatedResult> callback) {
        if (callback == null) return;
        IO_QUEUE.postRunnable(() -> {
            final FederatedResult res = new FederatedResult();
            for (IosgramMusicProvider p : PROVIDERS) {
                if (p.canResolveUrl(url)) {
                    try {
                        final IosgramMusicProvider.SearchPage page = p.resolveUrl(url.trim(), getToken(p.id()));
                        if (page != null) {
                            for (IosgramMusicTrack tr : page.tracks) registerTrack(tr);
                            res.tracks.addAll(page.tracks);
                            res.albums.addAll(page.albums);
                        }
                    } catch (Throwable e) {
                        res.errorSummary = e.getMessage();
                    }
                    break;
                }
            }
            AndroidUtilities.runOnUIThread(() -> callback.run(res));
        });
    }

    public static void fetchAlbumAsync(IosgramMusicAlbum stub, Utilities.Callback<IosgramMusicAlbum> callback) {
        if (callback == null || stub == null) return;
        if (!stub.tracks.isEmpty()) {
            for (IosgramMusicTrack tr : stub.tracks) registerTrack(tr);
            callback.run(stub);
            return;
        }
        IO_QUEUE.postRunnable(() -> {
            IosgramMusicAlbum result = stub;
            final IosgramMusicProvider p = get(stub.providerId);
            if (p != null) {
                try {
                    result = p.fetchAlbum(stub, getToken(p.id()));
                    if (result != null) {
                        for (IosgramMusicTrack tr : result.tracks) {
                            registerTrack(tr);
                        }
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
            final IosgramMusicAlbum finalAlbum = result != null ? result : stub;
            AndroidUtilities.runOnUIThread(() -> callback.run(finalAlbum));
        });
    }

    private static String dedupSignature(String artist, String title, int durSec) {
        final String a = artist == null ? "" : artist.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
        final String t = title == null ? "" : title.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
        final int bucket = durSec > 0 ? (durSec / 6) : 0;
        return a + ":" + t + ":" + bucket;
    }

    // ---- Stream resolution & cross-provider fallback --------------------------------------------------------

    public static IosgramMusicStream resolveStreamBlocking(IosgramMusicTrack track) throws IOException {
        if (track == null) throw new IOException("Null music track");
        final long did = track.ensureDocId();
        final IosgramMusicStream cached = streamCache.get(did);
        if (cached != null && !cached.isExpired()) {
            return cached;
        }
        final IosgramMusicProvider provider = get(track.providerId);
        if (provider == null) {
            throw new IOException("Unknown music provider: " + track.providerId);
        }
        final IosgramMusicStream resolved = provider.resolveStream(track, getToken(provider.id()));
        if (resolved != null && !TextUtils.isEmpty(resolved.streamUrl)) {
            track.isHls = resolved.isHls;
            track.mimeType = resolved.mimeType;
            streamCache.put(did, resolved);
            if (!resolved.isHls) {
                maybeCacheProgressiveInBackground(track, resolved);
            }
            return resolved;
        }
        throw new IOException("Empty stream URL from " + provider.displayName());
    }

    static IosgramMusicStream resolveCrossProviderFallback(IosgramMusicTrack sourceTrack, String skipProviderId) {
        if (sourceTrack == null || TextUtils.isEmpty(sourceTrack.title)) return null;
        final String q = (TextUtils.isEmpty(sourceTrack.artist) ? "" : (sourceTrack.artist + " - ")) + sourceTrack.title;
        final String[] order = {YouTubeMusicProvider.ID, SoundCloudProvider.ID};
        for (String pid : order) {
            if (pid.equals(skipProviderId)) continue;
            final IosgramMusicProvider p = get(pid);
            if (p == null) continue;
            try {
                final IosgramMusicProvider.SearchPage sp = p.search(q, 5, getToken(pid));
                if (sp == null || sp.tracks.isEmpty()) continue;
                IosgramMusicTrack best = sp.tracks.get(0);
                if (sourceTrack.durationSec > 0) {
                    int bestDiff = Integer.MAX_VALUE;
                    for (IosgramMusicTrack cand : sp.tracks) {
                        final int diff = Math.abs(cand.durationSec - sourceTrack.durationSec);
                        if (diff < bestDiff) {
                            bestDiff = diff;
                            best = cand;
                        }
                    }
                }
                final IosgramMusicStream s = p.resolveStream(best, getToken(pid));
                if (s != null && !TextUtils.isEmpty(s.streamUrl)) {
                    return s;
                }
            } catch (Throwable ignore) {
            }
        }
        return null;
    }

    // ---- 512 MB LRU Progressive Audio Disk Cache ------------------------------------------------------------

    private static File cacheDir;
    private static final ConcurrentHashMap<Long, Boolean> cachingInFlight = new ConcurrentHashMap<>();

    public static File audioCacheDir() {
        if (cacheDir == null) {
            cacheDir = new File(ApplicationLoader.applicationContext.getCacheDir(), "iosgram_music_audio");
            if (!cacheDir.exists()) cacheDir.mkdirs();
        }
        return cacheDir;
    }

    public static File getCachedAudioFile(long docId) {
        final File mp3 = new File(audioCacheDir(), Math.abs(docId) + ".audio");
        if (mp3.exists() && mp3.length() > 16_384) {
            mp3.setLastModified(System.currentTimeMillis());
            return mp3;
        }
        return null;
    }

    public static long getAudioCacheBytes() {
        final File[] files = audioCacheDir().listFiles();
        if (files == null) return 0L;
        long sum = 0L;
        for (File f : files) {
            if (f.isFile()) sum += f.length();
        }
        return sum;
    }

    public static void clearAudioCache() {
        final File[] files = audioCacheDir().listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isFile()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    private static void maybeCacheProgressiveInBackground(IosgramMusicTrack track, IosgramMusicStream stream) {
        if (track == null || stream == null || stream.isHls) return;
        final long did = track.ensureDocId();
        if (getCachedAudioFile(did) != null) return;
        if (cachingInFlight.putIfAbsent(did, Boolean.TRUE) != null) return;
        IO_QUEUE.postRunnable(() -> {
            HttpURLConnection conn = null;
            final File target = new File(audioCacheDir(), Math.abs(did) + ".audio");
            final File tmp = new File(audioCacheDir(), Math.abs(did) + ".tmp");
            try {
                conn = IosgramHttp.open(stream.streamUrl, 10000, 15000);
                conn.setInstanceFollowRedirects(true);
                for (Map.Entry<String, String> e : stream.headers.entrySet()) {
                    conn.setRequestProperty(e.getKey(), e.getValue());
                }
                final int code = conn.getResponseCode();
                if (code < 200 || code >= 300) return;
                final long len = conn.getContentLengthLong();
                if (len > 80L * 1024L * 1024L) return; // skip huge DJ mixes (>80 MB)
                try (InputStream in = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(tmp)) {
                    final byte[] buf = new byte[16384];
                    long written = 0;
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        fos.write(buf, 0, n);
                        written += n;
                        if (written > 80L * 1024L * 1024L) {
                            tmp.delete();
                            return;
                        }
                    }
                }
                if (tmp.length() > 16_384) {
                    tmp.renameTo(target);
                    trimAudioCacheIfNeeded();
                } else {
                    tmp.delete();
                }
            } catch (Throwable ignore) {
                tmp.delete();
            } finally {
                if (conn != null) conn.disconnect();
                cachingInFlight.remove(did);
            }
        });
    }

    private static void trimAudioCacheIfNeeded() {
        final File[] files = audioCacheDir().listFiles();
        if (files == null || files.length == 0) return;
        long total = 0L;
        for (File f : files) {
            if (f.isFile()) total += f.length();
        }
        if (total <= MAX_AUDIO_CACHE_BYTES) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        for (File f : files) {
            if (total <= (MAX_AUDIO_CACHE_BYTES * 85L) / 100L) break;
            if (f.isFile()) {
                final long len = f.length();
                if (f.delete()) total -= len;
            }
        }
    }
}
