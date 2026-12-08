package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;

/**
 * Phase 8 #2: Hardware-accelerated iOS 26 + New Year animated backdrop for Year in Review cards.
 * Draws smoothly interpolated festive gradients, floating ambient aurora orbs, 3D liquid-glass
 * crystalline snowflakes, 3D liquid-glass fir trees with glowing golden stars, and multi-layer
 * parallax falling snow behind story cards. Automatically pauses when hidden or detached.
 */
public final class IosgramWrappedWinterView extends View {

    /** 12 distinct iOS 26 New Year palettes {top, mid, bottom, auroraA, auroraB}. */
    private static final int[][] PALETTES = {
        // 0: Hero — Polar Aurora Sapphire & Cyan
        {0xFF071429, 0xFF0E2C54, 0xFF14183B, 0xFF38BDF8, 0xFFA855F7},
        // 1: Top Peers — Festive Ruby & Warm Rose
        {0xFF23091B, 0xFF4A1030, 0xFF1B0E2E, 0xFFFF4D8D, 0xFFFF9F43},
        // 2: Compatibility — Velvet Magenta & Electric Coral
        {0xFF260A29, 0xFF4F1449, 0xFF1B0D33, 0xFFF472B6, 0xFFFB7185},
        // 3: Channels (Own + Favorite) — Deep Ocean Teal & Sky
        {0xFF041826, 0xFF0B3A52, 0xFF0D1B36, 0xFF2DD4BF, 0xFF38BDF8},
        // 4: Chronotype — Midnight Indigo & Starlight
        {0xFF090B24, 0xFF1A1F54, 0xFF0D1D3A, 0xFF818CF8, 0xFF22D3EE},
        // 5: Streaks — Pine Emerald & Northern Mint
        {0xFF041D18, 0xFF0B3B31, 0xFF0B1F33, 0xFF34D399, 0xFF38BDF8},
        // 6: Media — Champagne Gold & Deep Amber Night
        {0xFF1F1407, 0xFF3F260B, 0xFF1A1026, 0xFFFBBF24, 0xFFFF6B6B},
        // 7: Stickers & Emoji — Northern Amethyst & Frost Pink
        {0xFF180A2E, 0xFF35175E, 0xFF12183A, 0xFFC084FC, 0xFFF472B6},
        // 8: Vocabulary & Insights — Glacier Frost & Ice Blue
        {0xFF061B29, 0xFF0F3D57, 0xFF0E1B36, 0xFF67E8F9, 0xFF60A5FA},
        // 9: Year Memory Quiz — Arcade Violet & Mint Spark
        {0xFF140B2E, 0xFF2B1661, 0xFF0C1D3A, 0xFFA78BFA, 0xFF34D399},
        // 10: Next-Year Forecast (2027/2028/…) — Mystic Celestial Blue & Gold
        {0xFF080D29, 0xFF192459, 0xFF221238, 0xFFFDE047, 0xFF818CF8},
        // 11: Summary Poster — New Year Eve Royal Gold & Aurora
        {0xFF0A1026, 0xFF1F1947, 0xFF2A1230, 0xFFFCD34D, 0xFF38BDF8},
    };

    private static final class SnowParticle {
        float x;      // 0..1
        float y;      // 0..1
        float rDp;    // radius in dp
        float speed;  // fraction of height per second
        float drift;  // horizontal sway amplitude
        float phase;
        int alpha;
        int depth;    // 0=far, 1=mid, 2=near
    }

    private static final class LiquidFlake3D {
        float x;
        float y;
        float sizeDp;
        float angle;
        float rotSpeed;
        float bobAmp;
        float bobSpeed;
        float phase;
        float depth;
        int alpha;
    }

    private static final class LiquidTree3D {
        float x;
        float y;
        float sizeDp;
        float tiltDeg;
        float swayAmp;
        float swaySpeed;
        float phase;
        float depth;
        int tint;
    }

    private final SnowParticle[] snow = new SnowParticle[46];
    private final LiquidFlake3D[] flakes = new LiquidFlake3D[5];
    private final LiquidTree3D[] trees = new LiquidTree3D[3];

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint snowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glassFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glassStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path treePath = new Path();
    private final Path starPath = new Path();

