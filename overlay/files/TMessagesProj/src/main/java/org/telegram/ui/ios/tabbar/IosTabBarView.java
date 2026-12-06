package org.telegram.ui.ios.tabbar;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ios.IosMotion;

import java.util.ArrayList;

/**
 * Telegram-iOS 13.2 root tab bar (TabBarComponent + LiquidLensView legacy path + TabSelectionRecognizer), for the
 * Android main tabs.
 *
 * Geometry (points == dp):
 *  - portrait "system" layout: bar 62, items 54 tall at y 4, IosTabBarLayout.systemItemsLayout, centred, 21 from the
 *    sides and max(21, inset - 13) from the bottom (see IosTabBarLayout.systemBottomInset);
 *  - phone landscape: compact layout (bar 48, items 40, no titles); tablet landscape: regular layout (bar 64,
 *    items 56, max width 500);
 *  - optional search button: a glass circle as tall as the bar, 8 to the right of the tabs capsule.
 *
 * Lens (pre-iOS 26 path of LiquidLensView, the one that can be reproduced faithfully on Android):
 *  - a stretchable capsule (the selected item frame) tinted black 7.5% (light) / white 10% (dark);
 *  - regular items are masked OUT by the capsule, the selected-style copy of every item is masked IN by it;
 *  - touch down lifts the lens onto the touched item (spring 0.4s), the capsule grows by 2pt per side and the
 *    selected copies scale to 1.15; dragging moves the lens with the finger (immediately) and the item under the
 *    finger becomes the target; release selects it and the lens springs back onto the item frame (0.4s);
 *  - long press (cancelled after 10pt of movement) opens the item's context menu and cancels the selection gesture;
 *  - optional double tap (0.18s window).
 */
@SuppressLint("ViewConstructor")
public class IosTabBarView extends FrameLayout {

    /** iOSgram #68 H6.4: «✕» in the search field was held (the field is already cleared). */
    public interface OnClearHeld {
        void onClearHeld(String text);
    }

    private OnClearHeld onClearHeld;

    public void setOnClearHeld(OnClearHeld l) {
        onClearHeld = l;
    }

    public interface Delegate {
        /** Release on an item (it may already be the selected one: then the page scrolls to top). */
        void onTabSelected(Object id);

        default boolean hasDoubleTapAction(Object id) {
            return false;
        }

        default void onTabDoubleTapped(Object id) {
        }

        /** Long press; return false when the item has no context menu. */
        default boolean onTabLongPressed(Object id, View anchor) {
            return false;
        }

        default void onSearchClicked() {
        }

        /** Active search (NavigationSearchView.isActive): the query typed into the bar's search field. */
        default void onSearchQueryChanged(String query) {
        }

        /** Active search closed with the bar's close button (or programmatically via setSearchActive(false)). */
        default void onSearchDeactivated() {
        }
    }

    private final Delegate delegate;
    private final TabsContainer tabsView;
    private final SearchButton searchView;
    private final ArrayList<IosTabItemView> items = new ArrayList<>();
    private final int shadowPadding = AndroidUtilities.dp(8);

    private boolean hasSearch;

    // active search (TabBarComponent search.isActive / NavigationSearchView)
    private boolean searchActive;
    private float searchProgress;          // frames: spring 0.4s
    private float searchAlpha;             // field / items alpha: easeInOut 0.25s
    private ValueAnimator searchAnimator, searchAlphaAnimator;
    private final android.widget.EditText searchField;
    private final CloseButton closeView;
    private final android.widget.ImageView clearView;
    private boolean clearVisible;
    private float sideInsetPt = IosTabBarLayout.SYSTEM_SIDE_INSET;
    private float availableWidthPt;
    private boolean ignoreQuery;
    private boolean compact, wide;
    private boolean dark;
    private int colorUnselected = 0xFF000000, colorSelected = 0xFF0088FF;

    private Object selectedId;
    private Object overrideSelectedId;

    private IosTabBarLayout.Result layout;
    private float barHeightPt = IosTabBarLayout.SYSTEM_BAR_THICKNESS;

    // lens state, px in tabs-content coordinates (inside shadowPadding)
    private float lensX, lensW;
    private boolean lensInitialized;
    private float lift;                    // 0 .. 1
    private ValueAnimator lensAnimator, liftAnimator;

    // selection gesture
    private boolean gestureActive;
    private float gestureStart, gestureCurrent, gestureItemLength, gestureDownX, gestureDownY;
    private int gestureItem = -1;
    private boolean longPressFired;
    private Runnable longPressRunnable;
    private Runnable pendingUnlift;
    private long liftTimestamp;
    private Object pendingDoubleTapId;
    private Runnable pendingDoubleTapRunnable;

    private final Paint lensPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint maskInPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path maskPath = new android.graphics.Path();
    private final RectF blob = new RectF();

