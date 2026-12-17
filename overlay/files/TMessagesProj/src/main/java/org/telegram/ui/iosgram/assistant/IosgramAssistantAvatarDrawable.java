package org.telegram.ui.iosgram.assistant;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import org.telegram.ui.ios.IosColors;
import org.telegram.ui.iosgram.IosgramAppIcon;

/**
 * Dynamic accent-colored avatar drawable for the {@code iOSgram} assistant.
 *
 * <p>Reads {@link IosColors#accent()} at draw time so theme and accent switches immediately update
 * the badge everywhere without recreating views, and picks a high-contrast foreground glyph color.
 */
public final class IosgramAssistantAvatarDrawable extends Drawable {

    private final boolean circle;
    private final boolean border;
    private final int intrinsicPx;
    private final RectF boundsF = new RectF();
    private int alpha = 255;

    public IosgramAssistantAvatarDrawable(boolean circle, int intrinsicPx) {
        this(circle, true, intrinsicPx);
    }

    public IosgramAssistantAvatarDrawable(boolean circle, boolean border, int intrinsicPx) {
        this.circle = circle;
        this.border = border;
        this.intrinsicPx = intrinsicPx;
    }

    public static int contrastForeground(int bgColor) {
        final int opaque = bgColor | 0xFF000000;
        return ColorUtils.calculateLuminance(opaque) > 0.56 ? 0xFF1C1C1E : Color.WHITE;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        boundsF.set(getBounds());
        if (boundsF.isEmpty()) return;
        final int bg = IosColors.accent() | 0xFF000000;
        final int fg = contrastForeground(bg);
        final int saved = alpha < 255 ? canvas.saveLayerAlpha(boundsF, alpha) : -1;
        if (circle) {
            IosgramAppIcon.drawCircle(canvas, boundsF, bg, fg, border);
        } else {
            IosgramAppIcon.draw(canvas, boundsF, bg, fg, border);
        }
        if (saved >= 0) {
            canvas.restoreToCount(saved);
        }
    }

    @Override
    public int getIntrinsicWidth() {
        return intrinsicPx > 0 ? intrinsicPx : super.getIntrinsicWidth();
    }

    @Override
    public int getIntrinsicHeight() {
        return intrinsicPx > 0 ? intrinsicPx : super.getIntrinsicHeight();
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = Math.max(0, Math.min(255, alpha));
        invalidateSelf();
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        // Accent fill and glyph contrast are managed directly from the active theme.
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
