package org.telegram.ui.iosgram;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.FileLog;

import java.io.ByteArrayOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Native RF/TSPU DPI bypass &amp; DoH helper for external HTTPS music and web connectors
 * (YouTube, YouTube Music, SoundCloud, Bandcamp, Audius, etc.).
 *
 * Tier 1 (primary, default in AUTO): embedded in-process ByeDPI ({@code hufrea/byedpi}, {@code libiosgramdpi.so})
 * running a lightweight local SOCKS5 server on {@code 127.0.0.1:<port>} with multi-group
 * {@code --auto=torst,redirect} desync chain (no root, no VpnService, remote DNS via ATYP=0x03):
 * <ol>
 *   <li>{@code --tlsrec 1+s --oob 1} (TLS record split at SNI + TCP MSG_OOB urgent byte)</li>
 *   <li>{@code --disorder 1+s --tlsrec 1+s} (IP_TTL=1 out-of-order segment + TLS record split)</li>
 *   <li>{@code --disoob 1+s --tlsrec 3+s} (combined disorder + OOB inside SNI)</li>
 *   <li>{@code --split 1 --split 2+s --tlsrec 1+s} (multi-segment TCP + TLS record split)</li>
 *   <li>{@code --fake -1 --ttl 5 --tls-sni www.google.com --disorder 1+s}</li>
 *   <li>{@code --mod-http h,d --oob 2} (HTTP Host case/domain tricks + OOB)</li>
 * </ol>
 *
 * Tier 2 (fallback if native {@code libiosgramdpi.so} is unavailable, or when user selects a manual Java mode):
 * pure-Java TLS ClientHello fragmentation with {@code Socket.sendUrgentData} OOB, multi-record TLS split,
 * {@code TCP_NODELAY} SNI TCP split, and RF-reachable DNS-over-HTTPS fallback.
 */
public final class IosgramDpiBypass {

    public static final int MODE_AUTO = 0;
    public static final int MODE_RECORD_SPLIT = 1;
    public static final int MODE_TCP_SPLIT = 2;
    public static final int MODE_OFF = 3;
    public static final int MODE_OOB_SPLIT = 4;

    public static final String DEFAULT_PRESET_ID = "universal_rf";

    /** Immutable ByeDPI (ciadpi v0.17.3) CLI strategy preset verified directly against hufrea/byedpi@97bdf6b4. */
    public static final class Preset {
        public final String id;
        public final String nameRu;
        public final String nameEn;
        public final String descRu;
        public final String descEn;
        public final String args;

        Preset(String id, String nameRu, String nameEn, String descRu, String descEn, String args) {
            this.id = id;
            this.nameRu = nameRu;
            this.nameEn = nameEn;
            this.descRu = descRu;
            this.descEn = descEn;
            this.args = args;
        }

        public String name() {
            return IosgramConfig.isRussian() ? nameRu : nameEn;
        }

        public String description() {
            return IosgramConfig.isRussian() ? descRu : descEn;
        }
    }

    /** 14 popular working ciadpi v0.17.3 strategies sourced from ByeDPIAndroid, ByeByeDPI, Better-ByeDpi &amp; hufrea/byedpi. */
    private static final Preset[] PRESETS = {
        new Preset("universal_rf",
            "Универсальная (6 групп, авто)", "Universal RF (6-group auto)",
            "Автоперебор 6 проверенных стратегий при сбросе, таймауте, редиректе или TLS-ошибке",
            "Auto-rotates 6 proven strategies on timeout, RST, redirect, or TLS error",
            "-T 1 -r1+s -o1 -d1 -s0 -At,r,s -o1 -r-5+se -At,r,s -d1+s -r1+s -At,r,s -q1+s -s25+s -o5+s -At,r,s -s1 -q1 -Y -r1+s -At,r,s -Ku -a1 -An -o1 -d1"),
        new Preset("classic_t2_big4",
            "Т2 / Мегафон / Билайн / МТС / Yota", "T2 / Megafon / Beeline / MTS / Yota",
            "Самая популярная мобильная стратегия (ByeDPIAndroid #267): split+oob+disorder",
            "Most popular mobile strategy (ByeDPIAndroid #267): split+oob+disorder",
            "-T 1 -s0 -o1 -d1 -r1+s -At,r,s -o1 -r-5+se -At,r,s -d1 -s1+s -r1+s -As"),
        new Preset("byebyedpi_default",
            "ByeByeDPI (по умолчанию)", "ByeByeDPI Default",
            "Стандартная стратегия romanvht/ByeByeDPI: OOB + disorder при любых сбоях",
            "Standard romanvht/ByeByeDPI preset: OOB + disorder on any block",
            "-Ku -a1 -An -o1 -At,r,s -d1"),
        new Preset("better_byedpi",
            "Better-ByeDPI (строгий ТСПУ)", "Better-ByeDPI (Strict DPI)",
            "Для жёсткой фильтрации TCP/HTTPS: disorder + split SNI + TLS record split",
            "Strict DPI preset: disorder + SNI split + TLS record split",
            "-Kt,h -d1 -s1+s -r1+s -An -Ku -a1 -An"),
        new Preset("rostelecom_end",
            "Ростелеком (TLS rec end)", "Rostelecom (TLS rec end)",
            "Домашний Ростелеком (byedpi #155): OOB + разрыв конца SNI (-r-5+se)",
            "Home Rostelecom (byedpi #155): OOB + tail-SNI TLS record split",
            "-o1 -r-5+se -T 1 -At,r,s -r1+s"),
        new Preset("rostelecom_oob25",
            "Ростелеком (OOB 25+s)", "Rostelecom (OOB 25+s)",
            "Альтернатива для Ростелекома и региональных провайдеров",
            "Alternative for Rostelecom and regional home ISPs",
            "-o1 -o25+s -T 1 -At,r,s -r1+s"),
        new Preset("megafon_2026",
            "Мегафон 2026 (disoob + split)", "Megafon 2026 (disoob + split)",
            "Свежая стратегия для YouTube / YT Music (ByeDPIAndroid #441)",
            "Recent YouTube / YT Music preset (ByeDPIAndroid #441)",
            "-q1+s -s25+s -o5+s -As"),
        new Preset("megafon_yota_sack",
            "Мегафон / Yota (drop-sack)", "Megafon / Yota (drop-sack)",
            "5-групповая стратегия с отключением TCP SACK (-Y) и fake",
            "5-group ladder with TCP SACK drop (-Y) and fake ClientHello",
            "-s1 -q1 -Y -Ar -s5 -o1+s -At -f-1 -r1+s -As -s1 -o1+s -s-1 -An"),
        new Preset("mts_fake_tls",
            "МТС / YouTube 2026 (Fake TLS)", "MTS / YouTube 2026 (Fake TLS)",
            "OOB + поддельный рандомизированный TLS ClientHello (-Qr -n google.com)",
            "OOB + randomized fake TLS ClientHello (-Qr -n google.com)",
            "-o1 -r-5+se -a1 -At,r,s -d1 -n google.com -Qr -f-1 -r2 -a1 -An"),
        new Preset("ladder_aggressive",
            "Лесенка (агрессивный multi-split)", "Aggressive Ladder Multi-Split",
            "Нарезка ClientHello на 10+ фрагментов + MD5SIG (-S) для упрямого ТСПУ",
            "Slices ClientHello into 10+ tiny segments + MD5SIG (-S)",
            "-d1 -d3+s -s6+s -d9+s -s12+s -d15+s -s20+s -d25+s -s30+s -d35+s -r1+s -S -a1 -As"),
        new Preset("fake_sni_ttl5",
            "Fake SNI google.com (TTL 5)", "Fake SNI google.com (TTL 5)",
            "Подмена SNI с малым TTL=5 + disoob + offset (YouTube / SoundCloud)",
            "Low-TTL=5 fake SNI + disoob + offset (YouTube / SoundCloud)",
            "-n www.google.com -q1+s -O1 -s25+s -t5"),
        new Preset("soundcloud_ttl7",
            "SoundCloud / Дом.ру (TTL 7)", "SoundCloud / Dom.ru (TTL 7)",
            "Фейковый пакет TTL=7 с SNI www.google.com + disorder SNI",
            "Fake TTL=7 packet with www.google.com SNI + SNI disorder",
            "-f-1 -t7 -n www.google.com -d1+s -r1+s"),
        new Preset("disorder3_split25",
            "Disorder 3 + Split 25+s", "Disorder 3 + Split 25+s",
            "Лёгкая и быстрая стратегия для кабельных провайдеров и Wi-Fi",
            "Lightweight fast strategy for wired ISPs and Wi-Fi",
            "-d3 -s25+s -r1+s"),
        new Preset("oob_http_mix",
            "OOB 1 + TLS + HTTP Host mix", "OOB 1 + TLS + HTTP Host mix",
            "Классический OOB + изменение регистра HTTP Host (-M h,d)",
            "Classic OOB + HTTP Host case randomization (-M h,d)",
            "-T 1 -o1 -r1+s -M h,d -At,r,s -d1+s -r1+s"),
        new Preset("tlsrec_auto_2026",
            "TLS Record + Fake (авто 2026)", "TLS Record + Fake (Auto 2026)",
            "Быстрая ротация (-T 1): разрыв TLS-записи + disorder + fake ClientHello",
            "Fast rotation (-T 1): TLS record split + disorder + fake ClientHello",
            "-T 1 -r1+s -d1+s -At,r,s -o2 -r1+s -d1 -At,r,s -f-1 -t3 -n www.google.com -r1+s -At,r,s -d1 -s1+s -r1+s"),
        new Preset("disorder_sni_fast",
            "Disorder SNI + TLS (быстрый)", "Disorder SNI + TLS (Fast)",
            "Минимальная стратегия: разрыв прямо по SNI + разрыв TLS без OOB",
            "Minimal strategy: split right across SNI + TLS record split without OOB",
            "-T 1 -d1+s -r1+s -At,r,s -s1+s -r1+s -At,r,s -d2 -r2")
    };

