package org.telegram.ui.iosgram;

import javax.net.ssl.SNIHostName;
import android.app.Activity;
import android.app.Application;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.utils.proxy.ProxySettings;

public final class IosgramWsProxy {
    private static final String DEFAULT_I1 = "<r 2><b 0x858000010001000000000669636c6f756403636f6d0000010001c00c000100010000105a00044d583737>";
    public static final String PREFS = "iosgram_wsproxy";
    private static final String WARP_API = "api.cloudflareclient.com";
    private static final String WARP_PROBE_TARGET = "149.154.175.50:443";
    private static final String WARP_REG = "/v0a4005/reg";
    private static Throwable loadError;
    private static boolean loaded;
    private static volatile boolean running;
    private static boolean runningMt;
    private static volatile int runningPort;
    private static volatile boolean sFreezerWatchdogInstalled;
    private static volatile long sLastProbeUptimeMs;
    private static volatile boolean sProbing;

    public static boolean isProbing() {
        return sProbing;
    }
    public static final String MODE_AUTO = "auto";
    public static final String MODE_DIRECT = "direct_with_fallback";
    public static final String MODE_CF_FIRST = "cf_first";
    public static final String MODE_CF_ONLY = "cf_only";
    public static final String MODE_WORKER_FIRST = "worker_first";
    public static final String MODE_WORKER_ONLY = "worker_only";
    public static final String MODE_DIRECT_ONLY = "direct_only";
    public static final String MODE_WARP = "warp";
    public static final String[] MODES = {MODE_AUTO, MODE_DIRECT, MODE_CF_FIRST, MODE_CF_ONLY, MODE_WORKER_FIRST, MODE_WORKER_ONLY, MODE_DIRECT_ONLY, MODE_WARP};
    private static final String[] WARP_FALLBACK_ENDPOINTS = {"162.159.195.1:2408", "188.114.98.1:7559", "188.114.98.1:2408", "162.159.192.1:2408"};

    public interface Callback {
        void run(boolean z, String str);
    }

    public static final class Diagnostics {
        public String report;
        public String summary;
    }

    public interface Progress {
        void onStage(String str);
    }

    private static native int nativeConfigureWarp(String str, int i, int i2, int i3);

    private static native String nativeKeyPair();

    private static native String nativeMtStatus();

    private static native String nativeProbeWarp(String str, String str2, long j);

    private static native String nativeRegisterWarp(String str, String str2, long j);

    private static native int nativeResetWarp();

    private static native void nativeSetPoolSize(int i);

    private static native int nativeStart(String str, int i, String str2, int i2);

    private static native int nativeStartMt(String str, int i, String str2, String str3, int i2);

    private static native String nativeStats();

    private static native String nativeStatus();

    private static native int nativeStop();

    private static native int nativeStopMt();

    private static native int nativeValidateWarp(String str);

    private IosgramWsProxy() {
    }

