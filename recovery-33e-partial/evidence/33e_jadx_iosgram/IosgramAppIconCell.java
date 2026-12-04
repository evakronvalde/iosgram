package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R$raw;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramAppIconCell extends View {
    private final Paint badge;
    private final BaseFragment fragment;
    private int pressed;
    private final RectF r;
    private final Paint ring;
    private final TextPaint text;

    /* JADX INFO: renamed from: $r8$lambda$SsEnfh-GqboCHxeWTM3Dwx7BQRo, reason: not valid java name */
    public static /* synthetic */ void m3686$r8$lambda$SsEnfhGqboCHxeWTM3Dwx7BQRo(IosgramAppIconCell r0, Boolean r1) {
        r0.lambda$select$0(r1);
    }

    public static /* synthetic */ void $r8$lambda$xY8yTRkWWMXPTydZg_LIMk9CpSs(IosgramAppIconCell r0, int r1) {
        r0.lambda$select$1(r1);
    }

    public IosgramAppIconCell(Context r3, BaseFragment r4) {
        super(r3);
        this.r = new RectF();
        Paint r5 = new Paint(1);
        IosFonts.onNewPaint(r5);
        this.ring = r5;
        Paint r1 = new Paint(1);
        IosFonts.onNewPaint(r1);
        this.badge = r1;
        TextPaint r2 = new TextPaint(1);
        IosFonts.onNewPaint(r2);
        this.text = r2;
        this.pressed = -1;
        this.fragment = r4;
        r5.setStyle(Paint.Style.STROKE);
        IosFonts.paintSetTextSize(r2, AndroidUtilities.dp(13.0f));
    }

    @Override // android.view.View
    protected void onMeasure(int r1, int r2) {
        setMeasuredDimension(View.MeasureSpec.getSize(r1), AndroidUtilities.dp(128.0f));
    }

    private float slot() {
        return Math.min(AndroidUtilities.dp(110.0f), getWidth() / 3.0f);
    }

    private float startX() {
        return (getWidth() - (slot() * 3.0f)) / 2.0f;
    }

    @Override // android.view.View
    protected void onDraw(Canvas r19) {
        int r2 = IosgramAppIcon.mode();
        float r3 = AndroidUtilities.dp(62.0f);
        int r5 = 0;
    L4:
        if (r5 >= 3) goto L45;
        float r6 = startX() + (slot() * (r5 + 0.5f));
        float r7 = AndroidUtilities.dp(16.0f);
        if (this.pressed != r5) goto L8;
        float r8 = 0.94f;
    L9:
        float r9 = r8 * r3;
        float r12 = r9 / 2.0f;
        this.r.set(r6 - r12, ((r3 - r9) / 2.0f) + r7, r12 + r6, ((r9 + r3) / 2.0f) + r7);
        int r10 = -1;
        int r13 = -16777216;
        if (r5 != 0) goto L12;
    L11:
        int r17 = r13;
        r13 = r10;
        r10 = r17;
    L24:
        IosgramAppIcon.draw(r19, this.r, r10, r13);
        if (r5 != r2) goto L27;
        this.ring.setColor(IosColors.accent());
        this.ring.setStrokeWidth(AndroidUtilities.dp(2.5f));
        float r11 = AndroidUtilities.dp(4.5f);
        float r16 = 1.0f;
        RectF r14 = new RectF(this.r.left - r11, this.r.top - r11, this.r.right + r11, this.r.bottom + r11);
        float r4 = (r14.width() * 0.2237f) + AndroidUtilities.dp(1.0f);
        r19.drawRoundRect(r14, r4, r4, this.ring);
    L28:
        if (r5 != 2) goto L30;
        float r15 = this.r.right + AndroidUtilities.dp(r16);
        float r18 = this.r.bottom + AndroidUtilities.dp(r16);
        float r20 = AndroidUtilities.dp(10.0f);
        this.badge.setShader(null);
        this.badge.setStyle(Paint.Style.FILL);
        this.badge.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        r19.drawCircle(r15, r18, AndroidUtilities.dp(2.0f) + r20, this.badge);
        this.badge.setShader(new SweepGradient(r15, r18, new int[]{-50384, -27392, -13312, -13318311, -16726082, -16745729, -5287202, -53931, -50384}, null));
        r19.drawCircle(r15, r18, r20, this.badge);
        this.badge.setShader(null);
    L30:
        if (r5 != 0) goto L33;
        String r21 = "Чёрная";
        String r22 = "Black";
    L32:
        String r23 = IosgramConfig.t(r21, r22);
        TextPaint r24 = this.text;
        if (r5 != r2) goto L39;
        Typeface r25 = IosFonts.semibold();
    L40:
        IosFonts.paintSetTypeface(r24, r25);
        TextPaint r26 = this.text;
        if (r5 != r2) goto L43;
        int r27 = IosColors.accent();
    L44:
        r26.setColor(r27);
        r19.drawText(r23, r6 - (this.text.measureText(r23) / 2.0f), (r7 + r3) + AndroidUtilities.dp(26.0f), this.text);
        r5 = r5 + 1;
        goto L4
    L43:
        r27 = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        goto L44
    L39:
        r25 = IosFonts.regular();
        goto L40
    L33:
        if (r5 != 1) goto L35;
        r21 = "Белая";
        r22 = "White";
        goto L32
    L35:
        r21 = "Свои цвета";
        r22 = "Custom";
        goto L32
    L27:
        r16 = 1.0f;
        goto L28
    L12:
        if (r5 == 1) goto L24;
        if (r2 != 2) goto L15;
        boolean r110 = true;
    L16:
        if (r110 == false) goto L18;
        String r111 = IosgramAppIcon.currentBg();
    L19:
        r13 = IosgramAppIcon.color(r111);
        if (r110 == false) goto L22;
        String r112 = IosgramAppIcon.currentGlyph();
    L23:
        r10 = IosgramAppIcon.color(r112);
        goto L11
    L22:
        r112 = IosgramAppIcon.customGlyph();
        goto L23
    L18:
        r111 = IosgramAppIcon.customBg();
        goto L19
    L15:
        r110 = false;
        goto L16
    L8:
        r8 = 1.0f;
        goto L9
    }

    private int hit(float r3) {
        int r0 = (int) ((r3 - startX()) / slot());
        if (r3 < startX()) goto L8;
        if (r0 >= 0) goto L6;
        return -1;
    L6:
        if (r0 >= 3) goto L11;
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
        if (this.pressed < 0) goto L17;
        return true;
    L17:
        return false;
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
        select(r6);
    L13:
        return true;
    }

    private void select(final int r3) {
        if (r3 != 2) goto L7;
        new IosgramAppIconSheet(getContext(), new IosgramAppIconCell$$ExternalSyntheticLambda0(this)).show();
        return;
    L7:
        if (r3 != IosgramAppIcon.mode()) goto L9;
        return;
    L9:
        IosgramAppIconSheet.confirmRestart(getContext(), new IosgramAppIconCell$$ExternalSyntheticLambda1(this, r3));
    }

    private /* synthetic */ void lambda$select$0(Boolean r1) {
        invalidate();
        notifyChanged(r1.booleanValue());
    }

    private /* synthetic */ void lambda$select$1(int r3) {
        if (r3 != 0) goto L5;
        boolean r4 = IosgramAppIcon.apply("black", "white");
    L6:
        invalidate();
        notifyChanged(r4);
        return;
    L5:
        r4 = IosgramAppIcon.apply("white", "black");
        goto L6
    }

    private void notifyChanged(boolean r3) {
        BaseFragment r2 = this.fragment;
        if (r2 == null) goto L16;
        BulletinFactory r4 = BulletinFactory.of(r2);     // Catch: Exception -> L13
        if (r3 == false) goto L7;
        int r0 = R$raw.done;     // Catch: Exception -> L13
    L8:
        if (r3 == false) goto L10;
        String r5 = IosgramConfig.t("Иконка изменится через несколько секунд.", "The icon will change in a few seconds.");     // Catch: Exception -> L13
    L11:
        r4.createSimpleBulletin(r0, r5).show();     // Catch: Exception -> L13
        return;
    L10:
        r5 = IosgramConfig.t("Не удалось сменить иконку.", "Couldn't change the icon.");     // Catch: Exception -> L13
        goto L11
    L7:
        r0 = R$raw.info;     // Catch: Exception -> L13
    L17:
        return;
    }
}
