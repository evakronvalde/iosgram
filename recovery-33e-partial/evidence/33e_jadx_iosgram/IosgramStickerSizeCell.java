package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.view.View;
import android.widget.FrameLayout;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R$drawable;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SeekBarView;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramStickerSizeCell extends FrameLayout {
    private static final int STEPS = 20;
    private final Drawable bigIcon;
    private final Runnable onChanged;
    private final Theme.ResourcesProvider resourcesProvider;
    private final SeekBarView sizeBar;
    private final Drawable smallIcon;
    private final TextPaint textPaint;

    public IosgramStickerSizeCell(Context r8, Theme.ResourcesProvider r9, final Runnable r10) {
        super(r8);
        TextPaint r0 = new TextPaint(1);
        IosFonts.onNewPaint(r0);
        this.textPaint = r0;
        this.resourcesProvider = r9;
        this.onChanged = r10;
        setWillNotDraw(false);
        this.smallIcon = r8.getResources().getDrawable(R$drawable.ios_item_list_icons_sticker).mutate();
        this.bigIcon = r8.getResources().getDrawable(R$drawable.ios_item_list_icons_sticker).mutate();
        SeekBarView r11 = new SeekBarView(r8);
        this.sizeBar = r11;
        r11.setReportChanges(true);
        r11.setSeparatorsCount(21);
        r11.setDelegate(new AnonymousClass1(this, r10));
        r11.setImportantForAccessibility(2);
        addView(r11, LayoutHelper.createFrame(-1, 38.0f, 51, 42.0f, 30.0f, 50.0f, 0.0f));
        updateColors();
    }

    public void updateColors() {
        int r0 = Theme.getColor(Theme.key_player_progress, this.resourcesProvider);
        this.sizeBar.setOuterColor(r0);
        int r1 = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, this.resourcesProvider);
        this.smallIcon.setColorFilter(new PorterDuffColorFilter(r1, PorterDuff.Mode.SRC_IN));
        this.bigIcon.setColorFilter(new PorterDuffColorFilter(r1, PorterDuff.Mode.SRC_IN));
        invalidate();
    }

    @Override // android.widget.FrameLayout, android.view.View
    protected void onMeasure(int r2, int r3) {
        super.onMeasure(View.MeasureSpec.makeMeasureSpec(View.MeasureSpec.getSize(r2), 1073741824), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(76.0f), 1073741824));
        this.sizeBar.setProgress((IosgramConfig.stickerScalePct() - 50) / 100.0f);
    }

    @Override // android.view.View
    protected void onDraw(Canvas r10) {
        int r0 = IosgramConfig.stickerScalePct();
        String r1 = r0 + "%";
        if (r0 != 100) goto L5;
        String r2 = r1 + " (" + IosgramConfig.t("по умолчанию", "default") + ")";
    L8:
        IosFonts.paintSetTypeface(this.textPaint, IosFonts.regular());
        IosFonts.paintSetTextSize(this.textPaint, AndroidUtilities.dp(13.0f));
        this.textPaint.setTextAlign(Paint.Align.CENTER);
        this.textPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, this.resourcesProvider));
        r10.drawText(r2, getMeasuredWidth() / 2.0f, AndroidUtilities.dp(22.0f), this.textPaint);
        float r3 = AndroidUtilities.dp(49.0f);
        int r4 = AndroidUtilities.dp(16.0f);
        int r5 = AndroidUtilities.dp(28.0f);
        float r7 = r4 / 2.0f;
        this.smallIcon.setBounds(AndroidUtilities.dp(18.0f), (int) (r3 - r7), AndroidUtilities.dp(18.0f) + r4, (int) (r7 + r3));
        this.smallIcon.draw(r10);
        int r6 = getMeasuredWidth() - AndroidUtilities.dp(14.0f);
        int r8 = r6 - r5;
        float r9 = r5 / 2.0f;
        this.bigIcon.setBounds(r8, (int) (r3 - r9), r6, (int) (r3 + r9));
        this.bigIcon.draw(r10);
        return;
    L5:
        if (r0 >= 100) goto L7;
        r2 = r1 + " (" + IosgramConfig.t("меньше обычного", "smaller than usual") + ")";
        goto L8
    L7:
        r2 = r1 + " (" + IosgramConfig.t("больше обычного", "larger than usual") + ")";
        goto L8
    }
}
