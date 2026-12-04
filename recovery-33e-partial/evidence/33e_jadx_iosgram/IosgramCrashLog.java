package org.telegram.ui.iosgram;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.text.TextUtils;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ImageLoader$7$;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R$string;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosFonts$$ExternalSyntheticApiModelOutline1;
import org.telegram.utils.twidget.WidgetEngineService;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramCrashLog {
    private static final String FILE = "iosgram_last_crash.txt";
    private static final String KEY_COPIED_MTIME = "crash_copied_mtime";
    private static final String KEY_LAST_EXIT_TS = "last_exit_info_ts";
    private static final String KEY_PROMPTED_MTIME = "crash_prompted_mtime";
    private static final String PREFS_NAME = "iosgram_crash";
    private static volatile boolean installed;
    private static volatile Context sAppContext;
    private static volatile ClipboardManager sClipboard;
    private static volatile Handler sMainHandler;

    private IosgramCrashLog() {
    }

    public static void install(final Context r3) {
        if (installed == true) goto L21;
        if (r3 != null) goto L6;
        return;
    L6:
        if (Build.VERSION.SDK_INT < 28) goto L10;
        if (ImageLoader$7$.ExternalSyntheticApiModelOutline0.m$1() == false) goto L10;
        return;
    L10:
        if (WidgetEngineService.isEngineProcess() == true) goto L24;
        installed = true;
        if (r3.getApplicationContext() == null) goto L14;
        r3 = r3.getApplicationContext();
    L14:
        sAppContext = r3;
        sMainHandler = new Handler(Looper.getMainLooper());     // Catch: Throwable -> L18
        sClipboard = (ClipboardManager) r3.getSystemService("clipboard");     // Catch: Throwable -> L18
    L16:
        final File r0 = new File(r3.getFilesDir(), "iosgram_last_crash.txt");
        final Thread.UncaughtExceptionHandler r1 = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new IosgramCrashLog$$ExternalSyntheticLambda11(r3, r0, r1));
        checkHistoricalNativeExitAndSyncClipboard(r3, r0);
        return;
    L24:
        return;
    }

    static /* synthetic */ void lambda$install$0(Context r3, File r4, Thread.UncaughtExceptionHandler r5, Thread r6, Throwable r7) {
        String r0 = buildJavaCrashReport(r3, r6, r7);     // Catch: Throwable -> L8
        writeRawReport(r4, r0);     // Catch: Throwable -> L8
        if (copyToClipboardImmediate(r3, r0) == false) goto L5;
        crashPrefs(r3).edit().putLong("crash_copied_mtime", r4.lastModified()).commit();     // Catch: Throwable -> L8
    L5:
        if (r5 == null) goto L11;
        r5.uncaughtException(r6, r7);
        return;
    }

    private static SharedPreferences crashPrefs(Context r2) {
        if (r2 != null) goto L8;
        if (sAppContext == null) goto L6;
        r2 = sAppContext;
        goto L8
    L6:
        r2 = ApplicationLoader.applicationContext;
    L8:
        return r2.getSharedPreferences("iosgram_crash", 0);
    }

    private static boolean copyToClipboardImmediate(Context r3, String r4) {
        if (TextUtils.isEmpty(r4) == false) goto L17;
        return false;
    L17:
        ClipboardManager r0 = sClipboard;     // Catch: Throwable -> L16
        if (r0 != null) goto L11;
        if (r3 == null) goto L11;
        if (Looper.myLooper() == null) goto L11;
        r0 = (ClipboardManager) r3.getSystemService("clipboard");     // Catch: Throwable -> L16
        sClipboard = r0;     // Catch: Throwable -> L16
    L11:
        if (r0 == null) goto L15;
        r0.setPrimaryClip(ClipData.newPlainText("iOSgram Crash Log", r4));     // Catch: Throwable -> L16
        return true;
    L15:
        return false;
    }

    private static void checkHistoricalNativeExitAndSyncClipboard(final Context r2, final File r3) {
        Thread r0 = new Thread(new IosgramCrashLog$$ExternalSyntheticLambda19(r3, r2), "iosgram-crash-sync");
        r0.setDaemon(true);
        r0.start();
    }

    static /* synthetic */ void lambda$checkHistoricalNativeExitAndSyncClipboard$2(File r13, final Context r14) {
        if (r13.exists() == false) goto L15;
        if (r13.length() <= 0) goto L15;
        String r1 = readSavedReport(r14);     // Catch: Throwable -> L56
        if (r1 == null) goto L15;
        if (r1.contains("WidgetEngineService") == false) goto L12;
    L13:
        r13.delete();     // Catch: Throwable -> L56
        goto L15
    L12:
        if (r1.contains(":widgets:") == true) goto L13;
    L15:
        if (Build.VERSION.SDK_INT < 30) goto L45;
        ActivityManager r2 = (ActivityManager) r14.getSystemService("activity");     // Catch: Throwable -> L56
        if (r2 == null) goto L45;
        List r3 = IosFonts$$ExternalSyntheticApiModelOutline1.m(r2, r14.getPackageName(), 0, 8);     // Catch: Throwable -> L56
        if (r3 == null) goto L45;
        if (r3.isEmpty() == true) goto L45;
        String r4 = r14.getPackageName();     // Catch: Throwable -> L56
        SharedPreferences r5 = crashPrefs(r14);     // Catch: Throwable -> L56
        long r6 = r5.getLong("last_exit_info_ts", 0);     // Catch: Throwable -> L56
        Iterator r7 = r3.iterator();     // Catch: Throwable -> L56
    L24:
        if (r7.hasNext() == false) goto L45;
        ApplicationExitInfo r8 = IosFonts$$ExternalSyntheticApiModelOutline1.m(r7.next());     // Catch: Throwable -> L56
        if (r8 == null) goto L24;
        if (TextUtils.equals(r4, IosFonts$$ExternalSyntheticApiModelOutline1.m3630m$2(r8)) == false) goto L24;
        int r9 = IosFonts$$ExternalSyntheticApiModelOutline1.m(r8);     // Catch: Throwable -> L56
        long r10 = IosFonts$$ExternalSyntheticApiModelOutline1.m3608m(r8);     // Catch: Throwable -> L56
        if (r10 <= r6) goto L45;
        if (r9 == 5) goto L37;
        if (r9 == 4) goto L37;
        if (r9 != 6) goto L24;
    L37:
        r5.edit().putLong("last_exit_info_ts", r10).apply();     // Catch: Throwable -> L56
        if (r13.exists() == true) goto L40;
    L43:
        writeRawReport(r13, buildExitInfoReport(r14, r8));     // Catch: Throwable -> L56
        goto L45
    L40:
        if (r13.length() <= 0) goto L43;
        if (Math.abs(r13.lastModified() - r10) >= 10000) goto L43;
    L45:
        if (r13.exists() == true) goto L47;
        return;
    L47:
        if (r13.length() <= 0) goto L71;
        final long r11 = r13.lastModified();     // Catch: Throwable -> L56
        final SharedPreferences r12 = crashPrefs(r14);     // Catch: Throwable -> L56
        if (r12.getLong("crash_copied_mtime", 0) >= r11) goto L72;
        final String r15 = readSavedReport(r14);     // Catch: Throwable -> L56
        if (TextUtils.isEmpty(r15) == false) goto L53;
        return;
    L53:
        if (sMainHandler == null) goto L74;
        sMainHandler.post(new IosgramCrashLog$$ExternalSyntheticLambda12(r14, r15, r12, r11));     // Catch: Throwable -> L56
        return;
    L74:
        return;
    L72:
        return;
    L71:
        return;
    }

    static /* synthetic */ void lambda$checkHistoricalNativeExitAndSyncClipboard$1(Context r0, String r1, SharedPreferences r2, long r3) {
        if (copyToClipboardImmediate(r0, r1) == false) goto L6;
        r2.edit().putLong("crash_copied_mtime", r3).apply();
        return;
    }

    private static String buildJavaCrashReport(Context r5, Thread r6, Throwable r7) {
        StringWriter r0 = new StringWriter(8192);
        PrintWriter r1 = new PrintWriter(r0);
        appendHeader(r1, r5, new Date());
        StringBuilder r8 = new StringBuilder("Thread: ");
        if (r6 == null) goto L5;
        String r9 = r6.getName() + " (id=" + r6.getId() + ")";
    L6:
        r8.append(r9);
        r1.println(r8.toString());
        r1.println();
        if (r7 == null) goto L9;
        r7.printStackTrace(r1);
    L9:
        String r10 = captureOwnPidLogcatTail(350);
        if (TextUtils.isEmpty(r10) == true) goto L12;
        r1.println();
        r1.println("--- Recent logcat (own PID) ---");
        r1.print(r10);
    L12:
        r1.flush();
        String r11 = r0.toString();
        if (r11.length() > 28000) goto L15;
        return r11;
    L15:
        return r11.substring(0, 28000) + "\n…";
    L5:
        r9 = "?";
        goto L6
    }

    private static String buildExitInfoReport(Context r7, ApplicationExitInfo r8) {
        StringWriter r0 = new StringWriter(8192);
        PrintWriter r1 = new PrintWriter(r0);
        if (Build.VERSION.SDK_INT < 30) goto L28;
        appendHeader(r1, r7, new Date(IosFonts$$ExternalSyntheticApiModelOutline1.m3608m(r8)));
        r1.println("Native/System Exit Reason: " + IosFonts$$ExternalSyntheticApiModelOutline1.m(r8) + " (status=" + IosFonts$$ExternalSyntheticApiModelOutline1.m$1(r8) + ")");
        r1.println("Process: " + IosFonts$$ExternalSyntheticApiModelOutline1.m3630m$2(r8) + " (pid=" + IosFonts$$ExternalSyntheticApiModelOutline1.m$2(r8) + ", pss=" + IosFonts$$ExternalSyntheticApiModelOutline1.m3624m$1(r8) + " KB)");
        if (TextUtils.isEmpty(IosFonts$$ExternalSyntheticApiModelOutline1.m3626m$1(r8)) == true) goto L7;
        r1.println("Description: " + IosFonts$$ExternalSyntheticApiModelOutline1.m3626m$1(r8));
    L7:
        r1.println("Summary: " + IosFonts$$ExternalSyntheticApiModelOutline1.m3617m(r8));
        InputStream r9 = IosFonts$$ExternalSyntheticApiModelOutline1.m3616m(r8);     // Catch: Throwable -> L30
        if (r9 != null) goto L33;
    L26:
        if (r9 == null) goto L28;
        r9.close();     // Catch: Throwable -> L30
        goto L28
    L33:
        ByteArrayOutputStream r10 = new ByteArrayOutputStream();     // Catch: Throwable -> L19
        byte[] r2 = new byte[4096];     // Catch: Throwable -> L19
        int r4 = 0;
    L11:
        int r5 = r9.read(r2);     // Catch: Throwable -> L19
        if (r5 <= 0) goto L16;
        if (r4 >= 18000) goto L16;
        int r6 = Math.min(r5, 18000 - r4);     // Catch: Throwable -> L19
        r10.write(r2, 0, r6);     // Catch: Throwable -> L19
        r4 = r4 + r6;     // Catch: Throwable -> L19
    L16:
        if (r4 <= 0) goto L26;
        r1.println();     // Catch: Throwable -> L19
        r1.println("--- Process Exit Trace ---");     // Catch: Throwable -> L19
        r1.println(new String(r10.toByteArray(), StandardCharsets.UTF_8));     // Catch: Throwable -> L19
    L19:
        th = move-exception;
        if (r9 != null) goto L31;
    L25:
        throw th;     // Catch: Throwable -> L30
    L31:
        r9.close();     // Catch: Throwable -> L23
    L23:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L30
    L28:
        r1.flush();
        return r0.toString();
    }

    private static void appendHeader(PrintWriter r4, Context r5, Date r6) {
        String r1 = "";
        if (r5 != null) goto L9;
    L6:
        r4.print("iOSgram 33e" + r1 + " — ");
        r4.println(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(r6));
        r4.println("Android " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + "), " + Build.MANUFACTURER + " " + Build.MODEL + " [" + Build.FINGERPRINT + "]");
        return;
    L9:
        PackageInfo r7 = r5.getPackageManager().getPackageInfo(r5.getPackageName(), 0);     // Catch: Throwable -> L8
        r1 = " v" + r7.versionName + " (" + r7.versionCode + ")";     // Catch: Throwable -> L8
        goto L6
    }

    private static String captureOwnPidLogcatTail(long r5) {
        final String[] r1 = new String[1];
        final int r2 = Process.myPid();
        Thread r3 = new Thread(new IosgramCrashLog$$ExternalSyntheticLambda13(r2, r1), "iosgram-logcat-tail");
        r3.setDaemon(true);
        r3.start();
        r3.join(r5);     // Catch: InterruptedException -> L6
    L5:
        return r1[0];
    }

    static /* synthetic */ void lambda$captureOwnPidLogcatTail$3(int r10, String[] r11) {
        Process r1 = null;
        r1 = new ProcessBuilder(new String[]{"logcat", "-d", "--pid=" + r10, "-v", "time", "-t", "70"}).redirectErrorStream(true).start();     // Catch: Throwable -> L13
        ByteArrayOutputStream r12 = new ByteArrayOutputStream(4096);     // Catch: Throwable -> L13
        InputStream r0 = r1.getInputStream();     // Catch: Throwable -> L13
        byte[] r2 = new byte[2048];     // Catch: Throwable -> L13
    L4:
        int r3 = r0.read(r2);     // Catch: Throwable -> L13
        if (r3 <= 0) goto L9;
        if (r12.size() >= 12000) goto L9;
        r12.write(r2, 0, Math.min(r3, 12000 - r12.size()));     // Catch: Throwable -> L13
    L9:
        r11[0] = new String(r12.toByteArray(), StandardCharsets.UTF_8);     // Catch: Throwable -> L13
        if (r1 == null) goto L21;
        r1.destroy();     // Catch: Throwable -> L16
        return;
    L21:
        return;
    L13:
        if (r1 == null) goto L22;
        r1.destroy();     // Catch: Throwable -> L16
        return;
    L22:
        return;
    }

    private static void writeRawReport(File r2, String r3) throws Exception {
        FileOutputStream r0 = new FileOutputStream(r2, false);
        r0.write(r3.getBytes(StandardCharsets.UTF_8));     // Catch: Throwable -> L6
        r0.getFD().sync();     // Catch: Throwable -> L6
        r0.close();
        return;
    L6:
        th = move-exception;
        r0.close();     // Catch: Throwable -> L9
    L11:
        throw th;
    L9:
        th = move-exception;
        th.addSuppressed(th);
        goto L11
    }

    private static File crashFile(Context r2) {
        if (r2 == null) goto L4;
    L7:
        if (r2 != null) goto L9;
        return null;
    L9:
        return new File(r2.getFilesDir(), "iosgram_last_crash.txt");
    L4:
        if (sAppContext == null) goto L6;
        r2 = sAppContext;
        goto L7
    L6:
        r2 = ApplicationLoader.applicationContext;
        goto L7
    }

    public static boolean hasSavedReport() {
        File r0 = crashFile(null);
        if (r0 != null) goto L5;
        return false;
    L5:
        if (r0.exists() == true) goto L7;
        return false;
    L7:
        if (r0.length() <= 0) goto L13;
        return true;
    L13:
        return false;
    }

    public static String readSavedReport() {
        return readSavedReport(null);
    }

    private static String readSavedReport(Context r6) {
        File r7 = crashFile(r6);
        if (r7 != null) goto L5;
    L27:
        return null;
    L5:
        if (r7.exists() == false) goto L27;
        if (r7.length() <= 0) goto L27;
        int r1 = (int) Math.min(r7.length(), 49152);     // Catch: Throwable -> L28
        byte[] r2 = new byte[r1];     // Catch: Throwable -> L28
        FileInputStream r3 = new FileInputStream(r7);     // Catch: Throwable -> L28
        int r4 = 0;
    L10:
        if (r4 >= r1) goto L15;
        int r5 = r3.read(r2, r4, r1 - r4);     // Catch: Throwable -> L21
        if (r5 <= 0) goto L15;
        r4 = r4 + r5;
    L21:
        th = move-exception;
        r3.close();     // Catch: Throwable -> L24
    L26:
        throw th;     // Catch: Throwable -> L28
    L24:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L28
    L15:
        if (r4 > 0) goto L18;
        r3.close();     // Catch: Throwable -> L28
        return null;
    L18:
        String r8 = new String(r2, 0, r4, StandardCharsets.UTF_8);     // Catch: Throwable -> L21
        r3.close();     // Catch: Throwable -> L28
        return r8;
        goto L27
    }

    public static void clearSavedReport() {
        File r0 = crashFile(null);
        if (r0 == null) goto L6;
        r0.delete();
        return;
    }

    public static void maybeShow(Activity r0) {
        offerIfPresent(r0);
    }

    public static void offerIfPresent(final Activity r11) {
        if (r11 == null) goto L37;
        File r0 = crashFile(r11);
        if (r0 != null) goto L6;
        return;
    L6:
        if (r0.exists() == true) goto L8;
        return;
    L8:
        if (r0.length() <= 0) goto L40;
        final long r9 = r0.lastModified();
        final SharedPreferences r8 = crashPrefs(r11);
        long r1 = r8.getLong("crash_prompted_mtime", 0);
        r1 = Math.max(r1, IosgramConfig.prefs().getLong("crash_prompted_mtime", 0));     // Catch: Throwable -> L33
    L12:
        if (r1 >= r9) goto L41;
        final String r7 = readSavedReport(r11);
        if (TextUtils.isEmpty(r7) == false) goto L16;
        return;
    L16:
        if (r7.contains("WidgetEngineService") == false) goto L18;
    L31:
        clearSavedReport();
        return;
    L18:
        if (r7.contains(":widgets:") == true) goto L31;
        Runnable r5 = new IosgramCrashLog$$ExternalSyntheticLambda17(r11, r7, r8, r9);
    L28:
        AndroidUtilities.runOnUIThread(r5, 100);
    L29:
        AndroidUtilities.runOnUIThread(new IosgramCrashLog$$ExternalSyntheticLambda18(r11, r8, r9), 350);
        return;
    L21:
        if (r11.getWindow() == null) goto L23;
        View r12 = r11.getWindow().getDecorView();     // Catch: Throwable -> L28
    L24:
        if (r12 == null) goto L26;
        r12.post(r5);     // Catch: Throwable -> L28
        goto L29
    L26:
        AndroidUtilities.runOnUIThread(r5, 100);     // Catch: Throwable -> L28
        goto L29
    L23:
        r12 = null;
        goto L24
    L41:
        return;
    L40:
        return;
    }

    static /* synthetic */ void lambda$offerIfPresent$4(Activity r1, String r2, SharedPreferences r3, long r4) {
        if (r1.isFinishing() == false) goto L5;
        return;
    L5:
        if (r1.isDestroyed() == true) goto L13;
        AndroidUtilities.addToClipboard(r2);     // Catch: Throwable -> L8
        r3.edit().putLong("crash_copied_mtime", r4).apply();     // Catch: Throwable -> L8
        Toast.makeText(r1, IosgramConfig.t("Лог сбоя скопирован в буфер обмена", "Crash log copied to clipboard"), 0).show();     // Catch: Throwable -> L8
        return;
    L8:
        copyToClipboardImmediate(r1, r2);
        return;
    }

    static /* synthetic */ void lambda$offerIfPresent$5(Activity r1, SharedPreferences r2, long r3) {
        if (r1.isFinishing() == false) goto L5;
        return;
    L5:
        if (r1.isDestroyed() == true) goto L14;
        r2.edit().putLong("crash_prompted_mtime", r3).apply();
        IosgramConfig.prefs().edit().putLong("crash_prompted_mtime", r3).apply();     // Catch: Throwable -> L10
    L8:
        showReportDialog(r1);
        return;
    }

    public static void showReportDialog(final Activity r5) {
        if (r5 != null) goto L4;
        return;
    L4:
        if (r5.isFinishing() == true) goto L19;
        final String r0 = readSavedReport(r5);
        if (TextUtils.isEmpty(r0) == false) goto L16;
        new AlertDialog.Builder(r5).setTitle(IosgramConfig.t("Отчёт о сбое", "Crash Report")).setMessage(IosgramConfig.t("Сохранённых отчётов о вылетах нет.", "No saved crash reports.")).setPositiveButton(LocaleController.getString(R$string.OK), null).show();
        return;
    L16:
        AndroidUtilities.addToClipboard(r0);     // Catch: Throwable -> L11
    L12:
        ScrollView r1 = new ScrollView(r5);
        int r2 = AndroidUtilities.dp(18.0f);
        r1.setPadding(r2, AndroidUtilities.dp(8.0f), r2, AndroidUtilities.dp(4.0f));
        TextView r3 = new TextView(r5);
        IosFonts.textViewSetTextSize(r3, 1, 11.5f);
        IosFonts.textViewSetTypeface(r3, IosFonts.typefaceMonospace());
        r3.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        r3.setTextIsSelectable(true);
        r3.setText(r0);
        r1.addView(r3);
        TextView r6 = (TextView) new AlertDialog.Builder(r5).setTitle(IosgramConfig.t("Отчёт о сбое iOSgram", "iOSgram Crash Report")).setMessage(IosgramConfig.t("В прошлый раз приложение завершилось с ошибкой. Лог уже автоматически скопирован в буфер обмена.", "The app closed unexpectedly last time. The crash log has already been copied to your clipboard.")).setView(r1, AndroidUtilities.dp(220.0f)).setPositiveButton(LocaleController.getString(R$string.Copy), new IosgramCrashLog$$ExternalSyntheticLambda14(r0, r5)).setNeutralButton(LocaleController.getString(R$string.ShareFile), new IosgramCrashLog$$ExternalSyntheticLambda15(r0, r5)).setNegativeButton(IosgramConfig.t("Очистить", "Clear"), new IosgramCrashLog$$ExternalSyntheticLambda16()).show().getButton(-2);
        if (r6 == null) goto L20;
        r6.setTextColor(Theme.getColor(Theme.key_text_RedBold));
        return;
    L20:
        return;
    L11:
        copyToClipboardImmediate(r5, r0);
        goto L12
    }

    static /* synthetic */ void lambda$showReportDialog$6(String r0, Activity r1, AlertDialog r2, int r3) {
        AndroidUtilities.addToClipboard(r0);
        Toast.makeText(r1, LocaleController.getString(R$string.TextCopied), 0).show();
    }

    static /* synthetic */ void lambda$showReportDialog$7(String r0, Activity r1, AlertDialog r2, int r3) {
        Intent r4 = new Intent("android.intent.action.SEND");     // Catch: Throwable -> L4
        r4.setType("text/plain");     // Catch: Throwable -> L4
        r4.putExtra("android.intent.extra.TEXT", r0);     // Catch: Throwable -> L4
        r1.startActivity(Intent.createChooser(r4, "iOSgram"));     // Catch: Throwable -> L4
        return;
    }

    static /* synthetic */ void lambda$showReportDialog$8(AlertDialog r0, int r1) {
        clearSavedReport();
    }
}
