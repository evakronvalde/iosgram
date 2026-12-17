package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.ApplicationLoader;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Isolated local storage for optional free-tier API keys, per-provider cooldowns/quotas,
 * and Wrapped v3 privacy settings.
 *
 * <p>Stored in {@code iosgram_wrapped_secrets}, intentionally EXCLUDED from
 * {@link IosgramSettingsBackup} so user API keys are never exported into backup files.
 */
public final class IosgramWrappedSecrets {

    public static final String PREFS_NAME = "iosgram_wrapped_secrets";

    private static final String K_GEMINI = "key_gemini";
    private static final String K_ZAI = "key_zai";
    private static final String K_OPENROUTER = "key_openrouter";
    private static final String K_CF_TOKEN = "key_cf_token";
    private static final String K_CF_ACCOUNT = "key_cf_account";
    private static final String K_GROQ = "key_groq";
    private static final String K_SERPAPI = "key_serpapi";
    private static final String K_FLICKR = "key_flickr";
    private static final String K_TAVILY = "key_tavily";
    private static final String K_UNSPLASH = "key_unsplash";

    private static final String K_INCLUDE_PHRASES = "priv_include_phrases";
    private static final String K_INCLUDE_CHANNELS = "priv_include_channels";
    private static final String K_INCLUDE_CHAT_SAMPLES = "priv_include_chat_samples";
    private static final String K_INCLUDE_OWN_CHANNEL = "priv_include_own_channel";
    private static final String K_GENDER_OVERRIDE = "pref_gender_override";
    private static final String K_AI_ENABLED = "priv_ai_enabled";
    private static final String K_EXCLUDED_PREFIX = "priv_excluded_u";

    private static final String K_QUOTA_DAY = "quota_day";
    private static final String K_QUOTA_COUNT = "quota_count";
    private static final String K_CF_NEURONS = "quota_cf_neurons";
    private static final String K_GEMINI_SEARCH = "quota_gemini_search";
    private static final String K_COOLDOWN_PREFIX = "cooldown_";
    private static final String K_FROZEN_PREFIX = "frozen402_";
    private static final String K_LAST_AI_DIAG = "last_ai_diag";
    private static final String K_LAST_IMG_DIAG = "last_img_diag";
    private static final String K_LAST_AI_MODEL = "last_ai_model";

    private IosgramWrappedSecrets() {
    }

    public static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    // ---- API Keys -----------------------------------------------------------------------------

    public static String getGeminiKey() { return readKey(K_GEMINI); }
    public static void setGeminiKey(String v) { writeKey(K_GEMINI, v); clearFrozen(IosgramWrappedCore.FreeTierGuard.P_GEMINI); }

    public static String getZaiKey() { return readKey(K_ZAI); }
    public static void setZaiKey(String v) { writeKey(K_ZAI, v); clearFrozen(IosgramWrappedCore.FreeTierGuard.P_ZAI); }

    public static String getOpenRouterKey() { return readKey(K_OPENROUTER); }
    public static void setOpenRouterKey(String v) { writeKey(K_OPENROUTER, v); clearFrozen(IosgramWrappedCore.FreeTierGuard.P_OPENROUTER); }

    public static String getCloudflareToken() { return readKey(K_CF_TOKEN); }
    public static void setCloudflareToken(String v) { writeKey(K_CF_TOKEN, v); clearFrozen(IosgramWrappedCore.FreeTierGuard.P_CLOUDFLARE); }

    public static String getCloudflareAccountId() { return readKey(K_CF_ACCOUNT); }
    public static void setCloudflareAccountId(String v) { writeKey(K_CF_ACCOUNT, v); }

    public static String getGroqKey() { return readKey(K_GROQ); }
    public static void setGroqKey(String v) { writeKey(K_GROQ, v); clearFrozen(IosgramWrappedCore.FreeTierGuard.P_GROQ); }

    /** @deprecated SerpApi requires SMS verification unavailable in RU; use Tavily / open sources. */
    @Deprecated
    public static String getSerpApiKey() { return readKey(K_SERPAPI); }
    /** @deprecated SerpApi requires SMS verification unavailable in RU. */
    @Deprecated
    public static void setSerpApiKey(String v) { writeKey(K_SERPAPI, v); }

    /** @deprecated Flickr no longer issues free API keys; use Openverse / Unsplash. */
    @Deprecated
    public static String getFlickrKey() { return readKey(K_FLICKR); }
    /** @deprecated Flickr no longer issues free API keys. */
    @Deprecated
    public static void setFlickrKey(String v) { writeKey(K_FLICKR, v); }

    public static String getTavilyKey() { return readKey(K_TAVILY); }
    public static void setTavilyKey(String v) { writeKey(K_TAVILY, v); }

    public static String getUnsplashKey() { return readKey(K_UNSPLASH); }
    public static void setUnsplashKey(String v) { writeKey(K_UNSPLASH, v); }

