package org.telegram.ui.iosgram;

import android.os.SystemClock;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;

/**
 * #87: restarts the local proxy core by itself when it stops passing data — what the user otherwise does by hand by
 * switching the proxy off and on (typically WARP after a network change or a silent tunnel stall).
 *
 * Signals (checked every 3 s while the proxy runs):
 *  A. Telegram stays in «connecting» / «connecting to proxy» for 15 s while the device is online and the app is open;
 *  B. MTProto frontend: bytes go up but nothing comes back for 12 s (the tunnel accepts but no longer delivers);
 *  C. WARP: the network changed (Wi-Fi ⇄ mobile) — the tunnel's UDP socket is bound to the old one, so restart at once.
 * Restarts back off 15 → 30 → 60 → 120 s and the back-off resets as soon as data flows again.
 */
public final class IosgramWsProxyWatchdog {

    private static final long TICK_MS = 3000;
    // Phase 7: calmer stall thresholds so WARP handshake, Worker chunk_relay failover, and on-demand DC probes
    // finish cleanly without getting killed mid-flight every 18 seconds.
    private static final long CONNECTING_STALL_MS = 32_000;
    private static final long WARP_ZERO_DOWN_STALL_MS = 16_000;
    private static final long DOWN_STALL_MS = 28_000;
    private static final long CONNECTED_DOWN_STALL_MS = 45_000;
    private static final long CONNECTED_STALL_MIN_UP_DELTA = 4096L;
    private static final long WARP_FAST_ROTATE_BACKOFF_MS = 15_000;
    private static final long MIN_BACKOFF_MS = 30_000;
    private static final long MAX_BACKOFF_MS = 180_000;

    private static boolean scheduled;
    private static long connectingSince;
    private static long lastUp = -1, lastDown = -1;
    private static long upAtStallStart = -1;
    private static long lastTunRx = -1;
    private static long upGrowingSince;
    private static long lastRestartAt;
    private static long backoffMs = MIN_BACKOFF_MS;
    private static int consecutiveWarpStalls;
    private static int lastNetworkKey = Integer.MIN_VALUE;
    private static boolean restarting;

    public static int restartCount;
    public static long lastRestartWallTime;
    public static String lastRestartReason;

    private IosgramWsProxyWatchdog() {}

    /** #88: always on — nobody needs a proxy that stays dead (the user asked to drop the switch). */
    public static boolean enabled() {
        return true;
    }

    private static final Runnable TICK_RUNNABLE = IosgramWsProxyWatchdog::tick;

    public static void start() {
        AndroidUtilities.runOnUIThread(() -> {
            if (scheduled || !enabled()) return;
            scheduled = true;
            resetState();
            AndroidUtilities.cancelRunOnUIThread(TICK_RUNNABLE);
            AndroidUtilities.runOnUIThread(TICK_RUNNABLE, TICK_MS);
        });
    }

    public static void stop() {
        AndroidUtilities.runOnUIThread(() -> {
            scheduled = false;
            AndroidUtilities.cancelRunOnUIThread(TICK_RUNNABLE);
        });
    }

    private static void resetState() {
        resetStallTimersOnly();
        lastNetworkKey = networkKey();
    }

    private static void resetStallTimersOnly() {
        connectingSince = 0;
        lastUp = lastDown = -1;
        upAtStallStart = -1;
        lastTunRx = -1;
        upGrowingSince = 0;
    }

    private static int networkKey() {
        try {
            int base = (ApplicationLoader.isConnectedToWiFi() ? 1 : 0) | (ApplicationLoader.isNetworkOnline() ? 2 : 0);
            if (android.os.Build.VERSION.SDK_INT >= 23 && ApplicationLoader.applicationContext != null) {
                android.net.ConnectivityManager cm = (android.net.ConnectivityManager) ApplicationLoader.applicationContext.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
                if (cm != null) {
                    android.net.Network active = cm.getActiveNetwork();
                    if (active != null) {
                        long handle = active.getNetworkHandle();
                        int handleHash = (int) (handle ^ (handle >>> 32));
                        if (handleHash == 0) handleHash = 1;
                        return (handleHash << 2) | base;
                    }
                }
            }
            return base;
        } catch (Throwable e) {
            return 0;
        }
    }

    private static boolean pausedTick;

    private static void tick() {
        if (!scheduled) return;
        // 33e (restored in 33h5): no proxy checks while the screen is off or the app is in the background — they woke
        // the CPU every tick for nothing; stall timers restart on return, while lastNetworkKey is preserved so Wi-Fi/LTE
        // transitions that occurred during screen-off immediately rebind WARP's UDP socket on wake.
        final boolean paused = !ApplicationLoader.isScreenOn || ApplicationLoader.mainInterfacePaused;
        if (paused) {
            pausedTick = true;
            return;
        }
        if (pausedTick) {
            pausedTick = false;
            resetStallTimersOnly();
        }
        try {
            check();
        } catch (Throwable e) {
            FileLog.e(e);
        }
        if (scheduled) {
            AndroidUtilities.runOnUIThread(TICK_RUNNABLE, TICK_MS);
        }
    }

