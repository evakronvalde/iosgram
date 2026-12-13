package org.telegram.ui.iosgram;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/** JVM golden tests for the deterministic Wrapped Stage 2 core. Run with -ea. */
public final class WrappedStage2VerificationTest {
    private static final long BASE = 1767225600L; // 2026-01-01 00:00 UTC

    public static void main(String[] args) throws Exception {
        testRussianAndSensitive();
        testRichDuetAndVolumeIndependence();
        testSparseAndOneSidedGates();
        testEchoForwardAndSensitiveExclusion();
        testExactVersusApproximateHobby();
        testSanitizerCanaries();
        testAdaptiveDeckAndReelTimeline();
        testIsolatedSavedCallsAndStoriesDeck();
        testYearTimeZonePolicy();
        testReactionCursorAndFloodPolicy();
        testCompletionFreshnessAndRunPermitPolicy();
        testVerifiedSqliteBackup();
        System.out.println("WrappedStage2VerificationTest: OK");
    }

    private static void testRussianAndSensitive() {
        eq(IosgramWrappedSharedCode.normalizePhrase("Байкал"), IosgramWrappedSharedCode.normalizePhrase("Байкалом"), "Russian case normalization");
        check(IosgramWrappedSharedCode.isSensitive("Мой диагноз депрессия, не хочу это обсуждать"), "health filter");
        check(IosgramWrappedSharedCode.isSensitive("Запиши номер карты 4111 1111 1111 1111"), "card filter");
        check(IosgramWrappedSharedCode.containsPii("пиши на test@example.com"), "email PII");
        check(!IosgramWrappedSharedCode.isSensitive("Смотрели Дюну и спорили о политике Арракиса"), "ordinary sharp film discussion allowed");
    }

    private static void testRichDuetAndVolumeIndependence() {
        List<IosgramWrappedSharedCode.MessageSample> corpus = richCorpus(1);
        IosgramWrappedSharedCode.Result a = build(corpus);
        check(a.available, "rich duet eligible: " + a.reason);
        check(a.score >= 55, "rich semantic overlap should be strong, got " + a.score);
        check(a.myMessages >= 50 && a.peerMessages >= 50, "two-sided counts");
        check(hasEvidence(a, "interest", "Deftones"), "Deftones evidence");
        check(hasEvidence(a, "interest", "Байкал"), "Baikal evidence");
        check(hasEvidenceKind(a, "adopted_phrase"), "next-day adopted phrase");

        List<IosgramWrappedSharedCode.MessageSample> repeated = new ArrayList<>();
        for (int copy = 0; copy < 4; copy++) {
            for (IosgramWrappedSharedCode.MessageSample m : corpus) {
                repeated.add(new IosgramWrappedSharedCode.MessageSample(m.id * 10 + copy, m.timestampSec, m.outgoing,
                    m.text, m.replyToId, m.forwarded, m.protectedContent, m.explicitConcepts, m.mediaKeys));
            }
        }
        IosgramWrappedSharedCode.Result b = build(repeated);
        eq(a.score, b.score, "4x identical message volume must not inflate compatibility");
        eq(a.interests, b.interests, "interest score volume-independent");
        eq(a.phrases, b.phrases, "phrase score volume-independent");
        eq(a.score, build(corpus).score, "deterministic score");
    }

    private static void testSparseAndOneSidedGates() {
        List<IosgramWrappedSharedCode.MessageSample> sparse = new ArrayList<>();
        sparse.add(new IosgramWrappedSharedCode.MessageSample(1, BASE, true, "Deftones и Байкал, ну это уже классика"));
        sparse.add(new IosgramWrappedSharedCode.MessageSample(2, BASE + 86400, false, "Deftones и Байкалом, ну это уже классика"));
        IosgramWrappedSharedCode.Result r = new IosgramWrappedSharedCode.Builder().addAll(sparse).build();
        check(!r.available && r.score == -1, "two messages cannot produce 100%");
        eq("insufficient_two_sided_messages", r.reason, "sparse reason");

        List<IosgramWrappedSharedCode.MessageSample> oneSided = new ArrayList<>();
        for (IosgramWrappedSharedCode.MessageSample m : richCorpus(1)) if (m.outgoing) oneSided.add(m);
        check(!new IosgramWrappedSharedCode.Builder().addAll(oneSided).build().available, "one-sided history gate");
    }

    private static void testEchoForwardAndSensitiveExclusion() {
        List<IosgramWrappedSharedCode.MessageSample> list = richCorpus(1);
        // Replace organic phrase occurrences with immediate echoes and add sensitive/forwarded canaries.
        list.add(new IosgramWrappedSharedCode.MessageSample(90001, BASE + 40L * 86400, true,
            "секретный маркер совместимости", 0, false, false, Arrays.asList("deftones"), Arrays.asList("sticker:echo")));
        list.add(new IosgramWrappedSharedCode.MessageSample(90002, BASE + 40L * 86400 + 30, false,
            "секретный маркер совместимости", 90001, false, false, Arrays.asList("deftones"), Arrays.asList("sticker:echo")));
        list.add(new IosgramWrappedSharedCode.MessageSample(90003, BASE + 41L * 86400, true,
            "Мой диагноз депрессия и паспорт 4111 1111 1111 1111", 0, false, false, null, null));
        list.add(new IosgramWrappedSharedCode.MessageSample(90004, BASE + 42L * 86400, false,
            "Deftones", 0, true, false, null, null));
        IosgramWrappedSharedCode.Result r = build(list);
        for (IosgramWrappedSharedCode.Evidence e : r.evidence) {
            check(!e.label.contains("секретный маркер"), "immediate echo excluded");
            check(!e.label.contains("диагноз") && !e.label.contains("паспорт"), "sensitive evidence excluded");
        }
        for (IosgramWrappedSharedCode.Utterance u : r.localUtterances) {
            check(!u.text.contains("диагноз"), "sensitive AI candidate excluded");
        }
    }

