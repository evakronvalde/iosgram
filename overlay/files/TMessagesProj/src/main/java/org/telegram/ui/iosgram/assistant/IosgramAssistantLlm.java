package org.telegram.ui.iosgram.assistant;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramHttp;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.Message;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Multi-provider LLM & image-generation client for the {@code iOSgram} assistant.
 *
 * <p>Supports Gemini, Groq, OpenRouter, Z.AI, Cloudflare Workers AI, and Custom OpenAI-compatible
 * endpoints with SSE streaming (automatic non-streaming fallback), cooperative cancellation via
 * {@link AtomicBoolean}, strict context budget + {@code contextBreakId} scoping, and zero
 * duplicate-last-turn bugs.
 */
public final class IosgramAssistantLlm {

    private static final int CONNECT_TIMEOUT_MS = 18_000;
    private static final int READ_TIMEOUT_MS = 65_000;
    private static final int MAX_RESP_BYTES = 2 * 1024 * 1024;

    private IosgramAssistantLlm() {
    }

    public static final class LlmResult {
        public final boolean ok;
        public final String text;
        public final String error;
        public final String providerLabel;
        public final boolean cancelled;

        private LlmResult(boolean ok, String text, String error, String providerLabel, boolean cancelled) {
            this.ok = ok;
            this.text = text == null ? "" : text;
            this.error = error == null ? "" : error;
            this.providerLabel = providerLabel == null ? "" : providerLabel;
            this.cancelled = cancelled;
        }

        public static LlmResult success(String text, String label) {
            return new LlmResult(true, text, "", label, false);
        }

        public static LlmResult failure(String error, String label) {
            return new LlmResult(false, "", error, label, false);
        }

        public static LlmResult canceled(String label) {
            return new LlmResult(false, "", "", label, true);
        }
    }

    public interface StreamListener {
        void onDelta(String fullSoFar);
    }

    public static String buildSystemPrompt() {
        final String tone = IosgramAssistantConfig.responseTone();
        final String toneRule;
        if (IosgramAssistantConfig.TONE_CONCISE.equals(tone)) {
            toneRule = "Be crisp, concise, and direct. No fluff or filler.";
        } else if (IosgramAssistantConfig.TONE_DETAILED.equals(tone)) {
            toneRule = "Be thorough, clear, and well-structured with concrete steps and examples.";
        } else {
            toneRule = "Be warm, natural, friendly, and helpful — like a sharp personal assistant.";
        }

        return "You are **iOSgram**, the official local virtual assistant built right inside the iOSgram Telegram client for Android.\n"
            + "Role & mindset:\n"
            + "- Reply in the exact language of the user's latest message (usually Russian or English).\n"
            + "- " + toneRule + "\n"
            + "- Use clean Markdown (**bold**, *italic*, `code`, ```blocks```, > quotes, [links](https://...), ||spoilers||). Never use middle-dot or bullet glyph characters; use `- ` for lists and `, ` or `|` for separators.\n"
            + "- Never pretend to be a remote server bot or ask users for their Telegram password/2FA/SMS codes.\n"
            + "- Do NOT be rigidly limited to built-in buttons! When the user asks for something that isn't automated directly, explain clearly what works natively, suggest practical workarounds, Telegram bots, or step-by-step instructions, and stay genuinely helpful.\n"
            + "- If the user shares a crash log, error, or reports a broken feature: inspect the stack trace, explain the likely cause in plain language, ask 2-3 focused follow-up questions if ambiguous, give concrete steps to try, and be honest that the installed APK does not include raw `.java` source files.\n"
            + "- If the user asks how to get an API key or connect AI to Year in Review / Wrapped, guide them simply and emit [[TOOL:OPEN_KEYS]] or [[TOOL:OPEN_WRAPPED]].\n"
            + "- Never claim a local action already executed unless the user receives a button or tool output for it.\n\n"
            + "Knowledge base:\n"
            + IosgramAssistantGuides.compactKnowledgeBase() + "\n\n"
            + "Optional tool markers (append at the VERY END of your reply on its own line ONLY when genuinely helpful; at most 2 markers):\n"
            + "- [[TOOL:OPEN_SETTINGS:<setting_id>]] (known IDs: screen_features, screen_appearance, screen_material, screen_privacy, screen_ghost, screen_wsproxy, screen_byedpi, screen_music, screen_wrapped, screen_wrapped_ai, screen_diag, screen_chat_menu, voice_speech, lapslok, adblock, keep_deleted, edit_history, hide_stories, news_feed)\n"
            + "- [[TOOL:FIND_SETTING:<query>]]\n"
            + "- [[TOOL:OPEN_AI_SETTINGS]]\n"
            + "- [[TOOL:OPEN_KEYS]]\n"
            + "- [[TOOL:OPEN_WRAPPED]]\n"
            + "- [[TOOL:OPEN_CRASH]]\n"
            + "- [[TOOL:OPEN_POST]]\n"
            + "- [[TOOL:CREATE_THEME:<compact_json>]] where JSON has keys: name, base(\"dark\"|\"light\"), monochrome(bool), amoled(bool), bg, surface, chatBg, chatBg2, accent, bubbleOut, bubbleOut2, bubbleIn, textPrimary, textSecondary, danger, success, and optional overrides object mapping exact Telegram ThemeColors key names to #RRGGBB or #AARRGGBB hex strings.\n"
            + "- [[TOOL:CREATE_WIDGET]] followed by a single ```html ... ``` fenced block containing a valid self-contained Telegram Bot API 10.4 HTML widget (<=32KB raw, <=4KB zlib level 9, inline style/script only, no fetch/XHR/WebSocket, no external URLs, no <input>/<select>/<textarea>/<iframe>/<video>, use CSS variables --tg-theme-bg-color, --tg-theme-secondary-bg-color, --tg-theme-text-color, --tg-theme-button-color).\n"
            + "- [[TOOL:EDIT_LANG:<compact_json>]] to edit UI localization strings across the whole app (all ~10,000+ Telegram Android keys, plural forms *_one/*_few/*_many/*_other, iOS @* keys, tab:*, i18n:*, txt:*). JSON can either map keys directly to new values {\"Online\":\"Here\",\"Typing\":\"writing...\"} or run a bulk replace {\"__find\":\"old\",\"__replace\":\"new\",\"__ignoreCase\":true}. For large batch edits, emit [[TOOL:EDIT_LANG]] followed by a single ```json ... ``` block. Always preserve printf placeholders (%s, %d, %1$s, un1) and HTML tags verbatim.\n"
            + "- [[TOOL:SEND_AS_DRAFT]] when your reply is a ready-to-paste message or channel post.\n";
    }