    public static void onForeground() {
        AndroidUtilities.runOnUIThread(() -> {
            if (!scheduled || !enabled()) return;
            AndroidUtilities.cancelRunOnUIThread(TICK_RUNNABLE);
            AndroidUtilities.runOnUIThread(TICK_RUNNABLE, 250L);
        });
    }

    private static void check() {
        if (!enabled() || !IosgramWsProxy.enabled()) {
            scheduled = false;
            return;
        }
        if (restarting || !IosgramWsProxy.isRunning() || IosgramWsProxy.isProbing()) {
            // Do not kill the loopback listener in the middle of an active on-demand DC probe.
            connectingSince = 0;
            upGrowingSince = 0;
            return;
        }
        // #97: switched off from Telegram's proxy screen — do not bring it back, stop the core and keep it off
        if (IosgramWsProxy.turnedOffInTelegram()) {
            scheduled = false;
            IosgramWsProxy.stop(null);
            return;
        }
        final long now = SystemClock.elapsedRealtime();
        final boolean online = ApplicationLoader.isNetworkOnline();
        final String curMode = IosgramWsProxy.mode();
        final boolean warp = IosgramWsProxy.hasWarpProfile()
            && (IosgramWsProxy.MODE_WARP.equals(curMode)
                || IosgramWsProxy.MODE_WARP_FIRST.equals(curMode)
                || IosgramWsProxy.isWarpCurrentlyActiveBackend());

        // C. network switch under WARP (including Auto/CF-First when currently routed over awg_warp)
        final int key = networkKey();
        if (key != lastNetworkKey) {
            final boolean hadPrev = lastNetworkKey != Integer.MIN_VALUE;
            lastNetworkKey = key;
            if (hadPrev) {
                consecutiveWarpStalls = 0;
                backoffMs = MIN_BACKOFF_MS;
                IosgramWsProxy.onNetworkChangedForWarp();
            }
            if (hadPrev && warp && online) {
                restart(IosgramConfig.t("сменилась сеть", "network changed"), true, false, false, "net_change");
                return;
            }
        }
        if (!online) {
            connectingSince = 0;
            upGrowingSince = 0;
            return;
        }

        // A. stuck in «connecting»
        final int state = ConnectionsManager.getInstance(UserConfig.selectedAccount).getConnectionState();
        final boolean connected = state == ConnectionsManager.ConnectionStateConnected;
        final boolean connecting = state == ConnectionsManager.ConnectionStateConnecting
            || state == ConnectionsManager.ConnectionStateConnectingToProxy;
        if (connecting && !ApplicationLoader.mainInterfacePaused) {
            if (connectingSince == 0) connectingSince = now;
        } else {
            connectingSince = 0;
        }

        // B. data goes up, nothing comes down
        long curUp = -1;
        long curDown = -1;
        final String st = IosgramWsProxy.stats();
        if (st != null && st.startsWith("mt;")) {
            final long up = field(st, "bytes_up="), down = field(st, "bytes_down=");
            curUp = up;
            curDown = down;
            if (up >= 0 && down >= 0) {
                if ((lastDown >= 0 && down != lastDown) || (lastDown < 0 && down > 0)) {
                    upGrowingSince = 0;
                    upAtStallStart = -1;
                    lastTunRx = -1;
                    backoffMs = MIN_BACKOFF_MS; // data flows again
                    consecutiveWarpStalls = 0;
                    if (warp && down > 0) {
                        IosgramWsProxy.markWarpDuplexHealthy();
                    }
                } else if (lastUp >= 0 && up > lastUp && upGrowingSince == 0) {
                    upGrowingSince = now;
                    upAtStallStart = up;
                } else if (warp && down == 0 && up >= 1536L && upGrowingSince == 0) {
                    // Initial handshake burst already uploaded bytes with zero downstream (post-handshake DPI drop).
                    upGrowingSince = now;
                    upAtStallStart = up;
                }
                lastUp = up;
                lastDown = down;
            }
        }

        // Only inspect WireGuard tunnel counters when a stall timer is actively running.
        long tunRx = -1;
        long hsAge = -1;
        if (warp && (upGrowingSince != 0 || connectingSince != 0)) {
            final org.json.JSONObject diag = IosgramWsProxy.warpDiagJson();
            if (diag != null && diag.optBoolean("ok")) {
                tunRx = diag.optLong("tunnel_rx_bytes", -1);
                hsAge = diag.optLong("last_handshake_age_sec", -1);
                if (tunRx > 0 && lastTunRx >= 0 && tunRx > lastTunRx && curDown > 0) {
                    // Tunnel is actively receiving packets (e.g. TCP ACKs / keepalives / rekey); not dead.
                    upGrowingSince = 0;
                    upAtStallStart = -1;
                }
                if (tunRx >= 0) {
                    lastTunRx = tunRx;
                }
            }
        } else {
            lastTunRx = -1;
        }

        final boolean warpZeroDown = warp && curDown == 0L && curUp >= 1536L;
        final boolean idleConnected = connected && curDown > 0L
            && (upAtStallStart < 0L || (curUp >= 0L && curUp - upAtStallStart < CONNECTED_STALL_MIN_UP_DELTA));
        final long downThreshold = warpZeroDown
            ? WARP_ZERO_DOWN_STALL_MS
            : ((connected && curDown > 0L) ? CONNECTED_DOWN_STALL_MS : DOWN_STALL_MS);
        final long connectThreshold = (warp && curDown <= 0L) ? Math.min(CONNECTING_STALL_MS, 22_000L) : CONNECTING_STALL_MS;

        final String diagNote = "state=" + state + " up=" + curUp + " down=" + curDown
            + (tunRx >= 0 ? (" tun_rx=" + tunRx) : "")
            + (hsAge >= 0 ? (" hs_age=" + hsAge + "s") : "");

        if (upGrowingSince != 0 && !idleConnected && now - upGrowingSince >= downThreshold) {
            restart(IosgramConfig.t("данные не приходят", "no incoming data"), false, warp, warpZeroDown, diagNote);
        } else if (connectingSince != 0 && now - connectingSince >= connectThreshold) {
            restart(IosgramConfig.t("долго нет соединения", "stuck connecting"), false, warp, warpZeroDown, diagNote);
        }
    }

