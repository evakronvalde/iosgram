package org.telegram.ui.iosgram.assistant;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramDeleted;
import org.telegram.ui.iosgram.IosgramEditHistory;
import org.telegram.ui.iosgram.IosgramLangCustomizer;
import org.telegram.ui.iosgram.IosgramLangCustomizerActivity;
import org.telegram.ui.iosgram.IosgramSheet;
import org.telegram.ui.iosgram.IosgramStatsSheet;
import org.telegram.ui.iosgram.assistant.IosgramAssistantEngine.Host;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.ActionButton;
import org.telegram.ui.iosgram.assistant.IosgramAssistantModels.Message;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.telegram.tlgen.*;

/**
 * Modular v2 command & button dispatcher for the {@code iOSgram} assistant.
 *
 * <p>Covers: API key & Wrapped guides, crash-log diagnostics, sticker & custom-emoji pack creation,
 * quotes, memes, channel post builder, Telegram HTML widgets, full {@code .attheme} themes,
 * reminders & countdowns, QR generate/scan, collages, PDF, watermarks, audio trim/speed, video-to-round,
 * link downloader & {@code song.link}, URL safety check, unread/deleted/edit-history digests,
 * chat stats, custom AI styles, {@code /imagine}, {@code /new}, {@code /usage}, and history export.
 */
final class IosgramAssistantV2Actions {

    private final IosgramAssistantEngine engine;
    private final Host host;

    IosgramAssistantV2Actions(IosgramAssistantEngine engine, Host host) {
        this.engine = engine;
        this.host = host;
    }

    // ---- Morning local card (0 AI tokens, optional) ----

    void maybePostMorningCard() {
        if (!IosgramAssistantConfig.morningCardEnabled()) return;
        final String today = IosgramAssistantReminders.todayKey();
        if (today.equals(IosgramAssistantConfig.lastMorningCardDay())) return;
        IosgramAssistantConfig.setLastMorningCardDay(today);

        final int acc = host.getAccount();
        final ArrayList<TLGen_Dialog> dialogs = MessagesController.getInstance(acc).getAllDialogs();
        int unreadChats = 0;
        int unreadMsgs = 0;
        if (dialogs != null) {
            for (TLGen_Dialog d : dialogs) {
                if (d != null && d.unread_count > 0
                        && !DialogObject.isEncryptedDialog(d.id)
                        && !IosgramAssistantDialog.isAssistant(d.id)
                        && !MessagesController.getInstance(acc).isDialogMuted(d.id, 0)) {
                    unreadChats++;
                    unreadMsgs += d.unread_count;
                }
            }
        }
        final ArrayList<IosgramAssistantReminders.Countdown> cds = IosgramAssistantReminders.listCountdowns();
        if (unreadMsgs == 0 && cds.isEmpty()) return;

        final StringBuilder sb = new StringBuilder("**").append(IosgramConfig.t("Доброе утро! Сводка дня", "Good morning! Daily brief")).append("**\n\n");
        if (unreadMsgs > 0) {
            sb.append("- ").append(IosgramConfig.t("Непрочитано (со звуком): ", "Unread (unmuted): "))
                .append("**").append(unreadMsgs).append("** (").append(unreadChats).append(" ")
                .append(IosgramConfig.t("чатов", "chats")).append(")\n");
        }
        int shown = 0;
        for (IosgramAssistantReminders.Countdown c : cds) {
            final int left = c.daysLeft();
            if (left >= 0 && shown < 4) {
                sb.append("- **").append(c.title).append("**: ")
                    .append(left == 0 ? IosgramConfig.t("сегодня!", "today!")
                        : IosgramConfig.t("осталось " + IosgramAssistantReminders.formatDaysRu(left), left + " day(s) left"))
                    .append("\n");
                shown++;
            }
        }
        final Message m = Message.bot(sb.toString().trim());
        m.providerTag = IosgramConfig.t("Локально", "Local");
        m.addRow(
            ActionButton.of(IosgramConfig.t("Непрочитанные", "Unread"), "send_cmd", "/unread"),
            ActionButton.of(IosgramConfig.t("Отсчёты", "Countdowns"), "send_cmd", "/countdown")
        );
        host.addMessage(m);
    }

    // ---- Slash commands ----

    boolean handleSlash(String cmd, String arg) {
        switch (cmd) {
            case "/help":
            case "/start":
                postHelp();
                return true;
            case "/keys":
            case "/api":
            case "/guide":
                postApiKeysHub(arg);
                return true;
            case "/wrapped":
            case "/recap":
                postWrappedGuide();
                return true;
            case "/crash":
            case "/crashlog":
            case "/bug":
                postCrashAnalysis();
                return true;
            case "/new":
                resetContext();
                return true;
            case "/usage":
            case "/tokens":
                postUsage();
                return true;
            case "/export":
                exportHistory();
                return true;
            case "/search":
                if (arg.isEmpty()) {
                    host.promptTextInput(IosgramConfig.t("Поиск по истории", "Search history"), IosgramConfig.t("Слово или фраза...", "Word or phrase..."), this::runSearch);
                } else {
                    runSearch(arg);
                }
                return true;
            case "/sticker":
            case "/stickers":
                openStickerHub(arg, false);
                return true;
            case "/emoji":
                openStickerHub(arg, true);
                return true;
            case "/quote":
            case "/q":
                runQuoteCommand(arg, "bubble_dark");
                return true;
            case "/meme":
                runMemeCommand(arg, "classic");
                return true;
            case "/post":
            case "/poll":
            case "/todo":
            case "/table":
                openPostBuilder(arg);
                return true;
            case "/widget":
            case "/widgets":
                handleWidgetCommand(arg);
                return true;
            case "/theme":
            case "/themes":
                handleThemeCommand(arg);
                return true;
            case "/lang":
            case "/language":
            case "/strings":
            case "/язык":
            case "/строки":
                handleLangCommand(arg);
                return true;
            case "/remind":
            case "/reminder":
                handleReminderCommand(arg, false);
                return true;
            case "/countdown":
            case "/days":
                handleCountdownCommand(arg);
                return true;
            case "/qr":
                handleQrCommand(arg);
                return true;
            case "/collage":
                runCollage(arg.isEmpty() ? "" : arg);
                return true;
            case "/pdf":
                runPhotosToPdf();
                return true;
            case "/watermark":
            case "/wm":
                runWatermark(arg, false);
                return true;
            case "/round":
                runVideoToRound();
                return true;
            case "/dl":
            case "/download":
                handleDownload(arg, false);
                return true;
            case "/songlink":
            case "/music":
                handleSongLink(arg);
                return true;
            case "/check":
            case "/safe":
                handleUrlCheck(arg);
                return true;
            case "/unread":
                postUnreadDigest();
                return true;
            case "/deleted":
                postDeletedDigest();
                return true;
            case "/edits":
                postEditsDigest();
                return true;
            case "/stats":
                openStatsPicker();
                return true;
            case "/styles":
                postCustomStyles();
                return true;
            case "/imagine":
            case "/draw":
                handleImagine(arg);
                return true;
            case "/trim":
                handleAudioTrim(arg);
                return true;
            case "/speed":
                handleAudioSpeed(arg);
                return true;
            case "/cutout":
                runCutout(null);
                return true;
            default:
                return false;
        }
    }

    // ---- Natural language zero-token routing (runs before LLM) ----

    boolean handleNatural(String text, String low) {
        if ((low.contains("api") || low.contains("апи") || low.contains("ключ"))
            && (low.contains("как ") || low.contains("где ") || low.contains("получ") || low.contains("настро") || low.contains("гайд") || low.contains("инструкц"))) {
            if (low.contains("итог") || low.contains("wrapped") || low.contains("враппед") || low.contains("статистик")) {
                postWrappedGuide();
            } else if (low.contains("gemini") || low.contains("джемин")) {
                postApiKeysHub(IosgramAssistantConfig.P_GEMINI);
            } else if (low.contains("openrouter") || low.contains("опенроутер")) {
                postApiKeysHub(IosgramAssistantConfig.P_OPENROUTER);
            } else if (low.contains("groq") || low.contains("грок")) {
                postApiKeysHub(IosgramAssistantConfig.P_GROQ);
            } else if (low.contains("cloudflare") || low.contains("клаудфле")) {
                postApiKeysHub(IosgramAssistantConfig.P_CLOUDFLARE);
            } else if (low.contains("z.ai") || low.contains("glm")) {
                postApiKeysHub(IosgramAssistantConfig.P_ZAI);
            } else {
                postApiKeysHub("");
            }
            return true;
        }
        if ((low.contains("итог") && (low.contains("год") || low.contains("wrapped"))) && (low.contains("подключ") || low.contains("ключ") || low.contains("помог") || low.contains("как "))) {
            postWrappedGuide();
            return true;
        }
        if (low.startsWith("напомни") || low.startsWith("remind me") || low.startsWith("remind ")) {
            handleReminderCommand(text, false);
            return true;
        }
        if (low.contains("сколько дней до") || low.startsWith("отсчет") || low.startsWith("отсчёт") || low.startsWith("countdown")) {
            handleCountdownCommand(text);
            return true;
        }
        final boolean conversational = IosgramAssistantConfig.hasAnyAiConfigured() && engine.isConversationalOrQuestion(text, low);
        if (!conversational && (low.contains("краш") || low.contains("вылетает") || low.contains("вылетел") || low.contains("crash"))
            && (low.contains("лог") || low.contains("проверь") || low.contains("разбер") || low.contains("отчет") || low.contains("отчёт"))) {
            postCrashAnalysis();
            return true;
        }
        final boolean mentionsThemeWord = low.matches("(?iu).*?(?:^|[\\s,.!?:;])тем[ауеыой]?(?:$|[\\s,.!?:;]).*") || low.contains("theme") || low.contains("attheme");
        if (!conversational && mentionsThemeWord && (low.contains("сделай") || low.contains("создай") || low.contains("make") || low.contains("create") || low.contains("перекрас"))) {
            final String preset = IosgramAssistantThemeGen.detectOfflinePreset(low);
            if (preset != null) {
                buildAndPostTheme(IosgramAssistantThemeGen.ThemeSpec.preset(preset));
                return true;
            }
            if (IosgramAssistantConfig.hasAnyAiConfigured()) {
                requestAiTheme(text);
                return true;
            }
            handleThemeCommand("");
            return true;
        }
        final boolean mentionsAppLang = low.contains("язык") || low.contains("локализац") || low.contains("langpack") || low.contains("language")
            || low.contains("интерфейс") || low.contains("перевод приложен") || low.contains("строк приложен") || low.contains("строку приложен") || low.contains("надпис");
        if (!conversational && mentionsAppLang
            && (low.contains("сделай") || low.contains("измени") || low.contains("поменя") || low.contains("замен") || low.contains("редактир") || low.contains("найд") || low.contains("экспорт") || low.contains("edit") || low.contains("change") || low.contains("replace") || low.contains("find"))) {
            if (low.contains("найд") || low.contains("find")) {
                final String q = text.replaceFirst("(?iu)^.*?(?:найд[иь]|find)\\s+(?:строк[уи]|надпис[ьи]|string)?\\s*", "").trim();
                handleLangCommand(q.isEmpty() ? "" : "find " + q);
                return true;
            }
            if (low.contains("экспорт") || low.contains("export")) {
                runLangExport(low.contains("json") ? "json" : (low.contains("весь") || low.contains("полн") || low.contains("full") ? "xml_full" : "xml"));
                return true;
            }
            if (low.contains("стил") || low.contains("style") || low.contains("пират") || low.contains("кибер") || low.contains("мил") || low.contains("гопн") || low.contains("мем")) {
                requestAiLangStyle(text, "core", 0);
                return true;
            }
            handleLangCommand("");
            return true;
        }
        if (!conversational && (low.contains("виджет") || low.contains("widget")) && (low.contains("сделай") || low.contains("создай") || low.contains("html") || low.contains("make") || low.contains("шаблон"))) {
            handleWidgetCommand(text);
            return true;
        }
        if (low.startsWith("qr ") || low.startsWith("кьюар ")) {
            handleQrCommand(text.substring(text.indexOf(' ') + 1).trim());
            return true;
        }
        if (!conversational && (low.contains("скачай") || low.contains("загрузи") || low.contains("выгрузи") || low.contains("download"))) {
            final String u = IosgramAssistantFonts.extractFirstUrl(text);
            if (!TextUtils.isEmpty(u)) {
                handleDownload(u, low.contains("аудио") || low.contains("mp3") || low.contains("музык") || low.contains("audio"));
                return true;
            }
        }
        return false;
    }

    // ---- Button actions ----

    private boolean handleAction(String action, String payload) {
        return handleAction(ActionButton.of("", action, payload));
    }

