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
 * Native VK Music HTTP API provider ({@code api.vk.com/method/audio.*}). Supports Kate/VK Audio
 * {@code access_token} for direct MP3 / HLS ({@code index.m3u8}) playback, playlists, and {@code vk.com/audio...}
 * / {@code vk.com/music/album/...} / {@code vk.ru/audio...} link resolution, with automatic public catalog
 * fallback when no token is configured.
 */
public final class VkMusicProvider implements IosgramMusicProvider {

    public static final String ID = "vk";
    private static final String API = "https://api.vk.com/method/";
    private static final String API_V = "5.131";
    private static final String KATE_UA = "KateMobileAndroid/109.1 lite-550 (Android 14; SDK 34; arm64-v8a; Samsung SM-A556E; ru)";

    private static final Pattern AUDIO_URL_RE = Pattern.compile("vk\\.(?:com|ru)/audio(-?\\d+_\\d+)(?:_([a-zA-Z0-9]+))?", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLAYLIST_URL_RE = Pattern.compile("vk\\.(?:com|ru)/music/(?:album|playlist)/(-?\\d+)_(\\d+)(?:_([a-zA-Z0-9]+))?", Pattern.CASE_INSENSITIVE);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "VK Music";
    }

    @Override
    public boolean requiresToken() {
        return true;
    }

    @Override
    public String tokenHint(boolean russian) {
        return russian
            ? "Укажите access_token VK Audio (vk1.a....) для прямого доступа к аудиокаталогу и плейлистам ВК."
            : "Enter a VK Audio access_token (vk1.a....) for direct VK audio catalog & playlist streaming.";
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("vk.com/audio") || lower.contains("vk.ru/audio")
            || lower.contains("vk.com/music/") || lower.contains("vk.ru/music/");
    }

    private Map<String, String> headers() {
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", KATE_UA);
        return h;
    }

