package org.telegram.ui.iosgram;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Pure analytical engine for iOSgram Year in Review:
 * <ul>
 *   <li><b>Architectural Fact Partitioning ({@link FactKey}):</b> separates facts shown on
 *       Overview Steps 1–5 from secret facts reserved for Step 6 (Quiz), guaranteeing zero direct
 *       answer spoilers prior to completing or skipping the quiz.</li>
 *   <li><b>Tricky Multi-Attempt Personal Quiz ({@link QuizSession}):</b> 10–15 non-obvious,
 *       data-backed questions (avoiding giveaway #1 chat questions in favor of exact shares,
 *       runner-up duels, close personal vocabulary, and tight numeric distractors), 2 attempts
 *       per question, instant feedback, score &amp; percentage, skip, and full replay.</li>
 *   <li><b>Visual Fun Facts &amp; Real-World Comparisons ({@link FunFactsBundle}):</b> tangible
 *       literary, architectural, marathon, audio, and emotional comparisons backed by structured
 *       progress &amp; spectrum metrics for custom Canvas visualizations.</li>
 * </ul>
 */
public final class IosgramWrappedEngine {

    private IosgramWrappedEngine() {
    }

    public static final int MIN_TARGET_QUIZ_QUESTIONS = 10;
    public static final int MAX_QUIZ_QUESTIONS = 15;
    public static final int MAX_ATTEMPTS_PER_QUESTION = 2;

    /**
     * Pure-Java conversational-filler &amp; stop-word guard so both {@link IosgramWrappedStore} and
     * standalone JVM snapshots never surface generic words ("нет", "хорошо", "почему", etc.).
     */
    private static final Set<String> ENGINE_FILLER_WORDS = new HashSet<>(Arrays.asList(
        "и", "в", "во", "на", "с", "со", "к", "ко", "по", "за", "из", "от", "до", "о", "об", "обо", "у", "а", "но", "да", "или",
        "не", "ни", "нет", "нету", "неа", "без", "безо", "что", "чтобы", "чтоб", "как", "так", "то", "это", "этот", "эта", "эти",
        "тот", "та", "те", "там", "тут", "здесь", "же", "ли", "бы", "б", "уже", "еще", "ещё", "вот", "ну", "если", "когда",
        "где", "куда", "кто", "чем", "чего", "почему", "зачем", "откуда", "сколько", "насколько", "столько", "несколько",
        "его", "ее", "её", "их", "им", "ему", "ей", "они", "оно", "она", "он", "мы", "вы", "ты", "я", "меня", "мне", "мной",
        "тебя", "тебе", "тобой", "нас", "нам", "вас", "вам", "себя", "себе", "мой", "моя", "мое", "моё", "мои", "твой", "твоя",
        "твое", "твои", "свой", "свою", "свои", "наш", "наша", "наши", "ваш", "ваша", "ваши",
        "был", "была", "было", "были", "быть", "есть", "будет", "буду", "будем", "будешь", "будут", "бывает",
        "очень", "просто", "тоже", "также", "только", "для", "при", "про", "над", "под", "через", "после", "перед", "между",
        "все", "всё", "весь", "вся", "всех", "всем", "сам", "сама", "само", "сами",
        "который", "которая", "которые", "какой", "какая", "какие", "такой", "такая", "такие",
        "потому", "поэтому", "может", "можно", "надо", "нужно", "нельзя", "нужен", "нужна", "нужны",
        "вообще", "ага", "угу", "типа", "типо", "короче", "кстати", "впрочем", "однако", "зато", "причем", "причём",
        "хорошо", "ладно", "ладненько", "норм", "нормально", "понятно", "ясно", "конечно", "точно", "правда", "вроде",
        "наверное", "наверно", "кажется", "походу", "похоже", "действительно", "реально", "серьезно", "серьёзно",
        "щас", "сейчас", "тогда", "потом", "затем", "сначала", "сразу", "скоро", "давно", "недавно", "теперь", "пока",
        "сегодня", "завтра", "вчера", "всегда", "иногда", "часто", "редко", "обычно", "снова", "опять", "раньше", "позже",
        "туда", "сюда", "везде", "нигде", "никогда", "никуда", "никто", "ничто", "ничего", "что-то", "кто-то", "где-то", "как-то",
        "много", "мало", "больше", "меньше", "совсем", "слишком", "достаточно", "почти", "чуть", "немного", "немножко",
        "каждый", "каждая", "любой", "другой", "другая", "другие", "один", "одна", "одно", "два", "две", "три",
        "даже", "лишь", "ведь", "раз", "раза", "этого", "этом", "этой", "том", "той", "тем", "того", "чему", "кого", "кому",
        "ой", "ах", "эх", "хм", "ок", "окей", "пон", "блин",
        "хочу", "хочешь", "хочет", "хотел", "хотела", "могу", "можешь", "мог", "могла",
        "знаю", "знаешь", "знает", "думаю", "думаешь", "думал", "думала", "вижу", "видел", "видела",
        "понял", "поняла", "понимаю", "помню", "скажи", "сказал", "сказала", "сказать", "говорил", "говорила", "говорить",
        "делаю", "делать", "сделал", "сделала", "сделать", "давай", "давайте", "пошли", "пойду",
        "привет", "здравствуйте", "спасибо", "пожалуйста", "извини", "прости",
        // EN
        "the", "a", "an", "and", "or", "but", "if", "then", "so", "of", "to", "in", "on", "at", "by", "for", "with", "from",
        "is", "am", "are", "was", "were", "be", "been", "have", "has", "had", "do", "does", "did", "not", "no", "never",
        "i", "me", "my", "you", "your", "he", "him", "his", "she", "her", "it", "its", "we", "us", "our", "they", "them", "their",
        "this", "that", "these", "those", "what", "which", "who", "where", "when", "why", "how", "because",
        "yes", "yeah", "yep", "nope", "ok", "okay", "good", "well", "fine", "sure", "maybe", "probably", "really", "actually",
        "just", "very", "too", "also", "only", "more", "most", "some", "any", "all", "much", "many",
        "today", "tomorrow", "yesterday", "now", "later", "already", "still", "always", "something", "nothing", "anything",
        "think", "know", "want", "need", "going", "gonna", "wanna", "make", "made", "see", "say", "said", "thanks", "thank", "hello", "hey"
    ));

    public static boolean isFillerWord(String word) {
        if (word == null) return true;
        final String norm = word.trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
        if (norm.length() < 3) return true;
        return ENGINE_FILLER_WORDS.contains(norm) || ENGINE_FILLER_WORDS.contains(word.trim().toLowerCase(Locale.ROOT));
    }

    public static List<NamedCount> filterPersonalWords(List<NamedCount> raw) {
        final List<NamedCount> out = new ArrayList<>();
        if (raw == null) return out;
        for (NamedCount nc : raw) {
            if (nc != null && !isFillerWord(nc.name) && nc.count > 0) {
                out.add(nc);
            }
        }
        return out;
    }

    public enum FactKey {
        TOP_PERSON_1,
        TOP_GROUP_1,
        BEST_COMPAT_1,
        PEAK_HOUR,
        PEAK_MONTH,
        PEAK_WEEKDAY,
        LONGEST_STREAK,
        BUSIEST_DAY_COUNT,
        TOP_EMOJI_1,
        TOP_WORD_1,
        DOMINANT_MEDIA,
        VOICE_MINUTES,
        QUESTIONS_COUNT,
        FIRST_MSG_CHAT,
        LONGEST_MSG_CHAT,
        RISING_OR_TOP_TOPIC,
        TOP_MUSIC_ITEM,
        FAV_OR_OWN_CHANNEL,
        CLOSE_CIRCLE_SHARE,
        RUNNER_UP_GROUP
    }

    public enum AttemptOutcome {
        IGNORED,
        CORRECT_FIRST_TRY,
        CORRECT_SECOND_TRY,
        RETRY_AVAILABLE,
        EXHAUSTED_REVEALED
    }

    /** Normalized pure-Java input snapshot so the engine is 100% deterministic &amp; unit-testable. */
    public static final class SnapshotInput {
        public int year;
        public boolean ru = true;
        public int sentMessages;
        public int prevYearMessages;
        public long charsWritten;
        public long wordsWritten;
        public int questionsCount;
        public int exclamationsCount;
        public int laughsCount;
        public int voiceCount;
        public int roundCount;
        public int voiceSeconds;
        public int stickersCount;
        public int photosCount;
        public int videosCount;
        public int gifsCount;
        public int filesCount;
        public int musicCount;
        public int linksCount;
        public int forwardsCount;
        public int repliesCount;
        public int activeDays;
        public int longestStreak;
        public int currentStreak;
        public String busiestDayKey = "";
        public int busiestDayCount;
        public int peakHour;
        public int peakMonth;
        public int peakWeekday;
        public int nightMessages;
        public int morningMessages;
        public int afternoonMessages;
        public int eveningMessages;
        public int weekdayMessages;
        public int weekendMessages;
        public int h1Messages;
        public int h2Messages;
        public int totalDialogs;
        public final int[] byHour = new int[24];
        public final int[] byMonth = new int[12];
        public final int[] byWeekday = new int[7];

        public final List<NamedCount> topPeople = new ArrayList<>();
        public final List<NamedCount> topGroups = new ArrayList<>();
        public final List<NamedCount> topCompat = new ArrayList<>();
        public final List<NamedCount> ownChannels = new ArrayList<>();
        public final List<NamedCount> favChannels = new ArrayList<>();
        public final List<NamedCount> topEmoji = new ArrayList<>();
        public final List<NamedCount> topWords = new ArrayList<>();

        public String firstMsgChat = "";
        public String firstMsgSnippet = "";
        public String longestMsgChat = "";
        public int longestMsgChars;

        public IosgramWrappedTopics.InterestEvolution interests;
        public IosgramWrappedMusic.MusicYearSummary music;
    }

    public static final class NamedCount {
        public final String name;
        public final int count;
        public boolean reactionOnly;

        public NamedCount(String name, int count) {
            this.name = name != null ? name.trim() : "";
            this.count = count;
        }
    }

    public static final class QuizItem {
        public final FactKey factKey;
        public final String categoryBadge;
        public final String prompt;
        public final String[] options;
        public final int correctIndex;
        public final String canonicalAnswer;
        public final String explanation;
        public final String sourceLabel;

        public QuizItem(FactKey factKey, String categoryBadge, String prompt, String[] options,
                        int correctIndex, String canonicalAnswer, String explanation, String sourceLabel) {
            this.factKey = factKey;
            this.categoryBadge = categoryBadge;
            this.prompt = prompt;
            this.options = options;
            this.correctIndex = correctIndex;
            this.canonicalAnswer = canonicalAnswer;
            this.explanation = explanation;
            this.sourceLabel = sourceLabel;
        }
    }

    public static final class QuizSession {
        private final SnapshotInput snapshot;
        private List<QuizItem> questions;
        private final EnumSet<FactKey> reservedKeys = EnumSet.noneOf(FactKey.class);
        private int currentIndex;
        private int[] attemptsUsed;
        private int[] wrongMask;
        private AttemptOutcome[] outcomes;
        private int[] finalChosenIndex;
        private boolean finished;
        private boolean skipped;

        public QuizSession(SnapshotInput snapshot, long seed) {
            this.snapshot = snapshot;
            rebuild(seed);
        }

        public void rebuild(long seed) {
            this.questions = generateQuizQuestions(snapshot, seed);
            this.reservedKeys.clear();
            for (QuizItem q : questions) {
                this.reservedKeys.add(q.factKey);
            }
            final int n = questions.size();
            this.currentIndex = 0;
            this.attemptsUsed = new int[n];
            this.wrongMask = new int[n];
            this.outcomes = new AttemptOutcome[n];
            this.finalChosenIndex = new int[n];
            Arrays.fill(this.finalChosenIndex, -1);
            this.finished = false;
            this.skipped = false;
        }

