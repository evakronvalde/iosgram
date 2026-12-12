package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** JVM golden tests for the deterministic Wrapped Stage 2 core. Run with -ea. */
public final class WrappedStage2VerificationTest {
    private static final long BASE = 1767225600L; // 2026-01-01 00:00 UTC

    public static void main(String[] args) {
        testRussianAndSensitive();
        testRichDuetAndVolumeIndependence();
        testSparseAndOneSidedGates();
        testEchoForwardAndSensitiveExclusion();
        testExactVersusApproximateHobby();
        testSanitizerCanaries();
        testAdaptiveDeckAndReelTimeline();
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