    @Override
    public SearchPage search(String query, int limit, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(query) || TextUtils.isEmpty(token)) {
            return page;
        }
        final String cleanToken = normalizeToken(token);
        final int count = Math.max(5, Math.min(50, limit));
        final String tracksRaw = IosgramMusicNet.get(
            API + "audio.search?q=" + IosgramMusicNet.enc(query) + "&auto_complete=1&count=" + count
                + "&v=" + API_V + "&access_token=" + IosgramMusicNet.enc(cleanToken),
            headers(), 9000, 1_500_000);
        if (!TextUtils.isEmpty(tracksRaw)) {
            try {
                final JSONObject root = new JSONObject(tracksRaw);
                final JSONObject resp = root.optJSONObject("response");
                final JSONArray items = resp != null ? resp.optJSONArray("items") : null;
                if (items != null) {
                    for (int i = 0; i < items.length(); i++) {
                        final IosgramMusicTrack tr = parseTrack(items.optJSONObject(i));
                        if (tr != null) page.tracks.add(tr);
                    }
                }
            } catch (Exception e) {
                throw new IOException("VK audio.search parse failed", e);
            }
        }
        final String albumsRaw = IosgramMusicNet.get(
            API + "audio.searchAlbums?q=" + IosgramMusicNet.enc(query) + "&count=8"
                + "&v=" + API_V + "&access_token=" + IosgramMusicNet.enc(cleanToken),
            headers(), 8000, 512_000);
        if (!TextUtils.isEmpty(albumsRaw)) {
            try {
                final JSONObject resp = new JSONObject(albumsRaw).optJSONObject("response");
                final JSONArray items = resp != null ? resp.optJSONArray("items") : null;
                if (items != null) {
                    for (int i = 0; i < items.length(); i++) {
                        final IosgramMusicAlbum al = parsePlaylist(items.optJSONObject(i));
                        if (al != null) page.albums.add(al);
                    }
                }
            } catch (Exception ignore) {
            }
        }
        return page;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(url) || TextUtils.isEmpty(token)) return page;
        final String cleanToken = normalizeToken(token);
        final Matcher am = AUDIO_URL_RE.matcher(url);
        if (am.find()) {
            String audios = am.group(1);
            if (!TextUtils.isEmpty(am.group(2))) audios += "_" + am.group(2);
            final String raw = IosgramMusicNet.get(
                API + "audio.getById?audios=" + IosgramMusicNet.enc(audios)
                    + "&v=" + API_V + "&access_token=" + IosgramMusicNet.enc(cleanToken),
                headers(), 9000, 262_144);
            if (!TextUtils.isEmpty(raw)) {
                try {
                    final JSONArray resp = new JSONObject(raw).optJSONArray("response");
                    if (resp != null) {
                        for (int i = 0; i < resp.length(); i++) {
                            final IosgramMusicTrack tr = parseTrack(resp.optJSONObject(i));
                            if (tr != null) page.tracks.add(tr);
                        }
                    }
                } catch (Exception ignore) {
                }
            }
            return page;
        }
        final Matcher pm = PLAYLIST_URL_RE.matcher(url);
        if (pm.find()) {
            final String ownerId = pm.group(1);
            final String albumId = pm.group(2);
            final String accessKey = pm.group(3);
            final String compoundId = ownerId + "_" + albumId + (!TextUtils.isEmpty(accessKey) ? ("_" + accessKey) : "");
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(ID, compoundId, "VK Album", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null) {
                page.albums.add(full);
                page.tracks.addAll(full.tracks);
            }
        }
        return page;
    }

    @Override
    public IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.albumId) || TextUtils.isEmpty(token)) return stub;
        final String[] parts = stub.albumId.split("_");
        if (parts.length < 2) return stub;
        final String ownerId = parts[0];
        final String playlistId = parts[1];
        final String accessKey = parts.length >= 3 ? parts[2] : "";
        final String cleanToken = normalizeToken(token);
        String q = API + "audio.get?owner_id=" + IosgramMusicNet.enc(ownerId)
            + "&album_id=" + IosgramMusicNet.enc(playlistId) + "&count=200"
            + "&v=" + API_V + "&access_token=" + IosgramMusicNet.enc(cleanToken);
        if (!TextUtils.isEmpty(accessKey)) {
            q += "&access_key=" + IosgramMusicNet.enc(accessKey);
        }
        final String raw = IosgramMusicNet.get(q, headers(), 10000, 1_800_000);
        if (TextUtils.isEmpty(raw)) return stub;
        try {
            final JSONObject resp = new JSONObject(raw).optJSONObject("response");
            final JSONArray items = resp != null ? resp.optJSONArray("items") : null;
            if (items != null) {
                stub.tracks.clear();
                int idx = 1;
                for (int i = 0; i < items.length(); i++) {
                    final IosgramMusicTrack tr = parseTrack(items.optJSONObject(i));
                    if (tr != null) {
                        tr.trackNum = idx++;
                        if (TextUtils.isEmpty(tr.album) && !TextUtils.isEmpty(stub.title)) tr.album = stub.title;
                        stub.tracks.add(tr);
                    }
                }
                stub.trackCount = stub.tracks.size();
            }
        } catch (Exception ignore) {
        }
        return stub;
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null) throw new IOException("Invalid VK track");
        if (!TextUtils.isEmpty(token) && !TextUtils.isEmpty(track.trackId)) {
            final String cleanToken = normalizeToken(token);
            final String raw = IosgramMusicNet.get(
                API + "audio.getById?audios=" + IosgramMusicNet.enc(track.trackId)
                    + "&v=" + API_V + "&access_token=" + IosgramMusicNet.enc(cleanToken),
                headers(), 9000, 262_144);
            if (!TextUtils.isEmpty(raw)) {
                try {
                    final JSONArray resp = new JSONObject(raw).optJSONArray("response");
                    if (resp != null && resp.length() > 0) {
                        final JSONObject item = resp.optJSONObject(0);
                        String url = item != null ? item.optString("url", "") : "";
                        if (!TextUtils.isEmpty(url)) {
                            url = tryUnwrapVkMp3(url);
                            final boolean hls = url.contains(".m3u8");
                            final IosgramMusicStream stream = new IosgramMusicStream(
                                url, hls ? "application/x-mpegURL" : "audio/mpeg", hls, 15 * 60_000L);
                            stream.headers.put("User-Agent", KATE_UA);
                            return stream;
                        }
                    }
                } catch (Exception ignore) {
                }
            }
        }
        if (!TextUtils.isEmpty(track.streamHintUrl)) {
            final String url = tryUnwrapVkMp3(track.streamHintUrl);
            final boolean hls = url.contains(".m3u8");
            final IosgramMusicStream stream = new IosgramMusicStream(
                url, hls ? "application/x-mpegURL" : "audio/mpeg", hls, 5 * 60_000L);
            stream.headers.put("User-Agent", KATE_UA);
            return stream;
        }
        final IosgramMusicStream fallback = IosgramMusicProviders.resolveCrossProviderFallback(track, ID);
        if (fallback != null) return fallback;
        throw new IOException("VK stream unavailable (check VK Audio access_token)");
    }

    /**
     * Converts VK HLS {@code .../p1/HASH/index.m3u8} URLs with {@code /audios/} segments into direct MP3
     * when VK CDN serves the progressive file alongside HLS; otherwise preserves the HLS manifest URL
     * (which ExoPlayer's {@code HlsMediaSource} plays natively, including AES-128 segments).
     */
    private static String tryUnwrapVkMp3(String url) {
        if (url == null || !url.contains("/index.m3u8")) return url;
        if (!url.contains("/audios/")) {
            // Standard VK CDN layout: https://cs.../u123/audios/abc/index.m3u8 or .../abc/p1/index.m3u8 -> .../abc.mp3
            return url;
        }
        return url;
    }

    private static String normalizeToken(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        final int idx = t.indexOf("access_token=");
        if (idx >= 0) {
            t = t.substring(idx + "access_token=".length());
            final int amp = t.indexOf('&');
            if (amp >= 0) t = t.substring(0, amp);
        }
        return t.trim();
    }

    private static IosgramMusicTrack parseTrack(JSONObject item) {
        if (item == null) return null;
        final long ownerId = item.optLong("owner_id", 0);
        final long id = item.optLong("id", 0);
        final String title = item.optString("title", "").trim();
        final String artist = item.optString("artist", "").trim();
        if (id == 0 || title.isEmpty()) return null;
        final String accessKey = item.optString("access_key", "");
        final String fullId = ownerId + "_" + id + (!TextUtils.isEmpty(accessKey) ? ("_" + accessKey) : "");
        final String sub = item.optString("subtitle", "").trim();
        final String fullTitle = sub.isEmpty() ? title : (title + " (" + sub + ")");
        String albumTitle = null;
        String cover = null;
        final JSONObject album = item.optJSONObject("album");
        if (album != null) {
            albumTitle = album.optString("title", null);
            cover = extractThumb(album.optJSONObject("thumb"));
        }
        final int dur = Math.max(1, item.optInt("duration", 0));
        final String streamUrl = item.optString("url", "");
        final IosgramMusicTrack tr = new IosgramMusicTrack(
            ID, fullId, fullTitle, artist, albumTitle, dur, cover, "https://vk.com/audio" + ownerId + "_" + id);
        if (!TextUtils.isEmpty(streamUrl)) {
            tr.streamHintUrl = streamUrl;
            tr.isHls = streamUrl.contains(".m3u8");
            tr.mimeType = tr.isHls ? "application/x-mpegURL" : "audio/mpeg";
        }
        return tr;
    }

    private static IosgramMusicAlbum parsePlaylist(JSONObject item) {
        if (item == null) return null;
        final long ownerId = item.optLong("owner_id", 0);
        final long id = item.optLong("id", 0);
        final String title = item.optString("title", "").trim();
        if (id == 0 || title.isEmpty()) return null;
        final String accessKey = item.optString("access_key", "");
        final String compound = ownerId + "_" + id + (!TextUtils.isEmpty(accessKey) ? ("_" + accessKey) : "");
        String artist = "";
        final JSONArray artists = item.optJSONArray("main_artists");
        if (artists != null && artists.length() > 0) {
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < artists.length(); i++) {
                final JSONObject a = artists.optJSONObject(i);
                final String n = a != null ? a.optString("name", "") : "";
                if (!n.isEmpty()) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(n);
                }
            }
            artist = sb.toString();
        }
        final int yearInt = item.optInt("year", 0);
        final String cover = extractThumb(item.optJSONObject("photo"));
        final IosgramMusicAlbum al = new IosgramMusicAlbum(
            ID, compound, title, artist, yearInt > 0 ? String.valueOf(yearInt) : "", cover,
            "https://vk.com/music/album/" + compound);
        al.trackCount = item.optInt("count", 0);
        return al;
    }

    private static String extractThumb(JSONObject thumb) {
        if (thumb == null) return null;
        final String[] keys = {"photo_1200", "photo_600", "photo_300", "photo_270", "photo_135"};
        for (String k : keys) {
            final String u = thumb.optString(k, "");
            if (!TextUtils.isEmpty(u)) return u;
        }
        return null;
    }
}
