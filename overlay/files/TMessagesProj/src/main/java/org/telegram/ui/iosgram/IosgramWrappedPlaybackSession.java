package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure qualified-play state machine. Listened milliseconds are focused wall-clock time derived from monotonic media
 * deltas divided by playback speed. Pauses, focus loss/ducking, timer stalls and seeks never count.
 */
public final class IosgramWrappedPlaybackSession {
    public static final long RESUME_WINDOW_MS = 10 * 60_000L;
    private static final long MAX_SAMPLE_GAP_MS = 2_000L;
    private static final long PERSIST_STEP_MS = 15_000L;

    public static final class Event {
        public final String sessionId, trackKey, origin;
        public final long listenedMs, qualifiedAtWallMs, observedAtWallMs;
        public final int durationSec;
        public final boolean newlyQualified;

        Event(String sessionId, String trackKey, String origin, long listenedMs, long qualifiedAtWallMs, long observedAtWallMs,
              int durationSec, boolean newlyQualified) {
            this.sessionId = sessionId; this.trackKey = trackKey; this.origin = origin;
            this.listenedMs = listenedMs; this.qualifiedAtWallMs = qualifiedAtWallMs; this.observedAtWallMs = observedAtWallMs;
            this.durationSec = durationSec; this.newlyQualified = newlyQualified;
        }
    }

    private static final class Active {
        String sessionId, key, origin;
        int durationSec;
        long durationMs, lastSampleElapsedMs, lastActiveElapsedMs, lastPositionMs;
        long listenedMs, persistedMs, qualifiedAtWallMs;
        boolean qualified, playing, focused, baselineValid, explicitSeek;
    }

    private final int account;
    private long sequence;
    private Active active;

    public IosgramWrappedPlaybackSession(int account) { this.account = account; }

    /** Explicit new-play request. Unlike resume, replaying the same track always receives a fresh session id. */
    public synchronized List<Event> start(String trackKey, String origin, long durationMs, long positionMs,
                                          long elapsedMs, long wallMs, boolean focused) {
        List<Event> out = new ArrayList<>(2);
        Event end = finishActive(wallMs); if (end != null) out.add(end);
        startNew(trackKey, origin, durationMs, positionMs, elapsedMs, focused, true);
        return out;
    }

    /** Explicit resume from pause/focus loss; an inactive gap over ten minutes starts a new session. */
    public synchronized List<Event> resume(String trackKey, String origin, long durationMs, long positionMs,
                                           long elapsedMs, long wallMs, boolean focused) {
        if (!valid(trackKey, origin)) return Collections.emptyList();
        List<Event> out = new ArrayList<>(2);
        if (active == null || !active.key.equals(trackKey) || elapsedMs < active.lastSampleElapsedMs
            || elapsedMs - active.lastActiveElapsedMs > RESUME_WINDOW_MS) {
            Event end = finishActive(wallMs); if (end != null) out.add(end);
            startNew(trackKey, origin, durationMs, positionMs, elapsedMs, focused, true);
            return out;
        }
        updateDuration(active, durationMs);
        active.playing = true; active.focused = focused;
        resetBaseline(active, positionMs, elapsedMs);
        Event progress = maybePersist(wallMs, false); if (progress != null) out.add(progress);
        return out;
    }

    /** Counts only the short focused interval since the preceding sample, then enters paused state. */
    public synchronized List<Event> pause(long durationMs, long positionMs, long elapsedMs, long wallMs, boolean hadFocus) {
        return pause(durationMs, positionMs, elapsedMs, wallMs, hadFocus, 1.0f);
    }
    public synchronized List<Event> pause(long durationMs, long positionMs, long elapsedMs, long wallMs, boolean hadFocus, float speed) {
        if (active == null) return Collections.emptyList();
        return transitionToInactive(durationMs, positionMs, elapsedMs, wallMs, hadFocus, true, speed);
    }