    private static long field(String s, String name) {
        final int i = s.indexOf(name);
        if (i < 0) return -1;
        int j = i + name.length(), e = j;
        while (e < s.length() && Character.isDigit(s.charAt(e))) e++;
        if (e == j) return -1;
        try {
            return Long.parseLong(s.substring(j, e));
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private static void restart(String reason, boolean immediate, boolean rotateWarp, boolean downlinkStalled, String diagNote) {
        final long now = SystemClock.elapsedRealtime();
        final long effectiveMinBackoff = (rotateWarp && consecutiveWarpStalls <= 3)
            ? WARP_FAST_ROTATE_BACKOFF_MS
            : MIN_BACKOFF_MS;
        final long gateBackoff = Math.min(backoffMs, rotateWarp && consecutiveWarpStalls <= 3 ? WARP_FAST_ROTATE_BACKOFF_MS : backoffMs);
        if (!immediate && lastRestartAt != 0 && now - lastRestartAt < gateBackoff) {
            return;
        }
        if (rotateWarp && !immediate) {
            consecutiveWarpStalls++;
        }
        if (!immediate) {
            if (rotateWarp && consecutiveWarpStalls <= 3) {
                backoffMs = WARP_FAST_ROTATE_BACKOFF_MS;
            } else {
                backoffMs = lastRestartAt != 0 && now - lastRestartAt < backoffMs * 3
                    ? Math.min(MAX_BACKOFF_MS, backoffMs * 2)
                    : effectiveMinBackoff;
            }
        }
        lastRestartAt = now;
        restarting = true;
        restartCount++;
        lastRestartWallTime = System.currentTimeMillis();
        lastRestartReason = reason;
        FileLog.d("iosgram ws-proxy watchdog: restart (" + reason + "), rotateWarp=" + rotateWarp + ", " + diagNote + ", nextBackoff=" + backoffMs + "ms");
        IosgramWsProxyLog.recordWarn("WATCHDOG_RESTART",
            "restart #" + restartCount + ": " + reason
                + (rotateWarp ? (" [warp_rotate#" + consecutiveWarpStalls + "]") : "")
                + " (" + diagNote + ", backoff=" + (backoffMs / 1000L) + "s)");
        if (rotateWarp) {
            IosgramWsProxy.rotateWarpOnStall(downlinkStalled, consecutiveWarpStalls, (ok, err) -> {
                if (IosgramWsProxy.wasLastRotateProbeOk()) {
                    consecutiveWarpStalls = 0;
                    backoffMs = MIN_BACKOFF_MS;
                }
                // Stamp cooldown AFTER async probing/restart completes so probe duration does not eat it.
                lastRestartAt = SystemClock.elapsedRealtime();
                restarting = false;
                resetState();
            });
        } else {
            IosgramWsProxy.start((ok, err) -> {
                lastRestartAt = SystemClock.elapsedRealtime();
                restarting = false;
                resetState();
            });
        }
    }

    /** One line for the proxy screen footer, or null. */
    public static String statusLine() {
        if (restartCount == 0 || lastRestartReason == null) return null;
        final String time = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date(lastRestartWallTime));
        return IosgramConfig.t("Автоперезапуск: ", "Auto-restart: ") + restartCount + ", " + time + ", " + lastRestartReason;
    }
}
