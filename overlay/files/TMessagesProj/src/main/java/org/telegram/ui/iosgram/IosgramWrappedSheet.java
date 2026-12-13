package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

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
import android.os.Build;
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
import org.telegram.ui.ios.IosStrings;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.utils.glass.GlassCaptureSourceCanvas;
import org.telegram.utils.glass.source.GlassSourceColor;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

import java.io.File;
import java.io.FileOutputStream;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Minimalist iOS 26 Liquid Glass &amp; 3D Winter "Year in Review" (Итоги года) sheet for iOSgram.
 *
 * <p>Uses live GPU {@link BaseFragmentSimpleGlass} frosted glass cards floating directly over
 * {@link IosgramWrappedWinterView} (3D evergreen fir trees &amp; 3D tumbling ice crystals),
 * {@link IosLiquidPillDrawable} specular capsules, split music analytics (profile/liked vs
 * chat-shared tracks vs mentioned bands &amp; genres), a 10–15 question 2-attempt quiz,
 * data-specific personal predictions, and 1080×1920 PNG postcard export.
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
        return dateRangeLabel(year, IosgramWrappedTimePolicy.deviceZoneId());
    }

    public static String dateRangeLabel(int year, String zoneId) {
        if (year <= 0) {
            return t("За всё время", "All time");
        }
        final java.util.TimeZone zone = IosgramWrappedTimePolicy.zone(zoneId);
        final Calendar now = Calendar.getInstance(zone);
        final int curYear = now.get(Calendar.YEAR);
        final Locale loc = currentLocale();
        if (year == curYear) {
            final SimpleDateFormat df = new SimpleDateFormat(
                IosgramConfig.isRussian() ? "d MMMM yyyy" : "MMM d, yyyy", loc);
            df.setTimeZone(zone);
            return IosStrings.lowerServerText((IosgramConfig.isRussian() ? "1 января – " : "Jan 1 – ") + df.format(now.getTime()));
        }
        return IosStrings.lowerServerText(IosgramConfig.isRussian()
            ? ("1 января – 31 декабря " + year)
            : ("Jan 1 – Dec 31, " + year));
    }

    private String lockedDateRangeLabel() {
        return dateRangeLabel(targetYear, stats != null ? stats.timeZonePolicy : IosgramWrappedTimePolicy.deviceZoneId());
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

    // ---- Dual Light / Dark iOS 26 Frosted Winter Palette (Strict 8-digit ARGB!) ---------------

    private static final class Palette {
        final boolean dark;
        final int rootBg;
        final int frostedTint;
        final int cardFallbackBg;
        final int cardSpecularRim;
        final int pillTint;
        final int pillActiveBg;
        final int textPrimary;
        final int textSecondary;
        final int textMuted;
        final int accentGold;
        final int accentGoldSoftBg;
        final int accentPine;
        final int accentPineSoftBg;
        final int accentIce;
        final int accentIceSoftBg;
        final int accentCoral;
        final int accentCoralSoftBg;
        final int divider;
        final int barTrack;
        final int primaryCtaBg;
        final int primaryCtaText;

        Palette(boolean dark) {
            this.dark = dark;
            if (dark) {
                rootBg = 0xFF08111E;
                frostedTint = 0x521C1C1E;
                cardFallbackBg = 0xA81C1C1E;
                cardSpecularRim = 0x33FFFFFF;
                pillTint = 0x24FFFFFF;
                pillActiveBg = 0x36F3CA7E;
                textPrimary = 0xFFF8FAFC;
                textSecondary = 0xFFD4E0EC;
                textMuted = 0xFF98ADC0;
                accentGold = 0xFFF3CA7E;
                accentGoldSoftBg = 0x26F3CA7E;
                accentPine = 0xFF5AD4AC;
                accentPineSoftBg = 0x245AD4AC;
                accentIce = 0xFF82C6FF;
                accentIceSoftBg = 0x2482C6FF;
                accentCoral = 0xFFF58D7E;
                accentCoralSoftBg = 0x26F58D7E;
                divider = 0x22FFFFFF;
                barTrack = 0x26FFFFFF;
                primaryCtaBg = 0xFFF3CA7E;
                primaryCtaText = 0xFF101A24;
            } else {
                rootBg = 0xFFE8F1FB;
                frostedTint = 0x6EFFFFFF;
                cardFallbackBg = 0xC7FFFFFF;
                cardSpecularRim = 0x70FFFFFF;
                pillTint = 0x4DFFFFFF;
                pillActiveBg = 0x28C4831D;
                textPrimary = 0xFF0F1E2C;
                textSecondary = 0xFF3A5065;
                textMuted = 0xFF667C91;
                accentGold = 0xFFAD6F10;
                accentGoldSoftBg = 0x20E09F30;
                accentPine = 0xFF19785B;
                accentPineSoftBg = 0x1C19785B;
                accentIce = 0xFF1E64D8;
                accentIceSoftBg = 0x1A1E64D8;
                accentCoral = 0xFFD44836;
                accentCoralSoftBg = 0x1DD44836;
                divider = 0x160F1E2C;
                barTrack = 0x180F1E2C;
                primaryCtaBg = 0xFF164C3E;
                primaryCtaText = 0xFFFFFFFF;
            }
        }
    }

    // ---- Instance State -----------------------------------------------------------------------

    private final int account;
    private final IosgramWrappedStore store;
    private boolean darkTheme;
    private Palette pal;
    private BaseFragmentSimpleGlass simpleGlass;
    private BlurredBackgroundDrawableViewFactory liveFrostedFactory;
    private BlurredBackgroundDrawableViewFactory liveLiquidFactory;

    private int targetYear;
    private List<Integer> availableYears = new ArrayList<>();
    private IosgramWrappedStore.PeriodStats stats;
    private IosgramWrappedEngine.SnapshotInput snapshotInput;
    private IosgramWrappedEngine.QuizSession quizSession;
    private IosgramWrappedEngine.FunFactsBundle funFactsBundle;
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
    private ImageView topCloseBtn;
    private ImageView topReplayBtn;
    private LinearLayout syncBanner;
    private IosActivityIndicatorDrawable syncSpinnerDrawable;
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

        try {
            this.simpleGlass = new BaseFragmentSimpleGlass(this.glassEngine, () -> pal != null ? pal.rootBg : 0xFF08111E);
            this.simpleGlass.setCaptureIgnoresBlurSetting(true);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && this.simpleGlass.getCaptureSourceCanvas() != null) {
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
                this.liveLiquidFactory.setLiquidGlassEffectAllowed(true);
            }
        } catch (Throwable ignore) {
            this.simpleGlass = null;
            this.liveFrostedFactory = null;
            this.liveLiquidFactory = null;
        }

        buildRootUi(context);
        setCustomView(rootView);

        if (this.simpleGlass != null) {
            try {
                this.glassEngine.setRoot(rootView);
                this.simpleGlass.setViews(rootView, null, resourcesProvider);
                this.simpleGlass.setCapture((canvas, position) -> {
                    if (winterBackdrop != null && winterBackdrop.getVisibility() == View.VISIBLE) {
                        winterBackdrop.draw(canvas);
                    }
                });
                winterBackdrop.setOnFrameRenderedListener(() -> {
                    if (!dismissed && glassEngine != null) {
                        glassEngine.invalidate();
                    }
                });
                if (stepScrollView != null) {
                    stepScrollView.getViewTreeObserver().addOnScrollChangedListener(() -> {
                        if (!dismissed && glassEngine != null) {
                            glassEngine.invalidateScroll();
                        }
                    });
                }
                if (summaryScroll != null) {
                    summaryScroll.getViewTreeObserver().addOnScrollChangedListener(() -> {
                        if (!dismissed && glassEngine != null) {
                            glassEngine.invalidateScroll();
                        }
                    });
                }
                this.glassEngine.invalidate();
            } catch (Throwable ignore) {}
        }

        NotificationCenter.getGlobalInstance().addObserver(emojiDelegate, NotificationCenter.emojiLoaded);
        store.addListener(syncListener);
        initialBootstrap();
    }

    @Override
    public void onOpenAnimationEnd() {
        super.onOpenAnimationEnd();
        if (!dismissed && glassEngine != null) {
            glassEngine.invalidate();
        }
    }

    @Override
    protected boolean canDismissWithSwipe() {
        return false;
    }

    @Override
    public void dismiss() {
        dismissed = true;
        if (winterBackdrop != null) {
            winterBackdrop.setOnFrameRenderedListener(null);
        }
        store.removeListener(syncListener);
        NotificationCenter.getGlobalInstance().removeObserver(emojiDelegate, NotificationCenter.emojiLoaded);
        super.dismiss();
    }

    // ---- Initial Load & Sync Orchestration ----------------------------------------------------

    private void initialBootstrap() {
        Utilities.globalQueue.postRunnable(() -> {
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
                        store.startSync(targetYear > 0 ? targetYear : IosgramWrappedStore.currentYear(), true);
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
            final ImageView spinner = new ImageView(getContext());
            final IosActivityIndicatorDrawable ind = new IosActivityIndicatorDrawable(dp(28));
            ind.setColor(pal.textSecondary);
            spinner.setImageDrawable(ind);
            stepCardHost.addView(spinner, LayoutHelper.createLinear(32, 32, Gravity.CENTER, 0, 56, 0, 56));
        }
        final int yr = targetYear;
        Utilities.globalQueue.postRunnable(() -> {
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
        this.funFactsBundle = IosgramWrappedEngine.buildFunFacts(snapshotInput);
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
        out.add(0);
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
                    store.startSync(year, true);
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
        if (glassEngine != null) {
            glassEngine.invalidate();
        }
        styleChromeControls();
        renderActiveView();
    }

    // ---- Root Layout & Liquid Glass Chrome ----------------------------------------------------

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
        rootView.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                final int r = dp(28);
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight() + r, r);
            }
        });
        rootView.setClipToOutline(true);

        winterBackdrop = new IosgramWrappedWinterView(context);
        winterBackdrop.setDarkMode(darkTheme);
        rootView.addView(winterBackdrop, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, screenH));

        storyContainer = new LinearLayout(context);
        storyContainer.setOrientation(LinearLayout.VERTICAL);

        // 1. Minimalist iOS Story Progress Bar (8 tappable hairlines)
        segBar = new LinearLayout(context);
        segBar.setOrientation(LinearLayout.HORIZONTAL);
        segBar.setBaselineAligned(false);
        segBar.setPadding(dp(16), dp(14), dp(16), dp(6));
        for (int i = 0; i < STEP_COUNT; i++) {
            final int targetStep = i;
            final FrameLayout hit = new FrameLayout(context);
            hit.setPadding(0, dp(5), 0, dp(5));
            final View seg = new View(context);
            hit.addView(seg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3f)));
            hit.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                jumpToStep(targetStep);
            });
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = dp(4);
            segBar.addView(hit, lp);
        }
        storyContainer.addView(segBar, LayoutHelper.createLinear(-1, -2));

        // 2. Native iPhone Circular Liquid Glass Top Bar: Close (✕) left, centered step title, Replay (↻) right
        final LinearLayout topBar = new LinearLayout(context);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setBaselineAligned(false);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(16), dp(4), dp(16), dp(6));

        topCloseBtn = makeCircularLiquidButton(context, true, this::dismiss);
        topCloseBtn.setContentDescription(t("Закрыть", "Close"));
        topBar.addView(topCloseBtn, LayoutHelper.createLinear(40, 40));

        stepBadgeView = label(context, 13.5f, IosFonts.semibold(), pal.textSecondary);
        stepBadgeView.setGravity(Gravity.CENTER);
        stepBadgeView.setSingleLine(true);
        stepBadgeView.setEllipsize(TextUtils.TruncateAt.END);
        stepBadgeView.setPadding(dp(8), dp(6), dp(8), dp(6));
        stepBadgeView.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            setSummaryMode(true);
        });
        topBar.addView(stepBadgeView, LayoutHelper.createLinear(0, -2, 1f, 8, 0, 8, 0));

        topReplayBtn = makeCircularLiquidButton(context, false, () -> {
            if (stepIndex > 0) {
                jumpToStep(0);
            } else {
                triggerBackgroundSync(context);
            }
        });
        topReplayBtn.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            triggerBackgroundSync(context);
            return true;
        });
        topReplayBtn.setContentDescription(t("Переиграть", "Replay"));
        topBar.addView(topReplayBtn, LayoutHelper.createLinear(40, 40));

        storyContainer.addView(topBar, LayoutHelper.createLinear(-1, -2));

        // 3. Minimalist iOS Sync Status Pill (with native iOS gear spinner)
        syncBanner = new LinearLayout(context);
        syncBanner.setOrientation(LinearLayout.HORIZONTAL);
        syncBanner.setBaselineAligned(false);
        syncBanner.setGravity(Gravity.CENTER_VERTICAL);
        syncBanner.setPadding(dp(12), dp(7), dp(12), dp(7));
        syncBanner.setVisibility(View.GONE);
        final ImageView miniSpinView = new ImageView(context);
        syncSpinnerDrawable = new IosActivityIndicatorDrawable(dp(15));
        syncSpinnerDrawable.setColor(pal.accentPine);
        miniSpinView.setImageDrawable(syncSpinnerDrawable);
        syncBanner.addView(miniSpinView, LayoutHelper.createLinear(16, 16, 0, 0, 8, 0));
        syncBannerText = label(context, 12f, IosFonts.medium(), pal.textPrimary);
        syncBannerText.setSingleLine(true);
        syncBannerText.setEllipsize(TextUtils.TruncateAt.END);
        syncBanner.addView(syncBannerText, LayoutHelper.createLinear(0, -2, 1f));
        storyContainer.addView(syncBanner, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 6));

        // 4. Airy Scrollable Floating-Card Host
        stepScrollView = new ScrollView(context);
        stepScrollView.setVerticalScrollBarEnabled(false);
        stepScrollView.setFillViewport(false);
        stepScrollView.setClipToPadding(false);
        stepScrollView.setPadding(dp(16), dp(4), dp(16), dp(12));

        stepCardHost = new LinearLayout(context);
        stepCardHost.setOrientation(LinearLayout.VERTICAL);
        stepCardHost.setClipChildren(false);
        stepCardHost.setClipToPadding(false);
        stepScrollView.addView(stepCardHost, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        storyContainer.addView(stepScrollView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 5. Floating Liquid Glass Bottom Navigation
        final LinearLayout bottomBar = new LinearLayout(context);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setBaselineAligned(false);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setPadding(dp(16), dp(6), dp(16), dp(16));

        navPrevBtn = makeNavButton(context, false, this::goPrevStep);
        bottomBar.addView(navPrevBtn, LayoutHelper.createLinear(0, 46, 1f, 0, 0, 6, 0));

        navNextBtn = makeNavButton(context, true, this::goNextStep);
        bottomBar.addView(navNextBtn, LayoutHelper.createLinear(0, 46, 1.4f, 6, 0, 0, 0));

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

    private void triggerBackgroundSync(Context context) {
        final int yr = targetYear > 0 ? targetYear : IosgramWrappedStore.currentYear();
        if (store.isSyncing()) {
            Toast.makeText(context, t("Синхронизация уже идёт в фоне", "Background sync is already running"), Toast.LENGTH_SHORT).show();
        } else {
            store.startSync(yr, true);
            Toast.makeText(context, t("Обновляем статистику в фоне…", "Refreshing stats in background…"), Toast.LENGTH_SHORT).show();
        }
    }

    // ---- iOS 26 Context-Menu Backdrop Blur & Circular Liquid Glass Builders -------------------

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
                final BlurredBackgroundProvider ctxBlurProvider = new BlurredBackgroundProviderBuilder(resourcesProvider)
                    .setBackgroundColor((r, isDark) -> tint)
                    .setStrokeColorTop(rim, rim)
                    .setStrokeColorBottom(rim, rim)
                    .setStrokeWidth(strokePx, strokePx)
                    .setShadowColor(0x1E000000, 0x1E000000)
                    .setShadowLayer(IosGlass.cgBlurToAndroidRadiusPx(22f), 0, 0)
                    .build();
                return fac.create(targetView)
                    .setColorProvider(ctxBlurProvider)
                    .setRadius(rPx);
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
                final BlurredBackgroundProvider clearProvider = new BlurredBackgroundProviderBuilder(resourcesProvider)
                    .setBackgroundColor((r, isDark) -> clearTint)
                    .setStrokeColorTop(0, 0)
                    .setStrokeColorBottom(0, 0)
                    .setStrokeWidth(0, 0)
                    .build();
                final BlurredBackgroundDrawable liquid = fac.create(targetView)
                    .setColorProvider(clearProvider)
                    .setRadius(rPx);
                return new LayerDrawable(new Drawable[]{liquid, specPill});
            } catch (Throwable ignore) {}
        }
        return specPill;
    }

    /** Native iPhone 40dp circular Liquid Glass bar button (strictly 1:1 circle, never oval). */
    private ImageView makeCircularLiquidButton(Context ctx, boolean isClose, Runnable onClick) {
        final ImageView iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        styleCircularLiquidButton(iv, isClose);
        attachSpringPress(iv);
        iv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return iv;
    }

    private void styleCircularLiquidButton(ImageView iv, boolean isClose) {
        if (iv == null) return;
        iv.setBackground(buildLiquidCapsuleDrawable(iv, 20));
        iv.setImageDrawable(new CircularGlyphDrawable(isClose ? 0 : 1, () -> pal != null ? pal.textPrimary : 0xFFFFFFFF));
    }

    /** Crisp SF-Symbol-grade vector glyph (✕ close, ↻ replay, ‹ back) centered inside a 40dp Liquid Glass circle. */
    private static final class CircularGlyphDrawable extends Drawable {
        private final int mode; // 0 = close ✕, 1 = replay ↻, 2 = back ‹
        private final Utilities.Callback0Return<Integer> colorSupplier;
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrowPath = new Path();
        private final RectF arcRect = new RectF();
        private int alpha = 255;

        CircularGlyphDrawable(int mode, Utilities.Callback0Return<Integer> colorSupplier) {
            this.mode = mode;
            this.colorSupplier = colorSupplier;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            int color = 0xFFFFFFFF;
            try {
                final Integer c = colorSupplier != null ? colorSupplier.run() : null;
                if (c != null) color = c;
            } catch (Throwable ignore) {}
            stroke.setColor(color);
            stroke.setAlpha(alpha);
            final Rect b = getBounds();
            final float cx = b.exactCenterX();
            final float cy = b.exactCenterY();
            if (mode == 0) {
                stroke.setStrokeWidth(dp(2.0f));
                final float d = dp(5.8f);
                canvas.drawLine(cx - d, cy - d, cx + d, cy + d, stroke);
                canvas.drawLine(cx + d, cy - d, cx - d, cy + d, stroke);
            } else if (mode == 1) {
                stroke.setStrokeWidth(dp(1.9f));
                final float r = dp(7.0f);
                arcRect.set(cx - r, cy - r, cx + r, cy + r);
                // Clockwise replay arc (starts near top-right, sweeps 295 degrees)
                canvas.drawArc(arcRect, -55f, 295f, false, stroke);
                // Crisp chevron head at the end of the arc (-120 deg -> pointing clockwise/right-up)
                final double endRad = Math.toRadians(-55.0);
                final float ex = cx + (float) Math.cos(endRad) * r;
                final float ey = cy + (float) Math.sin(endRad) * r;
                final float ah = dp(3.6f);
                arrowPath.reset();
                arrowPath.moveTo(ex - ah * 1.05f, ey - ah * 0.20f);
                arrowPath.lineTo(ex + dp(0.5f), ey + dp(0.6f));
                arrowPath.lineTo(ex + ah * 0.25f, ey - ah * 1.05f);
                canvas.drawPath(arrowPath, stroke);
            } else {
                stroke.setStrokeWidth(dp(2.1f));
                final float w = dp(4.8f);
                final float h = dp(7.8f);
                canvas.drawLine(cx + w * 0.45f, cy - h, cx - w * 0.65f, cy, stroke);
                canvas.drawLine(cx - w * 0.65f, cy, cx + w * 0.45f, cy + h, stroke);
            }
        }

        @Override
        public int getIntrinsicWidth() {
            return dp(40);
        }

        @Override
        public int getIntrinsicHeight() {
            return dp(40);
        }

        @Override
        public void setAlpha(int a) {
            this.alpha = a;
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            stroke.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private LinearLayout makeFrostedCard(Context ctx) {
        final LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(dp(18), dp(16), dp(18), dp(16));
        ll.setClipChildren(false);
        ll.setClipToPadding(false);
        ll.setBackground(buildFrostedGlassDrawable(ll, 24));
        return ll;
    }

    private static void attachSpringPress(View v) {
        v.setOnTouchListener((view, ev) -> {
            final int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90L).start();
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1f).scaleY(1f).setDuration(140L).start();
            }
            return false;
        });
    }

    private void styleChromeControls() {
        stepBadgeView.setTextColor(pal.textSecondary);
        styleCircularLiquidButton(topCloseBtn, true);
        styleCircularLiquidButton(topReplayBtn, false);
        syncBanner.setBackground(buildFrostedGlassDrawable(syncBanner, 14));
        if (syncSpinnerDrawable != null) {
            syncSpinnerDrawable.setColor(pal.accentPine);
        }
        syncBannerText.setTextColor(pal.textPrimary);
    }

    private TextView makeLiquidCapsule(Context ctx, String txt, Runnable onClick) {
        final TextView tv = label(ctx, 13f, IosFonts.semibold(), pal.textPrimary);
        tv.setText(txt);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(12), 0, dp(12), 0);
        styleLiquidCapsule(tv);
        attachSpringPress(tv);
        tv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return tv;
    }

    private void styleLiquidCapsule(TextView tv) {
        tv.setTextColor(pal.textPrimary);
        tv.setBackground(buildLiquidCapsuleDrawable(tv, 16));
    }

    private TextView makeNavButton(Context ctx, boolean primary, Runnable onClick) {
        final TextView tv = label(ctx, 15f, IosFonts.semibold(), primary ? pal.primaryCtaText : pal.textPrimary);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(dp(12), 0, dp(12), 0);
        attachSpringPress(tv);
        tv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return tv;
    }

    private void updateNavButtons() {
        final boolean first = (stepIndex == 0);
        final boolean last = (stepIndex == STEP_COUNT - 1);

        navPrevBtn.setAlpha(first ? 0.36f : 1f);
        navPrevBtn.setEnabled(!first);
        navPrevBtn.setText(t("Назад", "Back"));
        navPrevBtn.setBackground(buildLiquidCapsuleDrawable(navPrevBtn, 23));
        navPrevBtn.setTextColor(pal.textPrimary);

        final GradientDrawable nextBg = new GradientDrawable();
        nextBg.setCornerRadius(dp(23));
        nextBg.setColor(pal.primaryCtaBg);
        navNextBtn.setBackground(nextBg);
        navNextBtn.setTextColor(pal.primaryCtaText);

        if (stepIndex == 0) {
            navNextBtn.setText(t("Смотреть итоги", "Open Recap"));
        } else if (stepIndex == 5 && quizSession != null && !quizSession.areSecretFactsUnlocked()) {
            navNextBtn.setText(t("Пропустить квиз", "Skip Quiz"));
        } else if (last) {
            navNextBtn.setText(t("Сначала", "Replay"));
        } else {
            navNextBtn.setText(t("Дальше", "Next"));
        }
    }

    private void updateSegmentedBar() {
        for (int i = 0; i < segBar.getChildCount(); i++) {
            final FrameLayout hit = (FrameLayout) segBar.getChildAt(i);
            final View seg = hit.getChildAt(0);
            final GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(1.5f));
            if (i < stepIndex) {
                gd.setColor(pal.textPrimary);
                seg.setAlpha(0.75f);
            } else if (i == stepIndex) {
                gd.setColor(pal.accentGold);
                seg.setAlpha(1f);
            } else {
                gd.setColor(pal.barTrack);
                seg.setAlpha(1f);
            }
            seg.setBackground(gd);
        }
    }

    private void updateSyncBanner(IosgramWrappedStore.SyncState st) {
        if (syncBanner == null) return;
        final boolean waitingToResume = st != null && st.resumeScheduled && st.floodWaitSec > 0;
        if (st == null || (!st.running && !waitingToResume)) {
            syncBanner.setVisibility(View.GONE);
            return;
        }
        syncBanner.setVisibility(View.VISIBLE);
        if (st.floodWaitSec > 0 && (st.running || waitingToResume)) {
            syncBannerText.setText(t("Пауза Telegram: ", "Telegram pause: ") + st.floodWaitSec + "s"
                + (waitingToResume ? t(" — продолжим автоматически", " — will resume automatically") : ""));
        } else {
            final String cur = !TextUtils.isEmpty(st.currentName) ? (" — " + st.currentName) : "";
            syncBannerText.setText(t("Синхронизация ", "Syncing ")
                + st.dialogsDone + "/" + Math.max(1, st.dialogsTotal)
                + " (+" + fmt(st.messagesAdded) + ")" + cur);
        }
    }

    // ---- Step Navigation ----------------------------------------------------------------------

    private void jumpToStep(int target) {
        final int clamped = Math.max(0, Math.min(STEP_COUNT - 1, target));
        if (clamped == stepIndex) return;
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
        "1 / 8  Обложка",
        "2 / 8  Ритм и люди",
        "3 / 8  Темы и слова",
        "4 / 8  Динамика года",
        "5 / 8  Музыка",
        "6 / 8  Викторина",
        "7 / 8  Факты",
        "8 / 8  Открытка"
    };

    private static final String[] STEP_TITLES_EN = {
        "1 / 8  Overview",
        "2 / 8  Rhythm & People",
        "3 / 8  Topics & Words",
        "4 / 8  Year Arc",
        "5 / 8  Music",
        "6 / 8  Quiz",
        "7 / 8  Fun Facts",
        "8 / 8  Postcard"
    };

    private void renderStoryStep(boolean animateTransition) {
        if (stats == null) return;
        final Context ctx = getContext();
        updateSegmentedBar();
        stepBadgeView.setText(IosgramConfig.isRussian() ? STEP_TITLES_RU[stepIndex] : STEP_TITLES_EN[stepIndex]);
        updateNavButtons();

        stepCardHost.removeAllViews();
        stepScrollView.scrollTo(0, 0);

        switch (stepIndex) {
            case 0:
                buildStep0Cover(ctx, stepCardHost);
                break;
            case 1:
                buildStep1RhythmAndCircle(ctx, stepCardHost);
                break;
            case 2:
                buildStep2InterestsPortrait(ctx, stepCardHost);
                break;
            case 3:
                buildStep3InterestsEvolution(ctx, stepCardHost);
                break;
            case 4:
                buildStep4MusicRecap(ctx, stepCardHost);
                break;
            case 5:
                buildStep5Quiz(ctx, stepCardHost);
                break;
            case 6:
                buildStep6FunFacts(ctx, stepCardHost);
                break;
            case 7:
            default:
                buildStep7FinalHolidayCard(ctx, stepCardHost);
                break;
        }

        if (animateTransition) {
            stepCardHost.setAlpha(0f);
            stepCardHost.setTranslationY(dp(8));
            stepCardHost.animate().alpha(1f).translationY(0f).setDuration(200L).start();
        }
        if (glassEngine != null) {
            glassEngine.invalidate();
            stepCardHost.post(() -> {
                if (!dismissed && glassEngine != null) {
                    glassEngine.invalidate();
                }
            });
        }
    }

    private void addCard(LinearLayout host, View card) {
        host.addView(card, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
    }

    // ===========================================================================================
    // STEP 0 — Minimalist Cover & Scale Overview (Zero Spoilers)
    // ===========================================================================================

    private void buildStep0Cover(Context ctx, LinearLayout host) {
        addYearSelectorStrip(ctx, host);

        final LinearLayout heroCard = makeFrostedCard(ctx);
        final String yrLabel = targetYear > 0 ? String.valueOf(targetYear) : t("Все годы", "All Years");
        addSmallLabel(ctx, heroCard, t("Итоги года  ", "Year in Review  ") + yrLabel, pal.accentGold);

        addHeroTitle(ctx, heroCard, targetYear > 0
            ? t("Твой " + targetYear + " год", "Your " + targetYear)
            : t("Вся история переписок", "All-Time Messages"));
        addSubtitle(ctx, heroCard, lockedDateRangeLabel());

        if (stats.sentMessages == 0 && stats.ownChannelsPosts == 0) {
            final TextView msg = label(ctx, 14f, IosFonts.regular(), pal.textSecondary);
            msg.setLineSpacing(dp(2.5f), 1f);
            msg.setText(store.isSyncing()
                ? t("Собираем статистику в фоне. Первые цифры появятся через несколько секунд — окно можно спокойно закрывать.",
                    "Syncing in the background. Numbers will appear in a few seconds and continue updating if you close this sheet.")
                : t("За выбранный период пока нет сохранённых сообщений. Запусти синхронизацию ниже.",
                    "No saved messages for this period yet. Tap below to start syncing."));
            heroCard.addView(msg, LayoutHelper.createLinear(-1, -2, 0, 6, 0, 12));
            if (!store.isSyncing()) {
                heroCard.addView(makeActionButton(ctx, t("Собрать итоги", "Sync Recap"), true, () -> {
                    store.startSync(targetYear > 0 ? targetYear : IosgramWrappedStore.currentYear(), true);
                }), LayoutHelper.createLinear(-1, 46));
            }
            addCard(host, heroCard);
            return;
        }

        addHairlineDivider(ctx, heroCard);
        final String[] arch = computeArchetype(stats);

        final LinearLayout archRow = new LinearLayout(ctx);
        archRow.setOrientation(LinearLayout.HORIZONTAL);
        archRow.setGravity(Gravity.CENTER_VERTICAL);
        archRow.setClipChildren(false);
        archRow.setClipToPadding(false);
        archRow.addView(makeEmojiMedallion(ctx, arch[2], 42, pal.accentGoldSoftBg),
            LayoutHelper.createLinear(42, 42, 0, 0, 12, 0));

        final LinearLayout archCol = new LinearLayout(ctx);
        archCol.setOrientation(LinearLayout.VERTICAL);
        final TextView archTag = label(ctx, 11.5f, IosFonts.semibold(), pal.accentPine);
        archTag.setText(t("ТВОЙ ХРОНОТИП И СТИЛЬ", "YOUR CHRONOTYPE & STYLE"));
        archCol.addView(archTag, LayoutHelper.createLinear(-1, -2));

        final TextView archName = label(ctx, 19.5f, IosFonts.bold(), pal.textPrimary);
        archName.setIncludeFontPadding(true);
        archName.setText(Emoji.replaceEmoji(arch[0], archName.getPaint().getFontMetricsInt(), false));
        archCol.addView(archName, LayoutHelper.createLinear(-1, -2, 0, 1, 0, 0));
        archRow.addView(archCol, LayoutHelper.createLinear(0, -2, 1f));
        heroCard.addView(archRow, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 7));

        final TextView archDesc = label(ctx, 14f, IosFonts.regular(), pal.textSecondary);
        archDesc.setLineSpacing(dp(2f), 1f);
        archDesc.setIncludeFontPadding(true);
        archDesc.setText(Emoji.replaceEmoji(arch[1], archDesc.getPaint().getFontMetricsInt(), false));
        heroCard.addView(archDesc, LayoutHelper.createLinear(-1, -2));
        addCard(host, heroCard);

        // Clean 2x2 Frosted Metrics Grid with Apple Emoji medallions
        final LinearLayout grid1 = new LinearLayout(ctx);
        grid1.setOrientation(LinearLayout.HORIZONTAL);
        grid1.setBaselineAligned(false);
        grid1.addView(makeMetricGlassTile(ctx, "💬", pal.accentPineSoftBg, fmt(stats.sentMessages), t("сообщений отправлено", "messages sent")),
            LayoutHelper.createLinear(0, -2, 1f, 0, 0, 6, 0));
        grid1.addView(makeMetricGlassTile(ctx, "✍️", pal.accentGoldSoftBg, fmt(stats.wordsWritten), t("слов написано", "words written")),
            LayoutHelper.createLinear(0, -2, 1f, 6, 0, 0, 0));
        addCard(host, grid1);

        final LinearLayout grid2 = new LinearLayout(ctx);
        grid2.setOrientation(LinearLayout.HORIZONTAL);
        grid2.setBaselineAligned(false);
        grid2.addView(makeMetricGlassTile(ctx, "📅", pal.accentIceSoftBg, fmt(stats.activeDays), t("активных дней", "active days")),
            LayoutHelper.createLinear(0, -2, 1f, 0, 0, 6, 0));
        grid2.addView(makeMetricGlassTile(ctx, "👥", pal.accentPineSoftBg, fmt(stats.totalDialogs), t("чатов и групп", "chats & groups")),
            LayoutHelper.createLinear(0, -2, 1f, 6, 0, 0, 0));
        addCard(host, grid2);

        final int qCount = quizSession != null ? quizSession.size() : 0;
        if (qCount > 0 && !quizSession.areSecretFactsUnlocked()) {
            final LinearLayout hintCard = makeFrostedCard(ctx);
            hintCard.setPadding(dp(16), dp(13), dp(16), dp(13));
            final TextView tt = label(ctx, 13f, IosFonts.medium(), pal.textSecondary);
            tt.setLineSpacing(dp(2f), 1f);
            tt.setIncludeFontPadding(true);
            tt.setText(Emoji.replaceEmoji(
                t("🎲  Каверзные детали припрятаны до викторины на 6-м шаге (" + qCount + " вопр.) — без спойлеров угадывать азартнее!",
                  "🎲  Tricky details stay tucked away until the Step 6 Quiz (" + qCount + " questions) so nothing gets spoiled!"),
                tt.getPaint().getFontMetricsInt(), false));
            hintCard.addView(tt, LayoutHelper.createLinear(-1, -2));
            addCard(host, hintCard);
        }
    }

    // ===========================================================================================
    // STEP 1 — Rhythm & Inner Circle
    // ===========================================================================================

    private void buildStep1RhythmAndCircle(Context ctx, LinearLayout host) {
        final LinearLayout headCard = makeFrostedCard(ctx);
        addSmallLabel(ctx, headCard, t("🕰️  Ритм и люди", "🕰️  Rhythm & People"), pal.accentPine);
        addHeroTitle(ctx, headCard, t("Когда ты на связи и с кем чаще всего", "When You Write & Who Is Closest"));

        final int totalMsg = Math.max(1, stats.sentMessages);
        addShareBar(ctx, headCard, t("🌙  Ночь, 00–06", "🌙  Night, 00–06"), stats.nightMessages, totalMsg, pal.accentIce);
        addShareBar(ctx, headCard, t("🌅  Утро, 06–12", "🌅  Morning, 06–12"), stats.morningMessages, totalMsg, pal.accentGold);
        addShareBar(ctx, headCard, t("☀️  День, 12–18", "☀️  Afternoon, 12–18"), stats.afternoonMessages, totalMsg, pal.accentPine);
        addShareBar(ctx, headCard, t("🌆  Вечер, 18–24", "🌆  Evening, 18–24"), stats.eveningMessages, totalMsg, pal.accentCoral);

        addHairlineDivider(ctx, headCard);
        final int wkPct = Math.round(stats.weekdayMessages * 100f / totalMsg);
        addSimpleKeyValue(ctx, headCard, t("📆  Будни и выходные", "📆  Weekdays vs weekend"), wkPct + "% / " + (100 - wkPct) + "%");
        addSimpleKeyValue(ctx, headCard, t("📈  Первое и второе полугодие", "📈  First vs second half"), fmt(stats.h1Messages) + " → " + fmt(stats.h2Messages));

        if (isReserved(IosgramWrappedEngine.FactKey.PEAK_HOUR)) {
            addSecretVaultRow(ctx, headCard, t("Любимый час суток — вопрос в викторине", "Peak hour — saved for Quiz"));
        } else if (stats.sentMessages > 0) {
            addSimpleKeyValue(ctx, headCard, t("⏰  Пиковый час", "⏰  Peak hour"), IosgramWrappedEngine.hourSlot(stats.peakHour));
        }
        if (isReserved(IosgramWrappedEngine.FactKey.LONGEST_STREAK)) {
            addSecretVaultRow(ctx, headCard, t("Рекордная серия дней — вопрос в викторине", "Longest streak — saved for Quiz"));
        } else if (stats.longestStreak > 0) {
            addSimpleKeyValue(ctx, headCard, t("🔥  Лучшая серия подряд", "🔥  Longest streak"),
                IosgramWrappedEngine.formatDays(stats.longestStreak, IosgramConfig.isRussian()));
        }
        addCard(host, headCard);

        // Close Circle Floating Frosted Card (#1 shown with avatar; #3 or #1 exact share protected if in Quiz!)
        if (!stats.topPeople.isEmpty()) {
            final LinearLayout pCard = makeFrostedCard(ctx);
            addSectionTitleInCard(ctx, pCard, t("💬  Личные чаты", "💬  Direct Chats"));
            final boolean maskShareOrP3 = isReserved(IosgramWrappedEngine.FactKey.CLOSE_CIRCLE_SHARE);
            final boolean asksRank3 = maskShareOrP3 && stats.topPeople.size() >= 3 && stats.topPeople.get(2).sentCount >= 5;
            final boolean asksShare1 = maskShareOrP3 && !asksRank3;
            final int maxSent = Math.max(1, stats.topPeople.get(0).sentCount);
            for (int i = 0; i < Math.min(5, stats.topPeople.size()); i++) {
                if (i > 0) addHairlineDivider(ctx, pCard);
                if (asksRank3 && i == 2) {
                    addSecretVaultRow(ctx, pCard, t("3 место скрыто для каверзного вопроса в викторине", "#3 contact saved for Quiz"));
                } else {
                    pCard.addView(makePeerRow(ctx, i + 1, stats.topPeople.get(i), maxSent, asksShare1 && i == 0));
                }
            }
            addCard(host, pCard);
        }

        // Reciprocity / Wavelength Floating Frosted Card
        if (!stats.compatibility.isEmpty()) {
            final LinearLayout cCard = makeFrostedCard(ctx);
            addSectionTitleInCard(ctx, cCard, t("Взаимность и общий темп", "Shared Rhythm"));
            final boolean maskCompat1 = isReserved(IosgramWrappedEngine.FactKey.BEST_COMPAT_1);
            for (int i = 0; i < Math.min(3, stats.compatibility.size()); i++) {
                if (i > 0) addHairlineDivider(ctx, cCard);
                final IosgramWrappedStore.CompatInfo ci = stats.compatibility.get(i);
                if (i == 0 && maskCompat1) {
                    addSecretVaultRow(ctx, cCard, t("Лучшее совпадение (" + ci.score + "%) — в викторине", "Best match (" + ci.score + "%) — in Quiz"));
                } else {
                    addSimpleKeyValue(ctx, cCard, ci.peer.name, ci.score + "%  " + ci.verdict);
                }
            }
            addCard(host, cCard);
        }
    }

    // ===========================================================================================
    // STEP 2 — Topics, Unclipped Emoji & Stickers
    // ===========================================================================================

    private void buildStep2InterestsPortrait(Context ctx, LinearLayout host) {
        final LinearLayout tCard = makeFrostedCard(ctx);
        addSmallLabel(ctx, tCard, t("Темы и слова", "Topics & Words"), pal.accentGold);
        addHeroTitle(ctx, tCard, t("О чём шли разговоры весь год", "What You Talked About Most"));

        final IosgramWrappedTopics.InterestEvolution evo = stats.interestEvolution;
        if (evo == null || !evo.hasMeaningfulTopics()) {
            final TextView tv = label(ctx, 14f, IosFonts.regular(), pal.textSecondary);
            tv.setLineSpacing(dp(2f), 1f);
            tv.setText(t("За выбранный период пока мало длинных текстовых сообщений для точной карты тем.",
                "Not enough extended text messages in this period yet to map topic clusters."));
            tCard.addView(tv, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));
        } else {
            final boolean maskTopTopic = isReserved(IosgramWrappedEngine.FactKey.RISING_OR_TOP_TOPIC)
                && evo.risingTopics.isEmpty();
            for (int i = 0; i < Math.min(6, evo.topTopics.size()); i++) {
                if (i > 0) addHairlineDivider(ctx, tCard);
                final IosgramWrappedTopics.TopicSummary ts = evo.topTopics.get(i);
                if (i == 0 && maskTopTopic) {
                    addSecretVaultRow(ctx, tCard, t("Тема #1 (" + ts.sharePercent + "%) — вопрос в викторине", "#1 Topic (" + ts.sharePercent + "%) — in Quiz"));
                } else {
                    addTopicRow(ctx, tCard, i + 1, ts);
                }
            }
        }
        addCard(host, tCard);

        // Unclipped Emoji Strip Card
        if (!stats.topEmoji.isEmpty()) {
            final LinearLayout emCard = makeFrostedCard(ctx);
            addSectionTitleInCard(ctx, emCard, t("😊  Частые эмодзи", "😊  Top Emoji"));
            final boolean maskEm = isReserved(IosgramWrappedEngine.FactKey.TOP_EMOJI_1);
            final boolean maskRunnerUp = maskEm && stats.topEmoji.size() >= 3 && stats.topEmoji.get(1).getValue() >= 2;
            final int hiddenEmojiIdx = maskEm ? (maskRunnerUp ? 1 : 0) : -1;
            if (maskEm) {
                addSecretVaultRow(ctx, emCard, maskRunnerUp
                    ? t("Эмодзи #2 скрыт до дуэли в викторине", "#2 Emoji saved for Quiz")
                    : t("Главный эмодзи года скрыт до викторины", "#1 Emoji saved for Quiz"));
            }
            final HorizontalScrollView hs = new HorizontalScrollView(ctx);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setClipChildren(false);
            hs.setClipToPadding(false);
            final LinearLayout strip = new LinearLayout(ctx);
            strip.setOrientation(LinearLayout.HORIZONTAL);
            strip.setClipChildren(false);
            strip.setClipToPadding(false);
            strip.setPadding(0, dp(4), 0, dp(2));

            for (int i = 0; i < Math.min(10, stats.topEmoji.size()); i++) {
                if (i == hiddenEmojiIdx) continue;
                final Map.Entry<String, Integer> e = stats.topEmoji.get(i);
                final LinearLayout pill = new LinearLayout(ctx);
                pill.setOrientation(LinearLayout.VERTICAL);
                pill.setGravity(Gravity.CENTER);
                pill.setClipChildren(false);
                pill.setClipToPadding(false);
                pill.setMinimumWidth(dp(56));
                pill.setPadding(dp(12), dp(10), dp(12), dp(9));
                pill.setBackground(buildLiquidCapsuleDrawable(pill, 16));

                final TextView et = new TextView(ctx);
                et.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24f);
                et.setIncludeFontPadding(true);
                et.setGravity(Gravity.CENTER);
                et.setPadding(dp(2), dp(3), dp(2), dp(3));
                et.setTextColor(pal.textPrimary);
                et.setText(Emoji.replaceEmoji(e.getKey(), et.getPaint().getFontMetricsInt(), false));
                pill.addView(et, LayoutHelper.createLinear(-2, -2));

                final TextView ct = label(ctx, 11.5f, IosFonts.semibold(), pal.textSecondary);
                ct.setText(fmt(e.getValue()));
                pill.addView(ct, LayoutHelper.createLinear(-2, -2, 0, 2, 0, 0));
                strip.addView(pill, LayoutHelper.createLinear(-2, -2, 0, 0, 8, 0));
            }
            hs.addView(strip);
            emCard.addView(hs, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));
            addCard(host, emCard);
        }

        // Top Personal Words Strip (strictly filtered of conversational stop-words!)
        if (!stats.topWords.isEmpty()) {
            final List<Map.Entry<String, Integer>> cleanWords = new ArrayList<>();
            for (Map.Entry<String, Integer> we : stats.topWords) {
                if (we != null && !IosgramWrappedEngine.isFillerWord(we.getKey())) {
                    cleanWords.add(we);
                }
            }
            final boolean maskW1 = isReserved(IosgramWrappedEngine.FactKey.TOP_WORD_1);
            final int startIdx = maskW1 ? 1 : 0;
            if (cleanWords.size() > startIdx) {
                final LinearLayout wCard = makeFrostedCard(ctx);
                addSectionTitleInCard(ctx, wCard, t("🗣️  Твой личный словарь", "🗣️  Signature Words"));
                if (maskW1) {
                    addSecretVaultRow(ctx, wCard, t("Слово #1 прибережено для викторины", "#1 Word saved for Quiz"));
                }
                final HorizontalScrollView whs = new HorizontalScrollView(ctx);
                whs.setHorizontalScrollBarEnabled(false);
                final LinearLayout wRow = new LinearLayout(ctx);
                wRow.setOrientation(LinearLayout.HORIZONTAL);
                for (int i = startIdx; i < Math.min(12, cleanWords.size()); i++) {
                    final Map.Entry<String, Integer> we = cleanWords.get(i);
                    final TextView chip = label(ctx, 13f, IosFonts.semibold(), pal.textPrimary);
                    // Hide exact frequencies of top contenders (#2..#4) while Quiz is locked so options aren't spoiled!
                    final String txt = (maskW1 && i < 4) ? we.getKey() : (we.getKey() + "  " + fmt(we.getValue()));
                    chip.setText(txt);
                    chip.setPadding(dp(12), dp(7), dp(12), dp(7));
                    chip.setBackground(buildLiquidCapsuleDrawable(chip, 14));
                    wRow.addView(chip, LayoutHelper.createLinear(-2, -2, 0, 4, 8, 0));
                }
                whs.addView(wRow);
                wCard.addView(whs, LayoutHelper.createLinear(-1, -2));
                addCard(host, wCard);
            }
        }

        // Favorite Stickers Card
        if (!stats.topStickers.isEmpty()) {
            final LinearLayout sCard = makeFrostedCard(ctx);
            addSectionTitleInCard(ctx, sCard, t("Любимые стикеры", "Favorite Stickers"));
            final HorizontalScrollView shs = new HorizontalScrollView(ctx);
            shs.setHorizontalScrollBarEnabled(false);
            final LinearLayout sRow = new LinearLayout(ctx);
            sRow.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < Math.min(8, stats.topStickers.size()); i++) {
                sRow.addView(makeStickerTile(ctx, stats.topStickers.get(i)), LayoutHelper.createLinear(76, -2, 0, 4, 8, 0));
            }
            shs.addView(sRow);
            sCard.addView(shs, LayoutHelper.createLinear(-1, -2));
            addCard(host, sCard);
        }
    }

    // ===========================================================================================
    // STEP 3 — Monthly Arc & Seasonal Evolution
    // ===========================================================================================

    private void buildStep3InterestsEvolution(Context ctx, LinearLayout host) {
        final LinearLayout mCard = makeFrostedCard(ctx);
        addSmallLabel(ctx, mCard, t("Динамика года", "Year Arc"), pal.accentPine);
        addHeroTitle(ctx, mCard, t("Как менялся темп от января к декабрю", "How Your Pace Shifted Month by Month"));

        final boolean maskPeakMonth = isReserved(IosgramWrappedEngine.FactKey.PEAK_MONTH);
        mCard.addView(makeMonthlyBars(ctx, stats.byMonth, !maskPeakMonth, maskPeakMonth, stats.peakMonth),
            LayoutHelper.createLinear(-1, -2, 0, 8, 0, 6));
        if (maskPeakMonth) {
            addSecretVaultRow(ctx, mCard, t("Самый громкий месяц — вопрос в викторине", "Peak month — saved for Quiz"));
        } else if (stats.byMonth[stats.peakMonth] > 0) {
            addHairlineDivider(ctx, mCard);
            addSimpleKeyValue(ctx, mCard, t("Пик активности", "Busiest month"),
                IosgramWrappedEngine.monthName(stats.peakMonth, IosgramConfig.isRussian()) + " (" + fmt(stats.byMonth[stats.peakMonth]) + ")");
        }
        addCard(host, mCard);

        final IosgramWrappedTopics.InterestEvolution evo = stats.interestEvolution;
        if (evo == null || !evo.hasMeaningfulTopics()) {
            return;
        }

        final boolean ru = IosgramConfig.isRussian();
        if (!evo.timeline.isEmpty()) {
            final LinearLayout tlCard = makeFrostedCard(ctx);
            addSectionTitleInCard(ctx, tlCard, t("Темы по сезонам", "Topics by Season"));
            for (int i = 0; i < evo.timeline.size(); i++) {
                if (i > 0) addHairlineDivider(ctx, tlCard);
                final IosgramWrappedTopics.SeasonSlice sl = evo.timeline.get(i);
                final String val = sl.primaryTopic.icon + " " + sl.primaryTopic.title(ru)
                    + (sl.secondaryTopic != null ? ("  ·  " + sl.secondaryTopic.icon + " " + sl.secondaryTopic.title(ru)) : "");
                addStackedKeyValue(ctx, tlCard, sl.label(ru), val);
            }
            addCard(host, tlCard);
        }

        final boolean maskRising1 = isReserved(IosgramWrappedEngine.FactKey.RISING_OR_TOP_TOPIC) && !evo.risingTopics.isEmpty();
        final LinearLayout shiftCard = makeFrostedCard(ctx);
        addSectionTitleInCard(ctx, shiftCard, t("Сдвиги ко второй половине года", "Second-Half Shifts"));
        int rows = 0;

        if (!evo.risingTopics.isEmpty()) {
            if (maskRising1) {
                addSecretVaultRow(ctx, shiftCard, t("Главный растущий интерес II полугодия — в викторине", "#1 Rising topic — saved for Quiz"));
                rows++;
                for (int i = 1; i < evo.risingTopics.size(); i++) {
                    if (rows++ > 0) addHairlineDivider(ctx, shiftCard);
                    final IosgramWrappedTopics.TopicSummary rt = evo.risingTopics.get(i);
                    addStackedKeyValue(ctx, shiftCard, t("Выросло к осени", "Grew in H2"),
                        rt.def.icon + " " + rt.def.title(ru) + " (+" + rt.h2GrowthPercent() + "%)");
                }
            } else {
                for (IosgramWrappedTopics.TopicSummary rt : evo.risingTopics) {
                    if (rows++ > 0) addHairlineDivider(ctx, shiftCard);
                    addStackedKeyValue(ctx, shiftCard, t("Выросло к концу года", "Surged in H2"),
                        rt.def.icon + " " + rt.def.title(ru) + " (+" + rt.h2GrowthPercent() + "%)");
                }
            }
        }
        for (IosgramWrappedTopics.TopicSummary et : evo.emergedTopics) {
            if (rows++ > 0) addHairlineDivider(ctx, shiftCard);
            addStackedKeyValue(ctx, shiftCard, t("Новое во II полугодии", "New in H2"),
                et.def.icon + " " + et.def.title(ru) + " (" + fmt(et.h2Count) + ")");
        }
        for (IosgramWrappedTopics.TopicSummary ft : evo.fadingTopics) {
            if (rows++ > 0) addHairlineDivider(ctx, shiftCard);
            addStackedKeyValue(ctx, shiftCard, t("Стало тише", "Quieted down"),
                ft.def.icon + " " + ft.def.title(ru) + " (" + ft.h2GrowthPercent() + "%)");
        }
        if (rows > 0) {
            addCard(host, shiftCard);
        }
    }

    // ===========================================================================================
    // STEP 4 — Rich Split Music Analytics (Genres, Profile/Liked, Chat Audio, Mentioned Bands)
    // ===========================================================================================

    private void buildStep4MusicRecap(Context ctx, LinearLayout host) {
        final IosgramWrappedMusic.MusicYearSummary mus = stats.musicSummary;
        final boolean ru = IosgramConfig.isRussian();

        final LinearLayout headCard = makeFrostedCard(ctx);
        addSmallLabel(ctx, headCard, t("🎵  Музыка за год", "🎵  Year in Music"), pal.accentIce);
        addHeroTitle(ctx, headCard, t("Что звучало в наушниках, профиле и чатах", "Your Tracks, Genres & Mentioned Bands"));

        if (mus == null || !mus.hasAnyMusic()) {
            final TextView desc = label(ctx, 14f, IosFonts.regular(), pal.textSecondary);
            desc.setLineSpacing(dp(2.5f), 1f);
            desc.setText(t("Здесь появятся треки из твоего профиля Telegram, отмеченные сердечком в плеере iOSgram, отправленные в чатах аудиозаписи и музыкальные группы, которые ты упоминаешь в переписке.",
                "Tracks from your Telegram profile, liked songs in the iOSgram player, audio files sent in chats, and bands you mention in messages appear here automatically."));
            headCard.addView(desc, LayoutHelper.createLinear(-1, -2, 0, 6, 0, 0));
            addCard(host, headCard);
            return;
        }

        // Active source summary capsules
        final List<String> srcBadges = mus.activeSourceLabels(ru);
        if (!srcBadges.isEmpty()) {
            final HorizontalScrollView hs = new HorizontalScrollView(ctx);
            hs.setHorizontalScrollBarEnabled(false);
            final LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (String b : srcBadges) {
                final TextView chip = label(ctx, 12f, IosFonts.semibold(), pal.accentIce);
                chip.setText(b);
                chip.setPadding(dp(11), dp(6), dp(11), dp(6));
                final GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(13));
                bg.setColor(pal.accentIceSoftBg);
                chip.setBackground(bg);
                row.addView(chip, LayoutHelper.createLinear(-2, -2, 0, 4, 7, 0));
            }
            hs.addView(row);
            headCard.addView(hs, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));
        }

        // Top Genres right inside the header card if resolved!
        if (!mus.topGenres.isEmpty()) {
            addHairlineDivider(ctx, headCard);
            addSectionTitleInCard(ctx, headCard, t("Любимые жанры", "Top Genres"));
            for (int i = 0; i < mus.topGenres.size(); i++) {
                final IosgramWrappedMusic.GenreRank gr = mus.topGenres.get(i);
                addShareBar(ctx, headCard, gr.genre, gr.sharePercent, 100,
                    i == 0 ? pal.accentGold : (i == 1 ? pal.accentPine : pal.accentIce));
            }
        }
        addCard(host, headCard);

        final boolean maskMusicQuiz = isReserved(IosgramWrappedEngine.FactKey.TOP_MUSIC_ITEM);
        final boolean quizAsksMentionCount = maskMusicQuiz && !mus.mentionedArtists.isEmpty()
            && mus.mentionedArtists.get(0).mentionCount >= 4;
        final boolean maskTr1 = maskMusicQuiz && !quizAsksMentionCount;
        final String secretTopTrackKey = (!mus.topTracks.isEmpty()) ? mus.topTracks.get(0).key : "";

        // Hero Artist Portrait Strip (real artist photos via Deezer / iTunes / CoverCache!)
        {
            final LinkedHashSet<String> seenArtists = new LinkedHashSet<>();
            final List<String[]> artistCards = new ArrayList<>();
            for (IosgramWrappedMusic.MentionedArtist ma : mus.mentionedArtists) {
                if (TextUtils.isEmpty(ma.artist)) continue;
                final String norm = ma.artist.trim().toLowerCase(Locale.ROOT);
                if (seenArtists.add(norm)) {
                    final String sub = (quizAsksMentionCount && artistCards.isEmpty())
                        ? t("В викторине", "In Quiz")
                        : ma.shortCountLabel(ru);
                    artistCards.add(new String[]{ma.artist, sub});
                }
                if (artistCards.size() >= 8) break;
            }
            if (artistCards.size() < 8) {
                for (IosgramWrappedMusic.ArtistRank ar : mus.topArtists) {
                    if (TextUtils.isEmpty(ar.artist)
                        || "Неизвестный исполнитель".equalsIgnoreCase(ar.artist)
                        || "Unknown Artist".equalsIgnoreCase(ar.artist)) {
                        continue;
                    }
                    final String norm = ar.artist.trim().toLowerCase(Locale.ROOT);
                    if (seenArtists.add(norm)) {
                        artistCards.add(new String[]{ar.artist, ar.uniqueTracks + (ru ? " тр." : " tr.")});
                    }
                    if (artistCards.size() >= 8) break;
                }
            }
            if (!artistCards.isEmpty()) {
                final LinearLayout heroArtCard = makeFrostedCard(ctx);
                addSectionTitleInCard(ctx, heroArtCard, t("🎤  Твои исполнители и группы", "🎤  Your Artists & Bands"));
                final HorizontalScrollView ahs = new HorizontalScrollView(ctx);
                ahs.setHorizontalScrollBarEnabled(false);
                final LinearLayout aRow = new LinearLayout(ctx);
                aRow.setOrientation(LinearLayout.HORIZONTAL);
                for (int i = 0; i < artistCards.size(); i++) {
                    final String[] item = artistCards.get(i);
                    final LinearLayout col = new LinearLayout(ctx);
                    col.setOrientation(LinearLayout.VERTICAL);
                    col.setGravity(Gravity.CENTER_HORIZONTAL);
                    col.setPadding(dp(4), dp(4), dp(4), dp(2));

                    final int ring = (i == 0) ? pal.accentGold : (i == 1 ? pal.accentPine : 0);
                    col.addView(IosgramWrappedArtLoader.makeArtistAvatar(ctx, account, item[0], 60, ring),
                        LayoutHelper.createLinear(60, 60));

                    final TextView an = label(ctx, 12.5f, IosFonts.semibold(), pal.textPrimary);
                    an.setText(item[0]);
                    an.setSingleLine(true);
                    an.setEllipsize(TextUtils.TruncateAt.END);
                    an.setGravity(Gravity.CENTER);
                    an.setMaxWidth(dp(82));
                    col.addView(an, LayoutHelper.createLinear(-2, -2, 0, 6, 0, 0));

                    final TextView asub = label(ctx, 11f, IosFonts.medium(), i == 0 ? pal.accentGold : pal.textMuted);
                    asub.setText(item[1]);
                    asub.setSingleLine(true);
                    asub.setEllipsize(TextUtils.TruncateAt.END);
                    asub.setGravity(Gravity.CENTER);
                    asub.setMaxWidth(dp(82));
                    col.addView(asub, LayoutHelper.createLinear(-2, -2, 0, 1, 0, 0));

                    aRow.addView(col, LayoutHelper.createLinear(86, -2, 0, 0, 6, 0));
                }
                ahs.addView(aRow);
                heroArtCard.addView(ahs, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
                addCard(host, heroArtCard);
            }
        }

        // 1. Profile & Liked Tracks Card (separate from Chat-Sent Audio!)
        if (!mus.profileAndLikedTracks.isEmpty()) {
            final LinearLayout profCard = makeFrostedCard(ctx);
            addSectionTitleInCard(ctx, profCard, t("❤️  В профиле и Любимых", "❤️  Profile & Liked Tracks"));
            for (int i = 0; i < Math.min(6, mus.profileAndLikedTracks.size()); i++) {
                if (i > 0) addHairlineDivider(ctx, profCard);
                final IosgramWrappedMusic.TrackRank tr = mus.profileAndLikedTracks.get(i);
                if (maskTr1 && tr.key.equals(secretTopTrackKey)) {
                    addSecretVaultRow(ctx, profCard, t("Главный трек скрыт до вопроса в викторине", "#1 Track saved for Quiz"));
                } else {
                    addMusicTrackRow(ctx, profCard, i + 1, tr, ru);
                }
            }
            addCard(host, profCard);
        }

        // 2. Player Rotation Card (if distinct plays in iOSgram player exist)
        if (!mus.playerTracks.isEmpty()) {
            final LinearLayout plCard = makeFrostedCard(ctx);
            addSectionTitleInCard(ctx, plCard, t("🔁  На повторе в плеере iOSgram", "🔁  Most Played in iOSgram"));
            for (int i = 0; i < Math.min(5, mus.playerTracks.size()); i++) {
                if (i > 0) addHairlineDivider(ctx, plCard);
                final IosgramWrappedMusic.TrackRank tr = mus.playerTracks.get(i);
                if (maskTr1 && tr.key.equals(secretTopTrackKey)) {
                    addSecretVaultRow(ctx, plCard, t("Трек #1 скрыт до викторины", "#1 Track saved for Quiz"));
                } else {
                    addMusicTrackRow(ctx, plCard, i + 1, tr, ru);
                }
            }
            addCard(host, plCard);
        }

        if (!mus.lifetimePlayerTracks.isEmpty()) {
            final LinearLayout lifetimeCard = makeFrostedCard(ctx);
            addSectionTitleInCard(ctx, lifetimeCard, t("📼  Снимок плеера за всё время", "📼  All-time Player Snapshot"));
            addSubtitle(ctx, lifetimeCard, t(
                "Бездатные запуски после вычета всех датированных прослушиваний. Не участвуют в рейтинге и месяцах этого периода.",
                "Undated plays after subtracting every dated listen. Excluded from this period’s ranking and monthly history."));
            for (int i = 0; i < Math.min(3, mus.lifetimePlayerTracks.size()); i++) {
                if (i > 0) addHairlineDivider(ctx, lifetimeCard);
                addMusicTrackRow(ctx, lifetimeCard, i + 1, mus.lifetimePlayerTracks.get(i), ru);
            }
            addCard(host, lifetimeCard);
        }

        // 3. Tracks Shared in Chats Card
        if (!mus.sharedChatTracks.isEmpty()) {
            final LinearLayout chCard = makeFrostedCard(ctx);
            addSectionTitleInCard(ctx, chCard, t("📤  Отправлено в чатах", "📤  Shared in Chats"));
            for (int i = 0; i < Math.min(6, mus.sharedChatTracks.size()); i++) {
                if (i > 0) addHairlineDivider(ctx, chCard);
                final IosgramWrappedMusic.TrackRank tr = mus.sharedChatTracks.get(i);
                if (maskTr1 && tr.key.equals(secretTopTrackKey) && mus.profileAndLikedTracks.isEmpty()) {
                    addSecretVaultRow(ctx, chCard, t("Трек #1 скрыт до викторины", "#1 Track saved for Quiz"));
                } else {
                    addMusicTrackRow(ctx, chCard, i + 1, tr, ru);
                }
            }
            addCard(host, chCard);
        }

        // 4. Bands & Artists Mentioned in Text Messages (with circular real artist avatars!)
        if (!mus.mentionedArtists.isEmpty()) {
            final LinearLayout mCard = makeFrostedCard(ctx);
            addSectionTitleInCard(ctx, mCard, t("🎸  Упоминания исполнителей в сообщениях", "🎸  Artists Mentioned in Messages"));
            for (int i = 0; i < Math.min(8, mus.mentionedArtists.size()); i++) {
                if (i > 0) addHairlineDivider(ctx, mCard);
                final IosgramWrappedMusic.MentionedArtist ma = mus.mentionedArtists.get(i);
                final LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(5), 0, dp(5));

                row.addView(IosgramWrappedArtLoader.makeArtistAvatar(ctx, account, ma.artist, 40, i == 0 ? pal.accentGold : 0),
                    LayoutHelper.createLinear(40, 40, 0, 0, 11, 0));

                final LinearLayout left = new LinearLayout(ctx);
                left.setOrientation(LinearLayout.VERTICAL);
                final TextView nm = label(ctx, 14.5f, IosFonts.bold(), pal.textPrimary);
                nm.setText((i + 1) + ". " + ma.artist);
                left.addView(nm, LayoutHelper.createLinear(-1, -2));
                if (!TextUtils.isEmpty(ma.genre)) {
                    final TextView gn = label(ctx, 12f, IosFonts.regular(), pal.textMuted);
                    gn.setText(ma.genre);
                    left.addView(gn, LayoutHelper.createLinear(-1, -2, 0, 1, 0, 0));
                }
                row.addView(left, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));

                final TextView cnt = label(ctx, 13f, IosFonts.semibold(), pal.accentGold);
                cnt.setText((quizAsksMentionCount && i == 0) ? t("🔒 В викторине", "🔒 In Quiz") : ma.countLabel(ru));
                row.addView(cnt, LayoutHelper.createLinear(-2, -2));
                mCard.addView(row, LayoutHelper.createLinear(-1, -2));
            }
            addCard(host, mCard);
        }

        // 5. Top Artists across library (with circular real artist avatars!)
        if (!mus.topArtists.isEmpty()) {
            final LinearLayout arCard = makeFrostedCard(ctx);
            addSectionTitleInCard(ctx, arCard, t("💿  Главные исполнители медиатеки", "💿  Top Artists in Library"));
            for (int i = 0; i < Math.min(5, mus.topArtists.size()); i++) {
                if (i > 0) addHairlineDivider(ctx, arCard);
                final IosgramWrappedMusic.ArtistRank ar = mus.topArtists.get(i);
                final LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(4), 0, dp(4));

                row.addView(IosgramWrappedArtLoader.makeArtistAvatar(ctx, account, ar.artist, 38, i == 0 ? pal.accentPine : 0),
                    LayoutHelper.createLinear(38, 38, 0, 0, 10, 0));

                final TextView nm = label(ctx, 14f, IosFonts.semibold(), pal.textPrimary);
                nm.setText((i + 1) + ". " + ar.artist);
                nm.setSingleLine(true);
                nm.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(nm, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));

                final TextView rt = label(ctx, 12.8f, IosFonts.medium(), pal.textSecondary);
                rt.setText(ar.uniqueTracks + (ru ? " тр., " : " tr., ") + IosgramWrappedMusic.sourceBadge(ar.primarySource, ru));
                row.addView(rt, LayoutHelper.createLinear(-2, -2));
                arCard.addView(row, LayoutHelper.createLinear(-1, -2));
            }
            addCard(host, arCard);
        }

        // 6. Seasonal taste shifts if multi-month dated history exists
        if (mus.hasDatedMonthlyHistory && !mus.tasteShifts.isEmpty()) {
            final LinearLayout shCard = makeFrostedCard(ctx);
            addSectionTitleInCard(ctx, shCard, t("Музыка по сезонам", "Music by Season"));
            for (int i = 0; i < mus.tasteShifts.size(); i++) {
                if (i > 0) addHairlineDivider(ctx, shCard);
                final IosgramWrappedMusic.MusicPeriodShift sh = mus.tasteShifts.get(i);
                final String detail = sh.topArtistOrTrack + (!sh.topGenre.isEmpty() ? (" — " + sh.topGenre) : "");
                addSimpleKeyValue(ctx, shCard, sh.periodLabel(ru), detail);
            }
            addCard(host, shCard);
        }
    }

    // ===========================================================================================
    // STEP 5 — Interactive 10–15 Question Quiz
    // ===========================================================================================

    private void buildStep5Quiz(Context ctx, LinearLayout host) {
        final boolean ru = IosgramConfig.isRussian();
        final LinearLayout qCard = makeFrostedCard(ctx);

        if (quizSession == null || quizSession.size() == 0) {
            final boolean waitingForSync = store != null && store.isSyncing();
            addSmallLabel(ctx, qCard, t("Викторина", "Quiz"), pal.accentGold);
            addHeroTitle(ctx, qCard, waitingForSync ? t("Подготавливаем вопросы", "Preparing Questions")
                : t("Пока недостаточно данных", "Not enough data yet"));
            addSubtitle(ctx, qCard, waitingForSync
                ? t("Как только синхронизация соберёт факты за год, здесь появятся персональные вопросы.",
                    "Personalized questions will appear as soon as background sync finishes indexing your facts.")
                : t("Нужно больше отправленных сообщений, реакций в каналах или датированной музыкальной истории. Факты не выдумываются.",
                    "More sent messages, channel reactions, or dated music history are needed. Facts are never invented."));
            addCard(host, qCard);
            return;
        }

        if (quizSession.isFinished()) {
            buildQuizCompletedSummary(ctx, qCard, ru);
            addCard(host, qCard);
            return;
        }

        final int qIdx = quizSession.getCurrentIndex();
        final int totalQ = quizSession.size();
        final IosgramWrappedEngine.QuizItem q = quizSession.getCurrentQuestion();
        final boolean resolved = quizSession.isQuestionResolved(qIdx);
        final int remAttempts = quizSession.getRemainingAttempts(qIdx);
        final IosgramWrappedEngine.AttemptOutcome outcome = quizSession.getOutcome(qIdx);

        final LinearLayout headRow = new LinearLayout(ctx);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);

        final TextView qCounter = label(ctx, 12.5f, IosFonts.semibold(), pal.accentGold);
        qCounter.setText((ru ? "Вопрос " : "Question ") + (qIdx + 1) + " / " + totalQ + "   " + q.categoryBadge);
        headRow.addView(qCounter, LayoutHelper.createLinear(0, -2, 1f));

        final TextView attPill = label(ctx, 11.5f, IosFonts.semibold(),
            remAttempts == 1 && !resolved ? pal.accentCoral : pal.accentPine);
        attPill.setText(resolved
            ? (ru ? ("Верно: " + quizSession.getTotalSolvedCount() + "/" + totalQ) : ("Score: " + quizSession.getTotalSolvedCount() + "/" + totalQ))
            : (ru ? ("Попыток: " + remAttempts) : ("Tries: " + remAttempts)));
        attPill.setPadding(dp(10), dp(4), dp(10), dp(4));
        final GradientDrawable attBg = new GradientDrawable();
        attBg.setCornerRadius(dp(10));
        attBg.setColor(remAttempts == 1 && !resolved ? pal.accentCoralSoftBg : pal.accentPineSoftBg);
        attPill.setBackground(attBg);
        headRow.addView(attPill, LayoutHelper.createLinear(-2, -2));
        qCard.addView(headRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));

        final TextView promptTv = label(ctx, 19.5f, IosFonts.bold(), pal.textPrimary);
        promptTv.setLineSpacing(dp(2.5f), 1f);
        promptTv.setText(Emoji.replaceEmoji(q.prompt, promptTv.getPaint().getFontMetricsInt(), false));
        qCard.addView(promptTv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));

        if (outcome == IosgramWrappedEngine.AttemptOutcome.RETRY_AVAILABLE) {
            final TextView rt = label(ctx, 13f, IosFonts.medium(), pal.accentCoral);
            rt.setText(t("Мимо с первого раза — есть ещё одна попытка среди оставшихся вариантов.",
                "Not quite — you have one more try among the remaining options."));
            qCard.addView(rt, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
        }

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
            obg.setCornerRadius(dp(16));
            String trailingMark = "";

            if (resolved) {
                if (isCorr) {
                    obg.setColor(pal.accentPineSoftBg);
                    obg.setStroke(Math.max(1, dp(1.3f)), pal.accentPine);
                    trailingMark = "✓";
                } else if (triedWrong || quizSession.getFinalChosenIndex(qIdx) == i) {
                    obg.setColor(pal.accentCoralSoftBg);
                    obg.setStroke(Math.max(1, dp(1.0f)), pal.accentCoral);
                    trailingMark = "✕";
                } else {
                    obg.setColor(pal.pillTint);
                    optRow.setAlpha(0.55f);
                }
            } else if (triedWrong) {
                obg.setColor(pal.accentCoralSoftBg);
                obg.setStroke(Math.max(1, dp(1.0f)), pal.accentCoral);
                optRow.setAlpha(0.65f);
                trailingMark = "✕";
            } else {
                obg.setColor(pal.pillTint);
                obg.setStroke(Math.max(1, dp(0.75f)), pal.cardSpecularRim);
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
            optTxt.setIncludeFontPadding(true);
            optTxt.setText(Emoji.replaceEmoji(q.options[i], optTxt.getPaint().getFontMetricsInt(), false));
            optRow.addView(optTxt, LayoutHelper.createLinear(0, -2, 1f));

            if (!trailingMark.isEmpty()) {
                final TextView mk = label(ctx, 15f, IosFonts.bold(), isCorr ? pal.accentPine : pal.accentCoral);
                mk.setText(trailingMark);
                optRow.addView(mk, LayoutHelper.createLinear(-2, -2, 8, 0, 0, 0));
            }

            if (!resolved && !triedWrong) {
                attachSpringPress(optRow);
                optRow.setOnClickListener(v -> {
                    final IosgramWrappedEngine.AttemptOutcome res = quizSession.submitAnswer(optIdx);
                    v.performHapticFeedback(
                        (res == IosgramWrappedEngine.AttemptOutcome.CORRECT_FIRST_TRY || res == IosgramWrappedEngine.AttemptOutcome.CORRECT_SECOND_TRY)
                            ? HapticFeedbackConstants.LONG_PRESS
                            : HapticFeedbackConstants.KEYBOARD_TAP);
                    renderStoryStep(false);
                });
            }
            qCard.addView(optRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        }

        if (resolved) {
            addHairlineDivider(ctx, qCard);
            final String verdictHead;
            if (outcome == IosgramWrappedEngine.AttemptOutcome.CORRECT_FIRST_TRY) {
                verdictHead = t("Точно с первой попытки", "Right on the first try");
            } else if (outcome == IosgramWrappedEngine.AttemptOutcome.CORRECT_SECOND_TRY) {
                verdictHead = t("Верно со второй попытки", "Got it on the second try");
            } else {
                verdictHead = t("Правильный ответ: ", "Answer: ") + q.canonicalAnswer;
            }
            final TextView head = label(ctx, 14.5f, IosFonts.bold(), pal.textPrimary);
            head.setText(Emoji.replaceEmoji(verdictHead, head.getPaint().getFontMetricsInt(), false));
            qCard.addView(head, LayoutHelper.createLinear(-1, -2));

            final TextView body = label(ctx, 13.5f, IosFonts.regular(), pal.textSecondary);
            body.setLineSpacing(dp(2f), 1f);
            body.setText(Emoji.replaceEmoji(q.explanation, body.getPaint().getFontMetricsInt(), false));
            qCard.addView(body, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 4));

            final TextView src = label(ctx, 11.5f, IosFonts.medium(), pal.textMuted);
            src.setText(q.sourceLabel);
            qCard.addView(src, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

            final boolean isLastQ = (qIdx + 1 >= totalQ);
            qCard.addView(makeActionButton(ctx,
                isLastQ ? t("Итог викторины", "See Results")
                        : t("Следующий вопрос", "Next Question"),
                true, () -> {
                    quizSession.advanceToNext();
                    renderStoryStep(true);
                }), LayoutHelper.createLinear(-1, 46, 0, 0, 0, 6));
        }

        final LinearLayout utilRow = new LinearLayout(ctx);
        utilRow.setOrientation(LinearLayout.HORIZONTAL);
        utilRow.setGravity(Gravity.CENTER);
        if (qIdx > 0) {
            utilRow.addView(makeMiniLinkBtn(ctx, t("Назад", "Prev"), () -> {
                quizSession.goBackQuestion();
                renderStoryStep(false);
            }), LayoutHelper.createLinear(-2, -2, 0, 0, 14, 0));
        }
        utilRow.addView(makeMiniLinkBtn(ctx, t("Заново", "Restart"), () -> {
            quizSession.rebuild(System.currentTimeMillis());
            renderStoryStep(true);
        }), LayoutHelper.createLinear(-2, -2, 0, 0, 14, 0));
        utilRow.addView(makeMiniLinkBtn(ctx, t("Пропустить", "Skip"), () -> {
            quizSession.skip();
            goNextStep();
        }), LayoutHelper.createLinear(-2, -2));
        qCard.addView(utilRow, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));
        addCard(host, qCard);
    }

    private void buildQuizCompletedSummary(Context ctx, LinearLayout card, boolean ru) {
        addSmallLabel(ctx, card, t("Итог викторины", "Quiz Complete"), pal.accentGold);

        if (quizSession.isSkipped()) {
            addHeroTitle(ctx, card, t("Секретные места открыты", "Hidden #1 Stats Unlocked"));
            addSubtitle(ctx, card, t("Теперь все первые строчки видны на предыдущих экранах и на финальной открытке.",
                "All #1 records are now visible across your overview cards and final postcard."));
        } else {
            final int solved = quizSession.getTotalSolvedCount();
            final int total = quizSession.size();
            final int pct = quizSession.getSolvedPercent();

            addHeroTitle(ctx, card, solved + " " + t("из", "of") + " " + total + "  (" + pct + "%)");
            addSubtitle(ctx, card, quizSession.rankTitle(ru));
            addHairlineDivider(ctx, card);
            addSimpleKeyValue(ctx, card, t("Угадано с первой попытки", "First-try answers"), String.valueOf(quizSession.getFirstTryCorrectCount()));
            addSimpleKeyValue(ctx, card, t("Со второй попытки", "Second-try answers"), String.valueOf(quizSession.getSecondTryCorrectCount()));
        }

        card.addView(makeActionButton(ctx, t("Смотреть прогнозы", "Open Forecasts"), true, this::goNextStep),
            LayoutHelper.createLinear(-1, 46, 0, 12, 0, 8));
        card.addView(makeActionButton(ctx, t("Пройти ещё раз", "Play Again"), false, () -> {
            quizSession.rebuild(System.currentTimeMillis());
            renderStoryStep(true);
        }), LayoutHelper.createLinear(-1, 44));
    }

    // ===========================================================================================
    // STEP 6 — Personal, Non-Generic Predictions for Next Year
    // ===========================================================================================

    // ===========================================================================================
    // STEP 6 — Visual Fun Facts & Real-World Comparisons ("Интересные факты")
    // ===========================================================================================

    private void buildStep6FunFacts(Context ctx, LinearLayout host) {
        final LinearLayout introCard = makeFrostedCard(ctx);
        addSmallLabel(ctx, introCard, t("✨  НАГЛЯДНЫЕ СРАВНЕНИЯ", "✨  FUN FACTS & SCALE"), pal.accentGold);
        addHeroTitle(ctx, introCard, t("Твой год в книгах, башнях и километрах", "Your Year in Books, Towers & Kilometers"));
        addSubtitle(ctx, introCard, t("Что получится, если перевести все твои сообщения, слова и эмоции в осязаемые вещи реального мира.",
            "What happens when we translate your messages, words, and late nights into tangible real-world objects."));
        addCard(host, introCard);

        if (funFactsBundle != null && !funFactsBundle.visualCards.isEmpty()) {
            int idxColor = 0;
            for (IosgramWrappedEngine.VisualFactCard vf : funFactsBundle.visualCards) {
                final int accent = pickFactAccent(idxColor);
                final int softBg = pickFactSoftBg(idxColor);
                idxColor++;

                final LinearLayout fCard = makeFrostedCard(ctx);

                // Top header row: circular Apple emoji medallion + badge + title
                final LinearLayout topRow = new LinearLayout(ctx);
                topRow.setOrientation(LinearLayout.HORIZONTAL);
                topRow.setGravity(Gravity.CENTER_VERTICAL);
                topRow.setClipChildren(false);
                topRow.setClipToPadding(false);
                topRow.addView(makeEmojiMedallion(ctx, vf.emoji, 42, softBg),
                    LayoutHelper.createLinear(42, 42, 0, 0, 12, 0));

                final LinearLayout metaCol = new LinearLayout(ctx);
                metaCol.setOrientation(LinearLayout.VERTICAL);
                final TextView bdg = label(ctx, 11f, IosFonts.semibold(), accent);
                bdg.setText(vf.badge);
                metaCol.addView(bdg, LayoutHelper.createLinear(-1, -2));

                final TextView subTitle = label(ctx, 13.5f, IosFonts.medium(), pal.textSecondary);
                subTitle.setText(vf.title);
                subTitle.setSingleLine(true);
                subTitle.setEllipsize(TextUtils.TruncateAt.END);
                metaCol.addView(subTitle, LayoutHelper.createLinear(-1, -2, 0, 1, 0, 0));
                topRow.addView(metaCol, LayoutHelper.createLinear(0, -2, 1f));
                fCard.addView(topRow, LayoutHelper.createLinear(-1, -2));

                // Big punchy hero comparison figure (e.g. "0,30 «Войны и мира»")
                final TextView heroTv = label(ctx, 23f, IosFonts.bold(), pal.textPrimary);
                heroTv.setIncludeFontPadding(true);
                heroTv.setText(Emoji.replaceEmoji(vf.heroValue, heroTv.getPaint().getFontMetricsInt(), false));
                fCard.addView(heroTv, LayoutHelper.createLinear(-1, -2, 0, 10, 0, 6));

                // Custom visual infographic widget
                fCard.addView(makeFactVisualWidget(ctx, vf, accent),
                    LayoutHelper.createLinear(-1, -2, 0, 2, 0, 6));

                // Scale captions under the visual bar if present
                if (!TextUtils.isEmpty(vf.leftCaption) || !TextUtils.isEmpty(vf.rightCaption)) {
                    final LinearLayout capRow = new LinearLayout(ctx);
                    capRow.setOrientation(LinearLayout.HORIZONTAL);
                    final TextView lc = label(ctx, 11.5f, IosFonts.semibold(), accent);
                    lc.setText(vf.leftCaption);
                    capRow.addView(lc, LayoutHelper.createLinear(0, -2, 1f));
                    if (!TextUtils.isEmpty(vf.rightCaption)) {
                        final TextView rc = label(ctx, 11.5f, IosFonts.medium(), pal.textMuted);
                        rc.setText(vf.rightCaption);
                        capRow.addView(rc, LayoutHelper.createLinear(-2, -2));
                    }
                    fCard.addView(capRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
                }

                // Story-like comparison explanation with Apple emojis
                final TextView desc = label(ctx, 13.8f, IosFonts.regular(), pal.textSecondary);
                desc.setLineSpacing(dp(2.5f), 1f);
                desc.setIncludeFontPadding(true);
                desc.setText(Emoji.replaceEmoji(vf.description, desc.getPaint().getFontMetricsInt(), false));
                fCard.addView(desc, LayoutHelper.createLinear(-1, -2));

                addCard(host, fCard);
            }
        }

        // Interactive Rotating Extra Curiosities Deck
        if (funFactsBundle != null && !funFactsBundle.extraDeck.isEmpty()) {
            final int total = funFactsBundle.extraDeck.size();
            final int idx = Math.floorMod(playfulCardCursor, total);
            final IosgramWrappedEngine.MiniCuriosity mc = funFactsBundle.extraDeck.get(idx);

            final LinearLayout funCard = makeFrostedCard(ctx);
            final LinearLayout headRow = new LinearLayout(ctx);
            headRow.setOrientation(LinearLayout.HORIZONTAL);
            headRow.setGravity(Gravity.CENTER_VERTICAL);
            headRow.setClipChildren(false);
            headRow.setClipToPadding(false);
            headRow.addView(makeEmojiMedallion(ctx, mc.emoji, 38, pal.accentGoldSoftBg),
                LayoutHelper.createLinear(38, 38, 0, 0, 10, 0));

            final TextView badgeTv = label(ctx, 11.5f, IosFonts.semibold(), pal.accentGold);
            badgeTv.setText(mc.badge + "   " + (idx + 1) + " / " + total);
            headRow.addView(badgeTv, LayoutHelper.createLinear(0, -2, 1f));
            funCard.addView(headRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));

            final TextView title = label(ctx, 18f, IosFonts.bold(), pal.textPrimary);
            title.setIncludeFontPadding(true);
            title.setText(Emoji.replaceEmoji(mc.headline, title.getPaint().getFontMetricsInt(), false));
            funCard.addView(title, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 5));

            final TextView body = label(ctx, 14f, IosFonts.regular(), pal.textSecondary);
            body.setLineSpacing(dp(2.5f), 1f);
            body.setIncludeFontPadding(true);
            body.setText(Emoji.replaceEmoji(mc.body, body.getPaint().getFontMetricsInt(), false));
            funCard.addView(body, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

            funCard.addView(makeActionButton(ctx, t("🎲  Ещё интересный факт", "🎲  Another Fun Fact"), false, () -> {
                playfulCardCursor++;
                renderStoryStep(false);
            }), LayoutHelper.createLinear(-1, 44));
            addCard(host, funCard);
        }
    }

    private int pickFactAccent(int idx) {
        switch (idx % 4) {
            case 0: return pal.accentGold;
            case 1: return pal.accentPine;
            case 2: return pal.accentIce;
            default: return pal.accentCoral;
        }
    }

    private int pickFactSoftBg(int idx) {
        switch (idx % 4) {
            case 0: return pal.accentGoldSoftBg;
            case 1: return pal.accentPineSoftBg;
            case 2: return pal.accentIceSoftBg;
            default: return pal.accentGoldSoftBg;
        }
    }

    private View makeFactVisualWidget(Context ctx, IosgramWrappedEngine.VisualFactCard vf, int accent) {
        if (vf.visualKind == IosgramWrappedEngine.FactVisualKind.EMOTION_SPECTRUM && vf.segmentValues != null) {
            final LinearLayout wrap = new LinearLayout(ctx);
            wrap.setOrientation(LinearLayout.VERTICAL);

            final LinearLayout bar = new LinearLayout(ctx);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            int sum = 0;
            for (int v : vf.segmentValues) sum += Math.max(1, v);
            final int[] segColors = {pal.accentIce, pal.accentCoral, pal.accentGold, pal.accentPine};
            for (int i = 0; i < vf.segmentValues.length; i++) {
                final float weight = Math.max(0.06f, (float) vf.segmentValues[i] / Math.max(1, sum));
                final View seg = new View(ctx);
                final GradientDrawable gd = new GradientDrawable();
                gd.setCornerRadius(dp(5f));
                gd.setColor(segColors[i % segColors.length]);
                seg.setBackground(gd);
                bar.addView(seg, new LinearLayout.LayoutParams(0, dp(10), weight));
                if (i + 1 < vf.segmentValues.length) {
                    bar.addView(new View(ctx), new LinearLayout.LayoutParams(dp(4), dp(10)));
                }
            }
            wrap.addView(bar, LayoutHelper.createLinear(-1, 10, 0, 2, 0, 8));

            if (vf.segmentLabels != null) {
                final HorizontalScrollView hs = new HorizontalScrollView(ctx);
                hs.setHorizontalScrollBarEnabled(false);
                final LinearLayout chips = new LinearLayout(ctx);
                chips.setOrientation(LinearLayout.HORIZONTAL);
                for (int i = 0; i < vf.segmentLabels.length; i++) {
                    final TextView ch = label(ctx, 12f, IosFonts.semibold(), pal.textPrimary);
                    ch.setIncludeFontPadding(true);
                    ch.setText(Emoji.replaceEmoji(vf.segmentLabels[i], ch.getPaint().getFontMetricsInt(), false));
                    ch.setPadding(dp(10), dp(5), dp(10), dp(5));
                    ch.setBackground(buildLiquidCapsuleDrawable(ch, 12));
                    chips.addView(ch, LayoutHelper.createLinear(-2, -2, 0, 0, 6, 0));
                }
                hs.addView(chips);
                wrap.addView(hs, LayoutHelper.createLinear(-1, -2));
            }
            return wrap;
        }

        final int heightDp = (vf.visualKind == IosgramWrappedEngine.FactVisualKind.LANDMARK_TOWER) ? 74
            : (vf.visualKind == IosgramWrappedEngine.FactVisualKind.BOOK_VOLUMES ? 56 : 44);
        final FactIllustrationView iv = new FactIllustrationView(ctx, vf, accent);
        iv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));
        return iv;
    }

    private final class FactIllustrationView extends View {
        private final IosgramWrappedEngine.VisualFactCard vf;
        private final int accent;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path towerPath = new Path();

        FactIllustrationView(Context ctx, IosgramWrappedEngine.VisualFactCard vf, int accent) {
            super(ctx);
            this.vf = vf;
            this.accent = accent;
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(Math.max(1f, dp(1f)));
            linePaint.setPathEffect(new DashPathEffect(new float[]{dp(4), dp(4)}, 0));
            textPaint.setTypeface(IosFonts.bold());
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        @Override
        protected void onDraw(Canvas c) {
            final int w = getWidth();
            final int h = getHeight();
            if (w <= 0 || h <= 0) return;

            trackPaint.setColor(pal.barTrack);
            linePaint.setColor(pal.divider);

            switch (vf.visualKind) {
                case BOOK_VOLUMES: {
                    final int vols = 4;
                    final float gap = dp(8);
                    final float vw = (w - gap * (vols - 1)) / vols;
                    final float vh = h - dp(8);
                    final float top = dp(4);
                    final String[] rom = {"ТОМ I", "ТОМ II", "ТОМ III", "ТОМ IV"};
                    for (int i = 0; i < vols; i++) {
                        final float l = i * (vw + gap);
                        rect.set(l, top, l + vw, top + vh);
                        c.drawRoundRect(rect, dp(9), dp(9), trackPaint);

                        final float volStart = i * 0.25f;
                        final float localFill = Math.max(0f, Math.min(1f, (vf.progress01 - volStart) / 0.25f));
                        if (localFill > 0f) {
                            c.save();
                            c.clipRect(l, top, l + vw * localFill, top + vh);
                            fillPaint.setColor(accent);
                            c.drawRoundRect(rect, dp(9), dp(9), fillPaint);
                            c.restore();
                        }
                        // Book spine crease & Roman numeral label
                        fillPaint.setColor(0x26FFFFFF);
                        c.drawRect(l + dp(7), top + dp(5), l + dp(8.5f), top + vh - dp(5), fillPaint);
                        textPaint.setTextSize(dp(10.5f));
                        textPaint.setColor(localFill > 0.45f ? (darkTheme ? 0xFF0A1420 : 0xFFFFFFFF) : pal.textSecondary);
                        final float ty = top + vh * 0.5f - (textPaint.descent() + textPaint.ascent()) * 0.5f;
                        c.drawText(rom[i], l + vw * 0.53f, ty, textPaint);
                    }
                    break;
                }
                case LANDMARK_TOWER: {
                    final float baseLine = h - dp(6);
                    c.drawLine(0, baseLine, w, baseLine, linePaint);
                    c.drawLine(0, dp(10), w, dp(10), linePaint);

                    final float maxBarH = baseLine - dp(12);
                    final float userH = Math.max(dp(12), maxBarH * vf.progress01);

                    // Left: User's printed chat roll column with horizontal paper lines
                    final float rollW = Math.min(dp(72), w * 0.28f);
                    final float rollL = w * 0.18f;
                    rect.set(rollL, baseLine - userH, rollL + rollW, baseLine);
                    fillPaint.setColor(accent);
                    c.drawRoundRect(rect, dp(8), dp(8), fillPaint);
                    fillPaint.setColor(0x36FFFFFF);
                    for (float py = baseLine - dp(7); py > baseLine - userH + dp(6); py -= dp(6)) {
                        c.drawRect(rollL + dp(8), py, rollL + rollW - dp(8), py + dp(1.4f), fillPaint);
                    }

                    // Right: Stepped architectural landmark tower silhouette
                    final float twCenter = w * 0.72f;
                    final float twBaseW = Math.min(dp(64), w * 0.24f);
                    final float twTop = baseLine - maxBarH;
                    towerPath.reset();
                    towerPath.moveTo(twCenter - twBaseW * 0.5f, baseLine);
                    towerPath.lineTo(twCenter - twBaseW * 0.30f, twTop + maxBarH * 0.45f);
                    towerPath.lineTo(twCenter - twBaseW * 0.14f, twTop + maxBarH * 0.18f);
                    towerPath.lineTo(twCenter, twTop);
                    towerPath.lineTo(twCenter + twBaseW * 0.14f, twTop + maxBarH * 0.18f);
                    towerPath.lineTo(twCenter + twBaseW * 0.30f, twTop + maxBarH * 0.45f);
                    towerPath.lineTo(twCenter + twBaseW * 0.5f, baseLine);
                    towerPath.close();
                    fillPaint.setColor(pal.pillActiveBg);
                    c.drawPath(towerPath, fillPaint);
                    break;
                }
                case KEYBOARD_TRACK: {
                    final float cy = h * 0.5f;
                    final float th = dp(12);
                    final float pad = dp(8);
                    final float usableW = w - pad * 2;
                    rect.set(pad, cy - th * 0.5f, w - pad, cy + th * 0.5f);
                    c.drawRoundRect(rect, th * 0.5f, th * 0.5f, trackPaint);

                    final float fillEnd = pad + Math.max(th, usableW * vf.progress01);
                    rect.set(pad, cy - th * 0.5f, fillEnd, cy + th * 0.5f);
                    fillPaint.setColor(accent);
                    c.drawRoundRect(rect, th * 0.5f, th * 0.5f, fillPaint);

                    // Milestone ticks along the track + glowing runner beacon
                    for (int m = 1; m <= 3; m++) {
                        final float mx = pad + usableW * (m * 0.25f);
                        fillPaint.setColor(0x40FFFFFF);
                        c.drawCircle(mx, cy, dp(2f), fillPaint);
                    }
                    fillPaint.setColor(0xFFFFFFFF);
                    c.drawCircle(fillEnd - dp(3), cy, dp(5.5f), fillPaint);
                    fillPaint.setColor(accent);
                    c.drawCircle(fillEnd - dp(3), cy, dp(3f), fillPaint);
                    break;
                }
                case AUDIO_WAVEFORM:
                default: {
                    final int bars = 28;
                    final float gap = dp(3.5f);
                    final float bw = Math.max(dp(3f), (w - gap * (bars - 1)) / bars);
                    final int litCount = Math.max(2, Math.round(bars * vf.progress01));
                    for (int i = 0; i < bars; i++) {
                        final double wave = 0.32 + 0.68 * Math.abs(Math.sin(i * 0.58 + 0.7) * Math.cos(i * 0.23));
                        final float bh = Math.max(dp(6), (float) (wave * (h - dp(6))));
                        final float l = i * (bw + gap);
                        final float t = (h - bh) * 0.5f;
                        rect.set(l, t, l + bw, t + bh);
                        fillPaint.setColor(i < litCount ? accent : pal.barTrack);
                        c.drawRoundRect(rect, bw * 0.5f, bw * 0.5f, fillPaint);
                    }
                    break;
                }
            }
        }
    }

    // ===========================================================================================
    // STEP 7 — Minimalist Final Shareable Postcard
    // ===========================================================================================

    private void buildStep7FinalHolidayCard(Context ctx, LinearLayout host) {
        final boolean ru = IosgramConfig.isRussian();
        final String yrStr = targetYear > 0 ? String.valueOf(targetYear) : t("Все годы", "All Time");

        final LinearLayout postCard = makeFrostedCard(ctx);
        final String[] arch = computeArchetype(stats);
        addSmallLabel(ctx, postCard, "iOSgram   " + yrStr, pal.accentGold);
        addHeroTitle(ctx, postCard, t("Твой год в одной карточке", "Your Year on One Card"));
        addSubtitle(ctx, postCard, arch[2] + "  " + arch[0] + " — " + lockedDateRangeLabel());

        addHairlineDivider(ctx, postCard);
        addSimpleKeyValue(ctx, postCard, t("💬  Сообщений и слов", "💬  Messages & words"),
            fmt(stats.sentMessages) + " / " + fmt(stats.wordsWritten));
        if (funFactsBundle != null && !funFactsBundle.visualCards.isEmpty()) {
            addSimpleKeyValue(ctx, postCard, t("📚  Книжный масштаб", "📚  Literary scale"),
                funFactsBundle.visualCards.get(0).heroValue);
        }
        addSimpleKeyValue(ctx, postCard, t("📅  Активных дней и серия", "📅  Active days & streak"),
            fmt(stats.activeDays) + ", " + IosgramWrappedEngine.formatDays(stats.longestStreak, ru));
        if (stats.sentMessages > 0) {
            addSimpleKeyValue(ctx, postCard, t("⏰  Любимый час суток", "⏰  Signature hour"),
                IosgramWrappedEngine.hourSlot(stats.peakHour));
        }
        if (!stats.topPeople.isEmpty()) {
            addSimpleKeyValue(ctx, postCard, t("👥  Главный собеседник", "👥  Top person"),
                stats.topPeople.get(0).name);
        }
        if (stats.interestEvolution != null && stats.interestEvolution.hasMeaningfulTopics()) {
            final IosgramWrappedTopics.TopicSummary topT = stats.interestEvolution.topTopics.get(0);
            addSimpleKeyValue(ctx, postCard, t("Главная тема", "Top topic"),
                topT.def.icon + " " + topT.def.title(ru));
        }
        if (stats.musicSummary != null && stats.musicSummary.hasAnyMusic()) {
            if (!stats.musicSummary.topTracks.isEmpty()) {
                addSimpleKeyValue(ctx, postCard, t("Главный трек", "Top track"),
                    stats.musicSummary.topTracks.get(0).displayLine());
            } else if (!stats.musicSummary.mentionedArtists.isEmpty()) {
                addSimpleKeyValue(ctx, postCard, t("Любимая группа в чатах", "Top mentioned artist"),
                    stats.musicSummary.mentionedArtists.get(0).artist);
            }
            if (!stats.musicSummary.topGenres.isEmpty()) {
                addSimpleKeyValue(ctx, postCard, t("Жанр года", "Top genre"),
                    stats.musicSummary.topGenres.get(0).genre);
            }
        }
        if (quizSession != null && quizSession.size() > 0 && !quizSession.isSkipped()) {
            addSimpleKeyValue(ctx, postCard, t("Викторина", "Quiz score"),
                quizSession.getTotalSolvedCount() + "/" + quizSession.size() + " (" + quizSession.getSolvedPercent() + "%)");
        }
        addCard(host, postCard);

        final LinearLayout actCard = makeFrostedCard(ctx);
        actCard.addView(makeActionButton(ctx, t("Поделиться открыткой", "Share Postcard"), true,
            () -> exportHolidayPostcard(true)), LayoutHelper.createLinear(-1, 46, 0, 0, 0, 8));

        final LinearLayout secRow = new LinearLayout(ctx);
        secRow.setOrientation(LinearLayout.HORIZONTAL);
        secRow.setBaselineAligned(false);
        secRow.setGravity(Gravity.CENTER_VERTICAL);
        secRow.addView(makeActionButton(ctx, t("Сохранить PNG", "Save PNG"), false,
            () -> exportHolidayPostcard(false)), LayoutHelper.createLinear(0, 44, 1f, 0, 0, 5, 0));
        secRow.addView(makeActionButton(ctx, t("Скопировать текст", "Copy Text"), false,
            this::copyTextRecap), LayoutHelper.createLinear(0, 44, 1f, 5, 0, 0, 0));
        actCard.addView(secRow, LayoutHelper.createLinear(-1, -2));
        addCard(host, actCard);
    }

    // ---- High-Res 1080×1920 PNG Postcard Renderer & Share -------------------------------------

    private void exportHolidayPostcard(boolean shareViaSheet) {
        if (stats == null) return;
        try {
            final boolean ru = IosgramConfig.isRussian();
            final int w = 1080, h = 1920;
            final Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(bmp);
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            p.setShader(new LinearGradient(0, 0, w, h,
                darkTheme ? new int[]{0xFF070E1A, 0xFF102438, 0xFF091422}
                          : new int[]{0xFFEBF3FC, 0xFFDCE9F8, 0xFFEAF1FA},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);

            final RectF frame = new RectF(68, 86, w - 68, h - 86);
            p.setColor(darkTheme ? 0xD9102032 : 0xEBFFFFFF);
            c.drawRoundRect(frame, 58, 58, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.5f);
            p.setColor(pal.cardSpecularRim);
            c.drawRoundRect(frame, 58, 58, p);
            p.setStyle(Paint.Style.FILL);

            final String yr = targetYear > 0 ? String.valueOf(targetYear) : t("ВСЁ ВРЕМЯ", "ALL TIME");
            p.setColor(pal.accentGold);
            p.setTypeface(IosFonts.semibold());
            p.setTextSize(34);
            c.drawText("iOSgram   " + t("Итоги года", "Year in Review"), 128, 188, p);

            p.setColor(pal.textPrimary);
            p.setTypeface(IosFonts.bold());
            p.setTextSize(128);
            c.drawText(yr, 128, 326, p);

            p.setColor(pal.accentPine);
            p.setTypeface(IosFonts.semibold());
            p.setTextSize(42);
            c.drawText(ellipsizePlain(computeArchetype(stats)[0], 34), 128, 402, p);

            final List<String[]> rows = new ArrayList<>();
            rows.add(new String[]{t("Отправлено сообщений", "Messages sent"), fmt(stats.sentMessages)});
            rows.add(new String[]{t("Написано слов", "Words written"), fmt(stats.wordsWritten)});
            rows.add(new String[]{t("Активных дней / серия", "Active days / streak"),
                fmt(stats.activeDays) + " / " + IosgramWrappedEngine.formatDays(stats.longestStreak, ru)});
            rows.add(new String[]{t("Пиковый час суток", "Peak hour"), IosgramWrappedEngine.hourSlot(stats.peakHour)});
            if (!stats.topPeople.isEmpty()) {
                rows.add(new String[]{t("Главный собеседник", "Top person"), ellipsizePlain(stats.topPeople.get(0).name, 22)});
            }
            if (stats.interestEvolution != null && stats.interestEvolution.hasMeaningfulTopics()) {
                final IosgramWrappedTopics.TopicSummary topT = stats.interestEvolution.topTopics.get(0);
                rows.add(new String[]{t("Главная тема года", "Top topic"), ellipsizePlain(topT.def.title(ru), 24)});
            }
            if (stats.musicSummary != null && stats.musicSummary.hasAnyMusic()) {
                if (!stats.musicSummary.topTracks.isEmpty()) {
                    rows.add(new String[]{t("Главный трек", "Top track"), ellipsizePlain(stats.musicSummary.topTracks.get(0).displayLine(), 24)});
                } else if (!stats.musicSummary.mentionedArtists.isEmpty()) {
                    rows.add(new String[]{t("Исполнитель в чатах", "Mentioned band"), ellipsizePlain(stats.musicSummary.mentionedArtists.get(0).artist, 24)});
                }
                if (!stats.musicSummary.topGenres.isEmpty()) {
                    rows.add(new String[]{t("Любимый жанр", "Top genre"), ellipsizePlain(stats.musicSummary.topGenres.get(0).genre, 24)});
                }
            }
            if (quizSession != null && quizSession.size() > 0 && !quizSession.isSkipped()) {
                rows.add(new String[]{t("Викторина", "Quiz"),
                    quizSession.getTotalSolvedCount() + "/" + quizSession.size() + " (" + quizSession.getSolvedPercent() + "%)"});
            }

            final Paint sep = new Paint(Paint.ANTI_ALIAS_FLAG);
            sep.setColor(pal.divider);
            sep.setStrokeWidth(2f);

            int y = 515;
            for (String[] r : rows) {
                p.setColor(pal.textSecondary);
                p.setTypeface(IosFonts.medium());
                p.setTextSize(34);
                c.drawText(r[0], 128, y, p);

                p.setColor(pal.textPrimary);
                p.setTypeface(IosFonts.bold());
                p.setTextSize(37);
                final float vw = p.measureText(r[1]);
                c.drawText(r[1], Math.max(520, w - 128 - vw), y, p);
                c.drawLine(128, y + 32, w - 128, y + 32, sep);
                y += 104;
            }

            p.setColor(pal.textMuted);
            p.setTypeface(IosFonts.medium());
            p.setTextSize(28);
            c.drawText("iOSgram   " + lockedDateRangeLabel(), 128, h - 150, p);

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
            Toast.makeText(getContext(), t("Не удалось сохранить открытку", "Failed to export postcard"), Toast.LENGTH_SHORT).show();
        }
    }

    private String buildPlainShareText() {
        final boolean ru = IosgramConfig.isRussian();
        final String yr = targetYear > 0 ? String.valueOf(targetYear) : t("Всё время", "All time");
        final StringBuilder sb = new StringBuilder();
        sb.append("iOSgram — ").append(t("Итоги ", "Wrapped ")).append(yr).append('\n');
        sb.append(computeArchetype(stats)[0]).append('\n');
        sb.append("— ").append(t("Сообщений: ", "Messages: ")).append(fmt(stats.sentMessages))
            .append(" (").append(fmt(stats.wordsWritten)).append(t(" слов)\n", " words)\n"));
        sb.append("— ").append(t("Активных дней: ", "Active days: ")).append(fmt(stats.activeDays))
            .append(", ").append(t("серия: ", "streak: ")).append(IosgramWrappedEngine.formatDays(stats.longestStreak, ru)).append('\n');
        if (!stats.topPeople.isEmpty()) {
            sb.append("— ").append(t("Главный собеседник: ", "Top person: ")).append(stats.topPeople.get(0).name).append('\n');
        }
        if (stats.interestEvolution != null && stats.interestEvolution.hasMeaningfulTopics()) {
            final IosgramWrappedTopics.TopicSummary topT = stats.interestEvolution.topTopics.get(0);
            sb.append("— ").append(t("Главная тема: ", "Top topic: ")).append(topT.def.title(ru)).append('\n');
        }
        if (stats.musicSummary != null && stats.musicSummary.hasAnyMusic()) {
            if (!stats.musicSummary.topTracks.isEmpty()) {
                sb.append("— ").append(t("Саундтрек: ", "Top track: ")).append(stats.musicSummary.topTracks.get(0).displayLine()).append('\n');
            } else if (!stats.musicSummary.mentionedArtists.isEmpty()) {
                sb.append("— ").append(t("Исполнитель: ", "Artist: ")).append(stats.musicSummary.mentionedArtists.get(0).artist).append('\n');
            }
        }
        return sb.toString().trim();
    }

    private void copyTextRecap() {
        AndroidUtilities.addToClipboard(buildPlainShareText());
        Toast.makeText(getContext(), t("Итоги скопированы", "Recap copied"), Toast.LENGTH_SHORT).show();
    }

    // ---- Quick Frosted Summary Mode -----------------------------------------------------------

    private void renderSummarySheet() {
        final Context ctx = getContext();
        final boolean ru = IosgramConfig.isRussian();
        summaryContainer.setBackgroundColor(0x00000000);

        final LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(14), dp(16), dp(28));

        final LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBaselineAligned(false);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        final ImageView back = new ImageView(ctx);
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setBackground(buildLiquidCapsuleDrawable(back, 20));
        back.setImageDrawable(new CircularGlyphDrawable(2, () -> pal != null ? pal.textPrimary : 0xFFFFFFFF));
        attachSpringPress(back);
        back.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            setSummaryMode(false);
        });
        bar.addView(back, LayoutHelper.createLinear(40, 40));
        final TextView title = label(ctx, 17f, IosFonts.bold(), pal.textPrimary);
        title.setText(t("Сводка за год", "Year Summary"));
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setGravity(Gravity.CENTER);
        bar.addView(title, LayoutHelper.createLinear(0, -2, 1f, 8, 0, 8, 0));
        final ImageView close = makeCircularLiquidButton(ctx, true, this::dismiss);
        bar.addView(close, LayoutHelper.createLinear(40, 40));
        list.addView(bar, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

        addYearSelectorStrip(ctx, list);

        final LinearLayout box = makeFrostedCard(ctx);
        addSimpleKeyValue(ctx, box, t("💬  Отправлено сообщений", "💬  Messages sent"), fmt(stats.sentMessages));
        addHairlineDivider(ctx, box);
        addSimpleKeyValue(ctx, box, t("✍️  Написано слов", "✍️  Words written"), fmt(stats.wordsWritten));
        addHairlineDivider(ctx, box);
        addSimpleKeyValue(ctx, box, t("📅  Активных дней", "📅  Active days"), fmt(stats.activeDays));
        addHairlineDivider(ctx, box);
        addSimpleKeyValue(ctx, box, t("🔥  Лучшая серия", "🔥  Longest streak"),
            isReserved(IosgramWrappedEngine.FactKey.LONGEST_STREAK) ? t("В викторине", "In Quiz") : IosgramWrappedEngine.formatDays(stats.longestStreak, ru));
        addHairlineDivider(ctx, box);
        addSimpleKeyValue(ctx, box, t("⏰  Пиковый час", "⏰  Peak hour"),
            isReserved(IosgramWrappedEngine.FactKey.PEAK_HOUR) ? t("В викторине", "In Quiz") : IosgramWrappedEngine.hourSlot(stats.peakHour));
        if (!stats.topPeople.isEmpty()) {
            addHairlineDivider(ctx, box);
            addSimpleKeyValue(ctx, box, t("👥  Собеседник #1", "👥  Top person #1"), stats.topPeople.get(0).name);
        }
        if (stats.interestEvolution != null && stats.interestEvolution.hasMeaningfulTopics()) {
            addHairlineDivider(ctx, box);
            final IosgramWrappedTopics.TopicSummary topT = stats.interestEvolution.topTopics.get(0);
            addSimpleKeyValue(ctx, box, t("Главная тема", "Top topic"), topT.def.icon + " " + topT.def.title(ru));
        }
        if (stats.musicSummary != null && stats.musicSummary.hasAnyMusic()) {
            if (!stats.musicSummary.topTracks.isEmpty()) {
                addHairlineDivider(ctx, box);
                addSimpleKeyValue(ctx, box, t("Музыка #1", "Top track"),
                    isReserved(IosgramWrappedEngine.FactKey.TOP_MUSIC_ITEM) ? t("В викторине", "In Quiz") : stats.musicSummary.topTracks.get(0).displayLine());
            }
            if (!stats.musicSummary.mentionedArtists.isEmpty()) {
                addHairlineDivider(ctx, box);
                addSimpleKeyValue(ctx, box, t("Чаще всего в чатах", "Most mentioned band"),
                    stats.musicSummary.mentionedArtists.get(0).artist);
            }
        }
        list.addView(box, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 14));

        list.addView(makeActionButton(ctx, t("Перейти к викторине", "Open Quiz"), true, () -> {
            setSummaryMode(false);
            jumpToStep(5);
        }), LayoutHelper.createLinear(-1, 46));

        summaryScroll.removeAllViews();
        summaryScroll.addView(list);
    }

    // ---- Minimalist Editorial Building Blocks -------------------------------------------------

    private boolean isReserved(IosgramWrappedEngine.FactKey key) {
        return quizSession != null && quizSession.isFactReservedOnOverview(key);
    }

    private void addHairlineDivider(Context ctx, LinearLayout parent) {
        final View v = new View(ctx);
        v.setBackgroundColor(pal.divider);
        parent.addView(v, LayoutHelper.createLinear(-1, 1, 0, 9, 0, 9));
    }

    private void addYearSelectorStrip(Context ctx, LinearLayout parent) {
        if (availableYears == null || availableYears.isEmpty()) return;
        final HorizontalScrollView hs = new HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int y : availableYears) {
            final boolean sel = (y == targetYear);
            final TextView chip = label(ctx, 13f, sel ? IosFonts.bold() : IosFonts.medium(),
                sel ? pal.accentGold : pal.textSecondary);
            chip.setText(y > 0 ? String.valueOf(y) : t("Все годы", "All time"));
            chip.setPadding(dp(14), dp(7), dp(14), dp(7));
            if (sel) {
                final GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(16));
                bg.setColor(pal.pillActiveBg);
                bg.setStroke(Math.max(1, dp(0.85f)), pal.accentGold);
                chip.setBackground(bg);
            } else {
                chip.setBackground(buildLiquidCapsuleDrawable(chip, 16));
            }
            attachSpringPress(chip);
            chip.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                selectYear(y);
            });
            row.addView(chip, LayoutHelper.createLinear(-2, -2, 0, 0, 8, 0));
        }
        hs.addView(row);
        parent.addView(hs, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
    }

    private void addSmallLabel(Context ctx, LinearLayout parent, String text, int fg) {
        final TextView tv = label(ctx, 12f, IosFonts.semibold(), fg);
        tv.setIncludeFontPadding(true);
        tv.setText(Emoji.replaceEmoji(text, tv.getPaint().getFontMetricsInt(), false));
        parent.addView(tv, LayoutHelper.createLinear(-2, -2, Gravity.LEFT, 0, 0, 0, 4));
    }

    private void addHeroTitle(Context ctx, LinearLayout parent, String text) {
        final TextView tv = label(ctx, 24f, IosFonts.bold(), pal.textPrimary);
        tv.setLineSpacing(dp(2f), 1f);
        tv.setIncludeFontPadding(true);
        tv.setText(Emoji.replaceEmoji(text, tv.getPaint().getFontMetricsInt(), false));
        parent.addView(tv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));
    }

    private void addSubtitle(Context ctx, LinearLayout parent, String text) {
        final TextView tv = label(ctx, 13.8f, IosFonts.regular(), pal.textSecondary);
        tv.setLineSpacing(dp(2f), 1f);
        tv.setIncludeFontPadding(true);
        tv.setText(Emoji.replaceEmoji(text, tv.getPaint().getFontMetricsInt(), false));
        parent.addView(tv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));
    }

    private void addSectionTitleInCard(Context ctx, LinearLayout card, String text) {
        final TextView tv = label(ctx, 13f, IosFonts.semibold(), pal.textSecondary);
        tv.setIncludeFontPadding(true);
        tv.setText(Emoji.replaceEmoji(text, tv.getPaint().getFontMetricsInt(), false));
        card.addView(tv, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
    }

    private View makeEmojiMedallion(Context ctx, String emojiStr, int sizeDp, int softBgColor) {
        final FrameLayout wrap = new FrameLayout(ctx);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        final GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(softBgColor);
        bg.setStroke(Math.max(1, dp(0.75f)), pal.cardSpecularRim);
        wrap.setBackground(bg);

        final TextView tv = new TextView(ctx);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp * 0.50f);
        tv.setIncludeFontPadding(true);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(pal.textPrimary);
        tv.setText(Emoji.replaceEmoji(emojiStr, tv.getPaint().getFontMetricsInt(), false));
        wrap.addView(tv, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER));
        return wrap;
    }

    private LinearLayout makeMetricGlassTile(Context ctx, String emojiIcon, int softBg, String val, String lbl) {
        final LinearLayout tile = makeFrostedCard(ctx);
        tile.setPadding(dp(14), dp(13), dp(14), dp(13));
        tile.setClipChildren(false);
        tile.setClipToPadding(false);

        final LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setClipChildren(false);
        topRow.setClipToPadding(false);
        topRow.addView(makeEmojiMedallion(ctx, emojiIcon, 30, softBg),
            LayoutHelper.createLinear(30, 30, 0, 0, 9, 0));

        final TextView v = label(ctx, 21.5f, IosFonts.bold(), pal.textPrimary);
        v.setText(val);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        topRow.addView(v, LayoutHelper.createLinear(0, -2, 1f));
        tile.addView(topRow, LayoutHelper.createLinear(-1, -2));

        final TextView l = label(ctx, 12.5f, IosFonts.medium(), pal.textSecondary);
        l.setIncludeFontPadding(true);
        l.setText(Emoji.replaceEmoji(lbl, l.getPaint().getFontMetricsInt(), false));
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(l, LayoutHelper.createLinear(-1, -2, 0, 6, 0, 0));
        return tile;
    }

    private void addShareBar(Context ctx, LinearLayout parent, String title, int val, int total, int barColor) {
        final int pct = Math.round(val * 100f / Math.max(1, total));
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(5), 0, dp(5));

        final LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        final TextView lt = label(ctx, 13.5f, IosFonts.medium(), pal.textPrimary);
        lt.setIncludeFontPadding(true);
        lt.setText(Emoji.replaceEmoji(title, lt.getPaint().getFontMetricsInt(), false));
        top.addView(lt, LayoutHelper.createLinear(0, -2, 1f));
        final TextView rt = label(ctx, 13f, IosFonts.semibold(), pal.textSecondary);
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
        track.addView(fill, new LinearLayout.LayoutParams(0, dp(5), frac));
        if (frac < 1f) track.addView(new View(ctx), new LinearLayout.LayoutParams(0, dp(5), 1f - frac));
        row.addView(track, LayoutHelper.createLinear(-1, 5, 0, 5, 0, 0));
        parent.addView(row, LayoutHelper.createLinear(-1, -2));
    }

    private void addSecretVaultRow(Context ctx, LinearLayout parent, String labelText) {
        final LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(12), dp(9), dp(12), dp(9));
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(13));
        bg.setColor(pal.accentGoldSoftBg);
        r.setBackground(bg);

        final TextView tv = label(ctx, 12.8f, IosFonts.semibold(), pal.accentGold);
        tv.setText("🔒  " + labelText);
        r.addView(tv, LayoutHelper.createLinear(0, -2, 1f));
        r.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            jumpToStep(5);
        });
        parent.addView(r, LayoutHelper.createLinear(-1, -2, 0, 6, 0, 4));
    }

    private void addStackedKeyValue(Context ctx, LinearLayout parent, String k, String v) {
        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, dp(5), 0, dp(5));

        final TextView kt = label(ctx, 12.2f, IosFonts.medium(), pal.textMuted);
        kt.setText(Emoji.replaceEmoji(k, kt.getPaint().getFontMetricsInt(), false));
        col.addView(kt, LayoutHelper.createLinear(-1, -2));

        final TextView vt = label(ctx, 14.2f, IosFonts.semibold(), pal.textPrimary);
        vt.setText(Emoji.replaceEmoji(v, vt.getPaint().getFontMetricsInt(), false));
        vt.setMaxLines(2);
        vt.setEllipsize(TextUtils.TruncateAt.END);
        vt.setLineSpacing(dp(2f), 1f);
        col.addView(vt, LayoutHelper.createLinear(-1, -2, 0, 3, 0, 0));

        parent.addView(col, LayoutHelper.createLinear(-1, -2));
    }

    private void addSimpleKeyValue(Context ctx, LinearLayout parent, String k, String v) {
        final LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(4), 0, dp(4));

        final TextView kt = label(ctx, 13.8f, IosFonts.regular(), pal.textSecondary);
        kt.setText(Emoji.replaceEmoji(k, kt.getPaint().getFontMetricsInt(), false));
        kt.setSingleLine(true);
        kt.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(kt, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));

        final TextView vt = label(ctx, 14f, IosFonts.semibold(), pal.textPrimary);
        vt.setText(Emoji.replaceEmoji(v, vt.getPaint().getFontMetricsInt(), false));
        vt.setSingleLine(true);
        vt.setEllipsize(TextUtils.TruncateAt.END);
        vt.setMaxWidth(dp(190));
        r.addView(vt, LayoutHelper.createLinear(-2, -2));
        parent.addView(r, LayoutHelper.createLinear(-1, -2));
    }

    private void addTopicRow(Context ctx, LinearLayout parent, int rank, IosgramWrappedTopics.TopicSummary ts) {
        final boolean ru = IosgramConfig.isRussian();
        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, dp(4), 0, dp(4));

        final LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        final TextView nm = label(ctx, 14.5f, IosFonts.semibold(), pal.textPrimary);
        nm.setText(rank + ". " + ts.def.icon + " " + ts.def.title(ru));
        top.addView(nm, LayoutHelper.createLinear(0, -2, 1f));
        final TextView pct = label(ctx, 13.5f, IosFonts.semibold(), pal.accentPine);
        pct.setText(ts.sharePercent + "%");
        top.addView(pct, LayoutHelper.createLinear(-2, -2));
        col.addView(top, LayoutHelper.createLinear(-1, -2));

        if (!ts.sampleWords.isEmpty()) {
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < ts.sampleWords.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(ts.sampleWords.get(i));
            }
            final TextView sw = label(ctx, 12f, IosFonts.regular(), pal.textMuted);
            sw.setText(sb.toString());
            sw.setSingleLine(true);
            sw.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(sw, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
        }
        parent.addView(col, LayoutHelper.createLinear(-1, -2));
    }

    private void addMusicTrackRow(Context ctx, LinearLayout parent, int rank, IosgramWrappedMusic.TrackRank tr, boolean ru) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(5), 0, dp(5));

        row.addView(IosgramWrappedArtLoader.makeTrackCover(ctx, account, tr.artist, tr.title, 44, 10f),
            LayoutHelper.createLinear(44, 44, 0, 0, 11, 0));

        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);

        final TextView title = label(ctx, 14.3f, IosFonts.semibold(), pal.textPrimary);
        title.setText(rank + ". " + tr.displayLine());
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(title, LayoutHelper.createLinear(-1, -2));

        final StringBuilder subStr = new StringBuilder(tr.metricSubtitle(ru));
        if (!TextUtils.isEmpty(tr.genre)) {
            subStr.append(" — ").append(tr.genre);
        }
        final TextView sub = label(ctx, 12f, IosFonts.medium(), pal.textMuted);
        sub.setText(subStr.toString());
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(sub, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));

        row.addView(col, LayoutHelper.createLinear(0, -2, 1f));
        parent.addView(row, LayoutHelper.createLinear(-1, -2));
    }

    private View makePeerRow(Context ctx, int rank, IosgramWrappedStore.PeerAgg p, int maxSent, boolean maskExactCount) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));

        final TextView rk = label(ctx, 13f, IosFonts.semibold(), pal.textMuted);
        rk.setText(String.valueOf(rank));
        row.addView(rk, LayoutHelper.createLinear(20, -2));
        row.addView(makeAvatar(ctx, p.dialogId, p.name, 34), LayoutHelper.createLinear(34, 34, 0, 0, 10, 0));

        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        final TextView nm = label(ctx, 14.2f, IosFonts.semibold(), pal.textPrimary);
        nm.setText(p.name);
        nm.setSingleLine(true);
        nm.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(nm, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 6, 0));

        final TextView cnt = label(ctx, 13f, IosFonts.semibold(), maskExactCount ? pal.accentGold : pal.textSecondary);
        cnt.setText(maskExactCount ? t("🔒 В викторине", "🔒 In Quiz") : fmt(p.sentCount));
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

    private View makeMonthlyBars(Context ctx, int[] months12, boolean highlightPeak, boolean maskPeakForQuiz, int peakMonth) {
        final LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.BOTTOM);
        int max = 1;
        for (int v : months12) if (v > max) max = v;
        final String[] shortRu = {"я", "ф", "м", "а", "м", "и", "и", "а", "с", "о", "н", "д"};
        final String[] shortEn = {"J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"};
        final boolean ru = IosgramConfig.isRussian();

        // When PEAK_MONTH is an active Quiz question, equalize the top 3 active contender bars so the tallest
        // bar does not visually spoil the answer right above the "saved for Quiz" lock banner.
        final boolean[] isTopContender = new boolean[12];
        int capValue = max;
        if (maskPeakForQuiz) {
            final int[] sorted = months12.clone();
            java.util.Arrays.sort(sorted);
            final int thirdVal = sorted[9]; // 3rd largest of 12
            if (thirdVal > 0) {
                capValue = thirdVal;
                for (int m = 0; m < 12; m++) {
                    if (months12[m] >= thirdVal) {
                        isTopContender[m] = true;
                    }
                }
            } else if (peakMonth >= 0 && peakMonth < 12 && months12[peakMonth] > 0) {
                isTopContender[peakMonth] = true;
            }
        }

        final int scaleMax = Math.max(1, maskPeakForQuiz ? Math.round(capValue * 1.15f) : max);
        for (int m = 0; m < 12; m++) {
            final LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            final int effectiveVal = (maskPeakForQuiz && isTopContender[m]) ? capValue : months12[m];
            final int barH = Math.max(dp(5), Math.round(Math.min(1f, (float) effectiveVal / scaleMax) * dp(68)));
            if (maskPeakForQuiz && isTopContender[m]) {
                final TextView qMark = label(ctx, 9.5f, IosFonts.bold(), pal.accentGold);
                qMark.setText("?");
                col.addView(qMark, LayoutHelper.createLinear(-2, -2, 0, 0, 0, 2));
            }
            final View b = new View(ctx);
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(4.5f));
            bg.setColor(highlightPeak && m == peakMonth
                ? pal.accentGold
                : (maskPeakForQuiz && isTopContender[m] ? Theme.multAlpha(pal.accentGold, 0.55f) : pal.accentPine));
            b.setBackground(bg);
            col.addView(b, new LinearLayout.LayoutParams(dp(13), barH));

            final TextView lbl = label(ctx, 11f, IosFonts.medium(), pal.textSecondary);
            lbl.setText(ru ? shortRu[m] : shortEn[m]);
            col.addView(lbl, LayoutHelper.createLinear(-2, -2, 0, 4, 0, 0));
            wrap.addView(col, new LinearLayout.LayoutParams(0, dp(96), 1f));
        }
        return wrap;
    }

    private View makeStickerTile(Context ctx, StickerStat ss) {
        final LinearLayout tile = new LinearLayout(ctx);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(6), dp(8), dp(6), dp(7));
        tile.setBackground(buildLiquidCapsuleDrawable(tile, 15));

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
            alt.setIncludeFontPadding(true);
            alt.setText(!TextUtils.isEmpty(ss.altEmoji) ? ss.altEmoji : "🎨");
            tile.addView(alt, LayoutHelper.createLinear(-2, 48));
        }
        final TextView cnt = label(ctx, 11.5f, IosFonts.semibold(), pal.textSecondary);
        cnt.setText(fmt(ss.count));
        tile.addView(cnt, LayoutHelper.createLinear(-2, -2, 0, 4, 0, 0));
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
        final TextView tv = label(ctx, primary ? 15f : 13.8f, IosFonts.semibold(), primary ? pal.primaryCtaText : pal.textPrimary);
        tv.setIncludeFontPadding(true);
        tv.setText(Emoji.replaceEmoji(text, tv.getPaint().getFontMetricsInt(), false));
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setMaxLines(1);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(dp(primary ? 14 : 10), 0, dp(primary ? 14 : 10), 0);
        if (primary) {
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(23));
            bg.setColor(pal.primaryCtaBg);
            tv.setBackground(bg);
        } else {
            tv.setBackground(buildLiquidCapsuleDrawable(tv, 22));
        }
        attachSpringPress(tv);
        tv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return tv;
    }

    private TextView makeMiniLinkBtn(Context ctx, String text, Runnable onClick) {
        final TextView tv = label(ctx, 12.8f, IosFonts.semibold(), pal.textMuted);
        tv.setText(text);
        tv.setPadding(dp(8), dp(6), dp(8), dp(6));
        tv.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        return tv;
    }

    // ---- Natural Archetype & Formatting Helpers -----------------------------------------------

    private static String[] computeArchetype(IosgramWrappedStore.PeriodStats st) {
        final int sent = Math.max(1, st.sentMessages);
        if (st.ownChannelsPosts >= 25 && st.ownChannelsPosts > sent / 3) {
            return new String[]{
                t("Автор своего канала", "Channel Creator"),
                t("Заметная часть твоих текстов в этом году выходила для подписчиков ✨", "A big share of your writing this year went out to your subscribers ✨"),
                "✍️"
            };
        }
        if ((st.voiceCount + st.roundCount) * 5 >= sent && (st.voiceCount + st.roundCount) >= 15) {
            return new String[]{
                t("Человек голосовых и кружков", "Voice & Video Storyteller"),
                t("Тебе проще рассказать голосом с живой интонацией, чем набирать длинный текст 🎙️", "You prefer speaking with real tone and expression over typing long paragraphs 🎙️"),
                "🎙️"
            };
        }
        if (st.nightMessages * 100 / sent >= 25) {
            return new String[]{
                t("Ночной собеседник", "Late-Night Owl"),
                t("Четверть и больше твоих сообщений улетает уже после полуночи 🌙✨", "A quarter or more of your messages go out after midnight 🌙✨"),
                "🌙"
            };
        }
        if (st.charsWritten / sent >= 85 && st.wordsWritten >= 600) {
            return new String[]{
                t("Любитель развёрнутых мыслей", "Long-Form Writer"),
                t("Вместо односложных ответов ты пишешь полными историями и деталями 📖", "Instead of one-word replies, you write in full stories and context 📖"),
                "📖"
            };
        }
        if (st.longestStreak >= 45 || st.activeDays >= 240) {
            return new String[]{
                t("Всегда на связи", "Everyday Regular"),
                t("Почти ни одна неделя года не прошла без живых диалогов с близкими 🔥", "Hardly a week went by without staying in touch with your circle 🔥"),
                "🔥"
            };
        }
        return new String[]{
            t("Душа переписки", "Steady Conversationalist"),
            t("Ровный ритм текста, стикеров и внимания к своим людям весь год 💬", "A natural mix of quick texts, humor, and staying close all year 💬"),
            "💬"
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
