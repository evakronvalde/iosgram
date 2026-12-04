package org.telegram.ui.iosgram;

import java.io.File;
import java.lang.reflect.Array;
import java.util.concurrent.atomic.AtomicInteger;
import org.telegram.SQLite.SQLiteDatabase;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLog;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramWalReadPool {
    private static final SQLiteDatabase[][] HANDLES = null;
    private static final AtomicInteger NEXT = null;
    private static final DispatchQueue[] QUEUES = null;
    private static final int READERS = 2;

    public interface ReadTask {
        void run(SQLiteDatabase r1) throws Exception;
    }

    static {
        QUEUES = new DispatchQueue[2];
        HANDLES = (SQLiteDatabase[][]) Array.newInstance(SQLiteDatabase.class, new int[]{5, 2});
        NEXT = new AtomicInteger(0);
    }

    private IosgramWalReadPool() {
    }

    private static synchronized DispatchQueue queue(int r5) {
        monitor-enter(IosgramWalReadPool.class);
        DispatchQueue[] r2 = QUEUES;     // Catch: Throwable -> L12
        if (r2[r5] != null) goto L7;
        r2[r5] = new DispatchQueue("iosgramWalRead-" + r5);     // Catch: Throwable -> L12
    L7:
        DispatchQueue r6 = r2[r5];     // Catch: Throwable -> L12
        monitor-exit(IosgramWalReadPool.class);
        return r6;
    L12:
        th = move-exception;
        throw th;
    }

    private static File dbFileForAccount(int r4) {
        File r0 = ApplicationLoader.getFilesDirFixed();
        if (r4 != 0) goto L7;
        return new File(r0, "cache4.db");
    L7:
        return new File(r0, "account" + r4 + "/cache4.db");
    }

    private static SQLiteDatabase openOrGetHandle(int r4, int r5) throws Exception {
        if (r4 >= 0) goto L5;
        return null;
    L5:
        if (r4 >= 5) goto L15;
        SQLiteDatabase[][] r1 = HANDLES;
        SQLiteDatabase r2 = r1[r4][r5];
        if (r2 == null) goto L9;
        return r2;
    L9:
        File r3 = dbFileForAccount(r4);
        if (r3.exists() == true) goto L12;
        return null;
    L12:
        SQLiteDatabase r0 = new SQLiteDatabase(r3.getPath());
        r0.executeFast("PRAGMA busy_timeout = 3000").stepThis().dispose();
        r0.executeFast("PRAGMA query_only = 1").stepThis().dispose();
        r0.executeFast("PRAGMA temp_store = MEMORY").stepThis().dispose();
        r0.executeFast("PRAGMA cache_size = -2000").stepThis().dispose();
        r1[r4][r5] = r0;
        return r0;
    L15:
        return null;
    }

    public static void postRead(final int r3, final ReadTask r4, final Runnable r5) {
        final int r0 = (NEXT.getAndIncrement() & Integer.MAX_VALUE) % 2;
        queue(r0).postRunnable(new IosgramWalReadPool$$ExternalSyntheticLambda1(r3, r0, r5, r4));
    }

    static /* synthetic */ void lambda$postRead$0(int r0, int r1, Runnable r2, ReadTask r3) {
        SQLiteDatabase r4 = openOrGetHandle(r0, r1);     // Catch: Throwable -> L9
        if (r4 != null) goto L7;
        if (r2 == null) goto L15;
        r2.run();     // Catch: Throwable -> L9
        return;
    L15:
        return;
    L7:
        r3.run(r4);     // Catch: Throwable -> L9
        return;
    L9:
        th = move-exception;
        FileLog.e(th);
        if (r2 == null) goto L16;
        r2.run();
        return;
    }

    public static void closeAccount(final int r3) {
        if (r3 >= 0) goto L4;
        return;
    L4:
        if (r3 >= 5) goto L16;
        final int r0 = 0;
    L7:
        if (r0 >= 2) goto L17;
        DispatchQueue r1 = QUEUES[r0];
        if (r1 == null) goto L11;
        r1.postRunnable(new IosgramWalReadPool$$ExternalSyntheticLambda0(r3, r0));
    L11:
        r0 = r0 + 1;
        goto L7
    L17:
        return;
    }

    static /* synthetic */ void lambda$closeAccount$1(int r2, int r3) {
        SQLiteDatabase[] r4 = HANDLES[r2];
        SQLiteDatabase r0 = r4[r3];
        r4[r3] = null;
        if (r0 == null) goto L9;
        r0.close();     // Catch: Throwable -> L6
        return;
    L10:
        return;
    }
}
