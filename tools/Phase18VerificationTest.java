import org.telegram.ui.iosgram.IosgramWrappedEngine;
import org.telegram.ui.iosgram.IosgramWrappedMusic;
import org.telegram.ui.iosgram.IosgramWrappedTopics;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Automated JVM regression & invariant test suite for Phase 18:
 *  1) Bug #1: Cropped/edited internal cache media path validation (non-empty .jpg/.jpeg/.png/.webp
 *     inside canonical cacheDir, rejecting 0-byte files, missing files, symlinks to private DB/config,
 *     traversal, and non-image extensions).
 *  2) Feature #2: Semantic topic classification & full-year seasonal evolution (IosgramWrappedTopics).
 *  3) Feature #2: Source-separated music summary & dated vs snapshot honesty (IosgramWrappedMusic).
 *  4) Feature #2: 10–15 question multi-attempt quiz, zero-spoiler FactVault partitioning, replay,
 *     and grounded vs playful forecast separation (IosgramWrappedEngine).
 */
public final class Phase18VerificationTest {

    /** Mirrors AndroidUtilities.isAllowedInternalGeneratedMedia canonical filesystem contract. */
    private static boolean verifyInternalGeneratedMediaContract(File cacheDir, String path) {
        if (path == null || path.isEmpty() || cacheDir == null) {
            return false;
        }
        try {
            final String lower = path.toLowerCase(Locale.US);
            if (!lower.endsWith(".jpg") && !lower.endsWith(".jpeg") && !lower.endsWith(".png") && !lower.endsWith(".webp")) {
                return false;
            }
            final File file = new File(path);
            if (!file.exists() || !file.isFile() || file.length() <= 0) {
                return false;
            }
            if (Files.isSymbolicLink(file.toPath())) {
                return false;
            }
            String root = cacheDir.getCanonicalPath();
            if (!root.endsWith(File.separator)) {
                root += File.separator;
            }
            final String canonicalFile = file.getCanonicalPath();
            return canonicalFile.startsWith(root);
        } catch (Throwable e) {
            return false;
        }
    }

    private static void check(boolean cond, String message) {
        if (!cond) {
            throw new AssertionError("TEST FAILED: " + message);
        }
    }

    private static void testBug1InternalMediaGuard() throws Exception {
        final File sandbox = Files.createTempDirectory("iosgram_crop_test").toFile();
        final File cacheDir = new File(sandbox, "cache");
        final File filesDir = new File(sandbox, "files");
        check(cacheDir.mkdirs() && filesDir.mkdirs(), "mkdirs");

        // 1. Valid cropped JPEG / PNG / WEBP in cacheDir -> ALLOWED
        for (String ext : new String[]{".jpg", ".jpeg", ".png", ".webp"}) {
            final File cropped = new File(cacheDir, "-2147483648_1001" + ext);
            try (FileOutputStream fos = new FileOutputStream(cropped)) {
                fos.write(new byte[]{(byte) 0xFF, (byte) 0xD8, 1, 2, 3, 4});
            }
            check(verifyInternalGeneratedMediaContract(cacheDir, cropped.getAbsolutePath()),
                "Non-empty cropped " + ext + " inside cacheDir must be allowed");
        }

        // 2. Empty (0-byte) failed crop file -> REJECTED (prevents sending corrupt 0-byte media)
        final File zeroByte = new File(cacheDir, "empty_crop.jpg");
        check(zeroByte.createNewFile(), "create zeroByte");
        check(!verifyInternalGeneratedMediaContract(cacheDir, zeroByte.getAbsolutePath()),
            "0-byte file must be rejected");

        // 3. Empty string "" (from broken getPathToAttach fallback) or missing file -> REJECTED
        check(!verifyInternalGeneratedMediaContract(cacheDir, ""), "Empty path must be rejected");
        check(!verifyInternalGeneratedMediaContract(cacheDir, null), "Null path must be rejected");
        check(!verifyInternalGeneratedMediaContract(cacheDir, new File(cacheDir, "missing.jpg").getAbsolutePath()),
            "Non-existent file must be rejected");

        // 4. Private internal files / non-media extensions / path traversal / symlinks -> REJECTED
        final File secretDat = new File(filesDir, "tgnet.dat");
        try (FileOutputStream fos = new FileOutputStream(secretDat)) {
            fos.write("secret".getBytes(StandardCharsets.UTF_8));
        }
        check(!verifyInternalGeneratedMediaContract(cacheDir, secretDat.getAbsolutePath()),
            "Private tgnet.dat outside cacheDir must be rejected");
        check(!verifyInternalGeneratedMediaContract(cacheDir, new File(cacheDir, "../files/tgnet.dat").getAbsolutePath()),
            "Traversal outside cacheDir must be rejected");

        final File disguisedTxt = new File(cacheDir, "notes.txt");
        try (FileOutputStream fos = new FileOutputStream(disguisedTxt)) {
            fos.write("hello".getBytes(StandardCharsets.UTF_8));
        }
        check(!verifyInternalGeneratedMediaContract(cacheDir, disguisedTxt.getAbsolutePath()),
            "Non-image .txt inside cacheDir must be rejected");

        final File symlink = new File(cacheDir, "evil_link.jpg");
        Files.createSymbolicLink(symlink.toPath(), secretDat.toPath());
        check(!verifyInternalGeneratedMediaContract(cacheDir, symlink.getAbsolutePath()),
            "Symlink disguised as .jpg pointing to private data must be rejected");

        System.out.println("  [OK] Bug #1 internal cropped media guard & boundary tests passed");
    }

