package org.telegram.ui.iosgram;

import java.io.File;
import java.lang.reflect.Array;
import java.util.concurrent.atomic.AtomicInteger;
import org.telegram.SQLite.SQLiteDatabase;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLog;

public final class IosgramWalReadPool {
    private static final int READERS = 2;
    private static final DispatchQueue[] QUEUES = new DispatchQueue[2];
    private static final SQLiteDatabase[][] HANDLES = (SQLiteDatabase[][]) Array.newInstance((Class<?>) SQLiteDatabase.class, 5, 2);
    private static final AtomicInteger NEXT = new AtomicInteger(0);

    public interface ReadTask {
        void run(SQLiteDatabase sQLiteDatabase) throws Exception;
    }

    private IosgramWalReadPool() {
    }

    private static synchronized DispatchQueue queue(int i) {
        DispatchQueue[] dispatchQueueArr;
        dispatchQueueArr = QUEUES;
        if (dispatchQueueArr[i] == null) {
            dispatchQueueArr[i] = new DispatchQueue("iosgramWalRead-" + i);
        }
        return dispatchQueueArr[i];
    }

    private static File dbFileForAccount(int i) {
        File filesDirFixed = ApplicationLoader.getFilesDirFixed();
        if (i == 0) {
            return new File(filesDirFixed, "cache4.db");
        }
        return new File(filesDirFixed, "account" + i + "/cache4.db");
    }

    private static SQLiteDatabase openOrGetHandle(int i, int i2) throws Exception {
        if (i < 0 || i >= 5) {
            return null;
        }
        SQLiteDatabase[][] sQLiteDatabaseArr = HANDLES;
        SQLiteDatabase sQLiteDatabase = sQLiteDatabaseArr[i][i2];
        if (sQLiteDatabase != null) {
            return sQLiteDatabase;
        }
        File fileDbFileForAccount = dbFileForAccount(i);
        if (!fileDbFileForAccount.exists()) {
            return null;
        }
        SQLiteDatabase sQLiteDatabase2 = new SQLiteDatabase(fileDbFileForAccount.getPath());
        sQLiteDatabase2.executeFast("PRAGMA busy_timeout = 3000").stepThis().dispose();
        sQLiteDatabase2.executeFast("PRAGMA query_only = 1").stepThis().dispose();
        sQLiteDatabase2.executeFast("PRAGMA temp_store = MEMORY").stepThis().dispose();
        sQLiteDatabase2.executeFast("PRAGMA cache_size = -2000").stepThis().dispose();
        sQLiteDatabaseArr[i][i2] = sQLiteDatabase2;
        return sQLiteDatabase2;
    }

    public static void postRead(final int i, final ReadTask readTask, final Runnable runnable) {
        final int andIncrement = (NEXT.getAndIncrement() & Integer.MAX_VALUE) % 2;
        queue(andIncrement).postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWalReadPool$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                IosgramWalReadPool.lambda_postRead_0(i, andIncrement, runnable, readTask);
            }
        });
    }

    static void lambda_postRead_0(int i, int i2, Runnable runnable, ReadTask readTask) {
        try {
            SQLiteDatabase sQLiteDatabaseOpenOrGetHandle = openOrGetHandle(i, i2);
            if (sQLiteDatabaseOpenOrGetHandle != null) {
                readTask.run(sQLiteDatabaseOpenOrGetHandle);
            } else if (runnable != null) {
                runnable.run();
            }
        } catch (Throwable th) {
            FileLog.e(th);
            if (runnable != null) {
                runnable.run();
            }
        }
    }

    public static void closeAccount(final int i) {
        if (i < 0 || i >= 5) {
            return;
        }
        for (int i2 = 0; i2 < 2; i2++) {
            DispatchQueue dispatchQueue = QUEUES[i2];
            if (dispatchQueue != null) {
                final int i2Final = i2;
                dispatchQueue.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWalReadPool$$ExternalSyntheticLambda0
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramWalReadPool.lambda_closeAccount_1(i, i2Final);
                    }
                });
            }
        }
    }

    public static void trimMemory() {
        for (int a = 0; a < 5; a++) {
            closeAccount(a);
        }
    }

    static void lambda_closeAccount_1(int i, int i2) {
        SQLiteDatabase[] sQLiteDatabaseArr = HANDLES[i];
        SQLiteDatabase sQLiteDatabase = sQLiteDatabaseArr[i2];
        sQLiteDatabaseArr[i2] = null;
        if (sQLiteDatabase != null) {
            try {
                sQLiteDatabase.close();
            } catch (Throwable unused) {
            }
        }
    }
}
