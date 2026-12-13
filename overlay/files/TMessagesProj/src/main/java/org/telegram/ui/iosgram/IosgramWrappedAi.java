package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.TextUtils;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicIntegerArray;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Personal zero-cost Cloudflare Worker gateway. The app sends one compact allowlisted digest automatically after
 * one-time URL + Bearer setup, caches the validated manifest in SQLite and never fails over to a paid provider.
 */
public final class IosgramWrappedAi {
    public static final String MODEL = "@cf/zai-org/glm-4.7-flash";
    public static final String PROMPT_VERSION = "wrapped-personal-v2";
    public static final int RESPONSE_SCHEMA_VERSION = 1;

    private static final String KEY_URL = "wrapped_worker_url_";
    private static final String KEY_COOLDOWN = "wrapped_worker_cooldown_";
    private static final String KEY_VARIANT_DAY = "wrapped_worker_variant_day_";
    private static final String KEY_SELECTED_VARIANT = "wrapped_worker_selected_variant_";
    private static final String KEY_VARIANT_COUNT = "wrapped_worker_variant_count_";
    private static final String KEY_PENDING_VARIANT = "wrapped_worker_pending_variant_";
    private static final String KEY_PENDING_YEAR = "wrapped_worker_pending_year_";
    private static final String KEY_PENDING_AT = "wrapped_worker_pending_at_";
    private static final String SECURE_PREFS = "iosgram_wrapped_worker_enc";
    private static final String KEY_ALIAS = "iosgram_wrapped_worker_aes_v1";
    private static final String ENC_PREFIX = "v1:";
    private static final int MAX_VARIANTS_PER_DAY = 6;

