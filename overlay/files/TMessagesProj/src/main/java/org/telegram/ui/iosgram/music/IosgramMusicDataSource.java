package org.telegram.ui.iosgram.music;

import android.net.Uri;
import android.text.TextUtils;

import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.BaseDataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.FileDataSource;

import org.telegram.ui.iosgram.IosgramHttp;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Media3 {@link androidx.media3.datasource.DataSource} handling both:
 * <ul>
 *   <li>{@code iosmusic://<providerId>/<trackId>} progressive streams (with disk cache hit, 1-shot
 *       expired-URL refresh on HTTP 401/403/404/410, and 1-shot mid-stream Range reconnect);</li>
 *   <li>active registered HLS {@code http(s)://} manifest, segment, and AES-128 key URLs so VK,
 *       SoundCloud, and YouTube HLS streams stay proxy-routed through {@link IosgramHttp#open}
 *       with their required {@code User-Agent} / provider headers.</li>
 * </ul>
 */
@OptIn(markerClass = UnstableApi.class)
public final class IosgramMusicDataSource extends BaseDataSource {

    private Uri currentUri;
    private FileDataSource localDelegate;
    private HttpURLConnection connection;
    private InputStream inputStream;
    private long bytesRemaining;
    private long currentPosition;
    private long requestedLength;
    private boolean opened;
    private boolean isHlsRequest;
    private boolean retriedMidStream;
    private IosgramMusicTrack activeTrack;
    private String activeStreamUrl;
    private String activeClientProfile;
    private boolean activeOmitDefaultUa;
    private Map<String, String> activeHeaders;

    public IosgramMusicDataSource() {
        super(/* isNetwork= */ true);
    }

    @Override
    public long open(DataSpec dataSpec) throws IOException {
        transferInitializing(dataSpec);
        currentUri = dataSpec.uri;
        currentPosition = Math.max(0L, dataSpec.position);
        requestedLength = dataSpec.length;
        retriedMidStream = false;
        activeTrack = null;
        activeStreamUrl = null;
        activeClientProfile = null;
        activeOmitDefaultUa = false;
        activeHeaders = null;
        isHlsRequest = false;

        final String uriStr = currentUri != null ? currentUri.toString() : "";
        if (!IosgramMusicTrack.isMusicUri(uriStr)) {
            // Active registered HLS manifest / media segment / key URL
            final Map<String, String> hlsHeaders = IosgramMusicProviders.headersForHlsUrl(uriStr);
            if (hlsHeaders == null) {
                throw new IOException("Unrecognized music URI: " + uriStr);
            }
            isHlsRequest = true;
            activeStreamUrl = uriStr;
            activeHeaders = hlsHeaders;
            openHttpStream(uriStr, hlsHeaders, currentPosition, requestedLength, true);
            opened = true;
            transferStarted(dataSpec);
            return bytesRemaining;
        }

        final IosgramMusicTrack track = IosgramMusicProviders.findTrackByUri(uriStr);
        if (track == null) {
            throw new IOException("Unrecognized iosmusic URI: " + uriStr);
        }
        activeTrack = track;

        final File cached = IosgramMusicProviders.getCachedAudioFile(track.ensureDocId());
        if (cached != null) {
            localDelegate = new FileDataSource();
            final DataSpec fileSpec = dataSpec.buildUpon().setUri(Uri.fromFile(cached)).build();
            final long len = localDelegate.open(fileSpec);
            opened = true;
            transferStarted(dataSpec);
            return len;
        }

        IosgramMusicStream stream = IosgramMusicProviders.resolveStreamBlocking(track, false);
        activeStreamUrl = stream.streamUrl;
        activeHeaders = stream.headers;
        activeClientProfile = stream.resolvedClientProfile;
        activeOmitDefaultUa = stream.omitDefaultUserAgent;
        currentUri = Uri.parse(stream.streamUrl);

        int responseCode = openHttpConnectionOnly(stream.streamUrl, stream.headers, currentPosition, requestedLength, false, activeOmitDefaultUa);
        if (responseCode == 401 || responseCode == 403 || responseCode == 404 || responseCode == 410) {
            // Stream URL expired, IP-bound, or PO-token rejected (e.g. ANDROID_VR 403): put client on cooldown & switch client
            closeConnectionQuietly();
            if (!TextUtils.isEmpty(stream.resolvedClientProfile)) {
                YouTubeMusicProvider.noteClientMediaFailure(stream.resolvedClientProfile, responseCode);
            }
            IosgramMusicProviders.invalidateStreamCache(track.ensureDocId());
            stream = IosgramMusicProviders.resolveStreamBlocking(track, true);
            activeStreamUrl = stream.streamUrl;
            activeHeaders = stream.headers;
            activeClientProfile = stream.resolvedClientProfile;
            activeOmitDefaultUa = stream.omitDefaultUserAgent;
            currentUri = Uri.parse(stream.streamUrl);
            responseCode = openHttpConnectionOnly(stream.streamUrl, stream.headers, currentPosition, requestedLength, false, activeOmitDefaultUa);
        }
        if (responseCode < 200 || responseCode >= 300) {
            closeConnectionQuietly();
            throw new IOException("Music stream HTTP " + responseCode);
        }
        finalizeOpenStream(responseCode, currentPosition, requestedLength);

        opened = true;
        transferStarted(dataSpec);
        return bytesRemaining;
    }

    private void openHttpStream(String url, Map<String, String> headers, long position, long length, boolean trackRedirectHost) throws IOException {
        final int code = openHttpConnectionOnly(url, headers, position, length, trackRedirectHost, false);
        if (code < 200 || code >= 300) {
            closeConnectionQuietly();
            throw new IOException("Music stream HTTP " + code);
        }
        finalizeOpenStream(code, position, length);
    }

    private int openHttpConnectionOnly(String url, Map<String, String> headers,
                                       long position, long length, boolean trackRedirectHost,
                                       boolean omitDefaultUa) throws IOException {
        String current = url;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection conn = null;
            int code = -1;
            IOException lastDpiErr = null;
            for (int attempt = 0; attempt < 3; attempt++) {
                conn = IosgramHttp.open(current, 9000, 15000);
                conn.setInstanceFollowRedirects(false);
                conn.setRequestMethod("GET");
                if (!omitDefaultUa) {
                    conn.setRequestProperty("User-Agent", IosgramMusicNet.DEFAULT_UA);
                }
                final String lowUrl = current != null ? current.toLowerCase(java.util.Locale.ROOT) : "";
                final boolean isPlaylistManifest = lowUrl.contains(".m3u8") || lowUrl.contains(".mpd");
                if (!trackRedirectHost || !isPlaylistManifest) {
                    conn.setRequestProperty("Accept-Encoding", "identity");
                }
                if (attempt > 0) {
                    conn.setRequestProperty("Connection", "close");
                }
                final String origHost = Uri.parse(url).getHost();
                final String curHost = Uri.parse(current).getHost();
                final boolean sameHost = origHost != null && origHost.equalsIgnoreCase(curHost);
                if (headers != null) {
                    for (Map.Entry<String, String> e : headers.entrySet()) {
                        if (TextUtils.isEmpty(e.getKey()) || e.getValue() == null) continue;
                        if (!sameHost && ("Authorization".equalsIgnoreCase(e.getKey()) || "Cookie".equalsIgnoreCase(e.getKey()))) {
                            continue;
                        }
                        conn.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
                if (position > 0 || length != C.LENGTH_UNSET) {
                    String range = "bytes=" + position + "-";
                    if (length != C.LENGTH_UNSET) {
                        range += (position + length - 1);
                    }
                    conn.setRequestProperty("Range", range);
                }
                try {
                    code = conn.getResponseCode();
                    lastDpiErr = null;
                    break;
                } catch (IOException ioe) {
                    try { conn.disconnect(); } catch (Throwable ignore) {}
                    lastDpiErr = ioe;
                    if (attempt < 2 && !Thread.currentThread().isInterrupted()
                            && org.telegram.ui.iosgram.IosgramDpiBypass.noteHandshakeFailure(current)) {
                        continue;
                    }
                    throw ioe;
                }
            }
            if (lastDpiErr != null) throw lastDpiErr;
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                final String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (TextUtils.isEmpty(loc)) {
                    throw new IOException("Redirect without Location header");
                }
                current = new java.net.URL(new java.net.URL(current), loc).toString();
                if (trackRedirectHost) {
                    IosgramMusicProviders.registerHlsRedirectHost(current, headers);
                }
                continue;
            }
            connection = conn;
            currentUri = Uri.parse(current);
            if (trackRedirectHost) {
                IosgramMusicProviders.registerHlsRedirectHost(current, headers);
            }
            return code;
        }
        throw new IOException("Too many redirects while opening music stream");
    }

    private void finalizeOpenStream(int responseCode, long position, long length) throws IOException {
        inputStream = connection.getInputStream();
        if (responseCode == 200 && position > 0) {
            long toSkip = position;
            while (toSkip > 0) {
                final long skipped = inputStream.skip(toSkip);
                if (skipped <= 0) {
                    final int b = inputStream.read();
                    if (b == -1) break;
                    toSkip--;
                } else {
                    toSkip -= skipped;
                }
            }
        }
        if (length != C.LENGTH_UNSET) {
            bytesRemaining = length;
        } else {
            final long contentLength = getContentLength(connection, responseCode);
            if (contentLength == C.LENGTH_UNSET) {
                bytesRemaining = C.LENGTH_UNSET;
            } else if (responseCode == 200 && position > 0) {
                bytesRemaining = Math.max(0L, contentLength - position);
            } else {
                bytesRemaining = contentLength;
            }
        }
    }

    private static long getContentLength(HttpURLConnection conn, int responseCode) {
        if (responseCode == 206) {
            final String contentRange = conn.getHeaderField("Content-Range");
            if (!TextUtils.isEmpty(contentRange)) {
                final int slash = contentRange.lastIndexOf('/');
                final int dash = contentRange.indexOf('-');
                if (dash > 0 && slash > dash) {
                    try {
                        final long start = Long.parseLong(contentRange.substring(contentRange.indexOf(' ') + 1, dash).trim());
                        final long end = Long.parseLong(contentRange.substring(dash + 1, slash).trim());
                        return end - start + 1;
                    } catch (NumberFormatException ignore) {
                    }
                }
            }
        }
        final long len = conn.getContentLengthLong();
        return len >= 0 ? len : C.LENGTH_UNSET;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        if (localDelegate != null) {
            final int n = localDelegate.read(buffer, offset, length);
            if (n > 0) bytesTransferred(n);
            return n;
        }
        if (length == 0) return 0;
        if (bytesRemaining == 0) return C.RESULT_END_OF_INPUT;
        final int toRead = bytesRemaining == C.LENGTH_UNSET ? length : (int) Math.min(length, bytesRemaining);
        try {
            final int read = inputStream.read(buffer, offset, toRead);
            if (read == -1) {
                return C.RESULT_END_OF_INPUT;
            }
            currentPosition += read;
            if (bytesRemaining != C.LENGTH_UNSET) {
                bytesRemaining -= read;
            }
            bytesTransferred(read);
            return read;
        } catch (IOException ioe) {
            // Do not attempt Range resume if the playback thread was cancelled/interrupted during skip or stop
            if (Thread.currentThread().isInterrupted()) {
                throw ioe;
            }
            // Transparent 1-shot Range resume on transient Wi-Fi/5G drop for progressive streams
            if (!retriedMidStream && !isHlsRequest && activeTrack != null && currentPosition > 0 && !TextUtils.isEmpty(activeStreamUrl)) {
                retriedMidStream = true;
                closeStreamAndConnectionQuietly();
                try {
                    final long remLen = bytesRemaining != C.LENGTH_UNSET ? bytesRemaining : C.LENGTH_UNSET;
                    int code = openHttpConnectionOnly(activeStreamUrl, activeHeaders, currentPosition, remLen, false, activeOmitDefaultUa);
                    if (code == 401 || code == 403 || code == 410) {
                        closeConnectionQuietly();
                        if (!TextUtils.isEmpty(activeClientProfile)) {
                            YouTubeMusicProvider.noteClientMediaFailure(activeClientProfile, code);
                        }
                        IosgramMusicProviders.invalidateStreamCache(activeTrack.ensureDocId());
                        final IosgramMusicStream refreshed = IosgramMusicProviders.resolveStreamBlocking(activeTrack, true);
                        activeStreamUrl = refreshed.streamUrl;
                        activeHeaders = refreshed.headers;
                        activeClientProfile = refreshed.resolvedClientProfile;
                        activeOmitDefaultUa = refreshed.omitDefaultUserAgent;
                        code = openHttpConnectionOnly(activeStreamUrl, activeHeaders, currentPosition, remLen, false, activeOmitDefaultUa);
                    }
                    if (code >= 200 && code < 300) {
                        finalizeOpenStream(code, currentPosition, remLen);
                        final int retryRead = inputStream.read(buffer, offset, toRead);
                        if (retryRead == -1) return C.RESULT_END_OF_INPUT;
                        currentPosition += retryRead;
                        if (bytesRemaining != C.LENGTH_UNSET) bytesRemaining -= retryRead;
                        bytesTransferred(retryRead);
                        return retryRead;
                    }
                } catch (IOException ignoredRetry) {
                    closeStreamAndConnectionQuietly();
                }
            }
            throw ioe;
        }
    }

    @Nullable
    @Override
    public Uri getUri() {
        return localDelegate != null ? localDelegate.getUri() : currentUri;
    }

    @Override
    public Map<String, List<String>> getResponseHeaders() {
        if (connection != null) {
            return connection.getHeaderFields();
        }
        return Collections.emptyMap();
    }

    @Override
    public void close() throws IOException {
        try {
            if (localDelegate != null) {
                localDelegate.close();
                localDelegate = null;
            }
            closeStreamAndConnectionQuietly();
        } finally {
            if (opened) {
                opened = false;
                transferEnded();
            }
            currentUri = null;
            activeTrack = null;
            activeStreamUrl = null;
            activeHeaders = null;
            isHlsRequest = false;
        }
    }

    private void closeStreamAndConnectionQuietly() {
        if (inputStream != null) {
            try {
                inputStream.close();
            } catch (IOException ignore) {
            }
            inputStream = null;
        }
        closeConnectionQuietly();
    }

    private void closeConnectionQuietly() {
        if (connection != null) {
            try {
                connection.disconnect();
            } catch (Throwable ignore) {
            }
            connection = null;
        }
    }
}
