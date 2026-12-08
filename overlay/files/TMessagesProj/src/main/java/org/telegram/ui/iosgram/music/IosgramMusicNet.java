package org.telegram.ui.iosgram.music;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;
import android.text.TextUtils;
import android.util.Base64;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.iosgram.IosgramHttp;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.SSLException;

/**
 * Shared proxy-aware HTTP utilities for native music providers. All requests pass through
 * {@link IosgramHttp#open(String, int, int)} so SOCKS5 / WS-SOCKS5 and MTProto strict-mode privacy
 * policies apply uniformly. Supports transparent GZIP decompression, thread interruption checks,
 * single stale-keepalive socket retry on idempotent requests, HMAC-SHA256 signing, and clean
 * localized error classification.
 */
final class IosgramMusicNet {

    static final String DEFAULT_UA = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1";
    static final String DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36";

    static final class Response {
        final int code;
        final String body;
        final String errorSnippet;

        Response(int code, String body) {
            this(code, body, null);
        }

        Response(int code, String body, String errorSnippet) {
            this.code = code;
            this.body = body;
            this.errorSnippet = errorSnippet;
        }

        boolean isSuccess() {
            return code >= 200 && code < 300;
        }
    }

    private IosgramMusicNet() {
    }

    static void checkNotCancelled() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException("Search cancelled");
        }
    }

    static String enc(String s) {
        if (s == null) return "";
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    static String get(String url, Map<String, String> headers, int timeoutMs, int maxBytes) throws IOException {
        final Response r = getWithStatus(url, headers, timeoutMs, maxBytes);
        return r.isSuccess() ? r.body : null;
    }

    static Response getWithStatus(String url, Map<String, String> headers, int timeoutMs, int maxBytes) throws IOException {
        checkNotCancelled();
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return executeGet(url, headers, timeoutMs, maxBytes, attempt > 0);
            } catch (IOException err) {
                last = err;
                if (attempt < 2 && !Thread.currentThread().isInterrupted()) {
                    final boolean dpiTriggered = isTlsOrDpiReset(err) && org.telegram.ui.iosgram.IosgramDpiBypass.noteHandshakeFailure(url);
                    if (dpiTriggered || (attempt == 0 && isStaleKeepAliveReset(err))) {
                        continue;
                    }
                }
                throw err;
            }
        }
        throw last;
    }

    private static Response executeGet(String url, Map<String, String> headers, int timeoutMs, int maxBytes, boolean forceClose) throws IOException {
        HttpURLConnection conn = null;
        try {
            checkNotCancelled();
            conn = IosgramHttp.open(url, timeoutMs, timeoutMs);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", DEFAULT_UA);
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            conn.setRequestProperty("Accept-Encoding", "gzip");
            if (forceClose) {
                conn.setRequestProperty("Connection", "close");
            }
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    if (!TextUtils.isEmpty(e.getKey()) && e.getValue() != null) {
                        conn.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
            }
            final int code = conn.getResponseCode();
            final String enc = conn.getContentEncoding();
            final boolean isGzip = enc != null && enc.toLowerCase(Locale.ROOT).contains("gzip");
            if (code < 200 || code >= 300) {
                final String err = readErrorSnippet(conn.getErrorStream(), isGzip);
                return new Response(code, null, err);
            }
            return new Response(code, readBody(conn.getInputStream(), isGzip, maxBytes), null);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    static String post(String url, String contentType, String body, Map<String, String> headers, int timeoutMs, int maxBytes) throws IOException {
        final Response r = postWithStatus(url, contentType, body, headers, timeoutMs, maxBytes);
        return r.isSuccess() ? r.body : null;
    }

    static Response postWithStatus(String url, String contentType, String body, Map<String, String> headers, int timeoutMs, int maxBytes) throws IOException {
        checkNotCancelled();
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return executePost(url, contentType, body, headers, timeoutMs, maxBytes, attempt > 0);
            } catch (IOException err) {
                last = err;
                if (attempt < 2 && !Thread.currentThread().isInterrupted()) {
                    final boolean dpiTriggered = isTlsOrDpiReset(err) && org.telegram.ui.iosgram.IosgramDpiBypass.noteHandshakeFailure(url);
                    if (dpiTriggered || (attempt == 0 && isStaleKeepAliveReset(err))) {
                        continue;
                    }
                }
                throw err;
            }
        }
        throw last;
    }

    private static boolean isTlsOrDpiReset(IOException e) {
        if (e == null) return false;
        if (e instanceof SSLException || e instanceof java.net.SocketTimeoutException) return true;
        final String msg = e.getMessage();
        if (msg == null) return false;
        final String m = msg.toLowerCase(Locale.ROOT);
        return m.contains("reset") || m.contains("closed") || m.contains("handshake")
                || m.contains("eof") || m.contains("abort") || m.contains("broken pipe")
                || m.contains("timeout") || m.contains("timed out");
    }

    private static Response executePost(String url, String contentType, String body, Map<String, String> headers, int timeoutMs, int maxBytes, boolean forceClose) throws IOException {
        HttpURLConnection conn = null;
        try {
            checkNotCancelled();
            conn = IosgramHttp.open(url, timeoutMs, timeoutMs);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("User-Agent", DEFAULT_UA);
            conn.setRequestProperty("Content-Type", contentType != null ? contentType : "application/json; charset=utf-8");
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            conn.setRequestProperty("Accept-Encoding", "gzip");
            if (forceClose) {
                conn.setRequestProperty("Connection", "close");
            }
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    if (!TextUtils.isEmpty(e.getKey()) && e.getValue() != null) {
                        conn.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
            }
            final byte[] payload = body != null ? body.getBytes(StandardCharsets.UTF_8) : new byte[0];
            conn.setFixedLengthStreamingMode(payload.length);
            try (OutputStream out = conn.getOutputStream()) {
                out.write(payload);
            }
            final int code = conn.getResponseCode();
            final String enc = conn.getContentEncoding();
            final boolean isGzip = enc != null && enc.toLowerCase(Locale.ROOT).contains("gzip");
            if (code < 200 || code >= 300) {
                final String err = readErrorSnippet(conn.getErrorStream(), isGzip);
                return new Response(code, null, err);
            }
            return new Response(code, readBody(conn.getInputStream(), isGzip, maxBytes), null);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Returns true ONLY for likely stale pooled keep-alive resets, NOT TLS handshake/DPI blocks. */
    private static boolean isStaleKeepAliveReset(Throwable t) {
        if (t == null) return false;
        if (t instanceof SSLException || t instanceof SocketTimeoutException || t instanceof UnknownHostException) {
            return false;
        }
        if (t instanceof EOFException) return true;
        if (t instanceof SocketException) {
            final String m = t.getMessage();
            if (m != null) {
                final String l = m.toLowerCase(Locale.ROOT);
                return l.contains("broken pipe") || l.contains("unexpected end") || l.contains("reset by peer");
            }
        }
        return false;
    }

    /** Sends an {@code application/x-www-form-urlencoded} POST request so credentials never appear in URLs. */
    static String postForm(String url, Map<String, String> params, Map<String, String> headers, int timeoutMs, int maxBytes) throws IOException {
        final StringBuilder sb = new StringBuilder();
        if (params != null) {
            for (Map.Entry<String, String> e : params.entrySet()) {
                if (TextUtils.isEmpty(e.getKey()) || e.getValue() == null) continue;
                if (sb.length() > 0) sb.append('&');
                sb.append(enc(e.getKey())).append('=').append(enc(e.getValue()));
            }
        }
        return post(url, "application/x-www-form-urlencoded; charset=utf-8", sb.toString(), headers, timeoutMs, maxBytes);
    }

    static Response postFormWithStatus(String url, Map<String, String> params, Map<String, String> headers, int timeoutMs, int maxBytes) throws IOException {
        final StringBuilder sb = new StringBuilder();
        if (params != null) {
            for (Map.Entry<String, String> e : params.entrySet()) {
                if (TextUtils.isEmpty(e.getKey()) || e.getValue() == null) continue;
                if (sb.length() > 0) sb.append('&');
                sb.append(enc(e.getKey())).append('=').append(enc(e.getValue()));
            }
        }
        return postWithStatus(url, "application/x-www-form-urlencoded; charset=utf-8", sb.toString(), headers, timeoutMs, maxBytes);
    }

    static String resolveFinalRedirect(String url, Map<String, String> headers, int timeoutMs) throws IOException {
        String current = url;
        for (int hop = 0; hop < 6; hop++) {
            checkNotCancelled();
            HttpURLConnection conn = null;
            try {
                conn = IosgramHttp.open(current, timeoutMs, timeoutMs);
                conn.setInstanceFollowRedirects(false);
                conn.setRequestMethod("GET");
                conn.setRequestProperty("User-Agent", DEFAULT_UA);
                if (headers != null) {
                    for (Map.Entry<String, String> e : headers.entrySet()) {
                        if (!TextUtils.isEmpty(e.getKey()) && e.getValue() != null) {
                            conn.setRequestProperty(e.getKey(), e.getValue());
                        }
                    }
                }
                final int code = conn.getResponseCode();
                if (code >= 300 && code < 400) {
                    final String loc = conn.getHeaderField("Location");
                    if (!TextUtils.isEmpty(loc)) {
                        current = new java.net.URL(new java.net.URL(current), loc).toString();
                        continue;
                    }
                }
                return current;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return current;
    }

    private static String readErrorSnippet(InputStream err, boolean gzip) {
        if (err == null) return null;
        try {
            return readBody(err, gzip, 2048);
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static String readBody(InputStream in, boolean gzip, int maxBytes) throws IOException {
        if (in == null) return null;
        final InputStream wrapped = gzip ? new GZIPInputStream(in) : in;
        try (InputStream stream = wrapped) {
            final ByteArrayOutputStream bos = new ByteArrayOutputStream(8192);
            final byte[] buf = new byte[16384];
            int n;
            while ((n = stream.read(buf)) > 0) {
                checkNotCancelled();
                bos.write(buf, 0, n);
                if (bos.size() >= maxBytes) break;
            }
            return bos.toString("UTF-8");
        }
    }

    /** Returns true when the device reports an active internet-capable network. */
    static boolean isDeviceOnline() {
        try {
            final Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) return true;
            final ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                final Network net = cm.getActiveNetwork();
                if (net == null) return false;
                final NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            }
            final NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (Throwable ignore) {
            return true;
        }
    }

    /** Converts any low-level network/TLS/HTTP/provider throwable into a clean, typed, localized exception. */
    static IosgramMusicProvider.ProviderException classifyError(Throwable t, String providerName) {
        final String name = !TextUtils.isEmpty(providerName) ? providerName : "Provider";
        if (t instanceof IosgramMusicProvider.ProviderException) {
            return (IosgramMusicProvider.ProviderException) t;
        }
        Throwable cur = t;
        String combined = "";
        int depth = 0;
        while (cur != null && depth++ < 6) {
            final String m = cur.getMessage();
            if (!TextUtils.isEmpty(m)) {
                combined = combined.isEmpty() ? m : (combined + " | " + m);
            }
            if (cur instanceof IosgramMusicProvider.ProviderException) {
                return (IosgramMusicProvider.ProviderException) cur;
            }
            if (cur instanceof SocketTimeoutException) {
                return new IosgramMusicProvider.ProviderException(
                    IosgramMusicProvider.ErrorKind.TIMEOUT, 0,
                    LocaleController.formatString(R.string.IosMusicErrTimeout, name), t);
            }
            if (cur instanceof UnknownHostException) {
                // Only report OFFLINE when the device genuinely has no active network;
                // single-domain DNS failure / poisoning must be classified as NETWORK_RESET so mirrors run!
                if (!isDeviceOnline()) {
                    return new IosgramMusicProvider.ProviderException(
                        IosgramMusicProvider.ErrorKind.OFFLINE, 0,
                        LocaleController.getString(R.string.IosMusicErrOffline), t);
                }
                return new IosgramMusicProvider.ProviderException(
                    IosgramMusicProvider.ErrorKind.NETWORK_RESET, 0,
                    LocaleController.formatString(R.string.IosMusicErrNetworkReset, name), t);
            }
            if (cur instanceof SSLException || cur instanceof SocketException || cur instanceof EOFException || cur instanceof ConnectException) {
                final String low = m != null ? m.toLowerCase(Locale.ROOT) : "";
                if (low.contains("reset") || low.contains("closed") || low.contains("handshake") || low.contains("abort") || low.contains("refused") || low.contains("eof") || low.contains("pipe")) {
                    return new IosgramMusicProvider.ProviderException(
                        IosgramMusicProvider.ErrorKind.NETWORK_RESET, 0,
                        LocaleController.formatString(R.string.IosMusicErrNetworkReset, name), t);
                }
                if (low.contains("network is unreachable") || low.contains("enetunreach") || low.contains("no route")) {
                    return new IosgramMusicProvider.ProviderException(
                        IosgramMusicProvider.ErrorKind.OFFLINE, 0,
                        LocaleController.getString(R.string.IosMusicErrOffline), t);
                }
            }
            cur = cur.getCause();
        }
        final String lowAll = combined.toLowerCase(Locale.ROOT);
        if (lowAll.contains("mtproto-only") || lowAll.contains("strict mode")) {
            return new IosgramMusicProvider.ProviderException(
                IosgramMusicProvider.ErrorKind.PROXY_BLOCKED, 0,
                LocaleController.getString(R.string.IosMusicErrProxyBlocked), t);
        }
        if (lowAll.contains("connection reset") || lowAll.contains("handshake") || lowAll.contains("econnreset")) {
            return new IosgramMusicProvider.ProviderException(
                IosgramMusicProvider.ErrorKind.NETWORK_RESET, 0,
                LocaleController.formatString(R.string.IosMusicErrNetworkReset, name), t);
        }
        if (lowAll.contains("timed out") || lowAll.contains("timeout")) {
            return new IosgramMusicProvider.ProviderException(
                IosgramMusicProvider.ErrorKind.TIMEOUT, 0,
                LocaleController.formatString(R.string.IosMusicErrTimeout, name), t);
        }
        if (lowAll.contains("429") || lowAll.contains("rate limit")) {
            return new IosgramMusicProvider.ProviderException(
                IosgramMusicProvider.ErrorKind.RATE_LIMIT, 429,
                LocaleController.formatString(R.string.IosMusicErrRateLimit, name), t);
        }
        return new IosgramMusicProvider.ProviderException(
            IosgramMusicProvider.ErrorKind.PROVIDER_ERROR, 0,
            LocaleController.formatString(R.string.IosMusicErrProvider, name, "network"), t);
    }

    static IosgramMusicProvider.ProviderException httpError(int code, String providerName, boolean hasToken) {
        final String name = !TextUtils.isEmpty(providerName) ? providerName : "Provider";
        if (code == 429) {
            return new IosgramMusicProvider.ProviderException(
                IosgramMusicProvider.ErrorKind.RATE_LIMIT, 429,
                LocaleController.formatString(R.string.IosMusicErrRateLimit, name));
        }
        if ((code == 401 || code == 403) && hasToken) {
            return new IosgramMusicProvider.AuthException(
                IosgramMusicProvider.ErrorKind.AUTH_EXPIRED,
                LocaleController.formatString(R.string.IosMusicErrAuthExpired, name), code);
        }
        if (code == 404 || code == 410 || code == 451) {
            return new IosgramMusicProvider.ProviderException(
                IosgramMusicProvider.ErrorKind.UNAVAILABLE, code,
                LocaleController.formatString(R.string.IosMusicErrUnavailable, name));
        }
        return new IosgramMusicProvider.ProviderException(
            IosgramMusicProvider.ErrorKind.PROVIDER_ERROR, code,
            LocaleController.formatString(R.string.IosMusicErrProvider, name, "HTTP " + code));
    }

    static String md5Hex(String input) {
        return digestHex("MD5", input);
    }

    static String sha1Hex(String input) {
        return digestHex("SHA-1", input);
    }

    static String hmacSha256Base64NoPad(String key, String message) {
        try {
            final Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            final byte[] raw = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            String b64 = Base64.encodeToString(raw, Base64.NO_WRAP);
            while (b64.endsWith("=")) {
                b64 = b64.substring(0, b64.length() - 1);
            }
            return b64;
        } catch (Exception e) {
            return "";
        }
    }

    private static String digestHex(String algo, String input) {
        try {
            final MessageDigest md = MessageDigest.getInstance(algo);
            final byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            final StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    static String htmlUnescape(String s) {
        if (TextUtils.isEmpty(s)) return "";
        return s.replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#x27;", "'")
            .replace("&#x2F;", "/");
    }
}
