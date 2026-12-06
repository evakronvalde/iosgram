package org.telegram.ui.iosgram.music;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.iosgram.IosgramMusicBots;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Native YouTube Music InnerTube HTTP provider ({@code music.youtube.com/youtubei/v1/*}).
 * Features a 6-tier direct audio resolver ({@code ANDROID_VR} → {@code IOS} → {@code ANDROID_MUSIC}
 * → {@code TVHTML5_SIMPLY_EMBEDDED_PLAYER} → Piped API → Invidious API), RFC-accurate
 * {@code SAPISIDHASH} cookie authorization when provided, and parallel/budgeted album search
 * so results return cleanly inside the federated search window.
 */
public final class YouTubeMusicProvider implements IosgramMusicProvider {

    public static final String ID = "ytmusic";
    static final String YTM_API = "https://music.youtube.com/youtubei/v1/";
    static final String YT_API = "https://www.youtube.com/youtubei/v1/";

    private static final String WEB_REMIX_VERSION = "1.20261102.01.00";
    private static final String PARAMS_SONGS = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D";
    private static final String PARAMS_ALBUMS = "EgWKAQIYAWoKEAkQBRAKEAMQBA%3D%3D";

    static final String ANDROID_VR_VERSION = "1.65.10";
    static final String ANDROID_VR_UA = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
    static final String IOS_VERSION = "20.45.2";
    static final String IOS_UA = "com.google.ios.youtube/20.45.2 (iPhone16,2; U; CPU iOS 18_5 like Mac OS X;)";
    static final String ANDROID_MUSIC_VERSION = "8.12.53";
    static final String ANDROID_MUSIC_UA = "com.google.android.apps.youtube.music/8.12.53 (Linux; U; Android 15; en_US; SM-A556E Build/AP3A.240905.015.A2) gzip";
    static final String TV_EMBED_UA = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version";

    static final Pattern VIDEO_ID_RE = Pattern.compile("(?:v=|youtu\\.be/|shorts/|embed/|live/)([a-zA-Z0-9_-]{11})");
    static final Pattern LIST_ID_RE = Pattern.compile("[?&]list=([a-zA-Z0-9_-]+)");
    private static final Pattern BROWSE_ID_RE = Pattern.compile("music\\.youtube\\.com/browse/(MPREb_[a-zA-Z0-9_-]+|VL[a-zA-Z0-9_-]+)");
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
            Capability.RESOLVE_URL,
            Capability.NO_AUTH_REQUIRED,
            Capability.OPTIONAL_AUTH,
            Capability.HIGH_BITRATE,
            Capability.HLS_STREAMS
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return russian
            ? "Работает без ключа. По желанию укажите Cookie (SAPISID=...) или URL своего сервера Piped / Invidious (https://...)."
            : "Works without a token. Optionally supply a YouTube Cookie (SAPISID=...) or custom Piped / Invidious URL (https://...).";
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("music.youtube.com/");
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

    private Map<String, String> webRemixHeaders(String token) {
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
        h.put("Origin", "https://music.youtube.com");
        h.put("Referer", "https://music.youtube.com/");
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
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(query)) return page;
        final int trackLimit = Math.max(5, Math.min(35, limit));
        final long startMs = android.os.SystemClock.elapsedRealtime();
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webRemixContext());
            req.put("query", query);
            req.put("params", PARAMS_SONGS);
            final String songsRaw = IosgramMusicNet.post(
                YTM_API + "search?prettyPrint=false", "application/json", req.toString(),
                webRemixHeaders(token), 5500, 1_800_000);
            if (!TextUtils.isEmpty(songsRaw)) {
                parseWebRemixSongs(new JSONObject(songsRaw), page.tracks, trackLimit);
            }

            // Only run second album call when album search is enabled and enough latency budget remains
            final long elapsed = android.os.SystemClock.elapsedRealtime() - startMs;
            if (IosgramMusicBots.catalogAlbumSearchEnabled() && elapsed < 4200L) {
                final JSONObject albumReq = new JSONObject();
                albumReq.put("context", webRemixContext());
                albumReq.put("query", query);
                albumReq.put("params", PARAMS_ALBUMS);
                final int remainTimeout = (int) Math.max(2500L, 7500L - elapsed);
                final String albumsRaw = IosgramMusicNet.post(
                    YTM_API + "search?prettyPrint=false", "application/json", albumReq.toString(),
                    webRemixHeaders(token), remainTimeout, 1_200_000);
                if (!TextUtils.isEmpty(albumsRaw)) {
                    parseWebRemixAlbums(new JSONObject(albumsRaw), page.albums, 8);
                }
            }
        } catch (Exception e) {
            // Fallback to Piped music_songs search if InnerTube blocked/rate-limited
            if (page.tracks.isEmpty()) {
                tryPipedSearch(query, "music_songs", ID, token, page.tracks, trackLimit);
            }
            if (page.tracks.isEmpty()) {
                throw new IOException("YouTube Music search failed", e);
            }
        }
        return page;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(url)) return page;
        final Matcher bm = BROWSE_ID_RE.matcher(url);
        if (bm.find()) {
            final String browseId = bm.group(1);
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(ID, browseId, "YouTube Music Album", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null) {
                page.albums.add(full);
                page.tracks.addAll(full.tracks);
            }
            return page;
        }
        final Matcher lm = LIST_ID_RE.matcher(url);
        final Matcher vm = VIDEO_ID_RE.matcher(url);
        if (lm.find() && !url.contains("watch?")) {
            final String listId = lm.group(1);
            final String browseId = listId.startsWith("VL") || listId.startsWith("MPREb_") ? listId : ("VL" + listId);
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(ID, browseId, "YouTube Music Playlist", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null) {
                page.albums.add(full);
                page.tracks.addAll(full.tracks);
            }
            return page;
        }
        if (vm.find()) {
            final String videoId = vm.group(1);
            final IosgramMusicTrack tr = fetchSingleVideoTrack(ID, videoId, token);
            if (tr != null) page.tracks.add(tr);
        }
        return page;
    }

    @Override
    public IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.albumId)) return stub;
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webRemixContext());
            req.put("browseId", stub.albumId);
            final String raw = IosgramMusicNet.post(
                YTM_API + "browse?prettyPrint=false", "application/json", req.toString(),
                webRemixHeaders(token), 9000, 2_000_000);
            if (TextUtils.isEmpty(raw)) return stub;
            final JSONObject root = new JSONObject(raw);
            stub.tracks.clear();
            collectMusicResponsiveItems(root, stub);
            stub.trackCount = stub.tracks.size();
        } catch (Exception ignore) {
        }
        return stub;
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null || TextUtils.isEmpty(track.trackId)) {
            throw new IOException("Invalid YouTube Music track");
        }
        return resolveYouTubeAudioStream(track.trackId, token);
    }

    /** Shared 6-tier direct audio resolver used by both {@link YouTubeMusicProvider} and {@link YouTubeProvider}. */
    static IosgramMusicStream resolveYouTubeAudioStream(String videoId, String token) throws IOException {
        // 1. Custom Piped or Invidious instance if user configured an https:// URL
        if (!TextUtils.isEmpty(token) && (token.trim().startsWith("https://") || token.trim().startsWith("http://"))) {
            final String custom = token.trim();
            final IosgramMusicStream piped = tryPipedStream(custom, videoId);
            if (piped != null) return piped;
            final IosgramMusicStream inv = tryInvidiousStream(custom, videoId);
            if (inv != null) return inv;
        }
        // 2. InnerTube ANDROID_VR (direct unthrottled adaptive audio/mp4 & audio/webm without JS cipher)
        final IosgramMusicStream vrStream = tryInnerTubePlayer(videoId, "ANDROID_VR", ANDROID_VR_VERSION, ANDROID_VR_UA, 28, token);
        if (vrStream != null) return vrStream;

        // 3. InnerTube IOS (returns audio/mp4 or HLS manifest)
        final IosgramMusicStream iosStream = tryInnerTubePlayer(videoId, "IOS", IOS_VERSION, IOS_UA, 5, token);
        if (iosStream != null) return iosStream;

        // 4. InnerTube ANDROID_MUSIC (dedicated mobile music client)
        final IosgramMusicStream musicStream = tryInnerTubePlayer(videoId, "ANDROID_MUSIC", ANDROID_MUSIC_VERSION, ANDROID_MUSIC_UA, 21, token);
        if (musicStream != null) return musicStream;

        // 5. InnerTube TVHTML5_SIMPLY_EMBEDDED_PLAYER (resilient fallback for age-gated/embeddable items)
        final IosgramMusicStream tvStream = tryInnerTubePlayer(videoId, "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0", TV_EMBED_UA, 85, token);
        if (tvStream != null) return tvStream;

        // 6. Public Piped & Invidious API fallbacks
        for (String inst : PIPED_INSTANCES) {
            final IosgramMusicStream piped = tryPipedStream(inst, videoId);
            if (piped != null) return piped;
        }
        for (String inst : INVIDIOUS_INSTANCES) {
            final IosgramMusicStream inv = tryInvidiousStream(inst, videoId);
            if (inv != null) return inv;
        }
        throw new IOException("YouTube audio stream could not be resolved");
    }

    static IosgramMusicTrack fetchSingleVideoTrack(String providerId, String videoId, String token) {
        try {
            final JSONObject body = buildPlayerRequest(videoId, "ANDROID_VR", ANDROID_VR_VERSION, "Quest 3", "12L");
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", ANDROID_VR_UA);
            h.put("X-YouTube-Client-Name", "28");
            h.put("X-YouTube-Client-Version", ANDROID_VR_VERSION);
            applyYouTubeAuthHeaders(h, token, "https://www.youtube.com");
            final String raw = IosgramMusicNet.post(YT_API + "player?prettyPrint=false", "application/json", body.toString(), h, 8000, 1_000_000);
            if (!TextUtils.isEmpty(raw)) {
                final JSONObject vd = new JSONObject(raw).optJSONObject("videoDetails");
                if (vd != null) {
                    final String title = vd.optString("title", "");
                    if (!title.isEmpty()) {
                        String author = vd.optString("author", "");
                        if (author.endsWith(" - Topic")) author = author.substring(0, author.length() - 8).trim();
                        final int dur = Math.max(1, Integer.parseInt(vd.optString("lengthSeconds", "1")));
                        final String thumb = bestThumbnail(vd.optJSONObject("thumbnail"));
                        final String baseWeb = ID.equals(providerId) ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=";
                        final IosgramMusicTrack tr = new IosgramMusicTrack(providerId, videoId, title, author, null, dur, thumb, baseWeb + videoId);
                        tr.mimeType = "audio/mp4";
                        return tr;
                    }
                }
            }
        } catch (Exception ignore) {
        }
        // Fallback via public oEmbed metadata if InnerTube blocked
        try {
            final String oe = IosgramMusicNet.get(
                "https://www.youtube.com/oembed?format=json&url=" + IosgramMusicNet.enc("https://www.youtube.com/watch?v=" + videoId),
                null, 5000, 65536);
            if (!TextUtils.isEmpty(oe)) {
                final JSONObject o = new JSONObject(oe);
                final String title = o.optString("title", "").trim();
                if (!title.isEmpty()) {
                    String author = o.optString("author_name", "").trim();
                    if (author.endsWith(" - Topic")) author = author.substring(0, author.length() - 8).trim();
                    final String thumb = o.optString("thumbnail_url", null);
                    final String baseWeb = ID.equals(providerId) ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=";
                    final IosgramMusicTrack tr = new IosgramMusicTrack(providerId, videoId, title, author, null, 180, thumb, baseWeb + videoId);
                    tr.mimeType = "audio/mp4";
                    return tr;
                }
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    private static IosgramMusicStream tryInnerTubePlayer(String videoId, String clientName, String clientVersion,
                                                         String ua, int clientIdNum, String token) {
        try {
            final boolean isIos = "IOS".equals(clientName);
            final boolean isMusic = "ANDROID_MUSIC".equals(clientName);
            final boolean isTv = "TVHTML5_SIMPLY_EMBEDDED_PLAYER".equals(clientName);
            final String model = isIos ? "iPhone16,2" : (isMusic ? "SM-A556E" : "Quest 3");
            final String osVer = isIos ? "18.5.22F76" : (isMusic ? "15" : "12L");
            final JSONObject req = buildPlayerRequest(videoId, clientName, clientVersion, model, osVer);
            if (isTv) {
                final JSONObject thirdParty = new JSONObject();
                thirdParty.put("embedUrl", "https://www.youtube.com/");
                req.getJSONObject("context").put("thirdParty", thirdParty);
            }
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", ua);
            h.put("X-YouTube-Client-Name", String.valueOf(clientIdNum));
            h.put("X-YouTube-Client-Version", clientVersion);
            final String endpoint = isMusic ? (YTM_API + "player?prettyPrint=false") : (YT_API + "player?prettyPrint=false");
            applyYouTubeAuthHeaders(h, token, isMusic ? "https://music.youtube.com" : "https://www.youtube.com");
            final String raw = IosgramMusicNet.post(endpoint, "application/json", req.toString(), h, 7000, 1_500_000);
            if (TextUtils.isEmpty(raw)) return null;
            final JSONObject root = new JSONObject(raw);
            final JSONObject streamingData = root.optJSONObject("streamingData");
            if (streamingData == null) return null;

            final JSONArray adaptive = streamingData.optJSONArray("adaptiveFormats");
            String bestUrl = null;
            String bestMime = "audio/mp4";
            int bestScore = -1;
            if (adaptive != null) {
                for (int i = 0; i < adaptive.length(); i++) {
                    final JSONObject fmt = adaptive.optJSONObject(i);
                    if (fmt == null) continue;
                    final String mime = fmt.optString("mimeType", "");
                    final String url = fmt.optString("url", "");
                    if (TextUtils.isEmpty(url) || !mime.startsWith("audio/")) continue;
                    // Prefer high-bitrate AAC/M4A (hardware decode on Exynos/Android) slightly over Opus/WebM
                    int score = fmt.optInt("bitrate", 0) / 1000;
                    if (mime.contains("mp4")) score += 40;
                    if (score > bestScore) {
                        bestScore = score;
                        bestUrl = url;
                        bestMime = mime.contains("webm") ? "audio/webm" : "audio/mp4";
                    }
                }
            }
            if (!TextUtils.isEmpty(bestUrl)) {
                final IosgramMusicStream s = new IosgramMusicStream(bestUrl, bestMime, false, 45 * 60_000L);
                s.headers.put("User-Agent", ua);
                return s;
            }
            final String hlsUrl = streamingData.optString("hlsManifestUrl", "");
            if (!TextUtils.isEmpty(hlsUrl)) {
                final IosgramMusicStream s = new IosgramMusicStream(hlsUrl, "application/x-mpegURL", true, 30 * 60_000L);
                s.headers.put("User-Agent", ua);
                return s;
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    private static JSONObject buildPlayerRequest(String videoId, String clientName, String clientVersion,
                                                 String deviceModel, String osVersion) throws Exception {
        final JSONObject client = new JSONObject();
        client.put("clientName", clientName);
        client.put("clientVersion", clientVersion);
        if ("IOS".equals(clientName)) {
            client.put("deviceMake", "Apple");
            client.put("deviceModel", deviceModel);
            client.put("osName", "iOS");
            client.put("osVersion", osVersion);
        } else if ("ANDROID_VR".equals(clientName) || "ANDROID_MUSIC".equals(clientName)) {
            client.put("deviceMake", "ANDROID_MUSIC".equals(clientName) ? "Samsung" : "Oculus");
            client.put("deviceModel", deviceModel);
            client.put("osName", "Android");
            client.put("osVersion", osVersion);
            client.put("androidSdkVersion", "ANDROID_MUSIC".equals(clientName) ? 35 : 32);
        }
        client.put("hl", "en");
        client.put("gl", "US");
        final JSONObject ctx = new JSONObject();
        ctx.put("client", client);
        final JSONObject body = new JSONObject();
        body.put("context", ctx);
        body.put("videoId", videoId);
        body.put("contentCheckOk", true);
        body.put("racyCheckOk", true);
        return body;
    }

    static void tryPipedSearch(String query, String filter, String providerId, String token,
                               ArrayList<IosgramMusicTrack> out, int limit) {
        final ArrayList<String> bases = new ArrayList<>();
        if (!TextUtils.isEmpty(token) && (token.trim().startsWith("https://") || token.trim().startsWith("http://"))) {
            bases.add(token.trim());
        }
        for (String s : PIPED_INSTANCES) bases.add(s);
        for (String baseRaw : bases) {
            try {
                final String base = baseRaw.endsWith("/") ? baseRaw.substring(0, baseRaw.length() - 1) : baseRaw;
                final String raw = IosgramMusicNet.get(
                    base + "/search?q=" + IosgramMusicNet.enc(query) + "&filter=" + IosgramMusicNet.enc(filter),
                    null, 4500, 512_000);
                if (TextUtils.isEmpty(raw)) continue;
                final JSONArray items = new JSONObject(raw).optJSONArray("items");
                if (items == null) continue;
                for (int i = 0; i < items.length() && out.size() < limit; i++) {
                    final JSONObject it = items.optJSONObject(i);
                    if (it == null) continue;
                    final String itemUrl = it.optString("url", "");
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
                    final IosgramMusicTrack tr = new IosgramMusicTrack(providerId, vid, title, artist, null, dur > 0 ? dur : 180, thumb, webBase + vid);
                    tr.mimeType = "audio/mp4";
                    out.add(tr);
                }
                if (!out.isEmpty()) return;
            } catch (Exception ignore) {
            }
        }
    }

    private static IosgramMusicStream tryPipedStream(String baseUrl, String videoId) {
        try {
            final String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            final String raw = IosgramMusicNet.get(base + "/streams/" + IosgramMusicNet.enc(videoId), null, 5500, 768_000);
            if (TextUtils.isEmpty(raw)) return null;
            final JSONObject root = new JSONObject(raw);
            final JSONArray audioStreams = root.optJSONArray("audioStreams");
            String bestUrl = null;
            String bestMime = "audio/mp4";
            int bestBr = -1;
            if (audioStreams != null) {
                for (int i = 0; i < audioStreams.length(); i++) {
                    final JSONObject as = audioStreams.optJSONObject(i);
                    if (as == null) continue;
                    final String u = as.optString("url", "");
                    if (TextUtils.isEmpty(u)) continue;
                    final String mime = as.optString("mimeType", "audio/mp4");
                    final int br = as.optInt("bitrate", 0) + (mime.contains("mp4") ? 30_000 : 0);
                    if (br > bestBr) {
                        bestBr = br;
                        bestUrl = u;
                        bestMime = mime;
                    }
                }
            }
            if (!TextUtils.isEmpty(bestUrl)) {
                return new IosgramMusicStream(bestUrl, bestMime, false, 30 * 60_000L);
            }
            final String hls = root.optString("hls", "");
            if (!TextUtils.isEmpty(hls)) {
                return new IosgramMusicStream(hls, "application/x-mpegURL", true, 20 * 60_000L);
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    private static IosgramMusicStream tryInvidiousStream(String baseUrl, String videoId) {
        try {
            final String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            final String raw = IosgramMusicNet.get(
                base + "/api/v1/videos/" + IosgramMusicNet.enc(videoId) + "?fields=adaptiveFormats,hlsUrl",
                null, 5500, 768_000);
            if (TextUtils.isEmpty(raw)) return null;
            final JSONObject root = new JSONObject(raw);
            final JSONArray formats = root.optJSONArray("adaptiveFormats");
            String bestUrl = null;
            String bestMime = "audio/mp4";
            int bestBr = -1;
            if (formats != null) {
                for (int i = 0; i < formats.length(); i++) {
                    final JSONObject f = formats.optJSONObject(i);
                    if (f == null) continue;
                    final String type = f.optString("type", "");
                    final String u = f.optString("url", "");
                    if (TextUtils.isEmpty(u) || !type.startsWith("audio/")) continue;
                    int br = 0;
                    try {
                        br = Integer.parseInt(f.optString("bitrate", "0"));
                    } catch (NumberFormatException ignore) {
                    }
                    final int score = br + (type.contains("mp4") ? 30_000 : 0);
                    if (score > bestBr) {
                        bestBr = score;
                        bestUrl = u;
                        bestMime = type.contains("webm") ? "audio/webm" : "audio/mp4";
                    }
                }
            }
            if (!TextUtils.isEmpty(bestUrl)) {
                return new IosgramMusicStream(bestUrl, bestMime, false, 30 * 60_000L);
            }
            final String hls = root.optString("hlsUrl", "");
            if (!TextUtils.isEmpty(hls)) {
                return new IosgramMusicStream(hls, "application/x-mpegURL", true, 20 * 60_000L);
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    private static void parseWebRemixSongs(JSONObject root, ArrayList<IosgramMusicTrack> out, int limit) {
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        for (JSONObject r : renderers) {
            if (out.size() >= limit) break;
            final IosgramMusicTrack tr = parseResponsiveSong(r, null, null);
            if (tr != null) out.add(tr);
        }
    }

    private static void parseWebRemixAlbums(JSONObject root, ArrayList<IosgramMusicAlbum> out, int limit) {
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        for (JSONObject r : renderers) {
            if (out.size() >= limit) break;
            final JSONObject nav = r.optJSONObject("navigationEndpoint");
            final JSONObject browse = nav != null ? nav.optJSONObject("browseEndpoint") : null;
            final String browseId = browse != null ? browse.optString("browseId", "") : "";
            if (TextUtils.isEmpty(browseId) || !browseId.startsWith("MPREb_")) continue;
            final JSONArray cols = r.optJSONArray("flexColumns");
            if (cols == null || cols.length() == 0) continue;
            final String title = joinRuns(flexRuns(cols.optJSONObject(0)));
            if (TextUtils.isEmpty(title)) continue;
            String artist = "";
            String year = "";
            if (cols.length() > 1) {
                final JSONArray subRuns = flexRuns(cols.optJSONObject(1));
                if (subRuns != null) {
                    for (int i = 0; i < subRuns.length(); i++) {
                        final JSONObject run = subRuns.optJSONObject(i);
                        final String txt = run != null ? run.optString("text", "").trim() : "";
                        if (txt.isEmpty() || "•".equals(txt) || "Album".equalsIgnoreCase(txt)
                            || "Single".equalsIgnoreCase(txt) || "EP".equalsIgnoreCase(txt)) continue;
                        if (txt.matches("\\d{4}")) {
                            year = txt;
                        } else if (artist.isEmpty()) {
                            artist = txt;
                        }
                    }
                }
            }
            final String thumb = extractMusicThumbnail(r.optJSONObject("thumbnail"));
            out.add(new IosgramMusicAlbum(ID, browseId, title, artist, year, thumb, "https://music.youtube.com/browse/" + browseId));
        }
    }

    private static void collectMusicResponsiveItems(JSONObject root, IosgramMusicAlbum album) {
        final ArrayList<JSONObject> headers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveHeaderRenderer", headers);
        if (!headers.isEmpty()) {
            final JSONObject h = headers.get(0);
            final String hTitle = joinRuns(optRuns(h.optJSONObject("title")));
            if (!TextUtils.isEmpty(hTitle)) album.title = hTitle;
            final String hArtist = joinRuns(optRuns(h.optJSONObject("straplineTextOne")));
            if (!TextUtils.isEmpty(hArtist)) album.artist = hArtist;
            final String hThumb = extractMusicThumbnail(h.optJSONObject("thumbnail"));
            if (!TextUtils.isEmpty(hThumb)) album.coverUrl = hThumb;
        }
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        int num = 1;
        for (JSONObject r : renderers) {
            final IosgramMusicTrack tr = parseResponsiveSong(r, album.artist, album.title);
            if (tr != null) {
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
                final String txt = run.optString("text", "").trim();
                if (txt.isEmpty() || "•".equals(txt) || "Song".equalsIgnoreCase(txt) || "Video".equalsIgnoreCase(txt)) continue;
                final int parsedDur = parseColonDuration(txt);
                if (parsedDur > 0) {
                    durationSec = parsedDur;
                    continue;
                }
                final JSONObject nav = run.optJSONObject("navigationEndpoint");
                final JSONObject browse = nav != null ? nav.optJSONObject("browseEndpoint") : null;
                final String bid = browse != null ? browse.optString("browseId", "") : "";
                if (bid.startsWith("MPREb_")) {
                    album = txt;
                } else if (bid.startsWith("UC") || artist.isEmpty()) {
                    if (artist.isEmpty()) artist = txt;
                }
            }
        }
        final JSONArray fixedCols = r.optJSONArray("fixedColumns");
        if (durationSec <= 0 && fixedCols != null && fixedCols.length() > 0) {
            final JSONObject fc = fixedCols.optJSONObject(0);
            final JSONObject fcRenderer = fc != null ? fc.optJSONObject("musicResponsiveListItemFixedColumnRenderer") : null;
            final String durTxt = fcRenderer != null ? joinRuns(optRuns(fcRenderer.optJSONObject("text"))) : "";
            final int d = parseColonDuration(durTxt);
            if (d > 0) durationSec = d;
        }
        final String thumb = extractMusicThumbnail(r.optJSONObject("thumbnail"));
        final IosgramMusicTrack tr = new IosgramMusicTrack(
            ID, videoId, title, artist, album, durationSec > 0 ? durationSec : 180,
            thumb, "https://music.youtube.com/watch?v=" + videoId);
        tr.mimeType = "audio/mp4";
        return tr;
    }

    static int parseColonDuration(String txt) {
        if (TextUtils.isEmpty(txt) || !txt.matches("\\d{1,2}:\\d{2}(:\\d{2})?")) return 0;
        final String[] parts = txt.split(":");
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
        final JSONObject last = arr.optJSONObject(arr.length() - 1);
        String url = last != null ? last.optString("url", null) : null;
        if (url != null && url.contains("=w") && url.contains("-h")) {
            url = url.replaceAll("=w\\d+-h\\d+[^&]*", "=w600-h600-l90-rj");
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
}
