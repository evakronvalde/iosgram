package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.Base64;

import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Authenticator;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.Proxy;
import java.net.Socket;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import org.telegram.tlgen.*;

/**
 * Proxy-aware HTTP helper for iOSgram music, metadata, lyrics, and inline tools.
 * <ul>
 *   <li>Supports an optional dedicated Music Proxy ({@code socks5://[user:pass@]host:port} or
 *       {@code http://[user:pass@]host:port}) configured in Music Sources;</li>
 *   <li>For HTTPS over SOCKS5 uses a real RFC 1928 {@code ATYP=0x03} tunnel with <b>remote DNS</b>
 *       resolution and RFC 1929 username/password auth, preventing ISP DNS poisoning/leaks;</li>
 *   <li>For HTTPS over HTTP proxies uses an RFC 7231 {@code CONNECT} tunnel with Basic auth;</li>
 *   <li>Never routes non-Telegram external domains into the local {@code tgwsproxy} bridge
 *       (which only forwards Telegram DC IPs);</li>
 *   <li>Honors optional strict fail-closed mode when an MTProto-only proxy is active.</li>
 * </ul>
 */
public final class IosgramHttp {

    private static final String MOBILE_UA = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1";

    private IosgramHttp() {
    }

    /** Parsed proxy endpoint descriptor. */
    public static final class ProxySpec {
        public final boolean isSocks5;
        public final String host;
        public final int port;
        public final String user;
        public final String pass;

        ProxySpec(boolean isSocks5, String host, int port, String user, String pass) {
            this.isSocks5 = isSocks5;
            this.host = host;
            this.port = port;
            this.user = user != null ? user : "";
            this.pass = pass != null ? pass : "";
        }

        public String summary() {
            return (isSocks5 ? "SOCKS5 " : "HTTP ") + host + ":" + port;
        }
    }

    /** Parses {@code socks5://[user:pass@]host:port}, {@code http://...}, or bare {@code host:port} (defaults to SOCKS5). */
    public static ProxySpec parseProxyUrl(String raw) {
        if (TextUtils.isEmpty(raw)) return null;
        String s = raw.trim();
        if (!s.contains("://")) {
            s = "socks5://" + s;
        }
        try {
            final URI uri = new URI(s);
            final String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "socks5";
            final boolean isSocks5;
            if ("socks5".equals(scheme) || "socks5h".equals(scheme) || "socks".equals(scheme)) {
                isSocks5 = true;
            } else if ("http".equals(scheme) || "https".equals(scheme)) {
                isSocks5 = false;
            } else {
                return null;
            }
            final String host = uri.getHost();
            final int port = uri.getPort();
            if (TextUtils.isEmpty(host) || port <= 0 || port > 65535) return null;
            String user = "";
            String pass = "";
            final String ui = uri.getRawUserInfo();
            if (!TextUtils.isEmpty(ui)) {
                final int sep = ui.indexOf(':');
                if (sep >= 0) {
                    user = URLDecoder.decode(ui.substring(0, sep), "UTF-8");
                    pass = URLDecoder.decode(ui.substring(sep + 1), "UTF-8");
                } else {
                    user = URLDecoder.decode(ui, "UTF-8");
                }
            }
            return new ProxySpec(isSocks5, host, port, user, pass);
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static boolean isLoopbackHost(String host) {
        if (TextUtils.isEmpty(host)) return false;
        final String h = host.trim().toLowerCase(Locale.ROOT);
        return "127.0.0.1".equals(h) || "localhost".equals(h) || "::1".equals(h) || "[::1]".equals(h);
    }

    private static boolean isLocalTgWsProxy(String host, int port) {
        return isLoopbackHost(host) && port == IosgramWsProxy.port() && (IosgramWsProxy.isRunning() || IosgramWsProxy.enabled());
    }

    private static volatile boolean authInstalled;

    private static synchronized void ensureSocksAuthenticator(ProxySpec spec) {
        if (authInstalled && spec == null) return;
        authInstalled = true;
        try {
            Authenticator.setDefault(new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    try {
                        if (getRequestorType() != RequestorType.PROXY) return null;
                        final String reqHost = getRequestingHost();
                        final int reqPort = getRequestingPort();
                        final ProxySpec custom = parseProxyUrl(IosgramConfig.musicProxyUrl());
                        if (custom != null && !TextUtils.isEmpty(custom.user)
                                && custom.host.equalsIgnoreCase(reqHost) && custom.port == reqPort) {
                            return new PasswordAuthentication(custom.user, custom.pass.toCharArray());
                        }
                        final SharedPreferences prefs = MessagesController.getGlobalMainSettings();
                        if (prefs == null || !prefs.getBoolean("proxy_enabled", false)) return null;
                        final String configuredHost = prefs.getString("proxy_ip", "");
                        final int configuredPort = prefs.getInt("proxy_port", 1080);
                        if (TextUtils.isEmpty(configuredHost) || TextUtils.isEmpty(reqHost)
                                || !configuredHost.equalsIgnoreCase(reqHost)
                                || configuredPort != reqPort) return null;
                        final String user = prefs.getString("proxy_user", "");
                        final String pass = prefs.getString("proxy_pass", "");
                        if (!TextUtils.isEmpty(user)) {
                            return new PasswordAuthentication(user, pass != null ? pass.toCharArray() : new char[0]);
                        }
                    } catch (Throwable ignore) {
                    }
                    return null;
                }
            });
        } catch (Throwable ignore) {
        }
    }

