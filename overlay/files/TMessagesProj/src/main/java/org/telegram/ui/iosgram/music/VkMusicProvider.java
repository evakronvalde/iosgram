package org.telegram.ui.iosgram.music;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.iosgram.IosgramConfig;

import java.io.IOException;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Native VK Music HTTP API provider ({@code api.vk.com/method/audio.*}).
 * Security-hardened: always transmits {@code access_token} inside HTTPS {@code POST} form bodies
 * (never in URL query strings). Supports full typed catalog search ({@code audio.search},
 * {@code audio.searchAlbums}, {@code audio.searchPlaylists}, {@code audio.searchArtists}),
 * offset pagination, album/playlist/artist browse, direct MP3 &amp; proxy-routed AES-128 HLS
 * streams, personal library import, and explicit auth/captcha/rate-limit diagnostics.
 */
public final class VkMusicProvider implements IosgramMusicProvider {

    public static final String ID = "vk";
    private static final String API = "https://api.vk.com/method/";
    private static final String API_V = "5.131";
    private static final String KATE_UA = "KateMobileAndroid/109.1 lite-550 (Android 15; SDK 35; arm64-v8a; Samsung SM-A556E; ru)";

    private static final Pattern AUDIO_URL_RE = Pattern.compile("vk\\.(?:com|ru)/audio(-?\\d+_\\d+)(?:_([a-zA-Z0-9]+))?", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLAYLIST_URL_RE = Pattern.compile("vk\\.(?:com|ru)/music/(album|playlist)/(-?\\d+)_(\\d+)(?:_([a-zA-Z0-9]+))?", Pattern.CASE_INSENSITIVE);
    private static final Pattern OG_TITLE_RE = Pattern.compile("<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern OG_IMAGE_RE = Pattern.compile("<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return IosgramConfig.t("VK Музыка", "VK Music");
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
            Capability.SEARCH_PLAYLISTS,
            Capability.SEARCH_ARTISTS,
            Capability.ARTIST_PAGE,
            Capability.PAGINATION,
            Capability.RESOLVE_URL,
            Capability.REQUIRED_AUTH,
            Capability.USER_LIBRARY,
            Capability.HIGH_BITRATE,
            Capability.HLS_STREAMS
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return IosgramConfig.t(
            "Укажите access_token VK Audio (vk1.a....) для поиска, потокового воспроизведения и импорта «Моей музыки» ВК. Передаётся только в теле POST и хранится в Android Keystore.",
            "Enter a VK Audio access_token (vk1.a....) for catalog search, streaming, and My Audio import. Sent only in POST body and stored in Android Keystore.");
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

    private JSONObject callApi(String method, Map<String, String> params, String token, int timeoutMs, int maxBytes) throws IOException {
        final Map<String, String> form = new HashMap<>();
        if (params != null) form.putAll(params);
        form.put("v", API_V);
        form.put("access_token", normalizeToken(token));
        final IosgramMusicNet.Response resp;
        try {
            resp = IosgramMusicNet.postFormWithStatus(API + method, form, headers(), timeoutMs, maxBytes);
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        }
        if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
            throw IosgramMusicNet.httpError(resp.code, displayName(), !TextUtils.isEmpty(token));
        }
        try {
            final JSONObject root = new JSONObject(resp.body);
            final JSONObject err = root.optJSONObject("error");
            if (err != null) {
                final int code = err.optInt("error_code", 0);
                final String msg = err.optString("error_msg", "VK API error");
                if (code == 5 || code == 1117 || code == 28 || code == 15) {
                    throw new AuthException(ErrorKind.AUTH_EXPIRED,
                        IosgramConfig.t("Токен VK недействителен или нет доступа к аудио (код " + code + ")",
                            "VK token invalid or lacks audio scope (code " + code + ")"), code);
                }
                if (code == 14) {
                    throw new AuthException(ErrorKind.AUTH_EXPIRED,
                        IosgramConfig.t("VK запросил капчу (код 14). Обновите токен.",
                            "VK captcha required (code 14). Renew token."), code);
                }
                if (code == 6 || code == 29) {
                    throw new ProviderException(ErrorKind.RATE_LIMIT, code,
                        LocaleController.formatString(R.string.IosMusicErrRateLimit, displayName()));
                }
                throw new ProviderException(ErrorKind.PROVIDER_ERROR, code,
                    LocaleController.formatString(R.string.IosMusicErrProvider, displayName(), "VK " + code + ": " + msg));
            }
            return root;
        } catch (IOException ioe) {
            throw ioe;
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("VK: ошибка разбора ответа", "VK " + method + " parse failed"), e);
        }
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
        if (TextUtils.isEmpty(token)) {
            throw new AuthException(ErrorKind.AUTH_REQUIRED,
                LocaleController.formatString(R.string.IosMusicErrAuthRequired, displayName()), 0);
        }
        int offset = 0;
        if (!TextUtils.isEmpty(cursor)) {
            try {
                offset = Math.max(0, Integer.parseInt(cursor.trim()));
            } catch (NumberFormatException ignore) {
            }
        }
        final int count = Math.max(5, Math.min(50, limit));

        if (page.category == SearchCategory.ALL || page.category == SearchCategory.TRACKS) {
            final Map<String, String> p = new HashMap<>();
            p.put("q", query);
            p.put("auto_complete", "1");
            p.put("count", String.valueOf(count));
            p.put("offset", String.valueOf(offset));
            final JSONObject root = callApi("audio.search", p, token, 7000, 1_500_000);
            final JSONObject resp = root != null ? root.optJSONObject("response") : null;
            final JSONArray items = resp != null ? resp.optJSONArray("items") : null;
            final int total = resp != null ? resp.optInt("count", 0) : 0;
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    final IosgramMusicTrack tr = parseTrack(items.optJSONObject(i));
                    if (tr != null) page.tracks.add(tr);
                }
                if (items.length() > 0 && offset + items.length() < total) {
                    page.nextCursor = String.valueOf(offset + items.length());
                    page.hasMore = true;
                }
            }
        }

        if ((page.category == SearchCategory.ALL && offset == 0) || page.category == SearchCategory.ALBUMS) {
            try {
                final Map<String, String> ap = new HashMap<>();
                ap.put("q", query);
                ap.put("count", String.valueOf(page.category == SearchCategory.ALL ? 8 : count));
                ap.put("offset", String.valueOf(page.category == SearchCategory.ALL ? 0 : offset));
                final JSONObject aRoot = callApi("audio.searchAlbums", ap, token, 5000, 768_000);
                final JSONObject resp = aRoot != null ? aRoot.optJSONObject("response") : null;
                final JSONArray items = resp != null ? resp.optJSONArray("items") : null;
                final int total = resp != null ? resp.optInt("count", 0) : 0;
                if (items != null) {
                    for (int i = 0; i < items.length(); i++) {
                        final IosgramMusicAlbum al = parsePlaylist(items.optJSONObject(i), IosgramMusicAlbum.Kind.ALBUM);
                        if (al != null) page.albums.add(al);
                    }
                    if (page.category == SearchCategory.ALBUMS && items.length() > 0 && offset + items.length() < total) {
                        page.nextCursor = String.valueOf(offset + items.length());
                        page.hasMore = true;
                    }
                }
            } catch (AuthException ae) {
                if (page.category == SearchCategory.ALBUMS) throw ae;
            } catch (IOException ioe) {
                if (page.category == SearchCategory.ALBUMS) throw ioe;
            }
        }

        if ((page.category == SearchCategory.ALL && offset == 0) || page.category == SearchCategory.PLAYLISTS) {
            try {
                final Map<String, String> pp = new HashMap<>();
                pp.put("q", query);
                pp.put("count", String.valueOf(page.category == SearchCategory.ALL ? 8 : count));
                pp.put("offset", String.valueOf(page.category == SearchCategory.ALL ? 0 : offset));
                final JSONObject pRoot = callApi("audio.searchPlaylists", pp, token, 5000, 768_000);
                final JSONObject resp = pRoot != null ? pRoot.optJSONObject("response") : null;
                final JSONArray items = resp != null ? resp.optJSONArray("items") : null;
                final int total = resp != null ? resp.optInt("count", 0) : 0;
                if (items != null) {
                    for (int i = 0; i < items.length(); i++) {
                        final IosgramMusicAlbum pl = parsePlaylist(items.optJSONObject(i), IosgramMusicAlbum.Kind.PLAYLIST);
                        if (pl != null) page.playlists.add(pl);
                    }
                    if (page.category == SearchCategory.PLAYLISTS && items.length() > 0 && offset + items.length() < total) {
                        page.nextCursor = String.valueOf(offset + items.length());
                        page.hasMore = true;
                    }
                }
            } catch (AuthException ae) {
                if (page.category == SearchCategory.PLAYLISTS) throw ae;
            } catch (IOException ioe) {
                if (page.category == SearchCategory.PLAYLISTS) throw ioe;
            }
        }

        if ((page.category == SearchCategory.ALL && offset == 0) || page.category == SearchCategory.ARTISTS) {
            try {
                final Map<String, String> rp = new HashMap<>();
                rp.put("q", query);
                rp.put("count", String.valueOf(page.category == SearchCategory.ALL ? 6 : count));
                rp.put("offset", String.valueOf(page.category == SearchCategory.ALL ? 0 : offset));
                final JSONObject rRoot = callApi("audio.searchArtists", rp, token, 5000, 512_000);
                final JSONObject resp = rRoot != null ? rRoot.optJSONObject("response") : null;
                final JSONArray items = resp != null ? resp.optJSONArray("items") : null;
                final int total = resp != null ? resp.optInt("count", 0) : 0;
                if (items != null) {
                    for (int i = 0; i < items.length(); i++) {
                        final IosgramMusicArtist ar = parseArtist(items.optJSONObject(i));
                        if (ar != null) page.artists.add(ar);
                    }
                    if (page.category == SearchCategory.ARTISTS && items.length() > 0 && offset + items.length() < total) {
                        page.nextCursor = String.valueOf(offset + items.length());
                        page.hasMore = true;
                    }
                }
            } catch (IOException ignore) {
                // Some VK clients restrict audio.searchArtists; do not fail ALL search
            }
        }
        return page;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        page.providerId = ID;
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
            if (IosgramMusicProviders.allowCrossProviderFallback()) {
                final IosgramMusicTrack og = resolvePublicOgTrack(url, audios);
                if (og != null) {
                    page.tracks.add(og);
                    return page;
                }
            }
            throw new AuthException(ErrorKind.AUTH_REQUIRED,
                LocaleController.formatString(R.string.IosMusicErrAuthRequired, displayName()), 0);
        }
        final Matcher pm = PLAYLIST_URL_RE.matcher(url);
        if (pm.find()) {
            if (TextUtils.isEmpty(token)) {
                throw new AuthException(ErrorKind.AUTH_REQUIRED,
                    LocaleController.formatString(R.string.IosMusicErrAuthRequired, displayName()), 0);
            }
            final boolean isPl = "playlist".equalsIgnoreCase(pm.group(1));
            final String ownerId = pm.group(2);
            final String albumId = pm.group(3);
            final String accessKey = pm.group(4);
            final String compoundId = ownerId + "_" + albumId + (!TextUtils.isEmpty(accessKey) ? ("_" + accessKey) : "");
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(
                ID, compoundId,
                isPl ? IosgramMusicAlbum.Kind.PLAYLIST : IosgramMusicAlbum.Kind.ALBUM,
                isPl ? "VK Playlist" : "VK Album", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null) {
                if (full.isPlaylist()) page.playlists.add(full);
                else page.albums.add(full);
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
            rawTitle = rawTitle.replace("| ВКонтакте", "").replace("| VK", "").trim();
            if (rawTitle.isEmpty() || rawTitle.equalsIgnoreCase("VK")) return null;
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
            if (im.find()) cover = IosgramMusicNet.htmlUnescape(im.group(1)).trim();
            return new IosgramMusicTrack(ID, audioId, title, artist, null, 0, cover, url);
        } catch (Throwable ignore) {
            return null;
        }
    }

    @Override
    public SearchPage fetchUserLibrary(String token, int limit) throws IOException {
        final SearchPage page = new SearchPage();
        page.providerId = ID;
        if (TextUtils.isEmpty(token)) {
            throw new AuthException(ErrorKind.AUTH_REQUIRED,
                LocaleController.formatString(R.string.IosMusicErrAuthRequired, displayName()), 0);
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
        if (stub == null || TextUtils.isEmpty(stub.albumId)) return stub;
        if (TextUtils.isEmpty(token)) {
            throw new AuthException(ErrorKind.AUTH_REQUIRED,
                LocaleController.formatString(R.string.IosMusicErrAuthRequired, displayName()), 0);
        }
        final String[] parts = stub.albumId.split("_");
        if (parts.length < 2) return stub;
        final String ownerId = parts[0];
        final String playlistId = parts[1];
        final String accessKey = parts.length >= 3 ? parts[2] : "";

        if (TextUtils.isEmpty(stub.title) || "VK Playlist".equals(stub.title) || "VK Album".equals(stub.title)) {
            try {
                final Map<String, String> mp = new HashMap<>();
                mp.put("owner_id", ownerId);
                mp.put("playlist_id", playlistId);
                if (!TextUtils.isEmpty(accessKey)) mp.put("access_key", accessKey);
                final JSONObject meta = callApi("audio.getPlaylistById", mp, token, 5000, 131_072);
                final JSONObject resp = meta != null ? meta.optJSONObject("response") : null;
                if (resp != null) {
                    final IosgramMusicAlbum parsed = parsePlaylist(resp, stub.kind);
                    if (parsed != null) {
                        if (!TextUtils.isEmpty(parsed.title)) stub.title = parsed.title;
                        if (!TextUtils.isEmpty(parsed.artist)) stub.artist = parsed.artist;
                        if (!TextUtils.isEmpty(parsed.coverUrl)) stub.coverUrl = parsed.coverUrl;
                        if (!TextUtils.isEmpty(parsed.year)) stub.year = parsed.year;
                        if (!TextUtils.isEmpty(parsed.description)) stub.description = parsed.description;
                    }
                }
            } catch (IOException ignore) {
            }
        }

        int offset = 0;
        final boolean isNext = !TextUtils.isEmpty(stub.nextCursor);
        if (isNext) {
            try {
                offset = Math.max(0, Integer.parseInt(stub.nextCursor.trim()));
            } catch (NumberFormatException ignore) {
            }
        }
        final Map<String, String> p = new HashMap<>();
        p.put("owner_id", ownerId);
        p.put("album_id", playlistId);
        p.put("count", "100");
        p.put("offset", String.valueOf(offset));
        if (!TextUtils.isEmpty(accessKey)) p.put("access_key", accessKey);
        final JSONObject root = callApi("audio.get", p, token, 9500, 1_800_000);
        final JSONObject resp = root != null ? root.optJSONObject("response") : null;
        final JSONArray items = resp != null ? resp.optJSONArray("items") : null;
        final int total = resp != null ? resp.optInt("count", 0) : 0;
        if (items != null) {
            if (!isNext) stub.tracks.clear();
            int idx = stub.tracks.size() + 1;
            for (int i = 0; i < items.length(); i++) {
                final IosgramMusicTrack tr = parseTrack(items.optJSONObject(i));
                if (tr != null) {
                    tr.trackNum = idx++;
                    if (TextUtils.isEmpty(tr.album) && !TextUtils.isEmpty(stub.title)) tr.album = stub.title;
                    if (TextUtils.isEmpty(tr.coverUrl) && !TextUtils.isEmpty(stub.coverUrl)) tr.coverUrl = stub.coverUrl;
                    stub.tracks.add(tr);
                }
            }
            if (items.length() > 0 && offset + items.length() < total) {
                stub.nextCursor = String.valueOf(offset + items.length());
                stub.hasMoreTracks = true;
            } else {
                stub.nextCursor = null;
                stub.hasMoreTracks = false;
            }
            stub.trackCount = Math.max(total, stub.tracks.size());
        }
        return stub;
    }

    @Override
    public IosgramMusicArtist fetchArtist(IosgramMusicArtist stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.artistId)) return stub;
        if (TextUtils.isEmpty(token)) {
            throw new AuthException(ErrorKind.AUTH_REQUIRED,
                LocaleController.formatString(R.string.IosMusicErrAuthRequired, displayName()), 0);
        }
        final Map<String, String> tp = new HashMap<>();
        tp.put("artist_id", stub.artistId);
        tp.put("count", "30");
        final JSONObject root = callApi("audio.getAudiosByArtist", tp, token, 8000, 1_200_000);
        final JSONObject resp = root != null ? root.optJSONObject("response") : null;
        final JSONArray items = resp != null ? resp.optJSONArray("items") : null;
        stub.topTracks.clear();
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                final IosgramMusicTrack tr = parseTrack(items.optJSONObject(i));
                if (tr != null) stub.topTracks.add(tr);
            }
        }
        try {
            final Map<String, String> ap = new HashMap<>();
            ap.put("artist_id", stub.artistId);
            ap.put("count", "20");
            final JSONObject aRoot = callApi("audio.getAlbumsByArtist", ap, token, 6000, 768_000);
            final JSONObject aResp = aRoot != null ? aRoot.optJSONObject("response") : null;
            final JSONArray aItems = aResp != null ? aResp.optJSONArray("items") : null;
            stub.albums.clear();
            if (aItems != null) {
                for (int i = 0; i < aItems.length(); i++) {
                    final IosgramMusicAlbum al = parsePlaylist(aItems.optJSONObject(i), IosgramMusicAlbum.Kind.ALBUM);
                    if (al != null) stub.albums.add(al);
                }
            }
        } catch (IOException ignore) {
        }
        return stub;
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null) {
            throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
                IosgramConfig.t("Некорректный трек VK", "Invalid VK track"));
        }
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
                        url, hls ? "application/x-mpegURL" : "audio/mpeg", hls, 15 * 60_000L, false, 320, track.durationSec);
                    stream.resolvedFromProviderId = ID;
                    stream.headers.put("User-Agent", KATE_UA);
                    track.isPreview = false;
                    track.resolvedFromProviderId = ID;
                    return stream;
                }
            }
        }
        if (!TextUtils.isEmpty(track.streamHintUrl)) {
            final String url = track.streamHintUrl;
            final boolean hls = url.contains(".m3u8");
            final IosgramMusicStream stream = new IosgramMusicStream(
                url, hls ? "application/x-mpegURL" : "audio/mpeg", hls, 5 * 60_000L, false, 320, track.durationSec);
            stream.resolvedFromProviderId = ID;
            stream.headers.put("User-Agent", KATE_UA);
            track.isPreview = false;
            track.resolvedFromProviderId = ID;
            return stream;
        }
        if (IosgramMusicProviders.allowCrossProviderFallback()) {
            final IosgramMusicStream fallback = IosgramMusicProviders.resolveCrossProviderFallback(track, ID);
            if (fallback != null) return fallback;
        }
        if (TextUtils.isEmpty(token)) {
            throw new AuthException(ErrorKind.AUTH_REQUIRED,
                LocaleController.formatString(R.string.IosMusicErrAuthRequired, displayName()), 0);
        }
        throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
            IosgramConfig.t("VK: аудиопоток недоступен (трек ограничен правообладателем)",
                "VK stream unavailable (restricted or removed)"));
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

    private static IosgramMusicAlbum parsePlaylist(JSONObject item, IosgramMusicAlbum.Kind kind) {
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
        String cover = extractThumb(item.optJSONObject("photo"));
        if (cover == null) {
            final JSONArray thumbs = item.optJSONArray("thumbs");
            if (thumbs != null && thumbs.length() > 0) cover = extractThumb(thumbs.optJSONObject(0));
        }
        final String pathSeg = kind == IosgramMusicAlbum.Kind.PLAYLIST ? "playlist" : "album";
        final IosgramMusicAlbum al = new IosgramMusicAlbum(
            ID, compound, kind, title, artist, yearInt > 0 ? String.valueOf(yearInt) : "", cover,
            "https://vk.com/music/" + pathSeg + "/" + compound);
        al.trackCount = item.optInt("count", 0);
        al.description = item.optString("description", "").trim();
        return al;
    }

    private static IosgramMusicArtist parseArtist(JSONObject item) {
        if (item == null) return null;
        final String id = item.optString("id", "").trim();
        final String name = item.optString("name", "").trim();
        if (id.isEmpty() || name.isEmpty()) return null;
        String avatar = null;
        final JSONArray photos = item.optJSONArray("photo");
        if (photos != null && photos.length() > 0) {
            final JSONObject last = photos.optJSONObject(photos.length() - 1);
            if (last != null) avatar = last.optString("url", null);
        }
        return new IosgramMusicArtist(ID, id, name, "", avatar, "https://vk.com/artist/" + id);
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
