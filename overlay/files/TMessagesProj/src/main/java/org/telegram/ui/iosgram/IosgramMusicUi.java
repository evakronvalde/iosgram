package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.ui.Components.CubicBezierInterpolator;

/** F4.1 building blocks: SF-like glyphs, the Apple Music capsule slider and the live artwork background. */
public final class IosgramMusicUi {

    private IosgramMusicUi() {
    }

    // ---- glyphs ----------------------------------------------------------------------------------------------------

    public static final int HEART = 0, HEART_FILL = 1, SPEAKER = 2, SPEAKER_WAVES = 3, LYRICS = 4, QUEUE = 5, DRAG = 6, NOTE = 7, ELLIPSIS = 8;

    /** Glyph drawn in a 24×24 design box (SF Symbols proportions). */
    public static class Glyph extends Drawable {
        final int type;
        private boolean active;

        public void setActive(boolean active) {
            if (this.active == active) return;
            this.active = active;
            invalidateSelf();
        }
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF r = new RectF();
        private final int size;
        private Paint textPaint;

        private static float measureSmall(Paint p, float size) {
            final float old = p.getTextSize();
            p.setTextSize(size);
            final float w = p.measureText("a");
            p.setTextSize(old);
            return w;
        }

        public Glyph(int type, int sizeDp, int color) {
            this.type = type;
            this.size = dp(sizeDp);
            fill.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            setColor(color);
        }

