package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProviderBuilder;
import org.telegram.ui.ios.IosActivityIndicatorDrawable;
import org.telegram.ui.ios.IosCircleButtonDrawable;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosGlass;
import org.telegram.ui.ios.IosLiquidPillDrawable;
import org.telegram.ui.ios.IosMotion;
import org.telegram.ui.ios.IosShapes;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.utils.glass.GlassCaptureSourceCanvas;
import org.telegram.utils.glass.source.GlassSourceColor;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Native iOS 26 Liquid Glass &amp; 3D Winter "Year in Review" (Wrapped v3) interactive story sheet.
 *
 * <p>Architecture:
 * <ul>
 *   <li>Full upfront collection behind an animated 5-stage loading screen with live EMA ETA
 *       ({@link IosgramWrappedCoordinator}), resumable if minimized.</li>
 *   <li>Instant offline opening once the target year is cached.</li>
 *   <li>Live GPU {@link BaseFragmentSimpleGlass} frosted glass cards respecting
 *       {@link IosgramMaterial} and {@link LiteMode}, layered over the 5-scene
 *       {@link IosgramWrappedWinterView}.</li>
 *   <li>Dynamic editorial slide deck (Cover + up to 16 semantic &amp; per-person cards + Quiz + Poster),
 *       1-tap photo replacement from cache, single-card regeneration, evidence inspection drawer,
 *       and async 9:16 / 4:5 PNG export via {@link IosgramWrappedCardRenderer}.</li>
 * </ul>
 */
public class IosgramWrappedSheet extends BottomSheet {

    private static final String KEY_FORCE_SHOW = "iosgram_wrapped_force_show";
    private static final String KEY_DARK_OVERRIDE = "iosgram_wrapped_dark_mode";

    private static final String SLIDE_COVER = "__cover__";
    private static final String SLIDE_QUIZ = "__quiz__";
    private static final String SLIDE_POSTER = "__poster__";

    // ---- Preserved Public API -----------------------------------------------------------------

    public static boolean isForceShowEnabled() {
        return IosgramConfig.prefs().getBoolean(KEY_FORCE_SHOW, false);
    }

    public static void setForceShowEnabled(boolean enabled) {
        IosgramConfig.prefs().edit().putBoolean(KEY_FORCE_SHOW, enabled).apply();
    }

    /** Always visible in Settings &amp; Stats (before Dec 15 defaults to previous year). */
    public static boolean isWrappedSeason() {
        return true;
    }

    /** Before Dec 15 returns {@code currentYear - 1}; on/after Dec 15 returns {@code currentYear}. */
    public static int defaultWrappedYear() {
        final Calendar cal = Calendar.getInstance();
        return IosgramWrappedCore.SeasonClock.defaultWrappedYear(
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
    }

    public static String dateRangeLabel(int year) {
        if (year <= 0) return t("Всё время", "All time");
        final Calendar now = Calendar.getInstance();
        final boolean ru = IosgramConfig.isRussian();
        if (year == now.get(Calendar.YEAR)) {
            final int d = now.get(Calendar.DAY_OF_MONTH);
            final String m = IosgramWrappedCore.SummaryBuilder.monthName(now.get(Calendar.MONTH), ru);
            return (ru ? "1 янв – " : "Jan 1 – ") + d + " " + m + " " + year;
        }
        return (ru ? "1 янв – 31 дек " : "Jan 1 – Dec 31 ") + year;
    }

    /** Optional on-demand Day / Week / Month viewer (invoked from Settings). */
    public static void showPeriodRecap(Context context, int account, int initialMode) {
        IosgramWrappedPeriodSheet.show(context, account, initialMode);
    }

    /** Dedicated explicit delete confirmation dialog (cache-clear never deletes Wrapped DB). */
    public static void showDeleteDialog(Context context, int account, Runnable onDeleted) {
        if (context == null) return;
        final IosgramWrappedStore st = IosgramWrappedStore.getInstance(account);
        final List<Integer> years = st.getAvailableYears();
        final long bytes = st.getStorageSizeBytes();
        final String sizeStr = AndroidUtilities.formatFileSize(bytes);

        final List<String> labels = new ArrayList<>();
        final List<Integer> actions = new ArrayList<>();
        for (int y : years) {
            labels.add(t("Стереть только ", "Delete only ") + y);
            actions.add(y);
        }
        labels.add(t("Стереть всю статистику (", "Delete all stats (") + sizeStr + ")");
        actions.add(-1);

        final AlertDialog.Builder b = new AlertDialog.Builder(context);
        b.setTitle(t("Стереть статистику итогов года", "Erase Year in Review Data"));
        b.setItems(labels.toArray(new CharSequence[0]), (d, which) -> {
            final int act = actions.get(which);
            final AlertDialog.Builder c = new AlertDialog.Builder(context);
            c.setTitle(t("Подтвердите удаление", "Confirm Erasure"));
            c.setMessage(act > 0
                ? t("Удалить собранные данные, ИИ-итоги и картинки за " + act + " год? Обычная очистка кэша Telegram их не затрагивает — восстановить можно только повторным сбором.",
                    "Delete saved aggregates, AI recap, and cached visuals for " + act + "? Regular Telegram cache clearing never removes them.")
                : t("Удалить всю защищённую базу итогов года, месяца, недели и дня (" + sizeStr + ")? Восстановить можно будет только повторной синхронизацией.",
                    "Delete the entire protected database of Year, Month, Week, and Day summaries (" + sizeStr + ")?"));
            c.setNegativeButton(t("Отмена", "Cancel"), null);
            c.setPositiveButton(t("Стереть", "Erase"), (d2, w2) -> {
                Utilities.globalQueue.postRunnable(() -> {
                    IosgramWrappedCoordinator.getInstance(account).cancel();
                    if (act > 0) st.deleteYear(act); else st.deleteAll();
                    AndroidUtilities.runOnUIThread(() -> {
                        Toast.makeText(context, t("Статистика итогов удалена", "Wrapped statistics erased"), Toast.LENGTH_SHORT).show();
                        if (onDeleted != null) onDeleted.run();
                    });
                });
            });
            final AlertDialog dlg = c.create();
            dlg.show();
            final View pos = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
            if (pos instanceof TextView) ((TextView) pos).setTextColor(0xFFFF453A);
        });
        b.setNegativeButton(t("Отмена", "Cancel"), null);
        b.show();
    }

    // ---- Preserved Public Data Models ---------------------------------------------------------

    public static final class StickerStat {
        public final long docId;
        public final TLRPC.Document document;
        public final String altEmoji;
        public int count;

        public StickerStat(long docId, TLRPC.Document document, String altEmoji, int count) {
            this.docId = docId;
            this.document = document;
            this.altEmoji = altEmoji;
            this.count = count;
        }
    }

    public static final class PeerStat {
        public final long dialogId;
        public final String title;
        public final int count;
        public final int sentCount;

        public PeerStat(long dialogId, String title, int count) {
            this(dialogId, title, count, 0);
        }

        public PeerStat(long dialogId, String title, int count, int sentCount) {
            this.dialogId = dialogId;
            this.title = title;
            this.count = count;
            this.sentCount = sentCount;
        }
    }

    public static final class WrappedData {
        public int year;
        public String rangeText;
        public int totalMessages;
        public int sentByMe;
        public int received;
        public int totalDialogs;
        public int serverDialogsScanned;
        public int serverDialogsTotal;
        public boolean fromServer;
        public boolean partialServer;
        public long charsWritten;
        public long wordsWritten;
        public int questionsCount;
        public int exclamationsCount;
        public int voiceCount;
        public int roundCount;
        public int voiceRoundMinutes;
        public int stickersCount;
        public int photosCount;
        public int videosCount;
        public int photosVideosCount;
        public int gifsCount;
        public int filesCount;
        public int linksCount;
        public int activeDays;
        public int longestStreak;
        public int currentStreak;
        public int busiestDayCount;
        public int busiestDayTs;
        public int peakHour;
        public int peakMonth;
        public int peakWeekday;
        public int nightMessages;
        public int morningMessages;
        public int afternoonMessages;
        public int eveningMessages;
        public int weekdayMessages;
        public int weekendMessages;
        public final int[] byHour = new int[24];
        public final int[] byMonth = new int[12];
        public final int[] byWeekday = new int[7];
        public List<PeerStat> topPeople = new ArrayList<>();
        public List<PeerStat> topGroups = new ArrayList<>();
        public List<PeerStat> topChannels = new ArrayList<>();
        public List<Map.Entry<String, Integer>> topEmoji = new ArrayList<>();
        public List<StickerStat> topStickers = new ArrayList<>();
        public List<Map.Entry<String, Integer>> topWords = new ArrayList<>();
    }

    // ---- Dual Light / Dark iOS 26 Frosted Winter Palette (Strict 8-digit ARGB) ----------------

    private static final class Palette {
        final boolean dark;
        final int rootBg;
        final int frostedTint;
        final int cardFallbackBg;
        final int cardSpecularRim;
        final int pillTint;
        final int textPrimary;
        final int textSecondary;
        final int textMuted;
        final int accentGold;
        final int accentPine;
        final int accentIce;
        final int accentCoral;
        final int divider;
        final int barTrack;
        final int primaryCtaBg;
        final int primaryCtaText;

        Palette(boolean dark) {
            this.dark = dark;
            if (dark) {
                rootBg = 0xFF08111E;
                frostedTint = 0x56161E2B;
                cardFallbackBg = 0xB8141C28;
                cardSpecularRim = 0x33FFFFFF;
                pillTint = 0x26FFFFFF;
                textPrimary = 0xFFF8FAFC;
                textSecondary = 0xFFD4E0EC;
                textMuted = 0xFF98ADC0;
                accentGold = 0xFFF3CA7E;
                accentPine = 0xFF5AD4AC;
                accentIce = 0xFF82C6FF;
                accentCoral = 0xFFF58D7E;
                divider = 0x22FFFFFF;
                barTrack = 0x26FFFFFF;
                primaryCtaBg = 0xFFF3CA7E;
                primaryCtaText = 0xFF101A24;
            } else {
                rootBg = 0xFFE8F1FB;
                frostedTint = 0x7AFFFFFF;
                cardFallbackBg = 0xD9FFFFFF;
                cardSpecularRim = 0x78FFFFFF;
                pillTint = 0x52FFFFFF;
                textPrimary = 0xFF0F1E2C;
                textSecondary = 0xFF3A5065;
                textMuted = 0xFF667C91;
                accentGold = 0xFFC4831D;
                accentPine = 0xFF1A8F6B;
                accentIce = 0xFF1D6FA5;
                accentCoral = 0xFFC75244;
                divider = 0x1A0F1E2C;
                barTrack = 0x1A0F1E2C;
                primaryCtaBg = 0xFF0F1E2C;
                primaryCtaText = 0xFFFFFFFF;
            }
        }
    }

    // ---- Instance State -----------------------------------------------------------------------

    private final int account;
    private final IosgramWrappedStore store;
    private final IosgramWrappedCoordinator coordinator;
    private int targetYear;
    private boolean darkTheme;
    private Palette pal;
    private boolean dismissed;
    private boolean anonymizeExport;
    private int touchSlop;

    private BaseFragmentSimpleGlass simpleGlass;
    private BlurredBackgroundDrawableViewFactory liveFrostedFactory;
    private BlurredBackgroundDrawableViewFactory liveLiquidFactory;

    private FrameLayout rootView;
    private IosgramWrappedWinterView winterBackdrop;
    private LinearLayout segBar;
    private ImageView topCloseBtn;
    private TextView topThemeBtn;
    private ImageView topMoreBtn;
    private TextView topBadgeBtn;
    private ScrollView stepScrollView;
    private LinearLayout stepCardHost;
    private LinearLayout bottomBar;

    // Loading view references
    private View loadingCard;
    private TextView loadHeadlineTv;
    private TextView loadDetailTv;
    private TextView loadPctTv;
    private TextView loadEtaTv;
    private TextView loadMsgsTv;
    private TextView loadFloodTv;
    private View loadBarFill;
    private final TextView[] loadStepRows = new TextView[5];

    private IosgramWrappedCoordinator.PreparedYear prepared;
    private final List<String> slideIds = new ArrayList<>();
    private int slideIndex;
    private IosgramWrappedEngine.QuizSession quizSession;

    private final IosgramWrappedCoordinator.Listener coordListener = new IosgramWrappedCoordinator.Listener() {
        @Override
        public void onProgress(IosgramWrappedCoordinator.ProgressState state) {
            if (dismissed || state == null || state.year != targetYear) return;
            if (state.running) {
                if (loadingCard == null) renderLoadingScreen();
                updateLoadingProgress(state);
            }
        }

        @Override
        public void onReady(IosgramWrappedCoordinator.PreparedYear p) {
            if (dismissed || p == null || p.year != targetYear) return;
            applyPreparedYear(p);
        }

        @Override
        public void onError(int year, String message) {
            if (dismissed || year != targetYear) return;
            renderErrorState(message);
        }
    };

    private final NotificationCenter.NotificationCenterDelegate emojiDelegate = (id, acc, args) -> {
        if (!dismissed && stepCardHost != null) stepCardHost.invalidate();
    };

    public IosgramWrappedSheet(Context context, int account) {
        this(context, account, defaultWrappedYear());
    }

    public IosgramWrappedSheet(Context context, int account, int initialYear) {
        super(context, false);
        this.account = account;
        this.store = IosgramWrappedStore.getInstance(account);
        this.coordinator = IosgramWrappedCoordinator.getInstance(account);
        this.targetYear = initialYear > 2012 ? initialYear : defaultWrappedYear();
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        final int savedPref = IosgramConfig.prefs().getInt(KEY_DARK_OVERRIDE, -1);
        this.darkTheme = savedPref == 1 || (savedPref == -1 && Theme.isCurrentThemeDark());
        this.pal = new Palette(darkTheme);

        setApplyTopPadding(false);
        setApplyBottomPadding(false);
        setCanDismissWithSwipe(false);
        fixNavigationBar(pal.rootBg);

        initGlassEngine();
        buildRootUi(context);
        setCustomView(rootView);
        attachGlassToRoot();

        NotificationCenter.getGlobalInstance().addObserver(emojiDelegate, NotificationCenter.emojiLoaded);
        coordinator.addListener(coordListener);
        openYear(targetYear, false);
    }

    private void initGlassEngine() {
        final boolean allowBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            && !IosgramMaterial.isSolid()
            && LiteMode.isEnabledSetting(LiteMode.FLAG_CHAT_BLUR);
        if (!allowBlur) return;
        try {
            this.simpleGlass = new BaseFragmentSimpleGlass(this.glassEngine, () -> pal != null ? pal.rootBg : 0xFF08111E);
            if (this.simpleGlass.getCaptureSourceCanvas() != null) {
                final GlassCaptureSourceCanvas cap = this.simpleGlass.getCaptureSourceCanvas();
                final GlassSourceColor fallbackColor = new GlassSourceColor();
                fallbackColor.setColor(pal.rootBg);

                final GlassSourceRenderNode frostedNode = new GlassSourceRenderNode(fallbackColor);
                frostedNode.setUnderSource(fallbackColor);
                frostedNode.setGlassCaptureSourceCanvas(cap, GlassCaptureSourceCanvas.SourceIndex.FROSTED_GLASS);
                this.liveFrostedFactory = new BlurredBackgroundDrawableViewFactory(frostedNode);
                this.liveFrostedFactory.setGlassEngine(this.glassEngine);

                final GlassSourceRenderNode liquidNode = new GlassSourceRenderNode(fallbackColor);
                liquidNode.setUnderSource(fallbackColor);
                liquidNode.setGlassCaptureSourceCanvas(cap, GlassCaptureSourceCanvas.SourceIndex.GLASS);
                this.liveLiquidFactory = new BlurredBackgroundDrawableViewFactory(liquidNode, frostedNode, frostedNode);
                this.liveLiquidFactory.setGlassEngine(this.glassEngine);
                this.liveLiquidFactory.setLiquidGlassEffectAllowed(IosgramMaterial.isGlass());
            }
        } catch (Throwable ignore) {
            this.simpleGlass = null;
            this.liveFrostedFactory = null;
            this.liveLiquidFactory = null;
        }
    }

    private void attachGlassToRoot() {
        if (this.simpleGlass == null) return;
        try {
            this.glassEngine.setRoot(rootView);
            this.simpleGlass.setViews(rootView, null, resourcesProvider);
            this.simpleGlass.setCapture((canvas, position) -> {
                if (winterBackdrop != null && winterBackdrop.getVisibility() == View.VISIBLE) {
                    winterBackdrop.draw(canvas);
                }
            });
            winterBackdrop.setOnFrameRenderedListener(() -> {
                if (!dismissed && glassEngine != null) glassEngine.invalidate();
            });
            stepScrollView.getViewTreeObserver().addOnScrollChangedListener(() -> {
                if (!dismissed && glassEngine != null) glassEngine.invalidateScroll();
            });
            this.glassEngine.invalidate();
        } catch (Throwable ignore) {}
    }

    private void buildRootUi(Context ctx) {
        final int screenH = Math.max(dp(580), AndroidUtilities.displaySize.y - AndroidUtilities.statusBarHeight);
        rootView = new SwipeHostLayout(ctx);
        rootView.setBackgroundColor(pal.rootBg);
        rootView.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, screenH));

