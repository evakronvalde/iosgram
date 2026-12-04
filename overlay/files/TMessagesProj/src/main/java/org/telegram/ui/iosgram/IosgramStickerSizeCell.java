package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.view.Gravity;
import android.widget.FrameLayout;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SeekBarView;

/**
 * F7.2: «Размер стикеров» in Appearance — an iOS slider (like the text size row: small glyph left, big glyph right)
 * with the value above it; 50…150 % in steps of 5, 100 % = stock size.
 */
@SuppressLint("ViewConstructor")
public class IosgramStickerSizeCell extends FrameLayout {

    private static final int STEPS = (IosgramConfig.STICKER_SCALE_MAX - IosgramConfig.STICKER_SCALE_MIN) / IosgramConfig.STICKER_SCALE_STEP;

    private final SeekBarView sizeBar;
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable smallIcon, bigIcon;
    private final Theme.ResourcesProvider resourcesProvider;
    private final Runnable onChanged;

    public IosgramStickerSizeCell(Context context, Theme.ResourcesProvider resourcesProvider, Runnable onChanged) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.onChanged = onChanged;
        setWillNotDraw(false);
        smallIcon = context.getResources().getDrawable(R.drawable.ios_item_list_icons_sticker).mutate();
        bigIcon = context.getResources().getDrawable(R.drawable.ios_item_list_icons_sticker).mutate();

        sizeBar = new SeekBarView(context);
        sizeBar.setReportChanges(true);
        sizeBar.setSeparatorsCount(STEPS + 1);
        sizeBar.setDelegate(new SeekBarView.SeekBarViewDelegate() {
            @Override
            public void onSeekBarDrag(boolean stop, float progress) {
                final int pct = IosgramConfig.STICKER_SCALE_MIN + Math.round(progress * STEPS) * IosgramConfig.STICKER_SCALE_STEP;
                if (pct != IosgramConfig.stickerScalePct()) {
                    IosgramConfig.setStickerScalePct(pct);
                    invalidate();
                    if (onChanged != null) {
                        onChanged.run();
                    }
                }
            }

            @Override
            public void onSeekBarPressed(boolean pressed) {
            }

            @Override
            public CharSequence getContentDescription() {
                return IosgramConfig.stickerScalePct() + " %";
            }

            @Override
            public int getStepsCount() {
                return STEPS;
            }
        });
        sizeBar.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(sizeBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 38, Gravity.LEFT | Gravity.TOP, 42, 30, 50, 0));
        updateColors();
    }

    public void updateColors() {
        final int accent = Theme.getColor(Theme.key_player_progress, resourcesProvider);
        sizeBar.setOuterColor(accent);
        final int text = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
        smallIcon.setColorFilter(new PorterDuffColorFilter(text, PorterDuff.Mode.SRC_IN));
        bigIcon.setColorFilter(new PorterDuffColorFilter(text, PorterDuff.Mode.SRC_IN));
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(76), MeasureSpec.EXACTLY));
        sizeBar.setProgress((IosgramConfig.stickerScalePct() - IosgramConfig.STICKER_SCALE_MIN) / (float) (IosgramConfig.STICKER_SCALE_MAX - IosgramConfig.STICKER_SCALE_MIN));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int pct = IosgramConfig.stickerScalePct();
        String caption = pct + "%";
        if (pct == IosgramConfig.STICKER_SCALE_DEFAULT) {
            caption += " (" + IosgramConfig.t("по умолчанию", "default") + ")"; // #73 N5: «100% (по умолчанию)»
        } else if (pct < IosgramConfig.STICKER_SCALE_DEFAULT) {
            caption += " (" + IosgramConfig.t("меньше обычного", "smaller than usual") + ")";
        } else {
            caption += " (" + IosgramConfig.t("больше обычного", "larger than usual") + ")";
        }
        textPaint.setTypeface(org.telegram.ui.ios.IosFonts.regular());
        textPaint.setTextSize(dp(13));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider));
        canvas.drawText(caption, getMeasuredWidth() / 2f, dp(22), textPaint);

        final float cy = dp(30 + 19);
        final int s1 = dp(16), s2 = dp(28);
        smallIcon.setBounds(dp(18), (int) (cy - s1 / 2f), dp(18) + s1, (int) (cy + s1 / 2f));
        smallIcon.draw(canvas);
        final int r = getMeasuredWidth() - dp(14);
        bigIcon.setBounds(r - s2, (int) (cy - s2 / 2f), r, (int) (cy + s2 / 2f));
        bigIcon.draw(canvas);
    }
}