        public void setColor(int color) {
            fill.setColor(color);
            stroke.setColor(color);
            invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            final android.graphics.Rect b = getBounds();
            final float s = Math.min(b.width(), b.height()) / 24f;
            canvas.save();
            canvas.translate(b.centerX() - 12 * s, b.centerY() - 12 * s);
            canvas.scale(s, s);
            stroke.setStrokeWidth(1.9f);
            path.reset();
            switch (type) {
                case HEART:
                case HEART_FILL:
                    path.moveTo(12, 20.6f);
                    path.cubicTo(12, 20.6f, 2.6f, 14.6f, 2.6f, 8.6f);
                    path.cubicTo(2.6f, 5.6f, 4.9f, 3.4f, 7.7f, 3.4f);
                    path.cubicTo(9.6f, 3.4f, 11.1f, 4.5f, 12, 6.0f);
                    path.cubicTo(12.9f, 4.5f, 14.4f, 3.4f, 16.3f, 3.4f);
                    path.cubicTo(19.1f, 3.4f, 21.4f, 5.6f, 21.4f, 8.6f);
                    path.cubicTo(21.4f, 14.6f, 12, 20.6f, 12, 20.6f);
                    path.close();
                    canvas.drawPath(path, type == HEART_FILL ? fill : stroke);
                    break;
                case SPEAKER:
                case SPEAKER_WAVES:
                    final float dx = type == SPEAKER ? 3.5f : 0f;
                    path.moveTo(2.5f + dx, 9.2f);
                    path.lineTo(6.2f + dx, 9.2f);
                    path.lineTo(10.6f + dx, 5.3f);
                    path.quadTo(11.6f + dx, 4.6f, 11.6f + dx, 5.9f);
                    path.lineTo(11.6f + dx, 18.1f);
                    path.quadTo(11.6f + dx, 19.4f, 10.6f + dx, 18.7f);
                    path.lineTo(6.2f + dx, 14.8f);
                    path.lineTo(2.5f + dx, 14.8f);
                    path.quadTo(1.7f + dx, 14.8f, 1.7f + dx, 14.0f);
                    path.lineTo(1.7f + dx, 10.0f);
                    path.quadTo(1.7f + dx, 9.2f, 2.5f + dx, 9.2f);
                    path.close();
                    canvas.drawPath(path, fill);
                    if (type == SPEAKER_WAVES) {
                        stroke.setStrokeWidth(1.7f);
                        for (int i = 0; i < 3; i++) {
                            final float rad = 3.2f + i * 3.3f;
                            r.set(11.4f - rad, 12 - rad, 11.4f + rad, 12 + rad);
                            canvas.drawArc(r, -48, 96, false, stroke);
                        }
                    }
                    break;
                case LYRICS: { // #71: «Aa» in a rounded square, drawn as an SF symbol (outline / filled with the letters cut out)
                    if (textPaint == null) {
                        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                        textPaint.setTypeface(org.telegram.ui.ios.IosFonts.bold());
                        textPaint.setTextAlign(Paint.Align.LEFT);
                    }
                    r.set(2.6f, 2.6f, 21.4f, 21.4f);
                    final int layer = active ? canvas.saveLayer(0, 0, 24, 24, null) : -1;
                    if (active) {
                        canvas.drawRoundRect(r, 5.6f, 5.6f, fill);
                        textPaint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
                    } else {
                        stroke.setStrokeWidth(1.7f);
                        canvas.drawRoundRect(r, 5.6f, 5.6f, stroke);
                        textPaint.setXfermode(null);
                        textPaint.setColor(fill.getColor());
                    }
                    textPaint.setAlpha(active ? 255 : fill.getAlpha());
                    final float bigSize = 11.6f, smallSize = 9.0f;
                    textPaint.setTextSize(bigSize);
                    final float wA = textPaint.measureText("A");
                    textPaint.setTextSize(smallSize);
                    final float wa = textPaint.measureText("a");
                    final float gap = 0.5f;
                    float x = 12 - (wA + gap + wa) / 2f;
                    final float baseline = 16.0f;
                    textPaint.setTextSize(bigSize);
                    canvas.drawText("A", x, baseline, textPaint);
                    textPaint.setTextSize(smallSize);
                    canvas.drawText("a", x + wA + gap, baseline, textPaint);
                    textPaint.setXfermode(null);
                    if (layer >= 0) canvas.restoreToCount(layer);
                    break;
                }
                case QUEUE: // list.bullet
                    for (int i = 0; i < 3; i++) {
                        final float y = 6.2f + i * 5.8f;
                        canvas.drawCircle(4.6f, y, 1.55f, fill);
                        canvas.drawLine(9.0f, y, 21.0f, y, stroke);
                    }
                    break;
                case DRAG: // line.3.horizontal
                    stroke.setStrokeWidth(1.6f);
                    for (int i = 0; i < 3; i++) {
                        final float y = 7.5f + i * 4.5f;
                        canvas.drawLine(4f, y, 20f, y, stroke);
                    }
                    break;
                case NOTE: { // Apple Music centered double note (SF music.note.2)
                    // Balanced inside 24x24 viewBox (x: 3.4..20.4, y: 2.8..21.2, center 11.9, 12.0)
                    path.reset();
                    path.moveTo(9.0f, 5.4f);
                    path.lineTo(19.6f, 2.9f);
                    path.quadTo(20.4f, 2.75f, 20.4f, 3.6f);
                    path.lineTo(20.4f, 6.7f);
                    path.quadTo(20.4f, 7.25f, 19.75f, 7.42f);
                    path.lineTo(9.8f, 9.78f);
                    path.quadTo(9.0f, 9.95f, 9.0f, 9.2f);
                    path.close();
                    canvas.drawPath(path, fill);

                    // Clean vertical stems connected smoothly into the beam and noteheads
                    r.set(9.0f, 6.2f, 10.7f, 17.6f);
                    canvas.drawRoundRect(r, 0.85f, 0.85f, fill);
                    r.set(18.7f, 3.8f, 20.4f, 15.6f);
                    canvas.drawRoundRect(r, 0.85f, 0.85f, fill);

                    // Left notehead (slightly tilted ellipse)
                    canvas.save();
                    canvas.rotate(-18f, 7.05f, 18.0f);
                    r.set(3.55f, 15.25f, 10.65f, 20.65f);
                    canvas.drawOval(r, fill);
                    canvas.restore();

                    // Right notehead
                    canvas.save();
                    canvas.rotate(-18f, 16.75f, 16.0f);
                    r.set(13.25f, 13.25f, 20.35f, 18.65f);
                    canvas.drawOval(r, fill);
                    canvas.restore();
                    break;
                }
                case ELLIPSIS:
                    for (int i = 0; i < 3; i++) canvas.drawCircle(6 + i * 6, 12, 1.9f, fill);
                    break;
            }
            canvas.restore();
        }

