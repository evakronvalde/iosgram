package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.MediaController;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Switch;
import org.telegram.ui.ios.IosFonts;

import java.util.Locale;

/**
 * #73 N17: music speed as a scale — 0.50…2.00× with a tick every 0.05 (long ticks every 0.25, labels on the halves),
 * the value snaps to the ticks with a light tap, plus «Менять высоту тона» (the pitch follows the speed, as a record).
 * Lives inside the ⋯ menu of «Сейчас играет».
 */
@SuppressLint("ViewConstructor")
public class IosgramSpeedScale extends LinearLayout {

    public static final float MIN = 0.5f, MAX = 2.0f, STEP = 0.05f;

    private final TextView valueView;
    private final Scale scale;
    private final Switch pitchSwitch;
    private final int textColor, secondaryColor, accent;

    public IosgramSpeedScale(Context context, int textColor, int secondaryColor, int accent) {
        super(context);
        this.textColor = textColor;
        this.secondaryColor = secondaryColor;
        this.accent = accent;
        setOrientation(VERTICAL);
        setPadding(dp(16), dp(12), dp(16), dp(6));

        final FrameLayout head = new FrameLayout(context);
        final TextView title = new TextView(context);
        title.setText(t("Скорость", "Speed"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        title.setTypeface(IosFonts.semibold());
        title.setTextColor(textColor);
        head.addView(title, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL));
        valueView = new TextView(context);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        valueView.setTypeface(IosFonts.semibold());
        valueView.setTextColor(accent);
        valueView.setOnClickListener(v -> set(1f, true)); // tap the value — back to 1×
        head.addView(valueView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL));
        addView(head, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 24));

        scale = new Scale(context);
        addView(scale, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 58, 0, 4, 0, 0));

        final FrameLayout pitchRow = new FrameLayout(context);
        final TextView pitchText = new TextView(context);
        pitchText.setText(t("Менять высоту тона", "Change Pitch"));
        pitchText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        pitchText.setTypeface(IosFonts.regular());
        pitchText.setTextColor(textColor);
        pitchRow.addView(pitchText, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 0, 0, 60, 0));
        pitchSwitch = new Switch(context);
        pitchSwitch.setColors(org.telegram.ui.ActionBar.Theme.key_switchTrack, org.telegram.ui.ActionBar.Theme.key_switchTrackChecked,
            org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhite, org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhite);
        pitchSwitch.setChecked(MediaController.iosgramSpeedChangesPitch(), false);
        pitchRow.addView(pitchSwitch, LayoutHelper.createFrame(37, 20, Gravity.RIGHT | Gravity.CENTER_VERTICAL));
        pitchRow.setOnClickListener(v -> {
            final boolean value = !MediaController.iosgramSpeedChangesPitch();
            MediaController.getInstance().iosgramSetSpeedChangesPitch(value);
            pitchSwitch.setChecked(value, true);
        });
        addView(pitchRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44, 0, 2, 0, 0));

        final TextView hint = new TextView(context);
        hint.setText(t("Выключено — голос звучит как обычно на любой скорости. Включено — быстрее значит выше, как у пластинки.",
            "Off — voices sound normal at any speed. On — faster means higher, like a record."));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        hint.setTextColor(secondaryColor);
        addView(hint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

        set(MediaController.getInstance().getPlaybackSpeed(true), false);
    }

    private float value = 1f;

    private static float snap(float v) {
        v = Math.max(MIN, Math.min(MAX, v));
        return Math.round(v / STEP) * STEP;
    }

    public static String format(float v) {
        String s = String.format(Locale.US, "%.2f", v);
        while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) s = s.substring(0, s.length() - 1);
        return s.replace('.', IosgramConfig.isRussian() ? ',' : '.') + "×";
    }

    private void set(float v, boolean apply) {
        final float s = snap(v);
        final boolean changed = Math.abs(s - value) > 0.001f;
        value = s;
        valueView.setText(format(s));
        scale.invalidate();
        if (apply && changed) {
            MediaController.getInstance().setPlaybackSpeed(true, s);
        }
    }

    private class Scale extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private boolean dragging;

        Scale(Context context) {
            super(context);
            label.setTextSize(dp(11));
            label.setTypeface(IosFonts.medium());
            label.setTextAlign(Paint.Align.CENTER);
        }

        private float left() {
            return dp(18);
        }

        private float right() {
            return getWidth() - dp(18);
        }

        private float xOf(float v) {
            return left() + (v - MIN) / (MAX - MIN) * (right() - left());
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float base = dp(30);
            final int steps = Math.round((MAX - MIN) / STEP);
            for (int i = 0; i <= steps; i++) {
                final float v = MIN + i * STEP;
                final float x = xOf(v);
                final boolean major = i % 5 == 0; // every 0.25
                final boolean active = v <= value + 0.001f;
                paint.setColor(active ? accent : secondaryColor);
                paint.setAlpha(active ? 255 : major ? 200 : 110);
                final float h = major ? dp(14) : dp(8);
                rect.set(x - dp(0.75f), base - h, x + dp(0.75f), base);
                canvas.drawRoundRect(rect, dp(0.75f), dp(0.75f), paint);
                if (i % 10 == 0) { // 0.5, 1, 1.5, 2
                    label.setColor(Math.abs(v - value) < 0.001f ? accent : secondaryColor);
                    canvas.drawText(format(v), x, base + dp(16), label);
                }
            }
            // the needle
            final float x = xOf(value);
            paint.setColor(accent);
            paint.setAlpha(255);
            rect.set(x - dp(1.5f), base - dp(24), x + dp(1.5f), base + dp(2));
            canvas.drawRoundRect(rect, dp(1.5f), dp(1.5f), paint);
            canvas.drawCircle(x, base - dp(24), dp(4), paint);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    // fall through
                case MotionEvent.ACTION_MOVE: {
                    if (!dragging) break;
                    final float v = MIN + (e.getX() - left()) / Math.max(1f, right() - left()) * (MAX - MIN);
                    final float before = value;
                    set(v, false);
                    if (Math.abs(before - value) > 0.001f) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragging) {
                        dragging = false;
                        MediaController.getInstance().setPlaybackSpeed(true, value);
                    }
                    return true;
            }
            return super.onTouchEvent(e);
        }
    }
}
