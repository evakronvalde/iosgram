package org.telegram.ui.iosgram;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Small pinned-DNS HTTPS/1.1 transport for untrusted external Wrapped resources; redirects never bypass policy. */
public final class IosgramPublicHttp {
    private static final int MAX_HEADER_BYTES = 32 * 1024;
    private static final int MAX_REDIRECTS = 4;

    private IosgramPublicHttp() {}

    public static final class Response {
        public final int status;
        public final String url;
        public final Map<String, String> headers;
        public final byte[] body;
        Response(int status, String url, Map<String, String> headers, byte[] body) {
            this.status = status; this.url = url; this.headers = headers; this.body = body;
        }
        public String header(String name) { return name == null ? null : headers.get(name.toLowerCase(Locale.ROOT)); }
        public String utf8() { return new String(body, StandardCharsets.UTF_8); }
    }

    public static Response get(String rawUrl, Map<String, String> headers, int timeoutMs, int maxBytes) throws IOException {
        String current = IosgramPublicUrlPolicy.normalizeHttps(rawUrl);
        if (current.isEmpty()) throw new IOException("unsafe_public_https_url");
        for (int redirect = 0; redirect <= MAX_REDIRECTS; redirect++) {
            Response r = exchange(current, "GET", headers, null, timeoutMs, maxBytes);
            if (!isRedirect(r.status)) return r;
            if (headers != null && headers.containsKey("Authorization")) throw new IOException("authenticated_redirect_rejected");
            if (redirect == MAX_REDIRECTS) throw new IOException("too_many_redirects");
            String location = r.header("location");
            if (location == null) throw new IOException("redirect_without_location");
            try {
                current = IosgramPublicUrlPolicy.normalizeHttps(new URI(current).resolve(location).toString());
            } catch (Exception e) { throw new IOException("unsafe_redirect"); }
            if (current.isEmpty()) throw new IOException("unsafe_redirect");
        }
        throw new IOException("redirect_loop");
    }

    /** POST never follows redirects: an owner bearer token must not be forwarded to a second origin. */
    public static Response postJson(String rawUrl, String json, String bearerToken, int timeoutMs, int maxBytes) throws IOException {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/json");
        headers.put("Content-Type", "application/json; charset=utf-8");
        headers.put("Cache-Control", "no-store");
        if (bearerToken != null && !bearerToken.trim().isEmpty()) headers.put("Authorization", "Bearer " + bearerToken.trim());
        headers.put("User-Agent", "iOSgram-Wrapped/2 (Android)");
        Response r = exchange(IosgramPublicUrlPolicy.normalizeHttps(rawUrl), "POST", headers,
            json != null ? json.getBytes(StandardCharsets.UTF_8) : new byte[0], timeoutMs, maxBytes);
        if (isRedirect(r.status)) throw new IOException("worker_redirect_rejected");
        return r;
    }

    private static boolean isRedirect(int status) { return status == 301 || status == 302 || status == 303 || status == 307 || status == 308; }

