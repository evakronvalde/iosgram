package org.telegram.ui.iosgram;
import org.telegram.ui.iosgram.IosgramWrappedAppearances.WrappedAppearance;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaController;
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
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.Components.blur3.utils.Blur3Utils;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosStrings;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.utils.glass.GlassEngine;

import java.io.File;
import java.io.FileOutputStream;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * iOSgram Year in Review (Wrapped) — 12 interactive story cards powered by persistent daily
 * SQLite aggregates ({@link IosgramWrappedStore}), plus a neutral summary view and 1080x1920 PNG poster.
 *
 * <p>Phase 10 highlights:
 * <ul>
 *   <li>Neutral frosted blur card backdrop matching context menus &amp; audio player (no dark-blue fill).</li>
 *   <li>Counts ONLY user's own sent messages; full stats ONLY for user's own channels on a separate card;
 *       foreign channels only as lightweight "Favorite channel" inferred from user activity.</li>
 *   <li>Multi-threaded background sync continues after closing the sheet (explicit Pause button included).</li>
 *   <li>Dynamic multi-year support (2025, 2026, 2027, 2028, ... and All time).</li>
 *   <li>Interactive Compatibility card (top-6 avatar selector, 5 factor bars + concrete reasons),
 *       Memory Quiz (5 real-data questions, instant feedback, replay), and Next-Year Forecast (year + 1)
 *       with tap-to-reveal predictions.</li>
 *   <li>Day / Week / Month summaries are NOT pushed by default; exposed optionally via
 *       {@link #showPeriodRecap(Context, int, int)} from Settings.</li>
 * </ul>
 */
public class IosgramWrappedSheet extends BottomSheet {

    private static final String KEY_FORCE_SHOW = "iosgram_wrapped_force_show";
    private static final int CARD_COUNT_LEGACY = 12;
    private static final int CARD_COUNT_YEAR_REVIEW = 7;

    // ---- Preserved Public API -----------------------------------------------------------------

    public static boolean isForceShowEnabled() {
        return IosgramConfig.prefs().getBoolean(KEY_FORCE_SHOW, false);
    }

    public static void setForceShowEnabled(boolean enabled) {
        IosgramConfig.prefs().edit().putBoolean(KEY_FORCE_SHOW, enabled).apply();
    }

    /** Shown automatically during New Year season (Dec 25 – Jan 15), or when debug force-show is enabled. */
    public static boolean isWrappedSeason() {
        if (isForceShowEnabled()) {
            return true;
        }
        final Calendar cal = Calendar.getInstance();
        final int m = cal.get(Calendar.MONTH);
        final int d = cal.get(Calendar.DAY_OF_MONTH);
        return (m == Calendar.DECEMBER && d >= 25) || (m == Calendar.JANUARY && d <= 15);
    }

    public static String dateRangeLabel(int year) {
        if (year <= 0) {
            return t("За всё время", "All time");
        }
        final Calendar now = Calendar.getInstance();
        final int curYear = now.get(Calendar.YEAR);
        final Locale loc = currentLocale();
        if (year == curYear) {
            final SimpleDateFormat df = new SimpleDateFormat(
                IosgramConfig.isRussian() ? "d MMMM yyyy" : "MMM d, yyyy", loc);
            return IosStrings.lowerServerText((IosgramConfig.isRussian() ? "1 января – " : "Jan 1 – ") + df.format(now.getTime()));
        }
        return IosStrings.lowerServerText(IosgramConfig.isRussian()
            ? ("1 января – 31 декабря " + year)
            : ("Jan 1 – Dec 31, " + year));
    }

    /** Optional on-demand Day / Week / Month viewer (invoked only from Settings). */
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
        final List<Integer> actions = new ArrayList<>(); // >0 = year, -1 = all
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
                ? t("Удалить собранные ежедневные данные и итоги за " + act + " год? Обычная очистка кэша Telegram их не затрагивает — восстановить можно только повторной синхронизацией.",
                    "Delete saved daily aggregates for " + act + "? Regular Telegram cache clearing never removes them; you can rebuild only by syncing again.")
                : t("Удалить всю защищённую базу итогов года, месяца, недели и дня (" + sizeStr + ")? Восстановить можно будет только повторной синхронизацией.",
                    "Delete the entire protected database of Year, Month, Week, and Day summaries (" + sizeStr + ")?"));
            c.setNegativeButton(t("Отмена", "Cancel"), null);
            c.setPositiveButton(t("Стереть", "Erase"), (d2, w2) -> {
                Utilities.globalQueue.postRunnable(() -> {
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
        public final int[] byHour = new int[24];
        public final int[] byMonth = new int[12];
        public final int[] byWeekday = new int[7];
        public final List<PeerStat> topPeople = new ArrayList<>();
        public final List<PeerStat> topGroups = new ArrayList<>();
        public final List<PeerStat> topChannels = new ArrayList<>();
        public final List<Map.Entry<String, Integer>> topEmoji = new ArrayList<>();
        public final List<StickerStat> topStickers = new ArrayList<>();
        public final List<Map.Entry<String, Integer>> topWords = new ArrayList<>();
    }

    // ---- Memory Quiz model --------------------------------------------------------------------

    private static final class QuizQuestion {
        final String prompt;
        final String[] options;
        final int correctIdx;
        final String explanation;

        QuizQuestion(String prompt, String[] options, int correctIdx, String explanation) {
            this.prompt = prompt;
            this.options = options;
            this.correctIdx = correctIdx;
            this.explanation = explanation;
        }
    }

    // ---- Instance state -----------------------------------------------------------------------

    private final int account;
    private final IosgramWrappedStore store;
    private final int defaultYear;
    private int targetYear;
    private boolean cardMode = true;
    private int currentCard = 0;

    private IosgramWrappedStore.PeriodStats stats;
    private List<Integer> availableYears = new ArrayList<>();
    private int selectedCompatIdx = 0;
    private int forecastCardIdx = 0;
    private boolean forecastRevealed = false;

    // --- Режим новых карточек «Итогов года» (темы/музыка/квиз/прогнозы) ---
    private boolean yearReviewMode = true;
    private IosgramWrappedYearCore.YearProfile yearProfile;
    private int yearProfileFor = Integer.MIN_VALUE;
    private final IosgramWrappedYearUi.State yearUiState = new IosgramWrappedYearUi.State();
    private View yearReviewBg;
    private final Runnable onYearQuizAnswered = () -> {
        renderAll();
        updateProgressSegments();
    };

    // Quiz session state (persists while swiping cards in the same sheet/year)
    private int quizYear = -1;
    private List<QuizQuestion> quizQuestions = new ArrayList<>();
    private int quizStep = 0;
    private int quizScore = 0;
    private int quizChosen = -1;
    private boolean quizDone = false;

    private FrameLayout rootView;
    private IosgramWrappedWinterView winterView;
    private FrameLayout cardsContainer;
    private LinearLayout progressSegs;
    private FrameLayout cardHost;
    private View cardGlassBg;
    private ScrollView cardScroll;
    private LinearLayout cardContent;
    private TextView cardNavCounter;
    private ScrollView statsScroll;
    private LinearLayout statsContent;

    private TextView modeToggleBtn;
    private TextView syncPillText;
    private TextView syncActionBtn;
    private TextView recalcActionBtn;
    private LinearLayout syncBanner;

    // Restored «Готовим итоги…» frosted preparing overlay
    private FrameLayout preparingOverlay;
    private TextView prepTitleTv;
    private TextView prepSubTv;
    private TextView prepStatsTv;
    private View prepBarFill;
    private View prepBarTrack;
    private TextView prepOpenNowBtn;
    private TextView prepPauseBtn;
    private boolean userSkippedPreparing;
    private boolean forcePreparingVisible;

    private GlassEngine wrappedGlassEngine;
    private BaseFragmentSimpleGlass simpleGlass;
    private BlurredBackgroundDrawable cardBlurDrawable;

    // Touch swipe state for story deck
    private final int touchSlop;
    private float downX, downY;
    private boolean draggingHoriz;
    private boolean decidedAxis;
    private long lastDataReloadMs;

    // Anonymous delegates (avoid Java 17 definite-assignment lambda bug on uninitialized fields)
    private final NotificationCenter.NotificationCenterDelegate emojiLoadedDelegate =
        new NotificationCenter.NotificationCenterDelegate() {
            @Override
            public void didReceivedNotification(int id, int acc, Object... args) {
                if (id == NotificationCenter.emojiLoaded && IosgramWrappedSheet.this.rootView != null) {
                    invalidateTree(IosgramWrappedSheet.this.rootView);
                }
            }
        };

    private final IosgramWrappedStore.SyncListener syncListener =
        new IosgramWrappedStore.SyncListener() {
            @Override
            public void onSyncProgress(IosgramWrappedStore.SyncState state) {
                if (!isShowing()) return;
                updateSyncBanner(state);
                final long now = System.currentTimeMillis();
                if (state.messagesAdded > 0 && now - lastDataReloadMs >= 1600L) {
                    lastDataReloadMs = now;
                    reloadFromStore(false);
                }
            }

            @Override
            public void onSyncFinished(int year, int addedMessages, boolean completed) {
                if (!isShowing()) return;
                forcePreparingVisible = false;
                updateSyncBanner(store.getSyncState());
                reloadFromStore(false);
            }
        };

    // ---- Constructor --------------------------------------------------------------------------

    public IosgramWrappedSheet(Context context, int account) {
        super(context, false);
        this.account = account;
        this.store = IosgramWrappedStore.getInstance(account);
        this.defaultYear = computeDefaultWrappedYear();
        this.targetYear = defaultYear;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        this.yearReviewMode = yearReviewPref();

        setApplyTopPadding(false);
        setApplyBottomPadding(false);
        setDimBehindAlpha(0x88);
        setCanDismissWithSwipe(false);
        fixNavigationBar(0xFF141418);

        rootView = new FrameLayout(context) {
            @Override
            protected void onMeasure(int wSpec, int hSpec) {
                super.onMeasure(
                    MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(wSpec), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(hSpec), MeasureSpec.EXACTLY));
            }
        };
        rootView.setBackgroundColor(0xFF121216);
        containerView = rootView;

        final int topInset = AndroidUtilities.statusBarHeight;
        final int botInset = AndroidUtilities.navigationBarHeight;

        // 1. Animated New Year backdrop (12 palettes)
        winterView = new IosgramWrappedWinterView(context);
        winterView.setPaletteIndex(0);
        winterView.setAnimating(true);
        rootView.addView(winterView, LayoutHelper.createFrame(-1, -1));

        // 2. Clean summary scroll (neutral IosgramExportSheet palette, shown when !cardMode)
        statsScroll = new ScrollView(context);
        statsScroll.setVerticalScrollBarEnabled(false);
        statsScroll.setClipToPadding(false);
        statsScroll.setBackgroundColor(statsBgColor());
        statsScroll.setPadding(0, topInset + dp(104), 0, botInset + dp(28));
        statsScroll.setVisibility(View.GONE);
        statsContent = new LinearLayout(context);
        statsContent.setOrientation(LinearLayout.VERTICAL);
        statsScroll.addView(statsContent, new FrameLayout.LayoutParams(-1, -2));
        rootView.addView(statsScroll, LayoutHelper.createFrame(-1, -1));

        // 3. Story cards container
        cardsContainer = new FrameLayout(context);

        // Top 12-segment story progress bar
        progressSegs = new LinearLayout(context);
        progressSegs.setOrientation(LinearLayout.HORIZONTAL);
        progressSegs.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < cardCount(); i++) {
            final View seg = new View(context);
            final GradientDrawable sg = new GradientDrawable();
            sg.setCornerRadius(dp(2));
            sg.setColor(i == 0 ? 0xFFFFFFFF : 0x45FFFFFF);
            seg.setBackground(sg);
            progressSegs.addView(seg, LayoutHelper.createLinear(0, 3, 1f, i == 0 ? 0 : 2, 0, i == cardCount() - 1 ? 0 : 2, 0));
        }
        final FrameLayout.LayoutParams segLp = new FrameLayout.LayoutParams(-1, dp(8), Gravity.TOP);
        segLp.setMargins(dp(16), topInset + dp(8), dp(16), 0);
        cardsContainer.addView(progressSegs, segLp);

        // Frosted story card host (horizontal swipe deck; does not fight vertical scroll or buttons)
        cardHost = new FrameLayout(context) {
            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                return interceptDeckTouch(ev);
            }

            @Override
            public boolean onTouchEvent(MotionEvent ev) {
                return handleDeckTouch(ev);
            }
        };
        cardGlassBg = new View(context);
        cardGlassBg.setBackground(makeNeutralFrostedFallback());
        cardHost.addView(cardGlassBg, LayoutHelper.createFrame(-1, -1));

        cardScroll = new ScrollView(context);
        cardScroll.setVerticalScrollBarEnabled(false);
        cardScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        cardScroll.setClipToPadding(false);
        cardScroll.setPadding(dp(20), dp(20), dp(20), dp(22));
        cardContent = new LinearLayout(context);
        cardContent.setOrientation(LinearLayout.VERTICAL);
        cardScroll.addView(cardContent, new FrameLayout.LayoutParams(-1, -2));
        cardHost.addView(cardScroll, LayoutHelper.createFrame(-1, -1));

        final FrameLayout.LayoutParams hostLp = new FrameLayout.LayoutParams(-1, -1, Gravity.TOP);
        hostLp.setMargins(dp(14), topInset + dp(104), dp(14), botInset + dp(70));
        cardsContainer.addView(cardHost, hostLp);

        // Фон новых карточек: рисуется под стеклянной подложкой, поэтому только теперь,
        // когда контейнер карточек уже существует (в конструкторе он создаётся позже скролла сводки).
        syncYearReviewBackground();

        // Bottom navigation bar (<  1 / 12  >)
        final LinearLayout bottomNav = new LinearLayout(context);
        bottomNav.setOrientation(LinearLayout.HORIZONTAL);
        bottomNav.setGravity(Gravity.CENTER);
        final TextView prevBtn = makeGlassPillBtn(context, "‹", 19f, () -> goCard(currentCard - 1));
        prevBtn.setMinWidth(dp(50));
        cardNavCounter = label(context, 13f, IosFonts.semibold(), 0xE6FFFFFF);
        cardNavCounter.setPadding(dp(18), 0, dp(18), 0);
        final TextView nextBtn = makeGlassPillBtn(context, "›", 19f, () -> goCard(currentCard + 1));
        nextBtn.setMinWidth(dp(50));
        bottomNav.addView(prevBtn, LayoutHelper.createLinear(-2, 42));
        bottomNav.addView(cardNavCounter, LayoutHelper.createLinear(-2, -2));
        bottomNav.addView(nextBtn, LayoutHelper.createLinear(-2, 42));
        final FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(-1, dp(52), Gravity.BOTTOM);
        navLp.setMargins(dp(16), 0, dp(16), botInset + dp(10));
        cardsContainer.addView(bottomNav, navLp);
        rootView.addView(cardsContainer, LayoutHelper.createFrame(-1, -1));

        // 4. Floating top bar (Close | Mode toggle | Sync status banner)
        final LinearLayout topChrome = new LinearLayout(context);
        topChrome.setOrientation(LinearLayout.VERTICAL);
        topChrome.setPadding(dp(14), topInset + dp(20), dp(14), 0);

        final FrameLayout topRow = new FrameLayout(context);
        final TextView closeBtn = makeGlassPillBtn(context, "✕", 14.5f, this::dismiss);
        closeBtn.setMinWidth(dp(38));
        topRow.addView(closeBtn, LayoutHelper.createFrame(38, 36, Gravity.LEFT | Gravity.CENTER_VERTICAL));

        final TextView headerTitle = label(context, 15.5f, IosFonts.semibold(), 0xFFFFFFFF);
        headerTitle.setText(t("Итоги года", "Year in Review"));
        headerTitle.setTag("headerTitle");
        topRow.addView(headerTitle, LayoutHelper.createFrame(-2, -2, Gravity.CENTER));

        modeToggleBtn = makeGlassPillBtn(context, t("Сводка", "Summary"), 12.5f, this::toggleMode);
        topRow.addView(modeToggleBtn, LayoutHelper.createFrame(-2, 34, Gravity.RIGHT | Gravity.CENTER_VERTICAL));

        // Переключение набора карточек: новые «Итоги года» ↔ прежние 12 карточек.
        final TextView deckSwitchBtn = makeGlassPillBtn(context,
            t("Прежние карточки", "Classic cards"), 11.5f, () -> {
                setYearReviewMode(!yearReviewMode);
                refreshDeckSwitchLabel();
            });
        deckSwitchBtn.setTag("deckSwitch");
        topRow.addView(deckSwitchBtn, LayoutHelper.createFrame(-2, 30,
            Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 108, 0));
        topChrome.addView(topRow, LayoutHelper.createLinear(-1, 40));

        // Compact live background-sync pill
        syncBanner = new LinearLayout(context);
        syncBanner.setOrientation(LinearLayout.HORIZONTAL);
        syncBanner.setGravity(Gravity.CENTER_VERTICAL);
        syncBanner.setPadding(dp(12), dp(4), dp(8), dp(4));
        syncBanner.setBackground(makeNeutralChipBg(false, 16));

        syncPillText = label(context, 11.5f, IosFonts.medium(), 0xE6FFFFFF);
        syncPillText.setSingleLine(true);
        syncPillText.setEllipsize(TextUtils.TruncateAt.END);
        syncBanner.addView(syncPillText, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));

        syncActionBtn = label(context, 11.5f, IosFonts.semibold(), 0xFFFFFFFF);
        syncActionBtn.setPadding(dp(9), dp(3), dp(9), dp(3));
        syncActionBtn.setBackground(makeNeutralChipBg(true, 12));
        syncActionBtn.setOnClickListener(v -> {
            if (store.isSyncing()) {
                store.pauseSync();
                Toast.makeText(getContext(), t("Синхронизация на паузе", "Sync paused"), Toast.LENGTH_SHORT).show();
                updateSyncBanner(store.getSyncState());
            } else {
                store.startSync(targetYear > 0 ? targetYear : defaultYear, true);
                updateSyncBanner(store.getSyncState());
            }
        });
        syncActionBtn.setOnLongClickListener(v -> {
            confirmAndRecalculateYear();
            return true;
        });
        syncBanner.addView(syncActionBtn, LayoutHelper.createLinear(-2, -2, 0, 0, 5, 0));

        recalcActionBtn = label(context, 11.5f, IosFonts.semibold(), 0xFFFFFFFF);
        recalcActionBtn.setText(t("Пересчитать", "Recalculate"));
        recalcActionBtn.setPadding(dp(9), dp(3), dp(9), dp(3));
        recalcActionBtn.setBackground(makeNeutralChipBg(false, 12));
        recalcActionBtn.setOnClickListener(v -> confirmAndRecalculateYear());
        syncBanner.addView(recalcActionBtn, LayoutHelper.createLinear(-2, -2));
        topChrome.addView(syncBanner, LayoutHelper.createLinear(-1, 28, 0, 6, 0, 0));

        rootView.addView(topChrome, LayoutHelper.createFrame(-1, -2, Gravity.TOP));

        // 4b. Frosted «Готовим итоги…» preparing overlay (shown during initial sync & explicit recalculation)
        preparingOverlay = new FrameLayout(context);
        preparingOverlay.setClickable(true);
        preparingOverlay.setFocusable(true);
        preparingOverlay.setBackgroundColor(0xB80E0E12);
        preparingOverlay.setVisibility(View.GONE);

        final LinearLayout prepCard = new LinearLayout(context);
        prepCard.setOrientation(LinearLayout.VERTICAL);
        prepCard.setGravity(Gravity.CENTER_HORIZONTAL);
        prepCard.setPadding(dp(24), dp(28), dp(24), dp(24));
        prepCard.setBackground(makeNeutralFrostedFallback());

        final android.widget.ProgressBar prepSpinner = new android.widget.ProgressBar(context);
        prepSpinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
        prepCard.addView(prepSpinner, LayoutHelper.createLinear(38, 38, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));

        prepTitleTv = label(context, 22f, IosFonts.bold(), 0xFFFFFFFF);
        prepTitleTv.setGravity(Gravity.CENTER);
        prepTitleTv.setText(t("Готовим итоги…", "Preparing your review…"));
        prepCard.addView(prepTitleTv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));

        prepSubTv = label(context, 13.5f, IosFonts.regular(), 0xCCFFFFFF);
        prepSubTv.setGravity(Gravity.CENTER);
        prepSubTv.setText(t("Считаем только ваши отправленные сообщения", "Counting only your sent messages"));
        prepCard.addView(prepSubTv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 18));

        prepBarTrack = new FrameLayout(context);
        final GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(4));
        trackBg.setColor(0x33FFFFFF);
        prepBarTrack.setBackground(trackBg);
        prepBarFill = new View(context);
        final GradientDrawable fillBg = new GradientDrawable();
        fillBg.setCornerRadius(dp(4));
        fillBg.setColor(0xFFFFFFFF);
        prepBarFill.setBackground(fillBg);
        ((FrameLayout) prepBarTrack).addView(prepBarFill, new FrameLayout.LayoutParams(dp(16), dp(6), Gravity.LEFT | Gravity.CENTER_VERTICAL));
        prepCard.addView(prepBarTrack, LayoutHelper.createLinear(-1, 6, 0, 0, 0, 10));

        prepStatsTv = label(context, 12.5f, IosFonts.medium(), 0xB8FFFFFF);
        prepStatsTv.setGravity(Gravity.CENTER);
        prepCard.addView(prepStatsTv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 20));

        prepOpenNowBtn = makeGlassActionBtn(context, t("Открыть уже собранное", "Open collected so far"), () -> {
            userSkippedPreparing = true;
            forcePreparingVisible = false;
            preparingOverlay.setVisibility(View.GONE);
        });
        prepOpenNowBtn.setVisibility(View.GONE);
        prepCard.addView(prepOpenNowBtn, LayoutHelper.createLinear(-1, 42, 0, 0, 0, 8));

        final LinearLayout prepBtnRow = new LinearLayout(context);
        prepBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        prepBtnRow.setGravity(Gravity.CENTER);
        prepPauseBtn = makeGlassPillBtn(context, t("Свернуть в фон", "Run in background"), 13f, this::dismiss);
        prepBtnRow.addView(prepPauseBtn, LayoutHelper.createLinear(-2, 36, 0, 0, 8, 0));
        final TextView prepStopBtn = makeGlassPillBtn(context, t("Пауза", "Pause"), 13f, () -> {
            store.pauseSync();
            userSkippedPreparing = true;
            forcePreparingVisible = false;
            preparingOverlay.setVisibility(View.GONE);
            updateSyncBanner(store.getSyncState());
        });
        prepBtnRow.addView(prepStopBtn, LayoutHelper.createLinear(-2, 36));
        prepCard.addView(prepBtnRow, LayoutHelper.createLinear(-1, -2));

        final FrameLayout.LayoutParams prepLp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        prepLp.setMargins(dp(22), topInset + dp(40), dp(22), botInset + dp(24));
        preparingOverlay.addView(prepCard, prepLp);
        rootView.addView(preparingOverlay, LayoutHelper.createFrame(-1, -1));

        // 5. Real GPU neutral frosted blur matching context menus & audio player (API 31+)
        setupFrostedCardBlur();

        NotificationCenter.getGlobalInstance().addObserver(emojiLoadedDelegate, NotificationCenter.emojiLoaded);
        store.addListener(syncListener);

        refreshDeckSwitchLabel();
        updateSyncBanner(store.getSyncState());
        reloadFromStore(true);
    }

    private void setupFrostedCardBlur() {
        if (Build.VERSION.SDK_INT < 31) {
            return;
        }
        try {
            wrappedGlassEngine = new GlassEngine();
            simpleGlass = new BaseFragmentSimpleGlass(wrappedGlassEngine, () -> 0xFF141418);
            // Always keep frosted blur active on Wrapped cards, just like context menus & music player
            simpleGlass.setCaptureIgnoresBlurSetting(true);
            wrappedGlassEngine.setRoot(rootView);
            simpleGlass.setViews(rootView, (View) null, null);
            simpleGlass.setCapture((canvas, position) -> {
                if (winterView == null) return;
                Blur3Utils.captureRelativeParent((c, pos) -> winterView.draw(c), canvas, position, winterView, rootView);
            });
            cardBlurDrawable = simpleGlass.frostedFactory.create(cardGlassBg, BlurredBackgroundProviderImpl.photoViewerMenu(null));
            cardBlurDrawable.setRadius(dp(28));
            cardBlurDrawable.setPadding(0);
            cardGlassBg.setBackground(cardBlurDrawable);
            winterView.setOnFrameCallback(() -> {
                if (cardMode && wrappedGlassEngine != null && isShowing()) {
                    wrappedGlassEngine.invalidate();
                }
            });
        } catch (Throwable e) {
            FileLog.e(e);
            cardGlassBg.setBackground(makeNeutralFrostedFallback());
        }
    }

    @Override
    public void dismiss() {
        NotificationCenter.getGlobalInstance().removeObserver(emojiLoadedDelegate, NotificationCenter.emojiLoaded);
        store.removeListener(syncListener);
        if (winterView != null) {
            winterView.setOnFrameCallback(null);
            winterView.setAnimating(false);
        }
        if (wrappedGlassEngine != null) {
            wrappedGlassEngine.setRoot(null);
        }
        // Keep background sync running after sheet dismissal!
        if (store.isSyncing()) {
            Toast.makeText(getContext(),
                t("Сбор итогов продолжится в фоне", "Sync will keep running in background"),
                Toast.LENGTH_SHORT).show();
        }
        super.dismiss();
    }

    private static int computeDefaultWrappedYear() {
        final Calendar c = Calendar.getInstance();
        final int y = c.get(Calendar.YEAR);
        final int m = c.get(Calendar.MONTH);
        final int d = c.get(Calendar.DAY_OF_MONTH);
        // Jan 1..15 defaults to the just-finished year (e.g. 2026 in early Jan 2027, 2027 in early Jan 2028)
        return (m == Calendar.JANUARY && d <= 15) ? (y - 1) : y;
    }

    // ---- Data loading -------------------------------------------------------------------------

    private void reloadFromStore(boolean autoStartSync) {
        final int reqYear = targetYear;
        Utilities.globalQueue.postRunnable(() -> {
            store.seedFromLocalCacheBlocking(reqYear > 0 ? reqYear : defaultYear);
            final IosgramWrappedStore.PeriodStats loaded = store.loadYear(reqYear);
            final List<Integer> yrs = buildYearChoices(store.getAvailableYears());
            AndroidUtilities.runOnUIThread(() -> {
                if (!isShowing() || targetYear != reqYear) return;
                this.stats = loaded;
                this.availableYears = yrs;
                if (quizYear != reqYear && quizChosen == -1) {
                    rebuildQuiz(loaded, reqYear);
                }
                renderAll();
                if (autoStartSync && !store.isSyncing()) {
                    // Kick off incremental background sync (0 RPC for unchanged dialogs!)
                    store.startSync(reqYear > 0 ? reqYear : defaultYear, true);
                }
                updateSyncBanner(store.getSyncState());
            });
        });
    }

    private List<Integer> buildYearChoices(List<Integer> dbYears) {
        final LinkedHashSet<Integer> set = new LinkedHashSet<>();
        final int cur = IosgramWrappedStore.currentYear();
        set.add(defaultYear);
        for (int y : dbYears) {
            if (y >= 2013 && y <= cur + 1) set.add(y);
        }
        for (int k = 0; k < 4; k++) {
            set.add(cur - k);
        }
        final List<Integer> list = new ArrayList<>(set);
        Collections.sort(list, Collections.reverseOrder());
        list.add(0); // All time
        return list;
    }

    private void selectYear(int newYear) {
        if (targetYear == newYear) return;
        targetYear = newYear;
        selectedCompatIdx = 0;
        forecastCardIdx = 0;
        forecastRevealed = false;
        quizYear = -1;
        reloadFromStore(true);
    }

    private void toggleMode() {
        cardMode = !cardMode;
        cardsContainer.setVisibility(cardMode ? View.VISIBLE : View.GONE);
        winterView.setVisibility(cardMode ? View.VISIBLE : View.GONE);
        winterView.setAnimating(cardMode);
        statsScroll.setVisibility(cardMode ? View.GONE : View.VISIBLE);
        modeToggleBtn.setText(cardMode ? t("Сводка", "Summary") : t("Карточки", "Cards"));
        syncYearReviewBackground();
        if (!yearReviewMode) fixNavigationBar(cardMode ? 0xFF141418 : statsBgColor());
        final View ht = rootView.findViewWithTag("headerTitle");
        if (ht instanceof TextView) {
            ((TextView) ht).setTextColor(cardMode ? 0xFFFFFFFF : statsTextColor());
        }
        syncPillText.setTextColor(cardMode ? 0xE6FFFFFF : statsSecondaryColor());
        syncActionBtn.setTextColor(cardMode ? 0xFFFFFFFF : statsTextColor());
        if (recalcActionBtn != null) {
            recalcActionBtn.setTextColor(cardMode ? 0xFFFFFFFF : statsTextColor());
        }
        renderAll();
        if (cardMode && wrappedGlassEngine != null) wrappedGlassEngine.invalidate();
    }

    private void updateSyncBanner(IosgramWrappedStore.SyncState st) {
        if (st != null && st.running) {
            final StringBuilder sb = new StringBuilder();
            if (st.floodWaitSec > 0) {
                sb.append(t("Пауза Telegram: ", "Telegram wait: ")).append(st.floodWaitSec).append(t(" с", "s"));
            } else {
                sb.append(t("Сбор ", "Syncing ")).append(st.year).append(": ")
                    .append(st.dialogsDone).append('/').append(Math.max(st.dialogsDone, st.dialogsTotal));
                if (st.messagesAdded > 0) {
                    sb.append(", +").append(fmt(st.messagesAdded));
                }
            }
            syncPillText.setText(sb.toString());
            syncActionBtn.setText(t("Пауза", "Pause"));
        } else {
            final int y = targetYear > 0 ? targetYear : defaultYear;
            final int pending = store.getPendingDialogsCount(y);
            final long ts = store.getLastSyncTs();
            if (pending > 0) {
                syncPillText.setText(t("Недокачано чатов: ", "Chats left to finish: ") + pending);
                syncActionBtn.setText(t("Докачать", "Resume"));
            } else if (ts > 0) {
                final String dt = new SimpleDateFormat(IosgramConfig.isRussian() ? "d MMM, HH:mm" : "MMM d, HH:mm", currentLocale())
                    .format(new Date(ts * 1000L));
                syncPillText.setText(t("Обновлено ", "Updated ") + dt);
                syncActionBtn.setText(t("Обновить", "Sync"));
            } else {
                syncPillText.setText(t("Только ваши отправленные сообщения", "Your sent messages only"));
                syncActionBtn.setText(t("Обновить", "Sync"));
            }
        }
        updatePreparingOverlay(st);
    }

    private void confirmAndRecalculateYear() {
        final int y = targetYear > 0 ? targetYear : defaultYear;
        new AlertDialog.Builder(getContext())
            .setTitle(t("Пересчитать ", "Recalculate ") + y + t(" заново?", " from scratch?"))
            .setMessage(t(
                "Очистит сохранённую статистику только за " + y + " год и заново соберёт ВСЕ ваши отправленные сообщения с сервера.",
                "Clears saved stats for " + y + " only and re-collects ALL of your sent messages from Telegram servers."))
            .setPositiveButton(t("Пересчитать", "Recalculate"), (d, w) -> {
                userSkippedPreparing = false;
                forcePreparingVisible = true;
                stats = null;
                quizYear = -1;
                store.resyncYearFromScratch(y);
                updateSyncBanner(store.getSyncState());
                updatePreparingOverlay(store.getSyncState());
            })
            .setNegativeButton(t("Отмена", "Cancel"), null)
            .show();
    }

    private void updatePreparingOverlay(IosgramWrappedStore.SyncState st) {
        if (preparingOverlay == null) return;
        final int y = targetYear > 0 ? targetYear : defaultYear;
        final boolean hasData = stats != null && stats.sentMessages > 0;
        final boolean syncing = st != null && st.running;
        if (!syncing && forcePreparingVisible && hasData) {
            forcePreparingVisible = false;
        }
        final boolean show = !userSkippedPreparing && (forcePreparingVisible || (syncing && !hasData));
        preparingOverlay.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        prepTitleTv.setText(t("Готовим итоги ", "Preparing ") + y + "…");
        if (st != null && st.floodWaitSec > 0) {
            prepSubTv.setText(t("Telegram просит подождать ", "Telegram flood wait: ") + st.floodWaitSec + t(" сек…", "s…"));
        } else if (st != null && !TextUtils.isEmpty(st.currentName)) {
            prepSubTv.setText(t("Проверяем чат: ", "Scanning: ") + st.currentName);
        } else {
            prepSubTv.setText(t("Считаем только ваши отправленные сообщения. Можно свернуть — сбор продолжится в фоне.",
                "Counting only your sent messages. You can close — sync continues in the background."));
        }
        final int done = st != null ? st.dialogsDone : 0;
        final int tot = st != null ? Math.max(done, st.dialogsTotal) : 0;
        final int collected = (stats != null ? stats.sentMessages : 0);
        final int added = st != null ? st.messagesAdded : 0;
        final int shownMsgs = Math.max(collected, added);
        if (tot > 0) {
            prepStatsTv.setText(t("Чаты: ", "Chats: ") + done + " / " + tot
                + (shownMsgs > 0 ? (", " + t("сообщений: ", "messages: ") + fmt(shownMsgs)) : ""));
            final float frac = Math.max(0.05f, Math.min(1f, done / (float) tot));
            prepBarTrack.post(() -> {
                final int tw = prepBarTrack.getWidth();
                if (tw > 0 && prepBarFill.getLayoutParams() != null) {
                    prepBarFill.getLayoutParams().width = Math.max(dp(12), Math.round(tw * frac));
                    prepBarFill.requestLayout();
                }
            });
        } else {
            prepStatsTv.setText(t("Загружаем список диалогов…", "Loading dialog list…"));
        }
        prepOpenNowBtn.setVisibility(hasData ? View.VISIBLE : View.GONE);
    }

    private static String pluralRu(int n, String one, String few, String many) {
        final int a = Math.abs(n) % 100;
        final int b = a % 10;
        if (a > 10 && a < 20) return many;
        if (b == 1) return one;
        if (b >= 2 && b <= 4) return few;
        return many;
    }

    private static String stripEmojiVs(String s) {
        if (s == null) return "";
        return s.replace("\uFE0F", "").replace("\uFE0E", "");
    }

    // ---- Navigation & swipe gestures ----------------------------------------------------------

    private void goCard(int index) {
        final int clamped = Math.max(0, Math.min(cardCount() - 1, index));
        if (yearReviewMode && yearProfile != null && yearProfileFor != targetYear) {
            loadYearProfile(targetYear);
        }
        if (clamped == currentCard && cardContent.getChildCount() > 0) return;
        currentCard = clamped;
        winterView.setPaletteIndex(currentCard);
        updateProgressSegments();
        renderCurrentCard();
        cardScroll.scrollTo(0, 0);
        cardHost.setTranslationX(0f);
        cardHost.setAlpha(0.92f);
        cardHost.animate().alpha(1f).setDuration(180).start();
        if (wrappedGlassEngine != null) {
            cardHost.post(() -> {
                if (wrappedGlassEngine != null) wrappedGlassEngine.invalidate();
            });
        }
    }

    /** Пересобирает точки прогресса под текущий набор карточек (12 старых или 7 новых). */
    private void rebuildProgressSegments() {
        final int count = cardCount();
        if (progressSegs.getChildCount() == count) {
            updateProgressSegments();
            return;
        }
        progressSegs.removeAllViews();
        for (int i = 0; i < count; i++) {
            final View seg = new View(getContext());
            final GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(1.5f));
            gd.setColor(i <= currentCard ? 0xF2FFFFFF : 0x3DFFFFFF);
            seg.setBackground(gd);
            progressSegs.addView(seg, LayoutHelper.createLinear(0, 3, 1f, i == 0 ? 0 : 2, 0,
                i == count - 1 ? 0 : 2, 0));
        }
        updateProgressSegments();
    }

    private void updateProgressSegments() {
        for (int i = 0; i < progressSegs.getChildCount(); i++) {
            final View seg = progressSegs.getChildAt(i);
            if (seg.getBackground() instanceof GradientDrawable) {
                ((GradientDrawable) seg.getBackground()).setColor(
                    i <= currentCard ? 0xF2FFFFFF : 0x3DFFFFFF);
            }
        }
        cardNavCounter.setText((currentCard + 1) + " / " + cardCount());
    }

    private boolean interceptDeckTouch(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                draggingHoriz = false;
                decidedAxis = false;
                return false;
            case MotionEvent.ACTION_MOVE:
                if (decidedAxis) return draggingHoriz;
                final float dx = Math.abs(ev.getX() - downX);
                final float dy = Math.abs(ev.getY() - downY);
                if (dx > touchSlop * 1.4f && dx > dy * 1.6f) {
                    // Don't steal drag from an inner HorizontalScrollView (year/compat chips)
                    if (isInsideHorizontalScroll(cardScroll, ev.getRawX(), ev.getRawY())) {
                        decidedAxis = true;
                        draggingHoriz = false;
                        return false;
                    }
                    decidedAxis = true;
                    draggingHoriz = true;
                    return true;
                }
                if (dy > touchSlop) {
                    decidedAxis = true;
                    draggingHoriz = false;
                }
                return false;
            default:
                draggingHoriz = false;
                decidedAxis = false;
                return false;
        }
    }

    private boolean handleDeckTouch(MotionEvent ev) {
        final float dx = ev.getX() - downX;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                cardHost.setTranslationX(dx * 0.45f);
                winterView.setSwipeParallax(dx / Math.max(1f, cardHost.getWidth()));
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                final int thresh = Math.max(dp(56), cardHost.getWidth() / 5);
                winterView.setSwipeParallax(0f);
                if (dx < -thresh && currentCard < cardCount() - 1) {
                    goCard(currentCard + 1);
                } else if (dx > thresh && currentCard > 0) {
                    goCard(currentCard - 1);
                } else {
                    cardHost.animate().translationX(0f).setDuration(180).start();
                }
                draggingHoriz = false;
                decidedAxis = false;
                return true;
            default:
                return false;
        }
    }

    private static boolean isInsideHorizontalScroll(View v, float rawX, float rawY) {
        if (v instanceof HorizontalScrollView && v.getVisibility() == View.VISIBLE) {
            final int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            if (rawX >= loc[0] && rawX <= loc[0] + v.getWidth()
                && rawY >= loc[1] && rawY <= loc[1] + v.getHeight()) {
                return true;
            }
        }
        if (v instanceof ViewGroup) {
            final ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (isInsideHorizontalScroll(g.getChildAt(i), rawX, rawY)) return true;
            }
        }
        return false;
    }

    // ---- Rendering dispatcher -----------------------------------------------------------------

    /** Подпись кнопки переключения набора карточек: показывает, что откроется по нажатию. */
    private void refreshDeckSwitchLabel() {
        if (rootView == null) return;
        final View btn = rootView.findViewWithTag("deckSwitch");
        if (btn instanceof TextView) {
            ((TextView) btn).setText(yearReviewMode
                ? t("Прежние карточки", "Classic cards")
                : t("Новые карточки", "New cards"));
        }
    }

    private int cardCount() {
        return yearReviewMode ? CARD_COUNT_YEAR_REVIEW : CARD_COUNT_LEGACY;
    }

    /** Запоминаем выбор владельца между открытиями; по умолчанию включены новые карточки. */
    private boolean yearReviewPref() {
        try {
            return MessagesController.getGlobalMainSettings().getBoolean("iosgram_wrapped_year_review", true);
        } catch (Throwable e) {
            return true;
        }
    }

    private void setYearReviewMode(boolean enabled) {
        if (yearReviewMode == enabled) return;
        yearReviewMode = enabled;
        try {
            MessagesController.getGlobalMainSettings().edit()
                .putBoolean("iosgram_wrapped_year_review", enabled).apply();
        } catch (Throwable ignore) {
        }
        yearUiState.reset(null);
        yearProfile = null;
        yearProfileFor = Integer.MIN_VALUE;
        currentCard = 0;
        rebuildProgressSegments();
        refreshDeckSwitchLabel();
        syncYearReviewBackground();
        reloadFromStore(false);
    }

    private void renderAll() {
        updateProgressSegments();
        if (cardMode) {
            renderCurrentCard();
        } else {
            renderSummaryMode();
        }
    }

    private void renderCurrentCard() {
        final Context ctx = getContext();
        cardContent.removeAllViews();
        final IosgramWrappedStore.PeriodStats st = stats;
        if (st == null) {
            final TextView loading = label(ctx, 16f, IosFonts.medium(), 0xE0FFFFFF);
            loading.setText(t("Собираем итоги…", "Preparing your Wrapped…"));
            loading.setGravity(Gravity.CENTER);
            cardContent.addView(loading, LayoutHelper.createLinear(-1, -2, 0, 120, 0, 0));
            return;
        }

        if (yearReviewMode) {
            renderYearReviewCard(ctx);
            return;
        }

        switch (currentCard) {
            case 0: buildCard0Hero(ctx, st); break;
            case 1: buildCard1CloseCircle(ctx, st); break;
            case 2: buildCard2Compatibility(ctx, st); break;
            case 3: buildCard3Channels(ctx, st); break;
            case 4: buildCard4Chronotype(ctx, st); break;
            case 5: buildCard5StreaksAndMonths(ctx, st); break;
            case 6: buildCard6Media(ctx, st); break;
            case 7: buildCard7StickersAndEmoji(ctx, st); break;
            case 8: buildCard8VocabularyAndHighlights(ctx, st); break;
            case 9: buildCard9MemoryQuiz(ctx, st); break;
            case 10: buildCard10Forecast(ctx, st); break;
            case 11: default: buildCard11Poster(ctx, st); break;
        }
    }

    // ---- Year in Review: новые карточки (темы/музыка/квиз/прогнозы) ----------------------------

    /**
     * Фон карточек: новые карточки берут цвет из палитры своей роли и темы,
     * старые — прежний «полярный» фон WinterView. Переключение темы не ломает вид.
     */
    private void syncYearReviewBackground() {
        // Метод вызывается и из конструктора, и из рендера: до создания контейнеров он должен молча выходить,
        // иначе открытие шторки падает с NPE.
        if (!cardMode || cardsContainer == null || winterView == null) {
            if (yearReviewBg != null) yearReviewBg.setVisibility(View.GONE);
            return;
        }
        if (yearReviewBg == null) {
            final View v = new View(getContext());
            v.setBackgroundColor(0xFF141418);
            // вставляем сразу под стеклянную подложку карточки
            cardsContainer.addView(v, 0, LayoutHelper.createFrame(-1, -1));
            yearReviewBg = v;
        }
        final boolean enabled = yearReviewMode;
        yearReviewBg.setVisibility(enabled ? View.VISIBLE : View.GONE);
        winterView.setVisibility(enabled ? View.GONE : View.VISIBLE);
        if (enabled) {
            final WrappedAppearance a = IosgramWrappedYearUi.appearanceFor(true,
                Math.min(currentCard, IosgramWrappedAppearances.ROLE_FINALE));
            final GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{a.bgTop, a.bgMid, a.bgBottom});
            yearReviewBg.setBackground(gd);
            fixNavigationBar(a.navBarColor);
        } else {
            winterView.setAnimating(true);
            fixNavigationBar(0xFF141418);
        }
    }

    private void renderYearReviewCard(Context ctx) {
        if (yearProfile == null || yearProfileFor != targetYear) {
            // Первый кадр после смены года: профиль ещё считается в фоне.
            final TextView loading = label(ctx, 16f, IosFonts.medium(), 0xE0FFFFFF);
            loading.setText(t("Собираем темы и музыку…", "Reading themes and music…"));
            loading.setGravity(Gravity.CENTER);
            cardContent.addView(loading, LayoutHelper.createLinear(-1, -2, 0, 120, 0, 0));
            loadYearProfile(targetYear);
            return;
        }
        final boolean dark = true; // карточки живут на тёмном «полярном» фоне, как и прежние
        final int role = Math.min(currentCard, IosgramWrappedAppearances.ROLE_FINALE);
        syncYearReviewBackground();
        IosgramWrappedYearUi.render(ctx, cardContent, yearProfile, dark, role, yearUiState, onYearQuizAnswered);
    }

    private void loadYearProfile(int year) {
        final int reqYear = year;
        yearProfileFor = reqYear;
        Utilities.globalQueue.postRunnable(() -> {
            final IosgramWrappedYearCore.YearProfile profile =
                IosgramWrappedYearUi.loadProfile(getContext(), store, reqYear, null);
            AndroidUtilities.runOnUIThread(() -> {
                if (!isShowing() || targetYear != reqYear) return;
                yearProfile = profile;
                if (profile != null) yearUiState.reset(profile);
                renderAll();
                updateProgressSegments();
            });
        });
    }

    // ---- Card 0: Hero + Archetype + Dynamic Year Strip ----------------------------------------

    private void buildCard0Hero(Context ctx, IosgramWrappedStore.PeriodStats st) {
        addYearStrip(ctx, cardContent, true);
        addKicker(ctx, t("ТВОЙ TELEGRAM", "YOUR TELEGRAM"));

        final String yrLabel = targetYear > 0 ? String.valueOf(targetYear) : t("Всё время", "All time");
        final TextView yrBig = label(ctx, targetYear > 0 ? 52f : 36f, IosFonts.bold(), 0xFFFFFFFF);
        yrBig.setText(yrLabel);
        yrBig.setLetterSpacing(-0.03f);
        cardContent.addView(yrBig, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));

        final TextView range = label(ctx, 13.5f, IosFonts.regular(), 0xBDFFFFFF);
        range.setText(dateRangeLabel(targetYear));
        cardContent.addView(range, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 16));

        if (st.sentMessages == 0 && st.ownChannelsPosts == 0) {
            final LinearLayout empty = makeGlassBox(ctx, 16);
            final TextView et = label(ctx, 15.5f, IosFonts.semibold(), 0xFFFFFFFF);
            et.setText(store.isSyncing()
                ? t("Загружаем твои сообщения за " + yrLabel + "…", "Collecting your " + yrLabel + " messages…")
                : t("За " + yrLabel + " пока нет данных", "No data collected for " + yrLabel + " yet"));
            empty.addView(et, LayoutHelper.createLinear(-1, -2));
            final TextView es = label(ctx, 13f, IosFonts.regular(), 0xCCFFFFFF);
            es.setText(t("Учитываются только твои отправленные сообщения и посты в твоих каналах. Можешь закрыть это окно — сбор продолжится в фоне.",
                "Only your sent messages and posts in your own channels are counted. You can close this sheet and sync will continue in the background."));
            empty.addView(es, LayoutHelper.createLinear(-1, -2, 0, 6, 0, 0));
            cardContent.addView(empty, LayoutHelper.createLinear(-1, -2));
            return;
        }

        // Big archetype card
        final String[] arch = computeArchetype(st);
        final LinearLayout archBox = makeGlassBox(ctx, 16);
        final TextView ak = label(ctx, 11f, IosFonts.semibold(), 0xB8FFFFFF);
        ak.setText(t("ТВОЙ АРХЕТИП", "YOUR ARCHETYPE"));
        archBox.addView(ak, LayoutHelper.createLinear(-2, -2));
        final TextView at = label(ctx, 21f, IosFonts.bold(), 0xFFFFFFFF);
        at.setText(Emoji.replaceEmoji(arch[0], at.getPaint().getFontMetricsInt(), false));
        archBox.addView(at, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 3));
        final TextView ad = label(ctx, 13.5f, IosFonts.regular(), 0xD4FFFFFF);
        ad.setText(arch[1]);
        archBox.addView(ad, LayoutHelper.createLinear(-1, -2));
        cardContent.addView(archBox, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));

        // 2x2 KPI tiles
        addGlassKpiPair(ctx,
            fmt(st.sentMessages), t("отправлено тобой", "sent by you"),
            fmt(st.wordsWritten), t("слов написано", "words written"));
        addGlassKpiPair(ctx,
            fmt(st.activeDays), t("активных дней", "active days"),
            fmt(st.totalDialogs), t("чатов и групп", "chats & groups"));

        final int delta = st.deltaPercentVsPrev();
        if (targetYear > 0 && delta != Integer.MIN_VALUE) {
            final TextView dtv = label(ctx, 13f, IosFonts.medium(), 0xD9FFFFFF);
            dtv.setText((delta >= 0 ? "📈 +" : "📉 ") + delta + "% "
                + t("по сравнению с ", "compared to ") + (targetYear - 1));
            dtv.setText(Emoji.replaceEmoji(dtv.getText(), dtv.getPaint().getFontMetricsInt(), false));
            cardContent.addView(dtv, LayoutHelper.createLinear(-1, -2, 0, 12, 0, 0));
        }

        final TextView hint = label(ctx, 12f, IosFonts.regular(), 0x99FFFFFF);
        hint.setText(t("Свайпай влево, чтобы открыть все 12 карточек, включая совместимость, каналы, квиз и прогноз",
            "Swipe left to explore all 12 cards including compatibility, channels, quiz & forecast"));
        hint.setGravity(Gravity.CENTER);
        cardContent.addView(hint, LayoutHelper.createLinear(-1, -2, 0, 18, 0, 0));
    }

    // ---- Card 1: Close Circle (own sent + lightweight balance) --------------------------------

    private void buildCard1CloseCircle(Context ctx, IosgramWrappedStore.PeriodStats st) {
        addKicker(ctx, t("БЛИЗКИЙ КРУГ", "CLOSE CIRCLE"));
        addCardTitle(ctx, t("Кому ты писал чаще всего", "Who you texted most"));
        addCardSub(ctx, t("Считаются только твои отправленные сообщения",
            "Counts your sent messages only"));

        if (st.topPeople.isEmpty() && st.topGroups.isEmpty()) {
            addEmptyCardNote(ctx);
            return;
        }
        if (!st.topPeople.isEmpty()) {
            addSubLabel(ctx, t("Люди", "People"));
            final LinearLayout box = makeGlassBox(ctx, 12);
            final int max = Math.max(1, st.topPeople.get(0).sentCount);
            for (int i = 0; i < Math.min(7, st.topPeople.size()); i++) {
                box.addView(makePeerGlassRow(ctx, i + 1, st.topPeople.get(i), max), LayoutHelper.createLinear(-1, -2));
            }
            cardContent.addView(box, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));
        }
        if (!st.topGroups.isEmpty()) {
            addSubLabel(ctx, t("Группы", "Groups"));
            final LinearLayout box = makeGlassBox(ctx, 12);
            final int max = Math.max(1, st.topGroups.get(0).sentCount);
            for (int i = 0; i < Math.min(5, st.topGroups.size()); i++) {
                box.addView(makePeerGlassRow(ctx, i + 1, st.topGroups.get(i), max), LayoutHelper.createLinear(-1, -2));
            }
            cardContent.addView(box, LayoutHelper.createLinear(-1, -2));
        }
    }

    // ---- Card 2: Interactive Compatibility ----------------------------------------------------

    private void buildCard2Compatibility(Context ctx, IosgramWrappedStore.PeriodStats st) {
        addKicker(ctx, t("СОВМЕСТИМОСТЬ", "COMPATIBILITY"));
        addCardTitle(ctx, t("С кем вы на одной волне", "Your best match"));
        addCardSub(ctx, t("Нажми на собеседника, чтобы сравнить 5 факторов и узнать, почему такой балл",
            "Tap a person to inspect 5 factors and see why you match"));

        if (st.compatibility.isEmpty()) {
            addEmptyCardNote(ctx);
            return;
        }
        if (selectedCompatIdx >= st.compatibility.size()) selectedCompatIdx = 0;

        // Interactive avatar chip row
        final HorizontalScrollView hs = new HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout chipRow = new LinearLayout(ctx);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < st.compatibility.size(); i++) {
            final int idx = i;
            final IosgramWrappedStore.CompatInfo ci = st.compatibility.get(i);
            final boolean sel = (idx == selectedCompatIdx);
            final LinearLayout chip = new LinearLayout(ctx);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(dp(6), dp(5), dp(11), dp(5));
            chip.setBackground(makeNeutralChipBg(sel, 20));
            chip.addView(makeAvatar(ctx, ci.peer.dialogId, ci.peer.name, 26), LayoutHelper.createLinear(26, 26, 0, 0, 7, 0));
            final TextView nm = label(ctx, 12.5f, sel ? IosFonts.semibold() : IosFonts.medium(), 0xFFFFFFFF);
            nm.setText(firstWord(ci.peer.name) + " " + ci.score + "%");
            nm.setSingleLine(true);
            chip.addView(nm, LayoutHelper.createLinear(-2, -2));
            chip.setOnClickListener(v -> {
                if (selectedCompatIdx != idx) {
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    selectedCompatIdx = idx;
                    renderCurrentCard();
                }
            });
            chipRow.addView(chip, LayoutHelper.createLinear(-2, -2, 0, 0, 8, 0));
        }
        hs.addView(chipRow);
        cardContent.addView(hs, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 14));

        // Selected person spotlight
        final IosgramWrappedStore.CompatInfo ci = st.compatibility.get(selectedCompatIdx);
        final LinearLayout spot = makeGlassBox(ctx, 18);
        final LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(makeAvatar(ctx, ci.peer.dialogId, ci.peer.name, 52), LayoutHelper.createLinear(52, 52, 0, 0, 14, 0));
        final LinearLayout hCol = new LinearLayout(ctx);
        hCol.setOrientation(LinearLayout.VERTICAL);
        final TextView pName = label(ctx, 18f, IosFonts.bold(), 0xFFFFFFFF);
        pName.setText(ci.peer.name);
        pName.setSingleLine(true);
        pName.setEllipsize(TextUtils.TruncateAt.END);
        hCol.addView(pName, LayoutHelper.createLinear(-1, -2));
        final TextView pVerd = label(ctx, 13.5f, IosFonts.medium(), 0xE0FFFFFF);
        pVerd.setText(Emoji.replaceEmoji(ci.verdict, pVerd.getPaint().getFontMetricsInt(), false));
        hCol.addView(pVerd, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
        head.addView(hCol, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));
        final TextView bigPct = label(ctx, 34f, IosFonts.bold(), 0xFFFFFFFF);
        bigPct.setText(ci.score + "%");
        head.addView(bigPct, LayoutHelper.createLinear(-2, -2));
        spot.addView(head, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));

        // 5 factor bars
        addGlassFactorBar(ctx, spot, t("Взаимность 50/50", "50/50 balance"), ci.reciprocity, 0xFFC084FC);
        addGlassFactorBar(ctx, spot, t("Ритм часов", "Hour rhythm"), ci.rhythm, 0xFF38BDF8);
        addGlassFactorBar(ctx, spot, t("Постоянство", "Consistency"), ci.consistency, 0xFF4ADE80);
        addGlassFactorBar(ctx, spot, t("Глубина тем", "Depth"), ci.depth, 0xFFFBBF24);
        addGlassFactorBar(ctx, spot, t("Эмоции и живость", "Emotion & vibe"), ci.emotion, 0xFFFB7185);
        cardContent.addView(spot, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

        // Concrete "Why" reasons
        final LinearLayout why = makeGlassBox(ctx, 15);
        final TextView wk = label(ctx, 11.5f, IosFonts.semibold(), 0xC2FFFFFF);
        wk.setText(t("ПОЧЕМУ ТАКАЯ СОВМЕСТИМОСТЬ", "WHY YOU MATCH"));
        why.addView(wk, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
        for (String r : ci.reasons) {
            final TextView rv = label(ctx, 13.5f, IosFonts.regular(), 0xF0FFFFFF);
            rv.setText("— " + r);
            why.addView(rv, LayoutHelper.createLinear(-1, -2, 0, 3, 0, 3));
        }
        cardContent.addView(why, LayoutHelper.createLinear(-1, -2));
    }

    // ---- Card 3: Channels (Separate page: own channels + lightweight favorite foreign) --------

    private void buildCard3Channels(Context ctx, IosgramWrappedStore.PeriodStats st) {
        addKicker(ctx, t("ИТОГИ КАНАЛОВ", "CHANNELS"));
        final boolean hasOwn = !st.ownChannels.isEmpty() && st.ownChannelsPosts > 0;
        addCardTitle(ctx, hasOwn
            ? t("Твои каналы и охват", "Your channels & reach")
            : t("Любимый канал", "Your favorite channel"));
        addCardSub(ctx, hasOwn
            ? t("Полная статистика считается только для твоих каналов; чужие не скачиваются",
                "Full stats are collected strictly for your own channels; foreign histories are never downloaded")
            : t("Чужие каналы не скачиваются — рейтинг строится только по твоим пересылкам, комментариям и реакциям",
                "Foreign channel histories are never downloaded — ranked strictly by your forwards, comments & reactions"));

        if (hasOwn) {
            addGlassKpiPair(ctx,
                fmt(st.ownChannelsPosts), t("опубликовано постов", "posts published"),
                fmt(st.ownChannelsViews), t("всего просмотров", "total views"));
            addGlassKpiPair(ctx,
                fmt(st.ownChannelsReactions), t("реакций собрано", "reactions earned"),
                fmt(st.ownChannelsForwards), t("репостов", "shares / forwards"));

            final float totalEr = st.ownChannelsViews > 0
                ? Math.min(100f, ((st.ownChannelsReactions + st.ownChannelsForwards) * 100f) / st.ownChannelsViews)
                : 0f;
            final TextView erTv = label(ctx, 13f, IosFonts.semibold(), 0xE6FFFFFF);
            erTv.setText(t("Средняя вовлечённость (ER): ", "Average engagement (ER): ")
                + String.format(Locale.US, "%.1f%%", totalEr));
            cardContent.addView(erTv, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 10));

            final LinearLayout chBox = makeGlassBox(ctx, 12);
            for (int i = 0; i < Math.min(5, st.ownChannels.size()); i++) {
                final IosgramWrappedStore.OwnChannelAgg oc = st.ownChannels.get(i);
                final LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(7), 0, dp(7));
                row.addView(makeAvatar(ctx, oc.dialogId, oc.title, 36), LayoutHelper.createLinear(36, 36, 0, 0, 10, 0));
                final LinearLayout col = new LinearLayout(ctx);
                col.setOrientation(LinearLayout.VERTICAL);
                final TextView nm = label(ctx, 14.5f, IosFonts.semibold(), 0xFFFFFFFF);
                nm.setText(oc.title);
                nm.setSingleLine(true);
                nm.setEllipsize(TextUtils.TruncateAt.END);
                col.addView(nm, LayoutHelper.createLinear(-1, -2));
                final TextView meta = label(ctx, 12f, IosFonts.regular(), 0xCCFFFFFF);
                meta.setText(fmt(oc.postCount) + " " + plural(oc.postCount, "пост", "поста", "постов", "post", "posts")
                    + ", " + fmt(oc.viewsSum) + " " + t("просм.", "views")
                    + ", ER " + String.format(Locale.US, "%.1f%%", oc.engagementRatePct()));
                col.addView(meta, LayoutHelper.createLinear(-1, -2, 0, 1, 0, 0));
                row.addView(col, LayoutHelper.createLinear(0, -2, 1f));
                chBox.addView(row, LayoutHelper.createLinear(-1, -2));
            }
            cardContent.addView(chBox, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

            // Best post spotlight
            IosgramWrappedStore.OwnChannelAgg bestCh = null;
            for (IosgramWrappedStore.OwnChannelAgg oc : st.ownChannels) {
                if (oc.bestPostId > 0 && (bestCh == null || oc.bestPostViews > bestCh.bestPostViews)) bestCh = oc;
            }
            if (bestCh != null) {
                final LinearLayout bp = makeGlassBox(ctx, 14);
                final TextView bk = label(ctx, 11f, IosFonts.semibold(), 0xC4FFFFFF);
                bk.setText(t("ЛУЧШИЙ ПОСТ ГОДА — ", "BEST POST — ") + bestCh.title.toUpperCase(currentLocale()));
                bp.addView(bk, LayoutHelper.createLinear(-1, -2));
                final TextView bt = label(ctx, 13.5f, IosFonts.regular(), 0xFFFFFFFF);
                bt.setText(TextUtils.isEmpty(bestCh.bestPostText)
                    ? t("Медиа-пост без подписи", "Media post without caption")
                    : ("«" + bestCh.bestPostText + "»"));
                bp.addView(bt, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 6));
                final TextView bm = label(ctx, 12f, IosFonts.medium(), 0xCCFFFFFF);
                bm.setText(fmt(bestCh.bestPostViews) + " " + t("просмотров", "views")
                    + ", " + fmt(bestCh.bestPostReactions) + " " + t("реакций", "reactions")
                    + (bestCh.bestPostDate > 0 ? (" (" + formatUnixDay(bestCh.bestPostDate) + ")") : ""));
                bp.addView(bm, LayoutHelper.createLinear(-1, -2));
                cardContent.addView(bp, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));
            }
        }

        // Favorite foreign channels (activity-only!)
        if (!st.favChannels.isEmpty()) {
            addSubLabel(ctx, Emoji.replaceEmoji("⭐ " + t("Любимый канал (чужие)", "Favorite channel"),
                label(ctx, 12.5f, IosFonts.semibold(), 0xFFFFFFFF).getPaint().getFontMetricsInt(), false));
            final LinearLayout favBox = makeGlassBox(ctx, 14);
            final int lim = hasOwn ? 3 : 5;
            for (int i = 0; i < Math.min(lim, st.favChannels.size()); i++) {
                final IosgramWrappedStore.FavChannelAgg fc = st.favChannels.get(i);
                final LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(6), 0, dp(6));
                row.addView(makeAvatar(ctx, -fc.channelId, fc.title, i == 0 ? 40 : 32),
                    LayoutHelper.createLinear(i == 0 ? 40 : 32, i == 0 ? 40 : 32, 0, 0, 10, 0));
                final LinearLayout col = new LinearLayout(ctx);
                col.setOrientation(LinearLayout.VERTICAL);
                final TextView nm = label(ctx, i == 0 ? 15.5f : 14f, i == 0 ? IosFonts.bold() : IosFonts.medium(), 0xFFFFFFFF);
                nm.setText((i + 1) + ". " + fc.title);
                nm.setSingleLine(true);
                nm.setEllipsize(TextUtils.TruncateAt.END);
                col.addView(nm, LayoutHelper.createLinear(-1, -2));
                final TextView sig = label(ctx, 12f, IosFonts.regular(), 0xCCFFFFFF);
                sig.setText(t("Пересылок: ", "Forwards: ") + fc.fwdCount
                    + ", " + t("комментариев: ", "comments: ") + fc.commentCount
                    + ", " + t("реакций: ", "reactions: ") + fc.reactionCount);
                col.addView(sig, LayoutHelper.createLinear(-1, -2, 0, 1, 0, 0));
                row.addView(col, LayoutHelper.createLinear(0, -2, 1f));
                favBox.addView(row, LayoutHelper.createLinear(-1, -2));
            }
            cardContent.addView(favBox, LayoutHelper.createLinear(-1, -2));
        } else if (!hasOwn) {
            final LinearLayout note = makeGlassBox(ctx, 16);
            final TextView nt = label(ctx, 14f, IosFonts.regular(), 0xDBFFFFFF);
            nt.setText(t("Пока не найдено ни своих каналов с постами, ни пересылок/реакций в чужих каналах за этот период.",
                "No own-channel posts or foreign-channel activity signals found for this period yet."));
            note.addView(nt, LayoutHelper.createLinear(-1, -2));
            cardContent.addView(note, LayoutHelper.createLinear(-1, -2));
        }
    }

    // ---- Card 4: Chronotype & 24h Rhythm ------------------------------------------------------

    private void buildCard4Chronotype(Context ctx, IosgramWrappedStore.PeriodStats st) {
        addKicker(ctx, t("ХРОНОТИП И РИТМ", "CHRONOTYPE & RHYTHM"));
        final String[] chrono = computeChronotype(st);
        final TextView title = label(ctx, 25f, IosFonts.bold(), 0xFFFFFFFF);
        title.setText(Emoji.replaceEmoji(chrono[0], title.getPaint().getFontMetricsInt(), false));
        cardContent.addView(title, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 2));
        addCardSub(ctx, chrono[1]);

        final LinearLayout box = makeGlassBox(ctx, 14);
        final TextView pk = label(ctx, 13f, IosFonts.semibold(), 0xE6FFFFFF);
        pk.setText(t("Пиковый час: ", "Peak hour: ")
            + String.format(Locale.US, "%02d:00 – %02d:00", st.peakHour, (st.peakHour + 1) % 24)
            + " (" + fmt(st.byHour[st.peakHour]) + ")");
        box.addView(pk, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
        final String[] hLabs = new String[24];
        for (int i = 0; i < 24; i++) hLabs[i] = (i % 6 == 0) ? String.valueOf(i) : "";
        box.addView(new GlassBarChart(ctx, st.byHour, hLabs, st.peakHour, 0xFFFFFFFF),
            LayoutHelper.createLinear(-1, 140));
        cardContent.addView(box, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

        final int tot = Math.max(1, st.sentMessages);
        addGlassKpiPair(ctx,
            Math.round(st.nightMessages * 100f / tot) + "%", t("ночь (00–06)", "night (00–06)"),
            Math.round(st.morningMessages * 100f / tot) + "%", t("утро (06–12)", "morning (06–12)"));
        addGlassKpiPair(ctx,
            Math.round(st.afternoonMessages * 100f / tot) + "%", t("день (12–18)", "afternoon (12–18)"),
            Math.round(st.eveningMessages * 100f / tot) + "%", t("вечер (18–24)", "evening (18–24)"));

        final int wTot = Math.max(1, st.weekdayMessages + st.weekendMessages);
        final int wdPct = Math.round(st.weekdayMessages * 100f / wTot);
        final LinearLayout split = makeGlassBox(ctx, 14);
        final TextView sl = label(ctx, 13f, IosFonts.medium(), 0xE6FFFFFF);
        sl.setText(t("Будни: ", "Weekdays: ") + wdPct + "%, " + t("выходные: ", "weekends: ") + (100 - wdPct) + "%");
        split.addView(sl, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        split.addView(new IosgramStatsCharts.SplitBar(ctx, st.weekdayMessages, st.weekendMessages, 0xFFFFFFFF, 0x80FFFFFF),
            LayoutHelper.createLinear(-1, 8));
        cardContent.addView(split, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));
    }

    // ---- Card 5: Streaks & 12 Months ----------------------------------------------------------

    private void buildCard5StreaksAndMonths(Context ctx, IosgramWrappedStore.PeriodStats st) {
        addKicker(ctx, t("СЕРИИ И КАЛЕНДАРЬ", "STREAKS & CALENDAR"));
        addCardTitle(ctx, t("Как прошёл год по месяцам", "Month by month"));
        addCardSub(ctx, t("Самый насыщенный месяц — ", "Busiest month — ") + monthFullName(st.peakMonth)
            + " (" + fmt(st.byMonth[st.peakMonth]) + ")");

        addGlassKpiPair(ctx,
            st.longestStreak + " " + plural(st.longestStreak, "день", "дня", "дней", "day", "days"),
            t("лучшая серия подряд", "longest streak"),
            st.currentStreak + " " + plural(st.currentStreak, "день", "дня", "дней", "day", "days"),
            t("текущая серия", "current streak"));

        if (!TextUtils.isEmpty(st.busiestDayKey)) {
            final LinearLayout bd = makeGlassBox(ctx, 13);
            final TextView bt = label(ctx, 13.5f, IosFonts.semibold(), 0xFFFFFFFF);
            bt.setText(Emoji.replaceEmoji("🔥 " + t("Рекордный день: ", "Peak day: ")
                + formatDayKeyPretty(st.busiestDayKey) + " — " + fmt(st.busiestDayCount) + " "
                + plural(st.busiestDayCount, "сообщение", "сообщения", "сообщений", "message", "messages"),
                bt.getPaint().getFontMetricsInt(), false));
            bd.addView(bt, LayoutHelper.createLinear(-1, -2));
            cardContent.addView(bd, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
        }

        final String[] mShort = IosgramConfig.isRussian()
            ? new String[]{"Я", "Ф", "М", "А", "М", "И", "И", "А", "С", "О", "Н", "Д"}
            : new String[]{"J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"};
        final LinearLayout mBox = makeGlassBox(ctx, 14);
        final TextView ml = label(ctx, 12f, IosFonts.semibold(), 0xCCFFFFFF);
        ml.setText(t("12 МЕСЯЦЕВ", "12 MONTHS"));
        mBox.addView(ml, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        mBox.addView(new GlassBarChart(ctx, st.byMonth, mShort, st.peakMonth, 0xFFFFFFFF),
            LayoutHelper.createLinear(-1, 136));
        cardContent.addView(mBox, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

        final String[] wShort = IosgramConfig.isRussian()
            ? new String[]{"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"}
            : new String[]{"Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"};
        final LinearLayout wBox = makeGlassBox(ctx, 14);
        final TextView wl = label(ctx, 12f, IosFonts.semibold(), 0xCCFFFFFF);
        wl.setText(t("ДНИ НЕДЕЛИ", "WEEKDAYS"));
        wBox.addView(wl, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        wBox.addView(new GlassBarChart(ctx, st.byWeekday, wShort, st.peakWeekday, 0xFFE2E8F0),
            LayoutHelper.createLinear(-1, 96));
        cardContent.addView(wBox, LayoutHelper.createLinear(-1, -2));
    }

    // ---- Card 6: Media & Format ---------------------------------------------------------------

    private void buildCard6Media(Context ctx, IosgramWrappedStore.PeriodStats st) {
        addKicker(ctx, t("МЕДИА И ФОРМАТ", "MEDIA & FORMAT"));
        addCardTitle(ctx, fmt(st.mediaTotal()) + " " + t("вложений", "media items"));
        addCardSub(ctx, t("Только файлы и форматы, отправленные лично тобой", "Only media sent personally by you"));

        final List<Object[]> items = new ArrayList<>();
        if (st.photosCount > 0) items.add(new Object[]{"📷 " + t("Фото", "Photos"), st.photosCount, 0xFF38BDF8});
        if (st.videosCount > 0) items.add(new Object[]{"🎬 " + t("Видео", "Videos"), st.videosCount, 0xFFFBBF24});
        if (st.stickersCount > 0) items.add(new Object[]{"✨ " + t("Стикеры", "Stickers"), st.stickersCount, 0xFFC084FC});
        if (st.voiceCount > 0) items.add(new Object[]{"🎤 " + t("Голосовые", "Voice notes"), st.voiceCount, 0xFFFB7185});
        if (st.roundCount > 0) items.add(new Object[]{"⭕ " + t("Кружки", "Video notes"), st.roundCount, 0xFF818CF8});
        if (st.gifsCount > 0) items.add(new Object[]{"🎞️ GIF", st.gifsCount, 0xFF4ADE80});
        if (st.musicCount > 0) items.add(new Object[]{"🎵 " + t("Музыка", "Music"), st.musicCount, 0xFFF472B6});
        if (st.filesCount > 0) items.add(new Object[]{"📎 " + t("Файлы", "Files"), st.filesCount, 0xFF94A3B8});
        if (st.linksCount > 0) items.add(new Object[]{"🔗 " + t("Ссылки", "Links"), st.linksCount, 0xFF67E8F9});

        Collections.sort(items, (a, b) -> Integer.compare((Integer) b[1], (Integer) a[1]));

        if (!items.isEmpty()) {
            final LinearLayout box = makeGlassBox(ctx, 14);
            final int max = Math.max(1, (Integer) items.get(0)[1]);
            for (Object[] it : items) {
                final String nm = (String) it[0];
                final int cnt = (Integer) it[1];
                final int col = (Integer) it[2];
                addGlassCountBar(ctx, box, nm, cnt, max, col);
            }
            cardContent.addView(box, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
        }

        if (st.voiceSeconds > 0) {
            addGlassKpiPair(ctx,
                formatDuration(st.voiceSeconds), t("голоса и кружков", "voice & rounds time"),
                fmt(st.repliesCount), t("ответов (реплаев)", "replies sent"));
        } else {
            addGlassKpiPair(ctx,
                fmt(st.repliesCount), t("ответов (реплаев)", "replies sent"),
                fmt(st.forwardsCount), t("переслано постов", "forwarded items"));
        }
        if (st.editedCount > 0) {
            final LinearLayout ed = makeGlassBox(ctx, 13);
            final TextView et = label(ctx, 13f, IosFonts.medium(), 0xE0FFFFFF);
            et.setText(t("Отредактированных сообщений: ", "Edited messages: ") + fmt(st.editedCount)
                + (st.forwardsCount > 0 && st.voiceSeconds > 0 ? (", " + t("пересылок: ", "forwards: ") + fmt(st.forwardsCount)) : ""));
            ed.addView(et, LayoutHelper.createLinear(-1, -2));
            cardContent.addView(ed, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
        }
    }

    // ---- Card 7: Stickers & Emoji -------------------------------------------------------------

    private void buildCard7StickersAndEmoji(Context ctx, IosgramWrappedStore.PeriodStats st) {
        addKicker(ctx, t("ЭМОЦИИ ГОДА", "EMOTIONS"));
        addCardTitle(ctx, t("Любимые стикеры и эмодзи", "Top stickers & emoji"));
        addCardSub(ctx, t("Стикеры хранятся только как метаданные, без лишних файлов в памяти",
            "Stickers store lightweight metadata only, without caching heavy files"));

        if (!st.topStickers.isEmpty()) {
            addSubLabel(ctx, t("Топ стикеров", "Top stickers"));
            final LinearLayout box = makeGlassBox(ctx, 12);
            final int lim = Math.min(9, st.topStickers.size());
            LinearLayout row = null;
            for (int i = 0; i < lim; i++) {
                if (i % 3 == 0) {
                    row = new LinearLayout(ctx);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    box.addView(row, LayoutHelper.createLinear(-1, -2, 0, i == 0 ? 0 : 8, 0, 0));
                }
                final StickerStat s = st.topStickers.get(i);
                final LinearLayout cell = new LinearLayout(ctx);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(dp(4), dp(6), dp(4), dp(6));
                cell.setBackground(makeNeutralChipBg(false, 16));
                if (s.document != null) {
                    final BackupImageView img = new BackupImageView(ctx);
                    img.setAspectFit(true);
                    img.setImage(ImageLocation.getForDocument(s.document), "64_64", "webp", null, s.document);
                    cell.addView(img, LayoutHelper.createLinear(56, 56));
                } else {
                    final TextView em = label(ctx, 32f, IosFonts.regular(), 0xFFFFFFFF);
                    em.setGravity(Gravity.CENTER);
                    em.setText(Emoji.replaceEmoji(TextUtils.isEmpty(s.altEmoji) ? "✨" : s.altEmoji, em.getPaint().getFontMetricsInt(), false));
                    cell.addView(em, LayoutHelper.createLinear(56, 56));
                }
                final TextView cnt = label(ctx, 12f, IosFonts.semibold(), 0xD9FFFFFF);
                cnt.setText("×" + s.count);
                cell.addView(cnt, LayoutHelper.createLinear(-2, -2, 0, 3, 0, 0));
                row.addView(cell, LayoutHelper.createLinear(0, -2, 1f, 3, 0, 3, 0));
            }
            for (int r = lim % 3; r != 0 && r < 3; r++) {
                row.addView(new View(ctx), LayoutHelper.createLinear(0, 1, 1f, 3, 0, 3, 0));
            }
            cardContent.addView(box, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));
        }

        if (!st.topEmoji.isEmpty()) {
            addSubLabel(ctx, t("Топ эмодзи", "Top emoji"));
            final LinearLayout eBox = makeGlassBox(ctx, 12);
            final int lim = Math.min(12, st.topEmoji.size());
            LinearLayout row = null;
            for (int i = 0; i < lim; i++) {
                if (i % 4 == 0) {
                    row = new LinearLayout(ctx);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    eBox.addView(row, LayoutHelper.createLinear(-1, -2, 0, i == 0 ? 0 : 8, 0, 0));
                }
                final Map.Entry<String, Integer> e = st.topEmoji.get(i);
                final LinearLayout cell = new LinearLayout(ctx);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                final TextView em = label(ctx, 28f, IosFonts.regular(), 0xFFFFFFFF);
                em.setText(Emoji.replaceEmoji(e.getKey(), em.getPaint().getFontMetricsInt(), false));
                cell.addView(em, LayoutHelper.createLinear(-2, -2));
                final TextView c = label(ctx, 11.5f, IosFonts.semibold(), 0xCCFFFFFF);
                c.setText(fmt(e.getValue()));
                cell.addView(c, LayoutHelper.createLinear(-2, -2, 0, 2, 0, 0));
                row.addView(cell, LayoutHelper.createLinear(0, -2, 1f));
            }
            for (int r = lim % 4; r != 0 && r < 4; r++) {
                row.addView(new View(ctx), LayoutHelper.createLinear(0, 1, 1f));
            }
            cardContent.addView(eBox, LayoutHelper.createLinear(-1, -2));
        }
        if (st.topStickers.isEmpty() && st.topEmoji.isEmpty()) addEmptyCardNote(ctx);
    }

    // ---- Card 8: Vocabulary, Style & Highlights -----------------------------------------------

    private void buildCard8VocabularyAndHighlights(Context ctx, IosgramWrappedStore.PeriodStats st) {
        addKicker(ctx, t("СЛОВАРЬ И СТИЛЬ", "VOCABULARY & STYLE"));
        final int bookPages = Math.max(1, (int) Math.round(st.wordsWritten / 275.0));
        addCardTitle(ctx, fmt(st.wordsWritten) + " " + t("слов", "words"));
        addCardSub(ctx, t("Это примерно как книга на ", "That's roughly a book of ") + fmt(bookPages)
            + " " + plural(bookPages, "страницу", "страницы", "страниц", "page", "pages"));

        addGlassKpiPair(ctx,
            fmt(st.questionsCount), t("вопросов (?)", "questions (?)"),
            fmt(st.laughsCount), t("весёлых сообщений", "laughs"));

        if (!st.topWords.isEmpty()) {
            addSubLabel(ctx, t("Главные слова", "Signature words"));
            final LinearLayout wBox = makeGlassBox(ctx, 14);
            final int max = Math.max(1, st.topWords.get(0).getValue());
            for (int i = 0; i < Math.min(10, st.topWords.size()); i++) {
                final Map.Entry<String, Integer> e = st.topWords.get(i);
                addGlassCountBar(ctx, wBox, e.getKey(), e.getValue(), max, 0xFFFFFFFF);
            }
            cardContent.addView(wBox, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
        }

        if (st.highlight != null) {
            if (st.highlight.firstTs > 0 && !TextUtils.isEmpty(st.highlight.firstText)) {
                final LinearLayout fb = makeGlassBox(ctx, 14);
                final TextView fk = label(ctx, 11f, IosFonts.semibold(), 0xC4FFFFFF);
                fk.setText(t("ПЕРВОЕ СООБЩЕНИЕ — ", "FIRST MESSAGE — ") + formatUnixDay(st.highlight.firstTs)
                    + " (" + st.highlight.firstChat + ")");
                fb.addView(fk, LayoutHelper.createLinear(-1, -2));
                final TextView ft = label(ctx, 13.5f, IosFonts.regular(), 0xFFFFFFFF);
                ft.setText("«" + st.highlight.firstText + "»");
                fb.addView(ft, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));
                cardContent.addView(fb, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
            }
            if (st.highlight.longestLen > 0 && !TextUtils.isEmpty(st.highlight.longestText)) {
                final LinearLayout lb = makeGlassBox(ctx, 14);
                final TextView lk = label(ctx, 11f, IosFonts.semibold(), 0xC4FFFFFF);
                lk.setText(t("САМОЕ ДЛИННОЕ (", "LONGEST MESSAGE (") + fmt(st.highlight.longestLen)
                    + " " + t("симв.) — ", "chars) — ") + st.highlight.longestChat);
                lb.addView(lk, LayoutHelper.createLinear(-1, -2));
                final TextView lt = label(ctx, 13f, IosFonts.regular(), 0xF0FFFFFF);
                lt.setText("«" + st.highlight.longestText + "»");
                lb.addView(lt, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));
                cardContent.addView(lb, LayoutHelper.createLinear(-1, -2));
            }
        }
    }

    // ---- Card 9: Interactive Memory Quiz («Помнишь ли ты <Y>?») -------------------------------

    private void buildCard9MemoryQuiz(Context ctx, IosgramWrappedStore.PeriodStats st) {
        final String yrTxt = targetYear > 0 ? String.valueOf(targetYear) : t("свою историю", "your history");
        addKicker(ctx, t("ИНТЕРАКТИВНЫЙ КВИЗ", "MEMORY QUIZ"));
        addCardTitle(ctx, t("Помнишь ли ты ", "How well do you know ") + yrTxt + "?");

        if (quizQuestions.isEmpty()) {
            addCardSub(ctx, t("Собери чуть больше данных, и здесь появятся персональные вопросы по твоей истории!",
                "Sync a bit more data to unlock personalized trivia questions from your history!"));
            addEmptyCardNote(ctx);
            return;
        }

        if (quizDone) {
            final int total = quizQuestions.size();
            final LinearLayout res = makeGlassBox(ctx, 20);
            final TextView sc = label(ctx, 48f, IosFonts.bold(), 0xFFFFFFFF);
            sc.setText(quizScore + " / " + total);
            sc.setGravity(Gravity.CENTER);
            res.addView(sc, LayoutHelper.createLinear(-1, -2));

            final String rank;
            if (quizScore == total) rank = t("🏆 Феноменальная память!", "🏆 Photographic memory!");
            else if (quizScore >= Math.max(1, total - 1)) rank = t("✨ Почти безупречно!", "✨ Nearly flawless!");
            else if (quizScore >= total / 2 + 1) rank = t("💫 Хорошо помнишь год", "💫 Solid recall!");
            else rank = t("🎲 Год был полон сюрпризов!", "🎲 Full of surprises!");
            final TextView rt = label(ctx, 18f, IosFonts.bold(), 0xFFFFFFFF);
            rt.setGravity(Gravity.CENTER);
            rt.setText(Emoji.replaceEmoji(rank, rt.getPaint().getFontMetricsInt(), false));
            res.addView(rt, LayoutHelper.createLinear(-1, -2, 0, 6, 0, 8));

            final TextView sub = label(ctx, 13.5f, IosFonts.regular(), 0xD9FFFFFF);
            sub.setGravity(Gravity.CENTER);
            sub.setText(t("Результат автоматически добавлен на итоговый постер (карточка 12).",
                "Your score is now featured on the final summary poster (card 12)."));
            res.addView(sub, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 16));

            final TextView replay = makeGlassActionBtn(ctx, t("Сыграть ещё раз", "Play Again"), () -> {
                rebuildQuiz(st, targetYear);
                renderCurrentCard();
            });
            res.addView(replay, LayoutHelper.createLinear(-1, 44));
            cardContent.addView(res, LayoutHelper.createLinear(-1, -2, 0, 10, 0, 0));
            return;
        }

        final QuizQuestion q = quizQuestions.get(Math.min(quizStep, quizQuestions.size() - 1));
        addCardSub(ctx, t("Вопрос ", "Question ") + (quizStep + 1) + " / " + quizQuestions.size()
            + "   " + t("Счёт: ", "Score: ") + quizScore);

        final LinearLayout qBox = makeGlassBox(ctx, 16);
        final TextView qp = label(ctx, 17f, IosFonts.semibold(), 0xFFFFFFFF);
        qp.setText(Emoji.replaceEmoji(q.prompt, qp.getPaint().getFontMetricsInt(), false));
        qBox.addView(qp, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));

        for (int i = 0; i < q.options.length; i++) {
            final int optIdx = i;
            final TextView btn = label(ctx, 14.5f, IosFonts.semibold(), 0xFFFFFFFF);
            btn.setText(Emoji.replaceEmoji(q.options[i], btn.getPaint().getFontMetricsInt(), false));
            btn.setPadding(dp(14), dp(12), dp(14), dp(12));
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(16));
            if (quizChosen == -1) {
                bg.setColor(0x1FFFFFFF);
                bg.setStroke(Math.max(1, dp(0.7f)), 0x38FFFFFF);
            } else if (optIdx == q.correctIdx) {
                bg.setColor(0x8C22C55E);
                bg.setStroke(dp(1.2f), 0xFF86EFAC);
            } else if (optIdx == quizChosen) {
                bg.setColor(0x8CEF4444);
                bg.setStroke(dp(1.2f), 0xFFFCA5A5);
            } else {
                bg.setColor(0x12FFFFFF);
                btn.setAlpha(0.55f);
            }
            btn.setBackground(bg);
            btn.setOnClickListener(v -> {
                if (quizChosen != -1) return;
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                quizChosen = optIdx;
                if (optIdx == q.correctIdx) quizScore++;
                renderCurrentCard();
            });
            qBox.addView(btn, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        }

        if (quizChosen != -1) {
            final boolean ok = (quizChosen == q.correctIdx);
            final TextView fb = label(ctx, 13.5f, IosFonts.medium(), ok ? 0xFFBBF7D0 : 0xFFFECACA);
            final String fbRaw = (ok ? t("✓ Верно! ", "✓ Correct! ") : t("✕ Мимо. ", "✕ Not quite. ")) + q.explanation;
            fb.setText(Emoji.replaceEmoji(fbRaw, fb.getPaint().getFontMetricsInt(), false));
            qBox.addView(fb, LayoutHelper.createLinear(-1, -2, 0, 6, 0, 12));

            final boolean isLast = quizStep + 1 >= quizQuestions.size();
            final TextView next = makeGlassActionBtn(ctx,
                isLast ? t("Показать результат", "See Result") : t("Следующий вопрос →", "Next Question →"),
                () -> {
                    if (isLast) {
                        quizDone = true;
                    } else {
                        quizStep++;
                        quizChosen = -1;
                    }
                    renderCurrentCard();
                });
            qBox.addView(next, LayoutHelper.createLinear(-1, 44));
        }
        cardContent.addView(qBox, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));
    }

    private void rebuildQuiz(IosgramWrappedStore.PeriodStats st, int year) {
        quizYear = year;
        quizQuestions = new ArrayList<>();
        quizStep = 0;
        quizScore = 0;
        quizChosen = -1;
        quizDone = false;
        if (st == null || st.sentMessages < 5) return;

        final Random rnd = new Random(year * 131L + st.sentMessages + System.nanoTime());

        // Q1: Top person
        if (st.topPeople.size() >= 3) {
            final List<String> opts = new ArrayList<>();
            final String ans = st.topPeople.get(0).name;
            opts.add(ans);
            for (int i = 1; i < st.topPeople.size() && opts.size() < 4; i++) {
                final String nm = st.topPeople.get(i).name;
                if (!opts.contains(nm)) opts.add(nm);
            }
            if (opts.size() >= 3) {
                Collections.shuffle(opts, rnd);
                quizQuestions.add(new QuizQuestion(
                    t("Кому ты отправил(а) больше всего сообщений?", "Who did you message the most?"),
                    opts.toArray(new String[0]), opts.indexOf(ans),
                    ans + " — " + fmt(st.topPeople.get(0).sentCount) + " " + t("сообщений.", "messages.")));
            }
        }

        // Q2: Peak hour
        {
            final String ans = String.format(Locale.US, "%02d:00 – %02d:00", st.peakHour, (st.peakHour + 1) % 24);
            final List<String> opts = new ArrayList<>();
            opts.add(ans);
            final int[] offsets = {4, 8, 13, 17, 20};
            for (int off : offsets) {
                final int h = (st.peakHour + off) % 24;
                final String cand = String.format(Locale.US, "%02d:00 – %02d:00", h, (h + 1) % 24);
                if (!opts.contains(cand)) opts.add(cand);
                if (opts.size() == 4) break;
            }
            Collections.shuffle(opts, rnd);
            quizQuestions.add(new QuizQuestion(
                t("В какой час ты был(а) активнее всего?", "What was your peak texting hour?"),
                opts.toArray(new String[0]), opts.indexOf(ans),
                t("В ", "During ") + ans + t(" отправлено ", " you sent ") + fmt(st.byHour[st.peakHour]) + "."));
        }

        // Q3: Top emoji (deduplicated ignoring variation selectors so ❤️ and ❤ never collide)
        if (st.topEmoji.size() >= 2) {
            final String ans = st.topEmoji.get(0).getKey();
            final int ansCnt = st.topEmoji.get(0).getValue();
            final List<String> opts = new ArrayList<>();
            final LinkedHashSet<String> seenBase = new LinkedHashSet<>();
            opts.add(ans);
            seenBase.add(stripEmojiVs(ans));
            for (int i = 1; i < st.topEmoji.size() && opts.size() < 4; i++) {
                final String em = st.topEmoji.get(i).getKey();
                if (seenBase.add(stripEmojiVs(em))) opts.add(em);
            }
            final String[] decoys = {"😂", "❤️", "🔥", "😭", "✨", "👍"};
            for (String dc : decoys) {
                if (opts.size() >= 4) break;
                if (seenBase.add(stripEmojiVs(dc))) opts.add(dc);
            }
            Collections.shuffle(opts, rnd);
            final String timesWord = IosgramConfig.isRussian()
                ? (" " + pluralRu(ansCnt, "раз", "раза", "раз") + ".")
                : (ansCnt == 1 ? " time." : " times.");
            quizQuestions.add(new QuizQuestion(
                t("Какой эмодзи стал твоим #1?", "Which emoji was your #1?"),
                opts.toArray(new String[0]), opts.indexOf(ans),
                ans + t(" встретился ", " appeared ") + fmt(ansCnt) + timesWord));
        }

        // Q4: Busiest month
        if (st.byMonth[st.peakMonth] > 0) {
            final String ans = monthFullName(st.peakMonth);
            final List<String> opts = new ArrayList<>();
            opts.add(ans);
            for (int k : new int[]{2, 5, 8, 10, 1}) {
                final String cand = monthFullName((st.peakMonth + k) % 12);
                if (!opts.contains(cand)) opts.add(cand);
                if (opts.size() == 4) break;
            }
            Collections.shuffle(opts, rnd);
            quizQuestions.add(new QuizQuestion(
                t("Какой месяц оказался самым насыщенным?", "Which month was your busiest?"),
                opts.toArray(new String[0]), opts.indexOf(ans),
                ans + " — " + fmt(st.byMonth[st.peakMonth]) + " " + t("сообщений.", "messages.")));
        }

        // Q5: Signature word (or longest streak)
        if (st.topWords.size() >= 4) {
            final String ans = st.topWords.get(0).getKey();
            final List<String> opts = new ArrayList<>();
            opts.add(ans);
            opts.add(st.topWords.get(2).getKey());
            opts.add(st.topWords.get(Math.min(4, st.topWords.size() - 1)).getKey());
            opts.add(st.topWords.get(Math.min(7, st.topWords.size() - 1)).getKey());
            final LinkedHashSet<String> uniq = new LinkedHashSet<>(opts);
            for (int i = 1; i < st.topWords.size() && uniq.size() < 4; i++) uniq.add(st.topWords.get(i).getKey());
            final List<String> fin = new ArrayList<>(uniq);
            Collections.shuffle(fin, rnd);
            quizQuestions.add(new QuizQuestion(
                t("Какое из этих слов ты писал(а) чаще остальных?", "Which of these words did you type the most?"),
                fin.toArray(new String[0]), fin.indexOf(ans),
                "«" + ans + "» — " + fmt(st.topWords.get(0).getValue()) + t(" раз.", " times.")));
        } else if (st.longestStreak >= 2) {
            final int ansN = st.longestStreak;
            final String ans = ansN + " " + plural(ansN, "день", "дня", "дней", "day", "days");
            final List<String> opts = new ArrayList<>();
            opts.add(ans);
            for (int cand : new int[]{Math.max(1, ansN / 2), ansN + 4, ansN + 11}) {
                final String s = cand + " " + plural(cand, "день", "дня", "дней", "day", "days");
                if (!opts.contains(s)) opts.add(s);
            }
            Collections.shuffle(opts, rnd);
            quizQuestions.add(new QuizQuestion(
                t("Какой была твоя самая длинная серия дней подряд?", "How long was your longest streak?"),
                opts.toArray(new String[0]), opts.indexOf(ans),
                t("Ты писал(а) ", "You stayed active ") + ans + t(" подряд.", " in a row.")));
        }
        if (quizQuestions.size() > 5) quizQuestions = new ArrayList<>(quizQuestions.subList(0, 5));
    }

    // ---- Card 10: Dynamic Next-Year Forecast (2027, 2028, 2029...) ----------------------------

    private void buildCard10Forecast(Context ctx, IosgramWrappedStore.PeriodStats st) {
        final int nextYear = (targetYear > 0 ? targetYear : IosgramWrappedStore.currentYear()) + 1;
        addKicker(ctx, t("ПРОГНОЗ", "FORECAST"));
        addCardTitle(ctx, t("Каким будет твой ", "Your ") + nextYear + t(" год", " outlook"));
        addCardSub(ctx, t("Построено на динамике твоих привычек в первом и втором полугодиях",
            "Based on your H1 vs H2 momentum and personal habits"));

        // Calculate H1 vs H2 trend safely
        final boolean hasBothHalves = st.h1Messages >= 10 && st.h2Messages >= 10;
        final int trendPct = hasBothHalves
            ? Math.max(-55, Math.min(120, Math.round(((st.h2Messages - st.h1Messages) * 100f) / st.h1Messages)))
            : 12;
        final int projected = Math.max(st.sentMessages > 0 ? 10 : 0,
            Math.round(st.sentMessages * (1f + Math.max(-0.25f, Math.min(0.45f, trendPct / 220f)))));

        addGlassKpiPair(ctx,
            "≈ " + fmt(projected), t("сообщений в " + nextYear, "msgs in " + nextYear),
            (trendPct >= 0 ? "+" : "") + trendPct + "%",
            hasBothHalves ? t("тренд II полугодия", "H2 vs H1 trend") : t("ожидаемый рост", "projected growth"));

        final LinearLayout list = makeGlassBox(ctx, 15);
        final String ally = !st.compatibility.isEmpty()
            ? (st.compatibility.get(0).peer.name + " (" + st.compatibility.get(0).score + "%)")
            : (!st.topPeople.isEmpty() ? st.topPeople.get(0).name : "—");
        addForecastRow(ctx, list, "🤝", t("Главный союзник", "Key ally"), ally);
        addForecastRow(ctx, list, "⚡", t("Часы суперсилы", "Power hours"),
            String.format(Locale.US, "%02d:00 – %02d:00", st.peakHour, (st.peakHour + 2) % 24));
        final String formatTrend;
        if (st.voiceCount + st.roundCount >= st.photosCount / 2 + 5) {
            formatTrend = t("Ещё больше живых голосовых и кружков", "Even more live voice & video notes");
        } else if (st.stickersCount >= st.photosCount) {
            formatTrend = t("Новые любимые стикерпаки вместо длинных фраз", "Fresh sticker packs replacing long replies");
        } else {
            formatTrend = t("Яркие фото-моменты и ёмкие тексты", "Crisp photo moments and expressive texts");
        }
        addForecastRow(ctx, list, "🎯", t("Формат года", "Format trend"), formatTrend);
        if (!st.ownChannels.isEmpty()) {
            addForecastRow(ctx, list, "📢", t("Потенциал канала", "Channel outlook"),
                st.ownChannels.get(0).title + " — " + t("рост охватов при регулярных постах", "steady reach growth"));
        }
        cardContent.addView(list, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 14));

        // Interactive tap-to-reveal prediction / challenge card
        final String[] fortunes = buildFortunes(st, nextYear);
        final LinearLayout fortuneBox = makeGlassBox(ctx, 18);
        fortuneBox.setBackground(makeNeutralChipBg(forecastRevealed, 22));
        final TextView fk = label(ctx, 11.5f, IosFonts.semibold(), 0xD4FFFFFF);
        fk.setGravity(Gravity.CENTER);
        fk.setText(Emoji.replaceEmoji(forecastRevealed
            ? ("🔮 " + t("ПРЕДСКАЗАНИЕ #", "PREDICTION #") + (forecastCardIdx + 1) + " / " + fortunes.length)
            : ("🔮 " + t("КАРТА НА ", "CARD FOR ") + nextYear),
            fk.getPaint().getFontMetricsInt(), false));
        fortuneBox.addView(fk, LayoutHelper.createLinear(-1, -2));

        final TextView ft = label(ctx, forecastRevealed ? 15.5f : 16f, IosFonts.semibold(), 0xFFFFFFFF);
        ft.setGravity(Gravity.CENTER);
        ft.setText(Emoji.replaceEmoji(forecastRevealed
            ? fortunes[forecastCardIdx % fortunes.length]
            : t("Нажми, чтобы открыть персональное предсказание ✨", "Tap to reveal a personal prediction ✨"),
            ft.getPaint().getFontMetricsInt(), false));
        fortuneBox.addView(ft, LayoutHelper.createLinear(-1, -2, 0, 8, 0, 6));

        final TextView fh = label(ctx, 12f, IosFonts.regular(), 0xB8FFFFFF);
        fh.setGravity(Gravity.CENTER);
        fh.setText(forecastRevealed
            ? t("Нажми ещё раз для нового предсказания", "Tap again for another card")
            : t("Интерактивная карточка", "Interactive card"));
        fortuneBox.addView(fh, LayoutHelper.createLinear(-1, -2));

        fortuneBox.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            if (!forecastRevealed) {
                forecastRevealed = true;
            } else {
                forecastCardIdx = (forecastCardIdx + 1) % fortunes.length;
            }
            renderCurrentCard();
        });
        cardContent.addView(fortuneBox, LayoutHelper.createLinear(-1, -2));
    }

    private static String[] buildFortunes(IosgramWrappedStore.PeriodStats st, int nextYear) {
        final String topName = !st.topPeople.isEmpty() ? st.topPeople.get(0).name : t("близким человеком", "a close friend");
        final String topEm = !st.topEmoji.isEmpty() ? st.topEmoji.get(0).getKey() : "✨";
        return new String[]{
            t("В " + nextYear + " один неожиданный ночной диалог принесёт идею, которую ты запомнишь надолго.",
                "In " + nextYear + ", one unexpected late-night chat will spark an idea you'll remember for years."),
            t("Мини-челлендж: напиши первым тому, с кем давно не общался, и побей серию в " + (st.longestStreak + 3) + " дн.",
                "Mini challenge: reach out first to an old friend and beat a " + (st.longestStreak + 3) + "-day streak."),
            t("Твой главный талисман года — " + topEm + ", а самый тёплый разговор случится с " + topName + ".",
                "Your lucky charm is " + topEm + ", and your warmest chat is waiting with " + topName + "."),
            t("Весной " + nextYear + " темп переписок резко ускорится — самое время сохранить лучшие моменты!",
                "Spring " + nextYear + " brings a burst of lively chats — remember to capture the best moments!")
        };
    }

    // ---- Card 11: Final Summary Poster + Share PNG / Text -------------------------------------

    private void buildCard11Poster(Context ctx, IosgramWrappedStore.PeriodStats st) {
        final String yrLabel = targetYear > 0 ? String.valueOf(targetYear) : t("Всё время", "All time");
        addKicker(ctx, t("ИТОГОВАЯ ОТКРЫТКА", "SUMMARY POSTER"));
        addCardTitle(ctx, "iOSgram " + yrLabel);

        final LinearLayout poster = makeGlassBox(ctx, 18);
        final String[] arch = computeArchetype(st);
        final TextView archTv = label(ctx, 18f, IosFonts.bold(), 0xFFFFFFFF);
        archTv.setText(Emoji.replaceEmoji(arch[0], archTv.getPaint().getFontMetricsInt(), false));
        poster.addView(archTv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

        addPosterLine(ctx, poster, t("Отправлено сообщений", "Messages sent"), fmt(st.sentMessages));
        addPosterLine(ctx, poster, t("Написано слов", "Words written"), fmt(st.wordsWritten));
        addPosterLine(ctx, poster, t("Активных дней", "Active days"), fmt(st.activeDays));
        addPosterLine(ctx, poster, t("Лучшая серия", "Longest streak"),
            st.longestStreak + " " + plural(st.longestStreak, "день", "дня", "дней", "day", "days"));
        addPosterLine(ctx, poster, t("Пиковый час", "Peak hour"), String.format(Locale.US, "%02d:00", st.peakHour));
        if (!st.topPeople.isEmpty()) {
            addPosterLine(ctx, poster, t("Главный собеседник", "Top person"), st.topPeople.get(0).name);
        }
        if (!st.compatibility.isEmpty()) {
            final IosgramWrappedStore.CompatInfo ci = st.compatibility.get(0);
            addPosterLine(ctx, poster, t("Совместимость #1", "Best match"), ci.peer.name + " " + ci.score + "%");
        }
        if (st.ownChannelsPosts > 0) {
            addPosterLine(ctx, poster, t("Свои каналы", "Own channels"),
                fmt(st.ownChannelsPosts) + " " + t("постов, ", "posts, ") + fmt(st.ownChannelsViews) + " " + t("просм.", "views"));
        } else if (!st.favChannels.isEmpty()) {
            addPosterLine(ctx, poster, t("Любимый канал", "Favorite channel"), st.favChannels.get(0).title);
        }
        if (!st.topEmoji.isEmpty()) {
            final StringBuilder eb = new StringBuilder();
            for (int i = 0; i < Math.min(4, st.topEmoji.size()); i++) eb.append(st.topEmoji.get(i).getKey()).append(' ');
            addPosterLine(ctx, poster, t("Топ эмодзи", "Top emoji"), eb.toString().trim());
        }
        if (quizDone && !quizQuestions.isEmpty()) {
            addPosterLine(ctx, poster, t("Квиз памяти", "Memory quiz"), quizScore + " / " + quizQuestions.size());
        }
        cardContent.addView(poster, LayoutHelper.createLinear(-1, -2, 0, 6, 0, 16));

        final TextView pngBtn = makeGlassActionBtn(ctx, t("Сохранить постер (PNG)", "Save Poster (PNG)"), () -> savePosterPng(st));
        cardContent.addView(pngBtn, LayoutHelper.createLinear(-1, 46, 0, 0, 0, 10));
        final TextView copyBtn = makeGlassActionBtn(ctx, t("Скопировать текстом", "Copy as Text"), () -> copyTextSummary(st));
        cardContent.addView(copyBtn, LayoutHelper.createLinear(-1, 46));
    }

    // ---- Neutral Summary Mode (!cardMode, matching IosgramExportSheet palette) ----------------

    private void renderSummaryMode() {
        final Context ctx = getContext();
        statsContent.removeAllViews();
        addYearStrip(ctx, statsContent, false);

        final IosgramWrappedStore.PeriodStats st = stats;
        if (st == null || (st.sentMessages == 0 && st.ownChannelsPosts == 0)) {
            final LinearLayout card = makeSummaryCard(ctx);
            final TextView tv = label(ctx, 15f, IosFonts.medium(), statsSecondaryColor());
            tv.setText(t("Данных пока нет — идёт или ожидается фоновый сбор.", "No data yet — waiting for background sync."));
            tv.setGravity(Gravity.CENTER);
            card.addView(tv, LayoutHelper.createLinear(-1, -2));
            statsContent.addView(card, LayoutHelper.createLinear(-1, -2, 16, 12, 16, 0));
            return;
        }

        final LinearLayout overview = makeSummaryCard(ctx);
        addSummaryRow(ctx, overview, t("Отправлено сообщений", "Sent messages"), fmt(st.sentMessages));
        addSummaryRow(ctx, overview, t("Слов написано", "Words written"), fmt(st.wordsWritten));
        addSummaryRow(ctx, overview, t("Активных дней", "Active days"), fmt(st.activeDays));
        addSummaryRow(ctx, overview, t("Лучшая серия", "Longest streak"), st.longestStreak + " " + t("дн.", "d"));
        addSummaryRow(ctx, overview, t("Чатов и групп", "Chats & groups"), fmt(st.totalDialogs));
        addSummaryRow(ctx, overview, t("Медиафайлов", "Media sent"), fmt(st.mediaTotal()));
        if (st.voiceSeconds > 0) addSummaryRow(ctx, overview, t("Голосовые и кружки", "Voice & rounds"), formatDuration(st.voiceSeconds));
        statsContent.addView(overview, LayoutHelper.createLinear(-1, -2, 16, 12, 16, 0));

        if (!st.compatibility.isEmpty()) {
            final TextView h = label(ctx, 12.5f, IosFonts.semibold(), statsSecondaryColor());
            h.setText(t("СОВМЕСТИМОСТЬ", "COMPATIBILITY"));
            statsContent.addView(h, LayoutHelper.createLinear(-1, -2, 28, 16, 16, 6));
            final LinearLayout cc = makeSummaryCard(ctx);
            for (IosgramWrappedStore.CompatInfo ci : st.compatibility) {
                addSummaryRow(ctx, cc, ci.peer.name, ci.score + "%");
            }
            statsContent.addView(cc, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 0));
        }

        if (!st.ownChannels.isEmpty() || !st.favChannels.isEmpty()) {
            final TextView h = label(ctx, 12.5f, IosFonts.semibold(), statsSecondaryColor());
            h.setText(t("КАНАЛЫ", "CHANNELS"));
            statsContent.addView(h, LayoutHelper.createLinear(-1, -2, 28, 16, 16, 6));
            final LinearLayout ch = makeSummaryCard(ctx);
            for (IosgramWrappedStore.OwnChannelAgg oc : st.ownChannels) {
                addSummaryRow(ctx, ch, oc.title, fmt(oc.postCount) + " / " + fmt(oc.viewsSum));
            }
            if (!st.favChannels.isEmpty()) {
                addSummaryRow(ctx, ch, "⭐ " + st.favChannels.get(0).title, t("любимый", "favorite"));
            }
            statsContent.addView(ch, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 0));
        }

        if (!st.topPeople.isEmpty()) {
            final TextView h = label(ctx, 12.5f, IosFonts.semibold(), statsSecondaryColor());
            h.setText(t("ТОП ЛЮДЕЙ", "TOP PEOPLE"));
            statsContent.addView(h, LayoutHelper.createLinear(-1, -2, 28, 16, 16, 6));
            final LinearLayout pc = makeSummaryCard(ctx);
            for (IosgramWrappedStore.PeerAgg p : st.topPeople) {
                addSummaryRow(ctx, pc, p.name, fmt(p.sentCount));
            }
            statsContent.addView(pc, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 0));
        }

        final TextView openCards = label(ctx, 15.5f, IosFonts.semibold(),
            ColorUtils.calculateLuminance(IosColors.accent()) > 0.52 ? 0xFF000000 : 0xFFFFFFFF);
        openCards.setText(t("Открыть 12 интерактивных карточек", "Open 12 Interactive Cards"));
        openCards.setGravity(Gravity.CENTER);
        final GradientDrawable ob = new GradientDrawable();
        ob.setCornerRadius(dp(22));
        ob.setColor(IosColors.accent());
        openCards.setBackground(ob);
        openCards.setOnClickListener(v -> toggleMode());
        statsContent.addView(openCards, LayoutHelper.createLinear(-1, 48, 16, 18, 16, 0));
    }

    // ---- Export: 1080x1920 PNG poster & clipboard text ----------------------------------------

    private void savePosterPng(IosgramWrappedStore.PeriodStats st) {
        try {
            final int w = 1080, h = 1920;
            final Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(bmp);
            final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFF1E1B2E, 0xFF2D1E3E, 0xFF151822},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, bg);

            // Neutral frosted panel
            final Paint panel = new Paint(Paint.ANTI_ALIAS_FLAG);
            panel.setColor(0x45000000);
            c.drawRoundRect(new RectF(72, 170, w - 72, h - 170), 64, 64, panel);
            final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(2.5f);
            rim.setColor(0x3DFFFFFF);
            c.drawRoundRect(new RectF(72, 170, w - 72, h - 170), 64, 64, rim);

            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xB8FFFFFF);
            p.setTypeface(IosFonts.semibold());
            p.setTextSize(34);
            c.drawText("iOSGRAM WRAPPED", 136, 285, p);

            final String yr = targetYear > 0 ? String.valueOf(targetYear) : t("ВСЁ ВРЕМЯ", "ALL TIME");
            p.setColor(0xFFFFFFFF);
            p.setTypeface(IosFonts.bold());
            p.setTextSize(136);
            c.drawText(yr, 132, 430, p);

            p.setColor(0xD9FFFFFF);
            p.setTypeface(IosFonts.semibold());
            p.setTextSize(46);
            c.drawText(computeArchetype(st)[0], 136, 515, p);

            int y = 650;
            final List<String[]> rows = new ArrayList<>();
            rows.add(new String[]{t("Отправлено сообщений", "Messages sent"), fmt(st.sentMessages)});
            rows.add(new String[]{t("Слов написано", "Words written"), fmt(st.wordsWritten)});
            rows.add(new String[]{t("Активных дней", "Active days"), fmt(st.activeDays)});
            rows.add(new String[]{t("Лучшая серия", "Longest streak"),
                st.longestStreak + " " + plural(st.longestStreak, "день", "дня", "дней", "day", "days")});
            rows.add(new String[]{t("Пиковый час", "Peak hour"), String.format(Locale.US, "%02d:00", st.peakHour)});
            if (!st.topPeople.isEmpty()) rows.add(new String[]{t("Главный собеседник", "Top person"), st.topPeople.get(0).name});
            if (!st.compatibility.isEmpty()) {
                final IosgramWrappedStore.CompatInfo ci = st.compatibility.get(0);
                rows.add(new String[]{t("Совместимость #1", "Best match"), ci.peer.name + " " + ci.score + "%"});
            }
            if (st.ownChannelsPosts > 0) {
                rows.add(new String[]{t("Свои каналы", "Own channels"), fmt(st.ownChannelsPosts) + " / " + fmt(st.ownChannelsViews)});
            } else if (!st.favChannels.isEmpty()) {
                rows.add(new String[]{t("Любимый канал", "Favorite channel"), st.favChannels.get(0).title});
            }
            if (quizDone && !quizQuestions.isEmpty()) {
                rows.add(new String[]{t("Квиз памяти", "Memory quiz"), quizScore + " / " + quizQuestions.size()});
            }
            final Paint sep = new Paint(Paint.ANTI_ALIAS_FLAG);
            sep.setColor(0x28FFFFFF);
            for (String[] r : rows) {
                p.setColor(0xBFFFFFFF);
                p.setTypeface(IosFonts.regular());
                p.setTextSize(38);
                c.drawText(r[0], 136, y, p);
                p.setColor(0xFFFFFFFF);
                p.setTypeface(IosFonts.bold());
                p.setTextSize(42);
                final float vw = p.measureText(r[1]);
                c.drawText(r[1], Math.max(520, w - 136 - vw), y, p);
                c.drawLine(136, y + 34, w - 136, y + 34, sep);
                y += 106;
            }

            p.setColor(0x99FFFFFF);
            p.setTypeface(IosFonts.medium());
            p.setTextSize(32);
            c.drawText("iOSgram — " + dateRangeLabel(targetYear), 136, h - 230, p);

            final File f = new File(AndroidUtilities.getCacheDir(), "iosgram_wrapped_" + targetYear + "_" + System.currentTimeMillis() + ".png");
            try (FileOutputStream fos = new FileOutputStream(f)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 96, fos);
            }
            bmp.recycle();
            MediaController.saveFile(f.getAbsolutePath(), getContext(), 0, null, "image/png", uri ->
                AndroidUtilities.runOnUIThread(() ->
                    Toast.makeText(getContext(), t("Постер сохранён в галерею", "Poster saved to gallery"), Toast.LENGTH_SHORT).show()));
        } catch (Throwable e) {
            FileLog.e(e);
            Toast.makeText(getContext(), t("Не удалось сохранить постер", "Failed to save poster"), Toast.LENGTH_SHORT).show();
        }
    }

    private void copyTextSummary(IosgramWrappedStore.PeriodStats st) {
        final String yr = targetYear > 0 ? String.valueOf(targetYear) : t("Всё время", "All time");
        final StringBuilder sb = new StringBuilder();
        sb.append("iOSgram Wrapped ").append(yr).append('\n');
        sb.append(computeArchetype(st)[0]).append('\n');
        sb.append(t("Отправлено: ", "Sent: ")).append(fmt(st.sentMessages))
            .append(", ").append(t("слов: ", "words: ")).append(fmt(st.wordsWritten))
            .append(", ").append(t("дней: ", "days: ")).append(fmt(st.activeDays)).append('\n');
        sb.append(t("Лучшая серия: ", "Best streak: ")).append(st.longestStreak).append(' ')
            .append(plural(st.longestStreak, "день", "дня", "дней", "day", "days"))
            .append(", ").append(t("пик: ", "peak: ")).append(String.format(Locale.US, "%02d:00", st.peakHour)).append('\n');
        if (!st.topPeople.isEmpty()) {
            sb.append(t("Главный собеседник: ", "Top person: ")).append(st.topPeople.get(0).name).append('\n');
        }
        if (!st.compatibility.isEmpty()) {
            final IosgramWrappedStore.CompatInfo ci = st.compatibility.get(0);
            sb.append(t("Совместимость #1: ", "Best match: ")).append(ci.peer.name).append(' ').append(ci.score).append("%\n");
        }
        if (st.ownChannelsPosts > 0) {
            sb.append(t("Мои каналы: ", "My channels: ")).append(fmt(st.ownChannelsPosts))
                .append(t(" постов, ", " posts, ")).append(fmt(st.ownChannelsViews)).append(t(" просмотров\n", " views\n"));
        }
        if (!st.favChannels.isEmpty()) {
            sb.append(t("Любимый канал: ", "Favorite channel: ")).append(st.favChannels.get(0).title).append('\n');
        }
        if (quizDone && !quizQuestions.isEmpty()) {
            sb.append(t("Квиз памяти: ", "Memory quiz: ")).append(quizScore).append('/').append(quizQuestions.size()).append('\n');
        }
        AndroidUtilities.addToClipboard(sb.toString());
        Toast.makeText(getContext(), t("Итоги скопированы", "Wrapped copied"), Toast.LENGTH_SHORT).show();
    }

    // ---- UI helpers (all neutral frosted glass, ZERO dark-blue tint) --------------------------

    private void addYearStrip(Context ctx, LinearLayout parent, boolean onGlass) {
        final HorizontalScrollView hs = new HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        if (!onGlass) row.setPadding(dp(16), 0, dp(16), 0);
        for (int y : availableYears) {
            final boolean sel = (y == targetYear);
            final TextView chip = label(ctx, 12.5f, sel ? IosFonts.semibold() : IosFonts.medium(),
                onGlass ? 0xFFFFFFFF : (sel ? (ColorUtils.calculateLuminance(IosColors.accent()) > 0.52 ? 0xFF000000 : 0xFFFFFFFF) : statsTextColor()));
            chip.setText(y > 0 ? String.valueOf(y) : t("Всё время", "All time"));
            chip.setPadding(dp(13), dp(6), dp(13), dp(6));
            if (onGlass) {
                chip.setBackground(makeNeutralChipBg(sel, 16));
            } else {
                final GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(16));
                bg.setColor(sel ? IosColors.accent() : statsCardColor());
                chip.setBackground(bg);
            }
            chip.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                selectYear(y);
            });
            row.addView(chip, LayoutHelper.createLinear(-2, -2, 0, 0, 7, 0));
        }
        hs.addView(row);
        parent.addView(hs, LayoutHelper.createLinear(-1, -2, 0, 0, 0, onGlass ? 14 : 4));
    }

    private void addKicker(Context ctx, String text) {
        final TextView tv = label(ctx, 11.5f, IosFonts.semibold(), 0xC4FFFFFF);
        tv.setText(text);
        tv.setLetterSpacing(0.08f);
        cardContent.addView(tv, LayoutHelper.createLinear(-1, -2));
    }

    private void addCardTitle(Context ctx, String text) {
        final TextView tv = label(ctx, 25f, IosFonts.bold(), 0xFFFFFFFF);
        tv.setText(text);
        tv.setLetterSpacing(-0.02f);
        cardContent.addView(tv, LayoutHelper.createLinear(-1, -2, 0, 3, 0, 2));
    }

    private void addCardSub(Context ctx, String text) {
        final TextView tv = label(ctx, 13.2f, IosFonts.regular(), 0xCCFFFFFF);
        tv.setText(text);
        cardContent.addView(tv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));
    }

    private void addSubLabel(Context ctx, CharSequence text) {
        final TextView tv = label(ctx, 12.5f, IosFonts.semibold(), 0xD9FFFFFF);
        tv.setText(text);
        cardContent.addView(tv, LayoutHelper.createLinear(-1, -2, 2, 0, 0, 6));
    }

    private void addEmptyCardNote(Context ctx) {
        final LinearLayout b = makeGlassBox(ctx, 16);
        final TextView t1 = label(ctx, 14f, IosFonts.regular(), 0xD9FFFFFF);
        t1.setText(t("Появится сразу после завершения фоновой синхронизации.", "Will appear as soon as background sync collects data."));
        t1.setGravity(Gravity.CENTER);
        b.addView(t1, LayoutHelper.createLinear(-1, -2));
        cardContent.addView(b, LayoutHelper.createLinear(-1, -2));
    }

    private void addGlassKpiPair(Context ctx, String v1, String l1, String v2, String l2) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(makeGlassKpiTile(ctx, v1, l1), LayoutHelper.createLinear(0, -2, 1f, 0, 0, 5, 0));
        row.addView(makeGlassKpiTile(ctx, v2, l2), LayoutHelper.createLinear(0, -2, 1f, 5, 0, 0, 0));
        cardContent.addView(row, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
    }

    private LinearLayout makeGlassKpiTile(Context ctx, String val, String lbl) {
        final LinearLayout box = makeGlassBox(ctx, 14);
        final TextView v = label(ctx, 21f, IosFonts.bold(), 0xFFFFFFFF);
        v.setText(val);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(v, LayoutHelper.createLinear(-1, -2));
        final TextView l = label(ctx, 12f, IosFonts.medium(), 0xC4FFFFFF);
        l.setText(lbl);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(l, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
        return box;
    }

    private View makePeerGlassRow(Context ctx, int rank, IosgramWrappedStore.PeerAgg p, int max) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        final TextView rk = label(ctx, 13f, IosFonts.semibold(), 0xB8FFFFFF);
        rk.setText(String.valueOf(rank));
        row.addView(rk, LayoutHelper.createLinear(20, -2, 0, 0, 5, 0));
        row.addView(makeAvatar(ctx, p.dialogId, p.name, 34), LayoutHelper.createLinear(34, 34, 0, 0, 10, 0));

        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        final TextView nm = label(ctx, 14f, IosFonts.semibold(), 0xFFFFFFFF);
        nm.setText(p.name);
        nm.setSingleLine(true);
        nm.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(nm, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 6, 0));

        final StringBuilder right = new StringBuilder(fmt(p.sentCount));
        if (!p.isGroup && p.totalInDialog >= p.sentCount && p.totalInDialog >= 6) {
            final int pct = Math.max(1, Math.min(99, Math.round(p.sentCount * 100f / p.totalInDialog)));
            right.append(" (").append(pct).append("%)");
        }
        final TextView cnt = label(ctx, 12.5f, IosFonts.semibold(), 0xD9FFFFFF);
        cnt.setText(right.toString());
        top.addView(cnt, LayoutHelper.createLinear(-2, -2));
        col.addView(top, LayoutHelper.createLinear(-1, -2));

        final LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        final float frac = Math.max(0.06f, Math.min(1f, (float) p.sentCount / Math.max(1, max)));
        final View f = new View(ctx);
        final GradientDrawable fb = new GradientDrawable();
        fb.setCornerRadius(dp(2.5f));
        fb.setColor(0xE6FFFFFF);
        f.setBackground(fb);
        bar.addView(f, new LinearLayout.LayoutParams(0, dp(4), frac));
        if (frac < 1f) {
            final View rest = new View(ctx);
            final GradientDrawable rb = new GradientDrawable();
            rb.setCornerRadius(dp(2.5f));
            rb.setColor(0x28FFFFFF);
            rest.setBackground(rb);
            bar.addView(rest, new LinearLayout.LayoutParams(0, dp(4), 1f - frac));
        }
        col.addView(bar, LayoutHelper.createLinear(-1, 4, 0, 4, 0, 0));
        row.addView(col, LayoutHelper.createLinear(0, -2, 1f));
        return row;
    }

    private void addGlassFactorBar(Context ctx, LinearLayout parent, String title, int pct, int color) {
        final LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        final TextView lt = label(ctx, 12.2f, IosFonts.medium(), 0xE0FFFFFF);
        lt.setText(title);
        r.addView(lt, LayoutHelper.createLinear(112, -2));

        final LinearLayout track = new LinearLayout(ctx);
        track.setOrientation(LinearLayout.HORIZONTAL);
        final GradientDrawable tb = new GradientDrawable();
        tb.setCornerRadius(dp(4));
        tb.setColor(0x26FFFFFF);
        track.setBackground(tb);
        final float frac = Math.max(0.05f, Math.min(1f, pct / 100f));
        final View fill = new View(ctx);
        final GradientDrawable fb = new GradientDrawable();
        fb.setCornerRadius(dp(4));
        fb.setColor(color);
        fill.setBackground(fb);
        track.addView(fill, new LinearLayout.LayoutParams(0, dp(7), frac));
        if (frac < 1f) track.addView(new View(ctx), new LinearLayout.LayoutParams(0, dp(7), 1f - frac));
        r.addView(track, LayoutHelper.createLinear(0, 7, 1f, 6, 0, 8, 0));

        final TextView pt = label(ctx, 12.2f, IosFonts.semibold(), 0xFFFFFFFF);
        pt.setText(pct + "%");
        pt.setGravity(Gravity.RIGHT);
        r.addView(pt, LayoutHelper.createLinear(36, -2));
        parent.addView(r, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 4));
    }

    private void addGlassCountBar(Context ctx, LinearLayout parent, String title, int cnt, int max, int color) {
        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        final TextView l = label(ctx, 13.5f, IosFonts.medium(), 0xFFFFFFFF);
        l.setText(Emoji.replaceEmoji(title, l.getPaint().getFontMetricsInt(), false));
        top.addView(l, LayoutHelper.createLinear(0, -2, 1f));
        final TextView v = label(ctx, 13f, IosFonts.semibold(), 0xE0FFFFFF);
        v.setText(fmt(cnt));
        top.addView(v, LayoutHelper.createLinear(-2, -2));
        col.addView(top, LayoutHelper.createLinear(-1, -2));

        final LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        final float frac = Math.max(0.04f, Math.min(1f, (float) cnt / Math.max(1, max)));
        final View f = new View(ctx);
        final GradientDrawable fb = new GradientDrawable();
        fb.setCornerRadius(dp(3));
        fb.setColor(color);
        f.setBackground(fb);
        bar.addView(f, new LinearLayout.LayoutParams(0, dp(5), frac));
        if (frac < 1f) {
            final View rest = new View(ctx);
            final GradientDrawable rb = new GradientDrawable();
            rb.setCornerRadius(dp(3));
            rb.setColor(0x26FFFFFF);
            rest.setBackground(rb);
            bar.addView(rest, new LinearLayout.LayoutParams(0, dp(5), 1f - frac));
        }
        col.addView(bar, LayoutHelper.createLinear(-1, 5, 0, 4, 0, 0));
        parent.addView(col, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 5));
    }

    private void addForecastRow(Context ctx, LinearLayout parent, String em, String title, String value) {
        final LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(6), 0, dp(6));
        final TextView ev = label(ctx, 19f, IosFonts.regular(), 0xFFFFFFFF);
        ev.setText(Emoji.replaceEmoji(em, ev.getPaint().getFontMetricsInt(), false));
        r.addView(ev, LayoutHelper.createLinear(28, -2, 0, 0, 8, 0));
        final LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(LinearLayout.VERTICAL);
        final TextView t1 = label(ctx, 11.5f, IosFonts.medium(), 0xBFFFFFFF);
        t1.setText(title);
        c.addView(t1, LayoutHelper.createLinear(-1, -2));
        final TextView t2 = label(ctx, 14.5f, IosFonts.semibold(), 0xFFFFFFFF);
        t2.setText(value);
        c.addView(t2, LayoutHelper.createLinear(-1, -2, 0, 1, 0, 0));
        r.addView(c, LayoutHelper.createLinear(0, -2, 1f));
        parent.addView(r, LayoutHelper.createLinear(-1, -2));
    }

    private void addPosterLine(Context ctx, LinearLayout parent, String k, String v) {
        if (parent.getChildCount() > 1) {
            final View sep = new View(ctx);
            sep.setBackgroundColor(0x24FFFFFF);
            final LinearLayout.LayoutParams lp = LayoutHelper.createLinear(-1, 1);
            lp.height = Math.max(1, dp(0.35f));
            parent.addView(sep, lp);
        }
        final LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(0, dp(7), 0, dp(7));
        final TextView kt = label(ctx, 13.5f, IosFonts.regular(), 0xCCFFFFFF);
        kt.setText(k);
        r.addView(kt, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));
        final TextView vt = label(ctx, 13.5f, IosFonts.semibold(), 0xFFFFFFFF);
        vt.setText(Emoji.replaceEmoji(v, vt.getPaint().getFontMetricsInt(), false));
        vt.setSingleLine(true);
        vt.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(vt, LayoutHelper.createLinear(-2, -2));
        parent.addView(r, LayoutHelper.createLinear(-1, -2));
    }

    private BackupImageView makeAvatar(Context ctx, long dialogId, String fallbackName, int sizeDp) {
        final BackupImageView av = new BackupImageView(ctx);
        av.setRoundRadius(dp(sizeDp / 2f));
        final MessagesController mc = MessagesController.getInstance(account);
        final AvatarDrawable ad = new AvatarDrawable();
        if (DialogObject.isUserDialog(dialogId)) {
            final TLRPC.User u = mc.getUser(dialogId);
            if (u != null) {
                ad.setInfo(account, u);
                av.setForUserOrChat(u, ad);
                return av;
            }
        } else {
            final TLRPC.Chat ch = mc.getChat(-dialogId);
            if (ch != null) {
                ad.setInfo(account, ch);
                av.setForUserOrChat(ch, ad);
                return av;
            }
        }
        ad.setInfo(dialogId, fallbackName, null);
        av.setImageDrawable(ad);
        return av;
    }

    private LinearLayout makeGlassBox(Context ctx, int padDp) {
        final LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setBackground(makeNeutralChipBg(false, 20));
        final int p = dp(padDp);
        ll.setPadding(p, p, p, p);
        return ll;
    }

    private static GradientDrawable makeNeutralFrostedFallback() {
        final GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(28));
        // Neutral translucent charcoal veil (NO dark-blue tint)
        gd.setColor(0x66141418);
        gd.setStroke(Math.max(1, dp(0.75f)), 0x2EFFFFFF);
        return gd;
    }

    private static GradientDrawable makeNeutralChipBg(boolean selected, int radiusDp) {
        final GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(radiusDp));
        gd.setColor(selected ? 0x3DFFFFFF : 0x1AFFFFFF);
        gd.setStroke(Math.max(1, dp(0.65f)), selected ? 0x80FFFFFF : 0x29FFFFFF);
        return gd;
    }

    private TextView makeGlassPillBtn(Context ctx, String txt, float sp, Runnable onClick) {
        final TextView tv = label(ctx, sp, IosFonts.semibold(), 0xFFFFFFFF);
        tv.setText(txt);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(13), 0, dp(13), 0);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(0x40000000);
        bg.setStroke(Math.max(1, dp(0.67f)), 0x2EFFFFFF);
        tv.setBackground(bg);
        tv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return tv;
    }

    private TextView makeGlassActionBtn(Context ctx, String txt, Runnable onClick) {
        final TextView tv = label(ctx, 15f, IosFonts.semibold(), 0xFFFFFFFF);
        tv.setText(txt);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(makeNeutralChipBg(true, 22));
        tv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return tv;
    }

    private static boolean statsDark() { return Theme.isCurrentThemeDark(); }
    private static int statsBgColor() { return statsDark() ? 0xFF1C1C1E : 0xFFF2F2F7; }
    private static int statsCardColor() { return statsDark() ? 0x1AFFFFFF : 0xB3FFFFFF; }
    private static int statsTextColor() { return statsDark() ? 0xFFFFFFFF : 0xFF000000; }
    private static int statsSecondaryColor() { return statsDark() ? 0x99EBEBF5 : 0x993C3C43; }

    private LinearLayout makeSummaryCard(Context ctx) {
        final LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(statsCardColor());
        ll.setBackground(bg);
        ll.setPadding(dp(16), dp(8), dp(16), dp(8));
        return ll;
    }

    private void addSummaryRow(Context ctx, LinearLayout card, String k, String v) {
        if (card.getChildCount() > 0) {
            final View sep = new View(ctx);
            sep.setBackgroundColor(statsDark() ? 0x5C545458 : 0x4A3C3C43);
            final LinearLayout.LayoutParams lp = LayoutHelper.createLinear(-1, 1);
            lp.height = Math.max(1, dp(0.33f));
            card.addView(sep, lp);
        }
        final LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(0, dp(10), 0, dp(10));
        final TextView kt = label(ctx, 15.5f, IosFonts.regular(), statsTextColor());
        kt.setText(Emoji.replaceEmoji(k, kt.getPaint().getFontMetricsInt(), false));
        kt.setSingleLine(true);
        kt.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(kt, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));
        final TextView vt = label(ctx, 15f, IosFonts.semibold(), statsSecondaryColor());
        vt.setText(v);
        r.addView(vt, LayoutHelper.createLinear(-2, -2));
        card.addView(r, LayoutHelper.createLinear(-1, -2));
    }

    private static TextView label(Context ctx, float sp, Typeface tf, int color) {
        final TextView tv = new TextView(ctx);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sp);
        tv.setTypeface(tf);
        tv.setTextColor(color);
        return tv;
    }

    private static void invalidateTree(View v) {
        v.invalidate();
        if (v instanceof ViewGroup) {
            final ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) invalidateTree(g.getChildAt(i));
        }
    }

    /** Crisp translucent white bar chart designed specifically for neutral frosted glass cards. */
    private static final class GlassBarChart extends View {
        private final int[] vals;
        private final String[] labels;
        private final int peakIdx;
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint txtPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final int peakColor;

        GlassBarChart(Context ctx, int[] vals, String[] labels, int peakIdx, int peakColor) {
            super(ctx);
            this.vals = vals;
            this.labels = labels;
            this.peakIdx = peakIdx;
            this.peakColor = peakColor;
            txtPaint.setTextSize(dp(10));
            txtPaint.setTypeface(IosFonts.medium());
            txtPaint.setColor(0xB3FFFFFF);
            txtPaint.setTextAlign(Paint.Align.CENTER);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            if (vals == null || vals.length == 0) return;
            final int n = vals.length;
            int max = 1;
            for (int v : vals) if (v > max) max = v;
            final float w = getWidth();
            final float h = getHeight();
            final float labelH = dp(18);
            final float chartH = Math.max(dp(12), h - labelH - dp(4));
            final float slot = w / n;
            final float gap = Math.max(dp(1.5f), Math.min(dp(5f), slot * 0.24f));
            final float bw = Math.max(dp(2f), slot - gap);
            final float rad = Math.min(dp(5f), bw / 2f);

            for (int i = 0; i < n; i++) {
                final float frac = (float) vals[i] / max;
                final float bh = vals[i] > 0 ? Math.max(dp(4), chartH * frac) : dp(2);
                final float left = i * slot + (slot - bw) / 2f;
                final float top = chartH - bh;
                barPaint.setColor(i == peakIdx ? peakColor : (vals[i] > 0 ? 0x6EFFFFFF : 0x22FFFFFF));
                rf.set(left, top, left + bw, chartH);
                canvas.drawRoundRect(rf, rad, rad, barPaint);
                if (labels != null && i < labels.length && !TextUtils.isEmpty(labels[i])) {
                    canvas.drawText(labels[i], left + bw / 2f, h - dp(3), txtPaint);
                }
            }
        }
    }

    // ---- Archetypes, chronotype & formatting --------------------------------------------------

    private static String[] computeArchetype(IosgramWrappedStore.PeriodStats st) {
        final int tot = Math.max(1, st.sentMessages);
        if (st.nightMessages * 100 / tot >= 24) {
            return new String[]{t("🦉 Ночной философ", "🦉 Midnight Thinker"),
                t("Самые честные и глубокие мысли рождаются у тебя после полуночи.",
                    "Your sharpest thoughts and warmest talks arrive after midnight.")};
        }
        if ((st.voiceCount + st.roundCount) * 100 / tot >= 11) {
            return new String[]{t("🎙️ Подкастер года", "🎙️ Voice Storyteller"),
                t("Зачем печатать, если можно передать интонацию голосом и кружком?",
                    "Why type when voice and video notes carry the real emotion?")};
        }
        if (st.stickersCount * 100 / tot >= 16) {
            return new String[]{t("✨ Повелитель стикеров", "✨ Sticker Alchemist"),
                t("У тебя найдётся идеальный стикер абсолютно для любой ситуации.",
                    "You have the perfect sticker for every twist of the day.")};
        }
        if (st.laughsCount * 100 / tot >= 9) {
            return new String[]{t("😄 Душа компании", "😄 Spark of Joy"),
                t("Смех, лёгкость и хорошее настроение в каждом втором диалоге.",
                    "Bringing warmth, humor, and easy energy everywhere you chat.")};
        }
        if (st.ownChannelsPosts >= 40) {
            return new String[]{t("📢 Главный редактор", "📢 Channel Creator"),
                t("Твои каналы жили и собирали живой отклик весь год.",
                    "Your channels stayed active and drew real reactions all year.")};
        }
        if (st.longestStreak >= 60) {
            return new String[]{t("🔥 Мастер постоянства", "🔥 Unbreakable Streak"),
                t("Надёжный ритм и связь с близкими почти без единого пропуска.",
                    "Steady rhythm keeping your circle connected day after day.")};
        }
        return new String[]{t("⚡ Архитектор диалогов", "⚡ Conversation Catalyst"),
            t("Гармоничный баланс текстов, эмоций, медиа и близких людей.",
                "A vibrant balance of words, reactions, media, and close allies.")};
    }

    private static String[] computeChronotype(IosgramWrappedStore.PeriodStats st) {
        final int h = st.peakHour;
        if (h < 5) return new String[]{t("🌙 Полуночник", "🌙 Night Owl"),
            t("Твоё время — тишина после полуночи.", "You come alive once the world goes quiet.")};
        if (h < 11) return new String[]{t("🌅 Жаворонок", "🌅 Early Bird"),
            t("Энергия и главные диалоги начинаются с самого утра.", "Peak focus and warmth hit right in the morning.")};
        if (h < 17) return new String[]{t("☀️ Дневной ритм", "☀️ Daylight Pacer"),
            t("Самая высокая активность в разгар дня.", "Most expressive right through the midday hours.")};
        return new String[]{t("🌆 Вечерний вайб", "🌆 Evening Spark"),
            t("Главные разговоры разворачиваются ближе к вечеру.", "Your favorite chats unfold as the sun sets.")};
    }

    private static Locale currentLocale() {
        return IosgramConfig.isRussian() ? new Locale("ru") : Locale.US;
    }

    private static String fmt(long n) {
        return NumberFormat.getIntegerInstance(currentLocale()).format(n);
    }

    private static String firstWord(String s) {
        if (TextUtils.isEmpty(s)) return "";
        final String tr = s.trim();
        final int sp = tr.indexOf(' ');
        final String w = sp > 0 ? tr.substring(0, sp) : tr;
        return w.length() > 14 ? (w.substring(0, 13) + "…") : w;
    }

    private static String monthFullName(int m0) {
        final String[] ru = {"Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"};
        final String[] en = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
        final int idx = Math.max(0, Math.min(11, m0));
        return IosgramConfig.isRussian() ? ru[idx] : en[idx];
    }

    private static String formatUnixDay(int unixSec) {
        return new SimpleDateFormat(IosgramConfig.isRussian() ? "d MMMM" : "MMM d", currentLocale())
            .format(new Date(unixSec * 1000L));
    }

    private static String formatDayKeyPretty(String key) {
        try {
            final Calendar c = Calendar.getInstance();
            c.set(Integer.parseInt(key.substring(0, 4)), Integer.parseInt(key.substring(5, 7)) - 1, Integer.parseInt(key.substring(8, 10)));
            return new SimpleDateFormat(IosgramConfig.isRussian() ? "d MMMM yyyy" : "MMM d, yyyy", currentLocale()).format(c.getTime());
        } catch (Exception e) {
            return key;
        }
    }

    private static String formatDuration(int sec) {
        if (sec < 60) return sec + t(" с", " s");
        final int min = sec / 60;
        if (min < 60) return min + t(" мин", " min");
        final int h = min / 60;
        final int m = min % 60;
        return m > 0 ? (h + t(" ч ", " h ") + m + t(" мин", " m")) : (h + t(" ч", " h"));
    }

    private static String plural(int n, String oneRu, String fewRu, String manyRu, String oneEn, String manyEn) {
        if (!IosgramConfig.isRussian()) return Math.abs(n) == 1 ? oneEn : manyEn;
        final int m100 = Math.abs(n) % 100;
        final int m10 = m100 % 10;
        if (m100 >= 11 && m100 <= 19) return manyRu;
        if (m10 == 1) return oneRu;
        if (m10 >= 2 && m10 <= 4) return fewRu;
        return manyRu;
    }
}