        public List<QuizItem> getQuestions() {
            return questions;
        }

        public Set<FactKey> getReservedFactKeys() {
            return Collections.unmodifiableSet(reservedKeys);
        }

        public boolean areSecretFactsUnlocked() {
            return finished || skipped || questions.isEmpty();
        }

        public boolean isFactReservedOnOverview(FactKey key) {
            return !areSecretFactsUnlocked() && reservedKeys.contains(key);
        }

        public int size() {
            return questions.size();
        }

        public int getCurrentIndex() {
            return currentIndex;
        }

        public QuizItem getCurrentQuestion() {
            if (questions.isEmpty()) return null;
            return questions.get(Math.max(0, Math.min(currentIndex, questions.size() - 1)));
        }

        public boolean isFinished() {
            return finished;
        }

        public boolean isSkipped() {
            return skipped;
        }

        public void skip() {
            this.skipped = true;
            this.finished = true;
        }

        public int getAttemptsUsed(int qIdx) {
            return (qIdx >= 0 && qIdx < attemptsUsed.length) ? attemptsUsed[qIdx] : 0;
        }

        public int getRemainingAttempts(int qIdx) {
            if (isQuestionResolved(qIdx)) return 0;
            final QuizItem q = questions.get(qIdx);
            final int maxAtt = q.options.length >= 3 ? MAX_ATTEMPTS_PER_QUESTION : 1;
            return Math.max(0, maxAtt - attemptsUsed[qIdx]);
        }

        public boolean isOptionTriedWrong(int qIdx, int optIdx) {
            if (qIdx < 0 || qIdx >= wrongMask.length || optIdx < 0 || optIdx >= 16) return false;
            return (wrongMask[qIdx] & (1 << optIdx)) != 0;
        }

        public boolean isQuestionResolved(int qIdx) {
            if (qIdx < 0 || qIdx >= outcomes.length) return false;
            final AttemptOutcome o = outcomes[qIdx];
            return o == AttemptOutcome.CORRECT_FIRST_TRY
                || o == AttemptOutcome.CORRECT_SECOND_TRY
                || o == AttemptOutcome.EXHAUSTED_REVEALED;
        }

        public AttemptOutcome getOutcome(int qIdx) {
            return (qIdx >= 0 && qIdx < outcomes.length) ? outcomes[qIdx] : null;
        }

        public int getFinalChosenIndex(int qIdx) {
            return (qIdx >= 0 && qIdx < finalChosenIndex.length) ? finalChosenIndex[qIdx] : -1;
        }

        public AttemptOutcome submitAnswer(int optionIndex) {
            if (finished || questions.isEmpty()) {
                return AttemptOutcome.IGNORED;
            }
            final int qIdx = currentIndex;
            final QuizItem q = questions.get(qIdx);
            if (optionIndex < 0 || optionIndex >= q.options.length) {
                return AttemptOutcome.IGNORED;
            }
            if (isQuestionResolved(qIdx) || isOptionTriedWrong(qIdx, optionIndex)) {
                return AttemptOutcome.IGNORED;
            }

            attemptsUsed[qIdx]++;
            final int attemptNo = attemptsUsed[qIdx];
            final int maxAtt = q.options.length >= 3 ? MAX_ATTEMPTS_PER_QUESTION : 1;

            if (optionIndex == q.correctIndex) {
                finalChosenIndex[qIdx] = optionIndex;
                final AttemptOutcome res = (attemptNo == 1)
                    ? AttemptOutcome.CORRECT_FIRST_TRY
                    : AttemptOutcome.CORRECT_SECOND_TRY;
                outcomes[qIdx] = res;
                return res;
            }

            wrongMask[qIdx] |= (1 << optionIndex);
            if (attemptNo < maxAtt) {
                outcomes[qIdx] = AttemptOutcome.RETRY_AVAILABLE;
                return AttemptOutcome.RETRY_AVAILABLE;
            } else {
                finalChosenIndex[qIdx] = optionIndex;
                outcomes[qIdx] = AttemptOutcome.EXHAUSTED_REVEALED;
                return AttemptOutcome.EXHAUSTED_REVEALED;
            }
        }

        public boolean advanceToNext() {
            if (questions.isEmpty()) {
                finished = true;
                return true;
            }
            if (currentIndex + 1 >= questions.size()) {
                finished = true;
                return true;
            }
            currentIndex++;
            return false;
        }

        public boolean goBackQuestion() {
            if (finished) {
                finished = false;
                skipped = false;
                currentIndex = Math.max(0, questions.size() - 1);
                return true;
            }
            if (currentIndex > 0) {
                currentIndex--;
                return true;
            }
            return false;
        }

        public int getFirstTryCorrectCount() {
            int c = 0;
            for (AttemptOutcome o : outcomes) {
                if (o == AttemptOutcome.CORRECT_FIRST_TRY) c++;
            }
            return c;
        }

        public int getSecondTryCorrectCount() {
            int c = 0;
            for (AttemptOutcome o : outcomes) {
                if (o == AttemptOutcome.CORRECT_SECOND_TRY) c++;
            }
            return c;
        }

        public int getTotalSolvedCount() {
            return getFirstTryCorrectCount() + getSecondTryCorrectCount();
        }

        public int getSolvedPercent() {
            if (questions.isEmpty()) return 0;
            return Math.round(getTotalSolvedCount() * 100f / questions.size());
        }

        public int getPrecisionPercent() {
            if (questions.isEmpty()) return 0;
            final float pts = getFirstTryCorrectCount() * 1.0f + getSecondTryCorrectCount() * 0.6f;
            return Math.round((pts * 100f) / questions.size());
        }

        public String rankTitle(boolean ru) {
            final int pct = getSolvedPercent();
            final int firstPct = questions.isEmpty() ? 0 : Math.round(getFirstTryCorrectCount() * 100f / questions.size());
            if (firstPct >= 90) {
                return ru ? "🎯 Почти стопроцентное попадание с первой попытки" : "🎯 Nearly flawless on the first try";
            } else if (pct >= 80) {
                return ru ? "🧠 Ты удивительно точно помнишь нюансы своего года" : "🧠 You remember the nuances of your year remarkably well";
            } else if (pct >= 55) {
                return ru ? "✨ Отличная интуиция на неочевидные детали" : "✨ Great intuition for non-obvious details";
            } else {
                return ru ? "🎲 Цифры этого года умеют удивлять!" : "🎲 Plenty of this year's numbers were a real surprise!";
            }
        }
    }

    // ---- Structured Visual Fun Facts Model (Step 7) -------------------------------------------

    public enum FactVisualKind {
        BOOK_VOLUMES,
        LANDMARK_TOWER,
        KEYBOARD_TRACK,
        AUDIO_WAVEFORM,
        EMOTION_SPECTRUM
    }

    public static final class VisualFactCard {
        public final FactVisualKind visualKind;
        public final String emoji;
        public final String badge;
        public final String heroValue;
        public final String title;
        public final String description;
        public final String leftCaption;
        public final String rightCaption;
        public final float progress01;
        public final int[] segmentValues;
        public final String[] segmentLabels;

        public VisualFactCard(FactVisualKind visualKind, String emoji, String badge,
                              String heroValue, String title, String description,
                              String leftCaption, String rightCaption, float progress01,
                              int[] segmentValues, String[] segmentLabels) {
            this.visualKind = visualKind;
            this.emoji = emoji;
            this.badge = badge;
            this.heroValue = heroValue;
            this.title = title;
            this.description = description;
            this.leftCaption = leftCaption;
            this.rightCaption = rightCaption;
            this.progress01 = Math.max(0.03f, Math.min(1f, progress01));
            this.segmentValues = segmentValues;
            this.segmentLabels = segmentLabels;
        }
    }

    public static final class MiniCuriosity {
        public final String emoji;
        public final String badge;
        public final String headline;
        public final String body;

        public MiniCuriosity(String emoji, String badge, String headline, String body) {
            this.emoji = emoji;
            this.badge = badge;
            this.headline = headline;
            this.body = body;
        }
    }

    public static final class FunFactsBundle {
        public final List<VisualFactCard> visualCards;
        public final List<MiniCuriosity> extraDeck;

        public FunFactsBundle(List<VisualFactCard> visualCards, List<MiniCuriosity> extraDeck) {
            this.visualCards = visualCards;
            this.extraDeck = extraDeck;
        }
    }

    // ---- Legacy Forecast Data Structures (retained for engine/test compatibility) -------------

    public static final class GroundedForecast {
        public final String icon;
        public final String title;
        public final String prediction;
        public final String rationale;

        public GroundedForecast(String icon, String title, String prediction, String rationale) {
            this.icon = icon;
            this.title = title;
            this.prediction = prediction;
            this.rationale = rationale;
        }
    }

    public static final class PlayfulFortune {
        public final String badge;
        public final String title;
        public final String text;

        public PlayfulFortune(String badge, String title, String text) {
            this.badge = badge;
            this.title = title;
            this.text = text;
        }
    }

    public static final class ForecastBundle {
        public final int nextYear;
        public final List<GroundedForecast> grounded;
        public final List<PlayfulFortune> playful;

        public ForecastBundle(int nextYear, List<GroundedForecast> grounded, List<PlayfulFortune> playful) {
            this.nextYear = nextYear;
            this.grounded = grounded;
            this.playful = playful;
        }
    }

    // ---- Tricky, Non-Obvious Quiz Generation (10–15 questions, zero #1 chat giveaways) --------

