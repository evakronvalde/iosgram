package org.telegram.ui.ios;

import org.telegram.ui.ActionBar.Theme;

/**
 * Design-system colour access by iOS token name.
 *
 * <pre>
 *   int bg = IosColors.get(IosColorTokens.chatList_backgroundColor);
 * </pre>
 *
 * Tokens come from the Telegram-iOS PresentationTheme builders (13.2 sources, evaluated by
 * tools/extract_ios_theme.py). The table follows the active Android builtin (Blue = dayClassic, Day = day,
 * Night = night, Dark Blue = nightAccent); custom/cloud themes fall back to dayClassic/night by darkness.
 *
 * Accent-dependent colours must use {@link #accent()} so a user-picked accent is honoured (the token tables are the
 * default-accent values).
 */
public final class IosColors {

    private IosColors() {}

    public static int get(int token) {
        return IosColorTokens.ALL[IosThemes.currentTokenTheme()][token];
    }

    public static int get(int token, int theme) {
        return IosColorTokens.ALL[theme][token];
    }

    /** list.itemAccentColor with the user's accent applied by the Android accent engine. */
    public static int accent() {
        return Theme.getColor(Theme.key_windowBackgroundWhiteBlueText);
    }

    public static boolean isDark() {
        int t = IosThemes.currentTokenTheme();
        return t == IosColorTokens.THEME_NIGHT || t == IosColorTokens.THEME_NIGHT_TINTED;
    }

    /** UIColor.withMultipliedAlpha */
    public static int multAlpha(int color, float f) {
        int a = Math.round(((color >>> 24) & 0xFF) * f);
        return (Math.max(0, Math.min(255, a)) << 24) | (color & 0x00FFFFFF);
    }

    /** UIColor.mixedWith(_:alpha:) — linear RGB mix, alpha of the receiver kept. */
    public static int mix(int color, int other, float alpha) {
        float ia = 1f - alpha;
        int r = Math.round(((color >> 16) & 0xFF) * ia + ((other >> 16) & 0xFF) * alpha);
        int g = Math.round(((color >> 8) & 0xFF) * ia + ((other >> 8) & 0xFF) * alpha);
        int b = Math.round((color & 0xFF) * ia + (other & 0xFF) * alpha);
        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /** UIKitUtils `lightness` (Rec.709 luma, 0..1). */
    public static float lightness(int color) {
        return 0.2126f * ((color >> 16) & 0xFF) / 255f + 0.7152f * ((color >> 8) & 0xFF) / 255f + 0.0722f * (color & 0xFF) / 255f;
    }

    /** PresentationThemeRootNavigationBar.glassBarButtonForegroundColor */
    public static int glassBarButtonForeground() {
        int primary = get(IosColorTokens.rootController_navigationBar_primaryTextColor);
        return lightness(primary) > 0.8f ? multAlpha(primary | 0xFF000000, 0.8f) : multAlpha(primary | 0xFF000000, 0.57f);
    }

    /** PresentationThemeRootNavigationBar.glassBarButtonBackgroundColor */
    public static int glassBarButtonBackground() {
        int opaque = get(IosColorTokens.rootController_navigationBar_opaqueBackgroundColor);
        int primary = get(IosColorTokens.rootController_navigationBar_primaryTextColor);
        return (Math.round(0.85f * 255) << 24) | (mix(opaque, primary, 0.1f) & 0x00FFFFFF);
    }

    /** PresentationThemeList.itemSearchHighlightColor */
    public static int itemSearchHighlight() {
        return multAlpha(accent(), 0.2f);
    }

    /** Readable foreground colour (#000000 on bright yellow/mint/white accents, #FFFFFF otherwise — UIB-46/47). */
    public static int onAccent(int bg) {
        return lightness(bg) > 0.64f ? 0xFF000000 : 0xFFFFFFFF;
    }

    public static int onAccent() {
        return onAccent(accent());
    }

    // ---------------------------------------------------------------------------------
    // UIKit semantic colours (used by the Profile V2 port). Telegram-iOS PresentationTheme
    // resolves these to the same values in its day/night builders.
    // ---------------------------------------------------------------------------------

    /** UIColor.label */
    public static int label(boolean isDark) {
        return isDark ? 0xFFFFFFFF : 0xFF000000;
    }

    /** UIColor.secondaryLabel (60% alpha over label) */
    public static int secondaryLabel(boolean isDark) {
        return isDark ? 0x99EBEBF5 : 0x993C3C43;
    }

    /** UIColor.tertiaryLabel (30% alpha over label) */
    public static int tertiaryLabel(boolean isDark) {
        return isDark ? 0x4DEBEBF5 : 0x4D3C3C43;
    }

    /** UIColor.separator */
    public static int separator(boolean isDark) {
        return isDark ? 0x99545458 : 0x493C3C43;
    }

    /** UIColor.systemGroupedBackground */
    public static int systemGroupedBackground(boolean isDark) {
        return isDark ? 0xFF000000 : 0xFFF2F2F7;
    }

    /** UIColor.secondarySystemGroupedBackground */
    public static int secondarySystemGroupedBackground(boolean isDark) {
        return isDark ? 0xFF1C1C1E : 0xFFFFFFFF;
    }

    /** UIColor.systemBlue */
    public static int systemBlue(boolean isDark) {
        return isDark ? 0xFF0A84FF : 0xFF007AFF;
    }

    /** UIColor.systemRed */
    public static int systemRed(boolean isDark) {
        return isDark ? 0xFFFF453A : 0xFFFF3B30;
    }

    /** UIColor.systemGray */
    public static int systemGray(boolean isDark) {
        return isDark ? 0xFF8E8E93 : 0xFF8E8E93;
    }

    /** UIColor.systemGreen */
    public static int systemGreen(boolean isDark) {
        return isDark ? 0xFF30D158 : 0xFF34C759;
    }

    /** UIColor.systemOrange */
    public static int systemOrange(boolean isDark) {
        return isDark ? 0xFFFF9F0A : 0xFFFF9500;
    }

}
