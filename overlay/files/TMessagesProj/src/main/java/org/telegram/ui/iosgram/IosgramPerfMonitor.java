package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Activity;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Display;
import android.view.FrameMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ios.IosFonts;

import java.lang.ref.WeakReference;
import java.util.Locale;

/**
 * Performance HUD (32a):
 * - Measures active rendering rate over actual FrameMetrics spans instead of dividing by idle wall clock (D01).
 * - Adapts jank threshold dynamically to current Display refresh rate (60 / 90 / 120 Hz LTPO).
 * - Anchored at top-center (or draggable horizontally) so it never covers the top-left Back button (UIB-12).
 * - Holds WeakReference<Window> so Activity instances are never leaked across configuration changes.
 */
public final class IosgramPerfMonitor {

    private static final String KEY = "perf_hud";

    private static volatile Boolean cached;
    private static WeakReference<Window> attachedRef;
    private static TextView hud;
    private static Handler metricHandler;
    private static Window.OnFrameMetricsAvailableListener listener;

    private static final Object LOCK = new Object();
    private static int frames;
    private static int jank;
    private static long totalDurationNs;
    private static long worstNs;
    private static long firstFrameVsyncNs;
    private static long lastFrameVsyncNs;
    private static long sampleAtMs;

    private static final Runnable TICK = new Runnable() {
        @Override
        public void run() {
            if (!isEnabled() || hud == null) {
                return;
            }
            if (ApplicationLoader.mainInterfacePaused || !ApplicationLoader.isScreenOn) {
                return;
            }
            updateHud();
            AndroidUtilities.runOnUIThread(this, 1000);
        }
    };

    private IosgramPerfMonitor() {}

    public static boolean enabled() {
        return isEnabled();
    }

    public static boolean isEnabled() {
        Boolean c = cached;
        if (c == null) {
            c = IosgramConfig.prefs().getBoolean(KEY, false);
            cached = c;
        }
        return c;
    }

    public static void setEnabled(boolean v, Activity host) {
        cached = v;
        IosgramConfig.prefs().edit().putBoolean(KEY, v).apply();
        if (v && host != null) {
            attachNow(host);
        } else {
            detachNow();
        }
    }

    private static float getCurrentRefreshRate(Window w) {
        try {
            if (w != null && w.getWindowManager() != null) {
                Display d = w.getWindowManager().getDefaultDisplay();
                if (d != null && d.getRefreshRate() >= 30f) {
                    return d.getRefreshRate();
                }
            }
        } catch (Throwable ignore) {}
        return AndroidUtilities.screenRefreshRate >= 30f ? AndroidUtilities.screenRefreshRate : 60f;
    }

    public static void attach(Activity activity) {
        if (isEnabled() && activity != null) {
            attachNow(activity);
            AndroidUtilities.cancelRunOnUIThread(TICK);
            AndroidUtilities.runOnUIThread(TICK, 1000);
        }
    }

    public static void detach(Activity activity) {
        if (activity == null) return;
        Window cur = attachedRef != null ? attachedRef.get() : null;
        if (cur == activity.getWindow()) {
            detachNow();
        }
    }