    public static List<QuizItem> generateQuizQuestions(SnapshotInput st, long seed) {
        final List<QuizItem> out = new ArrayList<>();
        if (st == null || (st.sentMessages < 5 && st.ownChannels.isEmpty() && st.favChannels.isEmpty()
            && (st.music == null || !st.music.hasAnyMusic()))) {
            return out;
        }
        final boolean ru = st.ru;
        final Random rnd = new Random(seed);

        // 1. Tricky Close-Circle Question: NEVER ask "Who is #1?" (everyone knows their #1!).
        //    Instead, ask either the hidden #3 dark-horse contact OR the exact % share of #1!
        if (st.topPeople.size() >= 3 && !st.topPeople.get(2).name.isEmpty() && st.topPeople.get(2).count >= 5) {
            final NamedCount p3 = st.topPeople.get(2);
            final List<String> pool = new ArrayList<>();
            // Exclude #1 so nobody confuses the question, and pit #3 against #2, #4, #5 & realistic peers
            if (st.topPeople.size() >= 2) pool.add(st.topPeople.get(1).name);
            for (int i = 3; i < st.topPeople.size(); i++) pool.add(st.topPeople.get(i).name);
            pool.addAll(Arrays.asList(
                ru ? "Избранное" : "Saved Messages",
                ru ? "Коллега по проекту" : "Project Teammate"
            ));
            final QuizItem q = makeChoiceQuestion(
                FactKey.CLOSE_CIRCLE_SHARE,
                ru ? "СКРЫТЫЙ ТОП-3" : "HIDDEN TOP 3",
                ru ? ("Кто занял неочевидное 3-е место в твоём личном топе переписок (сразу за «"
                    + firstTokenName(st.topPeople.get(0).name) + "» и 2-й строчкой)?")
                    : ("Who quietly claimed the #3 spot in your direct chats right behind your top two?"),
                p3.name, pool, rnd,
                p3.name + " — " + fmt(p3.count, ru) + " " + pluralMsg(p3.count, ru) + (ru ? " (3-е место за год)." : " (#3 of the year)."),
                ru ? "Источник: рейтинг отправленных сообщений в личных чатах" : "Source: direct chat sent message ranking"
            );
            if (q != null) out.add(q);
        } else if (!st.topPeople.isEmpty() && !st.topPeople.get(0).name.isEmpty() && st.sentMessages >= 20) {
            final NamedCount top = st.topPeople.get(0);
            final int pct = Math.max(1, Math.min(96, Math.round(top.count * 100f / Math.max(1, st.sentMessages))));
            final String ans = pct + "%";
            final List<String> decoys = buildTightPercentDecoys(pct);
            final QuizItem q = makeChoiceQuestion(
                FactKey.CLOSE_CIRCLE_SHARE,
                ru ? "КОНЦЕНТРАЦИЯ ОБЩЕНИЯ" : "CHAT CONCENTRATION",
                ru ? ("Какую точную долю всех твоих сообщений за год забрал диалог с «" + top.name + "»?")
                    : ("What exact share of all your messages this year went to \"" + top.name + "\"?"),
                ans, decoys, rnd,
                "«" + top.name + "» — " + fmt(top.count, ru) + " " + pluralMsg(top.count, ru) + " (" + ans + ").",
                ru ? "Источник: доля диалога #1 от общего числа твоих сообщений" : "Source: #1 chat share of total sent messages"
            );
            if (q != null) out.add(q);
        }

        // 2. Peak hour of day — with TIGHT neighboring hour slots (+/- 1h, +/- 2h) so you really have to think!
        if (st.sentMessages >= 5 && st.byHour[st.peakHour] > 0) {
            final String ans = hourSlot(st.peakHour);
            final List<String> decoys = new ArrayList<>();
            for (int off : new int[]{-1, 1, -2, 2, 3}) {
                decoys.add(hourSlot((st.peakHour + off + 24) % 24));
            }
            final QuizItem q = makeChoiceQuestion(
                FactKey.PEAK_HOUR,
                ru ? "ТОЧНЫЙ ЧАС ПИК" : "EXACT PEAK HOUR",
                ru ? "Какой конкретный часовой слот стал абсолютным рекордом твоей активности?"
                    : "Which exact 60-minute window was your absolute peak for texting?",
                ans, decoys, rnd,
                (ru ? "Между " : "Between ") + ans
                    + (ru ? " улетело больше всего сообщений — " : " you hit a peak of ")
                    + fmt(st.byHour[st.peakHour], ru) + " " + pluralMsg(st.byHour[st.peakHour], ru) + ".",
                ru ? "Источник: почасовой профиль отправленных сообщений" : "Source: hourly timestamp distribution"
            );
            if (q != null) out.add(q);
        }

        // 3. Peak month — decoys are the actual #2, #3, #4 runner-up months!
        if (st.byMonth[st.peakMonth] > 0) {
            final String ans = monthName(st.peakMonth, ru);
            final List<Integer> order = new ArrayList<>();
            for (int m = 0; m < 12; m++) {
                if (m != st.peakMonth) order.add(m);
            }
            Collections.sort(order, (a, b) -> Integer.compare(st.byMonth[b], st.byMonth[a]));
            final List<String> decoys = new ArrayList<>();
            for (int m : order) {
                decoys.add(monthName(m, ru));
            }
            final QuizItem q = makeChoiceQuestion(
                FactKey.PEAK_MONTH,
                ru ? "ГОНКА МЕСЯЦЕВ" : "MONTH DUEL",
                ru ? "Какой месяц с минимальным отрывом обошёл остальные и стал самым разговорчивым?"
                    : "Which month edged out the rest as your most talkative of the year?",
                ans, decoys, rnd,
                ans + " — " + fmt(st.byMonth[st.peakMonth], ru) + " " + pluralMsg(st.byMonth[st.peakMonth], ru) + ".",
                ru ? "Источник: помесячная статистика отправленных сообщений" : "Source: monthly message totals"
            );
            if (q != null) out.add(q);
        }

        // 4. Peak weekday — decoys are the closest runner-up weekdays!
        if (st.byWeekday[st.peakWeekday] > 0) {
            final String ans = weekdayName(st.peakWeekday, ru);
            final List<Integer> wdOrder = new ArrayList<>();
            for (int w = 0; w < 7; w++) {
                if (w != st.peakWeekday) wdOrder.add(w);
            }
            Collections.sort(wdOrder, (a, b) -> Integer.compare(st.byWeekday[b], st.byWeekday[a]));
            final List<String> decoys = new ArrayList<>();
            for (int w : wdOrder) decoys.add(weekdayName(w, ru));
            final QuizItem q = makeChoiceQuestion(
                FactKey.PEAK_WEEKDAY,
                ru ? "РИТМ НЕДЕЛИ" : "WEEKDAY PULSE",
                ru ? "Какой день недели по итогам года неожиданно набрал максимум твоих сообщений?"
                    : "Which day of the week quietly accumulated the highest message count?",
                ans, decoys, rnd,
                ans + " — " + fmt(st.byWeekday[st.peakWeekday], ru) + " " + pluralMsg(st.byWeekday[st.peakWeekday], ru) + ".",
                ru ? "Источник: распределение сообщений по дням недели" : "Source: weekday message aggregation"
            );
            if (q != null) out.add(q);
        }

        // 5. Longest daily streak — tight numeric neighbors!
        if (st.longestStreak >= 2) {
            final int n = st.longestStreak;
            final String ans = formatDays(n, ru);
            final List<String> decoys = buildNumericDayDecoys(n, ru);
            final QuizItem q = makeChoiceQuestion(
                FactKey.LONGEST_STREAK,
                ru ? "МАРАФОН БЕЗ ПАУЗ" : "UNBROKEN STREAK",
                ru ? "Сколько дней подряд продержалась твоя рекордная серия общения без единого пропуска?"
                    : "How many consecutive days did your longest unbroken texting streak last?",
                ans, decoys, rnd,
                (ru ? "Твой непрерывный марафон длился ровно " : "Your unbroken streak lasted ") + ans + ".",
                ru ? "Источник: ежедневный календарь активности" : "Source: daily activity calendar"
            );
            if (q != null) out.add(q);
        }

        // 6. Busiest single-day record — tight plausible distractors (+/- 18%..36%)!
        if (st.busiestDayCount >= 4) {
            final int n = st.busiestDayCount;
            final String ans = fmt(n, ru) + " " + pluralMsg(n, ru);
            final List<String> decoys = new ArrayList<>();
            for (int cand : buildTightCountCandidates(n)) {
                decoys.add(fmt(cand, ru) + " " + pluralMsg(cand, ru));
            }
            final String dayInfo = !st.busiestDayKey.isEmpty() ? (" (" + st.busiestDayKey + ")") : "";
            final QuizItem q = makeChoiceQuestion(
                FactKey.BUSIEST_DAY_COUNT,
                ru ? "ПИКОВЫЕ СУТКИ" : "DAILY RECORD",
                ru ? "Какой суточный рекорд отправленных сообщений ты поставил(а) в самый бурный день года?"
                    : "What was your single-day sent message record on the busiest day of the year?",
                ans, decoys, rnd,
                (ru ? "Рекордные сутки" : "Peak day") + dayInfo + ": " + ans + ".",
                ru ? "Источник: суточный максимум отправленных сообщений" : "Source: peak daily message count"
            );
            if (q != null) out.add(q);
        }

        // 7. Emoji question — ask #2 runner-up emoji if >= 3 emojis exist (since #1 ❤️/😂 is too easy!), else #1
        if (!st.topEmoji.isEmpty() && st.topEmoji.get(0).count >= 2) {
            final boolean askRunnerUp = st.topEmoji.size() >= 3 && st.topEmoji.get(1).count >= 2;
            final NamedCount targetEm = askRunnerUp ? st.topEmoji.get(1) : st.topEmoji.get(0);
            final List<String> decoys = new ArrayList<>();
            final LinkedHashSet<String> seenBase = new LinkedHashSet<>();
            seenBase.add(stripVs(targetEm.name));
            if (askRunnerUp) {
                // Exclude #1 from options since we name #1 right in the prompt!
                seenBase.add(stripVs(st.topEmoji.get(0).name));
            }
            for (int i = askRunnerUp ? 2 : 1; i < st.topEmoji.size(); i++) {
                final String cand = st.topEmoji.get(i).name;
                if (seenBase.add(stripVs(cand))) decoys.add(cand);
            }
            for (String fallback : new String[]{"✨", "🔥", "❤️", "😂", "😭", "🥺", "💀", "🤍"}) {
                if (seenBase.add(stripVs(fallback))) decoys.add(fallback);
            }
            final String prompt = askRunnerUp
                ? (ru ? ("Главный эмодзи — " + st.topEmoji.get(0).name + ". А какой занял 2-е место сразу за ним?")
                    : ("Your #1 emoji was " + st.topEmoji.get(0).name + " — which one took the #2 runner-up spot?"))
                : (ru ? "Какой эмодзи занял 1-е место в твоих текстах за год?"
                    : "Which emoji took the #1 spot in your messages this year?");
            final QuizItem q = makeChoiceQuestion(
                FactKey.TOP_EMOJI_1,
                ru ? "ЭМОДЗИ-ДУЭЛЬ" : "EMOJI DUEL",
                prompt,
                targetEm.name, decoys, rnd,
                targetEm.name + " — " + fmt(targetEm.count, ru) + (ru ? " раз(а) в твоих сообщениях." : " times in your messages."),
                ru ? "Источник: частота эмодзи в отправленных текстах" : "Source: emoji scanner on sent texts"
            );
            if (q != null) out.add(q);
        }

        // 8. Personal Vocabulary Duel (strictly filtered of stop/filler words, close-rank contenders!)
        {
            final List<NamedCount> personalWords = filterPersonalWords(st.topWords);
            if (personalWords.size() >= 4) {
                // Pit #1 personal word against #2, #3, #4 (all genuinely personal words with closest counts!)
                final NamedCount topW = personalWords.get(0);
                final List<String> decoys = new ArrayList<>();
                for (int idx = 1; idx < Math.min(7, personalWords.size()); idx++) {
                    decoys.add(personalWords.get(idx).name);
                }
                final QuizItem q = makeChoiceQuestion(
                    FactKey.TOP_WORD_1,
                    ru ? "ЛИЧНЫЙ СЛОВАРЬ" : "SIGNATURE WORD",
                    ru ? "Какое из этих твоих характерных слов встречалось в переписках чаще трёх остальных?"
                        : "Which of these personal words appeared in your messages more often than the other three?",
                    topW.name, decoys, rnd,
                    "«" + topW.name + "» — " + fmt(topW.count, ru) + (ru ? " употреблений за год." : " occurrences this year."),
                    ru ? "Источник: твой личный словарь (без служебных и бытовых слов)" : "Source: personal word frequency (stop-words excluded)"
                );
                if (q != null) out.add(q);
            }
        }

        // 9. Media format duel — ask #2 format if >= 2 active formats exist, else #1!
        {
            final List<NamedCount> mediaList = buildMediaRanking(st, ru);
            if (mediaList.size() >= 2 && mediaList.get(1).count >= 3) {
                final NamedCount m1 = mediaList.get(0);
                final NamedCount m2 = mediaList.get(1);
                final List<String> decoys = new ArrayList<>();
                for (int i = 2; i < mediaList.size(); i++) decoys.add(mediaList.get(i).name);
                for (String fb : Arrays.asList(
                    ru ? "Голосовые сообщения" : "Voice messages",
                    ru ? "Видеокружки" : "Video notes",
                    ru ? "GIF-анимации" : "GIF animations",
                    ru ? "Фотографии" : "Photos",
                    ru ? "Стикеры" : "Stickers"
                )) {
                    if (!fb.equalsIgnoreCase(m1.name) && !fb.equalsIgnoreCase(m2.name)) decoys.add(fb);
                }
                final QuizItem q = makeChoiceQuestion(
                    FactKey.DOMINANT_MEDIA,
                    ru ? "ФОРМАТ #2" : "FORMAT #2",
                    ru ? ("На 1-м месте среди вложений — «" + m1.name + "». А какой формат занял 2-е место?")
                        : ("\"" + m1.name + "\" ranked #1 among attachments — which format took #2?"),
                    m2.name, decoys, rnd,
                    m2.name + " — " + fmt(m2.count, ru) + (ru ? " отправлений за год." : " sent this year."),
                    ru ? "Источник: статистика отправленных медиавложений" : "Source: sent media attachments counter"
                );
                if (q != null) out.add(q);
            } else if (!mediaList.isEmpty() && mediaList.get(0).count >= 2) {
                final NamedCount topM = mediaList.get(0);
                final List<String> decoys = Arrays.asList(
                    ru ? "Голосовые сообщения" : "Voice messages",
                    ru ? "Видеокружки" : "Video notes",
                    ru ? "GIF-анимации" : "GIF animations",
                    ru ? "Фотографии" : "Photos",
                    ru ? "Стикеры" : "Stickers"
                );
                final QuizItem q = makeChoiceQuestion(
                    FactKey.DOMINANT_MEDIA,
                    ru ? "ЛЮБИМЫЙ ФОРМАТ" : "FAVORITE FORMAT",
                    ru ? "Какой формат вложений ты отправлял(а) чаще остальных?"
                        : "Which attachment format did you send more than any other?",
                    topM.name, decoys, rnd,
                    topM.name + " — " + fmt(topM.count, ru) + (ru ? " отправлений за год." : " sent this year."),
                    ru ? "Источник: статистика отправленных вложений" : "Source: sent media attachments counter"
                );
                if (q != null) out.add(q);
            }
        }

        // 10. Semantic Interest / Rising Topic question
        if (st.interests != null && st.interests.hasMeaningfulTopics()) {
            final boolean askRising = !st.interests.risingTopics.isEmpty();
            final IosgramWrappedTopics.TopicSummary targetTopic = askRising
                ? st.interests.risingTopics.get(0)
                : st.interests.topTopics.get(0);
            final String ans = targetTopic.def.icon + " " + targetTopic.def.title(ru);
            final List<String> decoys = new ArrayList<>();
            for (IosgramWrappedTopics.TopicDef def : IosgramWrappedTopics.allDefinitions()) {
                if (!def.id.equals(targetTopic.def.id)) {
                    boolean alsoRising = false;
                    if (askRising) {
                        for (IosgramWrappedTopics.TopicSummary rt : st.interests.risingTopics) {
                            if (rt.def.id.equals(def.id)) {
                                alsoRising = true;
                                break;
                            }
                        }
                    }
                    if (!alsoRising) {
                        decoys.add(def.icon + " " + def.title(ru));
                    }
                }
            }
            Collections.shuffle(decoys, rnd);
            final String prompt = askRising
                ? (ru ? "Какая тема сильнее всего выросла в твоих переписках ко второй половине года?"
                    : "Which interest topic grew the sharpest in your messages during the second half of the year?")
                : (ru ? "Какая тематическая сфера чаще всего всплывала в твоих обсуждениях?"
                    : "Which interest topic appeared most often in your discussions?");
            final String expl = askRising
                ? (ans + (ru ? ": рывок +" : ": +") + targetTopic.h2GrowthPercent()
                    + (ru ? "% во II полугодии (" : "% in H2 (") + fmt(targetTopic.totalCount, ru) + (ru ? " совп.)." : " matches)."))
                : (ans + " — " + fmt(targetTopic.totalCount, ru) + (ru ? " тематических совпадений (" : " matches (")
                    + targetTopic.sharePercent + "%).");
            final QuizItem q = makeChoiceQuestion(
                FactKey.RISING_OR_TOP_TOPIC,
                ru ? "СДВИГ ИНТЕРЕСОВ" : "TOPIC SHIFT",
                prompt, ans, decoys, rnd, expl,
                ru ? "Источник: семантический анализ тем твоих сообщений" : "Source: semantic topic analysis of your messages"
            );
            if (q != null) out.add(q);
        }

        // 11. Music highlight question — tricky mention count or #1/#2 track!
        if (st.music != null && st.music.hasAnyMusic()) {
            if (!st.music.mentionedArtists.isEmpty() && st.music.mentionedArtists.get(0).mentionCount >= 4) {
                final IosgramWrappedMusic.MentionedArtist ma = st.music.mentionedArtists.get(0);
                final int mc = ma.mentionCount;
                final String ans = fmt(mc, ru) + (ru ? " раз(а)" : " times");
                final List<String> decoys = new ArrayList<>();
                for (int cand : buildTightCountCandidates(mc)) {
                    decoys.add(fmt(cand, ru) + (ru ? " раз(а)" : " times"));
                }
                final QuizItem q = makeChoiceQuestion(
                    FactKey.TOP_MUSIC_ITEM,
                    ru ? "МУЗЫКА В ЧАТАХ" : "MUSIC IN CHATS",
                    ru ? ("Сколько раз за год ты упомянул(а) «" + ma.artist + "» в своих сообщениях?")
                        : ("How many times did you mention \"" + ma.artist + "\" in your messages this year?"),
                    ans, decoys, rnd,
                    ma.artist + " — " + ma.countLabel(ru) + ".",
                    ru ? "Источник: упоминания исполнителей в твоих текстах" : "Source: artist mentions in your messages"
                );
                if (q != null) out.add(q);
            } else if (st.music.topTracks.size() >= 3) {
                final IosgramWrappedMusic.TrackRank topTr = st.music.topTracks.get(0);
                final String ans = truncateOption(topTr.displayLine(), 44);
                final List<String> decoys = new ArrayList<>();
                for (int i = 1; i < st.music.topTracks.size(); i++) {
                    decoys.add(truncateOption(st.music.topTracks.get(i).displayLine(), 44));
                }
                final String srcName = IosgramWrappedMusic.sourceBadge(topTr.primarySource, ru);
                final QuizItem q = makeChoiceQuestion(
                    FactKey.TOP_MUSIC_ITEM,
                    ru ? "МУЗЫКА ГОДА" : "YEAR IN MUSIC",
                    ru ? "Какой из этих треков возглавил твой персональный музыкальный рейтинг?"
                        : "Which of these tracks topped your personal music ranking?",
                    ans, decoys, rnd,
                    ans + " (" + topTr.metricSubtitle(ru) + ").",
                    (ru ? "Источник: " : "Source: ") + srcName
                );
                if (q != null) out.add(q);
            }
        }

        // 12. Runner-up Group Chat (#2 group instead of obvious #1 group!)
        if (st.topGroups.size() >= 3 && !st.topGroups.get(1).name.isEmpty()) {
            final NamedCount g1 = st.topGroups.get(0);
            final NamedCount g2 = st.topGroups.get(1);
            final List<String> decoys = new ArrayList<>();
            for (int i = 2; i < st.topGroups.size(); i++) decoys.add(st.topGroups.get(i).name);
            decoys.addAll(Arrays.asList(
                ru ? "Рабочий общий чат" : "General Work Group",
                ru ? "Обсуждение канала" : "Channel Discussion"
            ));
            final QuizItem q = makeChoiceQuestion(
                FactKey.RUNNER_UP_GROUP,
                ru ? "ГРУППА #2" : "RUNNER-UP GROUP",
                ru ? ("Какая группа оказалась на 2-м месте по твоим сообщениям — сразу после «" + truncateOption(g1.name, 26) + "»?")
                    : ("Which group chat came in #2 for your sent messages right behind \"" + truncateOption(g1.name, 26) + "\"?"),
                g2.name, decoys, rnd,
                g2.name + " — " + fmt(g2.count, ru) + " " + pluralMsg(g2.count, ru) + ".",
                ru ? "Источник: рейтинг твоих сообщений в групповых чатах" : "Source: your sent messages across group chats"
            );
            if (q != null) out.add(q);
        } else if (st.topGroups.size() == 2 && st.topGroups.get(0).count >= 5) {
            final NamedCount g1 = st.topGroups.get(0);
            final int n = g1.count;
            final String ans = fmt(n, ru) + " " + pluralMsg(n, ru);
            final List<String> decoys = new ArrayList<>();
            for (int cand : buildTightCountCandidates(n)) {
                decoys.add(fmt(cand, ru) + " " + pluralMsg(cand, ru));
            }
            final QuizItem q = makeChoiceQuestion(
                FactKey.RUNNER_UP_GROUP,
                ru ? "ГРУППОВЫЕ ЧАТЫ" : "GROUP VOLUME",
                ru ? ("Сколько сообщений ты написал(а) за год в группе «" + truncateOption(g1.name, 28) + "»?")
                    : ("How many messages did you send in \"" + truncateOption(g1.name, 28) + "\" this year?"),
                ans, decoys, rnd,
                g1.name + " — " + ans + ".",
                ru ? "Источник: твои сообщения в групповых чатах" : "Source: your messages in group chats"
            );
            if (q != null) out.add(q);
        }

        // 13. Best rhythm & reciprocity match (50/50 balance + overlapping active hours — non-obvious!)
        if (st.topCompat.size() >= 2 && !st.topCompat.get(0).name.isEmpty()) {
            final NamedCount bestC = st.topCompat.get(0);
            final List<String> decoys = new ArrayList<>();
            for (int i = 1; i < st.topCompat.size(); i++) decoys.add(st.topCompat.get(i).name);
            for (NamedCount p : st.topPeople) {
                if (!p.name.equals(bestC.name)) decoys.add(p.name);
            }
            decoys.add(ru ? "Случайный собеседник" : "Occasional Contact");
            final QuizItem q = makeChoiceQuestion(
                FactKey.BEST_COMPAT_1,
                ru ? "СИНХРОННОСТЬ РИТМА" : "WAVELENGTH",
                ru ? "С кем у тебя совпали и баланс диалога 50/50, и одни и те же часы онлайна (высший индекс синхронности)?"
                    : "Who matched your active hours and 50/50 reply balance best this year?",
                bestC.name, decoys, rnd,
                bestC.name + " — " + bestC.count + "% " + (ru ? "совпадения по балансу и часам активности." : "rhythm & reciprocity match."),
                ru ? "Источник: индекс взаимности 50/50 и пересечения часов активности" : "Source: 50/50 reciprocity & active-hour overlap"
            );
            if (q != null) out.add(q);
        }

        // 14. First message of the year chat (hard to remember in December!)
        if (!st.firstMsgChat.isEmpty() && (st.topPeople.size() + st.topGroups.size() >= 2)) {
            final List<String> decoys = collectChatNameDecoys(st.firstMsgChat, st, ru);
            final String snippetInfo = !st.firstMsgSnippet.isEmpty()
                ? (ru ? " («" + truncateOption(st.firstMsgSnippet, 48) + "»)" : (" (\"" + truncateOption(st.firstMsgSnippet, 48) + "\")"))
                : "";
            final QuizItem q = makeChoiceQuestion(
                FactKey.FIRST_MSG_CHAT,
                ru ? "ПЕРВАЯ СТРОЧКА ГОДА" : "FIRST LINE",
                ru ? "Вспомнишь, в какой чат улетело твоё самое первое текстовое сообщение года?"
                    : "Can you recall which chat received your very first text message of the year?",
                st.firstMsgChat, decoys, rnd,
                st.firstMsgChat + snippetInfo + ".",
                ru ? "Источник: самое раннее текстовое сообщение года" : "Source: earliest sent text timestamp of the year"
            );
            if (q != null) out.add(q);
        }

        // 15. Voice & round minutes OR curiosity questions count (with tight numeric decoys!)
        if (st.voiceSeconds >= 120 && out.size() < MAX_QUIZ_QUESTIONS) {
            final int mins = Math.max(1, Math.round(st.voiceSeconds / 60f));
            final String ans = fmt(mins, ru) + (ru ? " мин" : " min");
            final List<String> decoys = new ArrayList<>();
            for (int c : buildTightCountCandidates(mins)) {
                decoys.add(fmt(c, ru) + (ru ? " мин" : " min"));
            }
            final QuizItem q = makeChoiceQuestion(
                FactKey.VOICE_MINUTES,
                ru ? "ЖИВОЙ ГОЛОС" : "VOICE & ROUNDS",
                ru ? "Сколько суммарно минут длятся все записанные тобой за год голосовые и видеокружки?"
                    : "How many total minutes of voice & video notes did you record this year?",
                ans, decoys, rnd,
                (ru ? "Суммарно " : "Total: ") + ans + " (" + fmt(st.voiceCount + st.roundCount, ru)
                    + (ru ? " записей)." : " recordings)."),
                ru ? "Источник: длительность отправленных голосовых и кружков" : "Source: duration of sent voice & video notes"
            );
            if (q != null) out.add(q);
        }

        if (st.questionsCount >= 5 && out.size() < MAX_QUIZ_QUESTIONS) {
            final int qc = st.questionsCount;
            final String ans = fmt(qc, ru) + (ru ? " вопр." : " questions");
            final List<String> decoys = new ArrayList<>();
            for (int c : buildTightCountCandidates(qc)) {
                decoys.add(fmt(c, ru) + (ru ? " вопр." : " questions"));
            }
            final QuizItem q = makeChoiceQuestion(
                FactKey.QUESTIONS_COUNT,
                ru ? "ИНДЕКС ЛЮБОПЫТСТВА" : "CURIOSITY",
                ru ? "В скольких твоих сообщениях за год встречался вопросительный знак «?»?"
                    : "How many of your sent messages this year contained a question mark '?'?",
                ans, decoys, rnd,
                (ru ? "Ровно " : "Exactly ") + fmt(qc, ru)
                    + (ru ? " сообщений с вопросом за период." : " question messages in this period."),
                ru ? "Источник: пунктуационный анализ отправленных текстов" : "Source: punctuation analysis of sent texts"
            );
            if (q != null) out.add(q);
        }

        // 16. Longest single message chat
        if (out.size() < MAX_QUIZ_QUESTIONS && !st.longestMsgChat.isEmpty() && st.longestMsgChars >= 40) {
            final List<String> decoys = collectChatNameDecoys(st.longestMsgChat, st, ru);
            final QuizItem q = makeChoiceQuestion(
                FactKey.LONGEST_MSG_CHAT,
                ru ? "ЛОНГРИД ГОДА" : "LONGEST TEXT",
                ru ? ("В какой чат ушло твоё самое длинное сообщение года (" + fmt(st.longestMsgChars, ru) + " симв.)?")
                    : ("Which chat received your single longest message of the year (" + fmt(st.longestMsgChars, ru) + " chars)?"),
                st.longestMsgChat, decoys, rnd,
                st.longestMsgChat + " — " + fmt(st.longestMsgChars, ru) + (ru ? " символов одним текстом." : " characters in one message."),
                ru ? "Источник: рекорд длины отправленного сообщения" : "Source: maximum sent text length"
            );
            if (q != null) out.add(q);
        }

        // 17. Favorite / own channel
        if (out.size() < MAX_QUIZ_QUESTIONS && (!st.favChannels.isEmpty() || !st.ownChannels.isEmpty())) {
            final boolean useFav = !st.favChannels.isEmpty();
            final NamedCount ch = useFav ? st.favChannels.get(0) : st.ownChannels.get(0);
            final List<String> decoys = new ArrayList<>();
            if (useFav) {
                for (int i = 1; i < st.favChannels.size(); i++) decoys.add(st.favChannels.get(i).name);
            } else {
                for (int i = 1; i < st.ownChannels.size(); i++) decoys.add(st.ownChannels.get(i).name);
            }
            decoys.addAll(Arrays.asList(
                ru ? "Дайджест технологий" : "Tech Digest",
                ru ? "Городские новости" : "City News",
                ru ? "Утренний обзор" : "Morning Brief"
            ));
            final QuizItem q = makeChoiceQuestion(
                FactKey.FAV_OR_OWN_CHANNEL,
                ru ? "КАНАЛЫ" : "CHANNELS",
                useFav
                    ? (ch.reactionOnly
                        ? (ru ? "В каком канале ты чаще всего оставлял(а) выбранные реакции?"
                            : "Which channel received the most of your chosen reactions?")
                        : (ru ? "Из какого канала ты чаще всего пересылал(а) посты и ставил(а) реакции?"
                            : "Which channel ranked #1 based on your forwards, comments, and reactions?"))
                    : (ru ? "Какой из твоих собственных каналов собрал наибольший охват за год?"
                        : "Which of your own channels earned the highest reach this year?"),
                ch.name, decoys, rnd,
                ch.name + ".",
                useFav
                    ? (ch.reactionOnly
                        ? (ru ? "Источник: выбранные реакции в локальной истории Telegram"
                            : "Source: chosen reactions in your local Telegram history")
                        : (ru ? "Источник: твои пересылки, комментарии и реакции" : "Source: your forwards, comments & reactions"))
                    : (ru ? "Источник: статистика твоих собственных каналов" : "Source: your own channel statistics")
            );
            if (q != null) out.add(q);
        }

        if (out.size() > MAX_QUIZ_QUESTIONS) {
            return new ArrayList<>(out.subList(0, MAX_QUIZ_QUESTIONS));
        }
        return out;
    }

