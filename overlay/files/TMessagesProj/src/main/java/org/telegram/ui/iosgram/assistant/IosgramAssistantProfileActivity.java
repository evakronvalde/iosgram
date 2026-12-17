package org.telegram.ui.iosgram.assistant;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.IosgramConfig;

import java.io.InputStream;
import java.lang.ref.SoftReference;

/**
 * Telegram-bot-style profile screen for the built-in {@code iOSgram} assistant.
 *
 * <p>Shows the mascot cover banner, bot avatar, local status, quick actions, description ("About"),
 * clickable command list, and local storage / privacy stats.
 */
public final class IosgramAssistantProfileActivity extends BaseFragment {

    private static final int MENU_SETTINGS = 1;
    private static volatile SoftReference<Bitmap> bannerCache = new SoftReference<>(null);

    private final Runnable onConfigChanged;
    private final Runnable onClear;
    private final Utilities.Callback<String> onCommand;

    private TextView heroModelView;
    private TextView aiModeValueView;
    private TextView msgCountValueView;
    private TextView cacheSizeValueView;
    private TextView aiReqsValueView;
    private ImageView avatarView;
    private IosgramAssistantMascotView footerMascotView;

    public IosgramAssistantProfileActivity() {
        this(null, null, null);
    }

    public IosgramAssistantProfileActivity(
        Runnable onConfigChanged,
        Runnable onClear,
        Utilities.Callback<String> onCommand
    ) {
        this.onConfigChanged = onConfigChanged;
        this.onClear = onClear;
        this.onCommand = onCommand;
    }