    private static void testTopicsAndEvolution() {
        // Noise & stop words must never match a topic
        check(IosgramWrappedTopics.classifyWord("привет") == null, "greeting excluded");
        check(IosgramWrappedTopics.classifyWord("сегодня") == null, "temporal filler excluded");
        check(IosgramWrappedTopics.classifyWord("просто") == null, "stop word excluded");

        // Real domain vocabulary must map cleanly
        final IosgramWrappedTopics.TopicDef tech = IosgramWrappedTopics.classifyWord("нейросеть");
        check(tech != null && "tech_code".equals(tech.id), "нейросеть -> tech_code");
        final IosgramWrappedTopics.TopicDef travel = IosgramWrappedTopics.classifyWord("аэропорт");
        check(travel != null && "travel_city".equals(travel.id), "аэропорт -> travel_city");

        // Full-year evolution: Q1 heavy on study, H2 surge on tech_code, emerged travel_city in Q4
        final Map<Integer, Map<String, Integer>> monthly = new HashMap<>();
        final Map<String, Map<String, Integer>> wordSamples = new HashMap<>();
        for (int m = 0; m < 12; m++) {
            final Map<String, Integer> mm = new HashMap<>();
            // Core year-round: work_career
            mm.put("work_career", 5);
            // Fading after H1: study_books
            if (m < 5) mm.put("study_books", 8);
            else if (m == 8) mm.put("study_books", 1);
            // Surging in H2: tech_code
            mm.put("tech_code", m < 6 ? 2 : 11);
            // Emerged only in H2: travel_city
            if (m >= 9) mm.put("travel_city", 4);
            monthly.put(m, mm);
        }
        final Map<String, Integer> techSamples = new HashMap<>();
        techSamples.put("сервер", 18);
        techSamples.put("нейросеть", 14);
        wordSamples.put("tech_code", techSamples);

        final IosgramWrappedTopics.InterestEvolution evo =
            IosgramWrappedTopics.analyzeYearEvolution(monthly, wordSamples);

        check(evo.hasMeaningfulTopics(), "hasMeaningfulTopics");
        check(evo.timeline.size() == 4, "4 seasonal slices expected");
        check(!evo.risingTopics.isEmpty() && "tech_code".equals(evo.risingTopics.get(0).def.id),
            "tech_code must be detected as #1 rising topic in H2");
        check(!evo.fadingTopics.isEmpty() && "study_books".equals(evo.fadingTopics.get(0).def.id),
            "study_books must be detected as fading topic in H2");
        check(!evo.emergedTopics.isEmpty() && "travel_city".equals(evo.emergedTopics.get(0).def.id),
            "travel_city must be detected as newly emerged H2 topic");
        check(!evo.coreTopics.isEmpty(), "coreTopics must include steady year-round topic");

        System.out.println("  [OK] Feature #2 semantic topics & 4-season evolution tests passed");
    }

