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

    private static final long DOH_TTL_MS = 10 * 60_000L;
    private static final long HOST_TTL_MS = 30 * 60_000L;

    private static final String[] AUTO_DPI_SUFFIXES = {
        "youtube.com", "youtu.be", "googlevideo.com", "ytimg.com", "ggpht.com", "youtubei.googleapis.com",
        "soundcloud.com", "sndcdn.com", "soundcloud.cloud",
        "bandcamp.com", "bcbits.com",
        "audius.co",
        "kavin.rocks", "nadeko.net", "perennialte.ch", "yewtu.be", "pipedapi",
        "spotify.com", "scdn.co", "deezer.com", "dzcdn.net"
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
    private static volatile long sLastStartFailMs;

    private static native int nativeStartByeDpi(int port, String[] args);
    private static native void nativeStopByeDpi();
    private static native boolean nativeIsByeDpiRunning();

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
                return IosgramConfig.t("Авто (ByeDPI, рекомендуется)", "Auto (ByeDPI, Recommended)");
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

    private static int pickFreeLoopbackPort() {
        // Prefer deterministic range 1089..1109, otherwise OS ephemeral port
        for (int p = 1089; p <= 1109; p++) {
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
            return 1089;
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
     * Ensures the embedded ByeDPI SOCKS5 server is listening on {@code 127.0.0.1:<port>}.
     * Returns the bound port (&gt; 0) or {@code 0} if native ByeDPI is unavailable.
     */
    public static int ensureByeDpiPort() {
        if (IosgramConfig.musicDpiBypassMode() == MODE_OFF) {
            return 0;
        }
        final int cur = sByeDpiPort;
        if (cur > 0 && sLibLoaded) {
            try {
                if (nativeIsByeDpiRunning()) {
                    return cur;
                }
            } catch (Throwable ignore) {
            }
        }
        final long now = System.currentTimeMillis();
        if (sLastStartFailMs != 0L && now - sLastStartFailMs < 20_000L) {
            return 0;
        }
        synchronized (BYEDPI_LOCK) {
            if (sByeDpiPort > 0 && sLibLoaded) {
                try {
                    if (nativeIsByeDpiRunning()) return sByeDpiPort;
                } catch (Throwable ignore) {
                }
            }
            if (!loadNativeLocked()) {
                sLastStartFailMs = System.currentTimeMillis();
                return 0;
            }
            final int port = pickFreeLoopbackPort();
            // Tested directly against hufrea/byedpi (ciadpi) 97bdf6b4:
            // auto-rotates across 6 proven RF TSPU bypass groups on timeout, RST, or ISP redirect.
            final String[] args = new String[]{
                "-i", "127.0.0.1",
                "-p", String.valueOf(port),
                "-c", "256",
                "-T", "3",
                "--def-ttl", "64",
                // Group 1: TLS record split inside SNI + TCP MSG_OOB urgent byte (top RF preset for YouTube/SoundCloud)
                "-r", "1+s", "-o", "1",
                // Group 2: TTL=1 TCP disorder inside SNI + TLS record split
                "-A", "torst,redirect", "-d", "1+s", "-r", "1+s",
                // Group 3: Combined disorder + OOB + deeper TLS record split
                "-A", "torst,redirect", "-q", "1+s", "-r", "3+s",
                // Group 4: Multi-segment TCP split + TLS record split
                "-A", "torst,redirect", "-s", "1", "-s", "2+s", "-r", "1+s",
                // Group 5: Fake ClientHello (low TTL, neutral SNI) + disorder
                "-A", "torst,redirect", "-f", "-1", "-t", "5", "-n", "www.google.com", "-d", "1+s",
                // Group 6: HTTP Host modification + OOB (fallback for plain HTTP / redirects)
                "-A", "torst,redirect", "-M", "h,d", "-o", "2"
            };
            try {
                final int rc = nativeStartByeDpi(port, args);
                if (rc <= 0) {
                    sLastStartFailMs = System.currentTimeMillis();
                    return 0;
                }
                // Wait up to ~350 ms for the pthread to bind & listen on 127.0.0.1:port
                for (int attempt = 0; attempt < 14; attempt++) {
                    if (isLoopbackListening(rc)) {
                        sByeDpiPort = rc;
                        sLastStartFailMs = 0L;
                        FileLog.d("iosgram dpi: embedded ByeDPI SOCKS5 listening on 127.0.0.1:" + rc);
                        return rc;
                    }
                    if (!nativeIsByeDpiRunning()) break;
                    try { Thread.sleep(25L); } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
                // If thread is still alive, accept the port (socket bind can lag briefly under cold start)
                if (nativeIsByeDpiRunning()) {
                    sByeDpiPort = rc;
                    sLastStartFailMs = 0L;
                    return rc;
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
            sLastStartFailMs = System.currentTimeMillis();
            return 0;
        }
    }

    /** Stops the embedded ByeDPI listener (e.g., if user switches DPI bypass to Off). */
    public static void stopByeDpi() {
        synchronized (BYEDPI_LOCK) {
            if (sLibLoaded && sByeDpiPort > 0) {
                try {
                    nativeStopByeDpi();
                } catch (Throwable ignore) {
                }
            }
            sByeDpiPort = 0;
        }
    }

    public static boolean isByeDpiActive() {
        return sLibLoaded && sByeDpiPort > 0;
    }

    /** Returns true if this host should be routed through our embedded ByeDPI SOCKS5 proxy. */
    public static boolean shouldRouteViaByeDpi(String host) {
        if (IosgramConfig.musicDpiBypassMode() != MODE_AUTO || TextUtils.isEmpty(host)) {
            return false;
        }
        final String low = host.toLowerCase(Locale.ROOT);
        if (isIpLiteral(low) || "localhost".equals(low) || low.endsWith(".local")) {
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
        if (prev == null) {
            // First failure: promote onto ByeDPI first (or retry once so ciadpi advances its auto group).
            hostStrategy.put(low, new StrategyEntry(MODE_OOB_SPLIT, false, exp));
            return true;
        }
        if (!prev.bypassNative && isByeDpiActive()) {
            // Retry one step in ByeDPI or fall back to Java OOB + multi-record split
            if (prev.mode == MODE_OOB_SPLIT) {
                hostStrategy.put(low, new StrategyEntry(MODE_RECORD_SPLIT, false, exp));
                return true;
            }
            hostStrategy.put(low, new StrategyEntry(MODE_OOB_SPLIT, true, exp));
            return true;
        }
        final int next;
        if (prev.mode == MODE_OOB_SPLIT) {
            next = MODE_RECORD_SPLIT;
        } else if (prev.mode == MODE_RECORD_SPLIT) {
            next = MODE_TCP_SPLIT;
        } else {
            // Cycle back to ByeDPI if available
            hostStrategy.put(low, new StrategyEntry(MODE_OOB_SPLIT, !isByeDpiActive(), exp));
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
