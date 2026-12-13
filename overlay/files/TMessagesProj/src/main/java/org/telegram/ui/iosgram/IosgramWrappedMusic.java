package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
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

/**
 * Multi-source music & band-mention analyzer for iOSgram Year in Review.
 *
 * <p>Splits music into clear, human-readable categories:
 * <ul>
 *   <li><b>Profile &amp; Liked:</b> tracks curated on the user's Telegram profile or marked ♥ in Liked;</li>
 *   <li><b>Shared in Chats:</b> audio tracks sent by the user in chats / Saved Messages;</li>
 *   <li><b>Player Listens:</b> tracks played inside the iOSgram music player;</li>
 *   <li><b>Mentioned Bands &amp; Artists:</b> bands/artists written about in message text;</li>
 *   <li><b>Top Genres:</b> synthesized from ID3 metadata, built-in 260+ artist catalog, and cached iTunes API genres.</li>
 * </ul>
 */
public final class IosgramWrappedMusic {

    private IosgramWrappedMusic() {
    }

    public static final int SOURCE_PLAYER_LISTEN = 1; // In-app player plays
    public static final int SOURCE_LIKED_TRACK = 2;   // Heart-liked tracks in iOSgram player
    public static final int SOURCE_PROFILE_MUSIC = 3; // User's own Telegram profile saved music
    public static final int SOURCE_CHAT_AUDIO = 4;    // Music files sent by user in chats / Saved Messages
    public static final int SOURCE_SAF_LOCAL = 5;     // Local device folder connected via SAF

    // Canonical genre IDs localized at presentation time
    private static final String G_ALT_METAL = "alt_metal";
    private static final String G_ROCK = "rock";
    private static final String G_POST_PUNK = "post_punk";
    private static final String G_INDIE = "indie";
    private static final String G_ELECTRONIC = "electronic";
    private static final String G_HIPHOP = "hiphop";
    private static final String G_POP = "pop";
    private static final String G_RNB = "rnb";
    private static final String G_CLASSICAL = "classical";
    private static final String G_JAZZ = "jazz";

    private static final class ArtistCatalogEntry {
        final String canonicalName;
        final String genreCode;
        final boolean safeSingleWordMatch;

        ArtistCatalogEntry(String canonicalName, String genreCode, boolean safeSingleWordMatch) {
            this.canonicalName = canonicalName;
            this.genreCode = genreCode;
            this.safeSingleWordMatch = safeSingleWordMatch;
        }
    }

    private static final Map<String, ArtistCatalogEntry> ARTIST_ALIAS_MAP = new HashMap<>();
    private static final List<Map.Entry<String, ArtistCatalogEntry>> MULTIWORD_ALIASES = new ArrayList<>();
    private static final Set<String> MUSIC_CONTEXT_HINTS = new HashSet<>(Arrays.asList(
        "трек", "треки", "песня", "песни", "песню", "альбом", "группа", "группу", "группы",
        "слушаю", "слушать", "послушай", "концерт", "клип", "плейлист", "гитара", "рифф",
        "припев", "куплет", "вокал", "бас", "ударные", "винил", "наушниках", "музыка", "музон",
        "track", "song", "album", "band", "listen", "listening", "playlist", "concert", "live"
    ));
    private static final Set<String> AMBIGUOUS_COMMON_WORDS = new HashSet<>(Arrays.asList(
        "кино", "сплин", "нервы", "хаски", "лица", "трек", "звук", "день", "ночь", "свет",
        "тень", "мир", "дом", "лес", "снег", "дождь", "ветер", "море", "небо", "время",
        "кости", "кожа", "кровь", "любовь", "юность", "весна", "лето", "осень", "зима",
        "queen", "kiss", "tool", "muse", "blur", "cure", "bones", "future", "weeknd",
        "bush", "live", "ride", "low", "wire", "hole", "cake", "heart", "wings", "cream",
        "bread", "train", " Keane", "lamb", "swans", "sleep", "death", "ghost", "brand", "faces"
    ));

