package org.telegram.ui.iosgram.music;

import android.text.TextUtils;

import org.telegram.ui.iosgram.IosgramHttp;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

/**
 * Shared proxy-aware HTTP utilities for native music providers. All requests pass through
 * {@link IosgramHttp#open(String, int, int)} so SOCKS5 / WS-SOCKS5 and MTProto strict-mode privacy
 * policies apply uniformly.
 */
final class IosgramMusicNet {

    static final String DEFAULT_UA = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1";
    static final String DESKTOP_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36";

    static final class Response {
        final int code;
        final String body;
        Response(int code, String body) {
            this.code = code;
            this.body = body;
        }
        boolean isSuccess() {
            return code >= 200 && code < 300;
        }
    }

    private IosgramMusicNet() {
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
        HttpURLConnection conn = null;
        try {
            conn = IosgramHttp.open(url, timeoutMs, timeoutMs);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", DEFAULT_UA);
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    if (!TextUtils.isEmpty(e.getKey()) && e.getValue() != null) {
                        conn.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
            }
            final int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return new Response(code, null);
            }
            return new Response(code, readBody(conn.getInputStream(), maxBytes));
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    static String post(String url, String contentType, String body, Map<String, String> headers, int timeoutMs, int maxBytes) throws IOException {
        final Response r = postWithStatus(url, contentType, body, headers, timeoutMs, maxBytes);
        return r.isSuccess() ? r.body : null;
    }

    static Response postWithStatus(String url, String contentType, String body, Map<String, String> headers, int timeoutMs, int maxBytes) throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = IosgramHttp.open(url, timeoutMs, timeoutMs);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("User-Agent", DEFAULT_UA);
            conn.setRequestProperty("Content-Type", contentType != null ? contentType : "application/json; charset=utf-8");
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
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
            if (code < 200 || code >= 300) {
                return new Response(code, null);
            }
            return new Response(code, readBody(conn.getInputStream(), maxBytes));
        } finally {
            if (conn != null) conn.disconnect();
        }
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

    static String resolveFinalRedirect(String url, Map<String, String> headers, int timeoutMs) throws IOException {
        String current = url;
        for (int hop = 0; hop < 5; hop++) {
            HttpURLConnection conn = null;
            try {
                conn = IosgramHttp.open(current, timeoutMs, timeoutMs);
                conn.setInstanceFollowRedirects(false);
                conn.setRequestMethod("GET");
                conn.setRequestProperty("User-Agent", DEFAULT_UA);
                if (headers != null) {
                    for (Map.Entry<String, String> e : headers.entrySet()) {
                        conn.setRequestProperty(e.getKey(), e.getValue());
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

    private static String readBody(InputStream in, int maxBytes) throws IOException {
        if (in == null) return null;
        try (InputStream stream = in) {
            final ByteArrayOutputStream bos = new ByteArrayOutputStream(8192);
            final byte[] buf = new byte[8192];
            int n;
            while ((n = stream.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() >= maxBytes) break;
            }
            return bos.toString("UTF-8");
        }
    }

    static String md5Hex(String input) {
        return digestHex("MD5", input);
    }

    static String sha1Hex(String input) {
        return digestHex("SHA-1", input);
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
