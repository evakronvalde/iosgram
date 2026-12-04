package org.telegram.ui.iosgram;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageReceiver;

import java.lang.ref.WeakReference;

/**
 * #74 O7: images with transparency in the media viewer get a checkerboard behind them (as in iOS Photos / Files
 * Quick Look), so a black logo on a transparent background is not lost on the black viewer. The squares are light when
 * the visible pixels of the image are dark and dark when they are light.
 * <p>
 * The bitmap is analysed once (downscaled to 24×24 on the first frame it is shown) and the verdict is cached by bitmap.
 */
public final class IosgramCheckerboard {

    private IosgramCheckerboard() {
    }

    public static final boolean ENABLED = org.telegram.ui.ios.chat.IosChatMetrics.ENABLED;

    private static WeakReference<Bitmap> lastBitmap;
    /** 0 = opaque, 1 = transparent & light squares, 2 = transparent & dark squares. */
    private static int lastVerdict;

    private static Paint lightPaint, darkPaint;
    private static final RectF rect = new RectF();

    /** Draws the checkerboard under the image of {@code receiver} (its current image coords, in the canvas space). */
    public static void drawUnder(Canvas canvas, ImageReceiver receiver, float alpha) {
        if (!ENABLED || receiver == null || alpha <= 0f) return;
        final Bitmap bitmap = receiver.getBitmap();
        if (bitmap == null || bitmap.isRecycled() || !bitmap.hasAlpha()) return;
        final int verdict = verdict(bitmap);
        if (verdict == 0) return;
        final Paint paint = paint(verdict == 1);
        rect.set(receiver.getImageX(), receiver.getImageY(), receiver.getImageX2(), receiver.getImageY2());
        if (rect.width() <= 1 || rect.height() <= 1) return;
        // the visible bitmap part only (an aspect-fit image fills its coords)
        paint.setAlpha((int) (0xFF * Math.min(1f, alpha)));
        canvas.drawRect(rect, paint);
    }

    private static Paint paint(boolean light) {
        Paint p = light ? lightPaint : darkPaint;
        if (p == null) {
            final int cell = AndroidUtilities.dp(8);
            final Bitmap tile = Bitmap.createBitmap(cell * 2, cell * 2, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(tile);
            final int a = light ? 0xFFFFFFFF : 0xFF2C2C2E;
            final int b = light ? 0xFFD1D1D6 : 0xFF48484A;
            c.drawColor(a);
            final Paint q = new Paint();
            q.setColor(b);
            c.drawRect(cell, 0, cell * 2, cell, q);
            c.drawRect(0, cell, cell, cell * 2, q);
            p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            p.setShader(new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
            if (light) lightPaint = p;
            else darkPaint = p;
        }
        return p;
    }

    private static int verdict(Bitmap bitmap) {
        final Bitmap last = lastBitmap != null ? lastBitmap.get() : null;
        if (last == bitmap) return lastVerdict;
        int verdict = 0;
        try {
            Bitmap src = bitmap;
            if (Build.VERSION.SDK_INT >= 26 && bitmap.getConfig() == Bitmap.Config.HARDWARE) {
                src = bitmap.copy(Bitmap.Config.ARGB_8888, false);
            }
            final Bitmap small = Bitmap.createScaledBitmap(src, 24, 24, true);
            final int[] px = new int[24 * 24];
            small.getPixels(px, 0, 24, 0, 0, 24, 24);
            if (small != src) small.recycle();
            if (src != bitmap) src.recycle();
            int transparent = 0;
            double lum = 0, weight = 0;
            for (int c : px) {
                final int alpha = Color.alpha(c);
                if (alpha < 250) transparent++;
                if (alpha > 24) {
                    final float w = alpha / 255f;
                    lum += w * (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0;
                    weight += w;
                }
            }
            // a few soft edge pixels are not «transparency»: at least 3 % of the image must show through
            if (transparent >= px.length * 0.03f) {
                final double mean = weight > 0 ? lum / weight : 0;
                verdict = mean < 0.5 ? 1 : 2;
            }
        } catch (Throwable ignore) {
            verdict = 0;
        }
        lastBitmap = new WeakReference<>(bitmap);
        lastVerdict = verdict;
        return verdict;
    }
}
