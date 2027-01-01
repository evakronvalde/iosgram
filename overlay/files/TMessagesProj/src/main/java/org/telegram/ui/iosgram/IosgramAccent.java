package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.EmojiThemes;
import org.telegram.ui.ActionBar.Theme;

/**
 * #72 M11: quick accent colour — iOS presets (PresentationThemeBaseColor) or any colour from the colour field.
 * The colour goes into one own accent per base theme (created once as a copy of the current one, then reused), so the
 * wallpaper and bubbles of the current theme stay and only the accent changes.
 */
public final class IosgramAccent {

    /** iOS Telegram accent colours: blue, cyan, green, pink, orange, purple, red, yellow, gray. */
    public static final int[] PRESETS = {0xFF007AFF, 0xFF00C2ED, 0xFF29B327, 0xFFEB6CA4, 0xFFF08200, 0xFF9472EE, 0xFFD33213, 0xFFEDB400, 0xFF6D839E};

    private IosgramAccent() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram", Context.MODE_PRIVATE);
    }

    // #73 N15: all coloured settings squares in the accent colour (white glyph, accent gradient)
    private static Boolean accentIcons;

    public static boolean accentIcons() {
        if (accentIcons == null) {
            try {
                accentIcons = prefs().getBoolean("accent_icons", false);
            } catch (Throwable e) {
                return false;
            }
        }
        return accentIcons;
    }

    public static void setAccentIcons(boolean value) {
        accentIcons = value;
        prefs().edit().putBoolean("accent_icons", value).apply();
    }

    public static boolean available() {
        final Theme.ThemeInfo theme = Theme.getActiveTheme();
        return theme != null && theme.themeAccents != null && theme.themeAccentsMap != null && theme.getAccent(false) != null;
    }

    public static int current() {
        try {
            final Theme.ThemeInfo theme = Theme.getActiveTheme();
            final Theme.ThemeAccent accent = theme != null ? theme.getAccent(false) : null;
            if (accent != null && accent.accentColor != 0) return accent.accentColor | 0xFF000000;
        } catch (Exception ignore) {
        }
        return org.telegram.ui.ios.IosColors.accent();
    }

    /** The last colour picked in the colour field (shown as its own circle). */
    public static int lastCustom() {
        return prefs().getInt("accent_last_custom", 0);
    }

    // ---- #73 N6: the colour of own messages, separate from the accent ----------------------------------------------

    /** {solid or first gradient colour, second gradient colour}; {0, 0} = follow the accent. */
    public static final int[][] BUBBLES = {
        {0, 0},
        {0xFF007AFF, 0}, {0xFF34C759, 0}, {0xFFAF52DE, 0}, {0xFFFF2D55, 0}, {0xFFFF9500, 0}, {0xFF8E8E93, 0},
        {0xFF5AC8FA, 0xFF007AFF}, {0xFFFF6FD8, 0xFF7B5CFA}, {0xFFFFB347, 0xFFFF5E62}, {0xFF43E97B, 0xFF1FA2FF}, {0xFFB24592, 0xFFF15F79},
    };

    private static String scopeFor(Theme.ThemeAccent accent) {
        if (accent == null || accent.parentTheme == null) return null;
        return accent.parentTheme.getKey() + "_" + accent.id;
    }

    private static Theme.ThemeAccent activeAccent() {
        try {
            final Theme.ThemeInfo theme = Theme.getActiveTheme();
            return theme != null ? theme.getAccent(false) : null;
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static boolean matchesLegacyOwnAccent(Theme.ThemeAccent accent) {
        if (accent == null || accent.parentTheme == null || accent.id < 100) return false;
        return prefs().getInt("accent_own_id_" + accent.parentTheme.getKey(), -1) == accent.id;
    }

    private static String bubbleFollowKey(Theme.ThemeAccent accent) {
        final String s = scopeFor(accent);
        return s != null ? "bubble_follow_" + s : null;
    }

    private static String bubbleC1Key(Theme.ThemeAccent accent) {
        final String s = scopeFor(accent);
        return s != null ? "bubble_c1_" + s : null;
    }

    private static String bubbleC2Key(Theme.ThemeAccent accent) {
        final String s = scopeFor(accent);
        return s != null ? "bubble_c2_" + s : null;
    }

    private static String inBubbleKey(Theme.ThemeAccent accent) {
        final String s = scopeFor(accent);
        return s != null ? "in_bubble_" + s : null;
    }

    private static String inBubble2Key(Theme.ThemeAccent accent) {
        final String s = scopeFor(accent);
        return s != null ? "in_bubble2_" + s : null;
    }

    /**
     * #76 Q13: «как акцент» is now explicit — the bubbles take exactly the accent colour. (With myMessages* = 0 the
     * engine hue-shifted the theme bubble, which on dark themes gave the grey / black bubbles.)
     */
    public static boolean followAccent() {
        try {
            final SharedPreferences p = prefs();
            final Theme.ThemeAccent accent = activeAccent();
            final String sk = bubbleFollowKey(accent);
            if (sk != null && p.contains(sk)) return p.getBoolean(sk, true);
            if (matchesLegacyOwnAccent(accent) && p.contains("bubble_follow")) {
                return p.getBoolean("bubble_follow", true);
            }
            return accent == null || accent.myMessagesAccentColor == 0;
        } catch (Throwable e) {
            return true;
        }
    }

    public static int[] currentBubbles() {
        if (followAccent()) return new int[]{0, 0};
        try {
            final Theme.ThemeAccent accent = Theme.getActiveTheme().getAccent(false);
            if (accent != null) {
                final int c1 = accent.myMessagesAccentColor, g1 = accent.myMessagesGradientAccentColor1;
                return new int[]{c1, g1 == 0 || (g1 | 0xFF000000) == (c1 | 0xFF000000) ? 0 : g1};
            }
        } catch (Exception ignore) {
        }
        return new int[]{0, 0};
    }

    public static int lastCustomBubble() {
        return prefs().getInt("bubble_last_custom", 0);
    }

    public static int lastCustomBubble2() {
        return prefs().getInt("bubble_last_custom2", 0);
    }

    // ---- #76 Q13: the colour of incoming messages -------------------------------------------------------------------

    /** 0 = the theme's own colour. */
    public static final int[] IN_PRESETS = {0, 0xFF262628, 0xFF3A3A3C, 0xFF1F2A44, 0xFF2B1F44, 0xFF1E3B2C, 0xFFE9E9EB, 0xFFDCEBFF, 0xFFF3E6FF};

    private static Integer inBubbleCache;

    public static int inBubble() {
        return inBubbleFor(activeAccent());
    }

    private static int inBubbleFor(Theme.ThemeAccent accent) {
        try {
            final SharedPreferences p = prefs();
            final String sk = inBubbleKey(accent);
            if (sk != null && p.contains(sk)) return p.getInt(sk, 0);
            if (matchesLegacyOwnAccent(accent) && p.contains("in_bubble")) {
                return p.getInt("in_bubble", 0);
            }
        } catch (Throwable ignore) {
        }
        return 0;
    }

    /** #77 R14: the second colour of an incoming gradient (0 = solid). */
    public static int inBubble2() {
        return inBubble2For(activeAccent());
    }

    private static int inBubble2For(Theme.ThemeAccent accent) {
        try {
            if (inBubbleFor(accent) == 0) return 0;
            final SharedPreferences p = prefs();
            final String sk = inBubble2Key(accent);
            if (sk != null && p.contains(sk)) return p.getInt(sk, 0);
            if (matchesLegacyOwnAccent(accent)) {
                return p.getInt("in_bubble2", 0);
            }
        } catch (Throwable ignore) {
        }
        return 0;
    }

    /** #77 R14: incoming presets {c1, c2}: 0 = the theme's colour, then solid colours, then gradients. */
    public static final int[][] IN_PAIRS = {
        {0, 0}, {0xFF262628, 0}, {0xFF3A3A3C, 0}, {0xFF1F2A44, 0}, {0xFF2B1F44, 0}, {0xFF1E3B2C, 0}, {0xFFE9E9EB, 0}, {0xFFDCEBFF, 0},
        {0xFF2C3E50, 0xFF4A235A}, {0xFF1D2B64, 0xFF3A6073}, {0xFF3C1053, 0xFFAD5389}, {0xFFE0EAFC, 0xFFCFDEF3},
    };

    public static int lastCustomIn2() {
        return prefs().getInt("in_bubble_last_custom2", 0);
    }

    public static void setInBubble(int color, int color2, boolean custom) {
        final int c2 = color == 0 || color2 == 0 ? 0 : color2 | 0xFF000000;
        final Theme.ThemeInfo theme = Theme.getActiveTheme();
        final Theme.ThemeAccent accent = theme != null ? ownAccent(theme) : null;
        final SharedPreferences.Editor e = prefs().edit();
        if (accent != null) {
            e.putInt(inBubble2Key(accent), c2);
        } else {
            e.putInt("in_bubble2", c2);
        }
        if (custom && color != 0) e.putInt("in_bubble_last_custom2", c2);
        e.apply();
        setInBubble(color, custom);
    }

    public static int lastCustomIn() {
        return prefs().getInt("in_bubble_last_custom", 0);
    }

    public static void setInBubble(int color, boolean custom) {
        final int c = color == 0 ? 0 : color | 0xFF000000;
        inBubbleCache = c;
        final Theme.ThemeInfo theme = Theme.getActiveTheme();
        final Theme.ThemeAccent curAccent = theme != null ? theme.getAccent(false) : null;
        final Theme.ThemeAccent accent = theme != null ? ownAccent(theme) : null;
        final SharedPreferences.Editor e = prefs().edit();
        if (accent != null) {
            e.putInt(inBubbleKey(accent), c);
        } else {
            e.putInt("in_bubble", c);
        }
        if (custom && c != 0) e.putInt("in_bubble_last_custom", c);
        e.apply();
        // #77 R14: refreshed on the next frame, not inside the touch / picker callback (a crash was reported there)
        final boolean needSwitch = accent != null && (curAccent == null || curAccent.id != accent.id);
        org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
            try {
                if (accent != null) {
                    Theme.saveThemeAccents(theme, true, false, false, false);
                }
                if (needSwitch) {
                    Theme.switchThemeWithReveal(theme, Theme.isCurrentThemeNight(), accent.id, null);
                } else {
                    Theme.refreshThemeColors(false, true);
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
        });
    }

    /**
     * #76 Q13: own accents saved before 30q keep myMessages* = 0 («как акцент») or a solid colour without gradient1 —
     * both lose the colour in fillAccentColors (grey / black bubbles on dark themes). Fixed in memory on every refresh.
     */
    /**
     * #78 S9: the chat screen (its theme delegate builds its own colour table through EmojiThemes) and the previews
     * call fillAccentColors without refreshThemeColors — the purple of the accent stayed there with «grey» chosen.
     * Only the accents of the user's own themes (the one we edit, or the current day / night accent) are touched;
     * chat themes from the server keep their colours.
     */
    public static void repairOwnBubbles(Theme.ThemeAccent accent) {
        if (!org.telegram.ui.ios.chat.IosChatMetrics.ENABLED || accent == null || accent.parentTheme == null) return;
        final String sk1 = bubbleC1Key(accent);
        final boolean hasScoped = sk1 != null && prefs().contains(sk1);
        final boolean hasLegacy = matchesLegacyOwnAccent(accent) && prefs().contains("bubble_c1");
        if (!hasScoped && !hasLegacy) return;
        repairBubbles(accent);
    }

    public static void repairBubbles(Theme.ThemeAccent accent) {
        if (!org.telegram.ui.ios.chat.IosChatMetrics.ENABLED || accent == null || accent.accentColor == 0) return;
        // Scope custom bubble colors strictly per (themeKey, accentId) so built-in themes (e.g. Day Classic)
        // and separate generated themes never overwrite each other.
        try {
            final SharedPreferences p = prefs();
            final String sk1 = bubbleC1Key(accent);
            final String sk2 = bubbleC2Key(accent);
            final boolean useScoped = sk1 != null && p.contains(sk1);
            final boolean useLegacy = !useScoped && matchesLegacyOwnAccent(accent) && p.contains("bubble_c1");
            if (useScoped || useLegacy) {
                final int c1 = p.getInt(useScoped ? sk1 : "bubble_c1", 0);
                final int c2 = p.getInt(useScoped ? sk2 : "bubble_c2", 0);
                final int base = c1 == 0 ? accent.accentColor | 0xFF000000 : c1 | 0xFF000000;
                accent.myMessagesAccentColor = base;
                accent.myMessagesGradientAccentColor1 = c1 != 0 && c2 != 0 ? c2 | 0xFF000000 : base;
                accent.myMessagesGradientAccentColor2 = 0;
                accent.myMessagesGradientAccentColor3 = 0;
                accent.myMessagesAnimated = false;
                return;
            }
        } catch (Throwable ignore) {
        }
        if (accent.id < 100) return;
        if (accent.myMessagesAccentColor == 0 && accent.myMessagesGradientAccentColor1 == 0) {
            if (followAccent()) {
                final String fk = bubbleFollowKey(accent);
                if (fk != null && !prefs().contains(fk)) prefs().edit().putBoolean(fk, true).apply();
                accent.myMessagesAccentColor = accent.accentColor | 0xFF000000;
                accent.myMessagesGradientAccentColor1 = accent.myMessagesAccentColor;
            }
        } else if (accent.myMessagesAccentColor != 0 && accent.myMessagesGradientAccentColor1 == 0) {
            accent.myMessagesGradientAccentColor1 = accent.myMessagesAccentColor;
        } else if (matchesLegacyOwnAccent(accent) && followAccent() && accent.myMessagesAccentColor != (accent.accentColor | 0xFF000000)
                && accent.myMessagesGradientAccentColor1 == accent.myMessagesAccentColor) {
            accent.myMessagesAccentColor = accent.accentColor | 0xFF000000;
            accent.myMessagesGradientAccentColor1 = accent.myMessagesAccentColor;
        }
    }

    /** Called by Theme.refreshThemeColors on the table being built. */
    public static void applyIncoming(android.util.SparseIntArray colors) {
        if (!org.telegram.ui.ios.chat.IosChatMetrics.ENABLED) return;
        final Theme.ThemeAccent accent = activeAccent();
        final int c = inBubbleFor(accent);
        if (c == 0) return;
        final int c2 = inBubble2For(accent);
        final int avg = c2 == 0 ? c : androidx.core.graphics.ColorUtils.blendARGB(c, c2, 0.5f);
        final boolean light = org.telegram.messenger.AndroidUtilities.computePerceivedBrightness(avg) > 0.6f;
        final int text = light ? 0xFF000000 : 0xFFFFFFFF;
        final int sub = light ? 0x8C000000 : 0x99FFFFFF;
        colors.put(Theme.key_chat_inBubble, c);
        colors.put(Theme.key_chat_inBubbleSelected, androidx.core.graphics.ColorUtils.blendARGB(c, light ? 0xFF000000 : 0xFFFFFFFF, 0.10f));
        colors.put(Theme.key_chat_messageTextIn, text);
        colors.put(Theme.key_chat_inTimeText, sub);
        colors.put(Theme.key_chat_inTimeSelectedText, sub);
        colors.put(Theme.key_chat_inViews, sub);
        colors.put(Theme.key_chat_inViewsSelected, sub);
        colors.put(Theme.key_chat_inMenu, sub);
        colors.put(Theme.key_chat_inMenuSelected, sub);
        colors.put(Theme.key_chat_inFileInfoText, sub);
        colors.put(Theme.key_chat_inAudioDurationText, sub);
        colors.put(Theme.key_chat_inContactPhoneText, sub);
        colors.put(Theme.key_chat_inAudioPerformerText, sub);
        colors.put(Theme.key_chat_inReplyMessageText, text);
        colors.put(Theme.key_chat_inFileNameText, text);
        colors.put(Theme.key_chat_inAudioTitleText, text);
    }

    private static Theme.ThemeAccent ownAccent(Theme.ThemeInfo theme) {
        final String key = "accent_own_id_" + theme.getKey();
        Theme.ThemeAccent accent = null;
        final int ownId = prefs().getInt(key, -1);
        if (ownId >= 100) accent = theme.themeAccentsMap.get(ownId);
        if (accent == null) {
            accent = theme.getAccent(true);
            if (accent != null) prefs().edit().putInt(key, accent.id).apply();
        }
        return accent;
    }

    /**
     * #80 U8: a theme made by «Тема из картинки» stores its own bubble / incoming colours under its own
     * (themeKey, accentId) scope so it never overwrites the user's existing accent or built-in themes.
     */
    public static void adoptGenerated(Theme.ThemeInfo base, Theme.ThemeAccent accent, int out1, int out2, int in) {
        final int c1 = out1 | 0xFF000000;
        final int c2 = out2 == 0 || (out2 | 0xFF000000) == c1 ? 0 : out2 | 0xFF000000;
        final int inColor = (in | 0xFF000000) == 0xFFFFFFFF ? 0 : in | 0xFF000000;
        final String scope = base.getKey() + "_" + accent.id;
        prefs().edit()
            .putBoolean("bubble_follow_" + scope, false)
            .putInt("bubble_c1_" + scope, c1)
            .putInt("bubble_c2_" + scope, c2)
            .putInt("in_bubble_" + scope, inColor)
            .putInt("in_bubble2_" + scope, 0)
            .apply();
    }

    public static boolean applyBubbles(int c1, int c2, boolean custom, View from) {
        final Theme.ThemeInfo theme = Theme.getActiveTheme();
        if (!available()) return false;
        try {
            final int accentColor = current();
            final Theme.ThemeAccent accent = ownAccent(theme);
            if (accent == null) return false;
            if (accent.accentColor == 0) accent.accentColor = accentColor;
            final boolean follow = c1 == 0;
            final int base = follow ? accentColor | 0xFF000000 : c1 | 0xFF000000;
            accent.myMessagesAccentColor = base;
            // #76 Q13: gradient1 is always written (= the same colour for a solid bubble), otherwise fillAccentColors
            // never puts the chosen colour into key_chat_outBubble
            accent.myMessagesGradientAccentColor1 = !follow && c2 != 0 ? c2 | 0xFF000000 : base;
            accent.myMessagesGradientAccentColor2 = 0;
            accent.myMessagesGradientAccentColor3 = 0;
            accent.myMessagesAnimated = false;
            accent.info = null;
            final String scope = scopeFor(accent);
            final SharedPreferences.Editor e = prefs().edit()
                .putBoolean("bubble_follow_" + scope, follow)
                .putInt("bubble_c1_" + scope, follow ? 0 : base)
                .putInt("bubble_c2_" + scope, !follow && c2 != 0 ? c2 | 0xFF000000 : 0);
            if (custom && !follow) {
                e.putInt("bubble_last_custom", base);
                e.putInt("bubble_last_custom2", c2 == 0 ? 0 : c2 | 0xFF000000);
            }
            e.apply();
            Theme.saveThemeAccents(theme, true, false, false, false);
            Theme.switchThemeWithReveal(theme, Theme.isCurrentThemeNight(), accent.id, from);
            EmojiThemes.saveCustomTheme(theme, accent.id);
            return true;
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    public static boolean apply(int color, View from, BaseFragment fragment) {
        color |= 0xFF000000;
        final Theme.ThemeInfo theme = Theme.getActiveTheme();
        if (!available()) return false;
        try {
            final String key = "accent_own_id_" + theme.getKey();
            Theme.ThemeAccent accent = null;
            final int ownId = prefs().getInt(key, -1);
            if (ownId >= 100) accent = theme.themeAccentsMap.get(ownId);
            if (accent == null) {
                accent = theme.getAccent(true); // copy of the current accent; becomes current
                if (accent == null) return false;
                prefs().edit().putInt(key, accent.id).apply();
            }
            accent.accentColor = color;
            accent.accentColor2 = 0;
            // #73 N6: the bubbles are chosen separately («Цвет сообщений») and stay when the accent changes
            // #76 Q13: «как акцент» — the bubbles follow explicitly; a solid own colour gets gradient1 = itself
            if (followAccent()) {
                accent.myMessagesAccentColor = color;
                accent.myMessagesGradientAccentColor1 = color;
                accent.myMessagesGradientAccentColor2 = 0;
                accent.myMessagesGradientAccentColor3 = 0;
            } else if (accent.myMessagesAccentColor != 0 && accent.myMessagesGradientAccentColor1 == 0) {
                accent.myMessagesGradientAccentColor1 = accent.myMessagesAccentColor;
            }
            accent.info = null;
            boolean preset = false;
            for (int p : PRESETS) preset |= p == color;
            if (!preset) prefs().edit().putInt("accent_last_custom", color).apply();
            Theme.saveThemeAccents(theme, true, false, false, false);
            Theme.switchThemeWithReveal(theme, Theme.isCurrentThemeNight(), accent.id, from);
            EmojiThemes.saveCustomTheme(theme, accent.id);
            return true;
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }
}
