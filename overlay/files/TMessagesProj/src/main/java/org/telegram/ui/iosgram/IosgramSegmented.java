package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.ios.IosFonts;

/** #72: iOS UISegmentedControl (shared by the icon and colour sheets). */
public class IosgramSegmented extends View {

    private final String[] items;
    private int selected;
    private float pos;
    private final Utilities.Callback<Integer> onSelect;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private ValueAnimator animator;

    public IosgramSegmented(Context context, String[] items, int selected, Utilities.Callback<Integer> onSelect) {
        super(context);
        this.items = items;
        this.selected = selected;
        this.pos = selected;
        this.onSelect = onSelect;
        textPaint.setTextSize(dp(13));
        thumb.setShadowLayer(dp(3), 0, dp(1f), 0x1F000000);
        if (android.os.Build.VERSION.SDK_INT < 28) setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    public int getSelected() {
        return selected;
    }

    private static boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float h = getHeight(), w = getWidth();
        track.setColor(dark() ? 0x3D767680 : 0x1F767680);
        r.set(0, 0, w, h);
        canvas.drawRoundRect(r, h / 2f, h / 2f, track);
        final float inset = dp(2);
        final float seg = (w - inset * 2) / items.length;
        thumb.setColor(dark() ? 0xFF636366 : 0xFFFFFFFF);
        r.set(inset + seg * pos, inset, inset + seg * (pos + 1), h - inset);
        canvas.drawRoundRect(r, (h - inset * 2) / 2f, (h - inset * 2) / 2f, thumb);
        for (int i = 0; i < items.length; i++) {
            textPaint.setTypeface(i == selected ? IosFonts.semibold() : IosFonts.medium());
            textPaint.setColor(dark() ? 0xFFFFFFFF : 0xFF000000);
            final CharSequence lbl = android.text.TextUtils.ellipsize(items[i], textPaint, Math.max(0, seg - dp(8)), android.text.TextUtils.TruncateAt.END);
            final float tw = textPaint.measureText(lbl, 0, lbl.length());
            canvas.drawText(lbl, 0, lbl.length(), inset + seg * i + (seg - tw) / 2f, h / 2f - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint);
        }
    }

    private boolean touchCancelled;

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) return false;
        final int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) {
            touchCancelled = false;
            return true;
        }
        final boolean inBounds = e.getY() >= -dp(16) && e.getY() <= getHeight() + dp(16) && e.getX() >= -dp(16) && e.getX() <= getWidth() + dp(16);
        if (act == MotionEvent.ACTION_MOVE && !inBounds) {
            touchCancelled = true;
        } else if (act == MotionEvent.ACTION_CANCEL) {
            touchCancelled = true;
        } else if (act == MotionEvent.ACTION_UP && !touchCancelled && inBounds && getWidth() > 0) {
            final int i = Math.max(0, Math.min(items.length - 1, (int) (Math.max(0f, Math.min(getWidth() - 1f, e.getX())) / (getWidth() / (float) items.length))));
            if (i != selected) {
                final float from = pos;
                selected = i;
                if (animator != null) animator.cancel();
                animator = ValueAnimator.ofFloat(from, i);
                animator.setDuration(260);
                animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
                animator.addUpdateListener(a -> {
                    pos = (float) a.getAnimatedValue();
                    invalidate();
                });
                animator.start();
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                onSelect.run(i);
            }
        }
        return true;
    }
}