    private static QuizItem makeChoiceQuestion(FactKey key, String badge, String prompt,
                                               String correctRaw, List<String> candidateDecoys,
                                               Random rnd, String explanation, String sourceLabel) {
        if (correctRaw == null || correctRaw.trim().isEmpty()) {
            return null;
        }
        final String ans = correctRaw.trim();
        final LinkedHashSet<String> unique = new LinkedHashSet<>();
        unique.add(ans);
        if (candidateDecoys != null) {
            for (String d : candidateDecoys) {
                if (unique.size() >= 4) break;
                if (d == null) continue;
                final String clean = d.trim();
                if (!clean.isEmpty() && !clean.equalsIgnoreCase(ans)) {
                    unique.add(clean);
                }
            }
        }
        if (unique.size() < 3) {
            return null;
        }
        final List<String> opts = new ArrayList<>(unique);
        Collections.shuffle(opts, rnd);
        int corrIdx = opts.indexOf(ans);
        if (corrIdx < 0) corrIdx = 0;
        return new QuizItem(key, badge, prompt, opts.toArray(new String[0]), corrIdx, ans, explanation, sourceLabel);
    }

    // ---- Visual Fun Facts & Tangible Comparisons Builder (Step 7) -----------------------------

    public static FunFactsBundle buildFunFacts(SnapshotInput st) {
        final boolean ru = st == null || st.ru;
        final List<VisualFactCard> cards = new ArrayList<>();
        final List<MiniCuriosity> deck = new ArrayList<>();
        if (st == null || (st.sentMessages <= 0 && st.wordsWritten <= 0)) {
            return new FunFactsBundle(cards, deck);
        }

        final long words = Math.max(st.wordsWritten, st.charsWritten / 6L);
        final long chars = Math.max(st.charsWritten, words * 5L);

        // 1. Literary comparison: exact "War and Peace" (560,000 words) ratio + closest classic book!
        if (words > 0) {
            final double wapRatio = words / 560_000.0;
            final String wapStr = formatDec(wapRatio, wapRatio >= 0.10 ? 2 : 3, ru);
            final String hero = wapStr + (ru ? " «Войны и мира»" : "× War and Peace");
            final int a4Pages = Math.max(1, Math.round(chars / 1800f));

            final String matchBookRu;
            final String matchBookEn;
            if (words >= 480_000) {
                matchBookRu = "Почти вся четырёхтомная эпопея Л. Н. Толстого целиком (" + fmt(a4Pages, true) + " стр. А4)!";
                matchBookEn = "Nearly Leo Tolstoy's entire four-volume epic (" + fmt(a4Pages, false) + " A4 pages)!";
            } else if (words >= 110_000) {
                final String mm = formatDec(words / 118_000.0, 2, true);
                matchBookRu = "Это " + mm + " романа «Мастер и Маргарита» или " + formatDec(words / 140_000.0, 2, true)
                    + " первого тома «Войны и мира» (" + fmt(a4Pages, true) + " плотных страниц А4).";
                matchBookEn = "Equivalent to " + formatDec(words / 118_000.0, 2, false) + "× The Master and Margarita ("
                    + fmt(a4Pages, false) + " manuscript pages).";
            } else if (words >= 42_000) {
                final String hp = formatDec(words / 77_000.0, 2, true);
                matchBookRu = "Это " + hp + " книги «Гарри Поттер и философский камень» — целая увесистая рукопись на "
                    + fmt(a4Pages, true) + " страниц А4.";
                matchBookEn = "That's " + formatDec(words / 77_000.0, 2, false) + "× Harry Potter and the Philosopher's Stone ("
                    + fmt(a4Pages, false) + " A4 pages).";
            } else if (words >= 10_000) {
                final String lp = formatDec(words / 12_800.0, 1, true);
                matchBookRu = "По объёму твои сообщения равны " + lp + " повестям «Маленький принц» ("
                    + fmt(a4Pages, true) + " страниц текста А4).";
                matchBookEn = "By word count, your chats equal " + formatDec(words / 12_800.0, 1, false)
                    + "× The Little Prince (" + fmt(a4Pages, false) + " A4 pages).";
            } else {
                final int stories = Math.max(1, Math.round(words / 2200f));
                matchBookRu = "Хватит на " + stories + " " + pluralRu(stories, "рассказ", "рассказа", "рассказов")
                    + " Чехова — " + fmt(a4Pages, true) + " стр. А4 чистого текста.";
                matchBookEn = "Enough to fill " + stories + " classic short stories (" + fmt(a4Pages, false) + " A4 pages).";
            }

            final float bookProg = (float) Math.min(1.0, wapRatio >= 0.08 ? wapRatio : (words / 77_000.0));
            cards.add(new VisualFactCard(
                FactVisualKind.BOOK_VOLUMES,
                "📚",
                ru ? "КНИЖНАЯ ПОЛКА ГОДА" : "LITERARY SCALE",
                hero,
                ru ? ("Написано " + fmt(words, true) + " слов") : (fmt(words, false) + " words written"),
                ru ? matchBookRu : matchBookEn,
                ru ? ("Твои тексты: " + fmt(words, true) + " сл.") : ("You: " + fmt(words, false) + " w"),
                wapRatio >= 0.08
                    ? (ru ? "4 тома Толстого: 560 000" : "4 volumes: 560k")
                    : (ru ? "Роман (77 000 сл.)" : "Novel (77k w)"),
                bookProg,
                null,
                new String[]{"I", "II", "III", "IV"}
            ));
        }

        // 2. Architectural height of printed chat roll (1.8 cm per bubble + line wraps)
        if (st.sentMessages >= 5) {
            final double heightM = st.sentMessages * 0.018 + (chars / 45.0) * 0.0045;
            final String hStr = formatDec(heightM, heightM >= 10 ? 1 : 2, ru) + (ru ? " м" : " m");

            final String landmarkNameRu;
            final String landmarkNameEn;
            final double landmarkM;
            final String descRu;
            final String descEn;
            if (heightM >= 400) {
                landmarkNameRu = "Останкинская башня (540 м)";
                landmarkNameEn = "Ostankino Tower (540 m)";
                landmarkM = 540.0;
                descRu = "Если распечатать каждое твоё сообщение на бумажной ленте, рулон поднимется в облака на уровень самых высоких телебашен мира 🏙️";
                descEn = "Printed onto a continuous paper roll, your messages would tower alongside the tallest spires on Earth 🏙️";
            } else if (heightM >= 150) {
                landmarkNameRu = "Эйфелева башня (330 м)";
                landmarkNameEn = "Eiffel Tower (330 m)";
                landmarkM = 330.0;
                descRu = "Бумажная лента из всех твоих сообщений за год соревнуется по высоте с главным зданием МГУ (240 м) и Эйфелевой башней 🗼";
                descEn = "Stacked end-to-end on a receipt roll, your messages rival iconic skyscrapers and the Eiffel Tower 🗼";
            } else if (heightM >= 60) {
                landmarkNameRu = "Биг-Бен (96 м)";
                landmarkNameEn = "Big Ben (96 m)";
                landmarkM = 96.0;
                descRu = "Рулон с твоими переписками оказался бы сопоставим со Статуей Свободы (93 м) и часовой башней Биг-Бена 🗽🕰️";
                descEn = "A printed roll of your messages stands shoulder-to-shoulder with the Statue of Liberty (93 m) and Big Ben 🗽";
            } else if (heightM >= 18) {
                landmarkNameRu = "Пизанская башня (56 м)";
                landmarkNameEn = "Leaning Tower of Pisa (56 m)";
                landmarkM = 56.0;
                descRu = "Если склеить все твои пузыри сообщений в одну ленту, она перерастёт многоэтажный дом и подтянется к Пизанской башне 🏛️";
                descEn = "Taped into a vertical strip, your chat bubbles tower above an apartment block toward the Tower of Pisa 🏛️";
            } else {
                landmarkNameRu = "Пятиэтажный дом (15 м)";
                landmarkNameEn = "5-Story Building (15 m)";
                landmarkM = 15.0;
                descRu = "Даже компактная распечатка твоих сообщений тянется вверх как фасад городского дома или три жирафа друг на друге 🦒";
                descEn = "Printed on paper cards, your messages already climb as tall as a multi-story building 🦒";
            }

            cards.add(new VisualFactCard(
                FactVisualKind.LANDMARK_TOWER,
                "🗼",
                ru ? "ВЫСОТА ПЕРЕПИСКИ" : "CHAT TOWER HEIGHT",
                hStr,
                ru ? "В бумажной ленте сообщений" : "If printed on a paper roll",
                ru ? descRu : descEn,
                ru ? ("Твоя лента: " + hStr) : ("Your roll: " + hStr),
                ru ? landmarkNameRu : landmarkNameEn,
                (float) Math.min(1.0, heightM / landmarkM),
                new int[]{(int) Math.round(heightM * 10), (int) Math.round(landmarkM * 10)},
                null
            ));
        }

        // 3. Thumb / Keyboard Travel Distance (1.38 cm finger travel per typed character)
        if (chars >= 300) {
            final double meters = chars * 0.0138;
            final boolean useKm = meters >= 950;
            final String distHero = useKm
                ? (formatDec(meters / 1000.0, 2, ru) + (ru ? " км" : " km"))
                : (fmt(Math.round(meters), ru) + (ru ? " м" : " m"));

            final String routeRu;
            final String routeEn;
            final String targetLabelRu;
            final String targetLabelEn;
            final float routeProg;
            if (meters >= 10_000) {
                routeProg = (float) Math.min(1.0, meters / 21_097.0);
                targetLabelRu = "Полумарафон 21,1 км";
                targetLabelEn = "Half-marathon 21.1 km";
                routeRu = "Набирая сообщения, твои большие пальцы пробежали по стеклу экрана настоящую беговую дистанцию 🏃‍♀️✨";
                routeEn = "Tapping from key to key, your thumbs literally ran a long-distance race across your glass screen 🏃‍♀️✨";
            } else if (meters >= 1_800) {
                routeProg = (float) Math.min(1.0, meters / 4_500.0);
                targetLabelRu = "Невский пр-т (4,5 км)";
                targetLabelEn = "Airport runway (3.8 km)";
                routeRu = "Столько километров твои пальцы намотали по клавиатуре — как пешая прогулка вдоль всего Невского проспекта или взлётная полоса лайнера ✈️";
                routeEn = "Your thumbs glided across the keyboard as far as an international airport runway ✈️";
            } else {
                final int fields = Math.max(1, (int) Math.round(meters / 105.0));
                routeProg = (float) Math.min(1.0, meters / 1_500.0);
                targetLabelRu = fields + (ru ? " футб. полей" : " pitches");
                targetLabelEn = fields + " soccer fields";
                routeRu = "Каждый символ — микроскопический шаг пальца по клавиатуре. За год набежала дистанция в "
                    + fields + " " + pluralRu(fields, "футбольное поле", "футбольных поля", "футбольных полей") + " ⚽";
                routeEn = "Across the year, your fingers traveled the length of " + fields + " full-size soccer fields ⚽";
            }

            cards.add(new VisualFactCard(
                FactVisualKind.KEYBOARD_TRACK,
                "⌨️",
                ru ? "МАРАФОН ПАЛЬЦЕВ" : "THUMB MARATHON",
                distHero,
                ru ? ("Пробег по экрану (" + fmt(chars, true) + " симв.)") : ("Screen distance (" + fmt(chars, false) + " chars)"),
                ru ? routeRu : routeEn,
                ru ? "Старт 0 м" : "Start 0 m",
                ru ? targetLabelRu : targetLabelEn,
                routeProg,
                null,
                null
            ));
        }

        // 4. Audio Podcast / Film Length (if voice/rounds exist) OR Live Audiobook Monologue
        if (st.voiceSeconds >= 90) {
            final int mins = Math.max(2, Math.round(st.voiceSeconds / 60f));
            final int totalClips = st.voiceCount + st.roundCount;
            final String hero = mins >= 90
                ? ((mins / 60) + (ru ? " ч " : "h ") + (mins % 60) + (ru ? " мин" : "m"))
                : (fmt(mins, ru) + (ru ? " мин эфира" : " min on air"));
            final String descRu = mins >= 95
                ? ("Твои " + fmt(totalClips, true) + " голосовых и кружков тянут на "
                    + formatDec(mins / 110.0, 1, true) + " полнометражного фильма в кинотеатре 🎬🎙️")
                : ("Из твоих " + fmt(totalClips, true) + " голосовых и видеокружков получился бы полноценный выпуск подкаста или "
                    + formatDec(mins / 22.0, 1, true) + " стороны виниловой пластинки LP 💿🎙️");
            final String descEn = mins >= 95
                ? ("Your " + fmt(totalClips, false) + " voice & video notes equal "
                    + formatDec(mins / 110.0, 1, false) + "× a full-length feature film 🎬🎙️")
                : ("Your " + fmt(totalClips, false) + " recordings could fill a podcast episode or "
                    + formatDec(mins / 22.0, 1, false) + "× a vinyl LP side 💿🎙️");

            cards.add(new VisualFactCard(
                FactVisualKind.AUDIO_WAVEFORM,
                "🎙️",
                ru ? "СОБСТВЕННЫЙ ЭФИР" : "PERSONAL BROADCAST",
                hero,
                ru ? (fmt(st.voiceCount, true) + " голосовых и " + fmt(st.roundCount, true) + " кружков")
                    : (fmt(st.voiceCount, false) + " voice & " + fmt(st.roundCount, false) + " video notes"),
                ru ? descRu : descEn,
                ru ? "Записано тобой" : "Recorded by you",
                mins >= 95 ? (ru ? "Кинофильм (110 мин)" : "Feature film (110m)") : (ru ? "Винил LP (22 мин)" : "Vinyl LP (22m)"),
                (float) Math.min(1.0, mins / (mins >= 95 ? 110.0 : 45.0)),
                null,
                null
            ));
        } else if (words >= 300) {
            final int speakMins = Math.max(2, Math.round(words / 130f));
            final String hero = speakMins >= 60
                ? ((speakMins / 60) + (ru ? " ч " : "h ") + (speakMins % 60) + (ru ? " мин вслух" : "m aloud"))
                : (speakMins + (ru ? " мин вслух" : " min aloud"));
            cards.add(new VisualFactCard(
                FactVisualKind.AUDIO_WAVEFORM,
                "🎧",
                ru ? "АУДИОКНИГА ГОДА" : "AUDIOBOOK LENGTH",
                hero,
                ru ? "Если зачитать твои тексты без пауз" : "If read aloud nonstop",
                speakMins >= 210
                    ? (ru ? "При темпе диктора 130 слов в минуту твоей аудиокниги хватило бы на всю дорогу на «Сапсане» из Москвы в Петербург 🚄🎧"
                        : "At audiobook pace (130 wpm), reading your chats aloud would last an entire intercity high-speed train trip 🚄🎧")
                    : (ru ? "При живом темпе речи 130 слов в минуту все твои сообщения прозвучали бы как сольный стендап-концерт 🎤✨"
                        : "At natural speaking speed (130 wpm), your messages would fill an entire live stand-up set 🎤✨"),
                ru ? "Темп 130 сл./мин" : "130 words/min",
                speakMins >= 210 ? (ru ? "Рейс 4 ч (240 мин)" : "4h trip (240m)") : (ru ? "Концерт (90 мин)" : "Live set (90m)"),
                (float) Math.min(1.0, speakMins / (speakMins >= 210 ? 240.0 : 90.0)),
                null,
                null
            ));
        }

        // 5. Emotional & Midnight Spectrum Card (? / ! / 😂 / 🌙)
        final int emSum = st.questionsCount + st.exclamationsCount + st.laughsCount + st.nightMessages;
        if (emSum >= 5) {
            final int nightPct = Math.round(st.nightMessages * 100f / Math.max(1, st.sentMessages));
            final int qEvery = st.questionsCount > 0 ? Math.max(1, Math.round((float) st.sentMessages / st.questionsCount)) : 0;
            final String hero = nightPct >= 18
                ? (nightPct + (ru ? "% после полуночи" : "% after midnight"))
                : (fmt(st.questionsCount + st.exclamationsCount + st.laughsCount, ru) + (ru ? " живых реакций" : " expressive cues"));
            final String descRu = (qEvery > 0
                ? ("Каждое " + qEvery + "-е твоё сообщение — с вопросом «?», ")
                : "В твоих текстах ")
                + fmt(st.laughsCount, true) + " вспышек смеха 😂, "
                + fmt(st.exclamationsCount, true) + " восклицаний «!» и "
                + fmt(st.nightMessages, true) + " полуночных сообщений 🌙";
            final String descEn = fmt(st.questionsCount, false) + " questions ❓, "
                + fmt(st.laughsCount, false) + " bursts of laughter 😂, "
                + fmt(st.exclamationsCount, false) + " exclamations ❗, and "
                + fmt(st.nightMessages, false) + " late-night messages 🌙";

            cards.add(new VisualFactCard(
                FactVisualKind.EMOTION_SPECTRUM,
                "⚡",
                ru ? "ПУЛЬС И ИНТОНАЦИЯ" : "TONE & PULSE",
                hero,
                ru ? "Вопросы, эмоции, смех и ночь" : "Questions, laughs & late nights",
                ru ? descRu : descEn,
                ru ? "Спектр твоих сообщений" : "Your expression mix",
                "",
                1f,
                new int[]{
                    Math.max(1, st.questionsCount),
                    Math.max(1, st.exclamationsCount),
                    Math.max(1, st.laughsCount),
                    Math.max(1, st.nightMessages)
                },
                ru ? new String[]{"❓ " + fmt(st.questionsCount, true), "❗ " + fmt(st.exclamationsCount, true),
                                  "😂 " + fmt(st.laughsCount, true), "🌙 " + fmt(st.nightMessages, true)}
                   : new String[]{"❓ " + fmt(st.questionsCount, false), "❗ " + fmt(st.exclamationsCount, false),
                                  "😂 " + fmt(st.laughsCount, false), "🌙 " + fmt(st.nightMessages, false)}
            ));
        }

        // 6. Interactive Extra Curiosities Deck (rotating bite-sized comparisons!)
        final int smsCount = Math.max(1, (int) Math.ceil(chars / 70.0));
        deck.add(new MiniCuriosity(
            "📱",
            ru ? "ЭПОХА КНОПОЧНЫХ ТЕЛЕФОНОВ" : "RETRO SMS ERA",
            (ru ? "Это было бы " : "That would be ") + fmt(smsCount, ru) + " SMS",
            ru ? ("В 2005 году одно кириллическое SMS вмещало всего 70 символов. Твоя переписка за год превратилась бы в "
                + fmt(smsCount, true) + " отдельных эсэмэсок!")
                : ("At 70 Unicode characters per classic SMS, your messages this year would have split into "
                + fmt(smsCount, false) + " separate texts!")
        ));

        final double floppies = (chars * 2.0) / (1_474_560.0);
        deck.add(new MiniCuriosity(
            "💾",
            ru ? "ВИНТАЖНЫЙ НОСИТЕЛЬ" : "FLOPPY DISK ARCHIVE",
            formatDec(Math.max(0.05, floppies), 2, ru) + (ru ? " дискеты 3,5″" : "× 3.5″ Floppy Disks"),
            ru ? ("Чистый UTF-8 текст твоих сообщений весит около " + fmt(Math.max(1, Math.round((chars * 2.0) / 1024.0)), true)
                + " КБ — целая капсула времени на классических дискетах по 1,44 МБ.")
                : ("Pure UTF-8 text from your messages weighs ~" + fmt(Math.max(1, Math.round((chars * 2.0) / 1024.0)), false)
                + " KB on classic 1.44 MB floppies.")
        ));

        final double morseHours = Math.max(0.2, words / (18.0 * 60.0));
        deck.add(new MiniCuriosity(
            "📡",
            ru ? "ТЕЛЕГРАФ XIX ВЕКА" : "MORSE TELEGRAPH",
            formatDec(morseHours, 1, ru) + (ru ? " ч азбукой Морзе" : " hrs in Morse Code"),
            ru ? ("Опытный телеграфист со скоростью 18 слов в минуту отстукивал бы твои сообщения за год без перерыва "
                + formatDec(morseHours, 1, true) + " часа подряд (·−·· −−− ·−··)")
                : ("A skilled telegraph operator at 18 wpm would spend " + formatDec(morseHours, 1, false)
                + " straight hours tapping out your year in Morse code.")
        ));

        if (st.longestMsgChars >= 60) {
            final int avgChars = Math.max(1, Math.round((float) chars / Math.max(1, st.sentMessages)));
            final int mult = Math.max(2, Math.round((float) st.longestMsgChars / avgChars));
            deck.add(new MiniCuriosity(
                "📜",
                ru ? "ГЛАВНЫЙ МОНОЛОГ" : "BIGGEST MONOLOGUE",
                fmt(st.longestMsgChars, ru) + (ru ? " симв. в одном сообщении" : " chars in one message"),
                ru ? ("Твоё самое длинное сообщение года оказалось в " + mult
                    + " раз длиннее твоей обычной реплики (" + avgChars + " симв. в среднем).")
                    : ("Your single longest text was " + mult + "× longer than your average message (" + avgChars + " chars).")
            ));
        }

        if (st.stickersCount >= 5) {
            final int packs = Math.max(1, Math.round(st.stickersCount / 24f));
            deck.add(new MiniCuriosity(
                "🎨",
                ru ? "ГАЛЕРЕЯ СТИКЕРОВ" : "STICKER GALLERY",
                fmt(st.stickersCount, ru) + " " + (ru ? pluralRu(st.stickersCount, "стикер", "стикера", "стикеров") : "stickers"),
                ru ? ("За год ты отправил(а) столько стикеров, что ими можно было бы целиком заклеить "
                    + packs + " " + pluralRu(packs, "ноутбук", "ноутбука", "ноутбуков") + " крышка к крышке ✨")
                    : ("Enough stickers sent this year to cover " + packs + " laptop lids edge to edge ✨")
            ));
        }

        if (st.activeDays >= 5) {
            final int calPct = Math.min(100, Math.round(st.activeDays * 100f / 365f));
            deck.add(new MiniCuriosity(
                "📅",
                ru ? "КАЛЕНДАРНЫЙ СЛЕД" : "CALENDAR FOOTPRINT",
                calPct + (ru ? "% дней года на связи" : "% of the year online"),
                ru ? ("Ты выходил(а) на связь " + fmt(st.activeDays, true) + " "
                    + pluralRu(st.activeDays, "день", "дня", "дней") + ", а лучшая непрерывная серия составила "
                    + formatDays(st.longestStreak, true) + " 🔥")
                    : ("Active on " + fmt(st.activeDays, false) + " days with an unbroken streak of "
                    + formatDays(st.longestStreak, false) + " 🔥")
            ));
        }

        return new FunFactsBundle(cards, deck);
    }

