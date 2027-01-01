package org.telegram.ui.iosgram.assistant;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.FileLog;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramDpiBypass;
import org.telegram.ui.iosgram.IosgramHttp;
import org.telegram.ui.iosgram.music.IosgramMusicProvider;
import org.telegram.ui.iosgram.music.IosgramMusicProviders;
import org.telegram.ui.iosgram.music.IosgramMusicStream;
import org.telegram.ui.iosgram.music.IosgramMusicTrack;
import org.telegram.ui.iosgram.music.YouTubeMusicProvider;
import org.telegram.ui.iosgram.music.YouTubeProvider;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Local, proxy/ByeDPI-aware media link downloader & {@code song.link} resolver (zero AI tokens,
 * no required third-party backend).
 *
 * <p>All network requests route through {@link IosgramHttp#open(String, int, int)} so Music Proxy,
 * SOCKS5/HTTP proxy, and ByeDPI apply uniformly. Supports:
 * <ul>
 *   <li>Direct media URLs (mp4/webm/mov/mp3/m4a/ogg/opus/jpg/png/webp/gif)</li>
 *   <li>YouTube &amp; YouTube Music audio AND video (via {@link YouTubeMusicProvider}'s multi-profile
 *       InnerTube resolver + Piped fallback; adaptive H.264 + AAC muxed locally via {@link MediaMuxer})</li>
 *   <li>Built-in music providers (SoundCloud, Yandex Music, VK Music, Audius, Bandcamp) using their
 *       saved tokens from Music Sources (plus public {@code og:title} cross-provider lookup for VK when no token is set)</li>
 *   <li>VK Video / Clip public HTML (m.vk.com / vkvideo.ru)</li>
 *   <li>X / Twitter official public syndication embed ({@code cdn.syndication.twimg.com})</li>
 *   <li>TikTok public HTML ({@code __UNIVERSAL_DATA_FOR_REHYDRATION__} with session cookies)</li>
 *   <li>Reddit JSON (with {@code DASH_AUDIO} muxed locally via {@link MediaMuxer})</li>
 *   <li>Instagram {@code /embed/captioned/} public HTML, Pinterest, and generic JSON-LD / OpenGraph video</li>
 *   <li>Optional user-configured self-hosted Cobalt API URL</li>
 * </ul>
 * Telegram post links ({@code t.me/...}) are detected here and downloaded natively over MTProto in
 * {@link IosgramAssistantEngine}.
 */
public final class IosgramAssistantDownloader {

    private static final long MAX_DOWNLOAD_BYTES = 85L * 1024L * 1024L;
    private static final String MOBILE_CHROME_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Mobile Safari/537.36";

    private static final Pattern TG_POST_RE = Pattern.compile(
        "(?i)^https?://(?:t\\.me|telegram\\.me)/(?:(?:c/(\\d+))|([a-zA-Z0-9_]{3,}))/(\\d+)(?:[/?#].*)?$");
    private static final Pattern X_STATUS_RE = Pattern.compile(
        "(?i)^https?://(?:www\\.|mobile\\.)?(?:x\\.com|twitter\\.com)/[^/]+/status/(\\d+)");
    private static final Pattern IG_POST_RE = Pattern.compile(
        "(?i)^https?://(?:www\\.|m\\.)?instagram\\.com/(reel|reels|p|tv)/([A-Za-z0-9_-]+)");
    private static final Pattern OG_VIDEO = Pattern.compile(
        "(?i)(?:property|name)=[\"']og:video(?::secure_url|:url)?[\"'][^>]*content=[\"']([^\"']+)[\"']");
    private static final Pattern OG_VIDEO_REV = Pattern.compile(
        "(?i)content=[\"']([^\"']+)[\"'][^>]*(?:property|name)=[\"']og:video(?::secure_url|:url)?[\"']");
    private static final Pattern OG_IMAGE = Pattern.compile(
        "(?i)(?:property|name)=[\"']og:image(?::secure_url)?[\"'][^>]*content=[\"']([^\"']+)[\"']");
    private static final Pattern OG_TITLE = Pattern.compile(
        "(?i)(?:property|name)=[\"']og:title[\"'][^>]*content=[\"']([^\"']+)[\"']");
    private static final Pattern JSON_CONTENT_URL = Pattern.compile(
        "\"(?:contentUrl|video_url)\"\\s*:\\s*\"(https?:\\\\?/\\\\?/[^\"]+\\.mp4[^\"]*)\"");
    private static final Pattern VIDEO_SRC_RE = Pattern.compile(
        "(?i)<(?:video|source)[^>]+src=[\"'](https?://[^\"']+\\.mp4[^\"']*)[\"']");
    private static final Pattern PIN_VIDEO_RE = Pattern.compile(
        "(https://v\\d*\\.pinimg\\.com/videos/mc/720p/[^\"'\\\\\\s]+\\.mp4)");
    private static final Pattern VK_MP4_RE = Pattern.compile(
        "\"(?:mp4_1080|mp4_720|mp4_480|mp4_360|mp4_240)\"\\s*:\\s*\"(https?:\\\\?/\\\\?/[^\"]+)\"");
    private static final Pattern TT_REHYDRATION_RE = Pattern.compile(
        "(?is)<script[^>]+id=[\"']__UNIVERSAL_DATA_FOR_REHYDRATION__[\"'][^>]*>(.*?)</script>");

    private IosgramAssistantDownloader() {
    }

    public static final class DownloadResult {
        public final File file;
        public final int mediaType;
        public final boolean isAudio;
        public final String title;
        public final String artist;
        public final String note;
        public final String error;
        /** Optional UI hint on failure: "byedpi", "music_sources", "cobalt", or "". */
        public final String actionHint;

        public DownloadResult(File file, int mediaType, String title, String artist, String note, String error, String actionHint) {
            this.file = file;
            this.mediaType = mediaType;
            this.isAudio = mediaType == IosgramAssistantModels.MEDIA_AUDIO;
            this.title = title == null ? "" : title;
            this.artist = artist == null ? "" : artist;
            this.note = note == null ? "" : note;
            this.error = error == null ? "" : error;
            this.actionHint = actionHint == null ? "" : actionHint;
        }

        static DownloadResult ok(File file, int mediaType, String title, String artist, String note) {
            return new DownloadResult(file, mediaType, title, artist, note, "", "");
        }

        static DownloadResult fail(boolean audioOnly, String error, String actionHint) {
            return new DownloadResult(null, audioOnly ? IosgramAssistantModels.MEDIA_AUDIO : IosgramAssistantModels.MEDIA_VIDEO,
                "", "", "", error, actionHint);
        }
    }

    /** Returns {@code [channelIdOrEmpty, usernameOrEmpty, msgId]} if {@code url} is a Telegram post link, else null. */
    public static String[] parseTelegramPostUrl(String url) {
        if (TextUtils.isEmpty(url)) return null;
        final Matcher m = TG_POST_RE.matcher(url.trim());
        if (!m.matches()) return null;
        final String chanId = m.group(1) == null ? "" : m.group(1);
        final String user = m.group(2) == null ? "" : m.group(2);
        final String msgId = m.group(3) == null ? "" : m.group(3);
        if (msgId.isEmpty() || (chanId.isEmpty() && user.isEmpty())) return null;
        if ("addstickers".equalsIgnoreCase(user) || "addemoji".equalsIgnoreCase(user)
            || "joinchat".equalsIgnoreCase(user) || "proxy".equalsIgnoreCase(user)
            || "socks".equalsIgnoreCase(user) || "share".equalsIgnoreCase(user)
            || "s".equalsIgnoreCase(user)) {
            return null;
        }
        return new String[]{chanId, user, msgId};
    }

    public static boolean isTelegramPostUrl(String url) {
        return parseTelegramPostUrl(url) != null;
    }

    public static boolean looksLikeMediaUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        if (isTelegramPostUrl(url)) return true;
        final String u = url.toLowerCase(Locale.US);
        return u.contains("youtube.com/") || u.contains("youtu.be/") || u.contains("music.youtube.com/")
            || u.contains("soundcloud.com/") || u.contains("music.yandex.")
            || u.contains("vk.com/audio") || u.contains("vk.ru/audio")
            || u.contains("vk.com/music/") || u.contains("vk.ru/music/")
            || u.contains("vk.com/video") || u.contains("vk.ru/video")
            || u.contains("vk.com/clip") || u.contains("vk.ru/clip") || u.contains("vkvideo.ru/")
            || u.contains("audius.co/") || u.contains("bandcamp.com/")
            || u.contains("tiktok.com/") || u.contains("vm.tiktok.com/") || u.contains("vt.tiktok.com/")
            || u.contains("instagram.com/") || u.contains("reddit.com/") || u.contains("v.redd.it/")
            || u.contains("twitter.com/") || u.contains("x.com/") || u.contains("pin.it/") || u.contains("pinterest.com/")
            || u.contains("spotify.com/") || u.contains("music.apple.com/")
            || u.matches(".*\\.(mp4|webm|mov|mp3|m4a|ogg|opus|jpg|jpeg|png|webp|gif)(\\?.*)?$");
    }

    public static boolean isMusicPlatformUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String u = url.toLowerCase(Locale.US);
        return u.contains("spotify.com/track") || u.contains("music.apple.com/") || u.contains("music.yandex.")
            || u.contains("music.youtube.com/") || u.contains("soundcloud.com/") || u.contains("deezer.com/")
            || u.contains("tidal.com/") || u.contains("song.link/") || u.contains("odesli.co/");
    }

    /** Looks up a universal {@code song.link} card with links across Spotify, Apple, Yandex, YouTube, SoundCloud. */
    public static String lookupSongLink(String trackUrl) {
        try {
            final String api = "https://api.song.link/v1-alpha.1/links?url=" + URLEncoder.encode(trackUrl.trim(), "UTF-8");
            final IosgramHttp.HttpResult res = IosgramHttp.getWithHeaders(api, null, 12_000, 256 * 1024);
            final String raw = (res != null && res.isOk()) ? res.body : "";
            if (TextUtils.isEmpty(raw)) return null;
            final JSONObject jo = new JSONObject(raw);
            final String pageUrl = jo.optString("pageUrl", "");
            String title = "";
            String artist = "";
            final JSONObject entities = jo.optJSONObject("entitiesByUniqueId");
            if (entities != null) {
                final Iterator<String> it = entities.keys();
                while (it.hasNext()) {
                    final JSONObject e = entities.optJSONObject(it.next());
                    if (e != null && !TextUtils.isEmpty(e.optString("title"))) {
                        title = e.optString("title");
                        artist = e.optString("artistName", "");
                        break;
                    }
                }
            }
            final JSONObject links = jo.optJSONObject("linksByPlatform");
            final StringBuilder sb = new StringBuilder();
            if (!title.isEmpty()) {
                sb.append("**").append(artist.isEmpty() ? title : artist + " — " + title).append("**\n\n");
            }
            if (!pageUrl.isEmpty()) {
                sb.append("[").append(IosgramConfig.t("Открыть общую страницу song.link", "Open song.link page")).append("](").append(pageUrl).append(")\n");
            }
            final String[][] platforms = {
                {"yandex", "Яндекс Музыка"},
                {"spotify", "Spotify"},
                {"appleMusic", "Apple Music"},
                {"youtubeMusic", "YouTube Music"},
                {"youtube", "YouTube"},
                {"soundcloud", "SoundCloud"},
                {"deezer", "Deezer"}
            };
            if (links != null) {
                for (String[] pf : platforms) {
                    final JSONObject po = links.optJSONObject(pf[0]);
                    if (po != null && !TextUtils.isEmpty(po.optString("url"))) {
                        sb.append("- [").append(pf[1]).append("](").append(po.optString("url")).append(")\n");
                    }
                }
            }
            return sb.toString().trim();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    /** Downloads audio, video, or image from {@code rawUrl} (blocking; call off UI thread). */
    public static DownloadResult download(String rawUrl, boolean audioOnly) {
        if (TextUtils.isEmpty(rawUrl)) return DownloadResult.fail(audioOnly, "Empty URL", "");
        final String url = rawUrl.trim();
        final String low = url.toLowerCase(Locale.US);
        final ArrayList<String> diags = new ArrayList<>();

        // 1. Optional user-configured Cobalt instance (handles YouTube/TikTok/Instagram/X/VK/etc.)
        final String cobalt = IosgramAssistantConfig.getCobaltUrl();
        if (!TextUtils.isEmpty(cobalt) && !isDirectMediaUrl(low)) {
            final DownloadResult cr = tryCobalt(cobalt, url, audioOnly, diags);
            if (cr != null && cr.file != null) return cr;
        }

        // 2. Direct media file URL
        if (isDirectMediaUrl(low)) {
            final boolean isAud = low.matches(".*\\.(mp3|m4a|ogg|opus)(\\?.*)?$");
            final boolean isImg = low.matches(".*\\.(jpg|jpeg|png|webp|gif)(\\?.*)?$");
            final String ext = extractExt(low, isAud ? "mp3" : (isImg ? "jpg" : "mp4"));
            final String[] err = new String[1];
            final File f = fetchToFile(url, null, false, "dl_" + System.currentTimeMillis() + "." + ext, MAX_DOWNLOAD_BYTES, err);
            if (f != null) {
                final int mt = isAud ? IosgramAssistantModels.MEDIA_AUDIO
                    : (isImg ? IosgramAssistantModels.MEDIA_IMAGE : IosgramAssistantModels.MEDIA_VIDEO);
                return DownloadResult.ok(f, mt, guessTitleFromUrl(url), "", "");
            }
            return DownloadResult.fail(audioOnly,
                IosgramConfig.t("Не удалось скачать прямой файл", "Failed to download direct file")
                    + formatErrSuffix(err[0]),
                "");
        }

        // 3. YouTube & YouTube Music (direct local InnerTube audio + video with local MediaMuxer)
        final String ytId = (low.contains("youtube.com/") || low.contains("youtu.be/"))
            ? YouTubeMusicProvider.extractVideoId(url) : null;
        if (!TextUtils.isEmpty(ytId)) {
            return downloadYouTube(ytId, low.contains("music.youtube.com/"), audioOnly, diags);
        }

        // 4. Built-in iOSgram music providers (SoundCloud, Yandex, VK, Audius, Bandcamp) WITH real saved tokens
        String authErrMsg = null;
        try {
            for (IosgramMusicProvider provider : IosgramMusicProviders.all()) {
                if (provider == null) continue;
                final String pid = provider.id();
                if (YouTubeProvider.ID.equals(pid) || YouTubeMusicProvider.ID.equals(pid)) continue;
                if (!provider.canResolveUrl(url)) continue;
                final String token = IosgramMusicProviders.getToken(pid);
                try {
                    final IosgramMusicProvider.SearchPage page = provider.resolveUrl(url, token);
                    if (page == null || page.tracks == null || page.tracks.isEmpty()) {
                        diags.add(provider.displayName() + ": пустой ответ");
                        continue;
                    }
                    final IosgramMusicTrack track = page.tracks.get(0);
                    final IosgramMusicStream stream = provider.resolveStream(track, token);
                    if (stream == null || TextUtils.isEmpty(stream.streamUrl)) {
                        diags.add(provider.displayName() + ": нет прямой ссылки на поток");
                        continue;
                    }
                    if (stream.isHls) {
                        diags.add(provider.displayName() + ": только HLS (.m3u8)");
                        continue;
                    }
                    final String ext = (stream.mimeType != null && stream.mimeType.contains("mpeg")) ? "mp3"
                        : (stream.mimeType != null && stream.mimeType.contains("webm")) ? "webm"
                        : "m4a";
                    final String safe = IosgramAssistantFonts.sanitizeFilename(track.title, "track");
                    final String[] err = new String[1];
                    final File f = fetchToFile(stream.streamUrl, stream.headers, stream.omitDefaultUserAgent,
                        safe + "_" + (System.currentTimeMillis() % 10000) + "." + ext, MAX_DOWNLOAD_BYTES, err);
                    if (f != null) {
                        return DownloadResult.ok(f, IosgramAssistantModels.MEDIA_AUDIO, track.title, track.artist, provider.displayName());
                    }
                    diags.add(provider.displayName() + ": " + (err[0] == null ? "ошибка загрузки" : err[0]));
                } catch (IosgramMusicProvider.AuthException ae) {
                    authErrMsg = ae.getMessage();
                    diags.add(provider.displayName() + ": нужен токен");
                    // For VK audio without a token, attempt public og:title -> cross-provider search
                    if ("vk".equals(pid) && TextUtils.isEmpty(token)) {
                        final DownloadResult alt = tryVkPublicCrossLookup(url, diags);
                        if (alt != null && alt.file != null) return alt;
                    }
                } catch (Throwable pe) {
                    diags.add(provider.displayName() + ": " + shortErr(pe));
                    FileLog.e(pe);
                }
            }
        } catch (Throwable e) {
            diags.add("music: " + shortErr(e));
            FileLog.e(e);
        }

        if (!TextUtils.isEmpty(authErrMsg)) {
            return DownloadResult.fail(true,
                IosgramConfig.t(
                    authErrMsg + "\n\nДобавь токен в **Настройки -> Источники музыки** и повтори.",
                    authErrMsg + "\n\nAdd your token in **Settings -> Music Sources** and retry."
                ) + formatDiags(diags),
                "music_sources");
        }

        // 5. VK Video / VK Clip public page
        if (low.contains("vk.com/video") || low.contains("vk.ru/video")
            || low.contains("vk.com/clip") || low.contains("vk.ru/clip") || low.contains("vkvideo.ru/")) {
            final DownloadResult vr = tryVkVideo(url, diags);
            if (vr != null && vr.file != null) return vr;
        }

        // 6. X / Twitter via official public syndication endpoint (no third-party server)
        final Matcher xm = X_STATUS_RE.matcher(url);
        if (xm.find()) {
            final DownloadResult xr = tryXSyndication(xm.group(1), diags);
            if (xr != null && xr.file != null) return xr;
        }

        // 7. TikTok public page (__UNIVERSAL_DATA_FOR_REHYDRATION__ + session cookie)
        if (low.contains("tiktok.com/")) {
            final DownloadResult tr = tryTikTok(url, diags);
            if (tr != null && tr.file != null) return tr;
        }

        // 8. Reddit JSON (+ local DASH audio muxing)
        if (low.contains("reddit.com/") || low.contains("v.redd.it/")) {
            final DownloadResult rr = tryReddit(url, diags);
            if (rr != null && rr.file != null) return rr;
        }

        // 9. Instagram public /embed/captioned/ HTML
        final Matcher igm = IG_POST_RE.matcher(url);
        if (igm.find()) {
            final DownloadResult ir = tryInstagramEmbed(igm.group(1), igm.group(2), diags);
            if (ir != null && ir.file != null) return ir;
        }

        // 10. Pinterest & generic public JSON-LD / OpenGraph video (or Pinterest image)
        final DownloadResult gr = tryGenericPage(url, low.contains("pinterest.com/") || low.contains("pin.it/"), diags);
        if (gr != null && gr.file != null) return gr;

        // Build honest failure message with real hint
        final String joined = TextUtils.join("; ", diags);
        final String joinedLow = joined.toLowerCase(Locale.US);
        final boolean strictBlocked = joinedLow.contains("blocked external http") || joinedLow.contains("mtproto");
        final boolean netFail = joinedLow.contains("timeout") || joinedLow.contains("socket") || joinedLow.contains("ssl")
            || joinedLow.contains("reset") || joinedLow.contains("unknownhost") || joinedLow.contains("connect");
        final boolean noBypass = !IosgramDpiBypass.isByeDpiActive() && !IosgramDpiBypass.isSystemVpnActive();

        final String msg;
        final String hint;
        if (strictBlocked) {
            msg = IosgramConfig.t(
                "Включён строгий режим MTProto — внешние HTTP-загрузки заблокированы настройками прокси.",
                "Strict MTProto mode is enabled — external HTTP downloads are blocked."
            );
            hint = "";
        } else if (netFail && noBypass && (low.contains("instagram.com") || low.contains("x.com") || low.contains("twitter.com") || low.contains("tiktok.com") || low.contains("soundcloud.com") || low.contains("youtu"))) {
            msg = IosgramConfig.t(
                "Не удалось подключиться к сайту — в РФ он может быть заблокирован или замедлен. Включи **ByeDPI** или **VPN** и повтори.",
                "Could not reach the site — enable **ByeDPI** or **VPN** and try again."
            );
            hint = "byedpi";
        } else {
            msg = IosgramConfig.t(
                "Не удалось вытащить медиа локально с этой страницы (сайт может требовать вход, капчу или отдавать только защищённый поток). "
                    + "Можно попробовать включить **ByeDPI/VPN**, прислать прямую ссылку на `.mp4`/`.mp3`, либо указать свой **Cobalt URL** в настройках ИИ.",
                "Could not extract media locally from this page (login wall, captcha, or protected stream). "
                    + "Try enabling **ByeDPI/VPN**, paste a direct `.mp4`/`.mp3` link, or configure a custom **Cobalt URL**."
            );
            hint = "cobalt";
        }
        return DownloadResult.fail(audioOnly, msg + formatDiags(diags), hint);
    }

    // ---- YouTube (audio + video with local MediaMuxer) ----

    private static DownloadResult downloadYouTube(String videoId, boolean isMusicUrl, boolean audioOnly, List<String> diags) {
        final String token = IosgramMusicProviders.getToken(isMusicUrl ? YouTubeMusicProvider.ID : YouTubeProvider.ID);
        final java.util.HashSet<String> skipClients = new java.util.HashSet<>();
        YouTubeMusicProvider.YouTubeMedia lastMedia = null;
        String title = "YouTube " + videoId;
        String author = "";

        // Try up to 3 resolved client profiles (e.g. if VR1.65 returns 403 or IOSP0.10 stalls on ByeDPI, move on to next)
        for (int round = 0; round < 3; round++) {
            final YouTubeMusicProvider.YouTubeMedia m =
                YouTubeMusicProvider.resolveYouTubeMediaForDownload(videoId, token, audioOnly, skipClients);
            lastMedia = m;
            if (!m.title.isEmpty()) title = m.title;
            if (!m.author.isEmpty()) author = m.author;
            final String safe = IosgramAssistantFonts.sanitizeFilename(title, "yt_" + videoId);
            final String uid = uniqueTag();
            final String cid = m.clientId.isEmpty() ? "local" : m.clientId;
            if (!m.hasPlayable(audioOnly)) {
                break;
            }
            if (!m.clientId.isEmpty()) skipClients.add(m.clientId);

            if (audioOnly) {
                if (!m.audioUrl.isEmpty()) {
                    final String ext = m.audioMime.contains("webm") ? "webm" : "m4a";
                    final String[] err = new String[1];
                    final File f = fetchToFile(m.audioUrl, m.headers, m.omitDefaultUserAgent, safe + "_" + uid + "." + ext, MAX_DOWNLOAD_BYTES, err);
                    if (f != null) {
                        return DownloadResult.ok(f, IosgramAssistantModels.MEDIA_AUDIO, title, author, "YouTube (" + cid + ")");
                    }
                    diags.add(cid + " aud: " + err[0]);
                }
                if (!m.muxedUrl.isEmpty()) {
                    final String[] err = new String[1];
                    final File dl = fetchToFile(m.muxedUrl, m.headers, m.omitDefaultUserAgent, "tmp_ytm_" + uid + ".mp4", MAX_DOWNLOAD_BYTES, err);
                    if (dl != null) {
                        final File m4a = new File(IosgramAssistantConfig.mediaDir(), safe + "_" + uid + ".m4a");
                        if (extractSingleTrack(dl, m4a, "audio/")) {
                            dl.delete();
                            return DownloadResult.ok(m4a, IosgramAssistantModels.MEDIA_AUDIO, title, author, "YouTube (M4A)");
                        }
                        m4a.delete();
                        return DownloadResult.ok(dl, IosgramAssistantModels.MEDIA_AUDIO, title, author, "YouTube");
                    }
                    diags.add(cid + " mux: " + err[0]);
                }
            } else {
                // Prefer adaptive H.264 MP4 + AAC M4A muxed locally into crisp 720p/1080p MP4
                if (!m.videoUrl.isEmpty() && !m.audioUrl.isEmpty()) {
                    final String[] ev = new String[1];
                    final String[] ea = new String[1];
                    final File vTmp = fetchToFile(m.videoUrl, m.headers, m.omitDefaultUserAgent, "tmp_ytv_" + uid + ".mp4", 66L * 1024L * 1024L, ev);
                    final File aTmp = vTmp != null
                        ? fetchToFile(m.audioUrl, m.headers, m.omitDefaultUserAgent, "tmp_yta_" + uid + ".m4a", 22L * 1024L * 1024L, ea)
                        : null;
                    if (vTmp != null && aTmp != null) {
                        final File out = new File(IosgramAssistantConfig.mediaDir(), safe + "_" + uid + ".mp4");
                        final boolean muxed = muxMp4Tracks(vTmp, aTmp, out);
                        vTmp.delete();
                        aTmp.delete();
                        if (muxed && out.length() > 1024L) {
                            final String q = m.height > 0 ? (m.height + "p MP4") : "MP4";
                            return DownloadResult.ok(out, IosgramAssistantModels.MEDIA_VIDEO, title, author,
                                "YouTube " + q + " (" + IosgramConfig.t("локально", "local") + ")");
                        }
                        if (out.exists()) out.delete();
                        diags.add(cid + " MediaMuxer fail");
                    } else {
                        if (vTmp != null) vTmp.delete();
                        if (aTmp != null) aTmp.delete();
                        diags.add(cid + " DASH: v=" + ev[0] + ", a=" + ea[0]);
                    }
                }
                // Fallback to progressive muxed MP4 (itag 22 / 18)
                if (!m.muxedUrl.isEmpty()) {
                    final String[] err = new String[1];
                    final File f = fetchToFile(m.muxedUrl, m.headers, m.omitDefaultUserAgent, safe + "_" + uid + ".mp4", MAX_DOWNLOAD_BYTES, err);
                    if (f != null) {
                        final String q = m.height > 0 ? (m.height + "p MP4") : "MP4";
                        return DownloadResult.ok(f, IosgramAssistantModels.MEDIA_VIDEO, title, author, "YouTube " + q);
                    }
                    diags.add(cid + " mux: " + err[0]);
                }
            }
            if ("PIPED".equals(m.clientId) || m.clientId.isEmpty()) break;
        }

        final YouTubeMusicProvider.YouTubeMedia m = lastMedia != null ? lastMedia : new YouTubeMusicProvider.YouTubeMedia();
        if (!m.error.isEmpty()) diags.add("YT: " + m.error);
        if (!m.trail.isEmpty()) diags.add(m.trail.length() > 140 ? m.trail.substring(0, 140) + "..." : m.trail);

        final boolean strict = m.error.toLowerCase(Locale.US).contains("blocked external http")
            || m.trail.toLowerCase(Locale.US).contains("blocked");
        final boolean byeOn = IosgramDpiBypass.isByeDpiActive();
        final boolean noBypass = !byeOn && !IosgramDpiBypass.isSystemVpnActive();
        final boolean netIssue = m.hasNetworkError || m.trail.contains("NET_") || m.trail.contains("PROBE_0") || m.trail.contains("vd=none");
        if (strict) {
            return DownloadResult.fail(audioOnly,
                IosgramConfig.t("Строгий режим MTProto блокирует прямое подключение к YouTube.",
                    "Strict MTProto mode is blocking YouTube requests.") + formatDiags(diags), "");
        }
        if (netIssue && noBypass) {
            return DownloadResult.fail(audioOnly,
                IosgramConfig.t(
                    "Не удалось подключиться к YouTube (таймаут/сброс — вероятно, ТСПУ). "
                        + "Включи **ByeDPI** (или системный **VPN** / прокси для музыки) и попробуй снова.",
                    "Could not reach YouTube (timeout/reset). Enable **ByeDPI** or **VPN** and retry."
                ) + formatDiags(diags), "byedpi");
        }
        return DownloadResult.fail(audioOnly,
            IosgramConfig.t(
                "Не удалось получить поток YouTube для `" + videoId + "`"
                    + (m.error.isEmpty() ? "" : (": " + m.error))
                    + ". Если включён ByeDPI — попробуй сменить пресет (или повторить), включить VPN или добавить Cookie в **Источники музыки -> YouTube**.",
                "Could not resolve YouTube stream for `" + videoId + "`"
                    + (m.error.isEmpty() ? "" : (": " + m.error)) + "."
            ) + formatDiags(diags), byeOn ? "byedpi" : "music_sources");
    }

    // ---- VK public og:title cross-provider fallback (when user has no VK token) ----

    private static DownloadResult tryVkPublicCrossLookup(String url, List<String> diags) {
        try {
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", MOBILE_CHROME_UA);
            final IosgramHttp.HttpResult hr = IosgramHttp.getWithHeaders(url, h, 8_000, 196 * 1024);
            if (hr == null || !hr.isOk() || TextUtils.isEmpty(hr.body)) return null;
            final Matcher tm = OG_TITLE.matcher(hr.body);
            if (!tm.find()) return null;
            String raw = unescapeHtml(tm.group(1)).replace("| ВКонтакте", "").replace("| VK", "").trim();
            if (raw.isEmpty() || "VK".equalsIgnoreCase(raw) || "ВКонтакте".equalsIgnoreCase(raw)
                || raw.toLowerCase(Locale.US).contains("log in") || raw.toLowerCase(new Locale("ru")).contains("вход")) {
                return null;
            }
            diags.add("VK og:title=" + raw);
            final String[] fallbackProviders = {"soundcloud", "audius", "youtube", "bandcamp"};
            for (String pid : fallbackProviders) {
                final IosgramMusicProvider p = IosgramMusicProviders.get(pid);
                if (p == null) continue;
                try {
                    final String tok = IosgramMusicProviders.getToken(pid);
                    final IosgramMusicProvider.SearchPage sp = p.search(raw, 3, tok);
                    if (sp == null || sp.tracks == null || sp.tracks.isEmpty()) continue;
                    final IosgramMusicTrack tr = sp.tracks.get(0);
                    final IosgramMusicStream st = p.resolveStream(tr, tok);
                    if (st == null || TextUtils.isEmpty(st.streamUrl) || st.isHls) continue;
                    final String ext = (st.mimeType != null && st.mimeType.contains("mpeg")) ? "mp3"
                        : (st.mimeType != null && st.mimeType.contains("webm")) ? "webm" : "m4a";
                    final String safe = IosgramAssistantFonts.sanitizeFilename(tr.title, "track");
                    final File f = fetchToFile(st.streamUrl, st.headers, st.omitDefaultUserAgent,
                        safe + "_" + (System.currentTimeMillis() % 10000) + "." + ext, MAX_DOWNLOAD_BYTES, new String[1]);
                    if (f != null) {
                        return DownloadResult.ok(f, IosgramAssistantModels.MEDIA_AUDIO, tr.title, tr.artist,
                            IosgramConfig.t("найдено в " + p.displayName() + " по названию «" + raw + "» (токен VK не задан)",
                                "found on " + p.displayName() + " by title \"" + raw + "\" (no VK token)"));
                    }
                } catch (Throwable ignore) {}
            }
        } catch (Throwable ignore) {}
        return null;
    }

    // ---- VK Video / Clip public HTML ----

    private static DownloadResult tryVkVideo(String url, List<String> diags) {
        try {
            final String mob = url.replace("://vk.com/", "://m.vk.com/").replace("://vk.ru/", "://m.vk.ru/");
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", MOBILE_CHROME_UA);
            final IosgramHttp.HttpResult hr = IosgramHttp.getWithHeaders(mob, h, 10_000, 512 * 1024);
            if (hr == null || !hr.isOk() || TextUtils.isEmpty(hr.body)) {
                diags.add("VK Video: HTTP " + (hr == null ? 0 : hr.code));
                return null;
            }
            final String html = hr.body;
            String best = null;
            int bestRank = -1;
            final Matcher m = VK_MP4_RE.matcher(html);
            while (m.find()) {
                final String whole = m.group(0);
                final int rank = whole.contains("720") ? 4 : (whole.contains("1080") ? 3 : (whole.contains("480") ? 2 : (whole.contains("360") ? 1 : 0)));
                if (rank > bestRank) {
                    bestRank = rank;
                    best = m.group(1).replace("\\/", "/");
                }
            }
            if (TextUtils.isEmpty(best)) {
                final Matcher sm = VIDEO_SRC_RE.matcher(html);
                if (sm.find()) best = unescapeHtml(sm.group(1));
            }
            if (!TextUtils.isEmpty(best)) {
                final String title = extractOgTitle(html, "vk_video");
                final String[] err = new String[1];
                final File f = fetchToFile(best, h, false, IosgramAssistantFonts.sanitizeFilename(title, "vk") + "_" + (System.currentTimeMillis() % 10000) + ".mp4", MAX_DOWNLOAD_BYTES, err);
                if (f != null) return DownloadResult.ok(f, IosgramAssistantModels.MEDIA_VIDEO, title, "VK", "VK Video");
                diags.add("VK Video dl: " + err[0]);
            } else {
                diags.add("VK Video: нет публичного MP4 (возможно нужен вход или только HLS)");
            }
        } catch (Throwable e) {
            diags.add("VK Video: " + shortErr(e));
        }
        return null;
    }

    // ---- X / Twitter official public syndication API ----

    private static DownloadResult tryXSyndication(String tweetId, List<String> diags) {
        try {
            final long idNum = Long.parseLong(tweetId);
            final double v = (idNum / 1e15) * Math.PI;
            final String token = toBase36Token(v);
            final String api = "https://cdn.syndication.twimg.com/tweet-result?id=" + tweetId + "&lang=en&token=" + token;
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", MOBILE_CHROME_UA);
            h.put("Origin", "https://platform.twitter.com");
            h.put("Referer", "https://platform.twitter.com/");
            final IosgramHttp.HttpResult hr = IosgramHttp.getWithHeaders(api, h, 10_000, 512 * 1024);
            if (hr == null || !hr.isOk() || TextUtils.isEmpty(hr.body)) {
                diags.add("X: HTTP " + (hr == null ? 0 : hr.code) + (hr != null && hr.error != null ? " " + hr.error : ""));
                return null;
            }
            final JSONObject root = new JSONObject(hr.body);
            final String text = root.optString("text", "").replaceAll("\\s+", " ").trim();
            final String title = text.isEmpty() ? ("x_" + tweetId) : (text.length() > 60 ? text.substring(0, 60) : text);
            final JSONObject user = root.optJSONObject("user");
            final String author = user != null ? ("@" + user.optString("screen_name", "x")) : "X";
            final JSONArray media = root.optJSONArray("mediaDetails");
            if (media != null && media.length() > 0) {
                for (int i = 0; i < media.length(); i++) {
                    final JSONObject item = media.optJSONObject(i);
                    if (item == null) continue;
                    final JSONObject vi = item.optJSONObject("video_info");
                    if (vi != null) {
                        final JSONArray vars = vi.optJSONArray("variants");
                        String bestUrl = null;
                        int bestBr = -1;
                        if (vars != null) {
                            for (int j = 0; j < vars.length(); j++) {
                                final JSONObject vr = vars.optJSONObject(j);
                                if (vr == null) continue;
                                if (!"video/mp4".equalsIgnoreCase(vr.optString("content_type", ""))) continue;
                                final int br = vr.optInt("bitrate", 0);
                                final String u = vr.optString("url", "");
                                if (!u.isEmpty() && br >= bestBr) {
                                    bestBr = br;
                                    bestUrl = u;
                                }
                            }
                        }
                        if (!TextUtils.isEmpty(bestUrl)) {
                            final String[] err = new String[1];
                            final File f = fetchToFile(bestUrl, h, false, "x_" + tweetId + ".mp4", MAX_DOWNLOAD_BYTES, err);
                            if (f != null) return DownloadResult.ok(f, IosgramAssistantModels.MEDIA_VIDEO, title, author, "X");
                            diags.add("X dl: " + err[0]);
                        }
                    }
                }
                final String photoUrl = media.optJSONObject(0) != null ? media.optJSONObject(0).optString("media_url_https", "") : "";
                if (!photoUrl.isEmpty()) {
                    final String[] err = new String[1];
                    final File f = fetchToFile(photoUrl, h, false, "x_" + tweetId + ".jpg", MAX_DOWNLOAD_BYTES, err);
                    if (f != null) return DownloadResult.ok(f, IosgramAssistantModels.MEDIA_IMAGE, title, author, "X");
                    diags.add("X img: " + err[0]);
                }
            }
            diags.add("X: медиа не найдено");
        } catch (Throwable e) {
            diags.add("X: " + shortErr(e));
        }
        return null;
    }

    private static String toBase36Token(double value) {
        final String digits = "0123456789abcdefghijklmnopqrstuvwxyz";
        final StringBuilder sb = new StringBuilder();
        long intPart = (long) Math.floor(Math.abs(value));
        double frac = Math.abs(value) - intPart;
        if (intPart > 0) sb.append(Long.toString(intPart, 36));
        for (int i = 0; i < 12; i++) {
            frac *= 36.0;
            int d = (int) Math.floor(frac);
            sb.append(digits.charAt(Math.max(0, Math.min(35, d))));
            frac -= d;
        }
        return sb.toString().replace("0", "").replace(".", "");
    }

    // ---- TikTok public HTML with session cookies ----

    private static DownloadResult tryTikTok(String url, List<String> diags) {
        try {
            final StringBuilder cookieJar = new StringBuilder();
            String current = url;
            String html = null;
            for (int hop = 0; hop < 5; hop++) {
                HttpURLConnection c = null;
                try {
                    c = IosgramHttp.open(current, 10_000, 14_000);
                    c.setInstanceFollowRedirects(false);
                    c.setRequestProperty("User-Agent", MOBILE_CHROME_UA);
                    c.setRequestProperty("Accept", "text/html,application/xhtml+xml");
                    c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
                    if (cookieJar.length() > 0) c.setRequestProperty("Cookie", cookieJar.toString());
                    final int code = c.getResponseCode();
                    final Map<String, List<String>> hFields = c.getHeaderFields();
                    if (hFields != null) {
                        for (Map.Entry<String, List<String>> e : hFields.entrySet()) {
                            if (e.getKey() != null && e.getKey().equalsIgnoreCase("Set-Cookie") && e.getValue() != null) {
                                for (String sc : e.getValue()) {
                                    final int semi = sc.indexOf(';');
                                    final String kv = semi > 0 ? sc.substring(0, semi).trim() : sc.trim();
                                    if (!kv.isEmpty()) {
                                        if (cookieJar.length() > 0) cookieJar.append("; ");
                                        cookieJar.append(kv);
                                    }
                                }
                            }
                        }
                    }
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        final String loc = c.getHeaderField("Location");
                        if (TextUtils.isEmpty(loc)) break;
                        current = new URI(current).resolve(loc.trim()).toString();
                        continue;
                    }
                    if (code >= 200 && code < 300) {
                        html = readStreamString(c.getInputStream(), 1_500_000);
                    } else {
                        diags.add("TikTok: HTTP " + code);
                    }
                    break;
                } finally {
                    if (c != null) c.disconnect();
                }
            }
            if (TextUtils.isEmpty(html)) return null;
            final Matcher m = TT_REHYDRATION_RE.matcher(html);
            if (!m.find()) {
                diags.add("TikTok: нет данных страницы (возможно капча/блокировка)");
                return null;
            }
            final JSONObject root = new JSONObject(m.group(1));
            final JSONObject scope = root.optJSONObject("__DEFAULT_SCOPE__");
            final JSONObject detail = scope != null ? scope.optJSONObject("webapp.video-detail") : null;
            final JSONObject item = detail != null && detail.optJSONObject("itemInfo") != null
                ? detail.optJSONObject("itemInfo").optJSONObject("itemStruct") : null;
            final JSONObject video = item != null ? item.optJSONObject("video") : null;
            if (video == null) {
                diags.add("TikTok: видео не найдено (капча или приватный ролик)");
                return null;
            }
            String dlUrl = video.optString("playAddr", "");
            if (dlUrl.isEmpty()) dlUrl = video.optString("downloadAddr", "");
            if (dlUrl.isEmpty()) {
                diags.add("TikTok: пустой playAddr");
                return null;
            }
            final String desc = item.optString("desc", "tiktok").replaceAll("\\s+", " ").trim();
            final String title = desc.isEmpty() ? "tiktok" : (desc.length() > 60 ? desc.substring(0, 60) : desc);
            final Map<String, String> dh = new HashMap<>();
            dh.put("User-Agent", MOBILE_CHROME_UA);
            dh.put("Referer", "https://www.tiktok.com/");
            if (cookieJar.length() > 0) dh.put("Cookie", cookieJar.toString());
            final String[] err = new String[1];
            final File f = fetchToFile(dlUrl, dh, false, "tiktok_" + (System.currentTimeMillis() % 100000) + ".mp4", MAX_DOWNLOAD_BYTES, err);
            if (f != null) return DownloadResult.ok(f, IosgramAssistantModels.MEDIA_VIDEO, title, "TikTok", "TikTok");
            diags.add("TikTok dl: " + err[0]);
        } catch (Throwable e) {
            diags.add("TikTok: " + shortErr(e));
        }
        return null;
    }

    // ---- Reddit JSON (+ local DASH audio mux) ----

    private static DownloadResult tryReddit(String rawUrl, List<String> diags) {
        try {
            String url = resolveRedirects(rawUrl, 4);
            if (!url.toLowerCase(Locale.US).contains("/comments/")) return null;
            final String clean = url.split("\\?")[0].replaceAll("/+$", "") + ".json?raw_json=1";
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", MOBILE_CHROME_UA);
            final IosgramHttp.HttpResult rr = IosgramHttp.getWithHeaders(clean, h, 12_000, 512 * 1024);
            if (rr == null || !rr.isOk() || TextUtils.isEmpty(rr.body)) {
                diags.add("Reddit: HTTP " + (rr == null ? 0 : rr.code));
                return null;
            }
            final JSONArray arr = new JSONArray(rr.body);
            final JSONObject data = arr.getJSONObject(0).getJSONObject("data").getJSONArray("children").getJSONObject(0).getJSONObject("data");
            final String title = data.optString("title", "reddit");
            final JSONObject sm = data.optJSONObject("secure_media");
            final JSONObject rv = sm != null ? sm.optJSONObject("reddit_video") : null;
            final String fu = rv != null ? rv.optString("fallback_url", "") : "";
            if (!fu.isEmpty()) {
                final long ts = System.currentTimeMillis() % 100000;
                final String[] err = new String[1];
                final File vTmp = fetchToFile(fu, h, false, "tmp_rdv_" + ts + ".mp4", 68L * 1024L * 1024L, err);
                if (vTmp != null) {
                    // Try matching DASH audio in same v.redd.it folder
                    final String base = fu.replaceAll("/DASH_[^/?]+(?:\\?.*)?$", "");
                    File aTmp = null;
                    if (!base.equals(fu)) {
                        for (String cand : new String[]{"/DASH_AUDIO_128.mp4", "/DASH_audio.mp4", "/DASH_AUDIO_64.mp4"}) {
                            aTmp = fetchToFile(base + cand, h, false, "tmp_rda_" + ts + ".mp4", 18L * 1024L * 1024L, new String[1]);
                            if (aTmp != null) break;
                        }
                    }
                    final File out = new File(IosgramAssistantConfig.mediaDir(), "reddit_" + ts + ".mp4");
                    if (aTmp != null && muxMp4Tracks(vTmp, aTmp, out) && out.length() > 1024L) {
                        vTmp.delete();
                        aTmp.delete();
                        return DownloadResult.ok(out, IosgramAssistantModels.MEDIA_VIDEO, title, "Reddit", "Reddit (MP4 + audio)");
                    }
                    if (aTmp != null) aTmp.delete();
                    if (out.exists()) out.delete();
                    return DownloadResult.ok(vTmp, IosgramAssistantModels.MEDIA_VIDEO, title, "Reddit", "Reddit");
                }
                diags.add("Reddit dl: " + err[0]);
            }
        } catch (Throwable e) {
            diags.add("Reddit: " + shortErr(e));
        }
        return null;
    }

    // ---- Instagram /embed/captioned/ public HTML ----

    private static DownloadResult tryInstagramEmbed(String kind, String code, List<String> diags) {
        try {
            final String ep = "https://www.instagram.com/" + ("reels".equalsIgnoreCase(kind) ? "reel" : kind.toLowerCase(Locale.US))
                + "/" + code + "/embed/captioned/";
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", MOBILE_CHROME_UA);
            final IosgramHttp.HttpResult hr = IosgramHttp.getWithHeaders(ep, h, 10_000, 1_000_000);
            if (hr == null || !hr.isOk() || TextUtils.isEmpty(hr.body)) {
                diags.add("Instagram: HTTP " + (hr == null ? 0 : hr.code) + (hr != null && hr.error != null ? " " + hr.error : ""));
                return null;
            }
            final String html = hr.body;
            final Matcher vm = JSON_CONTENT_URL.matcher(html);
            if (vm.find()) {
                final String vUrl = unescapeJsonUrl(vm.group(1));
                final String[] err = new String[1];
                final File f = fetchToFile(vUrl, h, false, "ig_" + code + ".mp4", MAX_DOWNLOAD_BYTES, err);
                if (f != null) return DownloadResult.ok(f, IosgramAssistantModels.MEDIA_VIDEO, "Instagram " + code, "Instagram", "Instagram");
                diags.add("Instagram dl: " + err[0]);
            } else {
                final String ogv = extractOgVideo(html);
                if (!TextUtils.isEmpty(ogv)) {
                    final String[] err = new String[1];
                    final File f = fetchToFile(ogv, h, false, "ig_" + code + ".mp4", MAX_DOWNLOAD_BYTES, err);
                    if (f != null) return DownloadResult.ok(f, IosgramAssistantModels.MEDIA_VIDEO, "Instagram " + code, "Instagram", "Instagram");
                    diags.add("Instagram og: " + err[0]);
                } else {
                    diags.add("Instagram: embed без прямого MP4 (требует вход)");
                }
            }
        } catch (Throwable e) {
            diags.add("Instagram: " + shortErr(e));
        }
        return null;
    }

    // ---- Pinterest & generic JSON-LD / OpenGraph ----

    private static DownloadResult tryGenericPage(String rawUrl, boolean allowImageFallback, List<String> diags) {
        try {
            final String url = resolveRedirects(rawUrl, 4);
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", MOBILE_CHROME_UA);
            final IosgramHttp.HttpResult hr = IosgramHttp.getWithHeaders(url, h, 10_000, 768 * 1024);
            if (hr == null || !hr.isOk() || TextUtils.isEmpty(hr.body)) {
                diags.add("HTTP " + (hr == null ? 0 : hr.code) + (hr != null && hr.error != null ? " " + hr.error : ""));
                return null;
            }
            final String html = hr.body;
            final String title = extractOgTitle(html, guessTitleFromUrl(url));
            String vUrl = null;
            final Matcher pm = PIN_VIDEO_RE.matcher(html);
            if (pm.find()) vUrl = pm.group(1).replace("\\u002F", "/").replace("\\/", "/");
            if (TextUtils.isEmpty(vUrl)) vUrl = extractOgVideo(html);
            if (TextUtils.isEmpty(vUrl)) {
                final Matcher jm = JSON_CONTENT_URL.matcher(html);
                if (jm.find()) vUrl = unescapeJsonUrl(jm.group(1));
            }
            if (TextUtils.isEmpty(vUrl)) {
                final Matcher sm = VIDEO_SRC_RE.matcher(html);
                if (sm.find()) vUrl = unescapeHtml(sm.group(1));
            }
            if (!TextUtils.isEmpty(vUrl) && vUrl.startsWith("http") && !vUrl.contains(".m3u8")) {
                final String[] err = new String[1];
                final File f = fetchToFile(vUrl, h, false, "video_" + (System.currentTimeMillis() % 100000) + ".mp4", MAX_DOWNLOAD_BYTES, err);
                if (f != null) return DownloadResult.ok(f, IosgramAssistantModels.MEDIA_VIDEO, title, "", "");
                diags.add("video dl: " + err[0]);
            }
            if (allowImageFallback) {
                final Matcher im = OG_IMAGE.matcher(html);
                if (im.find()) {
                    final String iUrl = unescapeHtml(im.group(1));
                    if (iUrl.startsWith("http")) {
                        final String[] err = new String[1];
                        final File f = fetchToFile(iUrl, h, false, "pin_" + (System.currentTimeMillis() % 100000) + ".jpg", MAX_DOWNLOAD_BYTES, err);
                        if (f != null) return DownloadResult.ok(f, IosgramAssistantModels.MEDIA_IMAGE, title, "Pinterest", "Pinterest");
                        diags.add("img dl: " + err[0]);
                    }
                }
            }
        } catch (Throwable e) {
            diags.add(shortErr(e));
        }
        return null;
    }

    // ---- Optional user-configured Cobalt ----

    private static DownloadResult tryCobalt(String baseUrl, String targetUrl, boolean audioOnly, List<String> diags) {
        try {
            final String ep = baseUrl.trim().replaceAll("/+$", "");
            final JSONObject body = new JSONObject();
            body.put("url", targetUrl);
            body.put("downloadMode", audioOnly ? "audio" : "auto");
            body.put("videoQuality", "720");
            body.put("audioFormat", "mp3");
            final Map<String, String> headers = new HashMap<>();
            headers.put("Accept", "application/json");
            headers.put("Content-Type", "application/json");
            final IosgramHttp.HttpResult cr = IosgramHttp.postJson(ep, headers, body.toString(), 12_000, 25_000, 256 * 1024);
            final String resp = cr != null ? cr.body : "";
            if (TextUtils.isEmpty(resp)) {
                diags.add("Cobalt: HTTP " + (cr == null ? 0 : cr.code));
                return null;
            }
            final JSONObject jo = new JSONObject(resp);
            final String status = jo.optString("status", "");
            String dlUrl = jo.optString("url", "");
            if ("picker".equals(status) && jo.has("picker")) {
                final JSONArray picker = jo.getJSONArray("picker");
                if (picker.length() > 0) dlUrl = picker.getJSONObject(0).optString("url", "");
            }
            if (TextUtils.isEmpty(dlUrl)) {
                diags.add("Cobalt: " + (status.isEmpty() ? "пустой ответ" : status));
                return null;
            }
            final String defExt = audioOnly ? ".mp3" : ".mp4";
            final String fname = jo.optString("filename", "media_" + System.currentTimeMillis() + defExt);
            String safeName = IosgramAssistantFonts.sanitizeFilename(fname.replaceAll("\\.[a-zA-Z0-9]{2,5}$", ""), "media");
            if (!safeName.toLowerCase(Locale.US).endsWith(defExt)) safeName = safeName + defExt;
            final String[] err = new String[1];
            final File f = fetchToFile(dlUrl, null, false, safeName, MAX_DOWNLOAD_BYTES, err);
            if (f != null) {
                return DownloadResult.ok(f, audioOnly ? IosgramAssistantModels.MEDIA_AUDIO : IosgramAssistantModels.MEDIA_VIDEO, fname, "", "Cobalt");
            }
            diags.add("Cobalt dl: " + err[0]);
        } catch (Throwable e) {
            diags.add("Cobalt: " + shortErr(e));
            FileLog.e(e);
        }
        return null;
    }

    // ---- Local MediaMuxer helpers (zero FFmpeg, API 23+) ----

    private static boolean muxMp4Tracks(File videoFile, File audioFile, File outFile) {
        MediaExtractor vEx = null;
        MediaExtractor aEx = null;
        MediaMuxer muxer = null;
        try {
            vEx = new MediaExtractor();
            vEx.setDataSource(videoFile.getAbsolutePath());
            int vIdx = findTrack(vEx, "video/");
            if (vIdx < 0) return false;
            vEx.selectTrack(vIdx);
            final MediaFormat vFmt = vEx.getTrackFormat(vIdx);

            aEx = new MediaExtractor();
            aEx.setDataSource(audioFile.getAbsolutePath());
            int aIdx = findTrack(aEx, "audio/");
            if (aIdx < 0) return false;
            aEx.selectTrack(aIdx);
            final MediaFormat aFmt = aEx.getTrackFormat(aIdx);

            muxer = new MediaMuxer(outFile.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            if (vFmt.containsKey(MediaFormat.KEY_ROTATION)) {
                try { muxer.setOrientationHint(vFmt.getInteger(MediaFormat.KEY_ROTATION)); } catch (Throwable ignore) {}
            }
            final int outV = muxer.addTrack(vFmt);
            final int outA = muxer.addTrack(aFmt);
            muxer.start();

            final ByteBuffer buf = ByteBuffer.allocate(512 * 1024);
            copyTrack(vEx, muxer, outV, buf);
            copyTrack(aEx, muxer, outA, buf);
            muxer.stop();
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        } finally {
            try { if (muxer != null) muxer.release(); } catch (Throwable ignore) {}
            try { if (vEx != null) vEx.release(); } catch (Throwable ignore) {}
            try { if (aEx != null) aEx.release(); } catch (Throwable ignore) {}
        }
    }

    private static boolean extractSingleTrack(File inFile, File outFile, String mimePrefix) {
        MediaExtractor ex = null;
        MediaMuxer muxer = null;
        try {
            ex = new MediaExtractor();
            ex.setDataSource(inFile.getAbsolutePath());
            final int idx = findTrack(ex, mimePrefix);
            if (idx < 0) return false;
            ex.selectTrack(idx);
            muxer = new MediaMuxer(outFile.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            final int outIdx = muxer.addTrack(ex.getTrackFormat(idx));
            muxer.start();
            copyTrack(ex, muxer, outIdx, ByteBuffer.allocate(256 * 1024));
            muxer.stop();
            return outFile.exists() && outFile.length() > 1024L;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        } finally {
            try { if (muxer != null) muxer.release(); } catch (Throwable ignore) {}
            try { if (ex != null) ex.release(); } catch (Throwable ignore) {}
        }
    }

    private static int findTrack(MediaExtractor ex, String mimePrefix) {
        final int n = ex.getTrackCount();
        for (int i = 0; i < n; i++) {
            final MediaFormat f = ex.getTrackFormat(i);
            final String m = f.getString(MediaFormat.KEY_MIME);
            if (m != null && m.startsWith(mimePrefix)) return i;
        }
        return -1;
    }

    private static void copyTrack(MediaExtractor ex, MediaMuxer muxer, int outTrack, ByteBuffer buf) {
        final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        long lastPts = -1L;
        while (true) {
            info.offset = 0;
            info.size = ex.readSampleData(buf, 0);
            if (info.size < 0) break;
            long pts = ex.getSampleTime();
            if (pts < 0L) pts = Math.max(0L, lastPts);
            if (pts < lastPts) pts = lastPts;
            lastPts = pts;
            info.presentationTimeUs = pts;
            final int sf = ex.getSampleFlags();
            info.flags = (sf & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
            muxer.writeSampleData(outTrack, buf, info);
            ex.advance();
        }
    }

    // ---- Proxy/ByeDPI-aware HTTP download helper ----

    private static String uniqueTag() {
        return System.currentTimeMillis() + "_" + (Math.abs(System.nanoTime()) % 1000L);
    }

    private static boolean isHtmlContentType(HttpURLConnection conn, String fileName) {
        final String ct = conn.getContentType();
        if (ct == null) return false;
        final String low = ct.toLowerCase(Locale.US);
        final String fn = fileName == null ? "" : fileName.toLowerCase(Locale.US);
        if (fn.endsWith(".html") || fn.endsWith(".htm") || fn.endsWith(".txt")) return false;
        return low.contains("text/html") || low.contains("application/xhtml");
    }

    private static HttpURLConnection openPublicWithRedirects(String urlStr, Map<String, String> headers,
                                                             boolean omitDefaultUa, String rangeHdr,
                                                             int connectMs, int readMs, String[] outErr) throws Exception {
        String current = urlStr;
        for (int hop = 0; hop < 6; hop++) {
            if (!IosgramAssistantGuides.isPublicHttpUrl(current)) {
                if (outErr != null) outErr[0] = "blocked private/invalid URL";
                return null;
            }
            final HttpURLConnection conn = IosgramHttp.open(current, connectMs, readMs);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept-Encoding", "identity");
            if (!TextUtils.isEmpty(rangeHdr)) {
                conn.setRequestProperty("Connection", "close");
                conn.setRequestProperty("Range", rangeHdr);
            }
            if (!omitDefaultUa) {
                conn.setRequestProperty("User-Agent", MOBILE_CHROME_UA);
            }
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        if (omitDefaultUa && "User-Agent".equalsIgnoreCase(e.getKey())) continue;
                        conn.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
            }
            final int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                final String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (TextUtils.isEmpty(loc)) {
                    if (outErr != null) outErr[0] = "HTTP " + code;
                    return null;
                }
                current = new java.net.URI(current).resolve(loc.trim()).toString();
                continue;
            }
            return conn;
        }
        if (outErr != null) outErr[0] = "too many redirects";
        return null;
    }

    private static File fetchToFile(String urlStr, Map<String, String> headers, boolean omitDefaultUa,
                                    String fileName, long maxBytes, String[] outErr) {
        if (urlStr != null && urlStr.toLowerCase(Locale.US).contains("googlevideo.com")) {
            // googlevideo throttles/403s or gets reset by ISP DPI on unbounded single GETs; fetch in Range chunks.
            return fetchChunkedToFile(urlStr, headers, omitDefaultUa, fileName, maxBytes, outErr);
        }
        final File out = new File(IosgramAssistantConfig.mediaDir(), fileName);
        for (int attempt = 0; attempt < 2; attempt++) {
            HttpURLConnection conn = null;
            try {
                conn = openPublicWithRedirects(urlStr, headers, omitDefaultUa, null, 15_000, 40_000, outErr);
                if (conn == null) return null;
                final int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    if (outErr != null) outErr[0] = "HTTP " + code;
                    return null;
                }
                if (isHtmlContentType(conn, fileName)) {
                    if (outErr != null) outErr[0] = "HTML page instead of media";
                    return null;
                }
                final String clHdr = conn.getHeaderField("Content-Length");
                if (!TextUtils.isEmpty(clHdr)) {
                    try {
                        final long cl = Long.parseLong(clHdr.trim());
                        if (cl > maxBytes) {
                            if (outErr != null) outErr[0] = "file too large (" + IosgramAssistantConfig.formatBytes(cl) + ")";
                            return null;
                        }
                    } catch (Throwable ignore) {}
                }
                try (InputStream is = new BufferedInputStream(conn.getInputStream());
                     FileOutputStream fos = new FileOutputStream(out)) {
                    final byte[] buf = new byte[32768];
                    long total = 0L;
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        total += n;
                        if (total > maxBytes) {
                            out.delete();
                            if (outErr != null) outErr[0] = "file exceeds " + IosgramAssistantConfig.formatBytes(maxBytes);
                            return null;
                        }
                        fos.write(buf, 0, n);
                    }
                }
                if (out.exists() && out.length() > 512L) return out;
                if (out.exists()) out.delete();
                if (outErr != null) outErr[0] = "empty file";
                return null;
            } catch (Throwable e) {
                if (out.exists()) out.delete();
                if (attempt == 0 && (e instanceof javax.net.ssl.SSLException || e instanceof java.net.SocketException)
                    && IosgramDpiBypass.noteHandshakeFailure(urlStr)) {
                    continue;
                }
                if (outErr != null) outErr[0] = shortErr(e);
                FileLog.e(e);
                return null;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return null;
    }

    /** Downloads a URL in ~1.5 MB HTTP Range chunks with per-chunk retry (matches YouTube player & ByeDPI behavior). */
    private static File fetchChunkedToFile(String urlStr, Map<String, String> headers, boolean omitDefaultUa,
                                           String fileName, long maxBytes, String[] outErr) {
        final File out = new File(IosgramAssistantConfig.mediaDir(), fileName);
        final long chunkSize = 1_572_864L; // 1.5 MiB
        long offset = 0L;
        long totalLen = -1L;
        final byte[] buf = new byte[32768];
        try (FileOutputStream fos = new FileOutputStream(out)) {
            while (totalLen < 0L || offset < totalLen) {
                final long reqEnd = totalLen > 0L ? Math.min(totalLen - 1L, offset + chunkSize - 1L) : (offset + chunkSize - 1L);
                boolean chunkOk = false;
                String lastErr = "error";
                for (int attempt = 0; attempt < 3; attempt++) {
                    HttpURLConnection conn = null;
                    try {
                        final String[] redirErr = new String[1];
                        conn = openPublicWithRedirects(urlStr, headers, omitDefaultUa,
                            "bytes=" + offset + "-" + reqEnd, 14_000, 35_000, redirErr);
                        if (conn == null) {
                            lastErr = redirErr[0] != null ? redirErr[0] : "blocked URL";
                            break;
                        }
                        final int code = conn.getResponseCode();
                        if (code == 416 && offset > 512L) {
                            totalLen = offset;
                            chunkOk = true;
                            break;
                        }
                        if (code != 200 && code != 206) {
                            lastErr = "HTTP " + code;
                            if (code == 403 || code == 404 || code == 410) break;
                            continue;
                        }
                        if (isHtmlContentType(conn, fileName)) {
                            lastErr = "HTML page instead of media";
                            break;
                        }
                        if (code == 206) {
                            final String cr = conn.getHeaderField("Content-Range");
                            if (!TextUtils.isEmpty(cr)) {
                                final int slash = cr.lastIndexOf('/');
                                if (slash > 0 && slash + 1 < cr.length()) {
                                    try {
                                        final long parsed = Long.parseLong(cr.substring(slash + 1).trim());
                                        if (parsed > maxBytes) {
                                            if (outErr != null) outErr[0] = "file too large (" + IosgramAssistantConfig.formatBytes(parsed) + ")";
                                            out.delete();
                                            return null;
                                        }
                                        totalLen = parsed;
                                    } catch (Throwable ignore) {}
                                }
                            }
                        } else if (offset > 0L) {
                            // Server ignored Range after first chunk; fail cleanly
                            lastErr = "Range ignored (HTTP 200)";
                            break;
                        }
                        if (code == 200) {
                            // Server ignored Range and sends full body: stream directly to disk to avoid buffering large files in RAM.
                            long written = 0L;
                            try (InputStream is = new BufferedInputStream(conn.getInputStream())) {
                                int n;
                                while ((n = is.read(buf)) > 0) {
                                    written += n;
                                    if (offset + written > maxBytes) {
                                        if (outErr != null) outErr[0] = "file exceeds " + IosgramAssistantConfig.formatBytes(maxBytes);
                                        out.delete();
                                        return null;
                                    }
                                    fos.write(buf, 0, n);
                                }
                            } catch (Throwable streamErr) {
                                lastErr = shortErr(streamErr);
                                if (written > 0L) break; // avoid appending corrupt bytes on retry
                                throw streamErr;
                            }
                            if (written <= 512L) {
                                lastErr = "empty response";
                                break;
                            }
                            offset += written;
                            totalLen = offset;
                            chunkOk = true;
                            break;
                        }
                        final ByteArrayOutputStream chunkBuf = new ByteArrayOutputStream();
                        try (InputStream is = new BufferedInputStream(conn.getInputStream())) {
                            int n;
                            while ((n = is.read(buf)) > 0) {
                                chunkBuf.write(buf, 0, n);
                                if (offset + chunkBuf.size() > maxBytes) {
                                    if (outErr != null) outErr[0] = "file exceeds " + IosgramAssistantConfig.formatBytes(maxBytes);
                                    out.delete();
                                    return null;
                                }
                            }
                        }
                        final byte[] bytes = chunkBuf.toByteArray();
                        if (bytes.length == 0) {
                            if (offset > 512L) {
                                totalLen = offset;
                                chunkOk = true;
                                break;
                            }
                            lastErr = "empty chunk";
                            continue;
                        }
                        fos.write(bytes);
                        offset += bytes.length;
                        if (totalLen < 0L && bytes.length < chunkSize) {
                            totalLen = offset;
                        }
                        chunkOk = true;
                        break;
                    } catch (Throwable e) {
                        lastErr = shortErr(e);
                        if (attempt == 0 && (e instanceof javax.net.ssl.SSLException || e instanceof java.net.SocketException)) {
                            IosgramDpiBypass.noteHandshakeFailure(urlStr);
                        }
                    } finally {
                        if (conn != null) conn.disconnect();
                    }
                }
                if (!chunkOk) {
                    if (outErr != null) outErr[0] = lastErr;
                    out.delete();
                    return null;
                }
            }
        } catch (Throwable e) {
            if (outErr != null) outErr[0] = shortErr(e);
            if (out.exists()) out.delete();
            return null;
        }
        if (out.exists() && out.length() > 512L) return out;
        if (out.exists()) out.delete();
        if (outErr != null) outErr[0] = "empty file";
        return null;
    }

    private static String resolveRedirects(String rawUrl, int maxHops) {
        String current = rawUrl;
        for (int i = 0; i < maxHops; i++) {
            HttpURLConnection c = null;
            try {
                c = IosgramHttp.open(current, 7_000, 7_000);
                c.setInstanceFollowRedirects(false);
                c.setRequestMethod("HEAD");
                c.setRequestProperty("User-Agent", MOBILE_CHROME_UA);
                final int code = c.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    final String loc = c.getHeaderField("Location");
                    if (TextUtils.isEmpty(loc)) break;
                    current = new URI(current).resolve(loc.trim()).toString();
                    continue;
                }
                break;
            } catch (Throwable ignore) {
                break;
            } finally {
                if (c != null) c.disconnect();
            }
        }
        return current;
    }

    private static String readStreamString(InputStream is, int maxBytes) throws Exception {
        if (is == null) return "";
        try (InputStream in = new BufferedInputStream(is)) {
            final ByteArrayOutputStream bos = new ByteArrayOutputStream();
            final byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() >= maxBytes) break;
            }
            return bos.toString("UTF-8");
        }
    }

    private static String extractOgVideo(String html) {
        Matcher m = OG_VIDEO.matcher(html);
        if (m.find()) return unescapeHtml(m.group(1));
        m = OG_VIDEO_REV.matcher(html);
        if (m.find()) return unescapeHtml(m.group(1));
        return "";
    }

    private static String extractOgTitle(String html, String fallback) {
        final Matcher m = OG_TITLE.matcher(html);
        if (m.find()) {
            final String t = unescapeHtml(m.group(1)).trim();
            if (!t.isEmpty()) return t;
        }
        return fallback;
    }

    private static String unescapeHtml(String s) {
        return s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
            .replace("&#x27;", "'").replace("&lt;", "<").replace("&gt;", ">");
    }

    private static String unescapeJsonUrl(String s) {
        return s.replace("\\u0026", "&").replace("\\u002F", "/").replace("\\/", "/");
    }

    private static boolean isDirectMediaUrl(String low) {
        return low.matches(".*\\.(mp4|webm|mov|mp3|m4a|ogg|opus|jpg|jpeg|png|webp|gif)(\\?.*)?$");
    }

    private static String extractExt(String lowUrl, String def) {
        final String clean = lowUrl.split("\\?")[0];
        final int dot = clean.lastIndexOf('.');
        if (dot > 0 && clean.length() - dot <= 5) return clean.substring(dot + 1);
        return def;
    }

    private static String guessTitleFromUrl(String url) {
        try {
            final String seg = Uri.parse(url).getLastPathSegment();
            if (!TextUtils.isEmpty(seg)) return seg.replaceAll("\\.[a-zA-Z0-9]{2,4}$", "");
        } catch (Throwable ignore) {}
        return "media";
    }

    private static String shortErr(Throwable e) {
        if (e == null) return "error";
        final String msg = e.getMessage();
        if (TextUtils.isEmpty(msg)) return e.getClass().getSimpleName();
        final String s = e.getClass().getSimpleName() + ": " + msg;
        return s.length() > 110 ? s.substring(0, 110) + "..." : s;
    }

    private static String formatErrSuffix(String err) {
        return TextUtils.isEmpty(err) ? "." : (" (`" + err + "`).");
    }

    private static String formatDiags(List<String> diags) {
        if (diags == null || diags.isEmpty()) return "";
        final StringBuilder sb = new StringBuilder("\n\n*");
        sb.append(IosgramConfig.t("Диагностика: ", "Details: "));
        for (int i = 0; i < diags.size(); i++) {
            if (i > 0) sb.append(" | ");
            sb.append(diags.get(i));
        }
        sb.append("*");
        return sb.toString();
    }
}
