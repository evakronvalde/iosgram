package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/**
 * Airy iOS 26 3D Winter Forest &amp; Crystalline Snowflakes backdrop for {@link IosgramWrappedSheet}.
 *
 * <p>Renders three atmospheric depth planes of 3D two-tone shaded evergreen fir trees (ёлочки)
 * with snow-dusted boughs and warm fairy-light glints along the horizon, plus 3D tumbling
 * 6-branched ice crystals projected with pitch/yaw foreshortening. Designed specifically to pair
 * with Telegram's live {@code GlassSourceRenderNode} frosted glass cards (zero per-frame allocations).
 */
public final class IosgramWrappedWinterView extends View {

    private static final int FLAKE_COUNT = 40;
    private static final int TREE_COUNT = 11;
    private static final long FRAME_DELAY_MS = 42L;
    private static final long FRAME_DELAY_THERMAL_MS = 84L;

    // 3D snowflake state (0 = far, 1 = mid crystal, 2 = near 3D dendrite)
    private final int[] fLayer = new int[FLAKE_COUNT];
    private final float[] fx = new float[FLAKE_COUNT];
    private final float[] fy = new float[FLAKE_COUNT];
    private final float[] fSizeDp = new float[FLAKE_COUNT];
    private final float[] fVy = new float[FLAKE_COUNT];
    private final float[] fSwayPhase = new float[FLAKE_COUNT];
    private final float[] fYaw = new float[FLAKE_COUNT];
    private final float[] fPitch = new float[FLAKE_COUNT];
    private final float[] fSpinYaw = new float[FLAKE_COUNT];
    private final float[] fSpinPitch = new float[FLAKE_COUNT];
    private final int[] fAlpha = new int[FLAKE_COUNT];

    // 3D fir tree definitions (sorted back-to-front: layer 0 = far, 1 = mid, 2 = foreground)
    private final int[] tLayer = {0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2};
    private final float[] tx = {0.08f, 0.31f, 0.64f, 0.89f, 0.18f, 0.47f, 0.76f, 0.96f, 0.05f, 0.37f, 0.84f};
    private final float[] tHeightFrac = {0.14f, 0.16f, 0.15f, 0.13f, 0.20f, 0.22f, 0.19f, 0.18f, 0.27f, 0.24f, 0.28f};
    private final float[] tWidthRatio = {0.50f, 0.48f, 0.52f, 0.50f, 0.52f, 0.50f, 0.54f, 0.50f, 0.54f, 0.52f, 0.55f};
    private final float[] tPhase = {0.2f, 1.4f, 2.7f, 4.1f, 0.8f, 2.2f, 3.6f, 5.0f, 1.1f, 3.0f, 4.7f};

    private final Paint skyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowTopPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowMidPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hillBackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hillFrontPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint treeLitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint treeShadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint snowCapPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trunkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fairyGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fairyCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint crystalPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bokehPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path hillBackPath = new Path();
    private final Path hillFrontPath = new Path();
    private final Path triPath = new Path();

    private boolean darkMode = true;
    private int lastW;
    private int lastH;
    private long lastTickMs;
    private long lastGlassNotifyMs;
    private Runnable onFrameRenderedListener;