    private int fromPalette = 0;
    private int toPalette = 0;
    private float paletteBlend = 1f;
    private float swipeParallax = 0f; // -1..1
    private boolean animating = true;
    private long lastFrameMs;
    private float elapsedSec;

    private int cachedW = -1;
    private int cachedH = -1;
    private int lastC0, lastC1, lastC2;
    private Runnable onFrameCallback;
    private long lastCallbackMs;

    /** Optional throttled hook (~12 fps) so frosted card glass reflects animated gradients & snow. */
    public void setOnFrameCallback(Runnable cb) {
        this.onFrameCallback = cb;
    }

    public IosgramWrappedWinterView(Context context) {
        super(context);
        glassStroke.setStyle(Paint.Style.STROKE);
        glassStroke.setStrokeCap(Paint.Cap.ROUND);
        glassStroke.setStrokeJoin(Paint.Join.ROUND);

        // Deterministic pseudo-random distribution so every frame stays balanced & tasteful
        long seed = 20261231L;
        for (int i = 0; i < snow.length; i++) {
            final SnowParticle p = new SnowParticle();
            seed = nextSeed(seed);
            p.x = frac(seed);
            seed = nextSeed(seed);
            p.y = frac(seed);
            p.depth = i < 20 ? 0 : (i < 38 ? 1 : 2);
            seed = nextSeed(seed);
            final float f = frac(seed);
            if (p.depth == 0) {
                p.rDp = 1.1f + f * 0.9f;
                p.speed = 0.022f + f * 0.014f;
                p.alpha = 44 + (int) (f * 36);
                p.drift = 0.008f;
            } else if (p.depth == 1) {
                p.rDp = 1.8f + f * 1.2f;
                p.speed = 0.038f + f * 0.020f;
                p.alpha = 70 + (int) (f * 42);
                p.drift = 0.015f;
            } else {
                p.rDp = 2.8f + f * 1.6f;
                p.speed = 0.056f + f * 0.028f;
                p.alpha = 88 + (int) (f * 48);
                p.drift = 0.022f;
            }
            seed = nextSeed(seed);
            p.phase = frac(seed) * 6.28318f;
            snow[i] = p;
        }

        // Phase 9 #2: push large 3D crystalline snowflakes strictly to outer corners/margins with soft alpha
        // so they frame the story card gracefully and NEVER overlap or obscure card text/chips.
        final float[][] flakeSpecs = {
            {0.04f, 0.08f, 34f, 6.5f, 7f, 0.55f, 0.0f, 0.85f, 92f},
            {0.96f, 0.11f, 38f, -5.2f, 8f, 0.48f, 1.8f, 0.95f, 96f},
            {0.03f, 0.68f, 28f, 8.0f, 6f, 0.62f, 3.1f, 0.70f, 78f},
            {0.97f, 0.64f, 32f, -7.0f, 7f, 0.52f, 4.5f, 0.80f, 82f},
            {0.05f, 0.36f, 22f, 9.5f, 5f, 0.70f, 2.4f, 0.55f, 64f},
        };
        for (int i = 0; i < flakes.length; i++) {
            final LiquidFlake3D fl = new LiquidFlake3D();
            fl.x = flakeSpecs[i][0];
            fl.y = flakeSpecs[i][1];
            fl.sizeDp = flakeSpecs[i][2];
            fl.rotSpeed = flakeSpecs[i][3];
            fl.bobAmp = flakeSpecs[i][4];
            fl.bobSpeed = flakeSpecs[i][5];
            fl.phase = flakeSpecs[i][6];
            fl.depth = flakeSpecs[i][7];
            fl.alpha = (int) flakeSpecs[i][8];
            fl.angle = i * 27f;
            flakes[i] = fl;
        }

        // Phase 9 #2: tuck 3D fir trees strictly into the outer bottom corners below the card text area
        final float[][] treeSpecs = {
            {0.05f, 0.96f, 62f, -6f, 2.2f, 0.45f, 0.4f, 0.85f},
            {0.95f, 0.95f, 68f, 5f, 2.0f, 0.39f, 2.2f, 0.95f},
            {0.18f, 0.99f, 42f, -2.5f, 1.6f, 0.52f, 4.0f, 0.55f},
        };
        final int[] treeTints = {0xFF5EEAD4, 0xFF7DD3FC, 0xFFA7F3D0};
        for (int i = 0; i < trees.length; i++) {
            final LiquidTree3D tr = new LiquidTree3D();
            tr.x = treeSpecs[i][0];
            tr.y = treeSpecs[i][1];
            tr.sizeDp = treeSpecs[i][2];
            tr.tiltDeg = treeSpecs[i][3];
            tr.swayAmp = treeSpecs[i][4];
            tr.swaySpeed = treeSpecs[i][5];
            tr.phase = treeSpecs[i][6];
            tr.depth = treeSpecs[i][7];
            tr.tint = treeTints[i];
            trees[i] = tr;
        }
        lastFrameMs = SystemClock.uptimeMillis();
    }