    static {
        // Alt-Metal / Nu-Metal / Heavy Rock
        reg("Deftones", G_ALT_METAL, true, "deftones", "дефтонс", "дефтонес", "чино морено", "chino moreno");
        reg("Crosses (†††)", G_ALT_METAL, false, "crosses");
        reg("Korn", G_ALT_METAL, true, "korn", "корн");
        reg("Slipknot", G_ALT_METAL, true, "slipknot", "слипкнот", "слипнот");
        reg("System of a Down", G_ALT_METAL, true, "system of a down", "soad", "систем оф э даун");
        reg("Linkin Park", G_ALT_METAL, true, "linkin park", "линкин парк");
        reg("Limp Bizkit", G_ALT_METAL, true, "limp bizkit", "лимп бизкит");
        reg("Evanescence", G_ALT_METAL, true, "evanescence", "эванесенс");
        reg("Bring Me The Horizon", G_ALT_METAL, true, "bring me the horizon", "bmth", "бринг ми зе хорайзон");
        reg("Rammstein", G_ALT_METAL, true, "rammstein", "раммштайн", "рамштайн");
        reg("Type O Negative", G_ALT_METAL, true, "type o negative", "тайп о негатив");
        reg("Loathe", G_ALT_METAL, true, "loathe");
        reg("Spiritbox", G_ALT_METAL, true, "spiritbox", "спиритбокс");
        reg("Bad Omens", G_ALT_METAL, true, "bad omens");
        reg("Architects", G_ALT_METAL, false, "architects");
        reg("Sleep Token", G_ALT_METAL, true, "sleep token", "слип токен");
        reg("Metallica", G_ALT_METAL, true, "metallica", "металлика");
        reg("Pantera", G_ALT_METAL, true, "pantera", "пантера");
        reg("Megadeth", G_ALT_METAL, true, "megadeth", "мегадет");
        reg("Slayer", G_ALT_METAL, true, "slayer", "слэйер");
        reg("Black Sabbath", G_ALT_METAL, true, "black sabbath", "оззи осборн", "ozzy osbourne");
        reg("Iron Maiden", G_ALT_METAL, true, "iron maiden", "айрон мейден");
        reg("Gojira", G_ALT_METAL, true, "gojira", "годжира");
        reg("Tool", G_ALT_METAL, false, "tool", "a perfect circle");
        reg("Nine Inch Nails", G_ALT_METAL, true, "nine inch nails");
        reg("Marilyn Manson", G_ALT_METAL, true, "marilyn manson", "мэрилин мэнсон", "мэнсон");
        reg("Rob Zombie", G_ALT_METAL, true, "rob zombie");
        reg("Mudvayne", G_ALT_METAL, true, "mudvayne");
        reg("Static-X", G_ALT_METAL, true, "static-x");
        reg("Papa Roach", G_ALT_METAL, true, "papa roach", "папа роуч");
        reg("Disturbed", G_ALT_METAL, false, "disturbed");
        reg("Three Days Grace", G_ALT_METAL, true, "three days grace", "три дейс грейс");
        reg("Breaking Benjamin", G_ALT_METAL, true, "breaking benjamin");
        reg("Skillet", G_ALT_METAL, true, "skillet", "скиллет");
        reg("Bullet For My Valentine", G_ALT_METAL, true, "bullet for my valentine", "bfmv");
        reg("Avenged Sevenfold", G_ALT_METAL, true, "avenged sevenfold", "a7x");
        reg("Pierce The Veil", G_ALT_METAL, true, "pierce the veil");
        reg("Flymore", G_ALT_METAL, true, "flymore", "флаймор");
        reg("Психея", G_ALT_METAL, true, "психея", "психеи", "психею");
        reg("[AMATORY]", G_ALT_METAL, true, "[amatory]", "amatory", "аматори");
        reg("Jane Air", G_ALT_METAL, true, "jane air", "джейн эйр");
        reg("Stigmata", G_ALT_METAL, true, "stigmata", "стигмата");
        reg("Слот", G_ALT_METAL, false, "слот");
        reg("7раса", G_ROCK, true, "7раса", "7 раса");
        reg("Оригами", G_ROCK, false, "оригами");

        // Grunge / Classic & Alt Rock
        reg("Nirvana", G_ROCK, true, "nirvana", "нирвана", "курт кобейн", "kurt cobain");
        reg("Alice in Chains", G_ROCK, true, "alice in chains", "элис ин чейнс");
        reg("Soundgarden", G_ROCK, true, "soundgarden");
        reg("Pearl Jam", G_ROCK, true, "pearl jam");
        reg("Foo Fighters", G_ROCK, true, "foo fighters");
        reg("The Smashing Pumpkins", G_ROCK, true, "smashing pumpkins");
        reg("My Chemical Romance", G_ROCK, true, "my chemical romance", "май кемикал романс");
        reg("Green Day", G_ROCK, true, "green day", "грин дей");
        reg("Blink-182", G_ROCK, true, "blink-182", "blink 182");
        reg("The Offspring", G_ROCK, true, "the offspring", "offspring");
        reg("Sum 41", G_ROCK, true, "sum 41");
        reg("Paramore", G_ROCK, true, "paramore", "парамор");
        reg("Muse", G_ROCK, false, "muse", "мьюз");
        reg("Placebo", G_ROCK, true, "placebo", "пласибо");
        reg("Queen", G_ROCK, false, "queen", "фредди меркьюри");
        reg("Pink Floyd", G_ROCK, true, "pink floyd", "пинк флойд");
        reg("Led Zeppelin", G_ROCK, true, "led zeppelin", "лед зеппелин");
        reg("Red Hot Chili Peppers", G_ROCK, true, "red hot chili peppers", "rhcp");
        reg("Король и Шут", G_ROCK, true, "король и шут", "киш");
        reg("Земфира", G_ROCK, true, "земфира", "земфиру", "земфиры");
        reg("Сплин", G_ROCK, false, "сплин");
        reg("Би-2", G_ROCK, true, "би-2");
        reg("Мумий Тролль", G_ROCK, true, "мумий тролль");
        reg("Агата Кристи", G_ROCK, true, "агата кристи");
        reg("Наутилус Помпилиус", G_ROCK, true, "наутилус помпилиус");
        reg("Порнофильмы", G_ROCK, true, "порнофильмы");
        reg("Три дня дождя", G_ROCK, true, "три дня дождя");

        // Shoegaze / Post-Punk / Goth / Coldwave
        reg("Slowdive", G_POST_PUNK, true, "slowdive", "слоудайв");
        reg("My Bloody Valentine", G_POST_PUNK, true, "my bloody valentine", "mbv");
        reg("Cocteau Twins", G_POST_PUNK, true, "cocteau twins");
        reg("Whirr", G_POST_PUNK, true, "whirr");
        reg("Duster", G_POST_PUNK, true, "duster");
        reg("Have a Nice Life", G_POST_PUNK, true, "have a nice life");
        reg("The Cure", G_POST_PUNK, true, "the cure");
        reg("The Smiths", G_POST_PUNK, true, "the smiths", "моррисси", "morrissey");
        reg("Joy Division", G_POST_PUNK, true, "joy division", "джой дивижн");
        reg("New Order", G_POST_PUNK, true, "new order");
        reg("Depeche Mode", G_POST_PUNK, true, "depeche mode", "депеш мод");
        reg("Bauhaus", G_POST_PUNK, true, "bauhaus");
        reg("Molchat Doma", G_POST_PUNK, true, "molchat doma", "молчат дома");
        reg("Кино", G_POST_PUNK, false, "кино", "виктор цой");
        reg("Гражданская Оборона", G_POST_PUNK, true, "гражданская оборона", "егор летов");
        reg("Перемотка", G_POST_PUNK, true, "перемотка");
        reg("Буерак", G_POST_PUNK, true, "буерак");
        reg("Дурной Вкус", G_POST_PUNK, true, "дурной вкус");
        reg("Ploho", G_POST_PUNK, true, "ploho");
        reg("Увула", G_POST_PUNK, true, "увула");
        reg("Черниковская Хата", G_POST_PUNK, true, "черниковская хата");

        // Indie / Dream Pop / Alt
        reg("Radiohead", G_INDIE, true, "radiohead", "радиохед", "том йорк", "thom yorke");
        reg("Arctic Monkeys", G_INDIE, true, "arctic monkeys", "арктик манкис");
        reg("The Strokes", G_INDIE, true, "the strokes");
        reg("Interpol", G_INDIE, true, "interpol");
        reg("Gorillaz", G_INDIE, true, "gorillaz", "гориллаз");
        reg("Oasis", G_INDIE, true, "oasis", "оазис");
        reg("The Neighbourhood", G_INDIE, true, "the neighbourhood", "the nbhd");
        reg("Lana Del Rey", G_INDIE, true, "lana del rey", "лана дель рей", "лану дель рей");
        reg("Mitski", G_INDIE, true, "mitski", "митски");
        reg("Cigarettes After Sex", G_INDIE, true, "cigarettes after sex");
        reg("Beach House", G_INDIE, true, "beach house");
        reg("Tame Impala", G_INDIE, true, "tame impala", "тейм импала");
        reg("Mac DeMarco", G_INDIE, true, "mac demarco", "мак демарко");
        reg("TV Girl", G_INDIE, true, "tv girl");
        reg("Alex G", G_INDIE, true, "alex g");
        reg("Phoebe Bridgers", G_INDIE, true, "phoebe bridgers");
        reg("Pixies", G_INDIE, true, "pixies", "пиксис");
        reg("Sonic Youth", G_INDIE, true, "sonic youth");
        reg("Weezer", G_INDIE, true, "weezer");
        reg("Twenty One Pilots", G_INDIE, true, "twenty one pilots");
        reg("Pyrokinesis", G_INDIE, true, "pyrokinesis", "пирокинезис");
        reg("Кишлак", G_INDIE, true, "кишлак", "апфс", "автостопом по фазе сна");
        reg("Полматери", G_ROCK, true, "полматери");
        reg("МУККА", G_ROCK, true, "мукка");
        reg("Дора", G_POP, true, "дора", "дору");
        reg("Джизус", G_ROCK, true, "джизус");
        reg("Электрофорез", G_POST_PUNK, true, "электрофорез");
        reg("Свидетельство о Смерти", G_POST_PUNK, true, "свидетельство о смерти");
        reg("mzlff", G_HIPHOP, true, "mzlff", "мазелов");
        reg("Lida", G_ELECTRONIC, true, "lida", "лида");
        reg("GONE.Fludd", G_HIPHOP, true, "gone.fludd", "гонфлад");
        reg("LOVV66", G_HIPHOP, true, "lovv66");
        reg("Toxi$", G_HIPHOP, true, "toxi$");
        reg("Markul", G_HIPHOP, true, "markul", "маркул");
        reg("Mayot", G_HIPHOP, true, "mayot", "майот");
        reg("Пошлая Молли", G_INDIE, true, "пошлая молли");
        reg("Сироткин", G_INDIE, true, "сироткин");
        reg("Дайте танк (!)", G_INDIE, true, "дайте танк");
        reg("ssshhhiiittt!", G_INDIE, true, "ssshhhiiittt");
        reg("Нервы", G_INDIE, false, "нервы");
        reg("Монеточка", G_INDIE, true, "монеточка", "монеточку");
        reg("Noize MC", G_INDIE, true, "noize mc", "нойз мс");

        // Electronic / Witch House / Hyperpop
        reg("Crystal Castles", G_ELECTRONIC, true, "crystal castles", "кристал каслс");
        reg("IC3PEAK", G_ELECTRONIC, true, "ic3peak", "айспик");
        reg("Grimes", G_ELECTRONIC, true, "grimes", "граймс");
        reg("Pastel Ghost", G_ELECTRONIC, true, "pastel ghost");
        reg("Mareux", G_ELECTRONIC, true, "mareux");
        reg("Mr.Kitty", G_ELECTRONIC, true, "mr.kitty", "mr kitty");
        reg("Sidewalks and Skeletons", G_ELECTRONIC, true, "sidewalks and skeletons");
        reg("Crim3s", G_ELECTRONIC, true, "crim3s");
        reg("The Prodigy", G_ELECTRONIC, true, "the prodigy", "prodigy", "продиджи");
        reg("Daft Punk", G_ELECTRONIC, true, "daft punk", "дафт панк");
        reg("Aphex Twin", G_ELECTRONIC, true, "aphex twin", "афекс твин");
        reg("Massive Attack", G_ELECTRONIC, true, "massive attack");
        reg("Portishead", G_ELECTRONIC, true, "portishead", "портисхед");
        reg("Björk", G_ELECTRONIC, true, "bjork", "björk", "бьорк");
        reg("Gesaffelstein", G_ELECTRONIC, true, "gesaffelstein");
        reg("Charli XCX", G_ELECTRONIC, true, "charli xcx", "чарли xcx");
        reg("100 gecs", G_ELECTRONIC, true, "100 gecs");
        reg("Skrillex", G_ELECTRONIC, true, "skrillex", "скрилекс");
        reg("Fred again..", G_ELECTRONIC, true, "fred again");
        reg("DVRST", G_ELECTRONIC, true, "dvrst");
        reg("Kordhell", G_ELECTRONIC, true, "kordhell");

        // Hip-Hop / Cloud Rap / R&B
        reg("Kanye West", G_HIPHOP, true, "kanye west", "kanye", "канье уэст", "канье");
        reg("Kendrick Lamar", G_HIPHOP, true, "kendrick lamar", "кендрик ламар", "кендрик");
        reg("Travis Scott", G_HIPHOP, true, "travis scott", "трэвис скотт");
        reg("Playboi Carti", G_HIPHOP, true, "playboi carti", "плейбой карти", "карти");
        reg("A$AP Rocky", G_HIPHOP, true, "asap rocky", "a$ap rocky", "асап роки");
        reg("Tyler, The Creator", G_HIPHOP, true, "tyler, the creator", "tyler the creator");
        reg("Frank Ocean", G_RNB, true, "frank ocean", "фрэнк оушен");
        reg("The Weeknd", G_RNB, true, "the weeknd", "уикенд");
        reg("Drake", G_HIPHOP, true, "drake", "дрейк");
        reg("Eminem", G_HIPHOP, true, "eminem", "эминем");
        reg("MF DOOM", G_HIPHOP, true, "mf doom");
        reg("$uicideboy$", G_HIPHOP, true, "$uicideboy$", "suicideboys", "суисайдбойз");
        reg("BONES", G_HIPHOP, false, "bones", "боунс");
        reg("Lil Peep", G_HIPHOP, true, "lil peep", "лил пип");
        reg("XXXTentacion", G_HIPHOP, true, "xxxtentacion", "тентасьон");
        reg("Juice WRLD", G_HIPHOP, true, "juice wrld");
        reg("Bladee", G_HIPHOP, true, "bladee", "блейди");
        reg("Yung Lean", G_HIPHOP, true, "yung lean", "янг лин");
        reg("Sematary", G_HIPHOP, true, "sematary");
        reg("Yeat", G_HIPHOP, true, "yeat");
        reg("Скриптонит", G_HIPHOP, true, "скриптонит", "скриптонита");
        reg("Pharaoh", G_HIPHOP, true, "pharaoh", "фараон");
        reg("Saluki", G_HIPHOP, true, "saluki", "салуки");
        reg("Boulevard Depo", G_HIPHOP, true, "boulevard depo", "бульвар депо");
        reg("Хаски", G_HIPHOP, false, "хаски");
        reg("Oxxxymiron", G_HIPHOP, true, "oxxxymiron", "оксимирон");
        reg("Kizaru", G_HIPHOP, true, "kizaru", "кизару");
        reg("Big Baby Tape", G_HIPHOP, true, "big baby tape");
        reg("OG Buda", G_HIPHOP, true, "og buda");
        reg("Kai Angel", G_HIPHOP, true, "kai angel", "кай энджел");
        reg("9mice", G_HIPHOP, true, "9mice");
        reg("Friendly Thug 52 NGG", G_HIPHOP, true, "friendly thug");
        reg("ATL", G_HIPHOP, true, "atl");
        reg("ЛСП", G_HIPHOP, true, "лсп");
        reg("Кровосток", G_HIPHOP, true, "кровосток");
        reg("Miyagi", G_HIPHOP, true, "miyagi", "мияги");
        reg("Баста", G_HIPHOP, true, "баста");

        // Pop / K-Pop
        reg("Billie Eilish", G_POP, true, "billie eilish", "билли айлиш");
        reg("Taylor Swift", G_POP, true, "taylor swift", "тейлор свифт");
        reg("Lady Gaga", G_POP, true, "lady gaga", "леди гага");
        reg("Ariana Grande", G_POP, true, "ariana grande", "ариана гранде");
        reg("Dua Lipa", G_POP, true, "dua lipa", "дуа липа");
        reg("Olivia Rodrigo", G_POP, true, "olivia rodrigo");
        reg("Sabrina Carpenter", G_POP, true, "sabrina carpenter");
        reg("Chappell Roan", G_POP, true, "chappell roan");
        reg("Lorde", G_POP, true, "lorde");
        reg("Rihanna", G_POP, true, "rihanna", "рианна");
        reg("Adele", G_POP, true, "adele", "адель");
        reg("Måneskin", G_ROCK, true, "maneskin", "måneskin", "манескин");
        reg("Coldplay", G_POP, true, "coldplay", "колдплей");
        reg("BTS", G_POP, true, "bts");
        reg("BLACKPINK", G_POP, true, "blackpink", "блэкпинк");
        reg("Stray Kids", G_POP, true, "stray kids", "стрей кидс");
        reg("NewJeans", G_POP, true, "newjeans");
        reg("t.A.T.u.", G_POP, true, "t.a.t.u.");
    }

