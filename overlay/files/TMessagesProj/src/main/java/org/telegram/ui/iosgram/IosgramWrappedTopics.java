package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Semantic topic classifier & full-year interest evolution analyzer for iOSgram Year in Review.
 *
 * <p>Operates strictly on normalized user-written words/tokens (excluding stop words, greetings,
 * pronouns, URLs, and service noise) and computes both overall year interests and temporal
 * shifts across months, quarters, and seasons without fabricating unsupported claims.
 */
public final class IosgramWrappedTopics {

    private IosgramWrappedTopics() {
    }

    public static final class TopicDef {
        public final String id;
        public final String icon;
        public final String titleRu;
        public final String titleEn;
        public final String[] prefixes;
        public final String[] exactWords;

        TopicDef(String id, String icon, String titleRu, String titleEn, String[] prefixes, String[] exactWords) {
            this.id = id;
            this.icon = icon;
            this.titleRu = titleRu;
            this.titleEn = titleEn;
            this.prefixes = prefixes;
            this.exactWords = exactWords;
        }

        public String title(boolean ru) {
            return ru ? titleRu : titleEn;
        }
    }

    public static final class TopicSummary {
        public final TopicDef def;
        public final int totalCount;
        public final int sharePercent;
        public final int activeMonths;
        public final int h1Count;
        public final int h2Count;
        public final int peakMonth; // 0..11
        public final int[] byMonth; // length 12
        public final List<String> sampleWords;

        public TopicSummary(TopicDef def, int totalCount, int sharePercent, int activeMonths,
                            int h1Count, int h2Count, int peakMonth, int[] byMonth, List<String> sampleWords) {
            this.def = def;
            this.totalCount = totalCount;
            this.sharePercent = sharePercent;
            this.activeMonths = activeMonths;
            this.h1Count = h1Count;
            this.h2Count = h2Count;
            this.peakMonth = peakMonth;
            this.byMonth = byMonth;
            this.sampleWords = sampleWords;
        }

        /** Growth ratio in H2 vs H1 in percentage points, or 0 when insufficient baseline. */
        public int h2GrowthPercent() {
            if (h1Count <= 0) {
                return h2Count >= 3 ? 100 : 0;
            }
            return Math.round(((h2Count - h1Count) * 100f) / h1Count);
        }
    }

    public static final class SeasonSlice {
        public final int index; // 0=Q1(Jan-Mar), 1=Q2(Apr-Jun), 2=Q3(Jul-Sep), 3=Q4(Oct-Dec)
        public final String labelRu;
        public final String labelEn;
        public final TopicDef primaryTopic;
        public final int primaryCount;
        public final TopicDef secondaryTopic;
        public final int totalMentions;

        public SeasonSlice(int index, String labelRu, String labelEn, TopicDef primaryTopic,
                           int primaryCount, TopicDef secondaryTopic, int totalMentions) {
            this.index = index;
            this.labelRu = labelRu;
            this.labelEn = labelEn;
            this.primaryTopic = primaryTopic;
            this.primaryCount = primaryCount;
            this.secondaryTopic = secondaryTopic;
            this.totalMentions = totalMentions;
        }

        public String label(boolean ru) {
            return ru ? labelRu : labelEn;
        }
    }

    public static final class InterestEvolution {
        public final int totalClassifiedMentions;
        public final List<TopicSummary> topTopics;
        public final List<SeasonSlice> timeline; // up to 4 quarters/seasons with real data
        public final List<TopicSummary> risingTopics;
        public final List<TopicSummary> fadingTopics;
        public final List<TopicSummary> emergedTopics;
        public final List<TopicSummary> coreTopics;

        public InterestEvolution(int totalClassifiedMentions,
                                 List<TopicSummary> topTopics,
                                 List<SeasonSlice> timeline,
                                 List<TopicSummary> risingTopics,
                                 List<TopicSummary> fadingTopics,
                                 List<TopicSummary> emergedTopics,
                                 List<TopicSummary> coreTopics) {
            this.totalClassifiedMentions = totalClassifiedMentions;
            this.topTopics = topTopics;
            this.timeline = timeline;
            this.risingTopics = risingTopics;
            this.fadingTopics = fadingTopics;
            this.emergedTopics = emergedTopics;
            this.coreTopics = coreTopics;
        }

