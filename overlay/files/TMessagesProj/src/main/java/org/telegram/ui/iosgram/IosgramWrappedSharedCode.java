package org.telegram.ui.iosgram;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic, on-device semantic overlap for one private dialog.
 *
 * <p>No Android/Telegram dependencies: history is consumed transiently, incoming text is never stored here and
 * message/word volume only controls confidence/eligibility. Exact local intersections drive the score; an LLM may
 * describe them or suggest approximate hobby matches, but cannot change this result.</p>
 */
public final class IosgramWrappedSharedCode {
    public static final int ALGORITHM_VERSION = 1;
    public static final int MIN_MESSAGES_PER_SIDE = 50;
    public static final int MIN_ACTIVE_DAYS = 15;

    private static final Pattern TOKEN = Pattern.compile("[\\p{L}\\p{N}]+(?:['’#+.-][\\p{L}\\p{N}]+)*", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern URL = Pattern.compile("(?i)(https?://|www\\.|t\\.me/|telegram\\.(me|dog)/|[\\w.-]+\\.(?:ru|com|org|net|io|dev|app)(?:/\\S*)?)");
    private static final Pattern EMAIL = Pattern.compile("(?i)[\\w.+-]+@[\\w.-]+\\.[a-z]{2,}");
    private static final Pattern HANDLE = Pattern.compile("(?<![\\w])@[a-zA-Z0-9_]{3,}");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(?:\\+?7|8)[\\s()\\-]*\\d{3}[\\s()\\-]*\\d{3}[\\s\\-]*\\d{2}[\\s\\-]*\\d{2}(?!\\d)");
    private static final Pattern CARD = Pattern.compile("(?<!\\d)(?:\\d[\\s\\-]*){15,18}\\d(?!\\d)");
    private static final Pattern COORDS = Pattern.compile("(?<!\\d)[-+]?(?:[1-8]?\\d(?:\\.\\d{3,})?|90(?:\\.0+)?)\\s*,\\s*[-+]?(?:1?\\d?\\d(?:\\.\\d{3,})?|180(?:\\.0+)?)(?!\\d)");
    private static final Pattern HIGH_ENTROPY = Pattern.compile("(?<![A-Za-z0-9])[A-Za-z0-9_\\-]{32,}(?![A-Za-z0-9])");
    private static final Pattern BOILERPLATE = Pattern.compile("(?i)^(?:привет|как дела|доброе утро|спокойной ночи|с днем рождения|с днём рождения|happy birthday|good morning|good night|how are you|ага|ок|okay|пон|понял|поняла|ясно|хорошо|давай|спасибо|пожалуйста|ну да|ну ок|lol|lmao)[!. )]*$");

    private static final String[] SENSITIVE = {
        "(?iu)(?<![\\p{L}\\p{N}_])(?:диагноз|депресси|паническ\\w* атак|психиатр|психотерап|антидепресс|анализы крови|вич|спид|онколог|рак \\w*|клиник\\w*|гинеколог|уролог|аборт|беременн\\w*)",
        "(?iu)(?<![\\p{L}\\p{N}_])(?:diagnosis|depress\\w*|therapy session|psychiatr\\w*|antidepress\\w*|blood test|hiv(?![\\p{L}\\p{N}_])|cancer diagnosis|abortion|pregnan\\w*)",
        "(?iu)(?<![\\p{L}\\p{N}_])(?:секс|сексуальн\\w*|интимн\\w* фото|порно|обнаженн\\w*|нюдсы|оргазм|эрекци\\w*)",
        "(?iu)(?<![\\p{L}\\p{N}_])(?:explicit nude|porn\\w*|nudes|orgasm|erect\\w*)",
        "(?iu)(?<![\\p{L}\\p{N}_])(?:паспорт|снилс|инн(?![\\p{L}\\p{N}_])|номер карты|cvv|cvc|пин[- ]?код|парол\\w*|seed[- ]?фраз\\w*|приватн\\w* ключ\\w*|код из смс)",
        "(?iu)(?<![\\p{L}\\p{N}_])(?:passport|social security|card number|cvv|cvc|password|seed phrase|private key|sms code)",
        "(?iu)(?:мой адрес|адрес проживания|живу (?:на|по) (?:улице|ул\\.)|подъезд\\s*\\d+|квартир[аы]\\s*\\d+|home address|apartment\\s*#?\\d+)",
        "(?iu)(?:моя сексуальная ориентация|я (?:гей|лесбиянк\\w*|бисексуал\\w*)|за кого голосую|моя религия|my sexual orientation|my religion)"
    };
    private static final Pattern[] SENSITIVE_PATTERNS = new Pattern[SENSITIVE.length];

    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
        "а","без","более","больше","бы","был","была","были","было","быть","в","вам","вас","весь","во","вот","все","всего","всех","вы","где","да","даже","для","до","его","ее","ей","ему","если","есть","еще","ещё","же","за","зачем","здесь","и","из","или","им","их","к","как","какой","когда","кто","ли","либо","мне","мной","могу","может","можно","мой","моя","мои","мы","на","над","нам","нас","наш","не","него","нее","ней","нем","нет","ни","них","но","ну","о","об","он","она","они","оно","от","очень","по","под","после","потом","потому","почему","при","про","раз","с","сам","свой","себя","сейчас","снова","со","так","такой","там","твой","тебя","тебе","то","тоже","только","том","тот","ты","у","уже","хотя","чего","чей","чем","что","чтобы","чуть","эта","эти","это","этот","я",
        "сегодня","вчера","завтра","утром","днем","днём","вечером","ночью","сейчас","потом","сначала","вообще","просто","именно","конечно","короче","типа","кажется","наверное","вроде","хорошо","нормально","понятно","работа","работы","работе","сообщение","человек","день","год","время","раз","жизнь",
        "a","about","after","all","also","am","an","and","any","are","as","at","be","because","been","before","but","by","can","could","did","do","does","for","from","get","got","had","has","have","he","her","here","him","his","how","i","if","in","into","is","it","its","just","like","me","more","my","no","not","now","of","on","one","or","our","out","really","so","some","that","the","their","them","then","there","they","this","to","too","up","us","very","was","we","were","what","when","where","which","who","will","with","would","you","your","today","tomorrow","yesterday","thing","things","work"
    ));

    private static final String[] RU_SUFFIXES = {
        "иями","ями","ами","ового","евого","ового","ения","ание","яний","ов","ев","ей","ам","ям","ах","ях","ыми","ими","ого","его","ому","ему","ыми","ими","ать","ять","еть","ить","ыть","уть","ешь","ишь","ете","ите","ала","яла","ила","лись","лась","лся","ются","ится","ает","яет","ает","ует","аю","яю","ию","ья","ье","ая","яя","ое","ее","ые","ие","ой","ей","ом","ем","ам","ям","ов","ев","а","я","ы","и","у","ю","е","о","ь"
    };

    private static final Map<String, Alias> DEFAULT_ALIASES = new LinkedHashMap<>();
    static {
        for (int i = 0; i < SENSITIVE.length; i++) SENSITIVE_PATTERNS[i] = Pattern.compile(SENSITIVE[i]);
        alias("deftones", "Deftones", "Deftones", "дефтонс", "дефтоунс");
        alias("baldurs_gate_3", "Baldur’s Gate 3", "Baldur's Gate 3", "Baldurs Gate 3", "BG3", "балдурс гейт", "балдурс гейт 3", "бг3");
        alias("elden_ring", "Elden Ring", "Elden Ring", "элден ринг", "элденринг");
        alias("cyberpunk_2077", "Cyberpunk 2077", "Cyberpunk 2077", "киберпанк 2077", "киберпанк");
        alias("minecraft", "Minecraft", "Minecraft", "майнкрафт", "майн");
        alias("baikal", "Байкал", "Байкал", "байкал");
        alias("trail_running", "трейлраннинг", "trail running", "trail runner", "трейлраннинг", "трейловый бег", "бег по trails");
        alias("marathon", "марафон", "marathon", "марафон", "полумарафон");
        alias("running", "бег", "running", "run club", "бег", "беговой клуб");
        alias("hiking", "походы", "hiking", "hike", "поход", "походы", "треккинг", "трекинг");
        alias("climbing", "скалолазание", "climbing", "bouldering", "скалолазание", "боулдеринг", "скалодром");
        alias("skiing", "лыжи", "skiing", "горные лыжи", "лыжи");
        alias("snowboarding", "сноуборд", "snowboarding", "snowboard", "сноуборд", "сноубординг");
        alias("photography", "фотография", "photography", "film photography", "фотография", "пленочная фотография", "фоткать на пленку");
        alias("formula_1", "Формула 1", "Formula 1", "F1", "формула 1", "формула один");
        alias("chess", "шахматы", "chess", "шахматы");
        alias("anime", "аниме", "anime", "аниме");
        alias("radiohead", "Radiohead", "Radiohead", "радиохед", "рэдиохед");
        alias("arctic_monkeys", "Arctic Monkeys", "Arctic Monkeys", "арктик монкис");
        alias("kino", "Кино", "группа Кино", "Виктор Цой", "Цой", "группа кино");
        alias("interstellar", "Интерстеллар", "Interstellar", "интерстеллар");
        alias("twin_peaks", "Твин Пикс", "Twin Peaks", "твин пикс");
        alias("dune", "Дюна", "Dune", "дюна");
        alias("harry_potter", "Гарри Поттер", "Harry Potter", "гарри поттер");
        alias("witcher", "Ведьмак", "The Witcher", "ведьмак");
        alias("python", "Python", "Python", "питон", "пайтон");
        alias("ml_ai", "нейросети и AI", "artificial intelligence", "machine learning", "нейросети", "нейронки", "искусственный интеллект");
        alias("vinyl", "винил", "vinyl", "винил", "виниловые пластинки");
        alias("coffee", "спешелти кофе", "specialty coffee", "coffee brewing", "спешелти кофе", "альтернативное заваривание", "v60");
        alias("ceramics", "керамика", "ceramics", "pottery", "керамика", "гончарный круг");
        alias("tattoo", "тату", "tattoo", "тату", "татуировка");
        alias("cycling", "велосипед", "cycling", "bike ride", "велосипед", "велопоездка", "катать на велике");
        alias("yoga", "йога", "yoga", "йога");
        alias("climbing_gym", "тренажерный зал", "gym workout", "тренажерный зал", "силовая тренировка");
        alias("board_games", "настолки", "board games", "tabletop games", "настолки", "настольные игры");
        alias("dnd", "D&D", "Dungeons and Dragons", "D&D", "DnD", "днд", "данжены");
        alias("sci_fi_books", "научная фантастика", "science fiction", "sci-fi books", "научная фантастика", "фантастические книги");
        alias("jazz", "джаз", "jazz", "джаз");
        alias("techno", "техно", "techno", "техно");
    }

    private IosgramWrappedSharedCode() {}

    private static void alias(String key, String display, String... forms) {
        Alias a = new Alias(key, display);
        for (String f : forms) {
            String normalized = normalizePhrase(f);
            if (!normalized.isEmpty()) DEFAULT_ALIASES.put(normalized, a);
        }
    }

    private static final class Alias {
        final String key;
        final String display;
        Alias(String key, String display) { this.key = key; this.display = display; }
    }

    /** One transient message. Explicit concepts/media are canonical local IDs (artist, sticker document, domain). */
    public static final class MessageSample {
        public final int id;
        public final long timestampSec;
        public final boolean outgoing;
        public final String text;
        public final int replyToId;
        public final boolean forwarded;
        public final boolean protectedContent;
        public final List<String> explicitConcepts;
        public final List<String> mediaKeys;

        public MessageSample(int id, long timestampSec, boolean outgoing, String text) {
            this(id, timestampSec, outgoing, text, 0, false, false, null, null);
        }

        public MessageSample(int id, long timestampSec, boolean outgoing, String text, int replyToId,
                             boolean forwarded, boolean protectedContent,
                             Collection<String> explicitConcepts, Collection<String> mediaKeys) {
            this.id = id;
            this.timestampSec = timestampSec;
            this.outgoing = outgoing;
            this.text = text != null ? text : "";
            this.replyToId = replyToId;
            this.forwarded = forwarded;
            this.protectedContent = protectedContent;
            this.explicitConcepts = explicitConcepts != null ? new ArrayList<>(explicitConcepts) : Collections.<String>emptyList();
            this.mediaKeys = mediaKeys != null ? new ArrayList<>(mediaKeys) : Collections.<String>emptyList();
        }
    }

    public static final class Evidence {
        public final String id;
        public final String kind;
        public final String label;
        public final String detail;
        public final boolean publicCatalog;
        public final int aUses, bUses, aDays, bDays;
        Evidence(String id, String kind, String label, String detail) {
            this(id, kind, label, detail, false);
        }
        public Evidence(String id, String kind, String label, String detail, boolean publicCatalog) {
            this(id, kind, label, detail, publicCatalog, 0, 0, 0, 0);
        }
        public Evidence(String id, String kind, String label, String detail, boolean publicCatalog,
                        int aUses, int bUses, int aDays, int bDays) {
            this.id = id; this.kind = kind; this.label = label; this.detail = detail; this.publicCatalog = publicCatalog;
            this.aUses = aUses; this.bUses = bUses; this.aDays = aDays; this.bDays = bDays;
        }
    }

    public static final class Utterance {
        public final String side;
        public final String month;
        public final String text;
        Utterance(String side, String month, String text) { this.side = side; this.month = month; this.text = text; }
    }

    public static final class Result {
        public final boolean available;
        public final int score;
        public final int interests;
        public final int phrases;
        public final int media;
        public final int rhythm;
        public final int myMessages;
        public final int peerMessages;
        public final int activeDays;
        public final boolean completeHistory;
        public final String reason;
        public final String verdictRu;
        public final String verdictEn;
        public final List<Evidence> evidence;
        /** Separate exact per-side interests for approximate hobby matching; never added to the score. */
        public final List<Evidence> sideAInterests;
        public final List<Evidence> sideBInterests;
        public final List<Utterance> localUtterances;

        Result(boolean available, int score, int interests, int phrases, int media, int rhythm,
               int myMessages, int peerMessages, int activeDays, boolean completeHistory, String reason,
               String verdictRu, String verdictEn, List<Evidence> evidence, List<Utterance> localUtterances) {
            this(available, score, interests, phrases, media, rhythm, myMessages, peerMessages, activeDays,
                completeHistory, reason, verdictRu, verdictEn, evidence, Collections.<Evidence>emptyList(),
                Collections.<Evidence>emptyList(), localUtterances);
        }

        Result(boolean available, int score, int interests, int phrases, int media, int rhythm,
               int myMessages, int peerMessages, int activeDays, boolean completeHistory, String reason,
               String verdictRu, String verdictEn, List<Evidence> evidence,
               List<Evidence> sideAInterests, List<Evidence> sideBInterests, List<Utterance> localUtterances) {
            this.available = available; this.score = score; this.interests = interests; this.phrases = phrases;
            this.media = media; this.rhythm = rhythm; this.myMessages = myMessages; this.peerMessages = peerMessages;
            this.activeDays = activeDays; this.completeHistory = completeHistory; this.reason = reason;
            this.verdictRu = verdictRu; this.verdictEn = verdictEn;
            this.evidence = Collections.unmodifiableList(new ArrayList<>(evidence));
            this.sideAInterests = Collections.unmodifiableList(new ArrayList<>(sideAInterests));
            this.sideBInterests = Collections.unmodifiableList(new ArrayList<>(sideBInterests));
            this.localUtterances = Collections.unmodifiableList(new ArrayList<>(localUtterances));
        }

        public String verdict(boolean ru) { return ru ? verdictRu : verdictEn; }
    }

    private static final class Stat {
        int aCount, bCount;
        int weight;
        String display;
        String canonicalKey;
        final Set<Integer> aDays = new HashSet<>();
        final Set<Integer> bDays = new HashSet<>();
        int firstADay = Integer.MAX_VALUE;
        int firstBDay = Integer.MAX_VALUE;
        boolean catalog;
        int score() { return aCount + bCount + Math.min(aDays.size(), bDays.size()) * 3 + (catalog ? 5 : 0); }
    }

    private static final class Prepared {
        MessageSample sample;
        int side;
        int day;
        int hour;
        String normalized;
        List<String> rawTokens = new ArrayList<>();
        List<String> contentStems = new ArrayList<>();
        boolean hasConcept;
        boolean expressive;
    }

    public static final class Builder {
        private final List<MessageSample> messages = new ArrayList<>();
        private final Map<String, Alias> aliases = new HashMap<>(DEFAULT_ALIASES);
        private Map<String, Integer> globalPhraseDf = Collections.emptyMap();
        private int globalDialogs;
        private boolean completeHistory;
        private int observedA = -1;
        private int observedB = -1;
        private boolean ru = true;
        private TimeZone zone = TimeZone.getDefault();

        public Builder setRussian(boolean value) { ru = value; return this; }
        public Builder setTimeZone(TimeZone value) { if (value != null) zone = value; return this; }
        public Builder setCompleteHistory(boolean value) { completeHistory = value; return this; }
        /** Actual eligible two-sided counts when the semantic corpus uses a bounded per-day reservoir. */
        public Builder setObservedCounts(int a, int b) { observedA = Math.max(0, a); observedB = Math.max(0, b); return this; }
        public Builder setGlobalPhraseDf(Map<String, Integer> df, int dialogs) {
            globalPhraseDf = df != null ? new HashMap<>(df) : Collections.<String, Integer>emptyMap();
            globalDialogs = Math.max(0, dialogs);
            return this;
        }
        public Builder addAlias(String canonicalKey, String display, String... forms) {
            if (canonicalKey == null || canonicalKey.trim().isEmpty()) return this;
            Alias a = new Alias(canonicalKey.trim(), display != null ? display : canonicalKey);
            for (String f : forms) {
                String n = normalizePhrase(f);
                if (!n.isEmpty()) aliases.put(n, a);
            }
            return this;
        }
        public Builder add(MessageSample sample) {
            if (sample != null && !sample.protectedContent && !sample.forwarded && sample.timestampSec > 0) messages.add(sample);
            return this;
        }
        public Builder addAll(Collection<MessageSample> samples) {
            if (samples != null) for (MessageSample m : samples) add(m);
            return this;
        }

        public Result build() {
            List<Prepared> list = prepare();
            int[] counts = new int[2];
            Set<Integer> allDays = new HashSet<>();
            Set<Integer>[] sideDays = new Set[]{new HashSet<Integer>(), new HashSet<Integer>()};
            int[][] hours = new int[2][24];
            List<Integer>[] lengths = new List[]{new ArrayList<Integer>(), new ArrayList<Integer>()};
            int[] emojiMessages = new int[2];
            int[] night = new int[2];
            for (Prepared p : list) {
                counts[p.side]++;
                allDays.add(p.day);
                sideDays[p.side].add(p.day);
                hours[p.side][p.hour]++;
                lengths[p.side].add(p.sample.text.length());
                if (p.hour < 6) night[p.side]++;
                if (p.expressive) emojiMessages[p.side]++;
            }
            Map<String, Stat> concepts = new HashMap<>();
            Map<String, Stat> phrases = new HashMap<>();
            Map<String, Stat> media = new HashMap<>();
            collectConcepts(list, concepts);
            collectPhrases(list, phrases);
            collectMedia(list, media);
            List<Utterance> utterances = selectUtterances(list, 40);
            int[] reportedCounts = observedA >= 0 && observedB >= 0 ? new int[]{observedA, observedB} : counts;
            if (reportedCounts[0] < MIN_MESSAGES_PER_SIDE || reportedCounts[1] < MIN_MESSAGES_PER_SIDE
                || counts[0] < MIN_MESSAGES_PER_SIDE || counts[1] < MIN_MESSAGES_PER_SIDE) {
                return unavailable("insufficient_two_sided_messages", reportedCounts, allDays.size(), utterances);
            }
            if (allDays.size() < MIN_ACTIVE_DAYS || sideDays[0].size() < 7 || sideDays[1].size() < 7) {
                return unavailable("insufficient_active_days", reportedCounts, allDays.size(), utterances);
            }

            List<Stat> sharedI = qualified(concepts, false, false);
            List<Stat> sharedP = qualified(phrases, true, false);
            List<Stat> sharedM = qualified(media, false, true);
            double i = overlapScore(concepts, sharedI, false);
            double p = phraseScore(sharedP);
            double m = overlapScore(media, sharedM, true);
            double r = rhythmScore(hours, counts, lengths, emojiMessages, night);
            int contentGroups = (sharedI.isEmpty() ? 0 : 1) + (sharedP.isEmpty() ? 0 : 1) + (sharedM.isEmpty() ? 0 : 1);
            if (contentGroups < 2) {
                return unavailable("insufficient_shared_content", reportedCounts, allDays.size(), utterances);
            }

            int si = pct(i), sp = pct(p), sm = pct(m), sr = pct(r);
            int score = clampScore((int) Math.round(100.0 * (0.45 * i + 0.25 * p + 0.20 * m + 0.10 * r)));
            List<Evidence> evidence = new ArrayList<>();
            int n = 1;
            for (Stat st : top(sharedI, 3)) evidence.add(new Evidence("I" + n++, "interest", st.display, ru ? "у обоих в интересах" : "shared by both", st.catalog));
            n = 1;
            for (Stat st : top(sharedP, 3)) {
                boolean adopted = st.firstADay != st.firstBDay && Math.abs(st.firstADay - st.firstBDay) >= 1;
                evidence.add(new Evidence("P" + n++, adopted ? "adopted_phrase" : "shared_phrase", "«" + st.display + "»",
                    adopted ? (ru ? "переняли друг у друга" : "adopted from each other") : (ru ? "общая фраза" : "shared phrase"),
                    false, st.aCount, st.bCount, st.aDays.size(), st.bDays.size()));
            }
            n = 1;
            for (Stat st : top(sharedM, 2)) evidence.add(new Evidence("M" + n++, "media", st.display, ru ? "общий медиаслед" : "shared media signal", st.canonicalKey != null && st.canonicalKey.startsWith("music:")));
            evidence.add(new Evidence("R1", "rhythm", peakHoursLabel(hours), ru ? "похожий ритм переписки" : "similar dialog rhythm"));

            List<Evidence> sideA = sideInterests(concepts, 0, 8);
            List<Evidence> sideB = sideInterests(concepts, 1, 8);
            String vr, ve;
            if (score >= 80) { vr = "На одной волне"; ve = "On the same wavelength"; }
            else if (score >= 60) { vr = "Сильный общий код"; ve = "A strong shared code"; }
            else if (score >= 40) { vr = "Интересное пересечение"; ve = "An interesting overlap"; }
            else { vr = "Разные орбиты"; ve = "Different orbits"; }
            return new Result(true, score, si, sp, sm, sr, reportedCounts[0], reportedCounts[1], allDays.size(), completeHistory,
                completeHistory ? "ok" : "partial_history", vr, ve, evidence, sideA, sideB, utterances);
        }

        private List<Evidence> sideInterests(Map<String, Stat> concepts, int side, int limit) {
            List<Stat> values = new ArrayList<>();
            for (Map.Entry<String, Stat> e : concepts.entrySet()) {
                Stat st = e.getValue();
                int own = side == 0 ? st.aCount : st.bCount;
                if (own >= (st.catalog ? 1 : 2)) values.add(st);
            }
            List<Evidence> out = new ArrayList<>();
            int n = 1;
            for (Stat st : top(values, limit)) {
                out.add(new Evidence((side == 0 ? "A" : "B") + n++, "interest_" + (side == 0 ? 'a' : 'b'),
                    st.display, ru ? "точный интерес одной стороны" : "exact one-sided interest", st.catalog));
            }
            return out;
        }

        private List<Prepared> prepare() {
            Collections.sort(messages, new Comparator<MessageSample>() {
                @Override public int compare(MessageSample a, MessageSample b) {
                    int c = Long.compare(a.timestampSec, b.timestampSec);
                    return c != 0 ? c : Integer.compare(a.id, b.id);
                }
            });
            List<Prepared> out = new ArrayList<>();
            Calendar cal = Calendar.getInstance(zone, Locale.ROOT);
            for (MessageSample m : messages) {
                if (m.forwarded || m.protectedContent || isSensitive(m.text)) continue;
                Prepared p = new Prepared();
                p.sample = m;
                p.side = m.outgoing ? 0 : 1;
                cal.setTimeInMillis(m.timestampSec * 1000L);
                p.day = cal.get(Calendar.YEAR) * 372 + cal.get(Calendar.MONTH) * 31 + cal.get(Calendar.DAY_OF_MONTH);
                p.hour = cal.get(Calendar.HOUR_OF_DAY);
                p.expressive = containsEmojiOrLaugh(m.text);
                p.normalized = normalizePhrase(m.text);
                if (p.normalized.isEmpty() && m.explicitConcepts.isEmpty() && m.mediaKeys.isEmpty()) continue;
                Matcher matcher = TOKEN.matcher(normalizeSurface(m.text));
                while (matcher.find()) {
                    String token = matcher.group();
                    p.rawTokens.add(token);
                    if (!STOP.contains(token) && token.length() >= 3 && !token.matches("\\d+")) {
                        p.contentStems.add(stem(token));
                    }
                }
                out.add(p);
            }
            return out;
        }

        private void collectConcepts(List<Prepared> list, Map<String, Stat> out) {
            List<Map.Entry<String, Alias>> aliasEntries = new ArrayList<>(aliases.entrySet());
            Collections.sort(aliasEntries, (a, b) -> Integer.compare(b.getKey().length(), a.getKey().length()));
            for (Prepared p : list) {
                Set<String> seen = new HashSet<>();
                String padded = " " + p.normalized + " ";
                for (Map.Entry<String, Alias> e : aliasEntries) {
                    if (e.getKey().length() < 3) continue;
                    if (padded.contains(" " + e.getKey() + " ")) {
                        addStat(out, e.getValue().key, e.getValue().display, p, true, 3);
                        seen.add(e.getValue().key);
                        p.hasConcept = true;
                    }
                }
                for (String explicit : p.sample.explicitConcepts) {
                    String key = canonicalKey(explicit);
                    if (!key.isEmpty() && seen.add(key)) {
                        addStat(out, key, displayKey(explicit), p, true, 3);
                        p.hasConcept = true;
                    }
                }
                for (String stem : p.contentStems) {
                    if (stem.length() < 5 || STOP.contains(stem)) continue;
                    String key = "w:" + stem;
                    if (seen.add(key)) {
                        addStat(out, key, surfaceForStem(p.sample.text, stem), p, false, 1);
                        p.hasConcept = true;
                    }
                }
            }
        }

        private void collectPhrases(List<Prepared> list, Map<String, Stat> out) {
            Prepared prevOpposite = null;
            for (int i = 0; i < list.size(); i++) {
                Prepared p = list.get(i);
                if (p.rawTokens.size() < 2 || p.rawTokens.size() > 80 || p.normalized.length() > 360) continue;
                prevOpposite = null;
                for (int j = i - 1; j >= 0 && j >= i - 4; j--) {
                    if (list.get(j).side != p.side) { prevOpposite = list.get(j); break; }
                }
                Set<String> seen = new HashSet<>();
                int maxN = Math.min(7, p.rawTokens.size());
                for (int n = 2; n <= maxN; n++) {
                    for (int at = 0; at + n <= p.rawTokens.size(); at++) {
                        List<String> slice = p.rawTokens.subList(at, at + n);
                        String phrase = join(slice);
                        if (!seen.add(phrase) || !validPhrase(slice, phrase)) continue;
                        if (prevOpposite != null && p.sample.timestampSec - prevOpposite.sample.timestampSec <= 600
                            && containsSequence(prevOpposite.rawTokens, slice)) {
                            continue; // immediate echo is not organic shared language
                        }
                        double idf = 1.0;
                        Integer df = globalPhraseDf.get(phrase);
                        if (df != null && globalDialogs >= 3) {
                            double share = (double) df / globalDialogs;
                            if (share > 0.35) continue;
                            idf = Math.max(0.15, 1.0 - share);
                        }
                        addStat(out, phrase, phrase, p, false, (int) Math.round((n >= 3 ? 3 : 2) * idf));
                    }
                }
            }
        }

        private void collectMedia(List<Prepared> list, Map<String, Stat> out) {
            for (Prepared p : list) {
                Set<String> seen = new HashSet<>();
                for (String key : p.sample.mediaKeys) {
                    String canonical = canonicalKey(key);
                    if (!canonical.isEmpty() && seen.add(canonical)) addStat(out, canonical, displayKey(key), p, true, 3);
                }
            }
        }

        private void addStat(Map<String, Stat> map, String key, String display, Prepared p, boolean catalog, int weight) {
            Stat st = map.get(key);
            if (st == null) { st = new Stat(); st.display = display; st.canonicalKey = key; map.put(key, st); }
            st.catalog |= catalog;
            st.weight = Math.max(st.weight, weight);
            if (p.side == 0) { st.aCount++; st.aDays.add(p.day); st.firstADay = Math.min(st.firstADay, p.day); }
            else { st.bCount++; st.bDays.add(p.day); st.firstBDay = Math.min(st.firstBDay, p.day); }
            if (!catalog && (st.display == null || st.display.isEmpty())) st.display = display;
        }

        private List<Stat> qualified(Map<String, Stat> map, boolean phrase, boolean mediaKind) {
            List<Stat> out = new ArrayList<>();
            for (Stat st : map.values()) {
                if (st.aCount == 0 || st.bCount == 0) continue;
                if (phrase) {
                    if (st.aCount < 2 || st.bCount < 2 || st.aDays.size() < 2 || st.bDays.size() < 2) continue;
                } else if (mediaKind) {
                    if (st.aCount < 1 || st.bCount < 1) continue;
                } else if (st.catalog) {
                    if (st.aCount + st.bCount < 2 || (st.aDays.isEmpty() || st.bDays.isEmpty())) continue;
                } else {
                    if (st.aCount < 2 || st.bCount < 2 || (st.aDays.size() < 2 && st.aCount < 3) || (st.bDays.size() < 2 && st.bCount < 3)) continue;
                }
                out.add(st);
            }
            return top(out, 100);
        }

        private double overlapScore(Map<String, Stat> all, List<Stat> shared, boolean neutralWhenAbsent) {
            double totalA = 0, totalB = 0, common = 0;
            int uniqueA = 0, uniqueB = 0;
            for (Stat st : all.values()) {
                double wa = Math.min(3, st.aCount) * st.weight;
                double wb = Math.min(3, st.bCount) * st.weight;
                if (st.aCount > 0) { totalA += wa * wa; uniqueA++; }
                if (st.bCount > 0) { totalB += wb * wb; uniqueB++; }
                if (st.aCount > 0 && st.bCount > 0 && qualifiedSingle(st, neutralWhenAbsent)) {
                    common += wa * wb;
                }
            }
            if (neutralWhenAbsent && uniqueA == 0 && uniqueB == 0) return 0.5;
            if (totalA <= 0 || totalB <= 0) return 0.5;
            double cosine = common / Math.sqrt(totalA * totalB);
            double saturation = 1.0 - Math.exp(-shared.size() / (neutralWhenAbsent ? 3.0 : 4.0));
            double raw = clamp01(0.72 * cosine + 0.28 * saturation);
            double richness = Math.min(1.0, Math.min(uniqueA, uniqueB) / 6.0);
            double confidence = richness * (shared.size() / (shared.size() + 2.0));
            if (uniqueA >= 5 && uniqueB >= 5 && shared.isEmpty()) confidence = 1.0;
            return 0.5 * (1.0 - confidence) + raw * confidence;
        }

        private boolean qualifiedSingle(Stat st, boolean mediaKind) {
            if (mediaKind || st.catalog) return st.aCount > 0 && st.bCount > 0;
            return st.aCount >= 2 && st.bCount >= 2;
        }

        private double phraseScore(List<Stat> shared) {
            if (shared.isEmpty()) return 0.35;
            double weight = 0;
            int adopted = 0;
            for (Stat st : shared) {
                weight += Math.min(2.0, st.weight / 2.0);
                if (Math.abs(st.firstADay - st.firstBDay) >= 1) adopted++;
            }
            double raw = 1.0 - Math.exp(-(weight + adopted * 0.8) / 5.0);
            double confidence = Math.min(1.0, shared.size() / 3.0);
            return 0.5 * (1.0 - confidence) + raw * confidence;
        }

        private double rhythmScore(int[][] hours, int[] counts, List<Integer>[] lengths, int[] emoji, int[] night) {
            double dot = 0, aa = 0, bb = 0;
            for (int h = 0; h < 24; h++) {
                double a = hours[0][h] + 0.7, b = hours[1][h] + 0.7;
                dot += a * b; aa += a * a; bb += b * b;
            }
            double hour = dot / Math.sqrt(aa * bb);
            double medA = median(lengths[0]), medB = median(lengths[1]);
            double length = 1.0 - Math.min(1.0, Math.abs(Math.log((medA + 12) / (medB + 12))) / Math.log(4));
            double ea = (double) emoji[0] / Math.max(1, counts[0]), eb = (double) emoji[1] / Math.max(1, counts[1]);
            double style = 1.0 - Math.min(1.0, Math.abs(ea - eb) * 2.5);
            double na = (double) night[0] / Math.max(1, counts[0]), nb = (double) night[1] / Math.max(1, counts[1]);
            double nightSim = 1.0 - Math.min(1.0, Math.abs(na - nb) * 2.0);
            return clamp01(0.45 * hour + 0.25 * length + 0.15 * style + 0.15 * nightSim);
        }

        private List<Utterance> selectUtterances(List<Prepared> list, int limit) {
            List<Utterance> out = new ArrayList<>();
            Set<String> buckets = new HashSet<>();
            Set<String> seenText = new HashSet<>();
            Calendar cal = Calendar.getInstance(zone, Locale.ROOT);
            for (int pass = 0; pass < 2 && out.size() < limit; pass++) {
                for (Prepared p : list) {
                    String text = collapse(p.sample.text);
                    if (text.length() < 12 || text.length() > 280 || (pass == 0 && !p.hasConcept && !p.expressive)) continue;
                    if (URL.matcher(text).find() || EMAIL.matcher(text).find() || HANDLE.matcher(text).find() || PHONE.matcher(text).find()) continue;
                    if (!seenText.add(normalizePhrase(text))) continue;
                    cal.setTimeInMillis(p.sample.timestampSec * 1000L);
                    String month = String.format(Locale.ROOT, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1);
                    String side = p.side == 0 ? "A" : "B";
                    String bucket = side + ":" + month;
                    if (pass == 0 && !buckets.add(bucket)) continue;
                    out.add(new Utterance(side, month, text));
                    if (out.size() >= limit) break;
                }
            }
            return out;
        }

        private Result unavailable(String reason, int[] counts, int days, List<Utterance> utterances) {
            return new Result(false, -1, -1, -1, -1, -1, counts[0], counts[1], days, completeHistory, reason,
                "Пока мало общих сигналов", "Not enough shared signals yet", Collections.<Evidence>emptyList(), utterances);
        }
    }

    public static boolean isSensitive(String text) {
        if (text == null || text.trim().isEmpty()) return false;
        if (CARD.matcher(text).find() || COORDS.matcher(text).find() || HIGH_ENTROPY.matcher(text).find()) return true;
        for (Pattern p : SENSITIVE_PATTERNS) if (p.matcher(text).find()) return true;
        return false;
    }

    public static boolean containsPii(String text) {
        if (text == null) return false;
        return URL.matcher(text).find() || EMAIL.matcher(text).find() || HANDLE.matcher(text).find()
            || PHONE.matcher(text).find() || CARD.matcher(text).find() || COORDS.matcher(text).find()
            || HIGH_ENTROPY.matcher(text).find();
    }

    public static String normalizePhrase(String text) {
        if (text == null || text.isEmpty()) return "";
        String s = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replace('ё', 'е');
        s = URL.matcher(s).replaceAll(" ");
        s = EMAIL.matcher(s).replaceAll(" ");
        s = HANDLE.matcher(s).replaceAll(" ");
        Matcher m = TOKEN.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String token = m.group();
            if (out.length() > 0) out.append(' ');
            out.append(stem(token));
        }
        return out.toString().trim();
    }

    private static String normalizeSurface(String text) {
        if (text == null || text.isEmpty()) return "";
        String s = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replace('ё', 'е');
        s = URL.matcher(s).replaceAll(" ");
        s = EMAIL.matcher(s).replaceAll(" ");
        s = HANDLE.matcher(s).replaceAll(" ");
        return s;
    }

    private static String stem(String token) {
        if (token == null) return "";
        if (token.matches(".*[а-яА-Я].*") && token.length() >= 5) {
            for (String suffix : RU_SUFFIXES) {
                if (token.endsWith(suffix) && token.length() - suffix.length() >= 4) {
                    return token.substring(0, token.length() - suffix.length());
                }
            }
        } else if (token.matches("[a-z]+") && token.length() > 5) {
            if (token.endsWith("ies")) return token.substring(0, token.length() - 3) + "y";
            if (token.endsWith("ing") && token.length() > 7) return token.substring(0, token.length() - 3);
            if (token.endsWith("s") && !token.endsWith("ss")) return token.substring(0, token.length() - 1);
        }
        return token;
    }

    private static boolean validPhrase(List<String> slice, String phrase) {
        if (BOILERPLATE.matcher(phrase).matches()) return false;
        int content = 0;
        for (String t : slice) if (!STOP.contains(t) && t.length() >= 3 && !t.matches("\\d+")) content++;
        return content >= 1 && (slice.size() >= 3 || content == slice.size());
    }

    private static boolean containsSequence(List<String> haystack, List<String> needle) {
        if (needle.size() > haystack.size()) return false;
        outer: for (int i = 0; i + needle.size() <= haystack.size(); i++) {
            for (int j = 0; j < needle.size(); j++) if (!haystack.get(i + j).equals(needle.get(j))) continue outer;
            return true;
        }
        return false;
    }

    private static boolean containsEmojiOrLaugh(String normalized) {
        if (normalized == null) return false;
        if (normalized.matches(".*(?:ахах|хаха|хехе|лол|лмао|lol|lmao|😂|🤣|💀|❤|🔥|✨).*")) return true;
        for (int i = 0; i < normalized.length();) {
            int cp = normalized.codePointAt(i); i += Character.charCount(cp);
            if (cp >= 0x1F300 && cp <= 0x1FAFF) return true;
        }
        return false;
    }

    private static String canonicalKey(String raw) {
        if (raw == null) return "";
        String value = raw;
        int pipe = value.indexOf('|');
        if (pipe >= 0 && (value.startsWith("music:") || value.startsWith("music_private:") || value.startsWith("sticker:") || value.startsWith("domain:"))) {
            value = value.substring(0, pipe);
        }
        String n = normalizePhrase(value).replace(' ', '_');
        return n.length() > 80 ? n.substring(0, 80) : n;
    }

    private static String displayKey(String raw) {
        String s = raw != null ? raw.trim() : "";
        int pipe = s.indexOf('|');
        if (pipe >= 0 && pipe + 1 < s.length()) s = s.substring(pipe + 1);
        else {
            int colon = s.indexOf(':');
            if (colon >= 0 && colon + 1 < s.length() && (s.startsWith("music:") || s.startsWith("domain:") || s.startsWith("sticker:"))) {
                s = s.substring(colon + 1);
            }
        }
        return s.isEmpty() ? "media" : (s.length() > 70 ? s.substring(0, 67) + "…" : s);
    }

    private static String surfaceForStem(String original, String stem) {
        Matcher m = TOKEN.matcher(Normalizer.normalize(original != null ? original : "", Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replace('ё', 'е'));
        while (m.find()) if (stem(m.group()).equals(stem)) return m.group();
        return stem;
    }

    private static String join(List<String> tokens) {
        StringBuilder b = new StringBuilder();
        for (String t : tokens) { if (b.length() > 0) b.append(' '); b.append(t); }
        return b.toString();
    }

    private static List<Stat> top(List<Stat> in, int limit) {
        List<Stat> copy = new ArrayList<>(in);
        Collections.sort(copy, (a, b) -> Integer.compare(b.score(), a.score()));
        return copy.size() > limit ? new ArrayList<>(copy.subList(0, limit)) : copy;
    }

    private static double median(List<Integer> values) {
        if (values.isEmpty()) return 0;
        List<Integer> copy = new ArrayList<>(values);
        Collections.sort(copy);
        int mid = copy.size() / 2;
        return copy.size() % 2 == 0 ? (copy.get(mid - 1) + copy.get(mid)) / 2.0 : copy.get(mid);
    }

    private static String peakHoursLabel(int[][] hours) {
        int best = -1, peak = 0;
        for (int h = 0; h < 24; h++) {
            int v = hours[0][h] + hours[1][h];
            if (v > peak) { peak = v; best = h; }
        }
        return best >= 0 ? String.format(Locale.ROOT, "%02d:00–%02d:00", best, (best + 1) % 24) : "—";
    }

    private static String collapse(String text) {
        return text != null ? text.replaceAll("\\s+", " ").trim() : "";
    }

    private static double clamp01(double v) { return Double.isNaN(v) ? 0.5 : Math.max(0, Math.min(1, v)); }
    private static int pct(double v) { return clampScore((int) Math.round(clamp01(v) * 100)); }
    private static int clampScore(int v) { return Math.max(0, Math.min(99, v)); }
}
