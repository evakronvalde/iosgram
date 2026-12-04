package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramRoundCameraControls extends View {
    private final RectF circle;
    private int dragging;
    private float exposure;
    private final Paint fill;
    private boolean hasExposure;
    private boolean hasZoom;
    private final Paint knob;
    private final TextPaint label;
    private final Paint labelBg;
    private String labelText;
    private long labelUntil;
    private long lastFrameTime;
    private Listener listener;
    private float maxZoom;
    private boolean shown;
    private float shownProgress;
    private final Paint sun;
    private final TextPaint text;
    private final RectF tmp;
    private final Paint track;
    private float zoom;

    public interface Listener {
        void onExposure(float r1);

        void onZoom(float r1);
    }

    public IosgramRoundCameraControls(Context r11) {
        super(r11);
        Paint r12 = new Paint(1);
        IosFonts.onNewPaint(r12);
        this.track = r12;
        Paint r1 = new Paint(1);
        IosFonts.onNewPaint(r1);
        this.fill = r1;
        Paint r2 = new Paint(1);
        IosFonts.onNewPaint(r2);
        this.knob = r2;
        Paint r3 = new Paint(1);
        IosFonts.onNewPaint(r3);
        this.sun = r3;
        TextPaint r4 = new TextPaint(1);
        IosFonts.onNewPaint(r4);
        this.text = r4;
        TextPaint r5 = new TextPaint(1);
        IosFonts.onNewPaint(r5);
        this.label = r5;
        Paint r6 = new Paint(1);
        IosFonts.onNewPaint(r6);
        this.labelBg = r6;
        this.circle = new RectF();
        this.tmp = new RectF();
        this.zoom = 1.0f;
        this.maxZoom = 1.0f;
        r12.setColor(1728053247);
        r12.setStrokeCap(Paint.Cap.ROUND);
        r12.setStrokeWidth(AndroidUtilities.dp(3.0f));
        r1.setColor(-10742);
        r1.setStrokeCap(Paint.Cap.ROUND);
        r1.setStrokeWidth(AndroidUtilities.dp(3.0f));
        r2.setColor(-1);
        r2.setShadowLayer(AndroidUtilities.dp(3.0f), 0.0f, AndroidUtilities.dp(1.0f), 1073741824);
        r3.setColor(-10742);
        r3.setStyle(Paint.Style.STROKE);
        r3.setStrokeCap(Paint.Cap.ROUND);
        r3.setStrokeWidth(AndroidUtilities.dpf2(1.6f));
        r4.setColor(-16777216);
        IosFonts.paintSetTextSize(r4, AndroidUtilities.dp(11.0f));
        IosFonts.paintSetTypeface(r4, AndroidUtilities.bold());
        r4.setFontFeatureSettings("tnum");
        r4.setTextAlign(Paint.Align.CENTER);
        r5.setColor(-1);
        IosFonts.paintSetTextSize(r5, AndroidUtilities.dp(15.0f));
        IosFonts.paintSetTypeface(r5, AndroidUtilities.bold());
        r5.setFontFeatureSettings("tnum");
        r5.setTextAlign(Paint.Align.CENTER);
        r6.setColor(1929379840);
        setWillNotDraw(false);
    }

    public void setListener(Listener r1) {
        this.listener = r1;
    }

    public void setCircle(float r2, float r3, float r4, float r5) {
        if (this.circle.left == r2) goto L5;
    L11:
        this.circle.set(r2, r3, r4, r5);
        invalidate();
        return;
    L5:
        if (this.circle.top != r3) goto L11;
        if (this.circle.right != r4) goto L11;
        if (this.circle.bottom != r5) goto L11;
    }

    public void setState(boolean r4, float r5, float r6, boolean r7, float r8) {
        boolean r0 = false;
        if (r4 == true) goto L5;
    L7:
        boolean r9 = false;
    L9:
        if (r6 <= 1.05f) goto L11;
        r0 = true;
    L11:
        float r10 = Math.max(1.0f, r6);
        int r2 = this.dragging;
        if (r2 != 1) goto L15;
        r5 = this.zoom;
    L15:
        if (r2 != 2) goto L18;
        r8 = this.exposure;
    L18:
        if (r9 == this.shown) goto L20;
    L30:
        this.shown = r9;
        this.hasZoom = r0;
        this.hasExposure = r7;
        this.zoom = r5;
        this.maxZoom = r10;
        this.exposure = r8;
        invalidate();
        return;
    L20:
        if (r0 != this.hasZoom) goto L30;
        if (r7 != this.hasExposure) goto L30;
        if (Math.abs(r5 - this.zoom) >= 0.005f) goto L30;
        if (Math.abs(r10 - this.maxZoom) >= 0.005f) goto L30;
        if (Math.abs(r8 - this.exposure) >= 0.005f) goto L30;
        return;
    L5:
        if (IosgramRoundCamera.sliders() == false) goto L7;
        r9 = true;
        goto L9
    }

    public void showLabel(CharSequence r5) {
        if (r5 != null) goto L4;
        String r6 = null;
    L5:
        this.labelText = r6;
        this.labelUntil = System.currentTimeMillis() + 1200;
        invalidate();
        return;
    L4:
        r6 = r5.toString();
        goto L5
    }

    private float zoomLeft() {
        return this.circle.centerX() - (this.circle.width() * 0.36f);
    }

    private float zoomRight() {
        return this.circle.centerX() + (this.circle.width() * 0.36f);
    }

    private float zoomY() {
        return this.circle.bottom + AndroidUtilities.dp(26.0f);
    }

    private float expX() {
        return Math.min(this.circle.right + AndroidUtilities.dp(26.0f), getWidth() - AndroidUtilities.dp(24.0f));
    }

    private float expTop() {
        return this.circle.centerY() - (this.circle.height() * 0.32f);
    }

    private float expBottom() {
        return this.circle.centerY() + (this.circle.height() * 0.32f);
    }

    public boolean handleTouch(MotionEvent r9) {
        if (this.shown == true) goto L5;
    L53:
        this.dragging = 0;
        return false;
    L5:
        if (this.shownProgress < 0.5f) goto L53;
        if (this.circle.isEmpty() == true) goto L53;
        float r0 = r9.getX();
        float r2 = r9.getY();
        int r10 = r9.getActionMasked();
        if (r10 == 0) goto L29;
        if (r10 == 1) goto L24;
        if (r10 == 2) goto L19;
        if (r10 == 3) goto L24;
        if (this.dragging == 0) goto L17;
        return true;
    L17:
        return false;
    L19:
        if (this.dragging != 0) goto L21;
        return false;
    L21:
        apply(r0, r2);
        return true;
    L24:
        if (this.dragging != 0) goto L26;
        return false;
    L26:
        apply(r0, r2);
        this.dragging = 0;
        invalidate();
        return true;
    L29:
        if (this.hasZoom == false) goto L40;
        if (r2 <= (zoomY() - AndroidUtilities.dp(22.0f))) goto L40;
        if (r2 >= (zoomY() + AndroidUtilities.dp(22.0f))) goto L40;
        if (r0 <= (zoomLeft() - AndroidUtilities.dp(24.0f))) goto L40;
        if (r0 >= (zoomRight() + AndroidUtilities.dp(24.0f))) goto L40;
        this.dragging = 1;
    L50:
        getParent().requestDisallowInterceptTouchEvent(true);
        apply(r0, r2);
        return true;
    L40:
        if (this.hasExposure == true) goto L42;
    L52:
        return false;
    L42:
        if (r0 <= (expX() - AndroidUtilities.dp(24.0f))) goto L52;
        if (r0 >= (expX() + AndroidUtilities.dp(24.0f))) goto L52;
        if (r2 <= (expTop() - AndroidUtilities.dp(22.0f))) goto L52;
        if (r2 >= (expBottom() + AndroidUtilities.dp(22.0f))) goto L52;
        this.dragging = 2;
        goto L50
    }

    private void apply(float r5, float r6) {
        int r0 = this.dragging;
        float r2 = 0.0f;
        if (r0 != 1) goto L8;
        float r7 = (float) Math.pow(this.maxZoom, Utilities.clamp((r5 - zoomLeft()) / (zoomRight() - zoomLeft()), 1.0f, 0.0f));
        this.zoom = r7;
        Listener r8 = this.listener;
        if (r8 == null) goto L15;
        r8.onZoom(r7);
    L15:
        invalidate();
        return;
    L8:
        if (r0 != 2) goto L15;
        float r9 = (Utilities.clamp((expBottom() - r6) / (expBottom() - expTop()), 1.0f, 0.0f) * 2.0f) - 1.0f;
        if (Math.abs(r9) < 0.06f) goto L12;
        r2 = r9;
    L12:
        this.exposure = r2;
        Listener r10 = this.listener;
        if (r10 == null) goto L15;
        r10.onExposure(r2);
        goto L15
    }

    @Override // android.view.View
    protected void onDraw(Canvas r10) {
        long r0 = SystemClock.uptimeMillis();
        long r2 = this.lastFrameTime;
        if (r2 != 0) goto L5;
        float r3 = 16.0f;
    L6:
        this.lastFrameTime = r0;
        boolean r1 = this.shown;
        if (r1 == false) goto L9;
        float r4 = 1.0f;
    L10:
        float r6 = this.shownProgress;
        if (r6 == r4) goto L16;
        if (r1 == false) goto L14;
        float r5 = Math.min(1.0f, r6 + (r3 / 200.0f));
    L15:
        this.shownProgress = r5;
        invalidate();
    L18:
        if (this.circle.isEmpty() == true) goto L35;
        float r7 = CubicBezierInterpolator.EASE_OUT.getInterpolation(this.shownProgress);
        if (r7 <= 0.0f) goto L28;
        if (this.hasZoom == false) goto L25;
        drawZoom(r10, r7);
    L25:
        if (this.hasExposure == false) goto L28;
        drawExposure(r10, r7);
    L28:
        if (this.labelText == null) goto L36;
        long r8 = this.labelUntil - System.currentTimeMillis();
        if (r8 > 0) goto L33;
        this.labelText = null;
        return;
    L33:
        float r9 = Math.min(1.0f, r8 / 250.0f);
        float r11 = this.label.measureText(this.labelText) + AndroidUtilities.dp(24.0f);
        float r12 = AndroidUtilities.dp(30.0f);
        float r13 = r11 / 2.0f;
        this.tmp.set(this.circle.centerX() - r13, this.circle.top + AndroidUtilities.dp(18.0f), this.circle.centerX() + r13, (this.circle.top + AndroidUtilities.dp(18.0f)) + r12);
        this.labelBg.setAlpha((int) (115.0f * r9));
        float r14 = r12 / 2.0f;
        r10.drawRoundRect(this.tmp, r14, r14, this.labelBg);
        this.label.setAlpha((int) (r9 * 255.0f));
        r10.drawText(this.labelText, this.tmp.centerX(), this.tmp.centerY() + AndroidUtilities.dp(5.0f), this.label);
        invalidate();
        return;
    L36:
        return;
    L35:
        return;
    L14:
        r5 = Math.max(0.0f, r6 - (r3 / 160.0f));
        goto L15
    L16:
        this.lastFrameTime = 0;
        goto L18
    L9:
        r4 = 0.0f;
        goto L10
    L5:
        r3 = Math.min(32.0f, Math.max(1.0f, r0 - r2));
        goto L6
    }

    private void drawZoom(Canvas r11, float r12) {
        float r1 = zoomLeft();
        float r3 = zoomRight();
        float r2 = zoomY();
        this.track.setAlpha((int) (102.0f * r12));
        r11.drawLine(r1, r2, r3, r2, this.track);
        if (this.maxZoom > 1.0f) goto L5;
        float r13 = 0.0f;
    L6:
        float r4 = ((r3 - r1) * Utilities.clamp(r13, 1.0f, 0.0f)) + r1;
        int r14 = (int) (r12 * 255.0f);
        this.fill.setAlpha(r14);
        r11.drawLine(r1, r2, r4, r2, this.fill);
        if (this.dragging != 1) goto L9;
        float r15 = 15.0f;
    L10:
        float r16 = AndroidUtilities.dp(r15);
        this.knob.setAlpha(r14);
        r11.drawCircle(r4, r2, r16, this.knob);
        this.text.setAlpha(r14);
        if (this.zoom >= 9.95f) goto L13;
        String r17 = String.format(Locale.US, "%.1f×", new Object[]{Float.valueOf(this.zoom)});
    L14:
        TextPaint r5 = this.text;
        if (this.zoom >= 9.95f) goto L17;
        float r18 = 10.0f;
    L18:
        IosFonts.paintSetTextSize(r5, AndroidUtilities.dp(r18));
        r11.drawText(r17.replace(".0×", "×"), r4, r2 + AndroidUtilities.dp(4.0f), this.text);
        return;
    L17:
        r18 = 11.0f;
        goto L18
    L13:
        r17 = Math.round(this.zoom) + "×";
        goto L14
    L9:
        r15 = 13.0f;
        goto L10
    L5:
        r13 = (float) (Math.log(this.zoom) / Math.log(this.maxZoom));
        goto L6
    }

    private void drawExposure(Canvas r13, float r14) {
        float r1 = expX();
        float r2 = expTop();
        float r4 = expBottom();
        this.track.setAlpha((int) (102.0f * r14));
        r13.drawLine(r1, r2, r1, r4, this.track);
        float r15 = (r2 + r4) / 2.0f;
        float r5 = (r4 - r2) / 2.0f;
        float r3 = this.exposure;
        float r6 = r15 - (r5 * r3);
        if (Math.abs(r3) <= 0.01f) goto L6;
        this.fill.setAlpha((int) (r14 * 255.0f));
        r13.drawLine(r1, r15, r1, r6, this.fill);
    L6:
        if (this.dragging != 2) goto L8;
        float r16 = 7.0f;
    L9:
        float r17 = AndroidUtilities.dp(r16);
        int r18 = (int) (r14 * 255.0f);
        this.knob.setAlpha(r18);
        r13.drawCircle(r1, r6, AndroidUtilities.dp(7.0f) + r17, this.knob);
        this.sun.setAlpha(r18);
        this.sun.setStyle(Paint.Style.FILL);
        r13.drawCircle(r1, r6, 0.55f * r17, this.sun);
        this.sun.setStyle(Paint.Style.STROKE);
        int r19 = 0;
    L11:
        if (r19 >= 8) goto L13;
        double r7 = (((double) r19) * 3.141592653589793d) / 4.0d;
        float r8 = ((float) Math.cos(r7)) * r17;
        float r9 = ((float) Math.sin(r7)) * r17;
        r13.drawLine(r1 + (r8 * 0.85f), r6 + (0.85f * r9), r1 + (r8 * 1.3f), r6 + (r9 * 1.3f), this.sun);
        r19 = r19 + 1;
        goto L11
    L13:
        return;
    L8:
        r16 = 6.0f;
        goto L9
    }
}