        public boolean hasMeaningfulTopics() {
            return !topTopics.isEmpty() && totalClassifiedMentions >= 4;
        }

        public boolean hasEvolutionTimeline() {
            return timeline.size() >= 2;
        }
    }

    private static final List<TopicDef> DEFINITIONS = Collections.unmodifiableList(Arrays.asList(
        new TopicDef(
            "work_career", "💼",
            "Работа и проекты", "Work & Projects",
            new String[]{
                "работ", "проект", "дедлайн", "созвон", "задач", "клиент", "отчет", "релиз",
                "коллег", "офис", "митинг", "стендап", "оффер", "резюме", "собесед", "руковод",
                "бизнес", "контракт", "договор", "спринт", "бриф", "презентац",
                "project", "deadlin", "meeting", "client", "colleag", "career", "sprint", "standup", "business"
            },
            new String[]{"работа", "проекты", "созвон", "таска", "таски", "work", "job", "office", "offer", "task", "tasks"}
        ),
        new TopicDef(
            "tech_code", "💻",
            "Технологии и код", "Tech & Coding",
            new String[]{
                "программ", "разработ", "сервер", "скрипт", "алгоритм", "нейросет", "модел",
                "гитхаб", "коммит", "депло", "контейнер", "фронтенд", "бэкенд", "андроид",
                "айфон", "смартфон", "ноутбук", "компьютер", "браузер", "база", "запрос", "патч",
                "компиля", "отладк", "токен", "прокси", "шифрован",
                "develop", "server", "script", "github", "commit", "deploy", "backend", "frontend",
                "android", "python", "kotlin", "javascript", "typescript", "docker", "linux", "prompt", "neural"
            },
            new String[]{"код", "баг", "баги", "апи", "гит", "ии", "софт", "железо", "code", "bug", "bugs", "api", "git", "llm", "gpt", "sdk", "apk", "sql"}
        ),
        new TopicDef(
            "study_books", "📚",
            "Учёба, книги и наука", "Study, Books & Science",
            new String[]{
                "учеб", "экзамен", "лекци", "семинар", "курсов", "диплом", "универ", "студент",
                "препод", "зачет", "домашк", "учебник", "книг", "книжк", "глав", "автор", "стать",
                "исследован", "наук", "теори", "математ", "физик", "истори", "английск", "словарь",
                "universit", "lectur", "exam", "research", "scienc", "textbook", "chapter", "homework", "thesis"
            },
            new String[]{"пара", "пары", "вуз", "школа", "курс", "курсы", "книга", "книги", "чтение", "study", "book", "books", "school", "course", "essay"}
        ),
        new TopicDef(
            "music_sound", "🎧",
            "Музыка и звук", "Music & Sound",
            new String[]{
                "музык", "трек", "альбом", "плейлист", "исполнител", "концерт", "гитар", "барабан",
                "мелоди", "вокал", "наушник", "колонк", "спотифа", "припев", "куплет", "саундтрек", "ремикс",
                "playlist", "concert", "guitar", "melody", "headphon", "soundtrack", "spotify", "acoustic"
            },
            new String[]{"трек", "треки", "песня", "песни", "бит", "биты", "бас", "звук", "яндекс.музыка", "music", "song", "songs", "track", "tracks", "album", "band", "beat"}
        ),
        new TopicDef(
            "cinema_games", "🎬",
            "Кино, сериалы и игры", "Movies, Series & Games",
            new String[]{
                "фильм", "сериал", "кинотеатр", "аниме", "мульт", "режиссер", "сюжет", "трейлер",
                "эпизод", "стрим", "геймпл", "квест", "консол", "плейстейшн", "нинтендо", "персонаж", "турнир",
                "movie", "cinema", "series", "episode", "trailer", "anime", "gaming", "stream", "quest", "steam"
            },
            new String[]{"кино", "серия", "сезон", "игра", "игры", "катка", "катки", "босс", "скин", "стим", "film", "films", "show", "game", "games", "play", "gamer"}
        ),
        new TopicDef(
            "travel_city", "✈️",
            "Поездки и город", "Travel & City",
            new String[]{
                "поездк", "путешеств", "самолет", "аэропорт", "вокзал", "билет", "отел", "гостиниц",
                "чемодан", "отпуск", "каникул", "экскурси", "маршрут", "набережн", "прогулк", "метро",
                "автобус", "такси", "трасс", "границ", "паспорт",
                "travel", "flight", "airport", "ticket", "vacation", "holiday", "hotel", "route", "subway"
            },
            new String[]{"рейс", "море", "горы", "пляж", "виза", "поезд", "парк", "центр", "город", "trip", "tour", "sea", "beach", "train", "visa", "walk"}
        ),
        new TopicDef(
            "sport_health", "🏃",
            "Спорт и здоровье", "Sport & Wellbeing",
            new String[]{
                "трениров", "спортзал", "фитнес", "пробежк", "марафон", "бассейн", "велосипед",
                "растяжк", "мышц", "турник", "футбол", "баскетбол", "теннис", "здоровь", "самочувств",
                "витамин", "таблетк", "поликлиник", "анализ", "давлен", "температур", "режим",
                "workout", "fitness", "running", "marathon", "swimming", "cycling", "health", "doctor", "vitamin"
            },
            new String[]{"зал", "бег", "жим", "спорт", "матч", "йога", "сон", "врач", "шаги", "пульс", "gym", "run", "sport", "yoga", "sleep", "steps"}
        ),
        new TopicDef(
            "food_coffee", "☕",
            "Еда, кофе и гастрономия", "Food & Coffee",
            new String[]{
                "завтрак", "обед", "ужин", "рецепт", "готовк", "ресторан", "кофейн", "капучино",
                "эспрессо", "латте", "десерт", "выпечк", "пирог", "шоколад", "салат", "паст", "бургер",
                "шашлык", "пекарн", "доставк", "ингредиент", "вкусн",
                "breakfast", "dinner", "lunch", "coffee", "espresso", "latte", "restaur", "recipe", "cooking", "dessert"
            },
            new String[]{"кофе", "чай", "еда", "суп", "пицца", "суши", "роллы", "торт", "кафе", "сыр", "food", "tea", "cafe", "pizza", "sushi", "cake", "meal"}
        ),
        new TopicDef(
            "finance_shopping", "💳",
            "Финансы и покупки", "Finance & Shopping",
            new String[]{
                "финанс", "бюджет", "зарплат", "перевод", "оплат", "покупк", "скидк", "распродаж",
                "кэшбэк", "инвестиц", "валют", "кредит", "ипотек", "налог", "магазин", "маркетплейс",
                "корзин", "посылк", "курьер", "стоимост",
                "financ", "budget", "salary", "payment", "shopping", "discount", "invest", "market", "parcel", "courier"
            },
            new String[]{"деньги", "цена", "цены", "заказ", "карта", "счет", "чек", "рублей", "курс", "озон", "money", "price", "order", "card", "bank", "cash", "sale", "buy"}
        ),
        new TopicDef(
            "creative_design", "🎨",
            "Дизайн, фото и творчество", "Design, Photo & Creativity",
            new String[]{
                "дизайн", "интерфейс", "макет", "типограф", "палитр", "иллюстрац", "рисован",
                "фотограф", "камер", "объектив", "монтаж", "цветокор", "композиц", "вдохновен",
                "креатив", "эстетик", "обложк", "анимац", "рендер",
                "design", "interfac", "layout", "typograph", "palette", "illustrat", "photograph", "camera", "editing", "render"
            },
            new String[]{"фото", "кадр", "кадры", "цвет", "шрифт", "стиль", "арт", "скетч", "холст", "фигма", "photo", "shot", "color", "font", "style", "art", "figma"}
        ),
        new TopicDef(
            "home_family", "🏡",
            "Дом, семья и уют", "Home, Family & Pets",
            new String[]{
                "родител", "семей", "квартир", "комнат", "ремонт", "мебел", "интерьер", "уборк",
                "переезд", "сосед", "домашн", "питомец", "котик", "кошк", "собак", "щенок",
                "праздник", "подарок", "подарк", "елочк", "гирлянд",
                "family", "parent", "apartm", "kitchen", "renovat", "furnitur", "kitten", "puppy", "present"
            },
            new String[]{"дом", "семья", "мама", "папа", "брат", "сестра", "уют", "кот", "пес", "дача", "home", "mom", "dad", "cat", "dog", "cozy", "gift", "gifts"}
        ),
        new TopicDef(
            "social_events", "🥂",
            "Встречи, друзья и события", "Friends & Events",
            new String[]{
                "встреч", "выходн", "вечеринк", "празднован", "компани", "тусовк", "приглаш",
                "бронир", "суббот", "воскресень", "пятниц", "ночевать", "соберем", "посиделк",
                "weekend", "party", "hangout", "celebrat", "invitat", "friday", "saturday", "sunday", "together"
            },
            new String[]{"гости", "друзья", "планы", "вечер", "бар", "клуб", "туса", "др", "friends", "plans", "bar", "event", "events", "meet"}
        ),
        new TopicDef(
            "internet_culture", "🌐",
            "Интернет, мемы и соцсети", "Internet & Memes",
            new String[]{
                "мемас", "тикток", "инстагр", "твиттер", "реддит", "паблик", "канал", "подписч",
                "видос", "стрим", "стример", "блогер", "подкаст", "коммент", "алгоритм", "тренд",
                "ширпотр", "кринж", "вайб", "постирон", "интернет", "мессендж", "эстетик",
                "tiktok", "youtube", "reddit", "twitch", "twitter", "stream", "podcast", "viral", "thread"
            },
            new String[]{"мем", "мемы", "рилс", "шортс", "лайк", "репост", "пост", "тред", "чат", "meme", "memes", "vibe", "reels", "shorts"}
        ),
        new TopicDef(
            "photography", "📷",
            "Фотография и оптика", "Photography",
            new String[]{
                "фотограф", "объектив", "выдержк", "диафрагм", "пленк", "проявк", "полароид",
                "вспышк", "цифровик", "мыльниц", "штатив", "фокус", "экспозиц", "ретуш",
                "лайтрум", "фотошоп", "диджикам", "портрет", "пейзаж", "зеркалк", "видоискат",
                "aperture", "shutter", "digicam", "analog", "polaroid", "lightroom", "exposure", "portrait", "lens"
            },
            new String[]{"фотка", "фотки", "снимок", "снимки", "кадр", "зум", "исо", "iso", "raw", "35mm", "35мм", "kodak", "fujifilm"}
        ),
        new TopicDef(
            "tech_devices", "📱",
            "Гаджеты и техника", "Gadgets & Devices",
            new String[]{
                "айфон", "смартфон", "телефон", "макбук", "ноутбук", "планшет", "наушник", "зарядк",
                "аккумулятор", "батар", "видеокарт", "процессор", "монитор", "клавиатур", "мышк",
                "консол", "приставк", "прошивк", "динамик", "колонк", "роутер", "микрофон",
                "iphone", "macbook", "airpods", "laptop", "headphones", "battery", "charger", "console", "keyboard", "monitor"
            },
            new String[]{"гаджет", "айпад", "айпод", "ноут", "комп", "пк", "экран", "диск", "ssd", "gpu", "cpu", "usb", "nfc", "oled"}
        ),
        new TopicDef(
            "fashion_beauty", "🧥",
            "Одежда, стиль и образ", "Fashion & Style",
            new String[]{
                "одежд", "кроссовк", "куртк", "пальто", "рубашк", "свитер", "джинс", "футболк",
                "гардероб", "прическ", "стрижк", "макияж", "парфюм", "аромат", "косметик", "секонд",
                "винтажн", "шопинг", "примерк", "украшен", "аксессуар", "ботинк", "толстовк",
                "sneaker", "jacket", "outfit", "wardrobe", "perfume", "makeup", "skincare", "vintage", "thrift", "hoodie"
            },
            new String[]{"шмот", "лук", "образ", "обувь", "кеды", "худи", "сумка", "очки", "кольцо", "духи", "мода", "coat", "jeans", "boots"}
        ),
        new TopicDef(
            "psychology_mind", "🪞",
            "Психология и рефлексия", "Mind & Reflection",
            new String[]{
                "психолог", "терапи", "тревог", "выгоран", "настроен", "эмоци", "чувств", "переживан",
                "осознан", "рефлекс", "привычк", "мотивац", "дисциплин", "одиночеств", "усталост",
                "границ", "самооценк", "философ", "характер", "медитац", "интроверт", "мечт",
                "therapy", "anxiety", "burnout", "emotion", "mindful", "habit", "reflect", "journal", "philosophy"
            },
            new String[]{"душа", "мысли", "стресс", "покой", "смысл", "выбор", "страх", "надежда", "сны", "сон", "mood", "peace", "dream"}
        ),
        new TopicDef(
            "nature_auto", "🚗",
            "Природа, погода и дорога", "Nature & Drives",
            new String[]{
                "погод", "природ", "прогулк", "закат", "рассвет", "облак", "снегопад", "метел",
                "ливень", "мороз", "солнышк", "деревь", "машин", "автомоб", "водител", "бензин",
                "парковк", "пробк", "дорог", "трасс", "велосипед", "самокат", "растен", "цветы",
                "weather", "sunset", "sunrise", "nature", "forest", "driving", "highway", "bicycle", "autumn", "winter"
            },
            new String[]{"дождь", "снег", "ветер", "туман", "парк", "лес", "небо", "тачка", "руль", "фара", "шины", "авто", "rain", "snow", "car"}
        )
    ));

