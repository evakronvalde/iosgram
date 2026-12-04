package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

/**
 * #72: a compact iOS form sheet — grouped background (#1C1C1E / #F2F2F7), 38 pt corners, a centred title and the
 * grey round «✕» on the right (like UIColorPickerViewController). Content goes into {@link #content}.
 */
public class IosgramSheet extends BottomSheet {

    protected final LinearLayout content;
    protected final FrameLayout header;
    protected final TextView titleView;

    public IosgramSheet(Context context, CharSequence title) {
        super(context, true);
        fixNavigationBar(background());
        final Root root = new Root(context);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            root.setFitsSystemWindows(true);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                int bottom = 0;
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    bottom = Math.max(
                            insets.getInsets(android.view.WindowInsets.Type.ime()).bottom,
                            insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom);
                } else {
                    bottom = insets.getSystemWindowInsetBottom();
                }
                v.setPadding(0, 0, 0, Math.max(0, bottom));
                return insets;
            });
        }
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        header = new FrameLayout(context);
        titleView = new TextView(context);
        titleView.setTypeface(IosFonts.semibold());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        titleView.setTextColor(textColor());
        titleView.setGravity(Gravity.CENTER);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleView.setText(title);
        header.addView(titleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 68, 0, 68, 0));
        final CloseButton close = new CloseButton(context);
        close.setOnClickListener(v -> dismiss());
        header.addView(close, LayoutHelper.createFrame(30, 30, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 16, 0));
        content.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 56, 0, 6, 0, 0));
        root.addView(content, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        containerView = root;
    }

    protected static boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    protected static int background() {
        return dark() ? 0xFF1C1C1E : 0xFFF2F2F7;
    }

    protected static int cardColor() {
        return dark() ? 0xFF2C2C2E : 0xFFFFFFFF;
    }

    protected static int textColor() {
        return dark() ? 0xFFFFFFFF : 0xFF000000;
    }

    protected static int secondaryText() {
        return dark() ? 0x99EBEBF5 : 0x993C3C43;
    }

    /** Header for a group, iOS footnote caps style. */
    protected TextView sectionTitle(Context context, CharSequence text) {
        final TextView v = new TextView(context);
        v.setTypeface(IosFonts.regular());
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        v.setTextColor(secondaryText());
        v.setText(org.telegram.ui.iosgram.IosgramConfig.getLowercaseMode() == 2
            ? text.toString().toLowerCase() : text.toString().toUpperCase());
        v.setPadding(dp(16), 0, dp(16), dp(6));
        return v;
    }

    private class Root extends FrameLayout {
        private final Path clip = new Path();
        private final RectF rect = new RectF();
        private final Paint grabberPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Root(Context context) {
            super(context);
            setWillNotDraw(false);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            // 32c UIB-68: cap iOS sheet width in landscape / tablet to 540 dp centered
            final int fullW = MeasureSpec.getSize(widthMeasureSpec);
            if (fullW > dp(600)) {
                widthMeasureSpec = MeasureSpec.makeMeasureSpec(dp(540), MeasureSpec.EXACTLY);
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            rect.set(0, 0, getWidth(), getHeight() + dp(38));
            clip.rewind();
            clip.addRoundRect(rect, dp(38), dp(38), Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            canvas.drawColor(background());
            super.dispatchDraw(canvas);
            // 32c UIB-51: iOS sheet grabber handle (36 x 5 pt pill at y = 6 pt)
            grabberPaint.setColor(dark() ? 0x5CFFFFFF : 0x4D3C3C43);
            final float gw = dp(36), gh = dp(5), gx = (getWidth() - gw) / 2f, gy = dp(6);
            rect.set(gx, gy, gx + gw, gy + gh);
            canvas.drawRoundRect(rect, gh / 2f, gh / 2f, grabberPaint);
            canvas.restore();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return true;
        }
    }

    /** The grey circular «✕» of iOS sheets. */
    protected static class CloseButton extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        CloseButton(Context context) {
            super(context);
            p.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), h = getHeight();
            p.setStyle(Paint.Style.FILL);
            p.setColor(dark() ? 0x3D767680 : 0x1F767680);
            canvas.drawCircle(w / 2f, h / 2f, Math.min(w, h) / 2f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2.2f));
            p.setColor(dark() ? 0xFFA1A1A6 : 0xFF7E7E83);
            final float s = dp(5);
            canvas.drawLine(w / 2f - s, h / 2f - s, w / 2f + s, h / 2f + s, p);
            canvas.drawLine(w / 2f + s, h / 2f - s, w / 2f - s, h / 2f + s, p);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) setAlpha(0.6f);
            else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) setAlpha(1f);
            return super.onTouchEvent(event);
        }
    }
}
