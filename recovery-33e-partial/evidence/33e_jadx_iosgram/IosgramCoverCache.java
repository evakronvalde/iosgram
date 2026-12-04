package org.telegram.ui.iosgram;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.text.TextUtils;
import j$.util.concurrent.ConcurrentHashMap;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramCoverCache {
    private static File dir;
    private static final HashSet<Long> failed = null;
    private static volatile boolean indexLoaded;
    private static final HashMap<Long, ArrayList<Runnable>> pending = null;
    private static final DispatchQueue queue = null;
    private static final ConcurrentHashMap<Long, String> ramHits = null;

    static {
        queue = new DispatchQueue("iosgramCovers");
        failed = new HashSet();
        pending = new HashMap();
        ramHits = new ConcurrentHashMap();
    }

    private static void ensureIndex() {
        if (indexLoaded == false) goto L5;
        return;
    L5:
        indexLoaded = true;
        queue.postRunnable(new IosgramCoverCache$$ExternalSyntheticLambda0());
    }

    static /* synthetic */ void lambda$ensureIndex$0() {
        File[] r0 = dir().listFiles();     // Catch: Throwable -> L15
        if (r0 == null) goto L13;
        int r1 = r0.length;     // Catch: Throwable -> L15
        int r3 = 0;
    L5:
        if (r3 >= r1) goto L24;
        File r4 = r0[r3];     // Catch: Throwable -> L15
        String r5 = r4.getName();     // Catch: Throwable -> L15
        if (r5.endsWith(".jpg") == false) goto L12;
        if (r4.length() <= 0) goto L12;
        ramHits.put(Long.valueOf(Long.parseLong(r5.substring(0, r5.length() - 4))), r4.getAbsolutePath());     // Catch: NumberFormatException -> L14 Throwable -> L15
    L12:
        r3 = r3 + 1;
        goto L5
    L24:
        return;
    L13:
        return;
    }

    private IosgramCoverCache() {
    }

    private static File dir() {
        if (dir != null) goto L8;
        File r0 = new File(ApplicationLoader.applicationContext.getFilesDir(), "iosgram_covers_hq");
        dir = r0;
        if (r0.exists() == true) goto L8;
        dir.mkdirs();
    L8:
        return dir;
    }

    private static File fileFor(long r3) {
        return new File(dir(), r3 + ".jpg");
    }

    public static String get(MessageObject r11, Runnable r12) {
        if (r11 != null) goto L5;
        TLRPC.Document r1 = null;
    L6:
        if (r1 != null) goto L8;
    L72:
        return null;
    L8:
        if (r1.id == 0) goto L72;
        ensureIndex();
        ConcurrentHashMap<Long, String> r2 = ramHits;
        String r3 = (String) r2.get(Long.valueOf(r1.id));
        if (r3 == null) goto L13;
        return r3;
    L13:
        if (indexLoaded == true) goto L20;
        File r4 = fileFor(r1.id);
        if (r4.exists() == false) goto L20;
        if (r4.length() <= 0) goto L20;
        r2.put(Long.valueOf(r1.id), r4.getAbsolutePath());
        return r4.getAbsolutePath();
    L20:
        HashSet<Long> r5 = failed;
        monitor-enter(r5);
    L70:
        th = move-exception;
        throw th;
    L23:
        if (r5.contains(Long.valueOf(r1.id)) == false) goto L26;
        monitor-exit(r5);     // Catch: Throwable -> L70
        return null;
    L26:
        monitor-exit(r5);     // Catch: Throwable -> L70
        final File r6 = fileFor(r1.id);
    L45:
        File r7 = null;
    L46:
        final File r10 = r7;
        if (r10 != null) goto L49;
        return null;
    L49:
        final long r8 = r1.id;
        HashMap<Long, ArrayList<Runnable>> r13 = pending;
        monitor-enter(r13);
        ArrayList<Runnable> r9 = r13.get(Long.valueOf(r8));     // Catch: Throwable -> L66
        if (r9 == null) goto L57;
        if (r12 == null) goto L55;
        r9.add(r12);     // Catch: Throwable -> L66
    L55:
        monitor-exit(r13);     // Catch: Throwable -> L66
        return null;
    L57:
        ArrayList<Runnable> r14 = new ArrayList();     // Catch: Throwable -> L66
        if (r12 == null) goto L60;
        r14.add(r12);     // Catch: Throwable -> L66
    L60:
        r13.put(Long.valueOf(r8), r14);     // Catch: Throwable -> L66
        monitor-exit(r13);     // Catch: Throwable -> L66
        final long r15 = r1.size;
        queue.postRunnable(new IosgramCoverCache$$ExternalSyntheticLambda1(r6, r8, r15, r10));
        return null;
    L66:
        th = move-exception;
        throw th;
    L29:
        if (TextUtils.isEmpty(r11.messageOwner.attachPath) == true) goto L32;
        r7 = new File(r11.messageOwner.attachPath);     // Catch: Throwable -> L45
        if (r7.exists() == false) goto L32;
    L33:
        if (r7 == null) goto L76;
    L39:
        if (r7 != null) goto L46;
        File r16 = FileLoader.getInstance(r11.currentAccount).getPathToAttach(r1, true);     // Catch: Throwable -> L73
        if (r16 == null) goto L46;
        if (r16.exists() == false) goto L46;
        r7 = r16;
        goto L46
    L76:
        File r17 = FileLoader.getInstance(r11.currentAccount).getPathToMessage(r11.messageOwner);     // Catch: Throwable -> L73
        if (r17 == null) goto L39;
        if (r17.exists() == false) goto L39;
        r7 = r17;
    L32:
        r7 = null;
        goto L33
    L5:
        r1 = r11.getDocument();
        goto L6
    }

    static /* synthetic */ void lambda$get$3(File r5, long r6, long r8, File r10) {
        if (r5.exists() == false) goto L20;
        if (r5.length() <= 0) goto L20;
        ramHits.put(Long.valueOf(r6), r5.getAbsolutePath());
        HashMap<Long, ArrayList<Runnable>> r0 = pending;
        monitor-enter(r0);
        final ArrayList<Runnable> r7 = r0.remove(Long.valueOf(r6));     // Catch: Throwable -> L17
        monitor-exit(r0);     // Catch: Throwable -> L17
        if (r7 != null) goto L12;
        return;
    L12:
        if (r7.isEmpty() == true) goto L57;
        AndroidUtilities.runOnUIThread(new IosgramCoverCache$$ExternalSyntheticLambda2(r7));
        return;
    L57:
        return;
    L17:
        th = move-exception;
        throw th;
    L20:
        if (r8 > 0) goto L22;
    L24:
        boolean r9 = true;
    L25:
        boolean r11 = extract(r10, r5);
        HashMap<Long, ArrayList<Runnable>> r12 = pending;
        monitor-enter(r12);
        final ArrayList<Runnable> r1 = r12.remove(Long.valueOf(r6));     // Catch: Throwable -> L48
        monitor-exit(r12);     // Catch: Throwable -> L48
        if (r11 == true) goto L40;
        if (r9 == false) goto L58;
        HashSet<Long> r13 = failed;
        monitor-enter(r13);
        r13.add(Long.valueOf(r6));     // Catch: Throwable -> L38
        monitor-exit(r13);     // Catch: Throwable -> L38
        return;
    L38:
        th = move-exception;
        throw th;
    L58:
        return;
    L40:
        ramHits.put(Long.valueOf(r6), r5.getAbsolutePath());
        if (r1 != null) goto L43;
        return;
    L43:
        if (r1.isEmpty() == true) goto L60;
        AndroidUtilities.runOnUIThread(new IosgramCoverCache$$ExternalSyntheticLambda3(r1));
        return;
    L60:
        return;
    L48:
        th = move-exception;
        throw th;
    L22:
        if (r10.length() >= r8) goto L24;
        r9 = false;
        goto L25
    }

    static /* synthetic */ void lambda$get$1(ArrayList r1) {
        Iterator r2 = r1.iterator();
    L4:
        if (r2.hasNext() == false) goto L6;
        ((Runnable) r2.next()).run();
        goto L4
    }

    static /* synthetic */ void lambda$get$2(ArrayList r1) {
        Iterator r2 = r1.iterator();
    L4:
        if (r2.hasNext() == false) goto L6;
        ((Runnable) r2.next()).run();
        goto L4
    }

    private static boolean extract(File r8, File r9) {
        MediaMetadataRetriever r0 = new MediaMetadataRetriever();
        r0.setDataSource(r8.getAbsolutePath());     // Catch: Throwable -> L40
        byte[] r10 = r0.getEmbeddedPicture();     // Catch: Throwable -> L40
        if (r10 != null) goto L6;
    L67:
        r0.release();     // Catch: Throwable -> L50
    L39:
        return false;
    L6:
        if (r10.length < 1024) goto L67;
        BitmapFactory.Options r2 = new BitmapFactory.Options();     // Catch: Throwable -> L40
        r2.inJustDecodeBounds = true;     // Catch: Throwable -> L40
        BitmapFactory.decodeByteArray(r10, 0, r10.length, r2);     // Catch: Throwable -> L40
        if (r2.outWidth >= 200) goto L10;
    L59:
        r0.release();     // Catch: Throwable -> L49
    L37:
        return false;
    L10:
        if (r2.outHeight < 200) goto L59;
        int r4 = 1;
    L12:
        int r6 = r4 << 1;     // Catch: Throwable -> L40
        if ((Math.max(r2.outWidth, r2.outHeight) / r6) < 1000) goto L15;
        r4 = r6;
        goto L12
    L15:
        BitmapFactory.Options r3 = new BitmapFactory.Options();     // Catch: Throwable -> L40
        r3.inSampleSize = r4;     // Catch: Throwable -> L40
        Bitmap r11 = BitmapFactory.decodeByteArray(r10, 0, r10.length, r3);     // Catch: Throwable -> L40
        if (r11 == null) goto L53;
        int r5 = Math.max(r11.getWidth(), r11.getHeight());     // Catch: Throwable -> L40
        if (r5 <= 1000) goto L25;
        float r7 = 1000.0f / r5;     // Catch: Throwable -> L40
        Bitmap r12 = Bitmap.createScaledBitmap(r11, Math.round(r11.getWidth() * r7), Math.round(r11.getHeight() * r7), true);     // Catch: Throwable -> L40
        if (r12 == r11) goto L24;
        r11.recycle();     // Catch: Throwable -> L40
    L24:
        r11 = r12;
    L25:
        File r13 = new File(r9.getParentFile(), r9.getName() + ".tmp");     // Catch: Throwable -> L40
        FileOutputStream r14 = new FileOutputStream(r13);     // Catch: Throwable -> L40
        r11.compress(Bitmap.CompressFormat.JPEG, 92, r14);     // Catch: Throwable -> L30
        r14.close();     // Catch: Throwable -> L40
        r11.recycle();     // Catch: Throwable -> L40
        boolean r15 = r13.renameTo(r9);     // Catch: Throwable -> L40
        r0.release();     // Catch: Throwable -> L47
    L29:
        return r15;
    L30:
        th = move-exception;
        r14.close();     // Catch: Throwable -> L33
    L35:
        throw th;     // Catch: Throwable -> L40
    L33:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L40
        goto L35
    L53:
        r0.release();     // Catch: Throwable -> L48
    L18:
        return false;
    L40:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L44
        r0.release();     // Catch: Throwable -> L51
    L43:
        return false;
    L44:
        th = move-exception;
        r0.release();     // Catch: Throwable -> L52
    L46:
        throw th;
    }
}
