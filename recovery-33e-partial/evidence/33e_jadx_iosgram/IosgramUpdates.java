package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;
import androidx.core.content.FileProvider;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Iterator;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLoader$7$;
import org.telegram.messenger.R$raw;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.PhotoViewer$$ExternalSyntheticApiModelOutline0;
import org.telegram.ui.ios.IosFonts$$ExternalSyntheticApiModelOutline1;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramUpdates {
    public static final int STATE_AVAILABLE = 3;
    public static final int STATE_CHECKING = 1;
    public static final int STATE_DOWNLOADING = 4;
    public static final int STATE_ERROR = 6;
    public static final int STATE_IDLE = 0;
    public static final int STATE_READY = 5;
    public static final int STATE_UP_TO_DATE = 2;
    private static Info available;
    private static volatile boolean cancel;
    private static volatile long downloadedBytes;
    private static String error;
    private static final CopyOnWriteArrayList<Listener> listeners = null;
    private static float progress;
    private static int state;
    private static volatile long totalBytes;

    public static final class Info {
        public String fingerprint;
        public long modified;
        public String notes;
        public String sha256;
        public long size;
        public String url;
        public String version;

        public Info() {
        }
    }

    public interface Listener {
        void onUpdateStateChanged();
    }

    static {
        listeners = new CopyOnWriteArrayList();
        state = 0;
    }

    private IosgramUpdates() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram", 0);
    }

    public static void addListener(Listener r1) {
        listeners.addIfAbsent(r1);
    }

    public static void removeListener(Listener r1) {
        listeners.remove(r1);
    }

    private static void notifyChanged() {
        Iterator<Listener> r0 = listeners.iterator();
    L4:
        if (r0.hasNext() == false) goto L6;
        r0.next().onUpdateStateChanged();
        goto L4
    }

    public static int state() {
        return state;
    }

    public static Info available() {
        return available;
    }

    public static String error() {
        return error;
    }

    public static float progress() {
        return progress;
    }

    public static long downloadedBytes() {
        return downloadedBytes;
    }

    public static long totalBytes() {
        return totalBytes;
    }

    public static String url() {
        return prefs().getString("upd_url", "");
    }

    public static void setUrl(String r2) {
        SharedPreferences.Editor r0 = prefs().edit();
        if (r2 != null) goto L5;
        String r3 = "";
    L6:
        r0.putString("upd_url", r3).apply();
        available = null;
        state = 0;
        notifyChanged();
        return;
    L5:
        r3 = r2.trim();
        goto L6
    }

    public static boolean autoCheck() {
        return prefs().getBoolean("upd_auto", false);
    }

    public static void setAutoCheck(boolean r2) {
        prefs().edit().putBoolean("upd_auto", r2).apply();
    }

    public static long lastCheck() {
        return prefs().getLong("upd_last_check", 0);
    }

    public static String versionName() {
    L8:
        return "";
    L3:
        if (Build.VERSION.SDK_INT < 33) goto L5;
        PackageInfo r0 = IosFonts$$ExternalSyntheticApiModelOutline1.m(ApplicationLoader.applicationContext.getPackageManager(), ApplicationLoader.applicationContext.getPackageName(), IosFonts$$ExternalSyntheticApiModelOutline1.m(0));     // Catch: Exception -> L8
    L6:
        return r0.versionName;
    L5:
        r0 = ApplicationLoader.applicationContext.getPackageManager().getPackageInfo(ApplicationLoader.applicationContext.getPackageName(), 0);     // Catch: Exception -> L8
        goto L6
    }

    private static void settlePending() {
        String r1 = prefs().getString("upd_pending_fp", null);
        if (r1 == null) goto L15;
        if (Build.VERSION.SDK_INT < 33) goto L7;
        PackageInfo r2 = IosFonts$$ExternalSyntheticApiModelOutline1.m(ApplicationLoader.applicationContext.getPackageManager(), ApplicationLoader.applicationContext.getPackageName(), IosFonts$$ExternalSyntheticApiModelOutline1.m(0));     // Catch: Exception -> L12
    L8:
        long r4 = prefs().getLong("upd_pending_at", 0);     // Catch: Exception -> L12
        if (r2.lastUpdateTime <= r4) goto L16;
        prefs().edit().putString("upd_installed_fp", r1).remove("upd_pending_fp").remove("upd_pending_at").apply();     // Catch: Exception -> L12
        return;
    L16:
        return;
    L7:
        r2 = ApplicationLoader.applicationContext.getPackageManager().getPackageInfo(ApplicationLoader.applicationContext.getPackageName(), 0);     // Catch: Exception -> L12
    L17:
        return;
    }

    private static String installedFingerprint() {
        settlePending();
        return prefs().getString("upd_installed_fp", "v:33e");
    }

    public static boolean isChecking() {
        if (state != 1) goto L5;
        return true;
    L5:
        return false;
    }

    public static void check(final Runnable r4) {
        final String r0 = url();
        if (TextUtils.isEmpty(r0) == true) goto L10;
        int r1 = state;
        if (r1 == 1) goto L10;
        if (r1 == 4) goto L10;
        state = 1;
        error = null;
        notifyChanged();
        Utilities.globalQueue.postRunnable(new IosgramUpdates$$ExternalSyntheticLambda3(r0, r4));
        return;
    L10:
        if (r4 == null) goto L13;
        r4.run();
        return;
    }

    static /* synthetic */ void lambda$check$1(String r3, final Runnable r4) {
        final Info r0 = null;
        r0 = fetch(r3);     // Catch: Throwable -> L5
        final String r5 = null;
    L10:
        AndroidUtilities.runOnUIThread(new IosgramUpdates$$ExternalSyntheticLambda6(r5, r0, r4));
        return;
    L5:
        th = move-exception;
        FileLog.e(th);
        if (th.getMessage() != null) goto L9;
        r5 = th.getClass().getSimpleName();
        goto L10
    L9:
        r5 = th.getMessage();
        goto L10
    }

    static /* synthetic */ void lambda$check$0(String r4, Info r5, Runnable r6) {
        prefs().edit().putLong("upd_last_check", System.currentTimeMillis()).apply();
        if (r4 != null) goto L17;
        if (r5 == null) goto L17;
        if (r5.fingerprint.equals(installedFingerprint()) == false) goto L8;
    L16:
        state = 2;
        available = null;
    L21:
        notifyChanged();
        if (r6 == null) goto L25;
        r6.run();
        return;
    L25:
        return;
    L8:
        if ("v:33e".equalsIgnoreCase(r5.fingerprint) == true) goto L16;
        available = r5;
        if (apkFile().exists() == true) goto L12;
    L14:
        int r7 = 3;
    L15:
        state = r7;
        goto L21
    L12:
        if (r5.fingerprint.equals(prefs().getString("upd_file_fp", "")) == false) goto L14;
        r7 = 5;
    L17:
        state = 6;
        if (r4 != null) goto L20;
        r4 = IosgramConfig.t("Не удалось прочитать ответ", "Could not read the response");
    L20:
        error = r4;
        available = null;
        goto L21
    }

    private static HttpURLConnection open(String r7, String r8, boolean r9) throws Exception {
        int r1 = 0;
    L4:
        if (r1 >= 6) goto L26;
        HttpURLConnection r2 = (HttpURLConnection) new URL(r7).openConnection();
        r2.setRequestMethod(r8);
        r2.setInstanceFollowRedirects(false);
        r2.setConnectTimeout(15000);
        r2.setReadTimeout(25000);
        r2.setRequestProperty("User-Agent", "iOSgram-Updater/33e");
        if (r9 == true) goto L8;
    L10:
        int r4 = r2.getResponseCode();
        if (r4 < 300) goto L24;
        if (r4 >= 400) goto L24;
        String r5 = r2.getHeaderField("Location");
        r2.disconnect();
        if (r5 == null) goto L23;
        r7 = new URL(new URL(r7), r5).toString();
        if (r4 != 303) goto L21;
        if ("HEAD".equalsIgnoreCase(r8) == true) goto L21;
        r8 = "GET";
    L21:
        r1 = r1 + 1;
        goto L4
    L23:
        throw new Exception("HTTP " + r4);
    L24:
        return r2;
    L8:
        if ("GET".equalsIgnoreCase(r8) == false) goto L10;
        r2.setRequestProperty("Range", "bytes=0-0");
        goto L10
    L26:
        throw new Exception(IosgramConfig.t("Слишком много перенаправлений", "Too many redirects"));
    }

    private static long parseTotalLength(HttpURLConnection r3) {
        String r0 = r3.getHeaderField("Content-Range");
        if (r0 == null) goto L11;
        int r1 = r0.lastIndexOf(47);
        if (r1 < 0) goto L11;
        int r2 = r1 + 1;
        if (r2 >= r0.length()) goto L11;
        return Long.parseLong(r0.substring(r2).trim());
    L11:
        return PhotoViewer$$ExternalSyntheticApiModelOutline0.m(r3);
    }

    private static Info fetch(String r11) throws Exception {
        boolean r0 = r11.toLowerCase(Locale.US).split("\\?")[0].endsWith(".json");
        if (r0 == false) goto L5;
        String r3 = "GET";
    L6:
        HttpURLConnection r4 = open(r11, r3, false);
        int r5 = r4.getResponseCode();
        boolean r6 = true;
        if (r0 == true) goto L16;
        if (r5 != 403) goto L11;
    L14:
        r4.disconnect();
        r4 = open(r11, "GET", true);
        r5 = r4.getResponseCode();
        goto L16
    L11:
        if (r5 == 405) goto L14;
        if (r5 == 501) goto L14;
    L16:
        if (r5 >= 200) goto L18;
    L78:
        r4.disconnect();
        throw new Exception("HTTP " + r5);
    L18:
        if (r5 >= 300) goto L78;
        if (r4.getContentType() != null) goto L22;
        String r7 = "";
    L23:
        if (r0 == false) goto L25;
    L27:
        Info r1 = new Info();
        if (r6 == false) goto L69;
        if ("GET".equalsIgnoreCase(r4.getRequestMethod()) == true) goto L32;
    L33:
        r4.disconnect();
        r4 = open(r11, "GET", false);
        if (r4.getResponseCode() >= 200) goto L36;
    L66:
        int r12 = r4.getResponseCode();
        r4.disconnect();
        throw new Exception("HTTP " + r12);
    L36:
        if (r4.getResponseCode() >= 300) goto L66;
    L80:
        InputStream r2 = r4.getInputStream();     // Catch: Throwable -> L63
        ByteArrayOutputStream r8 = new ByteArrayOutputStream();     // Catch: Throwable -> L56
        byte[] r9 = new byte[8192];     // Catch: Throwable -> L56
    L39:
        int r10 = r2.read(r9);     // Catch: Throwable -> L56
        if (r10 <= 0) goto L44;
        if (r8.size() >= 262144) goto L44;
        r8.write(r9, 0, r10);     // Catch: Throwable -> L56
    L44:
        String r13 = r8.toString("UTF-8");     // Catch: Throwable -> L56
        if (r2 == null) goto L47;
        r2.close();     // Catch: Throwable -> L63
    L47:
        r4.disconnect();
        if (r13.trim().startsWith("{") == false) goto L55;
        JSONObject r14 = new JSONObject(r13.trim());
        r1.version = r14.optString("version", r14.optString("tag_name", "")).trim();
        r1.url = new URL(new URL(r11), r14.getString("url")).toString();
        r1.notes = r14.optString("notes", r14.optString("changelog", ""));
        r1.sha256 = r14.optString("sha256", "").trim().toLowerCase(Locale.US);
        r1.size = r14.optLong("size", 0);
        r1.fingerprint = "v:" + r1.version;
        if (TextUtils.isEmpty(r1.version) == true) goto L53;
        return r1;
    L53:
        throw new Exception(IosgramConfig.t("В манифесте нет поля «version»", "The manifest has no “version”"));
    L55:
        throw new Exception(IosgramConfig.t("Ответ сервера не является JSON-манифестом", "Response is not a JSON manifest"));
    L56:
        th = move-exception;
        if (r2 != null) goto L83;
    L62:
        throw th;     // Catch: Throwable -> L63
    L83:
        r2.close();     // Catch: Throwable -> L60
    L60:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L63
    L63:
        th = move-exception;
        r4.disconnect();
        throw th;
    L32:
        if (r4.getResponseCode() != 206) goto L80;
    L69:
        if (r7.contains("text/html") == true) goto L76;
        r1.url = r11;
        r1.size = parseTotalLength(r4);
        r1.modified = r4.getLastModified();
        r1.sha256 = "";
        String r15 = r4.getHeaderField("ETag");
        r4.disconnect();
        if (TextUtils.isEmpty(r15) == true) goto L73;
        String r16 = "e:" + r15;
    L74:
        r1.fingerprint = r16;
        return r1;
    L73:
        r16 = "m:" + r1.modified + ":" + r1.size;
        goto L74
    L76:
        r4.disconnect();
        throw new Exception(IosgramConfig.t("По ссылке открылась веб-страница вместо прямой загрузки APK", "Link returned an HTML web page instead of a direct APK"));
    L25:
        if (r7.contains("json") == true) goto L27;
        r6 = false;
        goto L27
    L22:
        r7 = r4.getContentType().toLowerCase(Locale.US);
        goto L23
    L5:
        r3 = "HEAD";
        goto L6
    }

    private static File apkFile() {
        File r0 = new File(ApplicationLoader.getFilesDirFixed(), "cache");
        if (r0.exists() == true) goto L6;
        r0.mkdirs();
    L6:
        return new File(r0, "iosgram_update.apk");
    }

    public static void cancelDownload() {
        cancel = true;
    }

    private static String toHex(byte[] r6) {
        StringBuilder r0 = new StringBuilder(r6.length << 1);
        int r1 = r6.length;
        int r2 = 0;
    L3:
        if (r2 >= r1) goto L6;
        byte r3 = r6[r2];
        r0.append(Character.forDigit((r3 >> 4) & 15, 16));
        r0.append(Character.forDigit(r3 & 15, 16));
        r2 = r2 + 1;
        goto L3
    L6:
        return r0.toString();
    }

    public static void download() {
        final Info r0 = available;
        if (r0 != null) goto L5;
        return;
    L5:
        if (state == 4) goto L9;
        state = 4;
        progress = 0.0f;
        downloadedBytes = 0;
        totalBytes = Math.max(0, r0.size);
        cancel = false;
        error = null;
        notifyChanged();
        Utilities.globalQueue.postRunnable(new IosgramUpdates$$ExternalSyntheticLambda5(r0));
        return;
    }

    static /* synthetic */ void lambda$download$4(final Info r23) {
        File r3 = apkFile();
        File r4 = new File(r3.getAbsolutePath() + ".part");
        HttpURLConnection r5 = open(r23.url, "GET", false);     // Catch: Throwable -> L83 InterruptedException -> L89
        if (r5.getResponseCode() >= 200) goto L6;
    L81:
        int r0 = r5.getResponseCode();     // Catch: Throwable -> L83 InterruptedException -> L89
        r5.disconnect();     // Catch: Throwable -> L83 InterruptedException -> L89
        throw new Exception("HTTP " + r0);     // Catch: Throwable -> L83 InterruptedException -> L89
    L6:
        if (r5.getResponseCode() >= 300) goto L81;
        long r10 = 0;
        if (PhotoViewer$$ExternalSyntheticApiModelOutline0.m(r5) <= 0) goto L10;
        long r8 = PhotoViewer$$ExternalSyntheticApiModelOutline0.m(r5);     // Catch: Throwable -> L83 InterruptedException -> L89
    L11:
        totalBytes = Math.max(0, r8);     // Catch: Throwable -> L83 InterruptedException -> L89
        if (TextUtils.isEmpty(r23.sha256) == true) goto L15;
        MessageDigest r2 = MessageDigest.getInstance("SHA-256");     // Catch: Throwable -> L83 InterruptedException -> L89
    L100:
        InputStream r12 = r5.getInputStream();     // Catch: Throwable -> L78
        FileOutputStream r13 = new FileOutputStream(r4);     // Catch: Throwable -> L70
        byte[] r14 = new byte[65536];     // Catch: Throwable -> L63
        long r15 = 0;
        long r17 = 0;
    L20:
        int r6 = r12.read(r14);     // Catch: Throwable -> L63
        if (r6 <= 0) goto L37;
        if (cancel == true) goto L36;
        r13.write(r14, 0, r6);     // Catch: Throwable -> L63
        if (r2 == null) goto L27;
        r2.update(r14, 0, r6);     // Catch: Throwable -> L63
    L27:
        long r19 = r10;
        long r11 = ((long) r6) + r15;     // Catch: Throwable -> L63
        downloadedBytes = r11;     // Catch: Throwable -> L63
        if ((System.currentTimeMillis() - r17) <= 120) goto L34;
        r17 = System.currentTimeMillis();     // Catch: Throwable -> L63
        if (r8 <= r19) goto L32;
        final float r7 = Math.min(1.0f, r11 / r8);     // Catch: Throwable -> L63
    L33:
        AndroidUtilities.runOnUIThread(new IosgramUpdates$$ExternalSyntheticLambda1(r7));     // Catch: Throwable -> L63
        goto L34
    L32:
        r7 = 0.0f;
    L34:
        r15 = r11;
        r10 = r19;
        goto L20
    L36:
        throw new InterruptedException();     // Catch: Throwable -> L63
    L37:
        r13.getFD().sync();     // Catch: Throwable -> L63
        r13.close();     // Catch: Throwable -> L70
        if (r12 == null) goto L41;
        r12.close();     // Catch: Throwable -> L78
    L41:
        r5.disconnect();     // Catch: Throwable -> L83 InterruptedException -> L89
        if (r2 != null) goto L44;
    L47:
        PackageInfo r9 = ApplicationLoader.applicationContext.getPackageManager().getPackageArchiveInfo(r4.getAbsolutePath(), 0);     // Catch: Throwable -> L83 InterruptedException -> L89
        if (r9 == null) goto L62;
        if (ApplicationLoader.applicationContext.getPackageName().equals(r9.packageName) == false) goto L60;
        if (r3.exists() == false) goto L55;
        r3.delete();     // Catch: Throwable -> L83 InterruptedException -> L89
    L55:
        if (r4.renameTo(r3) == false) goto L58;
        final String r16 = null;
    L90:
        if (r16 == null) goto L92;
        r4.delete();
    L92:
        AndroidUtilities.runOnUIThread(new IosgramUpdates$$ExternalSyntheticLambda2(r16, r23));
        return;
    L58:
        throw new Exception(IosgramConfig.t("Не удалось сохранить файл", "Could not save the file"));     // Catch: Throwable -> L83 InterruptedException -> L89
    L60:
        throw new Exception(IosgramConfig.t("Это APK другого приложения (" + r9.packageName + ")", "This APK is another app (" + r9.packageName + ")"));     // Catch: Throwable -> L83 InterruptedException -> L89
    L62:
        throw new Exception(IosgramConfig.t("Файл по ссылке — не APK", "The file is not an APK"));     // Catch: Throwable -> L83 InterruptedException -> L89
    L44:
        if (toHex(r2.digest()).equalsIgnoreCase(r23.sha256) == true) goto L47;
        throw new Exception(IosgramConfig.t("Контрольная сумма SHA-256 не совпала", "SHA-256 checksum mismatch"));     // Catch: Throwable -> L83 InterruptedException -> L89
    L63:
        th = move-exception;
        r13.close();     // Catch: Throwable -> L67
    L106:
        throw th;     // Catch: Throwable -> L70
    L67:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L70
        throw th;     // Catch: Throwable -> L70
    L70:
        th = move-exception;
        if (r12 == null) goto L107;
        r12.close();     // Catch: Throwable -> L75
    L108:
        throw th;     // Catch: Throwable -> L78
    L75:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L78
        throw th;     // Catch: Throwable -> L78
    L107:
        throw th;     // Catch: Throwable -> L78
    L78:
        th = move-exception;
        r5.disconnect();     // Catch: Throwable -> L83 InterruptedException -> L89
        throw th;     // Catch: Throwable -> L83 InterruptedException -> L89
    L15:
        r2 = null;
        goto L100
    L10:
        r8 = r23.size;     // Catch: Throwable -> L83 InterruptedException -> L89
    L89:
        r16 = "";
    L83:
        th = move-exception;
        FileLog.e(th);
        if (th.getMessage() != null) goto L87;
        String r1 = th.getClass().getSimpleName();
    L88:
        r16 = r1;
        goto L90
    L87:
        r1 = th.getMessage();
        goto L88
    }

    static /* synthetic */ void lambda$download$2(float r0) {
        progress = r0;
        notifyChanged();
    }

    static /* synthetic */ void lambda$download$3(String r1, Info r2) {
        if (r1 != null) goto L5;
        progress = 1.0f;
        prefs().edit().putString("upd_file_fp", r2.fingerprint).apply();
        state = 5;
    L8:
        notifyChanged();
        return;
    L5:
        if (r1.isEmpty() == false) goto L7;
        progress = 0.0f;
        downloadedBytes = 0;
        state = 3;
        goto L8
    L7:
        state = 6;
        error = r1;
        goto L8
    }

    public static boolean install(Activity r6) {
        File r1 = apkFile();
        if (r6 != null) goto L5;
    L28:
        return false;
    L5:
        if (r1.exists() == false) goto L28;
        if (Build.VERSION.SDK_INT < 26) goto L29;
        if (ImageLoader$7$.ExternalSyntheticApiModelOutline0.m(r6.getPackageManager()) == true) goto L29;
        r6.startActivity(new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + r6.getPackageName())));     // Catch: Throwable -> L12
    L14:
        return false;
    L12:
        th = move-exception;
        FileLog.e(th);
    L29:
    L25:
        th = move-exception;
        FileLog.e(th);
        error = th.getMessage();
        state = 6;
        notifyChanged();
        return true;
    L17:
        if (Build.VERSION.SDK_INT < 24) goto L19;
        Uri r2 = FileProvider.getUriForFile(r6, ApplicationLoader.getApplicationId() + ".provider", r1);     // Catch: Throwable -> L25
    L20:
        Intent r3 = new Intent("android.intent.action.VIEW");     // Catch: Throwable -> L25
        r3.setDataAndType(r2, "application/vnd.android.package-archive");     // Catch: Throwable -> L25
        r3.addFlags(268435457);     // Catch: Throwable -> L25
        if (available == null) goto L23;
        prefs().edit().putString("upd_pending_fp", available.fingerprint).putLong("upd_pending_at", System.currentTimeMillis()).apply();     // Catch: Throwable -> L25
    L23:
        r6.startActivity(r3);     // Catch: Throwable -> L25
        return true;
    L19:
        r2 = Uri.fromFile(r1);     // Catch: Throwable -> L25
        goto L20
    }

    public static void maybeAutoCheck() {
    L10:
        th = move-exception;
        FileLog.e(th);
        return;
    L3:
        if (autoCheck() == true) goto L5;
        return;
    L5:
        if (TextUtils.isEmpty(url()) == false) goto L7;
        return;
    L7:
        if ((System.currentTimeMillis() - lastCheck()) < 86400000) goto L17;
        check(new IosgramUpdates$$ExternalSyntheticLambda4());     // Catch: Throwable -> L10
        return;
    }

    static /* synthetic */ void lambda$maybeAutoCheck$6() {
        int r0 = state;
        if (r0 != 3) goto L5;
    L6:
        final BaseFragment r1 = LaunchActivity.getLastFragment();
        if (r1 != null) goto L9;
        return;
    L9:
        if ((r1 instanceof IosgramUpdateActivity) == true) goto L14;
        BulletinFactory.of(r1).createSimpleBulletin(R$raw.info, IosgramConfig.t("Доступно обновление iOSgram", "iOSgram update available"), IosgramConfig.t("Открыть", "Open"), new IosgramUpdates$$ExternalSyntheticLambda0(r1)).show();
        return;
    L14:
        return;
    L5:
        if (r0 == 5) goto L6;
    }

    static /* synthetic */ void lambda$maybeAutoCheck$5(BaseFragment r1) {
        r1.presentFragment(new IosgramUpdateActivity());
    }
}
