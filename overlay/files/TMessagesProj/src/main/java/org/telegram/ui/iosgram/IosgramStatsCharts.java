package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.View;

import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.ios.IosFonts;

import java.util.Map;

/** F3.5: small charts drawn like Swift Charts — rounded bars, accent colour, SF-like axis labels, grow-in animation. */
public final class IosgramStatsCharts {

    private IosgramStatsCharts() {
    }

    public static int labelColor() {
        return IosgramStatsSheet.isDark() ? 0x99EBEBF5 : 0x993C3C43;
    }

    public static int gridColor() {
        return IosgramStatsSheet.isDark() ? 0x2EFFFFFF : 0x1F3C3C43;
    }

    public static int trackColor() {
        return IosgramStatsSheet.isDark() ? 0x29767680 : 0x14767680;
    }

    /** Base class: a 0→1 grow-in animation that starts the first time the chart is laid out. */
    abstract static class AnimatedChart extends View {
        protected float progress;
        private boolean started;
        protected final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        protected final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        protected final RectF rect = new RectF();

        AnimatedChart(Context context) {
            super(context);
            labelPaint.setTypeface(IosFonts.regular());
            labelPaint.setTextSize(dp(11));
        }

        private final android.graphics.Rect visRect = new android.graphics.Rect();
        private final android.view.ViewTreeObserver.OnScrollChangedListener scrollListener = this::maybeStart;

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            // #84 X14: the chart animates when it is scrolled into view, not all at once on open
            if (!started) {
                getViewTreeObserver().addOnScrollChangedListener(scrollListener);
                post(this::maybeStart);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            getViewTreeObserver().removeOnScrollChangedListener(scrollListener);
            super.onDetachedFromWindow();
        }

        /** #84: charts that weren't scrolled into view yet are drawn complete (image export) */
        static void finishAll(View v) {
            if (v instanceof AnimatedChart) {
                final AnimatedChart c = (AnimatedChart) v;
                if (!c.started) {
                    c.started = true;
                    c.progress = 1f;
                    c.invalidate();
                }
            } else if (v instanceof android.view.ViewGroup) {
                final android.view.ViewGroup g = (android.view.ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) finishAll(g.getChildAt(i));
            }
        }

        private void maybeStart() {
            if (started || !isAttachedToWindow() || getHeight() == 0) return;
            if (!getGlobalVisibleRect(visRect) || visRect.height() < getHeight() * 0.35f) return;
            getViewTreeObserver().removeOnScrollChangedListener(scrollListener);
            {
                started = true;
                final ValueAnimator a = ValueAnimator.ofFloat(0, 1);
                a.setDuration(650);
                a.setStartDelay(80);
                a.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
                a.addUpdateListener(v -> {
                    progress = (float) v.getAnimatedValue();
                    invalidate();
                });
                a.start();
            }
        }
    }

    /** Vertical bar chart: 24 hours or 7 weekdays. The maximum is drawn in the accent colour, the rest at 45 %. */
    public static class BarChart extends AnimatedChart {
        private final int[] values;
        private final String[] labels;
        private final boolean[] showLabel;
        private final int color;

