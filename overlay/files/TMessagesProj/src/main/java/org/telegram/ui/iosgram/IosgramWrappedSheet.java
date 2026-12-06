package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Festive New Year «Итоги года» (iOSgram Wrapped) — 8-slide animated Story deck
 * + 1080×1920 HD shareable Bento PNG card, computed 100% locally on device.
 *
 * Covers exact range: Jan 1 00:00:00 of targetYear -> today (for current year) or Dec 31 (past years).
 * Unlocks automatically for everyone on December 25 (Dec 25 – Jan 15), or anytime via debug toggle
 * {@link #setForceShowEnabled(boolean)}.
 */
public class IosgramWrappedSheet extends BottomSheet {

    private static final String KEY_FORCE_SHOW = "wrapped_force_show";
    private static final int SLIDE_COUNT = 8;

    private static final int GOLD = 0xFFFFD97D;
    private static final int GOLD_SOFT = 0xCCFFE8A3;
    private static final int CARD_GLASS = 0x24FFFFFF;
    private static final int CARD_STROKE = 0x3DFFE8A3;

    /** Luxury New Year & Northern Lights slide palettes: {topColor, midColor, bottomColor}. */
    private static final int[][] SLIDE_BG = {
        {0xFF0A1F1C, 0xFF12352E, 0xFF1D2432}, // 0: Midnight Pine & Gold (Intro & Totals)
        {0xFF2B0E1D, 0xFF5A1D32, 0xFF1D1322}, // 1: Velvet Cranberry & Champagne (Top People)
        {0xFF0A2330, 0xFF134857, 0xFF1E3A4A}, // 2: Frost Sapphire & Teal (Top Groups)
        {0xFF0D1433, 0xFF1D2D66, 0xFF143C54}, // 3: Starlight Night (24h Rhythm)
        {0xFF0B2A26, 0xFF18564B, 0xFF1C3552}, // 4: Aurora Borealis (12 Months & Records)
        {0xFF26123B, 0xFF472566, 0xFF202042}, // 5: Spiced Plum & Glow (Voice, Rounds, Media)
        {0xFF2C190C, 0xFF593118, 0xFF1C1826}, // 6: Warm Fireplace Amber (Emoji & Archetype)
        {0xFF091614, 0xFF142A26, 0xFF0F1724}, // 7: Gold-Foil Bento Card & Export
    };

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
            return t("За всю историю переписок", "All-time history");
        }
        final Calendar now = Calendar.getInstance();
        final int curYear = now.get(Calendar.YEAR);
        final Locale loc = IosgramConfig.isRussian() ? new Locale("ru") : Locale.US;
        if (year == curYear) {
            final SimpleDateFormat df = new SimpleDateFormat(IosgramConfig.isRussian() ? "d MMMM yyyy" : "MMM d, yyyy", loc);
            return (IosgramConfig.isRussian() ? "1 января — " : "Jan 1 – ") + df.format(now.getTime());
        }
        return IosgramConfig.isRussian()
            ? ("1 января — 31 декабря " + year)
            : ("Jan 1 – Dec 31, " + year);
    }

    public static final class WrappedData {
        public int year;
        public String rangeText;
        public int totalMessages;
        public int sentByMe;
        public int received;
        public long wordsWritten;
        public long charsWritten;
        public int activeDays;
        public int totalDialogs;
        public int longestStreak;
        public int busiestDayCount;
        public int busiestDayTs;
        public int voiceCount;
        public int roundCount;
        public int voiceRoundMinutes;
        public int photosVideosCount;
        public int stickersCount;
        public int nightMessages;   // 00:00..05:59
        public int morningMessages; // 06:00..11:59
        public int[] byHour = new int[24];
        public int[] byMonth = new int[12];
        public int peakHour = 21;
        public int peakMonth = 0;
        public ArrayList<PeerStat> topPeople = new ArrayList<>();
        public ArrayList<PeerStat> topGroups = new ArrayList<>();
        public ArrayList<Map.Entry<String, Integer>> topEmoji = new ArrayList<>();
    }

    public static final class PeerStat {
        public final long dialogId;
        public final String title;
        public int count;

        PeerStat(long dialogId, String title, int count) {
            this.dialogId = dialogId;
            this.title = title;
            this.count = count;
        }
    }

    private final int account;
    private int targetYear;
    private WrappedData data;
    private int currentSlide = 0;

    private final FrameLayout stageRoot;
    private final LinearLayout progressRow;
    private final FrameLayout slideHost;
    private final TextView badgeView;
    private final TextView pageCounterView;

    // Zero-allocation ambient snow & golden bokeh particles for the New Year stage
    private static final int FLAKE_COUNT = 24;
    private static final int BOKEH_COUNT = 10;
    private final float[] fx = new float[FLAKE_COUNT];
    private final float[] fy = new float[FLAKE_COUNT];
    private final float[] fSpd = new float[FLAKE_COUNT];
    private final float[] fSize = new float[FLAKE_COUNT];
    private final float[] fPhase = new float[FLAKE_COUNT];
    private final float[] bx = new float[BOKEH_COUNT];
    private final float[] by = new float[BOKEH_COUNT];
    private final float[] bRad = new float[BOKEH_COUNT];
    private final float[] bPhase = new float[BOKEH_COUNT];
    private boolean particlesReady;
    private long lastDrawMs;
    private int cachedBgSlide = -1;
    private int cachedBgW = -1;
    private int cachedBgH = -1;
    private LinearGradient cachedBgShader;

    public IosgramWrappedSheet(Context context, int account) {
        super(context, false);
        this.account = account;
        final Calendar cal = Calendar.getInstance();
        final int year = cal.get(Calendar.YEAR);
        this.targetYear = (cal.get(Calendar.MONTH) == Calendar.JANUARY && cal.get(Calendar.DAY_OF_MONTH) <= 15)
            ? year - 1 : year;
        setApplyTopPadding(false);
        setApplyBottomPadding(false);
        fixNavigationBar(0xFF0A1F1C);

        stageRoot = new FrameLayout(context) {
            final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            final Paint fxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            final Path fxPath = new Path();
            final RectF r = new RectF();
            float downX, downY;

            @Override
            protected void dispatchDraw(Canvas canvas) {
                final int w = getWidth();
                final int h = getHeight();
                if (w > 0 && h > 0) {
                    if (!particlesReady) initStageParticles(w, h);
                    if (cachedBgShader == null || cachedBgSlide != currentSlide || cachedBgW != w || cachedBgH != h) {
                        final int[] cols = SLIDE_BG[Math.max(0, Math.min(SLIDE_BG.length - 1, currentSlide))];
                        cachedBgShader = new LinearGradient(0, 0, w * 0.45f, h, cols, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP);
                        cachedBgSlide = currentSlide;
                        cachedBgW = w;
                        cachedBgH = h;
                    }
                    r.set(0, 0, w, h);
                    bgPaint.setShader(cachedBgShader);
                    canvas.drawRoundRect(r, dp(26), dp(26), bgPaint);
                    bgPaint.setShader(null);

                    // Subtle gold foil outer top rim
                    fxPaint.setStyle(Paint.Style.STROKE);
                    fxPaint.setStrokeWidth(dp(1f));
                    fxPaint.setColor(0x38FFD97D);
                    r.inset(dp(0.75f), dp(0.75f));
                    canvas.drawRoundRect(r, dp(25.5f), dp(25.5f), fxPaint);

                    // Ambient New Year bokeh, twinkling stars & falling geometric snowflakes
                    drawStageAmbience(canvas, w, h, fxPaint, fxPath);
                    if (isAttachedToWindow() && getWindowVisibility() == VISIBLE && ApplicationLoader.isScreenOn) {
                        postInvalidateDelayed(55);
                    }
                }
                super.dispatchDraw(canvas);
            }

            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    downX = ev.getX();
                    downY = ev.getY();
                }
                return super.onInterceptTouchEvent(ev);
            }

            @Override
            public boolean onTouchEvent(MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                    final float dx = ev.getX() - downX;
                    final float dy = ev.getY() - downY;
                    if (Math.abs(dx) > dp(40) && Math.abs(dx) > Math.abs(dy)) {
                        stepSlide(dx < 0 ? 1 : -1);
                        return true;
                    } else if (Math.abs(dx) < dp(14) && Math.abs(dy) < dp(14) && ev.getY() > dp(74) && ev.getY() < getHeight() - dp(86)) {
                        stepSlide(ev.getX() < getWidth() * 0.34f ? -1 : 1);
                        return true;
                    }
                }
                return true;
            }
        };
        stageRoot.setMinimumHeight(dp(610));

        // Top Story progress bars + year switcher + close button
        final LinearLayout topChrome = new LinearLayout(context);
        topChrome.setOrientation(LinearLayout.VERTICAL);
        topChrome.setPadding(dp(14), dp(14), dp(14), dp(4));

        progressRow = new LinearLayout(context);
        progressRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < SLIDE_COUNT; i++) {
            final View seg = new View(context);
            final GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(2));
            g.setColor(0x44FFFFFF);
            seg.setBackground(g);
            progressRow.addView(seg, LayoutHelper.createLinear(0, 3, 1f, i == 0 ? 0 : 3, 0, 0, 0));
        }
        topChrome.addView(progressRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        final LinearLayout headerLine = new LinearLayout(context);
        headerLine.setOrientation(LinearLayout.HORIZONTAL);
        headerLine.setGravity(Gravity.CENTER_VERTICAL);

        badgeView = new TextView(context);
        badgeView.setTypeface(IosFonts.bold());
        badgeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        badgeView.setTextColor(GOLD);
        badgeView.setPadding(dp(11), dp(5), dp(11), dp(5));
        final GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(13));
        badgeBg.setColor(0x28FFFFFF);
        badgeBg.setStroke(dp(0.8f), 0x55FFD97D);
        badgeView.setBackground(badgeBg);
        updateYearBadge();
        badgeView.setOnClickListener(v -> {
            final int curY = Calendar.getInstance().get(Calendar.YEAR);
            if (targetYear == curY) targetYear = curY - 1;
            else if (targetYear == curY - 1) targetYear = 0;
            else targetYear = curY;
            updateYearBadge();
            showLoadingSlide();
            loadWrappedAsync();
        });
        headerLine.addView(badgeView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        pageCounterView = new TextView(context);
        pageCounterView.setTypeface(IosFonts.medium());
        pageCounterView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        pageCounterView.setTextColor(0xAAFFFFFF);
        pageCounterView.setGravity(Gravity.CENTER);
        headerLine.addView(pageCounterView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        final TextView closeBtn = new TextView(context);
        closeBtn.setText("✕");
        closeBtn.setTypeface(IosFonts.bold());
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        closeBtn.setTextColor(Color.WHITE);
        closeBtn.setGravity(Gravity.CENTER);
        final GradientDrawable closeBg = new GradientDrawable();
        closeBg.setShape(GradientDrawable.OVAL);
        closeBg.setColor(0x30FFFFFF);
        closeBtn.setBackground(closeBg);
        closeBtn.setOnClickListener(v -> dismiss());
        headerLine.addView(closeBtn, LayoutHelper.createLinear(30, 30));

        topChrome.addView(headerLine, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        slideHost = new FrameLayout(context);
        stageRoot.addView(slideHost, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 0, 62, 0, 52));
        stageRoot.addView(topChrome, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));

        // Bottom subtle prev/next nav bar
        final LinearLayout bottomNav = new LinearLayout(context);
        bottomNav.setOrientation(LinearLayout.HORIZONTAL);
        bottomNav.setGravity(Gravity.CENTER_VERTICAL);
        bottomNav.setPadding(dp(16), dp(4), dp(16), dp(12));

        final TextView prevBtn = makeNavChip(context, "‹ " + t("Назад", "Back"));
        prevBtn.setOnClickListener(v -> stepSlide(-1));
        final TextView hintTv = new TextView(context);
        hintTv.setTypeface(IosFonts.regular());
        hintTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        hintTv.setTextColor(0x88FFFFFF);
        hintTv.setGravity(Gravity.CENTER);
        hintTv.setText(t("Свайп или тап", "Swipe or tap"));
        final TextView nextBtn = makeNavChip(context, t("Далее", "Next") + " ›");
        nextBtn.setOnClickListener(v -> stepSlide(1));

        bottomNav.addView(prevBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 32));
        bottomNav.addView(hintTv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        bottomNav.addView(nextBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 32));
        stageRoot.addView(bottomNav, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));

        final FrameLayout wrapper = new FrameLayout(context);
        wrapper.setPadding(dp(8), dp(8), dp(8), dp(10));
        wrapper.addView(stageRoot, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 610));
        setCustomView(wrapper);

        showLoadingSlide();
        loadWrappedAsync();
    }

    private TextView makeNavChip(Context ctx, String label) {
        final TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTypeface(IosFonts.semibold());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        tv.setTextColor(0xEEFFFFFF);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(12), 0, dp(12), 0);
        final GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        g.setColor(0x22FFFFFF);
        tv.setBackground(g);
        return tv;
    }

    private void initStageParticles(int w, int h) {
        final Random rnd = new Random(2026L);
        for (int i = 0; i < FLAKE_COUNT; i++) {
            fx[i] = rnd.nextFloat() * w;
            fy[i] = rnd.nextFloat() * h;
            fSpd[i] = dp(12f + rnd.nextFloat() * 18f);
            fSize[i] = dp(2.0f + rnd.nextFloat() * 3.8f);
            fPhase[i] = rnd.nextFloat() * 6.283f;
        }
        for (int i = 0; i < BOKEH_COUNT; i++) {
            bx[i] = rnd.nextFloat() * w;
            by[i] = rnd.nextFloat() * h;
            bRad[i] = dp(18f + rnd.nextFloat() * 36f);
            bPhase[i] = rnd.nextFloat() * 6.283f;
        }
        particlesReady = true;
    }

    private void drawStageAmbience(Canvas canvas, int w, int h, Paint p, Path path) {
        final long now = SystemClock.uptimeMillis();
        final float dt = lastDrawMs == 0 ? 0.016f : Math.min(0.06f, (now - lastDrawMs) / 1000f);
        lastDrawMs = now;
        final float tSec = now * 0.001f;

        p.setStyle(Paint.Style.FILL);
        // Warm golden bokeh glow orbs
        for (int i = 0; i < BOKEH_COUNT; i++) {
            final float pulse = 0.45f + 0.55f * (float) Math.sin(tSec * 0.65f + bPhase[i]);
            final int col = (i % 3 == 0) ? 0x00FFD97D : (i % 3 == 1 ? 0x00FFFFFF : 0x007FE5D0);
            p.setColor(col | ((int) (14 * pulse) << 24));
            final float ox = bx[i] + (float) Math.sin(tSec * 0.25f + bPhase[i]) * dp(8);
            final float oy = by[i] + (float) Math.cos(tSec * 0.2f + bPhase[i]) * dp(6);
            canvas.drawCircle(ox, oy, bRad[i], p);
        }

        // Top subtle festive twinkling fairy-light dots across the sheet header edge
        final int lights = 11;
        final int[] bulbRgb = {0xFFD97D, 0xFF6B8A, 0x6EE7B7, 0x93C5FD, 0xFFF3C4};
        for (int i = 0; i < lights; i++) {
            final float u = (i + 0.5f) / lights;
            final float lx = w * u;
            final float ly = dp(4) + (float) Math.abs(Math.sin(u * Math.PI * 3f)) * dp(5);
            final float tw = 0.45f + 0.55f * (float) Math.sin(tSec * 2.1f + i * 1.2f);
            final int rgb = bulbRgb[i % bulbRgb.length];
            p.setColor(rgb | ((int) (34 * tw) << 24));
            canvas.drawCircle(lx, ly, dp(5.5f), p);
            p.setColor(rgb | ((int) (150 * tw) << 24));
            canvas.drawCircle(lx, ly, dp(1.6f), p);
        }

        // Falling snowflakes & 4-point sparkles
        for (int i = 0; i < FLAKE_COUNT; i++) {
            fy[i] += fSpd[i] * dt;
            fx[i] += (float) Math.sin(tSec * 0.9f + fPhase[i]) * dp(7f) * dt;
            if (fy[i] > h + dp(10)) {
                fy[i] = -dp(10);
                fx[i] = ((i * 73.1f + tSec * 31f) % Math.max(1, w));
            }
            final int a = (i % 4 == 0) ? 105 : 68;
            if (i % 4 == 0) {
                // Crisp 6-arm micro snowflake
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(0.8f));
                p.setColor(0x00FFFFFF | (a << 24));
                final float r = fSize[i] * 1.4f;
                canvas.save();
                canvas.translate(fx[i], fy[i]);
                canvas.rotate((tSec * 22f + i * 29f) % 360f);
                for (int arm = 0; arm < 3; arm++) {
                    canvas.drawLine(0, -r, 0, r, p);
                    canvas.rotate(60f);
                }
                canvas.restore();
                p.setStyle(Paint.Style.FILL);
            } else if (i % 5 == 0) {
                // Golden 4-point sparkle
                final float tw = 0.5f + 0.5f * (float) Math.sin(tSec * 2.8f + fPhase[i]);
                p.setColor(0x00FFD97D | ((int) (150 * tw) << 24));
                final float r = fSize[i] * (0.9f + 0.45f * tw);
                final float m = r * 0.25f;
                path.reset();
                path.moveTo(fx[i], fy[i] - r);
                path.quadTo(fx[i] + m, fy[i] - m, fx[i] + r, fy[i]);
                path.quadTo(fx[i] + m, fy[i] + m, fx[i], fy[i] + r);
                path.quadTo(fx[i] - m, fy[i] + m, fx[i] - r, fy[i]);
                path.quadTo(fx[i] - m, fy[i] - m, fx[i], fy[i] - r);
                path.close();
                canvas.drawPath(path, p);
            } else {
                p.setColor(0x00FFFFFF | (a << 24));
                canvas.drawCircle(fx[i], fy[i], fSize[i] * 0.55f, p);
            }
        }
    }

    private void updateYearBadge() {
        badgeView.setText("❄ " + (targetYear > 0
            ? (t("Итоги ", "Wrapped ") + targetYear + " ▾")
            : t("За всё время ▾", "All Time ▾")));
    }

    private void stepSlide(int delta) {
        if (data == null) return;
        final int next = Math.max(0, Math.min(SLIDE_COUNT - 1, currentSlide + delta));
        if (next == currentSlide) return;
        try { stageRoot.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); } catch (Throwable ignore) {}
        currentSlide = next;
        renderCurrentSlide(delta > 0);
    }

    private void showLoadingSlide() {
        slideHost.removeAllViews();
        pageCounterView.setText("");
        final LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);

        final TextView em = new TextView(getContext());
        em.setText("🎄");
        em.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 44);
        em.setGravity(Gravity.CENTER);
        box.addView(em);

        final TextView tv = new TextView(getContext());
        tv.setTypeface(IosFonts.semibold());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        tv.setTextColor(Color.WHITE);
        tv.setGravity(Gravity.CENTER);
        tv.setText(t("Собираем новогодние итоги…", "Wrapping your New Year story…"));
        box.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 6));

        final TextView sub = new TextView(getContext());
        sub.setTypeface(IosFonts.regular());
        sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        sub.setTextColor(GOLD_SOFT);
        sub.setGravity(Gravity.CENTER);
        sub.setText(dateRangeLabel(targetYear));
        box.addView(sub);

        slideHost.addView(box, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER, 24, 0, 24, 0));
    }

    private void loadWrappedAsync() {
        final int reqYear = targetYear;
        MessagesStorage.getInstance(account).getStorageQueue().postRunnable(() -> {
            final WrappedData wd = computeWrapped(account, reqYear);
            AndroidUtilities.runOnUIThread(() -> {
                if (!isShowing()) return;
                data = wd;
                currentSlide = 0;
                renderCurrentSlide(true);
            });
        });
    }

    private void renderCurrentSlide(boolean forward) {
        for (int i = 0; i < progressRow.getChildCount(); i++) {
            final GradientDrawable g = (GradientDrawable) progressRow.getChildAt(i).getBackground();
            g.setColor(i < currentSlide ? 0xCCFFD97D : (i == currentSlide ? Color.WHITE : 0x3AFFFFFF));
        }
        pageCounterView.setText((currentSlide + 1) + " / " + SLIDE_COUNT);
        cachedBgSlide = -1;
        stageRoot.invalidate();
        slideHost.removeAllViews();
        if (data == null) return;

        final Context ctx = getContext();
        final ScrollView sv = new ScrollView(ctx);
        sv.setVerticalScrollBarEnabled(false);
        sv.setFillViewport(true);

        final LinearLayout page = new LinearLayout(ctx);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(20), dp(12), dp(20), dp(14));

        switch (currentSlide) {
            case 0: buildSlideIntroTotals(ctx, page); break;
            case 1: buildSlidePeers(ctx, page, true); break;
            case 2: buildSlidePeers(ctx, page, false); break;
            case 3: buildSlideRhythm24h(ctx, page); break;
            case 4: buildSlideMonthsAndRecords(ctx, page); break;
            case 5: buildSlideMediaVoice(ctx, page); break;
            case 6: buildSlideEmojiArchetype(ctx, page); break;
            default: buildSlideSummaryBento(ctx, page); break;
        }

        sv.addView(page, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        slideHost.addView(sv, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        page.setAlpha(0f);
        page.setTranslationX(dp(forward ? 18 : -18));
        page.animate().alpha(1f).translationX(0f).setDuration(260).setInterpolator(new DecelerateInterpolator(2.2f)).start();

        // Stagger subtle rise-in on direct child blocks
        for (int i = 0; i < page.getChildCount(); i++) {
            final View child = page.getChildAt(i);
            child.setAlpha(0f);
            child.setTranslationY(dp(12));
            child.animate().alpha(1f).translationY(0f)
                .setStartDelay(Math.min(i * 42L, 260L))
                .setDuration(300)
                .setInterpolator(new DecelerateInterpolator(2f))
                .start();
        }
    }

    // -------------------------------------------------------------------------
    // SLIDE 0: New Year Intro & Totals
    // -------------------------------------------------------------------------
    private void buildSlideIntroTotals(Context ctx, LinearLayout page) {
        addGoldRibbon(ctx, page, "✨ " + data.rangeText);

        final TextView title = new TextView(ctx);
        title.setTypeface(IosFonts.bold());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 25);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        title.setText(targetYear > 0
            ? t("С наступающим!\nТвой " + targetYear + " в Telegram", "Season's Greetings!\nYour " + targetYear + " in Telegram")
            : t("Твоя история\nв Telegram", "Your All-Time\nTelegram Story"));
        page.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 14, 0, 6));

        final TextView bigNum = new TextView(ctx);
        bigNum.setTypeface(IosFonts.bold());
        bigNum.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 52);
        bigNum.setTextColor(GOLD);
        bigNum.setGravity(Gravity.CENTER);
        bigNum.setSingleLine(true);
        bigNum.setText("0");
        page.addView(bigNum, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 14, 0, 0));
        animateCountUp(bigNum, data.totalMessages, "", 850);

        addSub(ctx, page, t("сообщений в локальной истории", "messages across your chats"));

        // Sent vs Received proportion bar
        final int tot = Math.max(1, data.totalMessages);
        final int sentPct = Math.round(data.sentByMe * 100f / tot);
        final LinearLayout splitCard = glassCard(ctx, 14);
        final TextView splitHdr = new TextView(ctx);
        splitHdr.setTypeface(IosFonts.semibold());
        splitHdr.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        splitHdr.setTextColor(0xEEFFFFFF);
        splitHdr.setText(t("Отправлено ", "Sent ") + fmt(data.sentByMe) + " (" + sentPct + "%)  ·  " + t("Получено ", "Received ") + fmt(data.received));
        splitHdr.setGravity(Gravity.CENTER);
        splitCard.addView(splitHdr, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        splitCard.addView(new MiniSplitBar(ctx, data.sentByMe, data.received, GOLD, 0xFF6EE7B7),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 10));
        page.addView(splitCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 18, 0, 10));

        // 2×2 festive KPI grid
        final int bookPages = Math.max(1, (int) Math.round(data.wordsWritten / 280.0));
        final LinearLayout row1 = twoColRow(ctx,
            glassStatPill(ctx, fmt(data.activeDays), t("активных дней", "active days"), "📅"),
            glassStatPill(ctx, fmt(data.longestStreak) + t(" дн.", " d"), t("рекордная серия", "longest streak"), "🔥"));
        page.addView(row1, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        final LinearLayout row2 = twoColRow(ctx,
            glassStatPill(ctx, fmt(data.wordsWritten), t("написано слов", "words written"), "✍️"),
            glassStatPill(ctx, "≈ " + fmt(bookPages) + t(" стр.", " pp"), t("как целая книга", "book pages worth"), "📖"));
        page.addView(row2, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    // -------------------------------------------------------------------------
    // SLIDE 1 & 2: Top People / Top Groups
    // -------------------------------------------------------------------------
    private void buildSlidePeers(Context ctx, LinearLayout page, boolean people) {
        addGoldRibbon(ctx, page, people ? t("💛 БЛИЗКИЙ КРУГ", "💛 INNER CIRCLE") : t("🎄 СООБЩЕСТВА ГОДА", "🎄 TOP COMMUNITIES"));
        addSlideHeading(ctx, page, people
            ? t("Главные собеседники", "Your Top People")
            : t("Любимые группы и чаты", "Top Groups & Channels"));
        addSub(ctx, page, people
            ? t("С кем ты общался чаще всего в этом году", "Who lit up your chats the most")
            : t("Где кипели главные обсуждения", "Where the conversation happened"));

        final ArrayList<PeerStat> list = people ? data.topPeople : data.topGroups;
        if (list.isEmpty()) {
            addEmptyNote(ctx, page, t("Пока мало локальных сообщений за этот период.", "Not enough cached messages for this period yet."));
            return;
        }
        final int max = Math.max(1, list.get(0).count);
        final int limit = Math.min(5, list.size());
        final String[] medals = {"🥇", "🥈", "🥉", "4", "5"};
        final int[] barColors = {0xFFFFD97D, 0xFFE5E7EB, 0xFFF4A261, 0xFF93C5FD, 0xFFA7F3D0};

        final LinearLayout card = glassCard(ctx, 14);
        for (int i = 0; i < limit; i++) {
            final PeerStat ps = list.get(i);
            final int pct = Math.max(1, Math.round(ps.count * 100f / Math.max(1, data.totalMessages)));
            final LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, i == 0 ? 0 : dp(10), 0, 0);

            final LinearLayout topLine = new LinearLayout(ctx);
            topLine.setOrientation(LinearLayout.HORIZONTAL);
            topLine.setGravity(Gravity.CENTER_VERTICAL);

            final TextView rank = new TextView(ctx);
            rank.setText(medals[i]);
            rank.setTypeface(IosFonts.bold());
            rank.setTextSize(TypedValue.COMPLEX_UNIT_DIP, i < 3 ? 17 : 13.5f);
            rank.setTextColor(GOLD);
            rank.setGravity(Gravity.CENTER);
            topLine.addView(rank, LayoutHelper.createLinear(28, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));

            final TextView name = new TextView(ctx);
            name.setTypeface(i == 0 ? IosFonts.bold() : IosFonts.semibold());
            name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, i == 0 ? 16 : 14.5f);
            name.setTextColor(Color.WHITE);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setText(Emoji.replaceEmoji(ps.title, name.getPaint().getFontMetricsInt(), false));
            topLine.addView(name, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

            final TextView cnt = new TextView(ctx);
            cnt.setTypeface(IosFonts.semibold());
            cnt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            cnt.setTextColor(i == 0 ? GOLD : 0xDDFFFFFF);
            cnt.setText(fmt(ps.count) + " · " + pct + "%");
            topLine.addView(cnt, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 8, 0, 0, 0));

            row.addView(topLine, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 5));
            row.addView(new MiniProgressBar(ctx, ps.count / (float) max, barColors[i]),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, i == 0 ? 9 : 7, 34, 0, 0, 0));
            card.addView(row);
        }
        page.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 18, 0, 10));

        if (list.size() > 0) {
            final PeerStat top1 = list.get(0);
            addFooterQuote(ctx, page, people
                ? t("Главный человек года — ", "Your #1 person — ") + top1.title + " (" + fmt(top1.count) + " " + t("сообщ.", "msgs") + ")"
                : t("Всего активных диалогов: ", "Active dialogs tracked: ") + fmt(data.totalDialogs));
        }
    }

    // -------------------------------------------------------------------------
    // SLIDE 3: 24-Hour Rhythm of the Day
    // -------------------------------------------------------------------------
    private void buildSlideRhythm24h(Context ctx, LinearLayout page) {
        addGoldRibbon(ctx, page, t("🌙 РИТМ СУТОК", "🌙 DAILY RHYTHM"));
        final String chrono;
        final String chronoEmoji;
        if (data.peakHour >= 0 && data.peakHour <= 4) {
            chrono = t("Ночной философ", "Midnight Owl");
            chronoEmoji = "🦉";
        } else if (data.peakHour >= 5 && data.peakHour <= 11) {
            chrono = t("Ранний жаворонок", "Early Bird");
            chronoEmoji = "🌅";
        } else if (data.peakHour >= 12 && data.peakHour <= 17) {
            chrono = t("Дневной мотор", "Daytime Spark");
            chronoEmoji = "☀️";
        } else {
            chrono = t("Вечерний собеседник", "Evening Storyteller");
            chronoEmoji = "✨";
        }
        addSlideHeading(ctx, page, chronoEmoji + " " + chrono);
        addSub(ctx, page, String.format(Locale.US,
            t("Твой пик активности — около %02d:00 (%s сообщ.)", "Peak hour is around %02d:00 (%s msgs)"),
            data.peakHour, fmt(data.byHour[data.peakHour])));

        final LinearLayout chartCard = glassCard(ctx, 14);
        final String[] labels = new String[24];
        final boolean[] show = new boolean[24];
        for (int h = 0; h < 24; h++) {
            labels[h] = String.format(Locale.US, "%02d", h);
            show[h] = (h % 4 == 0 || h == 23);
        }
        chartCard.addView(new LightBarChart(ctx, data.byHour, labels, show, GOLD),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 168));
        page.addView(chartCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 18, 0, 12));

        final int tot = Math.max(1, data.totalMessages);
        final int nightPct = Math.round(data.nightMessages * 100f / tot);
        final int mornPct = Math.round(data.morningMessages * 100f / tot);
        page.addView(twoColRow(ctx,
            glassStatPill(ctx, nightPct + "%", t("после полуночи (00–06)", "after midnight (00–06)"), "🌌"),
            glassStatPill(ctx, mornPct + "%", t("утром (06–12)", "in the morning (06–12)"), "☕")),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    // -------------------------------------------------------------------------
    // SLIDE 4: 12 Months & Records
    // -------------------------------------------------------------------------
    private void buildSlideMonthsAndRecords(Context ctx, LinearLayout page) {
        addGoldRibbon(ctx, page, t("❄️ СЕЗОНЫ И РЕКОРДЫ", "❄️ SEASONS & RECORDS"));
        final String[] monthsFullRu = {"Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"};
        final String[] monthsFullEn = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
        final String[] monthsShortRu = {"Я", "Ф", "М", "А", "М", "И", "И", "А", "С", "О", "Н", "Д"};
        final String[] monthsShortEn = {"J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"};
        final String peakMonthName = (IosgramConfig.isRussian() ? monthsFullRu : monthsFullEn)[data.peakMonth];

        addSlideHeading(ctx, page, peakMonthName);
        addSub(ctx, page, t("Самый живой месяц — ", "Your busiest month — ") + fmt(data.byMonth[data.peakMonth]) + " " + t("сообщений", "messages"));

        final LinearLayout chartCard = glassCard(ctx, 14);
        chartCard.addView(new LightBarChart(ctx, data.byMonth, IosgramConfig.isRussian() ? monthsShortRu : monthsShortEn, null, 0xFF6EE7B7),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 166));
        page.addView(chartCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 18, 0, 12));

        String busiestDateStr = "—";
        if (data.busiestDayTs > 0) {
            final Locale loc = IosgramConfig.isRussian() ? new Locale("ru") : Locale.US;
            busiestDateStr = new SimpleDateFormat(IosgramConfig.isRussian() ? "d MMM" : "MMM d", loc)
                .format(new Date(data.busiestDayTs * 1000L));
        }
        final int avgPerDay = data.activeDays > 0 ? Math.round(data.totalMessages / (float) data.activeDays) : 0;
        page.addView(twoColRow(ctx,
            glassStatPill(ctx, fmt(data.busiestDayCount) + " (" + busiestDateStr + ")", t("самый громкий день", "record single day"), "🏆"),
            glassStatPill(ctx, fmt(avgPerDay) + t("/день", "/day"), t("в среднем в активный день", "avg per active day"), "⚡")),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    // -------------------------------------------------------------------------
    // SLIDE 5: Voice, Rounds & Media
    // -------------------------------------------------------------------------
    private void buildSlideMediaVoice(Context ctx, LinearLayout page) {
        addGoldRibbon(ctx, page, t("🎙 ГОЛОС И МЕДИА", "🎙 VOICE & MEDIA"));
        addSlideHeading(ctx, page, t("Не только текстом", "Beyond Just Text"));
        final float episodes = data.voiceRoundMinutes / 42f;
        addSub(ctx, page, data.voiceRoundMinutes >= 10
            ? String.format(Locale.US, t("%s мин аудио и кружков — как %.1f серий сериала", "%s min of voice & rounds — like %.1f TV episodes"), fmt(data.voiceRoundMinutes), episodes)
            : t("Вот чем были наполнены твои переписки", "What filled your chats all year"));

        page.addView(twoColRow(ctx,
            glassStatPill(ctx, fmt(data.voiceCount), t("голосовых", "voice messages"), "🎤"),
            glassStatPill(ctx, fmt(data.roundCount), t("видеокружков", "video circles"), "🎥")),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 20, 0, 10));

        page.addView(twoColRow(ctx,
            glassStatPill(ctx, fmt(data.photosVideosCount), t("фото и видео", "photos & videos"), "📸"),
            glassStatPill(ctx, fmt(data.stickersCount), t("стикеров", "stickers"), "✨")),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        final int avgLen = data.sentByMe > 0 ? Math.max(1, (int) Math.round(data.charsWritten / (double) data.sentByMe)) : 0;
        page.addView(twoColRow(ctx,
            glassStatPill(ctx, fmt(data.voiceRoundMinutes) + t(" мин", " min"), t("голоса суммарно", "total voice time"), "⏱"),
            glassStatPill(ctx, avgLen + t(" симв.", " chars"), t("средняя длина сообщ.", "avg message length"), "💬")),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    // -------------------------------------------------------------------------
    // SLIDE 6: Top Emoji & Year Archetype
    // -------------------------------------------------------------------------
    private void buildSlideEmojiArchetype(Context ctx, LinearLayout page) {
        final String[] arch = resolveArchetype(data);
        addGoldRibbon(ctx, page, t("🎁 ТВОЙ АРХЕТИП ГОДА", "🎁 YOUR YEAR ARCHETYPE"));

        final LinearLayout heroCard = glassCard(ctx, 18);
        heroCard.setGravity(Gravity.CENTER_HORIZONTAL);
        final TextView icon = new TextView(ctx);
        icon.setText(arch[0]);
        icon.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 48);
        icon.setGravity(Gravity.CENTER);
        icon.setScaleX(0.6f);
        icon.setScaleY(0.6f);
        icon.animate().scaleX(1f).scaleY(1f).setDuration(480).setInterpolator(new OvershootInterpolator(1.6f)).start();
        heroCard.addView(icon);

        final TextView aTitle = new TextView(ctx);
        aTitle.setTypeface(IosFonts.bold());
        aTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
        aTitle.setTextColor(GOLD);
        aTitle.setGravity(Gravity.CENTER);
        aTitle.setText(arch[1]);
        heroCard.addView(aTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 4));

        final TextView aDesc = new TextView(ctx);
        aDesc.setTypeface(IosFonts.regular());
        aDesc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        aDesc.setTextColor(0xDDFFFFFF);
        aDesc.setGravity(Gravity.CENTER);
        aDesc.setText(arch[2]);
        heroCard.addView(aDesc);
        page.addView(heroCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 16));

        final TextView emHdr = new TextView(ctx);
        emHdr.setTypeface(IosFonts.semibold());
        emHdr.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        emHdr.setTextColor(GOLD_SOFT);
        emHdr.setGravity(Gravity.CENTER);
        emHdr.setText(t("Любимые эмодзи", "Top Emojis"));
        page.addView(emHdr, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        if (data.topEmoji.isEmpty()) {
            addEmptyNote(ctx, page, t("Сдержанный стиль — почти без эмодзи!", "Minimalist style — almost no emojis!"));
            return;
        }
        final int lim = Math.min(8, data.topEmoji.size());
        for (int row = 0; row < lim; row += 4) {
            final LinearLayout line = new LinearLayout(ctx);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 4 && row + col < lim; col++) {
                final Map.Entry<String, Integer> e = data.topEmoji.get(row + col);
                final LinearLayout pill = glassCard(ctx, 8);
                pill.setGravity(Gravity.CENTER);
                final TextView eTv = new TextView(ctx);
                eTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 26);
                eTv.setGravity(Gravity.CENTER);
                eTv.setText(Emoji.replaceEmoji(e.getKey(), eTv.getPaint().getFontMetricsInt(), false));
                pill.addView(eTv);
                final TextView cTv = new TextView(ctx);
                cTv.setTypeface(IosFonts.semibold());
                cTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
                cTv.setTextColor(GOLD_SOFT);
                cTv.setText("×" + fmt(e.getValue()));
                pill.addView(cTv);
                line.addView(pill, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, col == 0 ? 0 : 6, 0, 0, 0));
            }
            page.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, row == 0 ? 0 : 6, 0, 0));
        }
    }

    // -------------------------------------------------------------------------
    // SLIDE 7: Festive Bento Summary Card + Share / Save HD PNG
    // -------------------------------------------------------------------------
    private void buildSlideSummaryBento(Context ctx, LinearLayout page) {
        final String[] arch = resolveArchetype(data);
        final LinearLayout bento = new LinearLayout(ctx);
        bento.setOrientation(LinearLayout.VERTICAL);
        bento.setPadding(dp(18), dp(18), dp(18), dp(16));
        final GradientDrawable bg = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF0E2923, 0xFF1A3A33, 0xFF141E2E}
        );
        bg.setCornerRadius(dp(22));
        bg.setStroke(dp(1.4f), 0x88FFD97D);
        bento.setBackground(bg);

        final TextView brand = new TextView(ctx);
        brand.setTypeface(IosFonts.bold());
        brand.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        brand.setTextColor(GOLD);
        brand.setText("❄  iOSgram WRAPPED · " + (targetYear > 0 ? targetYear : "ALL TIME"));
        bento.addView(brand);

        final TextView period = new TextView(ctx);
        period.setTypeface(IosFonts.regular());
        period.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        period.setTextColor(0xAAFFFFFF);
        period.setText(data.rangeText);
        bento.addView(period, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 12));

        final TextView big = new TextView(ctx);
        big.setTypeface(IosFonts.bold());
        big.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 36);
        big.setTextColor(Color.WHITE);
        big.setText(fmt(data.totalMessages));
        bento.addView(big);

        final TextView bigLbl = new TextView(ctx);
        bigLbl.setTypeface(IosFonts.medium());
        bigLbl.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        bigLbl.setTextColor(GOLD_SOFT);
        bigLbl.setText(t("сообщений · ", "messages · ") + arch[0] + " " + arch[1]);
        bento.addView(bigLbl, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        final String topPerson = data.topPeople.isEmpty() ? "—" : data.topPeople.get(0).title;
        final String topEmojiStr = data.topEmoji.isEmpty() ? "✨" : data.topEmoji.get(0).getKey();
        bento.addView(twoColRow(ctx,
            bentoMiniTile(ctx, topPerson, t("человек года", "#1 person")),
            bentoMiniTile(ctx, String.format(Locale.US, "%02d:00", data.peakHour), t("пиковый час", "peak hour"))),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        bento.addView(twoColRow(ctx,
            bentoMiniTile(ctx, fmt(data.activeDays) + t(" дн.", " d") + " / 🔥" + data.longestStreak, t("дни / серия", "days / streak")),
            bentoMiniTile(ctx, fmt(data.voiceRoundMinutes) + t(" мин · ", " m · ") + topEmojiStr, t("голос · эмодзи", "voice · emoji"))),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        page.addView(bento, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 18));

        final TextView shareBtn = makeActionPill(ctx, "✨ " + t("Поделиться открыткой", "Share Holiday Card"), true);
        shareBtn.setOnClickListener(v -> exportSummaryPng(true));
        page.addView(shareBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 0, 0, 10));

        final TextView saveBtn = makeActionPill(ctx, t("Сохранить PNG в галерею", "Save PNG to Gallery"), false);
        saveBtn.setOnClickListener(v -> exportSummaryPng(false));
        page.addView(saveBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 46));
    }

    private View bentoMiniTile(Context ctx, String value, String label) {
        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(11), dp(9), dp(11), dp(9));
        final GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(13));
        g.setColor(0x1EFFFFFF);
        box.setBackground(g);
        final TextView v = new TextView(ctx);
        v.setTypeface(IosFonts.bold());
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        v.setTextColor(Color.WHITE);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setText(Emoji.replaceEmoji(value, v.getPaint().getFontMetricsInt(), false));
        box.addView(v);
        final TextView l = new TextView(ctx);
        l.setTypeface(IosFonts.regular());
        l.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        l.setTextColor(0xB8FFFFFF);
        l.setSingleLine(true);
        l.setText(label);
        box.addView(l);
        return box;
    }

    /** Renders a crisp 1080×1920 festive Stories PNG card with vector snow & gold foil frame. */
    private void exportSummaryPng(boolean share) {
        if (data == null) return;
        Bitmap bmp = null;
        try {
            final int W = 1080, H = 1920;
            bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(bmp);
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            // Luxury emerald-midnight vertical gradient
            p.setShader(new LinearGradient(0, 0, W * 0.4f, H,
                new int[]{0xFF071A16, 0xFF12362D, 0xFF101C2C},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, W, H, p);
            p.setShader(null);

            // Ambient golden bokeh & vector snowflakes
            final Random rnd = new Random(20260101L);
            for (int i = 0; i < 18; i++) {
                p.setColor((i % 2 == 0 ? 0x16FFD97D : 0x10FFFFFF));
                c.drawCircle(rnd.nextFloat() * W, rnd.nextFloat() * H, 40f + rnd.nextFloat() * 110f, p);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.4f);
            p.setColor(0x38FFFFFF);
            for (int i = 0; i < 28; i++) {
                final float sx = rnd.nextFloat() * W;
                final float sy = rnd.nextFloat() * H;
                final float sr = 8f + rnd.nextFloat() * 18f;
                c.save();
                c.translate(sx, sy);
                for (int arm = 0; arm < 3; arm++) {
                    c.drawLine(0, -sr, 0, sr, p);
                    c.rotate(60f);
                }
                c.restore();
            }

            // Gold foil inner border
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(4f);
            p.setColor(0x88FFD97D);
            c.drawRoundRect(new RectF(54, 54, W - 54, H - 54), 56, 56, p);
            p.setStyle(Paint.Style.FILL);

            // Title & period
            p.setTypeface(IosFonts.bold());
            p.setColor(GOLD);
            p.setTextSize(38f);
            c.drawText("❄  iOSgram WRAPPED · " + (targetYear > 0 ? targetYear : "ALL TIME"), 110, 190, p);

            p.setTypeface(IosFonts.regular());
            p.setColor(0xCCFFFFFF);
            p.setTextSize(32f);
            c.drawText(data.rangeText, 110, 245, p);

            // Hero total count
            p.setTypeface(IosFonts.bold());
            p.setColor(Color.WHITE);
            p.setTextSize(156f);
            c.drawText(fmt(data.totalMessages), 110, 480, p);
            p.setColor(GOLD_SOFT);
            p.setTextSize(42f);
            c.drawText(t("сообщений за год", "messages this year"), 110, 545, p);

            // Archetype pill
            final String[] arch = resolveArchetype(data);
            p.setColor(0x24FFFFFF);
            c.drawRoundRect(new RectF(108, 620, W - 108, 760), 34, 34, p);
            p.setColor(GOLD);
            p.setTypeface(IosFonts.bold());
            p.setTextSize(46f);
            c.drawText(arch[0] + "  " + arch[1], 150, 706, p);

            // Bento stat boxes
            final String topP = data.topPeople.isEmpty() ? "—" : data.topPeople.get(0).title;
            final String topG = data.topGroups.isEmpty() ? "—" : data.topGroups.get(0).title;
            drawExportTile(c, p, 108, 820, 520, 1050, fmt(data.sentByMe), t("отправлено", "sent"));
            drawExportTile(c, p, 560, 820, W - 108, 1050, fmt(data.wordsWritten), t("написано слов", "words written"));
            drawExportTile(c, p, 108, 1090, 520, 1320, fmt(data.activeDays) + t(" дн.", " d"), t("активных дней", "active days"));
            drawExportTile(c, p, 560, 1090, W - 108, 1320, fmt(data.longestStreak) + t(" дн.", " d"), t("рекордная серия", "longest streak"));
            drawExportTile(c, p, 108, 1360, W - 108, 1550, topP, t("🥇 Главный собеседник", "🥇 Top person"));
            drawExportTile(c, p, 108, 1590, W - 108, 1740, topG, t("🎄 Топ чат / канал", "🎄 Top group / channel"));

            p.setTypeface(IosFonts.medium());
            p.setColor(0x99FFE8A3);
            p.setTextSize(28f);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(t("С Новым годом!  ·  Посчитано локально в iOSgram", "Happy New Year!  ·  Computed locally in iOSgram"), W / 2f, H - 104, p);

            final File dir = new File(getContext().getCacheDir(), "wrapped");
            if (!dir.exists()) dir.mkdirs();
            final File f = new File(dir, "iosgram-wrapped-" + (targetYear > 0 ? targetYear : "all") + ".png");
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
                    getContext().startActivity(Intent.createChooser(intent, t("Поделиться итогами года", "Share Wrapped")));
                }
            } else {
                MediaController.saveFile(f.getAbsolutePath(), getContext(), 0, null, "image/png", null);
                android.widget.Toast.makeText(getContext(), t("Открытка сохранена в галерею", "Holiday card saved to gallery"), android.widget.Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (bmp != null) bmp.recycle();
        }
    }

    private static void drawExportTile(Canvas c, Paint p, float l, float tY, float r, float b, String val, String lbl) {
        p.setColor(0x20FFFFFF);
        c.drawRoundRect(new RectF(l, tY, r, b), 32, 32, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setColor(0x30FFD97D);
        c.drawRoundRect(new RectF(l, tY, r, b), 32, 32, p);
        p.setStyle(Paint.Style.FILL);

        p.setTypeface(IosFonts.bold());
        p.setColor(Color.WHITE);
        p.setTextSize(50f);
        String clipped = val;
        final float maxW = (r - l) - 72f;
        while (clipped.length() > 3 && p.measureText(clipped) > maxW) {
            clipped = clipped.substring(0, clipped.length() - 2) + "…";
        }
        c.drawText(clipped, l + 36, (tY + b) * 0.5f - 2, p);

        p.setTypeface(IosFonts.regular());
        p.setColor(0xBBFFFFFF);
        p.setTextSize(30f);
        c.drawText(lbl, l + 36, (tY + b) * 0.5f + 48, p);
    }

    // -------------------------------------------------------------------------
    // UI Helpers & Compact White-on-Glass Mini Charts
    // -------------------------------------------------------------------------

    private static String[] resolveArchetype(WrappedData d) {
        final int tot = Math.max(1, d.totalMessages);
        if (d.voiceCount + d.roundCount > Math.max(40, tot * 0.08)) {
            return new String[]{"🎙", t("Голосовой подкастер", "Voice Podcaster"),
                t("Твой голос звучал в чатах чаще, чем у большинства.", "Your friends probably know your voice notes by heart.")};
        }
        if (d.nightMessages > tot * 0.28) {
            return new String[]{"🦉", t("Ночной философ", "Midnight Philosopher"),
                t("Самые честные разговоры начинались после полуночи.", "Your deepest conversations kicked off after midnight.")};
        }
        if (d.stickersCount > Math.max(80, tot * 0.10)) {
            return new String[]{"🎭", t("Мастер стикеров", "Sticker Maestro"),
                t("Зачем писать абзац, когда есть идеальный стикер?", "Why write a paragraph when the perfect sticker exists?")};
        }
        if (d.longestStreak >= 60) {
            return new String[]{"🔥", t("Хранитель ритма", "Streak Legend"),
                t("На связи почти без выходных — удивительное постоянство!", "Showing up day after day with unstoppable consistency!")};
        }
        if (d.topGroups.size() >= 3 && !d.topPeople.isEmpty() && d.topGroups.get(0).count > d.topPeople.get(0).count) {
            return new String[]{"🎄", t("Душа компании", "Life of the Chat"),
                t("Больше всего энергии ты дарил общим чатам и компаниям.", "You brought the festive spark to group conversations.")};
        }
        if (d.sentByMe > 0 && d.charsWritten / (double) d.sentByMe < 18) {
            return new String[]{"⚡", t("Мастер лаконичности", "Quick-Fire Texter"),
                t("Коротко, ёмко и всегда по делу.", "Snappy, witty, and straight to the point.")};
        }
        return new String[]{"✨", t("Хранитель историй", "Storyteller"),
            t("Тёплые, насыщенные переписки и живой интерес к близким.", "Warm, thoughtful conversations all year long.")};
    }

    private void animateCountUp(TextView tv, int target, String suffix, long durationMs) {
        if (target <= 0) {
            tv.setText("0" + suffix);
            return;
        }
        final ValueAnimator anim = ValueAnimator.ofInt(0, target);
        anim.setDuration(durationMs);
        anim.setInterpolator(new DecelerateInterpolator(2.4f));
        anim.addUpdateListener(a -> tv.setText(fmt((Integer) a.getAnimatedValue()) + suffix));
        anim.start();
    }

    private LinearLayout glassCard(Context ctx, int padDp) {
        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp));
        final GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(18));
        g.setColor(CARD_GLASS);
        g.setStroke(dp(0.8f), CARD_STROKE);
        box.setBackground(g);
        return box;
    }

    private View glassStatPill(Context ctx, String value, String caption, String iconEmoji) {
        final LinearLayout box = glassCard(ctx, 12);
        final TextView v = new TextView(ctx);
        v.setTypeface(IosFonts.bold());
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18.5f);
        v.setTextColor(Color.WHITE);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setText(iconEmoji + " " + value);
        box.addView(v);

        final TextView c = new TextView(ctx);
        c.setTypeface(IosFonts.regular());
        c.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        c.setTextColor(0xC8FFFFFF);
        c.setSingleLine(true);
        c.setEllipsize(TextUtils.TruncateAt.END);
        c.setText(caption);
        box.addView(c, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        return box;
    }

    private LinearLayout twoColRow(Context ctx, View left, View right) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(left, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 4, 0));
        row.addView(right, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 4, 0, 0, 0));
        return row;
    }

    private void addGoldRibbon(Context ctx, LinearLayout page, String text) {
        final TextView tv = new TextView(ctx);
        tv.setTypeface(IosFonts.bold());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        tv.setTextColor(GOLD);
        tv.setPadding(dp(12), dp(4), dp(12), dp(4));
        final GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(12));
        g.setColor(0x22FFD97D);
        g.setStroke(dp(0.75f), 0x55FFD97D);
        tv.setBackground(g);
        tv.setText(text);
        page.addView(tv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
    }

    private void addSlideHeading(Context ctx, LinearLayout page, String text) {
        final TextView tv = new TextView(ctx);
        tv.setTypeface(IosFonts.bold());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 25);
        tv.setTextColor(Color.WHITE);
        tv.setGravity(Gravity.CENTER);
        tv.setText(text);
        page.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 4));
    }

    private void addSub(Context ctx, LinearLayout page, String text) {
        final TextView tv = new TextView(ctx);
        tv.setTypeface(IosFonts.regular());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        tv.setTextColor(0xD8FFFFFF);
        tv.setGravity(Gravity.CENTER);
        tv.setText(text);
        page.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void addEmptyNote(Context ctx, LinearLayout page, String text) {
        final LinearLayout card = glassCard(ctx, 22);
        final TextView tv = new TextView(ctx);
        tv.setTypeface(IosFonts.medium());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        tv.setTextColor(0xCCFFFFFF);
        tv.setGravity(Gravity.CENTER);
        tv.setText(text);
        card.addView(tv);
        page.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 28, 0, 0));
    }

    private void addFooterQuote(Context ctx, LinearLayout page, String text) {
        final TextView tv = new TextView(ctx);
        tv.setTypeface(IosFonts.medium());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        tv.setTextColor(GOLD_SOFT);
        tv.setGravity(Gravity.CENTER);
        tv.setText(text);
        page.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));
    }

    private TextView makeActionPill(Context ctx, String label, boolean goldSolid) {
        final TextView tv = new TextView(ctx);
        tv.setGravity(Gravity.CENTER);
        tv.setTypeface(IosFonts.bold());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        final GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        if (goldSolid) {
            g.setColors(new int[]{0xFFFFE599, 0xFFFFCA58});
            g.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        } else {
            g.setColor(0x2CFFFFFF);
            g.setStroke(dp(0.9f), 0x55FFFFFF);
        }
        tv.setBackground(g);
        tv.setTextColor(goldSolid ? 0xFF14201C : Color.WHITE);
        tv.setText(label);
        return tv;
    }

    private static final class MiniSplitBar extends View {
        private final int a, b, colA, colB;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float prog = 0f;

        MiniSplitBar(Context ctx, int a, int b, int colA, int colB) {
            super(ctx);
            this.a = Math.max(0, a);
            this.b = Math.max(0, b);
            this.colA = colA;
            this.colB = colB;
            final ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(680);
            va.setInterpolator(new DecelerateInterpolator(2.2f));
            va.addUpdateListener(an -> { prog = (Float) an.getAnimatedValue(); invalidate(); });
            va.start();
        }

        @Override
        protected void onDraw(Canvas c) {
            final float w = getWidth(), h = getHeight();
            final float r = h * 0.5f;
            p.setColor(0x28FFFFFF);
            c.drawRoundRect(0, 0, w, h, r, r, p);
            final float tot = Math.max(1f, a + b);
            final float splitW = w * (a / tot) * prog;
            p.setColor(colB);
            c.drawRoundRect(0, 0, w * prog, h, r, r, p);
            if (splitW > dp(2)) {
                p.setColor(colA);
                c.drawRoundRect(0, 0, splitW, h, r, r, p);
            }
        }
    }

    private static final class MiniProgressBar extends View {
        private final float ratio;
        private final int color;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float prog = 0f;

        MiniProgressBar(Context ctx, float ratio, int color) {
            super(ctx);
            this.ratio = Math.max(0.04f, Math.min(1f, ratio));
            this.color = color;
            final ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(650);
            va.setStartDelay(90);
            va.setInterpolator(new DecelerateInterpolator(2.4f));
            va.addUpdateListener(an -> { prog = (Float) an.getAnimatedValue(); invalidate(); });
            va.start();
        }

        @Override
        protected void onDraw(Canvas c) {
            final float w = getWidth(), h = getHeight(), r = h * 0.5f;
            p.setColor(0x24FFFFFF);
            c.drawRoundRect(0, 0, w, h, r, r, p);
            p.setColor(color);
            c.drawRoundRect(0, 0, Math.max(h, w * ratio * prog), h, r, r, p);
        }
    }

    /** Crisp translucent white/gold bar chart tailored for the dark festive Wrapped canvas. */
    private static final class LightBarChart extends View {
        private final int[] vals;
        private final String[] labels;
        private final boolean[] show;
        private final int peakColor;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint lblP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float prog = 0f;

        LightBarChart(Context ctx, int[] vals, String[] labels, boolean[] show, int peakColor) {
            super(ctx);
            this.vals = vals;
            this.labels = labels;
            this.show = show;
            this.peakColor = peakColor;
            lblP.setTypeface(IosFonts.medium());
            lblP.setTextSize(dp(10.5f));
            lblP.setTextAlign(Paint.Align.CENTER);
            final ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(720);
            va.setStartDelay(100);
            va.setInterpolator(new DecelerateInterpolator(2.6f));
            va.addUpdateListener(an -> { prog = (Float) an.getAnimatedValue(); invalidate(); });
            va.start();
        }

        @Override
        protected void onDraw(Canvas c) {
            final int n = vals.length;
            int max = 1, peakIdx = 0;
            for (int i = 0; i < n; i++) {
                if (vals[i] > max) { max = vals[i]; peakIdx = i; }
            }
            final float padL = dp(6), padR = dp(6), top = dp(18), bottom = getHeight() - dp(22);
            final float chartH = bottom - top;
            final float slot = (getWidth() - padL - padR) / n;
            final float barW = Math.max(dp(4), slot * (n > 14 ? 0.62f : 0.56f));

            // 2 subtle horizontal guidelines
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(0.75f));
            p.setColor(0x22FFFFFF);
            c.drawLine(padL, bottom, getWidth() - padR, bottom, p);
            c.drawLine(padL, top + chartH * 0.5f, getWidth() - padR, top + chartH * 0.5f, p);

            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < n; i++) {
                final float cx = padL + slot * (i + 0.5f);
                final float bh = vals[i] > 0 ? Math.max(dp(3), chartH * (vals[i] / (float) max) * prog) : 0f;
                if (bh > 0) {
                    final boolean isPeak = (i == peakIdx);
                    if (isPeak) {
                        p.setColor((peakColor & 0x00FFFFFF) | 0x44000000);
                        c.drawRoundRect(cx - barW * 0.8f, bottom - bh - dp(2), cx + barW * 0.8f, bottom, barW, barW, p);
                        p.setColor(peakColor);
                    } else {
                        p.setColor(0x88FFFFFF);
                    }
                    c.drawRoundRect(cx - barW * 0.5f, bottom - bh, cx + barW * 0.5f, bottom, dp(3.5f), dp(3.5f), p);
                    if (isPeak && prog > 0.7f) {
                        lblP.setColor(peakColor);
                        c.drawText(fmt(vals[i]), cx, bottom - bh - dp(5), lblP);
                    }
                }
                if (show == null || show[i]) {
                    lblP.setColor(i == peakIdx ? peakColor : 0x99FFFFFF);
                    c.drawText(labels[i], cx, getHeight() - dp(5), lblP);
                }
            }
        }
    }

    private static String fmt(long n) {
        return String.format(Locale.US, "%,d", n).replace(',', ' ');
    }

    // -------------------------------------------------------------------------
    // Local SQLite computation (API 23 safe — no Map.getOrDefault!)
    // Exact bounds: Jan 1 00:00:00 of `year` -> `now` (for current year)
    // -------------------------------------------------------------------------

    private static WrappedData computeWrapped(int account, int year) {
        final WrappedData d = new WrappedData();
        d.year = year;
        d.rangeText = dateRangeLabel(year);
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        int startTs = 0;
        int endTs = (int) (System.currentTimeMillis() / 1000L) + 60;
        if (year > 0) {
            final Calendar now = Calendar.getInstance();
            final Calendar cal = Calendar.getInstance();
            cal.set(year, Calendar.JANUARY, 1, 0, 0, 0);
            cal.set(Calendar.MILLISECOND, 0);
            startTs = (int) (cal.getTimeInMillis() / 1000L);
            if (year < now.get(Calendar.YEAR)) {
                cal.set(year + 1, Calendar.JANUARY, 1, 0, 0, 0);
                endTs = (int) (cal.getTimeInMillis() / 1000L);
            }
        }

        final HashMap<Long, Integer> peerCounts = new HashMap<>();
        final HashMap<Integer, Integer> dayCounts = new HashMap<>();
        final HashMap<String, Integer> emojiCounts = new HashMap<>();
        final BitSet dayBits = new BitSet();
        final Calendar cal = Calendar.getInstance();
        int totalVoiceSec = 0;

        SQLiteCursor cursor = null;
        try {
            cursor = MessagesStorage.getInstance(account).getDatabase().queryFinalized(
                "SELECT uid, out, date, data FROM messages_v2 WHERE date >= ? AND date <= ? ORDER BY date DESC LIMIT 120000",
                startTs, endTs
            );
            while (cursor.next()) {
                final long uid = cursor.longValue(0);
                final boolean out = cursor.intValue(1) == 1;
                final int date = cursor.intValue(2);
                if (uid == selfId || uid == 777000L) continue;

                d.totalMessages++;
                if (out) d.sentByMe++;
                else d.received++;
                incLongMap(peerCounts, uid);

                cal.setTimeInMillis((long) date * 1000L);
                final int hour = cal.get(Calendar.HOUR_OF_DAY);
                d.byHour[hour]++;
                if (hour < 6) d.nightMessages++;
                else if (hour < 12) d.morningMessages++;
                d.byMonth[cal.get(Calendar.MONTH)]++;

                final int dayKey = date / 86400;
                if (dayKey > 0) {
                    dayBits.set(dayKey);
                    final Integer prevD = dayCounts.get(dayKey);
                    final int nextD = prevD == null ? 1 : prevD + 1;
                    dayCounts.put(dayKey, nextD);
                    if (nextD > d.busiestDayCount) {
                        d.busiestDayCount = nextD;
                        d.busiestDayTs = date;
                    }
                }

                final NativeByteBuffer buf = cursor.byteBufferValue(3);
                if (buf != null) {
                    try {
                        final TLRPC.Message msg = TLRPC.Message.TLdeserialize(buf, buf.readInt32(false), false);
                        if (msg != null) {
                            if (out && !TextUtils.isEmpty(msg.message)) {
                                final String txt = msg.message.trim();
                                if (!txt.isEmpty()) {
                                    d.charsWritten += txt.length();
                                    d.wordsWritten += countWordsFast(txt);
                                }
                                collectEmojis(txt, emojiCounts);
                            }
                            if (MessageObject.isVoiceMessage(msg)) {
                                d.voiceCount++;
                                totalVoiceSec += (int) MessageObject.getDocumentDuration(MessageObject.getDocument(msg));
                            } else if (MessageObject.isRoundVideoMessage(msg)) {
                                d.roundCount++;
                                totalVoiceSec += (int) MessageObject.getDocumentDuration(MessageObject.getDocument(msg));
                            } else if (MessageObject.isStickerMessage(msg) || MessageObject.isAnimatedStickerMessage(msg)) {
                                d.stickersCount++;
                            } else if (msg.media instanceof TLRPC.TL_messageMediaPhoto || MessageObject.isVideoMessage(msg)) {
                                d.photosVideosCount++;
                            }
                        }
                    } catch (Throwable ignore) {
                    } finally {
                        buf.reuse();
                    }
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (cursor != null) cursor.dispose();
        }

        d.totalDialogs = peerCounts.size();
        d.voiceRoundMinutes = Math.max(0, Math.round(totalVoiceSec / 60f));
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
        for (int h = 0; h < 24; h++) if (d.byHour[h] > d.byHour[bestH]) bestH = h;
        d.peakHour = bestH;

        int bestM = 0;
        for (int m = 0; m < 12; m++) if (d.byMonth[m] > d.byMonth[bestM]) bestM = m;
        d.peakMonth = bestM;

        for (Map.Entry<Long, Integer> e : peerCounts.entrySet()) {
            final long did = e.getKey();
            final int cnt = e.getValue();
            if (DialogObject.isUserDialog(did)) {
                final TLRPC.User u = MessagesController.getInstance(account).getUser(did);
                if (u != null && !u.bot) {
                    d.topPeople.add(new PeerStat(did, UserObject.getUserName(u), cnt));
                }
            } else if (DialogObject.isChatDialog(did)) {
                final TLRPC.Chat c = MessagesController.getInstance(account).getChat(-did);
                if (c != null && !TextUtils.isEmpty(c.title)) {
                    d.topGroups.add(new PeerStat(did, c.title, cnt));
                }
            }
        }
        Collections.sort(d.topPeople, (a, b) -> Integer.compare(b.count, a.count));
        Collections.sort(d.topGroups, (a, b) -> Integer.compare(b.count, a.count));

        d.topEmoji.addAll(emojiCounts.entrySet());
        Collections.sort(d.topEmoji, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
        return d;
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

    private static void incLongMap(HashMap<Long, Integer> map, long key) {
        final Integer prev = map.get(key);
        map.put(key, prev == null ? 1 : prev + 1);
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
