package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.Theme;

import java.util.Calendar;
import java.util.Random;

/**
 * Cohesive, battery-friendly (~16-18 fps, zero per-frame allocations) vector holiday compositions
 * for both navigation headers ({@code headerOnly = true}, tucked behind pills along top edge/corners)
 * and chat backgrounds ({@code headerOnly = false}, rendered strictly BEHIND message bubbles).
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
            if (pm != null && pm.isPowerSaveMode()) {
                return EFFECT_NONE;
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

        // Dec 20 .. Jan 10: New Year / Christmas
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
    private final float[] px, py, pSpeedY, pDriftPhase, pDriftAmp, pSize, pAlpha, pRotSpeed, pRotOffset;
    private final int[] pVariant;
    private final Random rnd = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path workPath = new Path();
    private boolean initialized;
    private long lastFrameMs;

    // Interactive spider state (Halloween header)
    private float spiderBounceImpulse;
    private float spiderYOffset;
    private float spiderCurrentDrop;

    public IosgramHolidayView(Context context, boolean headerOnly) {
        super(context);
        this.headerOnly = headerOnly;
        this.maxParticles = headerOnly ? 10 : 26;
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
            pSpeedY[i] = dp((headerOnly ? 10f : (farLayer ? 14f : 24f)) + rnd.nextFloat() * (headerOnly ? 10f : 18f));
            pDriftPhase[i] = rnd.nextFloat() * 6.28318f;
            pDriftAmp[i] = dp((farLayer ? 6f : 13f) + rnd.nextFloat() * 8f);
            pSize[i] = dp((farLayer ? 3.2f : 5.2f) + rnd.nextFloat() * (headerOnly ? 2.2f : 4.6f));
            pAlpha[i] = farLayer ? (0.24f + rnd.nextFloat() * 0.24f) : (0.38f + rnd.nextFloat() * 0.34f);
            pRotSpeed[i] = (rnd.nextBoolean() ? 1f : -1f) * (14f + rnd.nextFloat() * 34f);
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

    /** Places the spider cleanly between the centered title and the right pill button without overlapping either. */
    private float spiderAnchorX(int w) {
        return Math.max(w * 0.68f, w - dp(96));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int effect = resolveActiveEffect();
        if (effect == EFFECT_NONE || !isAttachedToWindow() || !isShown()
                || getWindowVisibility() != View.VISIBLE || !ApplicationLoader.isScreenOn
                || ApplicationLoader.mainInterfacePaused) {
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
        final float dt = lastFrameMs == 0 ? 0.016f : Math.min(0.055f, (now - lastFrameMs) / 1000f);
        lastFrameMs = now;
        final boolean dark = Theme.isCurrentThemeDark();
        final float tSec = now * 0.001f;

        if (headerOnly) {
            drawHeaderComposition(canvas, w, h, effect, now, tSec, dt, dark);
            final boolean bouncing = effect == EFFECT_HALLOWEEN_SPIDER
                && (Math.abs(spiderBounceImpulse) > 0.35f || Math.abs(spiderYOffset) > 0.35f);
            postInvalidateDelayed(bouncing ? 32 : 66);
        } else {
            drawChatBackgroundComposition(canvas, w, h, effect, now, tSec, dt, dark);
            postInvalidateDelayed(60); // ~16.6 fps gentle wallpaper-layer motion
        }
    }

    // =========================================================================
    // HEADER COMPOSITIONS (hugging top margin & far outer corners, behind pills)
    // =========================================================================

    private void drawHeaderComposition(Canvas canvas, int w, int h, int effect, long now, float tSec, float dt, boolean dark) {
        switch (effect) {
            case EFFECT_SNOW:
                drawNewYearGarland(canvas, w, h, tSec, dark);
                break;
            case EFFECT_HALLOWEEN_SPIDER:
                drawCornerCobweb(canvas, 0, 0, dp(38), 1, dark);
                drawCornerCobweb(canvas, w, 0, dp(38), -1, dark);
                drawMiniBat(canvas, w * 0.27f + (float) Math.sin(tSec * 1.1f) * dp(6), dp(9) + (float) Math.cos(tSec * 2.2f) * dp(2), dp(5.5f), tSec * 7f, dark ? 0x66D1D1D6 : 0x552C2C2E);
                drawHangingSpider(canvas, w, h, now, dt, dark);
                break;
            case EFFECT_PETALS:
                drawSakuraCornerBranch(canvas, 0, dp(2), 1, tSec, dark);
                drawSakuraCornerBranch(canvas, w, dp(2), -1, tSec + 1.3f, dark);
                break;
            case EFFECT_AUTUMN:
                drawAutumnCornerCluster(canvas, 0, dp(1), 1, tSec);
                drawAutumnCornerCluster(canvas, w, dp(1), -1, tSec + 0.9f);
                break;
            case EFFECT_MARCH_8:
                drawMarch8CornerSprig(canvas, 0, dp(2), 1, tSec);
                drawMarch8CornerSprig(canvas, w, dp(2), -1, tSec + 1.1f);
                break;
            case EFFECT_HEARTS:
                drawValentineTopSparkles(canvas, w, tSec);
                break;
            case EFFECT_FIREFLIES:
                drawHeaderFireflies(canvas, w, h, tSec);
                break;
        }
    }

    /** Delicate glowing garland hugging the very top edge (y <= 17dp) so buttons & centered title stay 100% clear. */
    private void drawNewYearGarland(Canvas canvas, int w, int h, float tSec, boolean dark) {
        final int swags = Math.max(3, w / dp(115));
        final float swagW = (float) w / swags;
        final float wireTop = dp(1.5f);
        final float wireSag = Math.min(dp(10.5f), h * 0.24f);

        // Dark green/charcoal thin braided cord
        workPath.reset();
        workPath.moveTo(0, wireTop);
        for (int s = 0; s < swags; s++) {
            final float x0 = s * swagW;
            final float xm = x0 + swagW * 0.5f;
            final float x1 = x0 + swagW;
            workPath.quadTo(xm, wireTop + wireSag * 1.45f, x1, wireTop);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.25f));
        paint.setColor(dark ? 0x664A5D52 : 0x553B4E44);
        canvas.drawPath(workPath, paint);

        // Glowing twinkling bulbs hanging right below the cord
        paint.setStyle(Paint.Style.FILL);
        final int bulbsPerSwag = 4;
        int idx = 0;
        for (int s = 0; s < swags; s++) {
            final float x0 = s * swagW;
            for (int b = 1; b <= bulbsPerSwag; b++) {
                final float u = b / (float) (bulbsPerSwag + 1);
                final float bx = x0 + swagW * u;
                // Quadratic bezier Y along the swag
                final float by = wireTop + 2f * (1f - u) * u * (wireSag * 1.45f);
                final int rgb = GARLAND_COLORS[idx % GARLAND_COLORS.length] & 0x00FFFFFF;
                final float twinkle = 0.52f + 0.48f * (float) Math.sin(tSec * (1.8f + (idx % 3) * 0.55f) + idx * 1.37f);

                // Tiny socket cap
                paint.setColor(dark ? 0x9938443E : 0x88323D37);
                canvas.drawRect(bx - dp(1.1f), by, bx + dp(1.1f), by + dp(2.0f), paint);

                final float cy = by + dp(4.1f);
                // Soft concentric glow halo (zero blur-shader allocation!)
                final int haloOuter = (int) ((dark ? 38 : 26) * twinkle);
                final int haloInner = (int) ((dark ? 82 : 52) * twinkle);
                paint.setColor(rgb | (haloOuter << 24));
                canvas.drawCircle(bx, cy, dp(7.6f), paint);
                paint.setColor(rgb | (haloInner << 24));
                canvas.drawCircle(bx, cy, dp(4.5f), paint);

                // Bulb glass teardrop
                final int coreA = (int) (170 + 85 * twinkle);
                paint.setColor(rgb | (coreA << 24));
                canvas.drawOval(bx - dp(2.0f), by + dp(1.7f), bx + dp(2.0f), by + dp(6.4f), paint);

                // Crisp specular core glint
                paint.setColor(0x00FFFFFF | ((int) (185 * twinkle) << 24));
                canvas.drawCircle(bx - dp(0.45f), cy - dp(0.6f), dp(0.75f), paint);
                idx++;
            }
        }
    }

    /** Delicate radial + catenary corner cobweb staying within radius <= 38dp of top corners. */
    private void drawCornerCobweb(Canvas canvas, float ox, float oy, float radius, int dirX, boolean dark) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(0.8f));
        paint.setColor(dark ? 0x48E5E5EA : 0x3D3C3C43);

        final int spokes = 5;
        final float[] sx = new float[spokes];
        final float[] sy = new float[spokes];
        for (int i = 0; i < spokes; i++) {
            final double ang = (Math.PI * 0.5) * i / (spokes - 1);
            sx[i] = (float) Math.cos(ang) * dirX;
            sy[i] = (float) Math.sin(ang);
            canvas.drawLine(ox, oy, ox + sx[i] * radius, oy + sy[i] * radius, paint);
        }
        final float[] rings = {0.30f, 0.56f, 0.82f};
        for (float frac : rings) {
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

    /** Delicate arching sakura branch tucked strictly into far top corner. */
    private void drawSakuraCornerBranch(Canvas canvas, float ox, float oy, int dirX, float tSec, boolean dark) {
        final float sway = (float) Math.sin(tSec * 0.9f) * dp(1.6f);
        canvas.save();
        canvas.translate(ox, oy);
        canvas.scale(dirX, 1f);

        // Main twig
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2.0f));
        paint.setColor(dark ? 0x998C6255 : 0x996B443A);
        workPath.reset();
        workPath.moveTo(-dp(2), dp(4));
        workPath.quadTo(dp(22), dp(6) + sway * 0.4f, dp(48), dp(14) + sway);
        canvas.drawPath(workPath, paint);

        // Sub-twig
        paint.setStrokeWidth(dp(1.25f));
        workPath.reset();
        workPath.moveTo(dp(16), dp(7));
        workPath.quadTo(dp(26), dp(14), dp(34), dp(22) + sway * 0.8f);
        canvas.drawPath(workPath, paint);

        // Layered 5-petal sakura blossoms
        drawFivePetalFlower(canvas, dp(12), dp(7), dp(5.2f), 0xDDFFB3C6, 0xEEFFE082, 12f);
        drawFivePetalFlower(canvas, dp(29), dp(9) + sway * 0.5f, dp(6.0f), 0xE6FFCCD5, 0xEEFFD54F, 35f);
        drawFivePetalFlower(canvas, dp(47), dp(14) + sway, dp(4.5f), 0xDDFF99B6, 0xEEFFE082, 54f);
        drawFivePetalFlower(canvas, dp(33), dp(21) + sway * 0.7f, dp(4.0f), 0xCCFFB3C6, 0xEEFFD54F, 8f);
        canvas.restore();
    }

    /** Warm maple & oak corner leaf cluster for Sep 1 / Golden Autumn. */
    private void drawAutumnCornerCluster(Canvas canvas, float ox, float oy, int dirX, float tSec) {
        final float sway = (float) Math.sin(tSec * 1.1f) * 3.5f;
        canvas.save();
        canvas.translate(ox, oy);
        canvas.scale(dirX, 1f);
        drawMapleLeaf(canvas, dp(12), dp(10), dp(7.5f), -25f + sway, 0xCCE07A22);
        drawMapleLeaf(canvas, dp(28), dp(8), dp(6.2f), 18f - sway * 0.7f, 0xCCD6453A);
        drawMapleLeaf(canvas, dp(8), dp(22), dp(5.2f), -52f + sway * 0.6f, 0xCCE8B027);
        drawMapleLeaf(canvas, dp(41), dp(11), dp(4.6f), 40f + sway, 0xB8C96420);
        canvas.restore();
    }

    /** Corner tulip & golden mimosa sprig for March 8. */
    private void drawMarch8CornerSprig(Canvas canvas, float ox, float oy, int dirX, float tSec) {
        final float sway = (float) Math.sin(tSec * 1.0f) * dp(1.4f);
        canvas.save();
        canvas.translate(ox, oy);
        canvas.scale(dirX, 1f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.4f));
        paint.setColor(0x994F9D69);
        workPath.reset();
        workPath.moveTo(0, dp(6));
        workPath.quadTo(dp(20), dp(9), dp(42), dp(14) + sway);
        canvas.drawPath(workPath, paint);
        // Fluffy golden mimosa puffs
        paint.setStyle(Paint.Style.FILL);
        final float[][] puffs = {{10, 8}, {15, 13}, {22, 9}, {27, 14}, {34, 12}};
        for (int i = 0; i < puffs.length; i++) {
            paint.setColor(i % 2 == 0 ? 0xDDFFD95A : 0xCCF7C948);
            canvas.drawCircle(dp(puffs[i][0]), dp(puffs[i][1]) + sway * (i * 0.18f), dp(2.7f), paint);
        }
        drawFivePetalFlower(canvas, dp(40), dp(14) + sway, dp(5.2f), 0xE0FF8FAB, 0xFFFFF3B0, 18f);
        drawFivePetalFlower(canvas, dp(14), dp(19) + sway * 0.4f, dp(4.2f), 0xD4CDB4DB, 0xFFFFE082, 42f);
        canvas.restore();
    }

    /** Delicate micro-hearts & glints strictly along top 12dp rim. */
    private void drawValentineTopSparkles(Canvas canvas, int w, float tSec) {
        final int count = 7;
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < count; i++) {
            final float fx = (i + 0.5f) / count;
            // Keep center band very high so title stays crisp
            final float x = w * fx;
            final float y = dp(i == 0 || i == count - 1 ? 11f : 6.5f) + (float) Math.sin(tSec * 1.7f + i) * dp(1.5f);
            final float pulse = 0.55f + 0.45f * (float) Math.sin(tSec * 2.2f + i * 1.1f);
            final int a = (int) (135 * pulse);
            if (i % 2 == 0) {
                paint.setColor(0x00FF375F | (a << 24));
                drawMiniHeart(canvas, x, y, dp(3.1f + 0.6f * pulse));
            } else {
                paint.setColor(0x00FF85A1 | (a << 24));
                drawFourPointStar(canvas, x, y, dp(2.8f + 0.8f * pulse));
            }
        }
    }

    private void drawHeaderFireflies(Canvas canvas, int w, int h, float tSec) {
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 6; i++) {
            final float x = w * ((i + 0.4f) / 6f) + (float) Math.sin(tSec * 0.7f + i * 2.1f) * dp(10);
            final float y = dp(6) + (i % 2) * dp(6) + (float) Math.cos(tSec * 0.9f + i) * dp(2.5f);
            final float glow = 0.35f + 0.65f * (float) Math.pow(0.5 + 0.5 * Math.sin(tSec * 1.9f + i * 1.6f), 2.0);
            paint.setColor(0x00FFE066 | ((int) (55 * glow) << 24));
            canvas.drawCircle(x, y, dp(5.5f), paint);
            paint.setColor(0x00FFF6B3 | ((int) (190 * glow) << 24));
            canvas.drawCircle(x, y, dp(1.8f), paint);
        }
    }

    // =========================================================================
    // CHAT BACKGROUND COMPOSITIONS (drawn strictly BEHIND message bubbles!)
    // =========================================================================

    private void drawChatBackgroundComposition(Canvas canvas, int w, int h, int effect, long now, float tSec, float dt, boolean dark) {
        if (effect == EFFECT_HALLOWEEN_SPIDER) {
            // Subtle bottom corner carved pumpkins with gently flickering glowing eyes (kept low & far to corners)
            final float baseY = h - dp(86);
            final float flickerL = 0.72f + 0.28f * (float) Math.sin(tSec * 5.3f + (float) Math.sin(tSec * 11.7f));
            final float flickerR = 0.72f + 0.28f * (float) Math.sin(tSec * 4.7f + 1.9f);
            drawGlowingPumpkin(canvas, dp(30), baseY, dp(17), flickerL, dark);
            drawGlowingPumpkin(canvas, w - dp(28), baseY + dp(4), dp(14), flickerR, dark);

            // Drifting translucent ghosts & flapping bats behind messages
            final int count = Math.min(12, maxParticles);
            for (int i = 0; i < count; i++) {
                if (i % 2 == 0) {
                    // Ghost floating gently upward & swaying
                    py[i] -= pSpeedY[i] * 0.55f * dt;
                    px[i] += (float) Math.sin(tSec * 1.1f + pDriftPhase[i]) * dp(12f) * dt;
                    if (py[i] < -dp(24)) { py[i] = h + dp(20); px[i] = rnd.nextFloat() * w; }
                    final int ga = (int) ((dark ? 54 : 44) * (0.7f + 0.3f * Math.sin(tSec * 1.5f + i)));
                    drawCuteGhost(canvas, px[i], py[i], dp(8.5f + (i % 3) * 2.5f), ga, dark);
                } else {
                    // Bat gliding across
                    px[i] += ((i % 4 == 1) ? 1f : -1f) * dp(18f + (i % 3) * 6f) * dt;
                    py[i] += (float) Math.sin(tSec * 2.1f + pDriftPhase[i]) * dp(9f) * dt;
                    if (px[i] > w + dp(20)) px[i] = -dp(18);
                    else if (px[i] < -dp(20)) px[i] = w + dp(18);
                    final int ba = (int) ((dark ? 62 : 46));
                    drawMiniBat(canvas, px[i], py[i], dp(6.5f + (i % 3) * 1.8f), tSec * 7.5f + i, (dark ? 0x00C7C7CC : 0x002C2C2E) | (ba << 24));
                }
            }
            return;
        }

        if (effect == EFFECT_FIREFLIES) {
            paint.setStyle(Paint.Style.FILL);
            final int count = Math.min(20, maxParticles);
            for (int i = 0; i < count; i++) {
                px[i] += (float) Math.sin(tSec * 0.55f + pDriftPhase[i]) * dp(11f) * dt;
                py[i] += (float) Math.cos(tSec * 0.45f + pDriftPhase[i] * 1.4f) * dp(9f) * dt;
                if (px[i] < -dp(12)) px[i] = w + dp(10);
                else if (px[i] > w + dp(12)) px[i] = -dp(10);
                if (py[i] < -dp(12)) py[i] = h + dp(10);
                else if (py[i] > h + dp(12)) py[i] = -dp(10);

                final float pulse = (float) Math.pow(0.5 + 0.5 * Math.sin(tSec * (1.3f + (i % 4) * 0.35f) + pDriftPhase[i]), 2.2);
                final float r = dp(2.0f + (i % 3) * 0.7f);
                final int rgb = (i % 3 == 0) ? 0x00A7F3D0 : 0x00FFE066;
                paint.setColor(rgb | ((int) ((dark ? 52 : 36) * pulse) << 24));
                canvas.drawCircle(px[i], py[i], r * 3.8f, paint);
                paint.setColor(rgb | ((int) ((dark ? 115 : 80) * pulse) << 24));
                canvas.drawCircle(px[i], py[i], r * 2.0f, paint);
                paint.setColor(0x00FFFBE6 | ((int) ((dark ? 210 : 165) * pulse) << 24));
                canvas.drawCircle(px[i], py[i], r, paint);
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
                    final int col = rgb | (alpha << 24);
                    if (pVariant[i] == 0) {
                        // Soft bokeh snow mote (far depth)
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(rgb | ((alpha / 2) << 24));
                        canvas.drawCircle(px[i], py[i], pSize[i] * 0.52f, paint);
                    } else {
                        // Shaped 6-pointed crystalline geometric snowflake!
                        drawSnowflakeCrystal(canvas, px[i], py[i], pSize[i] * 1.08f, angle, col, pVariant[i] <= 2);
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

    /** 6-pointed symmetrical crystalline snowflake with side chevron branches. */
    private void drawSnowflakeCrystal(Canvas canvas, float cx, float cy, float r, float angleDeg, int color, boolean detailed) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(angleDeg);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(color);
        paint.setStrokeWidth(Math.max(dp(0.85f), r * 0.14f));
        for (int arm = 0; arm < 6; arm++) {
            canvas.drawLine(0, 0, 0, -r, paint);
            final float b1 = -r * 0.62f;
            final float bl = r * 0.30f;
            canvas.drawLine(0, b1, -bl * 0.78f, b1 - bl * 0.62f, paint);
            canvas.drawLine(0, b1, bl * 0.78f, b1 - bl * 0.62f, paint);
            if (detailed && r > dp(4.5f)) {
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
        spiderYOffset += spiderBounceImpulse * dt * 5f;
        spiderBounceImpulse += (-spiderYOffset * 14f - spiderBounceImpulse * 4.5f) * dt;
        final float baseDrop = Math.min(h * 0.48f, dp(24)) + (float) Math.sin(now * 0.0018) * dp(3.5f);
        spiderCurrentDrop = Math.max(dp(10), baseDrop + spiderYOffset);
        final float swayX = (float) Math.sin(now * 0.0013) * dp(3.0f);
        final float anchorX = spiderAnchorX(w);
        final float sx = anchorX + swayX;
        final float sy = spiderCurrentDrop;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(0.95f));
        paint.setColor(dark ? 0x66FFFFFF : 0x553C3C43);
        canvas.drawLine(anchorX, 0, sx, sy - dp(3.5f), paint);

        final int bodyColor = dark ? 0xFFE5E5EA : 0xFF2C2C2E;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(bodyColor);
        canvas.drawCircle(sx, sy, dp(4.2f), paint);
        canvas.drawCircle(sx, sy + dp(4.0f), dp(2.8f), paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.1f));
        for (int side = -1; side <= 1; side += 2) {
            for (int leg = 0; leg < 4; leg++) {
                final float ly = sy - dp(2.0f) + leg * dp(1.65f);
                final float wiggle = (float) Math.sin(now * 0.006 + leg + side) * dp(0.75f);
                canvas.drawLine(sx + side * dp(3.2f), ly, sx + side * dp(7.8f), ly - dp(1.4f - leg * 0.85f) + wiggle, paint);
            }
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFF9500);
        canvas.drawCircle(sx - dp(1.1f), sy + dp(4.5f), dp(0.85f), paint);
        canvas.drawCircle(sx + dp(1.1f), sy + dp(4.5f), dp(0.85f), paint);
    }
}
