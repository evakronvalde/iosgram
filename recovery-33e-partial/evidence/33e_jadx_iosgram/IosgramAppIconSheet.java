package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramAppIconSheet extends IosgramSheet {
    private int bg;
    private final TextView caption;
    private boolean editingGlyph;
    private int glyph;
    private final Grid grid;
    private final Utilities.Callback<Boolean> onApplied;
    private boolean pending;
    private final Preview preview;

    private static final class AndroidUtilitiesShake {
        private AndroidUtilitiesShake() {
        }

        static void shake(View r1) {
            AndroidUtilities.shakeViewSpring(r1, 3.0f);
            r1.performHapticFeedback(0);
        }
    }

    private class Grid extends View {
        private static final int COLS = 5;
        private final Paint p;
        private int pressed;
        final /* synthetic */ IosgramAppIconSheet this$0;

        private float lum(int r3) {
            return (((((r3 >> 16) & 255) * 0.299f) + (((r3 >> 8) & 255) * 0.587f)) + ((r3 & 255) * 0.114f)) / 255.0f;
        }

        Grid(IosgramAppIconSheet r1, Context r2) {
            this.this$0 = r1;
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.p = r3;
            this.pressed = -1;
        }

        private int rows() {
            return (IosgramAppIcon.count() + 4) / 5;
        }

        @Override // android.view.View
        protected void onMeasure(int r2, int r3) {
            setMeasuredDimension(View.MeasureSpec.getSize(r2), rows() * AndroidUtilities.dp(58.0f));
        }

        @Override // android.view.View
        protected void onDraw(Canvas r17) {
            float r7 = getWidth() / 5.0f;
            float r8 = AndroidUtilities.dp(58.0f);
            boolean r2 = IosgramAppIconSheet.m3690$$Nest$fgeteditingGlyph(this.this$0);
            IosgramAppIconSheet r3 = this.this$0;
            if (r2 == false) goto L5;
            int r4 = IosgramAppIconSheet.m3691$$Nest$fgetglyph(r3);
        L6:
            int r9 = r4;
            boolean r5 = IosgramAppIconSheet.m3690$$Nest$fgeteditingGlyph(this.this$0);
            IosgramAppIconSheet r6 = this.this$0;
            if (r5 == false) goto L9;
            int r10 = IosgramAppIconSheet.m3689$$Nest$fgetbg(r6);
        L10:
            int r11 = r10;
            int r12 = 0;
        L12:
            if (r12 >= IosgramAppIcon.count()) goto L44;
            float r13 = ((r12 % 5) + 0.5f) * r7;
            float r14 = ((r12 / 5) + 0.5f) * r8;
            int r15 = IosgramAppIcon.color(r12);
            float r16 = AndroidUtilities.dp(19.0f);
            if (this.pressed != r12) goto L16;
            float r18 = 0.92f;
        L17:
            float r19 = r16 * r18;
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(r15);
            Paint r20 = this.p;
            if (r12 != r11) goto L20;
            int r110 = 70;
        L21:
            r20.setAlpha(r110);
            Paint r21 = this.p;
            if (r12 != r9) goto L24;
            r21.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(2.5f));
            this.p.setColor(lightOrDark(r15));
            r17.drawCircle(r13, r14, AndroidUtilities.dp(22.0f), this.p);
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(r15);
            r17.drawCircle(r13, r14, AndroidUtilities.dp(16.0f), this.p);
        L25:
            float r22 = lum(r15);
            if (r22 <= 0.9f) goto L30;
            if (IosgramSheet.dark() == true) goto L30;
        L33:
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(1.0f));
            Paint r23 = this.p;
            if (IosgramSheet.dark() == false) goto L36;
            int r24 = 872415231;
        L37:
            r23.setColor(r24);
            if (r12 != r9) goto L40;
            r19 = AndroidUtilities.dp(16.0f);
        L40:
            r17.drawCircle(r13, r14, r19, this.p);
        L41:
            if (r12 != r11) goto L43;
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(2.0f));
            this.p.setColor(IosgramSheet.secondaryText());
            r17.drawLine(r13 - AndroidUtilities.dp(11.0f), AndroidUtilities.dp(11.0f) + r14, r13 + AndroidUtilities.dp(11.0f), r14 - AndroidUtilities.dp(11.0f), this.p);
        L43:
            r12 = r12 + 1;
            goto L12
        L36:
            r24 = 570425344;
        L30:
            if (r22 >= 0.08f) goto L41;
            if (IosgramSheet.dark() == false) goto L41;
        L24:
            r17.drawCircle(r13, r14, r19, r21);
            goto L25
        L20:
            r110 = 255;
            goto L21
        L16:
            r18 = 1.0f;
            goto L17
        L44:
            return;
        L9:
            r10 = IosgramAppIconSheet.m3691$$Nest$fgetglyph(r6);
            goto L10
        L5:
            r4 = IosgramAppIconSheet.m3689$$Nest$fgetbg(r3);
            goto L6
        }

        private int lightOrDark(int r2) {
            float r1 = lum(r2);
            if (IosgramSheet.dark() == false) goto L7;
            if (r1 >= 0.12f) goto L7;
        L11:
            return IosColors.accent();
        L7:
            if (IosgramSheet.dark() == false) goto L9;
        L12:
            return r2;
        L9:
            if (r1 <= 0.88f) goto L12;
            goto L12
        }

        private int hit(float r2, float r3) {
            int r1 = (int) (r2 / (getWidth() / 5.0f));
            int r4 = (((int) (r3 / AndroidUtilities.dp(58.0f))) * 5) + r1;
            if (r1 < 0) goto L9;
            if (r1 >= 5) goto L11;
            if (r4 >= 0) goto L7;
            return -1;
        L7:
            if (r4 >= IosgramAppIcon.count()) goto L13;
            return r4;
        L13:
            return -1;
        L11:
            return -1;
        L9:
            return -1;
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r7) {
            int r0 = r7.getAction();
            if (r0 != 0) goto L5;
            this.pressed = hit(r7.getX(), r7.getY());
            invalidate();
            return true;
        L5:
            if (r0 == 1) goto L10;
            if (r0 == 3) goto L8;
            return true;
        L8:
            this.pressed = -1;
            invalidate();
            return true;
        L10:
            int r8 = hit(r7.getX(), r7.getY());
            this.pressed = -1;
            if (r8 < 0) goto L41;
            boolean r1 = IosgramAppIconSheet.m3690$$Nest$fgeteditingGlyph(this.this$0);
            IosgramAppIconSheet r2 = this.this$0;
            if (r1 == false) goto L15;
            int r3 = IosgramAppIconSheet.m3689$$Nest$fgetbg(r2);
        L16:
            if (r8 == r3) goto L41;
            boolean r4 = IosgramAppIconSheet.m3690$$Nest$fgeteditingGlyph(this.this$0);
            IosgramAppIconSheet r5 = this.this$0;
            String r6 = "white";
            if (r4 == false) goto L28;
            IosgramAppIconSheet.m3694$$Nest$fputglyph(r5, r8);
            String r9 = IosgramAppIcon.key(IosgramAppIconSheet.m3691$$Nest$fgetglyph(this.this$0));
            String r10 = IosgramAppIcon.key(IosgramAppIconSheet.m3689$$Nest$fgetbg(this.this$0));
            if ("black".equals(r9) == false) goto L22;
        L40:
            performHapticFeedback(3);
            IosgramAppIconSheet.m3692$$Nest$fgetpreview(this.this$0).invalidate();
            IosgramAppIconSheet.m3695$$Nest$mmarkPending(this.this$0);
            IosgramAppIconSheet.m3696$$Nest$mupdateCaption(this.this$0);
        L43:
            invalidate();
            return true;
        L22:
            if ("white".equals(r9) == true) goto L40;
            if ("black".equals(r10) == true) goto L40;
            if ("white".equals(r10) == true) goto L40;
            IosgramAppIconSheet.m3693$$Nest$fputbg(this.this$0, IosgramAppIcon.indexOf("black"));
            goto L40
        L28:
            IosgramAppIconSheet.m3693$$Nest$fputbg(r5, r8);
            String r11 = IosgramAppIcon.key(IosgramAppIconSheet.m3691$$Nest$fgetglyph(this.this$0));
            String r12 = IosgramAppIcon.key(IosgramAppIconSheet.m3689$$Nest$fgetbg(this.this$0));
            if ("black".equals(r11) == true) goto L40;
            if ("white".equals(r11) == true) goto L40;
            if ("black".equals(r12) == true) goto L40;
            if ("white".equals(r12) == true) goto L40;
            IosgramAppIconSheet r13 = this.this$0;
            if ("silver".equals(r12) == false) goto L39;
            r6 = "black";
        L39:
            IosgramAppIconSheet.m3694$$Nest$fputglyph(r13, IosgramAppIcon.indexOf(r6));
            goto L40
        L15:
            r3 = IosgramAppIconSheet.m3691$$Nest$fgetglyph(r2);
        L41:
            if (r8 < 0) goto L43;
            AndroidUtilitiesShake.shake(this);
            goto L43
        }
    }

    private class Preview extends View {
        private final RectF r;
        private final Paint text;
        final /* synthetic */ IosgramAppIconSheet this$0;

        Preview(IosgramAppIconSheet r1, Context r2) {
            this.this$0 = r1;
            super(r2);
            this.r = new RectF();
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.text = r3;
        }

        @Override // android.view.View
        protected void onDraw(Canvas r8) {
            float r0 = AndroidUtilities.dp(120.0f);
            float r1 = (getWidth() - r0) / 2.0f;
            this.r.set(r1, AndroidUtilities.dp(8.0f), r1 + r0, AndroidUtilities.dp(8.0f) + r0);
            IosgramAppIcon.draw(r8, this.r, IosgramAppIcon.color(IosgramAppIconSheet.m3689$$Nest$fgetbg(this.this$0)), IosgramAppIcon.color(IosgramAppIconSheet.m3691$$Nest$fgetglyph(this.this$0)));
            IosFonts.paintSetTypeface(this.text, IosFonts.medium());
            IosFonts.paintSetTextSize(this.text, AndroidUtilities.dp(14.0f));
            this.text.setColor(IosgramSheet.textColor());
            r8.drawText("iOSgram", (getWidth() - this.text.measureText("iOSgram")) / 2.0f, this.r.bottom + AndroidUtilities.dp(26.0f), this.text);
        }
    }

    /* JADX INFO: renamed from: $r8$lambda$-fCDIH1lp3WAjRM7QEp87aM-L-8, reason: not valid java name */
    public static /* synthetic */ void m3687$r8$lambda$fCDIH1lp3WAjRM7QEp87aML8(IosgramAppIconSheet r0, View r1) {
        r0.lambda$new$1(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$P-q4uUM6DodiVfYGwA2U--jCHUo, reason: not valid java name */
    public static /* synthetic */ void m3688$r8$lambda$Pq4uUM6DodiVfYGwA2UjCHUo(IosgramAppIconSheet r0) {
        r0.lambda$apply$2();
    }

    public static /* synthetic */ void $r8$lambda$t6Tr9yK99PWg1TZdaJhtuQ68O5w(IosgramAppIconSheet r0, Integer r1) {
        r0.lambda$new$0(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetbg, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3689$$Nest$fgetbg(IosgramAppIconSheet r0) {
        return r0.bg;
    }

    /* JADX INFO: renamed from: -$$Nest$fgeteditingGlyph, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3690$$Nest$fgeteditingGlyph(IosgramAppIconSheet r0) {
        return r0.editingGlyph;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetglyph, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3691$$Nest$fgetglyph(IosgramAppIconSheet r0) {
        return r0.glyph;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetpreview, reason: not valid java name */
    static /* bridge */ /* synthetic */ Preview m3692$$Nest$fgetpreview(IosgramAppIconSheet r0) {
        return r0.preview;
    }

    /* JADX INFO: renamed from: -$$Nest$fputbg, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3693$$Nest$fputbg(IosgramAppIconSheet r0, int r1) {
        r0.bg = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$fputglyph, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3694$$Nest$fputglyph(IosgramAppIconSheet r0, int r1) {
        r0.glyph = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$mmarkPending, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3695$$Nest$mmarkPending(IosgramAppIconSheet r0) {
        r0.markPending();
    }

    /* JADX INFO: renamed from: -$$Nest$mupdateCaption, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3696$$Nest$mupdateCaption(IosgramAppIconSheet r0) {
        r0.updateCaption();
    }

    public IosgramAppIconSheet(Context r11, Utilities.Callback<Boolean> r12) {
        super(r11, IosgramConfig.t("Свои цвета", "Custom Colors"));
        this.editingGlyph = true;
        this.onApplied = r12;
        if (IosgramAppIcon.mode() != 2) goto L5;
        boolean r13 = true;
    L6:
        if (r13 == false) goto L8;
        String r1 = IosgramAppIcon.currentBg();
    L9:
        this.bg = IosgramAppIcon.indexOf(r1);
        if (r13 == false) goto L12;
        String r2 = IosgramAppIcon.currentGlyph();
    L13:
        int r3 = IosgramAppIcon.indexOf(r2);
        this.glyph = r3;
        int r4 = this.bg;
        if (r4 != r3) goto L19;
        String r5 = "white";
        if (r4 != IosgramAppIcon.indexOf("white")) goto L18;
        r5 = "black";
    L18:
        this.glyph = IosgramAppIcon.indexOf(r5);
    L19:
        this.pending = !r13;
        Preview r14 = new Preview(this, r11);
        this.preview = r14;
        this.content.addView(r14, LayoutHelper.createLinear(-1, 168, 0.0f, 4.0f, 0.0f, 8.0f));
        this.content.addView(new IosgramSegmented(r11, new String[]{IosgramConfig.t("Значок", "Glyph"), IosgramConfig.t("Фон", "Background")}, 0, new IosgramAppIconSheet$$ExternalSyntheticLambda2(this)), LayoutHelper.createLinear(-1, 32, 16.0f, 0.0f, 16.0f, 14.0f));
        FrameLayout r15 = new FrameLayout(r11);
        GradientDrawable r6 = new GradientDrawable();
        r6.setCornerRadius(AndroidUtilities.dp(26.0f));
        r6.setColor(cardColor());
        r15.setBackground(r6);
        Grid r7 = new Grid(this, r11);
        this.grid = r7;
        r15.addView(r7, LayoutHelper.createFrame(-1, -2.0f, 48, 10.0f, 12.0f, 10.0f, 12.0f));
        this.content.addView(r15, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 0.0f));
        TextView r16 = new TextView(r11);
        this.caption = r16;
        IosFonts.textViewSetTypeface(r16, IosFonts.regular());
        IosFonts.textViewSetTextSize(r16, 1, 13.0f);
        r16.setTextColor(secondaryText());
        r16.setPadding(AndroidUtilities.dp(32.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(32.0f), 0);
        this.content.addView(r16, LayoutHelper.createLinear(-1, -2));
        updateCaption();
        ButtonWithCounterView r17 = new ButtonWithCounterView(r11, null);
        r17.setText(IosgramConfig.t("Готово", "Done"), false);
        r17.setRoundRadius(25);
        r17.setOnClickListener(new IosgramAppIconSheet$$ExternalSyntheticLambda3(this));
        this.content.addView(r17, LayoutHelper.createLinear(-1, 50, 16.0f, 18.0f, 16.0f, 14.0f));
        return;
    L12:
        r2 = IosgramAppIcon.customGlyph();
        goto L13
    L8:
        r1 = IosgramAppIcon.customBg();
        goto L9
    L5:
        r13 = false;
        goto L6
    }

    private /* synthetic */ void lambda$new$0(Integer r1) {
        if (r1.intValue() != 0) goto L5;
        boolean r2 = true;
    L6:
        this.editingGlyph = r2;
        this.grid.invalidate();
        updateCaption();
        return;
    L5:
        r2 = false;
        goto L6
    }

    private /* synthetic */ void lambda$new$1(View r1) {
        apply();
    }

    private void updateCaption() {
        this.caption.setText(IosgramConfig.t("Значок — ", "Glyph — ") + IosgramAppIcon.colorName(this.glyph).toLowerCase() + IosgramConfig.t(", фон — ", ", background — ") + IosgramAppIcon.colorName(this.bg).toLowerCase() + IosgramConfig.t(". Иконка меняется на рабочем столе и в списке приложений.", ". The icon changes on the home screen and in the app list."));
    }

    private void markPending() {
        this.pending = true;
    }

    private void apply() {
        if (IosgramAppIcon.mode() != 2) goto L5;
        boolean r0 = true;
    L7:
        if (this.pending == false) goto L15;
        if (r0 == true) goto L10;
    L13:
        confirmRestart(getContext(), new IosgramAppIconSheet$$ExternalSyntheticLambda1(this));
        return;
    L10:
        if (IosgramAppIcon.key(this.bg).equals(IosgramAppIcon.currentBg()) == false) goto L13;
        if (IosgramAppIcon.key(this.glyph).equals(IosgramAppIcon.currentGlyph()) == false) goto L13;
    L15:
        dismiss();
        return;
    L5:
        r0 = false;
        goto L7
    }

    private /* synthetic */ void lambda$apply$2() {
        this.pending = false;
        boolean r0 = IosgramAppIcon.apply(IosgramAppIcon.key(this.bg), IosgramAppIcon.key(this.glyph));
        dismiss();
        Utilities.Callback<Boolean> r2 = this.onApplied;
        if (r2 == null) goto L6;
        r2.run(Boolean.valueOf(r0));
        return;
    }

    public static void confirmRestart(Context r2, final Runnable r3) {
        AlertDialog.Builder r0 = new AlertDialog.Builder(r2);
        r0.setTitle(IosgramConfig.t("Сменить иконку?", "Change the Icon?"));
        r0.setMessage(IosgramConfig.t("Чтобы применить новую иконку, приложение перезапустится.", "The app will restart to apply the new icon."));
        r0.setPositiveButton(IosgramConfig.t("Сменить", "Change"), new IosgramAppIconSheet$$ExternalSyntheticLambda0(r3));
        r0.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
        r0.show();
    }

    static /* synthetic */ void lambda$confirmRestart$3(Runnable r0, AlertDialog r1, int r2) {
        r0.run();
    }
}
