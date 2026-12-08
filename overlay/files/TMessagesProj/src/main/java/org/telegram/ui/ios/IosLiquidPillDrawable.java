package org.telegram.ui.ios;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import org.telegram.ui.ActionBar.Theme;

/**
 * Reusable iOS 26 Liquid Glass capsule/card drawable built directly on {@link IosGlass}
 * optical fill tokens and {@link IosGlassForeground#drawRim} directional hairline specular rim
 * (matching the authentic Telegram-iOS Liquid Glass rendering instead of flat gradients).
 * When a view scrolls over live content and has a {@code BlurredBackgroundDrawableViewFactory},
 * prefer attaching {@code BlurredBackgroundDrawable} directly and keeping this as fallback.
 */
public final class IosLiquidPillDrawable extends Drawable {

    private final boolean selected;
    private final boolean dark;
    private final int tintColor;
    private final float radiusPx; // <= 0 means true capsule (height / 2)

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float[] radii4 = new float[4];
    private int resolvedFill;
    private int alpha = 255;

    public IosLiquidPillDrawable(boolean selected, boolean dark, int tintColor, float radiusDp) {
        this.selected = selected;
        this.dark = dark;
        this.tintColor = tintColor;
        this.radiusPx = radiusDp > 0f ? dp(radiusDp) : -1f;
        fillPaint.setStyle(Paint.Style.FILL);
        tintPaint.setStyle(Paint.Style.FILL);
        updateColors();
    }

    private void updateColors() {
        final int baseFill = IosGlass.legacyFill(
            selected ? IosGlass.Kind.CLEAR : IosGlass.Kind.PANEL,
            dark,
            0
        );
        if (selected) {
            if (dark) {
                resolvedFill = tintColor != 0
                    ? ColorUtils.blendARGB(0x543A3A3C, (tintColor & 0x00FFFFFF) | 0x5C000000, 0.34f)
                    : 0x54FFFFFF;
                tintPaint.setColor(0x16FFFFFF);
            } else {
                resolvedFill = tintColor != 0
                    ? ColorUtils.blendARGB(0xFAFFFFFF, (tintColor & 0x00FFFFFF) | 0xFA000000, 0.09f)
                    : 0xFCFFFFFF;
                tintPaint.setColor(0x28FFFFFF);
            }
        } else {
            // Exact IosGlass optical neutral fill (translucent frosted clear glass)
            if (dark) {
                resolvedFill = tintColor != 0
                    ? ColorUtils.blendARGB(baseFill, (tintColor & 0x00FFFFFF) | 0x38000000, 0.14f)
                    : (Color.alpha(baseFill) > 0x90 ? ColorUtils.setAlphaComponent(baseFill, 0x82) : baseFill);
                tintPaint.setColor(0x0BFFFFFF);
            } else {
                resolvedFill = tintColor != 0
                    ? ColorUtils.blendARGB(baseFill, (tintColor & 0x00FFFFFF) | 0x24000000, 0.08f)
                    : baseFill;
                tintPaint.setColor(0x18FFFFFF);
            }
        }
        fillPaint.setColor(resolvedFill);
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

    @Override
    public void draw(@NonNull Canvas canvas) {
        final Rect b = getBounds();
        final int w = b.width();
        final int h = b.height();
        if (w <= 0 || h <= 0) return;

        final boolean isCapsule = radiusPx <= 0f || radiusPx >= Math.min(w, h) * 0.49f;
        final float r = isCapsule ? (Math.min(w, h) * 0.5f) : Math.min(radiusPx, Math.min(w, h) * 0.5f);
        final float aFactor = alpha / 255f;

        rect.set(b.left, b.top, b.right, b.bottom);
        fillPaint.setAlpha(Math.round(Color.alpha(resolvedFill) * aFactor));
        canvas.drawRoundRect(rect, r, r, fillPaint);

        // Subtle inner lens lift matching iOS 26 clear glass material
        final int liftAlpha = Math.round(Color.alpha(tintPaint.getColor()) * aFactor);
        if (liftAlpha > 0) {
            final int savedColor = tintPaint.getColor();
            tintPaint.setAlpha(liftAlpha);
            final float inset = dp(0.75f);
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
            canvas.drawRoundRect(rect, Math.max(0f, r - inset), Math.max(0f, r - inset), tintPaint);
            tintPaint.setColor(savedColor);
        }

        // Authentic 4-corner directional specular rim from IosGlassForeground
        radii4[0] = r;
        radii4[1] = r;
        radii4[2] = r;
        radii4[3] = r;
        final float rimLinePt = selected ? 0.90f : 0.72f;
        IosGlassForeground.drawRim(
            canvas,
            b.left, b.top, b.right, b.bottom,
            radii4,
            isCapsule,
            rimLinePt,
            resolvedFill,
            dark,
            aFactor
        );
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
