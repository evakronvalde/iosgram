package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.graphics.ColorUtils;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLoader$7$;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramColorPicker extends IosgramSheet {
    private static final float[] GRID_HUES = null;
    private int color;
    private boolean dropperStarting;
    private final GridView grid;
    private final EditTextBoldCursor hex;
    private final Utilities.Callback<Integer> onPicked;
    private final FrameLayout pages;
    private final Slider[] rgb;
    private Bitmap screen;
    private final LinearLayout sliders;
    private final SpectrumView spectrum;
    private final Swatch swatch;
    private boolean updatingHex;
    private Bitmap wallpaper;

    private class DropperOverlay extends View {
        private Bitmap bitmap;
        private final Path clip;
        boolean closed;
        private int current;
        private boolean fromWallpaper;
        private final Paint hint;
        private final Paint p;
        private final Paint ring;
        private final Bitmap screenBitmap;
        private final int screenH;
        private final int screenW;
        private final RectF segScreen;
        private boolean segTouch;
        private final RectF segWall;
        final /* synthetic */ IosgramColorPicker this$0;
        private float x;
        private float y;

        DropperOverlay(IosgramColorPicker r3, Context r4, Bitmap r5, int r6, int r7) {
            this.this$0 = r3;
            super(r4);
            this.segScreen = new RectF();
            this.segWall = new RectF();
            Paint r8 = new Paint();
            IosFonts.onNewPaint(r8);
            this.p = r8;
            Paint r9 = new Paint(1);
            IosFonts.onNewPaint(r9);
            this.ring = r9;
            Paint r1 = new Paint(1);
            IosFonts.onNewPaint(r1);
            this.hint = r1;
            this.clip = new Path();
            this.x = -1.0f;
            this.y = -1.0f;
            this.bitmap = r5;
            this.screenBitmap = r5;
            this.screenW = r6;
            this.screenH = r7;
            r8.setFilterBitmap(false);
            r9.setStyle(Paint.Style.STROKE);
            IosFonts.paintSetTextSize(r1, AndroidUtilities.dp(15.0f));
            IosFonts.paintSetTypeface(r1, IosFonts.semibold());
        }

        @Override // android.view.View
        protected void onDraw(Canvas r20) {
            Canvas r1 = r20;
            if (this.closed == true) goto L27;
            Bitmap r2 = this.bitmap;
            if (r2 != null) goto L7;
            return;
        L7:
            if (r2.isRecycled() == true) goto L29;
            int[] r3 = new int[2];
            getLocationOnScreen(r3);
            r1.save();
            int r7 = 0;
            int r8 = 1;
            r1.translate(-r3[0], -r3[1]);
            r1.drawBitmap(this.bitmap, 0.0f, 0.0f, null);
            r1.restore();
            drawSegments(r20);
            if (this.x < 0.0f) goto L11;
            float r11 = AndroidUtilities.dp(56.0f);
            float r12 = this.x;
            float r13 = this.y - AndroidUtilities.dp(90.0f);
            this.clip.rewind();
            this.clip.addCircle(r12, r13, r11, Path.Direction.CW);
            r1.save();
            r1.clipPath(this.clip);
            float r14 = (r11 * 2.0f) / 9.0f;
            int r15 = (int) (this.x + r3[0]);
            int r4 = (int) (this.y + r3[1]);
            int r5 = -4;
        L17:
            int r6 = 4;
            if (r5 > 4) goto L23;
            int r9 = -4;
        L20:
            if (r9 > r6) goto L22;
            this.p.setColor(this.bitmap.getPixel(Math.max(r7, Math.min(this.bitmap.getWidth() - r8, r15 + r9)), Math.max(r7, Math.min(this.bitmap.getHeight() - r8, r4 + r5))));
            float r10 = r9;
            float r16 = r5;
            r1.drawRect(((r10 - 0.5f) * r14) + r12, r13 + ((r16 - 0.5f) * r14), ((r10 + 0.5f) * r14) + r12, ((r16 + 0.5f) * r14) + r13, this.p);
            r9 = r9 + 1;
            r1 = r20;
            r4 = r4;
            r5 = r5;
            r6 = 4;
            r7 = 0;
            r8 = 1;
            goto L20
        L22:
            r5 = r5 + 1;
            r1 = r20;
            r7 = 0;
            r8 = 1;
            goto L17
        L23:
            r20.restore();
            this.ring.setStrokeWidth(AndroidUtilities.dp(2.0f));
            this.ring.setColor(-1);
            float r17 = r14 / 2.0f;
            r20.drawRect(r12 - r17, r13 - r17, r12 + r17, r13 + r17, this.ring);
            this.ring.setStrokeWidth(AndroidUtilities.dp(8.0f));
            this.ring.setColor(this.current);
            r20.drawCircle(r12, r13, AndroidUtilities.dp(4.0f) + r11, this.ring);
            this.ring.setStrokeWidth(AndroidUtilities.dp(1.5f));
            this.ring.setColor(-1);
            r20.drawCircle(r12, r13, r11 + AndroidUtilities.dp(8.0f), this.ring);
            return;
        L11:
            if (this.fromWallpaper == false) goto L13;
            String r18 = "Коснитесь цвета на обоях";
            String r19 = "Touch a colour on the wallpaper";
        L14:
            String r21 = IosgramConfig.t(r18, r19);
            float r22 = this.hint.measureText(r21);
            RectF r23 = new RectF(((getWidth() - r22) / 2.0f) - AndroidUtilities.dp(16.0f), (getHeight() / 2.0f) - AndroidUtilities.dp(20.0f), ((getWidth() + r22) / 2.0f) + AndroidUtilities.dp(16.0f), (getHeight() / 2.0f) + AndroidUtilities.dp(20.0f));
            this.ring.setStyle(Paint.Style.FILL);
            this.ring.setColor(-870573026);
            r1.drawRoundRect(r23, AndroidUtilities.dp(20.0f), AndroidUtilities.dp(20.0f), this.ring);
            this.hint.setColor(-1);
            r1.drawText(r21, (getWidth() - r22) / 2.0f, (getHeight() / 2.0f) + AndroidUtilities.dp(5.0f), this.hint);
            this.ring.setStyle(Paint.Style.STROKE);
            return;
        L13:
            r18 = "Коснитесь цвета на экране";
            r19 = "Touch a colour on the screen";
            goto L14
        L29:
            return;
        }

        private void drawSegments(Canvas r17) {
            float r9 = AndroidUtilities.dp(110.0f);
            float r1 = AndroidUtilities.dp(34.0f);
            float r10 = AndroidUtilities.statusBarHeight + AndroidUtilities.dp(12.0f);
            float r12 = (getWidth() / 2.0f) - r9;
            this.ring.setStyle(Paint.Style.FILL);
            this.ring.setColor(-870573026);
            float r13 = r12 + (r9 * 2.0f);
            float r14 = r10 + r1;
            float r15 = r1 / 2.0f;
            r17.drawRoundRect(r12 - AndroidUtilities.dp(3.0f), r10 - AndroidUtilities.dp(3.0f), AndroidUtilities.dp(3.0f) + r13, AndroidUtilities.dp(3.0f) + r14, AndroidUtilities.dp(3.0f) + r15, r15 + AndroidUtilities.dp(3.0f), this.ring);
            float r11 = r9 + r12;
            this.segScreen.set(r12, r10, r11, r14);
            this.segWall.set(r11, r10, r13, r14);
            this.ring.setColor(-10263706);
            if (this.fromWallpaper == false) goto L5;
            RectF r2 = this.segWall;
        L6:
            r17.drawRoundRect(r2, r15, r15, this.ring);
            this.hint.setColor(-1);
            String r3 = IosgramConfig.t("Экран", "Screen");
            String r4 = IosgramConfig.t("Обои", "Wallpaper");
            r17.drawText(r3, this.segScreen.centerX() - (this.hint.measureText(r3) / 2.0f), this.segScreen.centerY() + AndroidUtilities.dp(5.0f), this.hint);
            r17.drawText(r4, this.segWall.centerX() - (this.hint.measureText(r4) / 2.0f), this.segWall.centerY() + AndroidUtilities.dp(5.0f), this.hint);
            this.ring.setStyle(Paint.Style.STROKE);
            return;
        L5:
            r2 = this.segScreen;
            goto L6
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r8) {
            int r1 = 0;
            if (this.closed == true) goto L51;
            Bitmap r0 = this.bitmap;
            if (r0 == null) goto L51;
            if (r0.isRecycled() == true) goto L51;
            int[] r2 = new int[2];
            getLocationOnScreen(r2);
            if (r8.getAction() != 0) goto L18;
            if (this.segScreen.contains(r8.getX(), r8.getY()) == false) goto L13;
        L15:
            boolean r3 = true;
        L16:
            this.segTouch = r3;
            goto L18
        L13:
            if (this.segWall.contains(r8.getX(), r8.getY()) == true) goto L15;
            r3 = false;
        L18:
            if (this.segTouch == true) goto L20;
            int r4 = r8.getAction();
            if (r4 == 0) goto L49;
            if (r4 == 1) goto L44;
            if (r4 == 2) goto L49;
            if (r4 == 3) goto L42;
            return true;
        L42:
            IosgramColorPicker.m3726$$Nest$mendEyedropper(this.this$0, this, 0);
            return true;
        L44:
            performHapticFeedback(3);
            IosgramColorPicker r9 = this.this$0;
            if (this.x < 0.0f) goto L47;
            r1 = this.current;
        L47:
            IosgramColorPicker.m3726$$Nest$mendEyedropper(r9, this, r1);
            return true;
        L49:
            this.x = r8.getX();
            this.y = r8.getY();
            Bitmap r10 = this.bitmap;
            this.current = r10.getPixel(Math.max(0, Math.min(r10.getWidth() - 1, (int) (this.x + r2[0]))), Math.max(0, Math.min(this.bitmap.getHeight() - 1, (int) (this.y + r2[1])))) | (-16777216);
            invalidate();
            return true;
        L20:
            if (r8.getAction() != 1) goto L33;
            this.segTouch = false;
            boolean r11 = this.segWall.contains(r8.getX(), r8.getY());
            if (r11 == this.fromWallpaper) goto L35;
            if (r11 == false) goto L25;
            Bitmap r5 = IosgramColorPicker.m3728$$Nest$mwallpaperBitmap(this.this$0, this.screenW, this.screenH);
        L26:
            if (r11 == false) goto L28;
            if (r5 == null) goto L35;
        L28:
            this.fromWallpaper = r11;
            if (r11 == true) goto L31;
            r5 = this.screenBitmap;
        L31:
            this.bitmap = r5;
            this.y = -1.0f;
            this.x = -1.0f;
            performHapticFeedback(3);
            invalidate();
            goto L35
        L25:
            r5 = null;
        L35:
            return true;
        L33:
            if (r8.getAction() != 3) goto L35;
            this.segTouch = false;
        L51:
            return false;
        }
    }

    private class Eyedropper extends View {
        private final Paint p;
        private final Path path;
        final /* synthetic */ IosgramColorPicker this$0;

        Eyedropper(IosgramColorPicker r1, Context r2) {
            this.this$0 = r1;
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.p = r3;
            this.path = new Path();
            r3.setStrokeCap(Paint.Cap.ROUND);
            r3.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override // android.view.View
        protected void onDraw(Canvas r9) {
            float r0 = getWidth();
            float r1 = getHeight();
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(1.8f));
            this.p.setColor(IosColors.accent());
            r9.save();
            r9.translate(r0 / 2.0f, r1 / 2.0f);
            r9.rotate(45.0f);
            float r2 = AndroidUtilities.dp(1.0f);
            this.path.rewind();
            float r5 = 3.5f * r2;
            this.path.addRoundRect(new RectF((-3.5f) * r2, (-11.0f) * r2, r5, (-5.0f) * r2), r5, r5, Path.Direction.CW);
            r9.drawPath(this.path, this.p);
            float r4 = r2 * (-4.0f);
            r9.drawLine(r2 * (-5.5f), r4, r2 * 5.5f, r4, this.p);
            this.path.rewind();
            float r3 = (-2.4f) * r2;
            float r6 = (-3.0f) * r2;
            this.path.moveTo(r3, r6);
            float r7 = 7.0f * r2;
            this.path.lineTo(r3, r7);
            this.path.lineTo(0.0f, 11.0f * r2);
            float r8 = r2 * 2.4f;
            this.path.lineTo(r8, r7);
            this.path.lineTo(r8, r6);
            r9.drawPath(this.path, this.p);
            r9.restore();
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r3) {
            if (r3.getAction() != 0) goto L6;
            setAlpha(0.5f);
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

    private class GridView extends View {
        private final Path clip;
        private final Paint p;
        private final RectF r;
        final /* synthetic */ IosgramColorPicker this$0;

        GridView(IosgramColorPicker r1, Context r2) {
            this.this$0 = r1;
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.p = r3;
            this.clip = new Path();
            this.r = new RectF();
        }

        @Override // android.view.View
        protected void onMeasure(int r2, int r3) {
            int r4 = View.MeasureSpec.getSize(r2);
            setMeasuredDimension(r4, Math.min(Math.round((r4 / 12.0f) * 10.0f), AndroidUtilities.dp(270.0f)));
        }

        @Override // android.view.View
        protected void onDraw(Canvas r18) {
            float r7 = getWidth() / 12.0f;
            float r8 = getHeight() / 10.0f;
            this.r.set(0.0f, 0.0f, getWidth(), getHeight());
            this.clip.rewind();
            this.clip.addRoundRect(this.r, AndroidUtilities.dp(10.0f), AndroidUtilities.dp(10.0f), Path.Direction.CW);
            r18.save();
            r18.clipPath(this.clip);
            int r9 = -1;
            int r2 = -1;
            int r3 = -1;
            int r11 = 0;
        L4:
            if (r11 >= 10) goto L13;
            int r12 = r2;
            int r13 = r3;
            int r14 = 0;
        L7:
            if (r14 >= 12) goto L12;
            int r15 = IosgramColorPicker.gridColor(r14, r11);
            this.p.setColor(r15);
            int r4 = r14 + 1;
            r18.drawRect(r14 * r7, r11 * r8, (r4 * r7) + 0.5f, ((r11 + 1) * r8) + 0.5f, this.p);
            if ((r15 | (-16777216)) != IosgramColorPicker.m3724$$Nest$fgetcolor(this.this$0)) goto L11;
            r13 = r11;
            r12 = r14;
        L11:
            r14 = r4;
            goto L7
        L12:
            r11 = r11 + 1;
            r2 = r12;
            r3 = r13;
            goto L4
        L13:
            r18.restore();
            if (r2 < 0) goto L24;
            float r5 = AndroidUtilities.dp(1.5f);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(3.0f));
            Paint r6 = this.p;
            if (ColorUtils.calculateLuminance(IosgramColorPicker.m3724$$Nest$fgetcolor(this.this$0)) <= 0.85d) goto L18;
            r9 = -14935010;
        L18:
            r6.setColor(r9);
            this.r.set((r2 * r7) + r5, (r3 * r8) + r5, ((r2 + 1) * r7) - r5, ((r3 + 1) * r8) - r5);
            r18.drawRoundRect(this.r, AndroidUtilities.dp(4.0f), AndroidUtilities.dp(4.0f), this.p);
            this.p.setStyle(Paint.Style.FILL);
            return;
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r6) {
            if (r6.getAction() != 0) goto L6;
            getParent().requestDisallowInterceptTouchEvent(true);
        L6:
            if (r6.getAction() != 0) goto L8;
        L11:
            int r7 = IosgramColorPicker.gridColor(Math.max(0, Math.min(11, (int) (r6.getX() / (getWidth() / 12.0f)))), Math.max(0, Math.min(9, (int) (r6.getY() / (getHeight() / 10.0f))))) | (-16777216);
            if (r7 == IosgramColorPicker.m3724$$Nest$fgetcolor(this.this$0)) goto L14;
            IosgramColorPicker.m3727$$Nest$msetColor(this.this$0, r7, true);
            performHapticFeedback(4);
        L14:
            return true;
        L8:
            if (r6.getAction() == 2) goto L11;
            if (r6.getAction() != 1) goto L14;
            goto L11
        }
    }

    private class Slider extends View {
        private int cachedC0;
        private int cachedC1;
        private LinearGradient cachedGrad;
        private int cachedGradW;
        private final int channel;
        private final String name;
        private final Paint p;
        private final RectF r;
        private final Paint text;
        final /* synthetic */ IosgramColorPicker this$0;

        Slider(IosgramColorPicker r1, Context r2, int r3, String r4) {
            this.this$0 = r1;
            super(r2);
            Paint r5 = new Paint(1);
            IosFonts.onNewPaint(r5);
            this.p = r5;
            Paint r6 = new Paint(1);
            IosFonts.onNewPaint(r6);
            this.text = r6;
            this.r = new RectF();
            this.channel = r3;
            this.name = r4;
            IosFonts.paintSetTextSize(r6, AndroidUtilities.dp(13.0f));
        }

        private int value() {
            return (IosgramColorPicker.m3724$$Nest$fgetcolor(this.this$0) >> (16 - (this.channel << 3))) & 255;
        }

        private int with(int r3) {
            int r0 = 16 - (this.channel << 3);
            return ((IosgramColorPicker.m3724$$Nest$fgetcolor(this.this$0) & (~(255 << r0))) | (r3 << r0)) | (-16777216);
        }

        @Override // android.view.View
        protected void onDraw(Canvas r14) {
            IosFonts.paintSetTypeface(this.text, IosFonts.semibold());
            this.text.setColor(IosgramSheet.secondaryText());
            r14.drawText(this.name.toUpperCase(), 0.0f, AndroidUtilities.dp(14.0f), this.text);
            String r0 = String.valueOf(value());
            IosFonts.paintSetTypeface(this.text, IosFonts.regular());
            this.text.setColor(IosgramSheet.textColor());
            r14.drawText(r0, getWidth() - this.text.measureText(r0), AndroidUtilities.dp(14.0f), this.text);
            float r1 = AndroidUtilities.dp(24.0f);
            float r2 = AndroidUtilities.dp(30.0f);
            this.r.set(0.0f, r1, getWidth(), r1 + r2);
            int r10 = with(0);
            int r11 = with(255);
            int r3 = getWidth();
            LinearGradient r4 = this.cachedGrad;
            if (r4 != null) goto L5;
        L10:
            this.cachedGradW = r3;
            this.cachedC0 = r10;
            this.cachedC1 = r11;
            LinearGradient r5 = new LinearGradient(0.0f, 0.0f, Math.max(1, r3), 0.0f, r10, r11, Shader.TileMode.CLAMP);
            this.cachedGrad = r5;
            r4 = r5;
        L11:
            this.p.setShader(r4);
            float r6 = r2 / 2.0f;
            r14.drawRoundRect(this.r, r6, r6, this.p);
            this.p.setShader(null);
            float r7 = (((getWidth() - r2) * value()) / 255.0f) + r6;
            this.p.setColor(-1);
            this.p.setShadowLayer(AndroidUtilities.dp(3.0f), 0.0f, AndroidUtilities.dp(1.0f), 1073741824);
            float r8 = r1 + r6;
            r14.drawCircle(r7, r8, r6 - AndroidUtilities.dp(1.0f), this.p);
            this.p.clearShadowLayer();
            this.p.setColor(IosgramColorPicker.m3724$$Nest$fgetcolor(this.this$0));
            r14.drawCircle(r7, r8, r6 - AndroidUtilities.dp(5.0f), this.p);
            return;
        L5:
            if (this.cachedGradW != r3) goto L10;
            if (this.cachedC0 != r10) goto L10;
            if (this.cachedC1 == r11) goto L11;
            goto L10
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r4) {
            if (r4.getAction() != 0) goto L6;
            getParent().requestDisallowInterceptTouchEvent(true);
        L6:
            if (r4.getAction() != 0) goto L8;
        L11:
            float r0 = AndroidUtilities.dp(30.0f);
            IosgramColorPicker.m3727$$Nest$msetColor(this.this$0, with(Math.round(Math.max(0.0f, Math.min(1.0f, (r4.getX() - (r0 / 2.0f)) / (getWidth() - r0))) * 255.0f)), true);
        L12:
            return true;
        L8:
            if (r4.getAction() == 2) goto L11;
            if (r4.getAction() != 1) goto L12;
            goto L11
        }
    }

    private class SpectrumView extends View {
        private Bitmap bitmap;
        private final Path clip;
        private final Paint knob;
        private float knobX;
        private float knobY;
        private final Paint p;
        private final RectF r;
        final /* synthetic */ IosgramColorPicker this$0;

        SpectrumView(IosgramColorPicker r1, Context r2) {
            this.this$0 = r1;
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.p = r3;
            Paint r4 = new Paint(1);
            IosFonts.onNewPaint(r4);
            this.knob = r4;
            this.clip = new Path();
            this.r = new RectF();
            this.knobX = -1.0f;
            this.knobY = -1.0f;
        }

        @Override // android.view.View
        protected void onMeasure(int r2, int r3) {
            int r4 = View.MeasureSpec.getSize(r2);
            setMeasuredDimension(r4, Math.min(Math.round((r4 / 12.0f) * 10.0f), AndroidUtilities.dp(270.0f)));
        }

        private int colorAt(float r5, float r6) {
            float r4 = 1.0f;
            float r7 = Math.max(0.0f, Math.min(1.0f, r5)) * 360.0f;
            float r8 = Math.max(0.0f, Math.min(1.0f, r6));
            if (r8 >= 0.5f) goto L5;
            float r9 = r8 * 2.0f;
            float r10 = 1.0f;
            r4 = r9;
        L7:
            return Color.HSVToColor(new float[]{r7, r4, r10});
        L5:
            r10 = 1.0f - (((r8 - 0.5f) * 2.0f) * 0.92f);
            goto L7
        }

        @Override // android.view.View
        protected void onDraw(Canvas r14) {
            int r0 = getWidth();
            int r1 = getHeight();
            if (r0 <= 0) goto L24;
            if (r1 <= 0) goto L25;
            Bitmap r2 = this.bitmap;
            if (r2 != null) goto L8;
        L11:
            int r7 = Math.max(1, r0 / 2);
            int r11 = Math.max(1, r1 / 2);
            this.bitmap = Bitmap.createBitmap(r7, r11, Bitmap.Config.ARGB_8888);
            int[] r5 = new int[r7 * r11];
            int r4 = 0;
        L12:
            if (r4 >= r11) goto L17;
            int r6 = 0;
        L14:
            if (r6 >= r7) goto L16;
            r5[(r4 * r7) + r6] = colorAt(r6 / (r7 - 1), r4 / (r11 - 1));
            r6 = r6 + 1;
            goto L14
        L16:
            r4 = r4 + 1;
            goto L12
        L17:
            this.bitmap.setPixels(r5, 0, r7, 0, 0, r7, r11);
        L18:
            float r3 = r0;
            float r8 = r1;
            this.r.set(0.0f, 0.0f, r3, r8);
            this.clip.rewind();
            this.clip.addRoundRect(this.r, AndroidUtilities.dp(10.0f), AndroidUtilities.dp(10.0f), Path.Direction.CW);
            r14.save();
            r14.clipPath(this.clip);
            this.p.setFilterBitmap(true);
            r14.drawBitmap(this.bitmap, null, this.r, this.p);
            r14.restore();
            if (this.knobX < 0.0f) goto L26;
            float r9 = AndroidUtilities.dp(13.0f);
            float r10 = AndroidUtilities.dp(2.0f) + r9;
            float r12 = Math.max(r10, Math.min(r3 - r10, this.knobX));
            float r13 = Math.max(r10, Math.min(r8 - r10, this.knobY));
            this.knob.setStyle(Paint.Style.FILL);
            this.knob.setColor(IosgramColorPicker.m3724$$Nest$fgetcolor(this.this$0));
            r14.drawCircle(r12, r13, r9, this.knob);
            this.knob.setStyle(Paint.Style.STROKE);
            this.knob.setStrokeWidth(AndroidUtilities.dp(3.0f));
            this.knob.setColor(-1);
            this.knob.setShadowLayer(AndroidUtilities.dp(3.0f), 0.0f, AndroidUtilities.dp(1.0f), 1073741824);
            r14.drawCircle(r12, r13, r9, this.knob);
            this.knob.clearShadowLayer();
            return;
        L26:
            return;
        L8:
            if (r2.getWidth() != (r0 / 2)) goto L11;
            if (this.bitmap.getHeight() == (r1 / 2)) goto L18;
        L25:
            return;
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r5) {
            if (r5.getAction() != 0) goto L6;
            getParent().requestDisallowInterceptTouchEvent(true);
        L6:
            if (r5.getAction() != 0) goto L8;
        L11:
            this.knobX = Math.max(0.0f, Math.min(getWidth(), r5.getX()));
            this.knobY = Math.max(0.0f, Math.min(getHeight(), r5.getY()));
            IosgramColorPicker.m3727$$Nest$msetColor(this.this$0, colorAt(this.knobX / getWidth(), this.knobY / getHeight()) | (-16777216), true);
        L12:
            return true;
        L8:
            if (r5.getAction() == 2) goto L11;
            if (r5.getAction() != 1) goto L12;
            goto L11
        }
    }

    private class Swatch extends View {
        private final Paint p;
        private final RectF r;
        final /* synthetic */ IosgramColorPicker this$0;

        Swatch(IosgramColorPicker r1, Context r2) {
            this.this$0 = r1;
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.p = r3;
            this.r = new RectF();
        }

        @Override // android.view.View
        protected void onDraw(Canvas r5) {
            this.r.set(0.0f, 0.0f, getWidth(), getHeight());
            this.p.setColor(IosgramColorPicker.m3724$$Nest$fgetcolor(this.this$0));
            r5.drawRoundRect(this.r, AndroidUtilities.dp(12.0f), AndroidUtilities.dp(12.0f), this.p);
        }
    }

    public static /* synthetic */ void $r8$lambda$EI0mlzyUnU1SBCFWQ200uRxRRuQ(IosgramColorPicker r0, View r1) {
        r0.lambda$new$1(r1);
    }

    public static /* synthetic */ void $r8$lambda$MDQ1Nj6vXOEclIAJAiIrd7K6EuE(IosgramColorPicker r0, View r1) {
        r0.lambda$new$0(r1);
    }

    public static /* synthetic */ void $r8$lambda$nCgVDxT0EABPK3H5_BONKqx8EoQ(IosgramColorPicker r0, int r1) {
        r0.showPage(r1);
    }

    public static /* synthetic */ void $r8$lambda$saKNQOodD0gGO1Pi7N3m75ykZhc(IosgramColorPicker r0, Bitmap r1, int r2, int r3, Activity r4, View r5, int r6) {
        r0.lambda$startEyedropper$2(r1, r2, r3, r4, r5, r6);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcolor, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3724$$Nest$fgetcolor(IosgramColorPicker r0) {
        return r0.color;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetupdatingHex, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3725$$Nest$fgetupdatingHex(IosgramColorPicker r0) {
        return r0.updatingHex;
    }

    /* JADX INFO: renamed from: -$$Nest$mendEyedropper, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3726$$Nest$mendEyedropper(IosgramColorPicker r0, View r1, int r2) {
        r0.endEyedropper(r1, r2);
    }

    /* JADX INFO: renamed from: -$$Nest$msetColor, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3727$$Nest$msetColor(IosgramColorPicker r0, int r1, boolean r2) {
        r0.setColor(r1, r2);
    }

    /* JADX INFO: renamed from: -$$Nest$mwallpaperBitmap, reason: not valid java name */
    static /* bridge */ /* synthetic */ Bitmap m3728$$Nest$mwallpaperBitmap(IosgramColorPicker r0, int r1, int r2) {
        return r0.wallpaperBitmap(r1, r2);
    }

    public IosgramColorPicker(final Context r19, CharSequence r20, int r21, Utilities.Callback<Integer> r22) {
        super(r19, r20);
        this.rgb = new Slider[3];
        this.color = r21 | (-16777216);
        this.onPicked = r22;
        Eyedropper r3 = new Eyedropper(this, r19);
        r3.setOnClickListener(new IosgramColorPicker$$ExternalSyntheticLambda0(this));
        this.header.addView(r3, LayoutHelper.createFrame(34, 34.0f, 19, 12.0f, 0.0f, 0.0f, 0.0f));
        this.content.addView(new IosgramSegmented(r19, new String[]{IosgramConfig.t("Сетка", "Grid"), IosgramConfig.t("Спектр", "Spectrum"), IosgramConfig.t("Ползунки", "Sliders")}, 0, new IosgramColorPicker$$ExternalSyntheticLambda1(this)), LayoutHelper.createLinear(-1, 32, 16.0f, 0.0f, 16.0f, 14.0f));
        this.pages = new FrameLayout(r19);
        this.grid = new GridView(this, r19);
        this.spectrum = new SpectrumView(this, r19);
        LinearLayout r4 = new LinearLayout(r19);
        this.sliders = r4;
        r4.setOrientation(1);
        String[] r5 = {IosgramConfig.t("Красный", "Red"), IosgramConfig.t("Зелёный", "Green"), IosgramConfig.t("Синий", "Blue")};
        int r6 = 0;
    L4:
        if (r6 >= 3) goto L6;
        this.rgb[r6] = new Slider(this, r19, r6, r5[r6]);
        this.sliders.addView(this.rgb[r6], LayoutHelper.createLinear(-1, 62));
        r6 = r6 + 1;
        goto L4
    L6:
        LinearLayout r2 = new LinearLayout(r19);
        r2.setOrientation(0);
        r2.setGravity(16);
        TextView r7 = new TextView(r19);
        IosFonts.textViewSetTypeface(r7, IosFonts.regular());
        IosFonts.textViewSetTextSize(r7, 1, 15.0f);
        r7.setTextColor(textColor());
        r7.setText(IosgramConfig.t("HEX-код #", "Hex Color #"));
        r2.addView(r7, LayoutHelper.createLinear(0, -2, 1.0f));
        EditTextBoldCursor r8 = new EditTextBoldCursor(r19);
        this.hex = r8;
        IosFonts.textViewSetTypeface(r8, IosFonts.regular());
        IosFonts.textViewSetTextSize(r8, 1, 15.0f);
        r8.setTextColor(textColor());
        r8.setGravity(17);
        r8.setSingleLine(true);
        r8.setInputType(528385);
        r8.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        r8.setCursorColor(IosColors.accent());
        GradientDrawable r9 = new GradientDrawable();
        r9.setCornerRadius(AndroidUtilities.dp(8.0f));
        if (dark() == false) goto L9;
        int r10 = -12961220;
    L10:
        r9.setColor(r10);
        r8.setBackground(r9);
        r8.setPadding(AndroidUtilities.dp(6.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(6.0f));
        r8.addTextChangedListener(new AnonymousClass1(this));
        r2.addView(r8, LayoutHelper.createLinear(92, -2));
        this.sliders.addView(r2, LayoutHelper.createLinear(-1, -2, 0.0f, 6.0f, 0.0f, 0.0f));
        this.pages.setClipChildren(false);
        this.pages.setClipToPadding(false);
        this.pages.addView(this.grid, LayoutHelper.createFrame(-1, -2.0f));
        this.pages.addView(this.spectrum, LayoutHelper.createFrame(-1, -2.0f));
        this.pages.addView(this.sliders, LayoutHelper.createFrame(-1, -2.0f));
        ScrollView r11 = new AnonymousClass2(this, r19);
        r11.setClipChildren(false);
        r11.setClipToPadding(false);
        r11.setVerticalScrollBarEnabled(false);
        r11.addView(this.pages, LayoutHelper.createFrame(-1, -2.0f, 48, 16.0f, 4.0f, 16.0f, 4.0f));
        this.content.addView(r11, LayoutHelper.createLinear(-1, -2));
        showPage(0);
        View r12 = new View(r19);
        if (dark() == false) goto L13;
        int r13 = 872415231;
    L14:
        r12.setBackgroundColor(r13);
        this.content.addView(r12, LayoutHelper.createLinear(-1, 1, 16.0f, 18.0f, 16.0f, 14.0f));
        LinearLayout r14 = new LinearLayout(r19);
        r14.setOrientation(0);
        r14.setGravity(16);
        Swatch r15 = new Swatch(this, r19);
        this.swatch = r15;
        r14.addView(r15, LayoutHelper.createLinear(64, 50));
        ButtonWithCounterView r16 = new ButtonWithCounterView(r19, null);
        r16.setText(IosgramConfig.t("Применить", "Apply"), false);
        r16.setRoundRadius(25);
        r16.setOnClickListener(new IosgramColorPicker$$ExternalSyntheticLambda2(this));
        r14.addView(r16, LayoutHelper.createLinear(0, 50, 1.0f, 12, 0, 0, 0));
        this.content.addView(r14, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 16.0f));
        setColor(this.color, true);
        return;
    L13:
        r13 = 520093696;
        goto L14
    L9:
        r10 = -1447445;
        goto L10
    }

    private /* synthetic */ void lambda$new$0(View r1) {
        startEyedropper();
    }

    private /* synthetic */ void lambda$new$1(View r1) {
        AndroidUtilities.hideKeyboard(this.hex);
        dismiss();
        Utilities.Callback<Integer> r2 = this.onPicked;
        if (r2 == null) goto L6;
        r2.run(Integer.valueOf(this.color));
        return;
    }

    private void showPage(int r5) {
        GridView r0 = this.grid;
        int r1 = 0;
        if (r5 != 0) goto L5;
        int r3 = 0;
    L6:
        r0.setVisibility(r3);
        SpectrumView r2 = this.spectrum;
        if (r5 != 1) goto L9;
        int r4 = 0;
    L10:
        r2.setVisibility(r4);
        LinearLayout r6 = this.sliders;
        if (r5 == 2) goto L13;
        r1 = 8;
    L13:
        r6.setVisibility(r1);
        if (r5 == 2) goto L17;
        AndroidUtilities.hideKeyboard(this.hex);
        return;
    L17:
        return;
    L9:
        r4 = 8;
        goto L10
    L5:
        r3 = 8;
        goto L6
    }

    private void setColor(int r5, boolean r6) {
        this.color = r5 | (-16777216);
        this.grid.invalidate();
        this.spectrum.invalidate();
        Slider[] r7 = this.rgb;
        int r0 = r7.length;
        int r2 = 0;
    L3:
        if (r2 >= r0) goto L8;
        Slider r3 = r7[r2];
        if (r3 == null) goto L7;
        r3.invalidate();
    L7:
        r2 = r2 + 1;
        goto L3
    L8:
        Swatch r8 = this.swatch;
        if (r8 == null) goto L11;
        r8.invalidate();
    L11:
        if (r6 == false) goto L19;
        EditTextBoldCursor r9 = this.hex;
        if (r9 == null) goto L20;
        this.updatingHex = true;
        r9.setText(String.format("%06X", new Object[]{Integer.valueOf(this.color & 16777215)}));
        this.updatingHex = false;
        return;
    L20:
        return;
    }

    static {
        GRID_HUES = new float[]{196.0f, 210.0f, 228.0f, 262.0f, 292.0f, 330.0f, 2.0f, 18.0f, 32.0f, 44.0f, 56.0f, 88.0f};
    }

    static int gridColor(int r5, int r6) {
        float r0 = 1.0f;
        if (r6 != 0) goto L6;
        int r7 = Math.round((1.0f - (r5 / 11.0f)) * 255.0f);
        return Color.rgb(r7, r7, r7);
    L6:
        float r8 = GRID_HUES[r5];
        if (r6 > 5) goto L9;
        float r9 = (((r6 - 1) * 0.76f) / 4.0f) + 0.24f;
    L11:
        return Color.HSVToColor(new float[]{r8, r0, r9});
    L9:
        r0 = 1.0f - (((r6 - 5) * 0.72f) / 4.0f);
        r9 = 1.0f;
        goto L11
    }

    private void startEyedropper() {
        final Activity r6 = AndroidUtilities.findActivity(getContext());
        if (r6 != null) goto L5;
        return;
    L5:
        if (this.dropperStarting == false) goto L7;
        return;
    L7:
        if (this.screen != null) goto L32;
        final View r7 = r6.getWindow().getDecorView();
        final int r4 = r7.getWidth();
        final int r5 = r7.getHeight();
        if (r4 <= 0) goto L33;
        if (r5 <= 0) goto L34;
        AndroidUtilities.hideKeyboard(this.hex);
        if (Build.VERSION.SDK_INT < 26) goto L23;
        this.dropperStarting = true;
        final Bitmap r3 = Bitmap.createBitmap(r4, r5, Bitmap.Config.ARGB_8888);     // Catch: Throwable -> L20
        Window r0 = r6.getWindow();     // Catch: Throwable -> L20
        final IosgramColorPicker r2 = this;
        ImageLoader$7$.ExternalSyntheticApiModelOutline0.m(r0, r3, new IosgramColorPicker$$ExternalSyntheticLambda3(r2, r3, r4, r5, r6, r7), new Handler(Looper.getMainLooper()));     // Catch: Throwable -> L18
        return;
    L18:
        th = th;
    L22:
        r2.dropperStarting = false;
        FileLog.e(th);
    L24:
        r2.startEyedropperLegacy(r6, r7, r4, r5);
        return;
    L20:
        th = th;
        r2 = this;
        goto L22
    L23:
        r2 = this;
        goto L24
    L34:
        return;
    L33:
        return;
    }

    private /* synthetic */ void lambda$startEyedropper$2(Bitmap r2, int r3, int r4, Activity r5, View r6, int r7) {
        this.dropperStarting = false;
        if (r7 != 0) goto L6;
        showDropper(r2, r3, r4);
        return;
    L6:
        r2.recycle();
        startEyedropperLegacy(r5, r6, r3, r4);
    }

    private void startEyedropperLegacy(Activity r2, View r3, int r4, int r5) {
        Bitmap r6 = AndroidUtilities.snapshotView(r3);     // Catch: Throwable -> L4
    L5:
        if (r6 != null) goto L10;
        Bitmap r7 = wallpaperBitmap(r4, r5);
        if (r7 != null) goto L9;
        return;
    L9:
        r6 = r7.copy(Bitmap.Config.ARGB_8888, false);
    L10:
        showDropper(r6, r4, r5);
        return;
    L4:
        r6 = null;
        goto L5
    }

    private void showDropper(Bitmap r7, int r8, int r9) {
        if (isShowing() == true) goto L5;
    L8:
        r7.recycle();
        return;
    L5:
        if (this.containerView == null) goto L8;
        this.screen = r7;
        getContainer().addView(new DropperOverlay(this, getContext(), this.screen, r8, r9), new FrameLayout.LayoutParams(-1, -1));
        this.containerView.animate().translationY(this.containerView.getHeight() + AndroidUtilities.dp(40.0f)).setDuration(220).start();
    }

    private void endEyedropper(View r5, int r6) {
        if (r5.getParent() == null) goto L17;
        getContainer().removeView(r5);
        if ((r5 instanceof DropperOverlay) == false) goto L7;
        ((DropperOverlay) r5).closed = true;
    L7:
        this.containerView.animate().translationY(0.0f).setDuration(260).start();
        if (r6 == 0) goto L10;
        setColor(r6, true);
    L10:
        Bitmap r7 = this.screen;
        if (r7 == null) goto L13;
        r7.recycle();
        this.screen = null;
    L13:
        Bitmap r8 = this.wallpaper;
        if (r8 == null) goto L18;
        r8.recycle();
        this.wallpaper = null;
        return;
    L18:
        return;
    }

    private Bitmap wallpaperBitmap(int r11, int r12) {
        Bitmap r0 = this.wallpaper;
        if (r0 == null) goto L22;
        return r0;
    L22:
        Drawable r1 = Theme.getCachedWallpaper();     // Catch: Throwable -> L19
        if (r1 == null) goto L18;
        if (r11 <= 0) goto L18;
        if (r12 <= 0) goto L18;
        Bitmap r2 = Bitmap.createBitmap(r11, r12, Bitmap.Config.ARGB_8888);     // Catch: Throwable -> L19
        Canvas r3 = new Canvas(r2);     // Catch: Throwable -> L19
        r3.drawColor(-16777216);     // Catch: Throwable -> L19
        if ((r1 instanceof BitmapDrawable) == true) goto L13;
    L15:
        r1.setBounds(0, 0, r11, r12);     // Catch: Throwable -> L19
        r1.draw(r3);     // Catch: Throwable -> L19
    L16:
        this.wallpaper = r2;     // Catch: Throwable -> L19
    L21:
        return this.wallpaper;
    L13:
        if (((BitmapDrawable) r1).getBitmap() == null) goto L15;
        Bitmap r4 = ((BitmapDrawable) r1).getBitmap();     // Catch: Throwable -> L19
        float r13 = r11;
        float r14 = r12;
        float r5 = Math.max(r13 / r4.getWidth(), r14 / r4.getHeight());     // Catch: Throwable -> L19
        float r6 = r4.getWidth() * r5;     // Catch: Throwable -> L19
        float r7 = r4.getHeight() * r5;     // Catch: Throwable -> L19
        RectF r8 = new RectF((r13 - r6) / 2.0f, (r14 - r7) / 2.0f, (r13 + r6) / 2.0f, (r14 + r7) / 2.0f);     // Catch: Throwable -> L19
        Paint r15 = new Paint(2);     // Catch: Throwable -> L19
        IosFonts.onNewPaint(r15);     // Catch: Throwable -> L19
        r3.drawBitmap(r4, null, r8, r15);     // Catch: Throwable -> L19
    L18:
        return null;
    L19:
        this.wallpaper = null;
        goto L21
    }
}