    boolean handleAction(ActionButton btn) {
        if (btn == null || TextUtils.isEmpty(btn.action)) return false;
        final String act = btn.action;
        final String p = btn.payload == null ? "" : btn.payload;
        switch (act) {
            case "send_cmd":
                engine.handleUserSend(p, null);
                return true;
            case "retry_ai":
                engine.retryLastAi();
                return true;
            case "cancel_ai":
                engine.cancelActiveAi();
                return true;
            case "key_guide":
                postApiKeysHub(p);
                return true;
            case "copy_keys_to_wrapped": {
                final int n = IosgramAssistantConfig.copyOwnKeysToWrapped();
                host.showToast(n > 0
                    ? IosgramConfig.t("Скопировано ключей: " + n + ". ИИ в Итогах включён!", "Copied " + n + " key(s). Wrapped AI enabled!")
                    : IosgramConfig.t("В боте пока нет сохранённых ключей.", "No saved bot keys to copy."));
                return true;
            }
            case "copy_wrapped_to_bot": {
                final int n = IosgramAssistantConfig.copyWrappedKeysToOwn();
                host.refreshHeader();
                host.showToast(n > 0
                    ? IosgramConfig.t("Скопировано из Итогов: " + n, "Copied from Wrapped: " + n)
                    : IosgramConfig.t("В Итогах года нет ключей.", "No Wrapped keys found."));
                return true;
            }
            case "crash_ai": {
                final IosgramAssistantGuides.CrashAnalysis ca = IosgramAssistantGuides.analyzeCrashLogs();
                final String prompt = IosgramConfig.t(
                    "Разбери этот краш-лог / лог iOSgram простым языком: что случилось, какой модуль виноват, что попробовать пользователю, и задай 2-3 уточняющих вопроса.\n\n",
                    "Explain this iOSgram crash log in plain language: likely cause, module, steps to try, and 2-3 follow-up questions.\n\n"
                ) + ca.safeBugReport;
                engine.askAiPublic(prompt, null);
                return true;
            }
            case "crash_copy": {
                final IosgramAssistantGuides.CrashAnalysis ca = IosgramAssistantGuides.analyzeCrashLogs();
                host.copyText(ca.safeBugReport);
                host.showToast(IosgramConfig.t("Безопасный баг-репорт скопирован (ключи скрыты).", "Safe bug report copied."));
                return true;
            }
            case "crash_clear":
                org.telegram.ui.iosgram.IosgramCrashLog.clearSavedReport();
                host.showToast(IosgramConfig.t("Краш-лог очищен.", "Crash log cleared."));
                return true;
            case "reset_context":
                resetContext();
                return true;
            case "reset_usage":
                IosgramAssistantConfig.resetAiUsage();
                host.showToast(IosgramConfig.t("Счётчик сброшен.", "Counter reset."));
                return true;
            case "open_post":
                openPostBuilder(p);
                return true;
            case "theme_preset":
                buildAndPostTheme(IosgramAssistantThemeGen.ThemeSpec.preset(p));
                return true;
            case "theme_apply": {
                final JSONObject jo = parseJson(p);
                final File f = new File(jo.optString("path"));
                final boolean ok = IosgramAssistantThemeGen.applyTheme(f, jo.optString("name", "iOSgram Theme"), false);
                host.showToast(ok ? IosgramConfig.t("Тема применена! Нажми «Откатить», если хочешь вернуть.", "Theme applied!") : IosgramConfig.t("Не удалось применить тему.", "Failed to apply theme."));
                return true;
            }
            case "theme_revert":
                host.showToast(IosgramAssistantThemeGen.revertPreviousTheme()
                    ? IosgramConfig.t("Предыдущая тема возвращена.", "Previous theme restored.")
                    : IosgramConfig.t("Нет сохранённой предыдущей темы.", "No previous theme saved."));
                return true;
            case "lang_hub":
                postLangHub();
                return true;
            case "lang_find_prompt":
                host.promptTextInput(
                    IosgramConfig.t("Поиск по всем строкам", "Search all strings"),
                    IosgramConfig.t("Введи слово или ключ (например: В сети, Online, @Common.Edit)", "Enter text or key (e.g. Online, Typing, @Common.Edit)"),
                    q -> runLangFind(q)
                );
                return true;
            case "lang_set_prompt":
                host.promptTextInput(
                    IosgramConfig.t("Изменить строку", "Edit string"),
                    IosgramConfig.t("Формат: ключ или текст = новое значение (например: В сети = Тут)", "Format: key or text = new value (e.g. Online = Here)"),
                    raw -> handleLangCommand("set " + raw)
                );
                return true;
            case "lang_set_key": {
                final JSONObject jo = parseJson(p);
                final String key = jo.optString("k", p);
                final String cur = IosgramLangCustomizer.getCustom(key);
                final String base = jo.optString("v", IosgramLangCustomizer.resolveBaseDefault(key));
                final String shown = TextUtils.isEmpty(cur) ? base : cur;
                host.promptTextInput(
                    IosgramConfig.t("Новое значение для ", "New value for ") + key,
                    IosgramConfig.t("Сейчас: ", "Current: ") + (shown.length() > 60 ? shown.substring(0, 57) + "..." : shown),
                    nv -> runLangSet(key, nv)
                );
                return true;
            }
            case "lang_reset_key":
                runLangSet(p, "");
                return true;
            case "lang_replace_prompt":
                host.promptTextInput(
                    IosgramConfig.t("Заменить везде", "Replace everywhere"),
                    IosgramConfig.t("Формат: что => на что (например: сообщение => письмо)", "Format: find => replace (e.g. message => note)"),
                    raw -> handleLangCommand("replace " + raw)
                );
                return true;
            case "lang_presets_menu":
                postLangPresetsMenu();
                return true;
            case "lang_preset":
                runLangPreset(p);
                return true;
            case "lang_style_prompt":
                host.promptTextInput(
                    IosgramConfig.t("Стиль языка через ИИ", "AI language style"),
                    IosgramConfig.t("Опиши стиль (например: пиратский, вежливый, киберпанк, лаконичный)", "Describe style (e.g. pirate, cyberpunk, concise, formal)"),
                    desc -> requestAiLangStyle(desc, TextUtils.isEmpty(p) ? "core" : p, 0)
                );
                return true;
            case "lang_style_batch": {
                final JSONObject jo = parseJson(p);
                requestAiLangStyle(jo.optString("style", ""), jo.optString("scope", "core"), jo.optInt("offset", 0));
                return true;
            }
            case "lang_export":
                runLangExport(p);
                return true;
            case "lang_import_file":
                runLangImport(new File(p));
                return true;
            case "lang_install_xml": {
                final File f = new File(p);
                final boolean ok = IosgramAssistantLangGen.applyAsLocalTelegramPack(f, host.getAccount());
                if (ok) applyAndRefreshLang();
                host.showToast(ok
                    ? IosgramConfig.t("Языковой пакет установлен в Telegram!", "Language pack installed in Telegram!")
                    : IosgramConfig.t("Не удалось применить XML (нужны LanguageName/LanguageCode).", "Failed to install XML (LanguageName/LanguageCode required)."));
                return true;
            }
            case "lang_list":
                postLangList();
                return true;
            case "lang_toggle": {
                final boolean next = !IosgramLangCustomizer.isEnabled();
                IosgramLangCustomizer.setEnabled(next);
                applyAndRefreshLang();
                host.showToast(next ? IosgramConfig.t("Свой язык включён", "Custom language enabled")
                    : IosgramConfig.t("Свой язык выключен", "Custom language disabled"));
                return true;
            }
            case "lang_apply_pending": {
                final String fname = p.trim();
                final File dir = IosgramAssistantConfig.mediaDir();
                final File pf = (dir != null && fname.startsWith("lang_pending_") && fname.endsWith(".json") && !fname.contains("/") && !fname.contains("\\"))
                    ? new File(dir, fname) : null;
                if (pf == null || !pf.isFile()) {
                    host.showToast(IosgramConfig.t("Черновик правок не найден.", "Pending edits file not found."));
                    return true;
                }
                final Message pend = pendingMsg(IosgramConfig.t("Применяю правки языка...", "Applying language edits..."));
                IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
                    final StringBuilder sb = new StringBuilder();
                    try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(new java.io.FileInputStream(pf), "UTF-8"))) {
                        String ln;
                        while ((ln = br.readLine()) != null) sb.append(ln).append('\n');
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                    final LinkedHashMap<String, String> map = IosgramAssistantLangGen.parseJsonMap(sb.toString());
                    final IosgramAssistantLangGen.ApplyReport rep;
                    final String title;
                    if (map.containsKey("__find") && map.containsKey("__replace")) {
                        final String f = map.get("__find");
                        final String r = map.get("__replace");
                        final boolean ic = !"false".equalsIgnoreCase(map.get("__ignoreCase"));
                        rep = IosgramAssistantLangGen.replaceAll(f, r, ic);
                        title = IosgramConfig.t("Замена **«" + f + "» -> «" + r + "»** выполнена.", "Replaced **\"" + f + "\" -> \"" + r + "\"**.");
                    } else {
                        rep = IosgramAssistantLangGen.applyMap(map, true, false);
                        title = IosgramConfig.t("Правки от ИИ применены.", "AI language edits applied.");
                    }
                    pf.delete();
                    AndroidUtilities.runOnUIThread(() -> postLangReport(pend, rep, title));
                });
                return true;
            }
            case "lang_cancel_pending": {
                final String fname = p.trim();
                final File dir = IosgramAssistantConfig.mediaDir();
                if (dir != null && fname.startsWith("lang_pending_") && fname.endsWith(".json") && !fname.contains("/") && !fname.contains("\\")) {
                    new File(dir, fname).delete();
                }
                host.showToast(IosgramConfig.t("Правки языка отменены.", "Language edits cancelled."));
                return true;
            }
            case "lang_undo": {
                final Message pend = pendingMsg(IosgramConfig.t("Откатываю изменения языка...", "Restoring previous language..."));
                IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
                    final int n = IosgramLangCustomizer.restoreUndoSnapshot();
                    AndroidUtilities.runOnUIThread(() -> {
                        pend.isPending = false;
                        if (n < 0) {
                            pend.text = IosgramConfig.t("Нет сохранённого снимка для отката.", "No undo snapshot available.");
                        } else {
                            applyAndRefreshLang();
                            pend.text = IosgramConfig.t("Откат выполнен! Активных правок: **" + IosgramLangCustomizer.customCount() + "**.",
                                "Restored! Active overrides: **" + IosgramLangCustomizer.customCount() + "**.");
                        }
                        host.updateMessage(pend);
                    });
                });
                return true;
            }
            case "lang_reset_all": {
                IosgramLangCustomizer.saveUndoSnapshot();
                IosgramLangCustomizer.resetAll();
                applyAndRefreshLang();
                host.showToast(IosgramConfig.t("Все правки языка сброшены.", "All language edits reset."));
                return true;
            }
            case "lang_open_ui": {
                final BaseFragment frag = host.getFragment();
                if (frag != null) frag.presentFragment(new IosgramLangCustomizerActivity());
                return true;
            }
            case "widget_tpl":
                postWidgetCard(IosgramAssistantWidgets.template(p), p);
                return true;
            case "widget_preview": {
                final String html = readTextFileOrRaw(p);
                final BaseFragment frag = host.getFragment();
                if (frag != null && frag.getParentActivity() != null) {
                    IosgramAssistantWidgets.showPreviewSheet(frag.getParentActivity(), html, () -> {
                        if (!TextUtils.isEmpty(IosgramAssistantWidgets.lastSnapshotFile)) {
                            postImageResult(IosgramAssistantWidgets.lastSnapshotFile, IosgramConfig.t("PNG-карточка виджета готова.", "Widget PNG card ready."), false);
                        }
                    });
                }
                return true;
            }
            case "widget_minify": {
                final String html = readTextFileOrRaw(p);
                postWidgetCard(IosgramAssistantWidgets.minify(html), "minified");
                return true;
            }
            case "widget_send_bot": {
                final String html = readTextFileOrRaw(p);
                final String token = IosgramAssistantConfig.getWidgetBotToken();
                if (TextUtils.isEmpty(token)) {
                    host.promptTextInput(IosgramConfig.t("Токен бота @BotFather", "@BotFather bot token"), "123456:ABC...", tok -> {
                        if (TextUtils.isEmpty(tok)) return;
                        IosgramAssistantConfig.setWidgetBotToken(tok.trim());
                        sendWidgetViaBot(tok.trim(), html);
                    });
                } else {
                    sendWidgetViaBot(token, html);
                }
                return true;
            }
            case "quote_style": {
                final JSONObject jo = parseJson(p);
                runQuoteCommand(jo.optString("text"), jo.optString("style", "bubble_dark"));
                return true;
            }
            case "sticker_make": {
                final JSONObject jo = parseJson(p);
                makeStaticSticker(jo.optString("path"), jo.optBoolean("emoji"), jo.optBoolean("cutout"), jo.optBoolean("outline"), jo.optBoolean("round", true));
                return true;
            }
            case "sticker_anim_text": {
                final JSONObject jo = parseJson(p);
                makeAnimatedTextSticker(jo.optString("text"), jo.optString("font", "impact"), jo.optString("effect", "bounce"), jo.optBoolean("emoji"));
                return true;
            }
            case "sticker_anim_photo": {
                final JSONObject jo = parseJson(p);
                makeAnimatedPhotoSticker(jo.optString("path"), jo.optString("effect", "pulse"), jo.optBoolean("emoji"));
                return true;
            }
            case "sticker_anim_video": {
                final JSONObject jo = parseJson(p);
                makeAnimatedVideoSticker(jo.optString("path"), jo.optBoolean("emoji"), jo.optBoolean("circle"));
                return true;
            }
            case "sticker_publish": {
                final JSONObject jo = parseJson(p);
                promptPublishSticker(jo.optString("path"), jo.optBoolean("emoji"));
                return true;
            }
            case "sticker_text_prompt":
                host.promptTextInput(IosgramConfig.t("Текст для стикера", "Sticker text"), IosgramConfig.t("Например: ОК, ЛОЛ, СПАСИБО", "e.g. NICE!"), txt -> {
                    if (!TextUtils.isEmpty(txt)) postTextStickerOptions(txt.trim());
                });
                return true;
            case "meme_prompt": {
                final Message img = engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_IMAGE);
                if (img == null || TextUtils.isEmpty(img.mediaPath)) {
                    host.addMessage(Message.bot(IosgramConfig.t("Сначала прикрепи или перешли картинку, затем нажми «Мем» или напиши `/meme`.", "Send an image first, then tap Meme or type `/meme`.")));
                } else {
                    openMemeSheet(img.mediaPath, TextUtils.isEmpty(p) ? "classic" : p, "", "", null);
                }
                return true;
            }
            case "meme_edit": {
                final JSONObject jo = parseJson(p);
                openMemeSheet(jo.optString("path"), jo.optString("tpl", "classic"), jo.optString("top"), jo.optString("bot"), jo.optString("font"));
                return true;
            }
            case "meme_font_import": {
                final String slot = "times".equalsIgnoreCase(p) ? "times" : "impact";
                host.openFilePicker("*/*", "meme_font_pick", slot);
                return true;
            }
            case "meme_tpl": {
                final JSONObject jo = parseJson(p);
                final String newTpl = jo.optString("tpl", "classic");
                String curFont = jo.optString("font", "impact");
                if ("demotivator".equals(newTpl) && "impact".equals(curFont)) curFont = "times";
                else if (!"demotivator".equals(newTpl) && "times".equals(curFont)) curFont = "impact";
                renderMemeWith(jo.optString("path"), jo.optString("top"), jo.optString("bot"), newTpl, curFont);
                return true;
            }
            case "meme_font": {
                final JSONObject jo = parseJson(p);
                renderMemeWith(jo.optString("path"), jo.optString("top"), jo.optString("bot"), jo.optString("tpl", "classic"), jo.optString("font"));
                return true;
            }
            case "cutout_photo":
                runCutout(p);
                return true;
            case "qr_scan":
                runQrScan(p);
                return true;
            case "qr_accent":
                handleQrCommand(p);
                return true;
            case "wm_prompt":
                host.promptTextInput(IosgramConfig.t("Текст водяного знака", "Watermark text"), "@mychannel", txt -> {
                    if (!TextUtils.isEmpty(txt)) runWatermark(txt.trim(), "corner".equals(p));
                });
                return true;
            case "collage_layout":
                runCollage(p);
                return true;
            case "pdf_now":
                runPhotosToPdf();
                return true;
            case "video_to_round":
                runVideoToRound();
                return true;
            case "dl_url": {
                final JSONObject jo = parseJson(p);
                handleDownload(jo.optString("url"), jo.optBoolean("audio"));
                return true;
            }
            case "songlink_url":
                handleSongLink(p);
                return true;
            case "check_url":
                handleUrlCheck(p);
                return true;
            case "fetch_url_ai":
                engine.runFetchUrlForAi(p, "");
                return true;
            case "audio_trim_prompt":
                host.promptTextInput(IosgramConfig.t("Обрезать трек", "Trim track"), "0:15 - 0:45", this::handleAudioTrim);
                return true;
            case "audio_speed":
                handleAudioSpeed(p);
                return true;
            case "track_scope_cycle": {
                final String cur = IosgramAssistantConfig.trackEditScope();
                final String next = "both".equals(cur) ? "title" : ("title".equals(cur) ? "artist" : "both");
                IosgramAssistantConfig.setTrackEditScope(next);
                final String label = "title".equals(next) ? IosgramConfig.t("только название", "title only")
                    : ("artist".equals(next) ? IosgramConfig.t("только исполнитель", "artist only")
                    : IosgramConfig.t("название и исполнитель", "title & artist"));
                host.showToast(IosgramConfig.t("Стиль применяется: " + label, "Scope: " + label));
                return true;
            }
            case "banner_offset": {
                final JSONObject jo = parseJson(p);
                final float off = (float) jo.optDouble("y", 0.5);
                engine.runBannerWithOffset(jo.optString("path"), jo.optInt("cols", 3), jo.optInt("rows", 1),
                    jo.optString("mode", "blur"), off);
                return true;
            }
            case "banner_send_doc": {
                final JSONArray arr = parseJson(p).optJSONArray("paths");
                final ArrayList<String> list = new ArrayList<>();
                if (arr != null) for (int i = 0; i < arr.length(); i++) list.add(arr.optString(i));
                if (!list.isEmpty()) host.shareBannerBatch(list, true);
                return true;
            }
            case "cd_add_prompt":
                host.promptTextInput(IosgramConfig.t("Новый отсчёт", "New countdown"), IosgramConfig.t("31.12 Новый год  или  15.05 ДР", "2026-12-31 New Year"), this::handleCountdownCommand);
                return true;
            case "cd_card": {
                final IosgramAssistantReminders.Countdown cd = IosgramAssistantReminders.getCountdown(p);
                if (cd != null) {
                    IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
                        final File f = IosgramAssistantCreative.renderCountdownCard(cd);
                        AndroidUtilities.runOnUIThread(() -> {
                            if (f != null) postImageResult(f.getAbsolutePath(), "**" + cd.title + "**", false);
                        });
                    });
                }
                return true;
            }
            case "cd_sched":
            case "cd_sched_daily": {
                final IosgramAssistantReminders.Countdown cd = IosgramAssistantReminders.getCountdown(p);
                if (cd != null) {
                    final int n = IosgramAssistantReminders.scheduleCountdownMilestones(host.getAccount(), cd, "cd_sched_daily".equals(act));
                    host.showToast(n > 0
                        ? IosgramConfig.t("Запланировано напоминаний в Избранном: " + n, "Scheduled " + n + " reminder(s) in Saved Messages.")
                        : IosgramConfig.t("Новых этапов нет (или уже запланированы).", "No new milestones to schedule (already scheduled)."));
                }
                return true;
            }
            case "cd_del": {
                final boolean hadScheduled = IosgramAssistantReminders.removeCountdown(host.getAccount(), p);
                host.showToast(hadScheduled
                    ? IosgramConfig.t("Отсчёт и связанные отложенные напоминания удалены.", "Countdown and matching scheduled reminders deleted.")
                    : IosgramConfig.t("Отсчёт удалён.", "Countdown deleted."));
                handleCountdownCommand("");
                return true;
            }
            case "style_add_prompt":
                host.promptTextInput(IosgramConfig.t("Новый стиль ИИ", "New AI style"), IosgramConfig.t("Название | Инструкция (напр. Пират | Пиши как пират)", "Name | Instruction"), raw -> {
                    if (TextUtils.isEmpty(raw) || !raw.contains("|")) {
                        host.showToast(IosgramConfig.t("Укажи через | : Название | Инструкция", "Use format: Name | Instruction"));
                        return;
                    }
                    final String[] parts = raw.split("\\|", 2);
                    IosgramAssistantConfig.addCustomStyle(parts[0].trim(), parts[1].trim());
                    postCustomStyles();
                });
                return true;
            case "style_del":
                IosgramAssistantConfig.removeCustomStyle(p);
                postCustomStyles();
                return true;
            case "open_url":
                if (host.getFragment() != null && host.getFragment().getParentActivity() != null && !p.isEmpty()) {
                    Browser.openUrl(host.getFragment().getParentActivity(), p);
                }
                return true;
            case "open_stats":
                openStatsForDialog(Long.parseLong(p));
                return true;
            default:
                return false;
        }
    }

    // ---- AI tool tag parsing ----

    boolean handleAiToolTag(String tagName, String arg, String fullAiReply, Message targetMsg) {
        switch (tagName) {
            case "OPEN_KEYS":
                targetMsg.addRow(ActionButton.primary(IosgramConfig.t("Гайд по API-ключам", "API Key Guide"), "send_cmd", "/keys"));
                return true;
            case "OPEN_WRAPPED":
                targetMsg.addRow(ActionButton.primary(IosgramConfig.t("Помощь по Итогам года", "Wrapped AI Guide"), "send_cmd", "/wrapped"));
                return true;
            case "OPEN_CRASH":
                targetMsg.addRow(ActionButton.primary(IosgramConfig.t("Проверить крашлоги", "Check crash logs"), "send_cmd", "/crash"));
                return true;
            case "OPEN_POST":
                targetMsg.addRow(ActionButton.primary(IosgramConfig.t("Конструктор поста", "Post builder"), "open_post", fullAiReply));
                return true;
            case "CREATE_THEME":
                try {
                    final IosgramAssistantThemeGen.ThemeSpec spec = IosgramAssistantThemeGen.ThemeSpec.fromJson(new JSONObject(arg));
                    if (spec != null) {
                        buildAndPostTheme(spec);
                    } else {
                        host.addMessage(Message.bot(IosgramConfig.t("Не удалось разобрать JSON темы от ИИ (возможно, ответ обрезан). Попробуй ещё раз.", "Failed to parse AI theme JSON.")));
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                    host.addMessage(Message.bot(IosgramConfig.t("Не удалось разобрать JSON темы от ИИ (возможно, ответ обрезан). Попробуй ещё раз.", "Failed to parse AI theme JSON.")));
                }
                return true;
            case "CREATE_WIDGET": {
                final String html = extractHtmlFence(fullAiReply);
                if (!TextUtils.isEmpty(html)) {
                    postWidgetCard(html, "ai_widget");
                } else {
                    host.addMessage(Message.bot(IosgramConfig.t("ИИ не завершил HTML-блок виджета (возможно, ответ обрезан лимитом токенов). Напиши «продолжи» или попроси виджет компактнее.", "AI did not emit a complete HTML widget block (reply may have been truncated).")));
                }
                return true;
            }
            case "EDIT_LANG": {
                handleAiEditLang(arg, fullAiReply);
                return true;
            }
            default:
                return false;
        }
    }

    // ---- Feature implementations ----

    private void postHelp() {
        final Message m = Message.bot(IosgramConfig.t(
            "**Команды iOSgram** *(всё локальное тратит 0 токенов)*\n\n"
                + "**Настройка и помощь**\n"
                + "- `/keys` — пошаговый гайд, как получить бесплатный API-ключ\n"
                + "- `/wrapped` — как подключить ИИ к Итогам года и статистике\n"
                + "- `/crash` — разбор крашлогов и безопасный баг-репорт\n"
                + "- `/diag` — диагностика WS-Proxy, ByeDPI, Vosk, ИИ\n"
                + "- `/proxy` — локальный и ИИ-подбор стратегии прокси / WARP и разбор логов\n"
                + "- `/usage` — расход запросов ИИ и сброс счётчика\n"
                + "- `/new` — начать новый диалог с ИИ (история в чате останется)\n"
                + "- `/search` / `/export` — поиск и экспорт переписки с ботом\n\n"
                + "**Стикеры, цитаты и мемы**\n"
                + "- `/sticker` и `/emoji` — статика, ML Kit вырезка фона, анимация WebM, создание паков\n"
                + "- `/quote` — цитата из сообщения (пузырь, золото, постер 9:16, газета)\n"
                + "- `/meme` — мем или демотиватор с 14 шрифтами\n\n"
                + "**Каналы, виджеты, темы и языки**\n"
                + "- `/post` — конструктор поста, опроса/викторины, чеклиста и HD-таблицы\n"
                + "- `/widget` — Telegram HTML-виджеты (шаблоны, валидатор, превью, PNG)\n"
                + "- `/theme` — темы `.attheme` (ЧБ, AMOLED, сепия или по описанию через ИИ)\n"
                + "- `/lang` — редактор языка и **всех ~10 000+ строк** (поиск, правка, замена везде, пресеты, стиль через ИИ, экспорт/импорт XML и JSON)\n\n"
                + "**Медиа, ссылки и файлы**\n"
                + "- `/dl <ссылка>` — скачать видео/аудио/фото (YouTube, t.me, VK, SoundCloud, Яндекс, X, TikTok, Reddit, Instagram, Pinterest, прямые ссылки + опц. Cobalt)\n"
                + "- `/songlink <ссылка>` — найти трек на всех платформах\n"
                + "- `/round` — превратить видео в кружок\n"
                + "- `/trim 0:15-0:45` и `/speed 0.85` — обрезка и скорость (slowed/nightcore)\n"
                + "- `/banner` — нарезать баннер в истории (`3x1/3x2/3x3`)\n"
                + "- `/collage`, `/pdf`, `/watermark`, `/cutout`, `/qr`, `/check <url>`\n\n"
                + "**Время, статистика и стили**\n"
                + "- `/remind завтра в 19:00 ...` — напоминание в Избранное\n"
                + "- `/countdown 31.12 Новый год` — отсчёт дней + карточка + напоминания\n"
                + "- `/unread`, `/deleted`, `/edits`, `/stats` — сводки и статистика чатов\n"
                + "- `/styles` — свои сохранённые стили переписывания ИИ\n"
                + "- `/imagine <описание>` — генерация картинки (Cloudflare Flux)",
            "**iOSgram Commands** *(deterministic tools use 0 AI tokens)*\n\n"
                + "- `/keys`, `/wrapped`, `/crash`, `/diag`, `/proxy`, `/usage`, `/new`, `/search`, `/export`\n"
                + "- `/sticker`, `/emoji`, `/quote`, `/meme`, `/cutout`\n"
                + "- `/post` (post / poll / quiz / todo / table), `/widget`, `/theme`, `/lang`\n"
                + "- `/dl`, `/songlink`, `/round`, `/trim`, `/speed`, `/banner`, `/collage`, `/pdf`, `/watermark`, `/qr`, `/check`\n"
                + "- `/remind`, `/countdown`, `/unread`, `/deleted`, `/edits`, `/stats`, `/styles`, `/imagine`"
        ));
        m.providerTag = IosgramConfig.t("Справка", "Help");
        host.addMessage(m);
    }

    private void postApiKeysHub(String provider) {
        final String text = TextUtils.isEmpty(provider)
            ? IosgramAssistantGuides.apiKeyOverview()
            : IosgramAssistantGuides.providerGuide(provider);
        final Message m = Message.bot(text);
        m.providerTag = IosgramConfig.t("Гайд", "Guide");
        m.addRow(
            ActionButton.of("Gemini", "key_guide", IosgramAssistantConfig.P_GEMINI),
            ActionButton.of("OpenRouter", "key_guide", IosgramAssistantConfig.P_OPENROUTER),
            ActionButton.of("Groq", "key_guide", IosgramAssistantConfig.P_GROQ)
        );
        m.addRow(
            ActionButton.of("Z.AI GLM", "key_guide", IosgramAssistantConfig.P_ZAI),
            ActionButton.of("Cloudflare", "key_guide", IosgramAssistantConfig.P_CLOUDFLARE),
            ActionButton.of(IosgramConfig.t("Свой API", "Custom"), "key_guide", IosgramAssistantConfig.P_CUSTOM)
        );
        m.addRow(
            ActionButton.primary(IosgramConfig.t("Настроить ИИ", "AI Settings"), "open_settings", ""),
            ActionButton.of(IosgramConfig.t("Итоги года (Wrapped)", "Wrapped Guide"), "send_cmd", "/wrapped")
        );
        host.addMessage(m);
    }

    private void postWrappedGuide() {
        final Message m = Message.bot(IosgramAssistantGuides.wrappedHelpGuide());
        m.providerTag = IosgramConfig.t("Гайд", "Guide");
        m.addRow(
            ActionButton.primary(IosgramConfig.t("Перенести ключи в Итоги", "Copy keys to Wrapped"), "copy_keys_to_wrapped", ""),
            ActionButton.of(IosgramConfig.t("Из Итогов в бота", "Wrapped -> Bot"), "copy_wrapped_to_bot", "")
        );
        m.addRow(
            ActionButton.of(IosgramConfig.t("Настройки ИИ Итогов", "Wrapped AI Settings"), "open_setting", "screen_wrapped_ai"),
            ActionButton.of(IosgramConfig.t("Гайд по ключам", "API Key Guide"), "send_cmd", "/keys")
        );
        host.addMessage(m);
    }

    private void postCrashAnalysis() {
        final IosgramAssistantGuides.CrashAnalysis ca = IosgramAssistantGuides.analyzeCrashLogs();
        final Message m = Message.bot(ca.summaryMarkdown);
        m.providerTag = IosgramConfig.t("Диагностика", "Diagnostics");
        m.addRow(
            ActionButton.primary(IosgramConfig.t("Разобрать с ИИ", "Analyze with AI"), "crash_ai", ""),
            ActionButton.of(IosgramConfig.t("Копировать репорт", "Copy report"), "crash_copy", "")
        );
        if (!TextUtils.isEmpty(ca.suggestedSettingId) || ca.hasCrash) {
            final ArrayList<ActionButton> row = new ArrayList<>();
            if (!TextUtils.isEmpty(ca.suggestedSettingId)) {
                row.add(ActionButton.of(IosgramConfig.t("Открыть настройку", "Open setting"), "open_setting", ca.suggestedSettingId));
            }
            if (ca.hasCrash) {
                row.add(ActionButton.of(IosgramConfig.t("Очистить лог", "Clear log"), "crash_clear", ""));
            }
            m.buttons.add(row);
        }
        host.addMessage(m);
    }

    private void resetContext() {
        final List<Message> list = host.getMessages();
        final long lastId = list.isEmpty() ? 0L : list.get(list.size() - 1).id;
        IosgramAssistantConfig.setContextBreakId(host.getAccount(), lastId);
        engine.clearLastAiContext();
        final Message m = Message.bot(IosgramConfig.t(
            "Контекст ИИ сброшен — следующие запросы начнутся с чистого листа (история выше осталась на экране).",
            "AI context cleared — next messages start fresh (visible history is kept)."
        ));
        m.providerTag = IosgramConfig.t("Локально", "Local");
        host.addMessage(m);
    }

    private void postUsage() {
        final Message m = Message.bot(IosgramConfig.t(
            "**Статистика использования ИИ**\n\n"
                + "- Запросов к ИИ: **" + IosgramAssistantConfig.getAiRequestCount() + "**\n"
                + (IosgramAssistantConfig.getAiTotalTokens() > 0L
                    ? "- Токенов (по API): **" + IosgramAssistantConfig.getAiTotalTokens() + "** (вход: "
                        + IosgramAssistantConfig.getAiPromptTokens() + ", выход: "
                        + IosgramAssistantConfig.getAiCompletionTokens() + ")\n"
                    : "- Токенов (оценка): **~" + (IosgramAssistantConfig.getAiCharCount() / 4L) + "**\n")
                + "- Символов: **" + IosgramAssistantConfig.getAiCharCount() + "**\n"
                + "- Бюджет контекста: **" + IosgramAssistantConfig.contextBudget() + "** сообщений\n"
                + "- Файлы ассистента на диске: **" + IosgramAssistantConfig.formatBytes(IosgramAssistantConfig.mediaDirSizeBytes()) + "**\n\n"
                + "*Все локальные операции (стикеры, мемы, цитаты, баннеры, теги, темы-пресеты, QR, напоминания) не тратят токены.*",
            "**AI Usage**\n- Requests: **" + IosgramAssistantConfig.getAiRequestCount() + "**\n- Characters: **" + IosgramAssistantConfig.getAiCharCount() + "**\n- Context budget: **" + IosgramAssistantConfig.contextBudget() + "**"
        ));
        m.providerTag = IosgramConfig.t("Локально", "Local");
        m.addRow(
            ActionButton.of(IosgramConfig.t("Сбросить счётчик", "Reset counter"), "reset_usage", ""),
            ActionButton.of(IosgramConfig.t("Новый контекст", "New context"), "reset_context", "")
        );
        host.addMessage(m);
    }

    private void runSearch(String query) {
        if (TextUtils.isEmpty(query)) return;
        final ArrayList<Message> hits = IosgramAssistantStore.get().search(host.getAccount(), query, 12);
        if (hits.isEmpty()) {
            host.addMessage(Message.bot(IosgramConfig.t("Ничего не найдено по запросу `" + query + "`.", "No matches for `" + query + "`.")));
            return;
        }
        final StringBuilder sb = new StringBuilder("**").append(IosgramConfig.t("Найдено в истории", "Search results")).append(" (").append(hits.size()).append("):**\n\n");
        for (Message h : hits) {
            final String who = h.role == IosgramAssistantModels.ROLE_USER ? IosgramConfig.t("Вы", "You") : "iOSgram";
            String snip = (h.text == null ? "" : h.text).replace('\n', ' ').trim();
            if (snip.length() > 110) snip = snip.substring(0, 107) + "...";
            sb.append("- **").append(who).append(":** ").append(snip).append("\n");
        }
        host.addMessage(Message.bot(sb.toString().trim()));
    }

    private void exportHistory() {
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            try {
                final String md = IosgramAssistantStore.get().exportMarkdown(host.getAccount());
                final File out = new File(IosgramAssistantConfig.mediaDir(), "iosgram_chat_" + System.currentTimeMillis() + ".md");
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    fos.write(md.getBytes(StandardCharsets.UTF_8));
                }
                AndroidUtilities.runOnUIThread(() -> {
                    final Message m = Message.bot(IosgramConfig.t("История переписки экспортирована в Markdown (`" + out.getName() + "`).", "Chat exported to `" + out.getName() + "`."));
                    m.mediaType = IosgramAssistantModels.MEDIA_FILE;
                    m.mediaPath = out.getAbsolutePath();
                    m.mediaMetaJson = IosgramAssistantModels.jstr("name", out.getName(), "size", out.length());
                    m.addRow(
                        ActionButton.primary(IosgramConfig.t("Сохранить", "Save"), "save_media", out.getAbsolutePath()),
                        ActionButton.of(IosgramConfig.t("Отправить", "Share"), "share_media", out.getAbsolutePath())
                    );
                    host.addMessage(m);
                });
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    // ---- Stickers & Emoji ----

    private void openStickerHub(String arg, boolean isEmoji) {
        if (!TextUtils.isEmpty(arg) && !isEmoji) {
            postTextStickerOptions(arg);
            return;
        }
        if (!TextUtils.isEmpty(arg) && isEmoji) {
            makeAnimatedTextSticker(arg, "impact", "bounce", true);
            return;
        }
        final Message lastImg = engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_IMAGE);
        final Message lastVid = engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_VIDEO);
        final Message m = Message.bot(IosgramConfig.t(
            isEmoji
                ? "**Мастер кастом-эмодзи (100x100)**\nОтправь фото, видео до 3 сек или напиши `/emoji <текст>`. Пак создаётся напрямую в Telegram без `@Stickers`."
                : "**Мастер стикерпаков (512x512)**\nОтправь фото (можно вырезать фон через ML Kit), видео/кружок до 3 сек (сделаю анимированный WebM) или текст!",
            isEmoji ? "**Custom Emoji Maker (100x100)**\nSend a photo, video (<=3s), or type `/emoji <text>`."
                : "**Sticker Pack Maker (512x512)**\nSend a photo, video (<=3s), or enter text."
        ));
        m.providerTag = IosgramConfig.t("Локально", "Local");
        if (lastImg != null) {
            m.addRow(
                ActionButton.primary(IosgramConfig.t("Вырезать фон + обводка", "Cutout + outline"), "sticker_make",
                    IosgramAssistantModels.jstr("path", lastImg.mediaPath, "emoji", isEmoji, "cutout", true, "outline", true)),
                ActionButton.of(IosgramConfig.t("Просто скруглить", "Rounded"), "sticker_make",
                    IosgramAssistantModels.jstr("path", lastImg.mediaPath, "emoji", isEmoji, "cutout", false, "outline", false, "round", true))
            );
            m.addRow(
                ActionButton.of(IosgramConfig.t("Анимация (пульс)", "Animate (pulse)"), "sticker_anim_photo",
                    IosgramAssistantModels.jstr("path", lastImg.mediaPath, "effect", "pulse", "emoji", isEmoji)),
                ActionButton.of(IosgramConfig.t("Анимация (покач.)", "Animate (wobble)"), "sticker_anim_photo",
                    IosgramAssistantModels.jstr("path", lastImg.mediaPath, "effect", "wobble", "emoji", isEmoji))
            );
        }
        if (lastVid != null) {
            m.addRow(ActionButton.primary(IosgramConfig.t("Видео -> WebM стикер", "Video -> WebM"), "sticker_anim_video",
                IosgramAssistantModels.jstr("path", lastVid.mediaPath, "emoji", isEmoji, "circle", false)));
        }
        m.addRow(ActionButton.of(IosgramConfig.t("Стикер из текста", "Text sticker"), "sticker_text_prompt", ""));
        host.addMessage(m);
    }

    private void postTextStickerOptions(String text) {
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final File webp = IosgramAssistantCreative.renderTextSticker(text, "impact", Color.WHITE, 0, true);
            AndroidUtilities.runOnUIThread(() -> {
                if (webp == null) return;
                final Message m = Message.bot(IosgramConfig.t("Текстовый стикер готов! Можешь также сделать **анимированный WebM**:", "Text sticker ready! You can also animate it:"));
                m.mediaType = IosgramAssistantModels.MEDIA_STICKER;
                m.mediaPath = webp.getAbsolutePath();
                m.providerTag = IosgramConfig.t("Локально", "Local");
                m.addRow(
                    ActionButton.primary(IosgramConfig.t("В стикерпак", "Add to pack"), "sticker_publish", IosgramAssistantModels.jstr("path", webp.getAbsolutePath(), "emoji", false)),
                    ActionButton.of(IosgramConfig.t("Отправить", "Send"), "share_sticker", webp.getAbsolutePath())
                );
                m.addRow(
                    ActionButton.of("Bounce", "sticker_anim_text", IosgramAssistantModels.jstr("text", text, "effect", "bounce")),
                    ActionButton.of("Wave", "sticker_anim_text", IosgramAssistantModels.jstr("text", text, "effect", "wave")),
                    ActionButton.of("Rainbow", "sticker_anim_text", IosgramAssistantModels.jstr("text", text, "effect", "rainbow"))
                );
                host.addMessage(m);
            });
        });
    }

    private void makeStaticSticker(String path, boolean isEmoji, boolean cutout, boolean outline, boolean round) {
        final Message pending = pendingMsg(IosgramConfig.t(cutout ? "Вырезаю фон (ML Kit)..." : "Готовлю стикер...", "Preparing sticker..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final File out = IosgramAssistantStickers.prepareStatic(path, isEmoji, cutout, outline, round);
            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                if (out == null) {
                    pending.text = IosgramConfig.t("Не удалось создать стикер.", "Failed to create sticker.");
                    host.updateMessage(pending);
                    return;
                }
                pending.text = IosgramConfig.t(
                    (isEmoji ? "Кастом-эмодзи (`100x100`)" : "Стикер (`512x512`)") + " готов (" + IosgramAssistantConfig.formatBytes(out.length()) + ").",
                    "Sticker ready (" + IosgramAssistantConfig.formatBytes(out.length()) + ")."
                );
                pending.mediaType = IosgramAssistantModels.MEDIA_STICKER;
                pending.mediaPath = out.getAbsolutePath();
                pending.addRow(
                    ActionButton.primary(IosgramConfig.t("Создать / добавить в пак", "Create / add to pack"), "sticker_publish",
                        IosgramAssistantModels.jstr("path", out.getAbsolutePath(), "emoji", isEmoji)),
                    ActionButton.of(IosgramConfig.t("Отправить", "Send"), "share_sticker", out.getAbsolutePath())
                );
                pending.addRow(ActionButton.of(IosgramConfig.t("Сохранить", "Save"), "save_media", out.getAbsolutePath()));
                host.updateMessage(pending);
            });
        });
    }

    private void makeAnimatedTextSticker(String text, String font, String effect, boolean isEmoji) {
        final Message pending = pendingMsg(IosgramConfig.t("Рендерю анимированный WebM...", "Rendering animated WebM..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final File out = IosgramAssistantStickers.textToAnimatedWebm(text, font, IosColors.accent(), effect, isEmoji);
            finishWebmSticker(pending, out, isEmoji);
        });
    }

    private void makeAnimatedPhotoSticker(String path, String effect, boolean isEmoji) {
        final Message pending = pendingMsg(IosgramConfig.t("Кодирую анимированный WebM...", "Encoding animated WebM..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final File out = IosgramAssistantStickers.photoToAnimatedWebm(path, effect, isEmoji);
            finishWebmSticker(pending, out, isEmoji);
        });
    }

    private void makeAnimatedVideoSticker(String path, boolean isEmoji, boolean circle) {
        final Message pending = pendingMsg(IosgramConfig.t("Конвертирую видео в WebM (до 3 сек)...", "Converting video to WebM..."));
        IosgramAssistantDialog.ASSISTANT_HEAVY_QUEUE.postRunnable(() -> {
            final File out = IosgramAssistantStickers.videoToWebm(path, isEmoji, circle);
            finishWebmSticker(pending, out, isEmoji);
        });
    }

    private void finishWebmSticker(Message pending, File out, boolean isEmoji) {
        AndroidUtilities.runOnUIThread(() -> {
            pending.isPending = false;
            if (out == null) {
                pending.text = IosgramConfig.t("Не удалось закодировать WebM. Попробуй более короткое видео или проще текст.", "Failed to encode WebM.");
                host.updateMessage(pending);
                return;
            }
            pending.text = IosgramConfig.t(
                "Анимированный WebM готов (" + IosgramAssistantConfig.formatBytes(out.length()) + ").",
                "Animated WebM ready (" + IosgramAssistantConfig.formatBytes(out.length()) + ")."
            );
            pending.mediaType = IosgramAssistantModels.MEDIA_STICKER;
            pending.mediaPath = out.getAbsolutePath();
            pending.addRow(
                ActionButton.primary(IosgramConfig.t("В стикерпак", "Add to pack"), "sticker_publish",
                    IosgramAssistantModels.jstr("path", out.getAbsolutePath(), "emoji", isEmoji)),
                ActionButton.of(IosgramConfig.t("Сохранить", "Save"), "save_media", out.getAbsolutePath())
            );
            host.updateMessage(pending);
        });
    }

    private void promptPublishSticker(String path, boolean isEmoji) {
        final BaseFragment frag = host.getFragment();
        if (frag == null || frag.getParentActivity() == null) return;
        final Context ctx = frag.getParentActivity();
        IosgramAssistantStickers.listMyPacks(host.getAccount(), packs -> {
            final ArrayList<String> labels = new ArrayList<>();
            final ArrayList<String> shortNames = new ArrayList<>();
            labels.add(IosgramConfig.t("+ Создать новый пак", "+ Create new pack"));
            shortNames.add("");
            for (TLGen_StickerSetCovered sc : packs) {
                if (sc == null || sc.set == null) continue;
                if (sc.set.emojis != isEmoji) continue;
                labels.add(sc.set.title + " (" + sc.set.count + ")");
                shortNames.add(sc.set.short_name);
            }
            final BaseFragment pf = host.getFragment();
            new AlertDialog.Builder(ctx, pf != null ? pf.getResourceProvider() : null)
                .setTitle(IosgramConfig.t(isEmoji ? "Выбери эмодзипак" : "Выбери стикерпак", "Choose pack"))
                .setItems(labels.toArray(new CharSequence[0]), (d, which) -> {
                    final String sn = shortNames.get(which);
                    if (sn.isEmpty()) {
                        host.promptTextInput(IosgramConfig.t("Название нового пака", "New pack title"), IosgramConfig.t("Мои стикеры", "My Stickers"), title -> {
                            if (!TextUtils.isEmpty(title)) doPublishSticker(path, isEmoji, "", title.trim());
                        });
                    } else {
                        doPublishSticker(path, isEmoji, sn, "");
                    }
                })
                .show();
        });
    }

    private void doPublishSticker(String path, boolean isEmoji, String shortName, String title) {
        final Message pending = pendingMsg(IosgramConfig.t("Загружаю стикер в Telegram...", "Uploading sticker..."));
        IosgramAssistantStickers.publishSticker(host.getAccount(), path, "\u2B50", isEmoji, shortName, title, (ok, sn, msg) -> {
            pending.isPending = false;
            pending.text = ok ? msg : ("**" + IosgramConfig.t("Ошибка", "Error") + ":** " + msg);
            if (ok && !TextUtils.isEmpty(sn)) {
                final String url = "https://t.me/" + (isEmoji ? "addemoji/" : "addstickers/") + sn;
                pending.addRow(ActionButton.primary(IosgramConfig.t("Открыть пак", "Open pack"), "open_url", url));
            }
            host.updateMessage(pending);
        });
    }

    // ---- Quotes & Memes ----

    private void runQuoteCommand(String textArg, String style) {
        final ArrayList<IosgramAssistantCreative.QuoteItem> items = new ArrayList<>();
        String srcText = textArg == null ? "" : textArg.trim();
        if (srcText.isEmpty()) {
            final Message fwd = IosgramAssistantStore.get().findLastForwardedText(host.getAccount());
            if (fwd != null) {
                final JSONObject meta = fwd.meta();
                String author = meta.optString("fromName", "");
                if (TextUtils.isEmpty(author)) author = fwd.quoteTitle == null ? "" : fwd.quoteTitle;
                if (author.startsWith("Из: ")) author = author.substring(4).trim();
                else if (author.startsWith("From: ")) author = author.substring(6).trim();
                items.add(new IosgramAssistantCreative.QuoteItem(
                    author,
                    !TextUtils.isEmpty(fwd.quoteText) ? fwd.quoteText : fwd.text,
                    meta.optString("fromTime", ""),
                    meta.optString("replyAuthor", ""),
                    meta.optString("replyText", ""),
                    meta.optString("fromAvatar", ""),
                    meta.optInt("fromColor", IosColors.accent())
                ));
                srcText = !TextUtils.isEmpty(fwd.quoteText) ? fwd.quoteText : fwd.text;
            }
        }
        if (items.isEmpty() && !srcText.isEmpty()) {
            final TLGen_User me = UserConfig.getInstance(host.getAccount()).getCurrentUser();
            final String name = me != null ? (me.first_name + (TextUtils.isEmpty(me.last_name) ? "" : " " + me.last_name)).trim() : "iOSgram";
            items.add(new IosgramAssistantCreative.QuoteItem(name, srcText, "", "", "", "", IosColors.accent()));
        }
        if (items.isEmpty()) {
            host.promptTextInput(IosgramConfig.t("Текст цитаты", "Quote text"), IosgramConfig.t("Или перешли сообщение из чата через «В ассистента»", "Or forward a message"), t -> {
                if (!TextUtils.isEmpty(t)) runQuoteCommand(t, style);
            });
            return;
        }
        final String rawForBtns = srcText.length() > 280 ? srcText.substring(0, 280) : srcText;
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final File f = IosgramAssistantCreative.renderQuote(items, style);
            AndroidUtilities.runOnUIThread(() -> {
                if (f == null) return;
                final boolean isWebp = f.getName().endsWith(".webp");
                final Message m = Message.bot(IosgramConfig.t("Цитата готова! Выбери стиль или добавь в пак:", "Quote ready!"));
                m.mediaType = isWebp ? IosgramAssistantModels.MEDIA_STICKER : IosgramAssistantModels.MEDIA_IMAGE;
                m.mediaPath = f.getAbsolutePath();
                m.providerTag = IosgramConfig.t("Локально", "Local");
                m.addRow(
                    ActionButton.of(IosgramConfig.t("Тёмный", "Dark"), "quote_style", IosgramAssistantModels.jstr("style", "bubble_dark", "text", textArg)),
                    ActionButton.of(IosgramConfig.t("Светлый", "Light"), "quote_style", IosgramAssistantModels.jstr("style", "bubble_light", "text", textArg)),
                    ActionButton.of(IosgramConfig.t("Золото", "Gold"), "quote_style", IosgramAssistantModels.jstr("style", "gold", "text", textArg)),
                    ActionButton.of(IosgramConfig.t("Постер", "Poster"), "quote_style", IosgramAssistantModels.jstr("style", "poster", "text", textArg))
                );
                m.addRow(
                    ActionButton.primary(IosgramConfig.t("Отправить", "Send"), isWebp ? "share_sticker" : "share_media", f.getAbsolutePath()),
                    ActionButton.of(IosgramConfig.t("В пак", "To pack"), "sticker_publish", IosgramAssistantModels.jstr("path", f.getAbsolutePath(), "emoji", false)),
                    ActionButton.of(IosgramConfig.t("Сохранить", "Save"), "save_media", f.getAbsolutePath())
                );
                host.addMessage(m);
            });
        });
    }

    private static java.lang.ref.WeakReference<Runnable> activeMemeFontRefresh = new java.lang.ref.WeakReference<>(null);

    static void notifyCustomFontImported(String slotId) {
        final Runnable r = activeMemeFontRefresh.get();
        if (r != null) AndroidUtilities.runOnUIThread(r);
    }

    private void runMemeCommand(String arg, String tpl) {
        final Message img = engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_IMAGE);
        if (img == null || TextUtils.isEmpty(img.mediaPath)) {
            host.addMessage(Message.bot(IosgramConfig.t("Сначала прикрепи или перешли картинку, затем напиши `/meme`.", "Send an image first, then type `/meme`.")));
            return;
        }
        final String normTpl = TextUtils.isEmpty(tpl) ? "classic" : tpl;
        final String trimmed = arg == null ? "" : arg.trim();
        if (trimmed.isEmpty()) {
            openMemeSheet(img.mediaPath, normTpl, "", "", null);
            return;
        }
        final String norm = trimmed.replace("\r\n", "\n");
        final String top;
        final String bot;
        if (norm.contains("\n\n")) {
            final String[] parts = norm.split("\n\\s*\n", 2);
            top = parts[0].trim();
            bot = parts.length > 1 ? parts[1].trim() : "";
        } else if (norm.contains("\n")) {
            final String[] parts = norm.split("\n", 2);
            top = parts[0].trim();
            bot = parts.length > 1 ? parts[1].trim() : "";
        } else if (norm.contains("|")) {
            final String[] parts = norm.split("\\|", 2);
            top = parts[0].trim();
            bot = parts.length > 1 ? parts[1].trim() : "";
        } else {
            top = norm;
            bot = "";
        }
        renderMemeWith(img.mediaPath, top, bot, normTpl, "demotivator".equals(normTpl) ? "times" : "impact");
    }

    private void openMemeSheet(String imagePath, String initialTpl, String initialTop, String initialBot, String initialFont) {
        final BaseFragment frag = host.getFragment();
        final Context ctx = frag != null ? frag.getParentActivity() : null;
        if (ctx == null || TextUtils.isEmpty(imagePath)) return;
        final Theme.ResourcesProvider rp = frag.getResourceProvider();
        final String[] tpl = {TextUtils.isEmpty(initialTpl) ? "classic" : initialTpl};
        final String[] font = {TextUtils.isEmpty(initialFont) ? ("demotivator".equals(tpl[0]) ? "times" : "impact") : initialFont};

        final IosgramSheet sheet = new IosgramSheet(ctx, IosgramConfig.t("Мем / Демотиватор", "Meme / Demotivator")) {
            {
                final boolean isDark = dark();
                final int fg = textColor();
                final int sub = secondaryText();
                final int card = cardColor();
                final int sep = isDark ? 0x1FFFFFFF : 0x16000000;
                final int accent = IosColors.accent();
                final int accentFg = IosgramAssistantAvatarDrawable.contrastForeground(accent);
                final Typeface reg = IosFonts.regular() != null ? IosFonts.regular() : Typeface.DEFAULT;
                final Typeface med = IosFonts.medium() != null ? IosFonts.medium() : Typeface.DEFAULT;
                final Typeface semi = IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD;

                final ScrollView sv = new ScrollView(ctx);
                sv.setVerticalScrollBarEnabled(false);
                final LinearLayout body = new LinearLayout(ctx);
                body.setOrientation(LinearLayout.VERTICAL);
                body.setPadding(dp(16), dp(4), dp(16), dp(14));
                sv.addView(body, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                content.addView(sv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                // Template segmented control
                final LinearLayout seg = new LinearLayout(ctx);
                seg.setOrientation(LinearLayout.HORIZONTAL);
                seg.setPadding(dp(3), dp(3), dp(3), dp(3));
                final GradientDrawable segBg = new GradientDrawable();
                segBg.setCornerRadius(dp(11));
                segBg.setColor(isDark ? 0x1FFFFFFF : 0x12000000);
                seg.setBackground(segBg);
                final String[][] tpls = {
                    {"classic", IosgramConfig.t("Классика", "Classic")},
                    {"demotivator", IosgramConfig.t("Демотиватор", "Demotivator")},
                    {"whitebar", IosgramConfig.t("Полоса", "White bar")}
                };
                final TextView[] tplBtns = new TextView[tpls.length];
                body.addView(seg, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 38, 0, 0, 0, 12));

                final TextView topLabel = new TextView(ctx);
                topLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
                topLabel.setTypeface(med);
                topLabel.setTextColor(sub);
                body.addView(topLabel, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 2, 0, 0, 5));

                final EditText etTop = IosgramAssistantDialog.styleEditText(ctx, new EditText(ctx), "", true, rp);
                etTop.setMinLines(2);
                etTop.setMaxLines(4);
                etTop.setText(initialTop == null ? "" : initialTop);
                body.addView(etTop, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

                final TextView botLabel = new TextView(ctx);
                botLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
                botLabel.setTypeface(med);
                botLabel.setTextColor(sub);
                body.addView(botLabel, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 2, 0, 0, 5));

                final EditText etBot = IosgramAssistantDialog.styleEditText(ctx, new EditText(ctx), "", true, rp);
                etBot.setMinLines(2);
                etBot.setMaxLines(4);
                etBot.setText(initialBot == null ? "" : initialBot);
                body.addView(etBot, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

                final TextView fontLabel = new TextView(ctx);
                fontLabel.setText(IosgramConfig.t("Шрифт", "Font"));
                fontLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
                fontLabel.setTypeface(med);
                fontLabel.setTextColor(sub);
                body.addView(fontLabel, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 2, 0, 0, 6));

                final HorizontalScrollView fScroll = new HorizontalScrollView(ctx);
                fScroll.setHorizontalScrollBarEnabled(false);
                final LinearLayout fRow = new LinearLayout(ctx);
                fRow.setOrientation(LinearLayout.HORIZONTAL);
                fScroll.addView(fRow);
                body.addView(fScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

                final String[] quickFonts = {"impact", "times", "russo", "lobster", "pixel", "rubik_mono", "balsamiq", "sf_bold"};
                final TextView[] fChips = new TextView[quickFonts.length];

                // Custom TTF import status row
                final LinearLayout importCard = new LinearLayout(ctx);
                importCard.setOrientation(LinearLayout.VERTICAL);
                importCard.setPadding(dp(12), dp(9), dp(12), dp(9));
                final GradientDrawable icBg = new GradientDrawable();
                icBg.setCornerRadius(dp(12));
                icBg.setColor(card);
                icBg.setStroke(Math.max(1, dp(0.5f)), sep);
                importCard.setBackground(icBg);
                final TextView importInfo = new TextView(ctx);
                importInfo.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
                importInfo.setTypeface(reg);
                importInfo.setTextColor(sub);
                importCard.addView(importInfo);
                final LinearLayout importBtns = new LinearLayout(ctx);
                importBtns.setOrientation(LinearLayout.HORIZONTAL);
                final TextView btnImpImpact = new TextView(ctx);
                final TextView btnImpTimes = new TextView(ctx);
                for (TextView b : new TextView[]{btnImpImpact, btnImpTimes}) {
                    b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
                    b.setTypeface(med);
                    b.setTextColor(accent);
                    b.setPadding(dp(0), dp(6), dp(14), dp(2));
                }
                btnImpImpact.setOnClickListener(v -> host.openFilePicker("*/*", "meme_font_pick", "impact"));
                btnImpTimes.setOnClickListener(v -> host.openFilePicker("*/*", "meme_font_pick", "times"));
                importBtns.addView(btnImpImpact);
                importBtns.addView(btnImpTimes);
                importCard.addView(importBtns);
                body.addView(importCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

                final Runnable refreshFonts = () -> {
                    final boolean hasImp = IosgramAssistantCreative.hasInstalledFont("impact");
                    final boolean hasTnr = IosgramAssistantCreative.hasInstalledFont("times");
                    for (int i = 0; i < quickFonts.length; i++) {
                        final String id = quickFonts[i];
                        String label = id;
                        for (IosgramAssistantCreative.FontOption fo : IosgramAssistantCreative.FONTS) {
                            if (fo.id.equals(id)) { label = fo.label; break; }
                        }
                        if ("impact".equals(id) && !hasImp) label = "Impact (+ .ttf)";
                        if ("times".equals(id) && !hasTnr) label = "Times (+ .ttf)";
                        final boolean sel = id.equals(font[0]);
                        fChips[i].setText(label);
                        final GradientDrawable d = new GradientDrawable();
                        d.setCornerRadius(dp(9));
                        d.setColor(sel ? accent : card);
                        fChips[i].setBackground(d);
                        fChips[i].setTextColor(sel ? accentFg : fg);
                    }
                    if (hasImp && hasTnr) {
                        importCard.setVisibility(View.GONE);
                    } else {
                        importCard.setVisibility(View.VISIBLE);
                        importInfo.setText(IosgramConfig.t(
                            "Оригинальные Impact и Times New Roman загрузи один раз (из C:\\Windows\\Fonts — impact.ttf и times.ttf):",
                            "Import original impact.ttf / times.ttf once (persists across updates):"
                        ));
                        btnImpImpact.setText(IosgramConfig.t("Выбрать impact.ttf", "Pick impact.ttf"));
                        btnImpTimes.setText(IosgramConfig.t("Выбрать times.ttf", "Pick times.ttf"));
                        btnImpImpact.setVisibility(hasImp ? View.GONE : View.VISIBLE);
                        btnImpTimes.setVisibility(hasTnr ? View.GONE : View.VISIBLE);
                    }
                };

                for (int i = 0; i < quickFonts.length; i++) {
                    final String id = quickFonts[i];
                    final TextView chip = new TextView(ctx);
                    chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
                    chip.setTypeface(med);
                    chip.setGravity(Gravity.CENTER);
                    chip.setPadding(dp(12), dp(7), dp(12), dp(7));
                    chip.setOnClickListener(v -> {
                        font[0] = id;
                        refreshFonts.run();
                    });
                    fChips[i] = chip;
                    fRow.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));
                }

                final Runnable refreshTpl = () -> {
                    for (int i = 0; i < tpls.length; i++) {
                        final boolean sel = tpls[i][0].equals(tpl[0]);
                        final GradientDrawable d = new GradientDrawable();
                        d.setCornerRadius(dp(8.5f));
                        d.setColor(sel ? accent : 0x00000000);
                        tplBtns[i].setBackground(d);
                        tplBtns[i].setTextColor(sel ? accentFg : sub);
                        tplBtns[i].setTypeface(sel ? semi : med);
                    }
                    final boolean isDemot = "demotivator".equals(tpl[0]);
                    final boolean isBar = "whitebar".equals(tpl[0]);
                    topLabel.setText(isDemot ? IosgramConfig.t("Заголовок (Enter — перенос)", "Title (Enter for newline)")
                        : (isBar ? IosgramConfig.t("Подпись сверху (Enter — перенос)", "Caption (Enter for newline)")
                        : IosgramConfig.t("Верхняя подпись (Enter — перенос)", "Top text (Enter for newline)")));
                    etTop.setHint(isDemot ? IosgramConfig.t("Например: Когда починил баг", "e.g. When you fixed a bug")
                        : IosgramConfig.t("Введите текст...", "Enter text..."));
                    botLabel.setVisibility(isBar ? View.GONE : View.VISIBLE);
                    etBot.setVisibility(isBar ? View.GONE : View.VISIBLE);
                    botLabel.setText(isDemot ? IosgramConfig.t("Подзаголовок (необязательно)", "Subtitle (optional)")
                        : IosgramConfig.t("Нижняя подпись (необязательно)", "Bottom text (optional)"));
                    etBot.setHint(isDemot ? IosgramConfig.t("в пятницу вечером", "on Friday night")
                        : IosgramConfig.t("Введите текст...", "Enter text..."));
                };

                for (int i = 0; i < tpls.length; i++) {
                    final String id = tpls[i][0];
                    final TextView tv = new TextView(ctx);
                    tv.setText(tpls[i][1]);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
                    tv.setGravity(Gravity.CENTER);
                    tv.setSingleLine(true);
                    tv.setOnClickListener(v -> {
                        final String prev = tpl[0];
                        tpl[0] = id;
                        if ("demotivator".equals(id) && "impact".equals(font[0])) font[0] = "times";
                        else if (!"demotivator".equals(id) && "demotivator".equals(prev) && "times".equals(font[0])) font[0] = "impact";
                        refreshTpl.run();
                        refreshFonts.run();
                    });
                    tplBtns[i] = tv;
                    seg.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f));
                }

                final TextView createBtn = new TextView(ctx);
                createBtn.setText(IosgramConfig.t("Создать", "Create"));
                createBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
                createBtn.setTypeface(semi);
                createBtn.setTextColor(accentFg);
                createBtn.setGravity(Gravity.CENTER);
                final GradientDrawable cbBg = new GradientDrawable();
                cbBg.setCornerRadius(dp(13));
                cbBg.setColor(accent);
                createBtn.setBackground(cbBg);
                createBtn.setOnClickListener(v -> {
                    final String t = etTop.getText() == null ? "" : etTop.getText().toString().trim();
                    final String b = etBot.getText() == null ? "" : etBot.getText().toString().trim();
                    if (t.isEmpty() && b.isEmpty()) {
                        host.showToast(IosgramConfig.t("Введите хотя бы одну подпись", "Enter a caption"));
                        return;
                    }
                    dismiss();
                    renderMemeWith(imagePath, t, "whitebar".equals(tpl[0]) ? "" : b, tpl[0], font[0]);
                });
                body.addView(createBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));

                activeMemeFontRefresh = new java.lang.ref.WeakReference<>(refreshFonts);
                setOnDismissListener(d -> activeMemeFontRefresh.clear());
                refreshTpl.run();
                refreshFonts.run();
            }
        };
        sheet.show();
    }

    private void renderMemeWith(String path, String top, String bot, String tpl, String font) {
        final String useFont = TextUtils.isEmpty(font) ? ("demotivator".equals(tpl) ? "times" : "impact") : font;
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final File f = IosgramAssistantCreative.renderMeme(path, top, bot, tpl, useFont);
            final boolean missingCustom = IosgramAssistantCreative.requiresUserFont(useFont) && !IosgramAssistantCreative.hasInstalledFont(useFont);
            AndroidUtilities.runOnUIThread(() -> {
                if (f == null) return;
                String note = IosgramConfig.t("Мем готов! Можно сменить шаблон, шрифт или текст:", "Meme ready!");
                if (missingCustom) {
                    final String fname = IosgramAssistantCreative.customFontFileName(useFont);
                    note += "\n*" + IosgramConfig.t(
                        "Использован запасной шрифт — загрузи `" + fname + "` (или просто пришли файл в этот чат).",
                        "Fallback font used — pick `" + fname + "` (or send the file here)."
                    ) + "*";
                }
                final Message m = Message.bot(note);
                m.mediaType = IosgramAssistantModels.MEDIA_IMAGE;
                m.mediaPath = f.getAbsolutePath();
                m.providerTag = IosgramConfig.t("Локально", "Local");
                m.addRow(
                    ActionButton.of(IosgramConfig.t("Классика", "Classic"), "meme_tpl", IosgramAssistantModels.jstr("path", path, "top", top, "bot", bot, "tpl", "classic", "font", useFont)),
                    ActionButton.of(IosgramConfig.t("Демотиватор", "Demotivator"), "meme_tpl", IosgramAssistantModels.jstr("path", path, "top", top, "bot", bot, "tpl", "demotivator", "font", useFont)),
                    ActionButton.of(IosgramConfig.t("Полоса", "White bar"), "meme_tpl", IosgramAssistantModels.jstr("path", path, "top", top, "bot", bot, "tpl", "whitebar", "font", useFont))
                );
                m.addRow(
                    ActionButton.of("Impact", "meme_font", IosgramAssistantModels.jstr("path", path, "top", top, "bot", bot, "tpl", tpl, "font", "impact")),
                    ActionButton.of("Times", "meme_font", IosgramAssistantModels.jstr("path", path, "top", top, "bot", bot, "tpl", tpl, "font", "times")),
                    ActionButton.of("Russo", "meme_font", IosgramAssistantModels.jstr("path", path, "top", top, "bot", bot, "tpl", tpl, "font", "russo")),
                    ActionButton.of("Lobster", "meme_font", IosgramAssistantModels.jstr("path", path, "top", top, "bot", bot, "tpl", tpl, "font", "lobster"))
                );
                if (missingCustom) {
                    m.addRow(ActionButton.of(IosgramConfig.t("Загрузить " + IosgramAssistantCreative.customFontFileName(useFont), "Import " + IosgramAssistantCreative.customFontFileName(useFont)), "meme_font_import", useFont));
                }
                m.addRow(
                    ActionButton.primary(IosgramConfig.t("Отправить", "Send"), "share_media", f.getAbsolutePath()),
                    ActionButton.of(IosgramConfig.t("Изменить", "Edit"), "meme_edit", IosgramAssistantModels.jstr("path", path, "top", top, "bot", bot, "tpl", tpl, "font", useFont)),
                    ActionButton.of(IosgramConfig.t("Сохранить", "Save"), "save_media", f.getAbsolutePath())
                );
                host.addMessage(m);
            });
        });
    }

    // ---- Channel Post Builder ----

    private void openPostBuilder(String initial) {
        final BaseFragment frag = host.getFragment();
        if (frag == null || frag.getParentActivity() == null) return;
        final Message lastImg = engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_IMAGE);
        IosgramAssistantPostSheet.show(frag.getParentActivity(), initial, lastImg != null ? lastImg.mediaPath : null,
            new IosgramAssistantPostSheet.PostCallback() {
                @Override
                public void onSendPost(String markdown, String mediaPath, boolean silent, int scheduleDate, boolean asDraft) {
                    final String meta = IosgramAssistantModels.jstr("silent", silent, "schedule", scheduleDate, "draft", asDraft);
                    host.shareToChat(markdown, mediaPath, TextUtils.isEmpty(mediaPath) ? IosgramAssistantModels.MEDIA_NONE : IosgramAssistantModels.MEDIA_IMAGE, meta);
                }

                @Override
                public void onSendPoll(org.telegram.ui.Components.poll.PollSendParams params, boolean silent, int scheduleDate) {
                    engine.sharePoll(params, silent, scheduleDate);
                }

                @Override
                public void onSendTodo(TLGen_TodoList todo, boolean silent, int scheduleDate) {
                    engine.shareTodo(todo, silent, scheduleDate);
                }

                @Override
                public void onTableImageCreated(String pngPath) {
                    postImageResult(pngPath, IosgramConfig.t("HD PNG-таблица готова.", "HD PNG table ready."), false);
                }

                @Override
                public void onPickPhoto() {
                    host.openFilePicker("image/*", "post_photo_pick", "");
                }
            });
    }

    // ---- HTML Widgets (Bot API 10.4) ----

    private void handleWidgetCommand(String arg) {
        final String low = arg == null ? "" : arg.toLowerCase(new Locale("ru"));
        if (low.contains("<html") || low.contains("<div") || low.contains("<style") || low.contains("<!doctype")) {
            postWidgetCard(arg, "custom");
            return;
        }
        if (low.contains("отсч") || low.contains("countdown")) { postWidgetCard(IosgramAssistantWidgets.template("countdown"), "countdown"); return; }
        if (low.contains("таймер") || low.contains("помодор") || low.contains("pomodoro")) { postWidgetCard(IosgramAssistantWidgets.template("pomodoro"), "pomodoro"); return; }
        if (low.contains("привыч") || low.contains("habit")) { postWidgetCard(IosgramAssistantWidgets.template("habits"), "habits"); return; }
        if (low.contains("калькул") || low.contains("calc")) { postWidgetCard(IosgramAssistantWidgets.template("calc"), "calc"); return; }
        if (low.contains("колес") || low.contains("выбор") || low.contains("wheel")) { postWidgetCard(IosgramAssistantWidgets.template("wheel"), "wheel"); return; }
        if (!TextUtils.isEmpty(arg) && arg.length() > 14 && !low.contains("шаблон") && IosgramAssistantConfig.hasAnyAiConfigured()) {
            engine.askAiPublic(
                "Create a single-file Telegram Bot API 10.4 HTML widget (HTMLBubbles) for: " + arg
                    + "\nRules: <=32KB raw, <=4KB zlib level 9, inline <style> and <script> only, NO fetch/XHR/WebSocket/eval, NO external URLs, NO <input>/<select>/<textarea>/<iframe>/<video>, use CSS vars (--tg-theme-bg-color, --tg-theme-secondary-bg-color, --tg-theme-text-color, --tg-theme-button-color). Output it inside ```html ... ``` and append [[TOOL:CREATE_WIDGET]] at the very end.",
                null
            );
            return;
        }
        final Message m = Message.bot(IosgramConfig.t(
            "**Telegram HTML-виджеты (Bot API 10.4)**\n\n"
                + "Выбери готовый офлайн-шаблон (0 токенов), вставь свой HTML после `/widget` или опиши идею (например `/widget трекер воды на 8 стаканов` — сгенерирую через ИИ).\n\n"
                + "*Лимиты Telegram (Bot API 10.4):* 1 HTML до **32 КБ** UTF-8, сжатый `zlib` ур. 9 до **4 КБ**, без NUL-байтов, `vh`-единиц, сети, форм и `iframe`. Отправка `sendWidget` работает через токен своего бота (в продакшене — только в личном чате с ботом, сначала нажми `/start` у бота; виджеты защищены от пересылки). Здесь также доступны офлайн-превью, экспорт `.html` и PNG-карточка.",
            "**Telegram HTML Widgets (Bot API 10.4)**\nPick a zero-token template below, paste HTML after `/widget`, or describe an idea for AI generation."
        ));
        m.providerTag = IosgramConfig.t("Локально", "Local");
        m.addRow(
            ActionButton.of(IosgramConfig.t("Отсчёт", "Countdown"), "widget_tpl", "countdown"),
            ActionButton.of(IosgramConfig.t("Таймер", "Pomodoro"), "widget_tpl", "pomodoro"),
            ActionButton.of(IosgramConfig.t("Привычки", "Habits"), "widget_tpl", "habits")
        );
        m.addRow(
            ActionButton.of(IosgramConfig.t("Калькулятор", "Calculator"), "widget_tpl", "calc"),
            ActionButton.of(IosgramConfig.t("Колесо выбора", "Wheel"), "widget_tpl", "wheel"),
            ActionButton.of(IosgramConfig.t("Карточка", "Status"), "widget_tpl", "status")
        );
        host.addMessage(m);
    }

    private void postWidgetCard(String html, String name) {
        final File saved = IosgramAssistantWidgets.saveHtmlFile(html);
        final IosgramAssistantWidgets.ValidationResult vr = IosgramAssistantWidgets.validate(html);
        final StringBuilder sb = new StringBuilder();
        sb.append("**").append(IosgramConfig.t("HTML-виджет готов", "HTML widget ready")).append("**\n");
        sb.append("- ").append(IosgramConfig.t("Размер", "Size")).append(": `").append(vr.rawBytes).append(" / 32768 Б`, `zlib`: `").append(vr.zlibBytes).append(" / 4096 Б`\n");
        sb.append("- ").append(IosgramConfig.t("Статус", "Status")).append(": ").append(vr.valid ? IosgramConfig.t("проходит валидацию Telegram", "valid for Telegram") : IosgramConfig.t("есть ошибки", "has errors")).append("\n");
        for (String e : vr.errors) sb.append("- **Ошибка:** ").append(e).append("\n");
        for (String w : vr.warnings) sb.append("- *Внимание:* ").append(w).append("\n");

        final String pathOrRaw = saved != null ? saved.getAbsolutePath() : html;
        final Message m = Message.bot(sb.toString().trim());
        if (saved != null) {
            m.mediaType = IosgramAssistantModels.MEDIA_WIDGET;
            m.mediaPath = saved.getAbsolutePath();
        }
        m.providerTag = IosgramConfig.t("Виджет", "Widget");
        m.addRow(
            ActionButton.primary(IosgramConfig.t("Открыть превью", "Preview"), "widget_preview", pathOrRaw),
            ActionButton.of(IosgramConfig.t("Минифицировать", "Minify"), "widget_minify", pathOrRaw)
        );
        m.addRow(
            ActionButton.of(IosgramConfig.t("Копировать HTML", "Copy HTML"), "copy_text", html),
            ActionButton.of(IosgramConfig.t("Через своего бота", "Send via bot"), "widget_send_bot", pathOrRaw)
        );
        host.addMessage(m);
    }

    private void sendWidgetViaBot(String token, String html) {
        final Message pending = pendingMsg(IosgramConfig.t("Отправляю `sendWidget` в Telegram Bot API...", "Calling sendWidget..."));
        final long selfId = UserConfig.getInstance(host.getAccount()).getClientUserId();
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final String res = IosgramAssistantWidgets.sendViaBotApi(token, selfId, html, "iOSgram Widget");
            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                pending.text = "OK".equals(res)
                    ? IosgramConfig.t("Виджет отправлен в чат с твоим ботом!", "Widget sent to your bot chat!")
                    : res;
                host.updateMessage(pending);
            });
        });
    }

    // ---- Full Telegram Theme Generator ----

    private void handleThemeCommand(String arg) {
        if (!TextUtils.isEmpty(arg)) {
            final String preset = IosgramAssistantThemeGen.detectOfflinePreset(arg.toLowerCase(new Locale("ru")));
            if (preset != null) {
                buildAndPostTheme(IosgramAssistantThemeGen.ThemeSpec.preset(preset));
                return;
            }
            if (IosgramAssistantConfig.hasAnyAiConfigured()) {
                requestAiTheme(arg);
                return;
            }
        }
        final Message m = Message.bot(IosgramConfig.t(
            "**Генератор полных тем Telegram (`.attheme`)**\n\n"
                + "Перезаписывает **все 880+ ключей** `ThemeColors` (фоны, пузыри, иконки, кнопки, переключатели, аватары в ЧБ). "
                + "Выбери мгновенный пресет (0 токенов) или опиши свою тему после `/theme` (например `/theme киберпанк неон фиолетовый`).",
            "**Full Telegram `.attheme` Generator**\nOverrides all 880+ `ThemeColors` keys. Pick a zero-token preset or describe any theme after `/theme`."
        ));
        m.providerTag = IosgramConfig.t("Локально", "Local");
        m.addRow(
            ActionButton.of(IosgramConfig.t("ЧБ Тёмная", "Mono Dark"), "theme_preset", "mono_dark"),
            ActionButton.of(IosgramConfig.t("AMOLED Нуар", "AMOLED Noir"), "theme_preset", "amoled_mono"),
            ActionButton.of(IosgramConfig.t("ЧБ Светлая", "Mono Light"), "theme_preset", "mono_light")
        );
        m.addRow(
            ActionButton.of(IosgramConfig.t("Сепия", "Sepia"), "theme_preset", "sepia"),
            ActionButton.of(IosgramConfig.t("Сакура", "Sakura"), "theme_preset", "sakura"),
            ActionButton.of("Nord", "theme_preset", "nord")
        );
        m.addRow(
            ActionButton.of("Matrix", "theme_preset", "matrix"),
            ActionButton.of(IosgramConfig.t("AMOLED Синяя", "AMOLED Blue"), "theme_preset", "amoled_blue"),
            ActionButton.of(IosgramConfig.t("Лаванда", "Lavender"), "theme_preset", "lavender_dark")
        );
        if (!TextUtils.isEmpty(IosgramAssistantConfig.getPrevThemeKey())) {
            m.addRow(ActionButton.of(IosgramConfig.t("Откатить прошлую тему", "Revert theme"), "theme_revert", ""));
        }
        host.addMessage(m);
    }

    private void requestAiTheme(String desc) {
        engine.askAiPublic(
            "Design a complete Telegram .attheme color palette for: " + desc
                + "\nBriefly describe the vibe in 2 lines, then emit on its own line: [[TOOL:CREATE_THEME:{\"name\":\"...\",\"base\":\"dark\",\"monochrome\":false,\"amoled\":false,\"bg\":\"#...\",\"surface\":\"#...\",\"chatBg\":\"#...\",\"chatBg2\":\"#...\",\"accent\":\"#...\",\"bubbleOut\":\"#...\",\"bubbleOut2\":\"#...\",\"bubbleIn\":\"#...\",\"textPrimary\":\"#...\",\"textSecondary\":\"#...\",\"overrides\":{}}]]",
            null
        );
    }

    private void buildAndPostTheme(IosgramAssistantThemeGen.ThemeSpec spec) {
        final Message pending = pendingMsg(IosgramConfig.t("Собираю полную тему `.attheme`...", "Building .attheme..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final IosgramAssistantThemeGen.GeneratedTheme gt = IosgramAssistantThemeGen.generate(spec);
            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                if (gt == null) {
                    pending.text = IosgramConfig.t("Не удалось собрать тему.", "Failed to generate theme.");
                    host.updateMessage(pending);
                    return;
                }
                pending.text = IosgramConfig.t(
                    "Тема **" + gt.displayName + "** готова! Перезаписано ключей: **" + gt.keyCount + "**.\n"
                        + "*Совет:* если в iOSgram включён свой акцент иконок, его можно переключить в «Оформление -> Акцент».",
                    "Theme **" + gt.displayName + "** ready! Keys written: **" + gt.keyCount + "**."
                );
                pending.mediaType = gt.previewImage != null ? IosgramAssistantModels.MEDIA_IMAGE : IosgramAssistantModels.MEDIA_THEME;
                pending.mediaPath = gt.previewImage != null ? gt.previewImage.getAbsolutePath() : gt.themeFile.getAbsolutePath();
                pending.providerTag = IosgramConfig.t("Тема", "Theme");
                pending.addRow(
                    ActionButton.primary(IosgramConfig.t("Применить", "Apply"), "theme_apply",
                        IosgramAssistantModels.jstr("path", gt.themeFile.getAbsolutePath(), "name", gt.displayName)),
                    ActionButton.of(IosgramConfig.t("Откатить", "Revert"), "theme_revert", "")
                );
                pending.addRow(
                    ActionButton.of(IosgramConfig.t("Отправить .attheme", "Share .attheme"), "share_file", gt.themeFile.getAbsolutePath()),
                    ActionButton.of(IosgramConfig.t("Сохранить", "Save"), "save_media", gt.themeFile.getAbsolutePath())
                );
                host.updateMessage(pending);
            });
        });
    }

    // ---- Reminders & Countdowns ----

    private void handleReminderCommand(String raw, boolean isCountdown) {
        final IosgramAssistantReminders.ParsedReminder pr = IosgramAssistantReminders.parse(raw);
        if (pr == null) {
            host.addMessage(Message.bot(IosgramConfig.t(
                "Не понял дату/время. Примеры:\n- `напомни через 20 минут выключить чайник`\n- `напомни завтра в 10:30 позвонить врачу`\n- `напомни 25.12 в 18:00 купить подарки`",
                "Could not parse date/time. Examples:\n- `remind me in 20 minutes check oven`\n- `remind me tomorrow at 10:30 call doctor`"
            )));
            return;
        }
        final String body = pr.cleanText.isEmpty() ? IosgramConfig.t("Напоминание", "Reminder") : pr.cleanText;
        final boolean ok = IosgramAssistantReminders.scheduleSavedReminder(host.getAccount(),
            IosgramConfig.t("Напоминание: ", "Reminder: ") + body, pr.triggerMs);
        final Message m = Message.bot(ok
            ? IosgramConfig.t(
                "Запланировано в **Избранном** на **" + IosgramAssistantReminders.formatDateTime(pr.triggerMs) + "**:\n> " + body,
                "Scheduled in **Saved Messages** for **" + IosgramAssistantReminders.formatDateTime(pr.triggerMs) + "**:\n> " + body)
            : IosgramConfig.t("Не удалось запланировать сообщение.", "Failed to schedule message."));
        m.providerTag = IosgramConfig.t("Локально", "Local");
        host.addMessage(m);
    }

    private void handleCountdownCommand(String raw) {
        if (!TextUtils.isEmpty(raw)) {
            final IosgramAssistantReminders.ParsedReminder pr = IosgramAssistantReminders.parse(raw);
            if (pr != null) {
                final String low = raw.toLowerCase(new Locale("ru"));
                String title = pr.cleanText;
                if (title.isEmpty() && (low.contains("нового") || low.contains("новый год") || low.contains("нг") || low.contains("new year"))) {
                    title = IosgramConfig.t("Новый год", "New Year");
                }
                if (title.isEmpty()) title = IosgramConfig.t("Событие", "Event");
                final boolean yearly = low.contains("др") || low.contains("рожден") || low.contains("нового") || low.contains("новый год") || low.contains("birthday") || low.contains("new year");
                final IosgramAssistantReminders.Countdown cd = IosgramAssistantReminders.addCountdown(title, pr.triggerMs, yearly);
                final int left = cd.daysLeft();
                final Message m = Message.bot(IosgramConfig.t(
                    "**" + cd.title + "** (" + IosgramAssistantReminders.formatDate(cd.effectiveTargetMs()) + ")\n"
                        + (left <= 0 ? "**Уже сегодня!**" : "Осталось: **" + IosgramAssistantReminders.formatDaysRu(left) + "**"),
                    "**" + cd.title + "** — **" + Math.max(0, left) + " day(s) left**"
                ));
                m.providerTag = IosgramConfig.t("Отсчёт", "Countdown");
                m.addRow(
                    ActionButton.primary(IosgramConfig.t("Напомнить (30/7/3/1/0 д.)", "Schedule milestones"), "cd_sched", cd.id),
                    ActionButton.of(IosgramConfig.t("Карточка", "Card"), "cd_card", cd.id)
                );
                m.addRow(
                    ActionButton.of(IosgramConfig.t("Каждый день (до 14 д.)", "Daily (14d)"), "cd_sched_daily", cd.id),
                    ActionButton.of(IosgramConfig.t("Удалить", "Delete"), "cd_del", cd.id)
                );
                host.addMessage(m);
                return;
            }
        }
        final ArrayList<IosgramAssistantReminders.Countdown> list = IosgramAssistantReminders.listCountdowns();
        final StringBuilder sb = new StringBuilder("**").append(IosgramConfig.t("Обратные отсчёты", "Countdowns")).append("**\n\n");
        final Message m = Message.bot("");
        m.providerTag = IosgramConfig.t("Локально", "Local");
        if (list.isEmpty()) {
            sb.append(IosgramConfig.t(
                "Пока пусто. Напиши, например:\n- `/countdown Новый год`\n- `/countdown 15.05 День рождения`\n- `сколько дней до 1 сентября`",
                "No countdowns yet. Try `/countdown New Year` or `/countdown 2026-12-31 Trip`."
            ));
        } else {
            for (IosgramAssistantReminders.Countdown c : list) {
                final int left = c.daysLeft();
                sb.append("- **").append(c.title).append("** (").append(IosgramAssistantReminders.formatDate(c.effectiveTargetMs())).append("): **")
                    .append(left <= 0 ? IosgramConfig.t("сегодня!", "today!") : IosgramConfig.t(IosgramAssistantReminders.formatDaysRu(left), left + " d"))
                    .append("**\n");
                m.addRow(
                    ActionButton.of(IosgramConfig.t("Карточка: ", "Card: ") + c.title, "cd_card", c.id),
                    ActionButton.of(IosgramConfig.t("Напомнить", "Remind"), "cd_sched", c.id),
                    ActionButton.of("X", "cd_del", c.id)
                );
            }
        }
        m.text = sb.toString().trim();
        m.addRow(ActionButton.primary(IosgramConfig.t("+ Добавить отсчёт", "+ Add countdown"), "cd_add_prompt", ""));
        host.addMessage(m);
    }

    // ---- QR, Cutout, Collage, PDF, Watermark ----

    private void handleQrCommand(String arg) {
        if (TextUtils.isEmpty(arg)) {
            final Message img = engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_IMAGE);
            if (img != null) {
                runQrScan(img.mediaPath);
                return;
            }
            host.promptTextInput(IosgramConfig.t("Создать QR-код", "Create QR code"), IosgramConfig.t("Ссылка, текст или WIFI:T:WPA;S:Name;P:Pass;;", "URL or text"), this::handleQrCommand);
            return;
        }
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final File f = IosgramAssistantCreative.generateQr(arg, true);
            AndroidUtilities.runOnUIThread(() -> {
                if (f != null) postImageResult(f.getAbsolutePath(), IosgramConfig.t("QR-код создан (акцентный стиль).", "QR code created."), false);
            });
        });
    }

    private void runQrScan(String path) {
        final String target = !TextUtils.isEmpty(path) ? path : (engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_IMAGE) != null ? engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_IMAGE).mediaPath : "");
        if (target.isEmpty()) return;
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final String decoded = IosgramAssistantCreative.scanQr(target);
            AndroidUtilities.runOnUIThread(() -> {
                if (TextUtils.isEmpty(decoded)) {
                    host.addMessage(Message.bot(IosgramConfig.t("QR-код или штрихкод на картинке не найден.", "No QR code found in the image.")));
                } else {
                    final Message m = Message.bot("**QR:**\n" + decoded);
                    m.providerTag = IosgramConfig.t("Локально", "Local");
                    m.addRow(ActionButton.primary(IosgramConfig.t("Копировать", "Copy"), "copy_text", decoded));
                    if (decoded.startsWith("http://") || decoded.startsWith("https://")) {
                        m.addRow(
                            ActionButton.of(IosgramConfig.t("Проверить ссылку", "Check URL"), "check_url", decoded),
                            ActionButton.of(IosgramConfig.t("Открыть", "Open"), "open_url", decoded)
                        );
                    }
                    host.addMessage(m);
                }
            });
        });
    }

    private void runCutout(String path) {
        final String target = !TextUtils.isEmpty(path) ? path : (engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_IMAGE) != null ? engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_IMAGE).mediaPath : "");
        if (target.isEmpty()) {
            host.addMessage(Message.bot(IosgramConfig.t("Прикрепи фото, чтобы вырезать фон.", "Attach a photo first.")));
            return;
        }
        final Message pending = pendingMsg(IosgramConfig.t("Вырезаю фон (ML Kit)...", "Removing background..."));
        IosgramAssistantDialog.ASSISTANT_HEAVY_QUEUE.postRunnable(() -> {
            final Bitmap src = IosgramAssistantCreative.decodeSampled(target, 1280);
            final Bitmap fg = src != null ? IosgramAssistantStickers.removeBackground(src) : null;
            if (src != null) src.recycle();
            File out = null;
            if (fg != null) {
                try {
                    out = new File(IosgramAssistantConfig.mediaDir(), "cutout_" + System.currentTimeMillis() + ".png");
                    IosgramAssistantMedia.savePng(fg, out);
                } catch (Throwable e) {
                    FileLog.e(e);
                    out = null;
                } finally {
                    fg.recycle();
                }
            }
            final File res = out;
            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                if (res == null) {
                    pending.text = IosgramConfig.t("Не удалось вырезать фон (нужны Google Play Services для модели ML Kit).", "Background removal failed.");
                    host.updateMessage(pending);
                    return;
                }
                pending.text = IosgramConfig.t("Фон удалён (PNG с прозрачностью).", "Background removed (transparent PNG).");
                pending.mediaType = IosgramAssistantModels.MEDIA_IMAGE;
                pending.mediaPath = res.getAbsolutePath();
                pending.addRow(
                    ActionButton.primary(IosgramConfig.t("Сделать стикер", "Make sticker"), "sticker_make", IosgramAssistantModels.jstr("path", res.getAbsolutePath(), "cutout", false, "outline", true)),
                    ActionButton.of(IosgramConfig.t("Отправить файлом", "Send as file"), "share_file", res.getAbsolutePath())
                );
                host.updateMessage(pending);
            });
        });
    }

    private void runCollage(String layout) {
        final ArrayList<Message> imgs = IosgramAssistantStore.get().findRecentMedia(host.getAccount(), IosgramAssistantModels.MEDIA_IMAGE, 4);
        final ArrayList<String> paths = new ArrayList<>();
        for (Message m : imgs) if (!TextUtils.isEmpty(m.mediaPath) && new File(m.mediaPath).exists()) paths.add(m.mediaPath);
        if (paths.size() < 2) {
            host.addMessage(Message.bot(IosgramConfig.t("Отправь минимум 2 фото, затем напиши `/collage`.", "Send at least 2 photos first.")));
            return;
        }
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final File out = IosgramAssistantCreative.renderCollage(paths, layout);
            AndroidUtilities.runOnUIThread(() -> {
                if (out == null) return;
                final Message m = Message.bot(IosgramConfig.t("Коллаж из " + paths.size() + " фото готов!", "Collage ready!"));
                m.mediaType = IosgramAssistantModels.MEDIA_IMAGE;
                m.mediaPath = out.getAbsolutePath();
                m.addRow(
                    ActionButton.of("2x1", "collage_layout", "2x1"),
                    ActionButton.of("1x2", "collage_layout", "1x2"),
                    ActionButton.of("1+2", "collage_layout", "1+2"),
                    ActionButton.of("2x2", "collage_layout", "2x2")
                );
                m.addRow(
                    ActionButton.primary(IosgramConfig.t("Отправить", "Send"), "share_media", out.getAbsolutePath()),
                    ActionButton.of(IosgramConfig.t("Сохранить", "Save"), "save_media", out.getAbsolutePath())
                );
                host.addMessage(m);
            });
        });
    }

    private void runPhotosToPdf() {
        final ArrayList<Message> imgs = IosgramAssistantStore.get().findRecentMedia(host.getAccount(), IosgramAssistantModels.MEDIA_IMAGE, 12);
        final ArrayList<String> paths = new ArrayList<>();
        for (Message m : imgs) if (!TextUtils.isEmpty(m.mediaPath) && new File(m.mediaPath).exists()) paths.add(m.mediaPath);
        if (paths.isEmpty()) {
            host.addMessage(Message.bot(IosgramConfig.t("Сначала отправь фото (до 12 штук).", "Send photos first (up to 12).")));
            return;
        }
        final Message pending = pendingMsg(IosgramConfig.t("Собираю PDF (" + paths.size() + " стр.)...", "Building PDF..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final File pdf = IosgramAssistantCreative.imagesToPdf(paths);
            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                if (pdf == null) {
                    pending.text = IosgramConfig.t("Не удалось создать PDF.", "Failed to create PDF.");
                    host.updateMessage(pending);
                    return;
                }
                pending.text = IosgramConfig.t("PDF готов (" + paths.size() + " стр., " + IosgramAssistantConfig.formatBytes(pdf.length()) + ").", "PDF ready.");
                pending.mediaType = IosgramAssistantModels.MEDIA_FILE;
                pending.mediaPath = pdf.getAbsolutePath();
                pending.mediaMetaJson = IosgramAssistantModels.jstr("name", pdf.getName(), "size", pdf.length());
                pending.addRow(
                    ActionButton.primary(IosgramConfig.t("Отправить", "Share"), "share_file", pdf.getAbsolutePath()),
                    ActionButton.of(IosgramConfig.t("Сохранить", "Save"), "save_media", pdf.getAbsolutePath())
                );
                host.updateMessage(pending);
            });
        });
    }

    private void runWatermark(String text, boolean corner) {
        final Message img = engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_IMAGE);
        if (img == null) {
            host.addMessage(Message.bot(IosgramConfig.t("Сначала отправь фото.", "Send a photo first.")));
            return;
        }
        if (TextUtils.isEmpty(text)) {
            host.promptTextInput(IosgramConfig.t("Водяной знак", "Watermark"), "@channel", t -> {
                if (!TextUtils.isEmpty(t)) runWatermark(t, corner);
            });
            return;
        }
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final File out = IosgramAssistantCreative.applyWatermark(img.mediaPath, text, corner);
            AndroidUtilities.runOnUIThread(() -> {
                if (out != null) postImageResult(out.getAbsolutePath(), IosgramConfig.t("Водяной знак нанесён.", "Watermark applied."), false);
            });
        });
    }

    // ---- Video -> Round, Audio Trim/Speed, Downloader, song.link ----

    private void runVideoToRound() {
        final Message vid = engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_VIDEO);
        if (vid == null) {
            host.addMessage(Message.bot(IosgramConfig.t("Отправь или перешли видео, чтобы превратить его в кружок.", "Send a video first.")));
            return;
        }
        host.shareToChat("", vid.mediaPath, IosgramAssistantModels.MEDIA_ROUND, vid.mediaMetaJson);
    }

    private void handleAudioTrim(String arg) {
        final Message aud = engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_AUDIO);
        if (aud == null) {
            host.addMessage(Message.bot(IosgramConfig.t("Сначала отправь аудио/трек.", "Send an audio track first.")));
            return;
        }
        if (TextUtils.isEmpty(arg)) {
            host.promptTextInput(IosgramConfig.t("Обрезать трек", "Trim audio"), "0:15 - 0:45", this::handleAudioTrim);
            return;
        }
        final String[] parts = arg.split("[-–—\\s]+");
        if (parts.length < 2) {
            host.showToast(IosgramConfig.t("Укажи интервал, напр. `0:15 - 0:45`.", "Specify range, e.g. `0:15 - 0:45`."));
            return;
        }
        final int s = IosgramAssistantAudio.parseTimeToSec(parts[0]);
        final int e = IosgramAssistantAudio.parseTimeToSec(parts[1]);
        if (s < 0 || e <= s) return;
        final Message pending = pendingMsg(IosgramConfig.t("Обрезаю аудио (" + parts[0] + " - " + parts[1] + ")...", "Trimming audio..."));
        IosgramAssistantDialog.ASSISTANT_HEAVY_QUEUE.postRunnable(() -> {
            final File out = IosgramAssistantAudio.trimAudio(aud.mediaPath, s, e);
            final boolean hitCap = IosgramAssistantAudio.consumeLastCapHit();
            final String title = aud.meta().optString("title", "Trimmed") + (hitCap ? IosgramConfig.t(" (лимит 8 мин)", " (capped at 8 min)") : "");
            AndroidUtilities.runOnUIThread(() -> finishAudioFile(pending, out, title, aud.meta().optString("artist", "")));
        });
    }

    private void handleAudioSpeed(String arg) {
        final Message aud = engine.findLastMediaPublic(IosgramAssistantModels.MEDIA_AUDIO);
        if (aud == null) {
            host.addMessage(Message.bot(IosgramConfig.t("Сначала отправь аудио/трек.", "Send an audio track first.")));
            return;
        }
        float sp = 0.85f;
        final String a = arg == null ? "" : arg.toLowerCase(Locale.US).trim();
        if (a.contains("night") || a.contains("fast")) sp = 1.25f;
        else if (a.contains("slow")) sp = 0.82f;
        else if (!a.isEmpty()) {
            try { sp = Float.parseFloat(a.replace("x", "").replace(",", ".")); } catch (Throwable ignore) {}
        }
        final float speed = Math.max(0.55f, Math.min(1.65f, sp));
        final Message pending = pendingMsg(IosgramConfig.t("Меняю скорость аудио (" + speed + "x)...", "Changing audio speed..."));
        IosgramAssistantDialog.ASSISTANT_HEAVY_QUEUE.postRunnable(() -> {
            final File out = IosgramAssistantAudio.changeSpeedAudio(aud.mediaPath, speed);
            final boolean hitCap = IosgramAssistantAudio.consumeLastCapHit();
            final String suffix = (speed < 0.98f ? " (slowed)" : (speed > 1.02f ? " (nightcore)" : ""))
                + (hitCap ? IosgramConfig.t(" (лимит 8 мин)", " (capped at 8 min)") : "");
            AndroidUtilities.runOnUIThread(() -> finishAudioFile(pending, out, aud.meta().optString("title", "Track") + suffix, aud.meta().optString("artist", "")));
        });
    }

    private void finishAudioFile(Message pending, File out, String title, String artist) {
        pending.isPending = false;
        if (out == null) {
            pending.text = IosgramConfig.t("Не удалось обработать аудио.", "Audio processing failed.");
            host.updateMessage(pending);
            return;
        }
        pending.text = IosgramConfig.t("Готово: **" + title + "**", "Ready: **" + title + "**");
        pending.mediaType = IosgramAssistantModels.MEDIA_AUDIO;
        pending.mediaPath = out.getAbsolutePath();
        pending.mediaMetaJson = IosgramAssistantEngine.buildTrackMetaJson(title, artist, "", 0, "", 0L, false, IosgramAssistantMedia.extensionOf(out.getName()));
        pending.addRow(
            ActionButton.primary(IosgramConfig.t("Отправить", "Send"), "share_media", out.getAbsolutePath()),
            ActionButton.of(IosgramConfig.t("Сохранить", "Save"), "save_media", out.getAbsolutePath())
        );
        host.updateMessage(pending);
    }

    void handleDownload(String arg, boolean audioOnly) {
        final String url = IosgramAssistantFonts.extractFirstUrl(arg);
        if (TextUtils.isEmpty(url)) {
            host.promptTextInput(IosgramConfig.t("Скачать по ссылке", "Download from URL"), "https://...", u -> {
                if (!TextUtils.isEmpty(u)) handleDownload(u, audioOnly);
            });
            return;
        }
        if (IosgramAssistantDownloader.isTelegramPostUrl(url)) {
            engine.runDownloadTelegramLink(url);
            return;
        }
        final Message pending = pendingMsg(IosgramConfig.t(
            audioOnly ? "Ищу и загружаю аудио..." : "Ищу и загружаю медиа...",
            audioOnly ? "Resolving & downloading audio..." : "Resolving & downloading media..."
        ));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final IosgramAssistantDownloader.DownloadResult dr = IosgramAssistantDownloader.download(url, audioOnly);
            String imgMeta = "";
            String vidMeta = "";
            if (dr.file != null && dr.mediaType == IosgramAssistantModels.MEDIA_IMAGE) {
                final IosgramAssistantMedia.ImageInfo ii = IosgramAssistantMedia.probeImage(dr.file.getAbsolutePath());
                imgMeta = IosgramAssistantModels.jstr("w", ii.width, "h", ii.height, "size", dr.file.length(), "name", dr.file.getName());
            } else if (dr.file != null && (dr.mediaType == IosgramAssistantModels.MEDIA_VIDEO || dr.mediaType == IosgramAssistantModels.MEDIA_ROUND)) {
                final int[] vi = IosgramAssistantDialog.prewarmVideoThumb(dr.file.getAbsolutePath());
                final int vw = vi != null ? vi[0] : 0;
                final int vh = vi != null ? vi[1] : 0;
                final int vd = vi != null ? vi[2] : 0;
                vidMeta = IosgramAssistantModels.jstr("name", dr.file.getName(), "size", dr.file.length(),
                    "width", vw, "height", vh, "duration", vd);
            }
            final String finalImgMeta = imgMeta;
            final String finalVidMeta = vidMeta;
            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                pending.buttons.clear();
                if (dr.file == null) {
                    pending.text = dr.error;
                    final String retryJson = IosgramAssistantModels.jstr("url", url, "audio", audioOnly);
                    if ("byedpi".equals(dr.actionHint)) {
                        pending.addRow(
                            ActionButton.primary(IosgramConfig.t("Открыть: ByeDPI", "Open: ByeDPI"), "open_setting", "screen_byedpi"),
                            ActionButton.of(IosgramConfig.t("Источники музыки", "Music sources"), "open_setting", "screen_music_sources")
                        );
                        pending.addRow(ActionButton.of(IosgramConfig.t("Повторить", "Retry"), "dl_url", retryJson));
                    } else if ("music_sources".equals(dr.actionHint)) {
                        pending.addRow(
                            ActionButton.primary(IosgramConfig.t("Источники музыки", "Music sources"), "open_setting", "screen_music_sources"),
                            ActionButton.of(IosgramConfig.t("Повторить", "Retry"), "dl_url", retryJson)
                        );
                    } else if ("cobalt".equals(dr.actionHint)) {
                        pending.addRow(
                            ActionButton.of(IosgramConfig.t("Повторить", "Retry"), "dl_url", retryJson),
                            ActionButton.of(IosgramConfig.t("Настроить Cobalt URL", "Configure Cobalt"), "open_settings", "")
                        );
                    } else {
                        pending.addRow(ActionButton.of(IosgramConfig.t("Повторить", "Retry"), "dl_url", retryJson));
                    }
                    host.updateMessage(pending);
                    return;
                }
                final String label = dr.title.isEmpty() ? dr.file.getName() : dr.title;
                pending.text = IosgramConfig.t("Скачано: **", "Downloaded: **") + label + "** ("
                    + IosgramAssistantConfig.formatBytes(dr.file.length()) + ")"
                    + (dr.note.isEmpty() ? "." : (" — *" + dr.note + "*."));
                pending.mediaType = dr.mediaType;
                pending.mediaPath = dr.file.getAbsolutePath();
                if (dr.mediaType == IosgramAssistantModels.MEDIA_AUDIO) {
                    pending.mediaMetaJson = IosgramAssistantEngine.buildTrackMetaJson(
                        dr.title, dr.artist, "", 0, "", 0L, false, IosgramAssistantMedia.extensionOf(dr.file.getName()));
                } else if (dr.mediaType == IosgramAssistantModels.MEDIA_IMAGE) {
                    pending.mediaMetaJson = finalImgMeta;
                } else if (!finalVidMeta.isEmpty()) {
                    pending.mediaMetaJson = finalVidMeta;
                } else {
                    pending.mediaMetaJson = IosgramAssistantModels.jstr("name", dr.file.getName(), "size", dr.file.length());
                }
                final String idJson = IosgramAssistantModels.jstr("id", pending.id);
                pending.addRow(
                    ActionButton.primary(IosgramConfig.t("Отправить", "Send"), "share_media", idJson),
                    ActionButton.of(IosgramConfig.t("Сохранить", "Save"), "save_media", idJson)
                );
                if (dr.mediaType == IosgramAssistantModels.MEDIA_VIDEO) {
                    pending.addRow(ActionButton.of(IosgramConfig.t("В кружок", "To round"), "video_to_round", ""));
                } else if (dr.mediaType == IosgramAssistantModels.MEDIA_AUDIO) {
                    pending.addRow(
                        ActionButton.of(IosgramConfig.t("лапслок", "lowercase"), "track_case", IosgramAssistantModels.jstr("id", pending.id, "m", IosgramAssistantFonts.CASE_LOWER)),
                        ActionButton.of(IosgramConfig.t("Шрифты", "Fonts"), "track_font_picker", idJson),
                        ActionButton.of(IosgramConfig.t("Обложка", "Cover"), "pick_cover", IosgramAssistantModels.jstr("a", pending.id))
                    );
                }
                host.updateMessage(pending);
            });
        });
    }

    private void handleSongLink(String arg) {
        final String url = IosgramAssistantFonts.extractFirstUrl(arg);
        if (TextUtils.isEmpty(url)) {
            host.addMessage(Message.bot(IosgramConfig.t("Укажи ссылку на трек: `/songlink https://open.spotify.com/...`", "Paste a track link after `/songlink`.")));
            return;
        }
        final Message pending = pendingMsg(IosgramConfig.t("Ищу трек на платформах...", "Looking up song.link..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final String card = IosgramAssistantDownloader.lookupSongLink(url);
            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                pending.text = TextUtils.isEmpty(card)
                    ? IosgramConfig.t("Не удалось найти этот трек в song.link.", "Could not find this track on song.link.")
                    : card;
                host.updateMessage(pending);
            });
        });
    }

    void handleUrlCheck(String arg) {
        final String url = IosgramAssistantFonts.extractFirstUrl(arg);
        if (TextUtils.isEmpty(url)) return;
        final String localReport = IosgramAssistantGuides.checkUrlSafety(url);
        final Message pending = Message.pending(localReport + "\n\n"
            + IosgramConfig.t("Проверяю редиректы и заголовки (без JS и cookie)...", "Checking redirects and headers (no JS/cookies)..."));
        pending.providerTag = IosgramConfig.t("Безопасность", "Safety");
        host.addMessage(pending);

        final int acc = host.getAccount();
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final IosgramAssistantGuides.UrlInspection info = IosgramAssistantGuides.inspectUrlSafe(acc, url, 0);
            final StringBuilder sb = new StringBuilder(localReport);
            if (info.blockedPrivate) {
                sb.append("\n\n- **").append(IosgramConfig.t("Сетевая проверка заблокирована:", "Network probe blocked:")).append("** ")
                    .append(IosgramConfig.t("ссылка ведёт на локальный/приватный адрес.", "URL points to a local/private address."));
            } else if (info.viaTelegram) {
                sb.append("\n\n**").append(IosgramConfig.t("Превью через Telegram (прямой доступ недоступен):", "Preview via Telegram (direct probe unavailable):")).append("**\n");
                if (!info.siteName.isEmpty()) sb.append("- ").append(IosgramConfig.t("Сайт", "Site")).append(": ").append(info.siteName).append("\n");
                if (!info.title.isEmpty()) sb.append("- ").append(IosgramConfig.t("Заголовок", "Title")).append(": ").append(info.title).append("\n");
                if (!info.description.isEmpty()) sb.append("- ").append(IosgramConfig.t("Описание", "Description")).append(": ").append(info.description).append("\n");
                if (!info.finalUrl.isEmpty() && !info.finalUrl.equals(url)) {
                    sb.append("- ").append(IosgramConfig.t("Конечный адрес", "Final URL")).append(": `").append(info.finalUrl).append("`\n");
                    sb.append("\n").append(IosgramAssistantGuides.checkUrlSafety(info.finalUrl));
                }
            } else if (info.statusCode > 0) {
                sb.append("\n\n**").append(IosgramConfig.t("Сетевая проверка (без JS/cookie):", "Network probe (no JS/cookies):")).append("**\n");
                sb.append("- HTTP: `").append(info.statusCode).append("`");
                if (!info.contentType.isEmpty()) sb.append(", `").append(info.contentType).append("`");
                sb.append("\n");
                if (info.binaryDownload) {
                    sb.append("- **").append(IosgramConfig.t("Внимание:", "Warning:")).append("** ")
                        .append(IosgramConfig.t("сервер отдаёт бинарный файл/установщик — не скачивай от незнакомцев!", "server returns a binary/installer file — do not download from strangers!")).append("\n");
                }
                if (!info.redirectChain.isEmpty()) {
                    sb.append("- ").append(IosgramConfig.t("Редиректы", "Redirects")).append(" (").append(info.redirectChain.size()).append(") -> `").append(info.finalUrl).append("`\n");
                    sb.append("\n").append(IosgramAssistantGuides.checkUrlSafety(info.finalUrl));
                }
                if (!info.title.isEmpty()) sb.append("\n- ").append(IosgramConfig.t("Заголовок", "Title")).append(": ").append(info.title);
                if (!info.description.isEmpty()) sb.append("\n- ").append(IosgramConfig.t("Описание", "Description")).append(": ").append(info.description);
            } else if (!info.error.isEmpty()) {
                sb.append("\n\n").append(IosgramConfig.t(
                    "Не удалось получить заголовки сайта (`" + info.error + "`) — возможна блокировка или нужен VPN.",
                    "Could not fetch site headers (`" + info.error + "`) — site may be blocked or unreachable."
                ));
            }
            sb.append("\n\n*").append(IosgramConfig.t(
                "Базы Google Safe Browsing / VirusTotal не подключены — это проверка адреса, редиректов и заголовков.",
                "Not backed by Google Safe Browsing / VirusTotal — this checks URL structure, redirects, and headers."
            )).append("*");

            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                pending.text = sb.toString().trim();
                pending.buttons.clear();
                if (!info.blockedPrivate && !info.binaryDownload && IosgramAssistantConfig.hasAnyAiConfigured()) {
                    pending.addRow(ActionButton.of(IosgramConfig.t("Оценить сайт (ИИ)", "Evaluate site (AI)"), "fetch_url_ai", info.finalUrl.isEmpty() ? url : info.finalUrl));
                }
                host.updateMessage(pending);
            });
        });
    }

    // ---- Digests & Stats ----

    private void postUnreadDigest() {
        final int acc = host.getAccount();
        final MessagesController mc = MessagesController.getInstance(acc);
        final ArrayList<TLGen_Dialog> dialogs = mc.getAllDialogs();
        final ArrayList<TLGen_Dialog> unread = new ArrayList<>();
        if (dialogs != null) {
            for (TLGen_Dialog d : dialogs) {
                if (d != null && d.unread_count > 0
                        && !DialogObject.isEncryptedDialog(d.id)
                        && !IosgramAssistantDialog.isAssistant(d.id)) {
                    unread.add(d);
                }
            }
        }
        Collections.sort(unread, (a, b) -> Integer.compare(b.unread_count, a.unread_count));
        if (unread.isEmpty()) {
            host.addMessage(Message.bot(IosgramConfig.t("Все чаты прочитаны!", "All caught up!")));
            return;
        }
        final StringBuilder sb = new StringBuilder("**").append(IosgramConfig.t("Непрочитанные чаты", "Unread chats")).append("**\n\n");
        int shown = 0;
        for (TLGen_Dialog d : unread) {
            if (shown++ >= 15) break;
            final String name = DialogObject.getDialogTitle(mc.getUserOrChat(d.id));
            final boolean muted = mc.isDialogMuted(d.id, 0);
            sb.append("- **").append(TextUtils.isEmpty(name) ? String.valueOf(d.id) : name).append("**: `")
                .append(d.unread_count).append("`").append(muted ? " *(без звука)*" : "").append("\n");
        }
        final Message m = Message.bot(sb.toString().trim());
        m.providerTag = IosgramConfig.t("Локально", "Local");
        host.addMessage(m);
    }

    private void postDeletedDigest() {
        final int acc = host.getAccount();
        final Message m = Message.bot(IosgramConfig.t(
            "**Сохранённые удалённые сообщения**\n\n"
                + "- Функция: " + (IosgramDeleted.enabled() ? "**включена**" : "**выключена**") + "\n"
                + "- Фильтр: " + IosgramDeleted.filterSummary(acc) + "\n"
                + "- Есть локальные записи: " + (IosgramDeleted.hasDataForAccount(acc) ? "**да**" : "нет") + "\n\n"
                + "Удалённые сообщения помечаются прямо в чатах. Перешли любое сообщение сюда, чтобы разобрать его или проверить историю правок.",
            "**Saved Deleted Messages**\n- Enabled: " + IosgramDeleted.enabled() + "\n- Has local records: " + IosgramDeleted.hasDataForAccount(acc)
        ));
        m.providerTag = IosgramConfig.t("Локально", "Local");
        m.addRow(ActionButton.of(IosgramConfig.t("Настройки приватности", "Privacy settings"), "open_setting", "keep_deleted"));
        host.addMessage(m);
    }

    private void postEditsDigest() {
        final int acc = host.getAccount();
        final Message m = Message.bot(IosgramConfig.t(
            "**История редактирования сообщений**\n\n"
                + "- Функция: " + (IosgramEditHistory.enabled() ? "**включена**" : "**выключена**") + "\n"
                + "- Есть сохранённые версии: " + (IosgramEditHistory.hasDataForAccount(acc) ? "**да**" : "нет") + "\n\n"
                + "Перешли сюда отредактированное сообщение из любого чата (через «В ассистента») — я покажу все сохранённые версии и различия!",
            "**Edit History**\n- Enabled: " + IosgramEditHistory.enabled() + "\n- Has saved versions: " + IosgramEditHistory.hasDataForAccount(acc)
        ));
        m.providerTag = IosgramConfig.t("Локально", "Local");
        m.addRow(ActionButton.of(IosgramConfig.t("Настройка истории правок", "Edit history setting"), "open_setting", "edit_history"));
        host.addMessage(m);
    }

    private void openStatsPicker() {
        final int acc = host.getAccount();
        final MessagesController mc = MessagesController.getInstance(acc);
        final ArrayList<TLGen_Dialog> dialogs = mc.getAllDialogs();
        final Message m = Message.bot(IosgramConfig.t("Выбери чат для локальной статистики (0 токенов):", "Pick a chat for local stats (0 tokens):"));
        m.providerTag = IosgramConfig.t("Статистика", "Stats");
        if (dialogs != null) {
            int added = 0;
            for (TLGen_Dialog d : dialogs) {
                if (d == null || d.id == 0L
                        || DialogObject.isEncryptedDialog(d.id)
                        || IosgramAssistantDialog.isAssistant(d.id)) {
                    continue;
                }
                final String name = DialogObject.getDialogTitle(mc.getUserOrChat(d.id));
                if (TextUtils.isEmpty(name)) continue;
                m.addRow(ActionButton.of(name, "open_stats", String.valueOf(d.id)));
                if (++added >= 6) break;
            }
        }
        host.addMessage(m);
    }

    private void openStatsForDialog(long dialogId) {
        final BaseFragment frag = host.getFragment();
        if (frag != null) IosgramStatsSheet.show(frag, dialogId);
    }

    // ---- Custom AI Styles & /imagine ----

    private void postCustomStyles() {
        final ArrayList<IosgramAssistantConfig.CustomStyle> list = IosgramAssistantConfig.getCustomStyles();
        final StringBuilder sb = new StringBuilder("**").append(IosgramConfig.t("Сохранённые стили ИИ", "Saved AI styles")).append("**\n")
            .append(IosgramConfig.t("Они также доступны прямо в поле ввода любого чата (долгое нажатие на кнопку отправки -> iOSgram).\n\n", "Also available in any chat composer (long-press Send -> iOSgram).\n\n"));
        final Message m = Message.bot("");
        m.providerTag = IosgramConfig.t("Локально", "Local");
        if (list.isEmpty()) {
            sb.append(IosgramConfig.t("Пока нет своих стилей.", "No custom styles yet."));
        } else {
            for (IosgramAssistantConfig.CustomStyle st : list) {
                sb.append("- **").append(st.name).append(":** ").append(st.instruction).append("\n");
                m.addRow(ActionButton.of(IosgramConfig.t("Удалить: ", "Delete: ") + st.name, "style_del", st.id));
            }
        }
        m.text = sb.toString().trim();
        m.addRow(ActionButton.primary(IosgramConfig.t("+ Добавить стиль", "+ Add style"), "style_add_prompt", ""));
        host.addMessage(m);
    }

    private void handleImagine(String prompt) {
        if (TextUtils.isEmpty(prompt)) {
            host.promptTextInput(IosgramConfig.t("Сгенерировать картинку", "Generate image"), IosgramConfig.t("Описание на английском или русском...", "Prompt..."), this::handleImagine);
            return;
        }
        final Message pending = pendingMsg(IosgramConfig.t("Генерирую изображение (Flux)...", "Generating image..."));
        IosgramAssistantLlm.generateImageAsync(prompt, file -> {
            pending.isPending = false;
            pending.text = IosgramConfig.t("Готово!", "Done!");
            pending.mediaType = IosgramAssistantModels.MEDIA_IMAGE;
            pending.mediaPath = file.getAbsolutePath();
            pending.providerTag = "Cloudflare Flux";
            pending.addRow(
                ActionButton.primary(IosgramConfig.t("Отправить", "Send"), "share_media", file.getAbsolutePath()),
                ActionButton.of(IosgramConfig.t("Сохранить", "Save"), "save_media", file.getAbsolutePath())
            );
            host.updateMessage(pending);
        }, err -> {
            pending.isPending = false;
            pending.text = err;
            pending.addRow(ActionButton.primary(IosgramConfig.t("Гайд Cloudflare", "Cloudflare Guide"), "key_guide", IosgramAssistantConfig.P_CLOUDFLARE));
            host.updateMessage(pending);
        });
    }

    // ---- Utilities ----

    private Message pendingMsg(String text) {
        final Message m = Message.bot(text);
        m.isPending = true;
        host.addMessage(m);
        return m;
    }

    private void postImageResult(String path, String caption, boolean isSticker) {
        final Message m = Message.bot(caption);
        m.mediaType = isSticker ? IosgramAssistantModels.MEDIA_STICKER : IosgramAssistantModels.MEDIA_IMAGE;
        m.mediaPath = path;
        m.providerTag = IosgramConfig.t("Локально", "Local");
        m.addRow(
            ActionButton.primary(IosgramConfig.t("Отправить", "Send"), isSticker ? "share_sticker" : "share_media", path),
            ActionButton.of(IosgramConfig.t("Сохранить", "Save"), "save_media", path)
        );
        host.addMessage(m);
    }

    private static JSONObject parseJson(String raw) {
        try { return TextUtils.isEmpty(raw) ? new JSONObject() : new JSONObject(raw); } catch (Throwable ignore) { return new JSONObject(); }
    }

    private static String readTextFileOrRaw(String pathOrRaw) {
        if (TextUtils.isEmpty(pathOrRaw)) return "";
        if (!pathOrRaw.contains("<")) {
            final File f = new File(pathOrRaw);
            if (f.exists() && f.length() < 128 * 1024) {
                try (java.io.FileInputStream fis = new java.io.FileInputStream(f)) {
                    final byte[] b = new byte[(int) f.length()];
                    final int n = fis.read(b);
                    return new String(b, 0, Math.max(0, n), StandardCharsets.UTF_8);
                } catch (Throwable ignore) {
                }
            }
        }
        return pathOrRaw;
    }

    // ---- Full Language / All Strings Editor ----

    private void handleLangCommand(String rawArg) {
        final String arg = rawArg == null ? "" : rawArg.trim();
        if (arg.isEmpty()) {
            postLangHub();
            return;
        }
        final int sp = arg.indexOf(' ');
        final String sub = (sp > 0 ? arg.substring(0, sp) : arg).toLowerCase(Locale.ROOT);
        final String rest = sp > 0 ? arg.substring(sp + 1).trim() : "";

        switch (sub) {
            case "find":
            case "search":
            case "найти":
            case "поиск":
                if (rest.isEmpty()) {
                    handleAction("lang_find_prompt", "");
                } else {
                    runLangFind(rest);
                }
                return;
            case "set":
            case "edit":
            case "изменить":
            case "задать": {
                final String[] kv = splitPair(rest, "=>", "->", "=");
                if (kv == null) {
                    host.addMessage(Message.bot(IosgramConfig.t(
                        "Используй формат: `/lang set В сети = Тут` или `/lang set Online = Here`.",
                        "Use format: `/lang set Online = Here`."
                    )));
                } else {
                    runLangSet(kv[0], kv[1]);
                }
                return;
            }
            case "reset":
            case "del":
            case "сбросить":
                if (rest.isEmpty()) {
                    host.addMessage(Message.bot(IosgramConfig.t("Укажи ключ: `/lang reset Online`.", "Specify key: `/lang reset Online`.")));
                } else {
                    runLangSet(rest, "");
                }
                return;
            case "replace":
            case "заменить": {
                final String[] kv = splitPair(rest, "=>", "->", "|");
                if (kv == null || kv[0].isEmpty()) {
                    host.addMessage(Message.bot(IosgramConfig.t(
                        "Используй формат: `/lang replace сообщение => письмо`.",
                        "Use format: `/lang replace message => note`."
                    )));
                } else {
                    runLangReplace(kv[0], kv[1], true);
                }
                return;
            }
            case "preset":
            case "пресет":
                if (rest.isEmpty()) postLangPresetsMenu();
                else runLangPreset(rest.toLowerCase(Locale.ROOT));
                return;
            case "style":
            case "стиль":
                if (rest.isEmpty()) handleAction("lang_style_prompt", "core");
                else requestAiLangStyle(rest, "core", 0);
                return;
            case "export":
            case "экспорт":
                runLangExport(rest.isEmpty() ? "xml_full" : rest.toLowerCase(Locale.ROOT));
                return;
            case "list":
            case "список":
                postLangList();
                return;
            case "undo":
            case "откат":
                handleAction("lang_undo", "");
                return;
            case "clear":
            case "сброс":
                handleAction("lang_reset_all", "");
                return;
            case "toggle":
                handleAction("lang_toggle", "");
                return;
            default: {
                final String[] kv = splitPair(arg, "=>", "->", "=");
                if (kv != null && !kv[0].isEmpty()) {
                    runLangSet(kv[0], kv[1]);
                } else {
                    runLangFind(arg);
                }
            }
        }
    }

    private void postLangHub() {
        final Message pending = pendingMsg(IosgramConfig.t("Индексирую все строки языка...", "Indexing all language strings..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final int total = IosgramLangCustomizer.loadFullDictionary().size();
            final int edited = IosgramLangCustomizer.customCount();
            final boolean on = IosgramLangCustomizer.isEnabled();
            final String active = IosgramAssistantLangGen.activeLangName();
            final boolean hasUndo = IosgramLangCustomizer.hasUndoSnapshot();
            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                pending.providerTag = IosgramConfig.t("Язык", "Language");
                pending.text = IosgramConfig.t(
                    "**Редактор языка (все строки)**\n\n"
                        + "Текущий язык: **" + active + "**\n"
                        + "Доступно строк: **" + total + "** (Telegram XML, все `R.string`, plural-формы, iOS `@*`, `tab:*`, `i18n:*`)\n"
                        + "Изменено: **" + edited + "** (" + (on ? "включено" : "выключено") + ")\n\n"
                        + "Быстрые команды:\n"
                        + "- `/lang find <слово>` — найти любую строку\n"
                        + "- `/lang set В сети = Тут` — изменить по тексту или ключу\n"
                        + "- `/lang replace сообщение => письмо` — заменить везде\n"
                        + "- `/lang style пиратский` — переписать стиль через ИИ\n"
                        + "- Или просто пришли сюда `.xml` / `.json` файл локализации.",
                    "**Full Language Editor (all strings)**\n\n"
                        + "Active: **" + active + "**\n"
                        + "Strings indexed: **" + total + "** (Telegram XML, `R.string`, plurals, iOS `@*`, `tab:*`, `i18n:*`)\n"
                        + "Edited: **" + edited + "** (" + (on ? "enabled" : "disabled") + ")\n\n"
                        + "Commands: `/lang find`, `/lang set Online = Here`, `/lang replace old => new`, `/lang style <vibe>`, or attach any `.xml`/`.json` langpack."
                );
                pending.addRow(
                    ActionButton.primary(IosgramConfig.t("Найти строку", "Find string"), "lang_find_prompt", ""),
                    ActionButton.of(IosgramConfig.t("Изменить строку", "Edit string"), "lang_set_prompt", "")
                );
                pending.addRow(
                    ActionButton.of(IosgramConfig.t("Заменить везде", "Replace all"), "lang_replace_prompt", ""),
                    ActionButton.of(IosgramConfig.t("Пресеты (0 ток.)", "Presets (0 tok)"), "lang_presets_menu", "")
                );
                pending.addRow(
                    ActionButton.of(IosgramConfig.t("Стиль через ИИ", "AI style"), "lang_style_prompt", "core"),
                    ActionButton.of(IosgramConfig.t("Мои правки (" + edited + ")", "My edits (" + edited + ")"), "lang_list", "")
                );
                pending.addRow(
                    ActionButton.of(IosgramConfig.t("Экспорт XML (весь)", "Export XML (full)"), "lang_export", "xml_full"),
                    ActionButton.of(IosgramConfig.t("Экспорт JSON", "Export JSON"), "lang_export", "json")
                );
                pending.addRow(
                    ActionButton.of(on ? IosgramConfig.t("Выкл. правки", "Disable") : IosgramConfig.t("Вкл. правки", "Enable"), "lang_toggle", ""),
                    ActionButton.of(IosgramConfig.t("Экран «Свой язык»", "Open editor UI"), "lang_open_ui", "")
                );
                if (hasUndo || edited > 0) {
                    if (hasUndo && edited > 0) {
                        pending.addRow(
                            ActionButton.of(IosgramConfig.t("Откатить", "Undo"), "lang_undo", ""),
                            ActionButton.of(IosgramConfig.t("Сбросить всё", "Reset all"), "lang_reset_all", "")
                        );
                    } else if (hasUndo) {
                        pending.addRow(ActionButton.of(IosgramConfig.t("Откатить", "Undo"), "lang_undo", ""));
                    } else {
                        pending.addRow(ActionButton.of(IosgramConfig.t("Сбросить всё", "Reset all"), "lang_reset_all", ""));
                    }
                }
                host.updateMessage(pending);
            });
        });
    }

    private void postLangPresetsMenu() {
        final Message m = Message.bot(IosgramConfig.t(
            "**Офлайн-пресеты по всем строкам (0 токенов)**\n"
                + "Плейсхолдеры (`%s`, `%d`, `%1$s`), HTML-теги, ссылки и служебные форматы дат сохраняются нетронутыми. Перед применением делается снимок для отката.",
            "**Offline presets across all strings (0 tokens)**\n"
                + "Placeholders, HTML tags, URLs and date formatters are preserved. An undo snapshot is saved automatically."
        ));
        m.providerTag = IosgramConfig.t("Локально", "Local");
        m.addRow(
            ActionButton.of(IosgramConfig.t("Всё строчными", "lowercase all"), "lang_preset", "lower_all"),
            ActionButton.of(IosgramConfig.t("1-я строчная", "lower first"), "lang_preset", "lower_first")
        );
        m.addRow(
            ActionButton.of(IosgramConfig.t("ВСЁ ЗАГЛАВНЫМИ", "UPPERCASE"), "lang_preset", "upper"),
            ActionButton.of(IosgramConfig.t("Каждое Слово", "Title Case"), "lang_preset", "title")
        );
        m.addRow(
            ActionButton.of(IosgramConfig.t("Без точек в конце", "Trim trailing dots"), "lang_preset", "no_dots"),
            ActionButton.of(IosgramConfig.t("Заменить ё -> е", "Replace yo -> e"), "lang_preset", "e_from_yo")
        );
        host.addMessage(m);
    }

    private void runLangFind(String query) {
        if (TextUtils.isEmpty(query)) return;
        final Message pending = pendingMsg(IosgramConfig.t("Ищу «" + query + "»...", "Searching \"" + query + "\"..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final List<String[]> hits = IosgramAssistantLangGen.find(query, 18);
            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                pending.providerTag = IosgramConfig.t("Язык", "Language");
                if (hits.isEmpty()) {
                    pending.text = IosgramConfig.t(
                        "По запросу **«" + query + "»** ничего не найдено. Если это надпись внутри iOSgram, можно переопределить её прямо: `/lang set txt:" + query + " = новый текст`.",
                        "No strings matched **\"" + query + "\"**. For custom iOSgram labels, try `/lang set txt:" + query + " = new text`."
                    );
                    host.updateMessage(pending);
                    return;
                }
                final StringBuilder sb = new StringBuilder();
                sb.append(IosgramConfig.t(
                    "Найдено по **«" + query + "»** (показано " + hits.size() + "):\n\n",
                    "Matches for **\"" + query + "\"** (showing " + hits.size() + "):\n\n"
                ));
                for (int i = 0; i < hits.size(); i++) {
                    final String k = hits.get(i)[0];
                    final String v = hits.get(i)[1];
                    final String cur = IosgramLangCustomizer.getCustom(k);
                    final String one = (v == null ? "" : v.replace("\n", "\\n"));
                    sb.append(i + 1).append(". `").append(k).append("` = ")
                        .append(one.length() > 55 ? one.substring(0, 52) + "..." : one);
                    if (cur != null) sb.append(" -> **").append(cur.replace("\n", "\\n")).append("**");
                    sb.append("\n");
                }
                pending.text = sb.toString().trim();
                final int btnCap = Math.min(6, hits.size());
                for (int i = 0; i < btnCap; i += 2) {
                    final String k1 = hits.get(i)[0];
                    final String lbl1 = k1.length() > 18 ? k1.substring(0, 16) + ".." : k1;
                    final String pay1 = IosgramAssistantModels.jstr("k", k1, "v", hits.get(i)[1]);
                    if (i + 1 < btnCap) {
                        final String k2 = hits.get(i + 1)[0];
                        final String lbl2 = k2.length() > 18 ? k2.substring(0, 16) + ".." : k2;
                        final String pay2 = IosgramAssistantModels.jstr("k", k2, "v", hits.get(i + 1)[1]);
                        pending.addRow(ActionButton.of(lbl1, "lang_set_key", pay1), ActionButton.of(lbl2, "lang_set_key", pay2));
                    } else {
                        pending.addRow(ActionButton.of(lbl1, "lang_set_key", pay1));
                    }
                }
                pending.addRow(
                    ActionButton.of(IosgramConfig.t("Заменить везде", "Replace all"), "lang_replace_prompt", ""),
                    ActionButton.of(IosgramConfig.t("Новый поиск", "Search again"), "lang_find_prompt", "")
                );
                host.updateMessage(pending);
            });
        });
    }

    private void runLangSet(String keyOrText, String newVal) {
        final Message pending = pendingMsg(IosgramConfig.t("Обновляю строку...", "Updating string..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final IosgramAssistantLangGen.SetResult res = IosgramAssistantLangGen.setSingle(keyOrText, newVal);
            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                pending.providerTag = IosgramConfig.t("Язык", "Language");
                pending.text = res.message;
                if (res.ok) {
                    applyAndRefreshLang();
                    pending.addRow(
                        ActionButton.of(IosgramConfig.t("Откатить", "Undo"), "lang_undo", ""),
                        ActionButton.of(IosgramConfig.t("Меню языка", "Language hub"), "lang_hub", "")
                    );
                    if (!TextUtils.isEmpty(newVal) && res.changedKeys.size() == 1) {
                        pending.addRow(ActionButton.of(IosgramConfig.t("Сбросить ключ", "Reset key"), "lang_reset_key", res.changedKeys.get(0)));
                    }
                } else if (!res.ambiguous.isEmpty()) {
                    final int cap = Math.min(4, res.ambiguous.size());
                    for (int i = 0; i < cap; i++) {
                        final String k = res.ambiguous.get(i)[0];
                        final String v = res.ambiguous.get(i)[1];
                        pending.addRow(ActionButton.of(k + " = " + (v.length() > 24 ? v.substring(0, 22) + ".." : v),
                            "lang_set_key", IosgramAssistantModels.jstr("k", k, "v", v)));
                    }
                }
                host.updateMessage(pending);
            });
        });
    }

    private void runLangReplace(String find, String replace, boolean ignoreCase) {
        final Message pending = pendingMsg(IosgramConfig.t(
            "Заменяю «" + find + "» -> «" + replace + "» по всем строкам...",
            "Replacing \"" + find + "\" -> \"" + replace + "\" across all strings..."
        ));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final IosgramAssistantLangGen.ApplyReport rep = IosgramAssistantLangGen.replaceAll(find, replace, ignoreCase);
            AndroidUtilities.runOnUIThread(() -> postLangReport(pending, rep, IosgramConfig.t(
                "Замена **«" + find + "» -> «" + replace + "»** завершена.",
                "Replace **\"" + find + "\" -> \"" + replace + "\"** complete."
            )));
        });
    }

    private void runLangPreset(String preset) {
        final Message pending = pendingMsg(IosgramConfig.t("Применяю пресет ко всем строкам...", "Applying preset to all strings..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final IosgramAssistantLangGen.ApplyReport rep = IosgramAssistantLangGen.applyStylePreset(preset);
            AndroidUtilities.runOnUIThread(() -> postLangReport(pending, rep, IosgramConfig.t(
                "Пресет `" + preset + "` применён.", "Preset `" + preset + "` applied."
            )));
        });
    }

    private void requestAiLangStyle(String styleDesc, String scope, int offset) {
        if (!IosgramAssistantConfig.hasAnyAiConfigured()) {
            host.addMessage(Message.bot(IosgramConfig.t(
                "Для стилизации через ИИ нужен API-ключ. Офлайн-пресеты, поиск и массовая замена работают **без ключа** (`/lang`).",
                "An AI API key is needed for AI styling. Offline presets, search, and find-replace work without a key (`/lang`)."
            )));
            return;
        }
        final Message pending = pendingMsg(IosgramConfig.t("Готовлю пакет строк для ИИ...", "Preparing string batch for AI..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final IosgramAssistantLangGen.StringSlice slice = IosgramAssistantLangGen.pickStringsForAi(scope, offset, 70);
            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                if (slice.items.isEmpty()) {
                    pending.text = IosgramConfig.t("Строки в выбранном диапазоне закончились.", "No more strings in this scope.");
                    host.updateMessage(pending);
                    return;
                }
                final JSONObject payload = new JSONObject();
                try {
                    for (Map.Entry<String, String> e : slice.items.entrySet()) payload.put(e.getKey(), e.getValue());
                } catch (Throwable ignore) {}
                pending.text = IosgramConfig.t(
                    "Отправляю в ИИ **" + slice.items.size() + "** строк (раздел `" + slice.scope + "`, " + (slice.offset + 1) + "-" + slice.nextOffset + " из " + slice.totalScope + ")...",
                    "Sending **" + slice.items.size() + "** strings to AI (`" + slice.scope + "`, " + (slice.offset + 1) + "-" + slice.nextOffset + " / " + slice.totalScope + ")..."
                );
                if (slice.nextOffset < slice.totalScope) {
                    final String nextJson = buildLangBatchPayload(styleDesc, slice.scope, slice.nextOffset);
                    pending.addRow(ActionButton.of(IosgramConfig.t("Следующие 70 строк", "Next 70 strings"), "lang_style_batch", nextJson));
                }
                if ("core".equals(slice.scope)) {
                    final String allJson = buildLangBatchPayload(styleDesc, "all", 0);
                    pending.addRow(ActionButton.of(IosgramConfig.t("Продолжить по всей базе (10k+)", "Continue on full DB (10k+)"), "lang_style_batch", allJson));
                }
                host.updateMessage(pending);
                engine.askAiPublic(
                    "Rewrite every UI localization string below in this style: " + styleDesc
                        + "\nRules: keep keys EXACTLY unchanged, keep every printf placeholder (%s, %d, %1$s, un1, %%) and HTML tag verbatim, keep labels concise so they fit UI buttons. Return 1 short summary sentence, then emit [[TOOL:EDIT_LANG]] followed by a single ```json ... ``` object mapping key -> rewritten string:\n"
                        + payload.toString(),
                    null
                );
            });
        });
    }

    private static String buildLangBatchPayload(String style, String scope, int offset) {
        final JSONObject jo = new JSONObject();
        try {
            jo.put("style", style == null ? "" : style);
            jo.put("scope", scope == null ? "core" : scope);
            jo.put("offset", offset);
        } catch (Throwable ignore) {}
        return jo.toString();
    }

    private void handleAiEditLang(String arg, String fullReply) {
        final String src = !TextUtils.isEmpty(arg) ? arg : fullReply;
        final Message pending = pendingMsg(IosgramConfig.t("Проверяю правки языка...", "Validating language edits..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final LinkedHashMap<String, String> map = IosgramAssistantLangGen.parseJsonMap(src);
            if (map == null || map.isEmpty()) {
                AndroidUtilities.runOnUIThread(() -> {
                    pending.isPending = false;
                    pending.text = IosgramConfig.t(
                        "Не удалось разобрать JSON правок языка от ИИ (возможно, ответ обрезан).",
                        "Could not parse language edits JSON from AI (reply may have been truncated)."
                    );
                    host.updateMessage(pending);
                });
                return;
            }
            final String fname = "lang_pending_" + System.currentTimeMillis() + ".json";
            final File dir = IosgramAssistantConfig.mediaDir();
            final File pf = dir != null ? new File(dir, fname) : null;
            boolean saved = false;
            if (pf != null) {
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(pf)) {
                    fos.write(new JSONObject(map).toString().getBytes("UTF-8"));
                    saved = true;
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
            final boolean isReplace = map.containsKey("__find") && map.containsKey("__replace");
            final StringBuilder preview = new StringBuilder();
            if (isReplace) {
                preview.append(IosgramConfig.t(
                    "ИИ предлагает массовую замену: **«" + map.get("__find") + "» -> «" + map.get("__replace") + "»**.\n\nПодтвердить?",
                    "AI proposes bulk replace: **\"" + map.get("__find") + "\" -> \"" + map.get("__replace") + "\"**.\n\nApply?"
                ));
            } else {
                preview.append(IosgramConfig.t(
                    "ИИ предлагает изменить **" + map.size() + "** строк(и) интерфейса:\n\n",
                    "AI proposes editing **" + map.size() + "** UI string(s):\n\n"
                ));
                int shown = 0;
                for (java.util.Map.Entry<String, String> e : map.entrySet()) {
                    if (shown >= 5) {
                        preview.append(IosgramConfig.t("...и ещё " + (map.size() - shown) + "\n", "...and " + (map.size() - shown) + " more\n"));
                        break;
                    }
                    final String val = e.getValue() == null ? "" : e.getValue();
                    preview.append("- `").append(e.getKey()).append("`: ")
                        .append(val.length() > 60 ? val.substring(0, 60) + "..." : val).append('\n');
                    shown++;
                }
            }
            final boolean finalSaved = saved;
            final String textOut = preview.toString().trim();
            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                pending.providerTag = IosgramConfig.t("Язык", "Language");
                pending.buttons.clear();
                if (!finalSaved) {
                    pending.text = IosgramConfig.t("Не удалось сохранить черновик правок языка.", "Failed to save pending language edits.");
                } else {
                    pending.text = textOut;
                    pending.addRow(
                        ActionButton.primary(IosgramConfig.t("Применить правки", "Apply edits"), "lang_apply_pending", fname),
                        ActionButton.of(IosgramConfig.t("Отмена", "Cancel"), "lang_cancel_pending", fname)
                    );
                }
                host.updateMessage(pending);
            });
        });
    }

    private void runLangExport(String mode) {
        final boolean isJson = "json".equals(mode);
        final boolean isFull = "xml_full".equals(mode) || "full".equals(mode);
        final Message pending = pendingMsg(IosgramConfig.t("Собираю файл локализации...", "Exporting localization file..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final File f = isJson ? IosgramAssistantLangGen.exportJson() : IosgramAssistantLangGen.exportXml("", "", isFull);
            AndroidUtilities.runOnUIThread(() -> {
                pending.isPending = false;
                if (f == null || !f.isFile()) {
                    pending.text = IosgramConfig.t("Не удалось экспортировать язык.", "Failed to export language file.");
                    host.updateMessage(pending);
                    return;
                }
                pending.mediaType = IosgramAssistantModels.MEDIA_FILE;
                pending.mediaPath = f.getAbsolutePath();
                pending.providerTag = IosgramConfig.t("Язык", "Language");
                try {
                    final JSONObject meta = new JSONObject();
                    meta.put("name", f.getName());
                    meta.put("size", f.length());
                    pending.mediaMetaJson = meta.toString();
                } catch (Throwable ignore) {}
                pending.text = isJson
                    ? IosgramConfig.t("Экспорт JSON готов (**" + f.getName() + "**, " + IosgramAssistantConfig.formatBytes(f.length()) + "). Содержит все правки, включая `@iOS.*`, `tab:*`, `i18n:*`.",
                        "JSON export ready (**" + f.getName() + "**, " + IosgramAssistantConfig.formatBytes(f.length()) + ").")
                    : IosgramConfig.t("Экспорт XML готов (**" + f.getName() + "**, " + IosgramAssistantConfig.formatBytes(f.length()) + "). Совместим с «Применить файл локализации» в Telegram.",
                        "XML export ready (**" + f.getName() + "**, " + IosgramAssistantConfig.formatBytes(f.length()) + ").");
                pending.addRow(
                    ActionButton.primary(IosgramConfig.t("Отправить файл", "Share file"), "share_file", f.getAbsolutePath()),
                    ActionButton.of(IosgramConfig.t("Сохранить", "Save"), "save_media", f.getAbsolutePath())
                );
                if (!isJson) {
                    pending.addRow(ActionButton.of(IosgramConfig.t("Установить как язык TG", "Install in Telegram"), "lang_install_xml", f.getAbsolutePath()));
                }
                host.updateMessage(pending);
            });
        });
    }

    private void runLangImport(File file) {
        final Message pending = pendingMsg(IosgramConfig.t("Импортирую файл локализации...", "Importing localization file..."));
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final IosgramAssistantLangGen.ApplyReport rep = IosgramAssistantLangGen.importFile(file);
            AndroidUtilities.runOnUIThread(() -> postLangReport(pending, rep, IosgramConfig.t(
                "Импорт **" + (file != null ? file.getName() : "") + "** завершён.",
                "Import of **" + (file != null ? file.getName() : "") + "** complete."
            )));
        });
    }

    private void postLangList() {
        final Map<String, String> all = IosgramLangCustomizer.getAllCustom();
        if (all.isEmpty()) {
            host.addMessage(Message.bot(IosgramConfig.t("Изменённых строк пока нет.", "No custom strings yet.")));
            return;
        }
        final StringBuilder sb = new StringBuilder();
        sb.append(IosgramConfig.t("Изменённых ключей: **" + all.size() + "**\n\n", "Custom keys: **" + all.size() + "**\n\n"));
        int i = 0;
        for (Map.Entry<String, String> e : all.entrySet()) {
            if (i++ >= 35) {
                sb.append("\n... +").append(all.size() - 35);
                break;
            }
            final String v = e.getValue().replace("\n", "\\n");
            sb.append("- `").append(e.getKey()).append("` = ").append(v.length() > 50 ? v.substring(0, 47) + "..." : v).append("\n");
        }
        final Message m = Message.bot(sb.toString().trim());
        m.providerTag = IosgramConfig.t("Язык", "Language");
        m.addRow(
            ActionButton.of(IosgramConfig.t("Экспорт JSON", "Export JSON"), "lang_export", "json"),
            ActionButton.of(IosgramConfig.t("Сбросить всё", "Reset all"), "lang_reset_all", "")
        );
        host.addMessage(m);
    }

    private void postLangReport(Message pending, IosgramAssistantLangGen.ApplyReport rep, String heading) {
        pending.isPending = false;
        pending.providerTag = IosgramConfig.t("Язык", "Language");
        if (rep.applied > 0) applyAndRefreshLang();
        final StringBuilder sb = new StringBuilder();
        sb.append(heading).append("\n");
        sb.append(IosgramConfig.t(
            "Обновлено: **" + rep.applied + "** (всего правок: **" + rep.totalCustom + "**)",
            "Updated: **" + rep.applied + "** (total overrides: **" + rep.totalCustom + "**)"
        ));
        if (rep.skippedBadFmt > 0) {
            sb.append("\n").append(IosgramConfig.t(
                "Пропущено (несовпадение плейсхолдеров `%s/%d`): " + rep.skippedBadFmt,
                "Skipped (placeholder mismatch): " + rep.skippedBadFmt
            ));
        }
        if (!rep.sampleKeys.isEmpty()) {
            sb.append("\n").append(IosgramConfig.t("Примеры: ", "Sample: "));
            for (int i = 0; i < rep.sampleKeys.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append("`").append(rep.sampleKeys.get(i)).append("`");
            }
        }
        pending.text = sb.toString();
        pending.addRow(
            ActionButton.of(IosgramConfig.t("Откатить", "Undo"), "lang_undo", ""),
            ActionButton.of(IosgramConfig.t("Экспорт XML", "Export XML"), "lang_export", "xml_full")
        );
        host.updateMessage(pending);
    }

    private void applyAndRefreshLang() {
        final BaseFragment frag = host.getFragment();
        IosgramLangCustomizer.applyAndRefresh(frag != null ? frag.getParentLayout() : null);
    }

    private static String[] splitPair(String input, String... seps) {
        if (TextUtils.isEmpty(input)) return null;
        for (String sep : seps) {
            final int idx = input.indexOf(sep);
            if (idx > 0) {
                return new String[]{input.substring(0, idx).trim(), input.substring(idx + sep.length()).trim()};
            }
        }
        return null;
    }

    private static String extractHtmlFence(String md) {
        if (TextUtils.isEmpty(md)) return "";
        final int st = md.indexOf("```html");
        if (st < 0) return "";
        final int body = md.indexOf('\n', st);
        if (body < 0) return "";
        final int en = md.indexOf("```", body + 1);
        return en > body ? md.substring(body + 1, en).trim() : "";
    }
}