    private static void testExactVersusApproximateHobby() {
        List<IosgramWrappedSharedCode.MessageSample> exact = new ArrayList<>();
        List<IosgramWrappedSharedCode.MessageSample> approximate = new ArrayList<>();
        for (int d = 0; d < 20; d++) {
            long t = BASE + d * 86400L;
            exact.add(msg(d * 10 + 1, t + 72000, true, "Снова trail running и музыка Deftones 😂"));
            exact.add(msg(d * 10 + 2, t + 75600, false, "Тоже trail running под Deftones 🔥"));
            approximate.add(msg(d * 10 + 1, t + 72000, true, "Снова trail running и музыка Deftones 😂"));
            approximate.add(msg(d * 10 + 2, t + 75600, false, "Готовлюсь к marathon под Deftones 🔥"));
        }
        IosgramWrappedSharedCode.Result a = new IosgramWrappedSharedCode.Builder().addAll(exact).build();
        IosgramWrappedSharedCode.Result b = new IosgramWrappedSharedCode.Builder().addAll(approximate).build();
        if (a.available && b.available) {
            check(a.interests > b.interests, "trail_running ↔ marathon is approximate, not exact score overlap");
        } else {
            check(!b.available || b.interests < a.interests, "approximate hobbies must not fake exact overlap");
        }
    }


    private static void testSanitizerCanaries() {
        check(IosgramWrappedSanitizer.cleanUtterance("Иван Петров, позвони мне завтра вечером") == null, "full name canary rejected");
        check(IosgramWrappedSanitizer.cleanUtterance("Встретимся на улице Ленина дом 18 квартира 4") == null, "address canary rejected");
        check(IosgramWrappedSanitizer.cleanUtterance("Мой пароль superSecret123 не сохраняй") == null, "password canary rejected");
        check(IosgramWrappedSanitizer.cleanUtterance("План на выходные: сначала десятка, потом никаких планов.") != null, "ordinary playful utterance allowed");
        eq("neon rain", IosgramWrappedSanitizer.cleanEnglishQuery("Neon rain!"), "short English visual query");
        check(IosgramWrappedSanitizer.cleanEnglishQuery("sad digital nomad energy") == null, "abstract-only query rejected");
        check(IosgramWrappedSanitizer.cleanEnglishQuery("night train window neon rain") == null, "five-word query rejected");
        check(IosgramWrappedSanitizer.cleanEnglishQuery("passport photo") == null, "sensitive image query rejected");
        String safeJson = "{\"schema_version\":1,\"period\":{\"from\":\"2026-01-01\",\"to\":\"2026-12-12\"},\"evidence\":[{\"id\":\"U01\",\"text\":\"Сначала кофе, потом уже спасаем маршрут.\"}]}";
        check(IosgramWrappedSanitizer.isSerializedDigestSafe(safeJson), "safe serialized digest: " + safeJson);
        check(!IosgramWrappedSanitizer.isSerializedDigestSafe(safeJson.replace("Сначала кофе", "Паспорт 4111 1111 1111 1111")), "serialized canary blocked");
        check(!IosgramWrappedSanitizer.isSerializedDigestSafe("{\"dialog_id\":123}"), "Telegram identifiers are outside digest schema");
    }

