package org.telegram.ui.iosgram.assistant;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramProfileV2Views;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.utils.glass.fade.GlassFadeBlurredDrawable;
import org.telegram.utils.glass.source.GlassSourceColor;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

import java.io.InputStream;
import java.lang.ref.SoftReference;
import java.util.Arrays;

/**
 * Native iOSgram Profile-v2-style info screen for the built-in {@code iOSgram} assistant bot.
 *
 * <p>Matches regular profiles with a full-bleed cover banner that gently fades into the grouped
 * background with parallax on scroll, progressive Liquid Glass header blur, circular glass
 * navigation buttons, {@link IosgramProfileV2Views.ActionButtonsRowView}, and native 26 dp
 * rounded section cards, while embedding the looped cat sprite-sheet mascot cleanly in the cover
 * corner and footer.
 */
public final class IosgramAssistantProfileActivity extends BaseFragment {

    private static volatile SoftReference<Bitmap> bannerCache = new SoftReference<>(null);

    private static final int ACT_CHAT = 1;
    private static final int ACT_SEARCH = 2;
    private static final int ACT_SETTINGS = 3;
    private static final int ACT_MORE = 4;

    private final Runnable onConfigChanged;
    private final Runnable onClear;
    private final Utilities.Callback<String> onCommand;
    private final Runnable onHide;

    private final GlassSourceColor headerFadeColor = new GlassSourceColor();
    private boolean capturingGlass;
    private int statusBarInset;
    private int navBarInset;
    private int bannerHeightPx;
    private int bgColor;
    private float overBannerAmount = 1f;
    private Boolean lastAppliedLightStatusBar;

    private ScrollView scrollView;
    private LinearLayout scrollContent;
    private ImageView bannerImg;
    private View headerBlurView;
    private View navBarFadeView;
    private LinearLayout collapsedTitleBox;
    private IosgramProfileV2Views.GlassNavButton backNavBtn;
    private IosgramProfileV2Views.GlassNavButton settingsNavBtn;
    private IosgramProfileV2Views.GlassNavButton moreNavBtn;
    private IosgramProfileV2Views.ActionButtonsRowView actionButtonsRow;

    private ImageView avatarView;
    private TextView heroModelView;
    private TextView collapsedSubView;
    private IosgramProfileV2Views.InfoFieldRowView aiModeRow;
    private IosgramProfileV2Views.ActionCellRowView msgCountRow;
    private IosgramProfileV2Views.ActionCellRowView cacheSizeRow;
    private IosgramProfileV2Views.ActionCellRowView aiReqsRow;
    private IosgramAssistantMascotView footerMascotView;

    public IosgramAssistantProfileActivity() {
        this(null, null, null, null);
    }

    public IosgramAssistantProfileActivity(
        Runnable onConfigChanged,
        Runnable onClear,
        Utilities.Callback<String> onCommand
    ) {
        this(onConfigChanged, onClear, onCommand, null);
    }

