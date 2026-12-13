package org.telegram.ui.iosgram;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/** Rev.3 behavioural fixtures for qualified playback, ledger, robust channels, public URLs and measured music. */
public final class WrappedStage2AcceptanceTest {
    private static final long WALL = 1798675200000L; // 2026-12-31 00:00 UTC

    public static void main(String[] args) throws Exception {
        activityForwardOnlyDwellAndBounds();
        forwardAttentionDeckAndPrivacy();
        playbackThresholdAndOnceSemantics();
        playbackPauseResumeFocusSeekAndReplay();
        playbackUnknownDurationSpeedAndStalls();
        listenLedgerMidnightWipeAndAccounts();
        channelQuantilesCadenceAndDeck();
        publicUrlAndAddressPolicy();
        measuredMusicPropagation();
        reelMathAndStrictBoundaries();
        aiDailyBudgetAndPermits();
        System.out.println("WrappedStage2AcceptanceTest: OK");
    }

    private static void activityForwardOnlyDwellAndBounds() {
        IosgramWrappedActivityPolicy.Session s = new IosgramWrappedActivityPolicy.Session();
        int[] one = {10}; float[] full = {1f};
        check(s.sample(77, one, full, 1, true, true, 0, WALL).isEmpty(), "channel open needs foreground dwell");
        check(s.sample(77, one, full, 1, true, true, 999, WALL + 999).isEmpty(), "no early open/impression");
        List<IosgramWrappedActivityPolicy.Event> opened = s.sample(77, one, full, 1, true, true, 1000, WALL + 1000);
        eq(1, opened.size(), "one channel open after one second");
        eq("channel_open", opened.get(0).eventType, "open event type");
        eq(WALL / 1000L + 1L, opened.get(0).observedAtSec, "event uses observation time, never post date");
        check(s.sample(77, one, full, 1, true, true, 1999, WALL + 1999).isEmpty(), "post needs full two seconds");
        List<IosgramWrappedActivityPolicy.Event> impression = s.sample(77, one, full, 1, true, true, 2000, WALL + 2000);
        eq(1, impression.size(), "visible post qualifies once");
        eq("post_impression", impression.get(0).eventType, "impression event type");
        check(s.sample(77, one, full, 1, true, true, 4000, WALL + 4000).isEmpty(), "same session does not duplicate post");

        int[] two = {10, 11}; float[] partial = {1f, 0.49f};
        check(s.sample(77, two, partial, 2, true, true, 4000, WALL + 4000).isEmpty(), "<50 percent visibility excluded");
        float[] both = {1f, 0.50f};
        check(s.sample(77, two, both, 2, true, true, 5000, WALL + 5000).isEmpty(), "50 percent starts dwell");
        eq(1, s.sample(77, two, both, 2, true, true, 7000, WALL + 7000).size(), "exact 50 percent for 2s qualifies");

        int[] third = {12};
        s.sample(77, third, full, 1, true, true, 8000, WALL + 8000);
        check(s.sample(77, third, full, 1, true, false, 9000, WALL + 9000).isEmpty(), "scrolling resets continuous dwell");
        s.sample(77, third, full, 1, true, true, 10_000, WALL + 10_000);
        check(s.sample(77, third, full, 1, true, true, 11_999, WALL + 11_999).isEmpty(), "scroll gap is not credited");
        eq(1, s.sample(77, third, full, 1, true, true, 12_000, WALL + 12_000).size(), "settled dwell resumes cleanly");
        check(s.sample(77, one, full, 1, false, false, 13_000, WALL + 13_000).isEmpty(), "background never records");
        check(s.sample(77, one, full, 1, true, true, 14_000, WALL + 14_000).isEmpty(), "overlay gap does not duplicate open");
        s.pause();
        List<IosgramWrappedActivityPolicy.Event> revisit = s.sample(77, one, full, 1, true, true, 20_000, WALL + 20_000);
        check(revisit.isEmpty(), "new foreground session resets dwell");
        eq(2, s.sample(77, one, full, 1, true, true, 22_000, WALL + 22_000).size(),
            "later real revisit can record open and impression again");
        check(s.sample(88, one, full, 1, true, true, 25_000, WALL + 25_000).isEmpty(), "channel switch starts fresh dwell");
        eq(1, s.sample(88, one, full, 1, true, true, 26_000, WALL + 26_000).size(), "new channel opens after its own dwell");

        IosgramWrappedActivityPolicy.Session bounded = new IosgramWrappedActivityPolicy.Session();
        int[] ids = new int[100]; float[] ratios = new float[100];
        for (int i = 0; i < ids.length; i++) { ids[i] = i + 1; ratios[i] = 1f; }
        bounded.sample(99, ids, ratios, ids.length, true, true, 0, WALL);
        eq(IosgramWrappedActivityPolicy.MAX_CANDIDATES, bounded.trackedCandidateCount(), "candidate memory is bounded");
        eq(60L, IosgramWrappedActivityPolicy.dedupeWindowSeconds("channel_open"), "open DB dedupe window");
        eq(600L, IosgramWrappedActivityPolicy.dedupeWindowSeconds("post_impression"), "impression DB dedupe window");
        eq(0L, IosgramWrappedActivityPolicy.dedupeWindowSeconds("retroactive_view"), "unknown/retroactive events rejected");
    }

