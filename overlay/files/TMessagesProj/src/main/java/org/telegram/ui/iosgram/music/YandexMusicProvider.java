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
import java.util.regex.Pattern;

/**
 * Native Yandex Music HTTP API provider ({@code api.music.yandex.net}).
 * <ul>
 *   <li>Full typed catalog search across {@code ALL} (incl. {@code result.best}), {@code TRACKS}
 *       ({@code type=track}), {@code ALBUMS} ({@code type=album}), {@code PLAYLISTS}
 *       ({@code type=playlist}), and {@code ARTISTS} ({@code type=artist}) with true page pagination.</li>
 *   <li>Full album, playlist ({@code pl:<uid>:<kind>} and {@code plu:<uuid>} incl. {@code lk.}
 *       universal share links + {@code TrackShort} batch hydration), and artist brief-info browse.</li>
 *   <li>Honest full-vs-preview detection: Yandex Music's API strictly serves 30 s previews without
 *       an active Yandex Plus OAuth token (or {@code Session_id} cookie). Preview-only tracks are
 *       explicitly tagged {@code isPreview = true} with {@code previewDurationSec = 30}; cross-provider
 *       substitution never happens silently.</li>
 *   <li>Supports both legacy signed {@code /download-info} (MP3/AAC up to 320 kbps) and modern
 *       HMAC-SHA256 signed {@code /get-file-info} (HQ raw transport, MarshalX v3.2 signing) for
 *       authenticated sessions. Never sends credentials to CDN hosts.</li>
 * </ul>
 */
public final class YandexMusicProvider implements IosgramMusicProvider {

    public static final String ID = "yandex";
    private static final String API = "https://api.music.yandex.net";
    private static final String SIGN_SALT = "XGRlBW9FXlekgbPrRHuSiA";
    private static final String CLIENT_HEADER = "YandexMusicAndroid/24023621";
    private static final String DESKTOP_CLIENT_HEADER = "YandexMusicDesktopAppWindows/5.95.0";
    private static final String DESKTOP_SIGN_KEY = "kzqU4XhfCaY6B6JTHODeq5";

