package org.telegram.ui.iosgram.assistant;

import org.telegram.tlgen.*;

import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.ui.iosgram.IosgramAdBlock;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramCrashLog;
import org.telegram.ui.iosgram.IosgramDpiBypass;
import org.telegram.ui.iosgram.IosgramGhost;
import org.telegram.ui.iosgram.IosgramVoiceSpeech;
import org.telegram.ui.iosgram.IosgramWrappedSecrets;
import org.telegram.ui.iosgram.IosgramWsProxy;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline (zero-token) guides for setting up AI API keys (including Year in Review / Wrapped),
 * Telegram + iOSgram knowledge base for the LLM system prompt, local crash-log parser with module
 * mapping, safe bug-report exporter, and local phishing/suspicious-link checker.
 */
public final class IosgramAssistantGuides {

    private static final Pattern SECRET_REDACT = Pattern.compile(
        "(AIza[0-9A-Za-z_\\-]{20,}|AQ\\.[0-9A-Za-z_\\-.]{20,}|sk-[A-Za-z0-9_\\-]{16,}|gsk_[A-Za-z0-9]{16,}|Bearer\\s+[A-Za-z0-9._\\-]{16,}|\\b\\d{8,10}:[A-Za-z0-9_\\-]{30,}\\b)"
    );

    private IosgramAssistantGuides() {
    }

    // ---- Step-by-step API key guides ----

    public static String apiKeyOverview() {
        return IosgramConfig.t(
            "**Что такое API-ключ и зачем он нужен?**\n\n"
                + "iOSgram — локальное приложение без собственного платного сервера. Все офлайн-инструменты "
                + "(стикерпаки, мемы, цитаты, баннеры, теги треков, QR, кружки, темы, напоминания) работают **вообще без ключа и без ИИ**.\n\n"
                + "**API-ключ** нужен только для нейросети (тексты, посты, перевод, переписки, выжимки, описание фото, нестандартные темы и HTML-виджеты). "
                + "Это как личный пропуск на бесплатный или платный тариф сервиса ИИ. Ключ хранится **только на твоём телефоне** "
                + "и **не попадает** в резервные копии.\n\n"
                + "**С чего проще всего начать (бесплатно):**\n"
                + "- **Google Gemini** — очень умный, понимает фото, большой бесплатный лимит (иногда нужен VPN).\n"
                + "- **OpenRouter** — один ключ сразу ко многим бесплатным моделям (`:free`), часто работает без VPN.\n"
                + "- **Groq** — мгновенные ответы, щедрый бесплатный лимит.\n"
                + "- **Z.AI (GLM)** — бесплатная быстрая модель `glm-4.7-flash` (`glm-4.5-flash` запасная) и vision `glm-4.6v-flash`.\n"
                + "- **Cloudflare Workers AI** — бесплатные текстовые модели и генерация картинок (Flux).\n\n"
                + "Выбери провайдера ниже — покажу точную пошаговую инструкцию со ссылками!",
            "**What is an API key and why do you need it?**\n\n"
                + "iOSgram is a local app with no paid backend server. All offline tools (stickers, memes, quotes, "
                + "banners, track tags, QR, video notes, themes, reminders) work **without any key and use zero AI tokens**.\n\n"
                + "An **API key** is only needed for AI (writing posts, translation, rewriting, summaries, vision, custom themes, and HTML widgets). "
                + "It is stored **only on your device** and is **excluded** from backups.\n\n"
                + "**Best free options to start with:**\n"
                + "- **Google Gemini** — strong quality, understands images, generous free tier.\n"
                + "- **OpenRouter** — one key for many free models (`:free`).\n"
                + "- **Groq** — ultra-fast responses, generous free tier.\n"
                + "- **Z.AI (GLM)** — fast free `glm-4.7-flash` (`glm-4.5-flash` fallback) and vision `glm-4.6v-flash`.\n"
                + "- **Cloudflare Workers AI** — free text models plus Flux image generation.\n\n"
                + "Pick a provider below for a step-by-step guide with direct links."
        );
    }

