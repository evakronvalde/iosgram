package org.telegram.ui.iosgram;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Pure analytical engine for iOSgram Year in Review:
 * <ul>
 *   <li><b>Architectural Fact Partitioning ({@link FactKey}):</b> strictly separates facts shown on
 *       Overview Steps 1–5 from secret facts reserved for Step 6 (Quiz), guaranteeing zero direct
 *       answer spoilers prior to completing or skipping the quiz.</li>
 *   <li><b>Multi-Attempt Personal Quiz ({@link QuizSession}):</b> 10–15 data-backed questions,
 *       2 attempts per question, explicit source labels, instant feedback, score &amp; percentage,
 *       skip, and full replay.</li>
 *   <li><b>Dual-Layer Next-Year Forecast ({@link ForecastBundle}):</b> separates data-grounded
 *       analytical projections (with explicit rationale) from clearly labeled playful New Year cards.</li>
 * </ul>
 */
public final class IosgramWrappedEngine {

    private IosgramWrappedEngine() {
    }

    public static final int MIN_TARGET_QUIZ_QUESTIONS = 10;
    public static final int MAX_QUIZ_QUESTIONS = 15;
    public static final int MAX_ATTEMPTS_PER_QUESTION = 2;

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
        FAV_OR_OWN_CHANNEL
    }

    public enum AttemptOutcome {
        IGNORED,
        CORRECT_FIRST_TRY,
        CORRECT_SECOND_TRY,
        RETRY_AVAILABLE,
        EXHAUSTED_REVEALED
    }

    /** Normalized pure-Java input snapshot so the engine is 100% deterministic & unit-testable. */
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
        public final List<NamedCount> topCompat = new ArrayList<>(); // count = compat score %
        public final List<NamedCount> ownChannels = new ArrayList<>(); // count = views or posts
        public final List<NamedCount> favChannels = new ArrayList<>(); // count = activity score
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

        /** True once the user either completes the quiz or explicitly skips it. */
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

        /** Weighted precision score: 100% for 1st-try answers, 60% for 2nd-try answers. */
        public int getPrecisionPercent() {
            if (questions.isEmpty()) return 0;
            final float pts = getFirstTryCorrectCount() * 1.0f + getSecondTryCorrectCount() * 0.6f;
            return Math.round((pts * 100f) / questions.size());
        }

        public String rankTitle(boolean ru) {
            final int pct = getSolvedPercent();
            final int firstPct = questions.isEmpty() ? 0 : Math.round(getFirstTryCorrectCount() * 100f / questions.size());
            if (firstPct >= 90) {
                return ru ? "Почти стопроцентное попадание с первой попытки" : "Nearly flawless on the first try";
            } else if (pct >= 80) {
                return ru ? "Ты отлично помнишь детали своего года" : "You remember your year remarkably well";
            } else if (pct >= 55) {
                return ru ? "Хорошая память на главные моменты" : "Solid memory for the key moments";
            } else {
                return ru ? "Многие цифры этого года оказались сюрпризом" : "Plenty of this year's numbers were a surprise";
            }
        }
    }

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

    // ---- Quiz Generation (10–15 diverse personal questions, zero fabrication) -----------------

    public static List<QuizItem> generateQuizQuestions(SnapshotInput st, long seed) {
        final List<QuizItem> out = new ArrayList<>();
        if (st == null || (st.sentMessages < 5 && st.ownChannels.isEmpty())) {
            return out;
        }
        final boolean ru = st.ru;
        final Random rnd = new Random(seed);

        // 1. Top person (#1 private chat)
        if (st.topPeople.size() >= 2 && !st.topPeople.get(0).name.isEmpty()) {
            final NamedCount top = st.topPeople.get(0);
            final List<String> pool = new ArrayList<>();
            for (int i = 1; i < st.topPeople.size(); i++) pool.add(st.topPeople.get(i).name);
            pool.addAll(Arrays.asList(
                ru ? "Избранное" : "Saved Messages",
                ru ? "Коллега по проекту" : "Project Teammate",
                ru ? "Семейный контакт" : "Family Contact"
            ));
            final QuizItem q = makeChoiceQuestion(
                FactKey.TOP_PERSON_1,
                ru ? "БЛИЗКИЙ КРУГ" : "CLOSE CIRCLE",
                ru ? "Кому ты отправил(а) больше всего личных сообщений за год?"
                    : "Who received the most direct messages from you this year?",
                top.name, pool, rnd,
                top.name + " — " + fmt(top.count, ru) + " " + pluralMsg(top.count, ru) + ".",
                ru ? "Источник: отправленные сообщения в личных чатах" : "Source: your sent messages in direct chats"
            );
            if (q != null) out.add(q);
        }

        // 2. Peak hour of day
        if (st.sentMessages >= 5 && st.byHour[st.peakHour] > 0) {
            final String ans = hourSlot(st.peakHour);
            final List<String> decoys = new ArrayList<>();
            for (int off : new int[]{5, 9, 14, 19, 3}) {
                decoys.add(hourSlot((st.peakHour + off) % 24));
            }
            final QuizItem q = makeChoiceQuestion(
                FactKey.PEAK_HOUR,
                ru ? "РИТМ СУТОК" : "DAILY RHYTHM",
                ru ? "В какой час суток твои сообщения летели активнее всего?"
                    : "Which single hour of the day was your absolute peak for texting?",
                ans, decoys, rnd,
                (ru ? "Именно в интервале " : "Between ") + ans
                    + (ru ? " ты отправил(а) рекордные " : " you sent a peak of ")
                    + fmt(st.byHour[st.peakHour], ru) + " " + pluralMsg(st.byHour[st.peakHour], ru) + ".",
                ru ? "Источник: почасовое распределение отправленных сообщений" : "Source: hourly timestamp distribution"
            );
            if (q != null) out.add(q);
        }

        // 3. Peak month
        if (st.byMonth[st.peakMonth] > 0) {
            final String ans = monthName(st.peakMonth, ru);
            final List<String> decoys = new ArrayList<>();
            for (int off : new int[]{3, 6, 9, 2, 7}) {
                decoys.add(monthName((st.peakMonth + off) % 12, ru));
            }
            final QuizItem q = makeChoiceQuestion(
                FactKey.PEAK_MONTH,
                ru ? "КАЛЕНДАРЬ ГОДА" : "CALENDAR",
                ru ? "Какой месяц стал для тебя самым разговорчивым в этом году?"
                    : "Which month turned out to be your most talkative of the year?",
                ans, decoys, rnd,
                ans + " — " + fmt(st.byMonth[st.peakMonth], ru) + " " + pluralMsg(st.byMonth[st.peakMonth], ru) + ".",
                ru ? "Источник: помесячная статистика твоих сообщений" : "Source: monthly message totals"
            );
            if (q != null) out.add(q);
        }

        // 4. Peak weekday
        if (st.byWeekday[st.peakWeekday] > 0) {
            final String ans = weekdayName(st.peakWeekday, ru);
            final List<String> decoys = new ArrayList<>();
            for (int off : new int[]{2, 4, 5, 1, 3}) {
                decoys.add(weekdayName((st.peakWeekday + off) % 7, ru));
            }
            final QuizItem q = makeChoiceQuestion(
                FactKey.PEAK_WEEKDAY,
                ru ? "ДЕНЬ НЕДЕЛИ" : "WEEKDAY",
                ru ? "В какой день недели ты стабильно писал(а) больше всего?"
                    : "Which day of the week consistently saw the most messages from you?",
                ans, decoys, rnd,
                ans + " — " + fmt(st.byWeekday[st.peakWeekday], ru) + " " + pluralMsg(st.byWeekday[st.peakWeekday], ru) + ".",
                ru ? "Источник: активность по дням недели" : "Source: weekday message aggregation"
            );
            if (q != null) out.add(q);
        }

        // 5. Longest daily streak
        if (st.longestStreak >= 2) {
            final int n = st.longestStreak;
            final String ans = formatDays(n, ru);
            final List<String> decoys = buildNumericDayDecoys(n, ru);
            final QuizItem q = makeChoiceQuestion(
                FactKey.LONGEST_STREAK,
                ru ? "СЕРИЯ ДНЕЙ" : "STREAK",
                ru ? "Сколько дней подряд продержалась твоя самая длинная серия общения без перерыва?"
                    : "How many consecutive days did your longest active streak last?",
                ans, decoys, rnd,
                (ru ? "Твой непрерывный марафон длился " : "Your unbroken streak lasted ") + ans + ".",
                ru ? "Источник: ежедневный календарь активности" : "Source: daily activity calendar"
            );
            if (q != null) out.add(q);
        }

        // 6. Busiest single-day record count
        if (st.busiestDayCount >= 4) {
            final int n = st.busiestDayCount;
            final String ans = fmt(n, ru) + " " + pluralMsg(n, ru);
            final List<String> decoys = new ArrayList<>();
            final int[] mults = {Math.max(1, Math.round(n * 0.45f)), Math.round(n * 1.55f) + 3, Math.round(n * 2.25f) + 7, Math.max(2, n - Math.max(3, n / 3))};
            for (int cand : mults) {
                if (cand != n && cand > 0) {
                    decoys.add(fmt(cand, ru) + " " + pluralMsg(cand, ru));
                }
            }
            final String dayInfo = !st.busiestDayKey.isEmpty() ? (" (" + st.busiestDayKey + ")") : "";
            final QuizItem q = makeChoiceQuestion(
                FactKey.BUSIEST_DAY_COUNT,
                ru ? "СУТОЧНЫЙ РЕКОРД" : "DAILY RECORD",
                ru ? "Сколько сообщений ты отправил(а) в свой самый насыщенный день года?"
                    : "How many messages did you send on your single busiest day of the year?",
                ans, decoys, rnd,
                (ru ? "В рекордный день" : "On your peak day") + dayInfo + " — " + ans + ".",
                ru ? "Источник: максимум суточной активности" : "Source: peak daily message count"
            );
            if (q != null) out.add(q);
        }

        // 7. Top emoji #1
        if (!st.topEmoji.isEmpty() && st.topEmoji.get(0).count >= 2) {
            final NamedCount topEm = st.topEmoji.get(0);
            final List<String> decoys = new ArrayList<>();
            final LinkedHashSet<String> seenBase = new LinkedHashSet<>();
            seenBase.add(stripVs(topEm.name));
            for (int i = 1; i < st.topEmoji.size(); i++) {
                final String cand = st.topEmoji.get(i).name;
                if (seenBase.add(stripVs(cand))) decoys.add(cand);
            }
            for (String fallback : new String[]{"✨", "🔥", "❤️", "😂", "🎄", "👍", "😭"}) {
                if (seenBase.add(stripVs(fallback))) decoys.add(fallback);
            }
            final QuizItem q = makeChoiceQuestion(
                FactKey.TOP_EMOJI_1,
                ru ? "ЭМОЦИЯ #1" : "TOP EMOJI",
                ru ? "Какой эмодзи занял 1-е место в твоих текстах за год?"
                    : "Which emoji took the #1 spot in your messages this year?",
                topEm.name, decoys, rnd,
                topEm.name + (ru ? " появился в твоих сообщениях " : " appeared ")
                    + fmt(topEm.count, ru) + (ru ? " раз(а)." : " times."),
                ru ? "Источник: эмодзи в твоих отправленных сообщениях" : "Source: emoji scanner on sent texts"
            );
            if (q != null) out.add(q);
        }

        // 8. Signature word #1
        if (st.topWords.size() >= 4) {
            final NamedCount topW = st.topWords.get(0);
            final List<String> decoys = new ArrayList<>();
            for (int idx : new int[]{2, 4, 6, 3, 5, 1}) {
                if (idx < st.topWords.size()) {
                    decoys.add(st.topWords.get(idx).name);
                }
            }
            final QuizItem q = makeChoiceQuestion(
                FactKey.TOP_WORD_1,
                ru ? "СЛОВАРЬ ГОДА" : "VOCABULARY",
                ru ? "Какое из твоих характерных слов встречалось в переписках чаще остальных?"
                    : "Which of these signature words did you write most frequently?",
                topW.name, decoys, rnd,
                "«" + topW.name + "» — " + fmt(topW.count, ru) + (ru ? " употреблений за год." : " occurrences this year."),
                ru ? "Источник: частотный анализ твоих текстов (без стоп-слов)" : "Source: word frequency in your sent texts"
            );
            if (q != null) out.add(q);
        }

        // 9. Dominant non-text media format
        {
            final List<NamedCount> mediaList = buildMediaRanking(st, ru);
            if (!mediaList.isEmpty() && mediaList.get(0).count >= 2) {
                final NamedCount topM = mediaList.get(0);
                final List<String> decoys = new ArrayList<>();
                for (int i = 1; i < mediaList.size(); i++) decoys.add(mediaList.get(i).name);
                decoys.addAll(Arrays.asList(
                    ru ? "Голосовые сообщения" : "Voice messages",
                    ru ? "Видеокружки" : "Video notes",
                    ru ? "GIF-анимации" : "GIF animations",
                    ru ? "Фотографии" : "Photos",
                    ru ? "Стикеры" : "Stickers"
                ));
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
                    // For rising question, avoid picking another rising topic as decoy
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
                ? (ru ? "Какая тема заметнее всего выросла в твоих сообщениях ко второй половине года?"
                    : "Which interest topic grew the most in your messages during the second half of the year?")
                : (ru ? "Какая тематическая сфера чаще всего звучала в твоих обсуждениях?"
                    : "Which interest topic appeared most often in your discussions?");
            final String expl = askRising
                ? (ans + (ru ? ": рост +" : ": +") + targetTopic.h2GrowthPercent()
                    + (ru ? "% во II полугодии (" : "% in H2 (") + fmt(targetTopic.totalCount, ru) + (ru ? " упом.)." : " mentions)."))
                : (ans + " — " + fmt(targetTopic.totalCount, ru) + (ru ? " тематических совпадений (" : " mentions (")
                    + targetTopic.sharePercent + "%).");
            final QuizItem q = makeChoiceQuestion(
                FactKey.RISING_OR_TOP_TOPIC,
                ru ? "ИНТЕРЕСЫ ГОДА" : "INTERESTS",
                prompt, ans, decoys, rnd, expl,
                ru ? "Источник: семантический анализ тем твоих сообщений" : "Source: semantic topic analysis of your messages"
            );
            if (q != null) out.add(q);
        }

        // 11. Music highlight question (only when genuine music data exists!)
        if (st.music != null && st.music.hasAnyMusic() && !st.music.topTracks.isEmpty()) {
            final IosgramWrappedMusic.TrackRank topTr = st.music.topTracks.get(0);
            final String ans = truncateOption(topTr.displayLine(), 44);
            final List<String> decoys = new ArrayList<>();
            for (int i = 1; i < st.music.topTracks.size(); i++) {
                decoys.add(truncateOption(st.music.topTracks.get(i).displayLine(), 44));
            }
            if (decoys.size() >= 2) {
                final String srcName = IosgramWrappedMusic.sourceBadge(topTr.primarySource, ru);
                final QuizItem q = makeChoiceQuestion(
                    FactKey.TOP_MUSIC_ITEM,
                    ru ? "МУЗЫКА ГОДА" : "YEAR IN MUSIC",
                    ru ? "Какой трек возглавил твой персональный музыкальный рейтинг?"
                        : "Which track topped your personal music ranking?",
                    ans, decoys, rnd,
                    ans + " (" + topTr.metricSubtitle(ru) + ").",
                    (ru ? "Источник: " : "Source: ") + srcName
                );
                if (q != null) out.add(q);
            }
        }

        // 12. Top group chat
        if (st.topGroups.size() >= 2 && !st.topGroups.get(0).name.isEmpty()) {
            final NamedCount topG = st.topGroups.get(0);
            final List<String> decoys = new ArrayList<>();
            for (int i = 1; i < st.topGroups.size(); i++) decoys.add(st.topGroups.get(i).name);
            decoys.addAll(Arrays.asList(
                ru ? "Рабочий общий чат" : "General Work Group",
                ru ? "Обсуждение канала" : "Channel Discussion"
            ));
            final QuizItem q = makeChoiceQuestion(
                FactKey.TOP_GROUP_1,
                ru ? "ГРУППОВЫЕ ЧАТЫ" : "GROUPS",
                ru ? "В какой группе ты оставил(а) больше всего сообщений за год?"
                    : "In which group chat did you send the most messages this year?",
                topG.name, decoys, rnd,
                topG.name + " — " + fmt(topG.count, ru) + " " + pluralMsg(topG.count, ru) + ".",
                ru ? "Источник: твои сообщения в групповых чатах" : "Source: your messages in group chats"
            );
            if (q != null) out.add(q);
        }

        // 13. Best compatibility match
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
                ru ? "НА ОДНОЙ ВОЛНЕ" : "WAVELENGTH",
                ru ? "С кем у тебя сложился самый высокий индекс взаимности и ритма общения?"
                    : "Who achieved the highest communication rhythm & balance score with you?",
                bestC.name, decoys, rnd,
                bestC.name + " — " + bestC.count + "% " + (ru ? "совпадения по ритму, балансу и постоянству." : "compatibility across balance & rhythm."),
                ru ? "Источник: индекс взаимности 50/50 и совпадения активных часов" : "Source: 50/50 reciprocity & active-hour overlap"
            );
            if (q != null) out.add(q);
        }

        // 14. First message of the year chat
        if (!st.firstMsgChat.isEmpty() && (st.topPeople.size() + st.topGroups.size() >= 2)) {
            final List<String> decoys = collectChatNameDecoys(st.firstMsgChat, st, ru);
            final String snippetInfo = !st.firstMsgSnippet.isEmpty()
                ? (ru ? " («" + truncateOption(st.firstMsgSnippet, 48) + "»)" : (" (\"" + truncateOption(st.firstMsgSnippet, 48) + "\")"))
                : "";
            final QuizItem q = makeChoiceQuestion(
                FactKey.FIRST_MSG_CHAT,
                ru ? "ПЕРВАЯ СТРОЧКА" : "FIRST LINE",
                ru ? "В каком чате прозвучало твоё самое первое текстовое сообщение года?"
                    : "Which chat received your very first text message of the year?",
                st.firstMsgChat, decoys, rnd,
                st.firstMsgChat + snippetInfo + ".",
                ru ? "Источник: самое раннее текстовое сообщение года" : "Source: earliest sent text timestamp of the year"
            );
            if (q != null) out.add(q);
        }

        // 15. Voice & round minutes OR curiosity questions count
        if (st.voiceSeconds >= 120 && out.size() < MAX_QUIZ_QUESTIONS) {
            final int mins = Math.max(1, Math.round(st.voiceSeconds / 60f));
            final String ans = fmt(mins, ru) + (ru ? " мин" : " min");
            final List<String> decoys = new ArrayList<>();
            for (int c : new int[]{Math.max(1, mins / 3), mins * 2 + 7, mins * 3 + 19, Math.max(1, mins - Math.max(2, mins / 2))}) {
                if (c != mins) decoys.add(fmt(c, ru) + (ru ? " мин" : " min"));
            }
            final QuizItem q = makeChoiceQuestion(
                FactKey.VOICE_MINUTES,
                ru ? "ЖИВОЙ ГОЛОС" : "VOICE & ROUNDS",
                ru ? "Сколько примерно минут голосовых и видеокружков ты записал(а) за год?"
                    : "Roughly how many minutes of voice & video notes did you record this year?",
                ans, decoys, rnd,
                (ru ? "Всего " : "Total: ") + ans + " (" + fmt(st.voiceCount + st.roundCount, ru)
                    + (ru ? " записей)." : " recordings)."),
                ru ? "Источник: длительность отправленных голосовых и кружков" : "Source: duration of sent voice & video notes"
            );
            if (q != null) out.add(q);
        } else if (st.questionsCount >= 5 && out.size() < MAX_QUIZ_QUESTIONS) {
            final int qc = st.questionsCount;
            final String ans = fmt(qc, ru) + (ru ? " вопр." : " questions");
            final List<String> decoys = new ArrayList<>();
            for (int c : new int[]{Math.max(1, qc / 3), qc * 2 + 9, qc * 3 + 21, Math.max(2, qc - Math.max(3, qc / 2))}) {
                if (c != qc) decoys.add(fmt(c, ru) + (ru ? " вопр." : " questions"));
            }
            final QuizItem q = makeChoiceQuestion(
                FactKey.QUESTIONS_COUNT,
                ru ? "ЛЮБОПЫТСТВО" : "CURIOSITY",
                ru ? "Сколько сообщений со знаком вопроса «?» ты отправил(а) за год?"
                    : "How many messages containing a question mark '?' did you send this year?",
                ans, decoys, rnd,
                (ru ? "Ты задал(а) " : "You asked ") + fmt(qc, ru)
                    + (ru ? " вопросов за выбранный период." : " questions in this period."),
                ru ? "Источник: пунктуация твоих отправленных текстов" : "Source: punctuation analysis of sent texts"
            );
            if (q != null) out.add(q);
        }

        // 16. Backup fillers so modest accounts still reach 10–15 genuine questions when data exists
        if (out.size() < MAX_QUIZ_QUESTIONS && !st.longestMsgChat.isEmpty() && st.longestMsgChars >= 40) {
            final List<String> decoys = collectChatNameDecoys(st.longestMsgChat, st, ru);
            final QuizItem q = makeChoiceQuestion(
                FactKey.LONGEST_MSG_CHAT,
                ru ? "ЛОНГРИД ГОДА" : "LONGEST TEXT",
                ru ? ("В какой чат ушло твоё самое длинное сообщение года (" + fmt(st.longestMsgChars, ru) + " симв.)?")
                    : ("Which chat received your longest message of the year (" + fmt(st.longestMsgChars, ru) + " chars)?"),
                st.longestMsgChat, decoys, rnd,
                st.longestMsgChat + " — " + fmt(st.longestMsgChars, ru) + (ru ? " символов в одном сообщении." : " characters in a single message."),
                ru ? "Источник: рекорд длины отправленного сообщения" : "Source: maximum sent text length"
            );
            if (q != null) out.add(q);
        }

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
                    ? (ru ? "Какой канал стал твоим главным фаворитом по пересылкам, реакциям и комментариям?"
                        : "Which channel ranked #1 based on your forwards, comments, and reactions?")
                    : (ru ? "Какой из твоих собственных каналов собрал наибольший охват за год?"
                        : "Which of your own channels earned the highest reach this year?"),
                ch.name, decoys, rnd,
                ch.name + ".",
                useFav
                    ? (ru ? "Источник: твои пересылки, комментарии и реакции" : "Source: your forwards, comments & reactions")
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

    // ---- Data-Grounded Personal Predictions Builder -------------------------------------------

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
            // 1. Music, bands & genre trajectory (if she has music or mentioned bands!)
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

            // 2. Specific late-night / peak-hour rhythm & streak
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

            // 3. Inner circle & H1/H2 dynamics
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

            // 4. Voice/video-notes OR rising topic with real user words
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

        // Personalised micro-predictions for the new year (referencing actual peak month, word, sticker/length record)
        final String badge = ru ? ("На " + nextYear + " год") : ("For " + nextYear);
        final String favEm = (st != null && !st.topEmoji.isEmpty()) ? st.topEmoji.get(0).name : "";
        final String peakMonthStr = (st != null) ? monthName(st.peakMonth, ru) : (ru ? "Декабрь" : "December");
        final String favWord = (st != null && !st.topWords.isEmpty()) ? st.topWords.get(0).name : "";
        final int maxChars = (st != null && st.longestMsgChars > 100) ? st.longestMsgChars : 450;

        final List<PlayfulFortune> playful = new ArrayList<>();
        playful.add(new PlayfulFortune(
            badge,
            ru ? ("Месяц, который переплюнет " + peakMonthStr.toLowerCase(Locale.ROOT)) : ("Topping " + peakMonthStr),
            ru ? ("В этом году твоим самым громким месяцем стал " + peakMonthStr.toLowerCase(Locale.ROOT)
                + ", но в " + nextYear + "-м самый насыщенный месяц случится раньше — и по очень хорошему поводу" + (favEm.isEmpty() ? "." : (" " + favEm)))
                : (peakMonthStr + " was your busiest month this year, and " + nextYear + " is lined up to beat that record for a great reason.")
        ));
        if (!favWord.isEmpty()) {
            playful.add(new PlayfulFortune(
                badge,
                ru ? ("Слово года «" + favWord + "» уступит место новому") : ("A New Catchphrase Beyond \"" + favWord + "\""),
                ru ? ("Слово «" + favWord + "» звучало у тебя чаще остальных в " + baseYear
                    + "-м, а весной " + nextYear + " года в компании приживётся новая локальная фраза, с которой все будут смеяться.")
                    : ("\"" + favWord + "\" topped your vocabulary in " + baseYear + ", making room for a new inside joke this spring.")
            ));
        }
        playful.add(new PlayfulFortune(
            badge,
            ru ? "Рекорд длинного сообщения" : "Long-Message Record",
            ru ? ("Твой рекорд этого года — " + fmt(maxChars, true)
                + " символов в одном сообщении. В " + nextYear + "-м такой лонгрид понадобится только чтобы рассказать про лучшую поездку или концерт года.")
                : ("Your longest single message hit " + fmt(maxChars, false) + " characters — in " + nextYear + ", you'll save that length for recapping the best trip or concert of the year.")
        ));

        return new ForecastBundle(nextYear, grounded, playful);
    }

    // ---- Formatting helpers -------------------------------------------------------------------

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

    private static String dominantDayPartLabel(SnapshotInput st, boolean ru) {
        final int n = st.nightMessages, m = st.morningMessages, a = st.afternoonMessages, e = st.eveningMessages;
        final int max = Math.max(Math.max(n, m), Math.max(a, e));
        if (max == e) return ru ? "вечерние часы (18:00–24:00)" : "evening hours (18:00–24:00)";
        if (max == a) return ru ? "дневной прайм (12:00–18:00)" : "afternoon hours (12:00–18:00)";
        if (max == m) return ru ? "утренний старт (06:00–12:00)" : "morning hours (06:00–12:00)";
        return ru ? "тихие ночные часы (00:00–06:00)" : "late-night hours (00:00–06:00)";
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

    private static List<String> buildNumericDayDecoys(int n, boolean ru) {
        final List<String> out = new ArrayList<>();
        final int[] cands = {
            Math.max(1, n / 2),
            n + Math.max(3, n / 3 + 2),
            n * 2 + 4,
            Math.max(1, n - 2)
        };
        for (int c : cands) {
            if (c != n && c > 0) out.add(formatDays(c, ru));
        }
        return out;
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
