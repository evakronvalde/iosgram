package org.telegram.ui.iosgram;

import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;

import java.util.Arrays;
import java.util.List;

/**
 * Owns the background PCM feature extraction and live beat analysis for the open profile.
 * The audio thread only enqueues copied PCM; the worker runs the 2048-Hann FFT and the grid fits;
 * the UI reads an immutable {@link IosgramProfileV2MusicAnalysis.Snapshot} without locks.
 * Mirrors Telegram-iOS ProfileMusicPulseSource (including onAnalysis wake callback).
 */
public final class IosgramProfileMusicEngine implements IosgramMusicPcmTap.Sink {
    private static final IosgramProfileMusicEngine INSTANCE = new IosgramProfileMusicEngine();
    private static final long RECENT_PCM_WINDOW_MS = 750L;
    private static final double WORKER_LAG_TOLERANCE_SEC = 0.65;

    public static IosgramProfileMusicEngine getInstance() { return INSTANCE; }

    private final Object lock = new Object();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Handler worker;
    private int attachments;
    private volatile IosgramProfileV2MusicAnalysis.Snapshot snapshot;
    private volatile long lastPcmUptimeMs;
    private volatile Runnable onAnalysisListener;

    private IosgramProfileV2MusicAnalysis.Extractor extractor;
    private IosgramProfileV2MusicAnalysis.LiveAnalysis live;
    private boolean hadGrid;

    private IosgramProfileMusicEngine() {}

    public void setOnAnalysisListener(Runnable listener) {
        onAnalysisListener = listener;
    }

    public boolean isAttached() {
        synchronized (lock) { return attachments > 0; }
    }

    public boolean hasRecentPcm() {
        long last = lastPcmUptimeMs;
        return last > 0L && (SystemClock.uptimeMillis() - last) <= RECENT_PCM_WINDOW_MS;
    }

    public void attach() {
        synchronized (lock) {
            attachments++;
            if (attachments == 1) {
                thread = new HandlerThread("profile-v2-music", android.os.Process.THREAD_PRIORITY_AUDIO);
                thread.start();
                worker = new Handler(thread.getLooper());
                IosgramMusicPcmTap.setSink(this);
            }
        }
    }

    public void release() {
        synchronized (lock) {
            if (attachments == 0) return;
            attachments--;
            if (attachments == 0) {
                if (IosgramMusicPcmTap.hasSink()) IosgramMusicPcmTap.setSink(null);
                snapshot = null;
                lastPcmUptimeMs = 0L;
                hadGrid = false;
                if (worker != null) worker.removeCallbacksAndMessages(null);
                if (thread != null) thread.quitSafely();
                thread = null;
                worker = null;
                extractor = null;
                live = null;
            }
        }
    }

    /**
     * Latest analysed pulse at the player's own clock (seconds); null until ~2.3 s of music is known.
     * Allows a bounded 0.65 s tail tolerance only while PCM is actively arriving so slight
     * flush/worker clock drift never flickers the club lights off mid-track.
     */
    public IosgramProfileV2MusicAnalysis.MusicPulse sampleAt(double positionSeconds) {
        IosgramProfileV2MusicAnalysis.Snapshot current = snapshot;
        if (current == null || !current.hasGrid()) return null;
        IosgramProfileV2MusicAnalysis.MusicPulse exact = current.sample(positionSeconds);
        if (exact != null) return exact;
        if (!hasRecentPcm()) return null;
        double latest = current.latestTime();
        if (positionSeconds >= latest && positionSeconds <= latest + WORKER_LAG_TOLERANCE_SEC) {
            double clamped = latest - 0.001;
            if (clamped >= current.firstTime()) {
                return current.sample(clamped);
            }
        }
        return null;
    }

    public Double tempo() {
        IosgramProfileV2MusicAnalysis.Snapshot current = snapshot;
        return current == null ? null : current.tempo();
    }

    public void clear() {
        snapshot = null;
        lastPcmUptimeMs = 0L;
        hadGrid = false;
        Handler h;
        synchronized (lock) { h = worker; }
        if (h != null) {
            h.removeCallbacksAndMessages(null);
            h.post(this::resetWorker);
        }
    }

    @Override
    public void onReset(double positionSeconds) {
        clear();
    }

    private void resetWorker() {
        extractor = null;
        live = null;
        hadGrid = false;
    }

    @Override
    public void onPcm(short[] interleaved, int count, int channels, int sampleRate, double startTimeSeconds) {
        final short[] copy = Arrays.copyOf(interleaved, count);
        lastPcmUptimeMs = SystemClock.uptimeMillis();
        Handler h;
        synchronized (lock) { h = worker; }
        if (h == null) return;
        h.post(() -> process(copy, channels, sampleRate, startTimeSeconds));
    }

    private void process(short[] samples, int channels, int sampleRate, double startTimeSeconds) {
        if (extractor == null || extractor.sampleRate != sampleRate || live == null) {
            extractor = new IosgramProfileV2MusicAnalysis.Extractor(sampleRate);
            extractor.reset(startTimeSeconds);
            live = new IosgramProfileV2MusicAnalysis.LiveAnalysis(extractor.framesPerSecond);
            hadGrid = false;
        }
        List<IosgramProfileV2MusicAnalysis.FeatureFrame> frames =
                extractor.appendInt16(samples, 0, samples.length, channels);
        if (frames.isEmpty()) return;
        live.append(frames);
        if (live.hasGrid()) {
            snapshot = live.snapshot();
            if (!hadGrid) {
                hadGrid = true;
                Runnable listener = onAnalysisListener;
                if (listener != null) {
                    mainHandler.post(listener);
                }
            }
        }
    }
}
