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
 * Built-in native DPI bypass + DNS-over-HTTPS (DoH) helper for external HTTPS music connectors.
 *
 * Works purely in user space (no VPN, no root, no manual proxy URL required):
 *  - Mode AUTO: applies RFC-compliant TLS ClientHello SNI fragmentation automatically for
 *    known DPI-throttled domains (YouTube, SoundCloud, Bandcamp, Piped/Invidious, Audius)
 *    and for any host that previously reset/timed out during TLS handshake.
 *  - Mode RECORD_SPLIT: splits the first TLS ClientHello record into two valid TLS handshake
 *    records right across the middle of the SNI hostname (RFC 5246 / 8446 §5.1).
 *  - Mode TCP_SPLIT: enables TCP_NODELAY and sends ClientHello in small TCP segments straddling
 *    the SNI extension (1 byte + pre-SNI + mid-SNI + remainder).
 *  - Mode OFF: plain system SSLSocketFactory.
 *  - DoH fallback: resolves A records via IP-literal Cloudflare (1.1.1.1), Google (8.8.8.8),
 *    Quad9 (9.9.9.9) JSON/DoH endpoints with 10-minute cache whenever system DNS fails or returns
 *    a stub/sinkhole IP (0.0.0.0 / 127.x.x.x).
 */
public final class IosgramDpiBypass {

    public static final int MODE_AUTO = 0;
    public static final int MODE_RECORD_SPLIT = 1;
    public static final int MODE_TCP_SPLIT = 2;
    public static final int MODE_OFF = 3;

    private static final long DOH_TTL_MS = 10 * 60_000L;
    private static final long HOST_TTL_MS = 30 * 60_000L;

    private static final String[] AUTO_DPI_SUFFIXES = {
        "youtube.com", "youtu.be", "googlevideo.com", "ytimg.com", "ggpht.com",
        "soundcloud.com", "sndcdn.com", "soundcloud.cloud",
        "bandcamp.com", "bcbits.com",
        "audius.co",
        "kavin.rocks", "nadeko.net", "perennialte.ch", "yewtu.be", "pipedapi",
        "spotify.com", "scdn.co", "deezer.com", "dzcdn.net"
    };

