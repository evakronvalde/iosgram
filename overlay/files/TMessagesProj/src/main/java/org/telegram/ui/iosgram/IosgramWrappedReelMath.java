package org.telegram.ui.iosgram;

/** Pure clock/sample math for Musical Reel; Android codecs consume these exact values. */
public final class IosgramWrappedReelMath {
    private IosgramWrappedReelMath() {}

    public static long videoPtsUs(long frameIndex, int fps) {
        if (frameIndex < 0 || fps <= 0) throw new IllegalArgumentException("video_clock");
        return frameIndex * 1_000_000L / fps;
    }

    public static long videoPtsNs(long frameIndex, int fps) {
        if (frameIndex < 0 || fps <= 0) throw new IllegalArgumentException("video_clock");
        return frameIndex * 1_000_000_000L / fps;
    }

    public static long audioPtsUs(long consumedShorts, int sampleRate, int channels) {
        if (consumedShorts < 0 || sampleRate <= 0 || channels <= 0) throw new IllegalArgumentException("audio_clock");
        return consumedShorts * 1_000_000L / ((long) sampleRate * channels);
    }

    public static long exactShortCount(long durationUs, int sampleRate, int channels) {
        if (durationUs < 0 || sampleRate <= 0 || channels <= 0) throw new IllegalArgumentException("audio_length");
        return durationUs * sampleRate * channels / 1_000_000L;
    }

    public static long clampedOffsetUs(long requestedOffsetUs, long trackUs, long reelUs) {
        if (trackUs <= 0 || reelUs < 0) return 0L;
        long latestStart = Math.max(0L, trackUs - Math.min(trackUs, reelUs));
        return Math.max(0L, Math.min(requestedOffsetUs, latestStart));
    }

    public static boolean needsLoop(long trackUs, long clampedOffsetUs, long reelUs) {
        return trackUs - clampedOffsetUs < reelUs;
    }

    public static float gainAt(long timeUs, long totalUs) {
        if (timeUs < 0 || totalUs <= 0 || timeUs >= totalUs) return 0f;
        float gain = 0.86f;
        if (timeUs < 350_000L) gain *= timeUs / 350_000f;
        long left = totalUs - timeUs;
        if (left < 1_000_000L) gain *= Math.max(0f, left / 1_000_000f);
        return gain;
    }

    public static short applyGain(short sample, float gain) {
        return (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(sample * gain)));
    }
}