    public static Preset[] presets() {
        return PRESETS;
    }

    public static Preset findPreset(String id) {
        if (!TextUtils.isEmpty(id)) {
            for (Preset p : PRESETS) {
                if (p.id.equals(id)) return p;
            }
        }
        return PRESETS[0];
    }

    public static Preset activePreset() {
        return findPreset(IosgramConfig.byeDpiPresetId());
    }

    /** Returns the raw user-visible strategy string (excluding internal -i/-p/-c). */
    public static String activeStrategyString() {
        if (IosgramConfig.byeDpiUseCustomArgs()) {
            final String custom = IosgramConfig.byeDpiCustomArgs();
            if (!TextUtils.isEmpty(custom)) return custom;
        }
        return activePreset().args;
    }

    /** Compact label shown on the "DPI Bypass" row in Music Sources / Features (no dot separator). */
    public static String shortStatusLabel() {
        final int mode = IosgramConfig.musicDpiBypassMode();
        if (mode == MODE_OFF) return IosgramConfig.t("Выкл.", "Off");
        if (mode != MODE_AUTO) return modeLabel(mode);
        if (IosgramConfig.byeDpiUseCustomArgs() && !TextUtils.isEmpty(IosgramConfig.byeDpiCustomArgs())) {
            return IosgramConfig.t("ByeDPI, своя", "ByeDPI, custom");
        }
        return "ByeDPI, " + activePreset().name();
    }

    /**
     * Parses a shell-like ciadpi command line into argv tokens (supporting single/double quotes and
     * backslash escapes). Automatically strips leading {@code ciadpi} executable name and any
     * user-pasted {@code -i/--ip/-p/--port} flags so strategies copied from the web work verbatim.
     */
    public static List<String> tokenizeArgs(String cmdLine) {
        final ArrayList<String> raw = new ArrayList<>();
        if (TextUtils.isEmpty(cmdLine)) return raw;
        final StringBuilder cur = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;
        boolean hasToken = false;
        for (int i = 0; i < cmdLine.length(); i++) {
            final char ch = cmdLine.charAt(i);
            if (inSingle) {
                if (ch == '\'') inSingle = false;
                else cur.append(ch);
            } else if (inDouble) {
                if (ch == '"') inDouble = false;
                else if (ch == '\\' && i + 1 < cmdLine.length()) {
                    cur.append(cmdLine.charAt(++i));
                } else {
                    cur.append(ch);
                }
            } else if (ch == '\'') {
                inSingle = true;
                hasToken = true;
            } else if (ch == '"') {
                inDouble = true;
                hasToken = true;
            } else if (ch == '\\' && i + 1 < cmdLine.length()) {
                cur.append(cmdLine.charAt(++i));
                hasToken = true;
            } else if (Character.isWhitespace(ch)) {
                if (hasToken || cur.length() > 0) {
                    raw.add(cur.toString());
                    cur.setLength(0);
                    hasToken = false;
                }
            } else {
                cur.append(ch);
                hasToken = true;
            }
        }
        if (hasToken || cur.length() > 0) {
            raw.add(cur.toString());
        }
        final ArrayList<String> cleaned = new ArrayList<>(raw.size());
        for (int i = 0; i < raw.size(); i++) {
            final String tok = raw.get(i);
            if (i == 0 && (tok.equals("ciadpi") || tok.endsWith("/ciadpi") || tok.equals("ciadpi.exe") || tok.equals("byedpi"))) {
                continue;
            }
            if (tok.equals("-i") || tok.equals("--ip") || tok.equals("-p") || tok.equals("--port") || tok.equals("-D") || tok.equals("--daemon")) {
                if (!tok.equals("-D") && !tok.equals("--daemon") && i + 1 < raw.size()) i++;
                continue;
            }
            if (tok.startsWith("--ip=") || tok.startsWith("--port=") || tok.startsWith("-i127.") || tok.startsWith("-p1")) {
                continue;
            }
            cleaned.add(tok);
        }
        return cleaned;
    }

    private static String[] buildFinalArgv(int port, String strategyCmd, boolean ipv4Only) {
        final ArrayList<String> out = new ArrayList<>();
        out.add("-i");
        out.add("127.0.0.1");
        out.add("-p");
        out.add(String.valueOf(port));
        out.add("-c");
        out.add("256");
        final List<String> user = tokenizeArgs(strategyCmd);
        boolean hasX = false;
        for (String t : user) {
            if ("-X".equals(t) || "--no-ipv6".equals(t)) {
                hasX = true;
                break;
            }
        }
        if (ipv4Only && !hasX) {
            out.add("-X");
        }
        out.addAll(user);
        return out.toArray(new String[0]);
    }

    private static final long DOH_TTL_MS = 10 * 60_000L;
    private static final long HOST_TTL_MS = 30 * 60_000L;

