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
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.ios.IosColorTokens;
import org.telegram.tlgen.*;

public final class IosgramSafMusic {
    private static final String PREF_KEY_TREES = "saf_folder_trees";
    public static final int REQ_OPEN_SAF_TREE = 21057;
    private static final DispatchQueue SAF_QUEUE = new DispatchQueue("iosgramSafMusic");
    private static final ArrayList<SafEntry> cachedEntries = new ArrayList<>();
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
    }

    private IosgramSafMusic() {
    }

    private static File cacheFile() {
        return new File(ApplicationLoader.getFilesDirFixed(), "iosgram_saf_music.json");
    }

    public static synchronized List<String> getFolderUris() {
        ArrayList arrayList;
        arrayList = new ArrayList();
        try {
            JSONArray jSONArray = new JSONArray(IosgramConfig.prefs().getString(PREF_KEY_TREES, "[]"));
            for (int i = 0; i < jSONArray.length(); i++) {
                String strOptString = jSONArray.optString(i, "");
                if (!TextUtils.isEmpty(strOptString)) {
                    arrayList.add(strOptString);
                }
            }
        } catch (Throwable unused) {
        }
        return arrayList;
    }

    private static synchronized void saveFolderUris(List<String> list) {
        JSONArray jSONArray = new JSONArray();
        for (String str : list) {
            if (!TextUtils.isEmpty(str)) {
                jSONArray.put(str);
            }
        }
        IosgramConfig.prefs().edit().putString(PREF_KEY_TREES, jSONArray.toString()).apply();
    }

    public static void requestAddFolder(BaseFragment baseFragment) {
        if (baseFragment == null || baseFragment.getParentActivity() == null) {
            return;
        }
        try {
            Intent intent = new Intent("android.intent.action.OPEN_DOCUMENT_TREE");
            intent.addFlags(IosColorTokens.chat_message_outgoing_bubble_withoutWallpaper_fill);
            baseFragment.startActivityForResult(intent, REQ_OPEN_SAF_TREE);
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    public static void handleActivityResult(Context context, int i, int i2, Intent intent, Runnable runnable) {
        Uri data;
        if (i != 21057 || i2 != -1 || intent == null || (data = intent.getData()) == null) {
            return;
        }
        try {
            int flags = intent.getFlags() & 1;
            context.getContentResolver().takePersistableUriPermission(data, flags != 0 ? flags : 1);
        } catch (Throwable th) {
            FileLog.e(th);
        }
        LinkedHashSet linkedHashSet = new LinkedHashSet(getFolderUris());
        linkedHashSet.add(data.toString());
        saveFolderUris(new ArrayList(linkedHashSet));
        rescanAllFolders(runnable);
    }

    public static void removeFolder(String str, Runnable runnable) {
        List<String> folderUris = getFolderUris();
        folderUris.remove(str);
        saveFolderUris(folderUris);
        try {
            ApplicationLoader.applicationContext.getContentResolver().releasePersistableUriPermission(Uri.parse(str), 1);
        } catch (Throwable unused) {
        }
        rescanAllFolders(runnable);
    }

    public static synchronized ArrayList<SafEntry> entries() {
        if (!loaded) {
            loaded = true;
            loadDiskCacheLocked();
        }
        return new ArrayList<>(cachedEntries);
    }

    private static void loadDiskCacheLocked() {
        cachedEntries.clear();
        File fileCacheFile = cacheFile();
        if (fileCacheFile.exists()) {
            try {
                int length = (int) fileCacheFile.length();
                byte[] bArr = new byte[length];
                FileInputStream fileInputStream = new FileInputStream(fileCacheFile);
                int i = 0;
                while (i < length) {
                    try {
                        int i2 = fileInputStream.read(bArr, i, length - i);
                        if (i2 <= 0) {
                            break;
                        } else {
                            i += i2;
                        }
                    } catch (Throwable th) {
                        try {
                            fileInputStream.close();
                        } catch (Throwable th2) {
                            th.addSuppressed(th2);
                        }
                        throw th;
                    }
                }
                fileInputStream.close();
                JSONArray jSONArray = new JSONArray(new String(bArr, StandardCharsets.UTF_8));
                for (int i3 = 0; i3 < jSONArray.length(); i3++) {
                    JSONObject jSONObjectOptJSONObject = jSONArray.optJSONObject(i3);
                    if (jSONObjectOptJSONObject != null) {
                        SafEntry safEntry = new SafEntry();
                        safEntry.docId = jSONObjectOptJSONObject.optLong("id");
                        safEntry.uri = jSONObjectOptJSONObject.optString("u", "");
                        if (safEntry.docId != 0 && !TextUtils.isEmpty(safEntry.uri)) {
                            safEntry.title = jSONObjectOptJSONObject.optString(IosgramChatMenu.KIND_TAB, "");
                            safEntry.artist = jSONObjectOptJSONObject.optString("ar", "");
                            safEntry.album = jSONObjectOptJSONObject.optString("al", "");
                            safEntry.durationSec = jSONObjectOptJSONObject.optInt("d", 0);
                            safEntry.trackNum = jSONObjectOptJSONObject.optInt("tn", 0);
                            safEntry.dateSec = jSONObjectOptJSONObject.optInt("dt", 0);
                            safEntry.sizeBytes = jSONObjectOptJSONObject.optLong("sz", 0L);
                            safEntry.mimeType = jSONObjectOptJSONObject.optString("m", "audio/mpeg");
                            cachedEntries.add(safEntry);
                        }
                    }
                }
            } catch (Throwable th3) {
                FileLog.e(th3);
            }
        }
    }

    public static void rescanAllFolders(final Runnable runnable) {
        final List<String> folderUris = getFolderUris();
        SAF_QUEUE.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramSafMusic$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                IosgramSafMusic.lambda_rescanAllFolders_1(folderUris, runnable);
            }
        });
    }

    private static void scanFolderSafe(ContentResolver contentResolver, String uriStr, ArrayList arrayList) {
        try {
            Uri uri = Uri.parse(uriStr);
            scanDirectoryRecursive(contentResolver, uri, DocumentsContract.getTreeDocumentId(uri), arrayList, 0);
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    static void lambda_rescanAllFolders_1(List list, final Runnable runnable) {
        ArrayList arrayList = new ArrayList();
        ContentResolver contentResolver = ApplicationLoader.applicationContext.getContentResolver();
        // 33h5: элемент берётся ДО try и сканирование вынесено в отдельный метод — R8 9.5.29 переписывал
        // «it.next() внутри try» в индексный цикл с неопределённым регистром в обработчике (VerifyError, 33h-fix2)
        final Object[] uris = list.toArray();
        for (int i = 0; i < uris.length; i++) {
            scanFolderSafe(contentResolver, (String) uris[i], arrayList);
        }
        synchronized (IosgramSafMusic.class) {
            ArrayList<SafEntry> arrayList2 = cachedEntries;
            arrayList2.clear();
            arrayList2.addAll(arrayList);
            loaded = true;
        }
        saveDiskCache(arrayList);
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramSafMusic$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                IosgramSafMusic.lambda_rescanAllFolders_0(runnable);
            }
        });
    }

    static void lambda_rescanAllFolders_0(Runnable runnable) {
        for (int i = 0; i < 5; i++) {
            if (UserConfig.getInstance(i).isClientActivated()) {
                IosgramMusicLibrary.get(i).syncSafEntries();
            }
        }
        if (runnable != null) {
            runnable.run();
        }
    }

    private static void scanDirectoryRecursive(ContentResolver contentResolver, Uri uri, String str, ArrayList<SafEntry> arrayList, int i) {
        SafEntry safEntryExtractAudioEntry;
        if (i > 8 || arrayList.size() >= 3000) {
            return;
        }
        try {
            Cursor cursorQuery = contentResolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(uri, str), new String[]{"document_id", "_display_name", "mime_type", "_size", "last_modified"}, null, null, null);
            if (cursorQuery != null) {
                while (cursorQuery.moveToNext() && arrayList.size() < 3000) {
                    try {
                        String string = cursorQuery.getString(0);
                        String string2 = cursorQuery.getString(1);
                        String string3 = cursorQuery.getString(2);
                        long j = cursorQuery.getLong(3);
                        long j2 = cursorQuery.getLong(4);
                        if ("vnd.android.document/directory".equals(string3)) {
                            scanDirectoryRecursive(contentResolver, uri, string, arrayList, 1 + i);
                        } else if (isAudioFile(string2, string3) && (safEntryExtractAudioEntry = extractAudioEntry(DocumentsContract.buildDocumentUriUsingTree(uri, string), string2, string3, j, j2)) != null) {
                            arrayList.add(safEntryExtractAudioEntry);
                        }
                    } catch (Throwable th) {
                        if (cursorQuery == null) {
                            throw th;
                        }
                        try {
                            cursorQuery.close();
                            throw th;
                        } catch (Throwable th2) {
                            th.addSuppressed(th2);
                            throw th;
                        }
                    }
                }
                if (cursorQuery == null) {
                    return;
                }
            } else if (cursorQuery == null) {
                return;
            }
            cursorQuery.close();
        } catch (Throwable unused) {
        }
    }

    private static boolean isAudioFile(String str, String str2) {
        if (str2 != null && str2.startsWith("audio/")) {
            return true;
        }
        if (TextUtils.isEmpty(str)) {
            return false;
        }
        String lowerCase = str.toLowerCase(Locale.ROOT);
        return lowerCase.endsWith(".mp3") || lowerCase.endsWith(".flac") || lowerCase.endsWith(".m4a") || lowerCase.endsWith(".aac") || lowerCase.endsWith(".wav") || lowerCase.endsWith(".ogg") || lowerCase.endsWith(".opus") || lowerCase.endsWith(".alac");
    }

    private static SafEntry extractAudioEntry(Uri uri, String str, String str2, long j, long j2) {
        SafEntry safEntry = new SafEntry();
        safEntry.uri = uri.toString();
        long jCharAt = 1125899906842597L;
        for (int i = 0; i < safEntry.uri.length(); i++) {
            jCharAt = (jCharAt * 31) + ((long) safEntry.uri.charAt(i));
        }
        safEntry.docId = -((jCharAt & 4611686018427387903L) | 2305843009213693952L);
        safEntry.sizeBytes = Math.max(0L, j);
        safEntry.dateSec = j2 > 0 ? (int) (j2 / 1000) : (int) (System.currentTimeMillis() / 1000);
        if (TextUtils.isEmpty(str2)) {
            str2 = "audio/mpeg";
        }
        safEntry.mimeType = str2;
        if (str == null) {
            str = "Track";
        }
        int iLastIndexOf = str.lastIndexOf(46);
        if (iLastIndexOf > 0) {
            str = str.substring(0, iLastIndexOf);
        }
        safEntry.title = str;
        safEntry.artist = "";
        safEntry.album = "";
        MediaMetadataRetriever mediaMetadataRetriever = null;
        try {
            try {
                MediaMetadataRetriever mediaMetadataRetriever2 = new MediaMetadataRetriever();
                try {
                    mediaMetadataRetriever2.setDataSource(ApplicationLoader.applicationContext, uri);
                    String strExtractMetadata = mediaMetadataRetriever2.extractMetadata(7);
                    String strExtractMetadata2 = mediaMetadataRetriever2.extractMetadata(2);
                    String strExtractMetadata3 = mediaMetadataRetriever2.extractMetadata(1);
                    String strExtractMetadata4 = mediaMetadataRetriever2.extractMetadata(9);
                    String strExtractMetadata5 = mediaMetadataRetriever2.extractMetadata(0);
                    if (!TextUtils.isEmpty(strExtractMetadata)) {
                        safEntry.title = strExtractMetadata.trim();
                    }
                    if (!TextUtils.isEmpty(strExtractMetadata2)) {
                        safEntry.artist = strExtractMetadata2.trim();
                    }
                    if (!TextUtils.isEmpty(strExtractMetadata3)) {
                        safEntry.album = strExtractMetadata3.trim();
                    }
                    if (!TextUtils.isEmpty(strExtractMetadata4)) {
                        try {
                            safEntry.durationSec = Math.max(1, (int) (Long.parseLong(strExtractMetadata4.trim()) / 1000));
                        } catch (Throwable unused) {
                        }
                    }
                    if (!TextUtils.isEmpty(strExtractMetadata5)) {
                        int iIndexOf = strExtractMetadata5.indexOf(47);
                        if (iIndexOf > 0) {
                            try {
                                strExtractMetadata5 = strExtractMetadata5.substring(0, iIndexOf);
                            } catch (Throwable unused2) {
                            }
                        }
                        safEntry.trackNum = Integer.parseInt(strExtractMetadata5.trim());
                    }
                    mediaMetadataRetriever2.release();
                } catch (Throwable unused3) {
                    mediaMetadataRetriever = mediaMetadataRetriever2;
                    if (mediaMetadataRetriever != null) {
                        mediaMetadataRetriever.release();
                    }
                    return safEntry;
                }
            } catch (Throwable unused4) {
            }
        } catch (Throwable unused5) {
        }
        return safEntry;
    }

    private static void saveDiskCache(List<SafEntry> list) {
        try {
            JSONArray jSONArray = new JSONArray();
            for (SafEntry safEntry : list) {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("id", safEntry.docId);
                jSONObject.put("u", safEntry.uri);
                jSONObject.put(IosgramChatMenu.KIND_TAB, safEntry.title);
                jSONObject.put("ar", safEntry.artist);
                jSONObject.put("al", safEntry.album);
                jSONObject.put("d", safEntry.durationSec);
                jSONObject.put("tn", safEntry.trackNum);
                jSONObject.put("dt", safEntry.dateSec);
                jSONObject.put("sz", safEntry.sizeBytes);
                jSONObject.put("m", safEntry.mimeType);
                jSONArray.put(jSONObject);
            }
            FileOutputStream fileOutputStream = new FileOutputStream(cacheFile());
            try {
                fileOutputStream.write(jSONArray.toString().getBytes(StandardCharsets.UTF_8));
                fileOutputStream.close();
            } catch (Throwable th) {
                try {
                    fileOutputStream.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (Throwable th3) {
            FileLog.e(th3);
        }
    }

    public static TLRPC.TL_message buildSyntheticMessage(SafEntry safEntry, long j) {
        TLRPC.TL_message tL_message = new TLRPC.TL_message();
        tL_message.id = -((int) (Math.abs(safEntry.docId) & 1073741823));
        if (tL_message.id == 0) {
            tL_message.id = -1;
        }
        tL_message.dialog_id = j;
        TLGen_Peer_peerUser tL_peerUser = new TLGen_Peer_peerUser();
        tL_peerUser.user_id = j;
        tL_message.peer_id = tL_peerUser;
        tL_message.from_id = tL_peerUser;
        tL_message.date = safEntry.dateSec;
        tL_message.out = true;
        tL_message.attachPath = safEntry.uri;
        tL_message.message = "";
        TLRPC.TL_messageMediaDocument tL_messageMediaDocument = new TLRPC.TL_messageMediaDocument();
        TLRPC.TL_document tL_document = new TLRPC.TL_document();
        tL_document.id = safEntry.docId;
        tL_document.date = safEntry.dateSec;
        tL_document.size = safEntry.sizeBytes;
        tL_document.mime_type = safEntry.mimeType != null ? safEntry.mimeType : "audio/mpeg";
        tL_document.file_reference = new byte[0];
        TLRPC.TL_documentAttributeAudio tL_documentAttributeAudio = new TLRPC.TL_documentAttributeAudio();
        tL_documentAttributeAudio.duration = Math.max(1, safEntry.durationSec);
        tL_documentAttributeAudio.title = safEntry.title;
        tL_documentAttributeAudio.performer = safEntry.artist;
        tL_documentAttributeAudio.flags |= 3;
        tL_document.attributes.add(tL_documentAttributeAudio);
        TLRPC.TL_documentAttributeFilename tL_documentAttributeFilename = new TLRPC.TL_documentAttributeFilename();
        StringBuilder sb = new StringBuilder();
        sb.append(TextUtils.isEmpty(safEntry.title) ? "track" : safEntry.title);
        sb.append(".mp3");
        tL_documentAttributeFilename.file_name = sb.toString();
        tL_document.attributes.add(tL_documentAttributeFilename);
        tL_messageMediaDocument.document = tL_document;
        tL_messageMediaDocument.flags |= 1;
        tL_message.media = tL_messageMediaDocument;
        tL_message.flags |= StarsController.GiftsList.INCLUDE_VISIBILITY_HIDDEN_FLAG;
        return tL_message;
    }

    public static void exportPlaylist(final Activity activity, final int i, final String str, final List<IosgramMusicLibrary.Track> list, final boolean z) {
        if (activity == null || list == null) {
            return;
        }
        final String strTrim = (TextUtils.isEmpty(str) ? "playlist" : str).replaceAll("[\\\\/:*?\"<>|]+", "_").trim();
        SAF_QUEUE.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramSafMusic$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                IosgramSafMusic.lambda_exportPlaylist_3(strTrim, z, str, list, i, activity);
            }
        });
    }

    static void lambda_exportPlaylist_3(String str, final boolean z, String str2, List list, int i, final Activity activity) {
        byte[] bytes;
        String str3;
        File pathToMessage;
        try {
            File cacheDir = AndroidUtilities.getCacheDir();
            StringBuilder sb = new StringBuilder();
            if (str.isEmpty()) {
                str = "playlist";
            }
            sb.append(str);
            sb.append(z ? ".json" : ".m3u8");
            final File file = new File(cacheDir, sb.toString());
            if (z) {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("name", str2);
                jSONObject.put("exportedAt", System.currentTimeMillis() / 1000);
                jSONObject.put("count", list.size());
                JSONArray jSONArray = new JSONArray();
                Iterator it = list.iterator();
                while (it.hasNext()) {
                    IosgramMusicLibrary.Track track = (IosgramMusicLibrary.Track) it.next();
                    JSONObject jSONObject2 = new JSONObject();
                    jSONObject2.put("docId", track.docId);
                    jSONObject2.put("title", track.title != null ? track.title : "");
                    jSONObject2.put("artist", track.artist != null ? track.artist : "");
                    jSONObject2.put("album", track.album != null ? track.album : "");
                    jSONObject2.put("duration", (int) Math.round(track.duration));
                    jSONArray.put(jSONObject2);
                }
                jSONObject.put("tracks", jSONArray);
                bytes = jSONObject.toString(2).getBytes(StandardCharsets.UTF_8);
            } else {
                StringBuilder sb2 = new StringBuilder("#EXTM3U\n");
                sb2.append("#PLAYLIST:");
                if (str2 == null) {
                    str2 = "Playlist";
                }
                sb2.append(str2);
                sb2.append('\n');
                Iterator it2 = list.iterator();
                while (it2.hasNext()) {
                    IosgramMusicLibrary.Track track2 = (IosgramMusicLibrary.Track) it2.next();
                    int iMax = Math.max(-1, (int) Math.round(track2.duration));
                    StringBuilder sb3 = new StringBuilder();
                    if (TextUtils.isEmpty(track2.artist)) {
                        str3 = "";
                    } else {
                        str3 = track2.artist + " - ";
                    }
                    sb3.append(str3);
                    sb3.append(!TextUtils.isEmpty(track2.title) ? track2.title : "Track");
                    String string = sb3.toString();
                    sb2.append("#EXTINF:");
                    sb2.append(iMax);
                    sb2.append(',');
                    sb2.append(string);
                    sb2.append('\n');
                    String absolutePath = "tg://doc/" + track2.docId;
                    if (track2.messageOwner != null && !TextUtils.isEmpty(track2.messageOwner.attachPath)) {
                        absolutePath = track2.messageOwner.attachPath;
                    } else if (track2.messageOwner != null && (pathToMessage = FileLoader.getInstance(i).getPathToMessage(track2.messageOwner)) != null && pathToMessage.exists()) {
                        absolutePath = pathToMessage.getAbsolutePath();
                    }
                    sb2.append(absolutePath);
                    sb2.append('\n');
                }
                bytes = sb2.toString().getBytes(StandardCharsets.UTF_8);
            }
            FileOutputStream fileOutputStream = new FileOutputStream(file);
            try {
                fileOutputStream.write(bytes);
                fileOutputStream.close();
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramSafMusic$$ExternalSyntheticLambda1
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramSafMusic.lambda_exportPlaylist_2(activity, file, z);
                    }
                });
            } catch (Throwable th) {
                try {
                    fileOutputStream.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (Throwable th3) {
            FileLog.e(th3);
        }
    }

    static void lambda_exportPlaylist_2(Activity activity, File file, boolean z) {
        try {
            Uri uriForFile = FileProvider.getUriForFile(activity, ApplicationLoader.getApplicationId() + ".provider", file);
            Intent intent = new Intent("android.intent.action.SEND");
            intent.setType(z ? "application/json" : "audio/x-mpegurl");
            intent.putExtra("android.intent.extra.STREAM", uriForFile);
            intent.addFlags(1);
            activity.startActivity(Intent.createChooser(intent, IosgramConfig.t("Экспорт плейлиста", "Export Playlist")));
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }
}
