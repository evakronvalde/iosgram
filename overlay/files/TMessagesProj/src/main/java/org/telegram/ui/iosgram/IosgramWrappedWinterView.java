package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.PowerManager;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import java.util.Random;

/**
 * Full-bleed atmospheric 3D winter backdrop for iOSgram Wrapped.
 *
 * <p>Combines the classic multi-plane 3D faceted fir forest (11 two-tone 4-tiered trees
 * with snow caps and pulsing warm golden/ice fairy lights), dual smooth Bezier snow hills,
 * soft volumetric aurora/mist radial glows, and 40 tumbling 3D 6-branch dendrite snowflakes
 * with scene-aware tint shifts for Wrapped v3 stories.
 *
 * <p>Zero per-frame allocations; adaptive 48 ms (~20 Hz) / 96 ms (~10 Hz on Power Save)
 * ticker; automatically stops ticking when detached, hidden, or window-invisible.
 */
public final class IosgramWrappedWinterView extends View {

    public static final String SCENE_HERO_FOREST = "hero_forest";
    public static final String SCENE_AIRY_CLOUDS = "airy_clouds";
    public static final String SCENE_FROST_CANVAS = "frost_canvas";
    public static final String SCENE_AURORA_NIGHT = "aurora_night";
    public static final String SCENE_LIGHT_FESTIVE = "light_festive";

    private static final int FLAKE_COUNT = 40;
    private static final long FRAME_INTERVAL_MS = 48L;
    private static final long FRAME_INTERVAL_SAVE_MS = 96L;
    private static final long GLASS_NOTIFY_MS = 96L;

    // 11 3D faceted pine trees across 3 depth planes: {xFrac, baseYFrac, heightFrac, widthFrac, layer, phase}
    private static final float[][] TREES = {
        // Far silhouette plane (layer 0)
        {0.08f, 0.84f, 0.24f, 0.14f, 0, 0.4f},
        {0.27f, 0.83f, 0.27f, 0.15f, 0, 1.5f},
        {0.51f, 0.84f, 0.22f, 0.13f, 0, 2.7f},
        {0.73f, 0.83f, 0.26f, 0.15f, 0, 3.8f},
        {0.93f, 0.84f, 0.23f, 0.14f, 0, 5.1f},
        // Midground plane (layer 1)
        {0.16f, 0.89f, 0.30f, 0.17f, 1, 0.9f},
        {0.42f, 0.90f, 0.28f, 0.16f, 1, 2.2f},
        {0.65f, 0.89f, 0.31f, 0.18f, 1, 3.4f},
        {0.85f, 0.90f, 0.29f, 0.17f, 1, 4.7f},
        // Foreground framing plane (layer 2)
        {0.04f, 0.98f, 0.39f, 0.23f, 2, 1.2f},
        {0.96f, 0.98f, 0.37f, 0.22f, 2, 4.1f},
    };

    private static final int[] DARK_LIT = {0xFF152D43, 0xFF1A3A53, 0xFF214A66};
    private static final int[] DARK_SHADE = {0xFF0B1927, 0xFF0E2133, 0xFF12293D};
    private static final int[] DARK_SNOW = {0x44CBE3F6, 0x80DDEEFB, 0xA8EDF7FF};

    private static final int[] LIGHT_LIT = {0xFFBFD4EA, 0xFFA5C1DF, 0xFF8AAED3};
    private static final int[] LIGHT_SHADE = {0xFFA5BFD9, 0xFF84A7CC, 0xFF698FB8};
    private static final int[] LIGHT_SNOW = {0x88FFFFFF, 0xC8FFFFFF, 0xEAFFFFFF};

    private final Paint skyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowTopPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowMidPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mistPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hillBackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hillFrontPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint treeLitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint treeShadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint snowCapPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fairyGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fairyCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bokehPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint crystalPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path hillBackPath = new Path();
    private final Path hillFrontPath = new Path();
    private final Path triPath = new Path();