    private static void reg(String canonical, String genreCode, boolean safeSingle, String... aliases) {
        final String cleanCanon = canonical.trim();
        final ArtistCatalogEntry entry = new ArtistCatalogEntry(cleanCanon, genreCode, safeSingle);
        for (String raw : aliases) {
            if (raw == null) continue;
            final String norm = raw.trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
            if (norm.isEmpty()) continue;
            ARTIST_ALIAS_MAP.put(norm, entry);
            if (norm.indexOf(' ') > 0) {
                MULTIWORD_ALIASES.add(new java.util.AbstractMap.SimpleImmutableEntry<>(norm, entry));
            }
        }
    }

    public static String sourceBadge(int sourceType, boolean ru) {
        switch (sourceType) {
            case SOURCE_PLAYER_LISTEN:
                return ru ? "Плеер" : "Player";
            case SOURCE_LIKED_TRACK:
                return ru ? "Любимые" : "Liked";
            case SOURCE_PROFILE_MUSIC:
                return ru ? "Профиль" : "Profile";
            case SOURCE_CHAT_AUDIO:
                return ru ? "В чатах" : "In chats";
            case SOURCE_SAF_LOCAL:
                return ru ? "На устройстве" : "On device";
            default:
                return ru ? "Медиатека" : "Library";
        }
    }

    public static String genreDisplayLabel(String codeOrRaw, boolean ru) {
        if (codeOrRaw == null || codeOrRaw.trim().isEmpty()) return "";
        final String low = codeOrRaw.trim().toLowerCase(Locale.ROOT);
        switch (low) {
            case G_ALT_METAL:
                return ru ? "Альт-метал и ню-метал" : "Alt-Metal & Nu-Metal";
            case G_ROCK:
                return ru ? "Рок и гранж" : "Rock & Grunge";
            case G_POST_PUNK:
                return ru ? "Шугейз и пост-панк" : "Shoegaze & Post-Punk";
            case G_INDIE:
                return ru ? "Инди и альтернатива" : "Indie & Alternative";
            case G_ELECTRONIC:
                return ru ? "Электроника и витч-хаус" : "Electronic & Witch House";
            case G_HIPHOP:
                return ru ? "Хип-хоп и рэп" : "Hip-Hop & Rap";
            case G_RNB:
                return ru ? "R&B и соул" : "R&B & Soul";
            case G_POP:
                return ru ? "Поп" : "Pop";
            case G_CLASSICAL:
                return ru ? "Неоклассика и инструментал" : "Classical & Instrumental";
            case G_JAZZ:
                return ru ? "Джаз и лоу-фай" : "Jazz & Lo-Fi";
            default:
                return normalizeExternalGenre(codeOrRaw, ru);
        }
    }

    /** Maps raw ID3 or Apple Music / iTunes primaryGenreName into clean human Russian/English labels. */
    public static String normalizeExternalGenre(String raw, boolean ru) {
        if (raw == null) return "";
        final String c = cleanText(raw);
        if (c.isEmpty() || c.length() > 42) return "";
        final String low = c.toLowerCase(Locale.ROOT);
        if (low.equals("other") || low.equals("unknown") || low.equals("другое")
            || low.equals("music") || low.equals("музыка") || low.matches("^\\(?\\d+\\)?$")) {
            return "";
        }
        if (low.contains("nu metal") || low.contains("nu-metal") || low.contains("alt-metal")
            || low.contains("metal") || low.contains("метал") || low.contains("hardcore") || low.contains("metalcore")) {
            return ru ? "Альт-метал и тяжёлый звук" : "Metal & Heavy";
        }
        if (low.contains("shoegaze") || low.contains("post-punk") || low.contains("пост-панк")
            || low.contains("шугейз") || low.contains("new wave") || low.contains("goth")) {
            return ru ? "Шугейз и пост-панк" : "Shoegaze & Post-Punk";
        }
        if (low.contains("grunge") || low.contains("hard rock") || low.contains("punk") || low.contains("панк")
            || low.equals("rock") || low.equals("рок") || low.contains("русский рок")) {
            return ru ? "Рок и гранж" : "Rock & Grunge";
        }
        if (low.contains("indie") || low.contains("alternative") || low.contains("альтернатив") || low.contains("инди")) {
            return ru ? "Инди и альтернатива" : "Indie & Alternative";
        }
        if (low.contains("hip-hop") || low.contains("hip hop") || low.contains("rap") || low.contains("рэп") || low.contains("хип-хоп")) {
            return ru ? "Хип-хоп и рэп" : "Hip-Hop & Rap";
        }
        if (low.contains("electronic") || low.contains("dance") || low.contains("house") || low.contains("techno")
            || low.contains("witch") || low.contains("phonk") || low.contains("электрон")) {
            return ru ? "Электроника" : "Electronic";
        }
        if (low.contains("r&b") || low.contains("soul") || low.contains("соул")) {
            return ru ? "R&B и соул" : "R&B & Soul";
        }
        if (low.contains("classical") || low.contains("soundtrack") || low.contains("score") || low.contains("классик")) {
            return ru ? "Саундтреки и неоклассика" : "Soundtrack & Classical";
        }
        if (low.contains("jazz") || low.contains("lofi") || low.contains("lo-fi") || low.contains("джаз")) {
            return ru ? "Джаз и лоу-фай" : "Jazz & Lo-Fi";
        }
        if (low.contains("pop") || low.contains("k-pop") || low.contains("поп")) {
            return ru ? "Поп" : "Pop";
        }
        return Character.toUpperCase(c.charAt(0)) + c.substring(1);
    }