        winterBackdrop = new IosgramWrappedWinterView(ctx);
        winterBackdrop.setDarkMode(darkTheme);
        rootView.addView(winterBackdrop, LayoutHelper.createFrame(-1, -1));

        final LinearLayout story = new LinearLayout(ctx);
        story.setOrientation(LinearLayout.VERTICAL);
        story.setPadding(0, dp(10), 0, dp(14));

        // Segmented story progress bar
        segBar = new LinearLayout(ctx);
        segBar.setOrientation(LinearLayout.HORIZONTAL);
        segBar.setPadding(dp(16), 0, dp(16), dp(8));
        story.addView(segBar, LayoutHelper.createLinear(-1, -2));

        // Top bar (Close | Badge + Year | Theme | More)
        final LinearLayout topBar = new LinearLayout(ctx);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(16), 0, dp(16), dp(8));

        topCloseBtn = makeCircularButton(ctx, IosCircleButtonDrawable.CLOSE, this::dismiss);
        topBar.addView(topCloseBtn, LayoutHelper.createLinear(40, 40));

        topBadgeBtn = new TextView(ctx);
        topBadgeBtn.setGravity(Gravity.CENTER);
        topBadgeBtn.setSingleLine(true);
        topBadgeBtn.setEllipsize(TextUtils.TruncateAt.END);
        topBadgeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        topBadgeBtn.setTypeface(IosFonts.semibold());
        topBadgeBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        topBadgeBtn.setOnClickListener(v -> showYearPickerDialog());
        final FrameLayout badgeWrap = new FrameLayout(ctx);
        badgeWrap.addView(topBadgeBtn, LayoutHelper.createFrame(-2, -2, Gravity.CENTER));
        topBar.addView(badgeWrap, LayoutHelper.createLinear(0, -2, 1f, 8, 0, 8, 0));

        topThemeBtn = new TextView(ctx);
        topThemeBtn.setGravity(Gravity.CENTER);
        topThemeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        topThemeBtn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            toggleTheme();
        });
        topBar.addView(topThemeBtn, LayoutHelper.createLinear(40, 40, 0, 0, 6, 0));

        topMoreBtn = makeCircularButton(ctx, IosCircleButtonDrawable.MORE, this::showMoreMenu);
        topBar.addView(topMoreBtn, LayoutHelper.createLinear(40, 40));
        story.addView(topBar, LayoutHelper.createLinear(-1, -2));

        // Scrollable card area
        stepScrollView = new ScrollView(ctx);
        stepScrollView.setVerticalScrollBarEnabled(false);
        stepScrollView.setFillViewport(true);
        stepScrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);

        stepCardHost = new LinearLayout(ctx);
        stepCardHost.setOrientation(LinearLayout.VERTICAL);
        stepCardHost.setPadding(dp(16), dp(6), dp(16), dp(18));
        stepScrollView.addView(stepCardHost, LayoutHelper.createScroll(-1, -2, Gravity.TOP));
        story.addView(stepScrollView, LayoutHelper.createLinear(-1, 0, 1f));

        // Bottom floating control bar
        bottomBar = new LinearLayout(ctx);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setPadding(dp(16), dp(6), dp(16), 0);
        story.addView(bottomBar, LayoutHelper.createLinear(-1, -2));

        rootView.addView(story, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, screenH));
        refreshChromeStyles();
    }

    private void refreshChromeStyles() {
        rootView.setBackgroundColor(pal.rootBg);
        fixNavigationBar(pal.rootBg);
        winterBackdrop.setDarkMode(darkTheme);
        topCloseBtn.setBackground(buildLiquidCapsuleDrawable(topCloseBtn, 20));
        topMoreBtn.setBackground(buildLiquidCapsuleDrawable(topMoreBtn, 20));
        topThemeBtn.setBackground(buildLiquidCapsuleDrawable(topThemeBtn, 20));
        topThemeBtn.setTextColor(pal.textPrimary);
        topThemeBtn.setText(darkTheme ? "☀" : "☾");
        topBadgeBtn.setBackground(buildLiquidCapsuleDrawable(topBadgeBtn, 18));
        topBadgeBtn.setTextColor(pal.textPrimary);
        topBadgeBtn.setText(t("Итоги ", "Wrapped ") + targetYear + " ▾");
    }

    private void toggleTheme() {
        darkTheme = !darkTheme;
        IosgramConfig.prefs().edit().putInt(KEY_DARK_OVERRIDE, darkTheme ? 1 : 0).apply();
        pal = new Palette(darkTheme);
        refreshChromeStyles();
        if (loadingCard != null) {
            renderLoadingScreen();
            final IosgramWrappedCoordinator.ProgressState st = coordinator.getLastProgress();
            if (st != null && st.year == targetYear) updateLoadingProgress(st);
        } else if (prepared != null) {
            renderCurrentSlide(false);
        }
    }

    // ---- Year Lifecycle & Upfront Pipeline ----------------------------------------------------

    private void openYear(int year, boolean forceRebuild) {
        this.targetYear = year;
        this.prepared = null;
        this.slideIds.clear();
        this.slideIndex = 0;
        this.quizSession = null;
        refreshChromeStyles();

        if (!forceRebuild) {
            final IosgramWrappedCoordinator.ProgressState live = coordinator.getLastProgress();
            if (coordinator.isRunning() && live != null && live.year == year) {
                renderLoadingScreen();
                updateLoadingProgress(live);
                return;
            }
            final IosgramWrappedCoordinator.PreparedYear mem = coordinator.getLastPrepared(year);
            if (mem != null) {
                applyPreparedYear(mem);
                return;
            }
            renderLoadingScreen();
            Utilities.globalQueue.postRunnable(() -> {
                final IosgramWrappedCoordinator.PreparedYear cached = coordinator.loadCachedOffline(year);
                AndroidUtilities.runOnUIThread(() -> {
                    if (dismissed || targetYear != year) return;
                    if (cached != null) {
                        applyPreparedYear(cached);
                    } else {
                        coordinator.startPrepare(year, false);
                    }
                });
            });
            return;
        }
        renderLoadingScreen();
        coordinator.startPrepare(year, true);
    }

    private void applyPreparedYear(IosgramWrappedCoordinator.PreparedYear p) {
        this.prepared = p;
        this.loadingCard = null;
        this.slideIds.clear();
        if (p.input.sentMessages < 5) {
            renderEmptyYearState();
            return;
        }
        slideIds.add(SLIDE_COVER);
        for (IosgramWrappedNarrative.CardNarrative c : p.narrative.cards) {
            slideIds.add(c.id);
        }
        if (p.stats != null && p.stats.sentMessages >= 25) {
            try {
                final IosgramWrappedEngine.SnapshotInput snap = p.stats.toEngineSnapshot(IosgramConfig.isRussian());
                final IosgramWrappedEngine.QuizSession qs = new IosgramWrappedEngine.QuizSession(snap, p.year * 9973L + p.stats.sentMessages);
                if (qs.size() > 0) {
                    this.quizSession = qs;
                    slideIds.add(SLIDE_QUIZ);
                }
            } catch (Throwable ignore) {}
        }
        slideIds.add(SLIDE_POSTER);
        this.slideIndex = 0;
        renderCurrentSlide(true);
    }

    // ---- Full Upfront Animated Loading Screen (with ETA) --------------------------------------

    private void renderLoadingScreen() {
        final Context ctx = getContext();
        segBar.removeAllViews();
        stepCardHost.removeAllViews();
        bottomBar.removeAllViews();
        winterBackdrop.setScene(IosgramWrappedWinterView.SCENE_HERO_FOREST, pal.accentIce);

        final LinearLayout card = makeGlassCard(ctx, 28, 22, 24);
        this.loadingCard = card;

        final LinearLayout headRow = new LinearLayout(ctx);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        final ImageView spin = new ImageView(ctx);
        final IosActivityIndicatorDrawable ind = new IosActivityIndicatorDrawable(dp(28));
        ind.setColor(pal.accentGold);
        spin.setImageDrawable(ind);
        headRow.addView(spin, LayoutHelper.createLinear(28, 28, 0, 0, 12, 0));

        loadHeadlineTv = makeTv(ctx, t("Готовим твои итоги " + targetYear, "Preparing your " + targetYear), 20, true, pal.textPrimary);
        loadHeadlineTv.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
        headRow.addView(loadHeadlineTv, LayoutHelper.createLinear(0, -2, 1f));
        card.addView(headRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));

        final TextView sub = makeTv(ctx, t(
            "Собираем все данные заранее, чтобы история открывалась целиком и мгновенно. Сырые тексты переписок никуда не отправляются.",
            "Collecting all required data upfront so your story opens complete and instant. Raw message histories never leave your device."),
            13, false, pal.textSecondary);
        sub.setLineSpacing(dp(2), 1f);
        card.addView(sub, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 16));

        // Progress bar + % + ETA
        final LinearLayout pctRow = new LinearLayout(ctx);
        pctRow.setOrientation(LinearLayout.HORIZONTAL);
        pctRow.setGravity(Gravity.CENTER_VERTICAL);
        loadPctTv = makeTv(ctx, "0%", 26, true, pal.accentGold);
        loadPctTv.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
        pctRow.addView(loadPctTv, LayoutHelper.createLinear(0, -2, 1f));
        loadEtaTv = makeTv(ctx, IosgramWrappedCore.SeasonClock.formatEta(-1L, IosgramConfig.isRussian()), 13, true, pal.textSecondary);
        pctRow.addView(loadEtaTv, LayoutHelper.createLinear(-2, -2));
        card.addView(pctRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));

        final FrameLayout barTrack = new FrameLayout(ctx);
        final GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(6));
        trackBg.setColor(pal.barTrack);
        barTrack.setBackground(trackBg);
        loadBarFill = new View(ctx);
        final GradientDrawable fillBg = new GradientDrawable();
        fillBg.setCornerRadius(dp(6));
        fillBg.setColor(pal.accentGold);
        loadBarFill.setBackground(fillBg);
        barTrack.addView(loadBarFill, new FrameLayout.LayoutParams(dp(8), dp(10)));
        card.addView(barTrack, LayoutHelper.createLinear(-1, 10, 0, 0, 0, 10));

        loadDetailTv = makeTv(ctx, t("Проверяем локальный кэш…", "Checking local cache…"), 13, false, pal.textMuted);
        loadDetailTv.setSingleLine(true);
        loadDetailTv.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(loadDetailTv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));

        loadMsgsTv = makeTv(ctx, "", 12, true, pal.textSecondary);
        card.addView(loadMsgsTv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));

        loadFloodTv = makeTv(ctx, "", 12, false, pal.accentCoral);
        loadFloodTv.setVisibility(View.GONE);
        card.addView(loadFloodTv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));

        // 5-stage checklist
        final View div = new View(ctx);
        div.setBackgroundColor(pal.divider);
        card.addView(div, LayoutHelper.createLinear(-1, 1, 0, 10, 0, 12));

        final String[] stepLabels = {
            t("Сообщения, каналы и стиль текста", "Messages, channels & writing style"),
            t("Звонки и созвоны в Telegram", "Telegram calls & duration"),
            t("Общие темы в главных диалогах", "Shared topics in top conversations"),
            t("Смысловой анализ и факты года", "Patterns, aesthetics & evidence"),
            t("Подбор живых визуалов и мудбордов", "Curating non-stock moodboards")
        };
        for (int i = 0; i < 5; i++) {
            final TextView rv = makeTv(ctx, "○   " + stepLabels[i], 14, false, pal.textMuted);
            rv.setTag(stepLabels[i]);
            loadStepRows[i] = rv;
            card.addView(rv, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 4));
        }

        // Buttons: Minimize & Settings
        final TextView setupBtn = makePillButton(ctx, t("Настроить ИИ и приватность (0 ₽)", "Configure Free AI & Privacy ($0)"), false, () ->
            new IosgramWrappedSetupSheet(ctx, account, null).show());
        card.addView(setupBtn, LayoutHelper.createLinear(-1, 44, 0, 18, 0, 0));

        final TextView minBtn = makePillButton(ctx, t("Свернуть (продолжит в фоне)", "Minimize (Continues in Background)"), true, this::dismiss);
        card.addView(minBtn, LayoutHelper.createLinear(-1, 46, 0, 10, 0, 0));

        stepCardHost.addView(card, LayoutHelper.createLinear(-1, -2, 0, 28, 0, 12));
    }

    private void updateLoadingProgress(IosgramWrappedCoordinator.ProgressState st) {
        if (loadingCard == null) return;
        final boolean ru = IosgramConfig.isRussian();
        loadHeadlineTv.setText(st.headline);
        loadPctTv.setText(st.percent + "%");
        loadEtaTv.setText(IosgramWrappedCore.SeasonClock.formatEta(st.etaSeconds, ru));
        if (!TextUtils.isEmpty(st.detail)) loadDetailTv.setText(st.detail);
        if (st.messagesCount > 0) {
            loadMsgsTv.setText(t("Обработано сообщений: ", "Messages processed: ") + fmt(st.messagesCount));
        }
        if (st.floodWaitSec > 0) {
            loadFloodTv.setVisibility(View.VISIBLE);
            loadFloodTv.setText(t("Telegram просит подождать " + st.floodWaitSec + " с — сбор продолжится автоматически",
                "Telegram rate-limit pause (" + st.floodWaitSec + "s) — resuming automatically"));
        } else {
            loadFloodTv.setVisibility(View.GONE);
        }
        final View parent = (View) loadBarFill.getParent();
        if (parent != null) {
            parent.post(() -> {
                final int pw = parent.getWidth();
                if (pw > 0) {
                    final ViewGroup.LayoutParams lp = loadBarFill.getLayoutParams();
                    lp.width = Math.max(dp(10), Math.round(pw * st.percent / 100f));
                    loadBarFill.setLayoutParams(lp);
                }
            });
        }
        for (int i = 0; i < 5; i++) {
            final TextView rv = loadStepRows[i];
            if (rv == null) continue;
            final String lbl = String.valueOf(rv.getTag());
            if (i < st.stage) {
                rv.setText("✓   " + lbl);
                rv.setTextColor(pal.accentPine);
                rv.setTypeface(IosFonts.semibold());
            } else if (i == st.stage) {
                rv.setText("◉   " + lbl);
                rv.setTextColor(pal.textPrimary);
                rv.setTypeface(IosFonts.semibold());
            } else {
                rv.setText("○   " + lbl);
                rv.setTextColor(pal.textMuted);
                rv.setTypeface(IosFonts.regular());
            }
        }
    }

    private void renderEmptyYearState() {
        final Context ctx = getContext();
        segBar.removeAllViews();
        stepCardHost.removeAllViews();
        bottomBar.removeAllViews();
        final LinearLayout card = makeGlassCard(ctx, 28, 22, 24);
        card.addView(makeTv(ctx, t("За " + targetYear + " год мало данных", "Not enough data for " + targetYear), 22, true, pal.textPrimary),
            LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        card.addView(makeTv(ctx, t(
            "Найдено меньше 5 сообщений — мы не придумываем статистику. Попробуйте выбрать другой год или запустить повторный сбор.",
            "Fewer than 5 messages found — we never fabricate stats. Try another year or run a fresh sync."),
            14, false, pal.textSecondary), LayoutHelper.createLinear(-1, -2, 0, 0, 0, 16));
        card.addView(makePillButton(ctx, t("Открыть " + (targetYear - 1) + " год", "Open " + (targetYear - 1)), true, () ->
            openYear(targetYear - 1, false)), LayoutHelper.createLinear(-1, 46, 0, 0, 0, 10));
        card.addView(makePillButton(ctx, t("Повторить сбор", "Retry Sync"), false, () ->
            openYear(targetYear, true)), LayoutHelper.createLinear(-1, 44));
        stepCardHost.addView(card, LayoutHelper.createLinear(-1, -2, 0, 36, 0, 0));
    }

    private void renderErrorState(String msg) {
        final Context ctx = getContext();
        loadingCard = null;
        stepCardHost.removeAllViews();
        final LinearLayout card = makeGlassCard(ctx, 28, 22, 24);
        card.addView(makeTv(ctx, t("Пауза при сборке", "Preparation interrupted"), 20, true, pal.textPrimary),
            LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        card.addView(makeTv(ctx, TextUtils.isEmpty(msg) ? t("Проверьте сеть и попробуйте снова.", "Check your connection and retry.") : msg,
            14, false, pal.textSecondary), LayoutHelper.createLinear(-1, -2, 0, 0, 0, 16));
        card.addView(makePillButton(ctx, t("Попробовать снова", "Try Again"), true, () -> openYear(targetYear, false)),
            LayoutHelper.createLinear(-1, 46));
        stepCardHost.addView(card, LayoutHelper.createLinear(-1, -2, 0, 36, 0, 0));
    }

    // ---- Story Rendering ----------------------------------------------------------------------

    private void renderCurrentSlide(boolean animate) {
        if (prepared == null || slideIds.isEmpty()) return;
        slideIndex = Math.max(0, Math.min(slideIds.size() - 1, slideIndex));
        final String sid = slideIds.get(slideIndex);
        final Context ctx = getContext();

        rebuildSegBar();
        stepCardHost.removeAllViews();
        stepScrollView.scrollTo(0, 0);
        topBadgeBtn.setText((slideIndex + 1) + " / " + slideIds.size() + "   " + targetYear + " ▾");

        if (SLIDE_COVER.equals(sid)) {
            winterBackdrop.setScene(IosgramWrappedWinterView.SCENE_HERO_FOREST, pal.accentGold);
            buildCoverSlide(ctx);
        } else if (SLIDE_QUIZ.equals(sid)) {
            winterBackdrop.setScene(IosgramWrappedWinterView.SCENE_LIGHT_FESTIVE, pal.accentIce);
            buildQuizSlide(ctx);
        } else if (SLIDE_POSTER.equals(sid)) {
            winterBackdrop.setScene(IosgramWrappedWinterView.SCENE_HERO_FOREST, pal.accentGold);
            buildPosterSlide(ctx);
        } else {
            final IosgramWrappedNarrative.CardNarrative card = prepared.narrative.findCard(sid);
            if (card != null) {
                final int accent = IosgramWrappedCore.ImageRanker.parseHexColor(card.accentHex, pal.accentIce);
                winterBackdrop.setScene(card.composition.scene, accent);
                buildSemanticCardSlide(ctx, card, accent);
            }
        }
        rebuildBottomBar(sid);

        if (animate) {
            stepCardHost.setAlpha(0f);
            stepCardHost.setTranslationY(dp(18));
            stepCardHost.animate().alpha(1f).translationY(0f)
                .setDuration(320).setInterpolator(IosMotion.SPRING_26).start();
        }
    }

    private void rebuildSegBar() {
        segBar.removeAllViews();
        final Context ctx = getContext();
        final int n = slideIds.size();
        for (int i = 0; i < n; i++) {
            final int idx = i;
            final View seg = new View(ctx);
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(2));
            bg.setColor(i <= slideIndex ? pal.textPrimary : pal.barTrack);
            seg.setBackground(bg);
            seg.setAlpha(i == slideIndex ? 1f : (i < slideIndex ? 0.65f : 0.45f));
            seg.setOnClickListener(v -> {
                if (idx != slideIndex) {
                    slideIndex = idx;
                    renderCurrentSlide(true);
                }
            });
            segBar.addView(seg, LayoutHelper.createLinear(0, 3, 1f, i == 0 ? 0 : 2, 4, i == n - 1 ? 0 : 2, 4));
        }
    }

    private void rebuildBottomBar(String sid) {
        bottomBar.removeAllViews();
        final Context ctx = getContext();
        if (SLIDE_COVER.equals(sid)) {
            bottomBar.addView(makePillButton(ctx, t("Начать историю", "Start Story"), true, () -> goSlide(1)),
                LayoutHelper.createLinear(-1, 48));
            return;
        }
        final TextView back = makePillButton(ctx, "←", false, () -> goSlide(-1));
        bottomBar.addView(back, LayoutHelper.createLinear(48, 46, 0, 0, 8, 0));

        if (!SLIDE_QUIZ.equals(sid) && !SLIDE_POSTER.equals(sid)) {
            final IosgramWrappedNarrative.CardNarrative card = prepared.narrative.findCard(sid);
            final int evCnt = card != null ? card.evidenceIds.size() : 0;
            bottomBar.addView(makePillButton(ctx, t("Факты (", "Facts (") + evCnt + ")", false, () -> {
                if (card != null) showEvidenceDialog(card);
            }), LayoutHelper.createLinear(0, 46, 1f, 0, 0, 8, 0));

            bottomBar.addView(makePillButton(ctx, t("Экспорт", "Share"), false, () -> {
                if (card != null) {
                    IosgramWrappedCardRenderer.exportCardAsync(ctx, prepared, card, darkTheme, false, anonymizeExport, true);
                }
            }), LayoutHelper.createLinear(0, 46, 0.85f, 0, 0, 8, 0));
        } else if (SLIDE_POSTER.equals(sid)) {
            bottomBar.addView(makePillButton(ctx, t("Сохранить PNG", "Save PNG"), false, () ->
                IosgramWrappedCardRenderer.exportCardAsync(ctx, prepared, null, darkTheme, false, anonymizeExport, false)),
                LayoutHelper.createLinear(0, 46, 1.2f, 0, 0, 8, 0));
        } else {
            bottomBar.addView(makePillButton(ctx, t("Пропустить", "Skip"), false, () -> {
                if (quizSession != null) quizSession.skip();
                goSlide(1);
            }), LayoutHelper.createLinear(0, 46, 1f, 0, 0, 8, 0));
        }

        final boolean isLast = slideIndex == slideIds.size() - 1;
        bottomBar.addView(makePillButton(ctx, isLast ? t("Готово", "Done") : t("Далее", "Next"), true, () -> {
            if (isLast) dismiss(); else goSlide(1);
        }), LayoutHelper.createLinear(0, 46, 1.05f));
    }

    private void goSlide(int delta) {
        final int next = slideIndex + delta;
        if (next < 0 || next >= slideIds.size()) return;
        slideIndex = next;
        rootView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        renderCurrentSlide(true);
    }

    // ---- Cover Slide --------------------------------------------------------------------------

    private void buildCoverSlide(Context ctx) {
        final LinearLayout hero = makeGlassCard(ctx, 28, 22, 26);
        final TextView ey = makeTv(ctx, ("iOSgram   " + dateRangeLabel(targetYear)).toUpperCase(Locale.ROOT), 11, true, pal.accentGold);
        ey.setLetterSpacing(0.08f);
        hero.addView(ey, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));

        final TextView yr = makeTv(ctx, String.valueOf(targetYear), 62, true, pal.textPrimary);
        yr.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.HEAVY, false));
        hero.addView(yr, LayoutHelper.createLinear(-1, -2, 0, -4, 0, 4));

        final String ct = !TextUtils.isEmpty(prepared.narrative.coverTitle)
            ? prepared.narrative.coverTitle : t("Твои итоги года", "Your Year in Review");
        final TextView title = makeTv(ctx, ct, 24, true, pal.textPrimary);
        title.setTypeface(IosFonts.get(IosFonts.Design.DISPLAY, IosFonts.Weight.BOLD, false));
        hero.addView(title, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));

        final TextView sub = makeTv(ctx, prepared.narrative.coverSubtitle, 15, false, pal.textSecondary);
        sub.setLineSpacing(dp(2), 1f);
        hero.addView(sub, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));

        if (!TextUtils.isEmpty(prepared.input.accountAgeLabel)) {
            final TextView age = makeTagChip(ctx, t("В Telegram с ", "On Telegram since ") + prepared.input.accountAgeLabel, pal.accentIce);
            hero.addView(age, LayoutHelper.createLinear(-2, -2, 0, 0, 0, 14));
        }

        final LinearLayout secRow = new LinearLayout(ctx);
        secRow.setOrientation(LinearLayout.HORIZONTAL);
        secRow.setBaselineAligned(false);
        addStackedKeyValue(ctx, secRow, t("Сообщений", "Messages"), shortCountLabel(prepared.input.sentMessages), pal.accentGold);
        addStackedKeyValue(ctx, secRow, t("Активных дн.", "Active days"), String.valueOf(prepared.input.activeDays), pal.accentPine);
        addStackedKeyValue(ctx, secRow, t("Индекс", "Index"), prepared.summary.activityIndex + "/100", pal.accentIce);
        hero.addView(secRow, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));

        stepCardHost.addView(hero, LayoutHelper.createLinear(-1, -2, 0, 12, 0, 12));

        // Optional local-mode hint inviting user to attach a free ($0) API key
        if (!IosgramWrappedSecrets.hasAnyLlmKey()) {
            final LinearLayout hint = makeGlassCard(ctx, 22, 16, 14);
            final TextView ht = makeTv(ctx, t(
                "Собрано локально. Хотите ещё более глубокий разбор и живые мудборды с Pinterest? Добавьте бесплатный ключ Gemini, Z.AI или SerpApi (0 ₽, без карты).",
                "Built locally. Want deeper editorial insights and Pinterest moodboards? Add a free Gemini, Z.AI, or SerpApi key ($0, no card)."),
                13, false, pal.textSecondary);
            ht.setLineSpacing(dp(2), 1f);
            hint.addView(ht, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
            hint.addView(makePillButton(ctx, t("Добавить бесплатный ключ", "Add Free API Key"), false, () ->
                new IosgramWrappedSetupSheet(ctx, account, () -> {
                    if (IosgramWrappedSecrets.hasAnyLlmKey()) openYear(targetYear, true);
                }).show()), LayoutHelper.createLinear(-2, 36));
            stepCardHost.addView(hint, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
        }
    }

    // ---- Semantic Card Slide (all 16 types + per-person cards) --------------------------------

    private void buildSemanticCardSlide(Context ctx, IosgramWrappedNarrative.CardNarrative card, int accent) {
        final LinearLayout box = makeGlassCard(ctx, 28, 20, 22);
        final boolean ru = IosgramConfig.isRussian();
        final String resolvedTitle = IosgramWrappedCore.replacePeerPlaceholders(card.title, prepared.summary, false);
        final String resolvedSub = IosgramWrappedCore.replacePeerPlaceholders(card.subtitle, prepared.summary, false);
        final String resolvedBody = IosgramWrappedCore.replacePeerPlaceholders(card.body, prepared.summary, false);

        // Header eyebrow + confidence badge
        final LinearLayout eyRow = new LinearLayout(ctx);
        eyRow.setOrientation(LinearLayout.HORIZONTAL);
        eyRow.setGravity(Gravity.CENTER_VERTICAL);
        final TextView ey = makeTv(ctx, card.eyebrow.toUpperCase(Locale.ROOT), 11, true, accent);
        ey.setLetterSpacing(0.08f);
        eyRow.addView(ey, LayoutHelper.createLinear(0, -2, 1f));
        if ("low".equals(card.confidence)) {
            eyRow.addView(makeTagChip(ctx, t("гипотеза", "soft signal"), pal.textMuted), LayoutHelper.createLinear(-2, -2));
        }
        box.addView(eyRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));

        // Person header with real Telegram avatar
        if (card.id.startsWith("person_")) {
            final String pid = card.id.substring("person_".length());
            final IosgramWrappedCore.PeerSummary ps = prepared.summary.peerById.get(pid);
            if (ps != null) {
                box.addView(buildPersonHeader(ctx, ps, resolvedTitle, resolvedSub, accent),
                    LayoutHelper.createLinear(-1, -2, 0, 4, 0, 14));
            }
        } else {
            final TextView tt = makeTv(ctx, resolvedTitle, 28, true, pal.textPrimary);
            tt.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
            tt.setText(Emoji.replaceEmoji(resolvedTitle, tt.getPaint().getFontMetricsInt(), false));
            box.addView(tt, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));

            if (!TextUtils.isEmpty(resolvedSub)) {
                final TextView st = makeTv(ctx, resolvedSub, 15, false, pal.textSecondary);
                st.setTypeface(IosFonts.medium());
                box.addView(st, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));
            }
        }

        // Specialized visuals per semantic card type
        if ("rhythm_chronotype".equals(card.id)) {
            final IosgramWrappedCardViews.RadialChronographView clock = new IosgramWrappedCardViews.RadialChronographView(ctx);
            clock.bind(prepared.input.byHour, prepared.input.peakHour, accent, darkTheme);
            box.addView(clock, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
            final IosgramWrappedCardViews.WeekdayBarsView bars = new IosgramWrappedCardViews.WeekdayBarsView(ctx);
            bars.bind(prepared.input.byWeekday, accent, darkTheme);
            box.addView(bars, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
            final LinearLayout secRow = new LinearLayout(ctx);
            secRow.setOrientation(LinearLayout.HORIZONTAL);
            secRow.setBaselineAligned(false);
            addStackedKeyValue(ctx, secRow, t("Серия", "Streak"), prepared.input.longestStreak + (ru ? " дн." : " d"), pal.accentGold);
            addStackedKeyValue(ctx, secRow, t("Индекс", "Index"), prepared.summary.activityIndex + "/100", accent);
            if (prepared.input.callsCount > 0) {
                addStackedKeyValue(ctx, secRow, t("Звонки", "Calls"), String.valueOf(prepared.input.callsCount), pal.accentPine);
            } else {
                addStackedKeyValue(ctx, secRow, t("Тишина", "Quiet"), prepared.input.zeroGapDays + (ru ? " дн." : " d"), pal.accentPine);
            }
            box.addView(secRow, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 12));
        } else if ("life_seasons".equals(card.id) || "interest_timeline".equals(card.id)) {
            final IosgramWrappedCardViews.MonthWaveView wave = new IosgramWrappedCardViews.MonthWaveView(ctx);
            wave.bind(prepared.input.byMonth, accent, darkTheme);
            box.addView(wave, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
        } else if ("internet_persona".equals(card.id)) {
            final IosgramWrappedCardViews.PersonaRadarView radar = new IosgramWrappedCardViews.PersonaRadarView(ctx);
            radar.bind(prepared.summary.personaAxes, accent, darkTheme);
            box.addView(radar, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
        } else if ("social_orbits".equals(card.id)) {
            final List<String> gs = new ArrayList<>();
            for (IosgramWrappedCore.CountItem g : prepared.input.topGroups) gs.add(g.label);
            final List<String> cs = new ArrayList<>();
            if (prepared.input.includeChannels) {
                for (IosgramWrappedCore.CountItem fc : prepared.input.favChannels) cs.add(fc.label);
            }
            final IosgramWrappedCardViews.SocialOrbitsView orb = new IosgramWrappedCardViews.SocialOrbitsView(ctx);
            orb.bind(gs, cs, accent, darkTheme);
            box.addView(orb, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
            if (!prepared.input.ownChannels.isEmpty()) {
                final IosgramWrappedCore.CountItem oc = prepared.input.ownChannels.get(0);
                box.addView(makeTagChip(ctx, t("Свой канал: ", "Own channel: ") + oc.label + " · " + oc.count, pal.accentGold),
                    LayoutHelper.createLinear(-2, -2, 0, 0, 0, 10));
            }
        } else if ("music_persona".equals(card.id)) {
            buildMusicCenterpiece(ctx, box, accent);
        } else if ("inner_language".equals(card.id)) {
            buildInnerLanguageCenterpiece(ctx, box, accent);
        }

        // Dynamic Moodboard (when imageCount > 0)
        if (card.composition.imageCount > 0) {
            final List<String> paths = prepared.cardImagePaths.get(card.id);
            final IosgramWrappedMoodboardView mb = new IosgramWrappedMoodboardView(ctx);
            mb.bind(card.composition.layout, card.composition.imageCount, paths, card.palette, accent, darkTheme);
            mb.setOnSlotTapListener(slot -> openReplacePhotoDialog(card, slot));
            box.addView(mb, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        }

        // Aesthetic candidate match bars
        if (!card.candidates.isEmpty()) {
            for (IosgramWrappedNarrative.CandidateScore cs : card.candidates) {
                box.addView(buildScoreBarRow(ctx, cs.label, cs.score, accent),
                    LayoutHelper.createLinear(-1, -2, 0, 4, 0, 4));
            }
        }

        // Palette dot strip
        if (!card.palette.isEmpty() && card.composition.imageCount > 0) {
            box.addView(buildPaletteStrip(ctx, card.palette), LayoutHelper.createLinear(-2, -2, 0, 2, 0, 10));
        }

        // Body editorial copy
        final TextView bodyTv = makeTv(ctx, resolvedBody, 15, false, pal.textSecondary);
        bodyTv.setLineSpacing(dp(3), 1f);
        bodyTv.setText(Emoji.replaceEmoji(resolvedBody, bodyTv.getPaint().getFontMetricsInt(), false));
        box.addView(bodyTv, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 12));

        // Takeaways (crisp dot + text, zero U+2022)
        for (String tk : card.takeaways) {
            final String rtk = IosgramWrappedCore.replacePeerPlaceholders(tk, prepared.summary, false);
            final LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.TOP);
            final View dot = new View(ctx);
            final GradientDrawable dg = new GradientDrawable();
            dg.setShape(GradientDrawable.OVAL);
            dg.setColor(accent);
            dot.setBackground(dg);
            row.addView(dot, LayoutHelper.createLinear(6, 6, 0, 7, 10, 0));
            final TextView tv = makeTv(ctx, rtk, 14, true, pal.textPrimary);
            tv.setText(Emoji.replaceEmoji(rtk, tv.getPaint().getFontMetricsInt(), false));
            row.addView(tv, LayoutHelper.createLinear(0, -2, 1f));
            box.addView(row, LayoutHelper.createLinear(-1, -2, 0, 3, 0, 3));
        }

        // Shared phrases chat bubbles on person cards
        if (card.id.startsWith("person_")) {
            final String pid = card.id.substring("person_".length());
            final IosgramWrappedCore.PeerSummary ps = prepared.summary.peerById.get(pid);
            if (ps != null && !ps.sharedPhrases.isEmpty()) {
                box.addView(makeTv(ctx, t("Частые общие фразы", "Shared recurring phrases"), 12, true, pal.textMuted),
                    LayoutHelper.createLinear(-1, -2, 0, 12, 0, 6));
                box.addView(buildBubbleWrap(ctx, ps.sharedPhrases, accent), LayoutHelper.createLinear(-1, -2));
            }
        }

        // Mood tags row
        if (!card.moodTags.isEmpty()) {
            box.addView(buildChipStrip(ctx, card.moodTags, accent), LayoutHelper.createLinear(-1, -2, 0, 12, 0, 0));
        }

        if (card.composition.imageCount > 0) {
            final List<IosgramWrappedCore.ImageCandidate> cands = prepared.cardCandidates.get(card.id);
            if (cands != null && !cands.isEmpty()) {
                final TextView tip = makeTv(ctx, t("Нажмите на любое фото, чтобы заменить", "Tap any photo to swap it"), 11, false, pal.textMuted);
                box.addView(tip, LayoutHelper.createLinear(-1, -2, 0, 10, 0, 0));
            }
        }

        stepCardHost.addView(box, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
    }

    private View buildPersonHeader(Context ctx, IosgramWrappedCore.PeerSummary ps, String title, String sub, int accent) {
        final LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);

        final LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        final BackupImageView av = new BackupImageView(ctx);
        av.setRoundRadius(dp(30));
        final AvatarDrawable ad = new AvatarDrawable();
        final TLRPC.User user = MessagesController.getInstance(account).getUser(ps.dialogId);
        if (user != null) {
            ad.setInfo(account, user);
            av.setForUserOrChat(user, ad);
        } else {
            ad.setInfo(ps.dialogId, title, null);
            av.setImageDrawable(ad);
        }
        top.addView(av, LayoutHelper.createLinear(60, 60, 0, 0, 14, 0));

        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView nm = makeTv(ctx, title, 24, true, pal.textPrimary);
        nm.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
        col.addView(nm, LayoutHelper.createLinear(-1, -2));
        col.addView(makeTv(ctx, sub, 13, false, pal.textSecondary), LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
        if ("outgoing_only".equals(ps.scope)) {
            col.addView(makeTagChip(ctx, t("только исходящие", "outgoing only"), pal.textMuted),
                LayoutHelper.createLinear(-2, -2, 0, 4, 0, 0));
        }
        top.addView(col, LayoutHelper.createLinear(0, -2, 1f));
        wrap.addView(top, LayoutHelper.createLinear(-1, -2));

        // Reciprocity bar when both directions observed
        if (ps.sent > 0 && ps.recv > 0) {
            final int total = ps.sent + ps.recv;
            final int myPct = Math.round(ps.sent * 100f / total);
            final LinearLayout bar = new LinearLayout(ctx);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            final View left = new View(ctx);
            final GradientDrawable lg = new GradientDrawable();
            lg.setCornerRadii(new float[]{dp(4), dp(4), 0, 0, 0, 0, dp(4), dp(4)});
            lg.setColor(accent);
            left.setBackground(lg);
            final View right = new View(ctx);
            final GradientDrawable rg = new GradientDrawable();
            rg.setCornerRadii(new float[]{0, 0, dp(4), dp(4), dp(4), dp(4), 0, 0});
            rg.setColor(pal.barTrack);
            right.setBackground(rg);
            bar.addView(left, LayoutHelper.createLinear(0, 8, Math.max(10, myPct)));
            bar.addView(right, LayoutHelper.createLinear(0, 8, Math.max(10, 100 - myPct)));
            wrap.addView(bar, LayoutHelper.createLinear(-1, 8, 0, 12, 0, 4));
            wrap.addView(makeTv(ctx, t("Ты: ", "You: ") + myPct + "%   ·   " + t("В ответ: ", "Reply: ") + (100 - myPct) + "%",
                11, false, pal.textMuted), LayoutHelper.createLinear(-1, -2));
        }
        return wrap;
    }

    private void buildMusicCenterpiece(Context ctx, LinearLayout box, int accent) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final IosgramWrappedCardViews.VinylDiscView vinyl = new IosgramWrappedCardViews.VinylDiscView(ctx);
        vinyl.bind(accent, darkTheme);
        row.addView(vinyl, LayoutHelper.createLinear(92, 92, 0, 0, 14, 0));

        final LinearLayout artistsCol = new LinearLayout(ctx);
        artistsCol.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < Math.min(3, prepared.input.topArtists.size()); i++) {
            final IosgramWrappedCore.CountItem a = prepared.input.topArtists.get(i);
            final LinearLayout ar = new LinearLayout(ctx);
            ar.setOrientation(LinearLayout.HORIZONTAL);
            ar.setGravity(Gravity.CENTER_VERTICAL);
            final View av = IosgramWrappedArtLoader.makeArtistAvatar(ctx, account, a.label, 34, accent);
            ar.addView(av, LayoutHelper.createLinear(34, 34, 0, 0, 10, 0));
            ar.addView(makeTv(ctx, a.label, 14, true, pal.textPrimary), LayoutHelper.createLinear(0, -2, 1f));
            artistsCol.addView(ar, LayoutHelper.createLinear(-1, -2, 0, 3, 0, 3));
        }
        row.addView(artistsCol, LayoutHelper.createLinear(0, -2, 1f));
        box.addView(row, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 12));

        // Top tracks with real L0 covers
        if (prepared.stats != null && prepared.stats.musicSummary != null) {
            final List<IosgramWrappedMusic.TrackRank> tracks = prepared.stats.musicSummary.topTracks;
            for (int i = 0; i < Math.min(3, tracks.size()); i++) {
                final IosgramWrappedMusic.TrackRank tr = tracks.get(i);
                final LinearLayout tRow = new LinearLayout(ctx);
                tRow.setOrientation(LinearLayout.HORIZONTAL);
                tRow.setGravity(Gravity.CENTER_VERTICAL);
                final View cov = IosgramWrappedArtLoader.makeTrackCover(ctx, account, tr.artist, tr.title, 42, 10f);
                tRow.addView(cov, LayoutHelper.createLinear(42, 42, 0, 0, 10, 0));
                final LinearLayout tc = new LinearLayout(ctx);
                tc.setOrientation(LinearLayout.VERTICAL);
                tc.addView(makeTv(ctx, tr.title, 14, true, pal.textPrimary), LayoutHelper.createLinear(-1, -2));
                tc.addView(makeTv(ctx, tr.artistOrSource(IosgramConfig.isRussian()), 12, false, pal.textMuted), LayoutHelper.createLinear(-1, -2));
                tRow.addView(tc, LayoutHelper.createLinear(0, -2, 1f));
                box.addView(tRow, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 4));
            }
        }
    }

    private void buildInnerLanguageCenterpiece(Context ctx, LinearLayout box, int accent) {
        // Top sticker + emoji medallions
        final LinearLayout strip = new LinearLayout(ctx);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        if (prepared.stats != null && !prepared.stats.topStickers.isEmpty()) {
            final StickerStat st = prepared.stats.topStickers.get(0);
            if (st.document != null) {
                final BackupImageView siv = new BackupImageView(ctx);
                siv.setImage(ImageLocation.getForDocument(st.document), "72_72", (Drawable) null, 0, "wrapped");
                strip.addView(siv, LayoutHelper.createLinear(58, 58, 0, 0, 12, 0));
            }
        }
        for (int i = 0; i < Math.min(4, prepared.input.topEmoji.size()); i++) {
            final IosgramWrappedCore.CountItem em = prepared.input.topEmoji.get(i);
            strip.addView(makeEmojiMedallion(ctx, em.label, em.count), LayoutHelper.createLinear(52, 56, 0, 0, 8, 0));
        }
        if (strip.getChildCount() > 0) {
            box.addView(strip, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 12));
        }

        final int denom = Math.max(1, prepared.input.sentMessages);
        box.addView(buildScoreBarRow(ctx, t("Со строчной буквы", "Lowercase starts"), IosgramWrappedCore.SummaryBuilder.pct(prepared.input.lowercaseMsgs, denom), accent),
            LayoutHelper.createLinear(-1, -2, 0, 2, 0, 2));
        box.addView(buildScoreBarRow(ctx, t("Короткие (≤14 симв.)", "Short lines (≤14 chars)"), IosgramWrappedCore.SummaryBuilder.pct(prepared.input.shortMsgs, denom), pal.accentPine),
            LayoutHelper.createLinear(-1, -2, 0, 2, 0, 2));
        box.addView(buildScoreBarRow(ctx, t("Сериями подряд", "Rapid bursts"), IosgramWrappedCore.SummaryBuilder.pct(prepared.input.burstMsgs, denom), pal.accentGold),
            LayoutHelper.createLinear(-1, -2, 0, 2, 0, 8));

        if (prepared.input.includePhrases && !prepared.input.topPhrases.isEmpty()) {
            final List<String> ph = new ArrayList<>();
            for (int i = 0; i < Math.min(6, prepared.input.topPhrases.size()); i++) {
                ph.add(prepared.input.topPhrases.get(i).label);
            }
            box.addView(buildBubbleWrap(ctx, ph, accent), LayoutHelper.createLinear(-1, -2, 0, 4, 0, 8));
        }
    }

    // ---- Quiz Slide (reuses IosgramWrappedEngine.QuizSession, fixed CTA) ----------------------

    private void buildQuizSlide(Context ctx) {
        if (quizSession == null) { goSlide(1); return; }
        final LinearLayout box = makeGlassCard(ctx, 28, 20, 22);
        box.addView(makeTv(ctx, t("ВИКТОРИНА ГОДА", "YEAR QUIZ"), 11, true, pal.accentGold),
            LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));

        if (quizSession.isFinished()) {
            box.addView(makeTv(ctx, t("Результат: ", "Score: ") + quizSession.getTotalSolvedCount() + " / " + quizSession.size()
                + " (" + quizSession.getSolvedPercent() + "%)", 26, true, pal.textPrimary),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
            box.addView(makeTv(ctx, t("Отлично сыграно! Впереди — твой финальный постер за " + targetYear + " год.",
                "Nice run! Your final " + targetYear + " poster is waiting next."), 15, false, pal.textSecondary),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 16));
            box.addView(makePillButton(ctx, t("Смотреть постер", "View Poster"), true, () -> goSlide(1)),
                LayoutHelper.createLinear(-1, 46));
            stepCardHost.addView(box, LayoutHelper.createLinear(-1, -2));
            return;
        }

        final int qIdx = quizSession.getCurrentIndex();
        final IosgramWrappedEngine.QuizItem q = quizSession.getCurrentQuestion();
        if (q == null) { goSlide(1); return; }

        box.addView(makeTv(ctx, (qIdx + 1) + " / " + quizSession.size() + "   ·   " + q.categoryBadge, 12, true, pal.textMuted),
            LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));

        final TextView prompt = makeTv(ctx, q.prompt, 20, true, pal.textPrimary);
        prompt.setText(Emoji.replaceEmoji(q.prompt, prompt.getPaint().getFontMetricsInt(), false));
        box.addView(prompt, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));

        final boolean resolved = quizSession.isQuestionResolved(qIdx);
        for (int i = 0; i < q.options.length; i++) {
            final int optIdx = i;
            final boolean triedWrong = quizSession.isOptionTriedWrong(qIdx, i);
            final boolean isCorrect = resolved && i == q.correctIndex;
            final TextView opt = new TextView(ctx);
            opt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            opt.setTypeface(IosFonts.medium());
            opt.setPadding(dp(16), dp(13), dp(16), dp(13));
            opt.setTextColor(pal.textPrimary);
            opt.setText(Emoji.replaceEmoji(q.options[i], opt.getPaint().getFontMetricsInt(), false));
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(16));
            bg.setColor(isCorrect ? 0x445AD4AC : (triedWrong ? 0x38F58D7E : pal.pillTint));
            bg.setStroke(dp(1), isCorrect ? pal.accentPine : (triedWrong ? pal.accentCoral : pal.cardSpecularRim));
            opt.setBackground(bg);
            opt.setEnabled(!resolved && !triedWrong);
            opt.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                quizSession.submitAnswer(optIdx);
                renderCurrentSlide(false);
            });
            box.addView(opt, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 4));
        }

        if (resolved) {
            final TextView exp = makeTv(ctx, q.explanation, 13, false, pal.textSecondary);
            exp.setText(Emoji.replaceEmoji(q.explanation, exp.getPaint().getFontMetricsInt(), false));
            box.addView(exp, LayoutHelper.createLinear(-1, -2, 0, 12, 0, 12));
            box.addView(makePillButton(ctx, qIdx + 1 >= quizSession.size()
                ? t("Показать результат", "See Score") : t("Следующий вопрос", "Next Question"), true, () -> {
                quizSession.advanceToNext();
                renderCurrentSlide(true);
            }), LayoutHelper.createLinear(-1, 44));
        } else if (quizSession.getOutcome(qIdx) == IosgramWrappedEngine.AttemptOutcome.RETRY_AVAILABLE) {
            box.addView(makeTv(ctx, t("Почти! Есть ещё одна попытка.", "Close! One more try."), 13, true, pal.accentGold),
                LayoutHelper.createLinear(-1, -2, 0, 10, 0, 0));
        }

        stepCardHost.addView(box, LayoutHelper.createLinear(-1, -2));
    }

    // ---- Final Poster Slide -------------------------------------------------------------------

    private void buildPosterSlide(Context ctx) {
        final LinearLayout box = makeGlassCard(ctx, 28, 22, 24);
        final IosgramWrappedNarrative.CardNarrative aes = prepared.narrative.findCard("aesthetic_core");
        final int accent = aes != null ? IosgramWrappedCore.ImageRanker.parseHexColor(aes.accentHex, pal.accentGold) : pal.accentGold;

        box.addView(makeTv(ctx, ("iOSgram   " + t("ДОСЬЕ ГОДА", "YEAR DOSSIER")).toUpperCase(Locale.ROOT), 11, true, accent),
            LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));
        final TextView yr = makeTv(ctx, String.valueOf(targetYear), 54, true, pal.textPrimary);
        yr.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.HEAVY, false));
        box.addView(yr, LayoutHelper.createLinear(-1, -2, 0, -4, 0, 4));

        if (!TextUtils.isEmpty(prepared.narrative.posterQuote)) {
            box.addView(makeTv(ctx, prepared.narrative.posterQuote, 16, true, accent),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
        }

        // Gather up to 3 hero visuals across cards
        final List<String> heroImgs = new ArrayList<>();
        for (String cid : new String[]{"aesthetic_core", "decade", "culture_shelf", "life_seasons"}) {
            final List<String> ips = prepared.cardImagePaths.get(cid);
            if (ips == null) continue;
            for (String ip : ips) {
                if (!TextUtils.isEmpty(ip)) heroImgs.add(ip);
                if (heroImgs.size() >= 3) break;
            }
            if (heroImgs.size() >= 3) break;
        }
        if (!heroImgs.isEmpty()) {
            final IosgramWrappedMoodboardView mb = new IosgramWrappedMoodboardView(ctx);
            mb.bind("HERO_STRIP", heroImgs.size(), heroImgs, aes != null ? aes.palette : null, accent, darkTheme);
            box.addView(mb, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));
        }

        final LinearLayout secRow = new LinearLayout(ctx);
        secRow.setOrientation(LinearLayout.HORIZONTAL);
        secRow.setBaselineAligned(false);
        addStackedKeyValue(ctx, secRow, t("Сообщений", "Messages"), shortCountLabel(prepared.input.sentMessages), pal.accentGold);
        addStackedKeyValue(ctx, secRow, t("Слов", "Words"), shortCountLabel((int) Math.min(Integer.MAX_VALUE, prepared.input.wordsWritten)), pal.accentPine);
        addStackedKeyValue(ctx, secRow, t("Пик", "Peak"), String.format(Locale.US, "%02d:00", prepared.input.peakHour), pal.accentIce);
        box.addView(secRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

        if (!prepared.summary.peers.isEmpty()) {
            final String nm = anonymizeExport ? t("Собеседник #1", "Person #1") : prepared.summary.peers.get(0).realName;
            box.addView(makeTv(ctx, t("Главный диалог: ", "Top person: ") + nm, 14, true, pal.textPrimary),
                LayoutHelper.createLinear(-1, -2, 0, 2, 0, 2));
        }
        if (!prepared.input.topArtists.isEmpty()) {
            box.addView(makeTv(ctx, t("Главный артист: ", "Top artist: ") + prepared.input.topArtists.get(0).label, 14, true, pal.textPrimary),
                LayoutHelper.createLinear(-1, -2, 0, 2, 0, 2));
        }

        final CheckBox anon = new CheckBox(ctx);
        anon.setText(t("Скрыть имена при экспорте", "Anonymize names on export"));
        anon.setTextColor(pal.textSecondary);
        anon.setChecked(anonymizeExport);
        anon.setOnCheckedChangeListener((btn, ch) -> {
            anonymizeExport = ch;
            renderCurrentSlide(false);
        });
        box.addView(anon, LayoutHelper.createLinear(-1, -2, 0, 10, 0, 10));

        final LinearLayout expRow = new LinearLayout(ctx);
        expRow.setOrientation(LinearLayout.HORIZONTAL);
        expRow.addView(makePillButton(ctx, t("Поделиться 9:16", "Share 9:16"), true, () ->
            IosgramWrappedCardRenderer.exportCardAsync(ctx, prepared, null, darkTheme, false, anonymizeExport, true)),
            LayoutHelper.createLinear(0, 44, 1f, 0, 0, 6, 0));
        expRow.addView(makePillButton(ctx, t("Поделиться 4:5", "Share 4:5"), false, () ->
            IosgramWrappedCardRenderer.exportCardAsync(ctx, prepared, null, darkTheme, true, anonymizeExport, true)),
            LayoutHelper.createLinear(0, 44, 1f, 6, 0, 0, 0));
        box.addView(expRow, LayoutHelper.createLinear(-1, -2));

        box.addView(makeTv(ctx, IosgramWrappedLlm.friendlySourceLabel(prepared.narrative.sourceMode, IosgramConfig.isRussian()),
            11, false, pal.textMuted), LayoutHelper.createLinear(-1, -2, 0, 14, 0, 0));

        stepCardHost.addView(box, LayoutHelper.createLinear(-1, -2));
    }

    // ---- Dialogs: Evidence, Replace Photo, Year Picker, More Menu -----------------------------

    private void showEvidenceDialog(IosgramWrappedNarrative.CardNarrative card) {
        final StringBuilder sb = new StringBuilder();
        for (String eid : card.evidenceIds) {
            final String raw = prepared.summary.evidence.get(eid);
            if (!TextUtils.isEmpty(raw)) {
                sb.append("[").append(eid).append("] ")
                    .append(IosgramWrappedCore.replacePeerPlaceholders(raw, prepared.summary, false))
                    .append("\n\n");
            }
        }
        sb.append(IosgramWrappedLlm.friendlySourceLabel(prepared.narrative.sourceMode, IosgramConfig.isRussian()));
        new AlertDialog.Builder(getContext())
            .setTitle(t("Факты и источники", "Evidence & Sources"))
            .setMessage(sb.toString().trim())
            .setPositiveButton(t("Понятно", "Got it"), null)
            .show();
    }

    private void openReplacePhotoDialog(IosgramWrappedNarrative.CardNarrative card, int slot) {
        final List<IosgramWrappedCore.ImageCandidate> cands = prepared != null ? prepared.cardCandidates.get(card.id) : null;
        if (cands == null || cands.isEmpty()) {
            Toast.makeText(getContext(), t("Нет других кэшированных фото для этой карточки", "No cached alternatives for this card"), Toast.LENGTH_SHORT).show();
            return;
        }
        final int n = Math.min(12, cands.size());
        final CharSequence[] labels = new CharSequence[n];
        for (int i = 0; i < n; i++) {
            final IosgramWrappedCore.ImageCandidate c = cands.get(i);
            final String title = !TextUtils.isEmpty(c.title) ? (c.title.length() > 38 ? c.title.substring(0, 37) + "…" : c.title) : c.domain;
            labels[i] = (i + 1) + ". " + title + " (" + c.source + ")";
        }
        new AlertDialog.Builder(getContext())
            .setTitle(t("Заменить фото (из кэша, 0 запросов)", "Swap Photo (Cached, 0 API Calls)"))
            .setItems(labels, (d, which) -> {
                Toast.makeText(getContext(), t("Загружаем выбранное фото…", "Loading selected photo…"), Toast.LENGTH_SHORT).show();
                coordinator.replaceCardImageAsync(targetYear, card.id, slot, cands.get(which), path -> {
                    if (!dismissed && !TextUtils.isEmpty(path)) {
                        renderCurrentSlide(false);
                    }
                });
            })
            .setNegativeButton(t("Отмена", "Cancel"), null)
            .show();
    }

    private void showYearPickerDialog() {
        final LinkedHashSet<Integer> yrs = new LinkedHashSet<>();
        yrs.add(defaultWrappedYear());
        yrs.add(Calendar.getInstance().get(Calendar.YEAR));
        yrs.addAll(store.getAvailableYears());
        yrs.add(defaultWrappedYear() - 1);
        final List<Integer> list = new ArrayList<>(yrs);
        final CharSequence[] labels = new CharSequence[list.size()];
        for (int i = 0; i < list.size(); i++) {
            labels[i] = t("Итоги ", "Wrapped ") + list.get(i);
        }
        new AlertDialog.Builder(getContext())
            .setTitle(t("Выберите год", "Select Year"))
            .setItems(labels, (d, which) -> openYear(list.get(which), false))
            .setNegativeButton(t("Отмена", "Cancel"), null)
            .show();
    }

    private void showMoreMenu() {
        final List<String> items = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();
        final String sid = (prepared != null && slideIndex >= 0 && slideIndex < slideIds.size()) ? slideIds.get(slideIndex) : null;
        final IosgramWrappedNarrative.CardNarrative curCard = (sid != null && prepared != null) ? prepared.narrative.findCard(sid) : null;

        if (curCard != null) {
            items.add(t("Факты и источники", "Evidence & Sources"));
            actions.add(() -> showEvidenceDialog(curCard));
            items.add(t("Перегенерировать эту карточку", "Regenerate This Card"));
            actions.add(() -> {
                Toast.makeText(getContext(), t("Обновляем карточку…", "Regenerating card…"), Toast.LENGTH_SHORT).show();
                coordinator.regenerateCardAsync(targetYear, curCard.id, updated -> {
                    if (!dismissed && updated != null) {
                        this.prepared = updated;
                        renderCurrentSlide(true);
                    }
                });
            });
            items.add(t("Сохранить карточку 9:16", "Save Card 9:16"));
            actions.add(() -> IosgramWrappedCardRenderer.exportCardAsync(getContext(), prepared, curCard, darkTheme, false, anonymizeExport, false));
        }
        items.add(t("Пересобрать весь " + targetYear + " год", "Rebuild Full " + targetYear));
        actions.add(() -> openYear(targetYear, true));
        items.add(t("Настройки ИИ и приватности (0 ₽)", "AI & Privacy Settings ($0)"));
        actions.add(() -> new IosgramWrappedSetupSheet(getContext(), account, null).show());
        items.add(t("Стереть статистику", "Erase Statistics"));
        actions.add(() -> showDeleteDialog(getContext(), account, this::dismiss));

        new AlertDialog.Builder(getContext())
            .setItems(items.toArray(new CharSequence[0]), (d, w) -> actions.get(w).run())
            .show();
    }

    // ---- Reusable iOS 26 UI Primitives (also satisfying Phase19 invariants) -------------------

    private LinearLayout makeGlassCard(Context ctx, int radiusDp, int padH, int padV) {
        final LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(padH), dp(padV), dp(padH), dp(padV));
        card.setBackground(buildFrostedGlassDrawable(card, radiusDp));
        card.setOutlineProvider(IosShapes.continuousOutline(dp(radiusDp)));
        card.setClipToOutline(true);
        return card;
    }

    private Drawable buildFrostedGlassDrawable(View targetView, int radiusDp) {
        final float rPx = dp(radiusDp);
        final BlurredBackgroundDrawableViewFactory fac = liveFrostedFactory != null
            ? liveFrostedFactory
            : (simpleGlass != null ? simpleGlass.frostedFactory : null);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && fac != null && targetView != null) {
            try {
                final int tint = pal.frostedTint;
                final int rim = pal.cardSpecularRim;
                final float strokePx = Math.max(1f, dp(0.75f));
                final BlurredBackgroundProvider prov = new BlurredBackgroundProviderBuilder(resourcesProvider)
                    .setBackgroundColor((r, isDark) -> tint)
                    .setStrokeColorTop(rim, rim)
                    .setStrokeColorBottom(rim, rim)
                    .setStrokeWidth(strokePx, strokePx)
                    .setShadowColor(0x1E000000, 0x1E000000)
                    .setShadowLayer(IosGlass.cgBlurToAndroidRadiusPx(22f), 0, 0)
                    .build();
                return fac.create(targetView).setColorProvider(prov).setRadius(rPx);
            } catch (Throwable ignore) {}
        }
        final GradientDrawable fallback = new GradientDrawable();
        fallback.setCornerRadius(rPx);
        fallback.setColor(pal.cardFallbackBg);
        fallback.setStroke(Math.max(1, dp(0.75f)), pal.cardSpecularRim);
        return fallback;
    }

    private Drawable buildLiquidCapsuleDrawable(View targetView, int radiusDp) {
        final float rPx = dp(radiusDp);
        final IosLiquidPillDrawable specPill = new IosLiquidPillDrawable(false, darkTheme, pal.pillTint, radiusDp);
        final BlurredBackgroundDrawableViewFactory fac = liveLiquidFactory != null
            ? liveLiquidFactory
            : (simpleGlass != null ? simpleGlass.factory : null);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && fac != null && targetView != null) {
            try {
                final int clearTint = darkTheme ? 0x261C1C1E : 0x36FFFFFF;
                final BlurredBackgroundProvider prov = new BlurredBackgroundProviderBuilder(resourcesProvider)
                    .setBackgroundColor((r, isDark) -> clearTint)
                    .setStrokeColorTop(0, 0)
                    .setStrokeColorBottom(0, 0)
                    .setStrokeWidth(0, 0)
                    .build();
                final BlurredBackgroundDrawable liquid = fac.create(targetView).setColorProvider(prov).setRadius(rPx);
                return new LayerDrawable(new Drawable[]{liquid, specPill});
            } catch (Throwable ignore) {}
        }
        return specPill;
    }

    private ImageView makeCircularButton(Context ctx, int type, Runnable onClick) {
        final ImageView iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setImageDrawable(new IosCircleButtonDrawable(type, () -> pal != null ? pal.textPrimary : 0xFFF8FAFC));
        iv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return iv;
    }

    private TextView makePillButton(Context ctx, String label, boolean primary, Runnable onClick) {
        final TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        tv.setTypeface(IosFonts.semibold());
        tv.setPadding(dp(16), 0, dp(16), 0);
        if (primary) {
            tv.setTextColor(pal.primaryCtaText);
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(24));
            bg.setColor(pal.primaryCtaBg);
            tv.setBackground(bg);
        } else {
            tv.setTextColor(pal.textPrimary);
            tv.setBackground(buildLiquidCapsuleDrawable(tv, 24));
        }
        tv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return tv;
    }

    private TextView makeTagChip(Context ctx, String text, int color) {
        final TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        tv.setTypeface(IosFonts.semibold());
        tv.setTextColor(color);
        tv.setPadding(dp(10), dp(4), dp(10), dp(4));
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(Color.argb(darkTheme ? 38 : 28, Color.red(color), Color.green(color), Color.blue(color)));
        tv.setBackground(bg);
        return tv;
    }

    private View makeEmojiMedallion(Context ctx, String emoji, int count) {
        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(pal.pillTint);
        col.setBackground(bg);
        final TextView ev = new TextView(ctx);
        ev.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
        ev.setText(Emoji.replaceEmoji(emoji, ev.getPaint().getFontMetricsInt(), false));
        col.addView(ev, LayoutHelper.createLinear(-2, -2));
        col.addView(makeTv(ctx, String.valueOf(count), 10, true, pal.textMuted), LayoutHelper.createLinear(-2, -2));
        return col;
    }

    private void addStackedKeyValue(Context ctx, LinearLayout row, String label, String value, int accent) {
        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(10), dp(10), dp(10), dp(10));
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(pal.pillTint);
        col.setBackground(bg);
        final TextView v = makeTv(ctx, value, 19, true, accent);
        v.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
        v.setSingleLine(true);
        col.addView(v, LayoutHelper.createLinear(-1, -2));
        final TextView l = makeTv(ctx, label, 11, false, pal.textMuted);
        l.setSingleLine(true);
        col.addView(l, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
        final int marginL = row.getChildCount() == 0 ? 0 : 6;
        row.addView(col, LayoutHelper.createLinear(0, -2, 1f, marginL, 0, 0, 0));
    }

    private View buildScoreBarRow(Context ctx, String label, int pct, int color) {
        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(makeTv(ctx, label, 12, true, pal.textPrimary), LayoutHelper.createLinear(0, -2, 1f));
        top.addView(makeTv(ctx, pct + "%", 12, true, color), LayoutHelper.createLinear(-2, -2));
        col.addView(top, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));
        final LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        final int clamped = Math.max(4, Math.min(100, pct));
        final View fill = new View(ctx);
        final GradientDrawable fg = new GradientDrawable();
        fg.setCornerRadius(dp(3));
        fg.setColor(color);
        fill.setBackground(fg);
        final View rest = new View(ctx);
        final GradientDrawable rg = new GradientDrawable();
        rg.setCornerRadius(dp(3));
        rg.setColor(pal.barTrack);
        rest.setBackground(rg);
        bar.addView(fill, LayoutHelper.createLinear(0, 6, clamped));
        if (clamped < 100) bar.addView(rest, LayoutHelper.createLinear(0, 6, 100 - clamped));
        col.addView(bar, LayoutHelper.createLinear(-1, 6));
        return col;
    }

    private View buildPaletteStrip(Context ctx, List<String> hexes) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < Math.min(5, hexes.size()); i++) {
            final View dot = new View(ctx);
            final GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(IosgramWrappedCore.ImageRanker.parseHexColor(hexes.get(i), pal.accentIce));
            g.setStroke(dp(1), pal.cardSpecularRim);
            dot.setBackground(g);
            row.addView(dot, LayoutHelper.createLinear(18, 18, 0, 0, 8, 0));
        }
        return row;
    }

    private View buildChipStrip(Context ctx, List<String> tags, int accent) {
        final HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        hsv.setHorizontalScrollBarEnabled(false);
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (String tg : tags) {
            row.addView(makeTagChip(ctx, tg, accent), LayoutHelper.createLinear(-2, -2, 0, 0, 6, 0));
        }
        hsv.addView(row);
        return hsv;
    }

    private View buildBubbleWrap(Context ctx, List<String> phrases, int accent) {
        final HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        hsv.setHorizontalScrollBarEnabled(false);
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < Math.min(6, phrases.size()); i++) {
            final TextView b = new TextView(ctx);
            b.setText("«" + phrases.get(i) + "»");
            b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            b.setTypeface(IosFonts.regular());
            b.setTextColor(pal.textPrimary);
            b.setPadding(dp(12), dp(7), dp(12), dp(7));
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(16));
            bg.setColor(i % 2 == 0
                ? Color.argb(darkTheme ? 56 : 36, Color.red(accent), Color.green(accent), Color.blue(accent))
                : pal.pillTint);
            b.setBackground(bg);
            row.addView(b, LayoutHelper.createLinear(-2, -2, 0, 0, 8, 0));
        }
        hsv.addView(row);
        return hsv;
    }

    private static TextView makeTv(Context ctx, String text, int sizeDp, boolean bold, int color) {
        final TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp);
        tv.setTypeface(bold ? IosFonts.semibold() : IosFonts.regular());
        tv.setTextColor(color);
        return tv;
    }

    private static String fmt(long v) {
        return NumberFormat.getIntegerInstance(IosgramConfig.isRussian() ? new Locale("ru") : Locale.US).format(v);
    }

    private static String shortCountLabel(int v) {
        if (v >= 1_000_000) return String.format(Locale.US, "%.1fM", v / 1_000_000.0);
        if (v >= 10_000) return String.format(Locale.US, "%.1fK", v / 1000.0);
        return fmt(v);
    }

    // ---- Horizontal Swipe Host ----------------------------------------------------------------

    private final class SwipeHostLayout extends FrameLayout {
        private float startX, startY;
        private boolean swiping;

        SwipeHostLayout(Context ctx) {
            super(ctx);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            if (prepared == null || slideIds.size() <= 1) return false;
            final int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                startX = ev.getX();
                startY = ev.getY();
                swiping = false;
            } else if (act == MotionEvent.ACTION_MOVE) {
                final float dx = ev.getX() - startX;
                final float dy = ev.getY() - startY;
                if (Math.abs(dx) > touchSlop * 2f && Math.abs(dx) > Math.abs(dy) * 1.6f) {
                    swiping = true;
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (!swiping) return super.onTouchEvent(ev);
            final int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_MOVE) {
                winterBackdrop.setParallaxOffset((ev.getX() - startX) * 0.25f);
                return true;
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                final float dx = ev.getX() - startX;
                winterBackdrop.setParallaxOffset(0f);
                swiping = false;
                if (Math.abs(dx) > dp(64)) {
                    goSlide(dx < 0 ? 1 : -1);
                }
                return true;
            }
            return true;
        }
    }

    @Override
    public void onOpenAnimationEnd() {
        super.onOpenAnimationEnd();
        if (!dismissed && glassEngine != null) glassEngine.invalidate();
    }

    @Override
    protected boolean canDismissWithSwipe() {
        return false;
    }

    @Override
    public void dismiss() {
        dismissed = true;
        if (winterBackdrop != null) winterBackdrop.setOnFrameRenderedListener(null);
        coordinator.removeListener(coordListener);
        NotificationCenter.getGlobalInstance().removeObserver(emojiDelegate, NotificationCenter.emojiLoaded);
        super.dismiss();
    }
}
