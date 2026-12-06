package org.telegram.ui.iosgram.music;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.LruCache;

import org.json.JSONArray;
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
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Native Multi-Source Music Engine coordinator (YouTube Music, YouTube, SoundCloud, Yandex Music,
 * VK Music, Audius, Bandcamp). Zero Telegram bots:
 * <ul>
 *   <li>Federated parallel search on an idle-timeout thread pool (0 threads kept alive when idle);</li>
 *   <li>Android Keystore (AES-256-GCM) encrypted storage for OAuth tokens and session cookies;</li>
 *   <li>Proxy-aware HLS header/host registry for VK, SoundCloud, and YouTube HLS streams;</li>
 *   <li>Dedicated low-priority cancellable 512 MB LRU audio cache pool (never blocks search/save,
 *       delayed by 4 s so fast track skipping wastes zero bandwidth/battery).</li>
 * </ul>
 */
public final class IosgramMusicProviders {

    public static final long MAX_AUDIO_CACHE_BYTES = 512L * 1024L * 1024L;
    private static final long CACHE_DELAY_MS = 4_000L;
    private static final String PREF_NAME = "iosgram_music_providers";
    private static final String KEY_SAVED_TRACKS_FILE = "iosgram_native_tracks_v1.json";

    private static final List<IosgramMusicProvider> PROVIDERS = Collections.unmodifiableList(Arrays.asList(
        new YouTubeMusicProvider(),
        new YouTubeProvider(),
        new SoundCloudProvider(),
        new YandexMusicProvider(),
        new VkMusicProvider(),
        new AudiusProvider(),
        new BandcampProvider()
    ));

    private static final AtomicInteger SEARCH_TID = new AtomicInteger(1);
    private static final ThreadPoolExecutor SEARCH_POOL;
    private static final ThreadPoolExecutor CACHE_POOL;

    static {
        SEARCH_POOL = new ThreadPoolExecutor(
            0, 7, 30L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(),
            r -> {
                final Thread t = new Thread(r, "iosgramMusicSearch-" + SEARCH_TID.getAndIncrement());
                t.setPriority(Thread.NORM_PRIORITY - 1);
                return t;
            }
        );
        SEARCH_POOL.allowCoreThreadTimeOut(true);

        CACHE_POOL = new ThreadPoolExecutor(
            0, 1, 20L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(),
            r -> {
                final Thread t = new Thread(r, "iosgramMusicCache");
                t.setPriority(Thread.MIN_PRIORITY + 1);
                return t;
            }
        );
        CACHE_POOL.allowCoreThreadTimeOut(true);
    }

    private static final DispatchQueue IO_QUEUE = new DispatchQueue("iosgramMusicEngineIo");

    private static final ConcurrentHashMap<Long, IosgramMusicTrack> runtimeTracks = new ConcurrentHashMap<>();
    private static final LinkedHashMap<Long, IosgramMusicTrack> savedTracks = new LinkedHashMap<>();
    private static volatile boolean savedLoaded;

    private static final LruCache<Long, IosgramMusicStream> streamCache = new LruCache<>(64);
    private static final LruCache<String, FederatedResult> searchCache = new LruCache<>(24);
    private static final ConcurrentHashMap<String, String> lastAuthErrors = new ConcurrentHashMap<>();

    // Active HLS host -> HTTP headers registry so Media3 HlsMediaSource manifests/segments/keys use IosgramHttp
    private static final long HLS_HOST_TTL_MS = 60L * 60_000L;
    private static final class HlsHostEntry {
        final Map<String, String> headers;
        final long expiresAtMs;
        HlsHostEntry(Map<String, String> headers, long expiresAtMs) {
            this.headers = headers;
            this.expiresAtMs = expiresAtMs;
        }
    }
    private static final ConcurrentHashMap<String, HlsHostEntry> activeHlsHosts = new ConcurrentHashMap<>();

    public static final class FederatedResult {
        public final ArrayList<IosgramMusicTrack> tracks = new ArrayList<>();
        public final ArrayList<IosgramMusicAlbum> albums = new ArrayList<>();
        public final LinkedHashMap<String, String> providerErrors = new LinkedHashMap<>();
        public String errorSummary;
    }

    private IosgramMusicProviders() {
    }

