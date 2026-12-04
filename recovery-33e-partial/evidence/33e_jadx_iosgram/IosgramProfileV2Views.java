package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import java.util.ArrayList;
import java.util.List;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$string;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.ButtonBounce;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Text;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramProfileV2Views {

    public static class ActionButtonsRowView extends LinearLayout {
        private final ArrayList<ActionCircleColumnView> columns;
        private float overColorAmount;

        public ActionButtonsRowView(Context r3) {
            super(r3);
            this.columns = new ArrayList(5);
            setOrientation(0);
            setGravity(16);
            setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), 0);
            setClipChildren(false);
            setClipToPadding(false);
        }

        public void setActions(List<ActionSpec> r8) {
            removeAllViews();
            this.columns.clear();
            int r0 = Math.min(5, r8.size());
            int r2 = 0;
        L3:
            if (r2 >= r0) goto L8;
            ActionCircleColumnView r3 = new ActionCircleColumnView(getContext());
            r3.bind(r8.get(r2));
            r3.setOverColorAmount(this.overColorAmount);
            LinearLayout.LayoutParams r4 = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(58.0f), 1.0f);
            if (r2 <= 0) goto L7;
            r4.leftMargin = AndroidUtilities.dp(8.0f);
        L7:
            addView(r3, r4);
            this.columns.add(r3);
            r2 = r2 + 1;
            goto L3
        }

        public void setOverColorAmount(float r3) {
            this.overColorAmount = IosgramProfileV2Effects.UtilitiesClamp01(r3);
            int r4 = 0;
        L4:
            if (r4 >= this.columns.size()) goto L6;
            this.columns.get(r4).setOverColorAmount(this.overColorAmount);
            r4 = r4 + 1;
            goto L4
        }
    }

    public static class ActionCellRowView extends FrameLayout {
        private final boolean hasIcon;

        public ActionCellRowView(Context r19, int r20, String r21, String r22, boolean r23, boolean r24, boolean r25, final Runnable r26) {
            super(r19);
            if (r20 == 0) goto L5;
            boolean r5 = true;
        L6:
            this.hasIcon = r5;
            boolean r6 = Theme.isCurrentThemeDark();
            setBackground(Theme.getSelectorDrawable(false));
            setMinimumHeight(AndroidUtilities.dp(52.0f));
            setOnClickListener(new IosgramProfileV2Views$ActionCellRowView$$ExternalSyntheticLambda0(r26));
            int r7 = -50384;
            if (r24 == false) goto L9;
            int r8 = -50384;
        L14:
            if (r20 == 0) goto L19;
            ImageView r9 = new ImageView(r19);
            r9.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            r9.setImageResource(r20);
            if (r24 == true) goto L18;
            r7 = IosColors.accent();
        L18:
            r9.setColorFilter(new PorterDuffColorFilter(r7, PorterDuff.Mode.SRC_IN));
            addView(r9, LayoutHelper.createFrame(24, 24.0f, 8388627, 16.0f, 0.0f, 0.0f, 0.0f));
        L19:
            TextView r10 = new TextView(r19);
            IosFonts.textViewSetTypeface(r10, IosFonts.regular());
            IosFonts.textViewSetTextSize(r10, 1, 17.0f);
            r10.setTextColor(r8);
            r10.setSingleLine(true);
            r10.setEllipsize(TextUtils.TruncateAt.END);
            r10.setText(r21);
            if (r20 == 0) goto L22;
            float r11 = 54.0f;
        L24:
            if (TextUtils.isEmpty(r22) == true) goto L26;
            int r2 = 96;
        L29:
            addView(r10, LayoutHelper.createFrame(-1, -2.0f, 8388627, r11, 0.0f, r2, 0.0f));
            if (TextUtils.isEmpty(r22) == false) goto L33;
            if (r25 == true) goto L33;
            return;
        L33:
            LinearLayout r3 = new LinearLayout(r19);
            r3.setOrientation(0);
            r3.setGravity(16);
            if (TextUtils.isEmpty(r22) == true) goto L44;
            TextView r4 = new TextView(r19);
            IosFonts.textViewSetTypeface(r4, IosFonts.regular());
            IosFonts.textViewSetTextSize(r4, 1, 16.0f);
            if (r6 == false) goto L38;
            int r12 = -1712591883;
        L39:
            r4.setTextColor(r12);
            r4.setText(r22);
            if (r25 == false) goto L42;
            float r13 = 6.0f;
        L43:
            r3.addView(r4, LayoutHelper.createLinear(-2, -2, 0.0f, 0.0f, r13, 0.0f));
            goto L44
        L42:
            r13 = 0.0f;
            goto L43
        L38:
            r12 = -1724105661;
        L44:
            if (r25 == false) goto L50;
            ImageView r14 = new ImageView(r19);
            r14.setImageResource(R$drawable.msg_arrowright);
            if (r6 == false) goto L48;
            int r15 = 1508633589;
        L49:
            r14.setColorFilter(new PorterDuffColorFilter(r15, PorterDuff.Mode.SRC_IN));
            r3.addView(r14, LayoutHelper.createLinear(16, 16));
            goto L50
        L48:
            r15 = 1295793219;
        L50:
            addView(r3, LayoutHelper.createFrame(-2, -2.0f, 8388629, 0.0f, 0.0f, 14.0f, 0.0f));
            return;
        L26:
            if (r25 == false) goto L28;
            r2 = 36;
            goto L29
        L28:
            r2 = 16;
            goto L29
        L22:
            r11 = 16.0f;
            goto L24
        L9:
            if (r23 == false) goto L11;
            r8 = IosColors.accent();
            goto L14
        L11:
            if (r6 == false) goto L13;
            r8 = -1;
            goto L14
        L13:
            r8 = -16777216;
            goto L14
        L5:
            r5 = false;
            goto L6
        }

        static /* synthetic */ void lambda$new$0(Runnable r0, View r1) {
            r0.run();
        }

        public boolean hasLeadingIcon() {
            return this.hasIcon;
        }
    }

    public static class ActionCircleColumnView extends View {
        private final Paint borderPaint;
        private final ButtonBounce bounce;
        private Drawable iconDrawable;
        private final TextPaint labelPaint;
        private float overColorAmount;
        private ActionSpec spec;
        private final Paint tilePaint;
        private final RectF tileRect;

        public ActionCircleColumnView(Context r5) {
            super(r5);
            Paint r6 = new Paint(1);
            IosFonts.onNewPaint(r6);
            this.tilePaint = r6;
            Paint r7 = new Paint(1);
            IosFonts.onNewPaint(r7);
            this.borderPaint = r7;
            TextPaint r1 = new TextPaint(1);
            IosFonts.onNewPaint(r1);
            this.labelPaint = r1;
            this.tileRect = new RectF();
            this.bounce = new ButtonBounce(this);
            r7.setStyle(Paint.Style.STROKE);
            r7.setStrokeWidth(Math.max(1.0f, AndroidUtilities.dpf2(0.65f)));
            IosFonts.paintSetTypeface(r1, IosFonts.medium());
            IosFonts.paintSetTextSize(r1, AndroidUtilities.dpf2(11.5f));
            setClickable(true);
        }

        public void bind(final ActionSpec r3) {
            this.spec = r3;
            Drawable r0 = ContextCompat.getDrawable(getContext(), r3.iconRes);
            this.iconDrawable = r0;
            if (r0 == null) goto L5;
            this.iconDrawable = r0.mutate();
        L5:
            setOnClickListener(new IosgramProfileV2Views$ActionCircleColumnView$$ExternalSyntheticLambda0(r3));
            if (r3.onLongClick == null) goto L8;
            setLongClickable(true);
            setOnLongClickListener(r3.onLongClick);
        L9:
            invalidate();
            return;
        L8:
            setLongClickable(false);
            setOnLongClickListener(null);
            goto L9
        }

        static /* synthetic */ void lambda$bind$0(ActionSpec r0, View r1) {
            r0.onClick.run();
        }

        public void setOverColorAmount(float r3) {
            float r4 = IosgramProfileV2Effects.UtilitiesClamp01(r3);
            if (Math.abs(this.overColorAmount - r4) <= 0.01f) goto L6;
            this.overColorAmount = r4;
            invalidate();
            return;
        }

        @Override // android.view.View
        protected void onMeasure(int r2, int r3) {
            if (View.MeasureSpec.getMode(r2) != 1073741824) goto L5;
            int r4 = View.MeasureSpec.getSize(r2);
        L6:
            setMeasuredDimension(r4, AndroidUtilities.dp(58.0f));
            return;
        L5:
            r4 = AndroidUtilities.dp(76.0f);
            goto L6
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r3) {
            int r0 = r3.getActionMasked();
            if (r0 != 0) goto L5;
            this.bounce.setPressed(true);
        L10:
            return super.onTouchEvent(r3);
        L5:
            if (r0 != 1) goto L7;
        L8:
            this.bounce.setPressed(false);
            goto L10
        L7:
            if (r0 != 3) goto L10;
            goto L8
        }

        @Override // android.view.View
        protected void onDraw(Canvas r15) {
            if (this.spec == null) goto L20;
            int r2 = getWidth();
            int r3 = getHeight();
            if (r2 <= 0) goto L21;
            if (r3 <= 0) goto L22;
            boolean r4 = Theme.isCurrentThemeDark();
            if (r4 == false) goto L10;
            int r6 = -14935010;
        L11:
            int r7 = IosColors.accent();
            int r8 = IosColors.accent();
            if (r4 == false) goto L14;
            int r5 = 385875967;
        L15:
            int r9 = ColorUtils.blendARGB(r6, 771751936, this.overColorAmount);
            int r10 = ColorUtils.blendARGB(r5, 822083583, this.overColorAmount);
            int r11 = ColorUtils.blendARGB(r7, -1, this.overColorAmount);
            int r12 = ColorUtils.blendARGB(r8, -1, this.overColorAmount);
            float r13 = this.bounce.getScale(0.06f);
            float r14 = r2;
            float r16 = r14 * 0.5f;
            float r17 = r3;
            r15.save();
            r15.scale(r13, r13, r16, r17 * 0.5f);
            float r18 = AndroidUtilities.dpf2(0.5f);
            this.tileRect.set(r18, r18, r14 - r18, r17 - r18);
            float r19 = AndroidUtilities.dpf2(16.0f);
            this.tilePaint.setColor(r9);
            r15.drawRoundRect(this.tileRect, r19, r19, this.tilePaint);
            this.borderPaint.setColor(r10);
            r15.drawRoundRect(this.tileRect, r19, r19, this.borderPaint);
            Drawable r20 = this.iconDrawable;
            if (r20 == null) goto L18;
            r20.setColorFilter(new PorterDuffColorFilter(r11, PorterDuff.Mode.SRC_IN));
            int r21 = AndroidUtilities.dp(24.0f);
            int r22 = Math.round(r16 - (r21 * 0.5f));
            int r23 = AndroidUtilities.dp(7.0f);
            this.iconDrawable.setBounds(r22, r23, r22 + r21, r21 + r23);
            this.iconDrawable.draw(r15);
        L18:
            this.labelPaint.setColor(r12);
            CharSequence r24 = TextUtils.ellipsize(this.spec.label, this.labelPaint, Math.max(AndroidUtilities.dp(24.0f), r2 - AndroidUtilities.dp(8.0f)), TextUtils.TruncateAt.END);
            float r25 = this.labelPaint.measureText(r24, 0, r24.length());
            r15.drawText(r24, 0, r24.length(), r16 - (r25 * 0.5f), r17 - AndroidUtilities.dpf2(8.5f), this.labelPaint);
            r15.restore();
            return;
        L14:
            r5 = 201326592;
            goto L15
        L10:
            r6 = -1;
            goto L11
        L22:
            return;
        L21:
            return;
        }
    }

    public static final class ActionSpec {
        public final int iconRes;
        public final int id;
        public final String label;
        public final Runnable onClick;
        public final View.OnLongClickListener onLongClick;

        public ActionSpec(int r1, int r2, String r3, Runnable r4, View.OnLongClickListener r5) {
            this.id = r1;
            this.iconRes = r2;
            this.label = r3;
            this.onClick = r4;
            this.onLongClick = r5;
        }
    }

    public static class BalanceCapsuleView extends View {
        private Text balanceText;
        private final Paint borderPaint;
        private final ButtonBounce bounce;
        private final Paint fillPaint;
        private float overColorAmount;
        private final RectF rect;
        private Drawable starDrawable;

        public BalanceCapsuleView(Context r4) {
            super(r4);
            Paint r0 = new Paint(1);
            IosFonts.onNewPaint(r0);
            this.fillPaint = r0;
            Paint r1 = new Paint(1);
            IosFonts.onNewPaint(r1);
            this.borderPaint = r1;
            this.rect = new RectF();
            this.bounce = new ButtonBounce(this);
            Drawable r5 = ContextCompat.getDrawable(r4, R$drawable.star_small_inner);
            this.starDrawable = r5;
            if (r5 == null) goto L5;
            this.starDrawable = r5.mutate();
        L5:
            r1.setStyle(Paint.Style.STROKE);
            r1.setStrokeWidth(AndroidUtilities.dpf2(0.7f));
            setClickable(true);
        }

        public void setBalanceLabel(String r4) {
            if (TextUtils.isEmpty(r4) == false) goto L5;
            this.balanceText = null;
        L6:
            requestLayout();
            invalidate();
            return;
        L5:
            this.balanceText = new Text(r4, 12.0f, IosFonts.semibold());
            goto L6
        }

        public boolean hasBalance() {
            if (this.balanceText == null) goto L6;
            return true;
        L6:
            return false;
        }

        public void setOverColorAmount(float r3) {
            float r4 = IosgramProfileV2Effects.UtilitiesClamp01(r3);
            if (Math.abs(this.overColorAmount - r4) <= 0.01f) goto L6;
            this.overColorAmount = r4;
            invalidate();
            return;
        }

        @Override // android.view.View
        protected void onMeasure(int r3, int r4) {
            if (this.balanceText != null) goto L6;
            setMeasuredDimension(0, AndroidUtilities.dp(24.0f));
            return;
        L6:
            setMeasuredDimension((int) Math.ceil(AndroidUtilities.dpf2(37.0f) + this.balanceText.getCurrentWidth()), AndroidUtilities.dp(24.0f));
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r3) {
            int r0 = r3.getActionMasked();
            if (r0 != 0) goto L5;
            this.bounce.setPressed(true);
        L10:
            return super.onTouchEvent(r3);
        L5:
            if (r0 != 1) goto L7;
        L8:
            this.bounce.setPressed(false);
            goto L10
        L7:
            if (r0 != 3) goto L10;
            goto L8
        }

        @Override // android.view.View
        protected void onDraw(Canvas r14) {
            if (this.balanceText == null) goto L24;
            int r0 = getWidth();
            int r1 = getHeight();
            if (r0 <= 0) goto L25;
            if (r1 <= 0) goto L26;
            boolean r2 = Theme.isCurrentThemeDark();
            if (r2 == false) goto L10;
            int r3 = -870573026;
        L11:
            int r4 = ColorUtils.blendARGB(r3, 805306368, this.overColorAmount);
            if (r2 == false) goto L14;
            int r5 = -1;
        L15:
            int r11 = ColorUtils.blendARGB(r5, -1, this.overColorAmount);
            if (r2 == false) goto L18;
            int r6 = 654311423;
        L19:
            int r7 = ColorUtils.blendARGB(r6, 872415231, this.overColorAmount);
            float r8 = this.bounce.getScale(0.06f);
            r14.save();
            float r9 = r0;
            float r10 = r1;
            float r12 = r10 * 0.5f;
            r14.scale(r8, r8, r9 * 0.5f, r12);
            this.rect.set(0.0f, 0.0f, r9, r10);
            this.fillPaint.setColor(r4);
            r14.drawRoundRect(this.rect, r12, r12, this.fillPaint);
            this.borderPaint.setColor(r7);
            r14.drawRoundRect(this.rect, r12, r12, this.borderPaint);
            if (this.starDrawable == null) goto L22;
            int r13 = AndroidUtilities.dp(14.0f);
            int r15 = AndroidUtilities.dp(9.0f);
            int r16 = (r1 - r13) / 2;
            this.starDrawable.setBounds(r15, r16, r15 + r13, r13 + r16);
            this.starDrawable.draw(r14);
        L22:
            this.balanceText.draw(r14, AndroidUtilities.dpf2(27.0f), r12, r11, 1.0f);
            r14.restore();
            return;
        L18:
            r6 = 335544320;
            goto L19
        L14:
            r5 = -16777216;
            goto L15
        L10:
            r3 = -419430401;
            goto L11
        L26:
            return;
        L25:
            return;
        }
    }

    public static class GlassNavButton extends View {
        public static final int ICON_BACK = 1;
        public static final int ICON_MORE = 2;
        public static final int ICON_QR = 3;
        public static final int ICON_SEARCH = 4;
        private final Paint borderPaint;
        private final ButtonBounce bounce;
        private final Path chevronPath;
        private Drawable customDrawable;
        private final Paint fillPaint;
        private final Paint glyphPaint;
        private final int iconKind;
        private String labelText;
        private float overColorAmount;
        private final RectF rect;
        private final TextPaint textPaint;

        public GlassNavButton(Context r6, int r7, String r8) {
            super(r6);
            Paint r0 = new Paint(1);
            IosFonts.onNewPaint(r0);
            this.fillPaint = r0;
            Paint r1 = new Paint(1);
            IosFonts.onNewPaint(r1);
            this.borderPaint = r1;
            Paint r2 = new Paint(1);
            IosFonts.onNewPaint(r2);
            this.glyphPaint = r2;
            TextPaint r3 = new TextPaint(1);
            IosFonts.onNewPaint(r3);
            this.textPaint = r3;
            this.rect = new RectF();
            this.chevronPath = new Path();
            this.bounce = new ButtonBounce(this);
            this.iconKind = r7;
            this.labelText = r8;
            IosFonts.paintSetTypeface(r3, IosFonts.semibold());
            IosFonts.paintSetTextSize(r3, AndroidUtilities.dpf2(16.0f));
            r1.setStyle(Paint.Style.STROKE);
            r1.setStrokeWidth(AndroidUtilities.dpf2(0.8f));
            r2.setStyle(Paint.Style.STROKE);
            r2.setStrokeCap(Paint.Cap.ROUND);
            r2.setStrokeJoin(Paint.Join.ROUND);
            if (r7 != 3) goto L8;
            Drawable r9 = ContextCompat.getDrawable(r6, R$drawable.ios_settings_qricon);
            this.customDrawable = r9;
            if (r9 == null) goto L12;
            this.customDrawable = r9.mutate();
        L12:
            setClickable(true);
            return;
        L8:
            if (r7 != 4) goto L12;
            Drawable r10 = ContextCompat.getDrawable(r6, R$drawable.ios_peer_info_buttonsearch);
            this.customDrawable = r10;
            if (r10 == null) goto L12;
            this.customDrawable = r10.mutate();
            goto L12
        }

        public void setLabelText(String r2) {
            if (TextUtils.equals(this.labelText, r2) == true) goto L6;
            this.labelText = r2;
            requestLayout();
            invalidate();
            return;
        }

        public void setOverColorAmount(float r3) {
            float r4 = IosgramProfileV2Effects.UtilitiesClamp01(r3);
            if (Math.abs(this.overColorAmount - r4) <= 0.01f) goto L6;
            this.overColorAmount = r4;
            invalidate();
            return;
        }

        @Override // android.view.View
        protected void onMeasure(int r3, int r4) {
            int r5 = AndroidUtilities.dp(38.0f);
            if (TextUtils.isEmpty(this.labelText) == true) goto L5;
            int r6 = Math.max(AndroidUtilities.dp(38.0f), ((int) Math.ceil(this.textPaint.measureText(this.labelText))) + AndroidUtilities.dp(26.0f));
        L6:
            setMeasuredDimension(r6, r5);
            return;
        L5:
            r6 = AndroidUtilities.dp(38.0f);
            goto L6
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r4) {
            if (isEnabled() == true) goto L5;
        L15:
            return false;
        L5:
            if (getAlpha() < 0.05f) goto L15;
            int r0 = r4.getActionMasked();
            if (r0 != 0) goto L9;
            this.bounce.setPressed(true);
        L14:
            return super.onTouchEvent(r4);
        L9:
            if (r0 != 1) goto L11;
        L12:
            this.bounce.setPressed(false);
            goto L14
        L11:
            if (r0 != 3) goto L14;
            goto L12
        }

        @Override // android.view.View
        protected void onDraw(Canvas r15) {
            int r0 = getWidth();
            int r1 = getHeight();
            if (r0 <= 0) goto L30;
            if (r1 <= 0) goto L31;
            boolean r2 = Theme.isCurrentThemeDark();
            if (r2 == false) goto L8;
            int r3 = -870573026;
        L9:
            if (r2 == false) goto L11;
            int r4 = 872415231;
        L13:
            if (r2 == false) goto L15;
            int r5 = -1;
        L16:
            int r6 = ColorUtils.blendARGB(r3, 939524096, this.overColorAmount);
            int r7 = ColorUtils.blendARGB(r4, 1040187391, this.overColorAmount);
            int r8 = ColorUtils.blendARGB(r5, -1, this.overColorAmount);
            float r9 = this.bounce.getScale(0.08f);
            r15.save();
            float r10 = r0;
            float r11 = r10 * 0.5f;
            float r12 = r1;
            float r13 = r12 * 0.5f;
            r15.scale(r9, r9, r11, r13);
            float r14 = AndroidUtilities.dpf2(0.6f);
            this.rect.set(r14, r14, r10 - r14, r12 - r14);
            float r16 = (r12 - (r14 * 2.0f)) * 0.5f;
            this.fillPaint.setColor(r6);
            r15.drawRoundRect(this.rect, r16, r16, this.fillPaint);
            this.borderPaint.setColor(r7);
            r15.drawRoundRect(this.rect, r16, r16, this.borderPaint);
            if (TextUtils.isEmpty(this.labelText) == true) goto L19;
            this.textPaint.setColor(r8);
            float r17 = this.textPaint.measureText(this.labelText);
            r15.drawText(this.labelText, (r10 - r17) * 0.5f, r13 - ((this.textPaint.descent() + this.textPaint.ascent()) * 0.5f), this.textPaint);
        L28:
            r15.restore();
            return;
        L19:
            int r18 = this.iconKind;
            if (r18 != 1) goto L23;
            this.glyphPaint.setStyle(Paint.Style.STROKE);
            this.glyphPaint.setStrokeWidth(AndroidUtilities.dpf2(2.3f));
            this.glyphPaint.setColor(r8);
            float r19 = r11 - AndroidUtilities.dpf2(1.0f);
            this.chevronPath.reset();
            this.chevronPath.moveTo(AndroidUtilities.dpf2(3.5f) + r19, r13 - AndroidUtilities.dpf2(7.5f));
            this.chevronPath.lineTo(r19 - AndroidUtilities.dpf2(4.5f), r13);
            this.chevronPath.lineTo(r19 + AndroidUtilities.dpf2(3.5f), r13 + AndroidUtilities.dpf2(7.5f));
            r15.drawPath(this.chevronPath, this.glyphPaint);
            goto L28
        L23:
            if (r18 != 2) goto L25;
            this.glyphPaint.setStyle(Paint.Style.FILL);
            this.glyphPaint.setColor(r8);
            float r20 = AndroidUtilities.dpf2(2.1f);
            float r21 = AndroidUtilities.dpf2(6.2f);
            r15.drawCircle(r11 - r21, r13, r20, this.glyphPaint);
            r15.drawCircle(r11, r13, r20, this.glyphPaint);
            r15.drawCircle(r11 + r21, r13, r20, this.glyphPaint);
            goto L28
        L25:
            Drawable r22 = this.customDrawable;
            if (r22 == null) goto L28;
            r22.setColorFilter(new PorterDuffColorFilter(r8, PorterDuff.Mode.SRC_IN));
            int r23 = AndroidUtilities.dp(22.0f);
            int r24 = (r0 - r23) / 2;
            int r25 = (r1 - r23) / 2;
            this.customDrawable.setBounds(r24, r25, r24 + r23, r23 + r25);
            this.customDrawable.draw(r15);
            goto L28
        L15:
            r5 = -16777216;
            goto L16
        L11:
            r4 = 436207616;
            goto L13
        L8:
            r3 = -335544321;
            goto L9
        L31:
            return;
        }
    }

    public static class InfoFieldRowView extends FrameLayout {
        private boolean collapsible;
        private boolean expanded;
        private CharSequence fullValue;
        private final TextView labelView;
        private ImageView trailingIconView;
        private final TextView valueView;

        /* JADX INFO: renamed from: -$$Nest$fputexpanded, reason: not valid java name */
        static /* bridge */ /* synthetic */ void m4003$$Nest$fputexpanded(InfoFieldRowView r0, boolean r1) {
            r0.expanded = r1;
        }

        /* JADX INFO: renamed from: -$$Nest$mapplyCollapseState, reason: not valid java name */
        static /* bridge */ /* synthetic */ void m4004$$Nest$mapplyCollapseState(InfoFieldRowView r0) {
            r0.applyCollapseState();
        }

        public InfoFieldRowView(Context r17, String r18, CharSequence r19, boolean r20, boolean r21, int r22, final Runnable r23) {
            super(r17);
            this.fullValue = r19;
            this.collapsible = r21;
            boolean r5 = Theme.isCurrentThemeDark();
            setBackground(Theme.getSelectorDrawable(false));
            setMinimumHeight(AndroidUtilities.dp(62.0f));
            LinearLayout r6 = new LinearLayout(r17);
            r6.setOrientation(1);
            if (r22 == 0) goto L5;
            int r8 = 54;
        L6:
            addView(r6, LayoutHelper.createFrame(-1, -2.0f, 16, 16.0f, 10.0f, r8, 10.0f));
            TextView r9 = new TextView(r17);
            this.labelView = r9;
            IosFonts.textViewSetTypeface(r9, IosFonts.regular());
            IosFonts.textViewSetTextSize(r9, 1, 13.0f);
            if (r5 == false) goto L9;
            int r10 = -1712591883;
        L10:
            r9.setTextColor(r10);
            r9.setText(r18);
            int r11 = -1;
            r6.addView(r9, LayoutHelper.createLinear(-1, -2));
            TextView r12 = new TextView(r17);
            this.valueView = r12;
            IosFonts.textViewSetTypeface(r12, IosFonts.regular());
            IosFonts.textViewSetTextSize(r12, 1, 17.0f);
            r12.setLineSpacing(AndroidUtilities.dpf2(2.0f), 1.0f);
            if (r20 == false) goto L13;
            r11 = IosColors.accent();
        L15:
            r12.setTextColor(r11);
            r12.setLinkTextColor(IosColors.accent());
            if ((r19 instanceof Spanned) == false) goto L18;
            r12.setMovementMethod(LinkMovementMethod.getInstance());
        L18:
            r6.addView(r12, LayoutHelper.createLinear(-1, -2, 0.0f, 2.0f, 0.0f, 0.0f));
            if (r22 == 0) goto L24;
            ImageView r2 = new ImageView(r17);
            this.trailingIconView = r2;
            r2.setScaleType(ImageView.ScaleType.CENTER);
            this.trailingIconView.setImageResource(r22);
            this.trailingIconView.setColorFilter(new PorterDuffColorFilter(IosColors.accent(), PorterDuff.Mode.SRC_IN));
            this.trailingIconView.setBackground(Theme.createSelectorDrawable(ColorUtils.setAlphaComponent(IosColors.accent(), 28), 1, AndroidUtilities.dp(18.0f)));
            if (r23 == null) goto L23;
            this.trailingIconView.setOnClickListener(new IosgramProfileV2Views$InfoFieldRowView$$ExternalSyntheticLambda0(r23));
        L23:
            addView(this.trailingIconView, LayoutHelper.createFrame(38, 38.0f, 8388629, 0.0f, 0.0f, 10.0f, 0.0f));
        L24:
            applyCollapseState();
            return;
        L13:
            if (r5 == true) goto L15;
            r11 = -16777216;
            goto L15
        L9:
            r10 = -1724105661;
            goto L10
        L5:
            r8 = 16;
            goto L6
        }

        static /* synthetic */ void lambda$new$0(Runnable r0, View r1) {
            r0.run();
        }

        private void applyCollapseState() {
            if (this.collapsible == true) goto L5;
        L30:
            this.valueView.setMaxLines(Integer.MAX_VALUE);
            this.valueView.setText(this.fullValue);
            return;
        L5:
            if (this.expanded == true) goto L30;
            CharSequence r0 = this.fullValue;
            if (r0 == null) goto L30;
            if (r0.length() <= 135) goto L30;
            int r1 = 0;
            int r2 = 0;
        L12:
            if (r1 >= this.fullValue.length()) goto L18;
            if (this.fullValue.charAt(r1) != '\n') goto L17;
            r2 = r2 + 1;
            if (r2 != 3) goto L17;
        L20:
            if (r1 > 0) goto L22;
            r1 = this.fullValue.length();
        L22:
            int r3 = Math.min(r1, 130);
        L24:
            if (r3 <= 60) goto L28;
            if (Character.isWhitespace(this.fullValue.charAt(r3 - 1)) == true) goto L28;
            r3 = r3 - 1;
        L28:
            String r4 = IosgramConfig.t(" ещё", " more");
            SpannableStringBuilder r5 = new SpannableStringBuilder(this.fullValue.subSequence(0, r3).toString().trim());
            r5.append("…");
            int r6 = r5.length();
            r5.append(r4);
            r5.setSpan(new AnonymousClass1(this), r6, r5.length(), 33);
            this.valueView.setMovementMethod(LinkMovementMethod.getInstance());
            this.valueView.setText(r5);
            return;
        L17:
            r1 = r1 + 1;
            goto L12
        L18:
            r1 = -1;
            goto L20
        }
    }

    public static class MusicIslandCapsuleView extends View {
        private Text artistText;
        private final float[] barHeightsDp;
        private final Paint barPaint;
        private final RectF barRect;
        private final float[] barVel;
        private final Paint borderPaint;
        private final ButtonBounce bounce;
        private final Path clipPath;
        private long currentDocumentId;
        private float downX;
        private float downY;
        private final Paint fillPaint;
        private long lastFrameMs;
        private int lastTickStep;
        private final Runnable longPressRunnable;
        private boolean longPressTriggered;
        private Runnable onLongPressPlaylist;
        private OnSeekListener onSeekListener;
        private float overColorAmount;
        private final Paint progressPaint;
        private final RectF rect;
        private float scrubFraction;
        private float scrubStartProgress;
        private boolean scrubbing;
        private Text titleText;
        private final int touchSlop;

        public interface OnSeekListener {
            void onSeek(float r1);
        }

        public static /* synthetic */ void $r8$lambda$3eqvbd7uoI1iESmnyNdi3lMzjuA(MusicIslandCapsuleView r0) {
            r0.lambda$new$0();
        }

        private /* synthetic */ void lambda$new$0() {
            if (this.scrubbing == false) goto L5;
            return;
        L5:
            if (this.bounce.isPressed() == false) goto L16;
            this.longPressTriggered = true;
            this.bounce.setPressed(false);
            performHapticFeedback(0);     // Catch: Throwable -> L12
        L8:
            Runnable r2 = this.onLongPressPlaylist;
            if (r2 == null) goto L17;
            r2.run();
            return;
        L17:
            return;
        }

        public MusicIslandCapsuleView(Context r4) {
            super(r4);
            this.barHeightsDp = new float[]{12.0f, 8.0f, 4.0f};
            this.barVel = new float[]{0.0f, 0.0f, 0.0f};
            Paint r0 = new Paint(1);
            IosFonts.onNewPaint(r0);
            this.fillPaint = r0;
            Paint r1 = new Paint(1);
            IosFonts.onNewPaint(r1);
            this.borderPaint = r1;
            Paint r2 = new Paint(1);
            IosFonts.onNewPaint(r2);
            this.progressPaint = r2;
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.barPaint = r3;
            this.rect = new RectF();
            this.barRect = new RectF();
            this.clipPath = new Path();
            this.bounce = new ButtonBounce(this);
            this.scrubFraction = -1.0f;
            this.lastTickStep = -1;
            this.longPressRunnable = new IosgramProfileV2Views$MusicIslandCapsuleView$$ExternalSyntheticLambda0(this);
            this.touchSlop = ViewConfiguration.get(r4).getScaledTouchSlop();
            r1.setStyle(Paint.Style.STROKE);
            r1.setStrokeWidth(AndroidUtilities.dpf2(0.7f));
            setClickable(true);
        }

        public void setOnSeekListener(OnSeekListener r1) {
            this.onSeekListener = r1;
        }

        public void setOnLongPressPlaylist(Runnable r1) {
            this.onLongPressPlaylist = r1;
        }

        public void setOverColorAmount(float r3) {
            float r4 = IosgramProfileV2Effects.UtilitiesClamp01(r3);
            if (Math.abs(this.overColorAmount - r4) <= 0.01f) goto L6;
            this.overColorAmount = r4;
            invalidate();
            return;
        }

        public boolean bindDocument(TLRPC.Document r6) {
            int r0 = 0;
            Text r1 = null;
            if (r6 != null) goto L6;
            this.currentDocumentId = 0;
            this.titleText = null;
            this.artistText = null;
            return false;
        L6:
            this.currentDocumentId = r6.id;
            if (r6.attributes != null) goto L9;
        L14:
            String r7 = null;
            String r2 = null;
        L16:
            if (TextUtils.isEmpty(r7) == false) goto L18;
            r7 = LocaleController.getString(R$string.AudioUnknownTitle);
        L18:
            this.titleText = new Text(r7, 12.0f, IosFonts.semibold());
            if (TextUtils.isEmpty(r2) == true) goto L21;
            r1 = new Text(" — " + r2, 12.0f, IosFonts.regular());
        L21:
            this.artistText = r1;
            requestLayout();
            invalidate();
            return true;
        L9:
            if (r0 >= r6.attributes.size()) goto L14;
            TLRPC.DocumentAttribute r3 = (TLRPC.DocumentAttribute) r6.attributes.get(r0);
            if ((r3 instanceof TLRPC.TL_documentAttributeAudio) == true) goto L12;
            r0 = r0 + 1;
            goto L9
        L12:
            r7 = r3.title;
            r2 = r3.performer;
            goto L16
        }

        public boolean isPlayingThisTrack() {
            if (this.currentDocumentId != 0) goto L5;
            return false;
        L5:
            MessageObject r0 = MediaController.getInstance().getPlayingMessageObject();
            if (r0 != null) goto L8;
        L15:
            return false;
        L8:
            if (r0.getDocument() == null) goto L15;
            if (r0.getDocument().id != this.currentDocumentId) goto L15;
            if (MediaController.getInstance().isMessagePaused() == true) goto L15;
            return true;
        }

        public float currentPlaybackProgress() {
            if (this.scrubbing == false) goto L8;
            float r0 = this.scrubFraction;
            if (r0 < 0.0f) goto L8;
            return r0;
        L8:
            if (this.currentDocumentId != 0) goto L10;
            return 0.0f;
        L10:
            MessageObject r1 = MediaController.getInstance().getPlayingMessageObject();
            if (r1 != null) goto L13;
        L18:
            return 0.0f;
        L13:
            if (r1.getDocument() == null) goto L18;
            if (r1.getDocument().id != this.currentDocumentId) goto L18;
            return IosgramProfileV2Effects.UtilitiesClamp01(r1.audioProgress);
        }

        @Override // android.view.View
        protected void onMeasure(int r3, int r4) {
            int r5 = Math.max(AndroidUtilities.dp(120.0f), View.MeasureSpec.getSize(r3));
            float r6 = AndroidUtilities.dpf2(37.0f);
            Text r0 = this.titleText;
            float r1 = 0.0f;
            if (r0 == null) goto L5;
            float r2 = r0.getCurrentWidth();
        L6:
            float r7 = r6 + r2;
            Text r8 = this.artistText;
            if (r8 == null) goto L9;
            r1 = r8.getCurrentWidth();
        L9:
            setMeasuredDimension(Math.min(r5, (int) Math.ceil(r7 + r1)), AndroidUtilities.dp(24.0f));
            return;
        L5:
            r2 = 0.0f;
            goto L6
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r9) {
            if (this.titleText != null) goto L5;
            return false;
        L5:
            int r0 = r9.getActionMasked();
            if (r0 != 0) goto L12;
            this.downX = r9.getX();
            this.downY = r9.getY();
            this.scrubbing = false;
            this.scrubFraction = -1.0f;
            this.lastTickStep = -1;
            this.longPressTriggered = false;
            this.bounce.setPressed(true);
            removeCallbacks(this.longPressRunnable);
            if (this.onLongPressPlaylist == null) goto L10;
            postDelayed(this.longPressRunnable, 400);
        L10:
            return true;
        L12:
            if (r0 != 2) goto L43;
            float r1 = r9.getX() - this.downX;
            float r2 = r9.getY() - this.downY;
            if (this.scrubbing == true) goto L33;
            if (this.longPressTriggered == true) goto L33;
            if (Math.abs(r1) <= this.touchSlop) goto L33;
            if (Math.abs(r1) <= (Math.abs(r2) * 1.2f)) goto L33;
            MessageObject r3 = MediaController.getInstance().getPlayingMessageObject();
            if (r3 == null) goto L33;
            if (r3.getDocument() == null) goto L33;
            if (r3.getDocument().id != this.currentDocumentId) goto L33;
            if (this.onSeekListener == null) goto L33;
            this.scrubbing = true;
            this.scrubStartProgress = IosgramProfileV2Effects.UtilitiesClamp01(r3.audioProgress);
            removeCallbacks(this.longPressRunnable);
            if (getParent() == null) goto L33;
            getParent().requestDisallowInterceptTouchEvent(true);
        L33:
            if (this.scrubbing == false) goto L63;
            float r10 = IosgramProfileV2Effects.UtilitiesClamp01(this.scrubStartProgress + (r1 / Math.max(AndroidUtilities.dp(80.0f), getWidth())));
            this.scrubFraction = r10;
            int r11 = (int) (r10 * 20.0f);
            if (r11 == this.lastTickStep) goto L38;
            this.lastTickStep = r11;
            performHapticFeedback(4);     // Catch: Throwable -> L64
        L38:
            OnSeekListener r12 = this.onSeekListener;
            if (r12 == null) goto L41;
            r12.onSeek(this.scrubFraction);
        L41:
            invalidate();
            return true;
        L63:
            return super.onTouchEvent(r9);
        L43:
            if (r0 != 1) goto L59;
            removeCallbacks(this.longPressRunnable);
            this.bounce.setPressed(false);
            if (this.scrubbing == false) goto L54;
            OnSeekListener r13 = this.onSeekListener;
            if (r13 == null) goto L51;
            float r4 = this.scrubFraction;
            if (r4 < 0.0f) goto L51;
            r13.onSeek(r4);
        L51:
            this.scrubbing = false;
            this.scrubFraction = -1.0f;
            invalidate();
            return true;
        L54:
            if (this.longPressTriggered == true) goto L56;
            performClick();
        L56:
            this.longPressTriggered = false;
            return true;
        L59:
            if (r0 != 3) goto L63;
            removeCallbacks(this.longPressRunnable);
            this.bounce.setPressed(false);
            this.scrubbing = false;
            this.scrubFraction = -1.0f;
            this.longPressTriggered = false;
            invalidate();
            return true;
        }

        @Override // android.view.View
        protected void onDraw(Canvas r23) {
            Canvas r2 = r23;
            if (this.titleText == null) goto L69;
            int r1 = getWidth();
            int r3 = getHeight();
            if (r1 <= 0) goto L70;
            if (r3 <= 0) goto L71;
            boolean r4 = Theme.isCurrentThemeDark();
            if (r4 == false) goto L10;
            int r5 = -870573026;
        L12:
            if (r4 == false) goto L14;
            int r7 = -1;
        L15:
            int r6 = ColorUtils.blendARGB(r5, 805306368, this.overColorAmount);
            int r8 = ColorUtils.blendARGB(r7, -1, this.overColorAmount);
            if (r4 == false) goto L18;
            int r9 = 654311423;
        L19:
            int r10 = ColorUtils.blendARGB(r9, 872415231, this.overColorAmount);
            float r11 = this.bounce.getScale(0.06f);
            r2.save();
            float r12 = r1;
            float r13 = 0.5f;
            float r14 = r3;
            float r15 = r14 * 0.5f;
            r2.scale(r11, r11, r12 * 0.5f, r15);
            this.rect.set(0.0f, 0.0f, r12, r14);
            this.clipPath.reset();
            this.clipPath.addRoundRect(this.rect, r15, r15, Path.Direction.CW);
            r2.save();
            r2.clipPath(this.clipPath);
            this.fillPaint.setColor(r6);
            r2.drawRect(this.rect, this.fillPaint);
            float r16 = currentPlaybackProgress();
            if (r16 <= 0.002f) goto L26;
            Paint r17 = this.progressPaint;
            if (this.overColorAmount <= 0.5f) goto L24;
            int r18 = 46;
        L25:
            r17.setColor(ColorUtils.setAlphaComponent(r8, r18));
            r23.drawRect(0.0f, 0.0f, r12 * r16, r14, this.progressPaint);
            r2 = r23;
            goto L26
        L24:
            r18 = 28;
        L26:
            r2.restore();
            this.borderPaint.setColor(r10);
            r2.drawRoundRect(this.rect, r15, r15, this.borderPaint);
            boolean r19 = isPlayingThisTrack();
            long r20 = SystemClock.uptimeMillis();
            long r21 = this.lastFrameMs;
            if (r21 != 0) goto L29;
            float r22 = 0.016f;
        L30:
            this.lastFrameMs = r20;
            double r24 = r20 / 1000.0d;
            int r25 = 0;
            boolean r110 = false;
        L31:
            float r111 = 3.0f;
            if (r25 >= 3) goto L49;
            float r112 = r13;
            float r113 = r15;
            if (r19 == false) goto L36;
            double r114 = r25;
            float r115 = (((float) ((Math.sin((((2.3d * r114) + 6.2d) * r24) + (r114 * 1.35d)) * 0.5d) + 0.5d)) * 8.5f) + 3.5f;
        L41:
            float[] r116 = this.barHeightsDp;
            float r117 = (r115 - r116[r25]) * 380.0f;
            float[] r26 = this.barVel;
            float r27 = r26[r25];
            float r28 = r27 + ((r117 - (30.0f * r27)) * r22);
            r26[r25] = r28;
            float r29 = r116[r25] + (r28 * r22);
            r116[r25] = r29;
            r116[r25] = Math.max(3.0f, Math.min(13.0f, r29));
            if (r19 == false) goto L44;
        L47:
            r110 = true;
        L48:
            r25 = r25 + 1;
            r13 = r112;
            r15 = r113;
            goto L31
        L44:
            if (Math.abs(r115 - this.barHeightsDp[r25]) > 0.12f) goto L47;
            if (Math.abs(this.barVel[r25]) <= 0.3f) goto L48;
        L36:
            if (r25 != 0) goto L38;
            r115 = 11.0f;
            goto L41
        L38:
            if (r25 != 1) goto L40;
            r115 = 7.5f;
            goto L41
        L40:
            r115 = 4.0f;
            goto L41
        L49:
            float r118 = r13;
            float r119 = r15;
            this.barPaint.setColor(r8);
            float r30 = AndroidUtilities.dpf2(2.3f);
            float r31 = AndroidUtilities.dpf2(1.6f);
            float r32 = 10.0f;
            float r33 = AndroidUtilities.dpf2(10.0f);
            float r120 = r119 + AndroidUtilities.dpf2(5.5f);
            int r34 = 0;
        L50:
            if (r34 >= 3) goto L52;
            float r121 = (r34 * (r30 + r31)) + r33;
            this.barRect.set(r121, r120 - AndroidUtilities.dpf2(this.barHeightsDp[r34]), r121 + r30, r120);
            float r122 = r30 * r118;
            r2.drawRoundRect(this.barRect, r122, r122, this.barPaint);
            r34 = r34 + 1;
            r32 = r32;
            r111 = r111;
            goto L50
        L52:
            float r35 = ((r33 + (r30 * r111)) + (r31 * 2.0f)) + AndroidUtilities.dpf2(6.0f);
            float r36 = Math.max(0.0f, (r12 - r35) - AndroidUtilities.dpf2(r32));
            if (this.artistText == null) goto L55;
            float r37 = Math.min(this.titleText.getCurrentWidth(), 0.62f * r36);
        L56:
            this.titleText.ellipsize(r37).draw(r2, r35, r119, r8, 1.0f);
            if (this.artistText == null) goto L61;
            float r38 = Math.min(this.titleText.getCurrentWidth(), r37);
            float r39 = r36 - r38;
            if (r39 <= AndroidUtilities.dpf2(14.0f)) goto L61;
            this.artistText.ellipsize(r39).draw(r23, r35 + r38, r119, ColorUtils.setAlphaComponent(r8, 195), 1.0f);
        L61:
            r23.restore();
            if (r110 == false) goto L72;
            postInvalidateOnAnimation();
            return;
        L72:
            return;
        L55:
            r37 = r36;
            goto L56
        L29:
            r22 = Math.min(0.032f, Math.max(0.001f, (r20 - r21) / 1000.0f));
            goto L30
        L18:
            r9 = 335544320;
            goto L19
        L14:
            r7 = -16777216;
            goto L15
        L10:
            r5 = -419430401;
            goto L12
        L71:
            return;
        L70:
            return;
        }
    }

    public static class PersonalChannelSectionView extends LinearLayout {
        private final AvatarDrawable avatarDrawable;
        private final BackupImageView avatarView;
        private final TextView dateView;
        private final SectionHeaderLabelView headerView;
        private final TextView previewView;
        private final TextView titleView;

        public PersonalChannelSectionView(Context r20, int r21, TLRPC.Chat r22, MessageObject r23, final Runnable r24) {
            super(r20);
            AvatarDrawable r3 = new AvatarDrawable();
            this.avatarDrawable = r3;
            setOrientation(1);
            boolean r5 = Theme.isCurrentThemeDark();
            if (r22.participants_count <= 0) goto L5;
            String r6 = LocaleController.formatPluralString("Subscribers", r22.participants_count, new Object[0]);
        L6:
            SectionHeaderLabelView r8 = new SectionHeaderLabelView(r20, IosgramConfig.t("Канал", "Channel"), r6);
            this.headerView = r8;
            addView(r8, LayoutHelper.createLinear(-1, -2));
            RoundedSectionCard r9 = new RoundedSectionCard(r20);
            FrameLayout r10 = new FrameLayout(r20);
            r10.setBackground(Theme.getSelectorDrawable(false));
            r10.setMinimumHeight(AndroidUtilities.dp(72.0f));
            r10.setOnClickListener(new IosgramProfileV2Views$PersonalChannelSectionView$$ExternalSyntheticLambda0(r24));
            View r7 = new BackupImageView(r20);
            this.avatarView = r7;
            r7.setRoundRadius(AndroidUtilities.dp(24.0f));
            r3.setInfo(r21, r22);
            r7.setForUserOrChat(r22, r3);
            r10.addView(r7, LayoutHelper.createFrame(48, 48.0f, 8388627, 14.0f, 12.0f, 0.0f, 12.0f));
            FrameLayout r4 = new FrameLayout(r20);
            TextView r11 = new TextView(r20);
            this.titleView = r11;
            IosFonts.textViewSetTypeface(r11, IosFonts.semibold());
            IosFonts.textViewSetTextSize(r11, 1, 16.0f);
            if (r5 == false) goto L9;
            int r12 = -1;
        L10:
            r11.setTextColor(r12);
            r11.setSingleLine(true);
            r11.setEllipsize(TextUtils.TruncateAt.END);
            r11.setText(r22.title);
            r4.addView(r11, LayoutHelper.createFrame(-1, -2.0f, 8388627, 0.0f, 0.0f, 64.0f, 0.0f));
            TextView r13 = new TextView(r20);
            this.dateView = r13;
            IosFonts.textViewSetTypeface(r13, IosFonts.regular());
            IosFonts.textViewSetTextSize(r13, 1, 13.0f);
            if (r5 == false) goto L13;
            int r14 = -1712591883;
        L14:
            r13.setTextColor(r14);
            r4.addView(r13, LayoutHelper.createFrame(-2, -2, 8388629));
            r10.addView(r4, LayoutHelper.createFrame(-1, -2.0f, 48, 74.0f, 13.0f, 16.0f, 0.0f));
            TextView r15 = new TextView(r20);
            this.previewView = r15;
            IosFonts.textViewSetTypeface(r15, IosFonts.regular());
            IosFonts.textViewSetTextSize(r15, 1, 14.5f);
            if (r5 == false) goto L17;
            int r1 = -1276384267;
        L18:
            r15.setTextColor(r1);
            r15.setMaxLines(2);
            r15.setEllipsize(TextUtils.TruncateAt.END);
            r10.addView(r15, LayoutHelper.createFrame(-1, -2.0f, 48, 74.0f, 35.0f, 16.0f, 12.0f));
            r9.addView(r10, LayoutHelper.createLinear(-1, -2));
            addView(r9, LayoutHelper.createLinear(-1, -2));
            bindPreview(r22, r23);
            return;
        L17:
            r1 = -1287898045;
            goto L18
        L13:
            r14 = -1724105661;
            goto L14
        L9:
            r12 = -16777216;
            goto L10
        L5:
            r6 = null;
            goto L6
        }

        static /* synthetic */ void lambda$new$0(Runnable r0, View r1) {
            r0.run();
        }

        public void bindPreview(TLRPC.Chat r6, MessageObject r7) {
            if (r6.participants_count <= 0) goto L5;
            this.headerView.setRightSubtitle(LocaleController.formatPluralString("Subscribers", r6.participants_count, new Object[0]));
        L5:
            this.titleView.setText(r6.title);
            if (r7 == null) goto L23;
            CharSequence r8 = r7.messageText;
            if (TextUtils.isEmpty(r8) == false) goto L13;
            if (r7.caption == null) goto L13;
            r8 = r7.caption;
        L13:
            if (TextUtils.isEmpty(r8) == false) goto L15;
            r8 = IosgramConfig.t("Публикация в канале", "Channel post");
        L15:
            this.previewView.setText(r8);
            if (r7.messageOwner != null) goto L18;
        L21:
            this.dateView.setVisibility(8);
            return;
        L18:
            if (r7.messageOwner.date <= 0) goto L21;
            this.dateView.setText(LocaleController.stringForMessageListDate(r7.messageOwner.date));
            this.dateView.setVisibility(0);
            return;
        L23:
            String r9 = ChatObject.getPublicUsername(r6);
            TextView r10 = this.previewView;
            if (TextUtils.isEmpty(r9) == true) goto L26;
            String r11 = "@" + r9;
        L27:
            r10.setText(r11);
            this.dateView.setVisibility(8);
            return;
        L26:
            r11 = IosgramConfig.t("Открыть канал", "Open channel");
            goto L27
        }
    }

    public static class RoundedSectionCard extends LinearLayout {
        private final Paint cardPaint;
        private final RectF cardRect;
        private final Paint dividerPaint;

        public RoundedSectionCard(Context r3) {
            super(r3);
            Paint r4 = new Paint(1);
            IosFonts.onNewPaint(r4);
            this.cardPaint = r4;
            Paint r5 = new Paint(1);
            IosFonts.onNewPaint(r5);
            this.dividerPaint = r5;
            this.cardRect = new RectF();
            setOrientation(1);
            setWillNotDraw(false);
            setClipToOutline(true);
            setOutlineProvider(new AnonymousClass1(this));
            r5.setStrokeWidth(Math.max(1.0f, AndroidUtilities.dpf2(0.55f)));
        }

        @Override // android.widget.LinearLayout, android.view.View
        protected void onDraw(Canvas r5) {
            boolean r0 = Theme.isCurrentThemeDark();
            Paint r1 = this.cardPaint;
            if (r0 == false) goto L5;
            int r2 = -14935010;
        L6:
            r1.setColor(r2);
            this.cardRect.set(0.0f, 0.0f, getWidth(), getHeight());
            r5.drawRoundRect(this.cardRect, AndroidUtilities.dpf2(24.0f), AndroidUtilities.dpf2(24.0f), this.cardPaint);
            return;
        L5:
            r2 = -1;
            goto L6
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void dispatchDraw(Canvas r11) {
            super.dispatchDraw(r11);
            boolean r0 = Theme.isCurrentThemeDark();
            Paint r1 = this.dividerPaint;
            if (r0 == false) goto L5;
            int r2 = 704643071;
        L6:
            r1.setColor(r2);
            int r3 = getChildCount();
            int r4 = 0;
        L8:
            if (r4 >= (r3 - 1)) goto L24;
            View r5 = getChildAt(r4);
            if (r5.getVisibility() == 0) goto L12;
            Canvas r6 = r11;
        L22:
            r4 = r4 + 1;
            r11 = r6;
            goto L8
        L12:
            int r7 = r4 + 1;
        L13:
            if (r7 >= r3) goto L30;
            if (getChildAt(r7).getVisibility() == 0) goto L16;
            r7 = r7 + 1;
            goto L13
        L16:
            float r8 = AndroidUtilities.dpf2(16.0f);
            if ((r5 instanceof ActionCellRowView) == true) goto L19;
        L21:
            float r9 = r5.getBottom();
            r6 = r11;
            r6.drawLine(r8, r9, getWidth(), r9, this.dividerPaint);
            goto L22
        L19:
            if (((ActionCellRowView) r5).hasLeadingIcon() == false) goto L21;
            r8 = AndroidUtilities.dpf2(54.0f);
            goto L21
        L30:
            return;
        L24:
            return;
        L5:
            r2 = 369098752;
            goto L6
        }
    }

    public static class SectionHeaderLabelView extends FrameLayout {
        private final TextView leftView;
        private final TextView rightView;

        public SectionHeaderLabelView(Context r12, String r13, String r14) {
            super(r12);
            if (Theme.isCurrentThemeDark() == false) goto L5;
            int r0 = -1712591883;
        L6:
            TextView r1 = new TextView(r12);
            this.leftView = r1;
            IosFonts.textViewSetTypeface(r1, IosFonts.regular());
            IosFonts.textViewSetTextSize(r1, 1, 13.0f);
            r1.setTextColor(r0);
            r1.setText(r13.toUpperCase());
            addView(r1, LayoutHelper.createFrame(-2, -2.0f, 8388691, 16.0f, 4.0f, 16.0f, 6.0f));
            TextView r15 = new TextView(r12);
            this.rightView = r15;
            IosFonts.textViewSetTypeface(r15, IosFonts.regular());
            IosFonts.textViewSetTextSize(r15, 1, 13.0f);
            r15.setTextColor(r0);
            if (TextUtils.isEmpty(r14) == true) goto L9;
            r15.setText(r14);
        L10:
            addView(r15, LayoutHelper.createFrame(-2, -2.0f, 8388693, 16.0f, 4.0f, 16.0f, 6.0f));
            return;
        L9:
            r15.setVisibility(8);
            goto L10
        L5:
            r0 = -1724105661;
            goto L6
        }

        public void setRightSubtitle(String r3) {
            boolean r0 = TextUtils.isEmpty(r3);
            TextView r1 = this.rightView;
            if (r0 == false) goto L6;
            r1.setVisibility(8);
            return;
        L6:
            r1.setText(r3);
            this.rightView.setVisibility(0);
        }
    }

    private IosgramProfileV2Views() {
    }
}
