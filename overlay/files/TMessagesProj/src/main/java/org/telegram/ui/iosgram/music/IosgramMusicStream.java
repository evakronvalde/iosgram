package org.telegram.ui.iosgram.music;

import java.util.HashMap;
import java.util.Map;

/**
 * Resolved playable audio stream URL and HTTP headers for a native music track.
 */
public final class IosgramMusicStream {
    public final String streamUrl;
    public final String mimeType;
    public final boolean isHls;
    public final long expiresAtElapsedMs;
    public final Map<String, String> headers = new HashMap<>();

    public IosgramMusicStream(String streamUrl, String mimeType, boolean isHls, long ttlMs) {
        this.streamUrl = streamUrl;
        this.mimeType = mimeType;
        this.isHls = isHls;
        this.expiresAtElapsedMs = android.os.SystemClock.elapsedRealtime() + Math.max(30_000L, ttlMs);
    }

    public boolean isExpired() {
        return android.os.SystemClock.elapsedRealtime() >= expiresAtElapsedMs;
    }
}