    /** Exact allowlist membership used before an audio title/artist may leave the device as public-catalog metadata. */
    public static boolean isKnownCatalogArtist(String artist) {
        if (artist == null || artist.trim().isEmpty()) return false;
        final String key = normalizeArtistKey(artist);
        if (ARTIST_ALIAS_MAP.containsKey(key)) return true;
        for (Map.Entry<String, ArtistCatalogEntry> entry : MULTIWORD_ALIASES) {
            if (key.equals(entry.getKey())) return true;
        }
        return false;
    }

    public static String inferGenreForArtist(String artist, String rawId3Genre, Map<String, String> apiGenreCache, boolean ru) {
        if (artist != null && !artist.trim().isEmpty()) {
            final String normKey = normalizeArtistKey(artist);
            final ArtistCatalogEntry cat = ARTIST_ALIAS_MAP.get(normKey);
            if (cat != null) {
                return genreDisplayLabel(cat.genreCode, ru);
            }
            for (Map.Entry<String, ArtistCatalogEntry> me : MULTIWORD_ALIASES) {
                if (normKey.contains(me.getKey())) {
                    return genreDisplayLabel(me.getValue().genreCode, ru);
                }
            }
            if (apiGenreCache != null) {
                final String apiGenre = apiGenreCache.get(normKey);
                if (apiGenre != null && !apiGenre.isEmpty()) {
                    final String mapped = normalizeExternalGenre(apiGenre, ru);
                    if (!mapped.isEmpty()) return mapped;
                }
            }
        }
        return normalizeExternalGenre(rawId3Genre, ru);
    }

    /**
     * Scans a user-written text message for mentions of known bands/artists (both multi-word and unambiguous single-word).
     */
    public static void extractArtistMentionsFromText(String text, Map<String, String> userKnownArtistsByNormKey,
                                                     Map<String, Integer> outDisplayCounts) {
        if (text == null || text.length() < 3 || outDisplayCounts == null) return;
        final String low = text.toLowerCase(Locale.ROOT).replace('ё', 'е');
        final Set<String> matchedInMsg = new HashSet<>();

        // 1. Check multi-word aliases with word boundaries
        for (Map.Entry<String, ArtistCatalogEntry> me : MULTIWORD_ALIASES) {
            final String phrase = me.getKey();
            if (containsWholePhrase(low, phrase)) {
                final String canon = me.getValue().canonicalName;
                if (matchedInMsg.add(canon)) {
                    final Integer prev = outDisplayCounts.get(canon);
                    outDisplayCounts.put(canon, (prev == null ? 0 : prev) + 1);
                }
            }
        }

        // 2. Tokenize words and check single-word catalog + user's own music library artists
        final List<String> tokens = tokenizeWords(low);
        boolean hasMusicContext = false;
        for (String tk : tokens) {
            if (MUSIC_CONTEXT_HINTS.contains(tk)) {
                hasMusicContext = true;
                break;
            }
        }
        for (String tk : tokens) {
            if (tk.length() < 3) continue;
            final ArtistCatalogEntry entry = ARTIST_ALIAS_MAP.get(tk);
            if (entry != null && (entry.safeSingleWordMatch || hasMusicContext)) {
                if (matchedInMsg.add(entry.canonicalName)) {
                    final Integer prev = outDisplayCounts.get(entry.canonicalName);
                    outDisplayCounts.put(entry.canonicalName, (prev == null ? 0 : prev) + 1);
                }
                continue;
            }
            if (userKnownArtistsByNormKey != null && tk.length() >= 4 && !AMBIGUOUS_COMMON_WORDS.contains(tk)) {
                final String userArtist = userKnownArtistsByNormKey.get(tk);
                if (userArtist != null && matchedInMsg.add(userArtist)) {
                    final Integer prev = outDisplayCounts.get(userArtist);
                    outDisplayCounts.put(userArtist, (prev == null ? 0 : prev) + 1);
                }
            }
        }

        // 3. Multi-word user library artists
        if (userKnownArtistsByNormKey != null) {
            for (Map.Entry<String, String> ue : userKnownArtistsByNormKey.entrySet()) {
                final String k = ue.getKey();
                if (k.indexOf(' ') > 0 && k.length() >= 5 && containsWholePhrase(low, k)) {
                    final String disp = ue.getValue();
                    if (matchedInMsg.add(disp)) {
                        final Integer prev = outDisplayCounts.get(disp);
                        outDisplayCounts.put(disp, (prev == null ? 0 : prev) + 1);
                    }
                }
            }
        }
    }

    /**
     * Retroactively scans already-persisted {@code daily_words} counts so users immediately see
     * mentioned bands (e.g. Deftones, Korn, Radiohead, Скриптонит) even on previously synced dialogs.
     */
    public static void mergeArtistMentionsFromWordTable(Map<String, Integer> wordCounts,
                                                        Map<String, String> userKnownArtistsByNormKey,
                                                        Map<String, Integer> ioDisplayCounts) {
        if (wordCounts == null || ioDisplayCounts == null) return;
        for (Map.Entry<String, Integer> we : wordCounts.entrySet()) {
            final String w = we.getKey() == null ? "" : we.getKey().trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
            final int cnt = we.getValue() == null ? 0 : we.getValue();
            if (cnt <= 0 || w.length() < 3) continue;
            final ArtistCatalogEntry cat = ARTIST_ALIAS_MAP.get(w);
            if (cat != null && cat.safeSingleWordMatch && !AMBIGUOUS_COMMON_WORDS.contains(w)) {
                final Integer cur = ioDisplayCounts.get(cat.canonicalName);
                if (cur == null || cnt > cur) {
                    ioDisplayCounts.put(cat.canonicalName, cnt);
                }
                continue;
            }
            if (userKnownArtistsByNormKey != null && w.length() >= 4 && !AMBIGUOUS_COMMON_WORDS.contains(w)) {
                final String ua = userKnownArtistsByNormKey.get(w);
                if (ua != null) {
                    final Integer cur = ioDisplayCounts.get(ua);
                    if (cur == null || cnt > cur) {
                        ioDisplayCounts.put(ua, cnt);
                    }
                }
            }
        }
    }

    private static boolean containsWholePhrase(String text, String phrase) {
        int idx = text.indexOf(phrase);
        while (idx >= 0) {
            final boolean leftOk = idx == 0 || !Character.isLetterOrDigit(text.charAt(idx - 1));
            final int end = idx + phrase.length();
            final boolean rightOk = end >= text.length() || !Character.isLetterOrDigit(text.charAt(end));
            if (leftOk && rightOk) return true;
            idx = text.indexOf(phrase, idx + 1);
        }
        return false;
    }

