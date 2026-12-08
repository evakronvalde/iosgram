package org.telegram.ui.iosgram.music;

import java.util.HashMap;
import java.util.Map;

/**
 * Resolved playable audio stream URL, metadata, preview flag, and HTTP headers for a native music track.
 */
public final class IosgramMusicStream {
    public final String streamUrl;
    public final String mimeType;
    public final boolean isHls;
    public final long expiresAtElapsedMs;
    public final boolean isPreview;
    public final int bitrateKbps;
    public final int knownDurationSec;
    public String resolvedFromProviderId;
    public String resolvedClientProfile;
    public boolean omitDefaultUserAgent;
    public boolean isMuxedVideoAudio;
    public final Map<String, String> headers = new HashMap<>();

    public IosgramMusicStream(String streamUrl, String mimeType, boolean isHls, long ttlMs) {
        this(streamUrl, mimeType, isHls, ttlMs, false, 0, 0);
    }

    public IosgramMusicStream(String streamUrl, String mimeType, boolean isHls, long ttlMs,
                              boolean isPreview, int bitrateKbps, int knownDurationSec) {
        this.streamUrl = streamUrl;
        this.mimeType = mimeType;
        this.isHls = isHls;
        this.expiresAtElapsedMs = android.os.SystemClock.elapsedRealtime() + Math.max(30_000L, ttlMs);
        this.isPreview = isPreview;
        this.bitrateKbps = Math.max(0, bitrateKbps);
        this.knownDurationSec = Math.max(0, knownDurationSec);
    }

    public boolean isExpired() {
        return android.os.SystemClock.elapsedRealtime() >= expiresAtElapsedMs;
    }
}
