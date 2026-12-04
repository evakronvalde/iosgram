package org.telegram.ui.ios;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;

/**
 * iOS port (Stage 21): ItemListControllerSegmentedTitleView (Telegram-iOS 13.2) — заголовок-переключатель
 * в навбаре («Все | Пропущ.» в звонках). Стеклянная капсула высотой 44, внутри «линза» с отступом 3,
 * вкладки Medium 15 с боковыми полями 16 (HorizontalTabsComponent), смена — пружина 0.4 с.
 */
@SuppressLint("ViewConstructor")
public class IosSegmentedTitleView extends View implements Theme.Colorable {

    public interface OnSelect {
        void onSelect(int index);
    }

    private static final int HEIGHT = 44;
    private static final int LENS_INSET = 3;
    private static final int SIDE = 16;

    private final Theme.ResourcesProvider resourcesProvider;
    private String[] segments = new String[0];
    private float[] widths = new float[0];
    private float[] rawTextWidths = new float[0];

    @Override
    public void updateColors() {
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }
    private int index;
    private float animatedIndex;
    private ValueAnimator animator;
    private OnSelect listener;
    private Drawable glass;

    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public IosSegmentedTitleView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        textPaint.setTypeface(IosFonts.medium());
        textPaint.setTextSize(dp(15));
    }

    /** Стекло навбара (SimpleActionBar.createMenuGlass) — иначе однотонная подложка. */
    public void setGlass(Drawable glass) {
        this.glass = glass;
        setBackground(glass);
        invalidate();
    }

    public void setSegments(String[] segments, int selected) {
        this.segments = segments;
        this.widths = new float[segments.length];
        this.rawTextWidths = new float[segments.length];
        textPaint.setTextSize(dp(15));
        for (int i = 0; i < segments.length; i++) {
            rawTextWidths[i] = textPaint.measureText(segments[i]);
            widths[i] = rawTextWidths[i] + dp(SIDE) * 2;
        }
        index = selected;
        animatedIndex = selected;
        requestLayout();
        invalidate();
    }

    public void setOnSelect(OnSelect listener) {
        this.listener = listener;
    }

    public int getIndex() {
        return index;
    }

    public void setIndex(int newIndex, boolean animated) {
        if (newIndex == index) {
            return;
        }
        index = newIndex;
        if (animator != null) {
            animator.cancel();
        }
        if (!animated) {
            animatedIndex = newIndex;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(animatedIndex, newIndex);
        animator.addUpdateListener(a -> {
            animatedIndex = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.setDuration(400);
        animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        animator.start();
    }

    private float totalWidth() {
        float w = 0;
        for (float x : widths) {
            w += x;
        }
        return w + dp(LENS_INSET) * 2;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // 32c UIB-11: auto-fit long localized labels (e.g. id/be/uk in CallLogActivity) within constrained navbar width
        textPaint.setTextSize(dp(15));
        int side = dp(SIDE);
        for (int i = 0; i < segments.length; i++) {
            rawTextWidths[i] = textPaint.measureText(segments[i]);
            widths[i] = rawTextWidths[i] + side * 2;
        }
        final int mode = MeasureSpec.getMode(widthMeasureSpec);
        final int specW = MeasureSpec.getSize(widthMeasureSpec);
        if (mode != MeasureSpec.UNSPECIFIED && specW > 0 && totalWidth() > specW && segments.length > 0) {
            for (int fontDp = 14; fontDp >= 11 && totalWidth() > specW; fontDp--) {
                textPaint.setTextSize(dp(fontDp));
                side = dp(Math.max(8, SIDE - (15 - fontDp) * 2));
                for (int i = 0; i < segments.length; i++) {
                    rawTextWidths[i] = textPaint.measureText(segments[i]);
                    widths[i] = rawTextWidths[i] + side * 2;
                }
            }
            if (totalWidth() > specW) {
                final float scale = Math.max(0.5f, (specW - dp(LENS_INSET) * 2f) / Math.max(1f, totalWidth() - dp(LENS_INSET) * 2f));
                for (int i = 0; i < widths.length; i++) {
                    widths[i] *= scale;
                }
            }
        }
        setMeasuredDimension((int) Math.ceil(totalWidth()), dp(HEIGHT));
    }

    private float segmentLeft(int i) {
        float x = dp(LENS_INSET);
        for (int k = 0; k < i && k < widths.length; k++) {
            x += widths[k];
        }
        return x;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth(), h = getHeight();
        final boolean dark = Theme.isCurrentThemeDark();
        if (glass == null) {
            bgPaint.setColor(dark ? 0xCC1C1C1E : 0xE6FFFFFF);
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, h / 2f, h / 2f, bgPaint);
        }
        if (segments.length == 0) {
            return;
        }
        // линза: lerp между соседними сегментами
        final int a = (int) Math.floor(animatedIndex);
        final int b = Math.min(segments.length - 1, a + 1);
        final float t = animatedIndex - a;
        final float left = lerp(segmentLeft(a), segmentLeft(b), t);
        final float width = lerp(widths[a], widths[b], t);
        rect.set(left, dp(LENS_INSET), left + width, h - dp(LENS_INSET));
        lensPaint.setColor(dark ? 0x1FFFFFFF : 0x14000000);
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, lensPaint);

        final int textColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        final Paint.FontMetrics fm = textPaint.getFontMetrics();
        final float baseline = h / 2f - (fm.ascent + fm.descent) / 2f;
        for (int i = 0; i < segments.length; i++) {
            final float sel = Math.max(0f, 1f - Math.abs(animatedIndex - i));
            textPaint.setColor(ColorUtils.setAlphaComponent(textColor, (int) (255 * (0.6f + 0.4f * sel))));
            final float tw = i < rawTextWidths.length ? rawTextWidths[i] : textPaint.measureText(segments[i]);
            final float x = segmentLeft(i) + (widths[i] - tw) / 2f;
            canvas.drawText(segments[i], x, baseline, textPaint);
        }
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            return true;
        }
        if (event.getAction() == MotionEvent.ACTION_UP) {
            final float x = event.getX();
            for (int i = 0; i < segments.length; i++) {
                final float l = segmentLeft(i);
                if (x >= l && x < l + widths[i]) {
                    if (i != index) {
                        setIndex(i, true);
                        if (listener != null) {
                            listener.onSelect(i);
                        }
                    }
                    break;
                }
            }
            return true;
        }
        return super.onTouchEvent(event);
    }
}
