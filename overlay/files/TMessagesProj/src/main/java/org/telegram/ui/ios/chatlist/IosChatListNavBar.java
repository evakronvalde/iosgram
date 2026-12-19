package org.telegram.ui.ios.chatlist;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.ui.ios.IosColorTokens;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/**
 * iOS chat list navigation bar buttons (Stage 4b): a left glass capsule with a text button ("Edit") and a right
 * glass pill with icon buttons (new story, compose, more). Mirrors ChatListHeaderComponent + NavigationButtonComponent:
 * 44 pt tall capsules, 16 pt side insets, text Medium 17 with 12 pt insets, 44 pt icon cells, colour
 * chat.inputPanel.panelControlColor, highlighted alpha 0.6.
 *
 * The container fills the ActionBar and lets touches outside the capsules through (it is not clickable itself).
 */
@SuppressLint("ViewConstructor")
public class IosChatListNavBar extends FrameLayout {

    private final ActionBar actionBar;
    private final Capsule leftCapsule;
    private final Capsule rightCapsule;
    private final TextView editText;
    private final ImageView storyButton;
    private final ImageView composeButton;
    private final ImageView moreButton;

    public IosChatListNavBar(@NonNull Context context, @NonNull ActionBar actionBar,
                             @Nullable BlurredBackgroundDrawableViewFactory glassFactory,
                             @Nullable BlurredBackgroundColorProvider colorProvider,
                             @NonNull CharSequence editTitle,
                             @Nullable Runnable onEdit, @Nullable Runnable onStory, @Nullable Runnable onCompose, @Nullable Runnable onMore) {
        super(context);
        this.actionBar = actionBar;
        setClipChildren(false);
        setClipToPadding(false);

        leftCapsule = new Capsule(context, glassFactory, colorProvider);
        editText = new PressAlphaTextView(context);
        editText.setTypeface(IosFonts.medium());
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, IosChatListMetrics.NAV_TEXT_SIZE);
        editText.setGravity(Gravity.CENTER);
        editText.setSingleLine(true);
        editText.setEllipsize(TextUtils.TruncateAt.END);
        editText.setText(editTitle);
        editText.setIncludeFontPadding(false);
        editText.setPadding(dp(IosChatListMetrics.NAV_TEXT_INSET), 0, dp(IosChatListMetrics.NAV_TEXT_INSET), 0);
        editText.setMinWidth(dp(IosChatListMetrics.NAV_ICON_CELL));
        editText.setContentDescription(editTitle);
        if (onEdit != null) {
            editText.setOnClickListener(v -> onEdit.run());
        }
        leftCapsule.addView(editText, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT));
        addView(leftCapsule, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(IosChatListMetrics.NAV_BUTTON_HEIGHT)));

        rightCapsule = new Capsule(context, glassFactory, colorProvider);
        storyButton = addIcon(rightCapsule, R.drawable.ios_chat_list_addstoryicon, onStory);
        storyButton.setContentDescription(context.getString(R.string.StoryPrivacyButtonPost));
        composeButton = addIcon(rightCapsule, R.drawable.ios_chat_list_composeicon, onCompose);
        composeButton.setContentDescription(context.getString(R.string.NewMessageTitle));
        moreButton = addIcon(rightCapsule, R.drawable.ios_chat_list_navigationmore, onMore);
        moreButton.setContentDescription(context.getString(R.string.AccDescrMoreOptions));
        addView(rightCapsule, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(IosChatListMetrics.NAV_BUTTON_HEIGHT)));

        // #72 M6: folder editing — the right pill turns into a bold «Готово» glass capsule (iOS), not the Android «ГОТОВО»
        doneCapsule = new Capsule(context, glassFactory, colorProvider);
        doneText = new PressAlphaTextView(context);
        doneText.setTypeface(IosFonts.semibold());
        doneText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, IosChatListMetrics.NAV_TEXT_SIZE);
        doneText.setGravity(Gravity.CENTER);
        doneText.setSingleLine(true);
        doneText.setIncludeFontPadding(false);
        doneText.setText(context.getString(R.string.Done));
        doneText.setPadding(dp(IosChatListMetrics.NAV_TEXT_INSET), 0, dp(IosChatListMetrics.NAV_TEXT_INSET), 0);
        doneText.setMinWidth(dp(IosChatListMetrics.NAV_ICON_CELL));
        doneCapsule.addView(doneText, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT));
        doneCapsule.setVisibility(View.GONE);
        addView(doneCapsule, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(IosChatListMetrics.NAV_BUTTON_HEIGHT)));

        // Seasonal header composition placed at index 0 (behind title & floating glass pills — never blocks text/buttons)
        holidayView = new org.telegram.ui.iosgram.IosgramHolidayView(context, true);
        addView(holidayView, 0, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // 32a D3: subtle Ghost Mode indicator badge in chat list header when any Ghost switch is active
        ghostBadge = new ImageView(context);
        ghostBadge.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        ghostBadge.setImageResource(R.drawable.ios_item_list_icons_eyeslash);
        ghostBadge.setAlpha(0.72f);
        ghostBadge.setVisibility(org.telegram.ui.iosgram.IosgramGhost.any() ? View.VISIBLE : View.GONE);
        addView(ghostBadge, new LayoutParams(dp(16), dp(16)));

        updateColors();
    }

    private final org.telegram.ui.iosgram.IosgramHolidayView holidayView;
    private final ImageView ghostBadge;
    private final Capsule doneCapsule;
    private final TextView doneText;
    private boolean foldersEditing;

    /** #72 M6: the folder-tabs edit mode: «Готово» in place of the right pill (scale + fade, like iOS nav items). */
    public void setFoldersEditing(boolean editing, @Nullable Runnable onDone) {
        if (foldersEditing == editing) return;
        foldersEditing = editing;
        doneText.setOnClickListener(onDone == null ? null : v -> onDone.run());
        final View in = editing ? doneCapsule : rightCapsule;
        final View out = editing ? rightCapsule : doneCapsule;
        in.animate().cancel();
        out.animate().cancel();
        in.setVisibility(View.VISIBLE);
        in.setAlpha(0f);
        in.setScaleX(0.8f);
        in.setScaleY(0.8f);
        in.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(org.telegram.ui.Components.CubicBezierInterpolator.EASE_OUT_QUINT).start();
        out.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(160).withEndAction(() -> out.setVisibility(View.GONE)).start();
        requestLayout();
    }

    public boolean isFoldersEditing() {
        return foldersEditing;
    }

    public void setHolidayScrollPaused(boolean paused) {
        if (holidayView != null) {
            holidayView.setScrollPaused(paused);
        }
    }

    private ImageView addIcon(Capsule capsule, int res, @Nullable Runnable action) {
        ImageView iv = new PressAlphaImageView(getContext());
        iv.setScaleType(ImageView.ScaleType.CENTER);
        Drawable d = ContextCompat.getDrawable(getContext(), res);
        if (d != null) {
            iv.setImageDrawable(d.mutate());
        }
        if (action != null) {
            iv.setOnClickListener(v -> action.run());
        }
        capsule.addView(iv, new LinearLayout.LayoutParams(dp(IosChatListMetrics.NAV_ICON_CELL), LinearLayout.LayoutParams.MATCH_PARENT));
        return iv;
    }

    public View getMoreButton() {
        return moreButton;
    }

    public View getEditButton() {
        return editText;
    }

    public void setEditTitle(CharSequence title) {
        editText.setText(title);
        editText.setContentDescription(title);
    }

    /** #56 (29h): the main list has no «⋯» on iOS (its items moved to a long press on the «Чаты» tab). */
    public void setMoreButtonVisible(boolean visible) {
        final int v = visible ? View.VISIBLE : View.GONE;
        if (moreButton.getVisibility() != v) {
            moreButton.setVisibility(v);
        }
    }

    public void setStoryButtonVisible(boolean visible) {
        final int v = visible ? View.VISIBLE : View.GONE;
        if (storyButton.getVisibility() != v) {
            storyButton.setVisibility(v);
        }
    }

    /** Applies a visibility factor (search / action mode / sliding) to both capsules. */
    public void setVisibilityFactor(float factor) {
        final float s = AndroidUtilities.lerp(0.8f, 1f, factor);
        // #86 perf e: called every frame of search/action-mode transitions — no array allocation
        applyVisibilityFactor(leftCapsule, factor, s);
        applyVisibilityFactor(foldersEditing ? doneCapsule : rightCapsule, factor, s);
    }

    private static void applyVisibilityFactor(View v, float factor, float s) {
        if (v == null) return;
        v.setAlpha(factor);
        v.setScaleX(s);
        v.setScaleY(s);
        final int vis = factor > 0 ? View.VISIBLE : View.INVISIBLE;
        if (v.getVisibility() != vis) v.setVisibility(vis);
    }

    public void updateColors() {
        final int color = IosColors.get(IosColorTokens.chat_inputPanel_panelControlColor);
        editText.setTextColor(color);
        if (doneText != null) doneText.setTextColor(color);
        final PorterDuffColorFilter cf = new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN);
        storyButton.setColorFilter(cf);
        composeButton.setColorFilter(cf);
        moreButton.setColorFilter(cf);
        if (ghostBadge != null) {
            ghostBadge.setColorFilter(new PorterDuffColorFilter(IosColors.accent(), PorterDuff.Mode.SRC_IN));
            ghostBadge.setVisibility(org.telegram.ui.iosgram.IosgramGhost.any() ? View.VISIBLE : View.GONE);
        }
        leftCapsule.updateColors();
        rightCapsule.updateColors();
        if (doneCapsule != null) doneCapsule.updateColors();
    }

    // ---- #83 X7: mini story avatars to the left of the title ------------------------------------------------------

    @Nullable
    private IosStoriesMiniView storiesMini;
    private float storiesMiniFactor;

    public void setStoriesMini(@Nullable IosStoriesMiniView view) {
        if (storiesMini == view) return;
        if (storiesMini != null) removeView(storiesMini);
        storiesMini = view;
        if (view != null) {
            view.setAlpha(0f);
            addView(view, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        }
        requestLayout();
    }

    /** 0 — hidden (the stories row is open / disabled), 1 — fully shown next to the title. */
    public void setStoriesMiniFactor(float factor) {
        factor = Math.max(0f, Math.min(1f, factor));
        if (storiesMini == null || storiesMini.getCount() == 0) factor = 0f;
        if (Math.abs(storiesMiniFactor - factor) < 0.001f) return;
        storiesMiniFactor = factor;
        applyTitleOffset();
    }

    public float getStoriesMiniFactor() {
        return storiesMiniFactor;
    }

    /** Width taken by the right pill including its inset, for the title side margin / menu offset. */
    public int getRightOccupiedWidth() {
        int w = rightCapsule.getMeasuredWidth();
        if (w == 0) {
            w = dp(IosChatListMetrics.NAV_ICON_CELL * 3);
        }
        return w + dp(IosChatListMetrics.NAV_SIDE_INSET);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int fullW = MeasureSpec.getSize(widthMeasureSpec);
        final int fullH = MeasureSpec.getSize(heightMeasureSpec);
        final int h = dp(IosChatListMetrics.NAV_BUTTON_HEIGHT);
        final int hs = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY);
        final int ws = MeasureSpec.makeMeasureSpec(fullW, MeasureSpec.AT_MOST);
        leftCapsule.measure(ws, hs);
        rightCapsule.measure(ws, hs);
        doneCapsule.measure(ws, hs);
        if (holidayView != null) {
            // Measure full height (including status bar) so Halloween cobwebs & garlands draw from the very top edge without clipping
            holidayView.measure(MeasureSpec.makeMeasureSpec(fullW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(fullH, MeasureSpec.EXACTLY));
        }
        if (ghostBadge != null) {
            ghostBadge.measure(MeasureSpec.makeMeasureSpec(dp(16), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(16), MeasureSpec.EXACTLY));
            ghostBadge.setVisibility(org.telegram.ui.iosgram.IosgramGhost.any() ? View.VISIBLE : View.GONE);
        }
        if (storiesMini != null) {
            storiesMini.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        }
        setMeasuredDimension(fullW, fullH);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        final int additionalTop = actionBar.getOccupyStatusBar() ? AndroidUtilities.statusBarHeight : 0;
        final int h = dp(IosChatListMetrics.NAV_BUTTON_HEIGHT);
        final int y = additionalTop + (ActionBar.getCurrentActionBarHeight() - h) / 2;
        final int inset = dp(IosChatListMetrics.NAV_SIDE_INSET);
        int cutLeft = 0, cutRight = 0;
        if (android.os.Build.VERSION.SDK_INT >= 28 && getRootWindowInsets() != null && getRootWindowInsets().getDisplayCutout() != null) {
            // 32c UIB-65: respect camera cutout safe horizontal insets in landscape
            final android.view.DisplayCutout dc = getRootWindowInsets().getDisplayCutout();
            cutLeft = dc.getSafeInsetLeft();
            cutRight = dc.getSafeInsetRight();
        }
        final int insetL = inset + cutLeft;
        final int insetR = inset + cutRight;
        final int width = right - left;
        final int height = bottom - top;
        final int lw = leftCapsule.getMeasuredWidth();
        final int rw = rightCapsule.getMeasuredWidth();
        final int dw = doneCapsule.getMeasuredWidth();
        if (holidayView != null) {
            holidayView.layout(0, 0, width, height);
            final boolean rtlH = org.telegram.messenger.LocaleController.isRTL;
            final int leftEdge = rtlH ? (insetL + Math.max(rw, dw)) : (insetL + lw);
            final int rightEdge = rtlH ? (width - insetR - lw) : (width - insetR - Math.max(rw, dw));
            holidayView.setHeaderMetrics(additionalTop, leftEdge, rightEdge);
        }
        // 32c UIB-14: mirror Edit and Right capsules cleanly in RTL locales
        final boolean rtl = org.telegram.messenger.LocaleController.isRTL;
        if (rtl) {
            leftCapsule.layout(width - insetR - lw, y, width - insetR, y + h);
            rightCapsule.layout(insetL, y, insetL + rw, y + h);
            doneCapsule.layout(insetL, y, insetL + dw, y + h);
        } else {
            leftCapsule.layout(insetL, y, insetL + lw, y + h);
            rightCapsule.layout(width - insetR - rw, y, width - insetR, y + h);
            doneCapsule.layout(width - insetR - dw, y, width - insetR, y + h);
        }
        if (ghostBadge != null && ghostBadge.getVisibility() == View.VISIBLE) {
            final int gx = rtl ? (width - insetR - lw - dp(22)) : (insetL + lw + dp(6));
            final int gy = y + (h - dp(16)) / 2;
            ghostBadge.layout(gx, gy, gx + dp(16), gy + dp(16));
        }
        if (storiesMini != null) {
            final int mh = storiesMini.getMeasuredHeight();
            final int my = y + (h - mh) / 2;
            storiesMini.layout(0, my, storiesMini.getMeasuredWidth(), my + mh);
        }
        final int leftEdge = rtl ? (insetL + rw) : (insetL + lw);
        final int rightEdge = rtl ? (width - insetR - lw) : (width - insetR - rw);
        updateTitlePlacement(width, leftEdge, rightEdge);
    }

    @Nullable
    private View menuView;
    private int lastTitleRightMargin = -1;

    /** The ActionBar menu (passcode / downloads items): shifted to the left of the right pill. */
    public void setMenuView(@Nullable View menu) {
        menuView = menu;
        requestLayout();
    }

    /**
     * iOS centres the title on the screen; when it would collide with the capsules (narrow screens, long "Edit"
     * translations) it is moved to the centre of the free gap, and the ActionBar's available title width is limited to that gap.
     */
    private void updateTitlePlacement(int width, int leftEnd, int rightStart) {
        if (menuView != null) {
            menuView.setTranslationX(-(width - rightStart));
        }
        final int pad = dp(8);
        // ActionBar centred mode: sideInset = max(textLeft, menuWidth + dp(16) + titleRightMargin)
        final int sideInset = (leftEnd + (width - rightStart)) / 2 + pad;
        final int menuWidth = menuView != null ? menuView.getMeasuredWidth() : 0;
        final int trm = Math.max(0, sideInset - dp(16) - menuWidth);
        if (trm != lastTitleRightMargin) {
            lastTitleRightMargin = trm;
            actionBar.setTitleRightMargin(trm);
            post(actionBar::requestLayout);
        }
        lastLeftEnd = leftEnd;
        lastRightStart = rightStart;
        applyTitleOffset();
    }

    private int lastLeftEnd, lastRightStart;
    private View hookedTitle;
    private final View.OnLayoutChangeListener titleLayoutListener = (v, l, t, r, b, ol, ot, or, ob) -> applyTitleOffset();
    // #102: the state text («Соединение…» / «Обновление…» / «Чаты») and the spinner change without a new layout of the
    // title view (SimpleTextView only re-creates its text layout) — the offset was then the one of the previous text.
    // Re-checked before every frame; it only moves the title when the position really changed.
    private final android.view.ViewTreeObserver.OnPreDrawListener titlePreDraw = () -> {
        if (isShown() && getWindowVisibility() == View.VISIBLE && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
            applyTitleOffset();
        }
        return true;
    };

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(titlePreDraw);
    }

    @Override
    protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnPreDrawListener(titlePreDraw);
        super.onDetachedFromWindow();
    }

    /**
     * #77 R1: the title text is centred on the screen by its real drawn position — the ActionBar may lay the title view
     * out asymmetrically (the menu width with hidden proxy/downloads items, the right margin), so a fixed «0 offset»
     * left «чаты» shifted to the left. Re-applied whenever the title view itself is laid out again.
     */
    private void applyTitleOffset() {
        final int width = getWidth();
        if (width <= 0) return;
        final int leftEnd = lastLeftEnd, rightStart = lastRightStart;
        final int pad = dp(8);
        final org.telegram.ui.ActionBar.SimpleTextView title = actionBar.getTitleTextView();
        if (title != hookedTitle) {
            if (hookedTitle != null) hookedTitle.removeOnLayoutChangeListener(titleLayoutListener);
            hookedTitle = title;
            if (title != null) title.addOnLayoutChangeListener(titleLayoutListener);
        }
        if (title != null && title.getWidth() > 0) {
            final float textW = Math.min(title.getWidth(), title.getTextWidth());
            final float half = textW / 2f;
            float rightW = 0;
            try {
                if (title.getRightDrawable() != null && title.getRightDrawable().getAlpha() != 0) rightW = title.getRightDrawableWidth();
            } catch (Throwable ignore) {
            }
            final float miniGap = dp(6);
            final float lead = storiesMini != null && storiesMiniFactor > 0 ? (storiesMini.getContentWidth() + miniGap) * storiesMiniFactor : 0;
            float leftW = 0;
            try {
                if (title.getLeftDrawable() != null) leftW = title.getLeftDrawable().getIntrinsicWidth() + title.getDrawablePadding();
            } catch (Throwable ignore) {
            }
            final float before = lead + leftW;
            final float center = width / 2f - rightW / 2f + lead / 2f;
            float target = center;
            if (center - half - before < leftEnd + pad || center + half + rightW > rightStart - pad) {
                target = (leftEnd + rightStart) / 2f - rightW / 2f + before / 2f;
            }
            final float textLeftNoTranslation = title.getTextStartX() - title.getX() + title.getLeft() + leftW;
            final float offset = target - (textLeftNoTranslation + half);
            if (Math.abs(title.getTranslationX() - offset) > 0.5f) title.setTranslationX(offset);
            if (storiesMini != null) {
                final float f = storiesMiniFactor;
                if (Math.abs(storiesMini.getAlpha() - f) > 0.005f) storiesMini.setAlpha(f);
                final float sc = 0.6f + 0.4f * f;
                if (Math.abs(storiesMini.getScaleX() - sc) > 0.005f) {
                    storiesMini.setScaleX(sc);
                    storiesMini.setScaleY(sc);
                }
                final float px = storiesMini.getMeasuredWidth();
                final float py = storiesMini.getMeasuredHeight() / 2f;
                if (Math.abs(storiesMini.getPivotX() - px) > 0.5f) storiesMini.setPivotX(px);
                if (Math.abs(storiesMini.getPivotY() - py) > 0.5f) storiesMini.setPivotY(py);
                final float tx = target - half - leftW - miniGap - storiesMini.getContentWidth();
                if (Math.abs(storiesMini.getTranslationX() - tx) > 0.5f) storiesMini.setTranslationX(tx);
                final int vis = f > 0.01f ? View.VISIBLE : View.INVISIBLE;
                if (storiesMini.getVisibility() != vis) storiesMini.setVisibility(vis);
            }
            final View title2 = actionBar.getTitleTextView2();
            if (title2 != null && Math.abs(title2.getTranslationX() - offset) > 0.5f) {
                title2.setTranslationX(offset);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return false;
    }

    /**
     * A standalone glass text button (e.g. "Done" in the selection mode): 44 pt capsule, Medium 17 (Semibold if bold),
     * 12 pt insets, min width 44, colour panelControlColor.
     */
    public static View createTextButton(Context context, @Nullable BlurredBackgroundDrawableViewFactory glassFactory,
                                        @Nullable BlurredBackgroundColorProvider colorProvider, CharSequence text, boolean bold,
                                        @Nullable Runnable onClick) {
        final Capsule capsule = new Capsule(context, glassFactory, colorProvider);
        final TextView tv = new PressAlphaTextView(context);
        tv.setTypeface(bold ? IosFonts.semibold() : IosFonts.medium());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, IosChatListMetrics.NAV_TEXT_SIZE);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setIncludeFontPadding(false);
        tv.setText(text);
        tv.setPadding(dp(IosChatListMetrics.NAV_TEXT_INSET), 0, dp(IosChatListMetrics.NAV_TEXT_INSET), 0);
        tv.setMinWidth(dp(IosChatListMetrics.NAV_ICON_CELL));
        tv.setTextColor(IosColors.get(IosColorTokens.chat_inputPanel_panelControlColor));
        if (onClick != null) {
            tv.setOnClickListener(v -> onClick.run());
        }
        capsule.addView(tv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT));
        return capsule;
    }

    /** A horizontal glass capsule (radius h/2). */
    private static class Capsule extends LinearLayout {
        @Nullable
        private final BlurredBackgroundDrawable glass;

        Capsule(Context context, @Nullable BlurredBackgroundDrawableViewFactory factory, @Nullable BlurredBackgroundColorProvider provider) {
            super(context);
            setOrientation(HORIZONTAL);
            if (factory != null) {
                glass = factory.create(this, provider);
                glass.setRadius(dp(IosChatListMetrics.NAV_BUTTON_HEIGHT / 2f));
                glass.setPadding(0);
                setBackground(glass);
            } else {
                glass = null;
            }
        }

        void updateColors() {
            if (glass != null) {
                glass.updateColors();
            }
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (glass != null) {
                glass.setRadius(h / 2f);
            }
        }
    }

    /** NavigationButtonComponent: highlighted -> alpha 0.6. */
    private static class PressAlphaTextView extends TextView {
        PressAlphaTextView(Context context) {
            super(context);
        }

        @Override
        public void setPressed(boolean pressed) {
            super.setPressed(pressed);
            setAlpha(pressed ? 0.6f : 1f);
        }
    }

    private static class PressAlphaImageView extends ImageView {
        PressAlphaImageView(Context context) {
            super(context);
        }

        @Override
        public void setPressed(boolean pressed) {
            super.setPressed(pressed);
            setAlpha(pressed ? 0.6f : 1f);
        }
    }
}
