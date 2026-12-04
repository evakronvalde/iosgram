package org.telegram.ui.ios;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Outline;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;

/**
 * #55 (29g): iOS «inset grouped» lists for the old LinearLayout screens (channel / group creation and settings):
 * the full-width white blocks become rounded cards (16 pt side insets, r 26 — iOS 26 ListSectionNode) on the black
 * page, the gray shadow dividers and footers become plain gaps / footnotes.
 */
public final class IosInsetGroups {

    public static final int INSET = 16, RADIUS = 26;

    private IosInsetGroups() {
    }

    public static boolean enabled() {
        return org.telegram.ui.ios.chat.IosChatMetrics.ENABLED;
    }

    /** A white block → a rounded inset card. */
    public static void card(View view, Theme.ResourcesProvider resourcesProvider) {
        if (!enabled() || view == null) {
            return;
        }
        ThemeBind.clear(view);
        final int white = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
        ThemeBind.fillBackground(view, Theme.createRoundRectDrawable(dp(RADIUS), white), ThemeBind.of(Theme.key_windowBackgroundWhite), resourcesProvider);
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(RADIUS));
            }
        });
        view.setClipToOutline(true);
        inset(view);
    }

    /** Side insets only (e.g. a header / footer aligned with the card text). */
    public static void inset(View view) {
        final ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            final ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            mlp.leftMargin = Math.max(mlp.leftMargin, dp(INSET));
            mlp.rightMargin = Math.max(mlp.rightMargin, dp(INSET));
            view.setLayoutParams(mlp);
        }
    }

    /** Shadow dividers, footers, section headers: no background, the page shows through. */
    public static void plain(View view) {
        if (!enabled() || view == null) {
            return;
        }
        ThemeBind.clear(view);
        view.setBackground(null);
    }

    /** The page behind the cards: iOS black (night) / grouped gray (day) = windowBackgroundGray. */
    public static void page(View view) {
        if (!enabled() || view == null) {
            return;
        }
        ThemeBind.clear(view);
        ThemeBind.backgroundColor(view, Theme.key_windowBackgroundGray);
    }

    /**
     * #55 (29g): the default page of fragments without their own background. iOS plain lists use
     * list.plainBackgroundColor — black in night, white in day — while Android's windowBackgroundWhite
     * is the iOS block colour (1C1C1D) and turned whole screens gray. chats_menuBackground carries exactly
     * plainBackgroundColor in the iOS themes.
     */
    public static int plainPageKey() {
        return enabled() ? Theme.key_chats_menuBackground : Theme.key_windowBackgroundWhite;
    }
}
