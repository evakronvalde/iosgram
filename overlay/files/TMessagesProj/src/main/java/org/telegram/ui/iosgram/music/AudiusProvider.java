package org.telegram.ui.iosgram.music;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.iosgram.IosgramMusicBots;

import java.io.IOException;
import java.util.EnumSet;
import java.util.Locale;

/**
 * Native Audius official public REST API provider ({@code api.audius.co/v1}).
 * Zero API key, zero account required, full-length direct 320 kbps MP3 streams (progressive HTTPS),
 * track & playlist search, and {@code audius.co} direct share link import.
 */
public final class AudiusProvider implements IosgramMusicProvider {

    public static final String ID = "audius";
    private static final String APP_NAME = "iOSgram";
    private static final String[] HOSTS = {
        "https://api.audius.co",
        "https://discoveryprovider.audius.co",
        "https://discoveryprovider2.audius.co"
    };

    private static volatile String activeHost = HOSTS[0];

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "Audius";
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
            Capability.HIGH_BITRATE
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return russian
            ? "Официальный открытый API Audius — авторизация и токен не требуются."
            : "Official open Audius API — no authorization or token required.";
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("://audius.co/") || lower.contains("://www.audius.co/");
    }

    private static String apiGet(String pathAndQuery, int timeoutMs, int maxBytes) throws IOException {
        final String sep = pathAndQuery.contains("?") ? "&" : "?";
        final String suffix = pathAndQuery + sep + "app_name=" + APP_NAME;
        final String preferred = activeHost;
        IOException lastErr = null;
        try {
            final String body = IosgramMusicNet.get(preferred + suffix, null, timeoutMs, maxBytes);
            if (!TextUtils.isEmpty(body)) return body;
        } catch (IOException e) {
            lastErr = e;
        }
        for (String host : HOSTS) {
            if (host.equals(preferred)) continue;
            try {
                final String body = IosgramMusicNet.get(host + suffix, null, timeoutMs, maxBytes);
                if (!TextUtils.isEmpty(body)) {
                    activeHost = host;
                    return body;
                }
            } catch (IOException e) {
                lastErr = e;
            }
        }
        if (lastErr != null) throw lastErr;
        return null;
    }

    @Override
    public SearchPage search(String query, int limit, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(query)) return page;
        final int max = Math.max(5, Math.min(25, limit));
        final String raw = apiGet("/v1/tracks/search?query=" + IosgramMusicNet.enc(query), 6000, 1_000_000);
        if (!TextUtils.isEmpty(raw)) {
            try {
                final JSONArray data = new JSONObject(raw).optJSONArray("data");
                if (data != null) {
                    for (int i = 0; i < data.length() && page.tracks.size() < max; i++) {
                        final IosgramMusicTrack tr = parseTrack(data.optJSONObject(i));
                        if (tr != null) page.tracks.add(tr);
                    }
                }
            } catch (Exception e) {
                throw new IOException("Audius search parse error", e);
            }
        }
        if (IosgramMusicBots.catalogAlbumSearchEnabled() && !page.tracks.isEmpty()) {
            try {
                final String pRaw = apiGet("/v1/playlists/search?query=" + IosgramMusicNet.enc(query), 3500, 512_000);
                if (!TextUtils.isEmpty(pRaw)) {
                    final JSONArray data = new JSONObject(pRaw).optJSONArray("data");
                    if (data != null) {
                        for (int i = 0; i < data.length() && page.albums.size() < 6; i++) {
                            final IosgramMusicAlbum al = parsePlaylist(data.optJSONObject(i));
                            if (al != null) page.albums.add(al);
                        }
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
        if (TextUtils.isEmpty(url)) return page;
        final String raw = apiGet("/v1/resolve?url=" + IosgramMusicNet.enc(url.trim()), 8000, 1_200_000);
        if (TextUtils.isEmpty(raw)) return page;
        try {
            final JSONObject root = new JSONObject(raw);
            final Object dataObj = root.opt("data");
            JSONObject item = null;
            if (dataObj instanceof JSONObject) {
                item = (JSONObject) dataObj;
            } else if (dataObj instanceof JSONArray && ((JSONArray) dataObj).length() > 0) {
                item = ((JSONArray) dataObj).optJSONObject(0);
            }
            if (item == null) return page;
            if (item.has("playlist_name")) {
                final IosgramMusicAlbum al = parsePlaylist(item);
                if (al != null) {
                    final IosgramMusicAlbum full = fetchAlbum(al, token);
                    page.albums.add(full);
                    page.tracks.addAll(full.tracks);
                }
            } else {
                final IosgramMusicTrack tr = parseTrack(item);
                if (tr != null) page.tracks.add(tr);
            }
        } catch (Exception e) {
            throw new IOException("Audius resolve parse error", e);
        }
        return page;
    }

    @Override
    public IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.albumId)) return stub;
        final String raw = apiGet("/v1/playlists/" + IosgramMusicNet.enc(stub.albumId) + "/tracks", 8000, 1_500_000);
        if (TextUtils.isEmpty(raw)) return stub;
        try {
            final JSONArray data = new JSONObject(raw).optJSONArray("data");
            if (data != null) {
                stub.tracks.clear();
                int idx = 1;
                for (int i = 0; i < data.length(); i++) {
                    final IosgramMusicTrack tr = parseTrack(data.optJSONObject(i));
                    if (tr != null) {
                        tr.trackNum = idx++;
                        if (TextUtils.isEmpty(tr.album)) tr.album = stub.title;
                        if (TextUtils.isEmpty(tr.coverUrl)) tr.coverUrl = stub.coverUrl;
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
        if (track == null || TextUtils.isEmpty(track.trackId)) {
            throw new IOException("Invalid Audius track");
        }
        final String streamEndpoint = activeHost + "/v1/tracks/" + IosgramMusicNet.enc(track.trackId) + "/stream?app_name=" + APP_NAME;
        final String resolvedUrl = IosgramMusicNet.resolveFinalRedirect(streamEndpoint, null, 8000);
        if (TextUtils.isEmpty(resolvedUrl)) {
            throw new IOException("Audius stream URL missing");
        }
        final boolean hls = resolvedUrl.contains(".m3u8");
        final IosgramMusicStream s = new IosgramMusicStream(
            resolvedUrl, hls ? "application/x-mpegURL" : "audio/mpeg", hls, 20 * 60_000L);
        s.headers.put("User-Agent", IosgramMusicNet.DEFAULT_UA);
        return s;
    }

    private static IosgramMusicTrack parseTrack(JSONObject o) {
        if (o == null) return null;
        if (!o.optBoolean("is_streamable", true)) return null;
        final String id = o.optString("id", "").trim();
        final String title = o.optString("title", "").trim();
        if (id.isEmpty() || title.isEmpty()) return null;
        final JSONObject user = o.optJSONObject("user");
        final String artist = user != null ? user.optString("name", "").trim() : "";
        final int dur = Math.max(1, o.optInt("duration", 0));
        final String art = bestArtwork(o.optJSONObject("artwork"));
        final String permalink = o.optString("permalink", "");
        final String webUrl = !permalink.isEmpty()
            ? (permalink.startsWith("http") ? permalink : ("https://audius.co" + permalink))
            : "https://audius.co";
        final IosgramMusicTrack tr = new IosgramMusicTrack(ID, id, title, artist, null, dur, art, webUrl);
        tr.mimeType = "audio/mpeg";
        return tr;
    }

    private static IosgramMusicAlbum parsePlaylist(JSONObject o) {
        if (o == null) return null;
        final String id = o.optString("id", "").trim();
        final String title = o.optString("playlist_name", "").trim();
        if (id.isEmpty() || title.isEmpty()) return null;
        final JSONObject user = o.optJSONObject("user");
        final String artist = user != null ? user.optString("name", "").trim() : "";
        final String art = bestArtwork(o.optJSONObject("artwork"));
        final String permalink = o.optString("permalink", "");
        final String webUrl = !permalink.isEmpty()
            ? (permalink.startsWith("http") ? permalink : ("https://audius.co" + permalink))
            : "https://audius.co";
        final IosgramMusicAlbum al = new IosgramMusicAlbum(ID, id, title, artist, "", art, webUrl);
        final JSONArray contents = o.optJSONArray("playlist_contents");
        al.trackCount = contents != null ? contents.length() : o.optInt("track_count", 0);
        return al;
    }

    private static String bestArtwork(JSONObject art) {
        if (art == null) return null;
        final String[] keys = {"1000x1000", "480x480", "150x150"};
        for (String k : keys) {
            final String u = art.optString(k, "").trim();
            if (!u.isEmpty()) return u;
        }
        return null;
    }
}
