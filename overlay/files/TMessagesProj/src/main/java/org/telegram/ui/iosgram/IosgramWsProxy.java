package org.telegram.ui.iosgram;

import org.telegram.tlgen.*;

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
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URL;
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
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DispatchQueue;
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
    // Legacy static icloud.com DNS reply kept only as last-resort fallback & migration fingerprint.
    private static final String DEFAULT_I1 = "<r 2><b 0x858000010001000000000669636c6f756403636f6d0000010001c00c000100010000105a00044d583737>";
    private static final String LEGACY_I1_MARKER = "69636c6f756403636f6d";
    public static final String PREFS = "iosgram_wsproxy";
    private static final String WARP_API = "api.cloudflareclient.com";
    // Probe DC2 & DC4 first (primary European/RU DCs observed in client traffic), then DC1.
    private static final String WARP_PROBE_TARGET = "149.154.167.51:443";
    private static final String WARP_PROBE_TARGET_CONFIRM = "149.154.167.91:443";
    private static final String WARP_REG = "/v0a4005/reg";

    // WARP-safe AmneziaWG 3.1 / 2.0 obfuscation modes (compatible with stock Cloudflare BoringTun:
    // S1..S4=0, H1..H4=1..4, RandomTrailers=off, no HeaderProtectionKey).
    public static final String KEY_WARP_OBF_MODE = "warp_obf_mode";
    public static final String KEY_WARP_OBF_ACTIVE = "warp_obf_active";
    public static final String WARP_OBF_AUTO = "auto";
    public static final String WARP_OBF_AWG31_STUN = "awg31_stun";
    public static final String WARP_OBF_AWG31_SIP = "awg31_sip";
    public static final String WARP_OBF_AWG31_DNS = "awg31_dns";
    public static final String WARP_OBF_AWG31_DTLS = "awg31_dtls";
    public static final String WARP_OBF_AWG31_QUIC = "awg31_quic";
    public static final String WARP_OBF_AWG20 = "awg20";
    public static final String WARP_OBF_JUNK_ONLY = "junk_only";
    public static final String[] WARP_OBF_MODES = {
        WARP_OBF_AUTO,
        WARP_OBF_AWG31_STUN,
        WARP_OBF_AWG31_SIP,
        WARP_OBF_AWG31_DNS,
        WARP_OBF_AWG31_DTLS,
        WARP_OBF_AWG31_QUIC,
        WARP_OBF_AWG20,
        WARP_OBF_JUNK_ONLY
    };
    public static final String KEY_WARP_IMPORTED_LOCKED = "warp_imported_locked";
    public static final String KEY_WARP_COLO = "warp_colo";
    public static final String KEY_WARP_MTU_MANUAL = "warp_mtu_manual";
    private static final String KEY_WARP_LAST_GOOD = "warp_last_good_v1";
    private static final int WARP_LAST_GOOD_MAX = 6;
    private static final String[] WARP_CPS_AUTO_ORDER = {"dns", "stun", "quic", "dtls", "sip", "none"};
    private static final String[] WARP_CPS_DOMAINS = {
        "ya.ru", "vk.com", "yandex.ru", "mail.ru", "ozon.ru", "rutube.ru", "gosuslugi.ru",
        "www.apple.com", "time.apple.com", "captive.apple.com",
        "www.microsoft.com", "cdn.jsdelivr.net", "connectivitycheck.gstatic.com"
    };
    private static final String[] WARP_SIP_DOMAINS = {
        "sip.linphone.org", "voip.yandex.net", "pbx.example.org", "rtc.vk.com", "edge.sip.net"
    };
    // 15 official & community Cloudflare WARP /24 ingress prefixes (interleaved: 162.159.* and 8.x first,
    // since 188.114.96-99.* are heavily blackholed on many RU ISPs as of late 2026).
    private static final String[] WARP_POOL_PREFIXES = {
        "162.159.192.", "8.34.146.", "162.159.195.", "8.39.125.", "162.159.193.", "8.34.70.",
        "8.35.211.", "8.39.204.", "188.114.98.", "8.39.214.", "8.47.69.", "8.6.112.",
        "188.114.96.", "188.114.97.", "188.114.99."
    };
    private static final int[] WARP_PRIORITY_PORTS = {
        2408, 500, 4500, 7559, 1180, 943, 854, 894, 1701, 3138, 7156, 878
    };
    private static final int[] WARP_POOL_PORTS = {
        7559, 4500, 500, 1701, 1180, 8854, 878, 880, 890, 894, 908, 928, 942, 943,
        1002, 1010, 1018, 1070, 1074, 1843, 2371, 2506, 3138, 3476, 3854, 5279,
        5956, 7103, 7152, 7156, 8319, 8742, 8886, 854, 859, 864, 939, 987, 1387, 4198, 2408
    };
    private static final long WARP_STALL_TTL_MS = 10 * 60 * 1000L;
    private static final java.util.HashMap<String, Long> STALLED_WARP_ENDPOINTS = new java.util.HashMap<>();
    private static final java.util.HashMap<String, Integer> WARP_SUBNET_FAILS = new java.util.HashMap<>();
    private static volatile int sWarpRotationCursor;
    private static volatile boolean sLastRotateProbeOk;
    private static Throwable loadError;
    private static boolean loaded;
    private static volatile boolean running;
    private static boolean runningMt;
    private static volatile int runningPort;
    private static volatile boolean sFreezerWatchdogInstalled;
    private static volatile long sLastProbeUptimeMs;
    private static volatile boolean sProbing;
    private static final DispatchQueue WARP_PROBE_QUEUE = new DispatchQueue("iosgram_warp_probe");
    private static final DispatchQueue PROXY_CTRL_QUEUE = new DispatchQueue("iosgram_proxy_ctrl");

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
    public static final String MODE_WARP_FIRST = "warp_first";
    public static final String[] MODES = {MODE_AUTO, MODE_WARP, MODE_WARP_FIRST, MODE_CF_FIRST, MODE_CF_ONLY, MODE_WORKER_FIRST, MODE_WORKER_ONLY, MODE_DIRECT, MODE_DIRECT_ONLY};
    // Balanced fallback order spanning distinct /24 prefixes (162.159.195, 8.34.146, 162.159.193)
    private static final String[] WARP_FALLBACK_ENDPOINTS = {
        "162.159.195.1:2408",
        "8.34.146.1:2408",
        "162.159.193.4:1180"
    };
    // Expanded Cloudflare WARP public pool endpoints across 162.159.*, 8.x, 188.114.* and IPv6
    // plus DPI-resilient UDP ports (:7559, :4500, :500, :1701, :1180, :943, :854..:8886, :2408).
    private static final String[] WARP_RETUNE_EXTRA_ENDPOINTS = {
        "8.34.70.1:2408",
        "8.35.211.1:2408",
        "8.39.125.1:2408",
        "8.39.204.1:2408",
        "8.39.214.1:2408",
        "8.47.69.1:2408",
        "8.6.112.1:2408",
        "8.34.146.9:500",
        "8.39.125.10:4500",
        "162.159.192.1:4500",
        "162.159.195.10:943",
        "162.159.193.1:500",
        "162.159.193.15:943",
        "188.114.98.1:7559",
        "188.114.98.1:2408",
        "188.114.96.1:7559",
        "188.114.97.1:7559",
        "188.114.99.1:7559",
        "188.114.98.224:4500",
        "162.159.193.10:4500",
        "188.114.96.224:4500",
        "162.159.192.1:500",
        "188.114.97.3:500",
        "188.114.98.3:500",
        "162.159.193.5:1701",
        "188.114.96.5:1701",
        "188.114.96.1:854",
        "188.114.96.3:859",
        "188.114.99.1:859",
        "188.114.98.12:864",
        "162.159.192.7:880",
        "162.159.192.10:894",
        "188.114.97.1:908",
        "162.159.192.121:942",
        "188.114.97.66:1074",
        "188.114.96.192:2371",
        "162.159.193.9:2486",
        "162.159.195.15:3138",
        "188.114.99.1:3854",
        "162.159.195.42:5956",
        "162.159.195.2:7156",
        "188.114.99.224:8854",
        "188.114.97.1:2408",
        "188.114.96.1:2408",
        "188.114.99.1:2408",
        "162.159.192.1:2408",
        "162.159.193.1:2408",
        "162.159.192.12:1701",
        "188.114.98.61:4500",
        "162.159.193.9:894",
        "[2606:4700:d0::a29f:c001]:2408",
        "[2606:4700:d1::a29f:c001]:2408",
        "engage.cloudflareclient.com:2408"
    };
    private static final Object WARP_NATIVE_LOCK = new Object();
    public static final String KEY_WARP_ENDPOINT_MODE = "warp_endpoint_mode"; // "auto" | "manual"
    public static final String KEY_WARP_MANUAL_ENDPOINT = "warp_manual_endpoint";
    private static final String KEY_WARP_DYNAMIC_ENDPOINTS = "warp_dynamic_endpoints";
    private static final String KEY_WARP_DYNAMIC_FETCHED_AT = "warp_dynamic_fetched_at";
    private static final String KEY_WARP_DYNAMIC_ATTEMPT_AT = "warp_dynamic_attempt_at";
    private static final String KEY_WARP_DYNAMIC_SOURCE = "warp_dynamic_source";
    private static final long WARP_DYNAMIC_TTL_MS = 24L * 60L * 60L * 1000L;
    private static final long WARP_DYNAMIC_FAIL_BACKOFF_MS = 30L * 60L * 1000L;
    private static final int WARP_DYNAMIC_MAX_ITEMS = 64;
    private static final int WARP_DYNAMIC_MAX_BYTES = 256 * 1024;
    private static final String[] WARP_DYNAMIC_SOURCES = new String[] {
        "https://raw.githubusercontent.com/prolapser/warp-endpoints-collector/master/result.json",
        "https://cdn.jsdelivr.net/gh/prolapser/warp-endpoints-collector@master/result.json",
        "https://api.github.com/repos/prolapser/warp-endpoints-collector/contents/result.json?ref=master"
    };
    private static final Object WARP_DYNAMIC_LOCK = new Object();
    // Clean Cloudflare Anycast IPv4 edges used as DNS/IP-block bypass candidates for CF Worker.
    private static final String[] CF_ANYCAST_EDGE_IPS = {
        "188.114.96.3",
        "162.159.135.42",
        "104.16.132.229",
        "104.18.2.161",
        "172.64.155.209"
    };
    // Exact upstream Regstar2 BuiltInWarpProvisioningWorkers (provisioning-only, never added to cf_worker_ws pool)
    private static final String[] BUILT_IN_AWG_WORKERS = {
        "floral-surf-cc2c.awpmxkmo.workers.dev",
        "lucky-frog-795f.ixmxdpw8.workers.dev",
        "steep-snow-3ae9.4048pm01.workers.dev"
    };
    // Decoded from Flowseal/tg-ws-proxy/.github/cfproxy-domains.txt via upstream Regstar2 DecodeFlowsealCFDomain (.co.uk!)
    private static final String FLOWSEAL_CF_CACHED_DOMAINS =
        "pclead.co.uk|offshor.co.uk|cakeisalie.co.uk|noskomnadzor.co.uk|lovetrue.co.uk|"
        + "sorokdva.co.uk|pyatdesyatdva.co.uk|kartoshka.co.uk|sorokodin.co.uk|pyatdesyatodin.co.uk|"
        + "notelega.co.uk|ebally.co.uk|nebally.co.uk|havegreatday.co.uk|pomogite.co.uk|"
        + "fixtelega.co.uk|sadnews.co.uk|onedaychamp.co.uk|stopblocking.co.uk|nothingthere.co.uk";
    private static volatile int sLastWarpConfigureRc = -1;
    private static volatile String sLastWarpConfigureEndpoint = "";

    public static int lastWarpConfigureRc() {
        return sLastWarpConfigureRc;
    }

    public static String lastWarpConfigureEndpoint() {
        return sLastWarpConfigureEndpoint;
    }

    public static boolean isWarpConfigValid() {
        if (!hasWarpProfile() || !ensureLoaded()) return false;
        try {
            synchronized (WARP_NATIVE_LOCK) {
                return nativeValidateWarp(warpConfigFile().getAbsolutePath()) == 0;
            }
        } catch (Throwable ignore) {
            return false;
        }
    }

    public static java.util.List<String> builtInWarpEndpoints() {
        final ArrayList<String> list = new ArrayList<>(WARP_FALLBACK_ENDPOINTS.length + WARP_RETUNE_EXTRA_ENDPOINTS.length);
        for (String e : WARP_FALLBACK_ENDPOINTS) addUniqueEndpoint(list, e);
        for (String e : WARP_RETUNE_EXTRA_ENDPOINTS) addUniqueEndpoint(list, e);
        return java.util.Collections.unmodifiableList(list);
    }

    public static java.util.List<String> dynamicWarpEndpoints() {
        final ArrayList<String> list = new ArrayList<>();
        try {
            final String raw = prefs().getString(KEY_WARP_DYNAMIC_ENDPOINTS, "");
            if (raw != null && !raw.isEmpty()) {
                for (String token : raw.split(",")) {
                    String ep = token.trim();
                    if (isValidWarpEndpoint(ep)) {
                        addUniqueEndpoint(list, ep);
                    }
                }
            }
        } catch (Throwable ignore) {}
        return java.util.Collections.unmodifiableList(list);
    }

    public static long dynamicWarpFetchedAt() {
        try {
            return prefs().getLong(KEY_WARP_DYNAMIC_FETCHED_AT, 0L);
        } catch (Throwable ignore) {
            return 0L;
        }
    }

    private static boolean shouldRefreshDynamicWarpEndpoints(boolean force) {
        if (force) return true;
        final long now = System.currentTimeMillis();
        final long fetchedAt = dynamicWarpFetchedAt();
        final boolean hasCache = !dynamicWarpEndpoints().isEmpty();
        if (hasCache && fetchedAt > 0L && (now - fetchedAt) < WARP_DYNAMIC_TTL_MS) {
            return false;
        }
        final long attemptAt = prefs().getLong(KEY_WARP_DYNAMIC_ATTEMPT_AT, 0L);
        return attemptAt <= 0L || (now - attemptAt) >= WARP_DYNAMIC_FAIL_BACKOFF_MS;
    }

    public static void fetchDynamicWarpEndpointsAsync(boolean force, Callback cb) {
        WARP_PROBE_QUEUE.postRunnable(() -> {
            final String[] msgHolder = new String[1];
            final boolean ok = fetchDynamicWarpEndpointsSync(force, msgHolder);
            if (cb != null) {
                AndroidUtilities.runOnUIThread(() -> cb.run(ok, msgHolder[0]));
            }
        });
    }

    private static boolean fetchDynamicWarpEndpointsSync(boolean force, String[] msgOut) {
        synchronized (WARP_DYNAMIC_LOCK) {
            if (!shouldRefreshDynamicWarpEndpoints(force)) {
                if (msgOut != null) {
                    msgOut[0] = IosgramConfig.t("Кэш свежих эндпоинтов актуален", "Dynamic endpoint cache is fresh");
                }
                return !dynamicWarpEndpoints().isEmpty();
            }
            prefs().edit().putLong(KEY_WARP_DYNAMIC_ATTEMPT_AT, System.currentTimeMillis()).apply();
            String lastErr = "";
            for (String urlStr : WARP_DYNAMIC_SOURCES) {
                HttpURLConnection conn = null;
                try {
                    final URL url = new URL(urlStr);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(4500);
                    conn.setReadTimeout(6000);
                    conn.setInstanceFollowRedirects(true);
                    conn.setRequestProperty("User-Agent", "iOSgram/WARP-Endpoints");
                    if (urlStr.contains("api.github.com")) {
                        conn.setRequestProperty("Accept", "application/vnd.github.raw");
                    } else {
                        conn.setRequestProperty("Accept", "application/json");
                    }
                    final int code = conn.getResponseCode();
                    if (code < 200 || code >= 300) {
                        lastErr = "HTTP " + code;
                        continue;
                    }
                    final ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    final InputStream in = conn.getInputStream();
                    final byte[] buf = new byte[4096];
                    int total = 0;
                    int n;
                    while ((n = in.read(buf)) >= 0) {
                        total += n;
                        if (total > WARP_DYNAMIC_MAX_BYTES) {
                            throw new IOException("response too large");
                        }
                        bos.write(buf, 0, n);
                    }
                    try { in.close(); } catch (Throwable ignore) {}
                    final String body = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                    final ArrayList<String> parsed = parseDynamicWarpEndpointsJson(body);
                    if (parsed.isEmpty()) {
                        lastErr = "empty result";
                        continue;
                    }
                    prefs().edit()
                        .putString(KEY_WARP_DYNAMIC_ENDPOINTS, TextUtils.join(",", parsed))
                        .putLong(KEY_WARP_DYNAMIC_FETCHED_AT, System.currentTimeMillis())
                        .putString(KEY_WARP_DYNAMIC_SOURCE, url.getHost())
                        .apply();
                    IosgramWsProxyLog.recordEvent("WARP_DYN_FETCH_OK",
                        "count=" + parsed.size() + " src=" + url.getHost());
                    if (msgOut != null) {
                        msgOut[0] = IosgramConfig.t(
                            "Загружено свежих эндпоинтов: " + parsed.size() + " (" + url.getHost() + ")",
                            "Fetched " + parsed.size() + " fresh endpoints (" + url.getHost() + ")");
                    }
                    return true;
                } catch (Throwable t) {
                    lastErr = t.getClass().getSimpleName() + (t.getMessage() != null ? ": " + t.getMessage() : "");
                } finally {
                    if (conn != null) {
                        try { conn.disconnect(); } catch (Throwable ignore) {}
                    }
                }
            }
            IosgramWsProxyLog.recordEvent("WARP_DYN_FETCH_FAIL", "err=" + lastErr);
            if (msgOut != null) {
                msgOut[0] = IosgramConfig.t(
                    "Не удалось загрузить эндпоинты (" + lastErr + ")",
                    "Failed to fetch endpoints (" + lastErr + ")");
            }
            return false;
        }
    }

    private static ArrayList<String> parseDynamicWarpEndpointsJson(String jsonText) throws Exception {
        final ArrayList<String> out = new ArrayList<>();
        final JSONArray arr = new JSONArray(jsonText);
        // Schema from prolapser/warp-endpoints-collector result.json: [{"ip":"...","ports":[2408,...]}]
        // Also accepts plain string entries ["ip:port", ...].
        for (int i = 0; i < arr.length() && out.size() < WARP_DYNAMIC_MAX_ITEMS; i++) {
            final Object item = arr.opt(i);
            if (item instanceof String) {
                String ep = ((String) item).trim();
                if (isValidWarpEndpoint(ep)) {
                    addUniqueEndpoint(out, ep);
                }
                continue;
            }
            if (!(item instanceof JSONObject)) {
                continue;
            }
            final JSONObject obj = (JSONObject) item;
            final String ip = obj.optString("ip", "").trim();
            if (ip.isEmpty()) continue;
            final boolean isV6 = ip.indexOf(':') >= 0 && !ip.startsWith("[");
            final String host = isV6 ? ("[" + ip + "]") : ip;
            final JSONArray ports = obj.optJSONArray("ports");
            if (ports != null && ports.length() > 0) {
                for (int pi = 0; pi < ports.length() && out.size() < WARP_DYNAMIC_MAX_ITEMS; pi++) {
                    int port = ports.optInt(pi, 0);
                    if (port <= 0 || port > 65535) continue;
                    String ep = host + ":" + port;
                    if (isValidWarpEndpoint(ep)) {
                        addUniqueEndpoint(out, ep);
                    }
                }
            } else {
                int port = obj.optInt("port", 0);
                if (port > 0 && port <= 65535) {
                    String ep = host + ":" + port;
                    if (isValidWarpEndpoint(ep)) {
                        addUniqueEndpoint(out, ep);
                    }
                }
            }
        }
        return out;
    }

    public static String warpEndpointTag(String endpoint) {
        if (endpoint == null) return "";
        if (endpoint.startsWith("[")) {
            return "IPv6";
        }
        if (endpoint.startsWith("engage.")) {
            return "DNS";
        }
        int colon = endpoint.lastIndexOf(':');
        String portStr = colon > 0 ? endpoint.substring(colon + 1) : "";
        String prefix = endpoint.startsWith("8.") ? "8.x, " : "";
        switch (portStr) {
            case "7559":
                return prefix + IosgramConfig.t("обход DPI", "anti-DPI");
            case "4500":
                return prefix + "NAT-T";
            case "500":
                return prefix + "IKE";
            case "1701":
                return prefix + "L2TP";
            case "2408":
                return prefix + IosgramConfig.t("стандарт", "standard");
            default:
                return prefix + "UDP pool";
        }
    }

    public static boolean isWarpEndpointManual() {
        return "manual".equals(prefs().getString(KEY_WARP_ENDPOINT_MODE, "auto"))
            && !TextUtils.isEmpty(prefs().getString(KEY_WARP_MANUAL_ENDPOINT, ""));
    }

    public static String manualWarpEndpoint() {
        return prefs().getString(KEY_WARP_MANUAL_ENDPOINT, "");
    }

    public static boolean isValidWarpEndpoint(String raw) {
        if (raw == null) return false;
        String s = raw.trim();
        if (s.isEmpty() || s.contains(" ") || s.contains("\n") || s.contains("\r")) return false;
        String host;
        String portStr;
        if (s.startsWith("[")) {
            int close = s.indexOf(']');
            if (close <= 1 || close + 2 > s.length() || s.charAt(close + 1) != ':') return false;
            host = s.substring(1, close);
            portStr = s.substring(close + 2);
            if (!host.contains(":")) return false;
        } else {
            int firstColon = s.indexOf(':');
            int lastColon = s.lastIndexOf(':');
            if (firstColon <= 0 || firstColon != lastColon || lastColon + 1 >= s.length()) return false;
            host = s.substring(0, lastColon);
            portStr = s.substring(lastColon + 1);
            if (!isValidIpv4(host) && !host.matches("^[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
                return false;
            }
        }
        try {
            int p = Integer.parseInt(portStr);
            return p >= 1 && p <= 65535;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * Applies a user-chosen WARP endpoint (from the 40 built-in endpoints or custom host:port),
     * persists manual mode so auto-retune won't overwrite it silently, and probes reachability.
     */
    public static void selectManualWarpEndpoint(String rawEndpoint, Progress progress, Callback cb) {
        WARP_PROBE_QUEUE.postRunnable(() -> {
            String err = null;
            boolean ok = false;
            try {
                final String ep = rawEndpoint == null ? "" : rawEndpoint.trim();
                if (!isValidWarpEndpoint(ep)) {
                    throw new Exception(IosgramConfig.t(
                        "Неверный формат адреса (ожидается IP:порт или [IPv6]:порт)",
                        "Invalid endpoint format (expected IP:port or [IPv6]:port)"));
                }
                if (!ensureLoaded()) {
                    throw new Exception(IosgramConfig.t("Ядро прокси не загрузилось", "Proxy core failed to load"));
                }
                final File target = warpConfigFile();
                if (!target.exists() || target.length() == 0) {
                    throw new Exception(IosgramConfig.t("Сначала создайте или вставьте профиль WARP", "Create or paste a WARP profile first"));
                }
                final String original = new String(readAll(target), StandardCharsets.UTF_8);
                final String updated = replaceEndpoint(original, ep);
                final File staging = new File(target.getParentFile(), "iosgram_warp.manual.conf");
                write(staging, updated);
                int validRc;
                JSONObject probe = null;
                try {
                    synchronized (WARP_NATIVE_LOCK) {
                        validRc = nativeValidateWarp(staging.getAbsolutePath());
                    }
                    if (validRc != 0) {
                        throw new Exception(IosgramConfig.t("Профиль не прошёл проверку с этим адресом", "Profile validation failed with this endpoint"));
                    }
                    write(target, updated);
                    resetWarpIfStoppedLocked();
                    prefs().edit()
                        .putString(KEY_WARP_ENDPOINT_MODE, "manual")
                        .putString(KEY_WARP_MANUAL_ENDPOINT, ep)
                        .putString("warp_endpoint", ep)
                        .apply();
                    stage(progress, IosgramConfig.t("Проверка " + ep + "…", "Checking " + ep + "…"));
                    synchronized (WARP_NATIVE_LOCK) {
                        probe = new JSONObject(nativeProbeWarp(target.getAbsolutePath(), WARP_PROBE_TARGET, 7500));
                    }
                } finally {
                    staging.delete();
                }
                final boolean probeOk = probe != null && probe.optBoolean("ok");
                final int rttMs = probe != null ? probe.optInt("rtt_ms", 0) : 0;
                final String colo = probe != null ? probe.optString("colo", "").trim().toUpperCase(Locale.US) : "";
                final boolean vpnActive = IosgramVpnProxyGuard.isVpnActive();
                SharedPreferences.Editor ed = prefs().edit().putBoolean("warp_verified", probeOk && !vpnActive);
                if (probeOk && !colo.isEmpty()) {
                    ed.putString(KEY_WARP_COLO, colo);
                } else if (!probeOk) {
                    ed.remove(KEY_WARP_COLO);
                }
                ed.apply();
                ok = true;
                if (probeOk) {
                    if (!vpnActive) {
                        recordWarpLastGood(ep, warpObfMode(), warpMtu(), colo);
                    }
                    final String coloTail = colo.isEmpty() ? "" : (" (" + colo + ")");
                    final String rttTail = rttMs > 0 ? (", " + rttMs + IosgramConfig.t(" мс", " ms")) : "";
                    err = IosgramConfig.t("Выбран " + ep + coloTail + rttTail, "Selected " + ep + coloTail + rttTail);
                } else {
                    final String code = probe != null ? probe.optString("code", "no_handshake") : "no_handshake";
                    err = IosgramConfig.t(
                        "Сохранён " + ep + " (ответа теста нет: " + code + ")",
                        "Saved " + ep + " (probe did not respond: " + code + ")");
                }
            } catch (Throwable e) {
                FileLog.e(e);
                err = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            final boolean fok = ok;
            final String ferr = err;
            AndroidUtilities.runOnUIThread(() -> {
                if (cb != null) cb.run(fok, ferr);
            });
        });
    }

    public static void selectAutoWarpEndpoint(Progress progress, Callback cb) {
        prefs().edit()
            .putString(KEY_WARP_ENDPOINT_MODE, "auto")
            .remove(KEY_WARP_MANUAL_ENDPOINT)
            .putBoolean(KEY_WARP_IMPORTED_LOCKED, false)
            .apply();
        retuneWarpProfile(false, progress, cb);
    }

    private static void resetWarpIfStoppedLocked() {
        if (!running && loaded) {
            synchronized (WARP_NATIVE_LOCK) {
                try {
                    nativeResetWarp();
                } catch (Throwable ignore) {
                }
                sLastWarpConfigureRc = -1;
            }
        }
    }

    public static void clearPromotedWarpSafe() {
        if (!loaded) return;
        try {
            nativeClearPromotedWarp();
        } catch (Throwable ignore) {
        }
    }

    public static void onNetworkChangedForWarp() {
        clearWarpStalledEndpoints();
        clearPromotedWarpSafe();
        try {
            prefs().edit().remove(KEY_WARP_COLO).apply();
        } catch (Throwable ignore) {
        }
    }

    public static boolean wasLastRotateProbeOk() {
        return sLastRotateProbeOk;
    }

    public static boolean isWarpImportedLocked() {
        return prefs().getBoolean("warp_imported", false)
            && prefs().getBoolean(KEY_WARP_IMPORTED_LOCKED, false);
    }

    public static String warpColo() {
        return prefs().getString(KEY_WARP_COLO, "");
    }

    public static JSONObject warpDiagJson() {
        if (!loaded || !running || !hasWarpProfile()) {
            return null;
        }
        try {
            String raw = nativeWarpDiag();
            if (!TextUtils.isEmpty(raw)) {
                return new JSONObject(raw);
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    private static String validateWarpDetailLocked(String confPath) {
        try {
            String raw = nativeValidateWarpDetail(confPath);
            if (!TextUtils.isEmpty(raw)) {
                JSONObject obj = new JSONObject(raw);
                if (obj.optBoolean("ok")) {
                    return null;
                }
                String err = obj.optString("error", "").trim();
                return err.isEmpty() ? "config_invalid" : err;
            }
        } catch (Throwable ignore) {
        }
        return nativeValidateWarp(confPath) == 0 ? null : "config_invalid";
    }

    /**
     * Probing a single candidate against DC2 + Cloudflare colo check + reuse + DC4 inside ONE live
     * awgWarpDialer (which is promoted for reuse on success so start() keeps the same UDP srcPort / ECMP colo).
     */
    private static JSONObject probeWarpConfirmedLocked(String confPath, int firstTimeoutMs, int confirmTimeoutMs) throws Exception {
        final int fastMs = Math.max(2500, Math.min(firstTimeoutMs, 6000));
        final int totalMs = Math.max(fastMs + 4500, firstTimeoutMs + confirmTimeoutMs);
        org.json.JSONArray arr = new org.json.JSONArray();
        arr.put(confPath);
        synchronized (WARP_NATIVE_LOCK) {
            return new JSONObject(nativeProbeWarpBatch(arr.toString(), WARP_PROBE_TARGET, WARP_PROBE_TARGET_CONFIRM, fastMs, totalMs, 1));
        }
    }

    /**
     * Probes up to 5–8 candidate config texts concurrently inside Go (each in an isolated gVisor netstack).
     * The first verified live dialer is promoted in native memory for instant adoption by start().
     */
    private static JSONObject probeWarpBatchLocked(File dir, ArrayList<String> candidateConfs, int fastTimeoutMs, int totalTimeoutMs, boolean confirmDc4, boolean requireReuse) {
        final int n = candidateConfs == null ? 0 : candidateConfs.size();
        if (n == 0) {
            JSONObject empty = new JSONObject();
            try { empty.put("ok", false); empty.put("index", -1); empty.put("code", "empty_batch"); } catch (Throwable ignore) {}
            return empty;
        }
        final ArrayList<File> files = new ArrayList<>(n);
        final ArrayList<Integer> origIdx = new ArrayList<>(n);
        final org.json.JSONArray pathsJson = new org.json.JSONArray();
        try {
            for (int i = 0; i < n; i++) {
                File f = new File(dir, "iosgram_warp.b" + i + ".conf");
                write(f, candidateConfs.get(i));
                files.add(f);
                final int vrc;
                synchronized (WARP_NATIVE_LOCK) {
                    vrc = nativeValidateWarp(f.getAbsolutePath());
                }
                if (vrc == 0) {
                    pathsJson.put(f.getAbsolutePath());
                    origIdx.add(i);
                }
            }
            if (pathsJson.length() == 0) {
                JSONObject inv = new JSONObject();
                inv.put("ok", false);
                inv.put("index", -1);
                inv.put("code", "config_invalid");
                return inv;
            }
            final String confirmTarget = confirmDc4 ? WARP_PROBE_TARGET_CONFIRM : "";
            final String raw;
            synchronized (WARP_NATIVE_LOCK) {
                raw = nativeProbeWarpBatch(pathsJson.toString(), WARP_PROBE_TARGET, confirmTarget, fastTimeoutMs, totalTimeoutMs, requireReuse ? 1 : 0);
            }
            JSONObject res = new JSONObject(raw);
            int mapped = res.optInt("index", -1);
            if (mapped >= 0 && mapped < origIdx.size()) {
                res.put("index", origIdx.get(mapped));
            } else {
                res.put("index", -1);
            }
            if (origIdx.size() != n) {
                org.json.JSONArray rawCodes = res.optJSONArray("codes");
                String[] aligned = new String[n];
                java.util.Arrays.fill(aligned, "config_invalid");
                for (int j = 0; j < origIdx.size(); j++) {
                    String c = (rawCodes != null && j < rawCodes.length()) ? rawCodes.optString(j, "connect_failed") : "connect_failed";
                    aligned[origIdx.get(j)] = c;
                }
                org.json.JSONArray alignedArr = new org.json.JSONArray();
                for (String c : aligned) alignedArr.put(c);
                res.put("codes", alignedArr);
            }
            return res;
        } catch (Throwable e) {
            FileLog.e(e);
            JSONObject err = new JSONObject();
            try { err.put("ok", false); err.put("index", -1); err.put("code", "batch_probe_error"); } catch (Throwable ignore) {}
            return err;
        } finally {
            for (File f : files) {
                try { f.delete(); } catch (Throwable ignore) {}
            }
        }
    }

    public static final int DEFAULT_WARP_MTU = 1280;
    public static final int[] WARP_MTU_PRESETS = {1280, 1200, 1160, 1120, 1024};

    public static String currentWarpEndpoint() {
        try {
            File f = warpConfigFile();
            if (f.exists() && f.length() > 0) {
                String text = new String(readAll(f), StandardCharsets.UTF_8);
                Matcher m = Pattern.compile("(?m)^\\s*Endpoint\\s*=\\s*(\\S+)\\s*$").matcher(text);
                if (m.find()) {
                    return m.group(1).trim();
                }
            }
        } catch (Throwable ignore) {
        }
        return prefs().getString("warp_endpoint", "");
    }

    public static int warpMtu() {
        try {
            File f = warpConfigFile();
            if (f.exists() && f.length() > 0) {
                String text = new String(readAll(f), StandardCharsets.UTF_8);
                Matcher m = Pattern.compile("(?im)^\\s*MTU\\s*=\\s*(\\d+)\\s*$").matcher(text);
                if (m.find()) {
                    int parsed = Integer.parseInt(m.group(1));
                    if (parsed >= 576 && parsed <= 1500) {
                        return parsed;
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        int saved = prefs().getInt("warp_mtu", DEFAULT_WARP_MTU);
        return (saved >= 576 && saved <= 1500) ? saved : DEFAULT_WARP_MTU;
    }

    public static boolean setWarpMtu(int mtu) {
        int clamped = Math.max(576, Math.min(1500, mtu));
        prefs().edit().putInt("warp_mtu", clamped).putBoolean(KEY_WARP_MTU_MANUAL, true).apply();
        clearPromotedWarpSafe();
        try {
            File f = warpConfigFile();
            if (f.exists() && f.length() > 0) {
                String text = new String(readAll(f), StandardCharsets.UTF_8);
                String updated = replaceOrInsertMtu(text, clamped);
                if (!updated.equals(text)) {
                    write(f, updated);
                }
                resetWarpIfStoppedLocked();
            }
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    public static boolean isWarpCurrentlyActiveBackend() {
        if (!running || !hasWarpProfile()) {
            return false;
        }
        String st = stats();
        if (TextUtils.isEmpty(st)) {
            return false;
        }
        return st.contains("actual_backend=awg_warp") || st.contains("selected_backend=awg_warp");
    }

    /**
     * Returns true when WARP is actively uploading bytes (>= 4 KB) with zero downstream bytes
     * delivered to Telegram — typical signature of PMTU/UDP blackhole on :2408 where a tiny
     * 178-byte req_pq_multi probe still passes even though real MTProto flows stall.
     */
    public static boolean isWarpDownlinkStalled() {
        if (!running || !hasWarpProfile()) {
            return false;
        }
        String m = mode();
        boolean warpMode = MODE_WARP.equals(m) || MODE_WARP_FIRST.equals(m) || isWarpCurrentlyActiveBackend();
        if (!warpMode) {
            return false;
        }
        String st = stats();
        if (TextUtils.isEmpty(st)) {
            return false;
        }
        long up = parseStatLong(st, "bytes_up");
        long down = parseStatLong(st, "bytes_down");
        if (up < 0) {
            up = parseStatLong(st, "up");
        }
        if (down < 0) {
            down = parseStatLong(st, "down");
        }
        if (up >= 1536L && down == 0L) {
            return true;
        }
        if (st.contains("mtproto_duplex_verified=false") && up >= 1024L && down == 0L) {
            return true;
        }
        return IosgramWsProxyWatchdog.restartCount >= 2 && down == 0L && up > 0L;
    }

    public static void markWarpUnverified() {
        try {
            if (hasWarpProfile() && prefs().getBoolean("warp_verified", false)) {
                prefs().edit().putBoolean("warp_verified", false).apply();
            }
        } catch (Throwable ignore) {
        }
    }

    public static void markWarpDuplexHealthy() {
        try {
            if (!hasWarpProfile()) return;
            final boolean vpn = IosgramVpnProxyGuard.isVpnActive();
            if (!vpn && !prefs().getBoolean("warp_verified", false)) {
                prefs().edit().putBoolean("warp_verified", true).apply();
            }
            final String ep = currentWarpEndpoint();
            if (!TextUtils.isEmpty(ep)) {
                synchronized (STALLED_WARP_ENDPOINTS) {
                    STALLED_WARP_ENDPOINTS.remove(ep.toLowerCase(Locale.US));
                }
                final String pfx = subnetPrefixOf(ep);
                if (!pfx.isEmpty()) {
                    synchronized (WARP_SUBNET_FAILS) {
                        WARP_SUBNET_FAILS.remove(pfx);
                    }
                }
                if (!vpn && !prefs().getBoolean("warp_imported", false)) {
                    recordWarpLastGood(ep, warpObfActiveKey(), warpMtu(), warpColo());
                }
            }
        } catch (Throwable ignore) {
        }
    }

    public static void clearWarpStalledEndpoints() {
        synchronized (STALLED_WARP_ENDPOINTS) {
            STALLED_WARP_ENDPOINTS.clear();
        }
        synchronized (WARP_SUBNET_FAILS) {
            WARP_SUBNET_FAILS.clear();
        }
    }

    private static String subnetPrefixOf(String ep) {
        if (TextUtils.isEmpty(ep)) return "";
        String s = ep.trim();
        if (s.startsWith("[")) return "";
        int colon = s.lastIndexOf(':');
        if (colon > 0) s = s.substring(0, colon);
        int d1 = s.indexOf('.');
        int d2 = d1 > 0 ? s.indexOf('.', d1 + 1) : -1;
        int d3 = d2 > 0 ? s.indexOf('.', d2 + 1) : -1;
        return d3 > 0 ? s.substring(0, d3 + 1) : "";
    }

    private static void recordWarpSubnetFail(String ep) {
        final String pfx = subnetPrefixOf(ep);
        if (pfx.isEmpty()) return;
        synchronized (WARP_SUBNET_FAILS) {
            Integer cur = WARP_SUBNET_FAILS.get(pfx);
            int next = (cur == null ? 0 : cur) + 1;
            WARP_SUBNET_FAILS.put(pfx, Math.min(next, 20));
        }
    }

    private static int getWarpSubnetFails(String pfx) {
        if (TextUtils.isEmpty(pfx)) return 0;
        synchronized (WARP_SUBNET_FAILS) {
            Integer cur = WARP_SUBNET_FAILS.get(pfx);
            return cur == null ? 0 : cur;
        }
    }

    private static String warpNetBucket() {
        try {
            return ApplicationLoader.isConnectedToWiFi() ? "wifi" : "cell";
        } catch (Throwable ignore) {
            return "any";
        }
    }

    private static String warpObfActiveKey() {
        String mode = warpObfMode();
        if (!WARP_OBF_AUTO.equals(mode)) return mode;
        String active = prefs().getString(KEY_WARP_OBF_ACTIVE, "");
        if (TextUtils.isEmpty(active)) return "";
        String low = active.toLowerCase(Locale.US);
        if (low.contains("2.0")) return WARP_OBF_AWG20;
        if (low.contains("dns")) return WARP_OBF_AWG31_DNS;
        if (low.contains("stun")) return WARP_OBF_AWG31_STUN;
        if (low.contains("quic")) return WARP_OBF_AWG31_QUIC;
        if (low.contains("dtls")) return WARP_OBF_AWG31_DTLS;
        if (low.contains("sip")) return WARP_OBF_AWG31_SIP;
        if (low.contains("junk")) return WARP_OBF_JUNK_ONLY;
        return "";
    }

    private static final class WarpLastGood {
        final String ep;
        final String obfKey;
        final int mtu;
        final String colo;
        final String net;

        WarpLastGood(String ep, String obfKey, int mtu, String colo, String net) {
            this.ep = ep;
            this.obfKey = obfKey == null ? "" : obfKey;
            this.mtu = mtu;
            this.colo = colo == null ? "" : colo;
            this.net = net == null ? "" : net;
        }
    }

    private static ArrayList<WarpLastGood> loadWarpLastGood(boolean currentNetOnly) {
        ArrayList<WarpLastGood> out = new ArrayList<>();
        try {
            String raw = prefs().getString(KEY_WARP_LAST_GOOD, "");
            if (TextUtils.isEmpty(raw)) return out;
            org.json.JSONArray arr = new org.json.JSONArray(raw);
            String bucket = warpNetBucket();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String ep = o.optString("ep", "").trim();
                if (!isValidWarpEndpoint(ep)) continue;
                String net = o.optString("net", "");
                if (currentNetOnly && !TextUtils.isEmpty(net) && !bucket.equals(net)) continue;
                out.add(new WarpLastGood(ep, o.optString("obf", ""), o.optInt("mtu", DEFAULT_WARP_MTU), o.optString("colo", ""), net));
            }
        } catch (Throwable ignore) {
        }
        return out;
    }

    private static void recordWarpLastGood(String ep, String obfKey, int mtu, String colo) {
        if (!isValidWarpEndpoint(ep)) return;
        try {
            String bucket = warpNetBucket();
            ArrayList<WarpLastGood> existing = loadWarpLastGood(false);
            org.json.JSONArray next = new org.json.JSONArray();
            JSONObject first = new JSONObject();
            first.put("ep", ep.trim());
            first.put("obf", obfKey == null ? "" : obfKey);
            first.put("mtu", mtu > 0 ? mtu : DEFAULT_WARP_MTU);
            first.put("colo", colo == null ? "" : colo.trim().toUpperCase(Locale.US));
            first.put("net", bucket);
            next.put(first);
            for (WarpLastGood g : existing) {
                if (next.length() >= WARP_LAST_GOOD_MAX) break;
                if (g.ep.equalsIgnoreCase(ep.trim()) && bucket.equals(g.net)) continue;
                JSONObject o = new JSONObject();
                o.put("ep", g.ep);
                o.put("obf", g.obfKey);
                o.put("mtu", g.mtu);
                o.put("colo", g.colo);
                o.put("net", g.net);
                next.put(o);
            }
            prefs().edit().putString(KEY_WARP_LAST_GOOD, next.toString()).apply();
        } catch (Throwable ignore) {
        }
    }

    private static void markWarpEndpointStalled(String ep) {
        if (TextUtils.isEmpty(ep)) return;
        final long now = SystemClock.elapsedRealtime();
        synchronized (STALLED_WARP_ENDPOINTS) {
            STALLED_WARP_ENDPOINTS.put(ep.trim().toLowerCase(Locale.US), now);
        }
    }

    private static boolean isWarpEndpointRecentlyStalled(String ep) {
        if (TextUtils.isEmpty(ep)) return false;
        final long now = SystemClock.elapsedRealtime();
        final String key = ep.trim().toLowerCase(Locale.US);
        synchronized (STALLED_WARP_ENDPOINTS) {
            Long ts = STALLED_WARP_ENDPOINTS.get(key);
            if (ts == null) return false;
            if (now - ts >= WARP_STALL_TTL_MS) {
                STALLED_WARP_ENDPOINTS.remove(key);
                return false;
            }
            return true;
        }
    }

    private static void pruneStalledWarpEndpointsIfExhausted(ArrayList<String> pool) {
        if (pool == null || pool.isEmpty()) return;
        final long now = SystemClock.elapsedRealtime();
        synchronized (STALLED_WARP_ENDPOINTS) {
            java.util.Iterator<java.util.Map.Entry<String, Long>> it = STALLED_WARP_ENDPOINTS.entrySet().iterator();
            while (it.hasNext()) {
                if (now - it.next().getValue() >= WARP_STALL_TTL_MS) {
                    it.remove();
                }
            }
            int fresh = 0;
            for (String ep : pool) {
                if (!STALLED_WARP_ENDPOINTS.containsKey(ep.toLowerCase(Locale.US))) {
                    fresh++;
                }
            }
            if (fresh < 2) {
                STALLED_WARP_ENDPOINTS.clear();
            }
        }
    }

    public static String warpObfMode() {
        String v = prefs().getString(KEY_WARP_OBF_MODE, WARP_OBF_AUTO);
        for (String m : WARP_OBF_MODES) {
            if (m.equals(v)) return v;
        }
        return WARP_OBF_AUTO;
    }

    public static String warpObfActiveLabel() {
        String active = prefs().getString(KEY_WARP_OBF_ACTIVE, "");
        if (!TextUtils.isEmpty(active)) return active;
        try {
            File f = warpConfigFile();
            if (f.exists() && f.length() > 0) {
                String txt = new String(readAll(f), StandardCharsets.UTF_8);
                if (hasCustomAwgServerOptions(txt)) {
                    return IosgramConfig.t("свой профиль", "custom profile");
                }
                if (txt.contains("ContentPaddingAddition")) {
                    return "AWG 3.1";
                }
                if (isLegacyStaticWarpConf(txt)) {
                    return "AWG 1.5 (legacy)";
                }
            }
        } catch (Throwable ignore) {
        }
        return "AWG 3.1";
    }

    public static String warpObfModeTitle(String mode) {
        if (mode == null) mode = WARP_OBF_AUTO;
        switch (mode) {
            case WARP_OBF_AWG31_STUN:
                return IosgramConfig.t("AWG 3.1, STUN (рекомендуется)", "AWG 3.1, STUN (recommended)");
            case WARP_OBF_AWG31_SIP:
                return "AWG 3.1, SIP (I1 + I2)";
            case WARP_OBF_AWG31_DNS:
                return "AWG 3.1, DNS";
            case WARP_OBF_AWG31_DTLS:
                return "AWG 3.1, DTLS 1.2 (SNI)";
            case WARP_OBF_AWG31_QUIC:
                return "AWG 3.1, QUIC v1 (1200 B)";
            case WARP_OBF_AWG20:
                return IosgramConfig.t("AWG 2.0 (без padding)", "AWG 2.0 (no padding)");
            case WARP_OBF_JUNK_ONLY:
                return IosgramConfig.t("Без CPS (только junk)", "No CPS (junk only)");
            default:
                return IosgramConfig.t("Авто (AWG 3.1 + ротация CPS)", "Auto (AWG 3.1 + CPS rotation)");
        }
    }

    public static String warpObfSummary() {
        String m = warpObfMode();
        if (WARP_OBF_AUTO.equals(m)) {
            String active = warpObfActiveLabel();
            if (TextUtils.isEmpty(active) || active.length() > 16) {
                return IosgramConfig.t("Авто", "Auto");
            }
            return IosgramConfig.t("Авто, ", "Auto, ") + active.replace("AWG ", "");
        }
        switch (m) {
            case WARP_OBF_AWG31_STUN: return "AWG 3.1, STUN";
            case WARP_OBF_AWG31_SIP: return "AWG 3.1, SIP";
            case WARP_OBF_AWG31_DNS: return "AWG 3.1, DNS";
            case WARP_OBF_AWG31_DTLS: return "AWG 3.1, DTLS";
            case WARP_OBF_AWG31_QUIC: return "AWG 3.1, QUIC";
            case WARP_OBF_AWG20: return "AWG 2.0";
            case WARP_OBF_JUNK_ONLY: return IosgramConfig.t("Только junk", "Junk only");
            default: return IosgramConfig.t("Авто", "Auto");
        }
    }

    public static void setWarpObfMode(String mode, Callback cb) {
        WARP_PROBE_QUEUE.postRunnable(() -> {
            boolean ok = false;
            String msg = null;
            try {
                String normalized = WARP_OBF_AUTO;
                for (String m : WARP_OBF_MODES) {
                    if (m.equals(mode)) {
                        normalized = m;
                        break;
                    }
                }
                prefs().edit().putString(KEY_WARP_OBF_MODE, normalized).apply();
                File target = warpConfigFile();
                if (target.exists() && target.length() > 0) {
                    String original = new String(readAll(target), StandardCharsets.UTF_8);
                    boolean imported = prefs().getBoolean("warp_imported", false);
                    if (imported && hasCustomAwgServerOptions(original)) {
                        ok = false;
                        msg = IosgramConfig.t(
                            "Импортированный профиль использует серверные S/H или HeaderProtectionKey — маскировка не изменена",
                            "Imported profile uses server-side S/H or HeaderProtectionKey — obfuscation kept as-is");
                    } else if (!ensureLoaded()) {
                        ok = false;
                        msg = IosgramConfig.t("Ядро прокси не загрузилось", "Proxy core failed to load");
                    } else {
                        java.util.Random rnd = new SecureRandom();
                        WarpObfSpec spec = buildWarpObfSpecForMode(normalized, warpMtu(), 0, rnd);
                        String updated = replaceWarpObfuscation(original, spec);
                        File staging = new File(target.getParentFile(), "iosgram_warp.obf.conf");
                        write(staging, updated);
                        int vrc;
                        try {
                            synchronized (WARP_NATIVE_LOCK) {
                                vrc = nativeValidateWarp(staging.getAbsolutePath());
                            }
                        } finally {
                            staging.delete();
                        }
                        if (vrc != 0) {
                            ok = false;
                            msg = IosgramConfig.t("Ядро отклонило новые параметры маскировки", "Core rejected the new obfuscation parameters");
                        } else {
                            write(target, updated);
                            clearPromotedWarpSafe();
                            resetWarpIfStoppedLocked();
                            prefs().edit()
                                .putString(KEY_WARP_OBF_ACTIVE, spec.label)
                                .putBoolean(KEY_WARP_IMPORTED_LOCKED, false)
                                .remove("warp_verified")
                                .remove(KEY_WARP_COLO)
                                .apply();
                            ok = true;
                            msg = IosgramConfig.t("Применено: ", "Applied: ") + spec.label;
                        }
                    }
                } else {
                    ok = true;
                    msg = warpObfModeTitle(normalized);
                }
            } catch (Throwable e) {
                FileLog.e(e);
                msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            final boolean fok = ok;
            final String fmsg = msg;
            AndroidUtilities.runOnUIThread(() -> {
                if (cb != null) cb.run(fok, fmsg);
            });
        });
    }

    private static long parseStatLong(String s, String key) {
        if (s == null || key == null) return -1L;
        String needle = key + "=";
        int start = 0;
        while (start < s.length()) {
            int idx = s.indexOf(needle, start);
            if (idx < 0) return -1L;
            if (idx > 0) {
                char prev = s.charAt(idx - 1);
                if (Character.isLetterOrDigit(prev) || prev == '_') {
                    start = idx + needle.length();
                    continue;
                }
            }
            int p = idx + needle.length();
            int e = p;
            while (e < s.length() && s.charAt(e) >= '0' && s.charAt(e) <= '9') {
                e++;
            }
            if (e == p) return -1L;
            try {
                return Long.parseLong(s.substring(p, e));
            } catch (Throwable ignore) {
                return -1L;
            }
        }
        return -1L;
    }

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

    private static native int nativeClearPromotedWarp();

    private static native void nativeSetWorkerSocks5(String str);

    private static native int nativeConfigureWarp(String str, int i, int i2, int i3);

    private static native String nativeKeyPair();

    private static native String nativeMtStatus();

    private static native String nativeProbeWarp(String str, String str2, long j);

    private static native String nativeProbeWarpBatch(String str, String str2, String str3, long j, long j2, int i);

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

    private static native String nativeValidateWarpDetail(String str);

    private static native String nativeWarpDiag();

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
        String s = prefs().getString("worker_transport", "chunk_relay");
        if ("legacy_websocket".equals(s)) {
            return "legacy_websocket";
        }
        // Upstream Regstar2 WorkerTransport default (no fake auto downgrade)
        return "chunk_relay";
    }

    public static String workerTransportTitle(String s) {
        if ("legacy_websocket".equals(s)) {
            return "WebSocket (/apiws)";
        }
        return "Chunk Relay (HTTPS)";
    }

    public static boolean cfNoTls() {
        return prefs().getBoolean("cf_no_tls", true);
    }

    public static boolean workerUseByeDpi() {
        return prefs().getBoolean("worker_use_byedpi", true);
    }

    /** Immediately updates Go's @worker_socks5 target (and resets sticky direct fallback) when ByeDPI restarts/pauses. */
    public static void notifyByeDpiPortChanged(int port) {
        if (!loaded) {
            return;
        }
        final String addr = (port > 0 && workerUseByeDpi() && !IosgramDpiBypass.isProbeMode())
            ? ("127.0.0.1:" + port) : "";
        try {
            nativeSetWorkerSocks5(addr);
        } catch (Throwable ignore) {
        }
    }

    public static String workerEdgeIp() {
        String s = prefs().getString("worker_edge_ip", "");
        return s == null ? "" : s.trim();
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
                PROXY_CTRL_QUEUE.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda10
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
            PROXY_CTRL_QUEUE.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda17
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
                return IosgramConfig.t("Только WARP (AmneziaWG)", "WARP only (AmneziaWG)");
            case "warp_first":
                return IosgramConfig.t("Сначала WARP, затем запасные", "WARP first, then fallbacks");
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
        boolean awgReady = hasWarpProfile() && (sLastWarpConfigureRc == 0 || MODE_WARP.equals(strMode));
        ArrayList<String> workers = parseHostList(workerDomain());
        boolean workerReady = !workers.isEmpty();
        boolean wifi = isCurrentNetworkWifi();

        String legacyMode = (MODE_WARP.equals(strMode) || MODE_WARP_FIRST.equals(strMode)) ? MODE_AUTO : strMode;
        tokens.add("@connection_mode=" + legacyMode);
        tokens.add("@cfproxy=" + ((!MODE_DIRECT_ONLY.equals(strMode) && !MODE_WARP.equals(strMode) && !MODE_WORKER_ONLY.equals(strMode)) ? 1 : 0));
        tokens.add("@cfproxy_priority=" + ((MODE_CF_FIRST.equals(strMode) || MODE_AUTO.equals(strMode)) ? 1 : 0));
        tokens.add("@cfproxy_only=" + (MODE_CF_ONLY.equals(strMode) ? 1 : 0));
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
                // Exact upstream Regstar2/telegram-wsp ROUTE_AWG: strict awg_warp only, never silently substitute Cloudflare
                order.add("awg_warp");
                allowFallback = false;
                break;
            case "warp_first":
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
                // Strict cf_worker_ws only, never silently substitute Cloudflare
                order.add("worker_ws");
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
            // Exact decoded Flowseal/tg-ws-proxy cfproxy-domains.txt rotation pool (.co.uk, matching Regstar2 DecodeFlowsealCFDomain)
            tokens.add("@cf_cached_domains=" + FLOWSEAL_CF_CACHED_DOMAINS);
        }

        String socksToken = "";
        if (workerReady && allowWorker && workerUseByeDpi() && !IosgramDpiBypass.isProbeMode()) {
            try {
                int dpiPort = IosgramDpiBypass.ensureByeDpiPort();
                if (dpiPort > 0) {
                    socksToken = "127.0.0.1:" + dpiPort;
                }
            } catch (Throwable ignore) {
            }
        }
        tokens.add("@worker_socks5=" + socksToken);
        tokens.add("@worker_edge_ip=" + workerEdgeIp());
        if (workerReady) {
            String wTrans = workerTransport();
            tokens.add("@worker_enabled=" + (allowWorker ? 1 : 0));
            tokens.add("@worker_transport=" + wTrans);
            tokens.add("@worker_domain=" + workers.get(0));
            // Match upstream Regstar2: enable multi-worker failover ONLY when multiple distinct domains exist,
            // and include explicit 3rd field :<transport> so parseWorkerFailoverCandidates preserves legacy_websocket.
            if (workers.size() > 1) {
                tokens.add("@worker_failover_enabled=1");
                tokens.add("@worker_failover_max_attempts=" + workers.size());
                ArrayList<String> encoded = new ArrayList<>();
                for (int i = 0; i < workers.size(); i++) {
                    encoded.add("w" + (i + 1) + ":" + workers.get(i) + ":" + wTrans);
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
        ensureFreezerWatchdog();
        if (enabled()) {
            if (turnedOffInTelegram()) {
                prefs().edit().putBoolean("enabled", false).apply();
            } else {
                PROXY_CTRL_QUEUE.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda13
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
        ensureFreezerWatchdog();
        PROXY_CTRL_QUEUE.postRunnable(() -> {
            final File wfForSig = warpConfigFile();
            final String sig = mode() + "|" + mtFrontend() + "|" + port() + "|" + poolSize()
                + "|" + workerTransport() + "|" + cfNoTls() + "|" + workerDomain().trim() + "|" + cfDomains().trim()
                + "|" + workerUseByeDpi() + "|" + workerEdgeIp() + "|" + isCurrentNetworkWifi()
                + "|" + currentWarpEndpoint() + "|" + isWarpEndpointManual() + "|" + warpMtu()
                + "|" + warpObfMode()
                + "|" + (wfForSig.exists() ? (wfForSig.lastModified() + ":" + wfForSig.length()) : "0");
            final long nowElapsed = android.os.SystemClock.elapsedRealtime();
            // Deduplicate redundant back-to-back starts (e.g. autoStart + VPN guard + UI toggle)
            if (running && sig.equals(lastStartSignature)) {
                final long age = nowElapsed - lastStartOkElapsedMs;
                if (cb == null && age < 3500L) {
                    return;
                }
                if (cb != null && age < 1500L) {
                    AndroidUtilities.runOnUIThread(() -> cb.run(true, null));
                    return;
                }
            }
            String err = null;
            boolean ok = false;
            IosgramWsProxyLog.beginInitWindow("start mode=" + mode()
                + " frontend=" + (mtFrontend() ? "mtproto" : "socks5")
                + " port=" + port() + " pool=" + poolSize()
                + " worker_transport=" + workerTransport()
                + " cf_no_tls=" + cfNoTls()
                + " warp_ep=" + currentWarpEndpoint());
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
                    // Always reset AWG/WARP runtime before reconfiguring: upstream awg_warp_route_runtime.go
                    // skips reloading when ConfigPath matches the previous file, which kept stale profiles
                    // and dead UDP sockets alive across restarts, profile edits, and Wi-Fi/mobile switches.
                    synchronized (WARP_NATIVE_LOCK) {
                        try {
                            nativeResetWarp();
                        } catch (Throwable ignoreReset) {
                        }
                        sLastWarpConfigureRc = -1;
                        sLastWarpConfigureEndpoint = "";
                    }

                    final int port = port();
                    fixStrayTestBackends(); // #79
                    final String curMode = mode();
                    final boolean strictWarp = MODE_WARP.equals(curMode);
                    final boolean strictWorker = MODE_WORKER_ONLY.equals(curMode);
                    final boolean mt = mtFrontend();
                    final boolean hasWarp = hasWarpProfile();
                    final boolean hasWorker = !parseHostList(workerDomain()).isEmpty();

                    if (strictWarp && !hasWarp) {
                        err = IosgramConfig.t("Сначала создайте или вставьте профиль WARP ниже", "Create or paste a WARP profile below first");
                        IosgramWsProxyLog.recordError("start.warp_missing", err);
                    } else if (strictWarp && !mt) {
                        err = IosgramConfig.t("Маршрут WARP работает только с типом MTProto", "WARP route works only with MTProto type");
                        IosgramWsProxyLog.recordError("start.warp_socks5", err);
                    } else if (strictWorker && !hasWorker) {
                        err = IosgramConfig.t("Сначала укажите адрес CF Worker ниже", "Set a CF Worker address below first");
                        IosgramWsProxyLog.recordError("start.worker_missing", err);
                    } else {
                        final boolean warpInChain = hasWarp
                            && mt
                            && !MODE_DIRECT_ONLY.equals(curMode)
                            && !MODE_CF_ONLY.equals(curMode)
                            && !MODE_WORKER_ONLY.equals(curMode);
                        boolean warpConfigFailedStrict = false;
                        if (warpInChain) {
                            final File warpFile = warpConfigFile();
                            final String warpPath = warpFile.getAbsolutePath();
                            final boolean warpImported = prefs().getBoolean("warp_imported", false);
                            // One-time silent upgrade of legacy static icloud.com I1 profiles (commonly hashed by DPI)
                            // to a WARP-safe AWG 3.1 profile with dynamic CPS obfuscation.
                            String rawWarpConf = null;
                            try {
                                if (warpFile.exists() && warpFile.length() > 0) {
                                    rawWarpConf = new String(readAll(warpFile), StandardCharsets.UTF_8);
                                }
                            } catch (Throwable ignore) {
                            }
                            if (!warpImported && rawWarpConf != null && isLegacyStaticWarpConf(rawWarpConf)
                                    && !hasCustomAwgServerOptions(rawWarpConf) && WARP_OBF_AUTO.equals(warpObfMode())) {
                                try {
                                    WarpObfSpec upgradedSpec = buildWarpObfSpecForMode(WARP_OBF_AUTO, warpMtu(), 0, new SecureRandom());
                                    String upgradedConf = replaceWarpObfuscation(rawWarpConf, upgradedSpec);
                                    File staging = new File(warpFile.getParentFile(), "iosgram_warp.upgrade.conf");
                                    write(staging, upgradedConf);
                                    int upRc;
                                    try {
                                        synchronized (WARP_NATIVE_LOCK) {
                                            upRc = nativeValidateWarp(staging.getAbsolutePath());
                                        }
                                    } finally {
                                        staging.delete();
                                    }
                                    if (upRc == 0) {
                                        write(warpFile, upgradedConf);
                                        rawWarpConf = upgradedConf;
                                        prefs().edit().putString(KEY_WARP_OBF_ACTIVE, upgradedSpec.label).apply();
                                        IosgramWsProxyLog.noteIfRecording("WARP_UPGRADE_AWG31", "upgraded legacy static I1 -> " + upgradedSpec.label);
                                    }
                                } catch (Throwable ignore) {
                                }
                            }
                            String ep = currentWarpEndpoint();
                            sLastWarpConfigureEndpoint = ep;
                            final int validRc;
                            synchronized (WARP_NATIVE_LOCK) {
                                validRc = nativeValidateWarp(warpPath);
                            }
                            if (validRc != 0) {
                                sLastWarpConfigureRc = validRc;
                                IosgramWsProxyLog.recordError("start.warp_validate", "ValidateAWGWarpConfig rc=" + validRc + " endpoint=" + ep);
                                if (strictWarp) {
                                    err = IosgramConfig.t("Профиль WARP не прошёл проверку — пересоздайте или вставьте .conf",
                                        "WARP profile validation failed — recreate or paste .conf");
                                    warpConfigFailedStrict = true;
                                }
                            } else {
                                final int preferred = (strictWarp || MODE_WARP_FIRST.equals(curMode)) ? 1 : 0;
                                final int warpFallback = strictWarp ? 0 : 1;
                                int cfgRc;
                                synchronized (WARP_NATIVE_LOCK) {
                                    cfgRc = nativeConfigureWarp(warpPath, 1, preferred, warpFallback);
                                }
                                // If ConfigureAWGWarp failed (e.g. ISP DNS timeout on engage.cloudflareclient.com),
                                // retry with up to 2 direct IPv4 WARP endpoints when not manually pinned or custom server.
                                if (cfgRc != 0 && rawWarpConf != null && !isWarpEndpointManual()
                                        && !(warpImported && hasCustomAwgServerOptions(rawWarpConf))) {
                                    ArrayList<String> fbEps = buildDiversifiedWarpEndpoints(ep, new SecureRandom(), false);
                                    int tried = 0;
                                    for (String candEp : fbEps) {
                                        if (tried >= 2) break;
                                        if (candEp.startsWith("engage.") || candEp.startsWith("[") || candEp.equalsIgnoreCase(ep)) continue;
                                        tried++;
                                        try {
                                            String patched = replaceEndpoint(rawWarpConf, candEp);
                                            File staging = new File(warpFile.getParentFile(), "iosgram_warp.fb.conf");
                                            write(staging, patched);
                                            int fbValid;
                                            try {
                                                synchronized (WARP_NATIVE_LOCK) {
                                                    fbValid = nativeValidateWarp(staging.getAbsolutePath());
                                                }
                                            } finally {
                                                staging.delete();
                                            }
                                            if (fbValid != 0) continue;
                                            write(warpFile, patched);
                                            int retryRc;
                                            synchronized (WARP_NATIVE_LOCK) {
                                                try { nativeResetWarp(); } catch (Throwable ignore) {}
                                                retryRc = nativeConfigureWarp(warpPath, 1, preferred, warpFallback);
                                            }
                                            if (retryRc == 0) {
                                                IosgramWsProxyLog.noteIfRecording("WARP_INIT_FALLBACK",
                                                    "ConfigureAWGWarp rc=" + cfgRc + " on " + ep + " -> switched to " + candEp);
                                                ep = candEp;
                                                rawWarpConf = patched;
                                                sLastWarpConfigureEndpoint = ep;
                                                cfgRc = 0;
                                                prefs().edit().putString("warp_endpoint", ep).putBoolean("warp_verified", false).apply();
                                                break;
                                            }
                                        } catch (Throwable ignore) {
                                        }
                                    }
                                    if (cfgRc != 0) {
                                        try { write(warpFile, rawWarpConf); } catch (Throwable ignore) {}
                                    }
                                }
                                sLastWarpConfigureRc = cfgRc;
                                if (cfgRc != 0) {
                                    synchronized (WARP_NATIVE_LOCK) {
                                        try { nativeResetWarp(); } catch (Throwable ignore) {}
                                    }
                                    IosgramWsProxyLog.recordError("start.warp_configure", "ConfigureAWGWarp rc=" + cfgRc + " endpoint=" + ep);
                                    if (strictWarp) {
                                        err = IosgramConfig.t("Ядро WARP не смогло инициализировать профиль (endpoint " + ep + ") — проверьте DNS или подберите endpoint",
                                            "WARP core failed to initialize profile (endpoint " + ep + ") — check DNS or retune endpoint");
                                        warpConfigFailedStrict = true;
                                    }
                                } else {
                                    IosgramWsProxyLog.noteIfRecording("WARP_INIT", "ok endpoint=" + ep + " obf=" + warpObfActiveLabel() + " preferred=" + preferred + " fallback=" + warpFallback);
                                }
                            }
                        }
                        if (!warpConfigFailedStrict) {
                            nativeSetPoolSize(poolSize());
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
                            } else {
                                synchronized (WARP_NATIVE_LOCK) {
                                    try { nativeResetWarp(); } catch (Throwable ignore) {}
                                }
                                if (r == -1) {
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
                        }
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
        PROXY_CTRL_QUEUE.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda5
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
                synchronized (WARP_NATIVE_LOCK) {
                    nativeResetWarp();
                    sLastWarpConfigureRc = -1;
                }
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
                final org.telegram.tlgen.TLGen_User self = org.telegram.messenger.UserConfig.getInstance(a).getCurrentUser();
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
            if (hasWarpProfile() && (MODE_WARP.equals(mode()) || MODE_WARP_FIRST.equals(mode()) || okCount == 0)) {
                final String ep = currentWarpEndpoint();
                final String wInfo = "WARP: endpoint=" + (TextUtils.isEmpty(ep) ? "none" : ep)
                    + ", valid=" + (isWarpConfigValid() ? "✓" : "✗")
                    + ", init_rc=" + sLastWarpConfigureRc;
                sum.append(wInfo).append('\n');
                rep.append(wInfo).append('\n');
                if (okCount == 0 && (MODE_WARP.equals(mode()) || MODE_WARP_FIRST.equals(mode()))) {
                    try {
                        final JSONObject wp;
                        synchronized (WARP_NATIVE_LOCK) {
                            wp = new JSONObject(nativeProbeWarp(warpConfigFile().getAbsolutePath(), WARP_PROBE_TARGET, 10000));
                        }
                        final String pLine = "WARP probe: " + (wp.optBoolean("ok") ? "✓ " : "✗ ")
                            + wp.optString("code", wp.optString("error", "unknown"));
                        sum.append(pLine).append('\n');
                        rep.append(pLine).append('\n');
                        IosgramWsProxyLog.noteIfRecording("WARP_PROBE", pLine);
                    } catch (Throwable ignore) {
                    }
                }
            }
            final ArrayList<String> diagWorkers = parseHostList(workerDomain());
            if (!diagWorkers.isEmpty() && (MODE_WORKER_ONLY.equals(mode()) || MODE_WORKER_FIRST.equals(mode()) || okCount == 0)) {
                final WorkerProbeResult wr = probeWorker(diagWorkers.get(0));
                final String wLine = "CF Worker: " + wr.shortSummary();
                sum.append(wLine).append('\n');
                rep.append(wr.detailedReport()).append('\n');
                IosgramWsProxyLog.noteIfRecording("WORKER_PROBE", wr.detailedReport().replace('\n', ' '));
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
        ensureFreezerWatchdog();
        if (!enabled() || turnedOffInTelegram()) {
            return;
        }
        PROXY_CTRL_QUEUE.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxy$$ExternalSyntheticLambda6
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

    private static Socket openSocks5RawSocket(int socksPort, String targetHost, int targetPort, int timeoutMs) throws IOException {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress("127.0.0.1", socksPort), Math.min(timeoutMs, 3000));
            s.setSoTimeout(timeoutMs);
            OutputStream out = s.getOutputStream();
            InputStream in = s.getInputStream();
            out.write(new byte[]{0x05, 0x01, 0x00});
            out.flush();
            byte[] auth = new byte[2];
            readFullyBytes(in, auth, 0, 2);
            if (auth[0] != 0x05 || auth[1] != 0x00) {
                throw new IOException("socks5 auth rejected");
            }
            byte[] ipv4 = parseIpv4Bytes(targetHost);
            ByteArrayOutputStream req = new ByteArrayOutputStream(32);
            req.write(0x05);
            req.write(0x01);
            req.write(0x00);
            if (ipv4 != null) {
                req.write(0x01);
                req.write(ipv4);
            } else {
                byte[] hb = targetHost.getBytes(StandardCharsets.US_ASCII);
                if (hb.length == 0 || hb.length > 255) {
                    throw new IOException("socks5 bad hostname");
                }
                req.write(0x03);
                req.write(hb.length);
                req.write(hb);
            }
            req.write((targetPort >> 8) & 0xFF);
            req.write(targetPort & 0xFF);
            out.write(req.toByteArray());
            out.flush();
            byte[] hdr = new byte[4];
            readFullyBytes(in, hdr, 0, 4);
            if (hdr[0] != 0x05 || hdr[1] != 0x00) {
                throw new IOException("socks5_rep_" + (hdr[1] & 0xFF));
            }
            int skip;
            if (hdr[3] == 0x01) {
                skip = 6;
            } else if (hdr[3] == 0x04) {
                skip = 18;
            } else if (hdr[3] == 0x03) {
                int len = in.read();
                if (len < 0) throw new EOFException("socks5 eof");
                skip = len + 2;
            } else {
                throw new IOException("socks5 bad atyp");
            }
            if (skip > 0) {
                byte[] buf = new byte[skip];
                readFullyBytes(in, buf, 0, skip);
            }
            return s;
        } catch (IOException e) {
            try { s.close(); } catch (Throwable ignore) {}
            throw e;
        }
    }

    private static void readFullyBytes(InputStream in, byte[] buf, int off, int len) throws IOException {
        int got = 0;
        while (got < len) {
            int n = in.read(buf, off + got, len - got);
            if (n < 0) throw new EOFException("eof");
            got += n;
        }
    }

    public static boolean isValidIpv4(String s) {
        return parseIpv4Bytes(s) != null;
    }

    private static byte[] parseIpv4Bytes(String s) {
        if (s == null) return null;
        String[] parts = s.trim().split("\\.");
        if (parts.length != 4) return null;
        byte[] out = new byte[4];
        for (int i = 0; i < 4; i++) {
            if (parts[i].isEmpty() || parts[i].length() > 3) return null;
            int v = 0;
            for (int j = 0; j < parts[i].length(); j++) {
                char c = parts[i].charAt(j);
                if (c < '0' || c > '9') return null;
                v = v * 10 + (c - '0');
            }
            if (v > 255) return null;
            out[i] = (byte) v;
        }
        return out;
    }

    private static SSLSocket openVerifiedTlsSocket(String connectHost, String sniHost, int port, int socksPort, int timeoutMs) throws IOException {
        Socket raw = null;
        SSLSocket tls = null;
        try {
            if (socksPort > 0) {
                raw = openSocks5RawSocket(socksPort, connectHost, port, timeoutMs);
            } else {
                raw = new Socket();
                raw.connect(new InetSocketAddress(connectHost, port), timeoutMs);
                raw.setSoTimeout(timeoutMs);
            }
            SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
            tls = (SSLSocket) factory.createSocket(raw, sniHost, port, true);
            tls.setSoTimeout(timeoutMs);
            SSLParameters params = tls.getSSLParameters();
            if (Build.VERSION.SDK_INT >= 24) {
                params.setServerNames(Collections.singletonList(new SNIHostName(sniHost)));
            }
            params.setEndpointIdentificationAlgorithm("HTTPS");
            tls.setSSLParameters(params);
            tls.startHandshake();
            return tls;
        } catch (IOException e) {
            if (tls != null) {
                try { tls.close(); } catch (Throwable ignore) {}
            } else if (raw != null) {
                try { raw.close(); } catch (Throwable ignore) {}
            }
            throw e;
        }
    }

    private static boolean checkBootstrapWorkerHealth(String host) {
        int dpiPort = 0;
        if (!IosgramDpiBypass.isProbeMode()) {
            try {
                dpiPort = IosgramDpiBypass.ensureByeDpiPort();
            } catch (Throwable ignore) {
            }
        }
        int[] ports = dpiPort > 0 ? new int[]{dpiPort, 0} : new int[]{0};
        for (int sp : ports) {
            SSLSocket tls = null;
            try {
                tls = openVerifiedTlsSocket(host, host, 443, sp, 4000);
                String req = "GET /warp-bootstrap/health HTTP/1.1\r\n"
                    + "Host: " + host + "\r\n"
                    + "User-Agent: okhttp/3.12.1\r\n"
                    + "Accept: application/json\r\n"
                    + "Connection: close\r\n\r\n";
                OutputStream out = tls.getOutputStream();
                out.write(req.getBytes(StandardCharsets.US_ASCII));
                out.flush();
                String body = readHttpJsonResponse(tls.getInputStream());
                JSONObject obj = new JSONObject(body);
                if ("warp-bootstrap".equals(obj.optString("service"))
                    && "warp-bootstrap-v1".equals(obj.optString("revision"))) {
                    return true;
                }
            } catch (Throwable ignore) {
            } finally {
                if (tls != null) {
                    try { tls.close(); } catch (Throwable ignore) {}
                }
            }
        }
        return false;
    }

    private static String httpsViaBootstrapWorker(String host, String method, String path, String jsonBody, String bearer) throws Exception {
        int dpiPort = 0;
        if (!IosgramDpiBypass.isProbeMode()) {
            try {
                dpiPort = IosgramDpiBypass.ensureByeDpiPort();
            } catch (Throwable ignore) {
            }
        }
        int[] ports = dpiPort > 0 ? new int[]{dpiPort, 0} : new int[]{0};
        Exception lastErr = null;
        for (int sp : ports) {
            SSLSocket tls = null;
            try {
                tls = openVerifiedTlsSocket(host, host, 443, sp, 8000);
                tls.setSoTimeout(15000);
                byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
                StringBuilder sb = new StringBuilder();
                sb.append(method).append(" /warp-bootstrap").append(path).append(" HTTP/1.1\r\n");
                sb.append("Host: ").append(host).append("\r\n");
                sb.append("User-Agent: okhttp/3.12.1\r\n");
                sb.append("CF-Client-Version: a-6.11-2223\r\n");
                sb.append("Accept: application/json\r\n");
                sb.append("Content-Type: application/json; charset=UTF-8\r\n");
                if (bearer != null) {
                    sb.append("Authorization: Bearer ").append(bearer).append("\r\n");
                }
                sb.append("Content-Length: ").append(bytes.length).append("\r\nConnection: close\r\n\r\n");
                OutputStream out = tls.getOutputStream();
                out.write(sb.toString().getBytes(StandardCharsets.US_ASCII));
                out.write(bytes);
                out.flush();
                return readHttpJsonResponse(tls.getInputStream());
            } catch (Exception e) {
                lastErr = e;
            } finally {
                if (tls != null) {
                    try { tls.close(); } catch (Throwable ignore) {}
                }
            }
        }
        throw lastErr != null ? lastErr : new IOException("bootstrap_worker_unreachable");
    }

    private static String readHttpJsonResponse(InputStream in) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        do {
            int n = in.read(buf);
            if (n <= 0) break;
            baos.write(buf, 0, n);
        } while (baos.size() <= 524288);
        byte[] all = baos.toByteArray();
        int sep = -1;
        for (int i = 0; i <= all.length - 4; i++) {
            if (all[i] == 13 && all[i + 1] == 10 && all[i + 2] == 13 && all[i + 3] == 10) {
                sep = i;
                break;
            }
        }
        if (sep < 0) throw new Exception("bad response");
        String hdr = new String(all, 0, sep, StandardCharsets.ISO_8859_1);
        int bodyStart = sep + 4;
        byte[] bodyBytes = hdr.toLowerCase(Locale.ROOT).contains("transfer-encoding: chunked")
            ? dechunkBytes(all, bodyStart)
            : Arrays.copyOfRange(all, bodyStart, all.length);
        String bodyStr = new String(bodyBytes, StandardCharsets.UTF_8);
        String[] statusParts = hdr.split("\r\n")[0].split(" ");
        int statusCode = statusParts.length > 1 ? Utilities.parseInt(statusParts[1]).intValue() : 0;
        if (statusCode < 200 || statusCode >= 300) {
            throw new Exception("WARP API " + statusCode);
        }
        return bodyStr;
    }

    private static String readBoundedStream(InputStream in, int maxBytes) throws IOException {
        if (in == null) return "";
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int total = 0;
            while (total < maxBytes) {
                int n = in.read(buf, 0, Math.min(buf.length, maxBytes - total));
                if (n <= 0) break;
                baos.write(buf, 0, n);
                total += n;
            }
            return new String(baos.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            try { in.close(); } catch (Throwable ignore) {}
        }
    }

    private static ArrayList<int[]> buildWarpTransportCandidates(String seedMaterial) {
        // Exact upstream Regstar2 AwgWarpTransportCandidates.forProvisioning (6 presets + 3 seeded samples)
        ArrayList<int[]> out = new ArrayList<>();
        out.add(new int[]{6, 10, 50, 1});
        out.add(new int[]{6, 10, 50, 0});
        out.add(new int[]{4, 10, 40, 1});
        out.add(new int[]{5, 20, 70, 1});
        out.add(new int[]{6, 30, 110, 1});
        out.add(new int[]{4, 40, 70, 0});
        long hash = 1469598103934665603L;
        if (seedMaterial != null) {
            for (int i = 0; i < seedMaterial.length(); i++) {
                hash = (hash ^ seedMaterial.charAt(i)) * 1099511628211L;
            }
        }
        java.util.Random rnd = new java.util.Random(hash);
        for (int i = 0; i < 3; i++) {
            int jc = 4 + rnd.nextInt(3);
            int jmin = 10 + rnd.nextInt(41);
            int span = 20 + rnd.nextInt(81);
            int jmax = Math.min(150, jmin + span);
            int i1 = rnd.nextBoolean() ? 1 : 0;
            boolean dup = false;
            for (int[] e : out) {
                if (e[0] == jc && e[1] == jmin && e[2] == jmax && e[3] == i1) {
                    dup = true;
                    break;
                }
            }
            if (!dup) out.add(new int[]{jc, jmin, jmax, i1});
        }
        return out;
    }

    private static void addUniqueEndpoint(ArrayList<String> list, String ep) {
        if (ep == null) return;
        String trimmed = ep.trim();
        if (trimmed.isEmpty() || trimmed.endsWith(":0")) return;
        for (String existing : list) {
            if (existing.equalsIgnoreCase(trimmed)) return;
        }
        list.add(trimmed);
    }

    public static void createWarpProfile(Progress progress, Callback cb) {
        WARP_PROBE_QUEUE.postRunnable(() -> {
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

                // 1. Register Consumer WARP: direct first, then Regstar2 built-in bootstrap Workers (as in TgWsProxyController.java)
                stage(progress, IosgramConfig.t("Регистрация в Cloudflare WARP…", "Registering with Cloudflare WARP…"));
                final String regBody = new JSONObject().put("key", pub).toString();
                String regJson = null;
                String usedBootstrapWorker = null;
                Exception directErr = null;
                try {
                    regJson = https("POST", WARP_REG, regBody, null);
                } catch (Exception e) {
                    directErr = e;
                    IosgramWsProxyLog.noteIfRecording("WARP_REG", "direct failed: " + e.getMessage());
                }
                if (regJson == null) {
                    for (int i = 0; i < BUILT_IN_AWG_WORKERS.length; i++) {
                        final String bw = BUILT_IN_AWG_WORKERS[i];
                        stage(progress, IosgramConfig.t("Регистрация через шлюз " + (i + 1) + "/3…", "Registering via gateway " + (i + 1) + "/3…"));
                        if (!checkBootstrapWorkerHealth(bw)) continue;
                        try {
                            regJson = httpsViaBootstrapWorker(bw, "POST", WARP_REG, regBody, null);
                            usedBootstrapWorker = bw;
                            IosgramWsProxyLog.noteIfRecording("WARP_REG", "registered via built-in bootstrap worker #" + (i + 1));
                            break;
                        } catch (Exception be) {
                            IosgramWsProxyLog.noteIfRecording("WARP_REG", "bootstrap worker #" + (i + 1) + " failed: " + be.getMessage());
                        }
                    }
                }
                if (regJson == null) {
                    throw directErr != null ? directErr : new Exception("registration_failed");
                }

                final JSONObject reg = new JSONObject(regJson);
                final String id = reg.optString("id", "").trim();
                final String token = reg.optString("token", "").trim();
                if (TextUtils.isEmpty(id) || TextUtils.isEmpty(token)) {
                    throw new Exception("registration_response_incomplete");
                }

                // 2. Mandatory activation (PATCH warp_enabled=true), matching upstream Regstar2/telegram-wsp
                stage(progress, IosgramConfig.t("Активация WARP…", "Activating WARP…"));
                final String actPath = WARP_REG + "/" + id;
                final String actBody = new JSONObject().put("warp_enabled", true).toString();
                boolean activated = false;
                try {
                    if (usedBootstrapWorker != null) {
                        httpsViaBootstrapWorker(usedBootstrapWorker, "PATCH", actPath, actBody, token);
                    } else {
                        https("PATCH", actPath, actBody, token);
                    }
                    activated = true;
                } catch (Exception ae) {
                    IosgramWsProxyLog.noteIfRecording("WARP_ACT", "primary activation failed: " + ae.getMessage());
                }
                if (!activated) {
                    for (String bw : BUILT_IN_AWG_WORKERS) {
                        if (bw.equals(usedBootstrapWorker)) continue;
                        if (!checkBootstrapWorkerHealth(bw)) continue;
                        try {
                            httpsViaBootstrapWorker(bw, "PATCH", actPath, actBody, token);
                            activated = true;
                            break;
                        } catch (Exception ignore) {
                        }
                    }
                }
                if (!activated && usedBootstrapWorker != null) {
                    try {
                        https("PATCH", actPath, actBody, token);
                        activated = true;
                    } catch (Exception ignoreDirect) {
                    }
                }
                if (!activated) {
                    throw new Exception(IosgramConfig.t(
                        "Не удалось активировать профиль WARP (activation_failed). Попробуйте с VPN.",
                        "Failed to activate WARP profile (activation_failed). Try with a VPN."));
                }

                final JSONObject config = reg.getJSONObject("config");
                final JSONObject addresses = config.getJSONObject("interface").getJSONObject("addresses");
                final JSONObject peer = config.getJSONArray("peers").getJSONObject(0);
                final String v4 = addresses.optString("v4", "").trim();
                final String v6 = addresses.optString("v6", "").trim();
                final String peerKey = peer.getString("public_key").trim();
                final JSONObject ep = peer.getJSONObject("endpoint");
                String regHost = ep.optString("host", "").trim();
                String regV4 = ep.optString("v4", "").trim();

                // 3. Diversified endpoint order: [manual] -> fallback IPs -> fresh randomized /24 IPs -> provider endpoint (engage.* last)
                stage(progress, IosgramConfig.t("Подбор параметров…", "Tuning…"));
                final boolean pinnedManual = isWarpEndpointManual();
                final String pinnedEp = pinnedManual ? manualWarpEndpoint() : "";
                final ArrayList<String> endpoints = new ArrayList<>();
                if (pinnedManual && isValidWarpEndpoint(pinnedEp)) {
                    addUniqueEndpoint(endpoints, pinnedEp);
                }
                for (String e : WARP_FALLBACK_ENDPOINTS) {
                    addUniqueEndpoint(endpoints, e);
                }
                for (String e : buildDiversifiedWarpEndpoints("", new SecureRandom(), false)) {
                    if (endpoints.size() >= 12) break;
                    if (!e.startsWith("engage.") && !e.startsWith("162.159.192.1:")) {
                        addUniqueEndpoint(endpoints, e);
                    }
                }
                if (!TextUtils.isEmpty(regV4)) {
                    int colon = regV4.lastIndexOf(':');
                    String ip = colon > 0 ? regV4.substring(0, colon) : regV4;
                    if (ip.matches("\\d+\\.\\d+\\.\\d+\\.\\d+")) {
                        addUniqueEndpoint(endpoints, ip + ":2408");
                    }
                }
                addUniqueEndpoint(endpoints, regHost);

                // 4. Bounded 16-attempt autotune (3 waves matching AwgWarpTuneCandidates.forProvisioning)
                final ArrayList<int[]> transports = buildWarpTransportCandidates(pub);
                final ArrayList<String> candEp = new ArrayList<>();
                final ArrayList<int[]> candTr = new ArrayList<>();
                final java.util.HashSet<String> seen = new java.util.HashSet<>();
                final int maxAttempts = 16;
                // Wave 1: all endpoints with baseline warpscout-default (6/10/50 + I1)
                for (String e : endpoints) {
                    if (candEp.size() >= maxAttempts) break;
                    int[] tr = transports.get(0);
                    String k = e.toLowerCase(Locale.US) + "|" + Arrays.toString(tr);
                    if (seen.add(k)) { candEp.add(e); candTr.add(tr); }
                }
                // Wave 2: primary endpoint with remaining transports
                for (int t = 1; t < transports.size() && candEp.size() < maxAttempts; t++) {
                    String e = endpoints.get(0);
                    int[] tr = transports.get(t);
                    String k = e.toLowerCase(Locale.US) + "|" + Arrays.toString(tr);
                    if (seen.add(k)) { candEp.add(e); candTr.add(tr); }
                }
                // Wave 3: alternate endpoints combined with remaining transports
                int offset = 0;
                while (candEp.size() < maxAttempts && endpoints.size() > 1 && transports.size() > 1) {
                    boolean added = false;
                    for (int ei = 1; ei < endpoints.size() && candEp.size() < maxAttempts; ei++) {
                        int ti = 1 + ((offset + ei - 1) % (transports.size() - 1));
                        String e = endpoints.get(ei);
                        int[] tr = transports.get(ti);
                        String k = e.toLowerCase(Locale.US) + "|" + Arrays.toString(tr);
                        if (seen.add(k)) { candEp.add(e); candTr.add(tr); added = true; }
                    }
                    if (!added) break;
                    offset++;
                }

                final File target = warpConfigFile();
                final java.util.Random obfRnd = new SecureRandom();
                final String obfMode = warpObfMode();
                final int curMtu = warpMtu();
                final boolean vpnActive = IosgramVpnProxyGuard.isVpnActive();
                String lastCode = "autotune_candidates_exhausted";
                final int batchSize = 4;
                for (int startIdx = 0; startIdx < candEp.size() && !ok; startIdx += batchSize) {
                    final int endIdx = Math.min(candEp.size(), startIdx + batchSize);
                    stage(progress, IosgramConfig.t(
                        "Проверка " + (startIdx + 1) + "–" + endIdx + "/" + candEp.size() + "…",
                        "Checking " + (startIdx + 1) + "–" + endIdx + "/" + candEp.size() + "…"));
                    final ArrayList<String> batchConfs = new ArrayList<>(endIdx - startIdx);
                    final ArrayList<WarpObfSpec> batchSpecs = new ArrayList<>(endIdx - startIdx);
                    final ArrayList<String> batchEps = new ArrayList<>(endIdx - startIdx);
                    for (int i = startIdx; i < endIdx; i++) {
                        WarpObfSpec spec = buildWarpObfSpecForMode(obfMode, curMtu, i, obfRnd);
                        String text = replaceWarpObfuscation(serialize(priv, v4, v6, peerKey, candEp.get(i), candTr.get(i)), spec);
                        batchConfs.add(text);
                        batchSpecs.add(spec);
                        batchEps.add(candEp.get(i));
                    }
                    final JSONObject probe = probeWarpBatchLocked(target.getParentFile(), batchConfs, 3600, 10500, true, true);
                    final int win = probe.optInt("index", -1);
                    if (probe.optBoolean("ok") && win >= 0 && win < batchEps.size()) {
                        final String winEp = batchEps.get(win);
                        final String winText = batchConfs.get(win);
                        final WarpObfSpec winSpec = batchSpecs.get(win);
                        final String colo = probe.optString("colo", "").trim().toUpperCase(Locale.US);
                        final String chosenEp = (pinnedManual && isValidWarpEndpoint(pinnedEp)) ? pinnedEp : winEp;
                        final String savedText = chosenEp.equals(winEp) ? winText : replaceEndpoint(winText, chosenEp);
                        write(target, savedText);
                        resetWarpIfStoppedLocked();
                        clearWarpStalledEndpoints();
                        SharedPreferences.Editor ed = prefs().edit()
                            .putString("warp_endpoint", chosenEp)
                            .putString(KEY_WARP_OBF_ACTIVE, winSpec.label)
                            .putLong("warp_created", System.currentTimeMillis())
                            .putBoolean("warp_imported", false)
                            .putBoolean(KEY_WARP_IMPORTED_LOCKED, false)
                            .putBoolean("warp_verified", chosenEp.equals(winEp) && !vpnActive);
                        if (!colo.isEmpty()) ed.putString(KEY_WARP_COLO, colo);
                        ed.apply();
                        if (chosenEp.equals(winEp) && !vpnActive) {
                            recordWarpLastGood(chosenEp, winSpec.modeKey, curMtu, colo);
                        }
                        ok = true;
                        break;
                    }
                    String batchCode = probe.optString("code", "");
                    if (!TextUtils.isEmpty(batchCode) && warpProbeCodeRank(batchCode) >= warpProbeCodeRank(lastCode)) {
                        lastCode = batchCode;
                    }
                }
                if (!ok) {
                    // Save activated profile with pinned manual endpoint or primary fallback
                    // so user can run «Проверить и автоподобрать» later without re-registering (e.g. after disabling VPN).
                    final String savedEp = (pinnedManual && isValidWarpEndpoint(pinnedEp)) ? pinnedEp : WARP_FALLBACK_ENDPOINTS[0];
                    final WarpObfSpec fallbackSpec = buildWarpObfSpecForMode(obfMode, curMtu, 0, obfRnd);
                    write(target, replaceWarpObfuscation(serialize(priv, v4, v6, peerKey, savedEp, transports.get(0)), fallbackSpec));
                    resetWarpIfStoppedLocked();
                    prefs().edit()
                        .putString("warp_endpoint", savedEp)
                        .putString(KEY_WARP_OBF_ACTIVE, fallbackSpec.label)
                        .putLong("warp_created", System.currentTimeMillis())
                        .putBoolean("warp_imported", false)
                        .putBoolean(KEY_WARP_IMPORTED_LOCKED, false)
                        .putBoolean("warp_verified", false)
                        .apply();
                    err = IosgramConfig.t(
                        "Профиль активирован и сохранён (" + savedEp + "), но тест Telegram не прошёл.\n\n"
                            + describeWarpProbeCode(lastCode) + " (" + lastCode + ")\n\n"
                            + "Выключите VPN (если он мешает) и нажмите «Проверить и автоподобрать».",
                        "Profile activated & saved (" + savedEp + "), but Telegram check failed.\n\n"
                            + describeWarpProbeCode(lastCode) + " (" + lastCode + ")\n\n"
                            + "Turn off VPN (if interfering) and tap «Check & Auto-Tune».");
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

    /**
     * Checks the current saved WARP/AWG profile against Telegram MTProto and, if unreachable,
     * searches upstream Regstar2 + public Cloudflare WARP endpoints and junk presets without re-registering.
     */
    public static void retuneWarpProfile(Progress progress, Callback cb) {
        retuneWarpProfile(false, progress, cb);
    }

    public static void retuneWarpProfile(boolean forceSwitch, Progress progress, Callback cb) {
        WARP_PROBE_QUEUE.postRunnable(() -> {
            final boolean prevProbing = sProbing;
            sProbing = true;
            String err = null;
            boolean ok = false;
            try {
                if (!ensureLoaded()) {
                    throw new Exception(IosgramConfig.t("ядро прокси не загрузилось", "proxy core failed to load"));
                }
                final File target = warpConfigFile();
                if (!target.exists() || target.length() == 0) {
                    throw new Exception(IosgramConfig.t("Сначала создайте или вставьте профиль WARP", "Create or paste a WARP profile first"));
                }
                final String original = new String(readAll(target), StandardCharsets.UTF_8);
                final String currentEp = currentWarpEndpoint();
                final boolean vpnActive = IosgramVpnProxyGuard.isVpnActive();
                final boolean stalled = isWarpDownlinkStalled();
                final boolean skipCurrent = forceSwitch || stalled;
                final String obfModeStart = warpObfMode();
                IosgramWsProxyLog.recordEvent("WARP_RETUNE_START",
                    "ep=" + currentEp + " obf=" + obfModeStart + " mtu=" + warpMtu()
                        + " force=" + forceSwitch + " stalled=" + stalled + " vpn=" + vpnActive);
                final int curMtu = warpMtu();
                final boolean manualMtu = prefs().getBoolean(KEY_WARP_MTU_MANUAL, false);
                // On downlink stall (bytes_up > 0, bytes_down = 0), step down 1280 -> 1200 to clear home Wi-Fi PPPoE/TSPU PMTU drops.
                final int targetMtu = (stalled && curMtu >= 1280) ? 1200 : curMtu;
                final boolean loweredMtu = targetMtu != curMtu;
                String curProbeCode = "";

                // 1. Test current profile as-is unless user asked to rotate or live downlink is stalled
                // (a tiny 178-byte req_pq_multi probe can still succeed on a :2408 endpoint that blackholes full MTProto responses).
                if (!skipCurrent) {
                    stage(progress, IosgramConfig.t("Проверка текущего (" + currentEp + ")…", "Checking current (" + currentEp + ")…"));
                    final int curValidRc;
                    synchronized (WARP_NATIVE_LOCK) {
                        curValidRc = nativeValidateWarp(target.getAbsolutePath());
                    }
                    if (curValidRc == 0) {
                        final JSONObject curProbe = probeWarpConfirmedLocked(target.getAbsolutePath(), 5000, 6000);
                        curProbeCode = curProbe.optString("code", "");
                        if (curProbe.optBoolean("ok")) {
                            final String colo = curProbe.optString("colo", "").trim().toUpperCase(Locale.US);
                            final int rttMs = curProbe.optInt("rtt_ms", 0);
                            resetWarpIfStoppedLocked();
                            SharedPreferences.Editor ed = prefs().edit()
                                .putString("warp_endpoint", currentEp)
                                .putBoolean("warp_verified", !vpnActive);
                            if (!colo.isEmpty()) ed.putString(KEY_WARP_COLO, colo);
                            ed.apply();
                            if (!vpnActive) {
                                recordWarpLastGood(currentEp, warpObfActiveKey(), curMtu, colo);
                            }
                            ok = true;
                            final String coloTail = colo.isEmpty() ? "" : (", " + colo);
                            final String rttTail = rttMs > 0 ? (", " + rttMs + IosgramConfig.t(" мс", " ms")) : "";
                            err = vpnActive
                                ? IosgramConfig.t("Доступно через активный VPN (" + currentEp + coloTail + "). Выключите VPN и проверьте снова, чтобы подобрать рабочий endpoint оператора.",
                                    "Reachable via active VPN (" + currentEp + coloTail + "). Turn off VPN and re-check to verify your ISP endpoint.")
                                : IosgramConfig.t("WARP работает (" + currentEp + coloTail + rttTail + ")", "WARP works (" + currentEp + coloTail + rttTail + ")");
                        }
                    }
                } else if (stalled) {
                    stage(progress, IosgramConfig.t(
                        "Нет входящих на " + currentEp + " — подбираем другой…",
                        "Downlink stalled on " + currentEp + " — trying alternatives…"));
                }

                if (!ok) {
                    final boolean imported = prefs().getBoolean("warp_imported", false);
                    final boolean hasCustomAwg = imported && hasCustomAwgServerOptions(original);
                    final Matcher epMatcher = Pattern.compile("(?m)^(\\s*Endpoint\\s*=\\s*)(\\S+)(\\s*)$").matcher(original);
                    if (!epMatcher.find()) {
                        throw new Exception(IosgramConfig.t("В профиле не найден Endpoint", "Endpoint not found in profile"));
                    }
                    final String baseConf = loweredMtu ? replaceOrInsertMtu(original, targetMtu) : original;
                    final java.util.Random rnd = new SecureRandom();
                    final int baseCursor = sWarpRotationCursor;
                    sWarpRotationCursor = (baseCursor + 1) & 0x7fffffff;
                    if (shouldRefreshDynamicWarpEndpoints(false)) {
                        stage(progress, IosgramConfig.t("Обновление списка эндпоинтов…", "Refreshing endpoint list…"));
                        fetchDynamicWarpEndpointsSync(false, null);
                    }
                    final ArrayList<String> endpoints = buildDiversifiedWarpEndpoints(currentEp, rnd, !skipCurrent || loweredMtu, baseCursor);
                    final String obfMode = obfModeStart;
                    final boolean fixedObf = !WARP_OBF_AUTO.equals(obfMode);
                    final String lastGoodObf = preferredLastGoodObfKey(obfMode);

                    final ArrayList<String> candEps = new ArrayList<>();
                    final ArrayList<WarpObfSpec> candSpecs = new ArrayList<>();
                    final ArrayList<Integer> candMtus = new ArrayList<>();
                    final int maxAttempts = hasCustomAwg ? Math.min(24, endpoints.size()) : 36;
                    final int stepDownMtu = (targetMtu >= 1280) ? 1200 : ((targetMtu >= 1200) ? 1120 : targetMtu);
                    final boolean allowTailMtuDrop = !hasCustomAwg && !loweredMtu && !manualMtu && stepDownMtu < targetMtu;
                    for (int idx = 0; idx < endpoints.size() && candEps.size() < maxAttempts; idx++) {
                        final String ep = endpoints.get(idx);
                        if (ep.equalsIgnoreCase(currentEp) && skipCurrent && !loweredMtu) continue;
                        final int slot = candEps.size();
                        final int slotMtu = (allowTailMtuDrop && slot >= 24) ? stepDownMtu : targetMtu;
                        // Keep the user's chosen mask for the first 12 attempts (2 batches), then fan out
                        // across all AWG 3.1 / 2.0 CPS modes so a single blocked mask never wastes all 36 probes.
                        final String slotMode;
                        if (slot < 3 && !TextUtils.isEmpty(lastGoodObf)) {
                            slotMode = lastGoodObf;
                        } else if (fixedObf && slot >= 12) {
                            slotMode = WARP_OBF_AUTO;
                        } else {
                            slotMode = obfMode;
                        }
                        candEps.add(ep);
                        candSpecs.add(hasCustomAwg ? null : buildWarpObfSpecForMode(slotMode, slotMtu, baseCursor + slot, rnd));
                        candMtus.add(slotMtu);
                    }
                    if (!hasCustomAwg && loweredMtu && !TextUtils.isEmpty(currentEp)) {
                        candEps.add(currentEp);
                        candSpecs.add(buildWarpObfSpecForMode(obfMode, targetMtu, baseCursor + candSpecs.size(), rnd));
                        candMtus.add(targetMtu);
                    }

                    // Parallel bounded batches of 6 isolated gVisor netstack probes inside Go;
                    // the winning live dialer is promoted for instant reuse by start().
                    final int totalCand = candEps.size();
                    final int batchSize = 6;
                    String foundEp = null;
                    String foundConf = null;
                    String foundColo = "";
                    int foundRtt = 0;
                    int foundMtu = targetMtu;
                    WarpObfSpec foundSpec = null;
                    final java.util.LinkedHashMap<String, Integer> codeCounts = new java.util.LinkedHashMap<>();
                    final ArrayList<String> topSamples = new ArrayList<>();
                    final int[] topSampleRanks = new int[4];
                    java.util.Arrays.fill(topSampleRanks, -1);
                    String bestCode = "";
                    if (!TextUtils.isEmpty(curProbeCode) && !"ok".equals(curProbeCode)) {
                        bestCode = curProbeCode;
                        addWarpSample(topSamples, topSampleRanks, currentEp + "(" + curProbeCode + ")", warpProbeCodeRank(curProbeCode));
                    }
                    for (int startIdx = 0; startIdx < totalCand; startIdx += batchSize) {
                        final int endIdx = Math.min(totalCand, startIdx + batchSize);
                        stage(progress, IosgramConfig.t(
                            "Подбор " + (startIdx + 1) + "–" + endIdx + "/" + totalCand + "…",
                            "Tuning " + (startIdx + 1) + "–" + endIdx + "/" + totalCand + "…"));
                        final ArrayList<String> batchConfs = new ArrayList<>(endIdx - startIdx);
                        final ArrayList<String> batchEps = new ArrayList<>(endIdx - startIdx);
                        final ArrayList<WarpObfSpec> batchSpecs = new ArrayList<>(endIdx - startIdx);
                        final ArrayList<Integer> batchMtus = new ArrayList<>(endIdx - startIdx);
                        for (int idx = startIdx; idx < endIdx; idx++) {
                            String ep = candEps.get(idx);
                            WarpObfSpec spec = candSpecs.get(idx);
                            int slotMtu = candMtus.get(idx);
                            String candidate = (slotMtu != targetMtu) ? replaceOrInsertMtu(baseConf, slotMtu) : baseConf;
                            candidate = replaceEndpoint(candidate, ep);
                            if (spec != null) {
                                candidate = replaceWarpObfuscation(candidate, spec);
                            }
                            batchConfs.add(candidate);
                            batchEps.add(ep);
                            batchSpecs.add(spec);
                            batchMtus.add(slotMtu);
                        }
                        final JSONObject probe = probeWarpBatchLocked(target.getParentFile(), batchConfs, 3000, 9500, true, true);
                        final int win = probe.optInt("index", -1);
                        if (probe.optBoolean("ok") && win >= 0 && win < batchEps.size()) {
                            foundEp = batchEps.get(win);
                            foundConf = batchConfs.get(win);
                            foundSpec = batchSpecs.get(win);
                            foundMtu = batchMtus.get(win);
                            foundColo = probe.optString("colo", "").trim().toUpperCase(Locale.US);
                            foundRtt = probe.optInt("rtt_ms", 0);
                            break;
                        }
                        final org.json.JSONArray codesArr = probe.optJSONArray("codes");
                        bestCode = recordBatchCodeStats(batchEps, codesArr, probe.optString("code", "no_handshake"), bestCode, codeCounts, topSamples, topSampleRanks);
                        markBatchFailures(batchEps, codesArr);
                    }
                    if (foundEp != null && foundConf != null) {
                        write(target, foundConf);
                        resetWarpIfStoppedLocked();
                        clearWarpStalledEndpoints();
                        final boolean switchedObf = fixedObf && foundSpec != null && !obfMode.equals(foundSpec.modeKey);
                        SharedPreferences.Editor ed = prefs().edit()
                            .putString(KEY_WARP_ENDPOINT_MODE, "auto")
                            .remove(KEY_WARP_MANUAL_ENDPOINT)
                            .putBoolean(KEY_WARP_IMPORTED_LOCKED, false)
                            .putString("warp_endpoint", foundEp)
                            .putInt("warp_mtu", foundMtu)
                            .putBoolean("warp_verified", !vpnActive);
                        if (!foundColo.isEmpty()) ed.putString(KEY_WARP_COLO, foundColo);
                        else ed.remove(KEY_WARP_COLO);
                        if (foundSpec != null) {
                            ed.putString(KEY_WARP_OBF_ACTIVE, foundSpec.label);
                            if (switchedObf) {
                                ed.putString(KEY_WARP_OBF_MODE, foundSpec.modeKey);
                            }
                        }
                        ed.apply();
                        if (!vpnActive) {
                            recordWarpLastGood(foundEp, foundSpec != null ? foundSpec.modeKey : warpObfActiveKey(), foundMtu, foundColo);
                        }
                        ok = true;
                        final String obfTail = foundSpec != null ? (", " + foundSpec.label) : "";
                        final String coloTail = foundColo.isEmpty() ? "" : (" [" + foundColo + (foundRtt > 0 ? (" " + foundRtt + "ms") : "") + "]");
                        final String mtuNote = (foundMtu != curMtu) ? (", MTU " + foundMtu) : "";
                        final String obfSwitchNote = switchedObf
                            ? IosgramConfig.t(" (маскировка переключена)", " (mask switched)")
                            : "";
                        err = vpnActive
                            ? IosgramConfig.t("Найден через VPN: " + foundEp + obfTail + coloTail + mtuNote + ". Выключите VPN и проверьте снова.",
                                "Found via VPN: " + foundEp + obfTail + coloTail + mtuNote + ". Turn off VPN and re-check.")
                            : IosgramConfig.t("Найден рабочий endpoint: " + foundEp + obfTail + coloTail + mtuNote + obfSwitchNote,
                                "Working endpoint found: " + foundEp + obfTail + coloTail + mtuNote + obfSwitchNote);
                        IosgramWsProxyLog.recordEvent("WARP_RETUNE_OK",
                            "ep=" + foundEp + (foundSpec != null ? (" obf=" + foundSpec.label) : "")
                                + " colo=" + foundColo + " rtt=" + foundRtt + "ms mtu=" + foundMtu
                                + " switched_obf=" + switchedObf + " vpn=" + vpnActive);
                    }
                    if (!ok) {
                        if (TextUtils.isEmpty(bestCode)) bestCode = "no_handshake";
                        final String countsStr = formatWarpCodeCounts(codeCounts);
                        final String samplesStr = TextUtils.join(",", topSamples);
                        final String obfTried = (fixedObf && !hasCustomAwg) ? (obfMode + "+auto") : (hasCustomAwg ? "custom" : obfMode);
                        final String mtuTried = allowTailMtuDrop ? (targetMtu + "/" + stepDownMtu) : String.valueOf(targetMtu);
                        prefs().edit().putBoolean("warp_verified", false).apply();
                        IosgramWsProxyLog.recordWarn("WARP_RETUNE_FAIL",
                            "checked=" + totalCand + " bestCode=" + bestCode
                                + " counts={" + countsStr + "}"
                                + (samplesStr.isEmpty() ? "" : (" samples=[" + samplesStr + "]"))
                                + " obf=" + obfTried + " mtu=" + mtuTried);
                        err = formatWarpFailureMessage(totalCand, bestCode, countsStr, obfTried, mtuTried);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
                err = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                IosgramWsProxyLog.recordWarn("WARP_RETUNE_ERR", err);
            } finally {
                sProbing = prevProbing;
            }
            final boolean fok = ok;
            final String ferr = err;
            AndroidUtilities.runOnUIThread(() -> cb.run(fok, ferr));
        });
    }

    private static int warpProbeCodeRank(String code) {
        if (TextUtils.isEmpty(code)) return 0;
        if ("ok".equals(code)) return 100;
        if ("no_application_downstream".equals(code)) return 95;
        if ("confirm_roundtrip_failed".equals(code)) return 90;
        if ("delayed_reuse_failed".equals(code) || "reuse_wait_timeout".equals(code)) return 80;
        if ("telegram_roundtrip_failed".equals(code)) return 70;
        if (code.startsWith("blocked_ru_colo_")) return 60;
        if ("parallel_connect_failed".equals(code)) return 50;
        if ("handshake_ok_no_tcp".equals(code)) return 40;
        if ("no_tunnel_traffic".equals(code)) return 35;
        if ("no_handshake".equals(code)) return 20;
        if ("connect_failed".equals(code)) return 15;
        if ("tunnel_init_failed".equals(code)) return 10;
        if ("config_invalid".equals(code)) return 5;
        return 0;
    }

    private static void addWarpSample(ArrayList<String> samples, int[] ranks, String entry, int rank) {
        if (samples == null || ranks == null || TextUtils.isEmpty(entry) || rank <= 0) return;
        for (int i = 0; i < samples.size(); i++) {
            if (samples.get(i).equals(entry)) return;
        }
        if (samples.size() < ranks.length) {
            ranks[samples.size()] = rank;
            samples.add(entry);
            return;
        }
        int minIdx = 0;
        for (int i = 1; i < ranks.length; i++) {
            if (ranks[i] < ranks[minIdx]) minIdx = i;
        }
        if (rank > ranks[minIdx]) {
            ranks[minIdx] = rank;
            samples.set(minIdx, entry);
        }
    }

    private static String recordBatchCodeStats(
            ArrayList<String> batchEps,
            org.json.JSONArray codes,
            String fallbackCode,
            String currentBest,
            java.util.LinkedHashMap<String, Integer> counts,
            ArrayList<String> topSamples,
            int[] topSampleRanks) {
        String best = currentBest == null ? "" : currentBest;
        boolean sawAny = false;
        if (codes != null && codes.length() > 0) {
            final int n = Math.min(batchEps.size(), codes.length());
            for (int i = 0; i < n; i++) {
                String c = codes.optString(i, "");
                if (TextUtils.isEmpty(c) || "canceled".equals(c)) continue;
                sawAny = true;
                Integer prev = counts.get(c);
                counts.put(c, prev == null ? 1 : (prev + 1));
                int r = warpProbeCodeRank(c);
                if (r > warpProbeCodeRank(best) || (best.isEmpty() && r >= 0)) {
                    best = c;
                }
                addWarpSample(topSamples, topSampleRanks, batchEps.get(i) + "(" + c + ")", r);
            }
        }
        if (!sawAny && !TextUtils.isEmpty(fallbackCode) && !"canceled".equals(fallbackCode)) {
            Integer prev = counts.get(fallbackCode);
            counts.put(fallbackCode, (prev == null ? 0 : prev) + Math.max(1, batchEps.size()));
            if (warpProbeCodeRank(fallbackCode) > warpProbeCodeRank(best) || best.isEmpty()) {
                best = fallbackCode;
            }
        }
        return best;
    }

    private static String formatWarpCodeCounts(java.util.LinkedHashMap<String, Integer> counts) {
        if (counts == null || counts.isEmpty()) return "";
        ArrayList<java.util.Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
        Collections.sort(list, (a, b) -> {
            int cmp = Integer.compare(warpProbeCodeRank(b.getKey()), warpProbeCodeRank(a.getKey()));
            return cmp != 0 ? cmp : Integer.compare(b.getValue(), a.getValue());
        });
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, Integer> e : list) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    public static String describeWarpProbeCode(String code) {
        if (TextUtils.isEmpty(code) || "no_handshake".equals(code) || "connect_failed".equals(code) || "autotune_candidates_exhausted".equals(code)) {
            return IosgramConfig.t(
                "Серверы Cloudflare WARP не ответили на UDP-рукопожатие (возможна блокировка UDP/IP оператором).",
                "Cloudflare WARP servers did not reply to the UDP handshake (UDP/IP filtering by ISP is likely).");
        }
        if (code.startsWith("blocked_ru_colo_")) {
            String colo = code.substring("blocked_ru_colo_".length()).toUpperCase(Locale.US);
            return IosgramConfig.t(
                "Трафик уходит в российский узел Cloudflare (" + colo + "), откуда доступ к Telegram ограничен.",
                "Traffic is routed through a Russian Cloudflare PoP (" + colo + "), where Telegram access is restricted.");
        }
        if ("handshake_ok_no_tcp".equals(code)
                || "parallel_connect_failed".equals(code)
                || "telegram_roundtrip_failed".equals(code)
                || "confirm_roundtrip_failed".equals(code)
                || "delayed_reuse_failed".equals(code)
                || "reuse_wait_timeout".equals(code)
                || "no_application_downstream".equals(code)) {
            return IosgramConfig.t(
                "Рукопожатие прошло, но входящие данные внутри туннеля блокируются (типично для ТСПУ на Wi-Fi).",
                "Handshake succeeded, but inbound traffic inside the tunnel is dropped (typical ISP/DPI post-handshake filtering).");
        }
        if ("tunnel_init_failed".equals(code)) {
            return IosgramConfig.t(
                "Не удалось поднять локальный туннель AmneziaWG (ошибка DNS или профиля).",
                "Failed to start local AmneziaWG tunnel (DNS or profile error).");
        }
        if ("config_invalid".equals(code)) {
            return IosgramConfig.t(
                "Профиль WARP не прошёл проверку параметров.",
                "WARP profile failed parameter validation.");
        }
        return IosgramConfig.t("Код ошибки: " + code, "Error code: " + code);
    }

    private static String formatWarpFailureMessage(int totalCand, String bestCode, String countsStr, String obfTried, String mtuTried) {
        String reason = describeWarpProbeCode(bestCode);
        String details = TextUtils.isEmpty(countsStr) ? bestCode : countsStr;
        return IosgramConfig.t(
            "Проверено " + totalCand + " вариантов WARP (подсети 162.159.*, 8.*, 188.114.*), рабочий не найден.\n\n"
                + "Причина: " + reason + "\n"
                + "Итог: " + details + "\n"
                + "Режим: " + obfTried + ", MTU " + mtuTried + "\n\n"
                + "Что можно сделать:\n"
                + "1) Повторить подбор ещё раз (каждый запуск проверяет новые IP и порты).\n"
                + "2) Переключиться на маршрут «Сначала WARP, затем запасные» или CF Worker (при сбоях Worker включите встроенный ByeDPI).\n"
                + "3) Проверить в другой сети (мобильный интернет / Wi-Fi) или импортировать свой .conf / vpn:// AmneziaWG.\n"
                + "4) Сменить «Маскировку» (например AWG 2.0) или MTU (1200 / 1120).",
            "Checked " + totalCand + " WARP candidates (162.159.*, 8.*, 188.114.* subnets); no working endpoint found.\n\n"
                + "Cause: " + reason + "\n"
                + "Summary: " + details + "\n"
                + "Mode: " + obfTried + ", MTU " + mtuTried + "\n\n"
                + "What to try:\n"
                + "1) Run auto-tune again (each run probes fresh IPs and ports).\n"
                + "2) Switch route to «WARP first, then fallbacks» or CF Worker (enable built-in ByeDPI if Worker stalls).\n"
                + "3) Test on another network (mobile data / Wi-Fi) or import your own AmneziaWG .conf / vpn://.\n"
                + "4) Try a different «Obfuscation» (e.g. AWG 2.0) or MTU (1200 / 1120).");
    }

    private static void markBatchFailures(ArrayList<String> batchEps, org.json.JSONArray codes) {
        if (batchEps == null) return;
        for (int i = 0; i < batchEps.size(); i++) {
            String code = (codes != null && i < codes.length()) ? codes.optString(i, "") : "";
            if ("canceled".equals(code) || "ok".equals(code)) continue;
            String ep = batchEps.get(i);
            markWarpEndpointStalled(ep);
            recordWarpSubnetFail(ep);
        }
    }

    private static String preferredLastGoodObfKey(String obfMode) {
        if (!WARP_OBF_AUTO.equals(obfMode)) return "";
        ArrayList<WarpLastGood> goods = loadWarpLastGood(true);
        if (!goods.isEmpty() && !TextUtils.isEmpty(goods.get(0).obfKey)) {
            return goods.get(0).obfKey;
        }
        return "";
    }

    /**
     * Called by IosgramWsProxyWatchdog when WARP stays stuck (connecting or bytes_down=0).
     * Runs up to 3 parallel batches of 5 candidates across distinct /24 subnets and CPS masks (~12–16 s total).
     * Promotes the winning live tunnel so start() keeps the exact verified UDP socket / ECMP colo,
     * never overwrites a saved config with an unverified dead endpoint, and preserves imported user configs verbatim.
     */
    public static void rotateWarpOnStall(boolean downlinkStalled, int stallStreak, Callback cb) {
        WARP_PROBE_QUEUE.postRunnable(() -> {
            final boolean prevProbing = sProbing;
            sProbing = true;
            sLastRotateProbeOk = false;
            try {
                if (ensureLoaded() && hasWarpProfile()) {
                    final File target = warpConfigFile();
                    if (target.exists() && target.length() > 0) {
                        final String original = new String(readAll(target), StandardCharsets.UTF_8);
                        final boolean imported = prefs().getBoolean("warp_imported", false);
                        if (imported && (isWarpImportedLocked() || hasCustomAwgServerOptions(original))) {
                            IosgramWsProxyLog.recordWarn("WATCHDOG_WARP_ROTATE",
                                "imported config locked — keeping " + currentWarpEndpoint() + " unchanged, reconnecting (streak=" + stallStreak + ")");
                        } else {
                            final String currentEp = currentWarpEndpoint();
                            final boolean wasVerified = prefs().getBoolean("warp_verified", false);
                            markWarpEndpointStalled(currentEp);
                            recordWarpSubnetFail(currentEp);
                            final boolean manual = isWarpEndpointManual();
                            final boolean manualMtu = prefs().getBoolean(KEY_WARP_MTU_MANUAL, false);
                            final int curMtu = warpMtu();
                            // Keep 1280 by default (RFC 8200 / AmneziaWG); do not permanently degrade MTU to 1120 on dead IPs.
                            final int primaryMtu = manualMtu ? curMtu : Math.max(curMtu, DEFAULT_WARP_MTU);
                            final java.util.Random rnd = new SecureRandom();
                            final String obfMode = warpObfMode();
                            final String lastGoodObf = preferredLastGoodObfKey(obfMode);
                            final int baseCursor = sWarpRotationCursor;
                            sWarpRotationCursor = (baseCursor + 1) & 0x7fffffff;

                            final ArrayList<String> candEps = new ArrayList<>();
                            final ArrayList<WarpObfSpec> candSpecs = new ArrayList<>();
                            final ArrayList<Integer> candMtus = new ArrayList<>();
                            if (manual) {
                                // Keep user's pinned endpoint, test 4 distinct obfuscation masks in parallel.
                                for (int i = 0; i < 4; i++) {
                                    int m = (downlinkStalled && i >= 2 && !manualMtu) ? 1200 : primaryMtu;
                                    candEps.add(currentEp);
                                    candSpecs.add(buildWarpObfSpecForMode(obfMode, m, baseCursor + i, rnd));
                                    candMtus.add(m);
                                }
                            } else {
                                final ArrayList<String> pool = buildDiversifiedWarpEndpoints(currentEp, rnd, wasVerified, baseCursor);
                                pruneStalledWarpEndpointsIfExhausted(pool);
                                final ArrayList<String> freshEps = new ArrayList<>();
                                // If current endpoint was previously verified, re-test it once with a fresh socket alongside 4 fresh subnets.
                                if (wasVerified && !TextUtils.isEmpty(currentEp) && stallStreak <= 1) {
                                    freshEps.add(currentEp);
                                }
                                for (String e : pool) {
                                    if (e.equalsIgnoreCase(currentEp)) continue;
                                    if (!isWarpEndpointRecentlyStalled(e)) {
                                        freshEps.add(e);
                                    }
                                    if (freshEps.size() >= 15) break;
                                }
                                if (freshEps.size() < 5) {
                                    for (String e : pool) {
                                        if (!freshEps.contains(e)) {
                                            freshEps.add(e);
                                        }
                                        if (freshEps.size() >= 10) break;
                                    }
                                }
                                final boolean fixedRotateObf = !WARP_OBF_AUTO.equals(obfMode);
                                for (int i = 0; i < freshEps.size(); i++) {
                                    int m = (downlinkStalled && stallStreak >= 2 && i >= 5 && !manualMtu) ? 1200 : primaryMtu;
                                    String slotMode = (i < 2 && !TextUtils.isEmpty(lastGoodObf))
                                        ? lastGoodObf
                                        : ((fixedRotateObf && i >= 5) ? WARP_OBF_AUTO : obfMode);
                                    candEps.add(freshEps.get(i));
                                    candSpecs.add(buildWarpObfSpecForMode(slotMode, m, baseCursor + i, rnd));
                                    candMtus.add(m);
                                }
                            }

                            final int batchSize = 6;
                            final int total = candEps.size();
                            String chosenEp = null;
                            String chosenConf = null;
                            String chosenColo = "";
                            int chosenRtt = 0;
                            int chosenMtu = primaryMtu;
                            WarpObfSpec chosenSpec = null;
                            String lastCode = "connect_failed";
                            int checked = 0;
                            final StringBuilder codeSummary = new StringBuilder();
                            for (int startIdx = 0; startIdx < total; startIdx += batchSize) {
                                final int endIdx = Math.min(total, startIdx + batchSize);
                                final ArrayList<String> batchConfs = new ArrayList<>(endIdx - startIdx);
                                final ArrayList<String> batchEps = new ArrayList<>(endIdx - startIdx);
                                final ArrayList<WarpObfSpec> batchSpecs = new ArrayList<>(endIdx - startIdx);
                                final ArrayList<Integer> batchMtus = new ArrayList<>(endIdx - startIdx);
                                for (int i = startIdx; i < endIdx; i++) {
                                    int m = candMtus.get(i);
                                    WarpObfSpec spec = candSpecs.get(i);
                                    String ep = candEps.get(i);
                                    String cand = replaceWarpObfuscation(replaceEndpoint(replaceOrInsertMtu(original, m), ep), spec);
                                    batchConfs.add(cand);
                                    batchEps.add(ep);
                                    batchSpecs.add(spec);
                                    batchMtus.add(m);
                                }
                                // Confirm against both DC2 and DC4 inside one live dialer so start() adopts a fully verified session.
                                final JSONObject probe = probeWarpBatchLocked(target.getParentFile(), batchConfs, 3200, 9500, true, true);
                                checked += batchEps.size();
                                final int win = probe.optInt("index", -1);
                                if (probe.optBoolean("ok") && win >= 0 && win < batchEps.size()) {
                                    chosenEp = batchEps.get(win);
                                    chosenConf = batchConfs.get(win);
                                    chosenSpec = batchSpecs.get(win);
                                    chosenMtu = batchMtus.get(win);
                                    chosenColo = probe.optString("colo", "").trim().toUpperCase(Locale.US);
                                    chosenRtt = probe.optInt("rtt_ms", 0);
                                    break;
                                }
                                final String batchCode = probe.optString("code", "connect_failed");
                                if (!TextUtils.isEmpty(batchCode) && warpProbeCodeRank(batchCode) >= warpProbeCodeRank(lastCode)) {
                                    lastCode = batchCode;
                                }
                                if (codeSummary.length() > 0) codeSummary.append(';');
                                codeSummary.append(batchCode);
                                markBatchFailures(batchEps, probe.optJSONArray("codes"));
                            }

                            if (chosenConf != null && chosenEp != null) {
                                final boolean vpnActive = IosgramVpnProxyGuard.isVpnActive();
                                write(target, chosenConf);
                                SharedPreferences.Editor ed = prefs().edit()
                                    .putString("warp_endpoint", chosenEp)
                                    .putInt("warp_mtu", chosenMtu)
                                    .putBoolean("warp_verified", !vpnActive);
                                if (!chosenColo.isEmpty()) ed.putString(KEY_WARP_COLO, chosenColo);
                                else ed.remove(KEY_WARP_COLO);
                                if (chosenSpec != null) {
                                    ed.putString(KEY_WARP_OBF_ACTIVE, chosenSpec.label);
                                }
                                ed.apply();
                                if (!vpnActive) {
                                    recordWarpLastGood(chosenEp, chosenSpec != null ? chosenSpec.modeKey : warpObfActiveKey(), chosenMtu, chosenColo);
                                }
                                sLastRotateProbeOk = true;
                                IosgramWsProxyLog.recordWarn("WATCHDOG_WARP_ROTATE",
                                    "rotated " + currentEp + " -> " + chosenEp
                                        + (manual ? " (manual endpoint kept)" : "")
                                        + " obf=" + (chosenSpec != null ? chosenSpec.label : "unchanged")
                                        + " colo=" + (chosenColo.isEmpty() ? "?" : chosenColo)
                                        + " rtt=" + chosenRtt + "ms"
                                        + " mtu=" + chosenMtu
                                        + " checked=" + checked
                                        + " probe_ok=true streak=" + stallStreak);
                            } else {
                                // Never overwrite a saved config with an unverified dead endpoint.
                                sWarpRotationCursor = (sWarpRotationCursor + 3) & 0x7fffffff;
                                prefs().edit().putBoolean("warp_verified", false).remove(KEY_WARP_COLO).apply();
                                IosgramWsProxyLog.recordWarn("WATCHDOG_WARP_ROTATE",
                                    "no working candidate found (checked=" + checked + ", codes=" + codeSummary + ") — keeping "
                                        + currentEp + " probe_ok=false streak=" + stallStreak);
                            }
                        }
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                sProbing = prevProbing;
            }
            start(cb);
        });
    }

    private static final class WarpObfSpec {
        final String modeKey;
        final String label;
        final String shortTag;
        final boolean awg31;
        final int jc;
        final int jmin;
        final int jmax;
        final String i1;
        final String i2;
        final String contentPadding;
        final String rekeyAfterTime;
        final String rekeyTimeout;
        final String rejectAfterTime;
        final String keepaliveTimeout;
        final String maxHandshakeAttempts;
        final int keepalive;

        WarpObfSpec(String modeKey, String label, String shortTag, boolean awg31, int jc, int jmin, int jmax,
                    String i1, String i2, String contentPadding, String rekeyAfterTime,
                    String rekeyTimeout, String rejectAfterTime, String keepaliveTimeout,
                    String maxHandshakeAttempts, int keepalive) {
            this.modeKey = modeKey;
            this.label = label;
            this.shortTag = shortTag;
            this.awg31 = awg31;
            this.jc = jc;
            this.jmin = jmin;
            this.jmax = jmax;
            this.i1 = i1;
            this.i2 = i2;
            this.contentPadding = contentPadding;
            this.rekeyAfterTime = rekeyAfterTime;
            this.rekeyTimeout = rekeyTimeout;
            this.rejectAfterTime = rejectAfterTime;
            this.keepaliveTimeout = keepaliveTimeout;
            this.maxHandshakeAttempts = maxHandshakeAttempts;
            this.keepalive = keepalive;
        }
    }

    private static boolean isLegacyStaticWarpConf(String conf) {
        if (TextUtils.isEmpty(conf)) return false;
        return conf.contains(LEGACY_I1_MARKER) && !conf.toLowerCase(Locale.US).contains("contentpaddingaddition");
    }

    /**
     * Returns true only when an imported config sets server-coupled AWG options (S1..S4 > 0,
     * H1..H4 != 1..4, HeaderProtectionKey, or RandomTrailers=on) that require a matching custom server.
     */
    private static boolean hasCustomAwgServerOptions(String conf) {
        if (TextUtils.isEmpty(conf)) return false;
        boolean inIface = false;
        for (String line : conf.split("\\r?\\n")) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("#") || t.startsWith(";")) continue;
            if (t.startsWith("[") && t.endsWith("]")) {
                inIface = "[interface]".equalsIgnoreCase(t);
                continue;
            }
            if (!inIface) continue;
            int eq = t.indexOf('=');
            if (eq <= 0) continue;
            String k = t.substring(0, eq).trim().toLowerCase(Locale.US);
            String v = t.substring(eq + 1).trim();
            if ("headerprotectionkey".equals(k) && !v.isEmpty()) return true;
            if ("randomtrailers".equals(k)) {
                String vl = v.toLowerCase(Locale.US);
                if ("on".equals(vl) || "true".equals(vl) || "1".equals(vl)) return true;
            }
            if ("s1".equals(k) || "s2".equals(k) || "s3".equals(k) || "s4".equals(k)) {
                if (!"0".equals(v)) return true;
            }
            if ("h1".equals(k) && !"1".equals(v)) return true;
            if ("h2".equals(k) && !"2".equals(v)) return true;
            if ("h3".equals(k) && !"3".equals(v)) return true;
            if ("h4".equals(k) && !"4".equals(v)) return true;
        }
        return false;
    }

    private static ArrayList<String> buildDiversifiedWarpEndpoints(String currentEp, java.util.Random rnd, boolean includeCurrent) {
        return buildDiversifiedWarpEndpoints(currentEp, rnd, includeCurrent, sWarpRotationCursor);
    }

    private static ArrayList<String> buildDiversifiedWarpEndpoints(String currentEp, java.util.Random rnd, boolean includeCurrent, int cursor) {
        final ArrayList<String> out = new ArrayList<>();
        final java.util.HashSet<String> goodPrefixes = new java.util.HashSet<>();

        // 1. Put recently verified endpoints for the current network first (plus one sibling IP per working /24).
        final ArrayList<WarpLastGood> goods = loadWarpLastGood(true);
        for (WarpLastGood g : goods) {
            if (!includeCurrent && g.ep.equalsIgnoreCase(currentEp)) {
                String pfx = subnetPrefixOf(g.ep);
                if (!pfx.isEmpty()) goodPrefixes.add(pfx);
                continue;
            }
            addUniqueEndpoint(out, g.ep);
            String pfx = subnetPrefixOf(g.ep);
            if (!pfx.isEmpty()) goodPrefixes.add(pfx);
        }
        // Add one sibling IP in the first previously-working /24 if available (keeps a working ASN/colo path).
        if (!goods.isEmpty()) {
            String topPfx = subnetPrefixOf(goods.get(0).ep);
            if (!topPfx.isEmpty()) {
                int host = 2 + rnd.nextInt(249);
                int port = WARP_PRIORITY_PORTS[rnd.nextInt(WARP_PRIORITY_PORTS.length)];
                addUniqueEndpoint(out, topPfx + host + ":" + port);
            }
        }

        // 1b. Mix up to 12 cached dynamic endpoints (rotated by cursor so we never starve built-in subnets).
        final java.util.List<String> dyn = dynamicWarpEndpoints();
        if (!dyn.isEmpty()) {
            final int dynStart = Math.abs(cursor) % dyn.size();
            final int dynLimit = Math.min(12, dyn.size());
            for (int di = 0; di < dynLimit; di++) {
                String ep = dyn.get((dynStart + di) % dyn.size());
                if (!includeCurrent && ep.equalsIgnoreCase(currentEp)) {
                    continue;
                }
                addUniqueEndpoint(out, ep);
            }
        }

        // 2. Order all 15 WARP /24 prefixes by ascending recent fail count, prioritizing
        //    previously working prefixes, deprioritizing heavily filtered 188.114.* slightly (+1),
        //    and rotating ties by `cursor` so no prefix is ever hammered.
        final int pLen = WARP_POOL_PREFIXES.length;
        final ArrayList<String> orderedPrefixes = new ArrayList<>(pLen);
        final int startShift = (Math.abs(cursor) * 3) % pLen;
        for (int i = 0; i < pLen; i++) {
            orderedPrefixes.add(WARP_POOL_PREFIXES[(startShift + i) % pLen]);
        }
        Collections.sort(orderedPrefixes, (a, b) -> {
            int sa = getWarpSubnetFails(a) - (goodPrefixes.contains(a) ? 2 : 0) + (a.startsWith("188.114.") ? 1 : 0);
            int sb = getWarpSubnetFails(b) - (goodPrefixes.contains(b) ? 2 : 0) + (b.startsWith("188.114.") ? 1 : 0);
            return Integer.compare(sa, sb);
        });

        // 3. Bucket curated built-in endpoints by /24 prefix (pushing engage.* and IPv6 to the end).
        final java.util.HashMap<String, ArrayList<String>> curatedByPrefix = new java.util.HashMap<>();
        final ArrayList<String> tailOther = new ArrayList<>();
        final ArrayList<String> allCurated = new ArrayList<>();
        for (String e : WARP_FALLBACK_ENDPOINTS) addUniqueEndpoint(allCurated, e);
        for (String e : WARP_RETUNE_EXTRA_ENDPOINTS) addUniqueEndpoint(allCurated, e);
        for (String e : allCurated) {
            if (e.startsWith("engage.") || e.startsWith("[")) {
                tailOther.add(e);
                continue;
            }
            String pfx = subnetPrefixOf(e);
            if (pfx.isEmpty()) {
                tailOther.add(e);
                continue;
            }
            ArrayList<String> bucket = curatedByPrefix.get(pfx);
            if (bucket == null) {
                bucket = new ArrayList<>();
                curatedByPrefix.put(pfx, bucket);
            }
            bucket.add(e);
        }

        // 4. Round-robin 4 rounds across ALL 15 distinct /24 subnets (60 candidates):
        //    even rounds alternate curated & fresh random host IP with priority ports;
        //    this guarantees every batch of 6 candidates spans 6 different /24 subnets.
        for (int round = 0; round < 4; round++) {
            for (int pi = 0; pi < pLen; pi++) {
                String pfx = orderedPrefixes.get(pi);
                ArrayList<String> bucket = curatedByPrefix.get(pfx);
                if (round % 2 == 0 && bucket != null && !bucket.isEmpty()) {
                    int bi = Math.abs(cursor + (round / 2)) % bucket.size();
                    addUniqueEndpoint(out, bucket.get(bi));
                } else {
                    int host = 2 + rnd.nextInt(249);
                    int port = (round < 2)
                        ? WARP_PRIORITY_PORTS[rnd.nextInt(WARP_PRIORITY_PORTS.length)]
                        : WARP_POOL_PORTS[rnd.nextInt(WARP_POOL_PORTS.length)];
                    addUniqueEndpoint(out, pfx + host + ":" + port);
                }
            }
        }

        // 5. Append any remaining curated endpoints (plus IPv6 and engage.*) at the tail.
        for (String e : allCurated) {
            if (!e.startsWith("engage.") && !e.startsWith("[")) {
                addUniqueEndpoint(out, e);
            }
        }
        for (String e : tailOther) {
            addUniqueEndpoint(out, e);
        }
        if (!includeCurrent && !TextUtils.isEmpty(currentEp)) {
            for (int i = out.size() - 1; i >= 0; i--) {
                if (out.get(i).equalsIgnoreCase(currentEp)) {
                    out.remove(i);
                }
            }
        }
        return out;
    }

    private static WarpObfSpec buildWarpObfSpecForMode(String mode, int mtu, int index, java.util.Random rnd) {
        final String cps;
        final boolean awg31;
        final String resolvedKey;
        if (mode == null) mode = WARP_OBF_AUTO;
        switch (mode) {
            case WARP_OBF_AWG31_STUN:
                cps = "stun"; awg31 = true; resolvedKey = WARP_OBF_AWG31_STUN; break;
            case WARP_OBF_AWG31_SIP:
                cps = "sip"; awg31 = true; resolvedKey = WARP_OBF_AWG31_SIP; break;
            case WARP_OBF_AWG31_DNS:
                cps = "dns"; awg31 = true; resolvedKey = WARP_OBF_AWG31_DNS; break;
            case WARP_OBF_AWG31_DTLS:
                cps = "dtls"; awg31 = true; resolvedKey = WARP_OBF_AWG31_DTLS; break;
            case WARP_OBF_AWG31_QUIC:
                cps = "quic"; awg31 = true; resolvedKey = WARP_OBF_AWG31_QUIC; break;
            case WARP_OBF_AWG20:
                cps = WARP_CPS_AUTO_ORDER[Math.abs(index) % 4]; awg31 = false; resolvedKey = WARP_OBF_AWG20; break;
            case WARP_OBF_JUNK_ONLY:
                cps = "none"; awg31 = (index % 2 == 0); resolvedKey = WARP_OBF_JUNK_ONLY; break;
            default: {
                // Auto: prioritize DNS/STUN/QUIC/DTLS/SIP/none; mix AWG 2.0 (no ContentPaddingAddition,
                // classic AmneziaWG Jc=4..6/40..70) — 1/3 initially, 1/2 after the first 6 slots.
                int absIdx = Math.abs(index);
                String picked = WARP_CPS_AUTO_ORDER[absIdx % WARP_CPS_AUTO_ORDER.length];
                if ("quic".equals(picked) && mtu <= 1160) {
                    picked = "dns";
                }
                cps = picked;
                awg31 = (absIdx < 6) ? (absIdx % 3 != 2) : (absIdx % 2 == 0);
                resolvedKey = awg31 ? ("none".equals(picked) ? WARP_OBF_JUNK_ONLY : ("awg31_" + picked)) : WARP_OBF_AWG20;
                break;
            }
        }
        final boolean heavyJunk = WARP_OBF_AUTO.equals(mode) && (Math.abs(index) % 6 == 5);
        final int jc = heavyJunk ? (14 + rnd.nextInt(13)) : (3 + rnd.nextInt(6)); // 14..26 or 3..8
        final int jmin = heavyJunk ? 24 : (awg31 ? (10 + rnd.nextInt(45)) : 40);
        final int jmax = heavyJunk ? (120 + rnd.nextInt(80)) : (awg31 ? Math.min(200, jmin + 25 + rnd.nextInt(85)) : 70);
        final int keepalive = 20 + rnd.nextInt(10); // 20..29
        final String[] pair = buildCpsPacketPair(cps, index, rnd);
        final String i1 = pair[0];
        final String i2 = pair[1];
        final String pad = awg31 ? randRange(rnd, 10, 28, 44, 76) : null;
        final String rekeyAfter = awg31 ? randRange(rnd, 92, 112, 118, 134) : null;
        final String rekeyTimeout = awg31 ? randRange(rnd, 4, 6, 7, 10) : null;
        final String rejectAfter = awg31 ? randRange(rnd, 162, 170, 172, 179) : null;
        final String kaTimeout = awg31 ? randRange(rnd, 7, 11, 12, 19) : null;
        final String maxHs = awg31 ? randRange(rnd, 14, 19, 20, 28) : null;
        final String cpsUpper = "none".equals(cps) ? "junk" : cps.toUpperCase(Locale.US);
        final String label = (awg31 ? "AWG 3.1 / " : "AWG 2.0 / ") + cpsUpper + (heavyJunk ? "+" : "");
        final String shortTag = (awg31 ? "3.1-" : "2.0-") + cpsUpper;
        return new WarpObfSpec(resolvedKey, label, shortTag, awg31, jc, jmin, jmax, i1, i2,
            pad, rekeyAfter, rekeyTimeout, rejectAfter, kaTimeout, maxHs, keepalive);
    }

    private static String randRange(java.util.Random rnd, int loMin, int loMax, int hiMin, int hiMax) {
        int lo = loMin + rnd.nextInt(Math.max(1, loMax - loMin + 1));
        int hi = hiMin + rnd.nextInt(Math.max(1, hiMax - hiMin + 1));
        if (hi < lo) hi = lo;
        return lo + "-" + hi;
    }

    /**
     * Generates protocol-shaped CPS packets using only tags supported by amneziawg-go/v3/device/obf.go:
     * <b>, <r>, <t>, <rc>, <rd>. Never emits <c>.
     */
    private static String[] buildCpsPacketPair(String cps, int variant, java.util.Random rnd) {
        if ("stun".equals(cps)) {
            if (variant % 2 == 0) {
                // RFC 5389 20-byte Binding Request with fresh 96-bit transaction ID per handshake.
                return new String[]{"<b 0x000100002112a442><r 12>", ""};
            }
            return new String[]{buildStunFingerprintCps(rnd), "<b 0x000100002112a442><r 12>"};
        }
        if ("sip".equals(cps)) {
            String host = WARP_SIP_DOMAINS[rnd.nextInt(WARP_SIP_DOMAINS.length)];
            return new String[]{buildSipInviteCps(host), buildSipOptionsCps(host)};
        }
        if ("dns".equals(cps)) {
            String domain = WARP_CPS_DOMAINS[rnd.nextInt(WARP_CPS_DOMAINS.length)];
            return new String[]{buildDnsQueryCps(domain), ""};
        }
        if ("dtls".equals(cps)) {
            String domain = WARP_CPS_DOMAINS[rnd.nextInt(WARP_CPS_DOMAINS.length)];
            return new String[]{buildDtlsClientHelloCps(domain), ""};
        }
        if ("quic".equals(cps)) {
            // RFC 9000 QUIC v1 Initial padded to exactly 1200 bytes (6 + 8 + 1 + 8 + 3 + 1174 = 1200).
            return new String[]{"<b 0xc30000000108><r 8><b 0x08><r 8><b 0x004496><r 1174>", ""};
        }
        return new String[]{"", ""};
    }

    private static String buildStunFingerprintCps(java.util.Random rnd) {
        final byte[] sw = "Chrome".getBytes(StandardCharsets.UTF_8); // 6 bytes -> padded to 8
        final int msgLen = (4 + 8) + (4 + 4); // SOFTWARE + FINGERPRINT = 20
        final byte[] pkt = new byte[20 + msgLen];
        pkt[0] = 0x00; pkt[1] = 0x01; // Binding Request
        pkt[2] = 0x00; pkt[3] = (byte) msgLen;
        pkt[4] = 0x21; pkt[5] = 0x12; pkt[6] = (byte) 0xa4; pkt[7] = 0x42; // Magic Cookie
        byte[] txn = new byte[12];
        rnd.nextBytes(txn);
        System.arraycopy(txn, 0, pkt, 8, 12);
        // SOFTWARE attribute (0x8022), length 6, value "Chrome" + 2 zero pad bytes
        pkt[20] = (byte) 0x80; pkt[21] = 0x22;
        pkt[22] = 0x00; pkt[23] = (byte) sw.length;
        System.arraycopy(sw, 0, pkt, 24, sw.length);
        // FINGERPRINT attribute (0x8028), length 4, CRC-32 XOR 0x5354554e
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(pkt, 0, 32);
        long fp = crc.getValue() ^ 0x5354554eL;
        pkt[32] = (byte) 0x80; pkt[33] = 0x28;
        pkt[34] = 0x00; pkt[35] = 0x04;
        pkt[36] = (byte) ((fp >>> 24) & 0xff);
        pkt[37] = (byte) ((fp >>> 16) & 0xff);
        pkt[38] = (byte) ((fp >>> 8) & 0xff);
        pkt[39] = (byte) (fp & 0xff);
        return "<b 0x" + bytesToHexLower(pkt) + ">";
    }

    private static String buildSipInviteCps(String host) {
        StringBuilder sb = new StringBuilder();
        appendAsciiCps(sb, "INVITE sip:");
        sb.append("<rd 6>");
        appendAsciiCps(sb, "@" + host + ":5060 SIP/2.0\r\nVia: SIP/2.0/UDP 10.");
        sb.append("<rd 2>");
        appendAsciiCps(sb, ".");
        sb.append("<rd 2>");
        appendAsciiCps(sb, ".");
        sb.append("<rd 2>");
        appendAsciiCps(sb, ":5060;rport;branch=z9hG4bK");
        sb.append("<rc 10>");
        appendAsciiCps(sb, "\r\nMax-Forwards: 70\r\nFrom: <sip:");
        sb.append("<rd 6>");
        appendAsciiCps(sb, "@" + host + ">;tag=");
        sb.append("<rc 8>");
        appendAsciiCps(sb, "\r\nTo: <sip:");
        sb.append("<rd 6>");
        appendAsciiCps(sb, "@" + host + ">\r\nCall-ID: ");
        sb.append("<rc 12>");
        appendAsciiCps(sb, "@" + host + "\r\nCSeq: 1 INVITE\r\nContent-Length: 0\r\n\r\n");
        return sb.toString();
    }

    private static String buildSipOptionsCps(String host) {
        StringBuilder sb = new StringBuilder();
        appendAsciiCps(sb, "OPTIONS sip:" + host + " SIP/2.0\r\nVia: SIP/2.0/UDP 10.");
        sb.append("<rd 2>");
        appendAsciiCps(sb, ".");
        sb.append("<rd 2>");
        appendAsciiCps(sb, ".");
        sb.append("<rd 2>");
        appendAsciiCps(sb, ":5060;branch=z9hG4bK");
        sb.append("<rc 8>");
        appendAsciiCps(sb, "\r\nCall-ID: ");
        sb.append("<rc 10>");
        appendAsciiCps(sb, "@" + host + "\r\nCSeq: 1 OPTIONS\r\nContent-Length: 0\r\n\r\n");
        return sb.toString();
    }

    private static String buildDnsQueryCps(String domain) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // Flags=0x0100 (RD), QDCOUNT=1, ANCOUNT=0, NSCOUNT=0, ARCOUNT=0
        out.write(0x01); out.write(0x00);
        out.write(0x00); out.write(0x01);
        out.write(0x00); out.write(0x00);
        out.write(0x00); out.write(0x00);
        out.write(0x00); out.write(0x00);
        for (String label : domain.toLowerCase(Locale.US).split("\\.")) {
            byte[] lb = label.getBytes(StandardCharsets.UTF_8);
            if (lb.length == 0 || lb.length > 63) continue;
            out.write(lb.length);
            out.write(lb, 0, lb.length);
        }
        out.write(0x00); // root
        out.write(0x00); out.write(0x01); // QTYPE=A
        out.write(0x00); out.write(0x01); // QCLASS=IN
        return "<r 2><b 0x" + bytesToHexLower(out.toByteArray()) + ">";
    }

    private static String buildDtlsClientHelloCps(String host) {
        byte[] name = host.toLowerCase(Locale.US).getBytes(StandardCharsets.UTF_8);
        int n = name.length;
        int sniListLen = n + 3;
        int sniExtLen = n + 5;
        int extTotalLen = n + 9;
        int hsBodyLen = 2 + 32 + 1 + 1 + 2 + 8 + 2 + 2 + extTotalLen; // n + 59
        int recordLen = 12 + hsBodyLen; // n + 71

        ByteArrayOutputStream pre = new ByteArrayOutputStream(27);
        // DTLS 1.2 record header (13 B)
        pre.write(0x16); pre.write(0xfe); pre.write(0xfd);
        pre.write(0x00); pre.write(0x00); // epoch 0
        for (int i = 0; i < 6; i++) pre.write(0x00); // seq 0
        pre.write((recordLen >>> 8) & 0xff); pre.write(recordLen & 0xff);
        // Handshake header (12 B)
        pre.write(0x01); // ClientHello
        pre.write((hsBodyLen >>> 16) & 0xff); pre.write((hsBodyLen >>> 8) & 0xff); pre.write(hsBodyLen & 0xff);
        pre.write(0x00); pre.write(0x00); // message_seq 0
        pre.write(0x00); pre.write(0x00); pre.write(0x00); // fragment_offset 0
        pre.write((hsBodyLen >>> 16) & 0xff); pre.write((hsBodyLen >>> 8) & 0xff); pre.write(hsBodyLen & 0xff);
        // client_version = DTLS 1.2 (2 B), followed by <t><r 28> (32 B random)
        pre.write(0xfe); pre.write(0xfd);

        ByteArrayOutputStream suf = new ByteArrayOutputStream(25 + n);
        suf.write(0x00); // session_id len 0
        suf.write(0x00); // cookie len 0
        suf.write(0x00); suf.write(0x08); // cipher_suites len 8
        suf.write(0xc0); suf.write(0x2b);
        suf.write(0xc0); suf.write(0x2f);
        suf.write(0xc0); suf.write(0x2c);
        suf.write(0xc0); suf.write(0x30);
        suf.write(0x01); suf.write(0x00); // compression null
        suf.write((extTotalLen >>> 8) & 0xff); suf.write(extTotalLen & 0xff);
        // server_name extension (0x0000)
        suf.write(0x00); suf.write(0x00);
        suf.write((sniExtLen >>> 8) & 0xff); suf.write(sniExtLen & 0xff);
        suf.write((sniListLen >>> 8) & 0xff); suf.write(sniListLen & 0xff);
        suf.write(0x00); // host_name
        suf.write((n >>> 8) & 0xff); suf.write(n & 0xff);
        suf.write(name, 0, n);

        return "<b 0x" + bytesToHexLower(pre.toByteArray()) + "><t><r 28><b 0x" + bytesToHexLower(suf.toByteArray()) + ">";
    }

    private static void appendAsciiCps(StringBuilder sb, String ascii) {
        sb.append("<b 0x").append(bytesToHexLower(ascii.getBytes(StandardCharsets.UTF_8))).append('>');
    }

    private static String bytesToHexLower(byte[] data) {
        final char[] hex = "0123456789abcdef".toCharArray();
        final char[] out = new char[data.length * 2];
        for (int i = 0; i < data.length; i++) {
            int v = data[i] & 0xff;
            out[i * 2] = hex[v >>> 4];
            out[i * 2 + 1] = hex[v & 0x0f];
        }
        return new String(out);
    }

    private static boolean isManagedAwgInterfaceKey(String keyLower) {
        return "jc".equals(keyLower) || "jmin".equals(keyLower) || "jmax".equals(keyLower)
            || "s1".equals(keyLower) || "s2".equals(keyLower) || "s3".equals(keyLower) || "s4".equals(keyLower)
            || "h1".equals(keyLower) || "h2".equals(keyLower) || "h3".equals(keyLower) || "h4".equals(keyLower)
            || "i1".equals(keyLower) || "i2".equals(keyLower) || "i3".equals(keyLower) || "i4".equals(keyLower) || "i5".equals(keyLower)
            || "contentpaddingaddition".equals(keyLower)
            || "rekeyaftertime".equals(keyLower)
            || "rekeytimeout".equals(keyLower)
            || "rejectaftertime".equals(keyLower)
            || "keepalivetimeout".equals(keyLower)
            || "maxhandshakeattempts".equals(keyLower)
            || "randomtrailers".equals(keyLower)
            || "disablecookies".equals(keyLower);
    }

    private static String replaceWarpObfuscation(String conf, WarpObfSpec spec) {
        if (spec == null || conf == null) return conf;
        StringBuilder out = new StringBuilder();
        String section = "";
        boolean injectedIface = false;
        boolean wroteKeepalive = false;
        for (String line : conf.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                if ("interface".equals(section) && !injectedIface) {
                    appendWarpObfSpec(out, spec);
                    injectedIface = true;
                }
                if ("peer".equals(section) && !wroteKeepalive && spec.keepalive > 0) {
                    out.append("PersistentKeepalive = ").append(spec.keepalive).append('\n');
                    wroteKeepalive = true;
                }
                section = trimmed.substring(1, trimmed.length() - 1).trim().toLowerCase(Locale.US);
                out.append(line).append('\n');
                continue;
            }
            int eq = trimmed.indexOf('=');
            if (eq > 0 && !trimmed.startsWith("#") && !trimmed.startsWith(";")) {
                String k = trimmed.substring(0, eq).trim().toLowerCase(Locale.US);
                if ("interface".equals(section) && isManagedAwgInterfaceKey(k)) {
                    continue;
                }
                if ("peer".equals(section) && "persistentkeepalive".equals(k) && spec.keepalive > 0) {
                    out.append("PersistentKeepalive = ").append(spec.keepalive).append('\n');
                    wroteKeepalive = true;
                    continue;
                }
            }
            out.append(line).append('\n');
        }
        if ("interface".equals(section) && !injectedIface) {
            appendWarpObfSpec(out, spec);
        }
        if ("peer".equals(section) && !wroteKeepalive && spec.keepalive > 0) {
            out.append("PersistentKeepalive = ").append(spec.keepalive).append('\n');
        }
        return out.toString();
    }

    private static void appendWarpObfSpec(StringBuilder sb, WarpObfSpec spec) {
        sb.append("Jc = ").append(spec.jc).append('\n');
        sb.append("Jmin = ").append(spec.jmin).append('\n');
        sb.append("Jmax = ").append(spec.jmax).append('\n');
        sb.append("S1 = 0\nS2 = 0\nS3 = 0\nS4 = 0\n");
        sb.append("H1 = 1\nH2 = 2\nH3 = 3\nH4 = 4\n");
        if (!TextUtils.isEmpty(spec.i1)) {
            sb.append("I1 = ").append(spec.i1).append('\n');
        }
        if (!TextUtils.isEmpty(spec.i2)) {
            sb.append("I2 = ").append(spec.i2).append('\n');
        }
        if (spec.awg31) {
            if (!TextUtils.isEmpty(spec.contentPadding)) {
                sb.append("ContentPaddingAddition = ").append(spec.contentPadding).append('\n');
            }
            if (!TextUtils.isEmpty(spec.rekeyAfterTime)) {
                sb.append("RekeyAfterTime = ").append(spec.rekeyAfterTime).append('\n');
            }
            if (!TextUtils.isEmpty(spec.rekeyTimeout)) {
                sb.append("RekeyTimeout = ").append(spec.rekeyTimeout).append('\n');
            }
            if (!TextUtils.isEmpty(spec.rejectAfterTime)) {
                sb.append("RejectAfterTime = ").append(spec.rejectAfterTime).append('\n');
            }
            if (!TextUtils.isEmpty(spec.keepaliveTimeout)) {
                sb.append("KeepaliveTimeout = ").append(spec.keepaliveTimeout).append('\n');
            }
            if (!TextUtils.isEmpty(spec.maxHandshakeAttempts)) {
                sb.append("MaxHandshakeAttempts = ").append(spec.maxHandshakeAttempts).append('\n');
            }
            // RandomTrailers must stay off for Cloudflare WARP (stock BoringTun requires exact 148-byte handshake).
            // DisableCookies is intentionally omitted on client WARP configs (it only affects inbound server initiation MAC2).
            sb.append("RandomTrailers = off\n");
        }
    }

    private static String replaceOrInsertMtu(String conf, int mtu) {
        Pattern p = Pattern.compile("(?im)^(\\s*MTU\\s*=\\s*)\\d+(\\s*)$");
        if (p.matcher(conf).find()) {
            return p.matcher(conf).replaceFirst("MTU = " + mtu);
        }
        StringBuilder out = new StringBuilder();
        boolean inserted = false;
        for (String line : conf.split("\\r?\\n", -1)) {
            out.append(line).append('\n');
            if (!inserted && "[interface]".equalsIgnoreCase(line.trim())) {
                out.append("MTU = ").append(mtu).append('\n');
                inserted = true;
            }
        }
        if (!inserted) {
            return "MTU = " + mtu + "\n" + conf;
        }
        return out.toString();
    }

    private static String replaceEndpoint(String conf, String newEndpoint) {
        return Pattern.compile("(?m)^(\\s*Endpoint\\s*=\\s*)\\S+(\\s*)$")
            .matcher(conf)
            .replaceFirst(Matcher.quoteReplacement("Endpoint = " + newEndpoint));
    }

    private static String replaceSimpleJunk(String conf, int[] junk) {
        StringBuilder out = new StringBuilder();
        boolean inIface = false;
        boolean injected = false;
        for (String line : conf.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                if (inIface && !injected) {
                    appendJunk(out, junk);
                    injected = true;
                }
                inIface = "[interface]".equalsIgnoreCase(trimmed);
                out.append(line).append('\n');
                continue;
            }
            if (inIface) {
                String low = trimmed.toLowerCase(Locale.US);
                if (low.startsWith("jc ") || low.startsWith("jc=")
                    || low.startsWith("jmin ") || low.startsWith("jmin=")
                    || low.startsWith("jmax ") || low.startsWith("jmax=")
                    || low.startsWith("i1 ") || low.startsWith("i1=")) {
                    continue;
                }
            }
            out.append(line).append('\n');
        }
        if (inIface && !injected) {
            appendJunk(out, junk);
        }
        return out.toString();
    }

    private static void appendJunk(StringBuilder sb, int[] junk) {
        sb.append("Jc = ").append(junk[0]).append('\n');
        sb.append("Jmin = ").append(junk[1]).append('\n');
        sb.append("Jmax = ").append(junk[2]).append('\n');
        if (junk[3] == 1) {
            sb.append("I1 = ").append(DEFAULT_I1).append('\n');
        }
    }

    public static final class WorkerProbeResult {
        public String domain;
        public String resolvedIps;
        public boolean dnsFailed;
        public boolean dnsPoisoned;
        public boolean byeDpiAvailable;
        public boolean dpiTested;
        public boolean chunkRelayOk;
        public int chunkRelayStatus;
        public String chunkRelayError;
        public String chunkRelayRevision;
        public String chunkRelayHubRevision;
        public String chunkRelayWorkerState;
        public long chunkRelayMs;
        public boolean legacyWsOk;
        public int legacyWsStatus;
        public String legacyWsError;
        public long legacyWsMs;
        public boolean legacyWs80Ok;
        public int legacyWs80Status;
        public String legacyWs80Error;
        public long legacyWs80Ms;
        // ByeDPI results (same domain, routed through embedded libiosgramdpi.so SOCKS5)
        public boolean dpiChunkRelayOk;
        public int dpiChunkRelayStatus;
        public String dpiChunkRelayError;
        public long dpiChunkRelayMs;
        public boolean dpiWs443Ok;
        public int dpiWs443Status;
        public String dpiWs443Error;
        public long dpiWs443Ms;
        public boolean dpiWs80Ok;
        public int dpiWs80Status;
        public String dpiWs80Error;
        public long dpiWs80Ms;
        // Clean Cloudflare Anycast IP probe result (only tested if domain paths all failed)
        public boolean edgeTested;
        public String edgeIp;
        public boolean edgeOk;
        public boolean edgeViaByeDpi;
        public boolean edgePort80;
        public String edgeTransport;
        public String edgeError;
        public long edgeMs;
        public boolean vpnWasActive;

        public String recTransport() {
            if (chunkRelayOk) return "chunk_relay";
            if (dpiChunkRelayOk) return "chunk_relay";
            if (legacyWsOk || legacyWs80Ok || dpiWs443Ok || dpiWs80Ok) return "legacy_websocket";
            if (edgeOk && edgeTransport != null) return edgeTransport;
            return null;
        }

        public boolean recUseByeDpi() {
            if (chunkRelayOk || legacyWsOk || legacyWs80Ok) return false;
            if (dpiChunkRelayOk || dpiWs443Ok || dpiWs80Ok) return true;
            return edgeOk && edgeViaByeDpi;
        }

        public boolean recPort80NoTls() {
            if (chunkRelayOk || dpiChunkRelayOk || legacyWsOk || dpiWs443Ok) return false;
            if (legacyWs80Ok || dpiWs80Ok) return true;
            return edgeOk && edgePort80;
        }

        public String recEdgeIp() {
            if (chunkRelayOk || dpiChunkRelayOk || legacyWsOk || dpiWs443Ok || legacyWs80Ok || dpiWs80Ok) {
                return "";
            }
            return edgeOk && edgeIp != null ? edgeIp : "";
        }

        public boolean hasWorkingRecommendation() {
            return recTransport() != null;
        }

        public String recommendationButtonLabel() {
            if (chunkRelayOk) {
                return IosgramConfig.t("Включить Chunk Relay", "Use Chunk Relay");
            }
            if (dpiChunkRelayOk) {
                return IosgramConfig.t("ByeDPI + Chunk Relay", "Use ByeDPI + Chunk Relay");
            }
            if (legacyWsOk) {
                return IosgramConfig.t("Включить WS (443)", "Use WS (443)");
            }
            if (dpiWs443Ok) {
                return IosgramConfig.t("ByeDPI + WS (443)", "Use ByeDPI + WS (443)");
            }
            if (legacyWs80Ok) {
                return IosgramConfig.t("Включить WS (порт 80)", "Use WS (port 80)");
            }
            if (dpiWs80Ok) {
                return IosgramConfig.t("ByeDPI + WS (порт 80)", "Use ByeDPI + WS (port 80)");
            }
            if (edgeOk) {
                String mode = "chunk_relay".equals(edgeTransport) ? "Chunk Relay" : (edgePort80 ? "WS:80" : "WS:443");
                return (edgeViaByeDpi ? "ByeDPI + " : "") + "CF IP + " + mode;
            }
            return null;
        }

        public String recommendedTransport() {
            return recTransport();
        }

        public boolean recommendsPort80NoTls() {
            return recPort80NoTls();
        }

        public String shortSummary() {
            if (hasWorkingRecommendation()) {
                return "OK (" + recommendationButtonLabel() + ")";
            }
            String cr = "CR:" + chunkRelayError;
            String ws = "WS443:" + legacyWsError + ", WS80:" + legacyWs80Error;
            if (byeDpiAvailable) {
                ws += ", DPI-CR:" + dpiChunkRelayError + ", DPI-WS:" + dpiWs443Error + "/" + dpiWs80Error;
            }
            return cr + ", " + ws;
        }

        private static void appendProbeLine(StringBuilder sb, String label, boolean ok, int status, String err, long ms, String extra) {
            sb.append(label).append(": ");
            if (ok) {
                sb.append("✓ ");
                if (status == 101) sb.append("HTTP 101, ");
                sb.append(ms).append(IosgramConfig.t(" мс", " ms"));
                if (!TextUtils.isEmpty(extra)) sb.append(' ').append(extra);
            } else {
                sb.append("✗ ").append(err != null ? err : "failed");
                if (status > 0) sb.append(" (HTTP ").append(status).append(')');
                if (!TextUtils.isEmpty(extra)) sb.append(' ').append(extra);
                if (ms > 0) sb.append(", ").append(ms).append(IosgramConfig.t(" мс", " ms"));
            }
            sb.append('\n');
        }

        private static boolean hasSpeakingKeyword(String host) {
            if (host == null) return false;
            String low = host.toLowerCase(Locale.US);
            return low.contains("tgproxy") || low.contains("tgws") || low.contains("telegram")
                || low.contains("mtproto") || low.startsWith("proxy.") || low.startsWith("proxy-");
        }

        public String detailedReport() {
            StringBuilder sb = new StringBuilder();
            sb.append("Worker: ").append(domain).append('\n');
            if (dnsFailed) {
                sb.append("DNS: ✗ ").append(IosgramConfig.t("не разрешился (NXDOMAIN / сбой DNS)", "failed (NXDOMAIN / DNS error)")).append('\n');
            } else if (!TextUtils.isEmpty(resolvedIps)) {
                sb.append("DNS: ").append(resolvedIps);
                if (dnsPoisoned) {
                    sb.append(" ⚠ ").append(IosgramConfig.t("похоже на заглушку", "looks poisoned"));
                }
                sb.append('\n');
            }
            if (vpnWasActive) {
                sb.append(IosgramConfig.t("⚠ Активен системный VPN — результат проверки отражает VPN, а не вашего оператора.\n",
                    "⚠ System VPN is active — check reflects VPN, not your ISP.\n"));
            }
            String crExtra = "";
            if (chunkRelayOk && !TextUtils.isEmpty(chunkRelayRevision)) {
                crExtra = "(" + chunkRelayRevision + ", " + chunkRelayHubRevision + ")";
            } else {
                StringBuilder ex = new StringBuilder();
                if (!TextUtils.isEmpty(chunkRelayWorkerState)) ex.append('[').append(chunkRelayWorkerState).append(']');
                if (!TextUtils.isEmpty(chunkRelayRevision)) {
                    if (ex.length() > 0) ex.append(' ');
                    ex.append("rev=").append(chunkRelayRevision);
                }
                crExtra = ex.toString();
            }
            sb.append(IosgramConfig.t("— Напрямую:\n", "— Direct:\n"));
            appendProbeLine(sb, "Chunk Relay (443)", chunkRelayOk, chunkRelayStatus, chunkRelayError, chunkRelayMs, crExtra);
            appendProbeLine(sb, "WebSocket WSS (443 /apiws)", legacyWsOk, legacyWsStatus, legacyWsError, legacyWsMs, null);
            appendProbeLine(sb, "WebSocket WS (80 /apiws)", legacyWs80Ok, legacyWs80Status, legacyWs80Error, legacyWs80Ms, null);

            if (byeDpiAvailable && dpiTested) {
                sb.append(IosgramConfig.t("— Через встроенный ByeDPI:\n", "— Via built-in ByeDPI:\n"));
                appendProbeLine(sb, "Chunk Relay (443)", dpiChunkRelayOk, dpiChunkRelayStatus, dpiChunkRelayError, dpiChunkRelayMs, null);
                appendProbeLine(sb, "WebSocket WSS (443 /apiws)", dpiWs443Ok, dpiWs443Status, dpiWs443Error, dpiWs443Ms, null);
                appendProbeLine(sb, "WebSocket WS (80 /apiws)", dpiWs80Ok, dpiWs80Status, dpiWs80Error, dpiWs80Ms, null);
            }
            if (edgeTested) {
                sb.append(IosgramConfig.t("— Прямой Cloudflare Anycast IP:\n", "— Direct Cloudflare Anycast IP:\n"));
                if (edgeOk) {
                    String mode = "chunk_relay".equals(edgeTransport) ? "Chunk Relay 443" : (edgePort80 ? "WS 80" : "WSS 443");
                    sb.append("✓ ").append(edgeIp).append(" (").append(mode)
                        .append(edgeViaByeDpi ? ", ByeDPI" : ", direct").append("), ")
                        .append(edgeMs).append(IosgramConfig.t(" мс\n", " ms\n"));
                } else {
                    sb.append("✗ ").append(edgeError != null ? edgeError : "timeout")
                        .append(" (").append(edgeMs).append(IosgramConfig.t(" мс)\n", " ms)\n"));
                }
            }

            if (dpiChunkRelayOk || dpiWs443Ok || dpiWs80Ok) {
                sb.append(IosgramConfig.t(
                    "Подсказка: напрямую оператор режет workers.dev, но через встроенный ByeDPI Worker отвечает! Нажмите кнопку ниже, чтобы применить.",
                    "Hint: direct access to workers.dev is blocked, but embedded ByeDPI reaches the Worker! Tap the button below to apply."));
            } else if (edgeOk) {
                sb.append(IosgramConfig.t(
                    "Подсказка: оператор блокирует DNS/IP вашего workers.dev, но чистый Cloudflare IP (" + edgeIp + ") работает! Нажмите кнопку ниже, чтобы применить.",
                    "Hint: ISP blocks your workers.dev DNS/IP, but clean Cloudflare IP (" + edgeIp + ") works! Tap the button below to apply."));
            } else if (legacyWs80Ok && !legacyWsOk && !chunkRelayOk) {
                sb.append(IosgramConfig.t(
                    "Подсказка: оператор блокирует TLS (443), но порт 80 работает! Нажмите кнопку ниже.",
                    "Hint: ISP blocks TLS (443), but port 80 works! Tap the button below."));
            } else if ("missing_chunk_relay_binding".equals(chunkRelayError) || "missing_chunk_relay_binding".equals(dpiChunkRelayError)) {
                sb.append(IosgramConfig.t(
                    "Подсказка: в Cloudflare Dashboard не подключён Durable Object binding CHUNK_RELAY (Regstar2 dashboard-worker.js).",
                    "Hint: Durable Object binding CHUNK_RELAY is missing in Cloudflare Dashboard."));
            } else if ("do_quota_exhausted".equals(chunkRelayError) || "do_quota_exhausted".equals(dpiChunkRelayError)) {
                sb.append(IosgramConfig.t(
                    "Подсказка: дневной лимит Durable Objects исчерпан (do-quota-exhausted).",
                    "Hint: Durable Objects daily quota exhausted (do-quota-exhausted)."));
            } else if ("revision_mismatch".equals(chunkRelayError) || "revision_mismatch".equals(dpiChunkRelayError)) {
                sb.append(IosgramConfig.t(
                    "Подсказка: устаревший скрипт Worker — нужен chunk-relay-mtproto-v10.",
                    "Hint: outdated Worker script — requires chunk-relay-mtproto-v10."));
            } else if (legacyWsOk && !chunkRelayOk) {
                sb.append(IosgramConfig.t(
                    "Подсказка: на этом адресе скрипт Flowseal WebSocket (/apiws), а не Chunk Relay.",
                    "Hint: this Worker runs Flowseal WebSocket (/apiws), not Chunk Relay."));
            } else if (chunkRelayOk && !legacyWsOk) {
                sb.append(IosgramConfig.t(
                    "Подсказка: на этом адресе Regstar2 Chunk Relay v10.",
                    "Hint: this Worker runs Regstar2 Chunk Relay v10."));
            } else if (!hasWorkingRecommendation()) {
                if (dnsFailed || dnsPoisoned) {
                    sb.append(IosgramConfig.t(
                        "Подсказка: DNS-запрос к " + domain + " заблокирован или подменён оператором. Даже при прямом IP ТСПУ может резать *.workers.dev — лучше привязать нейтральный собственный домен в Cloudflare или сменить пресет ByeDPI.",
                        "Hint: DNS lookup for " + domain + " failed or is poisoned. If clean Cloudflare IPs also fail, attach a neutral custom domain in Cloudflare or switch ByeDPI preset."));
                } else {
                    sb.append(IosgramConfig.t(
                        "Подсказка: оператор/ТСПУ блокирует соединения к *.workers.dev и напрямую, и с текущим пресетом ByeDPI. Попробуйте сменить пресет ByeDPI (Настройки → Источники музыки / DPI) или привязать собственный домен в Cloudflare.",
                        "Hint: ISP/DPI drops *.workers.dev both directly and with the current ByeDPI preset. Try another ByeDPI preset or attach a custom domain in Cloudflare."));
                }
            }
            if (!hasWorkingRecommendation() && hasSpeakingKeyword(domain)) {
                sb.append('\n').append(IosgramConfig.t(
                    "⚠ Имя «" + domain + "» содержит ключевое слово (tgproxy/proxy/tg) — некоторые сети фильтруют такие имена по SNI и HTTP Host. Переименуйте Worker в нейтральное слово (например, notes-sync).",
                    "⚠ Hostname «" + domain + "» contains a keyword (tgproxy/proxy/tg) that some DPI filters block by SNI/Host. Rename the Worker to a neutral name."));
            }
            return sb.toString().trim();
        }
    }

    private static String classifyStageError(String stage, Throwable e) {
        if (e instanceof java.net.UnknownHostException) return "dns_fail";
        if (e instanceof SocketTimeoutException) return stage + "_timeout";
        String msg = e.getMessage() != null ? e.getMessage().toLowerCase(Locale.US) : "";
        if (msg.contains("socks5_rep_4") || msg.contains("no such host") || msg.contains("eai_noname")) return "dns_fail";
        if (msg.contains("reset") || msg.contains("broken pipe")) return stage + "_reset";
        if (msg.contains("refused")) return stage + "_refused";
        if (msg.contains("eof") || e instanceof EOFException) return stage + "_eof";
        if (e instanceof javax.net.ssl.SSLHandshakeException || e instanceof javax.net.ssl.SSLException) return "tls_fail";
        return stage + "_" + e.getClass().getSimpleName();
    }

    private static boolean isPoisonedIp(String ip) {
        if (ip == null) return false;
        return ip.equals("0.0.0.0") || ip.startsWith("127.") || ip.equals("::") || ip.equals("::1")
            || ip.startsWith("10.") || ip.startsWith("192.168.");
    }

    private static void probeChunkRelayOne(String connectHost, String domain, String dst, int socksPort, int timeoutMs,
                                           boolean[] outOk, int[] outStatus, String[] outErr, String[] outMeta, long[] outMs) {
        final long t0 = SystemClock.elapsedRealtime();
        final String sid = "diag_" + java.util.UUID.randomUUID().toString().replace("-", "");
        final String q = "sid=" + sid + "&dst=" + dst;
        boolean opened = false;
        final String[] stg = new String[]{"tcp"};
        try {
            int[] st = new int[1];
            String[] hdrs = new String[3];
            chunkRelaySocketReq(connectHost, domain, "/chunk-relay/open?" + q, "POST", socksPort, timeoutMs, st, hdrs, stg);
            outStatus[0] = st[0];
            if (outMeta != null && outMeta.length >= 3) {
                outMeta[0] = hdrs[0];
                outMeta[1] = hdrs[1];
                outMeta[2] = hdrs[2];
            }
            opened = st[0] == 204;
            String err = classifyChunkRelayProbe(st[0], 204, 204, hdrs);
            if (err == null) {
                chunkRelaySocketReq(connectHost, domain, "/chunk-relay/up?" + q + "&seq=0", "POST", socksPort, Math.min(timeoutMs, 3000), st, hdrs, stg);
                outStatus[0] = st[0];
                err = classifyChunkRelayProbe(st[0], 400, 400, hdrs);
            }
            if (err == null) {
                chunkRelaySocketReq(connectHost, domain, "/chunk-relay/down?" + q + "&ack=0&wait=0", "GET", socksPort, Math.min(timeoutMs, 3000), st, hdrs, stg);
                outStatus[0] = st[0];
                err = classifyChunkRelayProbe(st[0], 204, 200, hdrs);
            }
            if (err == null) {
                outOk[0] = true;
                outErr[0] = "none";
            } else {
                outErr[0] = err;
            }
        } catch (Throwable e) {
            outErr[0] = classifyStageError(stg[0], e);
        }
        if (opened) {
            try {
                chunkRelaySocketReq(connectHost, domain, "/chunk-relay/close?" + q, "GET", socksPort, 1500, new int[1], new String[3], new String[]{"tcp"});
            } catch (Throwable ignore) {}
        }
        outMs[0] = Math.max(0L, SystemClock.elapsedRealtime() - t0);
    }

    private static void chunkRelaySocketReq(String connectHost, String domain, String path, String method, int socksPort, int timeoutMs,
                                            int[] outStatus, String[] outHdrs, String[] outStage) throws Exception {
        Socket raw = null;
        SSLSocket tls = null;
        try {
            outStage[0] = "tcp";
            if (socksPort > 0) {
                raw = openSocks5RawSocket(socksPort, connectHost, 443, timeoutMs);
            } else {
                raw = new Socket();
                raw.connect(new InetSocketAddress(connectHost, 443), timeoutMs);
                raw.setSoTimeout(timeoutMs);
            }
            outStage[0] = "tls";
            SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
            tls = (SSLSocket) factory.createSocket(raw, domain, 443, true);
            tls.setSoTimeout(timeoutMs);
            SSLParameters params = tls.getSSLParameters();
            if (Build.VERSION.SDK_INT >= 24) {
                params.setServerNames(Collections.singletonList(new SNIHostName(domain)));
            }
            params.setEndpointIdentificationAlgorithm("HTTPS");
            tls.setSSLParameters(params);
            tls.startHandshake();
            outStage[0] = "http";
            StringBuilder req = new StringBuilder();
            req.append(method).append(' ').append(path).append(" HTTP/1.1\r\n")
                .append("Host: ").append(domain).append("\r\n")
                .append("Cache-Control: no-store\r\n")
                .append("Connection: close\r\n");
            if ("POST".equals(method)) {
                req.append("Content-Length: 0\r\n");
            }
            req.append("\r\n");
            OutputStream out = tls.getOutputStream();
            out.write(req.toString().getBytes(StandardCharsets.US_ASCII));
            out.flush();
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(tls.getInputStream(), StandardCharsets.US_ASCII));
            String statusLine = br.readLine();
            if (statusLine == null) throw new EOFException("empty http status");
            String[] parts = statusLine.split(" ");
            if (parts.length > 1) outStatus[0] = Utilities.parseInt(parts[1]).intValue();
            for (int i = 0; i < 48; i++) {
                String ln = br.readLine();
                if (ln == null || ln.isEmpty()) break;
                int c = ln.indexOf(':');
                if (c > 0) {
                    String k = ln.substring(0, c).trim().toLowerCase(Locale.US);
                    String v = ln.substring(c + 1).trim();
                    if ("x-tgws-chunk-relay-revision".equals(k)) outHdrs[0] = v;
                    else if ("x-tgws-relay-hub-revision".equals(k)) outHdrs[1] = v;
                    else if ("x-tgws-worker-state".equals(k)) outHdrs[2] = v;
                }
            }
        } finally {
            if (tls != null) {
                try { tls.close(); } catch (Throwable ignore) {}
            } else if (raw != null) {
                try { raw.close(); } catch (Throwable ignore) {}
            }
        }
    }

    private static void probeLegacyWsOne(String connectHost, String domain, String dst, boolean useTls, int socksPort, int timeoutMs,
                                         boolean[] outOk, int[] outStatus, String[] outErr, long[] outMs) {
        final long t0 = SystemClock.elapsedRealtime();
        Socket raw = null;
        SSLSocket tls = null;
        String stage = "tcp";
        try {
            byte[] kb = new byte[16];
            new SecureRandom().nextBytes(kb);
            String wsKey = android.util.Base64.encodeToString(kb, android.util.Base64.NO_WRAP);
            int port = useTls ? 443 : 80;
            if (socksPort > 0) {
                raw = openSocks5RawSocket(socksPort, connectHost, port, timeoutMs);
            } else {
                raw = new Socket();
                raw.connect(new InetSocketAddress(connectHost, port), timeoutMs);
                raw.setSoTimeout(timeoutMs);
            }
            InputStream in;
            OutputStream out;
            if (useTls) {
                stage = "tls";
                SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
                tls = (SSLSocket) factory.createSocket(raw, domain, 443, true);
                tls.setSoTimeout(timeoutMs);
                SSLParameters params = tls.getSSLParameters();
                if (Build.VERSION.SDK_INT >= 24) {
                    params.setServerNames(Collections.singletonList(new SNIHostName(domain)));
                }
                params.setEndpointIdentificationAlgorithm("HTTPS");
                tls.setSSLParameters(params);
                tls.startHandshake();
                in = tls.getInputStream();
                out = tls.getOutputStream();
            } else {
                in = raw.getInputStream();
                out = raw.getOutputStream();
            }
            stage = "http";
            String req = "GET /apiws?dst=" + dst + " HTTP/1.1\r\n"
                + "Host: " + domain + "\r\n"
                + "Upgrade: websocket\r\nConnection: Upgrade\r\n"
                + "Sec-WebSocket-Key: " + wsKey + "\r\n"
                + "Sec-WebSocket-Version: 13\r\n\r\n";
            out.write(req.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(in, StandardCharsets.US_ASCII));
            String statusLine = br.readLine();
            if (statusLine == null) {
                outErr[0] = "incomplete_upgrade";
            } else {
                String[] parts = statusLine.split(" ");
                if (parts.length > 1) outStatus[0] = Utilities.parseInt(parts[1]).intValue();
                String accept = null;
                boolean hasUpgrade = false;
                for (int i = 0; i < 40; i++) {
                    String ln = br.readLine();
                    if (ln == null || ln.isEmpty()) break;
                    int c = ln.indexOf(':');
                    if (c > 0) {
                        String k = ln.substring(0, c).trim().toLowerCase(Locale.US);
                        String v = ln.substring(c + 1).trim();
                        if ("sec-websocket-accept".equals(k)) accept = v;
                        if ("upgrade".equals(k) && v.toLowerCase(Locale.US).contains("websocket")) hasUpgrade = true;
                    }
                }
                MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
                String expectedAccept = android.util.Base64.encodeToString(
                    sha1.digest((wsKey + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)),
                    android.util.Base64.NO_WRAP);
                if (outStatus[0] == 101 && hasUpgrade && expectedAccept.equals(accept)) {
                    outOk[0] = true;
                    outErr[0] = "none";
                } else {
                    outErr[0] = "incompatible_protocol";
                }
            }
        } catch (Throwable e) {
            outErr[0] = classifyStageError(stage, e);
        } finally {
            if (tls != null) {
                try { tls.close(); } catch (Throwable ignore) {}
            } else if (raw != null) {
                try { raw.close(); } catch (Throwable ignore) {}
            }
        }
        outMs[0] = Math.max(0L, SystemClock.elapsedRealtime() - t0);
    }

    /**
     * Stage-aware CF Worker diagnostics: checks DNS, direct (Chunk Relay 443, WSS 443, WS 80),
     * embedded ByeDPI SOCKS5, and clean Cloudflare Anycast IPv4 bypasses.
     */
    public static WorkerProbeResult probeWorker(String rawDomain) {
        WorkerProbeResult r = new WorkerProbeResult();
        ArrayList<String> list = parseHostList(rawDomain);
        if (list.isEmpty()) {
            r.domain = "";
            r.chunkRelayError = "empty_domain";
            r.legacyWsError = "empty_domain";
            return r;
        }
        final String domain = list.get(0);
        r.domain = domain;
        r.vpnWasActive = IosgramVpnProxyGuard.isVpnActive();
        final String dst = "149.154.167.51:443";

        // 0. DNS lookup check (prefer IPv4 to avoid broken cellular IPv6 blackholes)
        String firstV4 = null;
        try {
            java.net.InetAddress[] addrs = java.net.InetAddress.getAllByName(domain);
            if (addrs == null || addrs.length == 0) {
                r.dnsFailed = true;
            } else {
                ArrayList<String> shown = new ArrayList<>();
                for (java.net.InetAddress a : addrs) {
                    String ip = a.getHostAddress();
                    if (ip == null) continue;
                    if (isPoisonedIp(ip)) r.dnsPoisoned = true;
                    if (firstV4 == null && a instanceof java.net.Inet4Address) firstV4 = ip;
                    if (shown.size() < 2) shown.add(ip);
                }
                r.resolvedIps = TextUtils.join(", ", shown);
            }
        } catch (Throwable e) {
            r.dnsFailed = true;
        }

        final String directTarget = firstV4 != null ? firstV4 : domain;
        if (r.dnsFailed) {
            r.chunkRelayError = "dns_fail";
            r.legacyWsError = "dns_fail";
            r.legacyWs80Error = "dns_fail";
        } else {
            boolean[] ok = new boolean[1];
            int[] st = new int[1];
            String[] er = new String[1];
            String[] meta = new String[3];
            long[] ms = new long[1];
            probeChunkRelayOne(directTarget, domain, dst, 0, 3500, ok, st, er, meta, ms);
            r.chunkRelayOk = ok[0]; r.chunkRelayStatus = st[0]; r.chunkRelayError = er[0]; r.chunkRelayMs = ms[0];
            r.chunkRelayRevision = meta[0]; r.chunkRelayHubRevision = meta[1]; r.chunkRelayWorkerState = meta[2];

            ok[0] = false; st[0] = 0; er[0] = null; ms[0] = 0;
            probeLegacyWsOne(directTarget, domain, dst, true, 0, 3500, ok, st, er, ms);
            r.legacyWsOk = ok[0]; r.legacyWsStatus = st[0]; r.legacyWsError = er[0]; r.legacyWsMs = ms[0];

            ok[0] = false; st[0] = 0; er[0] = null; ms[0] = 0;
            probeLegacyWsOne(directTarget, domain, dst, false, 0, 3200, ok, st, er, ms);
            r.legacyWs80Ok = ok[0]; r.legacyWs80Status = st[0]; r.legacyWs80Error = er[0]; r.legacyWs80Ms = ms[0];
        }

        // B. Embedded ByeDPI probe (only if direct didn't already give full TLS success)
        int dpiPort = 0;
        if (!IosgramDpiBypass.isProbeMode()) {
            try {
                dpiPort = IosgramDpiBypass.ensureByeDpiPort();
            } catch (Throwable ignore) {
            }
        }
        r.byeDpiAvailable = dpiPort > 0;
        if (dpiPort > 0 && !r.chunkRelayOk && !r.legacyWsOk && !r.dnsFailed) {
            r.dpiTested = true;
            boolean[] ok = new boolean[1];
            int[] st = new int[1];
            String[] er = new String[1];
            long[] ms = new long[1];
            probeChunkRelayOne(directTarget, domain, dst, dpiPort, 3800, ok, st, er, null, ms);
            r.dpiChunkRelayOk = ok[0]; r.dpiChunkRelayStatus = st[0]; r.dpiChunkRelayError = er[0]; r.dpiChunkRelayMs = ms[0];

            ok[0] = false; st[0] = 0; er[0] = null; ms[0] = 0;
            probeLegacyWsOne(directTarget, domain, dst, true, dpiPort, 3800, ok, st, er, ms);
            r.dpiWs443Ok = ok[0]; r.dpiWs443Status = st[0]; r.dpiWs443Error = er[0]; r.dpiWs443Ms = ms[0];

            ok[0] = false; st[0] = 0; er[0] = null; ms[0] = 0;
            probeLegacyWsOne(directTarget, domain, dst, false, dpiPort, 3200, ok, st, er, ms);
            r.dpiWs80Ok = ok[0]; r.dpiWs80Status = st[0]; r.dpiWs80Error = er[0]; r.dpiWs80Ms = ms[0];
        } else if (dpiPort > 0 && r.dnsFailed) {
            r.dpiChunkRelayError = "dns_fail";
            r.dpiWs443Error = "dns_fail";
            r.dpiWs80Error = "dns_fail";
        }

        // C. Clean Cloudflare Anycast IPv4 bypass probe if normal domain paths all failed
        if (!r.hasWorkingRecommendation()) {
            r.edgeTested = true;
            final long te0 = SystemClock.elapsedRealtime();
            String customEdge = workerEdgeIp();
            ArrayList<String> edges = new ArrayList<>();
            if (!TextUtils.isEmpty(customEdge) && parseIpv4Bytes(customEdge) != null) edges.add(customEdge);
            for (String ip : CF_ANYCAST_EDGE_IPS) {
                if (!edges.contains(ip) && !ip.equals(firstV4)) edges.add(ip);
            }
            int limit = Math.min(3, edges.size());
            String lastEdgeErr = "timeout";
            int testSocks = dpiPort > 0 ? dpiPort : 0;
            edgeLoop:
            for (int i = 0; i < limit; i++) {
                String cfIp = edges.get(i);
                int[] portsToTry = testSocks > 0 ? new int[]{testSocks, 0} : new int[]{0};
                for (int sp : portsToTry) {
                    boolean[] ok = new boolean[1];
                    int[] st = new int[1];
                    String[] er = new String[1];
                    long[] ms = new long[1];
                    probeLegacyWsOne(cfIp, domain, dst, true, sp, 2600, ok, st, er, ms);
                    if (ok[0]) {
                        r.edgeOk = true; r.edgeIp = cfIp; r.edgeViaByeDpi = sp > 0;
                        r.edgePort80 = false; r.edgeTransport = "legacy_websocket"; r.edgeError = "none";
                        break edgeLoop;
                    }
                    // If server responded with non-101 HTTP status on 443, Worker IS reachable — check Chunk Relay!
                    if (st[0] > 0 && "incompatible_protocol".equals(er[0])) {
                        boolean[] cok = new boolean[1]; int[] cst = new int[1]; String[] cer = new String[1]; long[] cms = new long[1];
                        probeChunkRelayOne(cfIp, domain, dst, sp, 2800, cok, cst, cer, null, cms);
                        if (cok[0]) {
                            r.edgeOk = true; r.edgeIp = cfIp; r.edgeViaByeDpi = sp > 0;
                            r.edgePort80 = false; r.edgeTransport = "chunk_relay"; r.edgeError = "none";
                            break edgeLoop;
                        }
                        lastEdgeErr = cer[0];
                    } else if (er[0] != null) {
                        lastEdgeErr = er[0];
                    }
                    ok[0] = false; st[0] = 0; er[0] = null; ms[0] = 0;
                    probeLegacyWsOne(cfIp, domain, dst, false, sp, 2200, ok, st, er, ms);
                    if (ok[0]) {
                        r.edgeOk = true; r.edgeIp = cfIp; r.edgeViaByeDpi = sp > 0;
                        r.edgePort80 = true; r.edgeTransport = "legacy_websocket"; r.edgeError = "none";
                        break edgeLoop;
                    }
                }
            }
            if (!r.edgeOk) r.edgeError = lastEdgeErr;
            r.edgeMs = Math.max(0L, SystemClock.elapsedRealtime() - te0);
        }
        return r;
    }

    private static String classifyChunkRelayProbe(int status, int exp1, int exp2, String[] hdrs) {
        if (status == 404 || status == 405 || status == 101) return "incompatible_protocol";
        if (status >= 500) {
            if ("do-quota-exhausted".equals(hdrs[2])) return "do_quota_exhausted";
            if ("missing-chunk-relay-binding".equals(hdrs[2])) return "missing_chunk_relay_binding";
            return "worker_server_error";
        }
        if (TextUtils.isEmpty(hdrs[0]) || TextUtils.isEmpty(hdrs[1])) return "incompatible_protocol";
        if (!"chunk-relay-mtproto-v10".equals(hdrs[0]) || !"relay-hub-v1".equals(hdrs[1])) return "revision_mismatch";
        if (status == 409) return "sequence_conflict";
        if (status == 410) return "session_lost";
        if (status != exp1 && status != exp2) return "unexpected_http_status";
        return null;
    }



    private static String unwrapAmneziaLastConfig(String value) {
        if (TextUtils.isEmpty(value)) return null;
        String s = value.trim();
        if (s.startsWith("\uFEFF")) s = s.substring(1).trim();
        if (looksLikeWgConf(s)) return s;
        if (s.startsWith("{")) {
            try {
                JSONObject obj = new JSONObject(s);
                String nested = obj.optString("config", "").trim();
                if (looksLikeWgConf(nested)) return nested;
                String lc = obj.optString("last_config", "").trim();
                if (!lc.isEmpty() && !lc.equals(s)) {
                    String inner = unwrapAmneziaLastConfig(lc);
                    if (inner != null) return inner;
                }
            } catch (Throwable ignore) {
            }
        }
        return null;
    }

    private static String extractConfFromAmneziaJson(String jsonText) {
        if (TextUtils.isEmpty(jsonText)) return null;
        try {
            JSONObject root = new JSONObject(jsonText.trim());
            org.json.JSONArray containers = root.optJSONArray("containers");
            if (containers != null) {
                for (int i = 0; i < containers.length(); i++) {
                    JSONObject c = containers.optJSONObject(i);
                    if (c == null) continue;
                    JSONObject awg = c.optJSONObject("awg");
                    if (awg != null) {
                        String found = unwrapAmneziaLastConfig(awg.optString("last_config", ""));
                        if (found != null) return found;
                    }
                    JSONObject wg = c.optJSONObject("wireguard");
                    if (wg != null) {
                        String found = unwrapAmneziaLastConfig(wg.optString("last_config", ""));
                        if (found != null) return found;
                    }
                }
            }
            String topLc = unwrapAmneziaLastConfig(root.optString("last_config", ""));
            if (topLc != null) return topLc;
            return unwrapAmneziaLastConfig(root.optString("config", ""));
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static boolean looksLikeWgConf(String text) {
        if (TextUtils.isEmpty(text)) return false;
        String low = text.toLowerCase(Locale.US);
        return low.contains("[interface]") && low.contains("privatekey") && low.contains("[peer]");
    }

    /**
     * Extracts a WireGuard / AmneziaWG INI config from raw .conf text, Amnezia JSON export,
     * or an AmneziaVPN/AmneziaWG vpn:// link (base64url + optional Qt qCompress 4-byte length + zlib).
     */
    private static String extractAmneziaWgConfig(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.startsWith("\uFEFF")) s = s.substring(1).trim();
        if (s.isEmpty()) return null;
        if (looksLikeWgConf(s)) {
            return s.replace("\r\n", "\n").replace('\r', '\n');
        }
        if (s.startsWith("{")) {
            String fromJson = extractConfFromAmneziaJson(s);
            return fromJson != null ? fromJson.replace("\r\n", "\n").replace('\r', '\n') : null;
        }
        int vpnIdx = s.toLowerCase(Locale.US).indexOf("vpn://");
        if (vpnIdx >= 0) {
            String payload = s.substring(vpnIdx + 6).replaceAll("\\s+", "");
            if (payload.isEmpty()) return null;
            byte[] decoded = null;
            try {
                decoded = android.util.Base64.decode(payload, android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP);
            } catch (Throwable ignore) {
                try {
                    decoded = android.util.Base64.decode(payload, android.util.Base64.DEFAULT);
                } catch (Throwable ignore2) {
                    return null;
                }
            }
            if (decoded == null || decoded.length < 2) return null;
            String text = null;
            if (decoded.length >= 6 && (decoded[4] & 0xff) == 0x78) {
                java.util.zip.Inflater inf = new java.util.zip.Inflater();
                try {
                    inf.setInput(decoded, 4, decoded.length - 4);
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[2048];
                    int total = 0;
                    while (!inf.finished()) {
                        int n = inf.inflate(buf);
                        if (n <= 0) break;
                        total += n;
                        if (total > 256 * 1024) return null;
                        bos.write(buf, 0, n);
                    }
                    text = bos.toString("UTF-8");
                } catch (Throwable ignore) {
                    return null;
                } finally {
                    inf.end();
                }
            } else {
                text = new String(decoded, StandardCharsets.UTF_8);
            }
            if (!TextUtils.isEmpty(text)) {
                text = text.trim();
                if (looksLikeWgConf(text)) return text.replace("\r\n", "\n").replace('\r', '\n');
                String fromJson = extractConfFromAmneziaJson(text);
                if (fromJson != null) return fromJson.replace("\r\n", "\n").replace('\r', '\n');
            }
        }
        return null;
    }

    public static String importWarpProfile(String str) {
        if (str != null) {
            try {
                final String extracted = extractAmneziaWgConfig(str);
                if (extracted != null) {
                    if (!ensureLoaded()) {
                        return IosgramConfig.t("Ядро прокси не загрузилось", "Proxy core failed to load");
                    }
                    final String normalized = extracted.trim() + "\n";
                    final File fileWarpConfigFile = warpConfigFile();
                    final File file = new File(fileWarpConfigFile.getParentFile(), "iosgram_warp.import.conf");
                    write(file, normalized);
                    final String detailErr;
                    try {
                        synchronized (WARP_NATIVE_LOCK) {
                            detailErr = validateWarpDetailLocked(file.getAbsolutePath());
                        }
                    } finally {
                        file.delete();
                    }
                    if (detailErr != null) {
                        return IosgramConfig.t("Профиль не прошёл проверку: ", "Profile failed validation: ") + detailErr;
                    }
                    write(fileWarpConfigFile, normalized);
                    clearPromotedWarpSafe();
                    resetWarpIfStoppedLocked();
                    String endpoint = "";
                    int parsedMtu = DEFAULT_WARP_MTU;
                    boolean hasMtu = false;
                    for (String line : normalized.split("\n")) {
                        String trimmed = line.trim();
                        if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) continue;
                        int eq = trimmed.indexOf('=');
                        if (eq <= 0) continue;
                        String k = trimmed.substring(0, eq).trim().toLowerCase(Locale.US);
                        String v = trimmed.substring(eq + 1).trim();
                        if ("endpoint".equals(k) && !v.isEmpty()) {
                            endpoint = v;
                        } else if ("mtu".equals(k)) {
                            try {
                                int m = Integer.parseInt(v);
                                if (m >= 576 && m <= 1500) {
                                    parsedMtu = m;
                                    hasMtu = true;
                                }
                            } catch (Throwable ignore) {
                            }
                        }
                    }
                    // Preserve imported standalone configs verbatim (like AmneziaWG): pin endpoint as manual
                    // and lock obfuscation/MTU against automatic watchdog rewriting until user runs auto-tune.
                    SharedPreferences.Editor ed = prefs().edit()
                        .putString("warp_endpoint", endpoint)
                        .putString(KEY_WARP_ENDPOINT_MODE, endpoint.isEmpty() ? "auto" : "manual")
                        .putInt("warp_mtu", parsedMtu)
                        .putBoolean(KEY_WARP_MTU_MANUAL, hasMtu)
                        .putString(KEY_WARP_OBF_ACTIVE, IosgramConfig.t("свой профиль", "custom profile"))
                        .putLong("warp_created", System.currentTimeMillis())
                        .putBoolean("warp_imported", true)
                        .putBoolean(KEY_WARP_IMPORTED_LOCKED, true)
                        .remove("warp_verified")
                        .remove(KEY_WARP_COLO)
                        .remove(KEY_WARP_LAST_GOOD);
                    if (endpoint.isEmpty()) {
                        ed.remove(KEY_WARP_MANUAL_ENDPOINT);
                    } else {
                        ed.putString(KEY_WARP_MANUAL_ENDPOINT, endpoint);
                    }
                    ed.apply();
                    clearWarpStalledEndpoints();
                    return null;
                }
            } catch (Throwable th) {
                FileLog.e(th);
                return th.getMessage() == null ? th.getClass().getSimpleName() : th.getMessage();
            }
        }
        return IosgramConfig.t(
            "Не найден профиль WireGuard/AmneziaWG (.conf, vpn:// или JSON)",
            "No WireGuard/AmneziaWG profile found (.conf, vpn:// or JSON)");
    }

    public static void deleteWarpProfile() {
        warpConfigFile().delete();
        clearPromotedWarpSafe();
        prefs().edit()
            .remove("warp_endpoint")
            .remove(KEY_WARP_ENDPOINT_MODE)
            .remove(KEY_WARP_MANUAL_ENDPOINT)
            .remove(KEY_WARP_OBF_ACTIVE)
            .remove(KEY_WARP_IMPORTED_LOCKED)
            .remove(KEY_WARP_COLO)
            .remove(KEY_WARP_MTU_MANUAL)
            .remove(KEY_WARP_LAST_GOOD)
            .remove("warp_created")
            .remove("warp_imported")
            .remove("warp_verified")
            .apply();
        clearWarpStalledEndpoints();
        sLastWarpConfigureRc = -1;
        sLastWarpConfigureEndpoint = "";
        if (loaded && !running) {
            synchronized (WARP_NATIVE_LOCK) {
                try {
                    nativeResetWarp();
                } catch (Throwable unused) {
                }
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
        // Phase 13: kept as no-op matching upstream Regstar2 (awg_warp_dialer.go resolves hostnames natively).
        // Previously rewrote engage.cloudflareclient.com to 162.159.195.1:2408 on every start, breaking valid profiles.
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
        sb.append("\nMTU = ");
        sb.append(warpMtu());
        sb.append("\nJc = ");
        sb.append(iArr[0]);
        sb.append("\nJmin = ");
        sb.append(iArr[1]);
        sb.append("\nJmax = ");
        sb.append(iArr[2]);
        sb.append('\n');
        if (iArr[3] == 1) {
            sb.append("I1 = <b 0x000100002112a442><r 12>\n");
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
        String[] hosts = {WARP_API, "104.16.123.96", "104.16.124.96", "162.159.192.1"};
        int dpiPort = 0;
        if (!IosgramDpiBypass.isProbeMode()) {
            try {
                dpiPort = IosgramDpiBypass.ensureByeDpiPort();
            } catch (Throwable ignore) {
            }
        }
        Exception lastErr = null;
        // Prefer direct with short timeout first; if TSPU drops api.cloudflareclient.com, fall back to built-in ByeDPI SOCKS5.
        int[] socksPorts = dpiPort > 0 ? new int[]{0, dpiPort} : new int[]{0};
        for (int sp : socksPorts) {
            int limit = (sp == 0 && dpiPort > 0) ? 2 : hosts.length;
            int timeoutMs = (sp == 0 && dpiPort > 0) ? 4500 : 6500;
            for (int i = 0; i < limit; i++) {
                try {
                    SSLSocket sock = openVerifiedTlsSocket(hosts[i], WARP_API, 443, sp, timeoutMs);
                    sock.setSoTimeout(15000);
                    return sock;
                } catch (Exception e) {
                    lastErr = e;
                }
            }
        }
        if (lastErr == null) {
            throw new Exception("WARP API unreachable");
        }
        throw lastErr;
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