    static SharedPreferences prefs() {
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

    public static String displayNameFor(String providerId) {
        final IosgramMusicProvider p = get(providerId);
        if (p != null) return p.displayName();
        return providerId != null ? providerId : "";
    }

    public static boolean isProviderEnabled(String providerId) {
        if (TextUtils.isEmpty(providerId)) return false;
        final String id = providerId.toLowerCase(Locale.ROOT);
        return prefs().getBoolean("enabled_" + id, true);
    }

    public static void setProviderEnabled(String providerId, boolean enabled) {
        if (TextUtils.isEmpty(providerId)) return;
        prefs().edit().putBoolean("enabled_" + providerId.toLowerCase(Locale.ROOT), enabled).apply();
        searchCache.evictAll();
    }

    public static String getToken(String providerId) {
        return IosgramMusicTokenStore.get(providerId);
    }

    public static boolean hasToken(String providerId) {
        return IosgramMusicTokenStore.has(providerId);
    }

    public static boolean setToken(String providerId, String token) {
        if (TextUtils.isEmpty(providerId)) return false;
        final String id = providerId.toLowerCase(Locale.ROOT);
        final boolean ok = IosgramMusicTokenStore.set(id, token);
        lastAuthErrors.remove(id);
        streamCache.evictAll();
        searchCache.evictAll();
        return ok;
    }

    public static String getLastAuthError(String providerId) {
        if (TextUtils.isEmpty(providerId)) return null;
        return lastAuthErrors.get(providerId.toLowerCase(Locale.ROOT));
    }

    static void recordAuthError(String providerId, String message) {
        if (TextUtils.isEmpty(providerId)) return;
        if (TextUtils.isEmpty(message)) {
            lastAuthErrors.remove(providerId.toLowerCase(Locale.ROOT));
        } else {
            lastAuthErrors.put(providerId.toLowerCase(Locale.ROOT), message);
        }
    }

    static void clearAuthError(String providerId) {
        if (!TextUtils.isEmpty(providerId)) {
            lastAuthErrors.remove(providerId.toLowerCase(Locale.ROOT));
        }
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
            if (!p.requiresToken() || hasToken(p.id())) {
                return true;
            }
        }
        return false;
    }

    public static void trimMemory() {
        searchCache.evictAll();
        // Keep active savedTracks, drop bloated transient search tracks (> 256)
        if (runtimeTracks.size() > 256) {
            runtimeTracks.clear();
            synchronized (savedTracks) {
                runtimeTracks.putAll(savedTracks);
            }
        }
        pruneExpiredHlsHosts();
    }

    // ---- Active HLS host/header routing for proxy-safe Media3 playback --------------------------------------

    private static String extractHost(String url) {
        if (TextUtils.isEmpty(url)) return null;
        try {
            final String host = Uri.parse(url).getHost();
            return TextUtils.isEmpty(host) ? null : host.toLowerCase(Locale.ROOT);
        } catch (Throwable ignore) {
            return null;
        }
    }

    public static void registerActiveHlsStream(IosgramMusicStream stream) {
        if (stream == null || !stream.isHls || TextUtils.isEmpty(stream.streamUrl)) return;
        final String host = extractHost(stream.streamUrl);
        if (host == null) return;
        pruneExpiredHlsHosts();
        final Map<String, String> copy = Collections.unmodifiableMap(new HashMap<>(stream.headers));
        activeHlsHosts.put(host, new HlsHostEntry(copy, SystemClock.elapsedRealtime() + HLS_HOST_TTL_MS));
    }

    static void registerHlsRedirectHost(String url, Map<String, String> headers) {
        final String host = extractHost(url);
        if (host == null) return;
        final Map<String, String> copy = headers != null
            ? Collections.unmodifiableMap(new HashMap<>(headers))
            : Collections.emptyMap();
        activeHlsHosts.put(host, new HlsHostEntry(copy, SystemClock.elapsedRealtime() + HLS_HOST_TTL_MS));
    }

    public static boolean isRegisteredHlsUrl(String url) {
        if (activeHlsHosts.isEmpty() || TextUtils.isEmpty(url)) return false;
        final String host = extractHost(url);
        if (host == null) return false;
        final HlsHostEntry e = activeHlsHosts.get(host);
        if (e == null) return false;
        if (SystemClock.elapsedRealtime() > e.expiresAtMs) {
            activeHlsHosts.remove(host, e);
            return false;
        }
        return true;
    }

