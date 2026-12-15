package org.telegram.ui.iosgram;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.LruCache;

import org.telegram.messenger.ApplicationLoader;

import java.io.File;
import java.io.FileOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Dynamic, non-stock, strictly free visual image resolver for Wrapped v3.
 *
 * <p>Does NOT scrape Pinterest directly. Source cascade:
 * <ul>
 *   <li>L0: Music covers via {@link IosgramWrappedArtLoader} / {@link IosgramCoverCache}.</li>
 *   <li>L1: Optional SerpApi Free ({@code engine=google_images}) querying {@code site:pinterest.com}
 *       with editorial fallback (250 free searches/mo, no card).</li>
 *   <li>L2: Free open non-stock APIs — Openverse (no key), Wikimedia Commons (no key, compliant UA),
 *       and optional Flickr API (free non-commercial key, sorted by interestingness).</li>
 *   <li>L3: Procedural tinted gradient handled by {@link IosgramWrappedMoodboardView}.</li>
 * </ul>
 *
 * <p>Applies strict watermarked-stock &amp; marketplace blocklist, URL + 64-bit dHash dedupe,
 * MTProto download fallback ({@link IosgramHttp#downloadImageViaMtproto}), downsampling to &le;900 px,
 * and a bounded 50 MB LRU disk cache in {@code filesDir/iosgram_wrapped_media/}.
 */
public final class IosgramWrappedImageResolver {

    private static final long MAX_DISK_CACHE_BYTES = 50L * 1024L * 1024L;
    private static final int MAX_DECODE_PX = 900;
    private static final int MAX_DOWNLOAD_BYTES = 6 * 1024 * 1024;
    private static final String WIKI_UA = "iOSgramWrapped/33e (Android personal app; https://github.com/evakronvalde/iosgram-33e-recovery)";

    private static final LruCache<String, Bitmap> RAM_CACHE = new LruCache<String, Bitmap>(
        (int) Math.min(24 * 1024, Math.max(4 * 1024, Runtime.getRuntime().maxMemory() / 16384L))) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value == null ? 1 : Math.max(1, value.getByteCount() / 1024);
        }
    };

    public interface ProgressCallback {
        void onProgress(int done, int total, String detail);
    }

    public static final class ResolveOutcome {
        public final Map<String, List<String>> cardPaths = new LinkedHashMap<>();
        public final Map<String, List<IosgramWrappedCore.ImageCandidate>> cardCandidates = new LinkedHashMap<>();
    }

    private IosgramWrappedImageResolver() {
    }

    public static File mediaRootDir() {
        final File dir = new File(ApplicationLoader.getFilesDirFixed(), "iosgram_wrapped_media");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static File yearDir(int year) {
        final File dir = new File(mediaRootDir(), String.valueOf(year));
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static Bitmap loadCachedBitmap(String path) {
        if (TextUtils.isEmpty(path)) return null;
        final Bitmap cached = RAM_CACHE.get(path);
        if (cached != null && !cached.isRecycled()) return cached;
        final File f = new File(path);
        if (!f.exists() || f.length() < 128) return null;
        final Bitmap bmp = decodeSampled(f, MAX_DECODE_PX);
        if (bmp != null) RAM_CACHE.put(path, bmp);
        return bmp;
    }

    public static ResolveOutcome resolveAll(int account, int year,
                                            IosgramWrappedNarrative.WrappedNarrativeV1 narrative,
                                            AtomicBoolean cancelled,
                                            ProgressCallback cb) {
        final ResolveOutcome out = new ResolveOutcome();
        if (narrative == null || narrative.cards.isEmpty()) return out;

        final IosgramWrappedV3Store v3 = IosgramWrappedV3Store.getInstance(account);
        final Set<String> usedUrls = new HashSet<>();
        final List<Long> usedDHashes = new ArrayList<>();

        int totalSlots = 0;
        for (IosgramWrappedNarrative.CardNarrative c : narrative.cards) {
            if (c.composition.imageCount > 0 && !c.imageQueries.isEmpty()) {
                totalSlots += c.composition.imageCount;
            }
        }
        if (totalSlots == 0) return out;

        int doneSlots = 0;
        for (IosgramWrappedNarrative.CardNarrative c : narrative.cards) {
            if (cancelled.get()) break;
            final int want = c.composition.imageCount;
            if (want <= 0 || c.imageQueries.isEmpty()) continue;

            final int targetRgb = IosgramWrappedCore.ImageRanker.parseHexColor(c.accentHex, 0);
            final List<IosgramWrappedCore.ImageCandidate> pool = new ArrayList<>();
            for (String q : c.imageQueries) {
                if (cancelled.get()) break;
                final List<IosgramWrappedCore.ImageCandidate> fetched = searchCandidates(v3, q);
                if (fetched != null) pool.addAll(fetched);
                if (pool.size() >= 60) break;
            }
            out.cardCandidates.put(c.id, IosgramWrappedCore.ImageRanker.filterAndRank(
                pool, "square", targetRgb, null, null));

            final List<String> paths = new ArrayList<>();
            for (int slot = 0; slot < want && !cancelled.get(); slot++) {
                final String aspect = slot < c.composition.aspects.size()
                    ? c.composition.aspects.get(slot) : "square";
                final List<IosgramWrappedCore.ImageCandidate> ranked =
                    IosgramWrappedCore.ImageRanker.filterAndRank(pool, aspect, targetRgb, usedUrls, usedDHashes);

                String savedPath = "";
                for (int k = 0; k < Math.min(6, ranked.size()) && !cancelled.get(); k++) {
                    final IosgramWrappedCore.ImageCandidate cand = ranked.get(k);
                    final String downloaded = downloadAndDedupe(account, year, cand, usedDHashes);
                    if (!TextUtils.isEmpty(downloaded)) {
                        usedUrls.add(IosgramWrappedCore.ImageRanker.canonicalUrl(cand.url));
                        savedPath = downloaded;
                        break;
                    }
                }
                paths.add(savedPath);
                doneSlots++;
                if (cb != null) cb.onProgress(doneSlots, totalSlots, c.eyebrow);
            }
            out.cardPaths.put(c.id, paths);
        }

        trimDiskCacheLru();
        return out;
    }

    /** Downloads a single user-picked candidate (used for 1-tap photo replacement, 0 search API calls). */
    public static String downloadCandidateBlocking(int account, int year, IosgramWrappedCore.ImageCandidate cand) {
        if (cand == null || TextUtils.isEmpty(cand.url)) return "";
        final String path = downloadAndDedupe(account, year, cand, null);
        trimDiskCacheLru();
        return path;
    }

    private static List<IosgramWrappedCore.ImageCandidate> searchCandidates(IosgramWrappedV3Store v3, String rawQuery) {
        if (TextUtils.isEmpty(rawQuery)) return Collections.emptyList();
        final String q = rawQuery.trim();
        final String serpKey = IosgramWrappedSecrets.getSerpApiKey();
        final String flickrKey = IosgramWrappedSecrets.getFlickrKey();
        final String cacheKey = (serpKey.isEmpty() ? "open:" : "serp:") + (flickrKey.isEmpty() ? "" : "fl:") + q;
        final List<IosgramWrappedCore.ImageCandidate> cached = v3.loadCachedImageQuery(cacheKey);
        if (cached != null && !cached.isEmpty()) return cached;

        final List<IosgramWrappedCore.ImageCandidate> results = new ArrayList<>();

        // L1: SerpApi Google Images (site:pinterest.com first, then editorial web fallback)
        if (!serpKey.isEmpty()) {
            results.addAll(querySerpApiGoogleImages(serpKey, "site:pinterest.com " + q, "serpapi_pin"));
            final List<IosgramWrappedCore.ImageCandidate> clean =
                IosgramWrappedCore.ImageRanker.filterAndRank(results, "square", 0, null, null);
            if (clean.size() < 6) {
                results.addAll(querySerpApiGoogleImages(serpKey, q + " aesthetic editorial photography", "serpapi_web"));
            }
        }

        // L2: Flickr (optional free key — great for authentic digicam/film photography)
        if (results.size() < 12 && !flickrKey.isEmpty()) {
            results.addAll(queryFlickr(flickrKey, q));
        }

        // L2: Openverse (no key required)
        if (results.size() < 12) {
            results.addAll(queryOpenverse(q));
        }

        // L2: Wikimedia Commons (no key required, compliant User-Agent)
        if (results.size() < 12) {
            results.addAll(queryWikimedia(q));
        }

        if (!results.isEmpty()) {
            v3.saveCachedImageQuery(cacheKey, serpKey.isEmpty() ? "l2" : "l1", results);
        }
        return results;
    }

    private static List<IosgramWrappedCore.ImageCandidate> querySerpApiGoogleImages(String apiKey, String q, String sourceTag) {
        final List<IosgramWrappedCore.ImageCandidate> out = new ArrayList<>();
        try {
            final String url = "https://serpapi.com/search.json?engine=google_images&num=30&safe=active&hl=en&gl=us&q="
                + enc(q) + "&api_key=" + enc(apiKey);
            final IosgramHttp.HttpResult r = IosgramHttp.getWithHeaders(url, null, 15_000, 384 * 1024);
            if (!r.isOk()) return out;
            final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(r.body));
            final List<Object> imgs = root != null ? IosgramWrappedCore.MiniJson.asList(root.get("images_results")) : null;
            if (imgs == null) return out;
            for (Object o : imgs) {
                final Map<String, Object> m = IosgramWrappedCore.MiniJson.asMap(o);
                if (m == null) continue;
                final IosgramWrappedCore.ImageCandidate c = new IosgramWrappedCore.ImageCandidate();
                c.url = IosgramWrappedCore.MiniJson.str(m, "original", "");
                c.thumbUrl = IosgramWrappedCore.MiniJson.str(m, "thumbnail", "");
                c.source = sourceTag;
                c.domain = IosgramWrappedCore.ImageRanker.extractHost(IosgramWrappedCore.MiniJson.str(m, "link", c.url));
                c.title = IosgramWrappedCore.MiniJson.str(m, "title", "");
                c.width = IosgramWrappedCore.MiniJson.numInt(m, "original_width", 0);
                c.height = IosgramWrappedCore.MiniJson.numInt(m, "original_height", 0);
                if (!c.url.isEmpty()) out.add(c);
            }
        } catch (Throwable ignore) {}
        return out;
    }

    private static List<IosgramWrappedCore.ImageCandidate> queryOpenverse(String q) {
        final List<IosgramWrappedCore.ImageCandidate> out = new ArrayList<>();
        try {
            final String shortQ = shortenQuery(q, 5);
            final String url = "https://api.openverse.org/v1/images/?q=" + enc(shortQ)
                + "&page_size=24&mature=false&filter_dead=true";
            final IosgramHttp.HttpResult r = IosgramHttp.getWithHeaders(url, null, 12_000, 256 * 1024);
            if (!r.isOk()) return out;
            final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(r.body));
            final List<Object> items = root != null ? IosgramWrappedCore.MiniJson.asList(root.get("results")) : null;
            if (items == null) return out;
            for (Object o : items) {
                final Map<String, Object> m = IosgramWrappedCore.MiniJson.asMap(o);
                if (m == null) continue;
                final IosgramWrappedCore.ImageCandidate c = new IosgramWrappedCore.ImageCandidate();
                c.url = IosgramWrappedCore.MiniJson.str(m, "url", "");
                c.thumbUrl = IosgramWrappedCore.MiniJson.str(m, "thumbnail", "");
                c.source = "openverse";
                c.domain = IosgramWrappedCore.ImageRanker.extractHost(c.url);
                c.title = IosgramWrappedCore.MiniJson.str(m, "title", "");
                c.author = IosgramWrappedCore.MiniJson.str(m, "creator", "");
                c.license = IosgramWrappedCore.MiniJson.str(m, "license", "");
                c.width = IosgramWrappedCore.MiniJson.numInt(m, "width", 0);
                c.height = IosgramWrappedCore.MiniJson.numInt(m, "height", 0);
                if (!c.url.isEmpty()) out.add(c);
            }
        } catch (Throwable ignore) {}
        return out;
    }

    private static List<IosgramWrappedCore.ImageCandidate> queryWikimedia(String q) {
        final List<IosgramWrappedCore.ImageCandidate> out = new ArrayList<>();
        try {
            final String shortQ = shortenQuery(q, 4);
            final String url = "https://commons.wikimedia.org/w/api.php?action=query&generator=search"
                + "&gsrnamespace=6&gsrlimit=20&prop=imageinfo&iiprop=url|size|mime&iiurlwidth=900&format=json&gsrsearch="
                + enc(shortQ);
            final Map<String, String> hdrs = new HashMap<>();
            hdrs.put("User-Agent", WIKI_UA);
            final IosgramHttp.HttpResult r = IosgramHttp.getWithHeaders(url, hdrs, 12_000, 256 * 1024);
            if (!r.isOk()) return out;
            final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(r.body));
            final Map<String, Object> query = root != null ? IosgramWrappedCore.MiniJson.asMap(root.get("query")) : null;
            final Map<String, Object> pages = query != null ? IosgramWrappedCore.MiniJson.asMap(query.get("pages")) : null;
            if (pages == null) return out;
            for (Object po : pages.values()) {
                final Map<String, Object> pm = IosgramWrappedCore.MiniJson.asMap(po);
                final List<Object> ii = pm != null ? IosgramWrappedCore.MiniJson.asList(pm.get("imageinfo")) : null;
                if (ii == null || ii.isEmpty()) continue;
                final Map<String, Object> info = IosgramWrappedCore.MiniJson.asMap(ii.get(0));
                if (info == null) continue;
                final String mime = IosgramWrappedCore.MiniJson.str(info, "mime", "");
                if (!mime.startsWith("image/jpeg") && !mime.startsWith("image/png") && !mime.startsWith("image/webp")) continue;
                final IosgramWrappedCore.ImageCandidate c = new IosgramWrappedCore.ImageCandidate();
                c.url = IosgramWrappedCore.MiniJson.str(info, "thumburl", IosgramWrappedCore.MiniJson.str(info, "url", ""));
                c.thumbUrl = c.url;
                c.source = "wikimedia";
                c.domain = "upload.wikimedia.org";
                c.title = IosgramWrappedCore.MiniJson.str(pm, "title", "");
                c.width = IosgramWrappedCore.MiniJson.numInt(info, "thumbwidth", IosgramWrappedCore.MiniJson.numInt(info, "width", 0));
                c.height = IosgramWrappedCore.MiniJson.numInt(info, "thumbheight", IosgramWrappedCore.MiniJson.numInt(info, "height", 0));
                c.license = "Wikimedia";
                if (!c.url.isEmpty()) out.add(c);
            }
        } catch (Throwable ignore) {}
        return out;
    }

    private static List<IosgramWrappedCore.ImageCandidate> queryFlickr(String apiKey, String q) {
        final List<IosgramWrappedCore.ImageCandidate> out = new ArrayList<>();
        try {
            final String shortQ = shortenQuery(q, 5);
            final String url = "https://api.flickr.com/services/rest/?method=flickr.photos.search"
                + "&format=json&nojsoncallback=1&sort=interestingness-desc&safe_search=1&content_type=1"
                + "&media=photos&per_page=24&extras=url_l,url_c,url_z,url_m,owner_name,license"
                + "&api_key=" + enc(apiKey) + "&text=" + enc(shortQ);
            final IosgramHttp.HttpResult r = IosgramHttp.getWithHeaders(url, null, 12_000, 256 * 1024);
            if (!r.isOk()) return out;
            final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(r.body));
            final Map<String, Object> photos = root != null ? IosgramWrappedCore.MiniJson.asMap(root.get("photos")) : null;
            final List<Object> list = photos != null ? IosgramWrappedCore.MiniJson.asList(photos.get("photo")) : null;
            if (list == null) return out;
            for (Object o : list) {
                final Map<String, Object> m = IosgramWrappedCore.MiniJson.asMap(o);
                if (m == null) continue;
                String imgUrl = IosgramWrappedCore.MiniJson.str(m, "url_c", "");
                int w = IosgramWrappedCore.MiniJson.numInt(m, "width_c", 0);
                int h = IosgramWrappedCore.MiniJson.numInt(m, "height_c", 0);
                if (imgUrl.isEmpty()) {
                    imgUrl = IosgramWrappedCore.MiniJson.str(m, "url_z", IosgramWrappedCore.MiniJson.str(m, "url_m", ""));
                    w = IosgramWrappedCore.MiniJson.numInt(m, "width_z", IosgramWrappedCore.MiniJson.numInt(m, "width_m", 0));
                    h = IosgramWrappedCore.MiniJson.numInt(m, "height_z", IosgramWrappedCore.MiniJson.numInt(m, "height_m", 0));
                }
                if (imgUrl.isEmpty()) continue;
                final IosgramWrappedCore.ImageCandidate c = new IosgramWrappedCore.ImageCandidate();
                c.url = imgUrl;
                c.thumbUrl = IosgramWrappedCore.MiniJson.str(m, "url_m", imgUrl);
                c.source = "flickr";
                c.domain = IosgramWrappedCore.ImageRanker.extractHost(imgUrl);
                c.title = IosgramWrappedCore.MiniJson.str(m, "title", "");
                c.author = IosgramWrappedCore.MiniJson.str(m, "ownername", "");
                c.width = w;
                c.height = h;
                out.add(c);
            }
        } catch (Throwable ignore) {}
        return out;
    }

    private static String downloadAndDedupe(int account, int year, IosgramWrappedCore.ImageCandidate cand,
                                            List<Long> usedDHashes) {
        final String key = IosgramWrappedCore.sha256Hex(IosgramWrappedCore.ImageRanker.canonicalUrl(cand.url)).substring(0, 24);
        final File finalFile = new File(yearDir(year), key + ".jpg");
        if (finalFile.exists() && finalFile.length() > 512) {
            //noinspection ResultOfMethodCallIgnored
            finalFile.setLastModified(System.currentTimeMillis());
            return finalFile.getAbsolutePath();
        }
        final File tmp = new File(yearDir(year), key + ".tmp");
        try {
            final Map<String, String> hdrs = new HashMap<>();
            if ("wikimedia".equals(cand.source)) hdrs.put("User-Agent", WIKI_UA);
            boolean ok = IosgramHttp.downloadToFile(cand.url, hdrs, tmp, 12_000, MAX_DOWNLOAD_BYTES);
            if (!ok && !TextUtils.isEmpty(cand.thumbUrl) && !cand.thumbUrl.equals(cand.url)) {
                ok = IosgramHttp.downloadToFile(cand.thumbUrl, hdrs, tmp, 10_000, MAX_DOWNLOAD_BYTES);
            }
            if (!ok) {
                ok = IosgramHttp.downloadImageViaMtproto(account, cand.url, tmp);
            }
            if (!ok || !tmp.exists() || tmp.length() < 256) return "";

            final Bitmap bmp = decodeSampled(tmp, MAX_DECODE_PX);
            if (bmp == null) return "";
            if (Math.min(bmp.getWidth(), bmp.getHeight()) < 220) {
                bmp.recycle();
                return "";
            }
            final long dHash = computeBitmapDHash(bmp);
            if (usedDHashes != null && IosgramWrappedCore.ImageRanker.isNearDuplicate(dHash, usedDHashes)) {
                bmp.recycle();
                return "";
            }
            try (FileOutputStream fos = new FileOutputStream(finalFile)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 84, fos);
            }
            RAM_CACHE.put(finalFile.getAbsolutePath(), bmp);
            if (usedDHashes != null) usedDHashes.add(dHash);
            return finalFile.getAbsolutePath();
        } catch (Throwable ignore) {
            return "";
        } finally {
            if (tmp.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        }
    }

    private static long computeBitmapDHash(Bitmap src) {
        final Bitmap small = Bitmap.createScaledBitmap(src, 9, 8, true);
        final int[] gray = new int[72];
        int idx = 0;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 9; x++) {
                final int px = small.getPixel(x, y);
                gray[idx++] = (Color.red(px) * 77 + Color.green(px) * 150 + Color.blue(px) * 29) >> 8;
            }
        }
        if (small != src) small.recycle();
        return IosgramWrappedEntities.computeDHash9x8(gray);
    }

    private static Bitmap decodeSampled(File f, int maxPx) {
        try {
            final BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null;
            int sample = 1;
            final int maxDim = Math.max(opts.outWidth, opts.outHeight);
            while (maxDim / sample > maxPx * 2) sample *= 2;
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static String shortenQuery(String q, int maxWords) {
        final String[] parts = q.replace("aesthetic", "").replace("moodboard", "")
            .replace("pinterest", "").trim().split("\\s+");
        final StringBuilder sb = new StringBuilder();
        int added = 0;
        for (String p : parts) {
            if (p.length() < 2) continue;
            if (added > 0) sb.append(' ');
            sb.append(p);
            added++;
            if (added >= maxWords) break;
        }
        return sb.length() > 0 ? sb.toString() : q;
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, StandardCharsets.UTF_8.name());
        } catch (Throwable t) {
            return s;
        }
    }

    // ---- Cache Sizing & LRU Eviction ----------------------------------------------------------

    public static long cacheSizeBytes() {
        return dirSize(mediaRootDir());
    }

    private static long dirSize(File dir) {
        if (dir == null || !dir.exists()) return 0L;
        long sum = 0L;
        final File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                sum += f.isDirectory() ? dirSize(f) : f.length();
            }
        }
        return sum;
    }

    public static void trimDiskCacheLru() {
        try {
            final List<File> all = new ArrayList<>();
            collectFiles(mediaRootDir(), all);
            long total = 0L;
            for (File f : all) total += f.length();
            if (total <= MAX_DISK_CACHE_BYTES) return;
            Collections.sort(all, new Comparator<File>() {
                @Override
                public int compare(File a, File b) {
                    return Long.compare(a.lastModified(), b.lastModified());
                }
            });
            for (File f : all) {
                if (total <= MAX_DISK_CACHE_BYTES * 8 / 10) break;
                final long len = f.length();
                if (f.delete()) total -= len;
            }
        } catch (Throwable ignore) {}
    }

    private static void collectFiles(File dir, List<File> out) {
        final File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) collectFiles(f, out);
            else if (f.isFile()) out.add(f);
        }
    }

    public static void clearMediaForYear(int year) {
        RAM_CACHE.evictAll();
        deleteRecursive(yearDir(year));
    }

    public static void clearAll() {
        RAM_CACHE.evictAll();
        deleteRecursive(mediaRootDir());
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        final File[] kids = f.listFiles();
        if (kids != null) {
            for (File k : kids) deleteRecursive(k);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
