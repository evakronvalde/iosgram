package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.SharedPreferences;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.LaunchActivity;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramAccountProfiles {
    private static final String[] FULL_FILES = null;
    private static final String KEY_ENABLED = "enabled";
    private static final String META = "iosgram_profiles";
    private static final String MIXED_FILE = "iosgram";
    private static final String[] MIXED_PREFIXES = null;

    private IosgramAccountProfiles() {
    }

    static {
        FULL_FILES = new String[]{"ios_ui", "themeconfig"};
        MIXED_PREFIXES = new String[]{"hide_stories", "confirm_calls", "download_boost", "sticker_scale_pct", "inapp_viewer", "inapp_browser", "accent_", "bubble_", "in_bubble", "custom_headers", "header_blur", "header_dim", "local_premium", "lazy_attach_camera", "rc_", "stats_negations", "export_options", "music_sort", "ghost_", "keep_edits", "keep_deleted"};
    }

    private static SharedPreferences prefs(String r2) {
        return ApplicationLoader.applicationContext.getSharedPreferences(r2, 0);
    }

    private static String slot(String r1, int r2) {
        return r1 + "__acc" + r2;
    }

    public static boolean enabled() {
        return prefs("iosgram_profiles").getBoolean("enabled", false);
    }

    public static void setEnabled(boolean r2, int r3) {
        prefs("iosgram_profiles").edit().putBoolean("enabled", r2).commit();
        if (r2 == false) goto L6;
        save(r3);
        return;
    }

    private static boolean mixedKey(String r5) {
        String[] r0 = MIXED_PREFIXES;
        int r1 = r0.length;
        int r3 = 0;
    L3:
        if (r3 >= r1) goto L9;
        if (r5.startsWith(r0[r3]) == true) goto L6;
        r3 = r3 + 1;
        goto L3
    L6:
        return true;
    L9:
        return false;
    }

    private static Map<String, ?> snapshot(String r2, boolean r3) {
        Map<String, ?> r4 = prefs(r2).getAll();
        if (r3 == true) goto L5;
        return r4;
    L5:
        HashMap r5 = new HashMap();
        Iterator<Map.Entry<String, ?>> r6 = r4.entrySet().iterator();
    L7:
        if (r6.hasNext() == false) goto L11;
        Map.Entry<String, ?> r0 = r6.next();
        if (mixedKey(r0.getKey()) == false) goto L7;
        r5.put(r0.getKey(), r0.getValue());
        goto L7
    L11:
        return r5;
    }

    private static void put(SharedPreferences.Editor r2, String r3, Object r4) {
        if ((r4 instanceof Boolean) == false) goto L7;
        r2.putBoolean(r3, ((Boolean) r4).booleanValue());
        return;
    L7:
        if ((r4 instanceof Integer) == false) goto L11;
        r2.putInt(r3, ((Integer) r4).intValue());
        return;
    L11:
        if ((r4 instanceof Long) == false) goto L15;
        r2.putLong(r3, ((Long) r4).longValue());
        return;
    L15:
        if ((r4 instanceof Float) == false) goto L19;
        r2.putFloat(r3, ((Float) r4).floatValue());
        return;
    L19:
        if ((r4 instanceof String) == false) goto L23;
        r2.putString(r3, (String) r4);
        return;
    L23:
        if ((r4 instanceof Set) == false) goto L26;
        r2.putStringSet(r3, (Set) r4);
        return;
    }

    private static void writeSlot(String r1, int r2, Map<String, ?> r3) {
        SharedPreferences.Editor r4 = prefs(slot(r1, r2)).edit().clear();
        Iterator<Map.Entry<String, ?>> r5 = r3.entrySet().iterator();
    L4:
        if (r5.hasNext() == false) goto L6;
        Map.Entry<String, ?> r6 = r5.next();
        put(r4, r6.getKey(), r6.getValue());
        goto L4
    L6:
        r4.putBoolean("__slot", true);
        r4.commit();
    }

    private static void save(int r6) {
        String[] r0 = FULL_FILES;
        int r1 = r0.length;
        int r3 = 0;
    L3:
        if (r3 >= r1) goto L5;
        String r4 = r0[r3];
        writeSlot(r4, r6, snapshot(r4, false));
        r3 = r3 + 1;
        goto L3
    L5:
        writeSlot("iosgram", r6, snapshot("iosgram", true));
    }

    private static boolean hasSlot(int r2) {
        return prefs(slot("iosgram", r2)).getBoolean("__slot", false);
    }

    private static Map<String, Object> slotData(String r1, int r2) {
        HashMap r0 = new HashMap(prefs(slot(r1, r2)).getAll());
        r0.remove("__slot");
        return r0;
    }

    public static boolean onSwitch(int r10, int r11) {
        if (enabled() == false) goto L35;
        if (r10 == r11) goto L35;
        save(r10);     // Catch: Throwable -> L33
        if (hasSlot(r11) == true) goto L9;
        save(r11);     // Catch: Throwable -> L33
        return false;
    L9:
        String[] r12 = FULL_FILES;     // Catch: Throwable -> L33
        int r1 = r12.length;     // Catch: Throwable -> L33
        int r3 = 0;
        boolean r4 = false;
    L11:
        if (r3 >= r1) goto L20;
        String r6 = r12[r3];     // Catch: Throwable -> L33
        Map<String, Object> r7 = slotData(r6, r11);     // Catch: Throwable -> L33
        if (r7.equals(new HashMap(snapshot(r6, false))) == true) goto L19;
        SharedPreferences.Editor r5 = prefs(r6).edit().clear();     // Catch: Throwable -> L33
        Iterator<Map.Entry<String, Object>> r8 = r7.entrySet().iterator();     // Catch: Throwable -> L33
    L16:
        if (r8.hasNext() == false) goto L18;
        Map.Entry<String, Object> r9 = r8.next();     // Catch: Throwable -> L33
        put(r5, r9.getKey(), r9.getValue());     // Catch: Throwable -> L33
        goto L16
    L18:
        r5.commit();     // Catch: Throwable -> L33
        r4 = true;
    L19:
        r3 = r3 + 1;     // Catch: Throwable -> L33
        goto L11
    L20:
        Map<String, Object> r13 = slotData("iosgram", r11);     // Catch: Throwable -> L33
        Map<String, ?> r14 = snapshot("iosgram", true);     // Catch: Throwable -> L33
        if (r13.equals(new HashMap(r14)) == true) goto L32;
        SharedPreferences.Editor r0 = prefs("iosgram").edit();     // Catch: Throwable -> L33
        Iterator<String> r15 = r14.keySet().iterator();     // Catch: Throwable -> L33
    L24:
        if (r15.hasNext() == false) goto L26;
        r0.remove(r15.next());     // Catch: Throwable -> L33
        goto L24
    L26:
        Iterator<Map.Entry<String, Object>> r16 = r13.entrySet().iterator();     // Catch: Throwable -> L33
    L28:
        if (r16.hasNext() == false) goto L30;
        Map.Entry<String, Object> r17 = r16.next();     // Catch: Throwable -> L33
        put(r0, r17.getKey(), r17.getValue());     // Catch: Throwable -> L33
        goto L28
    L30:
        r0.commit();     // Catch: Throwable -> L33
        IosgramGhost.invalidateCache();     // Catch: Throwable -> L33
        return true;
    L32:
        return r4;
    L33:
        th = move-exception;
        FileLog.e(th);
    L35:
        return false;
    }

    public static void clearSlot(int r4) {
        String[] r0 = FULL_FILES;     // Catch: Throwable -> L7
        int r1 = r0.length;     // Catch: Throwable -> L7
        int r2 = 0;
    L3:
        if (r2 >= r1) goto L5;
        prefs(slot(r0[r2], r4)).edit().clear().apply();     // Catch: Throwable -> L7
        r2 = r2 + 1;     // Catch: Throwable -> L7
        goto L3
    L5:
        prefs(slot("iosgram", r4)).edit().clear().apply();     // Catch: Throwable -> L7
        return;
    L7:
        th = move-exception;
        FileLog.e(th);
    }

    public static void applySoftReload(Activity r5, int r6) {
        IosgramConfig.reloadCachedPrefs();     // Catch: Throwable -> L16
        boolean r0 = IosgramLocalPremium.enabled();     // Catch: Throwable -> L16
        if (UserConfig.getInstance(r6).isClientActivated() == false) goto L12;
        TLRPC.User r1 = UserConfig.getInstance(r6).getCurrentUser();     // Catch: Throwable -> L16
        MessagesController r4 = MessagesController.getInstance(r6);     // Catch: Throwable -> L16
        if (r0 == true) goto L10;
        if (r1 != null) goto L8;
    L9:
        boolean r2 = false;
    L11:
        r4.updatePremium(r2);     // Catch: Throwable -> L16
        NotificationCenter.getInstance(r6).postNotificationName(NotificationCenter.currentUserPremiumStatusChanged, new Object[0]);     // Catch: Throwable -> L16
        NotificationCenter.getInstance(r6).postNotificationName(NotificationCenter.updateInterfaces, new Object[]{Integer.valueOf(MessagesController.UPDATE_MASK_ALL)});     // Catch: Throwable -> L16
        goto L12
    L8:
        if (r1.premium == false) goto L9;
    L10:
        r2 = true;
    L12:
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewTheme, new Object[]{Boolean.FALSE});     // Catch: Throwable -> L16
        if ((r5 instanceof LaunchActivity) == false) goto L21;
        ((LaunchActivity) r5).rebuildAllFragments(true);     // Catch: Throwable -> L16
        return;
    L21:
        return;
    L16:
        th = move-exception;
        FileLog.e(th);
    }
}