        public BarChart(Context context, int[] values, String[] labels, boolean[] showLabel, int color) {
            super(context);
            this.values = values;
            this.labels = labels;
            this.showLabel = showLabel;
            this.color = color;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(150), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int max = 1;
            int maxIndex = -1;
            for (int i = 0; i < values.length; i++) {
                if (values[i] > max || maxIndex < 0 && values[i] > 0) {
                    max = Math.max(max, values[i]);
                    maxIndex = i;
                }
            }
            for (int i = 0; i < values.length; i++) {
                if (values[i] == max) maxIndex = i;
            }
            final int step = niceStep(max);
            final int top3 = step * 3 >= max ? step * 3 : (int) Math.ceil(max / (float) step) * step;
            final float scaleMax = Math.max(top3, max);
            float maxLblW = 0;
            for (int v = 0; v <= scaleMax; v += step) {
                maxLblW = Math.max(maxLblW, labelPaint.measureText(formatShort(v)));
            }
            final float rightPad = Math.max(dp(32), maxLblW + dp(10));
            final float left = dp(2), right = getWidth() - rightPad, top = dp(8), bottom = getHeight() - dp(20);
            // grid: 3 dashed-looking hairlines + value labels at the right, like Swift Charts
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1, dp(0.5f)));
            paint.setColor(gridColor());
            labelPaint.setColor(labelColor());
            labelPaint.setTextAlign(Paint.Align.LEFT);
            for (int v = 0; v <= scaleMax; v += step) {
                final float y = bottom - (bottom - top) * (v / scaleMax);
                canvas.drawLine(left, y, right, y, paint);
                canvas.drawText(formatShort(v), right + dp(6), y + dp(4), labelPaint);
            }
            paint.setStyle(Paint.Style.FILL);
            final int n = values.length;
            final float slot = (right - left) / n;
            final float barW = Math.max(dp(3), slot * (n > 12 ? 0.64f : 0.58f));
            labelPaint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < n; i++) {
                final float cx = left + slot * (i + 0.5f);
                final float h = (bottom - top) * (values[i] / scaleMax) * progress;
                if (values[i] > 0) {
                    final float barTop = bottom - Math.max(h, dp(2.5f) * progress);
                    final float r = Math.min(barW / 2, dp(4.5f));
                    if (i == maxIndex) {
                        // Soft halo glow behind peak bar + vertical luminous gradient
                        rect.set(cx - barW * 0.72f, barTop - dp(2), cx + barW * 0.72f, bottom);
                        paint.setShader(null);
                        paint.setColor(IosColorsCompat.withAlpha(color, IosgramStatsSheet.isDark() ? 0.24f : 0.16f));
                        drawTopRounded(canvas, rect, r + dp(2), paint);
                        rect.set(cx - barW / 2, barTop, cx + barW / 2, bottom);
                        paint.setShader(new android.graphics.LinearGradient(0, barTop, 0, bottom, color, IosColorsCompat.withAlpha(color, 0.72f), android.graphics.Shader.TileMode.CLAMP));
                        drawTopRounded(canvas, rect, r, paint);
                        paint.setShader(null);
                        if (progress > 0.72f && barTop > top + dp(12)) {
                            labelPaint.setColor(color);
                            canvas.drawText(formatShort(values[i]), cx, barTop - dp(4), labelPaint);
                            labelPaint.setColor(labelColor());
                        }
                    } else {
                        rect.set(cx - barW / 2, barTop, cx + barW / 2, bottom);
                        paint.setShader(new android.graphics.LinearGradient(0, barTop, 0, bottom,
                            IosColorsCompat.withAlpha(color, 0.52f),
                            IosColorsCompat.withAlpha(color, 0.24f),
                            android.graphics.Shader.TileMode.CLAMP));
                        drawTopRounded(canvas, rect, r, paint);
                        paint.setShader(null);
                    }
                }
                if (showLabel == null || showLabel[i]) {
                    labelPaint.setColor(i == maxIndex ? color : labelColor());
                    canvas.drawText(labels[i], cx, getHeight() - dp(4), labelPaint);
                }
            }
        }
    }

    /** Swift Charts' bars have rounded top corners and square bottoms. */
    private static final Path TOP_ROUND_PATH = new Path();
    private static final float[] TOP_ROUND_RADII = new float[8];

    static void drawTopRounded(Canvas canvas, RectF r, float radius, Paint paint) {
        final float rad = Math.min(radius, r.height());
        TOP_ROUND_RADII[0] = TOP_ROUND_RADII[1] = TOP_ROUND_RADII[2] = TOP_ROUND_RADII[3] = rad;
        TOP_ROUND_PATH.rewind();
        TOP_ROUND_PATH.addRoundRect(r, TOP_ROUND_RADII, Path.Direction.CW);
        canvas.drawPath(TOP_ROUND_PATH, paint);
    }

    static int niceStep(int max) {
        final float raw = Math.max(1, max) / 3f;
        final double mag = Math.pow(10, Math.floor(Math.log10(raw)));
        final double norm = raw / mag;
        final double nice = norm <= 1 ? 1 : norm <= 2 ? 2 : norm <= 2.5 ? 2.5 : norm <= 5 ? 5 : 10;
        return Math.max(1, (int) Math.round(nice * mag));
    }

    static String formatShort(int v) {
        if (v >= 1_000_000) return trim(v / 1_000_000f) + (IosgramConfig.isRussian() ? " млн" : "M");
        if (v >= 1000) return trim(v / 1000f) + (IosgramConfig.isRussian() ? " тыс." : "K");
        return String.valueOf(v);
    }

    private static String trim(float f) {
        if (f >= 10 || Math.abs(f - Math.round(f)) < 0.05f) return String.valueOf(Math.round(f));
        return String.format(java.util.Locale.US, "%.1f", f).replace('.', IosgramConfig.isRussian() ? ',' : '.');
    }

    /** Ring (SectorMark with innerRadius): mine vs theirs, with the percentage of mine in the centre. */
    public static class Donut extends AnimatedChart {
        private final int a, b, colorA, colorB;
        private final TextPaint bigPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private TextPaint smallPaint;
        public String caption;
        /** #97 (15): the stats sheet shows the shares next to the avatars — the ring stays clean */
        public boolean showCenter = true;

        public Donut(Context context, int a, int b, int colorA, int colorB) {
            super(context);
            this.a = a;
            this.b = b;
            this.colorA = colorA;
            this.colorB = colorB;
            bigPaint.setTypeface(IosFonts.semibold());
            bigPaint.setTextSize(dp(20));
            bigPaint.setTextAlign(Paint.Align.CENTER);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(dp(112), dp(112));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float stroke = dp(16);
            final float cx = getWidth() / 2f, cy = getHeight() / 2f, rad = Math.min(cx, cy) - stroke / 2 - dp(2);
            rect.set(cx - rad, cy - rad, cx + rad, cy + rad);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setColor(trackColor());
            canvas.drawArc(rect, 0, 360, false, paint);
            final int total = a + b;
            if (total > 0) {
                final float gap = a > 0 && b > 0 ? 3f : 0f; // angular inset between sectors, like Swift Charts
                final float sweepA = 360f * a / total * progress;
                final float sweepB = 360f * b / total * progress;
                paint.setStrokeCap(Paint.Cap.ROUND);
                final float capDeg = (float) Math.toDegrees(stroke / 2 / rad);
                // 33g: «стороны круга не соответствуют тем, к кому они повернуты» — A (you, the avatar on the left) ran
                // clockwise from 12 o'clock, i.e. on the RIGHT half. Now both sectors start at the top: A grows to the
                // left (counter-clockwise), B to the right, so each one faces its own avatar.
                if (a > 0) {
                    paint.setColor(colorA);
                    drawSector(canvas, -90 - sweepA + gap / 2, sweepA - gap, capDeg);
                }
                if (b > 0) {
                    paint.setColor(colorB);
                    drawSector(canvas, -90 + gap / 2, sweepB - gap, capDeg);
                }
            }
            if (!showCenter) return;
            // #83 X14: the number is «your share of the messages» — coloured like your sector and captioned
            bigPaint.setColor(total > 0 ? colorA : IosgramStatsSheet.textColor());
            final String pct = total > 0 ? Math.round(100f * a / total) + "%" : "—";
            canvas.drawText(pct, cx, cy + dp(total > 0 ? 3 : 7), bigPaint);
            if (total > 0) {
                if (smallPaint == null) {
                    smallPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                    smallPaint.setTypeface(IosFonts.regular());
                    smallPaint.setTextSize(dp(11));
                    smallPaint.setTextAlign(Paint.Align.CENTER);
                }
                smallPaint.setColor(IosgramStatsSheet.secondaryColor());
                canvas.drawText(caption != null ? caption : IosgramConfig.t("ваших", "yours"), cx, cy + dp(18), smallPaint);
            }
        }

        private void drawSector(Canvas canvas, float start, float sweep, float capDeg) {
            if (sweep <= 0.1f) return;
            if (sweep > capDeg * 2 + 1) {
                canvas.drawArc(rect, start + capDeg, sweep - capDeg * 2, false, paint);
            } else {
                paint.setStrokeCap(Paint.Cap.BUTT);
                canvas.drawArc(rect, start, sweep, false, paint);
                paint.setStrokeCap(Paint.Cap.ROUND);
            }
        }
    }

    /** One horizontal capsule split into two parts (who starts conversations / reply speed comparison). */
    public static class SplitBar extends AnimatedChart {
        // PERF-31 (33h3): reused per frame instead of new Path / float[8] in onDraw
        private final Path splitPathA = new Path(), splitPathB = new Path();
        private final float[] splitRadA = new float[8], splitRadB = new float[8];
        private final int a, b, colorA, colorB;

        public SplitBar(Context context, int a, int b, int colorA, int colorB) {
            super(context);
            this.a = a;
            this.b = b;
            this.colorA = colorA;
            this.colorB = colorB;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(12), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float h = getHeight(), w = getWidth(), r = h / 2;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(trackColor());
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, r, r, paint);
            final int total = a + b;
            if (total <= 0) return;
            final float split = w * a / total;
            final float gap = a > 0 && b > 0 ? dp(2) : 0;
            canvas.save();
            canvas.clipRect(0, 0, w * progress, h);
            if (a > 0) {
                paint.setColor(colorA);
                final Path p = splitPathA;
                p.rewind();
                rect.set(0, 0, Math.max(split - gap / 2, h), h);
                final float k = b > 0 ? dp(2) : r;
                splitRadA[0] = splitRadA[1] = r; splitRadA[2] = splitRadA[3] = k; splitRadA[4] = splitRadA[5] = k; splitRadA[6] = splitRadA[7] = r;
                p.addRoundRect(rect, splitRadA, Path.Direction.CW);
                canvas.drawPath(p, paint);
            }
            if (b > 0) {
                paint.setColor(colorB);
                final Path p = splitPathB;
                p.rewind();
                rect.set(Math.min(split + gap / 2, w - h), 0, w, h);
                final float l = a > 0 ? dp(2) : r;
                splitRadB[0] = splitRadB[1] = l; splitRadB[2] = splitRadB[3] = r; splitRadB[4] = splitRadB[5] = r; splitRadB[6] = splitRadB[7] = l;
                p.addRoundRect(rect, splitRadB, Path.Direction.CW);
                canvas.drawPath(p, paint);
            }
            canvas.restore();
        }
    }

    /** Year × month grid (like the GitHub contribution chart, iOS-style rounded squares). */
    public static class Heatmap extends AnimatedChart {
        private final Map<Integer, Integer> byMonth;
        private final int color;
        private int minYear, maxYear, max;
        private static final String[] RU = {"Я", "Ф", "М", "А", "М", "И", "И", "А", "С", "О", "Н", "Д"};
        private static final String[] EN = {"J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"};

        public Heatmap(Context context, Map<Integer, Integer> byMonth, int color) {
            super(context);
            this.byMonth = byMonth;
            this.color = color;
            minYear = Integer.MAX_VALUE;
            maxYear = Integer.MIN_VALUE;
            for (Map.Entry<Integer, Integer> e : byMonth.entrySet()) {
                minYear = Math.min(minYear, e.getKey() / 12);
                maxYear = Math.max(maxYear, e.getKey() / 12);
                max = Math.max(max, e.getValue());
            }
            if (minYear == Integer.MAX_VALUE) {
                minYear = maxYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);
            }
        }

        private int years() {
            return maxYear - minYear + 1;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int w = MeasureSpec.getSize(widthMeasureSpec);
            final float cell = (w - dp(40)) / 12f;
            setMeasuredDimension(w, (int) (dp(18) + cell * years()));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float labelW = dp(40);
            final float cell = (getWidth() - labelW) / 12f;
            final float pad = Math.max(dp(1.5f), cell * 0.08f);
            labelPaint.setColor(labelColor());
            labelPaint.setTextAlign(Paint.Align.CENTER);
            final String[] months = IosgramConfig.isRussian() ? RU : EN;
            for (int m = 0; m < 12; m++) {
                canvas.drawText(months[m], labelW + cell * (m + 0.5f), dp(12), labelPaint);
            }
            paint.setStyle(Paint.Style.FILL);
            for (int y = maxYear, row = 0; y >= minYear; y--, row++) {
                final float top = dp(18) + cell * row;
                labelPaint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(String.valueOf(y), 0, top + cell / 2 + dp(4), labelPaint);
                for (int m = 0; m < 12; m++) {
                    final Integer v = byMonth.get(y * 12 + m);
                    final float k = v == null || max == 0 ? 0 : (0.18f + 0.82f * (float) Math.sqrt(v / (float) max));
                    paint.setColor(k == 0 ? trackColor() : IosColorsCompat.withAlpha(color, k * progress + (1 - progress) * 0.1f));
                    rect.set(labelW + cell * m + pad, top + pad, labelW + cell * (m + 1) - pad, top + cell - pad);
                    final float r = Math.min(dp(5), cell * 0.22f);
                    canvas.drawRoundRect(rect, r, r, paint);
                }
            }
        }
    }

    /** A single horizontal ranked bar: «word ······ 123». */
    public static class RankBar extends AnimatedChart {
        private final String label;
        private final int value, max, color;
        private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint countPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

        public RankBar(Context context, String label, int value, int max, int color) {
            super(context);
            this.label = label;
            this.value = value;
            this.max = Math.max(1, max);
            this.color = color;
            textPaint.setTypeface(IosFonts.regular());
            textPaint.setTextSize(dp(15));
            countPaint.setTypeface(IosFonts.regular());
            countPaint.setTextSize(dp(15));
            countPaint.setTextAlign(Paint.Align.RIGHT);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(34), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth();
            final String count = IosgramStatsSheet.formatNumber(value);
            final float countW = countPaint.measureText(count) + dp(10);
            final float barMax = w - countW;
            final float barW = Math.max(dp(6), barMax * value / max) * progress;
            rect.set(0, dp(4), barW, getHeight() - dp(4));
            paint.setStyle(Paint.Style.FILL);
            final float startA = IosgramStatsSheet.isDark() ? 0.36f : 0.24f;
            final float endA = IosgramStatsSheet.isDark() ? 0.16f : 0.09f;
            paint.setShader(new android.graphics.LinearGradient(0, 0, Math.max(1f, barW), 0,
                IosColorsCompat.withAlpha(color, startA),
                IosColorsCompat.withAlpha(color, endA),
                android.graphics.Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, dp(9), dp(9), paint);
            paint.setShader(null);
            // Crisp accent leading pill bar
            paint.setColor(IosColorsCompat.withAlpha(color, 0.85f));
            canvas.drawRoundRect(0, dp(7), dp(3), getHeight() - dp(7), dp(1.5f), dp(1.5f), paint);
            textPaint.setColor(IosgramStatsSheet.textColor());
            final CharSequence ell = android.text.TextUtils.ellipsize(label, textPaint, barMax - dp(16), android.text.TextUtils.TruncateAt.END);
            canvas.drawText(ell, 0, ell.length(), dp(10), getHeight() / 2f + dp(5), textPaint);
            countPaint.setColor(labelColor());
            canvas.drawText(count, w, getHeight() / 2f + dp(5), countPaint);
        }
    }

    /** Tiny colour helper independent of the iOS colour tokens. */
    static final class IosColorsCompat {
        static int withAlpha(int color, float alpha) {
            final int a = (int) (((color >>> 24) & 0xFF) * Math.max(0, Math.min(1, alpha)));
            return (color & 0x00FFFFFF) | (a << 24);
        }
    }
}
