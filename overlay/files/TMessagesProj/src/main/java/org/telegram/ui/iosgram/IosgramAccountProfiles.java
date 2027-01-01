package org.telegram.ui.iosgram;

import org.telegram.tlgen.*;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * #83 X2: separate app settings for every account (opt-in, «Функции iOSgram»). Everything that is not tied to the
 * account on the server — the theme and night mode, iOS UI options, accent / bubble colours, the local Premium, the
 * iOSgram feature switches — is kept in a slot per account. Switching accounts saves the slot of the account being left
 * and restores the slot of the target; if anything differs, the app restarts so that every cache picks it up.
 * Network / proxy / update / API-key settings stay shared (they are not in the whitelist).
 */
public final class IosgramAccountProfiles {

    private IosgramAccountProfiles() {
    }

    private static final String META = "iosgram_profiles";
    private static final String KEY_ENABLED = "enabled";

    /** files copied whole */
    private static final String[] FULL_FILES = {"ios_ui", "themeconfig"};
    /** the shared «iosgram» file: only these keys (prefixes) are per account */
    private static final String MIXED_FILE = "iosgram";
    private static final String[] MIXED_PREFIXES = {
        "hide_stories", "confirm_calls", "confirm_send", "download_boost", "sticker_scale_pct", "inapp_viewer", "inapp_browser",
        "accent_", "bubble_", "in_bubble", "custom_headers", "header_blur", "header_dim", "local_premium",
        "lazy_attach_camera", "rc_", "stats_negations", "export_options", "music_sort", "ghost_", "keep_edits", "keep_deleted"
    };