    private static final HashMap<String, TopicDef> BY_ID = new HashMap<>();
    private static final HashMap<String, TopicDef> EXACT_INDEX = new HashMap<>();

    static {
        for (TopicDef d : DEFINITIONS) {
            BY_ID.put(d.id, d);
            for (String ex : d.exactWords) {
                EXACT_INDEX.put(normalizeWord(ex), d);
            }
        }
    }

    /** Conversational filler, pronouns, particles & stop words excluded from semantic interest matching. */
    private static final LinkedHashSet<String> CONVERSATIONAL_NOISE = new LinkedHashSet<>(Arrays.asList(
        "привет", "здравствуй", "добрый", "доброе", "пока", "спасибо", "пожалуйста", "хорошо",
        "отлично", "ладно", "понял", "поняла", "думаю", "знаю", "хочу", "будет", "сегодня",
        "завтра", "вчера", "кстати", "вообще", "наверное", "конечно", "точно", "правда",
        "просто", "очень", "только", "когда", "потом", "сейчас", "нужно", "надо", "можно",
        "чтобы", "потому", "через", "после", "перед", "между", "всего", "всегда", "никогда",
        "hello", "thanks", "thank", "please", "today", "tomorrow", "yesterday", "maybe", "really", "great",
        "just", "very", "only", "about", "after", "before", "would", "could", "should", "there", "where", "which"
    ));

