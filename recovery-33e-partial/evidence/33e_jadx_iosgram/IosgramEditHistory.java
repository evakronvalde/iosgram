package org.telegram.ui.iosgram;

import android.text.TextUtils;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramEditHistory {
    private static final JSONObject[] data = null;
    private static volatile int enabledCache = -1;
    private static final Object lock = null;

    public static final class Version {
        public final int date;
        public final String text;

        Version(int r1, String r2) {
            this.date = r1;
            this.text = r2;
        }
    }

    private IosgramEditHistory() {
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r0v1 */
    /* JADX WARN: Type inference failed for: r0v3, types: [boolean, int] */
    /* JADX WARN: Type inference failed for: r0v4 */
    /* JADX WARN: Type inference failed for: r0v5 */
    /* JADX WARN: Type inference failed for: r0v6 */
    public static boolean enabled() {
        int r0 = enabledCache;
        ?? r1 = r0;
        if (r0 >= 0) goto L7;
        ?? r2 = IosgramConfig.prefs().getBoolean("keep_edits", false);
        enabledCache = r2;
        r1 = r2;
        if (r2 != 1) goto L7;
        warmAllAsync();
        r1 = r2;
    L7:
        if (r1 != 1) goto L9;
        return true;
    L9:
        return false;
    }

    public static void setEnabled(boolean r2) {
        enabledCache = r2 ? 1 : 0;
        IosgramConfig.prefs().edit().putBoolean("keep_edits", r2).apply();
        if (r2 == false) goto L6;
        warmAllAsync();
        return;
    }

    private static void warmAllAsync() {
        Utilities.globalQueue.postRunnable(new IosgramEditHistory$$ExternalSyntheticLambda0());
    }

    static /* synthetic */ void lambda$warmAllAsync$0() {
        int r0 = 0;
    L3:
        JSONObject[] r1 = data;
        if (r0 >= r1.length) goto L21;
        if (UserConfig.getInstance(r0).isClientActivated() == false) goto L20;
        if (r1[r0] != null) goto L20;
        if (file(r0).exists() == false) goto L20;
        Object r2 = lock;
        monitor-enter(r2);
        load(r0);     // Catch: Throwable -> L18
        monitor-exit(r2);     // Catch: Throwable -> L18
    L18:
        th = move-exception;
        throw th;
    L20:
        r0 = r0 + 1;
        goto L3
    }

    static {
        lock = new Object();
        data = new JSONObject[5];
    }

    private static File file(int r3) {
        File r0 = new File(ApplicationLoader.getFilesDirFixed(), "iosgram_edits");
        r0.mkdirs();
        return new File(r0, r3 + ".json");
    }

    private static JSONObject load(int r9) {
        JSONObject r0 = data[r9];
        if (r0 == null) goto L5;
        return r0;
    L5:
        JSONObject r1 = new JSONObject();
        File r2 = file(r9);
        if (r2.exists() == true) goto L36;
    L28:
        data[r9] = r1;
        return r1;
    L36:
        FileInputStream r3 = new FileInputStream(r2);     // Catch: Throwable -> L24
        int r4 = (int) r2.length();     // Catch: Throwable -> L18
        byte[] r5 = new byte[r4];     // Catch: Throwable -> L18
        int r6 = 0;
    L9:
        if (r6 >= r4) goto L13;
        int r7 = r3.read(r5, r6, r4 - r6);     // Catch: Throwable -> L18
        if (r7 < 0) goto L13;
        r6 = r6 + r7;     // Catch: Throwable -> L18
    L13:
        JSONObject r8 = new JSONObject(new String(r5, 0, r6, StandardCharsets.UTF_8));     // Catch: Throwable -> L18
        r3.close();     // Catch: Throwable -> L16
    L27:
        r1 = r8;
    L16:
        Throwable th = th;
    L26:
        FileLog.e(th);
        goto L27
    L18:
        th = move-exception;
        r3.close();     // Catch: Throwable -> L21
    L23:
        throw th;     // Catch: Throwable -> L24
    L21:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L24
    L24:
        th = move-exception;
        r8 = r1;
        th = th;
        goto L26
    }

    private static String key(long r1, int r3) {
        return r1 + "_" + r3;
    }

    public static void add(final int r3, long r4, int r6, int r7, String r8) {
        if (r3 >= 0) goto L4;
        return;
    L4:
        if (r3 >= data.length) goto L33;
        if (r6 <= 0) goto L34;
        if (r8 == null) goto L35;
        Object r0 = lock;
        monitor-enter(r0);
        JSONObject r1 = load(r3);     // Catch: Throwable -> L22
        JSONArray r2 = r1.optJSONArray(key(r4, r6));     // Catch: Throwable -> L22
        if (r2 != null) goto L13;
        r2 = new JSONArray();     // Catch: Throwable -> L22
        r1.put(key(r4, r6), r2);     // Catch: Throwable -> L22
    L13:
        if (r2.length() > 0) goto L15;
    L18:
        r2.put(new JSONArray().put(r7).put(r8));     // Catch: Throwable -> L22
        final String r5 = r1.toString();     // Catch: Throwable -> L22
        monitor-exit(r0);     // Catch: Throwable -> L28
        Utilities.globalQueue.postRunnable(new IosgramEditHistory$$ExternalSyntheticLambda1(r3, r5));
        return;
    L15:
        if (TextUtils.equals(r2.getJSONArray(r2.length() - 1).optString(1), r8) == false) goto L18;
        monitor-exit(r0);     // Catch: Throwable -> L28
        return;
    L22:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L28
        return;
    L28:
        th = move-exception;
        throw th;
    L35:
        return;
    L34:
        return;
    }

    static /* synthetic */ void lambda$add$1(int r5, String r6) {
        Object r0 = lock;
        monitor-enter(r0);
        File r7 = file(r5);     // Catch: Throwable -> L25
        File r1 = new File(r7.getParentFile(), r7.getName() + ".tmp");     // Catch: Throwable -> L25
        FileOutputStream r2 = new FileOutputStream(r1);     // Catch: Throwable -> L19
        r2.write(r6.getBytes(StandardCharsets.UTF_8));     // Catch: Throwable -> L13
        r2.getFD().sync();     // Catch: Throwable -> L13
        r2.close();     // Catch: Throwable -> L19
        if (r1.renameTo(r7) == true) goto L11;
        r7.delete();     // Catch: Throwable -> L25
        r1.renameTo(r7);     // Catch: Throwable -> L25
    L11:
        monitor-exit(r0);     // Catch: Throwable -> L25
        return;
    L13:
        th = move-exception;
        r2.close();     // Catch: Throwable -> L16
    L18:
        throw th;     // Catch: Throwable -> L19
    L16:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L19
    L19:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L25
        return;
    L25:
        th = move-exception;
        throw th;
    }

    public static ArrayList<Version> get(MessageObject r8) {
        ArrayList<Version> r0 = new ArrayList();
        if (r8 != null) goto L5;
    L29:
        return r0;
    L5:
        if (r8.getId() <= 0) goto L29;
        int r1 = r8.currentAccount;
        if (r1 < 0) goto L29;
        if (r1 >= data.length) goto L29;
        Object r2 = lock;
        monitor-enter(r2);
        JSONArray r9 = load(r1).optJSONArray(key(r8.getDialogId(), r8.getId()));     // Catch: Throwable -> L27
        if (r9 != null) goto L16;
        monitor-exit(r2);     // Catch: Throwable -> L27
        return r0;
    L16:
        int r3 = 0;
    L18:
        if (r3 >= r9.length()) goto L23;
        JSONArray r4 = r9.optJSONArray(r3);     // Catch: Throwable -> L27
        if (r4 == null) goto L22;
        r0.add(new Version(r4.optInt(0), r4.optString(1)));     // Catch: Throwable -> L27
    L22:
        r3 = r3 + 1;     // Catch: Throwable -> L27
        goto L18
    L23:
        monitor-exit(r2);     // Catch: Throwable -> L27
        return r0;
    L27:
        th = move-exception;
        throw th;
    }

    public static boolean has(MessageObject r1) {
        if (r1 != null) goto L4;
        return false;
    L4:
        if (r1.isEdited() == true) goto L6;
        return false;
    L6:
        if (get(r1).isEmpty() == true) goto L12;
        return true;
    L12:
        return false;
    }

    public static boolean hasDataForAccount(int r1) {
        if (r1 >= 0) goto L4;
        return false;
    L4:
        if (r1 < data.length) goto L6;
        return false;
    L6:
        if (file(r1).exists() == false) goto L12;
        return true;
    L12:
        return false;
    }

    public static void clearForAccount(int r3) {
        if (r3 < 0) goto L15;
        JSONObject[] r0 = data;
        if (r3 >= r0.length) goto L18;
        Object r1 = lock;
        monitor-enter(r1);
        r0[r3] = null;     // Catch: Throwable -> L13
        file(r3).delete();     // Catch: Throwable -> L13
        monitor-exit(r1);     // Catch: Throwable -> L13
        return;
    L13:
        th = move-exception;
        throw th;
    L18:
        return;
    }

    public static void clear() {
        Object r0 = lock;
        monitor-enter(r0);
        int r1 = 0;
    L14:
        JSONObject[] r2 = data;     // Catch: Throwable -> L12
        if (r1 >= r2.length) goto L8;
        r2[r1] = null;     // Catch: Throwable -> L12
        file(r1).delete();     // Catch: Throwable -> L12
        r1 = r1 + 1;     // Catch: Throwable -> L12
        goto L14
    L8:
        monitor-exit(r0);     // Catch: Throwable -> L12
        return;
    L12:
        th = move-exception;
        throw th;
    }
}
