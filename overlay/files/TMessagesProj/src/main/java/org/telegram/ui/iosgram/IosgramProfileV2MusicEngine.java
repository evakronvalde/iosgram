package org.telegram.ui.iosgram;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.audiofx.Visualizer;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Choreographer;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;

/**
 * Port of Telegram-iOS 13.3 ProfileMusicPulseSource.swift, ProfileMusicIsland.swift,
 * and ProfileMusicClub.swift.
 *
 * Synchronizes multi-track peer SavedMusicList playback with MediaController, extracts
 * real-time audio pulse (bass, beat onsets, energy, outward shockwave ripple), drives
 * the 3-bar spring equalizer [12, 8, 4] -> dancing heights, and ramps Groove / Night Club
 * lighting at 60/120fps with zero idle frame callbacks when paused and settled.
 */
public final class IosgramProfileV2MusicEngine implements Choreographer.FrameCallback {

    public interface Listener {
        void onMusicEngineFrame(IosgramProfileV2MusicEngine engine);
        void onMusicTrackChanged(MessageObject track, int trackIndex, int totalCount, boolean playing);
    }

    private static final float BAR_SPRING_K = 380.0f;
    private static final float BAR_SPRING_C = 30.0f;
    private static final float RAMP_UP_TAU = 0.28f;
    private static final float RAMP_DOWN_TAU = 0.19f;
    private static final int MAX_HITS = 8;

    private final Listener listener;

    private MessagesController.SavedMusicList savedMusicList;
    private int selectedIndex;
    private long lastMatchedDocId;
    private boolean hasColorBackdrop;
    private boolean attached;
    private boolean frameScheduled;
    private long lastFrameNs;

    // Spring-driven 3 equalizer bar heights (in dp): [12, 8, 4] at rest
    private final float[] barHeightsDp = new float[]{12.0f, 8.0f, 4.0f};
    private final float[] barVelocities = new float[3];
    private final float[] barTargetsDp = new float[]{12.0f, 8.0f, 4.0f};

    // Real-time pulse & club state
    private boolean playing;
    private float progress;
    private float groove;   // 0..1 active on all profiles while playing
    private float night;    // 0..1 active on colored profiles while playing
    private float bass;     // 0..1 low-frequency envelope
    private float beat;     // 0..1 transient beat spike
    private float energy;   // 0..1 mid/high energy

    // Outward shockwave hit history for ProfileOrbitPulse.ripple(delay)
    private final float[] hitTimesSec = new float[MAX_HITS];
    private final float[] hitStrengths = new float[MAX_HITS];
    private int hitWriteIdx;
    private int hitCount;
    private float lastBeatTimeSec = -10.0f;
    private float prevFluxSample;
    private float smoothedPlayheadSec;
    private long lastPlayheadSyncMs;

    // Optional zero-prompt hardware Visualizer when RECORD_AUDIO is already granted
    private Visualizer visualizer;
    private byte[] fftBytes;
    private boolean visualizerTried;

    public IosgramProfileV2MusicEngine(Listener listener) {
        this.listener = listener;
    }

    public void setSavedMusicList(MessagesController.SavedMusicList list) {
        this.savedMusicList = list;
        syncWithMediaController(true);
    }

    public void setHasColorBackdrop(boolean hasColorBackdrop) {
        if (this.hasColorBackdrop != hasColorBackdrop) {
            this.hasColorBackdrop = hasColorBackdrop;
            ensureFrameLoopIfNeeded();
        }
    }

    public void onAttached() {
        if (!attached) {
            attached = true;
            lastFrameNs = 0L;
            syncWithMediaController(false);
            ensureFrameLoopIfNeeded();
        }
    }

    public void onDetached() {
        attached = false;
        stopFrameLoop();
        releaseVisualizer();
    }

    public int getTrackCount() {
        return savedMusicList != null && savedMusicList.list != null ? savedMusicList.list.size() : 0;
    }

    public int getSelectedIndex() {
        int count = getTrackCount();
        if (count <= 0) {
            return 0;
        }
        return Math.max(0, Math.min(selectedIndex, count - 1));
    }