    public static String providerGuide(String provider) {
        if (IosgramAssistantConfig.P_GEMINI.equals(provider)) {
            return IosgramConfig.t(
                "**Как получить ключ Google Gemini (бесплатно)**\n\n"
                    + "1. Открой [Google AI Studio](https://aistudio.google.com/apikey) *(если страница не грузится — включи VPN)*.\n"
                    + "2. Войди в обычный Google-аккаунт и прими условия.\n"
                    + "3. Нажми **Create API key** -> выбери проект (или создай новый).\n"
                    + "4. Скопируй ключ (новые начинаются на `AQ....`; нужен ключ именно из Google AI Studio, а не Vertex AI).\n"
                    + "5. В iOSgram нажми **Настроить ИИ** -> выбери **Google Gemini** -> нажми **API-ключ** -> вставь и сохрани.\n"
                    + "6. Нажми **Проверить соединение** — если напишет `OK`, всё готово!\n\n"
                    + "*Совет:* попробуй `gemini-4-hydrogen` (новая бесплатная модель) или `gemini-3.5-flash-lite` для экономии лимитов. Внимание: на бесплатном тарифе Google может использовать запросы для улучшения моделей и проверки рецензентами. Один ключ подходит и для бота, и для Итогов года!",
                "**How to get a Google Gemini key (free)**\n\n"
                    + "1. Open [Google AI Studio](https://aistudio.google.com/apikey).\n"
                    + "2. Sign in with your Google account and accept the terms.\n"
                    + "3. Click **Create API key** -> pick or create a project.\n"
                    + "4. Copy the API key (new keys start with `AQ....`; make sure it is from Google AI Studio, not Vertex AI).\n"
                    + "5. In iOSgram tap **AI Settings** -> **Google Gemini** -> **API key** -> paste and save.\n"
                    + "6. Tap **Test connection** — if it replies `OK`, you are all set!"
            );
        }
        if (IosgramAssistantConfig.P_OPENROUTER.equals(provider)) {
            return IosgramConfig.t(
                "**Как получить ключ OpenRouter (много бесплатных моделей)**\n\n"
                    + "1. Открой [OpenRouter](https://openrouter.ai/) и войди (через Google, GitHub или почту).\n"
                    + "2. Перейди в раздел [Keys](https://openrouter.ai/settings/keys).\n"
                    + "3. Нажми **Create Key**, напиши любое имя (например `iosgram`), лимит можно оставить пустым.\n"
                    + "4. Сразу скопируй ключ (начинается на `sk-or-v1-...`) — повторно он не покажется.\n"
                    + "5. В iOSgram -> **Настроить ИИ** -> **OpenRouter** -> вставь ключ.\n"
                    + "6. Выбери бесплатную модель с окончанием `:free` (например `google/gemma-4-31b-it:free` или `openrouter/free`).\n\n"
                    + "*Карта не нужна:* на бесплатных моделях деньги не списываются.",
                "**How to get an OpenRouter key (many free models)**\n\n"
                    + "1. Open [OpenRouter](https://openrouter.ai/) and sign in.\n"
                    + "2. Go to [Keys](https://openrouter.ai/settings/keys).\n"
                    + "3. Click **Create Key**, enter any name (e.g. `iosgram`), and save.\n"
                    + "4. Copy the `sk-or-v1-...` key immediately.\n"
                    + "5. In iOSgram -> **AI Settings** -> **OpenRouter** -> paste the key and pick any `:free` model."
            );
        }
        if (IosgramAssistantConfig.P_GROQ.equals(provider)) {
            return IosgramConfig.t(
                "**Как получить ключ Groq (очень быстрый и бесплатный)**\n\n"
                    + "1. Открой [Groq Console](https://console.groq.com/keys) *(при недоступности включи VPN)*.\n"
                    + "2. Зарегистрируйся или войди через Google / GitHub.\n"
                    + "3. Нажми **Create API Key**, задай имя (например `iosgram`).\n"
                    + "4. Скопируй ключ (`gsk_...`).\n"
                    + "5. В iOSgram -> **Настроить ИИ** -> **Groq** -> вставь ключ и нажми **Проверить соединение**.\n\n"
                    + "*Совет:* для текста бери `openai/gpt-oss-120b` или `qwen/qwen3.8-27b`, для фото — `llama-4-scout`.",
                "**How to get a Groq key (fast and free)**\n\n"
                    + "1. Open [Groq Console](https://console.groq.com/keys).\n"
                    + "2. Sign in with Google or GitHub.\n"
                    + "3. Click **Create API Key**, name it `iosgram`, and copy the `gsk_...` key.\n"
                    + "4. In iOSgram -> **AI Settings** -> **Groq** -> paste the key and tap **Test connection**."
            );
        }
        if (IosgramAssistantConfig.P_ZAI.equals(provider)) {
            return IosgramConfig.t(
                "**Как получить ключ Z.AI (GLM)**\n\n"
                    + "1. Открой [Z.AI](https://z.ai/) / [Open Platform](https://z.ai/manage-apikey/apikey-list) и войди по почте или Google.\n"
                    + "2. Перейди в **API Keys** и нажми **Create a new API key**.\n"
                    + "3. Скопируй ключ (выглядит как `id.secret`).\n"
                    + "4. В iOSgram -> **Настроить ИИ** -> **Z.AI GLM** -> вставь ключ.\n"
                    + "5. Для текста используй `glm-4.7-flash` или `glm-4.5-flash` (бесплатно), для фото — `glm-4.6v-flash`.\n\n"
                    + "*Важно:* нужен именно стандартный ключ **Model API** (не ключ от GLM Coding Plan). У бесплатных моделей Z.AI лимит 1 одновременный запрос и они иногда перегружены (ошибки `1302`/`1305`).",
                "**How to get a Z.AI (GLM) key**\n\n"
                    + "1. Open [Z.AI API Keys](https://z.ai/manage-apikey/apikey-list) and sign in.\n"
                    + "2. Click **Create a new API key** (standard **Model API** key, not a Coding Plan key) and copy it (`id.secret`).\n"
                    + "3. In iOSgram -> **AI Settings** -> **Z.AI GLM** -> paste the key (`glm-4.7-flash` / `glm-4.5-flash` for text, `glm-4.6v-flash` for vision)."
            );
        }
        if (IosgramAssistantConfig.P_CLOUDFLARE.equals(provider)) {
            return IosgramConfig.t(
                "**Как получить ключ Cloudflare Workers AI (текст + генерация картинок)**\n\n"
                    + "Здесь нужны **два** значения: **Account ID** и **API Token**.\n"
                    + "1. Открой [Cloudflare Dashboard](https://dash.cloudflare.com/) и войди (бесплатный аккаунт).\n"
                    + "2. Перейди в **AI -> Workers AI -> Use REST API**.\n"
                    + "3. Скопируй **Account ID** (32 символа, также виден в адресной строке браузера).\n"
                    + "4. Нажми **Create a Workers AI API Token** (или перейди в [API Tokens](https://dash.cloudflare.com/profile/api-tokens) и выбери шаблон *Workers AI*).\n"
                    + "5. В iOSgram -> **Настроить ИИ** -> **Cloudflare AI** -> вставь **API-ключ** (токен) и **Account ID**.\n\n"
                    + "*Бонус:* с ключом Cloudflare заработает команда `/imagine` (генерация картинок на Flux)!",
                "**How to get a Cloudflare Workers AI key (text + images)**\n\n"
                    + "You need **two** values: **Account ID** and **API Token**.\n"
                    + "1. Open [Cloudflare Dashboard](https://dash.cloudflare.com/) and sign in.\n"
                    + "2. Go to **AI -> Workers AI -> Use REST API**.\n"
                    + "3. Copy your 32-char **Account ID**.\n"
                    + "4. Click **Create a Workers AI API Token** (or visit [API Tokens](https://dash.cloudflare.com/profile/api-tokens)).\n"
                    + "5. Paste both in iOSgram -> **AI Settings** -> **Cloudflare AI**.\n\n"
                    + "*Bonus:* unlocks `/imagine` image generation via Flux!"
            );
        }
        return IosgramConfig.t(
            "**Свой API (DeepSeek, OpenAI, Ollama, ProxyAPI)**\n\n"
                + "Подойдёт любой сервис с OpenAI-совместимым адресом `/v1`:\n"
                + "- **Base URL:** например `https://api.deepseek.com/v1` или `https://api.openai.com/v1`\n"
                + "- **API-ключ:** твой ключ (`sk-...`)\n"
                + "- **Модель:** например `deepseek-chat` или `gpt-4o-mini`\n\n"
                + "Укажи эти три поля в **Настроить ИИ -> Свой API**.",
            "**Custom API (DeepSeek, OpenAI, Ollama)**\n\n"
                + "Any OpenAI-compatible `/v1` endpoint works:\n"
                + "- **Base URL:** e.g. `https://api.deepseek.com/v1`\n"
                + "- **API key:** your `sk-...` key\n"
                + "- **Model:** e.g. `deepseek-chat` or `gpt-4o-mini`"
        );
    }

