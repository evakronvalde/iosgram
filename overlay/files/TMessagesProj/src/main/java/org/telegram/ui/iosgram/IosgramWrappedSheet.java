package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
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
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosStrings;

import java.io.File;
import java.io.FileOutputStream;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Phase 8 #2: Full iOS 26 + New Year «Year in Review (Wrapped)» experience.
 *
 * <ul>
 *   <li>Scans ALL real dialogs across the entire selected year (main + archive via MTProto
 *       {@code messages.getDialogs} + {@code messages.getHistory}) merged &amp; deduplicated with local SQLite —
 *       never limited to previously opened chat stats.</li>
 *   <li>Dedicated festive loading screen («готовим итоги…» with rotating captions &amp; live counters).</li>
 *   <li>Current wrapped year opens in Spotify/VK/TG-style swipeable glassy story cards over an animated
 *       {@link IosgramWrappedWinterView} (gradients, floating 3D liquid snowflakes &amp; fir trees, falling snow),
 *       backed by real GPU Liquid Glass on API 31+ for floating controls &amp; chrome.</li>
 *   <li>Past years default to a clean simplified stats-style layout (matching Settings / {@link IosgramStatsSheet}
 *       inset-grouped cards &amp; {@link IosColors#accent()}) with a prominent «показать карточки» toggle.</li>
 *   <li>Tracks top real stickers (rendered via {@link BackupImageView}), top emoji, full media breakdown,
 *       chronotype, 24h rhythm, 12-month bar chart, streaks, top peers/groups with real avatars,
 *       top vocabulary words, archetype, original calculated insights, and 1080×1920 festive PNG export.</li>
 * </ul>
 */
public class IosgramWrappedSheet extends BottomSheet {

    private static final String KEY_FORCE_SHOW = "wrapped_force_show";
    // Phase 9 #1: no artificial caps on dialogs, pages, or SQLite rows — count ALL messages across ALL chats & channels.
    private static final int CARD_COUNT = 8;
    private static final HashMap<String, WrappedData> SESSION_CACHE = new HashMap<>();

    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
        // Russian stop words
        "этот", "этого", "этой", "этом", "меня", "тебя", "тебе", "себя", "себе", "него", "неё",
        "ними", "нами", "вами", "было", "была", "были", "быть", "будет", "буду", "будем", "будут", "очень",
        "просто", "если", "когда", "чтобы", "чтоб", "потом", "потому", "только", "даже", "тоже", "также",
        "через", "после", "перед", "между", "вообще", "конечно", "может", "можно", "нужно", "надо", "есть",
        "нет", "здесь", "там", "куда", "откуда", "почему", "зачем", "какой", "какая", "какие", "который",
        "которая", "которые", "свой", "свою", "свои", "весь", "всего", "всех", "всё", "все", "еще", "ещё",
        "уже", "или", "либо", "хотя", "пока", "вдруг", "вроде", "типа", "короче", "ладно", "давай", "значит",
        "сейчас", "сегодня", "завтра", "вчера", "кстати", "нибудь", "ничего", "никто", "всегда", "никогда",
        "много", "мало", "больше", "меньше", "лучше", "хуже", "https", "http", "www", "tme",
        // English stop words
        "this", "that", "with", "from", "have", "they", "them", "their", "what", "when", "where", "which",
        "there", "here", "about", "would", "could", "should", "will", "just", "like", "know", "think",
        "your", "youre", "dont", "cant", "wont", "didnt", "been", "were", "more", "some", "very", "also",
        "into", "only", "then", "than", "because", "really", "actually", "maybe", "still", "good", "okay", "yeah"
    ));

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

    // ---- Data Model ---------------------------------------------------------------------------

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
        public int peakWeekday; // 0=Mon .. 6=Sun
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

    // ---- Instance state -----------------------------------------------------------------------

    private final int account;
    private final int defaultWrappedYear;
    private int targetYear;
    private boolean cardMode;
    private boolean showPartialEarly;
    private int currentCard = 0;

    private WrappedData data;
    private boolean syncingServer;
    private boolean loadingLocal;
    private int progressDialogsDone;
    private int progressDialogsTotal;
    private int progressMessages;
    private int loadingCaptionIdx;
    private AtomicBoolean activeCancel = new AtomicBoolean(false);
    private AtomicBoolean stopRequested = new AtomicBoolean(false);

    private int topInsetPx;
    private int bottomInsetPx;

    private final FrameLayout rootView;
    private final IosgramWrappedWinterView winterView;
    private final FrameLayout statsContainer;
    private final ScrollView statsScroll;
    private final LinearLayout statsContent;
    private final FrameLayout cardsContainer;
    private final LinearLayout storyBarsRow;
    private final FrameLayout cardHost;
    private final FrameLayout loadingOverlay;

    private final LinearLayout topChrome;
    private final TextView titleView;
    private final TextView modeToggleBtn;
    private final TextView refreshBtn;
    private final View closeBtn;

    private TextView loadingCaptionView;
    private TextView loadingCounterView;
    private View loadingProgressFill;
    private TextView loadingEarlyBtn;
    private TextView syncInlineBanner;
    private TextView cardNavCounter;

    private org.telegram.utils.glass.GlassEngine glassEngine;
    private org.telegram.utils.glass.BaseFragmentSimpleGlass simpleGlass;
    private Drawable cachedCloseGlassBg;
    private int floodWaitRemainingSec;

    /** Phase 9 #1: redraw TextViews as soon as Telegram's async emoji sprite sheets finish loading (no gray circles!). */
    private final org.telegram.messenger.NotificationCenter.NotificationCenterDelegate emojiLoadedDelegate =
        new org.telegram.messenger.NotificationCenter.NotificationCenterDelegate() {
            @Override
            public void didReceivedNotification(int id, int acc, Object... args) {
                invalidateTree(IosgramWrappedSheet.this.rootView);
            }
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

    private final Runnable captionRotateRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isShowing() || loadingOverlay.getVisibility() != View.VISIBLE || loadingCaptionView == null) {
                return;
            }
            loadingCaptionIdx = (loadingCaptionIdx + 1) % loadingCaptions().length;
            final String next = loadingCaptions()[loadingCaptionIdx];
            loadingCaptionView.animate().alpha(0f).setDuration(220).withEndAction(() -> {
                if (loadingCaptionView == null) return;
                loadingCaptionView.setText(next);
                loadingCaptionView.animate().alpha(1f).setDuration(260).start();
            }).start();
            AndroidUtilities.runOnUIThread(this, 2400);
        }
    };

    // Swipe state for story card deck
    private float touchStartX, touchStartY;
    private boolean swipingCards;
    private final int touchSlop;

    public IosgramWrappedSheet(Context context, int account) {
        super(context, false);
        this.account = account;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        final Calendar now = Calendar.getInstance();
        this.defaultWrappedYear = (now.get(Calendar.MONTH) == Calendar.JANUARY && now.get(Calendar.DAY_OF_MONTH) <= 20)
            ? now.get(Calendar.YEAR) - 1
            : now.get(Calendar.YEAR);
        this.targetYear = defaultWrappedYear;
        this.cardMode = true; // Current wrapped year starts in festive iOS 26 story-card mode

        setDimBehindAlpha(110);
        setApplyBottomPadding(false);
        setCanDismissWithSwipe(false);
        fixNavigationBar(0xFF0A1026);

        rootView = new FrameLayout(context) {
            private final Path clip = new Path();
            private final RectF rf = new RectF();

            @Override
            protected void onMeasure(int wSpec, int hSpec) {
                final int h = Math.max(dp(320), View.MeasureSpec.getSize(hSpec) - AndroidUtilities.statusBarHeight - dp(4));
                super.onMeasure(wSpec, View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            }

            @Override
            protected void dispatchDraw(@NonNull Canvas canvas) {
                final float r = dp(32);
                rf.set(0, 0, getWidth(), getHeight() + r);
                clip.reset();
                clip.addRoundRect(rf, r, r, Path.Direction.CW);
                canvas.save();
                canvas.clipPath(clip);
                super.dispatchDraw(canvas);
                canvas.restore();
            }
        };
        rootView.setBackgroundColor(statsSurfaceBg());
        containerView = rootView;

        // 1. Live animated iOS 26 + New Year backdrop (behind story cards & loading screen)
        winterView = new IosgramWrappedWinterView(context);
        rootView.addView(winterView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        // 2. Simplified inset-grouped stats layout (default for past years, also toggleable for current year)
        statsContainer = new FrameLayout(context);
        statsScroll = new ScrollView(context);
        statsScroll.setVerticalScrollBarEnabled(false);
        statsScroll.setClipToPadding(false);
        statsContent = new LinearLayout(context);
        statsContent.setOrientation(LinearLayout.VERTICAL);
        statsScroll.addView(statsContent, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        statsContainer.addView(statsScroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        rootView.addView(statsContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        // 3. Swipeable festive story-cards layout
        cardsContainer = new FrameLayout(context);
        storyBarsRow = new LinearLayout(context);
        storyBarsRow.setOrientation(LinearLayout.HORIZONTAL);
        storyBarsRow.setGravity(Gravity.CENTER_VERTICAL);
        cardsContainer.addView(storyBarsRow, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 4, Gravity.TOP, 16, 24, 16, 0));

        cardHost = new FrameLayout(context) {
            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                return handleDeckTouchIntercept(ev);
            }

            @Override
            public boolean onTouchEvent(MotionEvent ev) {
                return handleDeckTouch(ev);
            }
        };
        cardsContainer.addView(cardHost, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP, 16, 108, 16, 76));

        // Bottom card navigation bar (<  1 / 8  >)
        final LinearLayout bottomNav = new LinearLayout(context);
        bottomNav.setOrientation(LinearLayout.HORIZONTAL);
        bottomNav.setGravity(Gravity.CENTER);
        final TextView prevBtn = makeFestivePillButton(context, "‹", 18f, () -> goCard(currentCard - 1));
        prevBtn.setMinWidth(dp(48));
        cardNavCounter = label(context, 13f, IosFonts.semibold(), 0xD9FFFFFF);
        cardNavCounter.setPadding(dp(18), 0, dp(18), 0);
        final TextView nextBtn = makeFestivePillButton(context, "›", 18f, () -> goCard(currentCard + 1));
        nextBtn.setMinWidth(dp(48));
        bottomNav.addView(prevBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 40));
        bottomNav.addView(cardNavCounter, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        bottomNav.addView(nextBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 40));
        cardsContainer.addView(bottomNav, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 52, Gravity.BOTTOM, 16, 0, 16, 16));
        rootView.addView(cardsContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        // 4. Dedicated festive loading overlay («готовим итоги…» + rotating captions)
        loadingOverlay = buildLoadingOverlay(context);
        rootView.addView(loadingOverlay, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        // 5. Real GPU Liquid Glass engine capturing ONLY the sibling backdrop views (never topChrome -> zero recursion)
        try {
            glassEngine = new org.telegram.utils.glass.GlassEngine();
            simpleGlass = new org.telegram.utils.glass.BaseFragmentSimpleGlass(glassEngine, () -> cardMode ? 0xFF0B1C38 : statsSurfaceBg());
            glassEngine.setRoot(rootView);
            simpleGlass.setViews(rootView, (View) null, null);
            simpleGlass.setCapture((canvas, position) -> {
                final View src = (cardMode || loadingOverlay.getVisibility() == View.VISIBLE) ? winterView : statsScroll;
                org.telegram.ui.Components.blur3.utils.Blur3Utils.captureRelativeParent(
                    (c, pos) -> {
                        c.save();
                        c.translate(-src.getScrollX(), -src.getScrollY());
                        src.draw(c);
                        c.restore();
                    }, canvas, position, src, rootView);
            });
            statsScroll.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
                if (!cardMode && glassEngine != null) glassEngine.invalidateScroll();
            });
        } catch (Throwable ignore) {
            glassEngine = null;
            simpleGlass = null;
        }

        // 6. Floating top chrome (close button, title, mode toggle, refresh)
        topChrome = new LinearLayout(context);
        topChrome.setOrientation(LinearLayout.HORIZONTAL);
        topChrome.setGravity(Gravity.CENTER_VERTICAL);
        topChrome.setPadding(dp(14), dp(26), dp(14), dp(6));

        closeBtn = makeCloseButton(context);
        closeBtn.setOnClickListener(v -> dismiss());
        topChrome.addView(closeBtn, LayoutHelper.createLinear(38, 38, Gravity.CENTER_VERTICAL));

        titleView = label(context, 16.5f, IosFonts.semibold(), Color.WHITE);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setGravity(Gravity.CENTER);
        topChrome.addView(titleView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 8, 0, 8, 0));

        modeToggleBtn = label(context, 12.5f, IosFonts.semibold(), Color.WHITE);
        modeToggleBtn.setSingleLine(true);
        modeToggleBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        modeToggleBtn.setOnClickListener(v -> {
            cardMode = !cardMode;
            applyChromeTheme();
            render();
        });
        topChrome.addView(modeToggleBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));

        refreshBtn = label(context, 15f, IosFonts.semibold(), Color.WHITE);
        refreshBtn.setText("↻");
        refreshBtn.setGravity(Gravity.CENTER);
        refreshBtn.setOnClickListener(v -> {
            SESSION_CACHE.remove(cacheKey(targetYear));
            showPartialEarly = false;
            startLoad(true);
        });
        topChrome.addView(refreshBtn, LayoutHelper.createLinear(34, 34, Gravity.CENTER_VERTICAL));

        rootView.addView(topChrome, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));

        // Floating grabber pill
        final View grabber = new View(context);
        final GradientDrawable gb = new GradientDrawable();
        gb.setCornerRadius(dp(2.5f));
        gb.setColor(0x55FFFFFF);
        grabber.setBackground(gb);
        rootView.addView(grabber, LayoutHelper.createFrame(36, 4.5f, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 7, 0, 0));

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, insets) -> {
            final androidx.core.graphics.Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            topInsetPx = sys.top;
            bottomInsetPx = sys.bottom;
            statsScroll.setPadding(0, dp(76), 0, dp(28) + bottomInsetPx);
            return insets;
        });
        statsScroll.setPadding(0, dp(76), 0, dp(28));

        org.telegram.messenger.NotificationCenter.getGlobalInstance().addObserver(
            emojiLoadedDelegate, org.telegram.messenger.NotificationCenter.emojiLoaded);
        applyChromeTheme();
        startLoad(false);
    }

    @Override
    public void dismiss() {
        org.telegram.messenger.NotificationCenter.getGlobalInstance().removeObserver(
            emojiLoadedDelegate, org.telegram.messenger.NotificationCenter.emojiLoaded);
        activeCancel.set(true);
        winterView.setAnimating(false);
        AndroidUtilities.cancelRunOnUIThread(captionRotateRunnable);
        super.dismiss();
    }

    // ---- Theme & Helpers ----------------------------------------------------------------------

    private static boolean isDark() {
        return Theme.isCurrentThemeDark();
    }

    private static int statsSurfaceBg() {
        return Theme.getColor(Theme.key_windowBackgroundGray);
    }

    private static int statsCardBg() {
        return Theme.getColor(Theme.key_windowBackgroundWhite);
    }

    private static int statsPrimaryText() {
        return isDark() ? 0xFFFFFFFF : 0xFF000000;
    }

    private static int statsSecondaryText() {
        return isDark() ? 0x99EBEBF5 : 0x993C3C43;
    }

    private static int statsDivider() {
        final int d = Theme.getColor(Theme.key_divider);
        return (d >>> 24) >= 16 ? d : (isDark() ? 0x26FFFFFF : 0x1F000000);
    }

    private static int accent() {
        return IosColors.accent();
    }

    private static int accentOnText() {
        return ColorUtils.calculateLuminance(accent()) > 0.52 ? 0xFF000000 : 0xFFFFFFFF;
    }

    private static Locale currentLocale() {
        return IosgramConfig.isRussian() ? new Locale("ru", "RU") : Locale.US;
    }

    private static String fmt(long n) {
        return NumberFormat.getIntegerInstance(currentLocale()).format(n);
    }

    private static String plural(long n, String one, String few, String many, String enOne, String enMany) {
        if (!IosgramConfig.isRussian()) {
            return fmt(n) + " " + (n == 1 ? enOne : enMany);
        }
        final long m10 = Math.abs(n) % 10;
        final long m100 = Math.abs(n) % 100;
        final String w = (m10 == 1 && m100 != 11) ? one : (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) ? few : many;
        return fmt(n) + " " + w;
    }

    private static TextView label(Context ctx, float dpSize, Typeface tf, int color) {
        final TextView tv = new TextView(ctx);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, dpSize);
        tv.setTypeface(tf);
        tv.setTextColor(color);
        return tv;
    }

    /** Phase 9 #2: deep dark frosted glass scrim so snowflakes &amp; fir trees never reduce text legibility. */
    private static Drawable makeGlassCardBg(float radiusDp, int fillAlpha) {
        final int topA = Math.min(232, Math.max(198, 178 + fillAlpha));
        final int midA = Math.min(224, Math.max(188, 168 + fillAlpha));
        final GradientDrawable fill = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[]{
                Color.argb(topA, 11, 19, 38),
                Color.argb(midA, 14, 24, 46),
                Color.argb(topA, 9, 15, 32)
            });
        fill.setCornerRadius(dp(radiusDp));
        fill.setStroke(Math.max(1, dp(1f)), 0x45FFFFFF);
        return fill;
    }

    private Drawable makeFrostedStoryCardBg(View target, float radiusDp, int fillAlpha) {
        final Drawable scrim = makeGlassCardBg(radiusDp, fillAlpha);
        if (simpleGlass != null && simpleGlass.frostedFactory != null) {
            try {
                final org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable bd =
                    simpleGlass.frostedFactory.create(target)
                        .setColorProvider(org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl.simpleActionBar(null));
                bd.setRadius(dp(radiusDp));
                bd.setPadding(0);
                return new LayerDrawable(new Drawable[]{bd, scrim});
            } catch (Throwable ignore) {
            }
        }
        return scrim;
    }

    private static Drawable makeFestiveChipBg(boolean selected, float radiusDp) {
        final GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(radiusDp));
        d.setColor(selected ? 0x48FFFFFF : 0x660B1326);
        d.setStroke(Math.max(1, dp(0.8f)), selected ? 0x99FFFFFF : 0x38FFFFFF);
        return d;
    }

    private static Drawable makeStatsCardBg(float radiusDp) {
        final GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(radiusDp));
        d.setColor(statsCardBg());
        return d;
    }

    private TextView makeFestivePillButton(Context ctx, String text, float sizeDp, Runnable onClick) {
        final TextView tv = label(ctx, sizeDp, IosFonts.semibold(), Color.WHITE);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(14), 0, dp(14), 0);
        tv.setBackground(new LayerDrawable(new Drawable[]{
            makeFestiveChipBg(false, 20),
            Theme.createRadSelectorDrawable(0x28FFFFFF, 20, 20)
        }));
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private View makeCloseButton(Context ctx) {
        final View v = new View(ctx) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(dp(1.9f));
            }
            @Override
            protected void onDraw(@NonNull Canvas canvas) {
                final boolean festive = cardMode || loadingOverlay.getVisibility() == View.VISIBLE;
                p.setColor(festive ? 0xF0FFFFFF : (isDark() ? 0xFFEBEBF5 : 0xFF1C1C1E));
                final float cx = getWidth() / 2f, cy = getHeight() / 2f, d = dp(5.2f);
                canvas.drawLine(cx - d, cy - d, cx + d, cy + d, p);
                canvas.drawLine(cx + d, cy - d, cx - d, cy + d, p);
            }
        };
        v.setContentDescription(t("Закрыть", "Close"));
        return v;
    }

    private void applyChromeTheme() {
        final boolean festive = cardMode || loadingOverlay.getVisibility() == View.VISIBLE;
        fixNavigationBar(festive ? 0xFF0A1026 : statsSurfaceBg());
        rootView.setBackgroundColor(festive ? 0xFF071429 : statsSurfaceBg());
        winterView.setVisibility(festive ? View.VISIBLE : View.GONE);
        winterView.setAnimating(festive);

        titleView.setTextColor(festive ? Color.WHITE : statsPrimaryText());
        titleView.setText(targetYear > 0
            ? t("Итоги " + targetYear, targetYear + " Wrapped")
            : t("Итоги за всё время", "All-Time Wrapped"));

        final boolean showToggle = loadingOverlay.getVisibility() != View.VISIBLE && data != null && data.totalMessages > 0;
        modeToggleBtn.setVisibility(showToggle ? View.VISIBLE : View.GONE);
        if (cardMode) {
            modeToggleBtn.setText(t("Списком", "Stats"));
            modeToggleBtn.setTextColor(Color.WHITE);
            modeToggleBtn.setBackground(makeFestiveChipBg(false, 16));
        } else {
            modeToggleBtn.setText(t("Показать карточки", "Show cards"));
            modeToggleBtn.setTextColor(accentOnText());
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(16));
            bg.setColor(accent());
            modeToggleBtn.setBackground(bg);
        }

        refreshBtn.setTextColor(festive ? Color.WHITE : statsPrimaryText());
        refreshBtn.setBackground(festive ? makeFestiveChipBg(false, 17) : makeStatsCardBg(17));

        if (cachedCloseGlassBg == null && simpleGlass != null) {
            try {
                final org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable bd =
                    simpleGlass.factory.create(
                        closeBtn,
                        org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl.simpleActionBar(null));
                bd.setRadius(dp(19));
                bd.setPadding(0);
                cachedCloseGlassBg = new LayerDrawable(new Drawable[]{bd, Theme.createCircleSelectorDrawable(0x22FFFFFF, 0, 0)});
            } catch (Throwable ignore) {
                cachedCloseGlassBg = null;
            }
        }
        closeBtn.setBackground(cachedCloseGlassBg != null
            ? cachedCloseGlassBg
            : (festive ? makeFestiveChipBg(false, 19) : makeStatsCardBg(19)));
        if (glassEngine != null) {
            glassEngine.invalidate();
        }
        closeBtn.invalidate();
    }

    // ---- Dedicated Festive Loading Screen -----------------------------------------------------

    private String[] loadingCaptions() {
        return new String[]{
            t("Собираем все диалоги за весь год…", "Collecting all dialogs across the year…"),
            t("Считаем ночные и утренние переписки…", "Counting late-night & early-morning chats…"),
            t("Ищем любимые стикеры и эмодзи…", "Finding your favorite stickers & emoji…"),
            t("Измеряем самую длинную серию дней…", "Measuring your longest active streak…"),
            t("Определяем ваш хронотип общения…", "Discovering your messaging chronotype…"),
            t("Взвешиваем голосовые и кружки…", "Weighing voice & video messages…"),
            t("Подбираем самые частые слова…", "Gathering your signature vocabulary…"),
            t("Упаковываем новогодние карточки…", "Wrapping your New Year story cards…"),
        };
    }

    private FrameLayout buildLoadingOverlay(Context ctx) {
        final FrameLayout wrap = new FrameLayout(ctx);
        wrap.setVisibility(View.GONE);

        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(28), dp(36), dp(28), dp(32));
        box.setBackground(makeFrostedStoryCardBg(box, 28, 32));

        // Glowing animated emblem
        final TextView badge = label(ctx, 48f, IosFonts.regular(), Color.WHITE);
        badge.setText(Emoji.replaceEmoji("❄️", badge.getPaint().getFontMetricsInt(), false));
        badge.setGravity(Gravity.CENTER);
        box.addView(badge, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        final TextView heading = label(ctx, 23f, IosFonts.bold(), Color.WHITE);
        heading.setText(t("Готовим итоги года…", "Preparing your Wrapped…"));
        heading.setGravity(Gravity.CENTER);
        box.addView(heading, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        loadingCaptionView = label(ctx, 15f, IosFonts.medium(), 0xD9E2E8F0);
        loadingCaptionView.setGravity(Gravity.CENTER);
        loadingCaptionView.setText(loadingCaptions()[0]);
        loadingCaptionView.setMinLines(2);
        box.addView(loadingCaptionView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 22));

        // Glass progress track
        final FrameLayout track = new FrameLayout(ctx);
        final GradientDrawable trBg = new GradientDrawable();
        trBg.setCornerRadius(dp(6));
        trBg.setColor(0x2EFFFFFF);
        track.setBackground(trBg);
        loadingProgressFill = new View(ctx);
        final GradientDrawable fillBg = new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xFF38BDF8, 0xFFC084FC, 0xFFFDE68A});
        fillBg.setCornerRadius(dp(6));
        loadingProgressFill.setBackground(fillBg);
        track.addView(loadingProgressFill, LayoutHelper.createFrame(28, LayoutHelper.MATCH_PARENT, Gravity.LEFT));
        box.addView(track, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8, 0, 0, 0, 12));

        loadingCounterView = label(ctx, 13f, IosFonts.medium(), 0xB8FFFFFF);
        loadingCounterView.setGravity(Gravity.CENTER);
        loadingCounterView.setText(t("Получаем список диалогов…", "Fetching your dialogs…"));
        box.addView(loadingCounterView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 20));

        final TextView note = label(ctx, 12f, IosFonts.regular(), 0x8CFFFFFF);
        note.setGravity(Gravity.CENTER);
        note.setText(t(
            "Загружаются все реальные чаты за весь год. Данные считаются локально на телефоне.",
            "Scanning all real chats for the entire year. Everything stays on your device."));
        box.addView(note, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 20));

        loadingEarlyBtn = label(ctx, 14f, IosFonts.semibold(), Color.WHITE);
        loadingEarlyBtn.setGravity(Gravity.CENTER);
        loadingEarlyBtn.setPadding(dp(20), dp(11), dp(20), dp(11));
        loadingEarlyBtn.setBackground(makeFestiveChipBg(true, 18));
        loadingEarlyBtn.setText(t("Показать уже собранное", "Show collected so far"));
        loadingEarlyBtn.setVisibility(View.GONE);
        loadingEarlyBtn.setOnClickListener(v -> {
            showPartialEarly = true;
            render();
        });
        box.addView(loadingEarlyBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        wrap.addView(box, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 24, 48, 24, 24));
        return wrap;
    }

    private void updateLoadingProgressUi() {
        if (loadingCounterView != null) {
            final String floodSuffix = floodWaitRemainingSec > 0
                ? ("\n" + t("Пауза Telegram: ждём ", "Telegram rate-limit wait: ") + floodWaitRemainingSec + t(" с…", "s…"))
                : "";
            if (progressDialogsTotal > 0) {
                loadingCounterView.setText(
                    t("Диалогов и каналов: ", "Chats & channels: ") + progressDialogsDone + " / " + progressDialogsTotal
                        + " · " + fmt(progressMessages) + " " + t("сообщ.", "msgs") + floodSuffix);
            } else if (progressMessages > 0) {
                loadingCounterView.setText(
                    t("В кэше найдено: ", "Local cache: ") + fmt(progressMessages)
                        + " " + t("сообщ., загружаем все чаты и каналы…", "msgs, syncing all chats & channels…") + floodSuffix);
            } else {
                loadingCounterView.setText(t("Получаем список всех чатов и каналов…", "Fetching all chats & channels…") + floodSuffix);
            }
        }
        if (loadingProgressFill != null && loadingProgressFill.getParent() instanceof View) {
            final int pw = ((View) loadingProgressFill.getParent()).getWidth();
            if (pw > 0) {
                final float frac = progressDialogsTotal > 0
                    ? Math.max(0.08f, Math.min(1f, progressDialogsDone / (float) progressDialogsTotal))
                    : 0.14f;
                final ViewGroup.LayoutParams lp = loadingProgressFill.getLayoutParams();
                lp.width = Math.max(dp(20), Math.round(pw * frac));
                loadingProgressFill.setLayoutParams(lp);
            }
        }
        if (loadingEarlyBtn != null) {
            loadingEarlyBtn.setVisibility(data != null && data.totalMessages > 0 ? View.VISIBLE : View.GONE);
        }
        if (syncInlineBanner != null) {
            if (floodWaitRemainingSec > 0) {
                syncInlineBanner.setText(t("Пауза Telegram ", "Wait ") + floodWaitRemainingSec + t(" с · ", "s · ")
                    + progressDialogsDone + "/" + progressDialogsTotal + " · " + fmt(progressMessages));
            } else if (progressDialogsTotal > 0) {
                syncInlineBanner.setText(t("Догружаем год: ", "Syncing full year: ")
                    + progressDialogsDone + "/" + progressDialogsTotal + " · " + fmt(progressMessages));
            } else {
                syncInlineBanner.setText(t("Догружаем все чаты и каналы…", "Syncing all chats & channels…"));
            }
        }
    }

    // ---- Year switching & full-year server collection -----------------------------------------

    private String cacheKey(int year) {
        return account + ":" + year;
    }

    private void selectYear(int year) {
        if (year == targetYear) return;
        targetYear = year;
        currentCard = 0;
        showPartialEarly = false;
        // Phase 8 #2: past years default to simplified stats-style layout with a «показать карточки» button
        cardMode = (year == defaultWrappedYear);
        startLoad(false);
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
                render();
                return;
            }
        }

        this.data = null;
        this.loadingLocal = true;
        this.syncingServer = true;
        this.progressDialogsDone = 0;
        this.progressDialogsTotal = 0;
        this.progressMessages = 0;
        this.floodWaitRemainingSec = 0;
        this.loadingCaptionIdx = 0;
        render();

        Utilities.globalQueue.postRunnable(() -> {
            final CollectorState state = new CollectorState(account, year);
            // Step 1: fast local SQLite baseline
            state.collectLocalSqlite();
            if (cancel.get()) return;
            final WrappedData localSnap = state.snapshot(false, true);
            AndroidUtilities.runOnUIThread(() -> {
                if (cancel.get()) return;
                this.loadingLocal = false;
                if (localSnap.totalMessages > 0) {
                    this.data = localSnap;
                    this.progressMessages = localSnap.totalMessages;
                }
                updateLoadingProgressUi();
            });

            // Step 2: unlimited full-year MTProto scan across ALL chats AND channels (main + archive)
            final long[] lastUiTick = {0L};
            final boolean completed = state.collectFromServer(cancel, stop, (done, total, msgs, waitSec) -> {
                final long now = System.currentTimeMillis();
                if (waitSec == 0 && now - lastUiTick[0] < 220 && done < total) return;
                lastUiTick[0] = now;
                final WrappedData liveSnap = (showPartialEarly && waitSec == 0 && (done == 3 || done % 10 == 0))
                    ? state.snapshot(true, true) : null;
                AndroidUtilities.runOnUIThread(() -> {
                    if (cancel.get()) return;
                    progressDialogsDone = done;
                    progressDialogsTotal = total;
                    progressMessages = msgs;
                    floodWaitRemainingSec = waitSec;
                    if (liveSnap != null && liveSnap.totalMessages > 0) {
                        this.data = liveSnap;
                        render();
                    } else {
                        updateLoadingProgressUi();
                    }
                });
            });
            if (cancel.get()) return;
            final WrappedData full = state.snapshot(state.serverDialogsScanned > 0, !completed);
            // Phase 9 #1: cache ONLY complete scans so a stopped/interrupted scan does not stick with partial counts
            if (full.fromServer && !full.partialServer) {
                SESSION_CACHE.put(cacheKey(year), full);
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (cancel.get()) return;
                this.loadingLocal = false;
                this.syncingServer = false;
                this.floodWaitRemainingSec = 0;
                this.data = full;
                render();
            });
        });
    }

    // ---- Rendering switch (Loading vs Story Cards vs Simplified Stats) ------------------------

    private void render() {
        syncInlineBanner = null;
        final boolean showLoading = syncingServer && !showPartialEarly;
        if (showLoading) {
            loadingOverlay.setVisibility(View.VISIBLE);
            cardsContainer.setVisibility(View.GONE);
            statsContainer.setVisibility(View.GONE);
            applyChromeTheme();
            updateLoadingProgressUi();
            AndroidUtilities.cancelRunOnUIThread(captionRotateRunnable);
            AndroidUtilities.runOnUIThread(captionRotateRunnable, 2400);
            return;
        }
        AndroidUtilities.cancelRunOnUIThread(captionRotateRunnable);
        loadingOverlay.setVisibility(View.GONE);
        applyChromeTheme();

        if (data == null || data.totalMessages == 0) {
            cardsContainer.setVisibility(View.GONE);
            statsContainer.setVisibility(View.VISIBLE);
            renderEmptyStats();
            return;
        }

        if (cardMode) {
            statsContainer.setVisibility(View.GONE);
            cardsContainer.setVisibility(View.VISIBLE);
            renderStoryDeck();
        } else {
            cardsContainer.setVisibility(View.GONE);
            statsContainer.setVisibility(View.VISIBLE);
            renderSimplifiedStats();
        }
        if (glassEngine != null) {
            glassEngine.invalidate();
        }
    }

    // ---- Swipeable iOS 26 Festive Story Cards -------------------------------------------------

    private boolean handleDeckTouchIntercept(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touchStartX = ev.getX();
                touchStartY = ev.getY();
                swipingCards = false;
                return false;
            case MotionEvent.ACTION_MOVE:
                final float dx = Math.abs(ev.getX() - touchStartX);
                final float dy = Math.abs(ev.getY() - touchStartY);
                if (dx > touchSlop && dx > dy * 1.25f) {
                    swipingCards = true;
                    return true;
                }
                return false;
            default:
                return false;
        }
    }

    private boolean handleDeckTouch(MotionEvent ev) {
        final View child = cardHost.getChildCount() > 0 ? cardHost.getChildAt(0) : null;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: {
                final float dx = ev.getX() - touchStartX;
                if (child != null) {
                    child.setTranslationX(dx * 0.72f);
                    child.setRotation(dx / Math.max(1f, cardHost.getWidth()) * 4.5f);
                }
                winterView.setSwipeParallax(dx / Math.max(1f, cardHost.getWidth()));
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                final float dx = ev.getX() - touchStartX;
                final float thresh = Math.max(dp(56), cardHost.getWidth() * 0.18f);
                winterView.setSwipeParallax(0f);
                if (swipingCards && Math.abs(dx) > thresh) {
                    if (dx < 0 && currentCard < CARD_COUNT - 1) {
                        goCard(currentCard + 1);
                        return true;
                    } else if (dx > 0 && currentCard > 0) {
                        goCard(currentCard - 1);
                        return true;
                    }
                } else if (!swipingCards && ev.getActionMasked() == MotionEvent.ACTION_UP) {
                    if (ev.getX() < cardHost.getWidth() * 0.24f && currentCard > 0) {
                        goCard(currentCard - 1);
                        return true;
                    } else if (ev.getX() > cardHost.getWidth() * 0.76f && currentCard < CARD_COUNT - 1) {
                        goCard(currentCard + 1);
                        return true;
                    }
                }
                if (child != null) {
                    child.animate().translationX(0f).rotation(0f).setDuration(220).start();
                }
                swipingCards = false;
                return true;
            }
            default:
                return true;
        }
    }

    private void goCard(int index) {
        final int clamped = Math.max(0, Math.min(CARD_COUNT - 1, index));
        if (clamped == currentCard && cardHost.getChildCount() > 0) return;
        final int dir = clamped >= currentCard ? 1 : -1;
        currentCard = clamped;
        renderStoryDeckAnimated(dir);
    }

    private void renderStoryDeck() {
        renderStoryDeckAnimated(0);
    }

    private void renderStoryDeckAnimated(int dir) {
        final Context ctx = getContext();
        winterView.setPaletteIndex(currentCard);

        // Update top story progress bars
        storyBarsRow.removeAllViews();
        for (int i = 0; i < CARD_COUNT; i++) {
            final int idx = i;
            final View bar = new View(ctx);
            final GradientDrawable bd = new GradientDrawable();
            bd.setCornerRadius(dp(2));
            bd.setColor(i == currentCard ? 0xFFFFFFFF : (i < currentCard ? 0x99FFFFFF : 0x3DFFFFFF));
            bar.setBackground(bd);
            bar.setOnClickListener(v -> goCard(idx));
            storyBarsRow.addView(bar, LayoutHelper.createLinear(0, 4, 1f, i == 0 ? 0 : 3, 0, i == CARD_COUNT - 1 ? 0 : 3, 0));
        }

        if (cardNavCounter != null) {
            cardNavCounter.setText((currentCard + 1) + " / " + CARD_COUNT);
        }

        // Build year selector + glass card
        final LinearLayout wrapper = new LinearLayout(ctx);
        wrapper.setOrientation(LinearLayout.VERTICAL);

        wrapper.addView(buildYearStrip(ctx, true), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        if (syncingServer) {
            syncInlineBanner = label(ctx, 12f, IosFonts.medium(), 0xE6FFFFFF);
            syncInlineBanner.setGravity(Gravity.CENTER);
            syncInlineBanner.setPadding(dp(12), dp(5), dp(12), dp(5));
            syncInlineBanner.setBackground(makeFestiveChipBg(false, 14));
            syncInlineBanner.setOnClickListener(v -> stopRequested.set(true));
            wrapper.addView(syncInlineBanner, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 8));
            updateLoadingProgressUi();
        }

        final ScrollView cardScroll = new ScrollView(ctx);
        cardScroll.setVerticalScrollBarEnabled(false);
        cardScroll.setFillViewport(true);
        cardScroll.setBackground(makeFrostedStoryCardBg(cardScroll, 28, 30));
        cardScroll.setClipToOutline(true);
        cardScroll.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(28));
            }
        });

        final LinearLayout inner = new LinearLayout(ctx);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(22), dp(22), dp(22), dp(22));
        populateStoryCard(ctx, inner, currentCard, data);
        cardScroll.addView(inner, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        wrapper.addView(cardScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        cardHost.removeAllViews();
        cardHost.addView(wrapper, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        if (dir != 0) {
            wrapper.setAlpha(0f);
            wrapper.setTranslationX(dir * dp(44));
            wrapper.setScaleX(0.96f);
            wrapper.setScaleY(0.96f);
            wrapper.animate()
                .alpha(1f)
                .translationX(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(260)
                .start();
        }
    }

    private View buildYearStrip(Context ctx, boolean festive) {
        final HorizontalScrollView hs = new HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (!festive) {
            row.setPadding(dp(16), dp(4), dp(16), dp(8));
        }
        final int cur = defaultWrappedYear;
        final int[] years = {cur, cur - 1, cur - 2, cur - 3, cur - 4, 0};
        for (int i = 0; i < years.length; i++) {
            final int y = years[i];
            final boolean sel = y == targetYear;
            final TextView pill = label(ctx, 13f, sel ? IosFonts.semibold() : IosFonts.medium(),
                festive
                    ? (sel ? Color.WHITE : 0xB8FFFFFF)
                    : (sel ? accentOnText() : statsSecondaryText()));
            pill.setText(y > 0 ? String.valueOf(y) : t("Всё время", "All time"));
            pill.setPadding(dp(14), dp(6.5f), dp(14), dp(6.5f));
            if (festive) {
                pill.setBackground(makeFestiveChipBg(sel, 16));
            } else {
                final GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(16));
                bg.setColor(sel ? accent() : statsCardBg());
                pill.setBackground(bg);
            }
            pill.setOnClickListener(v -> selectYear(y));
            row.addView(pill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, i < years.length - 1 ? 8 : 0, 0));
        }
        hs.addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return hs;
    }

    private void addCardKicker(Context ctx, LinearLayout box, String emoji, String kicker, String heading) {
        final TextView k = label(ctx, 12.5f, IosFonts.semibold(), 0xCCFDE68A);
        final boolean lower = IosStrings.isLowercaseActive();
        k.setAllCaps(!lower);
        final String text = emoji + "  " + (lower ? IosStrings.lowerUiText(kicker) : kicker);
        k.setText(Emoji.replaceEmoji(text, k.getPaint().getFontMetricsInt(), false));
        box.addView(k, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

        final TextView h = label(ctx, 26f, IosFonts.bold(), Color.WHITE);
        h.setText(heading);
        h.setLineSpacing(dp(2), 1f);
        box.addView(h, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));
    }

    private void populateStoryCard(Context ctx, LinearLayout box, int idx, WrappedData d) {
        switch (idx) {
            case 0: { // Hero + Archetype
                addCardKicker(ctx, box, "✨", d.rangeText,
                    d.year > 0
                        ? t("Ваш " + d.year + " в Telegram", "Your " + d.year + " in Telegram")
                        : t("Вся история в Telegram", "Your Telegram Journey"));

                final TextView big = label(ctx, 54f, IosFonts.bold(), Color.WHITE);
                big.setText(fmt(d.totalMessages));
                big.setGravity(Gravity.CENTER_HORIZONTAL);
                box.addView(big, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 2));

                final TextView unit = label(ctx, 16f, IosFonts.medium(), 0xD9FFFFFF);
                unit.setText(t("сообщений за период", "total messages"));
                unit.setGravity(Gravity.CENTER_HORIZONTAL);
                box.addView(unit, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 20));

                // 2x2 KPI grid
                final LinearLayout r1 = new LinearLayout(ctx);
                r1.setOrientation(LinearLayout.HORIZONTAL);
                r1.addView(festiveKpiTile(ctx, fmt(d.sentByMe), t("отправлено", "sent")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 6, 0));
                r1.addView(festiveKpiTile(ctx, fmt(d.received), t("получено", "received")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 6, 0, 0, 0));
                box.addView(r1, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

                final LinearLayout r2 = new LinearLayout(ctx);
                r2.setOrientation(LinearLayout.HORIZONTAL);
                r2.addView(festiveKpiTile(ctx, fmt(d.activeDays), t("активных дней", "active days")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 6, 0));
                r2.addView(festiveKpiTile(ctx, fmt(d.totalDialogs), t("чатов и бесед", "active chats")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 6, 0, 0, 0));
                box.addView(r2, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 20));

                // Archetype glass card
                final String[] arch = computeArchetype(d);
                final LinearLayout ac = new LinearLayout(ctx);
                ac.setOrientation(LinearLayout.VERTICAL);
                ac.setPadding(dp(18), dp(16), dp(18), dp(16));
                ac.setBackground(makeFestiveChipBg(true, 20));
                final TextView ak = label(ctx, 11.5f, IosFonts.semibold(), 0xFFFDE68A);
                ak.setText(t("Ваш архетип года", "Your yearly archetype"));
                ac.addView(ak, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));
                final TextView at = label(ctx, 20f, IosFonts.bold(), Color.WHITE);
                at.setText(Emoji.replaceEmoji(arch[0] + " " + arch[1], at.getPaint().getFontMetricsInt(), false));
                ac.addView(at, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));
                final TextView ad = label(ctx, 13.5f, IosFonts.regular(), 0xD9FFFFFF);
                ad.setText(arch[2]);
                ad.setLineSpacing(dp(2), 1f);
                ac.addView(ad, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                box.addView(ac, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                break;
            }
            case 1: { // Top People & Groups
                addCardKicker(ctx, box, "🎄", t("Ближний круг", "Inner circle"),
                    t("Главные люди и чаты", "Top people & chats"));
                if (!d.topPeople.isEmpty()) {
                    final TextView sh = label(ctx, 13f, IosFonts.semibold(), 0xB8FFFFFF);
                    sh.setText(t("Люди", "People"));
                    box.addView(sh, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
                    final int max = Math.min(5, d.topPeople.size());
                    final int topCnt = Math.max(1, d.topPeople.get(0).count);
                    for (int i = 0; i < max; i++) {
                        box.addView(makePeerRow(ctx, i + 1, d.topPeople.get(i), topCnt, d.totalMessages, true),
                            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 9));
                    }
                }
                if (!d.topGroups.isEmpty()) {
                    final TextView sh = label(ctx, 13f, IosFonts.semibold(), 0xB8FFFFFF);
                    sh.setText(t("Группы", "Groups"));
                    box.addView(sh, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 8));
                    final int max = Math.min(3, d.topGroups.size());
                    final int topCnt = Math.max(1, d.topGroups.get(0).count);
                    for (int i = 0; i < max; i++) {
                        box.addView(makePeerRow(ctx, i + 1, d.topGroups.get(i), topCnt, d.totalMessages, true),
                            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 9));
                    }
                }
                if (!d.topChannels.isEmpty()) {
                    final TextView sh = label(ctx, 13f, IosFonts.semibold(), 0xB8FFFFFF);
                    sh.setText(t("Каналы", "Channels"));
                    box.addView(sh, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 8));
                    final int max = Math.min(3, d.topChannels.size());
                    final int topCnt = Math.max(1, d.topChannels.get(0).count);
                    for (int i = 0; i < max; i++) {
                        box.addView(makePeerRow(ctx, i + 1, d.topChannels.get(i), topCnt, d.totalMessages, true),
                            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 9));
                    }
                }
                if (d.topPeople.isEmpty() && d.topGroups.isEmpty() && d.topChannels.isEmpty()) {
                    final TextView emp = label(ctx, 15f, IosFonts.regular(), 0xB8FFFFFF);
                    emp.setText(t("Недостаточно данных о собеседниках.", "Not enough chat data yet."));
                    box.addView(emp);
                }
                break;
            }
            case 2: { // Chronotype & 24h rhythm
                final String[] chrono = computeChronotype(d);
                addCardKicker(ctx, box, chrono[0], t("Хронотип", "Chronotype"), chrono[1]);
                final TextView sub = label(ctx, 14f, IosFonts.regular(), 0xD9FFFFFF);
                sub.setText(chrono[2]);
                sub.setLineSpacing(dp(2), 1f);
                box.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

                final TextView chTitle = label(ctx, 12.5f, IosFonts.semibold(), 0xB8FFFFFF);
                chTitle.setText(t("Активность по часам (пик в " + String.format(Locale.US, "%02d:00", d.peakHour) + ")",
                    "Hourly rhythm (peak at " + String.format(Locale.US, "%02d:00", d.peakHour) + ")"));
                box.addView(chTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

                box.addView(new MiniBarChart(ctx, d.byHour, d.peakHour, true, true),
                    LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 130, 0, 0, 0, 16));

                // 4 times of day breakdown
                final int tot = Math.max(1, d.totalMessages);
                addFestiveMetricLine(ctx, box, "🌅 " + t("Утро (06–11)", "Morning (06–11)"), pct(d.morningMessages, tot));
                addFestiveMetricLine(ctx, box, "☀️ " + t("День (12–17)", "Day (12–17)"), pct(d.afternoonMessages, tot));
                addFestiveMetricLine(ctx, box, "🌆 " + t("Вечер (18–23)", "Evening (18–23)"), pct(d.eveningMessages, tot));
                addFestiveMetricLine(ctx, box, "🌙 " + t("Ночь (00–05)", "Night (00–05)"), pct(d.nightMessages, tot));
                addFestiveMetricLine(ctx, box, "📅 " + t("Любимый день недели", "Favorite weekday"), weekdayName(d.peakWeekday));
                if (d.busiestDayTs > 0 && d.busiestDayCount > 0) {
                    final SimpleDateFormat df = new SimpleDateFormat(IosgramConfig.isRussian() ? "d MMM" : "MMM d", currentLocale());
                    addFestiveMetricLine(ctx, box, "🔥 " + t("Самый болтливый день", "Busiest day"),
                        df.format(new Date(d.busiestDayTs * 1000L)) + " · " + fmt(d.busiestDayCount));
                }
                break;
            }
            case 3: { // Streaks & 12 months
                addCardKicker(ctx, box, "🔥", t("Серии и ритм", "Streaks & pace"),
                    plural(d.longestStreak, "день подряд", "дня подряд", "дней подряд", "day streak", "day streak"));

                final TextView sub = label(ctx, 14f, IosFonts.regular(), 0xD9FFFFFF);
                final int avgDay = d.activeDays > 0 ? Math.round(d.totalMessages / (float) d.activeDays) : 0;
                sub.setText(t(
                    "В среднем " + fmt(avgDay) + " сообщений каждый активный день. Пиковый месяц — " + monthName(d.peakMonth) + ".",
                    "Averaging " + fmt(avgDay) + " messages per active day. Peak month — " + monthName(d.peakMonth) + "."));
                sub.setLineSpacing(dp(2), 1f);
                box.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

                final LinearLayout r = new LinearLayout(ctx);
                r.setOrientation(LinearLayout.HORIZONTAL);
                r.addView(festiveKpiTile(ctx, fmt(d.longestStreak), t("рекорд серии", "best streak")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 6, 0));
                r.addView(festiveKpiTile(ctx, fmt(d.currentStreak), t("последняя серия", "recent streak")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 6, 0, 0, 0));
                box.addView(r, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

                final TextView mh = label(ctx, 12.5f, IosFonts.semibold(), 0xB8FFFFFF);
                mh.setText(t("По месяцам", "By month"));
                box.addView(mh, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

                box.addView(new MiniBarChart(ctx, d.byMonth, d.peakMonth, false, true),
                    LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 140, 0, 0, 0, 10));

                final LinearLayout mLabels = new LinearLayout(ctx);
                mLabels.setOrientation(LinearLayout.HORIZONTAL);
                final String[] shortM = IosgramConfig.isRussian()
                    ? new String[]{"я", "ф", "м", "а", "м", "и", "и", "а", "с", "о", "н", "д"}
                    : new String[]{"j", "f", "m", "a", "m", "j", "j", "a", "s", "o", "n", "d"};
                for (int i = 0; i < 12; i++) {
                    final TextView mt = label(ctx, 10.5f, i == d.peakMonth ? IosFonts.bold() : IosFonts.regular(),
                        i == d.peakMonth ? 0xFFFDE68A : 0x99FFFFFF);
                    mt.setText(shortM[i]);
                    mt.setGravity(Gravity.CENTER);
                    mLabels.addView(mt, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
                }
                box.addView(mLabels, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                break;
            }
            case 4: { // Media breakdown
                addCardKicker(ctx, box, "🎬", t("Медиа-вселенная", "Media universe"),
                    t("Чем вы делились", "What you shared"));
                final int maxM = Math.max(1, Math.max(
                    Math.max(d.photosCount, d.videosCount),
                    Math.max(Math.max(d.voiceCount, d.roundCount),
                        Math.max(Math.max(d.stickersCount, d.gifsCount), Math.max(d.filesCount, d.linksCount)))));
                addMediaBar(ctx, box, "🖼 " + t("Фото", "Photos"), d.photosCount, maxM, 0xFF38BDF8, true);
                addMediaBar(ctx, box, "🎥 " + t("Видео", "Videos"), d.videosCount, maxM, 0xFF818CF8, true);
                addMediaBar(ctx, box, "🎤 " + t("Голосовые", "Voice"), d.voiceCount, maxM, 0xFF34D399, true);
                addMediaBar(ctx, box, "⭕ " + t("Кружки", "Video notes"), d.roundCount, maxM, 0xFFF472B6, true);
                addMediaBar(ctx, box, "🎭 " + t("Стикеры", "Stickers"), d.stickersCount, maxM, 0xFFFBBF24, true);
                addMediaBar(ctx, box, "⚡ " + t("GIF", "GIFs"), d.gifsCount, maxM, 0xFFA78BFA, true);
                addMediaBar(ctx, box, "📎 " + t("Файлы", "Files"), d.filesCount, maxM, 0xFFFB7185, true);
                addMediaBar(ctx, box, "🔗 " + t("Ссылки", "Links"), d.linksCount, maxM, 0xFF2DD4BF, true);
                if (d.voiceRoundMinutes > 0) {
                    final TextView vm = label(ctx, 13.5f, IosFonts.medium(), 0xE6FDE68A);
                    vm.setGravity(Gravity.CENTER);
                    vm.setPadding(dp(12), dp(10), dp(12), dp(10));
                    vm.setBackground(makeFestiveChipBg(false, 16));
                    vm.setText(t(
                        "Общая длина голосовых и кружков: " + plural(d.voiceRoundMinutes, "минута", "минуты", "минут", "minute", "minutes"),
                        "Total voice & video-note duration: " + plural(d.voiceRoundMinutes, "minute", "minutes", "minutes", "minute", "minutes")));
                    box.addView(vm, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));
                }
                break;
            }
            case 5: { // Top Stickers + Top Emoji
                addCardKicker(ctx, box, "🎭", t("Эмоции года", "Mood of the year"),
                    t("Стикеры и эмодзи", "Top stickers & emoji"));

                if (!d.topStickers.isEmpty()) {
                    final TextView sh = label(ctx, 13f, IosFonts.semibold(), 0xB8FFFFFF);
                    sh.setText(t("Любимые стикеры", "Favorite stickers") + " · " + fmt(d.stickersCount));
                    box.addView(sh, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

                    final int show = Math.min(6, d.topStickers.size());
                    for (int row = 0; row < (show + 2) / 3; row++) {
                        final LinearLayout line = new LinearLayout(ctx);
                        line.setOrientation(LinearLayout.HORIZONTAL);
                        for (int col = 0; col < 3; col++) {
                            final int k = row * 3 + col;
                            if (k < show) {
                                line.addView(makeStickerTile(ctx, d.topStickers.get(k), true),
                                    LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, col == 0 ? 0 : 4, 0, col == 2 ? 0 : 4, 0));
                            } else {
                                line.addView(new View(ctx), LayoutHelper.createLinear(0, 1, 1f));
                            }
                        }
                        box.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
                    }
                } else {
                    final TextView noSt = label(ctx, 13.5f, IosFonts.regular(), 0xB8FFFFFF);
                    noSt.setText(d.stickersCount > 0
                        ? t("Отправлено стикеров: " + fmt(d.stickersCount), "Stickers sent: " + fmt(d.stickersCount))
                        : t("Стикеров за этот период пока не найдено.", "No stickers found in this period."));
                    box.addView(noSt, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));
                }

                if (!d.topEmoji.isEmpty()) {
                    final TextView eh = label(ctx, 13f, IosFonts.semibold(), 0xB8FFFFFF);
                    eh.setText(t("Любимые эмодзи", "Favorite emoji"));
                    box.addView(eh, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 10));

                    final int showE = Math.min(8, d.topEmoji.size());
                    for (int row = 0; row < (showE + 3) / 4; row++) {
                        final LinearLayout line = new LinearLayout(ctx);
                        line.setOrientation(LinearLayout.HORIZONTAL);
                        for (int col = 0; col < 4; col++) {
                            final int k = row * 4 + col;
                            if (k < showE) {
                                final Map.Entry<String, Integer> e = d.topEmoji.get(k);
                                final LinearLayout cell = new LinearLayout(ctx);
                                cell.setOrientation(LinearLayout.VERTICAL);
                                cell.setGravity(Gravity.CENTER);
                                cell.setPadding(dp(4), dp(10), dp(4), dp(10));
                                cell.setBackground(makeFestiveChipBg(k == 0, 16));
                                final TextView em = label(ctx, 26f, IosFonts.regular(), Color.WHITE);
                                em.setText(Emoji.replaceEmoji(e.getKey(), em.getPaint().getFontMetricsInt(), false));
                                cell.addView(em, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
                                final TextView cnt = label(ctx, 11.5f, IosFonts.semibold(), 0xD9FFFFFF);
                                cnt.setText("×" + fmt(e.getValue()));
                                cell.addView(cnt, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));
                                line.addView(cell, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, col == 0 ? 0 : 4, 0, col == 3 ? 0 : 4, 0));
                            } else {
                                line.addView(new View(ctx), LayoutHelper.createLinear(0, 1, 1f));
                            }
                        }
                        box.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
                    }
                }
                break;
            }
            case 6: { // Vocabulary & Original Insights
                addCardKicker(ctx, box, "✍️", t("Словарь и стиль", "Vocabulary & style"),
                    plural(d.wordsWritten, "слово", "слова", "слов", "word", "words"));

                final LinearLayout r = new LinearLayout(ctx);
                r.setOrientation(LinearLayout.HORIZONTAL);
                final int avgLen = d.sentByMe > 0 ? Math.round(d.charsWritten / (float) d.sentByMe) : 0;
                r.addView(festiveKpiTile(ctx, fmt(d.charsWritten), t("символов", "characters")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 6, 0));
                r.addView(festiveKpiTile(ctx, avgLen + " " + t("зн.", "ch"), t("средняя длина", "avg length")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 6, 0, 0, 0));
                box.addView(r, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

                if (!d.topWords.isEmpty()) {
                    final TextView wh = label(ctx, 13f, IosFonts.semibold(), 0xB8FFFFFF);
                    wh.setText(t("Ваши главные слова", "Your signature words"));
                    box.addView(wh, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
                    final int maxW = Math.min(8, d.topWords.size());
                    for (int row = 0; row < (maxW + 1) / 2; row++) {
                        final LinearLayout line = new LinearLayout(ctx);
                        line.setOrientation(LinearLayout.HORIZONTAL);
                        for (int col = 0; col < 2; col++) {
                            final int k = row * 2 + col;
                            if (k < maxW) {
                                final Map.Entry<String, Integer> e = d.topWords.get(k);
                                final TextView chip = label(ctx, 13.5f, k < 2 ? IosFonts.bold() : IosFonts.medium(), Color.WHITE);
                                chip.setText(e.getKey() + " · " + fmt(e.getValue()));
                                chip.setSingleLine(true);
                                chip.setEllipsize(TextUtils.TruncateAt.END);
                                chip.setGravity(Gravity.CENTER);
                                chip.setPadding(dp(10), dp(8), dp(10), dp(8));
                                chip.setBackground(makeFestiveChipBg(k < 2, 14));
                                line.addView(chip, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, col == 0 ? 0 : 4, 0, col == 1 ? 0 : 4, 0));
                            } else {
                                line.addView(new View(ctx), LayoutHelper.createLinear(0, 1, 1f));
                            }
                        }
                        box.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 7));
                    }
                }

                // Original fun insights
                final List<String> insights = buildInsights(d);
                if (!insights.isEmpty()) {
                    final TextView ih = label(ctx, 13f, IosFonts.semibold(), 0xFFFDE68A);
                    ih.setText(t("Неожиданные факты", "Fun insights"));
                    box.addView(ih, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 8));
                    for (String ins : insights) {
                        final TextView it = label(ctx, 13.5f, IosFonts.regular(), 0xEBFFFFFF);
                        it.setText(Emoji.replaceEmoji(ins, it.getPaint().getFontMetricsInt(), false));
                        it.setPadding(dp(14), dp(10), dp(14), dp(10));
                        it.setLineSpacing(dp(1.5f), 1f);
                        it.setBackground(makeFestiveChipBg(false, 15));
                        box.addView(it, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 7));
                    }
                }
                break;
            }
            case 7:
            default: { // Shareable Summary Poster Card
                final String[] arch = computeArchetype(d);
                addCardKicker(ctx, box, "🎁", "iOSgram Wrapped " + (d.year > 0 ? d.year : ""),
                    t("Итоговая открытка", "Share your year"));

                final LinearLayout poster = new LinearLayout(ctx);
                poster.setOrientation(LinearLayout.VERTICAL);
                poster.setPadding(dp(18), dp(18), dp(18), dp(18));
                final GradientDrawable pBg = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{0x551E3A8A, 0x554C1D95, 0x557C2D12});
                pBg.setCornerRadius(dp(22));
                pBg.setStroke(Math.max(1, dp(1f)), 0x66FDE68A);
                poster.setBackground(pBg);

                final TextView pHead = label(ctx, 13f, IosFonts.semibold(), 0xFFFDE68A);
                pHead.setText("❄️  " + (d.year > 0 ? d.year : t("Всё время", "All time")) + " · " + arch[1]);
                poster.addView(pHead, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

                addFestiveMetricLine(ctx, poster, t("Сообщений", "Messages"), fmt(d.totalMessages));
                addFestiveMetricLine(ctx, poster, t("Активных дней", "Active days"), fmt(d.activeDays));
                addFestiveMetricLine(ctx, poster, t("Лучшая серия", "Best streak"), d.longestStreak + " " + t("дн.", "d"));
                addFestiveMetricLine(ctx, poster, t("Пиковый час", "Peak hour"), String.format(Locale.US, "%02d:00", d.peakHour));
                if (!d.topPeople.isEmpty()) {
                    addFestiveMetricLine(ctx, poster, t("Собеседник №1", "Top person"), d.topPeople.get(0).title);
                }
                if (!d.topEmoji.isEmpty()) {
                    addFestiveMetricLine(ctx, poster, t("Эмодзи №1", "Top emoji"), d.topEmoji.get(0).getKey() + " ×" + fmt(d.topEmoji.get(0).getValue()));
                }
                addFestiveMetricLine(ctx, poster, t("Стикеры", "Stickers"), fmt(d.stickersCount));
                addFestiveMetricLine(ctx, poster, t("Написано слов", "Words written"), fmt(d.wordsWritten));
                box.addView(poster, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

                final TextView shareImgBtn = label(ctx, 15.5f, IosFonts.semibold(), 0xFF0A1026);
                shareImgBtn.setText(t("Поделиться картинкой", "Share image card"));
                shareImgBtn.setGravity(Gravity.CENTER);
                shareImgBtn.setPadding(dp(18), dp(13), dp(18), dp(13));
                final GradientDrawable sb = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0xFFFEF08A, 0xFFBAE6FD});
                sb.setCornerRadius(dp(16));
                shareImgBtn.setBackground(sb);
                shareImgBtn.setOnClickListener(v -> sharePosterPng(d));
                box.addView(shareImgBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

                final TextView shareTxtBtn = label(ctx, 15f, IosFonts.semibold(), Color.WHITE);
                shareTxtBtn.setText(t("Поделиться текстом", "Share summary text"));
                shareTxtBtn.setGravity(Gravity.CENTER);
                shareTxtBtn.setPadding(dp(18), dp(12), dp(18), dp(12));
                shareTxtBtn.setBackground(makeFestiveChipBg(true, 16));
                shareTxtBtn.setOnClickListener(v -> shareSummaryText(d));
                box.addView(shareTxtBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                break;
            }
        }
    }

    // ---- Simplified Inset-Grouped Stats Mode (default for past years) -------------------------

    private void renderEmptyStats() {
        final Context ctx = getContext();
        statsContent.removeAllViews();
        statsContent.addView(buildYearStrip(ctx, false), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        final LinearLayout c = addStatsCard(ctx, true);
        final TextView tv = label(ctx, 17f, IosFonts.semibold(), statsPrimaryText());
        tv.setGravity(Gravity.CENTER);
        tv.setText(t("Нет сообщений за этот период", "No messages in this period"));
        c.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 6));
        final TextView sub = label(ctx, 14f, IosFonts.regular(), statsSecondaryText());
        sub.setGravity(Gravity.CENTER);
        sub.setText(t("Попробуйте выбрать другой год или нажмите ↻, чтобы повторить загрузку.", "Try picking another year or tap ↻ to retry."));
        c.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
    }

    private void renderSimplifiedStats() {
        final Context ctx = getContext();
        final WrappedData d = this.data;
        statsContent.removeAllViews();

        statsContent.addView(buildYearStrip(ctx, false), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Prominent «показать карточки» banner for past years / stats mode
        final LinearLayout toggleCard = new LinearLayout(ctx);
        toggleCard.setOrientation(LinearLayout.HORIZONTAL);
        toggleCard.setGravity(Gravity.CENTER_VERTICAL);
        toggleCard.setPadding(dp(16), dp(12), dp(16), dp(12));
        final GradientDrawable tcBg = new GradientDrawable();
        tcBg.setCornerRadius(dp(18));
        tcBg.setColor(ColorUtils.setAlphaComponent(accent(), isDark() ? 0x29 : 0x18));
        toggleCard.setBackground(tcBg);
        final TextView tcText = label(ctx, 14.5f, IosFonts.semibold(), accent());
        tcText.setText(Emoji.replaceEmoji("✨  " + t("Показать карточки", "Show cards"), tcText.getPaint().getFontMetricsInt(), false));
        toggleCard.addView(tcText, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        final TextView tcArrow = label(ctx, 16f, IosFonts.semibold(), accent());
        tcArrow.setText("›");
        toggleCard.addView(tcArrow, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        toggleCard.setOnClickListener(v -> {
            cardMode = true;
            render();
        });
        statsContent.addView(toggleCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 4, 16, 8));

        if (syncingServer) {
            syncInlineBanner = label(ctx, 12.5f, IosFonts.medium(), accent());
            syncInlineBanner.setGravity(Gravity.CENTER);
            syncInlineBanner.setPadding(dp(16), dp(6), dp(16), dp(6));
            statsContent.addView(syncInlineBanner, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            updateLoadingProgressUi();
        }

        // Overview hero card
        final LinearLayout hero = addStatsCard(ctx, true);
        final TextView big = label(ctx, 38f, IosFonts.bold(), statsPrimaryText());
        big.setText(fmt(d.totalMessages));
        big.setGravity(Gravity.CENTER);
        hero.addView(big, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        final TextView sub = label(ctx, 13.5f, IosFonts.regular(), statsSecondaryText());
        sub.setText(d.rangeText + " · " + computeArchetype(d)[1]);
        sub.setGravity(Gravity.CENTER);
        hero.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 12));
        addStatsKvRow(ctx, hero, t("Отправлено", "Sent"), fmt(d.sentByMe), true);
        addStatsKvRow(ctx, hero, t("Получено", "Received"), fmt(d.received), true);
        addStatsKvRow(ctx, hero, t("Активных чатов", "Active chats"), fmt(d.totalDialogs), true);
        addStatsKvRow(ctx, hero, t("Активных дней", "Active days"), fmt(d.activeDays), true);
        addStatsKvRow(ctx, hero, t("Лучшая серия", "Best streak"), d.longestStreak + " " + t("дн.", "d"), true);
        addStatsKvRow(ctx, hero, t("Написано слов", "Words written"), fmt(d.wordsWritten), false);

        if (!d.topPeople.isEmpty()) {
            addStatsHeader(ctx, t("Близкие люди", "Top People"));
            final LinearLayout pc = addStatsCard(ctx, true);
            final int max = Math.min(8, d.topPeople.size());
            final int topCnt = Math.max(1, d.topPeople.get(0).count);
            for (int i = 0; i < max; i++) {
                pc.addView(makePeerRow(ctx, i + 1, d.topPeople.get(i), topCnt, d.totalMessages, false),
                    LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, i < max - 1 ? 10 : 0));
            }
        }

        if (!d.topGroups.isEmpty()) {
            addStatsHeader(ctx, t("Активные группы", "Top Groups"));
            final LinearLayout gc = addStatsCard(ctx, true);
            final int max = Math.min(5, d.topGroups.size());
            final int topCnt = Math.max(1, d.topGroups.get(0).count);
            for (int i = 0; i < max; i++) {
                gc.addView(makePeerRow(ctx, i + 1, d.topGroups.get(i), topCnt, d.totalMessages, false),
                    LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, i < max - 1 ? 10 : 0));
            }
        }

        if (!d.topChannels.isEmpty()) {
            addStatsHeader(ctx, t("Активные каналы", "Top Channels"));
            final LinearLayout cc = addStatsCard(ctx, true);
            final int max = Math.min(5, d.topChannels.size());
            final int topCnt = Math.max(1, d.topChannels.get(0).count);
            for (int i = 0; i < max; i++) {
                cc.addView(makePeerRow(ctx, i + 1, d.topChannels.get(i), topCnt, d.totalMessages, false),
                    LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, i < max - 1 ? 10 : 0));
            }
        }

        addStatsHeader(ctx, t("Активность", "Activity"));
        final LinearLayout ac = addStatsCard(ctx, true);
        final String[] chrono = computeChronotype(d);
        addStatsKvRow(ctx, ac, t("Хронотип", "Chronotype"), chrono[1], true);
        addStatsKvRow(ctx, ac, t("Пиковый час", "Peak hour"), String.format(Locale.US, "%02d:00", d.peakHour), true);
        addStatsKvRow(ctx, ac, t("Пиковый месяц", "Peak month"), monthName(d.peakMonth), true);
        addStatsKvRow(ctx, ac, t("Любимый день недели", "Favorite weekday"), weekdayName(d.peakWeekday), false);
        ac.addView(new MiniBarChart(ctx, d.byMonth, d.peakMonth, false, false),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 96, 0, 12, 0, 0));

        addStatsHeader(ctx, t("Медиа и эмоции", "Media & Emoji"));
        final LinearLayout mc = addStatsCard(ctx, true);
        addStatsKvRow(ctx, mc, t("Фото", "Photos"), fmt(d.photosCount), true);
        addStatsKvRow(ctx, mc, t("Видео", "Videos"), fmt(d.videosCount), true);
        addStatsKvRow(ctx, mc, t("Голосовые", "Voice"), fmt(d.voiceCount) + (d.voiceRoundMinutes > 0 ? " (" + d.voiceRoundMinutes + " " + t("мин", "m") + ")" : ""), true);
        addStatsKvRow(ctx, mc, t("Кружки", "Video notes"), fmt(d.roundCount), true);
        addStatsKvRow(ctx, mc, t("Стикеры", "Stickers"), fmt(d.stickersCount), true);
        addStatsKvRow(ctx, mc, t("GIF", "GIFs"), fmt(d.gifsCount), true);
        addStatsKvRow(ctx, mc, t("Файлы", "Files"), fmt(d.filesCount), true);
        addStatsKvRow(ctx, mc, t("Ссылки", "Links"), fmt(d.linksCount), !d.topEmoji.isEmpty());
        if (!d.topEmoji.isEmpty()) {
            final StringBuilder es = new StringBuilder();
            for (int i = 0; i < Math.min(6, d.topEmoji.size()); i++) {
                if (i > 0) es.append("  ");
                es.append(d.topEmoji.get(i).getKey()).append("×").append(d.topEmoji.get(i).getValue());
            }
            addStatsKvRow(ctx, mc, t("Топ эмодзи", "Top emoji"), es.toString(), false);
        }

        if (!d.topStickers.isEmpty()) {
            addStatsHeader(ctx, t("Топ стикеров", "Top Stickers"));
            final LinearLayout sc = addStatsCard(ctx, true);
            final LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            final int show = Math.min(4, d.topStickers.size());
            for (int i = 0; i < show; i++) {
                row.addView(makeStickerTile(ctx, d.topStickers.get(i), false),
                    LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, i == 0 ? 0 : 4, 0, i == show - 1 ? 0 : 4, 0));
            }
            sc.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        // Export buttons
        addStatsHeader(ctx, t("Поделиться", "Share"));
        final LinearLayout shareRow = new LinearLayout(ctx);
        shareRow.setOrientation(LinearLayout.HORIZONTAL);
        final TextView imgBtn = label(ctx, 14.5f, IosFonts.semibold(), accent());
        imgBtn.setText(t("Картинкой", "Image"));
        imgBtn.setGravity(Gravity.CENTER);
        imgBtn.setPadding(0, dp(14), 0, dp(14));
        imgBtn.setBackground(makeStatsCardBg(18));
        imgBtn.setOnClickListener(v -> sharePosterPng(d));
        final TextView txtBtn = label(ctx, 14.5f, IosFonts.semibold(), accent());
        txtBtn.setText(t("Текстом", "Text"));
        txtBtn.setGravity(Gravity.CENTER);
        txtBtn.setPadding(0, dp(14), 0, dp(14));
        txtBtn.setBackground(makeStatsCardBg(18));
        txtBtn.setOnClickListener(v -> shareSummaryText(d));
        shareRow.addView(imgBtn, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 5, 0));
        shareRow.addView(txtBtn, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 5, 0, 0, 0));
        statsContent.addView(shareRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 12));

        final TextView foot = label(ctx, 12.5f, IosFonts.regular(), statsSecondaryText());
        foot.setText(t("Статистика собрана локально из ваших диалогов. Данные никуда не отправляются.",
            "Computed locally from your dialogs. Nothing leaves your device."));
        statsContent.addView(foot, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 32, 4, 32, 16));
    }

    private void addStatsHeader(Context ctx, String title) {
        final TextView tv = label(ctx, 13f, IosFonts.regular(), statsSecondaryText());
        final boolean lower = IosStrings.isLowercaseActive();
        tv.setAllCaps(!lower);
        tv.setText(lower ? IosStrings.lowerUiText(title) : title);
        statsContent.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 32, 20, 32, 7));
    }

    private LinearLayout addStatsCard(Context ctx, boolean pad) {
        final LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setBackground(makeStatsCardBg(20));
        if (pad) ll.setPadding(dp(16), dp(14), dp(16), dp(14));
        statsContent.addView(ll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));
        return ll;
    }

    private void addStatsKvRow(Context ctx, LinearLayout parent, String k, String v, boolean div) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        final TextView kt = label(ctx, 15.5f, IosFonts.regular(), statsPrimaryText());
        kt.setText(k);
        kt.setSingleLine(true);
        kt.setEllipsize(TextUtils.TruncateAt.END);
        final TextView vt = label(ctx, 15.5f, IosFonts.medium(), statsSecondaryText());
        vt.setText(Emoji.replaceEmoji(v, vt.getPaint().getFontMetricsInt(), false));
        vt.setSingleLine(true);
        vt.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(kt, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 10, 0));
        row.addView(vt, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        parent.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        if (div) {
            final View line = new View(ctx);
            line.setBackgroundColor(statsDivider());
            parent.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));
        }
    }

    // ---- Shared row/tile widgets --------------------------------------------------------------

    private View festiveKpiTile(Context ctx, String val, String lbl) {
        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(10), dp(12), dp(10), dp(12));
        box.setBackground(makeFestiveChipBg(false, 18));
        final TextView v = label(ctx, 21f, IosFonts.bold(), Color.WHITE);
        v.setText(val);
        v.setSingleLine(true);
        box.addView(v, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        final TextView l = label(ctx, 12f, IosFonts.medium(), 0xB8FFFFFF);
        l.setText(lbl);
        l.setSingleLine(true);
        box.addView(l, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        return box;
    }

    private void addFestiveMetricLine(Context ctx, LinearLayout parent, String k, String v) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6.5f), 0, dp(6.5f));
        final TextView kt = label(ctx, 14f, IosFonts.regular(), 0xCCFFFFFF);
        kt.setText(Emoji.replaceEmoji(k, kt.getPaint().getFontMetricsInt(), false));
        kt.setSingleLine(true);
        kt.setEllipsize(TextUtils.TruncateAt.END);
        final TextView vt = label(ctx, 14.5f, IosFonts.semibold(), Color.WHITE);
        vt.setText(Emoji.replaceEmoji(v, vt.getPaint().getFontMetricsInt(), false));
        vt.setSingleLine(true);
        vt.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(kt, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 10, 0));
        row.addView(vt, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        parent.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void addMediaBar(Context ctx, LinearLayout parent, String name, int count, int max, int barColor, boolean festive) {
        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        final TextView nt = label(ctx, 13.5f, IosFonts.medium(), festive ? Color.WHITE : statsPrimaryText());
        nt.setText(Emoji.replaceEmoji(name, nt.getPaint().getFontMetricsInt(), false));
        final TextView ct = label(ctx, 13.5f, IosFonts.semibold(), festive ? 0xD9FFFFFF : statsSecondaryText());
        ct.setText(fmt(count));
        top.addView(nt, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        top.addView(ct, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        col.addView(top, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

        final LinearLayout track = new LinearLayout(ctx);
        track.setOrientation(LinearLayout.HORIZONTAL);
        final GradientDrawable trBg = new GradientDrawable();
        trBg.setCornerRadius(dp(4));
        trBg.setColor(festive ? 0x24FFFFFF : (isDark() ? 0x1FFFFFFF : 0x12000000));
        track.setBackground(trBg);
        final float frac = count <= 0 ? 0f : Math.max(0.03f, count / (float) Math.max(1, max));
        if (frac > 0f) {
            final View fill = new View(ctx);
            final GradientDrawable fb = new GradientDrawable();
            fb.setCornerRadius(dp(4));
            fb.setColor(barColor);
            fill.setBackground(fb);
            track.addView(fill, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, frac));
            if (frac < 1f) {
                track.addView(new View(ctx), LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f - frac));
            }
        }
        col.addView(track, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 7));
        parent.addView(col, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
    }

    private View makePeerRow(Context ctx, int rank, PeerStat p, int topCount, int totalAll, boolean festive) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (festive) {
            row.setPadding(dp(10), dp(8), dp(12), dp(8));
            row.setBackground(makeFestiveChipBg(rank == 1, 16));
        }

        final TextView rk = label(ctx, 13f, IosFonts.bold(),
            rank == 1 ? (festive ? 0xFFFDE68A : accent()) : (festive ? 0xB8FFFFFF : statsSecondaryText()));
        rk.setText(rank == 1 ? "🥇" : rank == 2 ? "🥈" : rank == 3 ? "🥉" : String.valueOf(rank));
        rk.setGravity(Gravity.CENTER);
        row.addView(rk, LayoutHelper.createLinear(24, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));

        final BackupImageView av = new BackupImageView(ctx);
        av.setRoundRadius(dp(18));
        final MessagesController mc = MessagesController.getInstance(account);
        final AvatarDrawable ad = new AvatarDrawable();
        if (DialogObject.isUserDialog(p.dialogId)) {
            final TLRPC.User u = mc.getUser(p.dialogId);
            if (u != null) {
                ad.setInfo(account, u);
                av.setForUserOrChat(u, ad);
            } else {
                ad.setInfo(p.dialogId, p.title, "");
                av.setImageDrawable(ad);
            }
        } else {
            final TLRPC.Chat c = mc.getChat(-p.dialogId);
            if (c != null) {
                ad.setInfo(account, c);
                av.setForUserOrChat(c, ad);
            } else {
                ad.setInfo(p.dialogId, p.title, "");
                av.setImageDrawable(ad);
            }
        }
        row.addView(av, LayoutHelper.createLinear(36, 36, 0, 0, 10, 0));

        final LinearLayout mid = new LinearLayout(ctx);
        mid.setOrientation(LinearLayout.VERTICAL);
        final TextView nm = label(ctx, 14.5f, IosFonts.semibold(), festive ? Color.WHITE : statsPrimaryText());
        nm.setText(p.title);
        nm.setSingleLine(true);
        nm.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(nm, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final LinearLayout barTrack = new LinearLayout(ctx);
        barTrack.setOrientation(LinearLayout.HORIZONTAL);
        final float frac = Math.max(0.05f, p.count / (float) Math.max(1, topCount));
        final View barFill = new View(ctx);
        final GradientDrawable bf = new GradientDrawable();
        bf.setCornerRadius(dp(3));
        bf.setColor(festive ? (rank == 1 ? 0xFFFDE68A : 0xCC7DD3FC) : accent());
        barFill.setBackground(bf);
        barTrack.addView(barFill, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, frac));
        if (frac < 1f) {
            barTrack.addView(new View(ctx), LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f - frac));
        }
        mid.addView(barTrack, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 4, 0, 4, 0, 0));
        row.addView(mid, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 10, 0));

        final int sharePct = totalAll > 0 ? Math.max(1, Math.round(p.count * 100f / totalAll)) : 0;
        final TextView cnt = label(ctx, 13f, IosFonts.semibold(), festive ? Color.WHITE : statsSecondaryText());
        cnt.setText(fmt(p.count) + (sharePct > 0 ? " · " + sharePct + "%" : ""));
        cnt.setSingleLine(true);
        row.addView(cnt, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        return row;
    }

    private View makeStickerTile(Context ctx, StickerStat s, boolean festive) {
        final LinearLayout cell = new LinearLayout(ctx);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(dp(6), dp(8), dp(6), dp(8));
        if (festive) {
            cell.setBackground(makeFestiveChipBg(false, 18));
        } else {
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(isDark() ? 0x14FFFFFF : 0x0A000000);
            cell.setBackground(bg);
        }
        if (s.document != null) {
            final BackupImageView img = new BackupImageView(ctx);
            img.setAspectFit(true);
            img.setImage(ImageLocation.getForDocument(s.document), "64_64", "webp", null, s.document);
            cell.addView(img, LayoutHelper.createLinear(54, 54));
        } else {
            final TextView em = label(ctx, 32f, IosFonts.regular(), festive ? Color.WHITE : statsPrimaryText());
            final String alt = TextUtils.isEmpty(s.altEmoji) ? "🎭" : s.altEmoji;
            em.setText(Emoji.replaceEmoji(alt, em.getPaint().getFontMetricsInt(), false));
            cell.addView(em, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        }
        final TextView cnt = label(ctx, 11.5f, IosFonts.semibold(), festive ? 0xE6FFFFFF : statsSecondaryText());
        final String emPrefix = !TextUtils.isEmpty(s.altEmoji) ? (s.altEmoji + " ") : "";
        cnt.setText(Emoji.replaceEmoji(emPrefix + "×" + fmt(s.count), cnt.getPaint().getFontMetricsInt(), false));
        cnt.setSingleLine(true);
        cell.addView(cnt, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
        return cell;
    }

    // ---- Mini bar chart -----------------------------------------------------------------------

    private static final class MiniBarChart extends View {
        private final int[] values;
        private final int peakIdx;
        private final boolean hourly;
        private final boolean festive;
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint txtPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        MiniBarChart(Context ctx, int[] values, int peakIdx, boolean hourly, boolean festive) {
            super(ctx);
            this.values = values;
            this.peakIdx = peakIdx;
            this.hourly = hourly;
            this.festive = festive;
            txtPaint.setTextSize(dp(10f));
            txtPaint.setTypeface(IosFonts.regular());
            txtPaint.setTextAlign(Paint.Align.CENTER);
            txtPaint.setColor(festive ? 0x99FFFFFF : statsSecondaryText());
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final int n = values.length;
            if (n == 0) return;
            int max = 1;
            for (int v : values) if (v > max) max = v;
            final float w = getWidth();
            final float labelH = hourly ? dp(16) : 0;
            final float h = getHeight() - labelH - dp(4);
            final float step = w / n;
            final float gap = hourly ? dp(2f) : dp(5f);
            final float bw = Math.max(dp(2.5f), step - gap);
            final float r = Math.min(dp(5f), bw / 2f);

            final int hi = festive ? 0xFFFDE68A : accent();
            final int lo = festive ? 0x807DD3FC : ColorUtils.setAlphaComponent(accent(), isDark() ? 0x66 : 0x55);

            for (int i = 0; i < n; i++) {
                final float bh = Math.max(dp(4), h * (values[i] / (float) max));
                final float left = i * step + (step - bw) / 2f;
                rf.set(left, h - bh + dp(2), left + bw, h + dp(2));
                barPaint.setColor(i == peakIdx ? hi : lo);
                canvas.drawRoundRect(rf, r, r, barPaint);
                if (hourly && (i == 0 || i == 6 || i == 12 || i == 18 || i == 23)) {
                    canvas.drawText(String.valueOf(i), left + bw / 2f, getHeight() - dp(2), txtPaint);
                }
            }
        }
    }

    // ---- Smart Archetypes, Chronotypes & Insights ---------------------------------------------

    private static String pct(int part, int total) {
        return Math.round(part * 100f / Math.max(1, total)) + "% · " + fmt(part);
    }

    private static String[] computeArchetype(WrappedData d) {
        final int tot = Math.max(1, d.totalMessages);
        if (d.nightMessages * 100 / tot >= 22) {
            return new String[]{"🦉", t("Ночной философ", "Midnight Philosopher"),
                t("Почти четверть сообщений вы отправили, когда город уже спит.", "Nearly a quarter of your messages happened while the city slept.")};
        }
        if (d.voiceCount + d.roundCount >= Math.max(40, tot / 14)) {
            return new String[]{"🎙", t("Голосовой подкастер", "Voice Podcaster"),
                t("Вы предпочитаете живой голос и кружки сухим текстам.", "You bring chats to life with voice notes and video circles.")};
        }
        if (d.stickersCount >= Math.max(80, tot / 10)) {
            return new String[]{"🎭", t("Мастер стикеров", "Sticker Virtuoso"),
                t("У вас найдётся идеальный стикер для любой ситуации.", "You have the exact sticker reaction for every possible moment.")};
        }
        if (d.longestStreak >= 100) {
            return new String[]{"🔥", t("Неудержимый импульс", "Unstoppable Spark"),
                t("Серия из " + d.longestStreak + " дней подряд — вы всегда на связи.", "A " + d.longestStreak + "-day streak shows you never miss a beat.")};
        }
        if (d.photosCount + d.videosCount >= Math.max(80, tot / 8)) {
            return new String[]{"📸", t("Хроникёр моментов", "Moment Chronicler"),
                t("Вы сохраняете и делитесь годом в сотнях фото и видео.", "You captured and shared your year through photos and videos.")};
        }
        if (d.sentByMe > 0 && d.charsWritten / (float) d.sentByMe >= 55) {
            return new String[]{"📖", t("Автор лонгридов", "Thoughtful Storyteller"),
                t("Вы пишете глубоко, подробно и с вниманием к деталям.", "Your messages are rich, thoughtful, and detailed.")};
        }
        if (d.totalDialogs >= 50) {
            return new String[]{"🌐", t("Центр притяжения", "Social Magnet"),
                t("Десятки активных бесед — вокруг вас всегда кипит жизнь.", "Dozens of active threads — conversations orbit around you.")};
        }
        return new String[]{"✨", t("Мастер диалогов", "Conversation Maestro"),
            t("Гармоничный баланс живого общения, юмора и важных моментов.", "A balanced mix of real talk, humor, and memorable moments.")};
    }

    private static String[] computeChronotype(WrappedData d) {
        final int h = d.peakHour;
        if (h >= 0 && h < 5) {
            return new String[]{"🌌", t("Полуночник", "Midnight Owl"),
                t("Самые душевные разговоры у вас начинаются после полуночи.", "Your best conversations kick off after midnight.")};
        }
        if (h >= 5 && h < 11) {
            return new String[]{"🌅", t("Ранний жаворонок", "Early Bird"),
                t("Вы заряжаете чаты энергией с самого утра.", "You bring energy to your chats first thing in the morning.")};
        }
        if (h >= 11 && h < 17) {
            return new String[]{"☀️", t("Дневной спринтер", "Daytime Sprinter"),
                t("Пик вашей активности приходится на разгар рабочего дня.", "Your activity peaks right in the middle of the day.")};
        }
        return new String[]{"🌆", t("Вечерний собеседник", "Evening Storyteller"),
            t("Под вечер вы наверстываете всё самое интересное за день.", "Evenings are your prime time to catch up and unwind.")};
    }

    private static List<String> buildInsights(WrappedData d) {
        final List<String> list = new ArrayList<>();
        if (d.wordsWritten >= 1500) {
            final float books = d.wordsWritten / 16500f; // «Маленький принц» ~16.5k words
            if (books >= 0.5f) {
                list.add("📚 " + t(
                    String.format(Locale.US, "Вы написали %.1f× объёма «Маленького принца».", books),
                    String.format(Locale.US, "You wrote %.1f× the length of The Little Prince.", books)));
            } else {
                list.add("📝 " + t(
                    "Вы написали около " + Math.max(1, Math.round(d.wordsWritten / 300f)) + " страниц книжного текста.",
                    "You wrote about " + Math.max(1, Math.round(d.wordsWritten / 300f)) + " book pages of text."));
            }
        }
        if (d.voiceRoundMinutes >= 15) {
            list.add("🎧 " + t(
                "Голосовых и кружков хватит на " + Math.max(1, Math.round(d.voiceRoundMinutes / 30f)) + " выпуск(ов) подкаста.",
                "Your voice notes equal about " + Math.max(1, Math.round(d.voiceRoundMinutes / 30f)) + " podcast episode(s)."));
        }
        if (d.questionsCount > 0 || d.exclamationsCount > 0) {
            list.add("❓ " + t(
                "Вопросов задано: " + fmt(d.questionsCount) + " · восклицаний: " + fmt(d.exclamationsCount) + ".",
                "Questions asked: " + fmt(d.questionsCount) + " · exclamations: " + fmt(d.exclamationsCount) + "."));
        }
        if (d.sentByMe > 0 && d.received > 0) {
            final int sendPct = Math.round(d.sentByMe * 100f / Math.max(1, d.sentByMe + d.received));
            list.add(sendPct >= 55
                ? ("💬 " + t("Вы чаще ведёте разговор (" + sendPct + "% сообщений — ваши).", "You usually lead the chat (" + sendPct + "% sent by you)."))
                : sendPct <= 45
                    ? ("👂 " + t("Вы внимательный слушатель (" + (100 - sendPct) + "% — входящие).", "You're a great listener (" + (100 - sendPct) + "% incoming)."))
                    : ("⚖️ " + t("Почти идеальный баланс 50/50 в переписках!", "Nearly perfect 50/50 conversation balance!")));
        }
        return list;
    }

    private static String monthName(int m) {
        final String[] ru = {"январь", "февраль", "март", "апрель", "май", "июнь", "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь"};
        final String[] en = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
        final int idx = Math.max(0, Math.min(11, m));
        return IosStrings.lowerServerText(IosgramConfig.isRussian() ? ru[idx] : en[idx]);
    }

    private static String weekdayName(int w) {
        final String[] ru = {"понедельник", "вторник", "среда", "четверг", "пятница", "суббота", "воскресенье"};
        final String[] en = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        final int idx = Math.max(0, Math.min(6, w));
        return IosStrings.lowerServerText(IosgramConfig.isRussian() ? ru[idx] : en[idx]);
    }

    // ---- Share: Summary Text & Festive 1080×1920 PNG Poster -----------------------------------

    private void shareSummaryText(WrappedData d) {
        final String[] arch = computeArchetype(d);
        final StringBuilder sb = new StringBuilder();
        sb.append("❄️ ").append(d.year > 0 ? ("iOSgram Wrapped " + d.year) : "iOSgram Wrapped").append("\n");
        sb.append(arch[0]).append(" ").append(arch[1]).append("\n\n");
        sb.append("💬 ").append(t("Сообщений: ", "Messages: ")).append(fmt(d.totalMessages))
            .append(" (↑").append(fmt(d.sentByMe)).append(" / ↓").append(fmt(d.received)).append(")\n");
        sb.append("📅 ").append(t("Активных дней: ", "Active days: ")).append(fmt(d.activeDays))
            .append(" · ").append(t("серия: ", "streak: ")).append(d.longestStreak).append("\n");
        sb.append("⏰ ").append(t("Пик активности: ", "Peak hour: ")).append(String.format(Locale.US, "%02d:00", d.peakHour)).append("\n");
        if (!d.topPeople.isEmpty()) {
            sb.append("🥇 ").append(t("Собеседник №1: ", "Top person: ")).append(d.topPeople.get(0).title).append("\n");
        }
        sb.append("🎭 ").append(t("Стикеры: ", "Stickers: ")).append(fmt(d.stickersCount));
        if (!d.topEmoji.isEmpty()) {
            sb.append(" · ").append(d.topEmoji.get(0).getKey()).append(" ×").append(fmt(d.topEmoji.get(0).getValue()));
        }
        sb.append("\n✍️ ").append(t("Слов написано: ", "Words written: ")).append(fmt(d.wordsWritten));
        try {
            final Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TEXT, sb.toString());
            getContext().startActivity(Intent.createChooser(intent, t("Поделиться итогами", "Share Wrapped")));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void sharePosterPng(WrappedData d) {
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap bmp = null;
            try {
                final int W = 1080, H = 1920;
                bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
                final Canvas c = new Canvas(bmp);
                final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

                // Festive New Year gradient background
                p.setShader(new LinearGradient(0, 0, W * 0.4f, H,
                    new int[]{0xFF071429, 0xFF15295B, 0xFF28123E},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, W, H, p);

                // Aurora glows
                p.setShader(new RadialGradient(W * 0.2f, H * 0.16f, 560, new int[]{0x6638BDF8, 0}, null, Shader.TileMode.CLAMP));
                c.drawCircle(W * 0.2f, H * 0.16f, 560, p);
                p.setShader(new RadialGradient(W * 0.84f, H * 0.72f, 580, new int[]{0x55F472B6, 0}, null, Shader.TileMode.CLAMP));
                c.drawCircle(W * 0.84f, H * 0.72f, 580, p);
                p.setShader(new RadialGradient(W * 0.5f, H * 0.9f, 500, new int[]{0x44FDE68A, 0}, null, Shader.TileMode.CLAMP));
                c.drawCircle(W * 0.5f, H * 0.9f, 500, p);
                p.setShader(null);

                // Decorative snow dots
                long seed = 2026L;
                for (int i = 0; i < 65; i++) {
                    seed = seed * 6364136223846793005L + 1442695040888963407L;
                    final float sx = (((seed >>> 16) & 0xFFFF) / 65535f) * W;
                    seed = seed * 6364136223846793005L + 1442695040888963407L;
                    final float sy = (((seed >>> 16) & 0xFFFF) / 65535f) * H;
                    final float sr = 3f + (i % 5) * 2.2f;
                    p.setColor(Color.argb(60 + (i % 6) * 25, 255, 255, 255));
                    c.drawCircle(sx, sy, sr, p);
                }

                // Translucent glass card
                final RectF card = new RectF(84, 210, W - 84, H - 200);
                p.setColor(0x22FFFFFF);
                c.drawRoundRect(card, 64, 64, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.5f);
                p.setColor(0x66FFFFFF);
                c.drawRoundRect(card, 64, 64, p);
                p.setStyle(Paint.Style.FILL);

                final String[] arch = computeArchetype(d);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(IosFonts.semibold());
                p.setTextSize(34);
                p.setColor(0xFFFDE68A);
                c.drawText("IOSGRAM WRAPPED · " + (d.year > 0 ? d.year : "ALL TIME"), W / 2f, 320, p);

                p.setTypeface(IosFonts.bold());
                p.setTextSize(156);
                p.setColor(Color.WHITE);
                c.drawText(fmt(d.totalMessages), W / 2f, 520, p);

                p.setTypeface(IosFonts.medium());
                p.setTextSize(40);
                p.setColor(0xD9FFFFFF);
                c.drawText(t("сообщений за год", "total messages"), W / 2f, 585, p);

                p.setTypeface(IosFonts.bold());
                p.setTextSize(48);
                p.setColor(0xFFBAE6FD);
                c.drawText(arch[1], W / 2f, 705, p);

                // Key rows
                final String[][] rows = {
                    {t("Отправлено / получено", "Sent / received"), fmt(d.sentByMe) + " / " + fmt(d.received)},
                    {t("Активных дней", "Active days"), fmt(d.activeDays)},
                    {t("Лучшая серия", "Best streak"), d.longestStreak + " " + t("дн.", "days")},
                    {t("Пиковый час", "Peak hour"), String.format(Locale.US, "%02d:00", d.peakHour)},
                    {t("Пиковый месяц", "Peak month"), monthName(d.peakMonth)},
                    {t("Собеседник №1", "Top person"), !d.topPeople.isEmpty() ? d.topPeople.get(0).title : "—"},
                    {t("Стикеры", "Stickers"), fmt(d.stickersCount)},
                    {t("Слов написано", "Words written"), fmt(d.wordsWritten)},
                };
                float y = 845;
                for (String[] r : rows) {
                    p.setTextAlign(Paint.Align.LEFT);
                    p.setTypeface(IosFonts.regular());
                    p.setTextSize(36);
                    p.setColor(0xB8FFFFFF);
                    c.drawText(r[0], 150, y, p);
                    p.setTextAlign(Paint.Align.RIGHT);
                    p.setTypeface(IosFonts.semibold());
                    p.setColor(Color.WHITE);
                    String val = r[1];
                    if (val.length() > 22) val = val.substring(0, 21) + "…";
                    c.drawText(val, W - 150, y, p);
                    p.setColor(0x22FFFFFF);
                    c.drawRect(150, y + 26, W - 150, y + 28, p);
                    y += 96;
                }

                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(IosFonts.medium());
                p.setTextSize(30);
                p.setColor(0x88FFFFFF);
                c.drawText(d.rangeText + " · iOSgram", W / 2f, H - 110, p);

                final File dir = new File(getContext().getCacheDir(), "wrapped");
                if (!dir.exists()) dir.mkdirs();
                final File out = new File(dir, "iosgram_wrapped_" + (d.year > 0 ? d.year : "all") + ".png");
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, fos);
                }
                final Uri uri = FileProvider.getUriForFile(getContext(), ApplicationLoader.getApplicationId() + ".provider", out);
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        final Intent i = new Intent(Intent.ACTION_SEND);
                        i.setType("image/png");
                        i.putExtra(Intent.EXTRA_STREAM, uri);
                        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        getContext().startActivity(Intent.createChooser(i, t("Поделиться карточкой", "Share card")));
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                });
            } catch (Throwable e) {
                FileLog.e(e);
                AndroidUtilities.runOnUIThread(() ->
                    Toast.makeText(getContext(), t("Не удалось сохранить картинку", "Failed to save image"), Toast.LENGTH_SHORT).show());
            } finally {
                if (bmp != null) bmp.recycle();
            }
        });
    }

    // ---- Full-year Real Account Collector (SQLite + MTProto RPC) ------------------------------

    private interface ProgressListener {
        void onProgress(int done, int total, int messages, int floodWaitSec);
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
        final Calendar cal = Calendar.getInstance();

        // Phase 9 #1: lossless per-dialog message ID deduplication (replaces colliding (uid<<24)^mid key)
        final HashMap<Long, HashSet<Integer>> seenByDialog = new HashMap<>(256);
        final HashMap<Long, Integer> peerCounts = new HashMap<>();
        final HashMap<Long, Integer> peerSent = new HashMap<>();
        final HashMap<String, Integer> emojiCounts = new HashMap<>();
        final HashMap<Long, StickerStat> stickerCounts = new HashMap<>();
        final HashMap<String, Integer> wordCounts = new HashMap<>();
        final HashMap<Integer, Integer> dayCounts = new HashMap<>();
        final BitSet dayBits = new BitSet(400);

        int totalMessages;
        int sentByMe;
        int received;
        int serverDialogsScanned;
        int serverDialogsTotal;
        long charsWritten;
        long wordsWritten;
        int questionsCount;
        int exclamationsCount;
        int voiceCount;
        int roundCount;
        long totalVoiceSec;
        int stickersCount;
        int photosCount;
        int videosCount;
        int gifsCount;
        int filesCount;
        int linksCount;
        int busiestDayCount;
        int busiestDayTs;
        int nightMessages;
        int morningMessages;
        int afternoonMessages;
        int eveningMessages;
        final int[] byHour = new int[24];
        final int[] byMonth = new int[12];
        final int[] byWeekday = new int[7];

        CollectorState(int account, int year) {
            this.account = account;
            this.year = year;
            this.selfId = UserConfig.getInstance(account).getClientUserId();
            if (year > 0) {
                final Calendar c = Calendar.getInstance();
                c.set(year, Calendar.JANUARY, 1, 0, 0, 0);
                c.set(Calendar.MILLISECOND, 0);
                this.startTs = (int) (c.getTimeInMillis() / 1000L);
                c.set(year, Calendar.DECEMBER, 31, 23, 59, 59);
                this.endTs = (int) (c.getTimeInMillis() / 1000L);
            } else {
                this.startTs = 1;
                this.endTs = (int) (System.currentTimeMillis() / 1000L) + 86400;
            }
        }

        boolean shouldSkipDialog(long did) {
            // Phase 9 #1: count ALL real chats AND ALL channels (and Saved Messages / bots); skip only system 777000 & secret chats.
            if (did == 0 || did == 777000L) return true;
            if (DialogObject.isEncryptedDialog(did)) return true;
            return false;
        }

        void recordMessage(long uid, int mid, boolean out, int date, TLRPC.Message msg) {
            if (date < startTs || date > endTs) return;
            HashSet<Integer> mids = seenByDialog.get(uid);
            if (mids == null) {
                mids = new HashSet<>(64);
                seenByDialog.put(uid, mids);
            }
            if (!mids.add(mid)) return;
            if (uid == selfId) out = true;

            totalMessages++;
            if (out) sentByMe++; else received++;
            incLong(peerCounts, uid);
            if (out) incLong(peerSent, uid);

            cal.setTimeInMillis(date * 1000L);
            final int h = cal.get(Calendar.HOUR_OF_DAY);
            final int m = cal.get(Calendar.MONTH);
            final int dow = cal.get(Calendar.DAY_OF_WEEK); // 1=Sun..7=Sat
            final int wd = (dow == Calendar.SUNDAY) ? 6 : (dow - 2);
            if (h >= 0 && h < 24) byHour[h]++;
            if (m >= 0 && m < 12) byMonth[m]++;
            if (wd >= 0 && wd < 7) byWeekday[wd]++;

            if (h < 6) nightMessages++;
            else if (h < 12) morningMessages++;
            else if (h < 18) afternoonMessages++;
            else eveningMessages++;

            final int dayIndex = (int) ((date - startTs) / 86400L);
            if (dayIndex >= 0 && dayIndex < 4000) {
                dayBits.set(dayIndex);
                final Integer prev = dayCounts.get(dayIndex);
                final int next = prev == null ? 1 : prev + 1;
                dayCounts.put(dayIndex, next);
                if (next > busiestDayCount) {
                    busiestDayCount = next;
                    busiestDayTs = date;
                }
            }

            if (msg != null) {
                if (out && !TextUtils.isEmpty(msg.message)) {
                    final String txt = msg.message.trim();
                    if (!txt.isEmpty()) {
                        charsWritten += txt.length();
                        wordsWritten += countWordsAndCollect(txt, wordCounts);
                        if (txt.indexOf('?') >= 0) questionsCount++;
                        if (txt.indexOf('!') >= 0) exclamationsCount++;
                        if (txt.contains("http://") || txt.contains("https://") || txt.contains("t.me/")) {
                            linksCount++;
                        }
                    }
                    collectEmojis(txt, emojiCounts);
                } else if (msg.media instanceof TLRPC.TL_messageMediaWebPage) {
                    linksCount++;
                }

                if (MessageObject.isVoiceMessage(msg)) {
                    voiceCount++;
                    totalVoiceSec += (long) MessageObject.getDocumentDuration(MessageObject.getDocument(msg));
                } else if (MessageObject.isRoundVideoMessage(msg)) {
                    roundCount++;
                    totalVoiceSec += (long) MessageObject.getDocumentDuration(MessageObject.getDocument(msg));
                } else if (MessageObject.isStickerMessage(msg) || MessageObject.isAnimatedStickerMessage(msg)) {
                    stickersCount++;
                    final TLRPC.Document doc = MessageObject.getDocument(msg);
                    if (doc != null && doc.id != 0) {
                        StickerStat st = stickerCounts.get(doc.id);
                        if (st == null) {
                            String alt = "";
                            if (doc.attributes != null) {
                                for (TLRPC.DocumentAttribute a : doc.attributes) {
                                    if (a instanceof TLRPC.TL_documentAttributeSticker && !TextUtils.isEmpty(a.alt)) {
                                        alt = a.alt;
                                        break;
                                    }
                                }
                            }
                            st = new StickerStat(doc.id, doc, alt, 1);
                            stickerCounts.put(doc.id, st);
                        } else {
                            st.count++;
                        }
                    }
                } else if (MessageObject.isGifMessage(msg)) {
                    gifsCount++;
                } else if (msg.media instanceof TLRPC.TL_messageMediaPhoto) {
                    photosCount++;
                } else if (MessageObject.isVideoMessage(msg)) {
                    videosCount++;
                } else if (msg.media instanceof TLRPC.TL_messageMediaDocument) {
                    filesCount++;
                }
            }
        }

        void collectLocalSqlite() {
            SQLiteCursor cursor = null;
            try {
                cursor = MessagesStorage.getInstance(account).getDatabase().queryFinalized(
                    "SELECT uid, mid, out, date, data FROM messages_v2 WHERE date >= ? AND date <= ? ORDER BY date DESC",
                    startTs, endTs);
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

            // Fetch ALL dialogs (chats, groups, AND channels) from main list (folder 0) and archive (folder 1) — NO page cap!
            final int[] folders = {0, 1};
            for (int folder : folders) {
                int offsetDate = 0;
                int offsetId = 0;
                TLRPC.InputPeer offsetPeer = new TLRPC.TL_inputPeerEmpty();
                int page = 0;
                while (true) {
                    if (cancel.get() || stop.get()) return false;
                    final TLRPC.TL_messages_getDialogs req = new TLRPC.TL_messages_getDialogs();
                    req.limit = 100;
                    req.offset_date = offsetDate;
                    req.offset_id = offsetId;
                    req.offset_peer = offsetPeer;
                    req.exclude_pinned = (page > 0);
                    if (folder != 0) {
                        req.flags |= 2;
                        req.folder_id = folder;
                    }
                    final Object resp = sendSync(cm, req, 20);
                    if (resp instanceof TLRPC.TL_error) {
                        final String err = ((TLRPC.TL_error) resp).text;
                        final int waitSec = parseFloodWaitSeconds(err);
                        if (waitSec > 0) {
                            if (!sleepFloodWait(waitSec, cancel, stop, listener, 0, map.size())) return false;
                            continue;
                        }
                        break;
                    }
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

                    // Paginate strictly using non-pinned dialogs so an old pinned dialog never halts enumeration!
                    int oldestUnpinnedDate = Integer.MAX_VALUE;
                    int oldestUnpinnedId = 0;
                    TLRPC.InputPeer oldestUnpinnedPeer = null;
                    int oldestAnyDate = Integer.MAX_VALUE;
                    int oldestAnyId = 0;
                    TLRPC.InputPeer oldestAnyPeer = null;
                    for (TLRPC.Dialog dlg : res.dialogs) {
                        final long did = DialogObject.getPeerDialogId(dlg.peer);
                        final Integer td = topDates.get(did);
                        final int lastDate = td != null ? td : dlg.last_message_date;
                        if (lastDate > 0) {
                            if (lastDate < oldestAnyDate) {
                                oldestAnyDate = lastDate;
                                oldestAnyId = dlg.top_message;
                                oldestAnyPeer = mc.getInputPeer(did);
                            }
                            if (!dlg.pinned && lastDate < oldestUnpinnedDate) {
                                oldestUnpinnedDate = lastDate;
                                oldestUnpinnedId = dlg.top_message;
                                oldestUnpinnedPeer = mc.getInputPeer(did);
                            }
                        }
                        if (shouldSkipDialog(did)) continue;
                        if (year > 0 && lastDate > 0 && lastDate < startTs) continue;
                        final TLRPC.InputPeer ip = mc.getInputPeer(did);
                        if (ip != null && !(ip instanceof TLRPC.TL_inputPeerEmpty)) {
                            map.put(did, new DialogCandidate(did, ip, lastDate));
                        }
                    }
                    final int nextDate = oldestUnpinnedPeer != null ? oldestUnpinnedDate : oldestAnyDate;
                    final int nextId = oldestUnpinnedPeer != null ? oldestUnpinnedId : oldestAnyId;
                    final TLRPC.InputPeer nextPeer = oldestUnpinnedPeer != null ? oldestUnpinnedPeer : oldestAnyPeer;
                    if (res.dialogs.size() < 100 || nextPeer == null || nextDate == Integer.MAX_VALUE) break;
                    if (year > 0 && oldestUnpinnedPeer != null && oldestUnpinnedDate < startTs) break;
                    if (nextDate == offsetDate && nextId == offsetId) break;
                    offsetDate = nextDate;
                    offsetId = nextId;
                    offsetPeer = nextPeer;
                    page++;
                    if (listener != null) listener.onProgress(0, map.size(), totalMessages, 0);
                    try { Thread.sleep(60); } catch (InterruptedException ie) { return false; }
                }
            }

            // Unlimited scan across ALL discovered dialogs & channels
            final List<DialogCandidate> list = new ArrayList<>(map.values());
            Collections.sort(list, (a, b) -> Integer.compare(b.lastDate, a.lastDate));
            final int totalToScan = list.size();
            this.serverDialogsTotal = totalToScan;
            if (listener != null) listener.onProgress(0, totalToScan, totalMessages, 0);

            final int curYear = Calendar.getInstance().get(Calendar.YEAR);
            for (int i = 0; i < totalToScan; i++) {
                if (cancel.get() || stop.get()) return false;
                final DialogCandidate dc = list.get(i);
                int offsetId = 0;
                int offsetDate = (year > 0 && year < curYear) ? endTs : 0;
                int consecutiveTimeouts = 0;

                while (true) {
                    if (cancel.get() || stop.get()) return false;
                    final TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
                    req.peer = dc.inputPeer;
                    req.offset_id = offsetId;
                    req.offset_date = offsetDate;
                    req.limit = 100;
                    final Object resp = sendSync(cm, req, 22);
                    if (resp == null) {
                        if (++consecutiveTimeouts <= 2) {
                            try { Thread.sleep(1000); } catch (InterruptedException ie) { return false; }
                            continue;
                        }
                        break;
                    }
                    consecutiveTimeouts = 0;
                    if (resp instanceof TLRPC.TL_error) {
                        final String err = ((TLRPC.TL_error) resp).text;
                        final int waitSec = parseFloodWaitSeconds(err);
                        if (waitSec > 0) {
                            // Phase 9 #1: NEVER abort on FLOOD_WAIT > 18s! Sleep with live 1-second countdown & resume cleanly.
                            if (!sleepFloodWait(waitSec, cancel, stop, listener, serverDialogsScanned, totalToScan)) {
                                return false;
                            }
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
                    if (hitBeforeStart || res.messages.size() < 100 || minId == Integer.MAX_VALUE || minId == offsetId) break;
                    offsetId = minId;
                    offsetDate = 0;
                    if (listener != null) listener.onProgress(serverDialogsScanned, totalToScan, totalMessages, 0);
                    try { Thread.sleep(55); } catch (InterruptedException ie) { return false; }
                }
                serverDialogsScanned = i + 1;
                if (listener != null) listener.onProgress(serverDialogsScanned, totalToScan, totalMessages, 0);
            }
            return true;
        }

        private static int parseFloodWaitSeconds(String err) {
            if (err == null) return 0;
            if (err.startsWith("FLOOD_WAIT_")) {
                try { return Math.max(1, Integer.parseInt(err.substring(11))); } catch (Throwable ignore) { return 5; }
            }
            if (err.startsWith("FLOOD_PREMIUM_WAIT_")) {
                try { return Math.max(1, Integer.parseInt(err.substring(19))); } catch (Throwable ignore) { return 5; }
            }
            return 0;
        }

        private boolean sleepFloodWait(int sec, AtomicBoolean cancel, AtomicBoolean stop,
                                       ProgressListener listener, int done, int total) {
            final int totalWait = Math.min(Math.max(1, sec) + 1, 600);
            for (int rem = totalWait; rem > 0; rem--) {
                if (cancel.get() || stop.get()) return false;
                if (listener != null) listener.onProgress(done, total, totalMessages, rem);
                try { Thread.sleep(1000L); } catch (InterruptedException ie) { return false; }
            }
            if (listener != null) listener.onProgress(done, total, totalMessages, 0);
            return !cancel.get() && !stop.get();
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
            d.questionsCount = questionsCount;
            d.exclamationsCount = exclamationsCount;
            d.voiceCount = voiceCount;
            d.roundCount = roundCount;
            d.voiceRoundMinutes = Math.max(0, Math.round(totalVoiceSec / 60f));
            d.stickersCount = stickersCount;
            d.photosCount = photosCount;
            d.videosCount = videosCount;
            d.photosVideosCount = photosCount + videosCount;
            d.gifsCount = gifsCount;
            d.filesCount = filesCount;
            d.linksCount = linksCount;
            d.busiestDayCount = busiestDayCount;
            d.busiestDayTs = busiestDayTs;
            d.nightMessages = nightMessages;
            d.morningMessages = morningMessages;
            d.afternoonMessages = afternoonMessages;
            d.eveningMessages = eveningMessages;
            System.arraycopy(byHour, 0, d.byHour, 0, 24);
            System.arraycopy(byMonth, 0, d.byMonth, 0, 12);
            System.arraycopy(byWeekday, 0, d.byWeekday, 0, 7);

            d.activeDays = dayBits.cardinality();
            int curStreak = 0, bestStreak = 0, prevDay = -2;
            for (int bit = dayBits.nextSetBit(0); bit >= 0; bit = dayBits.nextSetBit(bit + 1)) {
                if (bit == prevDay + 1) curStreak++;
                else curStreak = 1;
                if (curStreak > bestStreak) bestStreak = curStreak;
                prevDay = bit;
            }
            d.longestStreak = bestStreak;
            d.currentStreak = curStreak;

            int bestH = 0;
            for (int h = 0; h < 24; h++) if (byHour[h] > byHour[bestH]) bestH = h;
            d.peakHour = bestH;

            int bestM = 0;
            for (int m = 0; m < 12; m++) if (byMonth[m] > byMonth[bestM]) bestM = m;
            d.peakMonth = bestM;

            int bestW = 0;
            for (int w = 0; w < 7; w++) if (byWeekday[w] > byWeekday[bestW]) bestW = w;
            d.peakWeekday = bestW;

            final MessagesController mc = MessagesController.getInstance(account);
            for (Map.Entry<Long, Integer> e : peerCounts.entrySet()) {
                final long did = e.getKey();
                final int cnt = e.getValue();
                final Integer sc = peerSent.get(did);
                final int sent = sc == null ? 0 : sc;
                if (DialogObject.isUserDialog(did)) {
                    final TLRPC.User u = mc.getUser(did);
                    if (did == selfId) {
                        d.topPeople.add(new PeerStat(did, t("Избранное", "Saved Messages"), cnt, sent));
                    } else if (u != null && !u.bot) {
                        d.topPeople.add(new PeerStat(did, resolveUserDisplayName(u, did), cnt, sent));
                    } else if (u == null) {
                        d.topPeople.add(new PeerStat(did, "ID " + did, cnt, sent));
                    }
                } else if (DialogObject.isChatDialog(did)) {
                    final TLRPC.Chat c = mc.getChat(-did);
                    final String cname = resolveChatDisplayName(c, -did);
                    if (c != null && ChatObject.isChannelAndNotMegaGroup(c)) {
                        d.topChannels.add(new PeerStat(did, cname, cnt, sent));
                    } else {
                        d.topGroups.add(new PeerStat(did, cname, cnt, sent));
                    }
                }
            }
            Collections.sort(d.topPeople, (a, b) -> Integer.compare(b.count, a.count));
            Collections.sort(d.topGroups, (a, b) -> Integer.compare(b.count, a.count));
            Collections.sort(d.topChannels, (a, b) -> Integer.compare(b.count, a.count));
            d.topEmoji.addAll(emojiCounts.entrySet());
            Collections.sort(d.topEmoji, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
            d.topStickers.addAll(stickerCounts.values());
            Collections.sort(d.topStickers, (a, b) -> Integer.compare(b.count, a.count));
            d.topWords.addAll(wordCounts.entrySet());
            Collections.sort(d.topWords, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
            return d;
        }
    }

    private static void incLong(HashMap<Long, Integer> map, long key) {
        final Integer prev = map.get(key);
        map.put(key, prev == null ? 1 : prev + 1);
    }

    private static int countWordsAndCollect(String s, HashMap<String, Integer> wordMap) {
        int count = 0;
        final int n = s.length();
        int start = -1;
        for (int i = 0; i <= n; i++) {
            final boolean isLet = i < n && Character.isLetter(s.charAt(i));
            if (isLet && start < 0) {
                start = i;
            } else if (!isLet && start >= 0) {
                count++;
                final int len = i - start;
                if (len >= 4 && len <= 22 && wordMap.size() < 4000) {
                    final String w = s.substring(start, i).toLowerCase(Locale.ROOT);
                    if (!STOP_WORDS.contains(w)) {
                        final Integer prev = wordMap.get(w);
                        wordMap.put(w, prev == null ? 1 : prev + 1);
                    }
                }
                start = -1;
            }
        }
        return count;
    }

    /** Phase 9 #1: strip Unicode invisible/filler characters so blank-name profiles fall back to @username / phone / ID. */
    private static String stripInvisible(String raw) {
        if (raw == null) return "";
        final StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); ) {
            final int cp = raw.codePointAt(i);
            final int cc = Character.charCount(cp);
            final int type = Character.getType(cp);
            final boolean invisible =
                type == Character.FORMAT
                || type == Character.CONTROL
                || type == Character.UNASSIGNED
                || cp == 0x3164 // Hangul Filler
                || cp == 0x115F || cp == 0x1160 // Hangul Choseong/Jungseong Filler
                || cp == 0xFFA0 // Halfwidth Hangul Filler
                || cp == 0x2800 // Braille Pattern Blank
                || cp == 0x034F // Combining Grapheme Joiner
                || cp == 0xFEFF || cp == 0x00A0;
            if (!invisible) {
                sb.appendCodePoint(cp);
            }
            i += cc;
        }
        return sb.toString().trim();
    }

    private static String resolveUserDisplayName(TLRPC.User u, long uid) {
        if (u == null) return "ID " + uid;
        if (u.deleted) return t("Удалённый аккаунт", "Deleted Account");
        final String raw = UserObject.getUserName(u);
        if (!stripInvisible(raw).isEmpty()) return raw.trim();
        final String pub = UserObject.getPublicUsername(u);
        if (!TextUtils.isEmpty(pub)) return "@" + pub;
        if (!TextUtils.isEmpty(u.phone)) return "+" + u.phone;
        return "ID " + uid;
    }

    private static String resolveChatDisplayName(TLRPC.Chat c, long cid) {
        if (c == null) return "ID " + cid;
        if (!stripInvisible(c.title).isEmpty()) return c.title.trim();
        if (!TextUtils.isEmpty(c.username)) return "@" + c.username;
        return "ID " + cid;
    }

    private static boolean isEmojiStart(int cp) {
        return (cp >= 0x1F300 && cp <= 0x1FAFF)
            || (cp >= 0x2600 && cp <= 0x27BF)
            || (cp >= 0x231A && cp <= 0x23FF)
            || (cp >= 0x2B05 && cp <= 0x2B55)
            || cp == 0x00A9 || cp == 0x00AE || cp == 0x203C || cp == 0x2049
            || cp == 0x2122 || cp == 0x2139 || (cp >= 0x2194 && cp <= 0x21AA)
            || cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299;
    }

    private static boolean isSkinTone(int cp) {
        return cp >= 0x1F3FB && cp <= 0x1F3FF;
    }

    private static boolean isRegionalIndicator(int cp) {
        return cp >= 0x1F1E6 && cp <= 0x1F1FF;
    }

    /** Phase 9 #1: preserve full emoji grapheme clusters (FE0F, skin tones, ZWJ sequences, regional flags, keycaps). */
    private static void collectEmojis(String s, HashMap<String, Integer> map) {
        if (s == null || s.isEmpty()) return;
        final int len = s.length();
        for (int i = 0; i < len; ) {
            final int cp = s.codePointAt(i);
            final int cc = Character.charCount(cp);

            // Regional indicator pair (flags)
            if (isRegionalIndicator(cp) && i + cc < len) {
                final int next = s.codePointAt(i + cc);
                if (isRegionalIndicator(next)) {
                    final int end = i + cc + Character.charCount(next);
                    final String em = s.substring(i, end);
                    final Integer prev = map.get(em);
                    map.put(em, prev == null ? 1 : prev + 1);
                    i = end;
                    continue;
                }
            }

            if (isEmojiStart(cp) && !isSkinTone(cp)) {
                int end = i + cc;
                boolean hasVs = false;
                while (end < len) {
                    final int next = s.codePointAt(end);
                    final int ncc = Character.charCount(next);
                    if (next == 0xFE0F || next == 0xFE0E) {
                        hasVs = true;
                        end += ncc;
                    } else if (isSkinTone(next) || next == 0x20E3) {
                        end += ncc;
                    } else if (next == 0x200D && end + ncc < len) {
                        // ZWJ joiner: attach following codepoint and keep consuming modifiers
                        end += ncc;
                        final int joined = s.codePointAt(end);
                        end += Character.charCount(joined);
                    } else {
                        break;
                    }
                }
                String em = s.substring(i, end);
                // BMP symbols like U+2764 / U+2744 need U+FE0F to match Telegram's color emoji atlas cleanly
                if (!hasVs && end == i + cc && cp <= 0x3299) {
                    em = em + "\uFE0F";
                }
                final Integer prev = map.get(em);
                map.put(em, prev == null ? 1 : prev + 1);
                i = end;
                continue;
            }
            i += cc;
        }
    }
}
