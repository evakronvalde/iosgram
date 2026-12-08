package org.telegram.ui.ios;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

import androidx.annotation.ColorInt;

import org.telegram.messenger.AndroidUtilities;

/**
 * Port of GlassBackgroundView.generateLegacyGlassImage (GlassBackgroundComponent.swift 1260–1451 and 1453–1551):
 * the foreground of the pre-iOS 26 glass — two separate outer shadows and the rim — drawn straight onto the canvas
 * instead of a stretchable image (the image is a circle/rounded rect stretched at its centre, which is the same
 * shape drawn at the final size).
 *
 * Exact details carried over:
 *  * shadows: blur 30 / α 0.045 and blur 20 / α 0.01, no offset, from the shape inset by 0.25 pt, only outside it;
 *  * capsule rim (roundedRect(cornerRadius), the tab bar / buttons): the path is the capsule inset by lineWidth/2
 *    with the top-right and bottom-left corners at radius − 1.33·lineWidth, clipped to the capsule, stroked at the
 *    CoreGraphics default width 1 pt (the iOS code computes lineWidth 0.8·factor but never calls setLineWidth);
 *  * custom radii rim (customRoundedRect): uniform corners inset by lineWidth/2, stroked at lineWidth;
 *  * stroke colour / blend mode by the fill's HSB (IosGlass.legacyRim): OVERLAY for saturated bright fills.
 */
public final class IosGlassForeground {

    private IosGlassForeground() {}

    private static final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint overlayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path path = new Path();
    private static final Path clip = new Path();
    private static final RectF rect = new RectF();
    private static final float[] radii8 = new float[8];

