package org.telegram.ui.iosgram;

/** Pure checkpoint/deadline policy shared by Android collectors and JVM race/exhaustion fixtures. */
public final class IosgramWrappedSyncPolicy {
    public static final long MAX_INLINE_FLOOD_SLEEP_MS = 10L * 60_000L;
    public static final long CURRENT_YEAR_REACTION_CYCLE_MS = 24L * 3_600_000L;
    public static final long PAST_YEAR_REACTION_CYCLE_MS = 30L * CURRENT_YEAR_REACTION_CYCLE_MS;

    private IosgramWrappedSyncPolicy() {}

    public static boolean isRunWriteAllowed(int activeEpoch, int currentEpoch,
                                            int activeGeneration, int currentGeneration) {
        return activeEpoch != 0 && activeEpoch == currentEpoch && activeGeneration == currentGeneration;
    }

    /** Total, un-capped server wait with +1s clock-skew guard and monotonic process deadline. */
    public static long floodDeadlineMs(long nowMs, long previousDeadlineMs, int serverSeconds) {
        final long waitSec = Math.max(1L, serverSeconds) + 1L;
        final long delta = waitSec > Long.MAX_VALUE / 1000L ? Long.MAX_VALUE : waitSec * 1000L;
        final long candidate = nowMs > Long.MAX_VALUE - delta ? Long.MAX_VALUE : nowMs + delta;
        return Math.max(previousDeadlineMs, candidate);
    }

    /** Numeric epoch equality alone is insufficient after restart: the worker must still own the active token. */
    public static boolean isPermitWriteAllowed(Object workerPermit, Object activePermit,
                                               int workerEpoch, int currentEpoch,
                                               int workerGeneration, int currentGeneration,
                                               boolean cancelled) {
        return workerPermit != null && workerPermit == activePermit && !cancelled
            && isRunWriteAllowed(workerEpoch, currentEpoch, workerGeneration, currentGeneration);
    }

    public static boolean requiresFullStoryWalk(boolean explicitFullBackfill, boolean backfillDone, int offsetId) {
        return explicitFullBackfill || !backfillDone || offsetId > 0;
    }

    public static int storyResumeOffset(boolean explicitFullBackfill, boolean backfillDone,
                                        int persistedOffset, long persistedScanId) {
        final int offset = Math.max(0, persistedOffset);
        // An interrupted walk resumes even when a legacy watermark says done=1, but only with its original scan ID.
        // Without that ID a mid-list resume cannot safely tombstone the unvisited newest prefix, so restart at zero.
        return requiresFullStoryWalk(explicitFullBackfill, backfillDone, offset)
            && (!backfillDone || offset > 0) && persistedScanId > 0L ? offset : 0;
    }

    public static boolean isStoryArchiveComplete(boolean backfillDone, int offsetId) {
        return backfillDone && offsetId == 0;
    }

    /**
     * A bounded newest-page refresh is allowed only after a complete walk, so exhausting its two-page budget cannot
     * manufacture an interrupted cursor. Only a real full walk that stopped early owns a nonzero resume offset.
     */
    public static boolean storyWatermarkDone(boolean reachedOldEnd, boolean authoritativeFullWalk) {
        return reachedOldEnd || !authoritativeFullWalk;
    }

    /** All pages in one tombstoning walk share its original scan ID, including done=1 legacy/interrupted resumes. */
    public static long storyWalkScanId(boolean authoritativeFullWalk, int resumeOffset,
                                       long persistedScanId, long nowMs) {
        return authoritativeFullWalk && resumeOffset > 0 && persistedScanId > 0L ? persistedScanId : nowMs;
    }

    /** Duet admission is serialized with year-sync ownership; even a cancelling coordinator still blocks overlap. */
    public static boolean canStartDuet(Object runningSyncPermit, int requestGeneration, int currentGeneration) {
        return runningSyncPermit == null && requestGeneration == currentGeneration;
    }

    /** A retiring coordinator may publish only if neither pause nor a successor changed ownership after its finally. */
    public static boolean canPublishFinishedState(Object activePermit, Object runningPermit,
                                                  int finishedEpoch, int currentEpoch,
                                                  int generation, int currentGeneration) {
        return activePermit == null && runningPermit == null
            && isRunWriteAllowed(finishedEpoch, currentEpoch, generation, currentGeneration);
    }