        @Override
        public int getIntrinsicWidth() {
            return size;
        }

        @Override
        public int getIntrinsicHeight() {
            return size;
        }

        @Override
        public void setAlpha(int alpha) {
            fill.setAlpha(alpha);
            stroke.setAlpha(alpha);
            if (textPaint != null) textPaint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fill.setColorFilter(colorFilter);
            stroke.setColorFilter(colorFilter);
            if (textPaint != null) textPaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // ---- slider ----------------------------------------------------------------------------------------------------

    /** Apple Music capsule slider: thin bar, grows and brightens while dragged, relative drag (no jump on touch). */
    public static class Slider extends View {

        public interface Delegate {
            void onDragStart();

            void onValueChanged(float value);

            void onDragEnd(float value);
        }

        private float value, secondary;
        private boolean dragging;
        private float startX, startValue;
        private float expand;
        private ValueAnimator expandAnimator;
        private Delegate delegate;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path clipPath = new Path();
        private final int touchSlop;
        private boolean moved;
        private final float thin, thick;

        private int trackColor = 0x33FFFFFF, bufferColor = 0x26FFFFFF, fillColor = 0xFFFFFFFF, fillIdleColor = 0x99FFFFFF;
        private boolean knob;

        /** Telegram style: theme colours, accent fill and a round knob (instead of the Music-app white bar). */
        public void setTelegramStyle(int track, int buffer, int fill) {
            trackColor = track;
            bufferColor = buffer;
            fillColor = fill;
            fillIdleColor = fill;
            knob = false;
            invalidate();
        }

        public Slider(Context context, float thinDp, float thickDp) {
            super(context);
            thin = dp(thinDp);
            thick = dp(thickDp);
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        }

        public void setDelegate(Delegate delegate) {
            this.delegate = delegate;
        }

        public boolean isDragging() {
            return dragging;
        }

        public float getValue() {
            return value;
        }

        public void setValue(float v) {
            if (dragging) return;
            v = Math.max(0, Math.min(1, v));
            if (v != value) {
                value = v;
                invalidate();
            }
        }

        public void setSecondary(float v) {
            secondary = Math.max(0, Math.min(1, v));
            invalidate();
        }

        public float getExpand() {
            return expand;
        }

        private void animateExpand(float to) {
            if (expandAnimator != null) expandAnimator.cancel();
            expandAnimator = ValueAnimator.ofFloat(expand, to);
            expandAnimator.setDuration(to > expand ? 180 : 320);
            expandAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            expandAnimator.addUpdateListener(a -> {
                expand = (float) a.getAnimatedValue();
                invalidate();
                if (getParent() instanceof View) ((View) getParent()).invalidate();
            });
            expandAnimator.start();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            final float pad = dp(6) * expand;
            final float w = Math.max(1, getWidth() + pad * 2);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    moved = false;
                    startX = e.getX();
                    startValue = value;
                    animateExpand(1f);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!moved && Math.abs(e.getX() - startX) > touchSlop / 2f) {
                        moved = true;
                        dragging = true;
                        if (delegate != null) delegate.onDragStart();
                    }
                    if (moved) {
                        value = Math.max(0, Math.min(1, startValue + (e.getX() - startX) / w));
                        invalidate();
                        if (delegate != null) delegate.onValueChanged(value);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved) {
                        // a tap jumps there, like UISlider in Music
                        if (delegate != null) delegate.onDragStart();
                        value = Math.max(0, Math.min(1, e.getX() / Math.max(1, getWidth())));
                        invalidate();
                        if (delegate != null) delegate.onValueChanged(value);
                    }
                    dragging = false;
                    animateExpand(0f);
                    if (delegate != null) delegate.onDragEnd(value);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    // 32c UIB-62: restore pre-scrub value on cancelled touch without committing a seek
                    if (moved) {
                        value = startValue;
                        invalidate();
                    }
                    dragging = false;
                    animateExpand(0f);
                    return true;
            }
            return super.onTouchEvent(e);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (knob) {
                final float h = thin;
                final float cy = getHeight() / 2f;
                final float left = 0, right = getWidth();
                rect.set(left, cy - h / 2, right, cy + h / 2);
                paint.setColor(trackColor);
                canvas.drawRoundRect(rect, h / 2, h / 2, paint);
                if (secondary > value) {
                    rect.set(left, cy - h / 2, left + (right - left) * secondary, cy + h / 2);
                    paint.setColor(bufferColor);
                    canvas.drawRoundRect(rect, h / 2, h / 2, paint);
                }
                final float x = left + (right - left) * value;
                rect.set(left, cy - h / 2, Math.max(left + h, x), cy + h / 2);
                paint.setColor(fillColor);
                canvas.drawRoundRect(rect, h / 2, h / 2, paint);
                final float r = dp(6) + dp(3) * expand;
                canvas.drawCircle(Math.max(r - dp(2), Math.min(right - r + dp(2), x)), cy, r, paint);
                return;
            }
            final float h = thin + (thick - thin) * expand;
            final float pad = dp(6) * expand;
            final float left = -pad, right = getWidth() + pad;
            final float cy = getHeight() / 2f;
            rect.set(left, cy - h / 2, right, cy + h / 2);
            paint.setColor(trackColor);
            canvas.drawRoundRect(rect, h / 2, h / 2, paint);
            if (secondary > value) {
                rect.set(left, cy - h / 2, left + (right - left) * secondary, cy + h / 2);
                paint.setColor(bufferColor);
                canvas.drawRoundRect(rect, h / 2, h / 2, paint);
            }
            canvas.save();
            rect.set(left, cy - h / 2, right, cy + h / 2);
            clipPath.rewind();
            clipPath.addRoundRect(rect, h / 2, h / 2, Path.Direction.CW);
            canvas.clipPath(clipPath);
            paint.setColor(androidx.core.graphics.ColorUtils.blendARGB(fillIdleColor, fillColor, expand));
            canvas.drawRect(left, cy - h / 2, left + (right - left) * value, cy + h / 2, paint);
            canvas.restore();
        }
    }

