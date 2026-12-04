package org.telegram.ui.ios;

import android.util.SparseIntArray;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeColors;

/**
 * iOS builtin themes on top of Android's theme engine.
 *
 * <p>Android's builtin themes already correspond 1:1 to the iOS builtin references through the server base themes
 * ({@code Theme.getBaseThemeKey}): "Blue" = classic = iOS <b>dayClassic</b>, "Day" = iOS <b>day</b>, "Night" = iOS
 * <b>night</b>, "Dark Blue" = tinted = iOS <b>nightAccent</b>. {@link #configure} swaps their theme files for the
 * generated iOS ones ({@code assets/ios_*.attheme}, see {@code tools/gen_android_themes.py}) and their accent lists
 * for the iOS palette ({@code PresentationThemeBaseColor}). Keys, names, server mapping, chat themes, accent
 * persistence and every Theme API keep working unchanged.</p>
 *
 * <p>Defaults follow {@code PresentationThemeSettings.defaultSettings}: day theme dayClassic, automatic switch
 * trigger {@code .system} to night (Android already defaults to AUTO_NIGHT_TYPE_SYSTEM on API 29+).</p>
 */
public final class IosThemes {

    private IosThemes() {}

    /** Master switch for the iOS builtin palettes. */
    public static final boolean ENABLED = true;

    /** iOS automaticThemeSwitchSetting.theme = .builtin(.night). */
    public static final String DEFAULT_NIGHT_THEME = "Night";

    private static IosThemeData.Palette paletteFor(String name) {
        if (name == null) return null;
        switch (name) {
            case "Blue": return IosThemeData.DAY_CLASSIC;
            case "Day": return IosThemeData.DAY;
            case "Night": return IosThemeData.NIGHT;
            case "Dark Blue": return IosThemeData.NIGHT_TINTED;
        }
        return null;
    }

    /** Called from Theme's static initializer for every builtin, right before its accents are sorted. */
    public static void configure(Theme.ThemeInfo info) {
        if (!ENABLED || info == null) return;
        IosThemeData.Palette p = paletteFor(info.name);
        if (p == null) return;
        info.assetName = p.asset;
        info.applyIosPalette(p.accent, p.my, p.myG1, p.myG2, p.bg, p.g1, p.g2, p.g3, p.ids, p.slug, p.rot, p.intensity,
                p.baseAccent, p.previewBg, p.previewIn, p.previewOut);
    }

    /**
     * ThemeAccent.fillAccentColors recomputes a few colours (selection, link highlight, submenu separator…) even for
     * the theme's own accent. For the untouched iOS default accent the theme file holds the exact iOS value, so put
     * it back.
     */
    public static void restoreLockedKeys(Theme.ThemeAccent accent, SparseIntArray noAccent, SparseIntArray colors) {
        if (!ENABLED || accent == null || accent.parentTheme == null || !accent.parentTheme.iosPalette) return;
        if (accent.accentColor != accent.parentTheme.accentBaseColor || accent.accentColor2 != 0 || accent.myMessagesAccentColor != 0) return;
        if (accent.info != null) return; // cloud theme accent
        for (String name : IosThemeData.LOCKED_KEYS) {
            int key = ThemeColors.stringKeyToInt(name);
            if (key < 0) continue;
            int idx = noAccent.indexOfKey(key);
            if (idx >= 0) {
                colors.put(key, noAccent.valueAt(idx));
            }
        }
    }

    /** Which iOS token table matches the active Android theme. */
    public static int currentTokenTheme() {
        Theme.ThemeInfo info = Theme.getActiveTheme();
        if (info != null) {
            switch (info.name == null ? "" : info.name) {
                case "Blue": return IosColorTokens.THEME_DAY_CLASSIC;
                case "Day": return IosColorTokens.THEME_DAY;
                case "Night": return IosColorTokens.THEME_NIGHT;
                case "Dark Blue": return IosColorTokens.THEME_NIGHT_TINTED;
            }
        }
        return Theme.isCurrentThemeDark() ? IosColorTokens.THEME_NIGHT : IosColorTokens.THEME_DAY_CLASSIC;
    }
}
