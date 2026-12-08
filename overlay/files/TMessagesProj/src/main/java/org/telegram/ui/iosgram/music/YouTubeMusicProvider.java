package org.telegram.ui.iosgram.music;

import android.os.SystemClock;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.iosgram.IosgramConfig;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Native YouTube Music InnerTube HTTP provider ({@code music.youtube.com/youtubei/v1/*}).
 * <ul>
 *   <li>Full typed catalog search: {@code ALL} (single unfiltered request returning top result,
 *       songs, albums, playlists &amp; artists), {@code TRACKS}, {@code ALBUMS}, {@code PLAYLISTS}
 *       (community &amp; featured), and {@code ARTISTS} — using unescaped Base64 protobuf tokens.</li>
 *   <li>Continuation pagination on search and playlist tracklists.</li>
 *   <li>Interactive album ({@code MPREb_*}), playlist ({@code VL*}), and artist ({@code UC*}) browse pages.</li>
 *   <li>Multi-tier direct audio resolver ({@code ANDROID_VR} → {@code IOS} → {@code ANDROID_MUSIC}
 *       → {@code ANDROID} → {@code TVHTML5_SIMPLY_EMBEDDED_PLAYER} → custom/public Piped &amp; Invidious)
 *       reporting accurate bitrate, real duration, and playability errors.</li>
 * </ul>
 */
public final class YouTubeMusicProvider implements IosgramMusicProvider {

    public static final String ID = "ytmusic";
    static final String YTM_API = "https://music.youtube.com/youtubei/v1/";
    static final String YTM_ALT_API = "https://youtubei.googleapis.com/youtubei/v1/";
    static final String YT_API = "https://www.youtube.com/youtubei/v1/";

    private static final String WEB_REMIX_VERSION = "1.20260707.12.00";
    // Raw Base64 protobuf search filter tokens (never URL-encoded %3D inside JSON body)
    private static final String PARAMS_SONGS = "EgWKAQIIAWoMEA4QChADEAQQCRAF";
    private static final String PARAMS_ALBUMS = "EgWKAQIYAWoMEA4QChADEAQQCRAF";
    private static final String PARAMS_ARTISTS = "EgWKAQIgAWoMEA4QChADEAQQCRAF";
    private static final String PARAMS_PLAYLISTS_COMMUNITY = "EgeKAQQoAEABagwQDhAKEAMQBBAJEAU=";
    private static final String PARAMS_PLAYLISTS_FEATURED = "EgeKAQQoADgBagwQDhAKEAMQBBAJEAU=";

    // JS-less PO-token-free clients first (yt-dlp #17461/#17866: ANDROID_VR requires GVS PO token since 2026-08)
    static final String VISIONOS_VERSION = "1.02";
    static final String VISIONOS_UA = "com.google.ios.youtube/1.02 (RealityDevice17,1; U; CPU OS 26_5 like Mac OS X;)";
    static final String IOS_PRODUCER_VERSION = "0.147.945";
    static final String IOS_PRODUCER_UA = "com.google.ios.youtube.producer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";
    static final String ANDROID_VR_VERSION = "1.65.10";
    static final String ANDROID_VR_UA = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
    static final String IOS_VERSION = "21.26.4";
    static final String IOS_UA = "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_5 like Mac OS X;)";
    static final String ANDROID_MUSIC_VERSION = "8.40.51";
    static final String ANDROID_MUSIC_UA = "com.google.android.apps.youtube.music/8.40.51 (Linux; U; Android 16; en_US; SM-A556E Build/BP2A.250605.031) gzip";
    static final String ANDROID_VERSION = "21.26.364";
    static final String ANDROID_UA = "com.google.android.youtube/21.26.364 (Linux; U; Android 11; en_US; Pixel 5 Build/RQ3A.211001.001) gzip";
    static final String TV_EMBED_UA = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version";

    static final Pattern VIDEO_ID_RE = Pattern.compile("(?:v=|youtu\\.be/|shorts/|embed/|live/)([a-zA-Z0-9_-]{11})");
    static final Pattern LIST_ID_RE = Pattern.compile("[?&]list=([a-zA-Z0-9_-]+)");
    private static final Pattern BROWSE_ID_RE = Pattern.compile("music\\.youtube\\.com/browse/(MPREb_[a-zA-Z0-9_-]+|VL[a-zA-Z0-9_-]+|UC[a-zA-Z0-9_-]+)");
    private static final Pattern CHANNEL_URL_RE = Pattern.compile("music\\.youtube\\.com/channel/(UC[a-zA-Z0-9_-]+)");
    private static final Pattern SAPISID_RE = Pattern.compile("(?:^|;\\s*)(?:__Secure-3PAPISID|SAPISID)=([^;\\s]+)");

    static final String[] PIPED_INSTANCES = {
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.adminforge.de",
        "https://api.piped.private.coffee",
        "https://pipedapi.leptons.xyz"
    };

    static final String[] INVIDIOUS_INSTANCES = {
        "https://inv.nadeko.net",
        "https://invidious.nerdvpn.de",
        "https://yewtu.be"
    };

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "YouTube Music";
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
            Capability.OPTIONAL_AUTH,
            Capability.HIGH_BITRATE,
            Capability.HLS_STREAMS
        );
    }

    @Override
    public String tokenHint(boolean russian) {
        return IosgramConfig.t(
            "Работает без ключа. По желанию укажите Cookie (SAPISID=...) или URL своего сервера Piped / Invidious (https://...).",
            "Works without a token. Optionally supply a YouTube Cookie (SAPISID=...) or custom Piped / Invidious URL (https://...).");
    }

    @Override
    public boolean canResolveUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        return url.toLowerCase(Locale.ROOT).contains("music.youtube.com/");
    }

    static void applyYouTubeAuthHeaders(Map<String, String> headers, String token, String origin) {
        if (TextUtils.isEmpty(token)) return;
        final String t = token.trim();
        if (t.startsWith("http://") || t.startsWith("https://")) return;
        if (t.startsWith("Bearer ") || t.startsWith("SAPISIDHASH ")) {
            headers.put("Authorization", t);
            return;
        }
        headers.put("Cookie", t);
        final Matcher m = SAPISID_RE.matcher(t);
        if (m.find()) {
            final String sapisid = m.group(1);
            final long ts = System.currentTimeMillis() / 1000L;
            final String hash = IosgramMusicNet.sha1Hex(ts + " " + sapisid + " " + origin);
            if (!TextUtils.isEmpty(hash)) {
                headers.put("Authorization", "SAPISIDHASH " + ts + "_" + hash);
                headers.put("X-Origin", origin);
            }
        }
    }

    private static Map<String, String> webRemixHeaders(String token) {
        final Map<String, String> h = new HashMap<>();
        h.put("User-Agent", IosgramMusicNet.DESKTOP_UA);
        h.put("Origin", "https://music.youtube.com");
        h.put("Referer", "https://music.youtube.com/");
        h.put("Accept-Language", "en-US,en;q=0.9,ru;q=0.8");
        h.put("X-YouTube-Client-Name", "67");
        h.put("X-YouTube-Client-Version", WEB_REMIX_VERSION);
        applyYouTubeAuthHeaders(h, token, "https://music.youtube.com");
        return h;
    }

    private static JSONObject webRemixContext() throws Exception {
        final JSONObject client = new JSONObject();
        client.put("clientName", "WEB_REMIX");
        client.put("clientVersion", WEB_REMIX_VERSION);
        client.put("hl", "en");
        client.put("gl", "US");
        final JSONObject ctx = new JSONObject();
        ctx.put("client", client);
        return ctx;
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
        final int max = Math.max(5, Math.min(40, limit));

        Throwable lastError = null;
        int lastHttp = 0;

        for (String apiBase : new String[]{YTM_API, YTM_ALT_API}) {
            try {
                final JSONObject req = new JSONObject();
                req.put("context", webRemixContext());
                String endpoint = apiBase + "search?prettyPrint=false";
                if (!TextUtils.isEmpty(cursor)) {
                    req.put("continuation", cursor);
                    endpoint += "&ctoken=" + IosgramMusicNet.enc(cursor) + "&continuation=" + IosgramMusicNet.enc(cursor);
                } else {
                    req.put("query", query);
                    switch (page.category) {
                        case TRACKS: req.put("params", PARAMS_SONGS); break;
                        case ALBUMS: req.put("params", PARAMS_ALBUMS); break;
                        case PLAYLISTS: req.put("params", PARAMS_PLAYLISTS_COMMUNITY); break;
                        case ARTISTS: req.put("params", PARAMS_ARTISTS); break;
                        case ALL:
                        default:
                            // Unfiltered search returns Top Result + Songs + Albums + Playlists + Artists in 1 request
                            break;
                    }
                }
                final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                    endpoint, "application/json", req.toString(), webRemixHeaders(token), 6500, 2_200_000);
                lastHttp = resp.code;
                if (resp.isSuccess() && !TextUtils.isEmpty(resp.body)) {
                    final JSONObject root = new JSONObject(resp.body);
                    if (page.category == SearchCategory.ALL) {
                        parseUnfilteredAll(root, page, max);
                        // Supplement with dedicated songs call if unfiltered shelf had fewer than 5 tracks
                        if (page.tracks.size() < 5 && TextUtils.isEmpty(cursor)) {
                            try {
                                final JSONObject sReq = new JSONObject();
                                sReq.put("context", webRemixContext());
                                sReq.put("query", query);
                                sReq.put("params", PARAMS_SONGS);
                                final IosgramMusicNet.Response sResp = IosgramMusicNet.postWithStatus(
                                    apiBase + "search?prettyPrint=false", "application/json", sReq.toString(),
                                    webRemixHeaders(token), 4500, 1_500_000);
                                if (sResp.isSuccess() && !TextUtils.isEmpty(sResp.body)) {
                                    parseWebRemixSongs(new JSONObject(sResp.body), page.tracks, max);
                                }
                            } catch (Exception ignore) {
                            }
                        }
                    } else if (page.category == SearchCategory.TRACKS) {
                        parseWebRemixSongs(root, page.tracks, max);
                    } else if (page.category == SearchCategory.ALBUMS) {
                        parseWebRemixAlbums(root, page.albums, max);
                    } else if (page.category == SearchCategory.PLAYLISTS) {
                        parseWebRemixPlaylists(root, page.playlists, max);
                        if (page.playlists.size() < 6 && TextUtils.isEmpty(cursor)) {
                            try {
                                final JSONObject fReq = new JSONObject();
                                fReq.put("context", webRemixContext());
                                fReq.put("query", query);
                                fReq.put("params", PARAMS_PLAYLISTS_FEATURED);
                                final IosgramMusicNet.Response fResp = IosgramMusicNet.postWithStatus(
                                    apiBase + "search?prettyPrint=false", "application/json", fReq.toString(),
                                    webRemixHeaders(token), 4000, 1_200_000);
                                if (fResp.isSuccess() && !TextUtils.isEmpty(fResp.body)) {
                                    parseWebRemixPlaylists(new JSONObject(fResp.body), page.playlists, max);
                                }
                            } catch (Exception ignore) {
                            }
                        }
                    } else if (page.category == SearchCategory.ARTISTS) {
                        parseWebRemixArtists(root, page.artists, max);
                    }

                    final String next = YouTubeProvider.extractContinuation(root);
                    if (!TextUtils.isEmpty(next) && !page.isEmpty() && page.category != SearchCategory.ALL) {
                        page.nextCursor = next;
                        page.hasMore = true;
                    }
                    if (!page.isEmpty()) return page;
                }
            } catch (Exception e) {
                lastError = e;
                final ProviderException pe = IosgramMusicNet.classifyError(e, displayName());
                if (pe.kind == ErrorKind.OFFLINE) {
                    throw pe;
                }
            }
        }

        // Bounded Piped / Invidious fallback on non-2xx, empty response, or error (first page only)
        if (TextUtils.isEmpty(cursor)) {
            if (page.category == SearchCategory.ALL) {
                tryPipedSearch(query, "music_songs", ID, token, page.tracks, page.playlists, max, 5500L);
                tryPipedCatalogExtras(query, token, page.albums, page.artists, Math.min(10, max), 4500L);
            } else if (page.category == SearchCategory.TRACKS) {
                tryPipedSearch(query, "music_songs", ID, token, page.tracks, null, max, 7500L);
            } else if (page.category == SearchCategory.PLAYLISTS) {
                tryPipedSearch(query, "music_playlists", ID, token, null, page.playlists, max, 7500L);
            } else if (page.category == SearchCategory.ALBUMS) {
                tryPipedCatalogExtras(query, token, page.albums, null, max, 7500L);
            } else if (page.category == SearchCategory.ARTISTS) {
                tryPipedCatalogExtras(query, token, null, page.artists, max, 7500L);
            }
            if (!page.isEmpty()) return page;
        }

        if (lastError != null) {
            throw IosgramMusicNet.classifyError(lastError, displayName());
        }
        if (lastHttp != 0 && (lastHttp < 200 || lastHttp >= 300)) {
            throw IosgramMusicNet.httpError(lastHttp, displayName(), !TextUtils.isEmpty(token));
        }
        return page;
    }

    @Override
    public SearchPage resolveUrl(String url, String token) throws IOException {
        final SearchPage page = new SearchPage();
        page.providerId = ID;
        if (TextUtils.isEmpty(url)) return page;
        final Matcher cm = CHANNEL_URL_RE.matcher(url);
        if (cm.find()) {
            final IosgramMusicArtist stub = new IosgramMusicArtist(ID, cm.group(1), "", "", null, url);
            final IosgramMusicArtist full = fetchArtist(stub, token);
            page.artists.add(full);
            page.tracks.addAll(full.topTracks);
            page.albums.addAll(full.albums);
            return page;
        }
        final Matcher bm = BROWSE_ID_RE.matcher(url);
        if (bm.find()) {
            final String browseId = bm.group(1);
            if (browseId.startsWith("UC")) {
                final IosgramMusicArtist stub = new IosgramMusicArtist(ID, browseId, "", "", null, url);
                final IosgramMusicArtist full = fetchArtist(stub, token);
                page.artists.add(full);
                page.tracks.addAll(full.topTracks);
                page.albums.addAll(full.albums);
                return page;
            }
            final boolean isPl = browseId.startsWith("VL");
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(
                ID, browseId,
                isPl ? IosgramMusicAlbum.Kind.PLAYLIST : IosgramMusicAlbum.Kind.ALBUM,
                isPl ? "YouTube Music Playlist" : "YouTube Music Album", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null) {
                if (full.isPlaylist()) page.playlists.add(full);
                else page.albums.add(full);
                page.tracks.addAll(full.tracks);
            }
            return page;
        }
        final Matcher lm = LIST_ID_RE.matcher(url);
        final Matcher vm = VIDEO_ID_RE.matcher(url);
        if (lm.find() && !url.contains("watch?")) {
            final String listId = lm.group(1);
            final String browseId = listId.startsWith("VL") || listId.startsWith("MPREb_") ? listId : ("VL" + listId);
            final boolean isPl = browseId.startsWith("VL");
            final IosgramMusicAlbum stub = new IosgramMusicAlbum(
                ID, browseId,
                isPl ? IosgramMusicAlbum.Kind.PLAYLIST : IosgramMusicAlbum.Kind.ALBUM,
                "YouTube Music Playlist", "", "", null, url);
            final IosgramMusicAlbum full = fetchAlbum(stub, token);
            if (full != null) {
                if (full.isPlaylist()) page.playlists.add(full);
                else page.albums.add(full);
                page.tracks.addAll(full.tracks);
            }
            return page;
        }
        if (vm.find()) {
            final IosgramMusicTrack tr = fetchSingleVideoTrack(ID, vm.group(1), token);
            if (tr != null) page.tracks.add(tr);
        }
        return page;
    }

    @Override
    public IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.albumId)) return stub;
        final boolean isNextPage = !TextUtils.isEmpty(stub.nextCursor);
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webRemixContext());
            String endpoint = YTM_API + "browse?prettyPrint=false";
            if (isNextPage) {
                req.put("continuation", stub.nextCursor);
                endpoint += "&ctoken=" + IosgramMusicNet.enc(stub.nextCursor) + "&continuation=" + IosgramMusicNet.enc(stub.nextCursor);
            } else {
                String bid = stub.albumId;
                if (!bid.startsWith("MPREb_") && !bid.startsWith("VL") && !bid.startsWith("FEmusic")) {
                    bid = "VL" + bid;
                }
                req.put("browseId", bid);
            }
            final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                endpoint, "application/json", req.toString(), webRemixHeaders(token), 9000, 2_400_000);
            if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
                throw IosgramMusicNet.httpError(resp.code, displayName(), !TextUtils.isEmpty(token));
            }
            final JSONObject root = new JSONObject(resp.body);
            if (!isNextPage) {
                stub.tracks.clear();
                parseBrowseHeader(root, stub);
            }
            final int before = stub.tracks.size();
            collectMusicResponsiveItems(root, stub);
            final String next = YouTubeProvider.extractContinuation(root);
            stub.nextCursor = (!TextUtils.isEmpty(next) && stub.tracks.size() > before) ? next : null;
            stub.hasMoreTracks = stub.nextCursor != null;
            stub.trackCount = Math.max(stub.trackCount, stub.tracks.size());
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("YouTube Music: ошибка загрузки треклиста", "YouTube Music: failed to load tracklist"), e);
        }
        return stub;
    }

    @Override
    public IosgramMusicArtist fetchArtist(IosgramMusicArtist stub, String token) throws IOException {
        if (stub == null || TextUtils.isEmpty(stub.artistId)) return stub;
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webRemixContext());
            req.put("browseId", stub.artistId);
            final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                YTM_API + "browse?prettyPrint=false", "application/json", req.toString(),
                webRemixHeaders(token), 9000, 2_400_000);
            if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) {
                throw IosgramMusicNet.httpError(resp.code, displayName(), !TextUtils.isEmpty(token));
            }
            final JSONObject root = new JSONObject(resp.body);
            final ArrayList<JSONObject> headers = new ArrayList<>();
            findObjectsByKey(root, "musicImmersiveHeaderRenderer", headers);
            findObjectsByKey(root, "musicVisualHeaderRenderer", headers);
            if (!headers.isEmpty()) {
                final JSONObject h = headers.get(0);
                final String t = joinRuns(optRuns(h.optJSONObject("title")));
                if (!TextUtils.isEmpty(t)) stub.name = t;
                final String av = extractMusicThumbnail(h.optJSONObject("thumbnail"));
                if (!TextUtils.isEmpty(av)) stub.avatarUrl = av;
                final String sub = joinRuns(optRuns(h.optJSONObject("monthlyListenerCount")));
                if (!TextUtils.isEmpty(sub)) stub.subtitle = sub;
                final String desc = joinRuns(optRuns(h.optJSONObject("description")));
                if (!TextUtils.isEmpty(desc)) stub.description = desc;
            }
            stub.topTracks.clear();
            final HashSet<String> seenVids = new HashSet<>();
            final ArrayList<JSONObject> items = new ArrayList<>();
            findObjectsByKey(root, "musicResponsiveListItemRenderer", items);
            for (JSONObject r : items) {
                if (stub.topTracks.size() >= 25) break;
                final IosgramMusicTrack tr = parseResponsiveSong(r, stub.name, null);
                if (tr != null && seenVids.add(tr.trackId)) stub.topTracks.add(tr);
            }
            stub.albums.clear();
            stub.singles.clear();
            final HashSet<String> seenBids = new HashSet<>();
            final HashSet<String> seenAlbumKeys = new HashSet<>();
            final HashSet<String> seenSingleKeys = new HashSet<>();
            // Parse carousels with proper Albums vs Singles/EP classification & "More" full discography expansion
            final ArrayList<JSONObject> shelves = new ArrayList<>();
            findObjectsByKey(root, "musicCarouselShelfRenderer", shelves);
            String albumsMoreBid = null, albumsMoreParams = null;
            String singlesMoreBid = null, singlesMoreParams = null;
            for (JSONObject shelf : shelves) {
                final JSONObject hdr = shelf.optJSONObject("header");
                final JSONObject basic = hdr != null ? hdr.optJSONObject("musicCarouselShelfBasicHeaderRenderer") : null;
                final String shelfTitle = basic != null ? joinRuns(optRuns(basic.optJSONObject("title"))).toLowerCase(Locale.ROOT) : "";
                final boolean isSinglesShelf = shelfTitle.contains("single") || shelfTitle.contains("сингл") || shelfTitle.contains("ep");
                final boolean isAlbumsShelf = shelfTitle.contains("album") || shelfTitle.contains("альбом");
                if (basic != null && (isAlbumsShelf || isSinglesShelf)) {
                    JSONObject mcb = basic.optJSONObject("moreContentButton");
                    JSONObject br = mcb != null ? mcb.optJSONObject("buttonRenderer") : null;
                    JSONObject nav = br != null ? br.optJSONObject("navigationEndpoint") : null;
                    if (nav == null) {
                        JSONArray truns = optRuns(basic.optJSONObject("title"));
                        if (truns != null && truns.length() > 0) {
                            JSONObject r0 = truns.optJSONObject(0);
                            nav = r0 != null ? r0.optJSONObject("navigationEndpoint") : null;
                        }
                    }
                    JSONObject be = nav != null ? nav.optJSONObject("browseEndpoint") : null;
                    if (be != null) {
                        String mbid = be.optString("browseId", "");
                        String mparams = be.optString("params", "");
                        if (!TextUtils.isEmpty(mbid)) {
                            if (isAlbumsShelf && albumsMoreBid == null) { albumsMoreBid = mbid; albumsMoreParams = mparams; }
                            if (isSinglesShelf && singlesMoreBid == null) { singlesMoreBid = mbid; singlesMoreParams = mparams; }
                        }
                    }
                }
                final ArrayList<JSONObject> cards = new ArrayList<>();
                findObjectsByKey(shelf, "musicTwoRowItemRenderer", cards);
                for (JSONObject card : cards) {
                    addArtistReleaseCard(card, stub, isSinglesShelf, seenBids, seenAlbumKeys, seenSingleKeys);
                }
            }
            // Fetch full Albums discography if YouTube Music truncated the shelf behind "See all"
            if (!TextUtils.isEmpty(albumsMoreBid)) {
                fetchArtistDiscographyMore(albumsMoreBid, albumsMoreParams, token, stub, false, seenBids, seenAlbumKeys, seenSingleKeys);
            }
            if (!TextUtils.isEmpty(singlesMoreBid)) {
                fetchArtistDiscographyMore(singlesMoreBid, singlesMoreParams, token, stub, true, seenBids, seenAlbumKeys, seenSingleKeys);
            }
            // Fallback scan if no shelves matched
            if (stub.albums.isEmpty() && stub.singles.isEmpty()) {
                final ArrayList<JSONObject> twoRows = new ArrayList<>();
                findObjectsByKey(root, "musicTwoRowItemRenderer", twoRows);
                for (JSONObject card : twoRows) {
                    addArtistReleaseCard(card, stub, false, seenBids, seenAlbumKeys, seenSingleKeys);
                }
            }
        } catch (IOException ioe) {
            throw IosgramMusicNet.classifyError(ioe, displayName());
        } catch (Exception e) {
            throw new ProviderException(ErrorKind.PARSE_ERROR, 0,
                IosgramConfig.t("YouTube Music: ошибка загрузки артиста", "YouTube Music: failed to load artist"), e);
        }
        return stub;
    }

    private static String extractCardBrowseId(JSONObject card) {
        if (card == null) return "";
        JSONObject nav = card.optJSONObject("navigationEndpoint");
        JSONObject browse = nav != null ? nav.optJSONObject("browseEndpoint") : null;
        String bid = browse != null ? browse.optString("browseId", "") : "";
        if (!TextUtils.isEmpty(bid)) return bid;
        // ytmusicapi browsing.py:104 — title.runs[0].navigationEndpoint.browseEndpoint.browseId
        JSONArray runs = optRuns(card.optJSONObject("title"));
        if (runs != null && runs.length() > 0) {
            JSONObject r0 = runs.optJSONObject(0);
            nav = r0 != null ? r0.optJSONObject("navigationEndpoint") : null;
            browse = nav != null ? nav.optJSONObject("browseEndpoint") : null;
            if (browse != null) return browse.optString("browseId", "");
        }
        return "";
    }

    private static String normalizeReleaseKey(String title, String year) {
        String norm = title == null ? "" : title.toLowerCase(Locale.ROOT)
            .replaceAll("\\s*[\\(\\[](?:explicit|clean|deluxe|remaster(?:ed)?|standard|edition|version)[\\s\\S]*?[\\)\\]]", "")
            .replaceAll("[^\\p{L}\\p{Nd}]+", " ").trim();
        return norm + "|" + (year == null ? "" : year.trim());
    }

    private static void addArtistReleaseCard(JSONObject card, IosgramMusicArtist stub, boolean isSingleShelf,
                                             HashSet<String> seenBids, HashSet<String> seenAlbumKeys,
                                             HashSet<String> seenSingleKeys) {
        final String bid = extractCardBrowseId(card);
        if (!bid.startsWith("MPREb_") && !bid.startsWith("VL") && !bid.startsWith("OLAK5uy_")) return;
        if (!seenBids.add(bid)) return;
        final String title = joinRuns(optRuns(card.optJSONObject("title")));
        if (TextUtils.isEmpty(title)) return;
        final String subRaw = joinRuns(optRuns(card.optJSONObject("subtitle")));
        final String sub = subRaw.replace(" • ", ", ").replace(" · ", ", ");
        String year = "";
        final Matcher ym = Pattern.compile("\\b(19|20)\\d{2}\\b").matcher(sub);
        if (ym.find()) year = ym.group();
        final String subLow = sub.toLowerCase(Locale.ROOT);
        final boolean isSingle = isSingleShelf || subLow.startsWith("single") || subLow.startsWith("ep");
        final String dedupKey = normalizeReleaseKey(title, year);
        final ArrayList<IosgramMusicAlbum> target = isSingle ? stub.singles : stub.albums;
        final HashSet<String> keySet = isSingle ? seenSingleKeys : seenAlbumKeys;
        if (target.size() >= 60 || !keySet.add(dedupKey)) return;
        final String thumb = extractMusicThumbnail(card.optJSONObject("thumbnailRenderer"));
        final IosgramMusicAlbum al = new IosgramMusicAlbum(
            ID, bid,
            bid.startsWith("VL") ? IosgramMusicAlbum.Kind.PLAYLIST : IosgramMusicAlbum.Kind.ALBUM,
            title, stub.name, year, thumb, "https://music.youtube.com/browse/" + bid);
        al.subtitle = sub;
        al.artistId = stub.artistId;
        target.add(al);
    }

    private static void fetchArtistDiscographyMore(String browseId, String params, String token,
                                                   IosgramMusicArtist stub, boolean isSingle,
                                                   HashSet<String> seenBids, HashSet<String> seenAlbumKeys,
                                                   HashSet<String> seenSingleKeys) {
        try {
            final JSONObject req = new JSONObject();
            req.put("context", webRemixContext());
            req.put("browseId", browseId);
            if (!TextUtils.isEmpty(params)) req.put("params", params);
            final IosgramMusicNet.Response resp = IosgramMusicNet.postWithStatus(
                YTM_API + "browse?prettyPrint=false", "application/json", req.toString(),
                webRemixHeaders(token), 6500, 2_200_000);
            if (!resp.isSuccess() || TextUtils.isEmpty(resp.body)) return;
            final JSONObject root = new JSONObject(resp.body);
            final ArrayList<JSONObject> cards = new ArrayList<>();
            findObjectsByKey(root, "musicTwoRowItemRenderer", cards);
            for (JSONObject card : cards) {
                addArtistReleaseCard(card, stub, isSingle, seenBids, seenAlbumKeys, seenSingleKeys);
            }
        } catch (Exception ignore) {
        }
    }

    @Override
    public IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException {
        if (track == null || TextUtils.isEmpty(track.trackId)) {
            throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
                IosgramConfig.t("Некорректный трек YouTube Music", "Invalid YouTube Music track"));
        }
        return resolveYouTubeAudioStream(track.trackId, token, ID);
    }

    /** Shared multi-tier direct audio resolver used by both {@link YouTubeMusicProvider} and {@link YouTubeProvider}. */
    static IosgramMusicStream resolveYouTubeAudioStream(String videoId, String token, String providerId) throws IOException {
        final String display = ID.equals(providerId) ? "YouTube Music" : "YouTube";
        // 1. Custom Piped or Invidious instance if user configured an https:// URL
        if (!TextUtils.isEmpty(token) && (token.trim().startsWith("https://") || token.trim().startsWith("http://"))) {
            final String custom = token.trim();
            final IosgramMusicStream piped = tryPipedStream(custom, videoId, providerId, 5000);
            if (piped != null) return piped;
            final IosgramMusicStream inv = tryInvidiousStream(custom, videoId, providerId, 5000);
            if (inv != null) return inv;
        }
        final String[] lastReason = new String[1];
        // 2. PO-token-free JS-less InnerTube clients (yt-dlp #17461 / #17866)
        IosgramMusicStream s = tryInnerTubePlayer(videoId, "VISIONOS", VISIONOS_VERSION, VISIONOS_UA, 101, token, providerId, lastReason);
        if (s != null) return s;

        s = tryInnerTubePlayer(videoId, "IOS_PRODUCER", IOS_PRODUCER_VERSION, IOS_PRODUCER_UA, 92, token, providerId, lastReason);
        if (s != null) return s;

        // 3. InnerTube IOS (21.26.4)
        s = tryInnerTubePlayer(videoId, "IOS", IOS_VERSION, IOS_UA, 5, token, providerId, lastReason);
        if (s != null) return s;

        // 4. InnerTube ANDROID_VR (direct unthrottled when PO token not enforced / signed in)
        s = tryInnerTubePlayer(videoId, "ANDROID_VR", ANDROID_VR_VERSION, ANDROID_VR_UA, 28, token, providerId, lastReason);
        if (s != null) return s;

        // 5. InnerTube ANDROID_MUSIC
        s = tryInnerTubePlayer(videoId, "ANDROID_MUSIC", ANDROID_MUSIC_VERSION, ANDROID_MUSIC_UA, 21, token, providerId, lastReason);
        if (s != null) return s;

        // 6. InnerTube ANDROID (21.26.364)
        s = tryInnerTubePlayer(videoId, "ANDROID", ANDROID_VERSION, ANDROID_UA, 3, token, providerId, lastReason);
        if (s != null) return s;

        // 7. InnerTube TVHTML5_SIMPLY_EMBEDDED_PLAYER
        s = tryInnerTubePlayer(videoId, "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0", TV_EMBED_UA, 85, token, providerId, lastReason);
        if (s != null) return s;

        // 7. Time-budgeted public Piped & Invidious fallbacks (cap 8s total)
        final long deadline = SystemClock.elapsedRealtime() + 8000L;
        for (String inst : PIPED_INSTANCES) {
            final int rem = (int) (deadline - SystemClock.elapsedRealtime());
            if (rem < 1200) break;
            final IosgramMusicStream piped = tryPipedStream(inst, videoId, providerId, Math.min(3500, rem));
            if (piped != null) return piped;
        }
        for (String inst : INVIDIOUS_INSTANCES) {
            final int rem = (int) (deadline - SystemClock.elapsedRealtime());
            if (rem < 1200) break;
            final IosgramMusicStream inv = tryInvidiousStream(inst, videoId, providerId, Math.min(3500, rem));
            if (inv != null) return inv;
        }
        if ("LOGIN_REQUIRED".equals(lastReason[0])) {
            throw new AuthException(ErrorKind.AUTH_EXPIRED,
                IosgramConfig.t(display + ": требуется авторизация (Cookie SAPISID)", display + ": sign-in cookie required"), 403);
        }
        throw new ProviderException(ErrorKind.UNAVAILABLE, 0,
            IosgramConfig.t(display + ": не удалось получить аудиопоток", display + ": audio stream unavailable"));
    }

    static IosgramMusicTrack fetchSingleVideoTrack(String providerId, String videoId, String token) {
        try {
            final JSONObject body = buildPlayerRequest(videoId, "ANDROID_VR", ANDROID_VR_VERSION, "Quest 3", "12L");
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", ANDROID_VR_UA);
            h.put("X-YouTube-Client-Name", "28");
            h.put("X-YouTube-Client-Version", ANDROID_VR_VERSION);
            applyYouTubeAuthHeaders(h, token, "https://www.youtube.com");
            final String raw = IosgramMusicNet.post(YT_API + "player?prettyPrint=false", "application/json", body.toString(), h, 7000, 1_000_000);
            if (!TextUtils.isEmpty(raw)) {
                final JSONObject vd = new JSONObject(raw).optJSONObject("videoDetails");
                if (vd != null) {
                    final String title = vd.optString("title", "");
                    if (!title.isEmpty()) {
                        String author = vd.optString("author", "");
                        if (author.endsWith(" - Topic")) author = author.substring(0, author.length() - 8).trim();
                        final int dur = Math.max(0, YouTubeProvider.parseFirstInt(vd.optString("lengthSeconds", "0")));
                        final String thumb = bestThumbnail(vd.optJSONObject("thumbnail"));
                        final String baseWeb = ID.equals(providerId) ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=";
                        final IosgramMusicTrack tr = new IosgramMusicTrack(providerId, videoId, title, author, null, dur, thumb, baseWeb + videoId);
                        tr.mimeType = "audio/mp4";
                        return tr;
                    }
                }
            }
        } catch (Exception ignore) {
        }
        try {
            final String oe = IosgramMusicNet.get(
                "https://www.youtube.com/oembed?format=json&url=" + IosgramMusicNet.enc("https://www.youtube.com/watch?v=" + videoId),
                null, 4500, 65536);
            if (!TextUtils.isEmpty(oe)) {
                final JSONObject o = new JSONObject(oe);
                final String title = o.optString("title", "").trim();
                if (!title.isEmpty()) {
                    String author = o.optString("author_name", "").trim();
                    if (author.endsWith(" - Topic")) author = author.substring(0, author.length() - 8).trim();
                    final String thumb = o.optString("thumbnail_url", null);
                    final String baseWeb = ID.equals(providerId) ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=";
                    final IosgramMusicTrack tr = new IosgramMusicTrack(providerId, videoId, title, author, null, 0, thumb, baseWeb + videoId);
                    tr.mimeType = "audio/mp4";
                    return tr;
                }
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    private static IosgramMusicStream tryInnerTubePlayer(String videoId, String clientName, String clientVersion,
                                                         String ua, int clientIdNum, String token,
                                                         String providerId, String[] lastReason) {
        try {
            IosgramMusicNet.checkNotCancelled();
            final boolean isVisionOs = "VISIONOS".equals(clientName);
            final boolean isIosProducer = "IOS_PRODUCER".equals(clientName);
            final boolean isIos = "IOS".equals(clientName) || isIosProducer;
            final boolean isMusic = "ANDROID_MUSIC".equals(clientName);
            final boolean isAndroid = "ANDROID".equals(clientName);
            final boolean isTv = "TVHTML5_SIMPLY_EMBEDDED_PLAYER".equals(clientName);
            final String model = isVisionOs ? "RealityDevice17,1"
                : (isIos ? "iPhone16,2" : (isAndroid ? "Pixel 5" : (isMusic ? "SM-A556E" : "Quest 3")));
            final String osVer = isVisionOs ? "26.5.23O471"
                : (isIosProducer ? "18.3.2.22D82" : (isIos ? "18.5.22F76" : (isAndroid ? "11" : (isMusic ? "15" : "12L"))));
            final JSONObject req = buildPlayerRequest(videoId, clientName, clientVersion, model, osVer);
            if (isTv) {
                final JSONObject thirdParty = new JSONObject();
                thirdParty.put("embedUrl", "https://www.youtube.com/");
                req.getJSONObject("context").put("thirdParty", thirdParty);
            }
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", ua);
            h.put("X-YouTube-Client-Name", String.valueOf(clientIdNum));
            h.put("X-YouTube-Client-Version", clientVersion);
            final String endpoint = isMusic ? (YTM_API + "player?prettyPrint=false") : (YTM_ALT_API + "player?prettyPrint=false");
            applyYouTubeAuthHeaders(h, token, isMusic ? "https://music.youtube.com" : "https://www.youtube.com");
            final String raw = IosgramMusicNet.post(endpoint, "application/json", req.toString(), h, 5500, 1_500_000);
            if (TextUtils.isEmpty(raw)) return null;
            final JSONObject root = new JSONObject(raw);
            final JSONObject ps = root.optJSONObject("playabilityStatus");
            if (ps != null) {
                final String st = ps.optString("status", "");
                if (!"OK".equalsIgnoreCase(st) && !TextUtils.isEmpty(st) && lastReason != null) {
                    lastReason[0] = st;
                }
            }
            final JSONObject vd = root.optJSONObject("videoDetails");
            int knownDur = vd != null ? YouTubeProvider.parseFirstInt(vd.optString("lengthSeconds", "0")) : 0;
            final JSONObject streamingData = root.optJSONObject("streamingData");
            if (streamingData == null) return null;

            final JSONArray adaptive = streamingData.optJSONArray("adaptiveFormats");
            String bestUrl = null;
            String bestMime = "audio/mp4";
            int bestScore = -1;
            int bestKbps = 0;
            if (adaptive != null) {
                for (int i = 0; i < adaptive.length(); i++) {
                    final JSONObject fmt = adaptive.optJSONObject(i);
                    if (fmt == null) continue;
                    final String mime = fmt.optString("mimeType", "");
                    final String url = fmt.optString("url", "");
                    if (TextUtils.isEmpty(url) || !mime.startsWith("audio/")) continue;
                    final int kbps = fmt.optInt("bitrate", 0) / 1000;
                    int score = kbps + (mime.contains("mp4") ? 40 : 0);
                    if (score > bestScore) {
                        bestScore = score;
                        bestKbps = kbps;
                        bestUrl = url;
                        bestMime = mime.contains("webm") ? "audio/webm" : "audio/mp4";
                        final long approxMs = fmt.optLong("approxDurationMs", 0L);
                        if (approxMs > 0 && knownDur <= 0) {
                            knownDur = (int) Math.round(approxMs / 1000.0);
                        }
                    }
                }
            }
            // Probe direct googlevideo URL for PO-token HTTP 403/410 so player never stalls at 0:00
            if (!TextUtils.isEmpty(bestUrl) && isStreamUrlReachable(bestUrl, ua)) {
                final IosgramMusicStream s = new IosgramMusicStream(bestUrl, bestMime, false, 45 * 60_000L, false, bestKbps, knownDur);
                s.resolvedFromProviderId = providerId;
                s.headers.put("User-Agent", ua);
                return s;
            }
            final String hlsUrl = streamingData.optString("hlsManifestUrl", "");
            if (!TextUtils.isEmpty(hlsUrl)) {
                final String audioHls = extractAudioOnlyHlsUrl(hlsUrl, ua);
                final String targetHls = !TextUtils.isEmpty(audioHls) ? audioHls : hlsUrl;
                if (isStreamUrlReachable(targetHls, ua)) {
                    final IosgramMusicStream s = new IosgramMusicStream(targetHls, "application/x-mpegURL", true, 30 * 60_000L, false, 128, knownDur);
                    s.resolvedFromProviderId = providerId;
                    s.headers.put("User-Agent", ua);
                    return s;
                }
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    /** Fast 1-byte Range probe rejecting HTTP 403/404/410 (e.g. GVS PO-token block on ANDROID_VR). */
    private static boolean isStreamUrlReachable(String url, String ua) {
        java.net.HttpURLConnection conn = null;
        try {
            conn = org.telegram.ui.iosgram.IosgramHttp.open(url, 3000, 3000);
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", ua);
            conn.setRequestProperty("Range", "bytes=0-0");
            conn.setRequestProperty("Accept-Encoding", "identity");
            final int code = conn.getResponseCode();
            return code >= 200 && code < 400;
        } catch (Throwable t) {
            return false;
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignore) {}
            }
        }
    }

    /** Extracts the highest-quality audio-only media playlist URI from a YouTube master HLS manifest. */
    private static String extractAudioOnlyHlsUrl(String masterUrl, String ua) {
        try {
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", ua);
            final String body = IosgramMusicNet.get(masterUrl, h, 3500, 262_144);
            if (TextUtils.isEmpty(body) || !body.contains("#EXT-X-MEDIA:")) return null;
            String bestUri = null;
            int bestRank = -1;
            for (String line : body.split("\n")) {
                if (!line.startsWith("#EXT-X-MEDIA:") || !line.contains("TYPE=AUDIO")) continue;
                final int ui = line.indexOf("URI=\"");
                if (ui < 0) continue;
                final int ue = line.indexOf('"', ui + 5);
                if (ue <= ui + 5) continue;
                final String uri = line.substring(ui + 5, ue);
                int rank = 1;
                if (line.contains("DEFAULT=YES")) rank += 10;
                if (line.contains("GROUP-ID=\"234\"") || line.contains("140") || line.contains("251")) rank += 20;
                if (rank >= bestRank) {
                    bestRank = rank;
                    bestUri = uri;
                }
            }
            return bestUri;
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static JSONObject buildPlayerRequest(String videoId, String clientName, String clientVersion,
                                                 String deviceModel, String osVersion) throws Exception {
        final JSONObject client = new JSONObject();
        client.put("clientName", clientName);
        client.put("clientVersion", clientVersion);
        if ("VISIONOS".equals(clientName)) {
            client.put("deviceMake", "Apple");
            client.put("deviceModel", deviceModel);
            client.put("osName", "visionOS");
            client.put("osVersion", osVersion);
        } else if ("IOS".equals(clientName) || "IOS_PRODUCER".equals(clientName)) {
            client.put("deviceMake", "Apple");
            client.put("deviceModel", deviceModel);
            client.put("osName", "iOS");
            client.put("osVersion", osVersion);
        } else if ("ANDROID_VR".equals(clientName) || "ANDROID_MUSIC".equals(clientName) || "ANDROID".equals(clientName)) {
            client.put("deviceMake", "ANDROID_VR".equals(clientName) ? "Oculus" : ("ANDROID".equals(clientName) ? "Google" : "Samsung"));
            client.put("deviceModel", deviceModel);
            client.put("osName", "Android");
            client.put("osVersion", osVersion);
            client.put("androidSdkVersion", "ANDROID_VR".equals(clientName) ? 32 : ("ANDROID".equals(clientName) ? 30 : 35));
        }
        client.put("hl", "en");
        client.put("gl", "US");
        final JSONObject ctx = new JSONObject();
        ctx.put("client", client);
        final JSONObject body = new JSONObject();
        body.put("context", ctx);
        body.put("videoId", videoId);
        body.put("contentCheckOk", true);
        body.put("racyCheckOk", true);
        return body;
    }

    /** Supplements Piped fallback search with music_albums and music_artists so ALL/ALBUMS/ARTISTS tabs stay rich. */
    private static void tryPipedCatalogExtras(String query, String token,
                                              ArrayList<IosgramMusicAlbum> outAlbums,
                                              ArrayList<IosgramMusicArtist> outArtists,
                                              int limit, long maxBudgetMs) {
        final long deadline = SystemClock.elapsedRealtime() + Math.max(1200L, maxBudgetMs);
        final ArrayList<String> bases = new ArrayList<>();
        if (!TextUtils.isEmpty(token) && (token.trim().startsWith("https://") || token.trim().startsWith("http://"))) {
            bases.add(token.trim());
        }
        for (String s : PIPED_INSTANCES) bases.add(s);
        for (String baseRaw : bases) {
            final int rem = (int) (deadline - SystemClock.elapsedRealtime());
            if (rem < 900 || Thread.currentThread().isInterrupted()) break;
            final String base = baseRaw.endsWith("/") ? baseRaw.substring(0, baseRaw.length() - 1) : baseRaw;
            boolean gotAny = false;
            if (outAlbums != null && outAlbums.isEmpty()) {
                try {
                    final String raw = IosgramMusicNet.get(
                        base + "/search?q=" + IosgramMusicNet.enc(query) + "&filter=music_albums",
                        null, Math.min(2400, rem), 384_000);
                    final JSONArray items = !TextUtils.isEmpty(raw) ? new JSONObject(raw).optJSONArray("items") : null;
                    if (items != null) {
                        for (int i = 0; i < items.length() && outAlbums.size() < limit; i++) {
                            final JSONObject it = items.optJSONObject(i);
                            if (it == null) continue;
                            final String u = it.optString("url", "");
                            final Matcher lm = LIST_ID_RE.matcher("https://youtube.com" + u);
                            if (!lm.find()) continue;
                            final String listId = lm.group(1);
                            final String title = it.optString("name", it.optString("title", "")).trim();
                            if (title.isEmpty()) continue;
                            final IosgramMusicAlbum al = new IosgramMusicAlbum(
                                ID, listId.startsWith("VL") ? listId : ("VL" + listId),
                                IosgramMusicAlbum.Kind.ALBUM, title,
                                it.optString("uploaderName", "").trim(), "",
                                it.optString("thumbnail", null),
                                "https://music.youtube.com/playlist?list=" + listId);
                            al.trackCount = Math.max(0, it.optInt("videos", 0));
                            outAlbums.add(al);
                            gotAny = true;
                        }
                    }
                } catch (Exception ignore) {
                }
            }
            final int rem2 = (int) (deadline - SystemClock.elapsedRealtime());
            if (outArtists != null && outArtists.isEmpty() && rem2 >= 700) {
                try {
                    final String raw = IosgramMusicNet.get(
                        base + "/search?q=" + IosgramMusicNet.enc(query) + "&filter=music_artists",
                        null, Math.min(2200, rem2), 384_000);
                    final JSONArray items = !TextUtils.isEmpty(raw) ? new JSONObject(raw).optJSONArray("items") : null;
                    if (items != null) {
                        for (int i = 0; i < items.length() && outArtists.size() < limit; i++) {
                            final JSONObject it = items.optJSONObject(i);
                            if (it == null) continue;
                            final String u = it.optString("url", "");
                            final int ci = u.indexOf("/channel/");
                            if (ci < 0) continue;
                            String cid = u.substring(ci + 9);
                            int q = cid.indexOf('?');
                            if (q >= 0) cid = cid.substring(0, q);
                            final String name = it.optString("name", "").trim();
                            if (cid.isEmpty() || name.isEmpty()) continue;
                            final IosgramMusicArtist ar = new IosgramMusicArtist(
                                ID, cid, name, it.optString("description", "").trim(),
                                it.optString("thumbnail", null), "https://music.youtube.com/channel/" + cid);
                            outArtists.add(ar);
                            gotAny = true;
                        }
                    }
                } catch (Exception ignore) {
                }
            }
            if (gotAny) return;
        }
    }

    static void tryPipedSearch(String query, String filter, String providerId, String token,
                               ArrayList<IosgramMusicTrack> outTracks,
                               ArrayList<IosgramMusicAlbum> outPlaylists,
                               int limit, long maxBudgetMs) {
        final long deadline = SystemClock.elapsedRealtime() + Math.max(1500L, maxBudgetMs);
        final ArrayList<String> bases = new ArrayList<>();
        if (!TextUtils.isEmpty(token) && (token.trim().startsWith("https://") || token.trim().startsWith("http://"))) {
            bases.add(token.trim());
        }
        for (String s : PIPED_INSTANCES) bases.add(s);
        for (String baseRaw : bases) {
            final int rem = (int) (deadline - SystemClock.elapsedRealtime());
            if (rem < 900 || Thread.currentThread().isInterrupted()) break;
            try {
                final String base = baseRaw.endsWith("/") ? baseRaw.substring(0, baseRaw.length() - 1) : baseRaw;
                final String raw = IosgramMusicNet.get(
                    base + "/search?q=" + IosgramMusicNet.enc(query) + "&filter=" + IosgramMusicNet.enc(filter),
                    null, Math.min(3000, rem), 512_000);
                if (TextUtils.isEmpty(raw)) continue;
                final JSONArray items = new JSONObject(raw).optJSONArray("items");
                if (items == null) continue;
                for (int i = 0; i < items.length(); i++) {
                    final JSONObject it = items.optJSONObject(i);
                    if (it == null) continue;
                    final String itemUrl = it.optString("url", "");
                    final String type = it.optString("type", "");
                    if (("playlist".equalsIgnoreCase(type) || itemUrl.contains("list=")) && outPlaylists != null && outPlaylists.size() < limit) {
                        final Matcher lm = LIST_ID_RE.matcher("https://youtube.com" + itemUrl);
                        if (!lm.find()) continue;
                        final String listId = lm.group(1);
                        final String title = it.optString("name", it.optString("title", "")).trim();
                        if (title.isEmpty()) continue;
                        final IosgramMusicAlbum pl = new IosgramMusicAlbum(
                            providerId, listId.startsWith("VL") ? listId : ("VL" + listId),
                            IosgramMusicAlbum.Kind.PLAYLIST, title,
                            it.optString("uploaderName", "").trim(), "",
                            it.optString("thumbnail", null),
                            (ID.equals(providerId) ? "https://music.youtube.com/playlist?list=" : "https://www.youtube.com/playlist?list=") + listId);
                        pl.trackCount = Math.max(0, it.optInt("videos", 0));
                        outPlaylists.add(pl);
                    } else if (outTracks != null && outTracks.size() < limit) {
                        final Matcher vm = VIDEO_ID_RE.matcher("https://youtube.com" + itemUrl);
                        if (!vm.find()) continue;
                        final String vid = vm.group(1);
                        final String title = it.optString("title", "").trim();
                        if (title.isEmpty()) continue;
                        String artist = it.optString("uploaderName", "").trim();
                        if (artist.endsWith(" - Topic")) artist = artist.substring(0, artist.length() - 8).trim();
                        final int dur = Math.max(0, it.optInt("duration", 0));
                        final String thumb = it.optString("thumbnail", null);
                        final String webBase = ID.equals(providerId) ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=";
                        final IosgramMusicTrack tr = new IosgramMusicTrack(providerId, vid, title, artist, null, dur, thumb, webBase + vid);
                        tr.mimeType = "audio/mp4";
                        outTracks.add(tr);
                    }
                }
                if ((outTracks != null && !outTracks.isEmpty()) || (outPlaylists != null && !outPlaylists.isEmpty())) return;
            } catch (Exception ignore) {
            }
        }
        // Invidious public JSON search fallback when Piped instances are unreachable
        final boolean wantPlaylists = filter != null && filter.contains("playlist");
        final String invType = wantPlaylists ? "playlist" : "video";
        final String webBase = ID.equals(providerId) ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=";
        final String plBase = ID.equals(providerId) ? "https://music.youtube.com/playlist?list=" : "https://www.youtube.com/playlist?list=";
        for (String instRaw : INVIDIOUS_INSTANCES) {
            final int rem = (int) (deadline - SystemClock.elapsedRealtime());
            if (rem < 900 || Thread.currentThread().isInterrupted()) break;
            try {
                final String base = instRaw.endsWith("/") ? instRaw.substring(0, instRaw.length() - 1) : instRaw;
                final String raw = IosgramMusicNet.get(
                    base + "/api/v1/search?q=" + IosgramMusicNet.enc(query) + "&type=" + invType,
                    null, Math.min(3500, rem), 512_000);
                if (TextUtils.isEmpty(raw)) continue;
                final JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    final JSONObject it = arr.optJSONObject(i);
                    if (it == null) continue;
                    final String t = it.optString("type", "");
                    if ("playlist".equalsIgnoreCase(t) && outPlaylists != null && outPlaylists.size() < limit) {
                        final String pid = it.optString("playlistId", "").trim();
                        final String title = it.optString("title", "").trim();
                        if (pid.isEmpty() || title.isEmpty()) continue;
                        final String thumb = it.optString("playlistThumbnail", null);
                        final IosgramMusicAlbum pl = new IosgramMusicAlbum(
                            providerId, pid.startsWith("VL") ? pid : ("VL" + pid),
                            IosgramMusicAlbum.Kind.PLAYLIST, title,
                            it.optString("author", "").trim(), "", thumb, plBase + pid);
                        pl.trackCount = Math.max(0, it.optInt("videoCount", 0));
                        outPlaylists.add(pl);
                    } else if ("video".equalsIgnoreCase(t) && outTracks != null && outTracks.size() < limit) {
                        final String vid = it.optString("videoId", "").trim();
                        final String title = it.optString("title", "").trim();
                        if (vid.isEmpty() || title.isEmpty()) continue;
                        String artist = it.optString("author", "").trim();
                        if (artist.endsWith(" - Topic")) artist = artist.substring(0, artist.length() - 8).trim();
                        final int dur = Math.max(0, it.optInt("lengthSeconds", 0));
                        String thumb = null;
                        final JSONArray thumbs = it.optJSONArray("videoThumbnails");
                        if (thumbs != null && thumbs.length() > 0) {
                            thumb = thumbs.optJSONObject(0) != null ? thumbs.optJSONObject(0).optString("url", null) : null;
                        }
                        if (TextUtils.isEmpty(thumb)) thumb = "https://i.ytimg.com/vi/" + vid + "/hqdefault.jpg";
                        final IosgramMusicTrack tr = new IosgramMusicTrack(providerId, vid, title, artist, null, dur, thumb, webBase + vid);
                        tr.mimeType = "audio/mp4";
                        outTracks.add(tr);
                    }
                }
                if ((outTracks != null && !outTracks.isEmpty()) || (outPlaylists != null && !outPlaylists.isEmpty())) return;
            } catch (Exception ignore) {
            }
        }
    }

    private static IosgramMusicStream tryPipedStream(String baseUrl, String videoId, String providerId, int timeoutMs) {
        try {
            final String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            final String raw = IosgramMusicNet.get(base + "/streams/" + IosgramMusicNet.enc(videoId), null, timeoutMs, 768_000);
            if (TextUtils.isEmpty(raw)) return null;
            final JSONObject root = new JSONObject(raw);
            final int dur = Math.max(0, root.optInt("duration", 0));
            final JSONArray audioStreams = root.optJSONArray("audioStreams");
            String bestUrl = null;
            String bestMime = "audio/mp4";
            int bestScore = -1;
            int bestKbps = 0;
            if (audioStreams != null) {
                for (int i = 0; i < audioStreams.length(); i++) {
                    final JSONObject as = audioStreams.optJSONObject(i);
                    if (as == null) continue;
                    final String u = as.optString("url", "");
                    if (TextUtils.isEmpty(u)) continue;
                    final String mime = as.optString("mimeType", "audio/mp4");
                    final int br = as.optInt("bitrate", 0);
                    final int score = br + (mime.contains("mp4") ? 30_000 : 0);
                    if (score > bestScore) {
                        bestScore = score;
                        bestKbps = br / 1000;
                        bestUrl = u;
                        bestMime = mime;
                    }
                }
            }
            if (!TextUtils.isEmpty(bestUrl)) {
                final IosgramMusicStream s = new IosgramMusicStream(bestUrl, bestMime, false, 30 * 60_000L, false, bestKbps, dur);
                s.resolvedFromProviderId = providerId;
                return s;
            }
            final String hls = root.optString("hls", "");
            if (!TextUtils.isEmpty(hls)) {
                final IosgramMusicStream s = new IosgramMusicStream(hls, "application/x-mpegURL", true, 20 * 60_000L, false, 128, dur);
                s.resolvedFromProviderId = providerId;
                return s;
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    private static IosgramMusicStream tryInvidiousStream(String baseUrl, String videoId, String providerId, int timeoutMs) {
        try {
            final String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            final String raw = IosgramMusicNet.get(
                base + "/api/v1/videos/" + IosgramMusicNet.enc(videoId) + "?fields=adaptiveFormats,hlsUrl,lengthSeconds",
                null, timeoutMs, 768_000);
            if (TextUtils.isEmpty(raw)) return null;
            final JSONObject root = new JSONObject(raw);
            final int dur = Math.max(0, root.optInt("lengthSeconds", 0));
            final JSONArray formats = root.optJSONArray("adaptiveFormats");
            String bestUrl = null;
            String bestMime = "audio/mp4";
            int bestScore = -1;
            int bestKbps = 0;
            if (formats != null) {
                for (int i = 0; i < formats.length(); i++) {
                    final JSONObject f = formats.optJSONObject(i);
                    if (f == null) continue;
                    final String type = f.optString("type", "");
                    final String u = f.optString("url", "");
                    if (TextUtils.isEmpty(u) || !type.startsWith("audio/")) continue;
                    final int br = YouTubeProvider.parseFirstInt(f.optString("bitrate", "0"));
                    final int score = br + (type.contains("mp4") ? 30_000 : 0);
                    if (score > bestScore) {
                        bestScore = score;
                        bestKbps = br / 1000;
                        bestUrl = u;
                        bestMime = type.contains("webm") ? "audio/webm" : "audio/mp4";
                    }
                }
            }
            if (!TextUtils.isEmpty(bestUrl)) {
                final IosgramMusicStream s = new IosgramMusicStream(bestUrl, bestMime, false, 30 * 60_000L, false, bestKbps, dur);
                s.resolvedFromProviderId = providerId;
                return s;
            }
            final String hls = root.optString("hlsUrl", "");
            if (!TextUtils.isEmpty(hls)) {
                final IosgramMusicStream s = new IosgramMusicStream(hls, "application/x-mpegURL", true, 20 * 60_000L, false, 128, dur);
                s.resolvedFromProviderId = providerId;
                return s;
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    // ---- Unfiltered ALL & typed WEB_REMIX search parsers ---------------------------------------------------

    private static void parseUnfilteredAll(JSONObject root, SearchPage page, int maxTracks) {
        final HashSet<String> seenTracks = new HashSet<>();
        final HashSet<String> seenAlbums = new HashSet<>();
        final HashSet<String> seenPlaylists = new HashSet<>();
        final HashSet<String> seenArtists = new HashSet<>();

        // Top result card (musicCardShelfRenderer)
        final ArrayList<JSONObject> cards = new ArrayList<>();
        findObjectsByKey(root, "musicCardShelfRenderer", cards);
        for (JSONObject card : cards) {
            final JSONObject titleObj = card.optJSONObject("title");
            final JSONArray runs = optRuns(titleObj);
            if (runs == null || runs.length() == 0) continue;
            final String title = joinRuns(runs);
            final JSONObject r0 = runs.optJSONObject(0);
            final JSONObject nav = r0 != null ? r0.optJSONObject("navigationEndpoint") : null;
            final JSONObject browse = nav != null ? nav.optJSONObject("browseEndpoint") : null;
            final JSONObject watch = nav != null ? nav.optJSONObject("watchEndpoint") : null;
            final String thumb = extractMusicThumbnail(card.optJSONObject("thumbnail"));
            final String sub = joinRuns(optRuns(card.optJSONObject("subtitle")));
            if (browse != null) {
                final String bid = browse.optString("browseId", "");
                if (bid.startsWith("UC") && seenArtists.add(bid)) {
                    page.artists.add(new IosgramMusicArtist(ID, bid, title, cleanSub(sub), thumb, "https://music.youtube.com/channel/" + bid));
                } else if (bid.startsWith("MPREb_") && seenAlbums.add(bid)) {
                    final IosgramMusicAlbum al = new IosgramMusicAlbum(ID, bid, IosgramMusicAlbum.Kind.ALBUM, title, extractArtistFromSub(sub), extractYear(sub), thumb, "https://music.youtube.com/browse/" + bid);
                    page.albums.add(al);
                } else if (bid.startsWith("VL") && seenPlaylists.add(bid)) {
                    final IosgramMusicAlbum pl = new IosgramMusicAlbum(ID, bid, IosgramMusicAlbum.Kind.PLAYLIST, title, extractArtistFromSub(sub), "", thumb, "https://music.youtube.com/browse/" + bid);
                    page.playlists.add(pl);
                }
            } else if (watch != null) {
                final String vid = watch.optString("videoId", "");
                if (!vid.isEmpty() && seenTracks.add(vid)) {
                    final IosgramMusicTrack tr = new IosgramMusicTrack(ID, vid, title, extractArtistFromSub(sub), null, extractDurationFromSub(sub), thumb, "https://music.youtube.com/watch?v=" + vid);
                    tr.mimeType = "audio/mp4";
                    page.tracks.add(tr);
                }
            }
        }

        // Categorize every musicResponsiveListItemRenderer across shelves by its real navigation target
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        for (JSONObject r : renderers) {
            final String bid = extractBrowseId(r);
            if (bid.startsWith("MPREb_")) {
                if (page.albums.size() < 10 && seenAlbums.add(bid)) {
                    final IosgramMusicAlbum al = parseAlbumItem(r, bid);
                    if (al != null) page.albums.add(al);
                }
            } else if (bid.startsWith("VL")) {
                if (page.playlists.size() < 10 && seenPlaylists.add(bid)) {
                    final IosgramMusicAlbum pl = parsePlaylistItem(r, bid);
                    if (pl != null) page.playlists.add(pl);
                }
            } else if (bid.startsWith("UC")) {
                if (page.artists.size() < 8 && seenArtists.add(bid)) {
                    final IosgramMusicArtist ar = parseArtistItem(r, bid);
                    if (ar != null) page.artists.add(ar);
                }
            } else if (page.tracks.size() < maxTracks) {
                final IosgramMusicTrack tr = parseResponsiveSong(r, null, null);
                if (tr != null && seenTracks.add(tr.trackId)) {
                    page.tracks.add(tr);
                }
            }
        }
    }

    private static String extractBrowseId(JSONObject r) {
        final JSONObject nav = r.optJSONObject("navigationEndpoint");
        final JSONObject browse = nav != null ? nav.optJSONObject("browseEndpoint") : null;
        return browse != null ? browse.optString("browseId", "") : "";
    }

    private static void parseWebRemixSongs(JSONObject root, ArrayList<IosgramMusicTrack> out, int limit) {
        final HashSet<String> seen = new HashSet<>();
        for (IosgramMusicTrack t : out) seen.add(t.trackId);
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        for (JSONObject r : renderers) {
            if (out.size() >= limit) break;
            final IosgramMusicTrack tr = parseResponsiveSong(r, null, null);
            if (tr != null && seen.add(tr.trackId)) out.add(tr);
        }
    }

    private static void parseWebRemixAlbums(JSONObject root, ArrayList<IosgramMusicAlbum> out, int limit) {
        final HashSet<String> seen = new HashSet<>();
        for (IosgramMusicAlbum a : out) seen.add(a.albumId);
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        for (JSONObject r : renderers) {
            if (out.size() >= limit) break;
            final String bid = extractBrowseId(r);
            if (!bid.startsWith("MPREb_") || !seen.add(bid)) continue;
            final IosgramMusicAlbum al = parseAlbumItem(r, bid);
            if (al != null) out.add(al);
        }
    }

    private static void parseWebRemixPlaylists(JSONObject root, ArrayList<IosgramMusicAlbum> out, int limit) {
        final HashSet<String> seen = new HashSet<>();
        for (IosgramMusicAlbum p : out) seen.add(p.albumId);
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        for (JSONObject r : renderers) {
            if (out.size() >= limit) break;
            final String bid = extractBrowseId(r);
            if (!bid.startsWith("VL") || !seen.add(bid)) continue;
            final IosgramMusicAlbum pl = parsePlaylistItem(r, bid);
            if (pl != null) out.add(pl);
        }
    }

    private static void parseWebRemixArtists(JSONObject root, ArrayList<IosgramMusicArtist> out, int limit) {
        final HashSet<String> seen = new HashSet<>();
        for (IosgramMusicArtist a : out) seen.add(a.artistId);
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        for (JSONObject r : renderers) {
            if (out.size() >= limit) break;
            final String bid = extractBrowseId(r);
            if (!bid.startsWith("UC") || !seen.add(bid)) continue;
            final IosgramMusicArtist ar = parseArtistItem(r, bid);
            if (ar != null) out.add(ar);
        }
    }

    private static IosgramMusicAlbum parseAlbumItem(JSONObject r, String browseId) {
        final JSONArray cols = r.optJSONArray("flexColumns");
        if (cols == null || cols.length() == 0) return null;
        final String title = joinRuns(flexRuns(cols.optJSONObject(0)));
        if (TextUtils.isEmpty(title)) return null;
        String artist = "";
        String year = "";
        String releaseType = "";
        if (cols.length() > 1) {
            final JSONArray subRuns = flexRuns(cols.optJSONObject(1));
            if (subRuns != null) {
                for (int i = 0; i < subRuns.length(); i++) {
                    final JSONObject run = subRuns.optJSONObject(i);
                    final String txt = run != null ? run.optString("text", "").trim() : "";
                    if (txt.isEmpty() || "•".equals(txt) || "·".equals(txt)) continue;
                    if ("Album".equalsIgnoreCase(txt) || "Single".equalsIgnoreCase(txt) || "EP".equalsIgnoreCase(txt)) {
                        releaseType = txt;
                    } else if (txt.matches("(19|20)\\d{2}")) {
                        year = txt;
                    } else if (artist.isEmpty()) {
                        artist = txt;
                    }
                }
            }
        }
        final String thumb = extractMusicThumbnail(r.optJSONObject("thumbnail"));
        final IosgramMusicAlbum al = new IosgramMusicAlbum(
            ID, browseId, IosgramMusicAlbum.Kind.ALBUM, title, artist, year, thumb,
            "https://music.youtube.com/browse/" + browseId);
        if (!releaseType.isEmpty()) al.subtitle = releaseType;
        return al;
    }

    private static IosgramMusicAlbum parsePlaylistItem(JSONObject r, String browseId) {
        final JSONArray cols = r.optJSONArray("flexColumns");
        if (cols == null || cols.length() == 0) return null;
        final String title = joinRuns(flexRuns(cols.optJSONObject(0)));
        if (TextUtils.isEmpty(title)) return null;
        String author = "";
        int trackCount = 0;
        String extra = "";
        if (cols.length() > 1) {
            final JSONArray subRuns = flexRuns(cols.optJSONObject(1));
            if (subRuns != null) {
                for (int i = 0; i < subRuns.length(); i++) {
                    final JSONObject run = subRuns.optJSONObject(i);
                    final String txt = run != null ? run.optString("text", "").trim() : "";
                    if (txt.isEmpty() || "•".equals(txt) || "·".equals(txt) || "Playlist".equalsIgnoreCase(txt) || "Community playlist".equalsIgnoreCase(txt)) {
                        continue;
                    }
                    final String low = txt.toLowerCase(Locale.ROOT);
                    if (low.contains("song") || low.contains("track") || low.contains("трек") || low.contains("видео")) {
                        trackCount = YouTubeProvider.parseFirstInt(txt);
                    } else if (low.contains("view") || low.contains("просмотр")) {
                        extra = txt;
                    } else if (author.isEmpty()) {
                        author = txt;
                    }
                }
            }
        }
        final String thumb = extractMusicThumbnail(r.optJSONObject("thumbnail"));
        final IosgramMusicAlbum pl = new IosgramMusicAlbum(
            ID, browseId, IosgramMusicAlbum.Kind.PLAYLIST, title, author, "", thumb,
            "https://music.youtube.com/browse/" + browseId);
        pl.trackCount = trackCount;
        pl.subtitle = extra;
        return pl;
    }

    private static IosgramMusicArtist parseArtistItem(JSONObject r, String browseId) {
        final JSONArray cols = r.optJSONArray("flexColumns");
        if (cols == null || cols.length() == 0) return null;
        final String name = joinRuns(flexRuns(cols.optJSONObject(0)));
        if (TextUtils.isEmpty(name)) return null;
        String sub = "";
        if (cols.length() > 1) {
            sub = cleanSub(joinRuns(flexRuns(cols.optJSONObject(1))));
        }
        final String thumb = extractMusicThumbnail(r.optJSONObject("thumbnail"));
        return new IosgramMusicArtist(ID, browseId, name, sub, thumb, "https://music.youtube.com/channel/" + browseId);
    }

    private static void parseBrowseHeader(JSONObject root, IosgramMusicAlbum album) {
        final ArrayList<JSONObject> headers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveHeaderRenderer", headers);
        findObjectsByKey(root, "musicDetailHeaderRenderer", headers);
        if (headers.isEmpty()) return;
        final JSONObject h = headers.get(0);
        final String hTitle = joinRuns(optRuns(h.optJSONObject("title")));
        if (!TextUtils.isEmpty(hTitle)) album.title = hTitle;
        String hArtist = joinRuns(optRuns(h.optJSONObject("straplineTextOne")));
        final String sub = joinRuns(optRuns(h.optJSONObject("subtitle")));
        if (TextUtils.isEmpty(hArtist) && !TextUtils.isEmpty(sub)) {
            hArtist = extractArtistFromSub(sub);
        }
        if (!TextUtils.isEmpty(hArtist)) album.artist = hArtist;
        final String yr = extractYear(sub);
        if (!TextUtils.isEmpty(yr)) album.year = yr;
        final String secSub = joinRuns(optRuns(h.optJSONObject("secondSubtitle")));
        if (!TextUtils.isEmpty(secSub)) {
            album.subtitle = secSub;
            final Matcher sm = Pattern.compile("(\\d+)\\s+(?:song|track|трек)", Pattern.CASE_INSENSITIVE).matcher(secSub);
            if (sm.find()) {
                album.trackCount = YouTubeProvider.parseFirstInt(sm.group(1));
            }
        }
        final JSONObject descObj = h.optJSONObject("description");
        if (descObj != null) {
            final JSONObject shelf = descObj.optJSONObject("musicDescriptionShelfRenderer");
            final String d = shelf != null ? joinRuns(optRuns(shelf.optJSONObject("description"))) : joinRuns(optRuns(descObj));
            if (!TextUtils.isEmpty(d)) album.description = d;
        }
        final String hThumb = extractMusicThumbnail(h.optJSONObject("thumbnail"));
        if (!TextUtils.isEmpty(hThumb)) album.coverUrl = hThumb;
        if (album.albumId != null && album.albumId.startsWith("VL")) {
            album.kind = IosgramMusicAlbum.Kind.PLAYLIST;
        }
    }

    private static void collectMusicResponsiveItems(JSONObject root, IosgramMusicAlbum album) {
        final HashSet<String> seen = new HashSet<>();
        for (IosgramMusicTrack existing : album.tracks) seen.add(existing.trackId);
        final ArrayList<JSONObject> renderers = new ArrayList<>();
        findObjectsByKey(root, "musicResponsiveListItemRenderer", renderers);
        int num = album.tracks.size() + 1;
        for (JSONObject r : renderers) {
            final IosgramMusicTrack tr = parseResponsiveSong(r, album.isPlaylist() ? null : album.artist, album.isPlaylist() ? null : album.title);
            if (tr != null && seen.add(tr.trackId)) {
                if (TextUtils.isEmpty(tr.coverUrl)) tr.coverUrl = album.coverUrl;
                tr.trackNum = num++;
                album.tracks.add(tr);
            }
        }
    }

    private static IosgramMusicTrack parseResponsiveSong(JSONObject r, String fallbackArtist, String fallbackAlbum) {
        if (r == null) return null;
        String videoId = "";
        final JSONObject playlistData = r.optJSONObject("playlistItemData");
        if (playlistData != null) {
            videoId = playlistData.optString("videoId", "");
        }
        if (TextUtils.isEmpty(videoId)) {
            final ArrayList<JSONObject> watchEndpoints = new ArrayList<>();
            findObjectsByKey(r, "watchEndpoint", watchEndpoints);
            for (JSONObject we : watchEndpoints) {
                final String vid = we.optString("videoId", "");
                if (!TextUtils.isEmpty(vid)) {
                    videoId = vid;
                    break;
                }
            }
        }
        if (TextUtils.isEmpty(videoId)) return null;
        final JSONArray cols = r.optJSONArray("flexColumns");
        if (cols == null || cols.length() == 0) return null;
        final String title = joinRuns(flexRuns(cols.optJSONObject(0)));
        if (TextUtils.isEmpty(title)) return null;

        String artist = fallbackArtist != null ? fallbackArtist : "";
        String album = fallbackAlbum != null ? fallbackAlbum : "";
        int durationSec = 0;

        for (int c = 1; c < cols.length(); c++) {
            final JSONArray runs = flexRuns(cols.optJSONObject(c));
            if (runs == null) continue;
            for (int i = 0; i < runs.length(); i++) {
                final JSONObject run = runs.optJSONObject(i);
                if (run == null) continue;
                final String txt = run.optString("text", "").trim();
                if (txt.isEmpty() || "•".equals(txt) || "·".equals(txt) || "&".equals(txt) || ",".equals(txt)
                    || "Song".equalsIgnoreCase(txt) || "Video".equalsIgnoreCase(txt) || "Episode".equalsIgnoreCase(txt)) continue;
                final int parsedDur = parseColonDuration(txt);
                if (parsedDur > 0) {
                    durationSec = parsedDur;
                    continue;
                }
                final String low = txt.toLowerCase(Locale.ROOT);
                if (low.contains(" play") || low.contains(" view")) continue;
                final JSONObject nav = run.optJSONObject("navigationEndpoint");
                final JSONObject browse = nav != null ? nav.optJSONObject("browseEndpoint") : null;
                final String bid = browse != null ? browse.optString("browseId", "") : "";
                if (bid.startsWith("MPREb_")) {
                    album = txt;
                } else if (bid.startsWith("UC")) {
                    artist = artist.isEmpty() || artist.equals(fallbackArtist) ? txt : (artist + ", " + txt);
                } else if (artist.isEmpty()) {
                    artist = txt;
                }
            }
        }
        final JSONArray fixedCols = r.optJSONArray("fixedColumns");
        if (durationSec <= 0 && fixedCols != null && fixedCols.length() > 0) {
            final JSONObject fc = fixedCols.optJSONObject(0);
            final JSONObject fcRenderer = fc != null ? fc.optJSONObject("musicResponsiveListItemFixedColumnRenderer") : null;
            final String durTxt = fcRenderer != null ? joinRuns(optRuns(fcRenderer.optJSONObject("text"))) : "";
            final int d = parseColonDuration(durTxt);
            if (d > 0) durationSec = d;
        }
        final String thumb = extractMusicThumbnail(r.optJSONObject("thumbnail"));
        final IosgramMusicTrack tr = new IosgramMusicTrack(
            ID, videoId, title, artist, album, durationSec,
            thumb, "https://music.youtube.com/watch?v=" + videoId);
        tr.mimeType = "audio/mp4";
        return tr;
    }

    private static String cleanSub(String raw) {
        if (TextUtils.isEmpty(raw)) return "";
        return raw.replaceFirst("(?i)^(?:Artist|Song|Album|Playlist|Single|EP)\\s*[•·]\\s*", "").trim();
    }

    private static String extractArtistFromSub(String raw) {
        final String cleaned = cleanSub(raw);
        if (cleaned.isEmpty()) return "";
        final String[] parts = cleaned.split("[•·]");
        for (String p : parts) {
            final String t = p.trim();
            if (t.isEmpty() || t.matches("(19|20)\\d{2}") || parseColonDuration(t) > 0) continue;
            if ("Album".equalsIgnoreCase(t) || "Single".equalsIgnoreCase(t) || "EP".equalsIgnoreCase(t) || "Playlist".equalsIgnoreCase(t)) continue;
            return t;
        }
        return "";
    }

    private static String extractYear(String raw) {
        if (TextUtils.isEmpty(raw)) return "";
        final Matcher m = Pattern.compile("\\b(19|20)\\d{2}\\b").matcher(raw);
        return m.find() ? m.group() : "";
    }

    private static int extractDurationFromSub(String raw) {
        if (TextUtils.isEmpty(raw)) return 0;
        final Matcher m = Pattern.compile("\\b(\\d{1,2}:\\d{2}(?::\\d{2})?)\\b").matcher(raw);
        return m.find() ? parseColonDuration(m.group(1)) : 0;
    }

    static int parseColonDuration(String txt) {
        if (TextUtils.isEmpty(txt)) return 0;
        final String clean = txt.trim();
        if (!clean.matches("\\d{1,2}:\\d{2}(:\\d{2})?")) return 0;
        final String[] parts = clean.split(":");
        try {
            if (parts.length == 2) {
                return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
            } else if (parts.length == 3) {
                return Integer.parseInt(parts[0]) * 3600 + Integer.parseInt(parts[1]) * 60 + Integer.parseInt(parts[2]);
            }
        } catch (NumberFormatException ignore) {
        }
        return 0;
    }

    private static JSONArray flexRuns(JSONObject flexCol) {
        if (flexCol == null) return null;
        final JSONObject r = flexCol.optJSONObject("musicResponsiveListItemFlexColumnRenderer");
        return r != null ? optRuns(r.optJSONObject("text")) : null;
    }

    static JSONArray optRuns(JSONObject textObj) {
        return textObj != null ? textObj.optJSONArray("runs") : null;
    }

    static String joinRuns(JSONArray runs) {
        if (runs == null) return "";
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < runs.length(); i++) {
            final JSONObject r = runs.optJSONObject(i);
            if (r != null) sb.append(r.optString("text", ""));
        }
        return sb.toString().trim();
    }

    private static String extractMusicThumbnail(JSONObject thumbContainer) {
        if (thumbContainer == null) return null;
        final JSONObject mtr = thumbContainer.optJSONObject("musicThumbnailRenderer");
        final JSONObject inner = mtr != null ? mtr.optJSONObject("thumbnail") : thumbContainer;
        return bestThumbnail(inner);
    }

    static String bestThumbnail(JSONObject inner) {
        if (inner == null) return null;
        final JSONArray arr = inner.optJSONArray("thumbnails");
        if (arr == null || arr.length() == 0) return null;
        final JSONObject last = arr.optJSONObject(arr.length() - 1);
        String url = last != null ? last.optString("url", null) : null;
        if (url != null && url.contains("=w") && url.contains("-h")) {
            url = url.replaceAll("=w\\d+-h\\d+[^&]*", "=w600-h600-l90-rj");
        }
        return url;
    }

    static void findObjectsByKey(Object node, String targetKey, ArrayList<JSONObject> out) {
        if (node instanceof JSONObject) {
            final JSONObject obj = (JSONObject) node;
            if (obj.has(targetKey)) {
                final JSONObject match = obj.optJSONObject(targetKey);
                if (match != null) out.add(match);
            }
            final Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                final String k = keys.next();
                if (!targetKey.equals(k)) {
                    findObjectsByKey(obj.opt(k), targetKey, out);
                }
            }
        } else if (node instanceof JSONArray) {
            final JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) {
                findObjectsByKey(arr.opt(i), targetKey, out);
            }
        }
    }
}