    private static final String[] AUTO_DPI_SUFFIXES = {
        "youtube.com", "youtu.be", "googlevideo.com", "ytimg.com", "ggpht.com", "youtubei.googleapis.com", "googleapis.com",
        "soundcloud.com", "sndcdn.com", "soundcloud.cloud",
        "bandcamp.com", "bcbits.com",
        "audius.co",
        "kavin.rocks", "nadeko.net", "perennialte.ch", "yewtu.be", "pipedapi", "piped.video",
        "adminforge.de", "private.coffee", "leptons.xyz", "nerdvpn.de",
        "spotify.com", "scdn.co", "deezer.com", "dzcdn.net",
        "x.com", "twitter.com", "twimg.com",
        "instagram.com", "cdninstagram.com", "fbcdn.net",
        "tiktok.com", "tiktokcdn.com", "tiktokv.com", "tiktokcdn-eu.com", "tiktokcdn-us.com"
    };

    // Ordered with RF-accessible DoH resolvers first, then global IP-literal fallbacks
    private static final String[] DOH_JSON_ENDPOINTS = {
        "https://223.5.5.5/resolve?name=%s&type=A",
        "https://9.9.9.9:5053/dns-query?name=%s&type=A",
        "https://8.8.8.8/resolve?name=%s&type=A",
        "https://1.1.1.1/dns-query?name=%s&type=A",
        "https://1.0.0.1/dns-query?name=%s&type=A"
    };

    private static final String SAFARI_UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1";

    private static final class DnsEntry {
        final InetAddress[] addrs;
        final long expiresAt;
        DnsEntry(InetAddress[] addrs, long expiresAt) {
            this.addrs = addrs;
            this.expiresAt = expiresAt;
        }
    }

    private static final class StrategyEntry {
        final int mode;
        final boolean bypassNative;
        final long expiresAt;
        StrategyEntry(int mode, boolean bypassNative, long expiresAt) {
            this.mode = mode;
            this.bypassNative = bypassNative;
            this.expiresAt = expiresAt;
        }
    }

    private static final ConcurrentHashMap<String, DnsEntry> dohCache = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, StrategyEntry> hostStrategy = new ConcurrentHashMap<>();
    private static final SSLSocketFactory DEFAULT_SSL = (SSLSocketFactory) SSLSocketFactory.getDefault();

    // Native embedded ByeDPI (ciadpi) state
    private static final Object BYEDPI_LOCK = new Object();
    private static volatile boolean sLibAttempted;
    private static volatile boolean sLibLoaded;
    private static volatile int sByeDpiPort;
    private static volatile int sLastPort;
    private static volatile boolean sProbeMode;
    private static volatile long sLastStartFailMs;
    private static volatile String sActiveSignature = "";
    private static volatile String sLastStartError = "";
    private static final ConcurrentHashMap<String, String> poisonedHostDohIp = new ConcurrentHashMap<>();

    /** Marks an active ByeDPI strategy test / auto-pick so WS-Proxy won't fight over the embedded ciadpi instance. */
    public static void setProbeMode(boolean active) {
        sProbeMode = active;
    }

    public static boolean isProbeMode() {
        return sProbeMode;
    }

    private static native int nativeStartByeDpi(int port, String[] args);
    private static native void nativeStopByeDpi();
    private static native boolean nativeIsByeDpiRunning();
    private static native boolean nativeIsByeDpiStarting();
    private static native String nativeGetLastError();
    private static native String nativeGetByeDpiVersion();

    private IosgramDpiBypass() {
    }

    public static String modeLabel(int mode) {
        switch (mode) {
            case MODE_RECORD_SPLIT:
                return IosgramConfig.t("TLS Record Split", "TLS Record Split");
            case MODE_TCP_SPLIT:
                return IosgramConfig.t("SNI TCP Split", "SNI TCP Split");
            case MODE_OOB_SPLIT:
                return IosgramConfig.t("TCP OOB + TLS Split", "TCP OOB + TLS Split");
            case MODE_OFF:
                return IosgramConfig.t("Выкл.", "Off");
            case MODE_AUTO:
            default:
                return IosgramConfig.t("Авто (ByeDPI)", "Auto (ByeDPI)");
        }
    }

    private static boolean loadNativeLocked() {
        if (sLibAttempted) return sLibLoaded;
        sLibAttempted = true;
        try {
            System.loadLibrary("iosgramdpi");
            sLibLoaded = true;
            FileLog.d("iosgram dpi: loaded libiosgramdpi.so (embedded ByeDPI)");
        } catch (Throwable t) {
            sLibLoaded = false;
            FileLog.d("iosgram dpi: libiosgramdpi.so unavailable, using Java fallback: " + t.getMessage());
        }
        return sLibLoaded;
    }

    private static int pickFreeLoopbackPort(int excludePort) {
        // Prefer deterministic range 1089..1109, rotating past excludePort so pooled sockets never hit a restarted strategy
        for (int p = 1089; p <= 1109; p++) {
            if (p == excludePort) continue;
            try (ServerSocket ss = new ServerSocket()) {
                ss.setReuseAddress(true);
                ss.bind(new InetSocketAddress("127.0.0.1", p));
                return p;
            } catch (IOException ignore) {
            }
        }
        try (ServerSocket ss = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            return ss.getLocalPort();
        } catch (IOException ignore) {
            return excludePort == 1089 ? 1090 : 1089;
        }
    }