    public static boolean isDialogTargetFresh(int factsVersion, boolean backfillDone, long scanId,
                                              int maxMid, int topMessage, int topDate, int minDate, int maxDate) {
        if (factsVersion < 2 || !backfillDone || scanId != 0L) return false;
        return topMessage <= 0 || topDate < minDate || topDate > maxDate || maxMid >= topMessage;
    }

    public static boolean allPeriodsComplete(boolean primaryComplete, boolean hasSecondary,
                                             boolean secondaryComplete, boolean storiesComplete,
                                             boolean runWriteAllowed, boolean cancelled, boolean floodYielded) {
        return primaryComplete && (!hasSecondary || secondaryComplete) && storiesComplete
            && runWriteAllowed && !cancelled && !floodYielded;
    }

    /** A delayed expiry can clear only the exact deadline it observed; newer flood errors win. */
    public static boolean canClearFloodDeadline(long observedDeadlineMs, long currentDeadlineMs, long nowMs) {
        return observedDeadlineMs > 0L && observedDeadlineMs <= nowMs && currentDeadlineMs == observedDeadlineMs;
    }

    /** Restoring an expired persisted value must not erase a newer in-memory deadline. */
    public static boolean canClearRestoredFloodDeadline(long savedDeadlineMs, long currentDeadlineMs, long nowMs) {
        return savedDeadlineMs <= nowMs && !(currentDeadlineMs > nowMs && currentDeadlineMs != savedDeadlineMs);
    }

    public static boolean canScheduleResume(int requestGeneration, int currentGeneration,
                                            int expectedScheduleEpoch, int currentScheduleEpoch) {
        return requestGeneration == currentGeneration && expectedScheduleEpoch == currentScheduleEpoch;
    }

    /** Long waits persist and yield the worker instead of retrying early or pinning a thread for hours. */
    public static boolean shouldYieldForFlood(long remainingMs) {
        return remainingMs > MAX_INLINE_FLOOD_SLEEP_MS;
    }

    public static boolean reactionCycleDue(boolean cursorComplete, long lastFullScanMs, long nowMs,
                                           int targetYear, int currentYear) {
        if (!cursorComplete) return true; // resumable partial passes always continue first
        if (lastFullScanMs <= 0L || nowMs < lastFullScanMs) return true;
        final long ttl = targetYear >= currentYear ? CURRENT_YEAR_REACTION_CYCLE_MS : PAST_YEAR_REACTION_CYCLE_MS;
        return nowMs - lastFullScanMs >= ttl;
    }

    /** Strictly ordered (date, mid, uid) keyset cursor; legacy date-only marks are deliberately rejected. */
    public static final class ReactionCursor {
        public final int date;
        public final int mid;
        public final long uid;
        public final boolean complete;

        public ReactionCursor(int date, int mid, long uid, boolean complete) {
            this.date = date; this.mid = mid; this.uid = uid; this.complete = complete;
        }

        public static ReactionCursor start(int minDate) {
            return new ReactionCursor(Math.max(0, minDate - 1), Integer.MAX_VALUE, Long.MAX_VALUE, false);
        }

        public ReactionCursor advance(int rowDate, int rowMid, long rowUid, boolean done) {
            return new ReactionCursor(rowDate, rowMid, rowUid, done);
        }

        public String encode() {
            return "v2|" + date + "|" + mid + "|" + uid + "|" + (complete ? "1" : "0");
        }

        public static ReactionCursor parse(String value, int minDate) {
            if (value == null || !value.startsWith("v2|")) return start(minDate);
            try {
                final String[] p = value.split("\\|", -1);
                if (p.length != 5) return start(minDate);
                final int date = Integer.parseInt(p[1]);
                final int mid = Integer.parseInt(p[2]);
                final long uid = Long.parseLong(p[3]);
                if (date < 0 || mid < 0 || (!"0".equals(p[4]) && !"1".equals(p[4]))) return start(minDate);
                return new ReactionCursor(date, mid, uid, "1".equals(p[4]));
            } catch (Throwable ignore) {
                return start(minDate);
            }
        }

        /** Inclusive lower-bound predicate for the first row after this cursor. */
        public boolean isAfter(int rowDate, int rowMid, long rowUid) {
            if (rowDate != date) return rowDate > date;
            if (rowMid != mid) return rowMid > mid;
            return rowUid > uid;
        }
    }
}
