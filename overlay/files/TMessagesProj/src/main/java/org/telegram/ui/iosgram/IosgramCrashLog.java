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
import android.util.TypedValue;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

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
import java.util.List;
import java.util.Locale;

/**
 * Crash reporter + automatic clipboard copier (33d):
 * 1. Immediately copies full crash stack trace + recent own-PID logcat tail to the system clipboard
 *    inside UncaughtExceptionHandler (via pre-cached main-thread ClipboardManager Binder handle).
 * 2. Persists report to iosgram_last_crash.txt (fsync) so it survives rapid startup crashes.
 * 3. Captures native crashes (SIGSEGV/SIGABRT) & ANRs on Android 11+ via ApplicationExitInfo.
 * 4. Re-ensures clipboard copy once LaunchActivity gains window focus (for strict Android 12-16 OEM
 *    clipboard focus policies) and displays a one-tap Crash Report dialog.
 */
public final class IosgramCrashLog {

    private static final String FILE = "iosgram_last_crash.txt";
    private static final String PREFS_NAME = "iosgram_crash";
    private static final String KEY_PROMPTED_MTIME = "crash_prompted_mtime";
    private static final String KEY_COPIED_MTIME = "crash_copied_mtime";
    private static final String KEY_LAST_EXIT_TS = "last_exit_info_ts";

    private static volatile boolean installed;
    private static volatile Context sAppContext;
    private static volatile ClipboardManager sClipboard;
    private static volatile Handler sMainHandler;

    private IosgramCrashLog() {}

