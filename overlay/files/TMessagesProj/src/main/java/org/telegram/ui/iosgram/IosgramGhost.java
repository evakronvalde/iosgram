package org.telegram.ui.iosgram;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.tlgen.*;

/**
 * #88 F8.1 / 32a D3 / 32d C3-03: ghost mode — each part is its own switch, all OFF by default.
 * 32d C3-03: split read suppression between private/secret chats ("ghost_read") and groups/channels ("ghost_read_channels").
 */
public final class IosgramGhost {

    private IosgramGhost() {
    }

    private static volatile int ghostMask = -1;

    private static int mask() {
        int m = ghostMask;
        if (m < 0) {
            final android.content.SharedPreferences p = IosgramConfig.prefs();
            final boolean gRead = p.getBoolean("ghost_read", false);
            final boolean gReadCh = p.contains("ghost_read_channels") ? p.getBoolean("ghost_read_channels", false) : gRead;
            m = (gRead ? 1 : 0)
              | (p.getBoolean("ghost_typing", false) ? 2 : 0)
              | (p.getBoolean("ghost_online", false) ? 4 : 0)
              | (p.getBoolean("ghost_stories", false) ? 8 : 0)
              | (gReadCh ? 16 : 0);
            ghostMask = m;
        }
        return m;
    }

    public static boolean noRead() {
        return (mask() & 1) != 0;
    }

    public static boolean noReadChannels() {
        return (mask() & 16) != 0;
    }

    /** 32d C3-03: dialog-aware Ghost Read check (private & secret chats vs groups/channels). */
    public static boolean noRead(long dialogId) {
        if (DialogObject.isChatDialog(dialogId)) {
            return noReadChannels();
        }
        return noRead();
    }

    public static boolean noTyping() {
        return (mask() & 2) != 0;
    }

    public static boolean noTyping(long dialogId) {
        return noTyping();
    }

    public static boolean noOnline() {
        return (mask() & 4) != 0;
    }

    public static boolean noStories() {
        return (mask() & 8) != 0;
    }

    public static boolean any() {
        return mask() != 0;
    }

    public static void invalidateCache() {
        ghostMask = -1;
    }

    public static void set(String key, boolean value) {
        IosgramConfig.prefs().edit().putBoolean(key, value).apply();
        ghostMask = -1;
        if ("ghost_online".equals(key) && value) {
            pushOfflineAllAccounts();
        }
        AndroidUtilities.runOnUIThread(() -> {
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                if (UserConfig.getInstance(a).isClientActivated()) {
                    NotificationCenter.getInstance(a).postNotificationName(
                        NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_STATUS);
                }
            }
        });
    }

    public static void pushOfflineNow(int account) {
        if (!noOnline() || account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) {
            return;
        }
        if (!UserConfig.getInstance(account).isClientActivated()) {
            return;
        }
        final TLMethod_account_updateStatus req = new TLMethod_account_updateStatus();
        req.offline = true;
        ConnectionsManager.getInstance(account).sendRequest((org.telegram.tgnet.TLMethod<?>) req, (res, err) -> {});
    }

    public static void pushOfflineAllAccounts() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            pushOfflineNow(a);
        }
    }
}
