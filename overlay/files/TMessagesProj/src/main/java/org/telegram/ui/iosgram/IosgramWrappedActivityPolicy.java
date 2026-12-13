package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Forward-only foreground channel observation. Observation time is never replaced with a post date and no event is
 * synthesized for history loaded before the collector existed. Pure state machine for deterministic JVM fixtures.
 */
public final class IosgramWrappedActivityPolicy {
    public static final long OPEN_DWELL_MS = 1_000L;
    public static final long IMPRESSION_DWELL_MS = 2_000L;
    public static final float MIN_VISIBLE_RATIO = 0.50f;
    public static final long OPEN_DEDUPE_SECONDS = 60L;
    public static final long IMPRESSION_DEDUPE_SECONDS = 10L * 60L;
    public static final int MAX_CANDIDATES = 64;
    public static final int MAX_RECORDED_PER_SESSION = 2048;
    public static final String SOURCE_CHAT_FOREGROUND = "chat_foreground_v1";

    private IosgramWrappedActivityPolicy() {}

    public static long dedupeWindowSeconds(String eventType) {
        if ("channel_open".equals(eventType)) return OPEN_DEDUPE_SECONDS;
        if ("post_impression".equals(eventType)) return IMPRESSION_DEDUPE_SECONDS;
        return 0L;
    }

    public static final class Event {
        public final String eventType;
        public final long channelId;
        public final int postId;
        public final long observedAtSec;
        public final String source;

        Event(String eventType, long channelId, int postId, long observedAtSec) {
            this.eventType = eventType;
            this.channelId = channelId;
            this.postId = postId;
            this.observedAtSec = observedAtSec;
            this.source = SOURCE_CHAT_FOREGROUND;
        }
    }

    private static final class Candidate {
        long firstSettledMs;
        long lastSeenSequence;
    }

    public static final class Session {
        private long channelId;
        private long openSinceMs = -1L;
        private boolean openRecorded;
        private long sequence;
        private final HashMap<Integer, Candidate> candidates = new HashMap<>();
        private final HashSet<Integer> recordedPosts = new HashSet<>();

        /** Ends the foreground session. A later resume may legitimately record another open/impression. */
        public void pause() {
            openSinceMs = -1L;
            openRecorded = false;
            candidates.clear();
            recordedPosts.clear();
        }

        public int trackedCandidateCount() { return candidates.size(); }
        public int recordedPostCount() { return recordedPosts.size(); }

        /**
         * Samples only currently attached post cells. Scrolling, overlays, background and insufficient visibility reset
         * continuous dwell, but do not turn an already observed post into a second impression in the same session.
         */
        public List<Event> sample(long nextChannelId, int[] postIds, float[] visibleRatios, int count,
                                  boolean foreground, boolean settled, long elapsedMs, long wallMs) {
            if (!foreground || nextChannelId <= 0L || elapsedMs < 0L || wallMs <= 0L) {
                openSinceMs = -1L;
                candidates.clear();
                return Collections.emptyList();
            }
            if (channelId != nextChannelId) {
                channelId = nextChannelId;
                pause();
            }
            if (openSinceMs < 0L) openSinceMs = elapsedMs;
            final long seq = ++sequence;
            final int safeCount = postIds == null || visibleRatios == null ? 0
                : Math.max(0, Math.min(count, Math.min(postIds.length, visibleRatios.length)));
            if (!settled) candidates.clear();
            else {
                for (int i = 0; i < safeCount; i++) {
                    final int postId = postIds[i];
                    final float ratio = visibleRatios[i];
                    if (postId <= 0 || Float.isNaN(ratio) || ratio < MIN_VISIBLE_RATIO || recordedPosts.contains(postId)) continue;
                    Candidate candidate = candidates.get(postId);
                    if (candidate == null) {
                        if (candidates.size() >= MAX_CANDIDATES) continue;
                        candidate = new Candidate();
                        candidate.firstSettledMs = elapsedMs;
                        candidates.put(postId, candidate);
                    }
                    candidate.lastSeenSequence = seq;
                }
                final Iterator<Map.Entry<Integer, Candidate>> it = candidates.entrySet().iterator();
                while (it.hasNext()) {
                    if (it.next().getValue().lastSeenSequence != seq) it.remove();
                }
            }
            final ArrayList<Event> out = new ArrayList<>(2);
            final long observedAtSec = wallMs / 1000L;
            if (!openRecorded && elapsedMs - openSinceMs >= OPEN_DWELL_MS) {
                openRecorded = true;
                out.add(new Event("channel_open", channelId, 0, observedAtSec));
            }
            if (settled && recordedPosts.size() < MAX_RECORDED_PER_SESSION) {
                for (int i = 0; i < safeCount && recordedPosts.size() < MAX_RECORDED_PER_SESSION; i++) {
                    final int postId = postIds[i];
                    final Candidate candidate = candidates.get(postId);
                    if (candidate == null || candidate.lastSeenSequence != seq
                        || elapsedMs - candidate.firstSettledMs < IMPRESSION_DWELL_MS) continue;
                    recordedPosts.add(postId);
                    candidates.remove(postId);
                    out.add(new Event("post_impression", channelId, postId, observedAtSec));
                }
            }
            return out;
        }
    }
}