    public static List<TopicDef> allDefinitions() {
        return DEFINITIONS;
    }

    public static TopicDef byId(String id) {
        return BY_ID.get(id);
    }

    public static String normalizeWord(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String w = raw.trim().toLowerCase(Locale.ROOT).replace('ё', 'е').replace('’', '\'');
        while (w.length() > 0 && !Character.isLetterOrDigit(w.charAt(0))) {
            w = w.substring(1);
        }
        while (w.length() > 0 && !Character.isLetterOrDigit(w.charAt(w.length() - 1))) {
            w = w.substring(0, w.length() - 1);
        }
        return w;
    }

    /**
     * Classifies a single normalized word into a semantic {@link TopicDef}, or {@code null} if
     * the word does not cleanly belong to a concrete interest domain.
     */
    public static TopicDef classifyWord(String word) {
        final String w = normalizeWord(word);
        if (w.length() < 2 || w.length() > 34) {
            return null;
        }
        if (CONVERSATIONAL_NOISE.contains(w)) {
            return null;
        }
        final TopicDef exact = EXACT_INDEX.get(w);
        if (exact != null) {
            return exact;
        }
        if (w.length() < 4) {
            return null;
        }
        for (int i = 0, n = DEFINITIONS.size(); i < n; i++) {
            final TopicDef def = DEFINITIONS.get(i);
            for (String pref : def.prefixes) {
                if (w.startsWith(pref)) {
                    return def;
                }
            }
        }
        return null;
    }

