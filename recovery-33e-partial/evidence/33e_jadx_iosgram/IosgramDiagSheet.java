package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramDiagSheet extends IosgramSheet {

    private static class LimitedFrame extends FrameLayout {
        private final int maxH;

        LimitedFrame(Context r1, View r2, int r3) {
            super(r1);
            this.maxH = r3;
            addView(r2, LayoutHelper.createFrame(-1, -2.0f));
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r2, int r3) {
            super.onMeasure(r2, View.MeasureSpec.makeMeasureSpec(this.maxH, Integer.MIN_VALUE));
        }
    }

    /* JADX INFO: renamed from: $r8$lambda$9BVxiLu0gipumnN3mhQ3NmW4-KQ, reason: not valid java name */
    public static /* synthetic */ void m3733$r8$lambda$9BVxiLu0gipumnN3mhQ3NmW4KQ(IosgramDiagSheet r0, Runnable r1) {
        r0.lambda$new$0(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$wk_-m15zQur3K85QC3jAXA4xwh4, reason: not valid java name */
    public static /* synthetic */ void m3734$r8$lambda$wk_m15zQur3K85QC3jAXA4xwh4(IosgramDiagSheet r0, Runnable r1) {
        r0.lambda$new$1(r1);
    }

    public IosgramDiagSheet(Context r24, CharSequence r25, String r26, final Runnable r27, final Runnable r28) {
        super(r24, r25);
        ScrollView r2 = new ScrollView(r24);
        r2.setVerticalScrollBarEnabled(false);
        LinearLayout r4 = new LinearLayout(r24);
        r4.setOrientation(1);
        r4.setPadding(0, 0, 0, AndroidUtilities.dp(24.0f));
        r2.addView(r4);
        StringBuilder r6 = new StringBuilder();
        if (r26 != null) goto L5;
        String r7 = "";
    L6:
        String[] r8 = r7.split("\n");
        int r9 = r8.length;
        int r10 = 0;
        boolean r12 = true;
        LinearLayout r11 = null;
    L8:
        if (r10 >= r9) goto L27;
        String r15 = r8[r10].trim();
        if (r15.isEmpty() == false) goto L12;
        r11 = null;
    L25:
        r10 = r10 + 1;
        goto L8
    L12:
        int r13 = r15.indexOf(": ");
        if (r13 <= 0) goto L22;
        if (r13 > 40) goto L22;
        if (r11 != null) goto L18;
        LinearLayout r5 = card(r24);
        r4.addView(r5, LayoutHelper.createLinear(-1, -2, 16.0f, 8.0f, 16.0f, 0.0f));
        r11 = r5;
        r12 = true;
    L18:
        if (r12 == true) goto L20;
        r11.addView(separator(r24), LayoutHelper.createLinear(-1, 1, 16.0f, 0.0f, 0.0f, 0.0f));
    L20:
        r11.addView(row(r24, r15.substring(0, r13), r15.substring(r13 + 2)), LayoutHelper.createLinear(-1, -2));
        r12 = false;
    L22:
        if (r6.length() <= 0) goto L24;
        r6.append('\n');
    L24:
        r6.append(r15);
        goto L25
    L27:
        if (r6.length() <= 0) goto L29;
        TextView r3 = new TextView(r24);
        IosFonts.textViewSetTypeface(r3, IosFonts.regular());
        IosFonts.textViewSetTextSize(r3, 1, 13.0f);
        r3.setTextColor(secondaryText());
        r3.setText(r6);
        r4.addView(r3, LayoutHelper.createLinear(-1, -2, 32.0f, 8.0f, 32.0f, 0.0f));
    L29:
        LinearLayout r14 = card(r24);
        r14.addView(button(r24, IosgramConfig.t("Скопировать отчёт", "Copy Report"), new IosgramDiagSheet$$ExternalSyntheticLambda0(this, r27)), LayoutHelper.createLinear(-1, 50));
        r14.addView(separator(r24), LayoutHelper.createLinear(-1, 1, 16.0f, 0.0f, 0.0f, 0.0f));
        r14.addView(button(r24, IosgramConfig.t("Поделиться отчётом", "Share Report"), new IosgramDiagSheet$$ExternalSyntheticLambda1(this, r28)), LayoutHelper.createLinear(-1, 50));
        r4.addView(r14, LayoutHelper.createLinear(-1, -2, 16.0f, 20.0f, 16.0f, 0.0f));
        this.content.addView(new LimitedFrame(r24, r2, (int) (AndroidUtilities.displaySize.y * 0.72f)), LayoutHelper.createLinear(-1, -2));
        return;
    L5:
        r7 = r26;
        goto L6
    }

    private /* synthetic */ void lambda$new$0(Runnable r1) {
        dismiss();
        if (r1 == null) goto L6;
        r1.run();
        return;
    }

    private /* synthetic */ void lambda$new$1(Runnable r1) {
        dismiss();
        if (r1 == null) goto L6;
        r1.run();
        return;
    }

    private static LinearLayout card(Context r2) {
        LinearLayout r0 = new LinearLayout(r2);
        r0.setOrientation(1);
        GradientDrawable r3 = new GradientDrawable();
        r3.setCornerRadius(AndroidUtilities.dp(26.0f));
        r3.setColor(cardColor());
        r0.setBackground(r3);
        return r0;
    }

    private static View separator(Context r1) {
        View r0 = new View(r1);
        if (dark() == false) goto L5;
        int r2 = 1549030488;
    L6:
        r0.setBackgroundColor(r2);
        return r0;
    L5:
        r2 = 1245461571;
        goto L6
    }

    private static View row(Context r16, String r17, String r18) {
        LinearLayout r2 = new LinearLayout(r16);
        r2.setOrientation(0);
        r2.setGravity(16);
        r2.setMinimumHeight(AndroidUtilities.dp(48.0f));
        r2.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(6.0f));
        TextView r5 = new TextView(r16);
        IosFonts.textViewSetTypeface(r5, IosFonts.regular());
        IosFonts.textViewSetTextSize(r5, 1, 17.0f);
        r5.setTextColor(textColor());
        r5.setSingleLine(true);
        r5.setText(r17);
        r2.addView(r5, LayoutHelper.createLinear(-2, -2, 0.0f, 16, 0, 0, 12, 0));
        TextView r6 = new TextView(r16);
        IosFonts.textViewSetTypeface(r6, IosFonts.regular());
        IosFonts.textViewSetTextSize(r6, 1, 15.0f);
        boolean r0 = r18.startsWith("✓");
        boolean r7 = r18.startsWith("✗");
        if (r0 == false) goto L5;
        int r1 = -13318311;
    L8:
        r6.setTextColor(r1);
        r6.setGravity(21);
        r6.setMaxLines(3);
        r6.setEllipsize(TextUtils.TruncateAt.END);
        r6.setText(r18);
        r6.setTextIsSelectable(true);
        r2.addView(r6, LayoutHelper.createLinear(0, -2, 1.0f, 16));
        return r2;
    L5:
        if (r7 == false) goto L7;
        r1 = -47814;
        goto L8
    L7:
        r1 = secondaryText();
        goto L8
    }

    private static View button(Context r3, String r4, final Runnable r5) {
        TextView r0 = new TextView(r3);
        IosFonts.textViewSetTypeface(r0, IosFonts.regular());
        IosFonts.textViewSetTextSize(r0, 1, 17.0f);
        r0.setTextColor(IosColors.accent());
        r0.setGravity(16);
        r0.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), 0);
        r0.setText(r4);
        if (dark() == false) goto L5;
        int r6 = 352321535;
    L6:
        r0.setBackground(Theme.createSelectorDrawable(r6, 2));
        r0.setOnClickListener(new IosgramDiagSheet$$ExternalSyntheticLambda2(r5));
        return r0;
    L5:
        r6 = 251658240;
        goto L6
    }

    static /* synthetic */ void lambda$button$2(Runnable r0, View r1) {
        r0.run();
    }
}
