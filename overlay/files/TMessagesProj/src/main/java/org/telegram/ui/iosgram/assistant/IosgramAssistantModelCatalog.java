package org.telegram.ui.iosgram.assistant;

import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramHttp;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Dynamic remote model-list fetcher with 24-hour local caching and fallback to the bundled presets
 * in {@link IosgramAssistantConfig}.
 */
public final class IosgramAssistantModelCatalog {

    private static final String K_MODELS_PREFIX = "cached_models_";
    private static final String K_TS_PREFIX = "cached_models_ts_";
    private static final long CACHE_TTL_MS = 24L * 3600L * 1000L;
    private static final int MAX_MODELS = 40;
    private static final int MAX_RESP_BYTES = 1024 * 1024;

    private IosgramAssistantModelCatalog() {
    }

    public static final class FetchResult {
        public final boolean ok;
        public final List<String> models;
        public final String error;

        private FetchResult(boolean ok, List<String> models, String error) {
            this.ok = ok;
            this.models = models == null ? Collections.emptyList() : models;
            this.error = error == null ? "" : error;
        }

        static FetchResult ok(List<String> models) {
            return new FetchResult(true, models, "");
        }

        static FetchResult fail(String error) {
            return new FetchResult(false, Collections.emptyList(), error);
        }
    }

    public static boolean supportsRemoteFetch(String provider) {
        return IosgramAssistantConfig.P_GEMINI.equals(provider)
            || IosgramAssistantConfig.P_OPENROUTER.equals(provider)
            || IosgramAssistantConfig.P_GROQ.equals(provider)
            || IosgramAssistantConfig.P_ZAI.equals(provider)
            || IosgramAssistantConfig.P_CUSTOM.equals(provider);
    }

    /** Returns bundled preset models followed by any fresh cached remote models (deduplicated). */
    public static String[] getModelsForUi(String provider) {
        final LinkedHashSet<String> merged = new LinkedHashSet<>();
        for (String p : IosgramAssistantConfig.presetModels(provider)) {
            if (!TextUtils.isEmpty(p)) merged.add(p.trim());
        }
        final List<String> cached = getCachedModels(provider);
        for (String c : cached) {
            if (!TextUtils.isEmpty(c)) merged.add(c.trim());
            if (merged.size() >= MAX_MODELS) break;
        }
        return merged.toArray(new String[0]);
    }

