package org.telegram.ui.iosgram;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import java.util.Calendar;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramStatsCharts {
    private static final Path TOP_ROUND_PATH = null;
    private static final float[] TOP_ROUND_RADII = null;

    static abstract class AnimatedChart extends View {
        protected final TextPaint labelPaint;
        protected final Paint paint;
        protected float progress;
        protected final RectF rect;
        private final ViewTreeObserver.OnScrollChangedListener scrollListener;
        private boolean started;
        private final Rect visRect;

        public static /* synthetic */ void $r8$lambda$FhrMSvHD4AcBHDaKiXtjRoIV_rk(AnimatedChart r0) {
            r0.maybeStart();
        }

        public static /* synthetic */ void $r8$lambda$tJGBkH36Dnytt2ciG5I_Td_Mf1A(AnimatedChart r0) {
            r0.maybeStart();
        }

        /* JADX INFO: renamed from: $r8$lambda$yt-P0bX6D15mkMWwPy0VuWsLFeY, reason: not valid java name */
        public static /* synthetic */ void m4039$r8$lambda$ytP0bX6D15mkMWwPy0VuWsLFeY(AnimatedChart r0, ValueAnimator r1) {
            r0.lambda$maybeStart$0(r1);
        }

        AnimatedChart(Context r3) {
            super(r3);
            TextPaint r4 = new TextPaint(1);
            IosFonts.onNewPaint(r4);
            this.labelPaint = r4;
            Paint r1 = new Paint(1);
            IosFonts.onNewPaint(r1);
            this.paint = r1;
            this.rect = new RectF();
            this.visRect = new Rect();
            this.scrollListener = new IosgramStatsCharts$AnimatedChart$$ExternalSyntheticLambda2(this);
            IosFonts.paintSetTypeface(r4, IosFonts.regular());
            IosFonts.paintSetTextSize(r4, AndroidUtilities.dp(11.0f));
        }

        @Override // android.view.View
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (this.started == true) goto L6;
            getViewTreeObserver().addOnScrollChangedListener(this.scrollListener);
            post(new IosgramStatsCharts$AnimatedChart$$ExternalSyntheticLambda0(this));
            return;
        }

        @Override // android.view.View
        protected void onDetachedFromWindow() {
            getViewTreeObserver().removeOnScrollChangedListener(this.scrollListener);
            super.onDetachedFromWindow();
        }

        static void finishAll(View r2) {
            if ((r2 instanceof AnimatedChart) == false) goto L9;
            AnimatedChart r3 = (AnimatedChart) r2;
            if (r3.started == true) goto L14;
            r3.started = true;
            r3.progress = 1.0f;
            r3.invalidate();
            return;
        L14:
            return;
        L9:
            if ((r2 instanceof ViewGroup) == false) goto L16;
            ViewGroup r4 = (ViewGroup) r2;
            int r0 = 0;
        L12:
            if (r0 >= r4.getChildCount()) goto L17;
            finishAll(r4.getChildAt(r0));
            r0 = r0 + 1;
            goto L12
        L17:
            return;
        }

        private void maybeStart() {
            if (this.started == false) goto L5;
            return;
        L5:
            if (isAttachedToWindow() == true) goto L7;
            return;
        L7:
            if (getHeight() != 0) goto L9;
            return;
        L9:
            if (getGlobalVisibleRect(this.visRect) == true) goto L11;
            return;
        L11:
            if (this.visRect.height() < (getHeight() * 0.35f)) goto L18;
            getViewTreeObserver().removeOnScrollChangedListener(this.scrollListener);
            this.started = true;
            ValueAnimator r0 = ValueAnimator.ofFloat(new float[]{0.0f, 1.0f});
            r0.setDuration(650);
            r0.setStartDelay(80);
            r0.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            r0.addUpdateListener(new IosgramStatsCharts$AnimatedChart$$ExternalSyntheticLambda1(this));
            r0.start();
            return;
        }

        private /* synthetic */ void lambda$maybeStart$0(ValueAnimator r1) {
            this.progress = ((Float) r1.getAnimatedValue()).floatValue();
            invalidate();
        }
    }

    public static class BarChart extends AnimatedChart {
        private final int color;
        private final String[] labels;
        private final boolean[] showLabel;
        private final int[] values;

        public BarChart(Context r1, int[] r2, String[] r3, boolean[] r4, int r5) {
            super(r1);
            this.values = r2;
            this.labels = r3;
            this.showLabel = r4;
            this.color = r5;
        }

        @Override // android.view.View
        protected void onMeasure(int r2, int r3) {
            super.onMeasure(r2, View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(150.0f), 1073741824));
        }

        @Override // android.view.View
        protected void onDraw(Canvas r21) {
            int r2 = -1;
            int r4 = 1;
            int r3 = 0;
        L3:
            int[] r5 = this.values;
            if (r3 >= r5.length) goto L11;
            int r6 = r5[r3];
            if (r6 > r4) goto L9;
            if (r2 >= 0) goto L10;
            if (r6 > 0) goto L9;
        L10:
            r3 = r3 + 1;
        L9:
            r4 = Math.max(r4, r6);
            r2 = r3;
            goto L10
        L11:
            int r8 = r2;
            int r7 = 0;
        L12:
            int[] r9 = this.values;
            if (r7 >= r9.length) goto L18;
            if (r9[r7] != r4) goto L17;
            r8 = r7;
        L17:
            r7 = r7 + 1;
            goto L12
        L18:
            int r10 = IosgramStatsCharts.niceStep(r4);
            int r11 = r10 * 3;
            if (r11 >= r4) goto L21;
            r11 = ((int) Math.ceil(r4 / r10)) * r10;
        L21:
            float r12 = Math.max(r11, r4);
            float r13 = 0.0f;
            int r14 = 0;
        L23:
            if (r14 > r12) goto L25;
            r13 = Math.max(r13, this.labelPaint.measureText(IosgramStatsCharts.formatShort(r14)));
            r14 = r14 + r10;
            goto L23
        L25:
            float r15 = Math.max(AndroidUtilities.dp(32.0f), r13 + AndroidUtilities.dp(10.0f));
            float r16 = 2.0f;
            float r17 = AndroidUtilities.dp(2.0f);
            float r18 = getWidth() - r15;
            float r19 = AndroidUtilities.dp(8.0f);
            float r110 = getHeight() - AndroidUtilities.dp(20.0f);
            this.paint.setStyle(Paint.Style.STROKE);
            float r111 = 0.5f;
            this.paint.setStrokeWidth(Math.max(1, AndroidUtilities.dp(0.5f)));
            this.paint.setColor(IosgramStatsCharts.gridColor());
            this.labelPaint.setColor(IosgramStatsCharts.labelColor());
            this.labelPaint.setTextAlign(Paint.Align.LEFT);
            int r112 = 0;
        L26:
            float r1 = r112;
            Paint r20 = this.paint;
            if (r1 > r12) goto L29;
            float r22 = r110 - ((r110 - r19) * (r1 / r12));
            float r23 = r17;
            r21.drawLine(r23, r22, r18, r22, r20);
            r21.drawText(IosgramStatsCharts.formatShort(r112), AndroidUtilities.dp(6.0f) + r18, r22 + AndroidUtilities.dp(4.0f), this.labelPaint);
            r112 = r112 + r10;
            r17 = r23;
            goto L26
        L29:
            float r24 = r17;
            r20.setStyle(Paint.Style.FILL);
            int r25 = this.values.length;
            float r26 = (r18 - r24) / r25;
            float r27 = AndroidUtilities.dp(3.0f);
            if (r25 <= 12) goto L32;
            float r28 = 0.62f;
        L33:
            float r29 = Math.max(r27, r28 * r26);
            this.labelPaint.setTextAlign(Paint.Align.CENTER);
            int r30 = 0;
        L34:
            if (r30 >= r25) goto L48;
            float r31 = ((r30 + r111) * r26) + r24;
            float r32 = ((r110 - r19) * (this.values[r30] / r12)) * this.progress;
            if (this.values[r30] <= 0) goto L41;
            float r113 = r16;
            float r114 = r29 / r113;
            this.rect.set(r31 - r114, r110 - Math.max(r32, this.progress * AndroidUtilities.dp(r113)), r31 + r114, r110);
            Paint r33 = this.paint;
            int r34 = this.color;
            if (r30 == r8) goto L40;
            r34 = IosColorsCompat.withAlpha(r34, 0.42f);
        L40:
            r33.setColor(r34);
            IosgramStatsCharts.drawTopRounded(r21, this.rect, Math.min(r114, AndroidUtilities.dp(4.0f)), this.paint);
        L42:
            boolean[] r35 = this.showLabel;
            if (r35 != null) goto L45;
        L46:
            r21.drawText(this.labels[r30], r31, getHeight() - AndroidUtilities.dp(4.0f), this.labelPaint);
        L47:
            r30 = r30 + 1;
            r16 = r113;
            r24 = r24;
            r111 = 0.5f;
            goto L34
        L45:
            if (r35[r30] == false) goto L47;
        L41:
            r113 = r16;
            goto L42
        L48:
            return;
        L32:
            r28 = 0.56f;
            goto L33
        }
    }

    public static class Donut extends AnimatedChart {
        private final int a;
        private final int b;
        private final TextPaint bigPaint;
        public String caption;
        private final int colorA;
        private final int colorB;
        public boolean showCenter;
        private TextPaint smallPaint;

        public Donut(Context r2, int r3, int r4, int r5, int r6) {
            super(r2);
            TextPaint r7 = new TextPaint(1);
            IosFonts.onNewPaint(r7);
            this.bigPaint = r7;
            this.showCenter = true;
            this.a = r3;
            this.b = r4;
            this.colorA = r5;
            this.colorB = r6;
            IosFonts.paintSetTypeface(r7, IosFonts.semibold());
            IosFonts.paintSetTextSize(r7, AndroidUtilities.dp(20.0f));
            r7.setTextAlign(Paint.Align.CENTER);
        }

        @Override // android.view.View
        protected void onMeasure(int r1, int r2) {
            setMeasuredDimension(AndroidUtilities.dp(112.0f), AndroidUtilities.dp(112.0f));
        }

        @Override // android.view.View
        protected void onDraw(Canvas r14) {
            float r0 = AndroidUtilities.dp(16.0f);
            float r1 = getWidth() / 2.0f;
            float r3 = getHeight() / 2.0f;
            float r5 = r0 / 2.0f;
            float r4 = (Math.min(r1, r3) - r5) - AndroidUtilities.dp(2.0f);
            this.rect.set(r1 - r4, r3 - r4, r1 + r4, r3 + r4);
            this.paint.setStyle(Paint.Style.STROKE);
            this.paint.setStrokeWidth(r0);
            this.paint.setStrokeCap(Paint.Cap.BUTT);
            this.paint.setColor(IosgramStatsCharts.trackColor());
            r14.drawArc(this.rect, 0.0f, 360.0f, false, this.paint);
            int r15 = this.a;
            int r2 = this.b;
            int r6 = r15 + r2;
            float r8 = 3.0f;
            if (r6 <= 0) goto L15;
            if (r15 <= 0) goto L7;
            if (r2 <= 0) goto L7;
            float r7 = 3.0f;
        L8:
            float r10 = r6;
            float r16 = ((r15 * 360.0f) / r10) * this.progress;
            float r11 = ((this.b * 360.0f) / r10) * this.progress;
            this.paint.setStrokeCap(Paint.Cap.ROUND);
            float r9 = (float) Math.toDegrees(r5 / r4);
            if (this.a <= 0) goto L12;
            this.paint.setColor(this.colorA);
            drawSector(r14, (r7 / 2.0f) - 90.0f, r16 - r7, r9);
        L12:
            if (this.b <= 0) goto L15;
            this.paint.setColor(this.colorB);
            drawSector(r14, (r16 - 90.0f) + (r7 / 2.0f), r11 - r7, r9);
        L7:
            r7 = 0.0f;
        L15:
            if (this.showCenter == false) goto L34;
            TextPaint r17 = this.bigPaint;
            if (r6 <= 0) goto L19;
            int r12 = this.colorA;
        L20:
            r17.setColor(r12);
            if (r6 <= 0) goto L23;
            String r18 = Math.round((this.a * 100.0f) / r6) + "%";
        L24:
            r14.drawText(r18, r1, AndroidUtilities.dp(r8) + r3, this.bigPaint);
            if (r6 > 0) goto L27;
            return;
        L27:
            if (this.smallPaint != null) goto L29;
            TextPaint r19 = new TextPaint(1);
            IosFonts.onNewPaint(r19);
            this.smallPaint = r19;
            IosFonts.paintSetTypeface(r19, IosFonts.regular());
            IosFonts.paintSetTextSize(this.smallPaint, AndroidUtilities.dp(11.0f));
            this.smallPaint.setTextAlign(Paint.Align.CENTER);
        L29:
            this.smallPaint.setColor(IosgramStatsSheet.secondaryColor());
            String r110 = this.caption;
            if (r110 != null) goto L32;
            r110 = IosgramConfig.t("ваших", "yours");
        L32:
            r14.drawText(r110, r1, r3 + AndroidUtilities.dp(18.0f), this.smallPaint);
            return;
        L23:
            r18 = "—";
            r8 = 7.0f;
            goto L24
        L19:
            r12 = IosgramStatsSheet.textColor();
            goto L20
        }

        private void drawSector(Canvas r15, float r16, float r17, float r18) {
            if (r17 > 0.1f) goto L5;
            return;
        L5:
            float r0 = 2.0f * r18;
            if (r17 <= (1.0f + r0)) goto L9;
            r15.drawArc(this.rect, r16 + r18, r17 - r0, false, this.paint);
            return;
        L9:
            this.paint.setStrokeCap(Paint.Cap.BUTT);
            r15.drawArc(this.rect, r16, r17, false, this.paint);
            this.paint.setStrokeCap(Paint.Cap.ROUND);
        }
    }

    public static class Heatmap extends AnimatedChart {
        private static final String[] EN = null;
        private static final String[] RU = null;
        private final Map<Integer, Integer> byMonth;
        private final int color;
        private int max;
        private int maxYear;
        private int minYear;

        static {
            RU = new String[]{"Я", "Ф", "М", "А", "М", "И", "И", "А", "С", "О", "Н", "Д"};
            EN = new String[]{"J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"};
        }

        public Heatmap(Context r3, Map<Integer, Integer> r4, int r5) {
            super(r3);
            this.byMonth = r4;
            this.color = r5;
            this.minYear = Integer.MAX_VALUE;
            this.maxYear = Integer.MIN_VALUE;
            Iterator<Map.Entry<Integer, Integer>> r6 = r4.entrySet().iterator();
        L4:
            if (r6.hasNext() == false) goto L7;
            Map.Entry<Integer, Integer> r7 = r6.next();
            this.minYear = Math.min(this.minYear, r7.getKey().intValue() / 12);
            this.maxYear = Math.max(this.maxYear, r7.getKey().intValue() / 12);
            this.max = Math.max(this.max, r7.getValue().intValue());
            goto L4
        L7:
            if (this.minYear != Integer.MAX_VALUE) goto L11;
            int r8 = Calendar.getInstance().get(1);
            this.maxYear = r8;
            this.minYear = r8;
            return;
        }

        private int years() {
            return (this.maxYear - this.minYear) + 1;
        }

        @Override // android.view.View
        protected void onMeasure(int r3, int r4) {
            int r5 = View.MeasureSpec.getSize(r3);
            setMeasuredDimension(r5, (int) (AndroidUtilities.dp(18.0f) + (((r5 - AndroidUtilities.dp(40.0f)) / 12.0f) * years())));
        }

        @Override // android.view.View
        protected void onDraw(Canvas r17) {
            float r2 = AndroidUtilities.dp(40.0f);
            float r3 = (getWidth() - r2) / 12.0f;
            float r5 = Math.max(AndroidUtilities.dp(1.5f), 0.08f * r3);
            this.labelPaint.setColor(IosgramStatsCharts.labelColor());
            this.labelPaint.setTextAlign(Paint.Align.CENTER);
            if (IosgramConfig.isRussian() == false) goto L5;
            String[] r6 = RU;
        L6:
            int r8 = 0;
        L8:
            if (r8 >= 12) goto L10;
            r17.drawText(r6[r8], ((r8 + 0.5f) * r3) + r2, AndroidUtilities.dp(12.0f), this.labelPaint);
            r8 = r8 + 1;
            goto L8
        L10:
            this.paint.setStyle(Paint.Style.FILL);
            int r4 = this.maxYear;
            int r7 = 0;
        L12:
            if (r4 < this.minYear) goto L27;
            float r9 = AndroidUtilities.dp(18.0f) + (r7 * r3);
            this.labelPaint.setTextAlign(Paint.Align.LEFT);
            r17.drawText(String.valueOf(r4), 0.0f, ((r3 / 2.0f) + r9) + AndroidUtilities.dp(4.0f), this.labelPaint);
            int r10 = 0;
        L14:
            if (r10 >= 12) goto L26;
            Integer r11 = this.byMonth.get(Integer.valueOf((r4 * 12) + r10));
            if (r11 != null) goto L18;
        L20:
            float r12 = 0.0f;
        L21:
            Paint r13 = this.paint;
            if (r12 != 0.0f) goto L24;
            int r14 = IosgramStatsCharts.trackColor();
        L25:
            r13.setColor(r14);
            r10 = r10 + 1;
            this.rect.set(((r10 * r3) + r2) + r5, r9 + r5, ((r10 * r3) + r2) - r5, (r9 + r3) - r5);
            float r15 = Math.min(AndroidUtilities.dp(5.0f), 0.22f * r3);
            r17.drawRoundRect(this.rect, r15, r15, this.paint);
            goto L14
        L24:
            r14 = IosColorsCompat.withAlpha(this.color, (r12 * this.progress) + ((1.0f - this.progress) * 0.1f));
            goto L25
        L18:
            if (this.max == 0) goto L20;
            r12 = (((float) Math.sqrt(r11.intValue() / this.max)) * 0.82f) + 0.18f;
            goto L21
        L26:
            r4 = r4 - 1;
            r7 = r7 + 1;
            goto L12
        L27:
            return;
        L5:
            r6 = EN;
            goto L6
        }
    }

    static final class IosColorsCompat {
        IosColorsCompat() {
        }

        static int withAlpha(int r2, float r3) {
            return (r2 & 16777215) | (((int) (((r2 >>> 24) & 255) * Math.max(0.0f, Math.min(1.0f, r3)))) << 24);
        }
    }

    public static class RankBar extends AnimatedChart {
        private final int color;
        private final TextPaint countPaint;
        private final String label;
        private final int max;
        private final TextPaint textPaint;
        private final int value;

        public RankBar(Context r3, String r4, int r5, int r6, int r7) {
            super(r3);
            TextPaint r8 = new TextPaint(1);
            IosFonts.onNewPaint(r8);
            this.textPaint = r8;
            TextPaint r1 = new TextPaint(1);
            IosFonts.onNewPaint(r1);
            this.countPaint = r1;
            this.label = r4;
            this.value = r5;
            this.max = Math.max(1, r6);
            this.color = r7;
            IosFonts.paintSetTypeface(r8, IosFonts.regular());
            IosFonts.paintSetTextSize(r8, AndroidUtilities.dp(15.0f));
            IosFonts.paintSetTypeface(r1, IosFonts.regular());
            IosFonts.paintSetTextSize(r1, AndroidUtilities.dp(15.0f));
            r1.setTextAlign(Paint.Align.RIGHT);
        }

        @Override // android.view.View
        protected void onMeasure(int r2, int r3) {
            super.onMeasure(r2, View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(34.0f), 1073741824));
        }

        @Override // android.view.View
        protected void onDraw(Canvas r15) {
            float r0 = getWidth();
            String r1 = IosgramStatsSheet.formatNumber(this.value);
            float r2 = r0 - (this.countPaint.measureText(r1) + AndroidUtilities.dp(10.0f));
            this.rect.set(0.0f, AndroidUtilities.dp(4.0f), Math.max(AndroidUtilities.dp(6.0f), (this.value * r2) / this.max) * this.progress, getHeight() - AndroidUtilities.dp(4.0f));
            this.paint.setStyle(Paint.Style.FILL);
            Paint r4 = this.paint;
            int r5 = this.color;
            if (IosgramStatsSheet.isDark() == false) goto L5;
            float r6 = 0.3f;
        L6:
            r4.setColor(IosColorsCompat.withAlpha(r5, r6));
            r15.drawRoundRect(this.rect, AndroidUtilities.dp(7.0f), AndroidUtilities.dp(7.0f), this.paint);
            this.textPaint.setColor(IosgramStatsSheet.textColor());
            CharSequence r8 = TextUtils.ellipsize(this.label, this.textPaint, r2 - AndroidUtilities.dp(16.0f), TextUtils.TruncateAt.END);
            r15.drawText(r8, 0, r8.length(), AndroidUtilities.dp(10.0f), (getHeight() / 2.0f) + AndroidUtilities.dp(5.0f), this.textPaint);
            this.countPaint.setColor(IosgramStatsCharts.labelColor());
            r15.drawText(r1, r0, (getHeight() / 2.0f) + AndroidUtilities.dp(5.0f), this.countPaint);
            return;
        L5:
            r6 = 0.18f;
            goto L6
        }
    }

    public static class SplitBar extends AnimatedChart {
        private final int a;
        private final int b;
        private final int colorA;
        private final int colorB;

        public SplitBar(Context r1, int r2, int r3, int r4, int r5) {
            super(r1);
            this.a = r2;
            this.b = r3;
            this.colorA = r4;
            this.colorB = r5;
        }

        @Override // android.view.View
        protected void onMeasure(int r2, int r3) {
            super.onMeasure(r2, View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(12.0f), 1073741824));
        }

        @Override // android.view.View
        protected void onDraw(Canvas r26) {
            float r2 = getHeight();
            float r3 = getWidth();
            float r5 = r2 / 2.0f;
            this.paint.setStyle(Paint.Style.FILL);
            this.paint.setColor(IosgramStatsCharts.trackColor());
            this.rect.set(0.0f, 0.0f, r3, r2);
            r26.drawRoundRect(this.rect, r5, r5, this.paint);
            int r6 = this.a;
            int r8 = this.b;
            int r9 = r6 + r8;
            if (r9 > 0) goto L5;
            return;
        L5:
            float r10 = (r6 * r3) / r9;
            if (r6 <= 0) goto L9;
            if (r8 <= 0) goto L9;
            float r7 = AndroidUtilities.dp(2.0f);
        L10:
            r26.save();
            r26.clipRect(0.0f, 0.0f, this.progress * r3, r2);
            if (this.a <= 0) goto L29;
            char r19 = 7;
            this.paint.setColor(this.colorA);
            Path r11 = new Path();
            char r21 = 6;
            this.rect.set(0.0f, 0.0f, Math.max(r10 - (r7 / 2.0f), r2), r2);
            RectF r12 = this.rect;
            if (this.b <= 0) goto L15;
            float r13 = AndroidUtilities.dp(2.0f);
        L16:
            char r20 = 5;
            if (this.b <= 0) goto L19;
            float r14 = AndroidUtilities.dp(2.0f);
        L20:
            char r22 = 4;
            if (this.b <= 0) goto L23;
            float r15 = AndroidUtilities.dp(2.0f);
        L24:
            char r23 = 3;
            if (this.b <= 0) goto L27;
            float r16 = AndroidUtilities.dp(2.0f);
        L28:
            char r24 = 2;
            r11.addRoundRect(r12, new float[]{r5, r5, r13, r14, r15, r16, r5, r5}, Path.Direction.CW);
            r26.drawPath(r11, this.paint);
        L31:
            if (this.b <= 0) goto L37;
            this.paint.setColor(this.colorB);
            Path r17 = new Path();
            this.rect.set(Math.min(r10 + (r7 / 2.0f), r3 - r2), 0.0f, r3, r2);
            if (this.a <= 0) goto L35;
            float r4 = AndroidUtilities.dp(2.0f);
        L36:
            RectF r18 = this.rect;
            float[] r25 = new float[8];
            r25[0] = r4;
            r25[1] = r4;
            r25[r24] = r5;
            r25[r23] = r5;
            r25[r22] = r5;
            r25[r20] = r5;
            r25[r21] = r4;
            r25[r19] = r4;
            r17.addRoundRect(r18, r25, Path.Direction.CW);
            r26.drawPath(r17, this.paint);
            goto L37
        L35:
            r4 = r5;
        L37:
            r26.restore();
            return;
        L27:
            r16 = r5;
            goto L28
        L23:
            r15 = r5;
            goto L24
        L19:
            r14 = r5;
            goto L20
        L15:
            r13 = r5;
            goto L16
        L29:
            r19 = 7;
            r20 = 5;
            r21 = 6;
            r22 = 4;
            r23 = 3;
            r24 = 2;
        L9:
            r7 = 0.0f;
            goto L10
        }
    }

    private IosgramStatsCharts() {
    }

    public static int labelColor() {
        if (IosgramStatsSheet.isDark() == false) goto L6;
        return -1712591883;
    L6:
        return -1724105661;
    }

    public static int gridColor() {
        if (IosgramStatsSheet.isDark() == false) goto L6;
        return 788529151;
    L6:
        return 524041283;
    }

    public static int trackColor() {
        if (IosgramStatsSheet.isDark() == false) goto L6;
        return 695629440;
    L6:
        return 343307904;
    }

    static {
        TOP_ROUND_PATH = new Path();
        TOP_ROUND_RADII = new float[8];
    }

    static void drawTopRounded(Canvas r2, RectF r3, float r4, Paint r5) {
        float r6 = Math.min(r4, r3.height());
        float[] r0 = TOP_ROUND_RADII;
        r0[3] = r6;
        r0[2] = r6;
        r0[1] = r6;
        r0[0] = r6;
        Path r7 = TOP_ROUND_PATH;
        r7.rewind();
        r7.addRoundRect(r3, r0, Path.Direction.CW);
        r2.drawPath(r7, r5);
    }

    static int niceStep(int r9) {
        double r1 = Math.max(1, r9) / 3.0f;
        double r5 = 10.0d;
        double r3 = Math.pow(10.0d, Math.floor(Math.log10(r1)));
        double r2 = r1 / r3;
        double r7 = 1.0d;
        if (r2 <= 1.0d) goto L10;
        r7 = 2.0d;
        if (r2 <= 2.0d) goto L10;
        r7 = 2.5d;
        if (r2 <= 2.5d) goto L10;
        r7 = 5.0d;
        if (r2 <= 5.0d) goto L10;
    L12:
        return Math.max(1, (int) Math.round(r5 * r3));
    L10:
        r5 = r7;
        goto L12
    }

    static String formatShort(int r2) {
        if (r2 < 1000000) goto L11;
        StringBuilder r0 = new StringBuilder();
        r0.append(trim(r2 / 1000000.0f));
        if (IosgramConfig.isRussian() == false) goto L7;
        String r3 = " млн";
    L8:
        r0.append(r3);
        return r0.toString();
    L7:
        r3 = "M";
        goto L8
    L11:
        if (r2 < 1000) goto L19;
        StringBuilder r1 = new StringBuilder();
        r1.append(trim(r2 / 1000.0f));
        if (IosgramConfig.isRussian() == false) goto L15;
        String r4 = " тыс.";
    L16:
        r1.append(r4);
        return r1.toString();
    L15:
        r4 = "K";
        goto L16
    L19:
        return String.valueOf(r2);
    }

    private static String trim(float r3) {
        if (r3 >= 10.0f) goto L13;
        if (Math.abs(r3 - Math.round(r3)) < 0.05f) goto L13;
        String r4 = String.format(Locale.US, "%.1f", new Object[]{Float.valueOf(r3)});
        if (IosgramConfig.isRussian() == false) goto L9;
        char r0 = ',';
    L11:
        return r4.replace('.', r0);
    L9:
        r0 = '.';
    L13:
        return String.valueOf(Math.round(r3));
    }
}
