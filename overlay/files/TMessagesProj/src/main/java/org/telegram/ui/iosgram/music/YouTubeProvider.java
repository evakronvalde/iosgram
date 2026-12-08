package org.telegram.ui.iosgram.music;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.iosgram.IosgramConfig;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;

/**
 * Native YouTube full-catalog provider ({@code www.youtube.com/youtubei/v1/*}).
 * <ul>
 *   <li>Uses unescaped raw Base64 InnerTube protobuf filter params ({@code EgIQAQ==} videos,
 *       {@code EgIQAw==} playlists, {@code EgIQAg==} channels) instead of broken URL-encoded
 *       {@code %3D%3D} strings inside JSON POST bodies.</li>
 *   <li>Fast gzipped multi-client search chain: {@code WEB} → {@code ANDROID} (lightweight compact
 *       JSON) → time-budgeted Piped fallback (triggered on non-2xx, empty response, or error).</li>
 *   <li>Parses modern InnerTube renderers ({@code videoRenderer}, {@code videoWithContextRenderer},
 *       {@code compactVideoRenderer}, {@code playlistRenderer}, {@code lockupViewModel},
 *       {@code channelRenderer}) plus continuation token pagination and playlist/channel browse.</li>
 * </ul>
 */
public final class YouTubeProvider implements IosgramMusicProvider {

    public static final String ID = "youtube";
    private static final String WEB_CLIENT_VERSION = "2.20261118.01.00";
    private static final String ANDROID_CLIENT_VERSION = "21.26.364";
    private static final String ANDROID_UA = "com.google.android.youtube/21.26.364 (Linux; U; Android 11; en_US; Pixel 5 Build/RQ3A.211001.001) gzip";

