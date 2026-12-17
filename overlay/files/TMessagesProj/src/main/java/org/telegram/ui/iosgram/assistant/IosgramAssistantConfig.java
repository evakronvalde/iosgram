package org.telegram.ui.iosgram.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramWrappedSecrets;

import java.io.File;
import java.util.Locale;

/**
 * Configuration and isolated API-key vault for the local {@code iOSgram} assistant bot.
 *
 * <p>API keys live in {@code iosgram_assistant_secrets}, separate from {@code iosgram} and excluded
 * from {@code IosgramSettingsBackup}. Users can assign a different provider, model, or key from the
 * one used by Year in Review (Wrapped), or optionally fall back to keys saved there.
 */
public final class IosgramAssistantConfig {

    public static final String PREFS_NAME = "iosgram_assistant";
    public static final String PREFS_SECRETS = "iosgram_assistant_secrets";

    public static final String P_AUTO = "auto";
    public static final String P_GEMINI = "gemini";
    public static final String P_ZAI = "zai";
    public static final String P_OPENROUTER = "openrouter";
    public static final String P_GROQ = "groq";
    public static final String P_CLOUDFLARE = "cloudflare";
    public static final String P_CUSTOM = "custom";
    public static final String P_OFFLINE = "offline";

    public static final String[] ALL_PROVIDERS = {
        P_AUTO, P_GEMINI, P_ZAI, P_OPENROUTER, P_GROQ, P_CLOUDFLARE, P_CUSTOM, P_OFFLINE
    };

    public static final String[] GEMINI_MODELS = {
        "gemini-3.8-flash",
        "gemini-3.5-flash-lite",
        "gemini-3.6-flash",
        "gemini-3.1-flash-lite",
        "gemini-2.5-flash"
    };

    public static final String[] ZAI_MODELS = {
        "glm-4.7-flash",
        "glm-4.5-flash",
        "glm-4.5v"
    };

    public static final String[] OPENROUTER_MODELS = {
        "google/gemma-4-31b-it:free",
        "google/gemma-4-26b-a4b-it:free",
        "openrouter/free",
        "qwen/qwen2.5-vl-32b-instruct:free"
    };

    public static final String[] GROQ_MODELS = {
        "openai/gpt-oss-120b",
        "openai/gpt-oss-20b",
        "qwen/qwen3.8-27b",
        "meta-llama/llama-4-scout-17b-16e-instruct"
    };

    public static final String[] CLOUDFLARE_MODELS = {
        "@cf/google/gemma-4-26b-a4b-it",
        "@cf/zai-org/glm-4.7-flash",
        "@cf/openai/gpt-oss-120b"
    };

    private static final String K_PROVIDER = "provider";
    private static final String K_MODEL_PREFIX = "model_";
    private static final String K_CUSTOM_URL = "custom_url";
    private static final String K_CUSTOM_MODEL = "custom_model";
    private static final String K_REUSE_WRAPPED = "reuse_wrapped_keys";
    private static final String K_AUTO_FALLBACK = "auto_fallback";
    private static final String K_KEEP_CONTEXT = "keep_context";
    private static final String K_BANNER_GAP = "banner_compensate_gap";
    private static final String K_BANNER_REVERSE = "banner_publish_order_right_first";

    private static final String S_GEMINI = "key_gemini";
    private static final String S_ZAI = "key_zai";
    private static final String S_OPENROUTER = "key_openrouter";
    private static final String S_GROQ = "key_groq";
    private static final String S_CF_TOKEN = "key_cf_token";
    private static final String S_CF_ACCOUNT = "key_cf_account";
    private static final String S_CUSTOM = "key_custom";

    private IosgramAssistantConfig() {
    }