    // ---- live background -------------------------------------------------------------------------------------------

    /**
     * Apple Music style backdrop: the artwork blurred to a few colour blobs, oversaturated, slowly drifting and
     * rotating (two layers) — looks like the living gradient behind «Now Playing». Cross-fades between tracks.
     */
    public static class LiveBackground extends View {
        private Bitmap current, previous;
        private int currentAvg = 0xFF2C2C2E, previousAvg = 0xFF2C2C2E;
        private float fade = 1f;
        private ValueAnimator fadeAnimator;
        private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final Paint solid = new Paint();
        private final Matrix matrix = new Matrix();
        private final long start = SystemClock.elapsedRealtime();
        private boolean animating = true;

        public LiveBackground(Context context) {
            super(context);
        }

        public void setAnimating(boolean animating) {
            this.animating = animating;
            invalidate();
        }

        /** @param source any artwork bitmap (not recycled by this view), null → neutral graphite */
        public void setArtwork(Bitmap source) {
            Bitmap prepared = null;
            int avg = 0xFF3A3A3C;
            if (source != null && !source.isRecycled()) {
                try {
                    final Bitmap small = Bitmap.createScaledBitmap(source, 40, 40, true);
                    final Bitmap work = small.copy(Bitmap.Config.ARGB_8888, true);
                    if (small != source && small != work) small.recycle();
                    Utilities.stackBlurBitmap(work, 5);
                    // oversaturate + slightly darken so white text stays readable
                    final ColorMatrix cm = new ColorMatrix();
                    cm.setSaturation(1.75f);
                    final float lum = luminance(work);
                    final float k = lum > 0.62f ? 0.62f / lum : (lum < 0.18f ? Math.min(1.6f, 0.22f / Math.max(0.05f, lum)) : 1f);
                    final ColorMatrix scale = new ColorMatrix();
                    scale.setScale(k, k, k, 1f);
                    cm.postConcat(scale);
                    prepared = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888);
                    final Canvas c = new Canvas(prepared);
                    final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
                    p.setColorFilter(new ColorMatrixColorFilter(cm));
                    c.drawBitmap(work, 0, 0, p);
                    work.recycle();
                    avg = average(prepared);
                } catch (Throwable e) {
                    FileLog.e(e);
                    prepared = null;
                }
            }
            if (previous != null && previous != current) previous.recycle();
            previous = current;
            previousAvg = currentAvg;
            current = prepared;
            currentAvg = avg;
            if (fadeAnimator != null) fadeAnimator.cancel();
            fade = 0f;
            fadeAnimator = ValueAnimator.ofFloat(0, 1);
            fadeAnimator.setDuration(650);
            fadeAnimator.addUpdateListener(a -> {
                fade = (float) a.getAnimatedValue();
                invalidate();
            });
            fadeAnimator.start();
        }

