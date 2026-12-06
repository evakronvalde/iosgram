package org.telegram.ui.iosgram.music;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Native YouTube Music InnerTube HTTP provider ({@code music.youtube.com/youtubei/v1/*} +
 * {@code ANDROID_VR} / {@code IOS} direct player clients with Piped API fallback). Zero bots,
 * zero WebView, zero external extractors: searches Songs & Albums via {@code WEB_REMIX}, imports
 * {@code music.youtube.com}, {@code youtube.com/watch}, {@code youtu.be}, and {@code list=} playlist
 * URLs, and resolves direct M4A / Opus / HLS audio streams.
 */
public final class YouTubeMusicProvider implements IosgramMusicProvider {

    public static final String ID = "ytmusic";
    private static final String YTM_API = "https://music.youtube.com/youtubei/v1/";
    private static final String YT_API = "https://www.youtube.com/youtubei/v1/";
    // InnerTube search filter params: Songs = EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D, Albums = EgWKAQIYAWoKEAkQBRAKEAMQBA%3D%3D
    private static final String PARAMS_SONGS = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D";
    private static final String PARAMS_ALBUMS = "EgWKAQIYAWoKEAkQBRAKEAMQBA%3D%3D";

    private static final String ANDROID_VR_UA = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
    private static final String IOS_UA = "com.google.ios.youtube/20.03.02 (iPhone16,2; U; CPU iOS 18_2_1 like Mac OS X;)";

    private static final Pattern VIDEO_ID_RE = Pattern.compile("(?:v=|youtu\\.be/|shorts/)([a-zA-Z0-9_-]{11})");
    private static final Pattern LIST_ID_RE = Pattern.compile("[?&]list=([a-zA-Z0-9_-]+)");

    private static final String[] PIPED_INSTANCES = {
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.adminforge.de",
        "https://api.piped.private.coffee"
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
    public String tokenHint(boolean russian) {
        return russian
            ? "Работает без ключа. По желанию укажите Cookie (SAPISID=...) или адрес своего Piped-сервера (https://...)."
            : "Works without a token. Optionally supply a YouTube Cookie or custom Piped API URL (https://...).";
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("music.youtube.com/")
            || lower.contains("youtube.com/watch")
            || lower.contains("youtube.com/playlist")
            || lower.contains("youtu.be/");
    }

    private Map<String, String> webRemixHeaders(String token) {
        final Map<String, String> h = new HashMap<>();
        h.put("Origin", "https://music.youtube.com");
        h.put("Referer", "https://music.youtube.com/");
        h.put("X-YouTube-Client-Name", "67");
        h.put("X-YouTube-Client-Version", "1.20250115.01.00");
        if (!TextUtils.isEmpty(token) && !token.trim().startsWith("http")) {
            final String t = token.trim();
            if (t.startsWith("Bearer ")) {
                h.put("Authorization", t);
            } else {
                h.put("Cookie", t);
            }
        }
        return h;
    }

    private static JSONObject webRemixContext() throws Exception {
        final JSONObject client = new JSONObject();
        client.put("clientName", "WEB_REMIX");
        client.put("clientVersion", "1.20250115.01.00");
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
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webRemixContext());
            req.put("query", query);
            req.put("params", PARAMS_SONGS);
            final String songsRaw = IosgramMusicNet.post(
                YTM_API + "search?prettyPrint=false", "application/json", req.toString(),
                webRemixHeaders(token), 9000, 2_000_000);
            if (!TextUtils.isEmpty(songsRaw)) {
                parseWebRemixSongs(new JSONObject(songsRaw), page.tracks, Math.max(5, Math.min(35, limit)));
            }

            final JSONObject albumReq = new JSONObject();
            albumReq.put("context", webRemixContext());
            albumReq.put("query", query);
            albumReq.put("params", PARAMS_ALBUMS);
            final String albumsRaw = IosgramMusicNet.post(
                YTM_API + "search?prettyPrint=false", "application/json", albumReq.toString(),
                webRemixHeaders(token), 8000, 1_500_000);
            if (!TextUtils.isEmpty(albumsRaw)) {
                parseWebRemixAlbums(new JSONObject(albumsRaw), page.albums, 8);
            }
        } catch (Exception e) {
            throw new IOException("YouTube Music search failed", e);
        }
        return page;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(url)) return page;
        final Matcher lm = LIST_ID_RE.matcher(url);
        final Matcher vm = VIDEO_ID_RE.matcher(url);
        if (lm.find() && !url.contains("watch?")) {
            final String listId = lm.group(1);
            final String browseId = listId.startsWith("VL") || listId.startsWith("MPREb_") ? listId : ("VL" + listId);
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(ID, browseId, "YouTube Playlist", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null) {
                page.albums.add(full);
                page.tracks.addAll(full.tracks);
            }
            return page;
        }
        if (vm.find()) {
            final String videoId = vm.group(1);
            final IosgramMusicTrack tr = fetchSingleVideoTrack(videoId, token);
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
                webRemixHeaders(token), 10000, 2_000_000);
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
        final String videoId = track.trackId;
        // 1. Custom Piped instance if user configured an https:// URL in token
        if (!TextUtils.isEmpty(token) && token.trim().startsWith("http")) {
            final IosgramMusicStream piped = tryPipedStream(token.trim(), videoId);
            if (piped != null) return piped;
        }
        // 2. Direct InnerTube ANDROID_VR player client (returns unthrottled adaptive audio/mp4 & audio/webm URLs without JS cipher)
        final IosgramMusicStream vrStream = tryInnerTubePlayer(videoId, "ANDROID_VR", "1.60.19", ANDROID_VR_UA, 28, token);
        if (vrStream != null) return vrStream;

        // 3. Direct InnerTube IOS player client (returns audio/mp4 or HLS manifest)
        final IosgramMusicStream iosStream = tryInnerTubePlayer(videoId, "IOS", "20.03.02", IOS_UA, 5, token);
        if (iosStream != null) return iosStream;

        // 4. Public Piped API fallback
        for (String inst : PIPED_INSTANCES) {
            final IosgramMusicStream piped = tryPipedStream(inst, videoId);
            if (piped != null) return piped;
        }
        throw new IOException("YouTube Music audio stream could not be resolved");
    }

    private IosgramMusicTrack fetchSingleVideoTrack(String videoId, String token) {
        try {
            final JSONObject body = buildPlayerRequest(videoId, "ANDROID_VR", "1.60.19", "Quest 3", "12L");
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", ANDROID_VR_UA);
            h.put("X-YouTube-Client-Name", "28");
            h.put("X-YouTube-Client-Version", "1.60.19");
            final String raw = IosgramMusicNet.post(YT_API + "player?prettyPrint=false", "application/json", body.toString(), h, 9000, 1_000_000);
            if (TextUtils.isEmpty(raw)) return null;
            final JSONObject vd = new JSONObject(raw).optJSONObject("videoDetails");
            if (vd == null) return null;
            final String title = vd.optString("title", "");
            if (title.isEmpty()) return null;
            String author = vd.optString("author", "");
            if (author.endsWith(" - Topic")) author = author.substring(0, author.length() - 8).trim();
            final int dur = Math.max(1, Integer.parseInt(vd.optString("lengthSeconds", "1")));
            final String thumb = bestThumbnail(vd.optJSONObject("thumbnail"));
            return new IosgramMusicTrack(ID, videoId, title, author, null, dur, thumb, "https://music.youtube.com/watch?v=" + videoId);
        } catch (Exception e) {
            return null;
        }
    }

    private IosgramMusicStream tryInnerTubePlayer(String videoId, String clientName, String clientVersion,
                                                  String ua, int clientIdNum, String token) {
        try {
            final boolean isIos = "IOS".equals(clientName);
            final JSONObject req = buildPlayerRequest(
                videoId, clientName, clientVersion,
                isIos ? "iPhone16,2" : "Quest 3",
                isIos ? "18.2.1.22C161" : "12L");
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", ua);
            h.put("X-YouTube-Client-Name", String.valueOf(clientIdNum));
            h.put("X-YouTube-Client-Version", clientVersion);
            if (!TextUtils.isEmpty(token) && !token.trim().startsWith("http")) {
                final String t = token.trim();
                if (t.startsWith("Bearer ")) h.put("Authorization", t);
                else h.put("Cookie", t);
            }
            final String raw = IosgramMusicNet.post(YT_API + "player?prettyPrint=false", "application/json", req.toString(), h, 9000, 1_500_000);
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
                    // Prefer AAC/M4A (itag 140/141) slightly over Opus/WebM for universal hardware decode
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
        client.put("deviceMake", "IOS".equals(clientName) ? "Apple" : "Oculus");
        client.put("deviceModel", deviceModel);
        client.put("osName", "IOS".equals(clientName) ? "iOS" : "Android");
        client.put("osVersion", osVersion);
        if (!"IOS".equals(clientName)) {
            client.put("androidSdkVersion", 32);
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

    private static IosgramMusicStream tryPipedStream(String baseUrl, String videoId) {
        try {
            String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            final String raw = IosgramMusicNet.get(base + "/streams/" + IosgramMusicNet.enc(videoId), null, 7000, 768_000);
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

    private static void parseWebRemixSongs(JSONObject root, java.util.ArrayList<IosgramMusicTrack> out, int limit) {
        final java.util.ArrayList<JSONObject> renderers = new java.util.ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        for (JSONObject r : renderers) {
            if (out.size() >= limit) break;
            final IosgramMusicTrack tr = parseResponsiveSong(r, null, null);
            if (tr != null) out.add(tr);
        }
    }

    private static void parseWebRemixAlbums(JSONObject root, java.util.ArrayList<IosgramMusicAlbum> out, int limit) {
        final java.util.ArrayList<JSONObject> renderers = new java.util.ArrayList<>();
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
                        if (txt.isEmpty() || " • ".equals(txt.trim()) || "•".equals(txt) || "Album".equalsIgnoreCase(txt)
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
        final java.util.ArrayList<JSONObject> headers = new java.util.ArrayList<>();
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
        final java.util.ArrayList<JSONObject> renderers = new java.util.ArrayList<>();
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
            final java.util.ArrayList<JSONObject> watchEndpoints = new java.util.ArrayList<>();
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

    private static int parseColonDuration(String txt) {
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

    private static JSONArray optRuns(JSONObject textObj) {
        return textObj != null ? textObj.optJSONArray("runs") : null;
    }

    private static String joinRuns(JSONArray runs) {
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

    private static String bestThumbnail(JSONObject inner) {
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

    private static void findObjectsByKey(Object node, String targetKey, java.util.ArrayList<JSONObject> out) {
        if (node instanceof JSONObject) {
            final JSONObject obj = (JSONObject) node;
            if (obj.has(targetKey)) {
                final JSONObject match = obj.optJSONObject(targetKey);
                if (match != null) out.add(match);
            }
            final java.util.Iterator<String> keys = obj.keys();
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
