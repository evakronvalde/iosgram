package org.telegram.ui.ios;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;

import org.telegram.messenger.Utilities;

/**
 * #67 S2: iOS 26 bar button — a 40 dp circle (GlassBarButtonComponent / MoreHeaderButton look) with ✕, ‹ or ⋯.
 * The colours follow a supplier (the bar title colour), so the button keeps up with mini-app header colours.
 */
public class IosCircleButtonDrawable extends Drawable {

    public static final int CLOSE = 0, BACK = 1, MORE = 2, WRAP = 3;

    private final int type;
    private final Utilities.Callback0Return<Integer> colorSupplier;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int alpha = 255;
    private Drawable inner;

    /** Circle around an existing (animated) icon, e.g. BackDrawable ✕↔‹. */
    public static IosCircleButtonDrawable wrap(Drawable inner, Utilities.Callback0Return<Integer> colorSupplier) {
        final IosCircleButtonDrawable d = new IosCircleButtonDrawable(WRAP, colorSupplier);
        d.inner = inner;
        inner.setCallback(new Callback() {
            @Override
            public void invalidateDrawable(@NonNull Drawable who) {
                d.invalidateSelf();
            }

            @Override
            public void scheduleDrawable(@NonNull Drawable who, @NonNull Runnable what, long when) {
                d.scheduleSelf(what, when);
            }

            @Override
            public void unscheduleDrawable(@NonNull Drawable who, @NonNull Runnable what) {
                d.unscheduleSelf(what);
            }
        });
        return d;
    }

    public IosCircleButtonDrawable(int type, Utilities.Callback0Return<Integer> colorSupplier) {
        this.type = type;
        this.colorSupplier = colorSupplier;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        int color = 0xFFFFFFFF;
        try {
            final Integer c = colorSupplier != null ? colorSupplier.run() : null;
            if (c != null) color = c;
        } catch (Throwable ignore) {
        }
        final Rect b = getBounds();
        final float cx = b.exactCenterX(), cy = b.exactCenterY();
        final float r = dp(20);
        fill.setColor(color);
        fill.setAlpha((int) (0x1F * alpha / 255f));
        canvas.drawCircle(cx, cy, r, fill);
        stroke.setColor(color);
        stroke.setAlpha(alpha);
        fill.setColor(color);
        fill.setAlpha(alpha);
        switch (type) {
            case CLOSE: {
                stroke.setStrokeWidth(dp(2.1f));
                final float d = dp(6.2f);
                canvas.drawLine(cx - d, cy - d, cx + d, cy + d, stroke);
                canvas.drawLine(cx + d, cy - d, cx - d, cy + d, stroke);
                break;
            }
            case BACK: {
                stroke.setStrokeWidth(dp(2.3f));
                final float w = dp(5.5f), h = dp(9.5f);
                if (org.telegram.messenger.LocaleController.isRTL) {
                    final float x = cx - dp(1.6f);
                    canvas.drawLine(x, cy - h, x + w * 1.5f - dp(1), cy, stroke);
                    canvas.drawLine(x + w * 1.5f - dp(1), cy, x, cy + h, stroke);
                } else {
                    final float x = cx + dp(1.6f);
                    canvas.drawLine(x, cy - h, x - w * 1.5f + dp(1), cy, stroke);
                    canvas.drawLine(x - w * 1.5f + dp(1), cy, x, cy + h, stroke);
                }
                break;
            }
            case WRAP: {
                if (inner != null) {
                    final int w = inner.getIntrinsicWidth() > 0 ? inner.getIntrinsicWidth() : dp(24);
                    final int h = inner.getIntrinsicHeight() > 0 ? inner.getIntrinsicHeight() : dp(24);
                    inner.setBounds((int) (cx - w / 2f), (int) (cy - h / 2f), (int) (cx + w / 2f), (int) (cy + h / 2f));
                    inner.setAlpha(alpha);
                    inner.draw(canvas);
                }
                break;
            }
            case MORE: {
                final float dot = dp(2.1f), gap = dp(6.5f);
                for (int i = -1; i <= 1; i++) {
                    canvas.drawCircle(cx + i * gap, cy, dot, fill);
                }
                break;
            }
        }
    }

    @Override
    public int getIntrinsicWidth() {
        return dp(40);
    }

    @Override
    public int getIntrinsicHeight() {
        return dp(40);
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = alpha;
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fill.setColorFilter(colorFilter);
        stroke.setColorFilter(colorFilter);
        if (inner != null) inner.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