    /** Ducking is not full focus and therefore not counted. Gaining focus resets the media baseline. */
    public synchronized List<Event> focusChanged(long durationMs, long positionMs, long elapsedMs, long wallMs, boolean hasFullFocus) {
        return focusChanged(durationMs, positionMs, elapsedMs, wallMs, hasFullFocus, 1.0f);
    }
    public synchronized List<Event> focusChanged(long durationMs, long positionMs, long elapsedMs, long wallMs, boolean hasFullFocus, float speed) {
        if (active == null) return Collections.emptyList();
        if (!hasFullFocus) return transitionToInactive(durationMs, positionMs, elapsedMs, wallMs, active.focused, false, speed);
        updateDuration(active, durationMs);
        active.focused = true;
        resetBaseline(active, positionMs, elapsedMs);
        return Collections.emptyList();
    }

    /** A seek establishes a new baseline; neither backwards nor forward media jumps become listening time. */
    public synchronized List<Event> seek(long durationMs, long targetPositionMs, long elapsedMs, long wallMs) {
        if (active == null) return Collections.emptyList();
        updateDuration(active, durationMs);
        active.explicitSeek = true;
        resetBaseline(active, targetPositionMs, elapsedMs);
        return Collections.emptyList();
    }

    /** Compatibility timer entry point at 1× speed. */
    public synchronized List<Event> sample(String trackKey, String origin, long durationMs, long positionMs,
                                           long elapsedMs, long wallMs, boolean playing, boolean focused) {
        return sample(trackKey, origin, durationMs, positionMs, elapsedMs, wallMs, playing, focused, 1.0f);
    }

    public synchronized List<Event> sample(String trackKey, String origin, long durationMs, long positionMs,
                                           long elapsedMs, long wallMs, boolean playing, boolean focused, float playbackSpeed) {
        if (!valid(trackKey, origin)) return Collections.emptyList();
        List<Event> out = new ArrayList<>(2);
        if (active != null && (!active.key.equals(trackKey) || elapsedMs < active.lastSampleElapsedMs
            || (!playing || !focused || !active.playing || !active.focused)
                && elapsedMs - active.lastActiveElapsedMs > RESUME_WINDOW_MS)) {
            Event end = finishActive(wallMs); if (end != null) out.add(end);
        }
        if (active == null) {
            startNew(trackKey, origin, durationMs, positionMs, elapsedMs, focused, playing);
            return out;
        }
        updateDuration(active, durationMs);
        long safePosition = Math.max(0L, positionMs);
        long gap = elapsedMs - active.lastSampleElapsedMs;
        boolean continuous = playing && focused && active.playing && active.focused && active.baselineValid;
        boolean naturalReplay = continuous && !active.explicitSeek && gap > 0 && gap <= MAX_SAMPLE_GAP_MS
            && active.durationMs > 0 && active.lastPositionMs >= active.durationMs * 9L / 10L
            && safePosition <= active.durationMs / 10L && safePosition < active.lastPositionMs;
        if (naturalReplay) {
            Event end = finishActive(wallMs); if (end != null) out.add(end);
            startNew(trackKey, origin, durationMs, positionMs, elapsedMs, focused, true);
            return out;
        }
        if (continuous) accumulate(active, safePosition, elapsedMs, playbackSpeed);
        if (playing && focused) {
            if (!active.playing || !active.focused) resetBaseline(active, positionMs, elapsedMs);
            active.lastActiveElapsedMs = elapsedMs;
        } else {
            // A pause/focus-loss sample may include the final sub-second of focused playback, but never the inactive gap.
            if (active.playing && active.focused && active.baselineValid) accumulate(active, safePosition, elapsedMs, playbackSpeed);
        }
        active.playing = playing; active.focused = focused;
        active.lastSampleElapsedMs = elapsedMs;
        if (positionMs >= 0) { active.lastPositionMs = safePosition; active.baselineValid = true; }
        else active.baselineValid = false;
        active.explicitSeek = false;
        Event progress = maybePersist(wallMs, false); if (progress != null) out.add(progress);
        return out;
    }

    /** Stop flushes the final focused fraction and closes; repeated close is idempotent. */
    public synchronized List<Event> stop(long durationMs, long positionMs, long elapsedMs, long wallMs, boolean hadFocus) {
        return stop(durationMs, positionMs, elapsedMs, wallMs, hadFocus, 1.0f);
    }
    public synchronized List<Event> stop(long durationMs, long positionMs, long elapsedMs, long wallMs, boolean hadFocus, float speed) {
        List<Event> out = new ArrayList<>(2);
        if (active != null && active.playing && active.focused && hadFocus) {
            updateDuration(active, durationMs);
            if (active.baselineValid) accumulate(active, Math.max(0L, positionMs), elapsedMs, speed);
            active.lastSampleElapsedMs = elapsedMs;
        }
        Event end = finishActive(wallMs); if (end != null) out.add(end);
        return out;
    }

