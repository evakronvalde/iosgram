package org.telegram.ui.ios;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.GraySectionCell;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.SectionsScrollView;

/**
 * Universal Telegram-iOS 13.5 screen & form auto-styler.
 * Invoked from {@link BaseFragment#performCreateView(android.content.Context)} so legacy fragments
 * (old LinearLayout forms, ScrollView settings, and unsectioned settings RecyclerListViews)
 * automatically inherit iOS 13.5 inset grouped cards, borderless centered nav bars, and rounded-card inputs.
 */
public final class IosFragmentAutoStyler {

    private static final int CARD_RADIUS_DP = IosInsetGroups.RADIUS; // 26dp
    private static final int FIELD_RADIUS_DP = 14;
    private static final int SIDE_INSET_DP = IosInsetGroups.INSET; // 16dp

    private IosFragmentAutoStyler() {
    }

    private static boolean isExcludedFragment(BaseFragment fragment) {
        if (fragment == null) return true;
        final String cls = fragment.getClass().getName();
        return cls.endsWith(".ChatActivity")
            || cls.endsWith(".DialogsActivity")
            || cls.endsWith(".TopicsFragment")
            || cls.endsWith(".MainTabsActivity")
            || cls.endsWith(".ProfileActivity")
            || cls.endsWith(".ProfileActivity2")
            || cls.endsWith(".IosgramProfileV2Activity")
            || cls.endsWith(".IosgramMyMusicActivity")
            || cls.endsWith(".IosgramSavedTabFragment")
            || cls.endsWith(".IosgramMiniAppTabFragment")
            || cls.endsWith(".IosgramBrowser")
            || cls.endsWith(".IosgramQuickLook")
            || cls.endsWith(".IosgramGiftCatalogActivity")
            || cls.endsWith(".IosgramStickerCatalogActivity")
            // The payment form builds its own iOS inset groups in IosPaymentUi: carding every white row here turned
            // a two-row block («100 Звёзд» / «Итого») into two stacked 26 pt capsules with a pinched waist.
            || cls.endsWith(".PaymentFormActivity")
            || cls.endsWith(".IntroActivity")
            || cls.endsWith(".LoginActivity")
            || cls.endsWith(".CameraScanActivity")
            || cls.endsWith(".PhotoPickerActivity")
            || cls.endsWith(".PhotoAlbumPickerActivity")
            || cls.endsWith(".PhotoCropActivity")
            || cls.endsWith(".LocationActivity")
            || cls.endsWith(".WebviewActivity")
            || cls.contains(".Stories.")
            || cls.contains(".Gifts.")
            || cls.contains(".Stars.");
    }

