package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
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
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosStrings;

import java.io.File;
import java.io.FileOutputStream;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 *Redesigned New Year "Year in Review" (Итоги года) interactive story sheet for iOSgram.
 *
 * <p>8-step cohesive product journey with Light &amp; Dark holiday editorial palettes,
 * zero-spoiler overview architecture, semantic interest &amp; seasonal evolution analysis,
 * source-separated music summary, 10–15 question multi-attempt quiz, grounded vs playful
 * next-year predictions, and shareable 1080×1920 holiday postcard export.
 */
public class IosgramWrappedSheet extends BottomSheet {

    private static final String KEY_FORCE_SHOW = "iosgram_wrapped_force_show";
    private static final String KEY_DARK_OVERRIDE = "iosgram_wrapped_dark_mode";
    private static final int STEP_COUNT = 8;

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

    // ---- Dual Light / Dark Editorial Holiday Palette ------------------------------------------

    private static final class Palette {
        final boolean dark;
        final int rootBg;
        final int cardBg;
        final int cardStroke;
        final int boxBg;
        final int boxStroke;
        final int pillBg;
        final int pillActiveBg;
        final int textPrimary;
        final int textSecondary;
        final int textMuted;
        final int accentGold;
        final int accentGoldSoftBg;
        final int accentPine;
        final int accentPineSoftBg;
        final int accentIce;
        final int accentCoral;
        final int accentCoralSoftBg;
        final int divider;
        final int barTrack;
        final int primaryCtaBg;
        final int primaryCtaText;

        Palette(boolean dark) {
            this.dark = dark;
            if (dark) {
                rootBg = 0xFF0A1219;
                cardBg = 0xCC121E28;
                cardStroke = 0x29FFFFFF;
                boxBg = 0x8C192936;
                boxStroke = 0x22FFFFFF;
                pillBg = 0x33FFFFFF;
                pillActiveBg = 0x38F2C97D;
                textPrimary = 0xFFF7FAFC;
                textSecondary = 0xD1DCE6;
                textMuted = 0x94A8BA;
                accentGold = 0xFFF2C97D;
                accentGoldSoftBg = 0x28F2C97D;
                accentPine = 0xFF56CFA7;
                accentPineSoftBg = 0x2656CFA7;
                accentIce = 0xFF7EC2FF;
                accentCoral = 0xFFF4897B;
                accentCoralSoftBg = 0x29F4897B;
                divider = 0x22FFFFFF;
                barTrack = 0x24FFFFFF;
                primaryCtaBg = 0xFFF2C97D;
                primaryCtaText = 0xFF131D24;
            } else {
                rootBg = 0xFFF5F7FB;
                cardBg = 0xEBFFFFFF;
                cardStroke = 0x1F1E352F;
                boxBg = 0xCCF0F4F9;
                boxStroke = 0x1A1E352F;
                pillBg = 0x141A2C38;
                pillActiveBg = 0x2AD4952A;
                textPrimary = 0xFF13202B;
                textSecondary = 0xFF3E5263;
                textMuted = 0xFF6D8193;
                accentGold = 0xFFB57614;
                accentGoldSoftBg = 0x22E2A336;
                accentPine = 0xFF1C7C5E;
                accentPineSoftBg = 0x1E1C7C5E;
                accentIce = 0xFF2563EB;
                accentCoral = 0xFFD64937;
                accentCoralSoftBg = 0x1FD64937;
                divider = 0x1813202B;
                barTrack = 0x1A13202B;
                primaryCtaBg = 0xFF184E3F;
                primaryCtaText = 0xFFFFFFFF;
            }
        }
    }

    // ---- Instance State -----------------------------------------------------------------------

    private final int account;
    private final IosgramWrappedStore store;
    private boolean darkTheme;
    private Palette pal;

    private int targetYear;
    private List<Integer> availableYears = new ArrayList<>();
    private IosgramWrappedStore.PeriodStats stats;
    private IosgramWrappedEngine.SnapshotInput snapshotInput;
    private IosgramWrappedEngine.QuizSession quizSession;
    private IosgramWrappedEngine.ForecastBundle forecastBundle;
    private int playfulCardCursor = 0;

    private int stepIndex = 0;
    private boolean summaryMode = false;
    private boolean dismissed = false;
    private long lastLiveReloadMs = 0L;

    private FrameLayout rootView;
    private IosgramWrappedWinterView winterBackdrop;
    private LinearLayout storyContainer;
    private LinearLayout segBar;
    private TextView stepBadgeView;
    private TextView themeBtn;
    private TextView summaryToggleBtn;
    private LinearLayout syncBanner;
    private TextView syncBannerText;
    private ScrollView stepScrollView;
    private LinearLayout stepCardHost;
    private TextView navPrevBtn;
    private TextView navNextBtn;

    private LinearLayout summaryContainer;
    private ScrollView summaryScroll;

    private final NotificationCenter.NotificationCenterDelegate emojiDelegate =
        new NotificationCenter.NotificationCenterDelegate() {
            @Override
            public void didReceivedNotification(int id, int acc, Object... args) {
                if (id == NotificationCenter.emojiLoaded && IosgramWrappedSheet.this.rootView != null) {
                    invalidateTree(IosgramWrappedSheet.this.rootView);
                }
            }
        };

    private final IosgramWrappedStore.SyncListener syncListener = new IosgramWrappedStore.SyncListener() {
        @Override
        public void onSyncProgress(IosgramWrappedStore.SyncState state) {
            if (dismissed) return;
            updateSyncBanner(state);
            final long now = System.currentTimeMillis();
            if (state.messagesAdded > 0 && now - lastLiveReloadMs >= 2600L) {
                lastLiveReloadMs = now;
                reloadYearFromDb(false, false);
            }
        }

        @Override
        public void onSyncFinished(int year, int addedMessages, boolean completed) {
            if (dismissed) return;
            updateSyncBanner(store.getSyncState());
            reloadYearFromDb(false, addedMessages > 0 && (quizSession == null || quizSession.getAttemptsUsed(0) == 0));
        }
    };

    public IosgramWrappedSheet(Context context, int account) {
        super(context, false);
        this.account = account;
        this.store = IosgramWrappedStore.getInstance(account);
        final int savedPref = IosgramConfig.prefs().getInt(KEY_DARK_OVERRIDE, -1);
        this.darkTheme = savedPref == 1 || (savedPref == -1 && Theme.isCurrentThemeDark());
        this.pal = new Palette(darkTheme);

        final Calendar cal = Calendar.getInstance();
        final int m = cal.get(Calendar.MONTH);
        final int d = cal.get(Calendar.DAY_OF_MONTH);
        final int curY = cal.get(Calendar.YEAR);
        this.targetYear = (m == Calendar.JANUARY && d <= 20) ? (curY - 1) : curY;

        setApplyTopPadding(false);
        setApplyBottomPadding(false);
        setCanDismissWithSwipe(false);
        fixNavigationBar(pal.rootBg);

        buildRootUi(context);
        setCustomView(rootView);

        NotificationCenter.getGlobalInstance().addObserver(emojiDelegate, NotificationCenter.emojiLoaded);
        store.addListener(syncListener);
        initialBootstrap();
    }

    @Override
    protected boolean canDismissWithSwipe() {
        return false;
    }

    @Override
    public void dismiss() {
        dismissed = true;
        store.removeListener(syncListener);
        NotificationCenter.getGlobalInstance().removeObserver(emojiDelegate, NotificationCenter.emojiLoaded);
        super.dismiss();
    }

    // ---- Initial Load & Sync Orchestration ----------------------------------------------------

    private void initialBootstrap() {
        Utilities.globalQueue.postRunnable(() -> {
            store.seedFromLocalCacheBlocking(targetYear);
            final List<Integer> yrs = buildYearChoices();
            final IosgramWrappedStore.PeriodStats loaded = store.loadYear(targetYear);
            final int pending = targetYear > 0 ? store.getPendingDialogsCount(targetYear) : 0;
            final boolean needFullSync = targetYear > 0 && (loaded.sentMessages == 0 || pending > 0);
            AndroidUtilities.runOnUIThread(() -> {
                if (dismissed) return;
                availableYears = yrs;
                applyLoadedStats(loaded, true);
                updateSyncBanner(store.getSyncState());
                if (!store.isSyncing()) {
                    if (needFullSync) {
                        store.startYearSync(targetYear > 0 ? targetYear : IosgramWrappedStore.currentYear(), true);
                    } else if (IosgramWrappedStore.isAutoDailySyncEnabled()) {
                        store.maybeRunAutoDailySync();
                    }
                }
            });
        });
    }

    private void reloadYearFromDb(boolean showSpinner, boolean rebuildQuizIfUntouched) {
        if (showSpinner && stepCardHost != null) {
            stepCardHost.removeAllViews();
            final ProgressBar pb = new ProgressBar(getContext());
            stepCardHost.addView(pb, LayoutHelper.createLinear(36, 36, Gravity.CENTER, 0, 48, 0, 48));
        }
        final int yr = targetYear;
        Utilities.globalQueue.postRunnable(() -> {
            if (yr > 0) store.seedFromLocalCacheBlocking(yr);
            final List<Integer> yrs = buildYearChoices();
            final IosgramWrappedStore.PeriodStats loaded = store.loadYear(yr);
            AndroidUtilities.runOnUIThread(() -> {
                if (dismissed) return;
                availableYears = yrs;
                applyLoadedStats(loaded, rebuildQuizIfUntouched);
            });
        });
    }

    private void applyLoadedStats(IosgramWrappedStore.PeriodStats loaded, boolean forceRebuildQuiz) {
        this.stats = loaded;
        this.snapshotInput = loaded.toEngineSnapshot(IosgramConfig.isRussian());
        if (forceRebuildQuiz || quizSession == null || quizSession.size() == 0) {
            final long seed = ((long) targetYear * 1315423911L) ^ UserConfig.getInstance(account).getClientUserId();
            this.quizSession = new IosgramWrappedEngine.QuizSession(snapshotInput, seed);
        }
        this.forecastBundle = IosgramWrappedEngine.buildForecast(snapshotInput);
        renderActiveView();
    }

    private List<Integer> buildYearChoices() {
        final List<Integer> dbYears = store.getAvailableYears();
        final List<Integer> out = new ArrayList<>();
        final int cur = IosgramWrappedStore.currentYear();
        out.add(cur);
        if (!out.contains(cur - 1)) out.add(cur - 1);
        for (int y : dbYears) {
            if (y > 2012 && !out.contains(y)) out.add(y);
        }
        out.add(0); // All-time option
        return out;
    }

    private void selectYear(int year) {
        if (year == targetYear && stats != null) return;
        targetYear = year;
        stepIndex = 0;
        quizSession = null;
        reloadYearFromDb(true, true);
        if (year > 0 && !store.isSyncing()) {
            Utilities.globalQueue.postRunnable(() -> {
                final IosgramWrappedStore.PeriodStats check = store.loadYear(year);
                if (check.sentMessages == 0 || store.getPendingDialogsCount(year) > 0) {
                    store.startYearSync(year, true);
                }
            });
        }
    }

    private void toggleTheme() {
        darkTheme = !darkTheme;
        IosgramConfig.prefs().edit().putInt(KEY_DARK_OVERRIDE, darkTheme ? 1 : 0).apply();
        pal = new Palette(darkTheme);
        fixNavigationBar(pal.rootBg);
        rootView.setBackgroundColor(pal.rootBg);
        winterBackdrop.setDarkMode(darkTheme);
        styleChromeControls();
        renderActiveView();
    }

    // ---- Root Layout & Chrome -----------------------------------------------------------------

    private void buildRootUi(Context context) {
        final int screenH = Math.max(dp(580), AndroidUtilities.displaySize.y - AndroidUtilities.statusBarHeight);
        final int touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        rootView = new FrameLayout(context) {
            private float downX, downY;
            private boolean swiping;

            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                if (summaryMode) return super.onInterceptTouchEvent(ev);
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = ev.getX();
                        downY = ev.getY();
                        swiping = false;
                        break;
                    case MotionEvent.ACTION_MOVE:
                        final float dx = ev.getX() - downX;
                        final float dy = ev.getY() - downY;
                        if (Math.abs(dx) > touchSlop * 2.1f && Math.abs(dx) > Math.abs(dy) * 1.65f) {
                            if (!isInsideHorizontalScroller(this, (int) ev.getX(), (int) ev.getY())) {
                                swiping = true;
                                return true;
                            }
                        }
                        break;
                }
                return super.onInterceptTouchEvent(ev);
            }