    private static List<String> tokenizeWords(String lower) {
        final List<String> out = new ArrayList<>();
        final StringBuilder cur = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            final char ch = lower.charAt(i);
            if (Character.isLetterOrDigit(ch) || ch == '$' || ch == '-') {
                cur.append(ch);
            } else if (cur.length() > 0) {
                out.add(cur.toString());
                cur.setLength(0);
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    // ---- Models -------------------------------------------------------------------------------

    public static final class RawMusicEvent {
        public final long docId;
        public final String title;
        public final String artist;
        public final String genre;
        public final int durationSec;
        public final int sourceType;
        public final int count;
        public final int monthIndex; // 0..11 if dated within target year; -1 if undated snapshot
        public long listenedSeconds; // measured only; zero for legacy/imported/undated events
        public final boolean lifetimeSnapshot; // residual all-time player counter; never enters a period ranking

        public RawMusicEvent(long docId, String title, String artist, String genre,
                             int durationSec, int sourceType, int count, int monthIndex) {
            this(docId, title, artist, genre, durationSec, sourceType, Math.max(1, count), monthIndex, 0L);
        }

        public RawMusicEvent(long docId, String title, String artist, String genre,
                             int durationSec, int sourceType, int count, int monthIndex, long listenedSeconds) {
            this(docId, title, artist, genre, durationSec, sourceType, count, monthIndex, listenedSeconds, false);
        }

        private RawMusicEvent(long docId, String title, String artist, String genre,
                              int durationSec, int sourceType, int count, int monthIndex, long listenedSeconds,
                              boolean lifetimeSnapshot) {
            this.docId = docId;
            this.title = cleanText(title);
            this.artist = cleanText(artist);
            this.genre = cleanText(genre);
            this.durationSec = Math.max(0, durationSec);
            this.sourceType = sourceType;
            this.count = Math.max(0, count);
            this.monthIndex = (monthIndex >= 0 && monthIndex < 12) ? monthIndex : -1;
            this.listenedSeconds = Math.max(0L, listenedSeconds);
            this.lifetimeSnapshot = lifetimeSnapshot;
        }

        public static RawMusicEvent lifetimePlayerSnapshot(long docId, String title, String artist,
                                                            int durationSec, int residualPlays) {
            return new RawMusicEvent(docId, title, artist, "", durationSec, SOURCE_PLAYER_LISTEN,
                residualPlays, -1, 0L, true);
        }
    }

    public static final class TrackRank {
        public final String key;
        public final String title;
        public final String artist;
        public final String genre;
        public final int durationSec;
        public final int primarySource;
        public final int playCount;
        public final int chatCount;
        public final boolean liked;
        public final boolean inProfile;
        public final int score;
        public final long listenedSeconds;

        public TrackRank(String key, String title, String artist, String genre, int durationSec,
                         int primarySource, int playCount, int chatCount, boolean liked, boolean inProfile, int score) {
            this(key, title, artist, genre, durationSec, primarySource, playCount, chatCount, liked, inProfile, score, 0L);
        }

        public TrackRank(String key, String title, String artist, String genre, int durationSec,
                         int primarySource, int playCount, int chatCount, boolean liked, boolean inProfile, int score,
                         long listenedSeconds) {
            this.key = key;
            this.title = title;
            this.artist = artist;
            this.genre = genre;
            this.durationSec = durationSec;
            this.primarySource = primarySource;
            this.playCount = playCount;
            this.chatCount = chatCount;
            this.liked = liked;
            this.inProfile = inProfile;
            this.score = score;
            this.listenedSeconds = Math.max(0L, listenedSeconds);
        }

        public String displayLine() {
            if (!artist.isEmpty() && !isUnknownArtist(artist)) {
                return artist + " — " + title;
            }
            return title;
        }

        public String artistOrSource(boolean ru) {
            if (!artist.isEmpty() && !isUnknownArtist(artist)) {
                return artist;
            }
            return sourceBadge(primarySource, ru);
        }

        public String profileOrLikedNote(boolean ru) {
            if (inProfile && liked) {
                return ru ? "В профиле и Любимых" : "Profile & Liked";
            }
            if (inProfile) {
                return ru ? "В профиле" : "On profile";
            }
            if (liked) {
                return ru ? "В Любимых" : "Liked";
            }
            return sourceBadge(primarySource, ru);
        }

        public String sharedNote(boolean ru) {
            if (chatCount <= 1) {
                return ru ? "Отправлено в чат" : "Sent in chat";
            }
            if (!ru) {
                return "Sent " + chatCount + " times";
            }
            final int a = Math.abs(chatCount) % 100;
            final int b = a % 10;
            final String word = (a > 10 && a < 20) ? "раз" : (b >= 2 && b <= 4 ? "раза" : "раз");
            return chatCount + " " + word + " в чатах";
        }

        public String playerNote(boolean ru) {
            String time = listenedTimeLabel(ru);
            if (!ru) {
                return (playCount == 1 ? "1 play" : (playCount + " plays")) + time;
            }
            final int a = Math.abs(playCount) % 100;
            final int b = a % 10;
            final String word = (a > 10 && a < 20) ? "раз" : (b >= 2 && b <= 4 ? "раза" : "раз");
            return playCount + " " + word + " в плеере" + time;
        }

        private String listenedTimeLabel(boolean ru) {
            if (listenedSeconds < 60) return "";
            long minutes = listenedSeconds / 60L;
            if (minutes < 60) return ru ? " • " + minutes + " мин" : " • " + minutes + " min";
            return " • " + (minutes / 60L) + (ru ? " ч " : " h ") + (minutes % 60L) + (ru ? " мин" : " min");
        }

        /** Clean single-phrase subtitle without dot-separator clutter. */
        public String metricSubtitle(boolean ru) {
            if (inProfile && liked) return profileOrLikedNote(ru);
            if (playCount > 0) return playerNote(ru);
            if (inProfile || liked) return profileOrLikedNote(ru);
            if (chatCount > 0) return sharedNote(ru);
            return sourceBadge(primarySource, ru);
        }
    }

    public static final class ArtistRank {
        public final String artist;
        public final int uniqueTracks;
        public final int totalInteractions;
        public final int primarySource;

        public ArtistRank(String artist, int uniqueTracks, int totalInteractions, int primarySource) {
            this.artist = artist;
            this.uniqueTracks = uniqueTracks;
            this.totalInteractions = totalInteractions;
            this.primarySource = primarySource;
        }
    }

    public static final class MentionedArtist {
        public final String artist;
        public final int mentionCount;
        public final String genre;

        public MentionedArtist(String artist, int mentionCount, String genre) {
            this.artist = artist;
            this.mentionCount = mentionCount;
            this.genre = genre != null ? genre : "";
        }

        public String countLabel(boolean ru) {
            if (!ru) {
                return mentionCount == 1 ? "1 mention" : (mentionCount + " mentions");
            }
            final int a = Math.abs(mentionCount) % 100;
            final int b = a % 10;
            final String w;
            if (a > 10 && a < 20) w = "упоминаний";
            else if (b == 1) w = "упоминание";
            else if (b >= 2 && b <= 4) w = "упоминания";
            else w = "упоминаний";
            return mentionCount + " " + w;
        }

        public String shortCountLabel(boolean ru) {
            if (!ru) {
                return mentionCount == 1 ? "1 ment." : (mentionCount + " ment.");
            }
            return mentionCount + " упом.";
        }
    }

    public static final class GenreRank {
        public final String genre;
        public final int count;
        public final int sharePercent;

        public GenreRank(String genre, int count, int sharePercent) {
            this.genre = genre;
            this.count = count;
            this.sharePercent = sharePercent;
        }
    }

    public static final class MusicPeriodShift {
        public final int quarterIndex; // 0..3
        public final String periodLabelRu;
        public final String periodLabelEn;
        public final String topArtistOrTrack;
        public final String topGenre;
        public final int eventCount;
        public final int primarySource;

        public MusicPeriodShift(int quarterIndex, String periodLabelRu, String periodLabelEn,
                                String topArtistOrTrack, String topGenre, int eventCount, int primarySource) {
            this.quarterIndex = quarterIndex;
            this.periodLabelRu = periodLabelRu;
            this.periodLabelEn = periodLabelEn;
            this.topArtistOrTrack = topArtistOrTrack;
            this.topGenre = topGenre;
            this.eventCount = eventCount;
            this.primarySource = primarySource;
        }

        public String periodLabel(boolean ru) {
            return ru ? periodLabelRu : periodLabelEn;
        }
    }

    public static final class MusicYearSummary {
        public final int playerPlaysCount;
        public final int playerUniqueTracks;
        public final int likedTracksCount;
        public final int profileTracksCount;
        public final int chatAudioSentCount;
        public final int safLocalTracksCount;
        public final int totalEstimatedMinutes;
        public final long playerListenedSeconds;
        public final boolean playerCountsAreCumulativeSnapshot;
        public final boolean hasDatedMonthlyHistory;
        public final int[] datedEventsByMonth; // length 12
        public final List<TrackRank> topTracks;
        public final List<TrackRank> profileAndLikedTracks;
        public final List<TrackRank> sharedChatTracks;
        public final List<TrackRank> playerTracks;
        public final List<ArtistRank> topArtists;
        public final List<MentionedArtist> mentionedArtists;
        public final List<GenreRank> topGenres;
        public final List<MusicPeriodShift> tasteShifts;
        public final int lifetimePlayerPlaysCount;
        public final int lifetimePlayerUniqueTracks;
        public final List<TrackRank> lifetimePlayerTracks;

        public MusicYearSummary(int playerPlaysCount, int playerUniqueTracks, int likedTracksCount,
                                int profileTracksCount, int chatAudioSentCount, int safLocalTracksCount,
                                int totalEstimatedMinutes, boolean playerCountsAreCumulativeSnapshot,
                                boolean hasDatedMonthlyHistory, int[] datedEventsByMonth,
                                List<TrackRank> topTracks,
                                List<TrackRank> profileAndLikedTracks,
                                List<TrackRank> sharedChatTracks,
                                List<TrackRank> playerTracks,
                                List<ArtistRank> topArtists,
                                List<MentionedArtist> mentionedArtists,
                                List<GenreRank> topGenres,
                                List<MusicPeriodShift> tasteShifts) {
            this(playerPlaysCount, playerUniqueTracks, likedTracksCount, profileTracksCount, chatAudioSentCount,
                safLocalTracksCount, totalEstimatedMinutes, 0L, playerCountsAreCumulativeSnapshot, hasDatedMonthlyHistory,
                datedEventsByMonth, topTracks, profileAndLikedTracks, sharedChatTracks, playerTracks, topArtists,
                mentionedArtists, topGenres, tasteShifts);
        }

        public MusicYearSummary(int playerPlaysCount, int playerUniqueTracks, int likedTracksCount,
                                int profileTracksCount, int chatAudioSentCount, int safLocalTracksCount,
                                int totalEstimatedMinutes, long playerListenedSeconds, boolean playerCountsAreCumulativeSnapshot,
                                boolean hasDatedMonthlyHistory, int[] datedEventsByMonth,
                                List<TrackRank> topTracks, List<TrackRank> profileAndLikedTracks,
                                List<TrackRank> sharedChatTracks, List<TrackRank> playerTracks,
                                List<ArtistRank> topArtists, List<MentionedArtist> mentionedArtists,
                                List<GenreRank> topGenres, List<MusicPeriodShift> tasteShifts) {
            this(playerPlaysCount, playerUniqueTracks, likedTracksCount, profileTracksCount, chatAudioSentCount,
                safLocalTracksCount, totalEstimatedMinutes, playerListenedSeconds, playerCountsAreCumulativeSnapshot,
                hasDatedMonthlyHistory, datedEventsByMonth, topTracks, profileAndLikedTracks, sharedChatTracks,
                playerTracks, topArtists, mentionedArtists, topGenres, tasteShifts,
                0, 0, Collections.<TrackRank>emptyList());
        }

        private MusicYearSummary(int playerPlaysCount, int playerUniqueTracks, int likedTracksCount,
                                 int profileTracksCount, int chatAudioSentCount, int safLocalTracksCount,
                                 int totalEstimatedMinutes, long playerListenedSeconds, boolean playerCountsAreCumulativeSnapshot,
                                 boolean hasDatedMonthlyHistory, int[] datedEventsByMonth,
                                 List<TrackRank> topTracks, List<TrackRank> profileAndLikedTracks,
                                 List<TrackRank> sharedChatTracks, List<TrackRank> playerTracks,
                                 List<ArtistRank> topArtists, List<MentionedArtist> mentionedArtists,
                                 List<GenreRank> topGenres, List<MusicPeriodShift> tasteShifts,
                                 int lifetimePlayerPlaysCount, int lifetimePlayerUniqueTracks,
                                 List<TrackRank> lifetimePlayerTracks) {
            this.playerPlaysCount = playerPlaysCount;
            this.playerUniqueTracks = playerUniqueTracks;
            this.likedTracksCount = likedTracksCount;
            this.profileTracksCount = profileTracksCount;
            this.chatAudioSentCount = chatAudioSentCount;
            this.safLocalTracksCount = safLocalTracksCount;
            this.totalEstimatedMinutes = totalEstimatedMinutes;
            this.playerListenedSeconds = Math.max(0L, playerListenedSeconds);
            this.playerCountsAreCumulativeSnapshot = playerCountsAreCumulativeSnapshot;
            this.hasDatedMonthlyHistory = hasDatedMonthlyHistory;
            this.datedEventsByMonth = datedEventsByMonth;
            this.topTracks = topTracks;
            this.profileAndLikedTracks = profileAndLikedTracks != null ? profileAndLikedTracks : Collections.<TrackRank>emptyList();
            this.sharedChatTracks = sharedChatTracks != null ? sharedChatTracks : Collections.<TrackRank>emptyList();
            this.playerTracks = playerTracks != null ? playerTracks : Collections.<TrackRank>emptyList();
            this.topArtists = topArtists;
            this.mentionedArtists = mentionedArtists != null ? mentionedArtists : Collections.<MentionedArtist>emptyList();
            this.topGenres = topGenres;
            this.tasteShifts = tasteShifts;
            this.lifetimePlayerPlaysCount = Math.max(0, lifetimePlayerPlaysCount);
            this.lifetimePlayerUniqueTracks = Math.max(0, lifetimePlayerUniqueTracks);
            this.lifetimePlayerTracks = lifetimePlayerTracks != null ? lifetimePlayerTracks : Collections.<TrackRank>emptyList();
        }

        public boolean hasAnyMusic() {
            return !lifetimePlayerTracks.isEmpty()
                || !topTracks.isEmpty()
                || !mentionedArtists.isEmpty()
                || playerPlaysCount > 0
                || likedTracksCount > 0
                || profileTracksCount > 0
                || chatAudioSentCount > 0
                || safLocalTracksCount > 0;
        }

        public List<String> activeSourceLabels(boolean ru) {
            final List<String> out = new ArrayList<>();
            if (profileTracksCount > 0) {
                out.add(ru ? ("В профиле: " + profileTracksCount) : ("Profile: " + profileTracksCount));
            }
            if (likedTracksCount > 0) {
                out.add(ru ? ("Любимые: " + likedTracksCount) : ("Liked: " + likedTracksCount));
            }
            if (chatAudioSentCount > 0) {
                out.add(ru ? ("В чатах: " + chatAudioSentCount) : ("Shared: " + chatAudioSentCount));
            }
            if (playerPlaysCount > 0) {
                out.add(ru ? ("Плеер: " + playerPlaysCount) : ("Player: " + playerPlaysCount));
            }
            if (lifetimePlayerPlaysCount > 0) {
                out.add(ru ? ("Плеер, бездатный lifetime snapshot: " + lifetimePlayerPlaysCount)
                    : ("Player, undated lifetime snapshot: " + lifetimePlayerPlaysCount));
            }
            return out;
        }
    }

    private static final class TrackAcc {
        final String key;
        String title = "";
        String artist = "";
        String genre = "";
        int durationSec;
        int playCount;
        int chatCount;
        long listenedSeconds;
        boolean liked;
        boolean inProfile;
        boolean safLocal;
        int primarySource;

        TrackAcc(String key, int initialSource) {
            this.key = key;
            this.primarySource = initialSource;
        }
    }

    private static final class ArtistAcc {
        final String displayName;
        final LinkedHashSet<String> trackKeys = new LinkedHashSet<>();
        int weight;
        int primarySource;

        ArtistAcc(String displayName, int primarySource) {
            this.displayName = displayName;
            this.primarySource = primarySource;
        }
    }

    public static MusicYearSummary buildSummary(List<RawMusicEvent> events, boolean cumulativePlayerSnapshot) {
        return buildSummary(events, cumulativePlayerSnapshot, null, null, true);
    }

    /**
     * Pure deterministic aggregator over separated raw music events + chat artist mentions + genre cache.
     */
    public static MusicYearSummary buildSummary(List<RawMusicEvent> events,
                                                boolean cumulativePlayerSnapshot,
                                                Map<String, Integer> artistMentionCounts,
                                                Map<String, String> apiGenreCache,
                                                boolean ru) {
        int playerPlays = 0;
        final LinkedHashSet<String> playerTrackKeys = new LinkedHashSet<>();
        final LinkedHashSet<String> likedKeys = new LinkedHashSet<>();
        final LinkedHashSet<String> profileKeys = new LinkedHashSet<>();
        int chatAudioSent = 0;
        final LinkedHashSet<String> safKeys = new LinkedHashSet<>();
        long totalPlayedOrSharedSec = 0L;
        long playerListenedSec = 0L;
        int lifetimePlayerPlays = 0;
        final LinkedHashSet<String> lifetimeTrackKeys = new LinkedHashSet<>();
        final LinkedHashMap<String, TrackAcc> lifetimeTrackMap = new LinkedHashMap<>();

        final int[] byMonth = new int[12];
        int datedMonthsMask = 0;

        final LinkedHashMap<String, TrackAcc> trackMap = new LinkedHashMap<>();
        final LinkedHashMap<String, ArtistAcc> artistMap = new LinkedHashMap<>();
        final HashMap<String, Integer> genreCounts = new HashMap<>();

        final List<HashMap<String, Integer>> qFocus = new ArrayList<>(4);
        final List<HashMap<String, Integer>> qGenre = new ArrayList<>(4);
        final int[] qCounts = new int[4];
        final int[] qPrimarySrc = new int[4];
        for (int q = 0; q < 4; q++) {
            qFocus.add(new HashMap<String, Integer>());
            qGenre.add(new HashMap<String, Integer>());
        }

        if (events != null) {
            for (RawMusicEvent ev : events) {
                if (ev == null) continue;
                String parsedTitle = ev.title;
                String parsedArtist = ev.artist;
                // Extract "Artist - Title" from filename/title when performer attribute was empty
                if ((parsedArtist.isEmpty() || isUnknownArtist(parsedArtist)) && parsedTitle.contains(" - ")) {
                    final int dash = parsedTitle.indexOf(" - ");
                    if (dash >= 2 && dash + 3 < parsedTitle.length()) {
                        parsedArtist = parsedTitle.substring(0, dash).trim();
                        parsedTitle = parsedTitle.substring(dash + 3).trim();
                    }
                }
                final String tKey = canonicalTrackKey(ev.docId, parsedTitle, parsedArtist);
                if (tKey.isEmpty()) continue;

                final String resolvedGenre = inferGenreForArtist(parsedArtist, ev.genre, apiGenreCache, ru);
                final boolean lifetime = ev.lifetimeSnapshot || (cumulativePlayerSnapshot
                    && ev.sourceType == SOURCE_PLAYER_LISTEN && ev.monthIndex < 0 && ev.listenedSeconds <= 0L);
                if (lifetime) {
                    if (ev.count <= 0) continue;
                    lifetimePlayerPlays += ev.count;
                    lifetimeTrackKeys.add(tKey);
                    TrackAcc lifetimeAcc = lifetimeTrackMap.get(tKey);
                    if (lifetimeAcc == null) {
                        lifetimeAcc = new TrackAcc(tKey, SOURCE_PLAYER_LISTEN);
                        lifetimeTrackMap.put(tKey, lifetimeAcc);
                    }
                    if (lifetimeAcc.title.isEmpty() && !parsedTitle.isEmpty()) lifetimeAcc.title = parsedTitle;
                    if ((lifetimeAcc.artist.isEmpty() || isUnknownArtist(lifetimeAcc.artist))
                        && !parsedArtist.isEmpty() && !isUnknownArtist(parsedArtist)) lifetimeAcc.artist = parsedArtist;
                    if (lifetimeAcc.genre.isEmpty() && !resolvedGenre.isEmpty()) lifetimeAcc.genre = resolvedGenre;
                    if (ev.durationSec > lifetimeAcc.durationSec) lifetimeAcc.durationSec = ev.durationSec;
                    lifetimeAcc.playCount += ev.count;
                    continue; // structurally isolated from period totals, charts, artists, genres and rankings
                }
                if (ev.sourceType == SOURCE_PROFILE_MUSIC && profileKeys.contains(tKey)) continue;

                TrackAcc ta = trackMap.get(tKey);
                if (ta == null) {
                    ta = new TrackAcc(tKey, ev.sourceType);
                    trackMap.put(tKey, ta);
                }
                if (ta.title.isEmpty() && !parsedTitle.isEmpty()) ta.title = parsedTitle;
                if ((ta.artist.isEmpty() || isUnknownArtist(ta.artist)) && !parsedArtist.isEmpty() && !isUnknownArtist(parsedArtist)) {
                    ta.artist = parsedArtist;
                }
                if (ta.genre.isEmpty() && !resolvedGenre.isEmpty()) ta.genre = resolvedGenre;
                if (ev.durationSec > ta.durationSec) ta.durationSec = ev.durationSec;

                int eventWeight = 1;
                int genreWeight = 1;
                switch (ev.sourceType) {
                    case SOURCE_PLAYER_LISTEN:
                        playerPlays += ev.count;
                        playerTrackKeys.add(tKey);
                        ta.playCount += ev.count;
                        ta.listenedSeconds += ev.listenedSeconds;
                        playerListenedSec += ev.listenedSeconds;
                        ta.primarySource = SOURCE_PLAYER_LISTEN;
                        eventWeight = ev.count * 3;
                        genreWeight = Math.min(8, Math.max(1, ev.count));
                        totalPlayedOrSharedSec += ev.listenedSeconds > 0 ? ev.listenedSeconds : (long) Math.max(120, ev.durationSec) * ev.count;
                        break;
                    case SOURCE_LIKED_TRACK:
                        likedKeys.add(tKey);
                        ta.liked = true;
                        if (ta.primarySource != SOURCE_PLAYER_LISTEN) ta.primarySource = SOURCE_LIKED_TRACK;
                        eventWeight = 4;
                        genreWeight = 4;
                        totalPlayedOrSharedSec += Math.max(150, ev.durationSec);
                        break;
                    case SOURCE_PROFILE_MUSIC:
                        profileKeys.add(tKey);
                        ta.inProfile = true;
                        if (ta.primarySource != SOURCE_PLAYER_LISTEN && ta.primarySource != SOURCE_LIKED_TRACK) {
                            ta.primarySource = SOURCE_PROFILE_MUSIC;
                        }
                        eventWeight = 6;
                        genreWeight = 5;
                        totalPlayedOrSharedSec += Math.max(150, ev.durationSec);
                        break;
                    case SOURCE_CHAT_AUDIO:
                        chatAudioSent += ev.count;
                        ta.chatCount += ev.count;
                        eventWeight = ev.count * 2;
                        genreWeight = Math.min(6, Math.max(1, ev.count * 2));
                        totalPlayedOrSharedSec += (long) Math.max(120, ev.durationSec) * ev.count;
                        break;
                    case SOURCE_SAF_LOCAL:
                        safKeys.add(tKey);
                        ta.safLocal = true;
                        eventWeight = 1;
                        genreWeight = 1;
                        break;
                    default:
                        break;
                }

                if (!parsedArtist.isEmpty() && !isUnknownArtist(parsedArtist)) {
                    final String aKey = normalizeArtistKey(parsedArtist);
                    if (!aKey.isEmpty()) {
                        final ArtistCatalogEntry cat = ARTIST_ALIAS_MAP.get(aKey);
                        final String dispArtist = cat != null ? cat.canonicalName : parsedArtist;
                        ArtistAcc aa = artistMap.get(aKey);
                        if (aa == null) {
                            aa = new ArtistAcc(dispArtist, ev.sourceType);
                            artistMap.put(aKey, aa);
                        }
                        aa.trackKeys.add(tKey);
                        aa.weight += eventWeight;
                        if (ev.sourceType == SOURCE_PLAYER_LISTEN || ev.sourceType == SOURCE_PROFILE_MUSIC) {
                            aa.primarySource = ev.sourceType;
                        }
                    }
                }

                if (!resolvedGenre.isEmpty()) {
                    final Integer gPrev = genreCounts.get(resolvedGenre);
                    genreCounts.put(resolvedGenre, (gPrev == null ? 0 : gPrev) + genreWeight);
                }

                if (ev.monthIndex >= 0 && ev.monthIndex < 12) {
                    byMonth[ev.monthIndex] += ev.count;
                    datedMonthsMask |= (1 << ev.monthIndex);
                    final int q = ev.monthIndex / 3;
                    qCounts[q] += ev.count;
                    if (qPrimarySrc[q] == 0 || ev.sourceType == SOURCE_PLAYER_LISTEN) {
                        qPrimarySrc[q] = ev.sourceType;
                    }
                    final String focusLabel = (!parsedArtist.isEmpty() && !isUnknownArtist(parsedArtist))
                        ? parsedArtist
                        : parsedTitle;
                    if (!focusLabel.isEmpty()) {
                        final Integer fp = qFocus.get(q).get(focusLabel);
                        qFocus.get(q).put(focusLabel, (fp == null ? 0 : fp) + Math.max(1, ev.count));
                    }
                    if (!resolvedGenre.isEmpty()) {
                        final Integer gp = qGenre.get(q).get(resolvedGenre);
                        qGenre.get(q).put(resolvedGenre, (gp == null ? 0 : gp) + Math.max(1, ev.count));
                    }
                }
            }
        }

        // Mentioned bands/artists in messages (also contributes to genre distribution!)
        final List<MentionedArtist> mentionedList = new ArrayList<>();
        if (artistMentionCounts != null && !artistMentionCounts.isEmpty()) {
            for (Map.Entry<String, Integer> me : artistMentionCounts.entrySet()) {
                final String name = me.getKey() == null ? "" : me.getKey().trim();
                final int mCnt = me.getValue() == null ? 0 : me.getValue();
                if (name.isEmpty() || mCnt <= 0) continue;
                final String mGenre = inferGenreForArtist(name, "", apiGenreCache, ru);
                mentionedList.add(new MentionedArtist(name, mCnt, mGenre));
                if (!mGenre.isEmpty()) {
                    final Integer gPrev = genreCounts.get(mGenre);
                    genreCounts.put(mGenre, (gPrev == null ? 0 : gPrev) + Math.min(10, Math.max(2, mCnt)));
                }
            }
            Collections.sort(mentionedList, new Comparator<MentionedArtist>() {
                @Override
                public int compare(MentionedArtist a, MentionedArtist b) {
                    final int c = Integer.compare(b.mentionCount, a.mentionCount);
                    return c != 0 ? c : a.artist.compareToIgnoreCase(b.artist);
                }
            });
        }

        final List<TrackRank> allTracks = new ArrayList<>();
        final List<TrackRank> profileAndLiked = new ArrayList<>();
        final List<TrackRank> sharedChats = new ArrayList<>();
        final List<TrackRank> playerOnly = new ArrayList<>();

        for (TrackAcc ta : trackMap.values()) {
            if (ta.title.isEmpty()) continue;
            final int score = ta.playCount * 5
                + (ta.liked ? 8 : 0)
                + (ta.inProfile ? 10 : 0)
                + ta.chatCount * 3
                + (ta.safLocal ? 1 : 0);
            final TrackRank tr = new TrackRank(
                ta.key, ta.title, ta.artist, ta.genre, ta.durationSec,
                ta.primarySource, ta.playCount, ta.chatCount, ta.liked, ta.inProfile, score, ta.listenedSeconds
            );
            allTracks.add(tr);
            if (ta.inProfile || ta.liked) {
                profileAndLiked.add(tr);
            }
            if (ta.chatCount > 0) {
                sharedChats.add(tr);
            }
            if (ta.playCount > 0) {
                playerOnly.add(tr);
            }
        }

        Collections.sort(allTracks, new Comparator<TrackRank>() {
            @Override
            public int compare(TrackRank a, TrackRank b) {
                final int c = Integer.compare(b.score, a.score);
                return c != 0 ? c : a.title.compareToIgnoreCase(b.title);
            }
        });
        Collections.sort(profileAndLiked, new Comparator<TrackRank>() {
            @Override
            public int compare(TrackRank a, TrackRank b) {
                final int pa = (a.inProfile ? 2 : 0) + (a.liked ? 1 : 0);
                final int pb = (b.inProfile ? 2 : 0) + (b.liked ? 1 : 0);
                if (pb != pa) return Integer.compare(pb, pa);
                return Integer.compare(b.score, a.score);
            }
        });
        Collections.sort(sharedChats, new Comparator<TrackRank>() {
            @Override
            public int compare(TrackRank a, TrackRank b) {
                final int c = Integer.compare(b.chatCount, a.chatCount);
                return c != 0 ? c : a.title.compareToIgnoreCase(b.title);
            }
        });
        Collections.sort(playerOnly, new Comparator<TrackRank>() {
            @Override
            public int compare(TrackRank a, TrackRank b) {
                final int c = Integer.compare(b.playCount, a.playCount);
                return c != 0 ? c : a.title.compareToIgnoreCase(b.title);
            }
        });

        final List<TrackRank> lifetimePlayerTracks = new ArrayList<>();
        for (TrackAcc ta : lifetimeTrackMap.values()) {
            if (ta.title.isEmpty() || ta.playCount <= 0) continue;
            lifetimePlayerTracks.add(new TrackRank(ta.key, ta.title, ta.artist, ta.genre, ta.durationSec,
                SOURCE_PLAYER_LISTEN, ta.playCount, 0, false, false, ta.playCount, 0L));
        }
        Collections.sort(lifetimePlayerTracks, new Comparator<TrackRank>() {
            @Override public int compare(TrackRank a, TrackRank b) {
                final int c = Integer.compare(b.playCount, a.playCount);
                return c != 0 ? c : a.title.compareToIgnoreCase(b.title);
            }
        });

        final List<ArtistRank> topArtists = new ArrayList<>();
        for (ArtistAcc aa : artistMap.values()) {
            topArtists.add(new ArtistRank(aa.displayName, aa.trackKeys.size(), aa.weight, aa.primarySource));
        }
        Collections.sort(topArtists, new Comparator<ArtistRank>() {
            @Override
            public int compare(ArtistRank a, ArtistRank b) {
                final int c = Integer.compare(b.totalInteractions, a.totalInteractions);
                if (c != 0) return c;
                return Integer.compare(b.uniqueTracks, a.uniqueTracks);
            }
        });

        int genreSum = 0;
        for (int v : genreCounts.values()) genreSum += v;
        final List<GenreRank> topGenres = new ArrayList<>();
        if (genreSum > 0) {
            final List<Map.Entry<String, Integer>> gEntries = new ArrayList<>(genreCounts.entrySet());
            Collections.sort(gEntries, new Comparator<Map.Entry<String, Integer>>() {
                @Override
                public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                    return Integer.compare(b.getValue(), a.getValue());
                }
            });
            for (int i = 0; i < Math.min(5, gEntries.size()); i++) {
                final Map.Entry<String, Integer> ge = gEntries.get(i);
                topGenres.add(new GenreRank(ge.getKey(), ge.getValue(),
                    Math.max(1, Math.round(ge.getValue() * 100f / genreSum))));
            }
        }

        final String[] qRu = {"Зима", "Весна", "Лето", "Осень"};
        final String[] qEn = {"Winter", "Spring", "Summer", "Autumn"};
        final List<MusicPeriodShift> shifts = new ArrayList<>();
        for (int q = 0; q < 4; q++) {
            if (qCounts[q] <= 0) continue;
            final String bestFocus = pickBestKey(qFocus.get(q));
            final String bestGen = pickBestKey(qGenre.get(q));
            if (!bestFocus.isEmpty()) {
                shifts.add(new MusicPeriodShift(q, qRu[q], qEn[q], bestFocus, bestGen, qCounts[q], qPrimarySrc[q]));
            }
        }

        final boolean hasDatedHistory = Integer.bitCount(datedMonthsMask) >= 2 && shifts.size() >= 2;
        final int estMinutes = (int) Math.round(totalPlayedOrSharedSec / 60.0);

        return new MusicYearSummary(
            playerPlays,
            playerTrackKeys.size(),
            likedKeys.size(),
            profileKeys.size(),
            chatAudioSent,
            safKeys.size(),
            estMinutes,
            playerListenedSec,
            cumulativePlayerSnapshot && playerPlays == 0 && lifetimePlayerPlays > 0,
            hasDatedHistory,
            byMonth,
            trim(allTracks, 8),
            trim(profileAndLiked, 6),
            trim(sharedChats, 6),
            trim(playerOnly, 6),
            trim(topArtists, 6),
            trim(mentionedList, 6),
            topGenres,
            shifts,
            lifetimePlayerPlays,
            lifetimeTrackKeys.size(),
            trim(lifetimePlayerTracks, 6)
        );
    }

    public static int monthForUnixInYear(long unixSec, int targetYear) {
        return monthForUnixInYear(unixSec, targetYear, TimeZone.getDefault());
    }

    public static int monthForUnixInYear(long unixSec, int targetYear, TimeZone zone) {
        if (unixSec <= 0) return -1;
        final Calendar cal = Calendar.getInstance(zone != null ? zone : TimeZone.getDefault());
        cal.setTimeInMillis(unixSec * 1000L);
        final int y = cal.get(Calendar.YEAR);
        if (targetYear > 0 && y != targetYear) {
            return -1;
        }
        return cal.get(Calendar.MONTH);
    }

    public static String canonicalTrackKey(long docId, String title, String artist) {
        final String cleanTitle = cleanText(title);
        final String cleanArtist = cleanText(artist);
        if (!cleanTitle.isEmpty()) {
            final String normT = cleanTitle.toLowerCase(Locale.ROOT).replace('ё', 'е');
            final String normA = isUnknownArtist(cleanArtist) ? "" : normalizeArtistKey(cleanArtist);
            return normA + "|" + normT;
        }
        if (docId != 0) {
            return "doc:" + docId;
        }
        return "";
    }

    public static String normalizeArtistKey(String artist) {
        if (artist == null) return "";
        String s = artist.trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
        final int featIdx = indexOfFeat(s);
        if (featIdx > 1) {
            s = s.substring(0, featIdx).trim();
        }
        final int commaIdx = s.indexOf(',');
        if (commaIdx > 2) {
            s = s.substring(0, commaIdx).trim();
        }
        return s.replaceAll("\\s+", " ");
    }

    private static int indexOfFeat(String lower) {
        final String[] markers = {" feat.", " feat ", " ft.", " ft ", " (feat", " [feat", " при уч"};
        int best = -1;
        for (String m : markers) {
            final int i = lower.indexOf(m);
            if (i > 1 && (best == -1 || i < best)) {
                best = i;
            }
        }
        return best;
    }

    public static boolean isUnknownArtist(String artist) {
        if (artist == null) return true;
        final String low = artist.trim().toLowerCase(Locale.ROOT);
        return low.isEmpty()
            || low.equals("unknown artist")
            || low.equals("unknown")
            || low.equals("неизвестный артист")
            || low.equals("неизвестен")
            || low.equals("<unknown>");
    }

    private static String cleanText(String s) {
        if (s == null) return "";
        return s.replace('\n', ' ').replace('\r', ' ').replaceAll("\\s+", " ").trim();
    }

    private static String pickBestKey(Map<String, Integer> map) {
        String best = "";
        int bestVal = 0;
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (e.getValue() > bestVal) {
                bestVal = e.getValue();
                best = e.getKey();
            }
        }
        return best;
    }