    public IosTabBarView(Context context, Delegate delegate) {
        super(context);
        this.delegate = delegate;
        setClipChildren(false);
        setClipToPadding(false);

        clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        clearPaint.setColor(0xFF000000);
        maskInPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        maskInPaint.setColor(0xFF000000);

        tabsView = new TabsContainer(context);
        addView(tabsView, new LayoutParams(0, 0));
        searchView = new SearchButton(context);
        searchView.setVisibility(GONE);
        searchView.setOnClickListener(v -> delegate.onSearchClicked());
        searchView.setContentDescription(org.telegram.messenger.LocaleController.getString(R.string.Search));
        addView(searchView, new LayoutParams(0, 0));

        // SearchBarNode(fieldStyle: .inlineNavigation, displayBackground: false): 17pt regular, clear fill
        searchField = new android.widget.EditText(context);
        searchField.setBackground(null);
        searchField.setPadding(0, 0, 0, 0);
        searchField.setSingleLine(true);
        searchField.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 17);
        searchField.setTypeface(org.telegram.ui.ios.IosFonts.system(17f, org.telegram.ui.ios.IosFonts.Weight.REGULAR));
        searchField.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
        searchField.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        searchField.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        searchField.setHint(org.telegram.messenger.LocaleController.getString(R.string.Search));
        searchField.setAlpha(0f);
        searchField.setVisibility(GONE);
        searchField.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable e) {
                updateClearButton(true);
                if (!ignoreQuery && searchActive) {
                    if (iosgramCmdPopup == null) {
                        iosgramCmdPopup = new org.telegram.ui.iosgram.IosgramSearchTags.CommandPopupController(searchField);
                    }
                    iosgramCmdPopup.onTextChanged(e); // 33e: «/» command suggestions
                    delegate.onSearchQueryChanged(e.toString());
                } else if (iosgramCmdPopup != null) {
                    iosgramCmdPopup.dismiss();
                }
            }
        });
        searchField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                AndroidUtilities.hideKeyboard(searchField);
                return true;
            }
            return false;
        });
        addView(searchField, new LayoutParams(0, 0));

        // SearchBarNode clearButton: "Components/Search Bar/Clear" tinted inputClear (= panelControlColor), 6pt from the
        // field's end, alpha 0 / scale 0.2 while the text is empty (0.3s spring)
        clearView = new android.widget.ImageView(context);
        clearView.setImageResource(R.drawable.ios_components_search_bar_clear);
        clearView.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        clearView.setAlpha(0f);
        clearView.setScaleX(0.2f);
        clearView.setScaleY(0.2f);
        clearView.setClickable(false);
        clearView.setVisibility(GONE);
        clearView.setLongClickable(false);
        clearView.setContentDescription(org.telegram.messenger.LocaleController.getString(R.string.ClearButton));
        clearView.setOnClickListener(v -> searchField.setText(""));
        // iOSgram #68 H6.4: holding «✕» clears like a tap, and also hands the text to the hidden-chats check
        clearView.setOnLongClickListener(v -> {
            final String text = searchField.getText() == null ? "" : searchField.getText().toString();
            searchField.setText("");
            if (onClearHeld != null) {
                onClearHeld.onClearHeld(text);
            }
            return true;
        });
        addView(clearView, new LayoutParams(0, 0));

        closeView = new CloseButton(context);
        closeView.setVisibility(GONE);
        closeView.setContentDescription(org.telegram.messenger.LocaleController.getString(R.string.Close));
        closeView.setOnClickListener(v -> {
            setSearchActive(false, true);
            delegate.onSearchDeactivated();
        });
        addView(closeView, new LayoutParams(0, 0));
        applySearchColors();
    }

    /* ================================================================ public API */

    public IosTabItemView addItem(Object id, CharSequence title, int lottieRes) {
        return addItem(id, title, lottieRes, 0);
    }

    /**
     * @param staticIconRes "Chat List/Tabs/Icon*" image shown while idle and when the system reduces motion
     *                      (TabBarController: the animation node is only used for the selected item).
     */
    public IosTabItemView addItem(Object id, CharSequence title, int lottieRes, int staticIconRes) {
        final IosTabItemView item = new IosTabItemView(getContext(), id);
        item.setTitle(title);
        final Drawable idleIcon = staticIconRes == 0 ? null : ContextCompat.getDrawable(getContext(), staticIconRes);
        if (staticIconRes != 0 && isReduceMotion()) {
            item.setStaticIcon(idleIcon);
        } else {
            item.setLottie(lottieRes, idleIcon);
        }
        item.setColors(colorUnselected, colorSelected, dark);
        // TalkBack path (touches never reach the items: the bar tracks the gesture itself)
        item.setOnClickListener(v -> {
            overrideSelectedId = id;
            delegate.onTabSelected(id);
            updateLens(true);
        });
        item.setOnLongClickListener(v -> delegate.onTabLongPressed(id, v));
        items.add(item);
        tabsView.addView(item);
        requestLayout();
        return item;
    }

    /**
     * TabBarComponent search.isActive: the search button turns into a field spanning the bar (background
     * width − 48 − 8, loupe ×0.8 at x 12, field from x 36), a 48pt glass close button appears on the right
     * (from scale 0.001), and the tabs collapse into a 48pt circle that leaves the screen to the left; non-selected
     * items fade (0.25s easeInOut). Frames use the selection spring (0.4s).
     */
    private org.telegram.ui.iosgram.IosgramSearchTags.CommandPopupController iosgramCmdPopup;

    public void setSearchActive(boolean active, boolean animated) {
        if (!active && iosgramCmdPopup != null) {
            iosgramCmdPopup.dismiss();
        }
        if (searchActive == active) return;
        searchActive = active;
        if (active) {
            cancelTabLongPress();
            gestureActive = false;
            closeView.setVisibility(VISIBLE);
            searchField.setVisibility(VISIBLE);
            clearView.setVisibility(VISIBLE);
            ignoreQuery = true;
            searchField.setText("");
            ignoreQuery = false;
            updateClearButton(false);
        } else {
            AndroidUtilities.hideKeyboard(searchField);
            searchField.clearFocus();
        }
        tabsView.setImportantForAccessibility(active ? IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        if (searchAnimator != null) searchAnimator.cancel();
        if (searchAlphaAnimator != null) searchAlphaAnimator.cancel();
        final float to = active ? 1f : 0f;
        if (!isAttachedToWindow() || getWindowVisibility() != VISIBLE) {
            animated = false; // #60 (29m, M5): an animator on a hidden bar is cancelled by the detach half-way
        }
        if (!animated) {
            searchProgress = to;
            searchAlpha = to;
            onSearchStateEnd();
            requestLayout();
            invalidateAll();
        } else {
            searchAnimator = ValueAnimator.ofFloat(searchProgress, to);
            searchAnimator.addUpdateListener(a -> {
                searchProgress = (float) a.getAnimatedValue();
                requestLayout();
                invalidateAll();
            });
            searchAnimator.setDuration(IosTabBarLayout.SELECTION_SPRING_MS);
            searchAnimator.setInterpolator(IosMotion.SPRING_LEGACY);
            searchAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (searchAnimator == animation) {
                        searchAnimator = null;
                        onSearchStateEnd();
                    }
                }
            });
            searchAnimator.start();
            searchAlphaAnimator = ValueAnimator.ofFloat(searchAlpha, to);
            searchAlphaAnimator.addUpdateListener(a -> {
                searchAlpha = (float) a.getAnimatedValue();
                applySearchAlpha();
            });
            searchAlphaAnimator.setDuration(250);
            searchAlphaAnimator.setInterpolator(IosMotion.EASE_IN_OUT);
            searchAlphaAnimator.start();
        }
        if (active) {
            searchField.requestFocus();
            AndroidUtilities.showKeyboard(searchField);
        }
    }

    public boolean isSearchActive() {
        return searchActive;
    }

    public android.widget.EditText getSearchField() {
        return searchField;
    }

    public View getCloseView() {
        return closeView;
    }

    public void setCloseBackground(Drawable d) {
        closeView.setBackground(d);
    }

    private void updateClearButton(boolean animated) {
        final boolean visible = searchActive && searchField.length() > 0;
        if (clearVisible == visible && animated) return;
        clearVisible = visible;
        clearView.setClickable(visible);
        clearView.setLongClickable(visible);
        clearView.animate().cancel();
        if (animated) {
            clearView.animate().alpha(visible ? 1f : 0f).scaleX(visible ? 1f : 0.2f).scaleY(visible ? 1f : 0.2f)
                .setDuration(300).setInterpolator(IosMotion.SPRING_LEGACY).start();
        } else {
            clearView.setAlpha(visible ? 1f : 0f);
            clearView.setScaleX(visible ? 1f : 0.2f);
            clearView.setScaleY(visible ? 1f : 0.2f);
        }
    }

    private void onSearchStateEnd() {
        if (!searchActive) {
            closeView.setVisibility(GONE);
            searchField.setVisibility(GONE);
            clearView.setVisibility(GONE);
        }
        applySearchAlpha();
    }

    private void applySearchAlpha() {
        searchField.setAlpha(searchAlpha);
        clearView.setTranslationX(0);
        for (IosTabItemView v : items) {
            final boolean sel = v.id.equals(overrideSelectedId != null ? overrideSelectedId : selectedId);
            // ItemComponent: titles and badges fade while search is active; non-selected items fade out entirely
            v.setContentAlpha(sel ? 1f : 1f - searchAlpha);
            v.setBadgeAlpha(1f - searchAlpha);
            v.setSearchFraction(searchAlpha);
        }
        tabsView.invalidate();
    }

    private void applySearchColors() {
        final int text = org.telegram.ui.ios.IosColors.get(org.telegram.ui.ios.IosColorTokens.chat_inputPanel_panelControlColor);
        final int hint = org.telegram.ui.ios.IosColors.get(org.telegram.ui.ios.IosColorTokens.chat_inputPanel_inputPlaceholderColor);
        final int accent = org.telegram.ui.ios.IosColors.get(org.telegram.ui.ios.IosColorTokens.chat_inputPanel_panelControlAccentColor);
        searchField.setTextColor(text);
        searchField.setHintTextColor(hint);
        searchField.setHighlightColor(androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 0x40));
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            final android.graphics.drawable.GradientDrawable cursor = new android.graphics.drawable.GradientDrawable();
            cursor.setColor(accent);
            cursor.setSize(AndroidUtilities.dp(2), AndroidUtilities.dp(22));
            searchField.setTextCursorDrawable(cursor);
        }
        closeView.setIconColor(text);
        clearView.setColorFilter(new PorterDuffColorFilter(text, PorterDuff.Mode.SRC_IN));
        searchView.setActiveIconColor(org.telegram.ui.ios.IosColors.get(org.telegram.ui.ios.IosColorTokens.rootController_navigationSearchBar_inputIconColor));
    }

    private void invalidateAll() {
        tabsView.invalidate();
        searchView.invalidate();
        closeView.invalidate();
    }

    /** Android equivalent of UIAccessibility.isReduceMotionEnabled: "Remove animations" (animator scale 0). */
    public static boolean isReduceMotion() {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            return !ValueAnimator.areAnimatorsEnabled();
        }
        try {
            return android.provider.Settings.Global.getFloat(org.telegram.messenger.ApplicationLoader.applicationContext.getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        } catch (Exception e) {
            return false;
        }
    }

    public IosTabItemView getItem(Object id) {
        for (IosTabItemView v : items) {
            if (v.id.equals(id)) return v;
        }
        return null;
    }

    public ArrayList<IosTabItemView> getItems() {
        return items;
    }

    /** iOSgram F6: the user's order of the items (ids not listed keep their relative order at the end). */
    public void setOrder(java.util.List<?> ids, boolean animated) {
        final ArrayList<IosTabItemView> sorted = new ArrayList<>();
        for (Object id : ids) {
            final IosTabItemView v = getItem(id);
            if (v != null && !sorted.contains(v)) sorted.add(v);
        }
        for (IosTabItemView v : items) {
            if (!sorted.contains(v)) sorted.add(v);
        }
        if (sorted.equals(items)) return;
        items.clear();
        items.addAll(sorted);
        for (IosTabItemView v : sorted) {
            tabsView.removeView(v);
        }
        for (IosTabItemView v : sorted) {
            tabsView.addView(v);
        }
        requestLayout();
        invalidateAll();
    }

    /** iOSgram F6: animates the next frame / visibility change of the items (0.4 s selection spring). */
    public void beginItemsTransition() {
        if (!isAttachedToWindow() || getWidth() <= 0 || searchActive || searchAnimator != null) return;
        final android.transition.TransitionSet set = new android.transition.TransitionSet();
        set.setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER);
        set.addTransition(new android.transition.ChangeBounds());
        set.addTransition(new android.transition.Fade());
        set.excludeTarget(searchField, true);
        set.excludeTarget(closeView, true);
        set.excludeTarget(clearView, true);
        set.setDuration(IosTabBarLayout.SELECTION_SPRING_MS);
        set.setInterpolator(IosMotion.SPRING_LEGACY);
        android.transition.TransitionManager.beginDelayedTransition(this, set);
    }

    public void setItemVisible(Object id, boolean visible) {
        final IosTabItemView v = getItem(id);
        if (v != null && (v.getVisibility() == VISIBLE) != visible) {
            v.setVisibility(visible ? VISIBLE : GONE);
            requestLayout();
        }
    }

    public void setSearchVisible(boolean visible) {
        if (hasSearch != visible) {
            if (isAttachedToWindow() && getWidth() > 0 && !searchActive && searchAnimator == null) {
                // #47: TabBarComponent animates the frames when the page's search button appears/disappears
                // (Calls has none) — the capsule used to snap to full width. Same 0.4s selection spring as iOS.
                final android.transition.TransitionSet set = new android.transition.TransitionSet();
                set.setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER);
                set.addTransition(new android.transition.ChangeBounds());
                set.addTransition(new android.transition.Fade());
                set.excludeTarget(searchField, true);
                set.excludeTarget(closeView, true);
                set.excludeTarget(clearView, true);
                set.setDuration(IosTabBarLayout.SELECTION_SPRING_MS);
                set.setInterpolator(IosMotion.SPRING_LEGACY);
                android.transition.TransitionManager.beginDelayedTransition(this, set);
            }
            hasSearch = visible;
            searchView.setVisibility(visible ? VISIBLE : GONE);
            requestLayout();
            invalidateAll();
        }
    }

    public View getTabsView() {
        return tabsView;
    }

    public View getSearchView() {
        return searchView;
    }

    public int getShadowPadding() {
        return shadowPadding;
    }

    /** Height of the glass capsule in px (62 portrait, 48 compact, 64 regular). */
    public int getBarHeight() {
        return AndroidUtilities.dp(barHeightPt);
    }

    public void setTabsBackground(Drawable d) {
        tabsView.setBackground(d);
    }

    public void setSearchBackground(Drawable d) {
        searchView.setBackground(d);
    }

    public void setColors(int unselected, int selected, boolean dark) {
        this.colorUnselected = unselected;
        this.colorSelected = selected;
        this.dark = dark;
        // LiquidLensView legacySelectionView tint
        lensPaint.setColor(dark ? 0x1AFFFFFF : 0x13000000);
        for (IosTabItemView v : items) {
            v.setColors(unselected, selected, dark);
        }
        searchView.applyColor(unselected);
        applySearchColors();
        tabsView.invalidate();
    }

    public void setSelected(Object id, boolean animated) {
        final boolean changed = selectedId == null || !selectedId.equals(id);
        selectedId = id;
        overrideSelectedId = null;
        for (IosTabItemView v : items) {
            v.setSelected(v.id.equals(id));
        }
        if (changed && animated) {
            final IosTabItemView v = getItem(id);
            if (v != null) {
                v.playSelectionAnimation();
            }
        }
        // #76 Q5: a repeated select of the same tab must not restart (and so jerk) a running slide
        if (!gestureActive && (changed || lensAnimator == null || !lensAnimator.isRunning())) {
            updateLens(animated && lensInitialized);
        }
    }

    public Object getSelectedId() {
        return selectedId;
    }

    /* ================================================================ layout */

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec);
        final android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        final boolean landscape = dm.widthPixels > dm.heightPixels;
        compact = landscape && !AndroidUtilities.isTablet();
        wide = landscape && AndroidUtilities.isTablet() && width / AndroidUtilities.density >= 568f;
        barHeightPt = compact ? IosTabBarLayout.COMPACT_ITEM_THICKNESS + IosTabBarLayout.INNER_INSET * 2
                : wide ? IosTabBarLayout.BAR_THICKNESS : IosTabBarLayout.SYSTEM_BAR_THICKNESS;

        final int height = AndroidUtilities.dp(barHeightPt) + shadowPadding * 2;
        computeLayout(width);

        final float d = AndroidUtilities.density;
        final int tabsW = Math.round(layout.width * d) + shadowPadding * 2;
        tabsView.measure(MeasureSpec.makeMeasureSpec(tabsW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        if (hasSearch) {
            final int s = AndroidUtilities.dp(barHeightPt) + shadowPadding * 2;
            searchView.measure(MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY));
        }
        final int c = AndroidUtilities.dp(SEARCH_ACTIVE_HEIGHT) + shadowPadding * 2;
        closeView.measure(MeasureSpec.makeMeasureSpec(c, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(c, MeasureSpec.EXACTLY));
        searchField.measure(MeasureSpec.makeMeasureSpec(Math.max(0, width), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(SEARCH_ACTIVE_HEIGHT), MeasureSpec.EXACTLY));
        setMeasuredDimension(width, height);
    }

    private ArrayList<IosTabItemView> visibleItems() {
        final ArrayList<IosTabItemView> r = new ArrayList<>();
        for (IosTabItemView v : items) {
            if (v.getVisibility() != GONE) r.add(v);
        }
        return r;
    }

    private void computeLayout(int widthPx) {
        final float d = AndroidUtilities.density;
        final ArrayList<IosTabItemView> visible = visibleItems();
        final float[] titleWidths = new float[visible.size()];
        for (int i = 0; i < visible.size(); i++) {
            titleWidths[i] = visible.get(i).measureTitleWidth();
        }
        final boolean system = !compact && !wide;
        final float sideInset = system ? IosTabBarLayout.SYSTEM_SIDE_INSET : 12f;
        float available = widthPx / d - sideInset * 2f;
        if (!system) {
            available = Math.min(IosTabBarLayout.MAX_WIDTH_NON_SYSTEM, available);
        }
        sideInsetPt = sideInset;
        availableWidthPt = available;
        float availableLength = available;
        if (hasSearch) {
            availableLength -= barHeightPt + IosTabBarLayout.SEARCH_GAP;
        }
        if (system) {
            layout = IosTabBarLayout.systemItemsLayout(titleWidths, availableLength, hasSearch, d);
        } else {
            final float[] unbound = new float[titleWidths.length];
            for (int i = 0; i < unbound.length; i++) unbound[i] = titleWidths[i] + 20f;
            layout = IosTabBarLayout.itemsLayout(compact, unbound, availableLength, d);
        }
    }

    /** NavigationSearchView active height and close button size. */
    private static final float SEARCH_ACTIVE_HEIGHT = 48f;

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        final int width = r - l;
        final int height = b - t;
        final float d = AndroidUtilities.density;
        final float p = searchProgress;
        final int sp = shadowPadding;
        final int barH = AndroidUtilities.dp(barHeightPt);
        final int activeH = AndroidUtilities.dp(SEARCH_ACTIVE_HEIGHT);
        final int tabsContentW = Math.round(layout.width * d);
        final int searchW = hasSearch ? AndroidUtilities.dp(barHeightPt + IosTabBarLayout.SEARCH_GAP) : 0;
        final int total = tabsContentW + searchW;
        // UIKit rounds the centred bar to pixels half away from zero.
        final int left = Math.round((width - total) / 2f);
        final int availW = Math.round(availableWidthPt * d);
        final int availLeft = Math.round((width - availW) / 2f);

        // tabs: capsule -> 48pt circle at x = -outerInset - 48 (just off the left edge), bottom-aligned
        final int tx = lerpI(left, -activeH, p);
        final int tw = lerpI(tabsContentW, activeH, p);
        final int th = lerpI(barH, activeH, p);
        final int ty = sp + barH - th;
        tabsView.setActiveProgress(p, th);
        if (tabsView.getMeasuredWidth() != tw + sp * 2 || tabsView.getMeasuredHeight() != th + sp * 2) {
            tabsView.measure(MeasureSpec.makeMeasureSpec(tw + sp * 2, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(th + sp * 2, MeasureSpec.EXACTLY));
        }
        tabsView.layout(tx - sp, ty - sp, tx + tw + sp, ty + th + sp);
        setCapsuleRadius(tabsView, th / 2f);

        if (hasSearch) {
            // search: square of the bar height at the end of the tabs -> background (available − 48 − 8) x 48
            final int sx = lerpI(left + tabsContentW + AndroidUtilities.dp(IosTabBarLayout.SEARCH_GAP), availLeft, p);
            final int sw = lerpI(barH, availW - activeH - AndroidUtilities.dp(IosTabBarLayout.SEARCH_GAP), p);
            final int sh = lerpI(barH, activeH, p);
            final int sy = sp + barH - sh;
            if (searchView.getMeasuredWidth() != sw + sp * 2 || searchView.getMeasuredHeight() != sh + sp * 2) {
                searchView.measure(MeasureSpec.makeMeasureSpec(sw + sp * 2, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(sh + sp * 2, MeasureSpec.EXACTLY));
            }
            searchView.layout(sx - sp, sy - sp, sx + sw + sp, sy + sh + sp);
            setCapsuleRadius(searchView, sh / 2f);
            searchView.setActiveProgress(p);

            // SearchBarNode: x 36 .. background width − 4; its text field leaves 27pt for the clear button
            final int fx = sx + AndroidUtilities.dp(36);
            final int nodeW = Math.max(0, sw - AndroidUtilities.dp(36 + 4));
            final int fw = Math.max(0, nodeW - AndroidUtilities.dp(27));
            searchField.measure(MeasureSpec.makeMeasureSpec(fw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(sh, MeasureSpec.EXACTLY));
            searchField.layout(fx, sy, fx + fw, sy + sh);
            final int clearS = AndroidUtilities.dp(24);
            final int clx = fx + nodeW - AndroidUtilities.dp(6) - clearS;
            final int cly = sy + (sh - clearS) / 2;
            clearView.measure(MeasureSpec.makeMeasureSpec(clearS, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(clearS, MeasureSpec.EXACTLY));
            clearView.layout(clx, cly, clx + clearS, cly + clearS);

            // close: from the centre of the search button (scale 0.001) to (available − 48, 48 x 48)
            final int cx0 = sx + sw / 2 - activeH / 2;
            final int cxActive = availLeft + availW - activeH;
            final int cx = searchActive || p > 0 ? lerpI(left + tabsContentW + AndroidUtilities.dp(IosTabBarLayout.SEARCH_GAP) + (barH - activeH) / 2, cxActive, p) : cx0;
            final int cy = sp + barH - activeH;
            closeView.layout(cx - sp, cy - sp, cx + activeH + sp, cy + activeH + sp);
            final float sc = Math.max(0.001f, p);
            closeView.setScaleX(sc);
            closeView.setScaleY(sc);
        }
        // #76 Q5: a layout pass in the middle of a tab switch (badge, title, insets) snapped the lens to the target —
        // the pill «jumped». Re-target only when the target really moved; keep a running slide going.
        final float[] tl = targetLens();
        if (tl == null || !lensInitialized) {
            updateLens(false);
        } else {
            final float tx2 = tl[0] * d, tw2 = tl[1] * d;
            if (lensAnimator != null && lensAnimator.isRunning()) {
                if (Math.abs(tx2 - lensAnimToX) > 1 || Math.abs(tw2 - lensAnimToW) > 1) updateLens(true);
            } else if (Math.abs(tx2 - lensX) > 1 || Math.abs(tw2 - lensW) > 1) {
                updateLens(false);
            }
        }
    }

    private float lensAnimToX, lensAnimToW;
    private boolean gestureDragged;

    /** Glass backgrounds follow the animated frames: cornerRadius = height / 2 every frame. */
    private static void setCapsuleRadius(View v, float radius) {
        final Drawable bg = v.getBackground();
        if (bg instanceof org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable) {
            ((org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable) bg).setRadius(radius);
        }
    }

    private static int lerpI(int a, int b, float p) {
        return Math.round(a + (b - a) * p);
    }

    /* ================================================================ lens */

    private int indexOf(Object id) {
        final ArrayList<IosTabItemView> visible = visibleItems();
        for (int i = 0; i < visible.size(); i++) {
            if (visible.get(i).id.equals(id)) return i;
        }
        return -1;
    }

    /** Target lens (origin, length) in pt, from tabBarLensSelectionFrame. */
    private float[] targetLens() {
        final Object effectiveId = overrideSelectedId != null ? overrideSelectedId : selectedId;
        final int idx = indexOf(effectiveId);
        // #78 S8: a plain tap no longer moves the lens on touch-down — the slide ran under the finger (and was mostly
        // over before the finger lifted), so the switch looked instant. The lens follows the finger only once it drags.
        if (gestureActive && gestureDragged) {
            return IosTabBarLayout.lensSelectionFrame(layout.width, 0, 0, 0, false, gestureCurrent, gestureItemLength);
        }
        if (idx >= 0) {
            return IosTabBarLayout.lensSelectionFrame(layout.width, layout.x[idx], layout.w[idx], layout.h[idx], true, Float.NaN, 0);
        }
        return null;
    }

    private void updateLens(boolean animated) {
        if (layout == null) return;
        final float[] t = targetLens();
        if (t == null) {
            lensW = 0;
            tabsView.invalidate();
            return;
        }
        final float d = AndroidUtilities.density;
        final float toX = t[0] * d, toW = t[1] * d;
        if (lensAnimator != null) {
            lensAnimator.cancel();
            lensAnimator = null;
        }
        if (!animated || !lensInitialized) {
            lensX = toX;
            lensW = toW;
            lensInitialized = true;
            tabsView.invalidate();
            return;
        }
        final float fromX = lensX, fromW = lensW;
        lensAnimToX = toX;
        lensAnimToW = toW;
        // #77 R1: the slide runs on its own clock with the frame step capped at 24 ms. A tab switch builds the new page
        // in the same frame (first open of a tab can take 200–500 ms); a plain ValueAnimator then jumped straight to
        // its end — «the pill switched with no animation».
        final long duration = IosTabBarLayout.SELECTION_SPRING_MS;
        final ValueAnimator anim = ValueAnimator.ofFloat(0, 1);
        final long[] clock = {-1, 0}; // last frame time, accumulated ms
        final boolean[] done = {false};
        anim.addUpdateListener(a -> {
            final long now = android.os.SystemClock.uptimeMillis();
            if (clock[0] < 0) {
                clock[0] = now;
            } else {
                clock[1] += Math.min(24, Math.max(0, now - clock[0]));
                clock[0] = now;
            }
            final float raw = Math.min(1f, clock[1] / (float) duration);
            final float p = IosMotion.SPRING_LEGACY.getInterpolation(raw);
            lensX = AndroidUtilities.lerp(fromX, lensAnimToX, p); // #78 S8: the target may move (drag)
            lensW = AndroidUtilities.lerp(fromW, lensAnimToW, p);
            tabsView.invalidate();
            if (raw >= 1f && !done[0]) {
                // end() runs this listener once more (with the final fraction) — the flag stops the re-entry
                done[0] = true;
                a.end();
            }
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(android.animation.Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (!cancelled) { // also covers «animations off» (duration scale 0)
                    lensX = lensAnimToX;
                    lensW = lensAnimToW;
                    tabsView.invalidate();
                }
            }
        });
        anim.setDuration(duration * 20);
        anim.setInterpolator(new android.view.animation.LinearInterpolator());
        lensAnimator = anim;
        anim.start();
    }

    /**
     * LiquidLensView (iOS 26 UIKit lens): a lens stays lifted for at least lensHangTime (0.22 s × animation factor)
     * so that a quick tap still shows the lift. The pre-26 legacy blob unlifts at once; on Android the hang time
     * follows the glass tier that stands in for iOS 26 (AGSL refraction, API 33+).
     */
    private void unliftAfterHang() {
        cancelPendingUnlift();
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            float factor = 1f;
            try {
                factor = android.provider.Settings.Global.getFloat(getContext().getContentResolver(), android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            } catch (Exception ignore) {
            }
            final long remaining = liftTimestamp + (long) (IosTabBarLayout.LENS_HANG_TIME_MS * factor) - android.os.SystemClock.uptimeMillis();
            if (remaining > 0) {
                pendingUnlift = () -> {
                    pendingUnlift = null;
                    if (!gestureActive) {
                        animateLift(false);
                    }
                };
                postDelayed(pendingUnlift, remaining);
                return;
            }
        }
        animateLift(false);
    }

    private void cancelPendingUnlift() {
        if (pendingUnlift != null) {
            removeCallbacks(pendingUnlift);
            pendingUnlift = null;
        }
    }

    private void animateLift(boolean lifted) {
        if (lifted) {
            cancelPendingUnlift();
            if (lift == 0f || liftAnimator == null) {
                liftTimestamp = android.os.SystemClock.uptimeMillis();
            }
        }
        if (liftAnimator != null) {
            liftAnimator.cancel();
        }
        final float from = lift, to = lifted ? 1f : 0f;
        if (from == to) return;
        liftAnimator = ValueAnimator.ofFloat(from, to);
        liftAnimator.addUpdateListener(a -> {
            lift = (float) a.getAnimatedValue();
            tabsView.invalidate();
        });
        liftAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                liftAnimator = null;
            }
        });
        liftAnimator.setDuration(IosTabBarLayout.SELECTION_SPRING_MS);
        liftAnimator.setInterpolator(IosMotion.SPRING_LEGACY);
        liftAnimator.start();
    }

    /** Legacy blob = lens selection frame inset by the inner inset; +2pt per side when lifted. */
    private void computeBlob(RectF out) {
        final float d = AndroidUtilities.density;
        final float inset = IosTabBarLayout.INNER_INSET * d;
        final float grow = IosTabBarLayout.LEGACY_LIFT_GROWTH * d * lift;
        out.set(lensX + inset - grow, inset - grow, lensX + lensW - inset + grow, barHeightPt * d - inset + grow);
        out.offset(shadowPadding, shadowPadding);
    }

    /* ================================================================ gesture */

    private boolean onTabsTouch(MotionEvent e) {
        if (layout == null || layout.count() == 0) return false;
        final float d = AndroidUtilities.density;
        final float xPt = (e.getX() - shadowPadding) / d;
        final float yPt = (e.getY() - shadowPadding) / d;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                final int idx = IosTabBarLayout.itemIndexAt(xPt, Math.max(layout.y[0], Math.min(yPt, layout.y[0] + layout.h[0] - 0.01f)), layout);
                if (idx < 0) return false;
                final IosTabItemView item = visibleItems().get(idx);
                if (pendingDoubleTapId != null && !pendingDoubleTapId.equals(item.id)) {
                    cancelPendingDoubleTap();
                }
                gestureActive = true;
                gestureItem = idx;
                gestureStart = layout.x[idx] - IosTabBarLayout.INNER_INSET;
                gestureCurrent = gestureStart;
                gestureItemLength = layout.w[idx];
                gestureDownX = e.getX();
                gestureDownY = e.getY();
                gestureDragged = false;
                longPressFired = false;
                tabsView.getParent().requestDisallowInterceptTouchEvent(true);
                updateLens(true);
                animateLift(true);
                scheduleLongPress(item);
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (!gestureActive) return false;
                final float dist = (float) Math.hypot(e.getX() - gestureDownX, e.getY() - gestureDownY);
                if (dist > AndroidUtilities.dp(IosTabBarLayout.CONTEXT_CANCEL_DISTANCE)) {
                    cancelTabLongPress();
                }
                if (!gestureDragged && Math.abs(e.getX() - gestureDownX) > AndroidUtilities.dp(10)) {
                    gestureDragged = true;
                    gestureCurrent = gestureStart + (e.getX() - gestureDownX) / d;
                    gestureItem = IosTabBarLayout.itemIndexAt(xPt, layout.y[0] + 1, layout);
                    updateLens(true); // from the selected tab to the finger
                    return true;
                }
                gestureCurrent = gestureStart + (e.getX() - gestureDownX) / d;
                gestureItem = IosTabBarLayout.itemIndexAt(xPt, layout.y[0] + 1, layout);
                if (gestureDragged) {
                    if (lensAnimator != null && lensAnimator.isRunning()) {
                        final float[] tl = targetLens();
                        if (tl != null) {
                            lensAnimToX = tl[0] * d;
                            lensAnimToW = tl[1] * d;
                        }
                    } else {
                        updateLens(false);
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                cancelTabLongPress();
                if (!gestureActive) return false;
                gestureActive = false;
                final boolean ended = e.getActionMasked() == MotionEvent.ACTION_UP && !longPressFired;
                if (ended && gestureItem >= 0 && gestureItem < visibleItems().size()) {
                    onGestureEnded(visibleItems().get(gestureItem));
                }
                unliftAfterHang();
                updateLens(true);
                return true;
            }
        }
        return gestureActive;
    }

    private void onGestureEnded(IosTabItemView item) {
        final Object id = item.id;
        if (pendingDoubleTapId != null) {
            final boolean same = pendingDoubleTapId.equals(id);
            cancelPendingDoubleTap();
            if (same) {
                delegate.onTabDoubleTapped(id);
                return;
            }
        }
        overrideSelectedId = id;
        if (delegate.hasDoubleTapAction(id)) {
            pendingDoubleTapId = id;
            pendingDoubleTapRunnable = () -> {
                pendingDoubleTapId = null;
                pendingDoubleTapRunnable = null;
            };
            postDelayed(pendingDoubleTapRunnable, IosTabBarLayout.DOUBLE_TAP_MS);
        }
        delegate.onTabSelected(id);
    }

    private void cancelPendingDoubleTap() {
        if (pendingDoubleTapRunnable != null) {
            removeCallbacks(pendingDoubleTapRunnable);
        }
        pendingDoubleTapId = null;
        pendingDoubleTapRunnable = null;
    }

    private void scheduleLongPress(IosTabItemView item) {
        cancelTabLongPress();
        longPressRunnable = () -> {
            longPressRunnable = null;
            if (!gestureActive) return;
            // ContextGesture activated: the tab selection recognizer is cancelled.
            if (delegate.onTabLongPressed(item.id, item)) {
                longPressFired = true;
                gestureActive = false;
                try {
                    item.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                } catch (Exception ignore) {
                }
                animateLift(false);
                updateLens(true);
            }
        };
        postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout());
    }

    private void cancelTabLongPress() {
        if (longPressRunnable != null) {
            removeCallbacks(longPressRunnable);
            longPressRunnable = null;
        }
    }

    /* ================================================================ children */

    private class TabsContainer extends FrameLayout {

        private float activeProgress;
        private int activeHeight;

        void setActiveProgress(float p, int contentHeight) {
            activeProgress = p;
            activeHeight = contentHeight;
        }

        TabsContainer(Context context) {
            super(context);
            setWillNotDraw(false);
            setClipChildren(false);
            setClipToPadding(false);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec));
            if (layout == null) return;
            final float d = AndroidUtilities.density;
            final ArrayList<IosTabItemView> visible = visibleItems();
            for (int i = 0; i < visible.size() && i < layout.count(); i++) {
                visible.get(i).measure(
                    MeasureSpec.makeMeasureSpec(Math.round(layout.w[i] * d), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.round(layout.h[i] * d), MeasureSpec.EXACTLY));
            }
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            if (layout == null) return;
            final float d = AndroidUtilities.density;
            final ArrayList<IosTabItemView> visible = visibleItems();
            final Object effectiveId = overrideSelectedId != null ? overrideSelectedId : selectedId;
            final int collapsed = AndroidUtilities.dp(SEARCH_ACTIVE_HEIGHT);
            for (int i = 0; i < visible.size() && i < layout.count(); i++) {
                final IosTabItemView v = visible.get(i);
                int x = shadowPadding + Math.round(layout.x[i] * d);
                // search active: the selected item is centred in the 48pt circle, items keep their y (the
                // container shrinks from the top, as the iOS contextGestureContainerView frame does)
                if (activeProgress > 0 && v.id.equals(effectiveId)) {
                    x = lerpI(x, shadowPadding + (collapsed - v.getMeasuredWidth()) / 2, activeProgress);
                }
                final int y = shadowPadding + Math.round(layout.y[i] * d);
                v.setShowsTitle(!compact);
                v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
            }
        }

        @Override
        protected void dispatchDraw(@NonNull Canvas canvas) {
            final boolean hasLens = lensW > 0 && lensInitialized;
            if (!hasLens) {
                super.dispatchDraw(canvas);
                return;
            }
            computeBlob(blob);
            if (activeProgress > 0) {
                // isLensCollapsed: the lens becomes the 48pt circle itself
                final float c = AndroidUtilities.dp(SEARCH_ACTIVE_HEIGHT);
                final float p = activeProgress;
                blob.set(AndroidUtilities.lerp(blob.left, shadowPadding, p), AndroidUtilities.lerp(blob.top, shadowPadding, p),
                    AndroidUtilities.lerp(blob.right, shadowPadding + c, p), AndroidUtilities.lerp(blob.bottom, shadowPadding + Math.min(c, getHeight() - shadowPadding * 2), p));
            }
            // generateStretchableFilledCircleImage(diameter: lensFrame.height): the cap radius stays half of the
            // un-lifted lens height when the frame grows by 2pt per side (hard anti-aliased edge, no feathering)
            final float grow = IosTabBarLayout.LEGACY_LIFT_GROWTH * AndroidUtilities.density * lift * (1f - activeProgress);
            final float r = Math.max(0f, blob.height() / 2f - grow);

            // legacySelectionView: the tinted capsule, under the content; alpha 0 while collapsed (search active)
            if (searchAlpha < 1f) {
                final int baseAlpha = lensPaint.getAlpha();
                lensPaint.setAlpha(Math.round(baseAlpha * (1f - searchAlpha)));
                canvas.drawRoundRect(blob, r, r, lensPaint);
                lensPaint.setAlpha(baseAlpha);
            }

            final float scale = AndroidUtilities.lerp(1f, IosTabBarLayout.LIFTED_CONTENT_SCALE, lift);
            int sc;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                // #85 P2: no offscreen layers — the capsule is an analytic rounded-rect clip (out for the regular
                // content, in for the selected copies); two full-size saveLayer()s per frame made the lens / page swipe heavy
                maskPath.rewind();
                maskPath.setFillType(android.graphics.Path.FillType.WINDING);
                maskPath.addRoundRect(blob, r, r, android.graphics.Path.Direction.CW);
                sc = canvas.save();
                canvas.clipOutPath(maskPath);
                super.dispatchDraw(canvas);
                canvas.restoreToCount(sc);

                sc = canvas.save();
                canvas.clipPath(maskPath);
                final Object lensTarget = overrideSelectedId != null ? overrideSelectedId : selectedId;
                for (int i = 0; i < getChildCount(); i++) {
                    final View child = getChildAt(i);
                    if (!(child instanceof IosTabItemView) || child.getVisibility() != VISIBLE) continue;
                    if (child.getRight() < blob.left - child.getWidth() || child.getLeft() > blob.right + child.getWidth()) continue;
                    final IosTabItemView item = (IosTabItemView) child;
                    final boolean accent = gestureActive || lensTarget == null || lensTarget.equals(item.id);
                    canvas.save();
                    canvas.translate(child.getLeft(), child.getTop());
                    canvas.scale(scale, scale, child.getWidth() / 2f, child.getHeight() / 2f);
                    item.drawContent(canvas, accent);
                    canvas.restore();
                }
                canvas.restoreToCount(sc);
                return;
            }

            // regular content, masked out by the blob
            sc = canvas.saveLayer(0, 0, getWidth(), getHeight(), null);
            super.dispatchDraw(canvas);
            canvas.drawRoundRect(blob, r, r, clearPaint);
            canvas.restoreToCount(sc);

            // selected-style copies of every item, masked in by the blob, scaled while lifted
            sc = canvas.saveLayer(blob.left - r, 0, blob.right + r, getHeight(), null);
            // #52: while the lens springs to a tapped tab it passes over the others — only the target gets the accent,
            // the rest stay in the normal colour under the lens (the user saw the accent «leak» onto neighbours).
            // While the finger drags the lens, every item under it is highlighted, as on iOS.
            final Object lensTarget = overrideSelectedId != null ? overrideSelectedId : selectedId;
            for (int i = 0; i < getChildCount(); i++) {
                final View child = getChildAt(i);
                if (!(child instanceof IosTabItemView) || child.getVisibility() != VISIBLE) continue;
                if (child.getRight() < blob.left - child.getWidth() || child.getLeft() > blob.right + child.getWidth()) continue;
                final IosTabItemView item = (IosTabItemView) child;
                final boolean accent = gestureActive || lensTarget == null || lensTarget.equals(item.id);
                canvas.save();
                canvas.translate(child.getLeft(), child.getTop());
                canvas.scale(scale, scale, child.getWidth() / 2f, child.getHeight() / 2f);
                item.drawContent(canvas, accent);
                canvas.restore();
            }
            // DST_IN действует только под самой фигурой, поэтому вне капсулы (в пределах слоя ±r) копии оставались
            // видны — синие хвосты подписей соседних вкладок. Стираем всё ВНЕ капсулы инверсным путём.
            maskPath.rewind();
            maskPath.addRoundRect(blob, r, r, android.graphics.Path.Direction.CW);
            maskPath.setFillType(android.graphics.Path.FillType.INVERSE_WINDING);
            canvas.drawPath(maskPath, clearPaint);
            canvas.restoreToCount(sc);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return onTabsTouch(event) || super.onTouchEvent(event);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            return true; // items are drawn, not touched: the bar tracks the gesture itself (TabSelectionRecognizer)
        }
    }

    /** NavigationSearchView: glass button / field background with the Navigation/Search icon. */
    private class SearchButton extends View {
        private Drawable icon;
        private int idleColor = 0xFF000000, activeColor = 0xFF8E8E93;
        private float progress;

        SearchButton(Context context) {
            super(context);
            icon = ContextCompat.getDrawable(context, R.drawable.ios_navigation_search);
            if (icon != null) icon = icon.mutate();
        }

        void applyColor(int color) {
            idleColor = color;
            invalidate();
        }

        void setActiveIconColor(int color) {
            activeColor = color;
            invalidate();
        }

        void setActiveProgress(float p) {
            progress = p;
            invalidate();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            // active: the field takes the taps; the background itself does nothing
            return !searchActive && super.onTouchEvent(event);
        }

        private int cachedIconTint;
        private PorterDuffColorFilter cachedIconFilter;

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            if (icon == null) return;
            final int sp = shadowPadding;
            final float h = getHeight() - sp * 2;
            final float w = getWidth() - sp * 2;
            // idle: 30pt centred; active: ×0.8 at x 12, centred vertically (tint: unselected -> inputIconColor)
            final float size = AndroidUtilities.dpf2(AndroidUtilities.lerp(30f, 30f * 0.8f, progress));
            final float idleX = (float) Math.floor((w - AndroidUtilities.dpf2(30f)) / 2f);
            final float x = AndroidUtilities.lerp(idleX, AndroidUtilities.dpf2(12f), progress);
            final float y = (float) Math.floor((h - size) / 2f);
            final int tint = androidx.core.graphics.ColorUtils.blendARGB(idleColor, activeColor, progress);
            if (cachedIconFilter == null || tint != cachedIconTint) {
                cachedIconTint = tint;
                cachedIconFilter = new PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN);
            }
            icon.setColorFilter(cachedIconFilter);
            icon.setBounds(Math.round(sp + x), Math.round(sp + y), Math.round(sp + x + size), Math.round(sp + y + size));
            icon.draw(canvas);
        }
    }

    /** NavigationSearchView close button: 48pt glass circle with a 40pt cross (2pt round strokes, inset 12). */
    private class CloseButton extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        CloseButton(Context context) {
            super(context);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(AndroidUtilities.dpf2(2f));
        }

        void setIconColor(int color) {
            paint.setColor(color);
            invalidate();
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final float cx = getWidth() / 2f, cy = getHeight() / 2f;
            final float half = AndroidUtilities.dpf2(20f - 12f);
            canvas.drawLine(cx - half, cy - half, cx + half, cy + half, paint);
            canvas.drawLine(cx + half, cy - half, cx - half, cy + half, paint);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelTabLongPress();
        cancelPendingDoubleTap();
        cancelPendingUnlift();
        if (lensAnimator != null) {
            // #78 S8: a detach in the middle of a slide (page switch) left the lens to be snapped by the next layout
            lensAnimator.cancel();
            lensX = lensAnimToX;
            lensW = lensAnimToW;
        }
        if (liftAnimator != null) liftAnimator.cancel();
        if (searchAnimator != null) searchAnimator.cancel();
        if (searchAlphaAnimator != null) searchAlphaAnimator.cancel();
        settleSearchState();
    }

    /**
     * #60 (29m, M5): opening a search result pushes a screen over the tabs — the chat list closes its search while this
     * view is being detached, the detach cancelled the collapse animator half-way and left the bar with the wide search
     * capsule, no field, no ✕ and no tabs, while searchActive was already false («back» then left the app). Any cancelled
     * search transition now lands on its final state.
     */
    private void settleSearchState() {
        searchAnimator = null;
        searchAlphaAnimator = null;
        final float to = searchActive ? 1f : 0f;
        if (searchProgress != to || searchAlpha != to) {
            searchProgress = to;
            searchAlpha = to;
            onSearchStateEnd();
            requestLayout();
            invalidateAll();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (searchAnimator == null) {
            settleSearchState();
        }
    }

    @Nullable
    public Object getOverrideSelectedId() {
        return overrideSelectedId;
    }
}
