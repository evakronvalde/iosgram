package org.telegram.ui.iosgram.music;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Native Bandcamp direct-HTTPS provider. Searches Bandcamp's public catalog autocomplete/API and
 * resolves {@code *.bandcamp.com/track/*} and {@code *.bandcamp.com/album/*} pages by parsing the
 * official embedded {@code data-tralbum} JSON for full-length progressive MP3 streams
 * ({@code t4.bcbits.com}). Zero API key, zero account required.
 */
public final class BandcampProvider implements IosgramMusicProvider {

    public static final String ID = "bandcamp";
    private static final String AUTOCOMPLETE_API = "https://bandcamp.com/api/fuzzysearch/2/app_autocomplete";
    private static final Pattern TRALBUM_RE = Pattern.compile("data-tralbum=\"([^\"]+)\"");
    private static final Pattern OG_IMAGE_RE = Pattern.compile("<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "Bandcamp";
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
            Capability.NO_AUTH_REQUIRED
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return russian
            ? "Публичный каталог Bandcamp — авторизация и токен не требуются."
            : "Public Bandcamp catalog — no authorization or token required.";
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains(".bandcamp.com/track/") || lower.contains(".bandcamp.com/album/");
    }

    private static Map<String, String> webHeaders() {
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
        h.put("Accept", "text/html,application/json,*/*");
        return h;
    }

    @Override
    public SearchPage search(String query, int limit, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(query)) return page;
        final int max = Math.max(5, Math.min(20, limit));
        final String raw = IosgramMusicNet.get(
            AUTOCOMPLETE_API + "?q=" + IosgramMusicNet.enc(query) + "&param_with_locations=true",
            webHeaders(), 6000, 512_000);
        if (TextUtils.isEmpty(raw)) return page;
        try {
            final JSONObject root = new JSONObject(raw);
            final JSONObject auto = root.optJSONObject("auto");
            final JSONArray results = auto != null ? auto.optJSONArray("results") : root.optJSONArray("results");
            if (results == null) return page;
            for (int i = 0; i < results.length(); i++) {
                final JSONObject it = results.optJSONObject(i);
                if (it == null) continue;
                final String type = it.optString("type", "");
                final String itemUrl = it.optString("url", "").trim();
                final String name = it.optString("name", "").trim();
                if (TextUtils.isEmpty(itemUrl) || TextUtils.isEmpty(name)) continue;
                final String artist = it.optString("band_name", "").trim();
                final String album = it.optString("album_name", "").trim();
                String cover = it.optString("img", "").trim();
                final long artId = it.optLong("art_id", 0L);
                if (artId > 0L) {
                    cover = "https://f4.bcbits.com/img/a" + artId + "_10.jpg";
                }
                if ("t".equals(type) && page.tracks.size() < max) {
                    final IosgramMusicTrack tr = new IosgramMusicTrack(ID, itemUrl, name, artist, album, 180, cover, itemUrl);
                    tr.mimeType = "audio/mpeg";
                    page.tracks.add(tr);
                } else if ("a".equals(type) && page.albums.size() < 6) {
                    final IosgramMusicAlbum al = new IosgramMusicAlbum(ID, itemUrl, name, artist, "", cover, itemUrl);
                    page.albums.add(al);
                }
            }
        } catch (Exception e) {
            throw new IOException("Bandcamp search parse error", e);
        }
        return page;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        if (TextUtils.isEmpty(url)) return page;
        final String clean = url.trim();
        final IosgramMusicAlbum parsed = fetchTralbumPage(clean);
        if (parsed == null || parsed.tracks.isEmpty()) return page;
        if (clean.toLowerCase(Locale.ROOT).contains("/album/") || parsed.tracks.size() > 1) {
            page.albums.add(parsed);
        }
        page.tracks.addAll(parsed.tracks);
        return page;
    }

    @Override
    public IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.albumId)) return stub;
        final IosgramMusicAlbum parsed = fetchTralbumPage(stub.albumId);
        if (parsed == null) return stub;
        if (TextUtils.isEmpty(parsed.title)) parsed.title = stub.title;
        if (TextUtils.isEmpty(parsed.artist)) parsed.artist = stub.artist;
        if (TextUtils.isEmpty(parsed.coverUrl)) parsed.coverUrl = stub.coverUrl;
        return parsed;
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null || TextUtils.isEmpty(track.trackId)) {
            throw new IOException("Invalid Bandcamp track");
        }
        if (!TextUtils.isEmpty(track.streamHintUrl) && track.streamHintUrl.startsWith("https://")) {
            final IosgramMusicStream s = new IosgramMusicStream(track.streamHintUrl, "audio/mpeg", false, 20 * 60_000L);
            s.headers.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
            return s;
        }
        final String pageUrl = !TextUtils.isEmpty(track.webUrl) ? track.webUrl : track.trackId;
        final IosgramMusicAlbum parsed = fetchTralbumPage(pageUrl);
        if (parsed != null && !parsed.tracks.isEmpty()) {
            IosgramMusicTrack match = parsed.tracks.get(0);
            for (IosgramMusicTrack cand : parsed.tracks) {
                if (pageUrl.equals(cand.trackId) || (!TextUtils.isEmpty(track.title) && track.title.equalsIgnoreCase(cand.title))) {
                    match = cand;
                    break;
                }
            }
            if (!TextUtils.isEmpty(match.streamHintUrl)) {
                track.streamHintUrl = match.streamHintUrl;
                if (match.durationSec > 0) track.durationSec = match.durationSec;
                if (TextUtils.isEmpty(track.coverUrl)) track.coverUrl = match.coverUrl;
                final IosgramMusicStream s = new IosgramMusicStream(match.streamHintUrl, "audio/mpeg", false, 20 * 60_000L);
                s.headers.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
                return s;
            }
        }
        final IosgramMusicStream fb = IosgramMusicProviders.resolveCrossProviderFallback(track, ID);
        if (fb != null) return fb;
        throw new IOException("Bandcamp track is not publicly streamable");
    }

    private static IosgramMusicAlbum fetchTralbumPage(String pageUrl) throws IOException {
        if (TextUtils.isEmpty(pageUrl) || !pageUrl.startsWith("http")) return null;
        final String html = IosgramMusicNet.get(pageUrl, webHeaders(), 8000, 650_000);
        if (TextUtils.isEmpty(html)) return null;
        final Matcher m = TRALBUM_RE.matcher(html);
        if (!m.find()) return null;
        try {
            final String jsonStr = IosgramMusicNet.htmlUnescape(m.group(1));
            final JSONObject data = new JSONObject(jsonStr);
            final JSONObject current = data.optJSONObject("current");
            final String albumTitle = current != null ? current.optString("title", "").trim() : "";
            final String artist = data.optString("artist", "").trim();
            String cover = null;
            final long artId = data.optLong("art_id", 0L);
            if (artId > 0L) {
                cover = "https://f4.bcbits.com/img/a" + artId + "_10.jpg";
            } else {
                final Matcher im = OG_IMAGE_RE.matcher(html);
                if (im.find()) cover = IosgramMusicNet.htmlUnescape(im.group(1)).trim();
            }
            String baseOrigin = "";
            try {
                final java.net.URL u = new java.net.URL(pageUrl);
                baseOrigin = u.getProtocol() + "://" + u.getHost();
            } catch (Exception ignore) {
            }
            final IosgramMusicAlbum al = new IosgramMusicAlbum(ID, pageUrl, albumTitle, artist, "", cover, pageUrl);
            final JSONArray trackInfo = data.optJSONArray("trackinfo");
            if (trackInfo != null) {
                int num = 1;
                for (int i = 0; i < trackInfo.length(); i++) {
                    final JSONObject ti = trackInfo.optJSONObject(i);
                    if (ti == null) continue;
                    final String title = ti.optString("title", "").trim();
                    if (title.isEmpty()) continue;
                    final JSONObject file = ti.optJSONObject("file");
                    String mp3 = file != null ? file.optString("mp3-128", "").trim() : "";
                    if (mp3.isEmpty() && file != null) {
                        mp3 = file.optString("mp3-v0", "").trim();
                    }
                    if (mp3.startsWith("//")) mp3 = "https:" + mp3;
                    final String titleLink = ti.optString("title_link", "").trim();
                    final String itemUrl = !titleLink.isEmpty()
                        ? (titleLink.startsWith("http") ? titleLink : (baseOrigin + titleLink))
                        : (pageUrl + "#t" + num);
                    final int dur = (int) Math.max(1L, Math.round(ti.optDouble("duration", 180.0)));
                    final String trackArtist = ti.optString("artist", "").trim();
                    final IosgramMusicTrack tr = new IosgramMusicTrack(
                        ID, itemUrl, title,
                        !trackArtist.isEmpty() ? trackArtist : artist,
                        albumTitle, dur, cover, itemUrl);
                    tr.trackNum = ti.optInt("track_num", num);
                    tr.mimeType = "audio/mpeg";
                    if (!mp3.isEmpty()) {
                        tr.streamHintUrl = mp3;
                    }
                    al.tracks.add(tr);
                    num++;
                }
            }
            al.trackCount = al.tracks.size();
            return al;
        } catch (Exception e) {
            throw new IOException("Bandcamp page parse error", e);
        }
    }
}
