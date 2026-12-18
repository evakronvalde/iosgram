package org.telegram.ui.iosgram.assistant;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Switch;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramSheet;

/**
 * Dedicated settings sheet for the {@code iOSgram} assistant: independent AI provider/model/key
 * selection, connection test, banner slicing defaults, and local storage controls.
 */
public final class IosgramAssistantSettingsSheet extends IosgramSheet {

    private final Runnable onChanged;
    private final Runnable onClearHistory;
    private final ScrollView scroll;
    private final LinearLayout body;
    private final boolean dark;
    private final int accent;
    private final int cardBg;
    private final int fg;
    private final int sub;
    private String selectedProvider;

    public static void show(Context context, Runnable onChanged, Runnable onClearHistory) {
        if (context == null) return;
        new IosgramAssistantSettingsSheet(context, onChanged, onClearHistory).show();
    }

    private IosgramAssistantSettingsSheet(Context context, Runnable onChanged, Runnable onClearHistory) {
        super(context, IosgramConfig.t("Настройки ассистента", "Assistant Settings"));
        this.onChanged = onChanged;
        this.onClearHistory = onClearHistory;
        this.dark = dark();
        this.accent = IosColors.accent();
        this.cardBg = cardColor();
        this.fg = textColor();
        this.sub = secondaryText();
        this.selectedProvider = IosgramAssistantConfig.getProvider();

        scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(2), dp(16), dp(22));
        scroll.addView(body, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final int maxH = (int) (Math.min(dp(640), AndroidUtilities.displaySize.y * 0.78f) / AndroidUtilities.density);
        content.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, maxH));
        rebuild();
    }

    private void notifyChanged() {
        if (onChanged != null) onChanged.run();
    }

    private void rebuild() {
        final Context ctx = getContext();
        final int savedScrollY = scroll != null ? scroll.getScrollY() : 0;
        body.removeAllViews();

        // Compact mascot status card (sleeps when offline / no key, cozy with phone when AI is ready)
        final String resolved = IosgramAssistantConfig.P_AUTO.equals(selectedProvider)
            ? IosgramAssistantConfig.resolveAutoProvider()
            : selectedProvider;
        final boolean isOffline = IosgramAssistantConfig.P_OFFLINE.equals(selectedProvider);
        final boolean aiReady = !isOffline && resolved != null && IosgramAssistantConfig.isProviderReady(resolved);
        final LinearLayout statusCard = new LinearLayout(ctx);
        statusCard.setOrientation(LinearLayout.HORIZONTAL);
        statusCard.setGravity(Gravity.CENTER_VERTICAL);
        statusCard.setPadding(dp(14), dp(10), dp(16), dp(10));
        final GradientDrawable scBg = new GradientDrawable();
        scBg.setCornerRadius(dp(22));
        scBg.setColor(cardBg);
        statusCard.setBackground(scBg);
        if (Build.VERSION.SDK_INT >= 21) {
            statusCard.setClipToOutline(true);
        }
        final IosgramAssistantMascotView cat = new IosgramAssistantMascotView(
            ctx, aiReady ? IosgramAssistantMascotView.MODE_COZY : IosgramAssistantMascotView.MODE_SLEEP
        );
        statusCard.addView(cat, LayoutHelper.createLinear(58, 46, 0, 0, 12, 0));
        statusCard.setOnClickListener(v -> cat.cheerOnce());
        final LinearLayout scCol = new LinearLayout(ctx);
        scCol.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout scTitleRow = new LinearLayout(ctx);
        scTitleRow.setOrientation(LinearLayout.HORIZONTAL);
        scTitleRow.setGravity(Gravity.CENTER_VERTICAL);
        final View dot = new View(ctx);
        final GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(aiReady ? 0xFF34C759 : (dark ? 0xFF636366 : 0xFFAEAEB2));
        dot.setBackground(dotBg);
        scTitleRow.addView(dot, LayoutHelper.createLinear(8, 8, 0, 0, 7, 0));
        final TextView scTitle = new TextView(ctx);
        scTitle.setText(isOffline
            ? IosgramConfig.t("Офлайн-режим", "Offline mode")
            : (aiReady
                ? IosgramConfig.t("ИИ на связи: ", "AI ready: ") + IosgramAssistantConfig.providerTitle(resolved)
                : IosgramConfig.t("Локальный режим", "Local mode")));
        scTitle.setTextColor(fg);
        scTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        scTitle.setTypeface(IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD);
        scTitleRow.addView(scTitle, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        scCol.addView(scTitleRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        final TextView scSub = new TextView(ctx);
        scSub.setText(aiReady
            ? IosgramAssistantConfig.shortModelLabel()
            : IosgramConfig.t("Все локальные инструменты работают без ключа", "All local tools work without an API key"));
        scSub.setTextColor(sub);
        scSub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
        scSub.setTypeface(IosFonts.regular() != null ? IosFonts.regular() : Typeface.DEFAULT);
        scCol.addView(scSub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        statusCard.addView(scCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        body.addView(statusCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 14));

        addSectionHeader(IosgramConfig.t("ПРОВАЙДЕР ИИ ДЛЯ ЧАТА", "ASSISTANT AI PROVIDER"));
        final HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setClipToPadding(false);
        hsv.setPadding(dp(1), dp(2), dp(1), dp(2));
        final LinearLayout chipRow = new LinearLayout(ctx);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        for (String p : IosgramAssistantConfig.ALL_PROVIDERS) {
            final boolean sel = p.equals(selectedProvider);
            final boolean ready = IosgramAssistantConfig.isProviderReady(p);
            String label = IosgramAssistantConfig.providerTitle(p);
            if (!sel && !ready && !IosgramAssistantConfig.P_AUTO.equals(p) && !IosgramAssistantConfig.P_OFFLINE.equals(p)) {
                label = label + " *";
            }
            chipRow.addView(makeChip(label, sel, () -> {
                selectedProvider = p;
                IosgramAssistantConfig.setProvider(p);
                notifyChanged();
                rebuild();
            }), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        }
        hsv.addView(chipRow);
        body.addView(hsv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        if (!IosgramAssistantConfig.P_AUTO.equals(selectedProvider) && !IosgramAssistantConfig.P_OFFLINE.equals(selectedProvider)) {
            buildProviderCard(selectedProvider);
        } else {
            final LinearLayout infoCard = makeCard();
            final String info = IosgramAssistantConfig.P_AUTO.equals(selectedProvider)
                ? IosgramConfig.t(
                    "Автовыбор берёт первый доступный провайдер (с приоритетом на собственные ключи ассистента) и сам выбирает vision-модель для фото. Выбери любого провайдера выше, чтобы задать ему отдельный ключ или модель.",
                    "Auto picks the first configured provider (preferring dedicated assistant keys) and chooses a vision-capable model for images. Select any provider above to configure its own key or model."
                )
                : IosgramConfig.t(
                    "Облачный ИИ отключён. Все офлайн-инструменты работают полностью локально: треки, обложки, шрифты, баннеры, фильтры, Vosk, настройки и диагностика.",
                    "Cloud AI is disabled. All offline tools remain available: tracks, covers, fonts, banners, filters, Vosk, settings, and diagnostics."
                );
            infoCard.addView(makeBodyText(info), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 12, 14, 12));
            body.addView(infoCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));
        }

        addSectionHeader(IosgramConfig.t("ПОВЕДЕНИЕ И КЛЮЧИ", "ROUTING & KEYS"));
        final LinearLayout behaviorCard = makeCard();
        behaviorCard.addView(makeSwitchRow(
            IosgramConfig.t("Ключи из Итогов года как резерв", "Reuse Wrapped keys as fallback"),
            IosgramConfig.t("Если у ассистента не задан свой ключ", "Used only when no own key is set"),
            IosgramAssistantConfig.reuseWrappedKeys(),
            v -> {
                IosgramAssistantConfig.setReuseWrappedKeys(v);
                notifyChanged();
                rebuild();
            }
        ));
        behaviorCard.addView(makeDivider());
        behaviorCard.addView(makeSwitchRow(
            IosgramConfig.t("Авто-переход при ошибке", "Auto fallback on error"),
            IosgramConfig.t("Переключаться на другой ключ при лимите", "Try another key on rate limit or error"),
            IosgramAssistantConfig.autoFallback(),
            IosgramAssistantConfig::setAutoFallback
        ));
        behaviorCard.addView(makeDivider());
        behaviorCard.addView(makeSwitchRow(
            IosgramConfig.t("Помнить контекст диалога", "Keep conversation context"),
            IosgramConfig.t("Передавать последние 10 реплик", "Send the last 10 turns for follow-ups"),
            IosgramAssistantConfig.keepContext(),
            IosgramAssistantConfig::setKeepContext
        ));
        behaviorCard.addView(makeDivider());
        behaviorCard.addView(makeActionRow(
            IosgramConfig.t("Как получить бесплатный API-ключ", "How to get a free API key"),
            IosgramConfig.t("Пошаговый гайд (Gemini, OpenRouter, Groq, GLM, CF)", "Step-by-step guide (Gemini, OpenRouter, Groq, GLM, CF)"),
            false,
            () -> IosgramAssistantMarkdown.showHtmlSheet(
                ctx,
                IosgramConfig.t("Гайд по API-ключам", "API Key Guide"),
                IosgramAssistantMarkdown.markdownToFullHtml(IosgramAssistantGuides.apiKeyOverview())
            )
        ));
        body.addView(behaviorCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        addSectionHeader(IosgramConfig.t("БАННЕРЫ ИСТОРИЙ", "STORY BANNERS"));
        final LinearLayout bannerCard = makeCard();
        bannerCard.addView(makeSwitchRow(
            IosgramConfig.t("Учитывать зазор сетки (~2 dp)", "Compensate grid gap (~2 dp)"),
            IosgramConfig.t("Стыки в профиле выглядят ровнее", "Keeps seams aligned across profile tiles"),
            IosgramAssistantConfig.bannerCompensateGap(),
            IosgramAssistantConfig::setBannerCompensateGap
        ));
        bannerCard.addView(makeDivider());
        bannerCard.addView(makeSwitchRow(
            IosgramConfig.t("Порядок справа налево (3 -> 2 -> 1)", "Right-to-left order (3 -> 2 -> 1)"),
            IosgramConfig.t("Telegram ставит новую историю слева", "Telegram places the newest story on the left"),
            IosgramAssistantConfig.bannerRightFirst(),
            IosgramAssistantConfig::setBannerRightFirst
        ));
        body.addView(bannerCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        addSectionHeader(IosgramConfig.t("ЭКОНОМИЯ ТОКЕНОВ И ПОВЕДЕНИЕ", "TOKEN ECONOMY & BEHAVIOR"));
        final LinearLayout v2Card = makeCard();
        v2Card.addView(makeSwitchRow(
            IosgramConfig.t("Стриминг ответов (SSE)", "Stream responses (SSE)"),
            IosgramConfig.t("Показывать текст ИИ по мере генерации", "Show AI reply as it generates"),
            IosgramAssistantConfig.streamingEnabled(),
            v -> { IosgramAssistantConfig.setStreamingEnabled(v); notifyChanged(); }
        ));
        v2Card.addView(makeDivider());
        v2Card.addView(makeSwitchRow(
            IosgramConfig.t("Сначала локально (0 токенов)", "Local-first (0 tokens)"),
            IosgramConfig.t("Решать команды без обращения к ИИ", "Run deterministic tasks without AI"),
            IosgramAssistantConfig.localFirstMode(),
            v -> { IosgramAssistantConfig.setLocalFirstMode(v); notifyChanged(); }
        ));
        v2Card.addView(makeDivider());
        v2Card.addView(makeActionRow(
            IosgramConfig.t("Бюджет контекста ИИ", "AI context budget"),
            IosgramAssistantConfig.contextBudget() + " " + IosgramConfig.t("сообщений (0/6/10/20)", "messages (0/6/10/20)"),
            false,
            () -> {
                final int cur = IosgramAssistantConfig.contextBudget();
                final int next = cur == 0 ? 6 : (cur == 6 ? 10 : (cur == 10 ? 20 : 0));
                IosgramAssistantConfig.setContextBudget(next);
                notifyChanged();
                rebuild();
            }
        ));
        v2Card.addView(makeDivider());
        v2Card.addView(makeActionRow(
            IosgramConfig.t("Тон ответов", "Response tone"),
            IosgramAssistantConfig.toneTitle(IosgramAssistantConfig.responseTone()),
            false,
            () -> {
                final String cur = IosgramAssistantConfig.responseTone();
                final String next = IosgramAssistantConfig.TONE_FRIENDLY.equals(cur) ? IosgramAssistantConfig.TONE_CONCISE
                    : (IosgramAssistantConfig.TONE_CONCISE.equals(cur) ? IosgramAssistantConfig.TONE_DETAILED : IosgramAssistantConfig.TONE_FRIENDLY);
                IosgramAssistantConfig.setResponseTone(next);
                notifyChanged();
                rebuild();
            }
        ));
        v2Card.addView(makeDivider());
        v2Card.addView(makeSwitchRow(
            IosgramConfig.t("Утренняя сводка (локально)", "Morning local brief"),
            IosgramConfig.t("Непрочитанные и отсчёты дней (без ИИ)", "Unread count and countdowns (no AI)"),
            IosgramAssistantConfig.morningCardEnabled(),
            IosgramAssistantConfig::setMorningCardEnabled
        ));
        v2Card.addView(makeDivider());
        final String scope = IosgramAssistantConfig.trackEditScope();
        final String scopeLabel = "title".equals(scope)
            ? IosgramConfig.t("Только название", "Title only")
            : ("artist".equals(scope)
                ? IosgramConfig.t("Только исполнитель", "Artist only")
                : IosgramConfig.t("Название и исполнитель", "Title and artist"));
        v2Card.addView(makeActionRow(
            IosgramConfig.t("Область правок трека (шрифт)", "Track font edit scope"),
            scopeLabel,
            false,
            () -> {
                final String next = "both".equals(scope) ? "title" : ("title".equals(scope) ? "artist" : "both");
                IosgramAssistantConfig.setTrackEditScope(next);
                rebuild();
            }
        ));
        v2Card.addView(makeDivider());
        v2Card.addView(makeSwitchRow(
            IosgramConfig.t("Показывать в списке чатов", "Show in chat list"),
            IosgramConfig.t("Закреплённый диалог ассистента среди обычных чатов", "Pinned assistant dialog alongside regular chats"),
            IosgramAssistantConfig.showInDialogs(),
            IosgramAssistantDialog::setVisibleInDialogs
        ));
        v2Card.addView(makeDivider());
        v2Card.addView(makeSwitchRow(
            IosgramConfig.t("Кнопка в классической шапке чатов", "Button in classic chats header"),
            IosgramConfig.t("Иконка сверху, когда нижние вкладки отключены", "Top bar icon when bottom tabs are disabled"),
            IosgramAssistantConfig.showInDialogsHeader(),
            IosgramAssistantConfig::setShowInDialogsHeader
        ));
        body.addView(v2Card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        addSectionHeader(IosgramConfig.t("ИНТЕГРАЦИИ И ИТОГИ ГОДА", "INTEGRATIONS & WRAPPED"));
        final LinearLayout intCard = makeCard();
        intCard.addView(makeActionRow(
            IosgramConfig.t("Перенести ключи в Итоги года", "Copy keys to Wrapped"),
            IosgramConfig.t("Скопировать ключи бота и включить ИИ в Итогах", "Copy bot keys into Wrapped AI"),
            false,
            () -> {
                final int n = IosgramAssistantConfig.copyOwnKeysToWrapped();
                android.widget.Toast.makeText(getContext(), n > 0
                    ? IosgramConfig.t("Скопировано ключей: " + n, "Copied: " + n)
                    : IosgramConfig.t("Нет своих ключей в боте.", "No own bot keys."), android.widget.Toast.LENGTH_SHORT).show();
            }
        ));
        intCard.addView(makeDivider());
        final String cobalt = IosgramAssistantConfig.getCobaltUrl();
        intCard.addView(makeActionRow(
            IosgramConfig.t("Свой Cobalt API URL (опционально)", "Custom Cobalt API URL (optional)"),
            cobalt.isEmpty() ? IosgramConfig.t("Не задан (для TikTok/Reels/YT видео)", "Not set") : cobalt,
            false,
            () -> promptText("Cobalt API URL", "https://cobalt.example.com/", cobalt, false, val -> {
                IosgramAssistantConfig.setCobaltUrl(val);
                rebuild();
            })
        ));
        intCard.addView(makeDivider());
        final String wtok = IosgramAssistantConfig.getWidgetBotToken();
        intCard.addView(makeActionRow(
            IosgramConfig.t("Токен бота для HTML-виджетов", "Bot token for HTML widgets"),
            wtok.isEmpty() ? IosgramConfig.t("Не задан (@BotFather)", "Not set") : IosgramAssistantConfig.maskKey(wtok),
            false,
            () -> promptText("@BotFather token", "123456:ABC-DEF...", wtok, true, val -> {
                IosgramAssistantConfig.setWidgetBotToken(val);
                rebuild();
            })
        ));
        body.addView(intCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        addSectionHeader(IosgramConfig.t("ДАННЫЕ АССИСТЕНТА", "STORAGE"));
        final LinearLayout dataCard = makeCard();
        dataCard.addView(makeActionRow(
            IosgramConfig.t("Очистить временные файлы", "Clear temporary files"),
            IosgramAssistantConfig.formatBytes(IosgramAssistantConfig.mediaDirSizeBytes())
                + " (" + IosgramAssistantConfig.getAiRequestCount() + " AI req)",
            false,
            () -> {
                final int n = IosgramAssistantConfig.clearMediaDir();
                android.widget.Toast.makeText(getContext(), IosgramConfig.t("Удалено файлов: " + n, "Removed: " + n), android.widget.Toast.LENGTH_SHORT).show();
                rebuild();
            }
        ));
        dataCard.addView(makeDivider());
        dataCard.addView(makeActionRow(
            IosgramConfig.t("Сбросить счётчик запросов ИИ", "Reset AI usage counter"),
            IosgramAssistantConfig.formatAiUsageCompact(),
            false,
            () -> {
                IosgramAssistantConfig.resetAiUsage();
                android.widget.Toast.makeText(getContext(), IosgramConfig.t("Счётчик сброшен", "Counter reset"), android.widget.Toast.LENGTH_SHORT).show();
                rebuild();
            }
        ));
        dataCard.addView(makeDivider());
        dataCard.addView(makeActionRow(
            IosgramConfig.t("Очистить историю чата", "Clear chat history"),
            "",
            true,
            () -> {
                if (onClearHistory != null) onClearHistory.run();
                dismiss();
            }
        ));
        body.addView(dataCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        if (savedScrollY > 0 && scroll != null) {
            scroll.post(() -> scroll.scrollTo(0, savedScrollY));
        }
    }

    private void buildProviderCard(String provider) {
        final Context ctx = getContext();
        final LinearLayout card = makeCard();
        final String currentModel = IosgramAssistantConfig.getModel(provider);
        final String ownKey = IosgramAssistantConfig.getOwnKey(provider);
        final String effKey = IosgramAssistantConfig.getEffectiveKey(provider);
        final boolean fromWrapped = IosgramAssistantConfig.isUsingWrappedKey(provider);

        final String keySubtitle;
        if (!ownKey.isEmpty()) {
            keySubtitle = IosgramConfig.t("Свой ключ: ", "Own key: ") + IosgramAssistantConfig.maskKey(ownKey);
        } else if (fromWrapped) {
            keySubtitle = IosgramConfig.t("Из Итогов года: ", "From Wrapped: ") + IosgramAssistantConfig.maskKey(effKey);
        } else {
            keySubtitle = IosgramConfig.t("Не задан", "Not set");
        }

        card.addView(makeActionRow(
            "API-ключ " + IosgramAssistantConfig.providerTitle(provider),
            keySubtitle,
            false,
            () -> promptText(
                IosgramConfig.t("Свой API-ключ", "Own API key"),
                IosgramConfig.t("Хранится отдельно и не попадает в резервные копии. Оставь пустым, чтобы сбросить.",
                    "Stored separately and excluded from backups. Leave blank to clear."),
                ownKey,
                true,
                val -> {
                    IosgramAssistantConfig.setOwnKey(provider, val);
                    notifyChanged();
                    rebuild();
                }
            )
        ));

        if (IosgramAssistantConfig.P_CLOUDFLARE.equals(provider)) {
            card.addView(makeDivider());
            final String acc = IosgramAssistantConfig.getEffectiveCloudflareAccount();
            card.addView(makeActionRow(
                "Cloudflare Account ID",
                acc.isEmpty() ? IosgramConfig.t("Не задан", "Not set") : IosgramAssistantConfig.maskKey(acc),
                false,
                () -> promptText(
                    "Cloudflare Account ID",
                    "",
                    IosgramAssistantConfig.getOwnCloudflareAccount(),
                    false,
                    val -> {
                        IosgramAssistantConfig.setOwnCloudflareAccount(val);
                        notifyChanged();
                        rebuild();
                    }
                )
            ));
        }

        if (IosgramAssistantConfig.P_CUSTOM.equals(provider)) {
            card.addView(makeDivider());
            final String url = IosgramAssistantConfig.getCustomUrl();
            card.addView(makeActionRow(
                "Base URL (OpenAI-compat)",
                url.isEmpty() ? "https://api.example.com/v1" : url,
                false,
                () -> promptText(
                    "Base URL",
                    IosgramConfig.t("Например: https://api.openai.com/v1", "Example: https://api.openai.com/v1"),
                    url,
                    false,
                    val -> {
                        IosgramAssistantConfig.setCustomUrl(val);
                        notifyChanged();
                        rebuild();
                    }
                )
            ));
        }

        card.addView(makeDivider());
        card.addView(makeActionRow(
            IosgramConfig.t("Где взять ключ ", "Get a key for ") + IosgramAssistantConfig.providerTitle(provider),
            IosgramConfig.t("Открыть инструкцию", "Open guide"),
            false,
            () -> IosgramAssistantMarkdown.showHtmlSheet(
                ctx,
                IosgramAssistantConfig.providerTitle(provider),
                IosgramAssistantMarkdown.markdownToFullHtml(IosgramAssistantGuides.providerGuide(provider))
            )
        ));
        card.addView(makeDivider());
        final String[] presets = IosgramAssistantModelCatalog.getModelsForUi(provider);
        card.addView(makeActionRow(
            IosgramConfig.t("Модель", "Model"),
            TextUtils.isEmpty(currentModel) ? IosgramConfig.t("Указать", "Set") : currentModel,
            false,
            () -> promptText(
                IosgramConfig.t("ID модели", "Model ID"),
                IosgramConfig.t("Можно ввести любой поддерживаемый ID модели.", "Enter any supported model identifier."),
                currentModel,
                false,
                val -> {
                    IosgramAssistantConfig.setModel(provider, val);
                    notifyChanged();
                    rebuild();
                }
            )
        ));
        if (IosgramAssistantModelCatalog.supportsRemoteFetch(provider)) {
            final int cachedCnt = IosgramAssistantModelCatalog.getCachedCount(provider);
            card.addView(makeActionRow(
                IosgramConfig.t("Обновить список моделей", "Refresh model list"),
                cachedCnt > 0
                    ? IosgramConfig.t("в кэше: " + cachedCnt, "cached: " + cachedCnt)
                    : IosgramConfig.t("загрузить с сервера", "fetch from API"),
                false,
                () -> {
                    final java.util.concurrent.atomic.AtomicBoolean cf = new java.util.concurrent.atomic.AtomicBoolean(false);
                    final AlertDialog prog = new AlertDialog(ctx, AlertDialog.ALERT_TYPE_SPINNER, resourcesProvider);
                    prog.setCanCancel(true);
                    prog.setOnCancelListener(d -> IosgramAssistantLlm.cancelRequest(cf));
                    prog.show();
                    IosgramAssistantModelCatalog.fetchModelsAsync(provider, cf, fr -> {
                        try { prog.dismiss(); } catch (Throwable ignore) {}
                        if (cf.get()) return;
                        if (fr != null && fr.ok) {
                            android.widget.Toast.makeText(ctx,
                                IosgramConfig.t("Загружено моделей: " + fr.models.size(), "Loaded models: " + fr.models.size()),
                                android.widget.Toast.LENGTH_SHORT).show();
                            rebuild();
                        } else {
                            final String msg = (fr != null && !TextUtils.isEmpty(fr.error))
                                ? fr.error : IosgramConfig.t("Не удалось обновить список.", "Failed to refresh list.");
                            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show();
                        }
                    });
                }
            ));
        }

        if (presets.length > 0) {
            final HorizontalScrollView mh = new HorizontalScrollView(ctx);
            mh.setHorizontalScrollBarEnabled(false);
            mh.setPadding(dp(12), dp(2), dp(12), dp(10));
            mh.setClipToPadding(false);
            final LinearLayout mrow = new LinearLayout(ctx);
            mrow.setOrientation(LinearLayout.HORIZONTAL);
            for (String m : presets) {
                String shortName = m.contains("/") ? m.substring(m.lastIndexOf('/') + 1) : m;
                if (shortName.endsWith(":free")) shortName = shortName.substring(0, shortName.length() - 5);
                mrow.addView(makeChip(shortName, m.equals(currentModel), () -> {
                    IosgramAssistantConfig.setModel(provider, m);
                    notifyChanged();
                    rebuild();
                }), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));
            }
            mh.addView(mrow);
            card.addView(mh);
        }

        card.addView(makeDivider());
        final View testBtn = makeActionRow(
            IosgramConfig.t("Проверить соединение", "Test connection"),
            IosgramAssistantConfig.supportsVision(provider, currentModel)
                ? IosgramConfig.t("текст + фото", "text + vision")
                : IosgramConfig.t("только текст", "text only"),
            false,
            () -> {
                final java.util.concurrent.atomic.AtomicBoolean cancelFlag = new java.util.concurrent.atomic.AtomicBoolean(false);
                final AlertDialog prog = new AlertDialog(ctx, AlertDialog.ALERT_TYPE_SPINNER, resourcesProvider);
                prog.setCanCancel(true);
                prog.setOnCancelListener(d -> IosgramAssistantLlm.cancelRequest(cancelFlag));
                prog.show();
                IosgramAssistantLlm.testConnectionAsync(provider, cancelFlag, resp -> AndroidUtilities.runOnUIThread(() -> {
                    try { prog.dismiss(); } catch (Throwable ignore) {}
                    if (cancelFlag.get() || (resp != null && resp.cancelled)) return;
                    final AlertDialog.Builder b = new AlertDialog.Builder(ctx, resourcesProvider);
                    if (resp != null && resp.ok) {
                        b.setTitle(IosgramConfig.t("Соединение работает", "Connection OK"));
                        b.setMessage(resp.providerLabel + ": " + resp.text);
                    } else {
                        b.setTitle(IosgramConfig.t("Ошибка подключения", "Connection failed"));
                        b.setMessage(resp != null ? resp.error : "Unknown error");
                    }
                    b.setPositiveButton("OK", null);
                    b.show();
                }));
            }
        );
        card.addView(testBtn);
        body.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));
    }

    private void addSectionHeader(String text) {
        final TextView tv = sectionTitle(getContext(), text);
        body.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));
    }

    private LinearLayout makeCard() {
        final LinearLayout ll = new LinearLayout(getContext());
        ll.setOrientation(LinearLayout.VERTICAL);
        final GradientDrawable gd = new GradientDrawable();
        gd.setColor(cardBg);
        gd.setCornerRadius(dp(22));
        ll.setBackground(gd);
        if (Build.VERSION.SDK_INT >= 21) {
            ll.setClipToOutline(true);
        }
        return ll;
    }

    private View makeDivider() {
        final View v = new View(getContext());
        v.setBackgroundColor(Theme.getColor(Theme.key_divider));
        final int h = Math.max(1, Math.round(AndroidUtilities.dpf2(0.55f)));
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, h);
        lp.leftMargin = dp(16);
        v.setLayoutParams(lp);
        return v;
    }

    private TextView makeBodyText(String text) {
        final TextView tv = new TextView(getContext());
        tv.setText(text);
        tv.setTextColor(sub);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        tv.setTypeface(IosFonts.regular() != null ? IosFonts.regular() : Typeface.DEFAULT);
        tv.setLineSpacing(dp(2), 1f);
        return tv;
    }

    private TextView makeChip(String label, boolean selected, Runnable onClick) {
        final TextView tv = new TextView(getContext());
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        tv.setTypeface(IosFonts.medium() != null ? IosFonts.medium() : Typeface.DEFAULT);
        tv.setTextColor(selected ? Color.WHITE : fg);
        tv.setPadding(dp(14), dp(8), dp(14), dp(8));
        final GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(18));
        gd.setColor(selected ? accent : (dark ? 0xFF3A3A3C : 0xFFE5E5EA));
        tv.setBackground(gd);
        if (Build.VERSION.SDK_INT >= 21) {
            tv.setClipToOutline(true);
        }
        if (Build.VERSION.SDK_INT >= 23) {
            tv.setForeground(Theme.getSelectorDrawable(false));
        }
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private View makeActionRow(String title, String subtitle, boolean danger, Runnable onClick) {
        final Context ctx = getContext();
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(TextUtils.isEmpty(subtitle) ? 50 : 56));
        row.setPadding(dp(16), dp(11), dp(14), dp(11));
        row.setBackground(Theme.getSelectorDrawable(false));

        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView t = new TextView(ctx);
        t.setText(title);
        final boolean isAccent = !danger && subtitle != null && (subtitle.contains("text") || subtitle.contains("текст"));
        t.setTextColor(danger ? (dark ? 0xFFFF453A : 0xFFFF3B30) : (isAccent ? accent : fg));
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f);
        t.setTypeface(IosFonts.regular() != null ? IosFonts.regular() : Typeface.DEFAULT);
        col.addView(t);
        if (!TextUtils.isEmpty(subtitle)) {
            final TextView s = new TextView(ctx);
            s.setText(subtitle);
            s.setTextColor(sub);
            s.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
            s.setTypeface(IosFonts.regular() != null ? IosFonts.regular() : Typeface.DEFAULT);
            s.setLineSpacing(dp(1), 1f);
            col.addView(s, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1.5f, 0, 0));
        }
        row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

        if (!danger) {
            final ImageView chevron = new ImageView(ctx);
            chevron.setImageResource(R.drawable.ios_wallet_chevron);
            chevron.setColorFilter(new PorterDuffColorFilter(dark ? 0x4DEBEBF5 : 0x4D3C3C43, PorterDuff.Mode.SRC_IN));
            chevron.setScaleType(ImageView.ScaleType.FIT_CENTER);
            row.addView(chevron, LayoutHelper.createLinear(8, 16));
        }
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private LinearLayout makeSwitchRow(String title, String subtitle, boolean checked,
                                       org.telegram.messenger.Utilities.Callback<Boolean> onToggle) {
        final Context ctx = getContext();
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(54));
        row.setPadding(dp(16), dp(10), dp(14), dp(10));
        row.setBackground(Theme.getSelectorDrawable(false));

        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(fg);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f);
        t.setTypeface(IosFonts.regular() != null ? IosFonts.regular() : Typeface.DEFAULT);
        col.addView(t);
        if (!TextUtils.isEmpty(subtitle)) {
            final TextView s = new TextView(ctx);
            s.setText(subtitle);
            s.setTextColor(sub);
            s.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
            s.setTypeface(IosFonts.regular() != null ? IosFonts.regular() : Typeface.DEFAULT);
            col.addView(s, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1.5f, 0, 0));
        }
        row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 12, 0));

        final Switch sw = new Switch(ctx);
        sw.setChecked(checked, false);
        row.addView(sw, LayoutHelper.createLinear(37, 20));
        row.setOnClickListener(v -> {
            final boolean nv = !sw.isChecked();
            sw.setChecked(nv, true);
            onToggle.run(nv);
        });
        return row;
    }

    private void promptText(String title, String hint, String initial, boolean secret,
                            org.telegram.messenger.Utilities.Callback<String> onSave) {
        final Context ctx = getContext();
        final LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(8), dp(20), dp(4));
        if (!TextUtils.isEmpty(hint)) {
            final TextView h = new TextView(ctx);
            h.setText(hint);
            h.setTextColor(sub);
            h.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            wrap.addView(h, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
        }
        final EditText et = IosgramAssistantDialog.styleEditText(ctx, new EditText(ctx), "", false, resourcesProvider);
        et.setText(initial == null ? "" : initial);
        et.setSelection(et.getText().length());
        if (secret) {
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        } else {
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        }
        wrap.addView(et, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        new AlertDialog.Builder(ctx, resourcesProvider)
            .setTitle(title)
            .setView(wrap)
            .setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null)
            .setPositiveButton(IosgramConfig.t("Сохранить", "Save"), (d, w) -> {
                onSave.run(et.getText() == null ? "" : et.getText().toString().trim());
            })
            .show();
    }
}
