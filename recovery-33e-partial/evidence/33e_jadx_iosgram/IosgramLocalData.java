package org.telegram.ui.iosgram;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramLocalData {
    private IosgramLocalData() {
    }

    public static boolean hasAnyData(int r2) {
    L9:
        th = move-exception;
        FileLog.e(th);
        return false;
    L3:
        if (IosgramDeleted.hasDataForAccount(r2) == false) goto L5;
    L8:
        return true;
    L5:
        if (IosgramEditHistory.hasDataForAccount(r2) == true) goto L8;
        if (IosgramHiddenChats.getInstance(r2).hasSets() == true) goto L8;
        return false;
    }

    public static void eraseForAccount(int r5) {
        long r1 = UserConfig.getInstance(r5).getClientUserId();     // Catch: Throwable -> L8
        IosgramDeleted.clearForAccount(r5);     // Catch: Throwable -> L8
        IosgramEditHistory.clearForAccount(r5);     // Catch: Throwable -> L8
        if (r1 == 0) goto L6;
        IosgramHiddenChats.getInstance(r5).lock();     // Catch: Throwable -> L8
        ApplicationLoader.applicationContext.getSharedPreferences("iosgram_hidden_u" + r1, 0).edit().clear().apply();     // Catch: Throwable -> L8
    L6:
        IosgramAccountProfiles.clearSlot(r5);     // Catch: Throwable -> L8
        return;
    L8:
        th = move-exception;
        FileLog.e(th);
    }
}
