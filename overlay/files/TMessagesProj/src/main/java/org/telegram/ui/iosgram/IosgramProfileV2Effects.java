package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.DisplayCutout;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Random;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LiteMode;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_stars.TL_starGiftUnique;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.blur3.drawable.GlassRim;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.ios.IosFonts;

public final class IosgramProfileV2Effects {
    private static final float CANONICAL_AVATAR_RADIUS = 50.0f;
    private static final float CANONICAL_AVATAR_START_Y = 123.0f;
    private static final float NECK_JOIN_START = 0.299f;
    private static final float CANONICAL_ISLAND_BOTTOM = 37.0f;
    private static final float CANONICAL_AVATAR_END_Y = 23.0f;
    private static final float[][] SUCTION_NECK_TABLE = {new float[]{NECK_JOIN_START, CANONICAL_ISLAND_BOTTOM, 5.6f, CANONICAL_ISLAND_BOTTOM, 8.5f, 44.3f, GlassRim.LIGHT_TOP, 46.6f}, new float[]{0.3125f, CANONICAL_ISLAND_BOTTOM, 11.4f, CANONICAL_ISLAND_BOTTOM, 17.6f, 41.3f, 15.1f, 48.6f}, new float[]{0.325f, CANONICAL_ISLAND_BOTTOM, 17.4f, CANONICAL_ISLAND_BOTTOM, 22.8f, 39.2f, 20.9f, 49.5f}, new float[]{0.35f, CANONICAL_ISLAND_BOTTOM, CANONICAL_AVATAR_END_Y, CANONICAL_ISLAND_BOTTOM, 28.4f, 39.4f, 27.6f, 50.4f}, new float[]{0.375f, CANONICAL_ISLAND_BOTTOM, 28.4f, CANONICAL_ISLAND_BOTTOM, 31.6f, 40.9f, 31.8f, 50.8f}, new float[]{0.4f, CANONICAL_ISLAND_BOTTOM, 33.1f, CANONICAL_ISLAND_BOTTOM, 33.5f, 41.2f, 34.4f, 50.9f}, new float[]{0.425f, CANONICAL_ISLAND_BOTTOM, CANONICAL_ISLAND_BOTTOM, CANONICAL_ISLAND_BOTTOM, 34.5f, 41.6f, 36.1f, 50.6f}, new float[]{0.45f, CANONICAL_ISLAND_BOTTOM, 41.0f, CANONICAL_ISLAND_BOTTOM, 34.8f, 42.1f, CANONICAL_ISLAND_BOTTOM, 50.1f}, new float[]{0.475f, CANONICAL_ISLAND_BOTTOM, 43.0f, CANONICAL_ISLAND_BOTTOM, 35.4f, 42.6f, 37.2f, 49.1f}, new float[]{0.5f, CANONICAL_ISLAND_BOTTOM, 44.7f, CANONICAL_ISLAND_BOTTOM, 34.9f, 42.2f, CANONICAL_ISLAND_BOTTOM, 48.1f}, new float[]{0.55f, CANONICAL_ISLAND_BOTTOM, 46.2f, CANONICAL_ISLAND_BOTTOM, 33.6f, 41.4f, 35.2f, 45.4f}, new float[]{0.6f, CANONICAL_ISLAND_BOTTOM, 45.7f, CANONICAL_ISLAND_BOTTOM, 33.4f, 42.1f, 32.1f, 42.3f}, new float[]{0.65f, CANONICAL_ISLAND_BOTTOM, 46.2f, CANONICAL_ISLAND_BOTTOM, 30.8f, 41.6f, 28.5f, 39.0f}, new float[]{0.7f, CANONICAL_ISLAND_BOTTOM, 44.7f, CANONICAL_ISLAND_BOTTOM, 28.0f, 41.2f, 24.5f, 35.4f}, new float[]{0.75f, CANONICAL_ISLAND_BOTTOM, 42.1f, CANONICAL_ISLAND_BOTTOM, 26.8f, 40.2f, 20.6f, 31.6f}, new float[]{0.8f, CANONICAL_ISLAND_BOTTOM, 40.9f, CANONICAL_ISLAND_BOTTOM, 25.0f, 38.5f, 16.5f, 27.7f}, new float[]{0.9f, CANONICAL_ISLAND_BOTTOM, 38.4f, CANONICAL_ISLAND_BOTTOM, 20.4f, 37.6f, 8.5f, 19.8f}, new float[]{1.0f, CANONICAL_ISLAND_BOTTOM, 37.2f, CANONICAL_ISLAND_BOTTOM, 16.0f, CANONICAL_ISLAND_BOTTOM, GlassRim.LIGHT_TOP, 11.9f}};
    public interface OnOrbitGiftClickListener {
        void onGiftClick(TL_stars.SavedStarGift savedStarGift);
    }

    public static float UtilitiesClamp01(float f) {
        if (f < GlassRim.LIGHT_TOP) {
            return GlassRim.LIGHT_TOP;
        }
        if (f > 1.0f) {
            return 1.0f;
        }
        return f;
    }

    public static float headerColorCollapsePresence(float f) {
        if (f <= 0.4f) {
            return 1.0f;
        }
        if (f >= 0.9f) {
            return GlassRim.LIGHT_TOP;
        }
        float f2 = (f - 0.4f) / 0.5f;
        return 1.0f - ((f2 * f2) * (3.0f - (f2 * 2.0f)));
    }

    /**
     * Telegram-iOS ProfileHeaderColorLatch: the header colour stays on while presence is above the return
     * threshold, and only leaves once it drops under the leave threshold (hysteresis 0.62 / 0.50).
     */
    public static final class ProfileHeaderColorLatch {
        private static final float LEAVE = 0.50f;
        private static final float RETURN = 0.62f;
        private boolean on;

        public boolean update(float presence) {
            if (on) {
                if (presence <= LEAVE) {
                    on = false;
                }
            } else if (presence > RETURN) {
                on = true;
            }
            return on;
        }

        public boolean isOn() {
            return on;
        }

        public void reset(boolean z) {
            on = z;
        }
    }

    /**
     * Exact port of LokiRng (submodules/Utils/LokiRng/Sources/LokiRng.mm): a combined Tausworthe generator whose
     * state is a float in [0, 1). The profile header pattern uses LokiRng(123, 0, 0) and 0.7 + next() * 0.3 per
     * icon, so icon sizes are stable per index across devices.
     */
    public static final class LokiRng {
        private float seed;

        private static int tausStep(int z, int s1, int s2, int s3, int m) {
            final int b = ((z << s1) ^ z) >>> s2;
            return ((z & m) << s3) ^ b;
        }

        private static int mix(int seed) {
            final int z1 = tausStep(seed, 13, 19, 12, 429496729);
            final int z2 = tausStep(seed, 2, 25, 4, -8);
            final int z3 = tausStep(seed, 3, 11, 17, 429496280);
            final int z4 = (1664525 * seed) + 1013904223;
            return z1 ^ z2 ^ z3 ^ z4;
        }

        public LokiRng(long seed0, long seed1, long seed2) {
            final int s = (int) (seed0 * 1099087573L);
            final int seedb = (int) (seed1 * 1099087573L);
            final int seedc = (int) (seed2 * 1099087573L);
            int r1 = mix(s) ^ seedb;
            r1 = mix(r1) ^ seedc;
            this.seed = unsignedFloat(mix(r1)) * 2.3283064365387e-10f;
        }

        /** Returns the previous state, in [0, 1). */
        public float next() {
            final int hashed = (int) (this.seed * 1099087573.0f);
            final float old = this.seed;
            this.seed = unsignedFloat(mix(hashed)) * 2.3283064365387e-10f;
            return old;
        }

        /** C converts the uint32 result to float; Java ints are signed, so reinterpret as unsigned first. */
        private static float unsignedFloat(int value) {
            return (float) (value & 0xFFFFFFFFL);
        }
    }

    /** The 30 pre-computed LokiRng(123, 0, 0) icon scales (0.7 + next() * 0.3), ring-major, 5 rings x 6 icons. */
    private static final float[] PATTERN_ICON_SCALES = {
        0.9594f, 0.7199f, 0.9538f, 0.7504f, 0.9689f, 0.8753f,
        0.7976f, 0.7811f, 0.7886f, 0.9653f, 0.7322f, 0.7034f,
        0.7207f, 0.7289f, 0.7760f, 0.7186f, 0.8675f, 0.7168f,
        0.8709f, 0.9330f, 0.8217f, 0.7189f, 0.8572f, 0.9218f,
        0.8031f, 0.7038f, 0.8853f, 0.7805f, 0.7620f, 0.8747f
    };

    public static float patternIconScale(int i) {
        if (i < 0 || i >= PATTERN_ICON_SCALES.length) {
            return PATTERN_ICON_SCALES[i % PATTERN_ICON_SCALES.length];
        }
        return PATTERN_ICON_SCALES[i];
    }

    /** ProfileHeaderPatternLayout: 5 rings x 6 icons, odd rings rotated half a step, 22dp first gap + 28dp step. */
    public static final int PATTERN_RINGS = 5;
    public static final int PATTERN_ICONS_PER_RING = 6;
    public static final float PATTERN_FIRST_GAP_DP = 22.0f;
    public static final float PATTERN_STEP_DP = 28.0f;
    public static final float PATTERN_ICON_SIZE_DP = 26.0f;
    public static final float PATTERN_ICON_ALPHA = 0.8f;
    public static final float PATTERN_FADE_ALPHA = 0.6f;
    public static final float PATTERN_COLLAPSED_DISTANCE_DP = 20.0f;
    /** Ellipse 380 x 254 dp (327 dp with a collectible tint plus the action-button band). */
    public static final float PATTERN_ELLIPSE_W_DP = 380.0f;

    public static float patternEllipseHeightDP(boolean collectible, boolean reservesButtonsBand) {
        return collectible && reservesButtonsBand ? 327.0f : 254.0f;
    }

    /**
     * ProfileHeaderPatternView `closing` animation: cubic bezier (0.6, 0, 0.4, 1) over fraction = suction * 1.6,
     * icons sliding inward by up to PATTERN_COLLAPSED_DISTANCE_DP and fading out.
     */
    public static float patternClosingProgress(float suction) {
        return UtilitiesClamp01(UtilitiesClamp01(suction) * 1.6f);
    }

    public static float cubicBezier0604(float t) {
        // Solve x(u) = t for cubic-bezier(0.6, 0, 0.4, 1) then return y(u); 8 Newton steps is exact enough at 60fps.
        float u = t;
        for (int i = 0; i < 8; i++) {
            final float x = bezierAxis(u, 0.6f, 0.4f);
            final float dx = bezierAxisDerivative(u, 0.6f, 0.4f);
            if (Math.abs(dx) < 1e-5f) {
                break;
            }
            u -= (x - t) / dx;
            u = UtilitiesClamp01(u);
        }
        return bezierAxis(u, 0.0f, 1.0f);
    }

    private static float bezierAxis(float u, float p1, float p2) {
        final float inv = 1.0f - u;
        return 3.0f * inv * inv * u * p1 + 3.0f * inv * u * u * p2 + u * u * u;
    }

    private static float bezierAxisDerivative(float u, float p1, float p2) {
        final float inv = 1.0f - u;
        return 3.0f * inv * inv * p1 + 6.0f * inv * u * (p2 - p1) + 3.0f * u * u * (1.0f - p2);
    }

    /**
     * ProfileBackdrop `blackOverlay`: a pattern drawn over a profileColor gradient is darkened with
     * c &lt;= 0.5 ? 0 : 2c - 1 applied to each channel of the overlay colour.
     */
    public static int blackOverlayColor(int color) {
        final float r = Color.red(color) / 255.0f;
        final float g = Color.green(color) / 255.0f;
        final float b = Color.blue(color) / 255.0f;
        return Color.rgb(
            Math.round(255.0f * (r <= 0.5f ? 0.0f : 2.0f * r - 1.0f)),
            Math.round(255.0f * (g <= 0.5f ? 0.0f : 2.0f * g - 1.0f)),
            Math.round(255.0f * (b <= 0.5f ? 0.0f : 2.0f * b - 1.0f)));
    }

    /**
     * ProfileGradient: top = center * 0.915 at 0, mid = mix(top, edge, 0.75) at 306dp, bottom = edge at 437dp.
     * Returns the 3 resolved colors; use gradientStops() for the matching positions.
     */
    public static int[] profileGradientColors(int centerColor, int edgeColor) {
        final int top = dimColor(centerColor, 0.915f);
        final int mid = ColorUtils.blendARGB(top, edgeColor, 0.75f);
        return new int[]{top, mid, edgeColor | 0xFF000000};
    }

    /** Exact ProfileGradient.color(atY:): top <= 0, linear to mid at midY, to bottom at edgeY, clamped below. */
    public static int profileGradientColorAt(int[] grad, float y, float midY, float edgeY) {
        if (y <= 0f) {
            return grad[0];
        } else if (y <= midY) {
            return ColorUtils.blendARGB(grad[0], grad[1], UtilitiesClamp01(y / Math.max(1f, midY)));
        } else if (y <= edgeY) {
            return ColorUtils.blendARGB(grad[1], grad[2], UtilitiesClamp01((y - midY) / Math.max(1f, edgeY - midY)));
        }
        return grad[2];
    }

    /**
     * Port of ProfileCardStyle.swift: computes overlay-darkened / lifted card fill and WCAG-readable label colour
     * over a coloured backdrop edge. Returns {@code [cardColor, labelColor, separatorColor]}.
     */
    public static int[] computeProfileCardColors(int edgeColor) {
        final double[] lab = new double[3];
        ColorUtils.colorToLAB(edgeColor | 0xFF000000, lab);
        final float lightness = (float) lab[0];
        final float depth = 0.6f;
        final float darken;
        final float shade;
        final float lift;
        if (lightness < 26.0f) {
            darken = 0f;
            shade = 0f;
            lift = 0.06f;
        } else {
            final float x = UtilitiesClamp01((lightness - 52.0f) / (66.0f - 52.0f));
            final float t = x * x * (3.0f - 2.0f * x);
            darken = 0.2f * depth;
            shade = (0.1f + 0.08f * t) * depth;
            lift = 0f;
        }
        final int overlaid = overlayBlend(edgeColor, Color.BLACK, darken);
        final int shaded = ColorUtils.blendARGB(overlaid, Color.BLACK, shade);
        final int card = ColorUtils.blendARGB(shaded, Color.WHITE, lift) | 0xFF000000;
        final int soft = overlayBlend(overlayBlend(card, Color.WHITE, 1.0f), Color.WHITE, 0.5f);
        int label = soft;
        final float[] hsv = new float[3];
        for (float k = 0f; k < 0.7f; k += 0.02f) {
            Color.colorToHSV(label, hsv);
            if (hsv[1] <= 0.30f && ColorUtils.calculateContrast(label, card) >= 3.5) {
                break;
            }
            label = ColorUtils.blendARGB(soft, Color.WHITE, k + 0.02f);
        }
        return new int[]{card, label | 0xFF000000, ColorUtils.setAlphaComponent(Color.WHITE, 38)};
    }

    private static int overlayBlend(int base, int blend, float amount) {
        if (amount <= 0f) return base | 0xFF000000;
        final int r = overlayChannel(Color.red(base), Color.red(blend), amount);
        final int g = overlayChannel(Color.green(base), Color.green(blend), amount);
        final int b = overlayChannel(Color.blue(base), Color.blue(blend), amount);
        return Color.rgb(r, g, b);
    }

    private static int overlayChannel(int bInt, int sInt, float amount) {
        final float b = bInt / 255f;
        final float s = sInt / 255f;
        final float o = b < 0.5f ? (2f * b * s) : (1f - 2f * (1f - b) * (1f - s));
        return Math.max(0, Math.min(255, Math.round((b + (o - b) * amount) * 255f)));
    }

