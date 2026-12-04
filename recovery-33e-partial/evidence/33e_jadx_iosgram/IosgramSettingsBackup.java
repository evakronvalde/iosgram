package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramSettingsBackup {
    private static final String[] BLOCKED_PREFIXES = null;

    private IosgramSettingsBackup() {
    }

    static {
        BLOCKED_PREFIXES = new String[]{"user_api_", "ws_proxy_secret", "hidden_", "crash_"};
    }

    private static boolean isAllowedKey(String r5) {
        if (r5 != null) goto L5;
    L14:
        return false;
    L5:
        if (r5.isEmpty() == true) goto L14;
        String[] r1 = BLOCKED_PREFIXES;
        int r2 = r1.length;
        int r3 = 0;
    L7:
        if (r3 >= r2) goto L12;
        if (r5.startsWith(r1[r3]) == true) goto L10;
        r3 = r3 + 1;
        goto L7
    L10:
        return false;
    L12:
        return true;
    }

    public static String exportToJsonString() throws Exception {
        JSONObject r0 = new JSONObject();
        r0.put("app", "iOSgram");
        r0.put("stage", "33e");
        r0.put("exported_at", System.currentTimeMillis() / 1000);
        r0.put("iosgram", dumpPrefs("iosgram"));
        r0.put("ios_ui", dumpPrefs("ios_ui"));
        return r0.toString(2);
    }

    public static boolean writeToUri(Context r2, Uri r3) {
        OutputStream r4 = r2.getContentResolver().openOutputStream(r3);     // Catch: Throwable -> L20
        if (r4 != null) goto L24;
        if (r4 == null) goto L7;
        r4.close();     // Catch: Throwable -> L20
    L7:
        return false;
    L24:
        r4.write(exportToJsonString().getBytes(StandardCharsets.UTF_8));     // Catch: Throwable -> L13
        r4.flush();     // Catch: Throwable -> L13
    L10:
        if (r4 == null) goto L12;
        r4.close();     // Catch: Throwable -> L20
    L12:
        return true;
    L13:
        th = move-exception;
        if (r4 != null) goto L26;
    L19:
        throw th;     // Catch: Throwable -> L20
    L26:
        r4.close();     // Catch: Throwable -> L17
    L17:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L20
    L20:
        th = move-exception;
        FileLog.e(th);
        return false;
    }

    public static boolean importFromUri(Context r6, Uri r7) {
        InputStream r8 = r6.getContentResolver().openInputStream(r7);     // Catch: Throwable -> L34
        if (r8 != null) goto L38;
        if (r8 != null) goto L14;
        return false;
    L14:
        r8.close();     // Catch: Throwable -> L34
    L15:
        return false;
    L38:
        ByteArrayOutputStream r9 = new ByteArrayOutputStream();     // Catch: Throwable -> L27
        byte[] r3 = new byte[8192];     // Catch: Throwable -> L27
    L8:
        int r4 = r8.read(r3);     // Catch: Throwable -> L27
        if (r4 < 0) goto L16;
        r9.write(r3, 0, r4);     // Catch: Throwable -> L27
        if (r9.size() <= 2097152) goto L8;
        if (r8 == null) goto L15;
    L16:
        JSONObject r5 = new JSONObject(new String(r9.toByteArray(), StandardCharsets.UTF_8));     // Catch: Throwable -> L27
        if (r5.has("iosgram") == false) goto L20;
        restorePrefs("iosgram", r5.getJSONObject("iosgram"));     // Catch: Throwable -> L27
    L20:
        if (r5.has("ios_ui") == false) goto L22;
        restorePrefs("ios_ui", r5.getJSONObject("ios_ui"));     // Catch: Throwable -> L27
    L22:
        IosgramConfig.reloadCachedPrefs();     // Catch: Throwable -> L27
    L24:
        if (r8 == null) goto L26;
        r8.close();     // Catch: Throwable -> L34
    L26:
        return true;
    L27:
        th = move-exception;
        if (r8 != null) goto L40;
    L33:
        throw th;     // Catch: Throwable -> L34
    L40:
        r8.close();     // Catch: Throwable -> L31
    L31:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L34
    L34:
        th = move-exception;
        FileLog.e(th);
        return false;
    }

    private static JSONObject dumpPrefs(String r7) throws Exception {
        SharedPreferences r8 = ApplicationLoader.applicationContext.getSharedPreferences(r7, 0);
        JSONObject r0 = new JSONObject();
        Iterator<Map.Entry<String, ?>> r9 = r8.getAll().entrySet().iterator();
    L4:
        if (r9.hasNext() == false) goto L31;
        Map.Entry<String, ?> r1 = r9.next();
        String r2 = r1.getKey();
        if (isAllowedKey(r2) == false) goto L4;
        Object r3 = r1.getValue();
        if ((r3 instanceof Boolean) == true) goto L9;
        if ((r3 instanceof Integer) == true) goto L12;
        if ((r3 instanceof Long) == true) goto L15;
        if ((r3 instanceof Float) == true) goto L18;
        if ((r3 instanceof String) == true) goto L21;
        if ((r3 instanceof Set) == false) goto L4;
        JSONArray r4 = new JSONArray();
        Iterator r5 = ((Set) r3).iterator();
    L26:
        if (r5.hasNext() == false) goto L30;
        Object r6 = r5.next();
        if (r6 == null) goto L26;
        r4.put(String.valueOf(r6));
        goto L26
    L30:
        r0.put(r2, new JSONObject().put("t", "set").put("v", r4));
        goto L4
    L21:
        r0.put(r2, new JSONObject().put("t", "s").put("v", r3));
        goto L4
    L18:
        r0.put(r2, new JSONObject().put("t", "f").put("v", ((Float) r3).doubleValue()));
        goto L4
    L15:
        r0.put(r2, new JSONObject().put("t", "l").put("v", r3));
        goto L4
    L12:
        r0.put(r2, new JSONObject().put("t", "i").put("v", r3));
        goto L4
    L9:
        r0.put(r2, new JSONObject().put("t", "b").put("v", r3));
        goto L4
    L31:
        return r0;
    }

    private static void restorePrefs(String r7, JSONObject r8) {
        SharedPreferences.Editor r9 = ApplicationLoader.applicationContext.getSharedPreferences(r7, 0).edit();
        Iterator<String> r0 = r8.keys();
    L4:
        if (r0.hasNext() == false) goto L45;
        String r2 = r0.next();
        if (isAllowedKey(r2) == false) goto L4;
        JSONObject r3 = r8.optJSONObject(r2);
        if (r3 == null) goto L4;
        String r4 = r3.optString("t", "");
        r4.hashCode();
        byte r6 = -1;
        switch(r4.hashCode()) {
            case 98: goto L28;
            case 102: goto L25;
            case 105: goto L22;
            case 108: goto L19;
            case 115: goto L16;
            case 113762: goto L13;
            default: goto L31;
        };
    L13:
        if (r4.equals("set") == false) goto L31;
        r6 = 5;
        goto L31
    L16:
        if (r4.equals("s") == false) goto L31;
        r6 = 4;
        goto L31
    L19:
        if (r4.equals("l") == false) goto L31;
        r6 = 3;
        goto L31
    L22:
        if (r4.equals("i") == false) goto L31;
        r6 = 2;
        goto L31
    L25:
        if (r4.equals("f") == false) goto L31;
        r6 = 1;
        goto L31
    L28:
        if (r4.equals("b") == false) goto L31;
        r6 = 0;
    L31:
        switch(r6) {
            case 0: goto L44;
            case 1: goto L43;
            case 2: goto L42;
            case 3: goto L41;
            case 4: goto L40;
            case 5: goto L33;
            default: goto L4;
        };
    L33:
        JSONArray r5 = r3.optJSONArray("v");
        if (r5 == null) goto L4;
        HashSet r10 = new HashSet();
        int r11 = 0;
    L37:
        if (r11 >= r5.length()) goto L39;
        r10.add(r5.optString(r11));
        r11 = r11 + 1;
        goto L37
    L39:
        r9.putStringSet(r2, r10);
        goto L4
    L40:
        r9.putString(r2, r3.optString("v"));
        goto L4
    L41:
        r9.putLong(r2, r3.optLong("v"));
        goto L4
    L42:
        r9.putInt(r2, r3.optInt("v"));
        goto L4
    L43:
        r9.putFloat(r2, (float) r3.optDouble("v"));
        goto L4
    L44:
        r9.putBoolean(r2, r3.optBoolean("v"));
        goto L4
    L45:
        r9.commit();
    }
}
