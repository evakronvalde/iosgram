package org.telegram.ui.iosgram;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramSegmented extends View {
    private ValueAnimator animator;
    private final String[] items;
    private final Utilities.Callback<Integer> onSelect;
    private float pos;
    private final RectF r;
    private int selected;
    private final TextPaint textPaint;
    private final Paint thumb;
    private boolean touchCancelled;
    private final Paint track;

    /* JADX INFO: renamed from: $r8$lambda$_BO2mkmAqfwjdiZw_8s5-kijpnw, reason: not valid java name */
    public static /* synthetic */ void m4033$r8$lambda$_BO2mkmAqfwjdiZw_8s5kijpnw(IosgramSegmented r0, ValueAnimator r1) {
        r0.lambda$onTouchEvent$0(r1);
    }

    public IosgramSegmented(Context r4, String[] r5, int r6, Utilities.Callback<Integer> r7) {
        super(r4);
        Paint r8 = new Paint(1);
        IosFonts.onNewPaint(r8);
        this.track = r8;
        Paint r9 = new Paint(1);
        IosFonts.onNewPaint(r9);
        this.thumb = r9;
        TextPaint r1 = new TextPaint(1);
        IosFonts.onNewPaint(r1);
        this.textPaint = r1;
        this.r = new RectF();
        this.items = r5;
        this.selected = r6;
        this.pos = r6;
        this.onSelect = r7;
        IosFonts.paintSetTextSize(r1, AndroidUtilities.dp(13.0f));
        r9.setShadowLayer(AndroidUtilities.dp(3.0f), 0.0f, AndroidUtilities.dp(1.0f), 520093696);
        if (Build.VERSION.SDK_INT >= 28) goto L6;
        setLayerType(1, null);
        return;
    }

    public int getSelected() {
        return this.selected;
    }

    private static boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    @Override // android.view.View
    protected void onDraw(Canvas r17) {
        Canvas r1 = r17;
        float r2 = getHeight();
        float r3 = getWidth();
        Paint r4 = this.track;
        if (dark() == false) goto L5;
        int r5 = 1031173760;
    L6:
        r4.setColor(r5);
        this.r.set(0.0f, 0.0f, r3, r2);
        float r10 = r2 / 2.0f;
        r1.drawRoundRect(this.r, r10, r10, this.track);
        float r11 = AndroidUtilities.dp(2.0f);
        float r6 = r11 * 2.0f;
        float r12 = (r3 - r6) / this.items.length;
        Paint r7 = this.thumb;
        if (dark() == false) goto L9;
        int r8 = -10263706;
    L10:
        r7.setColor(r8);
        RectF r9 = this.r;
        float r13 = this.pos;
        r9.set((r12 * r13) + r11, r11, ((r13 + 1.0f) * r12) + r11, r2 - r11);
        float r14 = (r2 - r6) / 2.0f;
        r1.drawRoundRect(this.r, r14, r14, this.thumb);
        int r15 = 0;
    L12:
        if (r15 >= this.items.length) goto L22;
        TextPaint r16 = this.textPaint;
        if (r15 != this.selected) goto L16;
        Typeface r18 = IosFonts.semibold();
    L17:
        IosFonts.paintSetTypeface(r16, r18);
        TextPaint r19 = this.textPaint;
        if (dark() == false) goto L20;
        int r20 = -1;
    L21:
        r19.setColor(r20);
        CharSequence r21 = TextUtils.ellipsize(this.items[r15], this.textPaint, Math.max(0.0f, r12 - AndroidUtilities.dp(8.0f)), TextUtils.TruncateAt.END);
        r1.drawText(r21, 0, r21.length(), ((r15 * r12) + r11) + ((r12 - this.textPaint.measureText(r21, 0, r21.length())) / 2.0f), r10 - ((this.textPaint.descent() + this.textPaint.ascent()) / 2.0f), this.textPaint);
        r15 = r15 + 1;
        r1 = r17;
        goto L12
    L20:
        r20 = -16777216;
        goto L21
    L16:
        r18 = IosFonts.medium();
        goto L17
    L22:
        return;
    L9:
        r8 = -1;
        goto L10
    L5:
        r5 = 527857280;
        goto L6
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        ValueAnimator r0 = this.animator;
        if (r0 == null) goto L6;
        r0.cancel();
        this.animator = null;
        return;
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent r8) {
        if (isEnabled() == true) goto L5;
        return false;
    L5:
        int r0 = r8.getActionMasked();
        if (r0 != 0) goto L10;
        this.touchCancelled = false;
        return true;
    L10:
        if (r8.getY() >= (-AndroidUtilities.dp(16.0f))) goto L12;
    L18:
        boolean r3 = false;
    L20:
        if (r0 != 2) goto L24;
        if (r3 == true) goto L24;
        this.touchCancelled = true;
    L38:
        return true;
    L24:
        if (r0 != 3) goto L26;
        this.touchCancelled = true;
        goto L38
    L26:
        if (r0 != 1) goto L38;
        if (this.touchCancelled == true) goto L38;
        if (r3 == false) goto L38;
        if (getWidth() <= 0) goto L38;
        int r9 = Math.max(0, Math.min(this.items.length - 1, (int) (Math.max(0.0f, Math.min(getWidth() - 1.0f, r8.getX())) / (getWidth() / this.items.length))));
        if (r9 == this.selected) goto L38;
        float r1 = this.pos;
        this.selected = r9;
        ValueAnimator r4 = this.animator;
        if (r4 == null) goto L37;
        r4.cancel();
    L37:
        ValueAnimator r2 = ValueAnimator.ofFloat(new float[]{r1, r9});
        this.animator = r2;
        r2.setDuration(260);
        this.animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        this.animator.addUpdateListener(new IosgramSegmented$$ExternalSyntheticLambda0(this));
        this.animator.start();
        performHapticFeedback(3);
        this.onSelect.run(Integer.valueOf(r9));
        goto L38
    L12:
        if (r8.getY() > (getHeight() + AndroidUtilities.dp(16.0f))) goto L18;
        if (r8.getX() < (-AndroidUtilities.dp(16.0f))) goto L18;
        if (r8.getX() > (getWidth() + AndroidUtilities.dp(16.0f))) goto L18;
        r3 = true;
        goto L20
    }

    private /* synthetic */ void lambda$onTouchEvent$0(ValueAnimator r1) {
        this.pos = ((Float) r1.getAnimatedValue()).floatValue();
        invalidate();
    }
}