    /**
     * Extracts a harmonious two-stop {@code [center, edge]} header palette from an avatar bitmap.
     * Safe to invoke off the UI thread; handles dark, bright, monochrome, and vivid photos gracefully
     * while preserving white-text legibility (CIELAB lightness clamped for readable contrast).
     */
    public static boolean extractAvatarPalette(Bitmap source, boolean darkTheme, int[] outCenterEdge) {
        if (source == null || source.isRecycled() || outCenterEdge == null || outCenterEdge.length < 2) {
            return false;
        }
        final int w = source.getWidth();
        final int h = source.getHeight();
        if (w <= 0 || h <= 0) {
            return false;
        }
        final int stepX = Math.max(1, w / 24);
        final int stepY = Math.max(1, h / 24);
        final float[] hsv = new float[3];
        final float[] hueWeight = new float[24];
        final float[] hueSin = new float[24];
        final float[] hueCos = new float[24];
        final float[] hueSat = new float[24];
        final float[] hueVal = new float[24];
        double totalWeight = 0;
        double sumR = 0, sumG = 0, sumB = 0;
        int samples = 0;

        for (int y = 0; y < h; y += stepY) {
            // Favour the upper/middle subject region slightly over extreme bottom corners.
            final float wy = (y < h * 0.78f) ? 1.0f : 0.75f;
            for (int x = 0; x < w; x += stepX) {
                final int px = source.getPixel(x, y);
                if (Color.alpha(px) < 160) {
                    continue;
                }
                sumR += Color.red(px);
                sumG += Color.green(px);
                sumB += Color.blue(px);
                samples++;
                Color.colorToHSV(px, hsv);
                final float s = hsv[1];
                final float v = hsv[2];
                // Skip near-black, near-white, and muddy neutral pixels for the accent bucket.
                if (s < 0.14f || v < 0.12f || (v > 0.94f && s < 0.24f)) {
                    continue;
                }
                final float weight = wy * (0.25f + s * 1.45f) * (0.35f + 0.65f * (1f - Math.abs(v - 0.56f)));
                final int bin = ((int) (hsv[0] / 15f)) % 24;
                final double rad = Math.toRadians(hsv[0]);
                hueWeight[bin] += weight;
                hueSin[bin] += (float) Math.sin(rad) * weight;
                hueCos[bin] += (float) Math.cos(rad) * weight;
                hueSat[bin] += s * weight;
                hueVal[bin] += v * weight;
                totalWeight += weight;
            }
        }
        if (samples == 0) {
            return false;
        }
        final float baseHue;
        final float baseSat;
        final float baseVal;
        if (totalWeight > 0.5) {
            int bestBin = 0;
            float bestScore = -1f;
            for (int i = 0; i < 24; i++) {
                // Smooth with immediate neighbours to avoid bin-boundary jitter.
                final float score = hueWeight[i] + 0.45f * (hueWeight[(i + 23) % 24] + hueWeight[(i + 1) % 24]);
                if (score > bestScore) {
                    bestScore = score;
                    bestBin = i;
                }
            }
            float wSum = 0f, sSum = 0f, cSum = 0f, satSum = 0f, valSum = 0f;
            for (int d = -1; d <= 1; d++) {
                final int idx = (bestBin + d + 24) % 24;
                final float k = d == 0 ? 1f : 0.45f;
                wSum += hueWeight[idx] * k;
                sSum += hueSin[idx] * k;
                cSum += hueCos[idx] * k;
                satSum += hueSat[idx] * k;
                valSum += hueVal[idx] * k;
            }
            float hDeg = (float) Math.toDegrees(Math.atan2(sSum, cSum));
            if (hDeg < 0f) hDeg += 360f;
            baseHue = hDeg;
            baseSat = satSum / Math.max(0.001f, wSum);
            baseVal = valSum / Math.max(0.001f, wSum);
        } else {
            // Monochrome or very low-saturation portrait: calm refined slate tone.
            final int avg = Color.rgb((int) (sumR / samples), (int) (sumG / samples), (int) (sumB / samples));
            Color.colorToHSV(avg, hsv);
            baseHue = hsv[1] > 0.04f ? hsv[0] : 214f;
            baseSat = Math.min(0.18f, Math.max(0.06f, hsv[1]));
            baseVal = hsv[2];
        }

        // Keep white header text & glass controls crisp (yellow/cyan hues dimmed slightly more).
        final boolean brightHue = (baseHue >= 42f && baseHue <= 92f) || (baseHue >= 160f && baseHue <= 198f);
        final float sat = UtilitiesClamp01(Math.max(0.16f, Math.min(darkTheme ? 0.62f : 0.68f, baseSat * 0.92f)));
        final float maxV = darkTheme ? (brightHue ? 0.44f : 0.50f) : (brightHue ? 0.56f : 0.66f);
        final float minV = darkTheme ? 0.24f : 0.36f;
        final float v = Math.max(minV, Math.min(maxV, baseVal * (darkTheme ? 0.68f : 0.86f)));
        final float edgeHue = (baseHue + (baseHue < 180f ? 8f : -8f) + 360f) % 360f;
        int center = Color.HSVToColor(new float[]{baseHue, sat * 0.92f, Math.min(0.76f, v * 1.14f)}) | 0xFF000000;
        int edge = Color.HSVToColor(new float[]{edgeHue, Math.min(0.80f, sat * 1.08f), Math.max(0.16f, v * 0.78f)}) | 0xFF000000;

        // Guarantee at least 3.6:1 contrast against pure white for the header top & edge stops.
        for (int i = 0; i < 6 && ColorUtils.calculateContrast(Color.WHITE, center) < 3.6; i++) {
            center = ColorUtils.blendARGB(center, Color.BLACK, 0.14f);
            edge = ColorUtils.blendARGB(edge, Color.BLACK, 0.10f);
        }
        outCenterEdge[0] = center;
        outCenterEdge[1] = edge;
        return true;
    }