    public MessageObject getDisplayTrack() {
        if (savedMusicList == null || savedMusicList.list == null || savedMusicList.list.isEmpty()) {
            return null;
        }
        MessageObject playingMsg = MediaController.getInstance().getPlayingMessageObject();
        if (playingMsg != null) {
            int idx = findTrackIndex(playingMsg);
            if (idx >= 0) {
                selectedIndex = idx;
                return savedMusicList.list.get(idx);
            }
        }
        int idx = getSelectedIndex();
        return savedMusicList.list.get(idx);
    }

    public boolean isPlaying() {
        return playing;
    }

    public float getProgress() {
        return progress;
    }

    public float getGroove() {
        return groove;
    }

    public float getNight() {
        return night;
    }

    public float getBass() {
        return bass;
    }

    public float getBeat() {
        return beat;
    }

    public float getEnergy() {
        return energy;
    }

    public float getBarHeightDp(int index) {
        if (index < 0 || index >= 3) {
            return 6.0f;
        }
        return barHeightsDp[index];
    }

    /**
     * Port of ProfileMusicClub.swift profileAvatarPulseScale:
     * avatar beats gently (up to +5% scale) on each music onset.
     */
    public float getAvatarPulseScale() {
        if (groove <= 0.001f) {
            return 1.0f;
        }
        float r = Math.max(0.0f, ripple(0.0f));
        return 1.0f + 0.05f * r * groove;
    }

    /**
     * Port of ProfileOrbit.swift ProfileOrbitPulse.ripple(delay:):
     * damped wave packet traveling outward from the avatar through the gift rings.
     */
    public float ripple(float delaySec) {
        if (hitCount <= 0) {
            return 0.0f;
        }
        float nowSec = nowSeconds();
        float sum = 0.0f;
        for (int i = 0; i < hitCount; i++) {
            int idx = (hitWriteIdx - 1 - i + MAX_HITS * 2) % MAX_HITS;
            float lag = nowSec - hitTimesSec[idx] - delaySec;
            if (lag <= 0.0f || lag >= 0.55f) {
                continue;
            }
            float wave = (float) (Math.exp(-lag / 0.32f) * Math.sin(lag * 13.0f)) * hitStrengths[idx];
            sum += wave;
        }
        return Math.max(-1.0f, Math.min(1.0f, sum));
    }

    public static String formatTrackLabel(MessageObject msg) {
        if (msg == null) {
            return "";
        }
        String performer = msg.getMusicAuthor();
        String title = msg.getMusicTitle();
        if (performer != null) {
            performer = performer.trim();
        }
        if (title != null) {
            title = title.trim();
        }
        if (!TextUtils.isEmpty(performer) && !TextUtils.isEmpty(title)) {
            return performer + " \u2022 " + title;
        }
        if (!TextUtils.isEmpty(title)) {
            return title;
        }
        if (!TextUtils.isEmpty(performer)) {
            return performer;
        }
        return "Audio";
    }

    public void syncWithMediaController(boolean notifyTrack) {
        MessageObject display = getDisplayTrack();
        MessageObject currentPlaying = MediaController.getInstance().getPlayingMessageObject();
        boolean matched = display != null && currentPlaying != null && isSameAudio(display, currentPlaying);
        boolean nowPlaying = matched && !MediaController.getInstance().isMessagePaused();

        if (matched) {
            progress = clamp01(currentPlaying.audioProgress);
            float rawSec = currentPlaying.audioProgressSec;
            double dur = currentPlaying.getDuration();
            if (dur > 0.1) {
                rawSec = (float) (progress * dur);
            }
            smoothedPlayheadSec = rawSec;
            lastPlayheadSyncMs = SystemClock.uptimeMillis();
        } else {
            progress = 0.0f;
        }

        long docId = getDocumentId(display);
        boolean trackChanged = docId != lastMatchedDocId || this.playing != nowPlaying;
        lastMatchedDocId = docId;
        this.playing = nowPlaying;

        if (nowPlaying) {
            maybeStartVisualizer();
        } else {
            releaseVisualizer();
        }

        if ((notifyTrack || trackChanged) && listener != null && display != null) {
            listener.onMusicTrackChanged(display, getSelectedIndex(), getTrackCount(), nowPlaying);
        }
        ensureFrameLoopIfNeeded();
    }