    private static void testAdaptiveDeckAndReelTimeline() {
        IosgramWrappedDeck.Facts f = new IosgramWrappedDeck.Facts();
        f.year = 2026; f.sentMessages = 18420; f.wordsWritten = 96000; f.charsWritten = 550000;
        f.activeDays = 211; f.longestStreak = 34; f.currentStreak = 8; f.busiestDayCount = 241; f.busiestDayLabel = "12 сентября";
        f.peakHour = 22; f.peakMonth = 8; f.nightMessages = 6900; f.weekendMessages = 4800; f.questions = 1400; f.laughs = 900; f.replies = 2200;
        f.links = 180; f.files = 75; f.voiceCount = 120; f.roundCount = 14; f.voiceSeconds = 5400;
        f.photos = 900; f.videos = 180; f.gifs = 90; f.stickers = 700; f.ownChannelPosts = 44; f.ownChannelViews = 150000;
        f.longestMessageChars = 1800; f.longestMessageChat = "Аня"; f.firstMessageChat = "Аня";
        Arrays.fill(f.months, 1200); Arrays.fill(f.hours, 80); Arrays.fill(f.weekdays, 1200);
        f.people.add(new IosgramWrappedDeck.Item("1", "Аня", 4200, ""));
        f.groups.add(new IosgramWrappedDeck.Item("2", "Беговой клуб", 1700, ""));
        f.channels.add(new IosgramWrappedDeck.Item("3", "Канал", 900, ""));
        for (int i = 0; i < 6; i++) {
            f.words.add(new IosgramWrappedDeck.Item("w" + i, "слово" + i, 40 - i, ""));
            f.emoji.add(new IosgramWrappedDeck.Item("e" + i, "🔥", 30 - i, ""));
            f.topics.add(new IosgramWrappedDeck.Item("t" + i, "Тема " + i, 80 - i, ""));
            f.tracks.add(new IosgramWrappedDeck.Item("m" + i, "Track " + i, 20 - i, "Artist"));
        }
        f.duet = new IosgramWrappedDeck.Duet(1, "Аня", build(richCorpus(1)), false, 144);
        f.manifest.fromAi = true; f.manifest.model = "glm-test";
        for (int i = 0; i < 4; i++) {
            IosgramWrappedDeck.Visual v = new IosgramWrappedDeck.Visual("v" + i, Arrays.asList("night train"), Arrays.<String>asList(), new int[]{0xFF071422, 0xFF7565E8});
            f.manifest.cards.add(new IosgramWrappedDeck.VibeCard(i == 0 ? "aesthetic" : i == 1 ? "decade" : i == 2 ? "universe" : "extra", "Образ " + i, "Персональный текст", Arrays.asList("S1"), v));
        }
        f.manifest.roast = "Дружеский roast";
        IosgramWrappedDeck.Deck deck = IosgramWrappedDeck.planPersonal(f);
        check(deck.slides.size() >= 10 && deck.slides.size() <= 15, "adaptive 10–15 scene deck, got " + deck.slides.size());
        eq(IosgramWrappedDeck.Kind.COVER, deck.slides.get(0).kind, "cover preserved");
        eq(IosgramWrappedDeck.Kind.FINALE, deck.slides.get(deck.slides.size() - 1).kind, "finale preserved");
        int ai = 0; boolean duet = false;
        for (IosgramWrappedDeck.Slide slide : deck.slides) {
            if (slide.ai) ai++;
            if (slide.kind == IosgramWrappedDeck.Kind.DUET) {
                duet = true;
                check("~".length() == 1 && slide.hero.startsWith("~") && slide.hero.endsWith("%"), "direct playful compatibility");
            }
            check(slide.durationMs >= 2600 && slide.durationMs <= 5400, "adaptive live duration");
        }
        check(duet, "Duet survives planner overflow");
        check(ai >= 1 && ai <= 3, "AI Vibe pack capped at 3, got " + ai);
        IosgramWrappedDeck.Timeline timeline = IosgramWrappedDeck.buildReelTimeline(deck);
        check(timeline.totalMs >= 24000 && timeline.totalMs <= 45000, "Reel 24–45 s, got " + timeline.totalMs);
        check(timeline.frameAt(0).slide == timeline.frames.get(0).slide, "timeline reuses unified SlideSpec");
        long sum = 0;
        for (IosgramWrappedDeck.Frame frame : timeline.frames) { eq(sum, frame.startMs, "contiguous reel frame"); sum += frame.durationMs; }
        eq(timeline.totalMs, sum, "timeline total");

        IosgramWrappedDeck.Facts shortYear = new IosgramWrappedDeck.Facts();
        shortYear.year = 2026; shortYear.sentMessages = 8; shortYear.wordsWritten = 42;
        IosgramWrappedDeck.Deck small = IosgramWrappedDeck.planPersonal(shortYear);
        eq("Короткий год", small.slides.get(0).title, "honest short-year cover");
        for (IosgramWrappedDeck.Slide slide : small.slides) check(slide.kind != IosgramWrappedDeck.Kind.DUET, "no invented Duet");

        IosgramWrappedDeck.Facts unavailableDuet = new IosgramWrappedDeck.Facts();
        unavailableDuet.sentMessages = 80; unavailableDuet.wordsWritten = 500;
        unavailableDuet.duet = new IosgramWrappedDeck.Duet(2, "Борис", new IosgramWrappedSharedCode.Builder().add(new IosgramWrappedSharedCode.MessageSample(1, BASE, true, "привет")).build(), false, 1);
        IosgramWrappedDeck.Deck noFake = IosgramWrappedDeck.planPersonal(unavailableDuet);
        for (IosgramWrappedDeck.Slide slide : noFake.slides) if (slide.kind == IosgramWrappedDeck.Kind.DUET) check(!slide.hero.matches("~\\d+%"), "ineligible pair never displays a percentage");
    }

