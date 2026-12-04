package org.telegram.ui.iosgram;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.core.graphics.ColorUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.tabbar.IosTabBarView;
import org.telegram.ui.ios.tabbar.IosTabItemView;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramTabEditor extends FrameLayout {
    private static final int EXT_COLS = 4;
    private float appear;
    private Bitmap backdrop;
    private final Paint backdropPaint;
    private final RectF backdropRect;
    private final IosTabBarView bar;
    private float barH;
    private final ArrayList<String> barKeys;
    private ValueAnimator capAnimator;
    private float capLeft;
    private float capTop;
    private float capW;
    private final TextPaint captionPaint;
    private final HashMap<String, Cell> cells;
    private float deleteAlpha;
    private ValueAnimator deleteAnimator;
    private float deleteHover;
    private final IosgramViewerChrome.GlassCapsule doneButton;
    private float downX;
    private float downY;
    private Cell dragCell;
    private boolean dragFromExtras;
    private ValueAnimator extAnimator;
    private float extTop;
    private float extW;
    private final ArrayList<String> extraKeys;
    private final Paint fill;
    private boolean finishing;
    private boolean geometryReady;
    private float grabDx;
    private float grabDy;
    private final TextView hint;
    private final Host host;
    private ValueAnimator hoverAnimator;
    private boolean hoverDelete;
    private float inset;
    private float itemH;
    private float itemW;
    private ValueAnimator jiggle;
    private float maxCapW;
    private final Paint paint;
    private final Path path;
    private int phantomIndex;
    private View pressedButton;
    private final RectF rect;
    private final IosgramViewerChrome.GlassCapsule resetButton;
    private boolean resetRequested;
    private final Runnable restoreHint;
    private final Paint rim;
    private final IosgramViewerChrome.GlassButton search;
    private float targetCx;
    private float targetCy;
    private Cell touchCell;
    private boolean touchOnBadge;
    private final int touchSlop;

    private class Cell extends FrameLayout {
        static final int MINUS = 1;
        static final int NONE = 0;
        static final int PLUS = 2;
        int badge;
        private ValueAnimator badgeAnimator;
        float badgeScale;
        private final Paint bp;
        boolean inBar;
        IosTabItemView item;
        final String key;
        final float phase;
        final /* synthetic */ IosgramTabEditor this$0;

        public static /* synthetic */ void $r8$lambda$Im9uM48MwlR8Yo48g4fXDvTiM10(Cell r0, ValueAnimator r1) {
            r0.lambda$setBadge$0(r1);
        }

        Cell(IosgramTabEditor r5, Context r6, String r7) {
            this.this$0 = r5;
            super(r6);
            this.phase = (float) ((Math.random() * 3.141592653589793d) * 2.0d);
            this.badge = 0;
            Paint r0 = new Paint(1);
            IosFonts.onNewPaint(r0);
            this.bp = r0;
            this.key = r7;
            setWillNotDraw(false);
            setClipChildren(false);
            IosTabItemView r8 = IosgramTabEditor.m4071$$Nest$fgethost(r5).createItem(r7);
            this.item = r8;
            r8.setClickable(false);
            this.item.setLongClickable(false);
            this.item.setOnClickListener(null);
            this.item.setOnLongClickListener(null);
            addView(this.item, LayoutHelper.createFrame(-1, -1.0f));
        }

        void setBadge(int r7, boolean r8) {
            int r0 = this.badge;
            final float r1 = 1.0f;
            if (r0 != r7) goto L13;
            float r3 = this.badgeScale;
            if (r7 != 0) goto L10;
            if (r3 != 0.0f) goto L13;
            return;
        L10:
            if (r3 != 1.0f) goto L13;
            return;
        L13:
            if (r0 != 0) goto L15;
            boolean r2 = true;
        L16:
            if (r7 == 0) goto L18;
            this.badge = r7;
        L19:
            ValueAnimator r5 = this.badgeAnimator;
            if (r5 == null) goto L22;
            r5.cancel();
        L22:
            if (r8 == true) goto L28;
            this.badgeScale = r1;
            if (r7 != 0) goto L26;
            this.badge = 0;
        L26:
            invalidate();
            return;
        L28:
            if (r2 == false) goto L30;
            float r9 = 0.0f;
        L31:
            ValueAnimator r10 = ValueAnimator.ofFloat(new float[]{r9, r1});
            this.badgeAnimator = r10;
            r10.setDuration(220);
            ValueAnimator r11 = this.badgeAnimator;
            if (r1 <= 0.0f) goto L34;
            CubicBezierInterpolator r12 = CubicBezierInterpolator.EASE_OUT_BACK;
        L35:
            r11.setInterpolator(r12);
            this.badgeAnimator.addUpdateListener(new IosgramTabEditor$Cell$$ExternalSyntheticLambda0(this));
            this.badgeAnimator.addListener(new AnonymousClass1(this, r1));
            this.badgeAnimator.start();
            return;
        L34:
            r12 = CubicBezierInterpolator.EASE_IN;
            goto L35
        L30:
            r9 = this.badgeScale;
            goto L31
        L18:
            r1 = 0.0f;
            goto L19
        L15:
            r2 = false;
            goto L16
        }

        private /* synthetic */ void lambda$setBadge$0(ValueAnimator r1) {
            this.badgeScale = ((Float) r1.getAnimatedValue()).floatValue();
            invalidate();
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void dispatchDraw(Canvas r13) {
            super.dispatchDraw(r13);
            if (this.badge != 0) goto L5;
            return;
        L5:
            if (this.badgeScale <= 0.0f) goto L25;
            float r0 = AndroidUtilities.dp(9.5f) * this.badgeScale;
            float r4 = AndroidUtilities.dp(10.0f);
            float r7 = AndroidUtilities.dp(8.0f);
            boolean r2 = IosgramViewerChrome.dark();
            this.bp.setStyle(Paint.Style.FILL);
            int r3 = this.badge;
            Paint r5 = this.bp;
            if (r3 != 2) goto L9;
            r5.setColor(-13318311);
        L14:
            if (Build.VERSION.SDK_INT < 28) goto L16;
            this.bp.setShadowLayer(AndroidUtilities.dp(2.0f), 0.0f, AndroidUtilities.dp(0.5f), 855638016);
        L16:
            r13.drawCircle(r4, r7, r0, this.bp);
            this.bp.clearShadowLayer();
            this.bp.setStyle(Paint.Style.STROKE);
            this.bp.setStrokeWidth(AndroidUtilities.dp(2.0f));
            this.bp.setStrokeCap(Paint.Cap.ROUND);
            Paint r1 = this.bp;
            int r6 = -1;
            if (this.badge == 2) goto L20;
            if (r2 == true) goto L20;
            r6 = -16777216;
        L20:
            r1.setColor(r6);
            float r8 = AndroidUtilities.dp(4.5f) * this.badgeScale;
            r13.drawLine(r4 - r8, r7, r4 + r8, r7, this.bp);
            if (this.badge != 2) goto L26;
            r13.drawLine(r4, r7 - r8, r4, r7 + r8, this.bp);
            return;
        L26:
            return;
        L9:
            if (r2 == false) goto L11;
            int r9 = -12040118;
        L12:
            r5.setColor(r9);
            goto L14
        L11:
            r9 = -3026474;
            goto L12
        }
    }

    public interface Host {
        IosTabItemView createItem(String r1);

        void onEditorFinished(List<String> r1);

        List<String> stockOrder();
    }

    /* JADX INFO: renamed from: $r8$lambda$0fZ2u4jowG-PF3Oqtzi0JtA9J6Q, reason: not valid java name */
    public static /* synthetic */ void m4067$r8$lambda$0fZ2u4jowGPF3Oqtzi0JtA9J6Q(IosgramTabEditor r0, ValueAnimator r1) {
        r0.lambda$animateDelete$8(r1);
    }

    public static /* synthetic */ void $r8$lambda$B00ZuhXo23YXTI2OVlSzBEMrge8(IosgramTabEditor r0, ValueAnimator r1) {
        r0.lambda$animateCapsules$5(r1);
    }

    public static /* synthetic */ void $r8$lambda$IZwRjJFglkJi4ikkFMIdyiOMOpk(IosgramTabEditor r0, ValueAnimator r1) {
        r0.lambda$show$2(r1);
    }

    public static /* synthetic */ void $r8$lambda$Mvgfhc2b_qKfuk0O7p9f6VzMyWM(IosgramTabEditor r0, ValueAnimator r1) {
        r0.lambda$finish$4(r1);
    }

    public static /* synthetic */ void $r8$lambda$alkUSurGlGFn8GZxLVZbC5P0OYA(IosgramTabEditor r0, View r1) {
        r0.lambda$new$1(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$lvoZeY_EcTII7-ioub9E5rdPbEA, reason: not valid java name */
    public static /* synthetic */ void m4068$r8$lambda$lvoZeY_EcTII7ioub9E5rdPbEA(IosgramTabEditor r0, View r1) {
        r0.lambda$new$0(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$mI0JE2C-WukUuw36TRQaDAqNqww, reason: not valid java name */
    public static /* synthetic */ void m4069$r8$lambda$mI0JE2CWukUuw36TRQaDAqNqww(IosgramTabEditor r0) {
        r0.setDefaultHint();
    }

    public static /* synthetic */ void $r8$lambda$mKvO5BHjSTAFR_qgEfldk51nE1g(IosgramTabEditor r0) {
        r0.lambda$openMiniAppSheet$7();
    }

    public static /* synthetic */ void $r8$lambda$uInQ3o9Fwd2vhqvwk7DLIwggh8Q(IosgramTabEditor r0, ValueAnimator r1) {
        r0.lambda$show$3(r1);
    }

    public static /* synthetic */ void $r8$lambda$uMXN7jH9EwsL9S03F5kVEOcIOcY(IosgramTabEditor r0, ValueAnimator r1) {
        r0.lambda$animateHover$9(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$xKQQJGDI-qkE6GzRb2NW9xKDRps, reason: not valid java name */
    public static /* synthetic */ void m4070$r8$lambda$xKQQJGDIqkE6GzRb2NW9xKDRps(IosgramTabEditor r0, ValueAnimator r1) {
        r0.lambda$animateCapsules$6(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgethost, reason: not valid java name */
    static /* bridge */ /* synthetic */ Host m4071$$Nest$fgethost(IosgramTabEditor r0) {
        return r0.host;
    }

    private static int Color_alpha(int r0) {
        return r0 >>> 24;
    }

    public IosgramTabEditor(Context r11, Host r12, IosTabBarView r13, List<String> r14) {
        super(r11);
        ArrayList<String> r0 = new ArrayList();
        this.barKeys = r0;
        this.extraKeys = new ArrayList();
        this.cells = new HashMap();
        Paint r1 = new Paint(1);
        IosFonts.onNewPaint(r1);
        this.fill = r1;
        Paint r2 = new Paint(1);
        IosFonts.onNewPaint(r2);
        this.rim = r2;
        Paint r3 = new Paint(1);
        IosFonts.onNewPaint(r3);
        this.paint = r3;
        TextPaint r4 = new TextPaint(1);
        IosFonts.onNewPaint(r4);
        this.captionPaint = r4;
        this.rect = new RectF();
        this.path = new Path();
        Paint r5 = new Paint(2);
        IosFonts.onNewPaint(r5);
        this.backdropPaint = r5;
        this.backdropRect = new RectF();
        this.phantomIndex = -1;
        this.restoreHint = new IosgramTabEditor$$ExternalSyntheticLambda8(this);
        this.host = r12;
        this.bar = r13;
        setWillNotDraw(false);
        setClipChildren(false);
        this.touchSlop = ViewConfiguration.get(r11).getScaledTouchSlop();
        r0.addAll(r14);
        Iterator<String> r15 = IosgramTabs.ALL.iterator();
    L4:
        if (r15.hasNext() == false) goto L8;
        String r16 = r15.next();
        if (this.barKeys.contains(r16) == true) goto L4;
        this.extraKeys.add(r16);
        goto L4
    L8:
        IosFonts.paintSetTypeface(this.captionPaint, IosFonts.semibold());
        IosFonts.paintSetTextSize(this.captionPaint, AndroidUtilities.dp(13.0f));
        this.captionPaint.setColor(-855638017);
        TextView r17 = new TextView(r11);
        this.hint = r17;
        r17.setTextColor(-1);
        IosFonts.textViewSetTextSize(r17, 1, 15.0f);
        IosFonts.textViewSetTypeface(r17, IosFonts.regular());
        r17.setGravity(17);
        r17.setLineSpacing(AndroidUtilities.dp(2.0f), 1.0f);
        setDefaultHint();
        addView(r17, LayoutHelper.createFrame(-1, -2.0f, 48, 32.0f, 0.0f, 32.0f, 0.0f));
        IosgramViewerChrome.GlassButton r18 = new IosgramViewerChrome.GlassButton(r11, 9);
        this.search = r18;
        r18.setAlpha(0.55f);
        r18.setClickable(false);
        r18.setBackground(null);
        addView(r18, new FrameLayout.LayoutParams(0, 0));
        IosgramViewerChrome.GlassCapsule r19 = pill(r11, IosgramConfig.t("Сбросить", "Reset"), false);
        this.resetButton = r19;
        if ((r19.getChildAt(0) instanceof TextView) == false) goto L15;
        TextView r6 = (TextView) r19.getChildAt(0);
        if (IosColors.isDark() == false) goto L13;
        int r7 = -47814;
    L14:
        r6.setTextColor(r7);
        goto L15
    L13:
        r7 = -50384;
    L15:
        r19.setOnClickListener(new IosgramTabEditor$$ExternalSyntheticLambda9(this));
        addView(r19, LayoutHelper.createFrame(-2, 52.0f, 51, 10.0f, 0.0f, 0.0f, 0.0f));
        IosgramViewerChrome.GlassCapsule r110 = pill(r11, IosgramConfig.t("Готово", "Done"), true);
        this.doneButton = r110;
        r110.setOnClickListener(new IosgramTabEditor$$ExternalSyntheticLambda10(this));
        addView(r110, LayoutHelper.createFrame(-2, 52.0f, 53, 0.0f, 0.0f, 10.0f, 0.0f));
        int r8 = AndroidUtilities.statusBarHeight + AndroidUtilities.dp(6.0f);
        ((FrameLayout.LayoutParams) r19.getLayoutParams()).topMargin = r8;
        ((FrameLayout.LayoutParams) r110.getLayoutParams()).topMargin = r8;
        r17.setAlpha(0.0f);
        Iterator<String> r111 = this.barKeys.iterator();
    L17:
        if (r111.hasNext() == false) goto L19;
        addCell(r111.next(), true);
        goto L17
    L19:
        Iterator<String> r112 = this.extraKeys.iterator();
    L21:
        if (r112.hasNext() == false) goto L23;
        addCell(r112.next(), false);
        goto L21
    }

    private /* synthetic */ void lambda$new$0(View r1) {
        reset();
    }

    private /* synthetic */ void lambda$new$1(View r1) {
        finish();
    }

    public void setBackdrop(Bitmap r1) {
        this.backdrop = r1;
        invalidate();
    }

    private boolean inside(View r3, float r4, float r5) {
        if (r3.getVisibility() == 0) goto L5;
        return false;
    L5:
        if (r4 >= ((r3.getLeft() + r3.getTranslationX()) - AndroidUtilities.dp(6.0f))) goto L7;
        return false;
    L7:
        if (r4 <= ((r3.getRight() + r3.getTranslationX()) + AndroidUtilities.dp(6.0f))) goto L9;
        return false;
    L9:
        if (r5 >= ((r3.getTop() + r3.getTranslationY()) - AndroidUtilities.dp(6.0f))) goto L11;
        return false;
    L11:
        if (r5 > ((r3.getBottom() + r3.getTranslationY()) + AndroidUtilities.dp(6.0f))) goto L19;
        return true;
    L19:
        return false;
    }

    @Override // android.view.ViewGroup, android.view.View
    public boolean dispatchTouchEvent(MotionEvent r7) {
        if (this.finishing == false) goto L5;
        return true;
    L5:
        float r0 = r7.getX();
        float r2 = r7.getY();
        int r3 = r7.getActionMasked();
        if (r3 == 0) goto L8;
    L18:
        View r5 = this.pressedButton;
        if (r5 != null) goto L21;
        onTouchEvent(r7);
        return true;
    L21:
        if (r3 != 2) goto L24;
        r5.setPressed(inside(r5, r0, r2));
    L35:
        return true;
    L24:
        if (r3 == 1) goto L26;
        if (r3 != 3) goto L35;
    L26:
        this.pressedButton = null;
        r5.setPressed(false);
        if (r3 != 1) goto L35;
        if (inside(r5, r0, r2) == false) goto L35;
        r5.performHapticFeedback(3);     // Catch: Throwable -> L38
    L32:
        if (r5 != this.doneButton) goto L34;
        finish();
        goto L35
    L34:
        reset();
        goto L35
    L8:
        if (inside(this.doneButton, r0, r2) == false) goto L11;
        IosgramViewerChrome.GlassCapsule r6 = this.doneButton;
    L14:
        this.pressedButton = r6;
        if (r6 == null) goto L18;
        r6.setPressed(true);
        return true;
    L11:
        if (inside(this.resetButton, r0, r2) == false) goto L13;
        r6 = this.resetButton;
        goto L14
    L13:
        r6 = null;
        goto L14
    }

    private static IosgramViewerChrome.GlassCapsule pill(Context r5, String r6, boolean r7) {
        IosgramViewerChrome.GlassCapsule r0 = new IosgramViewerChrome.GlassCapsule(r5);
        r0.setGravity(17);
        r0.setPadding(AndroidUtilities.dp(22.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(22.0f), AndroidUtilities.dp(4.0f));
        if (r7 == false) goto L5;
        Typeface r8 = IosFonts.semibold();
    L6:
        TextView r9 = IosgramViewerChrome.text(r5, 17.0f, r8, IosgramViewerChrome.label());
        r9.setText(r6);
        r0.addView(r9);
        return r0;
    L5:
        r8 = IosFonts.regular();
        goto L6
    }

    private void setDefaultHint() {
        this.hint.setText(IosgramConfig.t("Перетаскивайте вкладки, чтобы изменить порядок.\nЧтобы убрать вкладку, нажмите «−», чтобы вернуть — нажмите на неё в «Ещё вкладки».", "Drag tabs to change their order.\nTap «−» to remove a tab, tap it in «More tabs» to bring it back."));
    }

    private void flashHint(String r3) {
        this.hint.setText(r3);
        this.hint.animate().cancel();
        this.hint.setTranslationX(0.0f);
        AndroidUtilities.shakeViewSpring(this.hint, 4.0f);
        performHapticFeedback(3, 2);     // Catch: Throwable -> L6
    L4:
        removeCallbacks(this.restoreHint);
        postDelayed(this.restoreHint, 2600);
    }

    private Cell addCell(String r3, boolean r4) {
        Cell r0 = new Cell(this, getContext(), r3);
        r0.inBar = r4;
        this.cells.put(r3, r0);
        addView(r0, new FrameLayout.LayoutParams(0, 0));
        return r0;
    }

    public void show() {
        ValueAnimator r1 = ValueAnimator.ofFloat(new float[]{0.0f, 1.0f});
        r1.setDuration(260);
        r1.setInterpolator(CubicBezierInterpolator.EASE_OUT);
        r1.addUpdateListener(new IosgramTabEditor$$ExternalSyntheticLambda5(this));
        r1.start();
        if (IosTabBarView.isReduceMotion() == true) goto L6;
        ValueAnimator r0 = ValueAnimator.ofFloat(new float[]{0.0f, 1.0f});
        this.jiggle = r0;
        r0.setDuration(1000);
        this.jiggle.setRepeatCount(-1);
        this.jiggle.addUpdateListener(new IosgramTabEditor$$ExternalSyntheticLambda6(this));
        this.jiggle.start();
        return;
    }

    private /* synthetic */ void lambda$show$2(ValueAnimator r1) {
        this.appear = ((Float) r1.getAnimatedValue()).floatValue();
        applyAppear();
    }

    private /* synthetic */ void lambda$show$3(ValueAnimator r1) {
        updateJiggle();
    }

    private void applyAppear() {
        int r0 = 0;
    L4:
        if (r0 >= getChildCount()) goto L15;
        View r1 = getChildAt(r0);
        if (r1 != this.search) goto L9;
        r1.setAlpha(this.appear * 0.55f);
    L14:
        r0 = r0 + 1;
        goto L4
    L9:
        if ((r1 instanceof Cell) == true) goto L11;
    L13:
        r1.setAlpha(this.appear);
        goto L14
    L11:
        if (((Cell) r1).inBar == false) goto L13;
        r1.setAlpha(1.0f);
        goto L14
    L15:
        invalidate();
    }

    private void updateJiggle() {
        double r0 = SystemClock.uptimeMillis() / 1000.0d;
        Iterator<Cell> r2 = this.cells.values().iterator();
    L4:
        if (r2.hasNext() == false) goto L9;
        Cell r3 = r2.next();
        if (r3 == this.dragCell) goto L7;
        r3.setRotation(((float) Math.sin((((3.141592653589793d * r0) * 2.0d) * 3.3d) + ((double) r3.phase))) * 1.7f);
        goto L4
    L7:
        r3.setRotation(0.0f);
        goto L4
    }

    private void finish() {
        if (this.finishing == false) goto L5;
        return;
    L5:
        this.finishing = true;
        ValueAnimator r1 = this.jiggle;
        if (r1 == null) goto L9;
        r1.cancel();
    L9:
        if (this.resetRequested == true) goto L11;
    L13:
        final ArrayList r2 = new ArrayList(this.barKeys);
    L14:
        ValueAnimator r0 = ValueAnimator.ofFloat(new float[]{this.appear, 0.0f});
        r0.setDuration(200);
        r0.addUpdateListener(new IosgramTabEditor$$ExternalSyntheticLambda1(this));
        r0.addListener(new AnonymousClass1(this, r2));
        r0.start();
        return;
    L11:
        if (this.barKeys.equals(this.host.stockOrder()) == false) goto L13;
        r2 = null;
        goto L14
    }

    private /* synthetic */ void lambda$finish$4(ValueAnimator r4) {
        this.appear = ((Float) r4.getAnimatedValue()).floatValue();
        int r5 = 0;
    L4:
        if (r5 >= getChildCount()) goto L15;
        View r0 = getChildAt(r5);
        if ((r0 instanceof Cell) == true) goto L8;
    L10:
        IosgramViewerChrome.GlassButton r1 = this.search;
        float r2 = this.appear;
        if (r0 != r1) goto L13;
        r2 = r2 * 0.55f;
    L13:
        r0.setAlpha(r2);
    L14:
        r5 = r5 + 1;
        goto L4
    L8:
        if (((Cell) r0).inBar == false) goto L10;
        r0.setRotation(0.0f);
        goto L14
    L15:
        invalidate();
    }

    public void close() {
        finish();
    }

    private void reset() {
        List<String> r0 = this.host.stockOrder();
        this.resetRequested = true;
        Iterator r2 = new ArrayList(this.barKeys).iterator();
    L4:
        if (r2.hasNext() == false) goto L8;
        String r3 = (String) r2.next();
        if (r0.contains(r3) == true) goto L4;
        moveToExtras(r3, false);
        goto L4
    L8:
        Iterator<String> r4 = r0.iterator();
    L10:
        if (r4.hasNext() == false) goto L16;
        String r5 = r4.next();
        if (this.barKeys.contains(r5) == true) goto L10;
        Cell r6 = this.cells.get(r5);
        this.extraKeys.remove(r5);
        this.barKeys.add(r5);
        if (r6 == null) goto L10;
        r6.inBar = true;
        goto L10
    L16:
        this.barKeys.clear();
        this.barKeys.addAll(r0);
        relayout(true);
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        ValueAnimator r0 = this.jiggle;
        if (r0 == null) goto L5;
        r0.cancel();
    L5:
        removeCallbacks(this.restoreHint);
    }

    @Override // android.widget.FrameLayout, android.view.ViewGroup, android.view.View
    protected void onLayout(boolean r1, int r2, int r3, int r4, int r5) {
        super.onLayout(r1, r2, r3, r4, r5);
        if (this.geometryReady == false) goto L5;
        if (r1 == true) goto L5;
    L7:
        if (this.geometryReady == false) goto L17;
        int r6 = getWidth();
        int r7 = getHeight();
        TextView r8 = this.hint;
        if (r6 <= r7) goto L15;
        IosFonts.textViewSetTextSize(r8, 1, 13.0f);
        this.hint.setMaxLines(2);
        int r9 = Math.max(AndroidUtilities.dp(116.0f), Math.max(this.resetButton.getWidth(), this.doneButton.getWidth()) + AndroidUtilities.dp(20.0f));
        this.hint.setPadding(r9 - AndroidUtilities.dp(32.0f), 0, r9 - AndroidUtilities.dp(32.0f), 0);
        float r10 = AndroidUtilities.statusBarHeight + AndroidUtilities.dp(12.0f);
        float r11 = (this.targetCy - AndroidUtilities.dp(40.0f)) - this.hint.getHeight();
        TextView r12 = this.hint;
        if (r11 < (AndroidUtilities.statusBarHeight + AndroidUtilities.dp(58.0f))) goto L13;
        r10 = r11;
    L13:
        r12.setTranslationY(r10 - this.hint.getTop());
        return;
    L15:
        IosFonts.textViewSetTextSize(r8, 1, 15.0f);
        this.hint.setMaxLines(4);
        this.hint.setPadding(0, 0, 0, 0);
        this.hint.setTranslationY(Math.max(AndroidUtilities.statusBarHeight + AndroidUtilities.dp(70.0f), (this.targetCy - AndroidUtilities.dp(46.0f)) - this.hint.getHeight()) - this.hint.getTop());
        return;
    L17:
        return;
    L5:
        computeGeometry();
        relayout(false);
        goto L7
    }

    private void computeGeometry() {
        int[] r1 = new int[2];
        int[] r0 = new int[2];
        getLocationOnScreen(r1);
        this.bar.getTabsView().getLocationOnScreen(r0);
        int r2 = this.bar.getShadowPadding();
        this.barH = this.bar.getBarHeight();
        boolean r3 = false;
        this.capLeft = (r0[0] - r1[0]) + r2;
        float r4 = (r0[1] - r1[1]) + r2;
        this.capTop = r4;
        if (r4 > 0.0f) goto L5;
    L6:
        this.capTop = ((getHeight() - AndroidUtilities.navigationBarHeight) - AndroidUtilities.dp(21.0f)) - this.barH;
    L8:
        if (this.capLeft > 0.0f) goto L10;
        this.capLeft = AndroidUtilities.dp(21.0f);
    L10:
        float r5 = AndroidUtilities.dp(4.0f);
        this.inset = r5;
        this.itemH = this.barH - (r5 * 2.0f);
        this.maxCapW = ((getWidth() - (this.capLeft * 2.0f)) - this.barH) - AndroidUtilities.dp(8.0f);
        this.itemW = Math.min(AndroidUtilities.dp(84.0f), (this.maxCapW - (this.inset * 2.0f)) / 5.0f);
        if (getWidth() <= getHeight()) goto L13;
        r3 = true;
    L13:
        float r6 = this.capTop;
        if (r3 == false) goto L16;
        float r7 = 14.0f;
    L17:
        this.extTop = (r6 - AndroidUtilities.dp(r7)) - extBoxH();
        this.targetCx = getWidth() / 2.0f;
        float r8 = this.extTop;
        if (r3 == false) goto L20;
        float r9 = 52.0f;
    L21:
        this.targetCy = r8 - AndroidUtilities.dp(r9);
        Iterator<Cell> r10 = this.cells.values().iterator();
    L23:
        if (r10.hasNext() == false) goto L30;
        Cell r11 = r10.next();
        FrameLayout.LayoutParams r12 = (FrameLayout.LayoutParams) r11.getLayoutParams();
        if (r12.width == ((int) this.itemW)) goto L27;
    L28:
        r12.width = (int) this.itemW;
        r12.height = (int) this.itemH;
        r11.setLayoutParams(r12);
    L29:
        r11.setPivotX(this.itemW / 2.0f);
        r11.setPivotY(this.itemH / 2.0f);
        goto L23
    L27:
        if (r12.height == ((int) this.itemH)) goto L29;
    L30:
        FrameLayout.LayoutParams r13 = (FrameLayout.LayoutParams) this.search.getLayoutParams();
        int r14 = ((int) this.barH) + AndroidUtilities.dp(8.0f);
        if (r13.width == r14) goto L33;
        r13.height = r14;
        r13.width = r14;
        this.search.setLayoutParams(r13);
    L33:
        this.search.setTranslationX(((getWidth() - this.capLeft) - this.barH) - AndroidUtilities.dp(4.0f));
        this.search.setTranslationY(this.capTop - AndroidUtilities.dp(4.0f));
        this.geometryReady = true;
        return;
    L20:
        r9 = 78.0f;
        goto L21
    L16:
        r7 = 26.0f;
        goto L17
    L5:
        if (r4 <= getHeight()) goto L8;
        goto L6
    }

    private int barSlots() {
        int r0 = this.barKeys.size();
        if (this.phantomIndex < 0) goto L5;
        int r1 = 1;
    L7:
        return r0 + r1;
    L5:
        r1 = 0;
        goto L7
    }

    private float barSlotX(int r3) {
        return (this.capLeft + this.inset) + (r3 * this.itemW);
    }

    private int extRows() {
        return Math.max(1, (this.extraKeys.size() + 3) / 4);
    }

    private float extBoxH() {
        return (this.inset * 2.0f) + (extRows() * this.itemH);
    }

    private float extSlotX(int r3) {
        return (this.capLeft + this.inset) + ((r3 % 4) * this.itemW);
    }

    private float extSlotY(int r3) {
        return (this.extTop + this.inset) + ((r3 / 4) * this.itemH);
    }

    private void relayout(boolean r9) {
        if (this.geometryReady == true) goto L6;
        return;
    L6:
        if (getWidth() <= getHeight()) goto L8;
        boolean r0 = true;
    L9:
        float r1 = this.capTop;
        if (r0 == false) goto L12;
        float r4 = 14.0f;
    L13:
        float r2 = (r1 - AndroidUtilities.dp(r4)) - extBoxH();
        this.extTop = r2;
        if (r0 == false) goto L16;
        float r3 = 42.0f;
    L17:
        this.targetCy = r2 - AndroidUtilities.dp(r3);
        int r5 = 0;
        int r6 = 0;
    L19:
        if (r5 >= this.barKeys.size()) goto L35;
        if (r6 != this.phantomIndex) goto L23;
        r6 = r6 + 1;
    L23:
        Cell r7 = this.cells.get(this.barKeys.get(r5));
        if (r7 == null) goto L34;
        if (r7 == this.dragCell) goto L34;
        r7.inBar = true;
        if (IosgramTabs.removable(r7.key) == true) goto L30;
    L32:
        int r8 = 0;
    L33:
        r7.setBadge(r8, r9);
        move(r7, barSlotX(r6), this.capTop + this.inset, r9);
        goto L34
    L30:
        if (this.barKeys.size() <= 2) goto L32;
        r8 = 1;
    L34:
        r6 = r6 + 1;
        r5 = r5 + 1;
        goto L19
    L35:
        int r10 = 0;
    L37:
        if (r10 >= this.extraKeys.size()) goto L44;
        Cell r11 = this.cells.get(this.extraKeys.get(r10));
        if (r11 == null) goto L43;
        if (r11 == this.dragCell) goto L43;
        r11.inBar = false;
        r11.setBadge(0, r9);
        move(r11, extSlotX(r10), extSlotY(r10), r9);
    L43:
        r10 = r10 + 1;
        goto L37
    L44:
        animateCapsules(r9);
        return;
    L16:
        r3 = 62.0f;
        goto L17
    L12:
        r4 = 26.0f;
        goto L13
    L8:
        r0 = false;
        goto L9
    }

    private void move(Cell r1, float r2, float r3, boolean r4) {
        r1.animate().cancel();
        if (r4 == false) goto L6;
        r1.animate().translationX(r2).translationY(r3).scaleX(1.0f).scaleY(1.0f).setDuration(320).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
        return;
    L6:
        r1.setTranslationX(r2);
        r1.setTranslationY(r3);
        r1.setScaleX(1.0f);
        r1.setScaleY(1.0f);
    }

    private void animateCapsules(boolean r8) {
        float r0 = (this.inset * 2.0f) + (barSlots() * this.itemW);
        if (this.extraKeys.isEmpty() == false) goto L5;
        float r2 = 0.0f;
    L6:
        ValueAnimator r1 = this.capAnimator;
        if (r1 == null) goto L9;
        r1.cancel();
    L9:
        ValueAnimator r3 = this.extAnimator;
        if (r3 == null) goto L12;
        r3.cancel();
    L12:
        if (r8 == false) goto L17;
        float r9 = this.capW;
        if (r9 == 0.0f) goto L17;
        ValueAnimator r4 = ValueAnimator.ofFloat(new float[]{r9, r0});
        this.capAnimator = r4;
        r4.setDuration(320);
        this.capAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        this.capAnimator.addUpdateListener(new IosgramTabEditor$$ExternalSyntheticLambda0(this));
        this.capAnimator.start();
        ValueAnimator r10 = ValueAnimator.ofFloat(new float[]{this.extW, r2});
        this.extAnimator = r10;
        r10.setDuration(320);
        this.extAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        this.extAnimator.addUpdateListener(new IosgramTabEditor$$ExternalSyntheticLambda2(this));
        this.extAnimator.start();
        return;
    L17:
        this.capW = r0;
        this.extW = r2;
        invalidate();
        return;
    L5:
        r2 = (this.inset * 2.0f) + (Math.min(4, this.extraKeys.size()) * this.itemW);
        goto L6
    }

    private /* synthetic */ void lambda$animateCapsules$5(ValueAnimator r1) {
        this.capW = ((Float) r1.getAnimatedValue()).floatValue();
        invalidate();
    }

    private /* synthetic */ void lambda$animateCapsules$6(ValueAnimator r1) {
        this.extW = ((Float) r1.getAnimatedValue()).floatValue();
        invalidate();
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void dispatchDraw(Canvas r13) {
        Bitmap r0 = this.backdrop;
        if (r0 != null) goto L5;
    L11:
        r13.drawColor(((int) (this.appear * 192.0f)) << 24);
    L13:
        if (this.geometryReady == false) goto L48;
        RectF r1 = this.rect;
        float r3 = this.capLeft;
        float r4 = this.capTop;
        r1.set(r3, r4, this.capW + r3, this.barH + r4);
        IosgramViewerChrome.drawGlass(r13, this.rect, this.barH / 2.0f, this.fill, this.rim);
        float r5 = 1.0f;
        if (this.extW > ((this.inset * 2.0f) + 1.0f)) goto L17;
    L19:
        Canvas r6 = r13;
    L21:
        if (this.deleteAlpha <= 0.0f) goto L47;
        Cell r14 = this.dragCell;
        if (r14 != null) goto L25;
    L27:
        boolean r15 = false;
    L28:
        float r2 = AndroidUtilities.dp(30.0f) * ((this.deleteHover * 0.18f) + 1.0f);
        this.paint.setStyle(Paint.Style.FILL);
        Paint r7 = this.paint;
        int r8 = IosgramViewerChrome.glassFill();
        if (r15 == false) goto L31;
        float r9 = this.deleteHover;
    L32:
        r7.setColor(ColorUtils.blendARGB(r8, -50384, r9));
        Paint r10 = this.paint;
        float r11 = r10.getAlpha() * this.deleteAlpha;
        if (r15 == true) goto L35;
        r5 = 0.6f;
    L35:
        r10.setAlpha((int) (r11 * r5));
        if (Build.VERSION.SDK_INT < 28) goto L38;
        this.paint.setShadowLayer(AndroidUtilities.dp(10.0f), 0.0f, AndroidUtilities.dp(2.0f), 1073741824);
    L38:
        r6.drawCircle(this.targetCx, this.targetCy, r2, this.paint);
        this.paint.clearShadowLayer();
        float r12 = this.targetCx;
        float r16 = this.targetCy;
        if (r15 == true) goto L41;
        int r17 = IosgramViewerChrome.secondary();
    L45:
        int r18 = r17;
    L46:
        Canvas r19 = r6;
        IosgramTabEditor r20 = this;
        r20.drawBin(r19, r12, r16, r18, this.deleteAlpha);
    L49:
        super.dispatchDraw(r19);
        return;
    L41:
        if (this.deleteHover <= 0.5f) goto L43;
        r17 = -1;
        goto L45
    L43:
        r18 = -50384;
        goto L46
    L31:
        r9 = 0.0f;
        goto L32
    L25:
        if (canRemove(r14.key) != null) goto L27;
        r15 = true;
        goto L28
    L47:
        r19 = r6;
        r20 = this;
        goto L49
    L17:
        if (this.appear <= 0.0f) goto L19;
        r6 = r13;
        int r110 = r6.saveLayerAlpha(0.0f, 0.0f, getWidth(), getHeight(), (int) (this.appear * 255.0f));
        RectF r21 = this.rect;
        float r22 = this.capLeft;
        float r23 = this.extTop;
        r21.set(r22, r23, this.extW + r22, extBoxH() + r23);
        IosgramViewerChrome.drawGlass(r6, this.rect, this.barH / 2.0f, this.fill, this.rim);
        r6.drawText(IosgramConfig.t("Ещё вкладки", "More tabs"), this.capLeft + AndroidUtilities.dp(10.0f), this.extTop - AndroidUtilities.dp(9.0f), this.captionPaint);
        r6.restoreToCount(r110);
        goto L21
    L48:
        r20 = this;
        r19 = r13;
        goto L49
    L5:
        if (r0.isRecycled() == true) goto L11;
        this.backdropPaint.setAlpha((int) (this.appear * 255.0f));
        this.backdropRect.set(0.0f, 0.0f, getWidth(), getHeight());
        r13.drawBitmap(this.backdrop, null, this.backdropRect, this.backdropPaint);
        if (IosColors.isDark() == false) goto L9;
        int r24 = 128;
    L10:
        r13.drawColor(((int) (r24 * this.appear)) << 24);
        goto L13
    L9:
        r24 = 153;
        goto L10
    }

    private void drawBin(Canvas r15, float r16, float r17, int r18, float r19) {
        this.paint.setStyle(Paint.Style.STROKE);
        this.paint.setStrokeWidth(AndroidUtilities.dp(2.0f));
        this.paint.setStrokeJoin(Paint.Join.ROUND);
        this.paint.setStrokeCap(Paint.Cap.ROUND);
        this.paint.setColor(r18);
        this.paint.setAlpha((int) (Color_alpha(r18) * r19));
        r15.drawLine(r16 - AndroidUtilities.dp(10.0f), r17 - AndroidUtilities.dp(7.0f), r16 + AndroidUtilities.dp(10.0f), r17 - AndroidUtilities.dp(7.0f), this.paint);
        r15.drawLine(r16 - AndroidUtilities.dp(3.5f), r17 - AndroidUtilities.dp(10.0f), r16 + AndroidUtilities.dp(3.5f), r17 - AndroidUtilities.dp(10.0f), this.paint);
        this.path.reset();
        this.path.moveTo(r16 - AndroidUtilities.dp(7.5f), r17 - AndroidUtilities.dp(7.0f));
        this.path.lineTo(r16 - AndroidUtilities.dp(6.5f), r17 + AndroidUtilities.dp(10.0f));
        this.path.lineTo(r16 + AndroidUtilities.dp(6.5f), r17 + AndroidUtilities.dp(10.0f));
        this.path.lineTo(r16 + AndroidUtilities.dp(7.5f), r17 - AndroidUtilities.dp(7.0f));
        r15.drawPath(this.path, this.paint);
        r15.drawLine(r16 - AndroidUtilities.dp(2.5f), r17 - AndroidUtilities.dp(3.0f), r16 - AndroidUtilities.dp(2.5f), r17 + AndroidUtilities.dp(6.5f), this.paint);
        r15.drawLine(r16 + AndroidUtilities.dp(2.5f), r17 - AndroidUtilities.dp(3.0f), r16 + AndroidUtilities.dp(2.5f), r17 + AndroidUtilities.dp(6.5f), this.paint);
    }

    private Cell hitCell(float r6, float r7) {
        int r0 = getChildCount() - 1;
    L3:
        if (r0 < 0) goto L17;
        View r1 = getChildAt(r0);
        if ((r1 instanceof Cell) == false) goto L16;
        float r2 = r1.getTranslationX();
        float r3 = r1.getTranslationY();
        if (r6 < r2) goto L16;
        if (r6 > (r2 + r1.getWidth())) goto L16;
        if (r7 < (r3 - AndroidUtilities.dp(8.0f))) goto L16;
        if (r7 > (r3 + r1.getHeight())) goto L16;
        return (Cell) r1;
    L16:
        r0 = r0 - 1;
        goto L3
    L17:
        return null;
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent r9) {
        if (this.finishing == false) goto L5;
    L62:
        return true;
    L5:
        if (this.geometryReady == false) goto L62;
        float r0 = r9.getX();
        float r2 = r9.getY();
        int r10 = r9.getActionMasked();
        boolean r3 = false;
        if (r10 != 0) goto L9;
        this.downX = r0;
        this.downY = r2;
        Cell r11 = hitCell(r0, r2);
        this.touchCell = r11;
        if (r11 != null) goto L53;
    L59:
        this.touchOnBadge = r3;
        Cell r8 = this.touchCell;
        if (r8 == null) goto L62;
        r8.animate().scaleX(0.92f).scaleY(0.92f).setDuration(120).start();
        goto L62
    L53:
        if (r11.badge == 0) goto L59;
        if ((r0 - this.touchCell.getTranslationX()) >= AndroidUtilities.dp(30.0f)) goto L59;
        if ((r2 - this.touchCell.getTranslationY()) >= AndroidUtilities.dp(26.0f)) goto L59;
        r3 = true;
        goto L59
    L9:
        if (r10 == 1) goto L35;
        if (r10 == 2) goto L24;
        if (r10 == 3) goto L16;
        return true;
    L16:
        if (this.dragCell == null) goto L18;
        endDrag(true);
    L18:
        Cell r12 = this.touchCell;
        if (r12 == null) goto L21;
        r12.animate().scaleX(1.0f).scaleY(1.0f).setDuration(160).start();
    L21:
        this.touchCell = null;
        return true;
    L24:
        if (this.dragCell != null) goto L31;
        if (this.touchCell == null) goto L31;
        if (Math.hypot(r0 - this.downX, r2 - this.downY) <= this.touchSlop) goto L31;
        startDrag(this.touchCell, r0, r2);
    L31:
        if (this.dragCell == null) goto L33;
        updateDrag(r0, r2);
    L33:
        return true;
    L35:
        if (this.dragCell == null) goto L37;
        endDrag(false);
    L48:
        this.touchCell = null;
        return true;
    L37:
        Cell r13 = this.touchCell;
        if (r13 == null) goto L48;
        r13.animate().scaleX(1.0f).scaleY(1.0f).setDuration(160).start();
        if (this.touchCell.inBar == false) goto L47;
        boolean r14 = this.touchOnBadge;
        Cell r1 = this.touchCell;
        if (r14 == false) goto L45;
        tryRemove(r1.key);
        goto L48
    L45:
        if ("miniapp".equals(r1.key) == false) goto L48;
        openMiniAppSheet();
        goto L48
    L47:
        tryAdd(this.touchCell.key, this.barKeys.size());
        goto L48
    }

    private void startDrag(Cell r3, float r4, float r5) {
        this.dragCell = r3;
        boolean r0 = r3.inBar;
        this.dragFromExtras = !r0;
        if (r0 == false) goto L5;
    L7:
        this.grabDx = r4 - r3.getTranslationX();
        this.grabDy = r5 - r3.getTranslationY();
        r3.animate().cancel();
        r3.bringToFront();
        r3.setRotation(0.0f);
        r3.animate().scaleX(1.18f).scaleY(1.18f).setDuration(160).start();
        r3.setBadge(0, true);
        performHapticFeedback(0, 2);     // Catch: Throwable -> L10
        return;
    L13:
        return;
    L5:
        if (this.barKeys.size() < 5) goto L7;
        flashHint(IosgramConfig.t("На панели не больше 5 вкладок. Сначала уберите одну.", "The bar holds up to 5 tabs. Remove one first."));
        goto L7
    }

    private int slotAt(float r2, int r3) {
        float r4 = (r2 - this.capLeft) - this.inset;
        float r1 = this.itemW;
        return Math.max(0, Math.min(r3 - 1, Math.round((r4 - (r1 / 2.0f)) / r1)));
    }

    private boolean overBar(float r3) {
        if (r3 > (this.capTop - AndroidUtilities.dp(36.0f))) goto L5;
        return false;
    L5:
        if (r3 >= ((this.capTop + this.barH) + AndroidUtilities.dp(40.0f))) goto L10;
        return true;
    L10:
        return false;
    }

    private boolean overExtras(float r3, float r4) {
        if (r4 > (this.extTop - AndroidUtilities.dp(12.0f))) goto L5;
        return false;
    L5:
        if (r4 < ((this.extTop + this.barH) + AndroidUtilities.dp(6.0f))) goto L7;
        return false;
    L7:
        if (r3 >= (this.capLeft + Math.max(this.extW, AndroidUtilities.dp(160.0f)))) goto L13;
        return true;
    L13:
        return false;
    }

    private void updateDrag(float r3, float r4) {
        this.dragCell.setTranslationX(r3 - this.grabDx);
        this.dragCell.setTranslationY(r4 - this.grabDy);
        float r5 = (r3 - this.grabDx) + (this.itemW / 2.0f);
        if (this.dragFromExtras == false) goto L15;
        if (overBar(r4) == true) goto L7;
    L9:
        int r6 = -1;
    L11:
        if (r6 == this.phantomIndex) goto L29;
        this.phantomIndex = r6;
        relayout(true);
        return;
    L29:
        return;
    L7:
        if (this.barKeys.size() >= 5) goto L9;
        r6 = slotAt(r5, this.barKeys.size() + 1);
        goto L11
    L15:
        if (overBar(r4) == false) goto L23;
        int r7 = this.barKeys.indexOf(this.dragCell.key);
        int r8 = slotAt(r5, this.barKeys.size());
        if (r7 < 0) goto L23;
        if (r8 == r7) goto L23;
        this.barKeys.remove(r7);
        this.barKeys.add(r8, this.dragCell.key);
        performHapticFeedback(4, 2);     // Catch: Throwable -> L26
    L21:
        relayout(true);
    L23:
        if (this.hoverDelete == false) goto L30;
        this.hoverDelete = false;
        animateHover(0.0f);
        return;
    }

    private void endDrag(boolean r5) {
        Cell r0 = this.dragCell;
        this.dragCell = null;
        animateDelete(0.0f);
        animateHover(0.0f);
        boolean r1 = this.hoverDelete;
        this.hoverDelete = false;
        if (this.dragFromExtras == false) goto L11;
        int r2 = this.phantomIndex;
        this.phantomIndex = -1;
        if (r5 == true) goto L9;
        if (r2 < 0) goto L9;
        tryAdd(r0.key, r2);
        return;
    L9:
        relayout(true);
        return;
    L11:
        if (r5 == true) goto L16;
        if (r1 == false) goto L16;
        if (tryRemove(r0.key) == false) goto L16;
        return;
    L16:
        relayout(true);
    }

    private String canRemove(String r1) {
        if (IosgramTabs.removable(r1) == true) goto L7;
        return IosgramConfig.t("Вкладку «Чаты» убрать нельзя.", "The Chats tab can’t be removed.");
    L7:
        if (this.barKeys.size() <= 2) goto L9;
        return null;
    L9:
        return IosgramConfig.t("На панели должно остаться не меньше 2 вкладок.", "The bar needs at least 2 tabs.");
    }

    private boolean tryRemove(String r3) {
        String r0 = canRemove(r3);
        if (r0 == null) goto L6;
        flashHint(r0);
        relayout(true);
        return false;
    L6:
        moveToExtras(r3, true);
        relayout(true);
        return true;
    }

    private void moveToExtras(String r6, boolean r7) {
        this.barKeys.remove(r6);
        if (this.extraKeys.contains(r6) == true) goto L11;
        int r0 = IosgramTabs.ALL.indexOf(r6);
        int r2 = 0;
    L6:
        if (r2 >= this.extraKeys.size()) goto L10;
        if (IosgramTabs.ALL.indexOf(this.extraKeys.get(r2)) >= r0) goto L10;
        r2 = r2 + 1;
    L10:
        this.extraKeys.add(r2, r6);
    L11:
        Cell r8 = this.cells.get(r6);
        if (r8 == null) goto L14;
        r8.inBar = false;
    L14:
        if (r7 == true) goto L19;
        return;
    L19:
        performHapticFeedback(1, 2);     // Catch: Throwable -> L18
        return;
    }

    private void tryAdd(String r4, int r5) {
        if (this.barKeys.size() < 5) goto L6;
        flashHint(IosgramConfig.t("На панели не больше 5 вкладок. Сначала уберите одну.", "The bar holds up to 5 tabs. Remove one first."));
        relayout(true);
        return;
    L6:
        this.extraKeys.remove(r4);
        ArrayList<String> r0 = this.barKeys;
        r0.add(Math.max(0, Math.min(r0.size(), r5)), r4);
        Cell r6 = this.cells.get(r4);
        if (r6 == null) goto L9;
        r6.inBar = true;
    L9:
        relayout(true);
        if ("miniapp".equals(r4) == true) goto L12;
        return;
    L12:
        if (TextUtils.isEmpty(IosgramTabs.miniAppUrl()) == false) goto L16;
        openMiniAppSheet();
        return;
    }

    private void openMiniAppSheet() {
        new IosgramMiniAppTabSheet(getContext(), new IosgramTabEditor$$ExternalSyntheticLambda7(this)).show();
    }

    private /* synthetic */ void lambda$openMiniAppSheet$7() {
        Cell r0 = this.cells.get("miniapp");
        if (r0 == null) goto L5;
        r0.removeView(r0.item);
        r0.item = this.host.createItem("miniapp");
        r0.addView(r0.item, 0, LayoutHelper.createFrame(-1, -1.0f));
    L5:
        MainTabsActivity r3 = MainTabsActivity.iosgramCurrent();
        if (r3 == null) goto L9;
        r3.iosgramRefreshMiniAppTabItem();
        return;
    }

    private void animateDelete(float r4) {
        ValueAnimator r0 = this.deleteAnimator;
        if (r0 == null) goto L5;
        r0.cancel();
    L5:
        ValueAnimator r5 = ValueAnimator.ofFloat(new float[]{this.deleteAlpha, r4});
        this.deleteAnimator = r5;
        r5.setDuration(200);
        this.deleteAnimator.addUpdateListener(new IosgramTabEditor$$ExternalSyntheticLambda3(this));
        this.deleteAnimator.start();
    }

    private /* synthetic */ void lambda$animateDelete$8(ValueAnimator r1) {
        this.deleteAlpha = ((Float) r1.getAnimatedValue()).floatValue();
        invalidate();
    }

    private void animateHover(float r4) {
        ValueAnimator r0 = this.hoverAnimator;
        if (r0 == null) goto L5;
        r0.cancel();
    L5:
        ValueAnimator r5 = ValueAnimator.ofFloat(new float[]{this.deleteHover, r4});
        this.hoverAnimator = r5;
        r5.setDuration(180);
        this.hoverAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_BACK);
        this.hoverAnimator.addUpdateListener(new IosgramTabEditor$$ExternalSyntheticLambda4(this));
        this.hoverAnimator.start();
    }

    private /* synthetic */ void lambda$animateHover$9(ValueAnimator r1) {
        this.deleteHover = ((Float) r1.getAnimatedValue()).floatValue();
        invalidate();
    }
}