    // Shared API 33+ AGSL RuntimeShader for ProfileGiftDrop.metal (body + front glass drop)
    private static Object giftDropRuntimeShader;
    private static boolean giftDropShaderTried;
    private static final Paint giftDropShaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /**
     * Draws one pass (body or front glass) of {@code ios_profile_gift_drop.agsl} on Android 13+.
     * Returns {@code false} if the shader is unavailable so callers fall back to cached Canvas gradients.
     */
    public static boolean drawGiftDropShader(
            Canvas canvas, float cx, float cy, float radius,
            float time, float wobble, float dim, float held, float glow, float alpha,
            boolean frontPass, int tintColor) {
        if (Build.VERSION.SDK_INT < 33 || radius < 2f || alpha <= 0.01f) {
            return false;
        }
        if (!giftDropShaderTried) {
            giftDropShaderTried = true;
            try (java.io.InputStream is = org.telegram.messenger.ApplicationLoader.applicationContext
                    .getResources().openRawResource(org.telegram.messenger.R.raw.ios_profile_gift_drop)) {
                final java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                final byte[] buf = new byte[1024];
                int n;
                while ((n = is.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                }
                giftDropRuntimeShader = new android.graphics.RuntimeShader(bos.toString("UTF-8"));
            } catch (Throwable ignore) {
                giftDropRuntimeShader = null;
            }
        }
        if (!(giftDropRuntimeShader instanceof android.graphics.RuntimeShader)) {
            return false;
        }
        try {
            final android.graphics.RuntimeShader sh = (android.graphics.RuntimeShader) giftDropRuntimeShader;
            sh.setFloatUniform("uCenter", cx, cy);
            sh.setFloatUniform("uRadius", radius);
            sh.setFloatUniform("uTime", time);
            sh.setFloatUniform("uWobble", wobble);
            sh.setFloatUniform("uDim", UtilitiesClamp01(dim));
            sh.setFloatUniform("uHeld", UtilitiesClamp01(held));
            sh.setFloatUniform("uGlow", UtilitiesClamp01(glow));
            sh.setFloatUniform("uAlpha", UtilitiesClamp01(alpha));
            sh.setFloatUniform("uPass", frontPass ? 1.0f : 0.0f);
            sh.setFloatUniform("uTint",
                Color.red(tintColor) / 255f,
                Color.green(tintColor) / 255f,
                Color.blue(tintColor) / 255f);
            giftDropShaderPaint.setShader(sh);
            giftDropShaderPaint.setAlpha(255);
            final float pad = frontPass ? radius * 0.14f + 4f : radius * 0.65f + 12f;
            canvas.drawRect(cx - radius - pad, cy - radius - pad, cx + radius + pad, cy + radius + pad, giftDropShaderPaint);
            giftDropShaderPaint.setShader(null);
            return true;
        } catch (Throwable ignore) {
            giftDropRuntimeShader = null;
            return false;
        }
    }

    // Reusable paints for profileGiftLightFragment (avatarRim)
    private static final Paint avatarRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF avatarRimRect = new RectF();
    private static final float AVATAR_RIM_DECAY_DP = 24.0f;

    /**
     * Port of {@code profileGiftLightFragment} (avatarRim, ProfileGiftDrop.metal): lights an arc along the
     * round avatar's edge facing a nearby floating gift drop in that drop's tint colour.
     */
    public static void drawSingleAvatarRimArc(
            Canvas canvas, float avCx, float avCy, float avR,
            float dropX, float dropY, float dropR, int tintColor, float strength) {
        if (strength <= 0.01f || avR <= 2f) {
            return;
        }
        final float dx = dropX - avCx;
        final float dy = dropY - avCy;
        final float far = Math.max(1f, (float) Math.hypot(dx, dy));
        final float gap = Math.max(0f, far - avR - dropR);
        final float near = (float) Math.exp(-gap / Math.max(1f, dpf2(AVATAR_RIM_DECAY_DP * 1.6f))) * strength;
        if (near <= 0.02f) {
            return;
        }
        final float angleDeg = (float) Math.toDegrees(Math.atan2(dy, dx));
        final float sweepDeg = Math.min(110f, (float) Math.toDegrees(Math.asin(UtilitiesClamp01(dropR / far)) + 0.45f) * 1.4f);
        avatarRimRect.set(avCx - avR, avCy - avR, avCx + avR, avCy + avR);
        avatarRimPaint.setStyle(Paint.Style.STROKE);
        avatarRimPaint.setStrokeCap(Paint.Cap.ROUND);
        // Outer crisp thin band
        avatarRimPaint.setStrokeWidth(dpf2(1.8f));
        avatarRimPaint.setColor(ColorUtils.setAlphaComponent(tintColor, Math.min(255, Math.round(145f * near))));
        canvas.drawArc(avatarRimRect, angleDeg - sweepDeg * 0.5f, sweepDeg, false, avatarRimPaint);
        // Soft inner wash
        final float inset = dpf2(2.6f);
        avatarRimRect.inset(inset, inset);
        avatarRimPaint.setStrokeWidth(dpf2(4.2f));
        avatarRimPaint.setColor(ColorUtils.setAlphaComponent(tintColor, Math.min(255, Math.round(48f * near))));
        canvas.drawArc(avatarRimRect, angleDeg - sweepDeg * 0.6f, sweepDeg * 1.2f, false, avatarRimPaint);
    }

    public static float[] profileGradientStops(int height) {
        final float h = Math.max(1, height);
        return new float[]{0.0f, UtilitiesClamp01(AndroidUtilities.dpf2(306.0f) / h), 1.0f};
    }

    public static int dimColor(int color, float factor) {
        return Color.argb(Color.alpha(color),
            Math.round(Color.red(color) * factor),
            Math.round(Color.green(color) * factor),
            Math.round(Color.blue(color) * factor));
    }

    /**
     * profileColor's white radial glow: a 300dp glow with 6 quadratic falloff steps peaking at 0.4.
     * Returns the alpha for a given normalized distance (0..1 across the 300dp radius).
     */
    public static float profileGlowAlpha(float normalizedDistance) {
        final float t = UtilitiesClamp01(normalizedDistance);
        // 6 evenly spaced quadratic steps, each quartering the previous level.
        final int step = Math.min(5, (int) (t * 6.0f));
        final float inStep = UtilitiesClamp01((t * 6.0f) - step);
        final float from = 0.4f * (float) Math.pow(0.25d, step / 5.0d);
        final float to = 0.4f * (float) Math.pow(0.25d, (step + 1) / 5.0d);
        return from + (to - from) * (inStep * inStep);
    }

    public static final float PROFILE_GLOW_RADIUS_DP = 300.0f;

    public static float smoothStep01(float f) {
        final float t = UtilitiesClamp01(f);
        return t * t * (3.0f - 2.0f * t);
    }

    public static float lerp(float f, float f2, float f3) {
        return f + ((f2 - f) * f3);
    }

    private IosgramProfileV2Effects() {
    }

    public static void resolveIslandRect(View view, int i, RectF rectF) {
        WindowInsets rootWindowInsets;
        DisplayCutout displayCutoutM;
        Rect rect;
        if (Build.VERSION.SDK_INT >= 28 && (rootWindowInsets = view.getRootWindowInsets()) != null && (displayCutoutM = rootWindowInsets.getDisplayCutout()) != null && !displayCutoutM.getBoundingRects().isEmpty()) {
            float f = i;
            float f2 = f * 0.5f;
            Iterator it = displayCutoutM.getBoundingRects().iterator();
            while (true) {
                if (!it.hasNext()) {
                    rect = null;
                    break;
                }
                rect = (Rect) it.next();
                if (rect.top <= AndroidUtilities.dp(24.0f) && Math.abs(rect.exactCenterX() - f2) < 0.2f * f) {
                    break;
                }
            }
            if (rect != null && rect.width() > 0 && rect.height() > 0) {
                float fMax = Math.max(rect.width(), AndroidUtilities.dp(92.0f));
                float fExactCenterX = rect.exactCenterX();
                float f3 = fMax * 0.5f;
                rectF.set(fExactCenterX - f3, Math.max(GlassRim.LIGHT_TOP, rect.top), fExactCenterX + f3, rect.bottom);
                return;
            }
        }
        float f4 = i * 0.5f;
        float fDp = AndroidUtilities.dp(122.0f) * 0.5f;
        rectF.set(f4 - fDp, -AndroidUtilities.dp(26.0f), f4 + fDp, AndroidUtilities.dp(4.0f));
    }

    public static float suctionAvatarScale(float f) {
        float fUtilitiesClamp01 = UtilitiesClamp01(f);
        if (fUtilitiesClamp01 <= GlassRim.LIGHT_TOP) {
            return 1.0f;
        }
        return fUtilitiesClamp01 >= 1.0f ? GlassRim.LIGHT_TOP : (float) Math.pow(1.0d - ((double) fUtilitiesClamp01), 0.85d);
    }

    public static float suctionDarkenAlpha(float f) {
        float fUtilitiesClamp01 = UtilitiesClamp01((f - 0.26f) / 0.62f);
        return fUtilitiesClamp01 * fUtilitiesClamp01 * (3.0f - (fUtilitiesClamp01 * 2.0f));
    }

    public static void drawSuctionNeck(Canvas canvas, Path path, Paint paint, RectF rectF, float f, float f2, float f3, float f4) {
        float[][] fArr;
        float fUtilitiesClamp01 = UtilitiesClamp01(f4);
        if (fUtilitiesClamp01 < NECK_JOIN_START || rectF.bottom <= GlassRim.LIGHT_TOP) {
            return;
        }
        int i = 1;
        int length = SUCTION_NECK_TABLE.length - 1;
        while (true) {
            fArr = SUCTION_NECK_TABLE;
            if (i >= fArr.length) {
                break;
            }
            if (fArr[i][0] >= fUtilitiesClamp01) {
                length = i;
                break;
            }
            i++;
        }
        float[] fArr2 = fArr[Math.max(0, length - 1)];
        float[] fArr3 = fArr[length];
        float f5 = fArr3[0];
        float f6 = fArr2[0];
        float f7 = f5 - f6;
        float fUtilitiesClamp02 = f7 > 1.0E-5f ? UtilitiesClamp01((fUtilitiesClamp01 - f6) / f7) : 0.0f;
        float fLerp = lerp(fArr2[2], fArr3[2], fUtilitiesClamp02);
        float fLerp2 = lerp(fArr2[3], fArr3[3], fUtilitiesClamp02);
        float fLerp3 = lerp(fArr2[4], fArr3[4], fUtilitiesClamp02);
        float fLerp4 = lerp(fArr2[5], fArr3[5], fUtilitiesClamp02);
        float fLerp5 = lerp(fArr2[6], fArr3[6], fUtilitiesClamp02);
        float fLerp6 = lerp(fArr2[7], fArr3[7], fUtilitiesClamp02);
        float f8 = f3 / CANONICAL_AVATAR_RADIUS;
        float fMax = Math.max(AndroidUtilities.dpf2(4.0f), f2 - rectF.bottom) / Math.max(8.0f, lerp(CANONICAL_AVATAR_START_Y, CANONICAL_AVATAR_END_Y, fUtilitiesClamp01) - CANONICAL_ISLAND_BOTTOM);
        float f9 = rectF.bottom;
        float f10 = fLerp * f8;
        float fMin = Math.min(Math.max(GlassRim.LIGHT_TOP, (rectF.width() * 0.5f) - (rectF.height() * 0.5f)), 0.45f * f10);
        float f11 = ((fLerp2 - CANONICAL_ISLAND_BOTTOM) * fMax) + f9;
        float f12 = fLerp3 * f8;
        float f13 = ((fLerp4 - CANONICAL_ISLAND_BOTTOM) * fMax) + f9;
        float f14 = fLerp5 * f8;
        float f15 = ((fLerp6 - CANONICAL_ISLAND_BOTTOM) * fMax) + f9;
        path.reset();
        float f16 = f - fMin;
        path.moveTo(f16, f9 - AndroidUtilities.dpf2(1.0f));
        path.lineTo(f + fMin, f9 - AndroidUtilities.dpf2(1.0f));
        path.cubicTo(f + f10, f11, f + f12, f13, f + f14, f15);
        path.lineTo(f - f14, f15);
        path.cubicTo(f - f12, f13, f - f10, f11, f16, f9 - AndroidUtilities.dpf2(1.0f));
        path.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(-16777216);
        paint.setAlpha((int) (UtilitiesClamp01((fUtilitiesClamp01 - NECK_JOIN_START) / 0.08f) * 255.0f));
        canvas.drawPath(path, paint);
    }

    /**
     * ProfileSuctionShape: the neck between the island and the avatar, with the avatar punched out of it as an
     * EVEN_ODD hole, plus the 36dp island shade and the alpha of the blurred "soft copy" of the header behind it.
     */
    public static final class ProfileSuctionShape {
        /** Island shade: 36dp wide, its alpha running 0..0.3 as the avatar sinks. */
        public static final float SHADE_DP = 36.0f;

        public static float shadeAlpha(float suction) {
            return UtilitiesClamp01(suction) * 0.3f;
        }

        /** The soft copy is the header drawn again through the neck, at 0.2..0.7. */
        public static float softCopyAlpha(float suction) {
            return 0.2f + 0.5f * UtilitiesClamp01(suction);
        }

        /**
         * Fill the path with the neck contour and the avatar circle, EVEN_ODD, so the avatar itself is a hole
         * (ProfileSuctionShape builds its path with .evenOdd and appends the mask circle). The contour is sampled
         * from the same canonical table drawSuctionNeck uses, so the shade and the neck always agree.
         */
        public static void drawIslandShade(Path path, Canvas canvas, Paint paint, RectF island, float avatarCx,
                                           float avatarCy, float avatarR, float suction, float gap) {
            final Path neck = new Path();
            drawSuctionNeckShape(neck, avatarCx, island, avatarR, gap, suction);
            path.reset();
            path.setFillType(Path.FillType.EVEN_ODD);
            path.addPath(neck);
            path.addCircle(avatarCx, avatarCy, avatarR, Path.Direction.CCW);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(Color.argb(Math.round(255.0f * shadeAlpha(suction)), 0, 0, 0));
            canvas.drawPath(path, paint);
        }

        /** The neck outline on its own, from the canonical suction table. */
        public static void drawSuctionNeckShape(Path path, float centerX, RectF island, float avatarRadius,
                                                float gap, float suction) {
            final float s = UtilitiesClamp01(suction);
            path.reset();
            if (s < NECK_JOIN_START || island == null || island.bottom <= 0.0f) {
                return;
            }
            int index = 1;
            while (index < SUCTION_NECK_TABLE.length && SUCTION_NECK_TABLE[index][0] < s) {
                index++;
            }
            final int upper = Math.min(index, SUCTION_NECK_TABLE.length - 1);
            final float[] lo = SUCTION_NECK_TABLE[Math.max(0, upper - 1)];
            final float[] hi = SUCTION_NECK_TABLE[upper];
            final float span = hi[0] - lo[0];
            final float k = span > 1.0e-5f ? UtilitiesClamp01((s - lo[0]) / span) : 0.0f;
            final float scale = avatarRadius / CANONICAL_AVATAR_RADIUS;
            final float left = lerp(lo[2], hi[2], k) * scale;
            final float top = (lerp(lo[3], hi[3], k) - CANONICAL_ISLAND_BOTTOM) * gap + island.bottom;
            final float right = lerp(lo[4], hi[4], k) * scale;
            final float mid = (lerp(lo[5], hi[5], k) - CANONICAL_ISLAND_BOTTOM) * gap + island.bottom;
            final float cap = lerp(lo[6], hi[6], k) * scale;
            final float bottom = (lerp(lo[7], hi[7], k) - CANONICAL_ISLAND_BOTTOM) * gap + island.bottom;
            final float halfWidth = Math.min(Math.max(0.0f, (island.width() - island.height()) * 0.5f), 0.45f * left);
            path.moveTo(centerX - halfWidth, island.bottom - AndroidUtilities.dpf2(1.0f));
            path.lineTo(centerX + halfWidth, island.bottom - AndroidUtilities.dpf2(1.0f));
            path.cubicTo(centerX + left, top, centerX + right, mid, centerX + cap, bottom);
            path.lineTo(centerX - cap, bottom);
            path.cubicTo(centerX - right, mid, centerX - left, top, centerX - halfWidth, island.bottom - AndroidUtilities.dpf2(1.0f));
            path.close();
        }
    }

    /**
     * ProfileCollapse: the photo opens when the pull reaches 120dp, or a faster flick carries
     * pull + 0.2 * velocity past 320; it closes on the way back at -50dp. Gallery drags are
     * lighter — 32dp is enough there.
     */
    public static boolean shouldExpandPhoto(float pullPx, float velocityPxPerSec) {
        final float expandEdge = AndroidUtilities.dpf2(120.0f);
        final float flickTarget = AndroidUtilities.dpf2(320.0f);
        return pullPx >= expandEdge || pullPx + 0.2f * velocityPxPerSec >= flickTarget;
    }

    public static boolean shouldCollapsePhoto(float pullPx, float velocityPxPerSec) {
        return pullPx <= -AndroidUtilities.dpf2(50.0f) || velocityPxPerSec <= -AndroidUtilities.dpf2(900.0f);
    }

    /** The gallery strip's own, lighter drag threshold. */
    public static boolean shouldExpandFromGallery(float pullPx) {
        return pullPx >= AndroidUtilities.dpf2(32.0f);
    }

    /** profilePhotoGrowth(x) = x + 0.8x(1 - x): the easing the photo grows with, overshooting mid-way. */
    public static float profilePhotoGrowth(float x) {
        final float t = UtilitiesClamp01(x);
        return t + 0.8f * t * (1.0f - t);
    }

    /**
     * profilePageRelease / profileScrollSnap: a released page snaps to the nearer magnet — the media tab
     * grabs within 32dp — and velocity carries it (offset + 0.2 * velocity) past the threshold.
     */
    public static float profileScrollSnap(float offset, float velocity, float mediaMagnetY) {
        final float projected = offset + 0.2f * velocity;
        final float grab = AndroidUtilities.dpf2(32.0f);
        if (Math.abs(projected - mediaMagnetY) <= grab) {
            return mediaMagnetY;
        }
        return projected < offset ? 0.0f : mediaMagnetY;
    }

    public static float erfcApprox(float f) {
        float fAbs = Math.abs(f);
        float f2 = 1.0f / ((0.3275911f * fAbs) + 1.0f);
        float fExp = ((((((((1.0614054f * f2) - 1.4531521f) * f2) + 1.4214138f) * f2) - 0.28449672f) * f2) + 0.2548296f) * f2 * ((float) Math.exp((-fAbs) * fAbs));
        return f >= GlassRim.LIGHT_TOP ? fExp : 2.0f - fExp;
    }

    public static boolean sampleAvatarBackdrop(Bitmap bitmap, int[] iArr) {
        boolean z;
        Bitmap bitmap2;
        Bitmap bitmapCopy;
        boolean z2 = false;
        z2 = false;
        if (bitmap == null || bitmap.isRecycled() || bitmap.getWidth() < 4 || bitmap.getHeight() < 4) {
            return false;
        }
        Bitmap bitmapCreateScaledBitmap = null;
        try {
            if (Build.VERSION.SDK_INT < 26 || bitmap.getConfig() != Bitmap.Config.HARDWARE) {
                bitmapCopy = bitmap;
                bitmap2 = null;
            } else {
                bitmapCopy = bitmap.copy(Bitmap.Config.ARGB_8888, false);
                if (bitmapCopy == null) {
                    if (bitmapCopy != null && bitmapCopy != bitmap && !bitmapCopy.isRecycled()) {
                        bitmapCopy.recycle();
                    }
                    return false;
                }
                bitmap2 = bitmapCopy;
            }
            try {
                int iMin = Math.min(24, Math.max(4, bitmapCopy.getWidth()));
                int iMin2 = Math.min(24, Math.max(4, bitmapCopy.getHeight()));
                Bitmap bitmap3 = ((bitmapCopy.getWidth() == iMin && bitmapCopy.getHeight() == iMin2 && bitmapCopy.getConfig() == Bitmap.Config.ARGB_8888) || (bitmapCreateScaledBitmap = Bitmap.createScaledBitmap(bitmapCopy, iMin, iMin2, true)) == null || bitmapCreateScaledBitmap == bitmapCopy) ? bitmapCopy : bitmapCreateScaledBitmap;
                int width = bitmap3.getWidth();
                int height = bitmap3.getHeight();
                int i = width * height;
                int[] iArr2 = new int[i];
                bitmap3.getPixels(iArr2, 0, width, 0, 0, width, height);
                int i2 = 0;
                long j = 0;
                long jRed = 0;
                long jGreen = 0;
                long jBlue = 0;
                while (i2 < i) {
                    int i3 = iArr2[i2];
                    z = z2;
                    try {
                        if (Color.alpha(i3) >= 128) {
                            jRed += (long) Color.red(i3);
                            jGreen += (long) Color.green(i3);
                            jBlue += (long) Color.blue(i3);
                            j++;
                        }
                        i2++;
                        z2 = z;
                    } catch (Throwable unused) {
                        if (bitmapCreateScaledBitmap != null && bitmapCreateScaledBitmap != bitmap && bitmapCreateScaledBitmap != bitmap2 && !bitmapCreateScaledBitmap.isRecycled()) {
                            bitmapCreateScaledBitmap.recycle();
                        }
                        if (bitmap2 != null && bitmap2 != bitmap && !bitmap2.isRecycled()) {
                            bitmap2.recycle();
                        }
                        return z;
                    }
                }
                z = z2;
                if (j == 0) {
                    if (bitmapCreateScaledBitmap != null && bitmapCreateScaledBitmap != bitmap && bitmapCreateScaledBitmap != bitmap2 && !bitmapCreateScaledBitmap.isRecycled()) {
                        bitmapCreateScaledBitmap.recycle();
                    }
                    if (bitmap2 != null && bitmap2 != bitmap && !bitmap2.isRecycled()) {
                        bitmap2.recycle();
                    }
                    return z;
                }
                float[] fArr = new float[3];
                Color.colorToHSV(Color.rgb((int) (jRed / j), (int) (jGreen / j), (int) (jBlue / j)), fArr);
                float f = fArr[1];
                if (f < 0.08f) {
                    fArr[0] = 215.0f;
                    fArr[1] = 0.24f;
                } else {
                    fArr[1] = Math.min(0.72f, Math.max(0.38f, f * 1.15f));
                }
                float f2 = fArr[0];
                float fMax = Math.max(0.28f, fArr[1] * 0.85f);
                float fMin = Math.min(0.78f, Math.max(0.46f, fArr[2] * 1.08f));
                float[] fArr2 = new float[3];
                fArr2[0] = f2;
                fArr2[1] = fMax;
                fArr2[2] = fMin;
                float f3 = (fArr[0] + 12.0f) % 360.0f;
                float fMin2 = Math.min(0.82f, fArr[1] * 1.05f);
                float fMin3 = Math.min(0.58f, Math.max(0.3f, fArr[2] * 0.82f));
                float[] fArr3 = new float[3];
                fArr3[0] = f3;
                fArr3[1] = fMin2;
                fArr3[2] = fMin3;
                iArr[0] = Color.HSVToColor(fArr2);
                iArr[1] = Color.HSVToColor(fArr3);
                if (bitmapCreateScaledBitmap != null && bitmapCreateScaledBitmap != bitmap && bitmapCreateScaledBitmap != bitmap2 && !bitmapCreateScaledBitmap.isRecycled()) {
                    bitmapCreateScaledBitmap.recycle();
                }
                if (bitmap2 != null && bitmap2 != bitmap && !bitmap2.isRecycled()) {
                    bitmap2.recycle();
                }
                return true;
            } catch (Throwable unused2) {
                z = z2;
            }
        } catch (Throwable unused3) {
            z = false;
            bitmap2 = null;
        }
        if (bitmap2 != null && bitmap2 != bitmap && !bitmap2.isRecycled()) {
            bitmap2.recycle();
        }
        return false;
    }

    public static class HeaderBackdropView extends View {
        private static final float[][] HALO_POINTS = {new float[]{-92.0f, -44.0f, 22.0f, 0.28f}, new float[]{92.0f, -44.0f, 22.0f, 0.28f}, new float[]{-124.0f, 4.0f, 20.0f, 0.22f}, new float[]{124.0f, 4.0f, 20.0f, 0.22f}, new float[]{-84.0f, 48.0f, 21.0f, 0.25f}, new float[]{84.0f, 48.0f, 21.0f, 0.25f}, new float[]{-44.0f, -72.0f, 18.0f, 0.2f}, new float[]{44.0f, -72.0f, 18.0f, 0.2f}, new float[]{-148.0f, -38.0f, 16.0f, 0.15f}, new float[]{148.0f, -38.0f, 16.0f, 0.15f}, new float[]{-140.0f, 52.0f, 16.0f, 0.14f}, new float[]{140.0f, 52.0f, 16.0f, 0.14f}};
        private float avatarCenterX;
        private float avatarCenterY;
        private float cachedAvatarCx;
        private float cachedAvatarCy;
        private int cachedCenter;
        private int cachedEdge;
        private LinearGradient cachedFadeMask;
        private float cachedFirstCardTop;
        private int cachedH;
        private int cachedPageBg;
        private RadialGradient cachedRadial;
        private int cachedW;
        private int centerColor;
        private float clubBeatPulse;
        private float clubBassLevel;
        private final Paint clubPaint;
        private final Paint clubDimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] clubDropPos = new float[48];  // 12 * (x, y, radiusPx, glow)
        private final float[] clubDropTint = new float[48]; // 12 * (r, g, b, 0)
        private int clubDropCount;
        private Object clubRuntimeShader; // android.graphics.RuntimeShader on API 33+
        private boolean clubShaderTried;
        private float collapseProgress;
        private final int currentAccount;
        private int edgeColor;
        private float expandProgress;
        private float firstCardTopY;
        private final Paint gradientPaint;
        private boolean hasActiveColor;
        private boolean hasColorTarget;
        private int targetCenterColor;
        private int targetEdgeColor;
        private int fromCenterColor;
        private int fromEdgeColor;
        private float fromColorWeight;
        private float targetColorWeight;
        private float colorWeight;
        private long colorAnimStartMs;
        private boolean colorAnimating;
        private boolean colorInitialized;
        private static final long LOOK_SWITCH_DURATION_MS = 350L;
        private long lastClubFrameMs;
        private long lastClubInvalidateMs;
        private float musicClubFactor;
        private boolean musicClubTarget;
        private int pageBgColor;
        private AnimatedEmojiDrawable patternDrawable;
        private long patternEmojiId;
        private int lastPatternTint;
        private android.graphics.PorterDuffColorFilter cachedPatternFilter;

        public HeaderBackdropView(Context context, int i) {
            super(context);
            this.pageBgColor = -855305;
            Paint paint = new Paint(1);
            IosFonts.onNewPaint(paint);
            this.gradientPaint = paint;
            Paint paint2 = new Paint(1);
            IosFonts.onNewPaint(paint2);
            this.clubPaint = paint2;
            this.cachedFirstCardTop = -1.0f;
            this.cachedAvatarCx = -1.0f;
            this.cachedAvatarCy = -1.0f;
            this.currentAccount = i;
        }

        public boolean hasHeaderColor() {
            return (this.hasActiveColor || this.colorWeight > 0.02f) && IosgramProfileV2Effects.headerColorCollapsePresence(this.collapseProgress) > 0.02f;
        }

        public float currentColorPresence() {
            final float w = this.colorAnimating ? this.colorWeight : (this.hasActiveColor ? 1.0f : 0.0f);
            return w > 0.001f ? w * IosgramProfileV2Effects.headerColorCollapsePresence(this.collapseProgress) : GlassRim.LIGHT_TOP;
        }

        public int getCenterColor() {
            return this.centerColor;
        }

        public int getEdgeColor() {
            return this.edgeColor;
        }

        public void setBackdropColors(boolean z, int i, int i2, int i3) {
            final int newCenter = i | (-16777216);
            final int newEdge = i2 | (-16777216);
            final int newBg = i3 | (-16777216);
            if (this.colorInitialized && this.hasColorTarget == z && this.targetCenterColor == newCenter
                    && this.targetEdgeColor == newEdge && this.pageBgColor == newBg) {
                return;
            }
            this.pageBgColor = newBg;
            final boolean animate = this.colorInitialized && isAttachedToWindow()
                && LiteMode.isEnabled(LiteMode.FLAG_ANIMATED_EMOJI_CHAT);
            this.colorInitialized = true;
            this.hasColorTarget = z;
            this.targetCenterColor = z ? newCenter : newBg;
            this.targetEdgeColor = z ? newEdge : newBg;
            this.targetColorWeight = z ? 1.0f : 0.0f;
            if (animate) {
                // ProfileBackdropView.swift lookSwitch: smooth transition from currently shown colours.
                stepColorTransition(SystemClock.uptimeMillis());
                this.fromCenterColor = this.colorWeight > 0.02f ? this.centerColor : newBg;
                this.fromEdgeColor = this.colorWeight > 0.02f ? this.edgeColor : newBg;
                this.fromColorWeight = this.colorWeight;
                this.colorAnimStartMs = SystemClock.uptimeMillis();
                this.colorAnimating = true;
                this.hasActiveColor = z || this.fromColorWeight > 0.01f;
            } else {
                this.colorAnimating = false;
                this.hasActiveColor = z;
                this.centerColor = this.targetCenterColor;
                this.edgeColor = this.targetEdgeColor;
                this.colorWeight = this.targetColorWeight;
            }
            this.cachedRadial = null;
            this.cachedFadeMask = null;
            invalidate();
        }

        private void stepColorTransition(long now) {
            if (!this.colorAnimating) {
                return;
            }
            final float raw = UtilitiesClamp01((now - this.colorAnimStartMs) / (float) LOOK_SWITCH_DURATION_MS);
            final float t = raw * raw * (3.0f - 2.0f * raw);
            this.centerColor = ColorUtils.blendARGB(this.fromCenterColor, this.targetCenterColor, t) | 0xFF000000;
            this.edgeColor = ColorUtils.blendARGB(this.fromEdgeColor, this.targetEdgeColor, t) | 0xFF000000;
            this.colorWeight = this.fromColorWeight + (this.targetColorWeight - this.fromColorWeight) * t;
            this.cachedRadial = null;
            this.cachedFadeMask = null;
            if (raw >= 1.0f) {
                this.colorAnimating = false;
                this.hasActiveColor = this.hasColorTarget;
                this.centerColor = this.targetCenterColor;
                this.edgeColor = this.targetEdgeColor;
                this.colorWeight = this.targetColorWeight;
            } else {
                this.hasActiveColor = this.hasColorTarget || this.colorWeight > 0.005f;
                postInvalidateOnAnimation();
            }
        }

        private boolean patternCollectible;
        private int patternColor;
        private boolean patternHasButtons;

        /**
         * ProfileHeaderPatternView.Pattern: a collectible's pattern is drawn in its own patternColor; a
         * profileColour's background emoji is drawn with today's black overlay over the gradient + glow.
         */
        public void setPatternSource(boolean collectible, int color, boolean hasButtons) {
            if (this.patternCollectible == collectible && this.patternColor == color && this.patternHasButtons == hasButtons) {
                return;
            }
            this.patternCollectible = collectible;
            this.patternColor = color | 0xFF000000;
            this.patternHasButtons = hasButtons;
            this.lastPatternTint = 0;
            this.cachedPatternFilter = null;
            invalidate();
        }

        public void setPatternEmojiId(long j) {
            if (this.patternEmojiId == j) {
                return;
            }
            AnimatedEmojiDrawable animatedEmojiDrawable = this.patternDrawable;
            if (animatedEmojiDrawable != null) {
                animatedEmojiDrawable.removeView(this);
                this.patternDrawable = null;
            }
            this.patternEmojiId = j;
            if (j != 0) {
                AnimatedEmojiDrawable animatedEmojiDrawableMake = AnimatedEmojiDrawable.make(this.currentAccount, 3, j);
                this.patternDrawable = animatedEmojiDrawableMake;
                animatedEmojiDrawableMake.addView(this);
            }
            invalidate();
        }

        public void updateGeometry(float f, float f2, float f3, float f4, float f5) {
            boolean z = Math.abs(this.firstCardTopY - f3) > 0.5f || Math.abs(this.avatarCenterX - f) > 0.5f || Math.abs(this.avatarCenterY - f2) > 0.5f;
            this.avatarCenterX = f;
            this.avatarCenterY = f2;
            this.firstCardTopY = f3;
            this.collapseProgress = f4;
            this.expandProgress = f5;
            if (z) {
                this.cachedRadial = null;
                this.cachedFadeMask = null;
            }
            invalidate();
        }

        private boolean ambientOrbits;
        private final android.graphics.Path starPath = new android.graphics.Path();
        private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public void setAmbientOrbits(boolean enabled) {
            if (this.ambientOrbits != enabled) {
                this.ambientOrbits = enabled;
                invalidate();
            }
        }

        /**
         * The real beat envelope, straight from the decoded track's PCM (MediaController.addAudioBeatListener —
         * zero permissions, no audio session). It replaces the synthetic pulse as soon as samples arrive.
         */
        private final org.telegram.messenger.MediaController.AudioBeatListener beatListener =
            (playing, bass, energy, flux) -> post(() -> applyBeatFrame(playing, bass, energy, flux));
        private boolean beatRegistered;
        private long realBeatAtMs;

        private void applyBeatFrame(boolean playing, float bass, float energy, float flux) {
            if (!playing) {
                this.clubBassLevel = 0f;
                this.clubBeatPulse = 0f;
                this.realBeatAtMs = 0L;
                invalidate();
                return;
            }
            this.clubBassLevel = UtilitiesClamp01(bass);
            // Spectral flux is the attack: it decays over ~0.25 s into the pulse the shader and drops read.
            final float pulse = UtilitiesClamp01(flux * 0.85f + energy * 0.15f);
            this.clubBeatPulse = Math.max(this.clubBeatPulse * 0.72f, pulse);
            this.realBeatAtMs = SystemClock.uptimeMillis();
            invalidate();
        }

        private void setBeatTracking(boolean enabled) {
            if (this.beatRegistered == enabled) {
                return;
            }
            this.beatRegistered = enabled;
            if (enabled) {
                org.telegram.messenger.MediaController.getInstance().addAudioBeatListener(this.beatListener);
            } else {
                org.telegram.messenger.MediaController.getInstance().removeAudioBeatListener(this.beatListener);
                this.realBeatAtMs = 0L;
            }
        }

        public void setMusicClubActive(boolean z) {
            if (this.musicClubTarget != z) {
                this.musicClubTarget = z;
                this.lastClubFrameMs = SystemClock.uptimeMillis();
                this.lastClubInvalidateMs = 0L;
                setBeatTracking(z);
                invalidate();
            }
        }

        private void scheduleClubFrame(long now) {
            if ((!musicClubTarget && musicClubFactor <= 0.005f)
                    || headerColorCollapsePresence(collapseProgress) <= 0.02f || expandProgress >= 0.7f
                    || !isAttachedToWindow() || getVisibility() != View.VISIBLE || getWindowVisibility() != View.VISIBLE
                    || !org.telegram.messenger.ApplicationLoader.isScreenOn
                    || org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                return;
            }
            // ~20 fps smooth ambient club pulse instead of unbounded 120 Hz GPU shader rebuilds
            postInvalidateDelayed(50L);
        }

        public float getClubFactor() {
            return this.musicClubFactor;
        }

        public float getClubBass() {
            return this.clubBassLevel;
        }

        public float getClubBeat() {
            return this.clubBeatPulse;
        }

        public void setClubGiftDrops(int count, float[] pos, float[] tint) {
            final int clamped = Math.max(0, Math.min(12, count));
            this.clubDropCount = clamped;
            if (clamped > 0 && pos != null && tint != null) {
                System.arraycopy(pos, 0, this.clubDropPos, 0, Math.min(clamped * 4, pos.length));
                System.arraycopy(tint, 0, this.clubDropTint, 0, Math.min(clamped * 4, tint.length));
            }
        }

        private void drawProfileClubLight(Canvas canvas, int w, float middleY, float presence) {
            final float club = UtilitiesClamp01(this.musicClubFactor * presence * (1f - this.expandProgress));
            if (club <= 0.005f) {
                return;
            }
            final float cx = avatarCenterX > 0 ? avatarCenterX : w * 0.5f;
            final float cy = avatarCenterY > 0 ? avatarCenterY : dpf2(130f);
            final float avR = dpf2(CANONICAL_AVATAR_RADIUS);
            final int fallbackColor = hasActiveColor ? centerColor : org.telegram.ui.ios.IosColors.accent();
            final float fbR = Color.red(fallbackColor) / 255f;
            final float fbG = Color.green(fallbackColor) / 255f;
            final float fbB = Color.blue(fallbackColor) / 255f;

            // API 33+: exact AGSL port of Telegram-iOS ProfileClubLight.metal (profileClubFragment)
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                if (!this.clubShaderTried) {
                    this.clubShaderTried = true;
                    try (java.io.InputStream is = getResources().openRawResource(org.telegram.messenger.R.raw.ios_profile_club)) {
                        final java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                        final byte[] buf = new byte[1024];
                        int n;
                        while ((n = is.read(buf)) > 0) {
                            bos.write(buf, 0, n);
                        }
                        final String src = bos.toString("UTF-8");
                        this.clubRuntimeShader = new android.graphics.RuntimeShader(src);
                    } catch (Throwable ignore) {
                        this.clubRuntimeShader = null;
                    }
                }
                if (this.clubRuntimeShader instanceof android.graphics.RuntimeShader) {
                    try {
                        final android.graphics.RuntimeShader sh = (android.graphics.RuntimeShader) this.clubRuntimeShader;
                        sh.setFloatUniform("uSize", (float) w, middleY);
                        sh.setFloatUniform("uCenter", cx, cy);
                        sh.setFloatUniform("uAvatarR", avR);
                        sh.setFloatUniform("uClub", club);
                        sh.setFloatUniform("uBass", this.clubBassLevel);
                        sh.setFloatUniform("uBeat", this.clubBeatPulse);
                        sh.setFloatUniform("uFallback", fbR, fbG, fbB);
                        sh.setIntUniform("uCount", this.clubDropCount);
                        sh.setFloatUniform("uDropPos", this.clubDropPos);
                        sh.setFloatUniform("uDropTint", this.clubDropTint);
                        clubPaint.setShader(sh);
                        clubPaint.setAlpha(255);
                        canvas.drawRect(0f, 0f, w, middleY, clubPaint);
                        clubPaint.setShader(null);
                        return;
                    } catch (Throwable ignore) {
                        this.clubRuntimeShader = null;
                    }
                }
            }

            // API < 33 fallback: exact same math as ProfileClubLight.metal using Gaussian-approximated RadialGradients
            final float dim = UtilitiesClamp01(club * (0.50f - 0.14f * this.clubBassLevel));
            clubDimPaint.setColor(Color.argb(Math.round(dim * 255f), 0, 0, 0));
            canvas.drawRect(0f, 0f, w, middleY, clubDimPaint);

            float sumR = 0f, sumG = 0f, sumB = 0f;
            for (int i = 0; i < this.clubDropCount; i++) {
                final int k = i * 4;
                final float dx = this.clubDropPos[k];
                final float dy = this.clubDropPos[k + 1];
                final float dr = Math.max(dpf2(12f), this.clubDropPos[k + 2]);
                final float glow = UtilitiesClamp01(this.clubDropPos[k + 3]);
                final float tr = this.clubDropTint[k];
                final float tg = this.clubDropTint[k + 1];
                final float tb = this.clubDropTint[k + 2];
                sumR += tr;
                sumG += tg;
                sumB += tb;
                final float reach = dr * 2.6f;
                final float peak = UtilitiesClamp01((0.10f + 0.32f * glow) * club);
                final int rgb = Color.rgb(Math.round(tr * 255f), Math.round(tg * 255f), Math.round(tb * 255f));
                clubPaint.setShader(new RadialGradient(
                    dx, dy, reach * 1.9f,
                    new int[]{
                        ColorUtils.setAlphaComponent(rgb, Math.round(peak * 255f)),
                        ColorUtils.setAlphaComponent(rgb, Math.round(peak * 0.37f * 255f)),
                        Color.TRANSPARENT
                    },
                    new float[]{0f, 0.52f, 1f},
                    Shader.TileMode.CLAMP
                ));
                canvas.drawCircle(dx, dy, reach * 1.9f, clubPaint);
            }

            final int flashRgb = this.clubDropCount > 0
                ? Color.rgb(
                    Math.round((sumR / this.clubDropCount) * 255f),
                    Math.round((sumG / this.clubDropCount) * 255f),
                    Math.round((sumB / this.clubDropCount) * 255f))
                : fallbackColor;
            final float flashPeak = UtilitiesClamp01(0.22f * this.clubBeatPulse * club);
            if (flashPeak > 0.004f) {
                final float flashR = avR * 3.2f;
                clubPaint.setShader(new RadialGradient(
                    cx, cy, flashR,
                    ColorUtils.setAlphaComponent(flashRgb, Math.round(flashPeak * 255f)),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                ));
                canvas.drawCircle(cx, cy, flashR, clubPaint);
            }
            clubPaint.setShader(null);
        }

