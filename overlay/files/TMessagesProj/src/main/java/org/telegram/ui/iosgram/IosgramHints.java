package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stories.recorder.HintView2;

/**
 * F0.3: one-time «new» onboarding tooltips for IOSgram entries placed in the regular menus / context menus.
 * An iOS tooltip (HintView2: rounded, arrow, close button) points at the new entry once; the key is remembered.
 */
public final class IosgramHints {

    private IosgramHints() {}

    public static final String HINT_SETTINGS_FEATURES = "settings_features";
    public static final String HINT_PRIVACY_HIDDEN_CHATS = "privacy_hidden_chats";
    public static final String HINT_SETTINGS_PRIVACY_HIDDEN = "settings_privacy_hidden";
    public static final String HINT_CHAT_STATS = "chat_stats";
    public static final String HINT_CHAT_EXPORT = "chat_export";
    public static final String HINT_SETTINGS_MY_MUSIC = "settings_my_music";
    public static final String HINT_MENU_MUSIC_LIKE = "menu_music_like";
    public static final String HINT_FEATURES_VIEWER = "features_viewer";
    public static final String HINT_FEATURES_BROWSER = "features_browser";
    public static final String HINT_TABS_EDIT = "tabs_edit";
    public static final String HINT_CHAT_MENU_EDIT = "chat_menu_edit";
    public static final String HINT_SETTINGS_MATERIAL = "settings_material";
    public static final String HINT_FEATURES_UPDATES = "features_updates"; // #72 M4
    // #88 F8.6/F8.7/F8.9: NEW badges in «Функции iOSgram» + one tooltip in Settings
    public static final String HINT_F_DOUBLE_TAP = "f_double_tap";
    public static final String HINT_F_CONFIRM_SEND = "f_confirm_send";
    public static final String HINT_F_CHAR_COUNTER = "f_char_counter";
    public static final String HINT_SETTINGS_MESSAGES_88 = "settings_messages_88";
    public static final String HINT_CHAT_FIRST_MESSAGE = "chat_first_message"; // #88 F8.9
    public static final String HINT_F_MEDIA = "f_media"; // #88 F8.11
    public static final String HINT_F_GHOST = "f_ghost"; // #88 F8.1
    public static final String HINT_F_HIDE_SECTIONS = "f_hide_sections_97"; // #88 F8.12, #97: stories + any Settings row
    public static final String HINT_F_HEADER_BTN = "f_header_btn_97"; // #97 «Своя кнопка в чате»
    public static final String HINT_F_KEEP_DELETED = "f_keep_deleted"; // #88 F8.2
    public static final String HINT_F_EDIT_HISTORY = "f_edit_history";
    public static final String HINT_MENU_EDIT_HISTORY = "menu_edit_history";
    public static final String HINT_F_HQ_AVATARS = "f_hq_avatars"; // #95

    private static SharedPreferences prefs() {
        return IosgramConfig.prefs();
    }

    public static boolean wasShown(String key) {
        try {
            return prefs().getBoolean("hint_" + key, false);
        } catch (Throwable e) {
            return true;
        }
    }

    public static void markShown(String key) {
        try {
            prefs().edit().putBoolean("hint_" + key, true).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /**
     * Shows the tooltip under {@code anchor} (arrow up) inside {@code container} once per {@code key}.
     * @return the hint, or null when it was shown before / cannot be shown now
     */
    public static HintView2 showOnce(String key, FrameLayout container, View anchor, CharSequence text, boolean below) {
        if (container == null || anchor == null || text == null || wasShown(key)) {
            return null;
        }
        if (!anchor.isAttachedToWindow() || anchor.getWidth() == 0 || container.getWidth() == 0) {
            return null;
        }
        try {
            final HintView2 hint = new HintView2(container.getContext(), below ? HintView2.DIRECTION_TOP : HintView2.DIRECTION_BOTTOM)
                .setMultilineText(true)
                .setRounding(14)
                .setCloseButton(true)
                .setDuration(8000);
            hint.setMaxWidthPx(Math.min(dp(300), container.getWidth() - dp(32)));
            hint.setPadding(dp(7.33f), 0, dp(7.33f), 0);
            hint.setText(text);
            container.addView(hint, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 160, (below ? Gravity.TOP : Gravity.BOTTOM) | Gravity.FILL_HORIZONTAL));
            hint.setOnHiddenListener(() -> AndroidUtilities.removeFromParent(hint));
            hint.showForView(anchor, true);
            markShown(key);
            return hint;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }
}