    public static String wrappedHelpGuide() {
        final int wCount = IosgramWrappedSecrets.configuredLlmCount();
        final boolean wEnabled = IosgramWrappedSecrets.isAiEnabled();
        return IosgramConfig.t(
            "**Как подключить ИИ к Итогам года и статистике (Wrapped)**\n\n"
                + "**Текущий статус Итогов:** ИИ " + (wEnabled ? "включён" : "выключен")
                + ", подключено провайдеров: `" + wCount + "`.\n\n"
                + "Итоги года (и сводки недели/месяца) используют **те же самые** бесплатные API-ключи, что и бот (Gemini, OpenRouter, Groq, Z.AI, Cloudflare). "
                + "Сама статистика цифр и графиков считается **полностью локально без ключа**, а ИИ нужен для красивого живого пересказа и комментариев.\n\n"
                + "**Если ты уже добавил ключ в бота iOSgram:**\n"
                + "Просто нажми кнопку **«Перенести ключи в Итоги года»** ниже — я сам скопирую ключи и включу ИИ в Итогах!\n\n"
                + "**Если ещё нет ни одного ключа:**\n"
                + "1. Нажми **«Гайд по Gemini»** или **«Гайд по OpenRouter»** и получи бесплатный ключ за 1 минуту.\n"
                + "2. Вставь его в **Настроить ИИ** здесь или нажми **«Открыть настройки ИИ Итогов»**.\n"
                + "3. По желанию можно добавить ключ **Unsplash** (бесплатно на [unsplash.com/developers](https://unsplash.com/developers)) для красивых фоновых фото в мудборде Итогов.\n"
                + "4. Обычная **статистика любого чата** (`/stats`) работает **вообще без API-ключа**!",
            "**How to connect AI to Year in Review (Wrapped) & Stats**\n\n"
                + "**Current Wrapped status:** AI " + (wEnabled ? "enabled" : "disabled")
                + ", configured providers: `" + wCount + "`.\n\n"
                + "Year in Review (and weekly/monthly recaps) uses the **exact same** free API keys (Gemini, OpenRouter, Groq, Z.AI, Cloudflare). "
                + "Numbers and charts are computed **100% locally**; AI is only for narrative summaries.\n\n"
                + "If you already added a key to this bot, tap **Copy keys to Wrapped** below. Otherwise follow a free key guide above or open Wrapped AI settings directly."
        );
    }

    // ---- Crash log analysis & safe bug report ----

    public static final class CrashAnalysis {
        public final boolean hasCrash;
        public final String summaryMarkdown;
        public final String rawSnippet;
        public final String safeBugReport;
        public final String suggestedSettingId;

        public CrashAnalysis(boolean hasCrash, String summaryMarkdown, String rawSnippet,
                             String safeBugReport, String suggestedSettingId) {
            this.hasCrash = hasCrash;
            this.summaryMarkdown = summaryMarkdown;
            this.rawSnippet = rawSnippet;
            this.safeBugReport = safeBugReport;
            this.suggestedSettingId = suggestedSettingId;
        }
    }