    public void togglePlayback() {
        if (savedMusicList == null || savedMusicList.list == null || savedMusicList.list.isEmpty()) {
            return;
        }
        MessageObject target = getDisplayTrack();
        if (target == null) {
            return;
        }
        MediaController mc = MediaController.getInstance();
        MessageObject current = mc.getPlayingMessageObject();
        if (current != null && isSameAudio(current, target)) {
            if (mc.isMessagePaused()) {
                mc.playMessage(current);
            } else {
                mc.pauseMessage(current);
            }
        } else {
            ArrayList<MessageObject> queue = new ArrayList<>(savedMusicList.list);
            mc.setPlaylist(queue, target, 0L);
        }
        syncWithMediaController(true);
    }

    public void playTrackAt(int index) {
        if (savedMusicList == null || savedMusicList.list == null || index < 0 || index >= savedMusicList.list.size()) {
            return;
        }
        selectedIndex = index;
        MessageObject target = savedMusicList.list.get(index);
        MediaController mc = MediaController.getInstance();
        MessageObject current = mc.getPlayingMessageObject();
        if (current != null && isSameAudio(current, target)) {
            if (mc.isMessagePaused()) {
                mc.playMessage(current);
            }
        } else {
            ArrayList<MessageObject> queue = new ArrayList<>(savedMusicList.list);
            mc.setPlaylist(queue, target, 0L);
        }
        syncWithMediaController(true);
    }

    public void skipTrack(int delta) {
        int count = getTrackCount();
        if (count <= 0) {
            return;
        }
        int next = (getSelectedIndex() + delta % count + count) % count;
        playTrackAt(next);
    }

