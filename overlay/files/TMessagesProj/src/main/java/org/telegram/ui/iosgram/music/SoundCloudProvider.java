package org.telegram.ui.iosgram.music;

import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.iosgram.IosgramConfig;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Native SoundCloud HTTP v2 provider ({@code api-v2.soundcloud.com}).
 * <ul>
 *   <li>Uses consistent Desktop Chrome headers, persistent UUID {@code sc_anonymous_id} cookie,
 *       and extracted {@code app_version} to avoid anomalous-session resets/403s.</li>
 *   <li>Auto-discovers and caches {@code client_id} (48 h TTL) from SoundCloud JS bundles across
 *       {@code /discover}, {@code /}, and {@code m.soundcloud.com}, refreshing strictly once on
 *       HTTP 401/403.</li>
 *   <li>Supports optional custom reverse-proxy base URL ({@code https://...}), OAuth token
 *       ({@code OAuth ...}), or manual 32-char {@code client_id}.</li>
 *   <li>Full typed catalog search ({@code tracks}, {@code albums}, {@code playlists}, {@code artists}),
 *       cursor/offset pagination, playlist track hydration in batches of 50, artist page browse,
 *       and honest 30 s Go+ preview tagging (never silently substitutes another provider).</li>
 * </ul>
 */
public final class SoundCloudProvider implements IosgramMusicProvider {

    public static final String ID = "soundcloud";
    private static final String DEFAULT_API_BASE = "https://api-v2.soundcloud.com";
    private static final String PREF_CID = "sc_cached_client_id";
    private static final String PREF_CID_TS = "sc_cached_client_id_ts";
    private static final String PREF_APP_VER = "sc_cached_app_version";
    private static final String PREF_ANON_ID = "sc_anonymous_id_uuid";
    private static final long CID_TTL_MS = 48L * 3600_000L;

    private static final Pattern SCRIPT_SRC = Pattern.compile("src=[\"'](https://a-v2\\.sndcdn\\.com/assets/[^\"']+\\.js)[\"']");
    private static final Pattern CLIENT_ID_RE = Pattern.compile("client_id[\"']?\\s*[:=]\\s*[\"']([a-zA-Z0-9]{32})[\"']");
    private static final Pattern APP_VERSION_RE = Pattern.compile("window\\.__sc_version\\s*=\\s*[\"'](\\d{8,14})[\"']");

    private static volatile String cachedClientId;
    private static volatile long clientIdWallMs;
    private static volatile String cachedAppVersion;
    private static volatile String cachedAnonId;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "SoundCloud";
    }

    @Override
    public boolean requiresToken() {
        return false;
    }

    @Override
    public EnumSet<Capability> capabilities() {
        return EnumSet.of(
            Capability.SEARCH_TRACKS,
            Capability.SEARCH_ALBUMS,
            Capability.SEARCH_PLAYLISTS,
            Capability.SEARCH_ARTISTS,
            Capability.ARTIST_PAGE,
            Capability.PAGINATION,
            Capability.RESOLVE_URL,
            Capability.NO_AUTH_REQUIRED,
            Capability.OPTIONAL_AUTH,
            Capability.HLS_STREAMS,
            Capability.PREVIEW_FALLBACK
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return IosgramConfig.t(
            "Работает без ключа. По желанию укажите OAuth-токен (OAuth ...), свой 32-символьный client_id или URL прокси-зеркала (https://...). При сбросе соединения (DPI/блокировка) нужен SOCKS5-прокси, VPN или зеркало.",
            "Works without a token. Optionally supply an OAuth token (OAuth ...), custom 32-char client_id, or reverse-proxy mirror URL (https://...). If your network resets TLS (DPI/ISP block), use a SOCKS5 proxy, VPN, or mirror.");
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("soundcloud.com/") || lower.contains("snd.sc/");
    }

    private static boolean isCustomProxyBase(String token) {
        if (TextUtils.isEmpty(token)) return false;
        final String t = token.trim().toLowerCase(Locale.ROOT);
        return t.startsWith("https://") || t.startsWith("http://");
    }

    private static String apiBaseFor(String token) {
        if (isCustomProxyBase(token)) {
            String t = token.trim();
            while (t.endsWith("/")) t = t.substring(0, t.length() - 1);
            return t;
        }
        return DEFAULT_API_BASE;
    }

    private static boolean isCustomClientId(String token) {
        if (TextUtils.isEmpty(token)) return false;
        final String t = token.trim();
        return t.length() == 32 && t.matches("[a-zA-Z0-9]{32}");
    }

    private static boolean isOAuthToken(String token) {
        if (TextUtils.isEmpty(token)) return false;
        final String t = token.trim();
        return !isCustomClientId(t) && !isCustomProxyBase(t);
    }

    private static String getOrCreateAnonId() {
        if (!TextUtils.isEmpty(cachedAnonId)) return cachedAnonId;
        synchronized (SoundCloudProvider.class) {
            if (!TextUtils.isEmpty(cachedAnonId)) return cachedAnonId;
            try {
                final SharedPreferences sp = IosgramMusicProviders.prefs();
                String id = sp.getString(PREF_ANON_ID, "");
                if (TextUtils.isEmpty(id)) {
                    id = UUID.randomUUID().toString();
                    sp.edit().putString(PREF_ANON_ID, id).apply();
                }
                cachedAnonId = id;
                return id;
            } catch (Throwable ignore) {
                cachedAnonId = UUID.randomUUID().toString();
                return cachedAnonId;
            }
        }
    }

    private static Map<String, String> webPageHeaders() {
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
        h.put("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
        h.put("Accept-Language", "en-US,en;q=0.9,ru;q=0.8");
        h.put("Cookie", "sc_anonymous_id=" + getOrCreateAnonId());
        return h;
    }

    private static Map<String, String> apiHeaders(String token) {
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
        h.put("Origin", "https://soundcloud.com");
        h.put("Referer", "https://soundcloud.com/");
        h.put("Accept", "application/json, text/javascript, */*; q=0.1");
        h.put("Accept-Language", "en-US,en;q=0.9,ru;q=0.8");
        h.put("Cookie", "sc_anonymous_id=" + getOrCreateAnonId());
        if (isOAuthToken(token)) {
            final String t = token.trim();
            h.put("Authorization", t.startsWith("OAuth ") || t.startsWith("Bearer ") ? t : ("OAuth " + t));
        }
        return h;
    }

    private String getClientId(String token, boolean forceRefresh) throws IOException {
        if (isCustomClientId(token)) {
            return token.trim();
        }
        final long nowWall = System.currentTimeMillis();
        if (!forceRefresh && !TextUtils.isEmpty(cachedClientId) && nowWall - clientIdWallMs < CID_TTL_MS) {
            return cachedClientId;
        }
        synchronized (SoundCloudProvider.class) {
            if (!forceRefresh) {
                if (!TextUtils.isEmpty(cachedClientId) && nowWall - clientIdWallMs < CID_TTL_MS) {
                    return cachedClientId;
                }
                try {
                    final SharedPreferences sp = IosgramMusicProviders.prefs();
                    final String saved = sp.getString(PREF_CID, "");
                    final long savedTs = sp.getLong(PREF_CID_TS, 0L);
                    final String savedVer = sp.getString(PREF_APP_VER, "");
                    if (!TextUtils.isEmpty(savedVer)) cachedAppVersion = savedVer;
                    if (!TextUtils.isEmpty(saved) && saved.length() == 32 && nowWall - savedTs < CID_TTL_MS && nowWall >= savedTs) {
                        cachedClientId = saved;
                        clientIdWallMs = savedTs;
                        return saved;
                    }
                } catch (Throwable ignore) {
                }
            }
            final String[] pages = {
                "https://soundcloud.com",
                "https://soundcloud.com/discover",
                "https://m.soundcloud.com"
            };
            IOException lastIo = null;
            for (String pageUrl : pages) {
                IosgramMusicNet.checkNotCancelled();
                final IosgramMusicNet.Response resp;
                try {
                    resp = IosgramMusicNet.getWithStatus(pageUrl, webPageHeaders(), 7000, 600_000);
                } catch (IOException ioe) {
                    lastIo = ioe;
                    final ProviderException classified = IosgramMusicNet.classifyError(ioe, displayName());
                    if (classified.kind == ErrorKind.PROXY_BLOCKED || classified.kind == ErrorKind.OFFLINE) {
                        throw classified;
                    }
                    continue;
                }
                if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
                    if (resp.code == 403 || resp.code == 429) {
                        throw IosgramMusicNet.httpError(resp.code, displayName(), isOAuthToken(token));
                    }
                    continue;
                }
                final String html = resp.body;
                final Matcher vm = APP_VERSION_RE.matcher(html);
                if (vm.find()) {
                    cachedAppVersion = vm.group(1);
                }
                // Some pages inline client_id directly in hydration JSON
                final Matcher inlineCm = CLIENT_ID_RE.matcher(html);
                if (inlineCm.find()) {
                    final String found = inlineCm.group(1);
                    persistClientId(found);
                    return found;
                }
                final Matcher m = SCRIPT_SRC.matcher(html);
                final ArrayList<String> scripts = new ArrayList<>();
                while (m.find()) {
                    scripts.add(m.group(1));
                }
                final ArrayList<String> candidates = new ArrayList<>();
                for (int i = scripts.size() - 1; i >= Math.max(0, scripts.size() - 16); i--) {
                    candidates.add(scripts.get(i));
                }
                if (candidates.isEmpty()) continue;

                // Fetch trailing JS bundles concurrently (up to 4 threads) and return on the first match
                final java.util.concurrent.atomic.AtomicReference<String> foundRef = new java.util.concurrent.atomic.AtomicReference<>(null);
                final java.util.concurrent.atomic.AtomicReference<IOException> errRef = new java.util.concurrent.atomic.AtomicReference<>(null);
                final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(candidates.size());
                final java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(Math.min(4, candidates.size()));
                try {
                    for (String jsUrl : candidates) {
                        pool.execute(() -> {
                            try {
                                if (foundRef.get() != null || Thread.currentThread().isInterrupted()) return;
                                final Map<String, String> jsHeaders = new HashMap<>();
                                jsHeaders.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
                                jsHeaders.put("Referer", "https://soundcloud.com/");
                                final String js = IosgramMusicNet.get(jsUrl, jsHeaders, 6000, 2_000_000);
                                if (TextUtils.isEmpty(js) || foundRef.get() != null) return;
                                final Matcher cm = CLIENT_ID_RE.matcher(js);
                                if (cm.find()) {
                                    if (foundRef.compareAndSet(null, cm.group(1))) {
                                        while (latch.getCount() > 0) latch.countDown();
                                    }
                                }
                            } catch (IOException ioe) {
                                errRef.compareAndSet(null, ioe);
                            } finally {
                                latch.countDown();
                            }
                        });
                    }
                    try {
                        latch.await(9, java.util.concurrent.TimeUnit.SECONDS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Cancelled", ie);
                    }
                } finally {
                    pool.shutdownNow();
                }
                final String found = foundRef.get();
                if (!TextUtils.isEmpty(found)) {
                    persistClientId(found);
                    return found;
                }
                if (errRef.get() != null) {
                    lastIo = errRef.get();
                }
            }
            if (lastIo != null) {
                throw IosgramMusicNet.classifyError(lastIo, displayName());
            }
            throw new ProviderException(ErrorKind.PROVIDER_ERROR, 0,
                IosgramConfig.t("SoundCloud: не удалось получить client_id", "SoundCloud: client_id discovery failed"));
        }
    }

    private static void persistClientId(String found) {
        cachedClientId = found;
        clientIdWallMs = System.currentTimeMillis();
        try {
            final SharedPreferences.Editor ed = IosgramMusicProviders.prefs().edit()
                .putString(PREF_CID, found)
                .putLong(PREF_CID_TS, clientIdWallMs);
            if (!TextUtils.isEmpty(cachedAppVersion)) {
                ed.putString(PREF_APP_VER, cachedAppVersion);
            }
            ed.apply();
        } catch (Throwable ignore) {
        }
    }

    private String apiGet(String pathOrFullUrl, String token) throws IOException {
        final boolean isFull = pathOrFullUrl.startsWith("https://") || pathOrFullUrl.startsWith("http://");
        final String base = apiBaseFor(token);
        final boolean hasCustomProxy = isCustomProxyBase(token);
        String cid = hasCustomProxy ? "" : getClientId(token, false);
        final Map<String, String> h = apiHeaders(token);
        IosgramMusicNet.Response resp;
        try {
            resp = IosgramMusicNet.getWithStatus(appendApiParams(isFull ? pathOrFullUrl : (base + pathOrFullUrl), cid), h, 8000, 1_800_000);
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        }
        // Single refresh strictly on 401/403 (rotated client_id)
        if ((resp.code == 401 || resp.code == 403) && !isCustomClientId(token) && !hasCustomProxy) {
            cid = getClientId(token, true);
            try {
                resp = IosgramMusicNet.getWithStatus(appendApiParams(isFull ? pathOrFullUrl : (base + pathOrFullUrl), cid), h, 8000, 1_800_000);
            } catch (IOException ioe) {
                throw IosgramMusicNet.classifyError(ioe, displayName());
            }
        }
        if (!resp.isSuccess()) {
            throw IosgramMusicNet.httpError(resp.code, displayName(), isOAuthToken(token));
        }
        return resp.body;
    }

    private static String appendApiParams(String url, String cid) {
        final StringBuilder sb = new StringBuilder(url);
        boolean hasQ = url.contains("?");
        if (!TextUtils.isEmpty(cid) && !url.contains("client_id=")) {
            sb.append(hasQ ? '&' : '?').append("client_id=").append(IosgramMusicNet.enc(cid));
            hasQ = true;
        }
        if (!TextUtils.isEmpty(cachedAppVersion) && !url.contains("app_version=")) {
            sb.append(hasQ ? '&' : '?').append("app_version=").append(IosgramMusicNet.enc(cachedAppVersion));
            hasQ = true;
        }
        if (!url.contains("app_locale=")) {
            sb.append(hasQ ? '&' : '?').append("app_locale=en");
        }
        return sb.toString();
    }

    @Override
    public SearchPage search(String query, int limit, String token) throws IOException {
        return search(query, SearchCategory.ALL, limit, null, token);
    }

    @Override
    public SearchPage search(String query, SearchCategory category, int limit, String cursor, String token) throws IOException {
        final SearchPage page = new SearchPage();
        page.providerId = ID;
        page.category = category != null ? category : SearchCategory.ALL;
        if (TextUtils.isEmpty(query)) return page;
        final int lim = Math.max(5, Math.min(40, limit));

        final String requestTarget;
        if (!TextUtils.isEmpty(cursor) && (cursor.startsWith("https://api-v2.soundcloud.com/") || cursor.startsWith("/"))) {
            requestTarget = cursor;
        } else {
            int offset = 0;
            if (!TextUtils.isEmpty(cursor)) {
                try {
                    offset = Math.max(0, Integer.parseInt(cursor.trim()));
                } catch (NumberFormatException ignore) {
                }
            }
            final String endpoint;
            switch (page.category) {
                case TRACKS: endpoint = "/search/tracks"; break;
                case ALBUMS: endpoint = "/search/albums"; break;
                case PLAYLISTS: endpoint = "/search/playlists_without_albums"; break;
                case ARTISTS: endpoint = "/search/users"; break;
                default: endpoint = "/search"; break;
            }
            requestTarget = endpoint + "?q=" + IosgramMusicNet.enc(query)
                + "&limit=" + lim + "&offset=" + offset + "&linked_partitioning=1";
        }

        final String raw = apiGet(requestTarget, token);
        if (TextUtils.isEmpty(raw)) return page;
        try {
            final JSONObject root = new JSONObject(raw);
            final JSONArray col = root.optJSONArray("collection");
            if (col != null) {
                for (int i = 0; i < col.length(); i++) {
                    final JSONObject item = col.optJSONObject(i);
                    if (item == null) continue;
                    final String kind = item.optString("kind", "");
                    if ("track".equals(kind)) {
                        final IosgramMusicTrack tr = parseTrack(item);
                        if (tr != null) page.tracks.add(tr);
                    } else if ("playlist".equals(kind) || "system-playlist".equals(kind)) {
                        final IosgramMusicAlbum al = parsePlaylist(item, page.category == SearchCategory.ALBUMS);
                        if (al != null) {
                            if (al.isPlaylist() && page.category != SearchCategory.ALBUMS) {
                                page.playlists.add(al);
                            } else {
                                al.kind = IosgramMusicAlbum.Kind.ALBUM;
                                page.albums.add(al);
                            }
                        }
                    } else if ("user".equals(kind)) {
                        final IosgramMusicArtist ar = parseArtist(item);
                        if (ar != null) page.artists.add(ar);
                    }
                }
            }
            final String nextHref = root.optString("next_href", "").trim();
            if (!TextUtils.isEmpty(nextHref) && !"null".equalsIgnoreCase(nextHref) && !page.isEmpty()) {
                // Rewrite next_href to relative path when using a custom mirror proxy
                if (isCustomProxyBase(token) && nextHref.startsWith("https://api-v2.soundcloud.com")) {
                    page.nextCursor = nextHref.substring("https://api-v2.soundcloud.com".length());
                } else {
                    page.nextCursor = stripQueryParam(nextHref, "client_id");
                }
                page.hasMore = true;
            }
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("SoundCloud: ошибка разбора ответа", "SoundCloud: search parse error"), e);
        }
        return page;
    }

    private static String stripQueryParam(String url, String key) {
        try {
            final Uri u = Uri.parse(url);
            final Uri.Builder b = u.buildUpon().clearQuery();
            for (String name : u.getQueryParameterNames()) {
                if (!key.equals(name)) {
                    b.appendQueryParameter(name, u.getQueryParameter(name));
                }
            }
            return b.build().toString();
        } catch (Throwable ignore) {
            return url;
        }
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        page.providerId = ID;
        if (TextUtils.isEmpty(url)) return page;
        String target = url.trim();
        if (target.contains("on.soundcloud.com") || target.contains("snd.sc")) {
            try {
                target = IosgramMusicNet.resolveFinalRedirect(target, webPageHeaders(), 7500);
            } catch (IOException ioe) {
                throw IosgramMusicNet.classifyError(ioe, displayName());
            }
        }
        final String raw = apiGet("/resolve?url=" + IosgramMusicNet.enc(target), token);
        if (TextUtils.isEmpty(raw)) return page;
        try {
            final JSONObject obj = new JSONObject(raw);
            final String kind = obj.optString("kind", "");
            if ("track".equals(kind)) {
                final IosgramMusicTrack tr = parseTrack(obj);
                if (tr != null) page.tracks.add(tr);
            } else if ("playlist".equals(kind) || "system-playlist".equals(kind)) {
                final IosgramMusicAlbum al = parsePlaylist(obj, false);
                if (al != null) {
                    final IosgramMusicAlbum hydrated = al.tracks.size() < al.trackCount ? fetchAlbum(al, token) : al;
                    if (hydrated.isPlaylist()) page.playlists.add(hydrated);
                    else page.albums.add(hydrated);
                    page.tracks.addAll(hydrated.tracks);
                }
            } else if ("user".equals(kind)) {
                final IosgramMusicArtist ar = parseArtist(obj);
                if (ar != null) {
                    final IosgramMusicArtist full = fetchArtist(ar, token);
                    page.artists.add(full);
                    page.tracks.addAll(full.topTracks);
                }
            }
        } catch (IOException ioe) {
            throw ioe;
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("SoundCloud: ошибка разбора ссылки", "SoundCloud: link parse error"), e);
        }
        return page;
    }

    @Override
    public IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.albumId)) return stub;
        final String raw = apiGet("/playlists/" + IosgramMusicNet.enc(stub.albumId) + "?representation=full", token);
        if (TextUtils.isEmpty(raw)) return stub;
        try {
            final JSONObject obj = new JSONObject(raw);
            final IosgramMusicAlbum parsed = parsePlaylist(obj, stub.kind == IosgramMusicAlbum.Kind.ALBUM);
            if (parsed == null) return stub;
            final ArrayList<Long> orderedIds = new ArrayList<>();
            final HashMap<Long, IosgramMusicTrack> byId = new HashMap<>();
            for (IosgramMusicTrack t : parsed.tracks) {
                try {
                    byId.put(Long.parseLong(t.trackId), t);
                } catch (NumberFormatException ignore) {
                }
            }
            final ArrayList<String> missingIds = new ArrayList<>();
            final JSONArray arr = obj.optJSONArray("tracks");
            if (arr != null) {
                for (int i = 0; i < arr.length() && i < 200; i++) {
                    final JSONObject ti = arr.optJSONObject(i);
                    if (ti == null) continue;
                    final long tid = ti.optLong("id", 0L);
                    if (tid == 0L) continue;
                    orderedIds.add(tid);
                    if (!byId.containsKey(tid)) {
                        missingIds.add(String.valueOf(tid));
                    }
                }
            }
            // Hydrate stub track IDs in batches of 50 preserving original playlist track order
            for (int start = 0; start < missingIds.size(); start += 50) {
                IosgramMusicNet.checkNotCancelled();
                final int end = Math.min(missingIds.size(), start + 50);
                final String idsParam = TextUtils.join(",", missingIds.subList(start, end));
                final String tracksRaw = apiGet("/tracks?ids=" + IosgramMusicNet.enc(idsParam), token);
                if (TextUtils.isEmpty(tracksRaw)) continue;
                final JSONArray hydratedArr = new JSONArray(tracksRaw);
                for (int j = 0; j < hydratedArr.length(); j++) {
                    final IosgramMusicTrack tr = parseTrack(hydratedArr.optJSONObject(j));
                    if (tr != null) {
                        if (TextUtils.isEmpty(tr.album)) tr.album = parsed.title;
                        if (TextUtils.isEmpty(tr.coverUrl)) tr.coverUrl = parsed.coverUrl;
                        try {
                            byId.put(Long.parseLong(tr.trackId), tr);
                        } catch (NumberFormatException ignore) {
                        }
                    }
                }
            }
            if (!orderedIds.isEmpty()) {
                parsed.tracks.clear();
                int num = 1;
                for (Long tid : orderedIds) {
                    final IosgramMusicTrack tr = byId.get(tid);
                    if (tr != null) {
                        tr.trackNum = num++;
                        parsed.tracks.add(tr);
                    }
                }
            }
            if (TextUtils.isEmpty(parsed.coverUrl)) {
                for (IosgramMusicTrack tr : parsed.tracks) {
                    if (!TextUtils.isEmpty(tr.coverUrl)) {
                        parsed.coverUrl = tr.coverUrl.replace("-large.", "-t500x500.");
                        break;
                    }
                }
            }
            if (parsed.trackCount <= 0) parsed.trackCount = parsed.tracks.size();
            return parsed;
        } catch (IOException ioe) {
            throw ioe;
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("SoundCloud: не удалось загрузить треклист", "SoundCloud: failed to parse tracklist"), e);
        }
    }

    @Override
    public IosgramMusicArtist fetchArtist(IosgramMusicArtist stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.artistId)) return stub;
        final String tracksRaw = apiGet("/users/" + IosgramMusicNet.enc(stub.artistId) + "/tracks?limit=30&linked_partitioning=1", token);
        if (!TextUtils.isEmpty(tracksRaw)) {
            try {
                final JSONArray col = new JSONObject(tracksRaw).optJSONArray("collection");
                stub.topTracks.clear();
                if (col != null) {
                    for (int i = 0; i < col.length(); i++) {
                        final IosgramMusicTrack tr = parseTrack(col.optJSONObject(i));
                        if (tr != null) stub.topTracks.add(tr);
                    }
                }
            } catch (Exception ignore) {
            }
        }
        try {
            final String albumsRaw = apiGet("/users/" + IosgramMusicNet.enc(stub.artistId) + "/playlists?limit=20&linked_partitioning=1", token);
            if (!TextUtils.isEmpty(albumsRaw)) {
                final JSONArray col = new JSONObject(albumsRaw).optJSONArray("collection");
                stub.albums.clear();
                if (col != null) {
                    for (int i = 0; i < col.length(); i++) {
                        final IosgramMusicAlbum al = parsePlaylist(col.optJSONObject(i), false);
                        if (al != null) stub.albums.add(al);
                    }
                }
            }
        } catch (Exception ignore) {
        }
        return stub;
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null || TextUtils.isEmpty(track.trackId)) {
            throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
                IosgramConfig.t("Некорректный трек SoundCloud", "Invalid SoundCloud track"));
        }
        final String raw = apiGet("/tracks/" + IosgramMusicNet.enc(track.trackId), token);
        if (TextUtils.isEmpty(raw)) {
            throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
                IosgramConfig.t("Трек недоступен в SoundCloud", "Track unavailable on SoundCloud"));
        }
        try {
            final JSONObject obj = new JSONObject(raw);
            final String trackAuth = obj.optString("track_authorization", "");
            final JSONObject media = obj.optJSONObject("media");
            final JSONArray transcodings = media != null ? media.optJSONArray("transcodings") : null;
            if (transcodings == null || transcodings.length() == 0) {
                if (IosgramMusicProviders.allowCrossProviderFallback()) {
                    final IosgramMusicStream fb = IosgramMusicProviders.resolveCrossProviderFallback(track, ID);
                    if (fb != null) return fb;
                }
                throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
                    IosgramConfig.t("В SoundCloud нет доступного аудиопотока для этого трека", "No playable SoundCloud audio stream"));
            }
            // Prefer progressive MP3/AAC -> HLS MP3 -> HLS MP4/AAC -> HLS Opus/OGG (lowest priority to avoid FFmpeg Opus/OGG decoder crash) -> snipped preview
            final ArrayList<JSONObject> candidates = new ArrayList<>();
            for (int pass = 0; pass < 5; pass++) {
                for (int i = 0; i < transcodings.length(); i++) {
                    final JSONObject tc = transcodings.optJSONObject(i);
                    if (tc == null) continue;
                    final boolean snipped = tc.optBoolean("snipped", false);
                    if (pass < 4 && snipped) continue;
                    if (pass == 4 && !snipped) continue;
                    final JSONObject fmt = tc.optJSONObject("format");
                    final String proto = fmt != null ? fmt.optString("protocol", "").toLowerCase(Locale.ROOT) : "";
                    final String mime = fmt != null ? fmt.optString("mime_type", "").toLowerCase(Locale.ROOT) : "";
                    final String preset = tc.optString("preset", "").toLowerCase(Locale.ROOT);
                    // Skip encrypted HLS (e.g. encrypted-hls) because SoundCloud DRM keys require Widevine/PlayReady
                    if (proto.contains("encrypted")) continue;
                    final boolean match;
                    if (pass == 0) match = "progressive".equals(proto);
                    else if (pass == 1) match = proto.contains("hls") && (mime.contains("mpeg") || preset.contains("mp3"));
                    else if (pass == 2) match = proto.contains("hls") && (mime.contains("mp4") || preset.contains("aac"));
                    else if (pass == 3) match = proto.contains("hls") && (mime.contains("ogg") || preset.contains("opus"));
                    else match = "progressive".equals(proto) || proto.contains("hls");
                    if (match && !candidates.contains(tc)) {
                        candidates.add(tc);
                    }
                }
            }
            if (candidates.isEmpty()) {
                for (int i = 0; i < transcodings.length(); i++) {
                    final JSONObject tc = transcodings.optJSONObject(i);
                    if (tc != null) candidates.add(tc);
                }
            }
            // If only snipped candidates exist and user opted in to cross-provider fallback
            boolean allSnipped = !candidates.isEmpty();
            for (JSONObject c : candidates) {
                if (!c.optBoolean("snipped", false)) { allSnipped = false; break; }
            }
            if (allSnipped && IosgramMusicProviders.allowCrossProviderFallback()) {
                final IosgramMusicStream fb = IosgramMusicProviders.resolveCrossProviderFallback(track, ID);
                if (fb != null) {
                    track.isPreview = false;
                    track.previewDurationSec = 0;
                    return fb;
                }
            }

            JSONObject chosen = null;
            String finalUrl = "";
            boolean refreshedCid = false;
            for (JSONObject tc : candidates) {
                final String tcUrl = tc.optString("url", "");
                if (TextUtils.isEmpty(tcUrl)) continue;
                try {
                    String streamJson = fetchTranscodingUrl(tcUrl, trackAuth, token, false);
                    if (TextUtils.isEmpty(streamJson) && !refreshedCid && !isCustomClientId(token) && !isCustomProxyBase(token)) {
                        refreshedCid = true;
                        streamJson = fetchTranscodingUrl(tcUrl, trackAuth, token, true);
                    }
                    if (!TextUtils.isEmpty(streamJson)) {
                        final String candidateUrl = new JSONObject(streamJson).optString("url", "");
                        if (!TextUtils.isEmpty(candidateUrl) && (candidateUrl.startsWith("https://") || candidateUrl.startsWith("http://"))) {
                            chosen = tc;
                            finalUrl = candidateUrl;
                            break;
                        }
                    }
                } catch (Throwable ignore) {
                }
            }
            if (chosen == null || TextUtils.isEmpty(finalUrl)) {
                throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
                    IosgramConfig.t("SoundCloud не вернул рабочую ссылку на поток", "SoundCloud returned no playable stream URL"));
            }
            final JSONObject fmt = chosen.optJSONObject("format");
            final String proto = fmt != null ? fmt.optString("protocol", "").toLowerCase(Locale.ROOT) : "";
            final String preset = chosen.optString("preset", "").toLowerCase(Locale.ROOT);
            final boolean chosenHls = proto.contains("hls") || finalUrl.contains(".m3u8") || finalUrl.contains("/playlist");
            final boolean onlySnipped = chosen.optBoolean("snipped", false);
            final int chosenBitrate = preset.contains("256") ? 256 : (preset.contains("160") ? 160 : (preset.contains("opus") ? 64 : 128));
            final long durMs = chosen.optLong("duration", obj.optLong("duration", 0L));
            final int streamDurSec = (int) Math.max(0L, Math.round(durMs / 1000.0));
            track.isPreview = onlySnipped;
            track.previewDurationSec = onlySnipped ? (streamDurSec > 0 && streamDurSec <= 60 ? streamDurSec : 30) : 0;
            track.resolvedFromProviderId = ID;
            final String rawMime = fmt != null ? fmt.optString("mime_type", "") : "";
            final String mime = chosenHls ? "application/x-mpegURL" : (!TextUtils.isEmpty(rawMime) ? rawMime : "audio/mpeg");
            final IosgramMusicStream stream = new IosgramMusicStream(
                finalUrl, mime, chosenHls, 15 * 60_000L, onlySnipped, chosenBitrate,
                onlySnipped ? track.previewDurationSec : track.durationSec);
            stream.resolvedFromProviderId = ID;
            stream.headers.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
            stream.headers.put("Accept", "*/*");
            return stream;
        } catch (IOException e) {
            throw IosgramMusicNet.classifyError(e, displayName());
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("SoundCloud: ошибка разбора потока", "SoundCloud stream parse failed"), e);
        }
    }

    private String fetchTranscodingUrl(String tcUrl, String trackAuth, String token, boolean forceRefreshCid) throws IOException {
        String target = tcUrl;
        if (isCustomProxyBase(token) && target.startsWith("https://api-v2.soundcloud.com")) {
            target = apiBaseFor(token) + target.substring("https://api-v2.soundcloud.com".length());
        }
        final String cid = isCustomProxyBase(token) ? "" : getClientId(token, forceRefreshCid);
        final StringBuilder u = new StringBuilder(appendApiParams(target, cid));
        if (!TextUtils.isEmpty(trackAuth)) {
            u.append("&track_authorization=").append(IosgramMusicNet.enc(trackAuth));
        }
        final IosgramMusicNet.Response r = IosgramMusicNet.getWithStatus(u.toString(), apiHeaders(token), 8000, 65536);
        return r.isSuccess() ? r.body : null;
    }

    private static IosgramMusicTrack parseTrack(JSONObject item) {
        if (item == null) return null;
        final long id = item.optLong("id", 0);
        String title = item.optString("title", "").trim();
        if (id == 0 || TextUtils.isEmpty(title)) return null;
        final JSONObject pubMeta = item.optJSONObject("publisher_metadata");
        String artist = pubMeta != null ? pubMeta.optString("artist", "").trim() : "";
        String album = pubMeta != null ? pubMeta.optString("album_title", "").trim() : "";
        final JSONObject user = item.optJSONObject("user");
        if (TextUtils.isEmpty(artist) && user != null) {
            artist = user.optString("username", "").trim();
        }
        if (pubMeta == null || TextUtils.isEmpty(pubMeta.optString("artist"))) {
            final int sep = title.indexOf(" - ");
            if (sep > 1 && sep + 3 < title.length()) {
                artist = title.substring(0, sep).trim();
                title = title.substring(sep + 3).trim();
            }
        }
        long durMs = item.optLong("full_duration", item.optLong("duration", 0));
        if (durMs <= 0) durMs = item.optLong("duration", 0);
        final int durSec = (int) Math.max(1L, Math.round(durMs / 1000.0));
        String art = item.optString("artwork_url", "");
        if (TextUtils.isEmpty(art) && user != null) {
            art = user.optString("avatar_url", "");
        }
        if (!TextUtils.isEmpty(art)) {
            art = art.replace("-large.", "-t500x500.");
        }
        final String permalink = item.optString("permalink_url", "");
        final IosgramMusicTrack tr = new IosgramMusicTrack(ID, String.valueOf(id), title, artist, album, durSec, art, permalink);
        tr.mimeType = "audio/mpeg";
        final String policy = item.optString("policy", "");
        tr.isPreview = "SNIP".equalsIgnoreCase(policy) || item.optBoolean("snipped", false);
        if (tr.isPreview) {
            final long snipMs = item.optLong("duration", 30_000L);
            tr.previewDurationSec = (snipMs > 0 && snipMs <= 60_000L) ? (int) Math.round(snipMs / 1000.0) : 30;
        }
        return tr;
    }

    private static String optCleanString(JSONObject obj, String key) {
        if (obj == null || obj.isNull(key)) return "";
        final String s = obj.optString(key, "").trim();
        return "null".equalsIgnoreCase(s) ? "" : s;
    }

    private static IosgramMusicAlbum parsePlaylist(JSONObject obj, boolean forceAlbum) {
        if (obj == null) return null;
        final long id = obj.optLong("id", 0);
        final String title = optCleanString(obj, "title");
        if (id == 0 || TextUtils.isEmpty(title)) return null;
        final JSONObject user = obj.optJSONObject("user");
        final String artist = optCleanString(user, "username");
        String art = optCleanString(obj, "artwork_url");
        if (!TextUtils.isEmpty(art)) {
            art = art.replace("-large.", "-t500x500.");
        }
        String year = "";
        String rel = optCleanString(obj, "release_date");
        if (rel.length() < 4) rel = optCleanString(obj, "display_date");
        if (rel.length() < 4) rel = optCleanString(obj, "created_at");
        if (rel.length() >= 4) {
            final String y4 = rel.substring(0, 4);
            if (y4.matches("\\d{4}")) year = y4;
        }
        final String setType = optCleanString(obj, "set_type").toLowerCase(Locale.ROOT);
        final boolean isAlbum = forceAlbum || obj.optBoolean("is_album", false)
            || "album".equals(setType) || "ep".equals(setType) || "single".equals(setType) || "compilation".equals(setType);
        final IosgramMusicAlbum al = new IosgramMusicAlbum(
            ID, String.valueOf(id),
            isAlbum ? IosgramMusicAlbum.Kind.ALBUM : IosgramMusicAlbum.Kind.PLAYLIST,
            title, artist, year, art, optCleanString(obj, "permalink_url"));
        al.trackCount = obj.optInt("track_count", 0);
        al.description = optCleanString(obj, "description");
        if (!setType.isEmpty() && isAlbum) {
            al.subtitle = setType.toUpperCase(Locale.ROOT);
        }
        final JSONArray tracks = obj.optJSONArray("tracks");
        if (tracks != null) {
            int num = 1;
            for (int i = 0; i < tracks.length(); i++) {
                final JSONObject ti = tracks.optJSONObject(i);
                if (ti != null && !TextUtils.isEmpty(optCleanString(ti, "title"))) {
                    final IosgramMusicTrack tr = parseTrack(ti);
                    if (tr != null) {
                        tr.trackNum = num++;
                        if (TextUtils.isEmpty(tr.album)) tr.album = title;
                        if (TextUtils.isEmpty(tr.coverUrl) && !TextUtils.isEmpty(al.coverUrl)) tr.coverUrl = al.coverUrl;
                        al.tracks.add(tr);
                    }
                }
            }
        }
        if (TextUtils.isEmpty(al.coverUrl)) {
            for (IosgramMusicTrack tr : al.tracks) {
                if (!TextUtils.isEmpty(tr.coverUrl)) {
                    al.coverUrl = tr.coverUrl.replace("-large.", "-t500x500.");
                    break;
                }
            }
            if (TextUtils.isEmpty(al.coverUrl) && user != null) {
                final String av = optCleanString(user, "avatar_url");
                if (!TextUtils.isEmpty(av)) al.coverUrl = av.replace("-large.", "-t500x500.");
            }
        }
        return al;
    }

    private static IosgramMusicArtist parseArtist(JSONObject obj) {
        if (obj == null) return null;
        final long id = obj.optLong("id", 0);
        final String name = optCleanString(obj, "username");
        if (id == 0 || TextUtils.isEmpty(name)) return null;
        String avatar = optCleanString(obj, "avatar_url");
        if (!TextUtils.isEmpty(avatar)) {
            avatar = avatar.replace("-large.", "-t500x500.");
        }
        final int followers = obj.optInt("followers_count", 0);
        final int trackCount = obj.optInt("track_count", 0);
        final StringBuilder sub = new StringBuilder();
        if (trackCount > 0) sub.append(IosgramMusicCatalogSheets.formatTrackCount(trackCount));
        if (followers > 0) {
            if (sub.length() > 0) sub.append(", ");
            sub.append(formatCompact(followers));
        }
        final IosgramMusicArtist ar = new IosgramMusicArtist(
            ID, String.valueOf(id), name, sub.toString(), avatar, optCleanString(obj, "permalink_url"));
        ar.description = optCleanString(obj, "description");
        ar.followerCount = followers;
        ar.trackCount = trackCount;
        return ar;
    }

    static String formatCompact(int count) {
        if (count >= 1_000_000) return String.format(Locale.US, "%.1fM", count / 1_000_000.0);
        if (count >= 1_000) return String.format(Locale.US, "%.1fK", count / 1_000.0);
        return String.valueOf(count);
    }
}
