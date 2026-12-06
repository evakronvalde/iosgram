package org.telegram.ui.iosgram.music;

import android.net.Uri;
import android.text.TextUtils;

import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.BaseDataSource;
import androidx.media3.datasource.DataSource;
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
 * Media3 {@link DataSource} handling {@code iosmusic://<providerId>/<trackId>} URIs.
 * Serves from {@link IosgramMusicProviders#getCachedAudioFile(long)} when already cached on disk,
 * or resolves a fresh stream URL on the fly and streams via {@link IosgramHttp#open} with HTTP
 * byte-range support (honoring active SOCKS5 / WS-SOCKS5 / MTProto strict privacy rules).
 */
@OptIn(markerClass = UnstableApi.class)
public final class IosgramMusicDataSource extends BaseDataSource {

    private Uri currentUri;
    private FileDataSource localDelegate;
    private HttpURLConnection connection;
    private InputStream inputStream;
    private long bytesRemaining;
    private boolean opened;

    public IosgramMusicDataSource() {
        super(/* isNetwork= */ true);
    }

    @Override
    public long open(DataSpec dataSpec) throws IOException {
        transferInitializing(dataSpec);
        currentUri = dataSpec.uri;
        final String uriStr = currentUri != null ? currentUri.toString() : "";
        final IosgramMusicTrack track = IosgramMusicProviders.findTrackByUri(uriStr);
        if (track == null) {
            throw new IOException("Unrecognized iosmusic URI: " + uriStr);
        }
        final File cached = IosgramMusicProviders.getCachedAudioFile(track.ensureDocId());
        if (cached != null) {
            localDelegate = new FileDataSource();
            final DataSpec fileSpec = dataSpec.buildUpon().setUri(Uri.fromFile(cached)).build();
            final long len = localDelegate.open(fileSpec);
            opened = true;
            transferStarted(dataSpec);
            return len;
        }

        final IosgramMusicStream stream = IosgramMusicProviders.resolveStreamBlocking(track);
        currentUri = Uri.parse(stream.streamUrl);
        connection = openWithRedirects(stream.streamUrl, stream.headers, dataSpec.position, dataSpec.length);

        final int responseCode = connection.getResponseCode();
        if (responseCode < 200 || responseCode >= 300) {
            closeConnectionQuietly();
            throw new IOException("Music stream HTTP " + responseCode);
        }

        inputStream = connection.getInputStream();
        if (responseCode == 200 && dataSpec.position > 0) {
            long toSkip = dataSpec.position;
            while (toSkip > 0) {
                final long skipped = inputStream.skip(toSkip);
                if (skipped <= 0) break;
                toSkip -= skipped;
            }
        }

        if (dataSpec.length != C.LENGTH_UNSET) {
            bytesRemaining = dataSpec.length;
        } else {
            final long contentLength = getContentLength(connection, responseCode);
            bytesRemaining = contentLength != C.LENGTH_UNSET ? contentLength : C.LENGTH_UNSET;
        }

        opened = true;
        transferStarted(dataSpec);
        return bytesRemaining;
    }

    private static HttpURLConnection openWithRedirects(String url, Map<String, String> headers,
                                                       long position, long length) throws IOException {
        String current = url;
        for (int hop = 0; hop < 5; hop++) {
            final HttpURLConnection conn = IosgramHttp.open(current, 10000, 15000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", IosgramMusicNet.DEFAULT_UA);
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    if (!TextUtils.isEmpty(e.getKey()) && e.getValue() != null) {
                        conn.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
            }
            if (position > 0 || length != C.LENGTH_UNSET) {
                String range = "bytes=" + position + "-";
                if (length != C.LENGTH_UNSET) {
                    range += (position + length - 1);
                }
                conn.setRequestProperty("Range", range);
            }
            final int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                final String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (TextUtils.isEmpty(loc)) {
                    throw new IOException("Redirect without Location header");
                }
                current = new java.net.URL(new java.net.URL(current), loc).toString();
                continue;
            }
            return conn;
        }
        throw new IOException("Too many redirects while opening music stream");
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
        final int read = inputStream.read(buffer, offset, toRead);
        if (read == -1) {
            return C.RESULT_END_OF_INPUT;
        }
        if (bytesRemaining != C.LENGTH_UNSET) {
            bytesRemaining -= read;
        }
        bytesTransferred(read);
        return read;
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
            if (inputStream != null) {
                try {
                    inputStream.close();
                } catch (IOException ignore) {
                }
                inputStream = null;
            }
            closeConnectionQuietly();
        } finally {
            if (opened) {
                opened = false;
                transferEnded();
            }
            currentUri = null;
        }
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
