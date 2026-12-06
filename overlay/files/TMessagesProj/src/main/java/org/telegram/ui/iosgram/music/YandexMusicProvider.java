package org.telegram.ui.iosgram.music;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Native Yandex Music HTTP API provider ({@code api.music.yandex.net}). Supports authenticated
 * OAuth 320 kbps MP3/AAC streaming, personal Liked Tracks import, public catalog search, and
 * direct link resolution including modern {@code music.yandex.ru/playlists/lk.<uuid>} share links.
 * Never attaches the {@code Authorization} header to third-party CDN stream downloads.
 */
public final class YandexMusicProvider implements IosgramMusicProvider {

    public static final String ID = "yandex";
    private static final String API = "https://api.music.yandex.net";
    private static final String SIGN_SALT = "XGRlBW9FXlekgbPrRHuSiA";
    private static final String CLIENT_HEADER = "YandexMusicAndroid/24023621";

    private static final Pattern TRACK_URL_RE = Pattern.compile("music\\.yandex\\.[a-z]+/(?:album/(\\d+)/)?track/(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern ALBUM_URL_RE = Pattern.compile("music\\.yandex\\.[a-z]+/album/(\\d+)(?:\\?|$|/)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLAYLIST_URL_RE = Pattern.compile("music\\.yandex\\.[a-z]+/users/([^/?#]+)/playlists/(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern UNIVERSAL_PLAYLIST_URL_RE = Pattern.compile("music\\.yandex\\.[a-z]+/playlists/([a-zA-Z0-9._-]+)", Pattern.CASE_INSENSITIVE);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "Yandex Music";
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
            Capability.USER_LIBRARY,
            Capability.HIGH_BITRATE,
            Capability.PREVIEW_FALLBACK
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return russian
            ? "OAuth-токен Яндекс Музыки (y0_...) открывает полный поток 320 кбит/с и импорт «Мне нравится». Хранится в зашифрованном Android Keystore."
            : "A Yandex Music OAuth token (y0_...) unlocks 320 kbps streams and Liked Tracks import. Stored encrypted in Android Keystore.";
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("music.yandex.");
    }

    private Map<String, String> apiHeaders(String token) {
        final Map<String, String> h = new HashMap<>();
        h.put("X-Yandex-Music-Client", CLIENT_HEADER);
        h.put("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8");
        if (!TextUtils.isEmpty(token)) {
            final String t = token.trim();
            h.put("Authorization", t.startsWith("OAuth ") ? t : ("OAuth " + t));
        }
        return h;
    }

    private Map<String, String> cdnHeaders() {
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", CLIENT_HEADER);
        return h;
    }

    @Override
    public SearchPage search(String query, int limit, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(query)) return page;
        final IosgramMusicNet.Response resp = IosgramMusicNet.getWithStatus(
            API + "/search?text=" + IosgramMusicNet.enc(query) + "&page=0&type=all&nocorrect=false",
            apiHeaders(token), 7500, 1_800_000);
        if (resp.code == 401 && !TextUtils.isEmpty(token)) {
            throw new AuthException("Invalid/expired Yandex OAuth token (HTTP 401)", 401);
        }
        if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) return page;
        try {
            final JSONObject root = new JSONObject(resp.body);
            final JSONObject res = root.optJSONObject("result");
            if (res == null) return page;
            final JSONObject tracksObj = res.optJSONObject("tracks");
            final JSONArray tracksArr = tracksObj != null ? tracksObj.optJSONArray("results") : null;
            if (tracksArr != null) {
                for (int i = 0; i < tracksArr.length() && page.tracks.size() < limit; i++) {
                    final IosgramMusicTrack tr = parseTrack(tracksArr.optJSONObject(i));
                    if (tr != null) page.tracks.add(tr);
                }
            }
            final JSONObject albumsObj = res.optJSONObject("albums");
            final JSONArray albumsArr = albumsObj != null ? albumsObj.optJSONArray("results") : null;
            if (albumsArr != null) {
                for (int i = 0; i < albumsArr.length() && page.albums.size() < 10; i++) {
                    final IosgramMusicAlbum al = parseAlbum(albumsArr.optJSONObject(i));
                    if (al != null) page.albums.add(al);
                }
            }
        } catch (Exception e) {
            throw new IOException("Yandex Music search parse failed", e);
        }
        return page;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(url)) return page;
        final Matcher tm = TRACK_URL_RE.matcher(url);
        if (tm.find()) {
            final String trackId = tm.group(2);
            final String raw = IosgramMusicNet.get(API + "/tracks/" + IosgramMusicNet.enc(trackId), apiHeaders(token), 8500, 512_000);
            if (!TextUtils.isEmpty(raw)) {
                try {
                    final JSONArray res = new JSONObject(raw).optJSONArray("result");
                    if (res != null && res.length() > 0) {
                        final IosgramMusicTrack tr = parseTrack(res.optJSONObject(0));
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
            final String raw = IosgramMusicNet.get(
                API + "/users/" + IosgramMusicNet.enc(uid) + "/playlists/" + IosgramMusicNet.enc(kind),
                apiHeaders(token), 9500, 2_000_000);
            parsePlaylistResponse(raw, "pl:" + uid + ":" + kind, uid, url, page);
            return page;
        }
        final Matcher um = UNIVERSAL_PLAYLIST_URL_RE.matcher(url);
        if (um.find()) {
            final String uuid = um.group(1);
            final String raw = IosgramMusicNet.get(
                API + "/playlist/" + IosgramMusicNet.enc(uuid),
                apiHeaders(token), 9500, 2_000_000);
            parsePlaylistResponse(raw, "plu:" + uuid, "", url, page);
            return page;
        }
        final Matcher am = ALBUM_URL_RE.matcher(url);
        if (am.find()) {
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(ID, am.group(1), "", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null && (!TextUtils.isEmpty(full.title) || !full.tracks.isEmpty())) {
                page.albums.add(full);
                page.tracks.addAll(full.tracks);
            }
        }
        return page;
    }

    private static void parsePlaylistResponse(String raw, String id, String defaultAuthor, String url, SearchPage page) {
        if (TextUtils.isEmpty(raw)) return;
        try {
            final JSONObject res = new JSONObject(raw).optJSONObject("result");
            if (res == null) return;
            final String title = res.optString("title", "Playlist");
            final JSONObject owner = res.optJSONObject("owner");
            final String author = owner != null ? owner.optString("name", defaultAuthor) : defaultAuthor;
            final IosgramMusicAlbum al = new IosgramMusicAlbum(ID, id, title, author, "", extractCover(res), url);
            final JSONArray tracks = res.optJSONArray("tracks");
            if (tracks != null) {
                for (int i = 0; i < tracks.length(); i++) {
                    JSONObject item = tracks.optJSONObject(i);
                    if (item != null && item.has("track")) item = item.optJSONObject("track");
                    final IosgramMusicTrack tr = parseTrack(item);
                    if (tr != null) al.tracks.add(tr);
                }
            }
            al.trackCount = al.tracks.size();
            page.albums.add(al);
            page.tracks.addAll(al.tracks);
        } catch (Exception ignore) {
        }
    }

    @Override
    public SearchPage fetchUserLibrary(String token, int limit) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(token)) {
            throw new AuthException("Yandex OAuth token required", 401);
        }
        final Map<String, String> h = apiHeaders(token);
        final IosgramMusicNet.Response st = IosgramMusicNet.getWithStatus(API + "/account/status", h, 8000, 131_072);
        if (st.code == 401 || st.code == 403) {
            throw new AuthException("Invalid/expired Yandex OAuth token (HTTP " + st.code + ")", st.code);
        }
        if (!st.isSuccess() || TextUtils.isEmpty(st.body)) {
            throw new IOException("Unable to read Yandex account status");
        }
        try {
            final JSONObject account = new JSONObject(st.body).optJSONObject("result");
            final JSONObject accInner = account != null ? account.optJSONObject("account") : null;
            final long uid = accInner != null ? accInner.optLong("uid", 0L) : 0L;
            if (uid <= 0L) {
                throw new AuthException("Yandex account UID missing — check OAuth token", 401);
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
                if (!tid.isEmpty()) {
                    ids.add(aid.isEmpty() ? tid : (tid + ":" + aid));
                }
            }
            // Batch hydrate up to 50 tracks per POST /tracks call
            for (int start = 0; start < ids.size(); start += 50) {
                final int end = Math.min(ids.size(), start + 50);
                final Map<String, String> form = new HashMap<>();
                form.put("track-ids", TextUtils.join(",", ids.subList(start, end)));
                final String trRaw = IosgramMusicNet.postForm(API + "/tracks", form, h, 9000, 1_800_000);
                if (TextUtils.isEmpty(trRaw)) continue;
                final JSONArray trArr = new JSONObject(trRaw).optJSONArray("result");
                if (trArr == null) continue;
                for (int j = 0; j < trArr.length(); j++) {
                    final IosgramMusicTrack tr = parseTrack(trArr.optJSONObject(j));
                    if (tr != null) page.tracks.add(tr);
                }
            }
        } catch (IOException ioe) {
            throw ioe;
        } catch (Exception e) {
            throw new IOException("Yandex liked tracks parse failed", e);
        }
        return page;
    }

    @Override
    public IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.albumId)) return stub;
        if (stub.albumId.startsWith("pl:") || stub.albumId.startsWith("plu:")) return stub;
        final String raw = IosgramMusicNet.get(
            API + "/albums/" + IosgramMusicNet.enc(stub.albumId) + "/with-tracks",
            apiHeaders(token), 9500, 2_000_000);
        if (TextUtils.isEmpty(raw)) return stub;
        try {
            final JSONObject res = new JSONObject(raw).optJSONObject("result");
            final IosgramMusicAlbum parsed = parseAlbum(res);
            if (parsed == null) return stub;
            final JSONArray volumes = res.optJSONArray("volumes");
            if (volumes != null) {
                int num = 1;
                for (int v = 0; v < volumes.length(); v++) {
                    final JSONArray vol = volumes.optJSONArray(v);
                    if (vol == null) continue;
                    for (int i = 0; i < vol.length(); i++) {
                        final IosgramMusicTrack tr = parseTrack(vol.optJSONObject(i));
                        if (tr != null) {
                            if (TextUtils.isEmpty(tr.album)) tr.album = parsed.title;
                            if (TextUtils.isEmpty(tr.coverUrl)) tr.coverUrl = parsed.coverUrl;
                            tr.trackNum = num++;
                            parsed.tracks.add(tr);
                        }
                    }
                }
            }
            parsed.trackCount = parsed.tracks.size();
            return parsed;
        } catch (Exception e) {
            return stub;
        }
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null || TextUtils.isEmpty(track.trackId)) {
            throw new IOException("Invalid Yandex Music track");
        }
        final IosgramMusicNet.Response resp = IosgramMusicNet.getWithStatus(
            API + "/tracks/" + IosgramMusicNet.enc(track.trackId) + "/download-info",
            apiHeaders(token), 8000, 131_072);
        if (resp.code == 401 && !TextUtils.isEmpty(token)) {
            IosgramMusicProviders.recordAuthError(ID, "Invalid/expired Yandex OAuth token (HTTP 401)");
        }
        JSONObject previewCandidate = null;
        if (resp.isSuccess() && !TextUtils.isEmpty(resp.body)) {
            try {
                final JSONArray arr = new JSONObject(resp.body).optJSONArray("result");
                if (arr != null && arr.length() > 0) {
                    JSONObject bestFull = null;
                    int bestBitrate = -1;
                    for (int i = 0; i < arr.length(); i++) {
                        final JSONObject item = arr.optJSONObject(i);
                        if (item == null) continue;
                        if (item.optBoolean("preview", false)) {
                            if (previewCandidate == null) previewCandidate = item;
                            continue;
                        }
                        final String codec = item.optString("codec", "");
                        final int br = item.optInt("bitrateInKbps", 0) + ("mp3".equalsIgnoreCase(codec) ? 10 : 0);
                        if (br > bestBitrate) {
                            bestBitrate = br;
                            bestFull = item;
                        }
                    }
                    if (bestFull != null) {
                        final IosgramMusicStream full = buildSignedDownloadStream(bestFull, token);
                        if (full != null) {
                            track.isPreview = false;
                            return full;
                        }
                    }
                }
            } catch (Exception ignore) {
            }
        }
        // When Yandex Plus OAuth is missing or only returned a 30s preview, prefer a full cross-provider stream
        final IosgramMusicStream fallback = IosgramMusicProviders.resolveCrossProviderFallback(track, ID);
        if (fallback != null) {
            track.isPreview = false;
            return fallback;
        }
        if (previewCandidate != null) {
            try {
                final IosgramMusicStream prev = buildSignedDownloadStream(previewCandidate, token);
                if (prev != null) {
                    track.isPreview = true;
                    return prev;
                }
            } catch (Exception ignore) {
            }
        }
        throw new IOException("Yandex Music stream unavailable (configure Yandex OAuth token in Music Sources)");
    }

    private IosgramMusicStream buildSignedDownloadStream(JSONObject item, String token) throws Exception {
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
        final String mime = codec.contains("aac") || codec.contains("mp4") ? "audio/mp4" : "audio/mpeg";
        final IosgramMusicStream stream = new IosgramMusicStream(directUrl, mime, codec.contains("hls"), 10 * 60_000L);
        // Never leak Authorization: OAuth token to CDN storage hosts
        stream.headers.putAll(cdnHeaders());
        return stream;
    }

    private static IosgramMusicTrack parseTrack(JSONObject obj) {
        if (obj == null) return null;
        final String id = obj.optString("id", "").trim();
        final String title = obj.optString("title", "").trim();
        if (id.isEmpty() || title.isEmpty()) return null;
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
        final IosgramMusicAlbum al = new IosgramMusicAlbum(ID, id, title, artist, year, cover, "https://music.yandex.ru/album/" + id);
        al.trackCount = obj.optInt("trackCount", 0);
        return al;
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
            if (cover != null) tpl = cover.optString("uri", "");
        }
        if (TextUtils.isEmpty(tpl)) return null;
        String url = tpl.replace("%%", "600x600");
        if (!url.startsWith("http")) url = "https://" + url;
        return url;
    }
}
