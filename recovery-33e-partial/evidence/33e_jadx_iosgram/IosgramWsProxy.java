package org.telegram.ui.iosgram;

import android.app.Application;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.os.Build;
import android.os.SystemClock;
import android.text.TextUtils;
import androidx.media3.session.MediaSession$Api31$;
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
import org.telegram.ui.ios.IosFonts$$ExternalSyntheticApiModelOutline1;
import org.telegram.utils.proxy.ProxySettings;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramWsProxy {
    private static final String DEFAULT_I1 = "<r 2><b 0x858000010001000000000669636c6f756403636f6d0000010001c00c000100010000105a00044d583737>";
    public static final String[] MODES = null;
    public static final String MODE_AUTO = "auto";
    public static final String MODE_CF_FIRST = "cf_first";
    public static final String MODE_CF_ONLY = "cf_only";
    public static final String MODE_DIRECT = "direct_with_fallback";
    public static final String MODE_DIRECT_ONLY = "direct_only";
    public static final String MODE_WARP = "warp";
    public static final String MODE_WORKER_FIRST = "worker_first";
    public static final String MODE_WORKER_ONLY = "worker_only";
    public static final String PREFS = "iosgram_wsproxy";
    private static final String WARP_API = "api.cloudflareclient.com";
    private static final String[] WARP_FALLBACK_ENDPOINTS = null;
    private static final String WARP_PROBE_TARGET = "149.154.175.50:443";
    private static final String WARP_REG = "/v0a4005/reg";
    private static Throwable loadError;
    private static boolean loaded;
    private static volatile boolean running;
    private static boolean runningMt;
    private static volatile int runningPort;
    private static volatile boolean sFreezerWatchdogInstalled;
    private static volatile long sLastProbeUptimeMs;

    public interface Callback {
        void run(boolean r1, String r2);
    }

    public static final class Diagnostics {
        public String report;
        public String summary;

        public Diagnostics() {
        }
    }

    public interface Progress {
        void onStage(String r1);
    }

    private static native int nativeConfigureWarp(String r0, int r1, int r2, int r3);

    private static native String nativeKeyPair();

    private static native String nativeMtStatus();

    private static native String nativeProbeWarp(String r0, String r1, long r2);

    private static native String nativeRegisterWarp(String r0, String r1, long r2);

    private static native int nativeResetWarp();

    private static native void nativeSetPoolSize(int r0);

    private static native int nativeStart(String r0, int r1, String r2, int r3);

    private static native int nativeStartMt(String r0, int r1, String r2, String r3, int r4);

    private static native String nativeStats();

    private static native String nativeStatus();

    private static native int nativeStop();

    private static native int nativeStopMt();

    private static native int nativeValidateWarp(String r0);

    static {
        MODES = new String[]{"auto", "direct_with_fallback", "cf_first", "cf_only", "worker_first", "worker_only", "direct_only", "warp"};
        WARP_FALLBACK_ENDPOINTS = new String[]{"162.159.195.1:2408", "188.114.98.1:7559", "188.114.98.1:2408", "162.159.192.1:2408"};
    }

    private IosgramWsProxy() {
    }

    public static String mtSecret() {
        String r0 = prefs().getString("mt_secret", null);
        if (r0 != null) goto L5;
    L7:
        byte[] r1 = new byte[16];
        new SecureRandom().nextBytes(r1);
        StringBuilder r3 = new StringBuilder();
        int r5 = 0;
    L8:
        if (r5 >= 16) goto L10;
        r3.append(String.format(Locale.US, "%02x", new Object[]{Integer.valueOf(r1[r5] & 255)}));
        r5 = r5 + 1;
        goto L8
    L10:
        String r2 = r3.toString();
        prefs().edit().putString("mt_secret", r2).apply();
        return r2;
    L5:
        if (r0.matches("[0-9a-f]{32}") == false) goto L7;
        return r0;
    }

    public static boolean mtFrontend() {
        return !"socks5".equals(prefs().getString("frontend", "mtproto"));
    }

    public static synchronized boolean ensureLoaded() {
        monitor-enter(IosgramWsProxy.class);
    L23:
        th = move-exception;
        throw th;
    L6:
        if (loaded == false) goto L10;
        monitor-exit(IosgramWsProxy.class);
        return true;
    L10:
        if (loadError == null) goto L27;
        monitor-exit(IosgramWsProxy.class);
        return false;
    L27:
        System.loadLibrary("tgwsproxy");     // Catch: Throwable -> L16
        System.loadLibrary("iosgramws");     // Catch: Throwable -> L16
        loaded = true;     // Catch: Throwable -> L16
    L18:
        boolean r1 = loaded;     // Catch: Throwable -> L23
        monitor-exit(IosgramWsProxy.class);
        return r1;
    L16:
        th = move-exception;
        loadError = th;     // Catch: Throwable -> L23
        FileLog.e(th);     // Catch: Throwable -> L23
        goto L18
    }

    public static String loadErrorText() {
        if (loadError != null) goto L7;
        return null;
    L7:
        return loadError.getClass().getSimpleName() + ": " + loadError.getMessage();
    }

    public static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_wsproxy", 0);
    }

    public static boolean enabled() {
        return prefs().getBoolean("enabled", false);
    }

    public static int port() {
        return prefs().getInt("port", 1080);
    }

    public static String mode() {
        return prefs().getString("mode", "auto");
    }

    public static String cfDomains() {
        return prefs().getString("cf_domains", "");
    }

    public static String workerDomain() {
        return prefs().getString("worker", "");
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
        if (sFreezerWatchdogInstalled == false) goto L5;
        return;
    L5:
        if (ApplicationLoader.applicationContext == null) goto L20;
        sFreezerWatchdogInstalled = true;
        if ((ApplicationLoader.applicationContext instanceof Application) == false) goto L11;
        ((Application) ApplicationLoader.applicationContext).registerActivityLifecycleCallbacks(new AnonymousClass1());     // Catch: Throwable -> L16
    L11:
        if (Build.VERSION.SDK_INT < 24) goto L21;
        ConnectivityManager r0 = (ConnectivityManager) ApplicationLoader.applicationContext.getSystemService("connectivity");     // Catch: Throwable -> L16
        if (r0 == null) goto L22;
        MediaSession$Api31$.ExternalSyntheticApiModelOutline0.m(r0, new AnonymousClass2());     // Catch: Throwable -> L16
        return;
    L22:
        return;
    L21:
        return;
    L23:
        return;
    }

    public static void probeAndHealAfterFreeze() {
        if (enabled() == true) goto L5;
        return;
    L5:
        if (loaded == false) goto L11;
        long r0 = SystemClock.uptimeMillis();
        if ((r0 - sLastProbeUptimeMs) < 5000) goto L12;
        sLastProbeUptimeMs = r0;
        Utilities.globalQueue.postRunnable(new IosgramWsProxy$$ExternalSyntheticLambda10());
        return;
    L12:
        return;
    }

    static /* synthetic */ void lambda$probeAndHealAfterFreeze$2() {
        if (enabled() == true) goto L5;
        return;
    L5:
        if (runningPort <= 0) goto L8;
        int r0 = runningPort;
    L26:
        Socket r1 = new Socket();     // Catch: Throwable -> L21
        r1.connect(new InetSocketAddress("127.0.0.1", r0), 350);     // Catch: Throwable -> L15
        r1.close();     // Catch: Throwable -> L23
        return;
    L33:
        return;
    L15:
        th = move-exception;
        r1.close();     // Catch: Throwable -> L18
    L20:
        throw th;     // Catch: Throwable -> L21
    L18:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L21
    L21:
        FileLog.d("iosgram ws: POT-04 freezer thaw detected dead loopback on " + r0 + " — restarting");
        stop(new IosgramWsProxy$$ExternalSyntheticLambda15());
        AndroidUtilities.runOnUIThread(new IosgramWsProxy$$ExternalSyntheticLambda16());
        return;
    L8:
        if (mtFrontend() == false) goto L10;
        r0 = 1443;
        goto L26
    L10:
        r0 = port();
        goto L26
    }

    static /* synthetic */ void lambda$probeAndHealAfterFreeze$0(boolean r0, String r1) {
        start(null);
    }

    static /* synthetic */ void lambda$probeAndHealAfterFreeze$1() {
        int r0 = 0;
    L4:
        if (r0 >= 5) goto L9;
        if (UserConfig.getInstance(r0).isClientActivated() == false) goto L8;
        ConnectionsManager.getInstance(r0).checkConnection();
    L8:
        r0 = r0 + 1;
        goto L4
    }

    public static void onTrimMemory(final int r2) {
        if (loaded == true) goto L5;
        return;
    L5:
        if (running == false) goto L9;
        Utilities.globalQueue.postRunnable(new IosgramWsProxy$$ExternalSyntheticLambda17(r2));
        return;
    }

    static /* synthetic */ void lambda$onTrimMemory$3(int r1) {
        if (loaded == true) goto L5;
        return;
    L5:
        if (running == true) goto L7;
        return;
    L7:
        if (r1 < 10) goto L9;
        int r2 = 1;
    L10:
        nativeSetPoolSize(r2);     // Catch: Throwable -> L12
        return;
    L9:
        r2 = Math.min(2, poolSize());     // Catch: Throwable -> L12
    }

    public static File warpConfigFile() {
        return new File(ApplicationLoader.getFilesDirFixed(), "iosgram_warp.conf");
    }

    public static boolean hasWarpProfile() {
        if (warpConfigFile().exists() == true) goto L5;
        return false;
    L5:
        if (warpConfigFile().length() <= 0) goto L10;
        return true;
    L10:
        return false;
    }

    public static String modeTitle(String r2) {
        r2.hashCode();
        byte r1 = -1;
        switch(r2.hashCode()) {
            case -1641068990: goto L24;
            case -449279899: goto L21;
            case -407163948: goto L18;
            case 3641992: goto L15;
            case 374633135: goto L12;
            case 679875080: goto L9;
            case 982189005: goto L6;
            default: goto L26;
        };
    L26:
        switch(r1) {
            case 0: goto L42;
            case 1: goto L40;
            case 2: goto L38;
            case 3: goto L36;
            case 4: goto L34;
            case 5: goto L32;
            case 6: goto L30;
            default: goto L28;
        };
    L28:
        return IosgramConfig.t("Авто", "Auto");
    L30:
        return IosgramConfig.t("Только CF Worker", "CF Worker only");
    L32:
        return IosgramConfig.t("Только Cloudflare", "Cloudflare only");
    L34:
        return IosgramConfig.t("Сначала CF Worker", "CF Worker first");
    L36:
        return IosgramConfig.t("WARP (AmneziaWG)", "WARP (AmneziaWG)");
    L38:
        return IosgramConfig.t("Сначала Cloudflare", "Cloudflare first");
    L40:
        return IosgramConfig.t("WebSocket, затем запасные", "WebSocket, then fallbacks");
    L42:
        return IosgramConfig.t("Только WebSocket", "WebSocket only");
    L6:
        if (r2.equals("worker_only") == false) goto L26;
        r1 = 6;
        goto L26
    L9:
        if (r2.equals("cf_only") == false) goto L26;
        r1 = 5;
        goto L26
    L12:
        if (r2.equals("worker_first") == false) goto L26;
        r1 = 4;
        goto L26
    L15:
        if (r2.equals("warp") == false) goto L26;
        r1 = 3;
        goto L26
    L18:
        if (r2.equals("cf_first") == false) goto L26;
        r1 = 2;
        goto L26
    L21:
        if (r2.equals("direct_with_fallback") == false) goto L26;
        r1 = 1;
        goto L26
    L24:
        if (r2.equals("direct_only") == false) goto L26;
        r1 = 0;
        goto L26
    }

    /* JADX WARN: Multi-variable type inference failed */
    static String buildConfig() {
        ArrayList r0 = new ArrayList();
        String r1 = mode();
        if ("warp".equals(r1) == true) goto L5;
    L7:
        Object[] r3 = false;
    L9:
        if ("warp".equals(r1) == false) goto L11;
        String r6 = "auto";
    L12:
        r0.add("@connection_mode=" + r6);
        r0.add("@cfproxy=" + (!"direct_only".equals(r6) ? 1 : 0));
        r0.add("@cfproxy_priority=" + ("cf_first".equals(r6) ? 1 : 0));
        r0.add("@cfproxy_only=" + ("cf_only".equals(r6) ? 1 : 0));
        if (cfNoTls() == false) goto L15;
        r0.add("@cfproxy_no_tls=1");
    L15:
        boolean r7 = TextUtils.isEmpty(workerDomain().trim());
        ArrayList r8 = new ArrayList();
        r1.hashCode();
        byte r12 = -1;
        switch(r1.hashCode()) {
            case -1641068990: goto L37;
            case -449279899: goto L34;
            case -407163948: goto L31;
            case 3641992: goto L28;
            case 374633135: goto L25;
            case 679875080: goto L22;
            case 982189005: goto L19;
            default: goto L40;
        };
    L19:
        if (r1.equals("worker_only") == false) goto L40;
        r12 = 6;
        goto L40
    L22:
        if (r1.equals("cf_only") == false) goto L40;
        r12 = 5;
        goto L40
    L25:
        if (r1.equals("worker_first") == false) goto L40;
        r12 = 4;
        goto L40
    L28:
        if (r1.equals("warp") == false) goto L40;
        r12 = 3;
        goto L40
    L31:
        if (r1.equals("cf_first") == false) goto L40;
        r12 = 2;
        goto L40
    L34:
        if (r1.equals("direct_with_fallback") == false) goto L40;
        r12 = 1;
        goto L40
    L37:
        if (r1.equals("direct_only") == false) goto L40;
        r12 = 0;
    L40:
        switch(r12) {
            case 0: goto L67;
            case 1: goto L62;
            case 2: goto L59;
            case 3: goto L54;
            case 4: goto L51;
            case 5: goto L49;
            case 6: goto L45;
            default: goto L41;
        };
    L41:
        r8.add("cf_proxy_ws");
        r8.add("direct_ws");
        if (r7 == true) goto L44;
        r8.add("worker_ws");
    L44:
        r8.add("tcp_fallback");
    L66:
        Object[] r9 = true;
    L68:
        r0.add("@route_order=" + TextUtils.join("|", r8));
        r0.add("@route_direct_ws=" + (r8.contains("direct_ws") ? 1 : 0));
        r0.add("@route_worker_ws=" + (r8.contains("worker_ws") ? 1 : 0));
        r0.add("@route_cf_proxy_ws=" + (r8.contains("cf_proxy_ws") ? 1 : 0));
        r0.add("@route_awg_warp=" + (r8.contains("awg_warp") ? 1 : 0));
        r0.add("@route_tcp_fallback=" + (r8.contains("tcp_fallback") ? 1 : 0));
        r0.add("@preferred_route=" + ((String) r8.get(0)));
        StringBuilder r2 = new StringBuilder("@route_fallback=");
        if (r9 == true) goto L71;
    L73:
        int r4 = 0;
    L74:
        r2.append(r4);
        r0.add(r2.toString());
        if (r3 == false) goto L77;
        r0.add("@awg_warp_config_path=" + warpConfigFile().getAbsolutePath());
    L77:
        ArrayList r5 = new ArrayList();
        String[] r10 = cfDomains().split("[\\s,;|]+");
        int r11 = r10.length;
        int r13 = 0;
    L79:
        if (r13 >= r11) goto L96;
        String r14 = r10[r13].trim().toLowerCase();
        if (r14.startsWith("https://") == false) goto L84;
        r14 = r14.substring(8);
    L84:
        if (r14.startsWith("http://") == false) goto L87;
        r14 = r14.substring(7);
    L87:
        if (r14.endsWith("/") == false) goto L90;
        r14 = r14.substring(0, r14.length() - 1);
        goto L87
    L90:
        if (r14.isEmpty() == true) goto L94;
        if (r5.contains(r14) == true) goto L94;
        r5.add(r14);
    L94:
        r13 = r13 + 1;
        goto L79
    L96:
        if (r5.isEmpty() == true) goto L98;
        r0.add("@cf_manual_domains=" + TextUtils.join("|", r5));
        r0.add("@cfproxy_domain=" + ((String) r5.get(0)));
        r0.add("@cf_use_manual_domain=1");
    L98:
        String r15 = workerDomain().trim().toLowerCase();
        if (r15.startsWith("https://") == false) goto L102;
        r15 = r15.substring(8);
    L102:
        if (r15.endsWith("/") == false) goto L104;
        r15 = r15.substring(0, r15.length() - 1);
        goto L102
    L104:
        r0.add("@worker_enabled=" + (!r15.isEmpty() ? 1 : 0));
        r0.add("@worker_transport=chunk_relay");
        if (r15.isEmpty() == true) goto L107;
        r0.add("@worker_domain=" + r15);
    L107:
        r0.add("@worker_destination_mode=preserve_original_dst");
        r0.add("@auto_strategy=balanced");
        return TextUtils.join(",", r0);
    L71:
        if (r8.size() <= 1) goto L73;
        r4 = 1;
        goto L74
    L45:
        if (r7 == true) goto L47;
        Object[] r16 = "worker_ws";
    L48:
        r8.add(r16);
    L50:
        r9 = false;
        goto L68
    L47:
        r16 = "cf_proxy_ws";
        goto L48
    L49:
        r8.add("cf_proxy_ws");
        goto L50
    L51:
        if (r7 == true) goto L53;
        r8.add("worker_ws");
    L53:
        r8.add("cf_proxy_ws");
        r8.add("direct_ws");
        goto L66
    L54:
        if (r3 == false) goto L56;
        r8.add("awg_warp");
    L56:
        r8.add("cf_proxy_ws");
        r8.add("direct_ws");
        if (r7 == true) goto L66;
        r8.add("worker_ws");
        goto L66
    L59:
        r8.add("cf_proxy_ws");
        r8.add("direct_ws");
        if (r7 == true) goto L66;
        r8.add("worker_ws");
        goto L66
    L62:
        r8.add("direct_ws");
        r8.add("cf_proxy_ws");
        if (r7 == true) goto L65;
        r8.add("worker_ws");
    L65:
        r8.add("tcp_fallback");
        goto L66
    L67:
        r8.add("direct_ws");
        goto L50
    L11:
        r6 = r1;
        goto L12
    L5:
        if (hasWarpProfile() == false) goto L7;
        r3 = true;
        goto L9
    }

    public static void autoStart() {
        if (enabled() == true) goto L6;
        return;
    L6:
        if (turnedOffInTelegram() == false) goto L9;
        prefs().edit().putBoolean("enabled", false).apply();
        return;
    L9:
        Utilities.globalQueue.postRunnable(new IosgramWsProxy$$ExternalSyntheticLambda13());
    }

    static /* synthetic */ void lambda$autoStart$4() {
        start(null);
    }

    public static void start(final Callback r2) {
        Utilities.globalQueue.postRunnable(new IosgramWsProxy$$ExternalSyntheticLambda12(r2));
    }

    static /* synthetic */ void lambda$start$6(final Callback r10) {
        final boolean r3 = false;
    L45:
        th = th;
    L46:
        FileLog.e(th);
        final String r0 = th.getClass().getSimpleName() + ": " + th.getMessage();
    L47:
        AndroidUtilities.runOnUIThread(new IosgramWsProxy$$ExternalSyntheticLambda14(r3, r10, r0));
        return;
    L4:
        if (ensureLoaded() == true) goto L7;
        r0 = IosgramConfig.t("Ядро прокси не загрузилось: ", "Proxy core failed to load: ") + loadErrorText();     // Catch: Throwable -> L45
        goto L47
    L7:
        if (running == true) goto L9;
    L13:
        int r4 = port();     // Catch: Throwable -> L45
        fixStrayTestBackends();     // Catch: Throwable -> L45
        repairWarpEndpoint();     // Catch: Throwable -> L45
        if ("warp".equals(mode()) == true) goto L16;
    L18:
        nativeResetWarp();     // Catch: Throwable -> L45
    L19:
        nativeSetPoolSize(poolSize());     // Catch: Throwable -> L45
        boolean r5 = mtFrontend();     // Catch: Throwable -> L45
        String r7 = buildConfig();     // Catch: Throwable -> L45
        if (r5 == false) goto L23;
        int r8 = nativeStartMt("127.0.0.1", r4, mtSecret(), r7, 0);     // Catch: Throwable -> L45
    L24:
        if (r8 != 0) goto L30;
        running = true;     // Catch: Throwable -> L27
        runningMt = r5;     // Catch: Throwable -> L27
        runningPort = r4;     // Catch: Throwable -> L27
        r0 = null;
        r3 = true;
    L27:
        th = th;
        r3 = true;
        goto L46
    L30:
        if (r8 != (-1)) goto L33;
        r0 = IosgramConfig.t("Прокси уже запущен", "Proxy is already running");     // Catch: Throwable -> L45
        goto L47
    L33:
        if (r8 != (-2)) goto L38;
        if (r5 == false) goto L36;
        r0 = IosgramConfig.t("Неверный секрет MTProto", "Invalid MTProto secret");     // Catch: Throwable -> L45
        goto L47
    L36:
        r0 = IosgramConfig.t("Ошибка в настройках (домены, Worker)", "Invalid settings (domains, Worker)");     // Catch: Throwable -> L45
        goto L47
    L38:
        if (r8 != (-4)) goto L41;
        r0 = IosgramConfig.t("Маршрут не настроен (нет Worker / профиля WARP)", "No usable route (no Worker / WARP profile)");     // Catch: Throwable -> L45
        goto L47
    L41:
        if (r8 != (-3)) goto L43;
        r0 = IosgramConfig.t("Порт " + r4 + " занят — выберите другой", "Port " + r4 + " is busy — choose another one");     // Catch: Throwable -> L45
        goto L47
    L43:
        r0 = "code " + r8;     // Catch: Throwable -> L45
        goto L47
    L23:
        r8 = nativeStart("127.0.0.1", r4, r7, 0);     // Catch: Throwable -> L45
        goto L24
    L16:
        if (hasWarpProfile() == false) goto L18;
        nativeConfigureWarp(warpConfigFile().getAbsolutePath(), 1, 1, 1);     // Catch: Throwable -> L45
        goto L19
    L9:
        if (runningMt == false) goto L11;
        nativeStopMt();     // Catch: Throwable -> L45
    L12:
        running = false;     // Catch: Throwable -> L45
        goto L13
    L11:
        nativeStop();     // Catch: Throwable -> L45
        goto L12
    }

    static /* synthetic */ void lambda$start$5(boolean r3, Callback r4, String r5) {
        if (r3 == false) goto L4;
        prefs().edit().putBoolean("enabled", true).apply();
        useAsTelegramProxy(runningPort, true);
        IosgramWsProxyWatchdog.start();
    L4:
        if (r4 == null) goto L7;
        r4.run(r3, r5);
        return;
    }

    public static boolean turnedOffInTelegram() {
        SharedPreferences r1 = MessagesController.getGlobalMainSettings();     // Catch: Throwable -> L9
        if (r1.getBoolean("proxy_enabled", false) == true) goto L6;
        return true;
    L6:
        return !"127.0.0.1".equals(r1.getString("proxy_ip", ""));
    L12:
        return false;
    }

    public static void stop(final Callback r3) {
        prefs().edit().putBoolean("enabled", false).apply();
        IosgramWsProxyWatchdog.stop();
        if (runningPort == 0) goto L5;
        int r0 = runningPort;
    L6:
        useAsTelegramProxy(r0, false);
        Utilities.globalQueue.postRunnable(new IosgramWsProxy$$ExternalSyntheticLambda5(r3));
        return;
    L5:
        r0 = port();
        goto L6
    }

    static /* synthetic */ void lambda$stop$8(final Callback r1) {
    L12:
        th = move-exception;
        FileLog.e(th);
    L14:
        running = false;
        AndroidUtilities.runOnUIThread(new IosgramWsProxy$$ExternalSyntheticLambda4(r1));
        return;
    L3:
        if (loaded == false) goto L14;
        if (running == false) goto L14;
        if (runningMt == false) goto L9;
        nativeStopMt();     // Catch: Throwable -> L12
    L10:
        nativeResetWarp();     // Catch: Throwable -> L12
        goto L14
    L9:
        nativeStop();     // Catch: Throwable -> L12
        goto L10
    }

    static /* synthetic */ void lambda$stop$7(Callback r2) {
        if (r2 == null) goto L5;
        r2.run(true, null);
        return;
    }

    private static void useAsTelegramProxy(int r8, boolean r9) {
        String r0 = "";
        if (r9 == false) goto L5;
        boolean r3 = mtFrontend();     // Catch: Throwable -> L49
    L6:
        ProxySettings.Builder r4 = ProxySettings.builder();     // Catch: Throwable -> L49
        if (r3 == false) goto L9;
        ProxySettings.Type r5 = ProxySettings.Type.MTPROTO;     // Catch: Throwable -> L49
    L10:
        ProxySettings.Builder r6 = r4.setType(r5).setAddress("127.0.0.1").setPort(r8).setUser("").setPassword("");     // Catch: Throwable -> L49
        if (r3 == false) goto L13;
        r0 = "dd" + mtSecret();     // Catch: Throwable -> L49
    L13:
        ProxySettings r1 = r6.setSecret(r0).build();     // Catch: Throwable -> L49
        if (r9 == false) goto L34;
        int r7 = SharedConfig.proxyList.size() - 1;     // Catch: Throwable -> L49
    L16:
        if (r7 < 0) goto L34;
        SharedConfig.ProxyInfo r10 = (SharedConfig.ProxyInfo) SharedConfig.proxyList.get(r7);     // Catch: Throwable -> L49
        if (r10 == null) goto L33;
        if (r10.settings == null) goto L33;
        if ("127.0.0.1".equals(r10.settings.getAddress()) == false) goto L33;
        if (r10.settings.getPort() != r8) goto L28;
        if (r10.settings.getType() == r1.getType()) goto L28;
    L32:
        SharedConfig.deleteProxy(r10);     // Catch: Throwable -> L49
    L28:
        if (r10.settings.getPort() != r8) goto L33;
        if (r3 == false) goto L33;
        if (r1.getSecret().equals(r10.settings.getSecret()) == false) goto L32;
    L33:
        r7 = r7 - 1;     // Catch: Throwable -> L49
    L34:
        SharedPreferences r11 = MessagesController.getGlobalMainSettings();     // Catch: Throwable -> L49
        if (r9 == false) goto L39;
        SharedConfig.ProxyInfo r12 = SharedConfig.addProxy(new SharedConfig.ProxyInfo(r1));     // Catch: Throwable -> L49
        SharedPreferences.Editor r13 = r11.edit();     // Catch: Throwable -> L49
        r12.settings.toSharedPreferences(r13);     // Catch: Throwable -> L49
        r13.putBoolean("proxy_enabled", true);     // Catch: Throwable -> L49
        r13.commit();     // Catch: Throwable -> L49
        SharedConfig.currentProxy = r12;     // Catch: Throwable -> L49
        ConnectionsManager.setProxySettings(true, r12.settings);     // Catch: Throwable -> L49
    L47:
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged, new Object[0]);     // Catch: Throwable -> L49
        return;
    L39:
        if (SharedConfig.currentProxy == null) goto L47;
        if (SharedConfig.currentProxy.settings == null) goto L47;
        if ("127.0.0.1".equals(SharedConfig.currentProxy.settings.getAddress()) == false) goto L47;
        if (SharedConfig.currentProxy.settings.getPort() != r8) goto L47;
        r11.edit().putBoolean("proxy_enabled", false).commit();     // Catch: Throwable -> L49
        ConnectionsManager.setProxySettings(false, SharedConfig.currentProxy.settings);     // Catch: Throwable -> L49
        goto L47
    L9:
        r5 = ProxySettings.Type.SOCKS5;     // Catch: Throwable -> L49
        goto L10
    L5:
        r3 = runningMt;     // Catch: Throwable -> L49
    L49:
        th = move-exception;
        FileLog.e(th);
    }

    /* JADX WARN: Not initialized variable reg: 9, insn: 0x0334: IF  (r9 I:??[int, boolean, OBJECT, ARRAY, byte, short, char]) == (0 ??[int, boolean, OBJECT, ARRAY, byte, short, char])  -> B:94:0x0339, block:B:92:0x0334 */
    private static String probeDc(int r24, String r25, int r26) {
        long r4 = System.currentTimeMillis();
        int r8 = 16;
        byte[] r10 = new byte[16];     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L85
        int r12 = 0;
    L5:
        if (r12 >= 16) goto L10;
        int r13 = r12 << 1;
        r10[r12] = (byte) Integer.parseInt(r25.substring(r13, r13 + 2), 16);     // Catch: SocketTimeoutException -> L9 Throwable -> L74 EOFException -> L80
        r12 = r12 + 1;
    L9:
        Socket r9 = null;
        long r16 = 1000;
    L87:
        String r0 = "✗ " + IosgramConfig.t("нет ответа за ", "no reply in ") + ((System.currentTimeMillis() - r4) / r16) + IosgramConfig.t(" с", " s");     // Catch: Throwable -> L91
        if (r9 != null) goto L121;
    L90:
        return r0;
    L121:
        r9.close();     // Catch: Throwable -> L95
        goto L90
    L10:
        SecureRandom r14 = new SecureRandom();     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L85
        int r15 = 64;
        byte[] r17 = new byte[64];     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L85
    L11:
        r14.nextBytes(r17);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L85
        byte r18 = r17[0];     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L85
        r16 = 1000;
        int r20 = r15;
        int r6 = (((r18 & 255) | ((r17[1] & 255) << 8)) | ((r17[2] & 255) << r8)) | ((r17[3] & 255) << 24);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        if (r17[4] == 0) goto L16;
    L22:
        boolean r21 = false;
    L24:
        if ((r18 & 255) == 239) goto L73;
        if (r21 == true) goto L73;
        if (r6 == 1145128264) goto L73;
        if (r6 == 1414745936) goto L73;
        if (r6 == 542393671) goto L73;
        if (r6 == 1230262351) goto L73;
        if (r6 == (-286331154)) goto L73;
        if (r6 == (-572662307)) goto L73;
        if (r6 == 33620758) goto L73;
        r17[59] = -35;     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        r17[58] = -35;     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        r17[57] = -35;     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        r17[56] = -35;     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        r17[60] = (byte) (r26 & 255);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        r17[61] = (byte) ((r26 >> 8) & 255);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        byte[] r19 = new byte[48];     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        int r110 = 0;
    L41:
        if (r110 >= 48) goto L43;
        r19[r110] = r17[55 - r110];     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        r110 = r110 + 1;     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        goto L41
    L43:
        Cipher r7 = ctr(Arrays.copyOfRange(r17, 8, 40), Arrays.copyOfRange(r17, 40, 56), r10);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        Cipher r1 = ctr(Arrays.copyOfRange(r19, 0, 32), Arrays.copyOfRange(r19, 32, 48), r10);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        System.arraycopy(r7.update(r17), 56, r17, 56, 8);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        ByteBuffer r11 = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        r11.putInt(40);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        r11.putLong(0);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        r11.putLong((System.currentTimeMillis() / 1000) << 32);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        r11.putInt(20);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        r11.putInt(-1099002127);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        byte[] r111 = new byte[16];     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        r14.nextBytes(r111);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        r11.put(r111);     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        byte[] r22 = r7.update(r11.array());     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        Socket r23 = new Socket();     // Catch: Throwable -> L74 EOFException -> L80 SocketTimeoutException -> L104
        goto L86
    L130:
        r23.connect(new InetSocketAddress("127.0.0.1", r24), 3000);     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        r23.setSoTimeout(15000);     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        OutputStream r27 = r23.getOutputStream();     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        byte[] r112 = new byte[r22.length + 64];     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        System.arraycopy(r17, 0, r112, 0, r20);     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        System.arraycopy(r22, 0, r112, r20, r22.length);     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        r27.write(r112);     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        r27.flush();     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        InputStream r28 = r23.getInputStream();     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        byte[] r29 = r1.update(readFully(r28, 4));     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        int r113 = (((r29[0] & 255) | ((r29[1] & 255) << 8)) | ((r29[2] & 255) << 16)) | ((r29[3] & 127) << 24);     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        if (r113 > 0) goto L47;
    L66:
        String r2 = "✗ " + IosgramConfig.t("ответ не MTProto (длина ", "not an MTProto reply (length ") + r113 + ")";     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        r23.close();     // Catch: Throwable -> L100
    L68:
        return r2;
    L47:
        if (r113 > 8192) goto L66;
        byte[] r3 = r1.update(readFully(r28, r113));     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        long r30 = System.currentTimeMillis() - r4;     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        if (r3.length < 24) goto L59;
        int r31 = (((r3[20] & 255) | ((r3[21] & 255) << 8)) | ((r3[22] & 255) << 16)) | ((r3[23] & 255) << 24);     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        if (r31 != 85337187) goto L55;
        String r5 = "✓ " + r30 + IosgramConfig.t(" мс", " ms");     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        r23.close();     // Catch: Throwable -> L96
    L54:
        return r5;
    L55:
        String r32 = "✗ " + IosgramConfig.t("неожиданный ответ ", "unexpected reply ") + Integer.toHexString(r31);     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        r23.close();     // Catch: Throwable -> L97
    L57:
        return r32;
    L59:
        if (r3.length != 4) goto L63;
        String r33 = "✗ " + IosgramConfig.t("ошибка сервера ", "server error ") + ((((r3[0] & 255) | ((r3[1] & 255) << 8)) | ((r3[2] & 255) << 16)) | ((r3[3] & 255) << 24));     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        r23.close();     // Catch: Throwable -> L98
    L62:
        return r33;
    L63:
        String r34 = "✗ " + IosgramConfig.t("короткий ответ", "short reply");     // Catch: Throwable -> L69 EOFException -> L71 SocketTimeoutException -> L72
        r23.close();     // Catch: Throwable -> L99
    L65:
        return r34;
    L71:
        Socket r35 = r23;
    L81:
        String r36 = "✗ " + IosgramConfig.t("прокси закрыл соединение через ", "proxy closed the connection after ") + (System.currentTimeMillis() - r4) + IosgramConfig.t(" мс", " ms");     // Catch: Throwable -> L91
        if (r35 != null) goto L128;
    L84:
        return r36;
    L128:
        r35.close();     // Catch: Throwable -> L103
    L72:
        r9 = r23;
    L69:
        th = th;
        Socket r37 = r23;
    L76:
        String r38 = "✗ " + th.getClass().getSimpleName() + ": " + th.getMessage();     // Catch: Throwable -> L91
        if (r37 != null) goto L109;
    L79:
        return r38;
    L109:
        r37.close();     // Catch: Throwable -> L101
    L73:
        r15 = r20;
        r8 = r8;
        goto L11
    L16:
        if (r17[5] != 0) goto L22;
        if (r17[6] != 0) goto L22;
        if (r17[7] != 0) goto L22;
        r21 = true;
    L86:
        r9 = null;
    L85:
        r16 = 1000;
    L80:
        r35 = null;
    L74:
        th = th;
        r37 = null;
    L91:
        th = move-exception;
        if (r9 != null) goto L126;
    L94:
        throw th;
    L126:
        r9.close();     // Catch: Throwable -> L102
        goto L94
    }

    private static Cipher ctr(byte[] r2, byte[] r3, byte[] r4) throws Exception {
        MessageDigest r0 = MessageDigest.getInstance("SHA-256");
        r0.update(r2);
        r0.update(r4);
        Cipher r5 = Cipher.getInstance("AES/CTR/NoPadding");
        r5.init(1, new SecretKeySpec(r0.digest(), "AES"), new IvParameterSpec(r3));
        return r5;
    }

    private static byte[] readFully(InputStream r3, int r4) throws Exception {
        byte[] r0 = new byte[r4];
        int r1 = 0;
    L3:
        if (r1 >= r4) goto L9;
        int r2 = r3.read(r0, r1, r4 - r1);
        if (r2 < 0) goto L8;
        r1 = r1 + r2;
        goto L3
    L8:
        throw new EOFException();
    L9:
        return r0;
    }

    public static Diagnostics diagnose() {
        String r5 = "";
        Diagnostics r7 = new Diagnostics();
        StringBuilder r8 = new StringBuilder();
        StringBuilder r9 = new StringBuilder("iOSgram WS-proxy report ");
        r9.append(new Date());
        r9.append("\nmode=");
        r9.append(mode());
        r9.append(" frontend=");
        if (mtFrontend() == false) goto L5;
        String r10 = "mtproto";
    L6:
        r9.append(r10);
        r9.append(" port=");
        r9.append(port());
        r9.append(" pool=");
        r9.append(poolSize());
        r9.append(" running=");
        r9.append(running);
        r9.append(" runningMt=");
        r9.append(runningMt);
        r9.append(" warpProfile=");
        r9.append(hasWarpProfile());
        r9.append(" warpImported=");
        r9.append(prefs().getBoolean("warp_imported", false));
        r9.append(" warpEndpoint=");
        r9.append(prefs().getString("warp_endpoint", "-"));
        r9.append(" worker=");
        r9.append(!TextUtils.isEmpty(workerDomain().trim()));
        r9.append(" cfNoTls=");
        r9.append(cfNoTls());
        r9.append("\ncfg=");
        r9.append(buildConfig().replaceAll("@worker_domain=[^,]*", "@worker_domain=<set>"));
        r9.append('\n');
        SharedConfig.ProxyInfo r13 = SharedConfig.currentProxy;     // Catch: Throwable -> L40
        boolean r14 = MessagesController.getGlobalMainSettings().getBoolean("proxy_enabled", false);     // Catch: Throwable -> L40
        if (r13 != null) goto L10;
    L38:
        String r0 = IosgramConfig.t("Telegram: прокси не выбран", "Telegram: no proxy selected");     // Catch: Throwable -> L40
        boolean r15 = false;
    L43:
        r8.append(r0);
        r8.append('\n');
        r9.append(r0);
        r9.append('\n');
        StringBuilder r6 = new StringBuilder();
        int r1 = fixStrayTestBackends();
        if (r1 <= 0) goto L46;
        r6.append(IosgramConfig.t("Найдено и выключено пустых слотов на тестовом сервере: ", "Stray test-server slots switched off: "));
        r6.append(r1);
        r6.append('\n');
    L46:
        int r11 = 0;
    L48:
        if (r11 >= 5) goto L64;
    L61:
        th = move-exception;
        r6.append(r11 + 1);
        r6.append(": ");
        r6.append(th);
        r6.append('\n');
    L63:
        r11 = r11 + 1;
        goto L48
    L50:
        if (UserConfig.getInstance(r11).isClientActivated() == false) goto L63;
        if (ConnectionsManager.native_isTestBackend(r11) == 0) goto L54;
        boolean r2 = true;
    L55:
        int r16 = ConnectionsManager.getInstance(r11).getConnectionState();     // Catch: Throwable -> L61
        r6.append(IosgramConfig.t("аккаунт ", "account "));     // Catch: Throwable -> L61
        r6.append(r11 + 1);     // Catch: Throwable -> L61
        r6.append(": ");     // Catch: Throwable -> L61
        if (r2 == false) goto L58;
        String r3 = "ТЕСТОВЫЙ сервер";
        String r12 = "TEST server";
    L59:
        r6.append(IosgramConfig.t(r3, r12));     // Catch: Throwable -> L61
        r6.append(", ");     // Catch: Throwable -> L61
        r6.append(connectionStateName(r16));     // Catch: Throwable -> L61
        r6.append('\n');     // Catch: Throwable -> L61
        goto L63
    L58:
        r3 = "обычный";
        r12 = "production";
        goto L59
    L54:
        r2 = false;
        goto L55
    L64:
        r8.append(r6);
        r9.append(r6);
        if (running == true) goto L67;
    L158:
        SharedPreferences r4 = MessagesController.getGlobalMainSettings();     // Catch: Throwable -> L153
        if (r4 != null) goto L100;
    L102:
        if (r4 == null) goto L104;
        int r17 = r4.getInt("proxy_port", 0);     // Catch: Throwable -> L153
    L106:
        if (TextUtils.isEmpty(r5) == true) goto L122;
        if (r17 <= 0) goto L122;
        long r18 = System.currentTimeMillis();     // Catch: Throwable -> L153
        Socket r19 = new Socket();     // Catch: Throwable -> L120
        r19.connect(new InetSocketAddress(r5, r17), 6000);     // Catch: Throwable -> L113
        String r20 = IosgramConfig.t("Внешний прокси TCP (", "External proxy TCP (") + r5 + ":" + r17 + "): ✓ " + (System.currentTimeMillis() - r18) + IosgramConfig.t(" мс", " ms");     // Catch: Throwable -> L113
        r8.append(r20);     // Catch: Throwable -> L113
        r8.append('\n');     // Catch: Throwable -> L113
        r9.append(r20);     // Catch: Throwable -> L113
        r9.append('\n');     // Catch: Throwable -> L113
        r19.close();     // Catch: Throwable -> L120
        goto L122
    L113:
        th = move-exception;
        r19.close();     // Catch: Throwable -> L117
        goto L122
    L185:
        throw th;     // Catch: Throwable -> L120
    L117:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L120
        throw th;     // Catch: Throwable -> L120
    L120:
        th = move-exception;
        String r21 = IosgramConfig.t("Внешний прокси TCP (", "External proxy TCP (") + r5 + ":" + r17 + "): ✗ " + th.getClass().getSimpleName() + ": " + th.getMessage();     // Catch: Throwable -> L153
        r8.append(r21);     // Catch: Throwable -> L153
        r8.append('\n');     // Catch: Throwable -> L153
        r9.append(r21);     // Catch: Throwable -> L153
        r9.append('\n');     // Catch: Throwable -> L153
        goto L122
    L104:
        r17 = 0;
        goto L106
    L100:
        if (r4.getBoolean("proxy_enabled", false) == false) goto L102;
        r5 = r4.getString("proxy_ip", "");     // Catch: Throwable -> L153
    L122:
        String r22 = IosgramConfig.t("Проверка DC через WS-прокси требует включённого WS-прокси типа MTProto.", "Full DC handshake check requires WS-Proxy running in MTProto mode.");
        r8.append(r22);
        r9.append(r22);
        r9.append('\n');
    L123:
        String r23 = stats();
        r9.append("status=");
        if (r23 != null) goto L126;
        r23 = "null";
    L126:
        r9.append(r23);
        r9.append("\n\n--- core log ---\n");
        Process r24 = Runtime.getRuntime().exec(new String[]{"logcat", "-d", "-v", "time", "-t", "700", "-s", "TgWsProxy:V"});     // Catch: Throwable -> L148
        ByteArrayOutputStream r25 = new ByteArrayOutputStream();     // Catch: Throwable -> L148
        InputStream r26 = r24.getInputStream();     // Catch: Throwable -> L148
        byte[] r27 = new byte[8192];     // Catch: Throwable -> L140
    L130:
        int r28 = r26.read(r27);     // Catch: Throwable -> L140
        if (r28 <= 0) goto L136;
        if (r25.size() >= 400000) goto L136;
        r25.write(r27, 0, r28);     // Catch: Throwable -> L140
    L136:
        if (r26 == null) goto L138;
        r26.close();     // Catch: Throwable -> L148
    L138:
        r9.append(r25.toString("UTF-8"));     // Catch: Throwable -> L148
    L150:
        r7.summary = maskSensitiveReport(r8.toString().trim());
        r7.report = maskSensitiveReport(r9.toString());
        return r7;
    L140:
        th = move-exception;
        if (r26 == null) goto L186;
        r26.close();     // Catch: Throwable -> L145
    L187:
        throw th;     // Catch: Throwable -> L148
    L145:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L148
        throw th;     // Catch: Throwable -> L148
    L186:
        throw th;     // Catch: Throwable -> L148
    L148:
        th = move-exception;
        r9.append("logcat: ");
        r9.append(th);
        r9.append('\n');
        goto L150
    L67:
        if (runningMt == false) goto L158;
        int[] r29 = {2, 4, 1, 3, 5, -2, -4};
        String[] r30 = new String[7];
        Thread[] r31 = new Thread[7];
        final int r110 = runningPort;
        final String r210 = mtSecret();
        int r32 = 0;
    L69:
        if (r32 >= 7) goto L71;
        final int[] r211 = r29;
        final String[] r111 = r30;
        final int r112 = r32;
        Thread r33 = new Thread(new IosgramWsProxy$$ExternalSyntheticLambda7(r111, r112, r110, r210, r211), "iosgram-ws-probe");
        r31[r112] = r33;
        r33.start();
        r32 = r112 + 1;
        r30 = r111;
        r29 = r211;
        goto L69
    L71:
        int[] r212 = r29;
        String[] r113 = r30;
        int r34 = 0;
    L72:
        if (r34 >= 7) goto L76;
        r31[r34].join(20000);     // Catch: InterruptedException -> L152
    L75:
        r34 = r34 + 1;
        goto L72
    L76:
        int r35 = 0;
        int r36 = 0;
    L77:
        if (r35 >= 7) goto L89;
        String r37 = r113[r35];
        if (r37 != null) goto L82;
        r37 = "✗ timeout";
    L82:
        if (r37.startsWith("✓") == false) goto L84;
        r36 = r36 + 1;
    L84:
        StringBuilder r38 = new StringBuilder("DC");
        r38.append(Math.abs(r212[r35]));
        if (r212[r35] >= 0) goto L87;
        String r39 = IosgramConfig.t(" медиа", " media");
    L88:
        r38.append(r39);
        r38.append(": ");
        r38.append(r37);
        String r40 = r38.toString();
        r8.append(r40);
        r8.append('\n');
        r9.append(r40);
        r9.append('\n');
        r35 = r35 + 1;
        goto L77
    L87:
        r39 = "";
        goto L88
    L89:
        if (r36 != 7) goto L93;
        if (r15 == false) goto L92;
        String r41 = IosgramConfig.t("Маршрут работает. Если Telegram всё равно «соединяется» — пришлите отчёт.", "The route works. If Telegram still says «connecting», send the report.");
    L96:
        r8.append(r41);
        r9.append(r41);
        r9.append('\n');
        goto L123
    L92:
        r41 = IosgramConfig.t("Маршрут работает, но Telegram настроен не на этот прокси — включите прокси заново.", "The route works but Telegram is not set to this proxy — turn the proxy off and on.");
        goto L96
    L93:
        if (r36 != 0) goto L95;
        r41 = IosgramConfig.t("Маршрут не работает в этой сети — попробуйте другой маршрут.", "The route does not work on this network — try another route.");
        goto L96
    L95:
        r41 = IosgramConfig.t("Маршрут работает частично.", "The route works partially.");
        goto L96
    L10:
        if (r13.settings == null) goto L38;
        ProxySettings r114 = r13.settings;     // Catch: Throwable -> L40
        if ("127.0.0.1".equals(r114.getAddress()) == true) goto L14;
    L16:
        boolean r115 = false;
    L17:
        if (r115 == true) goto L19;
    L23:
        r15 = false;
    L163:
        StringBuilder r42 = new StringBuilder("Telegram: ");     // Catch: Throwable -> L36
        r42.append(r114.getType());     // Catch: Throwable -> L36
        r42.append(" ");     // Catch: Throwable -> L36
        r42.append(r114.getAddress());     // Catch: Throwable -> L36
        r42.append(":");     // Catch: Throwable -> L36
        r42.append(r114.getPort());     // Catch: Throwable -> L36
        if (r14 == false) goto L27;
        String r116 = "";
    L28:
        r42.append(r116);     // Catch: Throwable -> L36
        if (r115 == true) goto L31;
        String r117 = IosgramConfig.t(" — НЕ наш прокси", " — NOT our proxy");     // Catch: Throwable -> L36
    L34:
        r42.append(r117);     // Catch: Throwable -> L36
        r0 = r42.toString();     // Catch: Throwable -> L36
        goto L43
    L31:
        if (r15 == true) goto L33;
        r117 = IosgramConfig.t(" — секрет не совпадает", " — secret mismatch");     // Catch: Throwable -> L36
        goto L34
    L33:
        r117 = " ✓";
        goto L34
    L27:
        r116 = IosgramConfig.t(" (выключен!)", " (disabled!)");     // Catch: Throwable -> L36
    L36:
        th = th;
    L42:
        r0 = "Telegram: " + th;
        goto L43
    L19:
        if (mtFrontend() == true) goto L21;
    L22:
        r15 = true;
        goto L163
    L21:
        if (("dd" + mtSecret()).equalsIgnoreCase(r114.getSecret()) == false) goto L23;
    L14:
        if (r114.getPort() != port()) goto L16;
        r115 = true;
    L40:
        th = th;
        r15 = true;
        goto L42
    L5:
        r10 = "socks5";
        goto L6
    }

    static /* synthetic */ void lambda$diagnose$9(String[] r0, int r1, int r2, String r3, int[] r4) {
        r0[r1] = probeDc(r2, r3, r4[r1]);
    }

    public static String maskSensitiveReport(String r7) {
        if (TextUtils.isEmpty(r7) == false) goto L20;
        return r7;
    L20:
        String r3 = prefs().getString("mt_secret", null);     // Catch: Throwable -> L19
        if (TextUtils.isEmpty(r3) == true) goto L8;
        r7 = r7.replace(r3, "<mt_secret>").replace("dd" + r3, "<mt_secret>");     // Catch: Throwable -> L19
    L8:
        String r1 = workerDomain().trim();     // Catch: Throwable -> L19
        if (r1.isEmpty() == true) goto L11;
        r7 = r7.replace(r1, "<worker>");     // Catch: Throwable -> L19
    L11:
        String[] r2 = cfDomains().split("[\\s,;|]+");     // Catch: Throwable -> L19
        int r4 = r2.length;     // Catch: Throwable -> L19
        int r5 = 0;
    L12:
        if (r5 >= r4) goto L17;
        String r6 = r2[r5].trim();     // Catch: Throwable -> L19
        if (r6.length() <= 3) goto L16;
        r7 = r7.replace(r6, "<cf_domain>");     // Catch: Throwable -> L19
    L16:
        r5 = r5 + 1;     // Catch: Throwable -> L19
        goto L12
    L17:
        return r7.replaceAll("(?i)(PrivateKey\\s*=\\s*)\\S+", "$1<redacted>").replaceAll("(?i)(secret\\s*[=:]\\s*)[0-9a-fA-F]{16,}", "$1<redacted>");
    L25:
        return r7;
    }

    public static void ensureAliveIfEnabled() {
        if (enabled() == true) goto L5;
        return;
    L5:
        if (turnedOffInTelegram() == true) goto L9;
        Utilities.globalQueue.postRunnable(new IosgramWsProxy$$ExternalSyntheticLambda6());
        return;
    }

    static /* synthetic */ void lambda$ensureAliveIfEnabled$10() {
        if (enabled() == true) goto L5;
        return;
    L5:
        if (turnedOffInTelegram() == false) goto L7;
        return;
    L7:
        if (running == true) goto L30;
        start(null);
        return;
    L30:
        Socket r0 = new Socket();     // Catch: Throwable -> L24
    L18:
        th = move-exception;
        r0.close();     // Catch: Throwable -> L21
    L23:
        throw th;     // Catch: Throwable -> L24
    L21:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L24
        goto L23
    L12:
        if (runningPort <= 0) goto L14;
        int r4 = runningPort;     // Catch: Throwable -> L18
    L15:
        r0.connect(new InetSocketAddress("127.0.0.1", r4), 1200);     // Catch: Throwable -> L18
        r0.close();     // Catch: Throwable -> L24
        return;
    L14:
        r4 = port();     // Catch: Throwable -> L18
    L24:
        FileLog.d("iosgram ws: local port unresponsive, restarting");
        start(null);
    }

    public static int fixStrayTestBackends() {
        int r1 = 0;
        int r2 = 0;
    L4:
        if (r1 >= 5) goto L14;
    L11:
        th = move-exception;
        FileLog.e(th);
    L13:
        r1 = r1 + 1;
        goto L4
    L6:
        if (UserConfig.getInstance(r1).isClientActivated() == true) goto L13;
        if (ConnectionsManager.native_isTestBackend(r1) == 0) goto L13;
        ConnectionsManager.native_switchBackend(r1, false);     // Catch: Throwable -> L11
        FileLog.d("iosgram ws: slot " + r1 + " was on the test backend without an account — switched back");     // Catch: Throwable -> L11
        r2 = r2 + 1;
        goto L13
    L14:
        return r2;
    }

    private static String connectionStateName(int r1) {
        if (r1 == 1) goto L23;
        if (r1 == 2) goto L21;
        if (r1 == 3) goto L19;
        if (r1 == 4) goto L17;
        if (r1 == 5) goto L15;
        return String.valueOf(r1);
    L15:
        return IosgramConfig.t("обновление", "updating");
    L17:
        return IosgramConfig.t("подключение к прокси…", "connecting to proxy…");
    L19:
        return IosgramConfig.t("подключён", "connected");
    L21:
        return IosgramConfig.t("ожидание сети", "waiting for network");
    L23:
        return IosgramConfig.t("соединение…", "connecting…");
    }

    public static String stats() {
        if (loaded == true) goto L5;
    L12:
        return null;
    L5:
        if (running == false) goto L12;
        if (runningMt == false) goto L11;
        return "mt;" + nativeMtStatus();
    L11:
        return nativeStats();
    }

    public static String statusJson() {
        if (loaded == true) goto L8;
        return null;
    L8:
        return nativeStatus();
    L7:
        return null;
    }

    public static void createWarpProfile(final Progress r2, final Callback r3) {
        Utilities.globalQueue.postRunnable(new IosgramWsProxy$$ExternalSyntheticLambda9(r2, r3));
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r7v0 */
    /* JADX WARN: Type inference failed for: r7v1, types: [boolean] */
    /* JADX WARN: Type inference failed for: r7v19 */
    /* JADX WARN: Type inference failed for: r7v2 */
    /* JADX WARN: Type inference failed for: r7v21 */
    /* JADX WARN: Type inference failed for: r7v3 */
    /* JADX WARN: Type inference failed for: r7v7 */
    /* JADX WARN: Type inference failed for: r7v8 */
    static /* synthetic */ void lambda$createWarpProfile$12(Progress r23, final Callback r24) {
        Progress r1 = r23;
        String r2 = "…";
        String r3 = ":2408";
        ?? r7 = 0;
    L91:
        th = th;
    L92:
        FileLog.e(th);
        if (th.getMessage() != null) goto L95;
        String r0 = th.getClass().getSimpleName();
    L96:
        final String r14 = r0;
        final ?? r8 = r7;
    L97:
        AndroidUtilities.runOnUIThread(new IosgramWsProxy$$ExternalSyntheticLambda8(r24, r8, r14));
        return;
    L95:
        r0 = th.getMessage();
        goto L96
    L107:
        if (ensureLoaded() == false) goto L88;
        stage(r1, IosgramConfig.t("Создание ключей…", "Generating keys…"));     // Catch: Throwable -> L91
        JSONObject r9 = new JSONObject(nativeKeyPair());     // Catch: Throwable -> L91
        if (r9.optBoolean("ok") == false) goto L86;
        String r11 = r9.getString("private_key");     // Catch: Throwable -> L91
        String r10 = r9.getString("public_key");     // Catch: Throwable -> L91
        stage(r1, IosgramConfig.t("Регистрация в Cloudflare WARP…", "Registering with Cloudflare WARP…"));     // Catch: Throwable -> L91
        JSONObject r12 = new JSONObject(https("POST", "/v0a4005/reg", new JSONObject().put("key", r10).toString(), null));     // Catch: Throwable -> L91
        String r13 = r12.optString("id");     // Catch: Throwable -> L91
        String r15 = r12.optString("token");     // Catch: Throwable -> L91
        if (TextUtils.isEmpty(r13) == false) goto L11;
    L16:
        JSONObject r4 = r12.getJSONObject("config");     // Catch: Throwable -> L91
        JSONObject r16 = r4.getJSONObject("interface").getJSONObject("addresses");     // Catch: Throwable -> L91
        JSONObject r5 = r4.getJSONArray("peers").getJSONObject(0);     // Catch: Throwable -> L91
        String r17 = r16.optString("v4");     // Catch: Throwable -> L91
        String r18 = r16.optString("v6");     // Catch: Throwable -> L91
        String r19 = r5.getString("public_key");     // Catch: Throwable -> L91
        JSONObject r6 = r5.getJSONObject("endpoint");     // Catch: Throwable -> L91
        String r20 = r6.optString("host");     // Catch: Throwable -> L91
        if (TextUtils.isEmpty(r20) == false) goto L19;
        r20 = r6.optString("v4");     // Catch: Throwable -> L91
    L19:
        stage(r1, IosgramConfig.t("Подбор параметров…", "Tuning…"));     // Catch: Throwable -> L91
        ArrayList r21 = new ArrayList();     // Catch: Throwable -> L91
        String r22 = r6.optString("v4");     // Catch: Throwable -> L91
        String[] r25 = WARP_FALLBACK_ENDPOINTS;     // Catch: Throwable -> L91
        int r26 = r25.length;     // Catch: Throwable -> L91
        int r110 = 0;
    L21:
        if (r110 >= r26) goto L108;
        r21.add(r25[r110]);     // Catch: Throwable -> L69
        r110 = r110 + 1;
    L69:
        th = th;
        r7 = 0;
        goto L92
    L108:
    L82:
        th = th;
        r3 = null;
    L90:
        r7 = r3;
        goto L92
    L25:
        if (TextUtils.isEmpty(r22) == true) goto L36;
        int r27 = r22.lastIndexOf(58);     // Catch: Throwable -> L69
        if (r27 <= 0) goto L31;
        r22 = r22.substring(0, r27);     // Catch: Throwable -> L69
    L31:
        if (r22.matches("\\d+\\.\\d+\\.\\d+\\.\\d+") == false) goto L36;
        if (r21.contains(r22 + ":2408") == true) goto L36;
        r21.add(1, r22 + ":2408");     // Catch: Throwable -> L69
    L36:
        if (TextUtils.isEmpty(r20) == true) goto L103;
        if (isIpEndpoint(r20) == false) goto L103;
        if (r21.contains(r20) == true) goto L103;
        r21.add(r20);     // Catch: Throwable -> L69
    L103:
        int[] r28 = {6, 10, 50, 0};     // Catch: Throwable -> L80
        int[] r29 = {4, 10, 40, 1};     // Catch: Throwable -> L82
        int[] r30 = {5, 20, 70, 1};     // Catch: Throwable -> L82
        int[] r31 = {6, 30, 110, 1};     // Catch: Throwable -> L82
        boolean r111 = true;
        int[] r32 = {4, 40, 70, 0};     // Catch: Throwable -> L89
        int[][] r112 = new int[6][];     // Catch: Throwable -> L89
        r112[0] = new int[]{6, 10, 50, 1};     // Catch: Throwable -> L89
        r112[1] = r28;     // Catch: Throwable -> L82
        r112[2] = r29;     // Catch: Throwable -> L82
        r112[3] = r30;     // Catch: Throwable -> L82
        r112[4] = r31;     // Catch: Throwable -> L82
        r112[5] = r32;     // Catch: Throwable -> L82
        File r33 = warpConfigFile();     // Catch: Throwable -> L82
        File r34 = new File(r33.getParentFile(), "iosgram_warp.staging.conf");     // Catch: Throwable -> L82
        String r35 = "autotune_candidates_exhausted";
        int r36 = 0;
        int r37 = 0;
    L53:
        if (r37 >= 6) goto L71;
        int r113 = r37;
        int r38 = 0;
    L56:
        if (r38 >= r21.size()) goto L67;
        if (r113 <= 0) goto L61;
        if (r38 <= 0) goto L61;
        if (r36 >= 12) goto L71;
    L61:
        r36 = r36 + 1;     // Catch: Throwable -> L69
        StringBuilder r39 = new StringBuilder();     // Catch: Throwable -> L69
        String r114 = r11;
        r39.append("Проверка ");     // Catch: Throwable -> L69
        r39.append(r36);     // Catch: Throwable -> L69
        r39.append(r2);     // Catch: Throwable -> L69
        String r40 = r39.toString();     // Catch: Throwable -> L69
        StringBuilder r115 = new StringBuilder();     // Catch: Throwable -> L69
        String r210 = r17;
        r115.append("Checking ");     // Catch: Throwable -> L69
        r115.append(r36);     // Catch: Throwable -> L69
        r115.append(r2);     // Catch: Throwable -> L69
        stage(r1, IosgramConfig.t(r40, r115.toString()));     // Catch: Throwable -> L69
        int[][] r116 = r112;
        String r117 = serialize(r114, r210, r18, r19, (String) r21.get(r38), r112[r113]);     // Catch: Throwable -> L69
        write(r34, r117);     // Catch: Throwable -> L69
        String r211 = r2;
        String r212 = r114;
        String r213 = r210;
        JSONObject r41 = new JSONObject(nativeProbeWarp(r34.getAbsolutePath(), "149.154.175.50:443", 15000));     // Catch: Throwable -> L69
        if (r41.optBoolean("ok") == true) goto L63;
        r35 = r41.optString("code", r35);     // Catch: Throwable -> L69
        if (r113 != 0) goto L68;
        r38 = r38 + 1;
        r1 = r23;
        r112 = r116;
        r2 = r211;
        r11 = r212;
        r17 = r213;
    L68:
        r37 = r113 + 1;
        r1 = r23;
        r112 = r116;
        r2 = r211;
        r11 = r212;
        r17 = r213;
        goto L53
    L63:
        write(r33, r117);     // Catch: Throwable -> L69
        r34.delete();     // Catch: Throwable -> L69
        prefs().edit().putString("warp_endpoint", (String) r21.get(r38)).putLong("warp_created", System.currentTimeMillis()).apply();     // Catch: Throwable -> L69
    L99:
        r34.delete();     // Catch: Throwable -> L78
        if (r111 == true) goto L76;
        write(r33, serialize(r212, r213, r18, r19, (String) r21.get(0), r116[0]));     // Catch: Throwable -> L78
        r14 = IosgramConfig.t("Профиль создан, но проверка соединения не прошла (" + r35 + "). Он сохранён — попробуйте позже.", "Profile created but the connection check failed (" + r35 + "). It is saved — try again later.");     // Catch: Throwable -> L78
    L77:
        r8 = r111;
        goto L97
    L76:
        r14 = null;
    L78:
        th = th;
        r7 = r111;
        goto L92
    L67:
        r211 = r2;
        r212 = r11;
        r213 = r17;
        r116 = r112;
    L71:
        r212 = r11;
        r213 = r17;
        r116 = r112;
        r111 = false;
    L80:
        th = th;
        r3 = null;
        goto L90
    L11:
        if (TextUtils.isEmpty(r15) == true) goto L16;
        https("PATCH", "/v0a4005/reg/" + r13, new JSONObject().put("warp_enabled", true).toString(), r15);     // Catch: Throwable -> L14
    L14:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L91
        goto L16
    L86:
        throw new Exception(r9.optString("code"));     // Catch: Throwable -> L89
    L88:
        throw new Exception(IosgramConfig.t("ядро прокси не загрузилось", "proxy core failed to load"));     // Catch: Throwable -> L89
    L89:
        th = th;
        goto L90
    }

    static /* synthetic */ void lambda$createWarpProfile$11(Callback r0, boolean r1, String r2) {
        r0.run(r1, r2);
    }

    public static String importWarpProfile(String r6) {
        if (r6 == null) goto L29;
    L30:
        th = move-exception;
        FileLog.e(th);
        if (th.getMessage() != null) goto L35;
        return th.getClass().getSimpleName();
    L35:
        return th.getMessage();
    L5:
        if (r6.contains("[Interface]") == false) goto L29;
        if (r6.contains("PrivateKey") == false) goto L29;
        if (r6.contains("[Peer]") == false) goto L29;
        if (ensureLoaded() == false) goto L13;
        File r1 = warpConfigFile();     // Catch: Throwable -> L30
        File r2 = new File(r1.getParentFile(), "iosgram_warp.import.conf");     // Catch: Throwable -> L30
        write(r2, r6.trim() + "\n");     // Catch: Throwable -> L30
        if (nativeValidateWarp(r2.getAbsolutePath()) == 0) goto L18;
        r2.delete();     // Catch: Throwable -> L30
        return IosgramConfig.t("Профиль не прошёл проверку", "The profile failed validation");
    L18:
        write(r1, r6.trim() + "\n");     // Catch: Throwable -> L30
        r2.delete();     // Catch: Throwable -> L30
        String r3 = "";
        String[] r7 = r6.split("\n");     // Catch: Throwable -> L30
        int r0 = r7.length;     // Catch: Throwable -> L30
        int r4 = 0;
    L19:
        if (r4 >= r0) goto L26;
        String r5 = r7[r4].trim();     // Catch: Throwable -> L30
        if (r5.toLowerCase().startsWith("endpoint") == false) goto L25;
        int r8 = r5.indexOf(61);     // Catch: Throwable -> L30
        if (r8 <= 0) goto L25;
        r3 = r5.substring(r8 + 1).trim();     // Catch: Throwable -> L30
    L25:
        r4 = r4 + 1;     // Catch: Throwable -> L30
        goto L19
    L26:
        prefs().edit().putString("warp_endpoint", r3).putLong("warp_created", System.currentTimeMillis()).putBoolean("warp_imported", true).apply();     // Catch: Throwable -> L30
        return null;
    L13:
        return IosgramConfig.t("Ядро прокси не загрузилось", "Proxy core failed to load");
    L29:
        return IosgramConfig.t("В буфере нет профиля WireGuard/AmneziaWG (.conf)", "The clipboard has no WireGuard/AmneziaWG profile (.conf)");
    }

    public static void deleteWarpProfile() {
        warpConfigFile().delete();
        prefs().edit().remove("warp_endpoint").remove("warp_created").remove("warp_imported").apply();
        if (loaded == false) goto L9;
        nativeResetWarp();     // Catch: Throwable -> L6
        return;
    L10:
        return;
    }

    static /* synthetic */ void lambda$stage$13(Progress r0, String r1) {
        r0.onStage(r1);
    }

    private static void stage(final Progress r1, final String r2) {
        if (r1 == null) goto L5;
        AndroidUtilities.runOnUIThread(new IosgramWsProxy$$ExternalSyntheticLambda11(r1, r2));
        return;
    }

    static boolean isIpEndpoint(String r1) {
        if (r1 != null) goto L4;
        return false;
    L4:
        if (r1.matches("\\d+\\.\\d+\\.\\d+\\.\\d+:\\d+") == false) goto L6;
        return true;
    L6:
        if (r1.startsWith("[") == false) goto L12;
        return true;
    L12:
        return false;
    }

    static void repairWarpEndpoint() {
        File r1 = warpConfigFile();     // Catch: Throwable -> L13
        if (r1.exists() == false) goto L18;
        String r2 = new String(readAll(r1), StandardCharsets.UTF_8);     // Catch: Throwable -> L13
        Matcher r3 = Pattern.compile("(?m)^\\s*Endpoint\\s*=\\s*(\\S+)\\s*$").matcher(r2);     // Catch: Throwable -> L13
        if (r3.find() == true) goto L8;
        return;
    L8:
        if (isIpEndpoint(r3.group(1)) == false) goto L10;
        return;
    L10:
        if (r3.group(1).contains("cloudflareclient.com") == false) goto L21;
        StringBuilder r5 = new StringBuilder();     // Catch: Throwable -> L13
        r5.append(r2.substring(0, r3.start(1)));     // Catch: Throwable -> L13
        String[] r6 = WARP_FALLBACK_ENDPOINTS;     // Catch: Throwable -> L13
        r5.append(r6[0]);     // Catch: Throwable -> L13
        r5.append(r2.substring(r3.end(1)));     // Catch: Throwable -> L13
        write(r1, r5.toString());     // Catch: Throwable -> L13
        prefs().edit().putString("warp_endpoint", r6[0]).apply();     // Catch: Throwable -> L13
        FileLog.d("iosgram ws: WARP endpoint " + r3.group(1) + " -> " + r6[0]);     // Catch: Throwable -> L13
        return;
    L21:
        return;
    L18:
        return;
    L13:
        th = move-exception;
        FileLog.e(th);
    }

    private static byte[] readAll(File r4) throws IOException {
        FileInputStream r0 = new FileInputStream(r4);
        ByteArrayOutputStream r5 = new ByteArrayOutputStream();     // Catch: Throwable -> L10
        byte[] r1 = new byte[4096];     // Catch: Throwable -> L10
    L4:
        int r2 = r0.read(r1);     // Catch: Throwable -> L10
        if (r2 <= 0) goto L7;
        r5.write(r1, 0, r2);     // Catch: Throwable -> L10
        goto L4
    L7:
        byte[] r6 = r5.toByteArray();     // Catch: Throwable -> L10
        r0.close();
        return r6;
    L10:
        th = move-exception;
        r0.close();     // Catch: Throwable -> L13
    L15:
        throw th;
    L13:
        th = move-exception;
        th.addSuppressed(th);
        goto L15
    }

    private static String serialize(String r4, String r5, String r6, String r7, String r8, int[] r9) {
        StringBuilder r0 = new StringBuilder("[Interface]\nPrivateKey = ");
        r0.append(r4);
        r0.append('\n');
        ArrayList r1 = new ArrayList();
        if (TextUtils.isEmpty(r5) == true) goto L9;
        if (r5.contains("/") == true) goto L7;
        r5 = r5 + "/32";
    L7:
        r1.add(r5);
    L9:
        if (TextUtils.isEmpty(r6) == false) goto L11;
    L14:
        r0.append("Address = ");
        r0.append(TextUtils.join(", ", r1));
        r0.append("\nMTU = 1280\nJc = ");
        r0.append(r9[0]);
        r0.append("\nJmin = ");
        r0.append(r9[1]);
        r0.append("\nJmax = ");
        r0.append(r9[2]);
        r0.append('\n');
        if (r9[3] != 1) goto L17;
        r0.append("I1 = <r 2><b 0x858000010001000000000669636c6f756403636f6d0000010001c00c000100010000105a00044d583737>\n");
    L17:
        r0.append("\n[Peer]\nPublicKey = ");
        r0.append(r7);
        r0.append("\nEndpoint = ");
        r0.append(r8);
        r0.append("\nAllowedIPs = 0.0.0.0/0, ::/0\nPersistentKeepalive = 25\n");
        return r0.toString();
    L11:
        if (r6.contains("/") == true) goto L13;
        r6 = r6 + "/128";
    L13:
        r1.add(r6);
        goto L14
    }

    private static void write(File r1, String r2) throws Exception {
        FileOutputStream r0 = new FileOutputStream(r1);
        r0.write(r2.getBytes(StandardCharsets.UTF_8));     // Catch: Throwable -> L6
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

    private static SSLSocket openWarpApiSocket() throws Exception {
        String[] r0 = {"api.cloudflareclient.com", "104.16.123.96", "104.16.124.96", "162.159.192.1"};
        SSLSocketFactory r1 = (SSLSocketFactory) SSLSocketFactory.getDefault();
        int r4 = 0;
        Exception e = null;
    L4:
        if (r4 >= 4) goto L19;
        String r5 = r0[r4];
        Socket r6 = new Socket();     // Catch: Exception -> L14
        r6.connect(new InetSocketAddress(r5, 443), 8000);     // Catch: Exception -> L12
        SSLSocket r7 = (SSLSocket) r1.createSocket(r6, "api.cloudflareclient.com", 443, true);     // Catch: Exception -> L12
        r7.setSoTimeout(15000);     // Catch: Exception -> L12
        SSLParameters r8 = r7.getSSLParameters();     // Catch: Exception -> L12
        if (Build.VERSION.SDK_INT < 24) goto L10;
        IosFonts$$ExternalSyntheticApiModelOutline1.m3634m$4();     // Catch: Exception -> L12
        IosFonts$$ExternalSyntheticApiModelOutline1.m(r8, Collections.singletonList(IosFonts$$ExternalSyntheticApiModelOutline1.m("api.cloudflareclient.com")));     // Catch: Exception -> L12
    L10:
        IosFonts$$ExternalSyntheticApiModelOutline1.m(r8, "HTTPS");     // Catch: Exception -> L12
        r7.setSSLParameters(r8);     // Catch: Exception -> L12
        r7.startHandshake();     // Catch: Exception -> L12
        return r7;
    L12:
        e = e;
    L16:
        if (r6 == null) goto L18;
        r6.close();     // Catch: Throwable -> L22
    L18:
        r4 = r4 + 1;
    L14:
        e = e;
        r6 = null;
        goto L16
    L19:
        if (e == null) goto L21;
        throw e;
    L21:
        throw new Exception("WARP API unreachable");
    }

    private static String https(String r4, String r5, String r6, String r7) throws Exception {
        SSLSocket r2 = openWarpApiSocket();
        r2.setSoTimeout(15000);     // Catch: Throwable -> L43
        byte[] r8 = r6.getBytes(StandardCharsets.UTF_8);     // Catch: Throwable -> L43
        StringBuilder r3 = new StringBuilder();     // Catch: Throwable -> L43
        r3.append(r4);     // Catch: Throwable -> L43
        r3.append(' ');     // Catch: Throwable -> L43
        r3.append(r5);     // Catch: Throwable -> L43
        r3.append(" HTTP/1.1\r\nHost: api.cloudflareclient.com\r\nUser-Agent: okhttp/3.12.1\r\nCF-Client-Version: a-6.11-2223\r\nAccept: application/json\r\nContent-Type: application/json; charset=UTF-8\r\n");     // Catch: Throwable -> L43
        if (r7 == null) goto L7;
        r3.append("Authorization: Bearer ");     // Catch: Throwable -> L43
        r3.append(r7);     // Catch: Throwable -> L43
        r3.append("\r\n");     // Catch: Throwable -> L43
    L7:
        r3.append("Content-Length: ");     // Catch: Throwable -> L43
        r3.append(r8.length);     // Catch: Throwable -> L43
        r3.append("\r\nConnection: close\r\n\r\n");     // Catch: Throwable -> L43
        OutputStream r9 = r2.getOutputStream();     // Catch: Throwable -> L43
        r9.write(r3.toString().getBytes(StandardCharsets.US_ASCII));     // Catch: Throwable -> L43
        r9.write(r8);     // Catch: Throwable -> L43
        r9.flush();     // Catch: Throwable -> L43
        InputStream r10 = r2.getInputStream();     // Catch: Throwable -> L43
        ByteArrayOutputStream r11 = new ByteArrayOutputStream();     // Catch: Throwable -> L43
        byte[] r12 = new byte[8192];     // Catch: Throwable -> L43
    L8:
        int r0 = r10.read(r12);     // Catch: Throwable -> L43
        int r1 = 0;
        if (r0 <= 0) goto L12;
        r11.write(r12, 0, r0);     // Catch: Throwable -> L43
        if (r11.size() <= 524288) goto L8;
    L12:
        byte[] r13 = r11.toByteArray();     // Catch: Throwable -> L43
        int r14 = 0;
    L14:
        if (r14 > (r13.length - 4)) goto L24;
        if (r13[r14] != 13) goto L23;
        if (r13[r14 + 1] != 10) goto L23;
        if (r13[r14 + 2] != 13) goto L23;
        if (r13[r14 + 3] != 10) goto L23;
    L25:
        if (r14 < 0) goto L42;
        String r15 = new String(r13, 0, r14, StandardCharsets.ISO_8859_1);     // Catch: Throwable -> L43
        int r16 = r14 + 4;     // Catch: Throwable -> L43
        if (r15.toLowerCase(Locale.ROOT).contains("transfer-encoding: chunked") == false) goto L29;
        byte[] r17 = dechunkBytes(r13, r16);     // Catch: Throwable -> L43
    L30:
        String r18 = new String(r17, StandardCharsets.UTF_8);     // Catch: Throwable -> L43
        String[] r19 = r15.split("\r\n")[0].split(" ");     // Catch: Throwable -> L43
        if (r19.length <= 1) goto L34;
        r1 = Utilities.parseInt(r19[1]).intValue();     // Catch: Throwable -> L43
    L34:
        if (r1 < 200) goto L40;
        if (r1 >= 300) goto L40;
        r2.close();     // Catch: Throwable -> L46
    L38:
        return r18;
    L40:
        throw new Exception("WARP API " + r1);     // Catch: Throwable -> L43
    L29:
        r17 = Arrays.copyOfRange(r13, r16, r13.length);     // Catch: Throwable -> L43
        goto L30
    L42:
        throw new Exception("bad response");     // Catch: Throwable -> L43
    L23:
        r14 = r14 + 1;     // Catch: Throwable -> L43
        goto L14
    L24:
        r14 = -1;
    L43:
        th = move-exception;
        r2.close();     // Catch: Throwable -> L47
    L45:
        throw th;
    }

    private static byte[] dechunkBytes(byte[] r5, int r6) {
        ByteArrayOutputStream r0 = new ByteArrayOutputStream();
    L4:
        if (r6 >= r5.length) goto L22;
        int r1 = r6;
    L7:
        if (r1 > (r5.length - 2)) goto L13;
        if (r5[r1] != 13) goto L12;
        if (r5[r1 + 1] != 10) goto L12;
    L14:
        if (r1 < 0) goto L22;
        String r7 = new String(r5, r6, r1 - r6, StandardCharsets.US_ASCII).trim();
        int r2 = r7.indexOf(59);
        if (r2 >= 0) goto L24;
    L18:
        int r8 = Integer.parseInt(r7, 16);     // Catch: NumberFormatException -> L23
        if (r8 <= 0) goto L22;
        int r3 = r1 + 2;
        int r9 = Math.min(r8, Math.max(0, r5.length - r3));
        r0.write(r5, r3, r9);
        r6 = (r3 + r9) + 2;
        goto L4
    L24:
        r7 = r7.substring(0, r2);     // Catch: NumberFormatException -> L23
    L12:
        r1 = r1 + 1;
        goto L7
    L13:
        r1 = -1;
    L22:
        return r0.toByteArray();
    }
}
