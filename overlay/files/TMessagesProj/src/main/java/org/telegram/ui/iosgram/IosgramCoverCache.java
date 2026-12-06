package org.telegram.ui.iosgram;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

/**
 * #80: sharp covers. A music document carries only Telegram's small thumb (90–320 px) made from the file's own
 * picture; once the file is on the device (downloaded or cached by playback) the full picture is read from its
 * tags (ID3 APIC / MP4 covr), scaled to ≤ 1000 px and kept in files/iosgram_covers_hq/&lt;doc id&gt;.jpg.
 * Callers use it instead of the small thumb — the strictly matched server cover still wins over it.
 */
public final class IosgramCoverCache {

    private static final DispatchQueue queue = new DispatchQueue("iosgramCovers");
    private static final HashSet<Long> failed = new HashSet<>();
    private static final HashMap<Long, ArrayList<Runnable>> pending = new HashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<Long, String> ramHits = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile boolean indexLoaded;
    private static File dir;

    private static void ensureIndex() {
        if (indexLoaded) return;
        indexLoaded = true;
        queue.postRunnable(() -> {
            try {
                final File[] files = dir().listFiles();
                if (files == null) return;
                for (File f : files) {
                    final String n = f.getName();
                    if (n.endsWith(".jpg") && f.length() > 0) {
                        try {
                            final long id = Long.parseLong(n.substring(0, n.length() - 4));
                            ramHits.put(id, f.getAbsolutePath());
                        } catch (NumberFormatException ignore) {}
                    }
                }
            } catch (Throwable ignore) {}
        });
    }

    private IosgramCoverCache() {
    }

