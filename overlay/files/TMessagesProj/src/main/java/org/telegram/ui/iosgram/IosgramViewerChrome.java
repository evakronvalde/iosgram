package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/**
 * F9: iOS 26 chrome pieces shared by the Quick Look viewer and the browser — glass circle buttons with SF-like glyphs,
 * a glass title capsule and a glass toolbar capsule. The «glass» over a WebView is a translucent fill with the iOS rim
 * and soft shadow (a live backdrop blur of a WebView is not available).
 */
public final class IosgramViewerChrome {

    private IosgramViewerChrome() {
    }

    public static boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    public static int label() {
        return dark() ? 0xFFFFFFFF : 0xFF000000;
    }

    public static int secondary() {
        return dark() ? 0x99EBEBF5 : 0x993C3C43;
    }

    public static int glassFill() {
        return dark() ? 0xD8262628 : 0xE6FAFAFA;
    }

    public static int background() {
        return dark() ? 0xFF000000 : 0xFFFFFFFF;
    }

    /** Draws the glass capsule / circle: shadow, fill and the 0.8 pt rim. */
    static void drawGlass(Canvas canvas, RectF r, float radius, Paint fill, Paint rim) {
        fill.setColor(glassFill());
        fill.setShadowLayer(dp(3.5f), 0, dp(1.2f), dark() ? 0x55000000 : 0x26000000);
        canvas.drawRoundRect(r, radius, radius, fill);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1, dp(0.8f)));
        rim.setColor(dark() ? 0x1FFFFFFF : 0x99FFFFFF);
        canvas.drawRoundRect(r, radius, radius, rim);
    }

    public static final int CLOSE = 0, MORE = 1, BACK = 2, FORWARD = 3, SHARE = 4, RELOAD = 5, COMPASS = 6, UP = 7, DOWN = 8, SEARCH = 9, STOP = 10, CHECK = 11;

    /** 44 pt glass circle with a glyph. */
    public static class GlassButton extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Path path = new Path();
        private int type;
        private boolean glass = true;

        public GlassButton(Context context, int type) {
            super(context);
            this.type = type;
            if (android.os.Build.VERSION.SDK_INT < 28) setLayerType(LAYER_TYPE_SOFTWARE, null);
            glyph.setStyle(Paint.Style.STROKE);
            glyph.setStrokeCap(Paint.Cap.ROUND);
            glyph.setStrokeJoin(Paint.Join.ROUND);
            // #68 H3.2: a software layer turns the ripple into a square — the press is drawn by hand, round
            pressPaint.setColor(dark() ? 0x29FFFFFF : 0x1A000000);
        }

        private final Paint pressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float press;
        private android.animation.ValueAnimator pressAnimator;

        @Override
        public void setPressed(boolean pressed) {
            final boolean was = isPressed();
            super.setPressed(pressed);
            if (was == pressed) return;
            if (pressAnimator != null) pressAnimator.cancel();
            pressAnimator = android.animation.ValueAnimator.ofFloat(press, pressed ? 1f : 0f);
            pressAnimator.setDuration(pressed ? 90 : 260);
            pressAnimator.addUpdateListener(an -> {
                press = (float) an.getAnimatedValue();
                invalidate();
            });
            pressAnimator.start();
        }

        public void setType(int type) {
            if (this.type != type) {
                this.type = type;
                invalidate();
            }
        }

        /** Without its own circle (inside a toolbar capsule). */
        public GlassButton plain() {
            glass = false;
            return this;
        }

        @Override
        public void setEnabled(boolean enabled) {
            super.setEnabled(enabled);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), h = getHeight();
            final float cx = w / 2f, cy = h / 2f;
            if (glass) {
                final float rad = Math.min(w, h) / 2f - dp(4);
                r.set(cx - rad, cy - rad, cx + rad, cy + rad);
                drawGlass(canvas, r, rad, fill, rim);
            }
            if (press > 0) {
                final int base = pressPaint.getColor();
                pressPaint.setAlpha((int) (Color.alpha(base) * press));
                final float pr = Math.min(w, h) / 2f - dp(glass ? 4 : 1);
                canvas.drawCircle(cx, cy, pr, pressPaint);
                pressPaint.setColor(base);
            }
            glyph.setColor(isEnabled() ? label() : (dark() ? 0x4DFFFFFF : 0x4D000000));
            glyph.setStrokeWidth(dp(2f));
            glyph.setStyle(Paint.Style.STROKE);
            final float a = dp(6.5f);
            path.reset();
            switch (type) {
                case CLOSE:
                    canvas.drawLine(cx - a, cy - a, cx + a, cy + a, glyph);
                    canvas.drawLine(cx + a, cy - a, cx - a, cy + a, glyph);
                    break;
                case STOP: {
                    // #74 O8: «stop loading» was the same ✕ as «close» — now a loading ring with a stop square inside
                    // (the shape iOS uses for stopping a running task), so the two buttons can't be confused
                    glyph.setStrokeWidth(dp(1.6f));
                    final float ring = dp(9);
                    canvas.drawCircle(cx, cy, ring, glyph);
                    glyph.setStyle(Paint.Style.FILL);
                    final float sq = dp(3.4f);
                    r.set(cx - sq, cy - sq, cx + sq, cy + sq);
                    canvas.drawRoundRect(r, dp(1.2f), dp(1.2f), glyph);
                    glyph.setStyle(Paint.Style.STROKE);
                    break;
                }
                case MORE:
                    glyph.setStyle(Paint.Style.FILL);
                    for (int i = -1; i <= 1; i++) canvas.drawCircle(cx + i * dp(6.5f), cy, dp(2.1f), glyph);
                    break;
                case BACK:
                    path.moveTo(cx + dp(3), cy - dp(8));
                    path.lineTo(cx - dp(5), cy);
                    path.lineTo(cx + dp(3), cy + dp(8));
                    glyph.setStrokeWidth(dp(2.4f));
                    canvas.drawPath(path, glyph);
                    break;
                case FORWARD:
                    path.moveTo(cx - dp(3), cy - dp(8));
                    path.lineTo(cx + dp(5), cy);
                    path.lineTo(cx - dp(3), cy + dp(8));
                    glyph.setStrokeWidth(dp(2.4f));
                    canvas.drawPath(path, glyph);
                    break;
                case UP:
                    path.moveTo(cx - dp(7), cy + dp(3.5f));
                    path.lineTo(cx, cy - dp(3.5f));
                    path.lineTo(cx + dp(7), cy + dp(3.5f));
                    glyph.setStrokeWidth(dp(2.3f));
                    canvas.drawPath(path, glyph);
                    break;
                case DOWN:
                    path.moveTo(cx - dp(7), cy - dp(3.5f));
                    path.lineTo(cx, cy + dp(3.5f));
                    path.lineTo(cx + dp(7), cy - dp(3.5f));
                    glyph.setStrokeWidth(dp(2.3f));
                    canvas.drawPath(path, glyph);
                    break;
                case SHARE: {
                    // square.and.arrow.up
                    final float bw = dp(7.5f), top = cy - dp(2), bottom = cy + dp(9);
                    path.moveTo(cx - dp(3.5f), top);
                    path.lineTo(cx - bw, top);
                    path.lineTo(cx - bw, bottom);
                    path.lineTo(cx + bw, bottom);
                    path.lineTo(cx + bw, top);
                    path.lineTo(cx + dp(3.5f), top);
                    glyph.setStrokeWidth(dp(1.8f));
                    canvas.drawPath(path, glyph);
                    canvas.drawLine(cx, cy - dp(10), cx, cy + dp(3), glyph);
                    path.reset();
                    path.moveTo(cx - dp(4), cy - dp(6));
                    path.lineTo(cx, cy - dp(10));
                    path.lineTo(cx + dp(4), cy - dp(6));
                    canvas.drawPath(path, glyph);
                    break;
                }
                case RELOAD: {
                    // SF arrow.clockwise: an open ring (gap at the top right), the arrowhead at 12 o'clock pointing right
                    final float rr = dp(8f);
                    r.set(cx - rr, cy - rr, cx + rr, cy + rr);
                    glyph.setStrokeWidth(dp(2f));
                    canvas.drawArc(r, -40, 310, false, glyph);
                    final float ex = cx, ey = cy - rr;
                    path.moveTo(ex - dp(3.2f), ey - dp(3.6f));
                    path.lineTo(ex + dp(0.8f), ey);
                    path.lineTo(ex - dp(3.2f), ey + dp(3.6f));
                    canvas.drawPath(path, glyph);
                    break;
                }
                case COMPASS: {
                    final float rr = dp(9);
                    glyph.setStrokeWidth(dp(1.8f));
                    canvas.drawCircle(cx, cy, rr, glyph);
                    glyph.setStyle(Paint.Style.FILL);
                    path.moveTo(cx + dp(4.5f), cy - dp(4.5f));
                    path.lineTo(cx + dp(1.5f), cy + dp(1.5f));
                    path.lineTo(cx - dp(4.5f), cy + dp(4.5f));
                    path.lineTo(cx - dp(1.5f), cy - dp(1.5f));
                    path.close();
                    canvas.drawPath(path, glyph);
                    break;
                }
                case SEARCH: {
                    final float rr = dp(6.5f);
                    glyph.setStrokeWidth(dp(2.2f));
                    canvas.drawCircle(cx - dp(1.5f), cy - dp(1.5f), rr, glyph);
                    canvas.drawLine(cx + dp(3.5f), cy + dp(3.5f), cx + dp(8.5f), cy + dp(8.5f), glyph);
                    break;
                }
                case CHECK:
                    path.moveTo(cx - dp(7), cy);
                    path.lineTo(cx - dp(2), cy + dp(5));
                    path.lineTo(cx + dp(7.5f), cy - dp(5.5f));
                    glyph.setStrokeWidth(dp(2.4f));
                    canvas.drawPath(path, glyph);
                    break;
            }
        }
    }

    /** Glass capsule behind any child layout (title pill, toolbar). */
    public static class GlassCapsule extends LinearLayout {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private float progress = -1f;
        private final Paint progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        // #68 H5: the press follows the capsule (was nothing / a rectangle from a child)
        private final Paint pressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float press;
        private android.animation.ValueAnimator pressAnimator;

        public GlassCapsule(Context context) {
            super(context);
            setWillNotDraw(false);
            if (android.os.Build.VERSION.SDK_INT < 28) setLayerType(LAYER_TYPE_SOFTWARE, null);
            final int pad = dp(4);
            setPadding(pad, pad, pad, pad);
        }

        @Override
        public void setPressed(boolean pressed) {
            final boolean was = isPressed();
            super.setPressed(pressed);
            if (was == pressed || !isClickable()) {
                return;
            }
            if (pressAnimator != null) pressAnimator.cancel();
            pressAnimator = android.animation.ValueAnimator.ofFloat(press, pressed ? 1f : 0f);
            pressAnimator.setDuration(pressed ? 90 : 260);
            pressAnimator.addUpdateListener(a -> {
                press = (float) a.getAnimatedValue();
                invalidate();
            });
            pressAnimator.start();
        }

        /** Loading progress drawn as a thin accent line along the bottom of the capsule; < 0 hides it. */
        public void setProgress(float progress) {
            this.progress = progress;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float inset = dp(4);
            r.set(inset, inset, getWidth() - inset, getHeight() - inset);
            final float rad = r.height() / 2f;
            drawGlass(canvas, r, rad, fill, rim);
            if (press > 0f) {
                pressPaint.setColor(Theme.multAlpha(label(), 0.12f * press));
                canvas.drawRoundRect(r, rad, rad, pressPaint);
            }
            if (progress >= 0f && progress < 1f) {
                canvas.save();
                clip.reset();
                clip.addRoundRect(r, rad, rad, Path.Direction.CW);
                canvas.clipPath(clip);
                progressPaint.setColor(IosColors.accent());
                canvas.drawRect(r.left, r.bottom - dp(2.5f), r.left + r.width() * Math.max(0.05f, progress), r.bottom, progressPaint);
                canvas.restore();
            }
        }
    }

    public static TextView text(Context context, float size, android.graphics.Typeface tf, int color) {
        final TextView tv = new TextView(context);
        tv.setTypeface(tf);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        tv.setTextColor(color);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    public static TextView title(Context context) {
        return text(context, 15, IosFonts.semibold(), label());
    }

    public static TextView subtitle(Context context) {
        return text(context, 12, IosFonts.regular(), secondary());
    }
}
