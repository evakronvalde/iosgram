package org.telegram.ui.iosgram;

import android.content.Context;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;

/**
 * 32a D7 (with user override):
 * Local iOSgram history (Saved Deleted Messages, Edit History, Hidden Chats sets, per-account settings slot)
 * is KEPT by default on Logout unless the user explicitly selects «Выйти и стереть данные iOSgram» in the logout alert.
 */
public final class IosgramLocalData {

    private IosgramLocalData() {
    }

    public static boolean hasAnyData(int account) {
        try {
            if (IosgramDeleted.hasDataForAccount(account) || IosgramEditHistory.hasDataForAccount(account)) {
                return true;
            }
            if (IosgramHiddenChats.getInstance(account).hasSets()) {
                return true;
            }
            if (IosgramWrappedStore.getInstance(account).getStorageSizeBytes() > 0L
                    || IosgramWrappedV3Store.getInstance(account).exists()) {
                return true;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return false;
    }

    /** Wipes local iOSgram history/data ONLY when the user explicitly chooses to erase it during logout. */
    public static void eraseForAccount(int account) {
        try {
            final long userId = UserConfig.getInstance(account).getClientUserId();
            IosgramDeleted.clearForAccount(account);
            IosgramEditHistory.clearForAccount(account);
            IosgramWrappedCoordinator.getInstance(account).cancel();
            IosgramWrappedStore.getInstance(account).deleteAll();
            IosgramWrappedV3Store.getInstance(account).deleteAll();
            IosgramWrappedSecrets.clearAccountExclusions(account);
            if (userId != 0) {
                IosgramHiddenChats.getInstance(account).lock();
                ApplicationLoader.applicationContext
                    .getSharedPreferences("iosgram_hidden_u" + userId, Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .apply();
            }
            IosgramAccountProfiles.clearSlot(account);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
