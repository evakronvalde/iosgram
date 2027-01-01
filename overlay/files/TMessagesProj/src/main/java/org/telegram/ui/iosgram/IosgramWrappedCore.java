package org.telegram.ui.iosgram;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java core engine for Wrapped v3:
 * <ul>
 *   <li>{@link MiniJson}: zero-dependency strict JSON parser &amp; serializer (works on plain JDK).</li>
 *   <li>{@link FreeTierGuard}: compile-time allowlist ensuring strictly $0 / 0 RUB permanent free tiers.</li>
 *   <li>{@link SeasonClock}: Dec 15 – Jan 20 rollover, default target year, and ETA formatting.</li>
 *   <li>{@link ImageRanker}: non-stock domain filter, dedupe (URL + 64-bit dHash), and scoring.</li>
 *   <li>{@link SummaryBuilder}: builds the anonymized, token-budgeted {@link WrappedSummaryV1} JSON
 *       with atomic evidence IDs {@code e01..eN} and deterministic SHA-256 hash.</li>
 * </ul>
 */
public final class IosgramWrappedCore {

    public static final String SCHEMA_SUMMARY = "wrapped_summary_v1";
    public static final String SCHEMA_NARRATIVE = "wrapped_narrative_v1";

    public static final int SUMMARY_TOKEN_TARGET = 14000;
    public static final int SUMMARY_TOKEN_HARD_CAP = 18000;
    public static final int SUMMARY_TOKEN_COMPACT = 4200;
    public static final int MAX_REQS_PER_RUN = 6;
    public static final int MAX_REQS_PER_DAY = 20;
    public static final int MAX_REQS_PER_DAY_WITH_REGEN = 28;
    public static final int CF_NEURON_SOFT_CAP = 8000;
    public static final int CF_NEURON_HARD_CAP = 10000;

    private IosgramWrappedCore() {
    }

    // ---- Season Clock & ETA -------------------------------------------------------------------

    public static final class SeasonClock {
        private SeasonClock() {}

        /**
         * Before Dec 15 shows previous year; on/after Dec 15 switches to current year.
         * @param calMonth0 0-based month (0 = Jan, 11 = Dec).
         */
        public static int defaultWrappedYear(int calYear, int calMonth0, int calDom) {
            if (calMonth0 == 11 && calDom >= 15) {
                return calYear;
            }
            return calYear - 1;
        }

        /** Celebratory New Year banner window: Dec 15 – Jan 20 inclusive. */
        public static boolean isNewYearBannerWindow(int calMonth0, int calDom) {
            return (calMonth0 == 11 && calDom >= 15) || (calMonth0 == 0 && calDom <= 20);
        }

        public static String formatEta(long seconds, boolean ru) {
            if (seconds < 0L) {
                return ru ? "Оцениваем оставшееся время…" : "Estimating time left…";
            }
            if (seconds <= 5L) {
                return ru ? "Почти готово…" : "Almost done…";
            }
            if (seconds < 60L) {
                final long rounded = Math.max(5L, ((seconds + 2L) / 5L) * 5L);
                return ru ? ("Осталось ~" + rounded + " с") : ("About " + rounded + "s left");
            }
            final long mins = seconds / 60L;
            final long rem = seconds % 60L;
            if (mins >= 60L) {
                final long hrs = mins / 60L;
                final long rm = mins % 60L;
                return ru
                    ? ("Осталось ~" + hrs + " ч " + rm + " мин")
                    : ("About " + hrs + "h " + rm + "m left");
            }
            if (rem < 10L) {
                return ru ? ("Осталось ~" + mins + " мин") : ("About " + mins + " min left");
            }
            final long rSec = (rem / 10L) * 10L;
            return ru
                ? ("Осталось ~" + mins + " мин " + rSec + " с")
                : ("About " + mins + "m " + rSec + "s left");
        }
    }

    // ---- FreeTierGuard (strictly $0 / 0 RUB) --------------------------------------------------

    public static final class ProviderSpec {
        public final String providerId;
        public final String modelId;
        public final String endpointUrl;
        public final boolean requiresBatching;
        public final String displayLabel;

        ProviderSpec(String providerId, String modelId, String endpointUrl,
                     boolean requiresBatching, String displayLabel) {
            this.providerId = providerId;
            this.modelId = modelId;
            this.endpointUrl = endpointUrl;
            this.requiresBatching = requiresBatching;
            this.displayLabel = displayLabel;
        }
    }

    public static final class FreeTierGuard {
        public static final String P_GEMINI = "gemini";
        public static final String P_ZAI = "zai";
        public static final String P_OPENROUTER = "openrouter";
        public static final String P_CLOUDFLARE = "cloudflare";
        public static final String P_GROQ = "groq";

        public static final String URL_GEMINI_PREFIX = "https://generativelanguage.googleapis.com/v1beta/models/";
        public static final String URL_ZAI = "https://api.z.ai/api/paas/v4/chat/completions";
        public static final String URL_OPENROUTER = "https://openrouter.ai/api/v1/chat/completions";
        public static final String URL_OPENROUTER_KEY = "https://openrouter.ai/api/v1/key";
        public static final String URL_CF_PREFIX = "https://api.cloudflare.com/client/v4/accounts/";
        public static final String URL_GROQ = "https://api.groq.com/openai/v1/chat/completions";