    private static final Pattern TRACK_URL_RE = Pattern.compile("music\\.yandex\\.[a-z]+/(?:album/(\\d+)/)?track/(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern ALBUM_URL_RE = Pattern.compile("music\\.yandex\\.[a-z]+/album/(\\d+)(?:\\?|$|/)", Pattern.CASE_INSENSITIVE);
    private static final Pattern ARTIST_URL_RE = Pattern.compile("music\\.yandex\\.[a-z]+/artist/(\\d+)(?:\\?|$|/)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLAYLIST_URL_RE = Pattern.compile("music\\.yandex\\.[a-z]+/users/([^/?#]+)/playlists/(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern UNIVERSAL_PLAYLIST_URL_RE = Pattern.compile("music\\.yandex\\.[a-z]+/playlists/([a-zA-Z0-9._-]+)", Pattern.CASE_INSENSITIVE);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return IosgramConfig.t("Яндекс Музыка", "Yandex Music");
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
            Capability.USER_LIBRARY,
            Capability.HIGH_BITRATE,
            Capability.PREVIEW_FALLBACK
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return IosgramConfig.t(
            "Без токена API Яндекс Музыки отдаёт только 30-секундные превью. Укажите OAuth-токен (y0_...) с подпиской Яндекс Плюс или Cookie (Session_id=...) для полных треков 320 кбит/с и импорта «Мне нравится».",
            "Without a token, Yandex Music's API only serves 30-second previews. Enter a Yandex Plus OAuth token (y0_...) or session Cookie (Session_id=...) for full 320 kbps tracks and Liked Tracks import.");
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        return url.toLowerCase(Locale.ROOT).contains("music.yandex.");
    }

    private static Map<String, String> apiHeaders(String token, String clientHeader) {
        final Map<String, String> h = new HashMap<>();
        h.put("X-Yandex-Music-Client", clientHeader != null ? clientHeader : CLIENT_HEADER);
        h.put("User-Agent", clientHeader != null ? clientHeader : CLIENT_HEADER);
        h.put("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8");
        if (!TextUtils.isEmpty(token)) {
            final String t = token.trim();
            if (t.contains("Session_id=") || t.contains("yandexuid=") || (t.contains("=") && t.contains(";"))) {
                h.put("Cookie", t);
            } else {
                h.put("Authorization", t.startsWith("OAuth ") ? t : ("OAuth " + t));
            }
        }
        return h;
    }

    private static Map<String, String> apiHeaders(String token) {
        return apiHeaders(token, CLIENT_HEADER);
    }

    private static Map<String, String> cdnHeaders() {
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", CLIENT_HEADER);
        return h;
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

        int pageNum = 0;
        if (!TextUtils.isEmpty(cursor)) {
            try {
                pageNum = Math.max(0, Integer.parseInt(cursor.trim()));
            } catch (NumberFormatException ignore) {
            }
        }
        final String apiType;
        switch (page.category) {
            case TRACKS: apiType = "track"; break;
            case ALBUMS: apiType = "album"; break;
            case PLAYLISTS: apiType = "playlist"; break;
            case ARTISTS: apiType = "artist"; break;
            default: apiType = "all"; break;
        }
        final boolean hasTok = !TextUtils.isEmpty(token);
        final IosgramMusicNet.Response resp;
        try {
            resp = IosgramMusicNet.getWithStatus(
                API + "/search?text=" + IosgramMusicNet.enc(query) + "&page=" + pageNum + "&type=" + apiType + "&nocorrect=false",
                apiHeaders(token), 8000, 2_000_000);
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        }
        if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
            throw IosgramMusicNet.httpError(resp.code, displayName(), hasTok);
        }
        try {
            final JSONObject root = new JSONObject(resp.body);
            final JSONObject res = root.optJSONObject("result");
            if (res == null) return page;

            final HashSet<String> seenTracks = new HashSet<>();
            final HashSet<String> seenAlbums = new HashSet<>();
            final HashSet<String> seenPlaylists = new HashSet<>();
            final HashSet<String> seenArtists = new HashSet<>();

            // Promoted best match in ALL mode (first page)
            if (page.category == SearchCategory.ALL && pageNum == 0) {
                final JSONObject best = res.optJSONObject("best");
                if (best != null) {
                    final String bType = best.optString("type", "");
                    final JSONObject bRes = best.optJSONObject("result");
                    if ("track".equals(bType)) {
                        final IosgramMusicTrack tr = parseTrack(bRes, hasTok);
                        if (tr != null && seenTracks.add(tr.trackId)) page.tracks.add(tr);
                    } else if ("album".equals(bType)) {
                        final IosgramMusicAlbum al = parseAlbum(bRes);
                        if (al != null && seenAlbums.add(al.albumId)) page.albums.add(al);
                    } else if ("playlist".equals(bType)) {
                        final IosgramMusicAlbum pl = parsePlaylistSummary(bRes);
                        if (pl != null && seenPlaylists.add(pl.albumId)) page.playlists.add(pl);
                    } else if ("artist".equals(bType)) {
                        final IosgramMusicArtist ar = parseArtist(bRes);
                        if (ar != null && seenArtists.add(ar.artistId)) page.artists.add(ar);
                    }
                }
            }

            boolean more = false;
            final int cap = Math.max(10, Math.min(40, limit));

            final JSONObject tracksObj = res.optJSONObject("tracks");
            if (tracksObj != null && (page.category == SearchCategory.ALL || page.category == SearchCategory.TRACKS)) {
                final JSONArray arr = tracksObj.optJSONArray("results");
                if (arr != null) {
                    for (int i = 0; i < arr.length() && page.tracks.size() < cap; i++) {
                        final IosgramMusicTrack tr = parseTrack(arr.optJSONObject(i), hasTok);
                        if (tr != null && seenTracks.add(tr.trackId)) page.tracks.add(tr);
                    }
                }
                if (page.category == SearchCategory.TRACKS || page.category == SearchCategory.ALL) {
                    more |= hasMorePages(tracksObj, pageNum);
                }
            }

            final JSONObject albumsObj = res.optJSONObject("albums");
            if (albumsObj != null && (page.category == SearchCategory.ALL || page.category == SearchCategory.ALBUMS)) {
                final JSONArray arr = albumsObj.optJSONArray("results");
                final int aCap = page.category == SearchCategory.ALL ? 10 : cap;
                if (arr != null) {
                    for (int i = 0; i < arr.length() && page.albums.size() < aCap; i++) {
                        final IosgramMusicAlbum al = parseAlbum(arr.optJSONObject(i));
                        if (al != null && seenAlbums.add(al.albumId)) page.albums.add(al);
                    }
                }
                if (page.category == SearchCategory.ALBUMS) more |= hasMorePages(albumsObj, pageNum);
            }

            final JSONObject playlistsObj = res.optJSONObject("playlists");
            if (playlistsObj != null && (page.category == SearchCategory.ALL || page.category == SearchCategory.PLAYLISTS)) {
                final JSONArray arr = playlistsObj.optJSONArray("results");
                final int pCap = page.category == SearchCategory.ALL ? 10 : cap;
                if (arr != null) {
                    for (int i = 0; i < arr.length() && page.playlists.size() < pCap; i++) {
                        final IosgramMusicAlbum pl = parsePlaylistSummary(arr.optJSONObject(i));
                        if (pl != null && seenPlaylists.add(pl.albumId)) page.playlists.add(pl);
                    }
                }
                if (page.category == SearchCategory.PLAYLISTS) more |= hasMorePages(playlistsObj, pageNum);
            }

            final JSONObject artistsObj = res.optJSONObject("artists");
            if (artistsObj != null && (page.category == SearchCategory.ALL || page.category == SearchCategory.ARTISTS)) {
                final JSONArray arr = artistsObj.optJSONArray("results");
                final int rCap = page.category == SearchCategory.ALL ? 8 : cap;
                if (arr != null) {
                    for (int i = 0; i < arr.length() && page.artists.size() < rCap; i++) {
                        final IosgramMusicArtist ar = parseArtist(arr.optJSONObject(i));
                        if (ar != null && seenArtists.add(ar.artistId)) page.artists.add(ar);
                    }
                }
                if (page.category == SearchCategory.ARTISTS) more |= hasMorePages(artistsObj, pageNum);
            }

            if (more && !page.isEmpty()) {
                page.nextCursor = String.valueOf(pageNum + 1);
                page.hasMore = true;
            }
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("Яндекс Музыка: ошибка разбора ответа", "Yandex Music search parse failed"), e);
        }
        return page;
    }

    private static boolean hasMorePages(JSONObject block, int currentPage) {
        final int total = block.optInt("total", 0);
        final int perPage = block.optInt("perPage", 20);
        if (perPage <= 0 || total <= 0) return false;
        return (long) (currentPage + 1) * perPage < total;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        page.providerId = ID;
        if (TextUtils.isEmpty(url)) return page;
        final boolean hasTok = !TextUtils.isEmpty(token);
        final Matcher tm = TRACK_URL_RE.matcher(url);
        if (tm.find()) {
            final String trackId = tm.group(2);
            final IosgramMusicNet.Response resp = IosgramMusicNet.getWithStatus(
                API + "/tracks/" + IosgramMusicNet.enc(trackId), apiHeaders(token), 8500, 512_000);
            if (!resp.isSuccess()) throw IosgramMusicNet.httpError(resp.code, displayName(), hasTok);
            if (!TextUtils.isEmpty(resp.body)) {
                try {
                    final JSONArray res = new JSONObject(resp.body).optJSONArray("result");
                    if (res != null && res.length() > 0) {
                        final IosgramMusicTrack tr = parseTrack(res.optJSONObject(0), hasTok);
                        if (tr != null) page.tracks.add(tr);
                    }
                } catch (Exception ignore) {
                }
            }
            return page;
        }
        final Matcher pm = PLAYLIST_URL_RE.matcher(url);
        if (pm.find()) {
            final String uid = pm.group(1);
            final String kind = pm.group(2);
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(
                ID, "pl:" + uid + ":" + kind, IosgramMusicAlbum.Kind.PLAYLIST, "", uid, "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null) {
                page.playlists.add(full);
                page.tracks.addAll(full.tracks);
            }
            return page;
        }
        final Matcher um = UNIVERSAL_PLAYLIST_URL_RE.matcher(url);
        if (um.find()) {
            final String uuid = um.group(1);
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(
                ID, "plu:" + uuid, IosgramMusicAlbum.Kind.PLAYLIST, "", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null) {
                page.playlists.add(full);
                page.tracks.addAll(full.tracks);
            }
            return page;
        }
        final Matcher arm = ARTIST_URL_RE.matcher(url);
        if (arm.find()) {
            final IosgramMusicArtist stub = new IosgramMusicArtist(ID, arm.group(1), "", "", null, url);
            final IosgramMusicArtist full = fetchArtist(stub, token);
            page.artists.add(full);
            page.tracks.addAll(full.topTracks);
            page.albums.addAll(full.albums);
            return page;
        }
        final Matcher am = ALBUM_URL_RE.matcher(url);
        if (am.find()) {
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(ID, am.group(1), IosgramMusicAlbum.Kind.ALBUM, "", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null && (!TextUtils.isEmpty(full.title) || !full.tracks.isEmpty())) {
                page.albums.add(full);
                page.tracks.addAll(full.tracks);
            }
        }
        return page;
    }

    @Override
    public SearchPage fetchUserLibrary(String token, int limit) throws IOException {
        final SearchPage page = new SearchPage();
        page.providerId = ID;
        if (TextUtils.isEmpty(token)) {
            throw new AuthException(ErrorKind.AUTH_REQUIRED,
                IosgramConfig.t("Требуется OAuth-токен Яндекс Музыки", "Yandex OAuth token required"), 0);
        }
        final Map<String, String> h = apiHeaders(token);
        final IosgramMusicNet.Response st = IosgramMusicNet.getWithStatus(API + "/account/status", h, 8000, 131_072);
        if (!st.isSuccess() || TextUtils.isEmpty(st.body)) {
            throw IosgramMusicNet.httpError(st.code, displayName(), true);
        }
        try {
            final JSONObject account = new JSONObject(st.body).optJSONObject("result");
            final JSONObject accInner = account != null ? account.optJSONObject("account") : null;
            final long uid = accInner != null ? accInner.optLong("uid", 0L) : 0L;
            if (uid <= 0L) {
                throw new AuthException(ErrorKind.AUTH_EXPIRED,
                    IosgramConfig.t("Не удалось определить аккаунт Яндекса — проверьте токен", "Yandex account UID missing — check token"), 401);
            }
            final String likesRaw = IosgramMusicNet.get(
                API + "/users/" + uid + "/likes/tracks", h, 9000, 1_500_000);
            if (TextUtils.isEmpty(likesRaw)) return page;
            final JSONObject lib = new JSONObject(likesRaw).optJSONObject("result");
            final JSONObject libInner = lib != null ? lib.optJSONObject("library") : null;
            final JSONArray arr = libInner != null ? libInner.optJSONArray("tracks") : null;
            if (arr == null || arr.length() == 0) return page;
            final int max = Math.max(10, Math.min(200, limit));
            final ArrayList<String> ids = new ArrayList<>();
            for (int i = 0; i < arr.length() && ids.size() < max; i++) {
                final JSONObject t = arr.optJSONObject(i);
                if (t == null) continue;
                final String tid = t.optString("id", "").trim();
                final String aid = t.optString("albumId", "").trim();
                if (!tid.isEmpty()) ids.add(aid.isEmpty() ? tid : (tid + ":" + aid));
            }
            hydrateTrackIds(ids, h, true, page.tracks);
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("Яндекс Музыка: ошибка импорта медиатеки", "Yandex liked tracks parse failed"), e);
        }
        return page;
    }