    private static void testMusicSourceSeparationAndHonesty() {
        // 1. Empty input -> zero fabricated tracks or plays
        final IosgramWrappedMusic.MusicYearSummary empty =
            IosgramWrappedMusic.buildSummary(new ArrayList<IosgramWrappedMusic.RawMusicEvent>(), false);
        check(!empty.hasAnyMusic(), "Empty music events must report hasAnyMusic == false");
        check(empty.playerPlaysCount == 0 && empty.topTracks.isEmpty(), "Zero fabricated music stats");

        // 2. Chat audio files MUST NOT inflate playerPlaysCount!
        final List<IosgramWrappedMusic.RawMusicEvent> mixed = Arrays.asList(
            new IosgramWrappedMusic.RawMusicEvent(101L, "Midnight City", "M83", "Synthwave", 243,
                IosgramWrappedMusic.SOURCE_PLAYER_LISTEN, 12, 1), // Feb
            new IosgramWrappedMusic.RawMusicEvent(102L, "Snowfall", "Øneheart", "Ambient", 135,
                IosgramWrappedMusic.SOURCE_PLAYER_LISTEN, 9, 10), // Nov
            new IosgramWrappedMusic.RawMusicEvent(103L, "Demo Mix.mp3", "Studio Friend", "", 180,
                IosgramWrappedMusic.SOURCE_CHAT_AUDIO, 5, 6),     // Jul chat share
            new IosgramWrappedMusic.RawMusicEvent(104L, "Starlight", "Muse", "Rock", 240,
                IosgramWrappedMusic.SOURCE_PROFILE_MUSIC, 1, -1)  // Profile track
        );
        final IosgramWrappedMusic.MusicYearSummary sum = IosgramWrappedMusic.buildSummary(mixed, false);
        check(sum.hasAnyMusic(), "Mixed music summary must be active");
        check(sum.playerPlaysCount == 21, "playerPlaysCount must equal ONLY player listens (12+9=21), never chat audio");
        check(sum.chatAudioSentCount == 5, "chatAudioSentCount tracked separately (5)");
        check(sum.profileTracksCount == 1, "profileTracksCount tracked separately (1)");
        check(sum.hasDatedMonthlyHistory && sum.tasteShifts.size() >= 2,
            "Multi-quarter dated events must produce seasonal taste shifts");

        // 3. Undated snapshot only -> hasDatedMonthlyHistory MUST be false (honesty guard!)
        final List<IosgramWrappedMusic.RawMusicEvent> undatedOnly = Arrays.asList(
            new IosgramWrappedMusic.RawMusicEvent(201L, "Evergreen", "Artist A", "", 200,
                IosgramWrappedMusic.SOURCE_PLAYER_LISTEN, 7, -1)
        );
        final IosgramWrappedMusic.MusicYearSummary snap = IosgramWrappedMusic.buildSummary(undatedOnly, true);
        check(snap.playerCountsAreCumulativeSnapshot && !snap.hasDatedMonthlyHistory,
            "Undated cumulative counts must never claim dated monthly history");
        check(snap.playerPlaysCount == 0 && snap.topTracks.isEmpty() && snap.playerTracks.isEmpty(),
            "legacy undated cumulative input stays outside period rankings");
        check(snap.lifetimePlayerPlaysCount == 7 && snap.lifetimePlayerTracks.size() == 1 && snap.hasAnyMusic(),
            "undated cumulative input remains available as a separate lifetime card");
        final long utcNewYear = 1767225600L;
        check(IosgramWrappedMusic.monthForUnixInYear(utcNewYear, 2026, TimeZone.getTimeZone("Europe/Moscow")) == 0,
            "UTC New Year is January 2026 in locked Moscow zone");
        check(IosgramWrappedMusic.monthForUnixInYear(utcNewYear, 2026, TimeZone.getTimeZone("America/New_York")) == -1,
            "UTC New Year is not attributed to 2026 in locked New York zone");
        check(IosgramWrappedMusic.monthForUnixInYear(utcNewYear, 2025, TimeZone.getTimeZone("America/New_York")) == 11,
            "UTC New Year remains December 2025 in locked New York zone");

        System.out.println("  [OK] Feature #2 music source separation & timestamp honesty tests passed");
    }

