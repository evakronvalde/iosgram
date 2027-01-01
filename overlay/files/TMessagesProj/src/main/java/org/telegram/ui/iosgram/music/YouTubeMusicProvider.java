package org.telegram.ui.iosgram.music;

import android.os.SystemClock;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.iosgram.IosgramConfig;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Native YouTube Music InnerTube HTTP provider ({@code music.youtube.com/youtubei/v1/*}).
 * <ul>
 *   <li>Full typed catalog search: {@code ALL} (single unfiltered request returning top result,
 *       songs, albums, playlists &amp; artists), {@code TRACKS}, {@code ALBUMS}, {@code PLAYLISTS}
 *       (community &amp; featured), and {@code ARTISTS} — using unescaped Base64 protobuf tokens.</li>
 *   <li>Continuation pagination on search and playlist tracklists.</li>
 *   <li>Interactive album ({@code MPREb_*}), playlist ({@code VL*}), and artist ({@code UC*}) browse pages.</li>
 *   <li>Multi-tier direct audio resolver ({@code ANDROID_VR} → {@code IOS} → {@code ANDROID_MUSIC}
 *       → {@code ANDROID} → {@code TVHTML5_SIMPLY_EMBEDDED_PLAYER} → custom/public Piped &amp; Invidious)
 *       reporting accurate bitrate, real duration, and playability errors.</li>
 * </ul>
 */
public final class YouTubeMusicProvider implements IosgramMusicProvider {

    public static final String ID = "ytmusic";
    static final String YTM_API = "https://music.youtube.com/youtubei/v1/";
    static final String YTM_ALT_API = "https://youtubei.googleapis.com/youtubei/v1/";
    static final String YT_API = "https://www.youtube.com/youtubei/v1/";

    private static final String WEB_REMIX_VERSION = "1.20260707.12.00";
    // Raw Base64 protobuf search filter tokens (never URL-encoded %3D inside JSON body)
    private static final String PARAMS_SONGS = "EgWKAQIIAWoMEA4QChADEAQQCRAF";
    private static final String PARAMS_VIDEOS = "EgWKAQIQAWoMEA4QChADEAQQCRAF";
    private static final String PARAMS_ALBUMS = "EgWKAQIYAWoMEA4QChADEAQQCRAF";
    private static final String PARAMS_ARTISTS = "EgWKAQIgAWoMEA4QChADEAQQCRAF";
    private static final String PARAMS_PLAYLISTS_COMMUNITY = "EgeKAQQoAEABagwQDhAKEAMQBBAJEAU=";
    private static final String PARAMS_PLAYLISTS_FEATURED = "EgeKAQQoADgBagwQDhAKEAMQBBAJEAU=";

    // Verified 2026-12 tokenless JS-less InnerTube clients (MetrolistGroup/innertubex, InterTune, yt-dlp #17461/#17866)
    static final String VISIONOS_0_1_VERSION = "0.1";
    static final String VISIONOS_0_1_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15";
    static final String VISIONOS_VERSION = "1.02";
    static final String VISIONOS_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15";
    static final String VISIONOS_1_04_VERSION = "1.04";
    static final String VISIONOS_1_04_UA = "com.google.visionos.youtube/1.04(RealityDevice17,1; U; CPU visionOS 26_6_0 like Mac OS X; US)";
    // Note: real bundle ID is com.google.ios.youtubeproducer (NO dot before producer), osName = "iPhone"
    static final String IOS_PRODUCER_0_10_VERSION = "0.10";
    static final String IOS_PRODUCER_0_10_UA = "com.google.ios.youtubeproducer/0.10 (iPhone16,2; U; CPU iOS 18_6_2 like Mac OS X;)";
    static final String IOS_PRODUCER_VERSION = "0.147.945";
    static final String IOS_PRODUCER_UA = "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";
    static final String ANDROID_KIDS_VERSION = "7.36.1";
    static final String ANDROID_KIDS_UA = "com.google.android.apps.youtube.kids/7.36.1 (Linux; U; Android 11) gzip";
    static final String ANDROID_VR_VERSION = "1.65.10";
    static final String ANDROID_VR_UA = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
    static final String IOS_VERSION = "21.26.4";
    static final String IOS_UA = "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";
    private static final String CPN_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    private static final long VISITOR_TTL_MS = 4L * 60L * 60L * 1000L;
    private static final long CLIENT_COOLDOWN_MS = 120_000L;
    private static final Pattern VISITOR_HTML_RE = Pattern.compile("\"(?:VISITOR_DATA|visitorData)\"\\s*:\\s*\"([^\"]{10,160})\"");
    private static final Pattern N_PARAM_RE = Pattern.compile("(?:[?&]|%26)n(?:=|%3[dD])", Pattern.CASE_INSENSITIVE);
    private static final Pattern ACCESS_DUR_EN_RE = Pattern.compile("(?:(\\d+)\\s+hours?,?\\s*)?(?:(\\d+)\\s+minutes?,?\\s*)?(\\d+)\\s+seconds?", Pattern.CASE_INSENSITIVE);
    private static final Pattern ACCESS_DUR_RU_RE = Pattern.compile("(?:(\\d+)\\s+(?:ч\\.|час[аов]*)\\s*)?(?:(\\d+)\\s+(?:мин\\.|минут[аы]?)\\s*)?(\\d+)\\s+(?:сек\\.|секунд[аы]?)", Pattern.CASE_INSENSITIVE);

    private static volatile String sVisitorData;
    private static volatile long sVisitorFetchedElapsedMs;
    private static volatile String sLastPreferredAudioProfile;
    private static volatile String sLastStreamClient;
    private static volatile String sLastStreamTrail;
    private static final java.util.concurrent.ConcurrentHashMap<String, Long> sClientCooldownUntil =
        new java.util.concurrent.ConcurrentHashMap<>();

    public static String lastStreamClient() { return sLastStreamClient; }
    public static String lastStreamTrail() { return sLastStreamTrail; }

    /** Marks a client profile on short cooldown after googlevideo rejects its URL (e.g. HTTP 403 mid-stream). */
    public static void noteClientMediaFailure(String profileId, int httpCode) {
        if (TextUtils.isEmpty(profileId)) return;
        sClientCooldownUntil.put(profileId, SystemClock.elapsedRealtime() + CLIENT_COOLDOWN_MS);
        if (profileId.equals(sLastPreferredAudioProfile)) {
            sLastPreferredAudioProfile = null;
        }
        org.telegram.messenger.FileLog.w("[YTM] cooldown client=" + profileId + " http=" + httpCode);
    }

    static void captureVisitorDataFromJson(JSONObject root) {
        if (root == null) return;
        final JSONObject rc = root.optJSONObject("responseContext");
        if (rc == null) return;
        final String vd = sanitizeVisitorData(rc.optString("visitorData", ""));
        if (!TextUtils.isEmpty(vd)) {
            saveVisitorData(vd);
        }
    }

    private static String sanitizeVisitorData(String raw) {
        if (TextUtils.isEmpty(raw)) return null;
        final String t = raw.trim();
        if (t.length() < 10 || t.length() > 200) return null;
        for (int i = 0; i < t.length(); i++) {
            final char c = t.charAt(i);
            if (c <= 0x20 || c >= 0x7f) return null;
        }
        return t;
    }

    private static void saveVisitorData(String vd) {
        if (TextUtils.isEmpty(vd)) return;
        sVisitorData = vd;
        sVisitorFetchedElapsedMs = SystemClock.elapsedRealtime();
        try {
            IosgramMusicProviders.prefs().edit()
                .putString("yt_visitor_data_v1", vd)
                .putLong("yt_visitor_saved_wall_v1", System.currentTimeMillis())
                .apply();
        } catch (Throwable ignore) {
        }
    }

    static String ensureVisitorData(boolean forceRefresh, int budgetMs) {
        final long now = SystemClock.elapsedRealtime();
        if (!forceRefresh) {
            final String mem = sVisitorData;
            if (!TextUtils.isEmpty(mem) && (now - sVisitorFetchedElapsedMs) < VISITOR_TTL_MS) {
                return mem;
            }
            try {
                final String disk = sanitizeVisitorData(IosgramMusicProviders.prefs().getString("yt_visitor_data_v1", null));
                final long wall = IosgramMusicProviders.prefs().getLong("yt_visitor_saved_wall_v1", 0L);
                if (!TextUtils.isEmpty(disk) && Math.abs(System.currentTimeMillis() - wall) < VISITOR_TTL_MS) {
                    sVisitorData = disk;
                    sVisitorFetchedElapsedMs = now;
                    return disk;
                }
            } catch (Throwable ignore) {
            }
        }
        if (budgetMs < 900 || Thread.currentThread().isInterrupted()) return sVisitorData;
        final long deadline = now + budgetMs;
        // 1. https://www.youtube.com/sw.js_data (exact Metrolist InnerTube.parseServiceWorkerVisitorData path)
        try {
            final int rem = (int) Math.min(2800L, deadline - SystemClock.elapsedRealtime());
            if (rem >= 800) {
                final Map<String, String> h = new HashMap<>();
                h.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0");
                h.put("Accept", "application/json,text/plain,*/*");
                h.put("Accept-Language", "en-US,en;q=0.9");
                final String body = IosgramMusicNet.get("https://www.youtube.com/sw.js_data", h, rem, 512_000);
                if (!TextUtils.isEmpty(body)) {
                    final int nl = body.indexOf('\n');
                    final String jsonStr = (nl >= 0 ? body.substring(nl + 1) : body).trim();
                    final JSONArray root = new JSONArray(jsonStr);
                    final JSONArray a0 = root.optJSONArray(0);
                    final JSONArray a2 = a0 != null ? a0.optJSONArray(2) : null;
                    final JSONArray a00 = a2 != null ? a2.optJSONArray(0) : null;
                    final JSONArray a000 = a00 != null ? a00.optJSONArray(0) : null;
                    final String vd = a000 != null ? sanitizeVisitorData(a000.optString(13, "")) : null;
                    if (!TextUtils.isEmpty(vd)) {
                        saveVisitorData(vd);
                        return vd;
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        // 2. https://www.youtube.com/youtubei/v1/visitor_id
        try {
            final int rem = (int) Math.min(2500L, deadline - SystemClock.elapsedRealtime());
            if (rem >= 800 && !Thread.currentThread().isInterrupted()) {
                final JSONObject client = new JSONObject();
                client.put("clientName", "WEB_REMIX");
                client.put("clientVersion", WEB_REMIX_VERSION);
                client.put("hl", "en");
                client.put("gl", "US");
                final JSONObject req = new JSONObject();
                req.put("context", new JSONObject().put("client", client));
                final Map<String, String> h = new HashMap<>();
                h.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
                h.put("Origin", "https://music.youtube.com");
                final String raw = IosgramMusicNet.post(YTM_API + "visitor_id?prettyPrint=false", "application/json", req.toString(), h, rem, 65_536);
                if (!TextUtils.isEmpty(raw)) {
                    final JSONObject j = new JSONObject(raw);
                    captureVisitorDataFromJson(j);
                    if (!TextUtils.isEmpty(sVisitorData)) return sVisitorData;
                }
            }
        } catch (Throwable ignore) {
        }
        // 3. https://music.youtube.com/ homepage fallback
        try {
            final int rem = (int) Math.min(2800L, deadline - SystemClock.elapsedRealtime());
            if (rem >= 900 && !Thread.currentThread().isInterrupted()) {
                final Map<String, String> h = new HashMap<>();
                h.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0");
                h.put("Accept", "text/html,*/*");
                h.put("Accept-Language", "en-US,en;q=0.9");
                final String html = IosgramMusicNet.get("https://music.youtube.com/", h, rem, 512_000);
                if (!TextUtils.isEmpty(html)) {
                    final Matcher m = VISITOR_HTML_RE.matcher(html);
                    if (m.find()) {
                        final String vd = sanitizeVisitorData(m.group(1));
                        if (!TextUtils.isEmpty(vd)) {
                            saveVisitorData(vd);
                            return vd;
                        }
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        return sVisitorData;
    }

    private static String generateCpn() {
        final java.security.SecureRandom r = new java.security.SecureRandom();
        final char[] out = new char[16];
        for (int i = 0; i < out.length; i++) {
            out[i] = CPN_ALPHABET.charAt(r.nextInt(CPN_ALPHABET.length()));
        }
        return new String(out);
    }

    private static String appendCpn(String url, String cpn) {
        if (TextUtils.isEmpty(url) || TextUtils.isEmpty(cpn) || url.contains("cpn=")) return url;
        return url + (url.indexOf('?') >= 0 ? "&cpn=" : "?cpn=") + cpn;
    }

    static final Pattern VIDEO_ID_RE = Pattern.compile("(?:v=|youtu\\.be/|shorts/|embed/|live/)([a-zA-Z0-9_-]{11})");
    static final Pattern LIST_ID_RE = Pattern.compile("[?&]list=([a-zA-Z0-9_-]+)");
    private static final Pattern BROWSE_ID_RE = Pattern.compile("music\\.youtube\\.com/browse/(MPREb_[a-zA-Z0-9_-]+|VL[a-zA-Z0-9_-]+|UC[a-zA-Z0-9_-]+)");
    private static final Pattern CHANNEL_URL_RE = Pattern.compile("music\\.youtube\\.com/channel/(UC[a-zA-Z0-9_-]+)");
    private static final Pattern SAPISID_RE = Pattern.compile("(?:^|;\\s*)(?:__Secure-3PAPISID|SAPISID)=([^;\\s]+)");

    static final String[] PIPED_INSTANCES = {
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.adminforge.de",
        "https://api.piped.private.coffee",
        "https://pipedapi.leptons.xyz"
    };

    static final String[] INVIDIOUS_INSTANCES = {
        "https://inv.nadeko.net",
        "https://invidious.nerdvpn.de",
        "https://yewtu.be"
    };

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "YouTube Music";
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
            Capability.HIGH_BITRATE,
            Capability.HLS_STREAMS
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return IosgramConfig.t(
            "Работает без ключа. По желанию укажите Cookie (SAPISID=...) или URL своего сервера Piped / Invidious (https://...).",
            "Works without a token. Optionally supply a YouTube Cookie (SAPISID=...) or custom Piped / Invidious URL (https://...).");
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        return url.toLowerCase(Locale.ROOT).contains("music.youtube.com/");
    }

    static void applyYouTubeAuthHeaders(Map<String, String> headers, String token, String origin) {
        if (TextUtils.isEmpty(token)) return;
        final String t = token.trim();
        if (t.startsWith("http://") || t.startsWith("https://")) return;
        if (t.startsWith("Bearer ") || t.startsWith("SAPISIDHASH ")) {
            headers.put("Authorization", t);
            return;
        }
        headers.put("Cookie", t);
        final Matcher m = SAPISID_RE.matcher(t);
        if (m.find()) {
            final String sapisid = m.group(1);
            final long ts = System.currentTimeMillis() / 1000L;
            final String hash = IosgramMusicNet.sha1Hex(ts + " " + sapisid + " " + origin);
            if (!TextUtils.isEmpty(hash)) {
                headers.put("Authorization", "SAPISIDHASH " + ts + "_" + hash);
                headers.put("X-Origin", origin);
            }
        }
    }

    private static Map<String, String> webRemixHeaders(String token) {
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
        h.put("Origin", "https://music.youtube.com");
        h.put("Referer", "https://music.youtube.com/");
        h.put("Accept-Language", "en-US,en;q=0.9,ru;q=0.8");
        h.put("X-YouTube-Client-Name", "67");
        h.put("X-YouTube-Client-Version", WEB_REMIX_VERSION);
        applyYouTubeAuthHeaders(h, token, "https://music.youtube.com");
        return h;
    }

    private static JSONObject webRemixContext() throws Exception {
        final JSONObject client = new JSONObject();
        client.put("clientName", "WEB_REMIX");
        client.put("clientVersion", WEB_REMIX_VERSION);
        client.put("hl", "en");
        client.put("gl", "US");
        final JSONObject ctx = new JSONObject();
        ctx.put("client", client);
        return ctx;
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
        final int max = Math.max(5, Math.min(40, limit));

        Throwable lastError = null;
        int lastHttp = 0;

        for (String apiBase : new String[]{YTM_API, YTM_API, YTM_ALT_API, YTM_API}) {
            try {
                final JSONObject req = new JSONObject();
                req.put("context", webRemixContext());
                String endpoint = apiBase + "search?prettyPrint=false";
                if (!TextUtils.isEmpty(cursor)) {
                    req.put("continuation", cursor);
                    endpoint += "&ctoken=" + IosgramMusicNet.enc(cursor) + "&continuation=" + IosgramMusicNet.enc(cursor);
                } else {
                    req.put("query", query);
                    switch (page.category) {
                        case TRACKS: req.put("params", PARAMS_SONGS); break;
                        case ALBUMS: req.put("params", PARAMS_ALBUMS); break;
                        case PLAYLISTS: req.put("params", PARAMS_PLAYLISTS_COMMUNITY); break;
                        case ARTISTS: req.put("params", PARAMS_ARTISTS); break;
                        case ALL:
                        default:
                            // Unfiltered search returns Top Result + Songs + Albums + Playlists + Artists in 1 request
                            break;
                    }
                }
                final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                    endpoint, "application/json", req.toString(), webRemixHeaders(token), 6500, 2_200_000);
                lastHttp = resp.code;
                if (resp.isSuccess() && !TextUtils.isEmpty(resp.body)) {
                    final JSONObject root = new JSONObject(resp.body);
                    captureVisitorDataFromJson(root);
                    if (page.category == SearchCategory.ALL) {
                        parseUnfilteredAll(root, page, max);
                        // Supplement with dedicated songs call if unfiltered shelf had fewer than 5 tracks
                        if (page.tracks.size() < 5 && TextUtils.isEmpty(cursor)) {
                            try {
                                final JSONObject sReq = new JSONObject();
                                sReq.put("context", webRemixContext());
                                sReq.put("query", query);
                                sReq.put("params", PARAMS_SONGS);
                                final IosgramMusicNet.Response sResp = IosgramMusicNet.postWithStatus(
                                    apiBase + "search?prettyPrint=false", "application/json", sReq.toString(),
                                    webRemixHeaders(token), 4500, 1_500_000);
                                if (sResp.isSuccess() && !TextUtils.isEmpty(sResp.body)) {
                                    parseWebRemixSongs(new JSONObject(sResp.body), page.tracks, max);
                                }
                            } catch (Exception ignore) {
                            }
                        }
                    } else if (page.category == SearchCategory.TRACKS) {
                        parseWebRemixSongs(root, page.tracks, max);
                    } else if (page.category == SearchCategory.ALBUMS) {
                        parseWebRemixAlbums(root, page.albums, max);
                    } else if (page.category == SearchCategory.PLAYLISTS) {
                        parseWebRemixPlaylists(root, page.playlists, max);
                        if (page.playlists.size() < 6 && TextUtils.isEmpty(cursor)) {
                            try {
                                final JSONObject fReq = new JSONObject();
                                fReq.put("context", webRemixContext());
                                fReq.put("query", query);
                                fReq.put("params", PARAMS_PLAYLISTS_FEATURED);
                                final IosgramMusicNet.Response fResp = IosgramMusicNet.postWithStatus(
                                    apiBase + "search?prettyPrint=false", "application/json", fReq.toString(),
                                    webRemixHeaders(token), 4000, 1_200_000);
                                if (fResp.isSuccess() && !TextUtils.isEmpty(fResp.body)) {
                                    parseWebRemixPlaylists(new JSONObject(fResp.body), page.playlists, max);
                                }
                            } catch (Exception ignore) {
                            }
                        }
                    } else if (page.category == SearchCategory.ARTISTS) {
                        parseWebRemixArtists(root, page.artists, max);
                    }

                    final String next = YouTubeProvider.extractContinuation(root);
                    if (!TextUtils.isEmpty(next) && !page.isEmpty() && page.category != SearchCategory.ALL) {
                        page.nextCursor = next;
                        page.hasMore = true;
                    }
                    if (!page.isEmpty()) return page;
                }
            } catch (Exception e) {
                lastError = e;
                final ProviderException pe = IosgramMusicNet.classifyError(e, displayName());
                if (pe.kind == ErrorKind.OFFLINE) {
                    throw pe;
                }
            }
        }

        // Bounded Piped / Invidious fallback on non-2xx, empty response, or error (first page only)
        if (TextUtils.isEmpty(cursor)) {
            if (page.category == SearchCategory.ALL) {
                tryPipedSearch(query, "music_songs", ID, token, page.tracks, page.playlists, max, 5500L);
                tryPipedCatalogExtras(query, token, page.albums, page.artists, Math.min(10, max), 4500L);
            } else if (page.category == SearchCategory.TRACKS) {
                tryPipedSearch(query, "music_songs", ID, token, page.tracks, null, max, 7500L);
            } else if (page.category == SearchCategory.PLAYLISTS) {
                tryPipedSearch(query, "music_playlists", ID, token, null, page.playlists, max, 7500L);
            } else if (page.category == SearchCategory.ALBUMS) {
                tryPipedCatalogExtras(query, token, page.albums, null, max, 7500L);
            } else if (page.category == SearchCategory.ARTISTS) {
                tryPipedCatalogExtras(query, token, null, page.artists, max, 7500L);
            }
            if (!page.isEmpty()) return page;
        }

        if (lastError != null) {
            throw IosgramMusicNet.classifyError(lastError, displayName());
        }
        if (lastHttp != 0 && (lastHttp < 200 || lastHttp >= 300)) {
            throw IosgramMusicNet.httpError(lastHttp, displayName(), !TextUtils.isEmpty(token));
        }
        return page;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        page.providerId = ID;
        if (TextUtils.isEmpty(url)) return page;
        final Matcher cm = CHANNEL_URL_RE.matcher(url);
        if (cm.find()) {
            final IosgramMusicArtist stub = new IosgramMusicArtist(ID, cm.group(1), "", "", null, url);
            final IosgramMusicArtist full = fetchArtist(stub, token);
            page.artists.add(full);
            page.tracks.addAll(full.topTracks);
            page.albums.addAll(full.albums);
            return page;
        }
        final Matcher bm = BROWSE_ID_RE.matcher(url);
        if (bm.find()) {
            final String browseId = bm.group(1);
            if (browseId.startsWith("UC")) {
                final IosgramMusicArtist stub = new IosgramMusicArtist(ID, browseId, "", "", null, url);
                final IosgramMusicArtist full = fetchArtist(stub, token);
                page.artists.add(full);
                page.tracks.addAll(full.topTracks);
                page.albums.addAll(full.albums);
                return page;
            }
            final boolean isPl = browseId.startsWith("VL");
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(
                ID, browseId,
                isPl ? IosgramMusicAlbum.Kind.PLAYLIST : IosgramMusicAlbum.Kind.ALBUM,
                isPl ? "YouTube Music Playlist" : "YouTube Music Album", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null) {
                if (full.isPlaylist()) page.playlists.add(full);
                else page.albums.add(full);
                page.tracks.addAll(full.tracks);
            }
            return page;
        }
        final Matcher lm = LIST_ID_RE.matcher(url);
        final Matcher vm = VIDEO_ID_RE.matcher(url);
        if (lm.find() && !url.contains("watch?")) {
            final String listId = lm.group(1);
            final String browseId = listId.startsWith("VL") || listId.startsWith("MPREb_") ? listId : ("VL" + listId);
            final boolean isPl = browseId.startsWith("VL");
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(
                ID, browseId,
                isPl ? IosgramMusicAlbum.Kind.PLAYLIST : IosgramMusicAlbum.Kind.ALBUM,
                "YouTube Music Playlist", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null) {
                if (full.isPlaylist()) page.playlists.add(full);
                else page.albums.add(full);
                page.tracks.addAll(full.tracks);
            }
            return page;
        }
        if (vm.find()) {
            final IosgramMusicTrack tr = fetchSingleVideoTrack(ID, vm.group(1), token);
            if (tr != null) page.tracks.add(tr);
        }
        return page;
    }

    @Override
    public IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.albumId)) return stub;
        final boolean isNextPage = !TextUtils.isEmpty(stub.nextCursor);
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webRemixContext());
            String endpoint = YTM_API + "browse?prettyPrint=false";
            if (isNextPage) {
                req.put("continuation", stub.nextCursor);
                endpoint += "&ctoken=" + IosgramMusicNet.enc(stub.nextCursor) + "&continuation=" + IosgramMusicNet.enc(stub.nextCursor);
            } else {
                String bid = stub.albumId;
                if (!bid.startsWith("MPREb_") && !bid.startsWith("VL") && !bid.startsWith("FEmusic")) {
                    bid = "VL" + bid;
                }
                req.put("browseId", bid);
            }
            final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                endpoint, "application/json", req.toString(), webRemixHeaders(token), 9000, 2_400_000);
            if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
                throw IosgramMusicNet.httpError(resp.code, displayName(), !TextUtils.isEmpty(token));
            }
            final JSONObject root = new JSONObject(resp.body);
            if (!isNextPage) {
                stub.tracks.clear();
                parseBrowseHeader(root, stub);
            }
            final int before = stub.tracks.size();
            collectMusicResponsiveItems(root, stub);
            final String next = YouTubeProvider.extractContinuation(root);
            stub.nextCursor = (!TextUtils.isEmpty(next) && stub.tracks.size() > before) ? next : null;
            stub.hasMoreTracks = stub.nextCursor != null;
            stub.trackCount = Math.max(stub.trackCount, stub.tracks.size());
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("YouTube Music: ошибка загрузки треклиста", "YouTube Music: failed to load tracklist"), e);
        }
        return stub;
    }

    @Override
    public IosgramMusicArtist fetchArtist(IosgramMusicArtist stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.artistId)) return stub;
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webRemixContext());
            req.put("browseId", stub.artistId);
            final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                YTM_API + "browse?prettyPrint=false", "application/json", req.toString(),
                webRemixHeaders(token), 9000, 2_400_000);
            if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
                throw IosgramMusicNet.httpError(resp.code, displayName(), !TextUtils.isEmpty(token));
            }
            final JSONObject root = new JSONObject(resp.body);
            captureVisitorDataFromJson(root);
            final ArrayList<JSONObject> headers = new ArrayList<>();
            findObjectsByKey(root, "musicImmersiveHeaderRenderer", headers);
            findObjectsByKey(root, "musicVisualHeaderRenderer", headers);
            if (!headers.isEmpty()) {
                final JSONObject h = headers.get(0);
                final String t = joinRuns(optRuns(h.optJSONObject("title")));
                if (!TextUtils.isEmpty(t)) stub.name = t;
                // Prefer square foregroundThumbnail (musicVisualHeaderRenderer avatar), then header thumbnail
                String av = extractMusicThumbnail(h.optJSONObject("foregroundThumbnail"));
                if (TextUtils.isEmpty(av)) av = extractMusicThumbnail(h.optJSONObject("thumbnail"));
                if (!TextUtils.isEmpty(av)) stub.avatarUrl = av;
                final String sub = joinRuns(optRuns(h.optJSONObject("monthlyListenerCount")));
                if (!TextUtils.isEmpty(sub)) stub.subtitle = sub;
                final String desc = joinRuns(optRuns(h.optJSONObject("description")));
                if (!TextUtils.isEmpty(desc)) stub.description = desc;
            }
            if (TextUtils.isEmpty(stub.avatarUrl)) {
                final JSONObject mf = root.optJSONObject("microformat");
                final JSONObject mdr = mf != null ? mf.optJSONObject("microformatDataRenderer") : null;
                final String mfAv = mdr != null ? bestThumbnail(mdr.optJSONObject("thumbnail")) : null;
                if (!TextUtils.isEmpty(mfAv)) stub.avatarUrl = mfAv;
            }
            stub.topTracks.clear();
            final HashSet<String> seenVids = new HashSet<>();
            final HashMap<String, Integer> topSongKeyToIdx = new HashMap<>();
            final ArrayList<JSONObject> items = new ArrayList<>();
            findObjectsByKey(root, "musicResponsiveListItemRenderer", items);
            for (JSONObject r : items) {
                if (stub.topTracks.size() >= 25) break;
                final IosgramMusicTrack tr = parseResponsiveSong(r, stub.name, null);
                if (tr != null && seenVids.add(tr.trackId)) {
                    addPreferringAtv(stub.topTracks, topSongKeyToIdx, tr);
                }
            }
            if (TextUtils.isEmpty(stub.avatarUrl) && !stub.topTracks.isEmpty()) {
                for (IosgramMusicTrack t0 : stub.topTracks) {
                    if (!TextUtils.isEmpty(t0.coverUrl)) {
                        stub.avatarUrl = t0.coverUrl;
                        break;
                    }
                }
            }
            stub.albums.clear();
            stub.singles.clear();
            final HashSet<String> seenBids = new HashSet<>();
            final HashSet<String> seenAlbumKeys = new HashSet<>();
            final HashSet<String> seenSingleKeys = new HashSet<>();
            // Parse carousels with proper Albums vs Singles/EP classification & "More" full discography expansion
            final ArrayList<JSONObject> shelves = new ArrayList<>();
            findObjectsByKey(root, "musicCarouselShelfRenderer", shelves);
            String albumsMoreBid = null, albumsMoreParams = null;
            String singlesMoreBid = null, singlesMoreParams = null;
            for (JSONObject shelf : shelves) {
                final JSONObject hdr = shelf.optJSONObject("header");
                final JSONObject basic = hdr != null ? hdr.optJSONObject("musicCarouselShelfBasicHeaderRenderer") : null;
                final String shelfTitle = basic != null ? joinRuns(optRuns(basic.optJSONObject("title"))).toLowerCase(Locale.ROOT) : "";
                final boolean isSinglesShelf = shelfTitle.contains("single") || shelfTitle.contains("сингл") || shelfTitle.contains("ep");
                final boolean isAlbumsShelf = (shelfTitle.contains("album") || shelfTitle.contains("альбом")) && !isSinglesShelf;
                // Phase 31: ignore non-discography shelves ("Featured on", "Playlists", "Fans might also like", "Videos")
                // so playlists never leak into an artist's official Albums section.
                if (!isAlbumsShelf && !isSinglesShelf) continue;
                if (basic != null && (isAlbumsShelf || isSinglesShelf)) {
                    JSONObject mcb = basic.optJSONObject("moreContentButton");
                    JSONObject br = mcb != null ? mcb.optJSONObject("buttonRenderer") : null;
                    JSONObject nav = br != null ? br.optJSONObject("navigationEndpoint") : null;
                    if (nav == null) {
                        JSONArray truns = optRuns(basic.optJSONObject("title"));
                        if (truns != null && truns.length() > 0) {
                            JSONObject r0 = truns.optJSONObject(0);
                            nav = r0 != null ? r0.optJSONObject("navigationEndpoint") : null;
                        }
                    }
                    JSONObject be = nav != null ? nav.optJSONObject("browseEndpoint") : null;
                    if (be != null) {
                        String mbid = be.optString("browseId", "");
                        String mparams = be.optString("params", "");
                        if (!TextUtils.isEmpty(mbid)) {
                            if (isAlbumsShelf && albumsMoreBid == null) { albumsMoreBid = mbid; albumsMoreParams = mparams; }
                            if (isSinglesShelf && singlesMoreBid == null) { singlesMoreBid = mbid; singlesMoreParams = mparams; }
                        }
                    }
                }
                final ArrayList<JSONObject> cards = new ArrayList<>();
                findObjectsByKey(shelf, "musicTwoRowItemRenderer", cards);
                for (JSONObject card : cards) {
                    addArtistReleaseCard(card, stub, isSinglesShelf, seenBids, seenAlbumKeys, seenSingleKeys);
                }
            }
            // Fetch full Albums discography if YouTube Music truncated the shelf behind "See all"
            if (!TextUtils.isEmpty(albumsMoreBid)) {
                fetchArtistDiscographyMore(albumsMoreBid, albumsMoreParams, token, stub, false, seenBids, seenAlbumKeys, seenSingleKeys);
            }
            if (!TextUtils.isEmpty(singlesMoreBid)) {
                fetchArtistDiscographyMore(singlesMoreBid, singlesMoreParams, token, stub, true, seenBids, seenAlbumKeys, seenSingleKeys);
            }
            // Fallback scan if no shelves matched
            if (stub.albums.isEmpty() && stub.singles.isEmpty()) {
                final ArrayList<JSONObject> twoRows = new ArrayList<>();
                findObjectsByKey(root, "musicTwoRowItemRenderer", twoRows);
                for (JSONObject card : twoRows) {
                    addArtistReleaseCard(card, stub, false, seenBids, seenAlbumKeys, seenSingleKeys);
                }
            }
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("YouTube Music: ошибка загрузки артиста", "YouTube Music: failed to load artist"), e);
        }
        return stub;
    }

    private static String extractCardBrowseId(JSONObject card) {
        if (card == null) return "";
        JSONObject nav = card.optJSONObject("navigationEndpoint");
        JSONObject browse = nav != null ? nav.optJSONObject("browseEndpoint") : null;
        String bid = browse != null ? browse.optString("browseId", "") : "";
        if (!TextUtils.isEmpty(bid)) return bid;
        // ytmusicapi browsing.py:104 — title.runs[0].navigationEndpoint.browseEndpoint.browseId
        JSONArray runs = optRuns(card.optJSONObject("title"));
        if (runs != null && runs.length() > 0) {
            JSONObject r0 = runs.optJSONObject(0);
            nav = r0 != null ? r0.optJSONObject("navigationEndpoint") : null;
            browse = nav != null ? nav.optJSONObject("browseEndpoint") : null;
            if (browse != null) return browse.optString("browseId", "");
        }
        return "";
    }

    private static String normalizeReleaseKey(String title, String year) {
        String norm = title == null ? "" : title.toLowerCase(Locale.ROOT)
            .replaceAll("\\s*[\\(\\[](?:explicit|clean|deluxe|super deluxe|remaster(?:ed)?|standard|edition|version|single|ep|bonus|expanded|anniversary|feat\\.?|ft\\.?)[\\s\\S]*?[\\)\\]]", "")
            .replaceAll("\\s*[-–—]\\s*(?:single|ep|remaster(?:ed)?|deluxe|explicit|clean)\\b.*$", "")
            .replaceAll("[^\\p{L}\\p{Nd}]+", " ").trim();
        return norm + "|" + (year == null ? "" : year.trim());
    }

    private static String normalizeReleaseTitleOnly(String title) {
        final String k = normalizeReleaseKey(title, "");
        final int sep = k.indexOf('|');
        return sep >= 0 ? k.substring(0, sep) : k;
    }

    private static void addArtistReleaseCard(JSONObject card, IosgramMusicArtist stub, boolean isSingleShelf,
                                             HashSet<String> seenBids, HashSet<String> seenAlbumKeys,
                                             HashSet<String> seenSingleKeys) {
        final String bid = extractCardBrowseId(card);
        // Phase 31: never accept playlists (VL...) into artist Albums / Singles & EP discography.
        if (bid.startsWith("VL") || (!bid.startsWith("MPREb_") && !bid.startsWith("OLAK5uy_"))) return;
        if (!seenBids.add(bid)) return;
        final String title = joinRuns(optRuns(card.optJSONObject("title")));
        if (TextUtils.isEmpty(title)) return;
        final String subRaw = joinRuns(optRuns(card.optJSONObject("subtitle")));
        final String sub = subRaw.replace(" • ", ", ").replace(" · ", ", ");
        final String subLow = sub.toLowerCase(Locale.ROOT);
        if (subLow.contains("playlist") || subLow.contains("плейлист") || subLow.contains("featured on") || subLow.contains("в плейлистах")) return;
        String year = "";
        final Matcher ym = Pattern.compile("\\b(19|20)\\d{2}\\b").matcher(sub);
        if (ym.find()) year = ym.group();
        final boolean isSingle = isSingleShelf || subLow.startsWith("single") || subLow.startsWith("ep")
            || subLow.startsWith("сингл") || subLow.contains("single") || subLow.equals("ep");
        final String dedupKey = normalizeReleaseKey(title, year);
        final String titleOnly = normalizeReleaseTitleOnly(title);
        final ArrayList<IosgramMusicAlbum> target = isSingle ? stub.singles : stub.albums;
        final HashSet<String> keySet = isSingle ? seenSingleKeys : seenAlbumKeys;
        // Deduplicate regional / explicit / clean / missing-year variants with the same normalized title.
        if (target.size() >= 60 || keySet.contains(dedupKey) || (!titleOnly.isEmpty() && keySet.contains(titleOnly + "|*"))) return;
        keySet.add(dedupKey);
        if (!titleOnly.isEmpty()) keySet.add(titleOnly + "|*");
        final String thumb = extractMusicThumbnail(card.optJSONObject("thumbnailRenderer"));
        final IosgramMusicAlbum al = new IosgramMusicAlbum(
            ID, bid,
            IosgramMusicAlbum.Kind.ALBUM,
            title, stub.name, year, thumb, "https://music.youtube.com/browse/" + bid);
        al.subtitle = sub;
        al.artistId = stub.artistId;
        target.add(al);
    }

    private static void fetchArtistDiscographyMore(String browseId, String params, String token,
                                                   IosgramMusicArtist stub, boolean isSingle,
                                                   HashSet<String> seenBids, HashSet<String> seenAlbumKeys,
                                                   HashSet<String> seenSingleKeys) {
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webRemixContext());
            req.put("browseId", browseId);
            if (!TextUtils.isEmpty(params)) req.put("params", params);
            final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                YTM_API + "browse?prettyPrint=false", "application/json", req.toString(),
                webRemixHeaders(token), 6500, 2_200_000);
            if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) return;
            final JSONObject root = new JSONObject(resp.body);
            final ArrayList<JSONObject> cards = new ArrayList<>();
            findObjectsByKey(root, "musicTwoRowItemRenderer", cards);
            for (JSONObject card : cards) {
                addArtistReleaseCard(card, stub, isSingle, seenBids, seenAlbumKeys, seenSingleKeys);
            }
        } catch (Exception ignore) {
        }
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null || TextUtils.isEmpty(track.trackId)) {
            throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
                IosgramConfig.t("Некорректный трек YouTube Music", "Invalid YouTube Music track"));
        }
        String targetVideoId = track.trackId;
        // Phase 15: If track came from an OMV/UGC music-video item (e.g. artist Top Songs),
        // quickly look up its official ATV album audio version so album audio plays & synced lyrics match.
        if (track.isMusicVideo && !TextUtils.isEmpty(track.title)) {
            try {
                final IosgramMusicTrack atv = findMatchingAtvTrack(track.title, track.artist, token, 1600);
                if (atv != null && !TextUtils.isEmpty(atv.trackId)) {
                    targetVideoId = atv.trackId;
                    if (atv.durationSec > 1) {
                        track.durationSec = atv.durationSec;
                    }
                    track.isMusicVideo = false;
                }
            } catch (Throwable ignore) {
            }
        }
        IosgramMusicStream st = null;
        IOException primaryErr = null;
        try {
            st = resolveYouTubeAudioStream(targetVideoId, token, ID);
        } catch (IOException e) {
            primaryErr = e;
        }
        // Phase 31: geo-block / region-restriction workaround (e.g. Warner/Reprise Topic tracks blocked in RU):
        // 1) if we rewrote OMV -> ATV and ATV failed, retry the original videoId;
        if ((st == null || TextUtils.isEmpty(st.streamUrl)) && !targetVideoId.equals(track.trackId)) {
            try {
                st = resolveYouTubeAudioStream(track.trackId, token, ID);
            } catch (IOException ignore) {
            }
        }
        // 2) try alternate YouTube video/song uploads (official visualizer, lyric video, UGC) matching title & artist.
        if ((st == null || TextUtils.isEmpty(st.streamUrl)) && !TextUtils.isEmpty(track.title)) {
            try {
                final ArrayList<String> alts = findAlternateVideoIds(track.title, track.artist, targetVideoId, track.trackId, token, 2600);
                for (int i = 0; i < alts.size() && i < 2; i++) {
                    IosgramMusicNet.checkNotCancelled();
                    try {
                        final IosgramMusicStream altSt = resolveYouTubeAudioStream(alts.get(i), token, ID);
                        if (altSt != null && !TextUtils.isEmpty(altSt.streamUrl)) {
                            st = altSt;
                            org.telegram.messenger.FileLog.d("[YTM] geo/unplayable fallback succeeded via alt videoId=" + alts.get(i) + " for " + track.artist + " - " + track.title);
                            break;
                        }
                    } catch (IOException ignore) {
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        if (st == null || TextUtils.isEmpty(st.streamUrl)) {
            if (primaryErr != null) throw primaryErr;
            throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
                IosgramConfig.t("YouTube Music: трек недоступен в текущем регионе", "YouTube Music: track unavailable in this region"));
        }
        if (st.knownDurationSec > 1 && track.durationSec <= 1) {
            track.durationSec = st.knownDurationSec;
        }
        return st;
    }

    private ArrayList<String> findAlternateVideoIds(String title, String artist, String skipId1, String skipId2, String token, int timeoutMs) {
        final ArrayList<String> out = new ArrayList<>();
        final String cleanTitle = org.telegram.ui.iosgram.IosgramLyrics.cleanTitle(title);
        final String cleanT = normalizeMatchKey(cleanTitle);
        final String cleanA = normalizeMatchKey(artist);
        if (cleanT.isEmpty()) return out;
        final String baseQ = TextUtils.isEmpty(artist) ? cleanTitle : (artist + " " + cleanTitle);
        final String[] paramsList = {PARAMS_VIDEOS, PARAMS_SONGS};
        for (String params : paramsList) {
            if (out.size() >= 3) break;
            try {
                final JSONObject req = new JSONObject();
                req.put("context", webRemixContext());
                req.put("query", PARAMS_VIDEOS.equals(params) ? (baseQ + " audio") : baseQ);
                req.put("params", params);
                final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                    YTM_API + "search?prettyPrint=false", "application/json", req.toString(),
                    webRemixHeaders(token), timeoutMs / 2, 512_000);
                if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) continue;
                final JSONObject root = new JSONObject(resp.body);
                final ArrayList<JSONObject> renderers = new ArrayList<>();
                findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
                for (int i = 0; i < renderers.size() && i < 10 && out.size() < 3; i++) {
                    final IosgramMusicTrack cand = parseResponsiveSong(renderers.get(i), null, null);
                    if (cand == null || TextUtils.isEmpty(cand.trackId)) continue;
                    if (cand.trackId.equals(skipId1) || cand.trackId.equals(skipId2) || out.contains(cand.trackId)) continue;
                    final String ct = normalizeMatchKey(org.telegram.ui.iosgram.IosgramLyrics.cleanTitle(cand.title));
                    final String ca = normalizeMatchKey(cand.artist);
                    if (!ct.contains(cleanT) && !cleanT.contains(ct)) continue;
                    if (cleanA.isEmpty() || ca.contains(cleanA) || cleanA.contains(ca) || ct.contains(cleanA)) {
                        out.add(cand.trackId);
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        return out;
    }

    private IosgramMusicTrack findMatchingAtvTrack(String title, String artist, String token, int timeoutMs) {
        final String cleanT = normalizeMatchKey(org.telegram.ui.iosgram.IosgramLyrics.cleanTitle(title));
        final String cleanA = normalizeMatchKey(artist);
        if (cleanT.isEmpty()) return null;
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webRemixContext());
            final String q = TextUtils.isEmpty(artist) ? org.telegram.ui.iosgram.IosgramLyrics.cleanTitle(title)
                : (artist + " " + org.telegram.ui.iosgram.IosgramLyrics.cleanTitle(title));
            req.put("query", q);
            req.put("params", PARAMS_SONGS);
            final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                YTM_API + "search?prettyPrint=false", "application/json", req.toString(),
                webRemixHeaders(token), timeoutMs, 512_000);
            if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) return null;
            final JSONObject root = new JSONObject(resp.body);
            final ArrayList<JSONObject> renderers = new ArrayList<>();
            findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
            for (int i = 0; i < renderers.size() && i < 8; i++) {
                final IosgramMusicTrack cand = parseResponsiveSong(renderers.get(i), null, null);
                if (cand == null || cand.isMusicVideo || TextUtils.isEmpty(cand.trackId)) continue;
                final String ct = normalizeMatchKey(org.telegram.ui.iosgram.IosgramLyrics.cleanTitle(cand.title));
                final String ca = normalizeMatchKey(cand.artist);
                if (!ct.equals(cleanT)) continue;
                if (cleanA.isEmpty() || ca.contains(cleanA) || cleanA.contains(ca)) {
                    return cand;
                }
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    private static String normalizeMatchKey(String s) {
        if (TextUtils.isEmpty(s)) return "";
        return s.toLowerCase(Locale.ROOT)
            .replaceAll("[^\\p{L}\\p{Nd}]+", " ")
            .trim();
    }

    private static void addPreferringAtv(ArrayList<IosgramMusicTrack> list, HashMap<String, Integer> keyToIdx, IosgramMusicTrack tr) {
        final String k = normalizeMatchKey(org.telegram.ui.iosgram.IosgramLyrics.cleanTitle(tr.title))
            + "|" + normalizeMatchKey(tr.artist);
        if (k.length() > 1) {
            final Integer prevIdx = keyToIdx.get(k);
            if (prevIdx != null && prevIdx >= 0 && prevIdx < list.size()) {
                final IosgramMusicTrack prev = list.get(prevIdx);
                // Prefer official album audio (ATV) over music video (OMV), or copy known duration
                if (prev.isMusicVideo && !tr.isMusicVideo) {
                    if (tr.durationSec <= 0 && prev.durationSec > 0) tr.durationSec = prev.durationSec;
                    list.set(prevIdx, tr);
                } else if (prev.durationSec <= 0 && tr.durationSec > 0) {
                    prev.durationSec = tr.durationSec;
                }
                return;
            }
            keyToIdx.put(k, list.size());
        }
        list.add(tr);
    }

    /** Client profile describing an InnerTube /player identity (2026-12 verified catalog). */
    private static final class PlayerProfile {
        final String id;
        final String clientName;
        final String clientVersion;
        final int clientId;
        final String userAgent;
        final String deviceMake;
        final String deviceModel;
        final String osName;
        final String osVersion;
        final String platform;
        final int androidSdk;
        final boolean useMusicEndpoint;
        final boolean requireVisitorData;
        final boolean includeUaInContext;
        final boolean allowMuxedProgressive;
        final boolean omitMediaUa;
        final boolean verifySecondRange;

        PlayerProfile(String id, String clientName, String clientVersion, int clientId, String userAgent,
                      String deviceMake, String deviceModel, String osName, String osVersion, String platform,
                      int androidSdk, boolean useMusicEndpoint, boolean requireVisitorData,
                      boolean includeUaInContext, boolean allowMuxedProgressive, boolean omitMediaUa,
                      boolean verifySecondRange) {
            this.id = id;
            this.clientName = clientName;
            this.clientVersion = clientVersion;
            this.clientId = clientId;
            this.userAgent = userAgent;
            this.deviceMake = deviceMake;
            this.deviceModel = deviceModel;
            this.osName = osName;
            this.osVersion = osVersion;
            this.platform = platform;
            this.androidSdk = androidSdk;
            this.useMusicEndpoint = useMusicEndpoint;
            this.requireVisitorData = requireVisitorData;
            this.includeUaInContext = includeUaInContext;
            this.allowMuxedProgressive = allowMuxedProgressive;
            this.omitMediaUa = omitMediaUa;
            this.verifySecondRange = verifySecondRange;
        }
    }

    // Verified against MetrolistGroup/innertubex@2026-12-07, ItzSkyeYT/InterTune@2026-12-07, yt-dlp PR #17866.
    // Dropped dead clients: IOS & ANDROID (SABR-only), ANDROID_MUSIC (HTTP 400 FAILED_PRECONDITION),
    // TVHTML5_SIMPLY_EMBEDDED_PLAYER (deprecated unsupported device).
    private static final PlayerProfile PROF_VISIONOS_0_1 = new PlayerProfile(
        "VIS0.1", "VISIONOS", VISIONOS_0_1_VERSION, 101, VISIONOS_0_1_UA,
        "Apple", "RealityDevice14,1", "VISION_OS", "1.3", "MOBILE",
        0, true, true, false, false, true, false);
    private static final PlayerProfile PROF_VISIONOS_1_02 = new PlayerProfile(
        "VIS1.02", "VISIONOS", VISIONOS_VERSION, 101, VISIONOS_UA,
        "Apple", "RealityDevice17,1", "visionOS", "26.5.23O471", null,
        0, true, false, false, false, true, false);
    private static final PlayerProfile PROF_VISIONOS_1_04 = new PlayerProfile(
        "VIS1.04", "VISIONOS", VISIONOS_1_04_VERSION, 101, VISIONOS_1_04_UA,
        "Apple", "RealityDevice17,1", "visionOS", "26.6.0.23O770", null,
        0, true, false, false, false, true, false);
    private static final PlayerProfile PROF_IOS_PRODUCER_0_10 = new PlayerProfile(
        "IOSP0.10", "IOS_PRODUCER", IOS_PRODUCER_0_10_VERSION, 92, IOS_PRODUCER_0_10_UA,
        "Apple", "iPhone16,2", "iPhone", "18.6.2.22G100", null,
        0, false, false, false, true, false, false);
    private static final PlayerProfile PROF_IOS_PRODUCER_0_147 = new PlayerProfile(
        "IOSP0.147", "IOS_PRODUCER", IOS_PRODUCER_VERSION, 92, IOS_PRODUCER_UA,
        "Apple", "iPhone16,2", "iPhone", "18.3.2.22D82", null,
        0, false, false, false, true, false, false);
    private static final PlayerProfile PROF_ANDROID_KIDS = new PlayerProfile(
        "AKIDS", "ANDROID_KIDS", ANDROID_KIDS_VERSION, 18, ANDROID_KIDS_UA,
        "Google", "Pixel 5", "Android", "11", "MOBILE",
        30, false, false, true, true, false, false);
    private static final PlayerProfile PROF_ANDROID_VR = new PlayerProfile(
        "VR1.65", "ANDROID_VR", ANDROID_VR_VERSION, 28, ANDROID_VR_UA,
        "Oculus", "Quest 3", "Android", "12L", null,
        32, true, false, true, false, true, true);

    // Phase 15 ordering (device-verified on ByeDPI Rostelecom): VIS1.02 (~505ms) & VIS1.04 (~401ms explicit)
    // succeed immediately; VIS0.1 and IOSP0.147 consistently hit PROBE_0 (~3.1s each) so they are demoted last.
    private static final PlayerProfile[] ALL_PROFILES = new PlayerProfile[]{
        PROF_VISIONOS_1_02,
        PROF_VISIONOS_1_04,
        PROF_IOS_PRODUCER_0_10,
        PROF_ANDROID_VR,
        PROF_ANDROID_KIDS,
        PROF_VISIONOS_0_1,
        PROF_IOS_PRODUCER_0_147
    };

    private static boolean isProfileOnCooldown(String id) {
        final Long until = sClientCooldownUntil.get(id);
        if (until == null) return false;
        if (SystemClock.elapsedRealtime() >= until) {
            sClientCooldownUntil.remove(id);
            return false;
        }
        return true;
    }

    /** Shared multi-tier direct audio resolver used by both {@link YouTubeMusicProvider} and {@link YouTubeProvider}. */
    static IosgramMusicStream resolveYouTubeAudioStream(String videoId, String token, String providerId) throws IOException {
        final String display = ID.equals(providerId) ? "YouTube Music" : "YouTube";
        final long startMs = SystemClock.elapsedRealtime();
        final long totalDeadline = startMs + 18_500L;
        final StringBuilder trail = new StringBuilder();

        // 1. Custom Piped or Invidious instance if user configured an https:// URL
        if (!TextUtils.isEmpty(token) && (token.trim().startsWith("https://") || token.trim().startsWith("http://"))) {
            IosgramMusicNet.checkNotCancelled();
            final String custom = token.trim();
            final IosgramMusicStream piped = tryPipedStream(custom, videoId, providerId, 4000);
            if (piped != null) {
                sLastStreamClient = "CUSTOM_PIPED";
                sLastStreamTrail = "CUSTOM_PIPED:OK";
                return piped;
            }
            final IosgramMusicStream inv = tryInvidiousStream(custom, videoId, providerId, 4000);
            if (inv != null) {
                sLastStreamClient = "CUSTOM_INVIDIOUS";
                sLastStreamTrail = "CUSTOM_INVIDIOUS:OK";
                return inv;
            }
            trail.append("CUSTOM:miss ");
        }

        // 2. Ensure visitorData (0ms if harvested from WEB_REMIX search/browse; mandatory for VISIONOS_0_1)
        IosgramMusicNet.checkNotCancelled();
        String visitorData = ensureVisitorData(false, 2800);
        trail.append(TextUtils.isEmpty(visitorData) ? "vd=none" : "vd=ok");

        // Order: promote last winning audio-only VISIONOS profile first; keep muxed IOS_PRODUCER right after VISIONOS
        final ArrayList<PlayerProfile> active = new ArrayList<>(ALL_PROFILES.length);
        final ArrayList<PlayerProfile> cooled = new ArrayList<>();
        final String preferred = sLastPreferredAudioProfile;
        if (!TextUtils.isEmpty(preferred)) {
            for (PlayerProfile p : ALL_PROFILES) {
                if (p.id.equals(preferred) && !isProfileOnCooldown(p.id)) {
                    active.add(p);
                }
            }
        }
        for (PlayerProfile p : ALL_PROFILES) {
            if (active.contains(p)) continue;
            if (isProfileOnCooldown(p.id)) cooled.add(p);
            else active.add(p);
        }
        active.addAll(cooled);

        int loginRequiredCount = 0;
        int unplayableCount = 0;
        int media403Count = 0;
        int networkErrCount = 0;
        boolean triedVisionRefresh = false;
        String lastPlayReason = null;

        for (PlayerProfile prof : active) {
            IosgramMusicNet.checkNotCancelled();
            final long rem = totalDeadline - SystemClock.elapsedRealtime();
            if (rem < 1200L) {
                trail.append(" | BUDGET_END");
                break;
            }
            if (prof.requireVisitorData && TextUtils.isEmpty(visitorData)) {
                trail.append(" | ").append(prof.id).append(":skip(no_vd)");
                continue;
            }
            // Only probe ANDROID_KIDS when an audio client explicitly returned UNPLAYABLE (made-for-kids) or no audio formats
            if (prof == PROF_ANDROID_KIDS && unplayableCount == 0 && loginRequiredCount > 0) {
                continue;
            }
            final String[] outcome = new String[1];
            final int callTimeout = (int) Math.min(3600L, Math.max(1500L, rem - 400L));
            final IosgramMusicStream s = tryInnerTubeProfile(videoId, prof, visitorData, providerId, callTimeout, outcome);
            final String code = outcome[0] != null ? outcome[0] : "null";
            trail.append(" | ").append(prof.id).append(':').append(code);
            if (s != null) {
                if (!prof.allowMuxedProgressive && prof != PROF_ANDROID_VR) {
                    sLastPreferredAudioProfile = prof.id;
                }
                sLastStreamClient = prof.id;
                sLastStreamTrail = trail.toString();
                org.telegram.messenger.FileLog.d("[YTM] resolved " + videoId + " in "
                    + (SystemClock.elapsedRealtime() - startMs) + "ms via " + prof.id
                    + " mime=" + s.mimeType + " kbps=" + s.bitrateKbps + " dur=" + s.knownDurationSec
                    + " trail=" + sLastStreamTrail);
                return s;
            }
            if ("LOGIN_REQUIRED".equals(code) || "AGE_CHECK".equals(code)) {
                loginRequiredCount++;
                lastPlayReason = code;
                // Refresh visitorData once if VISIONOS_0_1 rejected a stale visitor token
                if (!triedVisionRefresh && prof == PROF_VISIONOS_0_1 && (totalDeadline - SystemClock.elapsedRealtime()) > 6500L) {
                    triedVisionRefresh = true;
                    final String freshVd = ensureVisitorData(true, 2200);
                    if (!TextUtils.isEmpty(freshVd) && !freshVd.equals(visitorData)) {
                        visitorData = freshVd;
                        final String[] retryOut = new String[1];
                        final IosgramMusicStream retry = tryInnerTubeProfile(videoId, prof, visitorData, providerId, 3000, retryOut);
                        trail.append(" | ").append(prof.id).append("(vd2):").append(retryOut[0]);
                        if (retry != null) {
                            sLastPreferredAudioProfile = prof.id;
                            sLastStreamClient = prof.id;
                            sLastStreamTrail = trail.toString();
                            return retry;
                        }
                    }
                }
            } else if ("UNPLAYABLE".equals(code) || "ERROR".equals(code)) {
                unplayableCount++;
                lastPlayReason = code;
            } else if (code.startsWith("PROBE_403") || code.startsWith("PROBE_410") || code.startsWith("VR_512K_403")) {
                media403Count++;
                noteClientMediaFailure(prof.id, 403);
            } else if (code.startsWith("HTTP_400") || code.startsWith("HTTP_403")) {
                noteClientMediaFailure(prof.id, 400);
            } else if (code.startsWith("NET")) {
                networkErrCount++;
            }
        }

        // 3. Expanded public Piped & Invidious fallback (essential when InnerTube returns UNPLAYABLE due to region geo-block)
        final boolean likelyGeoOrBlocked = unplayableCount > 0 || media403Count > 0 || loginRequiredCount > 0;
        final long fallbackBudget = likelyGeoOrBlocked ? 9500L : 5200L;
        final long fallbackRem = Math.max(totalDeadline - SystemClock.elapsedRealtime(), likelyGeoOrBlocked ? 8000L : 2600L);
        if (fallbackRem >= 1800L && !Thread.currentThread().isInterrupted()) {
            final long fbDeadline = SystemClock.elapsedRealtime() + Math.min(fallbackBudget, fallbackRem);
            for (int i = 0; i < Math.min(4, PIPED_INSTANCES.length); i++) {
                IosgramMusicNet.checkNotCancelled();
                final int rem = (int) (fbDeadline - SystemClock.elapsedRealtime());
                if (rem < 1100) break;
                final IosgramMusicStream piped = tryPipedStream(PIPED_INSTANCES[i], videoId, providerId, Math.min(2200, rem));
                if (piped != null && !TextUtils.isEmpty(piped.streamUrl)) {
                    final int code = probeStreamUrl(piped.streamUrl, null, false, false, Math.min(1800, rem));
                    if (code == 200 || code == 206) {
                        sLastStreamClient = "PIPED";
                        sLastStreamTrail = trail + " | PIPED[" + i + "]:OK";
                        return piped;
                    }
                    trail.append(" | PIPED[").append(i).append("]:").append(code);
                }
            }
            for (int i = 0; i < Math.min(3, INVIDIOUS_INSTANCES.length); i++) {
                IosgramMusicNet.checkNotCancelled();
                final int rem = (int) (fbDeadline - SystemClock.elapsedRealtime());
                if (rem < 1100) break;
                final IosgramMusicStream inv = tryInvidiousStream(INVIDIOUS_INSTANCES[i], videoId, providerId, Math.min(2200, rem));
                if (inv != null && !TextUtils.isEmpty(inv.streamUrl)) {
                    final int code = probeStreamUrl(inv.streamUrl, null, false, false, Math.min(1800, rem));
                    if (code == 200 || code == 206) {
                        sLastStreamClient = "INVIDIOUS";
                        sLastStreamTrail = trail + " | INV[" + i + "]:OK";
                        return inv;
                    }
                    trail.append(" | INV[").append(i).append("]:").append(code);
                }
            }
        }

        sLastStreamClient = null;
        sLastStreamTrail = trail.toString();
        org.telegram.messenger.FileLog.w("[YTM] failed " + videoId + " in "
            + (SystemClock.elapsedRealtime() - startMs) + "ms trail=" + sLastStreamTrail);

        if (networkErrCount >= 3 && loginRequiredCount == 0 && media403Count == 0 && unplayableCount == 0) {
            throw new ProviderException(ErrorKind.TIMEOUT, 0,
                IosgramConfig.t(display + ": нет ответа от серверов (проверьте ByeDPI / сеть)",
                    display + ": servers timed out (check DPI bypass / network)"));
        }
        if ("AGE_CHECK".equals(lastPlayReason)) {
            throw new ProviderException(ErrorKind.UNAVAILABLE, 403,
                IosgramConfig.t(display + ": трек с ограничением 18+",
                    display + ": age-restricted track (18+)"));
        }
        if (loginRequiredCount > 0 && media403Count == 0 && unplayableCount == 0) {
            throw new ProviderException(ErrorKind.PROXY_BLOCKED, 403,
                IosgramConfig.t(display + ": YouTube отклонил IP (проверка бота / смените прокси или сеть)",
                    display + ": YouTube requested bot check for this IP (switch proxy/network)"));
        }
        if (media403Count > 0) {
            throw new ProviderException(ErrorKind.UNAVAILABLE, 403,
                IosgramConfig.t(display + ": поток отклонён (HTTP 403 googlevideo)",
                    display + ": audio stream rejected (HTTP 403)"));
        }
        throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
            IosgramConfig.t(display + ": не удалось получить аудиопоток", display + ": audio stream unavailable"));
    }

    /** On-demand diagnostic report runnable from Music Sources settings. */
    public static String runDiagnostics() {
        final StringBuilder sb = new StringBuilder();
        final long t0 = SystemClock.elapsedRealtime();
        sb.append("YouTube Music Diagnostic\n");
        final String testVid = "jRGrNDV2mKc"; // Korn - Freak On a Leash (explicit check)
        final String normalVid = "dQw4w9WgXcQ";
        try {
            final String vd = ensureVisitorData(false, 3500);
            sb.append("visitorData: ").append(TextUtils.isEmpty(vd) ? "MISSING" : ("OK (" + vd.length() + " chars)")).append('\n');
            sb.append("DPI bypass: ").append(org.telegram.ui.iosgram.IosgramDpiBypass.shortStatusLabel()).append('\n');
            for (String vid : new String[]{normalVid, testVid}) {
                sb.append("\nVideo ").append(vid).append(":\n");
                for (PlayerProfile p : new PlayerProfile[]{PROF_VISIONOS_0_1, PROF_VISIONOS_1_02, PROF_VISIONOS_1_04, PROF_IOS_PRODUCER_0_10, PROF_IOS_PRODUCER_0_147, PROF_ANDROID_VR}) {
                    final long st = SystemClock.elapsedRealtime();
                    final String[] out = new String[1];
                    final IosgramMusicStream res = tryInnerTubeProfile(vid, p, vd, ID, 3500, out);
                    final long dt = SystemClock.elapsedRealtime() - st;
                    sb.append("  ").append(p.id).append(": ").append(out[0]);
                    if (res != null) {
                        sb.append(" (").append(res.mimeType).append(", ").append(res.bitrateKbps).append("k, ").append(res.knownDurationSec).append("s)");
                    }
                    sb.append(" [").append(dt).append("ms]\n");
                }
            }
            if (!TextUtils.isEmpty(sLastStreamTrail)) {
                sb.append("\nLast playback trail:\n").append(sLastStreamTrail).append('\n');
            }
        } catch (Throwable t) {
            sb.append("Error: ").append(t.getMessage()).append('\n');
        }
        sb.append("Total: ").append(SystemClock.elapsedRealtime() - t0).append("ms");
        return sb.toString();
    }

    static IosgramMusicTrack fetchSingleVideoTrack(String providerId, String videoId, String token) {
        try {
            final String vd = ensureVisitorData(false, 1800);
            final JSONObject body = buildPlayerRequest(videoId, PROF_VISIONOS_1_02, vd, generateCpn());
            final Map<String, String> h = buildProfileHeaders(PROF_VISIONOS_1_02, vd);
            final String raw = IosgramMusicNet.post(YTM_API + "player?prettyPrint=false", "application/json", body.toString(), h, 5000, 1_000_000);
            if (!TextUtils.isEmpty(raw)) {
                final JSONObject root = new JSONObject(raw);
                captureVisitorDataFromJson(root);
                final JSONObject det = root.optJSONObject("videoDetails");
                if (det != null) {
                    final String title = det.optString("title", "");
                    if (!title.isEmpty()) {
                        String author = det.optString("author", "");
                        if (author.endsWith(" - Topic")) author = author.substring(0, author.length() - 8).trim();
                        final int dur = Math.max(0, YouTubeProvider.parseFirstInt(det.optString("lengthSeconds", "0")));
                        final String thumb = bestThumbnail(det.optJSONObject("thumbnail"));
                        final String baseWeb = ID.equals(providerId) ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=";
                        final IosgramMusicTrack tr = new IosgramMusicTrack(providerId, videoId, title, author, null, dur, thumb, baseWeb + videoId);
                        tr.mimeType = "audio/mp4";
                        return tr;
                    }
                }
            }
        } catch (Exception ignore) {
        }
        try {
            final String oe = IosgramMusicNet.get(
                "https://www.youtube.com/oembed?format=json&url=" + IosgramMusicNet.enc("https://www.youtube.com/watch?v=" + videoId),
                null, 4000, 65536);
            if (!TextUtils.isEmpty(oe)) {
                final JSONObject o = new JSONObject(oe);
                final String title = o.optString("title", "").trim();
                if (!title.isEmpty()) {
                    String author = o.optString("author_name", "").trim();
                    if (author.endsWith(" - Topic")) author = author.substring(0, author.length() - 8).trim();
                    final String thumb = o.optString("thumbnail_url", null);
                    final String baseWeb = ID.equals(providerId) ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=";
                    final IosgramMusicTrack tr = new IosgramMusicTrack(providerId, videoId, title, author, null, 0, thumb, baseWeb + videoId);
                    tr.mimeType = "audio/mp4";
                    return tr;
                }
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    private static Map<String, String> buildProfileHeaders(PlayerProfile prof, String visitorData) {
        final String origin = prof.useMusicEndpoint ? "https://music.youtube.com" : "https://www.youtube.com";
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", prof.userAgent);
        h.put("Accept", "application/json");
        h.put("Accept-Language", "en-US,en;q=0.9");
        h.put("X-Goog-Api-Format-Version", "1");
        h.put("X-YouTube-Client-Name", String.valueOf(prof.clientId));
        h.put("X-YouTube-Client-Version", prof.clientVersion);
        h.put("Origin", origin);
        h.put("X-Origin", origin);
        h.put("Referer", origin + "/");
        if (!TextUtils.isEmpty(visitorData)) {
            h.put("X-Goog-Visitor-Id", visitorData);
        }
        // NOTE: Never send account Cookie/SAPISIDHASH to loginSupported=false tokenless clients
        // (VISIONOS, IOS_PRODUCER, ANDROID_KIDS, ANDROID_VR), or YouTube returns HTTP 400/LOGIN_REQUIRED.
        return h;
    }

    private static IosgramMusicStream tryInnerTubeProfile(String videoId, PlayerProfile prof, String visitorData,
                                                          String providerId, int timeoutMs, String[] outcome) {
        try {
            IosgramMusicNet.checkNotCancelled();
            final String cpn = generateCpn();
            final JSONObject req = buildPlayerRequest(videoId, prof, visitorData, cpn);
            final String primaryBase = prof.useMusicEndpoint ? YTM_API : YT_API;
            final String endpoint = primaryBase + "player?prettyPrint=false";
            final Map<String, String> h = buildProfileHeaders(prof, visitorData);
            IosgramMusicNet.Response resp;
            try {
                resp = IosgramMusicNet.postWithStatus(
                    endpoint, "application/json", req.toString(), h, timeoutMs, 1_500_000);
            } catch (IOException netEx) {
                if (!prof.useMusicEndpoint) {
                    resp = IosgramMusicNet.postWithStatus(
                        YTM_API + "player?prettyPrint=false", "application/json", req.toString(), h, Math.min(timeoutMs, 3200), 1_500_000);
                } else {
                    throw netEx;
                }
            }
            if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
                if (outcome != null) outcome[0] = "HTTP_" + resp.code;
                return null;
            }
            final JSONObject root = new JSONObject(resp.body);
            captureVisitorDataFromJson(root);
            final JSONObject ps = root.optJSONObject("playabilityStatus");
            final String status = ps != null ? ps.optString("status", "") : "";
            final String reasonLow = ps != null ? ps.optString("reason", "").toLowerCase(Locale.ROOT) : "";
            final JSONObject vdObj = root.optJSONObject("videoDetails");
            int knownDur = vdObj != null ? YouTubeProvider.parseFirstInt(vdObj.optString("lengthSeconds", "0")) : 0;
            final JSONObject streamingData = root.optJSONObject("streamingData");
            if (streamingData == null) {
                if (outcome != null) {
                    if (reasonLow.contains("age") || reasonLow.contains("confirm your age")) {
                        outcome[0] = "AGE_CHECK";
                    } else {
                        outcome[0] = !TextUtils.isEmpty(status) ? status.toUpperCase(Locale.ROOT) : "NO_STREAM";
                    }
                }
                return null;
            }

            // Collect adaptive audio-only formats first (sorted best first: prefer mp4 AAC / opus high bitrate)
            String bestUrl = null;
            String bestMime = "audio/mp4";
            int bestScore = -1;
            int bestKbps = 0;
            boolean bestIsMuxed = false;

            final JSONArray adaptive = streamingData.optJSONArray("adaptiveFormats");
            if (adaptive != null) {
                for (int i = 0; i < adaptive.length(); i++) {
                    final JSONObject fmt = adaptive.optJSONObject(i);
                    if (fmt == null) continue;
                    final String mime = fmt.optString("mimeType", "");
                    final String url = fmt.optString("url", "");
                    if (TextUtils.isEmpty(url) || !mime.startsWith("audio/")) continue;
                    if (prof.allowMuxedProgressive && N_PARAM_RE.matcher(url).find()) continue;
                    final int kbps = Math.max(fmt.optInt("averageBitrate", 0), fmt.optInt("bitrate", 0)) / 1000;
                    final boolean isMp4 = mime.contains("mp4");
                    final boolean isOpus = mime.contains("opus");
                    int score = kbps + (isMp4 ? 40 : (isOpus ? 25 : 0));
                    if (score > bestScore) {
                        bestScore = score;
                        bestKbps = kbps;
                        bestUrl = url;
                        bestMime = mime.contains("webm") ? "audio/webm" : "audio/mp4";
                        bestIsMuxed = false;
                        final long approxMs = fmt.optLong("approxDurationMs", 0L);
                        if (approxMs > 0 && knownDur <= 0) {
                            knownDur = (int) Math.round(approxMs / 1000.0);
                        }
                    }
                }
            }

            // Progressive muxed formats[] fallback (e.g. IOS_PRODUCER itag 18: 360p MP4 with unthrottled AAC audio;
            // works without PO token or JS cipher for normal, explicit, and made-for-kids tracks!)
            if (TextUtils.isEmpty(bestUrl) && prof.allowMuxedProgressive) {
                final JSONArray formats = streamingData.optJSONArray("formats");
                if (formats != null) {
                    int bestMuxScore = -1;
                    for (int i = 0; i < formats.length(); i++) {
                        final JSONObject fmt = formats.optJSONObject(i);
                        if (fmt == null) continue;
                        final String url = fmt.optString("url", "");
                        final String mime = fmt.optString("mimeType", "");
                        if (TextUtils.isEmpty(url) || N_PARAM_RE.matcher(url).find()) continue;
                        final boolean hasAudio = fmt.has("audioSampleRate") || fmt.has("audioQuality")
                            || fmt.optInt("audioChannels", 0) > 0 || mime.contains("mp4a") || mime.startsWith("audio/");
                        if (!hasAudio) continue;
                        final int itag = fmt.optInt("itag", 0);
                        final int width = fmt.optInt("width", 0);
                        // Prefer smallest progressive muxed stream (itag 18 = 360p) to save mobile data
                        int score = (itag == 18 ? 1000 : 100) + (mime.contains("mp4") ? 50 : 0) - Math.min(500, width / 4);
                        if (score > bestMuxScore) {
                            bestMuxScore = score;
                            bestUrl = url;
                            bestMime = mime.startsWith("audio/") ? "audio/mp4" : "video/mp4";
                            bestKbps = 96;
                            bestIsMuxed = !mime.startsWith("audio/");
                            final long approxMs = fmt.optLong("approxDurationMs", 0L);
                            if (approxMs > 0 && knownDur <= 0) {
                                knownDur = (int) Math.round(approxMs / 1000.0);
                            }
                        }
                    }
                }
            }

            if (!TextUtils.isEmpty(bestUrl)) {
                final String finalUrl = appendCpn(bestUrl, cpn);
                final int probeRes = probeStreamUrl(finalUrl, prof.omitMediaUa ? null : prof.userAgent,
                    prof.omitMediaUa, prof.verifySecondRange, Math.min(2200, timeoutMs));
                if (probeRes == 200) {
                    final IosgramMusicStream s = new IosgramMusicStream(finalUrl, bestMime, false, 45 * 60_000L, false, bestKbps, knownDur);
                    s.resolvedFromProviderId = providerId;
                    s.resolvedClientProfile = prof.id;
                    s.omitDefaultUserAgent = prof.omitMediaUa;
                    s.isMuxedVideoAudio = bestIsMuxed;
                    if (!prof.omitMediaUa) {
                        s.headers.put("User-Agent", prof.userAgent);
                        s.headers.put("Accept", "*/*");
                        s.headers.put("Accept-Language", "en-US,en;q=0.9");
                    }
                    if (outcome != null) outcome[0] = bestIsMuxed ? "OK_MUX18" : "OK";
                    return s;
                }
                if (outcome != null) {
                    outcome[0] = probeRes == -512 ? "VR_512K_403" : ("PROBE_" + probeRes);
                }
                return null;
            }

            // HLS fallback (audio-only rendition from master manifest)
            final String hlsUrl = streamingData.optString("hlsManifestUrl", "");
            if (!TextUtils.isEmpty(hlsUrl)) {
                final String mediaUa = prof.omitMediaUa ? null : prof.userAgent;
                final String audioHls = extractAudioOnlyHlsUrl(hlsUrl, mediaUa);
                final String targetHls = !TextUtils.isEmpty(audioHls) ? audioHls : hlsUrl;
                final int probeRes = probeStreamUrl(targetHls, mediaUa, prof.omitMediaUa, false, Math.min(2500, timeoutMs));
                if (probeRes == 200) {
                    final IosgramMusicStream s = new IosgramMusicStream(targetHls, "application/x-mpegURL", true, 30 * 60_000L, false, 128, knownDur);
                    s.resolvedFromProviderId = providerId;
                    s.resolvedClientProfile = prof.id;
                    s.omitDefaultUserAgent = prof.omitMediaUa;
                    if (!prof.omitMediaUa) {
                        s.headers.put("User-Agent", prof.userAgent);
                    }
                    if (outcome != null) outcome[0] = "OK_HLS";
                    return s;
                }
                if (outcome != null) outcome[0] = "HLS_" + probeRes;
                return null;
            }

            if (outcome != null) {
                outcome[0] = !TextUtils.isEmpty(status) && !"OK".equalsIgnoreCase(status)
                    ? status.toUpperCase(Locale.ROOT)
                    : "CIPHER_ONLY";
            }
        } catch (IOException ioe) {
            if (outcome != null) outcome[0] = "NET_" + ioe.getClass().getSimpleName();
        } catch (Throwable t) {
            if (outcome != null) outcome[0] = "ERR_" + t.getClass().getSimpleName();
        }
        return null;
    }

    /**
     * Fast Range probe with Connection: close (avoids hanging pooled sockets).
     * Returns 200 on pass, -512 when ANDROID_VR returns 403 past the free 512 KiB window, or HTTP/0 code on failure.
     */
    private static int probeStreamUrl(String url, String ua, boolean omitUa, boolean verifyPast512k, int timeoutMs) {
        final int t = Math.max(1200, timeoutMs);
        long totalLen = -1L;
        for (int attempt = 0; attempt < 2; attempt++) {
            java.net.HttpURLConnection conn = null;
            try {
                conn = org.telegram.ui.iosgram.IosgramHttp.open(url, t, t);
                conn.setRequestMethod("GET");
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("Connection", "close");
                if (!omitUa && !TextUtils.isEmpty(ua)) {
                    conn.setRequestProperty("User-Agent", ua);
                }
                conn.setRequestProperty("Range", "bytes=0-1023");
                conn.setRequestProperty("Accept-Encoding", "identity");
                final int code = conn.getResponseCode();
                if (code < 200 || code >= 400) return code;
                final String cr = conn.getHeaderField("Content-Range");
                if (!TextUtils.isEmpty(cr)) {
                    final int slash = cr.lastIndexOf('/');
                    if (slash > 0 && slash + 1 < cr.length()) {
                        try { totalLen = Long.parseLong(cr.substring(slash + 1).trim()); } catch (NumberFormatException ignore) {}
                    }
                }
                break;
            } catch (Throwable e) {
                if (attempt == 0 && (e instanceof javax.net.ssl.SSLException || e instanceof java.net.SocketException)
                        && !Thread.currentThread().isInterrupted()
                        && org.telegram.ui.iosgram.IosgramDpiBypass.noteHandshakeFailure(url)) {
                    continue;
                }
                return 0;
            } finally {
                if (conn != null) {
                    try { conn.disconnect(); } catch (Throwable ignore) {}
                }
            }
        }
        if (verifyPast512k && (totalLen < 0 || totalLen > 620_000L)) {
            java.net.HttpURLConnection conn2 = null;
            try {
                conn2 = org.telegram.ui.iosgram.IosgramHttp.open(url, t, t);
                conn2.setRequestMethod("GET");
                conn2.setInstanceFollowRedirects(true);
                conn2.setRequestProperty("Connection", "close");
                if (!omitUa && !TextUtils.isEmpty(ua)) {
                    conn2.setRequestProperty("User-Agent", ua);
                }
                conn2.setRequestProperty("Range", "bytes=589824-589825");
                conn2.setRequestProperty("Accept-Encoding", "identity");
                final int code2 = conn2.getResponseCode();
                if (code2 == 403 || code2 == 410) return -512;
                if (code2 < 200 || code2 >= 400) return code2;
            } catch (Throwable e) {
                return 0;
            } finally {
                if (conn2 != null) {
                    try { conn2.disconnect(); } catch (Throwable ignore) {}
                }
            }
        }
        return 200;
    }

    /** Extracts the highest-quality audio-only media playlist URI from a YouTube master HLS manifest. */
    private static String extractAudioOnlyHlsUrl(String masterUrl, String ua) {
        try {
            final Map<String, String> h = new HashMap<>();
            if (!TextUtils.isEmpty(ua)) h.put("User-Agent", ua);
            final String body = IosgramMusicNet.get(masterUrl, h, 2600, 262_144);
            if (TextUtils.isEmpty(body) || !body.contains("#EXT-X-MEDIA:")) return null;
            String bestUri = null;
            int bestRank = -1;
            for (String line : body.split("\n")) {
                if (!line.startsWith("#EXT-X-MEDIA:") || !line.contains("TYPE=AUDIO")) continue;
                final int ui = line.indexOf("URI=\"");
                if (ui < 0) continue;
                final int ue = line.indexOf('"', ui + 5);
                if (ue <= ui + 5) continue;
                final String uri = line.substring(ui + 5, ue);
                int rank = 1;
                if (line.contains("DEFAULT=YES")) rank += 10;
                if (line.contains("GROUP-ID=\"234\"") || line.contains("140") || line.contains("251")) rank += 20;
                if (rank >= bestRank) {
                    bestRank = rank;
                    bestUri = uri;
                }
            }
            return bestUri;
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static JSONObject buildPlayerRequest(String videoId, PlayerProfile prof, String visitorData, String cpn) throws Exception {
        final JSONObject client = new JSONObject();
        client.put("clientName", prof.clientName);
        client.put("clientVersion", prof.clientVersion);
        if (!TextUtils.isEmpty(prof.deviceMake)) client.put("deviceMake", prof.deviceMake);
        if (!TextUtils.isEmpty(prof.deviceModel)) client.put("deviceModel", prof.deviceModel);
        if (!TextUtils.isEmpty(prof.osName)) client.put("osName", prof.osName);
        if (!TextUtils.isEmpty(prof.osVersion)) client.put("osVersion", prof.osVersion);
        if (!TextUtils.isEmpty(prof.platform)) client.put("platform", prof.platform);
        if (prof.androidSdk > 0) client.put("androidSdkVersion", prof.androidSdk);
        if (prof.includeUaInContext && !TextUtils.isEmpty(prof.userAgent)) {
            client.put("userAgent", prof.userAgent);
        }
        if (!TextUtils.isEmpty(visitorData)) {
            client.put("visitorData", visitorData);
        }
        client.put("hl", "en");
        client.put("gl", "US");
        final JSONObject ctx = new JSONObject();
        ctx.put("client", client);
        final JSONObject body = new JSONObject();
        body.put("context", ctx);
        body.put("videoId", videoId);
        if (!TextUtils.isEmpty(cpn)) body.put("cpn", cpn);
        body.put("contentCheckOk", true);
        body.put("racyCheckOk", true);
        if (!prof.useMusicEndpoint) {
            body.put("videoCheckOk", true);
        }
        return body;
    }

    /** Supplements Piped fallback search with music_albums and music_artists so ALL/ALBUMS/ARTISTS tabs stay rich. */
    private static void tryPipedCatalogExtras(String query, String token,
                                              ArrayList<IosgramMusicAlbum> outAlbums,
                                              ArrayList<IosgramMusicArtist> outArtists,
                                              int limit, long maxBudgetMs) {
        final long deadline = SystemClock.elapsedRealtime() + Math.max(1200L, maxBudgetMs);
        final ArrayList<String> bases = new ArrayList<>();
        if (!TextUtils.isEmpty(token) && (token.trim().startsWith("https://") || token.trim().startsWith("http://"))) {
            bases.add(token.trim());
        }
        for (String s : PIPED_INSTANCES) bases.add(s);
        for (String baseRaw : bases) {
            final int rem = (int) (deadline - SystemClock.elapsedRealtime());
            if (rem < 900 || Thread.currentThread().isInterrupted()) break;
            final String base = baseRaw.endsWith("/") ? baseRaw.substring(0, baseRaw.length() - 1) : baseRaw;
            boolean gotAny = false;
            if (outAlbums != null && outAlbums.isEmpty()) {
                try {
                    final String raw = IosgramMusicNet.get(
                        base + "/search?q=" + IosgramMusicNet.enc(query) + "&filter=music_albums",
                        null, Math.min(2400, rem), 384_000);
                    final JSONArray items = !TextUtils.isEmpty(raw) ? new JSONObject(raw).optJSONArray("items") : null;
                    if (items != null) {
                        for (int i = 0; i < items.length() && outAlbums.size() < limit; i++) {
                            final JSONObject it = items.optJSONObject(i);
                            if (it == null) continue;
                            final String u = it.optString("url", "");
                            final Matcher lm = LIST_ID_RE.matcher("https://youtube.com" + u);
                            if (!lm.find()) continue;
                            final String listId = lm.group(1);
                            final String title = it.optString("name", it.optString("title", "")).trim();
                            if (title.isEmpty()) continue;
                            final IosgramMusicAlbum al = new IosgramMusicAlbum(
                                ID, listId.startsWith("VL") ? listId : ("VL" + listId),
                                IosgramMusicAlbum.Kind.ALBUM, title,
                                it.optString("uploaderName", "").trim(), "",
                                it.optString("thumbnail", null),
                                "https://music.youtube.com/playlist?list=" + listId);
                            al.trackCount = Math.max(0, it.optInt("videos", 0));
                            outAlbums.add(al);
                            gotAny = true;
                        }
                    }
                } catch (Exception ignore) {
                }
            }
            final int rem2 = (int) (deadline - SystemClock.elapsedRealtime());
            if (outArtists != null && outArtists.isEmpty() && rem2 >= 700) {
                try {
                    final String raw = IosgramMusicNet.get(
                        base + "/search?q=" + IosgramMusicNet.enc(query) + "&filter=music_artists",
                        null, Math.min(2200, rem2), 384_000);
                    final JSONArray items = !TextUtils.isEmpty(raw) ? new JSONObject(raw).optJSONArray("items") : null;
                    if (items != null) {
                        for (int i = 0; i < items.length() && outArtists.size() < limit; i++) {
                            final JSONObject it = items.optJSONObject(i);
                            if (it == null) continue;
                            final String u = it.optString("url", "");
                            final int ci = u.indexOf("/channel/");
                            if (ci < 0) continue;
                            String cid = u.substring(ci + 9);
                            int q = cid.indexOf('?');
                            if (q >= 0) cid = cid.substring(0, q);
                            final String name = it.optString("name", "").trim();
                            if (cid.isEmpty() || name.isEmpty()) continue;
                            final IosgramMusicArtist ar = new IosgramMusicArtist(
                                ID, cid, name, it.optString("description", "").trim(),
                                it.optString("thumbnail", null), "https://music.youtube.com/channel/" + cid);
                            outArtists.add(ar);
                            gotAny = true;
                        }
                    }
                } catch (Exception ignore) {
                }
            }
            if (gotAny) return;
        }
    }

    static void tryPipedSearch(String query, String filter, String providerId, String token,
                               ArrayList<IosgramMusicTrack> outTracks,
                               ArrayList<IosgramMusicAlbum> outPlaylists,
                               int limit, long maxBudgetMs) {
        final long deadline = SystemClock.elapsedRealtime() + Math.max(1500L, maxBudgetMs);
        final ArrayList<String> bases = new ArrayList<>();
        if (!TextUtils.isEmpty(token) && (token.trim().startsWith("https://") || token.trim().startsWith("http://"))) {
            bases.add(token.trim());
        }
        for (String s : PIPED_INSTANCES) bases.add(s);
        for (String baseRaw : bases) {
            final int rem = (int) (deadline - SystemClock.elapsedRealtime());
            if (rem < 900 || Thread.currentThread().isInterrupted()) break;
            try {
                final String base = baseRaw.endsWith("/") ? baseRaw.substring(0, baseRaw.length() - 1) : baseRaw;
                final String raw = IosgramMusicNet.get(
                    base + "/search?q=" + IosgramMusicNet.enc(query) + "&filter=" + IosgramMusicNet.enc(filter),
                    null, Math.min(3000, rem), 512_000);
                if (TextUtils.isEmpty(raw)) continue;
                final JSONArray items = new JSONObject(raw).optJSONArray("items");
                if (items == null) continue;
                for (int i = 0; i < items.length(); i++) {
                    final JSONObject it = items.optJSONObject(i);
                    if (it == null) continue;
                    final String itemUrl = it.optString("url", "");
                    final String type = it.optString("type", "");
                    if (("playlist".equalsIgnoreCase(type) || itemUrl.contains("list=")) && outPlaylists != null && outPlaylists.size() < limit) {
                        final Matcher lm = LIST_ID_RE.matcher("https://youtube.com" + itemUrl);
                        if (!lm.find()) continue;
                        final String listId = lm.group(1);
                        final String title = it.optString("name", it.optString("title", "")).trim();
                        if (title.isEmpty()) continue;
                        final IosgramMusicAlbum pl = new IosgramMusicAlbum(
                            providerId, listId.startsWith("VL") ? listId : ("VL" + listId),
                            IosgramMusicAlbum.Kind.PLAYLIST, title,
                            it.optString("uploaderName", "").trim(), "",
                            it.optString("thumbnail", null),
                            (ID.equals(providerId) ? "https://music.youtube.com/playlist?list=" : "https://www.youtube.com/playlist?list=") + listId);
                        pl.trackCount = Math.max(0, it.optInt("videos", 0));
                        outPlaylists.add(pl);
                    } else if (outTracks != null && outTracks.size() < limit) {
                        final Matcher vm = VIDEO_ID_RE.matcher("https://youtube.com" + itemUrl);
                        if (!vm.find()) continue;
                        final String vid = vm.group(1);
                        final String title = it.optString("title", "").trim();
                        if (title.isEmpty()) continue;
                        String artist = it.optString("uploaderName", "").trim();
                        if (artist.endsWith(" - Topic")) artist = artist.substring(0, artist.length() - 8).trim();
                        final int dur = Math.max(0, it.optInt("duration", 0));
                        final String thumb = it.optString("thumbnail", null);
                        final String webBase = ID.equals(providerId) ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=";
                        final IosgramMusicTrack tr = new IosgramMusicTrack(providerId, vid, title, artist, null, dur, thumb, webBase + vid);
                        tr.mimeType = "audio/mp4";
                        outTracks.add(tr);
                    }
                }
                if ((outTracks != null && !outTracks.isEmpty()) || (outPlaylists != null && !outPlaylists.isEmpty())) return;
            } catch (Exception ignore) {
            }
        }
        // Invidious public JSON search fallback when Piped instances are unreachable
        final boolean wantPlaylists = filter != null && filter.contains("playlist");
        final String invType = wantPlaylists ? "playlist" : "video";
        final String webBase = ID.equals(providerId) ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=";
        final String plBase = ID.equals(providerId) ? "https://music.youtube.com/playlist?list=" : "https://www.youtube.com/playlist?list=";
        for (String instRaw : INVIDIOUS_INSTANCES) {
            final int rem = (int) (deadline - SystemClock.elapsedRealtime());
            if (rem < 900 || Thread.currentThread().isInterrupted()) break;
            try {
                final String base = instRaw.endsWith("/") ? instRaw.substring(0, instRaw.length() - 1) : instRaw;
                final String raw = IosgramMusicNet.get(
                    base + "/api/v1/search?q=" + IosgramMusicNet.enc(query) + "&type=" + invType,
                    null, Math.min(3500, rem), 512_000);
                if (TextUtils.isEmpty(raw)) continue;
                final JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    final JSONObject it = arr.optJSONObject(i);
                    if (it == null) continue;
                    final String t = it.optString("type", "");
                    if ("playlist".equalsIgnoreCase(t) && outPlaylists != null && outPlaylists.size() < limit) {
                        final String pid = it.optString("playlistId", "").trim();
                        final String title = it.optString("title", "").trim();
                        if (pid.isEmpty() || title.isEmpty()) continue;
                        final String thumb = it.optString("playlistThumbnail", null);
                        final IosgramMusicAlbum pl = new IosgramMusicAlbum(
                            providerId, pid.startsWith("VL") ? pid : ("VL" + pid),
                            IosgramMusicAlbum.Kind.PLAYLIST, title,
                            it.optString("author", "").trim(), "", thumb, plBase + pid);
                        pl.trackCount = Math.max(0, it.optInt("videoCount", 0));
                        outPlaylists.add(pl);
                    } else if ("video".equalsIgnoreCase(t) && outTracks != null && outTracks.size() < limit) {
                        final String vid = it.optString("videoId", "").trim();
                        final String title = it.optString("title", "").trim();
                        if (vid.isEmpty() || title.isEmpty()) continue;
                        String artist = it.optString("author", "").trim();
                        if (artist.endsWith(" - Topic")) artist = artist.substring(0, artist.length() - 8).trim();
                        final int dur = Math.max(0, it.optInt("lengthSeconds", 0));
                        String thumb = null;
                        final JSONArray thumbs = it.optJSONArray("videoThumbnails");
                        if (thumbs != null && thumbs.length() > 0) {
                            thumb = thumbs.optJSONObject(0) != null ? thumbs.optJSONObject(0).optString("url", null) : null;
                        }
                        if (TextUtils.isEmpty(thumb)) thumb = "https://i.ytimg.com/vi/" + vid + "/hqdefault.jpg";
                        final IosgramMusicTrack tr = new IosgramMusicTrack(providerId, vid, title, artist, null, dur, thumb, webBase + vid);
                        tr.mimeType = "audio/mp4";
                        outTracks.add(tr);
                    }
                }
                if ((outTracks != null && !outTracks.isEmpty()) || (outPlaylists != null && !outPlaylists.isEmpty())) return;
            } catch (Exception ignore) {
            }
        }
    }

    private static IosgramMusicStream tryPipedStream(String baseUrl, String videoId, String providerId, int timeoutMs) {
        try {
            final String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            final String raw = IosgramMusicNet.get(base + "/streams/" + IosgramMusicNet.enc(videoId), null, timeoutMs, 768_000);
            if (TextUtils.isEmpty(raw)) return null;
            final JSONObject root = new JSONObject(raw);
            final int dur = Math.max(0, root.optInt("duration", 0));
            final JSONArray audioStreams = root.optJSONArray("audioStreams");
            String bestUrl = null;
            String bestMime = "audio/mp4";
            int bestScore = -1;
            int bestKbps = 0;
            if (audioStreams != null) {
                for (int i = 0; i < audioStreams.length(); i++) {
                    final JSONObject as = audioStreams.optJSONObject(i);
                    if (as == null) continue;
                    final String u = as.optString("url", "");
                    if (TextUtils.isEmpty(u)) continue;
                    final String mime = as.optString("mimeType", "audio/mp4");
                    final int br = as.optInt("bitrate", 0);
                    final int score = br + (mime.contains("mp4") ? 30_000 : 0);
                    if (score > bestScore) {
                        bestScore = score;
                        bestKbps = br / 1000;
                        bestUrl = u;
                        bestMime = mime;
                    }
                }
            }
            if (!TextUtils.isEmpty(bestUrl)) {
                final IosgramMusicStream s = new IosgramMusicStream(bestUrl, bestMime, false, 30 * 60_000L, false, bestKbps, dur);
                s.resolvedFromProviderId = providerId;
                return s;
            }
            final String hls = root.optString("hls", "");
            if (!TextUtils.isEmpty(hls)) {
                final IosgramMusicStream s = new IosgramMusicStream(hls, "application/x-mpegURL", true, 20 * 60_000L, false, 128, dur);
                s.resolvedFromProviderId = providerId;
                return s;
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    private static IosgramMusicStream tryInvidiousStream(String baseUrl, String videoId, String providerId, int timeoutMs) {
        try {
            final String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            final String raw = IosgramMusicNet.get(
                base + "/api/v1/videos/" + IosgramMusicNet.enc(videoId) + "?local=true&fields=adaptiveFormats,hlsUrl,lengthSeconds",
                null, timeoutMs, 768_000);
            if (TextUtils.isEmpty(raw)) return null;
            final JSONObject root = new JSONObject(raw);
            final int dur = Math.max(0, root.optInt("lengthSeconds", 0));
            final JSONArray formats = root.optJSONArray("adaptiveFormats");
            String bestUrl = null;
            String bestMime = "audio/mp4";
            int bestScore = -1;
            int bestKbps = 0;
            if (formats != null) {
                for (int i = 0; i < formats.length(); i++) {
                    final JSONObject f = formats.optJSONObject(i);
                    if (f == null) continue;
                    final String type = f.optString("type", "");
                    String u = f.optString("url", "");
                    if (TextUtils.isEmpty(u) || !type.startsWith("audio/")) continue;
                    if (u.startsWith("/")) u = base + u;
                    final int br = YouTubeProvider.parseFirstInt(f.optString("bitrate", "0"));
                    final int score = br + (type.contains("mp4") ? 30_000 : 0);
                    if (score > bestScore) {
                        bestScore = score;
                        bestKbps = br / 1000;
                        bestUrl = u;
                        bestMime = type.contains("webm") ? "audio/webm" : "audio/mp4";
                    }
                }
            }
            if (!TextUtils.isEmpty(bestUrl)) {
                final IosgramMusicStream s = new IosgramMusicStream(bestUrl, bestMime, false, 30 * 60_000L, false, bestKbps, dur);
                s.resolvedFromProviderId = providerId;
                return s;
            }
            String hls = root.optString("hlsUrl", "");
            if (!TextUtils.isEmpty(hls)) {
                if (hls.startsWith("/")) hls = base + hls;
                final IosgramMusicStream s = new IosgramMusicStream(hls, "application/x-mpegURL", true, 20 * 60_000L, false, 128, dur);
                s.resolvedFromProviderId = providerId;
                return s;
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    // ---- Unfiltered ALL & typed WEB_REMIX search parsers ---------------------------------------------------

    private static void parseUnfilteredAll(JSONObject root, SearchPage page, int maxTracks) {
        final HashSet<String> seenTracks = new HashSet<>();
        final HashSet<String> seenAlbums = new HashSet<>();
        final HashSet<String> seenPlaylists = new HashSet<>();
        final HashSet<String> seenArtists = new HashSet<>();

        // Top result card (musicCardShelfRenderer)
        final ArrayList<JSONObject> cards = new ArrayList<>();
        findObjectsByKey(root, "musicCardShelfRenderer", cards);
        for (JSONObject card : cards) {
            final JSONObject titleObj = card.optJSONObject("title");
            final JSONArray runs = optRuns(titleObj);
            if (runs == null || runs.length() == 0) continue;
            final String title = joinRuns(runs);
            final JSONObject r0 = runs.optJSONObject(0);
            final JSONObject nav = r0 != null ? r0.optJSONObject("navigationEndpoint") : null;
            final JSONObject browse = nav != null ? nav.optJSONObject("browseEndpoint") : null;
            final JSONObject watch = nav != null ? nav.optJSONObject("watchEndpoint") : null;
            final String thumb = extractMusicThumbnail(card.optJSONObject("thumbnail"));
            final String sub = joinRuns(optRuns(card.optJSONObject("subtitle")));
            if (browse != null) {
                final String bid = browse.optString("browseId", "");
                if (bid.startsWith("UC") && seenArtists.add(bid)) {
                    page.artists.add(new IosgramMusicArtist(ID, bid, title, cleanSub(sub), thumb, "https://music.youtube.com/channel/" + bid));
                    // Parse nested top tracks inside artist Top Result card with fallbackArtist = title
                    // (WEB_REMIX omits artist name on songs directly under the artist card)
                    final JSONArray cardContents = card.optJSONArray("contents");
                    if (cardContents != null) {
                        final ArrayList<JSONObject> nested = new ArrayList<>();
                        findObjectsByKey(cardContents, "musicResponsiveListItemRenderer", nested);
                        for (JSONObject nr : nested) {
                            if (page.tracks.size() >= maxTracks) break;
                            final String nbid = extractBrowseId(nr);
                            if (nbid.startsWith("MPREb_") || nbid.startsWith("VL") || nbid.startsWith("UC")) continue;
                            final IosgramMusicTrack ntr = parseResponsiveSong(nr, title, null);
                            if (ntr != null && seenTracks.add(ntr.trackId)) {
                                page.tracks.add(ntr);
                            }
                        }
                    }
                } else if (bid.startsWith("MPREb_") && seenAlbums.add(bid)) {
                    final String cardArtist = extractArtistFromSub(sub);
                    final IosgramMusicAlbum al = new IosgramMusicAlbum(ID, bid, IosgramMusicAlbum.Kind.ALBUM, title, cardArtist, extractYear(sub), thumb, "https://music.youtube.com/browse/" + bid);
                    page.albums.add(al);
                    final JSONArray cardContents = card.optJSONArray("contents");
                    if (cardContents != null && !TextUtils.isEmpty(cardArtist)) {
                        final ArrayList<JSONObject> nested = new ArrayList<>();
                        findObjectsByKey(cardContents, "musicResponsiveListItemRenderer", nested);
                        for (JSONObject nr : nested) {
                            if (page.tracks.size() >= maxTracks) break;
                            final String nbid = extractBrowseId(nr);
                            if (nbid.startsWith("MPREb_") || nbid.startsWith("VL") || nbid.startsWith("UC")) continue;
                            final IosgramMusicTrack ntr = parseResponsiveSong(nr, cardArtist, title);
                            if (ntr != null && seenTracks.add(ntr.trackId)) {
                                page.tracks.add(ntr);
                            }
                        }
                    }
                } else if (bid.startsWith("VL") && seenPlaylists.add(bid)) {
                    final IosgramMusicAlbum pl = new IosgramMusicAlbum(ID, bid, IosgramMusicAlbum.Kind.PLAYLIST, title, extractArtistFromSub(sub), "", thumb, "https://music.youtube.com/browse/" + bid);
                    page.playlists.add(pl);
                }
            } else if (watch != null) {
                final String vid = watch.optString("videoId", "");
                if (!vid.isEmpty() && seenTracks.add(vid)) {
                    final IosgramMusicTrack tr = new IosgramMusicTrack(ID, vid, title, extractArtistFromSub(sub), null, extractDurationFromSub(sub), thumb, "https://music.youtube.com/watch?v=" + vid);
                    tr.mimeType = "audio/mp4";
                    page.tracks.add(tr);
                }
            }
        }

        // Categorize every musicResponsiveListItemRenderer across shelves by its real navigation target
        final HashMap<String, Integer> trackKeyToIdx = new HashMap<>();
        for (int ti = 0; ti < page.tracks.size(); ti++) {
            final IosgramMusicTrack et = page.tracks.get(ti);
            final String ek = normalizeMatchKey(org.telegram.ui.iosgram.IosgramLyrics.cleanTitle(et.title))
                + "|" + normalizeMatchKey(et.artist);
            if (ek.length() > 1 && !trackKeyToIdx.containsKey(ek)) trackKeyToIdx.put(ek, ti);
        }
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        for (JSONObject r : renderers) {
            final String bid = extractBrowseId(r);
            if (bid.startsWith("MPREb_")) {
                if (page.albums.size() < 10 && seenAlbums.add(bid)) {
                    final IosgramMusicAlbum al = parseAlbumItem(r, bid);
                    if (al != null) page.albums.add(al);
                }
            } else if (bid.startsWith("VL")) {
                if (page.playlists.size() < 10 && seenPlaylists.add(bid)) {
                    final IosgramMusicAlbum pl = parsePlaylistItem(r, bid);
                    if (pl != null) page.playlists.add(pl);
                }
            } else if (bid.startsWith("UC")) {
                if (page.artists.size() < 8 && seenArtists.add(bid)) {
                    final IosgramMusicArtist ar = parseArtistItem(r, bid);
                    if (ar != null) page.artists.add(ar);
                }
            } else if (page.tracks.size() < maxTracks) {
                final IosgramMusicTrack tr = parseResponsiveSong(r, null, null);
                if (tr != null && seenTracks.add(tr.trackId)) {
                    addPreferringAtv(page.tracks, trackKeyToIdx, tr);
                }
            }
        }
    }

    private static String extractBrowseId(JSONObject r) {
        final JSONObject nav = r.optJSONObject("navigationEndpoint");
        final JSONObject browse = nav != null ? nav.optJSONObject("browseEndpoint") : null;
        return browse != null ? browse.optString("browseId", "") : "";
    }

    private static void parseWebRemixSongs(JSONObject root, ArrayList<IosgramMusicTrack> out, int limit) {
        final HashSet<String> seen = new HashSet<>();
        final HashMap<String, Integer> keyToIdx = new HashMap<>();
        for (int i = 0; i < out.size(); i++) {
            final IosgramMusicTrack t = out.get(i);
            seen.add(t.trackId);
            final String k = normalizeMatchKey(org.telegram.ui.iosgram.IosgramLyrics.cleanTitle(t.title))
                + "|" + normalizeMatchKey(t.artist);
            if (k.length() > 1 && !keyToIdx.containsKey(k)) keyToIdx.put(k, i);
        }
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        for (JSONObject r : renderers) {
            if (out.size() >= limit) break;
            final IosgramMusicTrack tr = parseResponsiveSong(r, null, null);
            if (tr != null && seen.add(tr.trackId)) addPreferringAtv(out, keyToIdx, tr);
        }
    }

    private static void parseWebRemixAlbums(JSONObject root, ArrayList<IosgramMusicAlbum> out, int limit) {
        final HashSet<String> seen = new HashSet<>();
        for (IosgramMusicAlbum a : out) seen.add(a.albumId);
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        for (JSONObject r : renderers) {
            if (out.size() >= limit) break;
            final String bid = extractBrowseId(r);
            if (!bid.startsWith("MPREb_") || !seen.add(bid)) continue;
            final IosgramMusicAlbum al = parseAlbumItem(r, bid);
            if (al != null) out.add(al);
        }
    }

    private static void parseWebRemixPlaylists(JSONObject root, ArrayList<IosgramMusicAlbum> out, int limit) {
        final HashSet<String> seen = new HashSet<>();
        for (IosgramMusicAlbum p : out) seen.add(p.albumId);
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        for (JSONObject r : renderers) {
            if (out.size() >= limit) break;
            final String bid = extractBrowseId(r);
            if (!bid.startsWith("VL") || !seen.add(bid)) continue;
            final IosgramMusicAlbum pl = parsePlaylistItem(r, bid);
            if (pl != null) out.add(pl);
        }
    }

    private static void parseWebRemixArtists(JSONObject root, ArrayList<IosgramMusicArtist> out, int limit) {
        final HashSet<String> seen = new HashSet<>();
        for (IosgramMusicArtist a : out) seen.add(a.artistId);
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        for (JSONObject r : renderers) {
            if (out.size() >= limit) break;
            final String bid = extractBrowseId(r);
            if (!bid.startsWith("UC") || !seen.add(bid)) continue;
            final IosgramMusicArtist ar = parseArtistItem(r, bid);
            if (ar != null) out.add(ar);
        }
    }

    private static IosgramMusicAlbum parseAlbumItem(JSONObject r, String browseId) {
        final JSONArray cols = r.optJSONArray("flexColumns");
        if (cols == null || cols.length() == 0) return null;
        final String title = joinRuns(flexRuns(cols.optJSONObject(0)));
        if (TextUtils.isEmpty(title)) return null;
        String artist = "";
        String year = "";
        String releaseType = "";
        if (cols.length() > 1) {
            final JSONArray subRuns = flexRuns(cols.optJSONObject(1));
            if (subRuns != null) {
                for (int i = 0; i < subRuns.length(); i++) {
                    final JSONObject run = subRuns.optJSONObject(i);
                    final String txt = run != null ? run.optString("text", "").trim() : "";
                    if (txt.isEmpty() || "•".equals(txt) || "·".equals(txt)) continue;
                    if ("Album".equalsIgnoreCase(txt) || "Single".equalsIgnoreCase(txt) || "EP".equalsIgnoreCase(txt)) {
                        releaseType = txt;
                    } else if (txt.matches("(19|20)\\d{2}")) {
                        year = txt;
                    } else if (artist.isEmpty()) {
                        artist = txt;
                    }
                }
            }
        }
        final String thumb = extractMusicThumbnail(r.optJSONObject("thumbnail"));
        final IosgramMusicAlbum al = new IosgramMusicAlbum(
            ID, browseId, IosgramMusicAlbum.Kind.ALBUM, title, artist, year, thumb,
            "https://music.youtube.com/browse/" + browseId);
        if (!releaseType.isEmpty()) al.subtitle = releaseType;
        return al;
    }

    private static IosgramMusicAlbum parsePlaylistItem(JSONObject r, String browseId) {
        final JSONArray cols = r.optJSONArray("flexColumns");
        if (cols == null || cols.length() == 0) return null;
        final String title = joinRuns(flexRuns(cols.optJSONObject(0)));
        if (TextUtils.isEmpty(title)) return null;
        String author = "";
        int trackCount = 0;
        String extra = "";
        if (cols.length() > 1) {
            final JSONArray subRuns = flexRuns(cols.optJSONObject(1));
            if (subRuns != null) {
                for (int i = 0; i < subRuns.length(); i++) {
                    final JSONObject run = subRuns.optJSONObject(i);
                    final String txt = run != null ? run.optString("text", "").trim() : "";
                    if (txt.isEmpty() || "•".equals(txt) || "·".equals(txt) || "Playlist".equalsIgnoreCase(txt) || "Community playlist".equalsIgnoreCase(txt)) {
                        continue;
                    }
                    final String low = txt.toLowerCase(Locale.ROOT);
                    if (low.contains("song") || low.contains("track") || low.contains("трек") || low.contains("видео")) {
                        trackCount = YouTubeProvider.parseFirstInt(txt);
                    } else if (low.contains("view") || low.contains("просмотр")) {
                        extra = txt;
                    } else if (author.isEmpty()) {
                        author = txt;
                    }
                }
            }
        }
        final String thumb = extractMusicThumbnail(r.optJSONObject("thumbnail"));
        final IosgramMusicAlbum pl = new IosgramMusicAlbum(
            ID, browseId, IosgramMusicAlbum.Kind.PLAYLIST, title, author, "", thumb,
            "https://music.youtube.com/browse/" + browseId);
        pl.trackCount = trackCount;
        pl.subtitle = extra;
        return pl;
    }

    private static IosgramMusicArtist parseArtistItem(JSONObject r, String browseId) {
        final JSONArray cols = r.optJSONArray("flexColumns");
        if (cols == null || cols.length() == 0) return null;
        final String name = joinRuns(flexRuns(cols.optJSONObject(0)));
        if (TextUtils.isEmpty(name)) return null;
        String sub = "";
        if (cols.length() > 1) {
            sub = cleanSub(joinRuns(flexRuns(cols.optJSONObject(1))));
        }
        final String thumb = extractMusicThumbnail(r.optJSONObject("thumbnail"));
        return new IosgramMusicArtist(ID, browseId, name, sub, thumb, "https://music.youtube.com/channel/" + browseId);
    }

    private static void parseBrowseHeader(JSONObject root, IosgramMusicAlbum album) {
        final ArrayList<JSONObject> headers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveHeaderRenderer", headers);
        findObjectsByKey(root, "musicDetailHeaderRenderer", headers);
        if (headers.isEmpty()) return;
        final JSONObject h = headers.get(0);
        final String hTitle = joinRuns(optRuns(h.optJSONObject("title")));
        if (!TextUtils.isEmpty(hTitle)) album.title = hTitle;
        String hArtist = joinRuns(optRuns(h.optJSONObject("straplineTextOne")));
        final String sub = joinRuns(optRuns(h.optJSONObject("subtitle")));
        if (TextUtils.isEmpty(hArtist) && !TextUtils.isEmpty(sub)) {
            hArtist = extractArtistFromSub(sub);
        }
        if (!TextUtils.isEmpty(hArtist)) album.artist = hArtist;
        final String yr = extractYear(sub);
        if (!TextUtils.isEmpty(yr)) album.year = yr;
        final String secSub = joinRuns(optRuns(h.optJSONObject("secondSubtitle")));
        if (!TextUtils.isEmpty(secSub)) {
            album.subtitle = secSub;
            final Matcher sm = Pattern.compile("(\\d+)\\s+(?:song|track|трек)", Pattern.CASE_INSENSITIVE).matcher(secSub);
            if (sm.find()) {
                album.trackCount = YouTubeProvider.parseFirstInt(sm.group(1));
            }
        }
        final JSONObject descObj = h.optJSONObject("description");
        if (descObj != null) {
            final JSONObject shelf = descObj.optJSONObject("musicDescriptionShelfRenderer");
            final String d = shelf != null ? joinRuns(optRuns(shelf.optJSONObject("description"))) : joinRuns(optRuns(descObj));
            if (!TextUtils.isEmpty(d)) album.description = d;
        }
        final String hThumb = extractMusicThumbnail(h.optJSONObject("thumbnail"));
        if (!TextUtils.isEmpty(hThumb)) album.coverUrl = hThumb;
        if (album.albumId != null && album.albumId.startsWith("VL")) {
            album.kind = IosgramMusicAlbum.Kind.PLAYLIST;
        }
    }

    private static void collectMusicResponsiveItems(JSONObject root, IosgramMusicAlbum album) {
        final HashSet<String> seen = new HashSet<>();
        for (IosgramMusicTrack existing : album.tracks) seen.add(existing.trackId);
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        int num = album.tracks.size() + 1;
        for (JSONObject r : renderers) {
            final IosgramMusicTrack tr = parseResponsiveSong(r, album.isPlaylist() ? null : album.artist, album.isPlaylist() ? null : album.title);
            if (tr != null && seen.add(tr.trackId)) {
                if (TextUtils.isEmpty(tr.coverUrl)) tr.coverUrl = album.coverUrl;
                tr.trackNum = num++;
                album.tracks.add(tr);
            }
        }
    }

    private static IosgramMusicTrack parseResponsiveSong(JSONObject r, String fallbackArtist, String fallbackAlbum) {
        if (r == null) return null;
        String videoId = "";
        final JSONObject playlistData = r.optJSONObject("playlistItemData");
        if (playlistData != null) {
            videoId = playlistData.optString("videoId", "");
        }
        if (TextUtils.isEmpty(videoId)) {
            final ArrayList<JSONObject> watchEndpoints = new ArrayList<>();
            findObjectsByKey(r, "watchEndpoint", watchEndpoints);
            for (JSONObject we : watchEndpoints) {
                final String vid = we.optString("videoId", "");
                if (!TextUtils.isEmpty(vid)) {
                    videoId = vid;
                    break;
                }
            }
        }
        if (TextUtils.isEmpty(videoId)) return null;
        final JSONArray cols = r.optJSONArray("flexColumns");
        if (cols == null || cols.length() == 0) return null;
        final String title = joinRuns(flexRuns(cols.optJSONObject(0)));
        if (TextUtils.isEmpty(title)) return null;

        String artist = fallbackArtist != null ? fallbackArtist : "";
        String album = fallbackAlbum != null ? fallbackAlbum : "";
        int durationSec = 0;

        for (int c = 1; c < cols.length(); c++) {
            final JSONArray runs = flexRuns(cols.optJSONObject(c));
            if (runs == null) continue;
            for (int i = 0; i < runs.length(); i++) {
                final JSONObject run = runs.optJSONObject(i);
                if (run == null) continue;
                final String rawTxt = run.optString("text", "").trim();
                if (rawTxt.isEmpty()) continue;
                final JSONObject nav = run.optJSONObject("navigationEndpoint");
                final JSONObject browse = nav != null ? nav.optJSONObject("browseEndpoint") : null;
                final String bid = browse != null ? browse.optString("browseId", "") : "";
                final String[] chunks = (rawTxt.indexOf('•') >= 0 || rawTxt.indexOf('·') >= 0) && bid.isEmpty()
                    ? rawTxt.split("[•·]") : new String[]{rawTxt};
                for (String chunk : chunks) {
                    final String txt = chunk.trim();
                    if (txt.isEmpty() || "•".equals(txt) || "·".equals(txt) || "&".equals(txt) || ",".equals(txt)
                        || "Song".equalsIgnoreCase(txt) || "Video".equalsIgnoreCase(txt) || "Episode".equalsIgnoreCase(txt)
                        || "Podcast".equalsIgnoreCase(txt) || "Single".equalsIgnoreCase(txt)) continue;
                    final int parsedDur = parseColonDuration(txt);
                    if (parsedDur > 0) {
                        durationSec = parsedDur;
                        continue;
                    }
                    final String low = txt.toLowerCase(Locale.ROOT);
                    if (low.contains(" play") || low.contains(" view") || low.contains("прослуш") || low.contains("просмотр")) continue;
                    if (bid.startsWith("MPREb_")) {
                        album = txt;
                    } else if (bid.startsWith("UC")) {
                        artist = artist.isEmpty() || artist.equals(fallbackArtist) ? txt : (artist + ", " + txt);
                    } else if (artist.isEmpty()) {
                        artist = txt;
                    }
                }
            }
        }
        final JSONArray fixedCols = r.optJSONArray("fixedColumns");
        if (durationSec <= 0 && fixedCols != null) {
            for (int f = 0; f < fixedCols.length() && durationSec <= 0; f++) {
                final JSONObject fc = fixedCols.optJSONObject(f);
                final JSONObject fcRenderer = fc != null ? fc.optJSONObject("musicResponsiveListItemFixedColumnRenderer") : null;
                final JSONObject txtObj = fcRenderer != null ? fcRenderer.optJSONObject("text") : null;
                final String durTxt = txtObj != null ? joinRuns(optRuns(txtObj)) : "";
                final int d = parseColonDuration(durTxt);
                if (d > 0) {
                    durationSec = d;
                } else if (txtObj != null) {
                    final JSONObject acc = txtObj.optJSONObject("accessibility");
                    final JSONObject accData = acc != null ? acc.optJSONObject("accessibilityData") : null;
                    if (accData != null) durationSec = parseAccessibilityDuration(accData.optString("label", ""));
                }
            }
        }
        if (durationSec <= 0) {
            final JSONObject flex0 = cols.optJSONObject(0);
            final JSONObject f0r = flex0 != null ? flex0.optJSONObject("musicResponsiveListItemFlexColumnRenderer") : null;
            final JSONObject f0t = f0r != null ? f0r.optJSONObject("text") : null;
            final JSONObject acc = f0t != null ? f0t.optJSONObject("accessibility") : null;
            final JSONObject accData = acc != null ? acc.optJSONObject("accessibilityData") : null;
            if (accData != null) {
                durationSec = parseAccessibilityDuration(accData.optString("label", ""));
            }
        }
        if (durationSec <= 0) {
            final JSONObject acc = r.optJSONObject("accessibility");
            final JSONObject accData = acc != null ? acc.optJSONObject("accessibilityData") : null;
            if (accData != null) {
                durationSec = parseAccessibilityDuration(accData.optString("label", ""));
            }
        }
        final String thumb = extractMusicThumbnail(r.optJSONObject("thumbnail"));
        final IosgramMusicTrack tr = new IosgramMusicTrack(
            ID, videoId, title, artist, album, durationSec,
            thumb, "https://music.youtube.com/watch?v=" + videoId);
        tr.mimeType = "audio/mp4";
        // Flag official music video (OMV) / user-generated video (UGC) so we prefer ATV album audio
        final String mvType = extractMusicVideoType(r);
        if ("MUSIC_VIDEO_TYPE_OMV".equals(mvType) || "MUSIC_VIDEO_TYPE_UGC".equals(mvType)) {
            tr.isMusicVideo = true;
        } else if (TextUtils.isEmpty(mvType) && thumb != null && thumb.contains("i.ytimg.com") && TextUtils.isEmpty(album)) {
            tr.isMusicVideo = true;
        }
        return tr;
    }

    private static String extractMusicVideoType(JSONObject r) {
        if (r == null) return "";
        final ArrayList<JSONObject> cfgs = new ArrayList<>();
        findObjectsByKey(r, "watchEndpointMusicConfig", cfgs);
        for (JSONObject c : cfgs) {
            final String t = c.optString("musicVideoType", "");
            if (!TextUtils.isEmpty(t)) return t;
        }
        return "";
    }

    private static int parseAccessibilityDuration(String label) {
        if (TextUtils.isEmpty(label)) return 0;
        final int col = extractDurationFromSub(label);
        if (col > 0) return col;
        Matcher m = ACCESS_DUR_EN_RE.matcher(label);
        if (!m.find()) m = ACCESS_DUR_RU_RE.matcher(label);
        else {
            return parseHmsGroups(m);
        }
        if (m.find()) return parseHmsGroups(m);
        return 0;
    }

    private static int parseHmsGroups(Matcher m) {
        try {
            final int h = m.group(1) != null ? Integer.parseInt(m.group(1)) : 0;
            final int min = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;
            final int s = m.group(3) != null ? Integer.parseInt(m.group(3)) : 0;
            final int total = h * 3600 + min * 60 + s;
            return total > 0 && total < 86400 ? total : 0;
        } catch (NumberFormatException ignore) {
            return 0;
        }
    }

    private static String cleanSub(String raw) {
        if (TextUtils.isEmpty(raw)) return "";
        return raw.replaceFirst("(?i)^(?:Artist|Profile|Song|Album|Playlist|Single|EP|User|Channel)\\s*[•·]\\s*", "")
            .replaceAll("\\s*[•·]\\s*", ", ")
            .trim();
    }

    private static String extractArtistFromSub(String raw) {
        final String cleaned = cleanSub(raw);
        if (cleaned.isEmpty()) return "";
        final String[] parts = cleaned.split("[•·]");
        for (String p : parts) {
            final String t = p.trim();
            if (t.isEmpty() || t.matches("(19|20)\\d{2}") || parseColonDuration(t) > 0) continue;
            if ("Album".equalsIgnoreCase(t) || "Single".equalsIgnoreCase(t) || "EP".equalsIgnoreCase(t) || "Playlist".equalsIgnoreCase(t)) continue;
            return t;
        }
        return "";
    }

    private static String extractYear(String raw) {
        if (TextUtils.isEmpty(raw)) return "";
        final Matcher m = Pattern.compile("\\b(19|20)\\d{2}\\b").matcher(raw);
        return m.find() ? m.group() : "";
    }

    private static int extractDurationFromSub(String raw) {
        if (TextUtils.isEmpty(raw)) return 0;
        final Matcher m = Pattern.compile("\\b(\\d{1,2}:\\d{2}(?::\\d{2})?)\\b").matcher(raw);
        return m.find() ? parseColonDuration(m.group(1)) : 0;
    }

    static int parseColonDuration(String txt) {
        if (TextUtils.isEmpty(txt)) return 0;
        final String clean = txt.trim();
        if (!clean.matches("\\d{1,2}:\\d{2}(:\\d{2})?")) return 0;
        final String[] parts = clean.split(":");
        try {
            if (parts.length == 2) {
                return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
            } else if (parts.length == 3) {
                return Integer.parseInt(parts[0]) * 3600 + Integer.parseInt(parts[1]) * 60 + Integer.parseInt(parts[2]);
            }
        } catch (NumberFormatException ignore) {
        }
        return 0;
    }

    private static JSONArray flexRuns(JSONObject flexCol) {
        if (flexCol == null) return null;
        final JSONObject r = flexCol.optJSONObject("musicResponsiveListItemFlexColumnRenderer");
        return r != null ? optRuns(r.optJSONObject("text")) : null;
    }

    static JSONArray optRuns(JSONObject textObj) {
        return textObj != null ? textObj.optJSONArray("runs") : null;
    }

    static String joinRuns(JSONArray runs) {
        if (runs == null) return "";
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < runs.length(); i++) {
            final JSONObject r = runs.optJSONObject(i);
            if (r != null) sb.append(r.optString("text", ""));
        }
        return sb.toString().trim();
    }

    private static String extractMusicThumbnail(JSONObject thumbContainer) {
        if (thumbContainer == null) return null;
        final JSONObject mtr = thumbContainer.optJSONObject("musicThumbnailRenderer");
        final JSONObject inner = mtr != null ? mtr.optJSONObject("thumbnail") : thumbContainer;
        return bestThumbnail(inner);
    }

    static String bestThumbnail(JSONObject inner) {
        if (inner == null) return null;
        final JSONArray arr = inner.optJSONArray("thumbnails");
        if (arr == null || arr.length() == 0) return null;
        // Prefer high-res entry (up to ~1200px wide) without corrupting signed/cropped FIFE artist URLs
        JSONObject chosen = arr.optJSONObject(arr.length() - 1);
        for (int i = arr.length() - 1; i >= 0; i--) {
            final JSONObject o = arr.optJSONObject(i);
            if (o == null || TextUtils.isEmpty(o.optString("url", null))) continue;
            chosen = o;
            final int w = o.optInt("width", 0);
            if (w >= 400 && w <= 1200) break;
        }
        String url = chosen != null ? chosen.optString("url", null) : null;
        if (url != null) {
            url = url.trim();
            if (url.startsWith("//")) url = "https:" + url;
            // Only normalize simple unsignatured =wN-hM(-p)?(-l90)?(-rj)? suffixes; never strip -fcrop64/-k-no/-nd tokens
            if (url.contains("googleusercontent.com") && !url.contains("fcrop64") && !url.contains("-k-no")) {
                if (url.matches(".*=w\\d+-h\\d+-p(?:-l\\d+)?(?:-rj)?$")) {
                    url = url.replaceFirst("=w\\d+-h\\d+-p(?:-l\\d+)?(?:-rj)?$", "=w600-h600-p-l90-rj");
                } else {
                    url = url.replaceFirst("=w\\d+-h\\d+(?:-l\\d+)?(?:-rj)?$", "=w600-h600-l90-rj");
                }
            }
        }
        return url;
    }

    static void findObjectsByKey(Object node, String targetKey, ArrayList<JSONObject> out) {
        if (node instanceof JSONObject) {
            final JSONObject obj = (JSONObject) node;
            if (obj.has(targetKey)) {
                final JSONObject match = obj.optJSONObject(targetKey);
                if (match != null) out.add(match);
            }
            final Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                final String k = keys.next();
                if (!targetKey.equals(k)) {
                    findObjectsByKey(obj.opt(k), targetKey, out);
                }
            }
        } else if (node instanceof JSONArray) {
            final JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) {
                findObjectsByKey(arr.opt(i), targetKey, out);
            }
        }
    }

    // ---- Public local download helpers (used by IosgramAssistantDownloader, zero external server) ----

    /** Extracts the 11-char YouTube video ID from watch/youtu.be/shorts/embed/live URLs, or null. */
    public static String extractVideoId(String url) {
        if (TextUtils.isEmpty(url)) return null;
        final Matcher m = VIDEO_ID_RE.matcher(url);
        return m.find() ? m.group(1) : null;
    }

    /** Resolved YouTube download streams (progressive muxed and/or adaptive video + audio for local MediaMuxer). */
    public static final class YouTubeMedia {
        public String videoUrl = "";
        public String audioUrl = "";
        public String muxedUrl = "";
        public String audioMime = "audio/mp4";
        public String title = "";
        public String author = "";
        public int height;
        public int durationSec;
        public final Map<String, String> headers = new HashMap<>();
        public boolean omitDefaultUserAgent;
        public String clientId = "";
        public String trail = "";
        public String error = "";
        public boolean hasNetworkError;

        public boolean hasPlayable(boolean audioOnly) {
            if (audioOnly) return !audioUrl.isEmpty() || !muxedUrl.isEmpty();
            return (!videoUrl.isEmpty() && !audioUrl.isEmpty()) || !muxedUrl.isEmpty();
        }
    }

    /**
     * Resolves direct YouTube audio and/or video download URLs locally using the same multi-profile
     * InnerTube chain as music playback (plus optional Piped/Invidious fallback).
     */
    public static YouTubeMedia resolveYouTubeMediaForDownload(String videoId, String token, boolean audioOnly) {
        return resolveYouTubeMediaForDownload(videoId, token, audioOnly, null);
    }

    /**
     * Resolves direct YouTube audio and/or video download URLs locally using the same multi-profile
     * InnerTube chain as music playback (plus optional Piped fallback), skipping any client IDs
     * already tried in {@code skipClients}.
     */
    public static YouTubeMedia resolveYouTubeMediaForDownload(String videoId, String token, boolean audioOnly,
                                                              java.util.Set<String> skipClients) {
        final YouTubeMedia out = new YouTubeMedia();
        if (TextUtils.isEmpty(videoId)) {
            out.error = "Invalid YouTube video ID";
            return out;
        }
        final String tok = !TextUtils.isEmpty(token) ? token : IosgramMusicProviders.getToken(ID);
        final boolean hasSkips = skipClients != null && !skipClients.isEmpty();

        // Fast path for audio-only (first attempt only): reuse proven audio resolver
        if (audioOnly && !hasSkips) {
            try {
                final IosgramMusicTrack meta = fetchSingleVideoTrack(YouTubeProvider.ID, videoId, tok);
                if (meta != null) {
                    out.title = meta.title == null ? "" : meta.title;
                    out.author = meta.artist == null ? "" : meta.artist;
                    out.durationSec = meta.durationSec;
                }
            } catch (Throwable ignore) {}
            try {
                final IosgramMusicStream st = resolveYouTubeAudioStream(videoId, tok, YouTubeProvider.ID);
                out.trail = sLastStreamTrail == null ? "" : sLastStreamTrail;
                if (st != null && !TextUtils.isEmpty(st.streamUrl) && !st.isHls) {
                    if (st.isMuxedVideoAudio) out.muxedUrl = st.streamUrl;
                    else out.audioUrl = st.streamUrl;
                    out.audioMime = TextUtils.isEmpty(st.mimeType) ? "audio/mp4" : st.mimeType;
                    out.omitDefaultUserAgent = st.omitDefaultUserAgent;
                    out.clientId = st.resolvedClientProfile == null ? "" : st.resolvedClientProfile;
                    if (st.headers != null) out.headers.putAll(st.headers);
                    if (st.knownDurationSec > 0 && out.durationSec <= 0) out.durationSec = st.knownDurationSec;
                    return out;
                }
            } catch (Throwable e) {
                out.error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                out.trail = sLastStreamTrail == null ? "" : sLastStreamTrail;
                if (out.trail.contains("NET_") || out.trail.contains("PROBE_0") || out.error.toLowerCase(Locale.US).contains("timeout")) {
                    out.hasNetworkError = true;
                }
            }
            if (out.hasPlayable(true)) return out;
            if (out.error.toLowerCase(Locale.US).contains("blocked external http")) return out;
            // Fall through to InnerTube scan if audio resolver only returned HLS
        }

        final boolean byeDpi = org.telegram.ui.iosgram.IosgramDpiBypass.isByeDpiActive();
        final long startMs = SystemClock.elapsedRealtime();
        final long deadline = startMs + (byeDpi ? 38_000L : 26_000L);
        final int probeMs = byeDpi ? 4_200 : 2_600;
        final StringBuilder trail = new StringBuilder();
        String visitorData = ensureVisitorData(false, byeDpi ? 3_500 : 2_800);
        trail.append(TextUtils.isEmpty(visitorData) ? "vd=none" : "vd=ok");

        // Try each InnerTube client profile directly for video (adaptive H.264 + AAC and/or muxed MP4)
        for (PlayerProfile prof : ALL_PROFILES) {
            if (hasSkips && skipClients.contains(prof.id)) continue;
            final long rem = deadline - SystemClock.elapsedRealtime();
            if (rem < 2000L) {
                trail.append(" | BUDGET_END");
                break;
            }
            if (prof.requireVisitorData && TextUtils.isEmpty(visitorData)) {
                trail.append(" | ").append(prof.id).append(":skip(no_vd)");
                continue;
            }
            final int callTimeout = (int) Math.min(byeDpi ? 6_500L : 4_800L, Math.max(2_200L, rem - 500L));
            try {
                final String cpn = generateCpn();
                final JSONObject req = buildPlayerRequest(videoId, prof, visitorData, cpn);
                final Map<String, String> h = buildProfileHeaders(prof, visitorData);
                final String primaryBase = prof.useMusicEndpoint ? YTM_API : YT_API;
                IosgramMusicNet.Response resp;
                try {
                    resp = IosgramMusicNet.postWithStatus(
                        primaryBase + "player?prettyPrint=false", "application/json", req.toString(), h, callTimeout, 1_800_000);
                } catch (IOException netEx) {
                    if (!prof.useMusicEndpoint) {
                        resp = IosgramMusicNet.postWithStatus(
                            YTM_API + "player?prettyPrint=false", "application/json", req.toString(), h, Math.min(callTimeout, 3500), 1_800_000);
                    } else {
                        throw netEx;
                    }
                }
                if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
                    trail.append(" | ").append(prof.id).append(":HTTP_").append(resp.code);
                    continue;
                }
                final JSONObject root = new JSONObject(resp.body);
                captureVisitorDataFromJson(root);
                final JSONObject vd = root.optJSONObject("videoDetails");
                if (vd != null) {
                    final String t = vd.optString("title", "").trim();
                    if (!t.isEmpty() && out.title.isEmpty()) out.title = t;
                    String a = vd.optString("author", "").trim();
                    if (a.endsWith(" - Topic")) a = a.substring(0, a.length() - 8).trim();
                    if (!a.isEmpty() && out.author.isEmpty()) out.author = a;
                    final int d = YouTubeProvider.parseFirstInt(vd.optString("lengthSeconds", "0"));
                    if (d > 0 && out.durationSec <= 0) out.durationSec = d;
                }
                final JSONObject sd = root.optJSONObject("streamingData");
                if (sd == null) {
                    final JSONObject ps = root.optJSONObject("playabilityStatus");
                    final String st = ps != null ? ps.optString("status", "NO_STREAM") : "NO_STREAM";
                    trail.append(" | ").append(prof.id).append(':').append(st);
                    if (out.error.isEmpty() && ps != null) out.error = ps.optString("reason", st);
                    continue;
                }

                // 1) Pick best adaptive H.264 MP4 video (prefer 720p, up to 1080p if <= 62 MB) & AAC MP4 audio (<= 20 MB)
                String bestVid = "";
                int bestVidH = 0;
                int bestVidScore = -1;
                String bestAud = "";
                int bestAudScore = -1;
                String bestAudMime = "audio/mp4";
                final JSONArray adaptive = sd.optJSONArray("adaptiveFormats");
                if (adaptive != null) {
                    for (int i = 0; i < adaptive.length(); i++) {
                        final JSONObject f = adaptive.optJSONObject(i);
                        if (f == null) continue;
                        final String u = f.optString("url", "");
                        final String mime = f.optString("mimeType", "").toLowerCase(Locale.US);
                        if (TextUtils.isEmpty(u)) continue;
                        if (prof.allowMuxedProgressive && N_PARAM_RE.matcher(u).find()) continue;
                        long cl = -1L;
                        try { cl = Long.parseLong(f.optString("contentLength", "-1")); } catch (Throwable ignore) {}
                        if (mime.startsWith("video/mp4") && mime.contains("avc1")) {
                            final int height = f.optInt("height", 0);
                            if (height <= 0 || height > 1080) continue;
                            if (cl > 62L * 1024L * 1024L) continue;
                            if (height > 720 && cl > 48L * 1024L * 1024L) continue;
                            final int score = (height == 720 ? 1000 : (height == 1080 ? 900 : (height == 480 ? 700 : height)));
                            if (score > bestVidScore) {
                                bestVidScore = score;
                                bestVid = u;
                                bestVidH = height;
                            }
                        } else if (mime.startsWith("audio/mp4") || (audioOnly && mime.startsWith("audio/"))) {
                            if (cl > 20L * 1024L * 1024L) continue;
                            final int kbps = Math.max(f.optInt("averageBitrate", 0), f.optInt("bitrate", 0)) / 1000;
                            final int score = kbps + (mime.contains("mp4") ? 80 : 0);
                            if (score > bestAudScore) {
                                bestAudScore = score;
                                bestAud = u;
                                bestAudMime = mime.contains("webm") ? "audio/webm" : "audio/mp4";
                            }
                        }
                    }
                }

                // 2) Pick best progressive muxed MP4 with audio (itag 22 = 720p, itag 18 = 360p)
                String bestMux = "";
                int bestMuxH = 0;
                int bestMuxScore = -1;
                final JSONArray formats = sd.optJSONArray("formats");
                if (formats != null) {
                    for (int i = 0; i < formats.length(); i++) {
                        final JSONObject f = formats.optJSONObject(i);
                        if (f == null) continue;
                        final String u = f.optString("url", "");
                        final String mime = f.optString("mimeType", "").toLowerCase(Locale.US);
                        if (TextUtils.isEmpty(u) || !mime.contains("mp4") || N_PARAM_RE.matcher(u).find()) continue;
                        final boolean hasAudio = f.has("audioSampleRate") || f.has("audioQuality")
                            || f.optInt("audioChannels", 0) > 0 || mime.contains("mp4a");
                        if (!hasAudio) continue;
                        long cl = -1L;
                        try { cl = Long.parseLong(f.optString("contentLength", "-1")); } catch (Throwable ignore) {}
                        if (cl > 82L * 1024L * 1024L) continue;
                        final int height = f.optInt("height", 360);
                        final int itag = f.optInt("itag", 0);
                        final int score = (itag == 22 ? 1200 : (itag == 18 ? 600 : height));
                        if (score > bestMuxScore) {
                            bestMuxScore = score;
                            bestMux = u;
                            bestMuxH = height;
                        }
                    }
                }

                final String mediaUa = prof.omitMediaUa ? null : prof.userAgent;
                boolean ok = false;
                if (!audioOnly && !bestVid.isEmpty() && !bestAud.isEmpty() && bestMuxH < bestVidH) {
                    final String vu = appendCpn(bestVid, cpn);
                    final String au = appendCpn(bestAud, cpn);
                    final int pv = probeStreamUrl(vu, mediaUa, prof.omitMediaUa, prof.verifySecondRange, probeMs);
                    int pa = pv == 200 ? probeStreamUrl(au, mediaUa, prof.omitMediaUa, false, probeMs) : 0;
                    if (pv == 200 && pa == 0) {
                        pa = probeStreamUrl(au, mediaUa, prof.omitMediaUa, false, probeMs + 1_500);
                    }
                    if (pv == 200 && pa == 200) {
                        out.videoUrl = vu;
                        out.audioUrl = au;
                        out.audioMime = bestAudMime;
                        out.height = bestVidH;
                        if (!bestMux.isEmpty()) out.muxedUrl = appendCpn(bestMux, cpn);
                        ok = true;
                        trail.append(" | ").append(prof.id).append(":OK_DASH_").append(bestVidH).append('p');
                    } else {
                        trail.append(" | ").append(prof.id).append(":DASH_P").append(pv).append('/').append(pa);
                    }
                }
                if (!ok && !bestMux.isEmpty()) {
                    final String mu = appendCpn(bestMux, cpn);
                    final int pm = probeStreamUrl(mu, mediaUa, prof.omitMediaUa, prof.verifySecondRange, probeMs);
                    if (pm == 200) {
                        out.muxedUrl = mu;
                        out.height = bestMuxH;
                        ok = true;
                        trail.append(" | ").append(prof.id).append(":OK_MUX_").append(bestMuxH).append('p');
                    } else {
                        trail.append(" | ").append(prof.id).append(":MUX_P").append(pm);
                    }
                }
                if (!ok && audioOnly && !bestAud.isEmpty()) {
                    final String au = appendCpn(bestAud, cpn);
                    final int pa = probeStreamUrl(au, mediaUa, prof.omitMediaUa, prof.verifySecondRange, probeMs);
                    if (pa == 200) {
                        out.audioUrl = au;
                        out.audioMime = bestAudMime;
                        ok = true;
                        trail.append(" | ").append(prof.id).append(":OK_AUD");
                    }
                }
                if (ok) {
                    out.omitDefaultUserAgent = prof.omitMediaUa;
                    out.clientId = prof.id;
                    if (!prof.omitMediaUa) {
                        out.headers.put("User-Agent", prof.userAgent);
                        out.headers.put("Accept", "*/*");
                    }
                    out.trail = trail.toString();
                    return out;
                }
            } catch (IOException ioe) {
                out.hasNetworkError = true;
                trail.append(" | ").append(prof.id).append(":NET_").append(ioe.getClass().getSimpleName());
                if (out.error.isEmpty()) out.error = ioe.getClass().getSimpleName();
            } catch (Throwable t) {
                trail.append(" | ").append(prof.id).append(":ERR_").append(t.getClass().getSimpleName());
            }
        }

        // Piped fallback (custom URL first if configured, then public instances)
        if (hasSkips && skipClients.contains("PIPED")) {
            out.trail = trail.toString();
            return out;
        }
        final ArrayList<String> pipedBases = new ArrayList<>();
        if (!TextUtils.isEmpty(tok) && (tok.trim().startsWith("https://") || tok.trim().startsWith("http://"))) {
            pipedBases.add(tok.trim());
        }
        for (int i = 0; i < Math.min(4, PIPED_INSTANCES.length); i++) pipedBases.add(PIPED_INSTANCES[i]);
        for (String base : pipedBases) {
            try {
                final String b = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
                final String raw = IosgramMusicNet.get(b + "/streams/" + IosgramMusicNet.enc(videoId), null, 3000, 1_000_000);
                if (TextUtils.isEmpty(raw)) continue;
                final JSONObject root = new JSONObject(raw);
                if (out.title.isEmpty()) out.title = root.optString("title", "").trim();
                if (out.author.isEmpty()) out.author = root.optString("uploader", "").trim();
                if (out.durationSec <= 0) out.durationSec = Math.max(0, root.optInt("duration", 0));
                final JSONArray vArr = root.optJSONArray("videoStreams");
                final JSONArray aArr = root.optJSONArray("audioStreams");
                String pMux = "", pVid = "", pAud = "";
                int pMuxH = 0, pVidH = 0;
                if (vArr != null) {
                    for (int i = 0; i < vArr.length(); i++) {
                        final JSONObject vs = vArr.optJSONObject(i);
                        if (vs == null) continue;
                        final String u = vs.optString("url", "");
                        final String mime = vs.optString("mimeType", "").toLowerCase(Locale.US);
                        final String codec = vs.optString("codec", "").toLowerCase(Locale.US);
                        final int h = vs.optInt("height", 0);
                        final boolean vOnly = vs.optBoolean("videoOnly", false);
                        if (TextUtils.isEmpty(u) || !mime.contains("mp4") || h <= 0 || h > 1080) continue;
                        if (!vOnly && h > pMuxH) { pMuxH = h; pMux = u; }
                        else if (vOnly && (codec.isEmpty() || codec.contains("avc")) && h <= 720 && h > pVidH) { pVidH = h; pVid = u; }
                    }
                }
                if (aArr != null) {
                    int bestBr = -1;
                    for (int i = 0; i < aArr.length(); i++) {
                        final JSONObject as = aArr.optJSONObject(i);
                        if (as == null) continue;
                        final String u = as.optString("url", "");
                        final String mime = as.optString("mimeType", "").toLowerCase(Locale.US);
                        final int br = as.optInt("bitrate", 0) + (mime.contains("mp4") ? 30_000 : 0);
                        if (!TextUtils.isEmpty(u) && mime.contains("mp4") && br > bestBr) {
                            bestBr = br; pAud = u;
                        }
                    }
                }
                if (!pMux.isEmpty()) { out.muxedUrl = pMux; out.height = pMuxH; }
                if (!pVid.isEmpty() && !pAud.isEmpty()) { out.videoUrl = pVid; out.audioUrl = pAud; if (pVidH > out.height) out.height = pVidH; }
                else if (audioOnly && !pAud.isEmpty()) { out.audioUrl = pAud; }
                if (out.hasPlayable(audioOnly)) {
                    out.clientId = "PIPED";
                    out.trail = trail + " | PIPED:OK";
                    return out;
                }
            } catch (Throwable ignore) {}
        }

        out.trail = trail.toString();
        return out;
    }
}