    private static Response exchange(String normalized, String method, Map<String, String> headers,
                                     byte[] body, int timeoutMs, int maxBytes) throws IOException {
        if (normalized == null || normalized.isEmpty()) throw new IOException("unsafe_public_https_url");
        if (maxBytes <= 0 || maxBytes > 16 * 1024 * 1024) throw new IOException("invalid_response_bound");
        final URI uri;
        try { uri = new URI(normalized); } catch (Exception e) { throw new IOException("invalid_url"); }
        final String host = uri.getHost();
        final InetAddress[] addresses = InetAddress.getAllByName(host);
        if (!IosgramPublicUrlPolicy.areAllPublic(addresses)) throw new IOException("non_public_dns_answer");
        IOException last = null;
        for (InetAddress address : addresses) {
            Socket raw = null; SSLSocket tls = null;
            try {
                int timeout = Math.max(3000, Math.min(60_000, timeoutMs));
                raw = IosgramHttp.dialPublicPinned(address, 443, timeout, timeout);
                tls = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(raw, host, 443, true);
                SSLParameters params = tls.getSSLParameters();
                params.setServerNames(Collections.singletonList(new SNIHostName(host)));
                params.setEndpointIdentificationAlgorithm("HTTPS");
                tls.setSSLParameters(params);
                tls.setSoTimeout(timeout);
                tls.startHandshake();
                if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, tls.getSession())) {
                    throw new IOException("tls_hostname_mismatch");
                }
                writeRequest(tls.getOutputStream(), uri, host, method, headers, body);
                return readResponse(tls.getInputStream(), normalized, maxBytes);
            } catch (IOException e) {
                last = e;
                try { if (tls != null) tls.close(); else if (raw != null) raw.close(); } catch (Throwable ignore) {}
            }
        }
        throw last != null ? last : new IOException("public_https_connect_failed");
    }

    private static void writeRequest(OutputStream out, URI uri, String host, String method,
                                     Map<String, String> headers, byte[] body) throws IOException {
        String path = uri.getRawPath(); if (path == null || path.isEmpty()) path = "/";
        if (uri.getRawQuery() != null) path += "?" + uri.getRawQuery();
        int payload = body != null ? body.length : 0;
        StringBuilder wire = new StringBuilder(512);
        wire.append(method).append(' ').append(path).append(" HTTP/1.1\r\nHost: ").append(host)
            .append("\r\nConnection: close\r\nAccept-Encoding: identity\r\n");
        if (headers != null) for (Map.Entry<String, String> h : headers.entrySet()) {
            if (safeToken(h.getKey()) && h.getValue() != null && h.getValue().indexOf('\r') < 0 && h.getValue().indexOf('\n') < 0) {
                wire.append(h.getKey()).append(": ").append(h.getValue()).append("\r\n");
            }
        }
        if (payload > 0 || "POST".equals(method)) wire.append("Content-Length: ").append(payload).append("\r\n");
        wire.append("\r\n");
        out.write(wire.toString().getBytes(StandardCharsets.ISO_8859_1));
        if (payload > 0) out.write(body);
        out.flush();
    }

    private static boolean safeToken(String value) {
        if (value == null || value.isEmpty() || value.length() > 64) return false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '-')) return false;
        }
        return true;
    }

    private static Response readResponse(InputStream stream, String url, int maxBytes) throws IOException {
        InputStream in = new BufferedInputStream(stream);
        int status; Map<String, String> headers;
        int interim = 0;
        do {
            String statusLine = readLine(in);
            if (statusLine == null || !statusLine.matches("HTTP/1\\.[01] [0-9]{3}(?: .*)?")) throw new IOException("invalid_http_status");
            status = Integer.parseInt(statusLine.substring(9, 12));
            headers = readHeaders(in);
            if (status >= 100 && status < 200 && status != 101 && ++interim > 3) throw new IOException("too_many_interim_responses");
        } while (status >= 100 && status < 200 && status != 101);
        String encoding = headers.get("content-encoding");
        if (encoding != null && !"identity".equalsIgnoreCase(encoding.trim())) throw new IOException("unsupported_content_encoding");
        byte[] bytes;
        if (status == 204 || status == 304 || status / 100 == 1) bytes = new byte[0];
        else if ("chunked".equalsIgnoreCase(headers.get("transfer-encoding"))) bytes = readChunked(in, maxBytes);
        else {
            String length = headers.get("content-length");
            if (length != null) {
                final long declared;
                try { declared = Long.parseLong(length.trim()); } catch (Exception e) { throw new IOException("invalid_content_length"); }
                if (declared < 0 || declared > maxBytes) throw new IOException("response_too_large");
                bytes = readExact(in, (int) declared);
            } else bytes = readToEof(in, maxBytes);
        }
        return new Response(status, url, headers, bytes);
    }

    private static Map<String, String> readHeaders(InputStream in) throws IOException {
        Map<String, String> out = new LinkedHashMap<>(); int total = 0;
        for (int count = 0; count < 64; count++) {
            String line = readLine(in); if (line == null) throw new IOException("eof_in_headers");
            total += line.length() + 2; if (total > MAX_HEADER_BYTES) throw new IOException("headers_too_large");
            if (line.isEmpty()) return out;
            if (line.charAt(0) == ' ' || line.charAt(0) == '\t') throw new IOException("folded_header_rejected");
            int colon = line.indexOf(':'); if (colon <= 0) throw new IOException("invalid_header");
            String name = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            if (!safeToken(name)) throw new IOException("invalid_header_name");
            String value = line.substring(colon + 1).trim();
            String old = out.get(name); out.put(name, old == null ? value : old + ", " + value);;
        }
        throw new IOException("too_many_headers");
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(128);
        int b;
        while ((b = in.read()) >= 0) {
            if (b == '\n') {
                byte[] raw = out.toByteArray(); int n = raw.length;
                if (n == 0 || raw[n - 1] != '\r') throw new IOException("bare_lf_rejected");
                return new String(raw, 0, n - 1, StandardCharsets.ISO_8859_1);
            }
            if (b == 0) throw new IOException("nul_in_http_line");
            out.write(b); if (out.size() > 8192) throw new IOException("http_line_too_long");
        }
        return out.size() == 0 ? null : readLineEofError();
    }

    private static String readLineEofError() throws IOException { throw new IOException("eof_in_http_line"); }

    private static byte[] readExact(InputStream in, int length) throws IOException {
        byte[] out = new byte[length]; int offset = 0;
        while (offset < length) { int n = in.read(out, offset, length - offset); if (n < 0) throw new IOException("truncated_response"); offset += n; }
        return out;
    }

    private static byte[] readToEof(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(8192, maxBytes)); byte[] buf = new byte[8192]; int n;
        while ((n = in.read(buf)) >= 0) { if (out.size() + n > maxBytes) throw new IOException("response_too_large"); out.write(buf, 0, n); }
        return out.toByteArray();
    }

    private static byte[] readChunked(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(8192, maxBytes)); byte[] buf = new byte[8192];
        while (true) {
            String line = readLine(in); if (line == null) throw new IOException("eof_in_chunk");
            int semi = line.indexOf(';'); String hex = (semi >= 0 ? line.substring(0, semi) : line).trim();
            final long size; try { size = Long.parseLong(hex, 16); } catch (Exception e) { throw new IOException("invalid_chunk_size"); }
            if (size < 0 || size > maxBytes || out.size() + size > maxBytes) throw new IOException("chunked_response_too_large");
            if (size == 0) { for (int i = 0; i < 32; i++) { String trailer = readLine(in); if (trailer == null) throw new IOException("eof_in_trailers"); if (trailer.isEmpty()) return out.toByteArray(); } throw new IOException("too_many_trailers"); }
            long left = size;
            while (left > 0) { int n = in.read(buf, 0, (int) Math.min(buf.length, left)); if (n < 0) throw new IOException("truncated_chunk"); out.write(buf, 0, n); left -= n; }
            if (in.read() != '\r' || in.read() != '\n') throw new IOException("invalid_chunk_terminator");
        }
    }
}
