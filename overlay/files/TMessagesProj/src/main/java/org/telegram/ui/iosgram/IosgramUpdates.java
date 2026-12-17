package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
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
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.blur3.drawable.GlassRim;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.iv.RichTextStyle;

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
    private static float progress;
    private static volatile long totalBytes;
    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private static int state = 0;

    public static final class Info {
        public String fingerprint;
        public long modified;
        public String notes;
        public String sha256;
        public long size;
        public String url;
        public String version;
    }

    public interface Listener {
        void onUpdateStateChanged();
    }

    private IosgramUpdates() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(IosgramChatMenu.S_IOSGRAM, 0);
    }

    public static void addListener(Listener listener) {
        listeners.addIfAbsent(listener);
    }

    public static void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    private static void notifyChanged() {
        Iterator<Listener> it = listeners.iterator();
        while (it.hasNext()) {
            it.next().onUpdateStateChanged();
        }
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

    public static void setUrl(String str) {
        prefs().edit().putString("upd_url", str == null ? "" : str.trim()).apply();
        available = null;
        state = 0;
        notifyChanged();
    }

    public static boolean autoCheck() {
        return prefs().getBoolean("upd_auto", false);
    }

    public static void setAutoCheck(boolean z) {
        prefs().edit().putBoolean("upd_auto", z).apply();
    }

    public static long lastCheck() {
        return prefs().getLong("upd_last_check", 0L);
    }

    public static String versionName() {
        try {
            return (Build.VERSION.SDK_INT >= 33 ? ApplicationLoader.applicationContext.getPackageManager().getPackageInfo(ApplicationLoader.applicationContext.getPackageName(), PackageManager.PackageInfoFlags.of(0L)) : ApplicationLoader.applicationContext.getPackageManager().getPackageInfo(ApplicationLoader.applicationContext.getPackageName(), 0)).versionName;
        } catch (Exception unused) {
            return "";
        }
    }

    private static void settlePending() {
        String string = prefs().getString("upd_pending_fp", null);
        if (string != null) {
            try {
                if ((Build.VERSION.SDK_INT >= 33 ? ApplicationLoader.applicationContext.getPackageManager().getPackageInfo(ApplicationLoader.applicationContext.getPackageName(), PackageManager.PackageInfoFlags.of(0L)) : ApplicationLoader.applicationContext.getPackageManager().getPackageInfo(ApplicationLoader.applicationContext.getPackageName(), 0)).lastUpdateTime > prefs().getLong("upd_pending_at", 0L)) {
                    prefs().edit().putString("upd_installed_fp", string).remove("upd_pending_fp").remove("upd_pending_at").apply();
                }
            } catch (Exception unused) {
            }
        }
    }

    private static String installedFingerprint() {
        settlePending();
        return prefs().getString("upd_installed_fp", "v:" + IosgramConfig.STAGE);
    }

    public static boolean isChecking() {
        return state == 1;
    }

    public static void check(final Runnable runnable) {
        int i;
        final String strUrl = url();
        if (TextUtils.isEmpty(strUrl) || (i = state) == 1 || i == 4) {
            if (runnable != null) {
                runnable.run();
            }
        } else {
            state = 1;
            error = null;
            notifyChanged();
            Utilities.globalQueue.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramUpdates$$ExternalSyntheticLambda3
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramUpdates.lambda_check_1(strUrl, runnable);
                }
            });
        }
    }

    static void lambda_check_1(String str, final Runnable runnable) {
        String err;
        Info fetched = null;
        try {
            fetched = fetch(str);
            err = null;
        } catch (Throwable th) {
            FileLog.e(th);
            err = th.getMessage() == null ? th.getClass().getSimpleName() : th.getMessage();
        }
        final String simpleName = err;
        final Info infoFetch = fetched;
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramUpdates$$ExternalSyntheticLambda6
            @Override // java.lang.Runnable
            public final void run() {
                IosgramUpdates.lambda_check_0(simpleName, infoFetch, runnable);
            }
        });
    }

    static void lambda_check_0(String str, Info info, Runnable runnable) {
        prefs().edit().putLong("upd_last_check", System.currentTimeMillis()).apply();
        if (str != null || info == null) {
            state = 6;
            if (str == null) {
                str = IosgramConfig.t("Не удалось прочитать ответ", "Could not read the response");
            }
            error = str;
            available = null;
        } else if (info.fingerprint.equals(installedFingerprint()) || "v:33e".equalsIgnoreCase(info.fingerprint)) {
            state = 2;
            available = null;
        } else {
            available = info;
            state = (apkFile().exists() && info.fingerprint.equals(prefs().getString("upd_file_fp", ""))) ? 5 : 3;
        }
        notifyChanged();
        if (runnable != null) {
            runnable.run();
        }
    }

    private static URL requireHttpsUrl(String value) throws Exception {
        final URL url = new URL(value);
        if (!"https".equalsIgnoreCase(url.getProtocol()) || TextUtils.isEmpty(url.getHost())
                || !TextUtils.isEmpty(url.toURI().getUserInfo())) {
            throw new Exception(IosgramConfig.t("Источник обновления и все перенаправления должны использовать HTTPS", "Update sources and redirects must use HTTPS"));
        }
        return url;
    }

    private static HttpURLConnection open(String str, String str2, boolean z) throws Exception {
        URL current = requireHttpsUrl(str);
        String method = str2;
        for (int i = 0; i < 6; i++) {
            final HttpURLConnection connection = (HttpURLConnection) current.openConnection();
            try {
                connection.setRequestMethod(method);
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(25000);
                connection.setRequestProperty("User-Agent", "iOSgram-Updater/" + IosgramConfig.STAGE);
                if (z && "GET".equalsIgnoreCase(method)) {
                    connection.setRequestProperty("Range", "bytes=0-0");
                }
                final int responseCode = connection.getResponseCode();
                if (responseCode < 300 || responseCode >= 400) {
                    return connection;
                }
                final String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (TextUtils.isEmpty(location)) {
                    throw new Exception("HTTP " + responseCode);
                }
                current = requireHttpsUrl(new URL(current, location).toString());
                if (responseCode == 303 && !"HEAD".equalsIgnoreCase(method)) {
                    method = "GET";
                }
            } catch (Exception e) {
                connection.disconnect();
                throw e;
            }
        }
        throw new Exception(IosgramConfig.t("Слишком много перенаправлений", "Too many redirects"));
    }

    private static long parseTotalLength(HttpURLConnection httpURLConnection) {
        int iLastIndexOf;
        int i;
        String headerField = httpURLConnection.getHeaderField("Content-Range");
        if (headerField != null && (iLastIndexOf = headerField.lastIndexOf(47)) >= 0 && (i = iLastIndexOf + 1) < headerField.length()) {
            try {
                return Long.parseLong(headerField.substring(i).trim());
            } catch (NumberFormatException unused) {
            }
        }
        return httpURLConnection.getContentLengthLong();
    }

    private static Info fetch(String str) throws Exception {
        boolean zEndsWith = str.toLowerCase(Locale.US).split("\\?")[0].endsWith(".json");
        HttpURLConnection httpURLConnectionOpen = open(str, zEndsWith ? "GET" : "HEAD", false);
        int responseCode = httpURLConnectionOpen.getResponseCode();
        boolean z = true;
        if (!zEndsWith && (responseCode == 403 || responseCode == 405 || responseCode == 501)) {
            httpURLConnectionOpen.disconnect();
            httpURLConnectionOpen = open(str, "GET", true);
            responseCode = httpURLConnectionOpen.getResponseCode();
        }
        if (responseCode < 200 || responseCode >= 300) {
            httpURLConnectionOpen.disconnect();
            throw new Exception("HTTP " + responseCode);
        }
        String lowerCase = httpURLConnectionOpen.getContentType() == null ? "" : httpURLConnectionOpen.getContentType().toLowerCase(Locale.US);
        if (!zEndsWith && !lowerCase.contains("json")) {
            z = false;
        }
        Info info = new Info();
        if (z) {
            if (!"GET".equalsIgnoreCase(httpURLConnectionOpen.getRequestMethod()) || httpURLConnectionOpen.getResponseCode() == 206) {
                httpURLConnectionOpen.disconnect();
                httpURLConnectionOpen = open(str, "GET", false);
                if (httpURLConnectionOpen.getResponseCode() < 200 || httpURLConnectionOpen.getResponseCode() >= 300) {
                    int responseCode2 = httpURLConnectionOpen.getResponseCode();
                    httpURLConnectionOpen.disconnect();
                    throw new Exception("HTTP " + responseCode2);
                }
            }
            final URL manifestUrl = httpURLConnectionOpen.getURL();
            try {
                InputStream inputStream = httpURLConnectionOpen.getInputStream();
                try {
                    ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                    byte[] bArr = new byte[8192];
                    while (true) {
                        int i = inputStream.read(bArr);
                        if (i <= 0 || byteArrayOutputStream.size() >= 262144) {
                            break;
                        }
                        byteArrayOutputStream.write(bArr, 0, i);
                    }
                    String string = byteArrayOutputStream.toString("UTF-8");
                    if (inputStream != null) {
                        inputStream.close();
                    }
                    httpURLConnectionOpen.disconnect();
                    if (!string.trim().startsWith("{")) {
                        throw new Exception(IosgramConfig.t("Ответ сервера не является JSON-манифестом", "Response is not a JSON manifest"));
                    }
                    JSONObject jSONObject = new JSONObject(string.trim());
                    info.version = jSONObject.optString("version", jSONObject.optString("tag_name", "")).trim();
                    info.url = requireHttpsUrl(new URL(manifestUrl, jSONObject.getString("url")).toString()).toString();
                    info.notes = jSONObject.optString("notes", jSONObject.optString("changelog", ""));
                    info.sha256 = jSONObject.optString("sha256", "").trim().toLowerCase(Locale.US);
                    info.size = jSONObject.optLong("size", 0L);
                    info.fingerprint = "v:" + info.version;
                    if (TextUtils.isEmpty(info.version)) {
                        throw new Exception(IosgramConfig.t("В манифесте нет поля «version»", "The manifest has no “version”"));
                    }
                    if (!info.sha256.matches("[0-9a-f]{64}")) {
                        throw new Exception(IosgramConfig.t("В JSON-манифесте должен быть корректный SHA-256 APK", "The JSON manifest must contain a valid APK SHA-256"));
                    }
                    return info;
                } catch (Throwable th) {
                    if (inputStream != null) {
                        try {
                            inputStream.close();
                        } catch (Throwable th2) {
                            th.addSuppressed(th2);
                        }
                    }
                    throw th;
                }
            } catch (Throwable th3) {
                httpURLConnectionOpen.disconnect();
                throw th3;
            }
        }
        if (lowerCase.contains("text/html")) {
            httpURLConnectionOpen.disconnect();
            throw new Exception(IosgramConfig.t("По ссылке открылась веб-страница вместо JSON-манифеста", "Link returned an HTML page instead of a JSON manifest"));
        }
        httpURLConnectionOpen.disconnect();
        throw new Exception(IosgramConfig.t("Используйте HTTPS JSON-манифест с полями version, url и sha256", "Use an HTTPS JSON manifest with version, url, and sha256 fields"));
    }

    private static File apkFile() {
        File file = new File(ApplicationLoader.getFilesDirFixed(), "cache");
        if (!file.exists()) {
            file.mkdirs();
        }
        return new File(file, "iosgram_update.apk");
    }

    public static void cancelDownload() {
        cancel = true;
    }

    private static String toHex(byte[] bArr) {
        StringBuilder sb = new StringBuilder(bArr.length << 1);
        for (byte b : bArr) {
            sb.append(Character.forDigit((b >> 4) & 15, 16));
            sb.append(Character.forDigit(b & 15, 16));
        }
        return sb.toString();
    }

    private static int signingInfoFlags() {
        return Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
    }

    private static boolean sameSignatureSet(android.content.pm.Signature[] first, android.content.pm.Signature[] second) {
        if (first == null || second == null || first.length != second.length) return false;
        for (android.content.pm.Signature signature : first) {
            boolean found = false;
            for (android.content.pm.Signature candidate : second) {
                if (java.util.Arrays.equals(signature.toByteArray(), candidate.toByteArray())) {
                    found = true;
                    break;
                }
            }
            if (!found) return false;
        }
        return true;
    }

    private static boolean historyExtends(android.content.pm.Signature[] installed, android.content.pm.Signature[] candidate) {
        if (installed == null || candidate == null || installed.length == 0 || installed.length > candidate.length) return false;
        for (int i = 0; i < installed.length; i++) {
            if (!java.util.Arrays.equals(installed[i].toByteArray(), candidate[i].toByteArray())) return false;
        }
        return true;
    }

    private static boolean matchesInstalledSigningIdentity(PackageInfo archiveInfo) throws Exception {
        final String packageName = ApplicationLoader.applicationContext.getPackageName();
        if (archiveInfo == null || !packageName.equals(archiveInfo.packageName)) return false;
        final PackageManager pm = ApplicationLoader.applicationContext.getPackageManager();
        final PackageInfo installedInfo = pm.getPackageInfo(packageName, signingInfoFlags());
        if (Build.VERSION.SDK_INT < 28) {
            return sameSignatureSet(installedInfo.signatures, archiveInfo.signatures);
        }
        final android.content.pm.SigningInfo installedSigning = installedInfo.signingInfo;
        final android.content.pm.SigningInfo archiveSigning = archiveInfo.signingInfo;
        if (installedSigning == null || archiveSigning == null) return false;
        if (sameSignatureSet(installedSigning.getApkContentsSigners(), archiveSigning.getApkContentsSigners())) return true;
        if (installedSigning.hasMultipleSigners() || archiveSigning.hasMultipleSigners()) return false;
        return historyExtends(installedSigning.getSigningCertificateHistory(), archiveSigning.getSigningCertificateHistory());
    }

    public static void download() {
        final Info info = available;
        if (info == null || state == 4) {
            return;
        }
        state = 4;
        progress = GlassRim.LIGHT_TOP;
        downloadedBytes = 0L;
        totalBytes = Math.max(0L, info.size);
        cancel = false;
        error = null;
        notifyChanged();
        Utilities.globalQueue.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramUpdates$$ExternalSyntheticLambda5
            @Override // java.lang.Runnable
            public final void run() {
                IosgramUpdates.lambda_download_4(info);
            }
        });
    }

    static void lambda_download_4(final Info info) {
        String err = null;
        File fileApkFile = apkFile();
        File file = new File(fileApkFile.getAbsolutePath() + ".part");
        try {
            if (info == null || TextUtils.isEmpty(info.sha256) || !info.sha256.matches("[0-9a-f]{64}")) {
                throw new Exception(IosgramConfig.t("Для загрузки обязателен SHA-256 из JSON-манифеста", "A SHA-256 from the JSON manifest is required before download"));
            }
            HttpURLConnection httpURLConnectionOpen = open(info.url, "GET", false);
            if (httpURLConnectionOpen.getResponseCode() < 200 || httpURLConnectionOpen.getResponseCode() >= 300) {
                int responseCode = httpURLConnectionOpen.getResponseCode();
                httpURLConnectionOpen.disconnect();
                throw new Exception("HTTP " + responseCode);
            }
            long j = 0;
            long contentLengthLong = httpURLConnectionOpen.getContentLengthLong() > 0 ? httpURLConnectionOpen.getContentLengthLong() : info.size;
            totalBytes = Math.max(0L, contentLengthLong);
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            try {
                InputStream inputStream = httpURLConnectionOpen.getInputStream();
                try {
                    FileOutputStream fileOutputStream = new FileOutputStream(file);
                    try {
                        byte[] bArr = new byte[RichTextStyle.MARKED];
                        long j2 = 0;
                        long jCurrentTimeMillis = 0;
                        while (true) {
                            int i = inputStream.read(bArr);
                            if (i <= 0) {
                                fileOutputStream.getFD().sync();
                                fileOutputStream.close();
                                if (inputStream != null) {
                                    inputStream.close();
                                }
                                httpURLConnectionOpen.disconnect();
                                if (!toHex(messageDigest.digest()).equalsIgnoreCase(info.sha256)) {
                                    throw new Exception(IosgramConfig.t("Контрольная сумма SHA-256 не совпала", "SHA-256 checksum mismatch"));
                                }
                                final PackageManager packageManager = ApplicationLoader.applicationContext.getPackageManager();
                                final PackageInfo packageArchiveInfo = packageManager.getPackageArchiveInfo(file.getAbsolutePath(), signingInfoFlags());
                                if (packageArchiveInfo == null) {
                                    throw new Exception(IosgramConfig.t("Файл по ссылке — не APK", "The file is not an APK"));
                                }
                                if (!ApplicationLoader.applicationContext.getPackageName().equals(packageArchiveInfo.packageName)) {
                                    throw new Exception(IosgramConfig.t("Это APK другого приложения (" + packageArchiveInfo.packageName + ")", "This APK is another app (" + packageArchiveInfo.packageName + ")"));
                                }
                                if (!matchesInstalledSigningIdentity(packageArchiveInfo)) {
                                    throw new Exception(IosgramConfig.t("Подпись APK не совпадает с установленной подписью приложения", "APK signing identity does not match the installed app"));
                                }
                                if (fileApkFile.exists() && !fileApkFile.delete()) {
                                    throw new Exception(IosgramConfig.t("Не удалось заменить загруженный файл", "Could not replace the downloaded file"));
                                }
                                if (!file.renameTo(fileApkFile)) {
                                    throw new Exception(IosgramConfig.t("Не удалось сохранить файл", "Could not save the file"));
                                }
                                err = null;
                                break;
                            }
                            if (cancel) {
                                throw new InterruptedException();
                            }
                            fileOutputStream.write(bArr, 0, i);
                            if (messageDigest != null) {
                                messageDigest.update(bArr, 0, i);
                            }
                            long j3 = j;
                            long j4 = ((long) i) + j2;
                            downloadedBytes = j4;
                            if (System.currentTimeMillis() - jCurrentTimeMillis > 120) {
                                jCurrentTimeMillis = System.currentTimeMillis();
                                final float fMin = contentLengthLong > j3 ? Math.min(1.0f, j4 / contentLengthLong) : GlassRim.LIGHT_TOP;
                                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramUpdates$$ExternalSyntheticLambda1
                                    @Override // java.lang.Runnable
                                    public final void run() {
                                        IosgramUpdates.lambda_download_2(fMin);
                                    }
                                });
                            }
                            j2 = j4;
                            j = j3;
                        }
                    } catch (Throwable th) {
                        try {
                            fileOutputStream.close();
                            throw th;
                        } catch (Throwable th2) {
                            th.addSuppressed(th2);
                            throw th;
                        }
                    }
                } catch (Throwable th3) {
                    if (inputStream == null) {
                        throw th3;
                    }
                    try {
                        inputStream.close();
                        throw th3;
                    } catch (Throwable th4) {
                        th3.addSuppressed(th4);
                        throw th3;
                    }
                }
            } catch (Throwable th5) {
                httpURLConnectionOpen.disconnect();
                throw th5;
            }
        } catch (InterruptedException unused) {
            err = "";
        } catch (Throwable th6) {
            FileLog.e(th6);
            err = th6.getMessage() == null ? th6.getClass().getSimpleName() : th6.getMessage();
        }
        final String simpleName = err;
        if (simpleName != null) {
            file.delete();
        }
        AndroidUtilities.runOnUIThread(() -> IosgramUpdates.lambda_download_3(simpleName, info));
    }

    static void lambda_download_2(float f) {
        progress = f;
        notifyChanged();
    }

    static void lambda_download_3(String str, Info info) {
        if (str == null) {
            progress = 1.0f;
            prefs().edit().putString("upd_file_fp", info.fingerprint).apply();
            state = 5;
        } else if (str.isEmpty()) {
            progress = GlassRim.LIGHT_TOP;
            downloadedBytes = 0L;
            state = 3;
        } else {
            state = 6;
            error = str;
        }
        notifyChanged();
    }

    public static boolean install(Activity activity) {
        Uri uriFromFile;
        File fileApkFile = apkFile();
        if (activity == null || !fileApkFile.exists()) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
            try {
                activity.startActivity(new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + activity.getPackageName())));
            } catch (Throwable th) {
                FileLog.e(th);
            }
            return false;
        }
        try {
            if (Build.VERSION.SDK_INT >= 24) {
                uriFromFile = FileProvider.getUriForFile(activity, ApplicationLoader.getApplicationId() + ".provider", fileApkFile);
            } else {
                uriFromFile = Uri.fromFile(fileApkFile);
            }
            Intent intent = new Intent("android.intent.action.VIEW");
            intent.setDataAndType(uriFromFile, "application/vnd.android.package-archive");
            intent.addFlags(268435457);
            if (available != null) {
                prefs().edit().putString("upd_pending_fp", available.fingerprint).putLong("upd_pending_at", System.currentTimeMillis()).apply();
            }
            activity.startActivity(intent);
            return true;
        } catch (Throwable th2) {
            FileLog.e(th2);
            error = th2.getMessage();
            state = 6;
            notifyChanged();
            return true;
        }
    }

    public static void maybeAutoCheck() {
        try {
            if (!autoCheck() || TextUtils.isEmpty(url()) || System.currentTimeMillis() - lastCheck() < 86400000) {
                return;
            }
            check(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramUpdates$$ExternalSyntheticLambda4
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramUpdates.lambda_maybeAutoCheck_6();
                }
            });
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    static void lambda_maybeAutoCheck_6() {
        final BaseFragment lastFragment;
        int i = state;
        if ((i != 3 && i != 5) || (lastFragment = LaunchActivity.getLastFragment()) == null || (lastFragment instanceof IosgramUpdateActivity)) {
            return;
        }
        BulletinFactory.of(lastFragment).createSimpleBulletin(R.raw.info, IosgramConfig.t("Доступно обновление iOSgram", "iOSgram update available"), IosgramConfig.t("Открыть", "Open"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramUpdates$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                lastFragment.presentFragment(new IosgramUpdateActivity());
            }
        }).show();
    }
}
