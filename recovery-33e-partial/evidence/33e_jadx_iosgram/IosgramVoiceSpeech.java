package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import j$.util.concurrent.ConcurrentHashMap;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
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
import org.telegram.ui.PhotoViewer$$ExternalSyntheticApiModelOutline0;
import org.vosk.Model;
import org.vosk.Recognizer;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramVoiceSpeech {
    public static final String LANG_EN = "en";
    public static final String LANG_RU = "ru";
    private static final Set<String> OPEN_TIMECODE_MSGS = null;
    private static final DispatchQueue QUEUE = null;
    private static final String URL_EN = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip";
    private static final String URL_RU = "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip";
    private static volatile Model cachedModel;
    private static volatile String loadedLang;

    private static final class WordTiming {
        final double end;
        final double start;
        final String word;

        WordTiming(double r1, double r3, String r5) {
            this.start = r1;
            this.end = r3;
            this.word = r5;
        }
    }

    static {
        QUEUE = new DispatchQueue("iosgramVoskSpeech");
        OPEN_TIMECODE_MSGS = Collections.newSetFromMap(new ConcurrentHashMap());
    }

    private IosgramVoiceSpeech() {
    }

    public static File modelsRoot() {
        File r0 = new File(ApplicationLoader.getFilesDirFixed(), "iosgram_vosk");
        if (r0.exists() == true) goto L5;
        r0.mkdirs();
    L5:
        return r0;
    }

    public static File modelDir(String r3) {
        File r1 = modelsRoot();
        String r2 = "en";
        if ("en".equals(r3) == true) goto L6;
        r2 = "ru";
    L6:
        return new File(r1, r2);
    }

    public static boolean isModelInstalled(String r2) {
        File r3 = modelDir(r2);
        if (r3.isDirectory() == true) goto L5;
        return false;
    L5:
        if (new File(r3, "am").exists() == false) goto L7;
        return true;
    L7:
        if (new File(r3, "conf").exists() == false) goto L9;
        return true;
    L9:
        if (hasNestedModel(r3) == null) goto L16;
        return true;
    L16:
        return false;
    }

    private static File resolveActualModelPath(String r2) {
        File r3 = modelDir(r2);
        if (r3.isDirectory() == true) goto L7;
        return null;
    L7:
        if (new File(r3, "am").exists() == false) goto L9;
        return r3;
    L9:
        if (new File(r3, "conf").exists() == false) goto L11;
        return r3;
    L11:
        return hasNestedModel(r3);
    }

    private static File hasNestedModel(File r6) {
        File[] r7 = r6.listFiles();
        if (r7 != null) goto L5;
        return null;
    L5:
        int r1 = r7.length;
        int r2 = 0;
    L6:
        if (r2 >= r1) goto L15;
        File r3 = r7[r2];
        if (r3.isDirectory() == false) goto L14;
        if (new File(r3, "am").exists() == true) goto L13;
        if (new File(r3, "conf").exists() == false) goto L14;
    L13:
        return r3;
    L14:
        r2 = r2 + 1;
        goto L6
    L15:
        return null;
    }

    public static String preferredLang() {
        String r0 = IosgramConfig.prefs().getString("voice_speech_lang", "auto");
        if ("en".equals(r0) == false) goto L5;
    L10:
        return r0;
    L5:
        if ("ru".equals(r0) == true) goto L10;
        if (IosgramConfig.isRussian() == false) goto L9;
        return "ru";
    L9:
        return "en";
    }

    public static void setPreferredLang(String r2) {
        IosgramConfig.prefs().edit().putString("voice_speech_lang", r2).apply();
    }

    public static long installedSizeBytes() {
        return dirSize(modelsRoot());
    }

    private static long dirSize(File r6) {
        long r0 = 0;
        if (r6 != null) goto L5;
    L15:
        return r0;
    L5:
        if (r6.exists() == false) goto L15;
        if (r6.isFile() == true) goto L9;
        File[] r7 = r6.listFiles();
        if (r7 == null) goto L15;
        int r2 = r7.length;
        int r3 = 0;
    L13:
        if (r3 >= r2) goto L15;
        r0 = r0 + dirSize(r7[r3]);
        r3 = r3 + 1;
        goto L13
    L9:
        return r6.length();
    }

    public static synchronized void clearModels() {
        monitor-enter(IosgramVoiceSpeech.class);
    L14:
        th = move-exception;
        throw th;
    L5:
        if (cachedModel != null) goto L17;
    L9:
        deleteRec(modelsRoot());     // Catch: Throwable -> L14
        monitor-exit(IosgramVoiceSpeech.class);
        return;
    L17:
        cachedModel.close();     // Catch: Throwable -> L16
    L8:
        cachedModel = null;     // Catch: Throwable -> L14
        loadedLang = null;     // Catch: Throwable -> L14
        goto L9
    }

    private static void deleteRec(File r4) {
        if (r4 != null) goto L4;
        return;
    L4:
        if (r4.exists() == true) goto L6;
        return;
    L6:
        if (r4.isDirectory() == false) goto L12;
        File[] r0 = r4.listFiles();
        if (r0 == null) goto L12;
        int r1 = r0.length;
        int r2 = 0;
    L10:
        if (r2 >= r1) goto L12;
        deleteRec(r0[r2]);
        r2 = r2 + 1;
    L12:
        r4.delete();
    }

    public static void transcribeMessage(final MessageObject r3, final Utilities.Callback<String> r4) {
        if (r3 != null) goto L4;
    L17:
        r4.run("");
        return;
    L4:
        if (r3.messageOwner == null) goto L17;
        final String r0 = preferredLang();
        if (isModelInstalled(r0) == true) goto L15;
        String r1 = "ru";
        if ("ru".equals(r0) == false) goto L11;
        r1 = "en";
    L11:
        if (isModelInstalled(r1) == false) goto L13;
        r0 = r1;
        goto L15
    L13:
        AndroidUtilities.runOnUIThread(new IosgramVoiceSpeech$$ExternalSyntheticLambda14(r0, r3, r4));
        return;
    L15:
        runRecognitionAsync(r3, r0, r4);
    }

    static /* synthetic */ void lambda$transcribeMessage$1(final String r1, final MessageObject r2, final Utilities.Callback r3) {
        promptDownloadAndRun(r1, new IosgramVoiceSpeech$$ExternalSyntheticLambda2(r2, r1, r3));
    }

    static /* synthetic */ void lambda$transcribeMessage$0(MessageObject r0, String r1, Utilities.Callback r2, Boolean r3) {
        if (r3.booleanValue() == false) goto L6;
        runRecognitionAsync(r0, r1, r2);
        return;
    L6:
        r2.run(null);
    }

    private static void promptDownloadAndRun(final String r6, final Utilities.Callback<Boolean> r7) {
        final LaunchActivity r0 = LaunchActivity.instance;
        if (r0 != null) goto L5;
    L12:
        r7.run(Boolean.FALSE);
        return;
    L5:
        if (r0.isFinishing() == true) goto L12;
        if ("en".equals(r6) == false) goto L9;
        String r1 = "English (~40 MB)";
    L10:
        new AlertDialog.Builder(r0).setTitle(IosgramConfig.t("Офлайн-расшифровка речи", "Offline Voice Transcription")).setMessage(IosgramConfig.t("Для локальной расшифровки голосовых и кружков без интернета и без Telegram Premium скачайте компактную акустическую модель Vosk (" + r1 + "). Модель загружается один раз и хранится на устройстве.", "Download the compact Vosk speech model (" + r1 + ") once to transcribe voice & video notes 100% offline on your device without Telegram Premium.")).setPositiveButton(IosgramConfig.t("Скачать", "Download"), new IosgramVoiceSpeech$$ExternalSyntheticLambda12(r0, r6, r7)).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), new IosgramVoiceSpeech$$ExternalSyntheticLambda13(r7)).show();
        return;
    L9:
        r1 = "Русский (~45 МБ)";
        goto L10
    }

    static /* synthetic */ void lambda$promptDownloadAndRun$2(Activity r0, String r1, Utilities.Callback r2, AlertDialog r3, int r4) {
        downloadModelWithDialog(r0, r1, r2);
    }

    static /* synthetic */ void lambda$promptDownloadAndRun$3(Utilities.Callback r0, AlertDialog r1, int r2) {
        r0.run(Boolean.FALSE);
    }

    public static void downloadModelWithDialog(Context r3, final String r4, final Utilities.Callback<Boolean> r5) {
        final AtomicBoolean r0 = new AtomicBoolean(false);
        final AlertDialog r1 = new AlertDialog(r3, 2);
        r1.setTitle(IosgramConfig.t("Загрузка модели речи…", "Downloading Speech Model…"));
        if ("en".equals(r4) == false) goto L5;
        String r6 = "Vosk Small English (~40 MB)";
    L6:
        r1.setMessage(r6);
        r1.setCanCancel(true);
        r1.setOnCancelListener(new IosgramVoiceSpeech$$ExternalSyntheticLambda0(r0));
        r1.show();
        Utilities.globalQueue.postRunnable(new IosgramVoiceSpeech$$ExternalSyntheticLambda1(r4, r0, r1, r5));
        return;
    L5:
        r6 = "Vosk Small Русский (~45 МБ)";
        goto L6
    }

    static /* synthetic */ void lambda$downloadModelWithDialog$4(AtomicBoolean r0, DialogInterface r1) {
        r0.set(true);
    }

    static /* synthetic */ void lambda$downloadModelWithDialog$6(final AtomicBoolean r1, final AlertDialog r2, final String r3, final Integer r4) {
        AndroidUtilities.runOnUIThread(new IosgramVoiceSpeech$$ExternalSyntheticLambda9(r1, r2, r3, r4));
    }

    static /* synthetic */ void lambda$downloadModelWithDialog$8(final String r1, final AtomicBoolean r2, final AlertDialog r3, final Utilities.Callback r4) {
        final boolean r5 = downloadAndExtractModel(r1, r2, new IosgramVoiceSpeech$$ExternalSyntheticLambda15(r2, r3, r1));
        AndroidUtilities.runOnUIThread(new IosgramVoiceSpeech$$ExternalSyntheticLambda16(r3, r4, r5, r2));
    }

    static /* synthetic */ void lambda$downloadModelWithDialog$5(AtomicBoolean r1, AlertDialog r2, String r3, Integer r4) {
        if (r1.get() == false) goto L5;
        return;
    L5:
        if ("en".equals(r3) == false) goto L7;
        String r5 = "English: ";
    L8:
        r2.setMessage(r5 + r4 + "%");
        return;
    L7:
        r5 = "Русский: ";
        goto L8
    }

    static /* synthetic */ void lambda$downloadModelWithDialog$7(AlertDialog r0, Utilities.Callback r1, boolean r2, AtomicBoolean r3) {
        r0.dismiss();     // Catch: Throwable -> L11
    L3:
        if (r1 == null) goto L14;
        if (r2 == true) goto L6;
    L8:
        boolean r4 = false;
    L9:
        r1.run(Boolean.valueOf(r4));
        return;
    L6:
        if (r3.get() == true) goto L8;
        r4 = true;
        goto L9
    }

    /* JADX WARN: Multi-variable type inference failed */
    private static boolean downloadAndExtractModel(String r21, AtomicBoolean r22, Utilities.Callback<Integer> r23) {
        if ("en".equals(r21) == false) goto L5;
        String r2 = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip";
    L6:
        File r3 = new File(modelsRoot(), r21 + "_download.zip.tmp");
        File r4 = modelDir(r21);
        boolean r7 = false;
        r7 = false;
        HttpURLConnection r5 = IosgramHttp.open(r2, 15000, 30000);     // Catch: Throwable -> L112
        r5.setInstanceFollowRedirects(true);     // Catch: Throwable -> L110
        if (r5.getResponseCode() == 200) goto L13;
        if (r5 != null) goto L25;
        return false;
    L25:
        r5.disconnect();
    L26:
        return r7;
    L13:
        long r6 = PhotoViewer$$ExternalSyntheticApiModelOutline0.m(r5);     // Catch: Throwable -> L110
        BufferedInputStream r8 = new BufferedInputStream(r5.getInputStream());     // Catch: Throwable -> L110
        FileOutputStream r9 = new FileOutputStream(r3);     // Catch: Throwable -> L102
        byte[] r11 = new byte[16384];     // Catch: Throwable -> L92
        int r14 = -1;
        long r15 = 0;
    L17:
        int r12 = r8.read(r11);     // Catch: Throwable -> L92
        if (r12 <= 0) goto L43;
        if (r22.get() == true) goto L125;
        r9.write(r11, r7 ? 1 : 0, r12);     // Catch: Throwable -> L92
        r15 = r15 + ((long) r12);     // Catch: Throwable -> L92
        if (r6 <= 0) goto L17;
        long r13 = (100 * r15) / r6;     // Catch: Throwable -> L92
        Object[] r19 = r7 ? 1 : 0;
        BufferedInputStream r20 = r8;
        int r10 = (int) Math.min(99, r13);     // Catch: Throwable -> L41
        if (r10 == r14) goto L40;
        if (r23 == null) goto L39;
        r23.run(Integer.valueOf(r10));     // Catch: Throwable -> L41
    L39:
        r14 = r10;
    L40:
        r7 = r19 == true ? 1 : 0;
        r8 = r20;
    L41:
        th = th;
    L94:
        Throwable r1 = th;
    L138:
        r9.close();     // Catch: Throwable -> L97
    L161:
        throw r1;     // Catch: Throwable -> L100
    L97:
        th = move-exception;
        r1.addSuppressed(th);     // Catch: Throwable -> L100
        throw r1;     // Catch: Throwable -> L100
    L125:
        r3.delete();     // Catch: Throwable -> L29
        r9.close();     // Catch: Throwable -> L27
        r8.close();     // Catch: Throwable -> L110
        if (r5 == null) goto L26;
    L27:
        th = move-exception;
        Throwable r16 = th;
        r20 = r8;
    L123:
        r20.close();     // Catch: Throwable -> L107
    L162:
        throw r16;     // Catch: Throwable -> L110
    L107:
        th = move-exception;
        r16.addSuppressed(th);     // Catch: Throwable -> L110
        throw r16;     // Catch: Throwable -> L110
    L29:
        th = move-exception;
        r1 = th;
        r20 = r8;
        goto L138
    L43:
        boolean r110 = r7 ? 1 : 0;
        BufferedInputStream r24 = r8;
        r9.close();     // Catch: Throwable -> L100
        r24.close();     // Catch: Throwable -> L110
        deleteRec(r4);     // Catch: Throwable -> L110
        r4.mkdirs();     // Catch: Throwable -> L110
        String r17 = r4.getCanonicalPath() + File.separator;     // Catch: Throwable -> L110
        ZipInputStream r18 = new ZipInputStream(new BufferedInputStream(new FileInputStream(r3)));     // Catch: Throwable -> L110
        byte[] r25 = new byte[16384];     // Catch: Throwable -> L85
    L47:
        ZipEntry r26 = r18.getNextEntry();     // Catch: Throwable -> L85
        if (r26 == null) goto L81;
        if (r22.get() == true) goto L51;
        File r27 = new File(r4, r26.getName());     // Catch: Throwable -> L85
        if (r27.getCanonicalPath().startsWith(r17) == false) goto L80;
        if (r26.isDirectory() == false) goto L62;
        r27.mkdirs();     // Catch: Throwable -> L85
    L70:
        r18.closeEntry();     // Catch: Throwable -> L85
        r110 = false;
        goto L47
    L62:
        if (r27.getParentFile() == null) goto L64;
        r27.getParentFile().mkdirs();     // Catch: Throwable -> L85
    L64:
        FileOutputStream r28 = new FileOutputStream(r27);     // Catch: Throwable -> L85
    L132:
        int r29 = r18.read(r25);     // Catch: Throwable -> L72
        if (r29 <= 0) goto L69;
        r28.write(r25, r110 ? 1 : 0, r29);     // Catch: Throwable -> L72
        r110 = false;
        goto L132
    L69:
        r28.close();     // Catch: Throwable -> L85
    L72:
        th = move-exception;
        r28.close();     // Catch: Throwable -> L76
    L159:
        throw th;     // Catch: Throwable -> L85
    L76:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L85
        throw th;     // Catch: Throwable -> L85
    L80:
        throw new SecurityException("Zip-Slip blocked: " + r26.getName());     // Catch: Throwable -> L85
    L51:
        deleteRec(r4);     // Catch: Throwable -> L85
        r18.close();     // Catch: Throwable -> L110
        if (r5 == null) goto L55;
        r5.disconnect();
    L55:
        return r110;
    L81:
        r18.close();     // Catch: Throwable -> L110
        r3.delete();     // Catch: Throwable -> L110
        boolean r0 = isModelInstalled(r21);     // Catch: Throwable -> L110
        if (r5 == null) goto L84;
        r5.disconnect();
    L84:
        return r0;
    L85:
        th = move-exception;
        r18.close();     // Catch: Throwable -> L89
    L160:
        throw th;     // Catch: Throwable -> L110
    L89:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L110
        throw th;     // Catch: Throwable -> L110
    L92:
        th = th;
        r20 = r8;
    L100:
        th = th;
    L104:
        r16 = th;
    L102:
        th = th;
        r20 = r8;
    L110:
        th = th;
    L143:
        FileLog.e(th);     // Catch: Throwable -> L119
        r3.delete();     // Catch: Throwable -> L119
        if (r5 == null) goto L163;
        r5.disconnect();
        return false;
    L163:
        return false;
    L119:
        th = move-exception;
        if (r5 == null) goto L122;
        r5.disconnect();
    L122:
        throw th;
    L112:
        th = th;
        r5 = null;
        goto L143
    L5:
        r2 = "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip";
        goto L6
    }

    private static void runRecognitionAsync(final MessageObject r2, final String r3, final Utilities.Callback<String> r4) {
        QUEUE.postRunnable(new IosgramVoiceSpeech$$ExternalSyntheticLambda10(r2, r3, r4));
    }

    static /* synthetic */ void lambda$runRecognitionAsync$10(MessageObject r3, String r4, final Utilities.Callback r5) {
        final String r0 = "";
        File r1 = ensureMediaFileDownloaded(r3);     // Catch: Throwable -> L11
        if (r1 != null) goto L6;
    L13:
        String r6 = "";
    L14:
        if (r6 == null) goto L16;
        r0 = r6.trim();
    L16:
        AndroidUtilities.runOnUIThread(new IosgramVoiceSpeech$$ExternalSyntheticLambda8(r5, r0));
        return;
    L6:
        if (r1.exists() == false) goto L13;
        Model r7 = getOrLoadModel(r4);     // Catch: Throwable -> L11
        if (r7 == null) goto L13;
        r6 = decodeAndRecognize(r3, r1, r7);     // Catch: Throwable -> L11
    L11:
        th = move-exception;
        FileLog.e(th);
        goto L13
    }

    static /* synthetic */ void lambda$runRecognitionAsync$9(Utilities.Callback r0, String r1) {
        r0.run(r1);
    }

    private static synchronized Model getOrLoadModel(String r4) throws Exception {
        monitor-enter(IosgramVoiceSpeech.class);
    L25:
        th = move-exception;
        throw th;
    L5:
        if (cachedModel != null) goto L7;
    L11:
        File r1 = resolveActualModelPath(r4);     // Catch: Throwable -> L25
        if (r1 != null) goto L17;
        monitor-exit(IosgramVoiceSpeech.class);
        return null;
    L17:
        if (cachedModel != null) goto L28;
    L20:
        cachedModel = new Model(r1.getAbsolutePath());     // Catch: Throwable -> L25
        loadedLang = r4;     // Catch: Throwable -> L25
        Model r5 = cachedModel;     // Catch: Throwable -> L25
        monitor-exit(IosgramVoiceSpeech.class);
        return r5;
    L28:
        cachedModel.close();     // Catch: Throwable -> L27
    L19:
        cachedModel = null;     // Catch: Throwable -> L25
        goto L20
    L7:
        if (r4.equals(loadedLang) == false) goto L11;
        Model r6 = cachedModel;     // Catch: Throwable -> L25
        monitor-exit(IosgramVoiceSpeech.class);
        return r6;
    }

    private static File ensureMediaFileDownloaded(final MessageObject r10) {
        final int r0 = r10.currentAccount;
        if (TextUtils.isEmpty(r10.messageOwner.attachPath) == true) goto L9;
        File r1 = new File(r10.messageOwner.attachPath);
        if (r1.exists() == false) goto L9;
        if (r1.length() <= 0) goto L9;
        return r1;
    L9:
        File r2 = FileLoader.getInstance(r0).getPathToMessage(r10.messageOwner);
        if (r2 != null) goto L12;
    L16:
        final TLRPC.Document r3 = r10.getDocument();
        if (r3 != null) goto L19;
        return null;
    L19:
        final String r5 = FileLoader.getAttachFileName(r3);
        final CountDownLatch r6 = new CountDownLatch(1);
        final NotificationCenter.NotificationCenterDelegate r7 = new IosgramVoiceSpeech$$ExternalSyntheticLambda3(r5, r6);
        AndroidUtilities.runOnUIThread(new IosgramVoiceSpeech$$ExternalSyntheticLambda4(r0, r7, r3, r10));
        r6.await(25, TimeUnit.SECONDS);     // Catch: Throwable -> L22 InterruptedException -> L25
        Runnable r4 = new IosgramVoiceSpeech$$ExternalSyntheticLambda5(r0, r7);
    L26:
        AndroidUtilities.runOnUIThread(r4);
        File r11 = FileLoader.getInstance(r0).getPathToMessage(r10.messageOwner);
        if (r11 != null) goto L29;
        return null;
    L29:
        if (r11.exists() == true) goto L31;
        return null;
    L31:
        if (r11.length() > 0) goto L33;
        return null;
    L33:
        return r11;
    L25:
        r4 = new IosgramVoiceSpeech$$ExternalSyntheticLambda5(r0, r7);
    L22:
        th = move-exception;
        AndroidUtilities.runOnUIThread(new IosgramVoiceSpeech$$ExternalSyntheticLambda5(r0, r7));
        throw th;
    L12:
        if (r2.exists() == false) goto L16;
        if (r2.length() <= 0) goto L16;
        return r2;
    }

    static /* synthetic */ void lambda$ensureMediaFileDownloaded$11(String r0, CountDownLatch r1, int r2, int r3, Object[] r4) {
        if (r4.length > 0) goto L5;
        return;
    L5:
        if (r0.equals(r4[0]) == false) goto L9;
        r1.countDown();
        return;
    }

    static /* synthetic */ void lambda$ensureMediaFileDownloaded$12(int r2, NotificationCenter.NotificationCenterDelegate r3, TLRPC.Document r4, MessageObject r5) {
        NotificationCenter.getInstance(r2).addObserver(r3, NotificationCenter.fileLoaded);
        NotificationCenter.getInstance(r2).addObserver(r3, NotificationCenter.fileLoadFailed);
        FileLoader.getInstance(r2).loadFile(r4, r5, 3, 0);
    }

    static /* synthetic */ void lambda$ensureMediaFileDownloaded$13(int r2, NotificationCenter.NotificationCenterDelegate r3) {
        NotificationCenter.getInstance(r2).removeObserver(r3, NotificationCenter.fileLoaded);
        NotificationCenter.getInstance(r2).removeObserver(r3, NotificationCenter.fileLoadFailed);
    }

    private static String decodeAndRecognize(MessageObject r21, File r22, Model r23) throws Exception {
        MediaExtractor r2 = new MediaExtractor();
        MediaCodec r3 = null;
        Recognizer r4 = new Recognizer(r23, 16000.0f);     // Catch: Throwable -> L95
        r4.setWords(true);     // Catch: Throwable -> L101
    L134:
        r2.setDataSource(r22.getAbsolutePath());     // Catch: Throwable -> L88
        int r6 = 0;
        int r7 = 0;
    L9:
        if (r7 >= r2.getTrackCount()) goto L15;
        MediaFormat r8 = r2.getTrackFormat(r7);     // Catch: Throwable -> L88
        String r10 = r8.getString("mime");     // Catch: Throwable -> L88
        if (r10 == null) goto L14;
        if (r10.startsWith("audio/") == false) goto L14;
    L16:
        if (r7 < 0) goto L85;
        if (r8 == null) goto L85;
        r2.selectTrack(r7);     // Catch: Throwable -> L88
        String r9 = r8.getString("mime");     // Catch: Throwable -> L88
        if (r8.containsKey("sample-rate") == false) goto L21;
        int r11 = r8.getInteger("sample-rate");     // Catch: Throwable -> L88
    L23:
        if (r8.containsKey("channel-count") == false) goto L25;
        int r12 = r8.getInteger("channel-count");     // Catch: Throwable -> L88
    L26:
        MediaCodec r13 = MediaCodec.createDecoderByType(r9);     // Catch: Throwable -> L88
        r13.configure(r8, null, null, 0);     // Catch: Throwable -> L82
        r13.start();     // Catch: Throwable -> L82
        MediaCodec.BufferInfo r5 = new MediaCodec.BufferInfo();     // Catch: Throwable -> L82
        StringBuilder r14 = new StringBuilder();     // Catch: Throwable -> L82
        ArrayList r15 = new ArrayList();     // Catch: Throwable -> L82
        boolean r18 = false;
        boolean r19 = false;
    L28:
        if (r18 == true) goto L65;
        if (r19 == true) goto L40;
        int r16 = r13.dequeueInputBuffer(10000);     // Catch: Throwable -> L82
        if (r16 < 0) goto L39;
        ByteBuffer r17 = r13.getInputBuffer(r16);     // Catch: Throwable -> L82
        if (r17 == null) goto L39;
        int r110 = r2.readSampleData(r17, r6);     // Catch: Throwable -> L82
        if (r110 >= 0) goto L38;
        long r20 = 10000;
        r13.queueInputBuffer(r16, 0, 0, 0, 4);     // Catch: Throwable -> L82
        r19 = true;
    L41:
        int r24 = r13.dequeueOutputBuffer(r5, r20);     // Catch: Throwable -> L82
        if (r24 != (-2)) goto L49;
        MediaFormat r25 = r13.getOutputFormat();     // Catch: Throwable -> L82
        if (r25.containsKey("sample-rate") == false) goto L47;
        r11 = r25.getInteger("sample-rate");     // Catch: Throwable -> L82
    L47:
        if (r25.containsKey("channel-count") == false) goto L63;
        r12 = Math.max(1, r25.getInteger("channel-count"));     // Catch: Throwable -> L82
    L63:
        StringBuilder r111 = r14;
    L64:
        r14 = r111;
        r6 = 0;
        goto L28
    L49:
        if (r24 < 0) goto L63;
        ByteBuffer r26 = r13.getOutputBuffer(r24);     // Catch: Throwable -> L82
        if (r26 != null) goto L53;
    L59:
        r111 = r14;
    L60:
        r13.releaseOutputBuffer(r24, false);     // Catch: Throwable -> L82
        if ((r5.flags & 4) == 0) goto L64;
        r18 = true;
        goto L64
    L53:
        if (r5.size <= 0) goto L59;
        r26.position(r5.offset);     // Catch: Throwable -> L82
        r26.limit(r5.offset + r5.size);     // Catch: Throwable -> L82
        byte[] r27 = resampleTo16kMonoBytes(r26, r11, r12);     // Catch: Throwable -> L82
        if (r27.length <= 0) goto L59;
        if (r4.acceptWaveForm(r27, r27.length) == false) goto L59;
        r111 = r14;
        appendVoskJsonText(r111, r15, r4.getResult());     // Catch: Throwable -> L82
        goto L60
    L38:
        r20 = 10000;
        r13.queueInputBuffer(r16, 0, r110, r2.getSampleTime(), 0);     // Catch: Throwable -> L82
        r2.advance();     // Catch: Throwable -> L82
    L39:
        r20 = 10000;
        goto L41
    L40:
        r20 = 10000;
        goto L41
    L65:
        StringBuilder r112 = r14;
        appendVoskJsonText(r112, r15, r4.getFinalResult());     // Catch: Throwable -> L82
        savePhraseTimingsFromWords(r21, r15);     // Catch: Throwable -> L82
        String r0 = r112.toString().trim();     // Catch: Throwable -> L82
        if (r0.length() <= 1) goto L74;
        String r1 = Character.toUpperCase(r0.charAt(0)) + r0.substring(1);     // Catch: Throwable -> L82
        r4.close();     // Catch: Throwable -> L80
        if (r13 == null) goto L132;
        r13.stop();     // Catch: Throwable -> L104
    L128:
        r13.release();     // Catch: Throwable -> L102
    L132:
        r2.release();     // Catch: Throwable -> L103
    L73:
        return r1;
    L74:
        r4.close();     // Catch: Throwable -> L80
        if (r13 != null) goto L140;
    L115:
        r2.release();     // Catch: Throwable -> L109
    L79:
        return r0;
    L140:
        r13.stop();     // Catch: Throwable -> L110
    L113:
        r13.release();     // Catch: Throwable -> L108
    L80:
        th = th;
        r3 = r13;
    L96:
        if (r3 == null) goto L124;
        r3.stop();     // Catch: Throwable -> L107
    L122:
        r3.release();     // Catch: Throwable -> L105
    L124:
        r2.release();     // Catch: Throwable -> L106
        throw th;
    L151:
        throw th;
    L82:
        th = move-exception;
        Throwable r28 = th;
        r3 = r13;
    L138:
        r4.close();     // Catch: Throwable -> L92
    L150:
        throw r28;     // Catch: Throwable -> L95
    L92:
        th = move-exception;
        r28.addSuppressed(th);     // Catch: Throwable -> L95
        throw r28;     // Catch: Throwable -> L95
    L25:
        r12 = 1;
        goto L26
    L21:
        r11 = 48000;
    L85:
        r4.close();     // Catch: Throwable -> L95
        r2.release();     // Catch: Throwable -> L111
    L87:
        return "";
    L14:
        r7 = r7 + 1;     // Catch: Throwable -> L88
        goto L9
    L15:
        r7 = -1;
        r8 = null;
    L88:
        th = move-exception;
        r28 = th;
    L95:
        th = th;
        goto L96
    }

    private static byte[] resampleTo16kMonoBytes(ByteBuffer r12, int r13, int r14) {
        ShortBuffer r15 = r12.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        int r0 = r15.remaining() / Math.max(1, r14);
        int r2 = 0;
        if (r0 <= 0) goto L5;
        short[] r3 = new short[r0];
        int r4 = 0;
    L7:
        if (r4 >= r0) goto L12;
        int r5 = 0;
        int r6 = 0;
    L9:
        if (r5 >= r14) goto L11;
        r6 = r6 + r15.get((r4 * r14) + r5);
        r5 = r5 + 1;
        goto L9
    L11:
        r3[r4] = (short) (r6 / r14);
        r4 = r4 + 1;
        goto L7
    L12:
        int r16 = Math.max(1, (int) ((((long) r0) * 16000) / ((long) Math.max(1, r13))));
        byte[] r17 = new byte[r16 << 1];
        double r7 = ((double) r0) / ((double) r16);
    L13:
        if (r2 >= r16) goto L15;
        double r8 = ((double) r2) * r7;
        int r18 = r0 - 1;
        int r9 = Math.min(r18, (int) r8);
        double r10 = r8 - ((double) r9);
        short r19 = (short) Math.round((((double) r3[r9]) * (1.0d - r10)) + (((double) r3[Math.min(r18, r9 + 1)]) * r10));
        int r11 = r2 << 1;
        r17[r11] = (byte) (r19 & 255);
        r17[r11 + 1] = (byte) ((r19 >> 8) & 255);
        r2 = r2 + 1;
        goto L13
    L15:
        return r17;
    L5:
        return new byte[0];
    }

    private static String msgKey(MessageObject r3) {
        if (r3 != null) goto L4;
        return "";
    L4:
        if (r3.messageOwner != null) goto L6;
        return "";
    L6:
        return r3.getDialogId() + "_" + r3.getId();
    }

    public static boolean defaultShowTimecodes() {
        return IosgramConfig.prefs().getBoolean("voice_speech_timecodes_default", false);
    }

    public static void setDefaultShowTimecodes(boolean r2) {
        IosgramConfig.prefs().edit().putBoolean("voice_speech_timecodes_default", r2).apply();
    }

    public static boolean isTimecodesShown(MessageObject r4) {
        String r5 = msgKey(r4);
        if (r5.isEmpty() == false) goto L5;
        return false;
    L5:
        Set<String> r0 = OPEN_TIMECODE_MSGS;
        if (r0.contains(r5) == false) goto L10;
        return true;
    L10:
        if (r0.contains("!" + r5) == false) goto L13;
        return false;
    L13:
        return defaultShowTimecodes();
    }

    public static void toggleTimecodes(MessageObject r4) {
        String r0 = msgKey(r4);
        if (r0.isEmpty() == false) goto L5;
        return;
    L5:
        boolean r5 = isTimecodesShown(r4);
        Set<String> r1 = OPEN_TIMECODE_MSGS;
        r1.remove(r0);
        r1.remove("!" + r0);
        if (r5 == false) goto L8;
        r0 = "!" + r0;
    L8:
        r1.add(r0);
    }

    private static void appendVoskJsonText(StringBuilder r11, ArrayList<WordTiming> r12, String r13) {
        if (TextUtils.isEmpty(r13) == true) goto L30;
        JSONObject r0 = new JSONObject(r13);     // Catch: Throwable -> L23
        JSONArray r14 = r0.optJSONArray("result");     // Catch: Throwable -> L23
        if (r14 == null) goto L16;
        int r2 = 0;
    L9:
        if (r2 >= r14.length()) goto L16;
        JSONObject r3 = r14.optJSONObject(r2);     // Catch: Throwable -> L23
        if (r3 == null) goto L15;
        String r10 = r3.optString("word", "").trim();     // Catch: Throwable -> L23
        if (r10.isEmpty() == true) goto L15;
        r12.add(new WordTiming(r3.optDouble("start", 0.0d), r3.optDouble("end", 0.0d), r10));     // Catch: Throwable -> L23
    L15:
        r2 = r2 + 1;     // Catch: Throwable -> L23
    L16:
        String r15 = r0.optString("text", "").trim();     // Catch: Throwable -> L23
        if (r15.isEmpty() == false) goto L19;
        return;
    L19:
        if (r11.length() <= 0) goto L21;
        r11.append(' ');     // Catch: Throwable -> L23
    L21:
        r11.append(r15);     // Catch: Throwable -> L23
        return;
    L32:
        return;
    }

    private static void savePhraseTimingsFromWords(MessageObject r16, ArrayList<WordTiming> r17) {
        if (r16 == null) goto L41;
        if (r17 != null) goto L6;
        return;
    L6:
        if (r17.isEmpty() == true) goto L43;
        JSONArray r1 = new JSONArray();     // Catch: Throwable -> L35
        double r3 = r17.get(0).start;     // Catch: Throwable -> L35
        double r5 = r17.get(0).end;     // Catch: Throwable -> L35
        StringBuilder r7 = new StringBuilder();     // Catch: Throwable -> L35
        int r8 = 0;
        int r9 = 0;
    L10:
        if (r8 >= r17.size()) goto L28;
        WordTiming r10 = r17.get(r8);     // Catch: Throwable -> L35
        double r14 = r10.start - r5;     // Catch: Throwable -> L35
        if (r9 <= 0) goto L24;
        if (r14 < 0.58d) goto L16;
    L19:
        JSONObject r6 = new JSONObject();     // Catch: Throwable -> L35
        r6.put("s", Math.max(0, (int) Math.floor(r3)));     // Catch: Throwable -> L35
        String r4 = r7.toString().trim();     // Catch: Throwable -> L35
        if (r4.length() <= 1) goto L22;
        r4 = Character.toUpperCase(r4.charAt(0)) + r4.substring(1);     // Catch: Throwable -> L35
    L22:
        r6.put("t", r4);     // Catch: Throwable -> L35
        r1.put(r6);     // Catch: Throwable -> L35
        r7.setLength(0);     // Catch: Throwable -> L35
        r3 = r10.start;     // Catch: Throwable -> L35
        r9 = 0;
        goto L24
    L16:
        if (r9 < 9) goto L24;
        if ((r10.start - r3) >= 4.2d) goto L19;
    L24:
        if (r7.length() <= 0) goto L26;
        r7.append(' ');     // Catch: Throwable -> L35
    L26:
        r7.append(r10.word);     // Catch: Throwable -> L35
        r5 = r10.end;     // Catch: Throwable -> L35
        r9 = r9 + 1;     // Catch: Throwable -> L35
        r8 = r8 + 1;     // Catch: Throwable -> L35
        goto L10
    L28:
        if (r7.length() <= 0) goto L33;
        JSONObject r0 = new JSONObject();     // Catch: Throwable -> L35
        r0.put("s", Math.max(0, (int) Math.floor(r3)));     // Catch: Throwable -> L35
        String r11 = r7.toString().trim();     // Catch: Throwable -> L35
        if (r11.length() <= 1) goto L32;
        r11 = Character.toUpperCase(r11.charAt(0)) + r11.substring(1);     // Catch: Throwable -> L35
    L32:
        r0.put("t", r11);     // Catch: Throwable -> L35
        r1.put(r0);     // Catch: Throwable -> L35
    L33:
        IosgramConfig.prefs().edit().putString("vt_segs_" + msgKey(r16), r1.toString()).apply();     // Catch: Throwable -> L35
        return;
    L44:
        return;
    L43:
        return;
    }

    public static CharSequence formatWithClickableTimecodes(final MessageObject r11, CharSequence r12) {
        if (r11 != null) goto L5;
    L29:
        return r12;
    L5:
        if (TextUtils.isEmpty(r12) == true) goto L29;
        SpannableStringBuilder r1 = new SpannableStringBuilder();
        JSONArray r3 = null;
        String r0 = IosgramConfig.prefs().getString("vt_segs_" + msgKey(r11), null);     // Catch: Throwable -> L30
        if (TextUtils.isEmpty(r0) == true) goto L10;
        r3 = new JSONArray(r0);     // Catch: Throwable -> L30
    L10:
        if (r3 != null) goto L12;
    L13:
        r3 = buildProportionalPhrases(r12.toString(), Math.max(1.0d, r11.getDuration()));     // Catch: Throwable -> L30
    L14:
        int r2 = 0;
    L16:
        if (r2 >= r3.length()) goto L26;
        JSONObject r4 = r3.optJSONObject(r2);     // Catch: Throwable -> L30
        if (r4 == null) goto L25;
        final int r5 = Math.max(0, r4.optInt("s", 0));     // Catch: Throwable -> L30
        String r6 = r4.optString("t", "").trim();     // Catch: Throwable -> L30
        if (r6.isEmpty() == true) goto L25;
        if (r1.length() <= 0) goto L24;
        r1.append('\n');     // Catch: Throwable -> L30
    L24:
        String r7 = String.format(Locale.US, "%d:%02d", new Object[]{Integer.valueOf(r5 / 60), Integer.valueOf(r5 % 60)});     // Catch: Throwable -> L30
        int r8 = r1.length();     // Catch: Throwable -> L30
        r1.append(r7);     // Catch: Throwable -> L30
        r1.setSpan(new AnonymousClass1(r11, r5), r8, r1.length(), 33);     // Catch: Throwable -> L30
        r1.append("  ").append(r6);     // Catch: Throwable -> L30
    L25:
        r2 = r2 + 1;     // Catch: Throwable -> L30
        goto L16
    L26:
        if (r1.length() <= 0) goto L29;
        return r1;
    L12:
        if (r3.length() != 0) goto L14;
        goto L13
    }

    private static JSONArray buildProportionalPhrases(String r12, double r13) {
        JSONArray r0 = new JSONArray();
        String[] r14 = r12.trim().split("\\s+");
        if (r14.length == 0) goto L26;
        int r1 = r14.length;
        StringBuilder r2 = new StringBuilder();
        int r4 = 0;
        int r5 = 0;
        int r6 = 0;
    L5:
        if (r4 >= r1) goto L26;
        if (r2.length() <= 0) goto L9;
        r2.append(' ');
    L9:
        String r7 = r14[r4];
        r2.append(r7);
        r5 = r5 + 1;
        if (r7.endsWith(".") == true) goto L18;
        if (r7.endsWith("!") == true) goto L18;
        if (r7.endsWith("?") == true) goto L18;
        if (r7.endsWith(";") == true) goto L18;
    L20:
        if (r5 < 10) goto L22;
    L28:
        JSONObject r8 = new JSONObject();     // Catch: Throwable -> L27
        r8.put("s", Math.max(0, (int) Math.floor((((double) r6) / ((double) Math.max(1, r1))) * Math.max(1.0d, r13 - 0.5d))));     // Catch: Throwable -> L27
        r8.put("t", r2.toString().trim());     // Catch: Throwable -> L27
        r0.put(r8);     // Catch: Throwable -> L27
    L24:
        r2.setLength(0);
        r6 = r4 + 1;
        r5 = 0;
    L25:
        r4 = r4 + 1;
        goto L5
    L22:
        if (r4 != (r1 - 1)) goto L25;
    L18:
        if (r5 >= 4) goto L28;
    L26:
        return r0;
    }

    public static void seekAndPlay(final MessageObject r5, int r6) {
        if (r5 == null) goto L11;
        final MediaController r0 = MediaController.getInstance();
        double r1 = Math.max(1.0d, r5.getDuration());
        final float r2 = (float) Math.max(0.0d, Math.min(0.99d, ((double) r6) / r1));
        if (r0.isPlayingMessage(r5) == true) goto L7;
        r5.audioProgress = r2;
        r5.audioProgressSec = r6;
        r0.playMessage(r5);
        AndroidUtilities.runOnUIThread(new IosgramVoiceSpeech$$ExternalSyntheticLambda11(r0, r5, r2), 120);
        return;
    L7:
        r0.seekToProgress(r5, r2);
        if (r0.isMessagePaused() == false) goto L12;
        r0.playMessage(r5);
        return;
    L12:
        return;
    }

    static /* synthetic */ void lambda$seekAndPlay$14(MediaController r0, MessageObject r1, float r2) {
        r0.seekToProgress(r1, r2);
    }

    public static void showSettingsSheet(final Context r14, final Runnable r15) {
        if (r14 != null) goto L4;
        return;
    L4:
        final boolean r4 = isModelInstalled("ru");
        final boolean r6 = isModelInstalled("en");
        String r2 = String.format(Locale.US, "%.1f MB", new Object[]{Double.valueOf(installedSizeBytes() / 1048576.0d)});
        final String r3 = IosgramConfig.prefs().getString("voice_speech_lang", "auto");
        CharSequence[] r7 = new CharSequence[6];
        String r11 = "";
        if (IosgramConfig.offlineVoiceSpeechEnabled() == false) goto L7;
        String r10 = "✓ ";
    L8:
        r7[0] = r10 + IosgramConfig.t("Офлайн-расшифровка ГС и кружков включена", "Offline Voice/Video STT Enabled");
        StringBuilder r8 = new StringBuilder();
        r8.append(IosgramConfig.t("Язык распознавания: ", "Recognition Language: "));
        if ("ru".equals(r3) == false) goto L12;
        String r0 = "Русский";
    L15:
        r8.append(r0);
        r7[1] = r8.toString();
        String r1 = "⬇ ";
        if (r4 == false) goto L18;
        String r5 = "✓ ";
    L19:
        r7[2] = r5 + IosgramConfig.t("Модель Русский (~45 МБ)", "Russian Model (~45 MB)");
        if (r6 == false) goto L22;
        r1 = "✓ ";
    L22:
        r7[3] = r1 + IosgramConfig.t("Модель English (~40 МБ)", "English Model (~40 MB)");
        if (defaultShowTimecodes() == false) goto L25;
        r11 = "✓ ";
    L25:
        r7[4] = r11 + IosgramConfig.t("Показывать таймкоды фраз по умолчанию", "Show Phrase Timecodes by Default");
        r7[5] = IosgramConfig.t("Очистить скачанные модели (", "Clear Downloaded Models (") + r2 + ")";
        new AlertDialog.Builder(r14).setTitle(IosgramConfig.t("Офлайн-расшифровка речи (Vosk)", "Offline Speech-to-Text (Vosk)")).setItems(r7, new IosgramVoiceSpeech$$ExternalSyntheticLambda17(r15, r3, r4, r14, r6)).show();
        return;
    L18:
        r5 = "⬇ ";
        goto L19
    L12:
        if ("en".equals(r3) == false) goto L14;
        r0 = "English";
        goto L15
    L14:
        r0 = IosgramConfig.t("Авто", "Auto");
        goto L15
    L7:
        r10 = "";
        goto L8
    }

    static /* synthetic */ void lambda$showSettingsSheet$17(final Runnable r2, String r3, boolean r4, Context r5, boolean r6, DialogInterface r7, int r8) {
        if (r8 == 0) goto L38;
        String r0 = "en";
        if (r8 == 1) goto L29;
        if (r8 != 2) goto L9;
        if (r4 == true) goto L46;
        downloadModelWithDialog(r5, "ru", new IosgramVoiceSpeech$$ExternalSyntheticLambda6(r2));
        return;
    L46:
        return;
    L9:
        if (r8 != 3) goto L11;
        if (r6 == true) goto L45;
        downloadModelWithDialog(r5, "en", new IosgramVoiceSpeech$$ExternalSyntheticLambda7(r2));
        return;
    L45:
        return;
    L11:
        if (r8 != 4) goto L13;
        setDefaultShowTimecodes(!defaultShowTimecodes());
        if (r2 == null) goto L44;
        r2.run();
        return;
    L44:
        return;
    L13:
        if (r8 != 5) goto L42;
        clearModels();
        if (r2 == null) goto L43;
        r2.run();
        return;
    L43:
        return;
    L42:
        return;
    L29:
        if ("auto".equals(r3) == false) goto L32;
        r0 = "ru";
    L34:
        setPreferredLang(r0);
        if (r2 == null) goto L47;
        r2.run();
        return;
    L47:
        return;
    L32:
        if ("ru".equals(r3) == true) goto L34;
        r0 = "auto";
        goto L34
    L38:
        IosgramConfig.setOfflineVoiceSpeechEnabled(!IosgramConfig.offlineVoiceSpeechEnabled());
        if (r2 == null) goto L48;
        r2.run();
        return;
    }

    static /* synthetic */ void lambda$showSettingsSheet$15(Runnable r0, Boolean r1) {
        if (r0 == null) goto L5;
        r0.run();
        return;
    }

    static /* synthetic */ void lambda$showSettingsSheet$16(Runnable r0, Boolean r1) {
        if (r0 == null) goto L5;
        r0.run();
        return;
    }
}