    private static SharedPreferences prefs(String name) {
        return ApplicationLoader.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    private static String slot(String file, int account) {
        return file + "__acc" + account;
    }

    public static boolean enabled() {
        return prefs(META).getBoolean(KEY_ENABLED, false);
    }

    /** Turning it on stores the current settings as the slot of the current account. */
    public static void setEnabled(boolean value, int currentAccount) {
        prefs(META).edit().putBoolean(KEY_ENABLED, value).commit();
        if (value) {
            save(currentAccount);
        }
    }

    private static boolean mixedKey(String key) {
        for (String p : MIXED_PREFIXES) {
            if (key.startsWith(p)) return true;
        }
        return false;
    }

    /**
     * The interface scale (ui_scale / ui_scale_custom_pt) describes the device screen, not the account: it must never
     * be stored in or restored from a per-account slot, otherwise switching accounts could bring back an old
     * "System" value (the UI suddenly gets larger than the 415 pt default).
     */
    private static boolean deviceOnlyKey(String file, String key) {
        return "ios_ui".equals(file)
                && (org.telegram.ui.ios.IosUiScale.KEY.equals(key) || org.telegram.ui.ios.IosUiScale.KEY_CUSTOM_PT.equals(key));
    }

    private static Map<String, ?> snapshot(String file, boolean mixed) {
        final Map<String, ?> all = prefs(file).getAll();
        if (!mixed) {
            final HashMap<String, Object> out = new HashMap<>();
            for (Map.Entry<String, ?> e : all.entrySet()) {
                if (!deviceOnlyKey(file, e.getKey())) out.put(e.getKey(), e.getValue());
            }
            return out;
        }
        final HashMap<String, Object> out = new HashMap<>();
        for (Map.Entry<String, ?> e : all.entrySet()) {
            if (mixedKey(e.getKey())) out.put(e.getKey(), e.getValue());
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static void put(SharedPreferences.Editor ed, String key, Object v) {
        if (v instanceof Boolean) ed.putBoolean(key, (Boolean) v);
        else if (v instanceof Integer) ed.putInt(key, (Integer) v);
        else if (v instanceof Long) ed.putLong(key, (Long) v);
        else if (v instanceof Float) ed.putFloat(key, (Float) v);
        else if (v instanceof String) ed.putString(key, (String) v);
        else if (v instanceof Set) ed.putStringSet(key, (Set<String>) v);
    }

    private static void writeSlot(String file, int account, Map<String, ?> data) {
        final SharedPreferences.Editor ed = prefs(slot(file, account)).edit().clear();
        for (Map.Entry<String, ?> e : data.entrySet()) put(ed, e.getKey(), e.getValue());
        ed.putBoolean("__slot", true);
        ed.commit();
    }

    private static void save(int account) {
        for (String f : FULL_FILES) writeSlot(f, account, snapshot(f, false));
        writeSlot(MIXED_FILE, account, snapshot(MIXED_FILE, true));
    }

    private static boolean hasSlot(int account) {
        return prefs(slot(MIXED_FILE, account)).getBoolean("__slot", false);
    }

    private static Map<String, Object> slotData(String file, int account) {
        final HashMap<String, Object> out = new HashMap<>(prefs(slot(file, account)).getAll());
        out.remove("__slot");
        return out;
    }

    /**
     * Called before the switch. Saves the slot of {@code from}, restores {@code to}.
     *
     * @return true when the restored settings differ from the current ones — the caller restarts the app
     */
    public static boolean onSwitch(int from, int to) {
        if (!enabled() || from == to) return false;
        try {
            save(from);
            if (!hasSlot(to)) {
                save(to); // the first visit: the account starts with the current settings
                return false;
            }
            boolean changed = false;
            for (String f : FULL_FILES) {
                final Map<String, Object> target = slotData(f, to);
                if (!target.equals(new HashMap<>(snapshot(f, false)))) {
                    changed = true;
                    final HashMap<String, Object> keep = new HashMap<>();
                    for (Map.Entry<String, ?> e : prefs(f).getAll().entrySet()) {
                        if (deviceOnlyKey(f, e.getKey())) keep.put(e.getKey(), e.getValue());
                    }
                    final SharedPreferences.Editor ed = prefs(f).edit().clear();
                    for (Map.Entry<String, Object> e : target.entrySet()) put(ed, e.getKey(), e.getValue());
                    for (Map.Entry<String, Object> e : keep.entrySet()) put(ed, e.getKey(), e.getValue());
                    ed.commit();
                }
            }
            final Map<String, Object> target = slotData(MIXED_FILE, to);
            final Map<String, ?> current = snapshot(MIXED_FILE, true);
            if (!target.equals(new HashMap<>(current))) {
                changed = true;
                final SharedPreferences.Editor ed = prefs(MIXED_FILE).edit();
                for (String k : current.keySet()) ed.remove(k);
                for (Map.Entry<String, Object> e : target.entrySet()) put(ed, e.getKey(), e.getValue());
                ed.commit();
                IosgramGhost.invalidateCache();
            }
            return changed;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    public static void clearSlot(int account) {
        try {
            for (String f : FULL_FILES) {
                prefs(slot(f, account)).edit().clear().apply();
            }
            prefs(slot(MIXED_FILE, account)).edit().clear().apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /**
     * 32a D7: Applies restored per-account settings in-process without killing the app via Runtime.exit(0).
     */
    public static void applySoftReload(android.app.Activity activity, int account) {
        try {
            IosgramConfig.reloadCachedPrefs();
            final boolean lp = IosgramLocalPremium.enabled();
            if (org.telegram.messenger.UserConfig.getInstance(account).isClientActivated()) {
                final org.telegram.tlgen.TLGen_User me = org.telegram.messenger.UserConfig.getInstance(account).getCurrentUser();
                org.telegram.messenger.MessagesController.getInstance(account).updatePremium(lp || (me != null && me.premium));
                org.telegram.messenger.NotificationCenter.getInstance(account).postNotificationName(
                    org.telegram.messenger.NotificationCenter.currentUserPremiumStatusChanged);
                org.telegram.messenger.NotificationCenter.getInstance(account).postNotificationName(
                    org.telegram.messenger.NotificationCenter.updateInterfaces,
                    org.telegram.messenger.MessagesController.UPDATE_MASK_ALL);
            }
            org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(
                org.telegram.messenger.NotificationCenter.didSetNewTheme, false);
            if (activity instanceof org.telegram.ui.LaunchActivity) {
                ((org.telegram.ui.LaunchActivity) activity).rebuildAllFragments(true);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