    // ---- Data-Grounded Personal Predictions Builder (kept for compatibility) ------------------

    private static String firstTokenName(String fullName) {
        if (fullName == null) return "";
        final String clean = fullName.trim();
        final int sp = clean.indexOf(' ');
        return sp > 1 ? clean.substring(0, sp) : clean;
    }

    public static ForecastBundle buildForecast(SnapshotInput st) {
        final boolean ru = st == null || st.ru;
        final int baseYear = (st != null && st.year > 0) ? st.year : Calendar.getInstance().get(Calendar.YEAR);
        final int nextYear = baseYear + 1;

        final List<GroundedForecast> grounded = new ArrayList<>();
        if (st != null && st.sentMessages > 0) {
            if (st.music != null && st.music.hasAnyMusic()) {
                String primaryBand = "";
                String secondaryBand = "";
                if (!st.music.topArtists.isEmpty()) {
                    primaryBand = st.music.topArtists.get(0).artist;
                    if (st.music.topArtists.size() >= 2) {
                        secondaryBand = st.music.topArtists.get(1).artist;
                    }
                }
                if (!st.music.mentionedArtists.isEmpty()) {
                    for (IosgramWrappedMusic.MentionedArtist ma : st.music.mentionedArtists) {
                        if (primaryBand.isEmpty()) {
                            primaryBand = ma.artist;
                        } else if (secondaryBand.isEmpty() && !ma.artist.equalsIgnoreCase(primaryBand)) {
                            secondaryBand = ma.artist;
                            break;
                        }
                    }
                }
                final String topGenre = !st.music.topGenres.isEmpty() ? st.music.topGenres.get(0).genre : "";
                if (!primaryBand.isEmpty()) {
                    final String pairText = !secondaryBand.isEmpty()
                        ? (primaryBand + (ru ? " и " : " and ") + secondaryBand)
                        : primaryBand;
                    final String genreTailRu = !topGenre.isEmpty()
                        ? (" рядом с привычным жанром «" + topGenre.toLowerCase(Locale.ROOT) + "»")
                        : "";
                    final String genreTailEn = !topGenre.isEmpty()
                        ? (" alongside " + topGenre.toLowerCase(Locale.ROOT))
                        : "";
                    final boolean sharesInChats = st.music.chatAudioSentCount >= 3;
                    final String predRu = sharesInChats
                        ? (pairText + " точно переедут с тобой в " + nextYear + " год, а в личные чаты ты продолжишь скидывать треки вместо длинных объяснений настроения.")
                        : (pairText + " останутся основой твоего звука в " + nextYear + " году, но" + genreTailRu + " в профиле появится пара неожиданных находок.");
                    final String predEn = sharesInChats
                        ? (pairText + " will stay in heavy rotation in " + nextYear + ", and you'll keep dropping tracks in chats instead of explaining your mood.")
                        : (pairText + " will anchor your " + nextYear + " rotation, with a few unexpected finds" + genreTailEn + " landing on your profile.");
                    final StringBuilder why = new StringBuilder();
                    if (!topGenre.isEmpty()) {
                        why.append(topGenre);
                    }
                    if (!st.music.mentionedArtists.isEmpty()) {
                        if (why.length() > 0) why.append("  —  ");
                        final IosgramWrappedMusic.MentionedArtist ma = st.music.mentionedArtists.get(0);
                        why.append(ma.artist).append(": ").append(ma.countLabel(ru));
                    } else if (st.music.profileTracksCount + st.music.likedTracksCount > 0) {
                        if (why.length() > 0) why.append("  —  ");
                        final int favTotal = st.music.profileTracksCount + st.music.likedTracksCount;
                        why.append(ru ? (favTotal + " треков в профиле и Любимых") : (favTotal + " profile & liked tracks"));
                    }
                    grounded.add(new GroundedForecast(
                        "🎵",
                        ru ? "Твой саундтрек на " + nextYear : "Your " + nextYear + " Soundtrack",
                        ru ? predRu : predEn,
                        why.toString()
                    ));
                }
            }

            final int nightPct = Math.round(st.nightMessages * 100f / Math.max(1, st.sentMessages));
            final String peakClock = String.format(Locale.US, "%02d:00", ((st.peakHour % 24) + 24) % 24);
            final int nextStreakGoal = Math.max(14, st.longestStreak + Math.max(5, st.longestStreak / 5));
            final boolean isNightOwl = nightPct >= 16 || st.peakHour >= 23 || st.peakHour <= 4;
            if (isNightOwl) {
                grounded.add(new GroundedForecast(
                    "🌙",
                    ru ? ("Ночной прайм около " + peakClock) : ("Late-Night Prime Around " + peakClock),
                    ru ? ("Самые откровенные диалоги в " + nextYear + " году снова начнутся ближе к " + peakClock
                        + ", а твоя рекордная серия общения имеет все шансы дорасти до " + formatDays(nextStreakGoal, true) + " подряд.")
                        : ("Your longest conversations in " + nextYear + " will keep sparking around " + peakClock
                        + ", pushing your daily streak toward " + formatDays(nextStreakGoal, false) + "."),
                    ru ? (nightPct + "% всех сообщений ушли после полуночи, текущий рекорд серии — " + formatDays(st.longestStreak, true))
                        : (nightPct + "% of messages sent after midnight, current streak record: " + formatDays(st.longestStreak, false))
                ));
            } else {
                final String wd = weekdayName(st.peakWeekday, ru).toLowerCase(Locale.ROOT);
                grounded.add(new GroundedForecast(
                    "🕰️",
                    ru ? ("Пик связи в " + peakClock) : ("Peak Window at " + peakClock),
                    ru ? ("В " + nextYear + " году самым живым временем в чатах останется час около " + peakClock
                        + " (особенно в " + wd + "), а непрерывная серия легко возьмёт планку в " + formatDays(nextStreakGoal, true) + ".")
                        : ("Around " + peakClock + " will remain your liveliest hour in " + nextYear
                        + ", with your streak set to pass " + formatDays(nextStreakGoal, false) + "."),
                    ru ? ("Активных дней за год: " + fmt(st.activeDays, true) + ", лучшая серия — " + formatDays(st.longestStreak, true))
                        : (fmt(st.activeDays, false) + " active days this year, longest streak: " + formatDays(st.longestStreak, false))
                ));
            }

            final int avgPerActive = st.activeDays > 0 ? Math.max(1, Math.round((float) st.sentMessages / st.activeDays)) : st.sentMessages;
            if (!st.topPeople.isEmpty() && !st.topPeople.get(0).name.isEmpty()) {
                final NamedCount p1 = st.topPeople.get(0);
                final String name1 = firstTokenName(p1.name);
                final boolean grewH2 = st.h1Messages >= 10 && st.h2Messages > st.h1Messages * 1.12f;
                final boolean calmerH2 = st.h1Messages >= 10 && st.h2Messages < st.h1Messages * 0.85f;
                final String predRu;
                if (grewH2) {
                    predRu = "Переписка с " + name1 + " останется главной линией и в " + nextYear
                        + " году: ко второй половине года твой общий темп вырос, держась около "
                        + fmt(avgPerActive, true) + " " + pluralMsg(avgPerActive, true) + " в активный день.";
                } else if (calmerH2) {
                    predRu = "В " + nextYear + " году случайных чатов станет ещё меньше, зато диалог с " + name1
                        + " сохранит плотность — к осени и зиме твой круг общения заметно сфокусировался.";
                } else {
                    predRu = name1 + " с большой вероятностью снова окажется на первой строчке твоих личных чатов в " + nextYear
                        + " году при твоём привычном темпе около " + fmt(avgPerActive, true) + " " + pluralMsg(avgPerActive, true) + " в день.";
                }
                final String predEn = "Your thread with " + name1 + " is set to stay your #1 anchor in " + nextYear
                    + ", holding steady around " + fmt(avgPerActive, false) + " messages per active day.";
                grounded.add(new GroundedForecast(
                    "💬",
                    ru ? "Главный диалог года" : "Core Conversation",
                    ru ? predRu : predEn,
                    p1.name + ": " + fmt(p1.count, ru) + " " + pluralMsg(p1.count, ru)
                ));
            }

            final int voiceMin = Math.round(st.voiceSeconds / 60f);
            final int totalVoiceAndRound = st.voiceCount + st.roundCount;
            if (voiceMin >= 15 && totalVoiceAndRound >= 20) {
                grounded.add(new GroundedForecast(
                    "🎙️",
                    ru ? "Голосовые вместо простыней текста" : "Voice Notes Over Long Texts",
                    ru ? ("В " + nextYear + " году фраза «запишу буквально на минуту» снова превратится в мини-подкаст — за этот год у тебя уже набежало "
                        + fmt(voiceMin, true) + " мин живого голоса и кружков.")
                        : ("In " + nextYear + ", \"quick 30-second voice note\" will still turn into a mini-podcast — building on "
                        + fmt(voiceMin, false) + " minutes recorded this year."),
                    ru ? (fmt(st.voiceCount, true) + " голосовых и " + fmt(st.roundCount, true) + " видеокружков за " + baseYear + " год")
                        : (fmt(st.voiceCount, false) + " voice notes and " + fmt(st.roundCount, false) + " video notes in " + baseYear)
                ));
            } else if (st.interests != null && st.interests.hasMeaningfulTopics()) {
                final IosgramWrappedTopics.TopicSummary ts = !st.interests.risingTopics.isEmpty()
                    ? st.interests.risingTopics.get(0)
                    : st.interests.topTopics.get(0);
                final boolean isRising = !st.interests.risingTopics.isEmpty();
                grounded.add(new GroundedForecast(
                    ts.def.icon,
                    ru ? ("Тема на подъёме: " + ts.def.titleRu) : ("Focus Ahead: " + ts.def.titleEn),
                    isRising
                        ? (ru ? ("Обсуждения вокруг темы «" + ts.def.titleRu + "» заметно разогнались ко второй половине года (+"
                            + ts.h2GrowthPercent() + "%) и зададут тон первым месяцам " + nextYear + "-го.")
                            : ("\"" + ts.def.titleEn + "\" surged +" + ts.h2GrowthPercent() + "% in the second half of the year and will carry into early " + nextYear + "."))
                        : (ru ? ("«" + ts.def.titleRu + "» проходила через твои чаты " + ts.activeMonths
                            + " мес. из 12 и точно останется среди главных тем в " + nextYear + " году.")
                            : ("\"" + ts.def.titleEn + "\" spanned " + ts.activeMonths + " months of your year and will stay central in " + nextYear + ".")),
                    ru ? ("Доля в темах года: " + ts.sharePercent + "%") : ("Topic share: " + ts.sharePercent + "%")
                ));
            }
        }

        final String badge = ru ? ("На " + nextYear + " год") : ("For " + nextYear);
        final String favEm = (st != null && !st.topEmoji.isEmpty()) ? st.topEmoji.get(0).name : "";
        final List<NamedCount> personalWords = st != null ? filterPersonalWords(st.topWords) : Collections.<NamedCount>emptyList();
        final String favWord = !personalWords.isEmpty() ? personalWords.get(0).name : "";
        final boolean hasPeakMonth = st != null && st.peakMonth >= 0 && st.peakMonth < 12
            && st.byMonth[st.peakMonth] > 0;
        final String peakMonthStr = hasPeakMonth ? monthName(st.peakMonth, ru) : "";
        final int maxChars = st != null ? Math.max(0, st.longestMsgChars) : 0;

        final List<PlayfulFortune> playful = new ArrayList<>();
        if (hasPeakMonth) {
            playful.add(new PlayfulFortune(
                badge,
                ru ? ("Месяц, который переплюнет " + peakMonthStr.toLowerCase(Locale.ROOT)) : ("Topping " + peakMonthStr),
                ru ? ("В этом году твоим самым громким месяцем стал " + peakMonthStr.toLowerCase(Locale.ROOT)
                    + ", но в " + nextYear + "-м самый насыщенный месяц случится раньше — и по очень хорошему поводу" + (favEm.isEmpty() ? "." : (" " + favEm)))
                    : (peakMonthStr + " was your busiest month this year, and " + nextYear + " is lined up to beat that record for a great reason.")
            ));
        }
        if (!favWord.isEmpty()) {
            playful.add(new PlayfulFortune(
                badge,
                ru ? ("Слово года «" + favWord + "» уступит место новому") : ("A New Catchphrase Beyond \"" + favWord + "\""),
                ru ? ("Слово «" + favWord + "» звучало у тебя чаще остальных в " + baseYear
                    + "-м, а весной " + nextYear + " года в компании приживётся новая локальная фраза, с которой все будут смеяться.")
                    : ("\"" + favWord + "\" topped your vocabulary in " + baseYear + ", making room for a new inside joke this spring.")
            ));
        }
        if (maxChars >= 16) {
            playful.add(new PlayfulFortune(
                badge,
                ru ? "Рекорд длинного сообщения" : "Long-Message Record",
                ru ? ("Твой рекорд этого года — " + fmt(maxChars, true)
                    + " символов в одном сообщении. В " + nextYear + "-м такой лонгрид понадобится только чтобы рассказать про лучшую поездку или концерт года.")
                    : ("Your longest single message hit " + fmt(maxChars, false) + " characters — in " + nextYear + ", you'll save that length for recapping the best trip or concert of the year.")
            ));
        }

        return new ForecastBundle(nextYear, grounded, playful);
    }