    private PowerManager powerManager;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow() || getVisibility() != VISIBLE) return;
            invalidate();
            long delay = FRAME_DELAY_MS;
            try {
                if (powerManager == null) {
                    powerManager = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
                }
                if (powerManager != null) {
                    if (powerManager.isPowerSaveMode()) {
                        delay = FRAME_DELAY_THERMAL_MS;
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                            && powerManager.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_LIGHT) {
                        delay = FRAME_DELAY_THERMAL_MS;
                    }
                }
            } catch (Throwable ignore) {}
            postDelayed(this, delay);
        }
    };

    public IosgramWrappedWinterView(Context context) {
        super(context);
        final Random rnd = new Random(20261226L);
        for (int i = 0; i < FLAKE_COUNT; i++) {
            final int layer = (i < 16) ? 0 : (i < 30 ? 1 : 2);
            fLayer[i] = layer;
            fx[i] = rnd.nextFloat();
            fy[i] = rnd.nextFloat();
            if (layer == 0) {
                fSizeDp[i] = 1.6f + rnd.nextFloat() * 1.6f;
                fVy[i] = 0.012f + rnd.nextFloat() * 0.014f;
                fAlpha[i] = 55 + rnd.nextInt(55);
            } else if (layer == 1) {
                fSizeDp[i] = 4.2f + rnd.nextFloat() * 2.8f;
                fVy[i] = 0.018f + rnd.nextFloat() * 0.018f;
                fAlpha[i] = 95 + rnd.nextInt(70);
            } else {
                fSizeDp[i] = 7.5f + rnd.nextFloat() * 4.5f;
                fVy[i] = 0.024f + rnd.nextFloat() * 0.020f;
                fAlpha[i] = 115 + rnd.nextInt(75);
            }
            fSwayPhase[i] = rnd.nextFloat() * 6.283f;
            fYaw[i] = rnd.nextFloat() * 6.283f;
            fPitch[i] = rnd.nextFloat() * 6.283f;
            fSpinYaw[i] = (rnd.nextBoolean() ? 1f : -1f) * (0.45f + rnd.nextFloat() * 0.75f);
            fSpinPitch[i] = (rnd.nextBoolean() ? 1f : -1f) * (0.55f + rnd.nextFloat() * 0.95f);
        }
        crystalPaint.setStyle(Paint.Style.STROKE);
        crystalPaint.setStrokeCap(Paint.Cap.ROUND);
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

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        lastTickMs = SystemClock.uptimeMillis();
        removeCallbacks(ticker);
        post(ticker);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(ticker);
        super.onDetachedFromWindow();
    }

    private void rebuildShadersAndHills(int w, int h) {
        if (w <= 0 || h <= 0) return;
        if (darkMode) {
            skyPaint.setShader(new LinearGradient(
                0, 0, 0, h,
                new int[]{0xFF070E1A, 0xFF0D1D31, 0xFF132A3E, 0xFF0B1826},
                new float[]{0f, 0.42f, 0.78f, 1f},
                Shader.TileMode.CLAMP));
            glowTopPaint.setShader(new RadialGradient(
                w * 0.78f, h * 0.16f, Math.max(w, h) * 0.62f,
                new int[]{0x382EC4B6, 0x1E3A86FF, 0x00000000},
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP));
            glowMidPaint.setShader(new RadialGradient(
                w * 0.20f, h * 0.56f, Math.max(w, h) * 0.58f,
                new int[]{0x285E8BFF, 0x16F4C97D, 0x00000000},
                new float[]{0f, 0.52f, 1f},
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
            skyPaint.setShader(new LinearGradient(
                0, 0, 0, h,
                new int[]{0xFFEAF2FC, 0xFFDCE9F8, 0xFFD0E2F4, 0xFFE6EFF9},
                new float[]{0f, 0.42f, 0.78f, 1f},
                Shader.TileMode.CLAMP));
            glowTopPaint.setShader(new RadialGradient(
                w * 0.80f, h * 0.14f, Math.max(w, h) * 0.60f,
                new int[]{0x44FFFFFF, 0x268EC5FC, 0x00FFFFFF},
                new float[]{0f, 0.50f, 1f},
                Shader.TileMode.CLAMP));
            glowMidPaint.setShader(new RadialGradient(
                w * 0.18f, h * 0.55f, Math.max(w, h) * 0.55f,
                new int[]{0x2E9BD8D0, 0x1AF6D293, 0x00FFFFFF},
                new float[]{0f, 0.52f, 1f},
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
        hillFrontPath.quadTo(w * 0.34f, h * 0.92f, w * 0.66f, h * 0.86f);
        hillFrontPath.quadTo(w * 0.86f, h * 0.83f, w, h * 0.89f);
        hillFrontPath.lineTo(w, h);
        hillFrontPath.close();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;
        if (w != lastW || h != lastH) {
            lastW = w;
            lastH = h;
            rebuildShadersAndHills(w, h);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) return;

        final long now = SystemClock.uptimeMillis();
        final float dt = Math.min(0.07f, Math.max(0.005f, (now - lastTickMs) / 1000f));
        lastTickMs = now;
        final float t = now / 1000f;
        final float d = getResources().getDisplayMetrics().density;

        // 1. Atmospheric winter sky & aurora glow
        canvas.drawRect(0, 0, w, h, skyPaint);
        canvas.drawRect(0, 0, w, h, glowTopPaint);
        canvas.drawRect(0, 0, w, h, glowMidPaint);

        // 2. Far snow particles (behind distant pines)
        drawSnowLayer(canvas, w, h, d, dt, t, 0);

        // 3. Distant snow ridge + far & mid 3D fir trees
        canvas.drawPath(hillBackPath, hillBackPaint);
        for (int i = 0; i < TREE_COUNT; i++) {
            if (tLayer[i] <= 1) {
                draw3DFirTree(canvas, w, h, d, t, i);
            }
        }

        // 4. Mid-plane 3D crystalline snowflakes
        drawSnowLayer(canvas, w, h, d, dt, t, 1);

        // 5. Foreground snowy hill + foreground 3D fir trees with warm fairy lights
        canvas.drawPath(hillFrontPath, hillFrontPaint);
        for (int i = 0; i < TREE_COUNT; i++) {
            if (tLayer[i] == 2) {
                draw3DFirTree(canvas, w, h, d, t, i);
            }
        }

        // 6. Foreground macro 3D tumbling ice crystals
        drawSnowLayer(canvas, w, h, d, dt, t, 2);

        if (onFrameRenderedListener != null && (now - lastGlassNotifyMs) >= 90L) {
            lastGlassNotifyMs = now;
            onFrameRenderedListener.run();
        }
    }

    /**
     * Draws a 3D faceted evergreen fir tree (ёлочка) with left/right directional cone shading,
     * snow-dusted bough tips, and subtle warm fairy-light glints on foreground trees.
     */
    private void draw3DFirTree(Canvas canvas, int w, int h, float d, float t, int idx) {
        final int layer = tLayer[idx];
        final float baseLineFrac = (layer == 0) ? 0.82f : (layer == 1 ? 0.89f : 0.97f);
        final float baseX = tx[idx] * w;
        final float baseY = h * baseLineFrac;
        final float treeH = h * tHeightFrac[idx];
        final float treeHalfW = treeH * tWidthRatio[idx] * 0.5f;
        final float sway = (float) Math.sin(t * 0.85f + tPhase[idx]) * (1.2f + layer * 1.1f) * d;

        final int litColor;
        final int shadeColor;
        final int snowColor;
        if (darkMode) {
            if (layer == 0) {
                litColor = 0x881A3B4C;
                shadeColor = 0x88102634;
                snowColor = 0x33D8ECFF;
            } else if (layer == 1) {
                litColor = 0xCC1D4A4F;
                shadeColor = 0xCC112E35;
                snowColor = 0x55E2F1FF;
            } else {
                litColor = 0xEE225A58;
                shadeColor = 0xEE123539;
                snowColor = 0x78EDF6FF;
            }
        } else {
            if (layer == 0) {
                litColor = 0x707CA4BE;
                shadeColor = 0x70628BA8;
                snowColor = 0x88FFFFFF;
            } else if (layer == 1) {
                litColor = 0xB84A7F8C;
                shadeColor = 0xB8356372;
                snowColor = 0xAAFFFFFF;
            } else {
                litColor = 0xE6346C73;
                shadeColor = 0xE6224C54;
                snowColor = 0xCCFFFFFF;
            }
        }

        // Subtle trunk on mid/foreground trees
        if (layer >= 1) {
            trunkPaint.setColor(darkMode ? 0xAA1A1614 : 0x884A3E37);
            final float tw = Math.max(2f * d, treeHalfW * 0.13f);
            canvas.drawRect(baseX - tw, baseY - treeH * 0.08f, baseX + tw, baseY + 2f * d, trunkPaint);
        }

        treeLitPaint.setColor(litColor);
        treeShadePaint.setColor(shadeColor);
        snowCapPaint.setColor(snowColor);

        // 4 tiered 3D bough cones from bottom to crown
        final int tiers = 4;
        for (int tier = 0; tier < tiers; tier++) {
            final float progress = tier / (float) tiers; // 0 = bottom, 0.75 = top
            final float tierSway = sway * (0.25f + 0.75f * progress);
            final float bottomY = baseY - treeH * (progress * 0.74f);
            final float apexY = baseY - treeH * (0.34f + progress * 0.66f);
            final float halfW = treeHalfW * (1.0f - progress * 0.62f);
            final float apexX = baseX + tierSway;
            final float ridgeX = baseX + tierSway * 0.55f - halfW * 0.06f;
            final float skirtDrop = halfW * 0.14f;

            // Left sunlit/moonlit 3D facet
            triPath.reset();
            triPath.moveTo(apexX, apexY);
            triPath.lineTo(baseX - halfW + tierSway * 0.3f, bottomY);
            triPath.lineTo(ridgeX, bottomY + skirtDrop);
            triPath.close();
            canvas.drawPath(triPath, treeLitPaint);

            // Right shaded 3D facet
            triPath.reset();
            triPath.moveTo(apexX, apexY);
            triPath.lineTo(ridgeX, bottomY + skirtDrop);
            triPath.lineTo(baseX + halfW + tierSway * 0.3f, bottomY);
            triPath.close();
            canvas.drawPath(triPath, treeShadePaint);

            // Soft snow cap along upper lit slope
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

        // Subtle warm golden fairy-light glints on foreground & mid trees
        if (layer >= 1) {
            final int lights = (layer == 2) ? 4 : 2;
            for (int li = 0; li < lights; li++) {
                final float frac = 0.22f + li * (0.58f / lights);
                final float ly = baseY - treeH * frac;
                final float span = treeHalfW * (1f - frac * 0.78f) * 0.55f;
                final float side = ((li + idx) % 2 == 0) ? -0.55f : 0.48f;
                final float lx = baseX + span * side + sway * frac;
                final float pulse = 0.55f + 0.45f * (float) Math.sin(t * 2.1f + idx * 1.7f + li * 2.3f);
                final int glowA = Math.round((darkMode ? 48 : 28) * pulse);
                final int coreA = Math.round((darkMode ? 195 : 140) * pulse);
                final int warmRgb = (li % 2 == 0) ? 0xFFE3A3 : 0x9EE8FF;
                fairyGlowPaint.setColor((glowA << 24) | warmRgb);
                fairyCorePaint.setColor((coreA << 24) | warmRgb);
                canvas.drawCircle(lx, ly, (layer == 2 ? 7.5f : 5.0f) * d, fairyGlowPaint);
                canvas.drawCircle(lx, ly, (layer == 2 ? 1.8f : 1.3f) * d, fairyCorePaint);
            }
        }
    }

    /**
     * Draws 3D perspective crystalline snowflakes for the requested depth plane.
     */
    private void drawSnowLayer(Canvas canvas, int w, int h, float d, float dt, float t, int targetLayer) {
        final int baseRgb = darkMode ? 0xF0F7FF : 0x5D84AD;
        for (int i = 0; i < FLAKE_COUNT; i++) {
            if (fLayer[i] != targetLayer) continue;

            fy[i] += fVy[i] * dt;
            if (fy[i] > 1.05f) {
                fy[i] -= 1.10f;
            }
            fYaw[i] += fSpinYaw[i] * dt;
            fPitch[i] += fSpinPitch[i] * dt;

            final float swayAmp = (targetLayer == 0) ? 0.008f : (targetLayer == 1 ? 0.015f : 0.022f);
            float px = (fx[i] + (float) Math.sin(t * 0.7f + fSwayPhase[i]) * swayAmp) * w;
            if (px < -20f * d) px += w + 40f * d;
            if (px > w + 20f * d) px -= w + 40f * d;
            final float py = fy[i] * h;
            final float rPx = fSizeDp[i] * d;

            final int alphaBase = darkMode ? fAlpha[i] : Math.round(fAlpha[i] * 0.82f);
            if (targetLayer == 0) {
                bokehPaint.setColor((Math.min(255, alphaBase) << 24) | baseRgb);
                canvas.drawCircle(px, py, rPx, bokehPaint);
                continue;
            }

            // 3D rotation projection of a 6-pointed dendrite crystal lying in its local XY plane:
            // rotated by yaw in-plane and tilted in 3D by pitch (foreshortening Y by cosPitch).
            final float cosYaw = (float) Math.cos(fYaw[i]);
            final float sinYaw = (float) Math.sin(fYaw[i]);
            final float cosPitch = (float) Math.cos(fPitch[i]);
            final float absTilt = Math.max(0.22f, Math.abs(cosPitch));
            final float glintBoost = (absTilt > 0.88f) ? 1.25f : 1.0f;
            final int alpha = Math.min(255, Math.round(alphaBase * glintBoost));

            // Soft 3D depth-of-field halo behind foreground crystals
            if (targetLayer == 2) {
                final int haloAlpha = Math.min(60, alpha / 4);
                bokehPaint.setColor((haloAlpha << 24) | baseRgb);
                canvas.drawCircle(px, py, rPx * 1.15f, bokehPaint);
            }

            crystalPaint.setColor((alpha << 24) | baseRgb);
            crystalPaint.setStrokeWidth((targetLayer == 2 ? 1.35f : 1.0f) * d);

            // 3 diameters = 6 symmetric crystal arms at 0, 60, 120 degrees
            for (int arm = 0; arm < 3; arm++) {
                final double ang = arm * (Math.PI / 3.0);
                final float lx = (float) Math.cos(ang) * rPx;
                final float ly = (float) Math.sin(ang) * rPx;

                // Rotate in crystal plane by yaw, then foreshorten Y by 3D pitch
                final float rx = lx * cosYaw - ly * sinYaw;
                final float ry = (lx * sinYaw + ly * cosYaw) * absTilt;

                canvas.drawLine(px - rx, py - ry, px + rx, py + ry, crystalPaint);

                // Side dendrite V-twigs at 58% radius on both ends for macro 3D snowflakes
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