    public static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static SharedPreferences secrets() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_SECRETS, Context.MODE_PRIVATE);
    }

    public static String botName() {
        return IosgramConfig.APP_NAME;
    }

    public static String getProvider() {
        final String v = prefs().getString(K_PROVIDER, P_AUTO);
        if (v == null) return P_AUTO;
        for (String p : ALL_PROVIDERS) {
            if (p.equals(v)) return v;
        }
        return P_AUTO;
    }

    public static void setProvider(String provider) {
        String clean = P_AUTO;
        if (provider != null) {
            for (String p : ALL_PROVIDERS) {
                if (p.equals(provider)) {
                    clean = provider;
                    break;
                }
            }
        }
        prefs().edit().putString(K_PROVIDER, clean).apply();
    }

    public static String[] presetModels(String provider) {
        if (P_GEMINI.equals(provider)) return GEMINI_MODELS;
        if (P_ZAI.equals(provider)) return ZAI_MODELS;
        if (P_OPENROUTER.equals(provider)) return OPENROUTER_MODELS;
        if (P_GROQ.equals(provider)) return GROQ_MODELS;
        if (P_CLOUDFLARE.equals(provider)) return CLOUDFLARE_MODELS;
        return new String[0];
    }

    public static String defaultModel(String provider) {
        final String[] list = presetModels(provider);
        if (list.length > 0) return list[0];
        if (P_CUSTOM.equals(provider)) {
            final String m = getCustomModel();
            return m.isEmpty() ? "gpt-4o-mini" : m;
        }
        return "";
    }

    public static String getModel(String provider) {
        if (P_CUSTOM.equals(provider)) {
            return getCustomModel();
        }
        final String v = prefs().getString(K_MODEL_PREFIX + provider, "");
        if (v != null && !v.trim().isEmpty()) {
            return v.trim();
        }
        return defaultModel(provider);
    }

    public static void setModel(String provider, String model) {
        if (TextUtils.isEmpty(provider)) return;
        final String clean = model != null ? model.trim() : "";
        if (P_CUSTOM.equals(provider)) {
            setCustomModel(clean);
            return;
        }
        prefs().edit().putString(K_MODEL_PREFIX + provider, clean).apply();
    }

    public static String getCustomUrl() {
        final String v = prefs().getString(K_CUSTOM_URL, "");
        return v != null ? v.trim() : "";
    }

    public static void setCustomUrl(String url) {
        prefs().edit().putString(K_CUSTOM_URL, url != null ? url.trim() : "").apply();
    }

    public static String getCustomModel() {
        final String v = prefs().getString(K_CUSTOM_MODEL, "");
        return v != null ? v.trim() : "";
    }

    public static void setCustomModel(String model) {
        prefs().edit().putString(K_CUSTOM_MODEL, model != null ? model.trim() : "").apply();
    }

    public static boolean reuseWrappedKeys() {
        return prefs().getBoolean(K_REUSE_WRAPPED, true);
    }

    public static void setReuseWrappedKeys(boolean v) {
        prefs().edit().putBoolean(K_REUSE_WRAPPED, v).apply();
    }

    public static boolean autoFallback() {
        return prefs().getBoolean(K_AUTO_FALLBACK, true);
    }

    public static void setAutoFallback(boolean v) {
        prefs().edit().putBoolean(K_AUTO_FALLBACK, v).apply();
    }

    public static boolean keepContext() {
        return prefs().getBoolean(K_KEEP_CONTEXT, true);
    }

    public static void setKeepContext(boolean v) {
        prefs().edit().putBoolean(K_KEEP_CONTEXT, v).apply();
    }

    public static boolean bannerCompensateGap() {
        return prefs().getBoolean(K_BANNER_GAP, true);
    }

    public static void setBannerCompensateGap(boolean v) {
        prefs().edit().putBoolean(K_BANNER_GAP, v).apply();
    }

    public static boolean bannerRightFirst() {
        return prefs().getBoolean(K_BANNER_REVERSE, true);
    }

    public static void setBannerRightFirst(boolean v) {
        prefs().edit().putBoolean(K_BANNER_REVERSE, v).apply();
    }

    // ---- Isolated key vault ----

    private static String secretKeyName(String provider) {
        if (P_GEMINI.equals(provider)) return S_GEMINI;
        if (P_ZAI.equals(provider)) return S_ZAI;
        if (P_OPENROUTER.equals(provider)) return S_OPENROUTER;
        if (P_GROQ.equals(provider)) return S_GROQ;
        if (P_CLOUDFLARE.equals(provider)) return S_CF_TOKEN;
        if (P_CUSTOM.equals(provider)) return S_CUSTOM;
        return null;
    }

    public static String getOwnKey(String provider) {
        final String k = secretKeyName(provider);
        if (k == null) return "";
        final String v = secrets().getString(k, "");
        return v != null ? v.trim() : "";
    }

    public static void setOwnKey(String provider, String value) {
        final String k = secretKeyName(provider);
        if (k == null) return;
        final String clean = value != null ? value.trim() : "";
        secrets().edit().putString(k, clean).apply();
    }

    public static String getOwnCloudflareAccount() {
        final String v = secrets().getString(S_CF_ACCOUNT, "");
        return v != null ? v.trim() : "";
    }

    public static void setOwnCloudflareAccount(String value) {
        secrets().edit().putString(S_CF_ACCOUNT, value != null ? value.trim() : "").apply();
    }

    public static String getEffectiveKey(String provider) {
        final String own = getOwnKey(provider);
        if (!own.isEmpty()) return own;
        if (!reuseWrappedKeys()) return "";
        if (P_GEMINI.equals(provider)) return IosgramWrappedSecrets.getGeminiKey();
        if (P_ZAI.equals(provider)) return IosgramWrappedSecrets.getZaiKey();
        if (P_OPENROUTER.equals(provider)) return IosgramWrappedSecrets.getOpenRouterKey();
        if (P_GROQ.equals(provider)) return IosgramWrappedSecrets.getGroqKey();
        if (P_CLOUDFLARE.equals(provider)) return IosgramWrappedSecrets.getCloudflareToken();
        return "";
    }

    public static String getEffectiveCloudflareAccount() {
        final String own = getOwnCloudflareAccount();
        if (!own.isEmpty()) return own;
        return reuseWrappedKeys() ? IosgramWrappedSecrets.getCloudflareAccountId() : "";
    }

    public static boolean isUsingWrappedKey(String provider) {
        return getOwnKey(provider).isEmpty() && !getEffectiveKey(provider).isEmpty();
    }

    public static boolean isProviderReady(String provider) {
        if (P_OFFLINE.equals(provider)) return true;
        if (P_AUTO.equals(provider)) {
            return resolveAutoProvider() != null;
        }
        if (P_CLOUDFLARE.equals(provider)) {
            return !getEffectiveKey(P_CLOUDFLARE).isEmpty() && !getEffectiveCloudflareAccount().isEmpty();
        }
        if (P_CUSTOM.equals(provider)) {
            final String u = getCustomUrl();
            return (u.startsWith("https://") || u.startsWith("http://")) && !getEffectiveKey(P_CUSTOM).isEmpty();
        }
        return !getEffectiveKey(provider).isEmpty();
    }

    public static String resolveAutoProvider() {
        final String[] order = {P_GEMINI, P_ZAI, P_OPENROUTER, P_GROQ, P_CLOUDFLARE, P_CUSTOM};
        // Prefer providers that have a dedicated assistant key first
        for (String p : order) {
            if (!getOwnKey(p).isEmpty() && isProviderReady(p)) return p;
        }
        for (String p : order) {
            if (isProviderReady(p)) return p;
        }
        return null;
    }

    public static boolean hasAnyAiConfigured() {
        if (P_OFFLINE.equals(getProvider())) return false;
        return resolveAutoProvider() != null;
    }

    public static String providerTitle(String provider) {
        if (P_AUTO.equals(provider)) return IosgramConfig.t("Автовыбор", "Auto");
        if (P_GEMINI.equals(provider)) return "Google Gemini";
        if (P_ZAI.equals(provider)) return "Z.AI GLM";
        if (P_OPENROUTER.equals(provider)) return "OpenRouter";
        if (P_GROQ.equals(provider)) return "Groq";
        if (P_CLOUDFLARE.equals(provider)) return "Cloudflare AI";
        if (P_CUSTOM.equals(provider)) return IosgramConfig.t("Свой API", "Custom API");
        if (P_OFFLINE.equals(provider)) return IosgramConfig.t("Только офлайн", "Offline only");
        return provider == null ? "" : provider;
    }

    public static String shortModelLabel() {
        final String p = getProvider();
        if (P_OFFLINE.equals(p)) return IosgramConfig.t("офлайн", "offline");
        final String resolved = P_AUTO.equals(p) ? resolveAutoProvider() : p;
        if (resolved == null || !isProviderReady(resolved)) {
            return IosgramConfig.t("без ИИ-ключа", "no AI key");
        }
        final String m = getModel(resolved);
        if (m.isEmpty()) return providerTitle(resolved);
        final int slash = m.lastIndexOf('/');
        String clean = slash >= 0 ? m.substring(slash + 1) : m;
        if (clean.endsWith(":free")) clean = clean.substring(0, clean.length() - 5);
        return clean;
    }

    public static String headerSubtitle() {
        return IosgramConfig.t("ассистент, ", "assistant, ") + shortModelLabel();
    }

    public static String maskKey(String key) {
        if (TextUtils.isEmpty(key)) return "";
        if (key.length() <= 8) return "****";
        return key.substring(0, 4) + "****" + key.substring(key.length() - 4);
    }

    public static boolean supportsVision(String provider, String model) {
        if (P_GEMINI.equals(provider)) return true;
        final String m = model != null ? model.toLowerCase(Locale.US) : "";
        if (P_ZAI.equals(provider)) return m.contains("v");
        if (P_OPENROUTER.equals(provider)) {
            return m.contains("gemma-3") || m.contains("gemma-4") || m.contains("vl")
                || m.contains("vision") || m.contains("gemini") || m.contains("gpt-4")
                || m.contains("claude") || m.contains("free");
        }
        if (P_GROQ.equals(provider)) return m.contains("llama-4") || m.contains("vision");
        if (P_CUSTOM.equals(provider)) return true;
        return false;
    }

    /**
     * External app-private directory for assistant media outputs so generated files are accepted
     * by {@code MediaController.saveFile}, {@code SendMessagesHelper}, and {@code StoryRecorder}
     * without triggering {@code AndroidUtilities.isInternalUri}.
     */
    public static File mediaDir() {
        File dir = null;
        try {
            dir = ApplicationLoader.applicationContext.getExternalFilesDir("iosgram_assistant");
        } catch (Throwable ignore) {
        }
        if (dir == null) {
            dir = new File(FileLoader.checkDirectory(FileLoader.MEDIA_DIR_CACHE), "iosgram_assistant");
        }
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static long mediaDirSizeBytes() {
        final File dir = mediaDir();
        if (!dir.exists()) return 0L;
        long total = 0L;
        final File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f != null && f.isFile()) total += f.length();
            }
        }
        return total;
    }

    public static int clearMediaDir() {
        final File dir = mediaDir();
        int removed = 0;
        if (!dir.exists()) return 0;
        final File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f != null && f.isFile() && f.delete()) {
                    removed++;
                }
            }
        }
        return removed;
    }

    public static String formatBytes(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