    private static void hydrateTrackIds(ArrayList<String> ids, Map<String, String> h, boolean hasTok, ArrayList<IosgramMusicTrack> out) throws Exception {
        for (int start = 0; start < ids.size(); start += 50) {
            IosgramMusicNet.checkNotCancelled();
            final int end = Math.min(ids.size(), start + 50);
            final Map<String, String> form = new HashMap<>();
            form.put("track-ids", TextUtils.join(",", ids.subList(start, end)));
            final String trRaw = IosgramMusicNet.postForm(API + "/tracks", form, h, 9000, 1_800_000);
            if (TextUtils.isEmpty(trRaw)) continue;
            final JSONArray trArr = new JSONObject(trRaw).optJSONArray("result");
            if (trArr == null) continue;
            for (int j = 0; j < trArr.length(); j++) {
                final IosgramMusicTrack tr = parseTrack(trArr.optJSONObject(j), hasTok);
                if (tr != null) out.add(tr);
            }
        }
    }

    @Override
    public IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.albumId)) return stub;
        final boolean hasTok = !TextUtils.isEmpty(token);
        final Map<String, String> h = apiHeaders(token);

        // Full playlist hydration for pl:<uid>:<kind> and plu:<uuid> (fixes empty playlist stub bug!)
        if (stub.albumId.startsWith("pl:") || stub.albumId.startsWith("plu:")) {
            final String url;
            if (stub.albumId.startsWith("pl:")) {
                final String[] parts = stub.albumId.split(":", 3);
                if (parts.length < 3) return stub;
                url = API + "/users/" + IosgramMusicNet.enc(parts[1]) + "/playlists/" + IosgramMusicNet.enc(parts[2]);
            } else {
                final String uuid = stub.albumId.substring(4);
                url = API + "/playlist/" + IosgramMusicNet.enc(uuid);
            }
            final IosgramMusicNet.Response resp;
            try {
                resp = IosgramMusicNet.getWithStatus(url, h, 9500, 2_400_000);
            } catch (IOException ioe) {
                throw IosgramMusicNet.classifyError(ioe, displayName());
            }
            if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
                throw IosgramMusicNet.httpError(resp.code, displayName(), hasTok);
            }
            try {
                final JSONObject res = new JSONObject(resp.body).optJSONObject("result");
                if (res == null) return stub;
                final String title = res.optString("title", stub.title);
                final JSONObject owner = res.optJSONObject("owner");
                final String author = owner != null ? owner.optString("name", owner.optString("login", stub.artist)) : stub.artist;
                final String cover = extractCover(res);
                final IosgramMusicAlbum pl = new IosgramMusicAlbum(
                    ID, stub.albumId, IosgramMusicAlbum.Kind.PLAYLIST,
                    !TextUtils.isEmpty(title) ? title : "Playlist",
                    author != null ? author : "", "",
                    !TextUtils.isEmpty(cover) ? cover : stub.coverUrl,
                    stub.webUrl);
                pl.description = res.optString("description", "").trim();
                pl.trackCount = res.optInt("trackCount", 0);
                final JSONArray tracks = res.optJSONArray("tracks");
                final ArrayList<String> shortIds = new ArrayList<>();
                if (tracks != null) {
                    int num = 1;
                    for (int i = 0; i < tracks.length() && i < 200; i++) {
                        final JSONObject entry = tracks.optJSONObject(i);
                        if (entry == null) continue;
                        final JSONObject inner = entry.has("track") ? entry.optJSONObject("track") : entry;
                        final IosgramMusicTrack tr = parseTrack(inner, hasTok);
                        if (tr != null) {
                            tr.trackNum = num++;
                            pl.tracks.add(tr);
                        } else {
                            final String tid = entry.optString("id", "").trim();
                            final String aid = entry.optString("albumId", "").trim();
                            if (!tid.isEmpty()) shortIds.add(aid.isEmpty() ? tid : (tid + ":" + aid));
                        }
                    }
                }
                if (pl.tracks.isEmpty() && !shortIds.isEmpty()) {
                    hydrateTrackIds(shortIds, h, hasTok, pl.tracks);
                    for (int i = 0; i < pl.tracks.size(); i++) pl.tracks.get(i).trackNum = i + 1;
                }
                pl.trackCount = Math.max(pl.trackCount, pl.tracks.size());
                return pl;
            } catch (Exception e) {
                throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                    IosgramConfig.t("Яндекс Музыка: ошибка загрузки плейлиста", "Yandex playlist parse failed"), e);
            }
        }

        // Standard album hydration
        final IosgramMusicNet.Response resp;
        try {
            resp = IosgramMusicNet.getWithStatus(
                API + "/albums/" + IosgramMusicNet.enc(stub.albumId) + "/with-tracks", h, 9500, 2_400_000);
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        }
        if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
            throw IosgramMusicNet.httpError(resp.code, displayName(), hasTok);
        }
        try {
            final JSONObject res = new JSONObject(resp.body).optJSONObject("result");
            final IosgramMusicAlbum parsed = parseAlbum(res);
            if (parsed == null) return stub;
            final JSONArray volumes = res.optJSONArray("volumes");
            if (volumes != null) {
                int num = 1;
                for (int v = 0; v < volumes.length(); v++) {
                    final JSONArray vol = volumes.optJSONArray(v);
                    if (vol == null) continue;
                    for (int i = 0; i < vol.length(); i++) {
                        final IosgramMusicTrack tr = parseTrack(vol.optJSONObject(i), hasTok);
                        if (tr != null) {
                            if (TextUtils.isEmpty(tr.album)) tr.album = parsed.title;
                            if (TextUtils.isEmpty(tr.coverUrl)) tr.coverUrl = parsed.coverUrl;
                            tr.trackNum = num++;
                            parsed.tracks.add(tr);
                        }
                    }
                }
            }
            parsed.trackCount = Math.max(parsed.trackCount, parsed.tracks.size());
            return parsed;
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("Яндекс Музыка: ошибка загрузки альбома", "Yandex album parse failed"), e);
        }
    }

    @Override
    public IosgramMusicArtist fetchArtist(IosgramMusicArtist stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.artistId)) return stub;
        final boolean hasTok = !TextUtils.isEmpty(token);
        final IosgramMusicNet.Response resp;
        try {
            resp = IosgramMusicNet.getWithStatus(
                API + "/artists/" + IosgramMusicNet.enc(stub.artistId) + "/brief-info",
                apiHeaders(token), 9000, 2_000_000);
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        }
        if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
            throw IosgramMusicNet.httpError(resp.code, displayName(), hasTok);
        }
        try {
            final JSONObject res = new JSONObject(resp.body).optJSONObject("result");
            if (res == null) return stub;
            final JSONObject artistObj = res.optJSONObject("artist");
            if (artistObj != null) {
                final IosgramMusicArtist p = parseArtist(artistObj);
                if (p != null) {
                    if (!TextUtils.isEmpty(p.name)) stub.name = p.name;
                    if (!TextUtils.isEmpty(p.avatarUrl)) stub.avatarUrl = p.avatarUrl;
                    if (!TextUtils.isEmpty(p.subtitle)) stub.subtitle = p.subtitle;
                }
            }
            stub.topTracks.clear();
            final JSONArray pop = res.optJSONArray("popularTracks");
            if (pop != null) {
                for (int i = 0; i < pop.length() && i < 30; i++) {
                    final IosgramMusicTrack tr = parseTrack(pop.optJSONObject(i), hasTok);
                    if (tr != null) stub.topTracks.add(tr);
                }
            }
            stub.albums.clear();
            final JSONArray albs = res.optJSONArray("albums");
            if (albs != null) {
                for (int i = 0; i < albs.length() && i < 20; i++) {
                    final IosgramMusicAlbum al = parseAlbum(albs.optJSONObject(i));
                    if (al != null) stub.albums.add(al);
                }
            }
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("Яндекс Музыка: ошибка загрузки артиста", "Yandex artist parse failed"), e);
        }
        return stub;
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null || TextUtils.isEmpty(track.trackId)) {
            throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
                IosgramConfig.t("Некорректный трек Яндекс Музыки", "Invalid Yandex Music track"));
        }
        final boolean hasTok = !TextUtils.isEmpty(token);
        final IosgramMusicNet.Response resp;
        try {
            resp = IosgramMusicNet.getWithStatus(
                API + "/tracks/" + IosgramMusicNet.enc(track.trackId) + "/download-info",
                apiHeaders(token), 8000, 131_072);
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        }
        if ((resp.code == 401 || resp.code == 403) && hasTok) {
            IosgramMusicProviders.recordAuthError(ID,
                IosgramConfig.t("Недействительный или просроченный токен Яндекса", "Invalid or expired Yandex token"));
        }
        JSONObject previewCandidate = null;
        if (resp.isSuccess() && !TextUtils.isEmpty(resp.body)) {
            try {
                final JSONArray arr = new JSONObject(resp.body).optJSONArray("result");
                if (arr != null && arr.length() > 0) {
                    JSONObject bestFull = null;
                    int bestScore = -1;
                    for (int i = 0; i < arr.length(); i++) {
                        final JSONObject item = arr.optJSONObject(i);
                        if (item == null) continue;
                        if (item.optBoolean("preview", false)) {
                            if (previewCandidate == null || item.optInt("bitrateInKbps", 0) > previewCandidate.optInt("bitrateInKbps", 0)) {
                                previewCandidate = item;
                            }
                            continue;
                        }
                        final String codec = item.optString("codec", "");
                        final int score = item.optInt("bitrateInKbps", 0) + ("mp3".equalsIgnoreCase(codec) ? 10 : 0);
                        if (score > bestScore) {
                            bestScore = score;
                            bestFull = item;
                        }
                    }
                    if (bestFull != null) {
                        final IosgramMusicStream full = buildSignedDownloadStream(bestFull, token, false, track.durationSec);
                        if (full != null) {
                            track.isPreview = false;
                            track.previewDurationSec = 0;
                            track.resolvedFromProviderId = ID;
                            return full;
                        }
                    }
                }
            } catch (Exception ignore) {
            }
        }

        // Modern HMAC-SHA256 signed /get-file-info (HQ unencrypted raw stream) when user has a token/cookie
        if (hasTok) {
            final IosgramMusicStream v3 = tryModernGetFileInfo(track, token);
            if (v3 != null && !v3.isPreview) {
                track.isPreview = false;
                track.previewDurationSec = 0;
                track.resolvedFromProviderId = ID;
                return v3;
            }
        }

        // Strict isolation by default: NEVER silently substitute another provider unless user opted in
        if (IosgramMusicProviders.allowCrossProviderFallback()) {
            final IosgramMusicStream fallback = IosgramMusicProviders.resolveCrossProviderFallback(track, ID);
            if (fallback != null) {
                track.isPreview = false;
                track.previewDurationSec = 0;
                return fallback;
            }
        }

        // Honest 30-second preview playback (marked clearly in UI)
        if (previewCandidate != null) {
            try {
                final int prevDur = track.previewDurationSec > 0 ? track.previewDurationSec : 30;
                final IosgramMusicStream prev = buildSignedDownloadStream(previewCandidate, token, true, prevDur);
                if (prev != null) {
                    track.isPreview = true;
                    track.previewDurationSec = prevDur;
                    track.resolvedFromProviderId = ID;
                    return prev;
                }
            } catch (Exception ignore) {
            }
        }
        if (resp.code == 401 || resp.code == 403) {
            throw IosgramMusicNet.httpError(resp.code, displayName(), hasTok);
        }
        throw new ProviderException(ErrorKind.UNAVAILABLE, resp.code,
            IosgramConfig.t("Яндекс Музыка: поток недоступен (добавьте OAuth-токен в «Источниках»)",
                "Yandex Music stream unavailable (configure OAuth token in Music Sources)"));
    }

    /**
     * Calls modern {@code /get-file-info} endpoint using MarshalX v3.2 HMAC-SHA256 signing
     * ({@code ts + trackId + quality + codecsJoinedWithoutCommas + transport}).
     */
    private IosgramMusicStream tryModernGetFileInfo(IosgramMusicTrack track, String token) {
        try {
            final long ts = System.currentTimeMillis() / 1000L;
            final String numericId = track.trackId.contains(":") ? track.trackId.substring(0, track.trackId.indexOf(':')) : track.trackId;
            final String quality = "hq";
            final String codecsParam = "aac,mp3";
            final String codecsSign = "aacmp3";
            final String transport = "raw";
            final String sign = IosgramMusicNet.hmacSha256Base64NoPad(
                DESKTOP_SIGN_KEY, ts + numericId + quality + codecsSign + transport);
            if (TextUtils.isEmpty(sign)) return null;
            final String url = API + "/get-file-info?ts=" + ts
                + "&trackId=" + IosgramMusicNet.enc(numericId)
                + "&quality=" + quality
                + "&codecs=" + IosgramMusicNet.enc(codecsParam)
                + "&transports=" + transport
                + "&sign=" + IosgramMusicNet.enc(sign);
            final IosgramMusicNet.Response r = IosgramMusicNet.getWithStatus(
                url, apiHeaders(token, DESKTOP_CLIENT_HEADER), 7000, 65536);
            if (!r.isSuccess() || TextUtils.isEmpty(r.body)) return null;
            final JSONObject res = new JSONObject(r.body).optJSONObject("result");
            final JSONObject info = res != null ? res.optJSONObject("downloadInfo") : null;
            if (info == null) return null;
            final String dlUrl = info.optString("url", "").trim();
            if (TextUtils.isEmpty(dlUrl)) return null;
            final String lowUrl = dlUrl.toLowerCase(Locale.ROOT);
            final boolean smartPreview = lowUrl.contains("smart_preview") || lowUrl.contains("preview")
                || info.optBoolean("preview", false);
            final String codec = info.optString("codec", "mp3").toLowerCase(Locale.ROOT);
            final int br = info.optInt("bitrate", 0);
            final String mime = codec.contains("flac") ? "audio/flac"
                : (codec.contains("aac") || codec.contains("mp4") ? "audio/mp4" : "audio/mpeg");
            final IosgramMusicStream s = new IosgramMusicStream(
                dlUrl, mime, false, 10 * 60_000L, smartPreview, br,
                smartPreview ? 30 : track.durationSec);
            s.resolvedFromProviderId = ID;
            // Never leak Authorization/Cookie to strm.yandex.net storage CDN
            s.headers.putAll(cdnHeaders());
            return s;
        } catch (Throwable ignore) {
            return null;
        }
    }

    private IosgramMusicStream buildSignedDownloadStream(JSONObject item, String token, boolean isPreview, int durSec) throws Exception {
        final String dlInfoUrl = item.optString("downloadInfoUrl", "");
        if (TextUtils.isEmpty(dlInfoUrl)) return null;
        final String sep = dlInfoUrl.contains("?") ? "&" : "?";
        final String infoJson = IosgramMusicNet.get(dlInfoUrl + sep + "format=json", apiHeaders(token), 8000, 65536);
        if (TextUtils.isEmpty(infoJson)) return null;
        final JSONObject info = new JSONObject(infoJson);
        final String host = info.optString("host", "");
        final String path = info.optString("path", "");
        final String ts = info.optString("ts", "");
        final String s = info.optString("s", "");
        if (TextUtils.isEmpty(host) || TextUtils.isEmpty(path) || TextUtils.isEmpty(ts) || TextUtils.isEmpty(s)) {
            return null;
        }
        final String subPath = path.startsWith("/") ? path.substring(1) : path;
        final String sign = IosgramMusicNet.md5Hex(SIGN_SALT + subPath + s);
        final String directUrl = "https://" + host + "/get-mp3/" + sign + "/" + ts + path;
        final String codec = item.optString("codec", "mp3").toLowerCase(Locale.ROOT);
        final int br = item.optInt("bitrateInKbps", 0);
        final String mime = codec.contains("aac") || codec.contains("mp4") ? "audio/mp4" : "audio/mpeg";
        final IosgramMusicStream stream = new IosgramMusicStream(
            directUrl, mime, codec.contains("hls"), 10 * 60_000L, isPreview, br, durSec);
        stream.resolvedFromProviderId = ID;
        // Never leak Authorization/Cookie to CDN storage hosts
        stream.headers.putAll(cdnHeaders());
        return stream;
    }

    private static IosgramMusicTrack parseTrack(JSONObject obj, boolean hasToken) {
        if (obj == null) return null;
        final String id = obj.optString("id", "").trim();
        final String title = obj.optString("title", "").trim();
        if (id.isEmpty() || title.isEmpty()) return null;
        if (obj.has("available") && !obj.optBoolean("available", true)) return null;
        final String version = obj.optString("version", "").trim();
        final String fullTitle = version.isEmpty() ? title : (title + " (" + version + ")");
        final String artist = joinArtists(obj.optJSONArray("artists"));
        String album = "";
        String albumId = "";
        final JSONArray albums = obj.optJSONArray("albums");
        if (albums != null && albums.length() > 0) {
            final JSONObject al = albums.optJSONObject(0);
            if (al != null) {
                album = al.optString("title", "");
                albumId = al.optString("id", "");
            }
        }
        final int durSec = (int) Math.max(1L, Math.round(obj.optLong("durationMs", 0) / 1000.0));
        final String cover = extractCover(obj);
        final String webUrl = !albumId.isEmpty()
            ? ("https://music.yandex.ru/album/" + albumId + "/track/" + id)
            : ("https://music.yandex.ru/track/" + id);
        final IosgramMusicTrack tr = new IosgramMusicTrack(ID, id, fullTitle, artist, album, durSec, cover, webUrl);
        tr.mimeType = "audio/mpeg";
        // Honest preview badge when unauthenticated and track is not open for full free streaming
        final boolean fullFree = obj.optBoolean("availableFullWithoutPermission", false);
        if (!hasToken && !fullFree) {
            tr.isPreview = true;
            final long prevMs = obj.optLong("previewDurationMs", 30_000L);
            tr.previewDurationSec = prevMs > 0 ? (int) Math.max(10L, Math.round(prevMs / 1000.0)) : 30;
        }
        return tr;
    }

    private static IosgramMusicAlbum parseAlbum(JSONObject obj) {
        if (obj == null) return null;
        final String id = obj.optString("id", "").trim();
        final String title = obj.optString("title", "").trim();
        if (id.isEmpty() || title.isEmpty()) return null;
        final String artist = joinArtists(obj.optJSONArray("artists"));
        final int yearInt = obj.optInt("year", 0);
        final String year = yearInt > 0 ? String.valueOf(yearInt) : "";
        final String cover = extractCover(obj);
        final IosgramMusicAlbum al = new IosgramMusicAlbum(
            ID, id, IosgramMusicAlbum.Kind.ALBUM, title, artist, year, cover, "https://music.yandex.ru/album/" + id);
        al.trackCount = obj.optInt("trackCount", 0);
        final String type = obj.optString("type", "").trim();
        final String genre = obj.optString("genre", "").trim();
        if (!type.isEmpty()) al.subtitle = type;
        else if (!genre.isEmpty()) al.subtitle = genre;
        return al;
    }

    private static IosgramMusicAlbum parsePlaylistSummary(JSONObject obj) {
        if (obj == null) return null;
        final long uid = obj.optLong("uid", 0L);
        final long kind = obj.optLong("kind", 0L);
        final String title = obj.optString("title", "").trim();
        if (title.isEmpty() || (uid <= 0L && kind <= 0L)) return null;
        final JSONObject owner = obj.optJSONObject("owner");
        final String ownerLogin = owner != null ? owner.optString("login", String.valueOf(uid)) : String.valueOf(uid);
        final String ownerName = owner != null ? owner.optString("name", ownerLogin) : ownerLogin;
        final String cover = extractCover(obj);
        final String id = "pl:" + (uid > 0L ? uid : ownerLogin) + ":" + kind;
        final IosgramMusicAlbum pl = new IosgramMusicAlbum(
            ID, id, IosgramMusicAlbum.Kind.PLAYLIST, title, ownerName, "", cover,
            "https://music.yandex.ru/users/" + ownerLogin + "/playlists/" + kind);
        pl.trackCount = obj.optInt("trackCount", 0);
        pl.description = obj.optString("description", "").trim();
        return pl;
    }

    private static IosgramMusicArtist parseArtist(JSONObject obj) {
        if (obj == null) return null;
        final String id = obj.optString("id", "").trim();
        final String name = obj.optString("name", "").trim();
        if (id.isEmpty() || name.isEmpty()) return null;
        final String cover = extractCover(obj);
        final StringBuilder sub = new StringBuilder();
        final JSONArray genres = obj.optJSONArray("genres");
        if (genres != null && genres.length() > 0) {
            for (int i = 0; i < Math.min(2, genres.length()); i++) {
                final String g = genres.optString(i, "").trim();
                if (!g.isEmpty()) {
                    if (sub.length() > 0) sub.append(", ");
                    sub.append(g);
                }
            }
        }
        final JSONObject counts = obj.optJSONObject("counts");
        final int tracks = counts != null ? counts.optInt("tracks", 0) : 0;
        if (tracks > 0) {
            if (sub.length() > 0) sub.append(" · ");
            sub.append(tracks).append(' ').append(IosgramConfig.t("треков", "tracks"));
        }
        final IosgramMusicArtist ar = new IosgramMusicArtist(
            ID, id, name, sub.toString(), cover, "https://music.yandex.ru/artist/" + id);
        ar.trackCount = tracks;
        return ar;
    }

    private static String joinArtists(JSONArray arr) {
        if (arr == null || arr.length() == 0) return "";
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length(); i++) {
            final JSONObject a = arr.optJSONObject(i);
            final String name = a != null ? a.optString("name", "").trim() : "";
            if (!name.isEmpty()) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(name);
            }
        }
        return sb.toString();
    }

    private static String extractCover(JSONObject obj) {
        if (obj == null) return null;
        String tpl = obj.optString("coverUri", "");
        if (TextUtils.isEmpty(tpl)) tpl = obj.optString("ogImage", "");
        if (TextUtils.isEmpty(tpl)) {
            final JSONObject cover = obj.optJSONObject("cover");
            if (cover != null) {
                tpl = cover.optString("uri", "");
                if (TextUtils.isEmpty(tpl)) {
                    final JSONArray items = cover.optJSONArray("itemsUri");
                    if (items != null && items.length() > 0) tpl = items.optString(0, "");
                }
            }
        }
        if (TextUtils.isEmpty(tpl)) return null;
        String url = tpl.replace("%%", "600x600");
        if (!url.startsWith("http")) url = "https://" + url;
        return url;
    }
}