    private static void attachNow(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return;
        final Window w = activity.getWindow();
        if (w == null) return;
        final Window prev = attachedRef != null ? attachedRef.get() : null;
        if (prev == w && hud != null && hud.getParent() != null) return;
        detachNow();

        final View decor = w.getDecorView();
        if (!(decor instanceof ViewGroup)) return;

        TextView tv = new TextView(activity);
        tv.setTypeface(IosFonts.semibold());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        tv.setTextColor(0xFFFFFFFF);
        tv.setPadding(dp(8), dp(3), dp(8), dp(3));
        tv.setBackground(Theme.createRoundRectDrawable(dp(10), 0xB8000000));
        tv.setElevation(dp(12));
        tv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tv.setClickable(false);
        tv.setFocusable(false);
        tv.setText("FPS …");

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = AndroidUtilities.statusBarHeight + dp(2);
        ((ViewGroup) decor).addView(tv, lp);

        synchronized (LOCK) {
            frames = 0;
            jank = 0;
            totalDurationNs = 0;
            worstNs = 0;
            firstFrameVsyncNs = 0;
            lastFrameVsyncNs = 0;
            sampleAtMs = SystemClock.elapsedRealtime();
        }

        if (metricHandler == null) {
            metricHandler = new Handler(Looper.getMainLooper());
        }
        listener = (win, fm, dropCount) -> {
            final long total = fm.getMetric(FrameMetrics.TOTAL_DURATION);
            long vsync = 0;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vsync = fm.getMetric(FrameMetrics.VSYNC_TIMESTAMP);
            }
            if (vsync <= 0) {
                vsync = System.nanoTime();
            }
            final float hz = Math.max(30f, getCurrentRefreshRate(win));
            final long budgetNs = (long) (1_000_000_000f / hz);
            synchronized (LOCK) {
                frames++;
                totalDurationNs += Math.max(0L, total);
                if (firstFrameVsyncNs == 0L) {
                    firstFrameVsyncNs = vsync;
                }
                lastFrameVsyncNs = vsync;
                if (total > budgetNs + 1_500_000L) {
                    jank++;
                }
                if (total > worstNs) {
                    worstNs = total;
                }
            }
        };
        try {
            w.addOnFrameMetricsAvailableListener(listener, metricHandler);
        } catch (Throwable ignore) {
            return;
        }
        attachedRef = new WeakReference<>(w);
        hud = tv;
        AndroidUtilities.cancelRunOnUIThread(TICK);
        AndroidUtilities.runOnUIThread(TICK, 1000);
    }

    private static void detachNow() {
        AndroidUtilities.cancelRunOnUIThread(TICK);
        Window w = attachedRef != null ? attachedRef.get() : null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && w != null && listener != null) {
            try { w.removeOnFrameMetricsAvailableListener(listener); } catch (Throwable ignore) {}
        }
        if (hud != null && hud.getParent() instanceof ViewGroup) {
            ((ViewGroup) hud.getParent()).removeView(hud);
        }
        attachedRef = null;
        listener = null;
        hud = null;
    }

    private static void updateHud() {
        final TextView tv = hud;
        if (tv == null) return;
        final Window w = attachedRef != null ? attachedRef.get() : null;
        final float targetHz = Math.max(30f, getCurrentRefreshRate(w));
        final int targetInt = Math.round(targetHz);

        final int f, j;
        final long totNs, worst, spanNs, dtMs;
        synchronized (LOCK) {
            final long now = SystemClock.elapsedRealtime();
            dtMs = Math.max(1L, now - sampleAtMs);
            f = frames;
            j = jank;
            totNs = totalDurationNs;
            worst = worstNs;
            spanNs = lastFrameVsyncNs > firstFrameVsyncNs ? (lastFrameVsyncNs - firstFrameVsyncNs) : 0L;
            frames = 0;
            jank = 0;
            totalDurationNs = 0;
            worstNs = 0;
            firstFrameVsyncNs = 0;
            lastFrameVsyncNs = 0;
            sampleAtMs = now;
        }

        final long memMb = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024L * 1024L);
        if (f == 0) {
            tv.setText(String.format(Locale.US, "idle · %dHz · %dM", targetInt, memMb));
            tv.setTextColor(0xCCFFFFFF);
            return;
        }

        // Active frame delivery rate: during continuous animation spanNs reflects actual cadence;
        // for isolated 1-2 UI invalidations, estimate capability from average frame duration capped at display Hz.
        final float avgMs = (totNs / (float) f) / 1_000_000f;
        final float worstMs = worst / 1_000_000f;
        final float fps;
        if (f >= 4 && spanNs > 30_000_000L) {
            float spanFps = ((f - 1) * 1_000_000_000f) / spanNs;
            float wallFps = f * 1000f / dtMs;
            // If continuous animation occurred over part of the 1s window, spanFps shows true active cadence
            fps = Math.min(targetHz, Math.max(wallFps, spanFps));
        } else {
            fps = Math.min(targetHz, avgMs > 0.1f ? (1000f / avgMs) : targetHz);
        }

        tv.setText(String.format(Locale.US, "%.0f/%dfps · %.1fms (max %.0f) · jank %d · %dM",
                fps, targetInt, avgMs, worstMs, j, memMb));
        final int color = j == 0 ? 0xFF5CE07A : (j <= 3 ? 0xFFFFD458 : 0xFFFF6B6B);
        tv.setTextColor(color);
    }
}