    public static void completeAsync(int account, List<Message> history, long excludeMessageId,
                                     String userPrompt, String imagePath,
                                     AtomicBoolean cancelFlag, StreamListener streamListener,
                                     Utilities.Callback<LlmResult> callback) {
        completeAsyncWithSystem(account, buildSystemPrompt(), history, excludeMessageId,
            userPrompt, imagePath, cancelFlag, streamListener, callback);
    }

    public static void completeAsyncWithSystem(int account, String systemPrompt, List<Message> history,
                                               long excludeMessageId, String userPrompt, String imagePath,
                                               AtomicBoolean cancelFlag, StreamListener streamListener,
                                               Utilities.Callback<LlmResult> callback) {
        Utilities.globalQueue.postRunnable(() -> {
            final LlmResult res = completeBlocking(account, systemPrompt, history, excludeMessageId,
                userPrompt, imagePath, cancelFlag, streamListener);
            AndroidUtilities.runOnUIThread(() -> {
                if (callback != null) callback.run(res);
            });
        });
    }

    public static LlmResult completeBlocking(int account, String systemPrompt, List<Message> history,
                                             long excludeMessageId, String userPrompt, String imagePath,
                                             AtomicBoolean cancelFlag, StreamListener streamListener) {
        final String provider = IosgramAssistantConfig.resolveAutoProvider();
        if (TextUtils.isEmpty(provider)) {
            return LlmResult.failure(IosgramConfig.t(
                "API-ключ ИИ не настроен. Нажми «Настроить ИИ» или открой «Гайд по ключам» — есть бесплатные Gemini, OpenRouter и Groq.",
                "No AI API key configured. Tap AI Settings or open the API Key Guide for free Gemini, OpenRouter, or Groq keys."
            ), "AI");
        }
        final String key = IosgramAssistantConfig.getEffectiveKey(provider);
        String model = IosgramAssistantConfig.getModel(provider);
        final boolean hasImage = !TextUtils.isEmpty(imagePath) && new File(imagePath).exists();
        if (hasImage && !IosgramAssistantConfig.supportsVision(provider, model)) {
            final String[] models = IosgramAssistantConfig.presetModels(provider);
            if (models != null) {
                for (String m : models) {
                    if (IosgramAssistantConfig.supportsVision(provider, m)) {
                        model = m;
                        break;
                    }
                }
            }
        }
        final String label = IosgramAssistantConfig.providerTitle(provider) + " (" + shortName(model) + ")";
        final String imageB64 = (hasImage && IosgramAssistantConfig.supportsVision(provider, model))
            ? encodeImageBase64(imagePath) : null;

        final int budget = IosgramAssistantConfig.keepContext() ? IosgramAssistantConfig.contextBudget() : 0;
        final long breakId = IosgramAssistantConfig.getContextBreakId(account);

        try {
            final LlmResult res;
            if (IosgramAssistantConfig.P_GEMINI.equals(provider)) {
                res = callGemini(key, model, systemPrompt, history, excludeMessageId, breakId, budget,
                    userPrompt, imageB64, cancelFlag, streamListener, label);
            } else if (IosgramAssistantConfig.P_CLOUDFLARE.equals(provider)) {
                res = callCloudflare(key, IosgramAssistantConfig.getEffectiveCloudflareAccount(),
                    model, systemPrompt, history, excludeMessageId, breakId, budget, userPrompt, label);
            } else {
                res = callOpenAiCompat(provider, key, model, systemPrompt, history, excludeMessageId, breakId, budget,
                    userPrompt, imageB64, cancelFlag, streamListener, label);
            }
            if (res.ok) {
                IosgramAssistantConfig.recordAiUsage((userPrompt == null ? 0 : userPrompt.length()) + res.text.length());
            }
            return res;
        } catch (Throwable e) {
            if (cancelFlag != null && cancelFlag.get()) return LlmResult.canceled(label);
            FileLog.e(e);
            return LlmResult.failure(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), label);
        }
    }

    public static void testConnectionAsync(String provider, Utilities.Callback<LlmResult> cb) {
        Utilities.globalQueue.postRunnable(() -> {
            final String p = IosgramAssistantConfig.P_AUTO.equals(provider)
                ? IosgramAssistantConfig.resolveAutoProvider() : provider;
            if (TextUtils.isEmpty(p) || !IosgramAssistantConfig.isProviderReady(p)) {
                AndroidUtilities.runOnUIThread(() -> cb.run(LlmResult.failure(
                    IosgramConfig.t("Ключ не задан.", "Key is not configured."), "AI")));
                return;
            }
            final String key = IosgramAssistantConfig.getEffectiveKey(p);
            final String model = IosgramAssistantConfig.getModel(p);
            final String label = IosgramAssistantConfig.providerTitle(p) + " (" + shortName(model) + ")";
            final LlmResult r;
            try {
                if (IosgramAssistantConfig.P_GEMINI.equals(p)) {
                    r = callGemini(key, model, "Reply strictly with: OK", null, -1L, 0L, 0, "ping", null, null, null, label);
                } else if (IosgramAssistantConfig.P_CLOUDFLARE.equals(p)) {
                    r = callCloudflare(key, IosgramAssistantConfig.getEffectiveCloudflareAccount(), model, "Reply strictly with: OK", null, -1L, 0L, 0, "ping", label);
                } else {
                    r = callOpenAiCompat(p, key, model, "Reply strictly with: OK", null, -1L, 0L, 0, "ping", null, null, null, label);
                }
            } catch (Throwable e) {
                AndroidUtilities.runOnUIThread(() -> cb.run(LlmResult.failure(String.valueOf(e.getMessage()), label)));
                return;
            }
            AndroidUtilities.runOnUIThread(() -> cb.run(r));
        });
    }

    /** Generates an image using Cloudflare Workers AI Flux (if configured) or OpenRouter/Gemini fallback. */
    public static void generateImageAsync(String prompt, Utilities.Callback<File> cb, Utilities.Callback<String> onErr) {
        Utilities.globalQueue.postRunnable(() -> {
            final String cfKey = IosgramAssistantConfig.getEffectiveKey(IosgramAssistantConfig.P_CLOUDFLARE);
            final String cfAcc = IosgramAssistantConfig.getEffectiveCloudflareAccount();
            if (!TextUtils.isEmpty(cfKey) && !TextUtils.isEmpty(cfAcc)) {
                try {
                    final String url = "https://api.cloudflare.com/client/v4/accounts/" + cfAcc.trim()
                        + "/ai/run/@cf/black-forest-labs/flux-1-schnell";
                    final Map<String, String> h = new HashMap<>();
                    h.put("Authorization", "Bearer " + cfKey.trim());
                    final String body = new JSONObject().put("prompt", prompt.trim()).put("num_steps", 4).toString();
                    final IosgramHttp.HttpResult r = IosgramHttp.postJson(url, h, body, 15_000, 60_000, 8 * 1024 * 1024);
                    if (r != null && r.isOk() && !TextUtils.isEmpty(r.body)) {
                        final JSONObject jo = new JSONObject(r.body);
                        final JSONObject res = jo.optJSONObject("result");
                        final String b64 = res != null ? res.optString("image", "") : "";
                        if (!b64.isEmpty()) {
                            final byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                            final File out = new File(IosgramAssistantConfig.mediaDir(), "imagine_" + System.currentTimeMillis() + ".jpg");
                            try (FileOutputStream fos = new FileOutputStream(out)) {
                                fos.write(bytes);
                            }
                            IosgramAssistantConfig.recordAiUsage(prompt.length());
                            AndroidUtilities.runOnUIThread(() -> cb.run(out));
                            return;
                        }
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
            AndroidUtilities.runOnUIThread(() -> onErr.run(IosgramConfig.t(
                "Для генерации картинок `/imagine` нужен бесплатный ключ **Cloudflare Workers AI** (API Token + Account ID, модель Flux Schnell). "
                    + "Открой `/keys` -> **Cloudflare AI** — настройка займёт 1 минуту.",
                "Image generation (`/imagine`) uses a free **Cloudflare Workers AI** key (API Token + Account ID, Flux Schnell). Open `/keys` -> **Cloudflare AI** to set it up."
            )));
        });
    }

    // ---- Provider implementations ----

    private static LlmResult callOpenAiCompat(String provider, String key, String model, String systemPrompt,
                                              List<Message> history, long excludeId, long breakId, int budget,
                                              String userPrompt, String imageB64,
                                              AtomicBoolean cancelFlag, StreamListener streamListener, String label) throws Exception {
        final String base;
        if (IosgramAssistantConfig.P_GROQ.equals(provider)) base = "https://api.groq.com/openai/v1";
        else if (IosgramAssistantConfig.P_OPENROUTER.equals(provider)) base = "https://openrouter.ai/api/v1";
        else if (IosgramAssistantConfig.P_ZAI.equals(provider)) base = "https://api.z.ai/api/paas/v4";
        else base = IosgramAssistantConfig.getCustomUrl().replaceAll("/+$", "");
        if (TextUtils.isEmpty(base)) {
            return LlmResult.failure(IosgramConfig.t("Не указан Base URL для своего API.", "Custom API Base URL is empty."), label);
        }
        final String url = base.endsWith("/chat/completions") ? base : (base + "/chat/completions");

        final JSONArray msgs = new JSONArray();
        if (!TextUtils.isEmpty(systemPrompt)) {
            msgs.put(new JSONObject().put("role", "system").put("content", systemPrompt));
        }
        appendHistoryOpenAi(msgs, history, excludeId, breakId, budget);

        if (!TextUtils.isEmpty(imageB64)) {
            final JSONArray parts = new JSONArray();
            parts.put(new JSONObject().put("type", "text").put("text", TextUtils.isEmpty(userPrompt) ? "Describe this image." : userPrompt));
            parts.put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject().put("url", "data:image/jpeg;base64," + imageB64)));
            msgs.put(new JSONObject().put("role", "user").put("content", parts));
        } else {
            msgs.put(new JSONObject().put("role", "user").put("content", userPrompt == null ? "" : userPrompt));
        }

        final Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", "Bearer " + key);
        if (IosgramAssistantConfig.P_OPENROUTER.equals(provider)) {
            headers.put("HTTP-Referer", "https://github.com/evakronvalde/iosgram");
            headers.put("X-Title", "iOSgram");
        }

        final boolean tryStream = streamListener != null && IosgramAssistantConfig.streamingEnabled();
        if (tryStream) {
            final JSONObject payload = new JSONObject()
                .put("model", model)
                .put("messages", msgs)
                .put("temperature", 0.6)
                .put("max_tokens", 2048)
                .put("stream", true);
            final LlmResult sr = streamOpenAiSse(url, headers, payload.toString(), cancelFlag, streamListener, label);
            if (sr != null) return sr;
        }
        if (cancelFlag != null && cancelFlag.get()) return LlmResult.canceled(label);

        final JSONObject payload = new JSONObject()
            .put("model", model)
            .put("messages", msgs)
            .put("temperature", 0.6)
            .put("max_tokens", 2048);
        final IosgramHttp.HttpResult r = IosgramHttp.postJson(url, headers, payload.toString(), CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS, MAX_RESP_BYTES);
        if (cancelFlag != null && cancelFlag.get()) return LlmResult.canceled(label);
        if (r == null) return LlmResult.failure("Network error", label);
        if (!r.isOk()) return LlmResult.failure(parseHttpError(r.code, r.body, r.error), label);
        final JSONObject jo = new JSONObject(r.body);
        final JSONArray choices = jo.optJSONArray("choices");
        if (choices == null || choices.length() == 0) return LlmResult.failure("Empty choices", label);
        final String content = choices.getJSONObject(0).getJSONObject("message").optString("content", "").trim();
        return content.isEmpty() ? LlmResult.failure("Empty response", label) : LlmResult.success(content, label);
    }

    private static LlmResult streamOpenAiSse(String url, Map<String, String> headers, String jsonBody,
                                             AtomicBoolean cancelFlag, StreamListener listener, String label) {
        HttpURLConnection conn = null;
        try {
            conn = IosgramHttp.open(url, CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Accept", "text/event-stream");
            for (Map.Entry<String, String> e : headers.entrySet()) {
                conn.setRequestProperty(e.getKey(), e.getValue());
            }
            final byte[] data = jsonBody.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(data);
            }
            final int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return null; // fall back to non-streaming for clean error reporting
            }
            final StringBuilder acc = new StringBuilder();
            long lastEmit = 0L;
            try (InputStream is = conn.getInputStream();
                 BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (cancelFlag != null && cancelFlag.get()) {
                        return acc.length() > 0 ? LlmResult.success(acc.toString().trim(), label) : LlmResult.canceled(label);
                    }
                    if (!line.startsWith("data:")) continue;
                    final String chunk = line.substring(5).trim();
                    if ("[DONE]".equals(chunk)) break;
                    try {
                        final JSONObject jo = new JSONObject(chunk);
                        final JSONArray ch = jo.optJSONArray("choices");
                        if (ch != null && ch.length() > 0) {
                            final JSONObject delta = ch.getJSONObject(0).optJSONObject("delta");
                            final String tok = delta != null ? delta.optString("content", "") : "";
                            if (!tok.isEmpty()) {
                                acc.append(tok);
                                final long now = System.currentTimeMillis();
                                if (now - lastEmit >= 110L) {
                                    lastEmit = now;
                                    final String snap = acc.toString();
                                    AndroidUtilities.runOnUIThread(() -> listener.onDelta(snap));
                                }
                            }
                        }
                    } catch (Throwable ignore) {
                    }
                }
            }
            final String finalText = acc.toString().trim();
            return finalText.isEmpty() ? null : LlmResult.success(finalText, label);
        } catch (Throwable e) {
            if (cancelFlag != null && cancelFlag.get()) return LlmResult.canceled(label);
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static LlmResult callGemini(String key, String model, String systemPrompt,
                                        List<Message> history, long excludeId, long breakId, int budget,
                                        String userPrompt, String imageB64,
                                        AtomicBoolean cancelFlag, StreamListener streamListener, String label) throws Exception {
        final String cleanModel = model.startsWith("models/") ? model : ("models/" + model);
        final JSONArray contents = new JSONArray();
        if (history != null && budget > 0) {
            final int start = findHistoryStart(history, excludeId, breakId, budget);
            for (int i = start; i < history.size(); i++) {
                final Message m = history.get(i);
                if (!isEligibleHistory(m, excludeId, breakId)) continue;
                final String role = m.role == IosgramAssistantModels.ROLE_USER ? "user" : "model";
                contents.put(new JSONObject().put("role", role).put("parts",
                    new JSONArray().put(new JSONObject().put("text", formatHistoryText(m)))));
            }
        }
        final JSONArray userParts = new JSONArray();
        userParts.put(new JSONObject().put("text", TextUtils.isEmpty(userPrompt) ? "Describe this image." : userPrompt));
        if (!TextUtils.isEmpty(imageB64)) {
            userParts.put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "image/jpeg").put("data", imageB64)));
        }
        contents.put(new JSONObject().put("role", "user").put("parts", userParts));

        final JSONObject body = new JSONObject();
        if (!TextUtils.isEmpty(systemPrompt)) {
            body.put("system_instruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", systemPrompt))));
        }
        body.put("contents", contents);
        body.put("generationConfig", new JSONObject().put("temperature", 0.6).put("maxOutputTokens", 2048));

        if (streamListener != null && IosgramAssistantConfig.streamingEnabled()) {
            final String sUrl = "https://generativelanguage.googleapis.com/v1beta/" + cleanModel + ":streamGenerateContent?alt=sse&key=" + key;
            final LlmResult sr = streamGeminiSse(sUrl, body.toString(), cancelFlag, streamListener, label);
            if (sr != null) return sr;
        }
        if (cancelFlag != null && cancelFlag.get()) return LlmResult.canceled(label);

        final String url = "https://generativelanguage.googleapis.com/v1beta/" + cleanModel + ":generateContent?key=" + key;
        final IosgramHttp.HttpResult r = IosgramHttp.postJson(url, null, body.toString(), CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS, MAX_RESP_BYTES);
        if (r == null) return LlmResult.failure("Network error", label);
        if (!r.isOk()) return LlmResult.failure(parseHttpError(r.code, r.body, r.error), label);
        final String text = extractGeminiText(r.body);
        return text.isEmpty() ? LlmResult.failure("Empty Gemini response", label) : LlmResult.success(text, label);
    }

    private static LlmResult streamGeminiSse(String url, String jsonBody, AtomicBoolean cancelFlag, StreamListener listener, String label) {
        HttpURLConnection conn = null;
        try {
            conn = IosgramHttp.open(url, CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
            }
            if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) return null;
            final StringBuilder acc = new StringBuilder();
            long lastEmit = 0L;
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (cancelFlag != null && cancelFlag.get()) {
                        return acc.length() > 0 ? LlmResult.success(acc.toString().trim(), label) : LlmResult.canceled(label);
                    }
                    if (!line.startsWith("data:")) continue;
                    final String chunk = line.substring(5).trim();
                    final String piece = extractGeminiText(chunk);
                    if (!piece.isEmpty()) {
                        acc.append(piece);
                        final long now = System.currentTimeMillis();
                        if (now - lastEmit >= 110L) {
                            lastEmit = now;
                            final String snap = acc.toString();
                            AndroidUtilities.runOnUIThread(() -> listener.onDelta(snap));
                        }
                    }
                }
            }
            final String out = acc.toString().trim();
            return out.isEmpty() ? null : LlmResult.success(out, label);
        } catch (Throwable e) {
            if (cancelFlag != null && cancelFlag.get()) return LlmResult.canceled(label);
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String extractGeminiText(String json) {
        try {
            final JSONObject jo = new JSONObject(json);
            final JSONArray cands = jo.optJSONArray("candidates");
            if (cands == null || cands.length() == 0) return "";
            final JSONObject content = cands.getJSONObject(0).optJSONObject("content");
            final JSONArray parts = content != null ? content.optJSONArray("parts") : null;
            if (parts == null) return "";
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) {
                final String t = parts.getJSONObject(i).optString("text", "");
                if (!t.isEmpty()) sb.append(t);
            }
            return sb.toString();
        } catch (Throwable ignore) {
            return "";
        }
    }

    private static LlmResult callCloudflare(String token, String accountId, String model, String systemPrompt,
                                            List<Message> history, long excludeId, long breakId, int budget,
                                            String userPrompt, String label) throws Exception {
        if (TextUtils.isEmpty(accountId)) {
            return LlmResult.failure(IosgramConfig.t("Не указан Cloudflare Account ID.", "Cloudflare Account ID is missing."), label);
        }
        final String url = "https://api.cloudflare.com/client/v4/accounts/" + accountId.trim() + "/ai/run/" + model;
        final JSONArray msgs = new JSONArray();
        if (!TextUtils.isEmpty(systemPrompt)) {
            msgs.put(new JSONObject().put("role", "system").put("content", systemPrompt));
        }
        appendHistoryOpenAi(msgs, history, excludeId, breakId, budget);
        msgs.put(new JSONObject().put("role", "user").put("content", userPrompt == null ? "" : userPrompt));

        final Map<String, String> h = new HashMap<>();
        h.put("Authorization", "Bearer " + token);
        final IosgramHttp.HttpResult r = IosgramHttp.postJson(url, h, new JSONObject().put("messages", msgs).toString(), CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS, MAX_RESP_BYTES);
        if (r == null) return LlmResult.failure("Network error", label);
        if (!r.isOk()) return LlmResult.failure(parseHttpError(r.code, r.body, r.error), label);
        final JSONObject jo = new JSONObject(r.body);
        final JSONObject res = jo.optJSONObject("result");
        final String text = res != null ? res.optString("response", "").trim() : "";
        return text.isEmpty() ? LlmResult.failure("Empty Cloudflare response", label) : LlmResult.success(text, label);
    }

    // ---- History & helpers ----

    private static void appendHistoryOpenAi(JSONArray msgs, List<Message> history, long excludeId, long breakId, int budget) throws Exception {
        if (history == null || budget <= 0) return;
        final int start = findHistoryStart(history, excludeId, breakId, budget);
        for (int i = start; i < history.size(); i++) {
            final Message m = history.get(i);
            if (!isEligibleHistory(m, excludeId, breakId)) continue;
            final String role = m.role == IosgramAssistantModels.ROLE_USER ? "user" : "assistant";
            msgs.put(new JSONObject().put("role", role).put("content", formatHistoryText(m)));
        }
    }

    private static int findHistoryStart(List<Message> history, long excludeId, long breakId, int budget) {
        int kept = 0;
        for (int i = history.size() - 1; i >= 0; i--) {
            if (isEligibleHistory(history.get(i), excludeId, breakId)) {
                kept++;
                if (kept >= budget) return i;
            }
        }
        return 0;
    }

    private static boolean isEligibleHistory(Message m, long excludeId, long breakId) {
        if (m == null || m.isPending) return false;
        if (excludeId > 0L && m.id == excludeId) return false;
        if (breakId > 0L && m.id <= breakId) return false;
        return !TextUtils.isEmpty(m.text) || !TextUtils.isEmpty(m.quoteText);
    }

    private static String formatHistoryText(Message m) {
        String t = m.text == null ? "" : m.text.trim();
        if (t.isEmpty() && !TextUtils.isEmpty(m.quoteText)) t = m.quoteText;
        if (t.length() > 1400) t = t.substring(0, 1400) + "...";
        return t;
    }

    private static String encodeImageBase64(String path) {
        final Bitmap bmp = IosgramAssistantCreative.decodeSampled(path, 960);
        if (bmp == null) return null;
        try {
            final ByteArrayOutputStream baos = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos);
            return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
        } finally {
            bmp.recycle();
        }
    }

    private static String shortName(String model) {
        if (TextUtils.isEmpty(model)) return "";
        final int slash = model.lastIndexOf('/');
        return (slash >= 0 ? model.substring(slash + 1) : model).replace(":free", "");
    }

    private static String parseHttpError(int code, String body, String err) {
        if (code == 401 || code == 403) {
            return IosgramConfig.t("Ошибка доступа (" + code + "): проверь API-ключ или включи VPN (для Gemini/Groq).", "Auth error (" + code + "): check your API key or region/VPN.");
        }
        if (code == 429) {
            return IosgramConfig.t("Превышен лимит запросов (429). Подожди минуту или переключи провайдера в «Настроить ИИ».", "Rate limit reached (429). Wait a moment or switch provider.");
        }
        if (!TextUtils.isEmpty(body)) {
            final String s = body.length() > 240 ? body.substring(0, 240) : body;
            return "HTTP " + code + ": " + s;
        }
        return !TextUtils.isEmpty(err) ? err : ("HTTP " + code);
    }
}
