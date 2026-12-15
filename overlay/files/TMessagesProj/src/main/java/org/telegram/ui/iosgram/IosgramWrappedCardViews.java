package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight, zero-allocation-in-{@code onDraw} custom Canvas visualizations for Wrapped v3
 * in native iOS 26 aesthetic.
 */
public final class IosgramWrappedCardViews {

    private IosgramWrappedCardViews() {
    }

    // ---- 1. 24-Hour Glass Radial Chronograph --------------------------------------------------

    public static final class RadialChronographView extends View {
        private final int[] hours = new int[24];
        private int peakHour;
        private int accent = 0xFF82C6FF;
        private int gold = 0xFFF3CA7E;
        private boolean dark = true;
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bigPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public RadialChronographView(Context ctx) {
            super(ctx);
            ringPaint.setStyle(Paint.Style.STROKE);
            barPaint.setStyle(Paint.Style.STROKE);
            barPaint.setStrokeCap(Paint.Cap.ROUND);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(IosFonts.semibold());
            textPaint.setTextSize(dp(11));
            bigPaint.setTextAlign(Paint.Align.CENTER);
            bigPaint.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false));
            bigPaint.setTextSize(dp(24));
        }

        public void bind(int[] byHour, int peak, int accentColor, boolean darkTheme) {
            if (byHour != null && byHour.length >= 24) System.arraycopy(byHour, 0, hours, 0, 24);
            this.peakHour = Math.max(0, Math.min(23, peak));
            this.accent = accentColor;
            this.dark = darkTheme;
            invalidate();
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            setMeasuredDimension(MeasureSpec.getSize(ws), dp(196));
        }

        @Override
        protected void onDraw(Canvas c) {
            final float cx = getWidth() * 0.5f;
            final float cy = getHeight() * 0.5f;
            final float innerR = dp(48);
            final float maxLen = dp(32);

            ringPaint.setColor(dark ? 0x26FFFFFF : 0x1F0F1E2C);
            ringPaint.setStrokeWidth(dp(1.2f));
            c.drawCircle(cx, cy, innerR, ringPaint);
            c.drawCircle(cx, cy, innerR + maxLen * 0.5f, ringPaint);

            int maxV = 1;
            for (int v : hours) if (v > maxV) maxV = v;

            barPaint.setStrokeWidth(dp(5.5f));
            for (int h = 0; h < 24; h++) {
                final double ang = Math.toRadians(h * 15.0 - 90.0);
                final float cos = (float) Math.cos(ang);
                final float sin = (float) Math.sin(ang);
                final float frac = (float) hours[h] / maxV;
                final float len = dp(4) + frac * maxLen;
                if (h == peakHour) {
                    barPaint.setColor(gold);
                } else {
                    final int alpha = Math.round(70 + frac * 175);
                    barPaint.setColor(withAlpha(accent, alpha));
                }
                c.drawLine(cx + cos * (innerR + dp(3)), cy + sin * (innerR + dp(3)),
                    cx + cos * (innerR + dp(3) + len), cy + sin * (innerR + dp(3) + len), barPaint);
            }

            textPaint.setColor(dark ? 0xFF98ADC0 : 0xFF667C91);
            final String[] marks = {"00", "06", "12", "18"};
            final float lr = innerR + maxLen + dp(13);
            for (int i = 0; i < 4; i++) {
                final double ang = Math.toRadians(i * 90.0 - 90.0);
                c.drawText(marks[i], cx + (float) Math.cos(ang) * lr, cy + (float) Math.sin(ang) * lr + dp(4), textPaint);
            }

            bigPaint.setColor(dark ? 0xFFF8FAFC : 0xFF0F1E2C);
            c.drawText(String.format(Locale.US, "%02d:00", peakHour), cx, cy + dp(5), bigPaint);
            textPaint.setColor(dark ? 0xFFD4E0EC : 0xFF3A5065);
            c.drawText(IosgramConfig.isRussian() ? "пик" : "peak", cx, cy + dp(20), textPaint);
        }
    }

    // ---- 2. 7-Day Capsule Bar Chart -----------------------------------------------------------

    public static final class WeekdayBarsView extends View {
        private final int[] vals = new int[7];
        private int accent = 0xFF82C6FF;
        private int gold = 0xFFF3CA7E;
        private boolean dark = true;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint lblPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        public WeekdayBarsView(Context ctx) {
            super(ctx);
            lblPaint.setTextAlign(Paint.Align.CENTER);
            lblPaint.setTypeface(IosFonts.semibold());
            lblPaint.setTextSize(dp(11));
        }

        public void bind(int[] byWeekday, int accentColor, boolean darkTheme) {
            if (byWeekday != null && byWeekday.length >= 7) System.arraycopy(byWeekday, 0, vals, 0, 7);
            this.accent = accentColor;
            this.dark = darkTheme;
            invalidate();
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            setMeasuredDimension(MeasureSpec.getSize(ws), dp(88));
        }

        @Override
        protected void onDraw(Canvas c) {
            final int w = getWidth();
            final float barTop = dp(8);
            final float barBot = getHeight() - dp(24);
            final float maxH = Math.max(dp(12), barBot - barTop);
            final float colW = w / 7f;
            final float bw = Math.min(dp(20), colW * 0.48f);
            final float r = bw * 0.5f;
            int maxV = 1;
            int peak = 0;
            for (int i = 0; i < 7; i++) {
                if (vals[i] > maxV) { maxV = vals[i]; peak = i; }
            }
            trackPaint.setColor(dark ? 0x22FFFFFF : 0x180F1E2C);
            lblPaint.setColor(dark ? 0xFF98ADC0 : 0xFF667C91);
            final boolean ru = IosgramConfig.isRussian();
            for (int i = 0; i < 7; i++) {
                final float cx = colW * i + colW * 0.5f;
                rf.set(cx - bw * 0.5f, barTop, cx + bw * 0.5f, barBot);
                c.drawRoundRect(rf, r, r, trackPaint);
                final float fh = Math.max(dp(6), maxH * vals[i] / maxV);
                fillPaint.setColor(i == peak ? gold : accent);
                rf.set(cx - bw * 0.5f, barBot - fh, cx + bw * 0.5f, barBot);
                c.drawRoundRect(rf, r, r, fillPaint);
                c.drawText(IosgramWrappedCore.SummaryBuilder.dowName(i, ru), cx, getHeight() - dp(6), lblPaint);
            }
        }
    }

    // ---- 3. 4-Axis Digital Persona Diamond Radar ----------------------------------------------

    public static final class PersonaRadarView extends View {
        private final int[] axes = new int[]{60, 60, 60, 60};
        private int accent = 0xFF9D7CE8;
        private boolean dark = true;
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint lblPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path poly = new Path();

        public PersonaRadarView(Context ctx) {
            super(ctx);
            gridPaint.setStyle(Paint.Style.STROKE);
            gridPaint.setStrokeWidth(dp(1));
            fillPaint.setStyle(Paint.Style.FILL);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(dp(2.2f));
            lblPaint.setTextAlign(Paint.Align.CENTER);
            lblPaint.setTypeface(IosFonts.semibold());
            lblPaint.setTextSize(dp(12));
        }

        public void bind(int[] fourAxes, int accentColor, boolean darkTheme) {
            if (fourAxes != null && fourAxes.length >= 4) System.arraycopy(fourAxes, 0, axes, 0, 4);
            this.accent = accentColor;
            this.dark = darkTheme;
            invalidate();
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            setMeasuredDimension(MeasureSpec.getSize(ws), dp(196));
        }

        @Override
        protected void onDraw(Canvas c) {
            final float cx = getWidth() * 0.5f;
            final float cy = getHeight() * 0.5f;
            final float r = dp(64);
            gridPaint.setColor(dark ? 0x26FFFFFF : 0x1E0F1E2C);
            for (int k = 1; k <= 3; k++) {
                final float rr = r * k / 3f;
                poly.reset();
                poly.moveTo(cx, cy - rr);
                poly.lineTo(cx + rr, cy);
                poly.lineTo(cx, cy + rr);
                poly.lineTo(cx - rr, cy);
                poly.close();
                c.drawPath(poly, gridPaint);
            }
            c.drawLine(cx, cy - r, cx, cy + r, gridPaint);
            c.drawLine(cx - r, cy, cx + r, cy, gridPaint);

            final float[] vx = {0, 1, 0, -1};
            final float[] vy = {-1, 0, 1, 0};
            poly.reset();
            for (int i = 0; i < 4; i++) {
                final float f = Math.max(0.15f, Math.min(1f, axes[i] / 100f));
                final float px = cx + vx[i] * r * f;
                final float py = cy + vy[i] * r * f;
                if (i == 0) poly.moveTo(px, py); else poly.lineTo(px, py);
            }
            poly.close();
            fillPaint.setColor(withAlpha(accent, dark ? 72 : 58));
            strokePaint.setColor(accent);
            c.drawPath(poly, fillPaint);
            c.drawPath(poly, strokePaint);

            dotPaint.setColor(dark ? 0xFFF8FAFC : accent);
            for (int i = 0; i < 4; i++) {
                final float f = Math.max(0.15f, Math.min(1f, axes[i] / 100f));
                c.drawCircle(cx + vx[i] * r * f, cy + vy[i] * r * f, dp(4), dotPaint);
            }

            lblPaint.setColor(dark ? 0xFFD4E0EC : 0xFF3A5065);
            final boolean ru = IosgramConfig.isRussian();
            c.drawText((ru ? "Аналитика " : "Analytical ") + axes[0], cx, cy - r - dp(10), lblPaint);
            c.drawText((ru ? "Рефлексия " : "Reflective ") + axes[3], cx, cy + r + dp(18), lblPaint);
            lblPaint.setTextAlign(Paint.Align.LEFT);
            c.drawText(ru ? "Визуал" : "Visual", cx + r + dp(10), cy + dp(4), lblPaint);
            lblPaint.setTextAlign(Paint.Align.RIGHT);
            c.drawText(ru ? "Общение" : "Social", cx - r - dp(10), cy + dp(4), lblPaint);
            lblPaint.setTextAlign(Paint.Align.CENTER);
        }
    }

    // ---- 4. 12-Month Activity Wave Sparkline --------------------------------------------------

    public static final class MonthWaveView extends View {
        private final int[] months = new int[12];
        private int accent = 0xFF6EC1E4;
        private int gold = 0xFFF3CA7E;
        private boolean dark = true;
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint lblPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path linePath = new Path();
        private final Path areaPath = new Path();

        public MonthWaveView(Context ctx) {
            super(ctx);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(dp(2.5f));
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            lblPaint.setTextAlign(Paint.Align.CENTER);
            lblPaint.setTypeface(IosFonts.medium());
            lblPaint.setTextSize(dp(10));
        }

        public void bind(int[] byMonth, int accentColor, boolean darkTheme) {
            if (byMonth != null && byMonth.length >= 12) System.arraycopy(byMonth, 0, months, 0, 12);
            this.accent = accentColor;
            this.dark = darkTheme;
            invalidate();
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            setMeasuredDimension(MeasureSpec.getSize(ws), dp(112));
        }

        @Override
        protected void onDraw(Canvas c) {
            final float padX = dp(12);
            final float top = dp(14);
            final float bot = getHeight() - dp(24);
            final float spanW = Math.max(1f, getWidth() - padX * 2f);
            final float spanH = Math.max(1f, bot - top);
            int maxV = 1;
            int peak = 0;
            for (int i = 0; i < 12; i++) {
                if (months[i] > maxV) { maxV = months[i]; peak = i; }
            }
            linePath.reset();
            areaPath.reset();
            for (int i = 0; i < 12; i++) {
                final float x = padX + spanW * i / 11f;
                final float y = bot - spanH * months[i] / maxV;
                if (i == 0) {
                    linePath.moveTo(x, y);
                    areaPath.moveTo(x, bot);
                    areaPath.lineTo(x, y);
                } else {
                    final float px = padX + spanW * (i - 1) / 11f;
                    final float py = bot - spanH * months[i - 1] / maxV;
                    final float mx = (px + x) * 0.5f;
                    linePath.cubicTo(mx, py, mx, y, x, y);
                    areaPath.cubicTo(mx, py, mx, y, x, y);
                }
            }
            areaPath.lineTo(padX + spanW, bot);
            areaPath.close();
            fillPaint.setColor(withAlpha(accent, dark ? 44 : 38));
            linePaint.setColor(accent);
            c.drawPath(areaPath, fillPaint);
            c.drawPath(linePath, linePaint);

            final boolean ru = IosgramConfig.isRussian();
            lblPaint.setColor(dark ? 0xFF98ADC0 : 0xFF667C91);
            for (int i = 0; i < 12; i++) {
                final float x = padX + spanW * i / 11f;
                final float y = bot - spanH * months[i] / maxV;
                if (i == peak) {
                    dotPaint.setColor(gold);
                    c.drawCircle(x, y, dp(4.5f), dotPaint);
                } else if (months[i] > 0) {
                    dotPaint.setColor(accent);
                    c.drawCircle(x, y, dp(2.2f), dotPaint);
                }
                if (i == 0 || i == 2 || i == 5 || i == 8 || i == 11) {
                    c.drawText(IosgramWrappedCore.SummaryBuilder.monthName(i, ru), x, getHeight() - dp(6), lblPaint);
                }
            }
        }
    }

    // ---- 5. Glossy Glass Vinyl Disc -----------------------------------------------------------

    public static final class VinylDiscView extends View {
        private int accent = 0xFFE88D72;
        private boolean dark = true;
        private final Paint discPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint groovePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public VinylDiscView(Context ctx) {
            super(ctx);
            groovePaint.setStyle(Paint.Style.STROKE);
            groovePaint.setStrokeWidth(dp(0.9f));
            sheenPaint.setStyle(Paint.Style.STROKE);
            sheenPaint.setStrokeWidth(dp(1.2f));
        }

        public void bind(int accentColor, boolean darkTheme) {
            this.accent = accentColor;
            this.dark = darkTheme;
            invalidate();
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            setMeasuredDimension(dp(92), dp(92));
        }

        @Override
        protected void onDraw(Canvas c) {
            final float cx = getWidth() * 0.5f;
            final float cy = getHeight() * 0.5f;
            final float r = Math.min(cx, cy) - dp(2);
            discPaint.setColor(dark ? 0xFF141820 : 0xFF1E2630);
            c.drawCircle(cx, cy, r, discPaint);
            groovePaint.setColor(0x1EFFFFFF);
            for (int i = 1; i <= 5; i++) {
                c.drawCircle(cx, cy, r * (0.44f + i * 0.095f), groovePaint);
            }
            labelPaint.setColor(accent);
            c.drawCircle(cx, cy, r * 0.34f, labelPaint);
            discPaint.setColor(dark ? 0xFF0A111A : 0xFFE8F1FB);
            c.drawCircle(cx, cy, r * 0.09f, discPaint);
            sheenPaint.setColor(0x40FFFFFF);
            c.drawCircle(cx, cy, r, sheenPaint);
        }
    }

    // ---- 6. Social Orbits Constellation -------------------------------------------------------

    public static final class SocialOrbitsView extends View {
        private final List<String> inner = new ArrayList<>();
        private final List<String> outer = new ArrayList<>();
        private int accent = 0xFF74B9FF;
        private boolean dark = true;
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint nodePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint txtPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public SocialOrbitsView(Context ctx) {
            super(ctx);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(dp(1));
            txtPaint.setTextAlign(Paint.Align.CENTER);
            txtPaint.setTypeface(IosFonts.semibold());
            txtPaint.setTextSize(dp(11));
        }

        public void bind(List<String> groups, List<String> channels, int accentColor, boolean darkTheme) {
            inner.clear();
            outer.clear();
            if (groups != null) inner.addAll(groups.subList(0, Math.min(3, groups.size())));
            if (channels != null) outer.addAll(channels.subList(0, Math.min(4, channels.size())));
            this.accent = accentColor;
            this.dark = darkTheme;
            invalidate();
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            setMeasuredDimension(MeasureSpec.getSize(ws), dp(172));
        }

        @Override
        protected void onDraw(Canvas c) {
            final float cx = getWidth() * 0.5f;
            final float cy = getHeight() * 0.5f;
            final float r1 = dp(42);
            final float r2 = dp(72);
            ringPaint.setColor(dark ? 0x26FFFFFF : 0x200F1E2C);
            c.drawCircle(cx, cy, r1, ringPaint);
            c.drawCircle(cx, cy, r2, ringPaint);

            nodePaint.setColor(accent);
            c.drawCircle(cx, cy, dp(14), nodePaint);
            txtPaint.setColor(0xFFFFFFFF);
            c.drawText(IosgramConfig.isRussian() ? "Ты" : "You", cx, cy + dp(4), txtPaint);

            txtPaint.setColor(dark ? 0xFFD4E0EC : 0xFF3A5065);
            drawOrbitNodes(c, cx, cy, r1, inner, 0xFF5AD4AC, -30.0);
            drawOrbitNodes(c, cx, cy, r2, outer, 0xFFF3CA7E, 20.0);
        }

        private void drawOrbitNodes(Canvas c, float cx, float cy, float r, List<String> labels, int color, double offsetDeg) {
            final int n = labels.size();
            if (n == 0) return;
            for (int i = 0; i < n; i++) {
                final double ang = Math.toRadians(offsetDeg + i * (360.0 / n));
                final float x = cx + (float) Math.cos(ang) * r * 1.35f;
                final float y = cy + (float) Math.sin(ang) * r * 0.85f;
                nodePaint.setColor(color);
                c.drawCircle(x, y, dp(5.5f), nodePaint);
                final String s = labels.get(i);
                final String cut = s.length() > 14 ? s.substring(0, 13) + "…" : s;
                c.drawText(cut, x, y + dp(17), txtPaint);
            }
        }
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(Math.max(0, Math.min(255, alpha)), Color.red(color), Color.green(color), Color.blue(color));
    }
}