    /** Returns the active external proxy specification (dedicated Music Proxy first, then Telegram SOCKS5). */
    public static ProxySpec activeExternalProxy() {
        final ProxySpec custom = parseProxyUrl(IosgramConfig.musicProxyUrl());
        if (custom != null && !isLocalTgWsProxy(custom.host, custom.port)) {
            return custom;
        }
        final SharedPreferences prefs = MessagesController.getGlobalMainSettings();
        if (prefs != null && prefs.getBoolean("proxy_enabled", false)) {
            final String secret = prefs.getString("proxy_secret", "");
            if (TextUtils.isEmpty(secret)) {
                final String ip = prefs.getString("proxy_ip", "");
                final int port = prefs.getInt("proxy_port", 1080);
                if (!TextUtils.isEmpty(ip) && port > 0 && port <= 65535 && !isLocalTgWsProxy(ip, port)) {
                    final String user = prefs.getString("proxy_user", "");
                    final String pass = prefs.getString("proxy_pass", "");
                    return new ProxySpec(true, ip.trim(), port, user, pass);
                }
            }
        }
        return null;
    }

    public static HttpURLConnection open(String urlString, int connectTimeoutMs, int readTimeoutMs) throws IOException {
        final URL url = new URL(urlString);
        final int cTimeout = Math.max(1500, connectTimeoutMs);
        final int rTimeout = Math.max(2000, readTimeoutMs);

        // 1. Dedicated Music Proxy (always takes precedence over Telegram's proxy settings)
        final ProxySpec custom = parseProxyUrl(IosgramConfig.musicProxyUrl());
        if (custom != null && !isLocalTgWsProxy(custom.host, custom.port)) {
            return openViaProxy(url, custom, cTimeout, rTimeout);
        }

        // 2. Telegram's configured proxy
        final SharedPreferences prefs = MessagesController.getGlobalMainSettings();
        final boolean proxyEnabled = prefs != null && prefs.getBoolean("proxy_enabled", false);
        if (proxyEnabled) {
            final String secret = prefs.getString("proxy_secret", "");
            final String ip = prefs.getString("proxy_ip", "");
            final int port = prefs.getInt("proxy_port", 1080);

            if (!TextUtils.isEmpty(secret)) {
                // MTProto proxy (and local tgwsproxy) ONLY forward Telegram DC traffic, never external HTTPS.
                if (IosgramConfig.strictNoDirectHttpUnderMtproto()) {
                    throw new IOException("Blocked external HTTP request while MTProto-only proxy is active (strict mode)");
                }
                final HttpURLConnection byeConn = tryOpenViaByeDpi(url, cTimeout, rTimeout);
                if (byeConn != null) {
                    byeConn.setRequestProperty("User-Agent", MOBILE_UA);
                    return byeConn;
                }
                final HttpURLConnection conn = (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
                if (conn instanceof HttpsURLConnection) {
                    IosgramDpiBypass.applyIfNeeded((HttpsURLConnection) conn, url, cTimeout);
                }
                conn.setRequestProperty("User-Agent", MOBILE_UA);
                conn.setConnectTimeout(cTimeout);
                conn.setReadTimeout(rTimeout);
                return conn;
            }

            if (isLocalTgWsProxy(ip, port)) {
                // Local tgwsproxy SOCKS5 only tunnels Telegram DC CIDRs — bypass it for external music/web hosts!
                if (IosgramConfig.strictNoDirectHttpUnderMtproto()) {
                    throw new IOException("Blocked external HTTP request while Telegram-only WS-Proxy is active (strict mode)");
                }
                final HttpURLConnection byeConn = tryOpenViaByeDpi(url, cTimeout, rTimeout);
                if (byeConn != null) {
                    return byeConn;
                }
                final HttpURLConnection conn = (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
                if (conn instanceof HttpsURLConnection) {
                    IosgramDpiBypass.applyIfNeeded((HttpsURLConnection) conn, url, cTimeout);
                }
                conn.setConnectTimeout(cTimeout);
                conn.setReadTimeout(rTimeout);
                return conn;
            }

            if (!TextUtils.isEmpty(ip) && port > 0 && port <= 65535) {
                final String user = prefs.getString("proxy_user", "");
                final String pass = prefs.getString("proxy_pass", "");
                return openViaProxy(url, new ProxySpec(true, ip.trim(), port, user, pass), cTimeout, rTimeout);
            }
        }

        // 3. Direct HTTPS (bypassing any dead local tgwsproxy) — prefer embedded ByeDPI SOCKS5 for RF-blocked hosts
        final HttpURLConnection byeConn = tryOpenViaByeDpi(url, cTimeout, rTimeout);
        if (byeConn != null) {
            return byeConn;
        }
        final HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        if (conn instanceof HttpsURLConnection) {
            IosgramDpiBypass.applyIfNeeded((HttpsURLConnection) conn, url, cTimeout);
        }
        conn.setConnectTimeout(cTimeout);
        conn.setReadTimeout(rTimeout);
        return conn;
    }

    private static HttpURLConnection tryOpenViaByeDpi(URL url, int connectTimeoutMs, int readTimeoutMs) {
        if (url == null) return null;
        final String host = url.getHost();
        if (!IosgramDpiBypass.shouldRouteViaByeDpi(host)) return null;
        final int byePort = IosgramDpiBypass.ensureByeDpiPort();
        if (byePort <= 0) return null;
        try {
            final String dohIp = IosgramDpiBypass.peekDohIpv4ForHost(host);
            return openDirectlyViaByeDpi(url, byePort, connectTimeoutMs, readTimeoutMs, dohIp);
        } catch (Throwable ignore) {
            return null;
        }
    }

    /**
     * Phase 9 #6: Opens an HTTP/HTTPS connection STRICTLY through the local embedded ByeDPI
     * HTTP CONNECT proxy ({@code 127.0.0.1:byePort}) using {@link Proxy.Type#HTTP}.
     *
     * Unlike {@code Proxy.NO_PROXY} + custom {@link SSLSocketFactory} (where Android's OkHttp
     * HttpsURLConnection performs system DNS and opens a direct TCP connection to the blocked
     * remote IP *before* calling createSocket!), {@link Proxy.Type#HTTP} connects strictly to
     * {@code 127.0.0.1:byePort} and sends {@code CONNECT host:443 HTTP/1.1} directly to ciadpi.
     *
     * When {@code dohIpv4Override} is supplied (poisoned ISP DNS fallback), the CONNECT target
     * is the clean DoH IPv4 while {@code Host}, TLS SNI, and HTTPS hostname verification still
     * use the real domain name so ciadpi parses the SNI and TLS certificate checks pass intact.
     */
    static HttpURLConnection openDirectlyViaByeDpi(URL url, int byePort, int connectTimeoutMs, int readTimeoutMs, String dohIpv4Override) throws IOException {
        final Proxy httpProxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", byePort));
        final boolean isHttps = "https".equalsIgnoreCase(url.getProtocol());
        if (isHttps && !TextUtils.isEmpty(dohIpv4Override)) {
            final String realHost = url.getHost();
            final int realPort = url.getPort() > 0 ? url.getPort() : 443;
            final URL ipUrl = new URL("https", dohIpv4Override, realPort, url.getFile());
            final HttpsURLConnection conn = (HttpsURLConnection) ipUrl.openConnection(httpProxy);
            conn.setRequestProperty("Host", url.getPort() > 0 ? (realHost + ":" + realPort) : realHost);
            conn.setSSLSocketFactory(new SniOverrideSslSocketFactory(realHost, realPort));
            conn.setHostnameVerifier((hostname, session) ->
                HttpsURLConnection.getDefaultHostnameVerifier().verify(realHost, session));
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            return conn;
        }
        final HttpURLConnection conn = (HttpURLConnection) url.openConnection(httpProxy);
        conn.setConnectTimeout(connectTimeoutMs);
        conn.setReadTimeout(readTimeoutMs);
        return conn;
    }

    /** Wraps the already-connected HTTP CONNECT tunnel socket with the true domain SNI + cert check. */
    private static final class SniOverrideSslSocketFactory extends SSLSocketFactory {
        private final SSLSocketFactory delegate = (SSLSocketFactory) SSLSocketFactory.getDefault();
        private final String sniHost;
        private final int sniPort;

        SniOverrideSslSocketFactory(String sniHost, int sniPort) {
            this.sniHost = sniHost;
            this.sniPort = sniPort;
        }

        private Socket applySni(Socket raw, int port) throws IOException {
            final Socket ssl = delegate.createSocket(raw, sniHost, port > 0 ? port : sniPort, true);
            if (ssl instanceof SSLSocket) {
                return new SniPinnedSslSocket((SSLSocket) ssl, sniHost);
            }
            return ssl;
        }

        @Override public String[] getDefaultCipherSuites() { return delegate.getDefaultCipherSuites(); }
        @Override public String[] getSupportedCipherSuites() { return delegate.getSupportedCipherSuites(); }
        @Override public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
            return applySni(s, port);
        }
        @Override public Socket createSocket(String host, int port) throws IOException {
            return delegate.createSocket(sniHost, port);
        }
        @Override public Socket createSocket(String host, int port, InetAddress localHost, int localPort) throws IOException {
            return delegate.createSocket(sniHost, port, localHost, localPort);
        }
        @Override public Socket createSocket(InetAddress host, int port) throws IOException {
            return delegate.createSocket(host, port);
        }
        @Override public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) throws IOException {
            return delegate.createSocket(address, port, localAddress, localPort);
        }
    }

