package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/**
 * #74 O10: the check row of an iOS alert (TextAlertController + CheckComponent, e.g. «Allow Bot to message me» in the
 * Mini App launch confirmation): a 22 pt round check — accent filled with a white tick when on, a grey ring when off —
 * and a 15 pt label, the pair centred under the alert text. The whole row toggles.
 */
public class IosgramAlertCheck extends LinearLayout {

    public interface OnToggle {
        void onToggle(boolean checked);
    }

    private final CheckView check;
    private final TextView label;
    private boolean checked;

    public IosgramAlertCheck(Context context, CharSequence text, boolean checked, Theme.ResourcesProvider resourcesProvider, OnToggle onToggle) {
        super(context);
        this.checked = checked;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER);
        setPadding(dp(6), dp(6), dp(6), dp(6));
        check = new CheckView(context);
        check.progress = checked ? 1f : 0f;
        addView(check, LayoutHelper.createLinear(22, 22, Gravity.CENTER_VERTICAL | Gravity.TOP, 0, 0, 10, 0));
        label = new TextView(context);
        label.setText(text);
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        label.setTypeface(IosFonts.regular());
        label.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
        label.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        addView(label, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));
        setOnClickListener(v -> {
            setChecked(!this.checked, true);
            if (onToggle != null) onToggle.onToggle(this.checked);
        });
    }

    public void setChecked(boolean value, boolean animated) {
        checked = value;
        check.animateTo(value ? 1f : 0f, animated);
    }

    public boolean isChecked() {
        return checked;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // centre the pair: the label only takes the width it needs
        final LayoutParams lp = (LayoutParams) label.getLayoutParams();
        lp.weight = 0;
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        final int avail = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight() - dp(22 + 10);
        if (label.getMeasuredWidth() > avail && avail > 0) {
            lp.weight = 1f;
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    private static final class CheckView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        float progress;
        private float from, to;
        private long start;

        CheckView(Context context) {
            super(context);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(dp(1.5f));
            tick.setStyle(Paint.Style.STROKE);
            tick.setStrokeWidth(dp(2f));
            tick.setStrokeCap(Paint.Cap.ROUND);
            tick.setStrokeJoin(Paint.Join.ROUND);
            tick.setColor(0xFFFFFFFF);
        }

        void animateTo(float value, boolean animated) {
            if (!animated) {
                progress = to = value;
                start = 0;
            } else {
                from = progress;
                to = value;
                start = System.currentTimeMillis();
            }
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (start != 0) {
                final float t = Math.min(1f, (System.currentTimeMillis() - start) / 180f);
                progress = from + (to - from) * CubicBezierInterpolator.EASE_OUT.getInterpolation(t);
                if (t < 1f) invalidate();
                else start = 0;
            }
            final float cx = getWidth() / 2f, cy = getHeight() / 2f;
            final float r = Math.min(getWidth(), getHeight()) / 2f - dp(1);
            final boolean dark = Theme.isCurrentThemeDark();
            ring.setColor(dark ? 0x66EBEBF5 : 0x4D3C3C43);
            ring.setAlpha((int) (ring.getAlpha() * (1f - progress)));
            canvas.drawCircle(cx, cy, r - ring.getStrokeWidth() / 2f, ring);
            if (progress > 0f) {
                fill.setColor(IosColors.accent());
                canvas.drawCircle(cx, cy, r * (0.6f + 0.4f * progress), fill);
                tick.setAlpha((int) (0xFF * progress));
                path.reset();
                path.moveTo(cx - dp(4.5f), cy + dp(0.2f));
                path.lineTo(cx - dp(1.3f), cy + dp(3.3f));
                path.lineTo(cx + dp(4.8f), cy - dp(3.2f));
                canvas.drawPath(path, tick);
            }
        }
    }
}
