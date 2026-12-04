package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramAccentCell extends HorizontalScrollView {
    private final boolean bubbles;
    private final BaseFragment fragment;
    private final boolean incoming;
    private final Row row;

    private class Row extends View {
        private final TextPaint label;
        private final Paint p;
        private int pressed;
        final /* synthetic */ IosgramAccentCell this$0;

        public static /* synthetic */ void $r8$lambda$k8ort10nem6aKcuKafBAG2zLhSw(IosgramAccentCell r0, int r1) {
            IosgramAccentCell.m3680$$Nest$mapply(r0, r1);
        }

        Row(IosgramAccentCell r1, Context r2) {
            this.this$0 = r1;
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.p = r3;
            TextPaint r4 = new TextPaint(1);
            IosFonts.onNewPaint(r4);
            this.label = r4;
            this.pressed = -1;
        }

        private float step() {
            return AndroidUtilities.dp(46.0f);
        }

        private int count() {
            return IosgramAccentCell.m3681$$Nest$mcolors(this.this$0).length + 1;
        }

        @Override // android.view.View
        protected void onMeasure(int r3, int r4) {
            if (this.this$0.getMeasuredWidth() <= 0) goto L5;
            int r5 = this.this$0.getMeasuredWidth();
        L6:
            setMeasuredDimension(Math.max((int) (((AndroidUtilities.dp(16.0f) << 1) + (step() * count())) - AndroidUtilities.dp(10.0f)), r5), AndroidUtilities.dp(84.0f));
            return;
        L5:
            r5 = View.MeasureSpec.getSize(r3);
            goto L6
        }

        private float startX() {
            return Math.max(AndroidUtilities.dp(16.0f), (getWidth() - ((step() * count()) - AndroidUtilities.dp(10.0f))) / 2.0f);
        }

        /* JADX WARN: Multi-variable type inference failed */
        /* JADX WARN: Type inference failed for: r6v40, types: [android.graphics.Paint] */
        /* JADX WARN: Type inference failed for: r7v11 */
        /* JADX WARN: Type inference failed for: r7v13 */
        /* JADX WARN: Type inference failed for: r7v2 */
        /* JADX WARN: Type inference failed for: r7v3 */
        /* JADX WARN: Type inference failed for: r8v0 */
        /* JADX WARN: Type inference failed for: r8v1, types: [android.graphics.Shader, float[]] */
        /* JADX WARN: Type inference failed for: r8v4 */
        @Override // android.view.View
        protected void onDraw(Canvas r42) {
            Canvas r1 = r42;
            int[] r7 = IosgramAccentCell.m3681$$Nest$mcolors(this.this$0);
            boolean r2 = IosgramAccentCell.m3678$$Nest$fgetbubbles(this.this$0);
            IosgramAccentCell r3 = this.this$0;
            ?? r8 = 0;
            if (r2 == false) goto L7;
            int[][] r4 = IosgramAccentCell.m3683$$Nest$mpairs(r3);
        L5:
            int[][] r9 = r4;
        L10:
            int r10 = 0;
            if (IosgramAccentCell.m3679$$Nest$fgetincoming(this.this$0) == false) goto L13;
            int r11 = IosgramAccent.inBubble2();
        L15:
            if (IosgramAccentCell.m3678$$Nest$fgetbubbles(this.this$0) == false) goto L17;
            int[] r12 = IosgramAccent.currentBubbles();
        L19:
            if (IosgramAccentCell.m3679$$Nest$fgetincoming(this.this$0) == false) goto L21;
            int r13 = IosgramAccent.inBubble();
        L22:
            int r14 = -16777216;
            if (IosgramAccentCell.m3679$$Nest$fgetincoming(this.this$0) == false) goto L28;
            if (r13 != 0) goto L26;
            int r5 = Theme.getColor(Theme.key_chat_inBubble);
        L31:
            int r6 = r5 | (-16777216);
            float r15 = AndroidUtilities.dp(53.0f);
            IosFonts.paintSetTextSize(this.label, AndroidUtilities.dp(13.0f));
            IosFonts.paintSetTypeface(this.label, IosFonts.regular());
            this.label.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            if (IosgramAccentCell.m3679$$Nest$fgetincoming(this.this$0) == false) goto L35;
            String r16 = IosgramConfig.t("ЦВЕТ ВХОДЯЩИХ (A — ЦВЕТ ТЕМЫ)", "INCOMING COLOR (A — THEME COLOR)");
        L38:
            r1.drawText(r16, AndroidUtilities.dp(20.0f) + this.this$0.getScrollX(), AndroidUtilities.dp(22.0f), this.label);
            int r17 = 0;
            int r18 = 0;
        L40:
            if (r17 > r7.length) goto L140;
            float r19 = (startX() + (step() * r17)) + AndroidUtilities.dp(18.0f);
            if (this.pressed != r17) goto L44;
            float r20 = 0.9f;
        L46:
            if (r17 != r7.length) goto L56;
            int r110 = r10;
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(3.5f));
            int r111 = r14;
            this.p.setShader(new SweepGradient(r19, r15, new int[]{-50384, -27392, -13312, -13318311, -16726082, -16745729, -5287202, -53931, -50384}, r8));
            r1.drawCircle(r19, r15, AndroidUtilities.dp(16.0f) * r20, this.p);
            this.p.setShader(r8);
            this.p.setStyle(Paint.Style.FILL);
            Paint r21 = this.p;
            if (r18 == 0) goto L50;
            int r112 = r110;
        L51:
            r21.setColor(r112);
            if (r18 != 0) goto L54;
            r1.drawCircle(r19, r15, AndroidUtilities.dp(10.5f) * r20, this.p);
            int r113 = r17;
        L55:
            r7 = r7;
            ?? r22 = r8;
        L139:
            r17 = r113 + 1;
            r8 = r22;
            r15 = r15;
            r10 = r110;
            r14 = r111;
            r7 = r7;
            goto L40
        L54:
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(2.0f));
            this.p.setStrokeCap(Paint.Cap.ROUND);
            this.p.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            r113 = r17;
            r1.drawLine(r19 - AndroidUtilities.dp(6.0f), r15, AndroidUtilities.dp(6.0f) + r19, r15, this.p);
            r1 = r42;
            r1.drawLine(r19, r15 - AndroidUtilities.dp(6.0f), r19, r15 + AndroidUtilities.dp(6.0f), this.p);
            this.p.setStyle(Paint.Style.FILL);
            goto L55
        L50:
            r112 = r6;
            goto L51
        L56:
            r110 = r10;
            r111 = r14;
            r113 = r17;
            r15 = r15;
            int r23 = r7[r113];
            if (IosgramAccentCell.m3679$$Nest$fgetincoming(this.this$0) == false) goto L70;
            if (r23 != 0) goto L63;
            if (r13 != 0) goto L61;
            int r24 = 1;
        L62:
            int r25 = 1;
        L86:
            r18 = r18 | r24;
            float r26 = 5.0f;
            float r27 = 11.0f;
            if (IosgramAccentCell.m3679$$Nest$fgetincoming(this.this$0) == false) goto L115;
            if (r23 != 0) goto L90;
            int r28 = Theme.getColor(Theme.key_chat_inBubble) | r111;
        L91:
            float r29 = r20;
            if (r24 == 0) goto L95;
            int r30 = IosColors.accent();
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(2.5f));
            this.p.setColor(r30);
            r1.drawCircle(r19, r15, AndroidUtilities.dp(16.5f) * r29, this.p);
        L95:
            this.p.setStyle(Paint.Style.FILL);
            this.p.setColor(r28);
            if (r9[r113][r25] == 0) goto L98;
            Paint r31 = this.p;
            float r33 = r19 - AndroidUtilities.dp(12.0f);
            float r34 = r15 - AndroidUtilities.dp(12.0f);
            float r35 = r19 + AndroidUtilities.dp(12.0f);
            float r36 = r15 + AndroidUtilities.dp(12.0f);
            int[] r32 = r9[r113];
            r31.setShader(new LinearGradient(r33, r34, r35, r36, r32[r110], r32[r25], Shader.TileMode.CLAMP));
        L98:
            if (r24 == 0) goto L100;
            int r37 = AndroidUtilities.dp(11.5f);
        L101:
            float r38 = r37 * r29;
            r1.drawCircle(r19, r15, r38, this.p);
            this.p.setShader(null);
            this.p.setStyle(Paint.Style.STROKE);
            int r39 = r28;
            this.p.setStrokeWidth(Math.max(r25, AndroidUtilities.dp(0.66f)));
            this.p.setColor(864059520);
            r1.drawCircle(r19, r15, r38, this.p);
            this.p.setStyle(Paint.Style.FILL);
            if (r23 != 0) goto L114;
            TextPaint r40 = this.label;
            if (r24 != 0) goto L106;
            r27 = 14.0f;
        L106:
            IosFonts.paintSetTextSize(r40, AndroidUtilities.dp(r27));
            IosFonts.paintSetTypeface(this.label, IosFonts.semibold());
            TextPaint r41 = this.label;
            if (AndroidUtilities.computePerceivedBrightness(r39) <= 0.6f) goto L109;
            int r43 = r111;
        L110:
            r41.setColor(r43);
            float r44 = r19 - (this.label.measureText("A") / 2.0f);
            if (r24 == 0) goto L113;
            r26 = 4.0f;
        L113:
            r1.drawText("A", r44, r15 + AndroidUtilities.dp(r26), this.label);
            goto L114
        L109:
            r43 = -1;
        L114:
            r22 = 0;
            goto L139
        L100:
            r37 = AndroidUtilities.dp(17.0f);
            goto L101
        L90:
            r28 = r23;
            goto L91
        L115:
            float r210 = r20;
            int r310 = r24;
            r7 = r7;
            if (IosgramAccentCell.m3678$$Nest$fgetbubbles(this.this$0) == false) goto L129;
            if (r23 != 0) goto L129;
            this.p.setColor(IosgramAccent.current() | r111);
            this.p.setStyle(Paint.Style.FILL);
            if (r310 == 0) goto L121;
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(2.5f));
            r1.drawCircle(r19, r15, AndroidUtilities.dp(16.5f) * r210, this.p);
            this.p.setStyle(Paint.Style.FILL);
            int r45 = AndroidUtilities.dp(11.5f);
        L122:
            r1.drawCircle(r19, r15, r45 * r210, this.p);
            TextPaint r46 = this.label;
            if (r310 != 0) goto L125;
            r27 = 14.0f;
        L125:
            IosFonts.paintSetTextSize(r46, AndroidUtilities.dp(r27));
            IosFonts.paintSetTypeface(this.label, IosFonts.semibold());
            this.label.setColor(-1);
            float r47 = r19 - (this.label.measureText("A") / 2.0f);
            if (r310 == 0) goto L128;
            r26 = 4.0f;
        L128:
            r1.drawText("A", r47, r15 + AndroidUtilities.dp(r26), this.label);
            goto L114
        L121:
            r45 = AndroidUtilities.dp(17.0f);
        L129:
            this.p.setColor(r23);
            if (IosgramAccentCell.m3678$$Nest$fgetbubbles(this.this$0) == true) goto L132;
        L134:
            Paint r48 = this.p;
            if (r310 == 0) goto L137;
            r48.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(2.5f));
            r1.drawCircle(r19, r15, AndroidUtilities.dp(16.5f) * r210, this.p);
            this.p.setStyle(Paint.Style.FILL);
            r1.drawCircle(r19, r15, AndroidUtilities.dp(11.5f) * r210, this.p);
        L138:
            r22 = 0;
            this.p.setShader(null);
            goto L139
        L137:
            r48.setStyle(Paint.Style.FILL);
            r1.drawCircle(r19, r15, AndroidUtilities.dp(17.0f) * r210, this.p);
            goto L138
        L132:
            if (r9[r113][1] == 0) goto L134;
            Paint r49 = this.p;
            float r311 = r19 - AndroidUtilities.dp(12.0f);
            float r312 = r15 - AndroidUtilities.dp(12.0f);
            float r313 = r19 + AndroidUtilities.dp(12.0f);
            float r314 = r15 + AndroidUtilities.dp(12.0f);
            int[] r50 = r9[r113];
            r49.setShader(new LinearGradient(r311, r312, r313, r314, r50[r110], r50[1], Shader.TileMode.CLAMP));
            goto L134
        L61:
            r24 = r110;
            goto L62
        L63:
            if (r13 == 0) goto L69;
            r25 = 1;
            if ((r23 | r111) == (r13 | r111)) goto L67;
        L85:
            r24 = r110;
            goto L86
        L67:
            if (r9[r113][1] != r11) goto L85;
        L84:
            r24 = r25;
            goto L86
        L69:
            r25 = 1;
            goto L85
        L70:
            r25 = 1;
            if (IosgramAccentCell.m3678$$Nest$fgetbubbles(this.this$0) == false) goto L83;
            int[] r51 = r9[r113];
            int r52 = r51[r110];
            if (r52 != 0) goto L78;
            if (r12[r110] != 0) goto L85;
        L78:
            if ((r52 | r111) != (r12[r110] | r111)) goto L85;
            if (r51[1] != r12[1]) goto L85;
        L83:
            if ((r23 | r111) != r6) goto L85;
        L44:
            r20 = 1.0f;
            goto L46
        L140:
            return;
        L35:
            if (IosgramAccentCell.m3678$$Nest$fgetbubbles(this.this$0) == false) goto L37;
            r16 = IosgramConfig.t("ЦВЕТ СООБЩЕНИЙ (A — КАК АКЦЕНТ)", "MESSAGE COLOR (A — SAME AS ACCENT)");
            goto L38
        L37:
            r16 = IosgramConfig.t("АКЦЕНТНЫЙ ЦВЕТ", "ACCENT COLOR");
            goto L38
        L26:
            r5 = r13;
            goto L31
        L28:
            if (IosgramAccentCell.m3678$$Nest$fgetbubbles(this.this$0) == false) goto L30;
            r5 = r12[0];
            goto L31
        L30:
            r5 = IosgramAccent.current();
            goto L31
        L21:
            r13 = 0;
            goto L22
        L17:
            r12 = null;
            goto L19
        L13:
            r11 = 0;
            goto L15
        L7:
            if (IosgramAccentCell.m3679$$Nest$fgetincoming(r3) == false) goto L9;
            r4 = IosgramAccentCell.m3682$$Nest$minPairs(this.this$0);
            goto L5
        L9:
            r9 = null;
            goto L10
        }

        private int hit(float r4) {
            int r0 = (int) (((r4 - startX()) + AndroidUtilities.dp(5.0f)) / step());
            if (r4 < (startX() - AndroidUtilities.dp(5.0f))) goto L8;
            if (r0 >= 0) goto L6;
            return -1;
        L6:
            if (r0 >= count()) goto L11;
            return r0;
        L11:
            return -1;
        L8:
            return -1;
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r5) {
            int r0 = r5.getAction();
            if (r0 != 0) goto L5;
            this.pressed = hit(r5.getX());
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
            int r6 = hit(r5.getX());
            this.pressed = -1;
            invalidate();
            if (r6 < 0) goto L13;
            performHapticFeedback(3);
            click(r6);
        L13:
            return true;
        }

        private void click(int r5) {
            boolean r0 = IosgramAccentCell.m3679$$Nest$fgetincoming(this.this$0);
            IosgramAccentCell r1 = this.this$0;
            if (r0 == false) goto L10;
            int[][] r2 = IosgramAccentCell.m3682$$Nest$minPairs(r1);
            if (r5 >= r2.length) goto L8;
            int[] r6 = r2[r5];
            IosgramAccent.setInBubble(r6[0], r6[1], false);
            this.this$0.invalidate();
            return;
        L8:
            IosgramAccentCell.m3685$$Nest$mshowIncomingPicker(this.this$0);
            return;
        L10:
            boolean r3 = IosgramAccentCell.m3678$$Nest$fgetbubbles(r1);
            IosgramAccentCell r4 = this.this$0;
            if (r3 == false) goto L18;
            int[][] r7 = IosgramAccentCell.m3683$$Nest$mpairs(r4);
            if (r5 >= r7.length) goto L16;
            int[] r8 = r7[r5];
            IosgramAccent.applyBubbles(r8[0], r8[1], false, this.this$0);
            return;
        L16:
            IosgramAccentCell.m3684$$Nest$mshowBubblePicker(this.this$0);
            return;
        L18:
            int[] r9 = IosgramAccentCell.m3681$$Nest$mcolors(r4);
            if (r5 < r9.length) goto L21;
            Context r10 = getContext();
            String r11 = IosgramConfig.t("Цвет акцента", "Accent Color");
            int r12 = IosgramAccent.current();
            final IosgramAccentCell r13 = this.this$0;
            new IosgramColorPicker(r10, r11, r12, new IosgramAccentCell$Row$$ExternalSyntheticLambda0(r13)).show();
            return;
        L21:
            if ((r9[r5] | (-16777216)) == (IosgramAccent.current() | (-16777216))) goto L26;
            IosgramAccentCell.m3680$$Nest$mapply(this.this$0, r9[r5]);
            return;
        }
    }

    public static /* synthetic */ void $r8$lambda$6WTEgaUpc_L68VBc7gs_2HdJMqQ(IosgramAccentCell r0, Integer r1) {
        r0.lambda$showBubblePicker$5(r1);
    }

    public static /* synthetic */ void $r8$lambda$AgSS63TAHNLsQnC_C8Qv0H86Cx0(IosgramAccentCell r0, int r1, Runnable r2) {
        r0.lambda$showIncomingPicker$4(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$DLcDQbPhezNr4S4XDUGMfa5cEXs(IosgramAccentCell r0, Integer r1, Integer r2) {
        r0.lambda$showBubblePicker$7(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$NYgytlbyTUNsyanIfu8ITBBDn_A(IosgramAccentCell r0, int r1, Runnable r2) {
        r0.lambda$showIncomingPicker$1(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$PJ4Xm-0uliYSUagSEvyu5t4hSbs, reason: not valid java name */
    public static /* synthetic */ void m3677$r8$lambda$PJ4Xm0uliYSUagSEvyu5t4hSbs(IosgramAccentCell r0, int r1, Runnable r2, Integer r3) {
        r0.lambda$showIncomingPicker$3(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$eFwCDOleNK5oXUGfrxGKKHpwyDc(IosgramAccentCell r0, int[] r1, int r2, Integer r3) {
        r0.lambda$showBubblePicker$8(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$oistKI7bi1snpPAHdDeL7KKbjEA(IosgramAccentCell r0, int r1, int[] r2) {
        r0.lambda$showBubblePicker$9(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$py_JAttlwwo2u86j3q6bl1tIWfU(IosgramAccentCell r0, int r1) {
        r0.lambda$showBubblePicker$6(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetbubbles, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3678$$Nest$fgetbubbles(IosgramAccentCell r0) {
        return r0.bubbles;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetincoming, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3679$$Nest$fgetincoming(IosgramAccentCell r0) {
        return r0.incoming;
    }

    /* JADX INFO: renamed from: -$$Nest$mapply, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3680$$Nest$mapply(IosgramAccentCell r0, int r1) {
        r0.apply(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$mcolors, reason: not valid java name */
    static /* bridge */ /* synthetic */ int[] m3681$$Nest$mcolors(IosgramAccentCell r0) {
        return r0.colors();
    }

    /* JADX INFO: renamed from: -$$Nest$minPairs, reason: not valid java name */
    static /* bridge */ /* synthetic */ int[][] m3682$$Nest$minPairs(IosgramAccentCell r0) {
        return r0.inPairs();
    }

    /* JADX INFO: renamed from: -$$Nest$mpairs, reason: not valid java name */
    static /* bridge */ /* synthetic */ int[][] m3683$$Nest$mpairs(IosgramAccentCell r0) {
        return r0.pairs();
    }

    /* JADX INFO: renamed from: -$$Nest$mshowBubblePicker, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3684$$Nest$mshowBubblePicker(IosgramAccentCell r0) {
        r0.showBubblePicker();
    }

    /* JADX INFO: renamed from: -$$Nest$mshowIncomingPicker, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3685$$Nest$mshowIncomingPicker(IosgramAccentCell r0) {
        r0.showIncomingPicker();
    }

    public IosgramAccentCell(Context r2, BaseFragment r3) {
        this(r2, r3, false);
    }

    public IosgramAccentCell(Context r2, BaseFragment r3, boolean r4) {
        this(r2, r3, r4, false);
    }

    public IosgramAccentCell(Context r1, BaseFragment r2, boolean r3, boolean r4) {
        super(r1);
        this.fragment = r2;
        if (r3 == false) goto L6;
        if (r4 == true) goto L6;
        boolean r5 = true;
    L7:
        this.bubbles = r5;
        this.incoming = r4;
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(2);
        Row r6 = new Row(this, r1);
        this.row = r6;
        addView(r6);
        return;
    L6:
        r5 = false;
        goto L7
    }

    @Override // android.view.View
    public void invalidate() {
        super.invalidate();
        Row r0 = this.row;
        if (r0 == null) goto L6;
        r0.invalidate();
        return;
    }

    @Override // android.widget.HorizontalScrollView, android.widget.FrameLayout, android.view.View
    protected void onMeasure(int r2, int r3) {
        super.onMeasure(r2, View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(84.0f), 1073741824));
    }

    private int[][] pairs() {
        int r9 = IosgramAccent.lastCustomBubble();
        int r0 = IosgramAccent.lastCustomBubble2();
        if (r9 != 0) goto L5;
        int r3 = 1;
    L6:
        int[][] r4 = IosgramAccent.BUBBLES;
        int r5 = r4.length;
        int r6 = 0;
    L7:
        if (r6 >= r5) goto L15;
        int[] r7 = r4[r6];
        if (r7[0] == r9) goto L11;
    L13:
        int r8 = 0;
    L14:
        r3 = r3 | r8;
        r6 = r6 + 1;
        goto L7
    L11:
        if (r7[1] != r0) goto L13;
        r8 = 1;
        goto L14
    L15:
        int r10 = IosgramAccent.BUBBLES.length + (r3 ^ 1);
        int[][] r11 = new int[r10][];
        System.arraycopy(IosgramAccent.BUBBLES, 0, r11, 0, IosgramAccent.BUBBLES.length);
        if (r3 != 0) goto L18;
        r11[r10 - 1] = new int[]{r9, r0};
    L18:
        return r11;
    L5:
        r3 = 0;
        goto L6
    }

    private int[][] inPairs() {
        int r9 = IosgramAccent.lastCustomIn();
        int r0 = IosgramAccent.lastCustomIn2();
        if (r9 != 0) goto L5;
        int r3 = 1;
    L6:
        int[][] r4 = IosgramAccent.IN_PAIRS;
        int r5 = r4.length;
        int r6 = 0;
    L7:
        if (r6 >= r5) goto L15;
        int[] r7 = r4[r6];
        if (r7[0] == r9) goto L11;
    L13:
        int r8 = 0;
    L14:
        r3 = r3 | r8;
        r6 = r6 + 1;
        goto L7
    L11:
        if (r7[1] != r0) goto L13;
        r8 = 1;
        goto L14
    L15:
        int r10 = IosgramAccent.IN_PAIRS.length + (r3 ^ 1);
        int[][] r11 = new int[r10][];
        System.arraycopy(IosgramAccent.IN_PAIRS, 0, r11, 0, IosgramAccent.IN_PAIRS.length);
        if (r3 != 0) goto L18;
        r11[r10 - 1] = new int[]{r9, r0};
    L18:
        return r11;
    L5:
        r3 = 0;
        goto L6
    }

    private int[] colors() {
        if (this.incoming == false) goto L10;
        int[][] r7 = inPairs();
        int[] r0 = new int[r7.length];
        int r2 = 0;
    L6:
        if (r2 >= r7.length) goto L8;
        r0[r2] = r7[r2][0];
        r2 = r2 + 1;
        goto L6
    L8:
        return r0;
    L10:
        if (this.bubbles == false) goto L16;
        int[][] r8 = pairs();
        int[] r1 = new int[r8.length];
        int r3 = 0;
    L13:
        if (r3 >= r8.length) goto L15;
        r1[r3] = r8[r3][0];
        r3 = r3 + 1;
        goto L13
    L15:
        return r1;
    L16:
        int r9 = IosgramAccent.lastCustom();
        if (r9 != 0) goto L19;
        int r4 = 1;
    L20:
        int[] r5 = IosgramAccent.PRESETS;
        int r6 = r5.length;
        int r10 = 0;
    L21:
        if (r10 >= r6) goto L27;
        if (r5[r10] != r9) goto L25;
        int r11 = 1;
    L26:
        r4 = r4 | r11;
        r10 = r10 + 1;
        goto L21
    L25:
        r11 = 0;
        goto L26
    L27:
        int r12 = IosgramAccent.PRESETS.length + (r4 ^ 1);
        int[] r13 = new int[r12];
        System.arraycopy(IosgramAccent.PRESETS, 0, r13, 0, IosgramAccent.PRESETS.length);
        if (r4 != 0) goto L30;
        r13[r12 - 1] = r9;
    L30:
        return r13;
    L19:
        r4 = 0;
        goto L20
    }

    private void showIncomingPicker() {
        final int r0 = IosgramAccent.inBubble();
        if (r0 != 0) goto L5;
        r0 = -12961220;
    L5:
        final Runnable r1 = new IosgramAccentCell$$ExternalSyntheticLambda7(this);
        Runnable r2 = new IosgramAccentCell$$ExternalSyntheticLambda8(this, r0, r1);
        Runnable r3 = new IosgramAccentCell$$ExternalSyntheticLambda9(this, r0, r1);
        BaseFragment r4 = this.fragment;
        if (r4 != null) goto L9;
        r2.run();
        return;
    L9:
        ItemOptions r5 = ItemOptions.makeOptions(r4, this);
        r5.add(R$drawable.msg_colors, IosgramConfig.t("Один цвет", "Solid Color"), r2);
        r5.add(R$drawable.msg_colors, IosgramConfig.t("Градиент", "Gradient"), r3);
        r5.setGravity(5);
        r5.show();
    }

    private /* synthetic */ void lambda$showIncomingPicker$1(int r4, final Runnable r5) {
        new IosgramColorPicker(getContext(), IosgramConfig.t("Цвет входящих", "Incoming Color"), r4, new IosgramAccentCell$$ExternalSyntheticLambda3(r5)).show();
    }

    static /* synthetic */ void lambda$showIncomingPicker$0(Runnable r2, Integer r3) {
        IosgramAccent.setInBubble(r3.intValue(), 0, true);
        r2.run();
    }

    private /* synthetic */ void lambda$showIncomingPicker$4(final int r5, final Runnable r6) {
        new IosgramColorPicker(getContext(), IosgramConfig.t("Градиент: первый цвет", "Gradient: First Color"), r5, new IosgramAccentCell$$ExternalSyntheticLambda5(this, r5, r6)).show();
    }

    private /* synthetic */ void lambda$showIncomingPicker$3(int r4, final Runnable r5, final Integer r6) {
        Context r3 = getContext();
        String r1 = IosgramConfig.t("Градиент: второй цвет", "Gradient: Second Color");
        if (IosgramAccent.inBubble2() == 0) goto L5;
        r4 = IosgramAccent.inBubble2();
    L5:
        new IosgramColorPicker(r3, r1, r4, new IosgramAccentCell$$ExternalSyntheticLambda2(r6, r5)).show();
    }

    static /* synthetic */ void lambda$showIncomingPicker$2(Integer r1, Runnable r2, Integer r3) {
        IosgramAccent.setInBubble(r1.intValue(), r3.intValue(), true);
        r2.run();
    }

    private void showBubblePicker() {
        final int[] r0 = IosgramAccent.currentBubbles();
        final int r1 = r0[0];
        if (r1 != 0) goto L5;
        r1 = IosgramAccent.current();
    L5:
        Runnable r2 = new IosgramAccentCell$$ExternalSyntheticLambda10(this, r1);
        Runnable r3 = new IosgramAccentCell$$ExternalSyntheticLambda1(this, r1, r0);
        BaseFragment r4 = this.fragment;
        if (r4 != null) goto L9;
        r2.run();
        return;
    L9:
        ItemOptions r5 = ItemOptions.makeOptions(r4, this);
        r5.add(R$drawable.msg_colors, IosgramConfig.t("Один цвет", "Solid Color"), r2);
        r5.add(R$drawable.msg_colors, IosgramConfig.t("Градиент", "Gradient"), r3);
        r5.setGravity(5);
        r5.show();
    }

    private /* synthetic */ void lambda$showBubblePicker$6(int r5) {
        new IosgramColorPicker(getContext(), IosgramConfig.t("Цвет сообщений", "Message Color"), r5, new IosgramAccentCell$$ExternalSyntheticLambda0(this)).show();
    }

    private /* synthetic */ void lambda$showBubblePicker$5(Integer r3) {
        IosgramAccent.applyBubbles(r3.intValue(), 0, true, this);
    }

    private /* synthetic */ void lambda$showBubblePicker$9(final int r5, final int[] r6) {
        new IosgramColorPicker(getContext(), IosgramConfig.t("Градиент: первый цвет", "Gradient: First Color"), r5, new IosgramAccentCell$$ExternalSyntheticLambda4(this, r6, r5)).show();
    }

    private /* synthetic */ void lambda$showBubblePicker$8(int[] r5, int r6, final Integer r7) {
        Context r1 = getContext();
        String r2 = IosgramConfig.t("Градиент: второй цвет", "Gradient: Second Color");
        int r8 = r5[1];
        if (r8 == 0) goto L5;
        r6 = r8;
    L5:
        new IosgramColorPicker(r1, r2, r6, new IosgramAccentCell$$ExternalSyntheticLambda6(this, r7)).show();
    }

    private /* synthetic */ void lambda$showBubblePicker$7(Integer r2, Integer r3) {
        IosgramAccent.applyBubbles(r2.intValue(), r3.intValue(), true, this);
    }

    private void apply(int r3) {
        if (IosgramAccent.apply(r3, this, this.fragment) == true) goto L8;
        BaseFragment r2 = this.fragment;
        if (r2 == null) goto L9;
        BulletinFactory.of(r2).createSimpleBulletin(R$raw.info, IosgramConfig.t("У этой темы нет акцентного цвета.", "This theme has no accent colour.")).show();
        return;
    L9:
        return;
    }
}