    private static void forwardAttentionDeckAndPrivacy() {
        IosgramWrappedDeck.Facts insufficient = new IosgramWrappedDeck.Facts();
        insufficient.year = 2026; insufficient.ru = false;
        insufficient.activityCoverageSufficient = false; insufficient.activityObservedDays = 13;
        check(IosgramWrappedDeck.planPersonal(insufficient).slides.isEmpty(), "insufficient forward-only days create no retrospective deck");

        IosgramWrappedDeck.Facts f = new IosgramWrappedDeck.Facts();
        f.year = 2026; f.ru = false; f.privacyMask = true; f.timeZonePolicy = "Europe/Moscow";
        f.activityCoverageSufficient = true;
        final Calendar boundary = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        boundary.clear(); boundary.set(2026, Calendar.FEBRUARY, 28, 21, 30, 0); // 2026-03-01 00:30 in Moscow
        f.activityCollectorIntroducedAtMs = boundary.getTimeInMillis();
        f.activityObservedDays = 14; f.activityChannelOpens = 14; f.activityPostImpressions = 15;
        f.observedChannels.add(new IosgramWrappedDeck.Item("100", "Private Channel Name", 29,
            "14 opens • 15 visible posts • 14 days"));
        final TimeZone deviceZone = TimeZone.getDefault();
        IosgramWrappedDeck.Deck planned;
        IosgramWrappedDeck.Slide attention = null;
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
            planned = IosgramWrappedDeck.planPersonal(f);
            for (IosgramWrappedDeck.Slide slide : planned.slides) {
                if (slide.kind == IosgramWrappedDeck.Kind.ATTENTION) attention = slide;
            }
            check(attention != null, "sufficient forward-only coverage produces separate attention scene");
            check(attention.eyebrow.contains("2026-03-01"), "collector date uses locked account zone, not device zone");
            f.timeZonePolicy = "GMT-05:00";
            IosgramWrappedDeck.Slide western = null;
            for (IosgramWrappedDeck.Slide slide : IosgramWrappedDeck.planPersonal(f).slides) {
                if (slide.kind == IosgramWrappedDeck.Kind.ATTENTION) western = slide;
            }
            check(western != null && western.eyebrow.contains("2026-02-28"),
                "fixed-offset policy formats the collector's actual local date");
            f.timeZonePolicy = "Europe/Moscow";
        } finally {
            TimeZone.setDefault(deviceZone);
        }
        eq("Channel #1", attention.hero, "attention hero respects privacy mask");
        eq("Channel #1", attention.items.get(0).title, "attention list respects privacy mask");
        check(attention.copy.contains("never extrapolated"), "forward-only slide states non-extrapolation");
        check(attention.visual != null && attention.visual.queries.isEmpty(),
            "private channel names never become remote visual queries");
        check(!planned.manifestKey.isEmpty(), "attention deck has stable key");
        f.activityPostImpressions++;
        check(!planned.manifestKey.equals(IosgramWrappedDeck.planPersonal(f).manifestKey), "new observed activity invalidates deck key");
        final String firstRankingKey = IosgramWrappedDeck.planPersonal(f).manifestKey;
        f.observedChannels.clear();
        f.observedChannels.add(new IosgramWrappedDeck.Item("200", "Another Private Channel", 29,
            "14 opens • 15 visible posts • 14 days"));
        check(!firstRankingKey.equals(IosgramWrappedDeck.planPersonal(f).manifestKey),
            "same aggregate totals with a new channel leader still invalidate deck key");