    private static boolean isLoopbackListening(int port) {
        if (port <= 0) return false;
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", port), 150);
            return true;
        } catch (IOException ignore) {
            return false;
        }
    }

    /**
     * Ensures the embedded ByeDPI (ciadpi v0.17.3) SOCKS5 + HTTP CONNECT proxy is listening on
     * {@code 127.0.0.1:<port>} with the active preset or user custom strategy.
     * Automatically restarts if the strategy or IPv4-only flag changed.
     */
    public static int ensureByeDpiPort() {
        if (sProbeMode || IosgramConfig.musicDpiBypassMode() != MODE_AUTO) {
            return 0;
        }
        final String strategy = activeStrategyString();
        final boolean ipv4 = IosgramConfig.byeDpiIpv4Only();
        final String sig = (ipv4 ? "4|" : "6|") + strategy;
        final int cur = sByeDpiPort;
        if (cur > 0 && sLibLoaded && sig.equals(sActiveSignature)) {
            try {
                if (nativeIsByeDpiRunning()) {
                    return cur;
                }
            } catch (Throwable ignore) {
            }
        }
        final long now = System.currentTimeMillis();
        if (sLastStartFailMs != 0L && sig.equals(sActiveSignature) && now - sLastStartFailMs < 8_000L) {
            return 0;
        }
        return startByeDpiWithStrategy(strategy, ipv4);
    }

    /** Starts (or cleanly restarts) the embedded ciadpi instance using the supplied strategy string. */
    public static int startByeDpiWithStrategy(String strategyCmd, boolean ipv4Only) {
        final String sig = (ipv4Only ? "4|" : "6|") + (strategyCmd != null ? strategyCmd : "");
        synchronized (BYEDPI_LOCK) {
            if (!loadNativeLocked()) {
                sLastStartError = "libiosgramdpi.so not loaded";
                sLastStartFailMs = System.currentTimeMillis();
                sActiveSignature = sig;
                return 0;
            }
            final int prevPort = sByeDpiPort > 0 ? sByeDpiPort : sLastPort;
            if (sByeDpiPort > 0) {
                try {
                    nativeStopByeDpi();
                } catch (Throwable ignore) {
                }
                sByeDpiPort = 0;
            }
            final int port = pickFreeLoopbackPort(prevPort);
            sLastPort = port;
            final String[] args = buildFinalArgv(port, strategyCmd, ipv4Only);
            sActiveSignature = sig;
            sLastStartError = "";
            try {
                final int rc = nativeStartByeDpi(port, args);
                if (rc <= 0) {
                    sLastStartError = readNativeErrorSafe();
                    sLastStartFailMs = System.currentTimeMillis();
                    return 0;
                }
                // Wait up to ~600 ms for worker_thread to parse_args + bind + listen
                for (int attempt = 0; attempt < 30; attempt++) {
                    if (nativeIsByeDpiRunning() && isLoopbackListening(rc)) {
                        sByeDpiPort = rc;
                        sLastStartFailMs = 0L;
                        sLastStartError = "";
                        FileLog.d("iosgram dpi: embedded ciadpi listening on 127.0.0.1:" + rc + " args=" + strategyCmd);
                        return rc;
                    }
                    boolean stillStarting = false;
                    try {
                        stillStarting = nativeIsByeDpiStarting();
                    } catch (Throwable ignore) {
                        stillStarting = nativeIsByeDpiRunning();
                    }
                    if (!stillStarting) {
                        sLastStartError = readNativeErrorSafe();
                        if (TextUtils.isEmpty(sLastStartError)) {
                            sLastStartError = "ciadpi exited during startup";
                        }
                        FileLog.e("iosgram dpi: " + sLastStartError);
                        break;
                    }
                    try {
                        Thread.sleep(20L);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
                if (nativeIsByeDpiRunning()) {
                    sByeDpiPort = rc;
                    sLastStartFailMs = 0L;
                    sLastStartError = "";
                    return rc;
                }
            } catch (Throwable t) {
                sLastStartError = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
                FileLog.e(t);
            }
            sLastStartFailMs = System.currentTimeMillis();
            return 0;
        }
    }

    /** Stops and immediately restarts ByeDPI with current saved settings; returns new port or 0. */
    public static int restartByeDpi() {
        hostStrategy.clear();
        sLastStartFailMs = 0L;
        if (IosgramConfig.musicDpiBypassMode() != MODE_AUTO) {
            stopByeDpi();
            return 0;
        }
        return startByeDpiWithStrategy(activeStrategyString(), IosgramConfig.byeDpiIpv4Only());
    }

    private static String readNativeErrorSafe() {
        if (!sLibLoaded) return "libiosgramdpi.so unavailable";
        try {
            final String e = nativeGetLastError();
            return e != null ? e : "";
        } catch (Throwable ignore) {
            return "";
        }
    }

    public static String lastError() {
        if (!TextUtils.isEmpty(sLastStartError)) return sLastStartError;
        return readNativeErrorSafe();
    }

    public static String engineVersion() {
        synchronized (BYEDPI_LOCK) {
            if (!loadNativeLocked()) return "Java fallback";
        }
        try {
            final String v = nativeGetByeDpiVersion();
            return !TextUtils.isEmpty(v) ? v : "ciadpi 0.17.3";
        } catch (Throwable ignore) {
            return "ciadpi 0.17.3";
        }
    }

    public static int activePort() {
        return isByeDpiActive() ? sByeDpiPort : 0;
    }

    public static boolean isNativeLoaded() {
        synchronized (BYEDPI_LOCK) {
            return loadNativeLocked();
        }
    }

    /** Stops the embedded ByeDPI listener (e.g., if user switches DPI bypass to Off). */
    public static void stopByeDpi() {
        synchronized (BYEDPI_LOCK) {
            if (sLibLoaded) {
                try {
                    nativeStopByeDpi();
                } catch (Throwable ignore) {
                }
            }
            sByeDpiPort = 0;
            sActiveSignature = "";
        }
    }

    public static boolean isByeDpiActive() {
        if (!sLibLoaded || sByeDpiPort <= 0) return false;
        try {
            return nativeIsByeDpiRunning();
        } catch (Throwable ignore) {
            return false;
        }
    }

    /** Returns a cached clean DoH IPv4 address if system DNS was previously seen returning a sinkhole for {@code host}. */
    public static String peekDohIpv4ForHost(String host) {
        if (!IosgramConfig.byeDpiDohEnabled() || TextUtils.isEmpty(host)) return null;
        return poisonedHostDohIp.get(host.toLowerCase(Locale.ROOT));
    }

    private static volatile long lastVpnCheckMs;
    private static volatile boolean lastVpnActive;

    /** Returns true when a system-wide VPN transport is active (cached 2s to avoid per-request Binder overhead). */
    public static boolean isSystemVpnActive() {
        final long now = System.currentTimeMillis();
        if (now - lastVpnCheckMs < 2000L) {
            return lastVpnActive;
        }
        boolean vpn = false;
        try {
            final android.content.Context ctx = org.telegram.messenger.ApplicationLoader.applicationContext;
            if (ctx != null) {
                final android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                    ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
                if (cm != null && android.os.Build.VERSION.SDK_INT >= 23) {
                    final android.net.Network active = cm.getActiveNetwork();
                    if (active != null) {
                        final android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(active);
                        if (caps != null && caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) {
                            vpn = true;
                        }
                    }
                    if (!vpn) {
                        for (android.net.Network n : cm.getAllNetworks()) {
                            final android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(n);
                            if (caps != null && caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) {
                                vpn = true;
                                break;
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        lastVpnActive = vpn;
        lastVpnCheckMs = now;
        return vpn;
    }

    /** Resolves a clean IPv4 via DoH without polluting the cache until verified by an actual HTTPS response. */
    public static String resolveCleanDohIpv4(String host, int timeoutMs) {
        if (!IosgramConfig.byeDpiDohEnabled() || TextUtils.isEmpty(host) || isIpLiteral(host)) return null;
        final String low = host.toLowerCase(Locale.ROOT);
        final String prev = poisonedHostDohIp.get(low);
        if (!TextUtils.isEmpty(prev)) return prev;
        try {
            final InetAddress[] doh = queryDoh(low, Math.max(2500, timeoutMs));
            if (doh != null) {
                for (InetAddress a : doh) {
                    if (a != null && a.getAddress() != null && a.getAddress().length == 4 && !isSinkhole(a)) {
                        final String ip = a.getHostAddress();
                        if (!TextUtils.isEmpty(ip)) {
                            return ip;
                        }
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    /** Caches a verified clean DoH IPv4 address for {@code host} after a successful HTTPS probe. */
    private static void cacheVerifiedDohIpv4(String host, String ip) {
        if (!TextUtils.isEmpty(host) && !TextUtils.isEmpty(ip)) {
            poisonedHostDohIp.put(host.toLowerCase(Locale.ROOT), ip);
        }
    }

    /** Clears any cached DoH override for {@code host} when direct DNS works again. */
    private static void clearDohIpv4(String host) {
        if (!TextUtils.isEmpty(host)) {
            poisonedHostDohIp.remove(host.toLowerCase(Locale.ROOT));
        }
    }

    /** Single host probe result for the in-app ByeDPI tester. */
    public static final class ProbeResult {
        public final String host;
        public final boolean ok;
        public final int httpCode;
        public final long elapsedMs;
        public final String error;
        public final boolean usedDoh;

        ProbeResult(String host, boolean ok, int httpCode, long elapsedMs, String error, boolean usedDoh) {
            this.host = host;
            this.ok = ok;
            this.httpCode = httpCode;
            this.elapsedMs = elapsedMs;
            this.error = error;
            this.usedDoh = usedDoh;
        }
    }

    /** Probes one HTTPS URL directly through a running local ByeDPI HTTP CONNECT port (with DoH retry). */
    public static ProbeResult probeUrlViaPort(String urlStr, int byePort, int timeoutMs) {
        return probeUrlViaPort(urlStr, byePort, timeoutMs, 3);
    }

    /**
     * Phase 32 #1: Probes a URL through the given ciadpi port using {@code Connection: close} and up to
     * {@code maxAttempts} sequential fresh TCP connections against the SAME host key so ciadpi's
     * {@code -At,r,s} auto-group rotation can advance past a blocked first group instead of returning 0/2.
     */
    public static ProbeResult probeUrlViaPort(String urlStr, int byePort, int timeoutMs, int maxAttempts) {
        final long t0 = System.currentTimeMillis();
        String host = urlStr;
        final int attempts = Math.max(1, Math.min(6, maxAttempts));
        final int perAttemptMs = attempts > 1 ? Math.max(1600, Math.min(2800, timeoutMs)) : timeoutMs;
        final long deadline = t0 + Math.max(timeoutMs, (long) perAttemptMs * attempts);
        Throwable lastErr = null;
        int lastCode = 0;
        final URL u;
        try {
            u = new URL(urlStr);
            host = u.getHost();
        } catch (Throwable badUrl) {
            return new ProbeResult(host, false, 0, 0, badUrl.getMessage(), false);
        }

        for (int attempt = 0; attempt < attempts; attempt++) {
            final int rem = (int) (deadline - System.currentTimeMillis());
            if (attempt > 0 && rem < 700) break;
            final int to = Math.min(perAttemptMs, Math.max(700, rem));
            try {
                final int code = probeOnceRawHttpConnect(u, byePort, to, null);
                lastCode = code;
                final long dt = System.currentTimeMillis() - t0;
                if (code > 0 && code < 500) {
                    clearDohIpv4(host);
                    return new ProbeResult(host, true, code, dt, null, false);
                }
            } catch (Throwable err) {
                lastErr = err;
                if (attempt + 1 < attempts) {
                    try { Thread.sleep(60L); } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }

        if (IosgramConfig.byeDpiDohEnabled()) {
            final String dohIp = resolveCleanDohIpv4(host, Math.min(2200, perAttemptMs));
            if (!TextUtils.isEmpty(dohIp)) {
                final int dohAttempts = Math.min(2, attempts);
                for (int a = 0; a < dohAttempts; a++) {
                    try {
                        final int code2 = probeOnceRawHttpConnect(u, byePort, perAttemptMs, dohIp);
                        final long dt2 = System.currentTimeMillis() - t0;
                        if (code2 > 0 && code2 < 500) {
                            cacheVerifiedDohIpv4(host, dohIp);
                            return new ProbeResult(host, true, code2, dt2, null, true);
                        }
                        lastCode = code2;
                    } catch (Throwable secondErr) {
                        lastErr = secondErr;
                    }
                }
                clearDohIpv4(host);
                final long dt = System.currentTimeMillis() - t0;
                return new ProbeResult(host, false, lastCode, dt, lastErr != null ? lastErr.getMessage() : "DoH probe failed", true);
            }
        }
        final long dt = System.currentTimeMillis() - t0;
        return new ProbeResult(host, false, lastCode, dt, lastErr != null ? lastErr.getMessage() : (lastCode > 0 ? ("HTTP " + lastCode) : "HTTP 5xx"), false);
    }

    /**
     * Raw HTTP CONNECT tunnel directly to {@code 127.0.0.1:byePort} bypassing Android's OkHttp
     * ConnectionPool, ProxySelector, Authenticator, and any Telegram proxy settings.
     */
    private static int probeOnceRawHttpConnect(URL url, int byePort, int timeoutMs, String dohIpv4Override) throws IOException {
        final String realHost = url.getHost();
        final int realPort = url.getPort() > 0 ? url.getPort() : ("https".equalsIgnoreCase(url.getProtocol()) ? 443 : 80);
        final String target = !TextUtils.isEmpty(dohIpv4Override) ? dohIpv4Override : realHost;
        final String path = TextUtils.isEmpty(url.getFile()) ? "/" : url.getFile();
        final Socket raw = new Socket();
        SSLSocket tls = null;
        try {
            raw.setTcpNoDelay(true);
            raw.connect(new InetSocketAddress("127.0.0.1", byePort), timeoutMs);
            raw.setSoTimeout(timeoutMs);
            final OutputStream rawOut = raw.getOutputStream();
            final String connectReq = "CONNECT " + target + ":" + realPort + " HTTP/1.1\r\n"
                + "Host: " + target + ":" + realPort + "\r\n"
                + "Proxy-Connection: close\r\n\r\n";
            rawOut.write(connectReq.getBytes(StandardCharsets.US_ASCII));
            rawOut.flush();
            final InputStream rawIn = raw.getInputStream();
            final String connectLine = readHttpStatusLine(rawIn);
            if (TextUtils.isEmpty(connectLine)) {
                throw new IOException("CONNECT EOF");
            }
            if (!connectLine.contains(" 200")) {
                throw new IOException("CONNECT " + connectLine);
            }
            // Drain remaining CONNECT response headers until blank line
            drainHttpHeaders(rawIn);

            tls = (SSLSocket) DEFAULT_SSL.createSocket(raw, realHost, realPort, true);
            tls.setSoTimeout(timeoutMs);
            try {
                if (android.os.Build.VERSION.SDK_INT >= 24 && !isIpLiteral(realHost)) {
                    final javax.net.ssl.SSLParameters params = tls.getSSLParameters();
                    if (params != null) {
                        final java.util.ArrayList<javax.net.ssl.SNIServerName> snis = new java.util.ArrayList<>(1);
                        snis.add(new javax.net.ssl.SNIHostName(realHost));
                        params.setServerNames(snis);
                        tls.setSSLParameters(params);
                    }
                }
            } catch (Throwable ignore) {
            }
            tls.startHandshake();
            if (!javax.net.ssl.HttpsURLConnection.getDefaultHostnameVerifier().verify(realHost, tls.getSession())) {
                throw new javax.net.ssl.SSLHandshakeException("Hostname mismatch: " + realHost);
            }
            final OutputStream out = tls.getOutputStream();
            final String req = "HEAD " + path + " HTTP/1.1\r\n"
                + "Host: " + realHost + "\r\n"
                + "User-Agent: " + SAFARI_UA + "\r\n"
                + "Connection: close\r\n\r\n";
            out.write(req.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            final String statusLine = readHttpStatusLine(tls.getInputStream());
            if (TextUtils.isEmpty(statusLine)) {
                throw new IOException("HTTP EOF");
            }
            final int sp = statusLine.indexOf(' ');
            if (sp > 0 && sp + 4 <= statusLine.length()) {
                return Integer.parseInt(statusLine.substring(sp + 1, sp + 4).trim());
            }
            throw new IOException("Bad HTTP status: " + statusLine);
        } finally {
            if (tls != null) {
                try { tls.close(); } catch (Throwable ignore) {}
            }
            try { raw.close(); } catch (Throwable ignore) {}
        }
    }

    private static String readHttpStatusLine(InputStream in) throws IOException {
        final StringBuilder sb = new StringBuilder(64);
        int prev = -1;
        while (sb.length() < 512) {
            final int ch = in.read();
            if (ch < 0) break;
            if (ch == '\n') {
                if (prev == '\r' && sb.length() > 0) sb.setLength(sb.length() - 1);
                break;
            }
            sb.append((char) ch);
            prev = ch;
        }
        return sb.toString();
    }

    private static void drainHttpHeaders(InputStream in) throws IOException {
        int state = 0;
        int count = 0;
        while (count++ < 4096) {
            final int ch = in.read();
            if (ch < 0) break;
            if (state == 0 && ch == '\r') state = 1;
            else if (state == 1 && ch == '\n') state = 2;
            else if (state == 2 && ch == '\r') state = 3;
            else if (state == 3 && ch == '\n') return;
            else if (ch == '\n' && state == 2) return;
            else state = 0;
        }
    }

    /** Short diagnostic code for ByeDPI preset probe badges (e.g. TO, RST, TLS, DNS, EOF, ERR). */
    public static String shortProbeErrorCode(String error) {
        if (TextUtils.isEmpty(error)) return "ERR";
        final String e = error.toLowerCase(Locale.ROOT);
        if (e.contains("timed out") || e.contains("timeout")) return "TO";
        if (e.contains("reset")) return "RST";
        if (e.contains("refused")) return "REF";
        if (e.contains("ssl") || e.contains("handshake") || e.contains("cert") || e.contains("hostname")) return "TLS";
        if (e.contains("connect ")) return "PRX";
        if (e.contains("eof") || e.contains("closed")) return "EOF";
        if (e.contains("host") || e.contains("dns")) return "DNS";
        if (e.contains("5")) return "5xx";
        return "ERR";
    }

    /** Returns true if this host should be routed through our embedded ByeDPI proxy. */
    public static boolean shouldRouteViaByeDpi(String host) {
        if (sProbeMode || IosgramConfig.musicDpiBypassMode() != MODE_AUTO || TextUtils.isEmpty(host)) {
            return false;
        }
        final String low = host.toLowerCase(Locale.ROOT);
        if (isIpLiteral(low) || "localhost".equals(low) || low.endsWith(".local")) {
            return false;
        }
        if (IosgramConfig.byeDpiProxyAllHosts()) {
            return true;
        }
        if (isSystemVpnActive()) {
            return false;
        }
        final StrategyEntry cached = hostStrategy.get(low);
        if (cached != null && System.currentTimeMillis() < cached.expiresAt) {
            return !cached.bypassNative;
        }
        return isKnownDpiHost(low);
    }

    private static boolean isKnownDpiHost(String low) {
        for (String suf : AUTO_DPI_SUFFIXES) {
            if (low.equals(suf) || low.endsWith("." + suf) || low.contains(suf)) {
                return true;
            }
        }
        return false;
    }

    /** Returns the Java-layer SSLSocketFactory strategy mode for {@code host} (when not routed via ByeDPI). */
    public static int effectiveModeForHost(String host) {
        final int pref = IosgramConfig.musicDpiBypassMode();
        if (pref == MODE_OFF || TextUtils.isEmpty(host)) {
            return MODE_OFF;
        }
        if (isSystemVpnActive() && !IosgramConfig.byeDpiProxyAllHosts()) {
            return MODE_OFF;
        }
        final String low = host.toLowerCase(Locale.ROOT);
        if (isIpLiteral(low) || "localhost".equals(low) || low.endsWith(".local")) {
            return MODE_OFF;
        }
        if (pref == MODE_RECORD_SPLIT || pref == MODE_TCP_SPLIT || pref == MODE_OOB_SPLIT) {
            return pref;
        }
        final StrategyEntry cached = hostStrategy.get(low);
        if (cached != null && System.currentTimeMillis() < cached.expiresAt) {
            return cached.mode;
        }
        if (isKnownDpiHost(low)) {
            return MODE_OOB_SPLIT;
        }
        return MODE_OFF;
    }

    /**
     * Called on TLS reset / socket timeout / EOF to escalate or rotate the bypass strategy for {@code hostOrUrl}.
     * Escalation order: ByeDPI (fresh connection triggers ciadpi {@code --auto=torst}) →
     * Java {@code MODE_OOB_SPLIT} → Java {@code MODE_RECORD_SPLIT} → Java {@code MODE_TCP_SPLIT}.
     * Returns {@code true} if a retry with the updated strategy should be performed.
     */
    public static boolean noteHandshakeFailure(String hostOrUrl) {
        if (TextUtils.isEmpty(hostOrUrl) || IosgramConfig.musicDpiBypassMode() == MODE_OFF) return false;
        String host = hostOrUrl;
        if (host.contains("://")) {
            try {
                final String parsed = new URL(host).getHost();
                if (!TextUtils.isEmpty(parsed)) host = parsed;
            } catch (Throwable ignore) {
            }
        }
        final String low = host.toLowerCase(Locale.ROOT);
        if (isIpLiteral(low) || "localhost".equals(low)) return false;

        final long exp = System.currentTimeMillis() + HOST_TTL_MS;
        final StrategyEntry prev = hostStrategy.get(low);
        if (IosgramConfig.musicDpiBypassMode() == MODE_AUTO && isByeDpiActive()) {
            // Phase 9 #6: keep routing through native ciadpi so its --auto=torst,redirect,ssl_err
            // group chain can actually advance! Never disable ByeDPI for 30 minutes after 2 retries.
            // Also resolve a clean DoH IPv4 in case ISP DNS poisoned ciadpi's getaddrinfo().
            if (IosgramConfig.byeDpiDohEnabled() && !poisonedHostDohIp.containsKey(low)) {
                resolveCleanDohIpv4(low, 2500);
            }
            final int attemptCount = prev == null ? 1 : (prev.mode + 1);
            hostStrategy.put(low, new StrategyEntry(attemptCount, false, exp));
            return attemptCount <= 6;
        }
        if (prev == null) {
            hostStrategy.put(low, new StrategyEntry(MODE_OOB_SPLIT, true, exp));
            return true;
        }
        final int next;
        if (prev.mode == MODE_OOB_SPLIT) {
            next = MODE_RECORD_SPLIT;
        } else if (prev.mode == MODE_RECORD_SPLIT) {
            next = MODE_TCP_SPLIT;
        } else {
            hostStrategy.put(low, new StrategyEntry(MODE_OOB_SPLIT, true, exp));
            return true;
        }
        hostStrategy.put(low, new StrategyEntry(next, true, exp));
        return true;
    }

    /** Attaches the Java DPI-bypass SSLSocketFactory to an HttpsURLConnection when applicable. */
    public static void applyIfNeeded(HttpsURLConnection conn, URL url, int connectTimeoutMs) {
        if (conn == null || url == null) return;
        final String host = url.getHost();
        final int mode = effectiveModeForHost(host);
        if (mode == MODE_OFF) return;
        conn.setSSLSocketFactory(new BypassSSLSocketFactory(mode, Math.max(2500, connectTimeoutMs)));
    }

    private static boolean isIpLiteral(String host) {
        if (TextUtils.isEmpty(host)) return true;
        if (host.indexOf(':') >= 0) return true;
        int dots = 0;
        for (int i = 0; i < host.length(); i++) {
            final char c = host.charAt(i);
            if (c == '.') dots++;
            else if (c < '0' || c > '9') return false;
        }
        return dots == 3;
    }

    private static boolean isSinkhole(InetAddress addr) {
        if (addr == null) return true;
        if (addr.isAnyLocalAddress() || addr.isLoopbackAddress()) return true;
        final byte[] b = addr.getAddress();
        if (b != null && b.length == 4) {
            final int b0 = b[0] & 0xFF;
            final int b1 = b[1] & 0xFF;
            if (b0 == 0 || b0 == 127) return true;
            if (b0 == 192 && b1 == 0 && (b[2] & 0xFF) == 2) return true;
            // Some regional ISP sinkholes use 198.18.0.0/15 or 100.64.0.0/10
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return true;
        }
        return false;
    }

    /** Resolves host via system DNS first, falling back to DoH if poisoned/failed. */
    public static InetAddress[] resolveHost(String host, int timeoutMs) throws IOException {
        if (TextUtils.isEmpty(host)) throw new IOException("Empty host");
        final String low = host.toLowerCase(Locale.ROOT);
        if (isIpLiteral(low)) {
            return new InetAddress[]{InetAddress.getByName(low)};
        }
        final DnsEntry cached = dohCache.get(low);
        if (cached != null && System.currentTimeMillis() < cached.expiresAt && cached.addrs.length > 0) {
            return cached.addrs;
        }
        final boolean preferDoh = hostStrategy.containsKey(low);
        if (preferDoh) {
            final InetAddress[] doh = queryDoh(low, Math.min(3200, timeoutMs));
            if (doh != null && doh.length > 0) {
                dohCache.put(low, new DnsEntry(doh, System.currentTimeMillis() + DOH_TTL_MS));
                return doh;
            }
        }
        try {
            final InetAddress[] sys = InetAddress.getAllByName(low);
            final ArrayList<InetAddress> valid = new ArrayList<>();
            if (sys != null) {
                for (InetAddress a : sys) {
                    if (!isSinkhole(a)) valid.add(a);
                }
            }
            if (!valid.isEmpty()) {
                return valid.toArray(new InetAddress[0]);
            }
        } catch (Throwable ignore) {
        }
        final InetAddress[] doh = queryDoh(low, Math.min(3500, timeoutMs));
        if (doh != null && doh.length > 0) {
            dohCache.put(low, new DnsEntry(doh, System.currentTimeMillis() + DOH_TTL_MS));
            return doh;
        }
        return InetAddress.getAllByName(low);
    }

    private static InetAddress[] queryDoh(String host, int timeoutMs) {
        for (String tmpl : DOH_JSON_ENDPOINTS) {
            HttpsURLConnection c = null;
            try {
                final String qUrl = String.format(Locale.US, tmpl, URLEncoder.encode(host, "UTF-8"));
                c = (HttpsURLConnection) new URL(qUrl).openConnection(Proxy.NO_PROXY);
                c.setConnectTimeout(timeoutMs);
                c.setReadTimeout(timeoutMs);
                c.setRequestMethod("GET");
                c.setRequestProperty("Accept", "application/dns-json");
                c.setRequestProperty("User-Agent", SAFARI_UA);
                if (c.getResponseCode() != 200) continue;
                final ByteArrayOutputStream bos = new ByteArrayOutputStream();
                try (InputStream is = c.getInputStream()) {
                    final byte[] buf = new byte[2048];
                    int n;
                    while ((n = is.read(buf)) > 0 && bos.size() < 16384) {
                        bos.write(buf, 0, n);
                    }
                }
                final JSONObject json = new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
                final JSONArray ans = json.optJSONArray("Answer");
                if (ans == null || ans.length() == 0) continue;
                final List<InetAddress> out = new ArrayList<>();
                for (int i = 0; i < ans.length(); i++) {
                    final JSONObject rec = ans.optJSONObject(i);
                    if (rec == null || rec.optInt("type", 0) != 1) continue;
                    final String ip = rec.optString("data", "").trim();
                    if (isIpLiteral(ip)) {
                        final InetAddress a = InetAddress.getByName(ip);
                        if (!isSinkhole(a)) out.add(a);
                    }
                }
                if (!out.isEmpty()) {
                    return out.toArray(new InetAddress[0]);
                }
            } catch (Throwable ignore) {
            } finally {
                if (c != null) {
                    try { c.disconnect(); } catch (Throwable ignore) {}
                }
            }
        }
        return null;
    }

    /**
     * Pure-Java fallback SSLSocketFactory preserving full certificate &amp; hostname verification
     * on top of a fragmenting + TCP-OOB socket (ByeDPI {@code --tlsrec 1+s --oob 1} semantics).
     */
    private static final class BypassSSLSocketFactory extends SSLSocketFactory {
        private final int mode;
        private final int connectTimeoutMs;

        BypassSSLSocketFactory(int mode, int connectTimeoutMs) {
            this.mode = mode;
            this.connectTimeoutMs = connectTimeoutMs;
        }

        @Override public String[] getDefaultCipherSuites() { return DEFAULT_SSL.getDefaultCipherSuites(); }
        @Override public String[] getSupportedCipherSuites() { return DEFAULT_SSL.getSupportedCipherSuites(); }

        @Override
        public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
            // Re-dial through DoH if host previously failed DNS/handshake so OkHttp's raw socket isn't stuck on a sinkhole IP
            Socket base = s;
            if (host != null && hostStrategy.containsKey(host.toLowerCase(Locale.ROOT))) {
                try {
                    final Socket fresh = connectWithFallback(host, port);
                    if (autoClose && s != null) {
                        try { s.close(); } catch (Throwable ignore) {}
                    }
                    base = fresh;
                } catch (IOException ignore) {
                }
            }
            return (SSLSocket) DEFAULT_SSL.createSocket(new FragmentingSocket(base, mode), host, port, true);
        }

        @Override
        public Socket createSocket(String host, int port) throws IOException {
            final Socket raw = connectWithFallback(host, port);
            return DEFAULT_SSL.createSocket(new FragmentingSocket(raw, mode), host, port, true);
        }

        @Override
        public Socket createSocket(String host, int port, InetAddress localHost, int localPort) throws IOException {
            final Socket raw = connectWithFallback(host, port);
            return DEFAULT_SSL.createSocket(new FragmentingSocket(raw, mode), host, port, true);
        }

        @Override
        public Socket createSocket(InetAddress host, int port) throws IOException {
            final Socket raw = new Socket();
            raw.setTcpNoDelay(true);
            raw.connect(new InetSocketAddress(host, port), connectTimeoutMs);
            return DEFAULT_SSL.createSocket(new FragmentingSocket(raw, mode), host.getHostName(), port, true);
        }

        @Override
        public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) throws IOException {
            return createSocket(address, port);
        }

        private Socket connectWithFallback(String host, int port) throws IOException {
            final InetAddress[] addrs = resolveHost(host, connectTimeoutMs);
            IOException lastErr = null;
            final int limit = Math.min(addrs.length, 3);
            for (int i = 0; i < limit; i++) {
                final Socket s = new Socket();
                try {
                    s.setTcpNoDelay(true);
                    s.connect(new InetSocketAddress(addrs[i], port), connectTimeoutMs);
                    return s;
                } catch (IOException e) {
                    lastErr = e;
                    try { s.close(); } catch (Throwable ignore) {}
                }
            }
            if (lastErr != null) throw lastErr;
            throw new IOException("Unable to connect to " + host + ":" + port);
        }
    }

    private static final class FragmentingSocket extends Socket {
        private final Socket delegate;
        private final int mode;
        private final AtomicBoolean firstWriteDone = new AtomicBoolean(false);
        private volatile OutputStream wrappedOut;

        FragmentingSocket(Socket delegate, int mode) {
            this.delegate = delegate;
            this.mode = mode;
            try { delegate.setTcpNoDelay(true); } catch (Throwable ignore) {}
        }

        @Override
        public OutputStream getOutputStream() throws IOException {
            OutputStream o = wrappedOut;
            if (o != null) return o;
            final OutputStream raw = delegate.getOutputStream();
            o = new FilterOutputStream(raw) {
                @Override
                public void write(byte[] b, int off, int len) throws IOException {
                    if (firstWriteDone.compareAndSet(false, true) && isTlsClientHello(b, off, len)) {
                        writeFragmentedClientHello(delegate, raw, b, off, len, mode);
                        return;
                    }
                    raw.write(b, off, len);
                }

                @Override public void write(int b) throws IOException { raw.write(b); }
                @Override public void flush() throws IOException { raw.flush(); }
                @Override public void close() throws IOException { raw.close(); }
            };
            wrappedOut = o;
            return o;
        }

        @Override public InputStream getInputStream() throws IOException { return delegate.getInputStream(); }
        @Override public void connect(SocketAddress endpoint) throws IOException { delegate.connect(endpoint); }
        @Override public void connect(SocketAddress endpoint, int timeout) throws IOException { delegate.connect(endpoint, timeout); }
        @Override public synchronized void close() throws IOException { delegate.close(); }
        @Override public boolean isClosed() { return delegate.isClosed(); }
        @Override public boolean isConnected() { return delegate.isConnected(); }
        @Override public InetAddress getInetAddress() { return delegate.getInetAddress(); }
        @Override public InetAddress getLocalAddress() { return delegate.getLocalAddress(); }
        @Override public int getPort() { return delegate.getPort(); }
        @Override public int getLocalPort() { return delegate.getLocalPort(); }
        @Override public synchronized void setSoTimeout(int timeout) throws java.net.SocketException { delegate.setSoTimeout(timeout); }
        @Override public synchronized int getSoTimeout() throws java.net.SocketException { return delegate.getSoTimeout(); }
        @Override public void setTcpNoDelay(boolean on) throws java.net.SocketException { delegate.setTcpNoDelay(on); }
        @Override public boolean getTcpNoDelay() throws java.net.SocketException { return delegate.getTcpNoDelay(); }
        @Override public void setKeepAlive(boolean on) throws java.net.SocketException { delegate.setKeepAlive(on); }
        @Override public void shutdownInput() throws IOException { delegate.shutdownInput(); }
        @Override public void shutdownOutput() throws IOException { delegate.shutdownOutput(); }
        @Override public boolean isInputShutdown() { return delegate.isInputShutdown(); }
        @Override public boolean isOutputShutdown() { return delegate.isOutputShutdown(); }
    }

    private static boolean isTlsClientHello(byte[] b, int off, int len) {
        if (b == null || len < 48) return false;
        return (b[off] & 0xFF) == 0x16
            && (b[off + 1] & 0xFF) == 0x03
            && (b[off + 5] & 0xFF) == 0x01;
    }

    /** Returns {@code [sniStart, sniEnd]} relative to {@code off}, or {@code null}. */
    private static int[] findSniBounds(byte[] b, int off, int len) {
        try {
            int p = off + 5;
            final int end = off + len;
            if (p + 38 >= end) return null;
            p += 38; // handshake hdr(4) + version(2) + random(32)
            if (p >= end) return null;
            p += 1 + (b[p] & 0xFF); // session_id
            if (p + 2 > end) return null;
            p += 2 + (((b[p] & 0xFF) << 8) | (b[p + 1] & 0xFF)); // cipher_suites
            if (p >= end) return null;
            p += 1 + (b[p] & 0xFF); // compression_methods
            if (p + 2 > end) return null;
            int extTotal = ((b[p] & 0xFF) << 8) | (b[p + 1] & 0xFF);
            p += 2;
            final int extEnd = Math.min(end, p + extTotal);
            while (p + 4 <= extEnd) {
                int extType = ((b[p] & 0xFF) << 8) | (b[p + 1] & 0xFF);
                int extLen = ((b[p + 2] & 0xFF) << 8) | (b[p + 3] & 0xFF);
                p += 4;
                if (extType == 0 && extLen > 5 && p + extLen <= extEnd) {
                    int nameLen = ((b[p + 3] & 0xFF) << 8) | (b[p + 4] & 0xFF);
                    int nameStart = p + 5;
                    if (nameLen >= 2 && nameStart + nameLen <= extEnd) {
                        return new int[]{nameStart - off, nameStart - off + nameLen};
                    }
                }
                p += extLen;
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    private static void writeTlsRecord(OutputStream raw, byte vMaj, byte vMin, byte[] src, int payloadOff, int payloadLen) throws IOException {
        final byte[] rec = new byte[5 + payloadLen];
        rec[0] = 0x16;
        rec[1] = vMaj;
        rec[2] = vMin;
        rec[3] = (byte) ((payloadLen >> 8) & 0xFF);
        rec[4] = (byte) (payloadLen & 0xFF);
        System.arraycopy(src, payloadOff, rec, 5, payloadLen);
        raw.write(rec);
        raw.flush();
    }

    private static void writeFragmentedClientHello(Socket sock, OutputStream raw, byte[] b, int off, int len, int mode) throws IOException {
        final int recordLen = ((b[off + 3] & 0xFF) << 8) | (b[off + 4] & 0xFF);
        final int[] sni = findSniBounds(b, off, len);
        final int sniStart = sni != null ? sni[0] : Math.min(len - 4, Math.max(8, len / 4));
        final int sniMid = sni != null ? (sni[0] + Math.max(1, (sni[1] - sni[0]) / 2)) : Math.min(len - 2, Math.max(10, len / 3));

        if ((mode == MODE_OOB_SPLIT || mode == MODE_RECORD_SPLIT) && 5 + recordLen == len && recordLen > 16) {
            final byte vMaj = b[off + 1];
            final byte vMin = b[off + 2];
            // Split right at 1+s (ByeDPI --tlsrec 1+s) AND at midpoint of SNI (3 RFC-valid TLS handshake records)
            final int p1 = Math.max(2, Math.min(recordLen - 6, sniStart - 4));
            final int p2 = Math.max(p1 + 2, Math.min(recordLen - 2, sniMid - 5));

            // Write record 1 with 1-byte TCP split (+ TCP URG OOB byte in MODE_OOB_SPLIT, mirroring ByeDPI -o1 -r1+s)
            final byte[] r1 = new byte[5 + p1];
            r1[0] = 0x16; r1[1] = vMaj; r1[2] = vMin;
            r1[3] = (byte) ((p1 >> 8) & 0xFF); r1[4] = (byte) (p1 & 0xFF);
            System.arraycopy(b, off + 5, r1, 5, p1);
            raw.write(r1, 0, 1);
            raw.flush();
            if (mode == MODE_OOB_SPLIT) {
                try { sock.sendUrgentData('a'); } catch (Throwable ignore) {}
            }
            raw.write(r1, 1, r1.length - 1);
            raw.flush();
            try { Thread.sleep(2L); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }

            if (p2 > p1 && recordLen - p2 > 0) {
                writeTlsRecord(raw, vMaj, vMin, b, off + 5 + p1, p2 - p1);
                try { Thread.sleep(1L); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
                writeTlsRecord(raw, vMaj, vMin, b, off + 5 + p2, recordLen - p2);
            } else {
                writeTlsRecord(raw, vMaj, vMin, b, off + 5 + p1, recordLen - p1);
            }
            return;
        }
        // MODE_TCP_SPLIT: send in 4 tiny TCP_NODELAY segments straddling byte-1, 1+s and mid-SNI
        final int cut1 = 1;
        final int cut2 = Math.max(cut1 + 1, Math.min(len - 3, sniStart + 1));
        final int cut3 = Math.max(cut2 + 1, Math.min(len - 1, sniMid));
        raw.write(b, off, cut1); raw.flush();
        raw.write(b, off + cut1, cut2 - cut1); raw.flush();
        try { Thread.sleep(2L); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
        raw.write(b, off + cut2, cut3 - cut2); raw.flush();
        try { Thread.sleep(1L); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
        raw.write(b, off + cut3, len - cut3); raw.flush();
    }
}