    /**
     * Tokenizes a raw message text in a single pass and accumulates matched topic counts + sample words.
     */
    public static void accumulateTextTopics(String text,
                                            Map<String, Integer> topicCountsOut,
                                            Map<String, LinkedHashSet<String>> sampleWordsOut) {
        if (text == null || text.isEmpty()) {
            return;
        }
        final String lower = text.toLowerCase(Locale.ROOT).replace('ё', 'е');
        final StringBuilder sb = new StringBuilder(24);
        for (int i = 0, n = lower.length(); i <= n; i++) {
            final char ch = i < n ? lower.charAt(i) : ' ';
            if (Character.isLetter(ch) || (ch == '-' && sb.length() > 0) || (ch == '.' && sb.length() > 2)) {
                sb.append(ch);
            } else if (sb.length() > 0) {
                final String token = normalizeWord(sb.toString());
                sb.setLength(0);
                if (token.length() < 2 || token.startsWith("http") || token.startsWith("www")) {
                    continue;
                }
                final TopicDef matched = classifyWord(token);
                if (matched != null) {
                    final Integer prev = topicCountsOut.get(matched.id);
                    topicCountsOut.put(matched.id, prev == null ? 1 : prev + 1);
                    if (sampleWordsOut != null) {
                        LinkedHashSet<String> samples = sampleWordsOut.get(matched.id);
                        if (samples == null) {
                            samples = new LinkedHashSet<>();
                            sampleWordsOut.put(matched.id, samples);
                        }
                        if (samples.size() < 6 && token.length() >= 3) {
                            samples.add(token);
                        }
                    }
                }
            }
        }
    }

