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
            // Selected Liquid Glass: lifted frosted glass lens with subtle specular tint (never solid opaque accent)
            if (dark) {
                final int top = tintColor != 0
                    ? ColorUtils.blendARGB(0x4AFFFFFF, 0x52000000 | tintRgb, 0.34f)
                    : 0x4AFFFFFF;
                final int bot = tintColor != 0
                    ? ColorUtils.blendARGB(0x28FFFFFF, 0x36000000 | tintRgb, 0.42f)
                    : 0x28FFFFFF;
                fillPaint.setShader(new LinearGradient(0, 0, 0, h, top, bot, Shader.TileMode.CLAMP));
                sheenPaint.setShader(new LinearGradient(0, 0, 0, h * 0.55f, 0x28FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                final int rimTop = tintColor != 0
                    ? ColorUtils.blendARGB(0x88FFFFFF, 0x99000000 | tintRgb, 0.28f)
                    : 0x80FFFFFF;
                rimPaint.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{rimTop, 0x28FFFFFF, 0x4CFFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            } else {
                final int top = tintColor != 0
                    ? ColorUtils.blendARGB(0xEAFFFFFF, 0xE6000000 | tintRgb, 0.14f)
                    : 0xF0FFFFFF;
                final int bot = tintColor != 0
                    ? ColorUtils.blendARGB(0xC8FFFFFF, 0xD0000000 | tintRgb, 0.20f)
                    : 0xD6FFFFFF;
                fillPaint.setShader(new LinearGradient(0, 0, 0, h, top, bot, Shader.TileMode.CLAMP));
                sheenPaint.setShader(new LinearGradient(0, 0, 0, h * 0.52f, 0x70FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                final int rimTop = tintColor != 0
                    ? ColorUtils.blendARGB(0xFFFFFFFF, 0x77000000 | tintRgb, 0.30f)
                    : 0xFFFFFFFF;
                final int rimBot = tintColor != 0
                    ? (0x44000000 | tintRgb)
                    : 0x26000000;
                rimPaint.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{rimTop, 0x18000000, rimBot},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            }
        } else {
            // Resting Liquid Glass: airy clear glass surface with hairline specular edge
            if (dark) {
                fillPaint.setShader(new LinearGradient(0, 0, 0, h, 0x22FFFFFF, 0x13FFFFFF, Shader.TileMode.CLAMP));
                sheenPaint.setShader(new LinearGradient(0, 0, 0, h * 0.48f, 0x12FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                rimPaint.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{0x3CFFFFFF, 0x14FFFFFF, 0x24FFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            } else {
                fillPaint.setShader(new LinearGradient(0, 0, 0, h, 0x8AFFFFFF, 0x5CFFFFFF, Shader.TileMode.CLAMP));
                sheenPaint.setShader(new LinearGradient(0, 0, 0, h * 0.48f, 0x45FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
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