    // ---- Formatting & Tight Distractor Helpers ------------------------------------------------

    public static List<NamedCount> buildMediaRanking(SnapshotInput st, boolean ru) {
        final List<NamedCount> list = new ArrayList<>();
        if (st.photosCount > 0) list.add(new NamedCount(ru ? "Фотографии" : "Photos", st.photosCount));
        if (st.stickersCount > 0) list.add(new NamedCount(ru ? "Стикеры" : "Stickers", st.stickersCount));
        if (st.voiceCount > 0) list.add(new NamedCount(ru ? "Голосовые сообщения" : "Voice messages", st.voiceCount));
        if (st.videosCount > 0) list.add(new NamedCount(ru ? "Видео" : "Videos", st.videosCount));
        if (st.roundCount > 0) list.add(new NamedCount(ru ? "Видеокружки" : "Video notes", st.roundCount));
        if (st.gifsCount > 0) list.add(new NamedCount(ru ? "GIF-анимации" : "GIF animations", st.gifsCount));
        if (st.musicCount > 0) list.add(new NamedCount(ru ? "Аудио и музыка" : "Music files", st.musicCount));
        if (st.filesCount > 0) list.add(new NamedCount(ru ? "Файлы и документы" : "Files & docs", st.filesCount));
        Collections.sort(list, (a, b) -> Integer.compare(b.count, a.count));
        return list;
    }

