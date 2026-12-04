package org.telegram.ui.ios.chat;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;

/**
 * Message status checks of Telegram-iOS (PresentationThemeEssentialGraphics.generateCheckImage):
 * an 11 x 9 pt image, scaled by width / 11, translated by (1, 1), stroked 0.99 pt with round caps and joins:
 *  - full check: (0, 4) -> (2.95, 6.95) -> (9.5, 0);
 *  - partial check (the second, "read" one): (0.5, 7) -> (7, 0).
 * Size floor(base * 11 / 17) = 11 at the default text size.
 *
 * Drop-in replacement for the 12 x 12 dp msg_check_s / msg_halfcheck(_s) bitmaps: the same intrinsic box, so the
 * positions computed by ChatMessageCell stay valid. The image is white and tinted through the colour filter Theme
 * applies (MULTIPLY), like the bitmaps it replaces.
 */
public class IosBubbleCheckDrawable extends Drawable {

    public static final int FULL = 0;
    public static final int PARTIAL = 1;

    private static final float BOX = 12f;
    private static final float IMAGE_W = 11f;
    /** Image origin inside the 12 dp box: horizontally right-aligned-ish, bottom matching the old bitmaps. */
    private static final float ORIGIN_X = 0.5f;
    private static final float ORIGIN_Y = 2.5f;

    private final int kind;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private int alpha = 255;

    public IosBubbleCheckDrawable(int kind) {
        this.kind = kind;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(0xFFFFFFFF);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        final Rect b = getBounds();
        final float d = AndroidUtilities.density;
        final float k = d * (IMAGE_W / 11f);
        paint.setStrokeWidth(0.99f * k);
        paint.setAlpha(alpha);
        final float ox = b.left + (ORIGIN_X + 1f) * d;
        final float oy = b.top + (ORIGIN_Y + 1f) * d;
        path.rewind();
        if (kind == FULL) {
            path.moveTo(ox, oy + 4f * k);
            path.lineTo(ox + 2.95f * k, oy + 6.95f * k);
            path.lineTo(ox + 9.5f * k, oy);
        } else {
            path.moveTo(ox + 0.5f * k, oy + 7f * k);
            path.lineTo(ox + 7f * k, oy);
        }
        canvas.drawPath(path, paint);
    }

    @Override
    public int getIntrinsicWidth() {
        return AndroidUtilities.dp(BOX);
    }

    @Override
    public int getIntrinsicHeight() {
        return AndroidUtilities.dp(BOX);
    }

    @Override
    public void setAlpha(int alpha) {
        if (this.alpha != alpha) {
            this.alpha = alpha;
            invalidateSelf();
        }
    }

    @Override
    public int getAlpha() {
        return alpha;
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @NonNull
    @Override
    public Drawable mutate() {
        final IosBubbleCheckDrawable copy = new IosBubbleCheckDrawable(kind);
        copy.alpha = this.alpha;
        copy.paint.setColor(this.paint.getColor());
        copy.paint.setColorFilter(this.paint.getColorFilter());
        return copy;
    }
}
