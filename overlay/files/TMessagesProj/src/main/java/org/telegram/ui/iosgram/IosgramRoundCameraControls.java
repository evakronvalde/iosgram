package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.Components.CubicBezierInterpolator;

/**
 * #97 (13): steady controls of the iOSgram round camera, drawn around the circle while recording —
 *  • a vertical exposure slider on the right (sun knob, −1…1 of the device's AE compensation range),
 *  • a horizontal zoom slider under the circle (1× … max, the value stays where you leave it),
 *  • a short label in the circle for the filter / flash colour that was just picked.
 * The host (InstantCameraView) gives the circle bounds and forwards touches; values go back through {@link Listener}.
 */
public class IosgramRoundCameraControls extends View {

    public interface Listener {
        void onZoom(float zoom);

        void onExposure(float exposure);
    }

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sun = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF circle = new RectF();
    private final RectF tmp = new RectF();

    private Listener listener;
    private boolean shown, hasZoom, hasExposure;
    private float shownProgress;
    private float zoom = 1f, maxZoom = 1f, exposure;
    private int dragging; // 0 none, 1 zoom, 2 exposure
    private String labelText;
    private long labelUntil;

    public IosgramRoundCameraControls(Context context) {
        super(context);
        track.setColor(0x66FFFFFF);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setStrokeWidth(dp(3));
        fill.setColor(0xFFFFD60A); // iOS camera yellow
        fill.setStrokeCap(Paint.Cap.ROUND);
        fill.setStrokeWidth(dp(3));
        knob.setColor(0xFFFFFFFF);
        knob.setShadowLayer(dp(3), 0, dp(1), 0x40000000);
        sun.setColor(0xFFFFD60A);
        sun.setStyle(Paint.Style.STROKE);
        sun.setStrokeCap(Paint.Cap.ROUND);
        sun.setStrokeWidth(dpf2(1.6f));
        text.setColor(0xFF000000);
        text.setTextSize(dp(11));
        text.setTypeface(AndroidUtilities.bold());
        text.setFontFeatureSettings("tnum");
        text.setTextAlign(Paint.Align.CENTER);
        label.setColor(0xFFFFFFFF);
        label.setTextSize(dp(15));
        label.setTypeface(AndroidUtilities.bold());
        label.setFontFeatureSettings("tnum");
        label.setTextAlign(Paint.Align.CENTER);
        labelBg.setColor(0x73000000);
        setWillNotDraw(false);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setCircle(float l, float t, float r, float b) {
        if (circle.left != l || circle.top != t || circle.right != r || circle.bottom != b) {
            circle.set(l, t, r, b);
            invalidate();
        }
    }

    public void setState(boolean shown, float zoom, float maxZoom, boolean hasExposure, float exposure) {
        final boolean sh = shown && IosgramRoundCamera.sliders();
        final boolean hz = maxZoom > 1.05f;
        final float mz = Math.max(1f, maxZoom);
        final float z = dragging != 1 ? zoom : this.zoom;
        final float e = dragging != 2 ? exposure : this.exposure;
        if (sh == this.shown && hz == hasZoom && hasExposure == this.hasExposure && Math.abs(z - this.zoom) < 0.005f
                && Math.abs(mz - this.maxZoom) < 0.005f && Math.abs(e - this.exposure) < 0.005f) {
            return; // called from the host's draw — no redraw loop
        }
        this.shown = sh;
        this.hasZoom = hz;
        this.hasExposure = hasExposure;
        this.zoom = z;
        this.maxZoom = mz;
        this.exposure = e;
        invalidate();
    }

    public void showLabel(CharSequence s) {
        labelText = s == null ? null : s.toString();
        labelUntil = System.currentTimeMillis() + 1200;
        invalidate();
    }

    private float zoomLeft() {
        return circle.centerX() - circle.width() * 0.36f;
    }

    private float zoomRight() {
        return circle.centerX() + circle.width() * 0.36f;
    }

    private float zoomY() {
        return circle.bottom + dp(26);
    }

    private float expX() {
        return Math.min(circle.right + dp(26), getWidth() - dp(24));
    }

    private float expTop() {
        return circle.centerY() - circle.height() * 0.32f;
    }

    private float expBottom() {
        return circle.centerY() + circle.height() * 0.32f;
    }

    /** @return true while the touch belongs to a slider */
    public boolean handleTouch(MotionEvent ev) {
        if (!shown || shownProgress < 0.5f || circle.isEmpty()) {
            dragging = 0;
            return false;
        }
        final float x = ev.getX(), y = ev.getY();
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (hasZoom && y > zoomY() - dp(22) && y < zoomY() + dp(22) && x > zoomLeft() - dp(24) && x < zoomRight() + dp(24)) {
                    dragging = 1;
                } else if (hasExposure && x > expX() - dp(24) && x < expX() + dp(24) && y > expTop() - dp(22) && y < expBottom() + dp(22)) {
                    dragging = 2;
                } else {
                    return false;
                }
                getParent().requestDisallowInterceptTouchEvent(true);
                apply(x, y);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging == 0) return false;
                apply(x, y);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging == 0) return false;
                apply(x, y);
                dragging = 0;
                invalidate();
                return true;
        }
        return dragging != 0;
    }

    private void apply(float x, float y) {
        if (dragging == 1) {
            final float p = Utilities.clamp((x - zoomLeft()) / (zoomRight() - zoomLeft()), 1f, 0f);
            // perceptually even: the same finger travel for 1→2× as for 2→4×
            zoom = (float) Math.pow(maxZoom, p);
            if (listener != null) listener.onZoom(zoom);
        } else if (dragging == 2) {
            final float p = Utilities.clamp((expBottom() - y) / (expBottom() - expTop()), 1f, 0f);
            float e = p * 2f - 1f;
            if (Math.abs(e) < 0.06f) e = 0f; // a small detent at «auto»
            exposure = e;
            if (listener != null) listener.onExposure(exposure);
        }
        invalidate();
    }

    private long lastFrameTime;

    @Override
    protected void onDraw(Canvas canvas) {
        final long now = android.os.SystemClock.uptimeMillis();
        final float dt = lastFrameTime == 0 ? 16f : Math.min(32f, Math.max(1f, now - lastFrameTime));
        lastFrameTime = now;
        final float target = shown ? 1f : 0f;
        if (shownProgress != target) {
            shownProgress = shown ? Math.min(1f, shownProgress + dt / 200f) : Math.max(0f, shownProgress - dt / 160f);
            invalidate();
        } else {
            lastFrameTime = 0;
        }
        if (circle.isEmpty()) return;
        final float a = CubicBezierInterpolator.EASE_OUT.getInterpolation(shownProgress);
        if (a > 0f) {
            if (hasZoom) drawZoom(canvas, a);
            if (hasExposure) drawExposure(canvas, a);
        }
        if (labelText != null) {
            final long left = labelUntil - System.currentTimeMillis();
            if (left <= 0) {
                labelText = null;
            } else {
                final float la = Math.min(1f, left / 250f);
                final float w = label.measureText(labelText) + dp(24);
                final float h = dp(30);
                tmp.set(circle.centerX() - w / 2f, circle.top + dp(18), circle.centerX() + w / 2f, circle.top + dp(18) + h);
                labelBg.setAlpha((int) (0x73 * la));
                canvas.drawRoundRect(tmp, h / 2f, h / 2f, labelBg);
                label.setAlpha((int) (255 * la));
                canvas.drawText(labelText, tmp.centerX(), tmp.centerY() + dp(5), label);
                invalidate();
            }
        }
    }

    private void drawZoom(Canvas canvas, float a) {
        final float l = zoomLeft(), r = zoomRight(), y = zoomY();
        track.setAlpha((int) (0x66 * a));
        canvas.drawLine(l, y, r, y, track);
        final float p = maxZoom <= 1f ? 0f : (float) (Math.log(zoom) / Math.log(maxZoom));
        final float kx = l + (r - l) * Utilities.clamp(p, 1f, 0f);
        fill.setAlpha((int) (255 * a));
        canvas.drawLine(l, y, kx, y, fill);
        final float kr = dp(dragging == 1 ? 15 : 13);
        knob.setAlpha((int) (255 * a));
        canvas.drawCircle(kx, y, kr, knob);
        text.setAlpha((int) (255 * a));
        final String z = zoom < 9.95f ? String.format(java.util.Locale.US, "%.1f×", zoom) : Math.round(zoom) + "×";
        text.setTextSize(dp(zoom < 9.95f ? 10 : 11));
        canvas.drawText(z.replace(".0×", "×"), kx, y + dp(4), text);
    }

    private void drawExposure(Canvas canvas, float a) {
        final float x = expX(), t = expTop(), b = expBottom();
        track.setAlpha((int) (0x66 * a));
        canvas.drawLine(x, t, x, b, track);
        final float mid = (t + b) / 2f;
        final float ky = mid - (b - t) / 2f * exposure;
        if (Math.abs(exposure) > 0.01f) {
            fill.setAlpha((int) (255 * a));
            canvas.drawLine(x, mid, x, ky, fill);
        }
        // the iOS camera exposure sun: a disc with eight rays
        final float rr = dp(dragging == 2 ? 7 : 6);
        knob.setAlpha((int) (255 * a));
        canvas.drawCircle(x, ky, rr + dp(7), knob);
        sun.setAlpha((int) (255 * a));
        sun.setStyle(Paint.Style.FILL);
        canvas.drawCircle(x, ky, rr * 0.55f, sun);
        sun.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 8; i++) {
            final double ang = Math.PI * i / 4;
            final float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
            canvas.drawLine(x + c * rr * 0.85f, ky + s * rr * 0.85f, x + c * rr * 1.3f, ky + s * rr * 1.3f, sun);
        }
    }
}
