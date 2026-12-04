package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.util.SparseIntArray;
import android.view.View;
import androidx.core.graphics.ColorUtils;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.EmojiThemes;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ios.IosColors;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramAccent {
    public static final int[][] BUBBLES = null;
    public static final int[][] IN_PAIRS = null;
    public static final int[] IN_PRESETS = null;
    public static final int[] PRESETS = null;
    private static Boolean accentIcons;
    private static Integer inBubbleCache;

    static {
        PRESETS = new int[]{-16745729, -16727315, -14044377, -1348444, -1015296, -7048466, -2936301, -1199104, -9600098};
        BUBBLES = new int[][]{new int[]{0, 0}, new int[]{-16745729, 0}, new int[]{-13318311, 0}, new int[]{-5287202, 0}, new int[]{-53931, 0}, new int[]{-27392, 0}, new int[]{-7434605, 0}, new int[]{-10827526, -16745729}, new int[]{-36904, -8692486}, new int[]{-19641, -41374}, new int[]{-12326533, -14703873}, new int[]{-5093998, -958599}};
        IN_PRESETS = new int[]{0, -14277080, -12961220, -14734780, -13951164, -14795988, -1447445, -2298881, -792833};
        IN_PAIRS = new int[][]{new int[]{0, 0}, new int[]{-14277080, 0}, new int[]{-12961220, 0}, new int[]{-14734780, 0}, new int[]{-13951164, 0}, new int[]{-14795988, 0}, new int[]{-1447445, 0}, new int[]{-2298881, 0}, new int[]{-13877680, -11918502}, new int[]{-14865564, -12951437}, new int[]{-12840877, -5418103}, new int[]{-2036996, -3154189}};
    }

    private IosgramAccent() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram", 0);
    }

    public static boolean accentIcons() {
        Boolean r0 = accentIcons;
        if (r0 != null) goto L9;
        Boolean r1 = Boolean.valueOf(prefs().getBoolean("accent_icons", false));     // Catch: Throwable -> L7
        accentIcons = r1;     // Catch: Throwable -> L7
        r0 = r1;
    L7:
        return false;
    L9:
        return r0.booleanValue();
    }

    public static void setAccentIcons(boolean r2) {
        accentIcons = Boolean.valueOf(r2);
        prefs().edit().putBoolean("accent_icons", r2).apply();
    }

    public static boolean available() {
        Theme.ThemeInfo r0 = Theme.getActiveTheme();
        if (r0 != null) goto L5;
    L12:
        return false;
    L5:
        if (r0.themeAccents == null) goto L12;
        if (r0.themeAccentsMap == null) goto L12;
        if (r0.getAccent(false) == null) goto L12;
        return true;
    }

    public static int current() {
        Theme.ThemeInfo r0 = Theme.getActiveTheme();     // Catch: Exception -> L14
        if (r0 == null) goto L5;
        Theme.ThemeAccent r1 = r0.getAccent(false);     // Catch: Exception -> L14
    L6:
        if (r1 == null) goto L13;
        if (r1.accentColor == 0) goto L13;
        return r1.accentColor | (-16777216);
    L5:
        r1 = null;
    L13:
        return IosColors.accent();
    }

    public static int lastCustom() {
        return prefs().getInt("accent_last_custom", 0);
    }

    public static boolean followAccent() {
        SharedPreferences r2 = prefs();     // Catch: Throwable -> L13
        if (r2.contains("bubble_follow") == true) goto L6;
        Theme.ThemeAccent r0 = Theme.getActiveTheme().getAccent(false);     // Catch: Throwable -> L13
        if (r0 == null) goto L12;
        if (r0.myMessagesAccentColor == 0) goto L12;
        return false;
    L6:
        return r2.getBoolean("bubble_follow", true);
    L12:
        return true;
    }

    public static int[] currentBubbles() {
        if (followAccent() == true) goto L5;
        Theme.ThemeAccent r0 = Theme.getActiveTheme().getAccent(false);     // Catch: Exception -> L17
        if (r0 == null) goto L16;
        int r2 = r0.myMessagesAccentColor;     // Catch: Exception -> L17
        int r1 = r0.myMessagesGradientAccentColor1;     // Catch: Exception -> L17
        if (r1 != 0) goto L11;
    L12:
        r1 = 0;
    L13:
        return new int[]{r2, r1};
    L11:
        if ((r1 | (-16777216)) != ((-16777216) | r2)) goto L13;
    L16:
        return new int[]{0, 0};
    L5:
        return new int[]{0, 0};
    }

    public static int lastCustomBubble() {
        return prefs().getInt("bubble_last_custom", 0);
    }

    public static int lastCustomBubble2() {
        return prefs().getInt("bubble_last_custom2", 0);
    }

    public static int inBubble() {
        Integer r0 = inBubbleCache;
        if (r0 != null) goto L9;
        Integer r1 = Integer.valueOf(prefs().getInt("in_bubble", 0));     // Catch: Throwable -> L7
        inBubbleCache = r1;     // Catch: Throwable -> L7
        r0 = r1;
    L7:
        return 0;
    L9:
        return r0.intValue();
    }

    public static int inBubble2() {
        if (inBubble() != 0) goto L6;
        return 0;
    L6:
        return prefs().getInt("in_bubble2", 0);
    L11:
        return 0;
    }

    public static int lastCustomIn2() {
        return prefs().getInt("in_bubble_last_custom2", 0);
    }

    public static void setInBubble(int r2, int r3, boolean r4) {
        if (r2 == 0) goto L5;
        if (r3 == 0) goto L5;
        int r5 = r3 | (-16777216);
    L6:
        prefs().edit().putInt("in_bubble2", r5).apply();
        if (r4 == false) goto L10;
        if (r2 == 0) goto L10;
        prefs().edit().putInt("in_bubble_last_custom2", r5).apply();
    L10:
        setInBubble(r2, r4);
        return;
    L5:
        r5 = 0;
        goto L6
    }

    public static int lastCustomIn() {
        return prefs().getInt("in_bubble_last_custom", 0);
    }

    public static void setInBubble(int r2, boolean r3) {
        if (r2 != 0) goto L4;
        int r4 = 0;
    L5:
        inBubbleCache = Integer.valueOf(r4);
        SharedPreferences.Editor r0 = prefs().edit().putInt("in_bubble", r4);
        if (r3 == false) goto L9;
        if (r4 == 0) goto L9;
        r0.putInt("in_bubble_last_custom", r4);
    L9:
        r0.apply();
        AndroidUtilities.runOnUIThread(new IosgramAccent$$ExternalSyntheticLambda0());
        return;
    L4:
        r4 = r2 | (-16777216);
        goto L5
    }

    static /* synthetic */ void lambda$setInBubble$0() {
        Theme.refreshThemeColors(false, true);     // Catch: Throwable -> L5
        return;
    L5:
        th = move-exception;
        FileLog.e(th);
    }

    public static void repairOwnBubbles(Theme.ThemeAccent r4) {
        if (r4 != null) goto L4;
        return;
    L4:
        if (r4.parentTheme != null) goto L6;
        return;
    L6:
        if (prefs().contains("bubble_c1") == false) goto L27;
        boolean r2 = true;
        if (prefs().getInt("accent_own_id_" + r4.parentTheme.getKey(), -1) != r4.id) goto L10;
        boolean r0 = true;
    L11:
        if (r0 == false) goto L13;
    L22:
        if (r0 == false) goto L28;
        repairBubbles(r4);
        return;
    L28:
        return;
    L13:
        if (r4.parentTheme.getAccent(false) == r4) goto L15;
    L20:
        r2 = false;
    L21:
        r0 = r2;
        goto L22
    L15:
        if (r4.parentTheme == Theme.getActiveTheme()) goto L21;
        if (r4.parentTheme == Theme.getCurrentNightTheme()) goto L21;
        if (r4.parentTheme == Theme.getCurrentTheme()) goto L21;
    L10:
        r0 = false;
        goto L11
    }

    public static void repairBubbles(Theme.ThemeAccent r5) {
        if (r5 != null) goto L5;
        return;
    L5:
        if (r5.accentColor != 0) goto L45;
        return;
    L45:
        SharedPreferences r2 = prefs();     // Catch: Throwable -> L44
        if (r2.contains("bubble_c1") == false) goto L20;
        int r0 = r2.getInt("bubble_c1", 0);     // Catch: Throwable -> L44
        int r3 = r2.getInt("bubble_c2", 0);     // Catch: Throwable -> L44
        if (r0 != 0) goto L12;
        int r4 = r5.accentColor | (-16777216);     // Catch: Throwable -> L44
    L13:
        r5.myMessagesAccentColor = r4;     // Catch: Throwable -> L44
        if (r0 == 0) goto L17;
        if (r3 == 0) goto L17;
        r4 = r3 | (-16777216);     // Catch: Throwable -> L44
    L17:
        r5.myMessagesGradientAccentColor1 = r4;     // Catch: Throwable -> L44
        r5.myMessagesGradientAccentColor2 = 0;     // Catch: Throwable -> L44
        r5.myMessagesGradientAccentColor3 = 0;     // Catch: Throwable -> L44
        r5.myMessagesAnimated = false;     // Catch: Throwable -> L44
        return;
    L12:
        r4 = r0 | (-16777216);     // Catch: Throwable -> L44
    L20:
        if (r5.id >= 100) goto L22;
        return;
    L22:
        if (r5.myMessagesAccentColor != 0) goto L32;
        if (r5.myMessagesGradientAccentColor1 != 0) goto L32;
        if (followAccent() == true) goto L28;
        return;
    L28:
        if (prefs().contains("bubble_follow") == true) goto L30;
        prefs().edit().putBoolean("bubble_follow", true).apply();
    L30:
        r5.myMessagesAccentColor = r5.accentColor | (-16777216);
        r5.myMessagesGradientAccentColor1 = r5.myMessagesAccentColor;
        return;
    L32:
        if (r5.myMessagesAccentColor == 0) goto L37;
        if (r5.myMessagesGradientAccentColor1 != 0) goto L37;
        r5.myMessagesGradientAccentColor1 = r5.myMessagesAccentColor;
        return;
    L37:
        if (followAccent() == true) goto L39;
        return;
    L39:
        if (r5.myMessagesAccentColor != (r5.accentColor | (-16777216))) goto L41;
        return;
    L41:
        if (r5.myMessagesGradientAccentColor1 != r5.myMessagesAccentColor) goto L55;
        r5.myMessagesAccentColor = r5.accentColor | (-16777216);
        r5.myMessagesGradientAccentColor1 = r5.myMessagesAccentColor;
        return;
    }

    public static void applyIncoming(SparseIntArray r7) {
        int r0 = inBubble();
        if (r0 != 0) goto L5;
        return;
    L5:
        int r1 = inBubble2();
        if (r1 != 0) goto L8;
        int r2 = r0;
    L10:
        if (AndroidUtilities.computePerceivedBrightness(r2) <= 0.6f) goto L12;
        boolean r3 = true;
    L13:
        int r4 = -16777216;
        if (r3 == false) goto L16;
        int r5 = -1946157056;
        int r6 = -16777216;
    L17:
        r7.put(Theme.key_chat_inBubble, r0);
        int r8 = Theme.key_chat_inBubbleSelected;
        if (r3 == true) goto L20;
        r4 = -1;
    L20:
        r7.put(r8, ColorUtils.blendARGB(r0, r4, 0.1f));
        r7.put(Theme.key_chat_messageTextIn, r6);
        r7.put(Theme.key_chat_inTimeText, r5);
        r7.put(Theme.key_chat_inTimeSelectedText, r5);
        r7.put(Theme.key_chat_inViews, r5);
        r7.put(Theme.key_chat_inViewsSelected, r5);
        r7.put(Theme.key_chat_inMenu, r5);
        r7.put(Theme.key_chat_inMenuSelected, r5);
        r7.put(Theme.key_chat_inFileInfoText, r5);
        r7.put(Theme.key_chat_inAudioDurationText, r5);
        r7.put(Theme.key_chat_inContactPhoneText, r5);
        r7.put(Theme.key_chat_inAudioPerformerText, r5);
        r7.put(Theme.key_chat_inReplyMessageText, r6);
        r7.put(Theme.key_chat_inFileNameText, r6);
        r7.put(Theme.key_chat_inAudioTitleText, r6);
        return;
    L16:
        r5 = -1711276033;
        r6 = -1;
        goto L17
    L12:
        r3 = false;
        goto L13
    L8:
        r2 = ColorUtils.blendARGB(r0, r1, 0.5f);
        goto L10
    }

    private static Theme.ThemeAccent ownAccent(Theme.ThemeInfo r3) {
        String r0 = "accent_own_id_" + r3.getKey();
        int r1 = prefs().getInt(r0, -1);
        if (r1 < 100) goto L5;
        Theme.ThemeAccent r2 = (Theme.ThemeAccent) r3.themeAccentsMap.get(r1);
    L6:
        if (r2 != null) goto L11;
        Theme.ThemeAccent r4 = r3.getAccent(true);
        if (r4 == null) goto L10;
        prefs().edit().putInt(r0, r4.id).apply();
    L10:
        return r4;
    L11:
        return r2;
    L5:
        r2 = null;
        goto L6
    }

    public static void adoptGenerated(Theme.ThemeInfo r5, Theme.ThemeAccent r6, int r7, int r8, int r9) {
        int r10 = r7 | (-16777216);
        if (r8 == 0) goto L6;
        int r11 = r8 | (-16777216);
        if (r11 == r10) goto L6;
    L7:
        prefs().edit().putInt("accent_own_id_" + r5.getKey(), r6.id).putBoolean("bubble_follow", false).putInt("bubble_c1", r10).putInt("bubble_c2", r11).apply();
        int r12 = r9 | (-16777216);
        if (r12 != (-1)) goto L10;
        r12 = 0;
    L10:
        if (r12 == 0) goto L12;
        boolean r13 = true;
    L13:
        setInBubble(r12, 0, r13);
        return;
    L12:
        r13 = false;
    L6:
        r11 = 0;
        goto L7
    }

    public static boolean applyBubbles(int r9, int r10, boolean r11, View r12) {
        Theme.ThemeInfo r0 = Theme.getActiveTheme();
        if (available() == true) goto L46;
        return false;
    L46:
        int r1 = current();     // Catch: Exception -> L43
        Theme.ThemeAccent r3 = ownAccent(r0);     // Catch: Exception -> L43
        if (r3 != null) goto L9;
        return false;
    L9:
        if (r3.accentColor != 0) goto L12;
        r3.accentColor = r1;     // Catch: Exception -> L43
    L12:
        if (r9 != 0) goto L14;
        boolean r5 = true;
    L16:
        if (r5 == false) goto L18;
        int r2 = r1 | (-16777216);     // Catch: Exception -> L43
    L19:
        r3.myMessagesAccentColor = r2;     // Catch: Exception -> L43
        if (r5 == true) goto L23;
        if (r10 == 0) goto L23;
        int r13 = r10 | (-16777216);     // Catch: Exception -> L43
    L24:
        r3.myMessagesGradientAccentColor1 = r13;     // Catch: Exception -> L43
        r3.myMessagesGradientAccentColor2 = 0;     // Catch: Exception -> L43
        r3.myMessagesGradientAccentColor3 = 0;     // Catch: Exception -> L43
        r3.myMessagesAnimated = false;     // Catch: Exception -> L43
        r3.info = null;     // Catch: Exception -> L43
        SharedPreferences.Editor r14 = prefs().edit().putBoolean("bubble_follow", r5);     // Catch: Exception -> L43
        if (r5 == false) goto L27;
        int r8 = 0;
    L28:
        SharedPreferences.Editor r15 = r14.putInt("bubble_c1", r8);     // Catch: Exception -> L43
        if (r5 == true) goto L32;
        if (r10 == 0) goto L32;
        int r16 = r10 | (-16777216);     // Catch: Exception -> L43
    L33:
        SharedPreferences.Editor r17 = r15.putInt("bubble_c2", r16);     // Catch: Exception -> L43
        if (r11 == false) goto L41;
        if (r5 == true) goto L41;
        r17.putInt("bubble_last_custom", r2);     // Catch: Exception -> L43
        if (r10 != 0) goto L39;
        int r18 = 0;
    L40:
        r17.putInt("bubble_last_custom2", r18);     // Catch: Exception -> L43
        goto L41
    L39:
        r18 = r10 | (-16777216);     // Catch: Exception -> L43
    L41:
        r17.apply();     // Catch: Exception -> L43
        Theme.saveThemeAccents(r0, true, false, false, false);     // Catch: Exception -> L43
        Theme.switchThemeWithReveal(r0, Theme.isCurrentThemeNight(), r3.id, r12);     // Catch: Exception -> L43
        EmojiThemes.saveCustomTheme(r0, r3.id);     // Catch: Exception -> L43
        return true;
    L32:
        r16 = 0;
        goto L33
    L27:
        r8 = r2;
    L23:
        r13 = r2;
        goto L24
    L18:
        r2 = r9 | (-16777216);     // Catch: Exception -> L43
        goto L19
    L14:
        r5 = false;
    L43:
        e = move-exception;
        FileLog.e(e);
        return false;
    }

    public static boolean apply(int r8, View r9, BaseFragment r10) {
        int r11 = r8 | (-16777216);
        Theme.ThemeInfo r0 = Theme.getActiveTheme();
        if (available() == true) goto L37;
        return false;
    L37:
        String r12 = "accent_own_id_" + r0.getKey();     // Catch: Exception -> L34
        int r1 = prefs().getInt(r12, -1);     // Catch: Exception -> L34
        if (r1 < 100) goto L8;
        Theme.ThemeAccent r2 = (Theme.ThemeAccent) r0.themeAccentsMap.get(r1);     // Catch: Exception -> L34
    L10:
        if (r2 != null) goto L15;
        r2 = r0.getAccent(true);     // Catch: Exception -> L34
        if (r2 != null) goto L14;
        return false;
    L14:
        prefs().edit().putInt(r12, r2.id).apply();     // Catch: Exception -> L34
    L15:
        r2.accentColor = r11;     // Catch: Exception -> L34
        r2.accentColor2 = 0;     // Catch: Exception -> L34
        if (followAccent() == false) goto L19;
        r2.myMessagesAccentColor = r11;     // Catch: Exception -> L34
        r2.myMessagesGradientAccentColor1 = r11;     // Catch: Exception -> L34
        r2.myMessagesGradientAccentColor2 = 0;     // Catch: Exception -> L34
        r2.myMessagesGradientAccentColor3 = 0;     // Catch: Exception -> L34
    L23:
        r2.info = null;     // Catch: Exception -> L34
        int[] r13 = PRESETS;     // Catch: Exception -> L34
        int r4 = r13.length;     // Catch: Exception -> L34
        int r5 = 0;
        boolean r6 = false;
    L24:
        if (r5 >= r4) goto L30;
        if (r13[r5] != r11) goto L28;
        boolean r7 = true;
    L29:
        r6 = r6 | r7;     // Catch: Exception -> L34
        r5 = r5 + 1;     // Catch: Exception -> L34
        goto L24
    L28:
        r7 = false;
        goto L29
    L30:
        if (r6 == true) goto L32;
        prefs().edit().putInt("accent_last_custom", r11).apply();     // Catch: Exception -> L34
    L32:
        Theme.saveThemeAccents(r0, true, false, false, false);     // Catch: Exception -> L34
        Theme.switchThemeWithReveal(r0, Theme.isCurrentThemeNight(), r2.id, r9);     // Catch: Exception -> L34
        EmojiThemes.saveCustomTheme(r0, r2.id);     // Catch: Exception -> L34
        return true;
    L19:
        if (r2.myMessagesAccentColor == 0) goto L23;
        if (r2.myMessagesGradientAccentColor1 != 0) goto L23;
        r2.myMessagesGradientAccentColor1 = r2.myMessagesAccentColor;     // Catch: Exception -> L34
        goto L23
    L8:
        r2 = null;
    L34:
        e = move-exception;
        FileLog.e(e);
        return false;
    }
}