    public synchronized List<Event> close(long wallMs) {
        Event event = finishActive(wallMs);
        return event != null ? Collections.singletonList(event) : Collections.<Event>emptyList();
    }

    public synchronized void clear() { active = null; }

    private List<Event> transitionToInactive(long durationMs, long positionMs, long elapsedMs, long wallMs,
                                             boolean countFinalFraction, boolean pause, float speed) {
        updateDuration(active, durationMs);
        if (countFinalFraction && active.playing && active.focused && active.baselineValid) {
            accumulate(active, Math.max(0L, positionMs), elapsedMs, speed);
            active.lastActiveElapsedMs = elapsedMs;
        }
        if (pause) active.playing = false;
        active.focused = false;
        resetBaseline(active, positionMs, elapsedMs);
        Event event = maybePersist(wallMs, false);
        return event != null ? Collections.singletonList(event) : Collections.<Event>emptyList();
    }

    private void startNew(String key, String origin, long durationMs, long positionMs, long elapsedMs,
                          boolean focused, boolean playing) {
        active = new Active();
        active.sessionId = account + ":" + elapsedMs + ":" + (++sequence);
        active.key = key; active.origin = origin == null ? "PLAYER" : origin;
        updateDuration(active, durationMs);
        active.focused = focused; active.playing = playing;
        active.lastActiveElapsedMs = elapsedMs;
        resetBaseline(active, positionMs, elapsedMs);
    }

    private static void resetBaseline(Active a, long positionMs, long elapsedMs) {
        a.lastSampleElapsedMs = elapsedMs;
        a.lastPositionMs = Math.max(0L, positionMs);
        a.baselineValid = positionMs >= 0;
    }

    private static void updateDuration(Active a, long durationMs) {
        // Metadata backfill from unknown (0) is valid; a later unknown sample never erases a known duration.
        if (durationMs > 0) { a.durationMs = durationMs; a.durationSec = seconds(durationMs); }
    }

    private static void accumulate(Active a, long positionMs, long elapsedMs, float speedValue) {
        long gap = elapsedMs - a.lastSampleElapsedMs;
        if (gap <= 0 || gap > MAX_SAMPLE_GAP_MS) return;
        double speed = speedValue >= 0.25f && speedValue <= 4.0f ? speedValue : 1.0;
        long mediaDelta = positionMs - a.lastPositionMs;
        long plausible = (long) Math.ceil(gap * speed * 1.75 + 500.0);
        if (mediaDelta <= 0 || mediaDelta > plausible) return;
        // Position jitter can run slightly ahead of the monotonic clock; never credit more than plausible wall time.
        long wallDelta = Math.min(gap + 250L, (long) Math.floor(mediaDelta / speed));
        if (wallDelta > 0) a.listenedMs += wallDelta;
    }

    private Event finishActive(long wallMs) {
        if (active == null) return null;
        Event event = maybePersist(wallMs, true);
        active = null;
        return event;
    }

    private Event maybePersist(long wallMs, boolean closing) {
        long threshold = qualificationThresholdMs(active.durationMs);
        boolean newly = false;
        if (!active.qualified && active.listenedMs >= threshold) {
            active.qualified = true; active.qualifiedAtWallMs = wallMs; newly = true;
        }
        if (!active.qualified || !newly && active.listenedMs - active.persistedMs < PERSIST_STEP_MS
            && !(closing && active.listenedMs > active.persistedMs)) return null;
        active.persistedMs = active.listenedMs;
        return new Event(active.sessionId, active.key, active.origin, active.listenedMs,
            active.qualifiedAtWallMs, wallMs, active.durationSec, newly);
    }

    public static long qualificationThresholdMs(long durationMs) {
        return durationMs > 0 ? Math.min(30_000L, (durationMs + 1L) / 2L) : Long.MAX_VALUE;
    }

    private static boolean valid(String key, String origin) {
        return key != null && !key.isEmpty() && !"WRAPPED_PREVIEW".equals(origin);
    }

    private static int seconds(long ms) { return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, (ms + 999L) / 1000L)); }
}