    /**
     * Loads and soft-caches the assistant mascot banner from assets off the UI thread.
     */
    public static void loadBannerAsync(Context context, Utilities.Callback<Bitmap> callback) {
        if (callback == null) return;
        final Bitmap cached = bannerCache.get();
        if (cached != null && !cached.isRecycled()) {
            callback.run(cached);
            return;
        }
        final Context appCtx = context != null ? context.getApplicationContext() : ApplicationLoader.applicationContext;
        if (appCtx == null) return;
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap bmp = null;
            try (InputStream is = appCtx.getAssets().open(IosgramAssistantConfig.BANNER_ASSET)) {
                final BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                bmp = BitmapFactory.decodeStream(is, null, opts);
            } catch (Throwable t) {
                FileLog.e("iosgram_assistant banner load failed", t);
            }
            if (bmp != null) {
                bannerCache = new SoftReference<>(bmp);
                final Bitmap ready = bmp;
                AndroidUtilities.runOnUIThread(() -> callback.run(ready));
            }
        });
    }

    public static GradientDrawable makeBannerPlaceholder() {
        return new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[]{0xFFD4CCF9, 0xFF9EA4F0}
        );
    }

    @Override
    public View createView(Context context) {
        final boolean dark = Theme.isCurrentThemeDark();
        final int accent = IosColors.accent();
        final int bgColor = dark ? 0xFF000000 : 0xFFF2F2F7;
        final int cardBg = dark ? 0xFF1C1C1E : 0xFFFFFFFF;
        final int barBg = dark ? 0xFF161618 : 0xFFFFFFFF;
        final int fgColor = dark ? 0xFFFFFFFF : 0xFF111114;
        final int subColor = dark ? 0xFF98989F : 0xFF6E6E73;
        final int divColor = dark ? 0x1FFFFFFF : 0x14000000;

        final Typeface tfSemi = IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD;
        final Typeface tfBold = IosFonts.bold() != null ? IosFonts.bold() : Typeface.DEFAULT_BOLD;
        final Typeface tfMed = IosFonts.medium() != null ? IosFonts.medium() : Typeface.DEFAULT;

        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setBackgroundColor(barBg);
        actionBar.setItemsColor(accent, false);
        actionBar.setTitleColor(fgColor);
        actionBar.setTitle(IosgramConfig.t("О боте", "Bot Info"));
        actionBar.setAllowOverlayTitle(true);
        actionBar.setCastShadows(false);

        final ActionBarMenu menu = actionBar.createMenu();
        menu.addItem(MENU_SETTINGS, R.drawable.msg_settings);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_SETTINGS) {
                    openSettings();
                }
            }
        });

        final LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bgColor);

        final View topDiv = new View(context);
        topDiv.setBackgroundColor(divColor);
        root.addView(topDiv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

        final ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);

        final LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(28));

        // 1. Hero cover banner + overlapping avatar
        final FrameLayout heroMedia = new FrameLayout(context);
        final FrameLayout bannerWrap = new FrameLayout(context);
        bannerWrap.setBackground(makeBannerPlaceholder());
        if (Build.VERSION.SDK_INT >= 21) {
            bannerWrap.setClipToOutline(true);
            bannerWrap.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(20));
                }
            });
        }
        final ImageView bannerImg = new ImageView(context);
        bannerImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bannerWrap.addView(bannerImg, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        final View bannerFade = new View(context);
        bannerFade.setBackground(new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x00000000, ColorUtils.setAlphaComponent(bgColor, dark ? 110 : 52)}
        ));
        bannerWrap.addView(bannerFade, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.BOTTOM));

        loadBannerAsync(context, bmp -> {
            if (bmp != null && !bmp.isRecycled()) {
                bannerImg.setImageBitmap(bmp);
            }
        });
        final int availW = Math.max(dp(260), context.getResources().getDisplayMetrics().widthPixels - dp(32));
        final int bannerH = Math.max(dp(168), Math.min(dp(236), Math.round(availW * (640f / 1024f))));
        final FrameLayout.LayoutParams bannerLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, bannerH, Gravity.TOP
        );
        bannerLp.bottomMargin = dp(34);
        heroMedia.addView(bannerWrap, bannerLp);

        final FrameLayout avatarRing = new FrameLayout(context);
        final GradientDrawable ringBg = new GradientDrawable();
        ringBg.setShape(GradientDrawable.OVAL);
        ringBg.setColor(bgColor);
        avatarRing.setBackground(ringBg);
        avatarRing.setPadding(dp(4), dp(4), dp(4), dp(4));
        if (Build.VERSION.SDK_INT >= 21) {
            avatarRing.setElevation(dp(4));
        }
        avatarView = new ImageView(context);
        avatarView.setScaleType(ImageView.ScaleType.FIT_XY);
        avatarView.setImageDrawable(new IosgramAssistantAvatarDrawable(true, false, dp(76)));
        avatarRing.addView(avatarView, LayoutHelper.createFrame(76, 76));
        heroMedia.addView(avatarRing, LayoutHelper.createFrame(84, 84, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM));
        content.addView(heroMedia, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Bot name + BOT pill badge
        final LinearLayout nameRow = new LinearLayout(context);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER);
        final TextView nameTv = new TextView(context);
        nameTv.setText(IosgramAssistantConfig.botName());
        nameTv.setTextColor(fgColor);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
        nameTv.setTypeface(tfBold);
        nameRow.addView(nameTv);

        final TextView botBadge = new TextView(context);
        botBadge.setText(IosgramConfig.t("БОТ", "BOT"));
        botBadge.setTextColor(accent);
        botBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10.5f);
        botBadge.setTypeface(tfSemi);
        botBadge.setPadding(dp(7), dp(2), dp(7), dp(2));
        final GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(6));
        badgeBg.setColor(ColorUtils.setAlphaComponent(accent, dark ? 44 : 28));
        botBadge.setBackground(badgeBg);
        nameRow.addView(botBadge, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 8, 2, 0, 0));
        content.addView(nameRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));

        heroModelView = new TextView(context);
        heroModelView.setGravity(Gravity.CENTER);
        heroModelView.setTextColor(subColor);
        heroModelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        content.addView(heroModelView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 14));

        // 2. Quick action buttons row (iOS Telegram bot profile style)
        final LinearLayout actionsRow = new LinearLayout(context);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.addView(makeActionTile(context, cardBg, accent, tfMed, R.drawable.msg_message,
            IosgramConfig.t("Чат", "Message"), this::finishFragment),
            LayoutHelper.createLinear(0, 62, 1f, 0, 0, 8, 0));
        actionsRow.addView(makeActionTile(context, cardBg, accent, tfMed, R.drawable.msg_search,
            IosgramConfig.t("Поиск", "Search"), () -> dispatchCommand("/search")),
            LayoutHelper.createLinear(0, 62, 1f, 0, 0, 8, 0));
        actionsRow.addView(makeActionTile(context, cardBg, accent, tfMed, R.drawable.msg_settings,
            IosgramConfig.t("Настройки", "Settings"), this::openSettings),
            LayoutHelper.createLinear(0, 62, 1f, 0, 0, 8, 0));
        actionsRow.addView(makeActionTile(context, cardBg, dark ? 0xFFFF6961 : 0xFFFF3B30, tfMed, R.drawable.msg_clear,
            IosgramConfig.t("Очистить", "Clear"), this::confirmClear),
            LayoutHelper.createLinear(0, 62, 1f));
        content.addView(actionsRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

        // 3. About card (username, description, AI mode, version)
        final LinearLayout aboutCard = makeCard(context, cardBg);

        final LinearLayout userRow = makeInfoRow(
            context, accent, subColor, tfMed,
            IosgramConfig.t("имя пользователя", "username"),
            IosgramAssistantConfig.BOT_USERNAME
        );
        final TextView userHint = new TextView(context);
        userHint.setText(IosgramConfig.t("Локальный бот без сервера Telegram", "Local bot without a Telegram server"));
        userHint.setTextColor(subColor);
        userHint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        userRow.addView(userHint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        userRow.setOnClickListener(v -> {
            AndroidUtilities.addToClipboard(IosgramAssistantConfig.BOT_USERNAME);
            if (getParentActivity() != null) {
                BulletinFactory.of(this).createCopyBulletin(IosgramConfig.t("Имя бота скопировано", "Bot username copied")).show();
            }
        });
        aboutCard.addView(userRow);
        aboutCard.addView(makeDivider(context, divColor));

        final String description = IosgramConfig.t(
            "Встроенный помощник iOSgram, который работает прямо на твоём устройстве.\n\n"
                + "Всё, что можно выполнить без облака, работает локально и не тратит токены: "
                + "стикеры и эмодзипаки (включая WebM), полные темы .attheme, редактирование языка "
                + "и всех ~10 000+ строк интерфейса, баннеры историй 3x1 / 3x2 / 3x3, обработка треков "
                + "и обложек, цитаты, мемы со шрифтами, Telegram HTML-виджеты, конструктор постов "
                + "и опросов, напоминания и диагностика.\n\n"
                + "Для свободного общения, генерации тем и стилизации языка по описанию можно "
                + "подключить собственный API-ключ ИИ.",
            "Built-in iOSgram helper running right on your device.\n\n"
                + "Everything deterministic runs locally with zero AI tokens: "
                + "stickers and emoji packs (including animated WebM), full .attheme themes, "
                + "language editing across all ~10,000+ app strings, 3x1 / 3x2 / 3x3 story banners, "
                + "audio tag and cover editing, quotes, custom-font memes, Telegram HTML widgets, "
                + "post and poll builder, reminders, and diagnostics.\n\n"
                + "Connect your own AI API key anytime for open-ended chat, custom theme generation, "
                + "or AI-styled translations."
        );
        aboutCard.addView(makeInfoRow(
            context, fgColor, subColor, Typeface.DEFAULT,
            IosgramConfig.t("описание", "about"),
            description
        ));
        aboutCard.addView(makeDivider(context, divColor));

        final LinearLayout aiRow = new LinearLayout(context);
        aiRow.setOrientation(LinearLayout.VERTICAL);
        aiRow.setPadding(dp(16), dp(12), dp(16), dp(12));
        final TextView aiLabel = new TextView(context);
        aiLabel.setText(IosgramConfig.t("режим ИИ", "AI mode"));
        aiLabel.setTextColor(subColor);
        aiLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        aiRow.addView(aiLabel);
        aiModeValueView = new TextView(context);
        aiModeValueView.setTextColor(accent);
        aiModeValueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        aiModeValueView.setTypeface(tfMed);
        aiRow.addView(aiModeValueView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        aiRow.setOnClickListener(v -> openSettings());
        aboutCard.addView(aiRow);
        aboutCard.addView(makeDivider(context, divColor));

        aboutCard.addView(makeInfoRow(
            context, fgColor, subColor, Typeface.DEFAULT,
            IosgramConfig.t("версия", "version"),
            IosgramConfig.APP_NAME + " " + IosgramConfig.STAGE + " (Telegram 13.4.6)"
        ));

        content.addView(aboutCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

        // 4. Commands card
        content.addView(makeSectionHeader(context, subColor, tfMed, IosgramConfig.t("КОМАНДЫ", "COMMANDS")));
        final LinearLayout cmdCard = makeCard(context, cardBg);
        final int[] cmdIcons = {
            R.drawable.msg_language,
            R.drawable.msg_theme,
            R.drawable.msg_sticker,
            R.drawable.msg_channel,
            R.drawable.msg_edit,
            R.drawable.msg_photos,
            R.drawable.msg_msgbubble,
            R.drawable.msg_info,
            R.drawable.msg_link,
            R.drawable.msg_help
        };
        final String[][] cmds = {
            {"/lang", IosgramConfig.t("Язык и все строки приложения", "Language and all app strings")},
            {"/theme", IosgramConfig.t("Создать или изменить тему .attheme", "Create or edit .attheme theme")},
            {"/sticker", IosgramConfig.t("Стикеры, эмодзи и стикерпаки", "Stickers, emoji, and packs")},
            {"/post", IosgramConfig.t("Конструктор поста, опроса и чеклиста", "Post, poll, and checklist builder")},
            {"/widget", IosgramConfig.t("Telegram HTML-виджеты", "Telegram HTML widgets")},
            {"/banner", IosgramConfig.t("Нарезать баннер историй", "Slice story banner")},
            {"/quote", IosgramConfig.t("Карточка-цитата из сообщения", "Quote card from a message")},
            {"/meme", IosgramConfig.t("Мем или демотиватор со шрифтами", "Meme or demotivator with fonts")},
            {"/keys", IosgramConfig.t("Гайд по бесплатным API-ключам ИИ", "Free AI API key guide")},
            {"/help", IosgramConfig.t("Полный список команд", "Full command list")}
        };
        for (int i = 0; i < cmds.length; i++) {
            final String cmd = cmds[i][0];
            final String desc = cmds[i][1];
            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(11), dp(16), dp(11));

            final ImageView ic = new ImageView(context);
            ic.setImageResource(cmdIcons[i]);
            ic.setColorFilter(new PorterDuffColorFilter(accent, PorterDuff.Mode.MULTIPLY));
            ic.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            row.addView(ic, LayoutHelper.createLinear(22, 22, 0, 0, 14, 0));

            final LinearLayout col = new LinearLayout(context);
            col.setOrientation(LinearLayout.VERTICAL);
            final TextView cmdTv = new TextView(context);
            cmdTv.setText(cmd);
            cmdTv.setTextColor(fgColor);
            cmdTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            cmdTv.setTypeface(tfSemi);
            final TextView descTv = new TextView(context);
            descTv.setText(desc);
            descTv.setTextColor(subColor);
            descTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            col.addView(cmdTv);
            col.addView(descTv);
            row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

            row.setOnClickListener(v -> dispatchCommand(cmd));
            cmdCard.addView(row);
            if (i < cmds.length - 1) {
                cmdCard.addView(makeInsetDivider(context, divColor, 52));
            }
        }
        content.addView(cmdCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

        // 5. Data & Privacy card
        content.addView(makeSectionHeader(context, subColor, tfMed, IosgramConfig.t("ДАННЫЕ И ПРИВАТНОСТЬ", "DATA & PRIVACY")));
        final LinearLayout statsCard = makeCard(context, cardBg);
        msgCountValueView = addStatRow(statsCard, context, fgColor, subColor,
            IosgramConfig.t("Сообщений в чате", "Messages in chat"), "0");
        statsCard.addView(makeDivider(context, divColor));
        cacheSizeValueView = addStatRow(statsCard, context, fgColor, subColor,
            IosgramConfig.t("Файлы и кеш бота", "Bot files and cache"), IosgramConfig.t("считаю...", "calculating..."));
        statsCard.addView(makeDivider(context, divColor));
        aiReqsValueView = addStatRow(statsCard, context, fgColor, subColor,
            IosgramConfig.t("Запросов к ИИ", "AI requests"), "0");
        content.addView(statsCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        final TextView privacyNote = new TextView(context);
        privacyNote.setText(IosgramConfig.t(
            "Переписка, временные файлы и API-ключи хранятся только на этом устройстве. "
                + "Бот не отправляет историю на серверы Telegram и не видит другие чаты, "
                + "пока ты сам не перешлёшь сообщение через «В ассистента».",
            "Chat history, temporary files, and API keys stay strictly on this device. "
                + "The bot never sends history to Telegram servers and cannot see other chats "
                + "unless you explicitly forward a message via \"Send to Assistant\"."
        ));
        privacyNote.setTextColor(subColor);
        privacyNote.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        privacyNote.setLineSpacing(dp(2), 1.0f);
        privacyNote.setPadding(dp(12), dp(2), dp(12), dp(8));
        content.addView(privacyNote);

        // Cozy animated mascot footer (sleeps when offline, hugs a heart when AI is active)
        footerMascotView = new IosgramAssistantMascotView(context, IosgramAssistantMascotView.MODE_LOVE);
        content.addView(footerMascotView, LayoutHelper.createLinear(92, 74, Gravity.CENTER_HORIZONTAL, 0, 10, 0, 4));

        scroll.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            final Insets sys = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
            content.setPadding(dp(16), dp(14), dp(16), dp(28) + sys.bottom);
            return insets;
        });

        refreshDynamicInfo();
        fragmentView = root;
        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshDynamicInfo();
        if (footerMascotView != null) footerMascotView.resume();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (footerMascotView != null) footerMascotView.pause();
    }

    private void refreshDynamicInfo() {
        final String provider = IosgramAssistantConfig.getProvider();
        final String resolved = IosgramAssistantConfig.P_AUTO.equals(provider)
            ? IosgramAssistantConfig.resolveAutoProvider()
            : provider;
        final String model = IosgramAssistantConfig.shortModelLabel();
        final boolean aiReady = !IosgramAssistantConfig.P_OFFLINE.equals(provider)
            && resolved != null && IosgramAssistantConfig.isProviderReady(resolved);
        final String providerLabel = IosgramAssistantConfig.P_OFFLINE.equals(provider)
            ? IosgramConfig.t("Только офлайн", "Offline only")
            : (aiReady
                ? IosgramAssistantConfig.providerTitle(resolved) + ", " + model
                : IosgramConfig.t("Локальный режим (ключ не задан)", "Local mode (no API key)"));

        if (footerMascotView != null) {
            footerMascotView.setMode(aiReady
                ? IosgramAssistantMascotView.MODE_LOVE
                : IosgramAssistantMascotView.MODE_SLEEP);
        }

        if (heroModelView != null) {
            heroModelView.setText(IosgramConfig.t("бот, локальный", "bot, local") + "\n" + providerLabel);
        }
        if (aiModeValueView != null) {
            aiModeValueView.setText(providerLabel);
        }
        if (msgCountValueView != null) {
            msgCountValueView.setText(String.valueOf(IosgramAssistantStore.get().count(currentAccount)));
        }
        if (aiReqsValueView != null) {
            final int reqs = IosgramAssistantConfig.getAiRequestCount();
            final long chars = IosgramAssistantConfig.getAiCharCount();
            aiReqsValueView.setText(chars > 0
                ? reqs + " (" + AndroidUtilities.formatWholeNumber((int) Math.min(Integer.MAX_VALUE, chars), 0) + " " + IosgramConfig.t("симв.", "chars") + ")"
                : String.valueOf(reqs));
        }
        if (avatarView != null) {
            avatarView.invalidate();
        }
        Utilities.globalQueue.postRunnable(() -> {
            final long bytes = IosgramAssistantConfig.mediaDirSizeBytes();
            final String formatted = AndroidUtilities.formatFileSize(bytes);
            AndroidUtilities.runOnUIThread(() -> {
                if (cacheSizeValueView != null) {
                    cacheSizeValueView.setText(formatted);
                }
            });
        });
    }

    private void openSettings() {
        if (getParentActivity() == null) return;
        IosgramAssistantSettingsSheet.show(getParentActivity(), () -> {
            refreshDynamicInfo();
            if (onConfigChanged != null) onConfigChanged.run();
        }, this::confirmClear);
    }

    private void confirmClear() {
        final Context ctx = getParentActivity();
        if (ctx == null) return;
        new AlertDialog.Builder(ctx)
            .setTitle(IosgramConfig.t("Очистить историю?", "Clear chat history?"))
            .setMessage(IosgramConfig.t(
                "Все сообщения в локальном чате бота будут удалены.",
                "All messages in the local bot chat will be deleted."
            ))
            .setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null)
            .setPositiveButton(IosgramConfig.t("Очистить", "Clear"), (d, w) -> {
                if (onClear != null) {
                    onClear.run();
                } else {
                    IosgramAssistantStore.get().clear(currentAccount);
                }
                refreshDynamicInfo();
                if (getParentActivity() != null) {
                    BulletinFactory.of(this).createSimpleBulletin(
                        R.raw.info,
                        IosgramConfig.t("История чата очищена", "Chat history cleared")
                    ).show();
                }
            })
            .show();
    }

    private void dispatchCommand(String cmd) {
        finishFragment();
        if (onCommand != null && !TextUtils.isEmpty(cmd)) {
            AndroidUtilities.runOnUIThread(() -> onCommand.run(cmd), 140);
        }
    }

    private static LinearLayout makeCard(Context ctx, int bg) {
        final LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        final GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(16));
        gd.setColor(bg);
        card.setBackground(gd);
        if (Build.VERSION.SDK_INT >= 21) {
            card.setClipToOutline(true);
        }
        return card;
    }

    private static LinearLayout makeActionTile(
        Context ctx, int bg, int tint, Typeface tf, int iconRes, String label, Runnable onClick
    ) {
        final LinearLayout tile = new LinearLayout(ctx);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(4), dp(8), dp(4), dp(8));
        final GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(14));
        gd.setColor(bg);
        tile.setBackground(gd);

        final ImageView iv = new ImageView(ctx);
        iv.setImageResource(iconRes);
        iv.setColorFilter(new PorterDuffColorFilter(tint, PorterDuff.Mode.MULTIPLY));
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        tile.addView(iv, LayoutHelper.createLinear(22, 22));

        final TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(tint);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        tv.setTypeface(tf);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(tv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));

        tile.setOnClickListener(v -> onClick.run());
        return tile;
    }

    private static LinearLayout makeInfoRow(
        Context ctx, int valueColor, int labelColor, Typeface valueTf, String label, String value
    ) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        final TextView lb = new TextView(ctx);
        lb.setText(label);
        lb.setTextColor(labelColor);
        lb.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        row.addView(lb);
        final TextView val = new TextView(ctx);
        val.setText(value);
        val.setTextColor(valueColor);
        val.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        val.setTypeface(valueTf);
        val.setLineSpacing(dp(2.5f), 1.0f);
        row.addView(val, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        return row;
    }

    private static TextView makeSectionHeader(Context ctx, int color, Typeface tf, String title) {
        final TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tv.setTypeface(tf);
        tv.setPadding(dp(14), 0, dp(14), dp(6));
        return tv;
    }

    private static TextView addStatRow(
        LinearLayout card, Context ctx, int fg, int sub, String label, String initial
    ) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        final TextView lb = new TextView(ctx);
        lb.setText(label);
        lb.setTextColor(fg);
        lb.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        row.addView(lb, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));
        final TextView val = new TextView(ctx);
        val.setText(initial);
        val.setTextColor(sub);
        val.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        row.addView(val);
        card.addView(row);
        return val;
    }

    private static View makeDivider(Context ctx, int color) {
        return makeInsetDivider(ctx, color, 16);
    }

    private static View makeInsetDivider(Context ctx, int color, int leftDp) {
        final View v = new View(ctx);
        v.setBackgroundColor(color);
        v.setLayoutParams(LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, leftDp, 0, 0, 0));
        return v;
    }
}
