package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.List;

/** Mirrors Telegram iOS 13.3 ProfileMusicAnalysisTests (whole-track and live PCM beat analysis). */
public final class ProfileV2MusicVerificationTest {
    private static int checks;

    private static void ok(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static void eq(double actual, double expected, double tolerance, String message) {
        checks++;
        if (Double.isNaN(actual) || Math.abs(actual - expected) > tolerance) {
            throw new AssertionError(message + ": expected " + expected + " but was " + actual);
        }
    }

    private static float[] clickTrack(double seconds, double bpm) {
        return clickTrack(seconds, bpm, 44100.0);
    }

    private static float[] clickTrack(double seconds, double bpm, double sampleRate) {
        int count = (int) (seconds * sampleRate);
        float[] samples = new float[count];
        double period = 60.0 / bpm;
        long seed = 1L;
        for (int i = 0; i < count; i++) {
            double t = i / sampleRate;
            samples[i] = (float) (0.02 * Math.sin(2.0 * Math.PI * 220.0 * t));
            double since = t % period;
            if (since < 0.02) {
                seed = seed * 6364136223846793005L + 1442695040888963407L;
                double noise = (double) (seed >>> 11) / (double) (1L << 53) - 0.5;
                double envelope = 1.0 - since / 0.02;
                samples[i] += (float) (envelope * (0.8 * Math.sin(2.0 * Math.PI * 80.0 * t) + 0.4 * noise));
            }
        }
        return samples;
    }

    private static List<IosgramProfileV2MusicAnalysis.FeatureFrame> liveFrames(float[] samples, double startTime) {
        IosgramProfileV2MusicAnalysis.Extractor extractor = new IosgramProfileV2MusicAnalysis.Extractor(44100.0);
        extractor.reset(startTime);
        return extractor.append(samples, 0, samples.length);
    }

    private interface Probe { void accept(double newest); }

    private static void feed(IosgramProfileV2MusicAnalysis.LiveAnalysis live,
                             List<IosgramProfileV2MusicAnalysis.FeatureFrame> frames, Probe probe) {
        int step = 43;
        for (int i = 0; i < frames.size(); i += step) {
            int end = Math.min(frames.size(), i + step);
            live.append(frames.subList(i, end));
            probe.accept(frames.get(end - 1).time);
        }
    }

    public static void main(String[] args) {
        wholeTrack();
        extractorChunks();
        live();
        System.out.println("ProfileV2MusicVerificationTest: " + checks + " checks passed");
    }

    private static void wholeTrack() {
        float[] track = clickTrack(30.0, 120.0);
        IosgramProfileV2MusicAnalysis.Analysis analysis =
                IosgramProfileV2MusicAnalysis.Analysis.fromSamples(track, 44100.0);
        ok(analysis != null, "click track analysed");
        eq(analysis.tempo, 120.0, 2.0, "120 bpm in, 120 bpm out");
        ok(analysis.beats.length > 50, "more than 50 beats");
        for (int i = 1; i < Math.min(analysis.beats.length, 20); i++) {
            eq(analysis.beats[i] - analysis.beats[i - 1], 0.5, 0.02, "half-second beat grid");
        }
        ok(IosgramProfileV2MusicAnalysis.Analysis.fromSamples(new float[44100], 44100.0) == null,
                "under 200 frames is not analysed");

        double beat = analysis.beats[8];
        IosgramProfileV2MusicAnalysis.MusicPulse early = analysis.sample(beat + 0.02);
        IosgramProfileV2MusicAnalysis.MusicPulse peak = analysis.sample(beat + 0.08);
        IosgramProfileV2MusicAnalysis.MusicPulse late = analysis.sample(beat + 0.4);
        ok(peak.beat > early.beat && peak.beat > late.beat, "80 ms rise then decay");
        eq(peak.since, 0.08, 0.03, "since the beat");
        eq(peak.recent.size(), 3, 0, "three recent hits");
        ok(peak.bass <= 1.0 && peak.energy >= 0.0, "normalised envelopes");

        eq(analysis.duration(), 30.0, 0.1, "duration");
        ok(analysis.covers(0.0) && analysis.covers(29.5) && analysis.covers(-0.3), "covered span incl. latency");
        ok(!analysis.covers(analysis.duration() + 0.5) && !analysis.covers(-1.5), "no club outside analysed audio");
    }

    private static void extractorChunks() {
        float[] floats = clickTrack(20.0, 120.0);
        short[] pcm = new short[floats.length];
        float[] quantized = new float[floats.length];
        for (int i = 0; i < floats.length; i++) {
            pcm[i] = (short) Math.max(-32768, Math.min(32767, Math.round(floats[i] * 32768.0f)));
            quantized[i] = pcm[i] / 32768.0f;
        }
        IosgramProfileV2MusicAnalysis.Extractor whole = new IosgramProfileV2MusicAnalysis.Extractor(44100.0);
        IosgramProfileV2MusicAnalysis.Extractor chunked = new IosgramProfileV2MusicAnalysis.Extractor(44100.0);
        List<IosgramProfileV2MusicAnalysis.FeatureFrame> wholeFrames = whole.append(quantized, 0, quantized.length);
        short[] stereo = new short[pcm.length * 2];
        for (int i = 0; i < pcm.length; i++) { stereo[i * 2] = pcm[i]; stereo[i * 2 + 1] = pcm[i]; }
        chunked.reset(0.0);
        int[] sizes = {1152, 4096, 333, 2048, 7000, 1};
        ArrayList<IosgramProfileV2MusicAnalysis.FeatureFrame> frames = new ArrayList<>();
        int start = 0, index = 0;
        while (start < pcm.length) {
            int end = Math.min(pcm.length, start + sizes[index % sizes.length]);
            frames.addAll(chunked.appendInt16(stereo, start * 2, (end - start) * 2, 2));
            start = end;
            index++;
        }
        eq(frames.size(), wholeFrames.size(), 0, "chunked stereo yields the whole mono frame count");
        for (int i = 0; i < frames.size(); i++) {
            eq(frames.get(i).time, wholeFrames.get(i).time, 1e-9, "frame time");
            eq(frames.get(i).bassDB, wholeFrames.get(i).bassDB, 1e-3, "bass dB");
            eq(frames.get(i).levelDB, wholeFrames.get(i).levelDB, 1e-3, "level dB");
            eq(frames.get(i).flux, wholeFrames.get(i).flux, 1e-3, "flux");
        }
        eq(frames.get(100).time, 100.0 * 512.0 / 44100.0, 1e-9, "hop timestamp");
        ok(chunked.bufferedSampleCount() < 2048 + 7000 + 65536, "extractor never holds the stream");
    }

    private static void live() {
        // Steady 120 bpm: the grid under the playhead (2 s decoder lead) holds within 15 ms.
        List<IosgramProfileV2MusicAnalysis.FeatureFrame> frames = liveFrames(clickTrack(40.0, 120.0), 0.0);
        final IosgramProfileV2MusicAnalysis.LiveAnalysis live =
                new IosgramProfileV2MusicAnalysis.LiveAnalysis(44100.0 / 512.0);
        final ArrayList<Double> beatTimes = new ArrayList<>();
        feed(live, frames, newest -> {
            double position = newest - 2.0;
            if (newest <= 6.0) return;
            IosgramProfileV2MusicAnalysis.MusicPulse pulse = live.sample(position);
            if (pulse != null) beatTimes.add(position - pulse.since);
        });
        // The lock-free UI snapshot produces exactly the live analysis' pulses.
        IosgramProfileV2MusicAnalysis.Snapshot snapshot = live.snapshot();
        eq(snapshot.tempo() == null ? 0.0 : snapshot.tempo(), live.tempo(), 1e-9, "snapshot tempo");
        for (double t = 4.0; t < 30.0; t += 0.137) {
            IosgramProfileV2MusicAnalysis.MusicPulse a = live.sample(t);
            IosgramProfileV2MusicAnalysis.MusicPulse b = snapshot.sample(t);
            ok((a == null) == (b == null), "snapshot coverage");
            if (a != null) {
                eq(b.beat, a.beat, 1e-9, "snapshot beat");
                eq(b.bass, a.bass, 1e-9, "snapshot bass");
                eq(b.surge, a.surge, 1e-9, "snapshot surge");
                eq(b.since, a.since, 1e-9, "snapshot since");
            }
        }
        ok(beatTimes.size() > 50, "live beats observed");
        eq(live.tempo() == null ? 0.0 : live.tempo(), 120.0, 2.0, "live tempo 120");
        double first = beatTimes.get(0);
        for (double beat : beatTimes) {
            double k = Math.round((beat - first) / 0.5);
            eq(beat - first, k * 0.5, 0.015, "steady live grid");
        }

        // Nothing before 2.4 s of music; coverage ends at the newest frame.
        frames = liveFrames(clickTrack(10.0, 120.0), 0.0);
        IosgramProfileV2MusicAnalysis.LiveAnalysis live2 = new IosgramProfileV2MusicAnalysis.LiveAnalysis(44100.0 / 512.0);
        live2.append(frames.subList(0, 100));
        ok(live2.sample(0.5) == null, "no grid before enough music");
        live2.append(frames.subList(100, frames.size()));
        ok(live2.sample(5.0) != null, "grid after enough music");
        ok(live2.sample(20.0) == null, "no coverage past decoded audio");

        // A seek resets the grid until the new place has its own music.
        IosgramProfileV2MusicAnalysis.LiveAnalysis live3 = new IosgramProfileV2MusicAnalysis.LiveAnalysis(44100.0 / 512.0);
        live3.append(liveFrames(clickTrack(15.0, 120.0), 0.0));
        ok(live3.sample(10.0) != null, "before seek");
        live3.append(liveFrames(clickTrack(1.0, 100.0), 60.0));
        ok(live3.sample(10.0) == null && live3.sample(60.5) == null, "seek clears the old grid");
        live3.append(liveFrames(clickTrack(9.0, 100.0), 61.0));
        ok(live3.sample(66.0) != null, "new place analysed");
        eq(live3.tempo() == null ? 0.0 : live3.tempo(), 100.0, 3.0, "tempo after seek");

        // A tempo change is adopted once two fits agree.
        float[] slow = clickTrack(20.0, 100.0);
        float[] fast = clickTrack(20.0, 120.0);
        float[] both = new float[fast.length + slow.length];
        System.arraycopy(fast, 0, both, 0, fast.length);
        System.arraycopy(slow, 0, both, fast.length, slow.length);
        frames = liveFrames(both, 0.0);
        final IosgramProfileV2MusicAnalysis.LiveAnalysis live4 = new IosgramProfileV2MusicAnalysis.LiveAnalysis(44100.0 / 512.0);
        final double[] tempoAt18 = {0.0};
        feed(live4, frames, newest -> {
            if (Math.abs(newest - 18.0) < 0.3) tempoAt18[0] = live4.tempo() == null ? 0.0 : live.tempo();
        });
        eq(tempoAt18[0], 120.0, 2.0, "tempo holds before the change");
        eq(live4.tempo() == null ? 0.0 : live4.tempo(), 100.0, 2.0, "tempo change adopted");

        // Re-fitted normalisation does not step the bass under a steady beat.
        frames = liveFrames(clickTrack(30.0, 120.0), 0.0);
        final IosgramProfileV2MusicAnalysis.LiveAnalysis live5 = new IosgramProfileV2MusicAnalysis.LiveAnalysis(44100.0 / 512.0);
        final ArrayList<Double> values = new ArrayList<>();
        final double[] nextClick = {8.0};
        feed(live5, frames, newest -> {
            while (nextClick[0] + 0.06 <= newest - 1.0) {
                IosgramProfileV2MusicAnalysis.MusicPulse pulse = live5.sample(nextClick[0] + 0.06);
                if (pulse != null) values.add(pulse.bass);
                nextClick[0] += 0.5;
            }
        });
        ok(values.size() > 30, "enough bass probes");
        for (int i = 1; i < values.size(); i++) {
            eq(values.get(i), values.get(i - 1), 0.08, "bass has no normalisation steps at " + i);
        }
    }
}