    public static CrashAnalysis analyzeCrashLogs() {
        final String saved = IosgramCrashLog.hasSavedReport() ? IosgramCrashLog.readSavedReport() : "";
        final String fileLogTail = readLatestFileLogTail(4500);
        final String combined = !TextUtils.isEmpty(saved) ? saved : fileLogTail;

        final StringBuilder env = new StringBuilder();
        env.append("iOSgram ").append(IosgramConfig.STAGE)
            .append(" (build ").append(BuildVars.BUILD_VERSION_STRING)
            .append(", TG ").append(IosgramConfig.UPSTREAM_VERSION).append(")\n");
        env.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
            .append(" | Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        env.append("WS-Proxy: ").append(IosgramWsProxy.enabled()).append(" (running=").append(IosgramWsProxy.isRunning()).append(")")
            .append(" | ByeDPI: ").append(IosgramDpiBypass.shortStatusLabel()).append("\n");
        env.append("Ghost: ").append(IosgramGhost.any()).append(" | AdBlock: ").append(IosgramAdBlock.enabled()).append("\n");
        env.append("Vosk RU=").append(IosgramVoiceSpeech.isModelInstalled(IosgramVoiceSpeech.LANG_RU))
            .append(" EN=").append(IosgramVoiceSpeech.isModelInstalled(IosgramVoiceSpeech.LANG_EN)).append("\n");
        env.append("AI: ").append(IosgramAssistantConfig.getProvider())
            .append(" (").append(IosgramAssistantConfig.shortModelLabel()).append(")\n");

        if (TextUtils.isEmpty(saved) && TextUtils.isEmpty(fileLogTail)) {
            final String md = IosgramConfig.t(
                "**Краш-логи чистые** — сохранённых отчётов о вылетах не найдено.\n\n"
                    + "Если что-то всё равно не работает (кнопка не отвечает, медиа не грузится, шрифт/тема сломались), "
                    + "напиши мне своими словами — задам пару наводящих вопросов и помогу разобраться:\n"
                    + "1. На каком именно экране это происходит?\n"
                    + "2. Что ты нажал(а) перед проблемой и есть ли текст ошибки?\n"
                    + "3. Работает ли оно при выключенном VPN / прокси?\n\n"
                    + "*Честно о диагностике:* внутри установленного APK нет исходных `.java`-файлов, "
                    + "но я умею читать реальные крашлоги, стектрейсы и сверять их с картой модулей iOSgram и твоими включёнными настройками.",
                "**Crash logs are clean** — no saved crash reports found.\n\n"
                    + "If something still misbehaves, tell me what happened:\n"
                    + "1. Which screen were you on?\n"
                    + "2. What did you tap and did any error text appear?\n"
                    + "3. Does toggling VPN/proxy change it?"
            );
            return new CrashAnalysis(false, md, "", redactSecrets(env.toString()), "");
        }

        final String redacted = redactSecrets(combined);
        final String[] lines = redacted.split("\n");
        String excLine = "";
        final ArrayList<String> frames = new ArrayList<>();
        for (String ln : lines) {
            final String t = ln.trim();
            if (excLine.isEmpty() && (t.contains("Exception") || t.contains("Error") || t.contains("FATAL") || t.contains("SIGSEGV") || t.contains("SIGABRT"))) {
                excLine = t.length() > 220 ? t.substring(0, 220) : t;
            }
            if (t.startsWith("at org.telegram.") && frames.size() < 6) {
                frames.add(t);
            }
        }
        final String blob = (excLine + "\n" + TextUtils.join("\n", frames)).toLowerCase(Locale.US);
        String moduleHint = IosgramConfig.t("Не удалось точно определить модуль по стектрейсу.", "Could not pinpoint a single module from the stack trace.");
        String fixHint = IosgramConfig.t("Перезапусти приложение, при повторении отправь баг-репорт разработчику.", "Restart the app; if it repeats, share the bug report with the developer.");
        String settingId = "";

        if (blob.contains("outofmemoryerror") || blob.contains("oom")) {
            moduleHint = IosgramConfig.t("Нехватка оперативной памяти (OOM)", "Out of memory (OOM)");
            fixHint = IosgramConfig.t("Обычно случается при очень больших картинках/баннерах 3x3 или переполненном кэше. Уменьши размер фото и очисти временные файлы.", "Usually caused by very large images/3x3 banners or high cache usage. Try a smaller image and clear temporary files.");
        } else if (blob.contains("hwui") || blob.contains("sigsegv") || blob.contains("glassengine") || blob.contains("iblur3")) {
            moduleHint = IosgramConfig.t("Отрисовка стекла / HWUI (профиль или blur)", "Glass / HWUI renderer");
            fixHint = IosgramConfig.t("Попробуй временно отключить эффекты размытия/стекла в разделе «Материал».", "Try toggling glass/blur effects in the Material screen.");
            settingId = "screen_material";
        } else if (blob.contains("profilev2")) {
            moduleHint = IosgramConfig.t("Новый профиль (Profile v2)", "Profile v2 screen");
            fixHint = IosgramConfig.t("Попробуй проверить настройки профиля iOSgram и прислать разработчику этот лог.", "Check Profile v2 toggles and send this log to the developer.");
            settingId = "screen_features";
        } else if (blob.contains("audioplayeralert") || blob.contains("iosgrammusic") || blob.contains("youtube") || blob.contains("soundcloud")) {
            moduleHint = IosgramConfig.t("Плеер / Моя музыка", "Audio player / My Music");
            fixHint = IosgramConfig.t("Если не грузит поток YouTube/SoundCloud — проверь прокси/ByeDPI и настройки источников музыки.", "Check proxy/ByeDPI and music source settings.");
            settingId = "screen_music";
        } else if (blob.contains("wsproxy") || blob.contains("dpibypass") || blob.contains("byedpi")) {
            moduleHint = IosgramConfig.t("WS-Proxy / ByeDPI", "WS-Proxy / ByeDPI");
            fixHint = IosgramConfig.t("Попробуй переключить режим WS-Proxy или отключить ByeDPI для проверки.", "Try switching WS-Proxy mode or disabling ByeDPI temporarily.");
            settingId = "screen_wsproxy";
        } else if (blob.contains("voicespeech") || blob.contains("vosk")) {
            moduleHint = IosgramConfig.t("Офлайн-расшифровка речи (Vosk)", "Offline speech (Vosk)");
            fixHint = IosgramConfig.t("Проверь, полностью ли скачана модель Vosk, и при необходимости перекачай её.", "Verify the Vosk model download completed cleanly.");
            settingId = "voice_speech";
        } else if (blob.contains("iosgramassistant")) {
            moduleHint = IosgramConfig.t("Встроенный бот iOSgram", "Built-in iOSgram assistant");
            fixHint = IosgramConfig.t("Проверь, хватает ли памяти и валиден ли API-ключ / выбранный файл.", "Check free storage, file validity, and AI API key.");
        } else if (blob.contains("stickermaker") || blob.contains("webmencoder") || blob.contains("mlkit") || blob.contains("subjectsegment")) {
            moduleHint = IosgramConfig.t("Стикеры / вырезка фона ML Kit / WebM", "Stickers / ML Kit cutout / WebM");
            fixHint = IosgramConfig.t("Для вырезки фона нужен Google Play Services (модель ML Kit докачивается автоматически при первом запуске). Для анимированных стикеров используй видео до 3 сек.", "Background removal requires Google Play Services (ML Kit downloads its model on first use). Keep animated sticker videos under 3 seconds.");
        } else if (blob.contains("wrapped")) {
            moduleHint = IosgramConfig.t("Итоги года (Wrapped)", "Year in Review (Wrapped)");
            fixHint = IosgramConfig.t("Проверь ключ ИИ и подключение к сети в настройках Итогов года.", "Check the AI key and network connection in Wrapped settings.");
            settingId = "screen_wrapped_ai";
        } else if (blob.contains("securityexception") || blob.contains("permission")) {
            moduleHint = IosgramConfig.t("Нет системного разрешения Android", "Missing Android permission");
            fixHint = IosgramConfig.t("Выдай приложению доступ к файлам/медиа в настройках Android.", "Grant storage/media permission in Android settings.");
        } else if (blob.contains("filenotfoundexception") || blob.contains("isinternaluri")) {
            moduleHint = IosgramConfig.t("Недоступный путь к файлу", "Inaccessible file path");
            fixHint = IosgramConfig.t("Скачай файл заново в чат Telegram или прикрепи через скрепку.", "Re-download the file in Telegram or pick it again.");
        } else if (blob.contains("nosuchmethoderror") || blob.contains("classnotfoundexception") || blob.contains("abstractmethoderror")) {
            moduleHint = IosgramConfig.t("Ошибка совместимости сборки/библиотеки", "Build or library mismatch");
            fixHint = IosgramConfig.t("Обязательно отправь баг-репорт разработчику — это исправляется в коде.", "Please send the bug report to the developer; this requires a code fix.");
        }

        final String snippet = redacted.length() > 1800 ? redacted.substring(0, 1800) + "\n..." : redacted;
        final String report = env.toString() + "\n--- " + (!TextUtils.isEmpty(saved) ? "CRASH REPORT" : "LOG TAIL") + " ---\n" + snippet;

        final StringBuilder md = new StringBuilder();
        md.append("**").append(IosgramConfig.t(
            !TextUtils.isEmpty(saved) ? "Найден сохранённый краш-лог" : "Критичных крашей нет (найден хвост лога)",
            !TextUtils.isEmpty(saved) ? "Saved crash log found" : "No fatal crash (log tail found)"
        )).append("**\n\n");
        if (!excLine.isEmpty()) {
            md.append("- **").append(IosgramConfig.t("Ошибка", "Error")).append(":** `").append(excLine.replace("`", "'")).append("`\n");
        }
        md.append("- **").append(IosgramConfig.t("Вероятный модуль", "Likely module")).append(":** ").append(moduleHint).append("\n");
        md.append("- **").append(IosgramConfig.t("Что попробовать", "What to try")).append(":** ").append(fixHint).append("\n");
        if (!frames.isEmpty()) {
            md.append("\n```\n");
            for (String f : frames) md.append(f).append("\n");
            md.append("```\n");
        }
        md.append("\n").append(IosgramConfig.t(
            "Чтобы точнее разобраться, нажми **«Разобрать с ИИ»** или ответь: на каком экране это случилось и повторяется ли стабильно? Все API-ключи из отчёта уже автоматически скрыты.",
            "Tap **Analyze with AI** for a deeper explanation, or share which screen triggered it and whether it reproduces. API keys are redacted automatically."
        ));

        return new CrashAnalysis(!TextUtils.isEmpty(saved), md.toString(), snippet, report, settingId);
    }

    private static String readLatestFileLogTail(int maxChars) {
        try {
            final File dir = AndroidUtilities.getLogsDir();
            if (dir == null || !dir.isDirectory()) return "";
            final File[] files = dir.listFiles((d, name) -> name != null && (name.endsWith(".txt") || name.endsWith(".log")));
            if (files == null || files.length == 0) return "";
            Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            final File latest = files[0];
            if (latest.length() == 0) return "";
            final long skip = Math.max(0L, latest.length() - maxChars * 2L);
            final StringBuilder sb = new StringBuilder();
            try (FileInputStream fis = new FileInputStream(latest)) {
                if (skip > 0) fis.skip(skip);
                try (BufferedReader br = new BufferedReader(new InputStreamReader(fis, StandardCharsets.UTF_8))) {
                    String ln;
                    while ((ln = br.readLine()) != null) {
                        sb.append(ln).append('\n');
                    }
                }
            }
            final String s = sb.toString();
            // Only return if it actually mentions an error/exception
            final String low = s.toLowerCase(Locale.US);
            if (!low.contains("exception") && !low.contains("error") && !low.contains("fatal")) return "";
            return s.length() > maxChars ? s.substring(s.length() - maxChars) : s;
        } catch (Throwable ignore) {
            return "";
        }
    }

    public static String redactSecrets(String input) {
        if (TextUtils.isEmpty(input)) return "";
        return SECRET_REDACT.matcher(input).replaceAll("[REDACTED]");
    }

    // ---- Local phishing / suspicious URL checker ----

    public static String checkUrlSafety(String rawUrl) {
        if (TextUtils.isEmpty(rawUrl)) return "";
        final ArrayList<String> warnings = new ArrayList<>();
        try {
            final Uri uri = Uri.parse(rawUrl.trim());
            final String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.US);
            final String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.US);
            final String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.US);
            if (!"https".equals(scheme)) {
                warnings.add(IosgramConfig.t("Незащищённый протокол (`" + scheme + "`), данные не шифруются.", "Insecure protocol (`" + scheme + "`)."));
            }
            if (rawUrl.contains("@")) {
                warnings.add(IosgramConfig.t("В ссылке есть символ `@` — частый приём маскировки настоящего домена.", "Contains `@` — often used to disguise the real host."));
            }
            if (host.contains("xn--")) {
                warnings.add(IosgramConfig.t("Обнаружен Punycode (`xn--`) — возможна подмена букв (омограф).", "Punycode (`xn--`) detected — possible homograph lookalike."));
            }
            if (host.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
                warnings.add(IosgramConfig.t("Ссылка ведёт на прямой IP-адрес вместо домена.", "Points directly to an IP address."));
            }
            if (hasMixedScripts(host)) {
                warnings.add(IosgramConfig.t("В домене смешаны латиница и кириллица — возможна подмена (спуфинг).", "Mixed Latin and Cyrillic characters in host — possible spoofing."));
            }
            if (host.split("\\.").length >= 5) {
                warnings.add(IosgramConfig.t("Очень много поддоменов — иногда используется для маскировки настоящего сайта.", "Unusually many subdomains — sometimes used to disguise the real host."));
            }
            final String[] brands = {"telegram", "t.me", "fragment", "sberbank", "tbank", "tinkoff", "gosuslugi", "vk.com", "apple", "google", "steam", "discord", "binance", "ton"};
            final String[] official = {"telegram.org", "t.me", "web.telegram.org", "fragment.com", "sberbank.ru", "online.sberbank.ru", "tbank.ru", "gosuslugi.ru", "vk.com", "apple.com", "icloud.com", "google.com", "googleapis.com", "steampowered.com", "steamcommunity.com", "discord.com", "discord.gg", "binance.com", "ton.org"};
            for (String b : brands) {
                if (host.contains(b.replace(".", "")) || host.contains(b)) {
                    boolean isOfficial = false;
                    for (String off : official) {
                        if (host.equals(off) || host.endsWith("." + off)) {
                            isOfficial = true;
                            break;
                        }
                    }
                    if (!isOfficial) {
                        warnings.add(IosgramConfig.t("Домен `" + host + "` похож на `" + b + "`, но не является официальным!", "Host `" + host + "` mimics `" + b + "` and is not official!"));
                        break;
                    }
                }
            }
            if (path.endsWith(".apk") || path.endsWith(".exe") || path.endsWith(".scr") || path.endsWith(".msi") || path.endsWith(".bat")) {
                warnings.add(IosgramConfig.t("Прямая ссылка на исполняемый файл/установщик — не открывай от незнакомцев.", "Direct link to an executable/installer."));
            }
            if (host.equals("bit.ly") || host.equals("tinyurl.com") || host.equals("clck.ru") || host.equals("t.co") || host.equals("cutt.ly") || host.equals("vk.cc") || host.equals("goo.su")) {
                warnings.add(IosgramConfig.t("Это сокращатель ссылок — конечный адрес скрыт до перехода.", "URL shortener — final destination is hidden."));
            }
            if (host.endsWith(".tk") || host.endsWith(".ml") || host.endsWith(".ga") || host.endsWith(".cf") || host.endsWith(".gq") || host.endsWith(".zip") || host.endsWith(".mov")) {
                warnings.add(IosgramConfig.t("Доменная зона часто встречается в фишинге — проверь адрес особенно внимательно.", "This TLD is frequently abused in phishing — verify the address carefully."));
            }
            final StringBuilder sb = new StringBuilder();
            sb.append("**").append(IosgramConfig.t("Проверка ссылки", "Link check")).append(":** `").append(host.isEmpty() ? rawUrl : host).append("`\n\n");
            if (warnings.isEmpty()) {
                sb.append(IosgramConfig.t(
                    "Явных признаков фишинга не найдено (HTTPS, обычный домен). Всё равно не вводи коды из SMS/Telegram на незнакомых страницах.",
                    "No obvious phishing signs detected (HTTPS, standard host). Still never enter Telegram login codes on unfamiliar pages."
                ));
            } else {
                sb.append("**").append(IosgramConfig.t("Обрати внимание:", "Warnings:")).append("**\n");
                for (String w : warnings) sb.append("- ").append(w).append("\n");
            }
            return sb.toString();
        } catch (Throwable e) {
            return IosgramConfig.t("Не удалось разобрать URL.", "Could not parse URL.");
        }
    }

    private static boolean hasMixedScripts(String s) {
        boolean hasLat = false;
        boolean hasCyr = false;
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) hasLat = true;
            else if ((c >= '\u0400' && c <= '\u04FF')) hasCyr = true;
            if (hasLat && hasCyr) return true;
        }
        return false;
    }

    /** Result of a safe read-only URL inspection (no JS, no cookies, private IPs blocked). */
    public static final class UrlInspection {
        public String inputUrl = "";
        public String finalUrl = "";
        public final ArrayList<String> redirectChain = new ArrayList<>();
        public int statusCode = -1;
        public String contentType = "";
        public long contentLength = -1L;
        public String siteName = "";
        public String title = "";
        public String description = "";
        public String textSnippet = "";
        public boolean viaTelegram;
        public boolean blockedPrivate;
        public boolean binaryDownload;
        public String error = "";
    }

    /** Returns true if {@code urlStr} is an http(s) URL resolving solely to public (non-loopback/private) IPs. */
    static boolean isPublicHttpUrl(String urlStr) {
        if (TextUtils.isEmpty(urlStr)) return false;
        try {
            final Uri u = Uri.parse(urlStr.trim());
            final String sc = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.US);
            if (!"http".equals(sc) && !"https".equals(sc)) return false;
            return classifyHost(u.getHost()) == 1;
        } catch (Throwable ignore) {
            return false;
        }
    }

    /** Returns 1 = public, 0 = private/loopback/local (block), -1 = DNS resolution failed (allow Telegram fallback). */
    static int classifyHost(String host) {
        if (TextUtils.isEmpty(host)) return 0;
        final String h = host.trim().toLowerCase(Locale.US);
        if ("localhost".equals(h) || h.endsWith(".local") || h.endsWith(".internal") || "localhost.localdomain".equals(h)) {
            return 0;
        }
        try {
            final java.net.InetAddress[] addrs = java.net.InetAddress.getAllByName(h);
            if (addrs == null || addrs.length == 0) return -1;
            for (java.net.InetAddress a : addrs) {
                if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress()
                    || a.isSiteLocalAddress() || a.isMulticastAddress()) {
                    return 0;
                }
                final byte[] b = a.getAddress();
                if (b.length == 4) {
                    final int b0 = b[0] & 0xFF;
                    final int b1 = b[1] & 0xFF;
                    final int b2 = b[2] & 0xFF;
                    // 0.0.0.0/8, 100.64.0.0/10 (CGNAT), 192.0.0.0/24 (IETF protocol), 198.18.0.0/15 (benchmark)
                    if (b0 == 0
                        || (b0 == 100 && b1 >= 64 && b1 <= 127)
                        || (b0 == 192 && b1 == 0 && b2 == 0)
                        || (b0 == 198 && (b1 == 18 || b1 == 19))) return 0;
                } else if (b.length == 16) {
                    // fc00::/7 (IPv6 ULA) and 64:ff9b::/96 (NAT64 well-known prefix)
                    if ((b[0] & 0xFE) == 0xFC) return 0;
                    if (b[0] == 0x00 && b[1] == 0x64 && (b[2] & 0xFF) == 0xFF && (b[3] & 0xFF) == 0x9B) return 0;
                }
            }
            return 1;
        } catch (java.net.UnknownHostException e) {
            return -1;
        } catch (Throwable ignore) {
            return -1;
        }
    }

    /**
     * Safely inspects a public http(s) URL off the UI thread: expands up to 4 redirects, blocks
     * loopback/private IPs (SSRF guard), sends no cookies, runs no JS, reads at most 64 KB of text/HTML,
     * and falls back to Telegram's {@code messages.getWebPage} preview if direct HTTP fails.
     */
    public static UrlInspection inspectUrlSafe(int account, String rawUrl, int maxTextChars) {
        final UrlInspection res = new UrlInspection();
        if (TextUtils.isEmpty(rawUrl)) {
            res.error = "empty_url";
            return res;
        }
        res.inputUrl = rawUrl.trim();
        res.finalUrl = res.inputUrl;
        String current = res.inputUrl;
        try {
            final Uri init = Uri.parse(current);
            final String sc = init.getScheme() == null ? "" : init.getScheme().toLowerCase(Locale.US);
            if (!"http".equals(sc) && !"https".equals(sc)) {
                res.error = "unsupported_scheme";
                return res;
            }
        } catch (Throwable e) {
            res.error = "bad_url";
            return res;
        }

        boolean httpSucceeded = false;
        for (int hop = 0; hop < 5; hop++) {
            final Uri u = Uri.parse(current);
            final String sc = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.US);
            final String host = u.getHost() == null ? "" : u.getHost().trim();
            final int hostKind = (!"http".equals(sc) && !"https".equals(sc)) ? 0 : classifyHost(host);
            if (hostKind == 0) {
                res.blockedPrivate = true;
                res.error = "private_or_invalid_host";
                return res;
            }
            if (hostKind < 0) {
                res.error = "UnknownHostException";
                break;
            }
            java.net.HttpURLConnection conn = null;
            try {
                conn = org.telegram.ui.iosgram.IosgramHttp.open(current, 7_000, 8_000);
                conn.setInstanceFollowRedirects(false);
                conn.setRequestMethod("GET");
                conn.setRequestProperty("Range", "bytes=0-65535");
                conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.1");
                conn.setRequestProperty("Accept-Language", IosgramConfig.isRussian() ? "ru,en;q=0.8" : "en;q=0.9");
                final int code = conn.getResponseCode();
                res.statusCode = code;
                res.finalUrl = current;
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    final String loc = conn.getHeaderField("Location");
                    if (TextUtils.isEmpty(loc)) {
                        httpSucceeded = true;
                        break;
                    }
                    final String next = new java.net.URI(current).resolve(loc.trim()).toString();
                    if (next.equals(current)) {
                        httpSucceeded = true;
                        break;
                    }
                    res.redirectChain.add(next);
                    current = next;
                    res.finalUrl = next;
                    continue;
                }
                final String ct = conn.getContentType();
                res.contentType = ct == null ? "" : ct.trim();
                final String cl = conn.getHeaderField("Content-Length");
                if (!TextUtils.isEmpty(cl)) {
                    try { res.contentLength = Long.parseLong(cl.trim()); } catch (Throwable ignore) {}
                }
                final String ctLow = res.contentType.toLowerCase(Locale.US);
                res.binaryDownload = ctLow.contains("android.package-archive")
                    || ctLow.contains("octet-stream")
                    || ctLow.contains("x-msdownload")
                    || ctLow.contains("x-dosexec");
                if (ctLow.isEmpty() || ctLow.startsWith("text/") || ctLow.contains("html") || ctLow.contains("xml") || ctLow.contains("json")) {
                    java.io.InputStream is = null;
                    try {
                        is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
                    } catch (Throwable ignore) {
                        is = conn.getErrorStream();
                    }
                    if (is != null) {
                        try (java.io.InputStream in = new java.io.BufferedInputStream(is)) {
                            final java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                            final byte[] buf = new byte[4096];
                            int n;
                            while ((n = in.read(buf)) > 0) {
                                bos.write(buf, 0, n);
                                if (bos.size() >= 65536) break;
                            }
                            final String html = bos.toString("UTF-8");
                            res.title = cleanHtmlInline(extractTag(html, "title"));
                            res.description = cleanHtmlInline(extractMeta(html, "description"));
                            if (res.description.isEmpty()) res.description = cleanHtmlInline(extractMeta(html, "og:description"));
                            if (res.title.isEmpty()) res.title = cleanHtmlInline(extractMeta(html, "og:title"));
                            res.siteName = cleanHtmlInline(extractMeta(html, "og:site_name"));
                            if (maxTextChars > 0) {
                                res.textSnippet = stripHtmlToText(html, maxTextChars);
                            }
                        }
                    }
                }
                httpSucceeded = true;
                break;
            } catch (Throwable e) {
                res.error = e.getClass().getSimpleName();
                break;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

        // Fallback via Telegram's server-side web preview when direct HTTP cannot reach the host
        if (!httpSucceeded && !res.blockedPrivate) {
            try {
                final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
                final org.telegram.tlgen.TLGen_WebPage[] wpRef = new org.telegram.tlgen.TLGen_WebPage[1];
                final org.telegram.tlgen.TLMethod_messages_getWebPage req = new org.telegram.tlgen.TLMethod_messages_getWebPage();
                req.url = res.finalUrl;
                req.hash = 0;
                org.telegram.tgnet.ConnectionsManager.getInstance(account).sendRequest((org.telegram.tgnet.TLMethod<?>) req, (resp, err) -> {
                    if (resp instanceof org.telegram.tlgen.TLGen_messages_WebPage) {
                        wpRef[0] = ((org.telegram.tlgen.TLGen_messages_WebPage) resp).webpage;
                    } else if (resp instanceof org.telegram.tlgen.TLGen_WebPage) {
                        wpRef[0] = (org.telegram.tlgen.TLGen_WebPage) resp;
                    }
                    latch.countDown();
                });
                if (latch.await(8, java.util.concurrent.TimeUnit.SECONDS) && wpRef[0] != null) {
                    final org.telegram.tlgen.TLGen_WebPage wp = wpRef[0];
                    if (!TextUtils.isEmpty(wp.title) || !TextUtils.isEmpty(wp.description) || !TextUtils.isEmpty(wp.site_name)) {
                        res.viaTelegram = true;
                        res.siteName = wp.site_name == null ? "" : wp.site_name.trim();
                        res.title = wp.title == null ? "" : wp.title.trim();
                        res.description = wp.description == null ? "" : wp.description.trim();
                        if (!TextUtils.isEmpty(wp.url)) res.finalUrl = wp.url.trim();
                        res.error = "";
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        return res;
    }

    private static String extractTag(String html, String tag) {
        final Matcher m = Pattern.compile("(?is)<" + tag + "[^>]*>(.*?)</" + tag + ">").matcher(html);
        return m.find() ? m.group(1) : "";
    }

    private static String extractMeta(String html, String nameOrProp) {
        final String q = Pattern.quote(nameOrProp);
        final Matcher m1 = Pattern.compile("(?is)<meta[^>]+(?:name|property)=[\"']" + q + "[\"'][^>]+content=[\"'](.*?)[\"'][^>]*>").matcher(html);
        if (m1.find()) return m1.group(1);
        final Matcher m2 = Pattern.compile("(?is)<meta[^>]+content=[\"'](.*?)[\"'][^>]+(?:name|property)=[\"']" + q + "[\"'][^>]*>").matcher(html);
        return m2.find() ? m2.group(1) : "";
    }

    private static String cleanHtmlInline(String s) {
        if (TextUtils.isEmpty(s)) return "";
        String out = s.replaceAll("(?is)<[^>]+>", " ")
            .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
            .replaceAll("\\s+", " ").trim();
        return out.length() > 320 ? out.substring(0, 320) + "..." : out;
    }

    private static String stripHtmlToText(String html, int maxChars) {
        if (TextUtils.isEmpty(html)) return "";
        String s = html.replaceAll("(?is)<(script|style|noscript|svg|head)[^>]*>.*?</\\1>", " ");
        s = s.replaceAll("(?is)<br\\s*/?>|</(p|div|li|h[1-6]|tr)>", "\n");
        s = s.replaceAll("(?is)<[^>]+>", " ");
        s = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ");
        s = s.replaceAll("[ \\t\\x0B\\f\\r]+", " ").replaceAll("\\n{3,}", "\n\n").trim();
        return s.length() > maxChars ? s.substring(0, maxChars) + "..." : s;
    }

    // ---- Telegram 13.4.6 + iOSgram compact knowledge base for the LLM system prompt ----

    public static String compactKnowledgeBase() {
        return "iOSgram " + IosgramConfig.STAGE + " (based on Telegram Android " + IosgramConfig.UPSTREAM_VERSION + ") built-in capabilities:\n"
            + "1) Privacy & Chat: Ghost mode (hide read receipts, online, typing, story views), keep deleted messages, edit history diff, hidden chats, chat menu customization, AdBlock, anonymize PII, safe URL/phishing check (`/check <url>` — URL heuristics + redirect expansion + safe read-only title/status preview with Telegram web-preview fallback, no JS/cookies, no private IPs; note: not backed by Google Safe Browsing or VirusTotal).\n"
            + "2) Look & Feel: iOS-style UI, Profile v2, Material/Glass effects, lowercase UI (lapslok), custom app icons, accent colors, full .attheme generator (overriding all 880+ ThemeColors keys), theme from image, custom chat folders/tabs, hide stories, channel news feed.\n"
            + "3) Network: Built-in WS-Proxy (several modes), ByeDPI bypass, external HTTP proxy for music/AI, update checker.\n"
            + "4) Music & Media: My Music library with 7 providers (YouTube, YouTube Music, SoundCloud, Yandex Music, VK Music, Audius, Bandcamp), MP3 ID3v2.3 tag/cover rewriter, audio trim & speed (slowed/nightcore), song.link lookup, lyrics lookup, 9:16 track story card, story banner slicer (3x1/3x2/3x3/2x1, 1080x1920, visible 4:5 tile 1080x1350, 285px blur margins, ~17px gap, right-to-left order), collages, photos-to-PDF, watermarks, ML Kit background removal, QR create/scan, video-to-round video note (no forward tag), local link downloader `/dl <url>` (no Cobalt required for: Telegram `t.me` posts via MTProto unless `noforwards`, YouTube/YT Music audio AND video with local MediaMuxer, SoundCloud, Audius, Bandcamp, VK/Yandex Music when token is set in Music Sources [VK without token also tries public og:title cross-lookup], VK Video, X/Twitter public embed, TikTok/Instagram public embed, Reddit with audio, Pinterest, direct `.mp4`/`.mp3`/image links; note: in Russia YouTube/X/Instagram/TikTok/SoundCloud may require ByeDPI or VPN, TikTok/Instagram can still block with captcha/login wall, and optional self-hosted Cobalt URL is available in AI Settings).\n"
            + "5) Stickers, Quotes & Memes: Direct MTProto sticker & custom emoji pack creation/addition (no @Stickers needed), static 512x512/100x100 WebP, animated WebM (<=255KB sticker, <=64KB emoji, <=3s) from video/text/photo via WebmEncoder, sticker/emoji export & ZIP, quote cards (Telegram iOS bubble, gold card, poster 9:16, paper) with real sender avatars, meme/demotivator maker with bundled Cyrillic fonts.\n"
            + "6) Posts, Widgets & Telegram 13.4.6 features: Channel post builder (real Telegram entities: bold, italic, underline, strike, spoiler, code, pre, text_url, regular & collapsed blockquote), native polls/quizzes (multiple choice, public/anonymous, open answers, shuffle, hide results, explanation), native todo checklists, HD iOS table images or monospace tables, scheduled & silent sends, Telegram Bot API 10.4 HTML widgets (HTMLBubbles: 1 HTML <=32KB, <=4KB zlib level 9, no network/inputs/iframes, QuickJS sandbox; note: in Bot API 10.4 production, sendWidget works only in private chats with the user's bot (after /start) and widgets automatically have protected content / cannot be forwarded; offer local preview, .html export, or PNG card).\n"
            + "7) Speech, Stats & Reminders: Offline Vosk transcription (RU/EN), voice-to-post/task, chat stats (/stats), Year in Review / Wrapped (weekly/monthly/yearly recaps with separate or shared AI keys), scheduled reminders in Saved Messages, countdowns to dates (e.g. New Year, birthdays) with reminder schedules and cards, unread chat digest, search & export assistant history, quick AI rewrite helper inside chat input (long-press Send).\n"
            + "8) AI & Platform limits (strict Android/iOSgram facts): "
            + "User ID & approximate join date: built into iOSgram (`IosgramAccountAge`) — hold `@username` in any profile to view ID and approximate month/year (toggle in Features -> ID and join date); when the user asks about their own join date/ID, read the exact value from `[Context: ...]` and state honestly that it is an estimate by `user_id` (exact day and first IP/device are NOT exposed in Telegram Android/iOSgram). "
            + "Export Telegram data: does NOT exist in iOSgram or Telegram Android (NOT under Privacy & Security); it is available ONLY in Telegram Desktop on PC (Settings -> Advanced -> Export Telegram data), and it does NOT contain a first IP or `account_export.html`. "
            + "`@SpamBot` is for checking account restrictions/spam status — do not claim it gives a registration date. "
            + "User MTProto accounts cannot attach inline URL/reaction buttons to channel posts (suggest @ControllerBot or a custom admin bot), cannot use native HTML tables inside text messages (suggest monospace pre or HD image table), cannot send Telegram HTMLBubbles directly from a user account, and cannot post custom emoji in others' chats without Telegram Premium. For diagnostics: the APK does not bundle raw .java source files, so you inspect crash logs, stack traces, settings snapshot, and the module map.";
    }
}
