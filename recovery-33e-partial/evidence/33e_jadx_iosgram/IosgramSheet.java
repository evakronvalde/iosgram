package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.Theme$;
import org.telegram.ui.ChatActivity$;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosFonts$$ExternalSyntheticApiModelOutline1;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramSheet extends BottomSheet {
    protected final LinearLayout content;
    protected final FrameLayout header;
    protected final TextView titleView;

    protected static class CloseButton extends View {
        private final Paint p;

        CloseButton(Context r2) {
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.p = r3;
            r3.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override // android.view.View
        protected void onDraw(Canvas r13) {
            float r0 = getWidth();
            float r1 = getHeight();
            this.p.setStyle(Paint.Style.FILL);
            Paint r2 = this.p;
            if (IosgramSheet.dark() == false) goto L5;
            int r3 = 1031173760;
        L6:
            r2.setColor(r3);
            float r4 = r0 / 2.0f;
            float r5 = r1 / 2.0f;
            r13.drawCircle(r4, r5, Math.min(r0, r1) / 2.0f, this.p);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(2.2f));
            Paint r6 = this.p;
            if (IosgramSheet.dark() == false) goto L9;
            int r7 = -6184538;
        L10:
            r6.setColor(r7);
            float r8 = AndroidUtilities.dp(5.0f);
            float r9 = r4 - r8;
            float r10 = r5 - r8;
            float r11 = r4 + r8;
            float r12 = r5 + r8;
            r13.drawLine(r9, r10, r11, r12, this.p);
            r13.drawLine(r11, r10, r9, r12, this.p);
            return;
        L9:
            r7 = -8487293;
            goto L10
        L5:
            r3 = 527857280;
            goto L6
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r3) {
            if (r3.getAction() != 0) goto L6;
            setAlpha(0.6f);
        L11:
            return super.onTouchEvent(r3);
        L6:
            if (r3.getAction() != 1) goto L8;
        L9:
            setAlpha(1.0f);
            goto L11
        L8:
            if (r3.getAction() != 3) goto L11;
            goto L9
        }
    }

    private class Root extends FrameLayout {
        private final Path clip;
        private final Paint grabberPaint;
        private final RectF rect;
        final /* synthetic */ IosgramSheet this$0;

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r1) {
            return true;
        }

        Root(IosgramSheet r1, Context r2) {
            this.this$0 = r1;
            super(r2);
            this.clip = new Path();
            this.rect = new RectF();
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.grabberPaint = r3;
            setWillNotDraw(false);
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r3, int r4) {
            if (View.MeasureSpec.getSize(r3) <= AndroidUtilities.dp(600.0f)) goto L5;
            r3 = View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(540.0f), 1073741824);
        L5:
            super.onMeasure(r3, r4);
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void dispatchDraw(Canvas r8) {
            this.rect.set(0.0f, 0.0f, getWidth(), getHeight() + AndroidUtilities.dp(38.0f));
            this.clip.rewind();
            this.clip.addRoundRect(this.rect, AndroidUtilities.dp(38.0f), AndroidUtilities.dp(38.0f), Path.Direction.CW);
            r8.save();
            r8.clipPath(this.clip);
            r8.drawColor(IosgramSheet.background());
            super.dispatchDraw(r8);
            Paint r0 = this.grabberPaint;
            if (IosgramSheet.dark() == false) goto L5;
            int r1 = 1560281087;
        L6:
            r0.setColor(r1);
            float r2 = AndroidUtilities.dp(36.0f);
            float r3 = AndroidUtilities.dp(5.0f);
            float r4 = (getWidth() - r2) / 2.0f;
            float r5 = AndroidUtilities.dp(6.0f);
            this.rect.set(r4, r5, r2 + r4, r5 + r3);
            float r6 = r3 / 2.0f;
            r8.drawRoundRect(this.rect, r6, r6, this.grabberPaint);
            r8.restore();
            return;
        L5:
            r1 = 1295793219;
            goto L6
        }
    }

    public static /* synthetic */ void $r8$lambda$azTLVbFbcT3vbp2hdRzgM5t4AFQ(IosgramSheet r0, View r1) {
        r0.lambda$new$1(r1);
    }

    public IosgramSheet(Context r13, CharSequence r14) {
        super(r13, true);
        fixNavigationBar(background());
        Root r1 = new Root(this, r13);
        r1.setFitsSystemWindows(true);
        r1.setOnApplyWindowInsetsListener(new IosgramSheet$$ExternalSyntheticLambda1());
        LinearLayout r2 = new LinearLayout(r13);
        this.content = r2;
        r2.setOrientation(1);
        FrameLayout r3 = new FrameLayout(r13);
        this.header = r3;
        TextView r4 = new TextView(r13);
        this.titleView = r4;
        IosFonts.textViewSetTypeface(r4, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r4, 1, 17.0f);
        r4.setTextColor(textColor());
        r4.setGravity(17);
        r4.setSingleLine(true);
        r4.setEllipsize(TextUtils.TruncateAt.END);
        r4.setText(r14);
        r3.addView(r4, LayoutHelper.createFrame(-1, -2.0f, 17, 68.0f, 0.0f, 68.0f, 0.0f));
        CloseButton r15 = new CloseButton(r13);
        r15.setOnClickListener(new IosgramSheet$$ExternalSyntheticLambda2(this));
        r3.addView(r15, LayoutHelper.createFrame(30, 30.0f, 21, 0.0f, 0.0f, 16.0f, 0.0f));
        r2.addView(r3, LayoutHelper.createLinear(-1, 56, 0.0f, 6.0f, 0.0f, 0.0f));
        r1.addView(r2, LayoutHelper.createFrame(-1, -2.0f));
        this.containerView = r1;
    }

    static /* synthetic */ WindowInsets lambda$new$0(View r2, WindowInsets r3) {
        if (Build.VERSION.SDK_INT < 30) goto L5;
        int r0 = Math.max(Theme$.ExternalSyntheticApiModelOutline0.m$2(ChatActivity$.ExternalSyntheticApiModelOutline0.m(r3, ChatActivity$.ExternalSyntheticApiModelOutline0.m())), Theme$.ExternalSyntheticApiModelOutline0.m$2(ChatActivity$.ExternalSyntheticApiModelOutline0.m(r3, IosFonts$$ExternalSyntheticApiModelOutline1.m$3())));
    L6:
        r2.setPadding(0, 0, 0, Math.max(0, r0));
        return r3;
    L5:
        r0 = r3.getSystemWindowInsetBottom();
        goto L6
    }

    private /* synthetic */ void lambda$new$1(View r1) {
        dismiss();
    }

    protected static boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    protected static int background() {
        if (dark() == false) goto L6;
        return -14935010;
    L6:
        return -855305;
    }

    protected static int cardColor() {
        if (dark() == false) goto L6;
        return -13882322;
    L6:
        return -1;
    }

    protected static int textColor() {
        if (dark() == false) goto L6;
        return -1;
    L6:
        return -16777216;
    }

    protected static int secondaryText() {
        if (dark() == false) goto L6;
        return -1712591883;
    L6:
        return -1724105661;
    }

    protected TextView sectionTitle(Context r3, CharSequence r4) {
        TextView r2 = new TextView(r3);
        IosFonts.textViewSetTypeface(r2, IosFonts.regular());
        IosFonts.textViewSetTextSize(r2, 1, 13.0f);
        r2.setTextColor(secondaryText());
        if (IosgramConfig.getLowercaseMode() != 2) goto L5;
        String r5 = r4.toString().toLowerCase();
    L6:
        r2.setText(r5);
        r2.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), AndroidUtilities.dp(6.0f));
        return r2;
    L5:
        r5 = r4.toString().toUpperCase();
        goto L6
    }
}
