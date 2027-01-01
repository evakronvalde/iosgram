package org.telegram.ui.iosgram.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramWrappedSecrets;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

/**
 * Configuration and isolated API-key vault for the local {@code iOSgram} assistant bot.
 *
 * <p>API keys live in {@code iosgram_assistant_secrets}, separate from {@code iosgram} and excluded
 * from {@code IosgramSettingsBackup}. Users can assign a different provider, model, or key from the
 * one used by Year in Review (Wrapped), or optionally fall back to or synchronize with keys there.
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

    public static final String TONE_CONCISE = "concise";
    public static final String TONE_DETAILED = "detailed";
    public static final String TONE_FRIENDLY = "friendly";

    public static final String[] ALL_PROVIDERS = {
        P_AUTO, P_GEMINI, P_ZAI, P_OPENROUTER, P_GROQ, P_CLOUDFLARE, P_CUSTOM, P_OFFLINE
    };

    public static final String[] GEMINI_MODELS = {
        "gemini-4-hydrogen",
        "gemini-3.8-flash",
        "gemini-3.5-flash-lite",
        "gemini-3.6-flash",
        "gemini-3.1-flash-lite"
    };

    public static final String[] ZAI_MODELS = {
        "glm-4.7-flash",
        "glm-4.5-flash",
        "glm-4.6v-flash",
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
    private static final String K_CONTEXT_BUDGET = "context_budget";
    private static final String K_CONTEXT_BREAK_PREFIX = "ctx_break_";
    private static final String K_TONE = "response_tone";
    private static final String K_STREAMING = "streaming_enabled";
    private static final String K_LOCAL_FIRST = "local_first_mode";
    private static final String K_MORNING_CARD = "morning_card_enabled";
    private static final String K_MORNING_DAY = "morning_card_day";
    private static final String K_SHOW_HEADER_BTN = "show_dialogs_header_btn";
    private static final String K_SHOW_IN_DIALOGS = "show_in_dialogs";
    private static final String K_DIALOG_PINNED = "dialog_pinned";
    private static final String K_DIALOG_UNREAD = "dialog_unread";
    private static final String K_INTRO_SHOWN = "intro_sheet_shown";
    private static final String K_BANNER_GAP = "banner_compensate_gap";
    private static final String K_BANNER_REVERSE = "banner_publish_order_right_first";
    private static final String K_COBALT_URL = "cobalt_api_url";
    private static final String K_CUSTOM_STYLES = "custom_ai_styles_json";
    private static final String K_TRACK_SCOPE = "track_edit_scope";
    private static final String K_AI_REQS = "ai_usage_requests";
    private static final String K_AI_CHARS = "ai_usage_chars";
    private static final String K_AI_TOK_IN = "ai_usage_tokens_in";
    private static final String K_AI_TOK_OUT = "ai_usage_tokens_out";
    private static final String K_AI_TOK_TOTAL = "ai_usage_tokens_total";
    private static final String K_PREV_THEME = "prev_theme_key";

    private static final String S_GEMINI = "key_gemini";
    private static final String S_ZAI = "key_zai";
    private static final String S_OPENROUTER = "key_openrouter";
    private static final String S_GROQ = "key_groq";
    private static final String S_CF_TOKEN = "key_cf_token";
    private static final String S_CF_ACCOUNT = "key_cf_account";
    private static final String S_CUSTOM = "key_custom";
    private static final String S_BOT_TOKEN = "key_widget_bot_token";

    private static final long MAX_MEDIA_DIR_BYTES = 300L * 1024L * 1024L;
    private static final long MAX_MEDIA_AGE_MS = 30L * 24L * 3600L * 1000L;

    public static final class CustomStyle {
        public final String id;
        public final String name;
        public final String instruction;

        public CustomStyle(String id, String name, String instruction) {
            this.id = id == null ? "" : id;
            this.name = name == null ? "" : name;
            this.instruction = instruction == null ? "" : instruction;
        }
    }

    private IosgramAssistantConfig() {
    }

    public static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static SharedPreferences secrets() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_SECRETS, Context.MODE_PRIVATE);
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
        if (P_CUSTOM.equals(provider)) return getCustomModel();
        final String v = prefs().getString(K_MODEL_PREFIX + provider, "");
        if (v != null && !v.trim().isEmpty()) return v.trim();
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

    public static String getCobaltUrl() {
        final String v = prefs().getString(K_COBALT_URL, "");
        final String clean = v != null ? v.trim() : "";
        return isAllowedCustomUrl(clean) ? clean : "";
    }

    public static void setCobaltUrl(String url) {
        String clean = url != null ? url.trim() : "";
        while (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);
        if (!clean.isEmpty() && !isAllowedCustomUrl(clean)) return;
        prefs().edit().putString(K_COBALT_URL, clean).apply();
    }

    public static String getWidgetBotToken() {
        return IosgramAssistantVault.read(secrets(), S_BOT_TOKEN);
    }

    public static void setWidgetBotToken(String token) {
        IosgramAssistantVault.write(secrets(), S_BOT_TOKEN, token);
    }

    public static boolean reuseWrappedKeys() { return prefs().getBoolean(K_REUSE_WRAPPED, true); }
    public static void setReuseWrappedKeys(boolean v) { prefs().edit().putBoolean(K_REUSE_WRAPPED, v).apply(); }

    public static boolean autoFallback() { return prefs().getBoolean(K_AUTO_FALLBACK, true); }
    public static void setAutoFallback(boolean v) { prefs().edit().putBoolean(K_AUTO_FALLBACK, v).apply(); }

    public static boolean keepContext() { return prefs().getBoolean(K_KEEP_CONTEXT, true) && contextBudget() > 0; }
    public static void setKeepContext(boolean v) { prefs().edit().putBoolean(K_KEEP_CONTEXT, v).apply(); }

    public static int contextBudget() {
        return Math.max(0, Math.min(20, prefs().getInt(K_CONTEXT_BUDGET, 6)));
    }

    public static void setContextBudget(int turns) {
        final int safe = Math.max(0, Math.min(20, turns));
        prefs().edit().putInt(K_CONTEXT_BUDGET, safe).putBoolean(K_KEEP_CONTEXT, safe > 0).apply();
    }

    public static long getContextBreakId(int account) {
        return prefs().getLong(K_CONTEXT_BREAK_PREFIX + account, 0L);
    }

    public static void setContextBreakId(int account, long msgId) {
        prefs().edit().putLong(K_CONTEXT_BREAK_PREFIX + account, Math.max(0L, msgId)).apply();
    }

    public static String responseTone() {
        final String t = prefs().getString(K_TONE, TONE_CONCISE);
        if (TONE_DETAILED.equals(t) || TONE_FRIENDLY.equals(t)) return t;
        return TONE_CONCISE;
    }

    public static void setResponseTone(String tone) {
        final String safe = (TONE_DETAILED.equals(tone) || TONE_FRIENDLY.equals(tone)) ? tone : TONE_CONCISE;
        prefs().edit().putString(K_TONE, safe).apply();
    }

    public static String toneTitle(String tone) {
        if (TONE_DETAILED.equals(tone)) return IosgramConfig.t("Подробно", "Detailed");
        if (TONE_FRIENDLY.equals(tone)) return IosgramConfig.t("Дружелюбно", "Friendly");
        return IosgramConfig.t("Кратко", "Concise");
    }

    public static boolean streamingEnabled() { return prefs().getBoolean(K_STREAMING, true); }
    public static void setStreamingEnabled(boolean v) { prefs().edit().putBoolean(K_STREAMING, v).apply(); }

    public static boolean localFirstMode() { return prefs().getBoolean(K_LOCAL_FIRST, true); }
    public static void setLocalFirstMode(boolean v) { prefs().edit().putBoolean(K_LOCAL_FIRST, v).apply(); }

    public static boolean morningCardEnabled() { return prefs().getBoolean(K_MORNING_CARD, false); }
    public static void setMorningCardEnabled(boolean v) { prefs().edit().putBoolean(K_MORNING_CARD, v).apply(); }

    public static String lastMorningCardDay() { return prefs().getString(K_MORNING_DAY, ""); }
    public static void setLastMorningCardDay(String day) { prefs().edit().putString(K_MORNING_DAY, day == null ? "" : day).apply(); }

    public static boolean showInDialogsHeader() { return prefs().getBoolean(K_SHOW_HEADER_BTN, false); }
    public static void setShowInDialogsHeader(boolean v) { prefs().edit().putBoolean(K_SHOW_HEADER_BTN, v).apply(); }

    public static boolean showInDialogs() { return prefs().getBoolean(K_SHOW_IN_DIALOGS, true); }
    public static void setShowInDialogs(boolean v) { prefs().edit().putBoolean(K_SHOW_IN_DIALOGS, v).apply(); }

    public static boolean isDialogPinned() { return prefs().getBoolean(K_DIALOG_PINNED, true); }
    public static void setDialogPinned(boolean v) { prefs().edit().putBoolean(K_DIALOG_PINNED, v).apply(); }

    public static boolean isDialogUnread() { return prefs().getBoolean(K_DIALOG_UNREAD, true); }
    public static void setDialogUnread(boolean v) { prefs().edit().putBoolean(K_DIALOG_UNREAD, v).apply(); }

    public static boolean isIntroShown() { return prefs().getBoolean(K_INTRO_SHOWN, false); }
    public static void setIntroShown(boolean v) { prefs().edit().putBoolean(K_INTRO_SHOWN, v).apply(); }

    public static String botName() {
        return IosgramConfig.t("iOSgram Ассистент", "iOSgram Assistant");
    }

    public static String botDescription() {
        return IosgramConfig.t(
            "Личный встроенный помощник iOSgram — работает прямо здесь, полностью локально.\n\n"
                + "Темы (.attheme), шрифты и редактирование любой строки интерфейса (/lang, /theme).\n"
                + "Фото, баннеры историй 3x1, стикеры, аватары, треки, видео, голосовые и HTML-виджеты.\n"
                + "Пересылай сообщения из любых чатов. ИИ-модель можно подключить в /settings.",
            "Built-in personal helper for iOSgram — works right here, completely locally.\n\n"
                + "Themes (.attheme), fonts, and editing any interface string (/lang, /theme).\n"
                + "Photos, 3x1 story banners, stickers, avatars, tracks, video, voice, and HTML widgets.\n"
                + "Forward messages from any chat. Optional AI models can be set up in /settings."
        );
    }

    public static boolean bannerCompensateGap() { return prefs().getBoolean(K_BANNER_GAP, true); }
    public static void setBannerCompensateGap(boolean v) { prefs().edit().putBoolean(K_BANNER_GAP, v).apply(); }

    public static boolean bannerRightFirst() { return prefs().getBoolean(K_BANNER_REVERSE, true); }
    public static void setBannerRightFirst(boolean v) { prefs().edit().putBoolean(K_BANNER_REVERSE, v).apply(); }

    public static String trackEditScope() {
        final String s = prefs().getString(K_TRACK_SCOPE, "both");
        if ("title".equals(s) || "artist".equals(s)) return s;
        return "both";
    }

    public static void setTrackEditScope(String scope) {
        final String safe = ("title".equals(scope) || "artist".equals(scope)) ? scope : "both";
        prefs().edit().putString(K_TRACK_SCOPE, safe).apply();
    }

    public static String getPrevThemeKey() { return prefs().getString(K_PREV_THEME, ""); }
    public static void setPrevThemeKey(String key) { prefs().edit().putString(K_PREV_THEME, key == null ? "" : key).apply(); }

    public static void recordAiUsage(int chars) {
        recordAiUsage(chars, 0, 0, 0);
    }

    public static void recordAiUsage(int chars, int promptTokens, int completionTokens, int totalTokens) {
        final SharedPreferences p = prefs();
        final int addIn = Math.max(0, promptTokens);
        final int addOut = Math.max(0, completionTokens);
        final int addTot = totalTokens > 0 ? totalTokens : (addIn + addOut);
        final SharedPreferences.Editor e = p.edit()
            .putInt(K_AI_REQS, p.getInt(K_AI_REQS, 0) + 1)
            .putLong(K_AI_CHARS, p.getLong(K_AI_CHARS, 0L) + Math.max(0, chars));
        if (addIn > 0) e.putLong(K_AI_TOK_IN, p.getLong(K_AI_TOK_IN, 0L) + addIn);
        if (addOut > 0) e.putLong(K_AI_TOK_OUT, p.getLong(K_AI_TOK_OUT, 0L) + addOut);
        if (addTot > 0) e.putLong(K_AI_TOK_TOTAL, p.getLong(K_AI_TOK_TOTAL, 0L) + addTot);
        e.apply();
    }

    public static int getAiRequestCount() { return prefs().getInt(K_AI_REQS, 0); }
    public static long getAiCharCount() { return prefs().getLong(K_AI_CHARS, 0L); }
    public static long getAiPromptTokens() { return prefs().getLong(K_AI_TOK_IN, 0L); }
    public static long getAiCompletionTokens() { return prefs().getLong(K_AI_TOK_OUT, 0L); }
    public static long getAiTotalTokens() { return prefs().getLong(K_AI_TOK_TOTAL, 0L); }

    public static String formatAiUsageCompact() {
        final int reqs = getAiRequestCount();
        final long tot = getAiTotalTokens();
        if (tot > 0L) {
            return reqs + IosgramConfig.t(" запр., ", " req, ") + tot + IosgramConfig.t(" ток.", " tok");
        }
        return reqs + IosgramConfig.t(" запр., ", " req, ") + getAiCharCount() + IosgramConfig.t(" симв.", " chars");
    }

    public static void resetAiUsage() {
        prefs().edit()
            .putInt(K_AI_REQS, 0)
            .putLong(K_AI_CHARS, 0L)
            .putLong(K_AI_TOK_IN, 0L)
            .putLong(K_AI_TOK_OUT, 0L)
            .putLong(K_AI_TOK_TOTAL, 0L)
            .apply();
    }

    // ---- Custom AI text styles ----

    public static ArrayList<CustomStyle> getCustomStyles() {
        final ArrayList<CustomStyle> out = new ArrayList<>();
        final String raw = prefs().getString(K_CUSTOM_STYLES, "");
        if (!TextUtils.isEmpty(raw)) {
            try {
                final JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    final JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    final String name = o.optString("n", "").trim();
                    final String instr = o.optString("i", "").trim();
                    if (!name.isEmpty() && !instr.isEmpty()) {
                        out.add(new CustomStyle(o.optString("id", "s" + i), name, instr));
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        if (out.isEmpty()) {
            out.add(new CustomStyle("fix", IosgramConfig.t("Без ошибок", "Fix grammar"),
                IosgramConfig.t("Исправь только орфографию и пунктуацию, не меняя тон и смысл.", "Fix only grammar and punctuation without changing tone or meaning.")));
            out.add(new CustomStyle("short", IosgramConfig.t("Короче", "Shorter"),
                IosgramConfig.t("Сократи текст примерно вдвое, сохранив главную мысль.", "Shorten the text by about half while keeping the main point.")));
            out.add(new CustomStyle("biz", IosgramConfig.t("Деловой", "Formal"),
                IosgramConfig.t("Перепиши в вежливом и чётком деловом стиле.", "Rewrite in a polite, clear, professional tone.")));
            out.add(new CustomStyle("warm", IosgramConfig.t("Дружелюбный", "Friendly"),
                IosgramConfig.t("Сделай текст теплее, живее и дружелюбнее, без лишнего пафоса.", "Make the text warmer, lighter, and friendlier.")));
            out.add(new CustomStyle("post", IosgramConfig.t("Для канала", "Channel post"),
                IosgramConfig.t("Оформи как аккуратный пост для Telegram-канала с цепляющим началом и Markdown.", "Format as a crisp Telegram channel post with a strong hook and Markdown.")));
        }
        return out;
    }

    public static void addCustomStyle(String name, String instruction) {
        if (TextUtils.isEmpty(name) || TextUtils.isEmpty(instruction)) return;
        final ArrayList<CustomStyle> list = getCustomStyles();
        list.add(new CustomStyle("u" + System.currentTimeMillis(), name.trim(), instruction.trim()));
        saveCustomStyles(list);
    }

    public static void removeCustomStyle(String id) {
        final ArrayList<CustomStyle> list = getCustomStyles();
        for (int i = list.size() - 1; i >= 0; i--) {
            final CustomStyle s = list.get(i);
            if (s != null && s.id.equals(id)) list.remove(i);
        }
        saveCustomStyles(list);
    }

    private static void saveCustomStyles(ArrayList<CustomStyle> list) {
        final JSONArray arr = new JSONArray();
        for (CustomStyle s : list) {
            try {
                arr.put(new JSONObject().put("id", s.id).put("n", s.name).put("i", s.instruction));
            } catch (Throwable ignore) {
            }
        }
        prefs().edit().putString(K_CUSTOM_STYLES, arr.toString()).apply();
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
        return IosgramAssistantVault.read(secrets(), k);
    }

    public static void setOwnKey(String provider, String value) {
        final String k = secretKeyName(provider);
        if (k == null) return;
        IosgramAssistantVault.write(secrets(), k, value);
    }

    public static String getOwnCloudflareAccount() {
        return IosgramAssistantVault.read(secrets(), S_CF_ACCOUNT);
    }

    public static void setOwnCloudflareAccount(String value) {
        IosgramAssistantVault.write(secrets(), S_CF_ACCOUNT, value);
    }

    public static String getEffectiveKey(String provider) {
        final String own = getOwnKey(provider);
        if (!own.isEmpty()) return own;
        if (!reuseWrappedKeys()) return "";
        if (P_GEMINI.equals(provider)) return safe(IosgramWrappedSecrets.getGeminiKey());
        if (P_ZAI.equals(provider)) return safe(IosgramWrappedSecrets.getZaiKey());
        if (P_OPENROUTER.equals(provider)) return safe(IosgramWrappedSecrets.getOpenRouterKey());
        if (P_GROQ.equals(provider)) return safe(IosgramWrappedSecrets.getGroqKey());
        if (P_CLOUDFLARE.equals(provider)) return safe(IosgramWrappedSecrets.getCloudflareToken());
        return "";
    }

    public static String getEffectiveCloudflareAccount() {
        final String own = getOwnCloudflareAccount();
        if (!own.isEmpty()) return own;
        return reuseWrappedKeys() ? safe(IosgramWrappedSecrets.getCloudflareAccountId()) : "";
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }

    public static boolean isUsingWrappedKey(String provider) {
        return getOwnKey(provider).isEmpty() && !getEffectiveKey(provider).isEmpty();
    }

    /** Copies configured keys from the assistant vault into Year in Review (Wrapped). */
    public static int copyOwnKeysToWrapped() {
        int copied = 0;
        if (!getOwnKey(P_GEMINI).isEmpty()) { IosgramWrappedSecrets.setGeminiKey(getOwnKey(P_GEMINI)); copied++; }
        if (!getOwnKey(P_ZAI).isEmpty()) { IosgramWrappedSecrets.setZaiKey(getOwnKey(P_ZAI)); copied++; }
        if (!getOwnKey(P_OPENROUTER).isEmpty()) { IosgramWrappedSecrets.setOpenRouterKey(getOwnKey(P_OPENROUTER)); copied++; }
        if (!getOwnKey(P_GROQ).isEmpty()) { IosgramWrappedSecrets.setGroqKey(getOwnKey(P_GROQ)); copied++; }
        if (!getOwnKey(P_CLOUDFLARE).isEmpty()) { IosgramWrappedSecrets.setCloudflareToken(getOwnKey(P_CLOUDFLARE)); copied++; }
        if (!getOwnCloudflareAccount().isEmpty()) { IosgramWrappedSecrets.setCloudflareAccountId(getOwnCloudflareAccount()); }
        if (copied > 0) IosgramWrappedSecrets.setAiEnabled(true);
        return copied;
    }

    /** Copies configured keys from Year in Review (Wrapped) into the assistant vault. */
    public static int copyWrappedKeysToOwn() {
        int copied = 0;
        if (!safe(IosgramWrappedSecrets.getGeminiKey()).isEmpty()) { setOwnKey(P_GEMINI, IosgramWrappedSecrets.getGeminiKey()); copied++; }
        if (!safe(IosgramWrappedSecrets.getZaiKey()).isEmpty()) { setOwnKey(P_ZAI, IosgramWrappedSecrets.getZaiKey()); copied++; }
        if (!safe(IosgramWrappedSecrets.getOpenRouterKey()).isEmpty()) { setOwnKey(P_OPENROUTER, IosgramWrappedSecrets.getOpenRouterKey()); copied++; }
        if (!safe(IosgramWrappedSecrets.getGroqKey()).isEmpty()) { setOwnKey(P_GROQ, IosgramWrappedSecrets.getGroqKey()); copied++; }
        if (!safe(IosgramWrappedSecrets.getCloudflareToken()).isEmpty()) { setOwnKey(P_CLOUDFLARE, IosgramWrappedSecrets.getCloudflareToken()); copied++; }
        if (!safe(IosgramWrappedSecrets.getCloudflareAccountId()).isEmpty()) { setOwnCloudflareAccount(IosgramWrappedSecrets.getCloudflareAccountId()); }
        return copied;
    }

    public static boolean isProviderReady(String provider) {
        if (P_OFFLINE.equals(provider)) return true;
        if (P_AUTO.equals(provider)) return resolveAutoProvider() != null;
        if (P_CLOUDFLARE.equals(provider)) {
            return !getEffectiveKey(P_CLOUDFLARE).isEmpty() && !getEffectiveCloudflareAccount().isEmpty();
        }
        if (P_CUSTOM.equals(provider)) {
            final String u = getCustomUrl();
            return isAllowedCustomUrl(u) && !getEffectiveKey(P_CUSTOM).isEmpty();
        }
        return !getEffectiveKey(provider).isEmpty();
    }

    public static String resolveAutoProvider() {
        final String[] order = {P_GEMINI, P_ZAI, P_OPENROUTER, P_GROQ, P_CLOUDFLARE, P_CUSTOM};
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

    public static final String BOT_HANDLE = "iosgram";
    public static final String BOT_USERNAME = "@" + BOT_HANDLE;
    public static final String BANNER_ASSET = "assistant_banner.webp";
    public static final String CAT_SHEET_ASSET = "assistant_cat_sheet.webp";

    public static String headerSubtitle() {
        final String model = shortModelLabel();
        if (TextUtils.isEmpty(model)) {
            return IosgramConfig.t("бот", "bot");
        }
        return IosgramConfig.t("бот, ", "bot, ") + model;
    }

    public static String maskKey(String key) {
        if (TextUtils.isEmpty(key)) return "";
        if (key.length() <= 8) return "****";
        return key.substring(0, 4) + "****" + key.substring(key.length() - 4);
    }

    /** Requires HTTPS for remote custom APIs; allows plain HTTP only for localhost / private LAN addresses. */
    public static boolean isAllowedCustomUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        final String u = url.trim().toLowerCase(Locale.US);
        if (u.startsWith("https://")) return u.length() > 8;
        if (!u.startsWith("http://")) return false;
        final String rest = u.substring(7);
        return rest.startsWith("localhost") || rest.startsWith("127.") || rest.startsWith("[::1]")
            || rest.startsWith("10.") || rest.startsWith("192.168.")
            || rest.matches("^172\\.(?:1[6-9]|2[0-9]|3[01])\\..*");
    }

    public static boolean supportsVision(String provider, String model) {
        if (P_GEMINI.equals(provider)) return true;
        final String m = model != null ? model.toLowerCase(Locale.US) : "";
        if (P_ZAI.equals(provider)) return m.contains("v");
        if (P_OPENROUTER.equals(provider)) {
            return m.contains("gemma-3") || m.contains("gemma-4") || m.contains("vl")
                || m.contains("vision") || m.contains("gemini") || m.contains("gpt-4")
                || m.contains("claude") || m.contains("llama-4") || m.contains("pixtral");
        }
        if (P_GROQ.equals(provider)) return m.contains("llama-4") || m.contains("vision");
        if (P_CUSTOM.equals(provider)) return true;
        return false;
    }

    public static File mediaDir() {
        File dir = null;
        try {
            if (ApplicationLoader.applicationContext != null) {
                dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "iosgram_assistant");
            }
        } catch (Throwable ignore) {
        }
        if (dir == null) {
            dir = new File(FileLoader.checkDirectory(FileLoader.MEDIA_DIR_CACHE), "iosgram_assistant");
        }
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    /** Returns true only when {@code path} resolves canonically inside assistant mediaDir or Telegram cache/media dirs. */
    public static boolean isAllowedLocalMediaPath(String path) {
        if (TextUtils.isEmpty(path)) return false;
        try {
            final File target = new File(path);
            final String canon = target.getCanonicalPath();
            final File mDir = mediaDir();
            if (isInsideCanonicalDir(canon, mDir)) return true;
            if (ApplicationLoader.applicationContext != null) {
                if (isInsideCanonicalDir(canon, ApplicationLoader.applicationContext.getCacheDir())) return true;
                final File extCache = ApplicationLoader.applicationContext.getExternalCacheDir();
                if (extCache != null && isInsideCanonicalDir(canon, extCache)) return true;
            }
            if (isInsideCanonicalDir(canon, FileLoader.checkDirectory(FileLoader.MEDIA_DIR_CACHE))) return true;
            if (isInsideCanonicalDir(canon, FileLoader.checkDirectory(FileLoader.MEDIA_DIR_IMAGE))) return true;
            if (isInsideCanonicalDir(canon, FileLoader.checkDirectory(FileLoader.MEDIA_DIR_VIDEO))) return true;
            if (isInsideCanonicalDir(canon, FileLoader.checkDirectory(FileLoader.MEDIA_DIR_AUDIO))) return true;
            if (isInsideCanonicalDir(canon, FileLoader.checkDirectory(FileLoader.MEDIA_DIR_DOCUMENT))) return true;
        } catch (Throwable ignore) {
        }
        return false;
    }

    private static boolean isInsideCanonicalDir(String targetCanon, File dir) {
        if (TextUtils.isEmpty(targetCanon) || dir == null) return false;
        try {
            String base = dir.getCanonicalPath();
            if (!base.endsWith(File.separator)) base = base + File.separator;
            return targetCanon.startsWith(base);
        } catch (Throwable ignore) {
            return false;
        }
    }

    /** Deletes a media file only if it lives canonically inside assistant's own {@link #mediaDir()}. */
    public static void deleteOwnedMediaFile(String path) {
        if (TextUtils.isEmpty(path)) return;
        try {
            final File target = new File(path);
            if (!target.exists() || !target.isFile()) return;
            if (isInsideCanonicalDir(target.getCanonicalPath(), mediaDir())) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
            }
        } catch (Throwable ignore) {
        }
    }

    private static File legacyExternalMediaDir() {
        try {
            if (ApplicationLoader.applicationContext != null) {
                return ApplicationLoader.applicationContext.getExternalFilesDir("iosgram_assistant");
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    /** Persistent directory for user-imported TTF/OTF fonts (never pruned with media cache). */
    public static File fontsDir() {
        File dir = null;
        try {
            dir = ApplicationLoader.applicationContext.getExternalFilesDir("iosgram_assistant_fonts");
        } catch (Throwable ignore) {
        }
        if (dir == null && ApplicationLoader.applicationContext != null) {
            dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "iosgram_assistant_fonts");
        }
        if (dir == null) {
            dir = new File(mediaDir(), "fonts");
        }
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private static long singleDirSizeBytes(File dir) {
        if (dir == null || !dir.exists()) return 0L;
        long total = 0L;
        final File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f != null && f.isFile()) total += f.length();
            }
        }
        return total;
    }

    public static long mediaDirSizeBytes() {
        return singleDirSizeBytes(mediaDir()) + singleDirSizeBytes(legacyExternalMediaDir());
    }

    private static int pruneSingleDir(File dir) {
        if (dir == null || !dir.exists()) return 0;
        final File[] files = dir.listFiles();
        if (files == null || files.length == 0) return 0;
        Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        final long now = System.currentTimeMillis();
        long total = 0L;
        for (File f : files) {
            if (f != null && f.isFile()) total += f.length();
        }
        int removed = 0;
        for (File f : files) {
            if (f == null || !f.isFile()) continue;
            final boolean tooOld = (now - f.lastModified()) > MAX_MEDIA_AGE_MS;
            if (tooOld || total > MAX_MEDIA_DIR_BYTES) {
                final long len = f.length();
                if (f.delete()) {
                    total -= len;
                    removed++;
                }
            }
        }
        return removed;
    }

    public static int pruneMediaDirIfNeeded() {
        return pruneSingleDir(mediaDir()) + pruneSingleDir(legacyExternalMediaDir());
    }

    private static int clearSingleDir(File dir) {
        if (dir == null || !dir.exists()) return 0;
        int removed = 0;
        final File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f != null && f.isFile() && f.delete()) removed++;
            }
        }
        return removed;
    }

    public static int clearMediaDir() {
        return clearSingleDir(mediaDir()) + clearSingleDir(legacyExternalMediaDir());
    }

    public static String formatBytes(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
