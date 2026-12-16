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
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.iosgram.IosgramHttp;
import org.telegram.ui.iosgram.IosgramMusicLibrary;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Native Multi-Source Music Engine coordinator (YouTube Music, YouTube, SoundCloud, Yandex Music,
 * VK Music, Audius, Bandcamp). Zero Telegram bots, strict source isolation:
 * <ul>
 *   <li>Single-provider catalog search with monotonic {@code sessionId} guards and aggressive
 *       {@link Future#cancel(boolean)} cancellation so switching providers never leaks stale results;</li>
 *   <li>Explicit multi-source federated mode ({@link #SCOPE_ALL}) only when selected by the user;</li>
 *   <li>Zero Telegram chat/channel leakage in catalog search (Telegram audio search defaults to OFF
 *       and is confined strictly to its own explicit {@link #SCOPE_TELEGRAM} tab when enabled);</li>
 *   <li>No silent cross-provider stream substitution by default ({@link #allowCrossProviderFallback()}
 *       defaults to {@code false}); 30 s preview tracks are flagged honestly via {@link PlaybackListener};</li>
 *   <li>Android Keystore (AES-256-GCM) encrypted token store, proxy-routed HLS host registry, and
 *       skip-safe 512 MB LRU progressive audio cache (never caches 30 s preview snippets).</li>
 * </ul>
 */
public final class IosgramMusicProviders {

    public static final String SCOPE_ALL = "all";
    public static final String SCOPE_LIBRARY = "library";
    public static final String SCOPE_TELEGRAM = "telegram";

    public static final long MAX_AUDIO_CACHE_BYTES = 512L * 1024L * 1024L;
    private static final long CACHE_DELAY_MS = 600L;
    private static final long SEARCH_CACHE_TTL_MS = 5L * 60_000L;
    private static final String PREF_NAME = "iosgram_music_providers";
    private static final String KEY_SAVED_TRACKS_FILE = "iosgram_native_tracks_v1.json";
    private static final String KEY_SELECTED_SCOPE = "selected_search_scope_v2";
    private static final String KEY_TG_CHANNEL_SEARCH = "tg_channel_search_v2";
    private static final String KEY_CROSS_FALLBACK = "allow_cross_provider_fallback_v1";

    private static final List<IosgramMusicProvider> PROVIDERS = Collections.unmodifiableList(Arrays.asList(
        new YouTubeMusicProvider(),
        new SoundCloudProvider(),
        new YandexMusicProvider(),
        new VkMusicProvider(),
        new YouTubeProvider(),
        new AudiusProvider(),
        new BandcampProvider()
    ));

    private static final AtomicInteger SEARCH_TID = new AtomicInteger(1);
    private static final AtomicInteger RESOLVE_TID = new AtomicInteger(1);
    private static final ThreadPoolExecutor SEARCH_POOL;
    private static final ThreadPoolExecutor CACHE_POOL;
    private static final ThreadPoolExecutor RESOLVE_POOL;
    private static final Object RESOLVE_LOCK = new Object();
    private static Future<?> activeResolveFuture;
    private static volatile long activeResolvingDocId = 0L;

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

        RESOLVE_POOL = new ThreadPoolExecutor(
            0, 3, 25L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(),
            r -> {
                final Thread t = new Thread(r, "iosgramMusicResolve-" + RESOLVE_TID.getAndIncrement());
                t.setPriority(Thread.NORM_PRIORITY);
                return t;
            }
        );
        RESOLVE_POOL.allowCoreThreadTimeOut(true);
    }

    /**
     * Submits an async stream resolution job on a dedicated pool, immediately interrupting any previous
     * in-flight resolve so switching tracks never queues behind a slow track on Utilities.globalQueue.
     */
    public static void submitStreamResolve(long docId, Runnable task) {
        if (task == null) return;
        synchronized (RESOLVE_LOCK) {
            if (activeResolveFuture != null && !activeResolveFuture.isDone()) {
                activeResolveFuture.cancel(true);
            }
            activeResolvingDocId = docId;
            activeResolveFuture = RESOLVE_POOL.submit(() -> {
                try {
                    task.run();
                } finally {
                    if (activeResolvingDocId == docId) {
                        activeResolvingDocId = 0L;
                    }
                }
            });
        }
    }

    public static void cancelActiveStreamResolve() {
        synchronized (RESOLVE_LOCK) {
            if (activeResolveFuture != null && !activeResolveFuture.isDone()) {
                activeResolveFuture.cancel(true);
            }
            activeResolveFuture = null;
            activeResolvingDocId = 0L;
        }
    }

    public static boolean isResolvingStream(long docId) {
        return docId != 0L && activeResolvingDocId == docId;
    }

    public static void runYouTubeDiagnosticsAsync(Utilities.Callback<String> callback) {
        if (callback == null) return;
        SEARCH_POOL.submit(() -> {
            final String report = YouTubeMusicProvider.runDiagnostics();
            AndroidUtilities.runOnUIThread(() -> callback.run(report));
        });
    }

    /** Backfills real duration into a synthetic iosmusic:// MessageObject when search omitted lengthSeconds. */
    /** Returns cached duration (seconds) from runtimeTracks when MessageObject's own audioAttr still holds stub 1s. */
    public static int lookupKnownDuration(org.telegram.messenger.MessageObject mo) {
        if (mo == null) return 0;
        final org.telegram.tgnet.TLRPC.Document doc = mo.getDocument();
        if (doc == null) return 0;
        final IosgramMusicTrack rt = runtimeTracks.get(doc.id);
        return rt != null && rt.durationSec > 1 ? rt.durationSec : 0;
    }

    public static void backfillMessageDuration(org.telegram.messenger.MessageObject mo, int durationSec) {
        if (mo == null || durationSec <= 1) return;
        final org.telegram.tgnet.TLRPC.Document doc = mo.getDocument();
        if (doc == null || doc.attributes == null) return;
        boolean changed = false;
        for (int i = 0; i < doc.attributes.size(); i++) {
            final org.telegram.tgnet.TLRPC.DocumentAttribute attr = doc.attributes.get(i);
            if (attr instanceof org.telegram.tgnet.TLRPC.TL_documentAttributeAudio) {
                final org.telegram.tgnet.TLRPC.TL_documentAttributeAudio a =
                    (org.telegram.tgnet.TLRPC.TL_documentAttributeAudio) attr;
                if (a.duration <= 1 || Math.abs(a.duration - durationSec) > 3) {
                    a.duration = durationSec;
                    changed = true;
                }
            }
        }
        if (mo.audioPlayerDuration <= 1 || Math.abs(mo.audioPlayerDuration - durationSec) > 3) {
            mo.audioPlayerDuration = durationSec;
            changed = true;
        }
        if (changed) {
            if (doc.size <= 0) {
                doc.size = Math.max(256_000L, durationSec * 24_000L);
            }
            final IosgramMusicTrack rt = runtimeTracks.get(doc.id);
            if (rt != null && rt.durationSec <= 1) {
                rt.durationSec = durationSec;
            }
            final int acc = mo.currentAccount;
            final int mid = mo.getId();
            final float prog = mo.audioProgress;
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                try {
                    org.telegram.messenger.NotificationCenter.getInstance(acc)
                        .postNotificationName(org.telegram.messenger.NotificationCenter.messagePlayingProgressDidChanged, mid, prog);
                } catch (Throwable ignore) {}
            });
        }
    }

    /** Marks the active YouTube client profile in cooldown if ExoPlayer reports a 403/410 stream failure. */
    public static void notePlaybackFailure(IosgramMusicTrack track, Throwable error) {
        if (track == null) return;
        final long did = track.ensureDocId();
        final IosgramMusicStream cached = streamCache.get(did);
        if (cached != null && !TextUtils.isEmpty(cached.resolvedClientProfile)) {
            final String msg = error != null && error.getMessage() != null ? error.getMessage() : "";
            final int code = msg.contains("403") ? 403 : (msg.contains("410") ? 410 : 0);
            if (code != 0) {
                YouTubeMusicProvider.noteClientMediaFailure(cached.resolvedClientProfile, code);
            }
        }
        invalidateStreamCache(did);
    }

    private static final DispatchQueue IO_QUEUE = new DispatchQueue("iosgramMusicEngineIo");

    private static final ConcurrentHashMap<Long, IosgramMusicTrack> runtimeTracks = new ConcurrentHashMap<>();
    private static final LinkedHashMap<Long, IosgramMusicTrack> savedTracks = new LinkedHashMap<>();
    private static volatile boolean savedLoaded;

    private static final LruCache<Long, IosgramMusicStream> streamCache = new LruCache<>(64);
    private static final LruCache<String, CachedSearchEntry> searchCache = new LruCache<>(48);
    private static final ConcurrentHashMap<String, String> lastAuthErrors = new ConcurrentHashMap<>();

    // Session ID & cancellation registry for instantaneous provider switching
    private static final AtomicLong activeSearchSessionId = new AtomicLong(0);
    private static final ConcurrentHashMap<Long, CopyOnWriteArrayList<Future<?>>> sessionFutures = new ConcurrentHashMap<>();

    // Playback event listeners (preview playback warnings & honest stream resolution failure notices)
    public interface PlaybackListener {
        void onStreamPreview(IosgramMusicTrack track, IosgramMusicStream stream);
        void onStreamError(IosgramMusicTrack track, IosgramMusicProvider.ErrorKind kind, String message);
    }
    private static final CopyOnWriteArrayList<PlaybackListener> playbackListeners = new CopyOnWriteArrayList<>();

    private static final class CachedSearchEntry {
        final FederatedResult result;
        final long storedAtElapsedMs;
        CachedSearchEntry(FederatedResult result) {
            this.result = result;
            this.storedAtElapsedMs = SystemClock.elapsedRealtime();
        }
        boolean isExpired() {
            return SystemClock.elapsedRealtime() - storedAtElapsedMs > SEARCH_CACHE_TTL_MS;
        }
    }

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
        public long sessionId;
        public String scope;
        public IosgramMusicProvider.SearchCategory category = IosgramMusicProvider.SearchCategory.ALL;
        public boolean isAppendPage;
        public String nextCursor;
        public boolean hasMore;
        public final ArrayList<IosgramMusicTrack> tracks = new ArrayList<>();
        public final ArrayList<IosgramMusicAlbum> albums = new ArrayList<>();
        public final ArrayList<IosgramMusicAlbum> playlists = new ArrayList<>();
        public final ArrayList<IosgramMusicArtist> artists = new ArrayList<>();
        public final LinkedHashMap<String, String> providerErrors = new LinkedHashMap<>();
        public IosgramMusicProvider.ErrorKind errorKind = IosgramMusicProvider.ErrorKind.NONE;
        public String errorSummary;

        public boolean isEmpty() {
            return tracks.isEmpty() && albums.isEmpty() && playlists.isEmpty() && artists.isEmpty();
        }
    }

    public static final class AlbumFetchResult {
        public final IosgramMusicAlbum album;
        public final IosgramMusicProvider.ErrorKind errorKind;
        public final String errorMessage;
        AlbumFetchResult(IosgramMusicAlbum album, IosgramMusicProvider.ErrorKind kind, String errorMessage) {
            this.album = album;
            this.errorKind = kind != null ? kind : IosgramMusicProvider.ErrorKind.NONE;
            this.errorMessage = errorMessage;
        }
    }

    public static final class ArtistFetchResult {
        public final IosgramMusicArtist artist;
        public final IosgramMusicProvider.ErrorKind errorKind;
        public final String errorMessage;
        ArtistFetchResult(IosgramMusicArtist artist, IosgramMusicProvider.ErrorKind kind, String errorMessage) {
            this.artist = artist;
            this.errorKind = kind != null ? kind : IosgramMusicProvider.ErrorKind.NONE;
            this.errorMessage = errorMessage;
        }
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
        if (SCOPE_ALL.equals(providerId)) return LocaleController.getString(R.string.IosMusicAllSources);
        if (SCOPE_LIBRARY.equals(providerId)) return LocaleController.getString(R.string.IosMusicLibrarySource);
        if (SCOPE_TELEGRAM.equals(providerId)) return LocaleController.getString(R.string.IosMusicTelegramSource);
        final IosgramMusicProvider p = get(providerId);
        if (p != null) return p.displayName();
        return providerId != null ? providerId : "";
    }

    public static String getSelectedSearchScope() {
        final String saved = prefs().getString(KEY_SELECTED_SCOPE, YouTubeMusicProvider.ID);
        if (SCOPE_ALL.equals(saved) || SCOPE_LIBRARY.equals(saved)) return saved;
        if (SCOPE_TELEGRAM.equals(saved) && telegramChannelSearchEnabled()) return saved;
        final IosgramMusicProvider p = get(saved);
        if (p != null && isProviderEnabled(p.id())) return p.id();
        for (IosgramMusicProvider cand : PROVIDERS) {
            if (isProviderEnabled(cand.id())) return cand.id();
        }
        return SCOPE_LIBRARY;
    }

    public static void setSelectedSearchScope(String scope) {
        if (TextUtils.isEmpty(scope)) return;
        prefs().edit().putString(KEY_SELECTED_SCOPE, scope.trim().toLowerCase(Locale.ROOT)).apply();
    }

    public static boolean isProviderEnabled(String providerId) {
        if (TextUtils.isEmpty(providerId)) return false;
        return prefs().getBoolean("enabled_" + providerId.toLowerCase(Locale.ROOT), true);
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

    /** OFF by default so Telegram chats/messages/channels NEVER leak into music catalog search. */
    public static boolean telegramChannelSearchEnabled() {
        return prefs().getBoolean(KEY_TG_CHANNEL_SEARCH, false);
    }

    public static void setTelegramChannelSearchEnabled(boolean enabled) {
        prefs().edit().putBoolean(KEY_TG_CHANNEL_SEARCH, enabled).apply();
    }

    /** OFF by default for strict single-source isolation (no silent cross-provider stream switching). */
    public static boolean allowCrossProviderFallback() {
        return prefs().getBoolean(KEY_CROSS_FALLBACK, false);
    }

    public static void setAllowCrossProviderFallback(boolean enabled) {
        prefs().edit().putBoolean(KEY_CROSS_FALLBACK, enabled).apply();
        streamCache.evictAll();
    }

    public static void addPlaybackListener(PlaybackListener l) {
        if (l != null && !playbackListeners.contains(l)) playbackListeners.add(l);
    }

    public static void removePlaybackListener(PlaybackListener l) {
        if (l != null) playbackListeners.remove(l);
    }

    public static void notifyStreamPreview(IosgramMusicTrack track, IosgramMusicStream stream) {
        if (track == null || stream == null || !stream.isPreview) return;
        AndroidUtilities.runOnUIThread(() -> {
            for (PlaybackListener l : playbackListeners) {
                try {
                    l.onStreamPreview(track, stream);
                } catch (Throwable ignore) {
                }
            }
        });
    }

    public static void notifyStreamError(IosgramMusicTrack track, Throwable error) {
        final String providerName = track != null ? displayNameFor(track.providerId) : "";
        final IosgramMusicProvider.ProviderException pe = IosgramMusicNet.classifyError(error, providerName);
        AndroidUtilities.runOnUIThread(() -> {
            for (PlaybackListener l : playbackListeners) {
                try {
                    l.onStreamError(track, pe.kind, pe.getMessage());
                } catch (Throwable ignore) {
                }
            }
        });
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

    /** Returns genuinely supported search categories for {@code scope} (never fakes unsupported tabs). */
    public static ArrayList<IosgramMusicProvider.SearchCategory> categoriesForScope(String scope) {
        final ArrayList<IosgramMusicProvider.SearchCategory> out = new ArrayList<>();
        out.add(IosgramMusicProvider.SearchCategory.ALL);
        if (SCOPE_LIBRARY.equals(scope)) {
            out.add(IosgramMusicProvider.SearchCategory.TRACKS);
            out.add(IosgramMusicProvider.SearchCategory.ALBUMS);
            out.add(IosgramMusicProvider.SearchCategory.PLAYLISTS);
            out.add(IosgramMusicProvider.SearchCategory.ARTISTS);
            return out;
        }
        if (SCOPE_TELEGRAM.equals(scope)) {
            out.add(IosgramMusicProvider.SearchCategory.TRACKS);
            return out;
        }
        if (SCOPE_ALL.equals(scope)) {
            boolean hasTracks = false, hasAlbums = false, hasPlaylists = false, hasArtists = false;
            for (IosgramMusicProvider p : PROVIDERS) {
                if (!isProviderEnabled(p.id())) continue;
                if (p.requiresToken() && !hasToken(p.id())) continue;
                hasTracks |= p.supportsCategory(IosgramMusicProvider.SearchCategory.TRACKS);
                hasAlbums |= p.supportsCategory(IosgramMusicProvider.SearchCategory.ALBUMS);
                hasPlaylists |= p.supportsCategory(IosgramMusicProvider.SearchCategory.PLAYLISTS);
                hasArtists |= p.supportsCategory(IosgramMusicProvider.SearchCategory.ARTISTS);
            }
            if (hasTracks) out.add(IosgramMusicProvider.SearchCategory.TRACKS);
            if (hasAlbums) out.add(IosgramMusicProvider.SearchCategory.ALBUMS);
            if (hasPlaylists) out.add(IosgramMusicProvider.SearchCategory.PLAYLISTS);
            if (hasArtists) out.add(IosgramMusicProvider.SearchCategory.ARTISTS);
            return out;
        }
        final IosgramMusicProvider p = get(scope);
        if (p != null) {
            if (p.supportsCategory(IosgramMusicProvider.SearchCategory.TRACKS)) out.add(IosgramMusicProvider.SearchCategory.TRACKS);
            if (p.supportsCategory(IosgramMusicProvider.SearchCategory.ALBUMS)) out.add(IosgramMusicProvider.SearchCategory.ALBUMS);
            if (p.supportsCategory(IosgramMusicProvider.SearchCategory.PLAYLISTS)) out.add(IosgramMusicProvider.SearchCategory.PLAYLISTS);
            if (p.supportsCategory(IosgramMusicProvider.SearchCategory.ARTISTS)) out.add(IosgramMusicProvider.SearchCategory.ARTISTS);
        }
        return out;
    }

    public static void clearSearchCache() {
        searchCache.evictAll();
    }

    public static void trimMemory() {
        searchCache.evictAll();
        if (runtimeTracks.size() > 256) {
            runtimeTracks.clear();
            synchronized (savedTracks) {
                runtimeTracks.putAll(savedTracks);
            }
        }
        pruneExpiredHlsHosts();
    }

    // ---- Search Session Cancellation -----------------------------------------------------------------------

    /** Starts a fresh search session ID and immediately cancels all in-flight HTTP tasks from prior sessions. */
    public static long beginNewSearchSession() {
        final long next = activeSearchSessionId.incrementAndGet();
        cancelSessionsOlderThan(next);
        return next;
    }

    public static void cancelAllActiveSearches() {
        final long next = activeSearchSessionId.incrementAndGet();
        cancelSessionsOlderThan(next);
    }

    public static long currentSearchSessionId() {
        return activeSearchSessionId.get();
    }

    private static void cancelSessionsOlderThan(long keepSessionId) {
        for (Map.Entry<Long, CopyOnWriteArrayList<Future<?>>> entry : sessionFutures.entrySet()) {
            if (entry.getKey() < keepSessionId) {
                final CopyOnWriteArrayList<Future<?>> list = sessionFutures.remove(entry.getKey());
                if (list != null) {
                    for (Future<?> f : list) {
                        if (f != null && !f.isDone()) {
                            f.cancel(true);
                        }
                    }
                }
            }
        }
    }

    private static void trackFuture(long sessionId, Future<?> future) {
        if (future == null) return;
        if (activeSearchSessionId.get() != sessionId) {
            future.cancel(true);
            return;
        }
        CopyOnWriteArrayList<Future<?>> list = sessionFutures.get(sessionId);
        if (list == null) {
            final CopyOnWriteArrayList<Future<?>> created = new CopyOnWriteArrayList<>();
            final CopyOnWriteArrayList<Future<?>> prev = sessionFutures.putIfAbsent(sessionId, created);
            list = prev != null ? prev : created;
        }
        list.add(future);
    }

    private static void finishSession(long sessionId) {
        sessionFutures.remove(sessionId);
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

    private static final String[] KNOWN_HLS_CDN_SUFFIXES = {
        ".sndcdn.com", ".soundcloud.com", ".soundcloud.cloud",
        ".googlevideo.com",
        ".userapi.com", ".vkuseraudio.net", ".vk-cdn.net",
        ".yandex.net", ".yandex.ru",
        ".bcbits.com", ".bandcamp.com",
        ".audius.co"
    };

    private static HlsHostEntry matchHlsEntry(String host) {
        if (TextUtils.isEmpty(host) || activeHlsHosts.isEmpty()) return null;
        final long now = SystemClock.elapsedRealtime();
        final HlsHostEntry exact = activeHlsHosts.get(host);
        if (exact != null) {
            if (now > exact.expiresAtMs) {
                activeHlsHosts.remove(host, exact);
                return null;
            }
            return exact;
        }
        // SoundCloud & other HLS CDNs frequently serve playlist on cf-hls-media.sndcdn.com
        // while segments/keys live on sibling subdomains (e.g. cf-hls-opus-media.sndcdn.com, playback.media-streaming.soundcloud.cloud).
        for (String suf : KNOWN_HLS_CDN_SUFFIXES) {
            if (host.endsWith(suf)) {
                for (Map.Entry<String, HlsHostEntry> me : activeHlsHosts.entrySet()) {
                    final HlsHostEntry v = me.getValue();
                    if (v == null || now > v.expiresAtMs) continue;
                    final String rk = me.getKey();
                    if (rk.endsWith(suf) || (suf.contains("sndcdn") && rk.contains("soundcloud")) || (suf.contains("soundcloud") && rk.contains("sndcdn"))) {
                        return v;
                    }
                }
            }
        }
        return null;
    }

    public static boolean isRegisteredHlsUrl(String url) {
        if (activeHlsHosts.isEmpty() || TextUtils.isEmpty(url)) return false;
        final String host = extractHost(url);
        return host != null && matchHlsEntry(host) != null;
    }

    static Map<String, String> headersForHlsUrl(String url) {
        if (activeHlsHosts.isEmpty() || TextUtils.isEmpty(url)) return null;
        final String host = extractHost(url);
        if (host == null) return null;
        final HlsHostEntry e = matchHlsEntry(host);
        return e != null ? e.headers : null;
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
        final IosgramMusicTrack stub = new IosgramMusicTrack(pid, tid, tid, "", null, 0, null, null);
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

    // ---- Scoped Search (Strict Single-Provider Isolation + Optional Explicit Multi-Source Mode) -------------

    public static boolean looksLikeSupportedUrl(String text) {
        if (TextUtils.isEmpty(text)) return false;
        final String trimmed = text.trim();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return false;
        for (IosgramMusicProvider p : PROVIDERS) {
            if (p.canResolveUrl(trimmed)) return true;
        }
        return false;
    }

    /** Legacy compatibility wrapper delegating to explicit multi-source search. */
    public static void searchFederated(String query, Utilities.Callback<FederatedResult> callback) {
        final long sid = beginNewSearchSession();
        searchScoped(SCOPE_ALL, query, IosgramMusicProvider.SearchCategory.ALL, null, sid, false, callback);
    }

    /**
     * Searches strictly within {@code scope} ({@code "ytmusic"}, {@code "soundcloud"}, {@code "yandex"},
     * {@code "vk"}, {@code "youtube"}, {@code "audius"}, {@code "bandcamp"}, or explicit {@link #SCOPE_ALL}).
     * Enforces {@code sessionId} guarding and drops any stale/cancelled responses before hitting the UI thread.
     */
    public static void searchScoped(String scope, String query,
                                    IosgramMusicProvider.SearchCategory category,
                                    String cursor, long sessionId, boolean forceRefresh,
                                    Utilities.Callback<FederatedResult> callback) {
        if (callback == null) return;
        final IosgramMusicProvider.SearchCategory cat = category != null ? category : IosgramMusicProvider.SearchCategory.ALL;
        final String cleanScope = TextUtils.isEmpty(scope) ? SCOPE_ALL : scope.trim().toLowerCase(Locale.ROOT);
        if (TextUtils.isEmpty(query)) {
            final FederatedResult empty = new FederatedResult();
            empty.sessionId = sessionId;
            empty.scope = cleanScope;
            empty.category = cat;
            callback.run(empty);
            return;
        }
        final String clean = query.trim();
        final boolean isAppend = !TextUtils.isEmpty(cursor);
        if (!isAppend && looksLikeSupportedUrl(clean)) {
            resolveUrlAsync(clean, sessionId, callback);
            return;
        }

        final String cacheKey = cleanScope + "|" + cat.name() + "|" + clean.toLowerCase(Locale.ROOT) + "|" + (isAppend ? cursor : "");
        if (!forceRefresh) {
            final CachedSearchEntry hit = searchCache.get(cacheKey);
            if (hit != null && !hit.isExpired()) {
                final FederatedResult copy = shallowCopyWithSession(hit.result, sessionId);
                callback.run(copy);
                return;
            }
        }

        // Strict single-provider isolation path
        if (!SCOPE_ALL.equals(cleanScope)) {
            final IosgramMusicProvider provider = get(cleanScope);
            if (provider == null) {
                final FederatedResult empty = new FederatedResult();
                empty.sessionId = sessionId;
                empty.scope = cleanScope;
                empty.category = cat;
                callback.run(empty);
                return;
            }
            final Future<?> f = SEARCH_POOL.submit(() -> {
                if (activeSearchSessionId.get() != sessionId || Thread.currentThread().isInterrupted()) return;
                final FederatedResult out = new FederatedResult();
                out.sessionId = sessionId;
                out.scope = cleanScope;
                out.category = cat;
                out.isAppendPage = isAppend;
                try {
                    final String tok = getToken(provider.id());
                    final int limit = cat == IosgramMusicProvider.SearchCategory.ALL ? 20 : 25;
                    final IosgramMusicProvider.SearchPage sp = provider.search(clean, cat, limit, cursor, tok);
                    if (activeSearchSessionId.get() != sessionId || Thread.currentThread().isInterrupted()) return;
                    clearAuthError(provider.id());
                    if (sp != null) {
                        for (IosgramMusicTrack tr : sp.tracks) {
                            // Double-enforce provider tag isolation
                            if (tr != null && provider.id().equals(tr.providerId)) {
                                registerTrack(tr);
                                out.tracks.add(tr);
                            }
                        }
                        for (IosgramMusicAlbum al : sp.albums) {
                            if (al != null && provider.id().equals(al.providerId)) {
                                al.kind = IosgramMusicAlbum.Kind.ALBUM;
                                out.albums.add(al);
                            }
                        }
                        for (IosgramMusicAlbum pl : sp.playlists) {
                            if (pl != null && provider.id().equals(pl.providerId)) {
                                pl.kind = IosgramMusicAlbum.Kind.PLAYLIST;
                                out.playlists.add(pl);
                            }
                        }
                        for (IosgramMusicArtist ar : sp.artists) {
                            if (ar != null && provider.id().equals(ar.providerId)) {
                                out.artists.add(ar);
                            }
                        }
                        out.nextCursor = sp.nextCursor;
                        out.hasMore = sp.hasMore && !TextUtils.isEmpty(sp.nextCursor);
                    }
                    if (!out.isEmpty()) {
                        searchCache.put(cacheKey, new CachedSearchEntry(out));
                    }
                } catch (InterruptedIOException cancelled) {
                    return;
                } catch (IosgramMusicProvider.AuthException ae) {
                    if (activeSearchSessionId.get() != sessionId) return;
                    if (ae.kind == IosgramMusicProvider.ErrorKind.AUTH_EXPIRED) {
                        recordAuthError(provider.id(), ae.getMessage());
                    }
                    out.errorKind = ae.kind;
                    out.errorSummary = ae.getMessage();
                    out.providerErrors.put(provider.id(), ae.getMessage());
                } catch (Throwable e) {
                    if (activeSearchSessionId.get() != sessionId || Thread.currentThread().isInterrupted()) return;
                    final IosgramMusicProvider.ProviderException pe = IosgramMusicNet.classifyError(e, provider.displayName());
                    out.errorKind = pe.kind;
                    out.errorSummary = pe.getMessage();
                    out.providerErrors.put(provider.id(), pe.getMessage());
                }
                if (activeSearchSessionId.get() != sessionId) return;
                AndroidUtilities.runOnUIThread(() -> {
                    if (activeSearchSessionId.get() == sessionId) {
                        callback.run(out);
                    }
                });
            });
            trackFuture(sessionId, f);
            return;
        }

        // Explicit multi-source federated mode (SCOPE_ALL — never includes Telegram chats/channels!)
        if (isAppend) {
            final FederatedResult empty = new FederatedResult();
            empty.sessionId = sessionId;
            empty.scope = SCOPE_ALL;
            empty.category = cat;
            empty.isAppendPage = true;
            callback.run(empty);
            return;
        }
        final Future<?> coordinator = SEARCH_POOL.submit(() -> {
            if (activeSearchSessionId.get() != sessionId || Thread.currentThread().isInterrupted()) return;
            final ArrayList<IosgramMusicProvider> active = new ArrayList<>();
            for (IosgramMusicProvider p : PROVIDERS) {
                if (!isProviderEnabled(p.id())) continue;
                if (!p.supportsCategory(cat)) continue;
                if (p.requiresToken() && TextUtils.isEmpty(getToken(p.id()))) continue;
                active.add(p);
            }
            final FederatedResult merged = new FederatedResult();
            merged.sessionId = sessionId;
            merged.scope = SCOPE_ALL;
            merged.category = cat;
            if (active.isEmpty()) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (activeSearchSessionId.get() == sessionId) callback.run(merged);
                });
                return;
            }
            final IosgramMusicProvider.SearchPage[] pages = new IosgramMusicProvider.SearchPage[active.size()];
            final IosgramMusicProvider.ProviderException[] errors = new IosgramMusicProvider.ProviderException[active.size()];
            final CountDownLatch latch = new CountDownLatch(active.size());
            for (int i = 0; i < active.size(); i++) {
                final int idx = i;
                final IosgramMusicProvider provider = active.get(i);
                final String tok = getToken(provider.id());
                final Future<?> sub = SEARCH_POOL.submit(() -> {
                    try {
                        if (activeSearchSessionId.get() != sessionId || Thread.currentThread().isInterrupted()) return;
                        pages[idx] = provider.search(clean, cat, 12, null, tok);
                        clearAuthError(provider.id());
                    } catch (InterruptedIOException ignore) {
                    } catch (IosgramMusicProvider.AuthException ae) {
                        if (ae.kind == IosgramMusicProvider.ErrorKind.AUTH_EXPIRED) {
                            recordAuthError(provider.id(), ae.getMessage());
                        }
                        errors[idx] = ae;
                    } catch (Throwable e) {
                        errors[idx] = IosgramMusicNet.classifyError(e, provider.displayName());
                    } finally {
                        latch.countDown();
                    }
                });
                trackFuture(sessionId, sub);
            }
            try {
                latch.await(9, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                return;
            }
            if (activeSearchSessionId.get() != sessionId) return;

            int maxTracks = 0, maxAlbums = 0, maxPlaylists = 0, maxArtists = 0;
            for (int i = 0; i < active.size(); i++) {
                final IosgramMusicProvider.SearchPage sp = pages[i];
                if (sp != null) {
                    maxTracks = Math.max(maxTracks, sp.tracks.size());
                    maxAlbums = Math.max(maxAlbums, sp.albums.size());
                    maxPlaylists = Math.max(maxPlaylists, sp.playlists.size());
                    maxArtists = Math.max(maxArtists, sp.artists.size());
                } else if (errors[i] != null) {
                    merged.providerErrors.put(active.get(i).id(), errors[i].getMessage());
                }
            }
            // Interleave & deduplicate across providers, preferring full streams over 30s previews
            final LinkedHashMap<String, IosgramMusicTrack> dedupTracks = new LinkedHashMap<>();
            for (int row = 0; row < maxTracks; row++) {
                for (IosgramMusicProvider.SearchPage sp : pages) {
                    if (sp == null || row >= sp.tracks.size()) continue;
                    final IosgramMusicTrack tr = sp.tracks.get(row);
                    if (tr == null) continue;
                    registerTrack(tr);
                    final String sig = dedupSignature(tr.artist, tr.title, tr.durationSec);
                    final IosgramMusicTrack prev = dedupTracks.get(sig);
                    if (prev == null || (prev.isPreview && !tr.isPreview)) {
                        dedupTracks.put(sig, tr);
                    }
                }
            }
            merged.tracks.addAll(dedupTracks.values());
            // Phase 31: boost tracks whose title / artist+title matches the query closely so exact song queries stay at the top.
            final String qKey = normKey(query);
            if (!qKey.isEmpty() && merged.tracks.size() > 1) {
                final java.util.IdentityHashMap<IosgramMusicTrack, Integer> origIdx = new java.util.IdentityHashMap<>();
                for (int i = 0; i < merged.tracks.size(); i++) origIdx.put(merged.tracks.get(i), i);
                java.util.Collections.sort(merged.tracks, (a, b) -> {
                    final int sa = trackQueryScore(a, qKey);
                    final int sb = trackQueryScore(b, qKey);
                    if (sa != sb) return Integer.compare(sb, sa);
                    return Integer.compare(origIdx.get(a), origIdx.get(b));
                });
            }

            final LinkedHashMap<String, IosgramMusicAlbum> dedupAlbums = new LinkedHashMap<>();
            for (int row = 0; row < maxAlbums; row++) {
                for (IosgramMusicProvider.SearchPage sp : pages) {
                    if (sp == null || row >= sp.albums.size()) continue;
                    final IosgramMusicAlbum al = sp.albums.get(row);
                    if (al == null) continue;
                    final String sig = normKey(al.artist) + "|" + normKey(al.title);
                    if (!dedupAlbums.containsKey(sig)) dedupAlbums.put(sig, al);
                }
            }
            merged.albums.addAll(dedupAlbums.values());

            final LinkedHashMap<String, IosgramMusicAlbum> dedupPlaylists = new LinkedHashMap<>();
            for (int row = 0; row < maxPlaylists; row++) {
                for (IosgramMusicProvider.SearchPage sp : pages) {
                    if (sp == null || row >= sp.playlists.size()) continue;
                    final IosgramMusicAlbum pl = sp.playlists.get(row);
                    if (pl == null) continue;
                    final String sig = pl.providerId + ":" + pl.albumId;
                    if (!dedupPlaylists.containsKey(sig)) dedupPlaylists.put(sig, pl);
                }
            }
            merged.playlists.addAll(dedupPlaylists.values());

            final LinkedHashMap<String, IosgramMusicArtist> dedupArtists = new LinkedHashMap<>();
            for (int row = 0; row < maxArtists; row++) {
                for (IosgramMusicProvider.SearchPage sp : pages) {
                    if (sp == null || row >= sp.artists.size()) continue;
                    final IosgramMusicArtist ar = sp.artists.get(row);
                    if (ar == null) continue;
                    final String sig = normKey(ar.name);
                    if (!dedupArtists.containsKey(sig)) dedupArtists.put(sig, ar);
                }
            }
            merged.artists.addAll(dedupArtists.values());

            if (merged.isEmpty()) {
                for (IosgramMusicProvider.ProviderException err : errors) {
                    if (err != null) {
                        merged.errorKind = err.kind;
                        merged.errorSummary = err.getMessage();
                        break;
                    }
                }
            } else {
                searchCache.put(cacheKey, new CachedSearchEntry(merged));
            }
            finishSession(sessionId);
            AndroidUtilities.runOnUIThread(() -> {
                if (activeSearchSessionId.get() == sessionId) {
                    callback.run(merged);
                }
            });
        });
        trackFuture(sessionId, coordinator);
    }

    private static FederatedResult shallowCopyWithSession(FederatedResult src, long sessionId) {
        final FederatedResult c = new FederatedResult();
        c.sessionId = sessionId;
        c.scope = src.scope;
        c.category = src.category;
        c.isAppendPage = src.isAppendPage;
        c.nextCursor = src.nextCursor;
        c.hasMore = src.hasMore;
        c.tracks.addAll(src.tracks);
        c.albums.addAll(src.albums);
        c.playlists.addAll(src.playlists);
        c.artists.addAll(src.artists);
        c.providerErrors.putAll(src.providerErrors);
        c.errorKind = src.errorKind;
        c.errorSummary = src.errorSummary;
        return c;
    }

    public static void resolveUrlAsync(String url, Utilities.Callback<FederatedResult> callback) {
        resolveUrlAsync(url, activeSearchSessionId.get(), callback);
    }

    public static void resolveUrlAsync(String url, long sessionId, Utilities.Callback<FederatedResult> callback) {
        if (callback == null) return;
        IO_QUEUE.postRunnable(() -> {
            final FederatedResult res = new FederatedResult();
            res.sessionId = sessionId;
            for (IosgramMusicProvider p : PROVIDERS) {
                if (p.canResolveUrl(url)) {
                    res.scope = p.id();
                    try {
                        final IosgramMusicProvider.SearchPage page = p.resolveUrl(url.trim(), getToken(p.id()));
                        clearAuthError(p.id());
                        if (page != null) {
                            for (IosgramMusicTrack tr : page.tracks) registerTrack(tr);
                            res.tracks.addAll(page.tracks);
                            res.albums.addAll(page.albums);
                            res.playlists.addAll(page.playlists);
                            res.artists.addAll(page.artists);
                        }
                    } catch (IosgramMusicProvider.AuthException ae) {
                        if (ae.kind == IosgramMusicProvider.ErrorKind.AUTH_EXPIRED) {
                            recordAuthError(p.id(), ae.getMessage());
                        }
                        res.errorKind = ae.kind;
                        res.errorSummary = ae.getMessage();
                    } catch (Throwable e) {
                        final IosgramMusicProvider.ProviderException pe = IosgramMusicNet.classifyError(e, p.displayName());
                        res.errorKind = pe.kind;
                        res.errorSummary = pe.getMessage();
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
            res.scope = p.id();
            try {
                final String tok = getToken(p.id());
                final IosgramMusicProvider.SearchPage page = p.fetchUserLibrary(tok, limit);
                clearAuthError(p.id());
                if (page != null) {
                    for (IosgramMusicTrack tr : page.tracks) registerTrack(tr);
                    res.tracks.addAll(page.tracks);
                    res.albums.addAll(page.albums);
                    res.playlists.addAll(page.playlists);
                }
            } catch (IosgramMusicProvider.AuthException ae) {
                if (ae.kind == IosgramMusicProvider.ErrorKind.AUTH_EXPIRED) {
                    recordAuthError(p.id(), ae.getMessage());
                }
                res.errorKind = ae.kind;
                res.errorSummary = ae.getMessage();
            } catch (Throwable e) {
                final IosgramMusicProvider.ProviderException pe = IosgramMusicNet.classifyError(e, p.displayName());
                res.errorKind = pe.kind;
                res.errorSummary = pe.getMessage();
            }
            AndroidUtilities.runOnUIThread(() -> callback.run(res));
        });
    }

    public static void fetchAlbumAsync(IosgramMusicAlbum stub, Utilities.Callback<IosgramMusicAlbum> callback) {
        fetchAlbumDetailedAsync(stub, false, res -> {
            if (callback != null) callback.run(res != null ? res.album : stub);
        });
    }

    public static void fetchAlbumDetailedAsync(IosgramMusicAlbum stub, boolean loadNextPage, Utilities.Callback<AlbumFetchResult> callback) {
        if (callback == null || stub == null) return;
        if (!loadNextPage && !stub.tracks.isEmpty() && stub.tracks.size() >= stub.trackCount) {
            for (IosgramMusicTrack tr : stub.tracks) registerTrack(tr);
            callback.run(new AlbumFetchResult(stub, IosgramMusicProvider.ErrorKind.NONE, null));
            return;
        }
        if (!loadNextPage) {
            stub.nextCursor = null;
        }
        SEARCH_POOL.execute(() -> {
            IosgramMusicAlbum result = stub;
            IosgramMusicProvider.ErrorKind kind = IosgramMusicProvider.ErrorKind.NONE;
            String errMsg = null;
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
                    final IosgramMusicProvider.ProviderException pe = IosgramMusicNet.classifyError(e, p.displayName());
                    kind = pe.kind;
                    errMsg = pe.getMessage();
                }
            }
            final AlbumFetchResult out = new AlbumFetchResult(result != null ? result : stub, kind, errMsg);
            AndroidUtilities.runOnUIThread(() -> callback.run(out));
        });
    }

    public static void fetchArtistDetailedAsync(IosgramMusicArtist stub, Utilities.Callback<ArtistFetchResult> callback) {
        if (callback == null || stub == null) return;
        if (!stub.topTracks.isEmpty() || !stub.albums.isEmpty()) {
            for (IosgramMusicTrack tr : stub.topTracks) registerTrack(tr);
            callback.run(new ArtistFetchResult(stub, IosgramMusicProvider.ErrorKind.NONE, null));
            return;
        }
        SEARCH_POOL.execute(() -> {
            IosgramMusicArtist result = stub;
            IosgramMusicProvider.ErrorKind kind = IosgramMusicProvider.ErrorKind.NONE;
            String errMsg = null;
            final IosgramMusicProvider p = get(stub.providerId);
            if (p != null) {
                try {
                    result = p.fetchArtist(stub, getToken(p.id()));
                    if (result != null) {
                        for (IosgramMusicTrack tr : result.topTracks) registerTrack(tr);
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                    final IosgramMusicProvider.ProviderException pe = IosgramMusicNet.classifyError(e, p.displayName());
                    kind = pe.kind;
                    errMsg = pe.getMessage();
                }
            }
            final ArtistFetchResult out = new ArtistFetchResult(result != null ? result : stub, kind, errMsg);
            AndroidUtilities.runOnUIThread(() -> callback.run(out));
        });
    }

    private static String normKey(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    private static String dedupSignature(String artist, String title, int durSec) {
        final int bucket = durSec > 0 ? (durSec / 6) : 0;
        return normKey(artist) + ":" + normKey(title) + ":" + bucket;
    }

    // ---- Stream resolution & explicit-only cross-provider fallback ------------------------------------------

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
        IosgramMusicStream resolved = null;
        IOException primaryFailure = null;
        boolean allowGeoFallback = false;
        try {
            resolved = provider.resolveStream(track, getToken(provider.id()));
            clearAuthError(provider.id());
        } catch (IosgramMusicProvider.AuthException ae) {
            if (ae.kind == IosgramMusicProvider.ErrorKind.AUTH_EXPIRED) {
                recordAuthError(provider.id(), ae.getMessage());
            }
            throw ae;
        } catch (IosgramMusicProvider.ProviderException pe) {
            primaryFailure = pe;
            allowGeoFallback = (pe.kind == IosgramMusicProvider.ErrorKind.UNAVAILABLE
                || pe.kind == IosgramMusicProvider.ErrorKind.PROXY_BLOCKED
                || pe.kind == IosgramMusicProvider.ErrorKind.PROVIDER_ERROR
                || pe.kind == IosgramMusicProvider.ErrorKind.TIMEOUT
                || pe.kind == IosgramMusicProvider.ErrorKind.NETWORK_RESET
                || pe.kind == IosgramMusicProvider.ErrorKind.RATE_LIMIT
                || allowCrossProviderFallback());
        } catch (Throwable e) {
            final IosgramMusicProvider.ProviderException ce = IosgramMusicNet.classifyError(e, provider.displayName());
            primaryFailure = ce;
            allowGeoFallback = (ce.kind != IosgramMusicProvider.ErrorKind.OFFLINE
                && ce.kind != IosgramMusicProvider.ErrorKind.AUTH_REQUIRED
                && ce.kind != IosgramMusicProvider.ErrorKind.AUTH_EXPIRED)
                || allowCrossProviderFallback();
        }
        // Phase 31: if a track is geo-blocked / unavailable on the primary source (e.g. YouTube Music in RU),
        // seamlessly search & resolve an unblocked matching stream across fallback providers (SoundCloud, Audius,
        // Bandcamp, YouTube, plus VK/Yandex if authorized).
        if ((resolved == null || TextUtils.isEmpty(resolved.streamUrl)) && (allowGeoFallback || allowCrossProviderFallback())) {
            final IosgramMusicStream fb = resolveCrossProviderFallback(track, provider.id(), true);
            if (fb != null && !TextUtils.isEmpty(fb.streamUrl)) {
                resolved = fb;
                org.telegram.messenger.FileLog.d("[Music] geo-block fallback resolved " + track.artist + " - " + track.title + " via " + fb.resolvedFromProviderId);
            }
        }
        if ((resolved == null || TextUtils.isEmpty(resolved.streamUrl)) && primaryFailure != null) {
            throw primaryFailure;
        }
        if (resolved != null && !TextUtils.isEmpty(resolved.streamUrl)) {
            track.isHls = resolved.isHls;
            track.mimeType = resolved.mimeType;
            track.isPreview = resolved.isPreview;
            if (resolved.isPreview && resolved.knownDurationSec > 0) {
                track.previewDurationSec = resolved.knownDurationSec;
            } else if (!resolved.isPreview && resolved.knownDurationSec > 0 && track.durationSec <= 0) {
                track.durationSec = resolved.knownDurationSec;
            }
            if (resolved.bitrateKbps > 0) {
                track.qualityLabel = resolved.bitrateKbps + " kbps";
            }
            if (!TextUtils.isEmpty(resolved.resolvedFromProviderId)) {
                track.resolvedFromProviderId = resolved.resolvedFromProviderId;
            }
            streamCache.put(did, resolved);
            if (resolved.isHls) {
                registerActiveHlsStream(resolved);
            } else if (!resolved.isPreview) {
                scheduleCacheProgressiveInBackground(track, resolved);
            }
            return resolved;
        }
        throw new IosgramMusicProvider.ProviderException(
            IosgramMusicProvider.ErrorKind.UNAVAILABLE, 0,
            LocaleController.formatString(R.string.IosMusicErrUnavailable, provider.displayName()));
    }

    private static int trackQueryScore(IosgramMusicTrack t, String qKey) {
        if (t == null || TextUtils.isEmpty(t.title)) return -100;
        final String tk = normKey(t.title);
        final String ak = normKey(t.artist);
        final String both = (ak.isEmpty() ? tk : (ak + " " + tk)).trim();
        final String bothRev = (ak.isEmpty() ? tk : (tk + " " + ak)).trim();
        int score = t.isPreview ? -20 : 10;
        if (tk.equals(qKey) || both.equals(qKey) || bothRev.equals(qKey)) score += 120;
        else if (qKey.contains(tk) && tk.length() >= 3 && !ak.isEmpty() && qKey.contains(ak)) score += 100;
        else if (tk.startsWith(qKey) || both.startsWith(qKey)) score += 60;
        else if (tk.contains(qKey)) score += 45;
        else if (both.contains(qKey)) score += 30;
        if (t.isMusicVideo) score -= 5;
        return score;
    }

    /** Invoked when explicitly enabled OR when a track is region-blocked/unavailable (forceOnUnavailable). */
    static IosgramMusicStream resolveCrossProviderFallback(IosgramMusicTrack sourceTrack, String skipProviderId) {
        return resolveCrossProviderFallback(sourceTrack, skipProviderId, false);
    }

    static IosgramMusicStream resolveCrossProviderFallback(IosgramMusicTrack sourceTrack, String skipProviderId, boolean forceOnUnavailable) {
        if (!forceOnUnavailable && !allowCrossProviderFallback()) return null;
        if (sourceTrack == null || TextUtils.isEmpty(sourceTrack.title)) return null;
        final String q = (TextUtils.isEmpty(sourceTrack.artist) ? "" : (sourceTrack.artist + " - ")) + sourceTrack.title;
        final String wantTitle = normKey(sourceTrack.title);
        final String wantArtist = normKey(sourceTrack.artist);
        final String[] order = {
            YouTubeProvider.ID,
            SoundCloudProvider.ID,
            AudiusProvider.ID,
            VkMusicProvider.ID,
            YandexMusicProvider.ID,
            BandcampProvider.ID,
            YouTubeMusicProvider.ID
        };
        for (String pid : order) {
            if (pid.equals(skipProviderId)) continue;
            // For auth-only providers (VK/Yandex), only try if the user actually has a token stored.
            final String tok = getToken(pid);
            final boolean needsAuth = VkMusicProvider.ID.equals(pid) || YandexMusicProvider.ID.equals(pid);
            if (needsAuth && TextUtils.isEmpty(tok)) continue;
            if (!forceOnUnavailable && !isProviderEnabled(pid)) continue;
            final IosgramMusicProvider p = get(pid);
            if (p == null) continue;
            try {
                final IosgramMusicProvider.SearchPage sp = p.search(q, IosgramMusicProvider.SearchCategory.TRACKS, 6, null, tok);
                if (sp == null || sp.tracks.isEmpty()) continue;
                IosgramMusicTrack best = null;
                int bestScore = Integer.MIN_VALUE;
                for (IosgramMusicTrack cand : sp.tracks) {
                    if (cand == null || cand.isPreview || TextUtils.isEmpty(cand.title)) continue;
                    final String ct = normKey(cand.title);
                    final String ca = normKey(cand.artist);
                    if (!wantTitle.isEmpty() && !ct.contains(wantTitle) && !wantTitle.contains(ct)) continue;
                    final int diff = sourceTrack.durationSec > 0 && cand.durationSec > 0
                        ? Math.abs(cand.durationSec - sourceTrack.durationSec)
                        : 15;
                    if (sourceTrack.durationSec > 45 && cand.durationSec > 0 && diff > 55) continue;
                    int sc = 100 - diff;
                    if (ct.equals(wantTitle)) sc += 40;
                    if (!wantArtist.isEmpty() && (ca.contains(wantArtist) || wantArtist.contains(ca) || ct.contains(wantArtist))) sc += 50;
                    if (sc > bestScore) {
                        bestScore = sc;
                        best = cand;
                    }
                }
                if (best == null) continue;
                final IosgramMusicStream s = p.resolveStream(best, tok);
                if (s != null && !TextUtils.isEmpty(s.streamUrl) && !s.isPreview) {
                    s.resolvedFromProviderId = pid;
                    sourceTrack.resolvedFromProviderId = pid;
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
        // Never double-download muxed video/mp4 (e.g. IOS_PRODUCER itag 18 360p) while streaming over mobile data
        if (track == null || stream == null || stream.isHls || stream.isMuxedVideoAudio || track.isPreview || stream.isPreview) return;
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
                if (!stream.omitDefaultUserAgent) {
                    conn.setRequestProperty("User-Agent", IosgramMusicNet.DEFAULT_UA);
                }
                conn.setRequestProperty("Accept-Encoding", "identity");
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

    /**
     * Intercepts synthetic native-provider music messages ({@code iosmusic://}) during forwarding/sharing
     * so Telegram never tries to call {@code messages.forwardMessages} on a fake local message ID
     * (which produces a red "!" failed bubble). Sends the cached or freshly downloaded audio file as a
     * real Telegram audio upload, falling back to a clean text message with the track's web link.
     */
    private static final java.util.concurrent.ConcurrentHashMap<Long, Boolean> sharePrefetchInFlight =
        new java.util.concurrent.ConcurrentHashMap<>();

    private static File shareCacheDir() {
        final File dir = new File(org.telegram.messenger.ApplicationLoader.applicationContext.getCacheDir(), "iosgram_music_share");
        if (!dir.exists()) //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        return dir;
    }

    private static String sanitizeShareBaseName(String artist, String title) {
        final String a = artist != null ? artist.trim() : "";
        final String t = title != null ? title.trim() : "";
        final String raw = (a.isEmpty() ? t : (t.isEmpty() ? a : (a + " - " + t)))
            .replaceAll("[\\\\/:*?\"<>|\\r\\n]+", " ").trim();
        if (raw.isEmpty()) return "track";
        return raw.length() > 72 ? raw.substring(0, 72).trim() : raw;
    }

    /** Detects real container extension & MIME from file magic bytes (cached files end with ".audio"). */
    private static String[] detectAudioFormat(File f, String fallbackMime, String fallbackUrl) {
        if (f != null && f.isFile() && f.length() >= 12) {
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
                final byte[] h = new byte[16];
                final int n = in.read(h);
                if (n >= 4) {
                    if ((h[0] == 'I' && h[1] == 'D' && h[2] == '3')
                        || ((h[0] & 0xFF) == 0xFF && (h[1] & 0xE0) == 0xE0 && (h[1] & 0x06) != 0)) {
                        return new String[]{".mp3", "audio/mpeg"};
                    }
                    if (h[0] == 'O' && h[1] == 'g' && h[2] == 'g' && h[3] == 'S') {
                        return new String[]{".ogg", "audio/ogg"};
                    }
                    if (h[0] == 'f' && h[1] == 'L' && h[2] == 'a' && h[3] == 'C') {
                        return new String[]{".flac", "audio/flac"};
                    }
                    if (n >= 8 && h[4] == 'f' && h[5] == 't' && h[6] == 'y' && h[7] == 'p') {
                        return new String[]{".m4a", "audio/mp4"};
                    }
                    if ((h[0] & 0xFF) == 0x1A && (h[1] & 0xFF) == 0x45 && (h[2] & 0xFF) == 0xDF && (h[3] & 0xFF) == 0xA3) {
                        return new String[]{".webm", "audio/webm"};
                    }
                    if ((h[0] & 0xFF) == 0xFF && (h[1] & 0xF6) == 0xF0) {
                        return new String[]{".aac", "audio/aac"};
                    }
                    if (h[0] == 'G' && n >= 16) {
                        return new String[]{".ts", "video/mp2t"};
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        final String sm = fallbackMime != null ? fallbackMime.toLowerCase(Locale.US) : "";
        final String su = fallbackUrl != null ? fallbackUrl.toLowerCase(Locale.US) : "";
        if (sm.contains("mpeg") || sm.contains("mp3") || su.contains(".mp3")) return new String[]{".mp3", "audio/mpeg"};
        if (sm.contains("ogg") || sm.contains("opus") || su.contains(".ogg") || su.contains(".opus")) return new String[]{".ogg", "audio/ogg"};
        if (sm.contains("flac") || su.contains(".flac")) return new String[]{".flac", "audio/flac"};
        if (sm.contains("webm") || su.contains(".webm")) return new String[]{".webm", "audio/webm"};
        if (sm.contains("aac") || su.contains(".aac")) return new String[]{".aac", "audio/aac"};
        return new String[]{".m4a", "audio/mp4"};
    }

    /** Returns a cached file materialized with a proper audio extension for Android ACTION_SEND or Telegram upload. */
    public static File getShareableCachedFile(long docId, String artist, String title) {
        if (docId == 0L) return null;
        final File cached = getCachedAudioFile(docId);
        if (cached == null || !cached.isFile() || cached.length() <= 16_384L) return null;
        final String[] fmt = detectAudioFormat(cached, null, null);
        // Stable deterministic filename (v2 invalidates pre-Ph34 SENT_FILE_TYPE_AUDIO cache entries lacking tags/cover).
        final File legacy = new File(shareCacheDir(), "t_" + Math.abs(docId) + fmt[0]);
        if (legacy.exists()) {
            //noinspection ResultOfMethodCallIgnored
            legacy.delete();
        }
        final File target = new File(shareCacheDir(), "t2_" + Math.abs(docId) + fmt[0]);
        if (target.isFile() && target.length() == cached.length()) {
            return target;
        }
        final File tmp = new File(shareCacheDir(), target.getName() + ".tmp");
        try (java.io.InputStream in = new java.io.FileInputStream(cached);
             java.io.OutputStream out = new java.io.FileOutputStream(tmp)) {
            final byte[] buf = new byte[32_768];
            int r;
            while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
        } catch (Throwable e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return null;
        }
        if (tmp.length() > 16_384L) {
            if (target.exists()) //noinspection ResultOfMethodCallIgnored
                target.delete();
            if (tmp.renameTo(target)) return target;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.delete();
        return null;
    }

    /**
     * Phase 33: begins downloading & caching a native-provider track as soon as the user opens the
     * Share sheet or "..." menu so tapping Send transmits the audio file almost instantaneously.
     */
    private static File getCachedShareCoverFile(long docId) {
        if (docId == 0L) return null;
        final File f = new File(shareCacheDir(), "c_" + Math.abs(docId) + ".jpg");
        return (f.isFile() && f.length() > 512L) ? f : null;
    }

    private static File ensureCoverCachedForShare(String coverUrl, long docId) {
        final File existing = getCachedShareCoverFile(docId);
        if (existing != null) return existing;
        if (docId == 0L || TextUtils.isEmpty(coverUrl)) return null;
        final File target = new File(shareCacheDir(), "c_" + Math.abs(docId) + ".jpg");
        final File tmp = new File(shareCacheDir(), target.getName() + ".tmp");
        HttpURLConnection conn = null;
        try {
            conn = IosgramHttp.open(coverUrl, 6_000, 10_000);
            final int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            try (InputStream in = conn.getInputStream();
                 FileOutputStream out = new FileOutputStream(tmp)) {
                final byte[] buf = new byte[16_384];
                long total = 0L;
                int r;
                while ((r = in.read(buf)) != -1) {
                    total += r;
                    if (total > 5_000_000L) {
                        return null;
                    }
                    out.write(buf, 0, r);
                }
            }
            if (tmp.length() > 512L) {
                if (target.exists()) //noinspection ResultOfMethodCallIgnored
                    target.delete();
                if (tmp.renameTo(target)) return target;
            }
        } catch (Throwable ignore) {
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignore) {}
            }
            if (tmp.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        }
        return null;
    }

    private static int resolveAudioDurationSec(File file, int fallbackSec) {
        if (fallbackSec > 0) return fallbackSec;
        if (file == null || !file.isFile()) return 0;
        android.media.MediaMetadataRetriever mmr = null;
        try {
            mmr = new android.media.MediaMetadataRetriever();
            mmr.setDataSource(file.getAbsolutePath());
            final String durStr = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (!TextUtils.isEmpty(durStr)) {
                final long ms = Long.parseLong(durStr.trim());
                if (ms > 0L) return Math.max(1, (int) Math.round(ms / 1000.0));
            }
        } catch (Throwable ignore) {
        } finally {
            if (mmr != null) {
                try { mmr.release(); } catch (Throwable ignore) {}
            }
        }
        return 0;
    }

    private static org.telegram.tgnet.TLRPC.PhotoSize buildShareCoverThumb(File coverFile, File audioFile, boolean isEncrypted) {
        android.graphics.Bitmap bmp = null;
        try {
            if (coverFile != null && coverFile.isFile() && coverFile.length() > 512L) {
                final android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                android.graphics.BitmapFactory.decodeFile(coverFile.getAbsolutePath(), opts);
                int sample = 1;
                final int maxDim = Math.max(opts.outWidth, opts.outHeight);
                while (maxDim / sample > 1024) sample *= 2;
                final android.graphics.BitmapFactory.Options dec = new android.graphics.BitmapFactory.Options();
                dec.inSampleSize = sample;
                bmp = android.graphics.BitmapFactory.decodeFile(coverFile.getAbsolutePath(), dec);
            }
            if (bmp == null && audioFile != null && audioFile.isFile()) {
                final org.telegram.messenger.audioinfo.AudioInfo info =
                        org.telegram.messenger.audioinfo.AudioInfo.getAudioInfo(audioFile);
                if (info != null) {
                    bmp = info.getCover();
                }
            }
            if (bmp != null) {
                return org.telegram.messenger.ImageLoader.scaleAndSaveImage(bmp, 320.0f, 320.0f, 82, isEncrypted);
            }
        } catch (Throwable ignore) {
        } finally {
            if (bmp != null && !bmp.isRecycled()) {
                bmp.recycle();
            }
        }
        return null;
    }

    public static void prefetchTrackForShare(org.telegram.messenger.MessageObject mo) {
        if (mo == null || mo.messageOwner == null) return;
        final String attach = mo.messageOwner.attachPath;
        if (!IosgramMusicTrack.isMusicUri(attach)) return;
        final IosgramMusicTrack track = findTrackByUri(attach);
        if (track == null) return;
        final long did = track.ensureDocId();
        if (did == 0L) return;
        final boolean needAudio = getCachedAudioFile(did) == null;
        final boolean needCover = !TextUtils.isEmpty(track.coverUrl) && getCachedShareCoverFile(did) == null;
        if (!needAudio && !needCover) return;
        if (sharePrefetchInFlight.putIfAbsent(did, Boolean.TRUE) != null) return;
        CACHE_POOL.execute(() -> {
            try {
                if (needAudio) ensureTrackDownloadedForShare(track, did);
                if (needCover) ensureCoverCachedForShare(track.coverUrl, did);
            } catch (Throwable ignore) {
            } finally {
                sharePrefetchInFlight.remove(did);
            }
        });
    }

    private static File downloadUrlToCache(String url, Map<String, String> headers, boolean omitDefaultUa, long docId) {
        if (TextUtils.isEmpty(url)) return null;
        final File target = new File(audioCacheDir(), Math.abs(docId) + ".audio");
        final File tmp = new File(audioCacheDir(), Math.abs(docId) + ".share.part");
        HttpURLConnection conn = null;
        try {
            // Phase 33: ALWAYS route via IosgramHttp.open (respects ByeDPI / proxy settings) instead of raw URL.openConnection!
            conn = IosgramHttp.open(url, 7_000, 14_000);
            conn.setInstanceFollowRedirects(true);
            if (!omitDefaultUa) {
                conn.setRequestProperty("User-Agent", IosgramMusicNet.DEFAULT_UA);
            }
            conn.setRequestProperty("Accept-Encoding", "identity");
            if (headers != null) {
                for (Map.Entry<String, String> h : headers.entrySet()) {
                    if (h.getKey() != null && h.getValue() != null) {
                        conn.setRequestProperty(h.getKey(), h.getValue());
                    }
                }
            }
            final int code = conn.getResponseCode();
            if (code >= 200 && code < 300) {
                long written = 0L;
                final long maxBytes = 40L * 1024L * 1024L;
                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(tmp)) {
                    final byte[] buf = new byte[32_768];
                    int r;
                    while ((r = in.read(buf)) != -1) {
                        written += r;
                        if (written > maxBytes) { written = -1L; break; }
                        out.write(buf, 0, r);
                    }
                }
                if (written > 16_384L) {
                    if (target.exists()) //noinspection ResultOfMethodCallIgnored
                        target.delete();
                    if (tmp.renameTo(target)) {
                        trimAudioCacheIfNeeded();
                        return target;
                    }
                }
            }
        } catch (Throwable ignore) {
        } finally {
            if (conn != null) conn.disconnect();
            if (tmp.exists()) //noinspection ResultOfMethodCallIgnored
                tmp.delete();
        }
        return null;
    }

    /** Downloads an unencrypted HLS (.m3u8) audio playlist (e.g. SoundCloud/VK mp3/aac segments) into a single audio file. */
    private static File downloadUnencryptedHlsToCache(IosgramMusicStream st, long docId) {
        if (st == null || TextUtils.isEmpty(st.streamUrl)) return null;
        try {
            final String playlist = fetchHlsText(st.streamUrl, st.headers, st.omitDefaultUserAgent);
            if (TextUtils.isEmpty(playlist) || playlist.contains("EXT-X-KEY") && !playlist.contains("METHOD=NONE")) {
                return null;
            }
            final java.net.URL baseUrl = new java.net.URL(st.streamUrl);
            final java.util.ArrayList<String> segs = new java.util.ArrayList<>();
            String variantUrl = null;
            boolean nextIsVariant = false;
            for (String rawLine : playlist.split("\\r?\\n")) {
                final String line = rawLine.trim();
                if (line.isEmpty()) continue;
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    nextIsVariant = true;
                    continue;
                }
                if (line.startsWith("#EXT-X-MAP:")) {
                    final int ui = line.indexOf("URI=\"");
                    if (ui >= 0) {
                        final int ue = line.indexOf('"', ui + 5);
                        if (ue > ui + 5) {
                            segs.add(new java.net.URL(baseUrl, line.substring(ui + 5, ue)).toString());
                        }
                    }
                    continue;
                }
                if (line.startsWith("#")) continue;
                final String resolved = new java.net.URL(baseUrl, line).toString();
                if (nextIsVariant) {
                    variantUrl = resolved;
                    nextIsVariant = false;
                } else {
                    segs.add(resolved);
                }
            }
            if (segs.isEmpty() && !TextUtils.isEmpty(variantUrl)) {
                final String sub = fetchHlsText(variantUrl, st.headers, st.omitDefaultUserAgent);
                if (TextUtils.isEmpty(sub) || (sub.contains("EXT-X-KEY") && !sub.contains("METHOD=NONE"))) return null;
                final java.net.URL subBase = new java.net.URL(variantUrl);
                for (String rawLine : sub.split("\\r?\\n")) {
                    final String line = rawLine.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    segs.add(new java.net.URL(subBase, line).toString());
                }
            }
            if (segs.isEmpty() || segs.size() > 160) return null;
            final File target = new File(audioCacheDir(), Math.abs(docId) + ".audio");
            final File tmp = new File(audioCacheDir(), Math.abs(docId) + ".hls.part");
            long written = 0L;
            final long maxBytes = 30L * 1024L * 1024L;
            final long deadline = android.os.SystemClock.elapsedRealtime() + 20_000L;
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                final byte[] buf = new byte[16_384];
                for (int i = 0; i < segs.size(); i++) {
                    if (android.os.SystemClock.elapsedRealtime() > deadline) { written = -1L; break; }
                    HttpURLConnection c = null;
                    try {
                        c = IosgramHttp.open(segs.get(i), 5_000, 8_000);
                        c.setInstanceFollowRedirects(true);
                        if (!st.omitDefaultUserAgent) c.setRequestProperty("User-Agent", IosgramMusicNet.DEFAULT_UA);
                        if (st.headers != null) {
                            for (Map.Entry<String, String> h : st.headers.entrySet()) {
                                if (h.getKey() != null && h.getValue() != null) c.setRequestProperty(h.getKey(), h.getValue());
                            }
                        }
                        if (c.getResponseCode() < 200 || c.getResponseCode() >= 300) { written = -1L; break; }
                        try (InputStream in = c.getInputStream()) {
                            int r;
                            while ((r = in.read(buf)) != -1) {
                                written += r;
                                if (written > maxBytes) { written = -1L; break; }
                                out.write(buf, 0, r);
                            }
                        }
                        if (written < 0L) break;
                    } finally {
                        if (c != null) c.disconnect();
                    }
                }
            }
            if (written > 16_384L) {
                if (target.exists()) //noinspection ResultOfMethodCallIgnored
                    target.delete();
                if (tmp.renameTo(target)) {
                    trimAudioCacheIfNeeded();
                    return target;
                }
            }
            if (tmp.exists()) //noinspection ResultOfMethodCallIgnored
                tmp.delete();
        } catch (Throwable ignore) {
        }
        return null;
    }

    private static String fetchHlsText(String url, Map<String, String> headers, boolean omitDefaultUa) throws IOException {
        HttpURLConnection c = null;
        try {
            c = IosgramHttp.open(url, 5_000, 8_000);
            c.setInstanceFollowRedirects(true);
            if (!omitDefaultUa) c.setRequestProperty("User-Agent", IosgramMusicNet.DEFAULT_UA);
            if (headers != null) {
                for (Map.Entry<String, String> h : headers.entrySet()) {
                    if (h.getKey() != null && h.getValue() != null) c.setRequestProperty(h.getKey(), h.getValue());
                }
            }
            if (c.getResponseCode() < 200 || c.getResponseCode() >= 300) return null;
            final java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                final byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) != -1 && bos.size() < 512_000) bos.write(buf, 0, r);
            }
            return bos.toString("UTF-8");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static File ensureTrackDownloadedForShare(IosgramMusicTrack track, long docId) {
        if (docId == 0L) return null;
        File cached = getCachedAudioFile(docId);
        if (cached != null && cached.isFile() && cached.length() > 16_384L) return cached;
        if (track == null) return null;
        IosgramMusicStream st = null;
        try {
            st = resolveStreamBlocking(track, false);
        } catch (Throwable ignore) {
        }
        if (st != null && !TextUtils.isEmpty(st.streamUrl)) {
            if (!st.isHls) {
                File f = downloadUrlToCache(st.streamUrl, st.headers, st.omitDefaultUserAgent, docId);
                if (f != null) return f;
                // Retry once with refreshed URL if CDN URL expired
                try {
                    st = resolveStreamBlocking(track, true);
                    if (st != null && !st.isHls && !TextUtils.isEmpty(st.streamUrl)) {
                        f = downloadUrlToCache(st.streamUrl, st.headers, st.omitDefaultUserAgent, docId);
                        if (f != null) return f;
                    }
                } catch (Throwable ignore) {
                }
            } else {
                // Try a progressive cross-provider match first (faster & clean MP3/M4A container)
                try {
                    final IosgramMusicStream fb = resolveCrossProviderFallback(track, track.providerId, false);
                    if (fb != null && !fb.isHls && !TextUtils.isEmpty(fb.streamUrl)) {
                        File f = downloadUrlToCache(fb.streamUrl, fb.headers, fb.omitDefaultUserAgent, docId);
                        if (f != null) return f;
                    }
                } catch (Throwable ignore) {
                }
                // Otherwise concatenate unencrypted HLS audio segments directly
                File hls = downloadUnencryptedHlsToCache(st, docId);
                if (hls != null) return hls;
            }
        }
        // Final cross-provider fallback if primary download failed
        if (!TextUtils.isEmpty(track.title)) {
            try {
                final IosgramMusicStream fb = resolveCrossProviderFallback(track, track.providerId, true);
                if (fb != null && !TextUtils.isEmpty(fb.streamUrl)) {
                    if (!fb.isHls) {
                        File f = downloadUrlToCache(fb.streamUrl, fb.headers, fb.omitDefaultUserAgent, docId);
                        if (f != null) return f;
                    } else {
                        File hls = downloadUnencryptedHlsToCache(fb, docId);
                        if (hls != null) return hls;
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        return getCachedAudioFile(docId);
    }

    /**
     * Intercepts synthetic native-provider music messages ({@code iosmusic://}) during forwarding/sharing
     * so Telegram never tries to call {@code messages.forwardMessages} on a fake local message ID
     * (which produces a red "!" failed bubble). Sends the cached or freshly downloaded audio file as a
     * real Telegram audio upload (with title/performer/duration metadata), falling back to the web link.
     */
    public static boolean interceptAndSendNativeMusicForwards(
        int account,
        ArrayList<org.telegram.messenger.MessageObject> messages,
        long peer,
        boolean notify,
        int scheduleDate,
        org.telegram.messenger.MessageObject replyToTopMsg,
        long monoForumPeerId
    ) {
        if (messages == null || messages.isEmpty()) return false;
        final ArrayList<org.telegram.messenger.MessageObject> intercepted = new ArrayList<>();
        for (int i = messages.size() - 1; i >= 0; i--) {
            final org.telegram.messenger.MessageObject mo = messages.get(i);
            final String attach = (mo != null && mo.messageOwner != null) ? mo.messageOwner.attachPath : null;
            if (IosgramMusicTrack.isMusicUri(attach)) {
                intercepted.add(0, mo);
                messages.remove(i);
            }
        }
        if (intercepted.isEmpty()) return false;
        for (int i = 0; i < intercepted.size(); i++) {
            sendNativeTrackToPeerAsync(account, intercepted.get(i), peer, notify, scheduleDate, replyToTopMsg, monoForumPeerId);
        }
        return true;
    }

    /**
     * Phase 33: catches direct {@code SendMessageParams.of(document, ..., "iosmusic://...", ...)} sends
     * (e.g. AudioPlayerAlert forwarding a negative-id synthetic track) so they never fail with "!".
     */
    public static void sendNativeDocumentParamsAsync(
        int account,
        String attachUri,
        org.telegram.tgnet.TLRPC.TL_document doc,
        long peer,
        boolean notify,
        int scheduleDate,
        org.telegram.messenger.MessageObject replyToTopMsg,
        long monoForumPeerId
    ) {
        if (!IosgramMusicTrack.isMusicUri(attachUri)) return;
        final org.telegram.tgnet.TLRPC.TL_message msg = new org.telegram.tgnet.TLRPC.TL_message();
        msg.attachPath = attachUri;
        if (doc != null) {
            msg.media = new org.telegram.tgnet.TLRPC.TL_messageMediaDocument();
            msg.media.document = doc;
            msg.flags |= 512;
        }
        final org.telegram.messenger.MessageObject mo = new org.telegram.messenger.MessageObject(account, msg, false, false);
        sendNativeTrackToPeerAsync(account, mo, peer, notify, scheduleDate, replyToTopMsg, monoForumPeerId);
    }

    private static void dispatchShareableAudioToTelegram(
        int account,
        File ready,
        String mime,
        String artist,
        String title,
        int durationSec,
        String fileDisplayName,
        long peer,
        boolean notify,
        int scheduleDate,
        org.telegram.messenger.MessageObject replyToTopMsg,
        org.telegram.tgnet.TLRPC.PhotoSize coverThumb
    ) {
        final org.telegram.tgnet.TLRPC.TL_document document = new org.telegram.tgnet.TLRPC.TL_document();
        document.id = 0;
        document.access_hash = 0;
        document.file_reference = new byte[0];
        document.date = org.telegram.tgnet.ConnectionsManager.getInstance(account).getCurrentTime();
        document.mime_type = mime;
        document.size = ready.length();
        document.dc_id = 0;

        final org.telegram.tgnet.TLRPC.TL_documentAttributeAudio audioAttr =
            new org.telegram.tgnet.TLRPC.TL_documentAttributeAudio();
        audioAttr.title = title;
        audioAttr.performer = artist;
        audioAttr.duration = Math.max(0, durationSec);
        audioAttr.voice = false;
        audioAttr.flags = (!TextUtils.isEmpty(title) ? 1 : 0) | (!TextUtils.isEmpty(artist) ? 2 : 0);
        document.attributes.add(audioAttr);

        final org.telegram.tgnet.TLRPC.TL_documentAttributeFilename nameAttr =
            new org.telegram.tgnet.TLRPC.TL_documentAttributeFilename();
        nameAttr.file_name = fileDisplayName;
        document.attributes.add(nameAttr);

        if (coverThumb != null) {
            document.thumbs.add(coverThumb);
            document.flags |= 1;
        }

        final org.telegram.tgnet.TLRPC.TL_message msg = new org.telegram.tgnet.TLRPC.TL_message();
        msg.attachPath = ready.getAbsolutePath();
        msg.media = new org.telegram.tgnet.TLRPC.TL_messageMediaDocument();
        msg.media.document = document;
        msg.media.flags |= 1;
        msg.flags |= 512;
        msg.message = "";

        final ArrayList<org.telegram.messenger.MessageObject> list = new ArrayList<>(1);
        list.add(new org.telegram.messenger.MessageObject(account, msg, false, false));
        org.telegram.messenger.SendMessagesHelper.prepareSendingAudioDocuments(
            org.telegram.messenger.AccountInstance.getInstance(account),
            list, "", peer, null, replyToTopMsg, null,
            notify, scheduleDate, 0, null, null, 0, false, 0
        );
    }

    private static void sendNativeTrackToPeerAsync(
        int account,
        org.telegram.messenger.MessageObject mo,
        long peer,
        boolean notify,
        int scheduleDate,
        org.telegram.messenger.MessageObject replyToTopMsg,
        long monoForumPeerId
    ) {
        ensureSavedLoaded();
        final String attach = mo.messageOwner != null ? mo.messageOwner.attachPath : null;
        IosgramMusicTrack track = findTrackByUri(attach);
        final String moAuthor = mo.getMusicAuthor() != null ? mo.getMusicAuthor() : "";
        final String moTitle = mo.getMusicTitle() != null ? mo.getMusicTitle() : "";
        if (track != null && (TextUtils.isEmpty(track.artist) && !TextUtils.isEmpty(moAuthor))) {
            track = new IosgramMusicTrack(
                track.providerId, track.trackId,
                !TextUtils.isEmpty(moTitle) ? moTitle : track.title,
                moAuthor, track.album,
                track.durationSec > 0 ? track.durationSec : (int) Math.round(mo.getDuration()),
                track.coverUrl, track.webUrl
            );
        }
        final String artist = track != null && !TextUtils.isEmpty(track.artist) ? track.artist : moAuthor;
        final String title = track != null && !TextUtils.isEmpty(track.title)
            ? track.title : (!TextUtils.isEmpty(moTitle) ? moTitle : "Track");
        final int durationSec = track != null && track.durationSec > 0
            ? track.durationSec : Math.max(0, (int) Math.round(mo.getDuration()));
        final String webUrl = track != null && !TextUtils.isEmpty(track.webUrl)
            ? track.webUrl : (mo.messageOwner != null && mo.messageOwner.message != null ? mo.messageOwner.message : "");
        final long docId = track != null ? track.ensureDocId() : (mo.getDocument() != null ? mo.getDocument().id : 0L);
        final String coverUrl = track != null && !TextUtils.isEmpty(track.coverUrl) ? track.coverUrl : null;
        final boolean isEncrypted = org.telegram.messenger.DialogObject.isEncryptedDialog(peer);
        final String baseName = sanitizeShareBaseName(artist, title);
        final IosgramMusicTrack finalTrack = track;

        // Fast path: if already cached, encode cover thumb & resolve duration off-UI and send immediately.
        final File instantCached = getShareableCachedFile(docId, artist, title);
        if (instantCached != null) {
            final boolean needCoverFetch = !TextUtils.isEmpty(coverUrl) && getCachedShareCoverFile(docId) == null;
            final Runnable prep = () -> {
                final String[] fmt = detectAudioFormat(instantCached, finalTrack != null ? finalTrack.mimeType : null, null);
                final File coverFile = ensureCoverCachedForShare(coverUrl, docId);
                final org.telegram.tgnet.TLRPC.PhotoSize thumb = buildShareCoverThumb(coverFile, instantCached, isEncrypted);
                final int resolvedDur = resolveAudioDurationSec(instantCached, durationSec);
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        dispatchShareableAudioToTelegram(account, instantCached, fmt[1], artist, title, resolvedDur, baseName + fmt[0], peer, notify, scheduleDate, replyToTopMsg, thumb);
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                });
            };
            if (needCoverFetch) {
                new Thread(prep, "iosgramMusicCover").start();
            } else {
                CACHE_POOL.execute(prep);
            }
            return;
        }

        // Notify user quickly only if download takes > 450ms
        final java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean(false);
        final Runnable slowToast = () -> {
            if (!done.get()) {
                android.widget.Toast.makeText(
                    org.telegram.messenger.ApplicationLoader.applicationContext,
                    org.telegram.ui.iosgram.IosgramConfig.t("Отправка трека…", "Sending track…"),
                    android.widget.Toast.LENGTH_SHORT).show();
            }
        };
        AndroidUtilities.runOnUIThread(slowToast, 450L);

        // Use a dedicated daemon thread (not Utilities.globalQueue) so a slow track never blocks Telegram's global queue.
        new Thread(() -> {
            File ready = null;
            String mime = "audio/mpeg";
            String ext = ".mp3";
            org.telegram.tgnet.TLRPC.PhotoSize coverThumb = null;
            int resolvedDur = durationSec;
            try {
                final File cached = ensureTrackDownloadedForShare(finalTrack, docId);
                if (cached != null && cached.isFile() && cached.length() > 16_384L) {
                    final String[] fmt = detectAudioFormat(cached, finalTrack != null ? finalTrack.mimeType : null, null);
                    ext = fmt[0];
                    mime = fmt[1];
                    ready = getShareableCachedFile(docId, artist, title);
                    if (ready == null) {
                        ready = cached;
                    }
                    final File coverFile = ensureCoverCachedForShare(coverUrl, docId);
                    coverThumb = buildShareCoverThumb(coverFile, ready, isEncrypted);
                    resolvedDur = resolveAudioDurationSec(ready, durationSec);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                done.set(true);
            }

            final File finalReady = ready;
            final String finalMime = mime;
            final String finalName = baseName + ext;
            final org.telegram.tgnet.TLRPC.PhotoSize finalThumb = coverThumb;
            final int finalDur = resolvedDur;
            AndroidUtilities.runOnUIThread(() -> {
                AndroidUtilities.cancelRunOnUIThread(slowToast);
                try {
                    if (finalReady != null && finalReady.isFile() && finalReady.length() > 0) {
                        dispatchShareableAudioToTelegram(account, finalReady, finalMime, artist, title, finalDur, finalName, peer, notify, scheduleDate, replyToTopMsg, finalThumb);
                    } else if (!TextUtils.isEmpty(webUrl)) {
                        final String label = artist.isEmpty() ? title : (artist + " — " + title);
                        final String body = label + "\n" + webUrl;
                        final org.telegram.messenger.SendMessagesHelper.SendMessageParams params =
                            org.telegram.messenger.SendMessagesHelper.SendMessageParams.of(
                                body, peer, null, replyToTopMsg, null, true, null, null, null, notify, scheduleDate, 0, null, false);
                        params.monoForumPeer = monoForumPeerId;
                        org.telegram.messenger.SendMessagesHelper.getInstance(account).sendMessage(params);
                    } else {
                        android.widget.Toast.makeText(
                            org.telegram.messenger.ApplicationLoader.applicationContext,
                            org.telegram.ui.iosgram.IosgramConfig.t("Не удалось загрузить трек для отправки", "Could not fetch track to share"),
                            android.widget.Toast.LENGTH_SHORT).show();
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            });
        }, "iosgramMusicShare").start();
    }
}
