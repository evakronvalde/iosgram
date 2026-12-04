package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC$TL_error;
import org.telegram.tgnet.tl.TL_account$updateStatus;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramGhost {
    private static volatile int ghostMask = -1;

    static {
    }

    static /* synthetic */ void lambda$pushOfflineNow$1(TLObject r0, TLRPC$TL_error r1) {
    }

    private IosgramGhost() {
    }

    private static int mask() {
        int r0 = ghostMask;
        if (r0 >= 0) goto L25;
        SharedPreferences r1 = IosgramConfig.prefs();
        int r2 = 0;
        boolean r3 = r1.getBoolean("ghost_read", false);
        if (r1.contains("ghost_read_channels") == false) goto L7;
        boolean r4 = r1.getBoolean("ghost_read_channels", false);
    L9:
        if (r1.getBoolean("ghost_typing", false) == false) goto L11;
        int r5 = 2;
    L12:
        int r6 = (r3 ? 1 : 0) | r5;
        if (r1.getBoolean("ghost_online", false) == false) goto L15;
        int r7 = 4;
    L16:
        int r8 = r6 | r7;
        if (r1.getBoolean("ghost_stories", false) == false) goto L19;
        int r9 = 8;
    L20:
        int r10 = r8 | r9;
        if (r4 == false) goto L23;
        r2 = 16;
    L23:
        int r11 = r10 | r2;
        ghostMask = r11;
        return r11;
    L19:
        r9 = 0;
        goto L20
    L15:
        r7 = 0;
        goto L16
    L11:
        r5 = 0;
        goto L12
    L7:
        r4 = r3 ? 1 : 0;
        goto L9
    L25:
        return r0;
    }

    public static boolean noRead() {
        if ((mask() & 1) == 0) goto L5;
        return true;
    L5:
        return false;
    }

    public static boolean noReadChannels() {
        if ((mask() & 16) == 0) goto L6;
        return true;
    L6:
        return false;
    }

    public static boolean noRead(long r0) {
        if (DialogObject.isChatDialog(r0) == false) goto L7;
        return noReadChannels();
    L7:
        return noRead();
    }

    public static boolean noTyping() {
        if ((mask() & 2) == 0) goto L6;
        return true;
    L6:
        return false;
    }

    public static boolean noTyping(long r0) {
        return noTyping();
    }

    public static boolean noOnline() {
        if ((mask() & 4) == 0) goto L6;
        return true;
    L6:
        return false;
    }

    public static boolean noStories() {
        if ((mask() & 8) == 0) goto L6;
        return true;
    L6:
        return false;
    }

    public static boolean any() {
        if (mask() == 0) goto L6;
        return true;
    L6:
        return false;
    }

    public static void invalidateCache() {
        ghostMask = -1;
    }

    public static void set(String r1, boolean r2) {
        IosgramConfig.prefs().edit().putBoolean(r1, r2).apply();
        ghostMask = -1;
        if ("ghost_online".equals(r1) == false) goto L6;
        if (r2 == false) goto L6;
        pushOfflineAllAccounts();
    L6:
        AndroidUtilities.runOnUIThread(new IosgramGhost$$ExternalSyntheticLambda0());
    }

    static /* synthetic */ void lambda$set$0() {
        int r1 = 0;
    L4:
        if (r1 >= 5) goto L9;
        if (UserConfig.getInstance(r1).isClientActivated() == false) goto L8;
        NotificationCenter.getInstance(r1).postNotificationName(NotificationCenter.updateInterfaces, new Object[]{Integer.valueOf(MessagesController.UPDATE_MASK_STATUS)});
    L8:
        r1 = r1 + 1;
        goto L4
    }

    public static void pushOfflineNow(int r2) {
        if (noOnline() == false) goto L11;
        if (r2 >= 0) goto L6;
        return;
    L6:
        if (r2 < 5) goto L8;
        return;
    L8:
        if (UserConfig.getInstance(r2).isClientActivated() == false) goto L14;
        TL_account$updateStatus r0 = new TL_account$updateStatus();
        r0.offline = true;
        ConnectionsManager.getInstance(r2).sendRequest(r0, new IosgramGhost$$ExternalSyntheticLambda1());
        return;
    L14:
        return;
    }

    public static void pushOfflineAllAccounts() {
        int r0 = 0;
    L4:
        if (r0 >= 5) goto L6;
        pushOfflineNow(r0);
        r0 = r0 + 1;
        goto L4
    }
}
