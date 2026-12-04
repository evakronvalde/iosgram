package org.telegram.ui.iosgram;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Parcelable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import androidx.core.widget.NestedScrollView;
import java.io.File;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Iterator;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Components.Switch;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosListIcons;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramExportSheet extends BottomSheet {
    private static final int BACKDROP_SCALE = 10;
    private static final int STATE_COUNTING = 1;
    private static final int STATE_DONE = 4;
    private static final int STATE_OPTIONS = 0;
    private static final int STATE_READY = 2;
    private static final int STATE_WRITING = 3;
    private final int account;
    private Bitmap backdrop;
    private final LinearLayout content;
    private final long dialogId;
    private IosgramExport export;
    private final ArrayList<File> files;
    private final BaseFragment fragment;
    private final IosgramExport.Options options;
    private final TextView primary;
    private String progressText;
    private int rowIconColor;
    private int rowIconGlyph;
    private boolean saved;
    private final NestedScrollView scroll;
    private final SheetView sheet;
    private final RadialProgressView spinner;
    private int state;
    private final TextView status;

    private static class CheckCircle extends View {
        private final Paint fill;
        private final PathMeasure measure;
        private final Path part;
        private final Path path;
        private float progress;
        private final Paint stroke;

        /* JADX INFO: renamed from: $r8$lambda$r_3x-Akg1qgg0eOcx_u8D--eXKE, reason: not valid java name */
        public static /* synthetic */ void m3759$r8$lambda$r_3xAkg1qgg0eOcx_u8DeXKE(CheckCircle r0, ValueAnimator r1) {
            r0.lambda$animateIn$0(r1);
        }

        CheckCircle(Context r3) {
            super(r3);
            Paint r4 = new Paint(1);
            IosFonts.onNewPaint(r4);
            this.fill = r4;
            Paint r1 = new Paint(1);
            IosFonts.onNewPaint(r1);
            this.stroke = r1;
            this.path = new Path();
            this.measure = new PathMeasure();
            this.part = new Path();
            this.progress = 1.0f;
            r4.setColor(-13318311);
            r1.setColor(-1);
            r1.setStyle(Paint.Style.STROKE);
            r1.setStrokeWidth(AndroidUtilities.dp(6.0f));
            r1.setStrokeCap(Paint.Cap.ROUND);
            r1.setStrokeJoin(Paint.Join.ROUND);
        }

        void animateIn() {
            this.progress = 0.0f;
            setScaleX(0.6f);
            setScaleY(0.6f);
            animate().scaleX(1.0f).scaleY(1.0f).setDuration(380).setInterpolator(new OvershootInterpolator(2.0f)).start();
            ValueAnimator r0 = ValueAnimator.ofFloat(new float[]{0.0f, 1.0f});
            r0.setStartDelay(160);
            r0.setDuration(320);
            r0.addUpdateListener(new IosgramExportSheet$CheckCircle$$ExternalSyntheticLambda0(this));
            r0.start();
        }

        private /* synthetic */ void lambda$animateIn$0(ValueAnimator r1) {
            this.progress = ((Float) r1.getAnimatedValue()).floatValue();
            invalidate();
        }

        @Override // android.view.View
        protected void onDraw(Canvas r7) {
            float r0 = getWidth();
            float r1 = getHeight();
            r7.drawCircle(r0 / 2.0f, r1 / 2.0f, Math.min(r0, r1) / 2.0f, this.fill);
            this.path.reset();
            this.path.moveTo(0.29f * r0, 0.52f * r1);
            this.path.lineTo(0.44f * r0, 0.67f * r1);
            this.path.lineTo(r0 * 0.72f, r1 * 0.36f);
            this.measure.setPath(this.path, false);
            this.part.reset();
            PathMeasure r2 = this.measure;
            r2.getSegment(0.0f, r2.getLength() * this.progress, this.part, true);
            r7.drawPath(this.part, this.stroke);
        }
    }

    private static class CheckMark extends View {
        private final Paint p;
        private final Path path;

        CheckMark(Context r2) {
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.p = r3;
            this.path = new Path();
            r3.setStyle(Paint.Style.STROKE);
            r3.setStrokeWidth(AndroidUtilities.dp(2.2f));
            r3.setStrokeCap(Paint.Cap.ROUND);
            r3.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override // android.view.View
        protected void onDraw(Canvas r6) {
            this.p.setColor(IosgramExportSheet.accent());
            float r0 = getWidth();
            float r1 = getHeight();
            this.path.reset();
            this.path.moveTo(0.18f * r0, 0.52f * r1);
            this.path.lineTo(0.4f * r0, 0.74f * r1);
            this.path.lineTo(r0 * 0.84f, r1 * 0.26f);
            r6.drawPath(this.path, this.p);
        }
    }

    private static class Chevron extends View {
        private final Paint p;

        Chevron(Context r2) {
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.p = r3;
            r3.setStyle(Paint.Style.STROKE);
            r3.setStrokeWidth(AndroidUtilities.dp(2.0f));
            r3.setStrokeCap(Paint.Cap.ROUND);
            r3.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override // android.view.View
        protected void onDraw(Canvas r11) {
            Paint r0 = this.p;
            if (IosgramExportSheet.isDark() == false) goto L5;
            int r1 = 1307306997;
        L6:
            r0.setColor(r1);
            float r2 = getWidth();
            float r3 = getHeight();
            float r4 = r2 * 0.2f;
            float r6 = r2 * 0.8f;
            float r7 = r3 * 0.5f;
            r11.drawLine(r4, r3 * 0.12f, r6, r7, this.p);
            r11.drawLine(r6, r7, r4, r3 * 0.88f, this.p);
            return;
        L5:
            r1 = 1295793219;
            goto L6
        }
    }

    private static class CloseButton extends View {
        private final Paint fill;
        private final Paint stroke;

        CloseButton(Context r2) {
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.fill = r3;
            Paint r4 = new Paint(1);
            IosFonts.onNewPaint(r4);
            this.stroke = r4;
            r4.setStyle(Paint.Style.STROKE);
            r4.setStrokeCap(Paint.Cap.ROUND);
            r4.setStrokeWidth(AndroidUtilities.dp(2.2f));
            if (IosgramExportSheet.isDark() == false) goto L5;
            int r5 = 536870911;
        L6:
            setBackground(Theme.createCircleSelectorDrawable(r5, 0, 0));
            return;
        L5:
            r5 = 335544320;
            goto L6
        }

        @Override // android.view.View
        protected void onDraw(Canvas r11) {
            float r0 = getWidth() / 2.0f;
            float r2 = getHeight() / 2.0f;
            Paint r1 = this.fill;
            if (IosgramExportSheet.isDark() == false) goto L5;
            int r3 = 1031173760;
        L6:
            r1.setColor(r3);
            r11.drawCircle(r0, r2, Math.min(r0, r2), this.fill);
            Paint r4 = this.stroke;
            if (IosgramExportSheet.isDark() == false) goto L9;
            int r5 = -1315851;
        L10:
            r4.setColor(r5);
            float r6 = AndroidUtilities.dp(6.5f);
            float r7 = r0 - r6;
            float r8 = r2 - r6;
            float r9 = r0 + r6;
            float r10 = r2 + r6;
            r11.drawLine(r7, r8, r9, r10, this.stroke);
            r11.drawLine(r9, r8, r7, r10, this.stroke);
            return;
        L9:
            r5 = -12829629;
            goto L10
        L5:
            r3 = 527857280;
            goto L6
        }
    }

    private static class Segmented extends View {
        private ValueAnimator animator;
        private final String[] items;
        private final Utilities.Callback<Integer> onSelect;
        private float pos;
        private final RectF r;
        private int selected;
        private final TextPaint textPaint;
        private final Paint thumb;
        private final Paint track;

        public static /* synthetic */ void $r8$lambda$c6GnkWS65NJibiBIJtcR6WJjKh0(Segmented r0, ValueAnimator r1) {
            r0.lambda$onTouchEvent$0(r1);
        }

        public static /* synthetic */ void $r8$lambda$g3PaUiJpX4bF9BFxabKwVGnopQU(Segmented r0, int r1) {
            r0.lambda$onTouchEvent$1(r1);
        }

        Segmented(Context r4, String[] r5, int r6, Utilities.Callback<Integer> r7) {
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
            IosFonts.paintSetTextSize(r1, AndroidUtilities.dp(14.0f));
            r9.setShadowLayer(AndroidUtilities.dp(4.0f), 0.0f, AndroidUtilities.dp(1.5f), 520093696);
            if (Build.VERSION.SDK_INT >= 28) goto L6;
            setLayerType(1, null);
            return;
        }

        @Override // android.view.View
        public void setEnabled(boolean r1) {
            super.setEnabled(r1);
            if (r1 == false) goto L5;
            float r2 = 1.0f;
        L6:
            setAlpha(r2);
            return;
        L5:
            r2 = 0.5f;
            goto L6
        }

        @Override // android.view.View
        protected void onDraw(Canvas r11) {
            float r0 = getHeight();
            float r1 = getWidth();
            Paint r2 = this.track;
            if (IosgramExportSheet.isDark() == false) goto L5;
            int r3 = 1031173760;
        L6:
            r2.setColor(r3);
            this.r.set(0.0f, 0.0f, r1, r0);
            float r4 = r0 / 2.0f;
            r11.drawRoundRect(this.r, r4, r4, this.track);
            float r5 = (r1 - AndroidUtilities.dp(4.0f)) / this.items.length;
            float r6 = AndroidUtilities.dp(2.0f);
            Paint r7 = this.thumb;
            if (IosgramExportSheet.isDark() == false) goto L9;
            int r8 = -10263706;
        L10:
            r7.setColor(r8);
            RectF r9 = this.r;
            float r10 = this.pos;
            r9.set((r5 * r10) + r6, r6, ((r10 + 1.0f) * r5) + r6, r0 - r6);
            float r12 = (r0 - (r6 * 2.0f)) / 2.0f;
            r11.drawRoundRect(this.r, r12, r12, this.thumb);
            int r13 = 0;
        L12:
            if (r13 >= this.items.length) goto L22;
            if (r13 != this.selected) goto L16;
            boolean r14 = true;
        L17:
            TextPaint r15 = this.textPaint;
            if (r14 == false) goto L20;
            Typeface r16 = IosFonts.semibold();
        L21:
            IosFonts.paintSetTypeface(r15, r16);
            this.textPaint.setColor(IosgramExportSheet.textColor());
            r11.drawText(this.items[r13], ((r13 * r5) + r6) + ((r5 - this.textPaint.measureText(this.items[r13])) / 2.0f), r4 - ((this.textPaint.descent() + this.textPaint.ascent()) / 2.0f), this.textPaint);
            r13 = r13 + 1;
            goto L12
        L20:
            r16 = IosFonts.medium();
            goto L21
        L16:
            r14 = false;
            goto L17
        L22:
            return;
        L9:
            r8 = -1;
            goto L10
        L5:
            r3 = 527857280;
            goto L6
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r6) {
            if (isEnabled() == true) goto L6;
            return false;
        L6:
            if (r6.getAction() != 1) goto L13;
            final int r7 = Math.max(0, Math.min(this.items.length - 1, (int) (r6.getX() / (getWidth() / this.items.length))));
            if (r7 == this.selected) goto L13;
            float r0 = this.pos;
            this.selected = r7;
            ValueAnimator r3 = this.animator;
            if (r3 == null) goto L12;
            r3.cancel();
        L12:
            ValueAnimator r1 = ValueAnimator.ofFloat(new float[]{r0, r7});
            this.animator = r1;
            r1.setDuration(260);
            this.animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            this.animator.addUpdateListener(new IosgramExportSheet$Segmented$$ExternalSyntheticLambda0(this));
            this.animator.start();
            performHapticFeedback(3);
            postDelayed(new IosgramExportSheet$Segmented$$ExternalSyntheticLambda1(this, r7), 220);
        L13:
            return true;
        }

        private /* synthetic */ void lambda$onTouchEvent$0(ValueAnimator r1) {
            this.pos = ((Float) r1.getAnimatedValue()).floatValue();
            invalidate();
        }

        private /* synthetic */ void lambda$onTouchEvent$1(int r1) {
            this.onSelect.run(Integer.valueOf(r1));
        }
    }

    private class SheetView extends FrameLayout {
        private final Paint bitmapPaint;
        private final Path clip;
        private final int[] loc;
        private final RectF rect;
        final /* synthetic */ IosgramExportSheet this$0;
        private final Paint tint;

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r1) {
            return true;
        }

        SheetView(final IosgramExportSheet r3, Context r4) {
            this.this$0 = r3;
            super(r4);
            this.clip = new Path();
            this.rect = new RectF();
            Paint r5 = new Paint(1);
            IosFonts.onNewPaint(r5);
            this.tint = r5;
            Paint r6 = new Paint(2);
            IosFonts.onNewPaint(r6);
            this.bitmapPaint = r6;
            this.loc = new int[2];
            setWillNotDraw(false);
            setClipToOutline(true);
            setOutlineProvider(new AnonymousClass1(this, r3));
            if (IosgramMaterial.isSolid() == true) goto L6;
            ColorMatrix r2 = new ColorMatrix();
            r2.setSaturation(1.9f);
            r6.setColorFilter(new ColorMatrixColorFilter(r2));
            return;
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r4, int r5) {
            if (View.MeasureSpec.getSize(r4) <= AndroidUtilities.dp(600.0f)) goto L5;
            r4 = View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(540.0f), 1073741824);
        L5:
            int r6 = (View.MeasureSpec.getSize(r5) - AndroidUtilities.statusBarHeight) - AndroidUtilities.dp(10.0f);
            super.onMeasure(r4, View.MeasureSpec.makeMeasureSpec(Math.max(AndroidUtilities.dp(200.0f), r6), 1073741824));
        }

        @Override // android.view.View
        public void setTranslationY(float r1) {
            super.setTranslationY(r1);
            invalidate();
        }

        @Override // android.view.View
        protected void onDraw(Canvas r8) {
            float r0 = AndroidUtilities.dp(38.0f);
            this.rect.set(0.0f, 0.0f, getWidth(), getHeight() + r0);
            this.clip.reset();
            this.clip.addRoundRect(this.rect, r0, r0, Path.Direction.CW);
            r8.save();
            r8.clipPath(this.clip);
            if (IosgramExportSheet.m3758$$Nest$fgetbackdrop(this.this$0) != null) goto L5;
        L7:
            this.tint.setColor(IosgramExportSheet.sheetOpaque());
        L8:
            r8.drawRect(0.0f, 0.0f, getWidth(), getHeight(), this.tint);
            r8.restore();
            return;
        L5:
            if (IosgramExportSheet.m3758$$Nest$fgetbackdrop(this.this$0).isRecycled() == true) goto L7;
            getLocationOnScreen(this.loc);
            r8.save();
            int[] r1 = this.loc;
            r8.translate(-r1[0], -r1[1]);
            r8.scale(10.0f, 10.0f);
            r8.drawBitmap(IosgramExportSheet.m3758$$Nest$fgetbackdrop(this.this$0), 0.0f, 0.0f, this.bitmapPaint);
            r8.restore();
            this.tint.setColor(IosgramExportSheet.sheetTint());
            goto L8
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void dispatchDraw(Canvas r2) {
            r2.save();
            r2.clipPath(this.clip);
            super.dispatchDraw(r2);
            r2.restore();
        }
    }

    /* JADX INFO: renamed from: $r8$lambda$-yfDoEI7_recSqRugy_bvJycu80, reason: not valid java name */
    public static /* synthetic */ void m3738$r8$lambda$yfDoEI7_recSqRugy_bvJycu80(IosgramExportSheet r0, int[] r1, Integer r2) {
        r0.lambda$buildOptions$7(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$1ogtvxVoMDDPLT-z7s2sp5_JvLY, reason: not valid java name */
    public static /* synthetic */ void m3739$r8$lambda$1ogtvxVoMDDPLTz7s2sp5_JvLY(IosgramExportSheet r0, Boolean r1) {
        r0.lambda$buildOptions$15(r1);
    }

    public static /* synthetic */ void $r8$lambda$2JQpWSxqLfpUma7OC3Yo8uzSBJ8(IosgramExportSheet r0, View r1) {
        r0.lambda$new$0(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$2dD33FMvbOdS_-p-6sEmbah1RjQ, reason: not valid java name */
    public static /* synthetic */ void m3740$r8$lambda$2dD33FMvbOdS_p6sEmbah1RjQ(IosgramExportSheet r0, View r1) {
        r0.lambda$buildOptions$23(r1);
    }

    public static /* synthetic */ void $r8$lambda$5KYSIOxfXpcY9GNOYnuanz0mP6Y(IosgramExportSheet r0, Boolean r1) {
        r0.lambda$buildOptions$9(r1);
    }

    public static /* synthetic */ void $r8$lambda$6SFbxAnHvc9lxUlC1Q7WtNy8Jlo(IosgramExportSheet r0, View r1) {
        r0.lambda$new$4(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$6b-wuHkLwz5xnRG3GoshMbSH8-I, reason: not valid java name */
    public static /* synthetic */ void m3741$r8$lambda$6bwuHkLwz5xnRG3GoshMbSH8I(IosgramExportSheet r0, Boolean r1) {
        r0.lambda$buildOptions$11(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$AGw-KU0azLLM7coS1Feix1-13QY, reason: not valid java name */
    public static /* synthetic */ void m3742$r8$lambda$AGwKU0azLLM7coS1Feix113QY(IosgramExportSheet r0) {
        r0.lambda$buildDone$26();
    }

    /* JADX INFO: renamed from: $r8$lambda$D6bHrfYI6Sv_oU-BmT84Z0U9mVY, reason: not valid java name */
    public static /* synthetic */ void m3743$r8$lambda$D6bHrfYI6Sv_oUBmT84Z0U9mVY(IosgramExportSheet r0, Boolean r1) {
        r0.lambda$buildOptions$21(r1);
    }

    public static /* synthetic */ void $r8$lambda$Dp5brbIZZcQMrk8ONS7lM1_Jqug(IosgramExportSheet r0, IosgramExport r1, IosgramExportWriters.Look r2, ArrayList r3) {
        r0.lambda$write$34(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$EF0ld0BUuf5zn9SAElx3ECg5QMo(IosgramExportSheet r0) {
        r0.lambda$pickLimit$39();
    }

    public static /* synthetic */ void $r8$lambda$KDLNAaFx0deIbD3Gy8u4Q2CrQ7o(IosgramExportSheet r0, Integer r1) {
        r0.lambda$pickSplit$41(r1);
    }

    public static /* synthetic */ void $r8$lambda$KFiWoCEIoDOVJsJF_8SnkWLhMbU(IosgramExportSheet r0, Boolean r1) {
        r0.lambda$buildOptions$10(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$LMbySWv0NoOpaQezkfOgMD-RXLg, reason: not valid java name */
    public static /* synthetic */ void m3744$r8$lambda$LMbySWv0NoOpaQezkfOgMDRXLg(IosgramExportSheet r0, Boolean r1) {
        r0.lambda$buildOptions$18(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$McIaTC_YiJj5TIZ-sgFH3UBKgf0, reason: not valid java name */
    public static /* synthetic */ void m3745$r8$lambda$McIaTC_YiJj5TIZsgFH3UBKgf0(IosgramExportSheet r0) {
        r0.lambda$pickSplit$42();
    }

    public static /* synthetic */ void $r8$lambda$N6BRJ8f17LeLJ4v4IdWW2bdYNPI(IosgramExportSheet r0, Boolean r1) {
        r0.lambda$buildOptions$16(r1);
    }

    public static /* synthetic */ void $r8$lambda$NoY1Sc0Fn80VEq0UrFOwe_obh7Q(IosgramExportSheet r0, View r1) {
        r0.pickSplit(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$P9-4u3mKp9AtLSwyEHK03JgI6fU, reason: not valid java name */
    public static /* synthetic */ void m3746$r8$lambda$P94u3mKp9AtLSwyEHK03JgI6fU(IosgramExportSheet r0, Boolean r1) {
        r0.lambda$buildOptions$20(r1);
    }

    public static /* synthetic */ void $r8$lambda$PIOeR3GqQx5BbU5XCWwnlsCTGuQ(IosgramExportSheet r0) {
        r0.lambda$buildDone$27();
    }

    public static /* synthetic */ void $r8$lambda$QB4mIxInoyGWIGbBZjvGJoECxLc(IosgramExportSheet r0, int r1) {
        r0.lambda$rebuild$6(r1);
    }

    public static /* synthetic */ void $r8$lambda$QUrno8kREcmzavUrDSgKmys2hzw(IosgramExportSheet r0, int r1) {
        r0.lambda$pickSplit$40(r1);
    }

    public static /* synthetic */ void $r8$lambda$SXWVj9wb345A6enQ0C6nFhqVxhU(IosgramExportSheet r0, IosgramExport r1) {
        r0.lambda$count$31(r1);
    }

    public static /* synthetic */ void $r8$lambda$THoupTXVXbvyrPGGHRlvumT9IAE(IosgramExportSheet r0) {
        r0.lambda$buildOptions$24();
    }

    /* JADX INFO: renamed from: $r8$lambda$UM_065KZ5G7f56a1jG61Cc-Br0g, reason: not valid java name */
    public static /* synthetic */ void m3747$r8$lambda$UM_065KZ5G7f56a1jG61CcBr0g(IosgramExportSheet r0) {
        r0.lambda$count$29();
    }

    public static /* synthetic */ void $r8$lambda$XE28uKiCxak0WEtst8VvT8C_Ux0(IosgramExportSheet r0, View r1) {
        r0.lambda$buildOptions$22(r1);
    }

    public static /* synthetic */ void $r8$lambda$XVOvRq785RleKEDmPOTyJ99Ca1I(IosgramExportSheet r0) {
        r0.saveAll();
    }

    /* JADX INFO: renamed from: $r8$lambda$YKkcH_a-wIhurRpk9cAzusUnFFI, reason: not valid java name */
    public static /* synthetic */ void m3748$r8$lambda$YKkcH_awIhurRpk9cAzusUnFFI(IosgramExportSheet r0) {
        r0.shareAll();
    }

    public static /* synthetic */ void $r8$lambda$_0ensl1_267EQFYO8nRf1ycY0yU(IosgramExportSheet r0) {
        r0.lambda$buildOptions$14();
    }

    public static /* synthetic */ void $r8$lambda$a2iq8bBTyVXefKRazLprXWWWlcc(IosgramExportSheet r0, IosgramExport r1, int r2, int r3, int r4) {
        r0.lambda$count$28(r1, r2, r3, r4);
    }

    /* JADX INFO: renamed from: $r8$lambda$aI1V-CZRcyHtTjIZNVXj2BoRtnA, reason: not valid java name */
    public static /* synthetic */ void m3749$r8$lambda$aI1VCZRcyHtTjIZNVXj2BoRtnA(IosgramExportSheet r0, int r1) {
        r0.lambda$pickLimit$37(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$c-eKhV1ZOk8QfyxO1tISygdnxRg, reason: not valid java name */
    public static /* synthetic */ void m3750$r8$lambda$ceKhV1ZOk8QfyxO1tISygdnxRg(IosgramExportSheet r0, File r1, View r2) {
        r0.lambda$buildDone$25(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$fmtA7GaJpSBRMunK4rxT_mc_Bi0(IosgramExportSheet r0, boolean r1, int r2, int r3, int r4) {
        r0.lambda$pickDate$36(r1, r2, r3, r4);
    }

    /* JADX INFO: renamed from: $r8$lambda$fohhx-fH8V5DCm2uz2csDTB4YGU, reason: not valid java name */
    public static /* synthetic */ void m3751$r8$lambda$fohhxfH8V5DCm2uz2csDTB4YGU(IosgramExportSheet r0, int[] r1, Uri r2) {
        r0.lambda$saveAll$35(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$hEwEUVVFRmz3ffIVZHRV_CjOna4(IosgramExportSheet r0) {
        r0.lambda$buildOptions$13();
    }

    /* JADX INFO: renamed from: $r8$lambda$iGFtn6sxTmG-XO5PaglH0EQrc3s, reason: not valid java name */
    public static /* synthetic */ void m3752$r8$lambda$iGFtn6sxTmGXO5PaglH0EQrc3s(IosgramExportSheet r0) {
        r0.lambda$buildOptions$12();
    }

    public static /* synthetic */ void $r8$lambda$jf3nEqgV5igOurPIdNFJ6cy47EI(IosgramExportSheet r0, IosgramExport r1, Throwable r2) {
        r0.lambda$count$30(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$mO-h8er2RNxIqwKpgnw-Iwmr8ng, reason: not valid java name */
    public static /* synthetic */ void m3753$r8$lambda$mOh8er2RNxIqwKpgnwIwmr8ng(IosgramExportSheet r0, View r1) {
        r0.pickLimit(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$miyS0-Z1EB25HJtWLOa8IA6mNc4, reason: not valid java name */
    public static /* synthetic */ void m3754$r8$lambda$miyS0Z1EB25HJtWLOa8IA6mNc4(IosgramExportSheet r0, Boolean r1) {
        r0.lambda$buildOptions$19(r1);
    }

    public static /* synthetic */ void $r8$lambda$oBIqPIKgH61qYyc5iUjdpsybtns(IosgramExportSheet r0, Boolean r1) {
        r0.lambda$buildOptions$17(r1);
    }

    public static /* synthetic */ void $r8$lambda$sgLD2Iy0u_Z_COTmxh56FEa8xBk(IosgramExportSheet r0, Boolean r1) {
        r0.lambda$buildOptions$8(r1);
    }

    public static /* synthetic */ void $r8$lambda$tEcXmEoMi2fNxXPz_b8PCJtVOXM(IosgramExportSheet r0, IosgramExport r1, int r2, int r3, int r4) {
        r0.lambda$write$32(r1, r2, r3, r4);
    }

    /* JADX INFO: renamed from: $r8$lambda$uI8EE0DRgV3oy_aa47oc-mhU4IY, reason: not valid java name */
    public static /* synthetic */ void m3755$r8$lambda$uI8EE0DRgV3oy_aa47ocmhU4IY(IosgramExportSheet r0, IosgramExport r1, Throwable r2, ArrayList r3) {
        r0.lambda$write$33(r1, r2, r3);
    }

    /* JADX INFO: renamed from: $r8$lambda$yL1ShsTGHpn3P8powpDEXg1bd-E, reason: not valid java name */
    public static /* synthetic */ void m3756$r8$lambda$yL1ShsTGHpn3P8powpDEXg1bdE(IosgramExportSheet r0) {
        r0.lambda$dismiss$5();
    }

    /* JADX INFO: renamed from: $r8$lambda$z5Grk6UkNNo7bMGzrX-Xb4anqVM, reason: not valid java name */
    public static /* synthetic */ void m3757$r8$lambda$z5Grk6UkNNo7bMGzrXXb4anqVM(IosgramExportSheet r0, Integer r1) {
        r0.lambda$pickLimit$38(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetbackdrop, reason: not valid java name */
    static /* bridge */ /* synthetic */ Bitmap m3758$$Nest$fgetbackdrop(IosgramExportSheet r0) {
        return r0.backdrop;
    }

    static /* synthetic */ boolean lambda$new$1(View r0, MotionEvent r1) {
        return true;
    }

    static /* synthetic */ boolean lambda$new$2(View r0, MotionEvent r1) {
        return true;
    }

    static boolean isDark() {
        return Theme.isCurrentThemeDark();
    }

    static int textColor() {
        if (isDark() == false) goto L6;
        return -1;
    L6:
        return -16777216;
    }

    static int secondaryColor() {
        if (isDark() == false) goto L6;
        return -1712591883;
    L6:
        return -1724105661;
    }

    static int cardColor() {
        if (isDark() == false) goto L6;
        return 452984831;
    L6:
        return -1275068417;
    }

    static int sheetTint() {
        return IosgramMaterial.blurTint(isDark());
    }

    static int edgeColor() {
        if (isDark() == false) goto L5;
        int r0 = -14803425;
    L7:
        return (r0 & 16777215) | (-268435456);
    L5:
        r0 = -855307;
        goto L7
    }

    static int sheetOpaque() {
        if (isDark() == false) goto L6;
        return -14935010;
    L6:
        return -855305;
    }

    static int separatorColor() {
        if (isDark() == false) goto L6;
        return 1549030488;
    L6:
        return 1245461571;
    }

    static int accent() {
        return IosColors.accent();
    }

    public static void show(BaseFragment r3, long r4) {
        if (r3 != null) goto L4;
        return;
    L4:
        if (r3.getParentActivity() != null) goto L6;
        return;
    L6:
        if (IosgramExport.isProtected(r3.getCurrentAccount(), r4) == false) goto L9;
        AlertDialog.Builder r5 = new AlertDialog.Builder(r3.getParentActivity(), r3.getResourceProvider());
        r5.setTitle(IosgramConfig.t("Экспорт чата", "Export Chat"));
        r5.setMessage(IosgramConfig.t("В этом чате запрещено копирование и пересылка, поэтому экспорт недоступен.", "Copying and forwarding are restricted in this chat, so it can’t be exported."));
        r5.setPositiveButton(IosgramConfig.t("ОК", "OK"), null);
        r3.showDialog(r5.create());
        return;
    L9:
        IosgramConfig.prefs().edit().putBoolean("export_opened", true).apply();
        IosgramExport.queue().postRunnable(new IosgramExportSheet$$ExternalSyntheticLambda10());
        r3.showDialog(new IosgramExportSheet(r3, r4));
    }

    private IosgramExportSheet(BaseFragment r26, long r27) {
        super(r26.getParentActivity(), false, r26.getResourceProvider());
        this.state = 0;
        this.files = new ArrayList();
        this.progressText = "";
        this.fragment = r26;
        int r4 = r26.getCurrentAccount();
        this.account = r4;
        this.dialogId = r27;
        IosgramExport.Options r6 = IosgramExport.Options.load();
        this.options = r6;
        Context r7 = getContext();
        this.backdrop = captureBackdrop(r26.getParentActivity());
        IosgramExport r3 = new IosgramExport(r4, r27, r6);
        this.export = r3;
        if (r3.canStats() == true) goto L5;
        r6.stats = false;
    L5:
        setDimBehindAlpha(92);
        fixNavigationBar(sheetOpaque());
        SheetView r1 = new SheetView(this, r7);
        this.sheet = r1;
        this.containerView = r1;
        FrameLayout r2 = new FrameLayout(r7);
        LinearLayout r5 = new LinearLayout(r7);
        r5.setOrientation(1);
        r5.setGravity(1);
        TextView r8 = text(17.0f, IosFonts.semibold(), textColor());
        r8.setText(IosgramConfig.t("Экспорт чата", "Export Chat"));
        r8.setGravity(17);
        r5.addView(r8, LayoutHelper.createLinear(-2, -2, 1));
        TextView r9 = text(13.0f, IosFonts.regular(), secondaryColor());
        r9.setSingleLine(true);
        r9.setEllipsize(TextUtils.TruncateAt.END);
        r9.setText(this.export.title);
        r9.setGravity(17);
        r5.addView(r9, LayoutHelper.createLinear(-2, -2, 1));
        r2.addView(r5, LayoutHelper.createFrame(-1, -2.0f, 17, 64.0f, 0.0f, 64.0f, 0.0f));
        CloseButton r10 = new CloseButton(r7);
        r10.setOnClickListener(new IosgramExportSheet$$ExternalSyntheticLambda41(this));
        r10.setContentDescription(IosgramConfig.t("Закрыть", "Close"));
        r2.addView(r10, LayoutHelper.createFrame(44, 44.0f, 19, 14.0f, 0.0f, 0.0f, 0.0f));
        r2.setOnTouchListener(new IosgramExportSheet$$ExternalSyntheticLambda42());
        View r11 = new View(r7);
        r11.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{edgeColor(), edgeColor() & (-788529153), edgeColor() & 16777215}));
        r1.addView(r11, LayoutHelper.createFrame(-1, 104, 48));
        r1.addView(r2, LayoutHelper.createFrame(-1, 64.0f, 48, 0.0f, 6.0f, 0.0f, 0.0f));
        View r12 = new NestedScrollView(r7);
        this.scroll = r12;
        r12.setVerticalScrollBarEnabled(false);
        r12.setClipToPadding(false);
        r12.setPadding(0, AndroidUtilities.dp(70.0f), 0, AndroidUtilities.dp(130.0f));
        LinearLayout r13 = new LinearLayout(r7);
        this.content = r13;
        r13.setOrientation(1);
        r12.addView(r13, new FrameLayout.LayoutParams(-1, -2));
        r1.addView(r12, 0, LayoutHelper.createFrame(-1, -1, 48));
        LinearLayout r14 = new LinearLayout(r7);
        r14.setOrientation(1);
        r14.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f));
        r14.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{edgeColor(), edgeColor() & (-788529153), edgeColor() & 16777215}));
        r14.setOnTouchListener(new IosgramExportSheet$$ExternalSyntheticLambda43());
        LinearLayout r15 = new LinearLayout(r7);
        r15.setOrientation(0);
        r15.setGravity(17);
        RadialProgressView r16 = new RadialProgressView(r7);
        this.spinner = r16;
        r16.setSize(AndroidUtilities.dp(16.0f));
        r16.setStrokeWidth(2.0f);
        r16.setProgressColor(secondaryColor());
        r15.addView(r16, LayoutHelper.createLinear(20, 20, 16, 0, 0, 8, 0));
        TextView r17 = text(13.0f, IosFonts.regular(), secondaryColor());
        this.status = r17;
        r17.setGravity(17);
        r15.addView(r17, LayoutHelper.createLinear(-2, -2, 16));
        r14.addView(r15, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 10.0f));
        TextView r18 = text(17.0f, IosFonts.semibold(), -1);
        this.primary = r18;
        r18.setGravity(17);
        r18.setSingleLine(true);
        r18.setEllipsize(TextUtils.TruncateAt.END);
        r18.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), 0);
        r18.setOnTouchListener(new IosgramExportSheet$$ExternalSyntheticLambda45());
        r18.setOnClickListener(new IosgramExportSheet$$ExternalSyntheticLambda46(this));
        r14.addView(r18, LayoutHelper.createLinear(-1, 52));
        r1.addView(r14, LayoutHelper.createFrame(-1, -2, 80));
        rebuild();
    }

    private /* synthetic */ void lambda$new$0(View r1) {
        dismiss();
    }

    static /* synthetic */ boolean lambda$new$3(View r2, MotionEvent r3) {
        int r4 = r3.getActionMasked();
        if (r4 != 0) goto L6;
        r2.animate().scaleX(0.97f).scaleY(0.97f).alpha(0.85f).setDuration(90).start();
        return false;
    L6:
        if (r4 != 1) goto L8;
    L9:
        r2.animate().scaleX(1.0f).scaleY(1.0f).alpha(1.0f).setDuration(150).start();
        return false;
    L8:
        if (r4 == 3) goto L9;
        return false;
    }

    private /* synthetic */ void lambda$new$4(View r1) {
        onPrimary();
    }

    protected boolean canDismissWithSwipe() {
        int r1 = this.state;
        if (r1 != 3) goto L5;
        return false;
    L5:
        if (r1 == 1) goto L9;
        return true;
    L9:
        return false;
    }

    public void dismiss() {
        IosgramExport r0 = this.export;
        if (r0 == null) goto L9;
        int r1 = this.state;
        if (r1 != 1) goto L7;
    L8:
        r0.cancel();
        goto L9
    L7:
        if (r1 == 3) goto L8;
    L9:
        this.options.save();
        super.dismiss();
        if (this.backdrop == null) goto L13;
        AndroidUtilities.runOnUIThread(new IosgramExportSheet$$ExternalSyntheticLambda13(this), 400);
        return;
    }

    private /* synthetic */ void lambda$dismiss$5() {
        Bitmap r0 = this.backdrop;
        if (r0 == null) goto L6;
        r0.recycle();
        this.backdrop = null;
        return;
    }

    private void optionsChanged() {
        int r0 = this.state;
        if (r0 != 2) goto L5;
    L6:
        this.state = 0;
        this.files.clear();
        this.saved = false;
    L7:
        this.options.save();
        rebuild();
        return;
    L5:
        if (r0 != 4) goto L7;
        goto L6
    }

    private void rebuild() {
        final int r0 = this.scroll.getScrollY();
        this.content.removeAllViews();
        if (this.state != 4) goto L5;
        buildDone();
    L6:
        updateBottom();
        this.scroll.post(new IosgramExportSheet$$ExternalSyntheticLambda47(this, r0));
        return;
    L5:
        buildOptions();
        goto L6
    }

    private /* synthetic */ void lambda$rebuild$6(int r2) {
        this.scroll.scrollTo(0, r2);
    }

    private boolean locked() {
        int r2 = this.state;
        if (r2 != 1) goto L5;
    L8:
        return true;
    L5:
        if (r2 == 3) goto L8;
        return false;
    }

    /* JADX WARN: Failed to calculate best type for var: r3v70 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r3v70 ??, new type: int
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.calculateFromBounds(FixTypesVisitor.java:159)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.setBestType(FixTypesVisitor.java:136)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.deduceType(FixTypesVisitor.java:241)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryDeduceTypes(FixTypesVisitor.java:224)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.visit(FixTypesVisitor.java:94)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 6 more
     */
    /* JADX WARN: Failed to calculate best type for var: r3v70 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r3v70 ??, new type: int
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r3v71 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r3v71 ??, new type: int
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r3v72 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r3v72 ??, new type: int
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r5v24 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r5v24 ??, new type: int
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v5 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v5 ??, new type: java.lang.StringBuilder
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r8v7 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r8v7 ??, new type: int
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /*  JADX ERROR: Types fix failed
        jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r3v70 ??, new type: char
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
        	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryPossibleTypes(FixTypesVisitor.java:186)
        	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.deduceType(FixTypesVisitor.java:245)
        	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryDeduceTypes(FixTypesVisitor.java:224)
        	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.visit(FixTypesVisitor.java:94)
        Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
        	... 5 more
        */
    private void buildOptions() {
        /*  JADX ERROR: Simple mode code generation failed
            jadx.core.utils.exceptions.CodegenException: Error generate insn: 0x05a5: MOVE (r3v70 ?? I:??[int, float, boolean, short, byte, char, OBJECT, ARRAY]) = (r7v0 ?? I:??[int, float, boolean, short, byte, char, OBJECT, ARRAY]) A[DECLARE_VAR] in method: org.telegram.ui.iosgram.IosgramExportSheet.buildOptions():void, file: /home/user/workspace/r8_recovery_33e_dex/classes8.dex
            	at jadx.core.codegen.InsnGen.makeInsn(InsnGen.java:310)
            	at jadx.core.codegen.InsnGen.makeInsn(InsnGen.java:273)
            	at jadx.core.codegen.MethodGen.generateSimpleCode(MethodGen.java:348)
            	at jadx.core.codegen.MethodGen.addSimpleMethodCode(MethodGen.java:316)
            	at jadx.core.codegen.MethodGen.addInstructions(MethodGen.java:279)
            	at jadx.core.codegen.ClassGen.addMethodCode(ClassGen.java:420)
            	at jadx.core.codegen.ClassGen.addMethod(ClassGen.java:345)
            	at jadx.core.codegen.ClassGen.lambda$addInnerClsAndMethods$3(ClassGen.java:299)
            	at java.base/java.util.stream.ForEachOps$ForEachOp$OfRef.accept(ForEachOps.java:183)
            	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
            	at java.base/java.util.stream.SortedOps$RefSortingSink.end(SortedOps.java:395)
            	at java.base/java.util.stream.Sink$ChainedReference.end(Sink.java:258)
            Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.ArgType.getPrimitiveType()" because "type" is null
            	at jadx.core.codegen.ClassGen.useType(ClassGen.java:564)
            	at jadx.core.codegen.InsnGen.useType(InsnGen.java:269)
            	at jadx.core.codegen.InsnGen.declareVar(InsnGen.java:166)
            	at jadx.core.codegen.InsnGen.declareVar(InsnGen.java:159)
            	at jadx.core.codegen.InsnGen.assignVar(InsnGen.java:152)
            	at jadx.core.codegen.InsnGen.makeInsn(InsnGen.java:299)
            	... 11 more
            */
        /*
            Method dump skipped, instruction units count: 1614
            To view this dump add '--comments-level debug' option
        */
        throw new UnsupportedOperationException("Method not decompiled: org.telegram.ui.iosgram.IosgramExportSheet.buildOptions():void");
    }

    private /* synthetic */ void lambda$buildOptions$7(int[] r2, Integer r3) {
        IosgramExport.Options r0 = this.options;
        r0.format = r2[r3.intValue()];
        optionsChanged();
    }

    private /* synthetic */ void lambda$buildOptions$8(Boolean r2) {
        IosgramExport.Options r0 = this.options;
        r0.stats = r2.booleanValue();
        optionsChanged();
    }

    private /* synthetic */ void lambda$buildOptions$9(Boolean r2) {
        IosgramExport.Options r0 = this.options;
        r0.incoming = r2.booleanValue();
        if (this.options.incoming == false) goto L5;
    L7:
        optionsChanged();
        return;
    L5:
        if (this.options.outgoing == true) goto L7;
        this.options.outgoing = true;
        goto L7
    }

    private /* synthetic */ void lambda$buildOptions$10(Boolean r2) {
        IosgramExport.Options r0 = this.options;
        r0.outgoing = r2.booleanValue();
        if (this.options.incoming == false) goto L5;
    L7:
        optionsChanged();
        return;
    L5:
        if (this.options.outgoing == true) goto L7;
        this.options.incoming = true;
        goto L7
    }

    private /* synthetic */ void lambda$buildOptions$11(Boolean r2) {
        IosgramExport.Options r0 = this.options;
        r0.service = r2.booleanValue();
        optionsChanged();
    }

    private /* synthetic */ void lambda$buildOptions$12() {
        this.options.media = 0;
        optionsChanged();
    }

    private /* synthetic */ void lambda$buildOptions$13() {
        this.options.media = 1;
        optionsChanged();
    }

    private /* synthetic */ void lambda$buildOptions$14() {
        this.options.media = 2;
        optionsChanged();
    }

    private /* synthetic */ void lambda$buildOptions$15(Boolean r2) {
        IosgramExport.Options r0 = this.options;
        r0.inStickers = r2.booleanValue();
        optionsChanged();
    }

    private /* synthetic */ void lambda$buildOptions$16(Boolean r2) {
        IosgramExport.Options r0 = this.options;
        r0.inVoice = r2.booleanValue();
        optionsChanged();
    }

    private /* synthetic */ void lambda$buildOptions$17(Boolean r2) {
        IosgramExport.Options r0 = this.options;
        r0.inFiles = r2.booleanValue();
        optionsChanged();
    }

    private /* synthetic */ void lambda$buildOptions$18(Boolean r2) {
        IosgramExport.Options r0 = this.options;
        r0.links = r2.booleanValue();
        optionsChanged();
    }

    private /* synthetic */ void lambda$buildOptions$19(Boolean r2) {
        IosgramExport.Options r0 = this.options;
        r0.emoji = r2.booleanValue();
        optionsChanged();
    }

    private /* synthetic */ void lambda$buildOptions$20(Boolean r2) {
        IosgramExport.Options r0 = this.options;
        r0.time = r2.booleanValue();
        optionsChanged();
    }

    private /* synthetic */ void lambda$buildOptions$21(Boolean r2) {
        IosgramExport.Options r0 = this.options;
        r0.ids = r2.booleanValue();
        optionsChanged();
    }

    private /* synthetic */ void lambda$buildOptions$22(View r1) {
        pickDate(true);
    }

    private /* synthetic */ void lambda$buildOptions$23(View r1) {
        pickDate(false);
    }

    private /* synthetic */ void lambda$buildOptions$24() {
        this.options.dateFrom = 0;
        this.options.dateTo = 0;
        optionsChanged();
    }

    private void buildDone() {
        LinearLayout r0 = new LinearLayout(getContext());
        r0.setOrientation(1);
        r0.setGravity(1);
        CheckCircle r2 = new CheckCircle(getContext());
        r0.addView(r2, LayoutHelper.createLinear(84, 84, 1, 0, 26, 0, 14));
        TextView r3 = text(22.0f, IosFonts.bold(), textColor());
        r3.setGravity(17);
        r3.setText(IosgramConfig.t("Готово", "Done"));
        r0.addView(r3, LayoutHelper.createLinear(-2, -2, 1));
        Iterator<File> r4 = this.files.iterator();
        long r6 = 0;
    L4:
        if (r4.hasNext() == false) goto L6;
        r6 = r6 + r4.next().length();
        goto L4
    L6:
        TextView r5 = text(15.0f, IosFonts.regular(), secondaryColor());
        r5.setGravity(17);
        if (this.files.size() != 1) goto L9;
        String r7 = IosgramConfig.t("Файл готов, ", "File ready, ") + AndroidUtilities.formatFileSize(r6);
    L10:
        r5.setText(r7);
        r0.addView(r5, LayoutHelper.createLinear(-2, -2, 1, 32, 4, 32, 6));
        this.content.addView(r0, LayoutHelper.createLinear(-1, -2));
        r2.animateIn();
        addHeader(IosgramConfig.t("Файлы", "Files"));
        LinearLayout r8 = card();
        int r1 = 0;
    L12:
        if (r1 >= Math.min(this.files.size(), 50)) goto L14;
        final File r9 = this.files.get(r1);
        valueRow(r8, r9.getName(), AndroidUtilities.formatFileSize(r9.length()), true, new IosgramExportSheet$$ExternalSyntheticLambda50(this, r9));
        r1 = r1 + 1;
        goto L12
    L14:
        addHeader(" ");
        LinearLayout r13 = card();
        icon("download", -16087809);
        if (this.saved == false) goto L17;
        String r10 = "✓ Сохранено в «Загрузки»";
        String r11 = "✓ Saved to Downloads";
    L18:
        buttonRow(r13, IosgramConfig.t(r10, r11), !this.saved, new IosgramExportSheet$$ExternalSyntheticLambda51(this));
        icon("share", -13318311);
        buttonRow(r13, IosgramConfig.t("Поделиться", "Share"), true, new IosgramExportSheet$$ExternalSyntheticLambda52(this));
        if (this.files.isEmpty() == true) goto L21;
        icon("file", -13455898);
        buttonRow(r13, IosgramConfig.t("Открыть", "Open"), true, new IosgramExportSheet$$ExternalSyntheticLambda53(this));
    L21:
        icon("settings", -7434605);
        buttonRow(r13, IosgramConfig.t("Изменить настройки", "Change options"), true, new IosgramExportSheet$$ExternalSyntheticLambda54(this));
        return;
    L17:
        r10 = "Сохранить в «Загрузки»";
        r11 = "Save to Downloads";
        goto L18
    L9:
        r7 = IosgramConfig.t("Файлов: ", "Files: ") + this.files.size() + ", " + AndroidUtilities.formatFileSize(r6);
        goto L10
    }

    private /* synthetic */ void lambda$buildDone$25(File r1, View r2) {
        open(r1);
    }

    private /* synthetic */ void lambda$buildDone$26() {
        open(this.files.get(0));
    }

    private /* synthetic */ void lambda$buildDone$27() {
        this.state = 0;
        this.files.clear();
        this.saved = false;
        rebuild();
    }

    private void updateBottom() {
        GradientDrawable r0 = new GradientDrawable();
        r0.setCornerRadius(AndroidUtilities.dp(26.0f));
        int r1 = accent();
        int r2 = this.state;
        int r9 = 0;
        if (r2 == 1) goto L29;
        if (r2 == 2) goto L15;
        if (r2 != 3) goto L7;
        String r3 = IosgramConfig.t("Отменить", "Cancel");
        if (isDark() == true) goto L31;
    L32:
        r1 = -1710614;
    L33:
        boolean r4 = true;
    L11:
        boolean r5 = r4;
    L34:
        r0.setColor(r1);
        this.primary.setBackground(r0);
        this.primary.setForeground(Theme.createRadSelectorDrawable(570425344, 26, 26));
        TextView r6 = this.primary;
        int r7 = this.state;
        if (r7 == 1) goto L39;
        if (r7 == 3) goto L39;
        int r8 = -1;
    L42:
        r6.setTextColor(r8);
        if (this.state == 2) goto L45;
    L47:
        this.primary.setText(r3);
        View r10 = (View) this.status.getParent();
        if (r4 == false) goto L50;
        int r11 = 0;
    L51:
        r10.setVisibility(r11);
        RadialProgressView r12 = this.spinner;
        if (r5 == true) goto L54;
        r9 = 8;
    L54:
        r12.setVisibility(r9);
        this.status.setText(this.progressText);
        return;
    L50:
        r11 = 8;
        goto L51
    L45:
        if (this.export.summary.messages != 0) goto L47;
        this.primary.setTextColor(secondaryColor());
    L39:
        if (isDark() == false) goto L41;
        r8 = -47814;
        goto L42
    L41:
        r8 = -50384;
    L31:
        r1 = -12961220;
        goto L33
    L7:
        if (r2 == 4) goto L9;
        r3 = IosgramConfig.t("Подсчитать", "Count");
        this.progressText = IosgramConfig.t("Сначала посчитаем сообщения и размер файлов", "First we’ll count messages and file sizes");
        r5 = false;
        r4 = true;
        goto L34
    L9:
        r3 = IosgramConfig.t("Готово", "Done");
    L10:
        r4 = false;
        goto L11
    L15:
        Iterator<Long> r13 = this.export.summary.sizes.iterator();
        long r14 = 0;
    L17:
        if (r13.hasNext() == false) goto L19;
        r14 = r14 + r13.next().longValue();
        goto L17
    L19:
        int r15 = this.export.summary.messages;
        if (r15 != 0) goto L22;
        String r16 = IosgramConfig.t("Нечего экспортировать", "Nothing to export");
    L23:
        if (r15 == 0) goto L25;
    L28:
        r3 = r16;
        goto L10
    L25:
        if (isDark() == false) goto L27;
        r1 = -12961220;
        goto L28
    L27:
        r1 = -3026474;
        goto L28
    L22:
        r16 = IosgramConfig.t("Экспортировать", "Export") + " (≈" + AndroidUtilities.formatFileSize(r14) + ")";
        goto L23
    L29:
        r3 = IosgramConfig.t("Отменить", "Cancel");
        if (isDark() == false) goto L32;
        goto L31
    }

    private void setProgress(String r1) {
        this.progressText = r1;
        this.status.setText(r1);
    }

    private void onPrimary() {
        int r0 = this.state;
        if (r0 != 0) goto L5;
        count();
        return;
    L5:
        if (r0 != 1) goto L7;
    L20:
        this.export.cancel();
        this.state = 0;
        this.export = new IosgramExport(this.account, this.dialogId, this.options);
        rebuild();
        return;
    L7:
        if (r0 == 2) goto L15;
        if (r0 == 3) goto L20;
        if (r0 != 4) goto L24;
        dismiss();
        return;
    L24:
        return;
    L15:
        if (this.export.summary != null) goto L17;
        return;
    L17:
        if (this.export.summary.messages <= 0) goto L26;
        write();
        return;
    }

    private void count() {
        this.options.save();
        final IosgramExport r0 = new IosgramExport(this.account, this.dialogId, this.options);
        this.export = r0;
        this.state = 1;
        this.progressText = IosgramConfig.t("Загружаем историю…", "Loading history…");
        rebuild();
        IosgramExport.queue().postRunnable(new IosgramExportSheet$$ExternalSyntheticLambda39(this, r0));
    }

    private /* synthetic */ void lambda$count$31(final IosgramExport r3) {
        r3.load(new IosgramExportSheet$$ExternalSyntheticLambda22(this, r3));     // Catch: Throwable -> L4
        th = null;
    L6:
        AndroidUtilities.runOnUIThread(new IosgramExportSheet$$ExternalSyntheticLambda33(this, r3, th));
        return;
    L4:
        th = th;
        FileLog.e(th);
        goto L6
    }

    private /* synthetic */ void lambda$count$28(IosgramExport r1, int r2, int r3, int r4) {
        if (this.export == r1) goto L5;
        return;
    L5:
        if (this.state != 1) goto L9;
        setProgress(IosgramConfig.t("Загружено сообщений: ", "Messages loaded: ") + r2);
        return;
    }

    private /* synthetic */ void lambda$count$30(IosgramExport r3, Throwable r4) {
        if (this.export == r3) goto L5;
        return;
    L5:
        if (r3.isCancelled() == false) goto L7;
        return;
    L7:
        if (this.state != 1) goto L17;
        if (r4 == null) goto L10;
    L13:
        this.state = 0;
        rebuild();
        setProgress(IosgramConfig.t("Не удалось загрузить историю", "Couldn’t load the history"));
        return;
    L10:
        if (r3.summary == null) goto L13;
        this.state = 2;
        rebuild();
        this.scroll.postDelayed(new IosgramExportSheet$$ExternalSyntheticLambda2(this), 120);
        return;
    }

    private /* synthetic */ void lambda$count$29() {
        this.scroll.smoothScrollTo(0, this.content.getHeight());
    }

    private void write() {
        final IosgramExport r0 = this.export;
        this.state = 3;
        this.progressText = IosgramConfig.t("Подготовка…", "Preparing…");
        rebuild();
        final IosgramExportWriters.Look r1 = IosgramExportWriters.Look.capture(r0);
        final ArrayList r2 = new ArrayList();
        IosgramExport.queue().postRunnable(new IosgramExportSheet$$ExternalSyntheticLambda38(this, r0, r1, r2));
    }

    private /* synthetic */ void lambda$write$34(final IosgramExport r17, IosgramExportWriters.Look r18, final ArrayList r19) {
        IosgramExport.Progress r10 = new IosgramExportSheet$$ExternalSyntheticLambda7(this, r17);     // Catch: Throwable -> L27
        r17.resolvePhotos(r10);     // Catch: Throwable -> L27
        IosgramExportWriters r4 = new IosgramExportWriters(r17, r18);     // Catch: Throwable -> L27
        File r0 = new File(IosgramExport.outDir(), String.valueOf(System.currentTimeMillis()));     // Catch: Throwable -> L27
        r0.mkdirs();     // Catch: Throwable -> L27
        int r9 = r17.summary.parts.size();     // Catch: Throwable -> L27
        String r11 = r17.baseName();     // Catch: Throwable -> L27
        String r12 = IosgramExport.extension(this.options.format);     // Catch: Throwable -> L27
        int r8 = 0;
    L4:
        if (r8 >= r9) goto L26;
        if (r17.isCancelled() == true) goto L26;
        int[] r5 = r17.summary.parts.get(r8);     // Catch: Throwable -> L27
        if (r9 <= 1) goto L10;
        String r7 = r11 + " (" + (r8 + 1) + IosgramConfig.t(" из ", " of ") + r9 + ")." + r12;     // Catch: Throwable -> L27
    L11:
        File r6 = new File(r0, r7);     // Catch: Throwable -> L27
        int r13 = this.options.format;     // Catch: Throwable -> L27
        if (r13 != 0) goto L14;
        r4.writeTxt(r6, r5[0], r5[r7], r8, r9, r10);     // Catch: Throwable -> L27
    L24:
        r19.add(r6);     // Catch: Throwable -> L27
        r8 = r8 + 1;
        goto L4
    L14:
        if (r13 != 2) goto L16;
        r4.writePdf(r6, r5[0], r5[r7], r8, r9, r10);     // Catch: Throwable -> L27
        goto L24
    L16:
        if (r13 != 3) goto L18;
        r4.writeMd(r6, r5[0], r5[r7], r8, r9, r10);     // Catch: Throwable -> L27
        goto L24
    L18:
        if (r13 == 4) goto L20;
        r4.writeHtml(r6, r5[0], r5[1], r8, r9, r10);     // Catch: Throwable -> L27
        goto L24
    L20:
        r4.writeZip(r6, r5[0], r5[r7], r8, r9, r10);     // Catch: Throwable -> L27
        goto L24
    L10:
        r7 = r11 + "." + r12;     // Catch: Throwable -> L27
    L26:
        th = null;
    L29:
        AndroidUtilities.runOnUIThread(new IosgramExportSheet$$ExternalSyntheticLambda8(this, r17, th, r19));
        return;
    L27:
        th = th;
        FileLog.e(th);
        goto L29
    }

    private /* synthetic */ void lambda$write$32(IosgramExport r4, int r5, int r6, int r7) {
        if (this.export == r4) goto L5;
        return;
    L5:
        if (this.state == 3) goto L7;
        return;
    L7:
        if (r7 != 1) goto L10;
        setProgress(IosgramConfig.t("Фото: ", "Photos: ") + r5 + IosgramConfig.t(" из ", " of ") + r6);
        return;
    L10:
        if (r7 != 3) goto L13;
        setProgress(IosgramConfig.t("Вложения: ", "Attachments: ") + r5 + IosgramConfig.t(" из ", " of ") + r6);
        return;
    L13:
        StringBuilder r8 = new StringBuilder();
        r8.append(IosgramConfig.t("Запись: ", "Writing: "));
        if (r6 <= 0) goto L16;
        int r9 = (r5 * 100) / r6;
    L17:
        r8.append(Math.min(100, r9));
        r8.append("%");
        setProgress(r8.toString());
        return;
    L16:
        r9 = 0;
        goto L17
    }

    private /* synthetic */ void lambda$write$33(IosgramExport r2, Throwable r3, ArrayList r4) {
        if (this.export == r2) goto L5;
        return;
    L5:
        if (r2.isCancelled() == false) goto L7;
        return;
    L7:
        if (this.state == 3) goto L9;
        return;
    L9:
        if (r3 == null) goto L11;
    L14:
        this.state = 2;
        rebuild();
        setProgress(IosgramConfig.t("Не удалось записать файл", "Couldn’t write the file"));
        ((View) this.status.getParent()).setVisibility(0);
        this.spinner.setVisibility(8);
        return;
    L11:
        if (r4.isEmpty() == true) goto L14;
        this.files.clear();
        this.files.addAll(r4);
        this.saved = false;
        this.state = 4;
        this.scroll.scrollTo(0, 0);
        rebuild();
    }

    private Uri uriOf(File r3) {
        return FileProvider.getUriForFile(getContext(), ApplicationLoader.getApplicationId() + ".provider", r3);
    }

    private void open(File r3) {
        Intent r0 = new Intent("android.intent.action.VIEW");     // Catch: Throwable -> L4
        r0.setDataAndType(uriOf(r3), IosgramExport.mime(this.options.format));     // Catch: Throwable -> L4
        r0.addFlags(1);     // Catch: Throwable -> L4
        this.fragment.getParentActivity().startActivity(Intent.createChooser(r0, IosgramConfig.t("Открыть в…", "Open with…")));     // Catch: Throwable -> L4
        return;
    L4:
        th = move-exception;
        FileLog.e(th);
    }

    private void shareAll() {
    L13:
        th = move-exception;
        FileLog.e(th);
        return;
    L4:
        if (this.files.size() != 1) goto L6;
        Intent r0 = new Intent("android.intent.action.SEND");     // Catch: Throwable -> L13
        r0.putExtra("android.intent.extra.STREAM", uriOf(this.files.get(0)));     // Catch: Throwable -> L13
    L11:
        r0.setType(IosgramExport.mime(this.options.format));     // Catch: Throwable -> L13
        r0.addFlags(1);     // Catch: Throwable -> L13
        this.fragment.getParentActivity().startActivity(Intent.createChooser(r0, IosgramConfig.t("Поделиться", "Share")));     // Catch: Throwable -> L13
        return;
    L6:
        r0 = new Intent("android.intent.action.SEND_MULTIPLE");     // Catch: Throwable -> L13
        ArrayList<? extends Parcelable> r3 = new ArrayList();     // Catch: Throwable -> L13
        Iterator<File> r4 = this.files.iterator();     // Catch: Throwable -> L13
    L8:
        if (r4.hasNext() == false) goto L10;
        r3.add(uriOf(r4.next()));     // Catch: Throwable -> L13
        goto L8
    L10:
        r0.putParcelableArrayListExtra("android.intent.extra.STREAM", r3);     // Catch: Throwable -> L13
        goto L11
    }

    private void saveAll() {
        Activity r2 = this.fragment.getParentActivity();
        if (r2 != null) goto L5;
        return;
    L5:
        if (this.files.isEmpty() == false) goto L7;
        return;
    L7:
        if (Build.VERSION.SDK_INT < 29) goto L9;
    L12:
        final int[] r0 = {this.files.size()};
        Iterator<File> r8 = this.files.iterator();
    L14:
        if (r8.hasNext() == false) goto L19;
        File r1 = r8.next();
        MediaController.saveFile(r1.getAbsolutePath(), r2, 2, r1.getName(), IosgramExport.mime(this.options.format), new IosgramExportSheet$$ExternalSyntheticLambda1(this, r0), true);
        goto L14
    L19:
        return;
    L9:
        if (r2.checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") == 0) goto L12;
        r2.requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, 4);
    }

    private /* synthetic */ void lambda$saveAll$35(int[] r3, Uri r4) {
        int r0 = r3[0] - 1;
        r3[0] = r0;
        if (r0 > 0) goto L10;
        this.saved = true;
        if (this.state == 4) goto L7;
        return;
    L7:
        if (isShowing() == false) goto L12;
        rebuild();
        return;
    L12:
        return;
    }

    private Locale localeOf() {
        return LocaleController.getInstance().getCurrentLocale();
    L5:
        return Locale.getDefault();
    }

    private void pickDate(final boolean r15) {
        Calendar r0 = Calendar.getInstance();
        IosgramExport.Options r1 = this.options;
        if (r15 == false) goto L6;
        int r2 = r1.dateFrom;
    L9:
        if (r2 <= 0) goto L11;
        r0.setTimeInMillis(((long) r2) * 1000);
        int r3 = r0.get(5);
        int r4 = r0.get(2);
        int r10 = r0.get(1);
        int r9 = r4;
    L12:
        int r8 = r3;
        Context r5 = getContext();     // Catch: Throwable -> L21
        if (r15 == false) goto L16;
        String r6 = "Начало периода";
        String r7 = "Period start";
    L17:
        AlertDialog.Builder r14 = AlertsCreator.createDatePickerDialog(r5, -14, 0, 0, r8, r9, r10, IosgramConfig.t(r6, r7), false, new IosgramExportSheet$$ExternalSyntheticLambda0(this, r15));     // Catch: Throwable -> L21
        if (r14 == null) goto L26;
        r14.show();     // Catch: Throwable -> L21
        return;
    L26:
        return;
    L16:
        r6 = "Конец периода";
        r7 = "Period end";
    L21:
        th = move-exception;
        FileLog.e(th);
        return;
    L11:
        r3 = -1;
        r9 = 0;
        r10 = 0;
        goto L12
    L6:
        if (r1.dateTo <= 0) goto L8;
        r2 = this.options.dateTo - 1;
        goto L9
    L8:
        r2 = 0;
        goto L9
    }

    private /* synthetic */ void lambda$pickDate$36(boolean r8, int r9, int r10, int r11) {
        Calendar r0 = Calendar.getInstance();
        r0.clear();
        r0.set(r9, r10, r11, 0, 0, 0);
        int r12 = (int) (r0.getTimeInMillis() / 1000);
        if (r8 == false) goto L9;
        this.options.dateFrom = r12;
        if (this.options.dateTo > 0) goto L7;
    L12:
        optionsChanged();
        return;
    L7:
        if (this.options.dateTo > r12) goto L12;
        this.options.dateTo = 0;
        goto L12
    L9:
        r0.add(5, 1);
        IosgramExport.Options r13 = this.options;
        r13.dateTo = (int) (r0.getTimeInMillis() / 1000);
        if (this.options.dateFrom < this.options.dateTo) goto L12;
        this.options.dateFrom = 0;
        goto L12
    }

    private void pickLimit(View r12) {
        int[] r1 = {0, 100, 500, 1000, 5000, 10000};
        ItemOptions r13 = ItemOptions.makeOptions(this.sheet, this.resourcesProvider, r12);
        int r4 = 0;
        boolean r5 = true;
    L3:
        if (r4 >= 6) goto L15;
        final int r6 = r1[r4];
        if (r6 != this.options.limit) goto L8;
        r5 = false;
    L8:
        if (r6 != this.options.limit) goto L10;
        boolean r7 = true;
    L11:
        if (r6 != 0) goto L13;
        String r8 = IosgramConfig.t("Все", "All");
    L14:
        r13.addChecked(r7, r8, new IosgramExportSheet$$ExternalSyntheticLambda3(this, r6));
        r4 = r4 + 1;
        goto L3
    L13:
        r8 = IosgramConfig.t("Последние ", "Last ") + r6;
        goto L14
    L10:
        r7 = false;
        goto L11
    L15:
        r13.addChecked(r5, IosgramConfig.t("Другое…", "Custom…"), new IosgramExportSheet$$ExternalSyntheticLambda4(this));
        r13.setGravity(5);
        r13.show();
    }

    private /* synthetic */ void lambda$pickLimit$37(int r2) {
        this.options.limit = r2;
        optionsChanged();
    }

    private /* synthetic */ void lambda$pickLimit$39() {
        askNumber(IosgramConfig.t("Сколько последних сообщений", "How many latest messages"), this.options.limit, new IosgramExportSheet$$ExternalSyntheticLambda9(this));
    }

    private /* synthetic */ void lambda$pickLimit$38(Integer r2) {
        IosgramExport.Options r0 = this.options;
        r0.limit = r2.intValue();
        optionsChanged();
    }

    private void pickSplit(View r12) {
        int[] r1 = {0, 500, 1000, 2000, 5000, 10000};
        ItemOptions r13 = ItemOptions.makeOptions(this.sheet, this.resourcesProvider, r12);
        int r4 = 0;
        boolean r5 = true;
    L3:
        if (r4 >= 6) goto L15;
        final int r6 = r1[r4];
        if (r6 != this.options.splitBy) goto L8;
        r5 = false;
    L8:
        if (r6 != this.options.splitBy) goto L10;
        boolean r7 = true;
    L11:
        if (r6 != 0) goto L13;
        String r8 = IosgramConfig.t("Одним файлом", "Single file");
    L14:
        r13.addChecked(r7, r8, new IosgramExportSheet$$ExternalSyntheticLambda5(this, r6));
        r4 = r4 + 1;
        goto L3
    L13:
        r8 = IosgramConfig.t("По ", "By ") + r6 + IosgramConfig.t(" сообщений", " messages");
        goto L14
    L10:
        r7 = false;
        goto L11
    L15:
        r13.addChecked(r5, IosgramConfig.t("Другое…", "Custom…"), new IosgramExportSheet$$ExternalSyntheticLambda6(this));
        r13.setGravity(5);
        r13.show();
    }

    private /* synthetic */ void lambda$pickSplit$40(int r2) {
        this.options.splitBy = r2;
        optionsChanged();
    }

    private /* synthetic */ void lambda$pickSplit$42() {
        askNumber(IosgramConfig.t("Сообщений в одном файле", "Messages per file"), this.options.splitBy, new IosgramExportSheet$$ExternalSyntheticLambda37(this));
    }

    private /* synthetic */ void lambda$pickSplit$41(Integer r2) {
        IosgramExport.Options r0 = this.options;
        r0.splitBy = r2.intValue();
        optionsChanged();
    }

    private void askNumber(String r10, int r11, final Utilities.Callback<Integer> r12) {
        AlertDialog.Builder r0 = new AlertDialog.Builder(getContext(), this.resourcesProvider);
        r0.setTitle(r10);
        final EditTextBoldCursor r13 = new EditTextBoldCursor(getContext());
        IosFonts.textViewSetTextSize(r13, 1, 17.0f);
        IosFonts.textViewSetTypeface(r13, IosFonts.regular());
        r13.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, this.resourcesProvider));
        r13.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, this.resourcesProvider));
        r13.setInputType(2);
        r13.setSingleLine(true);
        r13.setHint("1000");
        r13.setGravity(17);
        r13.setBackground(null);
        r13.setLineColors(Theme.getColor(Theme.key_windowBackgroundWhiteInputField, this.resourcesProvider), Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, this.resourcesProvider), Theme.getColor(Theme.key_text_RedBold, this.resourcesProvider));
        r13.setPadding(0, AndroidUtilities.dp(8.0f), 0, AndroidUtilities.dp(8.0f));
        r13.setCursorColor(accent());
        if (r11 <= 0) goto L5;
        r13.setText(String.valueOf(r11));
    L5:
        FrameLayout r14 = new FrameLayout(getContext());
        r14.addView(r13, LayoutHelper.createFrame(-1, -2.0f, 48, 24.0f, 0.0f, 24.0f, 0.0f));
        r0.setView(r14);
        r0.setPositiveButton(IosgramConfig.t("Готово", "Done"), new IosgramExportSheet$$ExternalSyntheticLambda48(r13, r12));
        r0.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
        AlertDialog r9 = r0.create();
        r9.setOnShowListener(new IosgramExportSheet$$ExternalSyntheticLambda49(r13));
        r9.show();
    }

    static /* synthetic */ void lambda$askNumber$43(EditTextBoldCursor r0, Utilities.Callback r1, AlertDialog r2, int r3) {
        int r4 = Integer.parseInt(r0.getText().toString().trim());     // Catch: Exception -> L5
    L6:
        r1.run(Integer.valueOf(Math.max(0, Math.min(10000000, r4))));
        return;
    L5:
        r4 = 0;
        goto L6
    }

    static /* synthetic */ void lambda$askNumber$44(EditTextBoldCursor r0, DialogInterface r1) {
        r0.requestFocus();
        AndroidUtilities.showKeyboard(r0);
    }

    private TextView text(float r2, Typeface r3, int r4) {
        TextView r0 = new TextView(getContext());
        IosFonts.textViewSetTypeface(r0, r3);
        IosFonts.textViewSetTextSize(r0, 1, r2);
        r0.setTextColor(r4);
        return r0;
    }

    private LinearLayout card() {
        LinearLayout r0 = new LinearLayout(getContext());
        r0.setOrientation(1);
        GradientDrawable r2 = new GradientDrawable();
        r2.setColor(cardColor());
        r2.setCornerRadius(AndroidUtilities.dp(26.0f));
        r0.setBackground(r2);
        r0.setClipToOutline(true);
        r0.setOutlineProvider(new AnonymousClass1(this));
        this.content.addView(r0, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 0.0f));
        return r0;
    }

    private void addHeader(String r8) {
        TextView r0 = text(13.0f, IosFonts.regular(), secondaryColor());
        r0.setAllCaps(true);
        r0.setText(r8);
        this.content.addView(r0, LayoutHelper.createLinear(-1, -2, 32.0f, 22.0f, 32.0f, 7.0f));
    }

    private void addFooter(String r8) {
        TextView r0 = text(13.0f, IosFonts.regular(), secondaryColor());
        r0.setLineSpacing(AndroidUtilities.dp(1.0f), 1.0f);
        r0.setText(r8);
        this.content.addView(r0, LayoutHelper.createLinear(-1, -2, 32.0f, 8.0f, 32.0f, 0.0f));
    }

    private void separator(LinearLayout r8) {
        if (r8.getChildCount() != 0) goto L5;
        return;
    L5:
        View r0 = new View(getContext());
        r0.setBackgroundColor(separatorColor());
        r8.addView(r0, LayoutHelper.createLinear(-1, 0, 20.0f, 0.0f, 0.0f, 0.0f));
        ViewGroup.LayoutParams r7 = r0.getLayoutParams();
        r7.height = Math.max(1, AndroidUtilities.dp(0.33f));
    }

    private void icon(String r4, int r5) {
        this.rowIconGlyph = getContext().getResources().getIdentifier("ios_item_list_icons_" + r4, "drawable", getContext().getPackageName());
        this.rowIconColor = r5;
    }

    private LinearLayout baseRow(LinearLayout r11, boolean r12) {
        separator(r11);
        LinearLayout r0 = new LinearLayout(getContext());
        r0.setOrientation(0);
        r0.setGravity(16);
        if (this.rowIconGlyph == 0) goto L5;
        float r2 = 16.0f;
    L6:
        r0.setPadding(AndroidUtilities.dp(r2), 0, AndroidUtilities.dp(16.0f), 0);
        r0.setMinimumHeight(AndroidUtilities.dp(52.0f));
        if (r12 == false) goto L9;
        float r13 = 1.0f;
    L10:
        r0.setAlpha(r13);
        if (this.rowIconGlyph == 0) goto L13;
        ImageView r14 = new ImageView(getContext());
        r14.setImageDrawable(IosListIcons.square(this.rowIconGlyph, this.rowIconColor));
        r0.addView(r14, LayoutHelper.createLinear(30, 30, 16, 0, 0, 14, 0));
        this.rowIconGlyph = 0;
    L13:
        r11.addView(r0, LayoutHelper.createLinear(-1, -2));
        return r0;
    L9:
        r13 = 0.45f;
        goto L10
    L5:
        r2 = 20.0f;
        goto L6
    }

    private void switchRow(LinearLayout r10, String r11, boolean r12, boolean r13, final Utilities.Callback<Boolean> r14) {
        LinearLayout r15 = baseRow(r10, r13);
        TextView r0 = text(17.0f, IosFonts.regular(), textColor());
        r0.setText(r11);
        r15.addView(r0, LayoutHelper.createLinear(0, -2, 1.0f, 16, 0, 13, 8, 13));
        final Switch r16 = new Switch(getContext(), this.resourcesProvider);
        r16.setChecked(r12, false);
        r16.setClickable(false);
        r15.addView(r16, LayoutHelper.createLinear(63, 28, 16));
        if (r13 == true) goto L5;
        return;
    L5:
        if (isDark() == false) goto L7;
        int r9 = 352321535;
    L8:
        r15.setBackground(Theme.createSelectorDrawable(r9, 2));
        r15.setOnClickListener(new IosgramExportSheet$$ExternalSyntheticLambda44(r16, r14));
        return;
    L7:
        r9 = 251658240;
        goto L8
    }

    static /* synthetic */ void lambda$switchRow$46(Switch r1, final Utilities.Callback r2, View r3) {
        r1.setChecked(!r1.isChecked(), true);
        final boolean r4 = r1.isChecked();
        AndroidUtilities.runOnUIThread(new IosgramExportSheet$$ExternalSyntheticLambda11(r2, r4), 180);
    }

    static /* synthetic */ void lambda$switchRow$45(Utilities.Callback r0, boolean r1) {
        r0.run(Boolean.valueOf(r1));
    }

    private void checkRow(LinearLayout r10, String r11, boolean r12, boolean r13, final Runnable r14) {
        LinearLayout r15 = baseRow(r10, r13);
        TextView r0 = text(17.0f, IosFonts.regular(), textColor());
        r0.setText(r11);
        r15.addView(r0, LayoutHelper.createLinear(0, -2, 1.0f, 16, 0, 13, 8, 13));
        CheckMark r16 = new CheckMark(getContext());
        if (r12 == false) goto L5;
        int r9 = 0;
    L6:
        r16.setVisibility(r9);
        r15.addView(r16, LayoutHelper.createLinear(22, 22, 16));
        if (r13 == false) goto L15;
        if (r12 == false) goto L10;
        return;
    L10:
        if (isDark() == false) goto L12;
        int r17 = 352321535;
    L13:
        r15.setBackground(Theme.createSelectorDrawable(r17, 2));
        r15.setOnClickListener(new IosgramExportSheet$$ExternalSyntheticLambda14(r14));
        return;
    L12:
        r17 = 251658240;
        goto L13
    L15:
        return;
    L5:
        r9 = 4;
        goto L6
    }

    static /* synthetic */ void lambda$checkRow$47(Runnable r0, View r1) {
        r0.run();
    }

    private void valueRow(LinearLayout r15, String r16, String r17, boolean r18, final Utilities.Callback<View> r19) {
        LinearLayout r1 = baseRow(r15, r18);
        TextView r2 = text(17.0f, IosFonts.regular(), textColor());
        r2.setText(r16);
        r2.setSingleLine(true);
        r2.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        r1.addView(r2, LayoutHelper.createLinear(0, -2, 1.0f, 16, 0, 13, 8, 13));
        final TextView r3 = text(17.0f, IosFonts.regular(), secondaryColor());
        r3.setText(r17);
        r3.setSingleLine(true);
        r1.addView(r3, LayoutHelper.createLinear(-2, -2, 16, 0, 0, 6, 0));
        r1.addView(new Chevron(getContext()), LayoutHelper.createLinear(9, 15, 16));
        if (r18 == true) goto L5;
        return;
    L5:
        if (isDark() == false) goto L7;
        int r14 = 352321535;
    L8:
        r1.setBackground(Theme.createSelectorDrawable(r14, 2));
        r1.setOnClickListener(new IosgramExportSheet$$ExternalSyntheticLambda12(r19, r3));
        return;
    L7:
        r14 = 251658240;
        goto L8
    }

    static /* synthetic */ void lambda$valueRow$48(Utilities.Callback r0, TextView r1, View r2) {
        r0.run(r1);
    }

    private void infoRow(LinearLayout r12, String r13, String r14) {
        LinearLayout r15 = baseRow(r12, true);
        TextView r0 = text(17.0f, IosFonts.regular(), textColor());
        r0.setText(r13);
        r15.addView(r0, LayoutHelper.createLinear(0, -2, 1.0f, 16, 0, 13, 8, 13));
        TextView r11 = text(17.0f, IosFonts.regular(), secondaryColor());
        r11.setText(r14);
        r15.addView(r11, LayoutHelper.createLinear(-2, -2, 16));
    }

    private void buttonRow(LinearLayout r9, String r10, boolean r11, final Runnable r12) {
        LinearLayout r13 = baseRow(r9, r11);
        TextView r8 = text(17.0f, IosFonts.regular(), accent());
        r8.setText(r10);
        r13.addView(r8, LayoutHelper.createLinear(0, -2, 1.0f, 16, 0, 13, 8, 13));
        if (r11 == true) goto L5;
        return;
    L5:
        if (isDark() == false) goto L7;
        int r14 = 352321535;
    L8:
        r13.setBackground(Theme.createSelectorDrawable(r14, 2));
        r13.setOnClickListener(new IosgramExportSheet$$ExternalSyntheticLambda40(r12));
        return;
    L7:
        r14 = 251658240;
        goto L8
    }

    static /* synthetic */ void lambda$buttonRow$49(Runnable r0, View r1) {
        r0.run();
    }

    private static Bitmap captureBackdrop(Activity r6) {
        View r7 = r6.getWindow().getDecorView();     // Catch: Throwable -> L9
        int r1 = r7.getWidth() / 10;     // Catch: Throwable -> L9
        int r2 = r7.getHeight() / 10;     // Catch: Throwable -> L9
        if (r1 <= 0) goto L8;
        if (r2 <= 0) goto L8;
        Bitmap r3 = Bitmap.createBitmap(r1, r2, Bitmap.Config.ARGB_8888);     // Catch: Throwable -> L9
        Canvas r4 = new Canvas(r3);     // Catch: Throwable -> L9
        r4.scale(0.1f, 0.1f);     // Catch: Throwable -> L9
        r7.draw(r4);     // Catch: Throwable -> L9
        return IosgramMaterial.blurBitmapGpuOrCpu(r3, Math.max(7, (int) (Math.max(r1, r2) / 120.0f)));
    L8:
        return null;
    L9:
        th = move-exception;
        FileLog.e(th);
        return null;
    }
}
