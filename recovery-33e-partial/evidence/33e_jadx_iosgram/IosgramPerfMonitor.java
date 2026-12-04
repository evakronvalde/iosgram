package org.telegram.ui.iosgram;

import android.app.Activity;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;
import android.view.FrameMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.Theme$;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramPerfMonitor {
    private static final String KEY = "perf_hud";
    private static final Object LOCK = null;
    private static final Runnable TICK = null;
    private static WeakReference<Window> attachedRef;
    private static volatile Boolean cached;
    private static long firstFrameVsyncNs;
    private static int frames;
    private static TextView hud;
    private static int jank;
    private static long lastFrameVsyncNs;
    private static Window.OnFrameMetricsAvailableListener listener;
    private static Handler metricHandler;
    private static long sampleAtMs;
    private static long totalDurationNs;
    private static long worstNs;

    /* JADX INFO: renamed from: -$$Nest$sfgethud, reason: not valid java name */
    static /* bridge */ /* synthetic */ TextView m3948$$Nest$sfgethud() {
        return hud;
    }

    /* JADX INFO: renamed from: -$$Nest$smupdateHud, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3949$$Nest$smupdateHud() {
        updateHud();
    }

    static {
        LOCK = new Object();
        TICK = new AnonymousClass1();
    }

    private IosgramPerfMonitor() {
    }

    public static boolean enabled() {
        return isEnabled();
    }

    public static boolean isEnabled() {
        Boolean r0 = cached;
        if (r0 != null) goto L6;
        r0 = Boolean.valueOf(IosgramConfig.prefs().getBoolean("perf_hud", false));
        cached = r0;
    L6:
        return r0.booleanValue();
    }

    public static void setEnabled(boolean r2, Activity r3) {
        cached = Boolean.valueOf(r2);
        IosgramConfig.prefs().edit().putBoolean("perf_hud", r2).apply();
        if (r2 == false) goto L7;
        if (r3 == null) goto L7;
        attachNow(r3);
        return;
    L7:
        detachNow();
    }

    private static float getCurrentRefreshRate(Window r3) {
        if (r3 == null) goto L18;
        if (r3.getWindowManager() == null) goto L18;
        if (Build.VERSION.SDK_INT >= 30) goto L9;
    L11:
        Display r4 = r3.getWindowManager().getDefaultDisplay();     // Catch: Throwable -> L22
    L12:
        if (r4 == null) goto L18;
        if (r4.getRefreshRate() < 30.0f) goto L18;
        return r4.getRefreshRate();
    L9:
        if (r3.getDecorView() == null) goto L11;
        r4 = r3.getDecorView().getDisplay();     // Catch: Throwable -> L22
    L18:
        if (AndroidUtilities.screenRefreshRate >= 30.0f) goto L25;
        return 60.0f;
    L25:
        return AndroidUtilities.screenRefreshRate;
    }

    public static void attach(Activity r1) {
        if (isEnabled() == false) goto L7;
        if (r1 == null) goto L8;
        attachNow(r1);
        return;
    L8:
        return;
    }

    public static void detach(Activity r1) {
        if (r1 == null) goto L11;
        WeakReference<Window> r0 = attachedRef;
        if (r0 == null) goto L6;
        Window r2 = r0.get();
    L8:
        if (r2 != r1.getWindow()) goto L12;
        detachNow();
        return;
    L12:
        return;
    L6:
        r2 = null;
        goto L8
    }

    private static void attachNow(Activity r6) {
        if (Build.VERSION.SDK_INT < 24) goto L37;
        Window r0 = r6.getWindow();
        if (r0 == null) goto L38;
        WeakReference<Window> r1 = attachedRef;
        if (r1 == null) goto L9;
        Window r2 = r1.get();
    L10:
        if (r2 != r0) goto L15;
        TextView r3 = hud;
        if (r3 == null) goto L15;
        if (r3.getParent() == null) goto L15;
        return;
    L15:
        detachNow();
        View r4 = r0.getDecorView();
        if ((r4 instanceof ViewGroup) == false) goto L40;
        TextView r5 = new TextView(r6);
        IosFonts.textViewSetTypeface(r5, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r5, 1, 11.0f);
        r5.setTextColor(-1);
        r5.setPadding(AndroidUtilities.dp(8.0f), AndroidUtilities.dp(3.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(3.0f));
        r5.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(10.0f), -1207959552));
        r5.setElevation(AndroidUtilities.dp(12.0f));
        r5.setImportantForAccessibility(2);
        r5.setClickable(false);
        r5.setFocusable(false);
        r5.setText("FPS …");
        FrameLayout.LayoutParams r7 = new FrameLayout.LayoutParams(-2, -2, 49);
        r7.topMargin = AndroidUtilities.statusBarHeight + AndroidUtilities.dp(2.0f);
        ((ViewGroup) r4).addView(r5, r7);
        Object r8 = LOCK;
        monitor-enter(r8);
        frames = 0;     // Catch: Throwable -> L30
        jank = 0;     // Catch: Throwable -> L30
        totalDurationNs = 0;     // Catch: Throwable -> L30
        worstNs = 0;     // Catch: Throwable -> L30
        firstFrameVsyncNs = 0;     // Catch: Throwable -> L30
        lastFrameVsyncNs = 0;     // Catch: Throwable -> L30
        sampleAtMs = SystemClock.elapsedRealtime();     // Catch: Throwable -> L30
        monitor-exit(r8);     // Catch: Throwable -> L30
        if (metricHandler != null) goto L24;
        metricHandler = new Handler(Looper.getMainLooper());
    L24:
        Window.OnFrameMetricsAvailableListener r9 = new IosgramPerfMonitor$$ExternalSyntheticLambda0();
        listener = r9;
        Theme$.ExternalSyntheticApiModelOutline0.m(r0, r9, metricHandler);     // Catch: Throwable -> L32
        attachedRef = new WeakReference(r0);
        hud = r5;
        Runnable r10 = TICK;
        AndroidUtilities.cancelRunOnUIThread(r10);
        AndroidUtilities.runOnUIThread(r10, 1000);
        return;
    L41:
        return;
    L30:
        th = move-exception;
        throw th;
    L40:
        return;
    L9:
        r2 = null;
        goto L10
    L38:
        return;
    }

    static /* synthetic */ void lambda$attachNow$0(Window r11, FrameMetrics r12, int r13) {
        long r0 = Theme$.ExternalSyntheticApiModelOutline0.m(r12, 8);
        if (Build.VERSION.SDK_INT < 26) goto L5;
        long r14 = Theme$.ExternalSyntheticApiModelOutline0.m(r12, 11);
    L7:
        if (r14 > 0) goto L9;
        r14 = System.nanoTime();
    L9:
        long r5 = (long) (1.0E9f / Math.max(30.0f, getCurrentRefreshRate(r11)));
        Object r15 = LOCK;
        monitor-enter(r15);
        frames++;     // Catch: Throwable -> L24
        totalDurationNs += Math.max(0, r0);     // Catch: Throwable -> L24
        if (firstFrameVsyncNs != 0) goto L14;
        firstFrameVsyncNs = r14;     // Catch: Throwable -> L24
    L14:
        lastFrameVsyncNs = r14;     // Catch: Throwable -> L24
        if (r0 <= (r5 + 1500000)) goto L18;
        jank++;     // Catch: Throwable -> L24
    L18:
        if (r0 <= worstNs) goto L20;
        worstNs = r0;     // Catch: Throwable -> L24
    L20:
        monitor-exit(r15);     // Catch: Throwable -> L24
        return;
    L24:
        th = move-exception;
        throw th;
    L5:
        r14 = 0;
        goto L7
    }

    private static void detachNow() {
        AndroidUtilities.cancelRunOnUIThread(TICK);
        WeakReference<Window> r0 = attachedRef;
        if (r0 == null) goto L5;
        Window r1 = r0.get();
    L7:
        if (Build.VERSION.SDK_INT < 24) goto L12;
        if (r1 == null) goto L12;
        Window.OnFrameMetricsAvailableListener r2 = listener;
        if (r2 == null) goto L12;
        Theme$.ExternalSyntheticApiModelOutline0.m(r1, r2);     // Catch: Throwable -> L19
    L12:
        TextView r3 = hud;
        if (r3 != null) goto L15;
    L17:
        attachedRef = null;
        listener = null;
        hud = null;
        return;
    L15:
        if ((r3.getParent() instanceof ViewGroup) == false) goto L17;
        ((ViewGroup) hud.getParent()).removeView(hud);
        goto L17
    L5:
        r1 = null;
        goto L7
    }

    private static void updateHud() {
        TextView r0 = hud;
        if (r0 != null) goto L5;
        return;
    L5:
        WeakReference<Window> r1 = attachedRef;
        if (r1 == null) goto L8;
        Window r2 = r1.get();
    L9:
        float r3 = Math.max(30.0f, getCurrentRefreshRate(r2));
        int r4 = Math.round(r3);
        Object r5 = LOCK;
        monitor-enter(r5);
        long r6 = SystemClock.elapsedRealtime();     // Catch: Throwable -> L41
        long r7 = Math.max(1, r6 - sampleAtMs);     // Catch: Throwable -> L41
        int r8 = frames;     // Catch: Throwable -> L41
        int r9 = jank;     // Catch: Throwable -> L41
        long r10 = totalDurationNs;     // Catch: Throwable -> L41
        long r12 = worstNs;     // Catch: Throwable -> L41
        long r14 = lastFrameVsyncNs;     // Catch: Throwable -> L41
        long r16 = firstFrameVsyncNs;     // Catch: Throwable -> L41
        if (r14 <= r16) goto L14;
        long r15 = r14 - r16;     // Catch: Throwable -> L41
    L15:
        frames = 0;     // Catch: Throwable -> L41
        jank = 0;     // Catch: Throwable -> L41
        totalDurationNs = 0;     // Catch: Throwable -> L41
        worstNs = 0;     // Catch: Throwable -> L41
        firstFrameVsyncNs = 0;     // Catch: Throwable -> L41
        lastFrameVsyncNs = 0;     // Catch: Throwable -> L41
        sampleAtMs = r6;     // Catch: Throwable -> L41
        monitor-exit(r5);     // Catch: Throwable -> L41
        long r11 = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576;
        if (r8 != 0) goto L21;
        r0.setText(String.format(Locale.US, "idle %dHz  %dM", new Object[]{Integer.valueOf(r4), Long.valueOf(r11)}));
        r0.setTextColor(-855638017);
        return;
    L21:
        float r13 = r8;
        float r17 = (r10 / r13) / 1000000.0f;
        float r18 = r12 / 1000000.0f;
        if (r8 < 4) goto L27;
        if (r15 <= 30000000) goto L27;
        float r19 = Math.min(r3, Math.max((r13 * 1000.0f) / r7, ((r8 - 1) * 1.0E9f) / r15));
    L31:
        r0.setText(String.format(Locale.US, "%.0f/%dfps  %.1fms (max %.0f)  jank %d  %dM", new Object[]{Float.valueOf(r19), Integer.valueOf(r4), Float.valueOf(r17), Float.valueOf(r18), Integer.valueOf(r9), Long.valueOf(r11)}));
        if (r9 != 0) goto L34;
        int r20 = -10690438;
    L37:
        r0.setTextColor(r20);
        return;
    L34:
        if (r9 > 3) goto L36;
        r20 = -11176;
        goto L37
    L36:
        r20 = -38037;
    L27:
        if (r17 <= 0.1f) goto L29;
        float r110 = 1000.0f / r17;
    L30:
        r19 = Math.min(r3, r110);
        goto L31
    L29:
        r110 = r3;
        goto L30
    L14:
        r15 = 0;
    L41:
        th = move-exception;
        throw th;
    L8:
        r2 = null;
        goto L9
    }
}
