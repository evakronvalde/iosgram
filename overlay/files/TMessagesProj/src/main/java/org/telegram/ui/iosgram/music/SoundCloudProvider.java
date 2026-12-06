package org.telegram.ui.iosgram.music;

import android.content.SharedPreferences;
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
 * Native SoundCloud HTTP v2 provider. Auto-discovers and persistently caches (24 h TTL) a valid
 * web {@code client_id} from SoundCloud's public assets (eliminating repeated multi-MB JS bundle
 * scrapes across app launches), refreshes {@code client_id} strictly on HTTP 401/403, prefers
 * full progressive MP3/AAC streams before HLS, and falls back across providers or marks 30 s Go+
 * previews honestly.
 */
public final class SoundCloudProvider implements IosgramMusicProvider {

    public static final String ID = "soundcloud";
    private static final String API_BASE = "https://api-v2.soundcloud.com";
    private static final String PREF_CID = "sc_cached_client_id";
    private static final String PREF_CID_TS = "sc_cached_client_id_ts";
    private static final long CID_TTL_MS = 24L * 3600_000L;

    private static final Pattern SCRIPT_SRC = Pattern.compile("src=\"(https://a-v2\\.sndcdn\\.com/assets/[^\"]+\\.js)\"");
    private static final Pattern CLIENT_ID_RE = Pattern.compile("client_id[\"']?\\s*[:=]\\s*[\"']?([a-zA-Z0-9]{32})[\"']?");

