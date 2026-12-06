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

/**
 * Native YouTube full-catalog provider ({@code www.youtube.com/youtubei/v1/*}).
 * Complements {@link YouTubeMusicProvider} by surfacing live concerts, covers, DJ sets, remixes,
 * game/anime OSTs, and podcasts not indexed in YT Music Songs, and handles standard
 * {@code youtube.com/watch}, {@code youtube.com/shorts}, {@code youtube.com/playlist},
 * {@code m.youtube.com}, and {@code youtu.be} links. Shares the 6-tier direct audio resolver
 * with {@link YouTubeMusicProvider}.
 */
public final class YouTubeProvider implements IosgramMusicProvider {

    public static final String ID = "youtube";
    private static final String WEB_CLIENT_VERSION = "2.20261102.01.00";
    // InnerTube filter: Videos only (sp=EgIQAQ%3D%3D)
    private static final String PARAMS_VIDEOS = "EgIQAQ%3D%3D";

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
            Capability.RESOLVE_URL,
            Capability.NO_AUTH_REQUIRED,
            Capability.OPTIONAL_AUTH,
            Capability.HIGH_BITRATE,
            Capability.HLS_STREAMS
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return russian
            ? "Работает без ключа. По желанию укажите Cookie (SAPISID=...) или URL своего сервера Piped / Invidious (https://...). Если пусто — используется ключ YouTube Music."
            : "Works without a token. Optionally supply a YouTube Cookie or custom Piped / Invidious URL (https://...). Falls back to the YouTube Music token if empty.";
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
        h.put("X-YouTube-Client-Name", "1");
        h.put("X-YouTube-Client-Version", WEB_CLIENT_VERSION);
        YouTubeMusicProvider.applyYouTubeAuthHeaders(h, token, "https://www.youtube.com");
        return h;
    }

    private static JSONObject webContext() throws Exception {
        final JSONObject client = new JSONObject();
        client.put("clientName", "WEB");
        client.put("clientVersion", WEB_CLIENT_VERSION);
        client.put("hl", "en");
        client.put("gl", "US");
        final JSONObject ctx = new JSONObject();
        ctx.put("client", client);
        return ctx;
    }

    @Override
    public SearchPage search(String query, int limit, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(query)) return page;
        final String tok = effectiveToken(token);
        final int max = Math.max(5, Math.min(25, limit));
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webContext());
            req.put("query", query);
            req.put("params", PARAMS_VIDEOS);
            final String raw = IosgramMusicNet.post(
                YouTubeMusicProvider.YT_API + "search?prettyPrint=false",
                "application/json", req.toString(), webHeaders(tok), 6500, 1_800_000);
            if (!TextUtils.isEmpty(raw)) {
                parseVideoRenderers(new JSONObject(raw), page.tracks, max);
            }
        } catch (Exception e) {
            if (page.tracks.isEmpty()) {
                YouTubeMusicProvider.tryPipedSearch(query, "videos", ID, tok, page.tracks, max);
            }
            if (page.tracks.isEmpty()) {
                throw new IOException("YouTube search failed", e);
            }
        }
        return page;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(url)) return page;
        final String tok = effectiveToken(token);
        final Matcher lm = YouTubeMusicProvider.LIST_ID_RE.matcher(url);
        final Matcher vm = YouTubeMusicProvider.VIDEO_ID_RE.matcher(url);
        if (lm.find() && !url.contains("watch?") && !url.contains("youtu.be/")) {
            final String listId = lm.group(1);
            final String browseId = listId.startsWith("VL") ? listId : ("VL" + listId);
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(ID, browseId, "YouTube Playlist", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, tok);
            if (full != null) {
                page.albums.add(full);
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
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webContext());
            req.put("browseId", stub.albumId);
            final String raw = IosgramMusicNet.post(
                YouTubeMusicProvider.YT_API + "browse?prettyPrint=false",
                "application/json", req.toString(), webHeaders(tok), 9000, 2_000_000);
            if (TextUtils.isEmpty(raw)) return stub;
            final JSONObject root = new JSONObject(raw);
            final ArrayList<JSONObject> headers = new ArrayList<>();
            YouTubeMusicProvider.findObjectsByKey(root, "playlistHeaderRenderer", headers);
            if (!headers.isEmpty()) {
                final JSONObject h = headers.get(0);
                final String t = textOf(h.optJSONObject("title"));
                if (!TextUtils.isEmpty(t)) stub.title = t;
                final String o = textOf(h.optJSONObject("ownerText"));
                if (!TextUtils.isEmpty(o)) stub.artist = o;
            }
            final ArrayList<JSONObject> items = new ArrayList<>();
            YouTubeMusicProvider.findObjectsByKey(root, "playlistVideoRenderer", items);
            stub.tracks.clear();
            int idx = 1;
            for (JSONObject r : items) {
                final String vid = r.optString("videoId", "");
                final String title = textOf(r.optJSONObject("title"));
                if (TextUtils.isEmpty(vid) || TextUtils.isEmpty(title)) continue;
                String author = textOf(r.optJSONObject("shortBylineText"));
                if (author.endsWith(" - Topic")) author = author.substring(0, author.length() - 8).trim();
                int dur = 0;
                try {
                    dur = Integer.parseInt(r.optString("lengthSeconds", "0"));
                } catch (NumberFormatException ignore) {
                }
                if (dur <= 0) dur = YouTubeMusicProvider.parseColonDuration(textOf(r.optJSONObject("lengthText")));
                final String thumb = YouTubeMusicProvider.bestThumbnail(r.optJSONObject("thumbnail"));
                final IosgramMusicTrack tr = new IosgramMusicTrack(
                    ID, vid, title, author, stub.title, dur > 0 ? dur : 180, thumb, "https://www.youtube.com/watch?v=" + vid);
                tr.trackNum = idx++;
                tr.mimeType = "audio/mp4";
                stub.tracks.add(tr);
                if (TextUtils.isEmpty(stub.coverUrl) && !TextUtils.isEmpty(thumb)) {
                    stub.coverUrl = thumb;
                }
            }
            stub.trackCount = stub.tracks.size();
        } catch (Exception ignore) {
        }
        return stub;
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null || TextUtils.isEmpty(track.trackId)) {
            throw new IOException("Invalid YouTube track");
        }
        return YouTubeMusicProvider.resolveYouTubeAudioStream(track.trackId, effectiveToken(token));
    }

    private static void parseVideoRenderers(JSONObject root, ArrayList<IosgramMusicTrack> out, int limit) {
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        YouTubeMusicProvider.findObjectsByKey(root, "videoRenderer", renderers);
        for (JSONObject r : renderers) {
            if (out.size() >= limit) break;
            final String vid = r.optString("videoId", "");
            final String rawTitle = textOf(r.optJSONObject("title"));
            if (TextUtils.isEmpty(vid) || TextUtils.isEmpty(rawTitle)) continue;
            // Skip live-only streams with no fixed duration
            final int dur = YouTubeMusicProvider.parseColonDuration(textOf(r.optJSONObject("lengthText")));
            if (dur <= 0) continue;
            String artist = textOf(r.optJSONObject("ownerText"));
            if (TextUtils.isEmpty(artist)) artist = textOf(r.optJSONObject("shortBylineText"));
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
                ID, vid, title, artist, null, dur, thumb, "https://www.youtube.com/watch?v=" + vid);
            tr.mimeType = "audio/mp4";
            out.add(tr);
        }
    }

    private static String textOf(JSONObject obj) {
        if (obj == null) return "";
        final String simple = obj.optString("simpleText", "");
        if (!TextUtils.isEmpty(simple)) return simple.trim();
        return YouTubeMusicProvider.joinRuns(YouTubeMusicProvider.optRuns(obj));
    }
}
