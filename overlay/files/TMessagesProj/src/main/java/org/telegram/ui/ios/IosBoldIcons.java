package org.telegram.ui.ios;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.LruCache;
import android.widget.ImageView;

import org.telegram.messenger.AndroidUtilities;

/**
 * #49 & 32d PERF-37: iOS «Жирный шрифт» (UIAccessibility.isBoldTextEnabled) also makes SF Symbols heavier.
 * Cached pre-thickened glyph bitmaps (LruCache(96)) eliminate 5x vector path redraws + saveLayerAlpha per frame.
 */
public final class IosBoldIcons {

    private IosBoldIcons() {
    }

    private static final float[][] OFFSETS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
    private static final LruCache<String, Bitmap> GLYPH_CACHE = new LruCache<>(96);
    private static final Paint BITMAP_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    public static void clearCache() {
        GLYPH_CACHE.evictAll();
    }

    public static boolean enabled() {
        return IosFonts.boldText();
    }

    /** Draws {@code d} (bounds already set), thickened when Bold Text is on via LruCache(96). */
    public static void draw(Canvas canvas, Drawable d) {
        if (!enabled() || d instanceof BitmapDrawable) {
            d.draw(canvas);
            return;
        }
        final Rect b = d.getBounds();
        final int w = b.width(), h = b.height();
        final Drawable.ConstantState cs = d.getConstantState();
        if (cs != null && w > 0 && h > 0 && w <= AndroidUtilities.dp(72) && h <= AndroidUtilities.dp(72)) {
            final int pad = AndroidUtilities.dp(2);
            final int cfHash = d.getColorFilter() != null ? d.getColorFilter().hashCode() : 0;
            final String key = System.identityHashCode(cs) + "_" + w + "x" + h + "_" + cfHash + "_" + java.util.Arrays.hashCode(d.getState());
            Bitmap cached = GLYPH_CACHE.get(key);
            if (cached == null || cached.isRecycled()) {
                try {
                    cached = Bitmap.createBitmap(w + pad * 2, h + pad * 2, Bitmap.Config.ARGB_8888);
                    final Canvas bc = new Canvas(cached);
                    final int savedL = b.left, savedT = b.top, savedR = b.right, savedB = b.bottom;
                    final int origAlpha = d.getAlpha();
                    d.setBounds(pad, pad, pad + w, pad + h);
                    d.setAlpha(255);
                    d.draw(bc);
                    final float o = AndroidUtilities.dpf2(0.3f);
                    for (float[] off : OFFSETS) {
                        bc.save();
                        bc.translate(off[0] * o, off[1] * o);
                        d.draw(bc);
                        bc.restore();
                    }
                    d.setAlpha(origAlpha);
                    d.setBounds(savedL, savedT, savedR, savedB);
                    GLYPH_CACHE.put(key, cached);
                } catch (Throwable ignore) {
                    cached = null;
                }
            }
            if (cached != null && !cached.isRecycled()) {
                BITMAP_PAINT.setAlpha(d.getAlpha());
                BITMAP_PAINT.setColorFilter(null);
                canvas.drawBitmap(cached, b.left - pad, b.top - pad, BITMAP_PAINT);
                return;
            }
        }

        final int origAlpha = d.getAlpha();
        int sc = -1;
        if (origAlpha > 0 && origAlpha < 255) {
            final int pad = AndroidUtilities.dp(2);
            sc = canvas.saveLayerAlpha(b.left - pad, b.top - pad, b.right + pad, b.bottom + pad, origAlpha);
            d.setAlpha(255);
        }
        d.draw(canvas);
        final float o = AndroidUtilities.dpf2(0.3f);
        for (float[] off : OFFSETS) {
            canvas.save();
            canvas.translate(off[0] * o, off[1] * o);
            d.draw(canvas);
            canvas.restore();
        }
        if (sc != -1) {
            d.setAlpha(origAlpha);
            canvas.restoreToCount(sc);
        }
    }

    /** ImageView for template icons (settings rows, arrows) that follows Bold Text. */
    public static class BoldImageView extends ImageView {
        public BoldImageView(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final Drawable d = getDrawable();
            if (!enabled() || d == null || d instanceof BitmapDrawable || getImageMatrix() != null && !getImageMatrix().isIdentity()) {
                super.onDraw(canvas);
                if (!enabled() || d == null || d instanceof BitmapDrawable) {
                    return;
                }
                final float o = AndroidUtilities.dpf2(0.3f);
                for (float[] off : OFFSETS) {
                    canvas.save();
                    canvas.translate(off[0] * o, off[1] * o);
                    super.onDraw(canvas);
                    canvas.restore();
                }
                return;
            }
            final int saveCount = canvas.getSaveCount();
            canvas.save();
            canvas.translate(getPaddingLeft(), getPaddingTop());
            IosBoldIcons.draw(canvas, d);
            canvas.restoreToCount(saveCount);
        }
    }

    public static void drawChildBold(android.view.ViewGroup parent, Canvas canvas, android.view.View child, long drawingTime) {
        if (!enabled()) {
            return;
        }
        final float o = AndroidUtilities.dpf2(0.3f);
        for (float[] off : OFFSETS) {
            canvas.save();
            canvas.translate(off[0] * o, off[1] * o);
            if (parent instanceof BoldParent) {
                ((BoldParent) parent).drawChildPlain(canvas, child, drawingTime);
            }
            canvas.restore();
        }
    }

    public interface BoldParent {
        boolean drawChildPlain(Canvas canvas, android.view.View child, long drawingTime);
    }
}
