package org.telegram.ui;

import android.animation.Animator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ShapeDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ReplacementSpan;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.WindowInsetsCompat;
import j$.util.Objects;
import java.lang.ref.WeakReference;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.IntSupplier;
import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.EdgeToEdgeSupportMode;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.ActionBar.ThemeDescription;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.FolderDrawable;
import org.telegram.ui.Components.HintsController;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Premium.LimitReachedBottomSheet;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.BlurredBackgroundWithFadeDrawable;
import org.telegram.ui.Components.blur3.RenderNodeWithHash;
import org.telegram.ui.Components.blur3.capture.IBlur3Hash;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.Components.chat.ViewPositionWatcher;
import org.telegram.ui.Stories.recorder.HintView2;
import org.telegram.ui.ios.IosConfig;
import org.telegram.ui.ios.IosEdgeFadeDrawable;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosMotion;
import org.telegram.ui.ios.IosNotificationWarning;
import org.telegram.ui.ios.IosStrings;
import org.telegram.ui.ios.chatlist.IosChatListMetrics;
import org.telegram.ui.ios.tabbar.IosTabBarLayout;
import org.telegram.ui.ios.tabbar.IosTabBarMetrics;
import org.telegram.ui.ios.tabbar.IosTabBarView;
import org.telegram.ui.ios.tabbar.IosTabItemView;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramHints;
import org.telegram.ui.iosgram.IosgramMiniAppTabFragment;
import org.telegram.ui.iosgram.IosgramMusicGlyph;
import org.telegram.ui.iosgram.IosgramMyMusicActivity;
import org.telegram.ui.iosgram.IosgramProfileV2Activity;
import org.telegram.ui.iosgram.IosgramSavedTabFragment;
import org.telegram.ui.iosgram.IosgramTabEditor;
import org.telegram.ui.iosgram.IosgramTabGlyph;
import org.telegram.ui.iosgram.IosgramTabMenu;
import org.telegram.ui.iosgram.IosgramTabs;
import org.telegram.utils.glass.GlassEngine;
import org.telegram.utils.glass.GlassSettings;
import org.telegram.utils.glass.source.GlassSource;
import org.telegram.utils.glass.source.GlassSourceColor;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes9.dex */
public class MainTabsActivity extends ViewPagerActivity implements NotificationCenter.NotificationCenterDelegate, FactorAnimator.Target {
    private static final int ANIMATOR_ID_TABS_VISIBLE = 0;
    private static final int POSITION_CALLS = 1;
    private static final int POSITION_CHATS = 2;
    private static final int POSITION_CONTACTS = 0;
    private static final int POSITION_FEED = 6;
    private static final int POSITION_MINIAPP = 8;
    private static final int POSITION_MUSIC = 5;
    private static final int POSITION_PROFILE = 4;
    private static final int POSITION_SAVED = 7;
    private static final int POSITION_SETTINGS = 3;
    public static final int TABS_COUNT = 9;
    private static WeakReference<MainTabsActivity> iosgramInstance;
    private HintView2 accountSwitchHint;
    private boolean accountSwitchHintShown;
    private BlurredBackgroundDrawable closeViewBackground;
    private DialogsActivity dialogsActivity;
    private boolean dropCallsFragmentAfterPageScroll;
    private View fadeView;
    private final GlassSourceColor iBlur3SourceColor;
    private final GlassSourceRenderNode iBlur3SourceTabFrosted;
    private final GlassSourceRenderNode iBlur3SourceTabGlass;
    private int imeHeight;
    private float imeShift;
    private ValueAnimator imeShiftAnimator;
    private int insetLeft;
    private int insetRight;
    private HintView2 iosTabMenuHint;
    private boolean iosTabMenuHintScheduled;
    private IosgramTabEditor iosgramTabEditor;
    private boolean iosgramUniversalOriginHasSearch;
    private int navigationBarHeight;
    private NotificationCenter.ObserversGroup observersGroup;
    private Integer pendingFolderId;
    private BlurredBackgroundDrawable searchViewBackground;
    private boolean tabletLayout;
    private IosTabBarView tabsView;
    private BlurredBackgroundDrawable tabsViewBackground;
    private FrameLayout tabsViewWrapper;
    private IUpdateLayout updateLayout;
    private UpdateLayoutWrapper updateLayoutWrapper;
    private final BoolAnimator animatorTabsVisible = new BoolAnimator(0, this, CubicBezierInterpolator.EASE_OUT_QUINT, 380, true);
    private int iosgramUniversalOrigin = -1;
    private final RectF fragmentPosition = new RectF();
    private final RectF tabsCapturePosition = new RectF();
    private final Runnable onFragmentGlassCaptured = new Runnable() { // from class: org.telegram.ui.MainTabsActivity.1
        @Override // java.lang.Runnable
        public final void run() {
            MainTabsActivity.this.blur3_onFragmentGlassCaptured();
        }
    };

    public interface TabFragmentDelegate {
        boolean canParentTabsSlide(MotionEvent motionEvent, boolean z);

        GlassSourceRenderNode getFrostedGlassSource();

        GlassSourceRenderNode getGlassSource();

        boolean hasTabBarSearch();

        void onParentScrollToTop();

        void onParentTabAppear();

        void onTabBarSearch();

        boolean onTabBarSearchActivated();

        void onTabBarSearchDeactivated();

        void onTabBarSearchQuery(String str);
    }

    static void lambda$createView$6(View view) {
    }

    @Override // org.telegram.ui.ViewPagerActivity
    protected int getFragmentsCount() {
        return 9;
    }

    @Override // org.telegram.ui.ViewPagerActivity
    protected int getStartPosition() {
        return 2;
    }

    public /* synthetic */ void onFactorChangeFinished(int i, float f, FactorAnimator factorAnimator) {
        FactorAnimator.Target.-CC.$default$onFactorChangeFinished(this, i, f, factorAnimator);
    }

    public void setGestureSelectedOverride(float f, boolean z) {
    }

    public void updateLayout() {
    }

    public boolean iosgramIsMusicTabSelected() {
        return this.viewPager != null && this.viewPager.getCurrentPosition() == 5 && getParentLayout() != null && getParentLayout().getLastFragment() == this;
    }

    public boolean iosgramOpenMusicTab() {
        if (this.viewPager == null || this.tabsView == null || getParentLayout() == null || getParentLayout().getLastFragment() != this || !iosgramCurrentOrder().contains("music")) {
            return false;
        }
        onIosTabSelected(5);
        return true;
    }

    public static MainTabsActivity iosgramCurrent() {
        WeakReference<MainTabsActivity> weakReference = iosgramInstance;
        if (weakReference != null) {
            return weakReference.get();
        }
        return null;
    }

    public static void trimInactiveTabViewsOnMemoryPressure() {
        MainTabsActivity mainTabsActivityIosgramCurrent = iosgramCurrent();
        if (mainTabsActivityIosgramCurrent == null || mainTabsActivityIosgramCurrent.viewPager == null) {
            return;
        }
        int currentPosition = mainTabsActivityIosgramCurrent.viewPager.getCurrentPosition();
        int[] iArr = {0, 1, 4, 5, 6, 7, 8};
        for (int i = 0; i < 7; i++) {
            int i2 = iArr[i];
            if (i2 != currentPosition && mainTabsActivityIosgramCurrent.fragmentsArr.get(i2) != null) {
                try {
                    mainTabsActivityIosgramCurrent.dropFragmentAtPosition(i2);
                } catch (Throwable unused) {
                }
            }
        }
    }

    public void onActivityResultFragment(int i, int i2, Intent intent) {
        super.onActivityResultFragment(i, i2, intent);
        BaseFragment currentVisibleFragment = getCurrentVisibleFragment();
        if (currentVisibleFragment == null || currentVisibleFragment == this) {
            return;
        }
        currentVisibleFragment.onActivityResultFragment(i, i2, intent);
    }

