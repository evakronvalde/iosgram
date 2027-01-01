package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Switch;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProviderBuilder;
import org.telegram.ui.ios.IosActivityIndicatorDrawable;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosGlass;
import org.telegram.ui.ios.IosGlassForeground;
import org.telegram.ui.ios.IosLiquidPillDrawable;
import org.telegram.ui.ios.IosMotion;
import org.telegram.ui.ios.IosShapes;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.utils.glass.GlassCaptureSourceCanvas;
import org.telegram.utils.glass.source.GlassSourceColor;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.telegram.tlgen.*;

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
    private static final String SLIDE_COMPAT = "__compat__";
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
            final int userAccent = IosgramAccent.current();
            final double accentLum = ColorUtils.calculateLuminance(userAccent);
            if (dark) {
                rootBg = 0xFF070E1A;
                frostedTint = 0x52101B2B;
                cardFallbackBg = 0xCC111C2C;
                cardSpecularRim = 0x42FFFFFF;
                pillTint = 0x26FFFFFF;
                textPrimary = 0xFFF8FAFC;
                textSecondary = 0xFFD4E0EC;
                textMuted = 0xFF98ADC0;
                accentGold = 0xFFF3CA7E;
                accentPine = 0xFF5AD4AC;
                accentIce = 0xFF82C6FF;
                accentCoral = 0xFFF58D7E;
                divider = 0x22FFFFFF;
                barTrack = 0x29FFFFFF;
                final boolean usableAccent = accentLum >= 0.08;
                primaryCtaBg = usableAccent ? userAccent : 0xFFF5F7FA;
                primaryCtaText = ColorUtils.calculateLuminance(primaryCtaBg) > 0.42 ? 0xFF0B1420 : 0xFFFFFFFF;
            } else {
                rootBg = 0xFFE8F1FB;
                frostedTint = 0x7AFFFFFF;
                cardFallbackBg = 0xE6FFFFFF;
                cardSpecularRim = 0x99FFFFFF;
                pillTint = 0x56FFFFFF;
                textPrimary = 0xFF0F1E2C;
                textSecondary = 0xFF3A5065;
                textMuted = 0xFF667C91;
                accentGold = 0xFFC4831D;
                accentPine = 0xFF1A8F6B;
                accentIce = 0xFF1D6FA5;
                accentCoral = 0xFFC75244;
                divider = 0x1A0F1E2C;
                barTrack = 0x1F0F1E2C;
                final boolean usableAccent = accentLum <= 0.72;
                primaryCtaBg = usableAccent ? userAccent : 0xFF0F1E2C;
                primaryCtaText = ColorUtils.calculateLuminance(primaryCtaBg) > 0.42 ? 0xFF0B1420 : 0xFFFFFFFF;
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

    private SwipeHostLayout rootView;
    private IosgramWrappedWinterView winterBackdrop;
    private View sheetGrabber;
    private LinearLayout segBar;
    private ImageView topCloseBtn;
    private LinearLayout topBadgeWrap;
    private TextView topBadgeBtn;
    private ImageView topBadgeChevron;
    private LinearLayout topRightCapsule;
    private ImageView topThemeBtn;
    private ImageView topMoreBtn;
    private ScrollView stepScrollView;
    private LinearLayout stepCardHost;
    private LinearLayout bottomBar;
    private String lastErrorMessage;
    private GlassSourceColor glassFallbackSource;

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
    private final ImageView[] loadStepIcons = new ImageView[5];

    private IosgramWrappedCoordinator.PreparedYear prepared;
    private final List<String> slideIds = new ArrayList<>();
    private int slideIndex;
    private IosgramWrappedEngine.QuizSession quizSession;

    // Inline 30s track preview player state (strictly released on slide change & dismiss)
    private MediaPlayer previewPlayer;
    private String previewTrackKey;
    private String previewLoadingKey;
    private final Map<String, ImageView> previewPlayBtns = new LinkedHashMap<>();
    private final Map<String, View> previewProgressBars = new LinkedHashMap<>();
    private IosgramWrappedCardViews.VinylStandView previewActiveVinyl;
    private final Runnable previewTicker = new Runnable() {
        @Override
        public void run() {
            if (dismissed || previewPlayer == null || previewTrackKey == null) return;
            try {
                if (previewPlayer.isPlaying()) {
                    final int dur = Math.max(1, previewPlayer.getDuration());
                    final int pos = Math.max(0, previewPlayer.getCurrentPosition());
                    final View bar = previewProgressBars.get(previewTrackKey);
                    if (bar != null && bar.getParent() instanceof View) {
                        final int pw = ((View) bar.getParent()).getWidth();
                        if (pw > 0) {
                            final ViewGroup.LayoutParams lp = bar.getLayoutParams();
                            lp.width = Math.max(dp(4), Math.round(pw * Math.min(1f, (float) pos / dur)));
                            bar.setLayoutParams(lp);
                        }
                    }
                    AndroidUtilities.runOnUIThread(this, 200);
                }
            } catch (Throwable ignore) {}
        }
    };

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
        if (!dismissed && stepCardHost != null) invalidateTree(stepCardHost);
    };

    private static void invalidateTree(View v) {
        if (v == null) return;
        v.invalidate();
        if (v instanceof ViewGroup) {
            final ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                invalidateTree(vg.getChildAt(i));
            }
        }
    }

    public IosgramWrappedSheet(Context context, int account) {
        this(context, account, defaultWrappedYear());
    }

    public IosgramWrappedSheet(Context context, int account, int initialYear) {
        super(context, false, null);
        this.account = account;
        this.store = IosgramWrappedStore.getInstance(account);
        this.coordinator = IosgramWrappedCoordinator.getInstance(account);
        this.targetYear = initialYear > 2012 ? initialYear : defaultWrappedYear();
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        final int savedPref = IosgramConfig.prefs().getInt(KEY_DARK_OVERRIDE, -1);
        this.darkTheme = savedPref == 1 || (savedPref == -1 && Theme.isCurrentThemeDark());
        this.pal = new Palette(darkTheme);

        // Match IosgramNowPlaying: standalone rounded modal sheet sitting 6 dp below the status bar
        occupyNavigationBar = true;
        drawNavigationBar = false;
        drawDoubleNavigationBar = false;
        setDimBehindAlpha(0x46);
        setOverlayNavBarColor(0);

        initGlassEngine();
        buildRootUi(context);
        containerView = rootView;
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
            this.simpleGlass = new BaseFragmentSimpleGlass(this.glassEngine, () -> pal != null ? pal.rootBg : 0xFF070E1A);
            if (this.simpleGlass.getCaptureSourceCanvas() != null) {
                final GlassCaptureSourceCanvas cap = this.simpleGlass.getCaptureSourceCanvas();
                glassFallbackSource = new GlassSourceColor();
                glassFallbackSource.setColor(pal.rootBg);

                final GlassSourceRenderNode frostedNode = new GlassSourceRenderNode(glassFallbackSource);
                frostedNode.setUnderSource(glassFallbackSource);
                frostedNode.setGlassCaptureSourceCanvas(cap, GlassCaptureSourceCanvas.SourceIndex.FROSTED_GLASS);
                this.liveFrostedFactory = new BlurredBackgroundDrawableViewFactory(frostedNode);
                this.liveFrostedFactory.setGlassEngine(this.glassEngine);

                final GlassSourceRenderNode liquidNode = new GlassSourceRenderNode(glassFallbackSource);
                liquidNode.setUnderSource(glassFallbackSource);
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
        rootView = new SwipeHostLayout(ctx);
        rootView.setBackgroundColor(pal.rootBg);

        winterBackdrop = new IosgramWrappedWinterView(ctx);
        winterBackdrop.setDarkMode(darkTheme);
        rootView.addView(winterBackdrop, LayoutHelper.createFrame(-1, -1));

        // Subtle iOS modal grabber bar centered near top rounded edge
        sheetGrabber = new View(ctx);
        rootView.addView(sheetGrabber, LayoutHelper.createFrame(36, 5, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 8, 0, 0));

        final LinearLayout story = new LinearLayout(ctx);
        story.setOrientation(LinearLayout.VERTICAL);
        final int navBarH = Math.max(0, AndroidUtilities.navigationBarHeight);
        story.setPadding(0, dp(20), 0, dp(14) + navBarH);

        // Segmented story progress bar (tucked cleanly inside the 38 dp top sheet corners)
        segBar = new LinearLayout(ctx);
        segBar.setOrientation(LinearLayout.HORIZONTAL);
        segBar.setPadding(dp(28), 0, dp(28), dp(8));
        segBar.setVisibility(View.GONE);
        story.addView(segBar, LayoutHelper.createLinear(-1, -2));

        // iOS 26 navigation bar: left 44 dp glass close | dead-center glass year pill | right grouped glass pill
        final FrameLayout topBar = new FrameLayout(ctx);
        topBar.setPadding(dp(16), dp(2), dp(16), dp(8));

        topCloseBtn = makeIconGlassButton(ctx, R.drawable.ios_navigation_close, 11, this::dismiss);
        topCloseBtn.setContentDescription(t("Закрыть", "Close"));
        topBar.addView(topCloseBtn, LayoutHelper.createFrame(44, 44, Gravity.LEFT | Gravity.CENTER_VERTICAL));

        topBadgeWrap = new LinearLayout(ctx);
        topBadgeWrap.setOrientation(LinearLayout.HORIZONTAL);
        topBadgeWrap.setGravity(Gravity.CENTER);
        topBadgeWrap.setPadding(dp(15), 0, dp(12), 0);
        attachSpringPress(topBadgeWrap);
        topBadgeWrap.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            showYearPickerDialog();
        });

        topBadgeBtn = new TextView(ctx);
        topBadgeBtn.setGravity(Gravity.CENTER);
        topBadgeBtn.setSingleLine(true);
        topBadgeBtn.setEllipsize(TextUtils.TruncateAt.END);
        topBadgeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        topBadgeBtn.setTypeface(IosFonts.semibold());
        topBadgeWrap.addView(topBadgeBtn, LayoutHelper.createLinear(-2, -2, Gravity.CENTER_VERTICAL));

        topBadgeChevron = new ImageView(ctx);
        topBadgeChevron.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        topBadgeWrap.addView(topBadgeChevron, LayoutHelper.createLinear(11, 8, Gravity.CENTER_VERTICAL, 6, 1, 0, 0));

        // Symmetrical 94 dp horizontal clearance guarantees dead-center alignment and zero overlap
        topBar.addView(topBadgeWrap, LayoutHelper.createFrame(-2, 40, Gravity.CENTER, 94, 0, 94, 0));

        topRightCapsule = new LinearLayout(ctx);
        topRightCapsule.setOrientation(LinearLayout.HORIZONTAL);
        topRightCapsule.setGravity(Gravity.CENTER_VERTICAL);
        topRightCapsule.setPadding(dp(2), 0, dp(2), 0);

        topThemeBtn = new ImageView(ctx);
        topThemeBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        topThemeBtn.setPadding(dp(10), dp(11), dp(10), dp(11));
        topThemeBtn.setContentDescription(t("Переключить тему", "Toggle Theme"));
        attachSpringPress(topThemeBtn);
        topThemeBtn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            toggleTheme();
        });
        topRightCapsule.addView(topThemeBtn, LayoutHelper.createLinear(40, 44, Gravity.CENTER_VERTICAL));

        topMoreBtn = new ImageView(ctx);
        topMoreBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        topMoreBtn.setPadding(dp(7), dp(8), dp(7), dp(8));
        topMoreBtn.setContentDescription(t("Ещё", "More"));
        attachSpringPress(topMoreBtn);
        topMoreBtn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            showMoreMenu();
        });
        topRightCapsule.addView(topMoreBtn, LayoutHelper.createLinear(40, 44, Gravity.CENTER_VERTICAL));

        topBar.addView(topRightCapsule, LayoutHelper.createFrame(-2, 44, Gravity.RIGHT | Gravity.CENTER_VERTICAL));
        story.addView(topBar, LayoutHelper.createLinear(-1, -2));

        // Scrollable card area
        stepScrollView = new ScrollView(ctx);
        stepScrollView.setVerticalScrollBarEnabled(false);
        stepScrollView.setFillViewport(true);
        stepScrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);

        stepCardHost = new LinearLayout(ctx);
        stepCardHost.setOrientation(LinearLayout.VERTICAL);
        stepCardHost.setPadding(dp(16), dp(6), dp(16), dp(18));
        stepScrollView.addView(stepCardHost, LayoutHelper.createScroll(-1, -1, Gravity.TOP));
        story.addView(stepScrollView, LayoutHelper.createLinear(-1, 0, 1f));

        // Bottom floating control bar
        bottomBar = new LinearLayout(ctx);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setPadding(dp(16), dp(6), dp(16), 0);
        story.addView(bottomBar, LayoutHelper.createLinear(-1, -2));

        rootView.addView(story, LayoutHelper.createFrame(-1, -1));
        refreshChromeStyles();
    }

    private void setTintedVector(ImageView iv, int resId, int color) {
        if (iv == null) return;
        final Drawable d = ContextCompat.getDrawable(iv.getContext(), resId);
        if (d != null) {
            final Drawable m = d.mutate();
            m.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            iv.setImageDrawable(m);
        }
    }

    private void refreshChromeStyles() {
        rootView.setBackgroundColor(pal.rootBg);
        rootView.invalidate();
        if (glassFallbackSource != null) glassFallbackSource.setColor(pal.rootBg);
        winterBackdrop.setDarkMode(darkTheme);

        final GradientDrawable grabBg = new GradientDrawable();
        grabBg.setCornerRadius(dp(3));
        grabBg.setColor(darkTheme ? 0x52FFFFFF : 0x33000000);
        sheetGrabber.setBackground(grabBg);

        topCloseBtn.setBackground(buildLiquidCapsuleDrawable(topCloseBtn, 22));
        setTintedVector(topCloseBtn, R.drawable.ios_navigation_close, pal.textPrimary);

        topBadgeWrap.setBackground(buildLiquidCapsuleDrawable(topBadgeWrap, 20));
        topBadgeBtn.setTextColor(pal.textPrimary);
        if (prepared != null && !slideIds.isEmpty()) {
            topBadgeBtn.setText((slideIndex + 1) + " / " + slideIds.size() + "  (" + targetYear + ")");
        } else {
            topBadgeBtn.setText(t("Итоги ", "Wrapped ") + targetYear);
        }
        setTintedVector(topBadgeChevron, R.drawable.ios_media_editor_downarrow, pal.textSecondary);

        topRightCapsule.setBackground(buildLiquidCapsuleDrawable(topRightCapsule, 22));
        setTintedVector(topThemeBtn,
            darkTheme ? R.drawable.ios_settings_wallpaperbrightnessmax : R.drawable.ios_chat_context_menu_moon,
            pal.textPrimary);
        setTintedVector(topMoreBtn, R.drawable.ios_peer_info_buttonmore, pal.textPrimary);

        if (!dismissed && glassEngine != null) glassEngine.invalidate();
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
        } else if (lastErrorMessage != null) {
            renderErrorState(lastErrorMessage);
        } else if (prepared != null && !slideIds.isEmpty()) {
            renderCurrentSlide(false);
        } else if (prepared != null) {
            renderEmptyYearState();
        }
    }

    // ---- Year Lifecycle & Upfront Pipeline ----------------------------------------------------

    private void openYear(int year, boolean forceRebuild) {
        stopTrackPreview();
        this.targetYear = year;
        this.prepared = null;
        this.lastErrorMessage = null;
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
                IosgramWrappedCoordinator.PreparedYear cached = coordinator.loadCachedOffline(year);
                if (cached == null) {
                    // Keep an already created Wrapped run (and its frozen music snapshot) static across re-opens;
                    // users can explicitly tap Rebuild (forceRebuild=true) when they want fresh numbers.
                    cached = coordinator.loadCachedOffline(year, true);
                }
                final IosgramWrappedCoordinator.PreparedYear finalCached = cached;
                AndroidUtilities.runOnUIThread(() -> {
                    if (dismissed || targetYear != year) return;
                    if (finalCached != null) {
                        applyPreparedYear(finalCached);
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

    private void openYearAiOnly(int year) {
        stopTrackPreview();
        this.targetYear = year;
        this.prepared = null;
        this.lastErrorMessage = null;
        this.slideIds.clear();
        this.slideIndex = 0;
        refreshChromeStyles();
        IosgramWrappedSecrets.clearAllCooldowns();
        IosgramWrappedImageResolver.resetSessionFlags();
        renderLoadingScreen();
        coordinator.startPrepareAiOnly(year);
    }

    private void openYearImagesOnly(int year) {
        stopTrackPreview();
        this.targetYear = year;
        this.prepared = null;
        this.lastErrorMessage = null;
        this.slideIds.clear();
        this.slideIndex = 0;
        refreshChromeStyles();
        IosgramWrappedImageResolver.resetSessionFlags();
        renderLoadingScreen();
        coordinator.startRefreshImagesOnly(year);
    }

    private void openYearAddTypology(int year) {
        stopTrackPreview();
        this.targetYear = year;
        this.prepared = null;
        this.lastErrorMessage = null;
        this.slideIds.clear();
        this.slideIndex = 0;
        refreshChromeStyles();
        IosgramWrappedSecrets.clearAllCooldowns();
        IosgramWrappedImageResolver.resetSessionFlags();
        renderLoadingScreen();
        coordinator.startAppendTypology(year);
    }

    private void showExportSlideDialog(String sid) {
        if (prepared == null) return;
        final Context ctx = getContext();
        final String[] opts = {
            t("Поделиться — 4:5 (пост)", "Share — 4:5 (post)"),
            t("Поделиться — 9:16 (сторис)", "Share — 9:16 (story)"),
            t("Сохранить в галерею (4:5)", "Save to gallery (4:5)"),
            t("Сохранить в галерею (9:16)", "Save to gallery (9:16)")
        };
        new AlertDialog.Builder(ctx, resourcesProvider)
            .setTitle(t("Экспорт слайда", "Export Slide"))
            .setItems(opts, (d, w) -> {
                final boolean fmt45 = (w == 0 || w == 2);
                final boolean share = (w == 0 || w == 1);
                IosgramWrappedCardRenderer.exportSlideAsync(ctx, account, prepared, sid, darkTheme, fmt45, anonymizeExport, share);
            })
            .show();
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
        int lastPersonIdx = -1;
        for (IosgramWrappedNarrative.CardNarrative c : p.narrative.cards) {
            slideIds.add(c.id);
            if (c.id != null && c.id.startsWith("person_")) lastPersonIdx = slideIds.size() - 1;
        }
        if (p.stats != null && !p.stats.compatibility.isEmpty()) {
            if (lastPersonIdx >= 0) slideIds.add(lastPersonIdx + 1, SLIDE_COMPAT);
            else slideIds.add(SLIDE_COMPAT);
        }
        this.quizSession = null;
        if (p.narrative != null && !p.narrative.quiz.isEmpty()) {
            final List<IosgramWrappedEngine.QuizItem> aiItems = new ArrayList<>();
            for (IosgramWrappedNarrative.QuizQuestionAi qq : p.narrative.quiz) {
                if (qq == null || TextUtils.isEmpty(qq.prompt) || qq.options.size() < 2
                        || qq.correctIndex < 0 || qq.correctIndex >= qq.options.size()) continue;
                final String[] opts = new String[qq.options.size()];
                for (int oi = 0; oi < qq.options.size(); oi++) {
                    opts[oi] = IosgramWrappedCore.replacePeerPlaceholders(qq.options.get(oi), p.summary, false);
                }
                aiItems.add(new IosgramWrappedEngine.QuizItem(
                    null,
                    !TextUtils.isEmpty(qq.badge) ? qq.badge : t("ИИ-вопрос", "AI Question"),
                    IosgramWrappedCore.replacePeerPlaceholders(qq.prompt, p.summary, false),
                    opts,
                    qq.correctIndex,
                    opts[qq.correctIndex],
                    IosgramWrappedCore.replacePeerPlaceholders(qq.explanation, p.summary, false),
                    "AI"
                ));
            }
            if (aiItems.size() >= 2) {
                this.quizSession = new IosgramWrappedEngine.QuizSession(aiItems);
                slideIds.add(SLIDE_QUIZ);
            }
        }
        if (this.quizSession == null && p.stats != null && p.stats.sentMessages >= 25) {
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
        lastErrorMessage = null;
        segBar.removeAllViews();
        segBar.setVisibility(View.GONE);
        stepCardHost.removeAllViews();
        stepCardHost.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.removeAllViews();
        winterBackdrop.setScene(IosgramWrappedWinterView.SCENE_HERO_FOREST, pal.accentIce);

        final LinearLayout card = makeGlassCard(ctx, 32, 24, 26);
        this.loadingCard = card;

        final LinearLayout headRow = new LinearLayout(ctx);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        final ImageView spin = new ImageView(ctx);
        final IosActivityIndicatorDrawable ind = new IosActivityIndicatorDrawable(dp(26));
        ind.setColor(pal.primaryCtaBg);
        spin.setImageDrawable(ind);
        headRow.addView(spin, LayoutHelper.createLinear(26, 26, 0, 0, 12, 0));

        loadHeadlineTv = makeTv(ctx, t("Готовим итоги " + targetYear, "Preparing your " + targetYear), 20, true, pal.textPrimary);
        loadHeadlineTv.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
        headRow.addView(loadHeadlineTv, LayoutHelper.createLinear(0, -2, 1f));
        card.addView(headRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));

        final TextView sub = makeTv(ctx, t(
            "Собираем все данные заранее, чтобы история открывалась целиком и мгновенно. Сырые тексты переписок никуда не отправляются.",
            "Collecting all required data upfront so your story opens complete and instant. Raw message histories never leave your device."),
            14, false, pal.textSecondary);
        sub.setLineSpacing(dp(2), 1f);
        card.addView(sub, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 18));

        // Progress bar + % + ETA
        final LinearLayout pctRow = new LinearLayout(ctx);
        pctRow.setOrientation(LinearLayout.HORIZONTAL);
        pctRow.setGravity(Gravity.CENTER_VERTICAL);
        loadPctTv = makeTv(ctx, "0%", 28, true, pal.textPrimary);
        loadPctTv.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
        pctRow.addView(loadPctTv, LayoutHelper.createLinear(0, -2, 1f));
        loadEtaTv = makeTv(ctx, IosgramWrappedCore.SeasonClock.formatEta(-1L, IosgramConfig.isRussian()), 13, true, pal.textSecondary);
        pctRow.addView(loadEtaTv, LayoutHelper.createLinear(-2, -2));
        card.addView(pctRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));

        final FrameLayout barTrack = new FrameLayout(ctx);
        final GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(4));
        trackBg.setColor(pal.barTrack);
        barTrack.setBackground(trackBg);
        loadBarFill = new View(ctx);
        final GradientDrawable fillBg = new GradientDrawable();
        fillBg.setCornerRadius(dp(4));
        fillBg.setColor(pal.primaryCtaBg);
        loadBarFill.setBackground(fillBg);
        barTrack.addView(loadBarFill, new FrameLayout.LayoutParams(dp(8), dp(8)));
        card.addView(barTrack, LayoutHelper.createLinear(-1, 8, 0, 0, 0, 10));

        loadDetailTv = makeTv(ctx, t("Проверяем локальный кэш…", "Checking local cache…"), 13, false, pal.textMuted);
        loadDetailTv.setSingleLine(true);
        loadDetailTv.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(loadDetailTv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));

        loadMsgsTv = makeTv(ctx, "", 12, true, pal.textSecondary);
        card.addView(loadMsgsTv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));

        loadFloodTv = makeTv(ctx, "", 12, false, pal.accentCoral);
        loadFloodTv.setVisibility(View.GONE);
        card.addView(loadFloodTv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));

        // 5-stage checklist with crisp iOS status glyphs (no Unicode bullets)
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
            final LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            final ImageView ic = new ImageView(ctx);
            ic.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            loadStepIcons[i] = ic;
            applyStepIcon(ic, i == 0 ? 1 : 0);
            row.addView(ic, LayoutHelper.createLinear(20, 20, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

            final TextView rv = makeTv(ctx, stepLabels[i], 14, i == 0, i == 0 ? pal.textPrimary : pal.textMuted);
            loadStepRows[i] = rv;
            row.addView(rv, LayoutHelper.createLinear(0, -2, 1f, Gravity.CENTER_VERTICAL));
            card.addView(row, LayoutHelper.createLinear(-1, -2, 0, 5, 0, 5));
        }

        // Buttons: Settings & Minimize
        final TextView setupBtn = makePillButton(ctx, t("Настройки ИИ и приватности", "AI & Privacy Settings"), false, () ->
            new IosgramWrappedSetupSheet(ctx, account, null).show());
        card.addView(setupBtn, LayoutHelper.createLinear(-1, 48, 0, 20, 0, 0));

        final TextView minBtn = makePillButton(ctx, t("Свернуть (продолжит в фоне)", "Minimize (Continues in Background)"), true, this::dismiss);
        card.addView(minBtn, LayoutHelper.createLinear(-1, 50, 0, 10, 0, 0));

        stepCardHost.addView(card, LayoutHelper.createLinear(-1, -2, 0, 8, 0, 8));
        if (!dismissed && glassEngine != null) glassEngine.invalidate();
    }

    /** state: 0 = pending, 1 = active, 2 = done */
    private void applyStepIcon(ImageView ic, int state) {
        if (ic == null) return;
        if (state == 2) {
            final GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(ColorUtils.setAlphaComponent(pal.accentPine, darkTheme ? 0x3A : 0x26));
            ic.setBackground(bg);
            ic.setPadding(dp(3), dp(3), dp(3), dp(3));
            setTintedVector(ic, R.drawable.ios_chat_context_menu_check, pal.accentPine);
        } else if (state == 1) {
            ic.setBackground(null);
            ic.setPadding(dp(2), dp(2), dp(2), dp(2));
            final IosActivityIndicatorDrawable mini = new IosActivityIndicatorDrawable(dp(16));
            mini.setColor(pal.primaryCtaBg);
            ic.setImageDrawable(mini);
        } else {
            ic.setImageDrawable(null);
            ic.setPadding(0, 0, 0, 0);
            final GradientDrawable ring = new GradientDrawable();
            ring.setShape(GradientDrawable.OVAL);
            ring.setColor(Color.TRANSPARENT);
            ring.setStroke(Math.max(1, dp(1.5f)), ColorUtils.setAlphaComponent(pal.textMuted, 0x66));
            ic.setBackground(ring);
        }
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
            if (i < st.stage) {
                applyStepIcon(loadStepIcons[i], 2);
                rv.setTextColor(pal.accentPine);
                rv.setTypeface(IosFonts.semibold());
            } else if (i == st.stage) {
                applyStepIcon(loadStepIcons[i], 1);
                rv.setTextColor(pal.textPrimary);
                rv.setTypeface(IosFonts.semibold());
            } else {
                applyStepIcon(loadStepIcons[i], 0);
                rv.setTextColor(pal.textMuted);
                rv.setTypeface(IosFonts.regular());
            }
        }
    }

    private View makeStatusBadge(Context ctx, int iconRes, int tint) {
        final FrameLayout badge = new FrameLayout(ctx);
        final GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(ColorUtils.setAlphaComponent(tint, darkTheme ? 0x30 : 0x20));
        bg.setStroke(Math.max(1, dp(0.75f)), ColorUtils.setAlphaComponent(tint, 0x44));
        badge.setBackground(bg);
        final ImageView iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        setTintedVector(iv, iconRes, tint);
        badge.addView(iv, LayoutHelper.createFrame(28, 28, Gravity.CENTER));
        return badge;
    }

    private void renderEmptyYearState() {
        final Context ctx = getContext();
        lastErrorMessage = null;
        segBar.removeAllViews();
        segBar.setVisibility(View.GONE);
        stepCardHost.removeAllViews();
        stepCardHost.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.removeAllViews();
        final LinearLayout card = makeGlassCard(ctx, 32, 24, 28);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(makeStatusBadge(ctx, R.drawable.ios_item_list_icons_stars, pal.accentIce),
            LayoutHelper.createLinear(56, 56, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 14));
        final TextView ttl = makeTv(ctx, t("За " + targetYear + " год мало данных", "Not enough data for " + targetYear), 21, true, pal.textPrimary);
        ttl.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
        ttl.setGravity(Gravity.CENTER);
        card.addView(ttl, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        final TextView desc = makeTv(ctx, t(
            "Найдено меньше 5 сообщений — мы не придумываем статистику. Выберите другой год или повторите сбор.",
            "Fewer than 5 messages found — we never fabricate stats. Try another year or run a fresh sync."),
            14, false, pal.textSecondary);
        desc.setGravity(Gravity.CENTER);
        desc.setLineSpacing(dp(2), 1f);
        card.addView(desc, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 20));
        card.addView(makePillButton(ctx, t("Открыть " + (targetYear - 1) + " год", "Open " + (targetYear - 1)), true, () ->
            openYear(targetYear - 1, false)), LayoutHelper.createLinear(-1, 50, 0, 0, 0, 10));
        card.addView(makePillButton(ctx, t("Повторить сбор", "Retry Sync"), false, () ->
            openYear(targetYear, true)), LayoutHelper.createLinear(-1, 48));
        stepCardHost.addView(card, LayoutHelper.createLinear(-1, -2, 0, 8, 0, 24));
        if (!dismissed && glassEngine != null) glassEngine.invalidate();
    }

    private void renderErrorState(String msg) {
        final Context ctx = getContext();
        loadingCard = null;
        lastErrorMessage = msg == null ? "" : msg;
        segBar.removeAllViews();
        segBar.setVisibility(View.GONE);
        stepCardHost.removeAllViews();
        stepCardHost.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.removeAllViews();
        final LinearLayout card = makeGlassCard(ctx, 32, 24, 28);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(makeStatusBadge(ctx, R.drawable.ios_item_list_icons_warning, pal.accentCoral),
            LayoutHelper.createLinear(56, 56, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 14));
        final TextView ttl = makeTv(ctx, t("Пауза при сборке", "Preparation interrupted"), 21, true, pal.textPrimary);
        ttl.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
        ttl.setGravity(Gravity.CENTER);
        card.addView(ttl, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        final TextView desc = makeTv(ctx, TextUtils.isEmpty(msg) ? t("Проверьте сеть и попробуйте снова.", "Check your connection and retry.") : msg,
            14, false, pal.textSecondary);
        desc.setGravity(Gravity.CENTER);
        desc.setLineSpacing(dp(2), 1f);
        card.addView(desc, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 20));
        card.addView(makePillButton(ctx, t("Попробовать снова", "Try Again"), true, () -> openYear(targetYear, false)),
            LayoutHelper.createLinear(-1, 50, 0, 0, 0, 10));
        card.addView(makePillButton(ctx, t("Настройки ИИ и приватности", "AI & Privacy Settings"), false, () ->
            new IosgramWrappedSetupSheet(ctx, account, null).show()), LayoutHelper.createLinear(-1, 48));
        stepCardHost.addView(card, LayoutHelper.createLinear(-1, -2, 0, 8, 0, 24));
        if (!dismissed && glassEngine != null) glassEngine.invalidate();
    }

    // ---- Story Rendering ----------------------------------------------------------------------

    private void renderCurrentSlide(boolean animate) {
        if (prepared == null || slideIds.isEmpty()) return;
        lastErrorMessage = null;
        slideIndex = Math.max(0, Math.min(slideIds.size() - 1, slideIndex));
        final String sid = slideIds.get(slideIndex);
        final Context ctx = getContext();

        stopTrackPreview();
        segBar.setVisibility(View.VISIBLE);
        rebuildSegBar();
        stepCardHost.removeAllViews();
        stepCardHost.setGravity(Gravity.TOP);
        stepScrollView.scrollTo(0, 0);
        topBadgeBtn.setText((slideIndex + 1) + " / " + slideIds.size() + "  (" + targetYear + ")");

        if (SLIDE_COVER.equals(sid)) {
            winterBackdrop.setScene(IosgramWrappedWinterView.SCENE_HERO_FOREST, pal.accentGold);
            buildCoverSlide(ctx);
        } else if (SLIDE_COMPAT.equals(sid)) {
            winterBackdrop.setScene(IosgramWrappedWinterView.SCENE_AURORA_NIGHT, pal.accentCoral);
            buildCompatSlide(ctx);
        } else if (SLIDE_QUIZ.equals(sid)) {
            winterBackdrop.setScene(IosgramWrappedWinterView.SCENE_LIGHT_FESTIVE, pal.accentIce);
            buildQuizSlide(ctx);
        } else if (SLIDE_POSTER.equals(sid)) {
            winterBackdrop.setScene(IosgramWrappedWinterView.SCENE_HERO_FOREST, pal.accentGold);
            buildPosterSlide(ctx);
        } else {
            final IosgramWrappedNarrative.CardNarrative card = prepared.narrative.findCard(sid);
            if (card != null) {
                final int accent = IosgramWrappedCore.ImageRanker.ensureReadableAccent(
                    IosgramWrappedCore.ImageRanker.parseHexColor(card.accentHex, pal.accentIce), darkTheme);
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
            final ImageView coverShare = makeIconGlassButton(ctx, R.drawable.ios_globalmusicplayer_share, 11, () -> showExportSlideDialog(sid));
            coverShare.setBackground(buildLiquidCapsuleDrawable(coverShare, 24));
            coverShare.setContentDescription(t("Экспорт", "Share"));
            bottomBar.addView(coverShare, LayoutHelper.createLinear(48, 48, 0, 0, 8, 0));
            bottomBar.addView(makePillButton(ctx, t("Начать историю", "Start Story"), true, () -> goSlide(1)),
                LayoutHelper.createLinear(0, 48, 1f));
            return;
        }
        final ImageView back = makeIconGlassButton(ctx, R.drawable.ios_navigation_back, 11, () -> goSlide(-1));
        back.setBackground(buildLiquidCapsuleDrawable(back, 23));
        back.setContentDescription(t("Назад", "Back"));
        bottomBar.addView(back, LayoutHelper.createLinear(46, 46, 0, 0, 8, 0));

        if (!SLIDE_QUIZ.equals(sid) && !SLIDE_POSTER.equals(sid) && !SLIDE_COMPAT.equals(sid)) {
            final IosgramWrappedNarrative.CardNarrative card = prepared.narrative.findCard(sid);
            final int evCnt = card != null ? card.evidenceIds.size() : 0;
            final TextView factsBtn = makePillButton(ctx, t("Факты (", "Facts (") + evCnt + ")", false, () -> {
                if (card != null) showEvidenceDialog(card);
            });
            factsBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            factsBtn.setPadding(dp(10), 0, dp(10), 0);
            bottomBar.addView(factsBtn, LayoutHelper.createLinear(0, 46, 1f, 0, 0, 8, 0));

            final ImageView shareBtn = makeIconGlassButton(ctx, R.drawable.ios_globalmusicplayer_share, 11, () -> showExportSlideDialog(sid));
            shareBtn.setBackground(buildLiquidCapsuleDrawable(shareBtn, 23));
            shareBtn.setContentDescription(t("Экспорт", "Share"));
            bottomBar.addView(shareBtn, LayoutHelper.createLinear(46, 46, 0, 0, 8, 0));
        } else if (SLIDE_COMPAT.equals(sid)) {
            final TextView infoBtn = makePillButton(ctx, t("Как считаем?", "How it works"), false, () ->
                new AlertDialog.Builder(ctx, resourcesProvider)
                    .setTitle(t("Индекс совместимости", "Compatibility Index"))
                    .setMessage(t(
                        "Считается локально на устройстве из 5 сигналов: взаимность сообщений 50/50, совпадение часов активности, регулярность дней подряд, глубина (длина и вопросы) и эмоциональность (смех, голосовые, ночные чаты).",
                        "Computed locally from 5 signals: 50/50 message reciprocity, overlapping active hours, day consistency, depth (length & questions), and emotion (laughs, voice notes, late-night chats)."))
                    .setPositiveButton(t("Понятно", "Got it"), null)
                    .show());
            infoBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            infoBtn.setPadding(dp(10), 0, dp(10), 0);
            bottomBar.addView(infoBtn, LayoutHelper.createLinear(0, 46, 1f, 0, 0, 8, 0));

            final ImageView shareBtn = makeIconGlassButton(ctx, R.drawable.ios_globalmusicplayer_share, 11, () -> showExportSlideDialog(sid));
            shareBtn.setBackground(buildLiquidCapsuleDrawable(shareBtn, 23));
            shareBtn.setContentDescription(t("Экспорт", "Share"));
            bottomBar.addView(shareBtn, LayoutHelper.createLinear(46, 46, 0, 0, 8, 0));
        } else if (SLIDE_POSTER.equals(sid)) {
            bottomBar.addView(makePillButton(ctx, t("Экспорт PNG", "Export PNG"), false, () -> showExportSlideDialog(sid)),
                LayoutHelper.createLinear(0, 46, 1.2f, 0, 0, 8, 0));
        } else {
            bottomBar.addView(makePillButton(ctx, t("Пропустить", "Skip"), false, () -> {
                if (quizSession != null) quizSession.skip();
                goSlide(1);
            }), LayoutHelper.createLinear(0, 46, 1f, 0, 0, 8, 0));

            final ImageView shareBtn = makeIconGlassButton(ctx, R.drawable.ios_globalmusicplayer_share, 11, () -> showExportSlideDialog(sid));
            shareBtn.setBackground(buildLiquidCapsuleDrawable(shareBtn, 23));
            shareBtn.setContentDescription(t("Экспорт", "Share"));
            bottomBar.addView(shareBtn, LayoutHelper.createLinear(46, 46, 0, 0, 8, 0));
        }

        final boolean isLast = slideIndex == slideIds.size() - 1;
        final TextView nextBtn = makePillButton(ctx, isLast ? t("Готово", "Done") : t("Далее", "Next"), true, () -> {
            if (isLast) dismiss(); else goSlide(1);
        });
        nextBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
        nextBtn.setPadding(dp(12), 0, dp(12), 0);
        bottomBar.addView(nextBtn, LayoutHelper.createLinear(0, 46, 1.05f));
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
        final LinearLayout hero = makeGlassCard(ctx, 28, 22, 22);
        final TextView ey = makeTv(ctx, (t("Итоги года", "Year in Review") + "   " + dateRangeLabel(targetYear)).toUpperCase(Locale.ROOT), 11, true, pal.accentGold);
        ey.setLetterSpacing(0.08f);
        hero.addView(ey, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 2));

        final TextView yr = makeTv(ctx, String.valueOf(targetYear), 66, true, pal.textPrimary);
        yr.setIncludeFontPadding(false);
        yr.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.HEAVY, false));
        hero.addView(yr, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));

        if (!TextUtils.isEmpty(prepared.narrative.coverTagline)) {
            hero.addView(makeTagChip(ctx, prepared.narrative.coverTagline, pal.accentGold),
                LayoutHelper.createLinear(-2, -2, 0, 0, 0, 10));
        }

        final String ct = !TextUtils.isEmpty(prepared.narrative.coverTitle)
            ? prepared.narrative.coverTitle : t("Твои итоги года", "Your Year in Review");
        final TextView title = makeTv(ctx, ct, 25, true, pal.textPrimary);
        title.setTypeface(IosFonts.get(IosFonts.Design.DISPLAY, IosFonts.Weight.BOLD, false));
        hero.addView(title, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));

        final TextView sub = makeTv(ctx, prepared.narrative.coverSubtitle, 14.5f, false, pal.textSecondary);
        sub.setLineSpacing(dp(2.5f), 1f);
        hero.addView(sub, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

        // Optional 3-tile photo strip gathered from already-downloaded cards
        final List<String> coverImgs = collectExistingHeroImages(3);
        if (!coverImgs.isEmpty()) {
            final IosgramWrappedMoodboardView stripMb = new IosgramWrappedMoodboardView(ctx);
            stripMb.bind("HERO_STRIP", coverImgs.size(), coverImgs,
                Arrays.asList("#82C6FF", "#F3CA7E", "#D4A3FF"), pal.accentGold, darkTheme);
            hero.addView(stripMb, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
        }

        final LinearLayout secRow = new LinearLayout(ctx);
        secRow.setOrientation(LinearLayout.HORIZONTAL);
        secRow.setBaselineAligned(false);
        addStackedKeyValue(ctx, secRow, t("Сообщений", "Messages"), shortCountLabel(prepared.input.sentMessages), pal.accentGold);
        addStackedKeyValue(ctx, secRow, t("Активных дн.", "Active days"), String.valueOf(prepared.input.activeDays), pal.accentPine);
        addStackedKeyValue(ctx, secRow, t("Индекс", "Index"), prepared.summary.activityIndex + "/100", pal.accentIce);
        hero.addView(secRow, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 8));

        final LinearLayout secRow2 = new LinearLayout(ctx);
        secRow2.setOrientation(LinearLayout.HORIZONTAL);
        secRow2.setBaselineAligned(false);
        addStackedKeyValue(ctx, secRow2, t("Диалогов", "Chats"), shortCountLabel(prepared.input.totalDialogs), pal.accentCoral);
        addStackedKeyValue(ctx, secRow2, t("Слов", "Words"), shortCountLabel((int) Math.min(Integer.MAX_VALUE, prepared.input.wordsWritten)), 0xFFB8A9FF);
        addStackedKeyValue(ctx, secRow2, t("Серия", "Streak"), prepared.input.longestStreak + t(" дн.", " d"), pal.accentPine);
        hero.addView(secRow2, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0));

        stepCardHost.addView(hero, LayoutHelper.createLinear(-1, -2, 0, 8, 0, 10));

        // Second rich preview card: highlights, mood words, top artist & top peer
        final boolean hasHighlights = !prepared.narrative.coverHighlights.isEmpty() || !prepared.narrative.coverMoodWords.isEmpty()
            || !prepared.input.topArtists.isEmpty() || !prepared.summary.peers.isEmpty();
        if (hasHighlights) {
            final LinearLayout preview = makeGlassCard(ctx, 24, 18, 16);
            preview.addView(makeTv(ctx, t("В ЭТОМ ВЫПУСКЕ", "INSIDE THIS EDITION"), 10.5f, true, pal.accentIce),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
            for (String hl : prepared.narrative.coverHighlights) {
                final String rhl = IosgramWrappedCore.replacePeerPlaceholders(hl, prepared.summary, false);
                final LinearLayout hr = new LinearLayout(ctx);
                hr.setOrientation(LinearLayout.HORIZONTAL);
                hr.setGravity(Gravity.TOP);
                final View dot = new View(ctx);
                final GradientDrawable dg = new GradientDrawable();
                dg.setShape(GradientDrawable.OVAL);
                dg.setColor(pal.accentGold);
                dot.setBackground(dg);
                hr.addView(dot, LayoutHelper.createLinear(6, 6, 0, 7, 10, 0));
                final TextView htv = makeTv(ctx, rhl, 13.5f, false, pal.textPrimary);
                htv.setLineSpacing(dp(2), 1f);
                htv.setText(Emoji.replaceEmoji(rhl, htv.getPaint().getFontMetricsInt(), false));
                hr.addView(htv, LayoutHelper.createLinear(0, -2, 1f));
                preview.addView(hr, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 5));
            }
            if (!prepared.narrative.coverMoodWords.isEmpty()) {
                preview.addView(buildBubbleWrap(ctx, prepared.narrative.coverMoodWords, pal.accentIce),
                    LayoutHelper.createLinear(-1, -2, 0, 6, 0, 8));
            }
            if (!prepared.input.topArtists.isEmpty() || !prepared.summary.peers.isEmpty()) {
                final LinearLayout miniRow = new LinearLayout(ctx);
                miniRow.setOrientation(LinearLayout.HORIZONTAL);
                miniRow.setGravity(Gravity.CENTER_VERTICAL);
                if (!prepared.input.topArtists.isEmpty()) {
                    final String topArt = prepared.input.topArtists.get(0).label;
                    final LinearLayout pill = new LinearLayout(ctx);
                    pill.setOrientation(LinearLayout.HORIZONTAL);
                    pill.setGravity(Gravity.CENTER_VERTICAL);
                    pill.setPadding(dp(8), dp(6), dp(12), dp(6));
                    final GradientDrawable pbg = new GradientDrawable();
                    pbg.setCornerRadius(dp(18));
                    pbg.setColor(pal.pillTint);
                    pill.setBackground(pbg);
                    pill.addView(IosgramWrappedArtLoader.makeArtistAvatar(ctx, account, topArt, 28, pal.accentGold),
                        LayoutHelper.createLinear(28, 28, 0, 0, 8, 0));
                    final TextView atv = makeTv(ctx, topArt, 12.5f, true, pal.textPrimary);
                    atv.setMaxLines(1);
                    atv.setEllipsize(TextUtils.TruncateAt.END);
                    pill.addView(atv, LayoutHelper.createLinear(0, -2, 1f));
                    miniRow.addView(pill, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 6, 0));
                }
                if (!prepared.summary.peers.isEmpty()) {
                    final IosgramWrappedCore.PeerSummary ps0 = prepared.summary.peers.get(0);
                    final LinearLayout pill = new LinearLayout(ctx);
                    pill.setOrientation(LinearLayout.HORIZONTAL);
                    pill.setGravity(Gravity.CENTER_VERTICAL);
                    pill.setPadding(dp(8), dp(6), dp(12), dp(6));
                    final GradientDrawable pbg = new GradientDrawable();
                    pbg.setCornerRadius(dp(18));
                    pbg.setColor(pal.pillTint);
                    pill.setBackground(pbg);
                    final BackupImageView av = new BackupImageView(ctx);
                    av.setRoundRadius(dp(14));
                    final AvatarDrawable ad = new AvatarDrawable();
                    final TLGen_User u = MessagesController.getInstance(account).getUser(ps0.dialogId);
                    if (u != null) { ad.setInfo(account, u); av.setForUserOrChat(u, ad); }
                    else { ad.setInfo(ps0.dialogId, ps0.realName, null); av.setImageDrawable(ad); }
                    pill.addView(av, LayoutHelper.createLinear(28, 28, 0, 0, 8, 0));
                    final TextView ptv = makeTv(ctx, ps0.realName, 12.5f, true, pal.textPrimary);
                    ptv.setMaxLines(1);
                    ptv.setEllipsize(TextUtils.TruncateAt.END);
                    ptv.setText(Emoji.replaceEmoji(ps0.realName, ptv.getPaint().getFontMetricsInt(), false));
                    pill.addView(ptv, LayoutHelper.createLinear(0, -2, 1f));
                    miniRow.addView(pill, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 0, 0));
                }
                preview.addView(miniRow, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 4));
            }
            if (!TextUtils.isEmpty(prepared.input.accountAgeLabel)) {
                preview.addView(makeTv(ctx, t("В Telegram с ", "On Telegram since ") + prepared.input.accountAgeLabel, 11.5f, false, pal.textMuted),
                    LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));
            }
            stepCardHost.addView(preview, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
        }

        if (coverImgs.isEmpty()) {
            final LinearLayout noImg = makeGlassCard(ctx, 20, 16, 12);
            final LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            final TextView nt = makeTv(ctx, t("Фото-мудборды пока не загружены (ИИ уже готов)", "Moodboard photos not loaded yet (AI is ready)"),
                12.5f, false, pal.textSecondary);
            row.addView(nt, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 10, 0));
            row.addView(makePillButton(ctx, t("Загрузить фото", "Load Photos"), false, () -> openYearImagesOnly(targetYear)),
                LayoutHelper.createLinear(-2, 34));
            noImg.addView(row, LayoutHelper.createLinear(-1, -2));
            stepCardHost.addView(noImg, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
        }

        // Optional local-mode hint inviting user to attach a free ($0) API key
        if (!IosgramWrappedSecrets.hasAnyLlmKey()) {
            final LinearLayout hint = makeGlassCard(ctx, 22, 16, 14);
            final TextView ht = makeTv(ctx, t(
                "Собрано на устройстве. Подключите ИИ, чтобы получить более подробные тексты и подборку изображений.",
                "Built on-device. Connect AI for richer commentary and imagery."),
                13, false, pal.textSecondary);
            ht.setLineSpacing(dp(2), 1f);
            hint.addView(ht, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
            hint.addView(makePillButton(ctx, t("Настроить ИИ", "Configure AI"), false, () ->
                new IosgramWrappedSetupSheet(ctx, account, () -> {
                    if (IosgramWrappedSecrets.hasAnyLlmKey()) openYearAiOnly(targetYear);
                }).show()), LayoutHelper.createLinear(-2, 38));
            stepCardHost.addView(hint, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
        } else if (IosgramWrappedSecrets.isAiEnabled()
                && (prepared.narrative.sourceMode == null || !prepared.narrative.sourceMode.startsWith("ai_"))) {
            final String diag = IosgramWrappedSecrets.getLastAiDiag();
            final LinearLayout warn = makeGlassCard(ctx, 22, 16, 14);
            final String reason = TextUtils.isEmpty(diag)
                ? t("Ключ подключён, но последний запуск откатился в локальный режим.", "An AI key is set, but the last run fell back to local mode.")
                : (t("Ключ подключён, но ИИ не ответил — собрано локально.\nПричина: ", "AI key is set, but fell back to local mode.\nReason: ") + diag);
            final TextView wt = makeTv(ctx, reason, 12, false, pal.textSecondary);
            wt.setLineSpacing(dp(2), 1f);
            warn.addView(wt, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
            final LinearLayout btnRow = new LinearLayout(ctx);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            btnRow.addView(makePillButton(ctx, t("Повторить ИИ", "Retry AI"), true, () -> openYearAiOnly(targetYear)),
                LayoutHelper.createLinear(-2, 38, 0, 0, 8, 0));
            btnRow.addView(makePillButton(ctx, t("Настройки", "Settings"), false, () ->
                new IosgramWrappedSetupSheet(ctx, account, null).show()), LayoutHelper.createLinear(-2, 38));
            warn.addView(btnRow, LayoutHelper.createLinear(-1, -2));
            stepCardHost.addView(warn, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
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

        // Person header with real Telegram avatar + prominent shared phrases right below
        if (card.id.startsWith("person_")) {
            final String pid = card.id.substring("person_".length());
            final IosgramWrappedCore.PeerSummary ps = prepared.summary.peerById.get(pid);
            if (ps != null) {
                box.addView(buildPersonHeader(ctx, ps, resolvedTitle, resolvedSub, accent),
                    LayoutHelper.createLinear(-1, -2, 0, 4, 0, 12));
                if (!ps.sharedPhrases.isEmpty()) {
                    final LinearLayout phBox = new LinearLayout(ctx);
                    phBox.setOrientation(LinearLayout.VERTICAL);
                    phBox.setPadding(dp(12), dp(10), dp(12), dp(10));
                    final GradientDrawable phBg = new GradientDrawable();
                    phBg.setCornerRadius(dp(16));
                    phBg.setColor(pal.pillTint);
                    phBox.setBackground(phBg);
                    phBox.addView(makeTv(ctx, t("ОБЩИЕ ФРАЗЫ ГОДА", "SHARED PHRASES"), 11, true, accent),
                        LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
                    phBox.addView(buildBubbleWrap(ctx, ps.sharedPhrases, accent), LayoutHelper.createLinear(-1, -2));
                    box.addView(phBox, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
                }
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
            box.addView(wave, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
            if ("interest_timeline".equals(card.id)
                    && prepared.stats != null && prepared.stats.interestEvolution != null
                    && !prepared.stats.interestEvolution.topTopics.isEmpty()) {
                box.addView(makeTv(ctx, t("ТОП ТЕМ И КЛЮЧЕВЫЕ СЛОВА", "TOP TOPICS & KEYWORDS"), 11, true, accent),
                    LayoutHelper.createLinear(-1, -2, 0, 4, 0, 6));
                final List<IosgramWrappedTopics.TopicSummary> tts = prepared.stats.interestEvolution.topTopics;
                for (int i = 0; i < Math.min(6, tts.size()); i++) {
                    final IosgramWrappedTopics.TopicSummary ts = tts.get(i);
                    if (ts == null || ts.def == null) continue;
                    final String topicIcon = !TextUtils.isEmpty(ts.def.icon) ? (ts.def.icon + " ") : "";
                    final String lbl = topicIcon + IosgramWrappedCore.SummaryBuilder.topicTitleWithKeywords(ts.def.id, prepared.input, ru);
                    box.addView(buildScoreBarRow(ctx, lbl, Math.max(2, ts.sharePercent), i == 0 ? accent : pal.accentIce),
                        LayoutHelper.createLinear(-1, -2, 0, 3, 0, 3));
                }
            }
        } else if ("internet_persona".equals(card.id)) {
            final IosgramWrappedCardViews.PersonaRadarView radar = new IosgramWrappedCardViews.PersonaRadarView(ctx);
            radar.bind(prepared.summary.personaAxes, accent, darkTheme);
            box.addView(radar, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
        } else if ("social_orbits".equals(card.id)) {
            final List<IosgramWrappedCardViews.OrbitNode> gs = new ArrayList<>();
            for (IosgramWrappedCore.CountItem g : prepared.input.topGroups) {
                gs.add(new IosgramWrappedCardViews.OrbitNode(g.label, parseLongSafe(g.extra)));
            }
            final List<IosgramWrappedCardViews.OrbitNode> cs = new ArrayList<>();
            if (prepared.input.includeChannels) {
                for (IosgramWrappedCore.CountItem fc : prepared.input.favChannels) {
                    cs.add(new IosgramWrappedCardViews.OrbitNode(fc.label, parseLongSafe(fc.extra)));
                }
            }
            final IosgramWrappedCardViews.SocialOrbitsView orb = new IosgramWrappedCardViews.SocialOrbitsView(ctx);
            orb.bindWithAvatars(account, gs, cs, accent, darkTheme);
            box.addView(orb, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));

            // Compact legend with full untruncated names
            if (!gs.isEmpty() || !cs.isEmpty()) {
                final LinearLayout leg = new LinearLayout(ctx);
                leg.setOrientation(LinearLayout.VERTICAL);
                leg.setPadding(dp(12), dp(10), dp(12), dp(10));
                final GradientDrawable lbg = new GradientDrawable();
                lbg.setCornerRadius(dp(16));
                lbg.setColor(pal.pillTint);
                leg.setBackground(lbg);
                if (!gs.isEmpty()) {
                    leg.addView(makeTv(ctx, t("ГРУППЫ (ВНУТРЕННЯЯ ОРБИТА)", "GROUPS (INNER ORBIT)"), 10, true, 0xFF5AD4AC),
                        LayoutHelper.createLinear(-1, -2, 0, 0, 0, 3));
                    for (int i = 0; i < Math.min(4, gs.size()); i++) {
                        final TextView rowTv = makeTv(ctx, (i + 1) + ". " + gs.get(i).title, 12.5f, false, pal.textPrimary);
                        rowTv.setText(Emoji.replaceEmoji((i + 1) + ". " + gs.get(i).title, rowTv.getPaint().getFontMetricsInt(), false));
                        leg.addView(rowTv, LayoutHelper.createLinear(-1, -2, 0, 1, 0, 1));
                    }
                }
                if (!cs.isEmpty()) {
                    leg.addView(makeTv(ctx, t("КАНАЛЫ (ВНЕШНЯЯ ОРБИТА)", "CHANNELS (OUTER ORBIT)"), 10, true, 0xFFF3CA7E),
                        LayoutHelper.createLinear(-1, -2, 0, gs.isEmpty() ? 0 : 7, 0, 3));
                    for (int i = 0; i < Math.min(5, cs.size()); i++) {
                        final TextView rowTv = makeTv(ctx, (i + 1) + ". " + cs.get(i).title, 12.5f, false, pal.textPrimary);
                        rowTv.setText(Emoji.replaceEmoji((i + 1) + ". " + cs.get(i).title, rowTv.getPaint().getFontMetricsInt(), false));
                        leg.addView(rowTv, LayoutHelper.createLinear(-1, -2, 0, 1, 0, 1));
                    }
                }
                box.addView(leg, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
            }
            if (!prepared.input.ownChannels.isEmpty()) {
                final IosgramWrappedCore.CountItem oc = prepared.input.ownChannels.get(0);
                box.addView(makeTagChip(ctx, t("Свой канал: ", "Own channel: ") + oc.label + " (" + oc.count + ")", pal.accentGold),
                    LayoutHelper.createLinear(-2, -2, 0, 0, 0, 10));
            }
        } else if ("music_persona".equals(card.id)) {
            buildMusicCenterpiece(ctx, box, accent);
        } else if ("inner_language".equals(card.id)) {
            buildInnerLanguageCenterpiece(ctx, box, accent);
        } else if ("own_channel".equals(card.id) && !prepared.input.ownChannels.isEmpty()) {
            buildOwnChannelCenterpiece(ctx, box, accent);
        }

        // Dynamic Moodboard (when imageCount > 0; collapse cleanly into a compact refresh banner if 0 files downloaded)
        if (card.composition.imageCount > 0) {
            final List<String> paths = prepared.cardImagePaths.get(card.id);
            if (hasAnyExistingFile(paths)) {
                final IosgramWrappedMoodboardView mb = new IosgramWrappedMoodboardView(ctx);
                mb.bind(card.composition.layout, card.composition.imageCount, paths, card.palette, accent, darkTheme);
                mb.setOnSlotTapListener(slot -> openReplacePhotoDialog(card, slot));
                box.addView(mb, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
            } else {
                final LinearLayout emptyMb = new LinearLayout(ctx);
                emptyMb.setOrientation(LinearLayout.HORIZONTAL);
                emptyMb.setGravity(Gravity.CENTER_VERTICAL);
                emptyMb.setPadding(dp(12), dp(9), dp(10), dp(9));
                final GradientDrawable ebg = new GradientDrawable();
                ebg.setCornerRadius(dp(14));
                ebg.setColor(pal.pillTint);
                emptyMb.setBackground(ebg);
                final TextView et = makeTv(ctx, t("Фото не загружены — можно обновить отдельно от ИИ", "Photos not loaded — refresh separately from AI"),
                    12, false, pal.textMuted);
                emptyMb.addView(et, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));
                emptyMb.addView(makePillButton(ctx, t("Обновить фото", "Refresh Photos"), false, () -> openYearImagesOnly(targetYear)),
                    LayoutHelper.createLinear(-2, 32));
                box.addView(emptyMb, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
            }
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

        // Vibe pill (for person_pK, own_channel & typology cards — wrap up to 2 lines so it never clips)
        if (!TextUtils.isEmpty(card.vibe)) {
            final String rv = IosgramWrappedCore.replacePeerPlaceholders(card.vibe, prepared.summary, anonymizeExport);
            final TextView vibeChip = makeTagChip(ctx, t("Вайб: ", "Vibe: ") + rv, accent);
            vibeChip.setSingleLine(false);
            vibeChip.setMaxLines(2);
            vibeChip.setLineSpacing(dp(1.5f), 1f);
            vibeChip.setPadding(dp(11), dp(6), dp(11), dp(6));
            box.addView(vibeChip, LayoutHelper.createLinear(-2, -2, 0, 0, 0, 10));
        }

        // Body editorial copy
        final TextView bodyTv = makeTv(ctx, resolvedBody, 15, false, pal.textSecondary);
        bodyTv.setLineSpacing(dp(3), 1f);
        bodyTv.setText(Emoji.replaceEmoji(resolvedBody, bodyTv.getPaint().getFontMetricsInt(), false));
        box.addView(bodyTv, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 12));

        // Typology / New Year vibe facets (2-column glass tile grid)
        if (!card.facets.isEmpty()) {
            final LinearLayout fGrid = new LinearLayout(ctx);
            fGrid.setOrientation(LinearLayout.VERTICAL);
            final int nF = card.facets.size();
            for (int i = 0; i < nF; i += 2) {
                final LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setBaselineAligned(false);
                final boolean singleLast = (i + 1 >= nF);
                for (int k = 0; k < (singleLast ? 1 : 2); k++) {
                    final IosgramWrappedNarrative.FacetItem fi = card.facets.get(i + k);
                    final LinearLayout tile = new LinearLayout(ctx);
                    tile.setOrientation(LinearLayout.VERTICAL);
                    tile.setPadding(dp(11), dp(9), dp(11), dp(9));
                    final GradientDrawable tbg = new GradientDrawable();
                    tbg.setCornerRadius(dp(15));
                    tbg.setColor(pal.pillTint);
                    tbg.setStroke(dp(1), pal.cardSpecularRim);
                    tile.setBackground(tbg);
                    final String lbl = (TextUtils.isEmpty(fi.emoji) ? "" : (fi.emoji + " "))
                        + IosgramWrappedCore.replacePeerPlaceholders(fi.label, prepared.summary, anonymizeExport).toUpperCase(Locale.ROOT);
                    final TextView ltv = makeTv(ctx, lbl, 9.5f, true, accent);
                    ltv.setText(Emoji.replaceEmoji(lbl, ltv.getPaint().getFontMetricsInt(), false));
                    tile.addView(ltv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 3));
                    final String val = IosgramWrappedCore.replacePeerPlaceholders(fi.value, prepared.summary, anonymizeExport);
                    final TextView vtv = makeTv(ctx, val, 13.5f, true, pal.textPrimary);
                    vtv.setLineSpacing(dp(1.2f), 1f);
                    vtv.setText(Emoji.replaceEmoji(val, vtv.getPaint().getFontMetricsInt(), false));
                    tile.addView(vtv, LayoutHelper.createLinear(-1, -2));
                    if (!TextUtils.isEmpty(fi.detail)) {
                        final String det = IosgramWrappedCore.replacePeerPlaceholders(fi.detail, prepared.summary, anonymizeExport);
                        final TextView dtv = makeTv(ctx, det, 11, false, pal.textMuted);
                        dtv.setLineSpacing(dp(1f), 1f);
                        dtv.setText(Emoji.replaceEmoji(det, dtv.getPaint().getFontMetricsInt(), false));
                        tile.addView(dtv, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
                    }
                    row.addView(tile, singleLast
                        ? LayoutHelper.createLinear(-1, -2)
                        : LayoutHelper.createLinear(0, -1, 1f, k == 0 ? 0 : 4, 0, k == 0 ? 4 : 0, 0));
                }
                fGrid.addView(row, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
            }
            box.addView(fGrid, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
        }

        // Concrete discussed topics & local inside jokes (person_pK / own_channel)
        if (!card.specificTopics.isEmpty()) {
            final LinearLayout tBox = new LinearLayout(ctx);
            tBox.setOrientation(LinearLayout.VERTICAL);
            tBox.setPadding(dp(12), dp(10), dp(12), dp(10));
            final GradientDrawable tBg = new GradientDrawable();
            tBg.setCornerRadius(dp(16));
            tBg.setColor(pal.pillTint);
            tBox.setBackground(tBg);
            tBox.addView(makeTv(ctx, "own_channel".equals(card.id)
                ? t("ОСНОВНЫЕ ТЕМЫ ПОСТОВ", "MAIN POST TOPICS")
                : t("ЧТО ОБСУЖДАЛИ ЧАЩЕ ВСЕГО", "MOST DISCUSSED TOPICS"), 10.5f, true, accent),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
            for (String st : card.specificTopics) {
                final String rst = IosgramWrappedCore.replacePeerPlaceholders(st, prepared.summary, false);
                final LinearLayout r = new LinearLayout(ctx);
                r.setOrientation(LinearLayout.HORIZONTAL);
                r.setGravity(Gravity.TOP);
                final View d = new View(ctx);
                final GradientDrawable dg = new GradientDrawable();
                dg.setShape(GradientDrawable.OVAL);
                dg.setColor(accent);
                d.setBackground(dg);
                r.addView(d, LayoutHelper.createLinear(6, 6, 0, 7, 10, 0));
                final TextView tv = makeTv(ctx, rst, 13.5f, false, pal.textPrimary);
                tv.setLineSpacing(dp(1.5f), 1f);
                tv.setText(Emoji.replaceEmoji(rst, tv.getPaint().getFontMetricsInt(), false));
                r.addView(tv, LayoutHelper.createLinear(0, -2, 1f));
                tBox.addView(r, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 3));
            }
            box.addView(tBox, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
        }

        if (!card.insideJokes.isEmpty()) {
            final LinearLayout jBox = new LinearLayout(ctx);
            jBox.setOrientation(LinearLayout.VERTICAL);
            jBox.setPadding(dp(12), dp(10), dp(12), dp(10));
            final GradientDrawable jBg = new GradientDrawable();
            jBg.setCornerRadius(dp(16));
            jBg.setColor(Color.argb(darkTheme ? 38 : 24, Color.red(pal.accentGold), Color.green(pal.accentGold), Color.blue(pal.accentGold)));
            jBox.setBackground(jBg);
            jBox.addView(makeTv(ctx, t("ЛОКАЛЬНЫЕ ШУТКИ И МЕМЫ", "INSIDE JOKES & RUNNING GAGS"), 10.5f, true, pal.accentGold),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
            for (String jk : card.insideJokes) {
                final String rjk = IosgramWrappedCore.wrapQuotes(
                    IosgramWrappedCore.replacePeerPlaceholders(jk, prepared.summary, anonymizeExport),
                    IosgramConfig.isRussian());
                final TextView tv = makeTv(ctx, rjk, 13.5f, false, pal.textPrimary);
                tv.setLineSpacing(dp(2), 1f);
                tv.setText(Emoji.replaceEmoji(rjk, tv.getPaint().getFontMetricsInt(), false));
                jBox.addView(tv, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 4));
            }
            box.addView(jBox, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
        }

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
        final TLGen_User user = MessagesController.getInstance(account).getUser(ps.dialogId);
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
        nm.setText(Emoji.replaceEmoji(title, nm.getPaint().getFontMetricsInt(), false));
        col.addView(nm, LayoutHelper.createLinear(-1, -2));
        final TextView subTv = makeTv(ctx, sub, 13, false, pal.textSecondary);
        subTv.setText(Emoji.replaceEmoji(sub, subTv.getPaint().getFontMetricsInt(), false));
        col.addView(subTv, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
        if ("outgoing_only".equals(ps.scope)) {
            col.addView(makeTagChip(ctx, t("только исходящие", "outgoing only"), pal.textMuted),
                LayoutHelper.createLinear(-2, -2, 0, 4, 0, 0));
        }
        top.addView(col, LayoutHelper.createLinear(0, -2, 1f));
        wrap.addView(top, LayoutHelper.createLinear(-1, -2));

        // Compatibility badge & sub-metrics from IosgramWrappedStore.CompatInfo
        final IosgramWrappedStore.CompatInfo compat = findCompatFor(ps.dialogId);
        if (compat != null) {
            final LinearLayout cRow = new LinearLayout(ctx);
            cRow.setOrientation(LinearLayout.VERTICAL);
            cRow.setPadding(dp(12), dp(9), dp(12), dp(9));
            final GradientDrawable cBg = new GradientDrawable();
            cBg.setCornerRadius(dp(14));
            cBg.setColor(Color.argb(darkTheme ? 36 : 24, Color.red(accent), Color.green(accent), Color.blue(accent)));
            cRow.setBackground(cBg);
            final LinearLayout head = new LinearLayout(ctx);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(makeTv(ctx, t("Совместимость", "Compatibility"), 12, true, pal.textPrimary),
                LayoutHelper.createLinear(0, -2, 1f));
            final TextView sc = makeTv(ctx, compat.score + "%", 16, true, accent);
            sc.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
            head.addView(sc, LayoutHelper.createLinear(-2, -2));
            cRow.addView(head, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));
            final String breakdown = t("Взаимность ", "Reciprocity ") + compat.reciprocity + "%, "
                + t("Ритм ", "Rhythm ") + compat.rhythm + "%, "
                + t("Стабильность ", "Consistency ") + compat.consistency + "%, "
                + t("Эмоции ", "Emotion ") + compat.emotion + "%";
            cRow.addView(makeTv(ctx, breakdown, 11, false, pal.textSecondary), LayoutHelper.createLinear(-1, -2));
            wrap.addView(cRow, LayoutHelper.createLinear(-1, -2, 0, 10, 0, 0));
        }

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
            wrap.addView(makeTv(ctx, t("Ты: ", "You: ") + myPct + "%  —  " + t("В ответ: ", "Reply: ") + (100 - myPct) + "%",
                11, false, pal.textMuted), LayoutHelper.createLinear(-1, -2));
        }
        return wrap;
    }

    private void buildMusicCenterpiece(Context ctx, LinearLayout box, int accent) {
        previewPlayBtns.clear();
        previewProgressBars.clear();

        // Hero 3-vinyl display stand (top-3 artists with cover art inside grooved discs)
        final LinearLayout hero = new LinearLayout(ctx);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);

        final List<String> top3Names = new ArrayList<>();
        for (int i = 0; i < Math.min(3, prepared.input.topArtists.size()); i++) {
            top3Names.add(prepared.input.topArtists.get(i).label);
        }
        final IosgramWrappedCardViews.VinylStandView stand = new IosgramWrappedCardViews.VinylStandView(ctx);
        stand.configure(top3Names, accent, darkTheme);
        for (int i = 0; i < top3Names.size(); i++) {
            final int slotIdx = i;
            IosgramWrappedArtLoader.fetchArtistBitmapAsync(account, top3Names.get(i), dp(slotIdx == 0 ? 110 : 88), bmp -> {
                if (!dismissed && bmp != null) stand.setCover(slotIdx, bmp);
            });
        }
        previewActiveVinyl = stand;
        hero.addView(stand, LayoutHelper.createLinear(-1, 178, Gravity.CENTER_HORIZONTAL, 0, 2, 0, 12));

        if (!prepared.input.topArtists.isEmpty()) {
            final LinearLayout artistsCol = new LinearLayout(ctx);
            artistsCol.setOrientation(LinearLayout.VERTICAL);
            artistsCol.addView(makeTv(ctx, t("ТОП АРТИСТОВ", "TOP ARTISTS"), 10.5f, true, accent),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
            for (int i = 0; i < Math.min(4, prepared.input.topArtists.size()); i++) {
                final IosgramWrappedCore.CountItem a = prepared.input.topArtists.get(i);
                final LinearLayout ar = new LinearLayout(ctx);
                ar.setOrientation(LinearLayout.HORIZONTAL);
                ar.setGravity(Gravity.CENTER_VERTICAL);
                final View av = IosgramWrappedArtLoader.makeArtistAvatar(ctx, account, a.label, 42, accent);
                ar.addView(av, LayoutHelper.createLinear(42, 42, 0, 0, 12, 0));
                final TextView an = makeTv(ctx, (i + 1) + ". " + a.label, 15.5f, true, pal.textPrimary);
                an.setText(Emoji.replaceEmoji((i + 1) + ". " + a.label, an.getPaint().getFontMetricsInt(), false));
                ar.addView(an, LayoutHelper.createLinear(0, -2, 1f));
                artistsCol.addView(ar, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 4));
            }
            hero.addView(artistsCol, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));
        }
        box.addView(hero, LayoutHelper.createLinear(-1, -2));

        // Top tracks (up to 5) with larger covers and inline 30s preview / local playback
        if (prepared.stats != null && prepared.stats.musicSummary != null) {
            final List<IosgramWrappedMusic.TrackRank> tracks = prepared.stats.musicSummary.topTracks;
            if (!tracks.isEmpty()) {
                box.addView(makeTv(ctx, t("ТОП ТРЕКОВ — НАЖМИ, ЧТОБЫ ПОСЛУШАТЬ", "TOP TRACKS — TAP TO PREVIEW"), 10.5f, true, accent),
                    LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
            }
            final boolean ru = IosgramConfig.isRussian();
            for (int i = 0; i < Math.min(5, tracks.size()); i++) {
                final IosgramWrappedMusic.TrackRank tr = tracks.get(i);
                final String tKey = ((tr.artist != null ? tr.artist : "") + "|" + (tr.title != null ? tr.title : "") + "|" + i).toLowerCase(Locale.ROOT);

                final LinearLayout cardRow = new LinearLayout(ctx);
                cardRow.setOrientation(LinearLayout.VERTICAL);
                cardRow.setPadding(dp(10), dp(10), dp(10), dp(8));
                final GradientDrawable rbg = new GradientDrawable();
                rbg.setCornerRadius(dp(16));
                rbg.setColor(pal.pillTint);
                cardRow.setBackground(rbg);

                final LinearLayout tRow = new LinearLayout(ctx);
                tRow.setOrientation(LinearLayout.HORIZONTAL);
                tRow.setGravity(Gravity.CENTER_VERTICAL);

                final View cov = IosgramWrappedArtLoader.makeTrackCover(ctx, account, tr.artist, tr.title, 56, 12f);
                tRow.addView(cov, LayoutHelper.createLinear(56, 56, 0, 0, 12, 0));

                final LinearLayout tc = new LinearLayout(ctx);
                tc.setOrientation(LinearLayout.VERTICAL);
                final TextView tt = makeTv(ctx, tr.title, 15.5f, true, pal.textPrimary);
                tt.setSingleLine(true);
                tt.setEllipsize(TextUtils.TruncateAt.END);
                tt.setText(Emoji.replaceEmoji(tr.title != null ? tr.title : "", tt.getPaint().getFontMetricsInt(), false));
                tc.addView(tt, LayoutHelper.createLinear(-1, -2));
                final TextView ta = makeTv(ctx, tr.artistOrSource(ru), 13, false, pal.textMuted);
                ta.setSingleLine(true);
                ta.setEllipsize(TextUtils.TruncateAt.END);
                tc.addView(ta, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
                tRow.addView(tc, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));

                final ImageView playBtn = new ImageView(ctx);
                playBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                playBtn.setPadding(dp(9), dp(9), dp(9), dp(9));
                final GradientDrawable pbg = new GradientDrawable();
                pbg.setShape(GradientDrawable.OVAL);
                pbg.setColor(Color.argb(darkTheme ? 66 : 42, Color.red(accent), Color.green(accent), Color.blue(accent)));
                playBtn.setBackground(pbg);
                setTintedVector(playBtn, R.drawable.ios_globalmusicplayer_play, pal.textPrimary);
                playBtn.setContentDescription(t("Воспроизвести отрывок", "Play preview"));
                tRow.addView(playBtn, LayoutHelper.createLinear(38, 38));
                previewPlayBtns.put(tKey, playBtn);

                cardRow.addView(tRow, LayoutHelper.createLinear(-1, -2));

                // Subtle playback progress track
                final FrameLayout pTrack = new FrameLayout(ctx);
                final GradientDrawable ptBg = new GradientDrawable();
                ptBg.setCornerRadius(dp(2));
                ptBg.setColor(pal.barTrack);
                pTrack.setBackground(ptBg);
                final View pFill = new View(ctx);
                final GradientDrawable pfBg = new GradientDrawable();
                pfBg.setCornerRadius(dp(2));
                pfBg.setColor(accent);
                pFill.setBackground(pfBg);
                pTrack.addView(pFill, new FrameLayout.LayoutParams(0, dp(3)));
                previewProgressBars.put(tKey, pFill);
                cardRow.addView(pTrack, LayoutHelper.createLinear(-1, 3, 0, 8, 0, 0));

                final View.OnClickListener click = v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    toggleTrackPreview(tKey, tr.artist, tr.title);
                };
                playBtn.setOnClickListener(click);
                cardRow.setOnClickListener(click);
                box.addView(cardRow, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 4));
            }
        }
    }

    private void toggleTrackPreview(String key, String artist, String title) {
        if (key == null) return;
        // Toggle pause/resume on the currently playing track
        if (key.equals(previewTrackKey) && previewPlayer != null) {
            try {
                if (previewPlayer.isPlaying()) {
                    previewPlayer.pause();
                    AndroidUtilities.cancelRunOnUIThread(previewTicker);
                    final ImageView btn = previewPlayBtns.get(key);
                    if (btn != null) setTintedVector(btn, R.drawable.ios_globalmusicplayer_play, pal.textPrimary);
                    if (previewActiveVinyl != null) previewActiveVinyl.setSpinning(false);
                } else {
                    previewPlayer.start();
                    final ImageView btn = previewPlayBtns.get(key);
                    if (btn != null) setTintedVector(btn, R.drawable.ios_globalmusicplayer_pause, pal.textPrimary);
                    if (previewActiveVinyl != null) previewActiveVinyl.setSpinning(true);
                    AndroidUtilities.runOnUIThread(previewTicker, 200);
                }
            } catch (Throwable ignore) {
                stopTrackPreview();
            }
            return;
        }
        if (key.equals(previewLoadingKey)) {
            stopTrackPreview();
            return;
        }

        stopTrackPreview();
        previewLoadingKey = key;
        final ImageView btn = previewPlayBtns.get(key);
        if (btn != null) {
            final IosActivityIndicatorDrawable ind = new IosActivityIndicatorDrawable(dp(18));
            ind.setColor(pal.textPrimary);
            btn.setImageDrawable(ind);
        }

        IosgramWrappedArtLoader.resolveTrackPreviewAsync(account, artist, title, filePath -> {
            if (dismissed || !key.equals(previewLoadingKey)) return;
            previewLoadingKey = null;
            if (TextUtils.isEmpty(filePath)) {
                final ImageView b = previewPlayBtns.get(key);
                if (b != null) setTintedVector(b, R.drawable.ios_globalmusicplayer_play, pal.textPrimary);
                Toast.makeText(getContext(), t("Отрывок недоступен для этого трека", "Preview unavailable for this track"), Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                // Pause active Telegram audio playback cleanly if running
                final MessageObject curMsg = MediaController.getInstance().getPlayingMessageObject();
                if (curMsg != null && !MediaController.getInstance().isMessagePaused()) {
                    MediaController.getInstance().pauseMessage(curMsg);
                }
            } catch (Throwable ignore) {}

            try {
                final MediaPlayer mp = new MediaPlayer();
                mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
                if (filePath.startsWith("http://") || filePath.startsWith("https://")) {
                    final java.util.Map<String, String> hdrs = IosgramWrappedArtLoader.getPreviewHeaders(filePath);
                    if (hdrs != null && !hdrs.isEmpty()) {
                        mp.setDataSource(getContext(), android.net.Uri.parse(filePath), hdrs);
                    } else {
                        mp.setDataSource(filePath);
                    }
                } else {
                    mp.setDataSource(filePath);
                }
                mp.setOnCompletionListener(p -> stopTrackPreview());
                mp.setOnErrorListener((p, w, e) -> {
                    stopTrackPreview();
                    if (!dismissed) {
                        Toast.makeText(getContext(), t("Не удалось воспроизвести отрывок", "Could not play preview"), Toast.LENGTH_SHORT).show();
                    }
                    return true;
                });
                mp.setOnPreparedListener(p -> {
                    if (dismissed || previewPlayer != p) {
                        try { p.release(); } catch (Throwable ignore) {}
                        return;
                    }
                    try {
                        p.start();
                        final ImageView b = previewPlayBtns.get(key);
                        if (b != null) setTintedVector(b, R.drawable.ios_globalmusicplayer_pause, pal.textPrimary);
                        if (previewActiveVinyl != null) previewActiveVinyl.setSpinning(true);
                        AndroidUtilities.runOnUIThread(previewTicker, 200);
                    } catch (Throwable ignore) {
                        stopTrackPreview();
                    }
                });
                previewPlayer = mp;
                previewTrackKey = key;
                mp.prepareAsync();
            } catch (Throwable t) {
                stopTrackPreview();
                Toast.makeText(getContext(), t("Не удалось воспроизвести отрывок", "Could not play preview"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void stopTrackPreview() {
        AndroidUtilities.cancelRunOnUIThread(previewTicker);
        previewLoadingKey = null;
        if (previewPlayer != null) {
            try {
                if (previewPlayer.isPlaying()) previewPlayer.stop();
            } catch (Throwable ignore) {}
            try { previewPlayer.release(); } catch (Throwable ignore) {}
            previewPlayer = null;
        }
        if (previewTrackKey != null) {
            final ImageView b = previewPlayBtns.get(previewTrackKey);
            if (b != null) setTintedVector(b, R.drawable.ios_globalmusicplayer_play, pal != null ? pal.textPrimary : 0xFFF8FAFC);
            final View bar = previewProgressBars.get(previewTrackKey);
            if (bar != null) {
                final ViewGroup.LayoutParams lp = bar.getLayoutParams();
                lp.width = 0;
                bar.setLayoutParams(lp);
            }
            previewTrackKey = null;
        }
        if (previewActiveVinyl != null) {
            previewActiveVinyl.setSpinning(false);
        }
    }

    private void buildInnerLanguageCenterpiece(Context ctx, LinearLayout box, int accent) {
        // Top sticker + up to 6 emoji medallions (horizontally scrollable with fading edge)
        final HorizontalScrollView stripHsv = new HorizontalScrollView(ctx);
        stripHsv.setHorizontalScrollBarEnabled(false);
        stripHsv.setHorizontalFadingEdgeEnabled(true);
        stripHsv.setFadingEdgeLength(dp(16));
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
        int emShown = 0;
        for (int i = 0; i < prepared.input.topEmoji.size() && emShown < 6; i++) {
            final IosgramWrappedCore.CountItem em = prepared.input.topEmoji.get(i);
            if (em == null || TextUtils.isEmpty(em.label) || "\uFE0F".equals(em.label) || "\u200D".equals(em.label)) continue;
            strip.addView(makeEmojiMedallion(ctx, em.label, em.count), LayoutHelper.createLinear(54, 58, 0, 0, 8, 0));
            emShown++;
        }
        if (strip.getChildCount() > 0) {
            stripHsv.addView(strip);
            box.addView(stripHsv, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 12));
        }

        final int denom = Math.max(1, prepared.input.sentMessages);
        box.addView(buildScoreBarRow(ctx, t("Со строчной буквы", "Lowercase starts"), IosgramWrappedCore.SummaryBuilder.pct(prepared.input.lowercaseMsgs, denom), accent),
            LayoutHelper.createLinear(-1, -2, 0, 2, 0, 2));
        box.addView(buildScoreBarRow(ctx, t("Короткие (≤14 симв.)", "Short lines (≤14 chars)"), IosgramWrappedCore.SummaryBuilder.pct(prepared.input.shortMsgs, denom), pal.accentPine),
            LayoutHelper.createLinear(-1, -2, 0, 2, 0, 2));
        box.addView(buildScoreBarRow(ctx, t("Сериями подряд", "Rapid bursts"), IosgramWrappedCore.SummaryBuilder.pct(prepared.input.burstMsgs, denom), pal.accentGold),
            LayoutHelper.createLinear(-1, -2, 0, 2, 0, 10));

        if (prepared.input.includePhrases && !prepared.input.topPhrases.isEmpty()) {
            final List<String> ph = new ArrayList<>();
            for (int i = 0; i < prepared.input.topPhrases.size() && ph.size() < 8; i++) {
                final String lbl = prepared.input.topPhrases.get(i).label;
                if (!IosgramWrappedEntities.isGenericStopPhrase(lbl)) ph.add(lbl);
            }
            if (!ph.isEmpty()) {
                box.addView(makeTv(ctx, t("ЛЮБИМЫЕ ПОВТОРЫ", "SIGNATURE PHRASES"), 10.5f, true, accent),
                    LayoutHelper.createLinear(-1, -2, 0, 2, 0, 6));
                box.addView(buildBubbleWrap(ctx, ph, accent), LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
            }
        }

        // Automatically selected top-3 quotes of the year (AI-picked when available, deterministic fallback offline)
        final List<IosgramWrappedV3Store.UserQuote> quotes = IosgramWrappedV3Store.getInstance(account).loadUserQuotes(targetYear);
        final LinearLayout qSection = new LinearLayout(ctx);
        qSection.setOrientation(LinearLayout.VERTICAL);
        qSection.setPadding(dp(14), dp(12), dp(14), dp(12));
        final GradientDrawable qBg = new GradientDrawable();
        qBg.setCornerRadius(dp(18));
        qBg.setColor(pal.pillTint);
        qSection.setBackground(qBg);
        final boolean isAiQuotes = prepared.narrative != null && !prepared.narrative.topQuotes.isEmpty();
        qSection.addView(makeTv(ctx, isAiQuotes
            ? t("ТОП-3 ЦИТАТЫ ГОДА", "TOP 3 QUOTES OF THE YEAR")
            : t("ТОП-3 ЦИТАТЫ ГОДА", "TOP 3 QUOTES OF THE YEAR"), 10.5f, true, accent),
            LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
        if (quotes.isEmpty()) {
            qSection.addView(makeTv(ctx, t(
                "Подборка лучших сообщений появится автоматически после обновления ИИ.",
                "Your top 3 standout messages will be selected automatically on the next AI refresh."),
                12.5f, false, pal.textSecondary), LayoutHelper.createLinear(-1, -2, 0, 0, 0, 2));
        } else {
            final SimpleDateFormat df = new SimpleDateFormat("d MMM", IosgramConfig.isRussian() ? new Locale("ru") : Locale.US);
            for (int i = 0; i < Math.min(3, quotes.size()); i++) {
                final IosgramWrappedV3Store.UserQuote q = quotes.get(i);
                final LinearLayout qc = new LinearLayout(ctx);
                qc.setOrientation(LinearLayout.VERTICAL);
                qc.setPadding(dp(12), dp(9), dp(12), dp(9));
                final GradientDrawable qcBg = new GradientDrawable();
                qcBg.setCornerRadius(dp(14));
                qcBg.setColor(i == 0
                    ? Color.argb(darkTheme ? 48 : 30, Color.red(accent), Color.green(accent), Color.blue(accent))
                    : (darkTheme ? 0x1AFFFFFF : 0x55FFFFFF));
                qc.setBackground(qcBg);
                final String badgeTxt = (i == 0 ? t("ФРАЗА ГОДА #1", "QUOTE OF THE YEAR #1") : ("#" + (i + 1)))
                    + (!TextUtils.isEmpty(q.tag) && !"ai".equals(q.tag) && !"auto".equals(q.tag)
                        && !"first".equals(q.tag) && !"longest".equals(q.tag)
                        ? (", " + q.tag.toUpperCase(Locale.ROOT)) : "");
                qc.addView(makeTv(ctx, badgeTxt, 9.5f, true, i == 0 ? accent : pal.textMuted),
                    LayoutHelper.createLinear(-1, -2, 0, 0, 0, 3));
                final String qWrapped = IosgramWrappedCore.wrapQuotes(q.text, IosgramConfig.isRussian());
                final TextView qt = makeTv(ctx, qWrapped, i == 0 ? 14.5f : 13f, i == 0, pal.textPrimary);
                qt.setText(Emoji.replaceEmoji(qWrapped, qt.getPaint().getFontMetricsInt(), false));
                qt.setLineSpacing(dp(2), 1f);
                qc.addView(qt, LayoutHelper.createLinear(-1, -2));
                final StringBuilder meta = new StringBuilder();
                if (!anonymizeExport && !q.chat.isEmpty()) meta.append(q.chat);
                if (q.dateSec > 0) {
                    if (meta.length() > 0) meta.append(", ");
                    meta.append(df.format(new Date(q.dateSec * 1000L)));
                }
                if (meta.length() > 0) {
                    final TextView mt = makeTv(ctx, meta.toString(), 10.5f, false, pal.textMuted);
                    mt.setText(Emoji.replaceEmoji(meta.toString(), mt.getPaint().getFontMetricsInt(), false));
                    qc.addView(mt, LayoutHelper.createLinear(-1, -2, 0, 3, 0, 0));
                }
                qSection.addView(qc, LayoutHelper.createLinear(-1, -2, 0, 0, 0, i < 2 ? 7 : 0));
            }
        }
        box.addView(qSection, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
    }

    private void buildOwnChannelCenterpiece(Context ctx, LinearLayout box, int accent) {
        final IosgramWrappedCore.CountItem oc = prepared.input.ownChannels.get(0);
        long views = 0L;
        long reacts = 0L;
        if (oc.extra != null && oc.extra.contains("|")) {
            final String[] pts = oc.extra.split("\\|");
            if (pts.length >= 2) {
                views = parseLongSafe(pts[0]);
                reacts = parseLongSafe(pts[1]);
            }
        }
        final LinearLayout statsRow = new LinearLayout(ctx);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.setBaselineAligned(false);
        addStackedKeyValue(ctx, statsRow, t("Постов", "Posts"), String.valueOf(oc.count), accent);
        addStackedKeyValue(ctx, statsRow, t("Просмотров", "Views"), shortCountLabel((int) Math.min(Integer.MAX_VALUE, views)), pal.accentIce);
        addStackedKeyValue(ctx, statsRow, t("Реакций", "Reactions"), shortCountLabel((int) Math.min(Integer.MAX_VALUE, reacts)), pal.accentCoral);
        box.addView(statsRow, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 12));

        if (!prepared.input.ownChannelWords.isEmpty()) {
            final List<String> cw = new ArrayList<>();
            for (int i = 0; i < Math.min(8, prepared.input.ownChannelWords.size()); i++) {
                cw.add(prepared.input.ownChannelWords.get(i).label);
            }
            box.addView(makeTv(ctx, t("ЧАСТЫЕ СЛОВА В КАНАЛЕ", "TOP CHANNEL WORDS"), 10.5f, true, accent),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
            box.addView(buildBubbleWrap(ctx, cw, accent), LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
        }

        if (!TextUtils.isEmpty(prepared.input.ownChannelBestPost)) {
            final LinearLayout bp = new LinearLayout(ctx);
            bp.setOrientation(LinearLayout.VERTICAL);
            bp.setPadding(dp(12), dp(10), dp(12), dp(10));
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(16));
            bg.setColor(pal.pillTint);
            bp.setBackground(bg);
            bp.addView(makeTv(ctx, t("ЗАМЕТНЫЙ ПОСТ ГОДА", "STANDOUT POST"), 10f, true, accent),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));
            final String txt = IosgramWrappedCore.wrapQuotes(prepared.input.ownChannelBestPost, IosgramConfig.isRussian());
            final TextView tv = makeTv(ctx, txt, 13.5f, false, pal.textPrimary);
            tv.setLineSpacing(dp(2), 1f);
            tv.setText(Emoji.replaceEmoji(txt, tv.getPaint().getFontMetricsInt(), false));
            bp.addView(tv, LayoutHelper.createLinear(-1, -2));
            box.addView(bp, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
        }
    }

    private static boolean hasAnyExistingFile(List<String> paths) {
        if (paths == null || paths.isEmpty()) return false;
        for (String p : paths) {
            if (!TextUtils.isEmpty(p)) {
                final File f = new File(p);
                if (f.exists() && f.length() > 128) return true;
            }
        }
        return false;
    }

    private List<String> collectExistingHeroImages(int limit) {
        final List<String> out = new ArrayList<>();
        if (prepared == null || prepared.cardImagePaths == null) return out;
        final String[] order = new String[]{"aesthetic_core", "decade", "culture_shelf", "life_seasons", "music_persona"};
        for (String cid : order) {
            final List<String> ips = prepared.cardImagePaths.get(cid);
            if (ips == null) continue;
            for (String ip : ips) {
                if (!TextUtils.isEmpty(ip)) {
                    final File f = new File(ip);
                    if (f.exists() && f.length() > 128 && !out.contains(ip)) {
                        out.add(ip);
                        if (out.size() >= limit) return out;
                    }
                }
            }
        }
        for (List<String> ips : prepared.cardImagePaths.values()) {
            if (ips == null) continue;
            for (String ip : ips) {
                if (!TextUtils.isEmpty(ip)) {
                    final File f = new File(ip);
                    if (f.exists() && f.length() > 128 && !out.contains(ip)) {
                        out.add(ip);
                        if (out.size() >= limit) return out;
                    }
                }
            }
        }
        return out;
    }

    // ---- Compatibility Ranking Slide (from IosgramWrappedStore.CompatInfo) --------------------

    private void buildCompatSlide(Context ctx) {
        if (prepared == null || prepared.stats == null || prepared.stats.compatibility.isEmpty()) {
            goSlide(1);
            return;
        }
        final LinearLayout box = makeGlassCard(ctx, 28, 20, 22);
        box.addView(makeTv(ctx, t("РЕЙТИНГ СОВМЕСТИМОСТИ", "COMPATIBILITY RANKING"), 11, true, pal.accentCoral),
            LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));
        final String cTitle = (prepared.narrative != null && !TextUtils.isEmpty(prepared.narrative.compatTitle))
            ? prepared.narrative.compatTitle : t("На одной волне", "On the Same Wavelength");
        final TextView ttl = makeTv(ctx, cTitle, 28, true, pal.textPrimary);
        ttl.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
        box.addView(ttl, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
        final String cSub = (prepared.narrative != null && !TextUtils.isEmpty(prepared.narrative.compatSubtitle))
            ? IosgramWrappedCore.replacePeerPlaceholders(prepared.narrative.compatSubtitle, prepared.summary, anonymizeExport)
            : t("С кем в " + targetYear + " лучше всего совпали ритм онлайна, баланс диалога 50/50 и живость общения.",
                "Who matched your active hours, 50/50 balance, and energy best in " + targetYear + ".");
        box.addView(makeTv(ctx, cSub, 14, false, pal.textSecondary), LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));

        final List<IosgramWrappedStore.CompatInfo> list = prepared.stats.compatibility;
        final int[] accents = {pal.accentCoral, pal.accentGold, pal.accentPine, pal.accentIce, 0xFFB8A9FF};
        for (int i = 0; i < Math.min(5, list.size()); i++) {
            final IosgramWrappedStore.CompatInfo ci = list.get(i);
            if (ci == null || ci.peer == null) continue;
            final int ac = accents[i % accents.length];
            final LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(11), dp(12), dp(11));
            final GradientDrawable cbg = new GradientDrawable();
            cbg.setCornerRadius(dp(18));
            cbg.setColor(pal.pillTint);
            card.setBackground(cbg);

            final LinearLayout head = new LinearLayout(ctx);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            final BackupImageView av = new BackupImageView(ctx);
            av.setRoundRadius(dp(22));
            final AvatarDrawable ad = new AvatarDrawable();
            final String name = anonymizeExport ? (t("Собеседник #", "Person #") + (i + 1)) : ci.peer.name;
            final TLGen_User u = anonymizeExport ? null : MessagesController.getInstance(account).getUser(ci.peer.dialogId);
            if (u != null) { ad.setInfo(account, u); av.setForUserOrChat(u, ad); }
            else { ad.setInfo(ci.peer.dialogId, name, null); av.setImageDrawable(ad); }
            head.addView(av, LayoutHelper.createLinear(44, 44, 0, 0, 12, 0));

            final LinearLayout nc = new LinearLayout(ctx);
            nc.setOrientation(LinearLayout.VERTICAL);
            final TextView ntv = makeTv(ctx, (i + 1) + ". " + name, 16, true, pal.textPrimary);
            ntv.setText(Emoji.replaceEmoji((i + 1) + ". " + name, ntv.getPaint().getFontMetricsInt(), false));
            nc.addView(ntv, LayoutHelper.createLinear(-1, -2));
            String verdict = null;
            if (prepared.narrative != null && !prepared.narrative.compatVerdicts.isEmpty()) {
                for (IosgramWrappedCore.PeerSummary ps : prepared.summary.peers) {
                    if (ps.dialogId == ci.peer.dialogId) {
                        final String av0 = prepared.narrative.compatVerdicts.get(ps.pseudoId);
                        if (!TextUtils.isEmpty(av0)) {
                            verdict = IosgramWrappedCore.replacePeerPlaceholders(av0, prepared.summary, anonymizeExport);
                        }
                        break;
                    }
                }
            }
            if (TextUtils.isEmpty(verdict)) verdict = ci.verdict;
            if (!TextUtils.isEmpty(verdict)) {
                final TextView vtv = makeTv(ctx, verdict, 12.5f, false, pal.textSecondary);
                vtv.setLineSpacing(dp(1.5f), 1f);
                nc.addView(vtv, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
            }
            head.addView(nc, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));

            final TextView sctv = makeTv(ctx, ci.score + "%", 22, true, ac);
            sctv.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
            head.addView(sctv, LayoutHelper.createLinear(-2, -2));
            card.addView(head, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));

            card.addView(buildScoreBarRow(ctx, t("Взаимность", "Reciprocity"), ci.reciprocity, ac),
                LayoutHelper.createLinear(-1, -2, 0, 1, 0, 2));
            card.addView(buildScoreBarRow(ctx, t("Ритм часов", "Rhythm"), ci.rhythm, pal.accentIce),
                LayoutHelper.createLinear(-1, -2, 0, 1, 0, 2));
            card.addView(buildScoreBarRow(ctx, t("Стабильность", "Consistency"), ci.consistency, pal.accentPine),
                LayoutHelper.createLinear(-1, -2, 0, 1, 0, 2));
            card.addView(buildScoreBarRow(ctx, t("Эмоции и глубина", "Emotion & Depth"), (ci.emotion + ci.depth) / 2, pal.accentGold),
                LayoutHelper.createLinear(-1, -2, 0, 1, 0, 0));

            box.addView(card, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
        }
        stepCardHost.addView(box, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
    }

    private IosgramWrappedStore.CompatInfo findCompatFor(long dialogId) {
        if (prepared == null || prepared.stats == null || dialogId == 0L) return null;
        for (IosgramWrappedStore.CompatInfo ci : prepared.stats.compatibility) {
            if (ci != null && ci.peer != null && ci.peer.dialogId == dialogId) return ci;
        }
        return null;
    }

    private static long parseLongSafe(String s) {
        if (TextUtils.isEmpty(s)) return 0L;
        try { return Long.parseLong(s.trim()); } catch (Throwable ignore) { return 0L; }
    }

    // ---- Quiz Slide (reuses IosgramWrappedEngine.QuizSession, fixed CTA) ----------------------

    private void buildQuizSlide(Context ctx) {
        if (quizSession == null) { goSlide(1); return; }
        final LinearLayout box = makeGlassCard(ctx, 28, 20, 22);
        box.addView(makeTv(ctx, t("ВИКТОРИНА ГОДА", "YEAR QUIZ"), 11, true, pal.accentGold),
            LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));

        if (quizSession.isFinished()) {
            final int pct = quizSession.getSolvedPercent();
            box.addView(makeTv(ctx, t("Результат: ", "Score: ") + quizSession.getTotalSolvedCount() + " / " + quizSession.size()
                + " (" + pct + "%)", 26, true, pal.textPrimary),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
            String qVerdict = "";
            if (prepared.narrative != null && prepared.narrative.quizVerdicts.size() >= 3) {
                final int tier = pct >= 80 ? 2 : (pct >= 45 ? 1 : 0);
                qVerdict = IosgramWrappedCore.replacePeerPlaceholders(prepared.narrative.quizVerdicts.get(tier), prepared.summary, false);
            }
            if (TextUtils.isEmpty(qVerdict)) {
                final String gCode = prepared.narrative != null && !"n".equals(prepared.narrative.detectedGender)
                    ? prepared.narrative.detectedGender : prepared.input.gender;
                qVerdict = "f".equals(gCode)
                    ? t("Отлично сыграла! Впереди — твой финальный постер за " + targetYear + " год.", "Nice run! Your final " + targetYear + " poster is waiting next.")
                    : ("m".equals(gCode)
                        ? t("Отлично сыграл! Впереди — твой финальный постер за " + targetYear + " год.", "Nice run! Your final " + targetYear + " poster is waiting next.")
                        : t("Отличный результат! Впереди — финальный постер за " + targetYear + " год.", "Nice run! Your final " + targetYear + " poster is waiting next."));
            }
            box.addView(makeTv(ctx, qVerdict, 15, false, pal.textSecondary),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 16));
            box.addView(makePillButton(ctx, t("Смотреть постер", "View Poster"), true, () -> goSlide(1)),
                LayoutHelper.createLinear(-1, 46));
            stepCardHost.addView(box, LayoutHelper.createLinear(-1, -2));
            return;
        }

        final int qIdx = quizSession.getCurrentIndex();
        final IosgramWrappedEngine.QuizItem q = quizSession.getCurrentQuestion();
        if (q == null) { goSlide(1); return; }

        box.addView(makeTv(ctx, (qIdx + 1) + " / " + quizSession.size() + " — " + q.categoryBadge, 12, true, pal.textMuted),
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
        final int accent = IosgramWrappedCore.ImageRanker.ensureReadableAccent(
            aes != null ? IosgramWrappedCore.ImageRanker.parseHexColor(aes.accentHex, pal.accentGold) : pal.accentGold,
            darkTheme);

        final String pHead = !TextUtils.isEmpty(prepared.narrative.posterHeadline)
            ? prepared.narrative.posterHeadline.toUpperCase(Locale.ROOT)
            : (t("ИТОГИ ГОДА ", "YEAR IN REVIEW ") + targetYear).toUpperCase(Locale.ROOT);
        box.addView(makeTv(ctx, pHead, 11, true, accent),
            LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));
        final TextView yr = makeTv(ctx, String.valueOf(targetYear), 54, true, pal.textPrimary);
        yr.setIncludeFontPadding(false);
        yr.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.HEAVY, false));
        box.addView(yr, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));

        if (!TextUtils.isEmpty(prepared.narrative.posterQuote)) {
            box.addView(makeTv(ctx, IosgramWrappedCore.replacePeerPlaceholders(prepared.narrative.posterQuote, prepared.summary, anonymizeExport), 16, true, accent),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
        }
        if (!TextUtils.isEmpty(prepared.narrative.posterOutro)) {
            box.addView(makeTv(ctx, IosgramWrappedCore.replacePeerPlaceholders(prepared.narrative.posterOutro, prepared.summary, anonymizeExport), 13.5f, false, pal.textSecondary),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
        }

        // Gather up to 3 hero visuals across cards (preferring festive & aesthetic visuals)
        final List<String> heroImgs = new ArrayList<>();
        for (String cid : new String[]{"ny_movie_vibe", "aesthetic_core", "ny_world_culture", "decade", "culture_shelf", "life_seasons"}) {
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
        addStackedKeyValue(ctx, secRow, t("Дней", "Days"), prepared.input.activeDays + ", 🔥" + prepared.input.longestStreak, pal.accentIce);
        addStackedKeyValue(ctx, secRow, t("Пик", "Peak"), String.format(Locale.US, "%02d:00", prepared.input.peakHour), accent);
        box.addView(secRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

        // 2x2 glass highlight tiles (person, artist, NY movie, NY world culture / topic)
        final IosgramWrappedNarrative.CardNarrative mvCard = prepared.narrative.findCard("ny_movie_vibe");
        final IosgramWrappedNarrative.CardNarrative cuCard = prepared.narrative.findCard("ny_world_culture");
        final List<String[]> pTiles = new ArrayList<>();
        if (!prepared.summary.peers.isEmpty()) {
            final String nm = anonymizeExport ? t("Собеседник #1", "Person #1") : prepared.summary.peers.get(0).realName;
            pTiles.add(new String[]{t("ГЛАВНЫЙ ДИАЛОГ", "TOP PERSON"), nm});
        }
        if (!prepared.input.topArtists.isEmpty()) {
            pTiles.add(new String[]{t("ГЛАВНЫЙ АРТИСТ", "TOP ARTIST"), prepared.input.topArtists.get(0).label});
        }
        if (mvCard != null && !TextUtils.isEmpty(mvCard.title)) {
            pTiles.add(new String[]{t("НОВОГОДНИЙ ФИЛЬМ", "HOLIDAY MOVIE"), mvCard.title});
        }
        if (cuCard != null && !TextUtils.isEmpty(cuCard.title)) {
            pTiles.add(new String[]{t("КУЛЬТУРА НГ", "NY CULTURE"), cuCard.title});
        }
        for (int i = 0; i < pTiles.size(); i += 2) {
            final LinearLayout hRow = new LinearLayout(ctx);
            hRow.setOrientation(LinearLayout.HORIZONTAL);
            hRow.setBaselineAligned(false);
            final boolean single = (i + 1 >= pTiles.size());
            for (int k = 0; k < (single ? 1 : 2); k++) {
                final String[] pt = pTiles.get(i + k);
                final LinearLayout tile = new LinearLayout(ctx);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setPadding(dp(11), dp(8), dp(11), dp(8));
                final GradientDrawable tbg = new GradientDrawable();
                tbg.setCornerRadius(dp(14));
                tbg.setColor(pal.pillTint);
                tbg.setStroke(dp(1), pal.cardSpecularRim);
                tile.setBackground(tbg);
                tile.addView(makeTv(ctx, pt[0], 9.5f, true, (i + k) % 2 == 0 ? accent : pal.accentGold),
                    LayoutHelper.createLinear(-1, -2, 0, 0, 0, 2));
                final TextView vtv = makeTv(ctx, pt[1], 13.5f, true, pal.textPrimary);
                vtv.setMaxLines(2);
                vtv.setEllipsize(TextUtils.TruncateAt.END);
                vtv.setText(Emoji.replaceEmoji(pt[1], vtv.getPaint().getFontMetricsInt(), false));
                tile.addView(vtv, LayoutHelper.createLinear(-1, -2));
                hRow.addView(tile, single
                    ? LayoutHelper.createLinear(-1, -2)
                    : LayoutHelper.createLinear(0, -1, 1f, k == 0 ? 0 : 4, 0, k == 0 ? 4 : 0, 0));
            }
            box.addView(hRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        }

        // Additive typology callout if an older AI run doesn't have the 3 new New Year typology cards yet
        if (!IosgramWrappedNarrative.hasAllTypologyCards(prepared.narrative)) {
            final LinearLayout promo = new LinearLayout(ctx);
            promo.setOrientation(LinearLayout.VERTICAL);
            promo.setPadding(dp(13), dp(10), dp(13), dp(10));
            final GradientDrawable pbg = new GradientDrawable();
            pbg.setCornerRadius(dp(16));
            pbg.setColor(Color.argb(darkTheme ? 44 : 26, Color.red(pal.accentIce), Color.green(pal.accentIce), Color.blue(pal.accentIce)));
            pbg.setStroke(dp(1), pal.cardSpecularRim);
            promo.setBackground(pbg);
            promo.addView(makeTv(ctx, t("НОВОГОДНЯЯ ТИПОЛОГИЯ", "NEW YEAR TYPOLOGY"), 9.5f, true, pal.accentIce),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 3));
            promo.addView(makeTv(ctx, t(
                "Добавь 3 карточки: новогодний фильм и вещь, культуру Нового года страны и общую типологию года. Текущий анализ не перезапишется.",
                "Add 3 cards: holiday movie & object, world New Year culture, and full year typology. Your existing summary stays untouched."),
                12.5f, false, pal.textSecondary), LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
            promo.addView(makePillButton(ctx, t("Добавить типологию", "Add Typology"), true, () -> openYearAddTypology(targetYear)),
                LayoutHelper.createLinear(-1, 38));
            box.addView(promo, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 6));
        }
        final List<IosgramWrappedV3Store.UserQuote> posterQuotes = IosgramWrappedV3Store.getInstance(account).loadUserQuotes(targetYear);
        if (!posterQuotes.isEmpty()) {
            final IosgramWrappedV3Store.UserQuote topQ = posterQuotes.get(0);
            final LinearLayout qBox = new LinearLayout(ctx);
            qBox.setOrientation(LinearLayout.VERTICAL);
            qBox.setPadding(dp(12), dp(9), dp(12), dp(9));
            final GradientDrawable qbg = new GradientDrawable();
            qbg.setCornerRadius(dp(14));
            qbg.setColor(Color.argb(darkTheme ? 42 : 26, Color.red(accent), Color.green(accent), Color.blue(accent)));
            qBox.setBackground(qbg);
            qBox.addView(makeTv(ctx, t("ФРАЗА ГОДА", "QUOTE OF THE YEAR"), 9.5f, true, accent),
                LayoutHelper.createLinear(-1, -2, 0, 0, 0, 2));
            final String qWrapped = IosgramWrappedCore.wrapQuotes(topQ.text, IosgramConfig.isRussian());
            final TextView qtv = makeTv(ctx, qWrapped, 13.5f, true, pal.textPrimary);
            qtv.setText(Emoji.replaceEmoji(qWrapped, qtv.getPaint().getFontMetricsInt(), false));
            qBox.addView(qtv, LayoutHelper.createLinear(-1, -2));
            if (!anonymizeExport && !topQ.chat.isEmpty()) {
                final TextView ctv = makeTv(ctx, topQ.chat, 11, false, pal.textMuted);
                ctv.setText(Emoji.replaceEmoji(topQ.chat, ctv.getPaint().getFontMetricsInt(), false));
                qBox.addView(ctv, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
            }
            box.addView(qBox, LayoutHelper.createLinear(-1, -2, 0, 10, 0, 0));
        }

        final LinearLayout anonRow = new LinearLayout(ctx);
        anonRow.setOrientation(LinearLayout.HORIZONTAL);
        anonRow.setGravity(Gravity.CENTER_VERTICAL);
        anonRow.setPadding(dp(14), dp(10), dp(12), dp(10));
        final GradientDrawable anonBg = new GradientDrawable();
        anonBg.setCornerRadius(dp(16));
        anonBg.setColor(pal.pillTint);
        anonRow.setBackground(anonBg);
        final TextView anonTv = makeTv(ctx, t("Скрыть имена при экспорте", "Anonymize names on export"), 14, false, pal.textPrimary);
        anonRow.addView(anonTv, LayoutHelper.createLinear(0, -2, 1f, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));
        final Switch anonSw = new Switch(ctx, resourcesProvider);
        anonSw.setChecked(anonymizeExport, false);
        anonSw.setClickable(false);
        anonRow.addView(anonSw, LayoutHelper.createLinear(63, 28, Gravity.CENTER_VERTICAL));
        anonRow.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            anonymizeExport = !anonymizeExport;
            anonSw.setChecked(anonymizeExport, true);
            AndroidUtilities.runOnUIThread(() -> {
                if (!dismissed) renderCurrentSlide(false);
            }, 140);
        });
        box.addView(anonRow, LayoutHelper.createLinear(-1, -2, 0, 12, 0, 12));

        final LinearLayout expRow = new LinearLayout(ctx);
        expRow.setOrientation(LinearLayout.HORIZONTAL);
        expRow.addView(makePillButton(ctx, t("Поделиться 4:5", "Share 4:5"), true, () ->
            IosgramWrappedCardRenderer.exportSlideAsync(ctx, account, prepared, SLIDE_POSTER, darkTheme, true, anonymizeExport, true)),
            LayoutHelper.createLinear(0, 44, 1f, 0, 0, 6, 0));
        expRow.addView(makePillButton(ctx, t("Поделиться 9:16", "Share 9:16"), false, () ->
            IosgramWrappedCardRenderer.exportSlideAsync(ctx, account, prepared, SLIDE_POSTER, darkTheme, false, anonymizeExport, true)),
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
        final String aiDiag = IosgramWrappedSecrets.getLastAiDiag();
        final String imgDiag = IosgramWrappedSecrets.getLastImageDiag();
        if (!TextUtils.isEmpty(aiDiag)) sb.append("\nLLM: ").append(aiDiag);
        if (!TextUtils.isEmpty(imgDiag)) sb.append("\n").append(t("Фото: ", "Images: ")).append(imgDiag);
        new AlertDialog.Builder(getContext(), resourcesProvider)
            .setTitle(t("Факты и источники", "Evidence & Sources"))
            .setMessage(sb.toString().trim())
            .setPositiveButton(t("Понятно", "Got it"), null)
            .setNeutralButton(t("Обновить фото", "Refresh Photos"), (d, w) -> openYearImagesOnly(targetYear))
            .show();
    }

    private void openReplacePhotoDialog(IosgramWrappedNarrative.CardNarrative card, int slot) {
        final List<IosgramWrappedCore.ImageCandidate> cands = prepared != null ? prepared.cardCandidates.get(card.id) : null;
        if (cands == null || cands.isEmpty()) {
            Toast.makeText(getContext(), t("Других вариантов пока нет", "No other photos available"), Toast.LENGTH_SHORT).show();
            return;
        }
        final int n = Math.min(12, cands.size());
        final CharSequence[] labels = new CharSequence[n];
        for (int i = 0; i < n; i++) {
            final IosgramWrappedCore.ImageCandidate c = cands.get(i);
            final String title = !TextUtils.isEmpty(c.title) ? (c.title.length() > 38 ? c.title.substring(0, 37) + "…" : c.title) : c.domain;
            labels[i] = (i + 1) + ". " + title + " (" + c.source + ")";
        }
        new AlertDialog.Builder(getContext(), resourcesProvider)
            .setTitle(t("Выбрать другое фото", "Choose Another Photo"))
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
        new AlertDialog.Builder(getContext(), resourcesProvider)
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

        if (prepared != null && !IosgramWrappedNarrative.hasAllTypologyCards(prepared.narrative)) {
            items.add(t("Добавить новогоднюю типологию (без сброса)", "Add New Year Typology (Keep Existing)"));
            actions.add(() -> openYearAddTypology(targetYear));
        }
        if (prepared != null && sid != null) {
            items.add(t("Экспортировать этот слайд (4:5 / 9:16)", "Export This Slide (4:5 / 9:16)"));
            actions.add(() -> showExportSlideDialog(sid));
        }
        if (curCard != null) {
            items.add(t("Факты и источники", "Evidence & Sources"));
            actions.add(() -> showEvidenceDialog(curCard));
            items.add(t("Обновить карточку", "Refresh Card"));
            actions.add(() -> {
                Toast.makeText(getContext(), t("Обновляем карточку…", "Regenerating card…"), Toast.LENGTH_SHORT).show();
                coordinator.regenerateCardAsync(targetYear, curCard.id, updated -> {
                    if (!dismissed && updated != null) {
                        this.prepared = updated;
                        renderCurrentSlide(true);
                    }
                });
            });
        }
        items.add(t("Обновить тексты", "Refresh Text"));
        actions.add(() -> openYearAiOnly(targetYear));
        items.add(t("Обновить фото", "Refresh Photos"));
        actions.add(() -> openYearImagesOnly(targetYear));
        items.add(t("Пересобрать итоги", "Rebuild Summary"));
        actions.add(() -> openYear(targetYear, true));
        items.add(t("Настройки ИИ", "AI Settings"));
        actions.add(() -> new IosgramWrappedSetupSheet(getContext(), account, null).show());
        items.add(t("Стереть статистику", "Erase Statistics"));
        actions.add(() -> showDeleteDialog(getContext(), account, this::dismiss));

        new AlertDialog.Builder(getContext(), resourcesProvider)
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
                final BlurredBackgroundProvider prov = new BlurredBackgroundProviderBuilder(resourcesProvider)
                    .setBackgroundColor((r, isDark) -> tint)
                    .setStrokeColorTop(0, 0)
                    .setStrokeColorBottom(0, 0)
                    .setStrokeWidth(0, 0)
                    .setShadowColor(darkTheme ? 0x2E000000 : 0x1A0F1E2C, darkTheme ? 0x2E000000 : 0x1A0F1E2C)
                    .setShadowLayer(IosGlass.cgBlurToAndroidRadiusPx(28f), 0, dp(4))
                    .build();
                final BlurredBackgroundDrawable frosted = fac.create(targetView).setColorProvider(prov).setRadius(rPx);
                return new LayerDrawable(new Drawable[]{frosted, new GlassSpecularRimDrawable(rPx, darkTheme, false)});
            } catch (Throwable ignore) {}
        }
        final GradientDrawable fallback = new GradientDrawable();
        fallback.setCornerRadius(rPx);
        fallback.setColor(pal.cardFallbackBg);
        fallback.setStroke(Math.max(1, dp(0.75f)), pal.cardSpecularRim);
        return fallback;
    }

    /**
     * Authentic iOS 26 Liquid Glass capsule: live GPU refracted/blurred backdrop topped ONLY with a
     * directional specular rim and whisper-thin diagonal catchlight (never buried under an opaque
     * flat fill). Falls back to {@link IosLiquidPillDrawable} in Solid mode or below Android 12.
     */
    private Drawable buildLiquidCapsuleDrawable(View targetView, int radiusDp) {
        final float rPx = dp(radiusDp);
        final BlurredBackgroundDrawableViewFactory fac = liveLiquidFactory != null
            ? liveLiquidFactory
            : (simpleGlass != null ? simpleGlass.factory : null);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && fac != null && targetView != null && !IosgramMaterial.isSolid()) {
            try {
                final int clearTint = darkTheme ? 0x361E2B3C : 0x62FFFFFF;
                final BlurredBackgroundProvider prov = new BlurredBackgroundProviderBuilder(resourcesProvider)
                    .setBackgroundColor((r, isDark) -> clearTint)
                    .setStrokeColorTop(0, 0)
                    .setStrokeColorBottom(0, 0)
                    .setStrokeWidth(0, 0)
                    .setShadowColor(darkTheme ? 0x2A000000 : 0x160F1E2C, darkTheme ? 0x2A000000 : 0x160F1E2C)
                    .setShadowLayer(IosGlass.cgBlurToAndroidRadiusPx(16f), 0, dp(2))
                    .build();
                final BlurredBackgroundDrawable liquid = fac.create(targetView).setColorProvider(prov).setRadius(rPx);
                return new LayerDrawable(new Drawable[]{liquid, new GlassSpecularRimDrawable(rPx, darkTheme, true)});
            } catch (Throwable ignore) {}
        }
        return new IosLiquidPillDrawable(false, darkTheme, pal.pillTint, radiusDp);
    }

    /** Transparent specular rim + subtle diagonal sheen overlay for iOS 26 Liquid Glass controls. */
    static final class GlassSpecularRimDrawable extends Drawable {
        private final float radiusPx;
        private final boolean dark;
        private final boolean capsule;
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float[] radii = new float[4];
        private int lastW = -1;
        private int lastH = -1;
        private int alpha = 255;

        GlassSpecularRimDrawable(float radiusPx, boolean dark, boolean capsule) {
            this.radiusPx = radiusPx;
            this.dark = dark;
            this.capsule = capsule;
            sheenPaint.setStyle(Paint.Style.FILL);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(Math.max(1f, AndroidUtilities.dpf2(capsule ? 1.0f : 0.85f)));
        }

        @Override
        public void draw(Canvas canvas) {
            final Rect b = getBounds();
            final int w = b.width();
            final int h = b.height();
            if (w <= 0 || h <= 0) return;

            final float r = Math.min(radiusPx, Math.min(w, h) * 0.5f);
            if (w != lastW || h != lastH) {
                lastW = w;
                lastH = h;
                final int[] sheenColors = dark
                    ? (capsule ? new int[]{0x28FFFFFF, 0x05FFFFFF, 0x14FFFFFF} : new int[]{0x14FFFFFF, 0x02FFFFFF, 0x0AFFFFFF})
                    : (capsule ? new int[]{0x52FFFFFF, 0x10FFFFFF, 0x26FFFFFF} : new int[]{0x38FFFFFF, 0x08FFFFFF, 0x18FFFFFF});
                sheenPaint.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, sheenColors, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));

                final int[] rimColors = dark
                    ? (capsule ? new int[]{0x75FFFFFF, 0x1EFFFFFF, 0x14FFFFFF, 0x4CFFFFFF} : new int[]{0x4EFFFFFF, 0x14FFFFFF, 0x0EFFFFFF, 0x30FFFFFF})
                    : (capsule ? new int[]{0xE8FFFFFF, 0x62FFFFFF, 0x3DFFFFFF, 0xB8FFFFFF} : new int[]{0xC8FFFFFF, 0x48FFFFFF, 0x2EFFFFFF, 0x8AFFFFFF});
                rimPaint.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, rimColors, new float[]{0f, 0.35f, 0.68f, 1f}, Shader.TileMode.CLAMP));
            }

            rect.set(b.left, b.top, b.right, b.bottom);
            sheenPaint.setAlpha(alpha);
            canvas.drawRoundRect(rect, r, r, sheenPaint);

            radii[0] = radii[1] = radii[2] = radii[3] = r;
            IosGlassForeground.drawRim(canvas, b.left, b.top, b.right, b.bottom, radii, capsule,
                capsule ? 0.9f : 0.75f, dark ? 0x361E2B3C : 0x62FFFFFF, dark, (alpha / 255f) * 0.55f);

            final float inset = rimPaint.getStrokeWidth() * 0.5f;
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
            rimPaint.setAlpha(alpha);
            canvas.drawRoundRect(rect, Math.max(0f, r - inset), Math.max(0f, r - inset), rimPaint);
        }

        @Override public void setAlpha(int a) { this.alpha = a; invalidateSelf(); }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { sheenPaint.setColorFilter(cf); rimPaint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private ImageView makeIconGlassButton(Context ctx, int iconRes, int padDp, Runnable onClick) {
        final ImageView iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iv.setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp));
        setTintedVector(iv, iconRes, pal != null ? pal.textPrimary : 0xFFF8FAFC);
        attachSpringPress(iv);
        iv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return iv;
    }

    private static void attachSpringPress(View v) {
        v.setOnTouchListener((view, ev) -> {
            final int a = ev.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(110).start();
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(new DecelerateInterpolator(2f)).start();
            }
            return false;
        });
    }

    private TextView makePillButton(Context ctx, String label, boolean primary, Runnable onClick) {
        final TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        tv.setTypeface(IosFonts.semibold());
        tv.setPadding(dp(18), 0, dp(18), 0);
        if (primary) {
            tv.setTextColor(pal.primaryCtaText);
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(25));
            bg.setColor(pal.primaryCtaBg);
            tv.setBackground(bg);
        } else {
            tv.setTextColor(pal.textPrimary);
            tv.setBackground(buildLiquidCapsuleDrawable(tv, 25));
        }
        attachSpringPress(tv);
        tv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return tv;
    }

    private TextView makeTagChip(Context ctx, String text, int color) {
        final TextView tv = new TextView(ctx);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        tv.setTypeface(IosFonts.semibold());
        tv.setTextColor(color);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        final String safe = (text != null && prepared != null)
            ? IosgramWrappedCore.replacePeerPlaceholders(text, prepared.summary, anonymizeExport)
            : (text != null ? text : "");
        tv.setText(Emoji.replaceEmoji(safe, tv.getPaint().getFontMetricsInt(), false));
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

        Drawable ed = Emoji.getEmojiDrawable(emoji);
        if (ed == null && emoji != null && emoji.indexOf('\uFE0F') >= 0) {
            ed = Emoji.getEmojiDrawable(emoji.replace("\uFE0F", ""));
        }
        if (ed != null) {
            final ImageView iv = new ImageView(ctx);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setImageDrawable(ed);
            col.addView(iv, LayoutHelper.createLinear(26, 26, Gravity.CENTER_HORIZONTAL, 0, 2, 0, 2));
        } else {
            final TextView ev = new TextView(ctx);
            ev.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
            ev.setText(Emoji.replaceEmoji(emoji, ev.getPaint().getFontMetricsInt(), false));
            col.addView(ev, LayoutHelper.createLinear(-2, -2));
        }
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
        final TextView barLbl = makeTv(ctx, label, 12, true, pal.textPrimary);
        barLbl.setText(Emoji.replaceEmoji(label != null ? label : "", barLbl.getPaint().getFontMetricsInt(), false));
        top.addView(barLbl, LayoutHelper.createLinear(0, -2, 1f));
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
        final SimpleFlowLayout flow = new SimpleFlowLayout(ctx, dp(6), dp(6));
        for (String tg : tags) {
            if (!TextUtils.isEmpty(tg)) {
                final String resolved = prepared != null
                    ? IosgramWrappedCore.replacePeerPlaceholders(tg, prepared.summary, anonymizeExport)
                    : tg;
                if (!TextUtils.isEmpty(resolved)) {
                    flow.addView(makeTagChip(ctx, resolved, accent));
                }
            }
        }
        return flow;
    }

    private View buildBubbleWrap(Context ctx, List<String> phrases, int accent) {
        final SimpleFlowLayout flow = new SimpleFlowLayout(ctx, dp(7), dp(7));
        for (int i = 0; i < Math.min(8, phrases.size()); i++) {
            final TextView b = new TextView(ctx);
            final String raw = prepared != null
                ? IosgramWrappedCore.replacePeerPlaceholders(phrases.get(i), prepared.summary, anonymizeExport)
                : phrases.get(i);
            final String txt = IosgramWrappedCore.wrapQuotes(raw, IosgramConfig.isRussian());
            b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            b.setTypeface(IosFonts.medium());
            b.setTextColor(pal.textPrimary);
            b.setText(Emoji.replaceEmoji(txt, b.getPaint().getFontMetricsInt(), false));
            b.setPadding(dp(12), dp(7), dp(12), dp(7));
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(16));
            bg.setColor(i % 2 == 0
                ? Color.argb(darkTheme ? 60 : 38, Color.red(accent), Color.green(accent), Color.blue(accent))
                : (darkTheme ? 0x1EFFFFFF : 0x66FFFFFF));
            b.setBackground(bg);
            flow.addView(b);
        }
        return flow;
    }

    /** Lightweight wrapping flow container so chips and phrase bubbles never clip off-screen. */
    private static final class SimpleFlowLayout extends ViewGroup {
        private final int hGap;
        private final int vGap;

        SimpleFlowLayout(Context ctx, int hGapPx, int vGapPx) {
            super(ctx);
            this.hGap = hGapPx;
            this.vGap = vGapPx;
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            final int maxW = MeasureSpec.getMode(ws) == MeasureSpec.UNSPECIFIED
                ? AndroidUtilities.displaySize.x - dp(64)
                : Math.max(dp(80), MeasureSpec.getSize(ws));
            final int childWSpec = MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST);
            final int childHSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            int x = 0;
            int y = 0;
            int lineH = 0;
            final int n = getChildCount();
            for (int i = 0; i < n; i++) {
                final View ch = getChildAt(i);
                if (ch.getVisibility() == GONE) continue;
                ch.measure(childWSpec, childHSpec);
                final int cw = ch.getMeasuredWidth();
                final int chH = ch.getMeasuredHeight();
                if (x > 0 && x + hGap + cw > maxW) {
                    x = 0;
                    y += lineH + vGap;
                    lineH = 0;
                }
                if (x > 0) x += hGap;
                x += cw;
                if (chH > lineH) lineH = chH;
            }
            setMeasuredDimension(maxW, y + lineH);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            final int maxW = r - l;
            int x = 0;
            int y = 0;
            int lineH = 0;
            final int n = getChildCount();
            for (int i = 0; i < n; i++) {
                final View ch = getChildAt(i);
                if (ch.getVisibility() == GONE) continue;
                final int cw = ch.getMeasuredWidth();
                final int chH = ch.getMeasuredHeight();
                if (x > 0 && x + hGap + cw > maxW) {
                    x = 0;
                    y += lineH + vGap;
                    lineH = 0;
                }
                if (x > 0) x += hGap;
                ch.layout(x, y, Math.min(maxW, x + cw), y + chH);
                x += cw;
                if (chH > lineH) lineH = chH;
            }
        }
    }

    private static TextView makeTv(Context ctx, String text, float sizeDp, boolean bold, int color) {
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

    // ---- Rounded iOS 26 Modal Sheet Host (Horizontal Swipe + Top-Zone Drag to Dismiss) --------

    private final class SwipeHostLayout extends FrameLayout {
        private final Path clipPath = new Path();
        private final RectF clipRect = new RectF();
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float startX, startY, startRawY;
        private boolean swiping;
        private boolean draggingDown;

        SwipeHostLayout(Context ctx) {
            super(ctx);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(Math.max(1f, dp(0.8f)));
            setClipToOutline(true);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    final int r = dp(38);
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight() + r, r);
                }
            });
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int fullW = MeasureSpec.getSize(widthMeasureSpec);
            if (fullW > dp(600)) {
                widthMeasureSpec = MeasureSpec.makeMeasureSpec(dp(540), MeasureSpec.EXACTLY);
            }
            final int h = Math.max(dp(480), MeasureSpec.getSize(heightMeasureSpec) - AndroidUtilities.statusBarHeight - dp(6));
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            final float r = dp(38);
            clipRect.set(0, 0, getWidth(), getHeight() + r);
            clipPath.reset();
            clipPath.addRoundRect(clipRect, r, r, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clipPath);
            super.dispatchDraw(canvas);
            canvas.restore();

            rimPaint.setColor(IosGlass.legacyRim(pal != null ? pal.rootBg : 0xFF070E1A, darkTheme));
            final float inset = rimPaint.getStrokeWidth() * 0.5f;
            clipRect.inset(inset, inset);
            canvas.drawRoundRect(clipRect, r, r, rimPaint);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            final int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                startX = ev.getX();
                startY = ev.getY();
                startRawY = ev.getRawY();
                swiping = false;
                draggingDown = false;
            } else if (act == MotionEvent.ACTION_MOVE) {
                final float dx = ev.getX() - startX;
                final float dy = ev.getRawY() - startRawY;
                if (startY <= dp(80) && dy > touchSlop * 2f && dy > Math.abs(dx) * 1.5f) {
                    draggingDown = true;
                    return true;
                }
                if (prepared != null && slideIds.size() > 1
                    && Math.abs(dx) > touchSlop * 2f && Math.abs(dx) > Math.abs(dy) * 1.6f) {
                    swiping = true;
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            final int act = ev.getActionMasked();
            if (draggingDown) {
                final float dy = Math.max(0f, ev.getRawY() - startRawY);
                if (act == MotionEvent.ACTION_MOVE) {
                    setTranslationY(dy);
                    return true;
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    draggingDown = false;
                    if (dy > dp(96)) {
                        dismiss();
                    } else {
                        animate().translationY(0f).setDuration(220).setInterpolator(new DecelerateInterpolator(2f)).start();
                    }
                    return true;
                }
                return true;
            }
            if (!swiping) return super.onTouchEvent(ev);
            if (act == MotionEvent.ACTION_MOVE) {
                winterBackdrop.setParallaxOffset(((ev.getX() - startX) / Math.max(1f, getWidth())) * 1.4f);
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
        stopTrackPreview();
        if (winterBackdrop != null) winterBackdrop.release();
        if (simpleGlass != null) {
            try { simpleGlass.release(); } catch (Throwable ignore) {}
        }
        if (glassEngine != null) {
            try { glassEngine.setRoot(null); } catch (Throwable ignore) {}
        }
        coordinator.removeListener(coordListener);
        NotificationCenter.getGlobalInstance().removeObserver(emojiDelegate, NotificationCenter.emojiLoaded);
        super.dismiss();
    }
}
