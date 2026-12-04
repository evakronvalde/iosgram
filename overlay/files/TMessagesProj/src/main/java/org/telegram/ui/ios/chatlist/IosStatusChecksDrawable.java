package org.telegram.ui.ios.chatlist;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;

/**
 * ChatListStatusNode / StatusChecksNode (iOS): the checks are stroked, not images. In its 24pt box, at rest
 * (progress 1 = delivered, 2 = read; scale back to 1):
 *  - the front check: (9, 13) -> (12.5, 16.5) -> (20 - px, 8.5);
 *  - the back check (read only): (5, 13) -> (8.5, 16.5) -> (16 - px, 8.5); once read, the front check keeps only its
 *    long stroke (its short stroke is hidden under the back check);
 *  - line width 1 + UIScreenPixel, round caps and joins, colour chatList.checkmarkColor.
 * This drawable covers one check, with its bounds starting at box (8.33, 7.83) for the front check — i.e. stroke
 * extents included — so FULL = a delivered check / the back check of a pair, LONG = the front check of a pair.
 */
public class IosStatusChecksDrawable extends Drawable {

    public static final int FULL = 0;
    public static final int LONG = 1;

    /** Box x of the drawable's left edge for the front check; the back check is 4pt to the left. */
    public static final float BOX_LEFT = 9f - (1f + 1f / 3f) / 2f;
    public static final float BOX_TOP = 8.5f - (1f + 1f / 3f) / 2f;
    public static final float BACK_CHECK_OFFSET = 4f;
    public static final float BOX_SIZE = 24f;

    private final int kind;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public IosStatusChecksDrawable(int kind) {
        this.kind = kind;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(0xFFFFFFFF); // tinted by Theme.setDrawableColor (MULTIPLY) or setColor
    }

    public void setColor(int color) {
        paint.setColor(color);
        invalidateSelf();
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        final float d = AndroidUtilities.density;
        final float px = 1f / Math.max(1f, d);
        paint.setStrokeWidth((1f + 1f / 3f) * d);
        final float ox = getBounds().left - BOX_LEFT * d;
        final float oy = getBounds().top - BOX_TOP * d;
        path.rewind();
        if (kind == FULL) {
            path.moveTo(ox + 9f * d, oy + 13f * d);
            path.lineTo(ox + 12.5f * d, oy + 16.5f * d);
        } else {
            path.moveTo(ox + 12.5f * d, oy + 16.5f * d);
        }
        path.lineTo(ox + (20f * d - px * d), oy + 8.5f * d);
        canvas.drawPath(path, paint);
    }

    @Override
    public int getIntrinsicWidth() {
        return (int) Math.ceil((20f + 0.67f - BOX_LEFT) * AndroidUtilities.density);
    }

    @Override
    public int getIntrinsicHeight() {
        return (int) Math.ceil((16.5f + 0.67f - BOX_TOP) * AndroidUtilities.density);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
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
        final IosStatusChecksDrawable copy = new IosStatusChecksDrawable(kind);
        copy.paint.setColor(this.paint.getColor());
        copy.paint.setAlpha(this.paint.getAlpha());
        copy.paint.setColorFilter(this.paint.getColorFilter());
        return copy;
    }
}
