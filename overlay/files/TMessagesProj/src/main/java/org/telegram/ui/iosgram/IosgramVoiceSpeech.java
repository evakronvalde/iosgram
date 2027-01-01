package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.DialogInterface;
import android.media.MediaCodec;
import android.media.MediaCrypto;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.text.SpannableStringBuilder;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ClickableSpan;
import android.view.Surface;
import android.view.View;
import java.util.concurrent.ConcurrentHashMap;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iv.RichTextStyle;
import org.telegram.utils.recorder.audio.AudioRecordingSession;
import org.vosk.Model;
import org.vosk.Recognizer;

public final class IosgramVoiceSpeech {
    public static final String LANG_EN = "en";
    public static final String LANG_RU = "ru";
    private static final String URL_EN = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip";
    private static final String URL_RU = "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip";
    private static final String SHA256_EN = "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498";
    private static final String SHA256_RU = "961d5ff98a17f4aa6de69864d0aa71fa5bac682301d2b5d17a3f24c5c99a46d4";
    private static final long EXPECTED_SIZE_EN = 41_205_931L;
    private static final long EXPECTED_SIZE_RU = 46_236_750L;
    private static volatile Model cachedModel;
    private static volatile String loadedLang;
    private static int activeTranscriptions;
    private static boolean pendingCloseModel;
    private static final DispatchQueue QUEUE = new DispatchQueue("iosgramVoskSpeech");
    private static final Set<String> OPEN_TIMECODE_MSGS = Collections.newSetFromMap(new ConcurrentHashMap());

    private IosgramVoiceSpeech() {
    }

    public static File modelsRoot() {
        File file = new File(ApplicationLoader.getFilesDirFixed(), "iosgram_vosk");
        if (!file.exists()) {
            file.mkdirs();
        }
        return file;
    }

    public static File modelDir(String str) {
        File fileModelsRoot = modelsRoot();
        String str2 = LANG_EN;
        if (!LANG_EN.equals(str)) {
            str2 = LANG_RU;
        }
        return new File(fileModelsRoot, str2);
    }

    public static boolean isModelInstalled(String str) {
        File fileModelDir = modelDir(str);
        if (fileModelDir.isDirectory()) {
            return new File(fileModelDir, "am").exists() || new File(fileModelDir, "conf").exists() || hasNestedModel(fileModelDir) != null;
        }
        return false;
    }

    private static File resolveActualModelPath(String str) {
        File fileModelDir = modelDir(str);
        if (fileModelDir.isDirectory()) {
            return (new File(fileModelDir, "am").exists() || new File(fileModelDir, "conf").exists()) ? fileModelDir : hasNestedModel(fileModelDir);
        }
        return null;
    }

    private static File hasNestedModel(File file) {
        File[] fileArrListFiles = file.listFiles();
        if (fileArrListFiles == null) {
            return null;
        }
        for (File file2 : fileArrListFiles) {
            if (file2.isDirectory() && (new File(file2, "am").exists() || new File(file2, "conf").exists())) {
                return file2;
            }
        }
        return null;
    }

    public static String preferredLang() {
        String string = IosgramConfig.prefs().getString("voice_speech_lang", IosgramWsProxy.MODE_AUTO);
        if (LANG_EN.equals(string) || LANG_RU.equals(string)) {
            return string;
        }
        return IosgramConfig.isRussian() ? LANG_RU : LANG_EN;
    }

    public static void setPreferredLang(String str) {
        IosgramConfig.prefs().edit().putString("voice_speech_lang", str).apply();
    }

    public static long installedSizeBytes() {
        return dirSize(modelsRoot());
    }

    private static long dirSize(File file) {
        long jDirSize = 0;
        if (file != null && file.exists()) {
            if (file.isFile()) {
                return file.length();
            }
            File[] fileArrListFiles = file.listFiles();
            if (fileArrListFiles != null) {
                for (File file2 : fileArrListFiles) {
                    jDirSize += dirSize(file2);
                }
            }
        }
        return jDirSize;
    }

    public static synchronized void trimMemory() {
        if (cachedModel != null) {
            if (activeTranscriptions > 0) {
                pendingCloseModel = true;
                return;
            }
            closeCachedModelLocked();
        }
    }

    private static void closeCachedModelLocked() {
        pendingCloseModel = false;
        if (cachedModel != null) {
            try {
                cachedModel.close();
            } catch (Throwable unused) {
            }
            cachedModel = null;
            loadedLang = null;
        }
    }

    public static synchronized void clearModels() {
        if (cachedModel != null) {
            if (activeTranscriptions > 0) {
                pendingCloseModel = true;
            } else {
                closeCachedModelLocked();
            }
        }
        deleteRec(modelsRoot());
    }

