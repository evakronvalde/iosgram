package org.telegram.ui.iosgram;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramViewerChrome {
    public static final int BACK = 2;
    public static final int CHECK = 11;
    public static final int CLOSE = 0;
    public static final int COMPASS = 6;
    public static final int DOWN = 8;
    public static final int FORWARD = 3;
    public static final int MORE = 1;
    public static final int RELOAD = 5;
    public static final int SEARCH = 9;
    public static final int SHARE = 4;
    public static final int STOP = 10;
    public static final int UP = 7;

    public static class GlassButton extends View {
        private final Paint fill;
        private boolean glass;
        private final Paint glyph;
        private final Path path;
        private float press;
        private ValueAnimator pressAnimator;
        private final Paint pressPaint;
        private final RectF r;
        private final Paint rim;
        private int type;

        /* JADX INFO: renamed from: $r8$lambda$mup6iBPJZHf8onSHsGaqm2XP-Pc, reason: not valid java name */
        public static /* synthetic */ void m4079$r8$lambda$mup6iBPJZHf8onSHsGaqm2XPPc(GlassButton r0, ValueAnimator r1) {
            r0.lambda$setPressed$0(r1);
        }

        public GlassButton(Context r4, int r5) {
            super(r4);
            Paint r6 = new Paint(1);
            IosFonts.onNewPaint(r6);
            this.fill = r6;
            Paint r7 = new Paint(1);
            IosFonts.onNewPaint(r7);
            this.rim = r7;
            Paint r8 = new Paint(1);
            IosFonts.onNewPaint(r8);
            this.glyph = r8;
            this.r = new RectF();
            this.path = new Path();
            this.glass = true;
            Paint r1 = new Paint(1);
            IosFonts.onNewPaint(r1);
            this.pressPaint = r1;
            this.type = r5;
            if (Build.VERSION.SDK_INT >= 28) goto L5;
            setLayerType(1, null);
        L5:
            r8.setStyle(Paint.Style.STROKE);
            r8.setStrokeCap(Paint.Cap.ROUND);
            r8.setStrokeJoin(Paint.Join.ROUND);
            if (IosgramViewerChrome.dark() == false) goto L8;
            int r3 = 704643071;
        L9:
            r1.setColor(r3);
            return;
        L8:
            r3 = 436207616;
            goto L9
        }

        @Override // android.view.View
        public void setPressed(boolean r5) {
            boolean r0 = isPressed();
            super.setPressed(r5);
            if (r0 != r5) goto L5;
            return;
        L5:
            ValueAnimator r1 = this.pressAnimator;
            if (r1 == null) goto L8;
            r1.cancel();
        L8:
            float r2 = this.press;
            if (r5 == false) goto L11;
            float r3 = 1.0f;
        L12:
            ValueAnimator r4 = ValueAnimator.ofFloat(new float[]{r2, r3});
            this.pressAnimator = r4;
            if (r5 == false) goto L15;
            long r6 = 90;
        L16:
            r4.setDuration(r6);
            this.pressAnimator.addUpdateListener(new IosgramViewerChrome$GlassButton$$ExternalSyntheticLambda0(this));
            this.pressAnimator.start();
            return;
        L15:
            r6 = 260;
            goto L16
        L11:
            r3 = 0.0f;
            goto L12
        }

        private /* synthetic */ void lambda$setPressed$0(ValueAnimator r1) {
            this.press = ((Float) r1.getAnimatedValue()).floatValue();
            invalidate();
        }

        public void setType(int r2) {
            if (this.type == r2) goto L6;
            this.type = r2;
            invalidate();
            return;
        }

        public GlassButton plain() {
            this.glass = false;
            return this;
        }

        @Override // android.view.View
        public void setEnabled(boolean r1) {
            super.setEnabled(r1);
            invalidate();
        }

        @Override // android.view.View
        protected void onDraw(Canvas r21) {
            float r2 = getWidth();
            float r3 = getHeight();
            float r7 = r2 / 2.0f;
            float r8 = r3 / 2.0f;
            if (this.glass == false) goto L6;
            float r5 = (Math.min(r2, r3) / 2.0f) - AndroidUtilities.dp(4.0f);
            this.r.set(r7 - r5, r8 - r5, r7 + r5, r8 + r5);
            IosgramViewerChrome.drawGlass(r21, this.r, r5, this.fill, this.rim);
        L6:
            if (this.press <= 0.0f) goto L12;
            int r6 = this.pressPaint.getColor();
            this.pressPaint.setAlpha((int) (Color.alpha(r6) * this.press));
            float r4 = Math.min(r2, r3) / 2.0f;
            if (this.glass == false) goto L10;
            float r9 = 4.0f;
        L11:
            r21.drawCircle(r7, r8, r4 - AndroidUtilities.dp(r9), this.pressPaint);
            this.pressPaint.setColor(r6);
            goto L12
        L10:
            r9 = 1.0f;
        L12:
            Paint r10 = this.glyph;
            if (isEnabled() == false) goto L16;
            int r11 = IosgramViewerChrome.label();
        L19:
            r10.setColor(r11);
            this.glyph.setStrokeWidth(AndroidUtilities.dp(2.0f));
            this.glyph.setStyle(Paint.Style.STROKE);
            float r12 = AndroidUtilities.dp(6.5f);
            this.path.reset();
            switch(this.type) {
                case 0: goto L46;
                case 1: goto L42;
                case 2: goto L40;
                case 3: goto L38;
                case 4: goto L36;
                case 5: goto L34;
                case 6: goto L32;
                case 7: goto L30;
                case 8: goto L28;
                case 9: goto L26;
                case 10: goto L24;
                case 11: goto L22;
                default: goto L49;
            };
        L22:
            this.path.moveTo(r7 - AndroidUtilities.dp(7.0f), r8);
            this.path.lineTo(r7 - AndroidUtilities.dp(2.0f), AndroidUtilities.dp(5.0f) + r8);
            this.path.lineTo(r7 + AndroidUtilities.dp(7.5f), r8 - AndroidUtilities.dp(5.5f));
            this.glyph.setStrokeWidth(AndroidUtilities.dp(2.4f));
            r21.drawPath(this.path, this.glyph);
            return;
        L24:
            this.glyph.setStrokeWidth(AndroidUtilities.dp(1.6f));
            r21.drawCircle(r7, r8, AndroidUtilities.dp(9.0f), this.glyph);
            this.glyph.setStyle(Paint.Style.FILL);
            float r13 = AndroidUtilities.dp(3.4f);
            this.r.set(r7 - r13, r8 - r13, r7 + r13, r8 + r13);
            r21.drawRoundRect(this.r, AndroidUtilities.dp(1.2f), AndroidUtilities.dp(1.2f), this.glyph);
            this.glyph.setStyle(Paint.Style.STROKE);
            return;
        L26:
            float r14 = AndroidUtilities.dp(6.5f);
            this.glyph.setStrokeWidth(AndroidUtilities.dp(2.2f));
            r21.drawCircle(r7 - AndroidUtilities.dp(1.5f), r8 - AndroidUtilities.dp(1.5f), r14, this.glyph);
            r21.drawLine(AndroidUtilities.dp(3.5f) + r7, AndroidUtilities.dp(3.5f) + r8, r7 + AndroidUtilities.dp(8.5f), AndroidUtilities.dp(8.5f) + r8, this.glyph);
            return;
        L28:
            this.path.moveTo(r7 - AndroidUtilities.dp(7.0f), r8 - AndroidUtilities.dp(3.5f));
            this.path.lineTo(r7, AndroidUtilities.dp(3.5f) + r8);
            this.path.lineTo(r7 + AndroidUtilities.dp(7.0f), r8 - AndroidUtilities.dp(3.5f));
            this.glyph.setStrokeWidth(AndroidUtilities.dp(2.3f));
            r21.drawPath(this.path, this.glyph);
            return;
        L30:
            this.path.moveTo(r7 - AndroidUtilities.dp(7.0f), AndroidUtilities.dp(3.5f) + r8);
            this.path.lineTo(r7, r8 - AndroidUtilities.dp(3.5f));
            this.path.lineTo(r7 + AndroidUtilities.dp(7.0f), r8 + AndroidUtilities.dp(3.5f));
            this.glyph.setStrokeWidth(AndroidUtilities.dp(2.3f));
            r21.drawPath(this.path, this.glyph);
            return;
        L32:
            float r15 = AndroidUtilities.dp(9.0f);
            this.glyph.setStrokeWidth(AndroidUtilities.dp(1.8f));
            r21.drawCircle(r7, r8, r15, this.glyph);
            this.glyph.setStyle(Paint.Style.FILL);
            this.path.moveTo(AndroidUtilities.dp(4.5f) + r7, r8 - AndroidUtilities.dp(4.5f));
            this.path.lineTo(AndroidUtilities.dp(1.5f) + r7, AndroidUtilities.dp(1.5f) + r8);
            this.path.lineTo(r7 - AndroidUtilities.dp(4.5f), AndroidUtilities.dp(4.5f) + r8);
            this.path.lineTo(r7 - AndroidUtilities.dp(1.5f), r8 - AndroidUtilities.dp(1.5f));
            this.path.close();
            r21.drawPath(this.path, this.glyph);
            return;
        L34:
            float r16 = AndroidUtilities.dp(8.0f);
            float r17 = r8 - r16;
            this.r.set(r7 - r16, r17, r7 + r16, r8 + r16);
            this.glyph.setStrokeWidth(AndroidUtilities.dp(2.0f));
            r21.drawArc(this.r, -40.0f, 310.0f, false, this.glyph);
            this.path.moveTo(r7 - AndroidUtilities.dp(3.2f), r17 - AndroidUtilities.dp(3.6f));
            this.path.lineTo(AndroidUtilities.dp(0.8f) + r7, r17);
            this.path.lineTo(r7 - AndroidUtilities.dp(3.2f), r17 + AndroidUtilities.dp(3.6f));
            r21.drawPath(this.path, this.glyph);
            return;
        L36:
            float r18 = AndroidUtilities.dp(7.5f);
            float r19 = r8 - AndroidUtilities.dp(2.0f);
            float r20 = AndroidUtilities.dp(9.0f) + r8;
            this.path.moveTo(r7 - AndroidUtilities.dp(3.5f), r19);
            float r22 = r7 - r18;
            this.path.lineTo(r22, r19);
            this.path.lineTo(r22, r20);
            float r23 = r18 + r7;
            this.path.lineTo(r23, r20);
            this.path.lineTo(r23, r19);
            this.path.lineTo(AndroidUtilities.dp(3.5f) + r7, r19);
            this.glyph.setStrokeWidth(AndroidUtilities.dp(1.8f));
            r21.drawPath(this.path, this.glyph);
            r21.drawLine(r7, r8 - AndroidUtilities.dp(10.0f), r7, r8 + AndroidUtilities.dp(3.0f), this.glyph);
            this.path.reset();
            this.path.moveTo(r7 - AndroidUtilities.dp(4.0f), r8 - AndroidUtilities.dp(6.0f));
            this.path.lineTo(r7, r8 - AndroidUtilities.dp(10.0f));
            this.path.lineTo(r7 + AndroidUtilities.dp(4.0f), r8 - AndroidUtilities.dp(6.0f));
            r21.drawPath(this.path, this.glyph);
            return;
        L38:
            this.path.moveTo(r7 - AndroidUtilities.dp(3.0f), r8 - AndroidUtilities.dp(8.0f));
            this.path.lineTo(r7 + AndroidUtilities.dp(5.0f), r8);
            this.path.lineTo(r7 - AndroidUtilities.dp(3.0f), r8 + AndroidUtilities.dp(8.0f));
            this.glyph.setStrokeWidth(AndroidUtilities.dp(2.4f));
            r21.drawPath(this.path, this.glyph);
            return;
        L40:
            this.path.moveTo(r7 + AndroidUtilities.dp(3.0f), r8 - AndroidUtilities.dp(8.0f));
            this.path.lineTo(r7 - AndroidUtilities.dp(5.0f), r8);
            this.path.lineTo(r7 + AndroidUtilities.dp(3.0f), r8 + AndroidUtilities.dp(8.0f));
            this.glyph.setStrokeWidth(AndroidUtilities.dp(2.4f));
            r21.drawPath(this.path, this.glyph);
            return;
        L42:
            this.glyph.setStyle(Paint.Style.FILL);
            int r24 = -1;
        L44:
            if (r24 > 1) goto L50;
            r21.drawCircle(r7 + (AndroidUtilities.dp(6.5f) * r24), r8, AndroidUtilities.dp(2.1f), this.glyph);
            r24 = r24 + 1;
            goto L44
        L50:
            return;
        L46:
            float r25 = r7 - r12;
            float r26 = r8 - r12;
            float r27 = r7 + r12;
            float r28 = r12 + r8;
            r21.drawLine(r25, r26, r27, r28, this.glyph);
            r21.drawLine(r27, r26, r25, r28, this.glyph);
            return;
        L49:
            return;
        L16:
            if (IosgramViewerChrome.dark() == false) goto L18;
            r11 = 1308622847;
            goto L19
        L18:
            r11 = 1291845632;
            goto L19
        }
    }

    public static class GlassCapsule extends LinearLayout {
        private final Path clip;
        private final Paint fill;
        private float press;
        private ValueAnimator pressAnimator;
        private final Paint pressPaint;
        private float progress;
        private final Paint progressPaint;
        private final RectF r;
        private final Paint rim;

        public static /* synthetic */ void $r8$lambda$9HSLUvMkGDV295F1f31bza6iUUE(GlassCapsule r0, ValueAnimator r1) {
            r0.lambda$setPressed$0(r1);
        }

        public GlassCapsule(Context r3) {
            super(r3);
            Paint r4 = new Paint(1);
            IosFonts.onNewPaint(r4);
            this.fill = r4;
            Paint r5 = new Paint(1);
            IosFonts.onNewPaint(r5);
            this.rim = r5;
            this.r = new RectF();
            this.progress = -1.0f;
            Paint r6 = new Paint(1);
            IosFonts.onNewPaint(r6);
            this.progressPaint = r6;
            this.clip = new Path();
            Paint r7 = new Paint(1);
            IosFonts.onNewPaint(r7);
            this.pressPaint = r7;
            setWillNotDraw(false);
            if (Build.VERSION.SDK_INT >= 28) goto L5;
            setLayerType(1, null);
        L5:
            int r8 = AndroidUtilities.dp(4.0f);
            setPadding(r8, r8, r8, r8);
        }

        @Override // android.view.View
        public void setPressed(boolean r5) {
            boolean r0 = isPressed();
            super.setPressed(r5);
            if (r0 != r5) goto L5;
            return;
        L5:
            if (isClickable() == false) goto L20;
            ValueAnimator r1 = this.pressAnimator;
            if (r1 == null) goto L9;
            r1.cancel();
        L9:
            float r2 = this.press;
            if (r5 == false) goto L12;
            float r3 = 1.0f;
        L13:
            ValueAnimator r4 = ValueAnimator.ofFloat(new float[]{r2, r3});
            this.pressAnimator = r4;
            if (r5 == false) goto L16;
            long r6 = 90;
        L17:
            r4.setDuration(r6);
            this.pressAnimator.addUpdateListener(new IosgramViewerChrome$GlassCapsule$$ExternalSyntheticLambda0(this));
            this.pressAnimator.start();
            return;
        L16:
            r6 = 260;
            goto L17
        L12:
            r3 = 0.0f;
            goto L13
        }

        private /* synthetic */ void lambda$setPressed$0(ValueAnimator r1) {
            this.press = ((Float) r1.getAnimatedValue()).floatValue();
            invalidate();
        }

        public void setProgress(float r1) {
            this.progress = r1;
            invalidate();
        }

        @Override // android.widget.LinearLayout, android.view.View
        protected void onDraw(Canvas r8) {
            float r0 = AndroidUtilities.dp(4.0f);
            this.r.set(r0, r0, getWidth() - r0, getHeight() - r0);
            float r1 = this.r.height() / 2.0f;
            IosgramViewerChrome.drawGlass(r8, this.r, r1, this.fill, this.rim);
            if (this.press <= 0.0f) goto L5;
            this.pressPaint.setColor(Theme.multAlpha(IosgramViewerChrome.label(), this.press * 0.12f));
            r8.drawRoundRect(this.r, r1, r1, this.pressPaint);
        L5:
            float r2 = this.progress;
            if (r2 >= 0.0f) goto L8;
            return;
        L8:
            if (r2 >= 1.0f) goto L12;
            r8.save();
            this.clip.reset();
            this.clip.addRoundRect(this.r, r1, r1, Path.Direction.CW);
            r8.clipPath(this.clip);
            this.progressPaint.setColor(IosColors.accent());
            r8.drawRect(this.r.left, this.r.bottom - AndroidUtilities.dp(2.5f), this.r.left + (this.r.width() * Math.max(0.05f, this.progress)), this.r.bottom, this.progressPaint);
            r8.restore();
            return;
        }
    }

    private IosgramViewerChrome() {
    }

    public static boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    public static int label() {
        if (dark() == false) goto L6;
        return -1;
    L6:
        return -16777216;
    }

    public static int secondary() {
        if (dark() == false) goto L6;
        return -1712591883;
    L6:
        return -1724105661;
    }

    public static int glassFill() {
        if (dark() == false) goto L6;
        return -668588504;
    L6:
        return -419759366;
    }

    public static int background() {
        if (dark() == false) goto L6;
        return -16777216;
    L6:
        return -1;
    }

    static void drawGlass(Canvas r4, RectF r5, float r6, Paint r7, Paint r8) {
        r7.setColor(glassFill());
        float r0 = AndroidUtilities.dp(3.5f);
        float r1 = AndroidUtilities.dp(1.2f);
        if (dark() == false) goto L5;
        int r2 = 1426063360;
    L6:
        r7.setShadowLayer(r0, 0.0f, r1, r2);
        r4.drawRoundRect(r5, r6, r6, r7);
        r8.setStyle(Paint.Style.STROKE);
        r8.setStrokeWidth(Math.max(1, AndroidUtilities.dp(0.8f)));
        if (dark() == false) goto L9;
        int r9 = 536870911;
    L10:
        r8.setColor(r9);
        r4.drawRoundRect(r5, r6, r6, r8);
        return;
    L9:
        r9 = -1711276033;
        goto L10
    L5:
        r2 = 637534208;
        goto L6
    }

    public static TextView text(Context r1, float r2, Typeface r3, int r4) {
        TextView r0 = new TextView(r1);
        IosFonts.textViewSetTypeface(r0, r3);
        IosFonts.textViewSetTextSize(r0, 1, r2);
        r0.setTextColor(r4);
        r0.setSingleLine(true);
        r0.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        r0.setGravity(17);
        return r0;
    }

    public static TextView title(Context r3) {
        return text(r3, 15.0f, IosFonts.semibold(), label());
    }

    public static TextView subtitle(Context r3) {
        return text(r3, 12.0f, IosFonts.regular(), secondary());
    }
}
