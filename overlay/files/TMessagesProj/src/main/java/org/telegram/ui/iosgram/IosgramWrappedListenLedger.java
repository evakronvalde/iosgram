package org.telegram.ui.iosgram;

/** Pure monotonic reduction of playback session events into daily play/listen deltas. */
public final class IosgramWrappedListenLedger {
    private IosgramWrappedListenLedger() {}

    public static final class Stored {
        public long listenedMs, docId, qualifiedAtWallMs, updatedAtWallMs;
        public int durationSec;
        public boolean playRecorded;
        public String title = "", artist = "", lastListenDay = "";
    }

    public static final class Mutation {
        public boolean accepted;
        public Stored row;
        public long deltaListenedMs;
        public int playIncrement;
        public String listenDay = "";
        public int listenYear;
    }

    public static Mutation reduce(int account, Stored previous, IosgramWrappedPlaybackSession.Event event,
                                  long incomingDocId, String incomingTitle, String incomingArtist, boolean generationCurrent,
                                  String playDay, int playYear, String observedDay, int observedYear) {
        Mutation m = new Mutation();
        if (!generationCurrent || event == null || "WRAPPED_PREVIEW".equals(event.origin)
            || event.sessionId == null || !event.sessionId.startsWith(account + ":")) return m;
        if (previous == null && !event.newlyQualified) return m; // late close/progress after wipe or process loss
        Stored old = previous != null ? previous : new Stored();
        Stored next = copy(old);
        long listened = Math.max(old.listenedMs, Math.max(0L, event.listenedMs));
        m.deltaListenedMs = listened - old.listenedMs;
        boolean firstPlay = event.newlyQualified && !old.playRecorded;
        if (previous == null && !firstPlay) return m;
        next.listenedMs = listened;
        next.playRecorded = old.playRecorded || firstPlay;
        next.qualifiedAtWallMs = old.qualifiedAtWallMs > 0 ? old.qualifiedAtWallMs : event.qualifiedAtWallMs;
        next.updatedAtWallMs = Math.max(old.updatedAtWallMs, event.observedAtWallMs);
        next.docId = incomingDocId != 0 ? incomingDocId : old.docId != 0 ? old.docId : 0L;
        next.title = notEmpty(incomingTitle) ? incomingTitle.trim() : old.title;
        next.artist = notEmpty(incomingArtist) ? incomingArtist.trim() : old.artist;
        next.durationSec = event.durationSec > 0 ? event.durationSec : old.durationSec;
        m.playIncrement = firstPlay ? 1 : 0;
        m.listenDay = firstPlay ? playDay : observedDay;
        m.listenYear = firstPlay ? playYear : observedYear;
        next.lastListenDay = m.deltaListenedMs > 0 || previous == null ? m.listenDay : old.lastListenDay;
        m.row = next; m.accepted = true;
        return m;
    }

    private static Stored copy(Stored s) {
        Stored out = new Stored();
        out.listenedMs = s.listenedMs; out.docId = s.docId; out.qualifiedAtWallMs = s.qualifiedAtWallMs;
        out.updatedAtWallMs = s.updatedAtWallMs; out.durationSec = s.durationSec; out.playRecorded = s.playRecorded;
        out.title = s.title != null ? s.title : ""; out.artist = s.artist != null ? s.artist : ""; out.lastListenDay = s.lastListenDay;
        return out;
    }

    private static boolean notEmpty(String s) { return s != null && !s.trim().isEmpty(); }
}
