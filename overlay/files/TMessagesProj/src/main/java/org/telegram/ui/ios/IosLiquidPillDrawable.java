package org.telegram.ui.ios;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import org.telegram.ui.ActionBar.Theme;

/**
 * Reusable iOS 26 Liquid Glass capsule/card drawable for filter pills, segmented buttons,
 * secondary/primary CTAs, and inline badges — soft translucent fill, inner top specular sheen,
 * and luminous hairline directional rim without flat opaque accent blobs.
 */
public final class IosLiquidPillDrawable extends Drawable {

    private final boolean selected;
    private final boolean dark;
    private final int tintColor;
    private final float radiusPx; // <= 0 means true capsule (height / 2)

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private int lastW = -1, lastH = -1;
    private int alpha = 255;

    public IosLiquidPillDrawable(boolean selected, boolean dark, int tintColor, float radiusDp) {
        this.selected = selected;
        this.dark = dark;
        this.tintColor = tintColor;
        this.radiusPx = radiusDp > 0f ? dp(radiusDp) : -1f;
        fillPaint.setStyle(Paint.Style.FILL);
        sheenPaint.setStyle(Paint.Style.FILL);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(Math.max(1f, dpf2(selected ? 0.9f : 0.66f)));
    }

    public static IosLiquidPillDrawable filterPill(boolean selected, boolean dark) {
        return new IosLiquidPillDrawable(selected, dark, IosColors.accent(), -1f);
    }

    public static IosLiquidPillDrawable filterPill(boolean selected) {
        return filterPill(selected, Theme.isCurrentThemeDark());
    }

    public static IosLiquidPillDrawable actionCapsule(boolean primary, boolean dark) {
        return new IosLiquidPillDrawable(primary, dark, IosColors.accent(), -1f);
    }

    public static IosLiquidPillDrawable card(boolean dark, float radiusDp) {
        return new IosLiquidPillDrawable(false, dark, 0, radiusDp);
    }

    private void rebuildShaders(int w, int h) {
        lastW = w;
        lastH = h;
        final int tintRgb = tintColor & 0x00FFFFFF;
        if (selected) {
            // Selected iOS 26 Liquid Glass: neutral elevated glass lens matching authentic IosGlass palette (no muddy/bluish tint)
            if (dark) {
                final int base = tintColor != 0
                    ? ColorUtils.blendARGB(0x422C2C2E, 0x48000000 | tintRgb, 0.28f)
                    : 0x4AFFFFFF;
                final int top = ColorUtils.blendARGB(base, 0x56FFFFFF, 0.24f);
                final int bot = ColorUtils.blendARGB(base, 0x24000000, 0.16f);
                fillPaint.setShader(new LinearGradient(0, 0, 0, h, top, bot, Shader.TileMode.CLAMP));
                sheenPaint.setShader(new LinearGradient(0, 0, 0, h * 0.45f, 0x22FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                final int rimTop = tintColor != 0
                    ? ColorUtils.blendARGB(0x6CFFFFFF, 0x80000000 | tintRgb, 0.25f)
                    : 0x6CFFFFFF;
                rimPaint.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{rimTop, 0x1EFFFFFF, 0x38FFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            } else {
                final int top = tintColor != 0
                    ? ColorUtils.blendARGB(0xF5FFFFFF, 0xF0000000 | tintRgb, 0.12f)
                    : 0xF7FFFFFF;
                final int bot = tintColor != 0
                    ? ColorUtils.blendARGB(0xE0FFFFFF, 0xDE000000 | tintRgb, 0.16f)
                    : 0xE6FFFFFF;
                fillPaint.setShader(new LinearGradient(0, 0, 0, h, top, bot, Shader.TileMode.CLAMP));
                sheenPaint.setShader(new LinearGradient(0, 0, 0, h * 0.46f, 0x88FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                final int rimTop = 0xFFFFFFFF;
                final int rimBot = tintColor != 0
                    ? (0x34000000 | tintRgb)
                    : 0x1E000000;
                rimPaint.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{rimTop, 0x10000000, rimBot},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            }
        } else {
            // Resting iOS 26 Liquid Glass: crystal-clear neutral frosted layer with hairline rim (matches IosGlass.legacyFill)
            if (dark) {
                fillPaint.setShader(new LinearGradient(0, 0, 0, h, 0xB8222224, 0xA81A1A1C, Shader.TileMode.CLAMP));
                sheenPaint.setShader(new LinearGradient(0, 0, 0, h * 0.42f, 0x12FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                rimPaint.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{0x38FFFFFF, 0x12FFFFFF, 0x20FFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            } else {
                fillPaint.setShader(new LinearGradient(0, 0, 0, h, 0xCCFFFFFF, 0xB4F7F7F9, Shader.TileMode.CLAMP));
                sheenPaint.setShader(new LinearGradient(0, 0, 0, h * 0.44f, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                rimPaint.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{0xCCFFFFFF, 0x12000000, 0x1E000000},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            }
        }
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        final Rect b = getBounds();
        final int w = b.width();
        final int h = b.height();
        if (w <= 0 || h <= 0) return;
        if (w != lastW || h != lastH) {
            rebuildShaders(w, h);
        }
        final float r = radiusPx > 0f ? Math.min(radiusPx, Math.min(w, h) * 0.5f) : (h * 0.5f);
        canvas.save();
        canvas.translate(b.left, b.top);
        rect.set(0f, 0f, w, h);
        fillPaint.setAlpha(alpha);
        canvas.drawRoundRect(rect, r, r, fillPaint);

        final float inset = Math.max(0.5f, rimPaint.getStrokeWidth());
        rect.set(inset, inset, w - inset, h - inset);
        sheenPaint.setAlpha(alpha);
        canvas.drawRoundRect(rect, Math.max(0f, r - inset), Math.max(0f, r - inset), sheenPaint);

        final float halfSw = rimPaint.getStrokeWidth() * 0.5f;
        rect.set(halfSw, halfSw, w - halfSw, h - halfSw);
        rimPaint.setAlpha(alpha);
        canvas.drawRoundRect(rect, Math.max(0f, r - halfSw), Math.max(0f, r - halfSw), rimPaint);
        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = Math.max(0, Math.min(255, alpha));
        invalidateSelf();
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        fillPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    /** Recommended high-contrast text color for a selected/unselected Liquid Glass filter pill. */
    public static int pillTextColor(boolean selected, boolean dark, int primaryColor) {
        if (!selected) return primaryColor;
        return dark ? Color.WHITE : IosColors.accent();
    }
}
