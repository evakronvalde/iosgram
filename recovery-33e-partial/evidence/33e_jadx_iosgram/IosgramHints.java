package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.FrameLayout;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stories.recorder.HintView2;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramHints {
    public static final String HINT_CHAT_EXPORT = "chat_export";
    public static final String HINT_CHAT_FIRST_MESSAGE = "chat_first_message";
    public static final String HINT_CHAT_MENU_EDIT = "chat_menu_edit";
    public static final String HINT_CHAT_STATS = "chat_stats";
    public static final String HINT_FEATURES_BROWSER = "features_browser";
    public static final String HINT_FEATURES_UPDATES = "features_updates";
    public static final String HINT_FEATURES_VIEWER = "features_viewer";
    public static final String HINT_F_CHAR_COUNTER = "f_char_counter";
    public static final String HINT_F_CONFIRM_SEND = "f_confirm_send";
    public static final String HINT_F_DOUBLE_TAP = "f_double_tap";
    public static final String HINT_F_EDIT_HISTORY = "f_edit_history";
    public static final String HINT_F_GHOST = "f_ghost";
    public static final String HINT_F_HEADER_BTN = "f_header_btn_97";
    public static final String HINT_F_HIDE_SECTIONS = "f_hide_sections_97";
    public static final String HINT_F_HQ_AVATARS = "f_hq_avatars";
    public static final String HINT_F_KEEP_DELETED = "f_keep_deleted";
    public static final String HINT_F_MEDIA = "f_media";
    public static final String HINT_MENU_EDIT_HISTORY = "menu_edit_history";
    public static final String HINT_MENU_MUSIC_LIKE = "menu_music_like";
    public static final String HINT_PRIVACY_HIDDEN_CHATS = "privacy_hidden_chats";
    public static final String HINT_SETTINGS_FEATURES = "settings_features";
    public static final String HINT_SETTINGS_MATERIAL = "settings_material";
    public static final String HINT_SETTINGS_MESSAGES_88 = "settings_messages_88";
    public static final String HINT_SETTINGS_MY_MUSIC = "settings_my_music";
    public static final String HINT_SETTINGS_PRIVACY_HIDDEN = "settings_privacy_hidden";
    public static final String HINT_TABS_EDIT = "tabs_edit";

    private IosgramHints() {
    }

    private static SharedPreferences prefs() {
        return IosgramConfig.prefs();
    }

    public static boolean wasShown(String r3) {
        return prefs().getBoolean("hint_" + r3, false);
    L5:
        return true;
    }

    public static void markShown(String r3) {
        prefs().edit().putBoolean("hint_" + r3, true).apply();     // Catch: Throwable -> L5
        return;
    L5:
        th = move-exception;
        FileLog.e(th);
    }

    public static HintView2 showOnce(String r6, FrameLayout r7, View r8, CharSequence r9, boolean r10) {
        if (r7 == null) goto L26;
        if (r8 == null) goto L26;
        if (r9 == null) goto L26;
        if (wasShown(r6) == true) goto L26;
        if (r8.isAttachedToWindow() == false) goto L26;
        if (r8.getWidth() == 0) goto L26;
        if (r7.getWidth() == 0) goto L26;
        Context r2 = r7.getContext();     // Catch: Throwable -> L24
        if (r10 == false) goto L17;
        int r4 = 1;
    L18:
        final HintView2 r1 = new HintView2(r2, r4).setMultilineText(true).setRounding(14.0f).setCloseButton(true).setDuration(8000);     // Catch: Throwable -> L24
        r1.setMaxWidthPx(Math.min(AndroidUtilities.dp(300.0f), r7.getWidth() - AndroidUtilities.dp(32.0f)));     // Catch: Throwable -> L24
        r1.setPadding(AndroidUtilities.dp(7.33f), 0, AndroidUtilities.dp(7.33f), 0);     // Catch: Throwable -> L24
        r1.setText(r9);     // Catch: Throwable -> L24
        if (r10 == false) goto L21;
        int r11 = 48;
    L22:
        r7.addView(r1, LayoutHelper.createFrame(-1, 160, r11 | 7));     // Catch: Throwable -> L24
        r1.setOnHiddenListener(new IosgramHints$$ExternalSyntheticLambda0(r1));     // Catch: Throwable -> L24
        r1.showForView(r8, true);     // Catch: Throwable -> L24
        markShown(r6);     // Catch: Throwable -> L24
        return r1;
    L21:
        r11 = 80;
        goto L22
    L17:
        r4 = 3;
    L24:
        th = move-exception;
        FileLog.e(th);
    L26:
        return null;
    }

    static /* synthetic */ void lambda$showOnce$0(HintView2 r0) {
        AndroidUtilities.removeFromParent(r0);
    }
}
