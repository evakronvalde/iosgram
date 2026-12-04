package org.telegram.ui.ios;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.ApplicationLoader;

import java.util.HashMap;
import java.util.Locale;

/**
 * Access to the iOS icon set converted by tools/pdf2vector.py.
 *
 * Every vector imageset of the Telegram-iOS asset catalogs (submodules/TelegramUI/Images.xcassets and the
 * per-module catalogs) exists as res/drawable/ios_&lt;catalog path&gt;.xml, e.g.
 * "Chat List/Tabs/IconChats" -> R.drawable.ios_chat_list_tabs_iconchats. The full list with the source PDF and size
 * is research/design-system/icons-index.tsv. Prefer R.drawable.ios_* directly in code; this helper exists for code
 * that is ported 1:1 from Swift and refers to assets by their catalog name (UIImage(bundleImageName:)).
 *
 * iOS draws most of these as template images and tints them with generateTintedImage(image:color:) — the
 * Android equivalent is {@link #tinted(String, int)} (SRC_IN colour filter on a mutated drawable).
 */
public final class IosIcons {

    private IosIcons() {
    }

    private static final HashMap<String, Integer> ids = new HashMap<>();

    /** "Chat List/Tabs/IconChats" -> "ios_chat_list_tabs_iconchats" (same rule as pdf2vector.res_name). */
    /** #52 + 32c UIB-37: Android ⋮ (ic_ab_other) → iOS «⋯ in a circle», plus secondary header icons → iOS 1.33pt vectors. */
    public static int navMore(int resId) {
        if (!org.telegram.ui.ios.chat.IosChatMetrics.ENABLED) {
            return resId;
        }
        if (resId == org.telegram.messenger.R.drawable.ic_ab_other) {
            return org.telegram.messenger.R.drawable.ios_chat_list_navigationmore;
        }
        if (resId == org.telegram.messenger.R.drawable.outline_header_search) {
            return org.telegram.messenger.R.drawable.ios_navigation_search;
        }
        return org.telegram.ui.ios.chat.IosContextMenu.icon(resId);
    }

    public static String resourceName(String iosAssetName) {
        String s = iosAssetName.toLowerCase(Locale.ROOT);
        if (s.endsWith(".imageset")) {
            s = s.substring(0, s.length() - ".imageset".length());
        }
        StringBuilder b = new StringBuilder("ios_");
        boolean pendingSep = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
            if (ok) {
                if (pendingSep && b.length() > 4) {
                    b.append('_');
                }
                pendingSep = false;
                b.append(c);
            } else {
                pendingSep = true;
            }
        }
        return b.toString();
    }

    /** Drawable resource id for an iOS asset name, 0 when the asset has no vector counterpart. */
    public static int id(String iosAssetName) {
        Integer cached = ids.get(iosAssetName);
        if (cached != null) {
            return cached;
        }
        Context ctx = ApplicationLoader.applicationContext;
        int id = ctx.getResources().getIdentifier(resourceName(iosAssetName), "drawable", ctx.getPackageName());
        ids.put(iosAssetName, id);
        return id;
    }

    public static Drawable get(String iosAssetName) {
        int id = id(iosAssetName);
        return id == 0 ? null : ContextCompat.getDrawable(ApplicationLoader.applicationContext, id);
    }

    /** Template rendering (iOS generateTintedImage): every opaque pixel gets {@code color}. */
    public static Drawable tinted(String iosAssetName, int color) {
        Drawable d = get(iosAssetName);
        return d == null ? null : tint(d, color);
    }

    public static Drawable tinted(int resId, int color) {
        Drawable d = ContextCompat.getDrawable(ApplicationLoader.applicationContext, resId);
        return d == null ? null : tint(d, color);
    }

    public static Drawable tint(Drawable d, int color) {
        d = d.mutate();
        d.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        return d;
    }
}