    public static void apply(BaseFragment fragment, View root) {
        if (!IosInsetGroups.enabled() || fragment == null || root == null) {
            return;
        }

        // 1. Borderless centered iOS navigation bar on legacy ActionBar screens
        final ActionBar ab = fragment.getActionBar();
        if (ab != null && !isChatOrMainFragment(fragment)) {
            ab.setCastShadows(false);
            ab.setCenterTitleAndGlass(true);
        }

        if (isExcludedFragment(fragment)) {
            return;
        }

        // 2. Legacy LinearLayout / ScrollView form screens (e.g., ChangeNameActivity, ChangeBioActivity, ThemeSetUrlActivity)
        if (root instanceof LinearLayout) {
            styleLinearFormPage(fragment, (LinearLayout) root);
            return;
        }
        if (root instanceof ScrollView && !(root instanceof SectionsScrollView)) {
            final ScrollView sv = (ScrollView) root;
            if (sv.getChildCount() == 1 && sv.getChildAt(0) instanceof LinearLayout) {
                IosInsetGroups.page(sv);
                fragment.setHasOwnBackground(true);
                styleLinearFormChildren(fragment, (LinearLayout) sv.getChildAt(0));
                return;
            }
        }

        // 3. FrameLayout containers holding a ScrollView form or settings RecyclerListView
        if (root instanceof ViewGroup) {
            final ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                final View child = vg.getChildAt(i);
                if (child instanceof ScrollView && !(child instanceof SectionsScrollView)) {
                    final ScrollView sv = (ScrollView) child;
                    if (sv.getChildCount() == 1 && sv.getChildAt(0) instanceof LinearLayout) {
                        IosInsetGroups.page(vg);
                        fragment.setHasOwnBackground(true);
                        styleLinearFormChildren(fragment, (LinearLayout) sv.getChildAt(0));
                    }
                } else if (child instanceof LinearLayout && vg.getChildCount() <= 2) {
                    // Standalone form LinearLayout inside a FrameLayout wrapper
                    final LinearLayout ll = (LinearLayout) child;
                    if (ll.getOrientation() == LinearLayout.VERTICAL && hasFormChildren(ll)) {
                        IosInsetGroups.page(vg);
                        fragment.setHasOwnBackground(true);
                        styleLinearFormChildren(fragment, ll);
                    }
                } else if (child instanceof RecyclerListView) {
                    styleLegacySettingsListIfApplicable(fragment, vg, (RecyclerListView) child);
                }
            }
        }
    }

    private static boolean isChatOrMainFragment(BaseFragment fragment) {
        final String cls = fragment.getClass().getName();
        return cls.endsWith(".ChatActivity")
            || cls.endsWith(".DialogsActivity")
            || cls.endsWith(".TopicsFragment")
            || cls.endsWith(".MainTabsActivity");
    }

    private static boolean hasFormChildren(LinearLayout ll) {
        for (int i = 0; i < ll.getChildCount(); i++) {
            final View c = ll.getChildAt(i);
            if (c instanceof EditTextBoldCursor
                    || c instanceof ShadowSectionCell
                    || c instanceof TextInfoPrivacyCell
                    || c instanceof HeaderCell) {
                return true;
            }
            if (c instanceof ViewGroup && hasDirectUnderlineField((ViewGroup) c)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasDirectUnderlineField(ViewGroup vg) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            final View c = vg.getChildAt(i);
            if (c instanceof EditTextBoldCursor && ((EditTextBoldCursor) c).getLineColor() != 0) {
                return true;
            }
        }
        return false;
    }

    private static void styleLinearFormPage(BaseFragment fragment, LinearLayout root) {
        if (root.getOrientation() != LinearLayout.VERTICAL) {
            return;
        }
        IosInsetGroups.page(root);
        fragment.setHasOwnBackground(true);
        styleLinearFormChildren(fragment, root);
    }

    private static void styleLinearFormChildren(BaseFragment fragment, LinearLayout parent) {
        final Theme.ResourcesProvider rp = fragment.getResourceProvider();
        final int whiteColor = Theme.getColor(Theme.key_windowBackgroundWhite, rp);

        for (int i = 0; i < parent.getChildCount(); i++) {
            final View child = parent.getChildAt(i);
            if (child instanceof ShadowSectionCell || child instanceof GraySectionCell || child instanceof TextInfoPrivacyCell) {
                IosInsetGroups.plain(child);
                continue;
            }
            if (child instanceof HeaderCell) {
                IosInsetGroups.plain(child);
                continue;
            }
            if (child instanceof EditTextBoldCursor) {
                styleStandaloneEditField((EditTextBoldCursor) child, rp);
                continue;
            }
            if (child instanceof ViewGroup) {
                final ViewGroup block = (ViewGroup) child;
                if (hasWhiteBlockBackground(block, whiteColor)) {
                    IosInsetGroups.card(block, rp);
                    hideInternalUnderlines(block);
                } else if (hasDirectUnderlineField(block) && block.getChildCount() <= 3) {
                    styleFieldContainerCard(block, rp);
                }
            }
        }
    }

    private static boolean hasWhiteBlockBackground(View view, int whiteColor) {
        final Drawable bg = view.getBackground();
        if (bg instanceof ColorDrawable) {
            return ((ColorDrawable) bg).getColor() == whiteColor;
        }
        return false;
    }

    private static void hideInternalUnderlines(ViewGroup block) {
        for (int i = 0; i < block.getChildCount(); i++) {
            final View c = block.getChildAt(i);
            if (c instanceof EditTextBoldCursor) {
                final EditTextBoldCursor et = (EditTextBoldCursor) c;
                et.setLineHidden(true);
                et.setTypeface(IosFonts.regular());
                et.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            } else if (c instanceof ViewGroup) {
                hideInternalUnderlines((ViewGroup) c);
            }
        }
    }

    private static void styleStandaloneEditField(EditTextBoldCursor field, Theme.ResourcesProvider rp) {
        field.setLineHidden(true);
        field.setTypeface(IosFonts.regular());
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        field.setGravity((org.telegram.messenger.LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        field.setPadding(dp(16), dp(12), dp(16), dp(12));
        field.setMinHeight(dp(50));

        final int white = Theme.getColor(Theme.key_windowBackgroundWhite, rp);
        ThemeBind.fillBackground(field, Theme.createRoundRectDrawable(dp(FIELD_RADIUS_DP), white), ThemeBind.of(Theme.key_windowBackgroundWhite), rp);
        field.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(FIELD_RADIUS_DP));
            }
        });
        field.setClipToOutline(true);

        final ViewGroup.LayoutParams lp = field.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            final ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            if (lp.height > 0 && lp.height < dp(48)) {
                lp.height = dp(50);
            }
            mlp.leftMargin = dp(SIDE_INSET_DP);
            mlp.rightMargin = dp(SIDE_INSET_DP);
            if (mlp.topMargin < dp(12)) {
                mlp.topMargin = dp(12);
            }
            field.setLayoutParams(mlp);
        }
    }

    private static void styleFieldContainerCard(ViewGroup container, Theme.ResourcesProvider rp) {
        final int white = Theme.getColor(Theme.key_windowBackgroundWhite, rp);
        ThemeBind.fillBackground(container, Theme.createRoundRectDrawable(dp(FIELD_RADIUS_DP), white), ThemeBind.of(Theme.key_windowBackgroundWhite), rp);
        container.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(FIELD_RADIUS_DP));
            }
        });
        container.setClipToOutline(true);
        container.setPadding(dp(16), dp(10), dp(16), dp(10));

        final ViewGroup.LayoutParams lp = container.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            final ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            mlp.leftMargin = dp(SIDE_INSET_DP);
            mlp.rightMargin = dp(SIDE_INSET_DP);
            container.setLayoutParams(mlp);
        }
        hideInternalUnderlines(container);
    }

    /**
     * Safely locates a primary full-bleed vertical RecyclerListView inside a legacy BaseFragment
     * that has not explicitly overridden getListViewForSimpleGlass(), so the uniform iOS progressive
     * scroll-edge blur header applies automatically on scroll across every standard list screen.
     */
    public static RecyclerListView findAutoHeaderBlurList(BaseFragment fragment, android.widget.FrameLayout root) {
        if (!IosInsetGroups.enabled() || fragment == null || root == null) {
            return null;
        }
        if (isChatOrMainFragment(fragment) || isExcludedFragment(fragment)) {
            return null;
        }
        final String cls = fragment.getClass().getName();
        if (cls.contains(".Wallet.") || cls.contains(".web.") || cls.contains(".Call")
                || cls.contains(".VoIP") || cls.contains(".Payment") || cls.contains(".Passport")
                || cls.contains(".GroupCall") || cls.endsWith(".DialogsActivity")
                || cls.endsWith(".TopicsFragment") || cls.endsWith(".MediaActivity")
                || cls.endsWith(".Components.MediaActivity") || cls.endsWith(".ChannelBoostLayout")
                || cls.endsWith(".StatisticActivity") || cls.endsWith(".ChannelMonetizationLayout")
                || cls.endsWith(".ChatUsersActivity") || cls.endsWith(".StickerPreviewViewer")
                || cls.endsWith(".ArticleViewer") || cls.endsWith(".ThemePreviewActivity")) {
            return null;
        }
        final ActionBar ab = fragment.getActionBar();
        if (ab == null || fragment.getSimpleActionBar() != null || !ab.shouldAddToContainer()) {
            return null;
        }
        // Only auto-attach for clean single-list containers without custom top toolbars/tabs
        if (root.getChildCount() == 0 || root.getChildCount() > 4) {
            return null;
        }
        RecyclerListView candidate = null;
        for (int i = 0; i < root.getChildCount(); i++) {
            final View c = root.getChildAt(i);
            if (c instanceof RecyclerListView) {
                final RecyclerListView rlv = (RecyclerListView) c;
                final ViewGroup.LayoutParams lp = rlv.getLayoutParams();
                if (lp == null || lp.width != ViewGroup.LayoutParams.MATCH_PARENT || lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                    return null;
                }
                if (lp instanceof ViewGroup.MarginLayoutParams && ((ViewGroup.MarginLayoutParams) lp).topMargin > 0) {
                    return null;
                }
                if (rlv.getPaddingTop() > dp(16)) {
                    return null;
                }
                if (candidate != null) {
                    return null; // multiple full-bleed lists (e.g., dual search/filter lists)
                }
                candidate = rlv;
            } else if (c.getClass().getSimpleName().contains("Tab") || c.getClass().getSimpleName().contains("Search")) {
                return null;
            }
        }
        return candidate;
    }

    private static void styleLegacySettingsListIfApplicable(BaseFragment fragment, ViewGroup parent, RecyclerListView listView) {
        attachMarqueeToList(listView);
        if (listView.hasSections()) {
            return;
        }
        final String cls = fragment.getClass().getSimpleName();
        // Only apply automatic inset-grouped sections to settings/management lists, never pickers or grids
        if (cls.endsWith("SettingsActivity")
                || cls.endsWith("ControlActivity")
                || cls.endsWith("ExceptionsActivity")
                || cls.equals("EditWidgetActivity")) {
            listView.setSections();
            IosInsetGroups.page(parent);
            fragment.setHasOwnBackground(true);
        }
    }

    private static final int TAG_MARQUEE_LIST = 0x494F5302;

    private static void attachMarqueeToList(RecyclerListView listView) {
        if (listView == null || Boolean.TRUE.equals(listView.getTag(TAG_MARQUEE_LIST))) {
            return;
        }
        listView.setTag(TAG_MARQUEE_LIST, Boolean.TRUE);
        listView.addOnChildAttachStateChangeListener(new androidx.recyclerview.widget.RecyclerView.OnChildAttachStateChangeListener() {
            @Override
            public void onChildViewAttachedToWindow(@androidx.annotation.NonNull View view) {
                IosMarquee.applyToTree(view);
            }

            @Override
            public void onChildViewDetachedFromWindow(@androidx.annotation.NonNull View view) {
            }
        });
    }
}
