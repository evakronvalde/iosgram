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
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.tgnet.ConnectionsManager;

public final class IosgramVpnProxyGuard {
    private static final String KEY_ENABLED = "disable_proxy_on_vpn";
    private static final String KEY_PAUSED_STD = "vpn_guard_paused_std_proxy";
    private static final String KEY_PAUSED_WS = "vpn_guard_paused_ws_proxy";
    private static volatile boolean lastKnownVpn = false;
    private static volatile boolean registered = false;

    private IosgramVpnProxyGuard() {
    }

    public static boolean enabled() {
        return IosgramConfig.prefs().getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(boolean z) {
        IosgramConfig.prefs().edit().putBoolean(KEY_ENABLED, z).apply();
        ensureRegistered();
        if (z) {
            evaluateNow();
        } else {
            restoreIfPaused();
        }
    }

    public static synchronized void ensureRegistered() {
        if (registered) {
            return;
        }
        Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return;
        }
        registered = true;
        try {
            ConnectivityManager connectivityManager = (ConnectivityManager) context.getSystemService("connectivity");
            if (connectivityManager != null) {
                connectivityManager.registerNetworkCallback(new NetworkRequest.Builder().removeCapability(15).build(), new ConnectivityManager.NetworkCallback() { // from class: org.telegram.ui.iosgram.IosgramVpnProxyGuard.1
                    @Override // android.net.ConnectivityManager.NetworkCallback
                    public void onAvailable(Network network) {
                        AndroidUtilities.runOnUIThread(() -> IosgramVpnProxyGuard.evaluateNow(), 250L);
                    }

                    @Override // android.net.ConnectivityManager.NetworkCallback
                    public void onLost(Network network) {
                        AndroidUtilities.runOnUIThread(() -> IosgramVpnProxyGuard.evaluateNow(), 350L);
                    }

                    @Override // android.net.ConnectivityManager.NetworkCallback
                    public void onCapabilitiesChanged(Network network, NetworkCapabilities networkCapabilities) {
                        AndroidUtilities.runOnUIThread(() -> IosgramVpnProxyGuard.evaluateNow(), 250L);
                    }
                });
            }
        } catch (Throwable th) {
            FileLog.e(th);
        }
        AndroidUtilities.runOnUIThread(() -> IosgramVpnProxyGuard.evaluateNow(), 600L);
    }

    public static boolean isVpnActive() {
        ConnectivityManager connectivityManager;
        Network[] allNetworks;
        try {
            Context context = ApplicationLoader.applicationContext;
            if (context != null && (connectivityManager = (ConnectivityManager) context.getSystemService("connectivity")) != null && (allNetworks = connectivityManager.getAllNetworks()) != null) {
                for (Network network : allNetworks) {
                    NetworkCapabilities networkCapabilities = connectivityManager.getNetworkCapabilities(network);
                    if (networkCapabilities != null && networkCapabilities.hasTransport(4)) {
                        return true;
                    }
                }
            }
            Enumeration<NetworkInterface> networkInterfaces = NetworkInterface.getNetworkInterfaces();
            if (networkInterfaces != null) {
                for (NetworkInterface networkInterface : Collections.list(networkInterfaces)) {
                    if (networkInterface.isUp()) {
                        String lowerCase = networkInterface.getName() != null ? networkInterface.getName().toLowerCase(Locale.ROOT) : "";
                        if (lowerCase.startsWith("tun") || lowerCase.startsWith("ppp") || lowerCase.startsWith("pptp") || lowerCase.startsWith("wg")) {
                            return true;
                        }
                    }
                }
            }
        } catch (Throwable unused) {
        }
        return false;
    }

    public static void evaluateNow() {
        if (enabled()) {
            boolean zIsVpnActive = isVpnActive();
            lastKnownVpn = zIsVpnActive;
            if (zIsVpnActive) {
                pauseActiveProxyIfNeeded();
            } else {
                restoreIfPaused();
            }
        }
    }

    private static void pauseActiveProxyIfNeeded() {
        SharedPreferences globalMainSettings = MessagesController.getGlobalMainSettings();
        boolean z = globalMainSettings.getBoolean("proxy_enabled", false);
        boolean z2 = IosgramWsProxy.isRunning() || IosgramWsProxy.enabled();
        if (z || z2) {
            IosgramConfig.prefs().edit().putBoolean(KEY_PAUSED_STD, z).putBoolean(KEY_PAUSED_WS, z2).apply();
            if (z2) {
                IosgramWsProxy.stop(null);
            }
            if (z) {
                globalMainSettings.edit().putBoolean("proxy_enabled", false).putBoolean("proxy_enabled_calls", false).commit();
                if (SharedConfig.currentProxy != null) {
                    ConnectionsManager.setProxySettings(false, SharedConfig.currentProxy.settings);
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged, new Object[0]);
            }
        }
    }

    private static void restoreIfPaused() {
        SharedPreferences sharedPreferencesPrefs = IosgramConfig.prefs();
        boolean z = sharedPreferencesPrefs.getBoolean(KEY_PAUSED_STD, false);
        boolean z2 = sharedPreferencesPrefs.getBoolean(KEY_PAUSED_WS, false);
        if (z || z2) {
            sharedPreferencesPrefs.edit().putBoolean(KEY_PAUSED_STD, false).putBoolean(KEY_PAUSED_WS, false).apply();
            if (z2) {
                IosgramWsProxy.start(null);
                return;
            }
            if (!z || SharedConfig.currentProxy == null) {
                return;
            }
            SharedConfig.ProxyInfo proxyInfo = SharedConfig.currentProxy;
            MessagesController.getGlobalMainSettings().edit().putBoolean("proxy_enabled", true).commit();
            ConnectionsManager.setProxySettings(true, proxyInfo.settings);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged, new Object[0]);
        }
    }
}