        public float getAvatarBeatScale() {
            if (this.musicClubFactor <= 0.005f || !LiteMode.isEnabled(4112)
                    || headerColorCollapsePresence(collapseProgress) <= 0.02f || expandProgress >= 0.7f) {
                return 1.0f;
            }
            return (this.musicClubFactor * 0.045f * this.clubBeatPulse) + 1.0f;
        }

        @Override // android.view.View
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            AnimatedEmojiDrawable animatedEmojiDrawable = this.patternDrawable;
            if (animatedEmojiDrawable != null) {
                animatedEmojiDrawable.addView(this);
            }
        }

        @Override // android.view.View
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            setBeatTracking(false);
            AnimatedEmojiDrawable animatedEmojiDrawable = this.patternDrawable;
            if (animatedEmojiDrawable != null) {
                animatedEmojiDrawable.removeView(this);
            }
        }

                                                                                        /*  JADX ERROR: Types fix failed
            jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r15v2 ??, new type: long
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
            	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryPossibleTypes(FixTypesVisitor.java:186)
            	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.deduceType(FixTypesVisitor.java:245)
            	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryDeduceTypes(FixTypesVisitor.java:224)
            	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.visit(FixTypesVisitor.java:94)
            Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
            	... 5 more
            */
        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final int w = getWidth();
            final int h = getHeight();
            if (w <= 0 || h <= 0) return;

            // Step Night Club envelope (0.9s fade-in, 0.6s fade-out)
            final long now = SystemClock.uptimeMillis();
            stepColorTransition(now);
            if (lastClubFrameMs == 0L) lastClubFrameMs = now;
            final float dt = Math.min(0.08f, Math.max(0f, (now - lastClubFrameMs) / 1000f));
            lastClubFrameMs = now;
            if (musicClubTarget && musicClubFactor < 1f) {
                musicClubFactor = Math.min(1f, musicClubFactor + dt / 0.90f);
            } else if (!musicClubTarget && musicClubFactor > 0f) {
                musicClubFactor = Math.max(0f, musicClubFactor - dt / 0.60f);
            }
            if (musicClubFactor > 0.005f) {
                if (now - this.realBeatAtMs < 300L) {
                    // Real PCM analysis is driving the envelope; just let the pulse decay between frames.
                    clubBeatPulse = UtilitiesClamp01(clubBeatPulse * (float) Math.exp(-dt / 0.16d));
                } else {
                    final double tSec = now / 1000.0;
                    final float wave1 = (float) Math.max(0.0, Math.sin(tSec * 6.8));
                    final float wave2 = (float) Math.max(0.0, Math.sin(tSec * 3.4 + 1.1));
                    final float slowBass = 0.5f + 0.5f * (float) Math.sin(tSec * 2.55 + 0.4);
                    clubBeatPulse = UtilitiesClamp01(0.65f * wave1 * wave1 + 0.35f * wave2);
                    clubBassLevel = UtilitiesClamp01(0.55f * slowBass + 0.45f * wave2 * wave2);
                }
            } else {
                clubBeatPulse = 0f;
                clubBassLevel = 0f;
            }

            final boolean discoActive = musicClubFactor > 0.005f;
            if (!hasActiveColor && !discoActive && !ambientOrbits) {
                scheduleClubFrame(now);
                return;
            }

            final float presence = headerColorCollapsePresence(collapseProgress);
            if (presence <= 0.005f) {
                return;
            }

            final float sigma = dpf2(24f);
            final float middleY = Math.max(dpf2(120f), firstCardTopY + dpf2(24f));
            final float fadeBottomY = Math.min(h, middleY + 3.0f * sigma);

            if (hasActiveColor) {
                if (cachedRadial == null || cachedW != w || cachedH != h
                    || cachedCenter != centerColor || cachedEdge != edgeColor || cachedPageBg != pageBgColor
                    || Math.abs(cachedFirstCardTop - firstCardTopY) > 1f
                    || Math.abs(cachedAvatarCx - avatarCenterX) > 1f
                    || Math.abs(cachedAvatarCy - avatarCenterY) > 1f) {
                    cachedW = w;
                    cachedH = h;
                    cachedCenter = centerColor;
                    cachedEdge = edgeColor;
                    cachedPageBg = pageBgColor;
                    cachedFirstCardTop = firstCardTopY;
                    cachedAvatarCx = avatarCenterX;
                    cachedAvatarCy = avatarCenterY;

                    // profileColor's white radial glow: 300dp, 6 quadratic steps, peak 0.4.
                    final float glowRad = Math.max(dpf2(PROFILE_GLOW_RADIUS_DP), 1f);
                    final int glowStops = 7;
                    final int[] glowColors = new int[glowStops];
                    final float[] glowPos = new float[glowStops];
                    for (int i = 0; i < glowStops; i++) {
                        glowColors[i] = Color.argb(Math.round(255f * profileGlowAlpha(i / (float) (glowStops - 1))), 255, 255, 255);
                        glowPos[i] = i / (float) (glowStops - 1);
                    }
                    cachedRadial = new RadialGradient(
                        avatarCenterX > 0 ? avatarCenterX : w * 0.5f,
                        avatarCenterY > 0 ? avatarCenterY : dpf2(136f),
                        glowRad, glowColors, glowPos, Shader.TileMode.CLAMP
                    );

                    // ProfileGradient: top = center * 0.915 at 0, mid = mix(top, edge, 0.75) at 306dp, bottom = edge at 437dp.
                    // ProfileHeaderColorView.swift: sample ProfileGradient at every stop and mask with erfc over [middleY - 3s, middleY + 3s].
                    final int[] grad = profileGradientColors(centerColor, edgeColor);
                    final float gradMid = dpf2(306f);
                    final float gradBottom = Math.max(dpf2(437f), 1f);
                    final float fadeStart = Math.max(0f, middleY - 3.0f * sigma);
                    final float invSqrt2Sigma = 1.0f / (1.41421356f * sigma);
                    final float denom = Math.max(1f, fadeBottomY);

                    final int fadeStops = 15;
                    final float[] sampleY = new float[fadeStops + 3];
                    int count = 0;
                    sampleY[count++] = 0f;
                    if (gradMid > 1f && gradMid < fadeBottomY - 1f) {
                        sampleY[count++] = gradMid;
                    }
                    if (gradBottom > gradMid + 1f && gradBottom < fadeBottomY - 1f) {
                        sampleY[count++] = gradBottom;
                    }
                    final float span = Math.max(dpf2(16f), fadeBottomY - fadeStart);
                    for (int i = 0; i < fadeStops; i++) {
                        sampleY[count++] = fadeStart + span * (i / (float) (fadeStops - 1));
                    }
                    java.util.Arrays.sort(sampleY, 0, count);

                    final int[] allColors = new int[count];
                    final float[] allPos = new float[count];
                    for (int i = 0; i < count; i++) {
                        final float y = Math.min(fadeBottomY, sampleY[i]);
                        final int gCol = profileGradientColorAt(grad, y, gradMid, gradBottom);
                        final float weight;
                        if (i == count - 1) {
                            weight = 0f;
                        } else if (y <= fadeStart) {
                            weight = 1f;
                        } else {
                            weight = UtilitiesClamp01(0.5f * erfcApprox((y - middleY) * invSqrt2Sigma));
                        }
                        allColors[i] = ColorUtils.blendARGB(gCol, pageBgColor, 1f - weight);
                        allPos[i] = i == 0 ? 0f : (i == count - 1 ? 1f : Math.max(allPos[i - 1], UtilitiesClamp01(y / denom)));
                    }
                    cachedFadeMask = new LinearGradient(0f, 0f, 0f, fadeBottomY, allColors, allPos, Shader.TileMode.CLAMP);
                }

                final float effectivePresence = presence * (this.colorAnimating ? this.colorWeight : 1.0f);
                // 1. ProfileGradient header wash fading into the grouped background through the erfc tail
                gradientPaint.setShader(cachedFadeMask);
                gradientPaint.setAlpha((int) (255f * effectivePresence));
                canvas.drawRect(0f, 0f, w, fadeBottomY, gradientPaint);

                // 2. profileColor white glow centred on the avatar
                final float glowAlpha = effectivePresence * (1f - 0.55f * expandProgress);
                if (glowAlpha > 0.01f) {
                    gradientPaint.setShader(cachedRadial);
                    gradientPaint.setAlpha((int) (255f * glowAlpha));
                    canvas.drawRect(0f, 0f, w, Math.min(fadeBottomY, middleY - sigma * 0.4f), gradientPaint);
                }
            }

            // 3. Authentic Telegram-iOS Disco Mode (ProfileClubLight.metal port: dim + per-gift Gaussian pools + behind-avatar beat flash)
            if (discoActive && LiteMode.isEnabled(LiteMode.FLAG_ANIMATED_EMOJI_CHAT)) {
                drawProfileClubLight(canvas, w, middleY, presence);
            }

            // 4. ProfileHeaderPatternView: 5 rings of 6 icons, seeded scales, radial fade, today's collapse
            if (collapseProgress < 0.999f && expandProgress < 1.0f) {
                final float cx = avatarCenterX > 0 ? avatarCenterX : w * 0.5f;
                final float cy = avatarCenterY > 0 ? avatarCenterY : dpf2(136f);
                if (patternDrawable != null) {
                    drawHeaderPattern(canvas, cx, cy, presence, now);
                } else if (ambientOrbits && (hasActiveColor || discoActive)) {
                    final int baseStar = hasActiveColor ? Color.WHITE : org.telegram.ui.ios.IosColors.accent();
                    final double tStar = now / 1000.0;
                    starPaint.setStyle(Paint.Style.FILL);
                    for (int si = 0; si < HALO_POINTS.length; si += 2) {
                        final float[] pt = HALO_POINTS[si];
                        final float phase = (float) (tStar * (discoActive ? 2.4 : 0.7) + si * 0.9);
                        final float driftY = discoActive ? dpf2(3.5f) * (float) Math.sin(phase) : 0f;
                        final float px = cx + dpf2(pt[0]);
                        final float py = cy + dpf2(pt[1]) + driftY;
                        if (py > middleY - dpf2(14f) || py < dpf2(16f)) continue;
                        final float r = dpf2(pt[2] * (discoActive ? 0.34f + 0.08f * clubBeatPulse : 0.26f));
                        final float pulse = discoActive ? (0.55f + 0.45f * (float) Math.sin(phase)) : 0.72f;
                        starPaint.setColor(ColorUtils.setAlphaComponent(baseStar, (int) (140f * pt[3] * presence * pulse)));
                        starPath.rewind();
                        starPath.moveTo(px, py - r);
                        starPath.quadTo(px, py, px + r, py);
                        starPath.quadTo(px, py, px, py + r);
                        starPath.quadTo(px, py, px - r, py);
                        starPath.quadTo(px, py, px, py - r);
                        starPath.close();
                        canvas.drawPath(starPath, starPaint);
                    }
                }
            }

            scheduleClubFrame(now);
        }

        /**
         * Faithful port of ProfileHeaderPatternView.update(inputs:). The pattern is sourced only from a worn
         * TL_emojiStatusCollectible (drawn in its patternColor) or from peer.profileColor's background emoji
         * (drawn with today's black overlay over the gradient + white glow behind the avatar).
         */
        private void drawHeaderPattern(Canvas canvas, float cx, float cy, float presence, long now) {
            final float suction = UtilitiesClamp01(collapseProgress);
            // shown: the photo's expansion fades the pattern (ProfileCurve.smooth(ramp(expand, 0, 0.3)))
            final float ramp = UtilitiesClamp01(expandProgress / 0.3f);
            final float shown = presence * (1.0f - IosgramProfileV2Effects.smoothStep01(ramp));
            if (shown <= 0.004f) {
                return;
            }
            final float avatarR = dpf2(CANONICAL_AVATAR_RADIUS) * suctionAvatarScale(suction);
            final float firstDistance = Math.max(dpf2(4f), avatarR + dpf2(PATTERN_FIRST_GAP_DP));
            final float fraction = suction * 1.6f;
            final float span = (float) ((Math.PI * 2.0) / PATTERN_ICONS_PER_RING);

            final float fadeH = dpf2(patternEllipseHeightDP(patternCollectible, patternHasButtons) * 0.5f);
            final float fadeW = dpf2(PATTERN_ELLIPSE_W_DP * 0.5f);

            final float glowAlpha = patternCollectible ? 0f : shown * (1.0f - suction);
            final float glowRadius = dpf2(PROFILE_GLOW_RADIUS_DP) * 0.5f;

            final int tint = patternCollectible ? patternColor : 0;
            int index = 0;
            for (int ring = 0; ring < PATTERN_RINGS; ring++) {
                final float baseDistance = firstDistance + ring * dpf2(PATTERN_STEP_DP);
                final float t = UtilitiesClamp01(baseDistance / (firstDistance * 2.0f));
                final float closed = patternClosing(fraction, t);
                final float distance = baseDistance * (1.0f - closed) + dpf2(PATTERN_COLLAPSED_DISTANCE_DP) * closed;
                for (int i = 0; i < PATTERN_ICONS_PER_RING; i++) {
                    float angle = (float) (-Math.PI * 0.5) + i * span;
                    if ((ring & 1) != 0) {
                        angle += span * 0.5f;
                    }
                    final float ox = (float) Math.cos(angle) * distance;
                    final float oy = (float) Math.sin(angle) * distance;
                    final float side = (float) Math.floor(dpf2(PATTERN_ICON_SIZE_DP) * patternIconScale(index));
                    final float reach = (float) Math.sqrt((ox * ox) / (fadeW * fadeW) + (oy * oy) / (fadeH * fadeH));
                    final float alpha = PATTERN_ICON_ALPHA * PATTERN_FADE_ALPHA * Math.max(0.0f, 1.0f - reach) * (1.0f - closed) * shown;
                    index++;
                    if (alpha <= 0.004f || side < 1.0f) {
                        continue;
                    }
                    int layerTint;
                    if (tint != 0) {
                        layerTint = tint;
                    } else {
                        // Today's black overlay of the gradient and the glow under the icon.
                        final float litMix = UtilitiesClamp01(glowAlpha * profileGlowAt(
                            (float) Math.sqrt(ox * ox + oy * oy), glowRadius));
                        final int base = headerColorAtY(cy + oy);
                        final int litColor = ColorUtils.blendARGB(base, Color.WHITE, litMix);
                        layerTint = blackOverlayColor(litColor);
                    }
                    if (cachedPatternFilter == null || lastPatternTint != layerTint) {
                        lastPatternTint = layerTint;
                        cachedPatternFilter = new android.graphics.PorterDuffColorFilter(
                            layerTint, android.graphics.PorterDuff.Mode.SRC_IN);
                    }
                    patternDrawable.setColorFilter(cachedPatternFilter);
                    patternDrawable.setAlpha(Math.round(255.0f * alpha));
                    final float px = cx + ox;
                    final float py = cy + oy;
                    final float half = side * 0.5f;
                    patternDrawable.setBounds((int) (px - half), (int) (py - half), (int) (px + half), (int) (py + half));
                    patternDrawable.draw(canvas);
                }
            }
        }

        /** ProfileHeaderPatternView.closing(fraction:t:) — the outer rings close in later. */
        private static float patternClosing(float fraction, float t) {
            final float windowSize = 0.8f;
            final float windowPosition = (1.0f - fraction) * -windowSize + fraction;
            final float windowT = Math.max(0.0f, Math.min(windowSize, t - windowPosition)) / windowSize;
            return 1.0f - cubicBezier0604(windowT);
        }

        /** Today's glow at distance: its six stops, linear between them. */
        private static float profileGlowAt(float distance, float radius) {
            final float position = UtilitiesClamp01(distance / Math.max(1.0f, radius)) * 5.0f;
            final float lower = (float) Math.floor(position);
            final float upper = Math.min(lower + 1.0f, 5.0f);
            final float from = 0.4f * sq(1.0f - lower / 5.0f);
            final float to = 0.4f * sq(1.0f - upper / 5.0f);
            return from + (to - from) * (position - lower);
        }

        private static float sq(float v) {
            return v * v;
        }

        /** The header colour the pattern sits on at y: the gradient, with its white glow and erfc tail applied. */
        private int headerColorAtY(float y) {
            if (!hasActiveColor) {
                return pageBgColor;
            }
            final float gradBottom = dpf2(437f);
            final float[] grad = {0f, UtilitiesClamp01(dpf2(306f) / gradBottom), 1f};
            final int top = dimColor(centerColor, 0.915f);
            final int mid = ColorUtils.blendARGB(top, edgeColor, 0.75f);
            int base;
            if (y <= grad[1] * gradBottom) {
                base = ColorUtils.blendARGB(top, mid, UtilitiesClamp01(y / Math.max(1f, grad[1] * gradBottom)));
            } else {
                base = ColorUtils.blendARGB(mid, edgeColor, UtilitiesClamp01((y - grad[1] * gradBottom) / Math.max(1f, gradBottom * (1f - grad[1]))));
            }
            final float sigma = dpf2(24f);
            final float middleY = Math.max(dpf2(120f), firstCardTopY + dpf2(24f));
            final float w = 0.5f * erfcApprox((y - middleY) / (1.41421356f * sigma));
            return ColorUtils.blendARGB(base, pageBgColor, 1.0f - UtilitiesClamp01(w));
        }


        private static int boostNeon(int i, float f) {
            float[] fArr = new float[3];
            Color.colorToHSV(i, fArr);
            fArr[0] = ((fArr[0] + f) + 360.0f) % 360.0f;
            fArr[1] = Math.min(1.0f, Math.max(0.65f, fArr[1] * 1.25f));
            fArr[2] = 1.0f;
            return Color.HSVToColor(fArr);
        }
    }

    /**
     * ProfileGiftSparkles.swift: the gift's symbol repeated inside its drop, a snow globe. 16 stars drift on a slow
     * flow, turn and twinkle; a shake stirs them up and they settle again in about three seconds. Positions are in
     * drop radii from the middle, the same seeded LCG as iOS so the layout is identical on every device.
     */
    public static final class GiftSparkles {
        public static final class Star {
            public float x, y, vx, vy, size, phase, tilt, spin, rate, weight;
            public boolean front, keep;
        }

        public final Star[] stars;
        private float lastCx = Float.NaN, lastCy = Float.NaN;
        private float velX, velY, accX, accY;
        public float stir;

        public GiftSparkles(int count, long seed) {
            long rng = seed;
            this.stars = new Star[count];
            for (int i = 0; i < count; i++) {
                rng = rng * 6364136223846793005L + 1442695040888963407L;
                final double a = rnd(rng) * 2.0 * Math.PI;
                rng = rng * 6364136223846793005L + 1442695040888963407L;
                final double r = 0.15 + 0.62 * Math.sqrt(rnd(rng));
                rng = rng * 6364136223846793005L + 1442695040888963407L;
                final boolean big = rnd(rng) < 0.3;
                rng = rng * 6364136223846793005L + 1442695040888963407L;
                final double size = big ? 0.085 + 0.03 * rnd(rng) : 0.055 + 0.025 * rnd(rng);
                rng = rng * 6364136223846793005L + 1442695040888963407L;
                final double phase = rnd(rng) * 2.0 * Math.PI;
                rng = rng * 6364136223846793005L + 1442695040888963407L;
                final double tilt = (rnd(rng) - 0.5) * 0.9;
                rng = rng * 6364136223846793005L + 1442695040888963407L;
                final double spin = (rnd(rng) - 0.5) * 0.5;
                rng = rng * 6364136223846793005L + 1442695040888963407L;
                final double rate = 0.5 + 0.5 * rnd(rng);
                Star st = new Star();
                st.x = (float) (Math.cos(a) * r);
                st.y = (float) (Math.sin(a) * r);
                st.size = (float) size;
                st.phase = (float) phase;
                st.tilt = (float) tilt;
                st.spin = (float) spin;
                st.rate = (float) rate;
                st.front = i % 3 != 0;
                st.weight = big ? 1.3f : 0.9f;
                st.keep = i % 2 == 0;
                this.stars[i] = st;
            }
        }

        private static double rnd(long value) {
            return (double) ((value >>> 11)) / (double) (1L << 53);
        }

        public void step(float dt, float cx, float cy, float radius, float grow, float kick) {
            final float d = Math.min(Math.max(dt, 0f), 1.0f / 30.0f);
            if (Float.isNaN(lastCx)) {
                lastCx = cx;
                lastCy = cy;
                return;
            }
            if (d <= 0f || radius <= 1f) {
                lastCx = cx;
                lastCy = cy;
                return;
            }
            final float rawX = (cx - lastCx) / d;
            final float rawY = (cy - lastCy) / d;
            final float prevVelX = velX, prevVelY = velY;
            final float kv = 1.0f - (float) Math.exp(-d / 0.03);
            velX += (rawX - velX) * kv;
            velY += (rawY - velY) * kv;
            final float ka = 1.0f - (float) Math.exp(-d / 0.05);
            accX += ((velX - prevVelX) / d - accX) * ka;
            accY += ((velY - prevVelY) / d - accY) * ka;
            lastCx = cx;
            lastCy = cy;

            final float inertia = 0.9f / radius;
            final float pushX = -accX * inertia;
            final float pushY = -accY * inertia;
            final float shake = (float) Math.hypot(accX, accY) / radius;
            stir = Math.min(stir + shake * d * 0.08f, 1.0f);
            stir = Math.max(stir, 0.22f * kick);
            stir *= (float) Math.exp(-d / 1.6);

            final float big = UtilitiesClamp01(grow);
            final float reach = 0.34f + 0.18f * big;
            final int n = stars.length;
            final float[] sx = new float[n];
            final float[] sy = new float[n];
            for (int i = 0; i < n; i++) {
                final Star a = stars[i];
                if (!a.keep && big >= 0.5f) continue;
                for (int j = i + 1; j < n; j++) {
                    final Star b = stars[j];
                    if (!b.keep && big >= 0.5f) continue;
                    final float dx = a.x - b.x;
                    final float dy = a.y - b.y;
                    final float dd = Math.max((float) Math.hypot(dx, dy), 0.001f);
                    if (dd >= reach) continue;
                    final float f = (reach - dd) / reach * 2.4f;
                    sx[i] += dx / dd * f;
                    sy[i] += dy / dd * f;
                    sx[j] -= dx / dd * f;
                    sy[j] -= dy / dd * f;
                }
            }

            final float swirl = 0.08f + 0.9f * stir;
            final float drag = 3.0f - 1.8f * stir;
            final float gift = 0.36f + 0.06f * big;
            for (int i = 0; i < n; i++) {
                final Star st = stars[i];
                final float px = st.x, py = st.y;
                final float r = (float) Math.hypot(px, py);
                float flowX = -py * swirl;
                float flowY = px * swirl;
                if (stir > 0.02f) {
                    final float eddy = (float) Math.sin(px * 5.0 + st.phase * 3.0) * (float) Math.cos(py * 4.0 - st.phase);
                    flowX += eddy * 1.2f * stir;
                    flowY += (float) Math.cos(px * 4.0 + st.phase) * 1.2f * stir;
                }
                float ax = pushX * st.weight + (flowX - st.vx) * drag;
                float ay = pushY * st.weight + (flowY - st.vy) * drag;
                ay += 0.03f * st.weight * (1.0f - stir);
                ax += sx[i];
                ay += sy[i];
                if (r < gift && r > 0.001f) {
                    ax += px / r * (gift - r) * 6.0f;
                    ay += py / r * (gift - r) * 6.0f;
                }
                if (r > 0.78f) {
                    final float over = r - 0.78f;
                    ax -= px / r * over * 90.0f;
                    ay -= py / r * over * 90.0f;
                }
                st.vx += ax * d;
                st.vy += ay * d;
                final float speed = (float) Math.hypot(st.vx, st.vy);
                if (speed > 5.0f) {
                    st.vx *= 5.0f / speed;
                    st.vy *= 5.0f / speed;
                }
                st.x += st.vx * d;
                st.y += st.vy * d;
                final float out = (float) Math.hypot(st.x, st.y);
                if (out > 0.88f) {
                    st.x *= 0.88f / out;
                    st.y *= 0.88f / out;
                }
            }
        }
    }

    public static final class OrbitGiftSlot {
        public float grabX, grabY;
        public float velX, velY;
        public float held;
        public float squashX = 1.0f, squashY = 1.0f;
        public final GiftSparkles sparkles;
        public float prevDrawX = Float.NaN, prevDrawY = Float.NaN;
        public float depthZ;
        public float drawAlpha;
        public float drawScale;
        public float drawX;
        public float drawY;
        public float drawRotation;
        public float offsetX;
        public float offsetY;
        public float baseScale = 1.0f;
        public float animationPhase;
        public float drawGlow;
        public float ringSizeDp = 28.0f;
        public int backdropTint = 0xFF7CB8FF;
        public boolean hasPosition;
        public final ImageReceiver imageReceiver;
        public final TL_stars.SavedStarGift savedGift;
        public final int slotIndex;
        public final int totalSlots;

        OrbitGiftSlot(View view, TL_stars.SavedStarGift savedStarGift, int i, int i2) {
            this.savedGift = savedStarGift;
            this.slotIndex = i;
            this.totalSlots = Math.max(1, i2);
            this.animationPhase = i * 1.5f;
            this.backdropTint = extractBackdropTint(savedStarGift, i);
            this.sparkles = new GiftSparkles(16, 7L + i * 977L);
            ImageReceiver imageReceiver = new ImageReceiver(view);
            this.imageReceiver = imageReceiver;
            imageReceiver.setAllowStartLottieAnimation(true);
            imageReceiver.setAutoRepeat(1);
        }

        private static int extractBackdropTint(TL_stars.SavedStarGift saved, int idx) {
            if (saved != null && saved.gift instanceof TL_stars.TL_starGiftUnique && saved.gift.attributes != null) {
                for (TL_stars.StarGiftAttribute attr : saved.gift.attributes) {
                    if (attr instanceof TL_stars.starGiftAttributeBackdrop) {
                        final TL_stars.starGiftAttributeBackdrop bd = (TL_stars.starGiftAttributeBackdrop) attr;
                        final int c = bd.center_color != 0 ? bd.center_color : bd.edge_color;
                        if (c != 0) {
                            return c | 0xFF000000;
                        }
                    }
                }
            }
            final int[] palette = {0xFF64D2FF, 0xFFFF9F0A, 0xFFBF5AF2, 0xFF30D158, 0xFFFF375F, 0xFF5E5CE6};
            return palette[Math.abs(idx) % palette.length];
        }
    }

    public static final class GiftOrbitsController {
        private OnOrbitGiftClickListener clickListener;
        private final View hostView;
        private long openStartMs;
        private final ArrayList<OrbitGiftSlot> slots = new ArrayList<>(MAX_ORBIT_GIFTS);
        private final long positionSeed = System.currentTimeMillis();
        private int positionsWidth = -1;
        private int positionsHeight = -1;
        private int positionsCount = -1;
        private float positionsAvatarRadius = Float.NaN;
        private float positionsMinY = Float.NaN;
        private OrbitGiftSlot pressedSlot;
        private float downX;
        private float downY;
        /** ProfileOrbit.swift pins up to 12 collectible gifts around the avatar. */
        public static final int MAX_ORBIT_GIFTS = 12;

        // Exact Telegram-iOS ProfileOrbit.swift 3-ring geometry
        private static final float[] RING_RADIUS_PT = {96.0f, 138.0f, 176.0f};
        private static final float[] RING_TILT_DEG = {30.0f, 26.0f, 22.0f};
        private static final float[] RING_ROLL_DEG = {14.0f, -10.0f, 6.0f};
        private static final float[] RING_SIZE_PT = {30.0f, 26.0f, 22.0f};
        private static final float[] RING_SPEED_RAD = {0.24f, -0.17f, 0.12f};
        private static final int[] RING_ORDER = {1, 0, 2};

        private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glassStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path glassPath = new android.graphics.Path();
        // ProfileOrbit.swift interaction state
        private OrbitGiftSlot grabbedSlot;
        private float grabX, grabY, grabVX, grabVY;
        private float grabbedOffX, grabbedOffY;
        private long lastStepMs;
        private float avatarBounce;
        private float avatarBounceVel;
        private float ringSpin;
        private float ringSpinVel;
        private float avatarCenterX, avatarCenterY, avatarRadius;
        private static final float GRAB_SPRING_K = 260.0f;
        private static final float GRAB_DAMPING = 90.0f;
        private final float[] clubPosBuf = new float[48];
        private final float[] clubTintBuf = new float[48];
        private float clubFactor;
        private float clubBass;
        private float clubBeat;
        private float animationSeconds;
        private boolean reduceMotion;
        private boolean paused;
        private final Matrix shaderMatrix = new Matrix();
        private final RadialGradient unitWhiteGlow = new RadialGradient(0f, 0f, 1f,
            new int[]{0xFFFFFFFF, 0x00FFFFFF}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        private final RadialGradient unitDarkSmoke = new RadialGradient(0f, 0.35f, 1f,
            new int[]{0xFF000000, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);

        public void setPaused(boolean paused) {
            if (this.paused == paused) {
                return;
            }
            this.paused = paused;
            this.lastStepMs = 0L;
            if (paused) {
                for (int i = 0; i < this.slots.size(); i++) {
                    final org.telegram.ui.Components.RLottieDrawable lottie = this.slots.get(i).imageReceiver.getLottieAnimation();
                    if (lottie != null && lottie.isRunning()) {
                        lottie.stop();
                    }
                }
            } else if (!this.slots.isEmpty() && this.hostView.isAttachedToWindow()) {
                this.hostView.invalidate();
            }
        }

        public void drawAvatarRimLight(Canvas canvas, float cx, float cy, float avatarR, float alpha) {
            if (alpha <= 0.02f || avatarR <= 2f || this.slots.isEmpty()) {
                return;
            }
            for (int i = 0; i < this.slots.size(); i++) {
                final OrbitGiftSlot s = this.slots.get(i);
                if (!s.hasPosition || s.drawAlpha <= 0.08f) {
                    continue;
                }
                final float dropR = s.drawScale * AndroidUtilities.dpf2(s.ringSizeDp) * 0.5f;
                drawSingleAvatarRimArc(canvas, cx, cy, avatarR, s.drawX, s.drawY, dropR,
                    s.backdropTint, s.drawAlpha * alpha * (0.65f + 0.35f * s.drawGlow));
            }
        }

        public void setClubPulse(float club, float bass, float beat) {
            this.clubFactor = UtilitiesClamp01(club);
            this.clubBass = UtilitiesClamp01(bass);
            this.clubBeat = UtilitiesClamp01(beat);
        }

        public void fillClubDrops(HeaderBackdropView backdrop) {
            if (backdrop == null) return;
            int out = 0;
            final int n = this.slots.size();
            for (int i = 0; i < n && out < 12; i++) {
                final OrbitGiftSlot s = this.slots.get(i);
                if (!s.hasPosition || s.drawAlpha <= 0.05f) continue;
                final int k = out * 4;
                clubPosBuf[k] = s.drawX;
                clubPosBuf[k + 1] = s.drawY;
                clubPosBuf[k + 2] = Math.max(AndroidUtilities.dpf2(14f), AndroidUtilities.dpf2(s.ringSizeDp) * s.drawScale * 0.65f);
                clubPosBuf[k + 3] = s.drawGlow * s.drawAlpha;
                clubTintBuf[k] = Color.red(s.backdropTint) / 255f;
                clubTintBuf[k + 1] = Color.green(s.backdropTint) / 255f;
                clubTintBuf[k + 2] = Color.blue(s.backdropTint) / 255f;
                clubTintBuf[k + 3] = 0f;
                out++;
            }
            backdrop.setClubGiftDrops(out, clubPosBuf, clubTintBuf);
        }

        private static final class OrbitPosition {
            final float x;
            final float y;
            final float scale;

            OrbitPosition(float x, float y, float scale) {
                this.x = x;
                this.y = y;
                this.scale = scale;
            }
        }

        public GiftOrbitsController(View view) {
            this.hostView = view;
            this.sparklePaint.setStyle(Paint.Style.FILL);
            this.sparklePaint.setColor(Color.WHITE);
        }

        public void setOnGiftClickListener(OnOrbitGiftClickListener onOrbitGiftClickListener) {
            this.clickListener = onOrbitGiftClickListener;
        }

        private static TLRPC.Document orbitDocument(TL_stars.StarGift gift) {
            if (!(gift instanceof TL_stars.TL_starGiftUnique) || gift.attributes == null) {
                return null;
            }
            for (TL_stars.StarGiftAttribute attribute : gift.attributes) {
                if (attribute instanceof TL_stars.starGiftAttributeModel) {
                    return ((TL_stars.starGiftAttributeModel) attribute).document;
                }
            }
            return null;
        }

        public boolean hasGifts() {
            return !this.slots.isEmpty();
        }

        /** ProfileOrbit.formation(): the ring re-forms with lag corrections after the gift set or order changes. */
        public void invalidatePositions() {
            this.positionsCount = -1;
            this.positionsWidth = -1;
            this.openStartMs = SystemClock.uptimeMillis();
            for (int i = 0; i < this.slots.size(); i++) {
                final OrbitGiftSlot slot = this.slots.get(i);
                slot.hasPosition = false;
                slot.grabX = slot.grabY = slot.velX = slot.velY = 0f;
                slot.held = 0f;
            }
            this.grabbedSlot = null;
            if (this.hostView.isAttachedToWindow()) {
                this.hostView.invalidate();
            }
        }

        public void onAttached() {
            for (int i = 0; i < this.slots.size(); i++) {
                this.slots.get(i).imageReceiver.onAttachedToWindow();
            }
        }

        public void onDetached() {
            for (int i = 0; i < this.slots.size(); i++) {
                this.slots.get(i).imageReceiver.onDetachedFromWindow();
            }
        }

        public void bindGifts(StarsController.GiftsList giftsList, long wornGiftId) {
            final ArrayList<TL_stars.SavedStarGift> orbitGifts = new ArrayList<>(MAX_ORBIT_GIFTS);
            if (giftsList != null && giftsList.gifts != null) {
                for (int i = 0; i < giftsList.gifts.size() && orbitGifts.size() < MAX_ORBIT_GIFTS; i++) {
                    final TL_stars.SavedStarGift savedGift = giftsList.gifts.get(i);
                    if (savedGift == null || savedGift.unsaved || !savedGift.pinned_to_top || !(savedGift.gift instanceof TL_stars.TL_starGiftUnique)) {
                        continue;
                    }
                    final TL_stars.TL_starGiftUnique uniqueGift = (TL_stars.TL_starGiftUnique) savedGift.gift;
                    if (uniqueGift.id != wornGiftId && orbitDocument(uniqueGift) != null) {
                        orbitGifts.add(savedGift);
                    }
                }
            }
            if (orbitGifts.size() == this.slots.size()) {
                boolean same = true;
                for (int i = 0; i < orbitGifts.size(); i++) {
                    final TL_stars.SavedStarGift gift = orbitGifts.get(i);
                    if (gift.saved_id != this.slots.get(i).savedGift.saved_id || gift.msg_id != this.slots.get(i).savedGift.msg_id) {
                        same = false;
                        break;
                    }
                }
                if (same) {
                    return;
                }
            }
            onDetached();
            this.slots.clear();
            this.positionsCount = -1;
            for (int i = 0; i < orbitGifts.size(); i++) {
                final TL_stars.SavedStarGift savedGift = orbitGifts.get(i);
                final TLRPC.Document document = orbitDocument(savedGift.gift);
                final OrbitGiftSlot orbitGiftSlot = new OrbitGiftSlot(this.hostView, savedGift, i, orbitGifts.size());
                orbitGiftSlot.imageReceiver.setFileLoadingPriority(FileLoader.PRIORITY_HIGH);
                final org.telegram.messenger.SvgHelper.SvgDrawable svgThumb = document != null ? org.telegram.messenger.DocumentObject.getSvgThumb(document, Theme.key_windowBackgroundGray, 0.3f) : null;
                final TLRPC.PhotoSize thumbSize = document != null ? FileLoader.getClosestPhotoSizeWithSize(document.thumbs, AndroidUtilities.dp(64)) : null;
                orbitGiftSlot.imageReceiver.setImage(
                    ImageLocation.getForDocument(document), "96_96_nolimit_pcache",
                    thumbSize != null ? ImageLocation.getForDocument(thumbSize, document) : null, "96_96",
                    svgThumb, 0L, (String) null, savedGift, 0
                );
                if (this.hostView.isAttachedToWindow()) {
                    orbitGiftSlot.imageReceiver.onAttachedToWindow();
                }
                this.slots.add(orbitGiftSlot);
            }
            if (this.openStartMs == 0) {
                this.openStartMs = SystemClock.uptimeMillis();
            }
            this.hostView.invalidate();
        }

        /** iOS loads the pinned collectibles around the avatar, then gently floats each one in place. */
        private static final int INNER_GIFT_COUNT = 4;
        private static final int MAX_PLAYING_GIFTS = 8;

        private void updatePositions(float cx, float cy, float avatarRadius, float minY, int width, int height) {
            final int count = this.slots.size();
            if (count == 0 || width <= 0 || height <= 0) {
                return;
            }
            if (this.positionsWidth == width && this.positionsHeight == height && this.positionsCount == count
                    && Math.abs(this.positionsAvatarRadius - avatarRadius) < AndroidUtilities.dpf2(0.5f)
                    && Math.abs(this.positionsMinY - minY) < AndroidUtilities.dpf2(0.5f)) {
                return;
            }
            this.positionsWidth = width;
            this.positionsHeight = height;
            this.positionsCount = count;
            this.positionsAvatarRadius = avatarRadius;
            this.positionsMinY = minY;

            final float edge = AndroidUtilities.dpf2(5.0f);
            final float itemSize = AndroidUtilities.dpf2(32.0f);
            final float topEdge = Math.max(edge, Math.max(AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(4.0f), minY - avatarRadius * 2.2f));
            final float bottomEdge = Math.min(height - edge, cy + avatarRadius + AndroidUtilities.dpf2(170.0f));
            final float titleWidth = Math.min(width - edge * 2.0f, AndroidUtilities.dpf2(240.0f));
            final RectF titleRect = new RectF(
                cx - titleWidth * 0.5f,
                cy + avatarRadius + AndroidUtilities.dpf2(6.0f),
                cx + titleWidth * 0.5f,
                cy + avatarRadius + AndroidUtilities.dpf2(106.0f)
            );
            final Random random = new Random(this.positionSeed ^ (((long) width) << 32) ^ height ^ ((long) count * 0x9E3779B97F4A7C15L));
            final ArrayList<OrbitPosition> positions = new ArrayList<>(count);
            final int innerCount = Math.min(INNER_GIFT_COUNT, count);
            final int maxAttempts = count * 200;
            final float maxPossibleDistance = (float) Math.hypot(width, height) * 0.5f;
            final float minimumDistance = AndroidUtilities.dpf2(42.0f);
            int leftPositions = 0;
            int rightPositions = 0;
            int attempts = 0;

            while (positions.size() < count && attempts < maxAttempts) {
                attempts++;
                final boolean inner = positions.size() < innerCount;
                final boolean left = inner ? rightPositions > leftPositions : rightPositions >= leftPositions;
                final float minFactor = inner ? 1.4f : 2.5f;
                final float maxFactor = inner ? 2.2f : 3.6f;
                final float distance = (minFactor + (maxFactor - minFactor) * random.nextFloat()) * avatarRadius;
                final float angle = (left ? (float) Math.PI * 0.5f : (float) -Math.PI * 0.5f) + (float) Math.PI * random.nextFloat();
                final float x = cx + distance * (float) Math.cos(angle);
                final float y = cy + distance * (float) Math.sin(angle);
                final float scale = inner ? 1.15f - 0.35f * random.nextFloat()
                    : 1.15f - Math.min(distance / Math.max(1.0f, maxPossibleDistance), 1.0f) * 0.45f;
                final float half = itemSize * scale * 0.5f;
                final RectF candidate = new RectF(x - half, y - half, x + half, y + half);
                if (candidate.left < edge || candidate.right > width - edge || candidate.top < topEdge || candidate.bottom > bottomEdge) {
                    continue;
                }
                if (RectF.intersects(candidate, titleRect)) {
                    continue;
                }
                final float topButtonsBottom = AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(64.0f);
                if (candidate.top < topButtonsBottom && (candidate.left < AndroidUtilities.dpf2(72.0f) || candidate.right > width - AndroidUtilities.dpf2(72.0f))) {
                    continue;
                }
                if (Math.hypot(x - cx, y - cy) < avatarRadius + half + AndroidUtilities.dpf2(4.0f)) {
                    continue;
                }
                boolean overlaps = false;
                final float effectiveMinDistance = positions.size() > 5 ? Math.max(minimumDistance * 0.7f, AndroidUtilities.dpf2(10.0f)) : minimumDistance;
                for (OrbitPosition position : positions) {
                    if (Math.hypot(position.x - x, position.y - y) < effectiveMinDistance) {
                        overlaps = true;
                        break;
                    }
                }
                if (overlaps) {
                    continue;
                }
                positions.add(new OrbitPosition(x - cx, y - cy, scale));
                if (x < cx) {
                    leftPositions++;
                } else {
                    rightPositions++;
                }
            }

            for (int i = 0; i < this.slots.size(); i++) {
                final OrbitGiftSlot slot = this.slots.get(i);
                slot.hasPosition = i < positions.size();
                if (slot.hasPosition) {
                    final OrbitPosition position = positions.get(i);
                    slot.offsetX = position.x;
                    slot.offsetY = position.y;
                    slot.baseScale = position.scale;
                }
            }
        }

        public void stepAndProject(float cx, float cy, float avatarRadius, float minY, float collapse, float expand) {
            final int count = this.slots.size();
            if (count == 0) {
                return;
            }
            final long now = SystemClock.uptimeMillis();
            if (this.openStartMs == 0) {
                this.openStartMs = now;
            }
            final int width = this.hostView.getWidth();
            final int height = this.hostView.getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            final boolean reduceMotion = org.telegram.messenger.SharedConfig.getDevicePerformanceClass() == org.telegram.messenger.SharedConfig.PERFORMANCE_CLASS_LOW
                || !org.telegram.messenger.LiteMode.isEnabled(org.telegram.messenger.LiteMode.FLAG_ANIMATED_EMOJI_CHAT);
            final float open = UtilitiesClamp01((now - this.openStartMs) / 420.0f);
            final float openEase = 1.0f - ((float) Math.pow(1.0d - open, 3.0d));
            final float collapseK = UtilitiesClamp01(collapse / 0.7f);
            final float shrink = 1.0f - (collapseK * collapseK);
            final float expandGrow = 1.0f + (0.35f * expand);
            final float visibility = (1.0f - collapseK) * openEase * (1.0f - UtilitiesClamp01(1.4f * expand));
            final float seconds = (now - this.openStartMs) / 1000.0f;
            this.animationSeconds = seconds;
            this.reduceMotion = reduceMotion;

            // Count gifts per ring using ProfileOrbit.swift assignment: ring = [1, 0, 2][i % 3]
            final int[] ringTotals = new int[3];
            final int[] ringCursors = new int[3];
            for (int i = 0; i < count; i++) {
                ringTotals[RING_ORDER[i % 3]]++;
            }
            // ProfileOrbit.swift crowdScale: 1.0 (<=3), max(0.5, 0.92 - 0.06*(n-4))
            final float crowdScale = count <= 3 ? 1.0f : Math.max(0.5f, 0.92f - 0.06f * (count - 4));
            final float maxHalfW = Math.max(avatarRadius * 1.45f, width * 0.46f);
            final float widthScale = Math.min(1.0f, maxHalfW / AndroidUtilities.dpf2(RING_RADIUS_PT[2]));
            final float edge = AndroidUtilities.dpf2(8.0f);
            final float liveGlow = Math.min(1.0f, 0.25f * clubFactor * clubBass + 0.55f * clubFactor * clubBeat);
            final float speedBoost = 1.0f + 0.45f * clubFactor;
            final float dt = (paused || lastStepMs == 0L) ? 0.0f : Math.min(0.05f, Math.max(0.0f, (now - lastStepMs) / 1000.0f));
            if (!paused) {
                lastStepMs = now;
            }
            this.avatarCenterX = cx;
            this.avatarCenterY = cy;
            this.avatarRadius = avatarRadius;
            // ProfileOrbit.formation(): the ring keeps spinning while a gift is held, and lags are corrected on release.
            ringSpinVel *= (float) Math.exp(-dt / 1.4);
            ringSpin += ringSpinVel * dt;

            int playing = 0;
            for (int i = 0; i < count; i++) {
                final OrbitGiftSlot slot = this.slots.get(i);
                final int ring = RING_ORDER[i % 3];
                final int inRingIdx = ringCursors[ring]++;
                final int inRingTotal = Math.max(1, ringTotals[ring]);

                // Distribute evenly around each tilted ring with a nice asymmetrical seed phase
                final float baseAngle = (float) ((2.0 * Math.PI * inRingIdx) / inRingTotal)
                    + (ring == 0 ? 0.35f : (ring == 1 ? -0.52f : 1.05f));
                // ProfileOrbit.formation(): gifts are nudged apart by up to 0.55 rad while the ring re-forms.
                final float formationEase = 1.0f - UtilitiesClamp01((0.42f - openEase) / 0.42f);
                final float formationLag = (inRingIdx % 2 == 0 ? 0.55f : -0.55f) * (1.0f - formationEase);
                final float angle = reduceMotion ? (baseAngle + formationLag)
                    : (baseAngle + formationLag + seconds * RING_SPEED_RAD[ring] * speedBoost + ringSpin);

                final float baseRadiusPx = AndroidUtilities.dpf2(RING_RADIUS_PT[ring]) * widthScale;
                // profileGiftLiveBeat ripple propagating outward from avatar center
                final float delay = baseRadiusPx / Math.max(1f, AndroidUtilities.dpf2(650f));
                final float lag = Math.max(0f, (seconds % 1.25f) - delay);
                final float ripple = clubFactor > 0.01f
                    ? (float) (Math.exp(-lag / 0.32f) * Math.sin(lag * 13.0f)) * clubFactor * (0.35f + 0.65f * clubBeat)
                    : 0f;
                final float radiusFactor = (1.0f + 0.12f * ripple + 0.02f * clubFactor * clubBass) * openEase * shrink * expandGrow;
                final float rPx = baseRadiusPx * radiusFactor;

                final double tiltRad = Math.toRadians(RING_TILT_DEG[ring]);
                final double rollRad = Math.toRadians(RING_ROLL_DEG[ring]);
                final float cosA = (float) Math.cos(angle);
                final float sinA = (float) Math.sin(angle);
                final float sinT = (float) Math.sin(tiltRad);
                final float cosT = (float) Math.cos(tiltRad);

                final float x0 = cosA * rPx;
                final float y0 = sinA * rPx * sinT;
                final float z0 = sinA * rPx * cosT; // >= 0 near half (frontContainer, in front of avatar), < 0 far half (back)

                final float cosR = (float) Math.cos(rollRad);
                final float sinR = (float) Math.sin(rollRad);
                final float rx = x0 * cosR - y0 * sinR;
                final float ry = x0 * sinR + y0 * cosR;

                // ProfileOrbit.swift perspective: scale = 1 + 0.32 * (z / R) * (1 - lift), z normalised by the ring.
                final float zNorm = rPx > 1f ? (z0 / rPx) : 0f; // -1 (far) .. +1 (near)
                final float lift = UtilitiesClamp01(slot.held);
                final float perspScale = (1.0f + 0.32f * zNorm * (1.0f - lift)) * 0.92f;
                final float collapseScale = ((0.45f * shrink) + 0.55f) * expandGrow;

                slot.hasPosition = true;
                slot.ringSizeDp = RING_SIZE_PT[ring];
                slot.offsetX = rx;
                slot.offsetY = ry;
                slot.drawX = Math.max(edge, Math.min(width - edge, cx + rx));
                slot.drawY = Math.max(Math.max(edge, AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(4f)), Math.min(height - edge, cy + ry));
                slot.depthZ = z0;
                slot.drawScale = crowdScale * perspScale * collapseScale * (1.0f + 0.08f * liveGlow);
                // Gently dim far-back gifts slightly for natural 3D depth separation
                final float depthAlpha = zNorm < 0f ? (0.76f + 0.24f * (1.0f + zNorm)) : 1.0f;
                slot.drawAlpha = visibility * depthAlpha;
                slot.drawGlow = liveGlow;
                slot.drawRotation = reduceMotion ? 0.0f : (float) Math.sin(seconds * 2.1 + slot.animationPhase) * (3.0f + 2.5f * clubFactor);

                // ProfileOrbit.swift grab: the gift follows the finger on a 3x-magnified spring (k = 260, damping 90),
                // tethered to its ring position so a released gift snaps and overshoots back.
                if (slot == grabbedSlot) {
                    slot.held = Math.min(1.0f, slot.held + dt / 0.12f);
                    final float targetX = grabX - slot.drawX;
                    final float targetY = grabY - slot.drawY;
                    final float ax = (targetX - slot.grabX) * GRAB_SPRING_K - slot.velX * GRAB_DAMPING;
                    final float ay = (targetY - slot.grabY) * GRAB_SPRING_K - slot.velY * GRAB_DAMPING;
                    slot.velX += ax * dt;
                    slot.velY += ay * dt;
                    slot.grabX += slot.velX * dt;
                    slot.grabY += slot.velY * dt;
                } else if (slot.held > 0.0f) {
                    slot.held = Math.max(0.0f, slot.held - dt / 0.35f);
                    final float ax = -slot.grabX * GRAB_SPRING_K - slot.velX * GRAB_DAMPING;
                    final float ay = -slot.grabY * GRAB_SPRING_K - slot.velY * GRAB_DAMPING;
                    slot.velX += ax * dt;
                    slot.velY += ay * dt;
                    slot.grabX += slot.velX * dt;
                    slot.grabY += slot.velY * dt;
                }
                if (slot.held > 0.0f || Math.abs(slot.grabX) > 0.5f || Math.abs(slot.grabY) > 0.5f) {
                    // reach = 1.1: a held gift may travel 1.1 rings out, then it is restrained.
                    final float maxReach = AndroidUtilities.dpf2(RING_RADIUS_PT[2]) * 1.1f * widthScale;
                    final float glen = (float) Math.hypot(slot.grabX, slot.grabY);
                    if (glen > maxReach) {
                        slot.grabX *= maxReach / glen;
                        slot.grabY *= maxReach / glen;
                        slot.velX *= 0.4f;
                        slot.velY *= 0.4f;
                    }
                    slot.offsetX += slot.grabX;
                    slot.offsetY += slot.grabY;
                    slot.drawX = Math.max(edge, Math.min(width - edge, slot.drawX + slot.grabX));
                    slot.drawY = Math.max(edge, Math.min(height - edge, slot.drawY + slot.grabY));
                }

                // Squash springs back: tau = 0.08 s
                final float relax = 1.0f - (float) Math.exp(-dt / 0.08f);
                slot.squashX += (1.0f - slot.squashX) * relax;
                slot.squashY += (1.0f - slot.squashY) * relax;

                // Snow globe stirred by the drop's own motion; a beat kicks it.
                slot.sparkles.step(dt, slot.drawX, slot.drawY,
                    Math.max(1.0f, slot.drawScale * AndroidUtilities.dpf2(slot.ringSizeDp) * 0.5f),
                    slot.held, 0.6f * clubFactor * clubBeat);
                final org.telegram.ui.Components.RLottieDrawable lottie = slot.imageReceiver.getLottieAnimation();
                final boolean play = !paused && !reduceMotion && slot.drawAlpha > 0.5f && playing < MAX_PLAYING_GIFTS
                        && this.hostView.isAttachedToWindow() && this.hostView.getVisibility() == View.VISIBLE
                        && this.hostView.getWindowVisibility() == View.VISIBLE
                        && org.telegram.messenger.ApplicationLoader.isScreenOn
                        && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused;
                slot.imageReceiver.setAllowStartLottieAnimation(play);
                if (lottie != null) {
                    if (play) {
                        playing++;
                        lottie.setAutoRepeat(1);
                        if (!lottie.isRunning()) {
                            lottie.start();
                        }
                    } else {
                        if (lottie.isRunning()) {
                            lottie.stop();
                        }
                    }
                } else if (play) {
                    playing++;
                }
            }
            strike(visibility);
            if (avatarBounceVel != 0f || avatarBounce != 0f) {
                final float k = 420.0f, c = 26.0f;
                avatarBounceVel += (-k * avatarBounce - c * avatarBounceVel) * dt;
                avatarBounce += avatarBounceVel * dt;
                if (Math.abs(avatarBounce) < 0.01f && Math.abs(avatarBounceVel) < 0.05f) {
                    avatarBounce = 0f;
                    avatarBounceVel = 0f;
                }
            }
            if (!paused && visibility > 0.01f && (!reduceMotion || open < 1.0f) && this.hostView.isAttachedToWindow()
                    && this.hostView.getVisibility() == View.VISIBLE && this.hostView.getWindowVisibility() == View.VISIBLE
                    && org.telegram.messenger.ApplicationLoader.isScreenOn
                    && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                if (open < 0.999f || clubFactor > 0.01f) {
                    this.hostView.postInvalidateOnAnimation();
                } else {
                    // Smooth ~30 fps idle 3D elliptical orbit rotation
                    this.hostView.postInvalidateDelayed(33L);
                }
            }
        }

        public void drawHemisphere(Canvas canvas, boolean front) {
            if (this.slots.isEmpty()) {
                return;
            }
            for (int i = 0; i < this.slots.size(); i++) {
                final OrbitGiftSlot slot = this.slots.get(i);
                if (!slot.hasPosition || slot.drawAlpha <= 0.02f) {
                    continue;
                }
                // Near half (z >= 0) draws in front of avatar; far half (z < 0) behind avatar (ProfileOrbit.swift)
                final boolean isNear = slot.depthZ >= 0.0f;
                if (isNear != front) {
                    continue;
                }
                final float size = slot.drawScale * AndroidUtilities.dpf2(slot.ringSizeDp)
                    * (1.0f + 0.16f * slot.held);
                final float half = size * 0.5f;
                // Squash dents from strike(): the drop is compressed along the contact axis.
                final float squashX = slot.squashX
                    + 0.12f * (1.0f - slot.squashX) * Math.abs((float) Math.cos(slot.animationPhase));
                final float squashY = 2.0f - slot.squashY - (slot.squashX - 1.0f);
                canvas.save();
                final boolean usedAgsl = Build.VERSION.SDK_INT >= 33 && !reduceMotion
                    && drawGiftDropShader(
                        canvas, slot.drawX, slot.drawY, half * 1.18f,
                        this.animationSeconds + slot.animationPhase, 0.55f + 0.35f * slot.held,
                        isNear ? 0.0f : 0.12f, slot.held, slot.drawGlow, slot.drawAlpha,
                        false, slot.backdropTint
                    );
                if (!usedAgsl && slot.drawGlow > 0.02f) {
                    final float haloR = size * (0.95f + 0.25f * slot.drawGlow);
                    // ProfileGiftDrop halo: exp(-d/w) * (0.18 + 0.18 * glow) — zero-alloc 3-ring soft glow
                    final float baseA = (0.18f + 0.18f * slot.drawGlow) * slot.drawGlow * slot.drawAlpha;
                    glowPaint.setShader(null);
                    glowPaint.setColor(ColorUtils.setAlphaComponent(slot.backdropTint, Math.min(255, Math.round(255f * baseA * 0.28f))));
                    canvas.drawCircle(slot.drawX, slot.drawY, haloR, glowPaint);
                    glowPaint.setColor(ColorUtils.setAlphaComponent(slot.backdropTint, Math.min(255, Math.round(255f * baseA * 0.42f))));
                    canvas.drawCircle(slot.drawX, slot.drawY, haloR * 0.72f, glowPaint);
                    glowPaint.setColor(ColorUtils.setAlphaComponent(slot.backdropTint, Math.min(255, Math.round(255f * baseA * 0.55f))));
                    canvas.drawCircle(slot.drawX, slot.drawY, haloR * 0.48f, glowPaint);
                }
                // Snow globe: back stars drift behind the gift sticker, front stars in front of it (ProfileGiftDrop.metal).
                drawSparkles(canvas, slot, size, false);
                if (slot.drawRotation != 0.0f) {
                    canvas.rotate(slot.drawRotation, slot.drawX, slot.drawY);
                }
                if (Math.abs(squashX - 1.0f) > 0.002f || Math.abs(squashY - 1.0f) > 0.002f) {
                    canvas.translate(slot.drawX, slot.drawY);
                    canvas.scale(squashX, Math.max(0.6f, squashY));
                    canvas.translate(-slot.drawX, -slot.drawY);
                }
                slot.imageReceiver.setAlpha(slot.drawAlpha);
                slot.imageReceiver.setImageCoords(slot.drawX - half, slot.drawY - half, size, size);
                slot.imageReceiver.draw(canvas);
                drawSparkles(canvas, slot, size, true);
                if (usedAgsl) {
                    drawGiftDropShader(
                        canvas, slot.drawX, slot.drawY, half * 1.18f,
                        this.animationSeconds + slot.animationPhase, 0.55f + 0.35f * slot.held,
                        isNear ? 0.0f : 0.12f, slot.held, slot.drawGlow, slot.drawAlpha,
                        true, slot.backdropTint
                    );
                } else {
                    drawGlassDrop(canvas, slot, size, slot.drawAlpha);
                }
                canvas.restore();
            }
        }

        public boolean onTouchEvent(MotionEvent motionEvent, float f, float f2, float f3, float f4, float f5) {
            final int action = motionEvent.getActionMasked();
            if (this.slots.isEmpty() || f4 > 0.65f || f5 > 0.4f) {
                this.pressedSlot = null;
                return false;
            }
            final float x = motionEvent.getX();
            final float y = motionEvent.getY();
            if (action == MotionEvent.ACTION_DOWN) {
                this.pressedSlot = findHitSlot(x, y);
                this.downX = x;
                this.downY = y;
                if (this.pressedSlot != null) {
                    onTouchDown(this.pressedSlot, x, y);
                }
                return this.pressedSlot != null;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                if (this.pressedSlot == null) {
                    return false;
                }
                if (Math.hypot(x - this.downX, y - this.downY) > AndroidUtilities.touchSlop) {
                    onTouchMove(x, y);
                    return true;
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                final OrbitGiftSlot pressed = this.pressedSlot;
                this.pressedSlot = null;
                final OrbitGiftSlot released = onTouchUp(x, y);
                if (pressed != null && pressed == released && this.clickListener != null
                        && Math.hypot(x - this.downX, y - this.downY) <= AndroidUtilities.touchSlop) {
                    this.clickListener.onGiftClick(pressed.savedGift);
                    return true;
                }
                return pressed != null;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                final boolean handled = this.pressedSlot != null;
                this.pressedSlot = null;
                onTouchCancel();
                return handled;
            }
            return this.pressedSlot != null;
        }

        /**
         * ProfileOrbit.swift strike(): gifts push each other apart (gap = ra + rb + 4) with a force proportional to
         * the overlap and to their depth, dent each other's squash, and a gift driven into the avatar bounces it.
         */
        private void strike(float visibility) {
            final int n = this.slots.size();
            if (n < 2 && avatarBounce == 0f) {
                return;
            }
            for (int i = 0; i < n; i++) {
                final OrbitGiftSlot a = this.slots.get(i);
                if (!a.hasPosition || a.drawAlpha <= 0.02f) {
                    continue;
                }
                final float ra = a.drawScale * AndroidUtilities.dpf2(a.ringSizeDp) * 0.5f;
                for (int j = i + 1; j < n; j++) {
                    final OrbitGiftSlot b = this.slots.get(j);
                    if (!b.hasPosition || b.drawAlpha <= 0.02f) {
                        continue;
                    }
                    final float rb = b.drawScale * AndroidUtilities.dpf2(b.ringSizeDp) * 0.5f;
                    final float dx = b.drawX - a.drawX;
                    final float dy = b.drawY - a.drawY;
                    final float dist = (float) Math.hypot(dx, dy);
                    final float gap = ra + rb + AndroidUtilities.dpf2(4.0f);
                    final float overlap = gap - dist;
                    if (overlap <= 0.0f || dist < 0.001f) {
                        continue;
                    }
                    final float depth = Math.max(0.2f, Math.min(1.0f, 0.5f + 0.5f * ((a.depthZ + b.depthZ) / Math.max(1.0f, ra + rb))));
                    final float closing = (a.velX * dx + a.velY * dy) < 0.0f ? -1.0f : 1.0f;
                    final float force = (260.0f * overlap - 40.0f * Math.min(closing * 40.0f, 0.0f)) * depth;
                    final float nx = dx / dist, ny = dy / dist;
                    final float push = force * 0.0006f;
                    if (a != grabbedSlot) {
                        a.drawX -= nx * push;
                        a.drawY -= ny * push;
                        a.velX -= nx * push * 8.0f;
                        a.velY -= ny * push * 8.0f;
                    }
                    if (b != grabbedSlot) {
                        b.drawX += nx * push;
                        b.drawY += ny * push;
                        b.velX += nx * push * 8.0f;
                        b.velY += ny * push * 8.0f;
                    }
                    // Squash dents: each is compressed along the line of contact.
                    final float dent = Math.min(0.22f, overlap / gap * 0.5f);
                    a.squashX = Math.max(a.squashX, 1.0f + dent * Math.abs(nx));
                    a.squashY = Math.max(a.squashY, 1.0f + dent * Math.abs(ny));
                    b.squashX = Math.max(b.squashX, 1.0f + dent * Math.abs(nx));
                    b.squashY = Math.max(b.squashY, 1.0f + dent * Math.abs(ny));
                }
                // A gift driven into the avatar pushes it: bounce radius = avR + r * 0.7.
                final float adx = a.drawX - avatarCenterX;
                final float ady = a.drawY - avatarCenterY;
                final float adist = (float) Math.hypot(adx, ady);
                final float aGap = avatarRadius + ra + a.drawScale * AndroidUtilities.dpf2(2.0f);
                if (adist < aGap && a == grabbedSlot && visibility > 0.4f) {
                    final float pushed = (aGap - adist) * 0.02f;
                    avatarBounceVel += pushed;
                    if (avatarBounceVel < -0.001f) {
                        avatarBounceVel = -avatarBounceVel;
                    }
                }
            }
        }

        /** ProfileCollapse drives the avatar's bounce offset (points) after a gift strikes it. */
        public float getAvatarBounceOffset() {
            return avatarBounce * AndroidUtilities.dpf2(6.0f);
        }

        public boolean isGrabbing() {
            return grabbedSlot != null;
        }

        /** ProfileGiftOrbitsView.spinArea: horizontal drag across the header spins the 3D orbit rings. */
        public void applyHorizontalSpin(float deltaXPx) {
            if (this.slots.isEmpty() || this.reduceMotion || this.paused) {
                return;
            }
            this.ringSpinVel = Math.max(-8.0f, Math.min(8.0f, this.ringSpinVel + deltaXPx * 0.0085f));
            if (this.hostView.isAttachedToWindow()) {
                this.hostView.invalidate();
            }
        }

        public void onTouchDown(OrbitGiftSlot slot, float x, float y) {
            this.grabbedSlot = slot;
            this.grabX = x;
            this.grabY = y;
            if (slot != null) {
                slot.velX = 0f;
                slot.velY = 0f;
            }
        }

        public void onTouchMove(float x, float y) {
            if (grabbedSlot != null) {
                // The held gift's ring keeps turning under it; throwing it on release spins the ring.
                ringSpinVel += (x - grabX) * 0.0006f;
            }
            grabX = x;
            grabY = y;
        }

        public OrbitGiftSlot onTouchUp(float x, float y) {
            final OrbitGiftSlot slot = grabbedSlot;
            grabbedSlot = null;
            if (slot != null) {
                slot.velX += (x - grabX) * 2.0f;
                slot.velY += (y - grabY) * 2.0f;
            }
            grabX = x;
            grabY = y;
            return slot;
        }

        public void onTouchCancel() {
            this.grabbedSlot = null;
        }

        /** ProfileGiftSparkles.packed: 16 seeded stars, drawn behind or in front of the gift's icon. */
        private void drawSparkles(Canvas canvas, OrbitGiftSlot slot, float size, boolean front) {
            if (this.reduceMotion) {
                return;
            }
            final float radius = size * 0.5f;
            final float big = UtilitiesClamp01(slot.held);
            final float spread = radius * (1.0f + 0.1f * clubBeat);
            for (GiftSparkles.Star star : slot.sparkles.stars) {
                if (star.front != front) {
                    continue;
                }
                final float presence = star.keep ? 1.0f : 1.0f - big;
                if (presence < 0.02f) {
                    continue;
                }
                final float twinkle = Math.min((0.5f + 0.5f * (float) Math.sin(
                    this.animationSeconds * star.rate + star.phase)) * presence * (1.0f + 0.8f * clubBeat), 1.0f);
                final float starSize = star.size * radius * (0.8f + 0.2f * twinkle)
                    * (star.keep ? 1.0f + 2.0f * big : 1.0f) * (1.0f + 0.45f * clubBeat);
                final float a = (0.35f + 0.55f * twinkle) * presence * slot.drawAlpha;
                if (a <= 0.01f || starSize <= 0.2f) {
                    continue;
                }
                final float sx = slot.drawX + star.x * spread;
                final float sy = slot.drawY + star.y * spread;
                sparklePaint.setAlpha(Math.round(255f * a));
                canvas.save();
                canvas.translate(sx, sy);
                final float angle = -(star.tilt + star.spin * (float) this.animationSeconds);
                canvas.rotate((float) Math.toDegrees(angle));
                // A four-point star: two crossed quads, brighter than a plain dot.
                final float arm = starSize;
                starPathLocal.rewind();
                starPathLocal.moveTo(0f, -arm * 2.0f);
                starPathLocal.quadTo(0f, 0f, arm * 2.0f, 0f);
                starPathLocal.quadTo(0f, 0f, 0f, arm * 2.0f);
                starPathLocal.quadTo(0f, 0f, -arm * 2.0f, 0f);
                starPathLocal.quadTo(0f, 0f, 0f, -arm * 2.0f);
                starPathLocal.close();
                canvas.drawPath(starPathLocal, sparklePaint);
                // Halo
                sparklePaint.setAlpha(Math.round(255f * a * 0.4f));
                canvas.drawCircle(0f, 0f, arm * 0.9f, sparklePaint);
                canvas.restore();
            }
        }

        private final android.graphics.Path starPathLocal = new android.graphics.Path();

        /**
         * ProfileGiftDrop.metal sphere pass: a frosted glass lens over the gift. Top-left rim light, a groove,
         * a glint, an oval specular at (-0.42, -0.55) with its bounce at (0.42, 0.52), a Fresnel edge, inner smoke,
         * and additive avatarRim / glassGlint edge lighting.
         */
        private void drawGlassDrop(Canvas canvas, OrbitGiftSlot slot, float size, float alpha) {
            final float r = size * 0.5f;
            final float cx = slot.drawX;
            final float cy = slot.drawY;
            if (r < 1.0f || alpha <= 0.02f) {
                return;
            }
            final float held = slot.held;

            // Inner smoke: the drop's own tint, darkened, under the icon (zero-alloc via unit shader).
            glassPaint.setStyle(Paint.Style.FILL);
            glassPaint.setShader(null);
            glassPaint.setColor(ColorUtils.setAlphaComponent(slot.backdropTint,
                Math.min(255, Math.round(52f * alpha * (0.45f + 0.55f * held)))));
            canvas.drawCircle(cx, cy, r, glassPaint);
            shaderMatrix.reset();
            shaderMatrix.setScale(r, r);
            shaderMatrix.postTranslate(cx, cy);
            unitDarkSmoke.setLocalMatrix(shaderMatrix);
            glassPaint.setShader(unitDarkSmoke);
            glassPaint.setAlpha(Math.min(255, Math.round(78f * alpha * (0.4f + 0.6f * held))));
            canvas.drawCircle(cx, cy, r, glassPaint);
            glassPaint.setShader(null);

            // Fresnel edge: a bright, thin ring that thickens at the silhouette.
            glassStroke.setStyle(Paint.Style.STROKE);
            glassStroke.setStrokeWidth(Math.max(0.6f, r * (0.10f + 0.06f * held)));
            glassStroke.setColor(ColorUtils.setAlphaComponent(Color.WHITE, Math.round((70f + 60f * held) * alpha)));
            canvas.drawCircle(cx, cy, r - glassStroke.getStrokeWidth() * 0.5f, glassStroke);

            // Groove: a second, darker circle just inside the rim.
            glassStroke.setStrokeWidth(Math.max(0.5f, r * 0.05f));
            glassStroke.setColor(ColorUtils.setAlphaComponent(Color.BLACK, Math.round(38f * alpha)));
            canvas.drawCircle(cx, cy, r * 0.86f, glassStroke);

            // Top-left rim light plus the avatarRim / glassGlint additive edge highlight.
            final float rimAngle = (float) Math.toRadians(215.0d);
            final float rimX = cx + (float) Math.cos(rimAngle) * r * 0.82f;
            final float rimY = cy + (float) Math.sin(rimAngle) * r * 0.82f;
            canvas.save();
            canvas.clipPath(circlePath(cx, cy, r));
            drawSpecular(canvas, rimX, rimY, r * 0.55f, r * 0.55f,
                Math.round((120f + 70f * held) * alpha));

            // Oval specular at (-0.42, -0.55) and its bounce at (0.42, 0.52).
            drawSpecular(canvas, cx - r * 0.42f, cy - r * 0.55f, r * 0.34f, r * 0.20f,
                Math.round((150f + 60f * held) * alpha));
            drawSpecular(canvas, cx + r * 0.42f, cy + r * 0.52f, r * 0.22f, r * 0.12f,
                Math.round(60f * alpha));

            // A glint that sweeps as the gift turns.
            final float glintA = slot.animationPhase + this.animationSeconds * 0.9f;
            final float gx = cx + (float) Math.cos(glintA) * r * 0.62f;
            final float gy = cy + (float) Math.sin(glintA * 0.7f) * r * 0.62f;
            drawSpecular(canvas, gx, gy, r * 0.10f, r * 0.05f, Math.round(90f * alpha));
            canvas.restore();
            glassPaint.setShader(null);
        }

        private void drawSpecular(Canvas canvas, float x, float y, float rx, float ry, int a) {
            if (a <= 2 || rx <= 0.1f || ry <= 0.1f) {
                return;
            }
            shaderMatrix.reset();
            shaderMatrix.setScale(rx, ry);
            shaderMatrix.postTranslate(x, y);
            unitWhiteGlow.setLocalMatrix(shaderMatrix);
            glassPaint.setShader(unitWhiteGlow);
            glassPaint.setAlpha(Math.min(255, a));
            canvas.drawCircle(x, y, Math.max(rx, ry), glassPaint);
            glassPaint.setShader(null);
        }

        private android.graphics.Path circlePath(float cx, float cy, float r) {
            glassPath.rewind();
            glassPath.addCircle(cx, cy, r, android.graphics.Path.Direction.CW);
            return glassPath;
        }

        /**
         * profileGiftDropPlacement: the spread a collapse/stretch pushes the drops out to, the scatter a sheet
         * throws them into, and the suck spiral that pulls them back into the avatar.
         */
        public static final class GiftDropPlacement {
            /** spreadTarget = max(stretch, 0) * (0.45 + 0.12 * ring); dur = 0.34 + 0.04 * ring, bounce 0.18. */
            public static float spreadTarget(float stretch, int ring) {
                return Math.max(stretch, 0.0f) * (0.45f + 0.12f * ring);
            }

            public static float spreadDuration(int ring) {
                return 0.34f + 0.04f * ring;
            }

            /** scatter: 300dp reach, out 0.3 + 0.03 * ring, back 0.6 + 0.07 * ring with bounce 0.3. */
            public static float scatterReach() {
                return AndroidUtilities.dpf2(300.0f);
            }

            public static float scatterDurationOut(int ring) {
                return 0.3f + 0.03f * ring;
            }

            public static float scatterDurationBack(int ring) {
                return 0.6f + 0.07f * ring;
            }

            /**
             * suck: a spiral — delay = 0.3 * min(dist / 250, 1), 1.3 turns scaled by the easing and signed by the
             * side the drop sits on, its radius shrinking as it is sucked in.
             */
            public static float suckDelay(float distance) {
                return 0.3f * Math.min(distance / AndroidUtilities.dpf2(250.0f), 1.0f);
            }

            public static float suckTurn(float eased, float relativeX) {
                return 1.3f * eased * (relativeX >= 0.0f ? 1.0f : -1.0f);
            }

            public static float suckRadius(float radius, float eased, float sucked) {
                return radius * (1.0f - 0.2f * eased) * (1.0f - 0.7f * UtilitiesClamp01(sucked));
            }
        }

        public OrbitGiftSlot findHitSlot(float f, float f2) {
            float fDpf2 = AndroidUtilities.dpf2(24.0f);
            OrbitGiftSlot orbitGiftSlot = null;
            float f3 = -99.0f;
            for (int i = 0; i < this.slots.size(); i++) {
                OrbitGiftSlot orbitGiftSlot2 = this.slots.get(i);
                if (orbitGiftSlot2.hasPosition && orbitGiftSlot2.drawAlpha > 0.15f) {
                    float f4 = f - orbitGiftSlot2.drawX;
                    float f5 = f2 - orbitGiftSlot2.drawY;
                    if ((f4 * f4) + (f5 * f5) <= fDpf2 * fDpf2 && orbitGiftSlot2.depthZ >= f3) {
                        f3 = orbitGiftSlot2.depthZ;
                        orbitGiftSlot = orbitGiftSlot2;
                    }
                }
            }
            return orbitGiftSlot;
        }
    }
}
