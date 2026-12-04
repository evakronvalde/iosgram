package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.SweepGradient;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;

/**
 * #72 M11: the iOS accent row under the theme carousel — the iOS accent colours, the last own colour and the
 * multicolour circle that opens the colour field ({@link IosgramColorPicker}).
 */
public class IosgramAccentCell extends HorizontalScrollView {

    private final BaseFragment fragment;
    private final Row row;
    /** #73 N6: the same row for «Цвет сообщений» — solid colours and gradients for own bubbles, «A» = like the accent */
    private final boolean bubbles;

    public IosgramAccentCell(Context context, BaseFragment fragment) {
        this(context, fragment, false);
    }

    /** #76 Q13: the row for the colour of incoming bubbles (presets, «A» = the theme's own colour) */
    private final boolean incoming;

    public IosgramAccentCell(Context context, BaseFragment fragment, boolean bubbles) {
        this(context, fragment, bubbles, false);
    }

    public IosgramAccentCell(Context context, BaseFragment fragment, boolean bubbles, boolean incoming) {
        super(context);
        this.fragment = fragment;
        this.bubbles = bubbles && !incoming;
        this.incoming = incoming;
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        row = new Row(context);
        addView(row);
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (row != null) row.invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(84), MeasureSpec.EXACTLY));
    }

    /** bubbles mode: {c1, c2} pairs */
    private int[][] pairs() {
        final int custom = IosgramAccent.lastCustomBubble();
        final int custom2 = IosgramAccent.lastCustomBubble2();
        boolean preset = custom == 0;
        for (int[] b : IosgramAccent.BUBBLES) preset |= b[0] == custom && b[1] == custom2;
        final int[][] out = new int[IosgramAccent.BUBBLES.length + (preset ? 0 : 1)][];
        System.arraycopy(IosgramAccent.BUBBLES, 0, out, 0, IosgramAccent.BUBBLES.length);
        if (!preset) out[out.length - 1] = new int[]{custom, custom2};
        return out;
    }

    /** #77 R14: incoming {c1, c2} pairs (gradients too) */
    private int[][] inPairs() {
        final int custom = IosgramAccent.lastCustomIn();
        final int custom2 = IosgramAccent.lastCustomIn2();
        boolean preset = custom == 0;
        for (int[] b : IosgramAccent.IN_PAIRS) preset |= b[0] == custom && b[1] == custom2;
        final int[][] out = new int[IosgramAccent.IN_PAIRS.length + (preset ? 0 : 1)][];
        System.arraycopy(IosgramAccent.IN_PAIRS, 0, out, 0, IosgramAccent.IN_PAIRS.length);
        if (!preset) out[out.length - 1] = new int[]{custom, custom2};
        return out;
    }

    private int[] colors() {
        if (incoming) {
            final int[][] pr = inPairs();
            final int[] out = new int[pr.length];
            for (int i = 0; i < pr.length; i++) out[i] = pr[i][0];
            return out;
        }
        if (bubbles) {
            final int[][] pr = pairs();
            final int[] out = new int[pr.length];
            for (int i = 0; i < pr.length; i++) out[i] = pr[i][0];
            return out;
        }
        final int custom = IosgramAccent.lastCustom();
        boolean preset = custom == 0;
        for (int p : IosgramAccent.PRESETS) preset |= p == custom;
        final int[] out = new int[IosgramAccent.PRESETS.length + (preset ? 0 : 1)];
        System.arraycopy(IosgramAccent.PRESETS, 0, out, 0, IosgramAccent.PRESETS.length);
        if (!preset) out[out.length - 1] = custom;
        return out;
    }

    private class Row extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.text.TextPaint label = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        private int pressed = -1;

        Row(Context context) {
            super(context);
        }

        private float step() {
            return dp(46);
        }

        private int count() {
            return colors().length + 1;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int parent = IosgramAccentCell.this.getMeasuredWidth() > 0 ? IosgramAccentCell.this.getMeasuredWidth() : MeasureSpec.getSize(widthMeasureSpec);
            final int need = (int) (dp(16) * 2 + step() * count() - dp(10));
            setMeasuredDimension(Math.max(need, parent), dp(84));
        }

        private float startX() {
            final float need = step() * count() - dp(10);
            return Math.max(dp(16), (getWidth() - need) / 2f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final int[] colors = colors();
            final int[][] pr = bubbles ? pairs() : incoming ? inPairs() : null;
            final int inCur2 = incoming ? IosgramAccent.inBubble2() : 0;
            final int[] curB = bubbles ? IosgramAccent.currentBubbles() : null;
            final int inCur = incoming ? IosgramAccent.inBubble() : 0;
            final int current = incoming ? (inCur == 0 ? org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_chat_inBubble) : inCur) | 0xFF000000
                : bubbles ? curB[0] | 0xFF000000 : IosgramAccent.current() | 0xFF000000;
            final float cy = dp(84 - 31);
            {
                label.setTextSize(dp(13));
                label.setTypeface(org.telegram.ui.ios.IosFonts.regular());
                label.setColor(org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhiteGrayText));
                // #77 R14: every row is labelled; «A» is explained right in the label
                final String title = incoming ? t("ЦВЕТ ВХОДЯЩИХ (A — ЦВЕТ ТЕМЫ)", "INCOMING COLOR (A — THEME COLOR)")
                    : bubbles ? t("ЦВЕТ СООБЩЕНИЙ (A — КАК АКЦЕНТ)", "MESSAGE COLOR (A — SAME AS ACCENT)")
                    : t("АКЦЕНТНЫЙ ЦВЕТ", "ACCENT COLOR");
                canvas.drawText(title, dp(20) + IosgramAccentCell.this.getScrollX(), dp(22), label);
            }
            boolean matched = false;
            for (int i = 0; i <= colors.length; i++) {
                final float cx = startX() + step() * i + dp(18);
                final float scale = pressed == i ? 0.9f : 1f;
                if (i == colors.length) {
                    // colour field: multicolour ring with the current colour inside when it is not one of the circles
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(3.5f));
                    p.setShader(new SweepGradient(cx, cy, new int[]{0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF00C7BE, 0xFF007AFF, 0xFFAF52DE, 0xFFFF2D55, 0xFFFF3B30}, null));
                    canvas.drawCircle(cx, cy, dp(16) * scale, p);
                    p.setShader(null);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(matched ? 0x00000000 : current);
                    if (!matched) canvas.drawCircle(cx, cy, dp(10.5f) * scale, p);
                    else {
                        // «+»
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(dp(2));
                        p.setStrokeCap(Paint.Cap.ROUND);
                        p.setColor(org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhiteGrayText));
                        canvas.drawLine(cx - dp(6), cy, cx + dp(6), cy, p);
                        canvas.drawLine(cx, cy - dp(6), cx, cy + dp(6), p);
                        p.setStyle(Paint.Style.FILL);
                    }
                    continue;
                }
                final int c = colors[i];
                final boolean sel = incoming ? (c == 0 ? inCur == 0 : inCur != 0 && (c | 0xFF000000) == (inCur | 0xFF000000) && pr[i][1] == inCur2)
                    : bubbles
                    ? (pr[i][0] == 0 ? curB[0] == 0 : (pr[i][0] | 0xFF000000) == (curB[0] | 0xFF000000) && pr[i][1] == curB[1])
                    : (c | 0xFF000000) == current;
                matched |= sel;
                if (incoming) {
                    // a ring around light / dark circles that would vanish on the plate
                    final int fill = c == 0 ? org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_chat_inBubble) | 0xFF000000 : c;
                    final int ringColor = sel ? org.telegram.ui.ios.IosColors.accent() : 0;
                    if (sel) {
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(dp(2.5f));
                        p.setColor(ringColor);
                        canvas.drawCircle(cx, cy, dp(16.5f) * scale, p);
                    }
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(fill);
                    if (pr[i][1] != 0) {
                        p.setShader(new android.graphics.LinearGradient(cx - dp(12), cy - dp(12), cx + dp(12), cy + dp(12), pr[i][0], pr[i][1], android.graphics.Shader.TileMode.CLAMP));
                    }
                    final float rad = (sel ? dp(11.5f) : dp(17)) * scale;
                    canvas.drawCircle(cx, cy, rad, p);
                    p.setShader(null);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(Math.max(1, dp(0.66f)));
                    p.setColor(0x33808080);
                    canvas.drawCircle(cx, cy, rad, p);
                    p.setStyle(Paint.Style.FILL);
                    if (c == 0) {
                        label.setTextSize(dp(sel ? 11 : 14));
                        label.setTypeface(org.telegram.ui.ios.IosFonts.semibold());
                        label.setColor(org.telegram.messenger.AndroidUtilities.computePerceivedBrightness(fill) > 0.6f ? 0xFF000000 : 0xFFFFFFFF);
                        final String A = "A";
                        canvas.drawText(A, cx - label.measureText(A) / 2f, cy + dp(sel ? 4 : 5), label);
                    }
                    continue;
                }
                if (bubbles && c == 0) {
                    // «как акцент»: the accent with an «A»
                    final int ac = IosgramAccent.current() | 0xFF000000;
                    p.setColor(ac);
                    p.setStyle(Paint.Style.FILL);
                    if (sel) {
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(dp(2.5f));
                        canvas.drawCircle(cx, cy, dp(16.5f) * scale, p);
                        p.setStyle(Paint.Style.FILL);
                    }
                    canvas.drawCircle(cx, cy, (sel ? dp(11.5f) : dp(17)) * scale, p);
                    label.setTextSize(dp(sel ? 11 : 14));
                    label.setTypeface(org.telegram.ui.ios.IosFonts.semibold());
                    label.setColor(0xFFFFFFFF);
                    final String A = "A";
                    canvas.drawText(A, cx - label.measureText(A) / 2f, cy + dp(sel ? 4 : 5), label);
                    continue;
                }
                p.setColor(c);
                if (bubbles && pr[i][1] != 0) {
                    p.setShader(new android.graphics.LinearGradient(cx - dp(12), cy - dp(12), cx + dp(12), cy + dp(12), pr[i][0], pr[i][1], android.graphics.Shader.TileMode.CLAMP));
                }
                if (sel) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(2.5f));
                    canvas.drawCircle(cx, cy, dp(16.5f) * scale, p);
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx, cy, dp(11.5f) * scale, p);
                } else {
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx, cy, dp(17) * scale, p);
                }
                p.setShader(null);
            }
        }

        private int hit(float x) {
            final int i = (int) ((x - startX() + dp(5)) / step());
            return x >= startX() - dp(5) && i >= 0 && i < count() ? i : -1;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    pressed = hit(e.getX());
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP: {
                    final int i = hit(e.getX());
                    pressed = -1;
                    invalidate();
                    if (i >= 0) {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        click(i);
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

        private void click(int i) {
            if (incoming) {
                final int[][] pr = inPairs();
                if (i < pr.length) {
                    IosgramAccent.setInBubble(pr[i][0], pr[i][1], false);
                    IosgramAccentCell.this.invalidate();
                    return;
                }
                showIncomingPicker();
                return;
            }
            if (bubbles) {
                final int[][] pr = pairs();
                if (i < pr.length) {
                    IosgramAccent.applyBubbles(pr[i][0], pr[i][1], false, IosgramAccentCell.this);
                    return;
                }
                showBubblePicker();
                return;
            }
            final int[] colors = colors();
            if (i < colors.length) {
                if ((colors[i] | 0xFF000000) != (IosgramAccent.current() | 0xFF000000)) apply(colors[i]);
                return;
            }
            new IosgramColorPicker(getContext(), t("Цвет акцента", "Accent Color"), IosgramAccent.current(), IosgramAccentCell.this::apply).show();
        }
    }

    /** #77 R14: incoming colour — one colour or a two-colour gradient, as for own messages. */
    private void showIncomingPicker() {
        final int cur = IosgramAccent.inBubble();
        final int start = cur != 0 ? cur : 0xFF3A3A3C;
        final Runnable done = IosgramAccentCell.this::invalidate;
        final Runnable solid = () -> new IosgramColorPicker(getContext(), t("Цвет входящих", "Incoming Color"), start, c -> {
            IosgramAccent.setInBubble(c, 0, true);
            done.run();
        }).show();
        final Runnable gradient = () -> new IosgramColorPicker(getContext(), t("Градиент: первый цвет", "Gradient: First Color"), start,
            c1 -> new IosgramColorPicker(getContext(), t("Градиент: второй цвет", "Gradient: Second Color"),
                IosgramAccent.inBubble2() != 0 ? IosgramAccent.inBubble2() : start, c2 -> {
                    IosgramAccent.setInBubble(c1, c2, true);
                    done.run();
                }).show()).show();
        if (fragment == null) {
            solid.run();
            return;
        }
        final org.telegram.ui.Components.ItemOptions o = org.telegram.ui.Components.ItemOptions.makeOptions(fragment, this);
        o.add(R.drawable.msg_colors, t("Один цвет", "Solid Color"), solid);
        o.add(R.drawable.msg_colors, t("Градиент", "Gradient"), gradient);
        o.setGravity(android.view.Gravity.RIGHT);
        o.show();
    }

    /** #76 Q13: own bubble colour — one colour or a two-colour gradient. */
    private void showBubblePicker() {
        final int[] cur = IosgramAccent.currentBubbles();
        final int start = cur[0] != 0 ? cur[0] : IosgramAccent.current();
        final Runnable solid = () -> new IosgramColorPicker(getContext(), t("Цвет сообщений", "Message Color"), start,
            c -> IosgramAccent.applyBubbles(c, 0, true, IosgramAccentCell.this)).show();
        final Runnable gradient = () -> new IosgramColorPicker(getContext(), t("Градиент: первый цвет", "Gradient: First Color"), start,
            c1 -> new IosgramColorPicker(getContext(), t("Градиент: второй цвет", "Gradient: Second Color"), cur[1] != 0 ? cur[1] : start,
                c2 -> IosgramAccent.applyBubbles(c1, c2, true, IosgramAccentCell.this)).show()).show();
        if (fragment == null) {
            solid.run();
            return;
        }
        final org.telegram.ui.Components.ItemOptions o = org.telegram.ui.Components.ItemOptions.makeOptions(fragment, this);
        o.add(R.drawable.msg_colors, t("Один цвет", "Solid Color"), solid);
        o.add(R.drawable.msg_colors, t("Градиент", "Gradient"), gradient);
        o.setGravity(android.view.Gravity.RIGHT);
        o.show();
    }

    private void apply(int color) {
        if (!IosgramAccent.apply(color, this, fragment) && fragment != null) {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, t("У этой темы нет акцентного цвета.", "This theme has no accent colour.")).show();
        }
    }
}