    private static List<String> collectChatNameDecoys(String answer, SnapshotInput st, boolean ru) {
        final List<String> out = new ArrayList<>();
        for (NamedCount p : st.topPeople) {
            if (!p.name.equalsIgnoreCase(answer)) out.add(p.name);
        }
        for (NamedCount g : st.topGroups) {
            if (!g.name.equalsIgnoreCase(answer)) out.add(g.name);
        }
        out.add(ru ? "Избранное" : "Saved Messages");
        out.add(ru ? "Дружеский чат" : "Friends Chat");
        out.add(ru ? "Рабочий диалог" : "Work Thread");
        return out;
    }

    private static List<Integer> buildTightCountCandidates(int n) {
        final LinkedHashSet<Integer> cands = new LinkedHashSet<>();
        final int step1 = Math.max(2, Math.round(n * 0.21f));
        final int step2 = Math.max(4, Math.round(n * 0.37f));
        final int[] raw = {
            Math.max(1, n - step1),
            n + step1 + 1,
            n + step2 + 2,
            Math.max(1, n - step2)
        };
        for (int c : raw) {
            if (c > 0 && c != n) cands.add(c);
        }
        int bump = 2;
        while (cands.size() < 3) {
            if (n + bump != n) cands.add(n + bump);
            bump += 3;
        }
        return new ArrayList<>(cands);
    }