    private static void deleteRec(File file) {
        File[] fileArrListFiles;
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory() && (fileArrListFiles = file.listFiles()) != null) {
            for (File file2 : fileArrListFiles) {
                deleteRec(file2);
            }
        }
        file.delete();
    }

    public static void transcribeMessage(final MessageObject messageObject, final Utilities.Callback<String> callback) {
        if (messageObject == null || messageObject.messageOwner == null) {
            callback.run("");
            return;
        }
        String strPreferredLang = preferredLang();
        if (!isModelInstalled(strPreferredLang)) {
            String str = LANG_RU;
            if (LANG_RU.equals(strPreferredLang)) {
                str = LANG_EN;
            }
            if (!isModelInstalled(str)) {
                final String strPreferredLangFinal = strPreferredLang;
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda14
                    @Override // java.lang.Runnable
                    public final void run() {
                        String str2 = strPreferredLangFinal;
                        IosgramVoiceSpeech.promptDownloadAndRun(str2, new Utilities.Callback() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda2
                            public final void run(Object obj) {
                                IosgramVoiceSpeech.lambda_transcribeMessage_0(messageObject, str2, callback, (Boolean) obj);
                            }
                        });
                    }
                });
                return;
            }
            strPreferredLang = str;
        }
        runRecognitionAsync(messageObject, strPreferredLang, callback);
    }

    /** Transcribes an arbitrary local audio/video file (used by the built-in iOSgram assistant). */
    public static void transcribeFile(final File file, final Utilities.Callback<String> callback) {
        if (callback == null) {
            return;
        }
        if (file == null || !file.exists() || file.length() <= 0) {
            AndroidUtilities.runOnUIThread(() -> callback.run(""));
            return;
        }
        String lang = preferredLang();
        if (!isModelInstalled(lang)) {
            final String alt = LANG_RU.equals(lang) ? LANG_EN : LANG_RU;
            if (!isModelInstalled(alt)) {
                final String reqLang = lang;
                AndroidUtilities.runOnUIThread(() -> promptDownloadAndRun(reqLang, ok -> {
                    if (Boolean.TRUE.equals(ok)) {
                        runFileRecognitionAsync(file, reqLang, callback);
                    } else {
                        callback.run("");
                    }
                }));
                return;
            }
            lang = alt;
        }
        runFileRecognitionAsync(file, lang, callback);
    }

    private static void runFileRecognitionAsync(final File file, final String lang, final Utilities.Callback<String> callback) {
        QUEUE.postRunnable(() -> {
            String result = "";
            Model model = null;
            try {
                model = acquireModel(lang);
                if (model != null) {
                    final String decoded = decodeAndRecognize(null, file, model);
                    if (decoded != null) {
                        result = decoded.trim();
                    }
                }
            } catch (Throwable th) {
                FileLog.e(th);
            } finally {
                if (model != null) {
                    releaseModel();
                }
            }
            final String out = result;
            AndroidUtilities.runOnUIThread(() -> callback.run(out));
        });
    }

    static void lambda_transcribeMessage_0(MessageObject messageObject, String str, Utilities.Callback callback, Boolean bool) {
        if (bool.booleanValue()) {
            runRecognitionAsync(messageObject, str, callback);
        } else {
            callback.run((Object) null);
        }
    }

        public static void promptDownloadAndRun(final String str, final Utilities.Callback<Boolean> callback) {
        final LaunchActivity launchActivity = LaunchActivity.instance;
        if (launchActivity == null || launchActivity.isFinishing()) {
            callback.run(Boolean.FALSE);
            return;
        }
        String str2 = LANG_EN.equals(str) ? "English (~40 MB)" : "Русский (~45 МБ)";
        new AlertDialog.Builder(launchActivity).setTitle(IosgramConfig.t("Офлайн-расшифровка речи", "Offline Voice Transcription")).setMessage(IosgramConfig.t("Для локальной расшифровки голосовых и кружков без интернета и без Telegram Premium скачайте компактную акустическую модель Vosk (" + str2 + "). Модель загружается один раз и хранится на устройстве.", "Download the compact Vosk speech model (" + str2 + ") once to transcribe voice & video notes 100% offline on your device without Telegram Premium.")).setPositiveButton(IosgramConfig.t("Скачать", "Download"), new AlertDialog.OnButtonClickListener() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda12
            public final void onClick(AlertDialog alertDialog, int i) {
                IosgramVoiceSpeech.downloadModelWithDialog(launchActivity, str, callback);
            }
        }).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), new AlertDialog.OnButtonClickListener() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda13
            public final void onClick(AlertDialog alertDialog, int i) {
                callback.run(Boolean.FALSE);
            }
        }).show();
    }

    public static void downloadModelWithDialog(Context context, final String str, final Utilities.Callback<Boolean> callback) {
        final AtomicBoolean atomicBoolean = new AtomicBoolean(false);
        final AlertDialog alertDialog = new AlertDialog(context, 2);
        alertDialog.setTitle(IosgramConfig.t("Загрузка модели речи…", "Downloading Speech Model…"));
        alertDialog.setMessage(LANG_EN.equals(str) ? "Vosk Small English (~40 MB)" : "Vosk Small Русский (~45 МБ)");
        alertDialog.setCanCancel(true);
        alertDialog.setOnCancelListener(new DialogInterface.OnCancelListener() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda0
            @Override // android.content.DialogInterface.OnCancelListener
            public final void onCancel(DialogInterface dialogInterface) {
                atomicBoolean.set(true);
            }
        });
        alertDialog.show();
        Utilities.globalQueue.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                IosgramVoiceSpeech.lambda_downloadModelWithDialog_8(str, atomicBoolean, alertDialog, callback);
            }
        });
    }

    static void lambda_downloadModelWithDialog_8(final String str, final AtomicBoolean atomicBoolean, final AlertDialog alertDialog, final Utilities.Callback callback) {
        final boolean zDownloadAndExtractModel = downloadAndExtractModel(str, atomicBoolean, new Utilities.Callback() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda15
            public final void run(Object obj) {
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda9
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramVoiceSpeech.lambda_downloadModelWithDialog_5(atomicBoolean, alertDialog, str, (Integer) obj);
                    }
                });
            }
        });
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda16
            @Override // java.lang.Runnable
            public final void run() {
                IosgramVoiceSpeech.lambda_downloadModelWithDialog_7(alertDialog, callback, zDownloadAndExtractModel, atomicBoolean);
            }
        });
    }

    static void lambda_downloadModelWithDialog_5(AtomicBoolean atomicBoolean, AlertDialog alertDialog, String str, Integer num) {
        if (atomicBoolean.get()) {
            return;
        }
        alertDialog.setMessage((LANG_EN.equals(str) ? "English: " : "Русский: ") + num + "%");
    }

    static void lambda_downloadModelWithDialog_7(AlertDialog alertDialog, Utilities.Callback callback, boolean z, AtomicBoolean atomicBoolean) {
        try {
            alertDialog.dismiss();
        } catch (Throwable unused) {
        }
        if (callback != null) {
            callback.run(Boolean.valueOf(z && !atomicBoolean.get()));
        }
    }

    private static long parseContentLength(HttpURLConnection conn, long fallback) {
        try {
            final String h = conn.getHeaderField("Content-Length");
            if (h != null && !h.trim().isEmpty()) {
                final long v = Long.parseLong(h.trim());
                if (v > 0L) return v;
            }
        } catch (Throwable ignore) {
        }
        return fallback;
    }

    private static String toHexLower(byte[] bytes) {
        final char[] hex = "0123456789abcdef".toCharArray();
        final char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            final int v = bytes[i] & 0xFF;
            out[i * 2] = hex[v >>> 4];
            out[i * 2 + 1] = hex[v & 0x0F];
        }
        return new String(out);
    }

    private static boolean downloadAndExtractModel(String lang, AtomicBoolean cancelled, Utilities.Callback<Integer> onPct) {
        final boolean isEn = LANG_EN.equals(lang);
        final String url = isEn ? URL_EN : URL_RU;
        final String expectedSha = isEn ? SHA256_EN : SHA256_RU;
        final long expectedSize = isEn ? EXPECTED_SIZE_EN : EXPECTED_SIZE_RU;
        final File root = modelsRoot();
        final long requiredSpace = Math.max(180L * 1024L * 1024L, expectedSize * 3L);
        if (root.getUsableSpace() > 0L && root.getUsableSpace() < requiredSpace) {
            FileLog.e("IosgramVoiceSpeech: insufficient free space for model " + lang
                + " (need " + requiredSpace + ", usable " + root.getUsableSpace() + ")");
            return false;
        }
        final File zipTmp = new File(root, lang + "_download.zip.tmp");
        final File targetDir = modelDir(lang);
        HttpURLConnection conn = null;
        try {
            conn = IosgramHttp.open(url, 15_000, 30_000);
            conn.setInstanceFollowRedirects(true);
            if (conn.getResponseCode() != 200) return false;
            final long total = parseContentLength(conn, expectedSize);
            final MessageDigest sha = MessageDigest.getInstance("SHA-256");
            long readBytes = 0;
            int lastPct = -1;
            try (InputStream in = new BufferedInputStream(conn.getInputStream());
                 FileOutputStream out = new FileOutputStream(zipTmp)) {
                final byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (cancelled.get()) {
                        zipTmp.delete();
                        return false;
                    }
                    out.write(buf, 0, n);
                    sha.update(buf, 0, n);
                    readBytes += n;
                    if (total > 0) {
                        final int pct = (int) Math.min(99, (readBytes * 100L) / total);
                        if (pct != lastPct) {
                            lastPct = pct;
                            if (onPct != null) onPct.run(pct);
                        }
                    }
                }
            }
            final String actualSha = toHexLower(sha.digest());
            if (readBytes <= 0L || !expectedSha.equalsIgnoreCase(actualSha)) {
                FileLog.e("IosgramVoiceSpeech: SHA-256 mismatch for " + lang
                    + " (expected " + expectedSha + ", got " + actualSha + ", bytes=" + readBytes + ")");
                zipTmp.delete();
                return false;
            }
            deleteRec(targetDir);
            targetDir.mkdirs();
            final String canonicalBase = targetDir.getCanonicalPath() + File.separator;
            final long maxExtractedBytes = 250L * 1024L * 1024L;
            long extractedBytes = 0L;
            try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(zipTmp)))) {
                ZipEntry entry;
                final byte[] buf = new byte[16 * 1024];
                while ((entry = zis.getNextEntry()) != null) {
                    if (cancelled.get()) {
                        deleteRec(targetDir);
                        return false;
                    }
                    final File outFile = new File(targetDir, entry.getName());
                    final String canonicalOut = outFile.getCanonicalPath();
                    if (!canonicalOut.startsWith(canonicalBase)) {
                        throw new SecurityException("Zip-Slip blocked: " + entry.getName());
                    }
                    if (entry.isDirectory()) {
                        outFile.mkdirs();
                    } else {
                        if (outFile.getParentFile() != null) outFile.getParentFile().mkdirs();
                        try (FileOutputStream fos = new FileOutputStream(outFile)) {
                            int len;
                            while ((len = zis.read(buf)) > 0) {
                                extractedBytes += len;
                                if (extractedBytes > maxExtractedBytes) {
                                    throw new SecurityException("Vosk archive exceeded max extracted size");
                                }
                                fos.write(buf, 0, len);
                            }
                        }
                    }
                    zis.closeEntry();
                }
            }
            zipTmp.delete();
            return isModelInstalled(lang);
        } catch (Throwable e) {
            FileLog.e(e);
            zipTmp.delete();
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void runRecognitionAsync(final MessageObject messageObject, final String str, final Utilities.Callback<String> callback) {
        QUEUE.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda10
            @Override // java.lang.Runnable
            public final void run() {
                IosgramVoiceSpeech.lambda_runRecognitionAsync_10(messageObject, str, callback);
            }
        });
    }

    static void lambda_runRecognitionAsync_10(MessageObject messageObject, String str, final Utilities.Callback callback) {
        String strDecodeAndRecognize = null;
        Model orLoadModel = null;
        String strTrim = "";
        try {
            File fileEnsureMediaFileDownloaded = ensureMediaFileDownloaded(messageObject);
            if (fileEnsureMediaFileDownloaded == null || !fileEnsureMediaFileDownloaded.exists() || (orLoadModel = acquireModel(str)) == null) {
                strDecodeAndRecognize = "";
            } else {
                strDecodeAndRecognize = decodeAndRecognize(messageObject, fileEnsureMediaFileDownloaded, orLoadModel);
            }
        } catch (Throwable th) {
            FileLog.e(th);
        } finally {
            if (orLoadModel != null) {
                releaseModel();
            }
        }
        if (strDecodeAndRecognize != null) {
            strTrim = strDecodeAndRecognize.trim();
        }
        final String strTrimFinal = strTrim;
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda8
            @Override // java.lang.Runnable
            public final void run() {
                callback.run(strTrimFinal);
            }
        });
    }

    private static synchronized Model acquireModel(String str) throws Exception {
        Model m = getOrLoadModel(str);
        if (m != null) {
            activeTranscriptions++;
        }
        return m;
    }

    private static synchronized void releaseModel() {
        if (activeTranscriptions > 0) {
            activeTranscriptions--;
        }
        if (activeTranscriptions == 0 && pendingCloseModel) {
            closeCachedModelLocked();
        }
    }

    private static synchronized Model getOrLoadModel(String str) throws Exception {
        if (cachedModel != null && str.equals(loadedLang)) {
            return cachedModel;
        }
        File fileResolveActualModelPath = resolveActualModelPath(str);
        if (fileResolveActualModelPath == null) {
            return null;
        }
        if (cachedModel != null) {
            try {
                cachedModel.close();
            } catch (Throwable unused) {
            }
            cachedModel = null;
        }
        cachedModel = new Model(fileResolveActualModelPath.getAbsolutePath());
        loadedLang = str;
        return cachedModel;
    }

    private static File ensureMediaFileDownloaded(final MessageObject messageObject) {
        Runnable runnable;
        final int i = messageObject.currentAccount;
        if (!TextUtils.isEmpty(messageObject.messageOwner.attachPath)) {
            File file = new File(messageObject.messageOwner.attachPath);
            if (file.exists() && file.length() > 0) {
                return file;
            }
        }
        File pathToMessage = FileLoader.getInstance(i).getPathToMessage(messageObject.messageOwner);
        if (pathToMessage != null && pathToMessage.exists() && pathToMessage.length() > 0) {
            return pathToMessage;
        }
        final TLRPC.Document document = messageObject.getDocument();
        if (document == null) {
            return null;
        }
        final String attachFileName = FileLoader.getAttachFileName(document);
        final CountDownLatch countDownLatch = new CountDownLatch(1);
        final NotificationCenter.NotificationCenterDelegate notificationCenterDelegate = new NotificationCenter.NotificationCenterDelegate() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda3
            public final void didReceivedNotification(int i2, int i3, Object[] objArr) {
                IosgramVoiceSpeech.lambda_ensureMediaFileDownloaded_11(attachFileName, countDownLatch, i2, i3, objArr);
            }
        };
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                IosgramVoiceSpeech.lambda_ensureMediaFileDownloaded_12(i, notificationCenterDelegate, document, messageObject);
            }
        });
        try {
            countDownLatch.await(25L, TimeUnit.SECONDS);
            runnable = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda5
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramVoiceSpeech.lambda_ensureMediaFileDownloaded_13(i, notificationCenterDelegate);
                }
            };
        } catch (InterruptedException unused) {
            runnable = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda5
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramVoiceSpeech.lambda_ensureMediaFileDownloaded_13(i, notificationCenterDelegate);
                }
            };
        } catch (Throwable th) {
            AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda5
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramVoiceSpeech.lambda_ensureMediaFileDownloaded_13(i, notificationCenterDelegate);
                }
            });
            throw th;
        }
        AndroidUtilities.runOnUIThread(runnable);
        File pathToMessage2 = FileLoader.getInstance(i).getPathToMessage(messageObject.messageOwner);
        if (pathToMessage2 == null || !pathToMessage2.exists() || pathToMessage2.length() <= 0) {
            return null;
        }
        return pathToMessage2;
    }

    static void lambda_ensureMediaFileDownloaded_11(String str, CountDownLatch countDownLatch, int i, int i2, Object[] objArr) {
        if (objArr.length <= 0 || !str.equals(objArr[0])) {
            return;
        }
        countDownLatch.countDown();
    }

    static void lambda_ensureMediaFileDownloaded_12(int i, NotificationCenter.NotificationCenterDelegate notificationCenterDelegate, TLRPC.Document document, MessageObject messageObject) {
        NotificationCenter.getInstance(i).addObserver(notificationCenterDelegate, NotificationCenter.fileLoaded);
        NotificationCenter.getInstance(i).addObserver(notificationCenterDelegate, NotificationCenter.fileLoadFailed);
        FileLoader.getInstance(i).loadFile(document, messageObject, 3, 0);
    }

    static void lambda_ensureMediaFileDownloaded_13(int i, NotificationCenter.NotificationCenterDelegate notificationCenterDelegate) {
        NotificationCenter.getInstance(i).removeObserver(notificationCenterDelegate, NotificationCenter.fileLoaded);
        NotificationCenter.getInstance(i).removeObserver(notificationCenterDelegate, NotificationCenter.fileLoadFailed);
    }

    // 33e: clean rewrite (jadx mangled the try/finally); same logic as 32d plus Vosk word timings
    private static String decodeAndRecognize(MessageObject messageObject, File file, Model model) throws Exception {
        final MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        try (Recognizer recognizer = new Recognizer(model, 16000.0f)) {
            recognizer.setWords(true);
            extractor.setDataSource(file.getAbsolutePath());
            int audioTrack = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                final MediaFormat f = extractor.getTrackFormat(i);
                final String mime = f.getString("mime");
                if (mime != null && mime.startsWith("audio/")) {
                    audioTrack = i;
                    format = f;
                    break;
                }
            }
            if (audioTrack < 0 || format == null) return "";
            extractor.selectTrack(audioTrack);
            final String mime = format.getString("mime");
            int srcRate = format.containsKey("sample-rate") ? format.getInteger("sample-rate") : 48000;
            int srcChannels = format.containsKey("channel-count") ? format.getInteger("channel-count") : 1;

            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();

            final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            boolean outputDone = false;
            final StringBuilder fullText = new StringBuilder();
            final ArrayList<WordTiming> words = new ArrayList<>();

            while (!outputDone) {
                if (!inputDone) {
                    final int inIdx = codec.dequeueInputBuffer(10_000);
                    if (inIdx >= 0) {
                        final ByteBuffer inBuf = codec.getInputBuffer(inIdx);
                        if (inBuf != null) {
                            final int sampleSize = extractor.readSampleData(inBuf, 0);
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                inputDone = true;
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.getSampleTime(), 0);
                                extractor.advance();
                            }
                        }
                    }
                }
                final int outIdx = codec.dequeueOutputBuffer(info, 10_000);
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    final MediaFormat outFmt = codec.getOutputFormat();
                    if (outFmt.containsKey("sample-rate")) srcRate = outFmt.getInteger("sample-rate");
                    if (outFmt.containsKey("channel-count")) srcChannels = Math.max(1, outFmt.getInteger("channel-count"));
                } else if (outIdx >= 0) {
                    final ByteBuffer outBuf = codec.getOutputBuffer(outIdx);
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset);
                        outBuf.limit(info.offset + info.size);
                        final byte[] pcm16k = resampleTo16kMonoBytes(outBuf, srcRate, srcChannels);
                        if (pcm16k.length > 0 && recognizer.acceptWaveForm(pcm16k, pcm16k.length)) {
                            appendVoskJsonText(fullText, words, recognizer.getResult());
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                }
            }
            appendVoskJsonText(fullText, words, recognizer.getFinalResult());
            savePhraseTimingsFromWords(messageObject, words);
            final String out = fullText.toString().trim();
            if (out.length() > 1) {
                return Character.toUpperCase(out.charAt(0)) + out.substring(1);
            }
            return out;
        } finally {
            if (codec != null) {
                try { codec.stop(); } catch (Throwable ignore) {}
                try { codec.release(); } catch (Throwable ignore) {}
            }
            try { extractor.release(); } catch (Throwable ignore) {}
        }
    }

    private static byte[] resampleTo16kMonoBytes(ByteBuffer byteBuffer, int i, int i2) {
        ShortBuffer shortBufferAsShortBuffer = byteBuffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        int iRemaining = shortBufferAsShortBuffer.remaining() / Math.max(1, i2);
        if (iRemaining <= 0) {
            return new byte[0];
        }
        short[] sArr = new short[iRemaining];
        for (int i3 = 0; i3 < iRemaining; i3++) {
            int i4 = 0;
            for (int i5 = 0; i5 < i2; i5++) {
                i4 += shortBufferAsShortBuffer.get((i3 * i2) + i5);
            }
            sArr[i3] = (short) (i4 / i2);
        }
        int iMax = Math.max(1, (int) ((((long) iRemaining) * 16000) / ((long) Math.max(1, i))));
        byte[] bArr = new byte[iMax << 1];
        double d = ((double) iRemaining) / ((double) iMax);
        for (int i6 = 0; i6 < iMax; i6++) {
            double d2 = ((double) i6) * d;
            int i7 = iRemaining - 1;
            int iMin = Math.min(i7, (int) d2);
            double d3 = d2 - ((double) iMin);
            short sRound = (short) Math.round((((double) sArr[iMin]) * (1.0d - d3)) + (((double) sArr[Math.min(i7, iMin + 1)]) * d3));
            int i8 = i6 << 1;
            bArr[i8] = (byte) (sRound & 255);
            bArr[i8 + 1] = (byte) ((sRound >> 8) & 0xFF);
        }
        return bArr;
    }

    private static final class WordTiming {
        final double end;
        final double start;
        final String word;

        WordTiming(double d, double d2, String str) {
            this.start = d;
            this.end = d2;
            this.word = str;
        }
    }

    private static String msgKey(MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return "";
        }
        return messageObject.getDialogId() + "_" + messageObject.getId();
    }

    public static boolean defaultShowTimecodes() {
        return IosgramConfig.prefs().getBoolean("voice_speech_timecodes_default", false);
    }

    public static void setDefaultShowTimecodes(boolean z) {
        IosgramConfig.prefs().edit().putBoolean("voice_speech_timecodes_default", z).apply();
    }

    public static boolean isTimecodesShown(MessageObject messageObject) {
        String strMsgKey = msgKey(messageObject);
        if (strMsgKey.isEmpty()) {
            return false;
        }
        Set<String> set = OPEN_TIMECODE_MSGS;
        if (set.contains(strMsgKey)) {
            return true;
        }
        if (set.contains("!" + strMsgKey)) {
            return false;
        }
        return defaultShowTimecodes();
    }

    public static void toggleTimecodes(MessageObject messageObject) {
        String strMsgKey = msgKey(messageObject);
        if (strMsgKey.isEmpty()) {
            return;
        }
        boolean zIsTimecodesShown = isTimecodesShown(messageObject);
        Set<String> set = OPEN_TIMECODE_MSGS;
        set.remove(strMsgKey);
        set.remove("!" + strMsgKey);
        if (zIsTimecodesShown) {
            strMsgKey = "!" + strMsgKey;
        }
        set.add(strMsgKey);
    }

    private static void appendVoskJsonText(StringBuilder sb, ArrayList<WordTiming> arrayList, String str) {
        if (TextUtils.isEmpty(str)) {
            return;
        }
        try {
            JSONObject jSONObject = new JSONObject(str);
            JSONArray jSONArrayOptJSONArray = jSONObject.optJSONArray("result");
            if (jSONArrayOptJSONArray != null) {
                for (int i = 0; i < jSONArrayOptJSONArray.length(); i++) {
                    JSONObject jSONObjectOptJSONObject = jSONArrayOptJSONArray.optJSONObject(i);
                    if (jSONObjectOptJSONObject != null) {
                        String strTrim = jSONObjectOptJSONObject.optString("word", "").trim();
                        if (!strTrim.isEmpty()) {
                            arrayList.add(new WordTiming(jSONObjectOptJSONObject.optDouble("start", 0.0d), jSONObjectOptJSONObject.optDouble("end", 0.0d), strTrim));
                        }
                    }
                }
            }
            String strTrim2 = jSONObject.optString("text", "").trim();
            if (strTrim2.isEmpty()) {
                return;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(strTrim2);
        } catch (Throwable unused) {
        }
    }

    private static void savePhraseTimingsFromWords(MessageObject messageObject, ArrayList<WordTiming> arrayList) {
        if (messageObject == null || arrayList == null || arrayList.isEmpty()) {
            return;
        }
        try {
            JSONArray jSONArray = new JSONArray();
            double d = arrayList.get(0).start;
            double d2 = arrayList.get(0).end;
            StringBuilder sb = new StringBuilder();
            int i = 0;
            for (int i2 = 0; i2 < arrayList.size(); i2++) {
                WordTiming wordTiming = arrayList.get(i2);
                double d3 = wordTiming.start - d2;
                if (i > 0 && (d3 >= 0.58d || (i >= 9 && wordTiming.start - d >= 4.2d))) {
                    JSONObject jSONObject = new JSONObject();
                    jSONObject.put(IosgramChatMenu.KIND_SETTING, Math.max(0, (int) Math.floor(d)));
                    String strTrim = sb.toString().trim();
                    if (strTrim.length() > 1) {
                        strTrim = Character.toUpperCase(strTrim.charAt(0)) + strTrim.substring(1);
                    }
                    jSONObject.put(IosgramChatMenu.KIND_TAB, strTrim);
                    jSONArray.put(jSONObject);
                    sb.setLength(0);
                    d = wordTiming.start;
                    i = 0;
                }
                if (sb.length() > 0) {
                    sb.append(' ');
                }
                sb.append(wordTiming.word);
                d2 = wordTiming.end;
                i++;
            }
            if (sb.length() > 0) {
                JSONObject jSONObject2 = new JSONObject();
                jSONObject2.put(IosgramChatMenu.KIND_SETTING, Math.max(0, (int) Math.floor(d)));
                String strTrim2 = sb.toString().trim();
                if (strTrim2.length() > 1) {
                    strTrim2 = Character.toUpperCase(strTrim2.charAt(0)) + strTrim2.substring(1);
                }
                jSONObject2.put(IosgramChatMenu.KIND_TAB, strTrim2);
                jSONArray.put(jSONObject2);
            }
            IosgramConfig.prefs().edit().putString("vt_segs_" + msgKey(messageObject), jSONArray.toString()).apply();
        } catch (Throwable unused) {
        }
    }

    public static CharSequence formatWithClickableTimecodes(final MessageObject messageObject, CharSequence charSequence) {
        if (messageObject != null && !TextUtils.isEmpty(charSequence)) {
            SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder();
            try {
                String string = IosgramConfig.prefs().getString("vt_segs_" + msgKey(messageObject), null);
                JSONArray jSONArray = TextUtils.isEmpty(string) ? null : new JSONArray(string);
                if (jSONArray == null || jSONArray.length() == 0) {
                    jSONArray = buildProportionalPhrases(charSequence.toString(), Math.max(1.0d, messageObject.getDuration()));
                }
                for (int i = 0; i < jSONArray.length(); i++) {
                    JSONObject jSONObjectOptJSONObject = jSONArray.optJSONObject(i);
                    if (jSONObjectOptJSONObject != null) {
                        final int iMax = Math.max(0, jSONObjectOptJSONObject.optInt(IosgramChatMenu.KIND_SETTING, 0));
                        String strTrim = jSONObjectOptJSONObject.optString(IosgramChatMenu.KIND_TAB, "").trim();
                        if (!strTrim.isEmpty()) {
                            if (spannableStringBuilder.length() > 0) {
                                spannableStringBuilder.append('\n');
                            }
                            String str = String.format(Locale.US, "%d:%02d", Integer.valueOf(iMax / 60), Integer.valueOf(iMax % 60));
                            int length = spannableStringBuilder.length();
                            spannableStringBuilder.append((CharSequence) str);
                            spannableStringBuilder.setSpan(new ClickableSpan() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech.1
                                @Override // android.text.style.ClickableSpan
                                public void onClick(View view) {
                                    try {
                                        view.performHapticFeedback(3);
                                    } catch (Throwable unused) {
                                    }
                                    IosgramVoiceSpeech.seekAndPlay(messageObject, iMax);
                                }

                                @Override // android.text.style.ClickableSpan, android.text.style.CharacterStyle
                                public void updateDrawState(TextPaint textPaint) {
                                    textPaint.setColor(IosColors.accent());
                                    textPaint.setUnderlineText(false);
                                    IosFonts.paintSetTypeface(textPaint, IosFonts.semibold());
                                }
                            }, length, spannableStringBuilder.length(), 33);
                            spannableStringBuilder.append((CharSequence) "  ").append((CharSequence) strTrim);
                        }
                    }
                }
                if (spannableStringBuilder.length() > 0) {
                    return spannableStringBuilder;
                }
            } catch (Throwable unused) {
            }
        }
        return charSequence;
    }

    private static JSONArray buildProportionalPhrases(String str, double d) {
        JSONArray jSONArray = new JSONArray();
        String[] strArrSplit = str.trim().split("\\s+");
        if (strArrSplit.length != 0) {
            int length = strArrSplit.length;
            StringBuilder sb = new StringBuilder();
            int i = 0;
            int i2 = 0;
            for (int i3 = 0; i3 < length; i3++) {
                if (sb.length() > 0) {
                    sb.append(' ');
                }
                String str2 = strArrSplit[i3];
                sb.append(str2);
                i++;
                if (((str2.endsWith(".") || str2.endsWith("!") || str2.endsWith("?") || str2.endsWith(";")) && i >= 4) || i >= 10 || i3 == length - 1) {
                    try {
                        JSONObject jSONObject = new JSONObject();
                        jSONObject.put(IosgramChatMenu.KIND_SETTING, Math.max(0, (int) Math.floor((((double) i2) / ((double) Math.max(1, length))) * Math.max(1.0d, d - 0.5d))));
                        jSONObject.put(IosgramChatMenu.KIND_TAB, sb.toString().trim());
                        jSONArray.put(jSONObject);
                    } catch (Throwable unused) {
                    }
                    sb.setLength(0);
                    i2 = i3 + 1;
                    i = 0;
                }
            }
        }
        return jSONArray;
    }

    public static void seekAndPlay(final MessageObject messageObject, int i) {
        if (messageObject != null) {
            final MediaController mediaController = MediaController.getInstance();
            final float fMax = (float) Math.max(0.0d, Math.min(0.99d, ((double) i) / Math.max(1.0d, messageObject.getDuration())));
            if (!mediaController.isPlayingMessage(messageObject)) {
                messageObject.audioProgress = fMax;
                messageObject.audioProgressSec = i;
                mediaController.playMessage(messageObject);
                final Runnable retrySeek = () -> {
                    if (mediaController.isPlayingMessage(messageObject)) {
                        mediaController.seekToProgress(messageObject, fMax);
                    }
                };
                AndroidUtilities.runOnUIThread(retrySeek, 120L);
                AndroidUtilities.runOnUIThread(retrySeek, 320L);
                return;
            }
            mediaController.seekToProgress(messageObject, fMax);
            if (mediaController.isMessagePaused()) {
                mediaController.playMessage(messageObject);
                AndroidUtilities.runOnUIThread(() -> {
                    if (mediaController.isPlayingMessage(messageObject)) {
                        mediaController.seekToProgress(messageObject, fMax);
                    }
                }, 120L);
            }
        }
    }

    public static void showSettingsSheet(final Context context, final Runnable runnable) {
        String strT;
        if (context == null) {
            return;
        }
        final boolean zIsModelInstalled = isModelInstalled(LANG_RU);
        final boolean zIsModelInstalled2 = isModelInstalled(LANG_EN);
        String str = String.format(Locale.US, "%.1f MB", Double.valueOf(installedSizeBytes() / 1048576.0d));
        final String string = IosgramConfig.prefs().getString("voice_speech_lang", IosgramWsProxy.MODE_AUTO);
        CharSequence[] charSequenceArr = new CharSequence[6];
        charSequenceArr[0] = (IosgramConfig.offlineVoiceSpeechEnabled() ? "✓ " : "") + IosgramConfig.t("Офлайн-расшифровка ГС и кружков включена", "Offline Voice/Video STT Enabled");
        StringBuilder sb = new StringBuilder();
        sb.append(IosgramConfig.t("Язык распознавания: ", "Recognition Language: "));
        if (LANG_RU.equals(string)) {
            strT = "Русский";
        } else {
            strT = LANG_EN.equals(string) ? "English" : IosgramConfig.t("Авто", "Auto");
        }
        sb.append(strT);
        charSequenceArr[1] = sb.toString();
        charSequenceArr[2] = (zIsModelInstalled ? "✓ " : "⬇ ") + IosgramConfig.t("Модель Русский (~45 МБ)", "Russian Model (~45 MB)");
        charSequenceArr[3] = (zIsModelInstalled2 ? "✓ " : "⬇ ") + IosgramConfig.t("Модель English (~40 МБ)", "English Model (~40 MB)");
        charSequenceArr[4] = (defaultShowTimecodes() ? "✓ " : "") + IosgramConfig.t("Показывать таймкоды фраз по умолчанию", "Show Phrase Timecodes by Default");
        charSequenceArr[5] = IosgramConfig.t("Очистить скачанные модели (", "Clear Downloaded Models (") + str + ")";
        new AlertDialog.Builder(context).setTitle(IosgramConfig.t("Офлайн-расшифровка речи (Vosk)", "Offline Speech-to-Text (Vosk)")).setItems(charSequenceArr, new DialogInterface.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda17
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                IosgramVoiceSpeech.lambda_showSettingsSheet_17(runnable, string, zIsModelInstalled, context, zIsModelInstalled2, dialogInterface, i);
            }
        }).show();
    }

    static void lambda_showSettingsSheet_17(final Runnable runnable, String str, boolean z, Context context, boolean z2, DialogInterface dialogInterface, int i) {
        if (i != 0) {
            String str2 = LANG_EN;
            if (i == 1) {
                if (IosgramWsProxy.MODE_AUTO.equals(str)) {
                    str2 = LANG_RU;
                } else if (!LANG_RU.equals(str)) {
                    str2 = IosgramWsProxy.MODE_AUTO;
                }
                setPreferredLang(str2);
                if (runnable != null) {
                    runnable.run();
                    return;
                }
                return;
            }
            if (i == 2) {
                if (z) {
                    return;
                }
                downloadModelWithDialog(context, LANG_RU, new Utilities.Callback() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda6
                    public final void run(Object obj) {
                        IosgramVoiceSpeech.lambda_showSettingsSheet_15(runnable, (Boolean) obj);
                    }
                });
                return;
            }
            if (i == 3) {
                if (z2) {
                    return;
                }
                downloadModelWithDialog(context, LANG_EN, new Utilities.Callback() { // from class: org.telegram.ui.iosgram.IosgramVoiceSpeech$$ExternalSyntheticLambda7
                    public final void run(Object obj) {
                        IosgramVoiceSpeech.lambda_showSettingsSheet_16(runnable, (Boolean) obj);
                    }
                });
                return;
            } else {
                if (i == 4) {
                    setDefaultShowTimecodes(!defaultShowTimecodes());
                    if (runnable != null) {
                        runnable.run();
                        return;
                    }
                    return;
                }
                if (i == 5) {
                    clearModels();
                    if (runnable != null) {
                        runnable.run();
                        return;
                    }
                    return;
                }
                return;
            }
        }
        IosgramConfig.setOfflineVoiceSpeechEnabled(!IosgramConfig.offlineVoiceSpeechEnabled());
        if (runnable != null) {
            runnable.run();
        }
    }

    static void lambda_showSettingsSheet_15(Runnable runnable, Boolean bool) {
        if (runnable != null) {
            runnable.run();
        }
    }

    static void lambda_showSettingsSheet_16(Runnable runnable, Boolean bool) {
        if (runnable != null) {
            runnable.run();
        }
    }
}