    private static final String[] DOH_JSON_ENDPOINTS = {
        "https://1.1.1.1/dns-query?name=%s&type=A",
        "https://1.0.0.1/dns-query?name=%s&type=A",
        "https://8.8.8.8/resolve?name=%s&type=A",
        "https://9.9.9.9:5053/dns-query?name=%s&type=A"
    };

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
        final long expiresAt;
        StrategyEntry(int mode, long expiresAt) {
            this.mode = mode;
            this.expiresAt = expiresAt;
        }
    }

    private static final ConcurrentHashMap<String, DnsEntry> dohCache = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, StrategyEntry> hostStrategy = new ConcurrentHashMap<>();
    private static final SSLSocketFactory DEFAULT_SSL = (SSLSocketFactory) SSLSocketFactory.getDefault();

    private IosgramDpiBypass() {
    }

    public static String modeLabel(int mode) {
        switch (mode) {
            case MODE_RECORD_SPLIT:
                return IosgramConfig.t("TLS Record Split", "TLS Record Split");
            case MODE_TCP_SPLIT:
                return IosgramConfig.t("SNI TCP Split", "SNI TCP Split");
            case MODE_OFF:
                return IosgramConfig.t("Выкл.", "Off");
            case MODE_AUTO:
            default:
                return IosgramConfig.t("Авто (рекомендуется)", "Auto (Recommended)");
        }
    }

    /** Returns true if DPI bypass should wrap HTTPS connections to {@code host}. */
    public static int effectiveModeForHost(String host) {
        final int pref = IosgramConfig.musicDpiBypassMode();
        if (pref == MODE_OFF || TextUtils.isEmpty(host)) {
            return MODE_OFF;
        }
        final String low = host.toLowerCase(Locale.ROOT);
        if (isIpLiteral(low) || "localhost".equals(low) || low.endsWith(".local")) {
            return MODE_OFF;
        }
        if (pref == MODE_RECORD_SPLIT || pref == MODE_TCP_SPLIT) {
            return pref;
        }
        final StrategyEntry cached = hostStrategy.get(low);
        if (cached != null && System.currentTimeMillis() < cached.expiresAt) {
            return cached.mode;
        }
        for (String suf : AUTO_DPI_SUFFIXES) {
            if (low.equals(suf) || low.endsWith("." + suf) || low.contains(suf)) {
                return MODE_RECORD_SPLIT;
            }
        }
        return MODE_OFF;
    }

    /** Called on TLS reset / timeout to rotate the host onto the next bypass strategy. Returns true if escalated for a single retry. */
    public static boolean noteHandshakeFailure(String hostOrUrl) {
        if (TextUtils.isEmpty(hostOrUrl) || IosgramConfig.musicDpiBypassMode() == MODE_OFF) return false;
        String host = hostOrUrl;
        if (host.contains("://")) {
            try {
                final String parsed = new java.net.URL(host).getHost();
                if (!TextUtils.isEmpty(parsed)) host = parsed;
            } catch (Throwable ignore) {}
        }
        final String low = host.toLowerCase(Locale.ROOT);
        if (isIpLiteral(low)) return false;
        final StrategyEntry prev = hostStrategy.get(low);
        final int next;
        if (prev == null) {
            next = MODE_RECORD_SPLIT;
        } else if (prev.mode == MODE_RECORD_SPLIT) {
            next = MODE_TCP_SPLIT;
        } else {
            next = MODE_RECORD_SPLIT;
        }
        hostStrategy.put(low, new StrategyEntry(next, System.currentTimeMillis() + HOST_TTL_MS));
        return prev == null || prev.mode != next;
    }

    /** Attaches the native DPI-bypass SSLSocketFactory to an HttpsURLConnection when applicable. */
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
            // Some ISP blocks return 10.x or 127.x or 0.x or 192.0.2.x
            if (b0 == 0 || b0 == 127) return true;
            if (b0 == 192 && b1 == 0 && (b[2] & 0xFF) == 2) return true;
        }
        return false;
    }

    /** Resolves host via system DNS first, falling back to DoH (1.1.1.1 / 8.8.8.8 / 9.9.9.9) if poisoned/failed. */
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
        // Try DoH first only for hosts explicitly flagged with handshake failures, otherwise try system DNS first
        final boolean preferDoh = hostStrategy.containsKey(low);
        if (preferDoh) {
            final InetAddress[] doh = queryDoh(low, Math.min(3500, timeoutMs));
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
        final InetAddress[] doh = queryDoh(low, Math.min(4000, timeoutMs));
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
                final String u = String.format(Locale.US, tmpl, URLEncoder.encode(host, "UTF-8"));
                c = (HttpsURLConnection) new URL(u).openConnection(Proxy.NO_PROXY);
                c.setConnectTimeout(timeoutMs);
                c.setReadTimeout(timeoutMs);
                c.setRequestProperty("Accept", "application/dns-json");
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1");
                if (c.getResponseCode() != 200) continue;
                final ByteArrayOutputStream bos = new ByteArrayOutputStream();
                try (InputStream is = c.getInputStream()) {
                    final byte[] buf = new byte[2048];
                    int n;
                    while ((n = is.read(buf)) > 0 && bos.size() < 32768) {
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
     * SSLSocketFactory that layers standard TLS (preserving full certificate & hostname verification!)
     * on top of a fragmenting TCP socket so DPI boxes fail to match the SNI field.
     */
    private static final class BypassSSLSocketFactory extends SSLSocketFactory {
        private final int mode;
        private final int connectTimeoutMs;

        BypassSSLSocketFactory(int mode, int connectTimeoutMs) {
            this.mode = mode;
            this.connectTimeoutMs = connectTimeoutMs;
        }

        @Override
        public String[] getDefaultCipherSuites() {
            return DEFAULT_SSL.getDefaultCipherSuites();
        }

        @Override
        public String[] getSupportedCipherSuites() {
            return DEFAULT_SSL.getSupportedCipherSuites();
        }

        @Override
        public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
            final Socket wrapped = new FragmentingSocket(s, mode);
            final SSLSocket ssl = (SSLSocket) DEFAULT_SSL.createSocket(wrapped, host, port, autoClose);
            return ssl;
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

    /**
     * Wraps a connected plain TCP Socket and splits ONLY the very first outbound TLS ClientHello
     * record across SNI boundary (either as 2 valid TLS records or small TCP_NODELAY segments).
     * All subsequent bytes pass straight through untouched with zero overhead.
     */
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
                        writeFragmentedClientHello(raw, b, off, len, mode);
                        return;
                    }
                    raw.write(b, off, len);
                }

                @Override
                public void write(int b) throws IOException {
                    raw.write(b);
                }

                @Override
                public void flush() throws IOException {
                    raw.flush();
                }

                @Override
                public void close() throws IOException {
                    raw.close();
                }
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
        // ContentType = Handshake (0x16), LegacyVersion = 0x03 0x00..0x04, HandshakeType = ClientHello (0x01)
        return (b[off] & 0xFF) == 0x16
            && (b[off + 1] & 0xFF) == 0x03
            && (b[off + 5] & 0xFF) == 0x01;
    }

    /** Finds midpoint offset (relative to {@code off}) inside TLS SNI host_name extension, or -1. */
    private static int findSniMidOffset(byte[] b, int off, int len) {
        try {
            int p = off + 5; // start of Handshake header
            final int end = off + len;
            if (p + 38 >= end) return -1;
            p += 4; // handshake type + 3-byte length
            p += 2; // client_version
            p += 32; // random
            if (p >= end) return -1;
            int sidLen = b[p] & 0xFF;
            p += 1 + sidLen;
            if (p + 2 > end) return -1;
            int csLen = ((b[p] & 0xFF) << 8) | (b[p + 1] & 0xFF);
            p += 2 + csLen;
            if (p >= end) return -1;
            int cmLen = b[p] & 0xFF;
            p += 1 + cmLen;
            if (p + 2 > end) return -1;
            int extTotal = ((b[p] & 0xFF) << 8) | (b[p + 1] & 0xFF);
            p += 2;
            final int extEnd = Math.min(end, p + extTotal);
            while (p + 4 <= extEnd) {
                int extType = ((b[p] & 0xFF) << 8) | (b[p + 1] & 0xFF);
                int extLen = ((b[p + 2] & 0xFF) << 8) | (b[p + 3] & 0xFF);
                p += 4;
                if (extType == 0 && extLen > 5 && p + extLen <= extEnd) {
                    // server_name list (2) + name_type (1) + host_name length (2) + host_name bytes
                    int nameLen = ((b[p + 3] & 0xFF) << 8) | (b[p + 4] & 0xFF);
                    int nameStart = p + 5;
                    if (nameLen >= 2 && nameStart + nameLen <= extEnd) {
                        return (nameStart - off) + Math.max(1, nameLen / 2);
                    }
                }
                p += extLen;
            }
        } catch (Throwable ignore) {
        }
        return -1;
    }

    private static void writeFragmentedClientHello(OutputStream raw, byte[] b, int off, int len, int mode) throws IOException {
        final int recordLen = ((b[off + 3] & 0xFF) << 8) | (b[off + 4] & 0xFF);
        int sniMid = findSniMidOffset(b, off, len);
        if (sniMid <= 6 || sniMid >= len - 2) {
            sniMid = Math.min(len - 2, Math.max(8, len / 3));
        }
        try {
            if (mode == MODE_RECORD_SPLIT && 5 + recordLen == len && recordLen > 12) {
                // Split one TLS handshake record into 2 RFC-valid TLS handshake records right inside the SNI hostname
                final int part1Payload = Math.max(2, Math.min(recordLen - 2, sniMid - 5));
                final int part2Payload = recordLen - part1Payload;
                final byte vMaj = b[off + 1];
                final byte vMin = b[off + 2];

                final byte[] r1 = new byte[5 + part1Payload];
                r1[0] = 0x16; r1[1] = vMaj; r1[2] = vMin;
                r1[3] = (byte) ((part1Payload >> 8) & 0xFF);
                r1[4] = (byte) (part1Payload & 0xFF);
                System.arraycopy(b, off + 5, r1, 5, part1Payload);

                final byte[] r2 = new byte[5 + part2Payload];
                r2[0] = 0x16; r2[1] = vMaj; r2[2] = vMin;
                r2[3] = (byte) ((part2Payload >> 8) & 0xFF);
                r2[4] = (byte) (part2Payload & 0xFF);
                System.arraycopy(b, off + 5 + part1Payload, r2, 5, part2Payload);

                // Also split first byte on TCP level so byte-0 + record-boundary DPI rules both miss
                raw.write(r1, 0, 1);
                raw.flush();
                raw.write(r1, 1, r1.length - 1);
                raw.flush();
                try { Thread.sleep(2L); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
                raw.write(r2, 0, r2.length);
                raw.flush();
                return;
            }
            // MODE_TCP_SPLIT: send in 3 TCP segments straddling the SNI hostname
            raw.write(b, off, 2);
            raw.flush();
            final int midCount = sniMid - 2;
            if (midCount > 0) {
                raw.write(b, off + 2, midCount);
                raw.flush();
                try { Thread.sleep(2L); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
            }
            raw.write(b, off + sniMid, len - sniMid);
            raw.flush();
        } catch (IOException e) {
            FileLog.e(e);
            throw e;
        }
    }
}
