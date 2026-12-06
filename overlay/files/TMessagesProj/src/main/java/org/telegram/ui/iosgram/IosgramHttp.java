package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.MessagesController;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.telegram.messenger.FileLoader;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import java.io.IOException;
import java.io.InputStream;
import java.net.Authenticator;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.Proxy;
import java.net.URL;

/**
 * Proxy-aware HTTP helper for iOSgram metadata/lyrics/model requests (MUS-05 / C5-05 / C6-05).
 * Routes through the active SOCKS5 proxy or local WS SOCKS listener. MTProto-only proxy mode
 * fails closed by default; direct requests require an explicit opt-in. Proxy credentials are
 * returned only for a SOCKS challenge from the configured proxy endpoint.
 */
public final class IosgramHttp {

    private IosgramHttp() {
    }

    private static volatile boolean authInstalled;

    private static synchronized void ensureSocksAuthenticator() {
        if (authInstalled) return;
        authInstalled = true;
        try {
            Authenticator.setDefault(new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    try {
                        if (getRequestorType() != RequestorType.PROXY) return null;
                        final String protocol = getRequestingProtocol();
                        if (protocol == null || !protocol.regionMatches(true, 0, "SOCKS", 0, 5)) return null;

                        final SharedPreferences prefs = MessagesController.getGlobalMainSettings();
                        if (prefs == null || !prefs.getBoolean("proxy_enabled", false)) return null;
                        final String configuredHost = prefs.getString("proxy_ip", "");
                        final int configuredPort = prefs.getInt("proxy_port", 1080);
                        final String requestingHost = getRequestingHost();
                        if (TextUtils.isEmpty(configuredHost) || TextUtils.isEmpty(requestingHost)
                                || !configuredHost.equalsIgnoreCase(requestingHost)
                                || configuredPort != getRequestingPort()) return null;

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

    public static HttpURLConnection open(String urlString, int connectTimeoutMs, int readTimeoutMs) throws IOException {
        final URL url = new URL(urlString);
        final SharedPreferences prefs = MessagesController.getGlobalMainSettings();
        final boolean proxyEnabled = prefs != null && prefs.getBoolean("proxy_enabled", false);

        if (proxyEnabled) {
            final String secret = prefs.getString("proxy_secret", "");
            if (!TextUtils.isEmpty(secret)) {
                // If local WS proxy is running in SOCKS5 mode (not MTProto frontend), route via local SOCKS5;
                // otherwise fail closed so MTProto-only proxy never leaks clearnet IP!
                if (IosgramWsProxy.isRunning() && !IosgramWsProxy.mtFrontend()) {
                    final Proxy wsSocks = new Proxy(Proxy.Type.SOCKS, new InetSocketAddress("127.0.0.1", IosgramWsProxy.port()));
                    final HttpURLConnection conn = (HttpURLConnection) url.openConnection(wsSocks);
                    conn.setConnectTimeout(connectTimeoutMs);
                    conn.setReadTimeout(readTimeoutMs);
                    return conn;
                }
                // MTProto does not provide a SOCKS endpoint for external HTTP; block by default so
                // a third-party server cannot observe the device IP unless the user opts in.
                if (IosgramConfig.strictNoDirectHttpUnderMtproto()) {
                    throw new IOException("Blocked external HTTP request while MTProto-only proxy is active (strict mode)");
                }
                final HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1");
                conn.setConnectTimeout(connectTimeoutMs);
                conn.setReadTimeout(readTimeoutMs);
                return conn;
            }
            final String ip = prefs.getString("proxy_ip", "");
            final int port = prefs.getInt("proxy_port", 1080);
            if (TextUtils.isEmpty(ip) || port <= 0 || port > 65535) {
                throw new IOException("Invalid active SOCKS5 proxy configuration (MUS-05)");
            }
            if (!TextUtils.isEmpty(prefs.getString("proxy_user", ""))) {
                ensureSocksAuthenticator();
            }
            final Proxy socks = new Proxy(Proxy.Type.SOCKS, InetSocketAddress.createUnresolved(ip, port));
            final HttpURLConnection conn = (HttpURLConnection) url.openConnection(socks);
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            return conn;
        }

        if (IosgramWsProxy.isRunning() && !IosgramWsProxy.mtFrontend()) {
            final Proxy wsSocks = new Proxy(Proxy.Type.SOCKS, new InetSocketAddress("127.0.0.1", IosgramWsProxy.port()));
            final HttpURLConnection conn = (HttpURLConnection) url.openConnection(wsSocks);
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            return conn;
        }

        final HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(connectTimeoutMs);
        conn.setReadTimeout(readTimeoutMs);
        return conn;
    }

    public static String getString(String url, int timeoutMs, int maxBytes) throws IOException {
        HttpURLConnection c = null;
        try {
            c = open(url, timeoutMs, timeoutMs);
            c.setRequestProperty("User-Agent", "iOSgram/32d (Android)");
            c.setRequestProperty("Accept", "application/json");
            if (c.getResponseCode() != 200) {
                return null;
            }
            try (InputStream in = c.getInputStream()) {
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

    private static final java.util.concurrent.ConcurrentHashMap<String, Long> mtprotoMissCache = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.Semaphore mtprotoSemaphore = new java.util.concurrent.Semaphore(3);

    /**
     * 33b #0: downloads an image (cover art) through Telegram itself: messages.getWebPage → webpage.photo →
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
            final TLRPC.TL_messages_getWebPage req = new TLRPC.TL_messages_getWebPage();
            req.url = url;
            req.hash = 0;
            ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> {
                if (res instanceof TLRPC.TL_messages_webPage) {
                    final TLRPC.WebPage wp = ((TLRPC.TL_messages_webPage) res).webpage;
                    if (wp != null && wp.photo != null) photoRef[0] = wp.photo;
                } else if (res instanceof TLRPC.WebPage) {
                    final TLRPC.WebPage wp = (TLRPC.WebPage) res;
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
            final TLRPC.TL_inputPhotoFileLocation location = new TLRPC.TL_inputPhotoFileLocation();
            location.id = photo.id;
            location.access_hash = photo.access_hash;
            location.file_reference = photo.file_reference != null ? photo.file_reference : new byte[0];
            location.thumb_size = size.type;
            final ByteArrayOutputStream bos = new ByteArrayOutputStream();
            int offset = 0;
            for (int part = 0; part < 32; part++) {
                final CountDownLatch partLatch = new CountDownLatch(1);
                final byte[][] chunk = new byte[1][];
                final TLRPC.TL_upload_getFile getFile = new TLRPC.TL_upload_getFile();
                getFile.location = location;
                getFile.offset = offset;
                getFile.limit = 32768;
                ConnectionsManager.getInstance(account).sendRequest(getFile, (res, err) -> {
                    if (res instanceof TLRPC.TL_upload_file) {
                        final TLRPC.TL_upload_file f = (TLRPC.TL_upload_file) res;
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
