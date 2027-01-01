package org.telegram.ui.iosgram;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.Base64;
import android.util.LruCache;

import org.telegram.messenger.ApplicationLoader;

import java.io.File;
import java.io.FileOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dynamic, non-stock, strictly free ($0, no SMS/phone, no card) visual image resolver for Wrapped v3.
 *
 * <p>Replaces SerpApi (SMS-gated, unavailable in RU) and Flickr API (no free keys) with an
 * accessible multi-tier cascade:
 * <ul>
 *   <li>L0: Music covers via {@link IosgramWrappedArtLoader} / {@link IosgramCoverCache}.</li>
 *   <li>L1a: Optional Tavily Search API ({@code include_images: true}, 1,000 free/mo, email/GitHub signup).</li>
 *   <li>L1b: Optional Gemini API key reuse via {@code gemini-2.5-flash-lite} with free Google Search
 *       grounding ({@code groundingMetadata.groundingChunks} &rarr; {@code og:image}/{@code twitter:image}),
 *       capped at {@value #MAX_GEMINI_SEARCH_PER_DAY}/day and silently disabled for the session on 400/403/404
 *       (new projects without 2.5 access).</li>
 *   <li>L1c: Optional Unsplash API (50 req/hr free Demo mode, email signup; {@code plus.unsplash.com} blocked).</li>
 *   <li>L2 (zero API keys, works out of the box): Openverse (200 req/day, indexes Flickr CC / Wikimedia /
 *       Smithsonian / Rawpixel / WordPress), Wikipedia PageImages (EN + RU), Art Institute of Chicago
 *       IIIF public-domain art &amp; photography, Wikimedia Commons, and iTunes Search artwork.</li>
 *   <li>L2b (last-resort AI fallback only when zero real images download): Cloudflare Workers AI
 *       {@code @cf/black-forest-labs/flux-1-schnell} (~45 neurons of the 10,000/day free allowance,
 *       capped at {@value #MAX_CF_GEN_PER_RUN} images/run) using the user's existing Cloudflare key.</li>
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
    private static final int MAX_GEMINI_SEARCH_PER_DAY = 10;
    private static final int MAX_CF_GEN_PER_RUN = 6;
    private static final int CF_FLUX_NEURONS_EST = 45;
    private static final String WIKI_UA = "iOSgramWrapped/" + IosgramConfig.STAGE + " (Android personal app; https://github.com/evakronvalde/iosgram)";
    private static final String GEMINI_SEARCH_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-lite:generateContent";
    private static final String TAVILY_URL = "https://api.tavily.com/search";
    private static final String CF_FLUX_MODEL = "@cf/black-forest-labs/flux-1-schnell";

    private static final Pattern META_OG_FWD = Pattern.compile(
        "<meta[^>]+(?:property|name)\\s*=\\s*[\"'](?:og:image:secure_url|og:image|twitter:image:src|twitter:image)[\"'][^>]+content\\s*=\\s*[\"']([^\"'<>\\s]+)[\"']",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern META_OG_REV = Pattern.compile(
        "<meta[^>]+content\\s*=\\s*[\"']([^\"'<>\\s]+)[\"'][^>]+(?:property|name)\\s*=\\s*[\"'](?:og:image:secure_url|og:image|twitter:image:src|twitter:image)[\"']",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern CYRILLIC = Pattern.compile("[\\u0400-\\u04FF]");

    // Disabled by default: gemini-2.5-flash-lite was deprecated in Nov 2026 and routed to Gemini 3.x,
    // where google_search grounding is unavailable on free tier and billed ($14/1k) on paid projects.
    private static volatile boolean geminiSearchDisabled = true;
    private static volatile long tavilyBlockedUntilMs;
    private static volatile long unsplashBlockedUntilMs;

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

    public static void resetSessionFlags() {
        geminiSearchDisabled = true;
        tavilyBlockedUntilMs = 0L;
        unsplashBlockedUntilMs = 0L;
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
        final Map<String, Integer> srcHits = new LinkedHashMap<>();
        int downloadedOk = 0;
        final int[] cfGenCount = new int[]{0};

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
            final String queryHint = TextUtils.join(" ", c.imageQueries);
            final boolean isMediaCard = "music_persona".equals(c.id) || "culture_shelf".equals(c.id);
            final List<IosgramWrappedCore.ImageCandidate> pool = new ArrayList<>();
            for (String q : c.imageQueries) {
                if (cancelled.get()) break;
                final List<IosgramWrappedCore.ImageCandidate> fetched = searchCandidates(v3, q, isMediaCard);
                if (fetched != null) pool.addAll(fetched);
                if (pool.size() >= 60) break;
            }
            out.cardCandidates.put(c.id, IosgramWrappedCore.ImageRanker.filterAndRank(
                pool, "square", targetRgb, null, null, queryHint));

            final List<String> paths = new ArrayList<>();
            for (int slot = 0; slot < want && !cancelled.get(); slot++) {
                final String aspect = slot < c.composition.aspects.size()
                    ? c.composition.aspects.get(slot) : "square";
                final String slotHint = slot < c.imageQueries.size() ? c.imageQueries.get(slot) : queryHint;
                final List<IosgramWrappedCore.ImageCandidate> ranked =
                    IosgramWrappedCore.ImageRanker.filterAndRank(pool, aspect, targetRgb, usedUrls, usedDHashes, slotHint);

                String savedPath = "";
                for (int k = 0; k < Math.min(12, ranked.size()) && !cancelled.get(); k++) {
                    final IosgramWrappedCore.ImageCandidate cand = ranked.get(k);
                    final String downloaded = downloadAndDedupe(account, year, cand, usedDHashes);
                    if (!TextUtils.isEmpty(downloaded)) {
                        usedUrls.add(IosgramWrappedCore.ImageRanker.canonicalUrl(cand.url));
                        savedPath = downloaded;
                        downloadedOk++;
                        final String sk = !TextUtils.isEmpty(cand.source) ? cand.source : "other";
                        final Integer prev = srcHits.get(sk);
                        srcHits.put(sk, (prev == null ? 0 : prev) + 1);
                        break;
                    }
                }
                // L2b: Last-resort Cloudflare FLUX.1-schnell generation (only if zero real photos downloaded)
                if (TextUtils.isEmpty(savedPath) && cfGenCount[0] < MAX_CF_GEN_PER_RUN && !c.imageQueries.isEmpty()) {
                    final String q = c.imageQueries.get(slot % c.imageQueries.size());
                    final String generated = generateCloudflareFlux(year, q, slot);
                    if (!TextUtils.isEmpty(generated)) {
                        cfGenCount[0]++;
                        savedPath = generated;
                        downloadedOk++;
                        final Integer prev = srcHits.get("flux");
                        srcHits.put("flux", (prev == null ? 0 : prev) + 1);
                    }
                }
                paths.add(savedPath);
                doneSlots++;
                if (cb != null) cb.onProgress(doneSlots, totalSlots, c.eyebrow);
            }
            out.cardPaths.put(c.id, paths);
        }

        final StringBuilder diag = new StringBuilder();
        diag.append("dl=").append(downloadedOk).append('/').append(totalSlots);
        if (!srcHits.isEmpty()) {
            diag.append(" (");
            boolean first = true;
            for (Map.Entry<String, Integer> e : srcHits.entrySet()) {
                if (!first) diag.append(", ");
                diag.append(e.getKey()).append('=').append(e.getValue());
                first = false;
            }
            diag.append(')');
        }
        final String prevDiag = IosgramWrappedSecrets.getLastImageDiag();
        if (!TextUtils.isEmpty(prevDiag) && !prevDiag.startsWith("dl=")) {
            IosgramWrappedSecrets.setLastImageDiag(prevDiag + "; " + diag);
        } else {
            IosgramWrappedSecrets.setLastImageDiag(diag.toString());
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

    private static List<IosgramWrappedCore.ImageCandidate> searchCandidates(IosgramWrappedV3Store v3, String rawQuery, boolean isMediaCard) {
        if (TextUtils.isEmpty(rawQuery)) return Collections.emptyList();
        final String q = rawQuery.trim();
        final String tavilyKey = IosgramWrappedSecrets.getTavilyKey();
        final String geminiKey = IosgramWrappedSecrets.getGeminiKey();
        final String unsplashKey = IosgramWrappedSecrets.getUnsplashKey();
        final String cacheKey = "v4:"
            + (isMediaCard ? "m:" : "")
            + (tavilyKey.isEmpty() ? "" : "tv:")
            + (unsplashKey.isEmpty() ? "" : "un:")
            + ((!geminiKey.isEmpty() && !geminiSearchDisabled) ? "gm:" : "")
            + q;
        final List<IosgramWrappedCore.ImageCandidate> cached = v3.loadCachedImageQuery(cacheKey);
        if (cached != null && !cached.isEmpty()) return cached;

        final List<IosgramWrappedCore.ImageCandidate> results = new ArrayList<>();
        final long now = System.currentTimeMillis();

        // L1a: Tavily Search API (1,000 free/mo, email/GitHub signup, no SMS or card)
        if (!tavilyKey.isEmpty() && now >= tavilyBlockedUntilMs) {
            final String ql = q.toLowerCase(Locale.US);
            final String tvQuery = (ql.contains("photo") || ql.contains("aesthetic") || ql.contains("film") || ql.contains("35mm"))
                ? q : (q + " photo");
            results.addAll(queryTavily(tavilyKey, tvQuery));
        }

        // L1b: Reuse existing Gemini API key via gemini-2.5-flash-lite + free Google Search grounding
        if (results.size() < 4 && !geminiKey.isEmpty() && !geminiSearchDisabled
            && IosgramWrappedSecrets.isAiEnabled()
            && !IosgramWrappedSecrets.isFrozen402(IosgramWrappedCore.FreeTierGuard.P_GEMINI)
            && IosgramWrappedSecrets.getGeminiSearchUsed() < MAX_GEMINI_SEARCH_PER_DAY) {
            results.addAll(queryGeminiSearchGrounding(geminiKey, q));
        }

        // L1c: Optional Unsplash API (50 req/hr free Demo mode, email signup, no SMS or card)
        if (results.size() < 6 && !unsplashKey.isEmpty() && now >= unsplashBlockedUntilMs) {
            results.addAll(queryUnsplash(unsplashKey, q));
        }

        // If curated L1 sources already returned enough usable candidates, skip archival L2
        // (prevents museum statues/vases, coats of arms, engravings, and podcast logos polluting cards).
        if (results.size() < 5) {
            // L2a: Openverse (no key; retry with tighter 2-word query when 0 hits)
            final List<IosgramWrappedCore.ImageCandidate> ov = queryOpenverse(q);
            if (ov.isEmpty()) {
                final String q2 = shortenQuery(q, 2);
                if (!q2.isEmpty() && !q2.equalsIgnoreCase(q)) ov.addAll(queryOpenverse(q2));
            }
            results.addAll(ov);
        }

        // L2b: iTunes Search artwork (no key; ONLY albums/movies on media cards, never podcasts)
        if (isMediaCard && results.size() < 6) {
            results.addAll(queryItunesArtwork(q));
        }

        // L2c: Wikipedia PageImages (no key; use concise 3-word core for broad & entity queries)
        if (results.size() < 4) {
            final String wpQ = isMediaCard ? shortenQuery(q, 4) : shortenQuery(q, 3);
            results.addAll(queryWikipediaPageImages(wpQ, CYRILLIC.matcher(wpQ).find() ? "ru" : "en"));
            if (results.size() < 3 && CYRILLIC.matcher(wpQ).find()) {
                results.addAll(queryWikipediaPageImages(wpQ, "en"));
            }
        }

        // L2d: Wikimedia Commons (fallback; retry with 2-word core when 0 hits)
        if (results.size() < 3) {
            final List<IosgramWrappedCore.ImageCandidate> wm = queryWikimedia(q);
            if (wm.isEmpty()) {
                final String q2 = shortenQuery(q, 2);
                if (!q2.isEmpty() && !q2.equalsIgnoreCase(q)) wm.addAll(queryWikimedia(q2));
            }
            results.addAll(wm);
        }

        // L2e: Art Institute of Chicago public-domain IIIF (strict last-resort fallback)
        if (results.size() < 2) {
            results.addAll(queryArtInstituteChicago(q));
        }

        if (!results.isEmpty()) {
            v3.saveCachedImageQuery(cacheKey, (!tavilyKey.isEmpty() || !unsplashKey.isEmpty()) ? "l1_v4" : "l2_v4", results);
        }
        return results;
    }

    // ---- L1a: Tavily Search API ---------------------------------------------------------------

    private static List<IosgramWrappedCore.ImageCandidate> queryTavily(String apiKey, String q) {
        final List<IosgramWrappedCore.ImageCandidate> out = new ArrayList<>();
        try {
            final Map<String, Object> body = new LinkedHashMap<>();
            body.put("query", q);
            body.put("search_depth", "basic");
            body.put("include_images", Boolean.TRUE);
            body.put("include_image_descriptions", Boolean.TRUE);
            body.put("max_results", 8);
            body.put("exclude_domains", java.util.Arrays.asList(
                "shutterstock.com", "gettyimages.com", "istockphoto.com", "alamy.com",
                "depositphotos.com", "dreamstime.com", "123rf.com", "vecteezy.com",
                "freepik.com", "amazon.com", "ebay.com", "etsy.com", "wildberries.ru",
                "ozon.ru", "aliexpress.com", "wikipedia.org", "wikimedia.org"
            ));

            final Map<String, String> hdrs = new HashMap<>();
            hdrs.put("Authorization", "Bearer " + apiKey);

            final IosgramHttp.HttpResult r = IosgramHttp.postJson(
                TAVILY_URL, hdrs, IosgramWrappedCore.MiniJson.stringify(body), 10_000, 16_000, 384 * 1024);
            if (r.code == 401 || r.code == 402 || r.code == 403) {
                tavilyBlockedUntilMs = System.currentTimeMillis() + 10L * 60_000L;
                IosgramWrappedSecrets.setLastImageDiag("Tavily: HTTP " + r.code + " (check VPN/key/quota)");
                return out;
            }
            if (r.code == 429) {
                tavilyBlockedUntilMs = System.currentTimeMillis() + 5L * 60_000L;
                IosgramWrappedSecrets.setLastImageDiag("Tavily: HTTP 429 (rate limit)");
                return out;
            }
            if (!r.isOk()) {
                IosgramWrappedSecrets.setLastImageDiag("Tavily: HTTP " + r.code
                    + (!TextUtils.isEmpty(r.error) ? (" (" + r.error + ")") : ""));
                return out;
            }

            final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(r.body));
            if (root == null) return out;

            final List<Object> images = IosgramWrappedCore.MiniJson.asList(root.get("images"));
            if (images != null) {
                for (Object o : images) {
                    if (o instanceof String) {
                        addSimpleCandidate(out, (String) o, "tavily", q);
                    } else {
                        final Map<String, Object> m = IosgramWrappedCore.MiniJson.asMap(o);
                        if (m != null) {
                            addSimpleCandidate(out,
                                IosgramWrappedCore.MiniJson.str(m, "url", ""),
                                "tavily",
                                IosgramWrappedCore.MiniJson.str(m, "description", q));
                        }
                    }
                }
            }

            final List<Object> res = IosgramWrappedCore.MiniJson.asList(root.get("results"));
            if (res != null) {
                for (Object ro : res) {
                    final Map<String, Object> rm = IosgramWrappedCore.MiniJson.asMap(ro);
                    if (rm == null) continue;
                    final String title = IosgramWrappedCore.MiniJson.str(rm, "title", q);
                    final List<Object> rImgs = IosgramWrappedCore.MiniJson.asList(rm.get("images"));
                    if (rImgs == null) continue;
                    for (Object io : rImgs) {
                        if (io instanceof String) addSimpleCandidate(out, (String) io, "tavily", title);
                    }
                }
            }
            IosgramWrappedSecrets.setLastImageDiag("Tavily: OK (" + out.size() + " imgs)");
        } catch (Throwable ignore) {}
        return out;
    }

    // ---- L1b: Gemini 2.5 Flash-Lite + Free Google Search Grounding ----------------------------

    private static List<IosgramWrappedCore.ImageCandidate> queryGeminiSearchGrounding(String apiKey, String q) {
        final List<IosgramWrappedCore.ImageCandidate> out = new ArrayList<>();
        try {
            final Map<String, Object> part = new LinkedHashMap<>();
            part.put("text", "Find 5 notable public web pages (articles, galleries, film/music/photo pages) with strong editorial photography representing: " + shortenQuery(q, 8) + ". Reply briefly with page titles.");
            final Map<String, Object> content = new LinkedHashMap<>();
            content.put("parts", Collections.singletonList(part));
            final Map<String, Object> tool = new LinkedHashMap<>();
            tool.put("google_search", Collections.emptyMap());
            final Map<String, Object> body = new LinkedHashMap<>();
            body.put("contents", Collections.singletonList(content));
            body.put("tools", Collections.singletonList(tool));

            final Map<String, String> hdrs = new HashMap<>();
            hdrs.put("x-goog-api-key", apiKey);

            IosgramWrappedSecrets.incrementGeminiSearch();
            final IosgramHttp.HttpResult r = IosgramHttp.postJson(
                GEMINI_SEARCH_URL, hdrs, IosgramWrappedCore.MiniJson.stringify(body), 10_000, 15_000, 384 * 1024);
            if (r.code == 400 || r.code == 403 || r.code == 404) {
                geminiSearchDisabled = true;
                return out;
            }
            if (!r.isOk()) return out;

            final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(r.body));
            final List<Object> cands = root != null ? IosgramWrappedCore.MiniJson.asList(root.get("candidates")) : null;
            if (cands == null || cands.isEmpty()) return out;
            final Map<String, Object> first = IosgramWrappedCore.MiniJson.asMap(cands.get(0));
            final Map<String, Object> gm = first != null ? IosgramWrappedCore.MiniJson.asMap(first.get("groundingMetadata")) : null;
            final List<Object> chunks = gm != null ? IosgramWrappedCore.MiniJson.asList(gm.get("groundingChunks")) : null;
            if (chunks == null) return out;

            int probed = 0;
            for (Object co : chunks) {
                if (probed >= 5 || out.size() >= 6) break;
                final Map<String, Object> cm = IosgramWrappedCore.MiniJson.asMap(co);
                final Map<String, Object> web = cm != null ? IosgramWrappedCore.MiniJson.asMap(cm.get("web")) : null;
                if (web == null) continue;
                final String uri = IosgramWrappedCore.MiniJson.str(web, "uri", "");
                final String title = IosgramWrappedCore.MiniJson.str(web, "title", q);
                if (!uri.startsWith("http")) continue;
                final String low = uri.toLowerCase(Locale.US);
                if (low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".png") || low.endsWith(".webp")) {
                    addSimpleCandidate(out, uri, "gemini_search", title);
                    continue;
                }
                probed++;
                final String og = fetchOpenGraphImage(uri);
                if (!TextUtils.isEmpty(og)) {
                    addSimpleCandidate(out, og, "gemini_search", title);
                }
            }
        } catch (Throwable ignore) {}
        return out;
    }

    private static String fetchOpenGraphImage(String pageUrl) {
        try {
            final Map<String, String> hdrs = new HashMap<>();
            hdrs.put("User-Agent", WIKI_UA);
            hdrs.put("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5");
            final IosgramHttp.HttpResult r = IosgramHttp.getWithHeaders(pageUrl, hdrs, 6_000, 48 * 1024);
            if (!r.isOk() || TextUtils.isEmpty(r.body)) return "";
            Matcher m = META_OG_FWD.matcher(r.body);
            if (!m.find()) {
                m = META_OG_REV.matcher(r.body);
                if (!m.find()) return "";
            }
            String found = m.group(1);
            if (found == null) return "";
            found = found.replace("&amp;", "&").trim();
            if (found.startsWith("//")) found = "https:" + found;
            return found.startsWith("http") ? found : "";
        } catch (Throwable ignore) {
            return "";
        }
    }

    // ---- L1c: Optional Unsplash API -----------------------------------------------------------

    private static List<IosgramWrappedCore.ImageCandidate> queryUnsplash(String accessKey, String q) {
        final List<IosgramWrappedCore.ImageCandidate> out = new ArrayList<>();
        try {
            final String shortQ = shortenQuery(q, 5);
            final String url = "https://api.unsplash.com/search/photos?query=" + enc(shortQ)
                + "&per_page=20&content_filter=high";
            final Map<String, String> hdrs = new HashMap<>();
            hdrs.put("Authorization", "Client-ID " + accessKey);
            hdrs.put("Accept-Version", "v1");

            final IosgramHttp.HttpResult r = IosgramHttp.getWithHeaders(url, hdrs, 10_000, 256 * 1024);
            if (r.code == 401 || r.code == 403 || r.code == 429) {
                unsplashBlockedUntilMs = System.currentTimeMillis() + 30L * 60_000L;
                return out;
            }
            if (!r.isOk()) return out;

            final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(r.body));
            final List<Object> items = root != null ? IosgramWrappedCore.MiniJson.asList(root.get("results")) : null;
            if (items == null) return out;
            for (Object o : items) {
                final Map<String, Object> m = IosgramWrappedCore.MiniJson.asMap(o);
                if (m == null) continue;
                final Map<String, Object> urls = IosgramWrappedCore.MiniJson.asMap(m.get("urls"));
                if (urls == null) continue;
                final String regular = IosgramWrappedCore.MiniJson.str(urls, "regular", "");
                if (regular.isEmpty() || regular.contains("plus.unsplash.com")) continue;
                final IosgramWrappedCore.ImageCandidate c = new IosgramWrappedCore.ImageCandidate();
                c.url = regular;
                c.thumbUrl = IosgramWrappedCore.MiniJson.str(urls, "small", regular);
                c.source = "unsplash";
                c.domain = IosgramWrappedCore.ImageRanker.extractHost(regular);
                c.title = IosgramWrappedCore.MiniJson.str(m, "alt_description", IosgramWrappedCore.MiniJson.str(m, "description", shortQ));
                final Map<String, Object> user = IosgramWrappedCore.MiniJson.asMap(m.get("user"));
                c.author = user != null ? IosgramWrappedCore.MiniJson.str(user, "name", "") : "";
                c.license = "Unsplash";
                c.width = IosgramWrappedCore.MiniJson.numInt(m, "width", 0);
                c.height = IosgramWrappedCore.MiniJson.numInt(m, "height", 0);
                out.add(c);
            }
        } catch (Throwable ignore) {}
        return out;
    }

    // ---- L2a: Openverse (no key, 200 req/day) -------------------------------------------------

    private static List<IosgramWrappedCore.ImageCandidate> queryOpenverse(String q) {
        final List<IosgramWrappedCore.ImageCandidate> out = new ArrayList<>();
        try {
            final String shortQ = shortenQuery(q, 5);
            final String url = "https://api.openverse.org/v1/images/?q=" + enc(shortQ)
                + "&page_size=24&mature=false&filter_dead=true";
            final Map<String, String> hdrs = new HashMap<>();
            hdrs.put("User-Agent", WIKI_UA);
            final IosgramHttp.HttpResult r = IosgramHttp.getWithHeaders(url, hdrs, 12_000, 256 * 1024);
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

    // ---- L2b: Wikipedia PageImages (no key, EN + RU) ------------------------------------------

    private static List<IosgramWrappedCore.ImageCandidate> queryWikipediaPageImages(String q, String lang) {
        final List<IosgramWrappedCore.ImageCandidate> out = new ArrayList<>();
        try {
            final String shortQ = shortenQuery(q, 5);
            final String url = "https://" + lang + ".wikipedia.org/w/api.php?action=query&generator=search"
                + "&gsrlimit=12&prop=pageimages&piprop=thumbnail|original&pithumbsize=900&format=json&gsrsearch="
                + enc(shortQ);
            final Map<String, String> hdrs = new HashMap<>();
            hdrs.put("User-Agent", WIKI_UA);
            final IosgramHttp.HttpResult r = IosgramHttp.getWithHeaders(url, hdrs, 10_000, 192 * 1024);
            if (!r.isOk()) return out;
            final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(r.body));
            final Map<String, Object> query = root != null ? IosgramWrappedCore.MiniJson.asMap(root.get("query")) : null;
            final Map<String, Object> pages = query != null ? IosgramWrappedCore.MiniJson.asMap(query.get("pages")) : null;
            if (pages == null) return out;
            for (Object po : pages.values()) {
                final Map<String, Object> pm = IosgramWrappedCore.MiniJson.asMap(po);
                if (pm == null) continue;
                final Map<String, Object> thumb = IosgramWrappedCore.MiniJson.asMap(pm.get("thumbnail"));
                final Map<String, Object> orig = IosgramWrappedCore.MiniJson.asMap(pm.get("original"));
                final Map<String, Object> pick = thumb != null ? thumb : orig;
                if (pick == null) continue;
                final String src = IosgramWrappedCore.MiniJson.str(pick, "source", "");
                if (src.isEmpty() || src.toLowerCase(Locale.US).endsWith(".svg")) continue;
                final IosgramWrappedCore.ImageCandidate c = new IosgramWrappedCore.ImageCandidate();
                c.url = src;
                c.thumbUrl = src;
                c.source = "wikipedia";
                c.domain = IosgramWrappedCore.ImageRanker.extractHost(src);
                c.title = IosgramWrappedCore.MiniJson.str(pm, "title", shortQ);
                c.width = IosgramWrappedCore.MiniJson.numInt(pick, "width", 0);
                c.height = IosgramWrappedCore.MiniJson.numInt(pick, "height", 0);
                c.license = "Wikipedia";
                out.add(c);
            }
        } catch (Throwable ignore) {}
        return out;
    }

    // ---- L2c: Art Institute of Chicago Public-Domain IIIF (no key) ----------------------------

    private static List<IosgramWrappedCore.ImageCandidate> queryArtInstituteChicago(String q) {
        final List<IosgramWrappedCore.ImageCandidate> out = new ArrayList<>();
        try {
            final String shortQ = shortenQuery(q, 4);
            final String url = "https://api.artic.edu/api/v1/artworks/search?q=" + enc(shortQ)
                + "&query[term][is_public_domain]=true&fields=id,title,image_id,artist_title&limit=14";
            final Map<String, String> hdrs = new HashMap<>();
            hdrs.put("User-Agent", WIKI_UA);
            final IosgramHttp.HttpResult r = IosgramHttp.getWithHeaders(url, hdrs, 10_000, 192 * 1024);
            if (!r.isOk()) return out;
            final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(r.body));
            if (root == null) return out;
            final Map<String, Object> cfg = IosgramWrappedCore.MiniJson.asMap(root.get("config"));
            final String iiifBase = cfg != null
                ? IosgramWrappedCore.MiniJson.str(cfg, "iiif_url", "https://www.artic.edu/iiif/2")
                : "https://www.artic.edu/iiif/2";
            final List<Object> data = IosgramWrappedCore.MiniJson.asList(root.get("data"));
            if (data == null) return out;
            for (Object o : data) {
                final Map<String, Object> m = IosgramWrappedCore.MiniJson.asMap(o);
                if (m == null) continue;
                final String imageId = IosgramWrappedCore.MiniJson.str(m, "image_id", "");
                if (imageId.isEmpty()) continue;
                final IosgramWrappedCore.ImageCandidate c = new IosgramWrappedCore.ImageCandidate();
                c.url = iiifBase + "/" + imageId + "/full/843,/0/default.jpg";
                c.thumbUrl = iiifBase + "/" + imageId + "/full/400,/0/default.jpg";
                c.source = "artic";
                c.domain = "www.artic.edu";
                c.title = IosgramWrappedCore.MiniJson.str(m, "title", shortQ);
                c.author = IosgramWrappedCore.MiniJson.str(m, "artist_title", "");
                c.license = "CC0";
                c.width = 843;
                c.height = 843;
                out.add(c);
            }
        } catch (Throwable ignore) {}
        return out;
    }

    // ---- L2d: Wikimedia Commons (no key) ------------------------------------------------------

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

    // ---- L2e: iTunes Search Artwork (no key) --------------------------------------------------

    private static List<IosgramWrappedCore.ImageCandidate> queryItunesArtwork(String q) {
        final List<IosgramWrappedCore.ImageCandidate> out = new ArrayList<>();
        try {
            final String shortQ = shortenQuery(q, 4);
            final String url = "https://itunes.apple.com/search?term=" + enc(shortQ)
                + "&media=all&entity=album,movie&limit=6";
            final IosgramHttp.HttpResult r = IosgramHttp.getWithHeaders(url, null, 8_000, 128 * 1024);
            if (!r.isOk()) return out;
            final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(r.body));
            final List<Object> items = root != null ? IosgramWrappedCore.MiniJson.asList(root.get("results")) : null;
            if (items == null) return out;
            for (Object o : items) {
                final Map<String, Object> m = IosgramWrappedCore.MiniJson.asMap(o);
                if (m == null) continue;
                String art = IosgramWrappedCore.MiniJson.str(m, "artworkUrl100", "");
                if (art.isEmpty()) continue;
                art = art.replace("100x100bb", "600x600bb");
                final IosgramWrappedCore.ImageCandidate c = new IosgramWrappedCore.ImageCandidate();
                c.url = art;
                c.thumbUrl = art;
                c.source = "itunes";
                c.domain = IosgramWrappedCore.ImageRanker.extractHost(art);
                c.title = IosgramWrappedCore.MiniJson.str(m, "collectionName", IosgramWrappedCore.MiniJson.str(m, "trackName", shortQ));
                c.author = IosgramWrappedCore.MiniJson.str(m, "artistName", "");
                c.width = 600;
                c.height = 600;
                out.add(c);
            }
        } catch (Throwable ignore) {}
        return out;
    }

    // ---- L2b: Last-Resort Cloudflare Workers AI FLUX.1-schnell (~45 neurons) ------------------

    private static String generateCloudflareFlux(int year, String q, int slot) {
        final String token = IosgramWrappedSecrets.getCloudflareToken();
        final String accId = IosgramWrappedSecrets.getCloudflareAccountId();
        if (TextUtils.isEmpty(token) || TextUtils.isEmpty(accId)) return "";
        if (IosgramWrappedSecrets.isFrozen402(IosgramWrappedCore.FreeTierGuard.P_CLOUDFLARE)) return "";
        if (IosgramWrappedSecrets.getCloudflareNeuronsUsed() + CF_FLUX_NEURONS_EST > IosgramWrappedCore.CF_NEURON_SOFT_CAP) return "";

        final String key = IosgramWrappedCore.sha256Hex("cf_flux:" + q + ":" + slot).substring(0, 24);
        final File finalFile = new File(yearDir(year), "cf_" + key + ".jpg");
        if (finalFile.exists() && finalFile.length() > 1024) {
            return finalFile.getAbsolutePath();
        }
        try {
            final String prompt = "editorial 35mm film photography, " + q + ", atmospheric natural lighting, subtle grain, no text, no watermark";
            final Map<String, Object> body = new LinkedHashMap<>();
            body.put("prompt", prompt.length() > 1800 ? prompt.substring(0, 1800) : prompt);
            body.put("steps", 4);

            final Map<String, String> hdrs = new HashMap<>();
            hdrs.put("Authorization", "Bearer " + token);

            final String url = IosgramWrappedCore.FreeTierGuard.buildCloudflareUrl(accId, CF_FLUX_MODEL);
            final IosgramHttp.HttpResult r = IosgramHttp.postJson(
                url, hdrs, IosgramWrappedCore.MiniJson.stringify(body), 12_000, 25_000, 4 * 1024 * 1024);
            if (r.code == 402) {
                IosgramWrappedSecrets.markFrozen402(IosgramWrappedCore.FreeTierGuard.P_CLOUDFLARE);
                return "";
            }
            if (!r.isOk()) return "";

            IosgramWrappedSecrets.addCloudflareNeurons(CF_FLUX_NEURONS_EST);
            final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(r.body));
            final Map<String, Object> result = root != null ? IosgramWrappedCore.MiniJson.asMap(root.get("result")) : null;
            final String b64 = result != null ? IosgramWrappedCore.MiniJson.str(result, "image", "") : "";
            if (b64.isEmpty()) return "";

            final byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
            if (bytes == null || bytes.length < 1024) return "";
            final Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bmp == null) return "";
            try (FileOutputStream fos = new FileOutputStream(finalFile)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 86, fos);
            }
            RAM_CACHE.put(finalFile.getAbsolutePath(), bmp);
            return finalFile.getAbsolutePath();
        } catch (Throwable ignore) {
            return "";
        }
    }

    private static void addSimpleCandidate(List<IosgramWrappedCore.ImageCandidate> out, String url, String source, String title) {
        if (TextUtils.isEmpty(url) || !url.startsWith("http")) return;
        final IosgramWrappedCore.ImageCandidate c = new IosgramWrappedCore.ImageCandidate();
        c.url = url.trim();
        c.thumbUrl = c.url;
        c.source = source;
        c.domain = IosgramWrappedCore.ImageRanker.extractHost(c.url);
        c.title = title != null ? title : "";
        out.add(c);
    }

    // ---- Download, Decode, Dedupe -------------------------------------------------------------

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
            if ("wikimedia".equals(cand.source) || "wikipedia".equals(cand.source) || "openverse".equals(cand.source)) {
                hdrs.put("User-Agent", WIKI_UA);
            } else if ("artic".equals(cand.source)) {
                hdrs.put("User-Agent", WIKI_UA);
                hdrs.put("Referer", "https://www.artic.edu/");
            }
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