    /**
     * SSLSocket wrapper that pins TLS SNI and peer hostname to the real domain name when the
     * underlying HTTP CONNECT tunnel targeted a clean DoH IPv4 literal.
     *
     * Android's internal HttpURLConnection/OkHttp calls {@code setHostname(ipLiteral)} and/or
     * {@code setSSLParameters(...)} AFTER {@link SSLSocketFactory#createSocket}, which wipes out
     * SNI on Conscrypt/BoringSSL (causing {@code No subjectAltNames on the certificate match} on
     * Google/YouTube and {@code SSLV3_ALERT_HANDSHAKE_FAILURE} on CloudFront/SoundCloud).
     * Re-applying the real domain right before handshake (and intercepting {@code setHostname})
     * preserves both real SNI and strict hostname verification against {@code sniHost}.
     */
    private static final class SniPinnedSslSocket extends SSLSocket {
        private final SSLSocket d;
        private final String sniHost;
        private boolean sniApplied;

        SniPinnedSslSocket(SSLSocket delegate, String sniHost) {
            this.d = delegate;
            this.sniHost = sniHost;
            enforceSni();
        }

        private void enforceSni() {
            if (TextUtils.isEmpty(sniHost)) return;
            try {
                final java.lang.reflect.Method m = d.getClass().getMethod("setHostname", String.class);
                m.invoke(d, sniHost);
            } catch (Throwable ignore) {
            }
            try {
                final SSLParameters p = d.getSSLParameters();
                if (p != null) {
                    if (android.os.Build.VERSION.SDK_INT >= 24) {
                        p.setServerNames(java.util.Collections.singletonList(new javax.net.ssl.SNIHostName(sniHost)));
                    }
                    // Disable Conscrypt's automatic IP-literal endpoint check against the CONNECT IP;
                    // HttpsURLConnection's HostnameVerifier strictly checks the cert against sniHost.
                    p.setEndpointIdentificationAlgorithm("");
                    d.setSSLParameters(p);
                }
            } catch (Throwable ignore) {
            }
            sniApplied = true;
        }

        /** Intercepts Android OkHttp reflection call {@code Platform.configureTlsExtensions}. */
        @SuppressWarnings("unused")
        public void setHostname(String ignoredIpHost) {
            enforceSni();
        }

        /** Forward Conscrypt session-ticket reflection call cleanly. */
        @SuppressWarnings("unused")
        public void setUseSessionTickets(boolean useSessionTickets) {
            try {
                d.getClass().getMethod("setUseSessionTickets", boolean.class).invoke(d, useSessionTickets);
            } catch (Throwable ignore) {
            }
        }