    private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "iosgram-wrapped-ai");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private static final AtomicIntegerArray GENERATIONS = new AtomicIntegerArray(UserConfig.MAX_ACCOUNT_COUNT);
    private static final String KEY_CREATED_VARIANT = "wrapped_ai_created_";
    private static final Set<String> IN_FLIGHT = Collections.synchronizedSet(new HashSet<String>());

    private IosgramWrappedAi() {}

    public interface Callback {
        void onManifest(IosgramWrappedDeck.Manifest manifest, String status);
    }

    public static boolean isConfigured(int account) {
        return !TextUtils.isEmpty(workerUrl(account)) && !TextUtils.isEmpty(getToken(account));
    }

    public static String workerUrl(int account) {
        String encrypted = getSecret("url_" + account);
        if (!TextUtils.isEmpty(encrypted)) return encrypted;
        // One-time migration from early Stage 2 builds; keep plaintext only if encryption fails.
        String legacy = IosgramConfig.prefs().getString(KEY_URL + account, "").trim();
        String normalized = normalizeWorkerUrl(legacy);
        if (!normalized.isEmpty() && putSecret("url_" + account, normalized)) {
            IosgramConfig.prefs().edit().remove(KEY_URL + account).apply();
            return normalized;
        }
        return "";
    }

    public static boolean hasToken(int account) { return !TextUtils.isEmpty(getToken(account)); }

    /** Returns false rather than ever persisting the Bearer token in plaintext. */
    public static boolean configure(int account, String rawUrl, String rawToken) {
        String url = normalizeWorkerUrl(rawUrl);
        String token = rawToken != null ? rawToken.trim() : "";
        if (url.isEmpty() || token.length() < 16 || token.length() > 256) return false;
        if (!putSecret("url_" + account, url)) return false;
        if (!putToken(account, token)) { putSecret("url_" + account, ""); return false; }
        IosgramConfig.prefs().edit().remove(KEY_URL + account).remove(KEY_COOLDOWN + account).apply();
        return true;
    }

    public static void disconnect(int account) {
        IosgramConfig.prefs().edit().remove(KEY_URL + account).remove(KEY_COOLDOWN + account).apply();
        putSecret("url_" + account, "");
        putToken(account, "");
    }

    public static void clearYear(int account, int year) {
        if (account < 0 || account >= GENERATIONS.length() || year <= 2012) return;
        synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
            SharedPreferences p = IosgramConfig.prefs();
            SharedPreferences.Editor wipe = p.edit().remove(KEY_SELECTED_VARIANT + account + "_" + year);
            for (int variant = 1; variant <= MAX_VARIANTS_PER_DAY; variant++) {
                wipe.remove(KEY_CREATED_VARIANT + account + "_" + year + "_" + variant);
            }
            if (p.getInt(KEY_PENDING_YEAR + account, -1) == year) {
                wipe.remove(KEY_PENDING_VARIANT + account).remove(KEY_PENDING_YEAR + account).remove(KEY_PENDING_AT + account);
            }
            wipe.apply();
        }
    }

    public static void clearAccount(int account) {
        if (account < 0 || account >= GENERATIONS.length()) return;
        final int generation = GENERATIONS.incrementAndGet(account);
        synchronized (IN_FLIGHT) {
            java.util.Iterator<String> it = IN_FLIGHT.iterator();
            String prefix = account + ":";
            while (it.hasNext()) { String key = it.next(); if (key.startsWith(prefix)) it.remove(); }
        }
        disconnect(account);
        SharedPreferences.Editor wipe = IosgramConfig.prefs().edit().remove(KEY_SELECTED_VARIANT + account).remove(KEY_VARIANT_DAY + account)
            .remove(KEY_VARIANT_COUNT + account).remove(KEY_PENDING_VARIANT + account)
            .remove(KEY_PENDING_YEAR + account).remove(KEY_PENDING_AT + account);
        for (Map.Entry<String, ?> entry : IosgramConfig.prefs().getAll().entrySet()) {
            if (entry.getKey().startsWith(KEY_CREATED_VARIANT + account + "_")
                || entry.getKey().startsWith(KEY_SELECTED_VARIANT + account + "_")) wipe.remove(entry.getKey());
        }
        wipe.apply();
    }

    public static String normalizeWorkerUrl(String raw) {
        if (raw == null) return "";
        try {
            String value = raw.trim();
            if (!value.startsWith("https://") || IosgramPublicUrlPolicy.normalizeHttps(value).isEmpty()) return "";
            URI uri = new URI(value);
            String host = uri.getHost();
            if (host == null || !"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null || uri.getRawFragment() != null || (uri.getPort() != -1 && uri.getPort() != 443)) return "";
            host = host.toLowerCase(Locale.ROOT);
            if (host.equals("localhost") || host.endsWith(".local") || host.matches("[0-9.]+") || host.contains(":")) return "";
            String path = uri.getPath() != null ? uri.getPath() : "";
            if (path.endsWith("/v1/analyze")) path = path.substring(0, path.length() - "/v1/analyze".length());
            if (path.endsWith("/health")) path = path.substring(0, path.length() - "/health".length());
            while (path.endsWith("/")) path = path.substring(0, path.length() - 1);
            return "https://" + host + path;
        } catch (Throwable ignore) { return ""; }
    }

    /** One user-triggered creative variant, capped per local day and registered for exact later cache lookup. */
    public static int nextVariant(int account) { return nextVariant(account, 0); }

    public static synchronized int nextVariant(int account, int year) {
        List<Integer> existing = createdVariants(account, year);
        int variant = -1;
        for (int candidate = 1; candidate <= MAX_VARIANTS_PER_DAY; candidate++) if (!existing.contains(candidate)) { variant = candidate; break; }
        if (variant < 0) return -1;
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        SharedPreferences p = IosgramConfig.prefs();
        int used = IosgramWrappedAiBudget.consume(day, p.getString(KEY_VARIANT_DAY + account, ""),
            p.getInt(KEY_VARIANT_COUNT + account, 0), MAX_VARIANTS_PER_DAY);
        if (used < 0) return -1;
        p.edit().putString(KEY_VARIANT_DAY + account, day).putInt(KEY_VARIANT_COUNT + account, used)
            .putInt(KEY_PENDING_VARIANT + account, variant).putInt(KEY_PENDING_YEAR + account, year)
            .putLong(KEY_PENDING_AT + account, System.currentTimeMillis()).commit();
        return variant;
    }

    public static List<Integer> createdVariants(int account, int year) {
        List<Integer> out = new ArrayList<>();
        SharedPreferences p = IosgramConfig.prefs();
        for (int variant = 1; variant <= MAX_VARIANTS_PER_DAY; variant++) {
            if (p.getBoolean(KEY_CREATED_VARIANT + account + "_" + year + "_" + variant, false)) out.add(variant);
        }
        Collections.sort(out);
        return out;
    }

    public static void markVariantCreated(int account, int year, int variant) {
        if (variant > 0 && variant <= MAX_VARIANTS_PER_DAY) {
            IosgramConfig.prefs().edit().putBoolean(KEY_CREATED_VARIANT + account + "_" + year + "_" + variant, true).apply();
        }
    }

    public static int selectedVariant(int account) { return selectedVariant(account, 0); }

    public static int selectedVariant(int account, int year) {
        return Math.max(-1, Math.min(MAX_VARIANTS_PER_DAY,
            IosgramConfig.prefs().getInt(KEY_SELECTED_VARIANT + account + "_" + year, 0)));
    }

    public static void selectVariant(int account, int variant) { selectVariant(account, 0, variant); }

    public static void selectVariant(int account, int year, int variant) {
        IosgramConfig.prefs().edit().putInt(KEY_SELECTED_VARIANT + account + "_" + year,
            Math.max(-1, Math.min(MAX_VARIANTS_PER_DAY, variant))).apply();
    }

    /** Called only after exact cache miss. New-button permits and cache-miss regenerations share one daily counter. */
    private static synchronized boolean consumeNetworkAllowance(int account, int year, int variant, boolean force) {
        if (variant <= 0) return true;
        SharedPreferences p = IosgramConfig.prefs();
        long now = System.currentTimeMillis(), issued = p.getLong(KEY_PENDING_AT + account, 0L);
        boolean matching = p.getInt(KEY_PENDING_VARIANT + account, -1) == variant && p.getInt(KEY_PENDING_YEAR + account, -1) == year;
        if (force && matching && IosgramWrappedAiBudget.permitFresh(now, issued)) {
            p.edit().remove(KEY_PENDING_VARIANT + account).remove(KEY_PENDING_YEAR + account).remove(KEY_PENDING_AT + account).commit();
            return true;
        }
        if (matching) p.edit().remove(KEY_PENDING_VARIANT + account).remove(KEY_PENDING_YEAR + account).remove(KEY_PENDING_AT + account).commit();
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        int used = IosgramWrappedAiBudget.consume(day, p.getString(KEY_VARIANT_DAY + account, ""),
            p.getInt(KEY_VARIANT_COUNT + account, 0), MAX_VARIANTS_PER_DAY);
        if (used < 0) return false;
        return p.edit().putString(KEY_VARIANT_DAY + account, day).putInt(KEY_VARIANT_COUNT + account, used).commit();
    }

    /** Updates URL without ever exposing or duplicating the existing Keystore token. */
    public static boolean updateWorkerUrl(int account, String rawUrl) {
        String url = normalizeWorkerUrl(rawUrl);
        if (url.isEmpty() || !hasToken(account) || !putSecret("url_" + account, url)) return false;
        IosgramConfig.prefs().edit().remove(KEY_URL + account).remove(KEY_COOLDOWN + account).apply();
        return true;
    }

    public static void analyzeAsync(int account, int year, IosgramWrappedDeck.Facts facts, int variant,
                                    boolean force, Callback callback) {
        if (facts == null || account < 0 || account >= GENERATIONS.length()) return;
        if (!isConfigured(account)) {
            if (callback != null) callback.onManifest(null, "not_configured");
            return;
        }
        final int generation = GENERATIONS.get(account);
        final int storeGeneration = IosgramWrappedStore.accountGeneration(account);
        POOL.execute(() -> {
            if (generation != GENERATIONS.get(account) || IosgramWrappedStore.accountGeneration(account) != storeGeneration) return;
            String flightKey = "";
            try {
                PreparedDigest prepared = buildDigest(facts, variant);
                if (prepared == null) {
                    deliverCurrent(account, generation, storeGeneration, callback, null, "insufficient_safe_digest");
                    return;
                }
                flightKey = account + ":" + generation + ":" + prepared.hash;
                if (!IN_FLIGHT.add(flightKey)) {
                    deliverCurrent(account, generation, storeGeneration, callback, null, "in_flight");
                    return;
                }
                IosgramWrappedStore store = IosgramWrappedStore.getInstance(account);
                if (!force) {
                    String cached = store.getCachedAiManifestIfCurrent(prepared.hash, storeGeneration);
                    if (!TextUtils.isEmpty(cached)) {
                        IosgramWrappedDeck.Manifest cachedManifest = parseEnvelope(cached, prepared.evidenceIds);
                        if (cachedManifest != null) {
                            deliverCurrent(account, generation, storeGeneration, callback, cachedManifest, "cached");
                            return;
                        }
                    }
                }
                final long cooldown = IosgramConfig.prefs().getLong(KEY_COOLDOWN + account, 0L);
                final long cooldownLeft = cooldown - System.currentTimeMillis();
                if (cooldownLeft > 0 && (!force || cooldownLeft > 3600_000L)) {
                    deliverCurrent(account, generation, storeGeneration, callback, null, cooldownLeft > 3600_000L ? "quota" : "cooldown");
                    return;
                }
                synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
                    if (!isCurrent(account, generation, storeGeneration)) return;
                    if (!consumeNetworkAllowance(account, year, variant, force)) {
                        deliverCurrent(account, generation, storeGeneration, callback, null, "daily_limit"); return;
                    }
                }
                if (!isCurrent(account, generation, storeGeneration)) return;
                String endpoint = workerUrl(account) + "/v1/analyze";
                IosgramPublicHttp.Response response = IosgramPublicHttp.postJson(endpoint, prepared.canonicalJson,
                    getToken(account), 45_000, 64 * 1024);
                if (generation != GENERATIONS.get(account) || IosgramWrappedStore.accountGeneration(account) != storeGeneration) return;
                if (response.status == 429 || response.status == 402) {
                    setCooldownIfCurrent(account, generation, storeGeneration, 6L * 3600_000L);
                    deliverCurrent(account, generation, storeGeneration, callback, null, "quota");
                    return;
                }
                if (response.status == 401 || response.status == 403) {
                    deliverCurrent(account, generation, storeGeneration, callback, null, "unauthorized");
                    return;
                }
                if (response.status != 200) {
                    setCooldownIfCurrent(account, generation, storeGeneration, 15L * 60_000L);
                    deliverCurrent(account, generation, storeGeneration, callback, null, "worker_unavailable");
                    return;
                }
                IosgramWrappedDeck.Manifest manifest = parseEnvelope(response.utf8(), prepared.evidenceIds);
                if (manifest == null) {
                    setCooldownIfCurrent(account, generation, storeGeneration, 15L * 60_000L);
                    deliverCurrent(account, generation, storeGeneration, callback, null, "invalid_manifest");
                    return;
                }
                manifest.variant = variant;
                // Cache only the sanitized, validated response envelope — never the request payload.
                synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
                    if (generation != GENERATIONS.get(account) || IosgramWrappedStore.accountGeneration(account) != storeGeneration) return;
                    if (!store.putCachedAiManifestIfCurrent(year, prepared.hash, prepared.requestKind, MODEL,
                        response.utf8(), storeGeneration)) return;
                    markVariantCreated(account, year, variant);
                    IosgramConfig.prefs().edit().remove(KEY_COOLDOWN + account).apply();
                }
                deliverCurrent(account, generation, storeGeneration, callback, manifest, "ok");
            } catch (Throwable e) {
                FileLog.e("Wrapped AI request failed: " + e.getClass().getSimpleName());
                setCooldownIfCurrent(account, generation, storeGeneration, 15L * 60_000L);
                deliverCurrent(account, generation, storeGeneration, callback, null, "offline_fallback");
            } finally {
                if (!flightKey.isEmpty()) IN_FLIGHT.remove(flightKey);
            }
        });
    }

    public static void healthAsync(int account, HealthCallback callback) {
        if (callback == null || account < 0 || account >= GENERATIONS.length()) return;
        if (!isConfigured(account)) { callback.onHealth(false, "not_configured"); return; }
        final int generation = GENERATIONS.get(account);
        final int storeGeneration = IosgramWrappedStore.accountGeneration(account);
        POOL.execute(() -> {
            if (!isCurrent(account, generation, storeGeneration)) return;
            try {
                java.util.Map<String, String> headers = new java.util.HashMap<>();
                headers.put("Authorization", "Bearer " + getToken(account));
                headers.put("Accept", "application/json");
                headers.put("Cache-Control", "no-store");
                headers.put("User-Agent", "iOSgram-Wrapped/2 (Android)");
                IosgramPublicHttp.Response response = IosgramPublicHttp.get(workerUrl(account) + "/health", headers, 12_000, 8192);
                if (response.status != 200) {
                    deliverHealthCurrent(account, generation, storeGeneration, callback, false, "http_" + response.status);
                    return;
                }
                JSONObject o = new JSONObject(response.utf8());
                boolean ok = o.optBoolean("ok") && o.optInt("contractVersion") == RESPONSE_SCHEMA_VERSION
                    && PROMPT_VERSION.equals(o.optString("templateVersion")) && MODEL.equals(o.optString("model"))
                    && o.optBoolean("free_eligible") && !o.optBoolean("paid_failover", true);
                deliverHealthCurrent(account, generation, storeGeneration, callback, ok, ok ? "ok" : "invalid_health");
            } catch (Throwable e) {
                deliverHealthCurrent(account, generation, storeGeneration, callback, false, "offline");
            }
        });
    }

    public interface HealthCallback { void onHealth(boolean ok, String status); }

    private static void deliverHealthCurrent(int account, int generation, int storeGeneration,
                                             HealthCallback callback, boolean ok, String status) {
        AndroidUtilities.runOnUIThread(() -> {
            if (isCurrent(account, generation, storeGeneration)) callback.onHealth(ok, status);
        });
    }

    private static void deliverCurrent(int account, int generation, int storeGeneration, Callback callback,
                                       IosgramWrappedDeck.Manifest manifest, String status) {
        if (callback == null) return;
        AndroidUtilities.runOnUIThread(() -> {
            if (generation == GENERATIONS.get(account)
                && IosgramWrappedStore.accountGeneration(account) == storeGeneration) {
                callback.onManifest(manifest, status);
            }
        });
    }

    private static void deliver(Callback callback, IosgramWrappedDeck.Manifest manifest, String status) {
        if (callback == null) return;
        AndroidUtilities.runOnUIThread(() -> callback.onManifest(manifest, status));
    }

    private static boolean isCurrent(int account, int generation, int storeGeneration) {
        return generation == GENERATIONS.get(account)
            && IosgramWrappedStore.accountGeneration(account) == storeGeneration;
    }

    private static void setCooldownIfCurrent(int account, int generation, int storeGeneration, long durationMs) {
        synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
            if (!isCurrent(account, generation, storeGeneration)) return;
            IosgramConfig.prefs().edit().putLong(KEY_COOLDOWN + account,
                System.currentTimeMillis() + Math.max(0L, durationMs)).apply();
        }
    }

    private static final class PreparedDigest {
        String canonicalJson;
        String hash;
        String requestKind;
        Set<String> evidenceIds;
    }

    /** Package-visible for source/JVM contract audits. */
    static PreparedDigest buildDigest(IosgramWrappedDeck.Facts f, int variant) {
        try {
            JSONObject root = new JSONObject();
            String kind = f.channel != null ? "channel_vibe" : (f.duet != null ? "duet_vibe" : "personal_vibe");
            root.put("schema_version", 1);
            root.put("request_kind", kind);
            root.put("prompt_version", PROMPT_VERSION);
            root.put("locale", f.ru ? "ru-RU" : "en-US");
            JSONObject period = new JSONObject();
            period.put("from", safeDate(f.periodFrom));
            period.put("to", safeDate(f.periodTo));
            period.put("complete_year", f.completeYear);
            root.put("period", period);
            JSONObject coverage = new JSONObject();
            coverage.put("eligible_dialogs", f.channel != null ? 0 : Math.max(0, f.eligibleDialogs));
            coverage.put("completed_dialogs", f.channel != null ? 0 : Math.max(0, f.completedDialogs));
            coverage.put("has_gaps", f.hasGaps);
            coverage.put("pair_active_days", f.duet != null && f.duet.result != null ? f.duet.result.activeDays : 0);
            root.put("coverage", coverage);
            JSONObject stats = new JSONObject();
            stats.put("own_messages", Math.max(0, f.channel != null ? f.channel.posts : f.sentMessages));
            stats.put("active_sent_days", f.channel != null ? 0 : Math.max(0, f.activeDays));
            stats.put("night_ratio", round3(f.sentMessages > 0 ? (double) f.nightMessages / f.sentMessages : 0));
            stats.put("average_message_chars", f.channel != null
                ? (f.channel.posts > 0 ? Math.round((double) f.channel.chars / f.channel.posts) : 0)
                : (f.sentMessages > 0 ? Math.round((double) f.charsWritten / f.sentMessages) : 0));
            root.put("stats", stats);
            JSONArray evidence = new JSONArray();
            Set<String> ids = new HashSet<>();
            Set<String> privateNeedles = new HashSet<>();
            int sid = 1;
            if (f.sentMessages > 0) {
                evidence.put(ratio("S" + sid++, "night_own_messages", (double) f.nightMessages / f.sentMessages, f.sentMessages));
                evidence.put(ratio("S" + sid++, "weekend_own_messages", (double) f.weekendMessages / f.sentMessages, f.sentMessages));
                if (f.replies > 0) evidence.put(ratio("S" + sid++, "reply_share", (double) f.replies / f.sentMessages, f.sentMessages));
            }
            int iid = 1;
            for (IosgramWrappedDeck.Item topic : f.topics) {
                if (iid > 8) break;
                String label = IosgramWrappedSanitizer.cleanPublicLabel(topic.title, 70);
                if (label == null) continue;
                JSONObject o = new JSONObject();
                o.put("id", "T" + iid++); o.put("type", "interest"); o.put("key", "topic_" + (iid - 1));
                o.put("label", label); o.put("visibility", "local_aggregate");
                o.put("strength", round3(Math.min(1.0, topic.value / 100.0)));
                evidence.put(o);
            }
            int mid = 1;
            for (IosgramWrappedDeck.Item track : f.tracks) {
                if (mid > 6 || !track.publicCatalog) continue;
                String title = IosgramWrappedSanitizer.cleanPublicLabel(track.title, 110);
                String artist = IosgramWrappedSanitizer.cleanPublicLabel(track.artist, 80);
                if (title == null) continue;
                JSONObject o = new JSONObject();
                o.put("id", "GM" + mid++); o.put("type", "track"); o.put("title", title);
                if (artist != null) o.put("artist", artist);
                o.put("visibility", "public_catalog");
                o.put("qualified_plays", Math.max(0, Math.min(Integer.MAX_VALUE, track.value)));
                o.put("source", safeSource(track.source));
                evidence.put(o);
            }
            if (f.duet != null && f.duet.result != null) {
                IosgramWrappedSharedCode.Result duet = f.duet.result;
                for (IosgramWrappedSharedCode.Evidence e : duet.evidence) {
                    if (e.kind.contains("phrase")) {
                        String text = IosgramWrappedSanitizer.cleanUtterance(e.label.replace("«", "").replace("»", ""));
                        if (text == null) continue;
                        JSONObject o = new JSONObject();
                        o.put("id", e.id); o.put("type", e.kind); o.put("text", text);
                        o.put("a_uses", e.aUses); o.put("b_uses", e.bUses); o.put("a_days", e.aDays); o.put("b_days", e.bDays);
                        evidence.put(o);
                    } else if (e.publicCatalog && ("interest".equals(e.kind) || "media".equals(e.kind))) {
                        String label = IosgramWrappedSanitizer.cleanPublicLabel(e.label, 100);
                        if (label == null) continue;
                        JSONObject o = new JSONObject();
                        o.put("id", e.id); o.put("type", "interest".equals(e.kind) ? "interest" : "media");
                        o.put("label", label); o.put("visibility", "public_catalog");
                        o.put("strength", 0.8);
                        evidence.put(o);
                    } else if ("interest".equals(e.kind)) {
                        privateNeedles.add(e.label.toLowerCase(Locale.ROOT));
                    }
                }
                addSideInterests(evidence, duet.sideAInterests, privateNeedles);
                addSideInterests(evidence, duet.sideBInterests, privateNeedles);
                int uid = 1;
                for (IosgramWrappedSharedCode.Utterance u : duet.localUtterances) {
                    if (uid > 40 || evidence.length() >= 56) break;
                    String text = IosgramWrappedSanitizer.cleanUtterance(u.text);
                    if (text == null || containsPrivateNeedle(text, privateNeedles)) continue;
                    JSONObject o = new JSONObject();
                    o.put("id", String.format(Locale.ROOT, "U%02d", uid++));
                    o.put("type", "utterance"); o.put("side", "B".equals(u.side) ? "B" : "A");
                    o.put("month", safeMonth(u.month)); o.put("text", text);
                    evidence.put(o);
                }
            }
            if (f.channel != null) {
                String text = IosgramWrappedSanitizer.cleanUtterance(f.channel.bestText);
                if (text != null) {
                    JSONObject o = new JSONObject();
                    o.put("id", "U01"); o.put("type", "utterance"); o.put("side", "A");
                    o.put("month", monthForUnix(f.channel.bestDate)); o.put("text", text);
                    evidence.put(o);
                }
            }
            root.put("evidence", evidence);
            JSONArray outputs = new JSONArray();
            outputs.put("hobby_matches"); outputs.put("aesthetic"); outputs.put("decade"); outputs.put("universe"); outputs.put("roast");
            root.put("requested_outputs", outputs);
            root.put("creative_variant", Math.max(0, variant));
            String canonical = canonicalJson(root);
            // Bound at the byte level by dropping optional trailing utterances, never by cutting UTF-8 or JSON.
            while (IosgramWrappedSanitizer.utf8Size(canonical) > IosgramWrappedSanitizer.MAX_DIGEST_BYTES && evidence.length() > 0) {
                int remove = -1;
                for (int i = evidence.length() - 1; i >= 0; i--) {
                    JSONObject item = evidence.optJSONObject(i);
                    if (item != null && "utterance".equals(item.optString("type"))) { remove = i; break; }
                }
                if (remove < 0) break;
                evidence.remove(remove);
                canonical = canonicalJson(root);
            }
            if (!IosgramWrappedSanitizer.isSerializedDigestSafe(canonical)) return null;
            for (int i = 0; i < evidence.length(); i++) if (!ids.add(evidence.getJSONObject(i).getString("id"))) return null;
            PreparedDigest out = new PreparedDigest();
            out.canonicalJson = canonical; out.hash = IosgramWrappedSanitizer.sha256(canonical + ":" + MODEL + ":" + RESPONSE_SCHEMA_VERSION);
            out.requestKind = kind; out.evidenceIds = ids;
            return out;
        } catch (Throwable e) {
            FileLog.e("Wrapped digest rejected: " + e.getClass().getSimpleName());
            return null;
        }
    }

    private static void addSideInterests(JSONArray evidence, List<IosgramWrappedSharedCode.Evidence> list, Set<String> privateNeedles) throws Exception {
        if (list == null) return;
        for (IosgramWrappedSharedCode.Evidence e : list) {
            if (!e.publicCatalog) { privateNeedles.add(e.label.toLowerCase(Locale.ROOT)); continue; }
            String label = IosgramWrappedSanitizer.cleanPublicLabel(e.label, 90);
            if (label == null) continue;
            JSONObject o = new JSONObject();
            o.put("id", e.id); o.put("type", e.kind); o.put("label", label);
            o.put("visibility", "public_catalog"); o.put("strength", 0.65);
            evidence.put(o);
        }
    }

    private static JSONObject ratio(String id, String key, double value, int n) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", id); o.put("type", "ratio"); o.put("key", key); o.put("value", round3(value)); o.put("sample_n", n);
        return o;
    }

    /** Strict client-side validation mirrors the Worker's allowlist and existing-evidence rule. */
    static IosgramWrappedDeck.Manifest parseEnvelope(String raw, Set<String> allowedEvidence) {
        try {
            if (raw == null || IosgramWrappedSanitizer.utf8Size(raw) > 64 * 1024) return null;
            JSONObject envelope = new JSONObject(raw);
            if (envelope.length() != 2 || !MODEL.equals(envelope.optString("model"))) return null;
            JSONObject root = envelope.optJSONObject("manifest");
            if (root == null || root.optInt("schemaVersion") != RESPONSE_SCHEMA_VERSION) return null;
            Set<String> rootKeys = keys(root);
            Set<String> allowedRoot = new HashSet<>(Arrays.asList("schemaVersion", "hobbyMatches", "cards", "roast",
                "coverTagline", "rhythmName", "portraitTitle"));
            if (!allowedRoot.containsAll(rootKeys)) return null;
            IosgramWrappedDeck.Manifest out = new IosgramWrappedDeck.Manifest();
            out.fromAi = true; out.model = MODEL;
            out.coverTagline = optionalCreative(root, "coverTagline", 110, true);
            out.rhythmName = optionalCreative(root, "rhythmName", 70, false);
            out.portraitTitle = optionalCreative(root, "portraitTitle", 90, true);
            if (out.coverTagline == null || out.rhythmName == null || out.portraitTitle == null) return null;
            JSONArray hobbies = root.optJSONArray("hobbyMatches");
            if (hobbies == null || hobbies.length() > 4) return null;
            for (int i = 0; i < hobbies.length(); i++) {
                JSONObject h = hobbies.optJSONObject(i);
                if (h == null || !keys(h).equals(new HashSet<>(Arrays.asList("left", "right", "label", "confidence", "evidence")))) return null;
                String left = h.optString("left"), right = h.optString("right");
                if (!allowedEvidence.contains(left) || !allowedEvidence.contains(right) || left.equals(right)) return null;
                double confidence = h.optDouble("confidence", -1);
                if (confidence < 0.5 || confidence > 1.0) return null;
                String label = IosgramWrappedSanitizer.cleanCreativeText(h.optString("label"), 100, false);
                JSONArray ev = h.optJSONArray("evidence");
                if (label == null || !validEvidenceArray(ev, allowedEvidence, 4)
                    || !contains(ev, left) || !contains(ev, right)) return null;
                out.hobbyMatches.add(new IosgramWrappedDeck.HobbyMatch(left, right, label, (float) confidence));
            }
            JSONArray cards = root.optJSONArray("cards");
            if (cards == null || cards.length() < 1 || cards.length() > IosgramWrappedDeck.MAX_AI_SCENES) return null;
            Set<String> kinds = new HashSet<>();
            for (int i = 0; i < cards.length(); i++) {
                JSONObject c = cards.optJSONObject(i);
                if (c == null || !keys(c).equals(new HashSet<>(Arrays.asList("kind", "title", "copy", "evidence", "visual")))) return null;
                String kind = c.optString("kind");
                if (!Arrays.asList("aesthetic", "decade", "universe", "duet_vibe", "channel_vibe").contains(kind) || !kinds.add(kind)) return null;
                String title = IosgramWrappedSanitizer.cleanCreativeText(c.optString("title"), 90, true);
                String copy = IosgramWrappedSanitizer.cleanCreativeText(c.optString("copy"), 280, false);
                JSONArray ev = c.optJSONArray("evidence");
                JSONObject visual = c.optJSONObject("visual");
                if (title == null || copy == null || !validEvidenceArray(ev, allowedEvidence, 6) || ev.length() == 0 || visual == null) return null;
                IosgramWrappedDeck.Visual parsedVisual = parseVisual(visual, title + copy);
                if (parsedVisual == null) return null;
                List<String> refs = new ArrayList<>();
                for (int j = 0; j < ev.length(); j++) refs.add(ev.getString(j));
                out.cards.add(new IosgramWrappedDeck.VibeCard(kind, title, copy, refs, parsedVisual));
            }
            if (root.has("roast")) {
                JSONObject roast = root.optJSONObject("roast");
                if (roast == null || !keys(roast).equals(new HashSet<>(Arrays.asList("text", "evidence")))) return null;
                String text = IosgramWrappedSanitizer.cleanCreativeText(roast.optString("text"), 240, false);
                if (text == null || !validEvidenceArray(roast.optJSONArray("evidence"), allowedEvidence, 5)) return null;
                out.roast = text;
            }
            return out;
        } catch (Throwable ignore) { return null; }
    }

    private static IosgramWrappedDeck.Visual parseVisual(JSONObject v, String seed) throws Exception {
        Set<String> allowed = new HashSet<>(Arrays.asList("queries", "fallbackQueries", "moodTerms", "palette", "avoid"));
        if (!keys(v).contains("queries") || !keys(v).contains("palette") || !allowed.containsAll(keys(v))) return null;
        List<String> rawQ = strings(v.optJSONArray("queries"), 3);
        List<String> rawF = strings(v.optJSONArray("fallbackQueries"), 3);
        List<String> queries = IosgramWrappedSanitizer.cleanQueries(rawQ, 3);
        List<String> fallbacks = IosgramWrappedSanitizer.cleanQueries(rawF, 3);
        if (queries.size() != rawQ.size() || queries.isEmpty() || fallbacks.size() != rawF.size()) return null;
        JSONArray colors = v.optJSONArray("palette");
        if (colors == null || colors.length() < 2 || colors.length() > 4) return null;
        int[] palette = new int[colors.length()];
        for (int i = 0; i < colors.length(); i++) {
            String hex = colors.optString(i);
            int parsed = IosgramWrappedSanitizer.parseColor(hex, -1);
            if (parsed == -1) return null;
            palette[i] = parsed;
        }
        if (v.has("moodTerms")) {
            List<String> mood = strings(v.optJSONArray("moodTerms"), 5);
            for (String m : mood) if (m == null || !m.matches("^[a-zA-Z][a-zA-Z \\-]{1,32}$")) return null;
        }
        if (v.has("avoid")) {
            List<String> avoid = strings(v.optJSONArray("avoid"), 6);
            for (String a : avoid) if (a == null || !a.matches("^[a-zA-Z][a-zA-Z \\-]{0,40}$")) return null;
        }
        return new IosgramWrappedDeck.Visual(IosgramWrappedSanitizer.sha256(seed + queries + palette).substring(0, 24),
            queries, fallbacks, palette);
    }

    private static boolean validEvidenceArray(JSONArray a, Set<String> allowed, int max) {
        if (a == null || a.length() > max) return false;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < a.length(); i++) {
            String id = a.optString(i);
            if (!allowed.contains(id) || !seen.add(id)) return false;
        }
        return true;
    }

    private static boolean contains(JSONArray a, String value) {
        for (int i = 0; i < a.length(); i++) if (value.equals(a.optString(i))) return true;
        return false;
    }

    private static List<String> strings(JSONArray a, int max) {
        if (a == null || a.length() > max) return null;
        List<String> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) { String s = a.optString(i, null); if (s == null) return null; out.add(s); }
        return out;
    }

    private static Set<String> keys(JSONObject o) {
        Set<String> out = new HashSet<>();
        for (java.util.Iterator<String> it = o.keys(); it.hasNext();) out.add(it.next());
        return out;
    }

    private static String optionalCreative(JSONObject o, String key, int max, boolean year) {
        if (!o.has(key)) return "";
        return IosgramWrappedSanitizer.cleanCreativeText(o.optString(key), max, year);
    }

    /** Deterministic SHA-256 input: recursively sorted object keys and unambiguous JSON string escaping. */
    static String canonicalJson(Object value) throws Exception {
        if (value == null || value == JSONObject.NULL) return "null";
        if (value instanceof JSONObject) {
            JSONObject o = (JSONObject) value;
            TreeMap<String, Object> sorted = new TreeMap<>();
            for (java.util.Iterator<String> it = o.keys(); it.hasNext();) { String k = it.next(); sorted.put(k, o.get(k)); }
            StringBuilder b = new StringBuilder("{");
            boolean first = true;
            for (java.util.Map.Entry<String, Object> e : sorted.entrySet()) {
                if (!first) b.append(','); first = false;
                b.append(JSONObject.quote(e.getKey())).append(':').append(canonicalJson(e.getValue()));
            }
            return b.append('}').toString();
        }
        if (value instanceof JSONArray) {
            JSONArray a = (JSONArray) value;
            StringBuilder b = new StringBuilder("[");
            for (int i = 0; i < a.length(); i++) { if (i > 0) b.append(','); b.append(canonicalJson(a.get(i))); }
            return b.append(']').toString();
        }
        if (value instanceof String) return JSONObject.quote((String) value);
        if (value instanceof Number || value instanceof Boolean) return value.toString();
        throw new IllegalArgumentException("Unsupported JSON value");
    }

    private static boolean containsPrivateNeedle(String text, Set<String> needles) {
        String lower = text.toLowerCase(Locale.ROOT);
        for (String needle : needles) if (needle.length() >= 5 && lower.contains(needle)) return true;
        return false;
    }

    private static String safeDate(String raw) { return raw != null && raw.matches("\\d{4}-\\d{2}-\\d{2}") ? raw : ""; }
    private static String safeMonth(String raw) { return raw != null && raw.matches("\\d{4}-\\d{2}") ? raw : ""; }
    private static String monthForUnix(int sec) {
        if (sec <= 0) return "";
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(sec * 1000L);
        return String.format(Locale.ROOT, "%04d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1);
    }
    private static String safeSource(String source) {
        if (source == null) return "unknown";
        return source.matches("[a-z_]{2,24}") ? source : "unknown";
    }
    private static double round3(double v) { return Double.isNaN(v) || Double.isInfinite(v) ? 0 : Math.round(v * 1000.0) / 1000.0; }

    private static String readBounded(InputStream raw, int max) throws Exception {
        if (raw == null) return "";
        try (InputStream in = new BufferedInputStream(raw)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[2048]; int n;
            while ((n = in.read(buf)) > 0) {
                if (out.size() + n > max) throw new IllegalArgumentException("too large");
                out.write(buf, 0, n);
            }
            return out.toString("UTF-8");
        }
    }

    // ---- Android Keystore AES-256-GCM token storage -------------------------------------------

    private static SharedPreferences securePrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(SECURE_PREFS, Context.MODE_PRIVATE);
    }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(KEY_ALIAS)) {
            KeyStore.Entry entry = ks.getEntry(KEY_ALIAS, null);
            if (entry instanceof KeyStore.SecretKeyEntry) return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        KeyGenParameterSpec.Builder spec = new KeyGenParameterSpec.Builder(KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setRandomizedEncryptionRequired(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) spec.setUnlockedDeviceRequired(false);
        generator.init(spec.build());
        return generator.generateKey();
    }

    private static synchronized boolean putToken(int account, String token) {
        return putSecret("token_" + account, token);
    }

    private static synchronized String getToken(int account) {
        return getSecret("token_" + account);
    }

    /** Domain-separated AES-GCM: a copied token ciphertext can never be decrypted as a Worker URL. */
    private static boolean putSecret(String name, String value) {
        try {
            if (TextUtils.isEmpty(value)) { securePrefs().edit().remove(name).apply(); return true; }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            cipher.updateAAD(("iosgram.wrapped.worker." + name).getBytes(StandardCharsets.UTF_8));
            byte[] iv = cipher.getIV();
            byte[] encrypted = cipher.doFinal(value.trim().getBytes(StandardCharsets.UTF_8));
            byte[] packed = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, packed, 0, iv.length);
            System.arraycopy(encrypted, 0, packed, iv.length, encrypted.length);
            // commit(): never report success before the ciphertext is durably in private app storage.
            return securePrefs().edit().putString(name, ENC_PREFIX + Base64.encodeToString(packed, Base64.NO_WRAP)).commit();
        } catch (Throwable e) {
            FileLog.e("Wrapped Keystore write failed: " + e.getClass().getSimpleName());
            return false;
        }
    }

    private static String getSecret(String name) {
        try {
            String encoded = securePrefs().getString(name, "");
            if (!encoded.startsWith(ENC_PREFIX)) return "";
            byte[] packed = Base64.decode(encoded.substring(ENC_PREFIX.length()), Base64.NO_WRAP);
            if (packed.length <= 12) return "";
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, packed, 0, 12));
            cipher.updateAAD(("iosgram.wrapped.worker." + name).getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(packed, 12, packed.length - 12), StandardCharsets.UTF_8).trim();
        } catch (Throwable e) {
            return "";
        }
    }
}