    public void checkUi_imeShift(boolean z) {
        int i;
        IosTabBarView iosTabBarView = this.tabsView;
        float fMax = (iosTabBarView == null || !iosTabBarView.isSearchActive() || (i = this.imeHeight) <= 0) ? 0.0f : Math.max(0, (i + AndroidUtilities.dp(8.0f)) - IosTabBarMetrics.barBottomInsetPx(this.navigationBarHeight));
        ValueAnimator valueAnimator = this.imeShiftAnimator;
        if (valueAnimator != null) {
            valueAnimator.cancel();
            this.imeShiftAnimator = null;
        }
        if (z) {
            float f = this.imeShift;
            if (fMax != f) {
                ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(f, fMax);
                this.imeShiftAnimator = valueAnimatorOfFloat;
                valueAnimatorOfFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: org.telegram.ui.MainTabsActivity.2
                    @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                    public final void onAnimationUpdate(ValueAnimator valueAnimator2) {
                        MainTabsActivity.this.lambda$checkUi_imeShift$0(valueAnimator2);
                    }
                });
                this.imeShiftAnimator.setDuration(250L);
                this.imeShiftAnimator.setInterpolator(IosMotion.SPRING_LEGACY);
                this.imeShiftAnimator.start();
                return;
            }
        }
        this.imeShift = fMax;
        checkUi_tabsPosition();
    }

    public void lambda$checkUi_imeShift$0(ValueAnimator valueAnimator) {
        this.imeShift = ((Float) valueAnimator.getAnimatedValue()).floatValue();
        checkUi_tabsPosition();
    }

    public MainTabsActivity() {
        if (Build.VERSION.SDK_INT >= 31) {
            this.iBlur3SourceTabGlass = createTabSource(false);
            this.iBlur3SourceTabFrosted = createTabSource(true);
        } else {
            this.iBlur3SourceTabGlass = null;
            this.iBlur3SourceTabFrosted = null;
        }
        this.iBlur3SourceColor = new GlassSourceColor();
        Bulletin.Delegate delegate = new Bulletin.Delegate() { // from class: org.telegram.ui.MainTabsActivity.3
            public /* synthetic */ boolean allowLayoutChanges() {
                return Bulletin.Delegate.-CC.$default$allowLayoutChanges(this);
            }

            public /* synthetic */ boolean bottomOffsetAnimated() {
                return Bulletin.Delegate.-CC.$default$bottomOffsetAnimated(this);
            }

            public /* synthetic */ boolean clipWithGradient(int i) {
                return Bulletin.Delegate.-CC.$default$clipWithGradient(this, i);
            }

            public /* synthetic */ int getLeftPadding() {
                return Bulletin.Delegate.-CC.$default$getLeftPadding(this);
            }

            public /* synthetic */ int getRightPadding() {
                return Bulletin.Delegate.-CC.$default$getRightPadding(this);
            }

            public /* synthetic */ int getTopOffset(int i) {
                return Bulletin.Delegate.-CC.$default$getTopOffset(this, i);
            }

            public /* synthetic */ void onBottomOffsetChange(float f) {
                Bulletin.Delegate.-CC.$default$onBottomOffsetChange(this, f);
            }

            public /* synthetic */ void onHide(Bulletin bulletin) {
                Bulletin.Delegate.-CC.$default$onHide(this, bulletin);
            }

            public /* synthetic */ void onShow(Bulletin bulletin) {
                Bulletin.Delegate.-CC.$default$onShow(this, bulletin);
            }

            public int getBottomOffset(int i) {
                return IosTabBarMetrics.barTopFromBottomPx(MainTabsActivity.this.navigationBarHeight) + AndroidUtilities.dp(8.0f);
            }
        };
        Bulletin.addDelegate(this, delegate);
        Bulletin.addDelegate(this.contentView, delegate);
    }

    private GlassSourceRenderNode createTabSource(final boolean z) {
        GlassSourceRenderNode glassSourceRenderNode = new GlassSourceRenderNode((GlassSource) null);
        glassSourceRenderNode.setupRenderer(new RenderNodeWithHash.Renderer() { // from class: org.telegram.ui.MainTabsActivity.4
            public void renderNodeCalculateHash(IBlur3Hash iBlur3Hash) {
                iBlur3Hash.add(MainTabsActivity.this.getThemedColor(Theme.key_windowBackgroundWhite));
                iBlur3Hash.add(SharedConfig.chatBlurEnabled());
                int size = MainTabsActivity.this.fragmentsArr.size();
                for (int i = 0; i < size; i++) {
                    TabFragmentDelegate tabFragmentDelegate = MainTabsActivity.this.fragmentsArr.valueAt(i).fragment;
                    if (((BaseFragment) tabFragmentDelegate).fragmentView != null && ViewPositionWatcher.computeRectInParent(((BaseFragment) tabFragmentDelegate).fragmentView, MainTabsActivity.this.contentView, MainTabsActivity.this.fragmentPosition) && MainTabsActivity.this.fragmentPosition.right > 0.0f && MainTabsActivity.this.fragmentPosition.left < MainTabsActivity.this.fragmentView.getMeasuredWidth() && (tabFragmentDelegate instanceof TabFragmentDelegate)) {
                        TabFragmentDelegate tabFragmentDelegate2 = tabFragmentDelegate;
                        if ((z ? tabFragmentDelegate2.getFrostedGlassSource() : tabFragmentDelegate2.getGlassSource()) != null) {
                            iBlur3Hash.addF(MainTabsActivity.this.fragmentPosition.left);
                            iBlur3Hash.addF(MainTabsActivity.this.fragmentPosition.top);
                            iBlur3Hash.add(tabFragmentDelegate.getClassGuid());
                        }
                    }
                }
            }

            /* JADX WARN: Code duplicated, block: B:21:0x00a4  */
            public void renderNodeUpdateDisplayList(Canvas canvas) {
                Canvas canvas2;
                int measuredWidth = MainTabsActivity.this.fragmentView.getMeasuredWidth();
                int measuredHeight = MainTabsActivity.this.fragmentView.getMeasuredHeight();
                canvas.drawColor(MainTabsActivity.this.getThemedColor(Theme.key_windowBackgroundWhite));
                int size = MainTabsActivity.this.fragmentsArr.size();
                int i = 0;
                while (i < size) {
                    TabFragmentDelegate tabFragmentDelegate = MainTabsActivity.this.fragmentsArr.valueAt(i).fragment;
                    if (((BaseFragment) tabFragmentDelegate).fragmentView == null || !ViewPositionWatcher.computeRectInParent(((BaseFragment) tabFragmentDelegate).fragmentView, MainTabsActivity.this.contentView, MainTabsActivity.this.fragmentPosition) || MainTabsActivity.this.fragmentPosition.right <= 0.0f || MainTabsActivity.this.fragmentPosition.left >= MainTabsActivity.this.fragmentView.getMeasuredWidth() || !(tabFragmentDelegate instanceof TabFragmentDelegate)) {
                        canvas2 = canvas;
                    } else {
                        TabFragmentDelegate tabFragmentDelegate2 = tabFragmentDelegate;
                        GlassSourceRenderNode frostedGlassSource = z ? tabFragmentDelegate2.getFrostedGlassSource() : tabFragmentDelegate2.getGlassSource();
                        if (frostedGlassSource != null) {
                            canvas.save();
                            canvas.translate(MainTabsActivity.this.fragmentPosition.left, MainTabsActivity.this.fragmentPosition.top);
                            canvas2 = canvas;
                            frostedGlassSource.draw(canvas2, 0.0f, 0.0f, measuredWidth, measuredHeight);
                            canvas2.restore();
                            i++;
                        } else {
                            canvas2 = canvas;
                        }
                    }
                    i++;
                    canvas = canvas2;
                }
            }
        });
        return glassSourceRenderNode;
    }

    @Override // org.telegram.ui.ViewPagerActivity
    protected FrameLayout createContentView(Context context) {
        return new FrameLayout(context) { // from class: org.telegram.ui.MainTabsActivity.5
            @Override // android.widget.FrameLayout, android.view.ViewGroup, android.view.View
            protected void onLayout(boolean z, int i, int i2, int i3, int i4) {
                super.onLayout(z, i, i2, i3, i4);
                MainTabsActivity.this.checkUi_tabsPosition();
                MainTabsActivity.this.checkUi_fadeView();
                MainTabsActivity.this.blur3_updateFragmentsGlass();
            }

            @Override // android.view.ViewGroup, android.view.View
            protected void dispatchDraw(Canvas canvas) {
                Canvas canvas2;
                int estBackgroundColor = MainTabsActivity.this.getEstBackgroundColor();
                if (MainTabsActivity.this.insetLeft != 0) {
                    canvas2 = canvas;
                    canvas2.drawRect(0.0f, 0.0f, MainTabsActivity.this.insetLeft, getHeight(), Theme.fillingPaint(estBackgroundColor));
                } else {
                    canvas2 = canvas;
                }
                if (MainTabsActivity.this.insetRight != 0) {
                    canvas2.drawRect(getWidth() - MainTabsActivity.this.insetRight, 0.0f, getWidth(), getHeight(), Theme.fillingPaint(estBackgroundColor));
                }
                super.dispatchDraw(canvas2);
                MainTabsActivity.this.blur3_invalidateBlur();
                MainTabsActivity.this.blur3_updateFadeColors();
            }
        };
    }

    public int getEstBackgroundColor() {
        return ColorUtils.blendARGB(getThemedColor(Theme.key_windowBackgroundGray), getThemedColor(Theme.key_windowBackgroundWhite), this.viewPager != null ? this.viewPager.getPositionVisibility(0) : 1.0f);
    }

    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        updateLayout();
    }

    @Override // org.telegram.ui.ViewPagerActivity
    public void onResume() {
        super.onResume();
        blur3_updateColors();
        checkUi_iosTabsLayout();
        checkUi_settingsTabAvatar();
        checkContactsTabBadge();
        checkUnreadCount(true);
        iosRecheckTabsVisible();
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.MainTabsActivity.6
            @Override // java.lang.Runnable
            public final void run() {
                MainTabsActivity.this.iosRecheckTabsVisible();
            }
        }, 400L);
        showAccountChangeHint();
        showIosTabMenuHint();
    }

    private void showIosTabMenuHint() {
        if (this.iosTabMenuHintScheduled || IosConfig.prefs().getBoolean("tab_menu_hint_shown", false)) {
            return;
        }
        this.iosTabMenuHintScheduled = true;
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.MainTabsActivity.7
            @Override // java.lang.Runnable
            public final void run() {
                MainTabsActivity.this.lambda$showIosTabMenuHint$2();
            }
        }, 2500L);
    }

    public void lambda$showIosTabMenuHint$2() {
        if (getContext() == null || this.tabsView == null || this.contentView == null || this.isPaused || this.iosTabMenuHint != null) {
            return;
        }
        HintView2 hintView2 = this.accountSwitchHint;
        if (hintView2 != null && hintView2.isShown() && this.accountSwitchHint.getParent() != null) {
            this.iosTabMenuHintScheduled = false;
            return;
        }
        IosTabItemView item = this.tabsView.getItem(2);
        if (item == null || item.getWidth() == 0) {
            this.iosTabMenuHintScheduled = false;
            return;
        }
        float x = this.tabsView.getX() + this.tabsView.getTabsView().getX() + item.getX() + (item.getWidth() / 2.0f);
        HintView2 hintView3 = new HintView2(getContext(), 3);
        this.iosTabMenuHint = hintView3;
        hintView3.setTranslationY((-this.navigationBarHeight) + AndroidUtilities.dp(4.0f));
        this.iosTabMenuHint.setPadding(AndroidUtilities.dp(7.33f), 0, AndroidUtilities.dp(7.33f), 0);
        this.iosTabMenuHint.setMultilineText(true);
        this.iosTabMenuHint.setMaxWidthPx(Math.min(AndroidUtilities.dp(300.0f), this.contentView.getWidth() - AndroidUtilities.dp(32.0f)));
        this.iosTabMenuHint.setRounding(14.0f);
        this.iosTabMenuHint.setCloseButton(true);
        this.iosTabMenuHint.setText(IosStrings.ios("Port.ChatsTabMenuHint", 0));
        this.iosTabMenuHint.setJointPx(0.0f, x - AndroidUtilities.dp(7.33f));
        this.contentView.addView((View) this.iosTabMenuHint, (ViewGroup.LayoutParams) LayoutHelper.createFrame(-1, 140.0f, 87, 0.0f, 0.0f, 0.0f, (int) Math.ceil(IosTabBarMetrics.contentBottomInsetAdditionPx(this.navigationBarHeight) / AndroidUtilities.density)));
        this.iosTabMenuHint.setOnHiddenListener(new Runnable() { // from class: org.telegram.ui.MainTabsActivity.8
            @Override // java.lang.Runnable
            public final void run() {
                MainTabsActivity.this.lambda$showIosTabMenuHint$1();
            }
        });
        this.iosTabMenuHint.setDuration(9000L);
        this.iosTabMenuHint.show();
        IosConfig.prefs().edit().putBoolean("tab_menu_hint_shown", true).apply();
    }

    public void lambda$showIosTabMenuHint$1() {
        AndroidUtilities.removeFromParent(this.iosTabMenuHint);
        this.iosTabMenuHint = null;
    }

    @Override // org.telegram.ui.ViewPagerActivity
    public void onBecomeFullyVisible() {
        super.onBecomeFullyVisible();
        iosRecheckTabsVisible();
    }

    private void checkContactsTabBadge() {
        IosTabBarView iosTabBarView = this.tabsView;
        if (iosTabBarView == null || iosTabBarView.getItem(0) == null) {
            return;
        }
        boolean zHasContactsPermission = ContactsController.hasContactsPermission();
        if (zHasContactsPermission) {
            MessagesController.getGlobalNotificationsSettings().edit().putBoolean("askAboutContacts2", true).apply();
        }
        if (UserConfig.getInstance(this.currentAccount).syncContacts && !zHasContactsPermission && MessagesController.getGlobalNotificationsSettings().getBoolean("askAboutContacts2", true)) {
            this.tabsView.getItem(0).setBadge("!");
        } else {
            this.tabsView.getItem(0).setBadge((String) null);
        }
    }

    @Override // org.telegram.ui.ViewPagerActivity
    public void onPause() {
        super.onPause();
        HintView2 hintView2 = this.accountSwitchHint;
        if (hintView2 != null) {
            hintView2.hide();
        }
    }

    @Override // org.telegram.ui.ViewPagerActivity
    public View createView(Context context) {
        super.createView(context);
        this.tabletLayout = false;
        IosTabBarView iosTabBarView = new IosTabBarView(context, new C0013AnonymousClass4());
        this.tabsView = iosTabBarView;
        iosTabBarView.addItem(0, LocaleController.getString(R.string.MainTabsContacts), R.raw.ios_tab_contacts, R.drawable.ios_chat_list_tabs_iconcontacts);
        this.tabsView.addItem(1, LocaleController.getString(R.string.MainTabsCalls), R.raw.ios_tab_calls, R.drawable.ios_chat_list_tabs_iconcalls);
        this.tabsView.addItem(2, LocaleController.getString(R.string.MainTabsChats), R.raw.ios_tab_chats, R.drawable.ios_chat_list_tabs_iconchats);
        this.tabsView.addItem(3, LocaleController.getString(R.string.Settings), R.raw.ios_tab_settings, R.drawable.ios_chat_list_tabs_iconsettings);
        iosgramAddExtraItems();
        this.tabsView.setOnClearHeld(new IosTabBarView.OnClearHeld() { // from class: org.telegram.ui.MainTabsActivity.9
            public final void onClearHeld(String str) {
                MainTabsActivity.this.lambda$createView$3(str);
            }
        });
        iosgramInstance = new WeakReference<>(this);
        checkUi_iosTabsLayout();
        checkUi_settingsTabAvatar();
        checkUi_callTabVisible(getUserConfig().showCallsTab, false);
        selectTab(this.viewPager.getCurrentPosition(), false);
        this.iBlur3SourceColor.setColor(getThemedColor(Theme.key_windowBackgroundWhite));
        ViewPositionWatcher viewPositionWatcher = new ViewPositionWatcher(this.contentView);
        GlassSourceColor glassSourceColor = this.iBlur3SourceTabGlass;
        if (glassSourceColor == null) {
            glassSourceColor = this.iBlur3SourceColor;
        }
        GlassSourceColor glassSourceColor2 = this.iBlur3SourceTabFrosted;
        if (glassSourceColor2 == null) {
            glassSourceColor2 = this.iBlur3SourceColor;
        }
        BlurredBackgroundDrawableViewFactory blurredBackgroundDrawableViewFactory = new BlurredBackgroundDrawableViewFactory(glassSourceColor, glassSourceColor2, this.iBlur3SourceColor);
        blurredBackgroundDrawableViewFactory.setSourceRootView(viewPositionWatcher, this.contentView);
        blurredBackgroundDrawableViewFactory.setLiquidGlassEffectAllowed(true);
        BlurredBackgroundDrawable blurredBackgroundDrawableCreate = blurredBackgroundDrawableViewFactory.create(this.tabsView.getTabsView(), BlurredBackgroundProviderImpl.mainTabs(this.resourceProvider));
        this.tabsViewBackground = blurredBackgroundDrawableCreate;
        blurredBackgroundDrawableCreate.setPadding(this.tabsView.getShadowPadding());
        this.tabsView.setTabsBackground(this.tabsViewBackground);
        BlurredBackgroundDrawable blurredBackgroundDrawableCreate2 = blurredBackgroundDrawableViewFactory.create(this.tabsView.getSearchView(), BlurredBackgroundProviderImpl.mainTabs(this.resourceProvider));
        this.searchViewBackground = blurredBackgroundDrawableCreate2;
        blurredBackgroundDrawableCreate2.setPadding(this.tabsView.getShadowPadding());
        this.tabsView.setSearchBackground(this.searchViewBackground);
        BlurredBackgroundDrawable blurredBackgroundDrawableCreate3 = blurredBackgroundDrawableViewFactory.create(this.tabsView.getCloseView(), BlurredBackgroundProviderImpl.mainTabs(this.resourceProvider));
        this.closeViewBackground = blurredBackgroundDrawableCreate3;
        blurredBackgroundDrawableCreate3.setPadding(this.tabsView.getShadowPadding());
        this.closeViewBackground.setRadius(AndroidUtilities.dp(24.0f));
        this.tabsView.setCloseBackground(this.closeViewBackground);
        this.tabsView.addOnLayoutChangeListener(new View.OnLayoutChangeListener() { // from class: org.telegram.ui.MainTabsActivity.10
            @Override // android.view.View.OnLayoutChangeListener
            public final void onLayoutChange(View view, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
                MainTabsActivity.this.lambda$createView$4(view, i, i2, i3, i4, i5, i6, i7, i8);
            }
        });
        blur3_applyTabColors();
        BlurredBackgroundDrawableViewFactory blurredBackgroundDrawableViewFactory2 = new BlurredBackgroundDrawableViewFactory(this.iBlur3SourceColor);
        blurredBackgroundDrawableViewFactory2.setSourceRootView(viewPositionWatcher, this.contentView);
        this.fadeView = new View(context);
        Drawable blurredBackgroundWithFadeDrawable = new BlurredBackgroundWithFadeDrawable(blurredBackgroundDrawableViewFactory2.create(this.fadeView, (BlurredBackgroundColorProvider) null));
        blurredBackgroundWithFadeDrawable.setFadeHeight(AndroidUtilities.dp(60.0f), true);
        this.fadeView.setBackground(blurredBackgroundWithFadeDrawable);
        this.fadeView.setBackground(new IosEdgeFadeDrawable(new IntSupplier() { // from class: org.telegram.ui.MainTabsActivity.11
            @Override // java.util.function.IntSupplier
            public final int getAsInt() {
                return MainTabsActivity.this.lambda$createView$5();
            }
        }));
        this.contentView.addView(this.fadeView, LayoutHelper.createFrame(-1, 0, 80));
        FrameLayout frameLayout = new FrameLayout(context);
        this.tabsViewWrapper = frameLayout;
        frameLayout.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.MainTabsActivity.12
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainTabsActivity.lambda$createView$6(view);
            }
        });
        this.tabsViewWrapper.addView((View) this.tabsView, (ViewGroup.LayoutParams) LayoutHelper.createFrame(-1, -2, 81));
        this.tabsViewWrapper.setClipToPadding(false);
        this.contentView.addView(this.tabsViewWrapper, LayoutHelper.createFrame(-1, -2, 80));
        this.updateLayoutWrapper = new UpdateLayoutWrapper(context);
        this.contentView.addView(this.updateLayoutWrapper, LayoutHelper.createFrame(-1, -2, 80));
        IUpdateLayout iUpdateLayoutTakeUpdateLayout = ApplicationLoader.applicationLoaderInstance.takeUpdateLayout(getParentActivity(), this.updateLayoutWrapper);
        this.updateLayout = iUpdateLayoutTakeUpdateLayout;
        if (iUpdateLayoutTakeUpdateLayout != null) {
            iUpdateLayoutTakeUpdateLayout.updateAppUpdateViews(this.currentAccount, false);
        }
        updateLayout();
        checkUnreadCount(false);
        return this.contentView;
    }

    /* JADX INFO: renamed from: org.telegram.ui.MainTabsActivity$AnonymousClass4, reason: case insensitive filesystem */
    class C0013AnonymousClass4 implements IosTabBarView.Delegate {
        public /* synthetic */ boolean hasDoubleTapAction(Object obj) {
            return IosTabBarView.Delegate.-CC.$default$hasDoubleTapAction(this, obj);
        }

        public /* synthetic */ void onTabDoubleTapped(Object obj) {
            IosTabBarView.Delegate.-CC.$default$onTabDoubleTapped(this, obj);
        }

        C0013AnonymousClass4() {
        }

        public void onTabSelected(Object obj) {
            MainTabsActivity.this.onIosTabSelected(((Integer) obj).intValue());
        }

        public boolean onTabLongPressed(Object obj, final View view) {
            int iIntValue = ((Integer) obj).intValue();
            if (iIntValue == 0) {
                return MainTabsActivity.this.openContactsSelector(view);
            }
            if (iIntValue == 1) {
                return MainTabsActivity.this.openCallsSelector(view);
            }
            if (iIntValue == 2) {
                if (MainTabsActivity.this.dialogsActivity != null && MainTabsActivity.this.dialogsActivity.showIosTabMenu(view, new Runnable() { // from class: org.telegram.ui.MainTabsActivity.AnonymousClass4.1
                    @Override // java.lang.Runnable
                    public final void run() {
                        MainTabsActivity.this.openFoldersSelector(view);
                    }
                })) {
                    if (MainTabsActivity.this.iosTabMenuHint != null) {
                        MainTabsActivity.this.iosTabMenuHint.hide();
                    }
                    IosConfig.prefs().edit().putBoolean("tab_menu_hint_shown", true).apply();
                    return true;
                }
                return MainTabsActivity.this.openFoldersSelector(view);
            }
            if (iIntValue != 3) {
                if (iIntValue == 4) {
                    return MainTabsActivity.this.openAccountSelector(view, "profile");
                }
                if (iIntValue != 5) {
                    return false;
                }
                return IosgramTabMenu.show(MainTabsActivity.this, view, "music");
            }
            boolean zContains = MainTabsActivity.this.iosgramCurrentOrder().contains("profile");
            MainTabsActivity mainTabsActivity = MainTabsActivity.this;
            if (zContains) {
                return IosgramTabMenu.show(mainTabsActivity, view, "settings");
            }
            return mainTabsActivity.openAccountSelector(view);
        }

        public void lambda$onTabLongPressed$0(View view) {
            MainTabsActivity.this.openFoldersSelector(view);
        }

        public void onSearchClicked() {
            TabFragmentDelegate currentVisibleFragment = MainTabsActivity.this.getCurrentVisibleFragment();
            TabFragmentDelegate tabFragmentDelegate = currentVisibleFragment instanceof TabFragmentDelegate ? currentVisibleFragment : null;
            boolean z = tabFragmentDelegate instanceof TabFragmentDelegate;
            if (!(z && tabFragmentDelegate.hasTabBarSearch()) && MainTabsActivity.this.iosgramStartUniversal()) {
                MainTabsActivity.this.tabsView.setSearchActive(true, true);
                MainTabsActivity.this.checkUi_imeShift(true);
            } else if (z) {
                if (tabFragmentDelegate.onTabBarSearchActivated()) {
                    MainTabsActivity.this.tabsView.setSearchActive(true, true);
                    MainTabsActivity.this.checkUi_imeShift(true);
                } else {
                    tabFragmentDelegate.onTabBarSearch();
                }
            }
        }

        public void onSearchQueryChanged(String str) {
            if (MainTabsActivity.this.iosgramUniversalOrigin < 0 && !TextUtils.isEmpty(str) && MainTabsActivity.this.viewPager != null && MainTabsActivity.this.viewPager.getCurrentPosition() != 2) {
                MainTabsActivity.this.iosgramStartUniversal();
            } else if (MainTabsActivity.this.iosgramUniversalOrigin >= 0 && TextUtils.isEmpty(str) && MainTabsActivity.this.iosgramUniversalOriginHasSearch) {
                MainTabsActivity.this.iosgramEndUniversal(false);
            }
            TabFragmentDelegate currentVisibleFragment = MainTabsActivity.this.getCurrentVisibleFragment();
            TabFragmentDelegate tabFragmentDelegate = currentVisibleFragment instanceof TabFragmentDelegate ? currentVisibleFragment : null;
            if (tabFragmentDelegate instanceof TabFragmentDelegate) {
                tabFragmentDelegate.onTabBarSearchQuery(str);
            }
        }

        public void onSearchDeactivated() {
            MainTabsActivity.this.iosgramEndUniversal(true);
            TabFragmentDelegate currentVisibleFragment = MainTabsActivity.this.getCurrentVisibleFragment();
            TabFragmentDelegate tabFragmentDelegate = currentVisibleFragment instanceof TabFragmentDelegate ? currentVisibleFragment : null;
            if (tabFragmentDelegate instanceof TabFragmentDelegate) {
                tabFragmentDelegate.onTabBarSearchDeactivated();
            }
            MainTabsActivity.this.checkUi_imeShift(true);
        }
    }

    public void lambda$createView$3(String str) {
        BaseFragment currentVisibleFragment = getCurrentVisibleFragment();
        if (currentVisibleFragment instanceof DialogsActivity) {
            ((DialogsActivity) currentVisibleFragment).iosgramOnSearchClearHeld(str);
            return;
        }
        DialogsActivity dialogsActivity = this.dialogsActivity;
        if (dialogsActivity != null) {
            dialogsActivity.iosgramOnSearchClearHeld(str);
        }
    }

    public void lambda$createView$4(View view, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
        if (this.tabsView.isSearchActive()) {
            return;
        }
        float barHeight = this.tabsView.getBarHeight() / 2.0f;
        this.tabsViewBackground.setRadius(barHeight);
        this.searchViewBackground.setRadius(barHeight);
    }

    public int lambda$createView$5() {
        return ColorUtils.blendARGB(IosChatListMetrics.listBackground(), getThemedColor(Theme.key_windowBackgroundGray), this.viewPager != null ? this.viewPager.getPositionVisibility(3) : 0.0f);
    }

    private void checkUnreadCount(boolean z) {
        char decimalSeparator;
        if (this.tabsView == null) {
            return;
        }
        int mainUnreadCount = MessagesStorage.getInstance(this.currentAccount).getMainUnreadCount();
        IosTabItemView item = this.tabsView.getItem(2);
        if (mainUnreadCount > 0) {
            try {
                decimalSeparator = DecimalFormatSymbols.getInstance(LocaleController.getInstance().getCurrentLocale()).getDecimalSeparator();
            } catch (Exception unused) {
                decimalSeparator = '.';
            }
            item.setBadge(IosTabBarLayout.compactNumericCountString(mainUnreadCount, decimalSeparator));
        } else {
            item.setBadge((String) null);
        }
        checkUi_settingsTabBadge();
    }

    public boolean openContactsSelector(View view) {
        if (getContext() == null || getParentActivity() == null) {
            return false;
        }
        ItemOptions itemOptionsMakeOptions = ItemOptions.makeOptions(this, view);
        itemOptionsMakeOptions.add(R.drawable.msg_contact_add, LocaleController.getString(R.string.NewContact), new Runnable() { // from class: org.telegram.ui.MainTabsActivity.13
            @Override // java.lang.Runnable
            public final void run() {
                MainTabsActivity.this.lambda$openContactsSelector$7();
            }
        });
        itemOptionsMakeOptions.add(R.drawable.msg_calls, LocaleController.getString(R.string.VoipChatRecentCalls), new Runnable() { // from class: org.telegram.ui.MainTabsActivity.14
            @Override // java.lang.Runnable
            public final void run() {
                MainTabsActivity.this.lambda$openContactsSelector$8();
            }
        });
        IosgramTabMenu.append(itemOptionsMakeOptions, this, "contacts");
        itemOptionsMakeOptions.setBlur(true);
        itemOptionsMakeOptions.translate(0.0f, -AndroidUtilities.dp(4.0f));
        itemOptionsMakeOptions.setGravity(3);
        ShapeDrawable shapeDrawableCreateRoundRectDrawable = Theme.createRoundRectDrawable(AndroidUtilities.dp(28.0f), getThemedColor(Theme.key_windowBackgroundWhite));
        shapeDrawableCreateRoundRectDrawable.getPaint().setShadowLayer(AndroidUtilities.dp(6.0f), 0.0f, AndroidUtilities.dp(1.0f), Theme.multAlpha(-16777216, 0.15f));
        itemOptionsMakeOptions.setScrimViewBackground(shapeDrawableCreateRoundRectDrawable);
        itemOptionsMakeOptions.show();
        return true;
    }

    public void lambda$openContactsSelector$7() {
        new NewContactBottomSheet(this, getContext()).show();
    }

    public void lambda$openContactsSelector$8() {
        Bundle bundle = new Bundle();
        bundle.putBoolean("needFinishFragment", false);
        presentFragment(new CallLogActivity(bundle));
    }

    public boolean openCallsSelector(View view) {
        if (getContext() == null || getParentActivity() == null) {
            return false;
        }
        ItemOptions itemOptionsMakeOptions = ItemOptions.makeOptions(this, view);
        itemOptionsMakeOptions.add(R.drawable.menu_call_create, LocaleController.getString(R.string.GroupCallCreate2), new Runnable() { // from class: org.telegram.ui.MainTabsActivity.15
            @Override // java.lang.Runnable
            public final void run() {
                MainTabsActivity.this.lambda$openCallsSelector$9();
            }
        });
        if (getUserConfig().showCallsTab) {
            itemOptionsMakeOptions.add(R.drawable.msg_archive_hide, LocaleController.getString(R.string.HideCallTab), new Runnable() { // from class: org.telegram.ui.MainTabsActivity.16
                @Override // java.lang.Runnable
                public final void run() {
                    MainTabsActivity.this.lambda$openCallsSelector$10();
                }
            });
        } else {
            itemOptionsMakeOptions.add(R.drawable.menu_add_tab_24, LocaleController.getString(R.string.GroupCallShowInMainTabs), new Runnable() { // from class: org.telegram.ui.MainTabsActivity.17
                @Override // java.lang.Runnable
                public final void run() {
                    MainTabsActivity.this.lambda$openCallsSelector$11();
                }
            });
        }
        IosgramTabMenu.append(itemOptionsMakeOptions, this, "calls");
        itemOptionsMakeOptions.setBlur(true);
        itemOptionsMakeOptions.translate(0.0f, -AndroidUtilities.dp(4.0f));
        ShapeDrawable shapeDrawableCreateRoundRectDrawable = Theme.createRoundRectDrawable(AndroidUtilities.dp(28.0f), getThemedColor(Theme.key_windowBackgroundWhite));
        shapeDrawableCreateRoundRectDrawable.getPaint().setShadowLayer(AndroidUtilities.dp(6.0f), 0.0f, AndroidUtilities.dp(1.0f), Theme.multAlpha(-16777216, 0.15f));
        itemOptionsMakeOptions.setScrimViewBackground(shapeDrawableCreateRoundRectDrawable);
        itemOptionsMakeOptions.show();
        return true;
    }

    public void lambda$openCallsSelector$9() {
        CallLogActivity.openCreateCall(this);
    }

    public void lambda$openCallsSelector$10() {
        getUserConfig().setShowCallsTab(false);
        checkUi_callTabVisible(false, true);
        NotificationCenter.getInstance(this.currentAccount).postNotificationName(NotificationCenter.callTabsVisibleToggled, new Object[0]);
    }

    public void lambda$openCallsSelector$11() {
        getUserConfig().setShowCallsTab(true);
        checkUi_callTabVisible(true, true);
        NotificationCenter.getInstance(this.currentAccount).postNotificationName(NotificationCenter.callTabsVisibleToggled, new Object[0]);
    }

    public boolean openFoldersSelector(View view) {
        ArrayList dialogFilters;
        int mainUnreadCount;
        if (getContext() == null || getParentActivity() == null || (dialogFilters = getMessagesController().getDialogFilters()) == null || dialogFilters.size() <= 1) {
            return false;
        }
        final ItemOptions itemOptionsMakeOptions = ItemOptions.makeOptions(this, view);
        for (int i = 0; i < dialogFilters.size(); i++) {
            final MessagesController.DialogFilter dialogFilter = (MessagesController.DialogFilter) dialogFilters.get(i);
            ActionBarMenuSubItem actionBarMenuSubItem = new ActionBarMenuSubItem(getParentActivity(), 2, false, false, getResourceProvider());
            actionBarMenuSubItem.setPadding(AndroidUtilities.dp(18.0f), 0, AndroidUtilities.dp(18.0f), 0);
            CharSequence charSequenceReplaceEmoji = Emoji.replaceEmoji(dialogFilter.isDefault() ? LocaleController.getString(R.string.FilterAllChats) : dialogFilter.name, actionBarMenuSubItem.getTextView().getPaint().getFontMetricsInt(), false);
            if (!dialogFilter.isDefault()) {
                charSequenceReplaceEmoji = MessageObject.replaceAnimatedEmoji(charSequenceReplaceEmoji, dialogFilter.entities, actionBarMenuSubItem.getTextView().getPaint().getFontMetricsInt());
            }
            if (dialogFilter.isDefault()) {
                mainUnreadCount = MessagesStorage.getInstance(this.currentAccount).getMainUnreadCount();
            } else {
                mainUnreadCount = dialogFilter.unreadCount;
            }
            if (mainUnreadCount > 0) {
                SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder(charSequenceReplaceEmoji);
                int length = spannableStringBuilder.length();
                spannableStringBuilder.append((CharSequence) String.valueOf(mainUnreadCount));
                spannableStringBuilder.setSpan(new FolderCounterSpan(mainUnreadCount, hasUnmutedUnreadDialogs(dialogFilter)), length, spannableStringBuilder.length(), 33);
                CharSequence[] charSequenceArr = new CharSequence[3];
                charSequenceArr[0] = dialogFilter.isDefault() ? LocaleController.getString(R.string.FilterAllChats) : dialogFilter.name;
                charSequenceArr[1] = "\n";
                charSequenceArr[2] = LocaleController.formatPluralString("AccDescrUnreadCount", mainUnreadCount, new Object[0]);
                actionBarMenuSubItem.setContentDescription(TextUtils.concat(charSequenceArr));
                charSequenceReplaceEmoji = spannableStringBuilder;
            }
            actionBarMenuSubItem.setEmojiCacheType(dialogFilter.title_noanimate ? 26 : 0);
            actionBarMenuSubItem.setTextAndIcon(charSequenceReplaceEmoji, 0, new FolderDrawable(getContext(), R.drawable.msg_folders, getMessagesController().folderTags ? dialogFilter.color : -1));
            actionBarMenuSubItem.getTextView().setEmojiColor(getThemedColor(Theme.key_featuredStickers_addButton));
            actionBarMenuSubItem.setMinimumWidth(160);
            actionBarMenuSubItem.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.MainTabsActivity.18
                @Override // android.view.View.OnClickListener
                public final void onClick(View view2) {
                    MainTabsActivity.this.lambda$openFoldersSelector$12(itemOptionsMakeOptions, dialogFilter, view2);
                }
            });
            itemOptionsMakeOptions.addView(actionBarMenuSubItem, LayoutHelper.createLinear(-1, -2));
        }
        itemOptionsMakeOptions.translate(-AndroidUtilities.dp(8.0f), -AndroidUtilities.dp(4.0f));
        itemOptionsMakeOptions.setMaxHeight(AndroidUtilities.dp(400.0f));
        ShapeDrawable shapeDrawableCreateRoundRectDrawable = Theme.createRoundRectDrawable(AndroidUtilities.dp(28.0f), getThemedColor(Theme.key_windowBackgroundWhite));
        shapeDrawableCreateRoundRectDrawable.getPaint().setShadowLayer(AndroidUtilities.dp(6.0f), 0.0f, AndroidUtilities.dp(1.0f), Theme.multAlpha(-16777216, 0.15f));
        itemOptionsMakeOptions.setScrimViewBackground(shapeDrawableCreateRoundRectDrawable);
        itemOptionsMakeOptions.setGravity(3);
        itemOptionsMakeOptions.show();
        return true;
    }

    public void lambda$openFoldersSelector$12(ItemOptions itemOptions, MessagesController.DialogFilter dialogFilter, View view) {
        itemOptions.dismiss();
        openFolder(dialogFilter.id);
    }

    /* JADX WARN: Code duplicated, block: B:18:0x0049  */
    private boolean hasUnmutedUnreadDialogs(MessagesController.DialogFilter dialogFilter) {
        ArrayList allDialogs;
        TLRPC.EncryptedChat encryptedChat;
        MessagesController messagesController = getMessagesController();
        if (dialogFilter.isDefault()) {
            allDialogs = messagesController.getDialogs(0);
        } else {
            allDialogs = messagesController.getAllDialogs();
        }
        for (int i = 0; i < allDialogs.size(); i++) {
            TLRPC.Dialog dialog = (TLRPC.Dialog) allDialogs.get(i);
            if (dialogFilter.isDefault()) {
                return messagesController.getDialogUnreadCount(dialog) <= 0 ? true : true;
            }
            long j = dialog.id;
            if (DialogObject.isEncryptedDialog(j) && (encryptedChat = messagesController.getEncryptedChat(Integer.valueOf(DialogObject.getEncryptedChatId(j)))) != null) {
                j = encryptedChat.user_id;
            }
            if (!dialogFilter.includesDialog(getAccountInstance(), j, dialog)) {
                continue;
            } else if ((messagesController.getDialogUnreadCount(dialog) <= 0 || dialog.unread_mark) && !messagesController.isDialogMuted(dialog.id, 0L)) {
            }
        }
        return false;
    }

    private class FolderCounterSpan extends ReplacementSpan {
        private static final float HEIGHT_DP = 17.333f;
        private final Paint backgroundPaint;
        private final String count;
        private final float counterWidth;
        private final boolean hasUnmutedUnreadDialogs;
        private final TextPaint textPaint;

        FolderCounterSpan(int i, boolean z) {
            TextPaint textPaint = new TextPaint(1);
            IosFonts.onNewPaint(textPaint);
            IosFonts.onNewPaint(textPaint);
            this.textPaint = textPaint;
            Paint paint = new Paint(1);
            IosFonts.onNewPaint(paint);
            IosFonts.onNewPaint(paint);
            this.backgroundPaint = paint;
            String strValueOf = String.valueOf(i);
            this.count = strValueOf;
            this.hasUnmutedUnreadDialogs = z;
            IosFonts.paintSetTextSize(textPaint, AndroidUtilities.dpf2(11.0f));
            IosFonts.paintSetTypeface(textPaint, AndroidUtilities.bold());
            this.counterWidth = Math.max(AndroidUtilities.dp(7.333f), textPaint.measureText(strValueOf)) + AndroidUtilities.dp(10.0f);
        }

        @Override // android.text.style.ReplacementSpan
        public int getSize(Paint paint, CharSequence charSequence, int i, int i2, Paint.FontMetricsInt fontMetricsInt) {
            return (int) Math.ceil(AndroidUtilities.dp(5.0f) + this.counterWidth);
        }

        @Override // android.text.style.ReplacementSpan
        public void draw(Canvas canvas, CharSequence charSequence, int i, int i2, float f, int i3, int i4, int i5, Paint paint) {
            int i6;
            float fDp = f + AndroidUtilities.dp(5.0f);
            float fDp2 = ((i3 + i5) / 2.0f) + AndroidUtilities.dp(1.0f);
            float fDp3 = AndroidUtilities.dp(17.333f) / 2.0f;
            Paint paint2 = this.backgroundPaint;
            MainTabsActivity mainTabsActivity = MainTabsActivity.this;
            if (this.hasUnmutedUnreadDialogs) {
                i6 = Theme.key_featuredStickers_addButton;
            } else {
                i6 = Theme.key_chats_tabUnreadUnactiveBackground;
            }
            paint2.setColor(mainTabsActivity.getThemedColor(i6));
            this.textPaint.setColor(MainTabsActivity.this.getThemedColor(Theme.key_actionBarDefault));
            AndroidUtilities.rectTmp.set(fDp, fDp2 - fDp3, this.counterWidth + fDp, fDp2 + fDp3);
            canvas.drawRoundRect(AndroidUtilities.rectTmp, fDp3, fDp3, this.backgroundPaint);
            Paint.FontMetrics fontMetrics = this.textPaint.getFontMetrics();
            float f2 = fDp2 - ((fontMetrics.ascent + fontMetrics.descent) / 2.0f);
            String str = this.count;
            canvas.drawText(str, fDp + ((this.counterWidth - this.textPaint.measureText(str)) / 2.0f), f2, this.textPaint);
        }
    }

    private void openFolder(int i) {
        DialogsActivity dialogsActivity;
        if (this.viewPager.getCurrentPosition() == 2 && (dialogsActivity = this.dialogsActivity) != null) {
            dialogsActivity.scrollToFolder(i);
            return;
        }
        if (this.dialogsActivity == null) {
            prepareDialogsActivity(null);
        }
        this.pendingFolderId = Integer.valueOf(i);
        onIosTabSelected(2);
    }

    public boolean openAccountSelector(View view) {
        return openAccountSelector(view, "settings");
    }

    public boolean openAccountSelector(View view, String str) {
        ArrayList arrayList = new ArrayList();
        arrayList.clear();
        for (int i = 0; i < 5; i++) {
            if (UserConfig.getInstance(i).isClientActivated()) {
                arrayList.add(Integer.valueOf(i));
            }
        }
        Collections.sort(arrayList, new Comparator() { // from class: org.telegram.ui.MainTabsActivity.19
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return MainTabsActivity.lambda$openAccountSelector$13((Integer) obj, (Integer) obj2);
            }
        });
        final ItemOptions itemOptionsMakeOptions = ItemOptions.makeOptions(this, view);
        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_add, LocaleController.getString(R.string.AddAccount), new Runnable() { // from class: org.telegram.ui.MainTabsActivity.20
            @Override // java.lang.Runnable
            public final void run() {
                MainTabsActivity.this.lambda$openAccountSelector$14();
            }
        });
        if (arrayList.contains(Integer.valueOf(this.currentAccount))) {
            arrayList.remove(Integer.valueOf(this.currentAccount));
            LinearLayout linearLayoutAccountView = accountView(this.currentAccount, true);
            linearLayoutAccountView.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.MainTabsActivity.21
                @Override // android.view.View.OnClickListener
                public final void onClick(View view2) {
                    itemOptionsMakeOptions.dismiss();
                }
            });
            itemOptionsMakeOptions.addView(linearLayoutAccountView, LayoutHelper.createLinear(230, 48));
        }
        if (arrayList.size() > 0) {
            if (itemOptionsMakeOptions.getItemsCount() > 0) {
                itemOptionsMakeOptions.addGap();
            }
            Iterator it = arrayList.iterator();
            while (it.hasNext()) {
                final int iIntValue = ((Integer) it.next()).intValue();
                LinearLayout linearLayoutAccountView2 = accountView(iIntValue, this.currentAccount == iIntValue);
                linearLayoutAccountView2.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.MainTabsActivity.22
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view2) {
                        MainTabsActivity.this.lambda$openAccountSelector$18(iIntValue, itemOptionsMakeOptions, view2);
                    }
                });
                itemOptionsMakeOptions.addView(linearLayoutAccountView2, LayoutHelper.createLinear(230, 48));
            }
        }
        IosgramTabMenu.append(itemOptionsMakeOptions, this, str);
        itemOptionsMakeOptions.setBlur(true);
        itemOptionsMakeOptions.translate(0.0f, -AndroidUtilities.dp(4.0f));
        ShapeDrawable shapeDrawableCreateRoundRectDrawable = Theme.createRoundRectDrawable(AndroidUtilities.dp(28.0f), getThemedColor(Theme.key_windowBackgroundWhite));
        shapeDrawableCreateRoundRectDrawable.getPaint().setShadowLayer(AndroidUtilities.dp(6.0f), 0.0f, AndroidUtilities.dp(1.0f), Theme.multAlpha(-16777216, 0.15f));
        itemOptionsMakeOptions.setScrimViewBackground(shapeDrawableCreateRoundRectDrawable);
        itemOptionsMakeOptions.show();
        HintsController.Hint.AccountSwitchHint.doNotShowAgain();
        return true;
    }

    static int lambda$openAccountSelector$13(Integer num, Integer num2) {
        long j = UserConfig.getInstance(num.intValue()).loginTime;
        long j2 = UserConfig.getInstance(num2.intValue()).loginTime;
        if (j > j2) {
            return 1;
        }
        return j < j2 ? -1 : 0;
    }

    public void lambda$openAccountSelector$14() {
        int i = 0;
        Integer numValueOf = null;
        for (int i2 = 4; i2 >= 0; i2--) {
            if (!UserConfig.getInstance(i2).isClientActivated()) {
                i++;
                if (numValueOf == null) {
                    numValueOf = Integer.valueOf(i2);
                }
            }
        }
        UserConfig.hasPremiumOnAccounts();
        if (i > 0 && numValueOf != null) {
            presentFragment(new LoginActivity(numValueOf.intValue()));
        } else {
            if (IosgramConfig.showAccountsLimit(this) || UserConfig.hasPremiumOnAccounts()) {
                return;
            }
            showDialog(new LimitReachedBottomSheet(this, getContext(), 7, this.currentAccount, (Theme.ResourcesProvider) null));
        }
    }

    private void lambda$openAccountSelector$16() {
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.MainTabsActivity.23
            @Override // java.lang.Runnable
            public final void run() {
                MainTabsActivity.this.dumpCanvas();
            }
        }, 1000L);
    }

    public void lambda$openAccountSelector$18(int i, ItemOptions itemOptions, View view) {
        if (this.currentAccount != i) {
            itemOptions.dismiss();
            if (LaunchActivity.instance != null) {
                LaunchActivity.instance.switchToAccount(i, true);
            }
        }
    }

    public LinearLayout accountView(int i, final boolean z) {
        LinearLayout linearLayout = new LinearLayout(getContext());
        linearLayout.setOrientation(0);
        ThemeBind.selectorBackground(linearLayout, Theme.createRadSelectorDrawable(getThemedColor(Theme.key_listSelector), 0, 0), (ThemeBind.Spec) null, ThemeBind.of(Theme.key_listSelector), getResourceProvider());
        TLRPC.User currentUser = UserConfig.getInstance(i).getCurrentUser();
        AvatarDrawable avatarDrawable = new AvatarDrawable();
        avatarDrawable.setInfo(currentUser);
        FrameLayout frameLayout = new FrameLayout(getContext()) { // from class: org.telegram.ui.MainTabsActivity.24
            private final Paint selectedPaint;

            {
                Paint paint = new Paint(1);
                IosFonts.onNewPaint(paint);
                IosFonts.onNewPaint(paint);
                this.selectedPaint = paint;
            }

            @Override // android.view.ViewGroup, android.view.View
            protected void dispatchDraw(Canvas canvas) {
                if (z) {
                    this.selectedPaint.setStyle(Paint.Style.STROKE);
                    this.selectedPaint.setStrokeWidth(AndroidUtilities.dp(1.33f));
                    this.selectedPaint.setColor(MainTabsActivity.this.getThemedColor(Theme.key_featuredStickers_addButton));
                    canvas.drawCircle(getWidth() / 2.0f, getHeight() / 2.0f, AndroidUtilities.dp(16.0f), this.selectedPaint);
                }
                super.dispatchDraw(canvas);
            }
        };
        linearLayout.addView(frameLayout, LayoutHelper.createLinear(34, 34, 16, 12, 0, 0, 0));
        BackupImageView backupImageView = new BackupImageView(getContext());
        if (z) {
            backupImageView.setScaleX(0.833f);
            backupImageView.setScaleY(0.833f);
        }
        backupImageView.setRoundRadius(AndroidUtilities.dp(16.0f));
        backupImageView.getImageReceiver().setCurrentAccount(i);
        backupImageView.setForUserOrChat(currentUser, avatarDrawable);
        frameLayout.addView((View) backupImageView, (ViewGroup.LayoutParams) LayoutHelper.createLinear(32, 32, 17, 1, 1, 1, 1));
        TextView textView = new TextView(getContext());
        IosFonts.textViewSetTextSize(textView, 1, 16.0f);
        ThemeBind.textColor(textView, Theme.key_dialogTextBlack, getResourceProvider());
        textView.setText(UserObject.getUserName(currentUser));
        textView.setMaxLines(2);
        textView.setEllipsize(TextUtils.TruncateAt.END);
        IosFonts.textViewSetTextSize(textView, 1, 17.0f);
        IosFonts.textViewSetTypeface(textView, IosFonts.regular());
        linearLayout.addView(textView, LayoutHelper.createLinear(0, -2, 1.0f, 16, 13, 0, 14, 0));
        return linearLayout;
    }

    @Override // org.telegram.ui.ViewPagerActivity
    protected void onViewPagerScrollEnd() {
        DialogsActivity dialogsActivity;
        if (this.tabsView != null) {
            selectTab(this.viewPager.getCurrentPosition(), true);
            setGestureSelectedOverride(0.0f, false);
        }
        blur3_invalidateBlur();
        if (this.viewPager != null) {
            int currentPosition = this.viewPager.getCurrentPosition();
            if (currentPosition != 1 && this.dropCallsFragmentAfterPageScroll) {
                dropFragmentAtPosition(1);
                this.dropCallsFragmentAfterPageScroll = false;
            }
            Integer num = this.pendingFolderId;
            if (num == null || currentPosition != 2 || (dialogsActivity = this.dialogsActivity) == null) {
                return;
            }
            dialogsActivity.scrollToFolder(num.intValue());
            this.pendingFolderId = null;
        }
    }

    @Override // org.telegram.ui.ViewPagerActivity
    protected void onViewPagerTabAnimationUpdate(boolean z) {
        boolean z2 = !z;
        if (this.tabsView != null) {
            setGestureSelectedOverride(this.viewPager.getPositionAnimated(), z2);
            if (!z) {
                int nextPosition = this.viewPager.getNextPosition();
                if (nextPosition < 0 || this.viewPager.getNextPositionAlpha() <= 0.5f) {
                    nextPosition = this.viewPager.getCurrentPosition();
                }
                selectTab(nextPosition, true);
            }
        }
        checkUi_fadeView();
        blur3_invalidateBlur();
        this.contentView.invalidate();
    }

    @Override // org.telegram.ui.ViewPagerActivity
    public boolean onBackPressed(boolean z) {
        IosgramTabEditor iosgramTabEditor = this.iosgramTabEditor;
        if (iosgramTabEditor != null) {
            if (z) {
                iosgramTabEditor.close();
            }
            return false;
        }
        IosTabBarView iosTabBarView = this.tabsView;
        if (iosTabBarView != null && iosTabBarView.isSearchActive()) {
            if (z) {
                this.tabsView.setSearchActive(false, true);
                TabFragmentDelegate currentVisibleFragment = getCurrentVisibleFragment();
                TabFragmentDelegate tabFragmentDelegate = currentVisibleFragment instanceof TabFragmentDelegate ? currentVisibleFragment : null;
                if (tabFragmentDelegate instanceof TabFragmentDelegate) {
                    tabFragmentDelegate.onTabBarSearchDeactivated();
                }
                checkUi_imeShift(true);
            }
            return false;
        }
        boolean zOnBackPressed = super.onBackPressed(z);
        if (zOnBackPressed) {
            int currentPosition = this.viewPager.getCurrentPosition();
            int startPosition = getStartPosition();
            if (currentPosition != startPosition) {
                if (z) {
                    onIosTabSelected(startPosition);
                }
                return false;
            }
        }
        return zOnBackPressed;
    }

    public DialogsActivity prepareDialogsActivity(Bundle bundle) {
        if (bundle == null) {
            bundle = new Bundle();
        }
        bundle.putBoolean("hasMainTabs", true);
        DialogsActivity dialogsActivity = new DialogsActivity(bundle);
        this.dialogsActivity = dialogsActivity;
        dialogsActivity.setMainTabsActivityController(new MainTabsActivityControllerImpl(this.dialogsActivity));
        putFragmentAtPosition(2, this.dialogsActivity);
        return this.dialogsActivity;
    }

    @Override // org.telegram.ui.ViewPagerActivity
    protected BaseFragment createBaseFragmentAt(int i) {
        if (i == 0) {
            Bundle bundle = new Bundle();
            bundle.putBoolean("needPhonebook", true);
            bundle.putBoolean("needFinishFragment", false);
            bundle.putBoolean("hasMainTabs", true);
            return new ContactsActivity(bundle);
        }
        if (i == 1) {
            Bundle bundle2 = new Bundle();
            bundle2.putBoolean("needFinishFragment", false);
            bundle2.putBoolean("hasMainTabs", true);
            return new CallLogActivity(bundle2);
        }
        if (i == 3) {
            Bundle bundle3 = new Bundle();
            bundle3.putBoolean("hasMainTabs", true);
            return new SettingsActivity(bundle3);
        }
        if (i == 4) {
            Bundle bundle4 = new Bundle();
            bundle4.putLong("user_id", getUserConfig().getClientUserId());
            bundle4.putBoolean("my_profile", true);
            bundle4.putBoolean("hasMainTabs", true);
            return IosConfig.profileV2() ? new IosgramProfileV2Activity(bundle4) : new ProfileActivity(bundle4);
        }
        if (i == 5) {
            return new IosgramMyMusicActivity().asTab();
        }
        if (i == 6) {
            return new NewsActivity();
        }
        if (i == 7) {
            return new IosgramSavedTabFragment();
        }
        if (i == 8) {
            return new IosgramMiniAppTabFragment();
        }
        if (i != 2) {
            return null;
        }
        Bundle bundle5 = new Bundle();
        bundle5.putBoolean("hasMainTabs", true);
        DialogsActivity dialogsActivity = new DialogsActivity(bundle5);
        this.dialogsActivity = dialogsActivity;
        dialogsActivity.setMainTabsActivityController(new MainTabsActivityControllerImpl(this.dialogsActivity));
        return this.dialogsActivity;
    }

    public DialogsActivity getDialogsActivity() {
        return this.dialogsActivity;
    }

    public void selectTab(int i, boolean z) {
        IosTabBarView iosTabBarView = this.tabsView;
        if (iosTabBarView != null) {
            iosTabBarView.setSelected(Integer.valueOf(i), z);
        }
    }

    public void onIosTabSelected(int i) {
        if (this.viewPager == null) {
            return;
        }
        if (this.viewPager.getCurrentPosition() == i) {
            TabFragmentDelegate currentVisibleFragment = getCurrentVisibleFragment();
            TabFragmentDelegate tabFragmentDelegate = currentVisibleFragment instanceof TabFragmentDelegate ? currentVisibleFragment : null;
            if (tabFragmentDelegate instanceof TabFragmentDelegate) {
                tabFragmentDelegate.onParentScrollToTop();
            }
            selectTab(i, true);
            return;
        }
        selectTab(i, true);
        this.viewPager.setPosition(i);
        onViewPagerScrollEnd();
        checkUi_searchButton();
        iosRecheckTabsVisible();
    }

    public void onPageSearchClosed() {
        iosgramEndUniversal(true);
        IosTabBarView iosTabBarView = this.tabsView;
        if (iosTabBarView == null || !iosTabBarView.isSearchActive()) {
            return;
        }
        this.tabsView.setSearchActive(false, true);
        checkUi_imeShift(true);
    }

    public boolean iosgramStartUniversal() {
        int currentPosition;
        if (this.iosgramUniversalOrigin < 0 && this.viewPager != null && this.dialogsActivity != null && (currentPosition = this.viewPager.getCurrentPosition()) != 2 && this.dialogsActivity.hasTabBarSearch()) {
            TabFragmentDelegate currentVisibleFragment = getCurrentVisibleFragment();
            TabFragmentDelegate tabFragmentDelegate = currentVisibleFragment instanceof TabFragmentDelegate ? currentVisibleFragment : null;
            this.iosgramUniversalOriginHasSearch = (tabFragmentDelegate instanceof TabFragmentDelegate) && tabFragmentDelegate.hasTabBarSearch();
            this.iosgramUniversalOrigin = currentPosition;
            this.viewPager.setPosition(2);
            blur3_invalidateBlur();
            if (this.dialogsActivity.onTabBarSearchActivated()) {
                return true;
            }
            this.viewPager.setPosition(currentPosition);
            this.iosgramUniversalOrigin = -1;
        }
        return false;
    }

    public void iosgramEndUniversal(boolean z) {
        int i = this.iosgramUniversalOrigin;
        if (i < 0) {
            return;
        }
        this.iosgramUniversalOrigin = -1;
        DialogsActivity dialogsActivity = this.dialogsActivity;
        if (dialogsActivity != null) {
            dialogsActivity.onTabBarSearchDeactivated();
        }
        if (this.viewPager != null) {
            this.viewPager.setPosition(i);
            selectTab(i, false);
            blur3_invalidateBlur();
        }
        if (z) {
            TabFragmentDelegate currentVisibleFragment = getCurrentVisibleFragment();
            TabFragmentDelegate tabFragmentDelegate = currentVisibleFragment instanceof TabFragmentDelegate ? currentVisibleFragment : null;
            if (tabFragmentDelegate instanceof TabFragmentDelegate) {
                tabFragmentDelegate.onTabBarSearchDeactivated();
            }
        }
        checkUi_searchButton();
    }

    public void onIosConfigChanged() {
        ViewPagerActivity.FragmentState fragmentState = this.fragmentsArr.get(4);
        if (fragmentState != null && (fragmentState.fragment instanceof IosgramProfileV2Activity) != IosConfig.profileV2()) {
            dropFragmentAtPosition(4);
            if (this.viewPager != null) {
                this.viewPager.rebuild(false);
            }
        }
        checkUi_iosTabsLayout();
        checkUi_settingsTabBadge();
        if (IosConfig.appStoreTabBar() || this.viewPager == null || this.viewPager.getCurrentPosition() != 0) {
            return;
        }
        onIosTabSelected(2);
    }

    public void openChatsTab() {
        onIosTabSelected(2);
    }

    public boolean activateTabBarSearch() {
        if (this.tabsView == null || !IosConfig.appStoreTabBar()) {
            return false;
        }
        if (this.tabsView.isSearchActive()) {
            return true;
        }
        TabFragmentDelegate currentVisibleFragment = getCurrentVisibleFragment();
        TabFragmentDelegate tabFragmentDelegate = currentVisibleFragment instanceof TabFragmentDelegate ? currentVisibleFragment : null;
        if (!(tabFragmentDelegate instanceof TabFragmentDelegate) || !tabFragmentDelegate.hasTabBarSearch() || !tabFragmentDelegate.onTabBarSearchActivated()) {
            return false;
        }
        this.tabsView.setSearchActive(true, true);
        checkUi_imeShift(true);
        return true;
    }

    public void openChatsSearch() {
        openChatsTab();
        final DialogsActivity dialogsActivity = this.dialogsActivity;
        if (dialogsActivity != null) {
            Objects.requireNonNull(dialogsActivity);
            AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.MainTabsActivity.25
                @Override // java.lang.Runnable
                public final void run() {
                    dialogsActivity.onTabBarSearch();
                }
            });
        }
    }

    private void checkUi_iosTabsLayout() {
        if (this.tabsView == null) {
            return;
        }
        iosgramApplyTabs(false);
    }

    private void checkUi_searchButton() {
        DialogsActivity dialogsActivity;
        if (this.tabsView == null) {
            return;
        }
        boolean z = false;
        if (IosConfig.appStoreTabBar()) {
            TabFragmentDelegate currentVisibleFragment = getCurrentVisibleFragment();
            TabFragmentDelegate tabFragmentDelegate = currentVisibleFragment instanceof TabFragmentDelegate ? currentVisibleFragment : null;
            if ((tabFragmentDelegate instanceof TabFragmentDelegate) && tabFragmentDelegate.hasTabBarSearch()) {
                z = true;
            }
            if (!z && (dialogsActivity = this.dialogsActivity) != null && dialogsActivity.hasTabBarSearch()) {
                z = true;
            }
        }
        this.tabsView.setSearchVisible(z);
    }

    private void checkUi_settingsTabAvatar() {
        IosTabItemView item;
        IosTabBarView iosTabBarView = this.tabsView;
        if (iosTabBarView == null || (item = iosTabBarView.getItem(3)) == null) {
            return;
        }
        IosTabItemView item2 = this.tabsView.getItem(4);
        if (item2 != null) {
            item2.setAvatar(this.currentAccount, getMessagesController().getUser(Long.valueOf(getUserConfig().getClientUserId())));
            if (item2.getVisibility() == 0) {
                UserConfig.getActivatedAccountsCount();
                item.clearAvatar();
                checkUi_settingsTabBadge();
            }
        }
        UserConfig.getActivatedAccountsCount();
        item.clearAvatar();
        checkUi_settingsTabBadge();
    }

    private void checkUi_settingsTabBadge() {
        IosTabItemView item;
        IosTabBarView iosTabBarView = this.tabsView;
        if (iosTabBarView == null || (item = iosTabBarView.getItem(3)) == null) {
            return;
        }
        boolean zIsActive = IosNotificationWarning.isActive();
        Set set = getMessagesController().pendingSuggestions;
        if (set != null && (set.contains("VALIDATE_PHONE_NUMBER") || set.contains("VALIDATE_PASSWORD"))) {
            zIsActive = true;
        }
        if (zIsActive) {
            item.setBadge("!");
            return;
        }
        int mainUnreadCount = 0;
        for (int i = 0; i < 5; i++) {
            if (i != this.currentAccount && UserConfig.getInstance(i).isClientActivated()) {
                mainUnreadCount += MessagesStorage.getInstance(i).getMainUnreadCount();
            }
        }
        item.setBadge(mainUnreadCount > 0 ? IosTabBarLayout.compactNumericCountString(mainUnreadCount, '.') : null);
    }

    @Override // org.telegram.ui.ViewPagerActivity
    protected boolean canScrollForward(MotionEvent motionEvent) {
        return canScrollInternal(motionEvent, true);
    }

    @Override // org.telegram.ui.ViewPagerActivity
    protected boolean canScrollBackward(MotionEvent motionEvent) {
        return canScrollInternal(motionEvent, false);
    }

    private boolean canScrollInternal(MotionEvent motionEvent, boolean z) {
        IosTabBarView iosTabBarView;
        if (IosgramConfig.isTabSwipeEnabled() && this.iosgramTabEditor == null && ((iosTabBarView = this.tabsView) == null || !iosTabBarView.isSearchActive())) {
            if (neighbourPosition(this.viewPager != null ? this.viewPager.getCurrentPosition() : -1, z) < 0) {
                return false;
            }
            TabFragmentDelegate currentVisibleFragment = getCurrentVisibleFragment();
            TabFragmentDelegate tabFragmentDelegate = currentVisibleFragment instanceof TabFragmentDelegate ? currentVisibleFragment : null;
            if (tabFragmentDelegate instanceof TabFragmentDelegate) {
                return tabFragmentDelegate.canParentTabsSlide(motionEvent, z);
            }
            if (tabFragmentDelegate != null) {
                return true;
            }
        }
        return false;
    }

    @Override // org.telegram.ui.ViewPagerActivity
    protected int neighbourPosition(int i, boolean z) {
        List<String> listIosgramCurrentOrder = iosgramCurrentOrder();
        ArrayList arrayList = new ArrayList();
        Iterator<String> it = listIosgramCurrentOrder.iterator();
        while (it.hasNext()) {
            int iIosgramPosition = iosgramPosition(it.next());
            IosTabBarView iosTabBarView = this.tabsView;
            if (iosTabBarView == null || iosTabBarView.getItem(Integer.valueOf(iIosgramPosition)) == null || this.tabsView.getItem(Integer.valueOf(iIosgramPosition)).getVisibility() != 8) {
                arrayList.add(Integer.valueOf(iIosgramPosition));
            }
        }
        int iIndexOf = arrayList.indexOf(Integer.valueOf(i));
        if (iIndexOf < 0) {
            return -1;
        }
        int i2 = iIndexOf + (z ? 1 : -1);
        if (i2 < 0 || i2 >= arrayList.size()) {
            return -1;
        }
        return ((Integer) arrayList.get(i2)).intValue();
    }

    @Override // org.telegram.ui.ViewPagerActivity
    protected WindowInsetsCompat onApplyWindowInsets(View view, WindowInsetsCompat windowInsetsCompat) {
        Insets defaultWindowInsets = AndroidUtilities.getDefaultWindowInsets(windowInsetsCompat, false);
        this.insetLeft = defaultWindowInsets.left;
        this.insetRight = defaultWindowInsets.right;
        this.navigationBarHeight = defaultWindowInsets.bottom;
        int i = windowInsetsCompat.getInsets(WindowInsetsCompat.Type.ime()).bottom;
        if (i != this.imeHeight) {
            this.imeHeight = i;
            checkUi_imeShift(true);
        }
        boolean zIsUpdateLayoutVisible = this.updateLayoutWrapper.isUpdateLayoutVisible();
        int iDp = zIsUpdateLayoutVisible ? AndroidUtilities.dp(44.0f) : 0;
        this.updateLayoutWrapper.setPadding(0, 0, 0, this.navigationBarHeight);
        int iBarTopFromBottomPx = IosTabBarMetrics.barTopFromBottomPx(this.navigationBarHeight) + iDp + AndroidUtilities.dp(8.0f);
        ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams) this.fadeView.getLayoutParams();
        if (marginLayoutParams.height != iBarTopFromBottomPx) {
            marginLayoutParams.height = iBarTopFromBottomPx;
            this.fadeView.setLayoutParams(marginLayoutParams);
        }
        int iMax = zIsUpdateLayoutVisible ? this.navigationBarHeight + iDp : 0;
        if (this.tabletLayout) {
            iMax = Math.max(iMax, IosTabBarMetrics.barTopFromBottomPx(this.navigationBarHeight) + AndroidUtilities.dp(8.0f));
        }
        ViewGroup.MarginLayoutParams marginLayoutParams2 = (ViewGroup.MarginLayoutParams) this.viewPager.getLayoutParams();
        if (marginLayoutParams2.bottomMargin != iMax || marginLayoutParams2.leftMargin != defaultWindowInsets.left || marginLayoutParams2.rightMargin != defaultWindowInsets.right) {
            marginLayoutParams2.leftMargin = defaultWindowInsets.left;
            marginLayoutParams2.rightMargin = defaultWindowInsets.right;
            marginLayoutParams2.bottomMargin = iMax;
            this.viewPager.setLayoutParams(marginLayoutParams2);
        }
        this.tabsViewWrapper.setPadding(defaultWindowInsets.left, 0, defaultWindowInsets.right, Math.max(0, IosTabBarMetrics.barBottomInsetPx(this.navigationBarHeight) - this.tabsView.getShadowPadding()));
        if (zIsUpdateLayoutVisible) {
            windowInsetsCompat = windowInsetsCompat.inset(0, 0, 0, this.navigationBarHeight);
        }
        checkUi_tabsPosition();
        checkUi_fadeView();
        return super.onApplyWindowInsets(view, windowInsetsCompat);
    }

    public void didReceivedNotification(int i, int i2, Object... objArr) {
        IUpdateLayout iUpdateLayout;
        IUpdateLayout iUpdateLayout2;
        boolean z = false;
        if (i == NotificationCenter.notificationsCountUpdated || i == NotificationCenter.updateInterfaces) {
            if (this.fragmentView != null && this.fragmentView.isAttachedToWindow()) {
                z = true;
            }
            checkUnreadCount(z);
            return;
        }
        if (i == NotificationCenter.appUpdateLoading) {
            IUpdateLayout iUpdateLayout3 = this.updateLayout;
            if (iUpdateLayout3 != null) {
                iUpdateLayout3.updateFileProgress(null);
                this.updateLayout.updateAppUpdateViews(this.currentAccount, true);
                return;
            }
            return;
        }
        if (i == NotificationCenter.fileLoaded) {
            String str = (String) objArr[0];
            if (SharedConfig.isAppUpdateAvailable() && FileLoader.getAttachFileName(SharedConfig.pendingAppUpdate.document).equals(str) && (iUpdateLayout2 = this.updateLayout) != null) {
                iUpdateLayout2.updateAppUpdateViews(this.currentAccount, true);
                return;
            }
            return;
        }
        if (i == NotificationCenter.fileLoadFailed) {
            String str2 = (String) objArr[0];
            if (SharedConfig.isAppUpdateAvailable() && FileLoader.getAttachFileName(SharedConfig.pendingAppUpdate.document).equals(str2) && (iUpdateLayout = this.updateLayout) != null) {
                iUpdateLayout.updateAppUpdateViews(this.currentAccount, true);
                return;
            }
            return;
        }
        if (i == NotificationCenter.fileLoadProgressChanged) {
            IUpdateLayout iUpdateLayout4 = this.updateLayout;
            if (iUpdateLayout4 != null) {
                iUpdateLayout4.updateFileProgress(objArr);
                return;
            }
            return;
        }
        if (i == NotificationCenter.appUpdateAvailable) {
            if (this.updateLayout == null || LaunchActivity.instance == null) {
                return;
            }
            this.updateLayout.updateAppUpdateViews(this.currentAccount, LaunchActivity.instance.getMainFragmentsStackSize() == 1);
            return;
        }
        if (i == NotificationCenter.needSetDayNightTheme) {
            clearAllHiddenFragments();
            return;
        }
        if (i == NotificationCenter.callTabsVisibleToggled) {
            boolean z2 = getUserConfig().showCallsTab;
            checkUi_callTabVisible(z2, true);
            if (z2) {
                return;
            }
            if (this.viewPager != null && this.viewPager.getCurrentPosition() == 1) {
                onIosTabSelected(2);
            }
            dropFragmentAtPosition(1);
            return;
        }
        if (i == NotificationCenter.mainUserInfoChanged) {
            checkUi_settingsTabAvatar();
        } else if (i == NotificationCenter.contactsPermissionBadgeCheck) {
            checkContactsTabBadge();
        }
    }

    public boolean onFragmentCreate() {
        this.observersGroup = NotificationCenter.getInstance(this.currentAccount).createObserversGroup(this).add(NotificationCenter.fileLoaded).add(NotificationCenter.fileLoadProgressChanged).add(NotificationCenter.fileLoadFailed).add(NotificationCenter.notificationsCountUpdated).add(NotificationCenter.updateInterfaces).add(NotificationCenter.callTabsVisibleToggled).add(NotificationCenter.mainUserInfoChanged).add(NotificationCenter.contactsPermissionBadgeCheck).addGlobal(NotificationCenter.appUpdateAvailable).addGlobal(NotificationCenter.appUpdateLoading).addGlobal(NotificationCenter.needSetDayNightTheme);
        return super.onFragmentCreate();
    }

    @Override // org.telegram.ui.ViewPagerActivity
    public void onFragmentDestroy() {
        IosgramTabEditor iosgramTabEditor = this.iosgramTabEditor;
        if (iosgramTabEditor != null && (iosgramTabEditor.getParent() instanceof ViewGroup)) {
            ((ViewGroup) this.iosgramTabEditor.getParent()).removeView(this.iosgramTabEditor);
            this.iosgramTabEditor = null;
        }
        Bulletin.removeDelegate(this);
        Bulletin.removeDelegate(this.contentView);
        NotificationCenter.ObserversGroup observersGroup = this.observersGroup;
        if (observersGroup != null) {
            observersGroup.removeAllObservers();
            this.observersGroup = null;
        }
        super.onFragmentDestroy();
    }

    public void onFactorChanged(int i, float f, float f2, FactorAnimator factorAnimator) {
        if (i == 0) {
            checkUi_tabsPosition();
            checkUi_fadeView();
        }
    }

    public void checkUi_fadeView() {
        if (this.viewPager == null || this.fadeView == null) {
            return;
        }
        this.viewPager.getPositionAnimated();
        float navigationBarThirdButtonsFactor = (1.0f - ((1.0f - AndroidUtilities.getNavigationBarThirdButtonsFactor(0.0f, 1.0f, this.navigationBarHeight)) * 0.0f)) * this.animatorTabsVisible.getFloatValue();
        if (this.tabletLayout) {
            navigationBarThirdButtonsFactor = 0.0f;
        }
        this.fadeView.setAlpha(navigationBarThirdButtonsFactor);
        this.fadeView.setTranslationY(AndroidUtilities.dp(48.0f) * 0.0f);
        this.fadeView.setVisibility(navigationBarThirdButtonsFactor > 0.0f ? 0 : 8);
    }

    public void checkUi_tabsPosition() {
        int i = -Math.max(this.updateLayoutWrapper.isUpdateLayoutVisible() ? AndroidUtilities.dp(44.0f) : 0, Math.round(this.imeShift));
        int iBarTopFromBottomPx = IosTabBarMetrics.barTopFromBottomPx(this.navigationBarHeight) + i + this.tabsView.getShadowPadding();
        float floatValue = this.animatorTabsVisible.getFloatValue();
        this.tabsViewWrapper.setTranslationY(AndroidUtilities.lerp(iBarTopFromBottomPx, i, floatValue));
        this.tabsView.setEnabled(floatValue >= 1.0f);
        this.tabsView.setVisibility(floatValue <= 0.0f ? 8 : 0);
    }

    private void checkUi_callTabVisible(boolean z, boolean z2) {
        if (this.tabsView != null) {
            if (IosgramTabs.isCustom()) {
                List listOrder = IosgramTabs.order();
                if (listOrder != null && z != listOrder.contains("calls") && z2) {
                    if (z) {
                        if (listOrder.size() < 5) {
                            listOrder.add(0, "calls");
                        }
                    } else if (listOrder.size() > 2) {
                        listOrder.remove("calls");
                    }
                    IosgramTabs.save(listOrder);
                }
                iosgramApplyTabs(z2);
                return;
            }
            this.tabsView.setItemVisible(1, z);
        }
    }

    private static int iosgramPosition(String str) {
        str.hashCode();
        str.hashCode();
        switch (str) {
            case "contacts":
                return 0;
            case "profile":
                return 4;
            case "feed":
                return 6;
            case "calls":
                return 1;
            case "music":
                return 5;
            case "saved":
                return 7;
            case "miniapp":
                return 8;
            case "settings":
                return 3;
            default:
                return 2;
        }
    }

    private void iosgramAddExtraItems() {
        IosTabItemView iosTabItemViewAddItem = this.tabsView.addItem(4, IosgramTabs.title("profile"), 0, 0);
        iosTabItemViewAddItem.setAvatar(this.currentAccount, getMessagesController().getUser(Long.valueOf(getUserConfig().getClientUserId())));
        iosTabItemViewAddItem.setVisibility(8);
        IosTabItemView iosTabItemViewAddItem2 = this.tabsView.addItem(5, IosgramTabs.title("music"), 0, 0);
        iosTabItemViewAddItem2.setStaticIcon(new IosgramMusicGlyph(19, 30, -16777216).setStrokeUnits(2.0f));
        iosTabItemViewAddItem2.setVisibility(8);
        IosTabItemView iosTabItemViewAddItem3 = this.tabsView.addItem(6, IosgramTabs.title("feed"), 0, 0);
        iosTabItemViewAddItem3.setStaticIcon(IosgramTabGlyph.forFeed());
        iosTabItemViewAddItem3.setVisibility(8);
        this.tabsView.addItem(7, IosgramTabs.title("saved"), 0, R.raw.saved_messages).setVisibility(8);
        IosTabItemView iosTabItemViewAddItem4 = this.tabsView.addItem(8, IosgramTabs.title("miniapp"), 0, 0);
        iosTabItemViewAddItem4.setStaticIcon(IosgramTabGlyph.forMiniApp(IosgramTabs.miniAppIconIndex()));
        iosTabItemViewAddItem4.setVisibility(8);
    }

    public List<String> iosgramStockOrder() {
        ArrayList arrayList = new ArrayList();
        if (IosConfig.appStoreTabBar()) {
            arrayList.add("contacts");
        }
        if (getUserConfig().showCallsTab) {
            arrayList.add("calls");
        }
        arrayList.add("chats");
        arrayList.add("settings");
        return arrayList;
    }

    public boolean iosgramTabVisible(String str) {
        return iosgramCurrentOrder().contains(str);
    }

    public List<String> iosgramCurrentOrder() {
        List<String> listOrder = IosgramTabs.order();
        return listOrder != null ? listOrder : iosgramStockOrder();
    }

    public void iosgramApplyTabs(boolean z) {
        if (this.tabsView != null) {
            List<String> listIosgramCurrentOrder = iosgramCurrentOrder();
            ArrayList arrayList = new ArrayList();
            Iterator<String> it = listIosgramCurrentOrder.iterator();
            while (it.hasNext()) {
                arrayList.add(Integer.valueOf(iosgramPosition(it.next())));
            }
            if (z) {
                this.tabsView.beginItemsTransition();
            }
            this.tabsView.setOrder(arrayList, z);
            int[] iArr = {0, 1, 2, 3, 4, 5, 6, 7, 8};
            for (int i = 0; i < 9; i++) {
                int i2 = iArr[i];
                this.tabsView.setItemVisible(Integer.valueOf(i2), arrayList.contains(Integer.valueOf(i2)));
            }
            checkUi_settingsTabAvatar();
            checkUi_searchButton();
            if (this.viewPager != null && this.tabsViewWrapper != null && !arrayList.contains(Integer.valueOf(this.viewPager.getCurrentPosition()))) {
                onIosTabSelected(2);
            }
            int[] iArr2 = {0, 1, 4, 5, 6, 7, 8};
            for (int i3 = 0; i3 < 7; i3++) {
                int i4 = iArr2[i3];
                if (!arrayList.contains(Integer.valueOf(i4)) && ((this.viewPager == null || this.viewPager.getCurrentPosition() != i4) && this.fragmentsArr.get(i4) != null)) {
                    dropFragmentAtPosition(i4);
                }
            }
        }
    }

    public IosTabItemView iosgramCreateEditorItem(String str) {
        int iIosgramPosition = iosgramPosition(str);
        IosTabItemView iosTabItemView = new IosTabItemView(getContext(), Integer.valueOf(iIosgramPosition));
        iosTabItemView.setTitle(IosgramTabs.title(str));
        boolean zIsReduceMotion = IosTabBarView.isReduceMotion();
        if (iIosgramPosition != 0) {
            if (iIosgramPosition != 1) {
                if (iIosgramPosition != 2) {
                    if (iIosgramPosition != 3) {
                        if (iIosgramPosition == 4) {
                            iosTabItemView.setAvatar(this.currentAccount, getMessagesController().getUser(Long.valueOf(getUserConfig().getClientUserId())));
                        } else if (iIosgramPosition == 5) {
                            iosTabItemView.setStaticIcon(new IosgramMusicGlyph(19, 30, -16777216).setStrokeUnits(2.0f));
                        } else if (iIosgramPosition == 6) {
                            iosTabItemView.setStaticIcon(IosgramTabGlyph.forFeed());
                        } else if (iIosgramPosition == 7) {
                            iosTabItemView.setLottie(R.raw.saved_messages);
                        } else if (iIosgramPosition == 8) {
                            iosTabItemView.setStaticIcon(IosgramTabGlyph.forMiniApp(IosgramTabs.miniAppIconIndex()));
                        }
                    } else if (zIsReduceMotion) {
                        iosTabItemView.setStaticIcon(ContextCompat.getDrawable(getContext(), R.drawable.ios_chat_list_tabs_iconsettings));
                    } else {
                        iosTabItemView.setLottie(R.raw.ios_tab_settings);
                    }
                } else if (zIsReduceMotion) {
                    iosTabItemView.setStaticIcon(ContextCompat.getDrawable(getContext(), R.drawable.ios_chat_list_tabs_iconchats));
                } else {
                    iosTabItemView.setLottie(R.raw.ios_tab_chats);
                }
            } else if (zIsReduceMotion) {
                iosTabItemView.setStaticIcon(ContextCompat.getDrawable(getContext(), R.drawable.ios_chat_list_tabs_iconcalls));
            } else {
                iosTabItemView.setLottie(R.raw.ios_tab_calls);
            }
        } else if (zIsReduceMotion) {
            iosTabItemView.setStaticIcon(ContextCompat.getDrawable(getContext(), R.drawable.ios_chat_list_tabs_iconcontacts));
        } else {
            iosTabItemView.setLottie(R.raw.ios_tab_contacts);
        }
        boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
        iosTabItemView.setColors(zIsCurrentThemeDark ? -1 : -16777216, getThemedColor(Theme.key_glass_tabSelected), zIsCurrentThemeDark);
        return iosTabItemView;
    }

    public void iosgramRefreshMiniAppTabItem() {
        IosTabItemView item;
        IosTabBarView iosTabBarView = this.tabsView;
        if (iosTabBarView == null || (item = iosTabBarView.getItem(8)) == null) {
            return;
        }
        item.setTitle(IosgramTabs.title("miniapp"));
        item.setStaticIcon(IosgramTabGlyph.forMiniApp(IosgramTabs.miniAppIconIndex()));
        this.tabsView.invalidate();
    }

    public void iosgramStartTabsEditing() {
        if (this.iosgramTabEditor != null || this.tabsView == null || this.contentView == null || getParentActivity() == null) {
            return;
        }
        if (this.tabsView.isSearchActive()) {
            this.tabsView.setSearchActive(false, false);
            TabFragmentDelegate currentVisibleFragment = getCurrentVisibleFragment();
            TabFragmentDelegate tabFragmentDelegate = currentVisibleFragment instanceof TabFragmentDelegate ? currentVisibleFragment : null;
            if (tabFragmentDelegate instanceof TabFragmentDelegate) {
                tabFragmentDelegate.onTabBarSearchDeactivated();
            }
        }
        this.animatorTabsVisible.setValue(true, false);
        checkUi_tabsPosition();
        IosgramHints.markShown("tabs_edit");
        View iosgramTabEditor = new IosgramTabEditor(getContext(), new IosgramTabEditor.Host() { // from class: org.telegram.ui.MainTabsActivity.26
            public IosTabItemView createItem(String str) {
                return MainTabsActivity.this.iosgramCreateEditorItem(str);
            }

            public List<String> stockOrder() {
                return MainTabsActivity.this.iosgramStockOrder();
            }

            public void onEditorFinished(List<String> list) {
                if (list == null) {
                    IosgramTabs.reset();
                } else if (!list.equals(MainTabsActivity.this.iosgramCurrentOrder()) || (!IosgramTabs.isCustom() && !list.equals(MainTabsActivity.this.iosgramStockOrder()))) {
                    IosgramTabs.save(list);
                }
                MainTabsActivity.this.iosgramApplyTabs(false);
                MainTabsActivity.this.tabsViewWrapper.animate().alpha(1.0f).setDuration(120L).start();
                View view = MainTabsActivity.this.iosgramTabEditor;
                MainTabsActivity.this.iosgramTabEditor = null;
                if (view == null || !(view.getParent() instanceof ViewGroup)) {
                    return;
                }
                ((ViewGroup) view.getParent()).removeView(view);
            }
        }, this.tabsView, iosgramCurrentOrder());
        this.iosgramTabEditor = iosgramTabEditor;
        ViewGroup viewGroup = (ViewGroup) getParentActivity().getWindow().getDecorView();
        FrameLayout frameLayout = this.tabsViewWrapper;
        if (frameLayout != null) {
            frameLayout.animate().cancel();
            this.tabsViewWrapper.setAlpha(0.0f);
        }
        try {
            int iMax = Math.max(1, viewGroup.getWidth() / 8);
            int iMax2 = Math.max(1, viewGroup.getHeight() / 8);
            Bitmap bitmapCreateBitmap = Bitmap.createBitmap(iMax, iMax2, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmapCreateBitmap);
            float f = iMax;
            canvas.scale(f / viewGroup.getWidth(), iMax2 / viewGroup.getHeight());
            viewGroup.draw(canvas);
            Utilities.stackBlurBitmap(bitmapCreateBitmap, Math.max(7, (int) (f / 40.0f)));
            iosgramTabEditor.setBackdrop(bitmapCreateBitmap);
        } catch (Throwable th) {
            FileLog.e(th);
        }
        try {
            viewGroup.addView(iosgramTabEditor, new FrameLayout.LayoutParams(-1, -1));
            iosgramTabEditor.setFocusable(true);
            iosgramTabEditor.setFocusableInTouchMode(true);
            iosgramTabEditor.requestFocus();
            iosgramTabEditor.show();
        } catch (Throwable th2) {
            FileLog.e(th2);
            this.iosgramTabEditor = null;
            FrameLayout frameLayout2 = this.tabsViewWrapper;
            if (frameLayout2 != null) {
                frameLayout2.setAlpha(1.0f);
            }
        }
    }

    public CharSequence iosgramEditTabsText() {
        String strT = IosgramConfig.t("Изменить вкладки", "Edit Tabs");
        if (IosgramHints.wasShown("tabs_edit")) {
            return strT;
        }
        SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder(strT);
        spannableStringBuilder.append((CharSequence) "  ");
        String strT2 = IosgramConfig.t("НОВОЕ", "NEW");
        FilterCreateActivity.NewSpan newSpan = new FilterCreateActivity.NewSpan(10.0f);
        newSpan.setText(strT2);
        newSpan.setColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
        int length = spannableStringBuilder.length();
        spannableStringBuilder.append((CharSequence) strT2);
        spannableStringBuilder.setSpan(newSpan, length, spannableStringBuilder.length(), 33);
        return spannableStringBuilder;
    }

    @Override // org.telegram.ui.ViewPagerActivity
    public ArrayList<ThemeDescription> getThemeDescriptions() {
        ArrayList<ThemeDescription> themeDescriptions = super.getThemeDescriptions();
        new ThemeDescription.ThemeDescriptionDelegate() { // from class: org.telegram.ui.MainTabsActivity.27
            public /* synthetic */ void onAnimationProgress(float f) {
                ThemeDescription.ThemeDescriptionDelegate.-CC.$default$onAnimationProgress(this, f);
            }

            public final void didSetColor() {
                MainTabsActivity.this.blur3_updateColors();
            }
        };
        return themeDescriptions;
    }

    private class MainTabsActivityControllerImpl implements MainTabsActivityController {
        private final DialogsActivity owner;

        MainTabsActivityControllerImpl(DialogsActivity dialogsActivity) {
            this.owner = dialogsActivity;
        }

        @Override // org.telegram.ui.MainTabsActivityController
        public void setTabsVisible(boolean z) {
            if (this.owner != MainTabsActivity.this.dialogsActivity) {
                return;
            }
            if (!z && MainTabsActivity.this.viewPager != null && MainTabsActivity.this.viewPager.getCurrentPosition() != 2) {
                z = true;
            }
            MainTabsActivity.this.animatorTabsVisible.setValue(z, true);
        }
    }

    public void iosRecheckTabsVisible() {
        DialogsActivity dialogsActivity;
        if (this.viewPager == null || this.tabsView == null || this.tabsViewWrapper == null || this.updateLayoutWrapper == null) {
            return;
        }
        if (this.viewPager.getCurrentPosition() == 2 && (dialogsActivity = this.dialogsActivity) != null && dialogsActivity.fragmentView != null) {
            this.dialogsActivity.iosCheckMainTabsVisible();
        } else {
            this.animatorTabsVisible.setValue(true, true);
        }
        FrameLayout frameLayout = this.tabsViewWrapper;
        if (frameLayout != null && frameLayout.getVisibility() != 0) {
            this.tabsViewWrapper.setVisibility(0);
        }
        FrameLayout frameLayout2 = this.tabsViewWrapper;
        if (frameLayout2 != null && frameLayout2.getAlpha() < 1.0f && this.iosgramTabEditor == null) {
            this.tabsViewWrapper.setAlpha(1.0f);
        }
        checkUi_tabsPosition();
    }

    public boolean canBeginSlide() {
        BaseFragment currentVisibleFragment = getCurrentVisibleFragment();
        return currentVisibleFragment != null && currentVisibleFragment.canBeginSlide();
    }

    public void onBeginSlide() {
        super.onBeginSlide();
        BaseFragment currentVisibleFragment = getCurrentVisibleFragment();
        if (currentVisibleFragment != null) {
            currentVisibleFragment.onBeginSlide();
        }
    }

    public void onSlideProgress(boolean z, float f) {
        BaseFragment currentVisibleFragment = getCurrentVisibleFragment();
        if (currentVisibleFragment != null) {
            currentVisibleFragment.onSlideProgress(z, f);
        }
    }

    public Animator getCustomSlideTransition(boolean z, boolean z2, float f) {
        BaseFragment currentVisibleFragment = getCurrentVisibleFragment();
        if (currentVisibleFragment != null) {
            return currentVisibleFragment.getCustomSlideTransition(z, z2, f);
        }
        return null;
    }

    public void prepareFragmentToSlide(boolean z, boolean z2) {
        BaseFragment currentVisibleFragment = getCurrentVisibleFragment();
        if (currentVisibleFragment != null) {
            currentVisibleFragment.prepareFragmentToSlide(z, z2);
        }
    }

    private void showAccountChangeHint() {
        if (this.accountSwitchHintShown) {
            return;
        }
        if (this.accountSwitchHint == null && HintsController.Hint.AccountSwitchHint.show()) {
            AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.MainTabsActivity.28
                @Override // java.lang.Runnable
                public final void run() {
                    MainTabsActivity.this.lambda$showAccountChangeHint$20();
                }
            }, 1500L);
        }
        this.accountSwitchHintShown = true;
    }

    public void lambda$showAccountChangeHint$20() {
        IosTabBarView iosTabBarView;
        IosTabItemView item;
        if (getContext() == null || (iosTabBarView = this.tabsView) == null || (item = iosTabBarView.getItem(3)) == null) {
            return;
        }
        float width = ((this.contentView.getWidth() - (((this.tabsView.getX() + this.tabsView.getTabsView().getX()) + item.getX()) + item.getWidth())) + (item.getWidth() / 2.0f)) / AndroidUtilities.density;
        HintView2 hintView2 = new HintView2(getContext(), 3);
        this.accountSwitchHint = hintView2;
        hintView2.setTranslationY((-this.navigationBarHeight) + AndroidUtilities.dp(4.0f));
        this.accountSwitchHint.setPadding(AndroidUtilities.dp(7.33f), 0, AndroidUtilities.dp(7.33f), 0);
        this.accountSwitchHint.setMultilineText(false);
        this.accountSwitchHint.setCloseButton(true);
        this.accountSwitchHint.setText(LocaleController.getString(R.string.SwitchAccountHint));
        this.accountSwitchHint.setJoint(1.0f, (-width) + 7.33f);
        this.contentView.addView((View) this.accountSwitchHint, (ViewGroup.LayoutParams) LayoutHelper.createFrame(-1, 100.0f, 87, 0.0f, 0.0f, 0.0f, (int) Math.ceil(IosTabBarMetrics.contentBottomInsetAdditionPx(this.navigationBarHeight) / AndroidUtilities.density)));
        this.accountSwitchHint.setOnHiddenListener(new Runnable() { // from class: org.telegram.ui.MainTabsActivity.29
            @Override // java.lang.Runnable
            public final void run() {
                MainTabsActivity.this.lambda$showAccountChangeHint$19();
            }
        });
        this.accountSwitchHint.setDuration(8000L);
        this.accountSwitchHint.show();
        HintsController.Hint.AccountSwitchHint.increment();
    }

    public void lambda$showAccountChangeHint$19() {
        AndroidUtilities.removeFromParent(this.accountSwitchHint);
    }

    private GlassSourceRenderNode getActiveTabSource() {
        GlassSettings currentGlassSettings = GlassEngine.getCurrentGlassSettings();
        if (currentGlassSettings.isBlurEnabled) {
            return (!currentGlassSettings.isLiquidGlassEnabled || Build.VERSION.SDK_INT < 33) ? this.iBlur3SourceTabFrosted : this.iBlur3SourceTabGlass;
        }
        return null;
    }

    public void blur3_onFragmentGlassCaptured() {
        GlassSourceRenderNode glassSourceRenderNode;
        if (Build.VERSION.SDK_INT < 31 || (glassSourceRenderNode = this.iBlur3SourceTabGlass) == null) {
            return;
        }
        glassSourceRenderNode.invalidateRenderer();
        this.iBlur3SourceTabFrosted.invalidateRenderer();
        blur3_invalidateBlur();
    }

    public void blur3_updateFragmentsGlass() {
        if (Build.VERSION.SDK_INT < 31 || this.iBlur3SourceTabGlass == null || this.contentView == null) {
            return;
        }
        UpdateLayoutWrapper updateLayoutWrapper = this.updateLayoutWrapper;
        int height = ((this.contentView.getHeight() - ((updateLayoutWrapper == null || !updateLayoutWrapper.isUpdateLayoutVisible()) ? 0 : AndroidUtilities.dp(44.0f))) - IosTabBarMetrics.barBottomInsetPx(this.navigationBarHeight)) - IosTabBarMetrics.barHeightPx();
        int size = this.fragmentsArr.size();
        for (int i = 0; i < size; i++) {
            BaseFragment baseFragment = this.fragmentsArr.valueAt(i).fragment;
            View view = baseFragment.fragmentView;
            if (view != null && view.getWidth() > 0 && (baseFragment instanceof TabFragmentDelegate)) {
                if (height >= view.getHeight()) {
                    baseFragment.setParentGlass((RectF) null, (Runnable) null);
                } else {
                    this.tabsCapturePosition.set(0.0f, height - AndroidUtilities.dp(1.0f), view.getWidth(), this.tabsView.getHeight() + height + AndroidUtilities.dp(1.0f));
                    baseFragment.setParentGlass(this.tabsCapturePosition, this.onFragmentGlassCaptured);
                }
            }
        }
    }

    public void blur3_invalidateBlur() {
        if (Build.VERSION.SDK_INT < 31 || this.iBlur3SourceTabGlass == null || this.fragmentView == null) {
            return;
        }
        int measuredWidth = this.fragmentView.getMeasuredWidth();
        int measuredHeight = this.fragmentView.getMeasuredHeight();
        blur3_updateFragmentsGlass();
        GlassSourceRenderNode activeTabSource = getActiveTabSource();
        if (activeTabSource != null) {
            activeTabSource.setSize(measuredWidth, measuredHeight);
            activeTabSource.updateDisplayListIfNeeded();
        }
    }

    public void blur3_updateFadeColors() {
        this.iBlur3SourceColor.setColor(getEstBackgroundColor());
        View view = this.fadeView;
        if (view != null) {
            view.invalidate();
        }
    }

    public void blur3_updateColors() {
        blur3_updateFadeColors();
        BlurredBackgroundDrawable blurredBackgroundDrawable = this.tabsViewBackground;
        if (blurredBackgroundDrawable != null) {
            blurredBackgroundDrawable.updateColors();
        }
        BlurredBackgroundDrawable blurredBackgroundDrawable2 = this.searchViewBackground;
        if (blurredBackgroundDrawable2 != null) {
            blurredBackgroundDrawable2.updateColors();
        }
        BlurredBackgroundDrawable blurredBackgroundDrawable3 = this.closeViewBackground;
        if (blurredBackgroundDrawable3 != null) {
            blurredBackgroundDrawable3.updateColors();
        }
        blur3_applyTabColors();
        blur3_invalidateBlur();
        View view = this.fadeView;
        if (view != null) {
            view.invalidate();
        }
        IosTabBarView iosTabBarView = this.tabsView;
        if (iosTabBarView != null) {
            iosTabBarView.invalidate();
        }
    }

    private void blur3_applyTabColors() {
        if (this.tabsView == null) {
            return;
        }
        boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
        this.tabsView.setColors(zIsCurrentThemeDark ? -1 : -16777216, getThemedColor(Theme.key_glass_tabSelected), zIsCurrentThemeDark);
    }

    public EdgeToEdgeSupportMode getEdgeToEdgeSupportMode() {
        return EdgeToEdgeSupportMode.FULL;
    }

    @Override // org.telegram.ui.ViewPagerActivity
    public void onThemeColorsChanged() {
        try {
            super.onThemeColorsChanged();
            blur3_updateColors();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    @Override // org.telegram.ui.ViewPagerActivity
    public void addThemeColorKeys(HashSet<Integer> hashSet) {
        super.addThemeColorKeys(hashSet);
        hashSet.add(Integer.valueOf(Theme.key_dialogBackground));
        hashSet.add(Integer.valueOf(Theme.key_windowBackgroundWhite));
    }
}
