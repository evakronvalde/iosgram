package org.telegram.ui.iosgram.music;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.iosgram.IosgramConfig;

import java.io.IOException;
import java.net.URL;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Native Bandcamp direct-HTTPS provider. Searches Bandcamp's public autocomplete API with an
 * automatic HTML search page fallback, resolves {@code *.bandcamp.com/track/*}, {@code /album/*},
 * and artist {@code /music} discography pages, and extracts direct progressive MP3 streams.
 */
public final class BandcampProvider implements IosgramMusicProvider {

    public static final String ID = "bandcamp";
    private static final String AUTOCOMPLETE_API = "https://bandcamp.com/api/fuzzysearch/2/app_autocomplete";
    private static final String HTML_SEARCH_URL = "https://bandcamp.com/search?q=";
    private static final Pattern TRALBUM_RE = Pattern.compile("data-tralbum=\"([^\"]+)\"");
    private static final Pattern OG_IMAGE_RE = Pattern.compile("<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern OG_TITLE_RE = Pattern.compile("<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern OG_DESC_RE = Pattern.compile("<meta[^>]+property=[\"']og:description[\"'][^>]+content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern SEARCH_RESULT_RE = Pattern.compile(
        "<li[^>]+class=[\"'][^\"']*searchresult\\s+(track|album|band)[^\"']*[\"'][^>]*>(.*?)</li>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern HEADING_LINK_RE = Pattern.compile(
        "<div[^>]+class=[\"'][^\"']*heading[^\"']*[\"'][^>]*>\\s*<a[^>]+href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern SUBHEAD_RE = Pattern.compile(
        "<div[^>]+class=[\"'][^\"']*subhead[^\"']*[\"'][^>]*>(.*?)</div>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern IMG_SRC_RE = Pattern.compile(
        "<img[^>]+(?:data-original|src)=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern GRID_ITEM_RE = Pattern.compile(
        "<li[^>]+class=[\"'][^\"']*music-grid-item[^\"']*[\"'][^>]*>(.*?)</li>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern HREF_RE = Pattern.compile("href=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE_P_RE = Pattern.compile(
        "<p[^>]+class=[\"'][^\"']*title[^\"']*[\"'][^>]*>(.*?)</p>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TAG_RE = Pattern.compile("<[^>]+>");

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
            Capability.SEARCH_ARTISTS,
            Capability.RESOLVE_URL,
            Capability.NO_AUTH_REQUIRED
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return IosgramConfig.t(
            "Публичный каталог Bandcamp — авторизация и токен не требуются.",
            "Public Bandcamp catalog — no authorization or token required.");
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains(".bandcamp.com/track/")
            || lower.contains(".bandcamp.com/album/")
            || lower.matches("^https?://[a-z0-9-]+\\.bandcamp\\.com(?:/music)?/?$");
    }

    private static Map<String, String> webHeaders() {
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
        h.put("Accept", "text/html,application/json,*/*");
        h.put("Accept-Language", "en-US,en;q=0.9,ru;q=0.8");
        h.put("Referer", "https://bandcamp.com/");
        return h;
    }

    private static String stripHtml(String s) {
        if (TextUtils.isEmpty(s)) return "";
        return IosgramMusicNet.htmlUnescape(TAG_RE.matcher(s).replaceAll(" ")).replaceAll("\\s+", " ").trim();
    }

    private static String cleanBandcampUrl(String url) {
        if (TextUtils.isEmpty(url)) return "";
        final int q = url.indexOf('?');
        return (q > 0 ? url.substring(0, q) : url).trim();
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
        if (TextUtils.isEmpty(query) || !TextUtils.isEmpty(cursor)) return page;
        final int max = Math.max(5, Math.min(25, limit));

        Exception firstErr = null;
        int firstHttp = 0;

        // Tier 1: fast public autocomplete JSON API
        try {
            final IosgramMusicNet.Response resp = IosgramMusicNet.getWithStatus(
                AUTOCOMPLETE_API + "?q=" + IosgramMusicNet.enc(query) + "&param_with_locations=true",
                webHeaders(), 6500, 512_000);
            firstHttp = resp.code;
            if (resp.isSuccess() && !TextUtils.isEmpty(resp.body)) {
                final JSONObject root = new JSONObject(resp.body);
                final JSONObject auto = root.optJSONObject("auto");
                final JSONArray results = auto != null ? auto.optJSONArray("results") : root.optJSONArray("results");
                if (results != null) {
                    for (int i = 0; i < results.length(); i++) {
                        final JSONObject it = results.optJSONObject(i);
                        if (it == null) continue;
                        final String type = it.optString("type", "");
                        final String itemUrl = cleanBandcampUrl(it.optString("url", ""));
                        final String name = it.optString("name", "").trim();
                        if (TextUtils.isEmpty(itemUrl) || TextUtils.isEmpty(name)) continue;
                        final String artist = it.optString("band_name", "").trim();
                        final String album = it.optString("album_name", "").trim();
                        String cover = it.optString("img", "").trim();
                        final long artId = it.optLong("art_id", 0L);
                        if (artId > 0L) {
                            cover = "https://f4.bcbits.com/img/a" + artId + "_10.jpg";
                        }
                        if ("t".equals(type) && (page.category == SearchCategory.ALL || page.category == SearchCategory.TRACKS) && page.tracks.size() < max) {
                            final IosgramMusicTrack tr = new IosgramMusicTrack(ID, itemUrl, name, artist, album, 0, cover, itemUrl);
                            tr.mimeType = "audio/mpeg";
                            page.tracks.add(tr);
                        } else if ("a".equals(type) && (page.category == SearchCategory.ALL || page.category == SearchCategory.ALBUMS) && page.albums.size() < max) {
                            final IosgramMusicAlbum al = new IosgramMusicAlbum(ID, itemUrl, IosgramMusicAlbum.Kind.ALBUM, name, artist, "", cover, itemUrl);
                            page.albums.add(al);
                        } else if ("b".equals(type) && (page.category == SearchCategory.ALL || page.category == SearchCategory.ARTISTS) && page.artists.size() < max) {
                            final String loc = it.optString("location", "").trim();
                            final String genre = it.optString("genre_name", "").trim();
                            final String sub = !genre.isEmpty() && !loc.isEmpty() ? (genre + ", " + loc) : (!genre.isEmpty() ? genre : loc);
                            page.artists.add(new IosgramMusicArtist(ID, itemUrl, name, sub, cover, itemUrl));
                        }
                    }
                }
            }
        } catch (Exception e) {
            firstErr = e;
            final ProviderException pe = IosgramMusicNet.classifyError(e, displayName());
            if (pe.kind == ErrorKind.PROXY_BLOCKED || pe.kind == ErrorKind.OFFLINE) {
                throw pe;
            }
        }

        if (!page.isEmpty()) return page;

        // Tier 2: HTML search page fallback (works when fuzzysearch autocomplete returns 403/429/empty)
        try {
            IosgramMusicNet.checkNotCancelled();
            String typeParam = "";
            if (page.category == SearchCategory.TRACKS) typeParam = "&item_type=t";
            else if (page.category == SearchCategory.ALBUMS) typeParam = "&item_type=a";
            else if (page.category == SearchCategory.ARTISTS) typeParam = "&item_type=b";
            final IosgramMusicNet.Response htmlResp = IosgramMusicNet.getWithStatus(
                HTML_SEARCH_URL + IosgramMusicNet.enc(query) + typeParam,
                webHeaders(), 8000, 750_000);
            if (htmlResp.isSuccess() && !TextUtils.isEmpty(htmlResp.body)) {
                parseHtmlSearch(htmlResp.body, page, max);
                if (!page.isEmpty()) return page;
            } else if (firstHttp == 0) {
                firstHttp = htmlResp.code;
            }
        } catch (IOException ioe) {
            if (firstErr == null) firstErr = ioe;
        }

        if (firstErr != null) {
            throw IosgramMusicNet.classifyError(firstErr, displayName());
        }
        if (firstHttp != 0 && (firstHttp < 200 || firstHttp >= 300)) {
            throw IosgramMusicNet.httpError(firstHttp, displayName(), false);
        }
        return page;
    }

    private static void parseHtmlSearch(String html, SearchPage page, int max) {
        final Matcher rm = SEARCH_RESULT_RE.matcher(html);
        while (rm.find()) {
            final String kind = rm.group(1).toLowerCase(Locale.ROOT);
            final String block = rm.group(2);
            final Matcher hm = HEADING_LINK_RE.matcher(block);
            if (!hm.find()) continue;
            final String itemUrl = cleanBandcampUrl(IosgramMusicNet.htmlUnescape(hm.group(1)));
            final String title = stripHtml(hm.group(2));
            if (TextUtils.isEmpty(itemUrl) || TextUtils.isEmpty(title)) continue;
            String sub = "";
            final Matcher sm = SUBHEAD_RE.matcher(block);
            if (sm.find()) {
                sub = stripHtml(sm.group(1));
                if (sub.regionMatches(true, 0, "by ", 0, 3)) {
                    sub = sub.substring(3).trim();
                } else {
                    final int byIdx = sub.toLowerCase(Locale.ROOT).lastIndexOf(" by ");
                    if (byIdx >= 0) sub = sub.substring(byIdx + 4).trim();
                }
            }
            String cover = "";
            final Matcher im = IMG_SRC_RE.matcher(block);
            if (im.find()) {
                cover = IosgramMusicNet.htmlUnescape(im.group(1)).trim();
                if (cover.contains("blank.gif")) cover = "";
                if (cover.endsWith("_7.jpg") || cover.endsWith("_9.jpg")) {
                    cover = cover.substring(0, cover.length() - 6) + "_10.jpg";
                }
            }
            if ("track".equals(kind) && (page.category == SearchCategory.ALL || page.category == SearchCategory.TRACKS) && page.tracks.size() < max) {
                final IosgramMusicTrack tr = new IosgramMusicTrack(ID, itemUrl, title, sub, "", 0, cover, itemUrl);
                tr.mimeType = "audio/mpeg";
                page.tracks.add(tr);
            } else if ("album".equals(kind) && (page.category == SearchCategory.ALL || page.category == SearchCategory.ALBUMS) && page.albums.size() < max) {
                page.albums.add(new IosgramMusicAlbum(ID, itemUrl, IosgramMusicAlbum.Kind.ALBUM, title, sub, "", cover, itemUrl));
            } else if ("band".equals(kind) && (page.category == SearchCategory.ALL || page.category == SearchCategory.ARTISTS) && page.artists.size() < max) {
                page.artists.add(new IosgramMusicArtist(ID, itemUrl, title, sub, cover, itemUrl));
            }
        }
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        page.providerId = ID;
        if (TextUtils.isEmpty(url)) return page;
        final String clean = cleanBandcampUrl(url);
        final String lower = clean.toLowerCase(Locale.ROOT);
        if (!lower.contains("/track/") && !lower.contains("/album/")) {
            final IosgramMusicArtist ar = fetchArtist(new IosgramMusicArtist(ID, clean, "", "", "", clean), token);
            if (ar != null && (!ar.albums.isEmpty() || !ar.topTracks.isEmpty())) {
                page.artists.add(ar);
                page.albums.addAll(ar.albums);
                page.tracks.addAll(ar.topTracks);
            }
            return page;
        }
        final IosgramMusicAlbum parsed = fetchTralbumPage(clean);
        if (parsed == null || parsed.tracks.isEmpty()) return page;
        if (lower.contains("/album/") || parsed.tracks.size() > 1) {
            page.albums.add(parsed);
        }
        page.tracks.addAll(parsed.tracks);
        return page;
    }

    @Override
    public IosgramMusicArtist fetchArtist(IosgramMusicArtist stub, String token) throws IOException {
        if (stub == null) return null;
        final String rawUrl = !TextUtils.isEmpty(stub.webUrl) ? stub.webUrl : stub.artistId;
        if (TextUtils.isEmpty(rawUrl) || !rawUrl.startsWith("http")) return stub;
        final String base;
        try {
            final URL u = new URL(rawUrl);
            base = u.getProtocol() + "://" + u.getHost();
        } catch (Exception e) {
            return stub;
        }
        final String musicUrl = base + "/music";
        final IosgramMusicNet.Response resp;
        try {
            resp = IosgramMusicNet.getWithStatus(musicUrl, webHeaders(), 8500, 750_000);
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        }
        if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
            throw IosgramMusicNet.httpError(resp.code, displayName(), false);
        }
        final String html = resp.body;
        final IosgramMusicArtist out = new IosgramMusicArtist(
            ID, base,
            !TextUtils.isEmpty(stub.name) ? stub.name : "",
            !TextUtils.isEmpty(stub.subtitle) ? stub.subtitle : "",
            stub.avatarUrl,
            base);

        if (TextUtils.isEmpty(out.name)) {
            final Matcher tm = OG_TITLE_RE.matcher(html);
            if (tm.find()) {
                String t = IosgramMusicNet.htmlUnescape(tm.group(1)).trim();
                if (t.startsWith("Music | ")) t = t.substring(8).trim();
                out.name = t;
            }
        }
        if (TextUtils.isEmpty(out.avatarUrl)) {
            final Matcher im = OG_IMAGE_RE.matcher(html);
            if (im.find()) out.avatarUrl = IosgramMusicNet.htmlUnescape(im.group(1)).trim();
        }
        if (TextUtils.isEmpty(out.subtitle)) {
            final Matcher dm = OG_DESC_RE.matcher(html);
            if (dm.find()) {
                final String d = IosgramMusicNet.htmlUnescape(dm.group(1)).trim();
                if (d.length() <= 140) out.subtitle = d;
            }
        }

        final HashSet<String> seen = new HashSet<>();
        final Matcher gm = GRID_ITEM_RE.matcher(html);
        while (gm.find() && (out.albums.size() + out.topTracks.size()) < 40) {
            final String item = gm.group(1);
            final Matcher hm = HREF_RE.matcher(item);
            if (!hm.find()) continue;
            String href = IosgramMusicNet.htmlUnescape(hm.group(1)).trim();
            if (href.startsWith("/")) href = base + href;
            href = cleanBandcampUrl(href);
            if (!href.startsWith("http") || !seen.add(href)) continue;
            String title = "";
            final Matcher pm = TITLE_P_RE.matcher(item);
            if (pm.find()) title = stripHtml(pm.group(1));
            if (TextUtils.isEmpty(title)) continue;
            String cover = "";
            final Matcher cm = IMG_SRC_RE.matcher(item);
            if (cm.find()) {
                cover = IosgramMusicNet.htmlUnescape(cm.group(1)).trim();
                if (cover.contains("0.gif") || cover.contains("blank.gif")) cover = "";
                if (cover.endsWith("_2.jpg")) cover = cover.substring(0, cover.length() - 6) + "_10.jpg";
            }
            if (href.contains("/track/")) {
                final IosgramMusicTrack tr = new IosgramMusicTrack(ID, href, title, out.name, "", 0, cover, href);
                tr.mimeType = "audio/mpeg";
                out.topTracks.add(tr);
            } else if (href.contains("/album/")) {
                out.albums.add(new IosgramMusicAlbum(ID, href, IosgramMusicAlbum.Kind.ALBUM, title, out.name, "", cover, href));
            }
        }
        return out;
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
            throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
                IosgramConfig.t("Некорректный трек Bandcamp", "Invalid Bandcamp track"));
        }
        if (!TextUtils.isEmpty(track.streamHintUrl) && track.streamHintUrl.startsWith("https://")) {
            final IosgramMusicStream s = new IosgramMusicStream(track.streamHintUrl, "audio/mpeg", false, 20 * 60_000L, false, 128, track.durationSec);
            s.resolvedFromProviderId = ID;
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
                track.isPreview = false;
                track.resolvedFromProviderId = ID;
                final IosgramMusicStream s = new IosgramMusicStream(match.streamHintUrl, "audio/mpeg", false, 20 * 60_000L, false, 128, match.durationSec);
                s.resolvedFromProviderId = ID;
                s.headers.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
                return s;
            }
        }
        if (IosgramMusicProviders.allowCrossProviderFallback()) {
            final IosgramMusicStream fb = IosgramMusicProviders.resolveCrossProviderFallback(track, ID);
            if (fb != null) return fb;
        }
        throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
            IosgramConfig.t("Этот трек Bandcamp недоступен для бесплатного прослушивания",
                "Bandcamp track is not publicly streamable"));
    }

    private IosgramMusicAlbum fetchTralbumPage(String pageUrl) throws IOException {
        if (TextUtils.isEmpty(pageUrl) || !pageUrl.startsWith("http")) return null;
        final IosgramMusicNet.Response resp;
        try {
            resp = IosgramMusicNet.getWithStatus(pageUrl, webHeaders(), 8500, 750_000);
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        }
        if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
            throw IosgramMusicNet.httpError(resp.code, displayName(), false);
        }
        final String html = resp.body;
        final Matcher m = TRALBUM_RE.matcher(html);
        if (!m.find()) return null;
        try {
            final String jsonStr = IosgramMusicNet.htmlUnescape(m.group(1));
            final JSONObject data = new JSONObject(jsonStr);
            final JSONObject current = data.optJSONObject("current");
            final String albumTitle = current != null ? current.optString("title", "").trim() : "";
            final String artist = data.optString("artist", "").trim();
            String year = "";
            if (current != null) {
                final String rd = current.optString("release_date", "");
                final Matcher ym = Pattern.compile("\\b(19|20)\\d{2}\\b").matcher(rd);
                if (ym.find()) year = ym.group();
            }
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
                final URL u = new URL(pageUrl);
                baseOrigin = u.getProtocol() + "://" + u.getHost();
            } catch (Exception ignore) {
            }
            final IosgramMusicAlbum al = new IosgramMusicAlbum(ID, pageUrl, IosgramMusicAlbum.Kind.ALBUM, albumTitle, artist, year, cover, pageUrl);
            if (current != null) {
                al.description = current.optString("about", "").trim();
            }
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
                    if (mp3.isEmpty() && file != null) mp3 = file.optString("mp3-v0", "").trim();
                    if (mp3.startsWith("//")) mp3 = "https:" + mp3;
                    final String titleLink = ti.optString("title_link", "").trim();
                    final String itemUrl = !titleLink.isEmpty()
                        ? (titleLink.startsWith("http") ? titleLink : (baseOrigin + titleLink))
                        : (pageUrl + "#t" + num);
                    final int dur = (int) Math.max(0L, Math.round(ti.optDouble("duration", 0.0)));
                    final String trackArtist = ti.optString("artist", "").trim();
                    final IosgramMusicTrack tr = new IosgramMusicTrack(
                        ID, itemUrl, title,
                        !trackArtist.isEmpty() ? trackArtist : artist,
                        albumTitle, dur, cover, itemUrl);
                    tr.trackNum = ti.optInt("track_num", num);
                    tr.mimeType = "audio/mpeg";
                    if (!mp3.isEmpty()) tr.streamHintUrl = mp3;
                    al.tracks.add(tr);
                    num++;
                }
            }
            al.trackCount = al.tracks.size();
            return al;
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("Bandcamp: ошибка разбора страницы", "Bandcamp page parse error"), e);
        }
    }
}
