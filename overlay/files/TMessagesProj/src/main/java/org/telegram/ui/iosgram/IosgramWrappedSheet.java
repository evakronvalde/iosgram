package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosLiquidPillDrawable;
import org.telegram.ui.ios.IosMarquee;

import java.io.File;
import java.io.FileOutputStream;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Native iOS 26 «Итоги года» (Year in Review) — clean editorial report matching Apple Health /
 * Screen Time / Apple Music Replay in adaptive Light & Dark mode with Liquid Glass controls.
 *
 * Collects real account history from Telegram servers (via {@code messages.getDialogs} +
 * {@code messages.getHistory}) merged & deduplicated with local SQLite cache, plus exports a
 * minimalist 1080×1920 PNG summary card.
 */
public class IosgramWrappedSheet extends BottomSheet {

    private static final String KEY_FORCE_SHOW = "wrapped_force_show";
    private static final int MAX_DIALOG_PAGES = 10;        // up to 1,000 dialogs per folder
    private static final int MAX_DIALOGS_TO_SCAN = 120;    // default deep scan
    private static final int MAX_PAGES_PER_DIALOG = 30;    // up to 3,000 msgs/dialog by default
    private static final int FULL_DIALOGS_TO_SCAN = 800;   // full-year complete scan
    private static final int FULL_PAGES_PER_DIALOG = 500;  // up to 50,000 msgs/dialog in full-year mode
    private static volatile boolean fullYearScanRequested;
    private static final HashMap<String, WrappedData> SESSION_CACHE = new HashMap<>();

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
            return (IosgramConfig.isRussian() ? "1 января – " : "Jan 1 – ") + df.format(now.getTime());
        }
        return IosgramConfig.isRussian()
            ? ("1 января – 31 декабря " + year)
            : ("Jan 1 – Dec 31, " + year);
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
        public int voiceCount;
        public int roundCount;
        public int voiceRoundMinutes;
        public int stickersCount;
        public int photosVideosCount;
        public int activeDays;
        public int longestStreak;
        public int busiestDayCount;
        public int busiestDayTs;
        public int peakHour;
        public int peakMonth;
        public int nightMessages;
        public int morningMessages;
        public final int[] byHour = new int[24];
        public final int[] byMonth = new int[12];
        public final List<PeerStat> topPeople = new ArrayList<>();
        public final List<PeerStat> topGroups = new ArrayList<>();
        public final List<Map.Entry<String, Integer>> topEmoji = new ArrayList<>();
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

    private final int account;
    private int targetYear;
    private int activeTab = 0; // 0=Overview, 1=Chats, 2=Activity, 3=Media, 4=Card
    private WrappedData data;
    private boolean syncingServer;
    private boolean loadingLocal;
    private int progressDialogsDone;
    private int progressDialogsTotal;
    private int progressMessages;
    private AtomicBoolean activeCancel = new AtomicBoolean(false);
    private AtomicBoolean stopRequested = new AtomicBoolean(false);

    private final LinearLayout content;
    private final ScrollView scroll;
    private final TextView headerTitle;
    private final TextView headerSub;
    private final TextView rightActionBtn;
    private TextView syncBannerText;

    public IosgramWrappedSheet(Context context, int account) {
        super(context, false);
        this.account = account;
        final Calendar now = Calendar.getInstance();
        this.targetYear = (now.get(Calendar.MONTH) == Calendar.JANUARY && now.get(Calendar.DAY_OF_MONTH) <= 20)
            ? now.get(Calendar.YEAR) - 1
            : now.get(Calendar.YEAR);

        setDimBehindAlpha(96);
        setApplyBottomPadding(false);
        fixNavigationBar(surfaceBg());

        final FrameLayout root = new FrameLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                final int h = Math.max(dp(320), MeasureSpec.getSize(heightMeasureSpec) - AndroidUtilities.statusBarHeight - dp(10));
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
            }
        };
        final GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setColor(surfaceBg());
        final float cr = dp(34);
        sheetBg.setCornerRadii(new float[]{cr, cr, cr, cr, 0, 0, 0, 0});
        root.setBackground(sheetBg);
        root.setClipToOutline(true);
        root.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight() + dp(34), cr);
            }
        });

        // Scrollable editorial body
        this.scroll = new ScrollView(context);
        this.scroll.setVerticalScrollBarEnabled(false);
        this.scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        this.scroll.setClipToPadding(false);
        this.scroll.setPadding(0, dp(76), 0, dp(32));

        this.content = new LinearLayout(context);
        this.content.setOrientation(LinearLayout.VERTICAL);
        this.scroll.addView(this.content, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(this.scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        // Top translucent fade behind floating glass bar
        final View topFade = new View(context);
        final int bg = surfaceBg();
        topFade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{bg, (bg & 0x00FFFFFF) | 0xE6000000, bg & 0x00FFFFFF}));
        topFade.setClickable(false);
        root.addView(topFade, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 86, Gravity.TOP));

        // Grabber handle
        final View grabber = new View(context);
        final GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(2.5f));
        gd.setColor(isDark() ? 0x4DFFFFFF : 0x29000000);
        grabber.setBackground(gd);
        root.addView(grabber, LayoutHelper.createFrame(36, 4.5f, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 8, 0, 0));

        // Floating iOS 26 header bar
        final FrameLayout topBar = new FrameLayout(context);
        final CloseCircle closeBtn = new CloseCircle(context);
        closeBtn.setContentDescription(t("Закрыть", "Close"));
        closeBtn.setOnClickListener(v -> dismiss());
        topBar.addView(closeBtn, LayoutHelper.createFrame(38, 38, Gravity.LEFT | Gravity.CENTER_VERTICAL, 16, 0, 0, 0));

        final LinearLayout titleBox = new LinearLayout(context);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setGravity(Gravity.CENTER_HORIZONTAL);
        this.headerTitle = makeText(context, 17f, IosFonts.semibold(), inkPrimary());
        this.headerTitle.setGravity(Gravity.CENTER);
        titleBox.addView(this.headerTitle, LayoutHelper.createLinear(-2, -2));

        this.headerSub = makeText(context, 12f, IosFonts.regular(), inkSecondary());
        this.headerSub.setGravity(Gravity.CENTER);
        this.headerSub.setSingleLine(true);
        this.headerSub.setEllipsize(TextUtils.TruncateAt.END);
        titleBox.addView(this.headerSub, LayoutHelper.createLinear(-2, -2));
        topBar.addView(titleBox, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 96, 0, 96, 0));

        this.rightActionBtn = makeText(context, 12.5f, IosFonts.semibold(), isDark() ? Color.WHITE : accent());
        this.rightActionBtn.setGravity(Gravity.CENTER);
        this.rightActionBtn.setSingleLine(true);
        this.rightActionBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        this.rightActionBtn.setBackground(IosLiquidPillDrawable.filterPill(false, isDark()));
        this.rightActionBtn.setOnClickListener(v -> {
            if (syncingServer) {
                stopRequested.set(true);
                rightActionBtn.setEnabled(false);
                rightActionBtn.setAlpha(0.5f);
            } else {
                startLoad(true);
            }
        });
        topBar.addView(this.rightActionBtn, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 16, 0));
        root.addView(topBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 54, Gravity.TOP, 0, 16, 0, 0));

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            final int nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            scroll.setPadding(0, dp(76), 0, dp(32) + nav);
            return insets;
        });

        this.containerView = root;
        updateHeader();
        startLoad(false);
    }

    @Override
    public void dismiss() {
        activeCancel.set(true);
        super.dismiss();
    }

    // -------------------------------------------------------------------------
    // Palette & typography helpers (strict iOS 26 Light/Dark system tokens)
    // -------------------------------------------------------------------------

    private static boolean isDark() {
        return Theme.isCurrentThemeDark();
    }

    private static int surfaceBg() {
        return isDark() ? 0xFF000000 : 0xFFF2F2F7;
    }

    private static int cardBg() {
        return isDark() ? 0xFF1C1C1E : 0xFFFFFFFF;
    }

    private static int cardStroke() {
        return isDark() ? 0x22FFFFFF : 0x10000000;
    }

    private static int separatorColor() {
        return isDark() ? 0x26FFFFFF : 0x14000000;
    }

    private static int inkPrimary() {
        return isDark() ? 0xFFFFFFFF : 0xFF000000;
    }

    private static int inkSecondary() {
        return isDark() ? 0xFF98989D : 0xFF6C6C70;
    }

    private static int accent() {
        return IosColors.accent();
    }

    private static int secondaryAccent() {
        return isDark() ? 0xFF64D2FF : 0xFF30B0C7;
    }

    private static int greenAccent() {
        return isDark() ? 0xFF30D158 : 0xFF34C759;
    }

    private static int orangeAccent() {
        return isDark() ? 0xFFFF9F0A : 0xFFFF9500;
    }

    private static Locale currentLocale() {
        final Locale loc = LocaleController.getInstance().getCurrentLocale();
        return loc != null ? loc : Locale.getDefault();
    }

    private static String fmt(long n) {
        try {
            return NumberFormat.getIntegerInstance(currentLocale()).format(n);
        } catch (Throwable ignore) {
            return String.valueOf(n);
        }
    }

    private static TextView makeText(Context ctx, float sp, android.graphics.Typeface tf, int color) {
        final TextView tv = new TextView(ctx);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sp);
        tv.setTypeface(tf);
        tv.setTextColor(color);
        return tv;
    }

    private LinearLayout makeCard(Context ctx, boolean pad) {
        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        final GradientDrawable bg = new GradientDrawable();
        bg.setColor(cardBg());
        bg.setCornerRadius(dp(22));
        bg.setStroke(Math.max(1, dp(0.67f)), cardStroke());
        box.setBackground(bg);
        if (pad) {
            box.setPadding(dp(18), dp(18), dp(18), dp(18));
        }
        box.setClipToOutline(true);
        box.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(22));
            }
        });
        return box;
    }

    private void addSectionTitle(Context ctx, String title, String trailing) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final TextView tv = makeText(ctx, 19f, IosFonts.bold(), inkPrimary());
        tv.setLetterSpacing(-0.02f);
        tv.setText(title);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        IosMarquee.enableOnce(tv);
        row.addView(tv, LayoutHelper.createLinear(0, -2, 1f));
        if (!TextUtils.isEmpty(trailing)) {
            final TextView sub = makeText(ctx, 13f, IosFonts.medium(), inkSecondary());
            sub.setText(trailing);
            sub.setSingleLine(true);
            row.addView(sub, LayoutHelper.createLinear(-2, -2, 8, 0, 0, 0));
        }
        content.addView(row, LayoutHelper.createLinear(-1, -2, 22, 22, 22, 10));
    }

    private void updateHeader() {
        headerTitle.setText(targetYear > 0
            ? t("Итоги ", "Review ") + targetYear
            : t("За всё время", "All-Time Review"));
        headerSub.setText(dateRangeLabel(targetYear));
        rightActionBtn.setEnabled(true);
        rightActionBtn.setAlpha(1f);
        rightActionBtn.setText(syncingServer
            ? t("Стоп", "Stop")
            : t("Обновить", "Sync"));
    }

    // -------------------------------------------------------------------------
    // Hybrid local + live Telegram server loader
    // -------------------------------------------------------------------------

    private String cacheKey(int year) {
        return account + ":" + year;
    }

    private void startLoad(boolean forceServer) {
        activeCancel.set(true);
        final AtomicBoolean cancel = new AtomicBoolean(false);
        final AtomicBoolean stop = new AtomicBoolean(false);
        this.activeCancel = cancel;
        this.stopRequested = stop;
        final int year = this.targetYear;

        if (!forceServer) {
            final WrappedData cached = SESSION_CACHE.get(cacheKey(year));
            if (cached != null && cached.fromServer) {
                this.data = cached;
                this.loadingLocal = false;
                this.syncingServer = false;
                updateHeader();
                rebuild();
                return;
            }
        }

        this.loadingLocal = true;
        this.syncingServer = true;
        this.progressDialogsDone = 0;
        this.progressDialogsTotal = 0;
        this.progressMessages = 0;
        updateHeader();
        rebuild();

        Utilities.globalQueue.postRunnable(() -> {
            final CollectorState state = new CollectorState(account, year);
            // Step 1: instant local SQLite baseline
            state.collectLocalSqlite();
            if (cancel.get()) return;
            final WrappedData localSnap = state.snapshot(false, false);
            AndroidUtilities.runOnUIThread(() -> {
                if (cancel.get()) return;
                this.loadingLocal = false;
                if (localSnap.totalMessages > 0) {
                    this.data = localSnap;
                }
                rebuild();
            });

            // Step 2: real account scan via Telegram MTProto RPC
            final long[] lastUiTick = {0L};
            final boolean completed = state.collectFromServer(cancel, stop, (done, total, msgs) -> {
                final long now = System.currentTimeMillis();
                if (now - lastUiTick[0] < 220 && done < total) return;
                lastUiTick[0] = now;
                final WrappedData liveSnap = (done == 3 || done % 10 == 0) ? state.snapshot(true, true) : null;
                AndroidUtilities.runOnUIThread(() -> {
                    if (cancel.get()) return;
                    progressDialogsDone = done;
                    progressDialogsTotal = total;
                    progressMessages = msgs;
                    if (liveSnap != null && liveSnap.totalMessages > 0) {
                        this.data = liveSnap;
                        rebuild();
                    } else {
                        updateSyncBannerText();
                    }
                });
            });
            if (cancel.get()) return;
            final WrappedData full = state.snapshot(state.serverDialogsScanned > 0, !completed);
            if (full.fromServer) {
                SESSION_CACHE.put(cacheKey(year), full);
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (cancel.get()) return;
                this.loadingLocal = false;
                this.syncingServer = false;
                this.data = full;
                updateHeader();
                rebuild();
            });
        });
    }

    private void updateSyncBannerText() {
        if (syncBannerText == null) return;
        if (progressDialogsTotal > 0) {
            syncBannerText.setText(t("Загрузка с сервера: ", "Syncing server: ")
                + progressDialogsDone + "/" + progressDialogsTotal
                + " · " + fmt(progressMessages) + " " + t("сообщ.", "msgs"));
        } else {
            syncBannerText.setText(t("Получаем список диалогов с сервера…", "Fetching dialogs from server…"));
        }
    }

    // -------------------------------------------------------------------------
    // UI rendering (iOS 26 Editorial)
    // -------------------------------------------------------------------------

    private void rebuild() {
        final Context ctx = getContext();
        content.removeAllViews();
        syncBannerText = null;

        addYearSelectorBar(ctx);

        if (syncingServer) {
            addSyncBanner(ctx);
        }

        if (data == null) {
            addLoadingPlaceholder(ctx);
            return;
        }

        if (data.totalMessages == 0 && !syncingServer) {
            addEmptyState(ctx);
            return;
        }

        addHeroCard(ctx, data);
        addSectionPills(ctx);

        if (activeTab == 0 || activeTab == 1) {
            if (!data.topPeople.isEmpty()) {
                addPeersSection(ctx, t("Близкие люди", "Top People"), data.topPeople, activeTab == 1 ? 10 : 5);
            }
            if (!data.topGroups.isEmpty()) {
                addPeersSection(ctx, t("Активные группы", "Top Groups"), data.topGroups, activeTab == 1 ? 10 : 5);
            }
        }
        if (activeTab == 0 || activeTab == 2) {
            addBalanceCard(ctx, data);
            addRhythm24hCard(ctx, data);
            addMonthsCard(ctx, data);
        }
        if (activeTab == 0 || activeTab == 3) {
            addMediaSection(ctx, data);
            if (!data.topEmoji.isEmpty()) {
                addEmojiSection(ctx, data);
            }
        }
        if (activeTab == 0 || activeTab == 4) {
            addShareCardSection(ctx, data);
        }

        final TextView foot = makeText(ctx, 12.5f, IosFonts.regular(), inkSecondary());
        foot.setLineSpacing(dp(2), 1f);
        foot.setGravity(Gravity.CENTER);
        foot.setText(data.fromServer
            ? t("Данные загружены напрямую из вашего аккаунта Telegram и объединены с локальным кэшем. Обработка выполняется только на устройстве.",
                "Loaded directly from your Telegram account and merged with local cache. Processed strictly on this device.")
            : t("Показан локальный кэш устройства. Нажмите «Обновить», чтобы загрузить историю с сервера.",
                "Showing local device cache. Tap Sync to load history from Telegram servers."));
        content.addView(foot, LayoutHelper.createLinear(-1, -2, 28, 18, 28, 4));
    }

    private void addYearSelectorBar(Context ctx) {
        final int curYear = Calendar.getInstance().get(Calendar.YEAR);
        final int[] years = new int[]{curYear, curYear - 1, curYear - 2, 0};
        final HorizontalScrollView hs = new HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        final LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(16), dp(2), dp(16), dp(10));
        final boolean dark = isDark();
        for (int i = 0; i < years.length; i++) {
            final int y = years[i];
            final boolean sel = (targetYear == y);
            final TextView pill = makeText(ctx, 13f, sel ? IosFonts.semibold() : IosFonts.medium(),
                sel ? (dark ? Color.WHITE : accent()) : inkSecondary());
            pill.setText(y > 0 ? String.valueOf(y) : t("Всё время", "All Time"));
            pill.setSingleLine(true);
            pill.setPadding(dp(14), dp(7), dp(14), dp(7));
            pill.setBackground(IosLiquidPillDrawable.filterPill(sel, dark));
            pill.setOnClickListener(v -> {
                if (targetYear != y) {
                    targetYear = y;
                    data = null;
                    updateHeader();
                    startLoad(false);
                }
            });
            bar.addView(pill, LayoutHelper.createLinear(-2, -2, 0, 0, i < years.length - 1 ? 8 : 0, 0));
        }
        hs.addView(bar, new FrameLayout.LayoutParams(-2, -2));
        content.addView(hs, LayoutHelper.createLinear(-1, -2));
    }

    private void addSyncBanner(Context ctx) {
        final LinearLayout banner = new LinearLayout(ctx);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setBackground(new IosLiquidPillDrawable(false, isDark(), accent(), 18));
        banner.setPadding(dp(14), dp(10), dp(14), dp(10));

        final RadialProgressView spin = new RadialProgressView(ctx);
        spin.setSize(dp(16));
        spin.setProgressColor(isDark() ? Color.WHITE : accent());
        banner.addView(spin, LayoutHelper.createLinear(18, 18, 0, 0, 10, 0));

        final TextView tv = makeText(ctx, 13f, IosFonts.medium(), inkPrimary());
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        IosMarquee.enableOnce(tv);
        this.syncBannerText = tv;
        updateSyncBannerText();
        banner.addView(tv, LayoutHelper.createLinear(0, -2, 1f));

        content.addView(banner, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 12));
    }

    private void addLoadingPlaceholder(Context ctx) {
        final LinearLayout box = makeCard(ctx, true);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(24), dp(42), dp(24), dp(42));
        final RadialProgressView spin = new RadialProgressView(ctx);
        spin.setSize(dp(28));
        spin.setProgressColor(accent());
        box.addView(spin, LayoutHelper.createLinear(32, 32, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 14));
        final TextView t1 = makeText(ctx, 17f, IosFonts.semibold(), inkPrimary());
        t1.setText(t("Собираем вашу статистику", "Collecting Your Year"));
        t1.setGravity(Gravity.CENTER);
        box.addView(t1, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 5));
        final TextView t2 = makeText(ctx, 13.5f, IosFonts.regular(), inkSecondary());
        t2.setText(t("Сканируем диалоги с сервера Telegram. Первые цифры появятся через пару секунд.",
            "Scanning dialogs from Telegram servers. Results appear in a few seconds."));
        t2.setGravity(Gravity.CENTER);
        t2.setLineSpacing(dp(2.5f), 1f);
        box.addView(t2, LayoutHelper.createLinear(-1, -2));
        content.addView(box, LayoutHelper.createLinear(-1, -2, 16, 4, 16, 0));
    }

    private void addEmptyState(Context ctx) {
        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackground(new IosLiquidPillDrawable(false, isDark(), 0, 24));
        box.setPadding(dp(24), dp(36), dp(24), dp(32));
        final TextView t1 = makeText(ctx, 18f, IosFonts.semibold(), inkPrimary());
        t1.setText(t("Нет сообщений за период", "No Messages Found"));
        t1.setGravity(Gravity.CENTER);
        box.addView(t1, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
        final TextView t2 = makeText(ctx, 14f, IosFonts.regular(), inkSecondary());
        t2.setText(t("Попробуйте выбрать другой год или нажмите «Обновить» для повторного запроса к серверу.",
            "Try selecting another year or tap Sync to fetch again from the server."));
        t2.setGravity(Gravity.CENTER);
        t2.setLineSpacing(dp(2.5f), 1f);
        box.addView(t2, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 18));

        final TextView retry = makeText(ctx, 15f, IosFonts.semibold(), isDark() ? Color.WHITE : accent());
        retry.setText(t("Загрузить с сервера", "Sync From Server"));
        retry.setPadding(dp(20), dp(11), dp(20), dp(11));
        retry.setBackground(IosLiquidPillDrawable.actionCapsule(true, isDark()));
        retry.setOnClickListener(v -> startLoad(true));
        box.addView(retry, LayoutHelper.createLinear(-2, -2));
        content.addView(box, LayoutHelper.createLinear(-1, -2, 16, 8, 16, 0));
    }

    private void addHeroCard(Context ctx, WrappedData d) {
        final LinearLayout hero = makeCard(ctx, true);
        hero.setPadding(dp(20), dp(22), dp(20), dp(20));

        // User chip row (clean Apple Account style)
        final TLRPC.User me = UserConfig.getInstance(account).getCurrentUser();
        final LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        if (me != null) {
            final BackupImageView av = new BackupImageView(ctx);
            av.setRoundRadius(dp(18));
            final AvatarDrawable ad = new AvatarDrawable();
            ad.setInfo(account, me);
            av.setForUserOrChat(me, ad);
            topRow.addView(av, LayoutHelper.createLinear(36, 36, 0, 0, 10, 0));
        }
        final LinearLayout meta = new LinearLayout(ctx);
        meta.setOrientation(LinearLayout.VERTICAL);
        final TextView nameTv = makeText(ctx, 14.5f, IosFonts.semibold(), inkPrimary());
        nameTv.setText(me != null ? UserObject.getUserName(me) : IosgramConfig.APP_NAME);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(nameTv);
        final TextView badgeTv = makeText(ctx, 12f, IosFonts.regular(), inkSecondary());
        if (d.fromServer) {
            badgeTv.setText((d.partialServer ? t("Сервер (частично)", "Server (partial)") : t("Сервер Telegram", "Telegram server"))
                + " · " + fmt(d.serverDialogsScanned) + " " + t("чатов", "chats"));
        } else {
            badgeTv.setText(t("Локальный кэш", "Local cache"));
        }
        meta.addView(badgeTv);
        topRow.addView(meta, LayoutHelper.createLinear(0, -2, 1f));

        final TextView yearBadge = makeText(ctx, 12.5f, IosFonts.semibold(), isDark() ? Color.WHITE : accent());
        yearBadge.setText(d.year > 0 ? ("❄️ " + d.year) : ("✨ " + t("Всё", "All")));
        yearBadge.setPadding(dp(11), dp(5), dp(11), dp(5));
        yearBadge.setBackground(new IosLiquidPillDrawable(true, isDark(), accent(), -1));
        topRow.addView(yearBadge, LayoutHelper.createLinear(-2, -2));
        hero.addView(topRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));

        // Festive New Year ribbon matching the «Новый год» profile decoration vibe (winter blue / frosted gold)
        final FrameLayout festiveBanner = new FrameLayout(ctx);
        final GradientDrawable fbg = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            isDark()
                ? new int[]{0xFF0E2A47, 0xFF1A4B78, 0xFF12304D}
                : new int[]{0xFFE6F1FC, 0xFFD2E6FA, 0xFFEFF6FF});
        fbg.setCornerRadius(dp(16));
        fbg.setStroke(Math.max(1, dp(0.75f)), isDark() ? 0x44A8D8FF : 0x445BA3E6);
        festiveBanner.setBackground(fbg);
        final View snowDecor = new View(ctx) {
            private final Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final float[][] pts = {
                {0.08f, 0.28f, 3.2f}, {0.19f, 0.72f, 2.0f}, {0.31f, 0.22f, 2.4f},
                {0.46f, 0.65f, 1.8f}, {0.62f, 0.24f, 3.0f}, {0.74f, 0.76f, 2.2f},
                {0.84f, 0.30f, 3.5f}, {0.93f, 0.68f, 2.3f}, {0.54f, 0.18f, 2.6f}
            };
            @Override
            protected void onDraw(Canvas canvas) {
                final int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                final boolean dark = isDark();
                for (int i = 0; i < pts.length; i++) {
                    final float cx = w * pts[i][0], cy = h * pts[i][1], r = dp(pts[i][2]);
                    sp.setColor(i % 3 == 0
                        ? (dark ? 0x66FFE082 : 0x55D49B2A)
                        : (dark ? 0x55CFE8FF : 0x66FFFFFF));
                    if (i % 2 == 0) {
                        sp.setStrokeWidth(Math.max(1f, dp(0.8f)));
                        sp.setStyle(Paint.Style.STROKE);
                        for (int k = 0; k < 3; k++) {
                            double a = Math.PI * k / 3.0;
                            float dx = (float) Math.cos(a) * r, dy = (float) Math.sin(a) * r;
                            canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, sp);
                        }
                    } else {
                        sp.setStyle(Paint.Style.FILL);
                        canvas.drawCircle(cx, cy, r * 0.55f, sp);
                    }
                }
            }
        };
        festiveBanner.addView(snowDecor, LayoutHelper.createFrame(-1, -1));
        final TextView festiveLabel = makeText(ctx, 13f, IosFonts.semibold(), isDark() ? 0xFFEAF5FF : 0xFF154270);
        festiveLabel.setText(org.telegram.messenger.Emoji.replaceEmoji(
            d.year > 0
                ? t("🎄 Итоги " + d.year + " года ✨", "🎄 " + d.year + " Year in Review ✨")
                : t("🎄 Итоги за всё время ✨", "🎄 All-Time Highlights ✨"),
            festiveLabel.getPaint().getFontMetricsInt(), false));
        festiveLabel.setGravity(Gravity.CENTER_VERTICAL);
        festiveLabel.setPadding(dp(14), dp(10), dp(14), dp(10));
        festiveBanner.addView(festiveLabel, LayoutHelper.createFrame(-1, -2, Gravity.CENTER_VERTICAL));
        hero.addView(festiveBanner, LayoutHelper.createLinear(-1, 40, 0, 0, 0, 14));

        // Giant tabular total
        final TextView big = makeText(ctx, 48f, IosFonts.bold(), inkPrimary());
        big.setLetterSpacing(-0.035f);
        big.setText(fmt(d.totalMessages));
        big.setSingleLine(true);
        hero.addView(big, LayoutHelper.createLinear(-1, -2));

        final TextView sub = makeText(ctx, 15.5f, IosFonts.medium(), inkSecondary());
        sub.setText(t("сообщений в ", "messages across ") + fmt(d.totalDialogs) + " " + t("диалогах", "conversations"));
        hero.addView(sub, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));

        if (!d.fromServer || d.partialServer) {
            final TextView loadAllBtn = makeText(ctx, 13.5f, IosFonts.semibold(), isDark() ? Color.WHITE : accent());
            loadAllBtn.setText(t("Загрузить все сообщения за год", "Load all messages for the year"));
            loadAllBtn.setGravity(Gravity.CENTER);
            loadAllBtn.setPadding(dp(14), dp(9), dp(14), dp(9));
            loadAllBtn.setBackground(IosLiquidPillDrawable.actionCapsule(true, isDark()));
            loadAllBtn.setOnClickListener(v -> {
                fullYearScanRequested = true;
                startLoad(true);
            });
            hero.addView(loadAllBtn, LayoutHelper.createLinear(-1, -2, 0, 14, 0, 0));
        }

        content.addView(hero, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 0));

        // 2×2 clean Bento KPI grid
        final int avgPerDay = d.activeDays > 0 ? Math.max(1, Math.round((float) d.totalMessages / d.activeDays)) : d.totalMessages;
        final LinearLayout g1 = new LinearLayout(ctx);
        g1.setOrientation(LinearLayout.HORIZONTAL);
        g1.addView(makeKpiTile(ctx, fmt(d.activeDays), t("Активных дней", "Active Days"), "📅"),
            LayoutHelper.createLinear(0, -2, 1f, 0, 0, 5, 0));
        g1.addView(makeKpiTile(ctx, fmt(avgPerDay), t("В среднем / день", "Daily Average"), "💬"),
            LayoutHelper.createLinear(0, -2, 1f, 5, 0, 0, 0));
        content.addView(g1, LayoutHelper.createLinear(-1, -2, 16, 10, 16, 0));

        final LinearLayout g2 = new LinearLayout(ctx);
        g2.setOrientation(LinearLayout.HORIZONTAL);
        g2.addView(makeKpiTile(ctx, fmt(d.longestStreak), t("Макс. серия дней", "Longest Streak"), "🔥"),
            LayoutHelper.createLinear(0, -2, 1f, 0, 0, 5, 0));
        g2.addView(makeKpiTile(ctx, fmt(d.wordsWritten), t("Слов написано", "Words Written"), "✍️"),
            LayoutHelper.createLinear(0, -2, 1f, 5, 0, 0, 0));
        content.addView(g2, LayoutHelper.createLinear(-1, -2, 16, 10, 16, 0));
    }

    private View makeKpiTile(Context ctx, String value, String label, String emoji) {
        final LinearLayout tile = makeCard(ctx, false);
        tile.setPadding(dp(16), dp(14), dp(16), dp(14));
        final LinearLayout lblRow = new LinearLayout(ctx);
        lblRow.setOrientation(LinearLayout.HORIZONTAL);
        lblRow.setGravity(Gravity.CENTER_VERTICAL);
        final TextView emo = new TextView(ctx);
        emo.setText(org.telegram.messenger.Emoji.replaceEmoji(emoji, emo.getPaint().getFontMetricsInt(), false));
        emo.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        emo.setIncludeFontPadding(false);
        lblRow.addView(emo, LayoutHelper.createLinear(-2, -2, 0, 0, 5, 0));
        final TextView lbl = makeText(ctx, 12f, IosFonts.medium(), inkSecondary());
        lbl.setText(label);
        lbl.setSingleLine(true);
        lbl.setEllipsize(TextUtils.TruncateAt.END);
        IosMarquee.enableOnce(lbl);
        lblRow.addView(lbl, LayoutHelper.createLinear(0, -2, 1f));
        tile.addView(lblRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 5));

        final TextView val = makeText(ctx, 25f, IosFonts.bold(), inkPrimary());
        val.setLetterSpacing(-0.025f);
        val.setText(value);
        val.setSingleLine(true);
        tile.addView(val, LayoutHelper.createLinear(-1, -2));
        return tile;
    }

    private void addSectionPills(Context ctx) {
        final String[] tabs = {
            t("Обзор", "Overview"),
            t("Чаты", "Chats"),
            t("Ритм", "Activity"),
            t("Медиа", "Media"),
            t("Карточка", "Card")
        };
        final HorizontalScrollView hs = new HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        final LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(16), dp(16), dp(16), dp(2));
        final boolean dark = isDark();
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            final boolean sel = (activeTab == idx);
            final TextView p = makeText(ctx, 13.5f, sel ? IosFonts.semibold() : IosFonts.medium(),
                sel ? (dark ? Color.WHITE : accent()) : inkSecondary());
            p.setText(tabs[i]);
            p.setSingleLine(true);
            p.setPadding(dp(15), dp(8), dp(15), dp(8));
            p.setBackground(IosLiquidPillDrawable.filterPill(sel, dark));
            p.setOnClickListener(v -> {
                if (activeTab != idx) {
                    activeTab = idx;
                    rebuild();
                }
            });
            bar.addView(p, LayoutHelper.createLinear(-2, -2, 0, 0, i < tabs.length - 1 ? 8 : 0, 0));
        }
        hs.addView(bar, new FrameLayout.LayoutParams(-2, -2));
        content.addView(hs, LayoutHelper.createLinear(-1, -2));
    }

    private void addPeersSection(Context ctx, String title, List<PeerStat> peers, int limit) {
        final int n = Math.min(limit, peers.size());
        addSectionTitle(ctx, title, fmt(peers.size()));
        final LinearLayout card = makeCard(ctx, false);
        final int maxCount = Math.max(1, peers.get(0).count);
        final MessagesController mc = MessagesController.getInstance(account);

        for (int i = 0; i < n; i++) {
            if (i > 0) {
                final View sep = new View(ctx);
                sep.setBackgroundColor(separatorColor());
                card.addView(sep, LayoutHelper.createLinear(-1, Math.max(1, dp(0.5f)), 70, 0, 0, 0));
            }
            final PeerStat ps = peers.get(i);
            final LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(11), dp(16), dp(11));

            final TextView rank = makeText(ctx, 13f, IosFonts.semibold(), i == 0 ? accent() : inkSecondary());
            rank.setText(String.valueOf(i + 1));
            rank.setGravity(Gravity.CENTER);
            row.addView(rank, LayoutHelper.createLinear(18, -2, 0, 0, 8, 0));

            final BackupImageView av = new BackupImageView(ctx);
            av.setRoundRadius(dp(20));
            final AvatarDrawable ad = new AvatarDrawable();
            if (DialogObject.isUserDialog(ps.dialogId)) {
                final TLRPC.User u = mc.getUser(ps.dialogId);
                if (u != null) {
                    ad.setInfo(account, u);
                    av.setForUserOrChat(u, ad);
                } else {
                    ad.setInfo(ps.dialogId, ps.title, null);
                    av.setImageDrawable(ad);
                }
            } else {
                final TLRPC.Chat c = mc.getChat(-ps.dialogId);
                if (c != null) {
                    ad.setInfo(account, c);
                    av.setForUserOrChat(c, ad);
                } else {
                    ad.setInfo(ps.dialogId, ps.title, null);
                    av.setImageDrawable(ad);
                }
            }
            row.addView(av, LayoutHelper.createLinear(40, 40, 0, 0, 12, 0));

            final LinearLayout mid = new LinearLayout(ctx);
            mid.setOrientation(LinearLayout.VERTICAL);
            final LinearLayout top = new LinearLayout(ctx);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            final TextView nm = makeText(ctx, 15.5f, IosFonts.medium(), inkPrimary());
            nm.setText(!TextUtils.isEmpty(ps.title) ? ps.title : t("Чат", "Chat"));
            nm.setSingleLine(true);
            nm.setEllipsize(TextUtils.TruncateAt.END);
            IosMarquee.enableOnce(nm);
            top.addView(nm, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));
            final TextView cnt = makeText(ctx, 14f, IosFonts.semibold(), inkPrimary());
            cnt.setText(fmt(ps.count));
            cnt.setSingleLine(true);
            top.addView(cnt, LayoutHelper.createLinear(-2, -2));
            mid.addView(top, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 5));

            final ProgressCapsule bar = new ProgressCapsule(ctx, (float) ps.count / maxCount,
                i == 0 ? accent() : secondaryAccent());
            mid.addView(bar, LayoutHelper.createLinear(-1, 5));
            row.addView(mid, LayoutHelper.createLinear(0, -2, 1f));
            card.addView(row, LayoutHelper.createLinear(-1, -2));
        }
        content.addView(card, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 0));
    }

    private void addBalanceCard(Context ctx, WrappedData d) {
        addSectionTitle(ctx, t("Баланс общения", "Conversation Balance"), null);
        final LinearLayout card = makeCard(ctx, true);
        final int total = Math.max(1, d.sentByMe + d.received);
        final int sentPct = Math.round(d.sentByMe * 100f / total);
        final int recvPct = 100 - sentPct;

        final SplitCapsuleBar bar = new SplitCapsuleBar(ctx, (float) d.sentByMe / total, accent(), secondaryAccent());
        card.addView(bar, LayoutHelper.createLinear(-1, 14, 0, 2, 0, 14));

        final LinearLayout leg = new LinearLayout(ctx);
        leg.setOrientation(LinearLayout.HORIZONTAL);
        leg.addView(makeLegendCol(ctx, accent(), t("Отправлено", "Sent"), fmt(d.sentByMe) + " (" + sentPct + "%)"),
            LayoutHelper.createLinear(0, -2, 1f));
        leg.addView(makeLegendCol(ctx, secondaryAccent(), t("Получено", "Received"), fmt(d.received) + " (" + recvPct + "%)"),
            LayoutHelper.createLinear(0, -2, 1f));
        card.addView(leg, LayoutHelper.createLinear(-1, -2));
        content.addView(card, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 0));
    }

    private View makeLegendCol(Context ctx, int color, String label, String val) {
        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        final View dot = new View(ctx);
        final GradientDrawable dd = new GradientDrawable();
        dd.setShape(GradientDrawable.OVAL);
        dd.setColor(color);
        dot.setBackground(dd);
        r.addView(dot, LayoutHelper.createLinear(8, 8, 0, 0, 6, 0));
        r.addView(makeText(ctx, 12.5f, IosFonts.medium(), inkSecondary()));
        ((TextView) r.getChildAt(1)).setText(label);
        col.addView(r, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 2));
        final TextView v = makeText(ctx, 16f, IosFonts.semibold(), inkPrimary());
        v.setText(val);
        col.addView(v);
        return col;
    }

    private void addRhythm24hCard(Context ctx, WrappedData d) {
        final String peakStr = String.format(Locale.US, "%02d:00", d.peakHour);
        addSectionTitle(ctx, t("По часам суток", "Hourly Rhythm"), t("Пик ", "Peak ") + peakStr);
        final LinearLayout card = makeCard(ctx, true);
        final String[] labels = new String[24];
        labels[0] = "00";
        labels[6] = "06";
        labels[12] = "12";
        labels[18] = "18";
        labels[23] = "23";
        card.addView(new CleanBarChart(ctx, d.byHour, d.peakHour, labels, accent()),
            LayoutHelper.createLinear(-1, 132));
        final TextView note = makeText(ctx, 13f, IosFonts.regular(), inkSecondary());
        note.setText(t("Наибольшая активность приходится на ", "Most active around ") + peakStr
            + " (" + fmt(d.byHour[d.peakHour]) + " " + t("сообщ.", "msgs") + ").");
        card.addView(note, LayoutHelper.createLinear(-1, -2, 0, 10, 0, 0));
        content.addView(card, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 0));
    }

    private void addMonthsCard(Context ctx, WrappedData d) {
        final String[] shortMonths = IosgramConfig.isRussian()
            ? new String[]{"Я", "Ф", "М", "А", "М", "И", "И", "А", "С", "О", "Н", "Д"}
            : new String[]{"J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"};
        final String[] fullMonths = IosgramConfig.isRussian()
            ? new String[]{"Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"}
            : new String[]{"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
        addSectionTitle(ctx, t("По месяцам", "Monthly Activity"), fullMonths[d.peakMonth]);
        final LinearLayout card = makeCard(ctx, true);
        card.addView(new CleanBarChart(ctx, d.byMonth, d.peakMonth, shortMonths, secondaryAccent()),
            LayoutHelper.createLinear(-1, 132));
        if (d.busiestDayCount > 0 && d.busiestDayTs > 0) {
            final SimpleDateFormat df = new SimpleDateFormat(
                IosgramConfig.isRussian() ? "d MMMM" : "MMM d", currentLocale());
            final TextView note = makeText(ctx, 13f, IosFonts.regular(), inkSecondary());
            note.setText(t("Рекордный день: ", "Busiest day: ") + df.format(new Date((long) d.busiestDayTs * 1000L))
                + " — " + fmt(d.busiestDayCount) + " " + t("сообщ.", "msgs"));
            card.addView(note, LayoutHelper.createLinear(-1, -2, 0, 10, 0, 0));
        }
        content.addView(card, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 0));
    }

    private void addMediaSection(Context ctx, WrappedData d) {
        addSectionTitle(ctx, t("Медиа и голос", "Media & Voice"), null);
        final LinearLayout card = makeCard(ctx, false);
        addStatRow(ctx, card, false, t("Фото и видео", "Photos & Videos"), fmt(d.photosVideosCount));
        addStatRow(ctx, card, true, t("Голосовые сообщения", "Voice Messages"), fmt(d.voiceCount));
        addStatRow(ctx, card, true, t("Видеосообщения", "Video Notes"), fmt(d.roundCount));
        addStatRow(ctx, card, true, t("Суммарная длительность", "Total Voice & Video"), fmt(d.voiceRoundMinutes) + " " + t("мин", "min"));
        addStatRow(ctx, card, true, t("Стикеры", "Stickers"), fmt(d.stickersCount));
        addStatRow(ctx, card, true, t("Написано символов", "Characters Typed"), fmt(d.charsWritten));
        content.addView(card, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 0));
    }

    private void addStatRow(Context ctx, LinearLayout card, boolean sep, String label, String value) {
        if (sep) {
            final View line = new View(ctx);
            line.setBackgroundColor(separatorColor());
            card.addView(line, LayoutHelper.createLinear(-1, Math.max(1, dp(0.5f)), 18, 0, 0, 0));
        }
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(13), dp(18), dp(13));
        final TextView l = makeText(ctx, 15.5f, IosFonts.regular(), inkPrimary());
        l.setText(label);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        IosMarquee.enableOnce(l);
        row.addView(l, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 12, 0));
        final TextView v = makeText(ctx, 15.5f, IosFonts.semibold(), inkSecondary());
        v.setText(value);
        v.setSingleLine(true);
        row.addView(v, LayoutHelper.createLinear(-2, -2));
        card.addView(row, LayoutHelper.createLinear(-1, -2));
    }

    private void addEmojiSection(Context ctx, WrappedData d) {
        addSectionTitle(ctx, t("Частые эмодзи", "Top Emoji"), null);
        final LinearLayout card = makeCard(ctx, true);
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        final int n = Math.min(5, d.topEmoji.size());
        for (int i = 0; i < n; i++) {
            final Map.Entry<String, Integer> e = d.topEmoji.get(i);
            final LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            final TextView em = makeText(ctx, 28f, IosFonts.regular(), inkPrimary());
            em.setText(Emoji.replaceEmoji(e.getKey(), em.getPaint().getFontMetricsInt(), false));
            col.addView(em);
            final TextView c = makeText(ctx, 12f, IosFonts.semibold(), inkSecondary());
            c.setText(fmt(e.getValue()));
            col.addView(c, LayoutHelper.createLinear(-2, -2, 0, 4, 0, 0));
            row.addView(col, LayoutHelper.createLinear(0, -2, 1f));
        }
        card.addView(row, LayoutHelper.createLinear(-1, -2));
        content.addView(card, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 0));
    }

    private void addShareCardSection(Context ctx, WrappedData d) {
        addSectionTitle(ctx, t("Карточка итогов", "Summary Card"), null);
        final LinearLayout card = makeCard(ctx, true);

        final LinearLayout btns = new LinearLayout(ctx);
        btns.setOrientation(LinearLayout.HORIZONTAL);

        final TextView shareBtn = makeText(ctx, 14.5f, IosFonts.semibold(), isDark() ? Color.WHITE : accent());
        shareBtn.setText(t("Поделиться PNG", "Share PNG"));
        shareBtn.setGravity(Gravity.CENTER);
        shareBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        shareBtn.setBackground(IosLiquidPillDrawable.actionCapsule(true, isDark()));
        shareBtn.setOnClickListener(v -> exportSummaryPng(true));
        btns.addView(shareBtn, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));

        final TextView saveBtn = makeText(ctx, 14.5f, IosFonts.semibold(), inkPrimary());
        saveBtn.setText(t("В галерею", "Save"));
        saveBtn.setGravity(Gravity.CENTER);
        saveBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        saveBtn.setBackground(IosLiquidPillDrawable.actionCapsule(false, isDark()));
        saveBtn.setOnClickListener(v -> exportSummaryPng(false));
        btns.addView(saveBtn, LayoutHelper.createLinear(0, -2, 1f));

        card.addView(btns, LayoutHelper.createLinear(-1, -2));
        content.addView(card, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 0));
    }

    // -------------------------------------------------------------------------
    // Minimalist 1080×1920 iOS 26 PNG Export (matches current Light/Dark theme)
    // -------------------------------------------------------------------------

    private void exportSummaryPng(boolean share) {
        if (data == null) return;
        Bitmap bmp = null;
        try {
            final int W = 1080, H = 1920;
            final boolean dark = isDark();
            bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(bmp);
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            // Clean solid iOS grouped surface
            c.drawColor(dark ? 0xFF000000 : 0xFFF2F2F7);

            final int cBg = dark ? 0xFF1C1C1E : 0xFFFFFFFF;
            final int cStroke = dark ? 0x26FFFFFF : 0x12000000;
            final int ink = dark ? 0xFFFFFFFF : 0xFF000000;
            final int sub = dark ? 0xFF98989D : 0xFF6C6C70;
            final int acc = accent();
            final int pad = 72;

            // Header kicker & year title
            p.setTypeface(IosFonts.semibold());
            p.setTextSize(34f);
            p.setColor(acc);
            c.drawText(IosgramConfig.APP_NAME.toUpperCase(Locale.US), pad, 170, p);

            p.setTypeface(IosFonts.bold());
            p.setTextSize(86f);
            p.setColor(ink);
            c.drawText(data.year > 0 ? (t("Итоги ", "Review ") + data.year) : t("За всё время", "All Time"), pad, 268, p);

            p.setTypeface(IosFonts.regular());
            p.setTextSize(34f);
            p.setColor(sub);
            c.drawText(data.rangeText != null ? data.rangeText : "", pad, 326, p);

            // Hero total card
            drawRoundedCard(c, p, pad, 396, W - pad, 700, 48, cBg, cStroke);
            p.setTypeface(IosFonts.medium());
            p.setTextSize(32f);
            p.setColor(sub);
            c.drawText(t("Всего сообщений", "Total Messages"), pad + 54, 476, p);
            p.setTypeface(IosFonts.bold());
            p.setTextSize(128f);
            p.setColor(ink);
            c.drawText(fmt(data.totalMessages), pad + 54, 608, p);
            p.setTypeface(IosFonts.regular());
            p.setTextSize(32f);
            p.setColor(sub);
            c.drawText(t("в ", "across ") + fmt(data.totalDialogs) + " " + t("диалогах", "conversations"), pad + 54, 662, p);

            // 2×2 Bento grid
            final float gap = 28;
            final float tw = (W - pad * 2 - gap) / 2f;
            final float th = 220;
            final float y1 = 736;
            final int avgDay = data.activeDays > 0 ? Math.max(1, Math.round((float) data.totalMessages / data.activeDays)) : data.totalMessages;
            drawExportMetric(c, p, pad, y1, pad + tw, y1 + th, cBg, cStroke, ink, sub, acc,
                fmt(data.activeDays), t("Активных дней", "Active Days"));
            drawExportMetric(c, p, pad + tw + gap, y1, W - pad, y1 + th, cBg, cStroke, ink, sub, secondaryAccent(),
                fmt(avgDay), t("В среднем / день", "Daily Average"));
            final float y2 = y1 + th + gap;
            drawExportMetric(c, p, pad, y2, pad + tw, y2 + th, cBg, cStroke, ink, sub, orangeAccent(),
                fmt(data.longestStreak), t("Макс. серия", "Longest Streak"));
            drawExportMetric(c, p, pad + tw + gap, y2, W - pad, y2 + th, cBg, cStroke, ink, sub, greenAccent(),
                fmt(data.wordsWritten), t("Слов написано", "Words Written"));

            // Top people card
            final float y3 = y2 + th + 36;
            drawRoundedCard(c, p, pad, y3, W - pad, y3 + 380, 44, cBg, cStroke);
            p.setTypeface(IosFonts.semibold());
            p.setTextSize(34f);
            p.setColor(sub);
            c.drawText(t("Близкие люди", "Top People"), pad + 48, y3 + 68, p);
            final int topN = Math.min(3, data.topPeople.size());
            if (topN == 0) {
                p.setTypeface(IosFonts.regular());
                p.setTextSize(36f);
                p.setColor(sub);
                c.drawText("—", pad + 48, y3 + 150, p);
            } else {
                for (int i = 0; i < topN; i++) {
                    final PeerStat ps = data.topPeople.get(i);
                    final float ry = y3 + 148 + i * 92;
                    p.setTypeface(IosFonts.bold());
                    p.setTextSize(38f);
                    p.setColor(i == 0 ? acc : sub);
                    c.drawText(String.valueOf(i + 1), pad + 48, ry, p);
                    p.setTypeface(IosFonts.semibold());
                    p.setTextSize(40f);
                    p.setColor(ink);
                    String nm = ps.title != null ? ps.title : "";
                    if (nm.length() > 22) nm = nm.substring(0, 21) + "…";
                    c.drawText(nm, pad + 106, ry, p);
                    final String cv = fmt(ps.count);
                    p.setTextSize(36f);
                    p.setColor(sub);
                    c.drawText(cv, W - pad - 48 - p.measureText(cv), ry, p);
                }
            }

            // Monthly micro-chart card
            final float y4 = y3 + 412;
            drawRoundedCard(c, p, pad, y4, W - pad, y4 + 190, 40, cBg, cStroke);
            int maxM = 1;
            for (int v : data.byMonth) if (v > maxM) maxM = v;
            final float bx0 = pad + 54;
            final float bwArea = W - pad * 2 - 108;
            final float slot = bwArea / 12f;
            final float barW = slot * 0.56f;
            for (int m = 0; m < 12; m++) {
                final float bh = Math.max(12f, 110f * data.byMonth[m] / maxM);
                final float bl = bx0 + m * slot + (slot - barW) / 2f;
                p.setColor(m == data.peakMonth ? acc : (dark ? 0x44FFFFFF : 0x26000000));
                c.drawRoundRect(new RectF(bl, y4 + 146 - bh, bl + barW, y4 + 146), barW / 2f, barW / 2f, p);
            }

            // Footer caption
            p.setTypeface(IosFonts.regular());
            p.setTextSize(28f);
            p.setColor(sub);
            final String peakLabel = t("Пик активности: ", "Peak hour: ") + String.format(Locale.US, "%02d:00", data.peakHour);
            c.drawText(peakLabel, pad, H - 82, p);
            final String brand = IosgramConfig.APP_NAME;
            c.drawText(brand, W - pad - p.measureText(brand), H - 82, p);

            final File dir = new File(getContext().getCacheDir(), "wrapped");
            if (!dir.exists()) dir.mkdirs();
            final File f = new File(dir, "iosgram-review-" + (targetYear > 0 ? targetYear : "all") + ".png");
            try (FileOutputStream fos = new FileOutputStream(f)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 96, fos);
            }
            if (share) {
                final Uri uri = FileProvider.getUriForFile(getContext(), ApplicationLoader.getApplicationId() + ".provider", f);
                final Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType("image/png");
                intent.putExtra(Intent.EXTRA_STREAM, uri);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (getContext() instanceof Activity) {
                    getContext().startActivity(Intent.createChooser(intent, t("Поделиться итогами", "Share Review")));
                }
            } else {
                MediaController.saveFile(f.getAbsolutePath(), getContext(), 0, null, "image/png", null);
                Toast.makeText(getContext(), t("Карточка сохранена в галерею", "Summary card saved to gallery"), Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (bmp != null) bmp.recycle();
        }
    }

    private static void drawRoundedCard(Canvas c, Paint p, float l, float tY, float r, float b, float rad, int fill, int stroke) {
        final RectF rf = new RectF(l, tY, r, b);
        p.setStyle(Paint.Style.FILL);
        p.setColor(fill);
        c.drawRoundRect(rf, rad, rad, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setColor(stroke);
        c.drawRoundRect(rf, rad, rad, p);
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawExportMetric(Canvas c, Paint p, float l, float tY, float r, float b,
                                         int fill, int stroke, int ink, int sub, int dotColor,
                                         String value, String label) {
        drawRoundedCard(c, p, l, tY, r, b, 40, fill, stroke);
        p.setColor(dotColor);
        c.drawCircle(l + 52, tY + 62, 10f, p);
        p.setTypeface(IosFonts.medium());
        p.setTextSize(29f);
        p.setColor(sub);
        c.drawText(label, l + 76, tY + 72, p);
        p.setTypeface(IosFonts.bold());
        p.setTextSize(68f);
        p.setColor(ink);
        c.drawText(value, l + 44, tY + 168, p);
    }

    // -------------------------------------------------------------------------
    // Minimal custom Swift-Charts-style vector views
    // -------------------------------------------------------------------------

    private static final class CloseCircle extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cross = new Paint(Paint.ANTI_ALIAS_FLAG);

        CloseCircle(Context ctx) {
            super(ctx);
            cross.setStyle(Paint.Style.STROKE);
            cross.setStrokeCap(Paint.Cap.ROUND);
            cross.setStrokeWidth(dp(1.9f));
        }

        @Override
        protected void onDraw(Canvas c) {
            final boolean dark = isDark();
            final float cx = getWidth() / 2f;
            final float cy = getHeight() / 2f;
            final float r = Math.min(cx, cy) - dp(1);
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(dark ? 0x2BFFFFFF : 0xD9FFFFFF);
            c.drawCircle(cx, cy, r, fill);
            fill.setStyle(Paint.Style.STROKE);
            fill.setStrokeWidth(Math.max(1f, dp(0.7f)));
            fill.setColor(dark ? 0x3DFFFFFF : 0x1A000000);
            c.drawCircle(cx, cy, r, fill);
            cross.setColor(dark ? 0xFFEBEBF5 : 0xFF1C1C1E);
            final float d = dp(5.2f);
            c.drawLine(cx - d, cy - d, cx + d, cy + d, cross);
            c.drawLine(cx + d, cy - d, cx - d, cy + d, cross);
        }
    }

    private static final class ProgressCapsule extends View {
        private final float ratio;
        private final int color;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        ProgressCapsule(Context ctx, float ratio, int color) {
            super(ctx);
            this.ratio = Math.max(0.04f, Math.min(1f, ratio));
            this.color = color;
        }

        @Override
        protected void onDraw(Canvas c) {
            final float h = getHeight();
            final float r = h / 2f;
            paint.setColor(isDark() ? 0x1FFFFFFF : 0x12000000);
            rf.set(0, 0, getWidth(), h);
            c.drawRoundRect(rf, r, r, paint);
            paint.setColor(color);
            rf.set(0, 0, Math.max(h, getWidth() * ratio), h);
            c.drawRoundRect(rf, r, r, paint);
        }
    }

    private static final class SplitCapsuleBar extends View {
        private final float leftRatio;
        private final int leftColor;
        private final int rightColor;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final Path clip = new Path();

        SplitCapsuleBar(Context ctx, float leftRatio, int leftColor, int rightColor) {
            super(ctx);
            this.leftRatio = Math.max(0f, Math.min(1f, leftRatio));
            this.leftColor = leftColor;
            this.rightColor = rightColor;
        }

        @Override
        protected void onDraw(Canvas c) {
            final float w = getWidth();
            final float h = getHeight();
            final float r = h / 2f;
            final float gap = dp(2.5f);
            final float split = w * leftRatio;
            clip.reset();
            rf.set(0, 0, w, h);
            clip.addRoundRect(rf, r, r, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            paint.setColor(rightColor);
            c.drawRect(0, 0, w, h, paint);
            paint.setColor(leftColor);
            c.drawRect(0, 0, Math.max(0, split - gap / 2f), h, paint);
            if (leftRatio > 0.02f && leftRatio < 0.98f) {
                paint.setColor(cardBg());
                c.drawRect(split - gap / 2f, 0, split + gap / 2f, h, paint);
            }
            c.restore();
        }
    }

    private static final class CleanBarChart extends View {
        private final int[] values;
        private final int highlightIndex;
        private final String[] labels;
        private final int color;
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        CleanBarChart(Context ctx, int[] values, int highlightIndex, String[] labels, int color) {
            super(ctx);
            this.values = values;
            this.highlightIndex = highlightIndex;
            this.labels = labels;
            this.color = color;
            gridPaint.setStrokeWidth(Math.max(1f, dp(0.5f)));
            labelPaint.setTypeface(IosFonts.regular());
            labelPaint.setTextSize(dp(10.5f));
            labelPaint.setTextAlign(Paint.Align.CENTER);
        }

        @Override
        protected void onDraw(Canvas c) {
            final int n = values.length;
            if (n == 0) return;
            final boolean dark = isDark();
            final float w = getWidth();
            final float bottomAxis = dp(20);
            final float topPad = dp(8);
            final float chartH = Math.max(1f, getHeight() - bottomAxis - topPad);

            gridPaint.setColor(dark ? 0x1AFFFFFF : 0x12000000);
            c.drawLine(0, topPad + chartH, w, topPad + chartH, gridPaint);
            c.drawLine(0, topPad + chartH * 0.5f, w, topPad + chartH * 0.5f, gridPaint);

            int max = 1;
            for (int v : values) if (v > max) max = v;

            final float slot = w / n;
            final float barW = Math.max(dp(3), slot * (n > 14 ? 0.58f : 0.52f));
            final int mutedColor = dark ? 0x38FFFFFF : 0x24000000;
            labelPaint.setColor(inkSecondary());

            for (int i = 0; i < n; i++) {
                final float cx = i * slot + slot / 2f;
                final float frac = (float) values[i] / max;
                final float bh = values[i] > 0 ? Math.max(dp(4), chartH * frac) : dp(2);
                barPaint.setColor(i == highlightIndex ? color : (values[i] > 0 ? withAlpha(color, dark ? 0.42f : 0.34f) : mutedColor));
                rf.set(cx - barW / 2f, topPad + chartH - bh, cx + barW / 2f, topPad + chartH);
                c.drawRoundRect(rf, barW / 2f, barW / 2f, barPaint);
                if (labels != null && i < labels.length && labels[i] != null) {
                    c.drawText(labels[i], cx, getHeight() - dp(3), labelPaint);
                }
            }
        }

        private static int withAlpha(int c, float a) {
            final int al = Math.max(0, Math.min(255, Math.round(a * 255f)));
            return (c & 0x00FFFFFF) | (al << 24);
        }
    }

    // -------------------------------------------------------------------------
    // Hybrid SQLite + Telegram Server MTProto Collector (deduplicated by dialog+mid)
    // -------------------------------------------------------------------------

    private interface ProgressListener {
        void onProgress(int dialogsDone, int dialogsTotal, int messagesCount);
    }

    private static final class DialogCandidate {
        final long dialogId;
        final TLRPC.InputPeer inputPeer;
        final int lastDate;

        DialogCandidate(long dialogId, TLRPC.InputPeer inputPeer, int lastDate) {
            this.dialogId = dialogId;
            this.inputPeer = inputPeer;
            this.lastDate = lastDate;
        }
    }

    private static final class CollectorState {
        final int account;
        final int year;
        final long selfId;
        final int startTs;
        final int endTs;

        final HashMap<Long, BitSet> seenIds = new HashMap<>();
        final HashMap<Long, Integer> peerCounts = new HashMap<>();
        final HashMap<Long, Integer> peerSent = new HashMap<>();
        final HashMap<Integer, Integer> dayCounts = new HashMap<>();
        final HashMap<String, Integer> emojiCounts = new HashMap<>();
        final BitSet dayBits = new BitSet();
        final Calendar cal = Calendar.getInstance();

        int totalMessages;
        int sentByMe;
        int received;
        long charsWritten;
        long wordsWritten;
        int voiceCount;
        int roundCount;
        int totalVoiceSec;
        int stickersCount;
        int photosVideosCount;
        int busiestDayCount;
        int busiestDayTs;
        int nightMessages;
        int morningMessages;
        int serverDialogsScanned;
        int serverDialogsTotal;
        final int[] byHour = new int[24];
        final int[] byMonth = new int[12];

        CollectorState(int account, int year) {
            this.account = account;
            this.year = year;
            this.selfId = UserConfig.getInstance(account).getClientUserId();
            int s = 0;
            int e = (int) (System.currentTimeMillis() / 1000L) + 60;
            if (year > 0) {
                final Calendar now = Calendar.getInstance();
                final Calendar c = Calendar.getInstance();
                c.set(year, Calendar.JANUARY, 1, 0, 0, 0);
                c.set(Calendar.MILLISECOND, 0);
                s = (int) (c.getTimeInMillis() / 1000L);
                if (year < now.get(Calendar.YEAR)) {
                    c.set(year + 1, Calendar.JANUARY, 1, 0, 0, 0);
                    e = (int) (c.getTimeInMillis() / 1000L);
                }
            }
            this.startTs = s;
            this.endTs = e;
        }

        private boolean shouldSkipDialog(long did) {
            if (did == 0 || did == selfId || did == 777000L) return true;
            final MessagesController mc = MessagesController.getInstance(account);
            if (DialogObject.isUserDialog(did)) {
                final TLRPC.User u = mc.getUser(did);
                return u != null && u.bot;
            }
            if (DialogObject.isChatDialog(did)) {
                final TLRPC.Chat c = mc.getChat(-did);
                return c != null && ChatObject.isChannelAndNotMegaGroup(c);
            }
            return false;
        }

        private void recordMessage(long uid, int mid, boolean out, int date, TLRPC.Message msg) {
            if (date < startTs || date > endTs) return;
            if (shouldSkipDialog(uid)) return;
            if (mid > 0) {
                BitSet bs = seenIds.get(uid);
                if (bs == null) {
                    bs = new BitSet();
                    seenIds.put(uid, bs);
                }
                if (bs.get(mid)) return;
                bs.set(mid);
            }
            totalMessages++;
            if (out) {
                sentByMe++;
                incLong(peerSent, uid);
            } else {
                received++;
            }
            incLong(peerCounts, uid);

            cal.setTimeInMillis((long) date * 1000L);
            final int hour = cal.get(Calendar.HOUR_OF_DAY);
            byHour[hour]++;
            if (hour < 6) nightMessages++;
            else if (hour < 12) morningMessages++;
            byMonth[cal.get(Calendar.MONTH)]++;

            final int dayKey = date / 86400;
            if (dayKey > 0) {
                dayBits.set(dayKey);
                final Integer prevD = dayCounts.get(dayKey);
                final int nextD = prevD == null ? 1 : prevD + 1;
                dayCounts.put(dayKey, nextD);
                if (nextD > busiestDayCount) {
                    busiestDayCount = nextD;
                    busiestDayTs = date;
                }
            }

            if (msg != null) {
                if (out && !TextUtils.isEmpty(msg.message)) {
                    final String txt = msg.message.trim();
                    if (!txt.isEmpty()) {
                        charsWritten += txt.length();
                        wordsWritten += countWordsFast(txt);
                    }
                    collectEmojis(txt, emojiCounts);
                }
                if (MessageObject.isVoiceMessage(msg)) {
                    voiceCount++;
                    totalVoiceSec += (int) MessageObject.getDocumentDuration(MessageObject.getDocument(msg));
                } else if (MessageObject.isRoundVideoMessage(msg)) {
                    roundCount++;
                    totalVoiceSec += (int) MessageObject.getDocumentDuration(MessageObject.getDocument(msg));
                } else if (MessageObject.isStickerMessage(msg) || MessageObject.isAnimatedStickerMessage(msg)) {
                    stickersCount++;
                } else if (msg.media instanceof TLRPC.TL_messageMediaPhoto || MessageObject.isVideoMessage(msg)) {
                    photosVideosCount++;
                }
            }
        }

        void collectLocalSqlite() {
            SQLiteCursor cursor = null;
            try {
                cursor = MessagesStorage.getInstance(account).getDatabase().queryFinalized(
                    "SELECT uid, mid, out, date, data FROM messages_v2 WHERE date >= ? AND date <= ? ORDER BY date DESC LIMIT 120000",
                    startTs, endTs
                );
                while (cursor.next()) {
                    final long uid = cursor.longValue(0);
                    final int mid = cursor.intValue(1);
                    final boolean out = cursor.intValue(2) == 1;
                    final int date = cursor.intValue(3);
                    if (shouldSkipDialog(uid)) continue;
                    TLRPC.Message msg = null;
                    final NativeByteBuffer buf = cursor.byteBufferValue(4);
                    if (buf != null) {
                        try {
                            msg = TLRPC.Message.TLdeserialize(buf, buf.readInt32(false), false);
                        } catch (Throwable ignore) {
                        } finally {
                            buf.reuse();
                        }
                    }
                    recordMessage(uid, mid, out, date, msg);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) cursor.dispose();
            }
        }

        boolean collectFromServer(AtomicBoolean cancel, AtomicBoolean stop, ProgressListener listener) {
            final MessagesController mc = MessagesController.getInstance(account);
            final ConnectionsManager cm = ConnectionsManager.getInstance(account);
            final HashMap<Long, DialogCandidate> map = new HashMap<>();

            // Fetch active dialogs from main list (folder 0) and archive (folder 1)
            final int[] folders = {0, 1};
            for (int folder : folders) {
                int offsetDate = 0;
                int offsetId = 0;
                TLRPC.InputPeer offsetPeer = new TLRPC.TL_inputPeerEmpty();
                for (int page = 0; page < MAX_DIALOG_PAGES; page++) {
                    if (cancel.get() || stop.get()) return false;
                    final TLRPC.TL_messages_getDialogs req = new TLRPC.TL_messages_getDialogs();
                    req.limit = 100;
                    req.offset_date = offsetDate;
                    req.offset_id = offsetId;
                    req.offset_peer = offsetPeer;
                    req.exclude_pinned = false;
                    if (folder != 0) {
                        req.flags |= 2;
                        req.folder_id = folder;
                    }
                    final Object resp = sendSync(cm, req, 15);
                    if (!(resp instanceof TLRPC.messages_Dialogs)) break;
                    final TLRPC.messages_Dialogs res = (TLRPC.messages_Dialogs) resp;
                    if (res.users != null && !res.users.isEmpty()) mc.putUsers(res.users, false);
                    if (res.chats != null && !res.chats.isEmpty()) mc.putChats(res.chats, false);
                    if (res.dialogs == null || res.dialogs.isEmpty()) break;

                    final HashMap<Long, Integer> topDates = new HashMap<>();
                    if (res.messages != null) {
                        for (TLRPC.Message m : res.messages) {
                            final long did = DialogObject.getPeerDialogId(m.peer_id);
                            final Integer cur = topDates.get(did);
                            if (cur == null || m.date > cur) topDates.put(did, m.date);
                        }
                    }

                    int oldestDate = Integer.MAX_VALUE;
                    int oldestId = 0;
                    TLRPC.InputPeer oldestPeer = null;
                    for (TLRPC.Dialog dlg : res.dialogs) {
                        final long did = DialogObject.getPeerDialogId(dlg.peer);
                        final Integer td = topDates.get(did);
                        final int lastDate = td != null ? td : dlg.last_message_date;
                        if (lastDate > 0 && lastDate < oldestDate) {
                            oldestDate = lastDate;
                            oldestId = dlg.top_message;
                            oldestPeer = mc.getInputPeer(did);
                        }
                        if (shouldSkipDialog(did)) continue;
                        if (year > 0 && lastDate > 0 && lastDate < startTs) continue;
                        final TLRPC.InputPeer ip = mc.getInputPeer(did);
                        if (ip != null && !(ip instanceof TLRPC.TL_inputPeerEmpty)) {
                            map.put(did, new DialogCandidate(did, ip, lastDate));
                        }
                    }
                    if (res.dialogs.size() < 100 || oldestPeer == null || oldestDate == Integer.MAX_VALUE) break;
                    if (year > 0 && oldestDate < startTs) break;
                    offsetDate = oldestDate;
                    offsetId = oldestId;
                    offsetPeer = oldestPeer;
                }
            }

            final boolean fullMode = fullYearScanRequested;
            fullYearScanRequested = false;
            final int maxDialogs = fullMode ? FULL_DIALOGS_TO_SCAN : MAX_DIALOGS_TO_SCAN;
            final int maxPages = fullMode ? FULL_PAGES_PER_DIALOG : MAX_PAGES_PER_DIALOG;
            final List<DialogCandidate> list = new ArrayList<>(map.values());
            Collections.sort(list, (a, b) -> Integer.compare(b.lastDate, a.lastDate));
            final int totalToScan = Math.min(list.size(), maxDialogs);
            this.serverDialogsTotal = totalToScan;
            if (listener != null) listener.onProgress(0, totalToScan, totalMessages);

            boolean fullDone = (list.size() <= maxDialogs);
            for (int i = 0; i < totalToScan; i++) {
                if (cancel.get() || stop.get()) return false;
                final DialogCandidate dc = list.get(i);
                int offsetId = 0;
                int offsetDate = (year > 0 && year < Calendar.getInstance().get(Calendar.YEAR)) ? endTs : 0;

                for (int page = 0; page < maxPages; page++) {
                    if (cancel.get() || stop.get()) return false;
                    final TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
                    req.peer = dc.inputPeer;
                    req.offset_id = offsetId;
                    req.offset_date = offsetDate;
                    req.limit = 100;
                    final Object resp = sendSync(cm, req, 15);
                    if (resp instanceof TLRPC.TL_error) {
                        final String err = ((TLRPC.TL_error) resp).text;
                        if (err != null && err.startsWith("FLOOD_WAIT_")) {
                            int sec = 3;
                            try { sec = Integer.parseInt(err.substring(11)); } catch (Throwable ignore) {}
                            if (sec > 15) {
                                fullDone = false;
                                return false;
                            }
                            try { Thread.sleep((sec + 1) * 1000L); } catch (InterruptedException ie) { return false; }
                            page--;
                            continue;
                        }
                        break;
                    }
                    if (!(resp instanceof TLRPC.messages_Messages)) break;
                    final TLRPC.messages_Messages res = (TLRPC.messages_Messages) resp;
                    if (res.users != null && !res.users.isEmpty()) mc.putUsers(res.users, false);
                    if (res.chats != null && !res.chats.isEmpty()) mc.putChats(res.chats, false);
                    if (res.messages == null || res.messages.isEmpty()) break;

                    int minId = Integer.MAX_VALUE;
                    boolean hitBeforeStart = false;
                    for (TLRPC.Message m : res.messages) {
                        if (m.id < minId) minId = m.id;
                        if (m instanceof TLRPC.TL_messageEmpty || m instanceof TLRPC.TL_messageService) continue;
                        if (year > 0 && m.date < startTs) {
                            hitBeforeStart = true;
                            continue;
                        }
                        final boolean out = m.out || (m.from_id != null && DialogObject.getPeerDialogId(m.from_id) == selfId);
                        recordMessage(dc.dialogId, m.id, out, m.date, m);
                    }
                    if (hitBeforeStart || res.messages.size() < 100 || minId == Integer.MAX_VALUE) break;
                    offsetId = minId;
                    offsetDate = 0;
                    if (page == maxPages - 1) fullDone = false;
                    try { Thread.sleep(35); } catch (InterruptedException ie) { return false; }
                }
                serverDialogsScanned = i + 1;
                if (listener != null) listener.onProgress(serverDialogsScanned, totalToScan, totalMessages);
            }
            return fullDone;
        }

        private static Object sendSync(ConnectionsManager cm, org.telegram.tgnet.TLObject req, int timeoutSec) {
            final AtomicReference<Object> ref = new AtomicReference<>();
            final CountDownLatch latch = new CountDownLatch(1);
            cm.sendRequest(req, (res, err) -> {
                ref.set(err != null ? err : res);
                latch.countDown();
            });
            try {
                latch.await(timeoutSec, TimeUnit.SECONDS);
            } catch (InterruptedException ignore) {
            }
            return ref.get();
        }

        WrappedData snapshot(boolean fromServer, boolean partial) {
            final WrappedData d = new WrappedData();
            d.year = year;
            d.rangeText = dateRangeLabel(year);
            d.totalMessages = totalMessages;
            d.sentByMe = sentByMe;
            d.received = received;
            d.totalDialogs = peerCounts.size();
            d.serverDialogsScanned = serverDialogsScanned;
            d.serverDialogsTotal = serverDialogsTotal;
            d.fromServer = fromServer;
            d.partialServer = partial;
            d.charsWritten = charsWritten;
            d.wordsWritten = wordsWritten;
            d.voiceCount = voiceCount;
            d.roundCount = roundCount;
            d.voiceRoundMinutes = Math.max(0, Math.round(totalVoiceSec / 60f));
            d.stickersCount = stickersCount;
            d.photosVideosCount = photosVideosCount;
            d.busiestDayCount = busiestDayCount;
            d.busiestDayTs = busiestDayTs;
            d.nightMessages = nightMessages;
            d.morningMessages = morningMessages;
            System.arraycopy(byHour, 0, d.byHour, 0, 24);
            System.arraycopy(byMonth, 0, d.byMonth, 0, 12);

            d.activeDays = dayBits.cardinality();
            int curStreak = 0, bestStreak = 0, prevDay = -2;
            for (int bit = dayBits.nextSetBit(0); bit >= 0; bit = dayBits.nextSetBit(bit + 1)) {
                if (bit == prevDay + 1) curStreak++;
                else curStreak = 1;
                if (curStreak > bestStreak) bestStreak = curStreak;
                prevDay = bit;
            }
            d.longestStreak = bestStreak;

            int bestH = 0;
            for (int h = 0; h < 24; h++) if (byHour[h] > byHour[bestH]) bestH = h;
            d.peakHour = bestH;

            int bestM = 0;
            for (int m = 0; m < 12; m++) if (byMonth[m] > byMonth[bestM]) bestM = m;
            d.peakMonth = bestM;

            final MessagesController mc = MessagesController.getInstance(account);
            for (Map.Entry<Long, Integer> e : peerCounts.entrySet()) {
                final long did = e.getKey();
                final int cnt = e.getValue();
                final Integer sc = peerSent.get(did);
                final int sent = sc == null ? 0 : sc;
                if (DialogObject.isUserDialog(did)) {
                    final TLRPC.User u = mc.getUser(did);
                    if (u != null && !u.bot) {
                        d.topPeople.add(new PeerStat(did, UserObject.getUserName(u), cnt, sent));
                    }
                } else if (DialogObject.isChatDialog(did)) {
                    final TLRPC.Chat c = mc.getChat(-did);
                    if (c != null && !ChatObject.isChannelAndNotMegaGroup(c) && !TextUtils.isEmpty(c.title)) {
                        d.topGroups.add(new PeerStat(did, c.title, cnt, sent));
                    }
                }
            }
            Collections.sort(d.topPeople, (a, b) -> Integer.compare(b.count, a.count));
            Collections.sort(d.topGroups, (a, b) -> Integer.compare(b.count, a.count));
            d.topEmoji.addAll(emojiCounts.entrySet());
            Collections.sort(d.topEmoji, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
            return d;
        }
    }

    private static void incLong(HashMap<Long, Integer> map, long key) {
        final Integer prev = map.get(key);
        map.put(key, prev == null ? 1 : prev + 1);
    }

    private static int countWordsFast(String s) {
        int count = 0;
        boolean inWord = false;
        final int n = s.length();
        for (int i = 0; i < n; i++) {
            final boolean ws = Character.isWhitespace(s.charAt(i));
            if (!ws && !inWord) {
                count++;
                inWord = true;
            } else if (ws) {
                inWord = false;
            }
        }
        return count;
    }

    private static void collectEmojis(String s, HashMap<String, Integer> map) {
        final int len = s.length();
        for (int i = 0; i < len; ) {
            final int cp = s.codePointAt(i);
            final int charCount = Character.charCount(cp);
            if ((cp >= 0x1F300 && cp <= 0x1FAFF) || (cp >= 0x2600 && cp <= 0x27BF)) {
                final String em = new String(Character.toChars(cp));
                final Integer prev = map.get(em);
                map.put(em, prev == null ? 1 : prev + 1);
            }
            i += charCount;
        }
    }
}