    public static boolean hasAnyLlmKey() {
        return !getGeminiKey().isEmpty()
            || !getZaiKey().isEmpty()
            || !getOpenRouterKey().isEmpty()
            || (!getCloudflareToken().isEmpty() && !getCloudflareAccountId().isEmpty())
            || !getGroqKey().isEmpty();
    }

    public static int configuredLlmCount() {
        int c = 0;
        if (!getGeminiKey().isEmpty()) c++;
        if (!getZaiKey().isEmpty()) c++;
        if (!getOpenRouterKey().isEmpty()) c++;
        if (!getCloudflareToken().isEmpty() && !getCloudflareAccountId().isEmpty()) c++;
        if (!getGroqKey().isEmpty()) c++;
        return c;
    }

    public static boolean isProviderConfigured(String providerId) {
        if (IosgramWrappedCore.FreeTierGuard.P_GEMINI.equals(providerId)) return !getGeminiKey().isEmpty();
        if (IosgramWrappedCore.FreeTierGuard.P_ZAI.equals(providerId)) return !getZaiKey().isEmpty();
        if (IosgramWrappedCore.FreeTierGuard.P_OPENROUTER.equals(providerId)) return !getOpenRouterKey().isEmpty();
        if (IosgramWrappedCore.FreeTierGuard.P_CLOUDFLARE.equals(providerId)) {
            return !getCloudflareToken().isEmpty() && !getCloudflareAccountId().isEmpty();
        }
        if (IosgramWrappedCore.FreeTierGuard.P_GROQ.equals(providerId)) return !getGroqKey().isEmpty();
        return false;
    }

    public static String maskKey(String key) {
        if (TextUtils.isEmpty(key)) return "";
        if (key.length() <= 8) return "••••";
        return key.substring(0, 4) + "••••" + key.substring(key.length() - 4);
    }

    private static String readKey(String k) {
        final String v = prefs().getString(k, "");
        return v != null ? v.trim() : "";
    }

    private static void writeKey(String k, String v) {
        final String clean = v != null ? v.trim() : "";
        prefs().edit().putString(k, clean).apply();
    }

    // ---- Privacy Toggles & Excluded Dialogs ---------------------------------------------------

    public static boolean isAiEnabled() {
        return prefs().getBoolean(K_AI_ENABLED, true);
    }

    public static void setAiEnabled(boolean v) {
        prefs().edit().putBoolean(K_AI_ENABLED, v).apply();
    }

    public static boolean includePhrases() {
        return prefs().getBoolean(K_INCLUDE_PHRASES, true);
    }

    public static void setIncludePhrases(boolean v) {
        prefs().edit().putBoolean(K_INCLUDE_PHRASES, v).apply();
    }

    public static boolean includeChannels() {
        return prefs().getBoolean(K_INCLUDE_CHANNELS, true);
    }

    public static void setIncludeChannels(boolean v) {
        prefs().edit().putBoolean(K_INCLUDE_CHANNELS, v).apply();
    }

    /** Deep personalization: send anonymized, secret-scrubbed chat snippets &amp; words to the LLM. */
    public static boolean includeChatSamples() {
        return prefs().getBoolean(K_INCLUDE_CHAT_SAMPLES, true);
    }

    public static void setIncludeChatSamples(boolean v) {
        prefs().edit().putBoolean(K_INCLUDE_CHAT_SAMPLES, v).apply();
    }

    /** Deep personalization: analyze user's own channel post content for topics &amp; narrative. */
    public static boolean includeOwnChannel() {
        return prefs().getBoolean(K_INCLUDE_OWN_CHANNEL, true);
    }

    public static void setIncludeOwnChannel(boolean v) {
        prefs().edit().putBoolean(K_INCLUDE_OWN_CHANNEL, v).apply();
    }

    /** Returns {@code "auto"}, {@code "f"}, {@code "m"}, or {@code "n"}. */
    public static String getGenderOverride() {
        final String v = prefs().getString(K_GENDER_OVERRIDE, "auto");
        if ("f".equals(v) || "m".equals(v) || "n".equals(v)) return v;
        return "auto";
    }

    public static void setGenderOverride(String v) {
        final String clean = ("f".equals(v) || "m".equals(v) || "n".equals(v)) ? v : "auto";
        prefs().edit().putString(K_GENDER_OVERRIDE, clean).apply();
    }

    public static Set<Long> getExcludedDialogs(int account) {
        final Set<String> raw = prefs().getStringSet(K_EXCLUDED_PREFIX + account, null);
        final Set<Long> out = new HashSet<>();
        if (raw != null) {
            for (String s : raw) {
                try { out.add(Long.parseLong(s)); } catch (NumberFormatException ignore) {}
            }
        }
        return out;
    }

    public static boolean isExcludedDialog(int account, long dialogId) {
        final Set<String> raw = prefs().getStringSet(K_EXCLUDED_PREFIX + account, null);
        return raw != null && raw.contains(String.valueOf(dialogId));
    }

    public static void setExcludedDialogs(int account, Set<Long> ids) {
        final Set<String> out = new HashSet<>();
        if (ids != null) {
            for (Long id : ids) if (id != null && id != 0L) out.add(String.valueOf(id));
        }
        prefs().edit().putStringSet(K_EXCLUDED_PREFIX + account, out).apply();
    }