        /** Forward Conscrypt ALPN reflection call cleanly. */
        @SuppressWarnings("unused")
        public void setAlpnProtocols(byte[] alpnProtocols) {
            try {
                d.getClass().getMethod("setAlpnProtocols", byte[].class).invoke(d, (Object) alpnProtocols);
            } catch (Throwable ignore) {
            }
        }

        /** Forward Conscrypt ALPN getter reflection call cleanly. */
        @SuppressWarnings("unused")
        public byte[] getAlpnSelectedProtocol() {
            try {
                return (byte[]) d.getClass().getMethod("getAlpnSelectedProtocol").invoke(d);
            } catch (Throwable ignore) {
                return null;
            }
        }

        @Override public void startHandshake() throws IOException {
            enforceSni();
            d.startHandshake();
        }
        @Override public javax.net.ssl.SSLSession getSession() {
            if (!sniApplied) enforceSni();
            return d.getSession();
        }
        @Override public InputStream getInputStream() throws IOException {
            enforceSni();
            return d.getInputStream();
        }
        @Override public OutputStream getOutputStream() throws IOException {
            enforceSni();
            return d.getOutputStream();
        }
        @Override public void setSSLParameters(SSLParameters params) {
            if (params != null) {
                if (android.os.Build.VERSION.SDK_INT >= 24 && !TextUtils.isEmpty(sniHost)) {
                    try {
                        params.setServerNames(java.util.Collections.singletonList(new javax.net.ssl.SNIHostName(sniHost)));
                    } catch (Throwable ignore) {
                    }
                }
                params.setEndpointIdentificationAlgorithm("");
            }
            d.setSSLParameters(params);
            enforceSni();
        }
        @Override public SSLParameters getSSLParameters() { return d.getSSLParameters(); }
        @Override public String[] getSupportedCipherSuites() { return d.getSupportedCipherSuites(); }
        @Override public String[] getEnabledCipherSuites() { return d.getEnabledCipherSuites(); }
        @Override public void setEnabledCipherSuites(String[] suites) { d.setEnabledCipherSuites(suites); }
        @Override public String[] getSupportedProtocols() { return d.getSupportedProtocols(); }
        @Override public String[] getEnabledProtocols() { return d.getEnabledProtocols(); }
        @Override public void setEnabledProtocols(String[] protocols) { d.setEnabledProtocols(protocols); }
        @Override public void addHandshakeCompletedListener(javax.net.ssl.HandshakeCompletedListener l) { d.addHandshakeCompletedListener(l); }
        @Override public void removeHandshakeCompletedListener(javax.net.ssl.HandshakeCompletedListener l) { d.removeHandshakeCompletedListener(l); }
        @Override public void setUseClientMode(boolean mode) { d.setUseClientMode(mode); }
        @Override public boolean getUseClientMode() { return d.getUseClientMode(); }
        @Override public void setNeedClientAuth(boolean need) { d.setNeedClientAuth(need); }
        @Override public boolean getNeedClientAuth() { return d.getNeedClientAuth(); }
        @Override public void setWantClientAuth(boolean want) { d.setWantClientAuth(want); }
        @Override public boolean getWantClientAuth() { return d.getWantClientAuth(); }
        @Override public void setEnableSessionCreation(boolean flag) { d.setEnableSessionCreation(flag); }
        @Override public boolean getEnableSessionCreation() { return d.getEnableSessionCreation(); }
        @Override public synchronized void close() throws IOException { d.close(); }
        @Override public boolean isClosed() { return d.isClosed(); }
        @Override public boolean isConnected() { return d.isConnected(); }
        @Override public boolean isBound() { return d.isBound(); }
        @Override public boolean isInputShutdown() { return d.isInputShutdown(); }
        @Override public boolean isOutputShutdown() { return d.isOutputShutdown(); }
        @Override public void shutdownInput() throws IOException { d.shutdownInput(); }
        @Override public void shutdownOutput() throws IOException { d.shutdownOutput(); }
        @Override public InetAddress getInetAddress() { return d.getInetAddress(); }
        @Override public InetAddress getLocalAddress() { return d.getLocalAddress(); }
        @Override public int getPort() { return d.getPort(); }
        @Override public int getLocalPort() { return d.getLocalPort(); }
        @Override public java.net.SocketAddress getRemoteSocketAddress() { return d.getRemoteSocketAddress(); }
        @Override public java.net.SocketAddress getLocalSocketAddress() { return d.getLocalSocketAddress(); }
        @Override public synchronized void setSoTimeout(int timeout) throws java.net.SocketException { d.setSoTimeout(timeout); }
        @Override public synchronized int getSoTimeout() throws java.net.SocketException { return d.getSoTimeout(); }
        @Override public void setTcpNoDelay(boolean on) throws java.net.SocketException { d.setTcpNoDelay(on); }
        @Override public boolean getTcpNoDelay() throws java.net.SocketException { return d.getTcpNoDelay(); }
        @Override public void setSoLinger(boolean on, int linger) throws java.net.SocketException { d.setSoLinger(on, linger); }
        @Override public int getSoLinger() throws java.net.SocketException { return d.getSoLinger(); }
        @Override public void setKeepAlive(boolean on) throws java.net.SocketException { d.setKeepAlive(on); }
        @Override public boolean getKeepAlive() throws java.net.SocketException { return d.getKeepAlive(); }
        @Override public void setReuseAddress(boolean on) throws java.net.SocketException { d.setReuseAddress(on); }
        @Override public boolean getReuseAddress() throws java.net.SocketException { return d.getReuseAddress(); }
        @Override public synchronized void setSendBufferSize(int size) throws java.net.SocketException { d.setSendBufferSize(size); }
        @Override public synchronized int getSendBufferSize() throws java.net.SocketException { return d.getSendBufferSize(); }
        @Override public synchronized void setReceiveBufferSize(int size) throws java.net.SocketException { d.setReceiveBufferSize(size); }
        @Override public synchronized int getReceiveBufferSize() throws java.net.SocketException { return d.getReceiveBufferSize(); }
        @Override public void setTrafficClass(int tc) throws java.net.SocketException { d.setTrafficClass(tc); }
        @Override public int getTrafficClass() throws java.net.SocketException { return d.getTrafficClass(); }
        @Override public void setOOBInline(boolean on) throws java.net.SocketException { d.setOOBInline(on); }
        @Override public boolean getOOBInline() throws java.net.SocketException { return d.getOOBInline(); }
        @Override public void sendUrgentData(int data) throws IOException { d.sendUrgentData(data); }
        @Override public void bind(java.net.SocketAddress bindpoint) throws IOException { d.bind(bindpoint); }
        @Override public void connect(java.net.SocketAddress endpoint) throws IOException { d.connect(endpoint); }
        @Override public void connect(java.net.SocketAddress endpoint, int timeout) throws IOException { d.connect(endpoint, timeout); }
        @Override public java.nio.channels.SocketChannel getChannel() { return d.getChannel(); }
        @Override public String getApplicationProtocol() {
            return android.os.Build.VERSION.SDK_INT >= 29 ? d.getApplicationProtocol() : "";
        }
        @Override public String getHandshakeApplicationProtocol() {
            return android.os.Build.VERSION.SDK_INT >= 29 ? d.getHandshakeApplicationProtocol() : "";
        }
        @Override public javax.net.ssl.SSLSession getHandshakeSession() {
            return android.os.Build.VERSION.SDK_INT >= 24 ? d.getHandshakeSession() : null;
        }
    }

