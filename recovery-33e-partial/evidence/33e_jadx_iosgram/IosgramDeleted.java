package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import androidx.collection.LongSparseArray;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.telegram.SQLite.SQLiteCursor;
import org.telegram.SQLite.SQLiteDatabase;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC$TL_error;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramDeleted {
    public static final int MODE_ALL_EXCEPT = 0;
    public static final int MODE_ONLY_SELECTED = 1;
    private static volatile int enabledCache = -1;
    private static final Object lock = null;
    private static final HashMap<Long, HashSet<Integer>>[] peerSets = null;
    private static final HashMap<Long, HashSet<Integer>>[] sets = null;

    static /* synthetic */ void lambda$revokeForPeerOnly$5(TLObject r0, TLRPC$TL_error r1) {
    }

    private IosgramDeleted() {
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r0v1 */
    /* JADX WARN: Type inference failed for: r0v3, types: [boolean, int] */
    /* JADX WARN: Type inference failed for: r0v4 */
    /* JADX WARN: Type inference failed for: r0v5 */
    public static boolean enabled() {
        int r0 = enabledCache;
        ?? r1 = r0;
        if (r0 >= 0) goto L6;
        ?? r2 = IosgramConfig.prefs().getBoolean("keep_deleted", false);
        enabledCache = r2;
        r1 = r2;
    L6:
        if (r1 != 1) goto L8;
        return true;
    L8:
        return false;
    }

    public static void setEnabled(boolean r2) {
        enabledCache = r2 ? 1 : 0;
        IosgramConfig.prefs().edit().putBoolean("keep_deleted", r2).apply();
    }

    private static SharedPreferences filterPrefs(int r3) {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_deleted_filter_" + r3, 0);
    }

    public static int filterMode(int r2) {
        return filterPrefs(r2).getInt("mode", 0);
    }

    public static void setFilterMode(int r1, int r2) {
        SharedPreferences.Editor r3 = filterPrefs(r1).edit();
        int r0 = 1;
        if (r2 == 1) goto L5;
        r0 = 0;
    L5:
        r3.putInt("mode", r0).apply();
    }

    public static HashSet<Long> getFilterDialogIds(int r3) {
        HashSet<Long> r0 = new HashSet();
        Set<String> r4 = filterPrefs(r3).getStringSet("dialogs", null);
        if (r4 == null) goto L10;
        Iterator<String> r5 = r4.iterator();
    L6:
        if (r5.hasNext() == false) goto L10;
        r0.add(Long.valueOf(Long.parseLong(r5.next())));     // Catch: NumberFormatException -> L11
    L10:
        return r0;
    }

    public static void setFilterDialogIds(int r6, Set<Long> r7) {
        HashSet r0 = new HashSet();
        if (r7 == null) goto L12;
        Iterator<Long> r8 = r7.iterator();
    L6:
        if (r8.hasNext() == false) goto L12;
        Long r1 = r8.next();
        if (r1 == null) goto L6;
        if (r1.longValue() == 0) goto L6;
        r0.add(String.valueOf(r1));
    L12:
        filterPrefs(r6).edit().putStringSet("dialogs", r0).apply();
    }

    public static boolean isDialogInFilterSet(int r0, long r1) {
        return getFilterDialogIds(r0).contains(Long.valueOf(r1));
    }

    public static void toggleDialogInFilterSet(int r2, long r3) {
        if (r3 != 0) goto L5;
        return;
    L5:
        HashSet<Long> r0 = getFilterDialogIds(r2);
        if (r0.remove(Long.valueOf(r3)) == true) goto L8;
        r0.add(Long.valueOf(r3));
    L8:
        setFilterDialogIds(r2, r0);
    }

    public static boolean shouldSaveForDialog(int r3, long r4) {
        if (r4 == 0) goto L5;
        boolean r5 = isDialogInFilterSet(r3, r4);
        if (filterMode(r3) != 1) goto L11;
        return r5;
    L11:
        if (r5 == true) goto L13;
        return true;
    L13:
        return false;
    L5:
        if (filterMode(r3) != 0) goto L7;
        return true;
    L7:
        return false;
    }

    public static void setSaveForDialogQuick(int r3, long r4, boolean r6) {
        if (r4 != 0) goto L5;
        return;
    L5:
        int r0 = filterMode(r3);
        HashSet<Long> r1 = getFilterDialogIds(r3);
        if (r0 != 1) goto L10;
        if (r6 == false) goto L9;
        r1.add(Long.valueOf(r4));
    L13:
        setFilterDialogIds(r3, r1);
        return;
    L9:
        r1.remove(Long.valueOf(r4));
        goto L13
    L10:
        if (r6 == false) goto L12;
        r1.remove(Long.valueOf(r4));
        goto L13
    L12:
        r1.add(Long.valueOf(r4));
        goto L13
    }

    public static String filterSummary(int r5) {
        int r0 = getFilterDialogIds(r5).size();
        if (filterMode(r5) != 0) goto L9;
        if (r0 != 0) goto L8;
        return IosgramConfig.t("Все чаты", "All Chats");
    L8:
        return String.format(Locale.US, IosgramConfig.t("Кроме %d", "Except %d"), new Object[]{Integer.valueOf(r0)});
    L9:
        if (r0 != 0) goto L13;
        return IosgramConfig.t("Не выбрано", "None Selected");
    L13:
        return String.format(Locale.US, IosgramConfig.t("Только %d", "Only %d"), new Object[]{Integer.valueOf(r0)});
    }

    static {
        sets = new HashMap[5];
        peerSets = new HashMap[5];
        lock = new Object();
    }

    private static File dir() {
        File r0 = new File(ApplicationLoader.getFilesDirFixed(), "iosgram_deleted");
        r0.mkdirs();
        return r0;
    }

    private static File file(int r3) {
        return new File(dir(), r3 + ".bin");
    }

    private static File peerFile(int r4) {
        return new File(dir(), "peer_" + r4 + ".bin");
    }

    private static HashMap<Long, HashSet<Integer>> readBinFile(File r5) {
        HashMap<Long, HashSet<Integer>> r0 = new HashMap();
        if (r5.exists() == true) goto L25;
    L22:
        return r0;
    L25:
        DataInputStream r1 = new DataInputStream(new BufferedInputStream(new FileInputStream(r5)));     // Catch: Throwable -> L20
    L26:
        if (r1.available() < 12) goto L12;
        long r2 = r1.readLong();     // Catch: Throwable -> L14
        int r6 = r1.readInt();     // Catch: Throwable -> L14
        HashSet<Integer> r4 = r0.get(Long.valueOf(r2));     // Catch: Throwable -> L14
        if (r4 != null) goto L10;
        Long r3 = Long.valueOf(r2);     // Catch: Throwable -> L14
        r4 = new HashSet();     // Catch: Throwable -> L14
        r0.put(r3, r4);     // Catch: Throwable -> L14
    L10:
        r4.add(Integer.valueOf(r6));     // Catch: Throwable -> L14
        goto L26
    L12:
        r1.close();     // Catch: Throwable -> L20
        return r0;
    L14:
        th = move-exception;
        r1.close();     // Catch: Throwable -> L17
    L19:
        throw th;     // Catch: Throwable -> L20
    L17:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L20
    L20:
        th = move-exception;
        FileLog.e(th);
        goto L22
    }

    private static void rewriteBinFile(File r6, HashMap<Long, HashSet<Integer>> r7) {
        File r0 = new File(r6.getParentFile(), r6.getName() + ".tmp");
        DataOutputStream r1 = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(r0, false)));     // Catch: Throwable -> L26
        Iterator<Map.Entry<Long, HashSet<Integer>>> r8 = r7.entrySet().iterator();     // Catch: Throwable -> L20
    L6:
        if (r8.hasNext() == false) goto L15;
        Map.Entry<Long, HashSet<Integer>> r2 = r8.next();     // Catch: Throwable -> L20
        long r3 = r2.getKey().longValue();     // Catch: Throwable -> L20
        HashSet<Integer> r4 = r2.getValue();     // Catch: Throwable -> L20
        if (r4 == null) goto L6;
        Iterator<Integer> r5 = r4.iterator();     // Catch: Throwable -> L20
    L11:
        if (r5.hasNext() == false) goto L6;
        Integer r9 = r5.next();     // Catch: Throwable -> L20
        if (r9 == null) goto L11;
        r1.writeLong(r3);     // Catch: Throwable -> L20
        r1.writeInt(r9.intValue());     // Catch: Throwable -> L20
        goto L11
    L15:
        r1.flush();     // Catch: Throwable -> L20
        if (r0.renameTo(r6) == true) goto L18;
        r6.delete();     // Catch: Throwable -> L20
        r0.renameTo(r6);     // Catch: Throwable -> L20
    L18:
        r1.close();     // Catch: Throwable -> L26
        return;
    L20:
        th = move-exception;
        r1.close();     // Catch: Throwable -> L23
    L25:
        throw th;     // Catch: Throwable -> L26
    L23:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L26
    L26:
        th = move-exception;
        FileLog.e(th);
    }

    private static HashMap<Long, HashSet<Integer>> load(int r2) {
        HashMap<Long, HashSet<Integer>>[] r0 = sets;
        HashMap<Long, HashSet<Integer>> r1 = r0[r2];
        if (r1 != null) goto L6;
        HashMap<Long, HashSet<Integer>> r3 = readBinFile(file(r2));
        r0[r2] = r3;
        return r3;
    L6:
        return r1;
    }

    private static HashMap<Long, HashSet<Integer>> loadPeer(int r2) {
        HashMap<Long, HashSet<Integer>>[] r0 = peerSets;
        HashMap<Long, HashSet<Integer>> r1 = r0[r2];
        if (r1 != null) goto L6;
        HashMap<Long, HashSet<Integer>> r3 = readBinFile(peerFile(r2));
        r0[r2] = r3;
        return r3;
    L6:
        return r1;
    }

    private static HashMap<Integer, Long> resolveDialogIdsFromDb(int r6, ArrayList<Integer> r7) {
        HashMap<Integer, Long> r0 = new HashMap();
        if (r7 != null) goto L5;
    L37:
        return r0;
    L5:
        if (r7.isEmpty() == true) goto L37;
        SQLiteDatabase r8 = MessagesStorage.getInstance(r6).getDatabase();     // Catch: Throwable -> L35
        if (r8 == null) goto L37;
        StringBuilder r1 = new StringBuilder();     // Catch: Throwable -> L35
        int r3 = 0;
    L10:
        if (r3 >= r7.size()) goto L21;
        Integer r4 = r7.get(r3);     // Catch: Throwable -> L35
        if (r4 == null) goto L19;
        if (r4.intValue() <= 0) goto L19;
        if (r1.length() <= 0) goto L18;
        r1.append(',');     // Catch: Throwable -> L35
    L18:
        r1.append(r4.intValue());     // Catch: Throwable -> L35
    L19:
        r3 = r3 + 1;     // Catch: Throwable -> L35
        goto L10
    L21:
        if (r1.length() == 0) goto L37;
        SQLiteCursor r9 = null;
        r9 = r8.queryFinalized("SELECT mid, uid FROM messages_v2 WHERE mid IN (" + r1 + ")", new Object[0]);     // Catch: Throwable -> L31
    L25:
        if (r9.next() == false) goto L28;
        r0.put(Integer.valueOf(r9.intValue(0)), Long.valueOf(r9.longValue(1)));     // Catch: Throwable -> L31
    L28:
        if (r9 == null) goto L37;
        r9.dispose();     // Catch: Throwable -> L35
        return r0;
    L31:
        th = move-exception;
        if (r9 == null) goto L34;
        r9.dispose();     // Catch: Throwable -> L35
    L34:
        throw th;     // Catch: Throwable -> L35
    L35:
        th = move-exception;
        FileLog.e(th);
        goto L37
    }

    public static LongSparseArray<ArrayList<Integer>> interceptServerDeletions(int r20, LongSparseArray<ArrayList<Integer>> r21) {
        LongSparseArray<ArrayList<Integer>> r1 = r21;
        if (r1 != null) goto L5;
    L91:
        return r21;
    L5:
        if (r1.size() == 0) goto L91;
        if (r20 < 0) goto L91;
        if (r20 >= sets.length) goto L91;
        boolean r2 = enabled();
        Object r3 = lock;
        monitor-enter(r3);
        boolean r4 = loadPeer(r20).isEmpty();     // Catch: Throwable -> L89
        monitor-exit(r3);     // Catch: Throwable -> L89
        if (r2 == true) goto L18;
        if (r4 == true) goto L91;
    L21:
        boolean r5 = false;
    L23:
        LongSparseArray r6 = new LongSparseArray();
        LongSparseArray<ArrayList<Integer>> r7 = new LongSparseArray();
        int r8 = 0;
    L25:
        if (r8 >= r1.size()) goto L81;
        long r11 = r1.keyAt(r8);
        long r13 = Math.abs(r11);
        ArrayList r9 = (ArrayList) r1.valueAt(r8);
        if (r9 == null) goto L79;
        if (r9.isEmpty() == true) goto L79;
        if (r13 != 0) goto L35;
        if (r2 == false) goto L35;
        if (r5 == false) goto L35;
        HashMap<Integer, Long> r10 = resolveDialogIdsFromDb(r20, r9);
    L36:
        int r12 = 0;
    L38:
        if (r12 >= r9.size()) goto L79;
        Integer r14 = (Integer) r9.get(r12);
        if (r14 != null) goto L42;
        boolean r19 = r2;
    L74:
        r12 = r12 + 1;
        r2 = r19;
        goto L38
    L42:
        r14.intValue();
        Object r18 = lock;
        monitor-enter(r18);
        r19 = r2;
        HashSet<Integer> r15 = loadPeer(r20).get(Long.valueOf(r13));     // Catch: Throwable -> L77
        if (r15 != null) goto L47;
    L49:
        boolean r16 = false;
    L50:
        monitor-exit(r18);     // Catch: Throwable -> L77
        if (r16 == true) goto L74;
        if (r19 == false) goto L64;
        if (r5 == false) goto L63;
        if (r13 == 0) goto L56;
        boolean r17 = shouldSaveForDialog(r20, -r13);
    L65:
        if (r17 == false) goto L70;
        ArrayList r22 = (ArrayList) r6.get(r11);
        if (r22 != null) goto L69;
        r22 = new ArrayList();
        r6.put(r11, r22);
    L69:
        r22.add(r14);
        goto L74
    L70:
        ArrayList r23 = (ArrayList) r7.get(r11);
        if (r23 != null) goto L73;
        r23 = new ArrayList();
        r7.put(r11, r23);
    L73:
        r23.add(r14);
        goto L74
    L56:
        if (r10 == null) goto L58;
        Long r24 = r10.get(r14);
    L59:
        if (r24 == null) goto L62;
        r17 = shouldSaveForDialog(r20, r24.longValue());
        goto L65
    L62:
        if (filterMode(r20) != 0) goto L64;
    L58:
        r24 = null;
    L63:
        r17 = true;
    L64:
        r17 = false;
        goto L65
    L47:
        if (r15.contains(r14) == false) goto L49;
        r16 = true;
    L77:
        th = move-exception;
        throw th;
    L35:
        r10 = null;
    L79:
        r8 = r8 + 1;
        r1 = r21;
        r2 = r2;
        goto L25
    L81:
        if (r6.size() <= 0) goto L84;
        mark(r20, r6);
        clearPhantomUnreadForKeptDeletions(r20, r6);
    L84:
        if (r7.size() <= 0) goto L86;
        return r7;
    L86:
        return null;
    L18:
        if (filterMode(r20) != 1) goto L20;
    L22:
        r5 = true;
        goto L23
    L20:
        if (getFilterDialogIds(r20).isEmpty() == false) goto L22;
    L89:
        th = move-exception;
        throw th;
    }

    private static void clearPhantomUnreadForKeptDeletions(final int r3, final LongSparseArray<ArrayList<Integer>> r4) {
        final MessagesStorage r0 = MessagesStorage.getInstance(r3);
        r0.getStorageQueue().postRunnable(new IosgramDeleted$$ExternalSyntheticLambda1(r0, r4, r3));
    }

    static /* synthetic */ void lambda$clearPhantomUnreadForKeptDeletions$1(MessagesStorage r13, LongSparseArray r14, final int r15) {
        SQLiteDatabase r16 = r13.getDatabase();     // Catch: Throwable -> L47
        if (r16 == null) goto L58;
        final HashMap r0 = new HashMap();     // Catch: Throwable -> L47
        int r2 = 0;
    L6:
        if (r2 >= r14.size()) goto L40;
        long r3 = Math.abs(r14.keyAt(r2));     // Catch: Throwable -> L47
        ArrayList r5 = (ArrayList) r14.valueAt(r2);     // Catch: Throwable -> L47
        if (r5 == null) goto L38;
        if (r5.isEmpty() == true) goto L38;
        int r6 = 0;
    L13:
        if (r6 >= r5.size()) goto L38;
        int r7 = ((Integer) r5.get(r6)).intValue();     // Catch: Throwable -> L47
        if (r3 == 0) goto L18;
        long r8 = ((long) r7) | (r3 << 32);
    L19:
        SQLiteCursor r9 = null;
        r9 = r16.queryFinalized("SELECT uid, read_state, out FROM messages_v2 WHERE mid = " + r8 + " LIMIT 1", new Object[0]);     // Catch: Throwable -> L34
        if (r9.next() == false) goto L31;
        long r10 = r9.longValue(0);     // Catch: Throwable -> L34
        int r11 = r9.intValue(1);     // Catch: Throwable -> L34
        if (r9.intValue(2) != 0) goto L31;
        if ((r11 & 1) != 0) goto L31;
        Long r12 = Long.valueOf(r10);     // Catch: Throwable -> L34
        if (r0.containsKey(Long.valueOf(r10)) == false) goto L29;
        int r17 = ((Integer) r0.get(Long.valueOf(r10))).intValue();     // Catch: Throwable -> L34
    L30:
        r0.put(r12, Integer.valueOf(r17 + 1));     // Catch: Throwable -> L34
        goto L31
    L29:
        r17 = 0;
    L31:
        if (r9 == null) goto L33;
        r9.dispose();     // Catch: Throwable -> L47
    L33:
        r6 = r6 + 1;     // Catch: Throwable -> L47
        goto L13
    L34:
        th = move-exception;
        if (r9 == null) goto L37;
        r9.dispose();     // Catch: Throwable -> L47
    L37:
        throw th;     // Catch: Throwable -> L47
    L18:
        r8 = r7;
    L38:
        r2 = r2 + 1;     // Catch: Throwable -> L47
        goto L6
    L40:
        if (r0.isEmpty() == true) goto L59;
        Iterator r18 = r0.entrySet().iterator();     // Catch: Throwable -> L47
    L43:
        if (r18.hasNext() == false) goto L45;
        Map.Entry r1 = (Map.Entry) r18.next();     // Catch: Throwable -> L47
        long r4 = ((Long) r1.getKey()).longValue();     // Catch: Throwable -> L47
        r16.executeFast("UPDATE dialogs SET unread_count = MAX(0, unread_count - " + ((Integer) r1.getValue()).intValue() + ") WHERE did = " + r4).stepThis().dispose();     // Catch: Throwable -> L47
        goto L43
    L45:
        AndroidUtilities.runOnUIThread(new IosgramDeleted$$ExternalSyntheticLambda0(r15, r0));     // Catch: Throwable -> L47
        return;
    L59:
        return;
    L58:
        return;
    }

    static /* synthetic */ void lambda$clearPhantomUnreadForKeptDeletions$0(int r6, HashMap r7) {
        MessagesController r0 = MessagesController.getInstance(r6);
        Iterator r8 = r7.entrySet().iterator();
    L4:
        if (r8.hasNext() == false) goto L10;
        Map.Entry r1 = (Map.Entry) r8.next();
        TLRPC.Dialog r3 = (TLRPC.Dialog) r0.dialogs_dict.get(((Long) r1.getKey()).longValue());
        if (r3 == null) goto L4;
        if (r3.unread_count <= 0) goto L4;
        r3.unread_count = Math.max(0, r3.unread_count - ((Integer) r1.getValue()).intValue());
        goto L4
    L10:
        NotificationCenter.getInstance(r6).postNotificationName(NotificationCenter.dialogsNeedReload, new Object[0]);
    }

    public static void mark(final int r13, LongSparseArray<ArrayList<Integer>> r14) {
        if (r13 >= 0) goto L4;
        return;
    L4:
        if (r13 >= sets.length) goto L46;
        if (r14 == null) goto L47;
        final ArrayList r0 = new ArrayList();
        Object r1 = lock;
        monitor-enter(r1);
        HashMap<Long, HashSet<Integer>> r2 = load(r13);     // Catch: Throwable -> L32
        int r4 = 0;
    L10:
        if (r4 >= r14.size()) goto L25;
        long r5 = Math.abs(r14.keyAt(r4));     // Catch: Throwable -> L32
        ArrayList r7 = (ArrayList) r14.valueAt(r4);     // Catch: Throwable -> L32
        if (r7 == null) goto L24;
        HashSet<Integer> r8 = r2.get(Long.valueOf(r5));     // Catch: Throwable -> L32
        if (r8 != null) goto L16;
        Long r9 = Long.valueOf(r5);     // Catch: Throwable -> L32
        HashSet<Integer> r10 = new HashSet();     // Catch: Throwable -> L32
        r2.put(r9, r10);     // Catch: Throwable -> L32
        r8 = r10;
    L16:
        Iterator r11 = r7.iterator();     // Catch: Throwable -> L32
    L18:
        if (r11.hasNext() == false) goto L24;
        Integer r12 = (Integer) r11.next();     // Catch: Throwable -> L32
        if (r12 == null) goto L18;
        if (r8.add(r12) == false) goto L18;
        r0.add(new long[]{r5, r12.intValue()});     // Catch: Throwable -> L32
    L24:
        r4 = r4 + 1;     // Catch: Throwable -> L32
        goto L10
    L25:
        monitor-exit(r1);     // Catch: Throwable -> L32
        if (r0.isEmpty() == true) goto L48;
        Utilities.globalQueue.postRunnable(new IosgramDeleted$$ExternalSyntheticLambda2(r13, r0));
        AndroidUtilities.runOnUIThread(new IosgramDeleted$$ExternalSyntheticLambda3(r13));
        return;
    L48:
        return;
    L32:
        th = move-exception;
        throw th;
    L47:
        return;
    }

    static /* synthetic */ void lambda$mark$2(int r5, ArrayList r6) {
        Object r0 = lock;
        monitor-enter(r0);
        DataOutputStream r1 = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file(r5), true)));     // Catch: Throwable -> L18
        Iterator r7 = r6.iterator();     // Catch: Throwable -> L12
    L7:
        if (r7.hasNext() == false) goto L10;
        long[] r8 = (long[]) r7.next();     // Catch: Throwable -> L12
        r1.writeLong(r8[0]);     // Catch: Throwable -> L12
        r1.writeInt((int) r8[1]);     // Catch: Throwable -> L12
    L10:
        r1.close();     // Catch: Throwable -> L18
    L20:
        monitor-exit(r0);     // Catch: Throwable -> L24
        return;
    L12:
        th = move-exception;
        r1.close();     // Catch: Throwable -> L15
    L17:
        throw th;     // Catch: Throwable -> L18
    L15:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L18
    L18:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L24
    L24:
        th = move-exception;
        throw th;
    }

    static /* synthetic */ void lambda$mark$3(int r2) {
        NotificationCenter.getInstance(r2).postNotificationName(NotificationCenter.iosgramDeletedMarked, new Object[0]);
    }

    public static void revokeForPeerOnly(final int r11, long r12, ArrayList<Integer> r14) {
        if (r11 >= 0) goto L4;
        return;
    L4:
        if (r11 >= sets.length) goto L64;
        if (r14 != null) goto L7;
        return;
    L7:
        if (r14.isEmpty() == true) goto L66;
        ArrayList r0 = new ArrayList();
        Iterator<Integer> r15 = r14.iterator();
    L10:
        if (r15.hasNext() == false) goto L17;
        Integer r1 = r15.next();
        if (r1 == null) goto L10;
        if (r1.intValue() <= 0) goto L10;
        r0.add(r1);
        goto L10
    L17:
        if (r0.isEmpty() == true) goto L67;
        long r2 = 0;
        if (r12 >= 0) goto L21;
        TLRPC.Chat r13 = MessagesController.getInstance(r11).getChat(Long.valueOf(-r12));
    L22:
        boolean r16 = ChatObject.isChannel(r13);
        if (r16 == false) goto L25;
        r2 = r13.id;
    L25:
        final ArrayList r17 = new ArrayList();
        Object r3 = lock;
        monitor-enter(r3);
        HashMap<Long, HashSet<Integer>> r4 = loadPeer(r11);     // Catch: Throwable -> L47
        HashSet<Integer> r5 = r4.get(Long.valueOf(r2));     // Catch: Throwable -> L47
        if (r5 != null) goto L30;
        Long r6 = Long.valueOf(r2);     // Catch: Throwable -> L47
        HashSet<Integer> r7 = new HashSet();     // Catch: Throwable -> L47
        r4.put(r6, r7);     // Catch: Throwable -> L47
        r5 = r7;
    L30:
        Iterator r8 = r0.iterator();     // Catch: Throwable -> L47
    L32:
        if (r8.hasNext() == false) goto L36;
        Integer r9 = (Integer) r8.next();     // Catch: Throwable -> L47
        if (r5.add(r9) == false) goto L32;
        r17.add(new long[]{r2, r9.intValue()});     // Catch: Throwable -> L47
        goto L32
    L36:
        monitor-exit(r3);     // Catch: Throwable -> L47
        if (r17.isEmpty() == true) goto L40;
        Utilities.globalQueue.postRunnable(new IosgramDeleted$$ExternalSyntheticLambda5(r11, r17));
    L40:
        if (r16 == false) goto L42;
        TLRPC.TL_channels_deleteMessages r18 = new TLRPC.TL_channels_deleteMessages();
        r18.channel = MessagesController.getInstance(r11).getInputChannel(r13.id);
        r18.id.addAll(r0);
        ConnectionsManager.getInstance(r11).sendRequest(r18, new IosgramDeleted$$ExternalSyntheticLambda6());
    L43:
        AndroidUtilities.runOnUIThread(new IosgramDeleted$$ExternalSyntheticLambda8(r11));
        return;
    L42:
        TLRPC.TL_messages_deleteMessages r19 = new TLRPC.TL_messages_deleteMessages();
        r19.revoke = true;
        r19.id.addAll(r0);
        ConnectionsManager.getInstance(r11).sendRequest(r19, new IosgramDeleted$$ExternalSyntheticLambda7(r11));
    L47:
        th = move-exception;
        throw th;
    L21:
        r13 = null;
        goto L22
    L67:
        return;
    L66:
        return;
    }

    static /* synthetic */ void lambda$revokeForPeerOnly$4(int r5, ArrayList r6) {
        Object r0 = lock;
        monitor-enter(r0);
        DataOutputStream r1 = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(peerFile(r5), true)));     // Catch: Throwable -> L18
        Iterator r7 = r6.iterator();     // Catch: Throwable -> L12
    L7:
        if (r7.hasNext() == false) goto L10;
        long[] r8 = (long[]) r7.next();     // Catch: Throwable -> L12
        r1.writeLong(r8[0]);     // Catch: Throwable -> L12
        r1.writeInt((int) r8[1]);     // Catch: Throwable -> L12
    L10:
        r1.close();     // Catch: Throwable -> L18
    L20:
        monitor-exit(r0);     // Catch: Throwable -> L24
        return;
    L12:
        th = move-exception;
        r1.close();     // Catch: Throwable -> L15
    L17:
        throw th;     // Catch: Throwable -> L18
    L15:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L18
    L18:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L24
    L24:
        th = move-exception;
        throw th;
    }

    static /* synthetic */ void lambda$revokeForPeerOnly$6(int r1, TLObject r2, TLRPC$TL_error r3) {
        if ((r2 instanceof TLRPC.TL_messages_affectedMessages) == false) goto L6;
        TLRPC.TL_messages_affectedMessages r4 = (TLRPC.TL_messages_affectedMessages) r2;
        MessagesController.getInstance(r1).processNewDifferenceParams(-1, r4.pts, -1, r4.pts_count);
        return;
    }

    static /* synthetic */ void lambda$revokeForPeerOnly$7(int r4) {
        NotificationCenter.getInstance(r4).postNotificationName(NotificationCenter.iosgramDeletedMarked, new Object[0]);
        NotificationCenter.getInstance(r4).postNotificationName(NotificationCenter.updateInterfaces, new Object[]{Integer.valueOf(MessagesController.UPDATE_MASK_MESSAGE_TEXT)});
    }

    public static void unmarkLocalDelete(final int r7, long r8, ArrayList<Integer> r10) {
        if (r7 >= 0) goto L4;
        return;
    L4:
        if (r7 >= sets.length) goto L64;
        if (r10 != null) goto L7;
        return;
    L7:
        if (r10.isEmpty() == true) goto L66;
        long r0 = 0;
        if (r8 >= 0) goto L11;
        TLRPC.Chat r9 = MessagesController.getInstance(r7).getChat(Long.valueOf(-r8));
    L13:
        if (ChatObject.isChannel(r9) == false) goto L15;
        r0 = r9.id;
    L15:
        Object r11 = lock;
        monitor-enter(r11);
        HashSet<Integer> r12 = load(r7).get(Long.valueOf(r0));     // Catch: Throwable -> L45
        final boolean r3 = false;
        if (r12 == null) goto L27;
        Iterator<Integer> r4 = r10.iterator();     // Catch: Throwable -> L45
        final boolean r5 = false;
    L21:
        if (r4.hasNext() == false) goto L28;
        Integer r6 = r4.next();     // Catch: Throwable -> L45
        if (r6 == null) goto L21;
        if (r12.remove(r6) == false) goto L21;
        r5 = true;
    L28:
        HashSet<Integer> r13 = loadPeer(r7).get(Long.valueOf(r0));     // Catch: Throwable -> L45
        if (r13 == null) goto L38;
        Iterator<Integer> r14 = r10.iterator();     // Catch: Throwable -> L45
    L32:
        if (r14.hasNext() == false) goto L38;
        Integer r1 = r14.next();     // Catch: Throwable -> L45
        if (r1 == null) goto L32;
        if (r13.remove(r1) == false) goto L32;
        r3 = true;
    L38:
        monitor-exit(r11);     // Catch: Throwable -> L45
        if (r5 == true) goto L41;
        if (r3 == true) goto L41;
        return;
    L41:
        Utilities.globalQueue.postRunnable(new IosgramDeleted$$ExternalSyntheticLambda4(r5, r7, r3));
        return;
    L27:
        r5 = false;
    L45:
        th = move-exception;
        throw th;
    L11:
        r9 = null;
        goto L13
    L66:
        return;
    }

    static /* synthetic */ void lambda$unmarkLocalDelete$8(boolean r2, int r3, boolean r4) {
        Object r0 = lock;
        monitor-enter(r0);
        if (r2 == true) goto L14;
    L6:
        if (r4 == false) goto L8;
        rewriteBinFile(peerFile(r3), loadPeer(r3));     // Catch: Throwable -> L12
    L8:
        monitor-exit(r0);     // Catch: Throwable -> L12
        return;
    L12:
        th = move-exception;
        throw th;
    L14:
        rewriteBinFile(file(r3), load(r3));     // Catch: Throwable -> L12
        goto L6
    }

    public static boolean isDeleted(MessageObject r7) {
        boolean r0 = false;
        if (r7 != null) goto L5;
    L36:
        return false;
    L5:
        if (r7.messageOwner == null) goto L36;
        if (r7.getId() <= 0) goto L36;
        if (r7.scheduled == true) goto L36;
        int r1 = r7.currentAccount;
        if (r1 < 0) goto L36;
        if (r1 >= sets.length) goto L36;
        long r3 = 0;
        if (r7.messageOwner.peer_id != null) goto L17;
    L19:
        Object r2 = lock;
        monitor-enter(r2);
        HashMap<Long, HashSet<Integer>> r4 = load(r1);     // Catch: Throwable -> L34
        if (r4.isEmpty() == false) goto L25;
        monitor-exit(r2);     // Catch: Throwable -> L34
        return false;
    L25:
        HashSet<Integer> r5 = r4.get(Long.valueOf(r3));     // Catch: Throwable -> L34
        if (r5 != null) goto L28;
    L30:
        monitor-exit(r2);     // Catch: Throwable -> L34
        return r0;
    L28:
        if (r5.contains(Integer.valueOf(r7.getId())) == false) goto L30;
        r0 = true;
    L34:
        th = move-exception;
        throw th;
    L17:
        if (r7.messageOwner.peer_id.channel_id == 0) goto L19;
        r3 = r7.messageOwner.peer_id.channel_id;
        goto L19
    }

    public static boolean isPeerRevoked(MessageObject r7) {
        boolean r0 = false;
        if (r7 != null) goto L5;
    L36:
        return false;
    L5:
        if (r7.messageOwner == null) goto L36;
        if (r7.getId() <= 0) goto L36;
        if (r7.scheduled == true) goto L36;
        int r1 = r7.currentAccount;
        if (r1 < 0) goto L36;
        if (r1 >= peerSets.length) goto L36;
        long r3 = 0;
        if (r7.messageOwner.peer_id != null) goto L17;
    L19:
        Object r2 = lock;
        monitor-enter(r2);
        HashMap<Long, HashSet<Integer>> r4 = loadPeer(r1);     // Catch: Throwable -> L34
        if (r4.isEmpty() == false) goto L25;
        monitor-exit(r2);     // Catch: Throwable -> L34
        return false;
    L25:
        HashSet<Integer> r5 = r4.get(Long.valueOf(r3));     // Catch: Throwable -> L34
        if (r5 != null) goto L28;
    L30:
        monitor-exit(r2);     // Catch: Throwable -> L34
        return r0;
    L28:
        if (r5.contains(Integer.valueOf(r7.getId())) == false) goto L30;
        r0 = true;
    L34:
        th = move-exception;
        throw th;
    L17:
        if (r7.messageOwner.peer_id.channel_id == 0) goto L19;
        r3 = r7.messageOwner.peer_id.channel_id;
        goto L19
    }

    public static boolean hasDataForAccount(int r2) {
        if (r2 >= 0) goto L5;
    L13:
        return false;
    L5:
        if (r2 >= sets.length) goto L13;
        if (file(r2).exists() == false) goto L9;
        return true;
    L9:
        if (peerFile(r2).exists() == true) goto L14;
        return false;
    L14:
        return true;
    }

    public static void clearForAccount(int r3) {
        if (r3 < 0) goto L16;
        HashMap<Long, HashSet<Integer>>[] r0 = sets;
        if (r3 >= r0.length) goto L19;
        Object r1 = lock;
        monitor-enter(r1);
        r0[r3] = null;     // Catch: Throwable -> L14
        peerSets[r3] = null;     // Catch: Throwable -> L14
        file(r3).delete();     // Catch: Throwable -> L14
        peerFile(r3).delete();     // Catch: Throwable -> L14
        monitor-exit(r1);     // Catch: Throwable -> L14
        filterPrefs(r3).edit().clear().apply();
        return;
    L14:
        th = move-exception;
        throw th;
    L19:
        return;
    }

    public static void clearMarks() {
        Object r0 = lock;
        monitor-enter(r0);
        int r1 = 0;
    L14:
        HashMap<Long, HashSet<Integer>>[] r2 = sets;     // Catch: Throwable -> L12
        if (r1 >= r2.length) goto L8;
        r2[r1] = null;     // Catch: Throwable -> L12
        peerSets[r1] = null;     // Catch: Throwable -> L12
        file(r1).delete();     // Catch: Throwable -> L12
        peerFile(r1).delete();     // Catch: Throwable -> L12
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
