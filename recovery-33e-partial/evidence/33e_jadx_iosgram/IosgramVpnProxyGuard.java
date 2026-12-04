package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.tgnet.ConnectionsManager;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramVpnProxyGuard {
    private static final String KEY_ENABLED = "disable_proxy_on_vpn";
    private static final String KEY_PAUSED_STD = "vpn_guard_paused_std_proxy";
    private static final String KEY_PAUSED_WS = "vpn_guard_paused_ws_proxy";
    private static volatile boolean lastKnownVpn = false;
    private static volatile boolean registered = false;

    static {
    }

    private IosgramVpnProxyGuard() {
    }

    public static boolean enabled() {
        return IosgramConfig.prefs().getBoolean("disable_proxy_on_vpn", false);
    }

    public static void setEnabled(boolean r2) {
        IosgramConfig.prefs().edit().putBoolean("disable_proxy_on_vpn", r2).apply();
        ensureRegistered();
        if (r2 == false) goto L6;
        evaluateNow();
        return;
    L6:
        restoreIfPaused();
    }

    public static synchronized void ensureRegistered() {
        monitor-enter(IosgramVpnProxyGuard.class);
    L25:
        th = move-exception;
        throw th;
    L5:
        if (registered == false) goto L8;
        monitor-exit(IosgramVpnProxyGuard.class);
        return;
    L8:
        Context r1 = ApplicationLoader.applicationContext;     // Catch: Throwable -> L25
        if (r1 != null) goto L13;
        monitor-exit(IosgramVpnProxyGuard.class);
        return;
    L13:
        registered = true;     // Catch: Throwable -> L25
        ConnectivityManager r2 = (ConnectivityManager) r1.getSystemService("connectivity");     // Catch: Throwable -> L18
        if (r2 == null) goto L20;
        r2.registerNetworkCallback(new NetworkRequest.Builder().removeCapability(15).build(), new AnonymousClass1());     // Catch: Throwable -> L18
    L20:
        AndroidUtilities.runOnUIThread(new IosgramVpnProxyGuard$$ExternalSyntheticLambda0(), 600);     // Catch: Throwable -> L25
        monitor-exit(IosgramVpnProxyGuard.class);
        return;
    L18:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L25
        goto L20
    }

    public static boolean isVpnActive() {
        Context r1 = ApplicationLoader.applicationContext;     // Catch: Throwable -> L38
        if (r1 == null) goto L17;
        ConnectivityManager r2 = (ConnectivityManager) r1.getSystemService("connectivity");     // Catch: Throwable -> L38
        if (r2 == null) goto L17;
        Network[] r3 = r2.getAllNetworks();     // Catch: Throwable -> L38
        if (r3 == null) goto L17;
        int r4 = r3.length;     // Catch: Throwable -> L38
        int r5 = 0;
    L10:
        if (r5 >= r4) goto L17;
        NetworkCapabilities r6 = r2.getNetworkCapabilities(r3[r5]);     // Catch: Throwable -> L38
        if (r6 == null) goto L16;
        if (r6.hasTransport(4) == false) goto L16;
        return true;
    L16:
        r5 = r5 + 1;     // Catch: Throwable -> L38
    L17:
        Enumeration<NetworkInterface> r7 = NetworkInterface.getNetworkInterfaces();     // Catch: Throwable -> L38
        if (r7 == null) goto L37;
        Iterator r8 = Collections.list(r7).iterator();     // Catch: Throwable -> L38
    L20:
        if (r8.hasNext() == false) goto L37;
        NetworkInterface r9 = (NetworkInterface) r8.next();     // Catch: Throwable -> L38
        if (r9.isUp() == false) goto L20;
        if (r9.getName() == null) goto L27;
        String r10 = r9.getName().toLowerCase(Locale.ROOT);     // Catch: Throwable -> L38
    L29:
        if (r10.startsWith("tun") == true) goto L36;
        if (r10.startsWith("ppp") == true) goto L36;
        if (r10.startsWith("pptp") == true) goto L36;
        if (r10.startsWith("wg") == false) goto L20;
    L36:
        return true;
    L27:
        r10 = "";
    L37:
        return false;
    }

    public static void evaluateNow() {
        if (enabled() == true) goto L5;
        return;
    L5:
        boolean r0 = isVpnActive();
        lastKnownVpn = r0;
        if (r0 == false) goto L9;
        pauseActiveProxyIfNeeded();
        return;
    L9:
        restoreIfPaused();
    }

    private static void pauseActiveProxyIfNeeded() {
        SharedPreferences r0 = MessagesController.getGlobalMainSettings();
        boolean r3 = r0.getBoolean("proxy_enabled", false);
        if (IosgramWsProxy.isRunning() == false) goto L5;
    L7:
        boolean r4 = true;
    L8:
        if (r3 == true) goto L10;
        if (r4 == true) goto L10;
        return;
    L10:
        IosgramConfig.prefs().edit().putBoolean("vpn_guard_paused_std_proxy", r3).putBoolean("vpn_guard_paused_ws_proxy", r4).apply();
        if (r4 == false) goto L13;
        IosgramWsProxy.stop(null);
    L13:
        if (r3 == false) goto L20;
        r0.edit().putBoolean("proxy_enabled", false).putBoolean("proxy_enabled_calls", false).commit();
        if (SharedConfig.currentProxy == null) goto L17;
        ConnectionsManager.setProxySettings(false, SharedConfig.currentProxy.settings);
    L17:
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged, new Object[0]);
        return;
    L20:
        return;
    L5:
        if (IosgramWsProxy.enabled() == true) goto L7;
        r4 = false;
        goto L8
    }

    private static void restoreIfPaused() {
        SharedPreferences r0 = IosgramConfig.prefs();
        boolean r3 = r0.getBoolean("vpn_guard_paused_std_proxy", false);
        boolean r5 = r0.getBoolean("vpn_guard_paused_ws_proxy", false);
        if (r3 == true) goto L5;
        if (r5 == true) goto L5;
        return;
    L5:
        r0.edit().putBoolean("vpn_guard_paused_std_proxy", false).putBoolean("vpn_guard_paused_ws_proxy", false).apply();
        if (r5 == false) goto L9;
        IosgramWsProxy.start(null);
        return;
    L9:
        if (r3 == true) goto L11;
        return;
    L11:
        if (SharedConfig.currentProxy == null) goto L16;
        SharedConfig.ProxyInfo r1 = SharedConfig.currentProxy;
        MessagesController.getGlobalMainSettings().edit().putBoolean("proxy_enabled", true).commit();
        ConnectionsManager.setProxySettings(true, r1.settings);
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged, new Object[0]);
        return;
    }
}