    private static volatile String cachedClientId;
    private static volatile long clientIdWallMs;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "SoundCloud";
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
            Capability.HLS_STREAMS,
            Capability.PREVIEW_FALLBACK
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return russian
            ? "Работает без ключа. По желанию укажите OAuth-токен (OAuth ...) или свой 32-символьный client_id."
            : "Works without a token. Optionally enter an OAuth token (OAuth ...) or custom 32-char client_id.";
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("soundcloud.com/") || lower.contains("snd.sc/");
    }

    private Map<String, String> buildHeaders(String token) {
        final Map<String, String> h = new HashMap<>();
        h.put("Origin", "https://soundcloud.com");
        h.put("Referer", "https://soundcloud.com/");
        if (!TextUtils.isEmpty(token)) {
            final String t = token.trim();
            if (t.length() != 32 || t.contains(" ") || t.startsWith("2-")) {
                h.put("Authorization", t.startsWith("OAuth ") ? t : ("OAuth " + t));
            }
        }
        return h;
    }

    private static boolean isCustomClientId(String token) {
        if (TextUtils.isEmpty(token)) return false;
        final String t = token.trim();
        return t.length() == 32 && t.matches("[a-zA-Z0-9]{32}");
    }

    private String getClientId(String token, boolean forceRefresh) throws IOException {
        if (isCustomClientId(token)) {
            return token.trim();
        }
        final long nowWall = System.currentTimeMillis();
        if (!forceRefresh && !TextUtils.isEmpty(cachedClientId) && nowWall - clientIdWallMs < CID_TTL_MS) {
            return cachedClientId;
        }
        synchronized (SoundCloudProvider.class) {
            if (!forceRefresh) {
                if (!TextUtils.isEmpty(cachedClientId) && nowWall - clientIdWallMs < CID_TTL_MS) {
                    return cachedClientId;
                }
                // Check persistent 24 h cache before downloading web JS bundles
                try {
                    final SharedPreferences sp = IosgramMusicProviders.prefs();
                    final String saved = sp.getString(PREF_CID, "");
                    final long savedTs = sp.getLong(PREF_CID_TS, 0L);
                    if (!TextUtils.isEmpty(saved) && saved.length() == 32 && nowWall - savedTs < CID_TTL_MS && nowWall >= savedTs) {
                        cachedClientId = saved;
                        clientIdWallMs = savedTs;
                        return saved;
                    }
                } catch (Throwable ignore) {
                }
            }
            final String html = IosgramMusicNet.get("https://soundcloud.com/discover", null, 7000, 512_000);
            if (!TextUtils.isEmpty(html)) {
                final Matcher m = SCRIPT_SRC.matcher(html);
                final ArrayList<String> scripts = new ArrayList<>();
                while (m.find()) {
                    scripts.add(m.group(1));
                }
                for (int i = scripts.size() - 1; i >= Math.max(0, scripts.size() - 6); i--) {
                    final String js = IosgramMusicNet.get(scripts.get(i), null, 7000, 1_800_000);
                    if (TextUtils.isEmpty(js)) continue;
                    final Matcher cm = CLIENT_ID_RE.matcher(js);
                    if (cm.find()) {
                        final String found = cm.group(1);
                        cachedClientId = found;
                        clientIdWallMs = System.currentTimeMillis();
                        try {
                            IosgramMusicProviders.prefs().edit()
                                .putString(PREF_CID, found)
                                .putLong(PREF_CID_TS, clientIdWallMs)
                                .apply();
                        } catch (Throwable ignore) {
                        }
                        return found;
                    }
                }
            }
            throw new IOException("SoundCloud client_id discovery failed");
        }
    }

    private String apiGet(String pathAndQuery, String token) throws IOException {
        String cid = getClientId(token, false);
        final String sep = pathAndQuery.contains("?") ? "&" : "?";
        final Map<String, String> h = buildHeaders(token);
        IosgramMusicNet.Response resp = IosgramMusicNet.getWithStatus(
            API_BASE + pathAndQuery + sep + "client_id=" + IosgramMusicNet.enc(cid), h, 7500, 1_500_000);
        // Only burn bandwidth re-scraping JS bundles on 401/403 (invalid/rotated client_id)
        if ((resp.code == 401 || resp.code == 403) && !isCustomClientId(token)) {
            cid = getClientId(token, true);
            resp = IosgramMusicNet.getWithStatus(
                API_BASE + pathAndQuery + sep + "client_id=" + IosgramMusicNet.enc(cid), h, 7500, 1_500_000);
        }
        if ((resp.code == 401 || resp.code == 403) && !TextUtils.isEmpty(token)) {
            throw new AuthException("SoundCloud auth rejected (HTTP " + resp.code + ")", resp.code);
        }
        return resp.isSuccess() ? resp.body : null;
    }

    @Override
    public SearchPage search(String query, int limit, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(query)) return page;
        final int lim = Math.max(5, Math.min(40, limit));
        final String raw = apiGet("/search?q=" + IosgramMusicNet.enc(query) + "&limit=" + lim + "&offset=0", token);
        if (TextUtils.isEmpty(raw)) return page;
        try {
            final JSONObject root = new JSONObject(raw);
            final JSONArray col = root.optJSONArray("collection");
            if (col == null) return page;
            for (int i = 0; i < col.length(); i++) {
                final JSONObject item = col.optJSONObject(i);
                if (item == null) continue;
                final String kind = item.optString("kind", "");
                if ("track".equals(kind)) {
                    final IosgramMusicTrack tr = parseTrack(item);
                    if (tr != null) page.tracks.add(tr);
                } else if ("playlist".equals(kind)) {
                    final IosgramMusicAlbum al = parsePlaylist(item);
                    if (al != null) page.albums.add(al);
                }
            }
        } catch (Exception e) {
            throw new IOException("SoundCloud search parse error", e);
        }
        return page;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(url)) return page;
        String target = url.trim();
        if (target.contains("on.soundcloud.com") || target.contains("snd.sc")) {
            target = IosgramMusicNet.resolveFinalRedirect(target, null, 7500);
        }
        final String raw = apiGet("/resolve?url=" + IosgramMusicNet.enc(target), token);
        if (TextUtils.isEmpty(raw)) return page;
        try {
            final JSONObject obj = new JSONObject(raw);
            final String kind = obj.optString("kind", "");
            if ("track".equals(kind)) {
                final IosgramMusicTrack tr = parseTrack(obj);
                if (tr != null) page.tracks.add(tr);
            } else if ("playlist".equals(kind) || "system-playlist".equals(kind)) {
                final IosgramMusicAlbum al = parsePlaylist(obj);
                if (al != null) {
                    if (al.tracks.isEmpty()) {
                        final IosgramMusicAlbum hydrated = fetchAlbum(al, token);
                        page.albums.add(hydrated);
                        page.tracks.addAll(hydrated.tracks);
                    } else {
                        page.albums.add(al);
                        page.tracks.addAll(al.tracks);
                    }
                }
            }
        } catch (Exception e) {
            throw new IOException("SoundCloud resolve error", e);
        }
        return page;
    }

    @Override
    public IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.albumId)) return stub;
        final String raw = apiGet("/playlists/" + IosgramMusicNet.enc(stub.albumId) + "?representation=full", token);
        if (TextUtils.isEmpty(raw)) return stub;
        try {
            final JSONObject obj = new JSONObject(raw);
            final IosgramMusicAlbum parsed = parsePlaylist(obj);
            if (parsed == null) return stub;
            final ArrayList<String> missingIds = new ArrayList<>();
            final JSONArray arr = obj.optJSONArray("tracks");
            if (arr != null) {
                for (int i = 0; i < arr.length() && missingIds.size() < 50; i++) {
                    final JSONObject ti = arr.optJSONObject(i);
                    if (ti != null && TextUtils.isEmpty(ti.optString("title")) && ti.optLong("id") != 0) {
                        missingIds.add(String.valueOf(ti.optLong("id")));
                    }
                }
            }
            if (!missingIds.isEmpty()) {
                final String idsParam = TextUtils.join(",", missingIds);
                final String tracksRaw = apiGet("/tracks?ids=" + IosgramMusicNet.enc(idsParam), token);
                if (!TextUtils.isEmpty(tracksRaw)) {
                    final JSONArray hydratedArr = new JSONArray(tracksRaw);
                    for (int i = 0; i < hydratedArr.length(); i++) {
                        final IosgramMusicTrack tr = parseTrack(hydratedArr.optJSONObject(i));
                        if (tr != null) {
                            if (TextUtils.isEmpty(tr.album)) tr.album = parsed.title;
                            parsed.tracks.add(tr);
                        }
                    }
                }
            }
            return parsed;
        } catch (Exception e) {
            return stub;
        }
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null || TextUtils.isEmpty(track.trackId)) {
            throw new IOException("Invalid SoundCloud track");
        }
        final String raw = apiGet("/tracks/" + IosgramMusicNet.enc(track.trackId), token);
        if (TextUtils.isEmpty(raw)) {
            throw new IOException("SoundCloud track lookup failed");
        }
        try {
            final JSONObject obj = new JSONObject(raw);
            final String trackAuth = obj.optString("track_authorization", "");
            final JSONObject media = obj.optJSONObject("media");
            final JSONArray transcodings = media != null ? media.optJSONArray("transcodings") : null;
            if (transcodings == null || transcodings.length() == 0) {
                final IosgramMusicStream fb = IosgramMusicProviders.resolveCrossProviderFallback(track, ID);
                if (fb != null) return fb;
                throw new IOException("SoundCloud track has no playable transcodings");
            }
            JSONObject chosen = null;
            boolean chosenHls = false;
            boolean onlySnipped = false;
            // Prefer non-snipped progressive (instant seek & offline cache), then non-snipped HLS
            for (int pass = 0; pass < 2 && chosen == null; pass++) {
                for (int i = 0; i < transcodings.length(); i++) {
                    final JSONObject tc = transcodings.optJSONObject(i);
                    if (tc == null || tc.optBoolean("snipped", false)) continue;
                    final JSONObject fmt = tc.optJSONObject("format");
                    final String proto = fmt != null ? fmt.optString("protocol", "") : "";
                    if (pass == 0 && "progressive".equalsIgnoreCase(proto)) {
                        chosen = tc;
                        chosenHls = false;
                        break;
                    } else if (pass == 1 && proto.toLowerCase(Locale.ROOT).contains("hls")) {
                        chosen = tc;
                        chosenHls = true;
                        break;
                    }
                }
            }
            if (chosen == null) {
                // Go+ 30s preview only: try resolving full track seamlessly on YouTube Music / Audius first
                final IosgramMusicStream fb = IosgramMusicProviders.resolveCrossProviderFallback(track, ID);
                if (fb != null) {
                    track.isPreview = false;
                    return fb;
                }
                onlySnipped = true;
                chosen = transcodings.optJSONObject(0);
                final JSONObject fmt = chosen != null ? chosen.optJSONObject("format") : null;
                chosenHls = fmt != null && fmt.optString("protocol", "").toLowerCase(Locale.ROOT).contains("hls");
            }
            final String tcUrl = chosen != null ? chosen.optString("url", "") : "";
            if (TextUtils.isEmpty(tcUrl)) {
                throw new IOException("SoundCloud transcoding URL missing");
            }
            String streamJson = fetchTranscodingUrl(tcUrl, trackAuth, token, false);
            if (TextUtils.isEmpty(streamJson) && !isCustomClientId(token)) {
                streamJson = fetchTranscodingUrl(tcUrl, trackAuth, token, true);
            }
            if (TextUtils.isEmpty(streamJson)) {
                throw new IOException("SoundCloud stream endpoint returned empty response");
            }
            final String finalUrl = new JSONObject(streamJson).optString("url", "");
            if (TextUtils.isEmpty(finalUrl)) {
                throw new IOException("SoundCloud final stream URL missing");
            }
            track.isPreview = onlySnipped;
            final JSONObject fmt = chosen.optJSONObject("format");
            final String mime = fmt != null ? fmt.optString("mime_type", chosenHls ? "application/x-mpegURL" : "audio/mpeg") : "audio/mpeg";
            final IosgramMusicStream stream = new IosgramMusicStream(finalUrl, mime, chosenHls || finalUrl.contains(".m3u8"), 12 * 60_000L);
            stream.headers.put("User-Agent", IosgramMusicNet.DEFAULT_UA);
            return stream;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("SoundCloud stream parse failed", e);
        }
    }

    private String fetchTranscodingUrl(String tcUrl, String trackAuth, String token, boolean forceRefreshCid) throws IOException {
        final String cid = getClientId(token, forceRefreshCid);
        final StringBuilder u = new StringBuilder(tcUrl);
        u.append(tcUrl.contains("?") ? "&" : "?").append("client_id=").append(IosgramMusicNet.enc(cid));
        if (!TextUtils.isEmpty(trackAuth)) {
            u.append("&track_authorization=").append(IosgramMusicNet.enc(trackAuth));
        }
        final IosgramMusicNet.Response r = IosgramMusicNet.getWithStatus(u.toString(), buildHeaders(token), 8000, 65536);
        return r.isSuccess() ? r.body : null;
    }

    private static IosgramMusicTrack parseTrack(JSONObject item) {
        if (item == null) return null;
        final long id = item.optLong("id", 0);
        String title = item.optString("title", "").trim();
        if (id == 0 || TextUtils.isEmpty(title)) return null;
        final JSONObject pubMeta = item.optJSONObject("publisher_metadata");
        String artist = pubMeta != null ? pubMeta.optString("artist", "").trim() : "";
        String album = pubMeta != null ? pubMeta.optString("album_title", "").trim() : "";
        final JSONObject user = item.optJSONObject("user");
        if (TextUtils.isEmpty(artist) && user != null) {
            artist = user.optString("username", "").trim();
        }
        if (pubMeta == null || TextUtils.isEmpty(pubMeta.optString("artist"))) {
            final int sep = title.indexOf(" - ");
            if (sep > 1 && sep + 3 < title.length()) {
                artist = title.substring(0, sep).trim();
                title = title.substring(sep + 3).trim();
            }
        }
        long durMs = item.optLong("full_duration", item.optLong("duration", 0));
        if (durMs <= 0) durMs = item.optLong("duration", 0);
        final int durSec = (int) Math.max(1L, Math.round(durMs / 1000.0));
        String art = item.optString("artwork_url", "");
        if (TextUtils.isEmpty(art) && user != null) {
            art = user.optString("avatar_url", "");
        }
        if (!TextUtils.isEmpty(art)) {
            art = art.replace("-large.", "-t500x500.");
        }
        final String permalink = item.optString("permalink_url", "");
        final IosgramMusicTrack tr = new IosgramMusicTrack(ID, String.valueOf(id), title, artist, album, durSec, art, permalink);
        tr.mimeType = "audio/mpeg";
        tr.isPreview = "SNIP".equalsIgnoreCase(item.optString("policy", ""));
        return tr;
    }

    private static IosgramMusicAlbum parsePlaylist(JSONObject obj) {
        if (obj == null) return null;
        final long id = obj.optLong("id", 0);
        final String title = obj.optString("title", "").trim();
        if (id == 0 || TextUtils.isEmpty(title)) return null;
        final JSONObject user = obj.optJSONObject("user");
        final String artist = user != null ? user.optString("username", "").trim() : "";
        String art = obj.optString("artwork_url", "");
        if (!TextUtils.isEmpty(art)) {
            art = art.replace("-large.", "-t500x500.");
        }
        String year = "";
        final String rel = obj.optString("release_date", obj.optString("created_at", ""));
        if (rel.length() >= 4) year = rel.substring(0, 4);
        final IosgramMusicAlbum al = new IosgramMusicAlbum(ID, String.valueOf(id), title, artist, year, art, obj.optString("permalink_url", ""));
        al.trackCount = obj.optInt("track_count", 0);
        final JSONArray tracks = obj.optJSONArray("tracks");
        if (tracks != null) {
            for (int i = 0; i < tracks.length(); i++) {
                final JSONObject ti = tracks.optJSONObject(i);
                if (ti != null && !TextUtils.isEmpty(ti.optString("title"))) {
                    final IosgramMusicTrack tr = parseTrack(ti);
                    if (tr != null) {
                        if (TextUtils.isEmpty(tr.album)) tr.album = title;
                        if (TextUtils.isEmpty(tr.coverUrl) && !TextUtils.isEmpty(al.coverUrl)) tr.coverUrl = al.coverUrl;
                        al.tracks.add(tr);
                    }
                }
            }
        }
        if (TextUtils.isEmpty(al.coverUrl) && !al.tracks.isEmpty()) {
            al.coverUrl = al.tracks.get(0).coverUrl;
        }
        return al;
    }
}