    private static <T> List<T> trim(List<T> list, int limit) {
        if (list.size() <= limit) return list;
        return new ArrayList<>(list.subList(0, limit));
    }

    public static String normalizeArtistMatchKey(String s) {
        if (s == null) return "";
        String t = s.trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
        final StringBuilder sb = new StringBuilder(t.length());
        boolean prevSpace = false;
        for (int i = 0; i < t.length(); i++) {
            final char c = t.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '$' || c == '+') {
                sb.append(c);
                prevSpace = false;
            } else if (Character.isWhitespace(c) || c == '-' || c == '_' || c == '.' || c == '&' || c == '/') {
                if (!prevSpace && sb.length() > 0) {
                    sb.append(' ');
                    prevSpace = true;
                }
            }
        }
        return sb.toString().trim();
    }

    public static boolean isExactArtistMatch(String wantArtist, String candidateArtist) {
        final String want = normalizeArtistMatchKey(wantArtist);
        final String cand = normalizeArtistMatchKey(candidateArtist);
        if (want.isEmpty() || cand.isEmpty()) return false;
        if (want.equals(cand)) return true;
        return ("the " + want).equals(cand) || want.equals("the " + cand);
    }

    public static int scoreDeezerArtistCandidate(String wantArtist, String candidateName, int nbFan) {
        final String want = normalizeArtistMatchKey(wantArtist);
        final String cand = normalizeArtistMatchKey(candidateName);
        if (want.isEmpty() || cand.isEmpty()) return -1;
        final int fanBonus = Math.min(900_000, Math.max(0, nbFan));
        if (cand.equals(want)) {
            return 1_000_000 + fanBonus;
        }
        if (("the " + want).equals(cand) || want.equals("the " + cand)) {
            return 750_000 + Math.min(500_000, Math.max(0, nbFan));
        }
        return -1;
    }

    public static boolean hasCyrillicChars(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            final Character.UnicodeBlock b = Character.UnicodeBlock.of(s.charAt(i));
            if (b == Character.UnicodeBlock.CYRILLIC || b == Character.UnicodeBlock.CYRILLIC_SUPPLEMENTARY) {
                return true;
            }
        }
        return false;
    }
}