    private static void testIsolatedSavedCallsAndStoriesDeck() {
        IosgramWrappedDeck.Facts saved = new IosgramWrappedDeck.Facts();
        saved.year = 2026; saved.ru = false; saved.savedItems = 20; saved.savedForwards = 17; saved.savedMedia = 2;
        IosgramWrappedDeck.Deck savedDeck = IosgramWrappedDeck.planPersonal(saved);
        eq(0, savedDeck.facts.sentMessages, "Saved-only stream never becomes sent messages");
        check(savedDeck.facts.people.isEmpty(), "Saved Messages never becomes a person");
        eq("20", slide(savedDeck, "saver").hero, "Saver branch works at exact gate");
        eq("20", slide(savedDeck, "numbers").hero, "activity-only numbers uses separate event total");

        IosgramWrappedDeck.Facts mixed = new IosgramWrappedDeck.Facts();
        mixed.year = 2026; mixed.ru = false; mixed.sentMessages = 100; mixed.wordsWritten = 500; mixed.activeDays = 10;
        mixed.ownChannelPosts = 10; mixed.links = 10; mixed.savedItems = 20;
        IosgramWrappedDeck.Deck mixedDeck = IosgramWrappedDeck.planPersonal(mixed);
        eq("100", slide(mixedDeck, "numbers").hero, "Saved items do not inflate personal hero");
        eq("saver", findBranch(mixedDeck), "normalized 20/10 Saved beats 10/10 Creator and Curator");
        check(!slide(mixedDeck, "numbers").chips.isEmpty(), "Saved appears as an isolated token");

        IosgramWrappedDeck.Facts stories = new IosgramWrappedDeck.Facts();
        stories.year = 2026; stories.ru = false; stories.storyCount = 5; stories.storyViews = 125;
        stories.storyPhotos = 3; stories.storyVideos = 2; stories.storyMusicCount = 1;
        stories.storyArchiveKnown = true; stories.storyArchiveComplete = false;
        IosgramWrappedDeck.Deck storyDeck = IosgramWrappedDeck.planPersonal(stories);
        eq(0, storyDeck.facts.sentMessages, "Stories do not inflate message totals");
        eq("stories", findBranch(storyDeck), "Stories branch works at exact gate");
        check(slide(storyDeck, "stories").copy.contains("gaps"), "partial archive is explicitly labelled");
        eq("5", slide(storyDeck, "media").hero, "Story-only media scene has real archive hero");
        stories.storyArchiveComplete = true;
        IosgramWrappedDeck.Deck completeStoryDeck = IosgramWrappedDeck.planPersonal(stories);
        check(!storyDeck.manifestKey.equals(completeStoryDeck.manifestKey),
            "Story completion transition invalidates cached deck manifest");
        check(slide(completeStoryDeck, "stories").copy.contains("for this year"),
            "complete copy is scoped to the verified year");
        stories.allTime = true;
        IosgramWrappedDeck.Deck allTimeStories = IosgramWrappedDeck.planPersonal(stories);
        check(slide(allTimeStories, "stories").copy.contains("Unscanned years"),
            "all-time Story copy never claims unscanned years are complete");
        check(slide(allTimeStories, "media").copy.contains("Unscanned years"),
            "all-time media copy scopes Story evidence to synced years");

        IosgramWrappedDeck.Facts tie = new IosgramWrappedDeck.Facts();
        tie.year = 2026; tie.sentMessages = 50; tie.ownChannelPosts = 10; tie.links = 10; tie.savedItems = 10; tie.storyCount = 5;
        eq("creator", findBranch(IosgramWrappedDeck.planPersonal(tie)), "equal normalized branches use stable tie order");

        IosgramWrappedDeck.Facts calls = new IosgramWrappedDeck.Facts();
        calls.year = 2026; calls.ru = false; calls.callsConnected = 2; calls.callsMissed = 1; calls.videoCalls = 1;
        calls.callSeconds = 90; calls.longestCallSeconds = 45; calls.longestCallPeer = "Alice";
        calls.callCoverageDone = 1; calls.callCoverageTotal = 3;
        IosgramWrappedDeck.Deck callDeck = IosgramWrappedDeck.planPersonal(calls);
        IosgramWrappedDeck.Slide callSlide = slide(callDeck, "calls");
        eq("1 min", callSlide.hero, "call duration is measured time");
        eq("45 s", callSlide.metrics.get(callSlide.metrics.size() - 1).value, "sub-minute record is not rounded to fake zero minutes");
        check(callSlide.copy.contains("1/3"), "call coverage is visible");
        eq(0, callDeck.facts.sentMessages, "calls never inflate text totals");
    }

    private static IosgramWrappedDeck.Slide slide(IosgramWrappedDeck.Deck deck, String id) {
        for (IosgramWrappedDeck.Slide slide : deck.slides) if (id.equals(slide.id)) return slide;
        throw new AssertionError("missing slide " + id);
    }

    private static String findBranch(IosgramWrappedDeck.Deck deck) {
        for (IosgramWrappedDeck.Slide slide : deck.slides) if (slide.kind == IosgramWrappedDeck.Kind.BRANCH) return slide.id;
        throw new AssertionError("missing branch");
    }

    private static void testVerifiedSqliteBackup() throws Exception {
        final File dir = Files.createTempDirectory("wrapped-backup-test").toFile();
        try {
            final File source = new File(dir, "wrapped.db");
            final File backup = new File(dir, "wrapped.db.pre-saved-v7.bak");
            final byte[] bytes = new byte[4096];
            final byte[] header = "SQLite format 3\u0000".getBytes("US-ASCII");
            System.arraycopy(header, 0, bytes, 0, header.length);
            for (int i = header.length; i < bytes.length; i++) bytes[i] = (byte) (i * 31);
            try (FileOutputStream out = new FileOutputStream(source)) { out.write(bytes); }
            final String digest = IosgramWrappedBackup.copySQLiteBackup(source, backup);
            eq(digest, IosgramWrappedBackup.verifiedBackupDigest(backup, digest, bytes.length), "fresh backup verifies");
            eq(null, IosgramWrappedBackup.verifiedBackupDigest(backup, digest, bytes.length + 1), "wrong length rejected");
            eq(null, IosgramWrappedBackup.verifiedBackupDigest(backup, null, bytes.length), "missing digest never trusted");
            eq(null, IosgramWrappedBackup.verifiedBackupDigest(backup,
                new String(new char[64]).replace('\0', '0'), bytes.length), "wrong digest rejected");
            // Same-length corruption used to pass the old length-only reuse gate.
            bytes[2048] ^= 0x55;
            try (FileOutputStream out = new FileOutputStream(backup)) { out.write(bytes); }
            eq(null, IosgramWrappedBackup.verifiedBackupDigest(backup, digest, bytes.length), "same-length corruption rejected");
            bytes[2048] ^= 0x55;
            eq(digest, IosgramWrappedBackup.copySQLiteBackup(source, backup), "atomic replacement restores valid backup");
            eq(digest, IosgramWrappedBackup.verifiedBackupDigest(backup, digest.toUpperCase(), bytes.length),
                "hex case is normalized");
            final File bad = new File(dir, "bad.db");
            bytes[0] = 'X';
            try (FileOutputStream out = new FileOutputStream(bad)) { out.write(bytes); }
            boolean rejected = false;
            try { IosgramWrappedBackup.copySQLiteBackup(bad, new File(dir, "bad.bak")); }
            catch (IllegalStateException expected) { rejected = "sqlite_header".equals(expected.getMessage()); }
            check(rejected, "full SQLite format header is mandatory");
        } finally {
            final File[] files = dir.listFiles();
            if (files != null) for (File file : files) file.delete();
            dir.delete();
        }
    }

