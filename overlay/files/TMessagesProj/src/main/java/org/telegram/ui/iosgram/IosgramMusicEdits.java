package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Iterator;
import java.util.concurrent.ConcurrentHashMap;

/**
 * #72 M3: the user's own copy of a track — title, artist, album, album artist, cover — stored on this device only
 * (the file and the message stay as they are). {@code MessageObject.getMusicTitle/Author} read the overrides, so every
 * player, list and notification shows the edited names.
 */
public final class IosgramMusicEdits {

    public static final class Edit {
        public String title, artist, album, albumArtist, cover;
        /** removed from an album sent as one message (no grouping by grouped_id) */
        public boolean ungroup;

        boolean isEmpty() {
            return title == null && artist == null && album == null && albumArtist == null && cover == null && !ungroup;
        }
    }

    private static final ConcurrentHashMap<Long, Edit> edits = new ConcurrentHashMap<>();
    private static volatile boolean loaded;

    private IosgramMusicEdits() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_music", Context.MODE_PRIVATE);
    }

    private static void ensure() {
        if (loaded) return;
        synchronized (IosgramMusicEdits.class) {
            if (loaded) return;
            try {
                final JSONObject o = new JSONObject(prefs().getString("edits", "{}"));
                final Iterator<String> it = o.keys();
                while (it.hasNext()) {
                    final String k = it.next();
                    final JSONObject e = o.optJSONObject(k);
                    if (e == null) continue;
                    final Edit ed = new Edit();
                    ed.title = e.has("t") ? e.optString("t") : null;
                    ed.artist = e.has("a") ? e.optString("a") : null;
                    ed.album = e.has("al") ? e.optString("al") : null;
                    ed.albumArtist = e.has("aa") ? e.optString("aa") : null;
                    ed.cover = e.has("c") ? e.optString("c") : null;
                    ed.ungroup = e.optBoolean("u");
                    try {
                        edits.put(Long.parseLong(k), ed);
                    } catch (NumberFormatException ignore) {
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            loaded = true;
        }
    }

    private static void save() {
        try {
            final JSONObject o = new JSONObject();
            for (java.util.Map.Entry<Long, Edit> en : edits.entrySet()) {
                final Edit ed = en.getValue();
                final JSONObject e = new JSONObject();
                if (ed.title != null) e.put("t", ed.title);
                if (ed.artist != null) e.put("a", ed.artist);
                if (ed.album != null) e.put("al", ed.album);
                if (ed.albumArtist != null) e.put("aa", ed.albumArtist);
                if (ed.cover != null) e.put("c", ed.cover);
                if (ed.ungroup) e.put("u", true);
                o.put(String.valueOf(en.getKey()), e);
            }
            prefs().edit().putString("edits", o.toString()).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static Edit get(long docId) {
        if (docId == 0) return null;
        ensure();
        return edits.get(docId);
    }

    public static boolean has(long docId) {
        return get(docId) != null;
    }

    public static String title(long docId) {
        final Edit e = get(docId);
        return e != null && !TextUtils.isEmpty(e.title) ? e.title : null;
    }

    public static String artist(long docId) {
        final Edit e = get(docId);
        return e != null && e.artist != null ? e.artist : null;
    }

    /** The cover file if it still exists. */
    public static String cover(long docId) {
        final Edit e = get(docId);
        if (e == null || TextUtils.isEmpty(e.cover)) return null;
        return new File(e.cover).exists() ? e.cover : null;
    }

    public interface Mutator {
        void edit(Edit e);
    }

    public static void update(long docId, Mutator m) {
        if (docId == 0) return;
        ensure();
        Edit e = edits.get(docId);
        if (e == null) e = new Edit();
        m.edit(e);
        if (e.isEmpty()) edits.remove(docId);
        else edits.put(docId, e);
        save();
    }

    public static void reset(long docId) {
        ensure();
        if (edits.remove(docId) != null) save();
    }

    private static File coversDir() {
        final File dir = new File(ApplicationLoader.getFilesDirFixed(), "iosgram_covers");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    /** Copies a picked image into the app files as a square-ish JPEG of at most 1000 px. Background thread. */
    public static String importCover(Uri uri) {
        try {
            final BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1000) sample *= 2;
            final BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap b;
            try (InputStream in = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri)) {
                b = BitmapFactory.decodeStream(in, null, opts);
            }
            if (b == null) return null;
            // 32b MUS-10: apply EXIF orientation so portrait camera photos are not rotated 90 degrees
            try (InputStream exIn = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri)) {
                if (exIn != null) {
                    final androidx.exifinterface.media.ExifInterface exif = new androidx.exifinterface.media.ExifInterface(exIn);
                    final int ori = exif.getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL);
                    int deg = 0;
                    if (ori == androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90) deg = 90;
                    else if (ori == androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180) deg = 180;
                    else if (ori == androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270) deg = 270;
                    if (deg != 0) {
                        final android.graphics.Matrix m = new android.graphics.Matrix();
                        m.postRotate(deg);
                        final Bitmap rot = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
                        if (rot != b) b.recycle();
                        b = rot;
                    }
                }
            } catch (Throwable ignore) {}
            // centre square crop: covers are square everywhere
            final int s = Math.min(b.getWidth(), b.getHeight());
            Bitmap sq = Bitmap.createBitmap(b, (b.getWidth() - s) / 2, (b.getHeight() - s) / 2, s, s);
            if (s > 1000) sq = Bitmap.createScaledBitmap(sq, 1000, 1000, true);
            final File f = new File(coversDir(), "cover_" + System.currentTimeMillis() + ".jpg");
            try (FileOutputStream out = new FileOutputStream(f)) {
                sq.compress(Bitmap.CompressFormat.JPEG, 90, out);
            }
            return f.getAbsolutePath();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }
}
