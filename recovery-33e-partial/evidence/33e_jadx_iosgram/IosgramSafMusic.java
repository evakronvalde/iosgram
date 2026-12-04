package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.text.TextUtils;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramSafMusic {
    private static final String PREF_KEY_TREES = "saf_folder_trees";
    public static final int REQ_OPEN_SAF_TREE = 21057;
    private static final DispatchQueue SAF_QUEUE = null;
    private static final ArrayList<SafEntry> cachedEntries = null;
    private static volatile boolean loaded;

    public static final class SafEntry {
        public String album;
        public String artist;
        public int dateSec;
        public long docId;
        public int durationSec;
        public String mimeType;
        public long sizeBytes;
        public String title;
        public int trackNum;
        public String uri;

        public SafEntry() {
        }
    }

    static {
        SAF_QUEUE = new DispatchQueue("iosgramSafMusic");
        cachedEntries = new ArrayList();
    }

    private IosgramSafMusic() {
    }

    private static File cacheFile() {
        return new File(ApplicationLoader.getFilesDirFixed(), "iosgram_saf_music.json");
    }

    public static synchronized List<String> getFolderUris() {
        monitor-enter(IosgramSafMusic.class);
        ArrayList r1 = new ArrayList();     // Catch: Throwable -> L16
        JSONArray r2 = new JSONArray(IosgramConfig.prefs().getString("saf_folder_trees", "[]"));     // Catch: Throwable -> L18
        int r3 = 0;
    L7:
        if (r3 >= r2.length()) goto L12;
        String r4 = r2.optString(r3, "");     // Catch: Throwable -> L18
        if (TextUtils.isEmpty(r4) == true) goto L11;
        r1.add(r4);     // Catch: Throwable -> L18
    L11:
        r3 = r3 + 1;
    L12:
        monitor-exit(IosgramSafMusic.class);
        return r1;
    L16:
        th = move-exception;
        throw th;
    }

    private static synchronized void saveFolderUris(List<String> r4) {
        monitor-enter(IosgramSafMusic.class);
        JSONArray r1 = new JSONArray();     // Catch: Throwable -> L15
        Iterator<String> r5 = r4.iterator();     // Catch: Throwable -> L15
    L6:
        if (r5.hasNext() == false) goto L10;
        String r2 = r5.next();     // Catch: Throwable -> L15
        if (TextUtils.isEmpty(r2) == true) goto L6;
        r1.put(r2);     // Catch: Throwable -> L15
        goto L6
    L10:
        IosgramConfig.prefs().edit().putString("saf_folder_trees", r1.toString()).apply();     // Catch: Throwable -> L15
        monitor-exit(IosgramSafMusic.class);
        return;
    L15:
        th = move-exception;
        throw th;
    }

    public static void requestAddFolder(BaseFragment r2) {
        if (r2 != null) goto L4;
        return;
    L4:
        if (r2.getParentActivity() == null) goto L13;
        Intent r0 = new Intent("android.intent.action.OPEN_DOCUMENT_TREE");     // Catch: Throwable -> L7
        r0.addFlags(193);     // Catch: Throwable -> L7
        r2.startActivityForResult(r0, 21057);     // Catch: Throwable -> L7
        return;
    L7:
        th = move-exception;
        FileLog.e(th);
        return;
    }

    public static void handleActivityResult(Context r1, int r2, int r3, Intent r4, Runnable r5) {
        if (r2 == 21057) goto L5;
        return;
    L5:
        if (r3 != (-1)) goto L21;
        if (r4 == null) goto L22;
        Uri r6 = r4.getData();
        if (r6 == null) goto L23;
        int r7 = r4.getFlags();     // Catch: Throwable -> L14
        int r8 = 1;
        int r9 = r7 & 1;     // Catch: Throwable -> L14
        ContentResolver r10 = r1.getContentResolver();     // Catch: Throwable -> L14
        if (r9 == 0) goto L12;
        r8 = r9;
    L12:
        r10.takePersistableUriPermission(r6, r8);     // Catch: Throwable -> L14
    L16:
        LinkedHashSet r11 = new LinkedHashSet(getFolderUris());
        r11.add(r6.toString());
        saveFolderUris(new ArrayList(r11));
        rescanAllFolders(r5);
        return;
    L14:
        th = move-exception;
        FileLog.e(th);
        goto L16
    L23:
        return;
    L22:
        return;
    }

    public static void removeFolder(String r2, Runnable r3) {
        List<String> r0 = getFolderUris();
        r0.remove(r2);
        saveFolderUris(r0);
        ApplicationLoader.applicationContext.getContentResolver().releasePersistableUriPermission(Uri.parse(r2), 1);     // Catch: Throwable -> L6
    L4:
        rescanAllFolders(r3);
    }

    public static synchronized ArrayList<SafEntry> entries() {
        monitor-enter(IosgramSafMusic.class);
    L12:
        th = move-exception;
        throw th;
    L5:
        if (loaded == true) goto L7;
        loaded = true;     // Catch: Throwable -> L12
        loadDiskCacheLocked();     // Catch: Throwable -> L12
    L7:
        ArrayList<SafEntry> r1 = new ArrayList(cachedEntries);     // Catch: Throwable -> L12
        monitor-exit(IosgramSafMusic.class);
        return r1;
    }

    private static void loadDiskCacheLocked() {
        cachedEntries.clear();
        File r1 = cacheFile();
        if (r1.exists() == true) goto L34;
        return;
    L34:
        int r2 = (int) r1.length();     // Catch: Throwable -> L29
        byte[] r3 = new byte[r2];     // Catch: Throwable -> L29
        FileInputStream r4 = new FileInputStream(r1);     // Catch: Throwable -> L29
        int r5 = 0;
    L6:
        if (r5 >= r2) goto L17;
        int r6 = r4.read(r3, r5, r2 - r5);     // Catch: Throwable -> L11
        if (r6 <= 0) goto L17;
        r5 = r5 + r6;
        goto L6
    L11:
        th = move-exception;
        r4.close();     // Catch: Throwable -> L14
    L16:
        throw th;     // Catch: Throwable -> L29
    L14:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L29
    L17:
        r4.close();     // Catch: Throwable -> L29
        JSONArray r7 = new JSONArray(new String(r3, StandardCharsets.UTF_8));     // Catch: Throwable -> L29
        int r8 = 0;
    L19:
        if (r8 >= r7.length()) goto L44;
        JSONObject r9 = r7.optJSONObject(r8);     // Catch: Throwable -> L29
        if (r9 == null) goto L27;
        SafEntry r10 = new SafEntry();     // Catch: Throwable -> L29
        r10.docId = r9.optLong("id");     // Catch: Throwable -> L29
        r10.uri = r9.optString("u", "");     // Catch: Throwable -> L29
        if (r10.docId == 0) goto L27;
        if (TextUtils.isEmpty(r10.uri) == true) goto L27;
        r10.title = r9.optString("t", "");     // Catch: Throwable -> L29
        r10.artist = r9.optString("ar", "");     // Catch: Throwable -> L29
        r10.album = r9.optString("al", "");     // Catch: Throwable -> L29
        r10.durationSec = r9.optInt("d", 0);     // Catch: Throwable -> L29
        r10.trackNum = r9.optInt("tn", 0);     // Catch: Throwable -> L29
        r10.dateSec = r9.optInt("dt", 0);     // Catch: Throwable -> L29
        r10.sizeBytes = r9.optLong("sz", 0);     // Catch: Throwable -> L29
        r10.mimeType = r9.optString("m", "audio/mpeg");     // Catch: Throwable -> L29
        cachedEntries.add(r10);     // Catch: Throwable -> L29
    L27:
        r8 = r8 + 1;
        goto L19
    L44:
        return;
    L29:
        th = move-exception;
        FileLog.e(th);
    }

    public static void rescanAllFolders(final Runnable r3) {
        final List<String> r0 = getFolderUris();
        SAF_QUEUE.postRunnable(new IosgramSafMusic$$ExternalSyntheticLambda0(r0, r3));
    }

    static /* synthetic */ void lambda$rescanAllFolders$1(List r5, final Runnable r6) {
        ArrayList r0 = new ArrayList();
        ContentResolver r1 = ApplicationLoader.applicationContext.getContentResolver();
        Iterator r7 = r5.iterator();
    L4:
        if (r7.hasNext() == false) goto L11;
        Uri r2 = Uri.parse((String) r7.next());     // Catch: Throwable -> L8
        scanDirectoryRecursive(r1, r2, DocumentsContract.getTreeDocumentId(r2), r0, 0);     // Catch: Throwable -> L8
    L8:
        th = move-exception;
        FileLog.e(th);
        goto L4
    L11:
        monitor-enter(IosgramSafMusic.class);
        ArrayList<SafEntry> r3 = cachedEntries;     // Catch: Throwable -> L18
        r3.clear();     // Catch: Throwable -> L18
        r3.addAll(r0);     // Catch: Throwable -> L18
        loaded = true;     // Catch: Throwable -> L18
        monitor-exit(IosgramSafMusic.class);     // Catch: Throwable -> L18
        saveDiskCache(r0);
        AndroidUtilities.runOnUIThread(new IosgramSafMusic$$ExternalSyntheticLambda2(r6));
        return;
    L18:
        th = move-exception;
        throw th;
    }

    static /* synthetic */ void lambda$rescanAllFolders$0(Runnable r2) {
        int r0 = 0;
    L4:
        if (r0 >= 5) goto L9;
        if (UserConfig.getInstance(r0).isClientActivated() == false) goto L8;
        IosgramMusicLibrary.get(r0).syncSafEntries();
    L8:
        r0 = r0 + 1;
        goto L4
    L9:
        if (r2 == null) goto L15;
        r2.run();
        return;
    }

    private static void scanDirectoryRecursive(ContentResolver r10, Uri r11, String r12, ArrayList<SafEntry> r13, int r14) {
        if (r14 <= 8) goto L5;
        return;
    L5:
        if (r13.size() < 3000) goto L40;
        return;
    L40:
        Cursor r15 = r10.query(DocumentsContract.buildChildDocumentsUriUsingTree(r11, r12), new String[]{"document_id", "_display_name", "mime_type", "_size", "last_modified"}, null, null, null);     // Catch: Throwable -> L37
        if (r15 != null) goto L41;
        if (r15 == null) goto L57;
    L25:
        r15.close();     // Catch: Throwable -> L37
        return;
    L57:
        return;
    L41:
        if (r15.moveToNext() == false) goto L24;
        if (r13.size() >= 3000) goto L24;
        String r16 = r15.getString(0);     // Catch: Throwable -> L27
        String r4 = r15.getString(1);     // Catch: Throwable -> L27
        String r5 = r15.getString(2);     // Catch: Throwable -> L27
        long r6 = r15.getLong(3);     // Catch: Throwable -> L27
        long r8 = r15.getLong(4);     // Catch: Throwable -> L27
        if ("vnd.android.document/directory".equals(r5) == true) goto L17;
        if (isAudioFile(r4, r5) == false) goto L41;
        SafEntry r17 = extractAudioEntry(DocumentsContract.buildDocumentUriUsingTree(r11, r16), r4, r5, r6, r8);     // Catch: Throwable -> L27
        if (r17 == null) goto L41;
        r13.add(r17);     // Catch: Throwable -> L27
        goto L41
    L17:
        scanDirectoryRecursive(r10, r11, r16, r13, 1 + r14);     // Catch: Throwable -> L27
    L24:
        if (r15 != null) goto L25;
        return;
    L27:
        th = move-exception;
        if (r15 == null) goto L54;
        r15.close();     // Catch: Throwable -> L32
        goto L59
    L55:
        throw th;     // Catch: Throwable -> L37
    L32:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L37
        throw th;     // Catch: Throwable -> L37
    L54:
        throw th;     // Catch: Throwable -> L37
    }

    private static boolean isAudioFile(String r2, String r3) {
        if (r3 == null) goto L8;
        if (r3.startsWith("audio/") == false) goto L8;
        return true;
    L8:
        if (TextUtils.isEmpty(r2) == false) goto L10;
        return false;
    L10:
        String r4 = r2.toLowerCase(Locale.ROOT);
        if (r4.endsWith(".mp3") == false) goto L13;
    L27:
        return true;
    L13:
        if (r4.endsWith(".flac") == true) goto L27;
        if (r4.endsWith(".m4a") == true) goto L27;
        if (r4.endsWith(".aac") == true) goto L27;
        if (r4.endsWith(".wav") == true) goto L27;
        if (r4.endsWith(".ogg") == true) goto L27;
        if (r4.endsWith(".opus") == true) goto L27;
        if (r4.endsWith(".alac") == true) goto L27;
        return false;
    }

    private static SafEntry extractAudioEntry(Uri r7, String r8, String r9, long r10, long r12) {
        SafEntry r0 = new SafEntry();
        r0.uri = r7.toString();
        long r1 = 1125899906842597L;
        int r4 = 0;
    L4:
        if (r4 >= r0.uri.length()) goto L6;
        r1 = (r1 * 31) + ((long) r0.uri.charAt(r4));
        r4 = r4 + 1;
        goto L4
    L6:
        r0.docId = -((r1 & 4611686018427387903L) | 2305843009213693952L);
        r0.sizeBytes = Math.max(0, r10);
        if (r12 <= 0) goto L9;
        int r11 = (int) (r12 / 1000);
    L10:
        r0.dateSec = r11;
        if (TextUtils.isEmpty(r9) == false) goto L13;
        r9 = "audio/mpeg";
    L13:
        r0.mimeType = r9;
        if (r8 != null) goto L16;
        r8 = "Track";
    L16:
        int r13 = r8.lastIndexOf(46);
        if (r13 <= 0) goto L19;
        r8 = r8.substring(0, r13);
    L19:
        r0.title = r8;
        r0.artist = "";
        r0.album = "";
        MediaMetadataRetriever r14 = null;
        MediaMetadataRetriever r15 = new MediaMetadataRetriever();     // Catch: Throwable -> L47
        r15.setDataSource(ApplicationLoader.applicationContext, r7);     // Catch: Throwable -> L40
        String r16 = r15.extractMetadata(7);     // Catch: Throwable -> L40
        String r17 = r15.extractMetadata(2);     // Catch: Throwable -> L40
        String r18 = r15.extractMetadata(1);     // Catch: Throwable -> L40
        String r19 = r15.extractMetadata(9);     // Catch: Throwable -> L40
        String r110 = r15.extractMetadata(0);     // Catch: Throwable -> L40
        if (TextUtils.isEmpty(r16) == true) goto L25;
        r0.title = r16.trim();     // Catch: Throwable -> L40
    L25:
        if (TextUtils.isEmpty(r17) == true) goto L28;
        r0.artist = r17.trim();     // Catch: Throwable -> L40
    L28:
        if (TextUtils.isEmpty(r18) == true) goto L31;
        r0.album = r18.trim();     // Catch: Throwable -> L40
    L31:
        if (TextUtils.isEmpty(r19) == true) goto L34;
        r0.durationSec = Math.max(1, (int) (Long.parseLong(r19.trim()) / 1000));     // Catch: Throwable -> L44
    L34:
        if (TextUtils.isEmpty(r110) == true) goto L39;
        int r20 = r110.indexOf(47);     // Catch: Throwable -> L40
        if (r20 > 0) goto L51;
    L38:
        r0.trackNum = Integer.parseInt(r110.trim());     // Catch: Throwable -> L45
        goto L39
    L51:
        r110 = r110.substring(0, r20);     // Catch: Throwable -> L45
    L39:
        r15.release();     // Catch: Throwable -> L46
    L48:
    L40:
        r14 = r15;
    L43:
        return r0;
    L41:
        if (r14 == null) goto L43;
        r14.release();     // Catch: Throwable -> L46
        goto L48
    L9:
        r11 = (int) (System.currentTimeMillis() / 1000);
        goto L10
    }

    private static void saveDiskCache(List<SafEntry> r6) {
        JSONArray r0 = new JSONArray();     // Catch: Throwable -> L16
        Iterator<SafEntry> r7 = r6.iterator();     // Catch: Throwable -> L16
    L4:
        if (r7.hasNext() == false) goto L6;
        SafEntry r1 = r7.next();     // Catch: Throwable -> L16
        JSONObject r2 = new JSONObject();     // Catch: Throwable -> L16
        r2.put("id", r1.docId);     // Catch: Throwable -> L16
        r2.put("u", r1.uri);     // Catch: Throwable -> L16
        r2.put("t", r1.title);     // Catch: Throwable -> L16
        r2.put("ar", r1.artist);     // Catch: Throwable -> L16
        r2.put("al", r1.album);     // Catch: Throwable -> L16
        r2.put("d", r1.durationSec);     // Catch: Throwable -> L16
        r2.put("tn", r1.trackNum);     // Catch: Throwable -> L16
        r2.put("dt", r1.dateSec);     // Catch: Throwable -> L16
        r2.put("sz", r1.sizeBytes);     // Catch: Throwable -> L16
        r2.put("m", r1.mimeType);     // Catch: Throwable -> L16
        r0.put(r2);     // Catch: Throwable -> L16
        goto L4
    L6:
        FileOutputStream r8 = new FileOutputStream(cacheFile());     // Catch: Throwable -> L16
        r8.write(r0.toString().getBytes(StandardCharsets.UTF_8));     // Catch: Throwable -> L10
        r8.close();     // Catch: Throwable -> L16
        return;
    L10:
        th = move-exception;
        r8.close();     // Catch: Throwable -> L13
    L15:
        throw th;     // Catch: Throwable -> L16
    L13:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L16
    L16:
        th = move-exception;
        FileLog.e(th);
    }

    public static TLRPC.TL_message buildSyntheticMessage(SafEntry r5, long r6) {
        TLRPC.TL_message r0 = new TLRPC.TL_message();
        r0.id = -((int) (Math.abs(r5.docId) & 1073741823));
        if (r0.id != 0) goto L5;
        r0.id = -1;
    L5:
        r0.dialog_id = r6;
        TLRPC.TL_peerUser r1 = new TLRPC.TL_peerUser();
        r1.user_id = r6;
        r0.peer_id = r1;
        r0.from_id = r1;
        r0.date = r5.dateSec;
        r0.out = true;
        r0.attachPath = r5.uri;
        r0.message = "";
        TLRPC.TL_messageMediaDocument r7 = new TLRPC.TL_messageMediaDocument();
        TLRPC.TL_document r2 = new TLRPC.TL_document();
        r2.id = r5.docId;
        r2.date = r5.dateSec;
        r2.size = r5.sizeBytes;
        if (r5.mimeType == null) goto L8;
        String r3 = r5.mimeType;
    L9:
        r2.mime_type = r3;
        r2.file_reference = new byte[0];
        TLRPC.TL_documentAttributeAudio r4 = new TLRPC.TL_documentAttributeAudio();
        r4.duration = Math.max(1, r5.durationSec);
        r4.title = r5.title;
        r4.performer = r5.artist;
        r4.flags |= 3;
        r2.attributes.add(r4);
        TLRPC.TL_documentAttributeFilename r8 = new TLRPC.TL_documentAttributeFilename();
        StringBuilder r9 = new StringBuilder();
        if (TextUtils.isEmpty(r5.title) == false) goto L12;
        String r10 = "track";
    L13:
        r9.append(r10);
        r9.append(".mp3");
        r8.file_name = r9.toString();
        r2.attributes.add(r8);
        r7.document = r2;
        r7.flags |= 1;
        r0.media = r7;
        r0.flags |= 512;
        return r0;
    L12:
        r10 = r5.title;
        goto L13
    L8:
        r3 = "audio/mpeg";
        goto L9
    }

    public static void exportPlaylist(final Activity r8, final int r9, final String r10, final List<IosgramMusicLibrary.Track> r11, final boolean r12) {
        if (r8 == null) goto L10;
        if (r11 != null) goto L5;
        return;
    L5:
        if (TextUtils.isEmpty(r10) == false) goto L7;
        String r0 = "playlist";
    L8:
        final String r2 = r0.replaceAll("[\\\\/:*?\"<>|]+", "_").trim();
        SAF_QUEUE.postRunnable(new IosgramSafMusic$$ExternalSyntheticLambda3(r2, r12, r10, r11, r9, r8));
        return;
    L7:
        r0 = r10;
        goto L8
    }

    static /* synthetic */ void lambda$exportPlaylist$3(String r7, final boolean r8, String r9, List r10, int r11, final Activity r12) {
        File r0 = AndroidUtilities.getCacheDir();     // Catch: Throwable -> L67
        StringBuilder r2 = new StringBuilder();     // Catch: Throwable -> L67
        if (r7.isEmpty() == false) goto L5;
        r7 = "playlist";
    L5:
        r2.append(r7);     // Catch: Throwable -> L67
        if (r8 == false) goto L8;
        String r13 = ".json";
    L9:
        r2.append(r13);     // Catch: Throwable -> L67
        final File r1 = new File(r0, r2.toString());     // Catch: Throwable -> L67
        if (r8 == false) goto L29;
        JSONObject r14 = new JSONObject();     // Catch: Throwable -> L67
        r14.put("name", r9);     // Catch: Throwable -> L67
        r14.put("exportedAt", System.currentTimeMillis() / 1000);     // Catch: Throwable -> L67
        r14.put("count", r10.size());     // Catch: Throwable -> L67
        JSONArray r15 = new JSONArray();     // Catch: Throwable -> L67
        Iterator r16 = r10.iterator();     // Catch: Throwable -> L67
    L14:
        if (r16.hasNext() == false) goto L28;
        IosgramMusicLibrary.Track r3 = (IosgramMusicLibrary.Track) r16.next();     // Catch: Throwable -> L67
        JSONObject r4 = new JSONObject();     // Catch: Throwable -> L67
        r4.put("docId", r3.docId);     // Catch: Throwable -> L67
        if (r3.title == null) goto L18;
        String r5 = r3.title;     // Catch: Throwable -> L67
    L19:
        r4.put("title", r5);     // Catch: Throwable -> L67
        if (r3.artist == null) goto L22;
        String r6 = r3.artist;     // Catch: Throwable -> L67
    L23:
        r4.put("artist", r6);     // Catch: Throwable -> L67
        if (r3.album == null) goto L26;
        String r17 = r3.album;     // Catch: Throwable -> L67
    L27:
        r4.put("album", r17);     // Catch: Throwable -> L67
        r4.put("duration", (int) Math.round(r3.duration));     // Catch: Throwable -> L67
        r15.put(r4);     // Catch: Throwable -> L67
        goto L14
    L26:
        r17 = "";
        goto L27
    L22:
        r6 = "";
        goto L23
    L18:
        r5 = "";
        goto L19
    L28:
        r14.put("tracks", r15);     // Catch: Throwable -> L67
        byte[] r18 = r14.toString(2).getBytes(StandardCharsets.UTF_8);     // Catch: Throwable -> L67
    L57:
        FileOutputStream r19 = new FileOutputStream(r1);     // Catch: Throwable -> L67
        r19.write(r18);     // Catch: Throwable -> L61
        r19.close();     // Catch: Throwable -> L67
        AndroidUtilities.runOnUIThread(new IosgramSafMusic$$ExternalSyntheticLambda1(r12, r1, r8));     // Catch: Throwable -> L67
        return;
    L61:
        th = move-exception;
        r19.close();     // Catch: Throwable -> L64
    L66:
        throw th;     // Catch: Throwable -> L67
    L64:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L67
        goto L66
    L29:
        StringBuilder r20 = new StringBuilder("#EXTM3U\n");     // Catch: Throwable -> L67
        r20.append("#PLAYLIST:");     // Catch: Throwable -> L67
        if (r9 != null) goto L32;
        r9 = "Playlist";
    L32:
        r20.append(r9);     // Catch: Throwable -> L67
        r20.append('\n');     // Catch: Throwable -> L67
        Iterator r110 = r10.iterator();     // Catch: Throwable -> L67
    L34:
        if (r110.hasNext() == false) goto L56;
        IosgramMusicLibrary.Track r21 = (IosgramMusicLibrary.Track) r110.next();     // Catch: Throwable -> L67
        int r22 = Math.max(-1, (int) Math.round(r21.duration));     // Catch: Throwable -> L67
        StringBuilder r23 = new StringBuilder();     // Catch: Throwable -> L67
        if (TextUtils.isEmpty(r21.artist) == true) goto L38;
        String r24 = r21.artist + " - ";     // Catch: Throwable -> L67
    L39:
        r23.append(r24);     // Catch: Throwable -> L67
        if (TextUtils.isEmpty(r21.title) == true) goto L42;
        String r25 = r21.title;     // Catch: Throwable -> L67
    L43:
        r23.append(r25);     // Catch: Throwable -> L67
        String r26 = r23.toString();     // Catch: Throwable -> L67
        r20.append("#EXTINF:");     // Catch: Throwable -> L67
        r20.append(r22);     // Catch: Throwable -> L67
        r20.append(',');     // Catch: Throwable -> L67
        r20.append(r26);     // Catch: Throwable -> L67
        r20.append('\n');     // Catch: Throwable -> L67
        String r27 = "tg://doc/" + r21.docId;     // Catch: Throwable -> L67
        if (r21.messageOwner == null) goto L49;
        if (TextUtils.isEmpty(r21.messageOwner.attachPath) == true) goto L49;
        r27 = r21.messageOwner.attachPath;     // Catch: Throwable -> L67
    L55:
        r20.append(r27);     // Catch: Throwable -> L67
        r20.append('\n');     // Catch: Throwable -> L67
    L49:
        if (r21.messageOwner == null) goto L55;
        File r28 = FileLoader.getInstance(r11).getPathToMessage(r21.messageOwner);     // Catch: Throwable -> L67
        if (r28 == null) goto L55;
        if (r28.exists() == false) goto L55;
        r27 = r28.getAbsolutePath();     // Catch: Throwable -> L67
        goto L55
    L42:
        r25 = "Track";
        goto L43
    L38:
        r24 = "";
        goto L39
    L56:
        r18 = r20.toString().getBytes(StandardCharsets.UTF_8);     // Catch: Throwable -> L67
        goto L57
    L8:
        r13 = ".m3u8";
    L67:
        th = move-exception;
        FileLog.e(th);
    }

    static /* synthetic */ void lambda$exportPlaylist$2(Activity r2, File r3, boolean r4) {
        Uri r5 = FileProvider.getUriForFile(r2, ApplicationLoader.getApplicationId() + ".provider", r3);     // Catch: Throwable -> L8
        Intent r0 = new Intent("android.intent.action.SEND");     // Catch: Throwable -> L8
        if (r4 == false) goto L5;
        String r6 = "application/json";
    L6:
        r0.setType(r6);     // Catch: Throwable -> L8
        r0.putExtra("android.intent.extra.STREAM", r5);     // Catch: Throwable -> L8
        r0.addFlags(1);     // Catch: Throwable -> L8
        r2.startActivity(Intent.createChooser(r0, IosgramConfig.t("Экспорт плейлиста", "Export Playlist")));     // Catch: Throwable -> L8
        return;
    L5:
        r6 = "audio/x-mpegurl";
    L8:
        th = move-exception;
        FileLog.e(th);
    }
}