        public int getAverageColor() {
            return currentAvg;
        }

        private static float luminance(Bitmap b) {
            final int c = average(b);
            return (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f;
        }

        private static int average(Bitmap b) {
            long r = 0, g = 0, bl = 0;
            int n = 0;
            for (int y = 0; y < b.getHeight(); y += 4) {
                for (int x = 0; x < b.getWidth(); x += 4) {
                    final int c = b.getPixel(x, y);
                    r += Color.red(c);
                    g += Color.green(c);
                    bl += Color.blue(c);
                    n++;
                }
            }
            if (n == 0) return 0xFF3A3A3C;
            return Color.rgb((int) (r / n), (int) (g / n), (int) (bl / n));
        }

        public void release() {
            if (current != null) current.recycle();
            if (previous != null) previous.recycle();
            current = previous = null;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float t = (SystemClock.elapsedRealtime() - start) / 1000f;
            if (fade < 1f) {
                drawLayer(canvas, previous, previousAvg, t, 255);
            }
            drawLayer(canvas, current, currentAvg, t, (int) (255 * fade));
            canvas.drawColor(0x1F000000);
            if (animating && isAttachedToWindow() && getVisibility() == View.VISIBLE && getWindowVisibility() == View.VISIBLE
                    && ApplicationLoader.isScreenOn && !ApplicationLoader.mainInterfacePaused) {
                postInvalidateDelayed(33L);
            }
        }

        private void drawLayer(Canvas canvas, Bitmap b, int avg, float t, int alpha) {
            final float w = getWidth(), h = getHeight();
            solid.setColor(avg);
            solid.setAlpha(alpha);
            canvas.drawRect(0, 0, w, h, solid);
            if (b == null || b.isRecycled()) return;
            final float side = (float) Math.hypot(w, h) * 1.25f;
            for (int layer = 0; layer < 2; layer++) {
                final float speed = layer == 0 ? 7f : -10f;
                final float angle = t * speed;
                final float ox = (float) Math.sin(t * 0.13f + layer * 2.1f) * w * 0.18f;
                final float oy = (float) Math.cos(t * 0.10f + layer * 1.3f) * h * 0.12f;
                final float s = side / b.getWidth() * (layer == 0 ? 1f : 0.8f);
                matrix.reset();
                matrix.postTranslate(-b.getWidth() / 2f, -b.getHeight() / 2f);
                matrix.postScale(s, s);
                matrix.postRotate(angle + layer * 140);
                matrix.postTranslate(w / 2f + ox, h / 2f + oy);
                bitmapPaint.setAlpha(layer == 0 ? alpha : (int) (alpha * 0.55f));
                canvas.drawBitmap(b, matrix, bitmapPaint);
            }
        }
    }
}
