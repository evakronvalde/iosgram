package org.telegram.ui.ios.tabbar;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;

/**
 * Pixel helpers for the iOS root tab bar shared by MainTabsActivity and the tab pages (glass capture rects,
 * bottom paddings). See IosTabBarLayout for the point-based iOS math.
 */
public final class IosTabBarMetrics {

    private IosTabBarMetrics() {}

    public static boolean isLandscape() {
        final android.util.DisplayMetrics dm = ApplicationLoader.applicationContext.getResources().getDisplayMetrics();
        return dm.widthPixels > dm.heightPixels;
    }

    /** True for the iOS 27 portrait system layout (62pt bar). */
    public static boolean isSystemLayout() {
        return !isLandscape();
    }

    /** Glass capsule height in px. */
    public static int barHeightPx() {
        if (!isLandscape()) {
            return AndroidUtilities.dp(IosTabBarLayout.SYSTEM_BAR_THICKNESS);
        }
        if (!AndroidUtilities.isTablet()) {
            return AndroidUtilities.dp(IosTabBarLayout.COMPACT_ITEM_THICKNESS + IosTabBarLayout.INNER_INSET * 2f);
        }
        return AndroidUtilities.dp(IosTabBarLayout.BAR_THICKNESS);
    }

    /** Distance from the bottom of the window to the bottom of the capsule, in px. */
    public static int barBottomInsetPx(int navigationBarHeightPx) {
        final float nav = navigationBarHeightPx / AndroidUtilities.density;
        if (isSystemLayout()) {
            return AndroidUtilities.dp(IosTabBarLayout.systemBottomInset(nav));
        }
        // tabBarFloatingBottomInset: max(bottomInset, 8)
        return AndroidUtilities.dp(Math.max(nav, 8f));
    }

    /** Top of the capsule measured from the bottom of the window, in px. */
    public static int barTopFromBottomPx(int navigationBarHeightPx) {
        return barBottomInsetPx(navigationBarHeightPx) + barHeightPx();
    }

    /**
     * TabBarControllerNode.updateImpl returns `layout.size.height − tabBarFrame.minY` as the child controllers'
     * intrinsicInsets.bottom: the bar height plus its bottom inset, with no extra margin. Android pages pad by
     * navigationBarHeight + addition, so the addition is that distance minus the navigation bar inset.
     */
    public static int contentBottomInsetAdditionPx(int navigationBarHeightPx) {
        return Math.max(0, barTopFromBottomPx(navigationBarHeightPx) - navigationBarHeightPx);
    }
}