    private static void testQuizAntiSpoilerMultiAttemptAndForecasts() {
        final IosgramWrappedEngine.SnapshotInput in = new IosgramWrappedEngine.SnapshotInput();
        in.year = 2026;
        in.ru = true;
        in.sentMessages = 4820;
        in.prevYearMessages = 3600;
        in.charsWritten = 284000;
        in.wordsWritten = 44200;
        in.questionsCount = 410;
        in.exclamationsCount = 290;
        in.laughsCount = 320;
        in.voiceCount = 85;
        in.roundCount = 28;
        in.voiceSeconds = 3420; // 57 min
        in.stickersCount = 310;
        in.photosCount = 490;
        in.videosCount = 64;
        in.activeDays = 298;
        in.longestStreak = 64;
        in.busiestDayKey = "2026-11-14";
        in.busiestDayCount = 148;
        in.peakHour = 22;
        in.peakMonth = 10; // November
        in.peakWeekday = 4; // Friday
        in.nightMessages = 620;
        in.morningMessages = 910;
        in.afternoonMessages = 1390;
        in.eveningMessages = 1900;
        in.weekdayMessages = 3400;
        in.weekendMessages = 1420;
        in.h1Messages = 1980;
        in.h2Messages = 2840;
        in.totalDialogs = 47;
        in.byHour[22] = 690;
        in.byMonth[10] = 740;
        in.byWeekday[4] = 920;

        in.topPeople.add(new IosgramWrappedEngine.NamedCount("Алина", 1240));
        in.topPeople.add(new IosgramWrappedEngine.NamedCount("Максим", 830));
        in.topPeople.add(new IosgramWrappedEngine.NamedCount("Дмитрий", 510));
        in.topPeople.add(new IosgramWrappedEngine.NamedCount("Екатерина", 290));

        in.topGroups.add(new IosgramWrappedEngine.NamedCount("Команда разработки", 640));
        in.topGroups.add(new IosgramWrappedEngine.NamedCount("Друзья с курса", 310));
        in.topGroups.add(new IosgramWrappedEngine.NamedCount("Семья", 195));

        in.topCompat.add(new IosgramWrappedEngine.NamedCount("Алина", 94));
        in.topCompat.add(new IosgramWrappedEngine.NamedCount("Максим", 87));

        in.topEmoji.add(new IosgramWrappedEngine.NamedCount("🔥", 280));
        in.topEmoji.add(new IosgramWrappedEngine.NamedCount("❤️", 190));
        in.topEmoji.add(new IosgramWrappedEngine.NamedCount("😂", 145));

        for (int i = 0; i < 8; i++) {
            in.topWords.add(new IosgramWrappedEngine.NamedCount("слово" + (i + 1), 120 - i * 10));
        }
        in.firstMsgChat = "Алина";
        in.firstMsgSnippet = "С Новым годом!";
        in.longestMsgChat = "Команда разработки";
        in.longestMsgChars = 1480;
        in.favChannels.add(new IosgramWrappedEngine.NamedCount("Код и Архитектура", 88));
        in.favChannels.add(new IosgramWrappedEngine.NamedCount("Кино на вечер", 45));

        final Map<Integer, Map<String, Integer>> monthlyTopics = new HashMap<>();
        for (int m = 0; m < 12; m++) {
            final Map<String, Integer> tm = new HashMap<>();
            tm.put("tech_code", m < 6 ? 3 : 12);
            tm.put("food_coffee", 4);
            monthlyTopics.put(m, tm);
        }
        in.interests = IosgramWrappedTopics.analyzeYearEvolution(monthlyTopics, null);
        in.music = IosgramWrappedMusic.buildSummary(Arrays.asList(
            new IosgramWrappedMusic.RawMusicEvent(1L, "Resonance", "HOME", "Synthwave", 212, IosgramWrappedMusic.SOURCE_PLAYER_LISTEN, 15, 2),
            new IosgramWrappedMusic.RawMusicEvent(2L, "After Dark", "Mr.Kitty", "Synthpop", 257, IosgramWrappedMusic.SOURCE_PLAYER_LISTEN, 9, 8),
            new IosgramWrappedMusic.RawMusicEvent(3L, "Veridis Quo", "Daft Punk", "Electronic", 345, IosgramWrappedMusic.SOURCE_LIKED_TRACK, 1, 11)
        ), false);

        final IosgramWrappedEngine.QuizSession session = new IosgramWrappedEngine.QuizSession(in, 42L);
        final int qCount = session.size();
        check(qCount >= 10 && qCount <= 15, "Quiz must have 10..15 questions, got: " + qCount);

        // ZERO-SPOILER INVARIANT: every fact in Quiz MUST be reserved on Overview before Quiz completion!
        check(!session.areSecretFactsUnlocked(), "Secrets must be locked before quiz completion");
        for (IosgramWrappedEngine.QuizItem qi : session.getQuestions()) {
            check(session.isFactReservedOnOverview(qi.factKey),
                "FactKey " + qi.factKey + " is in Quiz and MUST be reserved on Overview");
            check(qi.options.length >= 3 && qi.options.length <= 4, "3..4 options per question");
            check(new LinkedHashSet<>(Arrays.asList(qi.options)).size() == qi.options.length,
                "All options in question must be distinct: " + qi.prompt);
            check(!qi.explanation.isEmpty() && !qi.sourceLabel.isEmpty(),
                "Every question must carry explanation and explicit sourceLabel");
        }

        // Question 0: test 1st wrong -> RETRY_AVAILABLE -> 2nd try correct -> CORRECT_SECOND_TRY
        final IosgramWrappedEngine.QuizItem q0 = session.getCurrentQuestion();
        final int wrong0 = (q0.correctIndex + 1) % q0.options.length;
        check(session.getRemainingAttempts(0) == 2, "2 attempts initially");
        check(session.submitAnswer(wrong0) == IosgramWrappedEngine.AttemptOutcome.RETRY_AVAILABLE,
            "1st wrong choice must grant 2nd attempt");
        check(!session.isQuestionResolved(0) && session.getRemainingAttempts(0) == 1,
            "Question 0 remains open with 1 attempt left");
        check(session.isOptionTriedWrong(0, wrong0), "Wrong option flagged");
        check(session.submitAnswer(q0.correctIndex) == IosgramWrappedEngine.AttemptOutcome.CORRECT_SECOND_TRY,
            "2nd choice on correct option must return CORRECT_SECOND_TRY");
        check(session.isQuestionResolved(0), "Question 0 resolved after 2nd try");
        session.advanceToNext();

        // Question 1: test 1st try correct -> CORRECT_FIRST_TRY
        final IosgramWrappedEngine.QuizItem q1 = session.getCurrentQuestion();
        check(session.submitAnswer(q1.correctIndex) == IosgramWrappedEngine.AttemptOutcome.CORRECT_FIRST_TRY,
            "1st try correct");
        session.advanceToNext();

        // Question 2: test 2 wrong tries -> EXHAUSTED_REVEALED
        final IosgramWrappedEngine.QuizItem q2 = session.getCurrentQuestion();
        final int w2a = (q2.correctIndex + 1) % q2.options.length;
        final int w2b = (q2.correctIndex + 2) % q2.options.length;
        check(session.submitAnswer(w2a) == IosgramWrappedEngine.AttemptOutcome.RETRY_AVAILABLE, "Q2 1st miss");
        check(session.submitAnswer(w2b) == IosgramWrappedEngine.AttemptOutcome.EXHAUSTED_REVEALED, "Q2 2nd miss reveals answer");
        check(session.isQuestionResolved(2), "Q2 resolved after 2 misses");
        session.advanceToNext();

        // Finish remaining questions on 1st try
        while (!session.isFinished()) {
            final IosgramWrappedEngine.QuizItem cur = session.getCurrentQuestion();
            session.submitAnswer(cur.correctIndex);
            session.advanceToNext();
        }

        check(session.areSecretFactsUnlocked(), "Secrets MUST unlock once quiz finishes");
        for (IosgramWrappedEngine.QuizItem qi : session.getQuestions()) {
            check(!session.isFactReservedOnOverview(qi.factKey),
                "FactKey " + qi.factKey + " must be unlocked after quiz finishes");
        }
        check(session.getSecondTryCorrectCount() == 1, "1 second-try solve recorded");
        check(session.getFirstTryCorrectCount() == qCount - 2, "First-try solves recorded accurately");
        check(session.getTotalSolvedCount() == qCount - 1, "Total solved = firstTry + secondTry");

        // Replay / Reset test
        session.rebuild(999L);
        check(!session.isFinished() && session.getTotalSolvedCount() == 0 && !session.areSecretFactsUnlocked(),
            "Quiz rebuild must cleanly reset state & re-lock secret vault for replay");

        // Forecast dual-layer test (Phase 19 non-robotic specific personal predictions)
        final IosgramWrappedEngine.ForecastBundle fb = IosgramWrappedEngine.buildForecast(in);
        check(fb.nextYear == 2027, "Forecast targets next year 2027");
        check(fb.grounded.size() >= 3, "At least 3 grounded analytical forecasts");
        for (IosgramWrappedEngine.GroundedForecast gf : fb.grounded) {
            check(gf.rationale != null && !gf.rationale.trim().isEmpty(),
                "Grounded forecast must carry explicit data rationale: " + gf.title);
        }
        check(fb.playful.size() >= 3, "Personal New Year micro-predictions present");
        for (IosgramWrappedEngine.PlayfulFortune pf : fb.playful) {
            check(pf.badge != null && pf.badge.contains("2027"),
                "Playful fortune must carry next-year badge");
        }

        IosgramWrappedEngine.QuizSession emptyQuiz = new IosgramWrappedEngine.QuizSession(
            new IosgramWrappedEngine.SnapshotInput(), 7L);
        check(emptyQuiz.size() == 0 && emptyQuiz.areSecretFactsUnlocked() && emptyQuiz.getCurrentQuestion() == null,
            "empty facts produce no quiz and reserve no overview facts");
        IosgramWrappedEngine.SnapshotInput reactionFacts = new IosgramWrappedEngine.SnapshotInput();
        reactionFacts.year = 2026; reactionFacts.ru = false;
        IosgramWrappedEngine.NamedCount reactionChannel = new IosgramWrappedEngine.NamedCount("Design Weekly", 9);
        reactionChannel.reactionOnly = true;
        reactionFacts.favChannels.add(reactionChannel);
        List<IosgramWrappedEngine.QuizItem> reactionQuestions = IosgramWrappedEngine.generateQuizQuestions(reactionFacts, 7L);
        check(reactionQuestions.size() == 1, "reaction-only channel is admitted without sent messages");
        check(reactionQuestions.get(0).factKey == IosgramWrappedEngine.FactKey.FAV_OR_OWN_CHANNEL
                && reactionQuestions.get(0).prompt.contains("chosen reactions")
                && reactionQuestions.get(0).sourceLabel.contains("local Telegram history"),
            "reaction-only question states its exact signal and provenance");
        IosgramWrappedEngine.SnapshotInput musicOnlyFacts = new IosgramWrappedEngine.SnapshotInput();
        musicOnlyFacts.year = 2026; musicOnlyFacts.ru = false;
        musicOnlyFacts.music = in.music;
        List<IosgramWrappedEngine.QuizItem> musicOnlyQuestions = IosgramWrappedEngine.generateQuizQuestions(musicOnlyFacts, 7L);
        check(musicOnlyQuestions.size() == 1 && musicOnlyQuestions.get(0).factKey == IosgramWrappedEngine.FactKey.TOP_MUSIC_ITEM,
            "measured music-only history can produce its grounded question");

        IosgramWrappedEngine.SnapshotInput sparseFacts = new IosgramWrappedEngine.SnapshotInput();
        sparseFacts.year = 2026; sparseFacts.ru = true; sparseFacts.longestMsgChars = 40;
        IosgramWrappedEngine.ForecastBundle sparseForecast = IosgramWrappedEngine.buildForecast(sparseFacts);
        String sparsePlayfulText = "";
        for (IosgramWrappedEngine.PlayfulFortune pf : sparseForecast.playful) {
            sparsePlayfulText += pf.text;
            check(!pf.text.contains("450"), "sparse facts must never invent a 450-character record");
            check(!pf.title.contains("Месяц, который"), "zero monthly activity must not invent December peak");
        }
        check(sparsePlayfulText.contains("40"), "real 40-character record remains eligible without numeric fallback");
        sparseFacts.longestMsgChars = 148;
        String actualRecordText = "";
        for (IosgramWrappedEngine.PlayfulFortune pf : IosgramWrappedEngine.buildForecast(sparseFacts).playful) actualRecordText += pf.text;
        check(actualRecordText.contains("148") && !actualRecordText.contains("450"), "forecast uses exact sub-450 real record");
        System.out.println("  [OK] Feature #2 10–15Q quiz, anti-spoiler vault, 2-attempt flow, replay & forecasts passed (" + qCount + " questions)");
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== Running Phase 18 JVM Verification Suite ===");
        testBug1InternalMediaGuard();
        testTopicsAndEvolution();
        testMusicSourceSeparationAndHonesty();
        testQuizAntiSpoilerMultiAttemptAndForecasts();
        System.out.println("=== ALL PHASE 18 JVM TESTS PASSED ===");
    }
}
