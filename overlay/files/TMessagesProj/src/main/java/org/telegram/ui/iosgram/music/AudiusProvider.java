package org.telegram.ui.iosgram.music;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.iosgram.IosgramConfig;

import java.io.IOException;
import java.util.EnumSet;
import java.util.Locale;

/**
 * Native Audius official public REST API provider ({@code api.audius.co/v1}).
 * Zero API key, zero account required, full-length direct 320 kbps progressive MP3 streams,
 * full typed catalog search (tracks, albums, playlists, artists), offset pagination, and
 * {@code audius.co} direct share link import.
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
            Capability.SEARCH_PLAYLISTS,
            Capability.SEARCH_ARTISTS,
            Capability.ARTIST_PAGE,
            Capability.PAGINATION,
            Capability.RESOLVE_URL,
            Capability.NO_AUTH_REQUIRED,
            Capability.HIGH_BITRATE
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return IosgramConfig.t(
            "Официальный открытый API Audius — авторизация и токен не требуются.",
            "Official open Audius API — no authorization or token required.");
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("://audius.co/") || lower.contains("://www.audius.co/");
    }

    private String apiGet(String pathAndQuery, int timeoutMs, int maxBytes) throws IOException {
        final String sep = pathAndQuery.contains("?") ? "&" : "?";
        final String suffix = pathAndQuery + sep + "app_name=" + APP_NAME;
        final String preferred = activeHost;
        IOException lastErr = null;
        int lastHttp = 0;
        for (int attempt = 0; attempt <= HOSTS.length; attempt++) {
            final String host = attempt == 0 ? preferred : HOSTS[attempt - 1];
            if (attempt > 0 && host.equals(preferred)) continue;
            IosgramMusicNet.checkNotCancelled();
            try {
                final IosgramMusicNet.Response resp = IosgramMusicNet.getWithStatus(host + suffix, null, timeoutMs, maxBytes);
                lastHttp = resp.code;
                if (resp.isSuccess() && !TextUtils.isEmpty(resp.body)) {
                    activeHost = host;
                    return resp.body;
                }
            } catch (IOException e) {
                lastErr = e;
                final ProviderException pe = IosgramMusicNet.classifyError(e, displayName());
                if (pe.kind == ErrorKind.PROXY_BLOCKED || pe.kind == ErrorKind.OFFLINE) {
                    throw pe;
                }
            }
        }
        if (lastErr != null) throw IosgramMusicNet.classifyError(lastErr, displayName());
        if (lastHttp != 0) throw IosgramMusicNet.httpError(lastHttp, displayName(), false);
        return null;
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

        int offset = 0;
        if (!TextUtils.isEmpty(cursor)) {
            try {
                offset = Math.max(0, Integer.parseInt(cursor.trim()));
            } catch (NumberFormatException ignore) {
            }
        }
        final int max = Math.max(5, Math.min(35, limit));

        if (page.category == SearchCategory.ALL || page.category == SearchCategory.TRACKS) {
            final String raw = apiGet("/v1/tracks/search?query=" + IosgramMusicNet.enc(query) + "&limit=" + max + "&offset=" + offset, 6500, 1_200_000);
            if (!TextUtils.isEmpty(raw)) {
                try {
                    final JSONArray data = new JSONObject(raw).optJSONArray("data");
                    if (data != null) {
                        for (int i = 0; i < data.length() && page.tracks.size() < max; i++) {
                            final IosgramMusicTrack tr = parseTrack(data.optJSONObject(i));
                            if (tr != null) page.tracks.add(tr);
                        }
                        if (data.length() >= max) {
                            page.nextCursor = String.valueOf(offset + data.length());
                            page.hasMore = true;
                        }
                    }
                } catch (Exception e) {
                    throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                        IosgramConfig.t("Audius: ошибка разбора ответа", "Audius search parse error"), e);
                }
            }
        }

        if ((page.category == SearchCategory.ALL && offset == 0) || page.category == SearchCategory.ALBUMS || page.category == SearchCategory.PLAYLISTS) {
            try {
                final String typeParam = page.category == SearchCategory.ALBUMS ? "&type=album"
                    : (page.category == SearchCategory.PLAYLISTS ? "&type=playlist" : "");
                final int pLim = page.category == SearchCategory.ALL ? 12 : max;
                final int pOff = page.category == SearchCategory.ALL ? 0 : offset;
                final String pRaw = apiGet("/v1/playlists/search?query=" + IosgramMusicNet.enc(query) + typeParam + "&limit=" + pLim + "&offset=" + pOff, 5000, 768_000);
                if (!TextUtils.isEmpty(pRaw)) {
                    final JSONArray data = new JSONObject(pRaw).optJSONArray("data");
                    if (data != null) {
                        for (int i = 0; i < data.length(); i++) {
                            final JSONObject item = data.optJSONObject(i);
                            final IosgramMusicAlbum al = parsePlaylist(item);
                            if (al == null) continue;
                            if (al.isPlaylist()) {
                                if (page.category != SearchCategory.ALBUMS && page.playlists.size() < pLim) {
                                    page.playlists.add(al);
                                }
                            } else {
                                if (page.category != SearchCategory.PLAYLISTS && page.albums.size() < pLim) {
                                    page.albums.add(al);
                                }
                            }
                        }
                        if ((page.category == SearchCategory.ALBUMS || page.category == SearchCategory.PLAYLISTS) && data.length() >= pLim) {
                            page.nextCursor = String.valueOf(offset + data.length());
                            page.hasMore = true;
                        }
                    }
                }
            } catch (IOException ioe) {
                if (page.category == SearchCategory.ALBUMS || page.category == SearchCategory.PLAYLISTS) throw ioe;
            } catch (Exception ignore) {
            }
        }

        if ((page.category == SearchCategory.ALL && offset == 0) || page.category == SearchCategory.ARTISTS) {
            try {
                final int uLim = page.category == SearchCategory.ALL ? 6 : max;
                final int uOff = page.category == SearchCategory.ALL ? 0 : offset;
                final String uRaw = apiGet("/v1/users/search?query=" + IosgramMusicNet.enc(query) + "&limit=" + uLim + "&offset=" + uOff, 4500, 512_000);
                if (!TextUtils.isEmpty(uRaw)) {
                    final JSONArray data = new JSONObject(uRaw).optJSONArray("data");
                    if (data != null) {
                        for (int i = 0; i < data.length() && page.artists.size() < uLim; i++) {
                            final IosgramMusicArtist ar = parseArtist(data.optJSONObject(i));
                            if (ar != null) page.artists.add(ar);
                        }
                        if (page.category == SearchCategory.ARTISTS && data.length() >= uLim) {
                            page.nextCursor = String.valueOf(offset + data.length());
                            page.hasMore = true;
                        }
                    }
                }
            } catch (IOException ioe) {
                if (page.category == SearchCategory.ARTISTS) throw ioe;
            } catch (Exception ignore) {
            }
        }

        return page;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        page.providerId = ID;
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
                    if (full.isPlaylist()) page.playlists.add(full);
                    else page.albums.add(full);
                    page.tracks.addAll(full.tracks);
                }
            } else if (item.has("handle") && !item.has("duration")) {
                final IosgramMusicArtist ar = parseArtist(item);
                if (ar != null) {
                    final IosgramMusicArtist full = fetchArtist(ar, token);
                    page.artists.add(full);
                    page.tracks.addAll(full.topTracks);
                }
            } else {
                final IosgramMusicTrack tr = parseTrack(item);
                if (tr != null) page.tracks.add(tr);
            }
        } catch (IOException ioe) {
            throw ioe;
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("Audius: ошибка разбора ссылки", "Audius resolve parse error"), e);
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
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("Audius: ошибка загрузки треклиста", "Audius tracklist parse error"), e);
        }
        return stub;
    }

    @Override
    public IosgramMusicArtist fetchArtist(IosgramMusicArtist stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.artistId)) return stub;
        final String tRaw = apiGet("/v1/users/" + IosgramMusicNet.enc(stub.artistId) + "/tracks?limit=30", 8000, 1_500_000);
        if (!TextUtils.isEmpty(tRaw)) {
            try {
                final JSONArray data = new JSONObject(tRaw).optJSONArray("data");
                stub.topTracks.clear();
                if (data != null) {
                    for (int i = 0; i < data.length(); i++) {
                        final IosgramMusicTrack tr = parseTrack(data.optJSONObject(i));
                        if (tr != null) stub.topTracks.add(tr);
                    }
                }
            } catch (Exception ignore) {
            }
        }
        try {
            final String pRaw = apiGet("/v1/users/" + IosgramMusicNet.enc(stub.artistId) + "/playlists?limit=20", 6000, 768_000);
            if (!TextUtils.isEmpty(pRaw)) {
                final JSONArray data = new JSONObject(pRaw).optJSONArray("data");
                stub.albums.clear();
                if (data != null) {
                    for (int i = 0; i < data.length(); i++) {
                        final IosgramMusicAlbum al = parsePlaylist(data.optJSONObject(i));
                        if (al != null) stub.albums.add(al);
                    }
                }
            }
        } catch (Exception ignore) {
        }
        return stub;
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null || TextUtils.isEmpty(track.trackId)) {
            throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
                IosgramConfig.t("Некорректный трек Audius", "Invalid Audius track"));
        }
        final String streamEndpoint = activeHost + "/v1/tracks/" + IosgramMusicNet.enc(track.trackId) + "/stream?app_name=" + APP_NAME;
        final String resolvedUrl;
        try {
            resolvedUrl = IosgramMusicNet.resolveFinalRedirect(streamEndpoint, null, 8000);
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        }
        if (TextUtils.isEmpty(resolvedUrl)) {
            throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
                IosgramConfig.t("Audius: поток недоступен", "Audius stream URL missing"));
        }
        final boolean hls = resolvedUrl.contains(".m3u8");
        final IosgramMusicStream s = new IosgramMusicStream(
            resolvedUrl, hls ? "application/x-mpegURL" : "audio/mpeg", hls, 20 * 60_000L, false, 320, track.durationSec);
        s.resolvedFromProviderId = ID;
        s.headers.put("User-Agent", IosgramMusicNet.DEFAULT_UA);
        track.isPreview = false;
        track.resolvedFromProviderId = ID;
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
        final boolean isAlbum = o.optBoolean("is_album", false);
        final IosgramMusicAlbum al = new IosgramMusicAlbum(
            ID, id,
            isAlbum ? IosgramMusicAlbum.Kind.ALBUM : IosgramMusicAlbum.Kind.PLAYLIST,
            title, artist, "", art, webUrl);
        final JSONArray contents = o.optJSONArray("playlist_contents");
        al.trackCount = contents != null ? contents.length() : o.optInt("track_count", 0);
        al.description = o.optString("description", "").trim();
        return al;
    }

    private static IosgramMusicArtist parseArtist(JSONObject o) {
        if (o == null) return null;
        final String id = o.optString("id", "").trim();
        final String name = o.optString("name", "").trim();
        if (id.isEmpty() || name.isEmpty()) return null;
        final String avatar = bestArtwork(o.optJSONObject("profile_picture"));
        final int tracks = o.optInt("track_count", 0);
        final int followers = o.optInt("follower_count", 0);
        final StringBuilder sub = new StringBuilder();
        if (tracks > 0) sub.append(tracks).append(' ').append(IosgramConfig.t("треков", "tracks"));
        if (followers > 0) {
            if (sub.length() > 0) sub.append(" · ");
            sub.append(SoundCloudProvider.formatCompact(followers));
        }
        final String handle = o.optString("handle", "");
        final IosgramMusicArtist ar = new IosgramMusicArtist(
            ID, id, name, sub.toString(), avatar,
            !handle.isEmpty() ? ("https://audius.co/" + handle) : "https://audius.co");
        ar.trackCount = tracks;
        ar.followerCount = followers;
        return ar;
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