    private static File dir() {
        if (dir == null) {
            dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "iosgram_covers_hq");
            if (!dir.exists()) dir.mkdirs();
        }
        return dir;
    }

    private static File fileFor(long docId) {
        return new File(dir(), docId + ".jpg");
    }

    /**
     * The path of the sharp cover of this song, or null. When the file is on the device but its picture has not been
     * read yet, it is read in the background and {@code ready} runs on the UI thread afterwards (only if it worked).
     */
    public static String get(MessageObject mo, Runnable ready) {
        final TLRPC.Document doc = mo == null ? null : mo.getDocument();
        if (doc == null || doc.id == 0) return null;
        ensureIndex();
        final String cachedPath = ramHits.get(doc.id);
        if (cachedPath != null) return cachedPath;
        if (!indexLoaded) {
            final File outCheck = fileFor(doc.id);
            if (outCheck.exists() && outCheck.length() > 0) {
                ramHits.put(doc.id, outCheck.getAbsolutePath());
                return outCheck.getAbsolutePath();
            }
        }
        synchronized (failed) {
            if (failed.contains(doc.id)) return null;
        }
        final File out = fileFor(doc.id);
        final String attach = mo.messageOwner != null ? mo.messageOwner.attachPath : null;
        if (org.telegram.ui.iosgram.music.IosgramMusicTrack.isMusicUri(attach)) {
            final org.telegram.ui.iosgram.music.IosgramMusicTrack mtr =
                org.telegram.ui.iosgram.music.IosgramMusicProviders.findTrackByUri(attach);
            final String coverUrl = mtr != null ? mtr.coverUrl : null;
            if (TextUtils.isEmpty(coverUrl)) return null;
            final long id = doc.id;
            synchronized (pending) {
                ArrayList<Runnable> list = pending.get(id);
                if (list != null) {
                    if (ready != null) list.add(ready);
                    return null;
                }
                list = new ArrayList<>();
                if (ready != null) list.add(ready);
                pending.put(id, list);
            }
            queue.postRunnable(() -> {
                if (out.exists() && out.length() > 0) {
                    ramHits.put(id, out.getAbsolutePath());
                    final ArrayList<Runnable> cbs;
                    synchronized (pending) { cbs = pending.remove(id); }
                    if (cbs != null && !cbs.isEmpty()) AndroidUtilities.runOnUIThread(() -> { for (Runnable r : cbs) r.run(); });
                    return;
                }
                boolean ok = downloadRemoteCover(coverUrl, out);
                if (!ok) {
                    ok = IosgramHttp.downloadImageViaMtproto(mo.currentAccount, coverUrl, out);
                }
                final ArrayList<Runnable> callbacks;
                synchronized (pending) { callbacks = pending.remove(id); }
                if (!ok) {
                    synchronized (failed) { failed.add(id); }
                    return;
                }
                ramHits.put(id, out.getAbsolutePath());
                if (callbacks != null && !callbacks.isEmpty()) {
                    AndroidUtilities.runOnUIThread(() -> { for (Runnable r : callbacks) r.run(); });
                }
            });
            return null;
        }
        File src = null;
        try {
            if (!TextUtils.isEmpty(mo.messageOwner.attachPath)) {
                final File f = new File(mo.messageOwner.attachPath);
                if (f.exists()) src = f;
            }
            if (src == null) {
                final File f = FileLoader.getInstance(mo.currentAccount).getPathToMessage(mo.messageOwner);
                if (f != null && f.exists()) src = f;
            }
            if (src == null) {
                final File f = FileLoader.getInstance(mo.currentAccount).getPathToAttach(doc, true);
                if (f != null && f.exists()) src = f;
            }
        } catch (Throwable ignore) {
        }
        if (src == null) return null;
        final long id = doc.id;
        final File source = src;
        synchronized (pending) {
            ArrayList<Runnable> list = pending.get(id);
            if (list != null) {
                if (ready != null) list.add(ready);
                return null;
            }
            list = new ArrayList<>();
            if (ready != null) list.add(ready);
            pending.put(id, list);
        }
        final long expectedSize = doc.size;
        queue.postRunnable(() -> {
            if (out.exists() && out.length() > 0) {
                ramHits.put(id, out.getAbsolutePath());
                final ArrayList<Runnable> cbs;
                synchronized (pending) { cbs = pending.remove(id); }
                if (cbs != null && !cbs.isEmpty()) AndroidUtilities.runOnUIThread(() -> { for (Runnable r : cbs) r.run(); });
                return;
            }
            final boolean complete = expectedSize <= 0 || source.length() >= expectedSize;
            final boolean ok = extract(source, out);
            final ArrayList<Runnable> callbacks;
            synchronized (pending) {
                callbacks = pending.remove(id);
            }
            if (!ok) {
                // 32b MUS-11: only blacklist if the source file is completely downloaded (never poison during streaming)
                if (complete) {
                    synchronized (failed) {
                        failed.add(id);
                    }
                }
                return;
            }
            ramHits.put(id, out.getAbsolutePath());
            if (callbacks != null && !callbacks.isEmpty()) {
                AndroidUtilities.runOnUIThread(() -> {
                    for (Runnable r : callbacks) r.run();
                });
            }
        });
        return null;
    }

    private static boolean extract(File source, File out) {
        final MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(source.getAbsolutePath());
            final byte[] pic = r.getEmbeddedPicture();
            if (pic == null || pic.length < 1024) return false;
            final BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(pic, 0, pic.length, o);
            if (o.outWidth < 200 || o.outHeight < 200) return false; // not better than Telegram's thumb
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= 1000) sample *= 2;
            final BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeByteArray(pic, 0, pic.length, o2);
            if (b == null) return false;
            final int max = Math.max(b.getWidth(), b.getHeight());
            if (max > 1000) {
                final float k = 1000f / max;
                final Bitmap s = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
                if (s != b) b.recycle();
                b = s;
            }
            final File tmp = new File(out.getParentFile(), out.getName() + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                b.compress(Bitmap.CompressFormat.JPEG, 92, fos);
            }
            b.recycle();
            return tmp.renameTo(out);
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        } finally {
            try {
                r.release();
            } catch (Throwable ignore) {
            }
        }
    }

    private static boolean downloadRemoteCover(String url, File out) {
        java.net.HttpURLConnection conn = null;
        try {
            conn = IosgramHttp.open(url, 8000, 10000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_2 like Mac OS X) AppleWebKit/605.1.15");
            if (conn.getResponseCode() != 200) return false;
            final java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream(32768);
            try (java.io.InputStream in = conn.getInputStream()) {
                final byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                    if (bos.size() > 6 * 1024 * 1024) return false;
                }
            }
            final byte[] data = bos.toByteArray();
            if (data.length < 512) return false;
            final Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length);
            if (b == null) return false;
            final File tmp = new File(out.getParentFile(), out.getName() + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                b.compress(Bitmap.CompressFormat.JPEG, 90, fos);
            }
            b.recycle();
            return tmp.renameTo(out);
        } catch (Throwable ignore) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