    public static List<String> getCachedModels(String provider) {
        if (TextUtils.isEmpty(provider)) return Collections.emptyList();
        final SharedPreferences p = IosgramAssistantConfig.prefs();
        final long ts = p.getLong(K_TS_PREFIX + provider, 0L);
        if (ts <= 0L || (System.currentTimeMillis() - ts) > CACHE_TTL_MS * 7L) {
            return Collections.emptyList();
        }
        final String raw = p.getString(K_MODELS_PREFIX + provider, "");
        if (TextUtils.isEmpty(raw)) return Collections.emptyList();
        final ArrayList<String> out = new ArrayList<>();
        try {
            final JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length() && out.size() < MAX_MODELS; i++) {
                final String s = arr.optString(i, "").trim();
                if (!s.isEmpty() && !"null".equals(s)) out.add(s);
            }
        } catch (Throwable ignore) {
        }
        return out;
    }

    public static int getCachedCount(String provider) {
        return getCachedModels(provider).size();
    }

    public static boolean isCacheFresh(String provider) {
        final long ts = IosgramAssistantConfig.prefs().getLong(K_TS_PREFIX + provider, 0L);
        return ts > 0L && (System.currentTimeMillis() - ts) <= CACHE_TTL_MS;
    }

    private static void saveCachedModels(String provider, List<String> models) {
        final JSONArray arr = new JSONArray();
        for (String m : models) {
            arr.put(m);
            if (arr.length() >= MAX_MODELS) break;
        }
        IosgramAssistantConfig.prefs().edit()
            .putString(K_MODELS_PREFIX + provider, arr.toString())
            .putLong(K_TS_PREFIX + provider, System.currentTimeMillis())
            .apply();
    }

    public static void fetchModelsAsync(String provider, AtomicBoolean cancelFlag, Utilities.Callback<FetchResult> cb) {
        IosgramAssistantLlm.LLM_POOL.execute(() -> {
            final FetchResult res = fetchModelsBlocking(provider, cancelFlag);
            AndroidUtilities.runOnUIThread(() -> {
                if (cb != null) cb.run(res);
            });
        });
    }

    private static FetchResult fetchModelsBlocking(String provider, AtomicBoolean cancelFlag) {
        if (!supportsRemoteFetch(provider)) {
            return FetchResult.fail(IosgramConfig.t(
                "Для этого провайдера автозагрузка списка моделей не поддерживается — используй пресеты или введи ID вручную.",
                "Remote model listing is not supported for this provider — pick a preset or enter a model ID manually."
            ));
        }
        final String key = IosgramAssistantConfig.getEffectiveKey(provider);
        final String url;
        final Map<String, String> headers = new HashMap<>();
        if (IosgramAssistantConfig.P_GEMINI.equals(provider)) {
            if (TextUtils.isEmpty(key)) {
                return FetchResult.fail(IosgramConfig.t("Сначала укажи API-ключ Gemini.", "Set a Gemini API key first."));
            }
            url = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100";
            headers.put("x-goog-api-key", key);
        } else if (IosgramAssistantConfig.P_OPENROUTER.equals(provider)) {
            url = "https://openrouter.ai/api/v1/models";
            if (!TextUtils.isEmpty(key)) headers.put("Authorization", "Bearer " + key);
            headers.put("HTTP-Referer", "https://github.com/evakronvalde/iosgram");
            headers.put("X-Title", "iOSgram");
        } else if (IosgramAssistantConfig.P_GROQ.equals(provider)) {
            if (TextUtils.isEmpty(key)) {
                return FetchResult.fail(IosgramConfig.t("Сначала укажи API-ключ Groq.", "Set a Groq API key first."));
            }
            url = "https://api.groq.com/openai/v1/models";
            headers.put("Authorization", "Bearer " + key);
        } else if (IosgramAssistantConfig.P_ZAI.equals(provider)) {
            if (TextUtils.isEmpty(key)) {
                return FetchResult.fail(IosgramConfig.t("Сначала укажи API-ключ Z.AI.", "Set a Z.AI API key first."));
            }
            url = "https://api.z.ai/api/paas/v4/models";
            headers.put("Authorization", "Bearer " + key);
        } else {
            final String rawBase = IosgramAssistantConfig.getCustomUrl().replaceAll("/+$", "");
            if (!IosgramAssistantConfig.isAllowedCustomUrl(rawBase)) {
                return FetchResult.fail(IosgramConfig.t(
                    "Укажи корректный Base URL (https:// или локальный http://).",
                    "Set a valid Base URL (https:// or local http://)."
                ));
            }
            final String base = rawBase.endsWith("/chat/completions")
                ? rawBase.substring(0, rawBase.length() - "/chat/completions".length())
                : rawBase;
            url = base + "/models";
            if (!TextUtils.isEmpty(key)) headers.put("Authorization", "Bearer " + key);
        }

        HttpURLConnection conn = null;
        try {
            conn = IosgramHttp.open(url, 12_000, 20_000);
            IosgramAssistantLlm.trackConnPublic(cancelFlag, conn);
            if (cancelFlag != null && cancelFlag.get()) {
                return FetchResult.fail(IosgramConfig.t("Отменено.", "Cancelled."));
            }
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "iOSgram/" + IosgramConfig.STAGE + " (Android)");
            for (Map.Entry<String, String> e : headers.entrySet()) {
                conn.setRequestProperty(e.getKey(), e.getValue());
            }
            final int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return FetchResult.fail(IosgramConfig.t(
                    "Не удалось загрузить модели (HTTP " + code + ").",
                    "Failed to fetch models (HTTP " + code + ")."
                ));
            }
            final String body;
            try (InputStream is = new BufferedInputStream(conn.getInputStream())) {
                final ByteArrayOutputStream baos = new ByteArrayOutputStream();
                final byte[] buf = new byte[8192];
                int n;
                while ((n = is.read(buf)) > 0) {
                    if (cancelFlag != null && cancelFlag.get()) {
                        return FetchResult.fail(IosgramConfig.t("Отменено.", "Cancelled."));
                    }
                    baos.write(buf, 0, n);
                    if (baos.size() >= MAX_RESP_BYTES) break;
                }
                body = baos.toString("UTF-8");
            }
            final List<String> parsed = parseModelIds(provider, body);
            if (parsed.isEmpty()) {
                return FetchResult.fail(IosgramConfig.t(
                    "Провайдер вернул пустой список моделей.",
                    "Provider returned an empty model list."
                ));
            }
            saveCachedModels(provider, parsed);
            return FetchResult.ok(parsed);
        } catch (Throwable e) {
            if (cancelFlag != null && cancelFlag.get()) {
                return FetchResult.fail(IosgramConfig.t("Отменено.", "Cancelled."));
            }
            final String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return FetchResult.fail(IosgramAssistantLlm.redactSecrets(msg));
        } finally {
            IosgramAssistantLlm.untrackConnPublic(cancelFlag, conn);
            if (conn != null) conn.disconnect();
        }
    }

    static List<String> parseModelIds(String provider, String json) {
        final LinkedHashSet<String> free = new LinkedHashSet<>();
        final LinkedHashSet<String> other = new LinkedHashSet<>();
        try {
            final JSONObject root = new JSONObject(json);
            if (IosgramAssistantConfig.P_GEMINI.equals(provider)) {
                final JSONArray arr = root.optJSONArray("models");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        final JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        final JSONArray methods = o.optJSONArray("supportedGenerationMethods");
                        boolean canGen = false;
                        if (methods != null) {
                            for (int j = 0; j < methods.length(); j++) {
                                if ("generateContent".equals(methods.optString(j))) {
                                    canGen = true;
                                    break;
                                }
                            }
                        }
                        if (!canGen) continue;
                        String id = o.optString("name", "").trim();
                        if (id.startsWith("models/")) id = id.substring(7);
                        final String low = id.toLowerCase(Locale.US);
                        if (id.isEmpty() || low.contains("embedding") || low.contains("aqa") || low.contains("tts")) continue;
                        other.add(id);
                    }
                }
            } else {
                final JSONArray arr = root.optJSONArray("data");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        final JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        final String id = o.optString("id", "").trim();
                        if (id.isEmpty() || "null".equals(id)) continue;
                        final String low = id.toLowerCase(Locale.US);
                        if (low.contains("whisper") || low.contains("embedding") || low.contains("tts")
                            || low.contains("moderation") || low.contains("guard") || low.contains("playai")) {
                            continue;
                        }
                        if (low.endsWith(":free") || low.endsWith("-flash") || low.contains("-flash-")) {
                            free.add(id);
                        } else {
                            other.add(id);
                        }
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        final ArrayList<String> out = new ArrayList<>();
        final ArrayList<String> freeList = new ArrayList<>(free);
        final ArrayList<String> otherList = new ArrayList<>(other);
        if (IosgramAssistantConfig.P_GEMINI.equals(provider)) {
            Collections.sort(otherList, Collections.reverseOrder());
        } else {
            Collections.sort(freeList);
            Collections.sort(otherList);
        }
        for (String s : freeList) {
            out.add(s);
            if (out.size() >= MAX_MODELS) return out;
        }
        for (String s : otherList) {
            out.add(s);
            if (out.size() >= MAX_MODELS) return out;
        }
        return out;
    }
}
