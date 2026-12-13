package org.telegram.ui.iosgram;

import androidx.media3.common.C;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/** JVM regression tests for the renderer-thread PCM tap used by VideoPlayer. */
public final class ProfileV2PcmTapVerificationTest {
    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static final class RecordingSink implements IosgramMusicPcmTap.Sink {
        short[] samples = new short[0];
        int count, channels, sampleRate, resets;
        double startTime = Double.NaN, resetTime = Double.NaN;

        @Override public void onPcm(short[] interleaved, int count, int channels, int sampleRate, double startTimeSeconds) {
            this.samples = Arrays.copyOf(interleaved, count);
            this.count = count;
            this.channels = channels;
            this.sampleRate = sampleRate;
            this.startTime = startTimeSeconds;
        }

        @Override public void onReset(double positionSeconds) {
            resets++;
            resetTime = positionSeconds;
        }
    }

    public static void main(String[] args) {
        IosgramMusicPcmTap.setSink(null);
        IosgramMusicPcmTap.reset(0.0);
        IosgramMusicPcmTap.dispatch(ByteBuffer.allocate(0), 2, 48000, C.ENCODING_PCM_16BIT, 0.0);
        check(!IosgramMusicPcmTap.hasSink(), "detached tap is a no-op");

        final RecordingSink sink = new RecordingSink();
        IosgramMusicPcmTap.setSink(sink);
        IosgramMusicPcmTap.reset(7.25);
        check(sink.resets == 1 && sink.resetTime == 7.25, "reset reaches attached sink");

        // TeeAudioProcessor supplies a read-only buffer. Include a prefix and one trailing byte:
        // only complete interleaved stereo samples may be read, without moving the source cursor.
        ByteBuffer writable = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        writable.position(2);
        writable.putShort((short) 1000).putShort((short) -1000)
            .putShort((short) 2000).putShort((short) -2000);
        writable.put((byte) 0x55);
        ByteBuffer input = writable.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN);
        input.position(2);
        input.limit(11);
        IosgramMusicPcmTap.dispatch(input, 2, 48000, C.ENCODING_PCM_16BIT, 12.5);
        check(input.position() == 2 && input.limit() == 11, "PCM tap preserves Tee buffer position and limit");
        check(input.order() == ByteOrder.LITTLE_ENDIAN, "PCM tap preserves source byte order");
        check(sink.count == 4 && sink.channels == 2 && sink.sampleRate == 48000, "complete stereo frames decoded");
        check(Arrays.equals(sink.samples, new short[]{1000, -1000, 2000, -2000}), "signed little-endian PCM preserved");
        check(sink.startTime == 12.5, "renderer timeline anchor propagated");

        IosgramMusicPcmTap.dispatch(input, 2, 48000, C.ENCODING_PCM_FLOAT, 99.0);
        IosgramMusicPcmTap.dispatch(input, 0, 48000, C.ENCODING_PCM_16BIT, 99.0);
        IosgramMusicPcmTap.dispatch(input, 2, 0, C.ENCODING_PCM_16BIT, 99.0);
        check(sink.startTime == 12.5 && sink.count == 4, "unsupported formats rejected safely");

        IosgramMusicPcmTap.setSink(new IosgramMusicPcmTap.Sink() {
            @Override public void onPcm(short[] interleaved, int count, int channels, int sampleRate, double startTimeSeconds) {}
            @Override public void onReset(double positionSeconds) { throw new IllegalStateException("renderer failure"); }
        });
        IosgramMusicPcmTap.reset(0.0);
        check(!IosgramMusicPcmTap.hasSink(), "reset callback failure cannot escape into renderer");

        final RecordingSink replacement = new RecordingSink();
        IosgramMusicPcmTap.setSink(new IosgramMusicPcmTap.Sink() {
            @Override public void onReset(double positionSeconds) {}
            @Override public void onPcm(short[] interleaved, int count, int channels, int sampleRate, double startTimeSeconds) {
                IosgramMusicPcmTap.setSink(replacement); // lifecycle race: a new profile attached meanwhile
                throw new IllegalStateException("stale sink failure");
            }
        });
        input.position(2);
        IosgramMusicPcmTap.dispatch(input, 2, 48000, C.ENCODING_PCM_16BIT, 0.0);
        check(IosgramMusicPcmTap.hasSink(), "stale sink failure does not detach a newer attachment");
        IosgramMusicPcmTap.reset(1.0);
        check(replacement.resets == 1 && replacement.resetTime == 1.0, "replacement remains operational");

        IosgramMusicPcmTap.setSink(new IosgramMusicPcmTap.Sink() {
            @Override public void onReset(double positionSeconds) {}
            @Override public void onPcm(short[] interleaved, int count, int channels, int sampleRate, double startTimeSeconds) {
                throw new IllegalStateException("PCM consumer failure");
            }
        });
        input.position(2);
        IosgramMusicPcmTap.dispatch(input, 2, 48000, C.ENCODING_PCM_16BIT, 0.0);
        check(!IosgramMusicPcmTap.hasSink(), "PCM callback failure is isolated from audio playback");
        IosgramMusicPcmTap.setSink(null);

        System.out.println("ProfileV2PcmTapVerificationTest: " + checks + " checks passed");
    }
}