    public static String mtSecret() {
        String string = prefs().getString("mt_secret", null);
        if (string != null && string.matches("[0-9a-f]{32}")) {
            return string;
        }
        byte[] bArr = new byte[16];
        new SecureRandom().nextBytes(bArr);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            sb.append(String.format(Locale.US, "%02x", Integer.valueOf(bArr[i] & 255)));
        }
        String string2 = sb.toString();
        prefs().edit().putString("mt_secret", string2).apply();
        return string2;
    }

    public static boolean mtFrontend() {
        return !"socks5".equals(prefs().getString("frontend", "mtproto"));
    }

    public static synchronized boolean ensureLoaded() {
        if (loaded) {
            return true;
        }
        if (loadError != null) {
            return false;
        }
        try {
            System.loadLibrary("tgwsproxy");
            System.loadLibrary("iosgramws");
            loaded = true;
        } catch (Throwable th) {
            loadError = th;
            FileLog.e(th);
        }
        return loaded;
    }

    public static String loadErrorText() {
        if (loadError == null) {
            return null;
        }
        return loadError.getClass().getSimpleName() + ": " + loadError.getMessage();
    }

    public static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, 0);
    }

    public static boolean enabled() {
        return prefs().getBoolean("enabled", false);
    }

    public static int port() {
        return prefs().getInt("port", 1080);
    }

    public static String mode() {
        return prefs().getString("mode", MODE_AUTO);
    }

    public static String cfDomains() {
        return prefs().getString("cf_domains", "");
    }

    public static String workerDomain() {
        return prefs().getString("worker", "");
    }

    public static String workerTransport() {
        String s = prefs().getString("worker_transport", "auto");
        if ("chunk_relay".equals(s) || "legacy_websocket".equals(s) || "auto".equals(s)) {
            return s;
        }
        return "auto";
    }

    public static String workerTransportTitle(String s) {
        if ("chunk_relay".equals(s)) {
            return "Chunk Relay (HTTPS / DO)";
        }
        if ("legacy_websocket".equals(s)) {
            return "Flowseal WebSocket (/apiws)";
        }
        return IosgramConfig.t("Авто (Chunk Relay → WebSocket)", "Auto (Chunk Relay → WebSocket)");
    }

    public static boolean cfNoTls() {
        return prefs().getBoolean("cf_no_tls", true);
    }

    public static int poolSize() {
        return prefs().getInt("pool", 4);
    }

    public static boolean isRunning() {
        return running;
    }

    public static void ensureFreezerWatchdog() {
        ConnectivityManager connectivityManager;
        if (sFreezerWatchdogInstalled || ApplicationLoader.applicationContext == null) {
            return;
        }
        sFreezerWatchdogInstalled = true;
        try {
            if (ApplicationLoader.applicationContext instanceof Application) {
                ((Application) ApplicationLoader.applicationContext).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() { // from class: org.telegram.ui.iosgram.IosgramWsProxy.1
                    @Override // android.app.Application.ActivityLifecycleCallbacks
                    public void onActivityCreated(Activity activity, Bundle bundle) {
                    }

                    @Override // android.app.Application.ActivityLifecycleCallbacks
                    public void onActivityDestroyed(Activity activity) {
                    }

                    @Override // android.app.Application.ActivityLifecycleCallbacks
                    public void onActivityPaused(Activity activity) {
                    }

                    @Override // android.app.Application.ActivityLifecycleCallbacks
                    public void onActivitySaveInstanceState(Activity activity, Bundle bundle) {
                    }

                    @Override // android.app.Application.ActivityLifecycleCallbacks
                    public void onActivityStarted(Activity activity) {
                    }

                    @Override // android.app.Application.ActivityLifecycleCallbacks
                    public void onActivityStopped(Activity activity) {
                    }

                    @Override // android.app.Application.ActivityLifecycleCallbacks
                    public void onActivityResumed(Activity activity) {
                        IosgramWsProxy.probeAndHealAfterFreeze();
                    }
                });
            }
            if (Build.VERSION.SDK_INT < 24 || (connectivityManager = (ConnectivityManager) ApplicationLoader.applicationContext.getSystemService("connectivity")) == null) {
                return;
            }
            connectivityManager.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() { // from class: org.telegram.ui.iosgram.IosgramWsProxy.2
                @Override // android.net.ConnectivityManager.NetworkCallback
                public void onAvailable(Network network) {
                    IosgramWsProxy.probeAndHealAfterFreeze();
                }
            });
        } catch (Throwable unused) {
        }
    }

    public static void probeAndHealAfterFreeze() {
        IosgramWsProxyWatchdog.onForeground();
        if (enabled() && loaded) {
            long jUptimeMillis = SystemClock.uptimeMillis();
            if (jUptimeMillis - sLastProbeUptimeMs >= 5000) {
                sLastProbeUptimeMs = jUptimeMillis;
                Utilities.globalQueue.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda10
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramWsProxy.lambda_probeAndHealAfterFreeze_2();
                    }
                });
            }
        }
    }

    static void lambda_probeAndHealAfterFreeze_2() {
        int iPort;
        if (enabled()) {
            if (runningPort > 0) {
                iPort = runningPort;
            } else {
                iPort = mtFrontend() ? 1443 : port();
            }
            try {
                Socket socket = new Socket();
                try {
                    socket.connect(new InetSocketAddress("127.0.0.1", iPort), 500);
                    try {
                        socket.close();
                    } catch (Throwable unused) {
                    }
                } catch (Throwable th) {
                    try {
                        socket.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                    throw th;
                }
            } catch (Throwable unused2) {
                FileLog.d("iosgram ws: POT-04 freezer thaw detected dead loopback on " + iPort + " — restarting");
                IosgramWsProxyLog.recordWarn("DOZE_FREEZER", "Freezer/Doze thaw detected dead loopback on 127.0.0.1:" + iPort + " — auto-restarting");
                stop(new Callback() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda15
                    @Override // org.telegram.ui.iosgram.IosgramWsProxy.Callback
                    public final void run(boolean z, String str) {
                        IosgramWsProxy.start(null);
                    }
                });
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda16
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramWsProxy.lambda_probeAndHealAfterFreeze_1();
                    }
                });
            }
        }
    }

    static void lambda_probeAndHealAfterFreeze_1() {
        for (int i = 0; i < 5; i++) {
            if (UserConfig.getInstance(i).isClientActivated()) {
                ConnectionsManager.getInstance(i).checkConnection();
            }
        }
    }

    public static void onTrimMemory(final int i) {
        if (loaded && running) {
            Utilities.globalQueue.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda17
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramWsProxy.lambda_onTrimMemory_3(i);
                }
            });
        }
    }

    static void lambda_onTrimMemory_3(int i) {
        try {
            if (loaded && running) {
                nativeSetPoolSize(i >= 10 ? 1 : Math.min(2, poolSize()));
            }
        } catch (Throwable unused) {
        }
    }

    public static File warpConfigFile() {
        return new File(ApplicationLoader.getFilesDirFixed(), "iosgram_warp.conf");
    }

    public static boolean hasWarpProfile() {
        return warpConfigFile().exists() && warpConfigFile().length() > 0;
    }

    public static String modeTitle(String str) {
        str.hashCode();
        switch (str) {
            case "direct_only":
                return IosgramConfig.t("Только WebSocket", "WebSocket only");
            case "direct_with_fallback":
                return IosgramConfig.t("WebSocket, затем запасные", "WebSocket, then fallbacks");
            case "cf_first":
                return IosgramConfig.t("Сначала Cloudflare", "Cloudflare first");
            case "warp":
                return IosgramConfig.t("WARP (AmneziaWG)", "WARP (AmneziaWG)");
            case "worker_first":
                return IosgramConfig.t("Сначала CF Worker", "CF Worker first");
            case "cf_only":
                return IosgramConfig.t("Только Cloudflare", "Cloudflare only");
            case "worker_only":
                return IosgramConfig.t("Только CF Worker", "CF Worker only");
            default:
                return IosgramConfig.t("Авто", "Auto");
        }
    }

    private static boolean isCurrentNetworkWifi() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                ApplicationLoader.applicationContext.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                android.net.Network active = cm.getActiveNetwork();
                if (active == null) return false;
                android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(active);
                return caps != null && caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI);
            }
            android.net.NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected() && info.getType() == android.net.ConnectivityManager.TYPE_WIFI;
        } catch (Throwable ignore) {
            return false;
        }
    }

    private static ArrayList<String> parseHostList(String raw) {
        ArrayList<String> out = new ArrayList<>();
        if (raw == null) return out;
        for (String token : raw.split("[\\s,;|]+")) {
            String s = token.trim().toLowerCase(Locale.US);
            if (s.startsWith("https://")) s = s.substring(8);
            if (s.startsWith("http://")) s = s.substring(7);
            int slash = s.indexOf('/');
            if (slash >= 0) s = s.substring(0, slash);
            while (s.endsWith(".")) s = s.substring(0, s.length() - 1);
            if (!s.isEmpty() && !out.contains(s)) {
                out.add(s);
            }
        }
        return out;
    }

    static String buildConfig() {
        // Aligned 1:1 with upstream Regstar2/telegram-wsp (TgWsProxyController.java) and
        // Regstar2/tg-ws-proxy-android (ConnectionRuntimeConfig.kt).
        ArrayList<String> tokens = new ArrayList<>();
        String strMode = mode();
        boolean awgReady = hasWarpProfile();
        ArrayList<String> workers = parseHostList(workerDomain());
        boolean workerReady = !workers.isEmpty();
        boolean wifi = isCurrentNetworkWifi();

        String legacyMode = MODE_WARP.equals(strMode) ? MODE_AUTO : strMode;
        tokens.add("@connection_mode=" + legacyMode);
        tokens.add("@cfproxy=" + (!MODE_DIRECT_ONLY.equals(legacyMode) ? 1 : 0));
        tokens.add("@cfproxy_priority=" + ((MODE_CF_FIRST.equals(legacyMode) || MODE_AUTO.equals(legacyMode)) ? 1 : 0));
        tokens.add("@cfproxy_only=" + (MODE_CF_ONLY.equals(legacyMode) ? 1 : 0));
        tokens.add("@cfproxy_no_tls=" + (cfNoTls() ? 1 : 0));

        ArrayList<String> order = new ArrayList<>();
        boolean allowFallback;
        switch (strMode) {
            case "direct_only":
                order.add("direct_ws");
                allowFallback = false;
                break;
            case "direct_with_fallback":
                order.add("direct_ws");
                order.add("cf_proxy_ws");
                if (awgReady) order.add("awg_warp");
                if (workerReady) order.add("worker_ws");
                allowFallback = true;
                break;
            case "cf_first":
                order.add("cf_proxy_ws");
                if (awgReady) order.add("awg_warp");
                if (workerReady) order.add("worker_ws");
                if (wifi) order.add("direct_ws");
                allowFallback = true;
                break;
            case "warp":
                if (awgReady) order.add("awg_warp");
                order.add("cf_proxy_ws");
                if (workerReady) order.add("worker_ws");
                if (wifi) order.add("direct_ws");
                allowFallback = true;
                break;
            case "worker_first":
                if (workerReady) order.add("worker_ws");
                order.add("cf_proxy_ws");
                if (awgReady) order.add("awg_warp");
                if (wifi) order.add("direct_ws");
                allowFallback = true;
                break;
            case "cf_only":
                order.add("cf_proxy_ws");
                allowFallback = false;
                break;
            case "worker_only":
                order.add(workerReady ? "worker_ws" : "cf_proxy_ws");
                allowFallback = false;
                break;
            default:
                // Upstream Regstar2/telegram-wsp ROUTE_AUTO order: cf_proxy_ws -> awg_warp -> worker_ws -> direct_ws (Wi-Fi only)
                order.add("cf_proxy_ws");
                if (awgReady) order.add("awg_warp");
                if (workerReady) order.add("worker_ws");
                if (wifi) order.add("direct_ws");
                allowFallback = true;
                break;
        }
        if (order.isEmpty()) {
            order.add("cf_proxy_ws");
        }

        boolean allowDirect = order.contains("direct_ws");
        boolean allowCf = order.contains("cf_proxy_ws");
        boolean allowAwg = order.contains("awg_warp") && awgReady;
        boolean allowWorker = order.contains("worker_ws") && workerReady;

        tokens.add("@route_order=" + TextUtils.join("|", order));
        tokens.add("@route_direct_ws=" + (allowDirect ? 1 : 0));
        tokens.add("@route_worker_ws=" + (allowWorker ? 1 : 0));
        tokens.add("@route_cf_proxy_ws=" + (allowCf ? 1 : 0));
        tokens.add("@route_awg_warp=" + (allowAwg ? 1 : 0));
        tokens.add("@route_tcp_fallback=0");
        tokens.add("@preferred_route=" + order.get(0));
        tokens.add("@route_fallback=" + ((allowFallback && order.size() > 1) ? 1 : 0));
        tokens.add("@network_profile_type=" + (wifi ? "wifi" : "mobile"));
        tokens.add("@network_profile_id=" + (wifi ? "iosgram_wifi" : "iosgram_mobile"));
        tokens.add("@mtproto_worker_preconnect=0");

        if (allowAwg) {
            tokens.add("@awg_warp_config_path=" + warpConfigFile().getAbsolutePath());
        }

        ArrayList<String> manualCf = parseHostList(cfDomains());
        if (!manualCf.isEmpty()) {
            tokens.add("@cf_manual_domains=" + TextUtils.join("|", manualCf));
            tokens.add("@cfproxy_domain=" + manualCf.get(0));
            tokens.add("@cf_use_manual_domain=1");
        } else {
            // Up-to-date Flowseal/tg-ws-proxy cfproxy-domains.txt rotation pool (same source as Regstar2/telegram-wsp)
            tokens.add("@cf_cached_domains=pclead.com|offshor.com|cakeisalie.com|noskomnadzor.com|lovetrue.com|sorokdva.com|pyatdesyatdva.com|kartoshka.com|sorokodin.com|pyatdesyatodin.com|notelega.com|ebally.com|nebally.com|havegreatday.com|pomogite.com|fixtelega.com|sadnews.com|onedaychamp.com|stopblocking.com|nothingthere.com");
        }

        if (workerReady) {
            tokens.add("@worker_enabled=1");
            String wTrans = workerTransport();
            if ("legacy_websocket".equals(wTrans)) {
                tokens.add("@worker_transport=legacy_websocket");
            } else {
                tokens.add("@worker_transport=chunk_relay");
            }
            tokens.add("@worker_domain=" + workers.get(0));
            // Match upstream Regstar2: enable multi-worker failover ONLY when multiple distinct domains exist
            // (never duplicate a single domain into two synthetic candidates sharing one circuit breaker).
            if (workers.size() > 1) {
                tokens.add("@worker_failover_enabled=1");
                tokens.add("@worker_failover_max_attempts=" + workers.size());
                ArrayList<String> encoded = new ArrayList<>();
                for (int i = 0; i < workers.size(); i++) {
                    encoded.add("w" + (i + 1) + ":" + workers.get(i));
                }
                tokens.add("@worker_failover_candidates=" + TextUtils.join("|", encoded));
            } else {
                tokens.add("@worker_failover_enabled=0");
            }
        } else {
            tokens.add("@worker_enabled=0");
        }
        tokens.add("@worker_destination_mode=preserve_original_dst");
        tokens.add("@auto_strategy=balanced");
        return TextUtils.join(",", tokens);
    }

    public static void autoStart() {
        if (enabled()) {
            if (turnedOffInTelegram()) {
                prefs().edit().putBoolean("enabled", false).apply();
            } else {
                Utilities.globalQueue.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda13
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramWsProxy.start(null);
                    }
                });
            }
        }
    }

    private static volatile long lastStartOkElapsedMs;
    private static volatile String lastStartSignature;

    public static void start(Callback cb) {
        Utilities.globalQueue.postRunnable(() -> {
            final String sig = mode() + "|" + mtFrontend() + "|" + port() + "|" + poolSize()
                + "|" + workerTransport() + "|" + cfNoTls() + "|" + workerDomain().trim() + "|" + cfDomains().trim();
            final long nowElapsed = android.os.SystemClock.elapsedRealtime();
            // Deduplicate redundant back-to-back background starts (e.g. autoStart + VPN guard) within 2s
            if (cb == null && running && sig.equals(lastStartSignature) && (nowElapsed - lastStartOkElapsedMs) < 2000L) {
                return;
            }
            String err = null;
            boolean ok = false;
            IosgramWsProxyLog.beginInitWindow("start mode=" + mode()
                + " frontend=" + (mtFrontend() ? "mtproto" : "socks5")
                + " port=" + port() + " pool=" + poolSize()
                + " worker_transport=" + workerTransport()
                + " cf_no_tls=" + cfNoTls());
            try {
                if (!ensureLoaded()) {
                    err = IosgramConfig.t("Ядро прокси не загрузилось: ", "Proxy core failed to load: ") + loadErrorText();
                    IosgramWsProxyLog.recordError("start.load", err);
                } else {
                    if (running) {
                        try {
                            if (runningMt) {
                                nativeStopMt();
                            } else {
                                nativeStop();
                            }
                        } catch (Throwable ignoreStop) {
                        }
                        running = false;
                    }
                    final int port = port();
                    fixStrayTestBackends(); // #79
                    repairWarpEndpoint(); // #79
                    final String curMode = mode();
                    final boolean warpInChain = hasWarpProfile()
                        && !MODE_DIRECT_ONLY.equals(curMode)
                        && !MODE_CF_ONLY.equals(curMode)
                        && !MODE_WORKER_ONLY.equals(curMode);
                    if (warpInChain) {
                        // Match Regstar2/telegram-wsp prepareAwgRuntime: configure AWG whenever present in the chain.
                        final int preferred = MODE_WARP.equals(curMode) ? 1 : 0;
                        nativeConfigureWarp(warpConfigFile().getAbsolutePath(), 1, preferred, 1);
                    } else {
                        nativeResetWarp();
                    }
                    nativeSetPoolSize(poolSize());
                    final boolean mt = mtFrontend();
                    final String cfg = buildConfig();
                    final int r = mt ? nativeStartMt("127.0.0.1", port, mtSecret(), cfg, 0) : nativeStart("127.0.0.1", port, cfg, 0);
                    if (r == 0) {
                        ok = true;
                        running = true;
                        runningMt = mt;
                        runningPort = port;
                        lastStartOkElapsedMs = android.os.SystemClock.elapsedRealtime();
                        lastStartSignature = sig;
                        IosgramWsProxyLog.recordConnectedOk("listening 127.0.0.1:" + port + " (" + (mt ? "MTProto" : "SOCKS5") + ")");
                    } else if (r == -1) {
                        err = IosgramConfig.t("Прокси уже запущен", "Proxy is already running");
                        IosgramWsProxyLog.recordWarn("ALREADY_RUNNING", err);
                    } else if (r == -2) {
                        err = mt ? IosgramConfig.t("Неверный секрет MTProto", "Invalid MTProto secret")
                            : IosgramConfig.t("Ошибка в настройках (домены, Worker)", "Invalid settings (domains, Worker)");
                        IosgramWsProxyLog.recordError("start.config", "code -2: " + err);
                    } else if (r == -4) {
                        err = IosgramConfig.t("Маршрут не настроен (нет Worker / профиля WARP)", "No usable route (no Worker / WARP profile)");
                        IosgramWsProxyLog.recordError("start.route", "code -4: " + err);
                    } else if (r == -3) {
                        err = IosgramConfig.t("Порт " + port + " занят — выберите другой", "Port " + port + " is busy — choose another one");
                        IosgramWsProxyLog.recordError("start.bind", "code -3: address already in use on port " + port);
                    } else {
                        err = "code " + r;
                        IosgramWsProxyLog.recordError("start.native", "nativeStart returned " + r);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
                err = e.getClass().getSimpleName() + ": " + e.getMessage();
                IosgramWsProxyLog.recordError("start.exception", err);
            }
            if (!ok) {
                IosgramWsProxyLog.captureCoreTailForError();
            }
            final boolean fok = ok;
            final String ferr = err;
            AndroidUtilities.runOnUIThread(() -> {
                if (fok) {
                    prefs().edit().putBoolean("enabled", true).apply();
                    useAsTelegramProxy(runningPort, true);
                    IosgramWsProxyWatchdog.start(); // #87
                }
                if (cb != null) cb.run(fok, ferr);
            });
        });
    }



    public static boolean turnedOffInTelegram() {
        try {
            SharedPreferences globalMainSettings = MessagesController.getGlobalMainSettings();
            if (globalMainSettings.getBoolean("proxy_enabled", false)) {
                return !"127.0.0.1".equals(globalMainSettings.getString("proxy_ip", ""));
            }
            return true;
        } catch (Throwable unused) {
            return false;
        }
    }

    public static void stop(final Callback callback) {
        prefs().edit().putBoolean("enabled", false).apply();
        IosgramWsProxyWatchdog.stop();
        useAsTelegramProxy(runningPort != 0 ? runningPort : port(), false);
        Utilities.globalQueue.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda5
            @Override // java.lang.Runnable
            public final void run() {
                IosgramWsProxy.lambda_stop_8(callback);
            }
        });
    }

    static void lambda_stop_8(final Callback callback) {
        try {
            if (loaded && running) {
                if (runningMt) {
                    nativeStopMt();
                } else {
                    nativeStop();
                }
                nativeResetWarp();
            }
        } catch (Throwable th) {
            FileLog.e(th);
        }
        running = false;
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                IosgramWsProxy.lambda_stop_7(callback);
            }
        });
    }

    static void lambda_stop_7(Callback callback) {
        if (callback != null) {
            callback.run(true, null);
        }
    }

    private static void useAsTelegramProxy(int i, boolean z) {
        try {
            boolean zMtFrontend = z ? mtFrontend() : runningMt;
            ProxySettings proxySettingsBuild = ProxySettings.builder().setType(zMtFrontend ? ProxySettings.Type.MTPROTO : ProxySettings.Type.SOCKS5).setAddress("127.0.0.1").setPort(i).setUser("").setPassword("").setSecret(zMtFrontend ? "dd" + mtSecret() : "").build();
            if (z) {
                for (int size = SharedConfig.proxyList.size() - 1; size >= 0; size--) {
                    SharedConfig.ProxyInfo proxyInfo = (SharedConfig.ProxyInfo) SharedConfig.proxyList.get(size);
                    if (proxyInfo != null && proxyInfo.settings != null && "127.0.0.1".equals(proxyInfo.settings.getAddress()) && ((proxyInfo.settings.getPort() == i && proxyInfo.settings.getType() != proxySettingsBuild.getType()) || (proxyInfo.settings.getPort() == i && zMtFrontend && !proxySettingsBuild.getSecret().equals(proxyInfo.settings.getSecret())))) {
                        SharedConfig.deleteProxy(proxyInfo);
                    }
                }
            }
            SharedPreferences globalMainSettings = MessagesController.getGlobalMainSettings();
            if (z) {
                SharedConfig.ProxyInfo proxyInfoAddProxy = SharedConfig.addProxy(new SharedConfig.ProxyInfo(proxySettingsBuild));
                SharedPreferences.Editor editorEdit = globalMainSettings.edit();
                proxyInfoAddProxy.settings.toSharedPreferences(editorEdit);
                editorEdit.putBoolean("proxy_enabled", true);
                editorEdit.commit();
                SharedConfig.currentProxy = proxyInfoAddProxy;
                ConnectionsManager.setProxySettings(true, proxyInfoAddProxy.settings);
            } else if (SharedConfig.currentProxy != null && SharedConfig.currentProxy.settings != null && "127.0.0.1".equals(SharedConfig.currentProxy.settings.getAddress()) && SharedConfig.currentProxy.settings.getPort() == i) {
                globalMainSettings.edit().putBoolean("proxy_enabled", false).commit();
                ConnectionsManager.setProxySettings(false, SharedConfig.currentProxy.settings);
            }
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged, new Object[0]);
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    private static String probeDc(int port, String secretHex, int dc) {
        final long t0 = System.currentTimeMillis();
        java.net.Socket socket = null;
        try {
            final byte[] secret = new byte[16];
            for (int i = 0; i < 16; i++) secret[i] = (byte) Integer.parseInt(secretHex.substring(i * 2, i * 2 + 2), 16);
            final java.security.SecureRandom rnd = new java.security.SecureRandom();
            final byte[] init = new byte[64];
            while (true) {
                rnd.nextBytes(init);
                final int v0 = (init[0] & 0xff) | (init[1] & 0xff) << 8 | (init[2] & 0xff) << 16 | (init[3] & 0xff) << 24;
                final boolean zero4 = init[4] == 0 && init[5] == 0 && init[6] == 0 && init[7] == 0;
                if ((init[0] & 0xff) != 0xef && !zero4 && v0 != 0x44414548 && v0 != 0x54534f50 && v0 != 0x20544547 && v0 != 0x4954504f && v0 != 0xeeeeeeee && v0 != 0xdddddddd && v0 != 0x02010316) break;
            }
            init[56] = init[57] = init[58] = init[59] = (byte) 0xdd;
            init[60] = (byte) (dc & 0xff);
            init[61] = (byte) ((dc >> 8) & 0xff);
            final byte[] rev = new byte[48];
            for (int i = 0; i < 48; i++) rev[i] = init[55 - i];
            final javax.crypto.Cipher enc = ctr(java.util.Arrays.copyOfRange(init, 8, 40), java.util.Arrays.copyOfRange(init, 40, 56), secret);
            final javax.crypto.Cipher dec = ctr(java.util.Arrays.copyOfRange(rev, 0, 32), java.util.Arrays.copyOfRange(rev, 32, 48), secret);
            final byte[] encInit = enc.update(init);
            System.arraycopy(encInit, 56, init, 56, 8);

            final java.nio.ByteBuffer body = java.nio.ByteBuffer.allocate(4 + 40).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            body.putInt(40);
            body.putLong(0);
            body.putLong((System.currentTimeMillis() / 1000L) << 32);
            body.putInt(20);
            body.putInt(0xbe7e8ef1);
            final byte[] nonce = new byte[16];
            rnd.nextBytes(nonce);
            body.put(nonce);
            final byte[] pkt = enc.update(body.array());

            socket = new java.net.Socket();
            socket.connect(new java.net.InetSocketAddress("127.0.0.1", port), 3000);
            socket.setSoTimeout(15000);
            final OutputStream out = socket.getOutputStream();
            final byte[] all = new byte[64 + pkt.length];
            System.arraycopy(init, 0, all, 0, 64);
            System.arraycopy(pkt, 0, all, 64, pkt.length);
            out.write(all);
            out.flush();
            final InputStream in = socket.getInputStream();
            final byte[] hdr = dec.update(readFully(in, 4));
            final int len = ((hdr[0] & 0xff) | (hdr[1] & 0xff) << 8 | (hdr[2] & 0xff) << 16 | (hdr[3] & 0x7f) << 24);
            if (len <= 0 || len > 8192) return "✗ " + IosgramConfig.t("ответ не MTProto (длина ", "not an MTProto reply (length ") + len + ")";
            final byte[] resp = dec.update(readFully(in, len));
            final long ms = System.currentTimeMillis() - t0;
            if (resp.length >= 24) {
                final int ctor = (resp[20] & 0xff) | (resp[21] & 0xff) << 8 | (resp[22] & 0xff) << 16 | (resp[23] & 0xff) << 24;
                if (ctor == 0x05162463) return "✓ " + ms + IosgramConfig.t(" мс", " ms");
                return "✗ " + IosgramConfig.t("неожиданный ответ ", "unexpected reply ") + Integer.toHexString(ctor);
            }
            if (resp.length == 4) {
                final int code = (resp[0] & 0xff) | (resp[1] & 0xff) << 8 | (resp[2] & 0xff) << 16 | (resp[3] & 0xff) << 24;
                return "✗ " + IosgramConfig.t("ошибка сервера ", "server error ") + code;
            }
            return "✗ " + IosgramConfig.t("короткий ответ", "short reply");
        } catch (java.net.SocketTimeoutException e) {
            return "✗ " + IosgramConfig.t("нет ответа за ", "no reply in ") + (System.currentTimeMillis() - t0) / 1000 + IosgramConfig.t(" с", " s");
        } catch (java.io.EOFException e) {
            return "✗ " + IosgramConfig.t("прокси закрыл соединение через ", "proxy closed the connection after ") + (System.currentTimeMillis() - t0) + IosgramConfig.t(" мс", " ms");
        } catch (Throwable e) {
            return "✗ " + e.getClass().getSimpleName() + ": " + e.getMessage();
        } finally {
            if (socket != null) try { socket.close(); } catch (Throwable ignore) { }
        }
    }

    private static Cipher ctr(byte[] bArr, byte[] bArr2, byte[] bArr3) throws Exception {
        MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
        messageDigest.update(bArr);
        messageDigest.update(bArr3);
        Cipher cipher = Cipher.getInstance("AES/CTR/NoPadding");
        cipher.init(1, new SecretKeySpec(messageDigest.digest(), "AES"), new IvParameterSpec(bArr2));
        return cipher;
    }

    private static byte[] readFully(InputStream inputStream, int i) throws Exception {
        byte[] bArr = new byte[i];
        int i2 = 0;
        while (i2 < i) {
            int i3 = inputStream.read(bArr, i2, i - i2);
            if (i3 < 0) {
                throw new EOFException();
            }
            i2 += i3;
        }
        return bArr;
    }

    public static Diagnostics diagnose() {
        sProbing = true;
        try {
            return diagnoseLocked();
        } finally {
            sProbing = false;
        }
    }

    private static Diagnostics diagnoseLocked() {
        final Diagnostics d = new Diagnostics();
        final StringBuilder sum = new StringBuilder();
        final StringBuilder rep = new StringBuilder();
        rep.append("iOSgram WS-proxy report ").append(new java.util.Date()).append('\n');
        rep.append("mode=").append(mode()).append(" frontend=").append(mtFrontend() ? "mtproto" : "socks5")
            .append(" port=").append(port()).append(" pool=").append(poolSize()).append(" running=").append(running)
            .append(" runningMt=").append(runningMt).append(" warpProfile=").append(hasWarpProfile())
            .append(" warpImported=").append(prefs().getBoolean("warp_imported", false))
            .append(" warpEndpoint=").append(prefs().getString("warp_endpoint", "-"))
            .append(" worker=").append(!TextUtils.isEmpty(workerDomain().trim())).append(" cfNoTls=").append(cfNoTls()).append('\n');
        rep.append("cfg=").append(buildConfig().replaceAll("@worker_domain=[^,]*", "@worker_domain=<set>")).append('\n');

        // what Telegram itself is told to use
        String clientLine;
        boolean secretOk = true;
        try {
            final SharedConfig.ProxyInfo cur = SharedConfig.currentProxy;
            final boolean enabledPref = MessagesController.getGlobalMainSettings().getBoolean("proxy_enabled", false);
            if (cur == null || cur.settings == null) {
                clientLine = IosgramConfig.t("Telegram: прокси не выбран", "Telegram: no proxy selected");
                secretOk = false;
            } else {
                final ProxySettings ps = cur.settings;
                final boolean ours = "127.0.0.1".equals(ps.getAddress()) && ps.getPort() == port();
                secretOk = ours && (!mtFrontend() || ("dd" + mtSecret()).equalsIgnoreCase(ps.getSecret()));
                clientLine = "Telegram: " + ps.getType() + " " + ps.getAddress() + ":" + ps.getPort()
                    + (enabledPref ? "" : IosgramConfig.t(" (выключен!)", " (disabled!)"))
                    + (!ours ? IosgramConfig.t(" — НЕ наш прокси", " — NOT our proxy")
                        : !secretOk ? IosgramConfig.t(" — секрет не совпадает", " — secret mismatch") : " ✓");
            }
        } catch (Throwable e) {
            clientLine = "Telegram: " + e;
        }
        sum.append(clientLine).append('\n');
        rep.append(clientLine).append('\n');

        // accounts: the test backend makes Telegram ask for DC 10001+ (seen as «test DC» in the core)
        final StringBuilder acc = new StringBuilder();
        final int fixed = fixStrayTestBackends();
        if (fixed > 0) {
            acc.append(IosgramConfig.t("Найдено и выключено пустых слотов на тестовом сервере: ", "Stray test-server slots switched off: ")).append(fixed).append('\n');
        }
        // 33g: «у меня всего 2 аккаунта, а пишет аккаунт 4» — the slot index (a free slot in between after a logout)
        // was printed; number the signed-in accounts 1…N and name them
        int accountNumber = 0;
        for (int a = 0; a < org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT; a++) {
            try {
                if (!org.telegram.messenger.UserConfig.getInstance(a).isClientActivated()) continue;
                accountNumber++;
                final boolean test = ConnectionsManager.native_isTestBackend(a) != 0;
                final int state = ConnectionsManager.getInstance(a).getConnectionState();
                final org.telegram.tgnet.TLRPC.User self = org.telegram.messenger.UserConfig.getInstance(a).getCurrentUser();
                final String selfName = self != null ? org.telegram.messenger.UserObject.getFirstName(self) : null;
                acc.append(IosgramConfig.t("аккаунт ", "account ")).append(accountNumber);
                if (selfName != null && selfName.length() > 0) acc.append(" (").append(selfName).append(')');
                acc.append(": ")
                    .append(test ? IosgramConfig.t("ТЕСТОВЫЙ сервер", "TEST server") : IosgramConfig.t("обычный", "production"))
                    .append(", ").append(connectionStateName(state)).append('\n');
            } catch (Throwable e) {
                acc.append(IosgramConfig.t("аккаунт ", "account ")).append(Math.max(1, accountNumber)).append(": ").append(e).append('\n');
            }
        }
        sum.append(acc);
        rep.append(acc);

        if (!running || !runningMt) {
            // Also probe external SOCKS5 / MTProto proxy TCP latency if one is configured!
            try {
                final SharedPreferences gp = MessagesController.getGlobalMainSettings();
                final String pAddr = gp != null && gp.getBoolean("proxy_enabled", false) ? gp.getString("proxy_ip", "") : "";
                final int pPort = gp != null ? gp.getInt("proxy_port", 0) : 0;
                if (!TextUtils.isEmpty(pAddr) && pPort > 0) {
                    final long t0 = System.currentTimeMillis();
                    try (java.net.Socket s = new java.net.Socket()) {
                        s.connect(new java.net.InetSocketAddress(pAddr, pPort), 6000);
                        final long ms = System.currentTimeMillis() - t0;
                        final String ext = IosgramConfig.t("Внешний прокси TCP (", "External proxy TCP (")
                                + pAddr + ":" + pPort + "): ✓ " + ms + IosgramConfig.t(" мс", " ms");
                        sum.append(ext).append('\n');
                        rep.append(ext).append('\n');
                    } catch (Throwable pe) {
                        final String ext = IosgramConfig.t("Внешний прокси TCP (", "External proxy TCP (")
                                + pAddr + ":" + pPort + "): ✗ " + pe.getClass().getSimpleName() + ": " + pe.getMessage();
                        sum.append(ext).append('\n');
                        rep.append(ext).append('\n');
                    }
                }
            } catch (Throwable ignore) {}
            final String s = IosgramConfig.t("Проверка DC через WS-прокси требует включённого WS-прокси типа MTProto.", "Full DC handshake check requires WS-Proxy running in MTProto mode.");
            sum.append(s);
            rep.append(s).append('\n');
        } else {
            final int[] dcs = {2, 4, 1, 3, 5, -2, -4};
            final String[] res = new String[dcs.length];
            final Thread[] th = new Thread[dcs.length];
            final int port = runningPort;
            final String secret = mtSecret();
            for (int i = 0; i < dcs.length; i++) {
                final int k = i;
                th[i] = new Thread(() -> res[k] = probeDc(port, secret, dcs[k]), "iosgram-ws-probe");
                th[i].start();
            }
            for (Thread t : th) {
                try { t.join(20000); } catch (InterruptedException ignore) { }
            }
            int okCount = 0;
            for (int i = 0; i < dcs.length; i++) {
                final String r = res[i] == null ? "✗ timeout" : res[i];
                if (r.startsWith("✓")) {
                    okCount++;
                    IosgramWsProxyLog.noteIfRecording("PROBE_OK", "DC" + dcs[i] + ": " + r);
                } else {
                    IosgramWsProxyLog.recordError("probe.DC" + dcs[i], r);
                }
                final String line = "DC" + Math.abs(dcs[i]) + (dcs[i] < 0 ? IosgramConfig.t(" медиа", " media") : "") + ": " + r;
                sum.append(line).append('\n');
                rep.append(line).append('\n');
            }
            final String verdict;
            if (okCount == dcs.length) {
                IosgramWsProxyLog.recordConnectedOk("all " + okCount + " DCs reachable");
                verdict = secretOk ? IosgramConfig.t("Маршрут работает. Если Telegram всё равно «соединяется» — пришлите отчёт.", "The route works. If Telegram still says «connecting», send the report.")
                    : IosgramConfig.t("Маршрут работает, но Telegram настроен не на этот прокси — включите прокси заново.", "The route works but Telegram is not set to this proxy — turn the proxy off and on.");
            } else if (okCount == 0) {
                IosgramWsProxyLog.captureCoreTailForError();
                final String causeLine = IosgramWsProxyLog.lastFailureBanner();
                verdict = IosgramConfig.t("Маршрут не работает в этой сети — попробуйте другой маршрут.", "The route does not work on this network — try another route.")
                    + (TextUtils.isEmpty(causeLine) ? "" : "\n\n" + IosgramConfig.t("Вероятная причина: ", "Likely cause: ") + causeLine);
            } else {
                IosgramWsProxyLog.captureCoreTailForError();
                verdict = IosgramConfig.t("Маршрут работает частично.", "The route works partially.");
            }
            sum.append(verdict);
            rep.append(verdict).append('\n');
        }
        final String st = stats();
        rep.append("status=").append(st == null ? "null" : st).append('\n');

        // the core log (Go → logcat «TgWsProxy», our own process)
        rep.append("\n--- core log ---\n");
        try {
            final Process p = Runtime.getRuntime().exec(new String[]{"logcat", "-d", "-v", "time", "-t", "700", "-s", "TgWsProxy:V"});
            final ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try (InputStream in = p.getInputStream()) {
                final byte[] b = new byte[8192];
                int r;
                while ((r = in.read(b)) > 0 && bo.size() < 400_000) bo.write(b, 0, r);
            }
            String log = bo.toString("UTF-8");
            rep.append(log);
        } catch (Throwable e) {
            rep.append("logcat: ").append(e).append('\n');
        }
        d.summary = maskSensitiveReport(sum.toString().trim());
        d.report = maskSensitiveReport(rep.toString());
        return d;
    }


    public static String maskSensitiveReport(String str) {
        if (TextUtils.isEmpty(str)) {
            return str;
        }
        try {
            String string = prefs().getString("mt_secret", null);
            if (!TextUtils.isEmpty(string)) {
                str = str.replace(string, "<mt_secret>").replace("dd" + string, "<mt_secret>");
            }
            String strTrim = workerDomain().trim();
            if (!strTrim.isEmpty()) {
                str = str.replace(strTrim, "<worker>");
            }
            for (String str2 : cfDomains().split("[\\s,;|]+")) {
                String strTrim2 = str2.trim();
                if (strTrim2.length() > 3) {
                    str = str.replace(strTrim2, "<cf_domain>");
                }
            }
            return str.replaceAll("(?i)(PrivateKey\\s*=\\s*)\\S+", "$1<redacted>").replaceAll("(?i)(secret\\s*[=:]\\s*)[0-9a-fA-F]{16,}", "$1<redacted>");
        } catch (Throwable unused) {
            return str;
        }
    }

    public static void ensureAliveIfEnabled() {
        if (!enabled() || turnedOffInTelegram()) {
            return;
        }
        Utilities.globalQueue.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda6
            @Override // java.lang.Runnable
            public final void run() {
                IosgramWsProxy.lambda_ensureAliveIfEnabled_10();
            }
        });
    }

    static void lambda_ensureAliveIfEnabled_10() {
        if (!enabled() || turnedOffInTelegram()) {
            return;
        }
        if (!running) {
            start(null);
            return;
        }
        try {
            Socket socket = new Socket();
            try {
                socket.connect(new InetSocketAddress("127.0.0.1", runningPort > 0 ? runningPort : port()), 1200);
                socket.close();
            } catch (Throwable th) {
                try {
                    socket.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (Throwable unused) {
            FileLog.d("iosgram ws: local port unresponsive, restarting");
            start(null);
        }
    }

    public static int fixStrayTestBackends() {
        int i = 0;
        for (int i2 = 0; i2 < 5; i2++) {
            try {
                if (!UserConfig.getInstance(i2).isClientActivated() && ConnectionsManager.native_isTestBackend(i2) != 0) {
                    ConnectionsManager.native_switchBackend(i2, false);
                    FileLog.d("iosgram ws: slot " + i2 + " was on the test backend without an account — switched back");
                    i++;
                }
            } catch (Throwable th) {
                FileLog.e(th);
            }
        }
        return i;
    }

    private static String connectionStateName(int i) {
        if (i == 1) {
            return IosgramConfig.t("соединение…", "connecting…");
        }
        if (i == 2) {
            return IosgramConfig.t("ожидание сети", "waiting for network");
        }
        if (i == 3) {
            return IosgramConfig.t("подключён", "connected");
        }
        if (i == 4) {
            return IosgramConfig.t("подключение к прокси…", "connecting to proxy…");
        }
        if (i == 5) {
            return IosgramConfig.t("обновление", "updating");
        }
        return String.valueOf(i);
    }

    public static String stats() {
        if (loaded && running) {
            try {
                if (runningMt) {
                    return "mt;" + nativeMtStatus();
                }
                return nativeStats();
            } catch (Throwable unused) {
            }
        }
        return null;
    }

    public static String statusJson() {
        if (!loaded) {
            return null;
        }
        try {
            return nativeStatus();
        } catch (Throwable unused) {
            return null;
        }
    }

    public static void createWarpProfile(Progress progress, Callback cb) {
        Utilities.globalQueue.postRunnable(() -> {
            String err = null;
            boolean ok = false;
            try {
                if (!ensureLoaded()) {
                    throw new Exception(IosgramConfig.t("ядро прокси не загрузилось", "proxy core failed to load"));
                }
                stage(progress, IosgramConfig.t("Создание ключей…", "Generating keys…"));
                final JSONObject keys = new JSONObject(nativeKeyPair());
                if (!keys.optBoolean("ok")) throw new Exception(keys.optString("code"));
                final String priv = keys.getString("private_key");
                final String pub = keys.getString("public_key");

                stage(progress, IosgramConfig.t("Регистрация в Cloudflare WARP…", "Registering with Cloudflare WARP…"));
                final JSONObject reg = new JSONObject(https("POST", WARP_REG, new JSONObject().put("key", pub).toString(), null));
                final String id = reg.optString("id");
                final String token = reg.optString("token");
                if (!TextUtils.isEmpty(id) && !TextUtils.isEmpty(token)) {
                    try {
                        https("PATCH", WARP_REG + "/" + id, new JSONObject().put("warp_enabled", true).toString(), token);
                    } catch (Throwable e) {
                        FileLog.e(e); // registration already gives a working consumer profile on most accounts
                    }
                }
                final JSONObject config = reg.getJSONObject("config");
                final JSONObject addresses = config.getJSONObject("interface").getJSONObject("addresses");
                final JSONObject peer = config.getJSONArray("peers").getJSONObject(0);
                final String v4 = addresses.optString("v4");
                final String v6 = addresses.optString("v6");
                final String peerKey = peer.getString("public_key");
                final JSONObject ep = peer.getJSONObject("endpoint");
                String endpoint = ep.optString("host");
                if (TextUtils.isEmpty(endpoint)) endpoint = ep.optString("v4");

                stage(progress, IosgramConfig.t("Подбор параметров…", "Tuning…"));
                final ArrayList<String> endpoints = new ArrayList<>();
                final String regV4 = ep.optString("v4"); // e.g. "162.159.192.5:0" — the IP of the host, port unusable
                for (String e : WARP_FALLBACK_ENDPOINTS) endpoints.add(e);
                if (!TextUtils.isEmpty(regV4)) {
                    final int c = regV4.lastIndexOf(':');
                    final String ip = c > 0 ? regV4.substring(0, c) : regV4;
                    if (ip.matches("\\d+\\.\\d+\\.\\d+\\.\\d+") && !endpoints.contains(ip + ":2408")) endpoints.add(1, ip + ":2408");
                }
                if (!TextUtils.isEmpty(endpoint) && isIpEndpoint(endpoint) && !endpoints.contains(endpoint)) endpoints.add(endpoint);
                final int[][] junk = {{6, 10, 50, 1}, {6, 10, 50, 0}, {4, 10, 40, 1}, {5, 20, 70, 1}, {6, 30, 110, 1}, {4, 40, 70, 0}};
                final File target = warpConfigFile();
                final File staging = new File(target.getParentFile(), "iosgram_warp.staging.conf");
                String lastCode = "autotune_candidates_exhausted";
                int attempt = 0;
                outer:
                for (int j = 0; j < junk.length; j++) {
                    for (int e = 0; e < endpoints.size(); e++) {
                        if (j > 0 && e > 0 && attempt >= 12) break outer;
                        attempt++;
                        stage(progress, IosgramConfig.t("Проверка " + attempt + "…", "Checking " + attempt + "…"));
                        final String text = serialize(priv, v4, v6, peerKey, endpoints.get(e), junk[j]);
                        write(staging, text);
                        final JSONObject probe = new JSONObject(nativeProbeWarp(staging.getAbsolutePath(), WARP_PROBE_TARGET, 15000));
                        if (probe.optBoolean("ok")) {
                            write(target, text);
                            staging.delete();
                            prefs().edit().putString("warp_endpoint", endpoints.get(e)).putLong("warp_created", System.currentTimeMillis()).apply();
                            ok = true;
                            break outer;
                        }
                        lastCode = probe.optString("code", lastCode);
                        if (j == 0) continue; // first wave: all endpoints with the baseline
                        break; // later waves: the primary endpoint only
                    }
                }
                staging.delete();
                if (!ok) {
                    // keep the registered profile anyway — the network may simply block the probe right now
                    write(target, serialize(priv, v4, v6, peerKey, endpoints.get(0), junk[0]));
                    err = IosgramConfig.t("Профиль создан, но проверка соединения не прошла (" + lastCode + "). Он сохранён — попробуйте позже.",
                        "Profile created but the connection check failed (" + lastCode + "). It is saved — try again later.");
                }
            } catch (Throwable e) {
                FileLog.e(e);
                err = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            final boolean fok = ok;
            final String ferr = err;
            AndroidUtilities.runOnUIThread(() -> cb.run(fok, ferr));
        });
    }



    public static String importWarpProfile(String str) {
        int iIndexOf;
        if (str != null) {
            try {
                if (str.contains("[Interface]") && str.contains("PrivateKey") && str.contains("[Peer]")) {
                    if (!ensureLoaded()) {
                        return IosgramConfig.t("Ядро прокси не загрузилось", "Proxy core failed to load");
                    }
                    File fileWarpConfigFile = warpConfigFile();
                    File file = new File(fileWarpConfigFile.getParentFile(), "iosgram_warp.import.conf");
                    write(file, str.trim() + "\n");
                    if (nativeValidateWarp(file.getAbsolutePath()) != 0) {
                        file.delete();
                        return IosgramConfig.t("Профиль не прошёл проверку", "The profile failed validation");
                    }
                    write(fileWarpConfigFile, str.trim() + "\n");
                    file.delete();
                    String strTrim = "";
                    for (String str2 : str.split("\n")) {
                        String strTrim2 = str2.trim();
                        if (strTrim2.toLowerCase().startsWith("endpoint") && (iIndexOf = strTrim2.indexOf(61)) > 0) {
                            strTrim = strTrim2.substring(iIndexOf + 1).trim();
                        }
                    }
                    prefs().edit().putString("warp_endpoint", strTrim).putLong("warp_created", System.currentTimeMillis()).putBoolean("warp_imported", true).apply();
                    return null;
                }
            } catch (Throwable th) {
                FileLog.e(th);
                return th.getMessage() == null ? th.getClass().getSimpleName() : th.getMessage();
            }
        }
        return IosgramConfig.t("В буфере нет профиля WireGuard/AmneziaWG (.conf)", "The clipboard has no WireGuard/AmneziaWG profile (.conf)");
    }

    public static void deleteWarpProfile() {
        warpConfigFile().delete();
        prefs().edit().remove("warp_endpoint").remove("warp_created").remove("warp_imported").apply();
        if (loaded) {
            try {
                nativeResetWarp();
            } catch (Throwable unused) {
            }
        }
    }

    private static void stage(final Progress progress, final String str) {
        if (progress != null) {
            AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda11
                @Override // java.lang.Runnable
                public final void run() {
                    progress.onStage(str);
                }
            });
        }
    }

    static boolean isIpEndpoint(String str) {
        if (str != null) {
            return str.matches("\\d+\\.\\d+\\.\\d+\\.\\d+:\\d+") || str.startsWith("[");
        }
        return false;
    }

    static void repairWarpEndpoint() {
        try {
            File fileWarpConfigFile = warpConfigFile();
            if (fileWarpConfigFile.exists()) {
                String str = new String(readAll(fileWarpConfigFile), StandardCharsets.UTF_8);
                Matcher matcher = Pattern.compile("(?m)^\\s*Endpoint\\s*=\\s*(\\S+)\\s*$").matcher(str);
                if (matcher.find() && !isIpEndpoint(matcher.group(1)) && matcher.group(1).contains("cloudflareclient.com")) {
                    StringBuilder sb = new StringBuilder();
                    sb.append(str.substring(0, matcher.start(1)));
                    String[] strArr = WARP_FALLBACK_ENDPOINTS;
                    sb.append(strArr[0]);
                    sb.append(str.substring(matcher.end(1)));
                    write(fileWarpConfigFile, sb.toString());
                    prefs().edit().putString("warp_endpoint", strArr[0]).apply();
                    FileLog.d("iosgram ws: WARP endpoint " + matcher.group(1) + " -> " + strArr[0]);
                }
            }
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    private static byte[] readAll(File file) throws IOException {
        FileInputStream fileInputStream = new FileInputStream(file);
        try {
            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            byte[] bArr = new byte[4096];
            while (true) {
                int i = fileInputStream.read(bArr);
                if (i <= 0) {
                    byte[] byteArray = byteArrayOutputStream.toByteArray();
                    fileInputStream.close();
                    return byteArray;
                }
                byteArrayOutputStream.write(bArr, 0, i);
            }
        } catch (Throwable th) {
            try {
                fileInputStream.close();
            } catch (Throwable th2) {
                th.addSuppressed(th2);
            }
            throw th;
        }
    }

    private static String serialize(String str, String str2, String str3, String str4, String str5, int[] iArr) {
        StringBuilder sb = new StringBuilder("[Interface]\nPrivateKey = ");
        sb.append(str);
        sb.append('\n');
        ArrayList arrayList = new ArrayList();
        if (!TextUtils.isEmpty(str2)) {
            if (!str2.contains("/")) {
                str2 = str2 + "/32";
            }
            arrayList.add(str2);
        }
        if (!TextUtils.isEmpty(str3)) {
            if (!str3.contains("/")) {
                str3 = str3 + "/128";
            }
            arrayList.add(str3);
        }
        sb.append("Address = ");
        sb.append(TextUtils.join(", ", arrayList));
        sb.append("\nMTU = 1280\nJc = ");
        sb.append(iArr[0]);
        sb.append("\nJmin = ");
        sb.append(iArr[1]);
        sb.append("\nJmax = ");
        sb.append(iArr[2]);
        sb.append('\n');
        if (iArr[3] == 1) {
            sb.append("I1 = <r 2><b 0x858000010001000000000669636c6f756403636f6d0000010001c00c000100010000105a00044d583737>\n");
        }
        sb.append("\n[Peer]\nPublicKey = ");
        sb.append(str4);
        sb.append("\nEndpoint = ");
        sb.append(str5);
        sb.append("\nAllowedIPs = 0.0.0.0/0, ::/0\nPersistentKeepalive = 25\n");
        return sb.toString();
    }

    private static void write(File file, String str) throws Exception {
        FileOutputStream fileOutputStream = new FileOutputStream(file);
        try {
            fileOutputStream.write(str.getBytes(StandardCharsets.UTF_8));
            fileOutputStream.close();
        } catch (Throwable th) {
            try {
                fileOutputStream.close();
            } catch (Throwable th2) {
                th.addSuppressed(th2);
            }
            throw th;
        }
    }

    private static SSLSocket openWarpApiSocket() throws Exception {
        Socket socket;
        String[] strArr = {WARP_API, "104.16.123.96", "104.16.124.96", "162.159.192.1"};
        SSLSocketFactory sSLSocketFactory = (SSLSocketFactory) SSLSocketFactory.getDefault();
        Exception e = null;
        for (int i = 0; i < 4; i++) {
            String str = strArr[i];
            try {
                socket = new Socket();
                try {
                    socket.connect(new InetSocketAddress(str, 443), 8000);
                    SSLSocket sSLSocket = (SSLSocket) sSLSocketFactory.createSocket(socket, WARP_API, 443, true);
                    sSLSocket.setSoTimeout(15000);
                    SSLParameters sSLParameters = sSLSocket.getSSLParameters();
                    if (Build.VERSION.SDK_INT >= 24) {
                        sSLParameters.setServerNames(Collections.singletonList(new SNIHostName(WARP_API)));
                    }
                    sSLParameters.setEndpointIdentificationAlgorithm("HTTPS");
                    sSLSocket.setSSLParameters(sSLParameters);
                    sSLSocket.startHandshake();
                    return sSLSocket;
                } catch (Exception e2) {
                    e = e2;
                    if (socket != null) {
                        try {
                            socket.close();
                        } catch (Throwable unused) {
                        }
                    }
                }
            } catch (Exception e3) {
                e = e3;
                socket = null;
            }
        }
        if (e == null) {
            throw new Exception("WARP API unreachable");
        }
        throw e;
    }

    private static String https(String str, String str2, String str3, String str4) throws Exception {
        byte[] bArrCopyOfRange;
        SSLSocket sSLSocketOpenWarpApiSocket = openWarpApiSocket();
        try {
            sSLSocketOpenWarpApiSocket.setSoTimeout(15000);
            byte[] bytes = str3.getBytes(StandardCharsets.UTF_8);
            StringBuilder sb = new StringBuilder();
            sb.append(str);
            sb.append(' ');
            sb.append(str2);
            sb.append(" HTTP/1.1\r\nHost: api.cloudflareclient.com\r\nUser-Agent: okhttp/3.12.1\r\nCF-Client-Version: a-6.11-2223\r\nAccept: application/json\r\nContent-Type: application/json; charset=UTF-8\r\n");
            if (str4 != null) {
                sb.append("Authorization: Bearer ");
                sb.append(str4);
                sb.append("\r\n");
            }
            sb.append("Content-Length: ");
            sb.append(bytes.length);
            sb.append("\r\nConnection: close\r\n\r\n");
            OutputStream outputStream = sSLSocketOpenWarpApiSocket.getOutputStream();
            outputStream.write(sb.toString().getBytes(StandardCharsets.US_ASCII));
            outputStream.write(bytes);
            outputStream.flush();
            InputStream inputStream = sSLSocketOpenWarpApiSocket.getInputStream();
            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            byte[] bArr = new byte[8192];
            do {
                int i = inputStream.read(bArr);
                if (i <= 0) {
                    break;
                }
                byteArrayOutputStream.write(bArr, 0, i);
            } while (byteArrayOutputStream.size() <= 524288);
            byte[] byteArray = byteArrayOutputStream.toByteArray();
            int i2 = 0;
            while (true) {
                if (i2 > byteArray.length - 4) {
                    i2 = -1;
                    break;
                }
                if (byteArray[i2] == 13 && byteArray[i2 + 1] == 10 && byteArray[i2 + 2] == 13 && byteArray[i2 + 3] == 10) {
                    break;
                }
                i2++;
            }
            if (i2 < 0) {
                throw new Exception("bad response");
            }
            String str5 = new String(byteArray, 0, i2, StandardCharsets.ISO_8859_1);
            int i3 = i2 + 4;
            if (str5.toLowerCase(Locale.ROOT).contains("transfer-encoding: chunked")) {
                bArrCopyOfRange = dechunkBytes(byteArray, i3);
            } else {
                bArrCopyOfRange = Arrays.copyOfRange(byteArray, i3, byteArray.length);
            }
            String str6 = new String(bArrCopyOfRange, StandardCharsets.UTF_8);
            String[] strArrSplit = str5.split("\r\n")[0].split(" ");
            int iIntValue = strArrSplit.length > 1 ? Utilities.parseInt(strArrSplit[1]).intValue() : 0;
            if (iIntValue < 200 || iIntValue >= 300) {
                throw new Exception("WARP API " + iIntValue);
            }
            try {
                sSLSocketOpenWarpApiSocket.close();
            } catch (Throwable unused) {
            }
            return str6;
        } catch (Throwable th) {
            try {
                sSLSocketOpenWarpApiSocket.close();
            } catch (Throwable unused2) {
            }
            throw th;
        }
    }

    private static byte[] dechunkBytes(byte[] bArr, int i) {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        while (i < bArr.length) {
            int i2 = i;
            while (true) {
                if (i2 > bArr.length - 2) {
                    i2 = -1;
                    break;
                }
                if (bArr[i2] == 13 && bArr[i2 + 1] == 10) {
                    break;
                }
                i2++;
            }
            if (i2 >= 0) {
                String strTrim = new String(bArr, i, i2 - i, StandardCharsets.US_ASCII).trim();
                int iIndexOf = strTrim.indexOf(59);
                if (iIndexOf >= 0) {
                    try {
                        strTrim = strTrim.substring(0, iIndexOf);
                    } catch (NumberFormatException unused) {
                    }
                }
                int i3 = Integer.parseInt(strTrim, 16);
                if (i3 <= 0) {
                    break;
                }
                int i4 = i2 + 2;
                int iMin = Math.min(i3, Math.max(0, bArr.length - i4));
                byteArrayOutputStream.write(bArr, i4, iMin);
                i = i4 + iMin + 2;
            } else {
                break;
            }
        }
        return byteArrayOutputStream.toByteArray();
    }
}
