package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/**
 * #72 M1: «Иконка приложения» — three tiles like the iOS app icon picker: white on black (default), black on white,
 * own colours (opens {@link IosgramAppIconSheet}). The selected tile has an accent ring.
 */
public class IosgramAppIconCell extends View {

    private final BaseFragment fragment;
    private final RectF r = new RectF();
    private final RectF ringRect = new RectF();
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private SweepGradient cachedBadgeSweep;
    private float cachedSweepX = Float.NaN, cachedSweepY = Float.NaN;
    private static final int[] BADGE_COLORS = {0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF00C7BE, 0xFF007AFF, 0xFFAF52DE, 0xFFFF2D55, 0xFFFF3B30};
    private int pressed = -1;

    public IosgramAppIconCell(Context context, BaseFragment fragment) {
        super(context);
        this.fragment = fragment;
        ring.setStyle(Paint.Style.STROKE);
        text.setTextSize(dp(13));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(128));
    }

    private float slot() {
        return Math.min(dp(110), getWidth() / 3f);
    }

    private float startX() {
        return (getWidth() - slot() * 3) / 2f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int mode = IosgramAppIcon.mode();
        final float size = dp(62);
        for (int i = 0; i < 3; i++) {
            final float cx = startX() + slot() * (i + 0.5f);
            final float top = dp(16);
            final float scale = pressed == i ? 0.94f : 1f;
            final float s = size * scale;
            r.set(cx - s / 2f, top + (size - s) / 2f, cx + s / 2f, top + (size + s) / 2f);
            int bg, glyph;
            if (i == 0) {
                bg = 0xFF000000;
                glyph = 0xFFFFFFFF;
            } else if (i == 1) {
                bg = 0xFFFFFFFF;
                glyph = 0xFF000000;
            } else {
                final boolean custom = mode == IosgramAppIcon.MODE_CUSTOM;
                bg = IosgramAppIcon.color(custom ? IosgramAppIcon.currentBg() : IosgramAppIcon.customBg());
                glyph = IosgramAppIcon.color(custom ? IosgramAppIcon.currentGlyph() : IosgramAppIcon.customGlyph());
            }
            IosgramAppIcon.draw(canvas, r, bg, glyph);
            if (i == mode) {
                ring.setColor(IosColors.accent());
                ring.setStrokeWidth(dp(2.5f));
                final float pad = dp(4.5f);
                ringRect.set(r.left - pad, r.top - pad, r.right + pad, r.bottom + pad);
                final float rad = ringRect.width() * 0.2237f + dp(1);
                canvas.drawRoundRect(ringRect, rad, rad, ring);
            }
            if (i == 2) {
                // palette badge: a colour wheel in the corner
                final float bx = r.right + dp(1), by = r.bottom + dp(1), br = dp(10); // #76 Q6: drawn over the ring, outside the tile corner
                badge.setShader(null);
                badge.setStyle(Paint.Style.FILL);
                badge.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                canvas.drawCircle(bx, by, br + dp(2), badge);
                if (cachedBadgeSweep == null || cachedSweepX != bx || cachedSweepY != by) {
                    cachedSweepX = bx;
                    cachedSweepY = by;
                    cachedBadgeSweep = new SweepGradient(bx, by, BADGE_COLORS, null);
                }
                badge.setShader(cachedBadgeSweep);
                canvas.drawCircle(bx, by, br, badge);
                badge.setShader(null);
            }
            final String label = i == 0 ? t("Чёрная", "Black") : i == 1 ? t("Белая", "White") : t("Свои цвета", "Custom");
            text.setTypeface(i == mode ? IosFonts.semibold() : IosFonts.regular());
            text.setColor(i == mode ? IosColors.accent() : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            canvas.drawText(label, cx - text.measureText(label) / 2f, top + size + dp(26), text);
        }
    }

    private int hit(float x) {
        final int i = (int) ((x - startX()) / slot());
        return x >= startX() && i >= 0 && i < 3 ? i : -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                pressed = hit(e.getX());
                invalidate();
                return pressed >= 0;
            case MotionEvent.ACTION_UP: {
                final int i = hit(e.getX());
                pressed = -1;
                invalidate();
                if (i >= 0) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    select(i);
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                pressed = -1;
                invalidate();
                return true;
        }
        return true;
    }

    private void select(int i) {
        if (i == 2) {
            new IosgramAppIconSheet(getContext(), ok -> {
                invalidate();
                notifyChanged(ok);
            }).show();
            return;
        }
        if (i == IosgramAppIcon.mode()) return;
        // #75 P2: the icon switch may restart the app — warn first
        IosgramAppIconSheet.confirmRestart(getContext(), () -> {
            final boolean ok = i == 0 ? IosgramAppIcon.apply("black", "white") : IosgramAppIcon.apply("white", "black");
            invalidate();
            notifyChanged(ok);
        });
    }

    private void notifyChanged(boolean ok) {
        if (fragment == null) return;
        try {
            BulletinFactory.of(fragment).createSimpleBulletin(ok ? R.raw.done : R.raw.info, ok
                ? t("Иконка изменится через несколько секунд.", "The icon will change in a few seconds.")
                : t("Не удалось сменить иконку.", "Couldn't change the icon.")).show();
        } catch (Exception ignore) {
        }
    }
}