    static {
        strokePaint.setStyle(Paint.Style.STROKE);
        overlayPaint.setStyle(Paint.Style.STROKE);
        overlayPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.OVERLAY));
    }

    /** Outer shadow #1 and #2 of the legacy image: {blurPt, alpha}. */
    public static final float[][] SHADOWS = {{30f, 0.045f}, {20f, 0.01f}};

    public static int shadowColor(int index, float alpha) {
        return Color.argb(Math.round(SHADOWS[index][1] * alpha * 255f), 0, 0, 0);
    }

    public static float shadowRadiusPx(int index) {
        return IosGlass.cgBlurToAndroidRadiusPx(SHADOWS[index][0]);
    }

    /** True when the stroke of this fill is overlay-blended (generateLegacyGlassImage: b >= 0.2 branch). */
    public static boolean isOverlay(@ColorInt int fill, boolean isDark) {
        final int r = Color.red(fill), g = Color.green(fill), bl = Color.blue(fill);
        final int max = Math.max(r, Math.max(g, bl));
        final int min = Math.min(r, Math.min(g, bl));
        final float b = max / 255f;
        final float s = max == 0 ? 0f : (max - min) / (float) max;
        final float a = Color.alpha(fill) / 255f;
        if (s == 0f && Math.abs(a - 0.7f) < 0.1f && !isDark) return false;
        if (s <= 0.3f && !isDark) return false;
        return b >= 0.2f;
    }

    // ---- #85 P1: baked shadows / rim ---------------------------------------------------------------------------
    // The two outer shadows (blur 30 / 20 pt ≈ 80 px on a 3× screen) were re-blurred by the GPU in every frame of every
    // glass (each scroll frame repaints the glass over the list), and the rim needed an anti-aliased clipPath. Both
    // depend only on the size of the shape, so they are rendered once into ALPHA_8 bitmaps and drawn as textures.
    // A shape whose size animates (lens, search field) keeps the live path: a token bucket stops re-baking per frame.

    private static final android.util.LruCache<String, android.graphics.Bitmap> bakeCache =
        new android.util.LruCache<String, android.graphics.Bitmap>(6 * 1024 * 1024) {
            @Override
            protected int sizeOf(String key, android.graphics.Bitmap value) {
                return value.getByteCount();
            }
        };

    public static void trimMemory() {
        bakeCache.evictAll();
    }
    private static final Paint bakeDrawPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static final Paint bakeOverlayPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static float bakeTokens = 10f;
    private static long bakeTokensTime;
    private static final StringBuilder keyBuilder = new StringBuilder();

    static {
        bakeOverlayPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.OVERLAY));
    }

    /** One bake per ~40 ms on average (bursts of up to 10 — a screen with many glass buttons opening). */
    private static boolean takeBakeToken() {
        final long now = android.os.SystemClock.uptimeMillis();
        if (bakeTokensTime != 0) {
            bakeTokens = Math.min(10f, bakeTokens + (now - bakeTokensTime) / 40f);
        }
        bakeTokensTime = now;
        if (bakeTokens >= 1f) {
            bakeTokens -= 1f;
            return true;
        }
        return false;
    }

    private static int shadowPadPx() {
        // blur extent: 3σ, σ = 0.57735·radius + 0.5 (Skia's radius → sigma)
        final float r = Math.max(shadowRadiusPx(0), shadowRadiusPx(1));
        return (int) Math.ceil(3f * (0.57735f * r + 0.5f)) + 2;
    }

    private static final android.graphics.Rect nineSrc = new android.graphics.Rect();
    private static final android.graphics.RectF nineDst = new android.graphics.RectF();

    /**
     * 32d PERF-35: Draws both legacy shadows of a rounded rect from a 9-slice cached ALPHA_8 bitmap keyed only by corner radius.
     * Eliminates per-size full-view bitmap allocation and BlurMaskFilter re-bakes when glass cards stretch or resize.
     */
    public static boolean drawShadowsBaked(Canvas canvas, android.graphics.Rect b, float radius, float alpha) {
        final int w = b.width(), h = b.height();
        if (w <= 0 || h <= 0 || alpha <= 0f || w > 4096 || h > 4096) return w > 0 && h > 0 && alpha <= 0f;
        final int r = Math.round(Math.min(radius, Math.min(w, h) / 2f));
        final int pad = shadowPadPx();
        final int stretch = 8;
        final int minNine = r * 2 + stretch;
        final float total = SHADOWS[0][1] + SHADOWS[1][1];
        bakeDrawPaint.setColor(Color.argb(Math.max(0, Math.min(255, Math.round(total * alpha * 255f))), 0, 0, 0));

        if (w >= minNine && h >= minNine) {
            keyBuilder.setLength(0);
            keyBuilder.append("s9_r").append(r);
            final String key = keyBuilder.toString();
            android.graphics.Bitmap bmp = bakeCache.get(key);
            final int tplBody = r * 2 + stretch;
            if (bmp == null) {
                if (!takeBakeToken()) return false;
                try {
                    bmp = android.graphics.Bitmap.createBitmap(tplBody + pad * 2, tplBody + pad * 2, android.graphics.Bitmap.Config.ALPHA_8);
                    final Canvas c = new Canvas(bmp);
                    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                    final RectF rr = new RectF(pad, pad, pad + tplBody, pad + tplBody);
                    for (int i = 0; i < SHADOWS.length; i++) {
                        p.setColor(Color.argb(Math.round(SHADOWS[i][1] / total * 255f), 0, 0, 0));
                        p.setMaskFilter(new android.graphics.BlurMaskFilter(Math.max(0.5f, shadowRadiusPx(i)), android.graphics.BlurMaskFilter.Blur.NORMAL));
                        p.setXfermode(i == 0 ? null : new PorterDuffXfermode(PorterDuff.Mode.ADD));
                        c.drawRoundRect(rr, r, r, p);
                    }
                    bakeCache.put(key, bmp);
                } catch (Throwable e) {
                    return false;
                }
            }
            final int cap = pad + r;
            final int bw = bmp.getWidth(), bh = bmp.getHeight();
            final int[] sx = {0, cap, bw - cap, bw};
            final int[] sy = {0, cap, bh - cap, bh};
            final float[] dx = {b.left - pad, b.left + r, b.right - r, b.right + pad};
            final float[] dy = {b.top - pad, b.top + r, b.bottom - r, b.bottom + pad};
            for (int yi = 0; yi < 3; yi++) {
                for (int xi = 0; xi < 3; xi++) {
                    if (dx[xi + 1] <= dx[xi] || dy[yi + 1] <= dy[yi]) continue;
                    nineSrc.set(sx[xi], sy[yi], sx[xi + 1], sy[yi + 1]);
                    nineDst.set(dx[xi], dy[yi], dx[xi + 1], dy[yi + 1]);
                    canvas.drawBitmap(bmp, nineSrc, nineDst, bakeDrawPaint);
                }
            }
            return true;
        }

        keyBuilder.setLength(0);
        keyBuilder.append('s').append(w).append('x').append(h).append('r').append(r);
        final String key = keyBuilder.toString();
        android.graphics.Bitmap bmp = bakeCache.get(key);
        if (bmp == null) {
            if (!takeBakeToken()) return false;
            try {
                bmp = android.graphics.Bitmap.createBitmap(w + pad * 2, h + pad * 2, android.graphics.Bitmap.Config.ALPHA_8);
                final Canvas c = new Canvas(bmp);
                final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                final RectF rr = new RectF(pad, pad, pad + w, pad + h);
                for (int i = 0; i < SHADOWS.length; i++) {
                    p.setColor(Color.argb(Math.round(SHADOWS[i][1] / total * 255f), 0, 0, 0));
                    p.setMaskFilter(new android.graphics.BlurMaskFilter(Math.max(0.5f, shadowRadiusPx(i)), android.graphics.BlurMaskFilter.Blur.NORMAL));
                    p.setXfermode(i == 0 ? null : new PorterDuffXfermode(PorterDuff.Mode.ADD));
                    c.drawRoundRect(rr, r, r, p);
                }
                bakeCache.put(key, bmp);
            } catch (Throwable e) {
                return false;
            }
        }
        canvas.drawBitmap(bmp, b.left - pad, b.top - pad, bakeDrawPaint);
        return true;
    }

    /** The rim from a cached alpha mask; false → draw it live ({@link #drawRim}). */
    public static boolean drawRimBaked(Canvas canvas, float left, float top, float right, float bottom, float[] radii,
                                       boolean capsule, float lineWidthPt, @ColorInt int fill, boolean isDark, float alpha) {
        final int color = IosGlass.legacyRim(fill, isDark);
        final int a = Math.round(Color.alpha(color) * alpha);
        if (a <= 0 || right <= left || bottom <= top) return true;
        final int w = (int) Math.ceil(right - left), h = (int) Math.ceil(bottom - top);
        if (w > 4096 || h > 4096 || left != Math.floor(left) || top != Math.floor(top)) return false;
        keyBuilder.setLength(0);
        keyBuilder.append('m').append(w).append('x').append(h).append(capsule ? 'c' : 'n').append(Math.round(lineWidthPt * 100));
        for (int i = 0; i < 4; i++) keyBuilder.append('_').append(Math.round(radii[i] * 4));
        final String key = keyBuilder.toString();
        android.graphics.Bitmap bmp = bakeCache.get(key);
        if (bmp == null) {
            if (!takeBakeToken()) return false;
            try {
                bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ALPHA_8);
                final Canvas c = new Canvas(bmp);
                final Paint saved = new Paint(strokePaint);
                strokePaint.setXfermode(null);
                drawRimShape(c, 0, 0, right - left, bottom - top, radii, capsule, lineWidthPt, strokePaint, 255);
                strokePaint.set(saved);
                bakeCache.put(key, bmp);
            } catch (Throwable e) {
                return false;
            }
        }
        final Paint paint = isOverlay(fill, isDark) ? bakeOverlayPaint : bakeDrawPaint;
        paint.setColor(Color.argb(a, 255, 255, 255));
        canvas.drawBitmap(bmp, left, top, paint);
        return true;
    }

    /**
     * @param radii tl, tr, br, bl in px (already clamped to the bounds)
     * @param capsule true for roundedRect(cornerRadius) glass (all radii equal to half the height)
     * @param lineWidthPt 0.8 × borderWidthFactor
     */
    public static void drawRim(Canvas canvas, float left, float top, float right, float bottom, float[] radii,
                               boolean capsule, float lineWidthPt, @ColorInt int fill, boolean isDark, float alpha) {
        final int color = IosGlass.legacyRim(fill, isDark);
        final int a = Math.round(Color.alpha(color) * alpha);
        if (a <= 0 || right <= left || bottom <= top) return;
        final Paint paint = isOverlay(fill, isDark) ? overlayPaint : strokePaint;
        drawRimShape(canvas, left, top, right, bottom, radii, capsule, lineWidthPt, paint, a);
    }

    private static void drawRimShape(Canvas canvas, float left, float top, float right, float bottom, float[] radii,
                                     boolean capsule, float lineWidthPt, Paint paint, int a) {
        final float lw = AndroidUtilities.dpf2(lineWidthPt);
        paint.setColor(Color.argb(a, 255, 255, 255));

        rect.set(left, top, right, bottom);
        setRadii(radii, 0);
        clip.reset();
        clip.addRoundRect(rect, radii8, Path.Direction.CW);

        rect.inset(lw / 2f, lw / 2f);
        path.reset();
        if (capsule) {
            paint.setStrokeWidth(AndroidUtilities.dpf2(1f));
            final float r = rect.height() / 2f;
            final float rs = Math.max(0f, r - lw * 1.33f);
            radii8[0] = radii8[1] = r;   // top-left
            radii8[2] = radii8[3] = rs;  // top-right
            radii8[4] = radii8[5] = r;   // bottom-right
            radii8[6] = radii8[7] = rs;  // bottom-left
            path.addRoundRect(rect, radii8, Path.Direction.CW);
        } else {
            paint.setStrokeWidth(lw);
            setRadii(radii, lw / 2f);
            path.addRoundRect(rect, radii8, Path.Direction.CW);
        }

        canvas.save();
        canvas.clipPath(clip);
        canvas.drawPath(path, paint);
        canvas.restore();
    }

    private static void setRadii(float[] r, float inset) {
        for (int i = 0; i < 4; i++) {
            final float v = Math.max(0f, r[i] - inset);
            radii8[i * 2] = v;
            radii8[i * 2 + 1] = v;
        }
    }
}
