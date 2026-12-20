package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.Theme;

import java.util.Calendar;
import java.util.Random;

/**
 * Cohesive, battery-friendly (vsync-smooth on average/high, ~30 fps on low-end, zero per-frame allocations,
 * cached snowflake sprites, gated on {@link LiteMode#FLAG_CHAT_BACKGROUND}) vector holiday compositions
 * for both navigation headers ({@code headerOnly = true}, tucked behind pills along top edge/corners)
 * and chat backgrounds ({@code headerOnly = false}, rendered strictly BEHIND message bubbles).
 *
 * Keeps animating smoothly through chat scrolling (matching upstream Telegram {@code SnowflakesEffect}).
 *
 * Calendar schedule (plus manual preview override in «Функции iOSgram»):
 * - Dec 20 – Jan 10 : New Year (glowing top garland + shaped 6-pointed crystalline snowflakes)
 * - Feb 13 – Feb 15 : Valentine's Day (corner shimmer + floating translucent hearts)
 * - Mar 6 – Mar 9   : March 8 / International Women's Day (mimosa & tulip corners + spring blossoms)
 * - Apr 25 – May 10 : Spring / Sakura (sakura branches in header corners + 3D-tumbling petals)
 * - Jun 1 – Jun 3   : Summer / Fireflies (warm pulsing fireflies)
 * - Aug 31 – Sep 7 & Oct 1 – Oct 10 : Sep 1 / Autumn (corner leaf clusters + maple & birch leaves)
 * - Oct 26 – Nov 2  : Halloween (corner cobwebs + interactive hanging spider + ghosts, bats, glowing pumpkins)
 */
public class IosgramHolidayView extends View {

    public static final int EFFECT_AUTO = 0;
    public static final int EFFECT_NONE = -1;
    public static final int EFFECT_SNOW = 1;
    public static final int EFFECT_HEARTS = 2;
    public static final int EFFECT_HALLOWEEN_SPIDER = 3;
    public static final int EFFECT_PETALS = 4;
    public static final int EFFECT_AUTUMN = 5;
    public static final int EFFECT_MARCH_8 = 6;
    public static final int EFFECT_FIREFLIES = 7;

    public static final int[] ALL_PREVIEW_MODES = {
        EFFECT_AUTO,
        EFFECT_SNOW,
        EFFECT_HALLOWEEN_SPIDER,
        EFFECT_PETALS,
        EFFECT_AUTUMN,
        EFFECT_MARCH_8,
        EFFECT_HEARTS,
        EFFECT_FIREFLIES
    };

    private static final String KEY_PREVIEW_MODE = "holiday_preview_mode";
    private static final String KEY_PLACEMENT = "holiday_placement";
    public static final int PLACEMENT_BOTH = 0;
    public static final int PLACEMENT_HEADER = 1;
    public static final int PLACEMENT_CHAT = 2;
    public static final int[] ALL_PLACEMENTS = { PLACEMENT_BOTH, PLACEMENT_HEADER, PLACEMENT_CHAT };
    private static final long EFFECT_CACHE_TTL_MS = 15_000L;
    private static volatile int cachedEffect = Integer.MIN_VALUE;
    private static volatile long cachedEffectAtMs;

    private static final int[] GARLAND_COLORS = {
        0xFFFFD166, // warm gold
        0xFFFF4D6D, // ruby
        0xFF34D399, // emerald
        0xFF60A5FA, // ice blue
        0xFFFFF3C4, // champagne pearl
        0xFFFF9F1C  // amber
    };

    private static final int[] AUTUMN_COLORS = {
        0xFFE07A22, // burnt orange
        0xFFD6453A, // crimson maple
        0xFFE8B027, // honey gold
        0xFFA83E2B, // russet
        0xFFC96420  // amber leaf
    };

    private static final int[] MARCH8_COLORS = {
        0xFFFF8FAB, // blush rose
        0xFFCDB4DB, // pastel lilac
        0xFFFFC8A2, // warm peach
        0xFFFFD95A, // mimosa gold
        0xFFFFB3C6  // soft pink
    };

    public static int previewMode() {
        return IosgramConfig.prefs().getInt(KEY_PREVIEW_MODE, EFFECT_AUTO);
    }

    public static void setPreviewMode(int mode) {
        IosgramConfig.prefs().edit().putInt(KEY_PREVIEW_MODE, mode).apply();
        invalidateEffectCache();
    }

    /** Placement when a holiday effect is forced manually: both (default), header only, or chat dialog only. */
    public static int placement() {
        final int v = IosgramConfig.prefs().getInt(KEY_PLACEMENT, PLACEMENT_BOTH);
        return (v == PLACEMENT_HEADER || v == PLACEMENT_CHAT) ? v : PLACEMENT_BOTH;
    }

    public static void setPlacement(int placement) {
        final int clamped = (placement == PLACEMENT_HEADER || placement == PLACEMENT_CHAT) ? placement : PLACEMENT_BOTH;
        IosgramConfig.prefs().edit().putInt(KEY_PLACEMENT, clamped).apply();
    }

    public static String placementName(int placement) {
        switch (placement) {
            case PLACEMENT_HEADER:
                return t("Только в шапке списка чатов", "Chat List Header Only");
            case PLACEMENT_CHAT:
                return t("Только в диалоге (фон чата)", "Chat Dialog Only");
            case PLACEMENT_BOTH:
            default:
                return t("И в шапке, и в чате", "Header & Chat");
        }
    }

    public static boolean isAllowedIn(boolean headerOnly) {
        if (previewMode() == EFFECT_AUTO) {
            return true;
        }
        final int p = placement();
        if (p == PLACEMENT_HEADER) return headerOnly;
        if (p == PLACEMENT_CHAT) return !headerOnly;
        return true;
    }

    public static void invalidateEffectCache() {
        cachedEffectAtMs = 0L;
        cachedEffect = Integer.MIN_VALUE;
    }

    public static String previewModeName(int mode) {
        switch (mode) {
            case EFFECT_SNOW: return t("Новый год (гирлянда и снежинки)", "New Year (Garland & Snowflakes)");
            case EFFECT_HALLOWEEN_SPIDER: return t("Хэллоуин (паутина, тыквы, паучок)", "Halloween (Cobwebs, Pumpkins, Spider)");
            case EFFECT_PETALS: return t("Весна (сакура и лепестки)", "Spring (Sakura & Petals)");
            case EFFECT_AUTUMN: return t("1 сентября / Осень (листопад)", "Sep 1 / Autumn (Falling Leaves)");
            case EFFECT_MARCH_8: return t("8 Марта (цветы и мимоза)", "March 8 (Flowers & Mimosa)");
            case EFFECT_HEARTS: return t("14 февраля (сердечки)", "Feb 14 (Hearts)");
            case EFFECT_FIREFLIES: return t("Лето (светлячки)", "Summer (Fireflies)");
            case EFFECT_AUTO:
            default:
                return t("По календарю", "By Calendar");
        }
    }

    public static int resolveActiveEffect() {
        if (!IosgramConfig.holidayEffectsEnabled()) {
            return EFFECT_NONE;
        }
        final long now = SystemClock.elapsedRealtime();
        final int prev = cachedEffect;
        if (prev != Integer.MIN_VALUE && now - cachedEffectAtMs < EFFECT_CACHE_TTL_MS) {
            return prev;
        }
        final int resolved = computeActiveEffect();
        cachedEffect = resolved;
        cachedEffectAtMs = now;
        return resolved;
    }

