package org.telegram.ui.ios.chat;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Крестик закрытия панели ответа/редактирования/пересылки над полем ввода.
 * iOS: PresentationResourcesChat.chatInputPanelCloseIconImage — 12×12 pt, линия 2 pt,
 * скруглённые концы, от (1,1) до (11,11) и от (11,1) до (1,11).
 * Рисуется белым; цвет задаётся через setColorFilter (SRC_IN).
 */
public class IosInputCloseDrawable extends Drawable {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public IosInputCloseDrawable() {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(Color.WHITE);
        paint.setStrokeWidth(dp(2));
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        final Rect b = getBounds();
        final float s = dp(12);
        final float x = b.centerX() - s / 2f, y = b.centerY() - s / 2f;
        final float i = dp(1);
        canvas.drawLine(x + i, y + i, x + s - i, y + s - i, paint);
        canvas.drawLine(x + s - i, y + i, x + i, y + s - i, paint);
    }

    @Override
    public int getIntrinsicWidth() {
        return dp(12);
    }

    @Override
    public int getIntrinsicHeight() {
        return dp(12);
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
}