    private static void testYearTimeZonePolicy() {
        final TimeZone previous = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Moscow"));
            eq("Europe/Moscow", IosgramWrappedTimePolicy.deviceZoneId(), "device IANA zone");
            eq("America/New_York", IosgramWrappedTimePolicy.lockedOrDevice("America/New_York",
                TimeZone.getDefault().getID()), "travel cannot replace account-year lock");
            check(!IosgramWrappedTimePolicy.isValidZoneId("../../UTC"), "path-like zone rejected");
            check(!IosgramWrappedTimePolicy.isValidZoneId("GMT+99:00"), "invalid fixed offset rejected");
            check(IosgramWrappedTimePolicy.isValidZoneId("GMT+05:45"), "quarter-hour fixed offset accepted");

            final long jan1Utc = 1767227400L; // 2026-01-01 00:30 UTC
            eq("2026-01-01", IosgramWrappedTimePolicy.dayKey(jan1Utc, "Europe/Moscow"), "Moscow new year");
            eq("2025-12-31", IosgramWrappedTimePolicy.dayKey(jan1Utc, "America/New_York"), "New York previous day/year");
            final int[] nyBounds = IosgramWrappedTimePolicy.yearBounds(2026, "America/New_York", jan1Utc);
            eq(1767243600, nyBounds[0], "New York year begins at 05:00 UTC");
            eq("2026-01-01", IosgramWrappedTimePolicy.dayKey(nyBounds[0], "America/New_York"), "locked lower bound day");
            eq("2026-12-31", IosgramWrappedTimePolicy.dayKey(nyBounds[1], "America/New_York"), "locked upper bound day");
            for (String zoneId : Arrays.asList("America/New_York", "Europe/Moscow", "Pacific/Apia")) {
                int[] previousYear = IosgramWrappedTimePolicy.yearBounds(2025, zoneId, jan1Utc);
                int[] nextYear = IosgramWrappedTimePolicy.yearBounds(2026, zoneId, jan1Utc);
                eq(previousYear[1] + 1, nextYear[0], "one account zone keeps year bounds contiguous in " + zoneId);
            }

            // US 2026 DST transitions: 2026-03-08 07:00 UTC and 2026-11-01 06:00 UTC.
            eq(-300, IosgramWrappedTimePolicy.offsetMinutes("America/New_York", 1772951400L), "before spring DST");
            eq(-240, IosgramWrappedTimePolicy.offsetMinutes("America/New_York", 1772955000L), "after spring DST");
            eq(-240, IosgramWrappedTimePolicy.offsetMinutes("America/New_York", 1793511000L), "before autumn DST");
            eq(-300, IosgramWrappedTimePolicy.offsetMinutes("America/New_York", 1793514600L), "after autumn DST");
            eq(180, IosgramWrappedTimePolicy.offsetMinutes("Europe/Moscow", 1772955000L), "Moscow has no 2026 DST");
            check(IosgramWrappedTimePolicy.isCurrentYear(2026, "Europe/Moscow", jan1Utc), "Moscow 2026 current year");
            check(!IosgramWrappedTimePolicy.isCurrentYear(2026, "America/New_York", jan1Utc), "UTC midnight still 2025 in New York");
            check(!IosgramWrappedTimePolicy.isCurrentYear(0, "Europe/Moscow", jan1Utc), "All time is never a current year");

            IosgramWrappedTimePolicy.Inference fresh = IosgramWrappedTimePolicy.infer(
                false, "Europe/Moscow", Collections.<IosgramWrappedTimePolicy.Sample>emptyList());
            check(!fresh.assumed && !fresh.mismatch, "fresh first sync is an exact lock");
            List<IosgramWrappedTimePolicy.Sample> nyEvidence = Arrays.asList(
                new IosgramWrappedTimePolicy.Sample(1772951400L, -300),
                new IosgramWrappedTimePolicy.Sample(1793514600L, -300),
                new IosgramWrappedTimePolicy.Sample(1772955000L, -240));
            IosgramWrappedTimePolicy.Inference inferredNy = IosgramWrappedTimePolicy.infer(
                true, "America/New_York", nyEvidence);
            eq("America/New_York", inferredNy.zoneId, "legacy DST evidence matches IANA rules");
            check(inferredNy.assumed && !inferredNy.mismatch, "legacy lock is honestly marked assumed");
            IosgramWrappedTimePolicy.Inference fixed = IosgramWrappedTimePolicy.infer(true, "America/New_York",
                Collections.singletonList(new IosgramWrappedTimePolicy.Sample(jan1Utc, 180)));
            eq("GMT+03:00", fixed.zoneId, "single unfamiliar legacy offset uses exact fixed offset");
            check(fixed.assumed && !fixed.mismatch, "fixed legacy offset does not invent DST");
            IosgramWrappedTimePolicy.Inference mismatch = IosgramWrappedTimePolicy.infer(
                true, "UTC", nyEvidence);
            check(mismatch.assumed && mismatch.mismatch, "unfamiliar mixed DST offsets require authoritative resync");
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    private static final class ReactionRow {
        final int date, mid;
        final long uid;
        ReactionRow(int date, int mid, long uid) { this.date = date; this.mid = mid; this.uid = uid; }
        String key() { return date + ":" + mid + ":" + uid; }
    }

    private static void testCompletionFreshnessAndRunPermitPolicy() {
        // Story-only years are complete with zero dialogs, but never with an interrupted archive cursor.
        check(IosgramWrappedSyncPolicy.allPeriodsComplete(true, false, true, true, true, false, false),
            "zero-dialog Story-only year can complete");
        check(!IosgramWrappedSyncPolicy.allPeriodsComplete(true, false, true, false, true, false, false),
            "missing Story archive blocks all-period completion");
        check(!IosgramWrappedSyncPolicy.allPeriodsComplete(true, true, false, true, true, false, false),
            "failed secondary year blocks all-period completion");
        check(!IosgramWrappedSyncPolicy.allPeriodsComplete(true, true, true, false, true, false, false),
            "secondary Story failure blocks all-period completion");
        check(IosgramWrappedSyncPolicy.requiresFullStoryWalk(false, true, 91),
            "legacy done=1 plus nonzero offset still resumes full Story walk");
        eq(91, IosgramWrappedSyncPolicy.storyResumeOffset(false, true, 91, 5000L),
            "interrupted Story offset survives done=1 when its original scan survives");
        eq(0, IosgramWrappedSyncPolicy.storyResumeOffset(false, true, 91, 0L),
            "legacy Story offset without a scan ID restarts instead of tombstoning an unseen prefix");
        eq(0, IosgramWrappedSyncPolicy.storyResumeOffset(false, true, 0, 5000L),
            "complete fresh Story pass starts at newest ID");
        eq(0, IosgramWrappedSyncPolicy.storyResumeOffset(true, true, 0, 5000L),
            "explicit full refresh starts at newest ID");
        eq(5000L, IosgramWrappedSyncPolicy.storyWalkScanId(true, 91, 5000L, 9000L),
            "resumed done=1 Story walk keeps the prefix scan ID");
        eq(9000L, IosgramWrappedSyncPolicy.storyWalkScanId(true, 0, 5000L, 9000L),
            "from-zero authoritative Story walk gets a fresh scan ID");
        eq(9000L, IosgramWrappedSyncPolicy.storyWalkScanId(false, 0, 5000L, 9000L),
            "soft Story refresh has its own non-tombstoning timestamp");
        check(IosgramWrappedSyncPolicy.storyWatermarkDone(false, false),
            "bounded soft Story refresh preserves prior archive completion");
        check(!IosgramWrappedSyncPolicy.storyWatermarkDone(false, true),
            "truncated authoritative Story walk owns a resume offset");
        Object runningPermit = new Object();
        check(IosgramWrappedSyncPolicy.canStartDuet(null, 3, 3), "idle current-generation account admits Duet");
        check(!IosgramWrappedSyncPolicy.canStartDuet(runningPermit, 3, 3),
            "even a cancelling year coordinator excludes a new Duet");
        check(!IosgramWrappedSyncPolicy.canStartDuet(null, 2, 3), "stale account generation cannot start Duet");
        check(IosgramWrappedSyncPolicy.canPublishFinishedState(null, null, 12, 12, 3, 3),
            "sole retiring coordinator publishes its final state");
        check(!IosgramWrappedSyncPolicy.canPublishFinishedState(runningPermit, null, 12, 12, 3, 3),
            "successor active permit suppresses stale finished state");
        check(!IosgramWrappedSyncPolicy.canPublishFinishedState(null, runningPermit, 12, 12, 3, 3),
            "successor running permit suppresses stale finished state");
        check(!IosgramWrappedSyncPolicy.canPublishFinishedState(null, null, 12, 13, 3, 3),
            "pause epoch suppresses stale finished state");
        check(!IosgramWrappedSyncPolicy.canPublishFinishedState(null, null, 12, 12, 2, 3),
            "account generation suppresses stale finished state");
        check(IosgramWrappedSyncPolicy.isStoryArchiveComplete(true, 0), "Story completion requires done and zero offset");
        check(!IosgramWrappedSyncPolicy.isStoryArchiveComplete(true, 7), "Story done flag cannot hide a pending offset");

        check(IosgramWrappedSyncPolicy.isDialogTargetFresh(2, true, 0L, 500, 500, 120, 100, 200),
            "current top MID covered by completed v2 scan");
        check(!IosgramWrappedSyncPolicy.isDialogTargetFresh(2, true, 0L, 499, 500, 120, 100, 200),
            "new current-year top message invalidates stale Done watermark");
        check(IosgramWrappedSyncPolicy.isDialogTargetFresh(2, true, 0L, 499, 500, 201, 100, 200),
            "newer next-year message does not invalidate previous-year coverage");
        check(!IosgramWrappedSyncPolicy.isDialogTargetFresh(1, true, 0L, 500, 500, 120, 100, 200),
            "legacy facts are incomplete");
        check(!IosgramWrappedSyncPolicy.isDialogTargetFresh(2, true, 42L, 500, 500, 120, 100, 200),
            "unfinished authoritative scan is incomplete");

        Object oldPermit = new Object(), newPermit = new Object();
        check(IosgramWrappedSyncPolicy.isPermitWriteAllowed(oldPermit, oldPermit, 7, 7, 3, 3, false),
            "owner permit can write");
        check(!IosgramWrappedSyncPolicy.isPermitWriteAllowed(oldPermit, newPermit, 7, 7, 3, 3, false),
            "same numeric epoch/generation cannot resurrect a superseded worker");
        check(!IosgramWrappedSyncPolicy.isPermitWriteAllowed(oldPermit, oldPermit, 7, 7, 3, 3, true),
            "cancelled run cannot publish a final checkpoint");
        check(!IosgramWrappedSyncPolicy.canClearFloodDeadline(10_000L, 20_000L, 10_001L),
            "stale worker cannot erase newer flood deadline");
        check(IosgramWrappedSyncPolicy.canClearFloodDeadline(10_000L, 10_000L, 10_001L),
            "exact expired deadline may clear");
        check(!IosgramWrappedSyncPolicy.canClearRestoredFloodDeadline(9_000L, 20_000L, 10_000L),
            "expired persisted restore cannot erase concurrent newer deadline");
        check(IosgramWrappedSyncPolicy.canClearRestoredFloodDeadline(9_000L, 9_000L, 10_000L),
            "matching expired persisted restore clears");
        check(!IosgramWrappedSyncPolicy.canScheduleResume(3, 3, 4, 5),
            "old six-hour runnable is replaced by newer schedule epoch");
        check(IosgramWrappedSyncPolicy.canScheduleResume(3, 3, 5, 5), "latest schedule epoch may resume");
    }

    private static void testReactionCursorAndFloodPolicy() {
        List<ReactionRow> rows = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (int i = 0; unique.size() < 4505; i++) {
            // Same-date and same-MID cross-dialog ties make ORDER BY date alone insufficient.
            ReactionRow row = new ReactionRow(100 + i / 997, 1000 + (i % 1300), -100000L - (i % 7));
            if (unique.add(row.key())) rows.add(row);
        }
        Collections.reverse(rows); // insertion order deliberately opposes scan order
        Collections.sort(rows, Comparator.comparingInt((ReactionRow r) -> r.date)
            .thenComparingInt(r -> r.mid).thenComparingLong(r -> r.uid));
        IosgramWrappedSyncPolicy.ReactionCursor cursor = IosgramWrappedSyncPolicy.ReactionCursor.start(100);
        Set<String> visited = new HashSet<>();
        Map<String, Integer> idempotentFacts = new HashMap<>();
        int pages = 0;
        while (true) {
            int count = 0;
            ReactionRow last = null;
            for (ReactionRow row : rows) {
                if (!cursor.isAfter(row.date, row.mid, row.uid)) continue;
                check(visited.add(row.key()), "keyset scan visited a row twice");
                idempotentFacts.put(row.mid + ":" + row.uid, 1);
                last = row;
                if (++count == 1000) break;
            }
            pages++;
            if (last == null) {
                cursor = new IosgramWrappedSyncPolicy.ReactionCursor(cursor.date, cursor.mid, cursor.uid, true);
                break;
            }
            cursor = cursor.advance(last.date, last.mid, last.uid, false);
            if (count < 1000) {
                cursor = new IosgramWrappedSyncPolicy.ReactionCursor(cursor.date, cursor.mid, cursor.uid, true);
                break;
            }
        }
        eq(4505, visited.size(), "4000+ local rows are all covered without max-date skips");
        eq(4505, idempotentFacts.size(), "per-message reaction facts are unique");
        check(pages >= 5, "fixture actually exercised multiple bounded pages");
        for (ReactionRow row : rows.subList(0, 1000)) idempotentFacts.put(row.mid + ":" + row.uid, 1);
        eq(4505, idempotentFacts.size(), "page replay adds zero duplicate facts");
        IosgramWrappedSyncPolicy.ReactionCursor restored = IosgramWrappedSyncPolicy.ReactionCursor.parse(
            cursor.encode(), 100);
        check(restored.complete && restored.date == cursor.date && restored.mid == cursor.mid && restored.uid == cursor.uid,
            "v2 cursor round-trip");
        IosgramWrappedSyncPolicy.ReactionCursor legacy = IosgramWrappedSyncPolicy.ReactionCursor.parse("1767225600", 100);
        check(!legacy.complete && legacy.date == 99, "legacy max-date watermark restarts from lower bound");
        check(!IosgramWrappedSyncPolicy.ReactionCursor.parse("v2|bad", 100).complete, "malformed cursor fails closed");

        long now = 1_800_000_000_000L;
        check(IosgramWrappedSyncPolicy.reactionCycleDue(false, now, now, 2026, 2026), "partial pass resumes immediately");
        check(!IosgramWrappedSyncPolicy.reactionCycleDue(true, now - 1000, now, 2026, 2026), "current-year 24h TTL");
        check(IosgramWrappedSyncPolicy.reactionCycleDue(true,
            now - IosgramWrappedSyncPolicy.CURRENT_YEAR_REACTION_CYCLE_MS, now, 2026, 2026), "current-year refresh due");
        check(!IosgramWrappedSyncPolicy.reactionCycleDue(true,
            now - IosgramWrappedSyncPolicy.CURRENT_YEAR_REACTION_CYCLE_MS, now, 2025, 2026), "past-year 30d TTL");
        check(IosgramWrappedSyncPolicy.reactionCycleDue(true,
            now - IosgramWrappedSyncPolicy.PAST_YEAR_REACTION_CYCLE_MS, now, 2025, 2026), "past-year refresh due");
        check(IosgramWrappedSyncPolicy.reactionCycleDue(true, now + 1000, now, 2026, 2026), "wall-clock rollback rescans");

        eq(902_000L, IosgramWrappedSyncPolicy.floodDeadlineMs(1000L, 0L, 900), "FLOOD_WAIT_900 is not capped at 180s");
        eq(3_602_000L, IosgramWrappedSyncPolicy.floodDeadlineMs(1000L, 0L, 3600), "one-hour server wait plus skew guard");
        eq(5_000_000L, IosgramWrappedSyncPolicy.floodDeadlineMs(1000L, 5_000_000L, 900), "parallel errors never shorten deadline");
        eq(3000L, IosgramWrappedSyncPolicy.floodDeadlineMs(1000L, 0L, 0), "minimum one-second wait plus skew guard");
        check(IosgramWrappedSyncPolicy.floodDeadlineMs(Long.MAX_VALUE - 5, 0, Integer.MAX_VALUE) > 0,
            "flood deadline cannot overflow into the past");
        check(!IosgramWrappedSyncPolicy.shouldYieldForFlood(600_000L), "ten-minute wait stays inline");
        check(IosgramWrappedSyncPolicy.shouldYieldForFlood(600_001L), "long wait yields to persistent resume");
        check(IosgramWrappedSyncPolicy.isRunWriteAllowed(7, 7, 3, 3), "current run may commit");
        check(!IosgramWrappedSyncPolicy.isRunWriteAllowed(7, 8, 3, 3), "pause/new epoch fences delayed checkpoint");
        check(!IosgramWrappedSyncPolicy.isRunWriteAllowed(7, 7, 3, 4), "logout generation fences delayed checkpoint");
        check(!IosgramWrappedSyncPolicy.isRunWriteAllowed(0, 0, 3, 3), "idle store is not a sync writer");
    }

    private static List<IosgramWrappedSharedCode.MessageSample> richCorpus(int ignored) {
        List<IosgramWrappedSharedCode.MessageSample> out = new ArrayList<>();
        int id = 100;
        for (int d = 0; d < 24; d++) {
            long t = BASE + d * 86400L;
            for (int k = 0; k < 3; k++) {
                String phrase = ", ну это уже классика";
                String aText = "Слушаю Deftones и вспоминаю Байкал" + (d % 7 == 0 && k == 0 ? phrase : "") + " 😂";
                String bText = "Deftones топ, мечтаю о Байкалом" + (d % 7 == 1 && k == 0 ? phrase : "") + " 🔥";
                if (d % 2 == 1) bText = bText.replace("о Байкалом", "о Байкале");
                List<String> mediaA = Arrays.asList("music:Deftones — Change", "sticker:night-cat", "domain:openstreetmap.org");
                List<String> mediaB = Arrays.asList("music:Deftones — Change", "sticker:night-cat", "domain:openstreetmap.org");
                out.add(new IosgramWrappedSharedCode.MessageSample(id++, t + 20 * 3600 + k * 900, true,
                    aText + " маршрут " + d + ":" + k, 0, false, false, Arrays.asList("baldurs_gate_3"), mediaA));
                out.add(new IosgramWrappedSharedCode.MessageSample(id++, t + 21 * 3600 + k * 900, false,
                    bText + " маршрут " + d + ":" + k, 0, false, false, Arrays.asList("baldurs_gate_3"), mediaB));
            }
        }
        return out;
    }

    private static IosgramWrappedSharedCode.MessageSample msg(int id, long t, boolean out, String text) {
        return new IosgramWrappedSharedCode.MessageSample(id, t, out, text, 0, false, false,
            null, Arrays.asList("music:Deftones — Change", "sticker:night-cat"));
    }

    private static IosgramWrappedSharedCode.Result build(List<IosgramWrappedSharedCode.MessageSample> samples) {
        return new IosgramWrappedSharedCode.Builder().setCompleteHistory(true).addAll(samples).build();
    }

    private static boolean hasEvidence(IosgramWrappedSharedCode.Result r, String kind, String needle) {
        for (IosgramWrappedSharedCode.Evidence e : r.evidence) if (kind.equals(e.kind) && e.label.contains(needle)) return true;
        return false;
    }

    private static boolean hasEvidenceKind(IosgramWrappedSharedCode.Result r, String kind) {
        for (IosgramWrappedSharedCode.Evidence e : r.evidence) if (kind.equals(e.kind)) return true;
        return false;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void eq(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + ": expected=" + expected + " actual=" + actual);
        }
    }
}