    private static int computeActiveEffect() {
        try {
            final PowerManager pm = (PowerManager) ApplicationLoader.applicationContext.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                if (pm.isPowerSaveMode()) {
                    return EFFECT_NONE;
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q
                        && pm.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_MODERATE) {
                    return EFFECT_NONE;
                }
            }
        } catch (Throwable ignore) {
        }
        final int preview = previewMode();
        if (preview != EFFECT_AUTO) {
            return preview;
        }
        final Calendar cal = Calendar.getInstance();
        final int m = cal.get(Calendar.MONTH); // 0-based
        final int d = cal.get(Calendar.DAY_OF_MONTH);

        // Dec 20 .. Jan 10: New Year / Christmas winter season
        if ((m == Calendar.DECEMBER && d >= 20) || (m == Calendar.JANUARY && d <= 10)) {
            return EFFECT_SNOW;
        }
        // Feb 13 .. Feb 15: Valentine's Day
        if (m == Calendar.FEBRUARY && d >= 13 && d <= 15) {
            return EFFECT_HEARTS;
        }
        // Mar 6 .. Mar 9: International Women's Day (8 Marta)
        if (m == Calendar.MARCH && d >= 6 && d <= 9) {
            return EFFECT_MARCH_8;
        }
        // Apr 25 .. May 10: Spring Sakura
        if ((m == Calendar.APRIL && d >= 25) || (m == Calendar.MAY && d <= 10)) {
            return EFFECT_PETALS;
        }
        // Jun 1 .. Jun 3 or Jul 7: Summer fireflies
        if ((m == Calendar.JUNE && d <= 3) || (m == Calendar.JULY && d == 7)) {
            return EFFECT_FIREFLIES;
        }
        // Aug 31 .. Sep 7 (Sep 1 Knowledge Day) & Oct 1 .. Oct 10 (Golden Autumn)
        if ((m == Calendar.AUGUST && d >= 31) || (m == Calendar.SEPTEMBER && d <= 7)
                || (m == Calendar.OCTOBER && d <= 10)) {
            return EFFECT_AUTUMN;
        }
        // Oct 26 .. Nov 2: Halloween
        if ((m == Calendar.OCTOBER && d >= 26) || (m == Calendar.NOVEMBER && d <= 2)) {
            return EFFECT_HALLOWEEN_SPIDER;
        }
        return EFFECT_NONE;
    }

    private final boolean headerOnly;
    private final int maxParticles;
    private int headerStatusBarPx;
    private int headerLeftSafePx;
    private int headerRightSafePx;

    public void setHeaderMetrics(int statusBarPx, int leftSafePx, int rightSafePx) {
        if (this.headerStatusBarPx != statusBarPx || this.headerLeftSafePx != leftSafePx || this.headerRightSafePx != rightSafePx) {
            this.headerStatusBarPx = Math.max(0, statusBarPx);
            this.headerLeftSafePx = Math.max(0, leftSafePx);
            this.headerRightSafePx = Math.max(0, rightSafePx);
            invalidate();
        }
    }
    private final float[] px, py, pSpeedY, pDriftPhase, pDriftAmp, pSize, pAlpha, pRotSpeed, pRotOffset;
    private final int[] pVariant;
    private final Random rnd = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint snowBitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix snowMatrix = new Matrix();
    private final Path workPath = new Path();
    private Bitmap snowSimpleBmp;
    private Bitmap snowDetailedBmp;
    private float snowSpriteRadius;
    private int snowTintRgb = -1;
    private boolean snowSpriteFailed;
    private boolean initialized;
    private long lastFrameMs;

    // Interactive spider state (Halloween header)
    private float spiderBounceImpulse;
    private float spiderYOffset;
    private float spiderCurrentDrop;

    public IosgramHolidayView(Context context, boolean headerOnly) {
        super(context);
        this.headerOnly = headerOnly;
        this.maxParticles = headerOnly ? 10 : 22;
        this.px = new float[maxParticles];
        this.py = new float[maxParticles];
        this.pSpeedY = new float[maxParticles];
        this.pDriftPhase = new float[maxParticles];
        this.pDriftAmp = new float[maxParticles];
        this.pSize = new float[maxParticles];
        this.pAlpha = new float[maxParticles];
        this.pRotSpeed = new float[maxParticles];
        this.pRotOffset = new float[maxParticles];
        this.pVariant = new int[maxParticles];
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private void initParticles(int w, int h) {
        if (w <= 0 || h <= 0) return;
        for (int i = 0; i < maxParticles; i++) {
            final boolean farLayer = (i % 3 == 0);
            px[i] = rnd.nextFloat() * w;
            py[i] = rnd.nextFloat() * h;
            pSpeedY[i] = dp((headerOnly ? 26f : (farLayer ? 30f : 50f)) + rnd.nextFloat() * (headerOnly ? 18f : 32f));
            pDriftPhase[i] = rnd.nextFloat() * 6.28318f;
            pDriftAmp[i] = dp((farLayer ? 15f : 28f) + rnd.nextFloat() * 16f);
            // Phase 32 #8: slightly smaller, delicate falling elements inside dialogs
            pSize[i] = headerOnly
                ? dp((farLayer ? 4.2f : 6.4f) + rnd.nextFloat() * 3.0f)
                : dp((farLayer ? 2.9f : 4.6f) + rnd.nextFloat() * 3.2f);
            pAlpha[i] = farLayer ? (0.42f + rnd.nextFloat() * 0.24f) : (0.64f + rnd.nextFloat() * 0.28f);
            pRotSpeed[i] = (rnd.nextBoolean() ? 1f : -1f) * (28f + rnd.nextFloat() * 58f);
            pRotOffset[i] = rnd.nextFloat() * 360f;
            pVariant[i] = i % 5;
        }
        initialized = true;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            initParticles(w, h);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!headerOnly) return false;
        final int eff = resolveActiveEffect();
        if (eff == EFFECT_HALLOWEEN_SPIDER && event.getAction() == MotionEvent.ACTION_DOWN) {
            final float sx = spiderAnchorX(getWidth());
            final float sy = spiderCurrentDrop;
            if (Math.hypot(event.getX() - sx, event.getY() - sy) <= dp(28)) {
                spiderBounceImpulse = -dp(26);
                invalidate();
                return true;
            }
        }
        return false;
    }

    /** Places the spider slightly closer to center between the title and the right pill button. */
    private float spiderAnchorX(int w) {
        if (headerRightSafePx > 0 && headerRightSafePx < w) {
            final float mid = w * 0.56f + (headerRightSafePx - w * 0.56f) * 0.42f;
            return Math.max(w * 0.58f, Math.min(headerRightSafePx - dp(12), mid));
        }
        return w * 0.63f;
    }

    private final Runnable frameInvalidateTask = new Runnable() {
        @Override
        public void run() {
            frameTickScheduled = false;
            if (canAnimateNow()) {
                invalidate();
            }
        }
    };
    private boolean frameTickScheduled;
    private final float[] cobwebSx = new float[6];
    private final float[] cobwebSy = new float[6];
    private static final float[] COBWEB_RINGS = {0.26f, 0.50f, 0.74f, 0.94f};

    private static final long FRAME_INTERVAL_LOW_MS = 33L;

    /**
     * Kept for callers in ChatActivity / DialogsActivity / IosChatListNavBar.
     * Like upstream Telegram's SnowflakesEffect, ambient holiday effects keep animating smoothly
     * during scrolling using cached bitmap sprites instead of freezing mid-scroll.
     */
    public void setScrollPaused(boolean paused) {
        if (!paused && !frameTickScheduled && canAnimateNow()) {
            scheduleNextHolidayFrame();
        }
    }

    private int lastRequestedRateState = -1;

    private void applyRequestedFrameRate(boolean active) {
        // Do NOT call setRequestedFrameRate(30f): on Android 15/16/17 it clamps the whole 120 Hz surface
        // (including chat scrolling, blur, and animations) down to 30 fps. Use CATEGORY_DEFAULT only.
        if (Build.VERSION.SDK_INT < 34) return;
        final int state = active ? 1 : 0;
        if (lastRequestedRateState == state) return;
        lastRequestedRateState = state;
        if (Build.VERSION.SDK_INT >= 35) {
            setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT);
        }
    }

    private void cancelScheduledHolidayFrame() {
        frameTickScheduled = false;
        lastFrameMs = 0L;
        removeCallbacks(frameInvalidateTask);
        applyRequestedFrameRate(false);
    }

    private boolean canAnimateNow() {
        return isAttachedToWindow() && isShown() && hasWindowFocus()
                && getWindowVisibility() == View.VISIBLE
                && ApplicationLoader.isScreenOn && !ApplicationLoader.mainInterfacePaused
                && LiteMode.isEnabled(LiteMode.FLAG_CHAT_BACKGROUND)
                && resolveActiveEffect() != EFFECT_NONE && isAllowedIn(headerOnly);
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }

    private void scheduleNextHolidayFrame() {
        if (frameTickScheduled) return;
        frameTickScheduled = true;
        applyRequestedFrameRate(true);
        // Match upstream Telegram SnowflakesEffect: native vsync cadence on average/high devices
        // (no stutter against 60/120 Hz scrolling); gently throttle to ~30 fps on low-end devices.
        if (SharedConfig.getDevicePerformanceClass() == SharedConfig.PERFORMANCE_CLASS_LOW) {
            postOnAnimationDelayed(frameInvalidateTask, FRAME_INTERVAL_LOW_MS);
        } else {
            postOnAnimation(frameInvalidateTask);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (canAnimateNow()) {
            scheduleNextHolidayFrame();
        } else {
            applyRequestedFrameRate(false);
        }
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == View.VISIBLE && canAnimateNow()) {
            invalidate();
        } else {
            cancelScheduledHolidayFrame();
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == View.VISIBLE && canAnimateNow()) {
            invalidate();
        } else {
            cancelScheduledHolidayFrame();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus && !frameTickScheduled && canAnimateNow()) {
            invalidate();
        } else if (!hasWindowFocus) {
            cancelScheduledHolidayFrame();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelScheduledHolidayFrame();
        releaseSnowSprites();
        lastRequestedRateState = -1;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int effect = resolveActiveEffect();
        if (effect == EFFECT_NONE || !isAllowedIn(headerOnly) || !isAttachedToWindow() || !isShown()
                || getWindowVisibility() != View.VISIBLE || !ApplicationLoader.isScreenOn
                || ApplicationLoader.mainInterfacePaused
                || !LiteMode.isEnabled(LiteMode.FLAG_CHAT_BACKGROUND)) {
            applyRequestedFrameRate(false);
            return;
        }
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (!initialized) {
            initParticles(w, h);
        }

        final long now = SystemClock.uptimeMillis();
        final float dt = lastFrameMs == 0 ? (1f / 60f) : Math.min(0.050f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;
        final boolean dark = Theme.isCurrentThemeDark();
        final float tSec = now * 0.001f;

        if (headerOnly) {
            drawHeaderComposition(canvas, w, h, effect, now, tSec, dt, dark);
        } else {
            drawChatBackgroundComposition(canvas, w, h, effect, now, tSec, dt, dark);
        }
        if (canAnimateNow()) {
            scheduleNextHolidayFrame();
        }
    }

    // =========================================================================
    // HEADER COMPOSITIONS (full-height from y=0 with button-aware safe margins)
    // =========================================================================

    private void drawHeaderComposition(Canvas canvas, int w, int h, int effect, long now, float tSec, float dt, boolean dark) {
        final float sb = headerStatusBarPx;
        final float branchY = Math.max(dp(1), sb * 0.38f);
        // Shift decorative side branches clear of left ("Edit") and right header pill buttons
        final float leftClear = headerLeftSafePx > 0 ? Math.max(0f, headerLeftSafePx - dp(12)) : dp(56);
        final float rightClear = headerRightSafePx > 0 ? Math.min(w, headerRightSafePx + dp(12)) : (w - dp(56));
        switch (effect) {
            case EFFECT_SNOW:
                drawNewYearGarland(canvas, w, h, tSec, dark);
                break;
            case EFFECT_HALLOWEEN_SPIDER: {
                // Draw cobwebs all the way from the very top edge (y = 0) so there is zero sharp cutoff
                final float webR = dp(64) + sb * 0.72f;
                drawCornerCobweb(canvas, 0, 0, webR, 1, dark);
                drawCornerCobweb(canvas, w, 0, webR, -1, dark);
                final float batY = sb + dp(10);
                drawMiniBat(canvas, w * 0.30f + (float) Math.sin(tSec * 2.0f) * dp(12), batY + (float) Math.cos(tSec * 3.4f) * dp(3.5f), dp(7.6f), tSec * 11f, dark ? 0x99E5E5EA : 0x802C2C2E);
                drawMiniBat(canvas, w * 0.70f + (float) Math.cos(tSec * 1.7f) * dp(11), batY - dp(2) + (float) Math.sin(tSec * 3.0f) * dp(3f), dp(6.4f), tSec * 10f + 1.4f, dark ? 0x80D1D1D6 : 0x6E2C2C2E);
                drawHangingSpider(canvas, w, h, now, dt, dark);
                break;
            }
            case EFFECT_PETALS:
                drawSakuraCornerBranch(canvas, leftClear * 0.42f, branchY, 1, tSec, dark);
                drawSakuraCornerBranch(canvas, w - (w - rightClear) * 0.42f, branchY, -1, tSec + 1.3f, dark);
                break;
            case EFFECT_AUTUMN:
                drawAutumnCornerCluster(canvas, leftClear * 0.42f, branchY, 1, tSec);
                drawAutumnCornerCluster(canvas, w - (w - rightClear) * 0.42f, branchY, -1, tSec + 0.9f);
                break;
            case EFFECT_MARCH_8:
                drawMarch8CornerSprig(canvas, leftClear * 0.42f, branchY, 1, tSec);
                drawMarch8CornerSprig(canvas, w - (w - rightClear) * 0.42f, branchY, -1, tSec + 1.1f);
                break;
            case EFFECT_HEARTS:
                canvas.save();
                canvas.translate(0, sb * 0.65f);
                drawValentineTopSparkles(canvas, w, tSec);
                canvas.restore();
                break;
            case EFFECT_FIREFLIES:
                drawHeaderFireflies(canvas, w, h, tSec);
                break;
        }
    }

    /** Delicate compact garland tucked high above the "Chats" title with fine micro-bulbs. */
    private void drawNewYearGarland(Canvas canvas, int w, int h, float tSec, boolean dark) {
        final int swags = Math.max(4, w / dp(88));
        final float swagW = (float) w / swags;
        final float wireTop = Math.max(dp(0.5f), headerStatusBarPx > 0 ? (headerStatusBarPx - dp(5.5f)) : dp(0.5f));
        final float wireSag = dp(6.5f);

        workPath.reset();
        workPath.moveTo(0, wireTop);
        for (int s = 0; s < swags; s++) {
            final float x0 = s * swagW;
            final float xm = x0 + swagW * 0.5f;
            final float x1 = x0 + swagW;
            workPath.quadTo(xm, wireTop + wireSag * 1.35f, x1, wireTop);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.1f));
        paint.setColor(dark ? 0x775C7466 : 0x663B4E44);
        canvas.drawPath(workPath, paint);

        paint.setStyle(Paint.Style.FILL);
        final int bulbsPerSwag = 4;
        int idx = 0;
        for (int s = 0; s < swags; s++) {
            final float x0 = s * swagW;
            for (int b = 1; b <= bulbsPerSwag; b++) {
                final float u = b / (float) (bulbsPerSwag + 1);
                final float bx = x0 + swagW * u;
                final float by = wireTop + 2f * (1f - u) * u * (wireSag * 1.35f);
                final int rgb = GARLAND_COLORS[idx % GARLAND_COLORS.length] & 0x00FFFFFF;
                final float twinkle = 0.50f + 0.50f * (float) Math.sin(tSec * (2.6f + (idx % 3) * 0.7f) + idx * 1.37f);

                // Tiny socket cap
                paint.setColor(dark ? 0xAA38443E : 0x99323D37);
                canvas.drawRect(bx - dp(0.9f), by, bx + dp(0.9f), by + dp(1.6f), paint);

                final float cy = by + dp(3.4f);
                // Soft miniature glow halo
                final int haloOuter = (int) ((dark ? 38 : 26) * twinkle);
                final int haloInner = (int) ((dark ? 82 : 54) * twinkle);
                paint.setColor(rgb | (haloOuter << 24));
                canvas.drawCircle(bx, cy, dp(5.4f), paint);
                paint.setColor(rgb | (haloInner << 24));
                canvas.drawCircle(bx, cy, dp(3.1f), paint);

                // Compact micro-bulb teardrop
                final int coreA = (int) (190 + 65 * twinkle);
                paint.setColor(rgb | (coreA << 24));
                canvas.drawOval(bx - dp(1.65f), by + dp(1.4f), bx + dp(1.65f), by + dp(5.2f), paint);

                // Specular glint
                paint.setColor(0x00FFFFFF | ((int) (200 * twinkle) << 24));
                canvas.drawCircle(bx - dp(0.35f), cy - dp(0.5f), dp(0.6f), paint);
                idx++;
            }
        }
    }

    /** Crisp radial + catenary corner cobweb below status bar. */
    private void drawCornerCobweb(Canvas canvas, float ox, float oy, float radius, int dirX, boolean dark) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.1f));
        paint.setColor(dark ? 0x6EE5E5EA : 0x5A3C3C43);

        final int spokes = 6;
        final float[] sx = cobwebSx;
        final float[] sy = cobwebSy;
        for (int i = 0; i < spokes; i++) {
            final double ang = (Math.PI * 0.5) * i / (spokes - 1);
            sx[i] = (float) Math.cos(ang) * dirX;
            sy[i] = (float) Math.sin(ang);
            canvas.drawLine(ox, oy, ox + sx[i] * radius, oy + sy[i] * radius, paint);
        }
        for (float frac : COBWEB_RINGS) {
            final float r = radius * frac;
            for (int i = 0; i < spokes - 1; i++) {
                final float x0 = ox + sx[i] * r;
                final float y0 = oy + sy[i] * r;
                final float x1 = ox + sx[i + 1] * r;
                final float y1 = oy + sy[i + 1] * r;
                final float cx = ox + (sx[i] + sx[i + 1]) * 0.41f * r;
                final float cy = oy + (sy[i] + sy[i + 1]) * 0.41f * r;
                workPath.reset();
                workPath.moveTo(x0, y0);
                workPath.quadTo(cx, cy, x1, y1);
                canvas.drawPath(workPath, paint);
            }
        }
    }

    /** Expressive longer arching sakura branch framing top corners below the status bar (clears header buttons). */
    private void drawSakuraCornerBranch(Canvas canvas, float ox, float oy, int dirX, float tSec, boolean dark) {
        final float sway = (float) Math.sin(tSec * 1.8f) * dp(3.0f);
        canvas.save();
        canvas.translate(ox, oy);
        canvas.scale(dirX, 1f);

        // Long main arching twig
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(3.1f));
        paint.setColor(dark ? 0xCC9C6E60 : 0xCC6B443A);
        workPath.reset();
        workPath.moveTo(-dp(6), dp(4));
        workPath.quadTo(dp(56), dp(7) + sway * 0.4f, dp(122), dp(22) + sway);
        canvas.drawPath(workPath, paint);

        // First descending sub-twig
        paint.setStrokeWidth(dp(2.0f));
        workPath.reset();
        workPath.moveTo(dp(32), dp(8));
        workPath.quadTo(dp(54), dp(20), dp(72), dp(36) + sway * 0.75f);
        canvas.drawPath(workPath, paint);

        // Second outer sub-twig reaching gently along the top edge
        paint.setStrokeWidth(dp(1.6f));
        workPath.reset();
        workPath.moveTo(dp(74), dp(13) + sway * 0.5f);
        workPath.quadTo(dp(96), dp(22) + sway * 0.7f, dp(108), dp(34) + sway * 0.9f);
        canvas.drawPath(workPath, paint);

        // Rich layered 5-petal sakura blossoms + buds
        drawFivePetalFlower(canvas, dp(18), dp(9), dp(9.5f), 0xF2FFB3C6, 0xFFFFE082, 12f + sway);
        drawFivePetalFlower(canvas, dp(48), dp(11) + sway * 0.35f, dp(11.0f), 0xF5FFCCD5, 0xFFFFD54F, 35f - sway);
        drawFivePetalFlower(canvas, dp(82), dp(14) + sway * 0.55f, dp(10.0f), 0xF0FFA8C2, 0xFFFFE082, 22f + sway);
        drawFivePetalFlower(canvas, dp(118), dp(22) + sway, dp(8.8f), 0xF0FF99B6, 0xFFFFE082, 54f + sway);
        drawFivePetalFlower(canvas, dp(69), dp(34) + sway * 0.75f, dp(8.4f), 0xECFFB3C6, 0xFFFFD54F, 8f);
        drawFivePetalFlower(canvas, dp(105), dp(32) + sway * 0.85f, dp(7.6f), 0xE8FFCCD5, 0xFFFFE082, 41f - sway);
        canvas.restore();
    }

    /** Rich longer maple & oak corner branch for Sep 1 / Golden Autumn. */
    private void drawAutumnCornerCluster(Canvas canvas, float ox, float oy, int dirX, float tSec) {
        final float sway = (float) Math.sin(tSec * 2.1f) * 6.5f;
        final float dy = (float) Math.sin(tSec * 1.7f) * dp(2.4f);
        canvas.save();
        canvas.translate(ox, oy);
        canvas.scale(dirX, 1f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2.6f));
        paint.setColor(0xB8704328);
        workPath.reset();
        workPath.moveTo(-dp(6), dp(5));
        workPath.quadTo(dp(54), dp(8) + dy * 0.4f, dp(116), dp(21) + dy);
        canvas.drawPath(workPath, paint);
        paint.setStrokeWidth(dp(1.7f));
        workPath.reset();
        workPath.moveTo(dp(36), dp(9));
        workPath.quadTo(dp(56), dp(21), dp(74), dp(33) + dy * 0.7f);
        canvas.drawPath(workPath, paint);

        drawMapleLeaf(canvas, dp(20), dp(14), dp(14.0f), -25f + sway, 0xEEE07A22);
        drawMapleLeaf(canvas, dp(50), dp(12) + dy * 0.35f, dp(12.6f), 18f - sway * 0.7f, 0xEED6453A);
        drawMapleLeaf(canvas, dp(16), dp(34), dp(10.8f), -52f + sway * 0.6f, 0xECE8B027);
        drawMapleLeaf(canvas, dp(72), dp(31) + dy * 0.7f, dp(11.2f), 28f - sway * 0.5f, 0xE8F0B429);
        drawMapleLeaf(canvas, dp(84), dp(15) + dy * 0.6f, dp(11.6f), -12f + sway * 0.8f, 0xE6C96420);
        drawMapleLeaf(canvas, dp(114), dp(21) + dy, dp(10.0f), 40f + sway, 0xE4D6453A);
        canvas.restore();
    }

    /** Longer corner floral & golden mimosa sprig for March 8. */
    private void drawMarch8CornerSprig(Canvas canvas, float ox, float oy, int dirX, float tSec) {
        final float sway = (float) Math.sin(tSec * 1.9f) * dp(2.8f);
        canvas.save();
        canvas.translate(ox, oy);
        canvas.scale(dirX, 1f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2.5f));
        paint.setColor(0xC84F9D69);
        workPath.reset();
        workPath.moveTo(-dp(6), dp(7));
        workPath.quadTo(dp(54), dp(11), dp(118), dp(23) + sway);
        canvas.drawPath(workPath, paint);
        paint.setStrokeWidth(dp(1.7f));
        workPath.reset();
        workPath.moveTo(dp(34), dp(10));
        workPath.quadTo(dp(55), dp(22), dp(76), dp(35) + sway * 0.7f);
        canvas.drawPath(workPath, paint);
        // Fluffy golden mimosa puffs along the full branch
        paint.setStyle(Paint.Style.FILL);
        final float[][] puffs = {{14, 11}, {24, 19}, {36, 12}, {48, 21}, {60, 15}, {74, 21}, {88, 17}, {100, 24}};
        for (int i = 0; i < puffs.length; i++) {
            paint.setColor(i % 2 == 0 ? 0xF2FFD95A : 0xECF7C948);
            canvas.drawCircle(dp(puffs[i][0]), dp(puffs[i][1]) + sway * (i * 0.12f), dp(5.4f), paint);
        }
        drawFivePetalFlower(canvas, dp(42), dp(13) + sway * 0.3f, dp(9.6f), 0xF2FFB3C6, 0xFFFFF3B0, 10f - sway);
        drawFivePetalFlower(canvas, dp(84), dp(17) + sway * 0.65f, dp(10.2f), 0xF2FF8FAB, 0xFFFFF3B0, 26f + sway);
        drawFivePetalFlower(canvas, dp(115), dp(23) + sway, dp(9.4f), 0xF0FF8FAB, 0xFFFFF3B0, 18f + sway);
        drawFivePetalFlower(canvas, dp(24), dp(30) + sway * 0.4f, dp(8.4f), 0xECCDB4DB, 0xFFFFE082, 42f - sway);
        drawFivePetalFlower(canvas, dp(73), dp(33) + sway * 0.7f, dp(8.8f), 0xEEFFC8A2, 0xFFFFE082, 30f - sway);
        canvas.restore();
    }

    /** Vivid floating hearts & glints cleanly framed under the status bar. */
    private void drawValentineTopSparkles(Canvas canvas, int w, float tSec) {
        final int count = 9;
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < count; i++) {
            final float fx = (i + 0.5f) / count;
            final float x = w * fx + (float) Math.cos(tSec * 1.6f + i * 1.3f) * dp(4f);
            final float y = dp((i == 0 || i == count - 1) ? 19f : (i % 2 == 0 ? 11f : 15f))
                + (float) Math.sin(tSec * 3.1f + i) * dp(3.0f);
            final float pulse = 0.55f + 0.45f * (float) Math.sin(tSec * 3.8f + i * 1.1f);
            final int a = (int) (205 * pulse);
            if (i % 2 == 0) {
                paint.setColor(0x00FF375F | (a << 24));
                drawMiniHeart(canvas, x, y, dp(5.8f + 1.2f * pulse));
            } else {
                paint.setColor(0x00FF85A1 | (a << 24));
                drawFourPointStar(canvas, x, y, dp(5.0f + 1.4f * pulse));
            }
        }
    }

    private void drawSoftFirefly(Canvas canvas, float x, float y, float coreR, float pulse, int glowRgb, boolean dark) {
        if (pulse <= 0.03f) return;
        final float k = dark ? 1.0f : 0.72f;
        // 5-band smooth Gaussian-like radial falloff (warm pale bioluminescent lime-cream, never harsh neon yellow)
        paint.setColor(glowRgb | ((int) (14 * pulse * k) << 24));
        canvas.drawCircle(x, y, coreR * 4.6f, paint);
        paint.setColor(glowRgb | ((int) (28 * pulse * k) << 24));
        canvas.drawCircle(x, y, coreR * 3.1f, paint);
        paint.setColor(glowRgb | ((int) (56 * pulse * k) << 24));
        canvas.drawCircle(x, y, coreR * 2.0f, paint);
        paint.setColor(0x00F6FBE0 | ((int) (125 * pulse * k) << 24));
        canvas.drawCircle(x, y, coreR * 1.25f, paint);
        paint.setColor(0x00FFFFF2 | ((int) (220 * pulse * k) << 24));
        canvas.drawCircle(x, y, coreR * 0.72f, paint);
    }

    private void drawHeaderFireflies(Canvas canvas, int w, int h, float tSec) {
        paint.setStyle(Paint.Style.FILL);
        final boolean dark = Theme.isCurrentThemeDark();
        final float topY = headerStatusBarPx + dp(10);
        // Subtle, sparse (4 tiny bioluminescent motes) drifting smoothly across the header
        final float[] slots = {0.24f, 0.41f, 0.62f, 0.78f};
        for (int i = 0; i < slots.length; i++) {
            final float x = w * slots[i] + (float) Math.sin(tSec * (0.65f + i * 0.14f) + i * 2.3f) * dp(14);
            final float y = topY + (i % 2) * dp(10) + (float) Math.cos(tSec * (0.85f + i * 0.12f) + i * 1.5f) * dp(4.5f);
            final float glow = 0.18f + 0.82f * (float) Math.pow(0.5 + 0.5 * Math.sin(tSec * (1.45f + i * 0.25f) + i * 1.9f), 2.4);
            final int rgb = (i % 2 == 0) ? 0x00D8F3A2 : 0x00F2EFC2;
            drawSoftFirefly(canvas, x, y, dp(1.45f + (i % 2) * 0.3f), glow, rgb, dark);
        }
    }

    // =========================================================================
    // CHAT BACKGROUND COMPOSITIONS (drawn strictly BEHIND message bubbles!)
    // =========================================================================

    private void drawChatBackgroundComposition(Canvas canvas, int w, int h, int effect, long now, float tSec, float dt, boolean dark) {
        if (effect == EFFECT_HALLOWEEN_SPIDER) {
            // Lifted above the floating composer bar + nav insets so full carved pumpkins are visible
            final float baseY = h - Math.max(dp(140), org.telegram.messenger.AndroidUtilities.navigationBarHeight + dp(108));
            final float flickerL = 0.70f + 0.30f * (float) Math.sin(tSec * 7.5f + (float) Math.sin(tSec * 15.7f));
            final float flickerR = 0.70f + 0.30f * (float) Math.sin(tSec * 6.8f + 1.9f);
            drawGlowingPumpkin(canvas, dp(34), baseY, dp(21), flickerL, dark);
            drawGlowingPumpkin(canvas, w - dp(32), baseY + dp(3), dp(18), flickerR, dark);

            // Lively translucent ghosts & flapping bats behind messages
            final int count = Math.min(12, maxParticles);
            for (int i = 0; i < count; i++) {
                if (i % 2 == 0) {
                    py[i] -= pSpeedY[i] * 0.85f * dt;
                    px[i] += (float) Math.sin(tSec * 1.9f + pDriftPhase[i]) * dp(20f) * dt;
                    if (py[i] < -dp(32)) { py[i] = h + dp(28); px[i] = rnd.nextFloat() * w; }
                    final int ga = (int) ((dark ? 74 : 60) * (0.7f + 0.3f * Math.sin(tSec * 2.4f + i)));
                    drawCuteGhost(canvas, px[i], py[i], dp(9.0f + (i % 3) * 2.2f), ga, dark);
                } else {
                    px[i] += ((i % 4 == 1) ? 1f : -1f) * dp(34f + (i % 3) * 11f) * dt;
                    py[i] += (float) Math.sin(tSec * 3.2f + pDriftPhase[i]) * dp(15f) * dt;
                    if (px[i] > w + dp(28)) px[i] = -dp(24);
                    else if (px[i] < -dp(28)) px[i] = w + dp(24);
                    final int ba = (dark ? 82 : 62);
                    drawMiniBat(canvas, px[i], py[i], dp(7.0f + (i % 3) * 1.8f), tSec * 11.5f + i, (dark ? 0x00D1D1D6 : 0x002C2C2E) | (ba << 24));
                }
            }
            return;
        }

        if (effect == EFFECT_FIREFLIES) {
            paint.setStyle(Paint.Style.FILL);
            // Sparse (9), delicate, slow-drifting bioluminescent fireflies at full 60 fps
            final int count = Math.min(9, maxParticles);
            for (int i = 0; i < count; i++) {
                px[i] += (float) Math.sin(tSec * (0.55f + (i % 3) * 0.14f) + pDriftPhase[i]) * dp(12f) * dt;
                py[i] += (float) Math.cos(tSec * (0.48f + (i % 4) * 0.11f) + pDriftPhase[i] * 1.37f) * dp(10f) * dt;
                if (px[i] < -dp(16)) px[i] = w + dp(12);
                else if (px[i] > w + dp(16)) px[i] = -dp(12);
                if (py[i] < -dp(16)) py[i] = h + dp(12);
                else if (py[i] > h + dp(16)) py[i] = -dp(12);

                final float pulse = (float) Math.pow(0.5 + 0.5 * Math.sin(tSec * (1.25f + (i % 4) * 0.28f) + pDriftPhase[i]), 2.5);
                final float r = dp(1.35f + (i % 3) * 0.35f);
                final int rgb = (i % 3 == 0) ? 0x00C8F2B0 : ((i % 3 == 1) ? 0x00E4F5B8 : 0x00F3EFC0);
                drawSoftFirefly(canvas, px[i], py[i], r, pulse, rgb, dark);
            }
            return;
        }

        for (int i = 0; i < maxParticles; i++) {
            final boolean rise = (effect == EFFECT_HEARTS);
            if (rise) {
                py[i] -= pSpeedY[i] * 0.78f * dt;
                if (py[i] < -dp(16)) { py[i] = h + dp(14); px[i] = rnd.nextFloat() * w; }
            } else {
                py[i] += pSpeedY[i] * dt;
                if (py[i] > h + dp(16)) { py[i] = -dp(14); px[i] = rnd.nextFloat() * w; }
            }
            px[i] += (float) Math.sin(tSec * (effect == EFFECT_AUTUMN ? 1.45f : 1.05f) + pDriftPhase[i]) * pDriftAmp[i] * dt;
            if (px[i] < -dp(16)) px[i] = w + dp(14);
            else if (px[i] > w + dp(16)) px[i] = -dp(14);

            final int alpha = (int) (255 * pAlpha[i] * (dark ? 0.62f : 0.56f));
            final float angle = (pRotOffset[i] + tSec * pRotSpeed[i]) % 360f;

            switch (effect) {
                case EFFECT_SNOW: {
                    final int rgb = dark ? 0x00FFFFFF : 0x007FA3D4;
                    if (pVariant[i] == 0) {
                        // Soft bokeh snow mote (far depth)
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(rgb | ((alpha / 2) << 24));
                        canvas.drawCircle(px[i], py[i], pSize[i] * 0.52f, paint);
                    } else {
                        // Cached 6-pointed crystalline snowflake sprite (like upstream Telegram SnowflakesEffect)
                        final boolean detailed = (i % 3 != 0) && pVariant[i] == 1;
                        drawSnowflakeSprite(canvas, px[i], py[i], pSize[i] * 1.02f, angle, rgb, alpha, detailed);
                    }
                    break;
                }
                case EFFECT_HEARTS: {
                    final int rgb = (i % 3 == 0) ? 0x00FF375F : (i % 3 == 1 ? 0x00FF6482 : 0x00FF8FAB);
                    final float beat = 0.90f + 0.12f * (float) Math.sin(tSec * 2.4f + pDriftPhase[i]);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(rgb | (alpha << 24));
                    if (pVariant[i] == 4) {
                        drawFourPointStar(canvas, px[i], py[i], pSize[i] * 0.72f * beat);
                    } else {
                        canvas.save();
                        canvas.translate(px[i], py[i]);
                        canvas.rotate((float) Math.sin(tSec * 1.1f + pDriftPhase[i]) * 14f);
                        drawMiniHeart(canvas, 0, 0, pSize[i] * 1.02f * beat);
                        canvas.restore();
                    }
                    break;
                }
                case EFFECT_PETALS: {
                    final float flip = 0.42f + 0.58f * Math.abs((float) Math.cos(tSec * 1.7f + pDriftPhase[i]));
                    final int rgb = (i % 3 == 0) ? 0x00FFB3C6 : (i % 3 == 1 ? 0x00FFCCD5 : 0x00FF99B6);
                    if (pVariant[i] == 0) {
                        drawFivePetalFlower(canvas, px[i], py[i], pSize[i] * 0.85f, rgb | (alpha << 24), 0x00FFE082 | (alpha << 24), angle);
                    } else {
                        drawSakuraPetal(canvas, px[i], py[i], pSize[i] * 0.95f, angle, flip, rgb | (alpha << 24));
                    }
                    break;
                }
                case EFFECT_AUTUMN: {
                    final int rgb = AUTUMN_COLORS[pVariant[i] % AUTUMN_COLORS.length] & 0x00FFFFFF;
                    final float rock = (float) Math.sin(tSec * 1.8f + pDriftPhase[i]) * 36f + (i % 2 == 0 ? 15f : -15f);
                    if (pVariant[i] % 2 == 0) {
                        drawMapleLeaf(canvas, px[i], py[i], pSize[i] * 1.25f, rock, rgb | (alpha << 24));
                    } else {
                        drawBirchLeaf(canvas, px[i], py[i], pSize[i] * 1.1f, angle * 0.4f + rock, rgb | (alpha << 24));
                    }
                    break;
                }
                case EFFECT_MARCH_8: {
                    final int rgb = MARCH8_COLORS[pVariant[i] % MARCH8_COLORS.length] & 0x00FFFFFF;
                    if (pVariant[i] == 3) {
                        // Mimosa puff cluster
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(0x00FFD95A | (alpha << 24));
                        final float r = pSize[i] * 0.44f;
                        canvas.drawCircle(px[i], py[i], r, paint);
                        canvas.drawCircle(px[i] + r * 1.1f, py[i] + r * 0.4f, r * 0.8f, paint);
                        canvas.drawCircle(px[i] - r * 0.9f, py[i] + r * 0.6f, r * 0.75f, paint);
                    } else {
                        drawFivePetalFlower(canvas, px[i], py[i], pSize[i] * 0.96f, rgb | (alpha << 24), 0x00FFF3B0 | (alpha << 24), angle * 0.5f);
                    }
                    break;
                }
            }
        }
    }

    // =========================================================================
    // CRISP VECTOR SHAPE HELPERS (zero allocations!)
    // =========================================================================

    private void ensureSnowSprites() {
        if (snowSpriteFailed || (snowSimpleBmp != null && !snowSimpleBmp.isRecycled()
                && snowDetailedBmp != null && !snowDetailedBmp.isRecycled())) {
            return;
        }
        try {
            final int sizePx = Math.max(24, Math.min(96, dp(18f)));
            snowSpriteRadius = sizePx * 0.44f;
            snowSimpleBmp = buildSnowflakeSprite(sizePx, false);
            snowDetailedBmp = buildSnowflakeSprite(sizePx, true);
        } catch (OutOfMemoryError oom) {
            releaseSnowSprites();
            snowSpriteFailed = true;
        }
    }

    private Bitmap buildSnowflakeSprite(int sizePx, boolean detailed) {
        final Bitmap bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(bmp);
        drawSnowflakeCrystal(c, sizePx * 0.5f, sizePx * 0.5f, snowSpriteRadius, 0f, 0xFFFFFFFF, detailed);
        return bmp;
    }

    private void releaseSnowSprites() {
        if (snowSimpleBmp != null) {
            snowSimpleBmp.recycle();
            snowSimpleBmp = null;
        }
        if (snowDetailedBmp != null) {
            snowDetailedBmp.recycle();
            snowDetailedBmp = null;
        }
        snowSpriteRadius = 0f;
        snowSpriteFailed = false;
    }

    private void drawSnowflakeSprite(Canvas canvas, float cx, float cy, float r, float angleDeg, int rgb, int alpha, boolean detailed) {
        ensureSnowSprites();
        final Bitmap bmp = detailed ? snowDetailedBmp : snowSimpleBmp;
        if (bmp == null || bmp.isRecycled() || snowSpriteRadius <= 0f) {
            drawSnowflakeCrystal(canvas, cx, cy, r, angleDeg, rgb | (alpha << 24), detailed);
            return;
        }
        if (snowTintRgb != rgb) {
            snowTintRgb = rgb;
            snowBitmapPaint.setColorFilter(new PorterDuffColorFilter(0xFF000000 | rgb, PorterDuff.Mode.SRC_IN));
        }
        snowBitmapPaint.setAlpha(alpha);
        final float half = bmp.getWidth() * 0.5f;
        final float scale = r / snowSpriteRadius;
        snowMatrix.reset();
        snowMatrix.postTranslate(-half, -half);
        snowMatrix.postScale(scale, scale);
        snowMatrix.postRotate(angleDeg);
        snowMatrix.postTranslate(cx, cy);
        canvas.drawBitmap(bmp, snowMatrix, snowBitmapPaint);
    }

    /** 6-pointed symmetrical crystalline snowflake with side chevron branches. */
    private void drawSnowflakeCrystal(Canvas canvas, float cx, float cy, float r, float angleDeg, int color, boolean detailed) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(angleDeg);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(color);
        paint.setStrokeWidth(Math.max(dp(0.85f), r * 0.14f));
        final boolean branches = r > dp(3.1f);
        for (int arm = 0; arm < 6; arm++) {
            canvas.drawLine(0, 0, 0, -r, paint);
            if (branches) {
                final float b1 = -r * 0.62f;
                final float bl = r * 0.30f;
                canvas.drawLine(0, b1, -bl * 0.78f, b1 - bl * 0.62f, paint);
                canvas.drawLine(0, b1, bl * 0.78f, b1 - bl * 0.62f, paint);
            }
            if (detailed && r > dp(5.2f)) {
                final float b2 = -r * 0.34f;
                final float bl2 = r * 0.22f;
                canvas.drawLine(0, b2, -bl2 * 0.8f, b2 - bl2 * 0.55f, paint);
                canvas.drawLine(0, b2, bl2 * 0.8f, b2 - bl2 * 0.55f, paint);
            }
            canvas.rotate(60f);
        }
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(0, 0, r * 0.14f, paint);
        canvas.restore();
    }

    /** Notched realistic cherry-blossom petal with 3D vertical flip factor. */
    private void drawSakuraPetal(Canvas canvas, float cx, float cy, float r, float angleDeg, float flipY, int color) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(angleDeg);
        canvas.scale(1f, flipY);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        workPath.reset();
        workPath.moveTo(0, r * 0.9f);
        workPath.cubicTo(-r * 0.85f, r * 0.35f, -r * 0.75f, -r * 0.75f, -r * 0.18f, -r * 0.88f);
        workPath.lineTo(0, -r * 0.58f); // characteristic sakura tip notch
        workPath.lineTo(r * 0.18f, -r * 0.88f);
        workPath.cubicTo(r * 0.75f, -r * 0.75f, r * 0.85f, r * 0.35f, 0, r * 0.9f);
        workPath.close();
        canvas.drawPath(workPath, paint);
        canvas.restore();
    }

    private void drawFivePetalFlower(Canvas canvas, float cx, float cy, float r, int petalColor, int centerColor, float angleDeg) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(angleDeg);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(petalColor);
        for (int p = 0; p < 5; p++) {
            canvas.drawOval(-r * 0.36f, -r * 1.02f, r * 0.36f, -r * 0.16f, paint);
            canvas.rotate(72f);
        }
        paint.setColor(centerColor);
        canvas.drawCircle(0, 0, r * 0.28f, paint);
        canvas.restore();
    }

    /** Stylized 5-lobed autumn maple leaf with stem. */
    private void drawMapleLeaf(Canvas canvas, float cx, float cy, float r, float angleDeg, int color) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(angleDeg);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        workPath.reset();
        workPath.moveTo(0, -r);
        workPath.lineTo(r * 0.24f, -r * 0.42f);
        workPath.lineTo(r * 0.88f, -r * 0.46f);
        workPath.lineTo(r * 0.48f, r * 0.02f);
        workPath.lineTo(r * 0.72f, r * 0.44f);
        workPath.lineTo(r * 0.12f, r * 0.34f);
        workPath.lineTo(0, r * 0.46f);
        workPath.lineTo(-r * 0.12f, r * 0.34f);
        workPath.lineTo(-r * 0.72f, r * 0.44f);
        workPath.lineTo(-r * 0.48f, r * 0.02f);
        workPath.lineTo(-r * 0.88f, -r * 0.46f);
        workPath.lineTo(-r * 0.24f, -r * 0.42f);
        workPath.close();
        canvas.drawPath(workPath, paint);
        // Stem & subtle mid-vein
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(dp(0.8f), r * 0.11f));
        canvas.drawLine(0, r * 0.36f, 0, r * 0.88f, paint);
        canvas.restore();
    }

    private void drawBirchLeaf(Canvas canvas, float cx, float cy, float r, float angleDeg, int color) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(angleDeg);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        workPath.reset();
        workPath.moveTo(0, -r * 0.95f);
        workPath.cubicTo(r * 0.75f, -r * 0.25f, r * 0.65f, r * 0.45f, 0, r * 0.75f);
        workPath.cubicTo(-r * 0.65f, r * 0.45f, -r * 0.75f, -r * 0.25f, 0, -r * 0.95f);
        workPath.close();
        canvas.drawPath(workPath, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(dp(0.75f), r * 0.09f));
        canvas.drawLine(0, r * 0.68f, 0, r * 1.05f, paint);
        canvas.restore();
    }

    private void drawMiniHeart(Canvas canvas, float cx, float cy, float r) {
        workPath.reset();
        workPath.moveTo(cx, cy + r * 0.65f);
        workPath.cubicTo(cx - r * 1.2f, cy - r * 0.1f, cx - r * 0.65f, cy - r * 1.05f, cx, cy - r * 0.35f);
        workPath.cubicTo(cx + r * 0.65f, cy - r * 1.05f, cx + r * 1.2f, cy - r * 0.1f, cx, cy + r * 0.65f);
        workPath.close();
        canvas.drawPath(workPath, paint);
    }

    private void drawFourPointStar(Canvas canvas, float cx, float cy, float r) {
        final float m = r * 0.24f;
        workPath.reset();
        workPath.moveTo(cx, cy - r);
        workPath.quadTo(cx + m, cy - m, cx + r, cy);
        workPath.quadTo(cx + m, cy + m, cx, cy + r);
        workPath.quadTo(cx - m, cy + m, cx - r, cy);
        workPath.quadTo(cx - m, cy - m, cx, cy - r);
        workPath.close();
        canvas.drawPath(workPath, paint);
    }

    /** Silhouette Halloween bat with smooth sinusoidal wing flap. */
    private void drawMiniBat(Canvas canvas, float cx, float cy, float r, float flapPhase, int color) {
        final float flap = (float) Math.sin(flapPhase) * r * 0.52f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        workPath.reset();
        workPath.moveTo(cx, cy - r * 0.25f);
        workPath.quadTo(cx + r * 0.7f, cy - r * 0.9f + flap, cx + r * 1.65f, cy - r * 0.15f + flap);
        workPath.quadTo(cx + r * 1.0f, cy + r * 0.25f + flap * 0.35f, cx + r * 0.35f, cy + r * 0.25f);
        workPath.lineTo(cx, cy + r * 0.45f);
        workPath.lineTo(cx - r * 0.35f, cy + r * 0.25f);
        workPath.quadTo(cx - r * 1.0f, cy + r * 0.25f + flap * 0.35f, cx - r * 1.65f, cy - r * 0.15f + flap);
        workPath.quadTo(cx - r * 0.7f, cy - r * 0.9f + flap, cx, cy - r * 0.25f);
        workPath.close();
        canvas.drawPath(workPath, paint);
    }

    /** Translucent cute floating Halloween ghost. */
    private void drawCuteGhost(Canvas canvas, float cx, float cy, float r, int alpha, boolean dark) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor((dark ? 0x00F2F2F7 : 0x00636366) | (alpha << 24));
        workPath.reset();
        workPath.moveTo(cx - r * 0.75f, cy + r * 0.85f);
        workPath.lineTo(cx - r * 0.75f, cy - r * 0.1f);
        workPath.cubicTo(cx - r * 0.75f, cy - r * 1.05f, cx + r * 0.75f, cy - r * 1.05f, cx + r * 0.75f, cy - r * 0.1f);
        workPath.lineTo(cx + r * 0.75f, cy + r * 0.85f);
        workPath.quadTo(cx + r * 0.42f, cy + r * 0.55f, cx + r * 0.16f, cy + r * 0.85f);
        workPath.quadTo(cx, cy + r * 0.6f, cx - r * 0.18f, cy + r * 0.85f);
        workPath.quadTo(cx - r * 0.48f, cy + r * 0.55f, cx - r * 0.75f, cy + r * 0.85f);
        workPath.close();
        canvas.drawPath(workPath, paint);

        // Two dark/light tiny eyes
        paint.setColor((dark ? 0x001C1C1E : 0x00FFFFFF) | (Math.min(200, alpha * 2) << 24));
        canvas.drawCircle(cx - r * 0.24f, cy - r * 0.22f, r * 0.13f, paint);
        canvas.drawCircle(cx + r * 0.24f, cy - r * 0.22f, r * 0.13f, paint);
    }

    /** Low-alpha atmospheric corner carved pumpkin with warm flickering amber eyes. */
    private void drawGlowingPumpkin(Canvas canvas, float cx, float cy, float r, float flicker, boolean dark) {
        final int bodyA = dark ? 115 : 95;
        paint.setStyle(Paint.Style.FILL);
        // Subtle ambient lantern halo
        paint.setColor(0x00FF9500 | ((int) ((dark ? 36 : 22) * flicker) << 24));
        canvas.drawCircle(cx, cy, r * 1.75f, paint);

        // Stem
        paint.setColor(0x004A7C3F | (bodyA << 24));
        canvas.drawRoundRect(cx - r * 0.14f, cy - r * 1.08f, cx + r * 0.14f, cy - r * 0.62f, dp(1.5f), dp(1.5f), paint);

        // 3 ribbed pumpkin lobes
        paint.setColor(0x00D96B16 | (bodyA << 24));
        canvas.drawOval(cx - r * 1.05f, cy - r * 0.68f, cx - r * 0.05f, cy + r * 0.75f, paint);
        canvas.drawOval(cx + r * 0.05f, cy - r * 0.68f, cx + r * 1.05f, cy + r * 0.75f, paint);
        paint.setColor(0x00EE8022 | (bodyA << 24));
        canvas.drawOval(cx - r * 0.62f, cy - r * 0.74f, cx + r * 0.62f, cy + r * 0.80f, paint);

        // Flickering glowing triangular eyes + smile
        final int eyeA = (int) ((dark ? 225 : 195) * flicker);
        paint.setColor(0x00FFD166 | (eyeA << 24));
        // Left eye
        workPath.reset();
        workPath.moveTo(cx - r * 0.42f, cy - r * 0.05f);
        workPath.lineTo(cx - r * 0.26f, cy - r * 0.34f);
        workPath.lineTo(cx - r * 0.10f, cy - r * 0.05f);
        workPath.close();
        canvas.drawPath(workPath, paint);
        // Right eye
        workPath.reset();
        workPath.moveTo(cx + r * 0.10f, cy - r * 0.05f);
        workPath.lineTo(cx + r * 0.26f, cy - r * 0.34f);
        workPath.lineTo(cx + r * 0.42f, cy - r * 0.05f);
        workPath.close();
        canvas.drawPath(workPath, paint);
        // Grin arc
        workPath.reset();
        workPath.moveTo(cx - r * 0.46f, cy + r * 0.22f);
        workPath.quadTo(cx, cy + r * 0.56f, cx + r * 0.46f, cy + r * 0.22f);
        workPath.quadTo(cx, cy + r * 0.38f, cx - r * 0.46f, cy + r * 0.22f);
        workPath.close();
        canvas.drawPath(workPath, paint);
    }

    private void drawHangingSpider(Canvas canvas, int w, int h, long now, float dt, boolean dark) {
        spiderYOffset += spiderBounceImpulse * dt * 6.5f;
        spiderBounceImpulse += (-spiderYOffset * 16f - spiderBounceImpulse * 4.2f) * dt;
        final float baseDrop = Math.min(h - dp(12), headerStatusBarPx + dp(28)) + (float) Math.sin(now * 0.0028) * dp(4.2f);
        spiderCurrentDrop = Math.max(headerStatusBarPx + dp(12), baseDrop + spiderYOffset);
        final float swayX = (float) Math.sin(now * 0.0024) * dp(4.5f);
        final float anchorX = spiderAnchorX(w);
        final float sx = anchorX + swayX;
        final float sy = spiderCurrentDrop;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.25f));
        paint.setColor(dark ? 0x77FFFFFF : 0x663C3C43);
        canvas.drawLine(anchorX, 0, sx, sy - dp(5.0f), paint);

        final int bodyColor = dark ? 0xFFE5E5EA : 0xFF2C2C2E;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(bodyColor);
        canvas.drawCircle(sx, sy, dp(6.0f), paint);
        canvas.drawCircle(sx, sy + dp(5.6f), dp(4.0f), paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.45f));
        for (int side = -1; side <= 1; side += 2) {
            for (int leg = 0; leg < 4; leg++) {
                final float ly = sy - dp(2.8f) + leg * dp(2.3f);
                final float wiggle = (float) Math.sin(now * 0.009 + leg + side) * dp(1.1f);
                canvas.drawLine(sx + side * dp(4.5f), ly, sx + side * dp(11.2f), ly - dp(2.0f - leg * 1.2f) + wiggle, paint);
            }
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFF9500);
        canvas.drawCircle(sx - dp(1.6f), sy + dp(6.2f), dp(1.2f), paint);
        canvas.drawCircle(sx + dp(1.6f), sy + dp(6.2f), dp(1.2f), paint);
    }
}