        IosgramWrappedDeck.Facts circleFacts = new IosgramWrappedDeck.Facts();
        circleFacts.year = 2026; circleFacts.ru = false; circleFacts.privacyMask = true;
        circleFacts.sentMessages = 100; circleFacts.activeDays = 30;
        circleFacts.people.add(new IosgramWrappedDeck.Item("42", "Alice Example", 80, "sent in this dialog"));
        IosgramWrappedDeck.Slide circle = null;
        for (IosgramWrappedDeck.Slide slide : IosgramWrappedDeck.planPersonal(circleFacts).slides) {
            if (slide.kind == IosgramWrappedDeck.Kind.CIRCLE) circle = slide;
        }
        check(circle != null && !circle.items.isEmpty(), "circle fixture present");
        eq("Chat #1", circle.items.get(0).title, "exported circle rows never bypass privacy mask");
    }

    private static void playbackThresholdAndOnceSemantics() {
        eq(30_000L, IosgramWrappedPlaybackSession.qualificationThresholdMs(180_000L), "long track threshold");
        eq(10_000L, IosgramWrappedPlaybackSession.qualificationThresholdMs(20_000L), "50 percent threshold");
        eq(10_001L, IosgramWrappedPlaybackSession.qualificationThresholdMs(20_001L), "ceil half duration");
        IosgramWrappedPlaybackSession s = new IosgramWrappedPlaybackSession(0);
        s.start("track", "PLAYER", 180_000L, -1L, 0L, WALL, true);
        s.sample("track", "PLAYER", 180_000L, 0L, 0L, WALL, true, true);
        drive(s, "track", 180_000L, 0, 0, 29_999, 29_999, true, true, 1f);
        check(s.close(WALL + 29_999L).isEmpty(), "29.999 seconds never qualifies");
        s = new IosgramWrappedPlaybackSession(0);
        s.start("track", "PLAYER", 180_000L, -1L, 0L, WALL, true);
        s.sample("track", "PLAYER", 180_000L, 0L, 0L, WALL, true, true);
        List<IosgramWrappedPlaybackSession.Event> q = drive(s, "track", 180_000L, 0, 0, 30_000, 30_000, true, true, 1f);
        eq(1, q.size(), "exact 30 seconds qualifies");
        check(q.get(0).newlyQualified && q.get(0).listenedMs == 30_000L, "single qualified mutation");
        check(s.sample("track", "PLAYER", 180_000L, 31_000L, 31_000L, WALL + 31_000L, true, true).isEmpty(), "no second play event");
        eq(1, s.close(WALL + 31_000L).size(), "close flushes remaining second");
        check(s.close(WALL + 31_000L).isEmpty(), "repeated close idempotent");

        IosgramWrappedPlaybackSession preview = new IosgramWrappedPlaybackSession(0);
        preview.start("same", "WRAPPED_PREVIEW", 20_000L, 0L, 0L, WALL, true);
        check(preview.sample("same", "WRAPPED_PREVIEW", 20_000L, 20_000L, 20_000L, WALL + 20_000L, true, true).isEmpty(), "preview sample rejected");
        check(preview.close(WALL + 20_000L).isEmpty(), "preview never persisted");
    }

    private static void playbackPauseResumeFocusSeekAndReplay() {
        IosgramWrappedPlaybackSession s = new IosgramWrappedPlaybackSession(0);
        s.start("t", "PLAYER", 180_000L, 0L, 0L, WALL, true);
        drive(s, "t", 180_000L, 0, 0, 15_000, 15_000, true, true, 1f);
        s.pause(180_000L, 15_000L, 15_000L, WALL + 15_000L, true);
        for (int sec = 16; sec <= 60; sec++) {
            check(s.sample("t", "PLAYER", 180_000L, 15_000L, sec * 1000L, WALL + sec * 1000L, false, false).isEmpty(), "paused time excluded");
        }
        s.resume("t", "PLAYER", 180_000L, 15_000L, 60_000L, WALL + 60_000L, true);
        List<IosgramWrappedPlaybackSession.Event> resumed = drive(s, "t", 180_000L, 15_000, 60_000, 30_000, 75_000, true, true, 1f);
        eq(1, resumed.size(), "15s before + 15s after <=10m resume qualifies");
        String originalSession = resumed.get(0).sessionId;

        IosgramWrappedPlaybackSession expired = new IosgramWrappedPlaybackSession(0);
        expired.start("t", "PLAYER", 180_000L, 0L, 0L, WALL, true);
        drive(expired, "t", 180_000L, 0, 0, 15_000, 15_000, true, true, 1f);
        expired.pause(180_000L, 15_000L, 15_000L, WALL + 15_000L, true);
        expired.resume("t", "PLAYER", 180_000L, 15_000L, 615_001L, WALL + 615_001L, true);
        check(drive(expired, "t", 180_000L, 15_000, 615_001, 44_000, 644_001, true, true, 1f).isEmpty(), ">10m resume starts fresh and excludes old 15s");
        check(expired.sample("t", "PLAYER", 180_000L, 44_999L, 645_000L, WALL + 645_000L, true, true).isEmpty(),
            "29,999 actual focused milliseconds stay below qualification");
        List<IosgramWrappedPlaybackSession.Event> fresh = expired.sample("t", "PLAYER", 180_000L,
            45_000L, 645_001L, WALL + 645_001L, true, true);
        eq(1, fresh.size(), "fresh session after resume window");
        check(!originalSession.equals(fresh.get(0).sessionId), "expired resume gets new session id");

        IosgramWrappedPlaybackSession ducked = new IosgramWrappedPlaybackSession(0);
        ducked.start("d", "PLAYER", 180_000L, 0L, 0L, WALL, true);
        drive(ducked, "d", 180_000L, 0, 0, 15_000, 15_000, true, true, 1f);
        ducked.focusChanged(180_000L, 15_000L, 15_000L, WALL + 15_000L, false);
        drive(ducked, "d", 180_000L, 15_000, 15_000, 25_000, 25_000, true, false, 1f);
        ducked.focusChanged(180_000L, 25_000L, 25_000L, WALL + 25_000L, true);
        eq(1, drive(ducked, "d", 180_000L, 25_000, 25_000, 40_000, 40_000, true, true, 1f).size(), "ten ducking seconds excluded; 15+15 focused qualifies");
        check(!hasNewPlay(drive(ducked, "d", 180_000L, 40_000, 40_000, 45_000, 45_000, true, true, 1f)), "no second play after duck recovery");

        IosgramWrappedPlaybackSession seeked = new IosgramWrappedPlaybackSession(0);
        seeked.start("s", "PLAYER", 180_000L, 0L, 0L, WALL, true);
        drive(seeked, "s", 180_000L, 0, 0, 15_000, 15_000, true, true, 1f);
        seeked.seek(180_000L, 120_000L, 15_000L, WALL + 15_000L);
        check(seeked.sample("s", "PLAYER", 180_000L, 121_000L, 16_000L, WALL + 16_000L, true, true).isEmpty(), "105s forward seek is not credited");
        eq(1, drive(seeked, "s", 180_000L, 121_000, 16_000, 135_000, 30_000, true, true, 1f).size(), "15 pre-seek + 15 actual post-seek seconds qualify");
        check(!hasNewPlay(drive(seeked, "s", 180_000L, 135_000, 30_000, 150_000, 45_000, true, true, 1f)), "no extra play after post-seek qualification");

        IosgramWrappedPlaybackSession replay = new IosgramWrappedPlaybackSession(0);
        replay.start("r", "PLAYER", 20_000L, 0L, 0L, WALL, true);
        drive(replay, "r", 20_000L, 0, 0, 10_000, 10_000, true, true, 1f);
        drive(replay, "r", 20_000L, 10_000, 10_000, 19_000, 19_000, true, true, 1f);
        replay.sample("r", "PLAYER", 20_000L, 19_900L, 19_900L, WALL + 19_900L, true, true);
        List<IosgramWrappedPlaybackSession.Event> wrapped = replay.sample("r", "PLAYER", 20_000L, 100L, 20_000L, WALL + 20_000L, true, true);
        eq(1, wrapped.size(), "old session flushes on natural wrap");
        check(!wrapped.get(0).newlyQualified, "wrap is not a second play on old session");
        replay.sample("r", "PLAYER", 20_000L, 100L, 20_000L, WALL + 20_000L, true, true);
        List<IosgramWrappedPlaybackSession.Event> second = drive(replay, "r", 20_000L, 100, 20_000, 10_100, 30_000, true, true, 1f);
        eq(1, second.size(), "natural replay can qualify independently");
        check(!wrapped.get(0).sessionId.equals(second.get(0).sessionId), "natural replay session id differs");
    }

    private static void playbackUnknownDurationSpeedAndStalls() {
        IosgramWrappedPlaybackSession unknown = new IosgramWrappedPlaybackSession(0);
        unknown.start("u", "PLAYER", 0L, 0L, 0L, WALL, true);
        check(drive(unknown, "u", 0L, 0, 0, 10_000, 10_000, true, true, 1f).isEmpty(), "unknown duration unqualified");
        List<IosgramWrappedPlaybackSession.Event> backfilled = drive(unknown, "u", 40_000L, 10_000, 10_000, 20_000, 20_000, true, true, 1f);
        eq(1, backfilled.size(), "duration backfill reevaluates threshold");
        eq(40, backfilled.get(0).durationSec, "backfilled duration persisted");
        drive(unknown, "u", 0L, 20_000, 20_000, 29_000, 29_000, true, true, 1f);
        eq(40, unknown.close(WALL + 29_000L).get(0).durationSec, "later unknown duration does not erase metadata");

        IosgramWrappedPlaybackSession fast = new IosgramWrappedPlaybackSession(0);
        fast.start("f", "PLAYER", 180_000L, 0L, 0L, WALL, true);
        check(drive(fast, "f", 180_000L, 0, 0, 30_000, 15_000, true, true, 2f).isEmpty(), "2x media seconds are not wall listening seconds");
        eq(1, drive(fast, "f", 180_000L, 30_000, 15_000, 60_000, 30_000, true, true, 2f).size(), "2x qualifies after 30 actual seconds");

        IosgramWrappedPlaybackSession jitter = new IosgramWrappedPlaybackSession(0);
        jitter.start("j", "PLAYER", 180_000L, 0L, 0L, WALL, true);
        for (int sec = 1; sec <= 24; sec++) {
            // Decoder clock is consistently 200ms ahead on every one-second monotonic tick.
            check(jitter.sample("j", "PLAYER", 180_000L, sec * 1200L, sec * 1000L,
                WALL + sec * 1000L, true, true).isEmpty(), "ahead-of-clock jitter cannot accelerate qualification");
        }
        eq(1, drive(jitter, "j", 180_000L, 28_800, 24_000, 36_000, 30_000, true, true, 1f).size(),
            "jittery position qualifies only after real threshold wall time");

        IosgramWrappedPlaybackSession stall = new IosgramWrappedPlaybackSession(0);
        stall.start("z", "PLAYER", 180_000L, 0L, 0L, WALL, true);
        drive(stall, "z", 180_000L, 0, 0, 10_000, 10_000, true, true, 1f);
        check(stall.sample("z", "PLAYER", 180_000L, 30_000L, 30_000L, WALL + 30_000L, true, true).isEmpty(), "20s timer stall is not fabricated playback");
        eq(1, drive(stall, "z", 180_000L, 30_000, 30_000, 50_000, 50_000, true, true, 1f).size(), "post-stall baseline recovers");
    }

    private static void listenLedgerMidnightWipeAndAccounts() {
        IosgramWrappedPlaybackSession.Event first = event(0, "a", 30_000L, true, WALL + 30_000L, WALL + 30_000L);
        IosgramWrappedListenLedger.Mutation m = IosgramWrappedListenLedger.reduce(0, null, first, 42L, "Title", "Artist", true,
            "2026-12-31", 2026, "2026-12-31", 2026);
        check(m.accepted && m.playIncrement == 1 && m.deltaListenedMs == 30_000L, "first qualified play");
        IosgramWrappedListenLedger.Mutation duplicate = IosgramWrappedListenLedger.reduce(0, m.row, first, 42L, "Title", "Artist", true,
            "2026-12-31", 2026, "2026-12-31", 2026);
        check(duplicate.playIncrement == 0 && duplicate.deltaListenedMs == 0, "session play guard idempotent");
        long nextDay = WALL + 86_450_000L;
        IosgramWrappedPlaybackSession.Event close = event(0, "a", 50_000L, false, first.qualifiedAtWallMs, nextDay);
        IosgramWrappedListenLedger.Mutation afterMidnight = IosgramWrappedListenLedger.reduce(0, m.row, close, 0L, "", "", true,
            "2026-12-31", 2026, "2027-01-01", 2027);
        eq(20_000L, afterMidnight.deltaListenedMs, "only delta after midnight");
        eq("2027-01-01", afterMidnight.listenDay, "observed listening assigned to actual day");
        eq(0, afterMidnight.playIncrement, "cross-midnight close does not add play");
        eq("Title", afterMidnight.row.title, "null-message close preserves title");
        eq(42L, afterMidnight.row.docId, "null-message close preserves doc id");
        check(!IosgramWrappedListenLedger.reduce(0, null, close, 0, "", "", true,
            "2026-12-31", 2026, "2027-01-01", 2027).accepted, "late close after wipe rejected");
        check(!IosgramWrappedListenLedger.reduce(0, null, first, 42, "Title", "Artist", false,
            "2026-12-31", 2026, "2026-12-31", 2026).accepted, "queued pre-wipe newlyQualified event rejected by generation");
        check(!IosgramWrappedListenLedger.reduce(1, null, first, 42, "Title", "Artist", true,
            "2026-12-31", 2026, "2026-12-31", 2026).accepted, "cross-account session rejected");
    }

    private static void channelQuantilesCadenceAndDeck() {
        List<IosgramWrappedChannelStats.Post> posts = new ArrayList<>();
        int[] views = {100, 200, 300, 400, 100_000, 120, 180, 240, 360, 480, 90, 110};
        for (int i = 0; i < views.length; i++) {
            String day = String.format("2026-01-%02d", 1 + i);
            posts.add(new IosgramWrappedChannelStats.Post(100 - i, 1_767_225_600 + i * 86400, i % 24, day,
                i < 5 ? "media" : "text", "Post " + i, views[i], i + 1, (i + 1) * 5, i, 500, 80, i < 5, false));
        }
        IosgramWrappedChannelStats.Summary s = IosgramWrappedChannelStats.summarize(posts, "2026-01-01", "2026-01-26");
        eq(220L, s.medianViews, "viral outlier does not move median");
        eq(110L, s.p25Views, "P25 floor(q*(n-1)) fixture");
        eq(360L, s.p75Views, "P75 floor(q*(n-1)) fixture");
        check(s.medianReactionsPer1k >= 0 && s.medianCommentsPer1k >= 0 && s.medianForwardsPer1k >= 0, "per-1k medians present");
        eq(5, s.mediaViewsN, "media group n");
        eq(7, s.textViewsN, "text group n");
        eq(300L, s.medianMediaViews, "media median uses only five media posts");
        check(s.calendarWeeks > s.activeWeeks, "calendar weeks and active weeks are distinct");
        eq(96, s.bestViewed.mid, "viral post wins views without distorting median");
        List<Long> even = Arrays.asList(100L, 200L, 300L, 400L);
        eq(250L, IosgramWrappedChannelStats.medianLong(even), "even median averages central pair");

        IosgramWrappedDeck.Facts f = new IosgramWrappedDeck.Facts(); f.year = 2026; f.ru = false;
        IosgramWrappedDeck.Channel c = f.channel = new IosgramWrappedDeck.Channel();
        c.title = "Studio"; c.posts = s.posts; c.views = s.viewsSum; c.words = 960; c.chars = 6000; c.reactions = 100;
        c.medianViews = s.medianViews; c.p25Views = s.p25Views; c.p75Views = s.p75Views;
        c.medianReactionsPer1k = s.medianReactionsPer1k; c.medianForwardsPer1k = s.medianForwardsPer1k; c.medianCommentsPer1k = s.medianCommentsPer1k;
        c.mediaViewsN = s.mediaViewsN; c.textViewsN = s.textViewsN; c.medianMediaViews = s.medianMediaViews; c.medianTextViews = s.medianTextViews;
        c.mediaPosts = s.mediaPosts; c.activeWeeks = s.activeWeeks; c.calendarWeeks = s.calendarWeeks; c.bestViews = 100_000; c.bestMid = 100; c.bestText = "Viral post";
        IosgramWrappedDeck.Deck deck = IosgramWrappedDeck.planPersonal(f);
        check(deck.slides.size() >= 5 && deck.slides.size() <= 8, "channel deck has 5–8 scenes");
        IosgramWrappedDeck.Slide reach = findSlide(deck, "channel_reach");
        eq("220", reach.hero, "Channel Studio displays median, not sum/mean");
        f.allTime = true;
        IosgramWrappedDeck.Deck allTimeChannel = IosgramWrappedDeck.planPersonal(f);
        eq("CHANNEL STUDIO • ALL TIME", findSlide(allTimeChannel, "channel_cover").eyebrow, "All-time channel cover has no false year label");
        final String channelTitleKey = allTimeChannel.manifestKey;
        c.title = "Renamed Studio";
        check(!channelTitleKey.equals(IosgramWrappedDeck.planPersonal(f).manifestKey), "channel title change invalidates deck key");
        final String renamedChannelKey = IosgramWrappedDeck.planPersonal(f).manifestKey;
        c.bestMid = 99;
        check(!renamedChannelKey.equals(IosgramWrappedDeck.planPersonal(f).manifestKey), "channel leader change invalidates deck key at equal totals");
        f.channel = null; f.sentMessages = 50;
        IosgramWrappedDeck.Deck allTimePersonal = IosgramWrappedDeck.planPersonal(f);
        eq("All time", findSlide(allTimePersonal, "cover").title, "All-time personal cover never displays the fallback current year");
        eq("All time — in one atlas", findSlide(allTimePersonal, "finale").title, "All-time finale title");
    }

    private static void publicUrlAndAddressPolicy() throws Exception {
        check(!IosgramPublicUrlPolicy.normalizeHttps("https://images.example.org/photo.jpg?x=1").isEmpty(), "public HTTPS syntax");
        String[] rejectedUrls = {"http://example.org/a", "https://user:pass@example.org/", "https://example.org:8443/",
            "https://localhost/", "https://printer.local/", "https://127.0.0.1/", "https://127.1/", "https://2130706433/",
            "https://0x7f000001/", "https://[::1]/", "https://example.org/#fragment"};
        for (String url : rejectedUrls) check(IosgramPublicUrlPolicy.normalizeHttps(url).isEmpty(), "reject URL " + url);
        String[] privateIps = {"0.0.0.0", "10.0.0.1", "100.64.0.1", "127.0.0.1", "169.254.1.1", "172.16.0.1",
            "172.31.255.255", "192.168.1.1", "192.0.2.1", "198.18.0.1", "198.51.100.1", "203.0.113.1", "224.0.0.1",
            "::", "::1", "fc00::1", "fe80::1", "ff02::1", "2001:db8::1", "::ffff:127.0.0.1", "2002:0a00:0001::1", "64:ff9b::7f00:1"};
        for (String ip : privateIps) check(!IosgramPublicUrlPolicy.isPublic(InetAddress.getByName(ip)), "non-public address " + ip);
        String[] publicIps = {"8.8.8.8", "1.1.1.1", "172.32.0.1", "2606:4700:4700::1111", "2002:0808:0808::1"};
        for (String ip : publicIps) check(IosgramPublicUrlPolicy.isPublic(InetAddress.getByName(ip)), "public address " + ip);
        check(!IosgramPublicUrlPolicy.areAllPublic(new InetAddress[]{InetAddress.getByName("8.8.8.8"), InetAddress.getByName("10.0.0.1")}), "mixed DNS answer fails closed");
    }

    private static void measuredMusicPropagation() {
        List<IosgramWrappedMusic.RawMusicEvent> events = Arrays.asList(
            new IosgramWrappedMusic.RawMusicEvent(77L, "Song", "Artist", "", 60, IosgramWrappedMusic.SOURCE_PLAYER_LISTEN, 2, 0, 125L),
            new IosgramWrappedMusic.RawMusicEvent(77L, "Song", "Artist", "", 60, IosgramWrappedMusic.SOURCE_PLAYER_LISTEN, 0, 1, 65L));
        IosgramWrappedMusic.MusicYearSummary summary = IosgramWrappedMusic.buildSummary(events, false);
        eq(2, summary.playerPlaysCount, "zero-play time-only row adds no play");
        eq(190L, summary.playerListenedSeconds, "exact measured seconds summed across months");
        eq(3, summary.totalEstimatedMinutes, "legacy estimate uses measured player time when available");
        eq(190L, summary.playerTracks.get(0).listenedSeconds, "TrackRank exposes measured seconds");
        check(summary.playerTracks.get(0).playerNote(false).contains("3 min"), "music subtitle includes measured time");

        List<IosgramWrappedMusic.RawMusicEvent> withLifetime = new ArrayList<>(events);
        withLifetime.add(IosgramWrappedMusic.RawMusicEvent.lifetimePlayerSnapshot(77L, "Song", "Artist", 60, 40));
        withLifetime.add(IosgramWrappedMusic.RawMusicEvent.lifetimePlayerSnapshot(88L, "Old Favorite", "Legacy Artist", 180, 20));
        IosgramWrappedMusic.MusicYearSummary separated = IosgramWrappedMusic.buildSummary(withLifetime, true);
        eq(2, separated.playerPlaysCount, "lifetime residual never inflates period player plays");
        eq(1, separated.topTracks.size(), "lifetime-only track cannot enter period topTracks");
        eq(2, separated.topTracks.get(0).playCount, "dated track score ignores its lifetime residual");
        eq(1, separated.topArtists.size(), "lifetime-only artist cannot enter period artist ranking");
        eq(2, separated.datedEventsByMonth[0] + separated.datedEventsByMonth[1], "lifetime plays stay out of monthly chart");
        eq(60, separated.lifetimePlayerPlaysCount, "lifetime residual is preserved separately");
        eq(2, separated.lifetimePlayerTracks.size(), "lifetime card exposes both residual tracks");
        check(!separated.playerCountsAreCumulativeSnapshot, "dated playerPlaysCount is not mislabeled as cumulative");

        IosgramWrappedDeck.Facts lifetimeFacts = new IosgramWrappedDeck.Facts();
        lifetimeFacts.year = 2026; lifetimeFacts.ru = false; lifetimeFacts.lifetimePlayerPlays = 20;
        lifetimeFacts.lifetimeTracks.add(new IosgramWrappedDeck.Item("88", "Old Favorite", 20, "undated lifetime snapshot"));
        IosgramWrappedDeck.Deck lifetimeDeck = IosgramWrappedDeck.planPersonal(lifetimeFacts);
        IosgramWrappedDeck.Slide lifetimeSlide = findSlide(lifetimeDeck, "music");
        eq("20", lifetimeSlide.hero, "lifetime-only music scene uses explicit snapshot total");
        check(lifetimeSlide.copy.contains("never affect the period ranking"), "lifetime deck copy states exclusion from period ranking");
        final String firstLifetimeKey = lifetimeDeck.manifestKey;
        lifetimeFacts.lifetimeTracks.clear();
        lifetimeFacts.lifetimeTracks.add(new IosgramWrappedDeck.Item("99", "Different Leader", 20, "undated lifetime snapshot"));
        check(!firstLifetimeKey.equals(IosgramWrappedDeck.planPersonal(lifetimeFacts).manifestKey),
            "same lifetime total with a different leader invalidates deck key");
    }

    private static void reelMathAndStrictBoundaries() {
        eq(0L, IosgramWrappedReelMath.videoPtsUs(0, 30), "first video PTS");
        eq(33_333L, IosgramWrappedReelMath.videoPtsUs(1, 30), "30fps video PTS");
        eq(500_000L, IosgramWrappedReelMath.audioPtsUs(48_000L, 48_000, 2), "sample-clocked stereo audio PTS");
        eq(48_000L * 2 * 30, IosgramWrappedReelMath.exactShortCount(30_000_000L, 48_000, 2), "exact sample budget");
        eq(10_000_000L, IosgramWrappedReelMath.clampedOffsetUs(20_000_000L, 55_000_000L, 45_000_000L), "clamped soundtrack offset");
        check(IosgramWrappedReelMath.needsLoop(20_000_000L, 10_000_000L, 30_000_000L), "short soundtrack loops");
        eq(0f, IosgramWrappedReelMath.gainAt(0L, 30_000_000L), "zero gain at reel start");
        IosgramWrappedDeck.Facts f = new IosgramWrappedDeck.Facts(); f.year = 2026; f.sentMessages = 50;
        IosgramWrappedDeck.Deck deck = IosgramWrappedDeck.planPersonal(f);
        try { deck.slides.add(deck.slides.get(0)); throw new AssertionError("deck snapshot list must be immutable"); }
        catch (UnsupportedOperationException expected) {}
    }

    private static void aiDailyBudgetAndPermits() {
        eq(1, IosgramWrappedAiBudget.consume("2026-12-12", "2026-12-11", 6, 6), "new local day resets AI attempts");
        eq(6, IosgramWrappedAiBudget.consume("2026-12-12", "2026-12-12", 5, 6), "sixth AI attempt allowed");
        eq(-1, IosgramWrappedAiBudget.consume("2026-12-12", "2026-12-12", 6, 6), "cache-miss regeneration cannot bypass daily cap");
        check(IosgramWrappedAiBudget.permitFresh(100_000L, 95_000L), "fresh new-variant permit");
        check(!IosgramWrappedAiBudget.permitFresh(700_000L, 95_000L), "stale permit requires new daily allowance");
        check(!IosgramWrappedAiBudget.permitFresh(90_000L, 95_000L), "wall-clock rollback invalidates permit");
    }

    private static IosgramWrappedDeck.Slide findSlide(IosgramWrappedDeck.Deck deck, String id) {
        for (IosgramWrappedDeck.Slide s : deck.slides) if (id.equals(s.id)) return s;
        throw new AssertionError("missing slide " + id);
    }

    private static boolean hasNewPlay(List<IosgramWrappedPlaybackSession.Event> events) {
        for (IosgramWrappedPlaybackSession.Event e : events) if (e.newlyQualified) return true;
        return false;
    }

    private static List<IosgramWrappedPlaybackSession.Event> drive(IosgramWrappedPlaybackSession s, String key,
            long duration, long startPos, long startMono, long endPos, long endMono,
            boolean playing, boolean focused, float speed) {
        List<IosgramWrappedPlaybackSession.Event> events = new ArrayList<>();
        long steps = Math.max(1L, (endMono - startMono) / 1000L);
        for (long i = 1; i <= steps; i++) {
            long mono = startMono + i * 1000L;
            long pos = startPos + Math.round((endPos - startPos) * (double) i / steps);
            events.addAll(s.sample(key, "PLAYER", duration, pos, mono, WALL + mono, playing, focused, speed));
        }
        return events;
    }

    private static IosgramWrappedPlaybackSession.Event event(int account, String suffix, long listened, boolean newly, long qualified, long observed) {
        return new IosgramWrappedPlaybackSession.Event(account + ":" + suffix, "track", "PLAYER", listened, qualified, observed, 180, newly);
    }

    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private static void eq(long expected, long actual, String message) { if (expected != actual) throw new AssertionError(message + ": expected=" + expected + " actual=" + actual); }
    private static void eq(Object expected, Object actual, String message) { if (expected == null ? actual != null : !expected.equals(actual)) throw new AssertionError(message + ": expected=" + expected + " actual=" + actual); }
}