        private static final Set<String> GEMINI_MODELS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite",
            "gemini-4-hydrogen",
            "gemini-3.6-flash",
            "gemini-3.1-flash-lite"
        )));

        private static final Set<String> ZAI_MODELS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "glm-4.7-flash",
            "glm-4.5-flash"
        )));

        private static final Set<String> OPENROUTER_MODELS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "google/gemma-4-31b-it:free",
            "google/gemma-4-26b-a4b-it:free",
            "meta/muse-ember-1.1:free",
            "nvidia/nemotron-3-ultra-550b-a55b:free",
            "openrouter/free"
        )));

        private static final Set<String> CLOUDFLARE_MODELS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "@cf/google/gemma-4-26b-a4b-it",
            "@cf/zai-org/glm-4.7-flash",
            "@cf/openai/gpt-oss-120b",
            "@cf/openai/gpt-oss-20b"
        )));

        private static final Set<String> GROQ_MODELS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "openai/gpt-oss-120b",
            "openai/gpt-oss-20b",
            "qwen/qwen3.8-27b"
        )));

        /** Default seamless fallback chain (Profile A). */
        public static final List<ProviderSpec> DEFAULT_CHAIN = Collections.unmodifiableList(Arrays.asList(
            new ProviderSpec(P_GEMINI, "gemini-3.8-flash",
                URL_GEMINI_PREFIX + "gemini-3.8-flash:generateContent", false, "Gemini 3.8 Flash"),
            new ProviderSpec(P_GEMINI, "gemini-3.5-flash-lite",
                URL_GEMINI_PREFIX + "gemini-3.5-flash-lite:generateContent", false, "Gemini 3.5 Flash-Lite"),
            new ProviderSpec(P_GEMINI, "gemini-4-hydrogen",
                URL_GEMINI_PREFIX + "gemini-4-hydrogen:generateContent", false, "Gemini 4 Hydrogen"),
            new ProviderSpec(P_GEMINI, "gemini-3.6-flash",
                URL_GEMINI_PREFIX + "gemini-3.6-flash:generateContent", false, "Gemini 3.6 Flash"),
            new ProviderSpec(P_ZAI, "glm-4.7-flash",
                URL_ZAI, false, "Z.AI GLM-4.7-Flash"),
            new ProviderSpec(P_OPENROUTER, "google/gemma-4-31b-it:free",
                URL_OPENROUTER, false, "OpenRouter Gemma 4 31B"),
            new ProviderSpec(P_OPENROUTER, "openrouter/free",
                URL_OPENROUTER, false, "OpenRouter Free"),
            new ProviderSpec(P_CLOUDFLARE, "@cf/google/gemma-4-26b-a4b-it",
                URL_CF_PREFIX + "{accountId}/ai/run/@cf/google/gemma-4-26b-a4b-it", false, "Cloudflare Gemma 4"),
            new ProviderSpec(P_GROQ, "openai/gpt-oss-120b",
                URL_GROQ, true, "Groq GPT-OSS 120B")
        ));

        private FreeTierGuard() {}

        /** Strictly validates that (providerId, endpointUrl, modelId) belongs to the permanent free allowlist. */
        public static boolean isAllowed(String providerId, String endpointUrl, String modelId) {
            if (providerId == null || endpointUrl == null || modelId == null) return false;
            final String p = providerId.trim().toLowerCase(Locale.US);
            final String m = modelId.trim();
            final String u = endpointUrl.trim();
            if (!u.startsWith("https://")) return false;
            if (u.contains("..")) return false;

            if (P_GEMINI.equals(p)) {
                if (!GEMINI_MODELS.contains(m)) return false;
                final String expected = URL_GEMINI_PREFIX + m + ":generateContent";
                return u.equals(expected) || u.startsWith(expected + "?key=");
            }
            if (P_ZAI.equals(p)) {
                // Reject /api/coding/paas/v4, glm-4.7-flashx, glm-5*, glm-4.7 (all paid!)
                if (!u.equals(URL_ZAI)) return false;
                return ZAI_MODELS.contains(m);
            }
            if (P_OPENROUTER.equals(p)) {
                if (!u.equals(URL_OPENROUTER)) return false;
                if (!OPENROUTER_MODELS.contains(m)) return false;
                return m.equals("openrouter/free") || m.endsWith(":free");
            }
            if (P_CLOUDFLARE.equals(p)) {
                if (!CLOUDFLARE_MODELS.contains(m)) return false;
                if (!u.startsWith(URL_CF_PREFIX)) return false;
                final String suffix = "/ai/run/" + m;
                if (!u.endsWith(suffix)) return false;
                final String acc = u.substring(URL_CF_PREFIX.length(), u.length() - suffix.length());
                return acc.matches("[A-Za-z0-9_-]{8,64}");
            }
            if (P_GROQ.equals(p)) {
                if (!u.equals(URL_GROQ)) return false;
                return GROQ_MODELS.contains(m);
            }
            return false;
        }

        /** Verifies a Gemini request payload does NOT request paid Search grounding tools. */
        public static boolean isGeminiBodySafe(String jsonBody) {
            if (jsonBody == null) return true;
            return !jsonBody.contains("\"google_search\"")
                && !jsonBody.contains("\"googleSearch\"")
                && !jsonBody.contains("\"google_search_retrieval\"");
        }

        /** Verifies all fallback models in OpenRouter {@code models[]} are strictly free. */
        public static boolean areOpenRouterModelsFree(List<String> models) {
            if (models == null || models.isEmpty()) return false;
            for (String m : models) {
                if (m == null) return false;
                if (!OPENROUTER_MODELS.contains(m)) return false;
                if (!m.equals("openrouter/free") && !m.endsWith(":free")) return false;
            }
            return true;
        }

        public static boolean isWithinQuota(int runReqs, int dayReqs, boolean isSingleCardRegen) {
            final int dayCap = isSingleCardRegen ? MAX_REQS_PER_DAY_WITH_REGEN : MAX_REQS_PER_DAY;
            return runReqs < MAX_REQS_PER_RUN && dayReqs < dayCap;
        }

        public static int estimateTokens(String text) {
            if (text == null || text.isEmpty()) return 0;
            int ascii = 0;
            int nonAscii = 0;
            for (int i = 0; i < text.length(); i++) {
                if (text.charAt(i) < 128) ascii++;
                else nonAscii++;
            }
            return (int) Math.ceil(ascii / 3.8 + nonAscii / 1.3);
        }

        public static int estimateCloudflareNeurons(String modelId, int inTokens, int outTokens) {
            final double inPerM;
            final double outPerM;
            if ("@cf/zai-org/glm-4.7-flash".equals(modelId)) {
                inPerM = 5500.0; outPerM = 36400.0;
            } else if ("@cf/google/gemma-4-26b-a4b-it".equals(modelId)) {
                inPerM = 9091.0; outPerM = 27273.0;
            } else if ("@cf/openai/gpt-oss-20b".equals(modelId)) {
                inPerM = 18182.0; outPerM = 27273.0;
            } else if ("@cf/openai/gpt-oss-120b".equals(modelId)) {
                inPerM = 31818.0; outPerM = 68182.0;
            } else {
                return CF_NEURON_HARD_CAP + 1;
            }
            return (int) Math.ceil((inTokens * inPerM + outTokens * outPerM) / 1_000_000.0);
        }

        public static String buildCloudflareUrl(String accountId, String modelId) {
            if (accountId == null || modelId == null) return "";
            return URL_CF_PREFIX + accountId.trim() + "/ai/run/" + modelId.trim();
        }
    }

    // ---- ImageCandidate & ImageRanker ---------------------------------------------------------

    public static final class ImageCandidate {
        public String url = "";
        public String thumbUrl = "";
        public String source = ""; // serpapi_pin, serpapi_web, openverse, wikimedia, flickr
        public String domain = "";
        public String title = "";
        public String author = "";
        public String license = "";
        public int width;
        public int height;
        public long dHash;
        public boolean hasDHash;
        public int avgColor;
        public boolean hasAvgColor;
        public double score;
    }

    public static final class ImageRanker {
        public static final int MIN_DIM_PX = 360;
        public static final int DHASH_DUP_THRESHOLD = 6;

        private static final Set<String> BLOCKED_DOMAINS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "shutterstock.com", "gettyimages.com", "gettyimages.co.uk", "alamy.com", "istockphoto.com",
            "dreamstime.com", "123rf.com", "depositphotos.com", "vecteezy.com", "freepik.com",
            "plus.unsplash.com", "stock.adobe.com", "pond5.com", "canstockphoto.com", "bigstockphoto.com",
            "pexels.com", "pixabay.com", "pngtree.com", "pngwing.com", "cleanpng.com", "clipartmax.com",
            "wildberries.ru", "ozon.ru", "aliexpress.com", "aliexpress.ru", "amazon.com", "amazon.co.uk",
            "ebay.com", "etsy.com", "avito.ru", "walmart.com", "shein.com", "temu.com", "market.yandex.ru",
            "dhgate.com", "wish.com", "redbubble.com", "teepublic.com", "zazzle.com", "ebayimg.com"
        )));

        private ImageRanker() {}

        public static String extractHost(String url) {
            if (url == null || url.isEmpty()) return "";
            String s = url.trim().toLowerCase(Locale.US);
            final int scheme = s.indexOf("://");
            if (scheme >= 0) s = s.substring(scheme + 3);
            final int slash = s.indexOf('/');
            if (slash >= 0) s = s.substring(0, slash);
            final int colon = s.indexOf(':');
            if (colon >= 0) s = s.substring(0, colon);
            if (s.startsWith("www.")) s = s.substring(4);
            return s;
        }

        public static boolean isBlockedUrl(String url) {
            final String host = extractHost(url);
            if (host.isEmpty()) return true;
            for (String bad : BLOCKED_DOMAINS) {
                if (host.equals(bad) || host.endsWith("." + bad)) return true;
            }
            final String low = url.toLowerCase(Locale.US);
            return low.contains("watermark") || low.contains("shutterstock")
                || low.contains("istockphoto") || low.contains("gettyimages")
                || low.contains("/favicon") || low.contains("default-avatar")
                || low.contains("sprite") || low.contains("1x1.")
                || low.endsWith(".svg") || low.endsWith(".ico") || low.endsWith(".gif");
        }

        public static String canonicalUrl(String url) {
            if (url == null) return "";
            String s = url.trim();
            final int hash = s.indexOf('#');
            if (hash >= 0) s = s.substring(0, hash);
            final int q = s.indexOf('?');
            if (q >= 0) s = s.substring(0, q);
            return s.toLowerCase(Locale.US);
        }

        public static double aspectForTag(String aspectTag) {
            if ("portrait".equals(aspectTag)) return 0.72;
            if ("landscape".equals(aspectTag)) return 1.48;
            return 1.0;
        }

        public static boolean isAcceptable(ImageCandidate c) {
            if (c == null || c.url == null || !c.url.startsWith("http")) return false;
            if (isBlockedUrl(c.url)) return false;
            if (c.domain != null && !c.domain.isEmpty() && isBlockedUrl("https://" + c.domain + "/")) return false;
            if (c.width > 0 && c.height > 0) {
                if (Math.min(c.width, c.height) < MIN_DIM_PX) return false;
                final double ratio = (double) Math.max(c.width, c.height) / Math.min(c.width, c.height);
                if (ratio > 2.6) return false;
            }
            return true;
        }

        private static final String[] JUNK_TITLE_HINTS = {
            "coat of arms", "coat_of_arms", "wappen", "blason", "emblem", "herald",
            "crest", "seal of", "seal_of", "flag of", "flag_of", "locator map", "map of",
            "diagram", "flowchart", "infographic", "wordmark", "signature", "autograph",
            "engraving", "woodcut", "etching", "lithograph", "gravure", "caricature",
            "manuscript", "pottery", "amphora", "terracotta", "statuette", "figurine",
            "buddha", "bodhisattva", "deity", "sarcophagus", "coin of", "medallion",
            "postage stamp", "19th century", "18th century", "17th century", "16th century",
            "15th century", "19th-century", "18th-century", "b.c.", "circa 18", "circa 17",
            "late late show", "talk show", "commons-logo", "wiki-logo", "placeholder",
            "noimage", "default-avatar", "screenshot of", "wikipedia"
        };

        private static final Set<String> QUERY_STOP_WORDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "the", "and", "for", "with", "from", "that", "this", "into", "over", "photo",
            "photography", "aesthetic", "moodboard", "editorial", "image", "picture",
            "pictures", "film", "35mm", "style", "vibe", "late", "soft", "light", "minimal"
        )));

        public static boolean isJunkVisualText(String text) {
            if (text == null || text.isEmpty()) return false;
            final String low = text.toLowerCase(Locale.US);
            for (String h : JUNK_TITLE_HINTS) {
                if (low.contains(h)) return true;
            }
            return false;
        }

        public static List<ImageCandidate> filterAndRank(List<ImageCandidate> raw, String aspectTag,
                                                       int targetRgb, Set<String> usedCanonicalUrls,
                                                       List<Long> usedDHashes) {
            return filterAndRank(raw, aspectTag, targetRgb, usedCanonicalUrls, usedDHashes, null);
        }

        public static List<ImageCandidate> filterAndRank(List<ImageCandidate> raw, String aspectTag,
                                                       int targetRgb, Set<String> usedCanonicalUrls,
                                                       List<Long> usedDHashes, String queryHint) {
            if (raw == null || raw.isEmpty()) return Collections.emptyList();
            final double wantAspect = aspectForTag(aspectTag);
            final Set<String> localSeen = new HashSet<>();
            final List<String> qTokens = new ArrayList<>();
            if (queryHint != null && !queryHint.isEmpty()) {
                for (String tk : queryHint.toLowerCase(Locale.US).replaceAll("[^a-z0-9\\u0400-\\u04ff]+", " ").trim().split("\\s+")) {
                    if (tk.length() >= 3 && !QUERY_STOP_WORDS.contains(tk)) qTokens.add(tk);
                }
            }
            final List<ImageCandidate> out = new ArrayList<>();
            for (ImageCandidate c : raw) {
                if (!isAcceptable(c)) continue;
                if (isJunkVisualText(c.url) || isJunkVisualText(c.title)) continue;
                final String canon = canonicalUrl(c.url);
                if (!localSeen.add(canon)) continue;
                if (usedCanonicalUrls != null && usedCanonicalUrls.contains(canon)) continue;
                if (c.hasDHash && usedDHashes != null && isNearDuplicate(c.dHash, usedDHashes)) continue;

                final String host = extractHost(c.url);
                final boolean isMuseumOrWiki = "artic".equals(c.source) || "wikimedia".equals(c.source)
                    || "wikipedia".equals(c.source) || host.contains("wikimedia.org");
                double score = 10.0;
                // Source preference: modern curated / live web editorial sources strongly outweigh archival/museum fallbacks
                if (host.contains("pinimg.com") || "serpapi_pin".equals(c.source)) score += 54.0;
                else if (host.contains("tumblr.com") || host.contains("are.na") || host.contains("images.unsplash.com")) score += 50.0;
                else if ("tavily".equals(c.source)) score += 48.0;
                else if ("gemini_search".equals(c.source) || "unsplash".equals(c.source)) score += 44.0;
                else if (host.contains("cloudfront.net") || host.contains("staticflickr.com") || "flickr".equals(c.source)) score += 34.0;
                else if ("openverse".equals(c.source)) score += 22.0;
                else if ("wikipedia".equals(c.source)) score += 12.0;
                else if ("itunes".equals(c.source)) score += 10.0;
                else if ("wikimedia".equals(c.source) || host.contains("wikimedia.org")) score += 6.0;
                else if ("artic".equals(c.source)) score += 4.0;
                else if ("serpapi_web".equals(c.source)) score += 24.0;

                // Resolution & aspect scoring (keep unknown-dimension L1 results neutral instead of penalized)
                if (c.width > 0 && c.height > 0) {
                    final int minD = Math.min(c.width, c.height);
                    if (minD >= 600) score += 8.0;
                    else if (minD >= 450) score += 4.0;
                    final double actual = (double) c.width / c.height;
                    final double diff = Math.abs(Math.log(actual / wantAspect));
                    score += Math.max(0.0, 10.0 - diff * 14.0);
                } else if ("tavily".equals(c.source) || "gemini_search".equals(c.source) || "unsplash".equals(c.source)) {
                    score += 12.0;
                }

                // Palette harmony
                if (c.hasAvgColor && targetRgb != 0) {
                    final double dist = rgbDistance(c.avgColor, targetRgb);
                    score += Math.max(0.0, 10.0 - dist / 30.0);
                }

                // Lexical relevance bonus against query hint (prevents off-topic archival/podcast matches)
                final String meta = ((c.title != null ? c.title : "") + " " + (c.author != null ? c.author : "") + " " + canon).toLowerCase(Locale.US);
                if (!qTokens.isEmpty()) {
                    int hits = 0;
                    for (String qt : qTokens) {
                        if (meta.contains(qt)) hits++;
                    }
                    if (hits > 0) {
                        score += Math.min(20.0, hits * 6.5);
                    } else if (isMuseumOrWiki || "itunes".equals(c.source)) {
                        score -= 18.0;
                    }
                }

                // Penalty for text-heavy / meme banners / logo hints / transparent PNG cutouts
                if (c.title != null) {
                    final String tl = c.title.toLowerCase(Locale.US);
                    if (tl.contains("logo") || tl.contains("icon") || tl.contains("vector")
                            || tl.contains("clipart") || tl.contains("banner") || tl.contains("sticker")) {
                        score -= 22.0;
                    }
                    if (tl.contains("vase") || tl.contains("statue") || tl.contains("bust")
                            || tl.contains("bronze") || tl.contains("painting") || tl.contains("drawing")) {
                        score -= 16.0;
                    }
                    if (tl.contains("price") || tl.contains("buy ") || tl.contains("sale") || tl.contains("купить")) {
                        score -= 22.0;
                    }
                }
                if (isMuseumOrWiki && canon.endsWith(".png")) {
                    score -= 14.0;
                }
                c.score = score;
                out.add(c);
            }
            Collections.sort(out, new Comparator<ImageCandidate>() {
                @Override
                public int compare(ImageCandidate a, ImageCandidate b) {
                    return Double.compare(b.score, a.score);
                }
            });
            return out;
        }

        public static boolean isNearDuplicate(long dHash, List<Long> existing) {
            if (existing == null || existing.isEmpty()) return false;
            for (Long h : existing) {
                if (h != null && IosgramWrappedEntities.hammingDistance(dHash, h) <= DHASH_DUP_THRESHOLD) {
                    return true;
                }
            }
            return false;
        }

        public static int parseHexColor(String hex, int fallback) {
            if (hex == null) return fallback;
            String s = hex.trim();
            if (s.startsWith("#")) s = s.substring(1);
            if (s.length() == 6) {
                try {
                    return 0xFF000000 | Integer.parseInt(s, 16);
                } catch (NumberFormatException ignore) {}
            } else if (s.length() == 8) {
                try {
                    return (int) Long.parseLong(s, 16);
                } catch (NumberFormatException ignore) {}
            }
            return fallback;
        }

        /** Pure-Java contrast lift so AI-chosen accent colors stay readable on dark or light glass. */
        public static int ensureReadableAccent(int argb, boolean darkTheme) {
            final float r = ((argb >> 16) & 0xFF) / 255f;
            final float g = ((argb >> 8) & 0xFF) / 255f;
            final float b = (argb & 0xFF) / 255f;
            final float max = Math.max(r, Math.max(g, b));
            final float min = Math.min(r, Math.min(g, b));
            final float d = max - min;
            float h = 0f;
            float s = 0f;
            float l = (max + min) * 0.5f;
            if (d > 0.0001f) {
                s = d / (1f - Math.abs(2f * l - 1f));
                if (max == r) h = ((g - b) / d + (g < b ? 6f : 0f)) / 6f;
                else if (max == g) h = ((b - r) / d + 2f) / 6f;
                else h = ((r - g) / d + 4f) / 6f;
            }
            if (darkTheme) {
                if (l < 0.66f) l = 0.68f + (l * 0.14f);
                if (s > 0.08f && s < 0.42f) s = 0.48f;
                if (s > 0.88f) s = 0.86f;
            } else {
                if (l > 0.40f) l = 0.34f - ((1f - l) * 0.04f);
                if (l < 0.20f) l = 0.24f;
                if (s > 0.08f && s < 0.45f) s = 0.50f;
            }
            l = Math.max(0.18f, Math.min(0.86f, l));
            s = Math.max(0f, Math.min(0.92f, s));
            final float c = (1f - Math.abs(2f * l - 1f)) * s;
            final float x = c * (1f - Math.abs((h * 6f) % 2f - 1f));
            final float m = l - c * 0.5f;
            final float rr;
            final float gg;
            final float bb;
            final float hs = h * 6f;
            if (hs < 1f) { rr = c; gg = x; bb = 0f; }
            else if (hs < 2f) { rr = x; gg = c; bb = 0f; }
            else if (hs < 3f) { rr = 0f; gg = c; bb = x; }
            else if (hs < 4f) { rr = 0f; gg = x; bb = c; }
            else if (hs < 5f) { rr = x; gg = 0f; bb = c; }
            else { rr = c; gg = 0f; bb = x; }
            final int ri = Math.max(0, Math.min(255, Math.round((rr + m) * 255f)));
            final int gi = Math.max(0, Math.min(255, Math.round((gg + m) * 255f)));
            final int bi = Math.max(0, Math.min(255, Math.round((bb + m) * 255f)));
            return 0xFF000000 | (ri << 16) | (gi << 8) | bi;
        }

        public static double rgbDistance(int c1, int c2) {
            final int dr = ((c1 >> 16) & 0xFF) - ((c2 >> 16) & 0xFF);
            final int dg = ((c1 >> 8) & 0xFF) - ((c2 >> 8) & 0xFF);
            final int db = (c1 & 0xFF) - (c2 & 0xFF);
            return Math.sqrt(dr * dr + dg * dg + db * db);
        }
    }

    // ---- Summary Input & Output Models --------------------------------------------------------

    public static final class CountItem {
        public final String label;
        public final int count;
        public final String extra;

        public CountItem(String label, int count, String extra) {
            this.label = label != null ? label : "";
            this.count = count;
            this.extra = extra != null ? extra : "";
        }
    }

    public static final class PeerProfileInput {
        public long dialogId;
        public String realName = "";
        public int sentCount;
        public int recvCount;
        public boolean hasBalance;
        public int activeDays;
        public int nightCount;
        public int callsCount;
        public int callMinutes;
        public int voiceCount;
        public int laughsCount;
        public int questionsCount;
        public boolean isBidirectional;
        public final Map<String, Integer> topicCounts = new LinkedHashMap<>();
        public final Map<String, Integer> artistCounts = new LinkedHashMap<>();
        public final Map<String, Integer> phraseCounts = new LinkedHashMap<>();
        public final List<String> topWords = new ArrayList<>();
        public final List<String> sampleSnippets = new ArrayList<>();
        public int compatScore;
        public int compatReciprocity;
        public int compatRhythm;
        public int compatConsistency;
        public int compatEmotion;
    }

    public static final class SummaryInput {
        public int year;
        public boolean ru = true;
        public String rangeStart = "";
        public String rangeEnd = "";
        public int daysWithData;
        public int zeroGapDays;
        public int totalDialogs;
        public int sentMessages;
        public int prevYearMessages;
        public long wordsWritten;
        public long charsWritten;
        public int activeDays;
        public int longestStreak;
        public int currentStreak;
        public String busiestDayKey = "";
        public int busiestDayCount;
        public int peakHour;
        public int peakMonth; // 0..11
        public int peakWeekday; // 0..6 (Mon..Sun)
        public int nightMessages;
        public int morningMessages;
        public int afternoonMessages;
        public int eveningMessages;
        public int weekdayMessages;
        public int weekendMessages;
        public int voiceCount;
        public int roundCount;
        public int voiceSeconds;
        public int stickersCount;
        public int photosCount;
        public int videosCount;
        public int gifsCount;
        public int musicCount;
        public int linksCount;
        public int forwardsCount;
        public int repliesCount;
        public int editedCount;
        public int questionsCount;
        public int exclamationsCount;
        public int laughsCount;
        public int callsCount;
        public int callMinutes;
        public String accountAgeLabel = "";
        public final int[] byHour = new int[24];
        public final int[] byMonth = new int[12];
        public final int[] byWeekday = new int[7];

        // Extended v3 habits
        public int shortMsgs;
        public int longMsgs;
        public int capsMsgs;
        public int ellipsisMsgs;
        public int lowercaseMsgs;
        public int burstMsgs;
        public long dayChars;
        public int dayTextMsgs;
        public long nightChars;
        public int nightTextMsgs;

        public final Map<String, Integer> globalTopics = new LinkedHashMap<>();
        public final Map<String, List<String>> topicKeywords = new LinkedHashMap<>();
        public final Map<Integer, Map<String, Integer>> monthlyTopics = new LinkedHashMap<>();
        public final Map<String, Integer> dayTopics = new LinkedHashMap<>();
        public final Map<String, Integer> nightTopics = new LinkedHashMap<>();
        public final List<CountItem> topWords = new ArrayList<>();
        public final List<CountItem> topPhrases = new ArrayList<>();
        public final List<CountItem> emergedPhrases = new ArrayList<>(); // extra = "YYYY-MM"
        public final List<CountItem> topEmoji = new ArrayList<>();
        public final List<CountItem> topArtists = new ArrayList<>();
        public final List<CountItem> topTracks = new ArrayList<>();
        public final List<CountItem> topGenres = new ArrayList<>();
        public final List<CountItem> musicShifts = new ArrayList<>(); // extra = period label
        public final List<String> musicSources = new ArrayList<>();
        public final List<CountItem> entities = new ArrayList<>(); // extra = kind
        public final List<CountItem> domains = new ArrayList<>();
        public final List<CountItem> topGroups = new ArrayList<>();
        public final List<CountItem> favChannels = new ArrayList<>();
        public final List<CountItem> ownChannels = new ArrayList<>(); // extra = "posts|views|reacts"
        public final List<PeerProfileInput> topPeers = new ArrayList<>();

        public boolean includePhrases = true;
        public boolean includeChannels = true;
        public boolean includeChatSamples = true;
        public boolean includeOwnChannel = true;

        // Phase 28 deep personalization (all names masked, secrets scrubbed before entering)
        public String gender = "n"; // "f" | "m" | "n"
        public int genderFemHits;
        public int genderMascHits;
        public final List<CountItem> signatureWords = new ArrayList<>();
        public final Map<String, List<String>> entitySnippets = new LinkedHashMap<>();
        public final List<String> personalSamples = new ArrayList<>();
        public final List<String> ownChannelTopics = new ArrayList<>();
        public final List<CountItem> ownChannelWords = new ArrayList<>();
        public final List<String> ownChannelSnippets = new ArrayList<>();
        public String ownChannelBestPost = "";
        public final List<CountItem> quoteCandidates = new ArrayList<>(); // label=sanitized text, count=idx
    }

    public static final class PeerSummary {
        public String pseudoId = ""; // p1..p5
        public long dialogId;
        public String realName = "";
        public String scope = "outgoing_only"; // bidirectional | outgoing_only
        public int sent;
        public int recv;
        public int activeDays;
        public int nightSharePct;
        public int callsCount;
        public int callMinutes;
        public double significance;
        public int compatScore;
        public int compatReciprocity;
        public int compatRhythm;
        public int compatConsistency;
        public int compatEmotion;
        public final List<String> sharedTopics = new ArrayList<>();
        public final List<String> exclusiveTopics = new ArrayList<>();
        public final List<String> sharedArtists = new ArrayList<>();
        public final List<String> sharedPhrases = new ArrayList<>();
        public final List<String> topWords = new ArrayList<>();
        public final List<String> sampleSnippets = new ArrayList<>();
    }

    public static final class WrappedSummaryV1 {
        public int year;
        public String lang = "ru";
        public String json = "{}";
        public String prettyJson = "{}";
        public String summaryHash = "";
        public int estimatedTokens;
        public int activityIndex; // 0..100
        public final int[] personaAxes = new int[4]; // [analytical, visual, social, nostalgic] 0..100
        public final Map<String, String> evidence = new LinkedHashMap<>();
        public final List<String> eligibleCards = new ArrayList<>();
        public final List<PeerSummary> peers = new ArrayList<>();
        public final Map<String, PeerSummary> peerById = new LinkedHashMap<>();
        public final Set<Long> knownNumbers = new HashSet<>();
        public final List<String> coincidences = new ArrayList<>();
        public final List<String> topicEvergreen = new ArrayList<>();
        public final List<String> topicRising = new ArrayList<>();
        public final List<String> topicFading = new ArrayList<>();
        public final List<String> topicSpike = new ArrayList<>();
    }

    // ---- SummaryBuilder -----------------------------------------------------------------------

    public static final class SummaryBuilder {
        private static final String[] MONTH_RU = {"янв", "фев", "мар", "апр", "май", "июн", "июл", "авг", "сен", "окт", "ноя", "дек"};
        private static final String[] MONTH_EN = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
        private static final String[] DOW_RU = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
        private static final String[] DOW_EN = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};

        private SummaryBuilder() {}

        public static WrappedSummaryV1 build(SummaryInput in) {
            return build(in, SUMMARY_TOKEN_TARGET);
        }

        public static WrappedSummaryV1 buildCompactForSmallModel(SummaryInput in) {
            return build(in, SUMMARY_TOKEN_COMPACT);
        }

        public static WrappedSummaryV1 build(SummaryInput in, int tokenTarget) {
            final WrappedSummaryV1 out = new WrappedSummaryV1();
            out.year = in.year;
            out.lang = in.ru ? "ru" : "en";
            final boolean ru = in.ru;

            // Activity index 0..100 (honest composite of active days, streak, hourly spread, messages)
            final double dScore = Math.min(1.0, in.activeDays / 300.0) * 40.0;
            final double sScore = Math.min(1.0, in.longestStreak / 90.0) * 20.0;
            final double mScore = Math.min(1.0, Math.log10(Math.max(10, in.sentMessages)) / 4.5) * 40.0;
            out.activityIndex = Math.max(1, Math.min(100, (int) Math.round(dScore + sScore + mScore)));

            // 4-axis digital persona scores (0..100)
            computePersonaAxes(in, out.personaAxes);

            // Topic trends
            computeTopicTrends(in, out);

            // Coincidences (Pearson |r| >= 0.72 across 12 months between non-trivial topics)
            computeCoincidences(in, out);

            // Rank top peers by significance (max 5 in LLM payload)
            buildPeers(in, out);

            // Collect atomic evidence map e01..eN
            final EvBuilder ev = new EvBuilder(out.evidence, out.knownNumbers);
            ev.addNum(in.year);
            ev.addNum(in.sentMessages);
            ev.addNum(in.wordsWritten);
            ev.addNum(in.activeDays);
            ev.addNum(in.longestStreak);
            ev.addNum(in.totalDialogs);
            ev.addNum(in.peakHour);
            ev.addNum(in.busiestDayCount);
            ev.addNum(in.voiceCount);
            ev.addNum(in.voiceSeconds / 60);
            ev.addNum(in.roundCount);
            ev.addNum(in.stickersCount);
            ev.addNum(in.photosCount);
            ev.addNum(in.videosCount);
            ev.addNum(in.callsCount);
            ev.addNum(in.callMinutes);
            ev.addNum(in.zeroGapDays);
            ev.addNum(out.activityIndex);
            for (int ax : out.personaAxes) ev.addNum(ax);

            final int denom = Math.max(1, in.sentMessages);
            final int nightPct = pct(in.nightMessages, denom);
            final int weekendPct = pct(in.weekendMessages, denom);
            final int avgChars = (int) Math.round((double) in.charsWritten / denom);
            final int shortPct = pct(in.shortMsgs, denom);
            final int lowerPct = pct(in.lowercaseMsgs, denom);
            final int ellipsisPct = pct(in.ellipsisMsgs, denom);
            final int burstPct = pct(in.burstMsgs, denom);
            final int voiceMin = in.voiceSeconds / 60;
            ev.addNum(nightPct);
            ev.addNum(weekendPct);
            ev.addNum(avgChars);
            ev.addNum(shortPct);
            ev.addNum(lowerPct);
            ev.addNum(ellipsisPct);
            ev.addNum(burstPct);
            ev.addNum(voiceMin);
            if (in.prevYearMessages > 0) ev.addNum(in.prevYearMessages);

            ev.put("totals_msg", ru
                ? ("Отправлено " + in.sentMessages + " сообщений (" + in.wordsWritten + " слов) в " + in.totalDialogs + " чатах")
                : ("Sent " + in.sentMessages + " messages (" + in.wordsWritten + " words) across " + in.totalDialogs + " chats"));
            ev.put("totals_days", ru
                ? ("Активных дней: " + in.activeDays + ", лучшая серия подряд: " + in.longestStreak + " дн., индекс активности: " + out.activityIndex + "/100")
                : ("Active days: " + in.activeDays + ", longest streak: " + in.longestStreak + " d, activity index: " + out.activityIndex + "/100"));
            if (in.busiestDayCount > 0 && !in.busiestDayKey.isEmpty()) {
                ev.put("busiest_day", ru
                    ? ("Самый насыщенный день: " + in.busiestDayKey + " — " + in.busiestDayCount + " сообщений")
                    : ("Busiest day: " + in.busiestDayKey + " with " + in.busiestDayCount + " messages"));
            }
            ev.put("rhythm_peak", ru
                ? ("Пиковый час: " + String.format(Locale.US, "%02d:00", in.peakHour) + ", пиковый месяц: " + monthName(in.peakMonth, true) + ", день недели: " + dowName(in.peakWeekday, true))
                : ("Peak hour: " + String.format(Locale.US, "%02d:00", in.peakHour) + ", peak month: " + monthName(in.peakMonth, false) + ", weekday: " + dowName(in.peakWeekday, false)));
            ev.put("rhythm_night", ru
                ? ("Ночных сообщений (00–05): " + nightPct + "% (" + in.nightMessages + "), в выходные: " + weekendPct + "%")
                : ("Night messages (00–05): " + nightPct + "% (" + in.nightMessages + "), weekends: " + weekendPct + "%"));
            ev.addNum(in.nightMessages);
            if (in.voiceCount > 0 || in.roundCount > 0) {
                ev.put("voice_media", ru
                    ? ("Голосовых: " + in.voiceCount + " (" + voiceMin + " мин), кружков: " + in.roundCount + ", стикеров: " + in.stickersCount)
                    : ("Voice notes: " + in.voiceCount + " (" + voiceMin + " min), video notes: " + in.roundCount + ", stickers: " + in.stickersCount));
            }
            if (in.callsCount > 0) {
                ev.put("calls_total", ru
                    ? ("Звонков в Telegram: " + formatCallSummary(in.callsCount, in.callMinutes, true))
                    : ("Telegram calls: " + formatCallSummary(in.callsCount, in.callMinutes, false)));
            }
            if (in.zeroGapDays > 0) {
                ev.put("zero_gap", ru
                    ? ("Самая длинная пауза тишины: " + in.zeroGapDays + " дн. без отправленных сообщений")
                    : ("Longest quiet pause: " + in.zeroGapDays + " days without sent messages"));
            }
            if (in.prevYearMessages > 0) {
                final int diffPct = (int) Math.round(((in.sentMessages - in.prevYearMessages) * 100.0) / in.prevYearMessages);
                ev.addNum(Math.abs(diffPct));
                ev.put("yoy_delta", ru
                    ? ("По сравнению с прошлым годом (" + in.prevYearMessages + "): " + (diffPct >= 0 ? "+" : "") + diffPct + "%")
                    : ("Compared to last year (" + in.prevYearMessages + "): " + (diffPct >= 0 ? "+" : "") + diffPct + "%"));
            }
            ev.put("style_habits", ru
                ? ("Средняя длина: " + avgChars + " симв., короткие (<=14): " + shortPct + "%, с маленькой буквы: " + lowerPct + "%, серии подряд: " + burstPct + "%, многоточия: " + ellipsisPct + "%")
                : ("Avg length: " + avgChars + " chars, short (<=14): " + shortPct + "%, lowercase: " + lowerPct + "%, bursts: " + burstPct + "%, ellipsis: " + ellipsisPct + "%"));

            // Topics evidence (with matched keywords when available)
            final List<Map.Entry<String, Integer>> sortedTopics = sortMapDesc(in.globalTopics);
            final int topT = Math.min(6, sortedTopics.size());
            for (int i = 0; i < topT; i++) {
                final String tid = sortedTopics.get(i).getKey();
                final int cnt = sortedTopics.get(i).getValue();
                ev.addNum(cnt);
                ev.put("topic_" + tid, ru
                    ? ("Тема «" + topicTitleWithKeywords(tid, in, true) + "»: " + cnt + " упоминаний")
                    : ("Topic \"" + topicTitleWithKeywords(tid, in, false) + "\": " + cnt + " mentions"));
            }
            if (!out.topicRising.isEmpty()) {
                ev.put("trend_rising", ru
                    ? ("Выросли к концу года: " + joinTopicTitles(out.topicRising, true))
                    : ("Rose toward year-end: " + joinTopicTitles(out.topicRising, false)));
            }
            if (!out.topicFading.isEmpty()) {
                ev.put("trend_fading", ru
                    ? ("Стихли во втором полугодии: " + joinTopicTitles(out.topicFading, true))
                    : ("Faded in H2: " + joinTopicTitles(out.topicFading, false)));
            }
            if (!out.topicSpike.isEmpty()) {
                ev.put("trend_spike", ru
                    ? ("Резкие сезонные вспышки: " + joinTopicTitles(out.topicSpike, true))
                    : ("Sharp seasonal spikes: " + joinTopicTitles(out.topicSpike, false)));
            }
            if (!out.topicEvergreen.isEmpty()) {
                ev.put("trend_evergreen", ru
                    ? ("Держались весь год ровно: " + joinTopicTitles(out.topicEvergreen, true))
                    : ("Steady all year: " + joinTopicTitles(out.topicEvergreen, false)));
            }

            // Music evidence
            for (int i = 0; i < Math.min(5, in.topArtists.size()); i++) {
                final CountItem a = in.topArtists.get(i);
                ev.addNum(a.count);
                ev.put("artist_" + (i + 1), ru
                    ? ("Артист: " + a.label + " (" + a.count + ")")
                    : ("Artist: " + a.label + " (" + a.count + ")"));
            }
            for (int i = 0; i < Math.min(3, in.topTracks.size()); i++) {
                final CountItem tr = in.topTracks.get(i);
                ev.addNum(tr.count);
                ev.put("track_" + (i + 1), ru
                    ? ("Трек: " + tr.label + " (" + tr.count + ")")
                    : ("Track: " + tr.label + " (" + tr.count + ")"));
            }
            if (!in.topGenres.isEmpty()) {
                final StringBuilder gb = new StringBuilder();
                for (int i = 0; i < Math.min(4, in.topGenres.size()); i++) {
                    if (i > 0) gb.append(", ");
                    gb.append(in.topGenres.get(i).label).append(" ").append(in.topGenres.get(i).count).append("%");
                    ev.addNum(in.topGenres.get(i).count);
                }
                ev.put("music_genres", (ru ? "Жанры: " : "Genres: ") + gb);
            }

            // Entities evidence
            for (int i = 0; i < Math.min(8, in.entities.size()); i++) {
                final CountItem en = in.entities.get(i);
                ev.addNum(en.count);
                ev.put("ent_" + (i + 1), en.label + " (" + IosgramWrappedEntities.topKindLabel(en.extra, ru) + ", " + en.count + ")");
            }
            if (!in.domains.isEmpty()) {
                final StringBuilder db = new StringBuilder();
                for (int i = 0; i < Math.min(5, in.domains.size()); i++) {
                    if (i > 0) db.append(", ");
                    db.append(in.domains.get(i).label).append(" (").append(in.domains.get(i).count).append(")");
                    ev.addNum(in.domains.get(i).count);
                }
                ev.put("domains_top", (ru ? "Частые ссылки: " : "Frequent links: ") + db);
            }

            // Clean & deduplicate top phrases in-place so ev, JSON, and UI stay noise-free
            if (in.includePhrases && !in.topPhrases.isEmpty()) {
                final Map<String, Integer> rawPh = new LinkedHashMap<>();
                for (CountItem ci : in.topPhrases) {
                    if (ci != null && ci.label != null) {
                        final Integer prev = rawPh.get(ci.label);
                        rawPh.put(ci.label, prev == null ? ci.count : Math.max(prev, ci.count));
                    }
                }
                final List<Map.Entry<String, Integer>> cleaned = IosgramWrappedEntities.cleanAndDedupePhrases(rawPh, 2, 24);
                in.topPhrases.clear();
                for (Map.Entry<String, Integer> ce : cleaned) {
                    in.topPhrases.add(new CountItem(ce.getKey(), ce.getValue(), ""));
                }
            }

            // Phrases & emoji evidence
            if (in.includePhrases && !in.topPhrases.isEmpty()) {
                final StringBuilder pb = new StringBuilder();
                for (int i = 0; i < Math.min(6, in.topPhrases.size()); i++) {
                    if (i > 0) pb.append(", ");
                    pb.append("«").append(in.topPhrases.get(i).label).append("» (").append(in.topPhrases.get(i).count).append(")");
                    ev.addNum(in.topPhrases.get(i).count);
                }
                ev.put("phrases_top", (ru ? "Повторяющиеся фразы: " : "Recurring phrases: ") + pb);
            }
            if (!in.topEmoji.isEmpty()) {
                final StringBuilder eb = new StringBuilder();
                for (int i = 0; i < Math.min(5, in.topEmoji.size()); i++) {
                    if (i > 0) eb.append(" ");
                    eb.append(in.topEmoji.get(i).label).append("×").append(in.topEmoji.get(i).count);
                    ev.addNum(in.topEmoji.get(i).count);
                }
                ev.put("emoji_top", (ru ? "Топ эмодзи: " : "Top emoji: ") + eb);
            }

            // Day vs Night (highlight a distinct night-skewed topic when both share #1)
            final int dayAvg = in.dayTextMsgs > 0 ? (int) (in.dayChars / in.dayTextMsgs) : avgChars;
            final int nightAvg = in.nightTextMsgs > 0 ? (int) (in.nightChars / in.nightTextMsgs) : avgChars;
            ev.addNum(dayAvg);
            ev.addNum(nightAvg);
            final List<Map.Entry<String, Integer>> dTop = sortMapDesc(in.dayTopics);
            final List<Map.Entry<String, Integer>> nTop = sortMapDesc(in.nightTopics);
            if (!dTop.isEmpty() || !nTop.isEmpty()) {
                final String dId = dTop.isEmpty() ? "" : dTop.get(0).getKey();
                final String nRawId = nTop.isEmpty() ? "" : nTop.get(0).getKey();
                final String ds = dId.isEmpty() ? "—" : topicTitleWithKeywords(dId, in, ru);
                if (!dId.isEmpty() && dId.equals(nRawId)) {
                    final String distinctNight = pickDistinctNightTopic(in, dId);
                    final String ns = !distinctNight.isEmpty() ? topicTitleWithKeywords(distinctNight, in, ru) : ds;
                    ev.put("day_vs_night", ru
                        ? ("И днём, и ночью лидирует «" + ds + "», но ночью заметнее «" + ns + "» (днём ср. " + dayAvg + " симв., ночью " + nightAvg + " симв.)")
                        : ("Both day and night lead with \"" + ds + "\", while night tilts toward \"" + ns + "\" (day avg " + dayAvg + " chars, night " + nightAvg + " chars)"));
                } else {
                    final String ns = nRawId.isEmpty() ? "—" : topicTitleWithKeywords(nRawId, in, ru);
                    ev.put("day_vs_night", ru
                        ? ("Днём главная тема — «" + ds + "» (ср. " + dayAvg + " симв.), ночью — «" + ns + "» (ср. " + nightAvg + " симв.)")
                        : ("Day top topic: \"" + ds + "\" (avg " + dayAvg + " chars), night: \"" + ns + "\" (avg " + nightAvg + " chars)"));
                }
            }

            // Coincidences evidence
            for (int i = 0; i < Math.min(3, out.coincidences.size()); i++) {
                ev.put("coinc_" + (i + 1), out.coincidences.get(i));
            }

            // Peers evidence (pseudonymized p1..p5!)
            for (PeerSummary ps : out.peers) {
                ev.addNum(ps.sent);
                ev.addNum(ps.recv);
                ev.addNum(ps.activeDays);
                ev.addNum(ps.nightSharePct);
                ev.addNum(ps.callsCount);
                ev.addNum(ps.callMinutes);
                final StringBuilder sb = new StringBuilder();
                sb.append("{{").append(ps.pseudoId).append("}}: ");
                if (ru) {
                    sb.append(ps.sent).append(" от тебя");
                    if (ps.recv > 0) sb.append(", ").append(ps.recv).append(" в ответ");
                    sb.append(", ").append(ps.activeDays).append(" активных дн.");
                    if (ps.nightSharePct >= 15) sb.append(", ").append(ps.nightSharePct).append("% ночью");
                    if (ps.callsCount > 0) sb.append(", ").append(formatCallSummary(ps.callsCount, ps.callMinutes, true));
                    if (!ps.sharedTopics.isEmpty()) sb.append("; темы: ").append(joinTopicTitlesWithKeywords(ps.sharedTopics, in, true));
                    if (!ps.sharedArtists.isEmpty()) sb.append("; музыка: ").append(joinStrings(ps.sharedArtists, 3));
                    if ("outgoing_only".equals(ps.scope)) sb.append(" (учтены только исходящие)");
                } else {
                    sb.append(ps.sent).append(" sent");
                    if (ps.recv > 0) sb.append(", ").append(ps.recv).append(" received");
                    sb.append(", ").append(ps.activeDays).append(" active d");
                    if (ps.nightSharePct >= 15) sb.append(", ").append(ps.nightSharePct).append("% at night");
                    if (ps.callsCount > 0) sb.append(", ").append(formatCallSummary(ps.callsCount, ps.callMinutes, false));
                    if (!ps.sharedTopics.isEmpty()) sb.append("; topics: ").append(joinTopicTitlesWithKeywords(ps.sharedTopics, in, false));
                    if (!ps.sharedArtists.isEmpty()) sb.append("; music: ").append(joinStrings(ps.sharedArtists, 3));
                    if ("outgoing_only".equals(ps.scope)) sb.append(" (outgoing only)");
                }
                ev.put("peer_" + ps.pseudoId, sb.toString());
            }

            // Orbits & own channel evidence
            if (in.includeChannels && !in.favChannels.isEmpty()) {
                final StringBuilder fb = new StringBuilder();
                for (int i = 0; i < Math.min(4, in.favChannels.size()); i++) {
                    if (i > 0) fb.append(", ");
                    fb.append(in.favChannels.get(i).label);
                }
                ev.put("fav_channels", (ru ? "Любимые каналы (пересылки/реакции): " : "Favorite channels: ") + fb);
            }
            if (!in.topGroups.isEmpty()) {
                ev.addNum(in.topGroups.size());
                ev.put("groups_top", (ru ? "Активные группы: " : "Active groups: ") + in.topGroups.get(0).label + " (" + in.topGroups.get(0).count + ")");
                ev.addNum(in.topGroups.get(0).count);
            }
            if (!in.ownChannels.isEmpty()) {
                final CountItem oc = in.ownChannels.get(0);
                ev.addNum(oc.count);
                ev.put("own_channel", ru
                    ? ("Свой канал «" + oc.label + "»: " + oc.count + " постов")
                    : ("Own channel \"" + oc.label + "\": " + oc.count + " posts"));
            }

            // Determine eligible semantic cards
            computeEligibleCards(in, out);

            // Build JSON payload and dynamically trim to fit tokenTarget
            int maxWords = 50;
            int maxSigWords = 75;
            int maxPhrases = 22;
            int maxEntities = 24;
            int maxPeerPhrases = 8;
            int maxPeerSamples = 20;
            int maxPersonalSamples = 85;
            int maxChannelSamples = 28;
            int maxQuotes = 28;
            int maxPeers = Math.min(5, out.peers.size());
            final int target = Math.max(2800, tokenTarget);
            String minified = "";
            Map<String, Object> root = null;
            for (int step = 0; step < 7; step++) {
                root = assembleJsonMap(in, out, maxWords, maxSigWords, maxPhrases, maxEntities,
                    maxPeerPhrases, maxPeerSamples, maxPersonalSamples, maxChannelSamples, maxQuotes, maxPeers);
                minified = MiniJson.stringify(root);
                final int tok = FreeTierGuard.estimateTokens(minified);
                if (tok <= target || step == 6) {
                    out.estimatedTokens = tok;
                    break;
                }
                if (step == 0) { maxPersonalSamples = 55; maxPeerSamples = 14; maxChannelSamples = 20; }
                else if (step == 1) { maxPersonalSamples = 35; maxPeerSamples = 10; maxSigWords = 45; maxWords = 30; }
                else if (step == 2) { maxPersonalSamples = 18; maxPeerSamples = 6; maxChannelSamples = 12; maxQuotes = 18; }
                else if (step == 3) { maxPersonalSamples = 8; maxPeerSamples = 3; maxChannelSamples = 6; maxSigWords = 25; maxEntities = 14; }
                else if (step == 4) { maxPersonalSamples = 0; maxPeerSamples = 0; maxChannelSamples = 3; maxQuotes = 10; maxWords = 15; maxPhrases = 10; }
                else { maxPeers = Math.min(3, maxPeers); maxQuotes = 0; maxChannelSamples = 0; maxEntities = 8; maxPhrases = 6; }
            }
            out.json = minified;
            out.prettyJson = MiniJson.pretty(root);
            out.summaryHash = sha256Hex(minified);
            return out;
        }

        private static void computePersonaAxes(SummaryInput in, int[] axes) {
            final int totalT = Math.max(1, sumMap(in.globalTopics));
            final int tech = val(in.globalTopics, "tech_code") + val(in.globalTopics, "tech_devices")
                + val(in.globalTopics, "work_career") + val(in.globalTopics, "finance") + val(in.globalTopics, "study_books");
            final int music = val(in.globalTopics, "music_audio") + val(in.globalTopics, "music_sound");
            final int vis = val(in.globalTopics, "design_art") + val(in.globalTopics, "photography")
                + val(in.globalTopics, "fashion_beauty") + val(in.globalTopics, "cinema_games") + music;
            final int soc = val(in.globalTopics, "social_events") + val(in.globalTopics, "home_family")
                + val(in.globalTopics, "food_coffee") + val(in.globalTopics, "travel_city");
            final int nost = val(in.globalTopics, "psychology_mind") + val(in.globalTopics, "nature_auto")
                + music + val(in.globalTopics, "photography");

            final int denom = Math.max(1, in.sentMessages);
            final double avgChars = (double) in.charsWritten / denom;
            final double mediaRatio = (double) (in.photosCount + in.videosCount + in.stickersCount) / denom;
            final double nightRatio = (double) in.nightMessages / denom;
            final double voiceRatio = (double) (in.voiceCount + in.roundCount + in.repliesCount) / denom;

            axes[0] = clamp100((int) Math.round((tech * 130.0 / totalT) + Math.min(30.0, avgChars * 0.45)));
            axes[1] = clamp100((int) Math.round((vis * 135.0 / totalT) + Math.min(35.0, mediaRatio * 140.0)));
            axes[2] = clamp100((int) Math.round((soc * 130.0 / totalT) + Math.min(30.0, voiceRatio * 90.0) + Math.min(20.0, in.topPeers.size() * 2.5)));
            axes[3] = clamp100((int) Math.round((nost * 115.0 / totalT) + Math.min(35.0, nightRatio * 130.0) + Math.min(18.0, in.ellipsisMsgs * 80.0 / denom)));
        }

        private static void computeTopicTrends(SummaryInput in, WrappedSummaryV1 out) {
            for (Map.Entry<String, Integer> e : sortMapDesc(in.globalTopics)) {
                final String tid = e.getKey();
                final int total = e.getValue();
                if (total < 6) continue;
                int h1 = 0;
                int h2 = 0;
                int maxM = 0;
                int activeM = 0;
                for (int m = 0; m < 12; m++) {
                    final Map<String, Integer> mm = in.monthlyTopics.get(m);
                    final int v = (mm != null && mm.containsKey(tid)) ? mm.get(tid) : 0;
                    if (m < 6) h1 += v; else h2 += v;
                    if (v > maxM) maxM = v;
                    if (v > 0) activeM++;
                }
                if (maxM >= total * 0.42 && total >= 8) {
                    if (out.topicSpike.size() < 3) out.topicSpike.add(tid);
                } else if (h2 >= Math.max(5, h1 * 1.6)) {
                    if (out.topicRising.size() < 3) out.topicRising.add(tid);
                } else if (h1 >= Math.max(5, h2 * 1.6)) {
                    if (out.topicFading.size() < 3) out.topicFading.add(tid);
                } else if (activeM >= 6) {
                    if (out.topicEvergreen.size() < 3) out.topicEvergreen.add(tid);
                }
            }
        }

        private static void computeCoincidences(SummaryInput in, WrappedSummaryV1 out) {
            final List<Map.Entry<String, Integer>> top = sortMapDesc(in.globalTopics);
            final int n = Math.min(10, top.size());
            final boolean ru = in.ru;
            for (int i = 0; i < n && out.coincidences.size() < 3; i++) {
                if (top.get(i).getValue() < 8) continue;
                final double[] a = monthVec(in.monthlyTopics, top.get(i).getKey());
                for (int j = i + 1; j < n && out.coincidences.size() < 3; j++) {
                    if (top.get(j).getValue() < 8) continue;
                    final double[] b = monthVec(in.monthlyTopics, top.get(j).getKey());
                    final double r = pearson(a, b);
                    if (r >= 0.72) {
                        final String ta = topicTitle(top.get(i).getKey(), ru);
                        final String tb = topicTitle(top.get(j).getKey(), ru);
                        out.coincidences.add(ru
                            ? ("Темы «" + ta + "» и «" + tb + "» синхронно росли и стихали по месяцам")
                            : ("\"" + ta + "\" and \"" + tb + "\" rose and fell together across months"));
                        out.knownNumbers.add((long) Math.round(r * 100));
                    }
                }
            }
            if (out.coincidences.size() < 3) {
                final double[] msgs = new double[12];
                for (int m = 0; m < 12; m++) msgs[m] = in.byMonth[m];
                for (int i = 0; i < Math.min(6, n) && out.coincidences.size() < 3; i++) {
                    final double[] a = monthVec(in.monthlyTopics, top.get(i).getKey());
                    final double r = pearson(a, msgs);
                    if (r <= -0.68) {
                        final String ta = topicTitle(top.get(i).getKey(), ru);
                        out.coincidences.add(ru
                            ? ("Тема «" + ta + "» всплывала именно в самые тихие по переписке месяцы")
                            : ("\"" + ta + "\" spiked specifically during your quietest months"));
                    }
                }
            }
        }

        private static void buildPeers(SummaryInput in, WrappedSummaryV1 out) {
            final int totalGlobalT = Math.max(1, sumMap(in.globalTopics));
            final List<PeerProfileInput> sorted = new ArrayList<>(in.topPeers);
            final Map<Long, Double> scores = new HashMap<>();
            for (PeerProfileInput p : sorted) {
                final double msgLog = Math.log1p(p.sentCount + p.recvCount * 0.85);
                final double days = p.activeDays / 30.0;
                final double rec = (p.hasBalance && p.sentCount + p.recvCount > 0)
                    ? (1.0 - Math.abs(0.5 - (double) p.sentCount / (p.sentCount + p.recvCount)))
                    : 0.65;
                final double callBonus = Math.log1p(p.callsCount * 10 + p.callMinutes);
                final double score = msgLog * 2.2 + days * 2.5 + rec * 3.0 + callBonus * 1.1;
                scores.put(p.dialogId, score);
            }
            Collections.sort(sorted, new Comparator<PeerProfileInput>() {
                @Override
                public int compare(PeerProfileInput a, PeerProfileInput b) {
                    return Double.compare(scores.get(b.dialogId), scores.get(a.dialogId));
                }
            });
            final int limit = Math.min(5, sorted.size());
            for (int i = 0; i < limit; i++) {
                final PeerProfileInput p = sorted.get(i);
                final PeerSummary ps = new PeerSummary();
                ps.pseudoId = "p" + (i + 1);
                ps.dialogId = p.dialogId;
                ps.realName = p.realName;
                ps.scope = p.isBidirectional ? "bidirectional" : "outgoing_only";
                ps.sent = p.sentCount;
                ps.recv = p.recvCount;
                ps.activeDays = p.activeDays;
                ps.nightSharePct = pct(p.nightCount, Math.max(1, p.sentCount));
                ps.callsCount = p.callsCount;
                ps.callMinutes = p.callMinutes;
                ps.significance = Math.round(scores.get(p.dialogId) * 10.0) / 10.0;
                ps.compatScore = p.compatScore;
                ps.compatReciprocity = p.compatReciprocity;
                ps.compatRhythm = p.compatRhythm;
                ps.compatConsistency = p.compatConsistency;
                ps.compatEmotion = p.compatEmotion;

                final int peerTotalT = Math.max(1, sumMap(p.topicCounts));
                for (Map.Entry<String, Integer> te : sortMapDesc(p.topicCounts)) {
                    if (te.getValue() < 2) continue;
                    if (ps.sharedTopics.size() < 4) ps.sharedTopics.add(te.getKey());
                    final double pShare = (double) te.getValue() / peerTotalT;
                    final double gShare = (double) Math.max(1, val(in.globalTopics, te.getKey())) / totalGlobalT;
                    if (pShare > gShare * 1.75 && te.getValue() >= 3 && ps.exclusiveTopics.size() < 3) {
                        ps.exclusiveTopics.add(te.getKey());
                    }
                }
                for (Map.Entry<String, Integer> ae : sortMapDesc(p.artistCounts)) {
                    if (ae.getValue() >= 1 && ps.sharedArtists.size() < 4) ps.sharedArtists.add(ae.getKey());
                }
                if (in.includePhrases) {
                    for (Map.Entry<String, Integer> pe : IosgramWrappedEntities.cleanAndDedupePhrases(p.phraseCounts, 2, 10)) {
                        ps.sharedPhrases.add(pe.getKey());
                    }
                }
                for (String w : p.topWords) {
                    if (w != null && !w.isEmpty() && ps.topWords.size() < 16) ps.topWords.add(w);
                }
                if (in.includeChatSamples) {
                    for (String sn : p.sampleSnippets) {
                        if (sn != null && !sn.isEmpty() && ps.sampleSnippets.size() < 24) ps.sampleSnippets.add(sn);
                    }
                }
                out.peers.add(ps);
                out.peerById.put(ps.pseudoId, ps);
            }
        }

        private static void computeEligibleCards(SummaryInput in, WrappedSummaryV1 out) {
            final List<String> c = out.eligibleCards;
            if (in.sentMessages < 5) return;
            c.add("decade");
            c.add("aesthetic_core");
            if (in.activeDays >= 14) c.add("life_seasons");
            if (in.globalTopics.size() >= 2) c.add("interest_timeline");
            if (!in.topArtists.isEmpty() || !in.topTracks.isEmpty() || !in.topGenres.isEmpty()) {
                c.add("music_persona");
            }
            if (in.entities.size() >= 2 || in.domains.size() >= 2) {
                c.add("culture_shelf");
            }
            c.add("inner_language");
            c.add("rhythm_chronotype");
            if (in.nightMessages >= 10 && in.nightMessages * 100 / Math.max(1, in.sentMessages) >= 4) {
                c.add("day_vs_night");
            }
            // Core per-peer cards (top 3 significant contacts)
            final int peerCards = Math.min(3, out.peers.size());
            for (int i = 0; i < peerCards; i++) {
                if (out.peers.get(i).sent >= 10 || out.peers.get(i).recv >= 10) {
                    c.add("person_" + out.peers.get(i).pseudoId);
                }
            }
            c.add("internet_persona");
            if (!out.coincidences.isEmpty() || in.globalTopics.size() >= 4) {
                c.add("unexpected_discoveries");
            }
            if (!in.topPhrases.isEmpty() || !in.entities.isEmpty() || !in.topWords.isEmpty()) {
                c.add("recurring_motifs");
            }
            if (!out.coincidences.isEmpty()) {
                c.add("unusual_coincidences");
            }
            if (in.includeOwnChannel && !in.ownChannels.isEmpty()
                    && (in.ownChannels.get(0).count >= 2 || !in.ownChannelSnippets.isEmpty())) {
                c.add("own_channel");
            }
            if (!in.topGroups.isEmpty() || (in.includeChannels && !in.favChannels.isEmpty()) || !in.ownChannels.isEmpty()) {
                c.add("social_orbits");
            }
            if (in.prevYearMessages > 0 || !out.topicRising.isEmpty() || !out.topicFading.isEmpty()) {
                c.add("year_evolution");
            }
            // Festive New Year vibe & extended typology cards (additive for existing AI runs)
            c.add("ny_movie_vibe");
            c.add("ny_world_culture");
            c.add("year_typology");
        }

        private static Map<String, Object> assembleJsonMap(SummaryInput in, WrappedSummaryV1 out,
                                                           int maxWords, int maxSigWords, int maxPhrases,
                                                           int maxEntities, int maxPeerPhrases, int maxPeerSamples,
                                                           int maxPersonalSamples, int maxChannelSamples,
                                                           int maxQuotes, int maxPeers) {
            final Map<String, String> nameMask = new LinkedHashMap<>();
            for (PeerSummary ps : out.peers) {
                if (ps.realName != null && ps.realName.trim().length() >= 3) {
                    nameMask.put(ps.realName.trim(), "{{" + ps.pseudoId + "}}");
                    for (String part : ps.realName.trim().split("\\s+")) {
                        if (part.length() >= 3 && !nameMask.containsKey(part)) nameMask.put(part, "{{" + ps.pseudoId + "}}");
                    }
                }
            }
            final List<String> extraNames = new ArrayList<>();
            for (PeerProfileInput pp : in.topPeers) {
                if (pp.realName != null && pp.realName.trim().length() >= 3 && !nameMask.containsKey(pp.realName.trim())) {
                    extraNames.add(pp.realName.trim());
                }
            }
            final Map<String, Object> root = new LinkedHashMap<>();
            root.put("schema", SCHEMA_SUMMARY);
            root.put("year", in.year);
            root.put("lang", out.lang);
            root.put("gender", "f".equals(in.gender) ? "female" : ("m".equals(in.gender) ? "male" : "neutral"));
            if (in.genderFemHits > 0 || in.genderMascHits > 0) {
                root.put("gender_hits", Arrays.asList(in.genderFemHits, in.genderMascHits));
            }
            final Map<String, Object> cov = new LinkedHashMap<>();
            cov.put("range", Arrays.asList(in.rangeStart, in.rangeEnd));
            cov.put("days_with_data", in.daysWithData);
            cov.put("zero_gap_days", in.zeroGapDays);
            cov.put("dialogs", in.totalDialogs);
            root.put("coverage", cov);

            final int denom = Math.max(1, in.sentMessages);
            final Map<String, Object> tot = new LinkedHashMap<>();
            tot.put("sent", in.sentMessages);
            tot.put("words", in.wordsWritten);
            tot.put("active_days", in.activeDays);
            tot.put("streak", in.longestStreak);
            tot.put("activity_index", out.activityIndex);
            tot.put("peak_hour", in.peakHour);
            tot.put("peak_month", in.peakMonth + 1);
            tot.put("night_pct", pct(in.nightMessages, denom));
            tot.put("weekend_pct", pct(in.weekendMessages, denom));
            tot.put("voice", in.voiceCount);
            tot.put("voice_min", in.voiceSeconds / 60);
            tot.put("rounds", in.roundCount);
            tot.put("stickers", in.stickersCount);
            tot.put("photos", in.photosCount);
            tot.put("calls", in.callsCount);
            tot.put("call_min", in.callMinutes);
            if (!in.busiestDayKey.isEmpty()) {
                tot.put("busiest_day", in.busiestDayKey);
                tot.put("busiest_cnt", in.busiestDayCount);
            }
            if (in.prevYearMessages > 0) tot.put("prev_year_sent", in.prevYearMessages);
            root.put("totals", tot);

            final Map<String, Object> hab = new LinkedHashMap<>();
            hab.put("avg_chars", (int) (in.charsWritten / denom));
            hab.put("short_pct", pct(in.shortMsgs, denom));
            hab.put("lower_pct", pct(in.lowercaseMsgs, denom));
            hab.put("ellipsis_pct", pct(in.ellipsisMsgs, denom));
            hab.put("burst_pct", pct(in.burstMsgs, denom));
            hab.put("laughs", in.laughsCount);
            hab.put("questions", in.questionsCount);
            root.put("habits", hab);

            final List<Integer> months = new ArrayList<>(12);
            for (int v : in.byMonth) months.add(v);
            root.put("by_month", months);
            final List<Integer> axes = new ArrayList<>(4);
            for (int a : out.personaAxes) axes.add(a);
            root.put("persona_axes", axes);

            final Map<String, Object> topics = new LinkedHashMap<>();
            final List<Map.Entry<String, Integer>> st = sortMapDesc(in.globalTopics);
            for (int i = 0; i < Math.min(12, st.size()); i++) {
                topics.put(st.get(i).getKey(), st.get(i).getValue());
            }
            root.put("topics", topics);

            if (!in.topicKeywords.isEmpty()) {
                final Map<String, Object> tkw = new LinkedHashMap<>();
                for (int i = 0; i < Math.min(8, st.size()); i++) {
                    final String tid = st.get(i).getKey();
                    final List<String> kws = in.topicKeywords.get(tid);
                    if (kws != null && !kws.isEmpty()) {
                        tkw.put(tid, kws.subList(0, Math.min(4, kws.size())));
                    }
                }
                if (!tkw.isEmpty()) root.put("topic_keywords", tkw);
            }

            final Map<String, Object> trends = new LinkedHashMap<>();
            if (!out.topicEvergreen.isEmpty()) trends.put("evergreen", out.topicEvergreen);
            if (!out.topicRising.isEmpty()) trends.put("rising", out.topicRising);
            if (!out.topicFading.isEmpty()) trends.put("fading", out.topicFading);
            if (!out.topicSpike.isEmpty()) trends.put("spike", out.topicSpike);
            root.put("trends", trends);

            final List<Object> words = new ArrayList<>();
            for (int i = 0; i < in.topWords.size() && words.size() < maxWords; i++) {
                final CountItem wi = in.topWords.get(i);
                if (wi == null || wi.label == null) continue;
                if (IosgramWrappedEntities.isInterestingWord(wi.label) || in.topWords.size() <= 10) {
                    words.add(Arrays.asList(wi.label, wi.count));
                }
            }
            root.put("words", words);

            if (!in.signatureWords.isEmpty() && maxSigWords > 0) {
                final List<Object> sig = new ArrayList<>();
                for (int i = 0; i < Math.min(maxSigWords, in.signatureWords.size()); i++) {
                    final CountItem wi = in.signatureWords.get(i);
                    if (wi == null || wi.label == null) continue;
                    final String masked = IosgramWrappedEntities.maskNamesInText(wi.label, nameMask, extraNames);
                    if (!masked.isEmpty() && !masked.contains("[имя]") && !masked.contains("{{p")) {
                        sig.add(Arrays.asList(masked, wi.count));
                    }
                }
                if (!sig.isEmpty()) root.put("signature_words", sig);
            }

            if (in.includePhrases) {
                final List<Object> phrases = new ArrayList<>();
                for (int i = 0; i < Math.min(maxPhrases, in.topPhrases.size()); i++) {
                    phrases.add(Arrays.asList(in.topPhrases.get(i).label, in.topPhrases.get(i).count));
                }
                root.put("phrases", phrases);
            }

            final List<Object> emoji = new ArrayList<>();
            for (int i = 0; i < Math.min(8, in.topEmoji.size()); i++) {
                emoji.add(Arrays.asList(in.topEmoji.get(i).label, in.topEmoji.get(i).count));
            }
            root.put("emoji", emoji);

            final Map<String, Object> music = new LinkedHashMap<>();
            music.put("artists", packCounts(in.topArtists, 10));
            music.put("tracks", packCounts(in.topTracks, 8));
            music.put("genres", packCounts(in.topGenres, 6));
            root.put("music", music);

            final List<Object> ents = new ArrayList<>();
            for (int i = 0; i < Math.min(maxEntities, in.entities.size()); i++) {
                final CountItem e = in.entities.get(i);
                ents.add(Arrays.asList(e.label, e.extra, e.count));
            }
            root.put("entities", ents);
            root.put("domains", packCounts(in.domains, 10));

            final Map<String, Object> dvn = new LinkedHashMap<>();
            dvn.put("day_avg", in.dayTextMsgs > 0 ? (int) (in.dayChars / in.dayTextMsgs) : 0);
            dvn.put("night_avg", in.nightTextMsgs > 0 ? (int) (in.nightChars / in.nightTextMsgs) : 0);
            dvn.put("day_top", topKeys(in.dayTopics, 3));
            dvn.put("night_top", topKeys(in.nightTopics, 3));
            root.put("day_vs_night", dvn);

            final List<Object> peers = new ArrayList<>();
            for (int i = 0; i < Math.min(maxPeers, out.peers.size()); i++) {
                final PeerSummary ps = out.peers.get(i);
                final Map<String, Object> pm = new LinkedHashMap<>();
                pm.put("id", ps.pseudoId);
                pm.put("scope", ps.scope);
                pm.put("sent", ps.sent);
                pm.put("recv", ps.recv);
                pm.put("days", ps.activeDays);
                pm.put("night_pct", ps.nightSharePct);
                pm.put("calls", ps.callsCount);
                pm.put("call_min", ps.callMinutes);
                if (!ps.sharedTopics.isEmpty()) pm.put("topics", ps.sharedTopics);
                if (!ps.exclusiveTopics.isEmpty()) pm.put("exclusive", ps.exclusiveTopics);
                if (!ps.sharedArtists.isEmpty()) pm.put("artists", ps.sharedArtists);
                if (in.includePhrases && !ps.sharedPhrases.isEmpty()) {
                    pm.put("phrases", ps.sharedPhrases.subList(0, Math.min(maxPeerPhrases, ps.sharedPhrases.size())));
                }
                if (!ps.topWords.isEmpty()) {
                    final List<String> pw = new ArrayList<>();
                    for (String w : ps.topWords) {
                        final String mw = IosgramWrappedEntities.maskNamesInText(w, nameMask, extraNames);
                        if (!mw.isEmpty() && !mw.contains("[имя]") && !mw.contains("{{p") && pw.size() < 14) pw.add(mw);
                    }
                    if (!pw.isEmpty()) pm.put("words", pw);
                }
                if (ps.compatScore > 0) {
                    final Map<String, Object> cm = new LinkedHashMap<>();
                    cm.put("score", ps.compatScore);
                    cm.put("reciprocity", ps.compatReciprocity);
                    cm.put("rhythm", ps.compatRhythm);
                    cm.put("consistency", ps.compatConsistency);
                    cm.put("emotion", ps.compatEmotion);
                    pm.put("compat", cm);
                }
                if (in.includeChatSamples && maxPeerSamples > 0 && !ps.sampleSnippets.isEmpty()) {
                    final List<String> sm = new ArrayList<>();
                    for (int k = 0; k < Math.min(maxPeerSamples, ps.sampleSnippets.size()); k++) {
                        final String clean = IosgramWrappedEntities.sanitizeSnippetForAi(ps.sampleSnippets.get(k), nameMask, extraNames, 160);
                        if (!clean.isEmpty()) sm.add(clean);
                    }
                    if (!sm.isEmpty()) pm.put("samples", sm);
                }
                peers.add(pm);
            }
            root.put("peers", peers);

            if (in.includeChatSamples && !in.entitySnippets.isEmpty() && maxEntities > 0) {
                final Map<String, Object> ec = new LinkedHashMap<>();
                for (Map.Entry<String, List<String>> e : in.entitySnippets.entrySet()) {
                    if (ec.size() >= 18) break;
                    if (e.getKey() == null || e.getValue() == null || e.getValue().isEmpty()) continue;
                    final List<String> ex = new ArrayList<>();
                    for (String s0 : e.getValue()) {
                        final String cl = IosgramWrappedEntities.sanitizeSnippetForAi(s0, nameMask, extraNames, 130);
                        if (!cl.isEmpty() && ex.size() < 2) ex.add(cl);
                    }
                    if (!ex.isEmpty()) ec.put(e.getKey(), ex);
                }
                if (!ec.isEmpty()) root.put("entity_contexts", ec);
            }
            if (in.includeChatSamples && maxPersonalSamples > 0 && !in.personalSamples.isEmpty()) {
                final List<String> psList = new ArrayList<>();
                for (int i = 0; i < Math.min(maxPersonalSamples, in.personalSamples.size()); i++) {
                    final String cl = IosgramWrappedEntities.sanitizeSnippetForAi(in.personalSamples.get(i), nameMask, extraNames, 160);
                    if (!cl.isEmpty()) psList.add(cl);
                }
                if (!psList.isEmpty()) root.put("personal_samples", psList);
            }
            if (in.includeOwnChannel && !in.ownChannels.isEmpty()) {
                final CountItem oc = in.ownChannels.get(0);
                final Map<String, Object> ocm = new LinkedHashMap<>();
                ocm.put("title", IosgramWrappedEntities.maskNamesInText(oc.label, nameMask, extraNames));
                ocm.put("posts", oc.count);
                if (oc.extra != null && oc.extra.contains("|")) {
                    final String[] pts = oc.extra.split("\\|");
                    if (pts.length >= 2) {
                        try { ocm.put("views", Long.parseLong(pts[0])); } catch (NumberFormatException ignore) {}
                        try { ocm.put("reactions", Long.parseLong(pts[1])); } catch (NumberFormatException ignore) {}
                    }
                }
                if (!in.ownChannelTopics.isEmpty()) {
                    ocm.put("topics", in.ownChannelTopics.subList(0, Math.min(8, in.ownChannelTopics.size())));
                }
                if (!in.ownChannelWords.isEmpty()) {
                    ocm.put("top_words", packCounts(in.ownChannelWords, 20));
                }
                if (in.ownChannelBestPost != null && !in.ownChannelBestPost.isEmpty()) {
                    final String bp = IosgramWrappedEntities.sanitizeSnippetForAi(in.ownChannelBestPost, nameMask, extraNames, 240);
                    if (!bp.isEmpty()) ocm.put("best_post", bp);
                }
                if (maxChannelSamples > 0 && !in.ownChannelSnippets.isEmpty()) {
                    final List<String> cs = new ArrayList<>();
                    for (int i = 0; i < Math.min(maxChannelSamples, in.ownChannelSnippets.size()); i++) {
                        final String cl = IosgramWrappedEntities.sanitizeSnippetForAi(in.ownChannelSnippets.get(i), nameMask, extraNames, 185);
                        if (!cl.isEmpty()) cs.add(cl);
                    }
                    if (!cs.isEmpty()) ocm.put("post_samples", cs);
                }
                root.put("own_channel_analysis", ocm);
            }
            if (in.includeChatSamples && maxQuotes > 0 && !in.quoteCandidates.isEmpty()) {
                final List<Object> qc = new ArrayList<>();
                for (int i = 0; i < Math.min(maxQuotes, in.quoteCandidates.size()); i++) {
                    final CountItem qi = in.quoteCandidates.get(i);
                    if (qi == null || qi.label == null) continue;
                    final String cl = IosgramWrappedEntities.sanitizeSnippetForAi(qi.label, nameMask, extraNames, 180);
                    if (!cl.isEmpty()) qc.add(Arrays.asList(qi.count, cl));
                }
                if (!qc.isEmpty()) root.put("quote_candidates", qc);
            }

            if (!out.coincidences.isEmpty()) root.put("coincidences", out.coincidences);
            if (!in.topGroups.isEmpty()) root.put("groups", packMaskedCounts(in.topGroups, 5, nameMask, extraNames));
            if (in.includeChannels && !in.favChannels.isEmpty()) root.put("fav_channels", packMaskedCounts(in.favChannels, 6, nameMask, extraNames));
            if (in.includeOwnChannel && !in.ownChannels.isEmpty()) root.put("own_channels", packMaskedCounts(in.ownChannels, 3, nameMask, extraNames));
            root.put("eligible_cards", out.eligibleCards);
            root.put("ev", out.evidence);
            return root;
        }

        private static List<Object> packMaskedCounts(List<CountItem> items, int max,
                                                     Map<String, String> nameMask, List<String> extraNames) {
            final List<Object> out = new ArrayList<>();
            for (int i = 0; i < Math.min(max, items.size()); i++) {
                final String masked = IosgramWrappedEntities.maskNamesInText(items.get(i).label, nameMask, extraNames);
                final String lbl = masked != null ? masked : "";
                final String clipped = lbl.length() > 44 ? lbl.substring(0, 43).trim() + "…" : lbl;
                out.add(Arrays.asList(clipped, items.get(i).count));
            }
            return out;
        }

        private static List<Object> packCounts(List<CountItem> items, int max) {
            final List<Object> out = new ArrayList<>();
            for (int i = 0; i < Math.min(max, items.size()); i++) {
                final String lbl = items.get(i).label;
                final String clipped = lbl.length() > 44 ? lbl.substring(0, 43).trim() + "…" : lbl;
                out.add(Arrays.asList(clipped, items.get(i).count));
            }
            return out;
        }

        private static List<String> topKeys(Map<String, Integer> map, int max) {
            final List<String> out = new ArrayList<>();
            for (Map.Entry<String, Integer> e : sortMapDesc(map)) {
                out.add(e.getKey());
                if (out.size() >= max) break;
            }
            return out;
        }

        public static String topicTitle(String id, boolean ru) {
            for (IosgramWrappedTopics.TopicDef d : IosgramWrappedTopics.allDefinitions()) {
                if (d.id.equals(id)) return d.title(ru);
            }
            return id;
        }

        public static String topicTitleWithKeywords(String id, SummaryInput in, boolean ru) {
            final String base = topicTitle(id, ru);
            if (in == null || id == null) return base;
            final List<String> kws = in.topicKeywords.get(id);
            if (kws == null || kws.isEmpty()) return base;
            final StringBuilder sb = new StringBuilder(base).append(" (");
            final int lim = Math.min(3, kws.size());
            for (int i = 0; i < lim; i++) {
                if (i > 0) sb.append(", ");
                sb.append(kws.get(i));
            }
            sb.append(')');
            return sb.toString();
        }

        public static String joinTopicTitles(List<String> ids, boolean ru) {
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < ids.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(topicTitle(ids.get(i), ru));
            }
            return sb.toString();
        }

        public static String joinTopicTitlesWithKeywords(List<String> ids, SummaryInput in, boolean ru) {
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < ids.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(i < 2 ? topicTitleWithKeywords(ids.get(i), in, ru) : topicTitle(ids.get(i), ru));
            }
            return sb.toString();
        }

        public static String formatCallSummary(int calls, int minutes, boolean ru) {
            if (ru) {
                final int m100 = Math.abs(calls) % 100;
                final int m10 = m100 % 10;
                final String word = (m100 >= 11 && m100 <= 14) ? "звонков"
                    : (m10 == 1 ? "звонок" : (m10 >= 2 && m10 <= 4 ? "звонка" : "звонков"));
                if (minutes <= 0) return calls + " " + word + " (меньше минуты / без ответа)";
                return calls + " " + word + " (~" + minutes + " мин)";
            }
            final String word = calls == 1 ? "call" : "calls";
            if (minutes <= 0) return calls + " " + word + " (under 1 min / brief)";
            return calls + " " + word + " (~" + minutes + " min)";
        }

        /** Picks the topic with the highest relative night-vs-day lift, excluding {@code excludeId}. */
        public static String pickDistinctNightTopic(SummaryInput in, String excludeId) {
            if (in == null || in.nightTopics.isEmpty()) return "";
            final double daySum = Math.max(1.0, sumMap(in.dayTopics));
            final double nightSum = Math.max(1.0, sumMap(in.nightTopics));
            String bestId = "";
            double bestScore = -1.0;
            for (Map.Entry<String, Integer> e : in.nightTopics.entrySet()) {
                final String tid = e.getKey();
                final int nv = e.getValue() != null ? e.getValue() : 0;
                if (nv < 2 || tid.equals(excludeId)) continue;
                final int dv = val(in.dayTopics, tid);
                final double nShare = nv / nightSum;
                final double dShare = (dv + 1.0) / (daySum + 10.0);
                final double lift = nShare / Math.max(1e-4, dShare);
                final double score = lift * Math.log1p(nv);
                if (score > bestScore) {
                    bestScore = score;
                    bestId = tid;
                }
            }
            if (bestId.isEmpty()) {
                for (Map.Entry<String, Integer> e : sortMapDesc(in.nightTopics)) {
                    if (!e.getKey().equals(excludeId)) return e.getKey();
                }
            }
            return bestId;
        }

        public static String joinStrings(List<String> list, int max) {
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(max, list.size()); i++) {
                if (i > 0) sb.append(", ");
                sb.append(list.get(i));
            }
            return sb.toString();
        }

        public static String monthName(int m0, boolean ru) {
            final int i = Math.max(0, Math.min(11, m0));
            return ru ? MONTH_RU[i] : MONTH_EN[i];
        }

        public static String dowName(int d0, boolean ru) {
            final int i = Math.max(0, Math.min(6, d0));
            return ru ? DOW_RU[i] : DOW_EN[i];
        }

        public static int pct(int part, int total) {
            return total <= 0 ? 0 : (int) Math.round((part * 100.0) / total);
        }

        public static int clamp100(int v) {
            return Math.max(8, Math.min(98, v));
        }

        private static int val(Map<String, Integer> m, String k) {
            final Integer v = m.get(k);
            return v == null ? 0 : v;
        }

        private static int sumMap(Map<String, Integer> m) {
            int s = 0;
            for (Integer v : m.values()) if (v != null) s += v;
            return s;
        }

        public static List<Map.Entry<String, Integer>> sortMapDesc(Map<String, Integer> map) {
            final List<Map.Entry<String, Integer>> list = new ArrayList<>(map.entrySet());
            Collections.sort(list, new Comparator<Map.Entry<String, Integer>>() {
                @Override
                public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                    return Integer.compare(b.getValue() != null ? b.getValue() : 0, a.getValue() != null ? a.getValue() : 0);
                }
            });
            return list;
        }

        private static double[] monthVec(Map<Integer, Map<String, Integer>> mt, String tid) {
            final double[] v = new double[12];
            for (int m = 0; m < 12; m++) {
                final Map<String, Integer> mm = mt.get(m);
                if (mm != null && mm.containsKey(tid)) v[m] = mm.get(tid);
            }
            return v;
        }

        private static double pearson(double[] a, double[] b) {
            double ma = 0, mb = 0;
            for (int i = 0; i < 12; i++) { ma += a[i]; mb += b[i]; }
            ma /= 12.0; mb /= 12.0;
            double num = 0, da = 0, db = 0;
            for (int i = 0; i < 12; i++) {
                final double xa = a[i] - ma;
                final double xb = b[i] - mb;
                num += xa * xb;
                da += xa * xa;
                db += xb * xb;
            }
            if (da <= 1e-6 || db <= 1e-6) return 0.0;
            return num / Math.sqrt(da * db);
        }

        private static final class EvBuilder {
            private final Map<String, String> map;
            private final Set<Long> nums;
            private int seq = 1;

            EvBuilder(Map<String, String> map, Set<Long> nums) {
                this.map = map;
                this.nums = nums;
            }

            void put(String key, String text) {
                if (text == null || text.trim().isEmpty()) return;
                if (map.size() >= 58) return;
                final String id = String.format(Locale.US, "e%02d", seq++);
                map.put(id, text.trim());
                // Also record semantic alias tag in text? No, keep key clean in value via lookup helper
                if (key != null && !key.isEmpty()) {
                    // Store reverse index not needed; keep sequential e01..e58 compact for LLM tokens
                }
            }

            void addNum(long n) {
                nums.add(n);
            }
        }
    }

    public static String sha256Hex(String input) {
        try {
            final MessageDigest md = MessageDigest.getInstance("SHA-256");
            final byte[] digest = md.digest((input != null ? input : "").getBytes(StandardCharsets.UTF_8));
            final StringBuilder sb = new StringBuilder(64);
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02x", b & 0xFF));
            }
            return sb.toString();
        } catch (Throwable t) {
            return Integer.toHexString(input != null ? input.hashCode() : 0);
        }
    }

    private static final java.util.regex.Pattern PEER_TOKEN_RE =
        java.util.regex.Pattern.compile("\\{\\{\\s*[pP](\\d{1,2})\\s*\\}\\}|\\[\\[\\s*[pP](\\d{1,2})\\s*\\]\\]|(?<![\\w{])\\{\\s*[pP](\\d{1,2})\\s*\\}(?![\\w}])");

    public static String replacePeerPlaceholders(String text, WrappedSummaryV1 summary, boolean anonymize) {
        if (text == null || text.isEmpty()) return "";
        if (text.indexOf('{') < 0 && text.indexOf('[') < 0) return text;
        final boolean ru = summary == null || !"en".equals(summary.lang);
        String out = text;
        if (summary != null) {
            for (int i = 0; i < summary.peers.size(); i++) {
                final PeerSummary ps = summary.peers.get(i);
                final String label = peerDisplayLabel(ps, i, ru, anonymize);
                out = out.replace("{{" + ps.pseudoId + "}}", label);
            }
        }
        if (out.indexOf('{') < 0 && out.indexOf('[') < 0) return out;
        final java.util.regex.Matcher m = PEER_TOKEN_RE.matcher(out);
        final StringBuffer sb = new StringBuffer(out.length());
        boolean changed = false;
        while (m.find()) {
            final String numStr = m.group(1) != null ? m.group(1) : (m.group(2) != null ? m.group(2) : m.group(3));
            final int idx;
            try {
                idx = Integer.parseInt(numStr) - 1;
            } catch (NumberFormatException e) {
                continue;
            }
            String repl = null;
            if (summary != null) {
                final PeerSummary byId = summary.peerById.get("p" + (idx + 1));
                if (byId != null) {
                    final int pos = summary.peers.indexOf(byId);
                    repl = peerDisplayLabel(byId, pos >= 0 ? pos : idx, ru, anonymize);
                } else if (idx >= 0 && idx < summary.peers.size()) {
                    repl = peerDisplayLabel(summary.peers.get(idx), idx, ru, anonymize);
                }
            }
            if (repl == null) {
                repl = ru ? ("Собеседник #" + (idx + 1)) : ("Person #" + (idx + 1));
            }
            m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(repl));
            changed = true;
        }
        if (!changed) return out;
        m.appendTail(sb);
        return sb.toString();
    }

    private static String peerDisplayLabel(PeerSummary ps, int idx, boolean ru, boolean anonymize) {
        if (anonymize) {
            return ru ? ("Собеседник #" + (idx + 1)) : ("Person #" + (idx + 1));
        }
        if (ps != null && ps.realName != null && !ps.realName.trim().isEmpty()) {
            return ps.realName.trim();
        }
        return ru ? ("Собеседник #" + (idx + 1)) : ("Person #" + (idx + 1));
    }

    /** Strips any redundant paired outer quotes («», "", “”, „“, '', ‘’) and trims whitespace. */
    public static String stripOuterQuotes(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        while (s.length() >= 2) {
            final char first = s.charAt(0);
            final char last = s.charAt(s.length() - 1);
            final boolean paired =
                (first == '«' && last == '»')
                || (first == '"' && last == '"')
                || (first == '\u201C' && last == '\u201D')
                || (first == '\u201E' && (last == '\u201C' || last == '\u201D'))
                || (first == '\'' && last == '\'')
                || (first == '\u2018' && last == '\u2019');
            if (!paired) break;
            s = s.substring(1, s.length() - 1).trim();
        }
        // Also collapse leading/trailing repeated stray guillemets
        while (s.startsWith("««")) s = s.substring(1).trim();
        while (s.endsWith("»»")) s = s.substring(0, s.length() - 1).trim();
        return s;
    }

    /** Wraps {@code raw} cleanly in a single pair of quotes, never doubling existing ones. */
    public static String wrapQuotes(String raw, boolean ru) {
        final String clean = stripOuterQuotes(raw);
        if (clean.isEmpty()) return "";
        // If text starts with an already-quoted phrase followed by context (e.g. «mem» — about X), keep it as-is.
        final char first = clean.charAt(0);
        if ((first == '«' && clean.indexOf('»') > 0)
                || (first == '"' && clean.indexOf('"', 1) > 0)
                || (first == '\u201C' && clean.indexOf('\u201D') > 0)) {
            return clean;
        }
        return ru ? ("«" + clean + "»") : ("\u201C" + clean + "\u201D");
    }

    // ---- MiniJson (pure-Java recursive-descent parser & serializer) ---------------------------

    public static final class MiniJson {
        private static final int MAX_DEPTH = 64;
        private final String src;
        private int pos;

        private MiniJson(String src) {
            this.src = src;
        }

        public static Object parse(String json) {
            if (json == null) return null;
            final String stripped = stripCodeFences(json).trim();
            if (stripped.isEmpty()) return null;
            try {
                final MiniJson p = new MiniJson(stripped);
                final Object val = p.readValue(0);
                p.skipWs();
                // Allow LLMs to trail brief commentary after a complete root object/array,
                // while still rejecting partial garbage when nothing valid was parsed.
                return val;
            } catch (Throwable t) {
                return null;
            }
        }

        public static String stripCodeFences(String raw) {
            if (raw == null) return "";
            String s = raw.trim();
            if (s.startsWith("```")) {
                final int nl = s.indexOf('\n');
                if (nl > 0) s = s.substring(nl + 1);
                if (s.endsWith("```")) s = s.substring(0, s.length() - 3);
                s = s.trim();
            }
            if (!s.startsWith("{") && !s.startsWith("[")) {
                final int firstObj = s.indexOf('{');
                final int lastObj = s.lastIndexOf('}');
                if (firstObj >= 0 && lastObj > firstObj) {
                    s = s.substring(firstObj, lastObj + 1);
                }
            }
            return s;
        }

        private Object readValue(int depth) {
            if (depth > MAX_DEPTH) throw new IllegalStateException("depth");
            skipWs();
            if (pos >= src.length()) throw new IllegalStateException("eof");
            final char c = src.charAt(pos);
            if (c == '{') return readObject(depth + 1);
            if (c == '[') return readArray(depth + 1);
            if (c == '"') return readString();
            if (c == 't' && src.startsWith("true", pos)) { pos += 4; return Boolean.TRUE; }
            if (c == 'f' && src.startsWith("false", pos)) { pos += 5; return Boolean.FALSE; }
            if (c == 'n' && src.startsWith("null", pos)) { pos += 4; return null; }
            if (c == '-' || (c >= '0' && c <= '9')) return readNumber();
            throw new IllegalStateException("char:" + c);
        }

        private Map<String, Object> readObject(int depth) {
            final Map<String, Object> map = new LinkedHashMap<>();
            pos++; // '{'
            skipWs();
            if (pos < src.length() && src.charAt(pos) == '}') { pos++; return map; }
            while (pos < src.length()) {
                skipWs();
                if (src.charAt(pos) == '}') { pos++; break; }
                final String key = readString();
                skipWs();
                if (pos >= src.length() || src.charAt(pos) != ':') throw new IllegalStateException(":");
                pos++;
                final Object val = readValue(depth);
                map.put(key, val);
                skipWs();
                if (pos < src.length() && src.charAt(pos) == ',') { pos++; continue; }
                if (pos < src.length() && src.charAt(pos) == '}') { pos++; break; }
                throw new IllegalStateException("obj_end");
            }
            return map;
        }

        private List<Object> readArray(int depth) {
            final List<Object> list = new ArrayList<>();
            pos++; // '['
            skipWs();
            if (pos < src.length() && src.charAt(pos) == ']') { pos++; return list; }
            while (pos < src.length()) {
                skipWs();
                if (src.charAt(pos) == ']') { pos++; break; }
                list.add(readValue(depth));
                skipWs();
                if (pos < src.length() && src.charAt(pos) == ',') { pos++; continue; }
                if (pos < src.length() && src.charAt(pos) == ']') { pos++; break; }
                throw new IllegalStateException("arr_end");
            }
            return list;
        }

        private String readString() {
            if (pos >= src.length() || src.charAt(pos) != '"') throw new IllegalStateException("str");
            pos++;
            final StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                final char c = src.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\' && pos < src.length()) {
                    final char e = src.charAt(pos++);
                    if (e == '"') sb.append('"');
                    else if (e == '\\') sb.append('\\');
                    else if (e == '/') sb.append('/');
                    else if (e == 'b') sb.append('\b');
                    else if (e == 'f') sb.append('\f');
                    else if (e == 'n') sb.append('\n');
                    else if (e == 'r') sb.append('\r');
                    else if (e == 't') sb.append('\t');
                    else if (e == 'u' && pos + 4 <= src.length()) {
                        final int code = Integer.parseInt(src.substring(pos, pos + 4), 16);
                        sb.append((char) code);
                        pos += 4;
                    } else sb.append(e);
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalStateException("unterminated");
        }

        private Number readNumber() {
            final int start = pos;
            if (src.charAt(pos) == '-') pos++;
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) pos++;
            boolean isFloat = false;
            if (pos < src.length() && src.charAt(pos) == '.') {
                isFloat = true; pos++;
                while (pos < src.length() && Character.isDigit(src.charAt(pos))) pos++;
            }
            if (pos < src.length() && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
                isFloat = true; pos++;
                if (pos < src.length() && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) pos++;
                while (pos < src.length() && Character.isDigit(src.charAt(pos))) pos++;
            }
            final String num = src.substring(start, pos);
            if (isFloat) {
                return Double.parseDouble(num);
            }
            try {
                return Long.parseLong(num);
            } catch (NumberFormatException overflow) {
                return Double.parseDouble(num);
            }
        }

        private void skipWs() {
            while (pos < src.length()) {
                final char c = src.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos++;
                else break;
            }
        }

        public static String stringify(Object obj) {
            final StringBuilder sb = new StringBuilder();
            write(obj, sb, -1, 0);
            return sb.toString();
        }

        public static String pretty(Object obj) {
            final StringBuilder sb = new StringBuilder();
            write(obj, sb, 2, 0);
            return sb.toString();
        }

        @SuppressWarnings("unchecked")
        private static void write(Object obj, StringBuilder sb, int indent, int level) {
            if (obj == null) {
                sb.append("null");
            } else if (obj instanceof String) {
                writeString((String) obj, sb);
            } else if (obj instanceof Boolean) {
                sb.append(((Boolean) obj) ? "true" : "false");
            } else if (obj instanceof Number) {
                final double d = ((Number) obj).doubleValue();
                if (Double.isNaN(d) || Double.isInfinite(d)) sb.append("0");
                else sb.append(obj.toString());
            } else if (obj instanceof Map) {
                final Map<Object, Object> map = (Map<Object, Object>) obj;
                if (map.isEmpty()) { sb.append("{}"); return; }
                sb.append('{');
                boolean first = true;
                for (Map.Entry<Object, Object> e : map.entrySet()) {
                    if (!first) sb.append(',');
                    first = false;
                    if (indent > 0) { sb.append('\n'); appendIndent(sb, (level + 1) * indent); }
                    writeString(String.valueOf(e.getKey()), sb);
                    sb.append(indent > 0 ? ": " : ":");
                    write(e.getValue(), sb, indent, level + 1);
                }
                if (indent > 0) { sb.append('\n'); appendIndent(sb, level * indent); }
                sb.append('}');
            } else if (obj instanceof Iterable) {
                sb.append('[');
                boolean first = true;
                for (Object item : (Iterable<Object>) obj) {
                    if (!first) sb.append(',');
                    first = false;
                    write(item, sb, indent, level + 1);
                }
                sb.append(']');
            } else {
                writeString(String.valueOf(obj), sb);
            }
        }

        private static void appendIndent(StringBuilder sb, int n) {
            for (int i = 0; i < n; i++) sb.append(' ');
        }

        public static void writeString(String s, StringBuilder sb) {
            sb.append('"');
            for (int i = 0; i < s.length(); i++) {
                final char c = s.charAt(i);
                if (c == '"') sb.append("\\\"");
                else if (c == '\\') sb.append("\\\\");
                else if (c == '\b') sb.append("\\b");
                else if (c == '\f') sb.append("\\f");
                else if (c == '\n') sb.append("\\n");
                else if (c == '\r') sb.append("\\r");
                else if (c == '\t') sb.append("\\t");
                else if (c < 0x20) sb.append(String.format(Locale.US, "\\u%04x", (int) c));
                else sb.append(c);
            }
            sb.append('"');
        }

        @SuppressWarnings("unchecked")
        public static Map<String, Object> asMap(Object o) {
            return (o instanceof Map) ? (Map<String, Object>) o : null;
        }

        @SuppressWarnings("unchecked")
        public static List<Object> asList(Object o) {
            return (o instanceof List) ? (List<Object>) o : null;
        }

        public static String str(Map<String, Object> m, String k, String def) {
            if (m == null) return def;
            final Object v = m.get(k);
            return v instanceof String ? (String) v : def;
        }

        public static int numInt(Map<String, Object> m, String k, int def) {
            if (m == null) return def;
            final Object v = m.get(k);
            return v instanceof Number ? ((Number) v).intValue() : def;
        }

        public static long numLong(Map<String, Object> m, String k, long def) {
            if (m == null) return def;
            final Object v = m.get(k);
            return v instanceof Number ? ((Number) v).longValue() : def;
        }

        public static double numDouble(Map<String, Object> m, String k, double def) {
            if (m == null) return def;
            final Object v = m.get(k);
            return v instanceof Number ? ((Number) v).doubleValue() : def;
        }

        public static List<String> strList(Map<String, Object> m, String k) {
            return new ArrayList<>(new LinkedHashSet<>(strListOrdered(m, k)));
        }

        /** Like {@link #strList} but preserves element order and duplicates (e.g. quiz options). */
        public static List<String> strListOrdered(Map<String, Object> m, String k) {
            final List<String> out = new ArrayList<>();
            final List<Object> raw = m == null ? null : asList(m.get(k));
            if (raw != null) {
                for (Object o : raw) {
                    if (o != null) {
                        final String s = String.valueOf(o).trim();
                        if (!s.isEmpty()) out.add(s);
                    }
                }
            }
            return out;
        }
    }
}
