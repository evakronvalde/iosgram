package org.telegram.ui.iosgram;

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
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import androidx.core.graphics.ColorUtils;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramMusicUi {
    public static final int DRAG = 6;
    public static final int ELLIPSIS = 8;
    public static final int HEART = 0;
    public static final int HEART_FILL = 1;
    public static final int LYRICS = 4;
    public static final int NOTE = 7;
    public static final int QUEUE = 5;
    public static final int SPEAKER = 2;
    public static final int SPEAKER_WAVES = 3;

    public static class Glyph extends Drawable {
        private boolean active;
        private final Paint fill;
        private final Path path;
        private final RectF r;
        private final int size;
        private final Paint stroke;
        private Paint textPaint;
        final int type;

        @Override // android.graphics.drawable.Drawable
        public int getOpacity() {
            return -3;
        }

        public void setActive(boolean r2) {
            if (this.active != r2) goto L5;
            return;
        L5:
            this.active = r2;
            invalidateSelf();
        }

        private static float measureSmall(Paint r1, float r2) {
            float r0 = r1.getTextSize();
            IosFonts.paintSetTextSize(r1, r2);
            float r3 = r1.measureText("a");
            IosFonts.paintSetTextSize(r1, r0);
            return r3;
        }

        public Glyph(int r4, int r5, int r6) {
            Paint r0 = new Paint(1);
            IosFonts.onNewPaint(r0);
            this.fill = r0;
            Paint r2 = new Paint(1);
            IosFonts.onNewPaint(r2);
            this.stroke = r2;
            this.path = new Path();
            this.r = new RectF();
            this.type = r4;
            this.size = AndroidUtilities.dp(r5);
            r0.setStyle(Paint.Style.FILL);
            r2.setStyle(Paint.Style.STROKE);
            r2.setStrokeCap(Paint.Cap.ROUND);
            r2.setStrokeJoin(Paint.Join.ROUND);
            setColor(r6);
        }

        public void setColor(int r2) {
            this.fill.setColor(r2);
            this.stroke.setColor(r2);
            invalidateSelf();
        }

        @Override // android.graphics.drawable.Drawable
        public void draw(Canvas r23) {
            Canvas r1 = r23;
            Rect r2 = getBounds();
            float r3 = Math.min(r2.width(), r2.height()) / 24.0f;
            r1.save();
            float r5 = r3 * 12.0f;
            r1.translate(r2.centerX() - r5, r2.centerY() - r5);
            r1.scale(r3, r3);
            this.stroke.setStrokeWidth(1.9f);
            this.path.reset();
            int r4 = this.type;
            int r6 = 0;
            switch(r4) {
                case 0: goto L42;
                case 1: goto L42;
                case 2: goto L34;
                case 3: goto L34;
                case 4: goto L16;
                case 5: goto L11;
                case 6: goto L8;
                case 7: goto L7;
                case 8: goto L5;
                default: goto L47;
            };
        L5:
            if (r6 >= 3) goto L47;
            r1.drawCircle((r6 * 6) + 6, 12.0f, 1.9f, this.fill);
            r6 = r6 + 1;
            goto L5
        L7:
            this.stroke.setStrokeWidth(2.0f);
            r1.drawLine(15.2f, 16.8f, 15.2f, 3.6f, this.stroke);
            this.path.moveTo(15.2f, 3.6f);
            this.path.lineTo(20.2f, 5.0f);
            this.path.lineTo(20.2f, 8.0f);
            this.path.lineTo(15.2f, 6.6f);
            this.path.close();
            r1.drawPath(this.path, this.fill);
            r1.save();
            r1.rotate(-20.0f, 12.0f, 17.4f);
            this.r.set(8.4f, 14.7f, 15.8f, 20.1f);
            r1.drawOval(this.r, this.fill);
            r1.restore();
            goto L47
        L8:
            this.stroke.setStrokeWidth(1.6f);
            int r7 = 0;
        L9:
            if (r7 >= 3) goto L47;
            float r8 = 7.5f + (r7 * 4.5f);
            r1.drawLine(4.0f, r8, 20.0f, r8, this.stroke);
            r7 = r7 + 1;
            goto L9
        L11:
            int r9 = 0;
        L12:
            if (r9 >= 3) goto L14;
            float r10 = (r9 * 5.8f) + 6.2f;
            r1.drawCircle(4.6f, r10, 1.55f, this.fill);
            r1.drawLine(9.0f, r10, 21.0f, r10, this.stroke);
            r9 = r9 + 1;
            r1 = r23;
            goto L12
        L14:
            r1 = r23;
            goto L47
        L42:
            this.path.moveTo(12.0f, 20.6f);
            this.path.cubicTo(12.0f, 20.6f, 2.6f, 14.6f, 2.6f, 8.6f);
            this.path.cubicTo(2.6f, 5.6f, 4.9f, 3.4f, 7.7f, 3.4f);
            this.path.cubicTo(9.6f, 3.4f, 11.1f, 4.5f, 12.0f, 6.0f);
            this.path.cubicTo(12.9f, 4.5f, 14.4f, 3.4f, 16.3f, 3.4f);
            this.path.cubicTo(19.1f, 3.4f, 21.4f, 5.6f, 21.4f, 8.6f);
            this.path.cubicTo(21.4f, 14.6f, 12.0f, 20.6f, 12.0f, 20.6f);
            this.path.close();
            Path r11 = this.path;
            if (this.type != 1) goto L45;
            Paint r0 = this.fill;
        L46:
            r1.drawPath(r11, r0);
            goto L47
        L45:
            r0 = this.stroke;
        L47:
            r1.restore();
            return;
        L16:
            if (this.textPaint != null) goto L18;
            Paint r12 = new Paint(1);
            IosFonts.onNewPaint(r12);
            this.textPaint = r12;
            IosFonts.paintSetTypeface(r12, IosFonts.bold());
            this.textPaint.setTextAlign(Paint.Align.LEFT);
        L18:
            this.r.set(2.6f, 2.6f, 21.4f, 21.4f);
            if (this.active == false) goto L21;
            r1 = r23;
            int r13 = r1.saveLayer(0.0f, 0.0f, 24.0f, 24.0f, null);
        L23:
            if (this.active == false) goto L25;
            r1.drawRoundRect(this.r, 5.6f, 5.6f, this.fill);
            this.textPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        L26:
            Paint r14 = this.textPaint;
            if (this.active == false) goto L29;
            int r15 = 255;
        L30:
            r14.setAlpha(r15);
            IosFonts.paintSetTextSize(this.textPaint, 11.6f);
            float r16 = this.textPaint.measureText("A");
            IosFonts.paintSetTextSize(this.textPaint, 9.0f);
            float r17 = 12.0f - (((0.5f + r16) + this.textPaint.measureText("a")) / 2.0f);
            IosFonts.paintSetTextSize(this.textPaint, 11.6f);
            r1.drawText("A", r17, 16.0f, this.textPaint);
            IosFonts.paintSetTextSize(this.textPaint, 9.0f);
            r1.drawText("a", (r17 + r16) + 0.5f, 16.0f, this.textPaint);
            this.textPaint.setXfermode(null);
            if (r13 < 0) goto L47;
            r1.restoreToCount(r13);
            goto L47
        L29:
            r15 = this.fill.getAlpha();
            goto L30
        L25:
            this.stroke.setStrokeWidth(1.7f);
            r1.drawRoundRect(this.r, 5.6f, 5.6f, this.stroke);
            this.textPaint.setXfermode(null);
            this.textPaint.setColor(this.fill.getColor());
            goto L26
        L21:
            r1 = r23;
            r13 = -1;
            goto L23
        L34:
            if (r4 != 2) goto L36;
            float r18 = 3.5f;
        L37:
            float r19 = 2.5f + r18;
            this.path.moveTo(r19, 9.2f);
            float r20 = 6.2f + r18;
            this.path.lineTo(r20, 9.2f);
            float r110 = 10.6f + r18;
            this.path.lineTo(r110, 5.3f);
            float r111 = 11.6f + r18;
            this.path.quadTo(r111, 4.6f, r111, 5.9f);
            this.path.lineTo(r111, 18.1f);
            this.path.quadTo(r111, 19.4f, r110, 18.7f);
            this.path.lineTo(r20, 14.8f);
            this.path.lineTo(r19, 14.8f);
            float r21 = r18 + 1.7f;
            this.path.quadTo(r21, 14.8f, r21, 14.0f);
            this.path.lineTo(r21, 10.0f);
            this.path.quadTo(r21, 9.2f, r19, 9.2f);
            this.path.close();
            r1.drawPath(this.path, this.fill);
            if (this.type != 3) goto L47;
            this.stroke.setStrokeWidth(1.7f);
            int r22 = 0;
        L40:
            if (r22 >= 3) goto L47;
            float r24 = (r22 * 3.3f) + 3.2f;
            this.r.set(11.4f - r24, 12.0f - r24, 11.4f + r24, r24 + 12.0f);
            r1.drawArc(this.r, -48.0f, 96.0f, false, this.stroke);
            r22 = r22 + 1;
            goto L40
        L36:
            r18 = 0.0f;
            goto L37
        }

        @Override // android.graphics.drawable.Drawable
        public int getIntrinsicWidth() {
            return this.size;
        }

        @Override // android.graphics.drawable.Drawable
        public int getIntrinsicHeight() {
            return this.size;
        }

        @Override // android.graphics.drawable.Drawable
        public void setAlpha(int r2) {
            this.fill.setAlpha(r2);
            this.stroke.setAlpha(r2);
            Paint r0 = this.textPaint;
            if (r0 == null) goto L5;
            r0.setAlpha(r2);
        L5:
            invalidateSelf();
        }

        @Override // android.graphics.drawable.Drawable
        public void setColorFilter(ColorFilter r2) {
            this.fill.setColorFilter(r2);
            this.stroke.setColorFilter(r2);
            Paint r0 = this.textPaint;
            if (r0 == null) goto L5;
            r0.setColorFilter(r2);
        L5:
            invalidateSelf();
        }
    }

    public static class LiveBackground extends View {
        private boolean animating;
        private final Paint bitmapPaint;
        private Bitmap current;
        private int currentAvg;
        private float fade;
        private ValueAnimator fadeAnimator;
        private final Matrix matrix;
        private Bitmap previous;
        private int previousAvg;
        private final Paint solid;
        private final long start;

        public static /* synthetic */ void $r8$lambda$2kwtIxQQCM7j_F737iSHe7lULFk(LiveBackground r0, ValueAnimator r1) {
            r0.lambda$setArtwork$0(r1);
        }

        public LiveBackground(Context r3) {
            super(r3);
            this.currentAvg = -13882322;
            this.previousAvg = -13882322;
            this.fade = 1.0f;
            Paint r4 = new Paint(3);
            IosFonts.onNewPaint(r4);
            this.bitmapPaint = r4;
            Paint r5 = new Paint();
            IosFonts.onNewPaint(r5);
            this.solid = r5;
            this.matrix = new Matrix();
            this.start = SystemClock.elapsedRealtime();
            this.animating = true;
        }

        public void setAnimating(boolean r1) {
            this.animating = r1;
            invalidate();
        }

        public void setArtwork(Bitmap r11) {
            Bitmap r2 = null;
            int r3 = -12961220;
            if (r11 != null) goto L5;
        L22:
            Bitmap r12 = this.previous;
            if (r12 != null) goto L25;
        L27:
            this.previous = this.current;
            this.previousAvg = this.currentAvg;
            this.current = r2;
            this.currentAvg = r3;
            ValueAnimator r13 = this.fadeAnimator;
            if (r13 == null) goto L30;
            r13.cancel();
        L30:
            this.fade = 0.0f;
            ValueAnimator r14 = ValueAnimator.ofFloat(new float[]{0.0f, 1.0f});
            this.fadeAnimator = r14;
            r14.setDuration(650);
            this.fadeAnimator.addUpdateListener(new IosgramMusicUi$LiveBackground$$ExternalSyntheticLambda0(this));
            this.fadeAnimator.start();
            return;
        L25:
            if (r12 == this.current) goto L27;
            r12.recycle();
            goto L27
        L5:
            if (r11.isRecycled() == true) goto L22;
            Bitmap r6 = Bitmap.createScaledBitmap(r11, 40, 40, true);     // Catch: Throwable -> L20
            Bitmap r4 = r6.copy(Bitmap.Config.ARGB_8888, true);     // Catch: Throwable -> L20
            if (r6 == r11) goto L11;
            if (r6 == r4) goto L11;
            r6.recycle();     // Catch: Throwable -> L20
        L11:
            Utilities.stackBlurBitmap(r4, 5);     // Catch: Throwable -> L20
            ColorMatrix r15 = new ColorMatrix();     // Catch: Throwable -> L20
            r15.setSaturation(1.75f);     // Catch: Throwable -> L20
            float r7 = luminance(r4);     // Catch: Throwable -> L20
            if (r7 <= 0.62f) goto L15;
            float r8 = 0.62f / r7;     // Catch: Throwable -> L20
        L18:
            ColorMatrix r9 = new ColorMatrix();     // Catch: Throwable -> L20
            r9.setScale(r8, r8, r8, 1.0f);     // Catch: Throwable -> L20
            r15.postConcat(r9);     // Catch: Throwable -> L20
            Bitmap r5 = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888);     // Catch: Throwable -> L20
            Canvas r10 = new Canvas(r5);     // Catch: Throwable -> L20
            Paint r16 = new Paint(2);     // Catch: Throwable -> L20
            IosFonts.onNewPaint(r16);     // Catch: Throwable -> L20
            r16.setColorFilter(new ColorMatrixColorFilter(r15));     // Catch: Throwable -> L20
            r10.drawBitmap(r4, 0.0f, 0.0f, r16);     // Catch: Throwable -> L20
            r4.recycle();     // Catch: Throwable -> L20
            r3 = average(r5);     // Catch: Throwable -> L20
            r2 = r5;
            goto L22
        L15:
            if (r7 >= 0.18f) goto L17;
            r8 = Math.min(1.6f, 0.22f / Math.max(0.05f, r7));     // Catch: Throwable -> L20
            goto L18
        L17:
            r8 = 1.0f;
        L20:
            th = move-exception;
            FileLog.e(th);
            goto L22
        }

        private /* synthetic */ void lambda$setArtwork$0(ValueAnimator r1) {
            this.fade = ((Float) r1.getAnimatedValue()).floatValue();
            invalidate();
        }

        public int getAverageColor() {
            return this.currentAvg;
        }

        private static float luminance(Bitmap r3) {
            int r4 = average(r3);
            return (((Color.red(r4) * 0.299f) + (Color.green(r4) * 0.587f)) + (Color.blue(r4) * 0.114f)) / 255.0f;
        }

        private static int average(Bitmap r13) {
            long r0 = 0;
            long r3 = 0;
            long r5 = 0;
            int r7 = 0;
            int r8 = 0;
        L4:
            if (r7 >= r13.getHeight()) goto L10;
            int r9 = 0;
        L7:
            if (r9 >= r13.getWidth()) goto L9;
            int r10 = r13.getPixel(r9, r7);
            r0 = r0 + ((long) Color.red(r10));
            r3 = r3 + ((long) Color.green(r10));
            r5 = r5 + ((long) Color.blue(r10));
            r8 = r8 + 1;
            r9 = r9 + 4;
            goto L7
        L9:
            r7 = r7 + 4;
            goto L4
        L10:
            if (r8 != 0) goto L13;
            return -12961220;
        L13:
            long r11 = r8;
            return Color.rgb((int) (r0 / r11), (int) (r3 / r11), (int) (r5 / r11));
        }

        public void release() {
            Bitmap r0 = this.current;
            if (r0 == null) goto L5;
            r0.recycle();
        L5:
            Bitmap r1 = this.previous;
            if (r1 == null) goto L8;
            r1.recycle();
        L8:
            this.previous = null;
            this.current = null;
        }

        @Override // android.view.View
        protected void onDraw(Canvas r9) {
            float r6 = (SystemClock.elapsedRealtime() - this.start) / 1000.0f;
            if (this.fade >= 1.0f) goto L5;
            LiveBackground r2 = this;
            Canvas r3 = r9;
            r2.drawLayer(r3, this.previous, this.previousAvg, r6, 255);
        L6:
            r2.drawLayer(r3, r2.current, r2.currentAvg, r6, (int) (r2.fade * 255.0f));
            r3.drawColor(520093696);
            if (r2.animating == false) goto L10;
            r2.postInvalidateDelayed(33);
            return;
        L10:
            return;
        L5:
            r2 = this;
            r3 = r9;
            goto L6
        }

        private void drawLayer(Canvas r15, Bitmap r16, int r17, float r18, int r19) {
            float r6 = getWidth();
            float r7 = getHeight();
            this.solid.setColor(r17);
            this.solid.setAlpha(r19);
            r15.drawRect(0.0f, 0.0f, r6, r7, this.solid);
            if (r16 != null) goto L5;
            return;
        L5:
            if (r16.isRecycled() == true) goto L25;
            float r2 = ((float) Math.hypot(r6, r7)) * 1.25f;
            int r3 = 0;
        L8:
            if (r3 >= 2) goto L26;
            if (r3 != 0) goto L11;
            float r4 = 7.0f;
        L12:
            float r5 = r4 * r18;
            float r8 = r3;
            float r9 = (((float) Math.sin((0.13f * r18) + (2.1f * r8))) * r6) * 0.18f;
            float r10 = (((float) Math.cos((0.1f * r18) + (r8 * 1.3f))) * r7) * 0.12f;
            float r11 = r2 / r16.getWidth();
            if (r3 != 0) goto L15;
            float r12 = 1.0f;
        L16:
            float r13 = r11 * r12;
            this.matrix.reset();
            this.matrix.postTranslate((-r16.getWidth()) / 2.0f, (-r16.getHeight()) / 2.0f);
            this.matrix.postScale(r13, r13);
            this.matrix.postRotate(r5 + (r3 * 140));
            this.matrix.postTranslate((r6 / 2.0f) + r9, (r7 / 2.0f) + r10);
            Paint r14 = this.bitmapPaint;
            if (r3 != 0) goto L19;
            int r20 = r19;
        L20:
            r14.setAlpha(r20);
            r15.drawBitmap(r16, this.matrix, this.bitmapPaint);
            r3 = r3 + 1;
            goto L8
        L19:
            r20 = (int) (r19 * 0.55f);
            goto L20
        L15:
            r12 = 0.8f;
            goto L16
        L11:
            r4 = -10.0f;
            goto L12
        L26:
            return;
        }
    }

    public static class Slider extends View {
        private int bufferColor;
        private Delegate delegate;
        private boolean dragging;
        private float expand;
        private ValueAnimator expandAnimator;
        private int fillColor;
        private int fillIdleColor;
        private boolean knob;
        private boolean moved;
        private final Paint paint;
        private final RectF rect;
        private float secondary;
        private float startValue;
        private float startX;
        private final float thick;
        private final float thin;
        private final int touchSlop;
        private int trackColor;
        private float value;

        public interface Delegate {
            void onDragEnd(float r1);

            void onDragStart();

            void onValueChanged(float r1);
        }

        public static /* synthetic */ void $r8$lambda$ej7ARn2wEJbGI4fTUxG0j2aDMl4(Slider r0, ValueAnimator r1) {
            r0.lambda$animateExpand$0(r1);
        }

        public void setTelegramStyle(int r1, int r2, int r3) {
            this.trackColor = r1;
            this.bufferColor = r2;
            this.fillColor = r3;
            this.fillIdleColor = r3;
            this.knob = false;
            invalidate();
        }

        public Slider(Context r3, float r4, float r5) {
            super(r3);
            Paint r0 = new Paint(1);
            IosFonts.onNewPaint(r0);
            this.paint = r0;
            this.rect = new RectF();
            this.trackColor = 872415231;
            this.bufferColor = 654311423;
            this.fillColor = -1;
            this.fillIdleColor = -1711276033;
            this.thin = AndroidUtilities.dp(r4);
            this.thick = AndroidUtilities.dp(r5);
            this.touchSlop = ViewConfiguration.get(r3).getScaledTouchSlop();
        }

        public void setDelegate(Delegate r1) {
            this.delegate = r1;
        }

        public boolean isDragging() {
            return this.dragging;
        }

        public float getValue() {
            return this.value;
        }

        public void setValue(float r2) {
            if (this.dragging == true) goto L8;
            float r3 = Math.max(0.0f, Math.min(1.0f, r2));
            if (r3 == this.value) goto L9;
            this.value = r3;
            invalidate();
            return;
        L9:
            return;
        }

        public void setSecondary(float r2) {
            this.secondary = Math.max(0.0f, Math.min(1.0f, r2));
            invalidate();
        }

        public float getExpand() {
            return this.expand;
        }

        private void animateExpand(float r4) {
            ValueAnimator r0 = this.expandAnimator;
            if (r0 == null) goto L5;
            r0.cancel();
        L5:
            ValueAnimator r1 = ValueAnimator.ofFloat(new float[]{this.expand, r4});
            this.expandAnimator = r1;
            if (r4 <= this.expand) goto L8;
            long r2 = 180;
        L9:
            r1.setDuration(r2);
            this.expandAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            this.expandAnimator.addUpdateListener(new IosgramMusicUi$Slider$$ExternalSyntheticLambda0(this));
            this.expandAnimator.start();
            return;
        L8:
            r2 = 320;
            goto L9
        }

        private /* synthetic */ void lambda$animateExpand$0(ValueAnimator r1) {
            this.expand = ((Float) r1.getAnimatedValue()).floatValue();
            invalidate();
            if ((getParent() instanceof View) == false) goto L6;
            ((View) getParent()).invalidate();
            return;
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r9) {
            float r1 = Math.max(1.0f, getWidth() + ((AndroidUtilities.dp(6.0f) * this.expand) * 2.0f));
            int r3 = r9.getActionMasked();
            if (r3 != 0) goto L5;
            getParent().requestDisallowInterceptTouchEvent(true);
            this.moved = false;
            this.startX = r9.getX();
            this.startValue = this.value;
            animateExpand(1.0f);
            return true;
        L5:
            if (r3 == 1) goto L31;
            if (r3 == 2) goto L18;
            if (r3 == 3) goto L13;
            return super.onTouchEvent(r9);
        L13:
            if (this.moved == false) goto L15;
            this.value = this.startValue;
            invalidate();
        L15:
            this.dragging = false;
            animateExpand(0.0f);
            return true;
        L18:
            if (this.moved == true) goto L25;
            if (Math.abs(r9.getX() - this.startX) <= (this.touchSlop / 2.0f)) goto L25;
            this.moved = true;
            this.dragging = true;
            Delegate r2 = this.delegate;
            if (r2 == null) goto L25;
            r2.onDragStart();
        L25:
            if (this.moved == false) goto L29;
            this.value = Math.max(0.0f, Math.min(1.0f, this.startValue + ((r9.getX() - this.startX) / r1)));
            invalidate();
            Delegate r10 = this.delegate;
            if (r10 == null) goto L29;
            r10.onValueChanged(this.value);
        L29:
            return true;
        L31:
            if (this.moved == true) goto L38;
            Delegate r4 = this.delegate;
            if (r4 == null) goto L35;
            r4.onDragStart();
        L35:
            this.value = Math.max(0.0f, Math.min(1.0f, r9.getX() / Math.max(1, getWidth())));
            invalidate();
            Delegate r11 = this.delegate;
            if (r11 == null) goto L38;
            r11.onValueChanged(this.value);
        L38:
            this.dragging = false;
            animateExpand(0.0f);
            Delegate r12 = this.delegate;
            if (r12 == null) goto L41;
            r12.onDragEnd(this.value);
        L41:
            return true;
        }

        @Override // android.view.View
        protected void onDraw(Canvas r13) {
            boolean r0 = this.knob;
            float r1 = this.thin;
            if (r0 == false) goto L9;
            float r2 = getHeight() / 2.0f;
            float r4 = getWidth();
            float r6 = r1 / 2.0f;
            float r7 = r2 - r6;
            float r8 = r2 + r6;
            this.rect.set(0.0f, r7, r4, r8);
            this.paint.setColor(this.trackColor);
            r13.drawRoundRect(this.rect, r6, r6, this.paint);
            float r5 = this.secondary;
            if (r5 <= this.value) goto L7;
            this.rect.set(0.0f, r7, ((r4 - 0.0f) * r5) + 0.0f, r8);
            this.paint.setColor(this.bufferColor);
            r13.drawRoundRect(this.rect, r6, r6, this.paint);
        L7:
            float r9 = ((r4 - 0.0f) * this.value) + 0.0f;
            this.rect.set(0.0f, r7, Math.max(r1 + 0.0f, r9), r8);
            this.paint.setColor(this.fillColor);
            r13.drawRoundRect(this.rect, r6, r6, this.paint);
            float r3 = AndroidUtilities.dp(6.0f) + (AndroidUtilities.dp(3.0f) * this.expand);
            r13.drawCircle(Math.max(r3 - AndroidUtilities.dp(2.0f), Math.min((r4 - r3) + AndroidUtilities.dp(2.0f), r9)), r2, r3, this.paint);
            return;
        L9:
            float r10 = r1 + ((this.thick - r1) * this.expand);
            float r11 = AndroidUtilities.dp(6.0f) * this.expand;
            float r12 = -r11;
            float r14 = getWidth() + r11;
            float r15 = getHeight() / 2.0f;
            float r16 = r10 / 2.0f;
            float r17 = r15 - r16;
            float r18 = r15 + r16;
            this.rect.set(r12, r17, r14, r18);
            this.paint.setColor(this.trackColor);
            r13.drawRoundRect(this.rect, r16, r16, this.paint);
            float r19 = this.secondary;
            if (r19 <= this.value) goto L12;
            this.rect.set(r12, r17, ((r14 - r12) * r19) + r12, r18);
            this.paint.setColor(this.bufferColor);
            r13.drawRoundRect(this.rect, r16, r16, this.paint);
        L12:
            r13.save();
            this.rect.set(r12, r17, r14, r18);
            Path r20 = new Path();
            r20.addRoundRect(this.rect, r16, r16, Path.Direction.CW);
            r13.clipPath(r20);
            this.paint.setColor(ColorUtils.blendARGB(this.fillIdleColor, this.fillColor, this.expand));
            r13.drawRect(r12, r17, r12 + ((r14 - r12) * this.value), r18, this.paint);
            r13.restore();
        }
    }

    private IosgramMusicUi() {
    }
}
