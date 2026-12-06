package org.telegram.ui.iosgram.music;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.iosgram.IosgramMusicBots;

import java.io.IOException;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Native VK Music HTTP API provider ({@code api.vk.com/method/audio.*}).
 * Security-hardened: always transmits {@code access_token} inside the HTTPS {@code POST} form body
 * (never in URL query strings). Supports direct MP3 and proxy-routed AES-128 HLS ({@code index.m3u8})
 * playback, playlist metadata via {@code audio.getPlaylistById}, personal VK audio import, explicit
 * VK API error diagnostics (invalid token / captcha / rate limit), and public OpenGraph metadata
 * fallback when resolving pasted {@code vk.com/audio...} links without a token.
 */
public final class VkMusicProvider implements IosgramMusicProvider {

    public static final String ID = "vk";
    private static final String API = "https://api.vk.com/method/";
    private static final String API_V = "5.131";
    private static final String KATE_UA = "KateMobileAndroid/109.1 lite-550 (Android 15; SDK 35; arm64-v8a; Samsung SM-A556E; ru)";

    private static final Pattern AUDIO_URL_RE = Pattern.compile("vk\\.(?:com|ru)/audio(-?\\d+_\\d+)(?:_([a-zA-Z0-9]+))?", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLAYLIST_URL_RE = Pattern.compile("vk\\.(?:com|ru)/music/(?:album|playlist)/(-?\\d+)_(\\d+)(?:_([a-zA-Z0-9]+))?", Pattern.CASE_INSENSITIVE);
    private static final Pattern OG_TITLE_RE = Pattern.compile("<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern OG_IMAGE_RE = Pattern.compile("<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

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
    public EnumSet<Capability> capabilities() {
        return EnumSet.of(
            Capability.SEARCH_TRACKS,
            Capability.SEARCH_ALBUMS,
            Capability.RESOLVE_URL,
            Capability.REQUIRED_AUTH,
            Capability.USER_LIBRARY,
            Capability.HIGH_BITRATE,
            Capability.HLS_STREAMS
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return russian
            ? "Укажите access_token VK Audio (vk1.a....) для поиска, потокового воспроизведения и импорта «Моей музыки» ВК. Передаётся только в теле POST и хранится в Android Keystore."
            : "Enter a VK Audio access_token (vk1.a....) for catalog search, streaming, and My Audio import. Sent only in POST body and stored in Android Keystore.";
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("vk.com/audio") || lower.contains("vk.ru/audio")
            || lower.contains("vk.com/music/") || lower.contains("vk.ru/music/");
    }

    private static Map<String, String> headers() {
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", KATE_UA);
        return h;
    }

    private static JSONObject callApi(String method, Map<String, String> params, String token, int timeoutMs, int maxBytes) throws IOException {
        final Map<String, String> form = new HashMap<>();
        if (params != null) form.putAll(params);
        form.put("v", API_V);
        form.put("access_token", normalizeToken(token));
        final String raw = IosgramMusicNet.postForm(API + method, form, headers(), timeoutMs, maxBytes);
        if (TextUtils.isEmpty(raw)) return null;
        try {
            final JSONObject root = new JSONObject(raw);
            final JSONObject err = root.optJSONObject("error");
            if (err != null) {
                final int code = err.optInt("error_code", 0);
                final String msg = err.optString("error_msg", "VK API error");
                if (code == 5 || code == 1117 || code == 28 || code == 15) {
                    throw new AuthException("VK token invalid or lacks audio scope (code " + code + ")", code);
                }
                if (code == 14) {
                    throw new AuthException("VK captcha required (code 14)", code);
                }
                if (code == 6 || code == 29) {
                    throw new IOException("VK rate limit reached (code " + code + ")");
                }
                throw new IOException("VK API error " + code + ": " + msg);
            }
            return root;
        } catch (IOException ioe) {
            throw ioe;
        } catch (Exception e) {
            throw new IOException("VK " + method + " parse failed", e);
        }
    }

    @Override
    public SearchPage search(String query, int limit, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(query) || TextUtils.isEmpty(token)) {
            return page;
        }
        final int count = Math.max(5, Math.min(50, limit));
        final Map<String, String> p = new HashMap<>();
        p.put("q", query);
        p.put("auto_complete", "1");
        p.put("count", String.valueOf(count));
        final JSONObject root = callApi("audio.search", p, token, 7000, 1_500_000);
        if (root != null) {
            final JSONObject resp = root.optJSONObject("response");
            final JSONArray items = resp != null ? resp.optJSONArray("items") : null;
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    final IosgramMusicTrack tr = parseTrack(items.optJSONObject(i));
                    if (tr != null) page.tracks.add(tr);
                }
            }
        }
        if (IosgramMusicBots.catalogAlbumSearchEnabled()) {
            try {
                final Map<String, String> ap = new HashMap<>();
                ap.put("q", query);
                ap.put("count", "8");
                final JSONObject aRoot = callApi("audio.searchAlbums", ap, token, 4500, 512_000);
                final JSONObject resp = aRoot != null ? aRoot.optJSONObject("response") : null;
                final JSONArray items = resp != null ? resp.optJSONArray("items") : null;
                if (items != null) {
                    for (int i = 0; i < items.length(); i++) {
                        final IosgramMusicAlbum al = parsePlaylist(items.optJSONObject(i));
                        if (al != null) page.albums.add(al);
                    }
                }
            } catch (IOException ignore) {
            }
        }
        return page;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(url)) return page;
        final Matcher am = AUDIO_URL_RE.matcher(url);
        if (am.find()) {
            String audios = am.group(1);
            if (!TextUtils.isEmpty(am.group(2))) audios += "_" + am.group(2);
            if (!TextUtils.isEmpty(token)) {
                final Map<String, String> p = new HashMap<>();
                p.put("audios", audios);
                final JSONObject root = callApi("audio.getById", p, token, 8000, 262_144);
                final JSONArray resp = root != null ? root.optJSONArray("response") : null;
                if (resp != null) {
                    for (int i = 0; i < resp.length(); i++) {
                        final IosgramMusicTrack tr = parseTrack(resp.optJSONObject(i));
                        if (tr != null) page.tracks.add(tr);
                    }
                }
                return page;
            }
            // No token configured: attempt public OpenGraph metadata resolution (plays via cross-provider fallback)
            final IosgramMusicTrack og = resolvePublicOgTrack(url, audios);
            if (og != null) {
                page.tracks.add(og);
                return page;
            }
            throw new AuthException("Configure VK Audio token to import direct VK tracks", 5);
        }
        final Matcher pm = PLAYLIST_URL_RE.matcher(url);
        if (pm.find()) {
            if (TextUtils.isEmpty(token)) {
                throw new AuthException("Configure VK Audio token to import VK playlists/albums", 5);
            }
            final String ownerId = pm.group(1);
            final String albumId = pm.group(2);
            final String accessKey = pm.group(3);
            final String compoundId = ownerId + "_" + albumId + (!TextUtils.isEmpty(accessKey) ? ("_" + accessKey) : "");
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(ID, compoundId, "VK Playlist", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null) {
                page.albums.add(full);
                page.tracks.addAll(full.tracks);
            }
        }
        return page;
    }

    private static IosgramMusicTrack resolvePublicOgTrack(String url, String audioId) {
        try {
            final String html = IosgramMusicNet.get(url, null, 6000, 196_608);
            if (TextUtils.isEmpty(html)) return null;
            final Matcher tm = OG_TITLE_RE.matcher(html);
            if (!tm.find()) return null;
            String rawTitle = IosgramMusicNet.htmlUnescape(tm.group(1)).trim();
            if (rawTitle.isEmpty() || rawTitle.equalsIgnoreCase("VK") || rawTitle.contains("ВКонтакте")) {
                rawTitle = rawTitle.replace("| ВКонтакте", "").replace("| VK", "").trim();
            }
            if (rawTitle.isEmpty()) return null;
            String artist = "";
            String title = rawTitle;
            final int sep = rawTitle.indexOf(" — ");
            final int sep2 = sep >= 0 ? sep : rawTitle.indexOf(" - ");
            if (sep2 > 0 && sep2 + 3 < rawTitle.length()) {
                artist = rawTitle.substring(0, sep2).trim();
                title = rawTitle.substring(sep2 + 3).trim();
            }
            String cover = null;
            final Matcher im = OG_IMAGE_RE.matcher(html);
            if (im.find()) {
                cover = IosgramMusicNet.htmlUnescape(im.group(1)).trim();
            }
            return new IosgramMusicTrack(ID, audioId, title, artist, null, 180, cover, url);
        } catch (Throwable ignore) {
            return null;
        }
    }

    @Override
    public SearchPage fetchUserLibrary(String token, int limit) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(token)) {
            throw new AuthException("VK Audio access_token required", 5);
        }
        final Map<String, String> p = new HashMap<>();
        p.put("count", String.valueOf(Math.max(10, Math.min(200, limit))));
        p.put("offset", "0");
        final JSONObject root = callApi("audio.get", p, token, 9500, 1_800_000);
        final JSONObject resp = root != null ? root.optJSONObject("response") : null;
        final JSONArray items = resp != null ? resp.optJSONArray("items") : null;
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                final IosgramMusicTrack tr = parseTrack(items.optJSONObject(i));
                if (tr != null) page.tracks.add(tr);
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

        // Hydrate real playlist title & cover when missing
        if (TextUtils.isEmpty(stub.title) || "VK Playlist".equals(stub.title) || "VK Album".equals(stub.title)) {
            try {
                final Map<String, String> mp = new HashMap<>();
                mp.put("owner_id", ownerId);
                mp.put("playlist_id", playlistId);
                if (!TextUtils.isEmpty(accessKey)) mp.put("access_key", accessKey);
                final JSONObject meta = callApi("audio.getPlaylistById", mp, token, 5000, 131_072);
                final JSONObject resp = meta != null ? meta.optJSONObject("response") : null;
                if (resp != null) {
                    final IosgramMusicAlbum parsed = parsePlaylist(resp);
                    if (parsed != null) {
                        if (!TextUtils.isEmpty(parsed.title)) stub.title = parsed.title;
                        if (!TextUtils.isEmpty(parsed.artist)) stub.artist = parsed.artist;
                        if (!TextUtils.isEmpty(parsed.coverUrl)) stub.coverUrl = parsed.coverUrl;
                        if (!TextUtils.isEmpty(parsed.year)) stub.year = parsed.year;
                    }
                }
            } catch (IOException ignore) {
            }
        }

        final Map<String, String> p = new HashMap<>();
        p.put("owner_id", ownerId);
        p.put("album_id", playlistId);
        p.put("count", "200");
        if (!TextUtils.isEmpty(accessKey)) p.put("access_key", accessKey);
        final JSONObject root = callApi("audio.get", p, token, 9500, 1_800_000);
        final JSONObject resp = root != null ? root.optJSONObject("response") : null;
        final JSONArray items = resp != null ? resp.optJSONArray("items") : null;
        if (items != null) {
            stub.tracks.clear();
            int idx = 1;
            for (int i = 0; i < items.length(); i++) {
                final IosgramMusicTrack tr = parseTrack(items.optJSONObject(i));
                if (tr != null) {
                    tr.trackNum = idx++;
                    if (TextUtils.isEmpty(tr.album) && !TextUtils.isEmpty(stub.title)) tr.album = stub.title;
                    if (TextUtils.isEmpty(tr.coverUrl) && !TextUtils.isEmpty(stub.coverUrl)) tr.coverUrl = stub.coverUrl;
                    stub.tracks.add(tr);
                }
            }
            stub.trackCount = stub.tracks.size();
        }
        return stub;
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null) throw new IOException("Invalid VK track");
        if (!TextUtils.isEmpty(token) && !TextUtils.isEmpty(track.trackId)) {
            final Map<String, String> p = new HashMap<>();
            p.put("audios", track.trackId);
            final JSONObject root = callApi("audio.getById", p, token, 8000, 262_144);
            final JSONArray resp = root != null ? root.optJSONArray("response") : null;
            if (resp != null && resp.length() > 0) {
                final JSONObject item = resp.optJSONObject(0);
                final String url = item != null ? item.optString("url", "") : "";
                if (!TextUtils.isEmpty(url)) {
                    final boolean hls = url.contains(".m3u8");
                    final IosgramMusicStream stream = new IosgramMusicStream(
                        url, hls ? "application/x-mpegURL" : "audio/mpeg", hls, 15 * 60_000L);
                    stream.headers.put("User-Agent", KATE_UA);
                    return stream;
                }
            }
        }
        if (!TextUtils.isEmpty(track.streamHintUrl)) {
            final String url = track.streamHintUrl;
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