    private static HttpURLConnection openViaProxy(URL url, ProxySpec spec, int connectTimeoutMs, int readTimeoutMs) throws IOException {
        final boolean isHttps = "https".equalsIgnoreCase(url.getProtocol());
        if (isHttps && !spec.isSocks5) {
            // For HTTP CONNECT proxies, use native Proxy.Type.HTTP so Android OkHttp tunnels via
            // CONNECT without performing local DNS or opening a direct blocked TCP connection first.
            final Proxy javaProxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress(spec.host, spec.port));
            final HttpsURLConnection conn = (HttpsURLConnection) url.openConnection(javaProxy);
            if (!TextUtils.isEmpty(spec.user)) {
                final String creds = Base64.encodeToString(
                        (spec.user + ":" + spec.pass).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                conn.setRequestProperty("Proxy-Authorization", "Basic " + creds);
            }
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            return conn;
        }
        if (isHttps) {
            // SOCKS5 remote DNS tunnel (ATYP=0x03)
            final String targetHost = url.getHost();
            final int targetPort = url.getPort() > 0 ? url.getPort() : 443;
            final HttpsURLConnection conn = (HttpsURLConnection) url.openConnection(Proxy.NO_PROXY);
            conn.setSSLSocketFactory(new TunnelSslSocketFactory(spec, targetHost, targetPort, connectTimeoutMs, readTimeoutMs));
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            return conn;
        }
        // Plain HTTP fallback
        if (!TextUtils.isEmpty(spec.user)) {
            ensureSocksAuthenticator(spec);
        }
        final Proxy javaProxy = new Proxy(
                spec.isSocks5 ? Proxy.Type.SOCKS : Proxy.Type.HTTP,
                InetSocketAddress.createUnresolved(spec.host, spec.port));
        final HttpURLConnection conn = (HttpURLConnection) url.openConnection(javaProxy);
        if (!spec.isSocks5 && !TextUtils.isEmpty(spec.user)) {
            final String creds = Base64.encodeToString(
                    (spec.user + ":" + spec.pass).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
            conn.setRequestProperty("Proxy-Authorization", "Basic " + creds);
        }
        conn.setConnectTimeout(connectTimeoutMs);
        conn.setReadTimeout(readTimeoutMs);
        return conn;
    }

    /** Opens a TCP tunnel to {@code targetHost:targetPort} using RFC 1928 SOCKS5 (remote DNS ATYP=0x03) + RFC 1929 auth. */
    private static Socket dialSocks5(ProxySpec spec, String targetHost, int targetPort, int connectTimeoutMs, int readTimeoutMs) throws IOException {
        final Socket s = new Socket();
        boolean ok = false;
        try {
            s.connect(new InetSocketAddress(spec.host, spec.port), connectTimeoutMs);
            s.setSoTimeout(Math.max(connectTimeoutMs, readTimeoutMs));
            final OutputStream out = s.getOutputStream();
            final InputStream in = s.getInputStream();

            final boolean hasAuth = !TextUtils.isEmpty(spec.user);
            if (hasAuth) {
                out.write(new byte[]{0x05, 0x02, 0x00, 0x02});
            } else {
                out.write(new byte[]{0x05, 0x01, 0x00});
            }
            out.flush();

            final byte[] greet = readFully(in, 2);
            if (greet[0] != 0x05) {
                throw new IOException("SOCKS5 invalid version: " + (greet[0] & 0xFF));
            }
            final int method = greet[1] & 0xFF;
            if (method == 0x02) {
                if (!hasAuth) {
                    throw new IOException("SOCKS5 proxy requires authentication");
                }
                final byte[] u = spec.user.getBytes(StandardCharsets.UTF_8);
                final byte[] p = spec.pass.getBytes(StandardCharsets.UTF_8);
                if (u.length > 255 || p.length > 255) {
                    throw new IOException("SOCKS5 credentials too long");
                }
                final byte[] authReq = new byte[3 + u.length + p.length];
                authReq[0] = 0x01;
                authReq[1] = (byte) u.length;
                System.arraycopy(u, 0, authReq, 2, u.length);
                authReq[2 + u.length] = (byte) p.length;
                System.arraycopy(p, 0, authReq, 3 + u.length, p.length);
                out.write(authReq);
                out.flush();
                final byte[] authRep = readFully(in, 2);
                if (authRep[1] != 0x00) {
                    throw new IOException("SOCKS5 authentication failed (status=" + (authRep[1] & 0xFF) + ")");
                }
            } else if (method != 0x00) {
                throw new IOException("SOCKS5 no acceptable auth method: " + method);
            }

            // CONNECT with ATYP=0x03 (domain name resolved remotely by proxy)
            final byte[] hostBytes = targetHost.getBytes(StandardCharsets.UTF_8);
            if (hostBytes.length == 0 || hostBytes.length > 255) {
                throw new IOException("SOCKS5 invalid target hostname length");
            }
            final byte[] req = new byte[7 + hostBytes.length];
            req[0] = 0x05; // VER
            req[1] = 0x01; // CMD = CONNECT
            req[2] = 0x00; // RSV
            req[3] = 0x03; // ATYP = DOMAINNAME (remote DNS!)
            req[4] = (byte) hostBytes.length;
            System.arraycopy(hostBytes, 0, req, 5, hostBytes.length);
            req[5 + hostBytes.length] = (byte) ((targetPort >> 8) & 0xFF);
            req[6 + hostBytes.length] = (byte) (targetPort & 0xFF);
            out.write(req);
            out.flush();

            final byte[] hdr = readFully(in, 4);
            if (hdr[0] != 0x05) {
                throw new IOException("SOCKS5 bad reply version");
            }
            if (hdr[1] != 0x00) {
                throw new IOException("SOCKS5 connect refused (rep=" + (hdr[1] & 0xFF) + ")");
            }
            final int atyp = hdr[3] & 0xFF;
            if (atyp == 0x01) {
                readFully(in, 4 + 2);
            } else if (atyp == 0x03) {
                final int len = readFully(in, 1)[0] & 0xFF;
                readFully(in, len + 2);
            } else if (atyp == 0x04) {
                readFully(in, 16 + 2);
            } else {
                throw new IOException("SOCKS5 unknown ATYP in reply: " + atyp);
            }
            ok = true;
            return s;
        } finally {
            if (!ok) {
                try {
                    s.close();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    /** Opens a TCP tunnel via HTTP CONNECT (RFC 7231), delegating DNS resolution to the HTTP proxy. */
    private static Socket dialHttpConnect(ProxySpec spec, String targetHost, int targetPort, int connectTimeoutMs, int readTimeoutMs) throws IOException {
        final Socket s = new Socket();
        boolean ok = false;
        try {
            s.connect(new InetSocketAddress(spec.host, spec.port), connectTimeoutMs);
            s.setSoTimeout(Math.max(connectTimeoutMs, readTimeoutMs));
            final String authority = targetHost.contains(":") ? ("[" + targetHost + "]:" + targetPort) : (targetHost + ":" + targetPort);
            final StringBuilder sb = new StringBuilder();
            sb.append("CONNECT ").append(authority).append(" HTTP/1.1\r\n");
            sb.append("Host: ").append(authority).append("\r\n");
            if (!TextUtils.isEmpty(spec.user)) {
                final String creds = Base64.encodeToString(
                        (spec.user + ":" + spec.pass).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                sb.append("Proxy-Authorization: Basic ").append(creds).append("\r\n");
            }
            sb.append("Proxy-Connection: keep-alive\r\n\r\n");
            final OutputStream out = s.getOutputStream();
            out.write(sb.toString().getBytes(StandardCharsets.ISO_8859_1));
            out.flush();

            final InputStream in = s.getInputStream();
            final String statusLine = readAsciiLine(in);
            if (statusLine == null || (!statusLine.contains(" 200 ") && !statusLine.endsWith(" 200"))) {
                throw new IOException("HTTP proxy CONNECT failed: " + statusLine);
            }
            int headerCount = 0;
            String line;
            while ((line = readAsciiLine(in)) != null && !line.isEmpty()) {
                if (++headerCount > 64) {
                    throw new IOException("HTTP proxy response headers too large");
                }
            }
            ok = true;
            return s;
        } finally {
            if (!ok) {
                try {
                    s.close();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    private static byte[] readFully(InputStream in, int len) throws IOException {
        final byte[] buf = new byte[len];
        int off = 0;
        while (off < len) {
            final int n = in.read(buf, off, len - off);
            if (n < 0) {
                throw new IOException("Unexpected EOF during proxy handshake");
            }
            off += n;
        }
        return buf;
    }

    private static String readAsciiLine(InputStream in) throws IOException {
        final ByteArrayOutputStream bos = new ByteArrayOutputStream(128);
        int prev = -1;
        for (int i = 0; i < 4096; i++) {
            final int b = in.read();
            if (b < 0) return bos.size() == 0 ? null : bos.toString("ISO-8859-1");
            if (b == '\n') {
                final byte[] raw = bos.toByteArray();
                final int len = (prev == '\r' && raw.length > 0) ? raw.length - 1 : raw.length;
                return new String(raw, 0, len, StandardCharsets.ISO_8859_1);
            }
            bos.write(b);
            prev = b;
        }
        throw new IOException("HTTP proxy header line too long");
    }

    /**
     * SSLSocketFactory that tunnels TLS directly through SOCKS5 (remote DNS) or HTTP CONNECT
     * without invoking local Android DNS resolution on the destination hostname.
     */
    private static final class TunnelSslSocketFactory extends SSLSocketFactory {
        private final SSLSocketFactory delegate = (SSLSocketFactory) SSLSocketFactory.getDefault();
        private final ProxySpec spec;
        private final String targetHost;
        private final int targetPort;
        private final int connectTimeoutMs;
        private final int readTimeoutMs;

        TunnelSslSocketFactory(ProxySpec spec, String targetHost, int targetPort, int connectTimeoutMs, int readTimeoutMs) {
            this.spec = spec;
            this.targetHost = targetHost;
            this.targetPort = targetPort;
            this.connectTimeoutMs = connectTimeoutMs;
            this.readTimeoutMs = readTimeoutMs;
        }

        private Socket wrapTunnel(String host, int port) throws IOException {
            final String h = !TextUtils.isEmpty(host) ? host : targetHost;
            final int p = port > 0 ? port : targetPort;
            final Socket raw = spec.isSocks5
                    ? dialSocks5(spec, h, p, connectTimeoutMs, readTimeoutMs)
                    : dialHttpConnect(spec, h, p, connectTimeoutMs, readTimeoutMs);
            final Socket ssl = delegate.createSocket(raw, h, p, true);
            if (ssl instanceof SSLSocket) {
                try {
                    final SSLParameters params = ((SSLSocket) ssl).getSSLParameters();
                    if (params != null) {
                        params.setEndpointIdentificationAlgorithm("HTTPS");
                        ((SSLSocket) ssl).setSSLParameters(params);
                    }
                } catch (Throwable ignore) {
                }
            }
            return ssl;
        }

        @Override public String[] getDefaultCipherSuites() { return delegate.getDefaultCipherSuites(); }
        @Override public String[] getSupportedCipherSuites() { return delegate.getSupportedCipherSuites(); }

        @Override
        public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
            // Android's OkHttp-based HttpsURLConnection may pass an unconnected/dummy socket; close it and dial our tunnel.
            if (s != null && !s.isClosed() && autoClose) {
                try { s.close(); } catch (Throwable ignore) {}
            }
            return wrapTunnel(host, port);
        }

        @Override public Socket createSocket() throws IOException { return wrapTunnel(targetHost, targetPort); }
        @Override public Socket createSocket(String host, int port) throws IOException { return wrapTunnel(host, port); }
        @Override public Socket createSocket(String host, int port, InetAddress localHost, int localPort) throws IOException { return wrapTunnel(host, port); }
        @Override public Socket createSocket(InetAddress host, int port) throws IOException { return wrapTunnel(targetHost, port); }
        @Override public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) throws IOException { return wrapTunnel(targetHost, port); }
    }

    public static String getString(String url, int timeoutMs, int maxBytes) throws IOException {
        HttpURLConnection c = null;
        try {
            c = open(url, timeoutMs, timeoutMs);
            c.setRequestProperty("User-Agent", "iOSgram/" + IosgramConfig.STAGE + " (Android)");
            c.setRequestProperty("Accept", "application/json");
            if (c.getResponseCode() != 200) {
                return null;
            }
            try (InputStream in = new BufferedInputStream(c.getInputStream())) {
                final ByteArrayOutputStream out = new ByteArrayOutputStream();
                final byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() >= maxBytes) break;
                }
                return out.toString("UTF-8");
            }
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Compact HTTP response container preserving status code, lowercase headers, and body. */
    public static final class HttpResult {
        public final int code;
        public final String body;
        public final java.util.Map<String, String> headers;
        public final String error;

        public HttpResult(int code, String body, java.util.Map<String, String> headers, String error) {
            this.code = code;
            this.body = body != null ? body : "";
            this.headers = headers != null ? headers : java.util.Collections.emptyMap();
            this.error = error;
        }

        public String header(String name) {
            return name == null ? null : headers.get(name.toLowerCase(Locale.US));
        }

        public boolean isOk() {
            return code >= 200 && code < 300;
        }
    }

    public static HttpResult getWithHeaders(String url, java.util.Map<String, String> headers, int timeoutMs, int maxBytes) {
        HttpURLConnection c = null;
        try {
            c = open(url, timeoutMs, timeoutMs);
            c.setRequestMethod("GET");
            c.setRequestProperty("User-Agent", "iOSgram/" + IosgramConfig.STAGE + " (Android)");
            c.setRequestProperty("Accept", "application/json");
            if (headers != null) {
                for (java.util.Map.Entry<String, String> e : headers.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        c.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
            }
            return readHttpResult(c, maxBytes);
        } catch (Throwable t) {
            return new HttpResult(-1, "", null, t.getClass().getSimpleName() + ": " + t.getMessage());
        } finally {
            if (c != null) c.disconnect();
        }
    }

    public static HttpResult postJson(String url, java.util.Map<String, String> headers, String jsonBody,
                                      int connectTimeoutMs, int readTimeoutMs, int maxBytes) {
        HttpURLConnection c = null;
        try {
            c = open(url, connectTimeoutMs, readTimeoutMs);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("User-Agent", "iOSgram/" + IosgramConfig.STAGE + " (Android)");
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            if (headers != null) {
                for (java.util.Map.Entry<String, String> e : headers.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        c.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
            }
            final byte[] payload = (jsonBody != null ? jsonBody : "{}").getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(payload.length);
            try (OutputStream os = c.getOutputStream()) {
                os.write(payload);
            }
            return readHttpResult(c, maxBytes);
        } catch (Throwable t) {
            return new HttpResult(-1, "", null, t.getClass().getSimpleName() + ": " + t.getMessage());
        } finally {
            if (c != null) c.disconnect();
        }
    }

    public static boolean downloadToFile(String url, java.util.Map<String, String> headers, File out,
                                         int timeoutMs, int maxBytes) {
        if (TextUtils.isEmpty(url) || out == null) return false;
        HttpURLConnection c = null;
        try {
            c = open(url, timeoutMs, timeoutMs);
            c.setRequestMethod("GET");
            c.setRequestProperty("User-Agent", "iOSgram/33e (Android; +https://github.com)");
            if (headers != null) {
                for (java.util.Map.Entry<String, String> e : headers.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        c.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
            }
            final int code = c.getResponseCode();
            if (code < 200 || code >= 300) return false;
            final File parent = out.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            try (InputStream in = new BufferedInputStream(c.getInputStream());
                 FileOutputStream fos = new FileOutputStream(out)) {
                final byte[] buf = new byte[8192];
                int total = 0;
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > maxBytes) {
                        return false;
                    }
                    fos.write(buf, 0, n);
                }
                return total > 256;
            }
        } catch (Throwable ignore) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static HttpResult readHttpResult(HttpURLConnection c, int maxBytes) throws IOException {
        final int code = c.getResponseCode();
        final java.util.Map<String, String> hdrs = new java.util.HashMap<>();
        final java.util.Map<String, java.util.List<String>> raw = c.getHeaderFields();
        if (raw != null) {
            for (java.util.Map.Entry<String, java.util.List<String>> e : raw.entrySet()) {
                if (e.getKey() != null && e.getValue() != null && !e.getValue().isEmpty()) {
                    hdrs.put(e.getKey().toLowerCase(Locale.US), e.getValue().get(0));
                }
            }
        }
        InputStream stream = null;
        try {
            stream = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
        } catch (IOException ignore) {
            stream = c.getErrorStream();
        }
        if (stream == null) {
            return new HttpResult(code, "", hdrs, null);
        }
        try (InputStream in = new BufferedInputStream(stream)) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() >= maxBytes) break;
            }
            return new HttpResult(code, out.toString("UTF-8"), hdrs, null);
        }
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, Long> mtprotoMissCache = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.Semaphore mtprotoSemaphore = new java.util.concurrent.Semaphore(3);

    /**
     * 33b #0: downloads an image (cover art) through Telegram itself: messages.getWebPage -> webpage.photo ->
     * upload.getFile in 32 KB parts. Works under an MTProto-only proxy where direct HTTP is impossible.
     * Blocking: call off the UI thread.
     */
    public static boolean downloadImageViaMtproto(int account, String url, File out) {
        if (TextUtils.isEmpty(url) || out == null) {
            return false;
        }
        final long now = android.os.SystemClock.elapsedRealtime();
        final Long prevMiss = mtprotoMissCache.get(url);
        if (prevMiss != null && now - prevMiss < 10 * 60_000L) {
            return false;
        }
        boolean acquired = false;
        try {
            acquired = mtprotoSemaphore.tryAcquire(12, TimeUnit.SECONDS);
            if (!acquired) {
                return false;
            }
            final CountDownLatch pageLatch = new CountDownLatch(1);
            final TLRPC.Photo[] photoRef = new TLRPC.Photo[1];
            final TLMethod_messages_getWebPage req = new TLMethod_messages_getWebPage();
            req.url = url;
            req.hash = 0;
            ConnectionsManager.getInstance(account).sendRequest((org.telegram.tgnet.TLMethod<?>) req, (res, err) -> {
                if (res instanceof TLGen_messages_WebPage) {
                    final TLGen_WebPage wp = ((TLGen_messages_WebPage) res).webpage;
                    if (wp != null && wp.photo != null) photoRef[0] = wp.photo;
                } else if (res instanceof TLGen_WebPage) {
                    final TLGen_WebPage wp = (TLGen_WebPage) res;
                    if (wp.photo != null) photoRef[0] = wp.photo;
                }
                pageLatch.countDown();
            });
            final TLRPC.Photo photo;
            if (!pageLatch.await(10, TimeUnit.SECONDS)) {
                return false;
            }
            if ((photo = photoRef[0]) == null) {
                if (mtprotoMissCache.size() > 512) mtprotoMissCache.clear();
                mtprotoMissCache.put(url, android.os.SystemClock.elapsedRealtime());
                return false;
            }
            final TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 800);
            if (size == null) {
                if (mtprotoMissCache.size() > 512) mtprotoMissCache.clear();
                mtprotoMissCache.put(url, android.os.SystemClock.elapsedRealtime());
                return false;
            }
            if (size.bytes != null && size.bytes.length > 0) {
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    fos.write(size.bytes);
                }
                return out.length() > 0;
            }
            final TLGen_InputFileLocation_inputPhotoFileLocation location = new TLGen_InputFileLocation_inputPhotoFileLocation();
            location.id = photo.id;
            location.access_hash = photo.access_hash;
            location.file_reference = photo.file_reference != null ? photo.file_reference : new byte[0];
            location.thumb_size = size.type;
            final ByteArrayOutputStream bos = new ByteArrayOutputStream();
            int offset = 0;
            for (int part = 0; part < 32; part++) {
                final CountDownLatch partLatch = new CountDownLatch(1);
                final byte[][] chunk = new byte[1][];
                final TLMethod_upload_getFile getFile = new TLMethod_upload_getFile();
                getFile.location = location;
                getFile.offset = offset;
                getFile.limit = 32768;
                ConnectionsManager.getInstance(account).sendRequest(getFile, (res, err) -> {
                    if (res instanceof TLGen_upload_File_file) {
                        final TLGen_upload_File_file f = (TLGen_upload_File_file) res;
                        if (f.bytes != null) {
                            f.bytes.position(0);
                            chunk[0] = f.bytes.readData(f.bytes.limit(), false);
                        }
                    }
                    partLatch.countDown();
                }, null, null, 0, photo.dc_id != 0 ? photo.dc_id : Integer.MAX_VALUE, ConnectionsManager.ConnectionTypeDownload, true);
                if (!partLatch.await(8, TimeUnit.SECONDS) || chunk[0] == null || chunk[0].length == 0) {
                    break;
                }
                bos.write(chunk[0]);
                offset += chunk[0].length;
                if (chunk[0].length < 32768) {
                    break;
                }
            }
            if (bos.size() <= 0) {
                return false;
            }
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(bos.toByteArray());
            }
            return out.length() > 0;
        } catch (Throwable e) {
            return false;
        } finally {
            if (acquired) {
                mtprotoSemaphore.release();
            }
        }
    }
}
