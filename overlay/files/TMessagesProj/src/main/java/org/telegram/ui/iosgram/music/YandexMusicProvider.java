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
 * Native Yandex Music HTTP API provider ({@code api.music.yandex.net}). Supports authenticated
 * OAuth high-bitrate MP3/AAC streaming as well as unauthenticated public catalog search and link
 * resolution ({@code music.yandex.ru/album/.../track/...}, albums, and playlists).
 */
public final class YandexMusicProvider implements IosgramMusicProvider {

    public static final String ID = "yandex";
    private static final String API = "https://api.music.yandex.net";
    private static final String SIGN_SALT = "XGRlBW9FXlekgbPrRHuSiA";

    private static final Pattern TRACK_URL_RE = Pattern.compile("music\\.yandex\\.[a-z]+/(?:album/(\\d+)/)?track/(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern ALBUM_URL_RE = Pattern.compile("music\\.yandex\\.[a-z]+/album/(\\d+)(?:\\?|$|/)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLAYLIST_URL_RE = Pattern.compile("music\\.yandex\\.[a-z]+/users/([^/?#]+)/playlists/(\\d+)", Pattern.CASE_INSENSITIVE);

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
    public String tokenHint(boolean russian) {
        return russian
            ? "OAuth-токен Яндекс Музыки (y0_...) открывает полный поток 320 кбит/с и личные плейлисты."
            : "A Yandex Music OAuth token (y0_...) unlocks full 320 kbps streams and personal playlists.";
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("music.yandex.");
    }

    private Map<String, String> headers(String token) {
        final Map<String, String> h = new HashMap<>();
        h.put("X-Yandex-Music-Client", "YandexMusicAndroid/24023621");
        h.put("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8");
        if (!TextUtils.isEmpty(token)) {
            final String t = token.trim();
            h.put("Authorization", t.startsWith("OAuth ") ? t : ("OAuth " + t));
        }
        return h;
    }

    @Override
    public SearchPage search(String query, int limit, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(query)) return page;
        final String raw = IosgramMusicNet.get(
            API + "/search?text=" + IosgramMusicNet.enc(query) + "&page=0&type=all&nocorrect=false",
            headers(token), 9000, 1_800_000);
        if (TextUtils.isEmpty(raw)) return page;
        try {
            final JSONObject root = new JSONObject(raw);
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
            final String raw = IosgramMusicNet.get(API + "/tracks/" + IosgramMusicNet.enc(trackId), headers(token), 9000, 512_000);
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
                headers(token), 10000, 2_000_000);
            if (!TextUtils.isEmpty(raw)) {
                try {
                    final JSONObject res = new JSONObject(raw).optJSONObject("result");
                    if (res != null) {
                        final String title = res.optString("title", "Playlist");
                        final JSONObject owner = res.optJSONObject("owner");
                        final String author = owner != null ? owner.optString("name", uid) : uid;
                        final IosgramMusicAlbum al = new IosgramMusicAlbum(ID, "pl:" + uid + ":" + kind, title, author, "", extractCover(res), url);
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
                    }
                } catch (Exception ignore) {
                }
            }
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

    @Override
    public IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.albumId)) return stub;
        if (stub.albumId.startsWith("pl:")) return stub;
        final String raw = IosgramMusicNet.get(
            API + "/albums/" + IosgramMusicNet.enc(stub.albumId) + "/with-tracks",
            headers(token), 10000, 2_000_000);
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
        final String raw = IosgramMusicNet.get(
            API + "/tracks/" + IosgramMusicNet.enc(track.trackId) + "/download-info",
            headers(token), 9000, 131_072);
        if (!TextUtils.isEmpty(raw)) {
            try {
                final JSONArray arr = new JSONObject(raw).optJSONArray("result");
                if (arr != null && arr.length() > 0) {
                    JSONObject best = null;
                    int bestBitrate = -1;
                    for (int i = 0; i < arr.length(); i++) {
                        final JSONObject item = arr.optJSONObject(i);
                        if (item == null || item.optBoolean("preview", false)) continue;
                        final String codec = item.optString("codec", "");
                        final int br = item.optInt("bitrateInKbps", 0) + ("mp3".equalsIgnoreCase(codec) ? 10 : 0);
                        if (br > bestBitrate) {
                            bestBitrate = br;
                            best = item;
                        }
                    }
                    if (best == null) best = arr.optJSONObject(0);
                    if (best != null) {
                        final String dlInfoUrl = best.optString("downloadInfoUrl", "");
                        if (!TextUtils.isEmpty(dlInfoUrl)) {
                            final String sep = dlInfoUrl.contains("?") ? "&" : "?";
                            final String infoJson = IosgramMusicNet.get(dlInfoUrl + sep + "format=json", headers(token), 9000, 65536);
                            if (!TextUtils.isEmpty(infoJson)) {
                                final JSONObject info = new JSONObject(infoJson);
                                final String host = info.optString("host", "");
                                final String path = info.optString("path", "");
                                final String ts = info.optString("ts", "");
                                final String s = info.optString("s", "");
                                if (!TextUtils.isEmpty(host) && !TextUtils.isEmpty(path) && !TextUtils.isEmpty(ts) && !TextUtils.isEmpty(s)) {
                                    final String subPath = path.startsWith("/") ? path.substring(1) : path;
                                    final String sign = IosgramMusicNet.md5Hex(SIGN_SALT + subPath + s);
                                    final String directUrl = "https://" + host + "/get-mp3/" + sign + "/" + ts + path;
                                    final String codec = best.optString("codec", "mp3").toLowerCase(Locale.ROOT);
                                    final String mime = codec.contains("aac") || codec.contains("mp4") ? "audio/mp4" : "audio/mpeg";
                                    final IosgramMusicStream stream = new IosgramMusicStream(directUrl, mime, codec.contains("hls"), 10 * 60_000L);
                                    stream.headers.putAll(headers(token));
                                    return stream;
                                }
                            }
                        }
                    }
                }
            } catch (Exception ignore) {
            }
        }
        // Fallback when Yandex requires Plus OAuth and no token is configured: seamlessly resolve via SoundCloud / YouTube Music
        final IosgramMusicStream fallback = IosgramMusicProviders.resolveCrossProviderFallback(track, ID);
        if (fallback != null) {
            return fallback;
        }
        throw new IOException("Yandex Music stream unavailable (configure Yandex OAuth token in Music Sources)");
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