            @Override
            public boolean onTouchEvent(MotionEvent ev) {
                if (swiping && (ev.getActionMasked() == MotionEvent.ACTION_UP || ev.getActionMasked() == MotionEvent.ACTION_CANCEL)) {
                    final float dx = ev.getX() - downX;
                    swiping = false;
                    if (Math.abs(dx) > dp(52)) {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        if (dx < 0) goNextStep(); else goPrevStep();
                    }
                    return true;
                }
                return super.onTouchEvent(ev);
            }
        };
        rootView.setBackgroundColor(pal.rootBg);
        rootView.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, screenH));

        winterBackdrop = new IosgramWrappedWinterView(context);
        winterBackdrop.setDarkMode(darkTheme);
        rootView.addView(winterBackdrop, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, screenH));

        // Story container
        storyContainer = new LinearLayout(context);
        storyContainer.setOrientation(LinearLayout.VERTICAL);

        // 1. Segmented 8-step bar (each segment tappable!)
        segBar = new LinearLayout(context);
        segBar.setOrientation(LinearLayout.HORIZONTAL);
        segBar.setPadding(dp(14), dp(12), dp(14), dp(6));
        for (int i = 0; i < STEP_COUNT; i++) {
            final int targetStep = i;
            final FrameLayout hit = new FrameLayout(context);
            hit.setPadding(0, dp(5), 0, dp(5));
            final View seg = new View(context);
            hit.addView(seg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3.5f)));
            hit.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                jumpToStep(targetStep);
            });
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = dp(4);
            segBar.addView(hit, lp);
        }
        storyContainer.addView(segBar, LayoutHelper.createLinear(-1, -2));

        // 2. Top chrome bar: Step label | Theme toggle | Summary | Refresh | Close
        final LinearLayout topBar = new LinearLayout(context);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(14), dp(2), dp(14), dp(6));

        stepBadgeView = label(context, 12.5f, IosFonts.semibold(), pal.textSecondary);
        stepBadgeView.setSingleLine(true);
        stepBadgeView.setEllipsize(TextUtils.TruncateAt.END);
        topBar.addView(stepBadgeView, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 6, 0));

        themeBtn = makeHeaderPill(context, darkTheme ? "☀" : "☾", this::toggleTheme);
        topBar.addView(themeBtn, LayoutHelper.createLinear(-2, 30, 0, 0, 6, 0));

        summaryToggleBtn = makeHeaderPill(context, t("Сводка", "List"), () -> setSummaryMode(true));
        topBar.addView(summaryToggleBtn, LayoutHelper.createLinear(-2, 30, 0, 0, 6, 0));

        final TextView syncBtn = makeHeaderPill(context, "↻", () -> {
            final int yr = targetYear > 0 ? targetYear : IosgramWrappedStore.currentYear();
            if (store.isSyncing()) {
                Toast.makeText(context, t("Синхронизация уже выполняется в фоне", "Background sync is already running"), Toast.LENGTH_SHORT).show();
            } else {
                store.startYearSync(yr, true);
                Toast.makeText(context, t("Обновляем итоги в фоне…", "Refreshing Wrapped in background…"), Toast.LENGTH_SHORT).show();
            }
        });
        syncBtn.setTag("chrome_pill");
        topBar.addView(syncBtn, LayoutHelper.createLinear(-2, 30, 0, 0, 6, 0));

        final TextView closeBtn = makeHeaderPill(context, "✕", this::dismiss);
        closeBtn.setTag("chrome_pill");
        topBar.addView(closeBtn, LayoutHelper.createLinear(-2, 30));

        storyContainer.addView(topBar, LayoutHelper.createLinear(-1, -2));

        // 3. Background sync progress banner
        syncBanner = new LinearLayout(context);
        syncBanner.setOrientation(LinearLayout.HORIZONTAL);
        syncBanner.setGravity(Gravity.CENTER_VERTICAL);
        syncBanner.setPadding(dp(12), dp(6), dp(12), dp(6));
        syncBanner.setVisibility(View.GONE);
        final ProgressBar miniPb = new ProgressBar(context);
        syncBanner.addView(miniPb, LayoutHelper.createLinear(14, 14, 0, 0, 8, 0));
        syncBannerText = label(context, 11.5f, IosFonts.medium(), pal.textPrimary);
        syncBannerText.setSingleLine(true);
        syncBannerText.setEllipsize(TextUtils.TruncateAt.END);
        syncBanner.addView(syncBannerText, LayoutHelper.createLinear(0, -2, 1f));
        storyContainer.addView(syncBanner, LayoutHelper.createLinear(-1, -2, 14, 0, 14, 6));

        // 4. Scrollable step card host
        stepScrollView = new ScrollView(context);
        stepScrollView.setVerticalScrollBarEnabled(false);
        stepScrollView.setFillViewport(true);
        stepScrollView.setClipToPadding(false);
        stepScrollView.setPadding(dp(14), dp(2), dp(14), dp(8));

        stepCardHost = new LinearLayout(context);
        stepCardHost.setOrientation(LinearLayout.VERTICAL);
        stepScrollView.addView(stepCardHost, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        storyContainer.addView(stepScrollView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 5. Bottom navigation bar: Back & Next
        final LinearLayout bottomBar = new LinearLayout(context);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setPadding(dp(14), dp(6), dp(14), dp(14));

        navPrevBtn = makeNavButton(context, false, this::goPrevStep);
        bottomBar.addView(navPrevBtn, LayoutHelper.createLinear(0, 44, 1f, 0, 0, 6, 0));

        navNextBtn = makeNavButton(context, true, this::goNextStep);
        bottomBar.addView(navNextBtn, LayoutHelper.createLinear(0, 44, 1.35f, 6, 0, 0, 0));

        storyContainer.addView(bottomBar, LayoutHelper.createLinear(-1, -2));
        rootView.addView(storyContainer, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, screenH));

        // Summary list container
        summaryContainer = new LinearLayout(context);
        summaryContainer.setOrientation(LinearLayout.VERTICAL);
        summaryContainer.setVisibility(View.GONE);
        summaryScroll = new ScrollView(context);
        summaryScroll.setVerticalScrollBarEnabled(false);
        summaryContainer.addView(summaryScroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        rootView.addView(summaryContainer, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, screenH));

        styleChromeControls();
    }

    private void styleChromeControls() {
        stepBadgeView.setTextColor(pal.textSecondary);
        themeBtn.setText(darkTheme ? "☀" : "☾");
        styleHeaderPill(themeBtn);
        styleHeaderPill(summaryToggleBtn);
        final ViewGroup topBar = (ViewGroup) themeBtn.getParent();
        for (int i = 0; i < topBar.getChildCount(); i++) {
            final View ch = topBar.getChildAt(i);
            if ("chrome_pill".equals(ch.getTag()) && ch instanceof TextView) {
                styleHeaderPill((TextView) ch);
            }
        }
        final GradientDrawable sbBg = new GradientDrawable();
        sbBg.setCornerRadius(dp(12));
        sbBg.setColor(pal.accentPineSoftBg);
        sbBg.setStroke(Math.max(1, dp(0.8f)), pal.accentPine);
        syncBanner.setBackground(sbBg);
        syncBannerText.setTextColor(pal.textPrimary);
    }

    private TextView makeHeaderPill(Context ctx, String txt, Runnable onClick) {
        final TextView tv = label(ctx, 12.5f, IosFonts.semibold(), pal.textPrimary);
        tv.setText(txt);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(11), 0, dp(11), 0);
        styleHeaderPill(tv);
        tv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return tv;
    }

    private void styleHeaderPill(TextView tv) {
        tv.setTextColor(pal.textPrimary);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(15));
        bg.setColor(pal.cardBg);
        bg.setStroke(Math.max(1, dp(0.75f)), pal.cardStroke);
        tv.setBackground(bg);
    }

    private TextView makeNavButton(Context ctx, boolean primary, Runnable onClick) {
        final TextView tv = label(ctx, 14.5f, IosFonts.semibold(), primary ? pal.primaryCtaText : pal.textPrimary);
        tv.setGravity(Gravity.CENTER);
        tv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return tv;
    }

    private void updateNavButtons() {
        final boolean first = (stepIndex == 0);
        final boolean last = (stepIndex == STEP_COUNT - 1);

        navPrevBtn.setAlpha(first ? 0.38f : 1f);
        navPrevBtn.setEnabled(!first);
        navPrevBtn.setText(t("‹ Назад", "‹ Back"));
        final GradientDrawable prevBg = new GradientDrawable();
        prevBg.setCornerRadius(dp(22));
        prevBg.setColor(pal.cardBg);
        prevBg.setStroke(Math.max(1, dp(0.8f)), pal.cardStroke);
        navPrevBtn.setBackground(prevBg);
        navPrevBtn.setTextColor(pal.textPrimary);

        final GradientDrawable nextBg = new GradientDrawable();
        nextBg.setCornerRadius(dp(22));
        nextBg.setColor(pal.primaryCtaBg);
        navNextBtn.setBackground(nextBg);
        navNextBtn.setTextColor(pal.primaryCtaText);

        if (stepIndex == 0) {
            navNextBtn.setText(t("Открыть итоги →", "Start Recap →"));
        } else if (stepIndex == 5 && quizSession != null && !quizSession.areSecretFactsUnlocked()) {
            navNextBtn.setText(t("Пропустить квиз ›", "Skip Quiz ›"));
        } else if (last) {
            navNextBtn.setText(t("С начала ↻", "Replay ↻"));
        } else {
            navNextBtn.setText(t("Дальше ›", "Next ›"));
        }
    }

    private void updateSegmentedBar() {
        for (int i = 0; i < segBar.getChildCount(); i++) {
            final FrameLayout hit = (FrameLayout) segBar.getChildAt(i);
            final View seg = hit.getChildAt(0);
            final GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(2));
            if (i < stepIndex) {
                gd.setColor(pal.accentPine);
            } else if (i == stepIndex) {
                gd.setColor(pal.accentGold);
            } else {
                gd.setColor(pal.barTrack);
            }
            seg.setBackground(gd);
        }
    }

    private void updateSyncBanner(IosgramWrappedStore.SyncState st) {
        if (syncBanner == null) return;
        if (st == null || !st.running) {
            syncBanner.setVisibility(View.GONE);
            return;
        }
        syncBanner.setVisibility(View.VISIBLE);
        if (st.floodWaitSec > 0) {
            syncBannerText.setText(t("Бережная пауза Telegram: ", "Telegram rate-limit pause: ") + st.floodWaitSec + "s");
        } else {
            final String cur = !TextUtils.isEmpty(st.currentName) ? (" • " + st.currentName) : "";
            syncBannerText.setText(t("Собираем статистику ", "Syncing ")
                + st.dialogsDone + "/" + Math.max(1, st.dialogsTotal)
                + " (+" + fmt(st.messagesAdded) + ")" + cur);
        }
    }

    // ---- Step Navigation ----------------------------------------------------------------------

    private void jumpToStep(int target) {
        final int clamped = Math.max(0, Math.min(STEP_COUNT - 1, target));
        if (clamped == stepIndex) return;
        // If user jumps past Step 5 (Quiz) directly to Forecast/Final Card, unlock secrets gracefully
        if (stepIndex == 5 && clamped > 5 && quizSession != null && !quizSession.areSecretFactsUnlocked()) {
            quizSession.skip();
        }
        stepIndex = clamped;
        renderStoryStep(true);
    }

    private void goNextStep() {
        if (stepIndex == 5 && quizSession != null && !quizSession.areSecretFactsUnlocked()) {
            quizSession.skip();
        }
        if (stepIndex < STEP_COUNT - 1) {
            stepIndex++;
        } else {
            stepIndex = 0;
        }
        renderStoryStep(true);
    }

    private void goPrevStep() {
        if (stepIndex > 0) {
            stepIndex--;
            renderStoryStep(true);
        }
    }

    private void setSummaryMode(boolean summary) {
        summaryMode = summary;
        storyContainer.setVisibility(summary ? View.GONE : View.VISIBLE);
        winterBackdrop.setVisibility(summary ? View.GONE : View.VISIBLE);
        summaryContainer.setVisibility(summary ? View.VISIBLE : View.GONE);
        renderActiveView();
    }

    private void renderActiveView() {
        if (stats == null) return;
        if (summaryMode) {
            renderSummarySheet();
        } else {
            renderStoryStep(false);
        }
    }

    private static final String[] STEP_TITLES_RU = {
        "1/8 • Новогодняя обложка",
        "2/8 • Ритм и круг общения",
        "3/8 • Темы и интересы",
        "4/8 • Эволюция за год",
        "5/8 • Музыкальные итоги",
        "6/8 • Новогодняя викторина",
        "7/8 • Прогнозы на новый год",
        "8/8 • Финальная открытка"
    };

    private static final String[] STEP_TITLES_EN = {
        "1/8 • Holiday Cover",
        "2/8 • Rhythm & Circle",
        "3/8 • Topics & Interests",
        "4/8 • Year Evolution",
        "5/8 • Music Recap",
        "6/8 • Holiday Quiz",
        "7/8 • Next-Year Forecast",
        "8/8 • Holiday Postcard"
    };

    private void renderStoryStep(boolean animateTransition) {
        if (stats == null) return;
        final Context ctx = getContext();
        updateSegmentedBar();
        stepBadgeView.setText(IosgramConfig.isRussian() ? STEP_TITLES_RU[stepIndex] : STEP_TITLES_EN[stepIndex]);
        updateNavButtons();

        stepCardHost.removeAllViews();
        stepScrollView.scrollTo(0, 0);

        final LinearLayout mainCard = makeMainCard(ctx);
        switch (stepIndex) {
            case 0:
                buildStep0Cover(ctx, mainCard);
                break;
            case 1:
                buildStep1RhythmAndCircle(ctx, mainCard);
                break;
            case 2:
                buildStep2InterestsPortrait(ctx, mainCard);
                break;
            case 3:
                buildStep3InterestsEvolution(ctx, mainCard);
                break;
            case 4:
                buildStep4MusicRecap(ctx, mainCard);
                break;
            case 5:
                buildStep5Quiz(ctx, mainCard);
                break;
            case 6:
                buildStep6Forecasts(ctx, mainCard);
                break;
            case 7:
            default:
                buildStep7FinalHolidayCard(ctx, mainCard);
                break;
        }
        stepCardHost.addView(mainCard, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 8));

        if (animateTransition) {
            mainCard.setAlpha(0f);
            mainCard.setTranslationY(dp(10));
            mainCard.animate().alpha(1f).translationY(0f).setDuration(210L).start();
        }
    }

    // ===========================================================================================
    // STEP 0 — Holiday Cover & Scale Overview (Zero Spoilers!)
    // ===========================================================================================

    private void buildStep0Cover(Context ctx, LinearLayout card) {
        addYearSelectorStrip(ctx, card);

        final String yrLabel = targetYear > 0 ? String.valueOf(targetYear) : t("Все годы", "All Years");
        addKickerBadge(ctx, card, "🎄 " + t("НОВОГОДНИЙ ВЫПУСК • ", "HOLIDAY EDITION • ") + yrLabel, pal.accentGold, pal.accentGoldSoftBg);

        addHeroTitle(ctx, card, targetYear > 0
            ? t("Твой " + targetYear + " год в живых деталях", "Your " + targetYear + " in Living Detail")
            : t("Вся хроника твоего общения", "Your Complete Communication Chronicle"));
        addSubtitle(ctx, card, dateRangeLabel(targetYear));

        if (stats.sentMessages == 0 && stats.ownChannelsPosts == 0) {
            final LinearLayout emptyBox = makeInnerBox(ctx);
            final TextView msg = label(ctx, 14f, IosFonts.regular(), pal.textSecondary);
            msg.setLineSpacing(dp(2.5f), 1f);
            msg.setText(store.isSyncing()
                ? t("Собираем твою новогоднюю историю в фоновом режиме… Первые цифры появятся уже через несколько секунд, даже если закрыть это окно.",
                    "Collecting your holiday recap in the background… Numbers will appear in seconds and continue syncing even if you close this sheet.")
                : t("За выбранный период пока нет сохранённых отправленных сообщений. Нажми кнопку ниже, чтобы запустить бережную синхронизацию.",
                    "No saved sent messages for this period yet. Tap below to run a gentle sync."));
            emptyBox.addView(msg, LayoutHelper.createLinear(-1, -2));
            card.addView(emptyBox, LayoutHelper.createLinear(-1, -2, 0, 10, 0, 10));
            if (!store.isSyncing()) {
                card.addView(makeActionButton(ctx, t("Собрать итоги за год", "Build Year Recap"), true, () -> {
                    store.startYearSync(targetYear > 0 ? targetYear : IosgramWrappedStore.currentYear(), true);
                }), LayoutHelper.createLinear(-1, 46, 0, 4, 0, 4));
            }
            return;
        }

        // Personal archetype banner
        final String[] arch = computeArchetype(stats);
        final LinearLayout archBox = makeInnerBox(ctx);
        final GradientDrawable archBg = new GradientDrawable();
        archBg.setCornerRadius(dp(16));
        archBg.setColor(pal.accentGoldSoftBg);
        archBg.setStroke(Math.max(1, dp(0.9f)), pal.accentGold);
        archBox.setBackground(archBg);

        final TextView archTag = label(ctx, 11f, IosFonts.semibold(), pal.accentGold);
        archTag.setText(t("ТВОЙ АРХЕТИП ГОДА", "YOUR YEAR ARCHETYPE"));
        archBox.addView(archTag, LayoutHelper.createLinear(-1, -2));

        final TextView archName = label(ctx, 21f, IosFonts.bold(), pal.textPrimary);
        archName.setText(Emoji.replaceEmoji(arch[0], archName.getPaint().getFontMetricsInt(), false));
        archBox.addView(archName, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 4));

        final TextView archDesc = label(ctx, 13.5f, IosFonts.regular(), pal.textSecondary);
        archDesc.setLineSpacing(dp(2f), 1f);
        archDesc.setText(arch[1]);
        archBox.addView(archDesc, LayoutHelper.createLinear(-1, -2));
        card.addView(archBox, LayoutHelper.createLinear(-1, -2, 0, 8, 0, 12));

        // Macro volume KPIs (intentionally general — zero spoilers for Step 6 Quiz!)
        addKpiRow(ctx, card,
            fmt(stats.sentMessages), t("отправлено сообщений", "messages sent"),
            fmt(stats.wordsWritten), t("написано слов", "words written"));
        addKpiRow(ctx, card,
            fmt(stats.activeDays), t("активных дней в году", "active days"),
            fmt(stats.totalDialogs), t("живых диалогов и групп", "active chats & groups"));

        // Anti-spoiler teaser note
        final LinearLayout teaser = makeInnerBox(ctx);
        final TextView tt = label(ctx, 12.8f, IosFonts.medium(), pal.textSecondary);
        tt.setLineSpacing(dp(2f), 1f);
        final int qCount = quizSession != null ? quizSession.size() : 0;
        tt.setText(qCount > 0 && !quizSession.areSecretFactsUnlocked()
            ? t("✨ Интрига сохранена: главные рекорды #1 прибережены для новогодней викторины на шаге 6 (" + qCount + " вопр.), а после неё откроются полностью.",
                "✨ Zero spoilers: your #1 personal records are saved for the Step 6 Holiday Quiz (" + qCount + " questions) and unlock right after.")
            : t("🔓 Все персональные рекорды года открыты — листай карточки или сразу переходи к новогодней открытке!",
                "🔓 All personal records are unlocked — swipe through or jump straight to your holiday postcard!"));
        teaser.addView(tt, LayoutHelper.createLinear(-1, -2));
        card.addView(teaser, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 4));
    }

    // ===========================================================================================
    // STEP 1 — Rhythm, Formats & Inner Circle (Strict Anti-Spoiler Partitioning!)
    // ===========================================================================================

    private void buildStep1RhythmAndCircle(Context ctx, LinearLayout card) {
        addKickerBadge(ctx, card, "🕰️ " + t("РИТМ И ОКРУЖЕНИЕ", "RHYTHM & CIRCLE"), pal.accentPine, pal.accentPineSoftBg);
        addHeroTitle(ctx, card, t("Как звучал твой день и с кем ты был(а) рядом", "How Your Days Flowed & Who Shared Them"));

        // 1. 4-period day distribution (macro rhythm — never spoils exact peak hour!)
        addSectionHeader(ctx, card, t("Распределение по времени суток", "Time-of-Day Balance"));
        final LinearLayout dayBox = makeInnerBox(ctx);
        final int totalMsg = Math.max(1, stats.sentMessages);
        addShareBar(ctx, dayBox, t("🌙 Ночь (00–06)", "🌙 Night (00–06)"), stats.nightMessages, totalMsg, pal.accentIce);
        addShareBar(ctx, dayBox, t("🌅 Утро (06–12)", "🌅 Morning (06–12)"), stats.morningMessages, totalMsg, pal.accentGold);
        addShareBar(ctx, dayBox, t("☀️ День (12–18)", "☀️ Afternoon (12–18)"), stats.afternoonMessages, totalMsg, pal.accentPine);
        addShareBar(ctx, dayBox, t("🌆 Вечер (18–24)", "🌆 Evening (18–24)"), stats.eveningMessages, totalMsg, pal.accentCoral);

        if (isReserved(IosgramWrappedEngine.FactKey.PEAK_HOUR)) {
            addSecretVaultRow(ctx, dayBox, t("Точный пиковый час суток", "Exact peak hour of the day"));
        } else if (stats.sentMessages > 0) {
            addUnlockedFactRow(ctx, dayBox, t("Пиковый час", "Peak hour"), IosgramWrappedEngine.hourSlot(stats.peakHour));
        }
        if (isReserved(IosgramWrappedEngine.FactKey.LONGEST_STREAK)) {
            addSecretVaultRow(ctx, dayBox, t("Самая длинная серия дней подряд", "Longest consecutive day streak"));
        } else if (stats.longestStreak > 0) {
            addUnlockedFactRow(ctx, dayBox, t("Лучшая серия подряд", "Longest streak"),
                IosgramWrappedEngine.formatDays(stats.longestStreak, IosgramConfig.isRussian()));
        }
        card.addView(dayBox, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 10));

        // 2. Weekday vs Weekend + H1 vs H2
        final int wkPct = Math.round(stats.weekdayMessages * 100f / totalMsg);
        addKpiRow(ctx, card,
            wkPct + "% / " + (100 - wkPct) + "%", t("будни / выходные", "weekdays / weekend"),
            fmt(stats.h1Messages) + " → " + fmt(stats.h2Messages), t("I п/г → II п/г", "H1 → H2 volume"));

        // 3. Close Circle (masks #1 if TOP_PERSON_1 is reserved in Quiz!)
        if (!stats.topPeople.isEmpty()) {
            addSectionHeader(ctx, card, t("Тёплый круг личных диалогов", "Inner Circle (Direct Chats)"));
            final LinearLayout pBox = makeInnerBox(ctx);
            final boolean maskTop1 = isReserved(IosgramWrappedEngine.FactKey.TOP_PERSON_1);
            final int maxSent = Math.max(1, stats.topPeople.get(0).sentCount);
            for (int i = 0; i < Math.min(5, stats.topPeople.size()); i++) {
                if (i == 0 && maskTop1) {
                    addSecretVaultRow(ctx, pBox, t("#1 Главный собеседник года — угадай в викторине!", "#1 Top person of the year — guess in the Quiz!"));
                } else {
                    pBox.addView(makePeerRow(ctx, i + 1, stats.topPeople.get(i), maxSent));
                }
            }
            card.addView(pBox, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 10));
        }

        // 4. Compatibility & Groups / Channels summary
        if (!stats.compatibility.isEmpty()) {
            addSectionHeader(ctx, card, t("Индекс взаимности и общего ритма", "Reciprocity & Shared Rhythm"));
            final LinearLayout cBox = makeInnerBox(ctx);
            final boolean maskCompat1 = isReserved(IosgramWrappedEngine.FactKey.BEST_COMPAT_1);
            for (int i = 0; i < Math.min(3, stats.compatibility.size()); i++) {
                final IosgramWrappedStore.CompatInfo ci = stats.compatibility.get(i);
                if (i == 0 && maskCompat1) {
                    addSecretVaultRow(ctx, cBox, t("Лидер совместимости (" + ci.score + "%) — откроется в викторине", "Top wavelength match (" + ci.score + "%) — unlocks in Quiz"));
                } else {
                    addSimpleKeyValue(ctx, cBox, "🤝 " + ci.peer.name, ci.score + "% • " + ci.verdict);
                }
            }
            card.addView(cBox, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 6));
        }
    }

    // ===========================================================================================
    // STEP 2 — Semantic Portrait of Interests & Expression
    // ===========================================================================================

    private void buildStep2InterestsPortrait(Context ctx, LinearLayout card) {
        addKickerBadge(ctx, card, "🧭 " + t("КАРТА ИНТЕРЕСОВ", "INTEREST PORTRAIT"), pal.accentGold, pal.accentGoldSoftBg);
        addHeroTitle(ctx, card, t("О чём ты думал(а), спорил(а) и писал(а)", "What Captured Your Mind & Words"));
        addSubtitle(ctx, card, t("Семантические темы выделены из твоих собственных сообщений и постов без служебного шума и стоп-слов.",
            "Semantic topics extracted strictly from your own written messages and posts, excluding filler and stop words."));

        final IosgramWrappedTopics.InterestEvolution evo = stats.interestEvolution;
        if (evo == null || !evo.hasMeaningfulTopics()) {
            final LinearLayout empty = makeInnerBox(ctx);
            final TextView tv = label(ctx, 13.5f, IosFonts.regular(), pal.textSecondary);
            tv.setText(t("В выбранном периоде пока недостаточно развёрнутых текстовых сообщений, чтобы уверенно выделить тематические кластеры — мы не додумываем темы без реальной опоры на текст.",
                "Not enough extended text messages in this period yet to extract reliable topic clusters — we never invent topics without textual evidence."));
            empty.addView(tv, LayoutHelper.createLinear(-1, -2));
            card.addView(empty, LayoutHelper.createLinear(-1, -2, 0, 8, 0, 10));
        } else {
            final LinearLayout tBox = makeInnerBox(ctx);
            final boolean maskTopTopic = isReserved(IosgramWrappedEngine.FactKey.RISING_OR_TOP_TOPIC)
                && evo.risingTopics.isEmpty();
            for (int i = 0; i < Math.min(6, evo.topTopics.size()); i++) {
                final IosgramWrappedTopics.TopicSummary ts = evo.topTopics.get(i);
                if (i == 0 && maskTopTopic) {
                    addSecretVaultRow(ctx, tBox, t("#1 Главная тема года (" + ts.sharePercent + "%) — засекречена до квиза", "#1 Topic of the year (" + ts.sharePercent + "%) — saved for Quiz"));
                    continue;
                }
                addTopicRow(ctx, tBox, i + 1, ts);
            }
            card.addView(tBox, LayoutHelper.createLinear(-1, -2, 0, 6, 0, 10));
        }

        // Expressive palette: Emoji (#2..#8 if #1 reserved) & Signature Words (#2..#10 if #1 reserved)
        if (!stats.topEmoji.isEmpty()) {
            addSectionHeader(ctx, card, t("Эмоциональная палитра", "Emotional Palette"));
            final LinearLayout emBox = makeInnerBox(ctx);
            final boolean maskEm1 = isReserved(IosgramWrappedEngine.FactKey.TOP_EMOJI_1);
            if (maskEm1) {
                addSecretVaultRow(ctx, emBox, t("Эмодзи #1 прибережён для вопроса викторины", "#1 Emoji saved for the Quiz"));
            }
            final HorizontalScrollView hs = new HorizontalScrollView(ctx);
            hs.setHorizontalScrollBarEnabled(false);
            final LinearLayout strip = new LinearLayout(ctx);
            strip.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = maskEm1 ? 1 : 0; i < Math.min(10, stats.topEmoji.size()); i++) {
                final Map.Entry<String, Integer> e = stats.topEmoji.get(i);
                final LinearLayout pill = new LinearLayout(ctx);
                pill.setOrientation(LinearLayout.VERTICAL);
                pill.setGravity(Gravity.CENTER);
                pill.setPadding(dp(12), dp(8), dp(12), dp(8));
                final GradientDrawable pb = new GradientDrawable();
                pb.setCornerRadius(dp(14));
                pb.setColor(pal.pillBg);
                pill.setBackground(pb);

                final TextView et = label(ctx, 22f, IosFonts.regular(), pal.textPrimary);
                et.setText(Emoji.replaceEmoji(e.getKey(), et.getPaint().getFontMetricsInt(), false));
                pill.addView(et, LayoutHelper.createLinear(-2, -2));

                final TextView ct = label(ctx, 11f, IosFonts.semibold(), pal.textSecondary);
                ct.setText("×" + fmt(e.getValue()));
                pill.addView(ct, LayoutHelper.createLinear(-2, -2, 0, 2, 0, 0));
                strip.addView(pill, LayoutHelper.createLinear(-2, -2, 0, 0, 8, 0));
            }
            hs.addView(strip);
            emBox.addView(hs, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));
            card.addView(emBox, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 10));
        }

        // Top Stickers visual strip
        if (!stats.topStickers.isEmpty()) {
            addSectionHeader(ctx, card, t("Любимые стикеры", "Favorite Stickers"));
            final HorizontalScrollView shs = new HorizontalScrollView(ctx);
            shs.setHorizontalScrollBarEnabled(false);
            final LinearLayout sRow = new LinearLayout(ctx);
            sRow.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < Math.min(8, stats.topStickers.size()); i++) {
                sRow.addView(makeStickerTile(ctx, stats.topStickers.get(i)), LayoutHelper.createLinear(76, -2, 0, 0, 8, 0));
            }
            shs.addView(sRow);
            card.addView(shs, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 6));
        }
    }

    // ===========================================================================================
    // STEP 3 — Full-Year Evolution of Interests & Monthly Arc
    // ===========================================================================================

    private void buildStep3InterestsEvolution(Context ctx, LinearLayout card) {
        addKickerBadge(ctx, card, "📈 " + t("ДИНАМИКА ЗА ГОД", "YEAR EVOLUTION"), pal.accentPine, pal.accentPineSoftBg);
        addHeroTitle(ctx, card, t("Как менялись твои темы от зимы к декабрю", "How Your Focus Shifted Across the Year"));

        // 1. 12-Month Activity Bar Chart (respects PEAK_MONTH secret until Quiz done!)
        addSectionHeader(ctx, card, t("Пульс активности по месяцам", "12-Month Activity Pulse"));
        final LinearLayout mBox = makeInnerBox(ctx);
        mBox.addView(makeMonthlyBars(ctx, stats.byMonth, !isReserved(IosgramWrappedEngine.FactKey.PEAK_MONTH), stats.peakMonth));
        if (isReserved(IosgramWrappedEngine.FactKey.PEAK_MONTH)) {
            addSecretVaultRow(ctx, mBox, t("Название рекордного месяца раскроется в викторине", "Peak month name unlocks in the Quiz"));
        } else if (stats.byMonth[stats.peakMonth] > 0) {
            addUnlockedFactRow(ctx, mBox, t("Главный пик года", "Peak month"),
                IosgramWrappedEngine.monthName(stats.peakMonth, IosgramConfig.isRussian()) + " (" + fmt(stats.byMonth[stats.peakMonth]) + ")");
        }
        card.addView(mBox, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 10));

        final IosgramWrappedTopics.InterestEvolution evo = stats.interestEvolution;
        if (evo == null || !evo.hasMeaningfulTopics()) {
            final LinearLayout note = makeInnerBox(ctx);
            final TextView tv = label(ctx, 13.5f, IosFonts.regular(), pal.textSecondary);
            tv.setText(t("Помесячная смена тем появится по мере накопления текстовых обсуждений в разные сезоны года.",
                "Seasonal topic shifts will appear as text discussions span multiple months of the year."));
            note.addView(tv, LayoutHelper.createLinear(-1, -2));
            card.addView(note, LayoutHelper.createLinear(-1, -2));
            return;
        }

        // 2. Seasonal / Quarterly Timeline
        if (!evo.timeline.isEmpty()) {
            addSectionHeader(ctx, card, t("Сезонный таймлайн интересов", "Seasonal Topic Timeline"));
            final LinearLayout tlBox = makeInnerBox(ctx);
            final boolean ru = IosgramConfig.isRussian();
            for (int i = 0; i < evo.timeline.size(); i++) {
                final IosgramWrappedTopics.SeasonSlice sl = evo.timeline.get(i);
                final String val = sl.primaryTopic.icon + " " + sl.primaryTopic.title(ru)
                    + (sl.secondaryTopic != null ? ("  •  " + sl.secondaryTopic.icon + " " + sl.secondaryTopic.title(ru)) : "");
                addSimpleKeyValue(ctx, tlBox, sl.label(ru), val);
            }
            card.addView(tlBox, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 10));
        }

        // 3. Rising / Emerged / Fading / Core shifts toward Year-End
        final boolean ru = IosgramConfig.isRussian();
        final boolean maskRising1 = isReserved(IosgramWrappedEngine.FactKey.RISING_OR_TOP_TOPIC) && !evo.risingTopics.isEmpty();
        final LinearLayout shiftBox = makeInnerBox(ctx);
        boolean addedAnyShift = false;

        if (!evo.risingTopics.isEmpty()) {
            addedAnyShift = true;
            if (maskRising1) {
                addSecretVaultRow(ctx, shiftBox, t("📈 Главный растущий интерес II полугодия — вопрос в квизе!", "📈 #1 Rising H2 topic — featured in Quiz!"));
                for (int i = 1; i < evo.risingTopics.size(); i++) {
                    final IosgramWrappedTopics.TopicSummary rt = evo.risingTopics.get(i);
                    addSimpleKeyValue(ctx, shiftBox, "📈 " + t("Выросло к осени", "Grew in H2"),
                        rt.def.icon + " " + rt.def.title(ru) + " (+" + rt.h2GrowthPercent() + "%)");
                }
            } else {
                for (IosgramWrappedTopics.TopicSummary rt : evo.risingTopics) {
                    addSimpleKeyValue(ctx, shiftBox, "📈 " + t("Выросло к концу года", "Surged in H2"),
                        rt.def.icon + " " + rt.def.title(ru) + " (+" + rt.h2GrowthPercent() + "%)");
                }
            }
        }
        if (!evo.emergedTopics.isEmpty()) {
            addedAnyShift = true;
            for (IosgramWrappedTopics.TopicSummary et : evo.emergedTopics) {
                addSimpleKeyValue(ctx, shiftBox, "✨ " + t("Новая тема года", "New in H2"),
                    et.def.icon + " " + et.def.title(ru) + " (" + fmt(et.h2Count) + ")");
            }
        }
        if (!evo.fadingTopics.isEmpty()) {
            addedAnyShift = true;
            for (IosgramWrappedTopics.TopicSummary ft : evo.fadingTopics) {
                addSimpleKeyValue(ctx, shiftBox, "📉 " + t("Отошло на второй план", "Quieted in H2"),
                    ft.def.icon + " " + ft.def.title(ru) + " (" + ft.h2GrowthPercent() + "%)");
            }
        }
        if (!evo.coreTopics.isEmpty()) {
            addedAnyShift = true;
            final IosgramWrappedTopics.TopicSummary ct = evo.coreTopics.get(0);
            addSimpleKeyValue(ctx, shiftBox, "🧭 " + t("Сквозной стержень года", "All-Year Core"),
                ct.def.icon + " " + ct.def.title(ru) + " (" + ct.activeMonths + (ru ? " мес." : " mo.") + ")");
        }
        if (addedAnyShift) {
            addSectionHeader(ctx, card, t("Что изменилось ко второй половине года", "Shifts Toward Year-End"));
            card.addView(shiftBox, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 6));
        }
    }

    // ===========================================================================================
    // STEP 4 — Honest Source-Separated Music Recap & Taste Shifts
    // ===========================================================================================

    private void buildStep4MusicRecap(Context ctx, LinearLayout card) {
        addKickerBadge(ctx, card, "🎧 " + t("МУЗЫКАЛЬНЫЕ ИТОГИ", "YEAR IN MUSIC"), pal.accentIce, pal.pillBg);
        addHeroTitle(ctx, card, t("Твой персональный саундтрек", "Your Personal Soundtrack"));

        final IosgramWrappedMusic.MusicYearSummary mus = stats.musicSummary;
        final boolean ru = IosgramConfig.isRussian();

        if (mus == null || !mus.hasAnyMusic()) {
            final LinearLayout empty = makeInnerBox(ctx);
            final TextView title = label(ctx, 15.5f, IosFonts.semibold(), pal.textPrimary);
            title.setText(t("Музыкальная активность пока не накопилась", "No Music Activity Recorded Yet"));
            empty.addView(title, LayoutHelper.createLinear(-1, -2));

            final TextView desc = label(ctx, 13.5f, IosFonts.regular(), pal.textSecondary);
            desc.setLineSpacing(dp(2.5f), 1f);
            desc.setText(t("Мы показываем только честные данные без выдуманных прослушиваний. Здесь автоматически появятся треки, которые ты слушаешь во встроенном плеере iOSgram, отмечаешь ♥, закрепляешь в своём профиле Telegram или отправляешь в чатах.",
                "We never fabricate listening stats. Tracks you play in the iOSgram player, mark with ♥, pin to your Telegram profile, or share in chats will automatically appear here."));
            empty.addView(desc, LayoutHelper.createLinear(-1, -2, 0, 6, 0, 0));
            card.addView(empty, LayoutHelper.createLinear(-1, -2, 0, 10, 0, 8));
            return;
        }

        // 1. Source badges strip (strict separation of Player vs Likes vs Profile vs Chat Audio vs SAF!)
        final List<String> srcBadges = mus.activeSourceLabels(ru);
        if (!srcBadges.isEmpty()) {
            final HorizontalScrollView hs = new HorizontalScrollView(ctx);
            hs.setHorizontalScrollBarEnabled(false);
            final LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (String b : srcBadges) {
                final TextView chip = label(ctx, 11.5f, IosFonts.semibold(), pal.accentPine);
                chip.setText(b);
                chip.setPadding(dp(10), dp(5), dp(10), dp(5));
                final GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(12));
                bg.setColor(pal.accentPineSoftBg);
                chip.setBackground(bg);
                row.addView(chip, LayoutHelper.createLinear(-2, -2, 0, 0, 6, 0));
            }
            hs.addView(row);
            card.addView(hs, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 10));
        }

        // 2. Top Tracks (mask #1 if TOP_MUSIC_ITEM is in Quiz!)
        if (!mus.topTracks.isEmpty()) {
            addSectionHeader(ctx, card, t("Главные треки", "Top Tracks"));
            final LinearLayout trBox = makeInnerBox(ctx);
            final boolean maskTr1 = isReserved(IosgramWrappedEngine.FactKey.TOP_MUSIC_ITEM);
            for (int i = 0; i < Math.min(5, mus.topTracks.size()); i++) {
                final IosgramWrappedMusic.TrackRank tr = mus.topTracks.get(i);
                if (i == 0 && maskTr1) {
                    addSecretVaultRow(ctx, trBox, t("#1 Трек года засекречен до вопроса в викторине", "#1 Track of the year is saved for the Quiz"));
                } else {
                    addMusicTrackRow(ctx, trBox, i + 1, tr, ru);
                }
            }
            card.addView(trBox, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 10));
        }

        // 3. Top Artists & Genres
        if (!mus.topArtists.isEmpty()) {
            addSectionHeader(ctx, card, t("Исполнители", "Top Artists"));
            final LinearLayout arBox = makeInnerBox(ctx);
            for (int i = 0; i < Math.min(4, mus.topArtists.size()); i++) {
                final IosgramWrappedMusic.ArtistRank ar = mus.topArtists.get(i);
                addSimpleKeyValue(ctx, arBox, (i + 1) + ". " + ar.artist,
                    ar.uniqueTracks + (ru ? " тр. • " : " tr. • ") + IosgramWrappedMusic.sourceBadge(ar.primarySource, ru));
            }
            card.addView(arBox, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 10));
        }

        if (!mus.topGenres.isEmpty()) {
            addSectionHeader(ctx, card, t("Жанровые акценты", "Genres"));
            final LinearLayout gBox = makeInnerBox(ctx);
            for (IosgramWrappedMusic.GenreRank gr : mus.topGenres) {
                addSimpleKeyValue(ctx, gBox, gr.genre, gr.sharePercent + "%");
            }
            card.addView(gBox, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 10));
        }

        // 4. Monthly / Seasonal Taste Shifts OR Honest Snapshot Notice
        addSectionHeader(ctx, card, t("Музыкальная динамика по сезонам", "Seasonal Music Shifts"));
        final LinearLayout shBox = makeInnerBox(ctx);
        if (mus.hasDatedMonthlyHistory && !mus.tasteShifts.isEmpty()) {
            for (IosgramWrappedMusic.MusicPeriodShift sh : mus.tasteShifts) {
                final String detail = sh.topArtistOrTrack
                    + (!sh.topGenre.isEmpty() ? (" • " + sh.topGenre) : "");
                addSimpleKeyValue(ctx, shBox, sh.periodLabel(ru), detail);
            }
        } else {
            final TextView honest = label(ctx, 12.8f, IosFonts.regular(), pal.textSecondary);
            honest.setLineSpacing(dp(2f), 1f);
            honest.setText(t("Честная пометка: сейчас доступен текущий срез твоей медиатеки и профиля без помесячной разбивки за весь год. По мере новых прослушиваний в плеере iOSgram здесь появится точная хроника по месяцам.",
                "Honesty note: currently showing your active music snapshot without multi-month timestamps. As new plays accumulate in the iOSgram player, month-by-month shifts will appear automatically."));
            shBox.addView(honest, LayoutHelper.createLinear(-1, -2));
        }
        card.addView(shBox, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 6));
    }

    // ===========================================================================================
    // STEP 5 — Interactive 10–15 Question Multi-Attempt Quiz (2 Attempts + Sources + Replay!)
    // ===========================================================================================

    private void buildStep5Quiz(Context ctx, LinearLayout card) {
        final boolean ru = IosgramConfig.isRussian();
        if (quizSession == null || quizSession.size() == 0) {
            addKickerBadge(ctx, card, "🎯 " + t("НОВОГОДНЯЯ ВИКТОРИНА", "HOLIDAY QUIZ"), pal.accentGold, pal.accentGoldSoftBg);
            addHeroTitle(ctx, card, t("Викторина готовится", "Quiz Is Warming Up"));
            addSubtitle(ctx, card, t("Как только синхронизация соберёт первые сообщения за год, здесь появятся 10–15 персональных вопросов.",
                "As soon as background sync gathers your year's messages, 10–15 personalized questions will appear here."));
            return;
        }

        if (quizSession.isFinished()) {
            buildQuizCompletedSummary(ctx, card, ru);
            return;
        }

        final int qIdx = quizSession.getCurrentIndex();
        final int totalQ = quizSession.size();
        final IosgramWrappedEngine.QuizItem q = quizSession.getCurrentQuestion();
        final boolean resolved = quizSession.isQuestionResolved(qIdx);
        final int remAttempts = quizSession.getRemainingAttempts(qIdx);
        final IosgramWrappedEngine.AttemptOutcome outcome = quizSession.getOutcome(qIdx);

        // Top quiz header row: Question X/N + Attempts badge + Reset/Skip links
        final LinearLayout headRow = new LinearLayout(ctx);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);

        final TextView qCounter = label(ctx, 12f, IosFonts.bold(), pal.accentGold);
        qCounter.setText((ru ? "ВОПРОС " : "QUESTION ") + (qIdx + 1) + " / " + totalQ + "  •  " + q.categoryBadge);
        headRow.addView(qCounter, LayoutHelper.createLinear(0, -2, 1f));

        final TextView attPill = label(ctx, 11.5f, IosFonts.semibold(),
            remAttempts == 1 ? pal.accentCoral : pal.accentPine);
        attPill.setText(resolved
            ? (ru ? ("Счёт: " + quizSession.getTotalSolvedCount() + "/" + totalQ) : ("Score: " + quizSession.getTotalSolvedCount() + "/" + totalQ))
            : (ru ? ("Попыток: " + remAttempts) : ("Attempts: " + remAttempts)));
        attPill.setPadding(dp(9), dp(4), dp(9), dp(4));
        final GradientDrawable attBg = new GradientDrawable();
        attBg.setCornerRadius(dp(10));
        attBg.setColor(remAttempts == 1 && !resolved ? pal.accentCoralSoftBg : pal.accentPineSoftBg);
        attPill.setBackground(attBg);
        headRow.addView(attPill, LayoutHelper.createLinear(-2, -2));
        card.addView(headRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));

        // Quiz mini progress bar
        final LinearLayout progTrack = new LinearLayout(ctx);
        progTrack.setOrientation(LinearLayout.HORIZONTAL);
        final GradientDrawable ptBg = new GradientDrawable();
        ptBg.setCornerRadius(dp(3));
        ptBg.setColor(pal.barTrack);
        progTrack.setBackground(ptBg);
        final float qFrac = (qIdx + (resolved ? 1f : 0.35f)) / Math.max(1f, totalQ);
        final View progFill = new View(ctx);
        final GradientDrawable pfBg = new GradientDrawable();
        pfBg.setCornerRadius(dp(3));
        pfBg.setColor(pal.accentGold);
        progFill.setBackground(pfBg);
        progTrack.addView(progFill, new LinearLayout.LayoutParams(0, dp(5), Math.min(1f, qFrac)));
        if (qFrac < 1f) progTrack.addView(new View(ctx), new LinearLayout.LayoutParams(0, dp(5), 1f - qFrac));
        card.addView(progTrack, LayoutHelper.createLinear(-1, 5, 0, 0, 0, 14));

        // Question prompt
        final TextView promptTv = label(ctx, 19.5f, IosFonts.bold(), pal.textPrimary);
        promptTv.setLineSpacing(dp(2.5f), 1f);
        promptTv.setText(Emoji.replaceEmoji(q.prompt, promptTv.getPaint().getFontMetricsInt(), false));
        card.addView(promptTv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

        // Retry hint banner after 1st wrong answer!
        if (outcome == IosgramWrappedEngine.AttemptOutcome.RETRY_AVAILABLE) {
            final LinearLayout retryBox = makeInnerBox(ctx);
            final GradientDrawable rb = new GradientDrawable();
            rb.setCornerRadius(dp(14));
            rb.setColor(pal.accentCoralSoftBg);
            rb.setStroke(Math.max(1, dp(0.9f)), pal.accentCoral);
            retryBox.setBackground(rb);
            final TextView rt = label(ctx, 13f, IosFonts.semibold(), pal.textPrimary);
            rt.setText(t("Почти! Осталась вторая попытка — присмотрись к оставшимся вариантам ✨",
                "Close! You have 1 attempt left — pick among the remaining options ✨"));
            retryBox.addView(rt, LayoutHelper.createLinear(-1, -2));
            card.addView(retryBox, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
        }

        // Option cards
        final String[] letters = {"A", "B", "C", "D"};
        for (int i = 0; i < q.options.length; i++) {
            final int optIdx = i;
            final boolean triedWrong = quizSession.isOptionTriedWrong(qIdx, i);
            final boolean isCorr = (i == q.correctIndex);

            final LinearLayout optRow = new LinearLayout(ctx);
            optRow.setOrientation(LinearLayout.HORIZONTAL);
            optRow.setGravity(Gravity.CENTER_VERTICAL);
            optRow.setPadding(dp(14), dp(13), dp(14), dp(13));

            final GradientDrawable obg = new GradientDrawable();
            obg.setCornerRadius(dp(15));
            String trailingMark = "";

            if (resolved) {
                if (isCorr) {
                    obg.setColor(pal.accentPineSoftBg);
                    obg.setStroke(Math.max(1, dp(1.4f)), pal.accentPine);
                    trailingMark = "✓";
                } else if (triedWrong || quizSession.getFinalChosenIndex(qIdx) == i) {
                    obg.setColor(pal.accentCoralSoftBg);
                    obg.setStroke(Math.max(1, dp(1.1f)), pal.accentCoral);
                    trailingMark = "✕";
                } else {
                    obg.setColor(pal.boxBg);
                    obg.setStroke(Math.max(1, dp(0.7f)), pal.boxStroke);
                    optRow.setAlpha(0.58f);
                }
            } else if (triedWrong) {
                obg.setColor(pal.accentCoralSoftBg);
                obg.setStroke(Math.max(1, dp(1.0f)), pal.accentCoral);
                optRow.setAlpha(0.68f);
                trailingMark = "✕";
            } else {
                obg.setColor(pal.boxBg);
                obg.setStroke(Math.max(1, dp(0.9f)), pal.cardStroke);
            }
            optRow.setBackground(obg);

            final TextView badge = label(ctx, 12.5f, IosFonts.bold(), pal.accentGold);
            badge.setText(letters[i % letters.length]);
            badge.setGravity(Gravity.CENTER);
            final GradientDrawable bbg = new GradientDrawable();
            bbg.setCornerRadius(dp(12));
            bbg.setColor(pal.accentGoldSoftBg);
            badge.setBackground(bbg);
            optRow.addView(badge, LayoutHelper.createLinear(26, 26, 0, 0, 12, 0));

            final TextView optTxt = label(ctx, 15f, IosFonts.semibold(), pal.textPrimary);
            optTxt.setText(Emoji.replaceEmoji(q.options[i], optTxt.getPaint().getFontMetricsInt(), false));
            optRow.addView(optTxt, LayoutHelper.createLinear(0, -2, 1f));

            if (!trailingMark.isEmpty()) {
                final TextView mk = label(ctx, 15f, IosFonts.bold(), isCorr ? pal.accentPine : pal.accentCoral);
                mk.setText(trailingMark);
                optRow.addView(mk, LayoutHelper.createLinear(-2, -2, 8, 0, 0, 0));
            }

            if (!resolved && !triedWrong) {
                optRow.setOnClickListener(v -> {
                    final IosgramWrappedEngine.AttemptOutcome res = quizSession.submitAnswer(optIdx);
                    v.performHapticFeedback(
                        (res == IosgramWrappedEngine.AttemptOutcome.CORRECT_FIRST_TRY || res == IosgramWrappedEngine.AttemptOutcome.CORRECT_SECOND_TRY)
                            ? HapticFeedbackConstants.LONG_PRESS
                            : HapticFeedbackConstants.KEYBOARD_TAP);
                    renderStoryStep(false);
                });
            }
            card.addView(optRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        }

        // Post-answer explanation + explicit data source + Next Question CTA
        if (resolved) {
            final LinearLayout expBox = makeInnerBox(ctx);
            final GradientDrawable ebg = new GradientDrawable();
            ebg.setCornerRadius(dp(15));
            final boolean gotIt = (outcome == IosgramWrappedEngine.AttemptOutcome.CORRECT_FIRST_TRY
                || outcome == IosgramWrappedEngine.AttemptOutcome.CORRECT_SECOND_TRY);
            ebg.setColor(gotIt ? pal.accentPineSoftBg : pal.accentGoldSoftBg);
            ebg.setStroke(Math.max(1, dp(1f)), gotIt ? pal.accentPine : pal.accentGold);
            expBox.setBackground(ebg);

            final String verdictHead;
            if (outcome == IosgramWrappedEngine.AttemptOutcome.CORRECT_FIRST_TRY) {
                verdictHead = t("🎯 В яблочко с первой попытки!", "🎯 Nailed it on the first try!");
            } else if (outcome == IosgramWrappedEngine.AttemptOutcome.CORRECT_SECOND_TRY) {
                verdictHead = t("✨ Верно со второй попытки!", "✨ Got it on the second try!");
            } else {
                verdictHead = t("💡 Правильный ответ: ", "💡 True answer: ") + q.canonicalAnswer;
            }
            final TextView head = label(ctx, 14.5f, IosFonts.bold(), pal.textPrimary);
            head.setText(Emoji.replaceEmoji(verdictHead, head.getPaint().getFontMetricsInt(), false));
            expBox.addView(head, LayoutHelper.createLinear(-1, -2));

            final TextView body = label(ctx, 13.5f, IosFonts.regular(), pal.textSecondary);
            body.setLineSpacing(dp(2f), 1f);
            body.setText(Emoji.replaceEmoji(q.explanation, body.getPaint().getFontMetricsInt(), false));
            expBox.addView(body, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 4));

            final TextView src = label(ctx, 11.5f, IosFonts.medium(), pal.textMuted);
            src.setText(q.sourceLabel);
            expBox.addView(src, LayoutHelper.createLinear(-1, -2));
            card.addView(expBox, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 10));

            final boolean isLastQ = (qIdx + 1 >= totalQ);
            card.addView(makeActionButton(ctx,
                isLastQ ? t("Посмотреть результат викторины →", "See Quiz Results →")
                        : t("Следующий вопрос →", "Next Question →"),
                true, () -> {
                    quizSession.advanceToNext();
                    renderStoryStep(true);
                }), LayoutHelper.createLinear(-1, 46, 0, 0, 0, 6));
        }

        // Secondary quiz utility row: Previous question | Restart quiz | Skip quiz
        final LinearLayout utilRow = new LinearLayout(ctx);
        utilRow.setOrientation(LinearLayout.HORIZONTAL);
        utilRow.setGravity(Gravity.CENTER);
        if (qIdx > 0) {
            utilRow.addView(makeMiniLinkBtn(ctx, t("‹ Предыдущий вопрос", "‹ Prev Question"), () -> {
                quizSession.goBackQuestion();
                renderStoryStep(false);
            }), LayoutHelper.createLinear(-2, -2, 0, 0, 12, 0));
        }
        utilRow.addView(makeMiniLinkBtn(ctx, t("Начать квиз заново ↻", "Restart Quiz ↻"), () -> {
            quizSession.rebuild(System.currentTimeMillis());
            renderStoryStep(true);
        }), LayoutHelper.createLinear(-2, -2, 0, 0, 12, 0));
        utilRow.addView(makeMiniLinkBtn(ctx, t("Пропустить", "Skip"), () -> {
            quizSession.skip();
            goNextStep();
        }), LayoutHelper.createLinear(-2, -2));
        card.addView(utilRow, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));
    }

    private void buildQuizCompletedSummary(Context ctx, LinearLayout card, boolean ru) {
        addKickerBadge(ctx, card, "🏆 " + t("ФИНАЛ ВИКТОРИНЫ", "QUIZ COMPLETE"), pal.accentGold, pal.accentGoldSoftBg);

        if (quizSession.isSkipped()) {
            addHeroTitle(ctx, card, t("Викторина пропущена — секреты открыты!", "Quiz Skipped — Secrets Unlocked!"));
            addSubtitle(ctx, card, t("Все рекорды #1 теперь доступны на обзорных экранах и на финальной открытке. Хочешь проверить интуицию — запусти квиз в любой момент!",
                "All #1 records are now unlocked across overview steps and your final postcard. Ready to test your intuition anytime!"));
        } else {
            final int solved = quizSession.getTotalSolvedCount();
            final int total = quizSession.size();
            final int pct = quizSession.getSolvedPercent();

            addHeroTitle(ctx, card, solved + " " + t("из", "of") + " " + total + "  •  " + pct + "%");
            addSubtitle(ctx, card, quizSession.rankTitle(ru));

            addKpiRow(ctx, card,
                String.valueOf(quizSession.getFirstTryCorrectCount()), t("с 1-й попытки", "solved on 1st try"),
                String.valueOf(quizSession.getSecondTryCorrectCount()), t("со 2-й попытки", "solved on 2nd try"));

            final LinearLayout unlockBox = makeInnerBox(ctx);
            final TextView ut = label(ctx, 13.2f, IosFonts.medium(), pal.accentPine);
            ut.setText(t("🔓 Все засекреченные рекорды #1 разблокированы и добавлены на твою финальную новогоднюю открытку!",
                "🔓 All secret #1 records are now unlocked and added to your final holiday postcard!"));
            unlockBox.addView(ut, LayoutHelper.createLinear(-1, -2));
            card.addView(unlockBox, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 12));
        }

        card.addView(makeActionButton(ctx, t("К прогнозам на новый год →", "See Next-Year Forecasts →"), true, this::goNextStep),
            LayoutHelper.createLinear(-1, 46, 0, 0, 0, 8));
        card.addView(makeActionButton(ctx, t("Пройти викторину заново ↻", "Play Quiz Again ↻"), false, () -> {
            quizSession.rebuild(System.currentTimeMillis());
            renderStoryStep(true);
        }), LayoutHelper.createLinear(-1, 44));
    }

    // ===========================================================================================
    // STEP 6 — Dual-Layer Forecasts for Next Year (Data-Grounded vs Playful!)
    // ===========================================================================================

    private void buildStep6Forecasts(Context ctx, LinearLayout card) {
        final int nextYear = forecastBundle != null ? forecastBundle.nextYear : (IosgramWrappedStore.currentYear() + 1);
        addKickerBadge(ctx, card, "🔮 " + t("ВЗГЛЯД В " + nextYear, "LOOKING AHEAD TO " + nextYear), pal.accentGold, pal.accentGoldSoftBg);
        addHeroTitle(ctx, card, t("Что ждёт твой " + nextYear + " год", "What " + nextYear + " Holds for You"));
        addSubtitle(ctx, card, t("Мы честно разделили аналитические выводы из твоих трендов и тёплые новогодние предсказания для настроения.",
            "We clearly separate data-backed analytical projections from playful New Year fortune cards."));

        // Section 1: Grounded analytical projections
        if (forecastBundle != null && !forecastBundle.grounded.isEmpty()) {
            addSectionHeader(ctx, card, "📊 " + t("Аналитический прогноз на основе данных", "Data-Backed Projections"));
            for (IosgramWrappedEngine.GroundedForecast gf : forecastBundle.grounded) {
                final LinearLayout box = makeInnerBox(ctx);
                final TextView head = label(ctx, 15f, IosFonts.bold(), pal.textPrimary);
                head.setText(gf.icon + "  " + gf.title);
                box.addView(head, LayoutHelper.createLinear(-1, -2));

                final TextView pred = label(ctx, 13.8f, IosFonts.medium(), pal.textSecondary);
                pred.setLineSpacing(dp(2f), 1f);
                pred.setText(gf.prediction);
                box.addView(pred, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 6));

                final TextView why = label(ctx, 11.8f, IosFonts.regular(), pal.accentPine);
                why.setLineSpacing(dp(1.5f), 1f);
                why.setText(gf.rationale);
                box.addView(why, LayoutHelper.createLinear(-1, -2));
                card.addView(box, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
            }
        }

        // Section 2: Clearly marked Playful New Year Fortune Deck
        if (forecastBundle != null && !forecastBundle.playful.isEmpty()) {
            addSectionHeader(ctx, card, "🎄 " + t("Новогодняя открытка-предсказание (игровой формат)", "Playful New Year Fortune"));
            final int idx = Math.floorMod(playfulCardCursor, forecastBundle.playful.size());
            final IosgramWrappedEngine.PlayfulFortune pf = forecastBundle.playful.get(idx);

            final LinearLayout funBox = makeInnerBox(ctx);
            final GradientDrawable fbg = new GradientDrawable();
            fbg.setCornerRadius(dp(16));
            fbg.setColor(pal.accentGoldSoftBg);
            fbg.setStroke(Math.max(1, dp(1f)), pal.accentGold);
            funBox.setBackground(fbg);

            final TextView badge = label(ctx, 11f, IosFonts.bold(), pal.accentGold);
            badge.setText(pf.badge.toUpperCase(Locale.ROOT) + "  •  " + (idx + 1) + "/" + forecastBundle.playful.size());
            funBox.addView(badge, LayoutHelper.createLinear(-1, -2));

            final TextView title = label(ctx, 16.5f, IosFonts.bold(), pal.textPrimary);
            title.setText(pf.title);
            funBox.addView(title, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 4));

            final TextView body = label(ctx, 14f, IosFonts.regular(), pal.textSecondary);
            body.setLineSpacing(dp(2.5f), 1f);
            body.setText(Emoji.replaceEmoji(pf.text, body.getPaint().getFontMetricsInt(), false));
            funBox.addView(body, LayoutHelper.createLinear(-1, -2));
            card.addView(funBox, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 8));

            card.addView(makeActionButton(ctx, t("Вытянуть другое предсказание ✨", "Draw Another Holiday Fortune ✨"), false, () -> {
                playfulCardCursor++;
                renderStoryStep(false);
            }), LayoutHelper.createLinear(-1, 42));
        }
    }

    // ===========================================================================================
    // STEP 7 — Final Shareable New Year Postcard (PNG Share + Gallery Save + Copy Text!)
    // ===========================================================================================

    private void buildStep7FinalHolidayCard(Context ctx, LinearLayout card) {
        final boolean ru = IosgramConfig.isRussian();
        final String yrStr = targetYear > 0 ? String.valueOf(targetYear) : t("Все годы", "All Time");

        addKickerBadge(ctx, card, "🎁 " + t("ФИНАЛЬНАЯ ОТКРЫТКА • ", "HOLIDAY POSTCARD • ") + yrStr, pal.accentGold, pal.accentGoldSoftBg);
        addHeroTitle(ctx, card, t("С наступающим Новым годом! ✨", "Happy New Year! ✨"));
        addSubtitle(ctx, card, computeArchetype(stats)[0] + " • " + dateRangeLabel(targetYear));

        // Unified Postcard Summary Box
        final LinearLayout postBox = makeInnerBox(ctx);
        final GradientDrawable pbg = new GradientDrawable();
        pbg.setCornerRadius(dp(18));
        pbg.setColor(pal.boxBg);
        pbg.setStroke(Math.max(1, dp(1.1f)), pal.accentGold);
        postBox.setBackground(pbg);

        addSimpleKeyValue(ctx, postBox, t("Сообщений и слов", "Messages & words"),
            fmt(stats.sentMessages) + " / " + fmt(stats.wordsWritten));
        addSimpleKeyValue(ctx, postBox, t("Активных дней и серия", "Active days & streak"),
            fmt(stats.activeDays) + " • " + IosgramWrappedEngine.formatDays(stats.longestStreak, ru));
        if (stats.sentMessages > 0) {
            addSimpleKeyValue(ctx, postBox, t("Любимый час суток", "Signature hour"),
                IosgramWrappedEngine.hourSlot(stats.peakHour));
        }
        if (!stats.topPeople.isEmpty()) {
            addSimpleKeyValue(ctx, postBox, t("Главный человек года", "Top person"),
                stats.topPeople.get(0).name);
        }
        if (!stats.compatibility.isEmpty()) {
            final IosgramWrappedStore.CompatInfo ci = stats.compatibility.get(0);
            addSimpleKeyValue(ctx, postBox, t("На одной волне", "Best match"),
                ci.peer.name + " (" + ci.score + "%)");
        }
        if (stats.interestEvolution != null && stats.interestEvolution.hasMeaningfulTopics()) {
            final IosgramWrappedTopics.TopicSummary topT = stats.interestEvolution.topTopics.get(0);
            addSimpleKeyValue(ctx, postBox, t("Главная тема года", "Top interest"),
                topT.def.icon + " " + topT.def.title(ru));
        }
        if (stats.musicSummary != null && stats.musicSummary.hasAnyMusic() && !stats.musicSummary.topTracks.isEmpty()) {
            addSimpleKeyValue(ctx, postBox, t("Саундтрек #1", "Top track"),
                stats.musicSummary.topTracks.get(0).displayLine());
        }
        if (quizSession != null && quizSession.size() > 0 && !quizSession.isSkipped()) {
            addSimpleKeyValue(ctx, postBox, t("Результат викторины", "Quiz score"),
                quizSession.getTotalSolvedCount() + "/" + quizSession.size() + " (" + quizSession.getSolvedPercent() + "%)");
        }
        card.addView(postBox, LayoutHelper.createLinear(-1, -2, 0, 6, 0, 12));

        // Export & Replay Action Buttons
        card.addView(makeActionButton(ctx, t("Поделиться новогодней открыткой", "Share Holiday Postcard"), true,
            () -> exportHolidayPostcard(true)), LayoutHelper.createLinear(-1, 46, 0, 0, 0, 8));

        final LinearLayout secRow = new LinearLayout(ctx);
        secRow.setOrientation(LinearLayout.HORIZONTAL);
        secRow.addView(makeActionButton(ctx, t("Сохранить PNG", "Save PNG"), false,
            () -> exportHolidayPostcard(false)), LayoutHelper.createLinear(0, 44, 1f, 0, 0, 5, 0));
        secRow.addView(makeActionButton(ctx, t("Скопировать текст", "Copy Text"), false,
            this::copyTextRecap), LayoutHelper.createLinear(0, 44, 1f, 5, 0, 0, 0));
        card.addView(secRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
    }

    // ---- High-Res 1080×1920 PNG Holiday Postcard Renderer & Share -----------------------------

    private void exportHolidayPostcard(boolean shareViaSheet) {
        if (stats == null) return;
        try {
            final boolean ru = IosgramConfig.isRussian();
            final int w = 1080, h = 1920;
            final Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(bmp);
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            // Background gradient matching active Light/Dark holiday theme
            p.setShader(new LinearGradient(0, 0, w, h,
                darkTheme ? new int[]{0xFF0A131B, 0xFF132630, 0xFF0A1219}
                          : new int[]{0xFFF7F9FC, 0xFFEDF3F8, 0xFFF9F5EC},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);

            // Card frame
            final RectF frame = new RectF(68, 86, w - 68, h - 86);
            p.setColor(darkTheme ? 0xD915232E : 0xF2FFFFFF);
            c.drawRoundRect(frame, 58, 58, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(pal.accentGold);
            c.drawRoundRect(frame, 58, 58, p);
            p.setStyle(Paint.Style.FILL);

            // Header kicker & Year
            final String yr = targetYear > 0 ? String.valueOf(targetYear) : t("ВСЁ ВРЕМЯ", "ALL TIME");
            p.setColor(pal.accentGold);
            p.setTypeface(IosFonts.bold());
            p.setTextSize(34);
            c.drawText("🎄 IOSGRAM • " + t("ИТОГИ ГОДА", "YEAR IN REVIEW"), 128, 188, p);

            p.setColor(pal.textPrimary);
            p.setTypeface(IosFonts.bold());
            p.setTextSize(124);
            c.drawText(yr, 128, 326, p);

            p.setColor(pal.accentPine);
            p.setTypeface(IosFonts.semibold());
            p.setTextSize(44);
            c.drawText(ellipsizePlain(computeArchetype(stats)[0], 34), 128, 404, p);

            final List<String[]> rows = new ArrayList<>();
            rows.add(new String[]{t("Отправлено сообщений", "Messages sent"), fmt(stats.sentMessages)});
            rows.add(new String[]{t("Написано слов", "Words written"), fmt(stats.wordsWritten)});
            rows.add(new String[]{t("Активных дней / серия", "Active days / streak"),
                fmt(stats.activeDays) + " / " + IosgramWrappedEngine.formatDays(stats.longestStreak, ru)});
            rows.add(new String[]{t("Пиковый час суток", "Peak hour"), IosgramWrappedEngine.hourSlot(stats.peakHour)});
            if (!stats.topPeople.isEmpty()) {
                rows.add(new String[]{t("Главный собеседник", "Top person"), ellipsizePlain(stats.topPeople.get(0).name, 22)});
            }
            if (!stats.compatibility.isEmpty()) {
                final IosgramWrappedStore.CompatInfo ci = stats.compatibility.get(0);
                rows.add(new String[]{t("Индекс взаимности", "Best wavelength"), ellipsizePlain(ci.peer.name, 18) + " • " + ci.score + "%"});
            }
            if (stats.interestEvolution != null && stats.interestEvolution.hasMeaningfulTopics()) {
                final IosgramWrappedTopics.TopicSummary topT = stats.interestEvolution.topTopics.get(0);
                rows.add(new String[]{t("Главная тема года", "Top interest"), ellipsizePlain(topT.def.icon + " " + topT.def.title(ru), 24)});
            }
            if (stats.musicSummary != null && stats.musicSummary.hasAnyMusic() && !stats.musicSummary.topTracks.isEmpty()) {
                rows.add(new String[]{t("Главный трек", "Top track"), ellipsizePlain(stats.musicSummary.topTracks.get(0).displayLine(), 24)});
            }
            if (quizSession != null && quizSession.size() > 0 && !quizSession.isSkipped()) {
                rows.add(new String[]{t("Новогодняя викторина", "Holiday quiz"),
                    quizSession.getTotalSolvedCount() + "/" + quizSession.size() + " (" + quizSession.getSolvedPercent() + "%)"});
            }

            final Paint sep = new Paint(Paint.ANTI_ALIAS_FLAG);
            sep.setColor(pal.divider);
            sep.setStrokeWidth(2f);

            int y = 520;
            for (String[] r : rows) {
                p.setColor(pal.textSecondary);
                p.setTypeface(IosFonts.medium());
                p.setTextSize(35);
                c.drawText(r[0], 128, y, p);

                p.setColor(pal.textPrimary);
                p.setTypeface(IosFonts.bold());
                p.setTextSize(38);
                final float vw = p.measureText(r[1]);
                c.drawText(r[1], Math.max(520, w - 128 - vw), y, p);
                c.drawLine(128, y + 32, w - 128, y + 32, sep);
                y += 108;
            }

            p.setColor(pal.accentGold);
            p.setTypeface(IosFonts.semibold());
            p.setTextSize(34);
            c.drawText(t("✨ Тёплых диалогов и ярких открытий в новом году!", "✨ Warm conversations & bright discoveries ahead!"), 128, h - 208, p);

            p.setColor(pal.textMuted);
            p.setTypeface(IosFonts.medium());
            p.setTextSize(28);
            c.drawText("iOSgram • " + dateRangeLabel(targetYear), 128, h - 150, p);

            final File outFile = new File(AndroidUtilities.getCacheDir(), "iosgram_wrapped_" + yr + "_" + System.currentTimeMillis() + ".png");
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 96, fos);
            }
            bmp.recycle();

            if (shareViaSheet) {
                final Uri uri = FileProvider.getUriForFile(
                    ApplicationLoader.applicationContext,
                    ApplicationLoader.getApplicationId() + ".provider",
                    outFile);
                final Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("image/png");
                share.putExtra(Intent.EXTRA_STREAM, uri);
                share.putExtra(Intent.EXTRA_TEXT, buildPlainShareText());
                share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                final Intent chooser = Intent.createChooser(share, t("Поделиться итогами года", "Share Year in Review"));
                if (!(getContext() instanceof Activity)) {
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                }
                getContext().startActivity(chooser);
            } else {
                MediaController.saveFile(outFile.getAbsolutePath(), getContext(), 0, null, "image/png", uri ->
                    AndroidUtilities.runOnUIThread(() ->
                        Toast.makeText(getContext(), t("Открытка сохранена в галерею", "Postcard saved to gallery"), Toast.LENGTH_SHORT).show()));
            }
        } catch (Throwable e) {
            FileLog.e(e);
            Toast.makeText(getContext(), t("Не удалось подготовить открытку", "Failed to export postcard"), Toast.LENGTH_SHORT).show();
        }
    }

    private String buildPlainShareText() {
        final boolean ru = IosgramConfig.isRussian();
        final String yr = targetYear > 0 ? String.valueOf(targetYear) : t("Всё время", "All time");
        final StringBuilder sb = new StringBuilder();
        sb.append("🎄 iOSgram — ").append(t("Итоги ", "Wrapped ")).append(yr).append('\n');
        sb.append(computeArchetype(stats)[0]).append('\n');
        sb.append("• ").append(t("Сообщений: ", "Messages: ")).append(fmt(stats.sentMessages))
            .append(" (").append(fmt(stats.wordsWritten)).append(t(" слов)\n", " words)\n"));
        sb.append("• ").append(t("Активных дней: ", "Active days: ")).append(fmt(stats.activeDays))
            .append(", ").append(t("серия: ", "streak: ")).append(IosgramWrappedEngine.formatDays(stats.longestStreak, ru)).append('\n');
        if (!stats.topPeople.isEmpty()) {
            sb.append("• ").append(t("Главный собеседник: ", "Top person: ")).append(stats.topPeople.get(0).name).append('\n');
        }
        if (stats.interestEvolution != null && stats.interestEvolution.hasMeaningfulTopics()) {
            final IosgramWrappedTopics.TopicSummary topT = stats.interestEvolution.topTopics.get(0);
            sb.append("• ").append(t("Главная тема: ", "Top topic: ")).append(topT.def.icon).append(' ').append(topT.def.title(ru)).append('\n');
        }
        if (stats.musicSummary != null && stats.musicSummary.hasAnyMusic() && !stats.musicSummary.topTracks.isEmpty()) {
            sb.append("• ").append(t("Саундтрек: ", "Top track: ")).append(stats.musicSummary.topTracks.get(0).displayLine()).append('\n');
        }
        if (quizSession != null && quizSession.size() > 0 && !quizSession.isSkipped()) {
            sb.append("• ").append(t("Викторина: ", "Quiz: "))
                .append(quizSession.getTotalSolvedCount()).append('/').append(quizSession.size())
                .append(" (").append(quizSession.getSolvedPercent()).append("%)\n");
        }
        return sb.toString().trim();
    }

    private void copyTextRecap() {
        AndroidUtilities.addToClipboard(buildPlainShareText());
        Toast.makeText(getContext(), t("Итоги скопированы в буфер обмена", "Recap copied to clipboard"), Toast.LENGTH_SHORT).show();
    }

    // ---- Neutral Quick Summary Sheet ----------------------------------------------------------

    private void renderSummarySheet() {
        final Context ctx = getContext();
        final boolean ru = IosgramConfig.isRussian();
        summaryContainer.setBackgroundColor(pal.rootBg);

        final LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(14), dp(16), dp(28));

        final LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        final TextView back = makeHeaderPill(ctx, t("‹ К историям", "‹ Stories"), () -> setSummaryMode(false));
        bar.addView(back, LayoutHelper.createLinear(-2, 32));
        final TextView title = label(ctx, 17f, IosFonts.bold(), pal.textPrimary);
        title.setText(t("Сводка за год", "Year Summary"));
        title.setGravity(Gravity.CENTER);
        bar.addView(title, LayoutHelper.createLinear(0, -2, 1f));
        final TextView close = makeHeaderPill(ctx, "✕", this::dismiss);
        bar.addView(close, LayoutHelper.createLinear(-2, 32));
        list.addView(bar, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

        addYearSelectorStrip(ctx, list);

        final LinearLayout box = makeMainCard(ctx);
        addSimpleKeyValue(ctx, box, t("Отправлено сообщений", "Messages sent"), fmt(stats.sentMessages));
        addSimpleKeyValue(ctx, box, t("Написано слов", "Words written"), fmt(stats.wordsWritten));
        addSimpleKeyValue(ctx, box, t("Активных дней", "Active days"), fmt(stats.activeDays));
        addSimpleKeyValue(ctx, box, t("Лучшая серия", "Longest streak"),
            isReserved(IosgramWrappedEngine.FactKey.LONGEST_STREAK) ? t("🔒 В викторине", "🔒 In Quiz") : IosgramWrappedEngine.formatDays(stats.longestStreak, ru));
        addSimpleKeyValue(ctx, box, t("Пиковый час", "Peak hour"),
            isReserved(IosgramWrappedEngine.FactKey.PEAK_HOUR) ? t("🔒 В викторине", "🔒 In Quiz") : IosgramWrappedEngine.hourSlot(stats.peakHour));
        if (!stats.topPeople.isEmpty()) {
            addSimpleKeyValue(ctx, box, t("Собеседник #1", "Top person #1"),
                isReserved(IosgramWrappedEngine.FactKey.TOP_PERSON_1) ? t("🔒 В викторине", "🔒 In Quiz") : stats.topPeople.get(0).name);
        }
        if (stats.interestEvolution != null && stats.interestEvolution.hasMeaningfulTopics()) {
            final IosgramWrappedTopics.TopicSummary topT = stats.interestEvolution.topTopics.get(0);
            addSimpleKeyValue(ctx, box, t("Главная тема", "Top topic"), topT.def.icon + " " + topT.def.title(ru));
        }
        if (stats.musicSummary != null && stats.musicSummary.hasAnyMusic() && !stats.musicSummary.topTracks.isEmpty()) {
            addSimpleKeyValue(ctx, box, t("Музыка #1", "Top track"),
                isReserved(IosgramWrappedEngine.FactKey.TOP_MUSIC_ITEM) ? t("🔒 В викторине", "🔒 In Quiz") : stats.musicSummary.topTracks.get(0).displayLine());
        }
        list.addView(box, LayoutHelper.createLinear(-1, -2, 0, 8, 0, 14));

        list.addView(makeActionButton(ctx, t("Перейти к викторине →", "Jump to Quiz →"), true, () -> {
            setSummaryMode(false);
            jumpToStep(5);
        }), LayoutHelper.createLinear(-1, 46));

        summaryScroll.removeAllViews();
        summaryScroll.addView(list);
    }

    // ---- Shared Editorial UI Components -------------------------------------------------------

    private boolean isReserved(IosgramWrappedEngine.FactKey key) {
        return quizSession != null && quizSession.isFactReservedOnOverview(key);
    }

    private LinearLayout makeMainCard(Context ctx) {
        final LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(dp(18), dp(18), dp(18), dp(18));
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(24));
        bg.setColor(pal.cardBg);
        bg.setStroke(Math.max(1, dp(0.9f)), pal.cardStroke);
        ll.setBackground(bg);
        return ll;
    }

    private LinearLayout makeInnerBox(Context ctx) {
        final LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(dp(13), dp(11), dp(13), dp(11));
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(pal.boxBg);
        bg.setStroke(Math.max(1, dp(0.75f)), pal.boxStroke);
        ll.setBackground(bg);
        return ll;
    }

    private void addYearSelectorStrip(Context ctx, LinearLayout parent) {
        if (availableYears == null || availableYears.isEmpty()) return;
        final HorizontalScrollView hs = new HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int y : availableYears) {
            final boolean sel = (y == targetYear);
            final TextView chip = label(ctx, 12.5f, sel ? IosFonts.bold() : IosFonts.medium(),
                sel ? pal.accentGold : pal.textSecondary);
            chip.setText(y > 0 ? String.valueOf(y) : t("Всё время", "All time"));
            chip.setPadding(dp(13), dp(6), dp(13), dp(6));
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(15));
            bg.setColor(sel ? pal.pillActiveBg : pal.pillBg);
            bg.setStroke(Math.max(1, dp(0.8f)), sel ? pal.accentGold : pal.boxStroke);
            chip.setBackground(bg);
            chip.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                selectYear(y);
            });
            row.addView(chip, LayoutHelper.createLinear(-2, -2, 0, 0, 7, 0));
        }
        hs.addView(row);
        parent.addView(hs, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
    }

    private void addKickerBadge(Context ctx, LinearLayout parent, String text, int fg, int bgCol) {
        final TextView tv = label(ctx, 11f, IosFonts.bold(), fg);
        tv.setText(text);
        tv.setPadding(dp(10), dp(4), dp(10), dp(4));
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        bg.setColor(bgCol);
        tv.setBackground(bg);
        parent.addView(tv, LayoutHelper.createLinear(-2, -2, Gravity.LEFT, 0, 0, 0, 8));
    }

    private void addHeroTitle(Context ctx, LinearLayout parent, String text) {
        final TextView tv = label(ctx, 23f, IosFonts.bold(), pal.textPrimary);
        tv.setLineSpacing(dp(2f), 1f);
        tv.setText(Emoji.replaceEmoji(text, tv.getPaint().getFontMetricsInt(), false));
        parent.addView(tv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));
    }

    private void addSubtitle(Context ctx, LinearLayout parent, String text) {
        final TextView tv = label(ctx, 13.5f, IosFonts.regular(), pal.textSecondary);
        tv.setLineSpacing(dp(2f), 1f);
        tv.setText(Emoji.replaceEmoji(text, tv.getPaint().getFontMetricsInt(), false));
        parent.addView(tv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
    }

    private void addSectionHeader(Context ctx, LinearLayout parent, String text) {
        final TextView tv = label(ctx, 13f, IosFonts.bold(), pal.textSecondary);
        tv.setText(text);
        parent.addView(tv, LayoutHelper.createLinear(-1, -2, 0, 6, 0, 4));
    }

    private void addKpiRow(Context ctx, LinearLayout parent, String v1, String l1, String v2, String l2) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(makeKpiTile(ctx, v1, l1), LayoutHelper.createLinear(0, -2, 1f, 0, 0, 5, 0));
        row.addView(makeKpiTile(ctx, v2, l2), LayoutHelper.createLinear(0, -2, 1f, 5, 0, 0, 0));
        parent.addView(row, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
    }

    private LinearLayout makeKpiTile(Context ctx, String val, String lbl) {
        final LinearLayout box = makeInnerBox(ctx);
        final TextView v = label(ctx, 19.5f, IosFonts.bold(), pal.textPrimary);
        v.setText(val);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(v, LayoutHelper.createLinear(-1, -2));
        final TextView l = label(ctx, 11.8f, IosFonts.medium(), pal.textMuted);
        l.setText(lbl);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(l, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
        return box;
    }

    private void addShareBar(Context ctx, LinearLayout parent, String title, int val, int total, int barColor) {
        final int pct = Math.round(val * 100f / Math.max(1, total));
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));

        final LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        final TextView lt = label(ctx, 13f, IosFonts.medium(), pal.textPrimary);
        lt.setText(title);
        top.addView(lt, LayoutHelper.createLinear(0, -2, 1f));
        final TextView rt = label(ctx, 12.5f, IosFonts.semibold(), pal.textSecondary);
        rt.setText(pct + "%");
        top.addView(rt, LayoutHelper.createLinear(-2, -2));
        row.addView(top, LayoutHelper.createLinear(-1, -2));

        final LinearLayout track = new LinearLayout(ctx);
        track.setOrientation(LinearLayout.HORIZONTAL);
        final GradientDrawable tb = new GradientDrawable();
        tb.setCornerRadius(dp(3));
        tb.setColor(pal.barTrack);
        track.setBackground(tb);
        final float frac = Math.max(0.03f, Math.min(1f, pct / 100f));
        final View fill = new View(ctx);
        final GradientDrawable fb = new GradientDrawable();
        fb.setCornerRadius(dp(3));
        fb.setColor(barColor);
        fill.setBackground(fb);
        track.addView(fill, new LinearLayout.LayoutParams(0, dp(6), frac));
        if (frac < 1f) track.addView(new View(ctx), new LinearLayout.LayoutParams(0, dp(6), 1f - frac));
        row.addView(track, LayoutHelper.createLinear(-1, 6, 0, 4, 0, 0));
        parent.addView(row, LayoutHelper.createLinear(-1, -2));
    }

    private void addSecretVaultRow(Context ctx, LinearLayout parent, String labelText) {
        final LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(10), dp(8), dp(10), dp(8));
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(pal.accentGoldSoftBg);
        bg.setStroke(Math.max(1, dp(0.75f)), pal.accentGold);
        r.setBackground(bg);

        final TextView tv = label(ctx, 12.5f, IosFonts.semibold(), pal.accentGold);
        tv.setText("🔒 " + labelText);
        r.addView(tv, LayoutHelper.createLinear(0, -2, 1f));
        r.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            jumpToStep(5);
        });
        parent.addView(r, LayoutHelper.createLinear(-1, -2, 0, 5, 0, 3));
    }

    private void addUnlockedFactRow(Context ctx, LinearLayout parent, String k, String v) {
        addSimpleKeyValue(ctx, parent, "🔓 " + k, v);
    }

    private void addSimpleKeyValue(Context ctx, LinearLayout parent, String k, String v) {
        final LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(6), 0, dp(6));

        final TextView kt = label(ctx, 13.5f, IosFonts.medium(), pal.textSecondary);
        kt.setText(Emoji.replaceEmoji(k, kt.getPaint().getFontMetricsInt(), false));
        kt.setSingleLine(true);
        kt.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(kt, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));

        final TextView vt = label(ctx, 13.5f, IosFonts.bold(), pal.textPrimary);
        vt.setText(Emoji.replaceEmoji(v, vt.getPaint().getFontMetricsInt(), false));
        vt.setSingleLine(true);
        vt.setEllipsize(TextUtils.TruncateAt.END);
        vt.setMaxWidth(dp(185));
        r.addView(vt, LayoutHelper.createLinear(-2, -2));
        parent.addView(r, LayoutHelper.createLinear(-1, -2));
    }

    private void addTopicRow(Context ctx, LinearLayout parent, int rank, IosgramWrappedTopics.TopicSummary ts) {
        final boolean ru = IosgramConfig.isRussian();
        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, dp(6), 0, dp(6));

        final LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        final TextView nm = label(ctx, 14f, IosFonts.bold(), pal.textPrimary);
        nm.setText(rank + ". " + ts.def.icon + " " + ts.def.title(ru));
        top.addView(nm, LayoutHelper.createLinear(0, -2, 1f));
        final TextView pct = label(ctx, 13f, IosFonts.semibold(), pal.accentPine);
        pct.setText(ts.sharePercent + "% (" + fmt(ts.totalCount) + ")");
        top.addView(pct, LayoutHelper.createLinear(-2, -2));
        col.addView(top, LayoutHelper.createLinear(-1, -2));

        if (!ts.sampleWords.isEmpty()) {
            final StringBuilder sb = new StringBuilder(ru ? "по словам: " : "matched: ");
            for (int i = 0; i < ts.sampleWords.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(ts.sampleWords.get(i));
            }
            final TextView sw = label(ctx, 11.8f, IosFonts.regular(), pal.textMuted);
            sw.setText(sb.toString());
            sw.setSingleLine(true);
            sw.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(sw, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
        }
        parent.addView(col, LayoutHelper.createLinear(-1, -2));
    }

    private void addMusicTrackRow(Context ctx, LinearLayout parent, int rank, IosgramWrappedMusic.TrackRank tr, boolean ru) {
        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, dp(6), 0, dp(6));

        final TextView title = label(ctx, 14f, IosFonts.bold(), pal.textPrimary);
        title.setText(rank + ". " + tr.displayLine());
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(title, LayoutHelper.createLinear(-1, -2));

        final TextView sub = label(ctx, 12f, IosFonts.medium(), pal.accentPine);
        sub.setText(tr.metricSubtitle(ru));
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(sub, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
        parent.addView(col, LayoutHelper.createLinear(-1, -2));
    }

    private View makePeerRow(Context ctx, int rank, IosgramWrappedStore.PeerAgg p, int maxSent) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(5), 0, dp(5));

        final TextView rk = label(ctx, 12.5f, IosFonts.bold(), pal.textMuted);
        rk.setText(String.valueOf(rank));
        row.addView(rk, LayoutHelper.createLinear(20, -2));
        row.addView(makeAvatar(ctx, p.dialogId, p.name, 32), LayoutHelper.createLinear(32, 32, 0, 0, 10, 0));

        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        final TextView nm = label(ctx, 13.8f, IosFonts.semibold(), pal.textPrimary);
        nm.setText(p.name);
        nm.setSingleLine(true);
        nm.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(nm, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 6, 0));

        final TextView cnt = label(ctx, 12.5f, IosFonts.semibold(), pal.textSecondary);
        cnt.setText(fmt(p.sentCount));
        top.addView(cnt, LayoutHelper.createLinear(-2, -2));
        col.addView(top, LayoutHelper.createLinear(-1, -2));

        final LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        final float frac = Math.max(0.06f, Math.min(1f, (float) p.sentCount / Math.max(1, maxSent)));
        final View f = new View(ctx);
        final GradientDrawable fb = new GradientDrawable();
        fb.setCornerRadius(dp(2.5f));
        fb.setColor(pal.accentPine);
        f.setBackground(fb);
        bar.addView(f, new LinearLayout.LayoutParams(0, dp(4), frac));
        if (frac < 1f) bar.addView(new View(ctx), new LinearLayout.LayoutParams(0, dp(4), 1f - frac));
        col.addView(bar, LayoutHelper.createLinear(-1, 4, 0, 4, 0, 0));

        row.addView(col, LayoutHelper.createLinear(0, -2, 1f));
        return row;
    }

    private View makeMonthlyBars(Context ctx, int[] months12, boolean highlightPeak, int peakMonth) {
        final LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.BOTTOM);
        int max = 1;
        for (int v : months12) if (v > max) max = v;
        final String[] shortRu = {"я", "ф", "м", "а", "м", "и", "и", "а", "с", "о", "н", "д"};
        final String[] shortEn = {"J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"};
        final boolean ru = IosgramConfig.isRussian();

        for (int m = 0; m < 12; m++) {
            final LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            final int barH = Math.max(dp(5), Math.round((float) months12[m] / max * dp(64)));
            final View b = new View(ctx);
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(4));
            bg.setColor(highlightPeak && m == peakMonth ? pal.accentGold : pal.accentPine);
            b.setBackground(bg);
            col.addView(b, new LinearLayout.LayoutParams(dp(12), barH));

            final TextView lbl = label(ctx, 10f, IosFonts.medium(), pal.textMuted);
            lbl.setText(ru ? shortRu[m] : shortEn[m]);
            col.addView(lbl, LayoutHelper.createLinear(-2, -2, 0, 3, 0, 0));
            wrap.addView(col, new LinearLayout.LayoutParams(0, dp(84), 1f));
        }
        return wrap;
    }

    private View makeStickerTile(Context ctx, StickerStat ss) {
        final LinearLayout tile = new LinearLayout(ctx);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(6), dp(8), dp(6), dp(6));
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(pal.boxBg);
        tile.setBackground(bg);

        if (ss.document != null) {
            final BackupImageView iv = new BackupImageView(ctx);
            iv.setAspectFit(true);
            final TLRPC.PhotoSize thumb = FileLoaderThumb(ss.document);
            final SvgHelper.SvgDrawable svg = DocumentObject.getSvgThumb(
                ss.document.thumbs, Theme.key_windowBackgroundWhiteGrayIcon, 0.2f);
            if (svg != null) {
                iv.setImage(ImageLocation.getForDocument(ss.document), "56_56", svg, 0, " wrapped");
            } else if (thumb != null) {
                iv.setImage(ImageLocation.getForDocument(ss.document), "56_56",
                    ImageLocation.getForDocument(thumb, ss.document), "56_56", 0, ss.document);
            } else {
                iv.setImage(ImageLocation.getForDocument(ss.document), "56_56", (String) null, null, ss.document);
            }
            tile.addView(iv, LayoutHelper.createLinear(48, 48));
        } else {
            final TextView alt = label(ctx, 24f, IosFonts.regular(), pal.textPrimary);
            alt.setText(!TextUtils.isEmpty(ss.altEmoji) ? ss.altEmoji : "🎨");
            tile.addView(alt, LayoutHelper.createLinear(-2, 48));
        }
        final TextView cnt = label(ctx, 11f, IosFonts.semibold(), pal.textSecondary);
        cnt.setText("×" + fmt(ss.count));
        tile.addView(cnt, LayoutHelper.createLinear(-2, -2, 0, 3, 0, 0));
        return tile;
    }

    private static TLRPC.PhotoSize FileLoaderThumb(TLRPC.Document doc) {
        if (doc == null || doc.thumbs == null || doc.thumbs.isEmpty()) return null;
        return org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 90);
    }

    private View makeAvatar(Context ctx, long dialogId, String fallbackTitle, int sizeDp) {
        final BackupImageView iv = new BackupImageView(ctx);
        iv.setRoundRadius(dp(sizeDp / 2f));
        final AvatarDrawable ad = new AvatarDrawable();
        final MessagesController mc = MessagesController.getInstance(account);
        if (DialogObject.isUserDialog(dialogId)) {
            final TLRPC.User u = mc.getUser(dialogId);
            if (u != null) {
                ad.setInfo(account, u);
                iv.setForUserOrChat(u, ad);
                return iv;
            }
        } else {
            final TLRPC.Chat ch = mc.getChat(-dialogId);
            if (ch != null) {
                ad.setInfo(account, ch);
                iv.setForUserOrChat(ch, ad);
                return iv;
            }
        }
        ad.setInfo(dialogId, fallbackTitle, null);
        iv.setImageDrawable(ad);
        return iv;
    }

    private TextView makeActionButton(Context ctx, String text, boolean primary, Runnable onClick) {
        final TextView tv = label(ctx, 14.5f, IosFonts.semibold(), primary ? pal.primaryCtaText : pal.textPrimary);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(14), 0, dp(14), 0);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        if (primary) {
            bg.setColor(pal.primaryCtaBg);
        } else {
            bg.setColor(pal.boxBg);
            bg.setStroke(Math.max(1, dp(0.9f)), pal.cardStroke);
        }
        tv.setBackground(bg);
        tv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return tv;
    }

    private TextView makeMiniLinkBtn(Context ctx, String text, Runnable onClick) {
        final TextView tv = label(ctx, 12.2f, IosFonts.semibold(), pal.textMuted);
        tv.setText(text);
        tv.setPadding(dp(6), dp(6), dp(6), dp(6));
        tv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return tv;
    }

    // ---- Archetype & Formatting Helpers -------------------------------------------------------

    private static String[] computeArchetype(IosgramWrappedStore.PeriodStats st) {
        final int sent = Math.max(1, st.sentMessages);
        if (st.ownChannelsPosts >= 25 && st.ownChannelsPosts > sent / 3) {
            return new String[]{
                t("📢 Голос собственного эфира", "📢 Broadcast Creator"),
                t("Ты ведёшь свои каналы как настоящую авторскую редакцию.", "You shape your own channels like an editorial studio.")
            };
        }
        if ((st.voiceCount + st.roundCount) * 5 >= sent && (st.voiceCount + st.roundCount) >= 15) {
            return new String[]{
                t("🎙️ Живая интонация", "🎙️ Voice Storyteller"),
                t("Вместо сухих букв друзья слышали твой настоящий голос и эмоции.", "Friends heard your real voice and warmth instead of dry text.")
            };
        }
        if (st.nightMessages * 100 / sent >= 26) {
            return new String[]{
                t("🌙 Полуночный собеседник", "🌙 Midnight Confidant"),
                t("Самые откровенные мысли и длинные диалоги рождались у тебя после полуночи.", "Your deepest thoughts and best talks came alive after midnight.")
            };
        }
        if (st.charsWritten / sent >= 85 && st.wordsWritten >= 600) {
            return new String[]{
                t("✍️ Автор тёплых лонгридов", "✍️ Thoughtful Essayist"),
                t("Каждое твоё сообщение — развёрнутая мысль, которой хочется делиться.", "Every message you write carries depth, nuance, and care.")
            };
        }
        if (st.longestStreak >= 45 || st.activeDays >= 240) {
            return new String[]{
                t("🔥 Душа ежедневной связи", "🔥 Anchor of Connection"),
                t("На тебя всегда можно положиться: ты на связи с близкими почти каждый день года.", "Steady, warm, and present almost every single day of the year.")
            };
        }
        return new String[]{
            t("✨ Архитектор тёплых диалогов", "✨ Warm Conversationalist"),
            t("Твой стиль — живой баланс текста, эмоций и искреннего внимания к людям.", "A natural balance of words, humor, and genuine attention to people.")
        };
    }

    private static boolean isInsideHorizontalScroller(View v, int rawX, int rawY) {
        if (v instanceof HorizontalScrollView && v.isShown()) {
            final int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            if (rawY >= loc[1] && rawY <= loc[1] + v.getHeight()) return true;
        }
        if (v instanceof ViewGroup) {
            final ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (isInsideHorizontalScroller(g.getChildAt(i), rawX, rawY)) return true;
            }
        }
        return false;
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

    private static String ellipsizePlain(String s, int max) {
        if (s == null) return "";
        final String clean = s.trim();
        if (clean.length() <= max) return clean;
        return clean.substring(0, max - 1).trim() + "…";
    }

    private static Locale currentLocale() {
        return IosgramConfig.isRussian() ? new Locale("ru") : Locale.US;
    }

    private static String fmt(long v) {
        return NumberFormat.getIntegerInstance(currentLocale()).format(v);
    }

    private static String t(String ru, String en) {
        return IosgramConfig.t(ru, en);
    }
}
