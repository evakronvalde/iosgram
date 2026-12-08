package org.telegram.ui.ios;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.SimpleTextView;

/**
 * #87: the iOS activity indicator shown left of «Соединение…» / «Обновление…» / «Ожидание сети…» in the chat-list title
 * (ChatListTitleView: ActivityIndicator(.custom(navigationBar.primaryTextColor, 22, 1.5, false), speed: .slow) →
 * system UIActivityIndicatorView: 8 rounded spokes, the bright one stepping round, tinted with the title colour).
 * The title and the indicator are centred together, the gap is 4 pt (SimpleTextView drawable padding).
 */
public class IosActivityIndicatorDrawable extends Drawable {

    private static final int SPOKES = 8;
    private static final long PERIOD_MS = 800; // one revolution (stepwise, like UIActivityIndicatorView)
    private static final float[] SPOKE_COS = new float[SPOKES];
    private static final float[] SPOKE_SIN = new float[SPOKES];

    static {
        for (int i = 0; i < SPOKES; i++) {
            final double ang = Math.PI * 2 * i / SPOKES - Math.PI / 2;
            SPOKE_COS[i] = (float) Math.cos(ang);
            SPOKE_SIN[i] = (float) Math.sin(ang);
        }
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SimpleTextView colorSource;
    private final int size;
    private int customColor = 0;
    private int alpha = 255;
    private final long start = SystemClock.elapsedRealtime();

    public IosActivityIndicatorDrawable(SimpleTextView colorSource) {
        this.colorSource = colorSource;
        size = AndroidUtilities.dp(20);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(AndroidUtilities.dpf2(2.2f));
    }

    public IosActivityIndicatorDrawable(int sizePx) {
        this.colorSource = null;
        this.size = Math.max(AndroidUtilities.dp(16), sizePx);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(AndroidUtilities.dpf2(2f), this.size * 0.095f));
    }

    public void setColor(int color) {
        if (this.customColor != color) {
            this.customColor = color;
            invalidateSelf();
        }
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        final android.graphics.Rect b = getBounds();
        final float cx = b.exactCenterX(), cy = b.exactCenterY();
        final float r = Math.min(b.width(), b.height()) / 2f - paint.getStrokeWidth() / 2f;
        final float inner = r * 0.48f;
        final android.view.View host = host();
        final int color = customColor != 0 ? customColor : (host instanceof SimpleTextView ? ((SimpleTextView) host).getTextColor() : colorSource != null ? colorSource.getTextColor() : 0xff8e8e93);
        final long t = (SystemClock.elapsedRealtime() - start) % PERIOD_MS;
        final int head = (int) (t * SPOKES / PERIOD_MS);
        for (int i = 0; i < SPOKES; i++) {
            // the spoke at «head» is the brightest, the trail fades over the following spokes
            final int age = (head - i + SPOKES) % SPOKES;
            final float a = 1f - age * (0.75f / (SPOKES - 1));
            paint.setColor(color);
            paint.setAlpha((int) (Color_alpha(color) * a * alpha / 255f));
            final float cos = SPOKE_COS[i], sin = SPOKE_SIN[i];
            canvas.drawLine(cx + cos * inner, cy + sin * inner, cx + cos * r, cy + sin * r, paint);
        }
        // next step of the spinner
        // (View.scheduleDrawable ignores drawables it does not «verify», so ask the host view directly)
        // #97: the title is drawn inside the header container (glass bar) — invalidating only the text view did not
        // always re-record the parent, so the spinner stood still. Invalidate the view and its parent on the next step.
        // #100: tick the view that is drawing us right now — the ActionBar swaps / recreates its title views (animated
        // title change), so the view given to the constructor could be a hidden old one and the spinner stood still
        final boolean shouldAnimate = host != null && host.isAttachedToWindow()
            && host.getVisibility() == android.view.View.VISIBLE
            && host.getWindowVisibility() == android.view.View.VISIBLE
            && ApplicationLoader.isScreenOn && !ApplicationLoader.mainInterfacePaused;
        final android.view.View prevHost = tickHostRef != null ? tickHostRef.get() : null;
        if (prevHost != null && (prevHost != host || !shouldAnimate)) prevHost.removeCallbacks(tick);
        if (shouldAnimate) {
            if (prevHost != host) tickHostRef = new java.lang.ref.WeakReference<>(host);
            host.removeCallbacks(tick);
            host.postOnAnimationDelayed(tick, PERIOD_MS / SPOKES - (t % (PERIOD_MS / SPOKES)));
        } else {
            tickHostRef = null;
        }
    }

    private java.lang.ref.WeakReference<android.view.View> tickHostRef;

    private android.view.View host() {
        final Callback cb = getCallback();
        if (cb instanceof android.view.View) return (android.view.View) cb;
        return colorSource;
    }

    private final Runnable tick = this::onTick;

    private void onTick() {
        final android.view.View h = host();
        final android.view.View prevHost = tickHostRef != null ? tickHostRef.get() : null;
        if (h == null || !h.isAttachedToWindow() || h.getVisibility() != android.view.View.VISIBLE
                || h.getWindowVisibility() != android.view.View.VISIBLE
                || !ApplicationLoader.isScreenOn || ApplicationLoader.mainInterfacePaused) {
            if (prevHost != null) prevHost.removeCallbacks(tick);
            tickHostRef = null;
            return;
        }
        if (h instanceof SimpleTextView && ((SimpleTextView) h).getLeftDrawable() != this) {
            if (prevHost != null) prevHost.removeCallbacks(tick);
            tickHostRef = null;
            return;
        }
        h.invalidate();
        android.view.ViewParent p = h.getParent();
        if (p instanceof android.view.View) ((android.view.View) p).invalidate();
    }

    private static int Color_alpha(int c) {
        return c >>> 24;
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
        if (this.alpha != alpha) {
            this.alpha = alpha;
            invalidateSelf();
        }
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