    /**
     * 33h-fix3: isolated processes (the widget engine «:widgets», app-zygote forks) have no storage, so a Java crash
     * there reached the report only as «APP CRASH(EXCEPTION), trace=null». Android 11+ keeps up to 128 bytes of
     * process state in its ApplicationExitInfo — the exception and the top frames go there, the main process prints
     * them («Crash summary») with the exit record.
     */
    public static void installIsolated(Context app) {
        if (installed || app == null || Build.VERSION.SDK_INT < 30) return;
        installed = true;
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                final android.app.ActivityManager am = (android.app.ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) am.setProcessStateSummary(isolatedSummary(thread, error));
            } catch (Throwable ignore) {
            }
            if (prev != null) prev.uncaughtException(thread, error);
        });
    }

    static byte[] isolatedSummary(Thread thread, Throwable error) {
        Throwable root = error;
        for (int i = 0; i < 8 && root.getCause() != null && root.getCause() != root; i++) root = root.getCause();
        final StringBuilder sb = new StringBuilder(160);
        sb.append(root.getClass().getSimpleName());
        final String msg = root.getMessage();
        if (msg != null) sb.append(':').append(msg.length() > 40 ? msg.substring(0, 40) : msg);
        final StackTraceElement[] st = root.getStackTrace();
        int frames = 0;
        for (int i = 0; i < st.length && frames < 3; i++) {
            final String cls = st[i].getClassName();
            if (frames > 0 && !cls.startsWith("org.telegram")) continue;
            sb.append(" @").append(cls.substring(cls.lastIndexOf('.') + 1)).append('.').append(st[i].getMethodName()).append(':').append(st[i].getLineNumber());
            frames++;
        }
        sb.append(" [").append(thread.getName()).append(']');
        byte[] b = sb.toString().getBytes(StandardCharsets.UTF_8);
        if (b.length > 128) b = java.util.Arrays.copyOf(b, 128);
        return b;
    }

    public static void install(Context app) {
        if (installed || app == null) return;
        installed = true;
        final Context ctx = app.getApplicationContext() != null ? app.getApplicationContext() : app;
        sAppContext = ctx;
        try {
            sMainHandler = new Handler(Looper.getMainLooper());
            // Cache ClipboardManager on main thread so setPrimaryClip works from any crashing thread without Looper.prepare()
            sClipboard = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        } catch (Throwable ignore) {
        }

        final File target = new File(ctx.getFilesDir(), FILE);
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                final String report = buildJavaCrashReport(ctx, thread, error);
                writeRawReport(target, report);
                final boolean copiedNow = copyToClipboardImmediate(ctx, report);
                if (copiedNow) {
                    crashPrefs(ctx).edit().putLong(KEY_COPIED_MTIME, target.lastModified()).commit();
                }
            } catch (Throwable ignore) {
            }
            if (prev != null) {
                prev.uncaughtException(thread, error);
            }
        });

        // Early check: if a saved crash wasn't copied yet (or a native crash occurred in previous run), capture & copy early
        checkHistoricalNativeExitAndSyncClipboard(ctx, target);
    }

    private static SharedPreferences crashPrefs(Context ctx) {
        Context c = ctx != null ? ctx : (sAppContext != null ? sAppContext : ApplicationLoader.applicationContext);
        return c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static boolean copyToClipboardImmediate(Context ctx, String text) {
        if (TextUtils.isEmpty(text)) return false;
        try {
            ClipboardManager cm = sClipboard;
            if (cm == null && ctx != null && Looper.myLooper() != null) {
                cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                sClipboard = cm;
            }
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("iOSgram Crash Log", text));
                return true;
            }
        } catch (Throwable ignore) {
        }
        return false;
    }

    private static void checkHistoricalNativeExitAndSyncClipboard(Context ctx, File target) {
        Thread t = new Thread(() -> {
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
                    if (am != null) {
                        List<ApplicationExitInfo> exits = am.getHistoricalProcessExitReasons(ctx.getPackageName(), 0, 5);
                        if (exits != null && !exits.isEmpty()) {
                            SharedPreferences prefs = crashPrefs(ctx);
                            long lastRecordedTs = prefs.getLong(KEY_LAST_EXIT_TS, 0L);
                            for (ApplicationExitInfo info : exits) {
                                int reason = info.getReason();
                                long ts = info.getTimestamp();
                                if (ts <= lastRecordedTs) break;
                                if (reason == ApplicationExitInfo.REASON_CRASH_NATIVE
                                        || reason == ApplicationExitInfo.REASON_CRASH
                                        || reason == ApplicationExitInfo.REASON_ANR) {
                                    prefs.edit().putLong(KEY_LAST_EXIT_TS, ts).apply();
                                    // Only synthesize a report if our Java UncaughtExceptionHandler didn't already write this crash
                                    boolean javaAlreadySaved = target.exists() && target.length() > 0
                                            && Math.abs(target.lastModified() - ts) < 10_000L;
                                    if (!javaAlreadySaved) {
                                        String nativeReport = buildExitInfoReport(ctx, info);
                                        writeRawReport(target, nativeReport);
                                    }
                                    break;
                                }
                            }
                        }
                    }
                }
                if (target.exists() && target.length() > 0) {
                    final long mtime = target.lastModified();
                    final SharedPreferences prefs = crashPrefs(ctx);
                    if (prefs.getLong(KEY_COPIED_MTIME, 0L) < mtime) {
                        final String saved = readSavedReport(ctx);
                        if (!TextUtils.isEmpty(saved) && sMainHandler != null) {
                            sMainHandler.post(() -> {
                                if (copyToClipboardImmediate(ctx, saved)) {
                                    prefs.edit().putLong(KEY_COPIED_MTIME, mtime).apply();
                                }
                            });
                        }
                    }
                }
            } catch (Throwable ignore) {
            }
        }, "iosgram-crash-sync");
        t.setDaemon(true);
        t.start();
    }

    private static String buildJavaCrashReport(Context ctx, Thread thread, Throwable error) {
        StringWriter sw = new StringWriter(8192);
        PrintWriter pw = new PrintWriter(sw);
        appendHeader(pw, ctx, new Date());
        pw.println("Thread: " + (thread != null ? thread.getName() + " (id=" + thread.getId() + ")" : "?"));
        pw.println();
        if (error != null) {
            error.printStackTrace(pw);
        }
        String logcatTail = captureOwnPidLogcatTail(350);
        if (!TextUtils.isEmpty(logcatTail)) {
            pw.println();
            pw.println("--- Recent logcat (own PID) ---");
            pw.print(logcatTail);
        }
        pw.flush();
        String text = sw.toString();
        if (text.length() > 28000) {
            text = text.substring(0, 28000) + "\n…";
        }
        return text;
    }

    private static String buildExitInfoReport(Context ctx, ApplicationExitInfo info) {
        StringWriter sw = new StringWriter(8192);
        PrintWriter pw = new PrintWriter(sw);
        if (Build.VERSION.SDK_INT >= 30) {
            appendHeader(pw, ctx, new Date(info.getTimestamp()));
            pw.println("Native/System Exit Reason: " + info.getReason() + " (status=" + info.getStatus() + ")");
            pw.println("Process: " + info.getProcessName() + " (pid=" + info.getPid() + ", pss=" + info.getPss() + " KB)");
            if (!TextUtils.isEmpty(info.getDescription())) {
                pw.println("Description: " + info.getDescription());
            }
            pw.println("Summary: " + info.toString());
            try {
                final byte[] state = info.getProcessStateSummary(); // 33h-fix3: written by installIsolated()
                if (state != null && state.length > 0) {
                    pw.println("Crash summary: " + new String(state, StandardCharsets.UTF_8));
                }
            } catch (Throwable ignore) {
            }
            try (InputStream traceIn = info.getTraceInputStream()) {
                if (traceIn != null) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int total = 0;
                    int r;
                    int maxRead = info.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE ? 262144 : 18000;
                    while ((r = traceIn.read(buf)) > 0 && total < maxRead) {
                        int take = Math.min(r, maxRead - total);
                        bos.write(buf, 0, take);
                        total += take;
                    }
                    if (total > 0) {
                        final byte[] rawTrace = bos.toByteArray();
                        pw.println();
                        if (info.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE && looksBinaryProtobuf(rawTrace)) {
                            pw.println("--- Native Tombstone (decoded protobuf) ---");
                            pw.println(decodeNativeTombstoneProto(rawTrace));
                        } else {
                            pw.println("--- Process Exit Trace ---");
                            pw.println(new String(rawTrace, StandardCharsets.UTF_8));
                        }
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        pw.flush();
        return sw.toString();
    }

    private static boolean looksBinaryProtobuf(byte[] data) {
        if (data == null || data.length < 8) return false;
        int ctrl = 0;
        int sample = Math.min(data.length, 96);
        for (int i = 0; i < sample; i++) {
            int b = data[i] & 0xFF;
            if (b < 0x09 || (b > 0x0D && b < 0x20)) ctrl++;
        }
        return ctrl >= 4;
    }

    /** Minimal wire-format decoder for AOSP debuggerd/proto/tombstone.proto (Android 12+ ApplicationExitInfo). */
    private static String decodeNativeTombstoneProto(byte[] data) {
        final StringBuilder out = new StringBuilder();
        try {
            long crashTid = -1;
            long pid = -1;
            String abortMsg = null;
            String sigSummary = null;
            // Phase 33: store thread byte ranges first because field 16 (threads map) often precedes field 6 (crash tid).
            final java.util.LinkedHashMap<Long, int[]> threadRanges = new java.util.LinkedHashMap<>();
            int[] pos = new int[]{0};
            while (pos[0] < data.length) {
                long tag = readVarint(data, pos);
                if (tag <= 0) break;
                int field = (int) (tag >>> 3);
                int wire = (int) (tag & 7);
                if (wire == 0) {
                    long v = readVarint(data, pos);
                    if (field == 5) pid = v;
                    else if (field == 6) crashTid = v;
                } else if (wire == 2) {
                    int len = (int) readVarint(data, pos);
                    if (len < 0 || pos[0] + len > data.length) break;
                    int start = pos[0];
                    pos[0] += len;
                    if (field == 14) {
                        abortMsg = new String(data, start, len, StandardCharsets.UTF_8);
                    } else if (field == 10) {
                        sigSummary = decodeSignalInfo(data, start, start + len);
                    } else if (field == 16) {
                        // map<uint32, Thread> entry: key=1 (varint), value=2 (bytes)
                        long keyTid = -1;
                        int vStart = -1, vEnd = -1;
                        int[] mp = new int[]{start};
                        while (mp[0] < start + len) {
                            long mt = readVarint(data, mp);
                            int mf = (int) (mt >>> 3);
                            int mw = (int) (mt & 7);
                            if (mw == 0) {
                                long mv = readVarint(data, mp);
                                if (mf == 1) keyTid = mv;
                            } else if (mw == 2) {
                                int ml = (int) readVarint(data, mp);
                                if (ml < 0 || mp[0] + ml > start + len) break;
                                if (mf == 2) { vStart = mp[0]; vEnd = mp[0] + ml; }
                                mp[0] += ml;
                            } else {
                                if (!skipWire(data, mp, mw, start + len)) break;
                            }
                        }
                        if (vStart >= 0 && keyTid >= 0) {
                            threadRanges.put(keyTid, new int[]{vStart, vEnd});
                        }
                    }
                } else {
                    if (!skipWire(data, pos, wire, data.length)) break;
                }
            }
            if (pid >= 0 || crashTid >= 0) out.append("pid: ").append(pid).append(", tid: ").append(crashTid).append('\n');
            if (!TextUtils.isEmpty(sigSummary)) out.append(sigSummary).append('\n');
            if (!TextUtils.isEmpty(abortMsg)) out.append("Abort message: ").append(abortMsg).append('\n');
            final int[] crashRange = crashTid >= 0 ? threadRanges.get(crashTid) : null;
            if (crashRange != null) {
                out.append("\nCrashing thread:\n").append(decodeThreadProto(data, crashRange[0], crashRange[1], crashTid));
            } else {
                int dumped = 0;
                for (java.util.Map.Entry<Long, int[]> e : threadRanges.entrySet()) {
                    if (dumped >= 4) break;
                    out.append('\n').append(decodeThreadProto(data, e.getValue()[0], e.getValue()[1], e.getKey()));
                    dumped++;
                }
            }
        } catch (Throwable t) {
            out.append("tombstone decode error: ").append(t.getMessage());
        }
        return out.length() > 0 ? out.toString() : ("<binary tombstone, " + data.length + " bytes>");
    }

    private static String decodeSignalInfo(byte[] data, int start, int end) {
        long num = 0, code = 0, faultAddr = 0;
        boolean hasFault = false;
        String name = null, codeName = null;
        int[] p = new int[]{start};
        while (p[0] < end) {
            long t = readVarint(data, p);
            int f = (int) (t >>> 3);
            int w = (int) (t & 7);
            if (w == 0) {
                long v = readVarint(data, p);
                if (f == 1) num = v;
                else if (f == 3) code = v;
                else if (f == 8) { faultAddr = v; hasFault = true; }
            } else if (w == 2) {
                int l = (int) readVarint(data, p);
                if (l < 0 || p[0] + l > end) break;
                if (f == 2) name = new String(data, p[0], l, StandardCharsets.UTF_8);
                else if (f == 4) codeName = new String(data, p[0], l, StandardCharsets.UTF_8);
                p[0] += l;
            } else {
                if (!skipWire(data, p, w, end)) break;
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("signal ").append(num);
        if (!TextUtils.isEmpty(name)) sb.append(" (").append(name).append(')');
        sb.append(", code ").append(code);
        if (!TextUtils.isEmpty(codeName)) sb.append(" (").append(codeName).append(')');
        if (hasFault) sb.append(", fault addr 0x").append(Long.toHexString(faultAddr));
        return sb.toString();
    }

    private static String decodeThreadProto(byte[] data, int start, int end, long fallbackTid) {
        long id = fallbackTid;
        String name = "";
        final StringBuilder frames = new StringBuilder();
        int frameIdx = 0;
        int[] p = new int[]{start};
        while (p[0] < end) {
            long t = readVarint(data, p);
            int f = (int) (t >>> 3);
            int w = (int) (t & 7);
            if (w == 0) {
                long v = readVarint(data, p);
                if (f == 1) id = v;
            } else if (w == 2) {
                int l = (int) readVarint(data, p);
                if (l < 0 || p[0] + l > end) break;
                if (f == 2) {
                    name = new String(data, p[0], l, StandardCharsets.UTF_8);
                } else if (f == 4 && frameIdx < 32) {
                    frames.append(String.format(Locale.US, "  #%02d %s\n", frameIdx++, decodeBacktraceFrame(data, p[0], p[0] + l)));
                }
                p[0] += l;
            } else {
                if (!skipWire(data, p, w, end)) break;
            }
        }
        return "tid=" + id + " (" + name + ")\n" + frames;
    }

    private static String decodeBacktraceFrame(byte[] data, int start, int end) {
        long relPc = 0, fnOff = 0;
        String fn = null, file = null, buildId = null;
        int[] p = new int[]{start};
        while (p[0] < end) {
            long t = readVarint(data, p);
            int f = (int) (t >>> 3);
            int w = (int) (t & 7);
            if (w == 0) {
                long v = readVarint(data, p);
                if (f == 1) relPc = v;
                else if (f == 5) fnOff = v;
            } else if (w == 2) {
                int l = (int) readVarint(data, p);
                if (l < 0 || p[0] + l > end) break;
                if (f == 4) fn = new String(data, p[0], l, StandardCharsets.UTF_8);
                else if (f == 6) file = new String(data, p[0], l, StandardCharsets.UTF_8);
                else if (f == 8) buildId = new String(data, p[0], l, StandardCharsets.UTF_8);
                p[0] += l;
            } else {
                if (!skipWire(data, p, w, end)) break;
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "pc %016x  %s", relPc, TextUtils.isEmpty(file) ? "<unknown>" : file));
        if (!TextUtils.isEmpty(fn)) {
            sb.append(" (").append(fn);
            if (fnOff > 0) sb.append('+').append(fnOff);
            sb.append(')');
        }
        if (!TextUtils.isEmpty(buildId)) {
            sb.append(" [BuildId: ").append(buildId).append(']');
        }
        return sb.toString();
    }

    private static long readVarint(byte[] data, int[] pos) {
        long result = 0;
        int shift = 0;
        while (pos[0] < data.length && shift < 64) {
            int b = data[pos[0]++] & 0xFF;
            result |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return result;
            shift += 7;
        }
        return result;
    }

    private static boolean skipWire(byte[] data, int[] pos, int wire, int end) {
        if (wire == 0) { readVarint(data, pos); return pos[0] <= end; }
        if (wire == 1) { pos[0] += 8; return pos[0] <= end; }
        if (wire == 2) { int l = (int) readVarint(data, pos); if (l < 0) return false; pos[0] += l; return pos[0] <= end; }
        if (wire == 5) { pos[0] += 4; return pos[0] <= end; }
        return false;
    }

    private static void appendHeader(PrintWriter pw, Context ctx, Date when) {
        String verStr = "";
        try {
            if (ctx != null) {
                PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
                verStr = " v" + pi.versionName + " (" + pi.versionCode + ")";
            }
        } catch (Throwable ignore) {
        }
        pw.print(IosgramConfig.APP_NAME + " " + IosgramConfig.STAGE + verStr + " — ");
        pw.println(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(when));
        pw.println("Android " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + "), "
                + Build.MANUFACTURER + " " + Build.MODEL + " [" + Build.FINGERPRINT + "]");
    }

    private static String captureOwnPidLogcatTail(long timeoutMs) {
        final String[] result = new String[1];
        final int pid = Process.myPid();
        Thread reader = new Thread(() -> {
            java.lang.Process proc = null;
            try {
                proc = new ProcessBuilder("logcat", "-d", "--pid=" + pid, "-v", "time", "-t", "70")
                        .redirectErrorStream(true)
                        .start();
                ByteArrayOutputStream bos = new ByteArrayOutputStream(4096);
                InputStream in = proc.getInputStream();
                byte[] buf = new byte[2048];
                int r;
                while ((r = in.read(buf)) > 0 && bos.size() < 12000) {
                    bos.write(buf, 0, Math.min(r, 12000 - bos.size()));
                }
                result[0] = new String(bos.toByteArray(), StandardCharsets.UTF_8);
            } catch (Throwable ignore) {
            } finally {
                if (proc != null) {
                    try {
                        proc.destroy();
                    } catch (Throwable ignore) {
                    }
                }
            }
        }, "iosgram-logcat-tail");
        reader.setDaemon(true);
        reader.start();
        try {
            reader.join(timeoutMs);
        } catch (InterruptedException ignore) {
        }
        return result[0];
    }

    private static void writeRawReport(File target, String text) throws Exception {
        try (FileOutputStream out = new FileOutputStream(target, false)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
    }

    private static File crashFile(Context ctx) {
        Context c = ctx != null ? ctx : (sAppContext != null ? sAppContext : ApplicationLoader.applicationContext);
        return c != null ? new File(c.getFilesDir(), FILE) : null;
    }

    public static boolean hasSavedReport() {
        File f = crashFile(null);
        return f != null && f.exists() && f.length() > 0;
    }

    public static String readSavedReport() {
        return readSavedReport(null);
    }

    private static String readSavedReport(Context ctx) {
        File f = crashFile(ctx);
        if (f == null || !f.exists() || f.length() <= 0) return null;
        try {
            byte[] buf = new byte[(int) Math.min(f.length(), 49152)];
            try (FileInputStream in = new FileInputStream(f)) {
                int off = 0;
                int n;
                while (off < buf.length && (n = in.read(buf, off, buf.length - off)) > 0) {
                    off += n;
                }
                if (off <= 0) return null;
                return new String(buf, 0, off, StandardCharsets.UTF_8);
            }
        } catch (Throwable ignore) {
            return null;
        }
    }

    public static void clearSavedReport() {
        File f = crashFile(null);
        if (f != null) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    public static void maybeShow(Activity activity) {
        offerIfPresent(activity);
    }

    public static void offerIfPresent(Activity activity) {
        if (activity == null) return;
        final File f = crashFile(activity);
        if (f == null || !f.exists() || f.length() <= 0) return;
        final long mtime = f.lastModified();
        final SharedPreferences prefs = crashPrefs(activity);
        // Migrate legacy prompted mtime if present so old crashes aren't re-prompted unexpectedly
        long promptedMtime = prefs.getLong(KEY_PROMPTED_MTIME, 0L);
        try {
            promptedMtime = Math.max(promptedMtime, IosgramConfig.prefs().getLong(KEY_PROMPTED_MTIME, 0L));
        } catch (Throwable ignore) {
        }
        if (promptedMtime >= mtime) {
            return;
        }
        final String text = readSavedReport(activity);
        if (TextUtils.isEmpty(text)) return;

        // Guarantee clipboard copy as soon as the Activity window is attached/focused (Android 10-16 clipboard focus rule)
        final Runnable ensureClip = () -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            try {
                AndroidUtilities.addToClipboard(text);
                prefs.edit().putLong(KEY_COPIED_MTIME, mtime).apply();
                Toast.makeText(
                        activity,
                        IosgramConfig.t("Лог сбоя скопирован в буфер обмена", "Crash log copied to clipboard"),
                        Toast.LENGTH_SHORT
                ).show();
            } catch (Throwable ignore) {
                copyToClipboardImmediate(activity, text);
            }
        };
        try {
            View decor = activity.getWindow() != null ? activity.getWindow().getDecorView() : null;
            if (decor != null) {
                decor.post(ensureClip);
            } else {
                AndroidUtilities.runOnUIThread(ensureClip, 100);
            }
        } catch (Throwable ignore) {
            AndroidUtilities.runOnUIThread(ensureClip, 100);
        }

        AndroidUtilities.runOnUIThread(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            prefs.edit().putLong(KEY_PROMPTED_MTIME, mtime).apply();
            try {
                IosgramConfig.prefs().edit().putLong(KEY_PROMPTED_MTIME, mtime).apply();
            } catch (Throwable ignore) {
            }
            showReportDialog(activity);
        }, 350);
    }

    public static void showReportDialog(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        final String text = readSavedReport(activity);
        if (TextUtils.isEmpty(text)) {
            new AlertDialog.Builder(activity)
                    .setTitle(IosgramConfig.t("Отчёт о сбое", "Crash Report"))
                    .setMessage(IosgramConfig.t("Сохранённых отчётов о вылетах нет.", "No saved crash reports."))
                    .setPositiveButton(LocaleController.getString(R.string.OK), null)
                    .show();
            return;
        }

        // Also copy whenever the report dialog is opened explicitly
        try {
            AndroidUtilities.addToClipboard(text);
        } catch (Throwable ignore) {
            copyToClipboardImmediate(activity, text);
        }

        ScrollView sv = new ScrollView(activity);
        int pad = AndroidUtilities.dp(18);
        sv.setPadding(pad, AndroidUtilities.dp(8), pad, AndroidUtilities.dp(4));
        TextView tv = new TextView(activity);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        tv.setTextIsSelectable(true);
        tv.setText(text);
        sv.addView(tv);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(IosgramConfig.t("Отчёт о сбое iOSgram", "iOSgram Crash Report"))
                .setMessage(IosgramConfig.t(
                        "В прошлый раз приложение завершилось с ошибкой. Лог уже автоматически скопирован в буфер обмена.",
                        "The app closed unexpectedly last time. The crash log has already been copied to your clipboard."))
                .setView(sv, AndroidUtilities.dp(220))
                .setPositiveButton(LocaleController.getString(R.string.Copy), (d, w) -> {
                    AndroidUtilities.addToClipboard(text);
                    Toast.makeText(activity, LocaleController.getString(R.string.TextCopied), Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton(LocaleController.getString(R.string.ShareFile), (d, w) -> {
                    try {
                        Intent share = new Intent(Intent.ACTION_SEND);
                        share.setType("text/plain");
                        share.putExtra(Intent.EXTRA_TEXT, text);
                        activity.startActivity(Intent.createChooser(share, IosgramConfig.APP_NAME));
                    } catch (Throwable ignore) {}
                })
                .setNegativeButton(IosgramConfig.t("Очистить", "Clear"), (d, w) -> clearSavedReport())
                .show();
        TextView neg = (TextView) dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (neg != null) {
            neg.setTextColor(Theme.getColor(Theme.key_text_RedBold));
        }
    }
}
