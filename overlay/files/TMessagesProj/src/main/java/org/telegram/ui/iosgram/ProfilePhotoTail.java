package org.telegram.ui.iosgram;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;

/** ProfilePhotoTail: keep only a downsampled, blurred reflection strip, not a second full-size photo. */
final class ProfilePhotoTail {
    private static final int WIDTH = 201, TOP = 150, TAIL = 60;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF dest = new RectF();
    private final Paint mask = new Paint();
    private int generation;
    private Bitmap band;
    private Bitmap bandSource;

    ProfilePhotoTail() {
        RadialGradient fade = new RadialGradient(0, 0, 1, new int[]{-1, -1, 0x52ffffff, 0},
                new float[]{0, .63811f, .895151f, 1}, Shader.TileMode.CLAMP);
        Matrix transform = new Matrix();
        transform.setScale(743.6f, 331f);
        transform.postTranslate(201.5f, 138f);
        fade.setLocalMatrix(transform);
        mask.setShader(fade);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    void clear() {
        band = null;
        bandSource = null;
        generation = 0;
    }

    private static int generationOf(Bitmap bitmap) {
        return Build.VERSION.SDK_INT >= 26 ? bitmap.getGenerationId() : 0;
    }

    private void prepare(Bitmap source) {
        if (band != null && bandSource == source && generation == generationOf(source)) return;
        generation = generationOf(source);
        bandSource = source;
        int side = Math.min(source.getWidth(), source.getHeight());
        int x = (source.getWidth() - side) / 2, bottom = (source.getHeight() + side) / 2;
        int seam = WIDTH - TOP;
        band = Bitmap.createBitmap(WIDTH, seam + TAIL, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(band);
        paint.setAlpha(255);
        Rect src = new Rect(x, bottom - side, x + side, bottom);
        dest.set(0, -TOP, WIDTH, seam);
        c.drawBitmap(source, src, dest, paint);
        src.top = bottom - Math.max(1, Math.round(side / 55.1445f));
        c.save();
        c.scale(1, -1, 0, seam);
        dest.set(0, seam - TAIL, WIDTH, seam);
        c.drawBitmap(source, src, dest, paint);
        c.restore();
        Utilities.stackBlurBitmap(band, 8);
        Paint blend = new Paint();
        blend.setShader(new LinearGradient(0, 327f / 2 - TOP, 0, seam, 0, -1, Shader.TileMode.CLAMP));
        blend.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        c.drawRect(0, 0, WIDTH, band.getHeight(), blend);
    }

    void draw(Canvas canvas, Bitmap source, float left, float bottom, float width, float progress) {
        if (source == null || source.isRecycled() || width <= 0 || progress <= .65f
                || (Build.VERSION.SDK_INT >= 26 && source.getConfig() == Bitmap.Config.HARDWARE)) return;
        prepare(source);
        float amount = (progress - .65f) / .35f;
        float height = AndroidUtilities.dpf2(120);
        float top = bottom - width * (WIDTH - TOP) / WIDTH;
        dest.set(left, top, left + width, bottom + height);
        paint.setAlpha(Math.min(255, Math.round(255 * amount)));
        canvas.drawBitmap(band, null, dest, paint);
        canvas.save();
        canvas.translate(left, bottom - width);
        canvas.scale(width / 402, width / 402);
        mask.setAlpha(255);
        canvas.drawRect(0, 0, 402, 402 + height * 402 / width, mask);
        canvas.restore();
    }
}
