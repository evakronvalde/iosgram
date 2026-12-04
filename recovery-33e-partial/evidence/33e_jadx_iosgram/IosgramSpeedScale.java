package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MediaController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Switch;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramSpeedScale extends LinearLayout {
    public static final float MAX = 2.0f;
    public static final float MIN = 0.5f;
    public static final float STEP = 0.05f;
    private final int accent;
    private final Switch pitchSwitch;
    private final Scale scale;
    private final int secondaryColor;
    private final int textColor;
    private float value;
    private final TextView valueView;

    private class Scale extends View {
        private boolean dragging;
        private final TextPaint label;
        private final Paint paint;
        private final RectF rect;
        final /* synthetic */ IosgramSpeedScale this$0;

        Scale(IosgramSpeedScale r1, Context r2) {
            this.this$0 = r1;
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.paint = r3;
            TextPaint r4 = new TextPaint(1);
            IosFonts.onNewPaint(r4);
            this.label = r4;
            this.rect = new RectF();
            IosFonts.paintSetTextSize(r4, AndroidUtilities.dp(11.0f));
            IosFonts.paintSetTypeface(r4, IosFonts.medium());
            r4.setTextAlign(Paint.Align.CENTER);
        }

        private float left() {
            return AndroidUtilities.dp(18.0f);
        }

        private float right() {
            return getWidth() - AndroidUtilities.dp(18.0f);
        }

        private float xOf(float r3) {
            return left() + (((r3 - 0.5f) / 1.5f) * (right() - left()));
        }

        @Override // android.view.View
        protected void onDraw(Canvas r12) {
            float r0 = AndroidUtilities.dp(30.0f);
            int r2 = 0;
        L3:
            int r3 = 255;
            if (r2 > 30) goto L33;
            float r4 = (r2 * 0.05f) + 0.5f;
            float r5 = xOf(r4);
            boolean r7 = true;
            if ((r2 % 5) != 0) goto L8;
            boolean r6 = true;
        L10:
            if (r4 <= (IosgramSpeedScale.m4037$$Nest$fgetvalue(this.this$0) + 0.001f)) goto L12;
            r7 = false;
        L12:
            Paint r8 = this.paint;
            IosgramSpeedScale r10 = this.this$0;
            if (r7 == false) goto L15;
            int r11 = IosgramSpeedScale.m4035$$Nest$fgetaccent(r10);
        L16:
            r8.setColor(r11);
            Paint r9 = this.paint;
            if (r7 == true) goto L21;
            if (r6 == false) goto L20;
            r3 = 200;
            goto L21
        L20:
            r3 = 110;
        L21:
            r9.setAlpha(r3);
            if (r6 == false) goto L24;
            float r13 = 14.0f;
        L25:
            this.rect.set(r5 - AndroidUtilities.dp(0.75f), r0 - AndroidUtilities.dp(r13), AndroidUtilities.dp(0.75f) + r5, r0);
            r12.drawRoundRect(this.rect, AndroidUtilities.dp(0.75f), AndroidUtilities.dp(0.75f), this.paint);
            if ((r2 % 10) != 0) goto L32;
            TextPaint r14 = this.label;
            float r15 = Math.abs(r4 - IosgramSpeedScale.m4037$$Nest$fgetvalue(this.this$0));
            IosgramSpeedScale r16 = this.this$0;
            if (r15 >= 0.001f) goto L30;
            int r17 = IosgramSpeedScale.m4035$$Nest$fgetaccent(r16);
        L31:
            r14.setColor(r17);
            r12.drawText(IosgramSpeedScale.format(r4), r5, AndroidUtilities.dp(16.0f) + r0, this.label);
            goto L32
        L30:
            r17 = IosgramSpeedScale.m4036$$Nest$fgetsecondaryColor(r16);
        L32:
            r2 = r2 + 1;
            goto L3
        L24:
            r13 = 8.0f;
            goto L25
        L15:
            r11 = IosgramSpeedScale.m4036$$Nest$fgetsecondaryColor(r10);
            goto L16
        L8:
            r6 = false;
            goto L10
        L33:
            float r1 = xOf(IosgramSpeedScale.m4037$$Nest$fgetvalue(this.this$0));
            this.paint.setColor(IosgramSpeedScale.m4035$$Nest$fgetaccent(this.this$0));
            this.paint.setAlpha(255);
            this.rect.set(r1 - AndroidUtilities.dp(1.5f), r0 - AndroidUtilities.dp(24.0f), AndroidUtilities.dp(1.5f) + r1, AndroidUtilities.dp(2.0f) + r0);
            r12.drawRoundRect(this.rect, AndroidUtilities.dp(1.5f), AndroidUtilities.dp(1.5f), this.paint);
            r12.drawCircle(r1, r0 - AndroidUtilities.dp(24.0f), AndroidUtilities.dp(4.0f), this.paint);
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r6) {
            int r0 = r6.getActionMasked();
            if (r0 == 0) goto L12;
            if (r0 == 1) goto L9;
            if (r0 == 2) goto L14;
            if (r0 == 3) goto L9;
        L16:
            return super.onTouchEvent(r6);
        L14:
            if (this.dragging == false) goto L16;
            float r7 = (((r6.getX() - left()) / Math.max(1.0f, right() - left())) * 1.5f) + 0.5f;
            float r1 = IosgramSpeedScale.m4037$$Nest$fgetvalue(this.this$0);
            IosgramSpeedScale.m4038$$Nest$mset(this.this$0, r7, false);
            if (Math.abs(r1 - IosgramSpeedScale.m4037$$Nest$fgetvalue(this.this$0)) <= 0.001f) goto L20;
            performHapticFeedback(4, 2);
        L20:
            return true;
        L9:
            if (this.dragging == false) goto L11;
            this.dragging = false;
            MediaController.getInstance().setPlaybackSpeed(true, IosgramSpeedScale.m4037$$Nest$fgetvalue(this.this$0));
        L11:
            return true;
        L12:
            this.dragging = true;
            getParent().requestDisallowInterceptTouchEvent(true);
            goto L14
        }
    }

    public static /* synthetic */ void $r8$lambda$2sOWLOUbYruFve419QsJKQUxLkI(IosgramSpeedScale r0, View r1) {
        r0.lambda$new$0(r1);
    }

    public static /* synthetic */ void $r8$lambda$PZS57FDvij1vsUjj2QMck4V_qtQ(IosgramSpeedScale r0, View r1) {
        r0.lambda$new$1(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetaccent, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m4035$$Nest$fgetaccent(IosgramSpeedScale r0) {
        return r0.accent;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetsecondaryColor, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m4036$$Nest$fgetsecondaryColor(IosgramSpeedScale r0) {
        return r0.secondaryColor;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetvalue, reason: not valid java name */
    static /* bridge */ /* synthetic */ float m4037$$Nest$fgetvalue(IosgramSpeedScale r0) {
        return r0.value;
    }

    /* JADX INFO: renamed from: -$$Nest$mset, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4038$$Nest$mset(IosgramSpeedScale r0, float r1, boolean r2) {
        r0.set(r1, r2);
    }

    public IosgramSpeedScale(Context r18, int r19, int r20, int r21) {
        super(r18);
        this.value = 1.0f;
        this.textColor = r19;
        this.secondaryColor = r20;
        this.accent = r21;
        setOrientation(1);
        setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(6.0f));
        FrameLayout r7 = new FrameLayout(r18);
        TextView r9 = new TextView(r18);
        r9.setText(IosgramConfig.t("Скорость", "Speed"));
        IosFonts.textViewSetTextSize(r9, 1, 15.0f);
        IosFonts.textViewSetTypeface(r9, IosFonts.semibold());
        r9.setTextColor(r19);
        r7.addView(r9, LayoutHelper.createFrame(-2, -2, 19));
        TextView r10 = new TextView(r18);
        this.valueView = r10;
        IosFonts.textViewSetTextSize(r10, 1, 15.0f);
        IosFonts.textViewSetTypeface(r10, IosFonts.semibold());
        r10.setTextColor(r21);
        r10.setOnClickListener(new IosgramSpeedScale$$ExternalSyntheticLambda0(this));
        r7.addView(r10, LayoutHelper.createFrame(-2, -2, 21));
        addView(r7, LayoutHelper.createLinear(-1, 24));
        Scale r8 = new Scale(this, r18);
        this.scale = r8;
        addView(r8, LayoutHelper.createLinear(-1, 58, 0.0f, 4.0f, 0.0f, 0.0f));
        FrameLayout r11 = new FrameLayout(r18);
        TextView r12 = new TextView(r18);
        r12.setText(IosgramConfig.t("Менять высоту тона", "Change Pitch"));
        IosFonts.textViewSetTextSize(r12, 1, 16.0f);
        IosFonts.textViewSetTypeface(r12, IosFonts.regular());
        r12.setTextColor(r19);
        r11.addView(r12, LayoutHelper.createFrame(-2, -2.0f, 19, 0.0f, 0.0f, 60.0f, 0.0f));
        View r2 = new Switch(r18);
        this.pitchSwitch = r2;
        r2.setColors(Theme.key_switchTrack, Theme.key_switchTrackChecked, Theme.key_windowBackgroundWhite, Theme.key_windowBackgroundWhite);
        r2.setChecked(MediaController.iosgramSpeedChangesPitch(), false);
        r11.addView(r2, LayoutHelper.createFrame(37, 20, 21));
        r11.setOnClickListener(new IosgramSpeedScale$$ExternalSyntheticLambda1(this));
        addView(r11, LayoutHelper.createLinear(-1, 44, 0.0f, 2.0f, 0.0f, 0.0f));
        TextView r3 = new TextView(r18);
        r3.setText(IosgramConfig.t("Выключено — голос звучит как обычно на любой скорости. Включено — быстрее значит выше, как у пластинки.", "Off — voices sound normal at any speed. On — faster means higher, like a record."));
        IosFonts.textViewSetTextSize(r3, 1, 12.0f);
        r3.setTextColor(r20);
        addView(r3, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 6.0f));
        set(MediaController.getInstance().getPlaybackSpeed(true), false);
    }

    private /* synthetic */ void lambda$new$0(View r2) {
        set(1.0f, true);
    }

    private /* synthetic */ void lambda$new$1(View r3) {
        boolean r4 = !MediaController.iosgramSpeedChangesPitch();
        MediaController.getInstance().iosgramSetSpeedChangesPitch(r4);
        this.pitchSwitch.setChecked(r4, true);
    }

    private static float snap(float r1) {
        return Math.round(Math.max(0.5f, Math.min(2.0f, r1)) / 0.05f) * 0.05f;
    }

    public static String format(float r4) {
        String r5 = String.format(Locale.US, "%.2f", new Object[]{Float.valueOf(r4)});
    L4:
        if (r5.contains(".") == false) goto L10;
        if (r5.endsWith("0") == true) goto L9;
        if (r5.endsWith(".") == false) goto L10;
    L9:
        r5 = r5.substring(0, r5.length() - 1);
    L10:
        StringBuilder r0 = new StringBuilder();
        if (IosgramConfig.isRussian() == false) goto L13;
        char r1 = ',';
    L14:
        r0.append(r5.replace('.', r1));
        r0.append("×");
        return r0.toString();
    L13:
        r1 = '.';
        goto L14
    }

    private void set(float r5, boolean r6) {
        float r7 = snap(r5);
        if (Math.abs(r7 - this.value) <= 0.001f) goto L5;
        boolean r0 = true;
    L6:
        this.value = r7;
        this.valueView.setText(format(r7));
        this.scale.invalidate();
        if (r6 == false) goto L11;
        if (r0 == false) goto L12;
        MediaController.getInstance().setPlaybackSpeed(true, r7);
        return;
    L12:
        return;
    L11:
        return;
    L5:
        r0 = false;
        goto L6
    }
}
