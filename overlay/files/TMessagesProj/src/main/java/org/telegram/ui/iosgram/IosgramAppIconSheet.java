package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/**
 * #72 M1: «Свои цвета» for the app icon — palette for the glyph and for the background, live preview.
 * #75 P2: nothing is applied while picking colours (switching the launcher alias may restart the app) — only «Готово»
 * applies, after an alert that warns about the restart. Closing the sheet otherwise discards the choice.
 */
public class IosgramAppIconSheet extends IosgramSheet {

    private int glyph, bg;
    private boolean editingGlyph = true;
    private final Preview preview;
    private final Grid grid;
    private final TextView caption;
    private final Utilities.Callback<Boolean> onApplied;

    public IosgramAppIconSheet(Context context, Utilities.Callback<Boolean> onApplied) {
        super(context, t("Свои цвета", "Custom Colors"));
        this.onApplied = onApplied;
        final boolean custom = IosgramAppIcon.mode() == IosgramAppIcon.MODE_CUSTOM;
        bg = IosgramAppIcon.indexOf(custom ? IosgramAppIcon.currentBg() : IosgramAppIcon.customBg());
        glyph = IosgramAppIcon.indexOf(custom ? IosgramAppIcon.currentGlyph() : IosgramAppIcon.customGlyph());
        if (bg == glyph) glyph = IosgramAppIcon.indexOf(bg == IosgramAppIcon.indexOf("white") ? "black" : "white");
        pending = !custom; // choosing the «Свои цвета» tile selects the custom icon even without touching a colour

        preview = new Preview(context);
        content.addView(preview, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 168, 0, 4, 0, 8));

