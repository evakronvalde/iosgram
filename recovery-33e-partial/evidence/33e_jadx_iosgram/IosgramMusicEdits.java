package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.text.TextUtils;
import androidx.exifinterface.media.ExifInterface;
import j$.util.concurrent.ConcurrentHashMap;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Iterator;
import java.util.Map;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramMusicEdits {
    private static final ConcurrentHashMap<Long, Edit> edits = null;
    private static volatile boolean loaded;

    public static final class Edit {
        public String album;
        public String albumArtist;
        public String artist;
        public String cover;
        public String title;
        public boolean ungroup;

        public Edit() {
        }

        boolean isEmpty() {
            if (this.title == null) goto L5;
            return false;
        L5:
            if (this.artist == null) goto L7;
            return false;
        L7:
            if (this.album == null) goto L9;
            return false;
        L9:
            if (this.albumArtist == null) goto L11;
            return false;
        L11:
            if (this.cover == null) goto L13;
            return false;
        L13:
            if (this.ungroup == true) goto L22;
            return true;
        L22:
            return false;
        }
    }

    public interface Mutator {
        void edit(Edit r1);
    }

    static {
        edits = new ConcurrentHashMap();
    }

    private IosgramMusicEdits() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_music", 0);
    }

    private static void ensure() {
        if (loaded == false) goto L5;
        return;
    L5:
        monitor-enter(IosgramMusicEdits.class);
    L44:
        th = move-exception;
        throw th;
    L7:
        if (loaded == false) goto L50;
        monitor-exit(IosgramMusicEdits.class);     // Catch: Throwable -> L44
        return;
    L50:
        JSONObject r1 = new JSONObject(prefs().getString("edits", "{}"));     // Catch: Throwable -> L37
        Iterator<String> r2 = r1.keys();     // Catch: Throwable -> L37
    L11:
        if (r2.hasNext() == false) goto L39;
        String r3 = r2.next();     // Catch: Throwable -> L37
        JSONObject r4 = r1.optJSONObject(r3);     // Catch: Throwable -> L37
        if (r4 == null) goto L11;
        Edit r5 = new Edit();     // Catch: Throwable -> L37
        String r7 = null;
        if (r4.has("t") == false) goto L18;
        String r6 = r4.optString("t");     // Catch: Throwable -> L37
    L19:
        r5.title = r6;     // Catch: Throwable -> L37
        if (r4.has("a") == false) goto L22;
        String r8 = r4.optString("a");     // Catch: Throwable -> L37
    L23:
        r5.artist = r8;     // Catch: Throwable -> L37
        if (r4.has("al") == false) goto L26;
        String r9 = r4.optString("al");     // Catch: Throwable -> L37
    L27:
        r5.album = r9;     // Catch: Throwable -> L37
        if (r4.has("aa") == false) goto L30;
        String r10 = r4.optString("aa");     // Catch: Throwable -> L37
    L31:
        r5.albumArtist = r10;     // Catch: Throwable -> L37
        if (r4.has("c") == false) goto L34;
        r7 = r4.optString("c");     // Catch: Throwable -> L37
    L34:
        r5.cover = r7;     // Catch: Throwable -> L37
        r5.ungroup = r4.optBoolean("u");     // Catch: Throwable -> L37
        edits.put(Long.valueOf(Long.parseLong(r3)), r5);     // Catch: NumberFormatException -> L46 Throwable -> L37
        goto L11
    L30:
        r10 = null;
        goto L31
    L26:
        r9 = null;
        goto L27
    L22:
        r8 = null;
        goto L23
    L18:
        r6 = null;
    L39:
        loaded = true;     // Catch: Throwable -> L44
        monitor-exit(IosgramMusicEdits.class);     // Catch: Throwable -> L44
        return;
    L37:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L44
        goto L39
    }

    private static void save() {
        JSONObject r0 = new JSONObject();     // Catch: Throwable -> L26
        Iterator r1 = edits.entrySet().iterator();     // Catch: Throwable -> L26
    L4:
        if (r1.hasNext() == false) goto L24;
        Map.Entry r2 = (Map.Entry) r1.next();     // Catch: Throwable -> L26
        Edit r3 = (Edit) r2.getValue();     // Catch: Throwable -> L26
        JSONObject r4 = new JSONObject();     // Catch: Throwable -> L26
        if (r3.title == null) goto L9;
        r4.put("t", r3.title);     // Catch: Throwable -> L26
    L9:
        if (r3.artist == null) goto L12;
        r4.put("a", r3.artist);     // Catch: Throwable -> L26
    L12:
        if (r3.album == null) goto L15;
        r4.put("al", r3.album);     // Catch: Throwable -> L26
    L15:
        if (r3.albumArtist == null) goto L18;
        r4.put("aa", r3.albumArtist);     // Catch: Throwable -> L26
    L18:
        if (r3.cover == null) goto L21;
        r4.put("c", r3.cover);     // Catch: Throwable -> L26
    L21:
        if (r3.ungroup == false) goto L23;
        r4.put("u", true);     // Catch: Throwable -> L26
    L23:
        r0.put(String.valueOf(r2.getKey()), r4);     // Catch: Throwable -> L26
        goto L4
    L24:
        prefs().edit().putString("edits", r0.toString()).apply();     // Catch: Throwable -> L26
        return;
    L26:
        th = move-exception;
        FileLog.e(th);
    }

    public static Edit get(long r2) {
        if (r2 != 0) goto L6;
        return null;
    L6:
        ensure();
        return (Edit) edits.get(Long.valueOf(r2));
    }

    public static boolean has(long r0) {
        if (get(r0) == null) goto L6;
        return true;
    L6:
        return false;
    }

    public static String title(long r0) {
        Edit r1 = get(r0);
        if (r1 != null) goto L5;
        return null;
    L5:
        if (TextUtils.isEmpty(r1.title) == false) goto L7;
        return null;
    L7:
        return r1.title;
    }

    public static String artist(long r0) {
        Edit r1 = get(r0);
        if (r1 != null) goto L5;
        return null;
    L5:
        if (r1.artist != null) goto L7;
        return null;
    L7:
        return r1.artist;
    }

    public static String cover(long r2) {
        Edit r3 = get(r2);
        if (r3 != null) goto L5;
    L10:
        return null;
    L5:
        if (TextUtils.isEmpty(r3.cover) == true) goto L10;
        if (new File(r3.cover).exists() == false) goto L10;
        return r3.cover;
    }

    public static void update(long r2, Mutator r4) {
        if (r2 != 0) goto L5;
        return;
    L5:
        ensure();
        ConcurrentHashMap<Long, Edit> r0 = edits;
        Edit r1 = (Edit) r0.get(Long.valueOf(r2));
        if (r1 != null) goto L8;
        r1 = new Edit();
    L8:
        r4.edit(r1);
        if (r1.isEmpty() == false) goto L11;
        r0.remove(Long.valueOf(r2));
    L12:
        save();
        return;
    L11:
        r0.put(Long.valueOf(r2), r1);
        goto L12
    }

    public static void reset(long r1) {
        ensure();
        if (edits.remove(Long.valueOf(r1)) == null) goto L6;
        save();
        return;
    }

    private static File coversDir() {
        File r0 = new File(ApplicationLoader.getFilesDirFixed(), "iosgram_covers");
        if (r0.exists() == true) goto L5;
        r0.mkdirs();
    L5:
        return r0;
    }

    public static String importCover(Uri r14) {
        BitmapFactory.Options r0 = new BitmapFactory.Options();     // Catch: Throwable -> L76
        r0.inJustDecodeBounds = true;     // Catch: Throwable -> L76
        InputStream r3 = ApplicationLoader.applicationContext.getContentResolver().openInputStream(r14);     // Catch: Throwable -> L76
        BitmapFactory.decodeStream(r3, null, r0);     // Catch: Throwable -> L68
        if (r3 == null) goto L7;
        r3.close();     // Catch: Throwable -> L76
    L7:
        int r4 = 1;
    L8:
        int r5 = r4 << 1;     // Catch: Throwable -> L76
        if ((Math.max(r0.outWidth, r0.outHeight) / r5) < 1000) goto L11;
        r4 = r5;
        goto L8
    L11:
        BitmapFactory.Options r1 = new BitmapFactory.Options();     // Catch: Throwable -> L76
        r1.inSampleSize = r4;     // Catch: Throwable -> L76
        InputStream r6 = ApplicationLoader.applicationContext.getContentResolver().openInputStream(r14);     // Catch: Throwable -> L76
        Bitmap r7 = BitmapFactory.decodeStream(r6, null, r1);     // Catch: Throwable -> L60
        if (r6 == null) goto L15;
        r6.close();     // Catch: Throwable -> L76
    L15:
        if (r7 != null) goto L91;
        return null;
    L91:
        InputStream r15 = ApplicationLoader.applicationContext.getContentResolver().openInputStream(r14);     // Catch: Throwable -> L79
        if (r15 != null) goto L86;
    L44:
        if (r15 == null) goto L46;
        r15.close();     // Catch: Throwable -> L79
        goto L46
    L86:
        int r2 = new ExifInterface(r15).getAttributeInt("Orientation", 1);     // Catch: Throwable -> L35
        if (r2 != 6) goto L24;
        int r8 = 90;
    L30:
        if (r8 == 0) goto L44;
        Matrix r12 = new Matrix();     // Catch: Throwable -> L35
        r12.postRotate(r8);     // Catch: Throwable -> L35
        Bitmap r9 = Bitmap.createBitmap(r7, 0, 0, r7.getWidth(), r7.getHeight(), r12, true);     // Catch: Throwable -> L35
        if (r9 == r7) goto L34;
        r7.recycle();     // Catch: Throwable -> L35
    L34:
        r7 = r9;
        goto L44
    L24:
        if (r2 != 3) goto L27;
        r8 = 180;
        goto L30
    L27:
        if (r2 != 8) goto L29;
        r8 = 270;
        goto L30
    L29:
        r8 = 0;
    L35:
        th = move-exception;
        if (r15 == null) goto L99;
        r15.close();     // Catch: Throwable -> L40
        goto L46
    L100:
        throw th;     // Catch: Throwable -> L79
    L40:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L79
        throw th;     // Catch: Throwable -> L79
    L99:
        throw th;     // Catch: Throwable -> L79
    L46:
        int r16 = Math.min(r7.getWidth(), r7.getHeight());     // Catch: Throwable -> L76
        Bitmap r10 = Bitmap.createBitmap(r7, (r7.getWidth() - r16) / 2, (r7.getHeight() - r16) / 2, r16, r16);     // Catch: Throwable -> L76
        if (r16 <= 1000) goto L49;
        r10 = Bitmap.createScaledBitmap(r10, 1000, 1000, true);     // Catch: Throwable -> L76
    L49:
        File r17 = new File(coversDir(), "cover_" + System.currentTimeMillis() + ".jpg");     // Catch: Throwable -> L76
        FileOutputStream r11 = new FileOutputStream(r17);     // Catch: Throwable -> L76
        r10.compress(Bitmap.CompressFormat.JPEG, 90, r11);     // Catch: Throwable -> L53
        r11.close();     // Catch: Throwable -> L76
        return r17.getAbsolutePath();
    L53:
        th = move-exception;
        r11.close();     // Catch: Throwable -> L57
    L101:
        throw th;     // Catch: Throwable -> L76
    L57:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L76
        throw th;     // Catch: Throwable -> L76
    L60:
        th = move-exception;
        if (r6 == null) goto L102;
        r6.close();     // Catch: Throwable -> L65
    L103:
        throw th;     // Catch: Throwable -> L76
    L65:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L76
        throw th;     // Catch: Throwable -> L76
    L102:
        throw th;     // Catch: Throwable -> L76
    L68:
        th = move-exception;
        if (r3 == null) goto L104;
        r3.close();     // Catch: Throwable -> L73
    L105:
        throw th;     // Catch: Throwable -> L76
    L73:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L76
        throw th;     // Catch: Throwable -> L76
    L104:
        throw th;     // Catch: Throwable -> L76
    L76:
        th = move-exception;
        FileLog.e(th);
        return null;
    }
}