    public void seekToFraction(float fraction) {
        float clamped = clamp01(fraction);
        MessageObject target = getDisplayTrack();
        if (target == null) {
            return;
        }
        MediaController mc = MediaController.getInstance();
        MessageObject current = mc.getPlayingMessageObject();
        if (current != null && isSameAudio(current, target)) {
            mc.seekToProgress(current, clamped);
            progress = clamped;
            double dur = current.getDuration();
            if (dur > 0.1) {
                smoothedPlayheadSec = (float) (clamped * dur);
                lastPlayheadSyncMs = SystemClock.uptimeMillis();
            }
            if (listener != null) {
                listener.onMusicEngineFrame(this);
            }
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        frameScheduled = false;
        if (!attached) {
            return;
        }
        float dt = lastFrameNs == 0L ? (1.0f / 60.0f) : ((frameTimeNanos - lastFrameNs) * 1.0e-9f);
        lastFrameNs = frameTimeNanos;
        dt = Math.max(1.0f / 240.0f, Math.min(0.05f, dt));

        stepAudioState(dt);
        stepSpringsAndEnvelopes(dt);

        if (listener != null) {
            listener.onMusicEngineFrame(this);
        }

        if (needsAnotherFrame()) {
            scheduleNextFrame();
        } else {
            lastFrameNs = 0L;
        }
    }

    private void stepAudioState(float dt) {
        MessageObject display = getDisplayTrack();
        MessageObject current = MediaController.getInstance().getPlayingMessageObject();
        boolean matched = display != null && current != null && isSameAudio(display, current);
        boolean nowPlaying = matched && !MediaController.getInstance().isMessagePaused();
        this.playing = nowPlaying;

        if (!nowPlaying) {
            if (!matched) {
                progress = 0.0f;
            } else {
                progress = clamp01(current.audioProgress);
            }
            bass += (0.0f - bass) * Math.min(1.0f, dt * 10.0f);
            beat += (0.0f - beat) * Math.min(1.0f, dt * 14.0f);
            energy += (0.0f - energy) * Math.min(1.0f, dt * 10.0f);
            prevFluxSample = 0.0f;
            return;
        }

        // Smooth playhead interpolation between MediaController's ~100ms progress ticks
        double dur = Math.max(0.0, current.getDuration());
        float rawFrac = clamp01(current.audioProgress);
        if (dur > 0.25) {
            float reportedSec = (float) (rawFrac * dur);
            long nowMs = SystemClock.uptimeMillis();
            if (Math.abs(reportedSec - smoothedPlayheadSec) > 0.38f || lastPlayheadSyncMs == 0L) {
                smoothedPlayheadSec = reportedSec;
            } else {
                smoothedPlayheadSec += dt;
                smoothedPlayheadSec += (reportedSec - smoothedPlayheadSec) * Math.min(1.0f, dt * 6.0f);
            }
            lastPlayheadSyncMs = nowMs;
            progress = clamp01((float) (smoothedPlayheadSec / dur));
        } else {
            smoothedPlayheadSec += dt;
            progress = rawFrac;
        }

        float nowSec = nowSeconds();
        boolean gotVisualizerSample = sampleHardwareVisualizer(nowSec);
        if (!gotVisualizerSample) {
            synthesizeTrackLockedPulse(current, smoothedPlayheadSec, nowSec, dt);
        }
    }

    private boolean sampleHardwareVisualizer(float nowSec) {
        if (visualizer == null || fftBytes == null) {
            return false;
        }
        try {
            if (!visualizer.getEnabled() || visualizer.getFft(fftBytes) != Visualizer.SUCCESS) {
                return false;
            }
            int n = fftBytes.length;
            if (n < 32) {
                return false;
            }
            // Bins 1..5 (~40..215 Hz): sub-bass + kick drum
            float lowSum = 0.0f;
            int lowBins = Math.min(6, n / 2);
            for (int k = 1; k < lowBins; k++) {
                float re = fftBytes[2 * k];
                float im = fftBytes[2 * k + 1];
                lowSum += (float) Math.hypot(re, im);
            }
            float rawBass = clamp01((lowSum / Math.max(1, lowBins - 1)) / 62.0f);

            // Bins 6..28 (~250..1200 Hz): snare/vocal/synth energy
            float midSum = 0.0f;
            int midEnd = Math.min(28, n / 2);
            for (int k = lowBins; k < midEnd; k++) {
                float re = fftBytes[2 * k];
                float im = fftBytes[2 * k + 1];
                midSum += (float) Math.hypot(re, im);
            }
            float rawMid = clamp01((midSum / Math.max(1, midEnd - lowBins)) / 36.0f);

            if (rawBass < 0.01f && rawMid < 0.01f) {
                // Silenced/restricted zero-filled visualizer buffer on some OEM builds -> use track-locked analyzer
                return false;
            }

            float flux = Math.max(0.0f, rawBass - prevFluxSample);
            prevFluxSample = rawBass * 0.72f + prevFluxSample * 0.28f;

            bass = bass * 0.55f + rawBass * 0.45f;
            energy = energy * 0.60f + clamp01(rawMid * 0.75f + rawBass * 0.35f) * 0.40f;
            beat = Math.max(beat * 0.82f, clamp01(flux * 2.4f));

            if (flux > 0.14f && (nowSec - lastBeatTimeSec) > 0.19f) {
                recordBeatHit(nowSec, clamp01(0.48f + flux * 1.6f));
            }
            return true;
        } catch (Throwable ignore) {
            releaseVisualizer();
            return false;
        }
    }

    private void synthesizeTrackLockedPulse(MessageObject track, float playheadSec, float nowSec, float dt) {
        long seed = getDocumentId(track);
        if (seed == 0L) {
            String label = formatTrackLabel(track);
            seed = label.hashCode() * 2654435761L;
        }
        // Derive natural tempo (106..134 BPM) + swing/groove signature per track
        int tempoBucket = (int) (Math.abs(seed ^ (seed >>> 17)) % 29L);
        float bpm = 106.0f + tempoBucket;
        float beats = playheadSec * (bpm / 60.0f);
        float beatFrac = beats - (float) Math.floor(beats);
        int beatIndex = (int) Math.floor(beats);

        // Read embedded 5-bit Telegram audio waveform envelope if available
        float waveEnv = 0.72f;
        TLRPC.Document doc = track.getDocument();
        if (doc != null && doc.attributes != null) {
            for (int i = 0, sz = doc.attributes.size(); i < sz; i++) {
                TLRPC.DocumentAttribute attr = doc.attributes.get(i);
                if (attr instanceof TLRPC.TL_documentAttributeAudio && attr.waveform != null && attr.waveform.length > 4) {
                    byte[] wf = attr.waveform;
                    int idx = Math.min(wf.length - 1, Math.max(0, Math.round(progress * (wf.length - 1))));
                    int amp = wf[idx] & 0xFF;
                    waveEnv = 0.38f + 0.62f * clamp01(amp / 63.0f);
                    break;
                }
            }
        }

        // Four-on-the-floor + syncopated offbeat accent pattern deterministic per track
        int barStep = ((beatIndex % 4) + 4) % 4;
        float stepAccent = (barStep == 0) ? 1.0f : (barStep == 2 ? 0.88f : 0.70f);
        float syncopation = (((seed >>> (barStep * 3)) & 3L) == 1L)
            ? (float) Math.exp(-Math.pow((beatFrac - 0.5f) / 0.11f, 2.0)) * 0.52f
            : 0.0f;

        float kick = (float) Math.exp(-beatFrac * 5.8f) * stepAccent * waveEnv;
        float subSwell = (0.30f + 0.24f * (float) Math.sin(beats * Math.PI)) * waveEnv;
        float hiHat = (0.32f + 0.34f * Math.abs((float) Math.sin(beats * Math.PI * 2.0))) * waveEnv;

        float targetBass = clamp01(kick * 0.82f + subSwell * 0.42f + syncopation * 0.45f);
        float targetEnergy = clamp01(hiHat * 0.65f + kick * 0.35f + syncopation * 0.40f);

        float flux = Math.max(0.0f, targetBass - prevFluxSample);
        prevFluxSample = targetBass;

        bass += (targetBass - bass) * Math.min(1.0f, dt * 18.0f);
        energy += (targetEnergy - energy) * Math.min(1.0f, dt * 14.0f);
        beat = Math.max(beat * (float) Math.exp(-dt * 7.5f), clamp01(kick * 0.95f + syncopation * 0.6f));

        if ((beatFrac < 0.14f || flux > 0.18f) && (nowSec - lastBeatTimeSec) > Math.max(0.22f, 45.0f / bpm)) {
            recordBeatHit(nowSec, clamp01(0.55f + 0.45f * stepAccent * waveEnv));
        }
    }

    private void recordBeatHit(float nowSec, float strength) {
        lastBeatTimeSec = nowSec;
        hitTimesSec[hitWriteIdx] = nowSec;
        hitStrengths[hitWriteIdx] = strength;
        hitWriteIdx = (hitWriteIdx + 1) % MAX_HITS;
        if (hitCount < MAX_HITS) {
            hitCount++;
        }
    }

    private void stepSpringsAndEnvelopes(float dt) {
        float grooveTarget = playing ? 1.0f : 0.0f;
        float grooveTau = playing ? RAMP_UP_TAU : RAMP_DOWN_TAU;
        groove += (grooveTarget - groove) * (1.0f - (float) Math.exp(-dt / grooveTau));
        if (!playing && groove < 0.0015f) {
            groove = 0.0f;
        }

        float nightTarget = (playing && hasColorBackdrop) ? 1.0f : 0.0f;
        float nightTau = nightTarget > night ? RAMP_UP_TAU : RAMP_DOWN_TAU;
        night += (nightTarget - night) * (1.0f - (float) Math.exp(-dt / nightTau));
        if (nightTarget == 0.0f && night < 0.0015f) {
            night = 0.0f;
        }

        computeBarTargets(barTargetsDp);
        // Sub-step semi-implicit Euler for unconditionally stable k=380, c=30 spring
        int steps = dt > 0.018f ? 2 : 1;
        float h = dt / steps;
        for (int s = 0; s < steps; s++) {
            for (int i = 0; i < 3; i++) {
                float force = -BAR_SPRING_K * (barHeightsDp[i] - barTargetsDp[i]) - BAR_SPRING_C * barVelocities[i];
                barVelocities[i] += force * h;
                barHeightsDp[i] += barVelocities[i] * h;
            }
        }
    }

    /**
     * Port of ProfileMusicIsland.swift profileMusicBarTargets:
     * - Paused: [12, 8, 4] stepped triangle bars
     * - Playing: 9Hz stepped targets driven by bass, beat, and energy in [3..12]pt.
     */
    private void computeBarTargets(float[] out) {
        if (!playing) {
            out[0] = 12.0f;
            out[1] = 8.0f;
            out[2] = 4.0f;
            return;
        }
        long step = (long) Math.floor(nowSeconds() * 9.0f);
        float n0 = hash01(step * 31L + 1L);
        float n1 = hash01(step * 37L + 2L);
        float n2 = hash01(step * 43L + 3L);

        float drive0 = clamp01(0.24f + bass * 0.56f + beat * 0.28f * (0.5f + 0.5f * n0) + 0.16f * n0);
        float drive1 = clamp01(0.30f + energy * 0.48f + beat * 0.34f + 0.22f * n1);
        float drive2 = clamp01(0.20f + energy * 0.52f + bass * 0.22f + 0.26f * n2);

        out[0] = 3.2f + 8.8f * drive0;
        out[1] = 3.2f + 8.8f * drive1;
        out[2] = 3.2f + 8.8f * drive2;
    }

    private boolean needsAnotherFrame() {
        if (playing || groove > 0.002f || night > 0.002f) {
            return true;
        }
        for (int i = 0; i < 3; i++) {
            if (Math.abs(barHeightsDp[i] - barTargetsDp[i]) > 0.05f || Math.abs(barVelocities[i]) > 0.2f) {
                return true;
            }
        }
        return false;
    }

    private void ensureFrameLoopIfNeeded() {
        if (attached && !frameScheduled && needsAnotherFrame()) {
            scheduleNextFrame();
        }
    }

    private void scheduleNextFrame() {
        if (!frameScheduled && attached) {
            frameScheduled = true;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    private void stopFrameLoop() {
        if (frameScheduled) {
            frameScheduled = false;
            Choreographer.getInstance().removeFrameCallback(this);
        }
    }

    private void maybeStartVisualizer() {
        if (visualizer != null || visualizerTried) {
            return;
        }
        visualizerTried = true;
        Context ctx = ApplicationLoader.applicationContext;
        if (ctx == null || ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        try {
            Visualizer v = new Visualizer(0);
            int[] range = Visualizer.getCaptureSizeRange();
            int size = range != null && range.length > 0 ? Math.max(128, Math.min(256, range[1])) : 128;
            v.setCaptureSize(size);
            v.setEnabled(true);
            fftBytes = new byte[size];
            visualizer = v;
        } catch (Throwable ignore) {
            releaseVisualizer();
        }
    }

    private void releaseVisualizer() {
        if (visualizer != null) {
            try {
                visualizer.setEnabled(false);
                visualizer.release();
            } catch (Throwable ignore) {
            }
            visualizer = null;
        }
    }

    private int findTrackIndex(MessageObject target) {
        if (savedMusicList == null || savedMusicList.list == null || target == null) {
            return -1;
        }
        for (int i = 0, sz = savedMusicList.list.size(); i < sz; i++) {
            if (isSameAudio(savedMusicList.list.get(i), target)) {
                return i;
            }
        }
        return -1;
    }

    public static boolean isSameAudio(MessageObject a, MessageObject b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        long docA = getDocumentId(a);
        long docB = getDocumentId(b);
        if (docA != 0L && docA == docB) {
            return true;
        }
        return a.getId() != 0 && a.getId() == b.getId() && a.getDialogId() == b.getDialogId();
    }

    private static long getDocumentId(MessageObject msg) {
        if (msg == null) {
            return 0L;
        }
        TLRPC.Document doc = msg.getDocument();
        return doc != null ? doc.id : 0L;
    }

    private static float nowSeconds() {
        return (SystemClock.uptimeMillis() & 0x3FFFFFFFL) * 0.001f;
    }

    private static float hash01(long x) {
        long z = x * 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z = z ^ (z >>> 31);
        return ((z >>> 40) & 0xFFFFFFL) / (float) 0x1000000L;
    }

    private static float clamp01(float v) {
        return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v);
    }
}