        final IosgramSegmented seg = new IosgramSegmented(context, new String[]{t("Значок", "Glyph"), t("Фон", "Background")}, 0, i -> {
            editingGlyph = i == 0;
            IosgramAppIconSheet.this.grid.invalidate();
            updateCaption();
        });
        content.addView(seg, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 32, 16, 0, 16, 14));

        final FrameLayout card = new FrameLayout(context);
        final GradientDrawable cbg = new GradientDrawable();
        cbg.setCornerRadius(dp(26));
        cbg.setColor(cardColor());
        card.setBackground(cbg);
        grid = new Grid(context);
        card.addView(grid, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 10, 12, 10, 12));
        content.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));

        caption = new TextView(context);
        caption.setTypeface(IosFonts.regular());
        caption.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        caption.setTextColor(secondaryText());
        caption.setPadding(dp(32), dp(8), dp(32), 0);
        content.addView(caption, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        updateCaption();

        final ButtonWithCounterView button = new ButtonWithCounterView(context, null);
        button.setText(t("Готово", "Done"), false);
        button.setRoundRadius(25); // iOS capsule
        button.setOnClickListener(v -> apply());
        content.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50, 16, 18, 16, 14));
    }

    private void updateCaption() {
        caption.setText(t("Значок — ", "Glyph — ") + IosgramAppIcon.colorName(glyph).toLowerCase() + t(", фон — ", ", background — ")
            + IosgramAppIcon.colorName(bg).toLowerCase() + t(". Иконка меняется на рабочем столе и в списке приложений.", ". The icon changes on the home screen and in the app list."));
    }

    private boolean pending;

    private void markPending() {
        pending = true;
    }

    private void apply() {
        final boolean custom = IosgramAppIcon.mode() == IosgramAppIcon.MODE_CUSTOM;
        if (!pending || custom && IosgramAppIcon.key(bg).equals(IosgramAppIcon.currentBg()) && IosgramAppIcon.key(glyph).equals(IosgramAppIcon.currentGlyph())) {
            dismiss(); // nothing changed
            return;
        }
        confirmRestart(getContext(), () -> {
            pending = false;
            final boolean ok = IosgramAppIcon.apply(IosgramAppIcon.key(bg), IosgramAppIcon.key(glyph));
            dismiss();
            if (onApplied != null) onApplied.run(ok);
        });
    }

    /** #75 P2: iOS alert before the launcher alias switch — some launchers close the app when its icon changes. */
    public static void confirmRestart(Context context, Runnable onConfirm) {
        final org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(context);
        b.setTitle(t("Сменить иконку?", "Change the Icon?"));
        b.setMessage(t("Чтобы применить новую иконку, приложение перезапустится.", "The app will restart to apply the new icon."));
        b.setPositiveButton(t("Сменить", "Change"), (d, w) -> onConfirm.run());
        b.setNegativeButton(t("Отмена", "Cancel"), null);
        b.show();
    }

    /** Large icon as on the home screen, with the app name under it. */
    private class Preview extends View {
        private final RectF r = new RectF();
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);

        Preview(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float size = dp(120);
            final float left = (getWidth() - size) / 2f;
            r.set(left, dp(8), left + size, dp(8) + size);
            IosgramAppIcon.draw(canvas, r, IosgramAppIcon.color(bg), IosgramAppIcon.color(glyph));
            text.setTypeface(IosFonts.medium());
            text.setTextSize(dp(14));
            text.setColor(textColor());
            final String name = IosgramConfig.APP_NAME;
            canvas.drawText(name, (getWidth() - text.measureText(name)) / 2f, r.bottom + dp(26), text);
        }
    }

    /** 5 swatches per row; the colour already used by the other part is dimmed and crossed out. */
    private class Grid extends View {
        private static final int COLS = 5;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int pressed = -1;

        Grid(Context context) {
            super(context);
        }

        private int rows() {
            return (IosgramAppIcon.count() + COLS - 1) / COLS;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int w = MeasureSpec.getSize(widthMeasureSpec);
            setMeasuredDimension(w, rows() * dp(58));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float cw = getWidth() / (float) COLS, ch = dp(58);
            final int selected = editingGlyph ? glyph : bg;
            final int other = editingGlyph ? bg : glyph;
            for (int i = 0; i < IosgramAppIcon.count(); i++) {
                final float cx = cw * (i % COLS + 0.5f), cy = ch * (i / COLS + 0.5f);
                final int c = IosgramAppIcon.color(i);
                final float radius = dp(19) * (pressed == i ? 0.92f : 1f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(c);
                p.setAlpha(i == other ? 70 : 255);
                if (i == selected) {
                    // iOS colour well selection: the swatch shrinks inside a ring of its own colour
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(2.5f));
                    p.setColor(lightOrDark(c));
                    canvas.drawCircle(cx, cy, dp(22), p);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(c);
                    canvas.drawCircle(cx, cy, dp(16), p);
                } else {
                    canvas.drawCircle(cx, cy, radius, p);
                }
                // hairline for white on white / black on black
                final float lum = lum(c);
                if (lum > 0.9f && !dark() || lum < 0.08f && dark()) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1));
                    p.setColor(dark() ? 0x33FFFFFF : 0x22000000);
                    canvas.drawCircle(cx, cy, i == selected ? dp(16) : radius, p);
                }
                if (i == other) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(2));
                    p.setColor(secondaryText());
                    canvas.drawLine(cx - dp(11), cy + dp(11), cx + dp(11), cy - dp(11), p);
                }
            }
        }

        private int lightOrDark(int c) {
            // the ring keeps the colour; white/black rings switch to the accent so they stay visible
            final float lum = lum(c);
            if (dark() && lum < 0.12f || !dark() && lum > 0.88f) return IosColors.accent();
            return c;
        }

        private float lum(int c) {
            return (0.299f * ((c >> 16) & 0xFF) + 0.587f * ((c >> 8) & 0xFF) + 0.114f * (c & 0xFF)) / 255f;
        }

        private int hit(float x, float y) {
            final int col = (int) (x / (getWidth() / (float) COLS));
            final int row = (int) (y / dp(58));
            final int i = row * COLS + col;
            return col >= 0 && col < COLS && i >= 0 && i < IosgramAppIcon.count() ? i : -1;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    pressed = hit(e.getX(), e.getY());
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP: {
                    final int i = hit(e.getX(), e.getY());
                    pressed = -1;
                    if (i >= 0 && i != (editingGlyph ? bg : glyph)) {
                        if (editingGlyph) glyph = i;
                        else bg = i;
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        preview.invalidate();
                        markPending(); // #75 P2: applied only by «Готово»
                        updateCaption();
                    } else if (i >= 0) {
                        AndroidUtilitiesShake.shake(this);
                    }
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    pressed = -1;
                    invalidate();
                    return true;
            }
            return true;
        }
    }

    private static final class AndroidUtilitiesShake {
        static void shake(View v) {
            org.telegram.messenger.AndroidUtilities.shakeViewSpring(v, 3);
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
    }
}
