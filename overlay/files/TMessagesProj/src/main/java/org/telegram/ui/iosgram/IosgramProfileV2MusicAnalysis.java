package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Pure-Java port of Telegram iOS 13.3 AudioFeatureExtractor.swift and ProfileMusicAnalysis.swift
 * (whole-track reference + ProfileMusicLiveAnalysis fed by the player's decoded PCM).
 */
public final class IosgramProfileV2MusicAnalysis {
    private IosgramProfileV2MusicAnalysis() {}

    public static final class FeatureFrame {
        public final double time;
        public final float bassDB, levelDB, flux;
        public FeatureFrame(double time, float bassDB, float levelDB, float flux) {
            this.time = time; this.bassDB = bassDB; this.levelDB = levelDB; this.flux = flux;
        }
    }

    public static final class Hit {
        public final double since, accent;
        public Hit(double since, double accent) { this.since = since; this.accent = accent; }
    }

    public static final class MusicPulse {
        public double beat, surge, bass, energy;
        public double since = 100.0, accent, step;
        public final ArrayList<Hit> recent = new ArrayList<>(3);
    }

    /** 2048-sample Hann FFT every 512 samples; bass 30–160 Hz, full band to 9 kHz, log spectral flux. */
    public static final class Extractor {
        public static final int FRAME_LENGTH = 2048;
        public static final int HOP = 512;
        private static final int HALF = 1024;

        public final double sampleRate;
        public final double framesPerSecond;
        private final int bassLow, bassHigh, topBin;
        private final float[] window = new float[FRAME_LENGTH];
        private final double[] fftRe = new double[FRAME_LENGTH];
        private final double[] fftIm = new double[FRAME_LENGTH];
        private final double[] cosTable = new double[HALF];
        private final double[] sinTable = new double[HALF];
        private final int[] bitReverse = new int[FRAME_LENGTH];
        private final float[] previous = new float[HALF];
        private float[] pending = new float[8192];
        private int start, end;
        private double pendingStartTime;

        public Extractor(double sampleRate) {
            if (sampleRate <= 0.0) throw new IllegalArgumentException("sampleRate");
            this.sampleRate = sampleRate;
            this.framesPerSecond = sampleRate / HOP;
            double binHz = sampleRate / FRAME_LENGTH;
            bassLow = Math.max((int) (30.0 / binHz), 1);
            bassHigh = Math.max((int) (160.0 / binHz), 2);
            topBin = Math.min((int) (9000.0 / binHz), HALF - 1);
            for (int i = 0; i < FRAME_LENGTH; i++) {
                window[i] = (float) (0.5 * (1.0 - Math.cos(2.0 * Math.PI * i / (FRAME_LENGTH - 1))));
            }
            for (int i = 0; i < HALF; i++) {
                cosTable[i] = Math.cos(2.0 * Math.PI * i / FRAME_LENGTH);
                sinTable[i] = -Math.sin(2.0 * Math.PI * i / FRAME_LENGTH);
            }
            int bits = 11;
            for (int i = 0; i < FRAME_LENGTH; i++) {
                int r = 0;
                for (int b = 0; b < bits; b++) if (((i >>> b) & 1) != 0) r |= 1 << (bits - 1 - b);
                bitReverse[i] = r;
            }
        }

        public void reset(double time) {
            start = end = 0;
            pendingStartTime = time;
            Arrays.fill(previous, 0.0f);
        }

        public double nextSampleTime() {
            return pendingStartTime + (end - start) / sampleRate;
        }

        public int bufferedSampleCount() { return end - start; }

        /** Signed 16-bit interleaved PCM mixed to mono, exactly vDSP_vflt16 + strided vadd + vsmul. */
        public List<FeatureFrame> appendInt16(short[] samples, int offset, int length, int channels) {
            if (channels <= 0 || length <= 0) return java.util.Collections.emptyList();
            int count = length / channels;
            if (count == 0) return java.util.Collections.emptyList();
            float[] mono = new float[count];
            float scale = 1.0f / (32768.0f * channels);
            for (int c = 0; c < channels; c++) {
                for (int i = 0; i < count; i++) {
                    mono[i] += (float) samples[offset + i * channels + c];
                }
            }
            for (int i = 0; i < count; i++) mono[i] *= scale;
            return append(mono, 0, count);
        }

        public List<FeatureFrame> append(float[] samples, int offset, int count) {
            if (count <= 0) return java.util.Collections.emptyList();
            ensureCapacity(end + count);
            System.arraycopy(samples, offset, pending, end, count);
            end += count;
            ArrayList<FeatureFrame> frames = new ArrayList<>();
            while (start + FRAME_LENGTH <= end) {
                double time = pendingStartTime + start / sampleRate;
                frames.add(process(pending, start, time));
                start += HOP;
            }
            if (start >= 65536) {
                int remaining = end - start;
                System.arraycopy(pending, start, pending, 0, remaining);
                pendingStartTime += start / sampleRate;
                start = 0;
                end = remaining;
            }
            return frames;
        }

        private void ensureCapacity(int needed) {
            if (needed <= pending.length) return;
            int capacity = Math.max(needed, pending.length * 2);
            float[] next = new float[capacity];
            System.arraycopy(pending, start, next, 0, end - start);
            pendingStartTime += start / sampleRate;
            end -= start;
            start = 0;
            pending = next;
        }

        private FeatureFrame process(float[] samples, int offset, double time) {
            for (int i = 0; i < FRAME_LENGTH; i++) {
                int r = bitReverse[i];
                fftRe[r] = samples[offset + i] * window[i];
                fftIm[r] = 0.0;
            }
            fft(fftRe, fftIm);
            float low = 0.0f, all = 0.0f, rise = 0.0f;
            for (int k = 1; k <= topBin; k++) {
                double re = fftRe[k], im = fftIm[k];
                float m = (float) Math.sqrt(re * re + im * im);
                float power = m * m;
                all += power;
                if (k >= bassLow && k <= bassHigh) low += power;
                float l = (float) Math.log1p(m);
                rise += Math.max(0.0f, l - previous[k]);
                previous[k] = l;
            }
            return new FeatureFrame(time,
                    (float) (10.0 * Math.log10(low + 1e-6f)),
                    (float) (10.0 * Math.log10(all + 1e-6f)), rise);
        }

        private void fft(double[] re, double[] im) {
            for (int len = 2; len <= FRAME_LENGTH; len <<= 1) {
                int half = len >> 1;
                int tableStep = FRAME_LENGTH / len;
                for (int i = 0; i < FRAME_LENGTH; i += len) {
                    for (int j = 0; j < half; j++) {
                        int table = j * tableStep;
                        double wr = cosTable[table], wi = sinTable[table];
                        int a = i + j, b = a + half;
                        double xr = re[b] * wr - im[b] * wi;
                        double xi = re[b] * wi + im[b] * wr;
                        re[b] = re[a] - xr;
                        im[b] = im[a] - xi;
                        re[a] += xr;
                        im[a] += xi;
                    }
                }
            }
        }
    }

    // MARK: - Beat math (ProfileBeatMath)

    static float[] range(float[] x) {
        float[] sorted = x.clone();
        Arrays.sort(sorted);
        return new float[]{sorted[sorted.length / 10], sorted[sorted.length * 98 / 100]};
    }

    static float normalized(float value, float lo, float hi) {
        return clamp01((value - lo) / Math.max(hi - lo, 1e-3f));
    }

    private static float clamp01(float v) { return v < 0 ? 0 : (v > 1 ? 1 : v); }

    static float smoothStep(float v, float x, double attack, double release, double rate) {
        float up = (float) (1.0 - Math.exp(-1.0 / (attack * rate)));
        float down = (float) (1.0 - Math.exp(-1.0 / (release * rate)));
        return v + (x - v) * (x > v ? up : down);
    }

    static float[] onsetEnvelope(float[] flux, double rate) {
        int span = (int) (rate * 0.5);
        double[] prefix = new double[flux.length + 1];
        for (int i = 0; i < flux.length; i++) prefix[i + 1] = prefix[i] + flux[i];
        float[] onset = new float[flux.length];
        for (int i = 0; i < flux.length; i++) {
            int a = Math.max(0, i - span), b = Math.min(flux.length, i + span + 1);
            float mean = (float) ((prefix[b] - prefix[a]) / (b - a));
            onset[i] = Math.max(0.0f, flux[i] - mean);
        }
        float[] sorted = onset.clone();
        Arrays.sort(sorted);
        float peak = sorted[onset.length * 99 / 100];
        float denom = Math.max(peak, 1e-6f);
        for (int i = 0; i < onset.length; i++) onset[i] = Math.min(onset[i] / denom, 1.5f);
        return onset;
    }

    static float onsetAt(float[] onset, double x) {
        int i = (int) Math.floor(x);
        if (i < 0 || i + 1 >= onset.length) return 0.0f;
        float f = (float) (x - i);
        return onset[i] * (1.0f - f) + onset[i + 1] * f;
    }

    static int tempoLag(float[] onset, double rate) {
        double best = 0.0;
        int bestLag = 0;
        int minLag = (int) (60.0 * rate / 180.0);
        int maxLag = (int) (60.0 * rate / 70.0);
        if (minLag >= maxLag) return 0;
        for (int lag = minLag; lag <= maxLag && lag < onset.length; lag++) {
            double sum = 0.0;
            for (int i = 0; i < onset.length - lag; i++) sum += (double) onset[i] * onset[i + lag];
            double bpm = 60.0 * rate / lag;
            double weight = Math.exp(-0.5 * Math.pow(log2(bpm / 120.0), 2.0));
            if (sum * weight > best) { best = sum * weight; bestLag = lag; }
        }
        return bestLag;
    }

    private static double log2(double v) { return Math.log(v) / Math.log(2.0); }

    static double[] combFit(float[] onset, int lag) {
        double period = lag, phase = 0.0, score = -1.0;
        for (double p = lag - 1.0; p <= lag + 1.0; p += 0.01) {
            for (double phi = 0.0; phi < p; phi += 0.5) {
                double s = 0.0;
                for (double x = phi; x < onset.length - 1; x += p) s += onsetAt(onset, x);
                if (s > score) { score = s; period = p; phase = phi; }
            }
        }
        return new double[]{period, phase};
    }

    static float accent(boolean isBarStart, float strength) {
        return (isBarStart ? 1.0f : 0.7f) * (0.55f + 0.45f * strength);
    }

    private static double beatShape(double s) {
        double rise = Math.min(s / 0.08, 1.0);
        return rise * rise * (3.0 - 2.0 * rise) * Math.exp(-Math.max(s - 0.08, 0.0) / 0.28);
    }

    static MusicPulse pulseAt(double t, double bass, double energy, double[] beatTimes, float[] accents,
                              int last, double step, double period) {
        MusicPulse pulse = new MusicPulse();
        pulse.bass = bass;
        pulse.energy = energy;
        double since = t - beatTimes[last];
        double loud = 0.35 + 0.65 * energy;
        pulse.since = since;
        pulse.accent = accents[last] * loud;
        for (int j = 0; j < 3; j++) {
            if (last - j >= 0) {
                pulse.recent.add(new Hit(t - beatTimes[last - j], accents[last - j] * loud));
            }
        }
        double beat = beatShape(since) * pulse.accent;
        if (last > 0) beat += beatShape(since + period) * accents[last - 1] * loud;
        pulse.beat = Math.min(beat, 1.0);
        double phase = Math.min(Math.max(since / period, 0.0), 1.0);
        pulse.step = step + phase;
        double skewed = phase + 0.17 * Math.sin(Math.PI * phase);
        double s = Math.sin(Math.PI * skewed);
        pulse.surge = s * s * pulse.accent;
        return pulse;
    }

    // MARK: - Whole-track reference analysis

    public static final class Analysis {
        public final double rate, tempo;
        public final float[] bass, energy, accents;
        public final double[] beats;

        private Analysis(float[] bassDB, float[] levelDB, float[] flux, double rate) {
            this.rate = rate;
            float[] bassRange = range(bassDB), levelRange = range(levelDB);
            bass = smoothEnvelope(bassDB, bassRange, 0.02, 0.18, rate);
            energy = smoothEnvelope(levelDB, levelRange, 0.05, 0.4, rate);
            float[] onset = onsetEnvelope(flux, rate);
            int lag = tempoLag(onset, rate);
            if (lag == 0) throw new IllegalArgumentException("no tempo");
            double[] fit = combFit(onset, lag);
            double period = fit[0], phase = fit[1];
            tempo = 60.0 * rate / period;

            ArrayList<Double> beatList = new ArrayList<>();
            ArrayList<Float> strength = new ArrayList<>();
            for (double x = phase; x < onset.length - 1; x += period) {
                beatList.add(x / rate);
                float s = Math.max(onsetAt(onset, x), Math.max(onsetAt(onset, x - 1), onsetAt(onset, x + 1)));
                strength.add(Math.min(s, 1.0f));
            }
            beats = new double[beatList.size()];
            for (int i = 0; i < beats.length; i++) beats[i] = beatList.get(i);
            int barPhase = 0;
            float barBest = -1.0f;
            for (int b = 0; b < 4; b++) {
                float s = 0.0f;
                for (int i = b; i < beats.length; i += 4) {
                    s += bass[Math.min((int) (beats[i] * rate), bass.length - 1)];
                }
                if (s > barBest) { barBest = s; barPhase = b; }
            }
            accents = new float[beats.length];
            for (int i = 0; i < beats.length; i++) accents[i] = accent(i % 4 == barPhase, strength.get(i));
        }

        public static Analysis fromSamples(float[] samples, double sampleRate) {
            Extractor extractor = new Extractor(sampleRate);
            List<FeatureFrame> frames = extractor.append(samples, 0, samples.length);
            if (frames.size() <= 200) return null;
            float[] bassDB = new float[frames.size()], levelDB = new float[frames.size()], flux = new float[frames.size()];
            for (int i = 0; i < frames.size(); i++) {
                bassDB[i] = frames.get(i).bassDB;
                levelDB[i] = frames.get(i).levelDB;
                flux[i] = frames.get(i).flux;
            }
            return fromFeatures(bassDB, levelDB, flux, extractor.framesPerSecond);
        }

        public static Analysis fromFeatures(float[] bassDB, float[] levelDB, float[] flux, double rate) {
            if (flux.length <= 200) return null;
            try {
                return new Analysis(bassDB, levelDB, flux, rate);
            } catch (IllegalArgumentException noTempo) {
                return null;
            }
        }

        private static float[] smoothEnvelope(float[] db, float[] range, double attack, double release, double rate) {
            float[] out = new float[db.length];
            float v = 0.0f;
            for (int i = 0; i < db.length; i++) {
                v = smoothStep(v, normalized(db[i], range[0], range[1]), attack, release, rate);
                out[i] = v;
            }
            return out;
        }

        public double duration() { return bass.length / rate; }

        public boolean covers(double t) { return t >= -1.0 && t <= duration(); }

        public MusicPulse sample(double t) {
            MusicPulse pulse = new MusicPulse();
            double x = t * rate;
            int i = (int) x;
            if (i < 0 || i + 1 >= bass.length || beats.length == 0) return pulse;
            float f = (float) (x - i);
            pulse.bass = bass[i] * (1.0f - f) + bass[i + 1] * f;
            pulse.energy = energy[i] * (1.0f - f) + energy[i + 1] * f;
            if (t < beats[0]) return pulse;
            int lo = 0, hi = beats.length - 1;
            while (lo < hi) {
                int mid = (lo + hi + 1) / 2;
                if (beats[mid] <= t) lo = mid; else hi = mid - 1;
            }
            return pulseAt(t, pulse.bass, pulse.energy, beats, accents, lo, lo, 60.0 / tempo);
        }
    }

    // MARK: - Live analysis of the player's frames

    public static final class LiveAnalysis {
        private static final class Grid {
            double period, anchor;
            int anchorIndex, barPhase;
            Grid(double period, double anchor, int anchorIndex, int barPhase) {
                this.period = period; this.anchor = anchor; this.anchorIndex = anchorIndex; this.barPhase = barPhase;
            }
            int index(double t) { return anchorIndex + (int) Math.floor((t - anchor) / period + 1e-9); }
            double time(int k) { return anchor + (k - anchorIndex) * period; }
        }

        private static final double KEEP_SECONDS = 24.0, WINDOW_SECONDS = 10.0, INTERVAL = 1.0, LEAD = 2.0;
        private static final int MINIMUM_FRAMES = 210;

        public final double framesPerSecond;
        private final ArrayList<Double> times = new ArrayList<>();
        private final ArrayList<Float> bassDB = new ArrayList<>(), levelDB = new ArrayList<>(), flux = new ArrayList<>();
        private final ArrayList<Float> bass = new ArrayList<>(), energy = new ArrayList<>();
        private float[] bassRange, levelRange;
        private float bassValue, energyValue;
        private Grid grid;
        private double pendingPeriod;
        private int pendingCount;
        private double onsetStart;
        private float[] onsetValues;
        private double lastFitTime = Double.NEGATIVE_INFINITY;

        public LiveAnalysis(double framesPerSecond) { this.framesPerSecond = framesPerSecond; }

        public Double tempo() { return grid == null ? null : 60.0 / grid.period; }
        public boolean hasGrid() { return grid != null; }

        public void reset() {
            times.clear(); bassDB.clear(); levelDB.clear(); flux.clear(); bass.clear(); energy.clear();
            bassRange = null; levelRange = null;
            bassValue = 0.0f; energyValue = 0.0f;
            grid = null; pendingCount = 0; onsetValues = null;
            lastFitTime = Double.NEGATIVE_INFINITY;
        }

        public void append(List<FeatureFrame> frames) {
            double rate = framesPerSecond;
            for (FeatureFrame frame : frames) {
                if (!times.isEmpty()) {
                    double dt = frame.time - times.get(times.size() - 1);
                    if (dt <= 0.5 / rate || dt > 0.25) reset();
                }
                times.add(frame.time);
                bassDB.add(frame.bassDB);
                levelDB.add(frame.levelDB);
                flux.add(frame.flux);
                smoothPending();
            }
            int keep = (int) (KEEP_SECONDS * rate);
            if (times.size() > keep + 256) {
                int drop = times.size() - keep;
                times.subList(0, drop).clear();
                bassDB.subList(0, drop).clear();
                levelDB.subList(0, drop).clear();
                flux.subList(0, drop).clear();
                bass.subList(0, Math.min(drop, bass.size())).clear();
                energy.subList(0, Math.min(drop, energy.size())).clear();
            }
            if (!times.isEmpty() && times.get(times.size() - 1) - lastFitTime >= INTERVAL
                    && times.size() >= MINIMUM_FRAMES) {
                fit();
            }
        }

        private void smoothPending() {
            if (bassRange == null || levelRange == null) return;
            double rate = framesPerSecond;
            while (bass.size() < times.size()) {
                int i = bass.size();
                bassValue = smoothStep(bassValue, normalized(bassDB.get(i), bassRange[0], bassRange[1]),
                        0.02, 0.18, rate);
                energyValue = smoothStep(energyValue, normalized(levelDB.get(i), levelRange[0], levelRange[1]),
                        0.05, 0.4, rate);
                bass.add(bassValue);
                energy.add(energyValue);
            }
        }

        private static float[] toArray(List<Float> list, int from, int to) {
            float[] out = new float[to - from];
            for (int i = from; i < to; i++) out[i - from] = list.get(i);
            return out;
        }

        private static float[] toArray(List<Float> list) { return toArray(list, 0, list.size()); }

        private void fit() {
            double rate = framesPerSecond;
            int end = times.size();
            int start = Math.max(0, end - (int) (WINDOW_SECONDS * rate));
            double now = times.get(end - 1);
            lastFitTime = now;

            float[] newBassRange = range(toArray(bassDB));
            float[] newLevelRange = range(toArray(levelDB));
            if (bassRange != null && levelRange != null) {
                bassRange = new float[]{bassRange[0] + (newBassRange[0] - bassRange[0]) * 0.3f,
                        bassRange[1] + (newBassRange[1] - bassRange[1]) * 0.3f};
                levelRange = new float[]{levelRange[0] + (newLevelRange[0] - levelRange[0]) * 0.3f,
                        levelRange[1] + (newLevelRange[1] - levelRange[1]) * 0.3f};
            } else {
                bassRange = newBassRange;
                levelRange = newLevelRange;
                smoothPending();
            }

            float[] onset = onsetEnvelope(toArray(flux, start, end), rate);
            double windowStart = times.get(start);
            onsetStart = windowStart;
            onsetValues = onset;
            int lag = tempoLag(onset, rate);
            if (lag == 0) return;
            double[] comb = combFit(onset, lag);
            double period = comb[0] / rate;
            double anchor = windowStart + comb[1] / rate;
            boolean isNew = grid == null;
            updateGrid(period, anchor, Math.max(windowStart, now - LEAD));

            if (grid != null) {
                float[] sums = new float[4];
                int first = grid.index(windowStart) + 1;
                int last = grid.index(now);
                if (first <= last) {
                    for (int k = first; k <= last; k++) {
                        Integer i = frameIndex(grid.time(k));
                        if (i != null && i < bass.size()) sums[((k % 4) + 4) % 4] += bass.get(i);
                    }
                }
                int best = 0;
                for (int i = 1; i < 4; i++) if (sums[i] > sums[best]) best = i;
                if (isNew || sums[best] > sums[grid.barPhase] * 1.15f) grid.barPhase = best;
            }
        }

        private void updateGrid(double period, double anchor, double now) {
            if (grid == null) {
                grid = new Grid(period, anchor, 0, 0);
                pendingCount = 0;
                return;
            }
            int k = grid.index(now);
            double beat = grid.time(k);
            if (Math.abs(period / grid.period - 1.0) < 0.04) {
                double fitted = anchor + Math.round((beat - anchor) / period) * period;
                grid.period += (period - grid.period) * 0.3;
                grid.anchor = beat + (fitted - beat) * 0.3;
                grid.anchorIndex = k;
                pendingCount = 0;
            } else {
                if (pendingCount > 0 && Math.abs(period / pendingPeriod - 1.0) < 0.04) {
                    pendingPeriod = period;
                    pendingCount++;
                } else {
                    pendingPeriod = period;
                    pendingCount = 1;
                }
                if (pendingCount >= 2) {
                    double fitted = anchor + Math.floor((now - anchor) / period) * period;
                    grid = new Grid(period, fitted, k, grid.barPhase);
                    pendingCount = 0;
                }
            }
        }

        private Integer frameIndex(double t) {
            if (times.isEmpty() || t < times.get(0)) return null;
            int lo = 0, hi = times.size() - 1;
            while (lo < hi) {
                int mid = (lo + hi + 1) / 2;
                if (times.get(mid) <= t) lo = mid; else hi = mid - 1;
            }
            return lo;
        }

        private float strength(double t) {
            if (onsetValues == null) return 0.5f;
            double x = (t - onsetStart) * framesPerSecond;
            if (x < 0.0 || x >= onsetValues.length - 1) return 0.5f;
            float s = Math.max(onsetAt(onsetValues, x),
                    Math.max(onsetAt(onsetValues, x - 1), onsetAt(onsetValues, x + 1)));
            return Math.min(s, 1.0f);
        }

        /** Immutable read-only view for the UI thread: no locks while the worker re-fits the grid. */
        public Snapshot snapshot() {
            return new Snapshot(times, bass, energy, grid,
                    onsetValues == null ? null : onsetValues.clone(), onsetStart, framesPerSecond);
        }

        /** Null where nothing is known; the club must not run there. */
        public MusicPulse sample(double t) {
            Integer boxed = frameIndex(t);
            if (grid == null || boxed == null) return null;
            int i = boxed;
            if (i + 1 >= bass.size()) return null;
            float f = (float) Math.min(Math.max((t - times.get(i)) / Math.max(times.get(i + 1) - times.get(i), 1e-6), 0.0), 1.0);
            double bassAt = bass.get(i) * (1.0f - f) + bass.get(i + 1) * f;
            double energyAt = energy.get(i) * (1.0f - f) + energy.get(i + 1) * f;
            int k = grid.index(t);
            double first = times.get(0);
            double[] beatTimes = new double[3];
            float[] accents = new float[3];
            int count = 0;
            for (int j = k - 2; j <= k; j++) {
                double time = grid.time(j);
                if (time < first) continue;
                beatTimes[count] = time;
                accents[count] = accent(((j % 4) + 4) % 4 == grid.barPhase, strength(time));
                count++;
            }
            if (count == 0) {
                MusicPulse pulse = new MusicPulse();
                pulse.bass = bassAt;
                pulse.energy = energyAt;
                return pulse;
            }
            return pulseAt(t, bassAt, energyAt, Arrays.copyOf(beatTimes, count),
                    Arrays.copyOf(accents, count), count - 1, k, grid.period);
        }
    }

    /** Immutable copy of the live state; {@link #sample(double)} is lock-free and UI-thread safe. */
    public static final class Snapshot {
        private final double[] times;
        private final float[] bass, energy;
        private final double period, anchor;
        private final int anchorIndex, barPhase;
        private final boolean hasGrid;
        private final float[] onset;
        private final double onsetStart, rate;

        private Snapshot(List<Double> times, List<Float> bass, List<Float> energy, LiveAnalysis.Grid grid,
                         float[] onset, double onsetStart, double rate) {
            int n = Math.min(times.size(), Math.min(bass.size(), energy.size()));
            this.times = new double[n];
            this.bass = new float[n];
            this.energy = new float[n];
            for (int i = 0; i < n; i++) {
                this.times[i] = times.get(i);
                this.bass[i] = bass.get(i);
                this.energy[i] = energy.get(i);
            }
            hasGrid = grid != null;
            period = grid != null ? grid.period : 0.5;
            anchor = grid != null ? grid.anchor : 0.0;
            anchorIndex = grid != null ? grid.anchorIndex : 0;
            barPhase = grid != null ? grid.barPhase : 0;
            this.onset = onset;
            this.onsetStart = onsetStart;
            this.rate = rate;
        }

        public Double tempo() { return hasGrid ? 60.0 / period : null; }

        private int index(double t) { return anchorIndex + (int) Math.floor((t - anchor) / period + 1e-9); }
        private double beatTime(int k) { return anchor + (k - anchorIndex) * period; }

        private float strength(double t) {
            if (onset == null) return 0.5f;
            double x = (t - onsetStart) * rate;
            if (x < 0.0 || x >= onset.length - 1) return 0.5f;
            float s = Math.max(onsetAt(onset, x), Math.max(onsetAt(onset, x - 1), onsetAt(onset, x + 1)));
            return Math.min(s, 1.0f);
        }

        public boolean hasGrid() { return hasGrid && times.length >= 2; }
        public double firstTime() { return times.length > 0 ? times[0] : Double.NaN; }
        public double latestTime() { return times.length > 0 ? times[times.length - 1] : Double.NaN; }

        public MusicPulse sample(double t) {
            if (!hasGrid || times.length < 2 || t < times[0]) return null;
            int lo = 0, hi = times.length - 1;
            while (lo < hi) {
                int mid = (lo + hi + 1) / 2;
                if (times[mid] <= t) lo = mid; else hi = mid - 1;
            }
            int i = lo;
            if (i + 1 >= times.length) return null;
            float f = (float) Math.min(Math.max((t - times[i]) / Math.max(times[i + 1] - times[i], 1e-6), 0.0), 1.0);
            double bassAt = bass[i] * (1.0f - f) + bass[i + 1] * f;
            double energyAt = energy[i] * (1.0f - f) + energy[i + 1] * f;
            int k = index(t);
            double first = times[0];
            double[] beatTimes = new double[3];
            float[] accents = new float[3];
            int count = 0;
            for (int j = k - 2; j <= k; j++) {
                double time = beatTime(j);
                if (time < first) continue;
                beatTimes[count] = time;
                accents[count] = accent(((j % 4) + 4) % 4 == barPhase, strength(time));
                count++;
            }
            if (count == 0) {
                MusicPulse pulse = new MusicPulse();
                pulse.bass = bassAt;
                pulse.energy = energyAt;
                return pulse;
            }
            return pulseAt(t, bassAt, energyAt, Arrays.copyOf(beatTimes, count),
                    Arrays.copyOf(accents, count), count - 1, k, period);
        }
    }
}