    static Map<String, String> headersForHlsUrl(String url) {
        if (activeHlsHosts.isEmpty() || TextUtils.isEmpty(url)) return null;
        final String host = extractHost(url);
        if (host == null) return null;
        final HlsHostEntry e = activeHlsHosts.get(host);
        if (e == null) return null;
        if (SystemClock.elapsedRealtime() > e.expiresAtMs) {
            activeHlsHosts.remove(host, e);
            return null;
        }
        return e.headers;
    }

    public static void clearActiveHlsStreams() {
        activeHlsHosts.clear();
    }

    private static void pruneExpiredHlsHosts() {
        if (activeHlsHosts.isEmpty()) return;
        final long now = SystemClock.elapsedRealtime();
        for (Map.Entry<String, HlsHostEntry> e : activeHlsHosts.entrySet()) {
            if (e.getValue() == null || now > e.getValue().expiresAtMs) {
                activeHlsHosts.remove(e.getKey());
            }
        }
        if (activeHlsHosts.size() > 24) {
            activeHlsHosts.clear();
        }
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
            final long len = f.length();
            if (len <= 0L) return;
            final byte[] data = new byte[(int) Math.min(len, 8 * 1024 * 1024L)];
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
                //noinspection ResultOfMethodCallIgnored
                tmp.renameTo(target);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    // ---- Federated search, direct link import & personal library import -------------------------------------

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
                        clearAuthError(provider.id());
                    } catch (IosgramMusicProvider.AuthException ae) {
                        errors[idx] = provider.displayName() + ": " + ae.getMessage();
                        recordAuthError(provider.id(), ae.getMessage());
                    } catch (Throwable e) {
                        errors[idx] = provider.displayName() + ": " + (e.getMessage() != null ? e.getMessage() : "error");
                    } finally {
                        latch.countDown();
                    }
                });
            }
            try {
                latch.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException ignore) {
            }

            int maxTracks = 0;
            int maxAlbums = 0;
            for (int i = 0; i < active.size(); i++) {
                final IosgramMusicProvider.SearchPage sp = pages[i];
                if (sp != null) {
                    maxTracks = Math.max(maxTracks, sp.tracks.size());
                    maxAlbums = Math.max(maxAlbums, sp.albums.size());
                } else if (!TextUtils.isEmpty(errors[i])) {
                    merged.providerErrors.put(active.get(i).id(), errors[i]);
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
                    final IosgramMusicTrack prev = dedupTracks.get(sig);
                    // Prefer non-preview full tracks over preview stubs when deduplicating
                    if (prev == null || (prev.isPreview && !tr.isPreview)) {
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
                        clearAuthError(p.id());
                        if (page != null) {
                            for (IosgramMusicTrack tr : page.tracks) registerTrack(tr);
                            res.tracks.addAll(page.tracks);
                            res.albums.addAll(page.albums);
                        }
                    } catch (IosgramMusicProvider.AuthException ae) {
                        recordAuthError(p.id(), ae.getMessage());
                        res.errorSummary = ae.getMessage();
                    } catch (Throwable e) {
                        res.errorSummary = e.getMessage();
                    }
                    break;
                }
            }
            AndroidUtilities.runOnUIThread(() -> callback.run(res));
        });
    }

    public static void fetchUserLibraryAsync(String providerId, int limit, Utilities.Callback<FederatedResult> callback) {
        if (callback == null) return;
        final IosgramMusicProvider p = get(providerId);
        if (p == null || !p.capabilities().contains(IosgramMusicProvider.Capability.USER_LIBRARY)) {
            callback.run(new FederatedResult());
            return;
        }
        IO_QUEUE.postRunnable(() -> {
            final FederatedResult res = new FederatedResult();
            try {
                final String tok = getToken(p.id());
                final IosgramMusicProvider.SearchPage page = p.fetchUserLibrary(tok, limit);
                clearAuthError(p.id());
                if (page != null) {
                    for (IosgramMusicTrack tr : page.tracks) registerTrack(tr);
                    res.tracks.addAll(page.tracks);
                    res.albums.addAll(page.albums);
                }
            } catch (IosgramMusicProvider.AuthException ae) {
                recordAuthError(p.id(), ae.getMessage());
                res.errorSummary = ae.getMessage();
            } catch (Throwable e) {
                res.errorSummary = e.getMessage();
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

    public static void invalidateStreamCache(long docId) {
        streamCache.remove(docId);
    }

    public static IosgramMusicStream resolveStreamBlocking(IosgramMusicTrack track) throws IOException {
        return resolveStreamBlocking(track, false);
    }

    public static IosgramMusicStream resolveStreamBlocking(IosgramMusicTrack track, boolean forceRefresh) throws IOException {
        if (track == null) throw new IOException("Null music track");
        final long did = track.ensureDocId();
        if (!forceRefresh) {
            final IosgramMusicStream cached = streamCache.get(did);
            if (cached != null && !cached.isExpired()) {
                return cached;
            }
        }
        final IosgramMusicProvider provider = get(track.providerId);
        if (provider == null) {
            throw new IOException("Unknown music provider: " + track.providerId);
        }
        final IosgramMusicStream resolved;
        try {
            resolved = provider.resolveStream(track, getToken(provider.id()));
            clearAuthError(provider.id());
        } catch (IosgramMusicProvider.AuthException ae) {
            recordAuthError(provider.id(), ae.getMessage());
            throw ae;
        }
        if (resolved != null && !TextUtils.isEmpty(resolved.streamUrl)) {
            track.isHls = resolved.isHls;
            track.mimeType = resolved.mimeType;
            streamCache.put(did, resolved);
            if (resolved.isHls) {
                registerActiveHlsStream(resolved);
            } else {
                scheduleCacheProgressiveInBackground(track, resolved);
            }
            return resolved;
        }
        throw new IOException("Empty stream URL from " + provider.displayName());
    }

    static IosgramMusicStream resolveCrossProviderFallback(IosgramMusicTrack sourceTrack, String skipProviderId) {
        if (sourceTrack == null || TextUtils.isEmpty(sourceTrack.title)) return null;
        final String q = (TextUtils.isEmpty(sourceTrack.artist) ? "" : (sourceTrack.artist + " - ")) + sourceTrack.title;
        final String[] order = {YouTubeMusicProvider.ID, SoundCloudProvider.ID, AudiusProvider.ID, YouTubeProvider.ID};
        for (String pid : order) {
            if (pid.equals(skipProviderId)) continue;
            final IosgramMusicProvider p = get(pid);
            if (p == null) continue;
            try {
                final IosgramMusicProvider.SearchPage sp = p.search(q, 5, getToken(pid));
                if (sp == null || sp.tracks.isEmpty()) continue;
                IosgramMusicTrack best = null;
                int bestDiff = Integer.MAX_VALUE;
                for (IosgramMusicTrack cand : sp.tracks) {
                    if (cand == null || cand.isPreview) continue;
                    final int diff = sourceTrack.durationSec > 0
                        ? Math.abs(cand.durationSec - sourceTrack.durationSec)
                        : 0;
                    if (diff < bestDiff) {
                        bestDiff = diff;
                        best = cand;
                    }
                }
                if (best == null) best = sp.tracks.get(0);
                // Reject wildly mismatched durations (> 45s off for normal tracks)
                if (sourceTrack.durationSec > 45 && best.durationSec > 0 && bestDiff > 45) continue;
                final IosgramMusicStream s = p.resolveStream(best, getToken(pid));
                if (s != null && !TextUtils.isEmpty(s.streamUrl) && !best.isPreview) {
                    return s;
                }
            } catch (Throwable ignore) {
            }
        }
        return null;
    }

    // ---- 512 MB LRU Progressive Audio Disk Cache (dedicated pool, 4 s skip-safe delay) ----------------------

    private static File cacheDir;
    private static final ConcurrentHashMap<Long, Boolean> cachingInFlight = new ConcurrentHashMap<>();
    private static final AtomicLong cacheGeneration = new AtomicLong(0);
    private static Runnable pendingCacheRunnable;

    public static File audioCacheDir() {
        if (cacheDir == null) {
            cacheDir = new File(ApplicationLoader.applicationContext.getCacheDir(), "iosgram_music_audio");
            if (!cacheDir.exists()) //noinspection ResultOfMethodCallIgnored
                cacheDir.mkdirs();
        }
        return cacheDir;
    }

    public static File getCachedAudioFile(long docId) {
        final File mp3 = new File(audioCacheDir(), Math.abs(docId) + ".audio");
        if (mp3.exists() && mp3.length() > 16_384) {
            //noinspection ResultOfMethodCallIgnored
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
            if (f.isFile() && f.getName().endsWith(".audio")) sum += f.length();
        }
        return sum;
    }

    public static void getAudioCacheBytesAsync(Utilities.Callback<Long> callback) {
        if (callback == null) return;
        IO_QUEUE.postRunnable(() -> {
            final long bytes = getAudioCacheBytes();
            AndroidUtilities.runOnUIThread(() -> callback.run(bytes));
        });
    }

    public static void clearAudioCache() {
        cancelPendingCache();
        final File[] files = audioCacheDir().listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isFile()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    public static void clearAudioCacheAsync(Runnable done) {
        cancelPendingCache();
        IO_QUEUE.postRunnable(() -> {
            clearAudioCache();
            if (done != null) {
                AndroidUtilities.runOnUIThread(done);
            }
        });
    }

    public static void cancelPendingCache() {
        cacheGeneration.incrementAndGet();
        synchronized (IosgramMusicProviders.class) {
            if (pendingCacheRunnable != null) {
                AndroidUtilities.cancelRunOnUIThread(pendingCacheRunnable);
                pendingCacheRunnable = null;
            }
        }
    }

    private static void scheduleCacheProgressiveInBackground(IosgramMusicTrack track, IosgramMusicStream stream) {
        if (track == null || stream == null || stream.isHls || track.isPreview) return;
        final long did = track.ensureDocId();
        if (getCachedAudioFile(did) != null) return;
        final long gen = cacheGeneration.incrementAndGet();
        final Runnable task = () -> startCacheDownload(did, stream, gen);
        synchronized (IosgramMusicProviders.class) {
            if (pendingCacheRunnable != null) {
                AndroidUtilities.cancelRunOnUIThread(pendingCacheRunnable);
            }
            pendingCacheRunnable = task;
        }
        AndroidUtilities.runOnUIThread(task, CACHE_DELAY_MS);
    }

    private static void startCacheDownload(long did, IosgramMusicStream stream, long gen) {
        if (cacheGeneration.get() != gen) return;
        if (getCachedAudioFile(did) != null) return;
        if (cachingInFlight.putIfAbsent(did, Boolean.TRUE) != null) return;
        CACHE_POOL.execute(() -> {
            HttpURLConnection conn = null;
            final File target = new File(audioCacheDir(), Math.abs(did) + ".audio");
            final File tmp = new File(audioCacheDir(), Math.abs(did) + ".tmp");
            try {
                if (cacheGeneration.get() != gen) return;
                conn = IosgramHttp.open(stream.streamUrl, 10000, 15000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", IosgramMusicNet.DEFAULT_UA);
                for (Map.Entry<String, String> e : stream.headers.entrySet()) {
                    conn.setRequestProperty(e.getKey(), e.getValue());
                }
                final int code = conn.getResponseCode();
                if (code < 200 || code >= 300) return;
                final long len = conn.getContentLengthLong();
                if (len > 80L * 1024L * 1024L) return;
                try (InputStream in = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(tmp)) {
                    final byte[] buf = new byte[16384];
                    long written = 0;
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        if (cacheGeneration.get() != gen) {
                            //noinspection ResultOfMethodCallIgnored
                            tmp.delete();
                            return;
                        }
                        fos.write(buf, 0, n);
                        written += n;
                        if (written > 80L * 1024L * 1024L) {
                            //noinspection ResultOfMethodCallIgnored
                            tmp.delete();
                            return;
                        }
                    }
                }
                if (tmp.length() > 16_384 && cacheGeneration.get() == gen) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.renameTo(target);
                    trimAudioCacheIfNeeded();
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
            } catch (Throwable ignore) {
                //noinspection ResultOfMethodCallIgnored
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
