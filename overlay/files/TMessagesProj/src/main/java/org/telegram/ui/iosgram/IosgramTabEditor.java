package org.telegram.ui.iosgram;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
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
import org.telegram.ui.Components.blur3.drawable.GlassRim;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.ios.IosColorTokens;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosListIcons;
import org.telegram.ui.ios.tabbar.IosTabBarView;
import org.telegram.ui.ios.tabbar.IosTabItemView;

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

    public interface Host {
        IosTabItemView createItem(String str);

        void onEditorFinished(List<String> list);

        List<String> stockOrder();
    }

    private static int Color_alpha(int i) {
        return i >>> 24;
    }

    public IosgramTabEditor(Context context, Host host, IosTabBarView iosTabBarView, List<String> list) {
        super(context);
        ArrayList<String> arrayList = new ArrayList<>();
        this.barKeys = arrayList;
        this.extraKeys = new ArrayList<>();
        this.cells = new HashMap<>();
        Paint paint = new Paint(1);
        IosFonts.onNewPaint(paint);
        this.fill = paint;
        Paint paint2 = new Paint(1);
        IosFonts.onNewPaint(paint2);
        this.rim = paint2;
        Paint paint3 = new Paint(1);
        IosFonts.onNewPaint(paint3);
        this.paint = paint3;
        TextPaint textPaint = new TextPaint(1);
        IosFonts.onNewPaint(textPaint);
        this.captionPaint = textPaint;
        this.rect = new RectF();
        this.path = new Path();
        Paint paint4 = new Paint(2);
        IosFonts.onNewPaint(paint4);
        this.backdropPaint = paint4;
        this.backdropRect = new RectF();
        this.phantomIndex = -1;
        this.restoreHint = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramTabEditor$$ExternalSyntheticLambda8
            @Override // java.lang.Runnable
            public final void run() {
                IosgramTabEditor.this.setDefaultHint();
            }
        };
        this.host = host;
        this.bar = iosTabBarView;
        setWillNotDraw(false);
        setClipChildren(false);
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        arrayList.addAll(list);
        for (String str : IosgramTabs.ALL) {
            if (!this.barKeys.contains(str)) {
                this.extraKeys.add(str);
            }
        }
        IosFonts.paintSetTypeface(this.captionPaint, IosFonts.semibold());
        IosFonts.paintSetTextSize(this.captionPaint, AndroidUtilities.dp(13.0f));
        this.captionPaint.setColor(-855638017);
        TextView textView = new TextView(context);
        this.hint = textView;
        textView.setTextColor(-1);
        IosFonts.textViewSetTextSize(textView, 1, 15.0f);
        IosFonts.textViewSetTypeface(textView, IosFonts.regular());
        textView.setGravity(17);
        textView.setLineSpacing(AndroidUtilities.dp(2.0f), 1.0f);
        setDefaultHint();
        addView(textView, LayoutHelper.createFrame(-1, -2.0f, 48, 32.0f, GlassRim.LIGHT_TOP, 32.0f, GlassRim.LIGHT_TOP));
        IosgramViewerChrome.GlassButton glassButton = new IosgramViewerChrome.GlassButton(context, 9);
        this.search = glassButton;
        glassButton.setAlpha(0.55f);
        glassButton.setClickable(false);
        glassButton.setBackground(null);
        addView(glassButton, new FrameLayout.LayoutParams(0, 0));
        IosgramViewerChrome.GlassCapsule glassCapsulePill = pill(context, IosgramConfig.t("Сбросить", "Reset"), false);
        this.resetButton = glassCapsulePill;
        if (glassCapsulePill.getChildAt(0) instanceof TextView) {
            ((TextView) glassCapsulePill.getChildAt(0)).setTextColor(IosColors.isDark() ? -47814 : -50384);
        }
        glassCapsulePill.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramTabEditor$$ExternalSyntheticLambda9
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramTabEditor.this.lambda_new_0(view);
            }
        });
        addView(glassCapsulePill, LayoutHelper.createFrame(-2, 52.0f, 51, 10.0f, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP));
        IosgramViewerChrome.GlassCapsule glassCapsulePill2 = pill(context, IosgramConfig.t("Готово", "Done"), true);
        this.doneButton = glassCapsulePill2;
        glassCapsulePill2.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramTabEditor$$ExternalSyntheticLambda10
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramTabEditor.this.lambda_new_1(view);
            }
        });
        addView(glassCapsulePill2, LayoutHelper.createFrame(-2, 52.0f, 53, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, 10.0f, GlassRim.LIGHT_TOP));
        int iDp = AndroidUtilities.statusBarHeight + AndroidUtilities.dp(6.0f);
        ((FrameLayout.LayoutParams) glassCapsulePill.getLayoutParams()).topMargin = iDp;
        ((FrameLayout.LayoutParams) glassCapsulePill2.getLayoutParams()).topMargin = iDp;
        textView.setAlpha(GlassRim.LIGHT_TOP);
        Iterator<String> it = this.barKeys.iterator();
        while (it.hasNext()) {
            addCell(it.next(), true);
        }
        Iterator<String> it2 = this.extraKeys.iterator();
        while (it2.hasNext()) {
            addCell(it2.next(), false);
        }
    }

        public void lambda_new_0(View view) {
        reset();
    }

        public void lambda_new_1(View view) {
        finish();
    }

    public void setBackdrop(Bitmap bitmap) {
        this.backdrop = bitmap;
        invalidate();
    }

    private boolean inside(View view, float f, float f2) {
        return view.getVisibility() == 0 && f >= (((float) view.getLeft()) + view.getTranslationX()) - ((float) AndroidUtilities.dp(6.0f)) && f <= (((float) view.getRight()) + view.getTranslationX()) + ((float) AndroidUtilities.dp(6.0f)) && f2 >= (((float) view.getTop()) + view.getTranslationY()) - ((float) AndroidUtilities.dp(6.0f)) && f2 <= (((float) view.getBottom()) + view.getTranslationY()) + ((float) AndroidUtilities.dp(6.0f));
    }

    @Override // android.view.ViewGroup, android.view.View
    public boolean dispatchTouchEvent(MotionEvent motionEvent) {
        IosgramViewerChrome.GlassCapsule glassCapsule;
        if (this.finishing) {
            return true;
        }
        float x = motionEvent.getX();
        float y = motionEvent.getY();
        int actionMasked = motionEvent.getActionMasked();
        if (actionMasked == 0) {
            if (inside(this.doneButton, x, y)) {
                glassCapsule = this.doneButton;
            } else {
                glassCapsule = inside(this.resetButton, x, y) ? this.resetButton : null;
            }
            this.pressedButton = glassCapsule;
            if (glassCapsule != null) {
                glassCapsule.setPressed(true);
                return true;
            }
        }
        View view = this.pressedButton;
        if (view == null) {
            onTouchEvent(motionEvent);
            return true;
        }
        if (actionMasked == 2) {
            view.setPressed(inside(view, x, y));
        } else if (actionMasked == 1 || actionMasked == 3) {
            this.pressedButton = null;
            view.setPressed(false);
            if (actionMasked == 1 && inside(view, x, y)) {
                try {
                    view.performHapticFeedback(3);
                } catch (Throwable unused) {
                }
                if (view == this.doneButton) {
                    finish();
                } else {
                    reset();
                }
            }
        }
        return true;
    }

    private static IosgramViewerChrome.GlassCapsule pill(Context context, String str, boolean z) {
        IosgramViewerChrome.GlassCapsule glassCapsule = new IosgramViewerChrome.GlassCapsule(context);
        glassCapsule.setGravity(17);
        glassCapsule.setPadding(AndroidUtilities.dp(22.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(22.0f), AndroidUtilities.dp(4.0f));
        TextView textViewText = IosgramViewerChrome.text(context, 17.0f, z ? IosFonts.semibold() : IosFonts.regular(), IosgramViewerChrome.label());
        textViewText.setText(str);
        glassCapsule.addView(textViewText);
        return glassCapsule;
    }

        public void setDefaultHint() {
        this.hint.setText(IosgramConfig.t("Перетаскивайте вкладки, чтобы изменить порядок.\nЧтобы убрать вкладку, нажмите «−», чтобы вернуть — нажмите на неё в «Ещё вкладки».", "Drag tabs to change their order.\nTap «−» to remove a tab, tap it in «More tabs» to bring it back."));
    }

    private void flashHint(String str) {
        this.hint.setText(str);
        this.hint.animate().cancel();
        this.hint.setTranslationX(GlassRim.LIGHT_TOP);
        AndroidUtilities.shakeViewSpring(this.hint, 4.0f);
        try {
            performHapticFeedback(3, 2);
        } catch (Throwable unused) {
        }
        removeCallbacks(this.restoreHint);
        postDelayed(this.restoreHint, 2600L);
    }

    private Cell addCell(String str, boolean z) {
        Cell cell = new Cell(getContext(), str);
        cell.inBar = z;
        this.cells.put(str, cell);
        addView(cell, new FrameLayout.LayoutParams(0, 0));
        return cell;
    }

    public void show() {
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(GlassRim.LIGHT_TOP, 1.0f);
        valueAnimatorOfFloat.setDuration(260L);
        valueAnimatorOfFloat.setInterpolator(CubicBezierInterpolator.EASE_OUT);
        valueAnimatorOfFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: org.telegram.ui.iosgram.IosgramTabEditor$$ExternalSyntheticLambda5
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator) {
                IosgramTabEditor.this.lambda_show_2(valueAnimator);
            }
        });
        valueAnimatorOfFloat.start();
        if (IosTabBarView.isReduceMotion()) {
            return;
        }
        ValueAnimator valueAnimatorOfFloat2 = ValueAnimator.ofFloat(GlassRim.LIGHT_TOP, 1.0f);
        this.jiggle = valueAnimatorOfFloat2;
        valueAnimatorOfFloat2.setDuration(1000L);
        this.jiggle.setRepeatCount(-1);
        this.jiggle.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: org.telegram.ui.iosgram.IosgramTabEditor$$ExternalSyntheticLambda6
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator) {
                IosgramTabEditor.this.lambda_show_3(valueAnimator);
            }
        });
        this.jiggle.start();
    }

        public void lambda_show_2(ValueAnimator valueAnimator) {
        this.appear = ((Float) valueAnimator.getAnimatedValue()).floatValue();
        applyAppear();
    }

        public void lambda_show_3(ValueAnimator valueAnimator) {
        updateJiggle();
    }

    private void applyAppear() {
        for (int i = 0; i < getChildCount(); i++) {
            View childAt = getChildAt(i);
            if (childAt == this.search) {
                childAt.setAlpha(this.appear * 0.55f);
            } else if ((childAt instanceof Cell) && ((Cell) childAt).inBar) {
                childAt.setAlpha(1.0f);
            } else {
                childAt.setAlpha(this.appear);
            }
        }
        invalidate();
    }

    private void updateJiggle() {
        double dUptimeMillis = SystemClock.uptimeMillis() / 1000.0d;
        for (Cell cell : this.cells.values()) {
            if (cell == this.dragCell) {
                cell.setRotation(GlassRim.LIGHT_TOP);
            } else {
                cell.setRotation(((float) Math.sin((3.141592653589793d * dUptimeMillis * 2.0d * 3.3d) + ((double) cell.phase))) * 1.7f);
            }
        }
    }

    private void finish() {
        if (this.finishing) {
            return;
        }
        this.finishing = true;
        ValueAnimator valueAnimator = this.jiggle;
        if (valueAnimator != null) {
            valueAnimator.cancel();
        }
        final ArrayList arrayList = (this.resetRequested && this.barKeys.equals(this.host.stockOrder())) ? null : new ArrayList(this.barKeys);
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(this.appear, GlassRim.LIGHT_TOP);
        valueAnimatorOfFloat.setDuration(200L);
        valueAnimatorOfFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: org.telegram.ui.iosgram.IosgramTabEditor$$ExternalSyntheticLambda1
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator2) {
                IosgramTabEditor.this.lambda_finish_4(valueAnimator2);
            }
        });
        valueAnimatorOfFloat.addListener(new AnimatorListenerAdapter() { // from class: org.telegram.ui.iosgram.IosgramTabEditor.1
            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                IosgramTabEditor.this.host.onEditorFinished(arrayList);
            }
        });
        valueAnimatorOfFloat.start();
    }

        public void lambda_finish_4(ValueAnimator valueAnimator) {
        this.appear = ((Float) valueAnimator.getAnimatedValue()).floatValue();
        for (int i = 0; i < getChildCount(); i++) {
            View childAt = getChildAt(i);
            if ((childAt instanceof Cell) && ((Cell) childAt).inBar) {
                childAt.setRotation(GlassRim.LIGHT_TOP);
            } else {
                IosgramViewerChrome.GlassButton glassButton = this.search;
                float f = this.appear;
                if (childAt == glassButton) {
                    f *= 0.55f;
                }
                childAt.setAlpha(f);
            }
        }
        invalidate();
    }

    public void close() {
        finish();
    }

    private void reset() {
        List<String> listStockOrder = this.host.stockOrder();
        this.resetRequested = true;
        for (Object strObj : new ArrayList(this.barKeys)) { String str = (String) strObj;
            if (!listStockOrder.contains(str)) {
                moveToExtras(str, false);
            }
        }
        for (String str2 : listStockOrder) {
            if (!this.barKeys.contains(str2)) {
                Cell cell = this.cells.get(str2);
                this.extraKeys.remove(str2);
                this.barKeys.add(str2);
                if (cell != null) {
                    cell.inBar = true;
                }
            }
        }
        this.barKeys.clear();
        this.barKeys.addAll(listStockOrder);
        relayout(true);
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        ValueAnimator valueAnimator = this.jiggle;
        if (valueAnimator != null) {
            valueAnimator.cancel();
        }
        removeCallbacks(this.restoreHint);
    }

    @Override // android.widget.FrameLayout, android.view.ViewGroup, android.view.View
    protected void onLayout(boolean z, int i, int i2, int i3, int i4) {
        super.onLayout(z, i, i2, i3, i4);
        if (!this.geometryReady || z) {
            computeGeometry();
            relayout(false);
        }
        if (this.geometryReady) {
            int width = getWidth();
            int height = getHeight();
            TextView textView = this.hint;
            if (width > height) {
                IosFonts.textViewSetTextSize(textView, 1, 13.0f);
                this.hint.setMaxLines(2);
                int iMax = Math.max(AndroidUtilities.dp(116.0f), Math.max(this.resetButton.getWidth(), this.doneButton.getWidth()) + AndroidUtilities.dp(20.0f));
                this.hint.setPadding(iMax - AndroidUtilities.dp(32.0f), 0, iMax - AndroidUtilities.dp(32.0f), 0);
                float fDp = AndroidUtilities.statusBarHeight + AndroidUtilities.dp(12.0f);
                float fDp2 = (this.targetCy - AndroidUtilities.dp(40.0f)) - this.hint.getHeight();
                TextView textView2 = this.hint;
                if (fDp2 >= AndroidUtilities.statusBarHeight + AndroidUtilities.dp(58.0f)) {
                    fDp = fDp2;
                }
                textView2.setTranslationY(fDp - this.hint.getTop());
                return;
            }
            IosFonts.textViewSetTextSize(textView, 1, 15.0f);
            this.hint.setMaxLines(4);
            this.hint.setPadding(0, 0, 0, 0);
            this.hint.setTranslationY(Math.max(AndroidUtilities.statusBarHeight + AndroidUtilities.dp(70.0f), (this.targetCy - AndroidUtilities.dp(46.0f)) - this.hint.getHeight()) - this.hint.getTop());
        }
    }

    private void computeGeometry() {
        int[] iArr = new int[2];
        int[] iArr2 = new int[2];
        getLocationOnScreen(iArr);
        this.bar.getTabsView().getLocationOnScreen(iArr2);
        int shadowPadding = this.bar.getShadowPadding();
        this.barH = this.bar.getBarHeight();
        this.capLeft = (iArr2[0] - iArr[0]) + shadowPadding;
        float f = (iArr2[1] - iArr[1]) + shadowPadding;
        this.capTop = f;
        if (f <= GlassRim.LIGHT_TOP || f > getHeight()) {
            this.capTop = ((getHeight() - AndroidUtilities.navigationBarHeight) - AndroidUtilities.dp(21.0f)) - this.barH;
        }
        if (this.capLeft <= GlassRim.LIGHT_TOP) {
            this.capLeft = AndroidUtilities.dp(21.0f);
        }
        float fDp = AndroidUtilities.dp(4.0f);
        this.inset = fDp;
        this.itemH = this.barH - (fDp * 2.0f);
        this.maxCapW = ((getWidth() - (this.capLeft * 2.0f)) - this.barH) - AndroidUtilities.dp(8.0f);
        this.itemW = Math.min(AndroidUtilities.dp(84.0f), (this.maxCapW - (this.inset * 2.0f)) / 5.0f);
        boolean z = getWidth() > getHeight();
        this.extTop = (this.capTop - AndroidUtilities.dp(z ? 14.0f : 26.0f)) - extBoxH();
        this.targetCx = getWidth() / 2.0f;
        this.targetCy = this.extTop - AndroidUtilities.dp(z ? 52.0f : 78.0f);
        for (Cell cell : this.cells.values()) {
            FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) cell.getLayoutParams();
            if (layoutParams.width != ((int) this.itemW) || layoutParams.height != ((int) this.itemH)) {
                layoutParams.width = (int) this.itemW;
                layoutParams.height = (int) this.itemH;
                cell.setLayoutParams(layoutParams);
            }
            cell.setPivotX(this.itemW / 2.0f);
            cell.setPivotY(this.itemH / 2.0f);
        }
        FrameLayout.LayoutParams layoutParams2 = (FrameLayout.LayoutParams) this.search.getLayoutParams();
        int iDp = ((int) this.barH) + AndroidUtilities.dp(8.0f);
        if (layoutParams2.width != iDp) {
            layoutParams2.height = iDp;
            layoutParams2.width = iDp;
            this.search.setLayoutParams(layoutParams2);
        }
        this.search.setTranslationX(((getWidth() - this.capLeft) - this.barH) - AndroidUtilities.dp(4.0f));
        this.search.setTranslationY(this.capTop - AndroidUtilities.dp(4.0f));
        this.geometryReady = true;
    }

    private int barSlots() {
        return this.barKeys.size() + (this.phantomIndex >= 0 ? 1 : 0);
    }

    private float barSlotX(int i) {
        return this.capLeft + this.inset + (i * this.itemW);
    }

    private int extRows() {
        return Math.max(1, (this.extraKeys.size() + 3) / 4);
    }

    private float extBoxH() {
        return (this.inset * 2.0f) + (extRows() * this.itemH);
    }

    private float extSlotX(int i) {
        return this.capLeft + this.inset + ((i % 4) * this.itemW);
    }

    private float extSlotY(int i) {
        return this.extTop + this.inset + ((i / 4) * this.itemH);
    }

    private void relayout(boolean z) {
        if (this.geometryReady) {
            boolean z2 = getWidth() > getHeight();
            float fDp = (this.capTop - AndroidUtilities.dp(z2 ? 14.0f : 26.0f)) - extBoxH();
            this.extTop = fDp;
            this.targetCy = fDp - AndroidUtilities.dp(z2 ? 42.0f : 62.0f);
            int i = 0;
            for (int i2 = 0; i2 < this.barKeys.size(); i2++) {
                if (i == this.phantomIndex) {
                    i++;
                }
                Cell cell = this.cells.get(this.barKeys.get(i2));
                if (cell != null && cell != this.dragCell) {
                    cell.inBar = true;
                    cell.setBadge((!IosgramTabs.removable(cell.key) || this.barKeys.size() <= 2) ? 0 : 1, z);
                    move(cell, barSlotX(i), this.capTop + this.inset, z);
                }
                i++;
            }
            for (int i3 = 0; i3 < this.extraKeys.size(); i3++) {
                Cell cell2 = this.cells.get(this.extraKeys.get(i3));
                if (cell2 != null && cell2 != this.dragCell) {
                    cell2.inBar = false;
                    cell2.setBadge(0, z);
                    move(cell2, extSlotX(i3), extSlotY(i3), z);
                }
            }
            animateCapsules(z);
        }
    }

    private void move(Cell cell, float f, float f2, boolean z) {
        cell.animate().cancel();
        if (z) {
            cell.animate().translationX(f).translationY(f2).scaleX(1.0f).scaleY(1.0f).setDuration(320L).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
            return;
        }
        cell.setTranslationX(f);
        cell.setTranslationY(f2);
        cell.setScaleX(1.0f);
        cell.setScaleY(1.0f);
    }

    private void animateCapsules(boolean z) {
        float fBarSlots = (this.inset * 2.0f) + (barSlots() * this.itemW);
        float fMin = this.extraKeys.isEmpty() ? 0.0f : (this.inset * 2.0f) + (Math.min(4, this.extraKeys.size()) * this.itemW);
        ValueAnimator valueAnimator = this.capAnimator;
        if (valueAnimator != null) {
            valueAnimator.cancel();
        }
        ValueAnimator valueAnimator2 = this.extAnimator;
        if (valueAnimator2 != null) {
            valueAnimator2.cancel();
        }
        if (z) {
            float f = this.capW;
            if (f != GlassRim.LIGHT_TOP) {
                ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(f, fBarSlots);
                this.capAnimator = valueAnimatorOfFloat;
                valueAnimatorOfFloat.setDuration(320L);
                this.capAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
                this.capAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: org.telegram.ui.iosgram.IosgramTabEditor$$ExternalSyntheticLambda0
                    @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                    public final void onAnimationUpdate(ValueAnimator valueAnimator3) {
                        IosgramTabEditor.this.lambda_animateCapsules_5(valueAnimator3);
                    }
                });
                this.capAnimator.start();
                ValueAnimator valueAnimatorOfFloat2 = ValueAnimator.ofFloat(this.extW, fMin);
                this.extAnimator = valueAnimatorOfFloat2;
                valueAnimatorOfFloat2.setDuration(320L);
                this.extAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
                this.extAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: org.telegram.ui.iosgram.IosgramTabEditor$$ExternalSyntheticLambda2
                    @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                    public final void onAnimationUpdate(ValueAnimator valueAnimator3) {
                        IosgramTabEditor.this.lambda_animateCapsules_6(valueAnimator3);
                    }
                });
                this.extAnimator.start();
                return;
            }
        }
        this.capW = fBarSlots;
        this.extW = fMin;
        invalidate();
    }

        public void lambda_animateCapsules_5(ValueAnimator valueAnimator) {
        this.capW = ((Float) valueAnimator.getAnimatedValue()).floatValue();
        invalidate();
    }

        public void lambda_animateCapsules_6(ValueAnimator valueAnimator) {
        this.extW = ((Float) valueAnimator.getAnimatedValue()).floatValue();
        invalidate();
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void dispatchDraw(Canvas canvas) {
        IosgramTabEditor iosgramTabEditor;
        Canvas canvas2;
        Canvas canvas3;
        int iSecondary;
        int i;
        Bitmap bitmap = this.backdrop;
        if (bitmap != null && !bitmap.isRecycled()) {
            this.backdropPaint.setAlpha((int) (this.appear * 255.0f));
            this.backdropRect.set(GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, getWidth(), getHeight());
            canvas.drawBitmap(this.backdrop, (Rect) null, this.backdropRect, this.backdropPaint);
            canvas.drawColor(((int) ((IosColors.isDark() ? IosColorTokens.chat_message_incoming_bubble_withWallpaper_reactionStarsInactiveBackground : IosColorTokens.chat_message_incoming_pendingActivityColor) * this.appear)) << 24);
        } else {
            canvas.drawColor(((int) (this.appear * 192.0f)) << 24);
        }
        if (this.geometryReady) {
            RectF rectF = this.rect;
            float f = this.capLeft;
            float f2 = this.capTop;
            rectF.set(f, f2, this.capW + f, this.barH + f2);
            IosgramViewerChrome.drawGlass(canvas, this.rect, this.barH / 2.0f, this.fill, this.rim);
            if (this.extW <= (this.inset * 2.0f) + 1.0f || this.appear <= GlassRim.LIGHT_TOP) {
                canvas3 = canvas;
            } else {
                canvas3 = canvas;
                int iSaveLayerAlpha = canvas3.saveLayerAlpha(GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, getWidth(), getHeight(), (int) (this.appear * 255.0f));
                RectF rectF2 = this.rect;
                float f3 = this.capLeft;
                float f4 = this.extTop;
                rectF2.set(f3, f4, this.extW + f3, extBoxH() + f4);
                IosgramViewerChrome.drawGlass(canvas3, this.rect, this.barH / 2.0f, this.fill, this.rim);
                canvas3.drawText(IosgramConfig.t("Ещё вкладки", "More tabs"), this.capLeft + AndroidUtilities.dp(10.0f), this.extTop - AndroidUtilities.dp(9.0f), this.captionPaint);
                canvas3.restoreToCount(iSaveLayerAlpha);
            }
            if (this.deleteAlpha > GlassRim.LIGHT_TOP) {
                Cell cell = this.dragCell;
                boolean z = cell != null && canRemove(cell.key) == null;
                float fDp = AndroidUtilities.dp(30.0f) * ((this.deleteHover * 0.18f) + 1.0f);
                this.paint.setStyle(Paint.Style.FILL);
                this.paint.setColor(ColorUtils.blendARGB(IosgramViewerChrome.glassFill(), -50384, z ? this.deleteHover : 0.0f));
                Paint paint = this.paint;
                paint.setAlpha((int) (paint.getAlpha() * this.deleteAlpha * (z ? 1.0f : 0.6f)));
                if (Build.VERSION.SDK_INT >= 28) {
                    this.paint.setShadowLayer(AndroidUtilities.dp(10.0f), GlassRim.LIGHT_TOP, AndroidUtilities.dp(2.0f), 1073741824);
                }
                canvas3.drawCircle(this.targetCx, this.targetCy, fDp, this.paint);
                this.paint.clearShadowLayer();
                float f5 = this.targetCx;
                float f6 = this.targetCy;
                if (z) {
                    iSecondary = this.deleteHover > 0.5f ? -1 : -50384;
                } else {
                    iSecondary = IosgramViewerChrome.secondary();
                }
                i = iSecondary;
                canvas2 = canvas3;
                iosgramTabEditor = this;
                iosgramTabEditor.drawBin(canvas2, f5, f6, i, this.deleteAlpha);
            } else {
                canvas2 = canvas3;
                iosgramTabEditor = this;
            }
        } else {
            iosgramTabEditor = this;
            canvas2 = canvas;
        }
        super.dispatchDraw(canvas2);
    }

    private void drawBin(Canvas canvas, float f, float f2, int i, float f3) {
        this.paint.setStyle(Paint.Style.STROKE);
        this.paint.setStrokeWidth(AndroidUtilities.dp(2.0f));
        this.paint.setStrokeJoin(Paint.Join.ROUND);
        this.paint.setStrokeCap(Paint.Cap.ROUND);
        this.paint.setColor(i);
        this.paint.setAlpha((int) (Color_alpha(i) * f3));
        canvas.drawLine(f - AndroidUtilities.dp(10.0f), f2 - AndroidUtilities.dp(7.0f), f + AndroidUtilities.dp(10.0f), f2 - AndroidUtilities.dp(7.0f), this.paint);
        canvas.drawLine(f - AndroidUtilities.dp(3.5f), f2 - AndroidUtilities.dp(10.0f), f + AndroidUtilities.dp(3.5f), f2 - AndroidUtilities.dp(10.0f), this.paint);
        this.path.reset();
        this.path.moveTo(f - AndroidUtilities.dp(7.5f), f2 - AndroidUtilities.dp(7.0f));
        this.path.lineTo(f - AndroidUtilities.dp(6.5f), f2 + AndroidUtilities.dp(10.0f));
        this.path.lineTo(f + AndroidUtilities.dp(6.5f), f2 + AndroidUtilities.dp(10.0f));
        this.path.lineTo(f + AndroidUtilities.dp(7.5f), f2 - AndroidUtilities.dp(7.0f));
        canvas.drawPath(this.path, this.paint);
        canvas.drawLine(f - AndroidUtilities.dp(2.5f), f2 - AndroidUtilities.dp(3.0f), f - AndroidUtilities.dp(2.5f), f2 + AndroidUtilities.dp(6.5f), this.paint);
        canvas.drawLine(f + AndroidUtilities.dp(2.5f), f2 - AndroidUtilities.dp(3.0f), f + AndroidUtilities.dp(2.5f), f2 + AndroidUtilities.dp(6.5f), this.paint);
    }

    private Cell hitCell(float f, float f2) {
        for (int childCount = getChildCount() - 1; childCount >= 0; childCount--) {
            View childAt = getChildAt(childCount);
            if (childAt instanceof Cell) {
                float translationX = childAt.getTranslationX();
                float translationY = childAt.getTranslationY();
                if (f >= translationX && f <= translationX + childAt.getWidth() && f2 >= translationY - AndroidUtilities.dp(8.0f) && f2 <= translationY + childAt.getHeight()) {
                    return (Cell) childAt;
                }
            }
        }
        return null;
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) {
        if (!this.finishing && this.geometryReady) {
            float x = motionEvent.getX();
            float y = motionEvent.getY();
            int actionMasked = motionEvent.getActionMasked();
            boolean z = false;
            if (actionMasked != 0) {
                if (actionMasked == 1) {
                    if (this.dragCell != null) {
                        endDrag(false);
                    } else {
                        Cell cell = this.touchCell;
                        if (cell != null) {
                            cell.animate().scaleX(1.0f).scaleY(1.0f).setDuration(160L).start();
                            if (this.touchCell.inBar) {
                                boolean z2 = this.touchOnBadge;
                                Cell cell2 = this.touchCell;
                                if (z2) {
                                    tryRemove(cell2.key);
                                } else if (IosgramTabs.MINIAPP.equals(cell2.key)) {
                                    openMiniAppSheet();
                                }
                            } else {
                                tryAdd(this.touchCell.key, this.barKeys.size());
                            }
                        }
                    }
                    this.touchCell = null;
                    return true;
                }
                if (actionMasked == 2) {
                    if (this.dragCell == null && this.touchCell != null && Math.hypot(x - this.downX, y - this.downY) > this.touchSlop) {
                        startDrag(this.touchCell, x, y);
                    }
                    if (this.dragCell != null) {
                        updateDrag(x, y);
                    }
                    return true;
                }
                if (actionMasked != 3) {
                    return true;
                }
                if (this.dragCell != null) {
                    endDrag(true);
                }
                Cell cell3 = this.touchCell;
                if (cell3 != null) {
                    cell3.animate().scaleX(1.0f).scaleY(1.0f).setDuration(160L).start();
                }
                this.touchCell = null;
                return true;
            }
            this.downX = x;
            this.downY = y;
            Cell cellHitCell = hitCell(x, y);
            this.touchCell = cellHitCell;
            if (cellHitCell != null && cellHitCell.badge != 0 && x - this.touchCell.getTranslationX() < AndroidUtilities.dp(30.0f) && y - this.touchCell.getTranslationY() < AndroidUtilities.dp(26.0f)) {
                z = true;
            }
            this.touchOnBadge = z;
            Cell cell4 = this.touchCell;
            if (cell4 != null) {
                cell4.animate().scaleX(0.92f).scaleY(0.92f).setDuration(120L).start();
            }
        }
        return true;
    }

    private void startDrag(Cell cell, float f, float f2) {
        this.dragCell = cell;
        boolean z = cell.inBar;
        this.dragFromExtras = !z;
        if (!z && this.barKeys.size() >= 5) {
            flashHint(IosgramConfig.t("На панели не больше 5 вкладок. Сначала уберите одну.", "The bar holds up to 5 tabs. Remove one first."));
        }
        this.grabDx = f - cell.getTranslationX();
        this.grabDy = f2 - cell.getTranslationY();
        cell.animate().cancel();
        cell.bringToFront();
        cell.setRotation(GlassRim.LIGHT_TOP);
        cell.animate().scaleX(1.18f).scaleY(1.18f).setDuration(160L).start();
        cell.setBadge(0, true);
        try {
            performHapticFeedback(0, 2);
        } catch (Throwable unused) {
        }
    }

    private int slotAt(float f, int i) {
        float f2 = (f - this.capLeft) - this.inset;
        float f3 = this.itemW;
        return Math.max(0, Math.min(i - 1, Math.round((f2 - (f3 / 2.0f)) / f3)));
    }

    private boolean overBar(float f) {
        return f > this.capTop - ((float) AndroidUtilities.dp(36.0f)) && f < (this.capTop + this.barH) + ((float) AndroidUtilities.dp(40.0f));
    }

    private boolean overExtras(float f, float f2) {
        return f2 > this.extTop - ((float) AndroidUtilities.dp(12.0f)) && f2 < (this.extTop + this.barH) + ((float) AndroidUtilities.dp(6.0f)) && f < this.capLeft + Math.max(this.extW, (float) AndroidUtilities.dp(160.0f));
    }

    private void updateDrag(float f, float f2) {
        this.dragCell.setTranslationX(f - this.grabDx);
        this.dragCell.setTranslationY(f2 - this.grabDy);
        float f3 = (f - this.grabDx) + (this.itemW / 2.0f);
        if (this.dragFromExtras) {
            int iSlotAt = (!overBar(f2) || this.barKeys.size() >= 5) ? -1 : slotAt(f3, this.barKeys.size() + 1);
            if (iSlotAt != this.phantomIndex) {
                this.phantomIndex = iSlotAt;
                relayout(true);
                return;
            }
            return;
        }
        if (overBar(f2)) {
            int iIndexOf = this.barKeys.indexOf(this.dragCell.key);
            int iSlotAt2 = slotAt(f3, this.barKeys.size());
            if (iIndexOf >= 0 && iSlotAt2 != iIndexOf) {
                this.barKeys.remove(iIndexOf);
                this.barKeys.add(iSlotAt2, this.dragCell.key);
                try {
                    performHapticFeedback(4, 2);
                } catch (Throwable unused) {
                }
                relayout(true);
            }
        }
        if (this.hoverDelete) {
            this.hoverDelete = false;
            animateHover(GlassRim.LIGHT_TOP);
        }
    }

    private void endDrag(boolean z) {
        Cell cell = this.dragCell;
        this.dragCell = null;
        animateDelete(GlassRim.LIGHT_TOP);
        animateHover(GlassRim.LIGHT_TOP);
        boolean z2 = this.hoverDelete;
        this.hoverDelete = false;
        if (this.dragFromExtras) {
            int i = this.phantomIndex;
            this.phantomIndex = -1;
            if (!z && i >= 0) {
                tryAdd(cell.key, i);
                return;
            } else {
                relayout(true);
                return;
            }
        }
        if (!z && z2 && tryRemove(cell.key)) {
            return;
        }
        relayout(true);
    }

    private String canRemove(String str) {
        if (!IosgramTabs.removable(str)) {
            return IosgramConfig.t("Вкладку «Чаты» убрать нельзя.", "The Chats tab can’t be removed.");
        }
        if (this.barKeys.size() <= 2) {
            return IosgramConfig.t("На панели должно остаться не меньше 2 вкладок.", "The bar needs at least 2 tabs.");
        }
        return null;
    }

    private boolean tryRemove(String str) {
        String strCanRemove = canRemove(str);
        if (strCanRemove != null) {
            flashHint(strCanRemove);
            relayout(true);
            return false;
        }
        moveToExtras(str, true);
        relayout(true);
        return true;
    }

    private void moveToExtras(String str, boolean z) {
        this.barKeys.remove(str);
        if (!this.extraKeys.contains(str)) {
            int iIndexOf = IosgramTabs.ALL.indexOf(str);
            int i = 0;
            while (i < this.extraKeys.size() && IosgramTabs.ALL.indexOf(this.extraKeys.get(i)) < iIndexOf) {
                i++;
            }
            this.extraKeys.add(i, str);
        }
        Cell cell = this.cells.get(str);
        if (cell != null) {
            cell.inBar = false;
        }
        if (z) {
            try {
                performHapticFeedback(1, 2);
            } catch (Throwable unused) {
            }
        }
    }

    private void tryAdd(String str, int i) {
        if (this.barKeys.size() >= 5) {
            flashHint(IosgramConfig.t("На панели не больше 5 вкладок. Сначала уберите одну.", "The bar holds up to 5 tabs. Remove one first."));
            relayout(true);
            return;
        }
        this.extraKeys.remove(str);
        ArrayList<String> arrayList = this.barKeys;
        arrayList.add(Math.max(0, Math.min(arrayList.size(), i)), str);
        Cell cell = this.cells.get(str);
        if (cell != null) {
            cell.inBar = true;
        }
        relayout(true);
        if (IosgramTabs.MINIAPP.equals(str) && TextUtils.isEmpty(IosgramTabs.miniAppUrl())) {
            openMiniAppSheet();
        }
    }

    private void openMiniAppSheet() {
        new IosgramMiniAppTabSheet(getContext(), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramTabEditor$$ExternalSyntheticLambda7
            @Override // java.lang.Runnable
            public final void run() {
                IosgramTabEditor.this.lambda_openMiniAppSheet_7();
            }
        }).show();
    }

        public void lambda_openMiniAppSheet_7() {
        Cell cell = this.cells.get(IosgramTabs.MINIAPP);
        if (cell != null) {
            cell.removeView(cell.item);
            cell.item = this.host.createItem(IosgramTabs.MINIAPP);
            cell.addView(cell.item, 0, LayoutHelper.createFrame(-1, -1.0f));
        }
        MainTabsActivity mainTabsActivityIosgramCurrent = MainTabsActivity.iosgramCurrent();
        if (mainTabsActivityIosgramCurrent != null) {
            mainTabsActivityIosgramCurrent.iosgramRefreshMiniAppTabItem();
        }
    }

    private void animateDelete(float f) {
        ValueAnimator valueAnimator = this.deleteAnimator;
        if (valueAnimator != null) {
            valueAnimator.cancel();
        }
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(this.deleteAlpha, f);
        this.deleteAnimator = valueAnimatorOfFloat;
        valueAnimatorOfFloat.setDuration(200L);
        this.deleteAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: org.telegram.ui.iosgram.IosgramTabEditor$$ExternalSyntheticLambda3
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator2) {
                IosgramTabEditor.this.lambda_animateDelete_8(valueAnimator2);
            }
        });
        this.deleteAnimator.start();
    }

        public void lambda_animateDelete_8(ValueAnimator valueAnimator) {
        this.deleteAlpha = ((Float) valueAnimator.getAnimatedValue()).floatValue();
        invalidate();
    }

    private void animateHover(float f) {
        ValueAnimator valueAnimator = this.hoverAnimator;
        if (valueAnimator != null) {
            valueAnimator.cancel();
        }
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(this.deleteHover, f);
        this.hoverAnimator = valueAnimatorOfFloat;
        valueAnimatorOfFloat.setDuration(180L);
        this.hoverAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_BACK);
        this.hoverAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: org.telegram.ui.iosgram.IosgramTabEditor$$ExternalSyntheticLambda4
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator2) {
                IosgramTabEditor.this.lambda_animateHover_9(valueAnimator2);
            }
        });
        this.hoverAnimator.start();
    }

        public void lambda_animateHover_9(ValueAnimator valueAnimator) {
        this.deleteHover = ((Float) valueAnimator.getAnimatedValue()).floatValue();
        invalidate();
    }

        class Cell extends FrameLayout {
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

        Cell(Context context, String str) {
            super(context);
            this.phase = (float) (Math.random() * 3.141592653589793d * 2.0d);
            this.badge = 0;
            Paint paint = new Paint(1);
            IosFonts.onNewPaint(paint);
            this.bp = paint;
            this.key = str;
            setWillNotDraw(false);
            setClipChildren(false);
            IosTabItemView iosTabItemViewCreateItem = IosgramTabEditor.this.host.createItem(str);
            this.item = iosTabItemViewCreateItem;
            iosTabItemViewCreateItem.setClickable(false);
            this.item.setLongClickable(false);
            this.item.setOnClickListener(null);
            this.item.setOnLongClickListener(null);
            addView(this.item, LayoutHelper.createFrame(-1, -1.0f));
        }

        void setBadge(int i, boolean z) {
            int i2 = this.badge;
            float f = 1.0f;
            if (i2 == i) {
                float f2 = this.badgeScale;
                if (i == 0) {
                    if (f2 == GlassRim.LIGHT_TOP) {
                        return;
                    }
                } else if (f2 == 1.0f) {
                    return;
                }
            }
            boolean z2 = i2 == 0;
            if (i != 0) {
                this.badge = i;
            } else {
                f = 0.0f;
            }
            ValueAnimator valueAnimator = this.badgeAnimator;
            if (valueAnimator != null) {
                valueAnimator.cancel();
            }
            if (!z) {
                this.badgeScale = f;
                if (i == 0) {
                    this.badge = 0;
                }
                invalidate();
                return;
            }
            ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(z2 ? 0.0f : this.badgeScale, f);
            this.badgeAnimator = valueAnimatorOfFloat;
            valueAnimatorOfFloat.setDuration(220L);
            this.badgeAnimator.setInterpolator(f > GlassRim.LIGHT_TOP ? CubicBezierInterpolator.EASE_OUT_BACK : CubicBezierInterpolator.EASE_IN);
            this.badgeAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: org.telegram.ui.iosgram.IosgramTabEditor$Cell$$ExternalSyntheticLambda0
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public final void onAnimationUpdate(ValueAnimator valueAnimator2) {
                    Cell.this.lambda_setBadge_0(valueAnimator2);
                }
            });
            final float fTarget = f;
            this.badgeAnimator.addListener(new AnimatorListenerAdapter() { // from class: org.telegram.ui.iosgram.IosgramTabEditor.Cell.1
                @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
                public void onAnimationEnd(Animator animator) {
                    if (fTarget == GlassRim.LIGHT_TOP) {
                        Cell.this.badge = 0;
                    }
                }
            });
            this.badgeAnimator.start();
        }

                public void lambda_setBadge_0(ValueAnimator valueAnimator) {
            this.badgeScale = ((Float) valueAnimator.getAnimatedValue()).floatValue();
            invalidate();
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            if (this.badge == 0 || this.badgeScale <= GlassRim.LIGHT_TOP) {
                return;
            }
            float fDp = AndroidUtilities.dp(9.5f) * this.badgeScale;
            float fDp2 = AndroidUtilities.dp(10.0f);
            float fDp3 = AndroidUtilities.dp(8.0f);
            boolean zDark = IosgramViewerChrome.dark();
            this.bp.setStyle(Paint.Style.FILL);
            int i = this.badge;
            Paint paint = this.bp;
            if (i == 2) {
                paint.setColor(IosListIcons.GREEN);
            } else {
                paint.setColor(zDark ? -12040118 : -3026474);
            }
            if (Build.VERSION.SDK_INT >= 28) {
                this.bp.setShadowLayer(AndroidUtilities.dp(2.0f), GlassRim.LIGHT_TOP, AndroidUtilities.dp(0.5f), 855638016);
            }
            canvas.drawCircle(fDp2, fDp3, fDp, this.bp);
            this.bp.clearShadowLayer();
            this.bp.setStyle(Paint.Style.STROKE);
            this.bp.setStrokeWidth(AndroidUtilities.dp(2.0f));
            this.bp.setStrokeCap(Paint.Cap.ROUND);
            Paint paint2 = this.bp;
            int i2 = -1;
            if (this.badge != 2 && !zDark) {
                i2 = -16777216;
            }
            paint2.setColor(i2);
            float fDp4 = AndroidUtilities.dp(4.5f) * this.badgeScale;
            canvas.drawLine(fDp2 - fDp4, fDp3, fDp2 + fDp4, fDp3, this.bp);
            if (this.badge == 2) {
                canvas.drawLine(fDp2, fDp3 - fDp4, fDp2, fDp3 + fDp4, this.bp);
            }
        }
    }
}