    public IosgramAssistantProfileActivity(
        Runnable onConfigChanged,
        Runnable onClear,
        Utilities.Callback<String> onCommand,
        Runnable onHide
    ) {
        this.onConfigChanged = onConfigChanged;
        this.onClear = onClear;
        this.onCommand = onCommand;
        this.onHide = onHide;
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
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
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
    public ActionBar createActionBar(Context context) {
        final ActionBar ab = super.createActionBar(context);
        ab.setAddToContainer(false);
        return ab;
    }

    @Override
    public boolean isLightStatusBar() {
        if (overBannerAmount > 0.35f) {
            return false;
        }
        return !Theme.isCurrentThemeDark();
    }

    @Override
    protected int getSimpleGlassBackgroundColor() {
        return Theme.getColor(Theme.key_windowBackgroundGray, resourceProvider);
    }

    @Override
    public boolean drawEdgeNavigationBar() {
        return true;
    }

    public GlassSourceRenderNode getGlassSource() {
        final BaseFragmentSimpleGlass sg = getBaseSimpleGlass();
        return sg != null ? sg.getGlassSource() : null;
    }

    public GlassSourceRenderNode getFrostedGlassSource() {
        final BaseFragmentSimpleGlass sg = getBaseSimpleGlass();
        return sg != null ? sg.getFrostedGlassSource() : null;
    }

    @Override
    public View createView(Context context) {
        this.hasOwnBackground = true;
        if (this.actionBar != null) {
            this.actionBar.setAddToContainer(false);
        }

        final boolean dark = Theme.isCurrentThemeDark();
        final int accent = IosColors.accent();
        bgColor = Theme.getColor(Theme.key_windowBackgroundGray, resourceProvider);
        final int fgColor = dark ? 0xFFFFFFFF : 0xFF000000;
        final int subColor = dark ? 0x99EBEBF5 : 0x993C3C43;
        statusBarInset = AndroidUtilities.statusBarHeight;

        final Typeface tfReg = IosFonts.regular() != null ? IosFonts.regular() : Typeface.DEFAULT;
        final Typeface tfSemi = IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD;
        final Typeface tfBold = IosFonts.bold() != null ? IosFonts.bold() : Typeface.DEFAULT_BOLD;

        final FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(bgColor);

        scrollView = new ScrollView(context);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setClipToPadding(false);
        scrollView.setFillViewport(true);
        scrollView.setOverScrollMode(View.OVER_SCROLL_ALWAYS);

        // Skip actionButtonsRow during Liquid Glass backdrop capture to avoid HWUI RenderNode recursion.
        final LinearLayout content = new LinearLayout(context) {
            @Override
            protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
                if (capturingGlass && child == actionButtonsRow) {
                    return false;
                }
                return super.drawChild(canvas, child, drawingTime);
            }
        };
        content.setOrientation(LinearLayout.VERTICAL);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        scrollContent = content;

        // 1. Full-bleed hero cover banner (with parallax & soft gradient fade) + overlapping avatar
        final int screenW = Math.max(dp(300), context.getResources().getDisplayMetrics().widthPixels);
        bannerHeightPx = Math.max(dp(212), Math.min(dp(296), Math.round(screenW * (640f / 1024f)))) + Math.round(statusBarInset * 0.45f);
        final FrameLayout heroMedia = new FrameLayout(context);
        heroMedia.setClipChildren(false);

        final FrameLayout bannerWrap = new FrameLayout(context);
        bannerWrap.setBackground(makeBannerPlaceholder());
        bannerWrap.setClipChildren(true);
        bannerWrap.setClipToPadding(true);

        bannerImg = new ImageView(context);
        bannerImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bannerWrap.addView(bannerImg, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        loadBannerAsync(context, bmp -> {
            if (bmp != null && !bmp.isRecycled() && bannerImg != null) {
                bannerImg.setImageBitmap(bmp);
                invalidateGlass(true);
            }
        });

        // Soft top scrim for status bar icons and floating glass buttons
        final View topScrim = new View(context);
        topScrim.setBackground(new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x6E000000, 0x26000000, 0x00000000}
        ));
        bannerWrap.addView(topScrim, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 118, Gravity.TOP));

        // Smooth bottom fade blending the cover directly into the profile background
        final View bottomFade = new View(context);
        bottomFade.setBackground(new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{
                ColorUtils.setAlphaComponent(bgColor, 0),
                ColorUtils.setAlphaComponent(bgColor, dark ? 165 : 150),
                bgColor
            }
        ));
        bannerWrap.addView(bottomFade, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 96, Gravity.BOTTOM));

        final FrameLayout.LayoutParams bannerLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, bannerHeightPx, Gravity.TOP
        );
        bannerLp.bottomMargin = dp(42);
        heroMedia.addView(bannerWrap, bannerLp);

        final FrameLayout avatarRing = new FrameLayout(context);
        final GradientDrawable ringBg = new GradientDrawable();
        ringBg.setShape(GradientDrawable.OVAL);
        ringBg.setColor(bgColor);
        avatarRing.setBackground(ringBg);
        avatarRing.setPadding(dp(4), dp(4), dp(4), dp(4));
        if (Build.VERSION.SDK_INT >= 21) {
            avatarRing.setElevation(dp(6));
        }
        avatarView = new ImageView(context);
        avatarView.setScaleType(ImageView.ScaleType.FIT_XY);
        avatarView.setImageDrawable(new IosgramAssistantAvatarDrawable(true, false, dp(96)));
        avatarRing.addView(avatarView, LayoutHelper.createFrame(96, 96));
        avatarRing.setOnClickListener(v -> {
            v.animate().cancel();
            v.setScaleX(0.93f);
            v.setScaleY(0.93f);
            v.animate().scaleX(1f).scaleY(1f).setDuration(220L).start();
        });
        heroMedia.addView(avatarRing, LayoutHelper.createFrame(104, 104, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM));
        content.addView(heroMedia, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Bot name + subtle BOT badge
        final LinearLayout nameRow = new LinearLayout(context);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER);
        final TextView nameTv = new TextView(context);
        nameTv.setText(IosgramAssistantConfig.botName());
        nameTv.setTextColor(fgColor);
        IosFonts.textViewSetTextSize(nameTv, TypedValue.COMPLEX_UNIT_DIP, 28f);
        IosFonts.textViewSetTypeface(nameTv, tfBold);
        nameRow.addView(nameTv);

        final TextView botBadge = new TextView(context);
        botBadge.setText(IosgramConfig.t("БОТ", "BOT"));
        botBadge.setTextColor(accent);
        IosFonts.textViewSetTextSize(botBadge, TypedValue.COMPLEX_UNIT_DIP, 11f);
        IosFonts.textViewSetTypeface(botBadge, tfSemi);
        botBadge.setPadding(dp(7), dp(2), dp(7), dp(2));
        final GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(7));
        badgeBg.setColor(ColorUtils.setAlphaComponent(accent, dark ? 44 : 28));
        botBadge.setBackground(badgeBg);
        nameRow.addView(botBadge, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 8, 2, 0, 0));
        content.addView(nameRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 10, 16, 0));

        heroModelView = new TextView(context);
        heroModelView.setGravity(Gravity.CENTER);
        heroModelView.setTextColor(subColor);
        heroModelView.setLineSpacing(dp(1.5f), 1f);
        IosFonts.textViewSetTextSize(heroModelView, TypedValue.COMPLEX_UNIT_DIP, 15f);
        IosFonts.textViewSetTypeface(heroModelView, tfReg);
        content.addView(heroModelView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 3, 24, 16));

        // 2. Native Profile v2 circular glass quick actions (with proper iOS message bubble icon)
        actionButtonsRow = new IosgramProfileV2Views.ActionButtonsRowView(context);
        actionButtonsRow.setActions(Arrays.asList(
            new IosgramProfileV2Views.ActionSpec(
                ACT_CHAT, R.drawable.ios_peer_info_buttonmessage,
                IosgramConfig.t("чат", "message"), this::finishFragment, null
            ),
            new IosgramProfileV2Views.ActionSpec(
                ACT_SEARCH, R.drawable.ios_peer_info_buttonsearch,
                IosgramConfig.t("поиск", "search"), () -> dispatchCommand("/search"), null
            ),
            new IosgramProfileV2Views.ActionSpec(
                ACT_SETTINGS, R.drawable.msg_settings,
                IosgramConfig.t("настройки", "settings"), this::openSettings, null
            ),
            new IosgramProfileV2Views.ActionSpec(
                ACT_MORE, R.drawable.ios_peer_info_buttonmore,
                IosgramConfig.t("ещё", "more"),
                () -> showMoreMenu(actionButtonsRow.getChildCount() > 3 ? actionButtonsRow.getChildAt(3) : actionButtonsRow),
                null
            )
        ));
        content.addView(actionButtonsRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 74, 0, 0, 0, 18));

        // 3. About card (native 26 dp RoundedSectionCard + InfoFieldRowView)
        final IosgramProfileV2Views.RoundedSectionCard aboutCard = new IosgramProfileV2Views.RoundedSectionCard(context);

        final Runnable copyUsername = () -> {
            AndroidUtilities.addToClipboard(IosgramAssistantConfig.BOT_USERNAME);
            if (getParentActivity() != null) {
                BulletinFactory.of(this).createCopyBulletin(
                    IosgramConfig.t("Имя бота скопировано", "Bot username copied")
                ).show();
            }
        };
        final IosgramProfileV2Views.InfoFieldRowView userRow = new IosgramProfileV2Views.InfoFieldRowView(
            context,
            IosgramConfig.t("имя пользователя", "username"),
            IosgramAssistantConfig.BOT_USERNAME,
            true, false, R.drawable.msg_copy, copyUsername
        );
        userRow.setOnClickListener(v -> copyUsername.run());
        aboutCard.addView(userRow);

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
        aboutCard.addView(new IosgramProfileV2Views.InfoFieldRowView(
            context,
            IosgramConfig.t("описание", "bio"),
            description,
            false, true, 0, null
        ));

        aiModeRow = new IosgramProfileV2Views.InfoFieldRowView(
            context,
            IosgramConfig.t("режим ИИ", "AI mode"),
            "",
            true, false, 0, null
        );
        aiModeRow.setOnClickListener(v -> openSettings());
        aboutCard.addView(aiModeRow);

        aboutCard.addView(new IosgramProfileV2Views.InfoFieldRowView(
            context,
            IosgramConfig.t("версия", "version"),
            IosgramConfig.APP_NAME + " " + IosgramConfig.STAGE + " (Telegram 13.4.6)",
            false, false, 0, null
        ));
        content.addView(aboutCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 18));

        // 4. Commands section
        content.addView(
            new IosgramProfileV2Views.SectionHeaderLabelView(context, IosgramConfig.t("Команды", "Commands"), null),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 2)
        );
        final IosgramProfileV2Views.RoundedSectionCard cmdCard = new IosgramProfileV2Views.RoundedSectionCard(context);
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
            {"/proxy", IosgramConfig.t("Подбор стратегии прокси и разбор логов", "Proxy strategy advisor and log analysis")},
            {"/keys", IosgramConfig.t("Гайд по бесплатным API-ключам ИИ", "Free AI API key guide")},
            {"/help", IosgramConfig.t("Полный список команд", "Full command list")}
        };
        final int chevronColor = dark ? 0x4DEBEBF5 : 0x4D3C3C43;
        for (int i = 0; i < cmds.length; i++) {
            final String cmd = cmds[i][0];
            final String desc = cmds[i][1];
            cmdCard.addView(makeCommandRow(context, cmdIcons[i], cmd, desc, accent, fgColor, subColor, chevronColor, tfSemi, tfReg, () -> dispatchCommand(cmd)));
        }
        content.addView(cmdCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 18));

        // 5. Data & Privacy section
        content.addView(
            new IosgramProfileV2Views.SectionHeaderLabelView(context, IosgramConfig.t("Данные и приватность", "Data and privacy"), null),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 2)
        );
        final IosgramProfileV2Views.RoundedSectionCard statsCard = new IosgramProfileV2Views.RoundedSectionCard(context);
        msgCountRow = new IosgramProfileV2Views.ActionCellRowView(
            context, 0, IosgramConfig.t("Сообщений в чате", "Messages in chat"), "0", false, false, false, () -> {}
        );
        msgCountRow.setClickable(false);
        statsCard.addView(msgCountRow);

        cacheSizeRow = new IosgramProfileV2Views.ActionCellRowView(
            context, 0, IosgramConfig.t("Файлы и кеш бота", "Bot files and cache"), IosgramConfig.t("считаю...", "calculating..."), false, false, false, () -> {}
        );
        cacheSizeRow.setClickable(false);
        statsCard.addView(cacheSizeRow);

        aiReqsRow = new IosgramProfileV2Views.ActionCellRowView(
            context, 0, IosgramConfig.t("Запросов к ИИ", "AI requests"), "0", false, false, false, () -> {}
        );
        aiReqsRow.setClickable(false);
        statsCard.addView(aiReqsRow);

        statsCard.addView(new IosgramProfileV2Views.ActionCellRowView(
            context, R.drawable.msg_clear, IosgramConfig.t("Очистить историю", "Clear history"), null, false, true, false, this::confirmClear
        ));
        if (onHide != null) {
            statsCard.addView(new IosgramProfileV2Views.ActionCellRowView(
                context, R.drawable.msg_delete, IosgramConfig.t("Скрыть чат", "Hide chat"), null, false, true, false, this::confirmHide
            ));
        }
        content.addView(statsCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 8));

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
        IosFonts.textViewSetTextSize(privacyNote, TypedValue.COMPLEX_UNIT_DIP, 13f);
        IosFonts.textViewSetTypeface(privacyNote, tfReg);
        privacyNote.setLineSpacing(dp(2f), 1f);
        privacyNote.setPadding(dp(30), dp(2), dp(30), dp(10));
        content.addView(privacyNote);

        // Cozy animated mascot footer (sleeps when offline, hugs a heart when AI is active)
        footerMascotView = new IosgramAssistantMascotView(context, IosgramAssistantMascotView.MODE_LOVE);
        content.addView(footerMascotView, LayoutHelper.createLinear(92, 74, Gravity.CENTER_HORIZONTAL, 0, 6, 0, 10));

        content.setPadding(0, 0, 0, dp(24));
        scrollView.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        // 6. Floating progressive-blur header & native Liquid Glass navigation buttons
        headerBlurView = new View(context);
        headerBlurView.setClickable(false);
        headerBlurView.setFocusable(false);
        headerBlurView.setAlpha(0f);
        root.addView(headerBlurView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 96, Gravity.TOP));

        collapsedTitleBox = new LinearLayout(context);
        collapsedTitleBox.setOrientation(LinearLayout.VERTICAL);
        collapsedTitleBox.setGravity(Gravity.CENTER);
        collapsedTitleBox.setAlpha(0f);
        collapsedTitleBox.setClickable(false);
        final TextView cTitle = new TextView(context);
        cTitle.setText(IosgramAssistantConfig.botName());
        cTitle.setTextColor(fgColor);
        IosFonts.textViewSetTextSize(cTitle, TypedValue.COMPLEX_UNIT_DIP, 17f);
        IosFonts.textViewSetTypeface(cTitle, tfSemi);
        cTitle.setSingleLine(true);
        cTitle.setEllipsize(TextUtils.TruncateAt.END);
        collapsedTitleBox.addView(cTitle, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        collapsedSubView = new TextView(context);
        collapsedSubView.setText(IosgramConfig.t("бот", "bot"));
        collapsedSubView.setTextColor(subColor);
        IosFonts.textViewSetTextSize(collapsedSubView, TypedValue.COMPLEX_UNIT_DIP, 12f);
        IosFonts.textViewSetTypeface(collapsedSubView, tfReg);
        collapsedSubView.setSingleLine(true);
        collapsedTitleBox.addView(collapsedSubView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        root.addView(collapsedTitleBox, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 44, Gravity.TOP, 118, 0, 118, 0));

        backNavBtn = new IosgramProfileV2Views.GlassNavButton(context, IosgramProfileV2Views.GlassNavButton.ICON_BACK, null);
        backNavBtn.setContentDescription(IosgramConfig.t("Назад", "Back"));
        backNavBtn.setOverColorAmount(1f);
        backNavBtn.setOnClickListener(v -> finishFragment());
        root.addView(backNavBtn, LayoutHelper.createFrame(44, 44, Gravity.LEFT | Gravity.TOP, 14, 0, 0, 0));

        settingsNavBtn = new IosgramProfileV2Views.GlassNavButton(context, IosgramProfileV2Views.GlassNavButton.ICON_SETTINGS, null);
        settingsNavBtn.setContentDescription(IosgramConfig.t("Настройки ИИ", "AI Settings"));
        settingsNavBtn.setOverColorAmount(1f);
        settingsNavBtn.setOnClickListener(v -> openSettings());
        root.addView(settingsNavBtn, LayoutHelper.createFrame(44, 44, Gravity.RIGHT | Gravity.TOP, 0, 0, 66, 0));

        moreNavBtn = new IosgramProfileV2Views.GlassNavButton(context, IosgramProfileV2Views.GlassNavButton.ICON_MORE, null);
        moreNavBtn.setContentDescription(IosgramConfig.t("Ещё", "More"));
        moreNavBtn.setOverColorAmount(1f);
        moreNavBtn.setOnClickListener(v -> showMoreMenu(v));
        root.addView(moreNavBtn, LayoutHelper.createFrame(44, 44, Gravity.RIGHT | Gravity.TOP, 0, 0, 14, 0));

        navBarFadeView = new View(context);
        navBarFadeView.setClickable(false);
        navBarFadeView.setFocusable(false);
        root.addView(navBarFadeView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 0, Gravity.BOTTOM));

        // Wire live Liquid Glass engine matching IosgramProfileV2Activity
        try {
            final BaseFragmentSimpleGlass simpleGlass = getBaseSimpleGlass();
            if (simpleGlass != null) {
                glassEngine.setRoot(root);
                simpleGlass.setViews(root, (View) null, resourceProvider);
                simpleGlass.setCapture((Canvas canvas, RectF bounds) -> drawGlassBackdrop(canvas, bounds));
                headerFadeColor.setColor(bgColor);
                final Drawable blurD = simpleGlass.createActionBarFadeDrawable(headerBlurView);
                if (blurD instanceof GlassFadeBlurredDrawable) {
                    ((GlassFadeBlurredDrawable) blurD).setOverlayColorSource(headerFadeColor);
                }
                headerBlurView.setBackground(blurD);
                final Drawable navD = simpleGlass.createNavigationBarFadeDrawable(navBarFadeView);
                if (navD instanceof GlassFadeBlurredDrawable) {
                    ((GlassFadeBlurredDrawable) navD).setOverlayColorSource(headerFadeColor);
                }
                navBarFadeView.setBackground(navD);

                final BlurredBackgroundProvider navProvider = BlurredBackgroundProviderImpl.mainTabs(resourceProvider);
                backNavBtn.setGlassFactory(simpleGlass.factory, navProvider);
                settingsNavBtn.setGlassFactory(simpleGlass.factory, navProvider);
                moreNavBtn.setGlassFactory(simpleGlass.factory, navProvider);
                actionButtonsRow.setGlassFactory(simpleGlass.factory, navProvider);
            }
        } catch (Throwable t) {
            FileLog.e("iosgram_assistant profile glass init failed", t);
        }

        scrollView.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) -> updateScrollChrome(scrollY));

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            final Insets topSys = insets.getInsets(WindowInsetsCompat.Type.statusBars());
            final Insets botSys = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
            statusBarInset = Math.max(topSys.top, AndroidUtilities.statusBarHeight);
            navBarInset = botSys.bottom;
            applyHeaderInsets(content);
            updateScrollChrome(scrollView != null ? scrollView.getScrollY() : 0);
            return insets;
        });

        applyHeaderInsets(content);
        updateScrollChrome(0);
        refreshDynamicInfo();
        root.post(() -> invalidateGlass(true));
        fragmentView = root;
        return fragmentView;
    }

    private void applyHeaderInsets(LinearLayout content) {
        final int barH = Math.max(dp(52), ActionBar.getCurrentActionBarHeight());
        final int btnTop = statusBarInset + Math.max(dp(4), (barH - dp(44)) / 2);
        if (backNavBtn != null) {
            ((FrameLayout.LayoutParams) backNavBtn.getLayoutParams()).topMargin = btnTop;
            backNavBtn.requestLayout();
        }
        if (settingsNavBtn != null) {
            ((FrameLayout.LayoutParams) settingsNavBtn.getLayoutParams()).topMargin = btnTop;
            settingsNavBtn.requestLayout();
        }
        if (moreNavBtn != null) {
            ((FrameLayout.LayoutParams) moreNavBtn.getLayoutParams()).topMargin = btnTop;
            moreNavBtn.requestLayout();
        }
        if (collapsedTitleBox != null) {
            ((FrameLayout.LayoutParams) collapsedTitleBox.getLayoutParams()).topMargin = btnTop;
            collapsedTitleBox.requestLayout();
        }
        if (headerBlurView != null) {
            final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) headerBlurView.getLayoutParams();
            lp.height = statusBarInset + barH + dp(24);
            headerBlurView.requestLayout();
        }
        if (navBarFadeView != null) {
            final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) navBarFadeView.getLayoutParams();
            lp.height = navBarInset;
            navBarFadeView.setVisibility(navBarInset > 0 ? View.VISIBLE : View.GONE);
            navBarFadeView.requestLayout();
        }
        if (content != null) {
            content.setPadding(0, 0, 0, dp(24) + navBarInset);
        }
    }

    private void updateScrollChrome(int scrollY) {
        final float sy = Math.max(0, scrollY);
        if (bannerImg != null) {
            bannerImg.setTranslationY(sy * 0.36f);
        }
        final float collapseDist = Math.max(dp(80), bannerHeightPx - statusBarInset - dp(56));
        final float progress = Math.max(0f, Math.min(1f, sy / collapseDist));
        if (headerBlurView != null) {
            headerBlurView.setAlpha(progress);
        }
        overBannerAmount = Math.max(0f, Math.min(1f, 1f - progress * 1.25f));
        if (backNavBtn != null) backNavBtn.setOverColorAmount(overBannerAmount);
        if (settingsNavBtn != null) settingsNavBtn.setOverColorAmount(overBannerAmount);
        if (moreNavBtn != null) moreNavBtn.setOverColorAmount(overBannerAmount);

        if (collapsedTitleBox != null) {
            final float titleStart = bannerHeightPx + dp(24) - statusBarInset;
            final float titleAlpha = Math.max(0f, Math.min(1f, (sy - titleStart) / dp(42)));
            collapsedTitleBox.setAlpha(titleAlpha);
            collapsedTitleBox.setTranslationY((1f - titleAlpha) * dp(8));
        }

        final boolean lightBars = isLightStatusBar();
        if (lastAppliedLightStatusBar == null || lastAppliedLightStatusBar != lightBars) {
            lastAppliedLightStatusBar = lightBars;
            if (getParentActivity() != null && getParentActivity().getWindow() != null) {
                AndroidUtilities.setLightStatusBar(getParentActivity().getWindow(), lightBars);
            }
        }
        invalidateGlass(false);
    }

    private void drawGlassBackdrop(Canvas canvas, RectF bounds) {
        if (capturingGlass || isFinishing() || scrollView == null || scrollContent == null || !scrollView.isAttachedToWindow()) {
            return;
        }
        if (scrollView.getWidth() <= 0 || scrollView.getHeight() <= 0) {
            return;
        }
        capturingGlass = true;
        final int sc = canvas.save();
        try {
            if (bounds != null) {
                canvas.clipRect(bounds);
            }
            canvas.drawColor(bgColor);
            canvas.translate(-scrollView.getScrollX(), -scrollView.getScrollY());
            scrollContent.draw(canvas);
        } catch (Throwable ignore) {
        } finally {
            canvas.restoreToCount(sc);
            capturingGlass = false;
        }
    }

    private void invalidateGlass(boolean contentChanged) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                if (contentChanged) {
                    glassEngine.invalidate();
                } else {
                    glassEngine.invalidateScroll();
                }
            } catch (Throwable ignore) {
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshDynamicInfo();
        if (footerMascotView != null) footerMascotView.resume();
        updateScrollChrome(scrollView != null ? scrollView.getScrollY() : 0);
    }

    @Override
    public void onPause() {
        super.onPause();
        if (footerMascotView != null) footerMascotView.pause();
    }

    @Override
    public void onFragmentDestroy() {
        try {
            if (backNavBtn != null) backNavBtn.setGlassFactory(null, null);
            if (settingsNavBtn != null) settingsNavBtn.setGlassFactory(null, null);
            if (moreNavBtn != null) moreNavBtn.setGlassFactory(null, null);
            if (actionButtonsRow != null) actionButtonsRow.setGlassFactory(null, null);
            if (headerBlurView != null) headerBlurView.setBackground(null);
            if (navBarFadeView != null) navBarFadeView.setBackground(null);
            final BaseFragmentSimpleGlass sg = getBaseSimpleGlass();
            if (sg != null) {
                sg.setCapture((c, b) -> {});
            }
        } catch (Throwable ignore) {
        }
        super.onFragmentDestroy();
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
        if (collapsedSubView != null) {
            collapsedSubView.setText(IosgramConfig.t("бот, локальный", "bot, local"));
        }
        if (aiModeRow != null) {
            aiModeRow.setValue(providerLabel);
        }
        if (msgCountRow != null) {
            final int acc = currentAccount;
            IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
                final int cnt = IosgramAssistantStore.get().count(acc);
                AndroidUtilities.runOnUIThread(() -> {
                    if (msgCountRow != null) {
                        msgCountRow.setSubtitleText(String.valueOf(cnt));
                    }
                });
            });
        }
        if (aiReqsRow != null) {
            final int reqs = IosgramAssistantConfig.getAiRequestCount();
            final long totTok = IosgramAssistantConfig.getAiTotalTokens();
            final long chars = IosgramAssistantConfig.getAiCharCount();
            if (totTok > 0L) {
                aiReqsRow.setSubtitleText(reqs + " (" + AndroidUtilities.formatWholeNumber((int) Math.min(Integer.MAX_VALUE, totTok), 0) + " " + IosgramConfig.t("ток.", "tok") + ")");
            } else if (chars > 0L) {
                aiReqsRow.setSubtitleText(reqs + " (" + AndroidUtilities.formatWholeNumber((int) Math.min(Integer.MAX_VALUE, chars), 0) + " " + IosgramConfig.t("симв.", "chars") + ")");
            } else {
                aiReqsRow.setSubtitleText(String.valueOf(reqs));
            }
        }
        if (avatarView != null) {
            avatarView.invalidate();
        }
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            final long bytes = IosgramAssistantConfig.mediaDirSizeBytes();
            final String formatted = AndroidUtilities.formatFileSize(bytes);
            AndroidUtilities.runOnUIThread(() -> {
                if (cacheSizeRow != null) {
                    cacheSizeRow.setSubtitleText(formatted);
                }
            });
        });
    }

    private void showMoreMenu(View anchor) {
        final View target = anchor != null ? anchor : (moreNavBtn != null ? moreNavBtn : fragmentView);
        IosgramAssistantDialog.showMoreMenu(
            this,
            target,
            this::openSettings,
            this::dispatchCommand,
            this::confirmClear,
            onHide != null ? this::confirmHide : null
        );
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
        new AlertDialog.Builder(ctx, resourceProvider)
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
                    final int acc = currentAccount;
                    IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
                        IosgramAssistantStore.get().clear(acc);
                        AndroidUtilities.runOnUIThread(this::refreshDynamicInfo);
                    });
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

    private void confirmHide() {
        final Context ctx = getParentActivity();
        if (ctx == null || onHide == null) return;
        new AlertDialog.Builder(ctx, resourceProvider)
            .setTitle(IosgramConfig.t("Скрыть чат?", "Hide chat?"))
            .setMessage(IosgramConfig.t(
                "Чат исчезнет из списка диалогов. Вернуть его можно в настройках iOSgram.",
                "The chat will be hidden from your dialog list. You can reopen it anytime from iOSgram settings."
            ))
            .setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null)
            .setPositiveButton(IosgramConfig.t("Скрыть", "Hide"), (d, w) -> {
                finishFragment();
                AndroidUtilities.runOnUIThread(onHide, 120);
            })
            .show();
    }

    private void dispatchCommand(String cmd) {
        finishFragment();
        if (onCommand != null && !TextUtils.isEmpty(cmd)) {
            AndroidUtilities.runOnUIThread(() -> onCommand.run(cmd), 140);
        }
    }

    private static LinearLayout makeCommandRow(
        Context ctx, int iconRes, String cmd, String desc,
        int accent, int fgColor, int subColor, int chevronColor,
        Typeface tfSemi, Typeface tfReg, Runnable onClick
    ) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(16), dp(10), dp(14), dp(10));
        row.setBackground(Theme.getSelectorDrawable(false));

        final ImageView ic = new ImageView(ctx);
        ic.setImageResource(iconRes);
        ic.setColorFilter(new PorterDuffColorFilter(accent, PorterDuff.Mode.SRC_IN));
        ic.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(ic, LayoutHelper.createLinear(24, 24, 0, 0, 14, 0));

        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView cmdTv = new TextView(ctx);
        cmdTv.setText(cmd);
        cmdTv.setTextColor(fgColor);
        IosFonts.textViewSetTextSize(cmdTv, TypedValue.COMPLEX_UNIT_DIP, 16f);
        IosFonts.textViewSetTypeface(cmdTv, tfSemi);
        final TextView descTv = new TextView(ctx);
        descTv.setText(desc);
        descTv.setTextColor(subColor);
        IosFonts.textViewSetTextSize(descTv, TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        IosFonts.textViewSetTypeface(descTv, tfReg);
        col.addView(cmdTv);
        col.addView(descTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
        row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

        final ImageView chevron = new ImageView(ctx);
        chevron.setImageResource(R.drawable.ios_wallet_chevron);
        chevron.setColorFilter(new PorterDuffColorFilter(chevronColor, PorterDuff.Mode.SRC_IN));
        chevron.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(chevron, LayoutHelper.createLinear(8, 16));

        row.setOnClickListener(v -> onClick.run());
        return row;
    }
}