    /**
     * Builds the full year {@link InterestEvolution} from monthly topic counts {@code monthIndex -> topicId -> count}
     * and per-topic matched user words {@code topicId -> word -> count}.
     */
    public static InterestEvolution analyzeYearEvolution(Map<Integer, Map<String, Integer>> monthlyTopicCounts,
                                                         Map<String, Map<String, Integer>> topicWordFreqs) {
        final int topicN = DEFINITIONS.size();
        final int[][] matrix = new int[topicN][12];
        final Map<String, Integer> idToIdx = new HashMap<>();
        for (int i = 0; i < topicN; i++) {
            idToIdx.put(DEFINITIONS.get(i).id, i);
        }

        int grandTotal = 0;
        if (monthlyTopicCounts != null) {
            for (Map.Entry<Integer, Map<String, Integer>> me : monthlyTopicCounts.entrySet()) {
                final int m = me.getKey();
                if (m < 0 || m >= 12 || me.getValue() == null) continue;
                for (Map.Entry<String, Integer> te : me.getValue().entrySet()) {
                    final Integer idx = idToIdx.get(te.getKey());
                    final int cnt = te.getValue() != null ? te.getValue() : 0;
                    if (idx != null && cnt > 0) {
                        matrix[idx][m] += cnt;
                        grandTotal += cnt;
                    }
                }
            }
        }

        final List<TopicSummary> summaries = new ArrayList<>();
        if (grandTotal > 0) {
            for (int i = 0; i < topicN; i++) {
                int tot = 0;
                int activeMonths = 0;
                int h1 = 0;
                int h2 = 0;
                int peakM = 0;
                final int[] byM = new int[12];
                for (int m = 0; m < 12; m++) {
                    final int v = matrix[i][m];
                    byM[m] = v;
                    tot += v;
                    if (v > 0) activeMonths++;
                    if (m < 6) h1 += v; else h2 += v;
                    if (v > byM[peakM]) peakM = m;
                }
                if (tot < 2) {
                    continue;
                }
                final TopicDef def = DEFINITIONS.get(i);
                final int sharePct = Math.max(1, Math.round(tot * 100f / grandTotal));
                final List<String> topSamples = pickTopSamples(
                    topicWordFreqs != null ? topicWordFreqs.get(def.id) : null, 4);
                summaries.add(new TopicSummary(def, tot, sharePct, activeMonths, h1, h2, peakM, byM, topSamples));
            }
        }

        Collections.sort(summaries, new Comparator<TopicSummary>() {
            @Override
            public int compare(TopicSummary a, TopicSummary b) {
                return Integer.compare(b.totalCount, a.totalCount);
            }
        });

        // Quarterly / seasonal timeline (Q1 Jan-Mar, Q2 Apr-Jun, Q3 Jul-Sep, Q4 Oct-Dec)
        final String[] qRu = {
            "Зима и старт года (янв–мар)",
            "Весна (апр–июн)",
            "Лето (июл–сен)",
            "Осень и финал года (окт–дек)"
        };
        final String[] qEn = {
            "Winter & Q1 (Jan–Mar)",
            "Spring & Q2 (Apr–Jun)",
            "Summer & Q3 (Jul–Sep)",
            "Autumn & Year-End (Oct–Dec)"
        };
        final List<SeasonSlice> timeline = new ArrayList<>();
        for (int q = 0; q < 4; q++) {
            final int mStart = q * 3;
            int bestIdx = -1;
            int bestCnt = 0;
            int secondIdx = -1;
            int secondCnt = 0;
            int qTotal = 0;
            for (int t = 0; t < topicN; t++) {
                final int c = matrix[t][mStart] + matrix[t][mStart + 1] + matrix[t][mStart + 2];
                qTotal += c;
                if (c > bestCnt) {
                    secondIdx = bestIdx;
                    secondCnt = bestCnt;
                    bestIdx = t;
                    bestCnt = c;
                } else if (c > secondCnt) {
                    secondIdx = t;
                    secondCnt = c;
                }
            }
            if (bestIdx >= 0 && bestCnt >= 2) {
                timeline.add(new SeasonSlice(
                    q, qRu[q], qEn[q],
                    DEFINITIONS.get(bestIdx),
                    bestCnt,
                    (secondIdx >= 0 && secondCnt >= 2) ? DEFINITIONS.get(secondIdx) : null,
                    qTotal
                ));
            }
        }

        final List<TopicSummary> rising = new ArrayList<>();
        final List<TopicSummary> fading = new ArrayList<>();
        final List<TopicSummary> emerged = new ArrayList<>();
        final List<TopicSummary> core = new ArrayList<>();

        for (TopicSummary ts : summaries) {
            if (ts.activeMonths >= 4 || (ts.h1Count >= 3 && ts.h2Count >= 3 && Math.abs(ts.h2GrowthPercent()) <= 45)) {
                core.add(ts);
            }
            if (ts.h1Count <= 1 && ts.h2Count >= 4) {
                emerged.add(ts);
            } else if (ts.h2Count >= 4 && ts.h2Count > ts.h1Count && ts.h2GrowthPercent() >= 35) {
                rising.add(ts);
            } else if (ts.h1Count >= 4 && ts.h1Count > ts.h2Count && ts.h2GrowthPercent() <= -35) {
                fading.add(ts);
            }
        }

        Collections.sort(rising, new Comparator<TopicSummary>() {
            @Override
            public int compare(TopicSummary a, TopicSummary b) {
                return Integer.compare(b.h2Count - b.h1Count, a.h2Count - a.h1Count);
            }
        });
        Collections.sort(fading, new Comparator<TopicSummary>() {
            @Override
            public int compare(TopicSummary a, TopicSummary b) {
                return Integer.compare(b.h1Count - b.h2Count, a.h1Count - a.h2Count);
            }
        });

        return new InterestEvolution(
            grandTotal,
            trimList(summaries, 8),
            timeline,
            trimList(rising, 3),
            trimList(fading, 3),
            trimList(emerged, 3),
            trimList(core, 3)
        );
    }

    private static List<String> pickTopSamples(Map<String, Integer> freq, int limit) {
        if (freq == null || freq.isEmpty()) {
            return Collections.emptyList();
        }
        final List<Map.Entry<String, Integer>> list = new ArrayList<>(freq.entrySet());
        Collections.sort(list, new Comparator<Map.Entry<String, Integer>>() {
            @Override
            public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                final int cmp = Integer.compare(b.getValue(), a.getValue());
                return cmp != 0 ? cmp : a.getKey().compareTo(b.getKey());
            }
        });
        final List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(limit, list.size()); i++) {
            out.add(list.get(i).getKey());
        }
        return out;
    }

    private static <T> List<T> trimList(List<T> list, int max) {
        if (list.size() <= max) {
            return list;
        }
        return new ArrayList<>(list.subList(0, max));
    }
}