    private final float[] fx = new float[FLAKE_COUNT];
    private final float[] fy = new float[FLAKE_COUNT];
    private final float[] fVy = new float[FLAKE_COUNT];
    private final float[] fSizeDp = new float[FLAKE_COUNT];
    private final int[] fLayer = new int[FLAKE_COUNT];
    private final int[] fAlpha = new int[FLAKE_COUNT];
    private final float[] fSwayPhase = new float[FLAKE_COUNT];
    private final float[] fYaw = new float[FLAKE_COUNT];
    private final float[] fPitch = new float[FLAKE_COUNT];
    private final float[] fSpinYaw = new float[FLAKE_COUNT];
    private final float[] fSpinPitch = new float[FLAKE_COUNT];

    private final float[] starX = new float[26];
    private final float[] starY = new float[26];
    private final float[] starR = new float[26];
    private final float[] starPhase = new float[26];

    private boolean darkMode = true;
    private String scene = SCENE_HERO_FOREST;
    private int accentColor = 0xFF3A86FF;
    private float parallax = 0f;
    private int lastW;
    private int lastH;
    private boolean attached;
    private boolean tickerRunning;
    private long lastTickMs;
    private long lastGlassNotifyMs;
    private float elapsedSec;
    private Runnable onFrameRenderedListener;
    private PowerManager powerManager;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            tickerRunning = false;
            if (!shouldAnimate()) return;
            invalidate();
            final long interval = isPowerSave() ? FRAME_INTERVAL_SAVE_MS : FRAME_INTERVAL_MS;
            tickerRunning = true;
            postDelayed(this, interval);
        }
    };

    public IosgramWrappedWinterView(Context context) {
        super(context);
        try {
            powerManager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        } catch (Throwable ignore) {}

        final Random rnd = new Random(20261231L);
        for (int i = 0; i < FLAKE_COUNT; i++) {
            final int layer = (i < 16) ? 0 : (i < 31 ? 1 : 2);
            fLayer[i] = layer;
            fx[i] = rnd.nextFloat();
            fy[i] = rnd.nextFloat();
            if (layer == 0) {
                fVy[i] = 0.012f + rnd.nextFloat() * 0.012f;
                fSizeDp[i] = 1.4f + rnd.nextFloat() * 1.4f;
                fAlpha[i] = 48 + rnd.nextInt(46);
            } else if (layer == 1) {
                fVy[i] = 0.022f + rnd.nextFloat() * 0.018f;
                fSizeDp[i] = 3.2f + rnd.nextFloat() * 2.2f;
                fAlpha[i] = 85 + rnd.nextInt(60);
            } else {
                fVy[i] = 0.036f + rnd.nextFloat() * 0.024f;
                fSizeDp[i] = 5.6f + rnd.nextFloat() * 3.4f;
                fAlpha[i] = 115 + rnd.nextInt(70);
            }
            fSwayPhase[i] = rnd.nextFloat() * 6.283f;
            fYaw[i] = rnd.nextFloat() * 6.283f;
            fPitch[i] = rnd.nextFloat() * 6.283f;
            fSpinYaw[i] = (rnd.nextBoolean() ? 1f : -1f) * (0.42f + rnd.nextFloat() * 0.72f);
            fSpinPitch[i] = (rnd.nextBoolean() ? 1f : -1f) * (0.50f + rnd.nextFloat() * 0.90f);
        }
        for (int i = 0; i < starX.length; i++) {
            starX[i] = rnd.nextFloat();
            starY[i] = 0.05f + rnd.nextFloat() * 0.56f;
            starR[i] = 0.75f + rnd.nextFloat() * 1.15f;
            starPhase[i] = rnd.nextFloat() * 6.283f;
        }
        crystalPaint.setStyle(Paint.Style.STROKE);
        crystalPaint.setStrokeCap(Paint.Cap.ROUND);
        treeLitPaint.setStyle(Paint.Style.FILL);
        treeShadePaint.setStyle(Paint.Style.FILL);
        snowCapPaint.setStyle(Paint.Style.FILL);
    }

    public void setOnFrameRenderedListener(Runnable listener) {
        this.onFrameRenderedListener = listener;
    }

    public void setDarkMode(boolean dark) {
        if (this.darkMode == dark) return;
        this.darkMode = dark;
        if (lastW > 0 && lastH > 0) {
            rebuildShadersAndHills(lastW, lastH);
        }
        invalidate();
    }

    public boolean isDarkMode() {
        return darkMode;
    }

    public void setScene(String sceneName, int accent) {
        final String next = TextUtils.isEmpty(sceneName) ? SCENE_HERO_FOREST : sceneName;
        final int nextAccent = accent == 0 ? 0xFF3A86FF : (accent | 0xFF000000);
        if (next.equals(this.scene) && nextAccent == this.accentColor) return;
        this.scene = next;
        this.accentColor = nextAccent;
        if (lastW > 0 && lastH > 0) {
            rebuildShadersAndHills(lastW, lastH);
        }
        invalidate();
    }

    public void setParallaxOffset(float offset) {
        final float clamped = Math.max(-2f, Math.min(2f, offset));
        if (Math.abs(clamped - this.parallax) < 0.002f) return;
        this.parallax = clamped;
        invalidate();
    }

    public void release() {
        removeCallbacks(ticker);
        tickerRunning = false;
        onFrameRenderedListener = null;
    }


    private boolean isPowerSave() {
        try {
            return powerManager != null && powerManager.isPowerSaveMode();
        } catch (Throwable ignore) {
            return false;
        }
    }

    private boolean shouldAnimate() {
        return attached && isShown() && getWindowVisibility() == VISIBLE;
    }

    private void updateTicker() {
        if (shouldAnimate()) {
            if (!tickerRunning) {
                lastTickMs = SystemClock.uptimeMillis();
                tickerRunning = true;
                postDelayed(ticker, FRAME_INTERVAL_MS);
            }
        } else {
            removeCallbacks(ticker);
            tickerRunning = false;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        updateTicker();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        updateTicker();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateTicker();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateTicker();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        lastW = w;
        lastH = h;
        rebuildShadersAndHills(w, h);
    }

    private void rebuildShadersAndHills(int w, int h) {
        if (w <= 0 || h <= 0) return;
        final float diag = Math.max(w, h);
        final int ac = accentColor;
        final boolean aurora = SCENE_AURORA_NIGHT.equals(scene);
        final boolean festive = SCENE_LIGHT_FESTIVE.equals(scene);
        final boolean frost = SCENE_FROST_CANVAS.equals(scene);

        if (darkMode) {
            final int topC = aurora ? 0xFF060C18 : (festive ? 0xFF0A1120 : 0xFF070E1A);
            final int mid1 = ColorUtils.blendARGB(0xFF0D1D31, ac, aurora ? 0.18f : 0.08f);
            final int mid2 = ColorUtils.blendARGB(0xFF132A3E, ac, frost ? 0.16f : 0.06f);
            skyPaint.setShader(new LinearGradient(
                0, 0, 0, h,
                new int[]{topC, mid1, mid2, 0xFF0A1725},
                new float[]{0f, 0.42f, 0.78f, 1f},
                Shader.TileMode.CLAMP));

            final int gTop1 = ColorUtils.setAlphaComponent(
                aurora ? 0xFF2EC4B6 : (festive ? 0xFFF3CA7E : ColorUtils.blendARGB(0xFF2EC4B6, ac, 0.40f)),
                aurora ? 0x4C : 0x36);
            final int gTop2 = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(0xFF3A86FF, ac, 0.35f),
                0x1E);
            glowTopPaint.setShader(new RadialGradient(
                w * (aurora ? 0.72f : 0.78f), h * 0.16f, diag * 0.62f,
                new int[]{gTop1, gTop2, 0x00000000},
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP));

            final int gMid1 = ColorUtils.setAlphaComponent(
                festive ? 0xFFE9B96E : ColorUtils.blendARGB(0xFF5E8BFF, ac, 0.45f),
                0x28);
            final int gMid2 = ColorUtils.setAlphaComponent(0xFFF4C97D, festive ? 0x22 : 0x14);
            glowMidPaint.setShader(new RadialGradient(
                w * 0.20f, h * 0.54f, diag * 0.58f,
                new int[]{gMid1, gMid2, 0x00000000},
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));

            mistPaint.setShader(new LinearGradient(
                0, h * 0.66f, 0, h * 0.88f,
                new int[]{0x0012283C, ColorUtils.setAlphaComponent(ColorUtils.blendARGB(0xFF8EC5FC, ac, 0.22f), 0x18), 0x000B1724},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));

            hillBackPaint.setShader(new LinearGradient(
                0, h * 0.74f, 0, h,
                new int[]{0xFF12283C, 0xFF0C1B2A},
                null, Shader.TileMode.CLAMP));
            hillFrontPaint.setShader(new LinearGradient(
                0, h * 0.84f, 0, h,
                new int[]{0xFF17324A, 0xFF0B1724},
                null, Shader.TileMode.CLAMP));
        } else {
            final int topC = ColorUtils.blendARGB(0xFFEAF2FC, ac, 0.05f);
            final int mid1 = ColorUtils.blendARGB(0xFFDCE9F8, ac, frost ? 0.08f : 0.04f);
            final int mid2 = ColorUtils.blendARGB(0xFFD0E2F4, festive ? 0xFFF3D7A4 : ac, festive ? 0.14f : 0.05f);
            skyPaint.setShader(new LinearGradient(
                0, 0, 0, h,
                new int[]{topC, mid1, mid2, 0xFFE6EFF9},
                new float[]{0f, 0.42f, 0.78f, 1f},
                Shader.TileMode.CLAMP));

            glowTopPaint.setShader(new RadialGradient(
                w * 0.80f, h * 0.14f, diag * 0.60f,
                new int[]{0x52FFFFFF, ColorUtils.setAlphaComponent(ColorUtils.blendARGB(0xFF8EC5FC, ac, 0.28f), 0x28), 0x00FFFFFF},
                new float[]{0f, 0.50f, 1f},
                Shader.TileMode.CLAMP));

            glowMidPaint.setShader(new RadialGradient(
                w * 0.18f, h * 0.54f, diag * 0.55f,
                new int[]{0x329BD8D0, festive ? 0x26F6D293 : 0x1AF6D293, 0x00FFFFFF},
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));

            mistPaint.setShader(new LinearGradient(
                0, h * 0.66f, 0, h * 0.88f,
                new int[]{0x00FFFFFF, 0x30FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));

            hillBackPaint.setShader(new LinearGradient(
                0, h * 0.74f, 0, h,
                new int[]{0xFFC7D9EE, 0xFFDBE8F6},
                null, Shader.TileMode.CLAMP));
            hillFrontPaint.setShader(new LinearGradient(
                0, h * 0.84f, 0, h,
                new int[]{0xFFD6E5F5, 0xFFEAF2FB},
                null, Shader.TileMode.CLAMP));
        }

        hillBackPath.reset();
        hillBackPath.moveTo(0f, h);
        hillBackPath.lineTo(0f, h * 0.81f);
        hillBackPath.quadTo(w * 0.28f, h * 0.75f, w * 0.56f, h * 0.80f);
        hillBackPath.quadTo(w * 0.82f, h * 0.84f, w, h * 0.77f);
        hillBackPath.lineTo(w, h);
        hillBackPath.close();

        hillFrontPath.reset();
        hillFrontPath.moveTo(0f, h);
        hillFrontPath.lineTo(0f, h * 0.88f);
        hillFrontPath.quadTo(w * 0.24f, h * 0.93f, w * 0.52f, h * 0.87f);
        hillFrontPath.quadTo(w * 0.78f, h * 0.82f, w, h * 0.89f);
        hillFrontPath.lineTo(w, h);
        hillFrontPath.close();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) return;

        final long now = SystemClock.uptimeMillis();
        final float dt = lastTickMs > 0 ? Math.min(0.10f, Math.max(0.008f, (now - lastTickMs) / 1000f)) : 0.016f;
        lastTickMs = now;
        elapsedSec += dt;
        final float t = elapsedSec;
        final float d = getResources().getDisplayMetrics().density;

        // 1. Sky + volumetric aurora/ambient glows (no hard wireframe rings)
        canvas.drawRect(0, 0, w, h, skyPaint);
        canvas.save();
        canvas.translate(-parallax * 10f * d, 0f);
        canvas.drawRect(-24f * d, 0, w + 24f * d, h, glowTopPaint);
        canvas.translate(parallax * 18f * d, 0f);
        canvas.drawRect(-24f * d, 0, w + 24f * d, h, glowMidPaint);
        canvas.restore();

        // 2. Subtle twinkling winter stars in dark mode
        if (darkMode) {
            final float starBoost = SCENE_AURORA_NIGHT.equals(scene) ? 1.25f : 0.85f;
            for (int i = 0; i < starX.length; i++) {
                final float tw = 0.45f + 0.55f * (float) Math.sin(t * 1.4f + starPhase[i]);
                final int a = Math.min(180, Math.round(92f * tw * starBoost));
                starPaint.setColor((a << 24) | 0xE8F3FF);
                canvas.drawCircle(starX[i] * w - parallax * 4f * d, starY[i] * h, starR[i] * d, starPaint);
            }
        }

        final boolean showForest = !SCENE_AIRY_CLOUDS.equals(scene);
        if (showForest) {
            // Far plane
            drawTreeLayer(canvas, w, h, d, t, 0);
            drawSnowLayer(canvas, w, h, d, dt, t, 0);
            canvas.drawRect(0, h * 0.66f, w, h * 0.88f, mistPaint);
            canvas.drawPath(hillBackPath, hillBackPaint);

            // Mid plane
            drawTreeLayer(canvas, w, h, d, t, 1);
            drawSnowLayer(canvas, w, h, d, dt, t, 1);
            canvas.drawPath(hillFrontPath, hillFrontPaint);

            // Foreground plane
            drawTreeLayer(canvas, w, h, d, t, 2);
            drawSnowLayer(canvas, w, h, d, dt, t, 2);
        } else {
            // Airy clouds: gentle layered snow + far horizon trees
            drawSnowLayer(canvas, w, h, d, dt, t, 0);
            canvas.drawRect(0, h * 0.64f, w, h * 0.90f, mistPaint);
            canvas.drawPath(hillBackPath, hillBackPaint);
            drawSnowLayer(canvas, w, h, d, dt, t, 1);
            drawSnowLayer(canvas, w, h, d, dt, t, 2);
        }

        if (onFrameRenderedListener != null && now - lastGlassNotifyMs >= GLASS_NOTIFY_MS) {
            lastGlassNotifyMs = now;
            onFrameRenderedListener.run();
        }
    }

    private void drawTreeLayer(Canvas canvas, int w, int h, float d, float t, int targetLayer) {
        final float pShift = parallax * (targetLayer == 0 ? 6f : (targetLayer == 1 ? 14f : 24f)) * d;
        treeLitPaint.setColor(darkMode ? DARK_LIT[targetLayer] : LIGHT_LIT[targetLayer]);
        treeShadePaint.setColor(darkMode ? DARK_SHADE[targetLayer] : LIGHT_SHADE[targetLayer]);
        snowCapPaint.setColor(darkMode ? DARK_SNOW[targetLayer] : LIGHT_SNOW[targetLayer]);

        for (int i = 0; i < TREES.length; i++) {
            final float[] tr = TREES[i];
            if ((int) tr[4] != targetLayer) continue;
            final float baseX = tr[0] * w - pShift;
            final float baseY = tr[1] * h;
            final float treeH = tr[2] * h;
            final float halfW = tr[3] * w;
            final float phase = tr[5];
            draw3DFirTree(canvas, i, targetLayer, baseX, baseY, treeH, halfW, phase, d, t);
        }
    }

    private void draw3DFirTree(Canvas canvas, int idx, int layer, float baseX, float baseY,
                               float treeH, float treeHalfW, float phase, float d, float t) {
        final float swayAmp = (layer == 0 ? 2.0f : (layer == 1 ? 3.2f : 4.5f)) * d;
        final float sway = (float) Math.sin(t * 0.72f + phase) * swayAmp;
        final int tiers = 4;

        for (int tier = 0; tier < tiers; tier++) {
            final float f0 = tier / (float) tiers;
            final float f1 = (tier + 1.38f) / (tiers + 0.38f);
            final float bottomY = baseY - treeH * (f0 * 0.76f);
            final float apexY = baseY - treeH * Math.min(1f, f1 * 0.96f + 0.04f);
            final float halfW = treeHalfW * (1f - f0 * 0.62f);
            final float tierSway = sway * (0.28f + f1 * 0.72f);
            final float apexX = baseX + tierSway;
            final float ridgeX = baseX + tierSway * 0.42f - halfW * 0.08f;
            final float skirtDrop = (bottomY - apexY) * 0.14f;

            // Left lit facet
            triPath.reset();
            triPath.moveTo(apexX, apexY);
            triPath.lineTo(baseX - halfW + tierSway * 0.3f, bottomY);
            triPath.lineTo(ridgeX, bottomY + skirtDrop);
            triPath.close();
            canvas.drawPath(triPath, treeLitPaint);

            // Right shaded facet
            triPath.reset();
            triPath.moveTo(apexX, apexY);
            triPath.lineTo(ridgeX, bottomY + skirtDrop);
            triPath.lineTo(baseX + halfW + tierSway * 0.3f, bottomY);
            triPath.close();
            canvas.drawPath(triPath, treeShadePaint);

            // Soft snow cap on lit upper edge
            if (layer >= 1) {
                final float snowSpan = 0.34f;
                triPath.reset();
                triPath.moveTo(apexX, apexY);
                triPath.lineTo(
                    apexX + (baseX - halfW + tierSway * 0.3f - apexX) * snowSpan,
                    apexY + (bottomY - apexY) * snowSpan);
                triPath.lineTo(
                    apexX + (ridgeX - apexX) * (snowSpan * 0.85f),
                    apexY + (bottomY + skirtDrop - apexY) * (snowSpan * 0.85f));
                triPath.close();
                canvas.drawPath(triPath, snowCapPaint);
            }
        }

        // Subtle warm golden & ice fairy-light glints on foreground & mid trees
        if (layer >= 1) {
            final int lights = (layer == 2) ? 4 : 2;
            for (int li = 0; li < lights; li++) {
                final float frac = 0.22f + li * (0.58f / lights);
                final float ly = baseY - treeH * frac;
                final float span = treeHalfW * (1f - frac * 0.78f) * 0.55f;
                final float side = ((li + idx) % 2 == 0) ? -0.55f : 0.48f;
                final float lx = baseX + span * side + sway * frac;
                final float pulse = 0.55f + 0.45f * (float) Math.sin(t * 2.1f + idx * 1.7f + li * 2.3f);
                final int glowA = Math.round((darkMode ? 48 : 26) * pulse);
                final int coreA = Math.round((darkMode ? 195 : 135) * pulse);
                final int warmRgb = (li % 2 == 0) ? 0xFFE3A3 : 0x9EE8FF;
                fairyGlowPaint.setColor((glowA << 24) | warmRgb);
                fairyCorePaint.setColor((coreA << 24) | warmRgb);
                canvas.drawCircle(lx, ly, (layer == 2 ? 7.5f : 5.0f) * d, fairyGlowPaint);
                canvas.drawCircle(lx, ly, (layer == 2 ? 1.8f : 1.3f) * d, fairyCorePaint);
            }
        }
    }

    private void drawSnowLayer(Canvas canvas, int w, int h, float d, float dt, float t, int targetLayer) {
        final int baseRgb = darkMode ? 0xF0F7FF : 0x5D84AD;
        final float pShift = parallax * (targetLayer == 0 ? 8f : (targetLayer == 1 ? 16f : 28f)) * d;
        for (int i = 0; i < FLAKE_COUNT; i++) {
            if (fLayer[i] != targetLayer) continue;

            fy[i] += fVy[i] * dt;
            if (fy[i] > 1.05f) fy[i] -= 1.10f;
            fYaw[i] += fSpinYaw[i] * dt;
            fPitch[i] += fSpinPitch[i] * dt;

            final float swayAmp = (targetLayer == 0) ? 0.008f : (targetLayer == 1 ? 0.015f : 0.022f);
            float px = (fx[i] + (float) Math.sin(t * 0.7f + fSwayPhase[i]) * swayAmp) * w - pShift;
            if (px < -20f * d) px += w + 40f * d;
            if (px > w + 20f * d) px -= w + 40f * d;
            final float py = fy[i] * h;
            final float rPx = fSizeDp[i] * d;

            final int alphaBase = darkMode ? fAlpha[i] : Math.round(fAlpha[i] * 0.80f);
            if (targetLayer == 0) {
                bokehPaint.setColor((Math.min(255, alphaBase) << 24) | baseRgb);
                canvas.drawCircle(px, py, rPx, bokehPaint);
                continue;
            }

            final float cosYaw = (float) Math.cos(fYaw[i]);
            final float sinYaw = (float) Math.sin(fYaw[i]);
            final float cosPitch = (float) Math.cos(fPitch[i]);
            final float absTilt = Math.max(0.22f, Math.abs(cosPitch));
            final float glintBoost = (absTilt > 0.88f) ? 1.25f : 1.0f;
            final int alpha = Math.min(255, Math.round(alphaBase * glintBoost));

            if (targetLayer == 2) {
                final int haloAlpha = Math.min(58, alpha / 4);
                bokehPaint.setColor((haloAlpha << 24) | baseRgb);
                canvas.drawCircle(px, py, rPx * 1.15f, bokehPaint);
            }

            crystalPaint.setColor((alpha << 24) | baseRgb);
            crystalPaint.setStrokeWidth((targetLayer == 2 ? 1.35f : 1.0f) * d);

            for (int arm = 0; arm < 3; arm++) {
                final double ang = arm * (Math.PI / 3.0);
                final float lx = (float) Math.cos(ang) * rPx;
                final float ly = (float) Math.sin(ang) * rPx;
                final float rx = lx * cosYaw - ly * sinYaw;
                final float ry = (lx * sinYaw + ly * cosYaw) * absTilt;
                canvas.drawLine(px - rx, py - ry, px + rx, py + ry, crystalPaint);

                if (targetLayer == 2) {
                    final float bx = rx * 0.58f;
                    final float by = ry * 0.58f;
                    final double branchAngA = ang + (Math.PI / 5.5);
                    final float bl = rPx * 0.34f;
                    final float tlxA = (float) Math.cos(branchAngA) * bl;
                    final float tlyA = (float) Math.sin(branchAngA) * bl;
                    final float trxA = tlxA * cosYaw - tlyA * sinYaw;
                    final float tryA = (tlxA * sinYaw + tlyA * cosYaw) * absTilt;
                    canvas.drawLine(px + bx, py + by, px + bx + trxA, py + by + tryA, crystalPaint);
                    canvas.drawLine(px - bx, py - by, px - bx - trxA, py - by - tryA, crystalPaint);
                }
            }
        }
    }
}