    // Raw Base64 protobuf tokens for InnerTube JSON body (NEVER URL-encode '=' as %3D inside JSON)
    private static final String PARAMS_VIDEOS = "EgIQAQ==";
    private static final String PARAMS_PLAYLISTS = "EgIQAw==";
    private static final String PARAMS_CHANNELS = "EgIQAg==";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "YouTube";
    }

    @Override
    public boolean requiresToken() {
        return false;
    }

    @Override
    public EnumSet<Capability> capabilities() {
        return EnumSet.of(
            Capability.SEARCH_TRACKS,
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
            "Работает без ключа. По желанию укажите Cookie (SAPISID=...) или URL своего сервера Piped / Invidious (https://...). Если пусто — используется ключ YouTube Music.",
            "Works without a token. Optionally supply a YouTube Cookie or custom Piped / Invidious URL (https://...). Falls back to the YouTube Music token if empty.");
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String lower = url.toLowerCase(Locale.ROOT);
        if (lower.contains("music.youtube.com/")) return false;
        return lower.contains("youtube.com/watch")
            || lower.contains("youtube.com/shorts/")
            || lower.contains("youtube.com/playlist")
            || lower.contains("youtube.com/live/")
            || lower.contains("youtu.be/");
    }

    private static String effectiveToken(String token) {
        if (!TextUtils.isEmpty(token)) return token;
        return IosgramMusicProviders.getToken(YouTubeMusicProvider.ID);
    }

    private static Map<String, String> webHeaders(String token) {
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
        h.put("Origin", "https://www.youtube.com");
        h.put("Referer", "https://www.youtube.com/");
        h.put("Accept-Language", "en-US,en;q=0.9,ru;q=0.8");
        h.put("X-YouTube-Client-Name", "1");
        h.put("X-YouTube-Client-Version", WEB_CLIENT_VERSION);
        YouTubeMusicProvider.applyYouTubeAuthHeaders(h, token, "https://www.youtube.com");
        return h;
    }

    private static Map<String, String> androidHeaders(String token) {
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", ANDROID_UA);
        h.put("Accept-Language", "en-US,en;q=0.9,ru;q=0.8");
        h.put("X-YouTube-Client-Name", "3");
        h.put("X-YouTube-Client-Version", ANDROID_CLIENT_VERSION);
        YouTubeMusicProvider.applyYouTubeAuthHeaders(h, token, "https://www.youtube.com");
        return h;
    }

    private static JSONObject webContext() throws Exception {
        final JSONObject client = new JSONObject();
        client.put("clientName", "WEB");
        client.put("clientVersion", WEB_CLIENT_VERSION);
        client.put("hl", IosgramConfig.isRussian() ? "ru" : "en");
        client.put("gl", "US");
        final JSONObject ctx = new JSONObject();
        ctx.put("client", client);
        return ctx;
    }

    private static JSONObject androidContext() throws Exception {
        final JSONObject client = new JSONObject();
        client.put("clientName", "ANDROID");
        client.put("clientVersion", ANDROID_CLIENT_VERSION);
        client.put("osName", "Android");
        client.put("osVersion", "15");
        client.put("androidSdkVersion", 35);
        client.put("deviceMake", "Samsung");
        client.put("deviceModel", "SM-A556E");
        client.put("hl", IosgramConfig.isRussian() ? "ru" : "en");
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
        final String tok = effectiveToken(token);
        final int max = Math.max(5, Math.min(35, limit));
        final boolean isAndroidCursor = !TextUtils.isEmpty(cursor) && cursor.startsWith("and:");
        final String rawCursor = isAndroidCursor ? cursor.substring(4) : cursor;

        final String filterParams;
        switch (page.category) {
            case TRACKS: filterParams = PARAMS_VIDEOS; break;
            case PLAYLISTS: filterParams = PARAMS_PLAYLISTS; break;
            case ARTISTS: filterParams = PARAMS_CHANNELS; break;
            default: filterParams = null; break; // ALL returns videos, playlists & channels in one request
        }

        Throwable lastError = null;
        int lastHttp = 0;

        // Tier 1: InnerTube WEB (unless continuing an ANDROID cursor)
        if (!isAndroidCursor) {
            try {
                final JSONObject req = new JSONObject();
                req.put("context", webContext());
                if (!TextUtils.isEmpty(rawCursor)) {
                    req.put("continuation", rawCursor);
                } else {
                    req.put("query", query);
                    if (filterParams != null) req.put("params", filterParams);
                }
                final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                    YouTubeMusicProvider.YT_API + "search?prettyPrint=false",
                    "application/json", req.toString(), webHeaders(tok), 5500, 2_200_000);
                lastHttp = resp.code;
                if (resp.isSuccess() && !TextUtils.isEmpty(resp.body)) {
                    final JSONObject root = new JSONObject(resp.body);
                    YouTubeMusicProvider.captureVisitorDataFromJson(root);
                    parseSearchRoot(root, page, max);
                    final String next = extractContinuation(root);
                    if (!TextUtils.isEmpty(next) && !page.isEmpty()) {
                        page.nextCursor = next;
                        page.hasMore = true;
                    }
                    if (!page.isEmpty()) return page;
                }
            } catch (Exception e) {
                lastError = e;
                final ProviderException pe = IosgramMusicNet.classifyError(e, displayName());
                if (pe.kind == ErrorKind.PROXY_BLOCKED || pe.kind == ErrorKind.OFFLINE) {
                    throw pe;
                }
            }
        }

        // Tier 2: InnerTube ANDROID (compact payload, succeeds when WEB returns 400/empty)
        if (TextUtils.isEmpty(rawCursor) || isAndroidCursor) {
            try {
                IosgramMusicNet.checkNotCancelled();
                final JSONObject req = new JSONObject();
                req.put("context", androidContext());
                if (isAndroidCursor && !TextUtils.isEmpty(rawCursor)) {
                    req.put("continuation", rawCursor);
                } else {
                    req.put("query", query);
                    if (filterParams != null) req.put("params", filterParams);
                }
                final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                    YouTubeMusicProvider.YT_API + "search?prettyPrint=false",
                    "application/json", req.toString(), androidHeaders(tok), 5500, 1_800_000);
                lastHttp = resp.code;
                if (resp.isSuccess() && !TextUtils.isEmpty(resp.body)) {
                    final JSONObject root = new JSONObject(resp.body);
                    parseSearchRoot(root, page, max);
                    final String next = extractContinuation(root);
                    if (!TextUtils.isEmpty(next) && !page.isEmpty()) {
                        page.nextCursor = "and:" + next;
                        page.hasMore = true;
                    }
                    if (!page.isEmpty()) return page;
                }
            } catch (Exception e) {
                lastError = e;
            }
        }

        // Tier 3: Time-budgeted Piped fallback (runs on empty/non-2xx as well as network errors!)
        if (TextUtils.isEmpty(rawCursor) && (page.category == SearchCategory.ALL || page.category == SearchCategory.TRACKS || page.category == SearchCategory.PLAYLISTS)) {
            final String pipedFilter = page.category == SearchCategory.PLAYLISTS ? "playlists" : "videos";
            YouTubeMusicProvider.tryPipedSearch(query, pipedFilter, ID, tok, page.tracks, page.playlists, max, 8500L);
            if (!page.isEmpty()) return page;
        }

        if (lastError != null) {
            throw IosgramMusicNet.classifyError(lastError, displayName());
        }
        if (lastHttp != 0 && (lastHttp < 200 || lastHttp >= 300)) {
            throw IosgramMusicNet.httpError(lastHttp, displayName(), !TextUtils.isEmpty(tok));
        }
        return page;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        page.providerId = ID;
        if (TextUtils.isEmpty(url)) return page;
        final String tok = effectiveToken(token);
        final Matcher lm = YouTubeMusicProvider.LIST_ID_RE.matcher(url);
        final Matcher vm = YouTubeMusicProvider.VIDEO_ID_RE.matcher(url);
        if (lm.find() && !url.contains("watch?") && !url.contains("youtu.be/")) {
            final String listId = lm.group(1);
            final String browseId = listId.startsWith("VL") ? listId : ("VL" + listId);
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(
                ID, browseId, IosgramMusicAlbum.Kind.PLAYLIST, "YouTube Playlist", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, tok);
            if (full != null) {
                page.playlists.add(full);
                page.tracks.addAll(full.tracks);
            }
            return page;
        }
        if (vm.find()) {
            final IosgramMusicTrack tr = YouTubeMusicProvider.fetchSingleVideoTrack(ID, vm.group(1), tok);
            if (tr != null) page.tracks.add(tr);
        }
        return page;
    }

    @Override
    public IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.albumId)) return stub;
        final String tok = effectiveToken(token);
        final boolean isNextPage = !TextUtils.isEmpty(stub.nextCursor);
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webContext());
            if (isNextPage) {
                req.put("continuation", stub.nextCursor);
            } else {
                final String bid = stub.albumId.startsWith("VL") ? stub.albumId : ("VL" + stub.albumId);
                req.put("browseId", bid);
            }
            final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                YouTubeMusicProvider.YT_API + "browse?prettyPrint=false",
                "application/json", req.toString(), webHeaders(tok), 9000, 2_400_000);
            if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
                throw IosgramMusicNet.httpError(resp.code, displayName(), !TextUtils.isEmpty(tok));
            }
            final JSONObject root = new JSONObject(resp.body);
            if (!isNextPage) {
                final ArrayList<JSONObject> headers = new ArrayList<>();
                YouTubeMusicProvider.findObjectsByKey(root, "playlistHeaderRenderer", headers);
                if (!headers.isEmpty()) {
                    final JSONObject h = headers.get(0);
                    final String t = textOf(h.optJSONObject("title"));
                    if (!TextUtils.isEmpty(t)) stub.title = t;
                    final String o = textOf(h.optJSONObject("ownerText"));
                    if (!TextUtils.isEmpty(o)) stub.artist = o;
                    final String desc = textOf(h.optJSONObject("descriptionText"));
                    if (!TextUtils.isEmpty(desc)) stub.description = desc;
                } else {
                    final ArrayList<JSONObject> pageHeaders = new ArrayList<>();
                    YouTubeMusicProvider.findObjectsByKey(root, "pageHeaderViewModel", pageHeaders);
                    if (!pageHeaders.isEmpty()) {
                        final JSONObject ph = pageHeaders.get(0);
                        final String t = viewModelTitle(ph);
                        if (!TextUtils.isEmpty(t)) stub.title = t;
                    }
                }
                stub.tracks.clear();
            }
            final HashSet<String> seen = new HashSet<>();
            for (IosgramMusicTrack existing : stub.tracks) seen.add(existing.trackId);

            final ArrayList<JSONObject> items = new ArrayList<>();
            YouTubeMusicProvider.findObjectsByKey(root, "playlistVideoRenderer", items);
            YouTubeMusicProvider.findObjectsByKey(root, "playlistPanelVideoRenderer", items);
            int idx = stub.tracks.size() + 1;
            for (JSONObject r : items) {
                final String vid = r.optString("videoId", "");
                final String title = textOf(r.optJSONObject("title"));
                if (TextUtils.isEmpty(vid) || TextUtils.isEmpty(title) || !seen.add(vid)) continue;
                String author = textOf(r.optJSONObject("shortBylineText"));
                if (TextUtils.isEmpty(author)) author = textOf(r.optJSONObject("longBylineText"));
                if (author.endsWith(" - Topic")) author = author.substring(0, author.length() - 8).trim();
                int dur = 0;
                try {
                    dur = Integer.parseInt(r.optString("lengthSeconds", "0"));
                } catch (NumberFormatException ignore) {
                }
                if (dur <= 0) dur = YouTubeMusicProvider.parseColonDuration(textOf(r.optJSONObject("lengthText")));
                final String thumb = YouTubeMusicProvider.bestThumbnail(r.optJSONObject("thumbnail"));
                final IosgramMusicTrack tr = new IosgramMusicTrack(
                    ID, vid, title, author, stub.title, dur > 0 ? dur : 0, thumb, "https://www.youtube.com/watch?v=" + vid);
                tr.trackNum = idx++;
                tr.mimeType = "audio/mp4";
                stub.tracks.add(tr);
                if (TextUtils.isEmpty(stub.coverUrl) && !TextUtils.isEmpty(thumb)) {
                    stub.coverUrl = thumb;
                }
            }
            // YouTube 2025/2026 playlist items rendered via lockupViewModel
            final ArrayList<JSONObject> lockups = new ArrayList<>();
            YouTubeMusicProvider.findObjectsByKey(root, "lockupViewModel", lockups);
            for (JSONObject lk : lockups) {
                final String cid = lk.optString("contentId", "");
                if (cid.length() != 11 || !seen.add(cid)) continue;
                final String title = viewModelTitle(lk);
                if (TextUtils.isEmpty(title)) continue;
                final String thumb = "https://i.ytimg.com/vi/" + cid + "/hqdefault.jpg";
                final IosgramMusicTrack tr = new IosgramMusicTrack(
                    ID, cid, title, stub.artist, stub.title, 0, thumb, "https://www.youtube.com/watch?v=" + cid);
                tr.trackNum = idx++;
                tr.mimeType = "audio/mp4";
                stub.tracks.add(tr);
                if (TextUtils.isEmpty(stub.coverUrl)) stub.coverUrl = thumb;
            }
            final String next = extractContinuation(root);
            stub.nextCursor = !TextUtils.isEmpty(next) && !stub.tracks.isEmpty() ? next : null;
            stub.hasMoreTracks = stub.nextCursor != null;
            // Multi-tier fallback when WEB browse returned empty tracklist (RD/Mix/OLAK/PL playlists)
            if (!isNextPage && stub.tracks.isEmpty()) {
                final String rawListId = stub.albumId.startsWith("VL") ? stub.albumId.substring(2) : stub.albumId;
                tryFetchPlaylistViaNext(rawListId, tok, stub, seen);
            }
            if (!isNextPage && stub.tracks.isEmpty()) {
                try {
                    final IosgramMusicAlbum ytmCopy = new IosgramMusicAlbum(
                        YouTubeMusicProvider.ID, stub.albumId, IosgramMusicAlbum.Kind.PLAYLIST,
                        stub.title, stub.artist, stub.year, stub.coverUrl, stub.webUrl);
                    new YouTubeMusicProvider().fetchAlbum(ytmCopy, tok);
                    for (IosgramMusicTrack t : ytmCopy.tracks) {
                        if (t != null && seen.add(t.trackId)) {
                            t.providerId = ID;
                            stub.tracks.add(t);
                        }
                    }
                    if (TextUtils.isEmpty(stub.coverUrl) && !TextUtils.isEmpty(ytmCopy.coverUrl)) stub.coverUrl = ytmCopy.coverUrl;
                } catch (Exception ignore) {
                }
            }
            if (!isNextPage && stub.tracks.isEmpty()) {
                final String rawListId = stub.albumId.startsWith("VL") ? stub.albumId.substring(2) : stub.albumId;
                tryFetchPlaylistViaPipedOrInvidious(rawListId, tok, stub, seen);
            }
            stub.trackCount = Math.max(stub.trackCount, stub.tracks.size());
            stub.kind = IosgramMusicAlbum.Kind.PLAYLIST;
        } catch (IOException ioe) {
            if (!isNextPage && stub.tracks.isEmpty()) {
                final String rawListId = stub.albumId.startsWith("VL") ? stub.albumId.substring(2) : stub.albumId;
                tryFetchPlaylistViaPipedOrInvidious(rawListId, tok, stub, new HashSet<>());
                if (!stub.tracks.isEmpty()) {
                    stub.trackCount = Math.max(stub.trackCount, stub.tracks.size());
                    stub.kind = IosgramMusicAlbum.Kind.PLAYLIST;
                    return stub;
                }
            }
            throw IosgramMusicNet.classifyError(ioe, displayName());
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("YouTube: ошибка загрузки плейлиста", "YouTube: playlist load failed"), e);
        }
        return stub;
    }

    private void tryFetchPlaylistViaNext(String listId, String tok, IosgramMusicAlbum stub, HashSet<String> seen) {
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webContext());
            req.put("playlistId", listId);
            final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                YouTubeMusicProvider.YT_API + "next?prettyPrint=false",
                "application/json", req.toString(), webHeaders(tok), 7000, 1_800_000);
            if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) return;
            final JSONObject root = new JSONObject(resp.body);
            final ArrayList<JSONObject> panelItems = new ArrayList<>();
            YouTubeMusicProvider.findObjectsByKey(root, "playlistPanelVideoRenderer", panelItems);
            int idx = stub.tracks.size() + 1;
            for (JSONObject r : panelItems) {
                final String vid = r.optString("videoId", "");
                final String title = textOf(r.optJSONObject("title"));
                if (TextUtils.isEmpty(vid) || TextUtils.isEmpty(title) || !seen.add(vid)) continue;
                String author = textOf(r.optJSONObject("shortBylineText"));
                if (author.endsWith(" - Topic")) author = author.substring(0, author.length() - 8).trim();
                final int dur = YouTubeMusicProvider.parseColonDuration(textOf(r.optJSONObject("lengthText")));
                final String thumb = YouTubeMusicProvider.bestThumbnail(r.optJSONObject("thumbnail"));
                final IosgramMusicTrack tr = new IosgramMusicTrack(
                    ID, vid, title, author, stub.title, Math.max(0, dur), thumb, "https://www.youtube.com/watch?v=" + vid);
                tr.trackNum = idx++;
                tr.mimeType = "audio/mp4";
                stub.tracks.add(tr);
                if (TextUtils.isEmpty(stub.coverUrl) && !TextUtils.isEmpty(thumb)) stub.coverUrl = thumb;
            }
        } catch (Exception ignore) {
        }
    }

    private void tryFetchPlaylistViaPipedOrInvidious(String listId, String tok, IosgramMusicAlbum stub, HashSet<String> seen) {
        final ArrayList<String> piped = new ArrayList<>();
        if (!TextUtils.isEmpty(tok) && (tok.trim().startsWith("https://") || tok.trim().startsWith("http://"))) {
            piped.add(tok.trim());
        }
        for (String s : YouTubeMusicProvider.PIPED_INSTANCES) piped.add(s);
        for (String baseRaw : piped) {
            try {
                final String base = baseRaw.endsWith("/") ? baseRaw.substring(0, baseRaw.length() - 1) : baseRaw;
                final String raw = IosgramMusicNet.get(base + "/playlists/" + IosgramMusicNet.enc(listId), null, 3500, 1_000_000);
                if (TextUtils.isEmpty(raw)) continue;
                final JSONObject root = new JSONObject(raw);
                final JSONArray streams = root.optJSONArray("relatedStreams");
                if (streams == null || streams.length() == 0) continue;
                int idx = stub.tracks.size() + 1;
                for (int i = 0; i < streams.length(); i++) {
                    final JSONObject it = streams.optJSONObject(i);
                    if (it == null) continue;
                    final Matcher vm = YouTubeMusicProvider.VIDEO_ID_RE.matcher("https://youtube.com" + it.optString("url", ""));
                    if (!vm.find()) continue;
                    final String vid = vm.group(1);
                    final String title = it.optString("title", "").trim();
                    if (title.isEmpty() || !seen.add(vid)) continue;
                    String author = it.optString("uploaderName", "").trim();
                    if (author.endsWith(" - Topic")) author = author.substring(0, author.length() - 8).trim();
                    final String thumb = it.optString("thumbnail", null);
                    final IosgramMusicTrack tr = new IosgramMusicTrack(
                        ID, vid, title, author, stub.title, Math.max(0, it.optInt("duration", 0)),
                        thumb, "https://www.youtube.com/watch?v=" + vid);
                    tr.trackNum = idx++;
                    tr.mimeType = "audio/mp4";
                    stub.tracks.add(tr);
                    if (TextUtils.isEmpty(stub.coverUrl) && !TextUtils.isEmpty(thumb)) stub.coverUrl = thumb;
                }
                if (!stub.tracks.isEmpty()) return;
            } catch (Exception ignore) {
            }
        }
        for (String baseRaw : YouTubeMusicProvider.INVIDIOUS_INSTANCES) {
            try {
                final String base = baseRaw.endsWith("/") ? baseRaw.substring(0, baseRaw.length() - 1) : baseRaw;
                final String raw = IosgramMusicNet.get(base + "/api/v1/playlists/" + IosgramMusicNet.enc(listId), null, 3500, 1_000_000);
                if (TextUtils.isEmpty(raw)) continue;
                final JSONObject root = new JSONObject(raw);
                final JSONArray videos = root.optJSONArray("videos");
                if (videos == null || videos.length() == 0) continue;
                int idx = stub.tracks.size() + 1;
                for (int i = 0; i < videos.length(); i++) {
                    final JSONObject it = videos.optJSONObject(i);
                    if (it == null) continue;
                    final String vid = it.optString("videoId", "").trim();
                    final String title = it.optString("title", "").trim();
                    if (vid.isEmpty() || title.isEmpty() || !seen.add(vid)) continue;
                    final String thumb = "https://i.ytimg.com/vi/" + vid + "/hqdefault.jpg";
                    final IosgramMusicTrack tr = new IosgramMusicTrack(
                        ID, vid, title, it.optString("author", "").trim(), stub.title,
                        Math.max(0, it.optInt("lengthSeconds", 0)), thumb, "https://www.youtube.com/watch?v=" + vid);
                    tr.trackNum = idx++;
                    tr.mimeType = "audio/mp4";
                    stub.tracks.add(tr);
                    if (TextUtils.isEmpty(stub.coverUrl)) stub.coverUrl = thumb;
                }
                if (!stub.tracks.isEmpty()) return;
            } catch (Exception ignore) {
            }
        }
    }

    @Override
    public IosgramMusicArtist fetchArtist(IosgramMusicArtist stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.artistId)) return stub;
        final String tok = effectiveToken(token);
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webContext());
            req.put("browseId", stub.artistId);
            // EgZ2aWRlb3PyBgQKAjoA = Videos tab on channel browse
            req.put("params", "EgZ2aWRlb3PyBgQKAjoA");
            final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                YouTubeMusicProvider.YT_API + "browse?prettyPrint=false",
                "application/json", req.toString(), webHeaders(tok), 8000, 2_000_000);
            if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
                throw IosgramMusicNet.httpError(resp.code, displayName(), !TextUtils.isEmpty(tok));
            }
            final JSONObject root = new JSONObject(resp.body);
            final SearchPage tmp = new SearchPage();
            tmp.category = SearchCategory.TRACKS;
            parseVideoRenderers(root, tmp.tracks, 30, stub.name);
            stub.topTracks.clear();
            stub.topTracks.addAll(tmp.tracks);
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("YouTube: ошибка загрузки канала", "YouTube: channel load failed"), e);
        }
        return stub;
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null || TextUtils.isEmpty(track.trackId)) {
            throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
                IosgramConfig.t("Некорректное видео YouTube", "Invalid YouTube track"));
        }
        return YouTubeMusicProvider.resolveYouTubeAudioStream(track.trackId, effectiveToken(token), ID);
    }

    private static void parseSearchRoot(JSONObject root, SearchPage page, int max) {
        if (page.category == SearchCategory.ALL || page.category == SearchCategory.TRACKS) {
            parseVideoRenderers(root, page.tracks, max, null);
        }
        if (page.category == SearchCategory.ALL || page.category == SearchCategory.PLAYLISTS) {
            parsePlaylists(root, page.playlists, page.category == SearchCategory.ALL ? 8 : max);
        }
        if (page.category == SearchCategory.ALL || page.category == SearchCategory.ARTISTS) {
            parseChannels(root, page.artists, page.category == SearchCategory.ALL ? 6 : max);
        }
    }

    private static void parseVideoRenderers(JSONObject root, ArrayList<IosgramMusicTrack> out, int limit, String fallbackArtist) {
        final HashSet<String> seen = new HashSet<>();
        for (IosgramMusicTrack t : out) seen.add(t.trackId);
        final String[] keys = {"videoRenderer", "videoWithContextRenderer", "compactVideoRenderer", "gridVideoRenderer"};
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        for (String key : keys) {
            YouTubeMusicProvider.findObjectsByKey(root, key, renderers);
        }
        for (JSONObject r : renderers) {
            if (out.size() >= limit) break;
            final String vid = r.optString("videoId", "");
            if (TextUtils.isEmpty(vid) || !seen.add(vid)) continue;
            String rawTitle = textOf(r.optJSONObject("title"));
            if (TextUtils.isEmpty(rawTitle)) rawTitle = textOf(r.optJSONObject("headline"));
            if (TextUtils.isEmpty(rawTitle)) continue;

            // Detect live streams explicitly instead of blindly discarding videos missing simpleText lengthText
            final String lenStr = textOf(r.optJSONObject("lengthText"));
            int dur = YouTubeMusicProvider.parseColonDuration(lenStr);
            if (dur <= 0) {
                dur = extractOverlayDuration(r.optJSONArray("thumbnailOverlays"));
            }
            if (dur <= 0 && isLiveBadge(r)) continue;

            String artist = textOf(r.optJSONObject("ownerText"));
            if (TextUtils.isEmpty(artist)) artist = textOf(r.optJSONObject("shortBylineText"));
            if (TextUtils.isEmpty(artist)) artist = textOf(r.optJSONObject("longBylineText"));
            if (TextUtils.isEmpty(artist) && fallbackArtist != null) artist = fallbackArtist;
            if (artist.endsWith(" - Topic")) artist = artist.substring(0, artist.length() - 8).trim();
            String title = rawTitle;
            final int sep = title.indexOf(" - ");
            if (sep > 1 && sep + 3 < title.length() && (artist.isEmpty() || title.length() < 90)) {
                final String left = title.substring(0, sep).trim();
                final String right = title.substring(sep + 3).trim();
                if (!left.isEmpty() && !right.isEmpty()) {
                    artist = left;
                    title = right;
                }
            }
            final String thumb = YouTubeMusicProvider.bestThumbnail(r.optJSONObject("thumbnail"));
            final IosgramMusicTrack tr = new IosgramMusicTrack(
                ID, vid, title, artist, null, dur > 0 ? dur : 0, thumb, "https://www.youtube.com/watch?v=" + vid);
            tr.mimeType = "audio/mp4";
            out.add(tr);
        }
    }

    private static int extractOverlayDuration(JSONArray overlays) {
        if (overlays == null) return 0;
        for (int i = 0; i < overlays.length(); i++) {
            final JSONObject ov = overlays.optJSONObject(i);
            if (ov == null) continue;
            final JSONObject ts = ov.optJSONObject("thumbnailOverlayTimeStatusRenderer");
            if (ts != null) {
                final String style = ts.optString("style", "");
                if ("LIVE".equalsIgnoreCase(style) || "UPCOMING".equalsIgnoreCase(style)) return 0;
                final int d = YouTubeMusicProvider.parseColonDuration(textOf(ts.optJSONObject("text")));
                if (d > 0) return d;
            }
        }
        return 0;
    }

    private static boolean isLiveBadge(JSONObject r) {
        final JSONArray badges = r.optJSONArray("badges");
        if (badges != null) {
            for (int i = 0; i < badges.length(); i++) {
                final JSONObject b = badges.optJSONObject(i);
                final JSONObject mbr = b != null ? b.optJSONObject("metadataBadgeRenderer") : null;
                if (mbr != null && mbr.optString("style", "").contains("LIVE")) return true;
            }
        }
        final JSONArray overlays = r.optJSONArray("thumbnailOverlays");
        if (overlays != null) {
            for (int i = 0; i < overlays.length(); i++) {
                final JSONObject ov = overlays.optJSONObject(i);
                final JSONObject ts = ov != null ? ov.optJSONObject("thumbnailOverlayTimeStatusRenderer") : null;
                if (ts != null && "LIVE".equalsIgnoreCase(ts.optString("style", ""))) return true;
            }
        }
        return false;
    }

    private static void parsePlaylists(JSONObject root, ArrayList<IosgramMusicAlbum> out, int limit) {
        final HashSet<String> seen = new HashSet<>();
        for (IosgramMusicAlbum a : out) seen.add(a.albumId);

        final ArrayList<JSONObject> legacy = new ArrayList<>();
        YouTubeMusicProvider.findObjectsByKey(root, "playlistRenderer", legacy);
        YouTubeMusicProvider.findObjectsByKey(root, "compactPlaylistRenderer", legacy);
        for (JSONObject r : legacy) {
            if (out.size() >= limit) break;
            final String pid = r.optString("playlistId", "").trim();
            final String title = textOf(r.optJSONObject("title"));
            if (pid.isEmpty() || title.isEmpty()) continue;
            final String bid = pid.startsWith("VL") ? pid : ("VL" + pid);
            if (!seen.add(bid)) continue;
            String author = textOf(r.optJSONObject("shortBylineText"));
            if (author.isEmpty()) author = textOf(r.optJSONObject("longBylineText"));
            String thumb = null;
            final JSONArray thumbs = r.optJSONArray("thumbnails");
            if (thumbs != null && thumbs.length() > 0) {
                thumb = YouTubeMusicProvider.bestThumbnail(thumbs.optJSONObject(0));
            }
            if (thumb == null) thumb = YouTubeMusicProvider.bestThumbnail(r.optJSONObject("thumbnail"));
            final IosgramMusicAlbum pl = new IosgramMusicAlbum(
                ID, bid, IosgramMusicAlbum.Kind.PLAYLIST, title, author, "", thumb,
                "https://www.youtube.com/playlist?list=" + pid);
            pl.trackCount = parseFirstInt(r.optString("videoCount", textOf(r.optJSONObject("videoCountText"))));
            out.add(pl);
        }

        // Modern 2025/2026 YouTube InnerTube emits lockupViewModel for playlists
        final ArrayList<JSONObject> lockups = new ArrayList<>();
        YouTubeMusicProvider.findObjectsByKey(root, "lockupViewModel", lockups);
        for (JSONObject l : lockups) {
            if (out.size() >= limit) break;
            final String contentType = l.optString("contentType", "");
            if (!contentType.contains("PLAYLIST") && !contentType.contains("ALBUM")) continue;
            final String pid = l.optString("contentId", "").trim();
            if (pid.isEmpty()) continue;
            final String bid = pid.startsWith("VL") ? pid : ("VL" + pid);
            if (!seen.add(bid)) continue;
            final JSONObject meta = l.optJSONObject("metadata");
            final JSONObject lmv = meta != null ? meta.optJSONObject("lockupMetadataViewModel") : null;
            final JSONObject titleObj = lmv != null ? lmv.optJSONObject("title") : null;
            final String title = titleObj != null ? titleObj.optString("content", "").trim() : "";
            if (title.isEmpty()) continue;
            String author = "";
            final JSONObject metaInner = lmv.optJSONObject("metadata");
            final JSONObject cmv = metaInner != null ? metaInner.optJSONObject("contentMetadataViewModel") : null;
            final JSONArray rows = cmv != null ? cmv.optJSONArray("metadataRows") : null;
            if (rows != null && rows.length() > 0) {
                final JSONObject r0 = rows.optJSONObject(0);
                final JSONArray parts = r0 != null ? r0.optJSONArray("metadataParts") : null;
                if (parts != null && parts.length() > 0) {
                    final JSONObject p0 = parts.optJSONObject(0);
                    final JSONObject txt = p0 != null ? p0.optJSONObject("text") : null;
                    if (txt != null) author = txt.optString("content", "").trim();
                }
            }
            String thumb = null;
            final ArrayList<JSONObject> imgObjs = new ArrayList<>();
            YouTubeMusicProvider.findObjectsByKey(l.opt("contentImage"), "image", imgObjs);
            for (JSONObject img : imgObjs) {
                final JSONArray srcs = img.optJSONArray("sources");
                if (srcs != null && srcs.length() > 0) {
                    final JSONObject last = srcs.optJSONObject(srcs.length() - 1);
                    if (last != null && !TextUtils.isEmpty(last.optString("url"))) {
                        thumb = last.optString("url");
                        break;
                    }
                }
            }
            final IosgramMusicAlbum pl = new IosgramMusicAlbum(
                ID, bid, IosgramMusicAlbum.Kind.PLAYLIST, title, author, "", thumb,
                "https://www.youtube.com/playlist?list=" + pid);
            out.add(pl);
        }
    }

    private static void parseChannels(JSONObject root, ArrayList<IosgramMusicArtist> out, int limit) {
        final HashSet<String> seen = new HashSet<>();
        final ArrayList<JSONObject> channels = new ArrayList<>();
        YouTubeMusicProvider.findObjectsByKey(root, "channelRenderer", channels);
        YouTubeMusicProvider.findObjectsByKey(root, "compactChannelRenderer", channels);
        for (JSONObject r : channels) {
            if (out.size() >= limit) break;
            final String cid = r.optString("channelId", "").trim();
            final String name = textOf(r.optJSONObject("title"));
            if (cid.isEmpty() || name.isEmpty() || !seen.add(cid)) continue;
            String sub = textOf(r.optJSONObject("videoCountText"));
            if (sub.isEmpty()) sub = textOf(r.optJSONObject("subscriberCountText"));
            String avatar = YouTubeMusicProvider.bestThumbnail(r.optJSONObject("thumbnail"));
            if (avatar != null && avatar.startsWith("//")) avatar = "https:" + avatar;
            out.add(new IosgramMusicArtist(ID, cid, name, sub, avatar, "https://www.youtube.com/channel/" + cid));
        }
    }

    static String extractContinuation(JSONObject root) {
        final ArrayList<JSONObject> cmds = new ArrayList<>();
        YouTubeMusicProvider.findObjectsByKey(root, "continuationCommand", cmds);
        for (JSONObject c : cmds) {
            final String tok = c.optString("token", "").trim();
            if (!tok.isEmpty()) return tok;
        }
        final ArrayList<JSONObject> nexts = new ArrayList<>();
        YouTubeMusicProvider.findObjectsByKey(root, "nextContinuationData", nexts);
        for (JSONObject n : nexts) {
            final String tok = n.optString("continuation", "").trim();
            if (!tok.isEmpty()) return tok;
        }
        return null;
    }

    private static String viewModelTitle(JSONObject ph) {
        final JSONObject t = ph.optJSONObject("title");
        final JSONObject dtv = t != null ? t.optJSONObject("dynamicTextViewModel") : null;
        final JSONObject txt = dtv != null ? dtv.optJSONObject("text") : null;
        return txt != null ? txt.optString("content", "").trim() : "";
    }

    static int parseFirstInt(String raw) {
        if (TextUtils.isEmpty(raw)) return 0;
        final String digits = raw.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return 0;
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException ignore) {
            return 0;
        }
    }

    static String textOf(JSONObject obj) {
        if (obj == null) return "";
        final String simple = obj.optString("simpleText", "");
        if (!TextUtils.isEmpty(simple)) return simple.trim();
        return YouTubeMusicProvider.joinRuns(YouTubeMusicProvider.optRuns(obj));
    }
}