    public static void clearAccountExclusions(int account) {
        prefs().edit().remove(K_EXCLUDED_PREFIX + account).apply();
    }

    // ---- Quotas, Cooldowns & 402 Freeze -------------------------------------------------------

    private static String todayUtc() {
        final SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        return f.format(new Date());
    }

    private static void rollDayIfNeeded() {
        final String today = todayUtc();
        final SharedPreferences p = prefs();
        if (!today.equals(p.getString(K_QUOTA_DAY, ""))) {
            p.edit()
                .putString(K_QUOTA_DAY, today)
                .putInt(K_QUOTA_COUNT, 0)
                .putInt(K_CF_NEURONS, 0)
                .putInt(K_GEMINI_SEARCH, 0)
                .apply();
        }
    }

    public static synchronized int getGeminiSearchUsed() {
        rollDayIfNeeded();
        return prefs().getInt(K_GEMINI_SEARCH, 0);
    }

    public static synchronized void incrementGeminiSearch() {
        rollDayIfNeeded();
        final SharedPreferences p = prefs();
        p.edit().putInt(K_GEMINI_SEARCH, p.getInt(K_GEMINI_SEARCH, 0) + 1).apply();
    }

    public static synchronized int getDailyRequestsUsed() {
        rollDayIfNeeded();
        return prefs().getInt(K_QUOTA_COUNT, 0);
    }

    public static synchronized void incrementDailyRequests() {
        rollDayIfNeeded();
        final SharedPreferences p = prefs();
        p.edit().putInt(K_QUOTA_COUNT, p.getInt(K_QUOTA_COUNT, 0) + 1).apply();
    }

    public static synchronized int getCloudflareNeuronsUsed() {
        rollDayIfNeeded();
        return prefs().getInt(K_CF_NEURONS, 0);
    }

    public static synchronized void addCloudflareNeurons(int neurons) {
        if (neurons <= 0) return;
        rollDayIfNeeded();
        final SharedPreferences p = prefs();
        p.edit().putInt(K_CF_NEURONS, p.getInt(K_CF_NEURONS, 0) + neurons).apply();
    }

    public static boolean isFrozen402(String providerId) {
        return prefs().getBoolean(K_FROZEN_PREFIX + providerId, false);
    }

    public static void markFrozen402(String providerId) {
        prefs().edit().putBoolean(K_FROZEN_PREFIX + providerId, true).apply();
    }

    public static void clearFrozen(String providerId) {
        prefs().edit().remove(K_FROZEN_PREFIX + providerId).apply();
    }

    public static long getCooldownRemainingMs(String providerId) {
        final long until = prefs().getLong(K_COOLDOWN_PREFIX + providerId, 0L);
        final long rem = until - System.currentTimeMillis();
        return rem > 0L ? rem : 0L;
    }

    public static void setCooldownMs(String providerId, long durationMs) {
        final long capped = Math.max(5_000L, Math.min(24L * 3600_000L, durationMs));
        prefs().edit().putLong(K_COOLDOWN_PREFIX + providerId, System.currentTimeMillis() + capped).apply();
    }

    public static void clearAllCooldowns() {
        final SharedPreferences.Editor e = prefs().edit();
        for (String p : new String[]{
            IosgramWrappedCore.FreeTierGuard.P_GEMINI,
            IosgramWrappedCore.FreeTierGuard.P_ZAI,
            IosgramWrappedCore.FreeTierGuard.P_OPENROUTER,
            IosgramWrappedCore.FreeTierGuard.P_CLOUDFLARE,
            IosgramWrappedCore.FreeTierGuard.P_GROQ
        }) {
            e.remove(K_COOLDOWN_PREFIX + p);
            e.remove(K_FROZEN_PREFIX + p);
        }
        e.remove(K_LAST_AI_DIAG);
        e.remove(K_LAST_IMG_DIAG);
        e.apply();
    }

    public static void setLastAiDiag(String diag) {
        final String clean = diag == null ? "" : (diag.length() > 480 ? diag.substring(0, 480) + "…" : diag);
        prefs().edit().putString(K_LAST_AI_DIAG, clean).apply();
    }

    public static String getLastAiDiag() {
        return prefs().getString(K_LAST_AI_DIAG, "");
    }

    public static void setLastAiModel(String model) {
        prefs().edit().putString(K_LAST_AI_MODEL, model == null ? "" : model).apply();
    }

    public static String getLastAiModel() {
        return prefs().getString(K_LAST_AI_MODEL, "");
    }

    public static void setLastImageDiag(String diag) {
        final String clean = diag == null ? "" : (diag.length() > 480 ? diag.substring(0, 480) + "…" : diag);
        prefs().edit().putString(K_LAST_IMG_DIAG, clean).apply();
    }

    public static String getLastImageDiag() {
        return prefs().getString(K_LAST_IMG_DIAG, "");
    }

    public static void clearAll() {
        prefs().edit().clear().apply();
    }
}
