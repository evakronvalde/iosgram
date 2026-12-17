package org.telegram.ui.iosgram;

import androidx.media3.common.C;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Decoded-PCM tap installed into VideoPlayer's TeeAudioProcessor sink (the player's own decoded audio,
 * no microphone and no RECORD_AUDIO permission, like the iOS 13.3 player's audio tap).
 * Called on ExoPlayer's audio thread: it only copies samples and never runs the FFT there.
 */
public final class IosgramMusicPcmTap {
    public interface Sink {
        void onPcm(short[] interleaved, int count, int channels, int sampleRate, double startTimeSeconds);
        void onReset(double positionSeconds);
    }

    private static volatile Sink sink;
    private static final ThreadLocal<short[]> scratch = new ThreadLocal<>();

    private IosgramMusicPcmTap() {}

    public static void setSink(Sink value) { sink = value; }
    public static boolean hasSink() { return sink != null; }

    public static void reset(double positionSeconds) {
        Sink s = sink;
        if (s == null) return;
        try {
            s.onReset(positionSeconds);
        } catch (Throwable ignore) {
            // Optional profile visuals must never abort ExoPlayer's renderer thread.
            if (sink == s) sink = null;
        }
    }

    public static void dispatch(ByteBuffer buffer, int channels, int sampleRate, int encoding, double startTimeSeconds) {
        Sink s = sink;
        if (s == null || buffer == null || channels <= 0 || sampleRate <= 0) return;
        if (encoding != C.ENCODING_PCM_16BIT) return;
        ByteBuffer read = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN);
        int count = read.remaining() / 2;
        count -= count % channels;
        if (count <= 0) return;
        short[] out = scratch.get();
        if (out == null || out.length < count) {
            out = new short[Math.max(count, 8192)];
            scratch.set(out);
        }
        for (int i = 0; i < count; i++) out[i] = read.getShort();
        try {
            s.onPcm(out, count, channels, sampleRate, startTimeSeconds);
        } catch (Throwable ignore) {
            if (sink == s) sink = null;
        }
    }
}
