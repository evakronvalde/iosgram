package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;

public final class IosgramVpnProxyGuard {
    private static final String KEY_ENABLED = "disable_proxy_on_vpn";
    private static final String KEY_PAUSED_STD = "vpn_guard_paused_std_proxy";
    private static final String KEY_PAUSED_WS = "vpn_guard_paused_ws_proxy";
    private static volatile boolean lastKnownVpn = false;
    private static volatile boolean registered = false;
    private static ConnectivityManager.NetworkCallback networkCallback;
    private static final AtomicBoolean evalInFlight = new AtomicBoolean(false);
    private static final Runnable EVALUATE_RUNNABLE = IosgramVpnProxyGuard::evaluateNow;

    private IosgramVpnProxyGuard() {
    }

    public static boolean enabled() {
        return IosgramConfig.prefs().getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(boolean z) {
        IosgramConfig.prefs().edit().putBoolean(KEY_ENABLED, z).apply();
        if (z) {
            ensureRegistered();
            scheduleEvaluate(150L);
        } else {
            unregisterIfRegistered();
            restoreIfPaused();
        }
    }

    private static void scheduleEvaluate(long delayMs) {
        AndroidUtilities.cancelRunOnUIThread(EVALUATE_RUNNABLE);
        AndroidUtilities.runOnUIThread(EVALUATE_RUNNABLE, delayMs);
    }

    public static synchronized void ensureRegistered() {
        if (!enabled()) {
            unregisterIfRegistered();
            return;
        }
        if (registered) {
            return;
        }
        Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return;
        }
        try {
            ConnectivityManager connectivityManager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (connectivityManager != null) {
                NetworkRequest request = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    .build();
                ConnectivityManager.NetworkCallback cb = new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onAvailable(Network network) {
                        scheduleEvaluate(250L);
                    }

                    @Override
                    public void onLost(Network network) {
                        scheduleEvaluate(350L);
                    }

                    @Override
                    public void onCapabilitiesChanged(Network network, NetworkCapabilities networkCapabilities) {
                        boolean vpnNow = networkCapabilities != null && networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
                        if (vpnNow != lastKnownVpn) {
                            scheduleEvaluate(300L);
                        }
                    }
                };
                connectivityManager.registerNetworkCallback(request, cb);
                networkCallback = cb;
                registered = true;
            }
        } catch (Throwable th) {
            FileLog.e(th);
        }
        scheduleEvaluate(600L);
    }

    private static synchronized void unregisterIfRegistered() {
        AndroidUtilities.cancelRunOnUIThread(EVALUATE_RUNNABLE);
        if (!registered && networkCallback == null) {
            return;
        }
        ConnectivityManager.NetworkCallback cb = networkCallback;
        networkCallback = null;
        registered = false;
        if (cb != null) {
            try {
                Context context = ApplicationLoader.applicationContext;
                if (context != null) {
                    ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
                    if (cm != null) {
                        cm.unregisterNetworkCallback(cb);
                    }
                }
            } catch (Throwable ignore) {
            }
        }
    }

    public static boolean isVpnActive() {
        ConnectivityManager connectivityManager;
        try {
            Context context = ApplicationLoader.applicationContext;
            if (context != null && (connectivityManager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE)) != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Network active = connectivityManager.getActiveNetwork();
                    if (active != null) {
                        NetworkCapabilities caps = connectivityManager.getNetworkCapabilities(active);
                        if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                            return true;
                        }
                    }
                }
                Network[] allNetworks = connectivityManager.getAllNetworks();
                if (allNetworks != null) {
                    for (Network network : allNetworks) {
                        NetworkCapabilities networkCapabilities = connectivityManager.getNetworkCapabilities(network);
                        if (networkCapabilities != null && networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                            return true;
                        }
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
        if (!enabled()) {
            return;
        }
        if (!evalInFlight.compareAndSet(false, true)) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            final boolean vpnActive;
            try {
                vpnActive = isVpnActive();
            } finally {
                evalInFlight.set(false);
            }
            lastKnownVpn = vpnActive;
            AndroidUtilities.runOnUIThread(() -> {
                if (!enabled()) {
                    return;
                }
                if (vpnActive) {
                    pauseActiveProxyIfNeeded();
                } else {
                    restoreIfPaused();
                }
            });
        });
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
                globalMainSettings.edit().putBoolean("proxy_enabled", false).putBoolean("proxy_enabled_calls", false).apply();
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
            MessagesController.getGlobalMainSettings().edit().putBoolean("proxy_enabled", true).apply();
            ConnectionsManager.setProxySettings(true, proxyInfo.settings);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged, new Object[0]);
        }
    }
}
