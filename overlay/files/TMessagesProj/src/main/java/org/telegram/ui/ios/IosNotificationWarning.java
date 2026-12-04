package org.telegram.ui.ios;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

/**
 * Stage 27 (#47): iOS `DeviceAccess` notifications warning (PeerInfoScreen / NotificationsAndSoundsController).
 *
 * iOS shows «!» on the Settings tab and on «Уведомления и звуки» while notifications are not allowed, unless the user
 * tapped ✕ on the warning and confirmed «Не включать» (permissionWarningKey(.notifications) timestamp &gt; 0).
 * Android cannot tell "denied for good" from "not asked yet" without an Activity, so the warning is always
 * dismissable here (the iOS `.unreachable` branch) — the reason is explained on the Notifications screen.
 */
public final class IosNotificationWarning {

    private static final String KEY_SUPPRESSED = "notif_warning_suppressed";

    private IosNotificationWarning() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("ios_ui", Context.MODE_PRIVATE);
    }

    public static boolean notificationsAllowed() {
        try {
            return androidx.core.app.NotificationManagerCompat.from(ApplicationLoader.applicationContext).areNotificationsEnabled();
        } catch (Exception e) {
            return true;
        }
    }

    public static boolean isSuppressed() {
        return prefs().getLong(KEY_SUPPRESSED, 0) > 0;
    }

    public static void suppress() {
        prefs().edit().putLong(KEY_SUPPRESSED, System.currentTimeMillis() / 1000).apply();
    }

    /** «!» on the Settings tab and the Notifications row. */
    public static boolean isActive() {
        return !notificationsAllowed() && !isSuppressed();
    }

    /** The info block at the top of Notifications and Sounds (shown even when suppressed: iOS `.denied`/`.notDetermined`). */
    public static boolean shouldShowInfo() {
        return !notificationsAllowed();
    }
}
