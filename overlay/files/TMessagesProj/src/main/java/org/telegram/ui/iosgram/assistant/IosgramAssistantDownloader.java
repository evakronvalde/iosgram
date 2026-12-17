package org.telegram.ui.iosgram.assistant;

import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.FileLog;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramHttp;
import org.telegram.ui.iosgram.music.IosgramMusicProvider;
import org.telegram.ui.iosgram.music.IosgramMusicProviders;
import org.telegram.ui.iosgram.music.IosgramMusicStream;
import org.telegram.ui.iosgram.music.IosgramMusicTrack;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Best-effort local media link downloader & {@code song.link} resolver (zero AI tokens).
 *
 * <p>Uses iOSgram's 7 built-in music providers (YouTube, YT Music, SoundCloud, Yandex, VK, Audius,
 * Bandcamp), direct media URLs, Reddit JSON, OpenGraph {@code og:video}/{@code og:audio} tags, and
 * an optional user-supplied self-hosted Cobalt API URL.
 */
public final class IosgramAssistantDownloader {

    private static final long MAX_DOWNLOAD_BYTES = 85L * 1024L * 1024L;
    private static final Pattern OG_VIDEO = Pattern.compile("property=[\"']og:video(?::secure_url|:url)?[\"'][^>]*content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

    private IosgramAssistantDownloader() {
    }

    public static final class DownloadResult {
        public final File file;
        public final boolean isAudio;
        public final String title;
        public final String artist;
        public final String error;

        public DownloadResult(File file, boolean isAudio, String title, String artist, String error) {
            this.file = file;
            this.isAudio = isAudio;
            this.title = title == null ? "" : title;
            this.artist = artist == null ? "" : artist;
            this.error = error == null ? "" : error;
        }
    }

    public static boolean looksLikeMediaUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String u = url.toLowerCase(Locale.US);
        return u.contains("youtube.com/") || u.contains("youtu.be/") || u.contains("music.youtube.com/")
            || u.contains("soundcloud.com/") || u.contains("music.yandex.") || u.contains("vk.com/audio")
            || u.contains("audius.co/") || u.contains("bandcamp.com/")
            || u.contains("tiktok.com/") || u.contains("vm.tiktok.com/") || u.contains("vt.tiktok.com/")
            || u.contains("instagram.com/") || u.contains("reddit.com/") || u.contains("v.redd.it/")
            || u.contains("twitter.com/") || u.contains("x.com/") || u.contains("pin.it/") || u.contains("pinterest.com/")
            || u.contains("spotify.com/") || u.contains("music.apple.com/")
            || u.matches(".*\\.(mp4|webm|mov|mp3|m4a|ogg|opus)(\\?.*)?$");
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

    /** Downloads audio or video from {@code rawUrl} (blocking; call off UI thread). */
    public static DownloadResult download(String rawUrl, boolean audioOnly) {
        if (TextUtils.isEmpty(rawUrl)) return new DownloadResult(null, audioOnly, "", "", "Empty URL");
        final String url = rawUrl.trim();
        final String low = url.toLowerCase(Locale.US);

        // 1. Optional user-configured Cobalt instance (handles YouTube/TikTok/Instagram/X/VK/etc.)
        final String cobalt = IosgramAssistantConfig.getCobaltUrl();
        if (!TextUtils.isEmpty(cobalt) && !low.matches(".*\\.(mp4|webm|mov|mp3|m4a)(\\?.*)?$")) {
            final DownloadResult cr = tryCobalt(cobalt, url, audioOnly);
            if (cr != null && cr.file != null) return cr;
        }

        // 2. Direct media file URL
        if (low.matches(".*\\.(mp4|webm|mov|mp3|m4a|ogg|opus)(\\?.*)?$")) {
            final boolean isAud = low.matches(".*\\.(mp3|m4a|ogg|opus)(\\?.*)?$");
            final String ext = extractExt(low, isAud ? "mp3" : "mp4");
            final File f = fetchToFile(url, null, "dl_" + System.currentTimeMillis() + "." + ext);
            if (f != null) return new DownloadResult(f, isAud, guessTitleFromUrl(url), "", "");
            return new DownloadResult(null, isAud, "", "", IosgramConfig.t("Не удалось скачать прямой файл.", "Failed to download direct file."));
        }

        // 3. Built-in iOSgram music providers (7 platforms) — great for audio & YouTube/SoundCloud/Yandex/VK
        try {
            for (IosgramMusicProvider provider : IosgramMusicProviders.all()) {
                if (provider == null) continue;
                if (!provider.canResolveUrl(url)) continue;
                final IosgramMusicProvider.SearchPage page = provider.resolveUrl(url, null);
                if (page == null || page.tracks == null || page.tracks.isEmpty()) continue;
                final IosgramMusicTrack track = page.tracks.get(0);
                final IosgramMusicStream stream = provider.resolveStream(track, null);
                if (stream == null || TextUtils.isEmpty(stream.streamUrl)) continue;
                final String ext = (stream.mimeType != null && stream.mimeType.contains("mpeg")) ? "mp3"
                    : (stream.mimeType != null && stream.mimeType.contains("webm")) ? "webm"
                    : "m4a";
                final String safe = IosgramAssistantFonts.sanitizeFilename(track.title, "track");
                final File f = fetchToFile(stream.streamUrl, stream.headers, safe + "_" + (System.currentTimeMillis() % 10000) + "." + ext);
                if (f != null) {
                    return new DownloadResult(f, true, track.title, track.artist, "");
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }

        // 4. Reddit JSON best-effort
        if (low.contains("reddit.com/") && low.contains("/comments/")) {
            try {
                final String clean = url.split("\\?")[0].replaceAll("/+$", "") + ".json?raw_json=1";
                final Map<String, String> h = new HashMap<>();
                h.put("User-Agent", "Mozilla/5.0 (Android 14; Mobile) iOSgram");
                final IosgramHttp.HttpResult rr = IosgramHttp.getWithHeaders(clean, h, 12_000, 512 * 1024);
                final String raw = (rr != null && rr.isOk()) ? rr.body : "";
                if (!TextUtils.isEmpty(raw)) {
                    final JSONArray arr = new JSONArray(raw);
                    final JSONObject data = arr.getJSONObject(0).getJSONObject("data").getJSONArray("children").getJSONObject(0).getJSONObject("data");
                    final String title = data.optString("title", "reddit");
                    final JSONObject sm = data.optJSONObject("secure_media");
                    if (sm != null && sm.has("reddit_video")) {
                        final String fu = sm.getJSONObject("reddit_video").optString("fallback_url", "");
                        if (!fu.isEmpty()) {
                            final File f = fetchToFile(fu, h, "reddit_" + System.currentTimeMillis() + ".mp4");
                            if (f != null) return new DownloadResult(f, false, title, "Reddit", "");
                        }
                    }
                }
            } catch (Throwable ignore) {
            }
        }

        // 5. Public OpenGraph og:video best-effort
        try {
            final Map<String, String> h = new HashMap<>();
            h.put("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36");
            final IosgramHttp.HttpResult hr = IosgramHttp.getWithHeaders(url, h, 10_000, 512 * 1024);
            final String html = (hr != null && hr.isOk()) ? hr.body : "";
            if (!TextUtils.isEmpty(html)) {
                final Matcher m = OG_VIDEO.matcher(html);
                if (m.find()) {
                    final String vUrl = m.group(1).replace("&amp;", "&");
                    if (vUrl.startsWith("https://") && !vUrl.contains(".m3u8")) {
                        final File f = fetchToFile(vUrl, h, "video_" + System.currentTimeMillis() + ".mp4");
                        if (f != null) return new DownloadResult(f, false, guessTitleFromUrl(url), "", "");
                    }
                }
            }
        } catch (Throwable ignore) {
        }

        return new DownloadResult(null, audioOnly, "", "", IosgramConfig.t(
            "Этот сайт защищает поток от прямого скачивания без внешнего парсера. "
                + "Что можно сделать:\n"
                + "- Для музыки (YouTube, SoundCloud, Яндекс, VK, Audius, Bandcamp) проверь прокси/ByeDPI.\n"
                + "- Для TikTok / Reels / YouTube видео / X укажи свой адрес **Cobalt API** в **Настроить ИИ -> Свой Cobalt URL** (можно развернуть бесплатно на своём сервере).\n"
                + "- Либо отправь прямую ссылку на `.mp4` / `.mp3` или сам файл.",
            "This site protects its media stream from direct client download. Try audio mode for supported music platforms, paste a direct `.mp4`/`.mp3` link, or configure your own **Cobalt API URL** in AI Settings."
        ));
    }

    private static DownloadResult tryCobalt(String baseUrl, String targetUrl, boolean audioOnly) {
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
            if (TextUtils.isEmpty(resp)) return null;
            final JSONObject jo = new JSONObject(resp);
            final String status = jo.optString("status", "");
            String dlUrl = jo.optString("url", "");
            if ("picker".equals(status) && jo.has("picker")) {
                final JSONArray picker = jo.getJSONArray("picker");
                if (picker.length() > 0) dlUrl = picker.getJSONObject(0).optString("url", "");
            }
            if (TextUtils.isEmpty(dlUrl)) return null;
            final String defExt = audioOnly ? ".mp3" : ".mp4";
            final String fname = jo.optString("filename", "media_" + System.currentTimeMillis() + defExt);
            String safeName = IosgramAssistantFonts.sanitizeFilename(fname.replaceAll("\\.[a-zA-Z0-9]{2,5}$", ""), "media");
            if (!safeName.toLowerCase(Locale.US).endsWith(defExt)) safeName = safeName + defExt;
            final File f = fetchToFile(dlUrl, null, safeName);
            if (f != null) return new DownloadResult(f, audioOnly, fname, "", "");
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return null;
    }

    private static File fetchToFile(String urlStr, Map<String, String> headers, String fileName) {
        HttpURLConnection conn = null;
        final File out = new File(IosgramAssistantConfig.mediaDir(), fileName);
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(30_000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36");
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) conn.setRequestProperty(e.getKey(), e.getValue());
                }
            }
            final int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            final long cl = conn.getContentLengthLong();
            if (cl > MAX_DOWNLOAD_BYTES) return null;
            try (InputStream is = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(out)) {
                final byte[] buf = new byte[16384];
                long total = 0;
                int n;
                while ((n = is.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_DOWNLOAD_BYTES) {
                        out.delete();
                        return null;
                    }
                    fos.write(buf, 0, n);
                }
            }
            return out.exists() && out.length() > 1024 ? out : null;
        } catch (Throwable e) {
            if (out.exists()) out.delete();
            FileLog.e(e);
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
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
        } catch (Throwable ignore) {
        }
        return "media";
    }
}