    private static long nextSeed(long s) {
        return (s * 6364136223846793005L + 1442695040888963407L);
    }

    private static float frac(long s) {
        return ((s >>> 16) & 0xFFFF) / 65535f;
    }

    public void setPaletteIndex(int index) {
        final int clamped = ((index % PALETTES.length) + PALETTES.length) % PALETTES.length;
        if (clamped == toPalette) return;
        fromPalette = toPalette;
        toPalette = clamped;
        paletteBlend = 0f;
        postInvalidateOnAnimation();
    }

    public void setSwipeParallax(float parallax) {
        this.swipeParallax = Math.max(-1f, Math.min(1f, parallax));
        if (!animating) invalidate();
    }

    public void setAnimating(boolean active) {
        if (this.animating == active) return;
        this.animating = active;
        if (active) {
            lastFrameMs = SystemClock.uptimeMillis();
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        lastFrameMs = SystemClock.uptimeMillis();
        if (animating && getVisibility() == VISIBLE) {
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && animating && getVisibility() == VISIBLE) {
            lastFrameMs = SystemClock.uptimeMillis();
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) return;

        final long now = SystemClock.uptimeMillis();
        final float dt = Math.min(0.05f, Math.max(0f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;
        if (animating) {
            elapsedSec += dt;
            if (paletteBlend < 1f) {
                paletteBlend = Math.min(1f, paletteBlend + dt * 2.4f);
            }
        }

        final int[] pFrom = PALETTES[fromPalette];
        final int[] pTo = PALETTES[toPalette];
        final float ease = paletteBlend * paletteBlend * (3f - 2f * paletteBlend);
        final int c0 = ColorUtils.blendARGB(pFrom[0], pTo[0], ease);
        final int c1 = ColorUtils.blendARGB(pFrom[1], pTo[1], ease);
        final int c2 = ColorUtils.blendARGB(pFrom[2], pTo[2], ease);
        final int aA = ColorUtils.blendARGB(pFrom[3], pTo[3], ease);
        final int aB = ColorUtils.blendARGB(pFrom[4], pTo[4], ease);

        // 1. Deep New Year base gradient
        if (w != cachedW || h != cachedH || c0 != lastC0 || c1 != lastC1 || c2 != lastC2) {
            cachedW = w;
            cachedH = h;
            lastC0 = c0;
            lastC1 = c1;
            lastC2 = c2;
            bgPaint.setShader(new LinearGradient(
                0, 0, w * 0.35f, h,
                new int[]{c0, c1, c2},
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
        }
        canvas.drawRect(0, 0, w, h, bgPaint);

        // 2. Drifting northern-lights aurora orbs
        final float paraPx = swipeParallax * AndroidUtilities.dp(34f);
        drawAuroraOrb(canvas,
            w * (0.22f + 0.08f * (float) Math.sin(elapsedSec * 0.32f)) + paraPx * 0.4f,
            h * (0.18f + 0.05f * (float) Math.cos(elapsedSec * 0.27f)),
            Math.max(w, h) * 0.52f,
            ColorUtils.setAlphaComponent(aA, 92));
        drawAuroraOrb(canvas,
            w * (0.80f + 0.07f * (float) Math.cos(elapsedSec * 0.24f)) + paraPx * 0.6f,
            h * (0.68f + 0.06f * (float) Math.sin(elapsedSec * 0.30f)),
            Math.max(w, h) * 0.50f,
            ColorUtils.setAlphaComponent(aB, 82));
        drawAuroraOrb(canvas,
            w * (0.50f + 0.10f * (float) Math.sin(elapsedSec * 0.19f + 1.4f)) + paraPx * 0.25f,
            h * (0.42f + 0.04f * (float) Math.cos(elapsedSec * 0.21f)),
            Math.max(w, h) * 0.40f,
            ColorUtils.setAlphaComponent(Color.WHITE, 26));

        // 3. Far snow layer
        drawSnowLayer(canvas, w, h, dt, paraPx, 0);

        // 4. Floating 3D liquid-glass fir trees
        for (LiquidTree3D tr : trees) {
            final float sway = (float) Math.sin(elapsedSec * tr.swaySpeed + tr.phase) * tr.swayAmp;
            final float bob = (float) Math.cos(elapsedSec * (tr.swaySpeed * 0.9f) + tr.phase) * AndroidUtilities.dp(6f);
            final float cx = w * tr.x + paraPx * tr.depth;
            final float cy = h * tr.y + bob;
            drawLiquidTree3D(canvas, cx, cy, AndroidUtilities.dp(tr.sizeDp), tr.tiltDeg + sway, tr.tint, aA);
        }

        // 5. Mid snow layer
        drawSnowLayer(canvas, w, h, dt, paraPx, 1);

        // 6. Floating 3D liquid-glass crystalline snowflakes
        for (LiquidFlake3D fl : flakes) {
            if (animating) {
                fl.angle = (fl.angle + fl.rotSpeed * dt) % 360f;
            }
            final float bob = (float) Math.sin(elapsedSec * fl.bobSpeed + fl.phase) * AndroidUtilities.dp(fl.bobAmp);
            final float cx = w * fl.x + paraPx * fl.depth;
            final float cy = h * fl.y + bob;
            drawLiquidFlake3D(canvas, cx, cy, AndroidUtilities.dp(fl.sizeDp), fl.angle, fl.alpha, aA);
        }

        // 7. Near bokeh snow layer
        drawSnowLayer(canvas, w, h, dt, paraPx, 2);

        if (onFrameCallback != null) {
            final long nowCb = SystemClock.uptimeMillis();
            final long minGap = paletteBlend < 1f ? 40L : 110L;
            if (nowCb - lastCallbackMs >= minGap) {
                lastCallbackMs = nowCb;
                post(onFrameCallback);
            }
        }

        if (animating && getVisibility() == VISIBLE && getWindowVisibility() == VISIBLE) {
            postInvalidateOnAnimation();
        }
    }

    private void drawAuroraOrb(Canvas canvas, float cx, float cy, float radius, int color) {
        orbPaint.setShader(new RadialGradient(
            cx, cy, radius,
            new int[]{color, ColorUtils.setAlphaComponent(color, 0)},
            new float[]{0f, 1f},
            Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, orbPaint);
    }

    private void drawSnowLayer(Canvas canvas, int w, int h, float dt, float paraPx, int layer) {
        final float pFactor = layer == 0 ? 0.25f : (layer == 1 ? 0.6f : 1.15f);
        for (SnowParticle p : snow) {
            if (p.depth != layer) continue;
            if (animating) {
                p.y += p.speed * dt;
                if (p.y > 1.04f) {
                    p.y = -0.04f;
                }
            }
            final float sway = (float) Math.sin(elapsedSec * (0.9f + layer * 0.25f) + p.phase) * p.drift;
            final float px = ((p.x + sway) * w + paraPx * pFactor);
            final float wrappedX = ((px % w) + w) % w;
            final float py = p.y * h;
            final float r = AndroidUtilities.dp(p.rDp);
            if (layer == 2) {
                // Soft bokeh radial dot for near snowflakes
                snowPaint.setShader(new RadialGradient(
                    wrappedX, py, r * 1.45f,
                    new int[]{ColorUtils.setAlphaComponent(Color.WHITE, p.alpha), ColorUtils.setAlphaComponent(Color.WHITE, 0)},
                    new float[]{0.15f, 1f},
                    Shader.TileMode.CLAMP));
                canvas.drawCircle(wrappedX, py, r * 1.45f, snowPaint);
                snowPaint.setShader(null);
            } else {
                snowPaint.setShader(null);
                snowPaint.setColor(ColorUtils.setAlphaComponent(Color.WHITE, p.alpha));
                canvas.drawCircle(wrappedX, py, r, snowPaint);
            }
        }
    }

    /** Renders a 3D translucent liquid-glass 6-arm snowflake crystal with halo, body gradient & specular rim. */
    private void drawLiquidFlake3D(Canvas canvas, float cx, float cy, float radius, float angleDeg, int alpha, int tint) {
        canvas.save();
        canvas.translate(cx, cy);

        // Soft ice halo behind crystal
        orbPaint.setShader(new RadialGradient(
            0, 0, radius * 1.35f,
            new int[]{
                ColorUtils.setAlphaComponent(tint, alpha / 3),
                ColorUtils.setAlphaComponent(Color.WHITE, alpha / 6),
                0x00FFFFFF
            },
            new float[]{0f, 0.45f, 1f},
            Shader.TileMode.CLAMP));
        canvas.drawCircle(0, 0, radius * 1.35f, orbPaint);

        canvas.rotate(angleDeg);

        // Subtle 3D drop offset shadow for glass thickness
        final float armW = Math.max(2f, radius * 0.145f);
        glassStroke.setShader(null);
        glassStroke.setColor(ColorUtils.setAlphaComponent(0xFF020617, alpha / 4));
        glassStroke.setStrokeWidth(armW * 1.25f);
        canvas.save();
        canvas.translate(radius * 0.04f, radius * 0.06f);
        drawFlakeSkeleton(canvas, radius, glassStroke);
        canvas.restore();

        // Translucent frosted liquid glass body
        glassStroke.setShader(new LinearGradient(
            -radius, -radius, radius, radius,
            new int[]{
                ColorUtils.setAlphaComponent(Color.WHITE, Math.min(230, (int) (alpha * 0.85f))),
                ColorUtils.setAlphaComponent(tint, Math.min(210, (int) (alpha * 0.60f))),
                ColorUtils.setAlphaComponent(Color.WHITE, Math.min(235, (int) (alpha * 0.90f)))
            },
            new float[]{0f, 0.5f, 1f},
            Shader.TileMode.CLAMP));
        glassStroke.setStrokeWidth(armW);
        drawFlakeSkeleton(canvas, radius, glassStroke);

        // Crisp inner specular highlight
        glassStroke.setShader(null);
        glassStroke.setColor(ColorUtils.setAlphaComponent(Color.WHITE, Math.min(255, alpha)));
        glassStroke.setStrokeWidth(Math.max(1f, armW * 0.34f));
        canvas.save();
        canvas.translate(-radius * 0.018f, -radius * 0.022f);
        drawFlakeSkeleton(canvas, radius * 0.97f, glassStroke);
        canvas.restore();

        // Hexagonal glass core gem
        glassFill.setShader(new RadialGradient(
            -radius * 0.08f, -radius * 0.08f, radius * 0.30f,
            new int[]{
                ColorUtils.setAlphaComponent(Color.WHITE, Math.min(245, alpha + 45)),
                ColorUtils.setAlphaComponent(tint, alpha / 2)
            },
            new float[]{0f, 1f},
            Shader.TileMode.CLAMP));
        canvas.drawCircle(0, 0, radius * 0.22f, glassFill);
        glassFill.setShader(null);

        canvas.restore();
    }

    private void drawFlakeSkeleton(Canvas canvas, float r, Paint paint) {
        for (int i = 0; i < 6; i++) {
            canvas.save();
            canvas.rotate(i * 60f);
            canvas.drawLine(0, 0, 0, -r, paint);
            // Lower branch chevron
            final float y1 = -r * 0.44f;
            final float b1 = r * 0.25f;
            canvas.drawLine(0, y1, -b1 * 0.78f, y1 - b1 * 0.62f, paint);
            canvas.drawLine(0, y1, b1 * 0.78f, y1 - b1 * 0.62f, paint);
            // Upper branch chevron
            final float y2 = -r * 0.74f;
            final float b2 = r * 0.19f;
            canvas.drawLine(0, y2, -b2 * 0.78f, y2 - b2 * 0.62f, paint);
            canvas.drawLine(0, y2, b2 * 0.78f, y2 - b2 * 0.62f, paint);
            canvas.restore();
        }
    }

    /** Renders a 3D rounded liquid-glass layered fir tree with specular rim and golden star topper. */
    private void drawLiquidTree3D(Canvas canvas, float cx, float cy, float h, float rotDeg, int tint, int aurora) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(rotDeg);

        final float w = h * 0.68f;
        // Soft ambient glow behind the tree
        orbPaint.setShader(new RadialGradient(
            0, -h * 0.48f, h * 0.78f,
            new int[]{ColorUtils.setAlphaComponent(tint, 56), 0x00000000},
            new float[]{0f, 1f},
            Shader.TileMode.CLAMP));
        canvas.drawCircle(0, -h * 0.48f, h * 0.78f, orbPaint);

        // 3 layered rounded-cone tiers (bottom -> mid -> top) for 3D liquid glass depth
        final float[][] tiers = {
            {-h * 0.08f, -h * 0.52f, w * 0.56f, 105f},
            {-h * 0.36f, -h * 0.76f, w * 0.44f, 128f},
            {-h * 0.60f, -h * 0.98f, w * 0.31f, 152f},
        };
        for (int i = 0; i < tiers.length; i++) {
            final float baseY = tiers[i][0];
            final float tipY = tiers[i][1];
            final float halfW = tiers[i][2];
            final int alpha = (int) tiers[i][3];

            treePath.reset();
            treePath.moveTo(0, tipY);
            treePath.quadTo(halfW * 0.35f, (tipY + baseY) * 0.52f, halfW, baseY);
            treePath.quadTo(0, baseY + h * 0.075f, -halfW, baseY);
            treePath.quadTo(-halfW * 0.35f, (tipY + baseY) * 0.52f, 0, tipY);
            treePath.close();

            // Liquid glass body gradient (specular left-top -> deep tint right-bottom)
            glassFill.setShader(new LinearGradient(
                -halfW, tipY, halfW, baseY + h * 0.06f,
                new int[]{
                    ColorUtils.setAlphaComponent(Color.WHITE, Math.min(200, alpha + 25)),
                    ColorUtils.setAlphaComponent(tint, alpha),
                    ColorUtils.setAlphaComponent(aurora, alpha / 2)
                },
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
            canvas.drawPath(treePath, glassFill);

            // Specular white rim outline
            glassStroke.setShader(new LinearGradient(
                -halfW, tipY, halfW, baseY,
                new int[]{0xC8FFFFFF, 0x33FFFFFF, 0x80FFFFFF},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
            glassStroke.setStrokeWidth(Math.max(1.2f, h * 0.016f));
            canvas.drawPath(treePath, glassStroke);
        }
        glassFill.setShader(null);
        glassStroke.setShader(null);

        // Glowing golden 4-point star on top
        final float sy = -h * 1.03f;
        final float sr = h * 0.11f;
        orbPaint.setShader(new RadialGradient(
            0, sy, sr * 2.5f,
            new int[]{0x99FDE68A, 0x00FDE68A},
            new float[]{0f, 1f},
            Shader.TileMode.CLAMP));
        canvas.drawCircle(0, sy, sr * 2.5f, orbPaint);

        starPath.reset();
        for (int i = 0; i < 8; i++) {
            final double a = i * Math.PI / 4.0 - Math.PI / 2.0;
            final float rad = (i % 2 == 0) ? sr : sr * 0.34f;
            final float px = (float) (Math.cos(a) * rad);
            final float py = sy + (float) (Math.sin(a) * rad);
            if (i == 0) starPath.moveTo(px, py);
            else starPath.lineTo(px, py);
        }
        starPath.close();
        starPaint.setColor(0xFFFEF08A);
        canvas.drawPath(starPath, starPaint);

        canvas.restore();
    }
}
