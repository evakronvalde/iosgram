package org.telegram.ui.iosgram;

import android.os.SystemClock;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramWsProxyWatchdog {
    private static final long CONNECTING_STALL_MS = 15000;
    private static final long DOWN_STALL_MS = 12000;
    private static final long MAX_BACKOFF_MS = 120000;
    private static final long MIN_BACKOFF_MS = 15000;
    private static final long TICK_MS = 3000;
    private static final Runnable TICK_RUNNABLE = null;
    private static long backoffMs = 15000;
    private static long connectingSince = 0;
    private static long lastDown = -1;
    private static int lastNetworkKey = Integer.MIN_VALUE;
    private static long lastRestartAt = 0;
    public static String lastRestartReason = null;
    public static long lastRestartWallTime = 0;
    private static long lastUp = -1;
    public static int restartCount;
    private static boolean restarting;
    private static boolean scheduled;
    private static long upGrowingSince;

    public static /* synthetic */ void $r8$lambda$gCMgS6eq3rlIRrDpjTayyxapKbY() {
        tick();
    }

    public static boolean enabled() {
        return true;
    }

    private IosgramWsProxyWatchdog() {
    }

    static {
        TICK_RUNNABLE = new IosgramWsProxyWatchdog$$ExternalSyntheticLambda0();
    }

    public static void start() {
        AndroidUtilities.runOnUIThread(new IosgramWsProxyWatchdog$$ExternalSyntheticLambda2());
    }

    static /* synthetic */ void lambda$start$0() {
        if (scheduled == false) goto L5;
        return;
    L5:
        if (enabled() == false) goto L9;
        scheduled = true;
        resetState();
        Runnable r0 = TICK_RUNNABLE;
        AndroidUtilities.cancelRunOnUIThread(r0);
        AndroidUtilities.runOnUIThread(r0, 3000);
        return;
    }

    public static void stop() {
        AndroidUtilities.runOnUIThread(new IosgramWsProxyWatchdog$$ExternalSyntheticLambda3());
    }

    static /* synthetic */ void lambda$stop$1() {
        scheduled = false;
        AndroidUtilities.cancelRunOnUIThread(TICK_RUNNABLE);
    }

    private static void resetState() {
        connectingSince = 0;
        lastDown = -1;
        lastUp = -1;
        upGrowingSince = 0;
        lastNetworkKey = networkKey();
    }

    private static int networkKey() {
        int r0 = 0;
        boolean r1 = ApplicationLoader.isConnectedToWiFi();     // Catch: Throwable -> L8
        if (ApplicationLoader.isNetworkOnline() == false) goto L7;
        r0 = 2;
    L7:
        return (r1 ? 1 : 0) | r0;
    L8:
        return 0;
    }

    private static void tick() {
        if (scheduled == false) goto L20;
    L8:
        th = move-exception;
        FileLog.e(th);
    L11:
        if (scheduled == false) goto L21;
        Runnable r0 = TICK_RUNNABLE;
        if (ApplicationLoader.mainInterfacePaused == false) goto L15;
        long r1 = 15000;
    L16:
        AndroidUtilities.runOnUIThread(r0, r1);
        return;
    L15:
        r1 = 3000;
        goto L16
    L21:
        return;
    L5:
        if (ApplicationLoader.mainInterfacePaused == true) goto L11;
        check();     // Catch: Throwable -> L8
        goto L11
    }

    private static void check() {
        if (enabled() == true) goto L5;
    L74:
        scheduled = false;
        return;
    L5:
        if (IosgramWsProxy.enabled() == false) goto L74;
        if (restarting == false) goto L9;
        return;
    L9:
        if (IosgramWsProxy.isRunning() == true) goto L11;
        return;
    L11:
        if (IosgramWsProxy.turnedOffInTelegram() == false) goto L14;
        scheduled = false;
        IosgramWsProxy.stop(null);
        return;
    L14:
        long r2 = SystemClock.elapsedRealtime();
        boolean r0 = ApplicationLoader.isNetworkOnline();
        if ("warp".equals(IosgramWsProxy.mode()) == true) goto L17;
    L19:
        boolean r4 = false;
    L20:
        int r6 = networkKey();
        if (r6 == lastNetworkKey) goto L28;
        lastNetworkKey = r6;
        if (r4 == false) goto L28;
        if (r0 == false) goto L28;
        restart(IosgramConfig.t("сменилась сеть", "network changed"), true);
        return;
    L28:
        if (r0 == true) goto L31;
        connectingSince = 0;
        upGrowingSince = 0;
        return;
    L31:
        int r1 = ConnectionsManager.getInstance(UserConfig.selectedAccount).getConnectionState();
        if (r1 == 1) goto L36;
        if (r1 == 4) goto L36;
    L40:
        connectingSince = 0;
    L41:
        String r3 = IosgramWsProxy.stats();
        if (r3 != null) goto L44;
    L62:
        long r8 = connectingSince;
        if (r8 != 0) goto L65;
    L68:
        long r5 = upGrowingSince;
        if (r5 != 0) goto L71;
        return;
    L71:
        if ((r2 - r5) < 12000) goto L79;
        restart(IosgramConfig.t("данные не приходят", "no incoming data"), false);
        return;
    L79:
        return;
    L65:
        if ((r2 - r8) < 15000) goto L68;
        restart(IosgramConfig.t("долго нет соединения", "stuck connecting"), false);
        return;
    L44:
        if (r3.startsWith("mt;") == false) goto L62;
        long r9 = field(r3, "bytes_up=");
        long r10 = field(r3, "bytes_down=");
        if (r9 < 0) goto L62;
        if (r10 < 0) goto L62;
        long r12 = lastDown;
        if (r12 >= 0) goto L52;
    L54:
        long r13 = lastUp;
        if (r13 >= 0) goto L57;
    L61:
        lastUp = r9;
        lastDown = r10;
        goto L62
    L57:
        if (r9 <= r13) goto L61;
        if (upGrowingSince != 0) goto L61;
        upGrowingSince = r2;
        goto L61
    L52:
        if (r10 == r12) goto L54;
        upGrowingSince = 0;
        backoffMs = 15000;
    L36:
        if (ApplicationLoader.mainInterfacePaused == true) goto L40;
        if (connectingSince != 0) goto L41;
        connectingSince = r2;
        goto L41
    L17:
        if (IosgramWsProxy.hasWarpProfile() == false) goto L19;
        r4 = true;
        goto L20
    }

    private static long field(String r4, String r5) {
        int r0 = r4.indexOf(r5);
        if (r0 >= 0) goto L5;
        return -1;
    L5:
        int r1 = r0 + r5.length();
        int r6 = r1;
    L7:
        if (r6 >= r4.length()) goto L11;
        if (Character.isDigit(r4.charAt(r6)) == false) goto L11;
        r6 = r6 + 1;
    L11:
        if (r6 != r1) goto L16;
        return -1;
    L16:
        return Long.parseLong(r4.substring(r1, r6));
    L15:
        return -1;
    }

    private static void restart(String r9, boolean r10) {
        long r0 = SystemClock.elapsedRealtime();
        if (r10 == true) goto L10;
        long r4 = lastRestartAt;
        if (r4 == 0) goto L10;
        if ((r0 - r4) >= backoffMs) goto L10;
        return;
    L10:
        if (r10 == true) goto L18;
        long r5 = lastRestartAt;
        if (r5 == 0) goto L16;
        long r2 = r0 - r5;
        long r6 = backoffMs;
        if (r2 >= (3 * r6)) goto L16;
        long r3 = Math.min(120000, r6 << 1);
    L17:
        backoffMs = r3;
    L16:
        r3 = 15000;
    L18:
        lastRestartAt = r0;
        restarting = true;
        restartCount++;
        lastRestartWallTime = System.currentTimeMillis();
        lastRestartReason = r9;
        FileLog.d("iosgram ws-proxy watchdog: restart (" + r9 + ")");
        IosgramWsProxy.start(new IosgramWsProxyWatchdog$$ExternalSyntheticLambda1());
    }

    static /* synthetic */ void lambda$restart$2(boolean r0, String r1) {
        restarting = false;
        resetState();
    }

    public static String statusLine() {
        if (restartCount != 0) goto L5;
        return null;
    L5:
        if (lastRestartReason != null) goto L7;
        return null;
    L7:
        return IosgramConfig.t("Автоперезапуск: ", "Auto-restart: ") + restartCount + ", " + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(lastRestartWallTime)) + " (" + lastRestartReason + ")";
    }
}
