package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramAlertCheck extends LinearLayout {
    private final CheckView check;
    private boolean checked;
    private final TextView label;

    private static final class CheckView extends View {
        private final Paint fill;
        private float from;
        private final Path path;
        float progress;
        private final Paint ring;
        private long start;
        private final Paint tick;
        private float to;

        CheckView(Context r3) {
            super(r3);
            Paint r4 = new Paint(1);
            IosFonts.onNewPaint(r4);
            this.fill = r4;
            Paint r5 = new Paint(1);
            IosFonts.onNewPaint(r5);
            this.ring = r5;
            Paint r1 = new Paint(1);
            IosFonts.onNewPaint(r1);
            this.tick = r1;
            this.path = new Path();
            r5.setStyle(Paint.Style.STROKE);
            r5.setStrokeWidth(AndroidUtilities.dp(1.5f));
            r1.setStyle(Paint.Style.STROKE);
            r1.setStrokeWidth(AndroidUtilities.dp(2.0f));
            r1.setStrokeCap(Paint.Cap.ROUND);
            r1.setStrokeJoin(Paint.Join.ROUND);
            r1.setColor(-1);
        }

        void animateTo(float r1, boolean r2) {
            if (r2 == true) goto L4;
            this.to = r1;
            this.progress = r1;
            this.start = 0;
        L5:
            invalidate();
            return;
        L4:
            this.from = this.progress;
            this.to = r1;
            this.start = System.currentTimeMillis();
            goto L5
        }

        @Override // android.view.View
        protected void onDraw(Canvas r9) {
            if (this.start == 0) goto L8;
            float r0 = Math.min(1.0f, (System.currentTimeMillis() - this.start) / 180.0f);
            float r4 = this.from;
            this.progress = r4 + ((this.to - r4) * CubicBezierInterpolator.EASE_OUT.getInterpolation(r0));
            if (r0 >= 1.0f) goto L7;
            invalidate();
            goto L8
        L7:
            this.start = 0;
        L8:
            float r1 = getWidth() / 2.0f;
            float r3 = getHeight() / 2.0f;
            float r5 = (Math.min(getWidth(), getHeight()) / 2.0f) - AndroidUtilities.dp(1.0f);
            boolean r6 = Theme.isCurrentThemeDark();
            Paint r7 = this.ring;
            if (r6 == false) goto L11;
            int r8 = 1726737397;
        L12:
            r7.setColor(r8);
            Paint r10 = this.ring;
            r10.setAlpha((int) (r10.getAlpha() * (1.0f - this.progress)));
            r9.drawCircle(r1, r3, r5 - (this.ring.getStrokeWidth() / 2.0f), this.ring);
            if (this.progress <= 0.0f) goto L16;
            this.fill.setColor(IosColors.accent());
            r9.drawCircle(r1, r3, r5 * ((this.progress * 0.4f) + 0.6f), this.fill);
            this.tick.setAlpha((int) (this.progress * 255.0f));
            this.path.reset();
            this.path.moveTo(r1 - AndroidUtilities.dp(4.5f), AndroidUtilities.dp(0.2f) + r3);
            this.path.lineTo(r1 - AndroidUtilities.dp(1.3f), AndroidUtilities.dp(3.3f) + r3);
            this.path.lineTo(r1 + AndroidUtilities.dp(4.8f), r3 - AndroidUtilities.dp(3.2f));
            r9.drawPath(this.path, this.tick);
            return;
        L16:
            return;
        L11:
            r8 = 1295793219;
            goto L12
        }
    }

    public interface OnToggle {
        void onToggle(boolean r1);
    }

    public static /* synthetic */ void $r8$lambda$4gbPC4fkwZ2B7jIKEB3ltPM5gRY(IosgramAlertCheck r0, OnToggle r1, View r2) {
        r0.lambda$new$0(r1, r2);
    }

    public IosgramAlertCheck(Context r10, CharSequence r11, boolean r12, Theme.ResourcesProvider r13, final OnToggle r14) {
        super(r10);
        this.checked = r12;
        setOrientation(0);
        setGravity(17);
        setPadding(AndroidUtilities.dp(6.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(6.0f));
        CheckView r0 = new CheckView(r10);
        this.check = r0;
        if (r12 == false) goto L5;
        float r15 = 1.0f;
    L6:
        r0.progress = r15;
        addView(r0, LayoutHelper.createLinear(22, 22, 48, 0, 0, 10, 0));
        TextView r16 = new TextView(r10);
        this.label = r16;
        r16.setText(r11);
        IosFonts.textViewSetTextSize(r16, 1, 15.0f);
        IosFonts.textViewSetTypeface(r16, IosFonts.regular());
        r16.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, r13));
        r16.setGravity(8388627);
        addView(r16, LayoutHelper.createLinear(-2, -2, 1.0f, 16));
        setOnClickListener(new IosgramAlertCheck$$ExternalSyntheticLambda0(this, r14));
        return;
    L5:
        r15 = 0.0f;
        goto L6
    }

    private /* synthetic */ void lambda$new$0(OnToggle r2, View r3) {
        setChecked(!this.checked, true);
        if (r2 == null) goto L6;
        r2.onToggle(this.checked);
        return;
    }

    public void setChecked(boolean r1, boolean r2) {
        this.checked = r1;
        CheckView r0 = this.check;
        if (r1 == false) goto L5;
        float r3 = 1.0f;
    L6:
        r0.animateTo(r3, r2);
        return;
    L5:
        r3 = 0.0f;
        goto L6
    }

    public boolean isChecked() {
        return this.checked;
    }

    @Override // android.widget.LinearLayout, android.view.View
    protected void onMeasure(int r4, int r5) {
        LinearLayout.LayoutParams r0 = (LinearLayout.LayoutParams) this.label.getLayoutParams();
        r0.weight = 0.0f;
        super.onMeasure(r4, r5);
        int r1 = ((View.MeasureSpec.getSize(r4) - getPaddingLeft()) - getPaddingRight()) - AndroidUtilities.dp(32.0f);
        if (this.label.getMeasuredWidth() <= r1) goto L7;
        if (r1 <= 0) goto L8;
        r0.weight = 1.0f;
        super.onMeasure(r4, r5);
        return;
    L8:
        return;
    }
}