    private static List<String> buildTightPercentDecoys(int pct) {
        final List<String> out = new ArrayList<>();
        final int[] offsets = {-8, 9, 17, -14, 6, -5, 13};
        for (int off : offsets) {
            final int cand = pct + off;
            if (cand >= 1 && cand <= 98 && cand != pct) {
                out.add(cand + "%");
            }
        }
        return out;
    }

    private static List<String> buildNumericDayDecoys(int n, boolean ru) {
        final List<String> out = new ArrayList<>();
        for (int c : buildTightCountCandidates(n)) {
            out.add(formatDays(c, ru));
        }
        return out;
    }

    public static String formatDec(double val, int decimals, boolean ru) {
        final DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.US);
        sym.setDecimalSeparator(ru ? ',' : '.');
        final StringBuilder pat = new StringBuilder("0");
        if (decimals > 0) {
            pat.append('.');
            for (int i = 0; i < decimals; i++) pat.append('0');
        }
        return new DecimalFormat(pat.toString(), sym).format(val);
    }

    public static String hourSlot(int h) {
        final int hh = ((h % 24) + 24) % 24;
        return String.format(Locale.US, "%02d:00 – %02d:00", hh, (hh + 1) % 24);
    }

    public static String monthName(int m0to11, boolean ru) {
        final String[] ruNames = {
            "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
            "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
        };
        final String[] enNames = {
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        };
        final int idx = Math.max(0, Math.min(11, m0to11));
        return ru ? ruNames[idx] : enNames[idx];
    }

    public static String weekdayName(int wd0Mon, boolean ru) {
        final String[] ruNames = {"Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье"};
        final String[] enNames = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        final int idx = Math.max(0, Math.min(6, wd0Mon));
        return ru ? ruNames[idx] : enNames[idx];
    }

    public static String formatDays(int n, boolean ru) {
        if (!ru) return n + (n == 1 ? " day" : " days");
        return fmt(n, true) + " " + pluralRu(n, "день", "дня", "дней");
    }

    public static String pluralMsg(int n, boolean ru) {
        if (!ru) return n == 1 ? "message" : "messages";
        return pluralRu(n, "сообщение", "сообщения", "сообщений");
    }

    public static String pluralRu(int n, String one, String few, String many) {
        final int a = Math.abs(n) % 100;
        final int b = a % 10;
        if (a > 10 && a < 20) return many;
        if (b == 1) return one;
        if (b >= 2 && b <= 4) return few;
        return many;
    }

    private static String fmt(long v, boolean ru) {
        return NumberFormat.getIntegerInstance(ru ? new Locale("ru") : Locale.US).format(v);
    }

    private static String stripVs(String s) {
        if (s == null) return "";
        return s.replace("\uFE0F", "").replace("\uFE0E", "");
    }

    private static String truncateOption(String s, int max) {
        if (s == null) return "";
        final String t = s.trim();
        if (t.length() <= max) return t;
        return t.substring(0, max - 1).trim() + "…";
    }
}
