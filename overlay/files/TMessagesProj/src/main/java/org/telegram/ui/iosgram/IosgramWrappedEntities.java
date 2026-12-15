package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Arrays;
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

/**
 * Pure-Java cultural entity dictionary, notable domain detector, bigram/trigram phrase extractor,
 * and communication habit analyzer for Wrapped v3.
 *
 * <p>Uses ONLY {@code java.*} so it compiles and runs standalone in CI without Android SDK.
 * Never retains raw message bodies — only matched normalized keys and aggregate counters.
 */
public final class IosgramWrappedEntities {

    public static final String KIND_GAME = "game";
    public static final String KIND_FILM = "film";
    public static final String KIND_ANIME = "anime";
    public static final String KIND_BOOK = "book";
    public static final String KIND_TECH = "tech";
    public static final String KIND_AESTHETIC = "aesthetic";
    public static final String KIND_DOMAIN = "domain";

    public static final class EntityDef {
        public final String id;
        public final String kind;
        public final String displayName;
        public final String[] aliases;

        EntityDef(String id, String kind, String displayName, String... aliases) {
            this.id = id;
            this.kind = kind;
            this.displayName = displayName;
            this.aliases = aliases;
        }
    }

    public static final class MessageHabits {
        public boolean isShort;      // <= 14 chars
        public boolean isLong;       // >= 200 chars
        public boolean isCaps;       // >= 5 letters & >= 70% uppercase
        public boolean hasEllipsis;  // contains "..." or "…"
        public boolean isLowercase;  // >= 4 letters, starts with lowercase letter
        public boolean hasLaugh;
        public boolean hasQuestion;
        public boolean hasExclaim;
    }

    private static final List<EntityDef> DEFS = new ArrayList<>();
    private static final Map<String, EntityDef> SINGLE_ALIAS = new HashMap<>();
    private static final Map<String, EntityDef> MULTI_ALIAS = new LinkedHashMap<>();
    private static final Map<String, EntityDef> BY_ID = new HashMap<>();
    private static final Map<String, String> NOTABLE_DOMAINS = new LinkedHashMap<>();
    private static final Set<String> PHRASE_STOP = new HashSet<>(Arrays.asList(
        "и", "в", "во", "не", "что", "он", "на", "я", "с", "со", "как", "а", "то", "все", "всё",
        "она", "так", "его", "но", "да", "ты", "к", "у", "же", "вы", "за", "бы", "по", "только",
        "ее", "её", "мне", "было", "вот", "от", "меня", "еще", "ещё", "нет", "о", "из", "ему",
        "теперь", "когда", "даже", "ну", "вдруг", "ли", "если", "уже", "или", "ни", "быть", "был",
        "него", "до", "вас", "нибудь", "опять", "уж", "вам", "ведь", "там", "потом", "себя", "ничего",
        "ей", "может", "они", "тут", "где", "есть", "надо", "ней", "для", "мы", "тебя", "их", "чем",
        "была", "сам", "чтоб", "без", "будто", "чего", "раз", "тоже", "себе", "под", "будет", "ж",
        "тогда", "кто", "этот", "того", "потому", "этого", "какой", "совсем", "ним", "здесь", "этом",
        "один", "почти", "мой", "тем", "чтобы", "нее", "сейчас", "были", "куда", "зачем", "всех",
        "никогда", "можно", "при", "наконец", "два", "об", "другой", "хоть", "после", "над", "больше",
        "тот", "через", "эти", "нас", "про", "всего", "них", "какая", "много", "разве", "три", "эту",
        "моя", "впрочем", "хорошо", "свою", "этой", "перед", "иногда", "лучше", "чуть", "том", "нельзя",
        "такой", "им", "более", "всегда", "конечно", "всю", "между", "это", "этот", "эта", "эти",
        "привет", "пока", "ок", "окей", "ага", "угу", "давай", "ладно", "спасибо", "спс", "пожалуйста",
        "пж", "просто", "типа", "короче", "кстати", "вообще", "наверное", "реально", "прям", "очень",
        "сегодня", "завтра", "вчера", "блин", "лол", "кек", "кста", "лан", "хз", "норм", "щас", "ща",
        "the", "and", "for", "that", "this", "with", "you", "your", "are", "was", "were", "have",
        "has", "had", "not", "but", "what", "all", "can", "just", "like", "know", "from", "they",
        "been", "will", "would", "there", "their", "about", "when", "who", "get", "which", "one",
        "out", "how", "then", "them", "some", "into", "more", "very", "also", "too", "only", "yes",
        "yeah", "nah", "hey", "hello", "bye", "thanks", "okay", "ok", "lol", "lmao", "omg", "idk",
        "http", "https", "www", "com", "org", "net", "ru"
    ));

    private static void reg(String id, String kind, String display, String... aliases) {
        final EntityDef d = new EntityDef(id, kind, display, aliases);
        DEFS.add(d);
        BY_ID.put(id, d);
        for (String a : aliases) {
            final String norm = normalize(a);
            if (norm.isEmpty()) continue;
            if (norm.indexOf(' ') >= 0) {
                MULTI_ALIAS.put(norm, d);
            } else if (norm.length() >= 3) {
                SINGLE_ALIAS.put(norm, d);
            }
        }
    }

    static {
        // --- Games ---
        reg("g_elden", KIND_GAME, "Elden Ring", "elden ring", "элден ринг", "елден ринг", "eldenring");
        reg("g_ds", KIND_GAME, "Dark Souls", "dark souls", "дарк соулс", "соулслайк", "soulslike");
        reg("g_bloodborne", KIND_GAME, "Bloodborne", "bloodborne", "бладборн");
        reg("g_sekiro", KIND_GAME, "Sekiro", "sekiro", "секиро");
        reg("g_minecraft", KIND_GAME, "Minecraft", "minecraft", "майнкрафт", "майнкрафте", "майне");
        reg("g_terraria", KIND_GAME, "Terraria", "terraria", "террария", "террарии", "терку");
        reg("g_cs2", KIND_GAME, "Counter-Strike 2", "counter-strike", "cs2", "кс2", "ксго", "csgo", "контрстрайк");
        reg("g_dota2", KIND_GAME, "Dota 2", "dota", "dota 2", "дота", "доту", "доте", "дотан");
        reg("g_valorant", KIND_GAME, "Valorant", "valorant", "валорант", "валоранте");
        reg("g_lol", KIND_GAME, "League of Legends", "league of legends", "лига легенд", "лигу легенд");
        reg("g_genshin", KIND_GAME, "Genshin Impact", "genshin", "геншин", "геншине", "геншину");
        reg("g_hsr", KIND_GAME, "Honkai: Star Rail", "honkai", "хонкай", "стар рейл", "star rail");
        reg("g_zzz", KIND_GAME, "Zenless Zone Zero", "zenless", "зенлесс", "zzz");
        reg("g_bg3", KIND_GAME, "Baldur's Gate 3", "baldur", "балдурс", "балдур", "bg3", "бг3");
        reg("g_cyberpunk", KIND_GAME, "Cyberpunk 2077", "cyberpunk 2077", "cyberpunk", "киберпанк", "киберпанке");
        reg("g_witcher", KIND_GAME, "The Witcher 3", "witcher", "ведьмак", "ведьмака", "ведьмаке");
        reg("g_rdr2", KIND_GAME, "Red Dead Redemption 2", "rdr2", "рдр2", "red dead");
        reg("g_gta", KIND_GAME, "GTA", "gta", "гта", "gta5", "гта5", "gta6", "гта6");
        reg("g_hollow", KIND_GAME, "Hollow Knight", "hollow knight", "холлоу найт", "silksong", "силксонг");
        reg("g_stardew", KIND_GAME, "Stardew Valley", "stardew", "стардью");
        reg("g_hades", KIND_GAME, "Hades", "hades", "хейдес", "аид игра");
        reg("g_disco", KIND_GAME, "Disco Elysium", "disco elysium", "диско элизиум");
        reg("g_silenthill", KIND_GAME, "Silent Hill", "silent hill", "сайлент хилл");
        reg("g_re", KIND_GAME, "Resident Evil", "resident evil", "резидент ивил", "обитель зла");
        reg("g_tlou", KIND_GAME, "The Last of Us", "last of us", "tlou", "одни из нас");
        reg("g_persona", KIND_GAME, "Persona", "persona 5", "persona 3", "persona 4", "персона 5");
        reg("g_nier", KIND_GAME, "NieR:Automata", "nier", "ниер");
        reg("g_roblox", KIND_GAME, "Roblox", "roblox", "роблокс", "роблоксе");
        reg("g_brawl", KIND_GAME, "Brawl Stars", "brawl stars", "бравл старс", "бравл");
        reg("g_fortnite", KIND_GAME, "Fortnite", "fortnite", "фортнайт", "фортнайта");
        reg("g_apex", KIND_GAME, "Apex Legends", "apex legends", "апекс", "apex");
        reg("g_overwatch", KIND_GAME, "Overwatch", "overwatch", "овервотч");
        reg("g_tf2", KIND_GAME, "Team Fortress 2", "team fortress", "tf2", "тим фортресс");
        reg("g_halflife", KIND_GAME, "Half-Life", "half-life", "half life", "халф лайф", "халфа");
        reg("g_portal", KIND_GAME, "Portal", "portal 2", "портал 2");
        reg("g_stalker", KIND_GAME, "S.T.A.L.K.E.R.", "stalker", "сталкер", "сталкера", "сталкере");
        reg("g_metro", KIND_GAME, "Metro", "metro exodus", "метро исход", "метро 2033");
        reg("g_skyrim", KIND_GAME, "Skyrim", "skyrim", "скайрим", "скайриме", "oblivion", "обливион", "morrowind", "морровинд");
        reg("g_fallout", KIND_GAME, "Fallout", "fallout", "фоллаут", "фоллауте", "фолыч");
        reg("g_factorio", KIND_GAME, "Factorio", "factorio", "факторио");
        reg("g_rimworld", KIND_GAME, "RimWorld", "rimworld", "римворлд");
        reg("g_civ", KIND_GAME, "Civilization", "civilization", "цивилизация", "циву", "цивы");
        reg("g_hoi4", KIND_GAME, "Hearts of Iron IV", "hoi4", "хойка", "хойку", "хойке");
        reg("g_sims", KIND_GAME, "The Sims", "sims", "симс", "симсе", "симс4");
        reg("g_tarkov", KIND_GAME, "Escape from Tarkov", "tarkov", "тарков", "таркове");
        reg("g_rust", KIND_GAME, "Rust", "rust", "раст");
        reg("g_helldivers", KIND_GAME, "Helldivers 2", "helldivers", "хеллдайверс");
        reg("g_lethal", KIND_GAME, "Lethal Company", "lethal company", "летал компани");
        reg("g_ultrakill", KIND_GAME, "ULTRAKILL", "ultrakill", "ультракилл");
        reg("g_omori", KIND_GAME, "OMORI", "omori", "омори");
        reg("g_undertale", KIND_GAME, "Undertale", "undertale", "андертейл", "deltarune", "дельтарун");
        reg("g_celeste", KIND_GAME, "Celeste", "celeste", "селеста");
        reg("g_balatro", KIND_GAME, "Balatro", "balatro", "балатро");
        reg("g_deadlock", KIND_GAME, "Deadlock", "deadlock", "дедлок");
        reg("g_marvel", KIND_GAME, "Marvel Rivals", "marvel rivals", "марвел райвалс");
        reg("g_zelda", KIND_GAME, "The Legend of Zelda", "zelda", "зельда", "зельду", "botw", "totk");
        reg("g_animal", KIND_GAME, "Animal Crossing", "animal crossing", "энимал кроссинг");
        reg("g_mario", KIND_GAME, "Super Mario", "super mario", "марио карт", "mario kart");
        reg("g_subnautica", KIND_GAME, "Subnautica", "subnautica", "сабнатика");
        reg("g_outerwilds", KIND_GAME, "Outer Wilds", "outer wilds", "аутер вайлдс");
        reg("g_deathstranding", KIND_GAME, "Death Stranding", "death stranding", "дез стрендинг");
        reg("g_mgs", KIND_GAME, "Metal Gear Solid", "metal gear", "метал гир");
        reg("g_dmc", KIND_GAME, "Devil May Cry", "devil may cry", "девил мей край", "dmc5");
        reg("g_alanwake", KIND_GAME, "Alan Wake", "alan wake", "алан уэйк", "алан вейк");
        reg("g_kcd", KIND_GAME, "Kingdom Come", "kingdom come", "кингдом кам");
        reg("g_expedition33", KIND_GAME, "Clair Obscur: Expedition 33", "expedition 33", "экспедиция 33", "clair obscur");
        reg("g_chess", KIND_GAME, "Chess / Шахматы", "lichess", "chess.com", "шахматы", "шахматах", "шахматами");
        reg("g_osu", KIND_GAME, "osu!", "osu", "осу");
        reg("g_dbd", KIND_GAME, "Dead by Daylight", "dead by daylight", "дбд");
        reg("g_doom", KIND_GAME, "DOOM", "doom eternal", "дум этернал");
        reg("g_bioshock", KIND_GAME, "BioShock", "bioshock", "биошок");
        reg("g_mass", KIND_GAME, "Mass Effect", "mass effect", "масс эффект");
        reg("g_lis", KIND_GAME, "Life is Strange", "life is strange", "лайф из стрендж");
        reg("g_nightinthewoods", KIND_GAME, "Night in the Woods", "night in the woods");
        reg("g_yakuza", KIND_GAME, "Yakuza / Like a Dragon", "yakuza", "якудза", "like a dragon");
        reg("g_cuphead", KIND_GAME, "Cuphead", "cuphead", "капхед");
        reg("g_isaac", KIND_GAME, "Binding of Isaac", "binding of isaac", "айзек");
        reg("g_geometry", KIND_GAME, "Geometry Dash", "geometry dash", "геометри даш");
        reg("g_fnaf", KIND_GAME, "Five Nights at Freddy's", "fnaf", "фнаф");
        reg("g_pubg", KIND_GAME, "PUBG", "pubg", "пабг", "пабге");
        reg("g_warthunder", KIND_GAME, "War Thunder", "war thunder", "вар тандер", "тундра игра");
        reg("g_wot", KIND_GAME, "World of Tanks", "world of tanks", "мир танков", "танки");
        reg("g_wow", KIND_GAME, "World of Warcraft", "world of warcraft", "варкрафт", "warcraft");
        reg("g_ff", KIND_GAME, "Final Fantasy", "final fantasy", "финал фэнтези", "финалка");
        reg("g_monhun", KIND_GAME, "Monster Hunter", "monster hunter", "монстер хантер");
        reg("g_sifu", KIND_GAME, "Sifu", "sifu", "сифу");
        reg("g_phasmo", KIND_GAME, "Phasmophobia", "phasmophobia", "фазмофобия", "фазма");
        reg("g_ittakestwo", KIND_GAME, "It Takes Two", "it takes two", "split fiction", "сплит фикшн");

        // --- Films & Series ---
        reg("f_twinpeaks", KIND_FILM, "Twin Peaks", "twin peaks", "твин пикс");
        reg("f_brba", KIND_FILM, "Breaking Bad", "breaking bad", "во все тяжкие");
        reg("f_bcs", KIND_FILM, "Better Call Saul", "better call saul", "лучше звоните солу");
        reg("f_sopranos", KIND_FILM, "The Sopranos", "sopranos", "сопрано", "клан сопрано");
        reg("f_severance", KIND_FILM, "Severance", "severance", "разделение");
        reg("f_mrrobot", KIND_FILM, "Mr. Robot", "mr robot", "мистер робот");
        reg("f_dark", KIND_FILM, "Dark (сериал)", "тьма сериал", "dark netflix");
        reg("f_blackmirror", KIND_FILM, "Black Mirror", "black mirror", "черное зеркало", "чёрное зеркало");
        reg("f_stranger", KIND_FILM, "Stranger Things", "stranger things", "очень странные дела", "осд");
        reg("f_arcane", KIND_FILM, "Arcane", "arcane", "аркейн");
        reg("f_got", KIND_FILM, "Game of Thrones", "game of thrones", "игра престолов", "игры престолов");
        reg("f_lotr", KIND_FILM, "Lord of the Rings", "lord of the rings", "властелин колец", "хоббит", "hobbit");
        reg("f_hp", KIND_FILM, "Harry Potter", "harry potter", "гарри поттер", "хогвартс", "hogwarts");
        reg("f_sw", KIND_FILM, "Star Wars", "star wars", "звездные войны", "звёздные войны");
        reg("f_dune", KIND_FILM, "Dune", "dune", "дюна", "дюну", "дюне");
        reg("f_interstellar", KIND_FILM, "Interstellar", "interstellar", "интерстеллар");
        reg("f_bladerunner", KIND_FILM, "Blade Runner", "blade runner", "бегущий по лезвию");
        reg("f_matrix", KIND_FILM, "The Matrix", "matrix", "матрица", "матрицу");
        reg("f_fightclub", KIND_FILM, "Fight Club", "fight club", "бойцовский клуб");
        reg("f_donniedarko", KIND_FILM, "Donnie Darko", "donnie darko", "донни дарко");
        reg("f_eternal", KIND_FILM, "Eternal Sunshine", "вечное сияние", "eternal sunshine");
        reg("f_pulpfiction", KIND_FILM, "Pulp Fiction", "pulp fiction", "криминальное чтиво");
        reg("f_tarantino", KIND_FILM, "Tarantino", "tarantino", "тарантино");
        reg("f_nolan", KIND_FILM, "Christopher Nolan", "нолан", "нолана", "oppenheimer", "оппенгеймер", "inception", "начало фильм");
        reg("f_lynch", KIND_FILM, "David Lynch", "линч", "линча", "mulholland", "малхолланд");
        reg("f_tarkovsky", KIND_FILM, "Тарковский", "тарковский", "тарковского", "солярис", "solaris");
        reg("f_wongkarwai", KIND_FILM, "Wong Kar-wai", "вонг карвай", "любовное настроение", "chungking", "чунгкинг");
        reg("f_wesanderson", KIND_FILM, "Wes Anderson", "уэс андерсон", "wes anderson", "будапешт отель");
        reg("f_a24", KIND_FILM, "A24", "a24", "а24", "солнцестояние", "midsommar", "реинкарнация", "hereditary");
        reg("f_truedetective", KIND_FILM, "True Detective", "true detective", "настоящий детектив");
        reg("f_office", KIND_FILM, "The Office", "офис сериал", "майкл скотт");
        reg("f_friends", KIND_FILM, "Friends", "друзья сериал");
        reg("f_house", KIND_FILM, "House M.D.", "доктор хаус");
        reg("f_dexter", KIND_FILM, "Dexter", "dexter", "декстер");
        reg("f_hannibal", KIND_FILM, "Hannibal", "hannibal", "ганнибал");
        reg("f_euphoria", KIND_FILM, "Euphoria", "euphoria", "эйфория сериал");
        reg("f_skins", KIND_FILM, "Skins", "молокососы");
        reg("f_succession", KIND_FILM, "Succession", "succession", "наследники");
        reg("f_boys", KIND_FILM, "The Boys", "the boys", "пацаны сериал");
        reg("f_bojack", KIND_FILM, "BoJack Horseman", "bojack", "боджек");
        reg("f_rickmorty", KIND_FILM, "Rick and Morty", "rick and morty", "рик и морти");
        reg("f_adventuretime", KIND_FILM, "Adventure Time", "adventure time", "время приключений");
        reg("f_gravityfalls", KIND_FILM, "Gravity Falls", "gravity falls", "гравити фолз");
        reg("f_squidgame", KIND_FILM, "Squid Game", "squid game", "игра в кальмара");
        reg("f_whitelotus", KIND_FILM, "The White Lotus", "white lotus", "белый лотос");
        reg("f_spiderverse", KIND_FILM, "Spider-Verse", "spider-verse", "человек паук", "паутина вселенных");
        reg("f_batman", KIND_FILM, "Batman", "batman", "бэтмен", "джокер", "joker");
        reg("f_drive", KIND_FILM, "Drive", "райан гослинг", "gosling");
        reg("f_substance", KIND_FILM, "The Substance", "субстанция");
        reg("f_anora", KIND_FILM, "Anora", "анора", "anora");
        reg("f_shogun", KIND_FILM, "Shōgun", "сегун", "сёгун", "shogun");
        reg("f_fallout_tv", KIND_FILM, "Silo", "укрытие сериал");
        reg("f_balabanov", KIND_FILM, "Балабанов", "балабанов", "балабанова", "брат 2", "жмурки");
        reg("f_gilmore", KIND_FILM, "Gilmore Girls", "gilmore girls", "девочки гилмор");
        reg("f_twilight", KIND_FILM, "Twilight", "сумерки", "twilight");
        reg("f_sherlock", KIND_FILM, "Sherlock", "шерлок", "sherlock");
        reg("f_shameless", KIND_FILM, "Shameless", "бесстыжие", "shameless");
        reg("f_southpark", KIND_FILM, "South Park", "south park", "южный парк");
        reg("f_simpsons", KIND_FILM, "The Simpsons", "симпсоны", "simpsons");

        // --- Anime & Manga ---
        reg("a_eva", KIND_ANIME, "Evangelion", "evangelion", "еванглион", "евангелион", "синдзи", "рей аянами");
        reg("a_lain", KIND_ANIME, "Serial Experiments Lain", "serial experiments lain", "эксперименты лэйн", "лейн");
        reg("a_bebop", KIND_ANIME, "Cowboy Bebop", "cowboy bebop", "ковбой бибоп", "бибоп");
        reg("a_berserk", KIND_ANIME, "Berserk", "berserk", "берсерк", "гатс");
        reg("a_aot", KIND_ANIME, "Attack on Titan", "attack on titan", "атака титанов");
        reg("a_deathnote", KIND_ANIME, "Death Note", "death note", "тетрадь смерти");
        reg("a_csm", KIND_ANIME, "Chainsaw Man", "chainsaw man", "человек бензопила", "бензопила", "макима");
        reg("a_jjk", KIND_ANIME, "Jujutsu Kaisen", "jujutsu kaisen", "магическая битва", "годжо", "магичка");
        reg("a_naruto", KIND_ANIME, "Naruto", "naruto", "наруто", "саске", "акацуки");
        reg("a_onepiece", KIND_ANIME, "One Piece", "one piece", "ван пис", "луффи");
        reg("a_bleach", KIND_ANIME, "Bleach", "блич", "bleach");
        reg("a_jojo", KIND_ANIME, "JoJo's Bizarre Adventure", "jojo", "джоджо");
        reg("a_frieren", KIND_ANIME, "Frieren", "frieren", "фрирен");
        reg("a_dandadan", KIND_ANIME, "Dandadan", "dandadan", "дандадан");
        reg("a_nana", KIND_ANIME, "NANA", "нана аниме", "осаки нана");
        reg("a_ghibli", KIND_ANIME, "Studio Ghibli", "ghibli", "гибли", "миядзаки", "miyazaki", "унесенные призраками", "тоторо", "хаул");
        reg("a_akira", KIND_ANIME, "Akira", "акира", "akira");
        reg("a_gits", KIND_ANIME, "Ghost in the Shell", "ghost in the shell", "призрак в доспехах");
        reg("a_perfectblue", KIND_ANIME, "Satoshi Kon", "perfect blue", "истинная грусть", "паприка аниме", "сатоси кон");
        reg("a_monster", KIND_ANIME, "Monster", "монстр аниме", "урасава");
        reg("a_vinland", KIND_ANIME, "Vinland Saga", "vinland", "винланд");
        reg("a_steinsgate", KIND_ANIME, "Steins;Gate", "steins gate", "врата штейна");
        reg("a_codegeass", KIND_ANIME, "Code Geass", "code geass", "код гиас");
        reg("a_fmab", KIND_ANIME, "Fullmetal Alchemist", "стальной алхимик", "fullmetal alchemist");
        reg("a_hxh", KIND_ANIME, "Hunter x Hunter", "hunter x hunter", "хантер");
        reg("a_mob", KIND_ANIME, "Mob Psycho 100", "mob psycho", "моб психо");
        reg("a_bocchi", KIND_ANIME, "Bocchi the Rock!", "bocchi", "боччи", "одинокий рокер");
        reg("a_punpun", KIND_ANIME, "Oyasumi Punpun", "punpun", "пунпун");
        reg("a_sololeveling", KIND_ANIME, "Solo Leveling", "solo leveling", "поднятие уровня");
        reg("a_cyberpunk_anime", KIND_ANIME, "Edgerunners", "edgerunners", "бегущие по краю");
        reg("a_vagabond", KIND_ANIME, "Vagabond", "vagabond", "бродяга манга");
        reg("a_shinkai", KIND_ANIME, "Makoto Shinkai", "синкай", "макото синкай", "твое имя", "твоё имя");
        reg("a_demonslayer", KIND_ANIME, "Demon Slayer", "demon slayer", "клинок рассекающий");
        reg("a_mha", KIND_ANIME, "My Hero Academia", "геройская академия", "мга");
        reg("a_gintama", KIND_ANIME, "Gintama", "gintama", "гинтама");
        reg("a_apothecary", KIND_ANIME, "The Apothecary Diaries", "монолог фармацевта", "маомао");
        reg("a_dorohedoro", KIND_ANIME, "Dorohedoro", "dorohedoro", "дорохедоро");
        reg("a_initiald", KIND_ANIME, "Initial D", "initial d", "инишиал ди");

        // --- Books ---
        reg("b_dostoevsky", KIND_BOOK, "Достоевский", "достоевский", "достоевского", "карамазовы", "преступление и наказание", "dostoevsky");
        reg("b_kafka", KIND_BOOK, "Франц Кафка", "кафка", "кафки", "kafka");
        reg("b_camus", KIND_BOOK, "Альбер Камю", "камю", "camus", "посторонний книга");
        reg("b_murakami", KIND_BOOK, "Харуки Мураками", "мураками", "murakami");
        reg("b_bulgakov", KIND_BOOK, "Булгаков", "булгаков", "мастер и маргарита");
        reg("b_orwell", KIND_BOOK, "Джордж Оруэлл", "оруэлл", "оруэлла", "1984", "orwell");
        reg("b_pelevin", KIND_BOOK, "Виктор Пелевин", "пелевин", "пелевина");
        reg("b_strugatsky", KIND_BOOK, "Стругацкие", "стругацкие", "стругацких", "пикник на обочине");
        reg("b_tolkien", KIND_BOOK, "Толкин", "толкин", "толкина", "сильмариллион");
        reg("b_king", KIND_BOOK, "Стивен Кинг", "стивен кинг", "стивена кинга");
        reg("b_lovecraft", KIND_BOOK, "Лавкрафт", "лавкрафт", "лавкрафта", "ктулху", "lovecraft");
        reg("b_lem", KIND_BOOK, "Станислав Лем", "станислав лем");
        reg("b_bradbury", KIND_BOOK, "Рэй Брэдбери", "брэдбери", "bradbury");
        reg("b_remark", KIND_BOOK, "Ремарк", "ремарк", "ремарка");
        reg("b_dazai", KIND_BOOK, "Осаму Дадзай", "дадзай", "исповедь неполноценного");
        reg("b_nabokov", KIND_BOOK, "Набоков", "набоков", "набокова");
        reg("b_chekhov", KIND_BOOK, "Чехов", "чехов", "чехова");
        reg("b_gogol", KIND_BOOK, "Гоголь", "гоголь", "гоголя");
        reg("b_tolstoy", KIND_BOOK, "Лев Толстой", "лев толстой", "война и мир");
        reg("b_nietzsche", KIND_BOOK, "Ницше", "ницше", "nietzsche");
        reg("b_tartt", KIND_BOOK, "Донна Тартт", "донна тартт", "тайная история");
        reg("b_huxley", KIND_BOOK, "Олдос Хаксли", "хаксли", "дивный новый мир");
        reg("b_pratchett", KIND_BOOK, "Терри Пратчетт", "пратчетт", "плоский мир");
        reg("b_sanderson", KIND_BOOK, "Брендон Сандерсон", "сандерсон");
        reg("b_brodsky", KIND_BOOK, "Бродский", "бродский", "бродского");
        reg("b_dovlatov", KIND_BOOK, "Довлатов", "довлатов", "довлатова");
        reg("b_wilde", KIND_BOOK, "Оскар Уайльд", "уайльд", "дориан грей");
        reg("b_liu", KIND_BOOK, "Лю Цысинь", "задача трех тел", "задача трёх тел", "цысинь");

        // --- Tech, Gadgets & Retro ---
        reg("t_cybershot", KIND_TECH, "Sony Cyber-shot", "cyber-shot", "cybershot", "кибершот", "сайбершот");
        reg("t_ixus", KIND_TECH, "Canon IXUS / PowerShot", "ixus", "powershot", "мыльница");
        reg("t_fujifilm", KIND_TECH, "Fujifilm", "fujifilm", "фуджи", "фуджифильм", "instax", "инстакс");
        reg("t_polaroid", KIND_TECH, "Polaroid", "polaroid", "полароид");
        reg("t_leica", KIND_TECH, "Leica", "leica", "лейка");
        reg("t_sony_cam", KIND_TECH, "Sony Alpha", "sony a7", "sony alpha", "a6000", "a6400", "zv-e10");
        reg("t_canon", KIND_TECH, "Canon", "canon", "кэнон");
        reg("t_nikon", KIND_TECH, "Nikon", "nikon", "никон");
        reg("t_ricoh", KIND_TECH, "Ricoh GR", "ricoh", "рико");
        reg("t_kodak", KIND_TECH, "Kodak / 35mm film", "kodak", "кодак", "35mm", "35мм", "плёнк", "зенит камера");
        reg("t_ipod", KIND_TECH, "iPod", "ipod", "айпод");
        reg("t_walkman", KIND_TECH, "Sony Walkman", "walkman", "волкман", "плеер кассет");
        reg("t_iphone", KIND_TECH, "iPhone", "iphone", "айфон", "айфона", "айфоне", "ios");
        reg("t_ipad", KIND_TECH, "iPad", "ipad", "айпад", "айпада", "айпаде");
        reg("t_macbook", KIND_TECH, "MacBook", "macbook", "макбук", "макбуке", "macos", "макос");
        reg("t_airpods", KIND_TECH, "AirPods", "airpods", "эйрподс", "аирподс");
        reg("t_thinkpad", KIND_TECH, "ThinkPad", "thinkpad", "синкпад", "синкпаде");
        reg("t_steamdeck", KIND_TECH, "Steam Deck", "steam deck", "стимдек", "стим дек");
        reg("t_switch", KIND_TECH, "Nintendo Switch", "nintendo switch", "нинтендо свич", "свитч", "nintendo", "нинтендо");
        reg("t_3ds", KIND_TECH, "Nintendo 3DS / DS", "3ds", "nintendo ds", "nds", "dsi");
        reg("t_gameboy", KIND_TECH, "Game Boy", "gameboy", "game boy", "геймбой", "gba");
        reg("t_psp", KIND_TECH, "PSP / PS Vita", "psp", "ps vita", "psvita", "псп", "вита");
        reg("t_ps5", KIND_TECH, "PlayStation", "ps5", "ps4", "ps3", "ps2", "playstation", "плойка", "плойку", "плойке");
        reg("t_xbox", KIND_TECH, "Xbox", "xbox", "иксбокс");
        reg("t_vinyl", KIND_TECH, "Vinyl / Винил", "винил", "винилов", "проигрыватель", "пластинк", "vinyl", "turntable");
        reg("t_cd", KIND_TECH, "CD / Кассеты", "кассет", "сиди", "cd плеер", "discman", "minidisc");
        reg("t_linux", KIND_TECH, "Linux", "linux", "линукс", "arch", "арч", "ubuntu", "убунту", "fedora", "nixos", "debian");
        reg("t_android", KIND_TECH, "Android", "android", "андроид", "pixel", "пиксель", "nothing phone");
        reg("t_rtx", KIND_TECH, "PC / RTX", "rtx", "видюха", "видеокарт", "процессор", "ryzen", "сборка пк");
        reg("t_kindle", KIND_TECH, "E-ink / Kindle", "kindle", "киндл", "читалка");
        reg("t_mechkb", KIND_TECH, "Механическая клавиатура", "механика", "свитчи", "кейкап", "keychron", "кастомная клава");
        reg("t_synth", KIND_TECH, "Синтезатор / Ableton", "ableton", "аблетон", "fl studio", "фл студио", "синтезатор", "teenage engineering");
        reg("t_blender", KIND_TECH, "Blender / 3D", "blender", "блендер", "cinema4d", "unreal engine", "unity");
        reg("t_chatgpt", KIND_TECH, "AI / LLM", "chatgpt", "чатгпт", "claude", "клод", "gemini", "midjourney", "нейросеть", "нейронка", "cursor");
        reg("t_github", KIND_TECH, "GitHub / Code", "github", "гитхаб", "vscode", "neovim", "nvim", "docker", "докер", "python", "питон", "kotlin", "rust lang");
        reg("t_sony_wh", KIND_TECH, "Sony XM / IEM", "wh-1000xm", "xm4", "xm5", "koss", "porta pro", "sennheiser", "iem");
        reg("t_casio", KIND_TECH, "Casio / G-Shock", "casio", "касио", "g-shock");
        reg("t_vhs", KIND_TECH, "VHS / Camcorder", "vhs", "вхс", "handycam", "camcorder", "камкордер");
        reg("t_raspberry", KIND_TECH, "Raspberry Pi / Self-host", "raspberry", "homelab", "selfhost", "wireguard", "vless");

        // --- Aesthetics & Subcultures ---
        reg("e_y2k", KIND_AESTHETIC, "Y2K", "y2k", "нулевых", "нулевые", "2000s");
        reg("e_aero", KIND_AESTHETIC, "Frutiger Aero", "frutiger aero", "фрутигер", "skeuomorphism", "скевоморфизм", "aqua");
        reg("e_grunge", KIND_AESTHETIC, "Grunge", "grunge", "гранж", "kinderwhore", "indie sleaze");
        reg("e_goth", KIND_AESTHETIC, "Goth / Dark", "готик", "готическ", "gothic", "darkwear");
        reg("e_cyber", KIND_AESTHETIC, "Cyberpunk / Y2K Cyber", "киберкор", "cybercore", "webcore", "dreamcore", "weirdcore");
        reg("e_liminal", KIND_AESTHETIC, "Liminal / Backrooms", "liminal", "лиминальн", "backrooms", "бэкрумс");
        reg("e_vapor", KIND_AESTHETIC, "Vaporwave / Synthwave", "vaporwave", "вейпорвейв", "synthwave", "синтвейв", "retrowave");
        reg("e_oldmoney", KIND_AESTHETIC, "Old Money / Minimal", "old money", "минимализм", "minimalism", "bauhaus", "баухаус");
        reg("e_academia", KIND_AESTHETIC, "Dark Academia", "dark academia", "дарк академия");
        reg("e_cottage", KIND_AESTHETIC, "Cottagecore / Cozy", "cottagecore", "коттеджкор", "goblincore", "ghiblicore");
        reg("e_gorpcore", KIND_AESTHETIC, "Gorpcore / Techwear", "gorpcore", "горпкор", "techwear", "теквир", "salomon", "arcteryx");
        reg("e_streetwear", KIND_AESTHETIC, "Streetwear / Archive", "streetwear", "стритвир", "archive fashion", "rick owens", "balenciaga", "carhartt");
        reg("e_emo", KIND_AESTHETIC, "Emo / Mid-2000s", "2007", "эмокор", "scene", "alt");
        reg("e_coquette", KIND_AESTHETIC, "Coquette / Soft", "coquette", "кокеткор", "balletcore");
        reg("e_brutalism", KIND_AESTHETIC, "Brutalism / Панельки", "брутализм", "brutalism", "панельк", "хрущевк", "хрущёвк", "постсовет");
        reg("e_midcentury", KIND_AESTHETIC, "Mid-Century Modern", "mid-century", "midcentury", "винтаж", "винтажный", "vintage", "секонд");
        reg("e_digicam", KIND_AESTHETIC, "Digicam / Lo-Fi", "digicam", "диджикам", "lo-fi", "lofi", "лоуфай");
        reg("e_analog", KIND_AESTHETIC, "Analog / Film", "аналогов", "analog", "пленку", "плёнку", "проявка");
        reg("e_animecore", KIND_AESTHETIC, "Otaku / Visual Kei", "visual kei", "harajuku", "харадзюку", "j-fashion", "косплей", "cosplay");
        reg("e_skate", KIND_AESTHETIC, "Skate / BMX", "скейт", "скейтборд", "лонгборд", "сноуборд", "vans", "thrasher");
        reg("e_coffee", KIND_AESTHETIC, "Specialty Coffee / Matcha", "матча", "матчу", "matcha", "раф", "воронка кофе", "фильтр кофе", "specialty", "спешелти");
        reg("e_retro90", KIND_AESTHETIC, "90s Nostalgia", "девяностые", "девяностых", "90s", "ретровейв");
        reg("e_noir", KIND_AESTHETIC, "Noir / Rainy City", "нуар", "noir", "неон", "neon");
        reg("e_diy", KIND_AESTHETIC, "DIY / Zine / Craft", "зин", "коллаж", "скрапбук", "вязание", "вышивка", "керамика");
        reg("e_punk", KIND_AESTHETIC, "Punk / Underground", "панк", "андеграунд", "underground", "постпанк", "post-punk");

        // --- Notable cultural domains ---
        NOTABLE_DOMAINS.put("letterboxd.com", "Letterboxd");
        NOTABLE_DOMAINS.put("kinopoisk.ru", "Кинопоиск");
        NOTABLE_DOMAINS.put("imdb.com", "IMDb");
        NOTABLE_DOMAINS.put("discogs.com", "Discogs");
        NOTABLE_DOMAINS.put("rateyourmusic.com", "RateYourMusic");
        NOTABLE_DOMAINS.put("last.fm", "Last.fm");
        NOTABLE_DOMAINS.put("bandcamp.com", "Bandcamp");
        NOTABLE_DOMAINS.put("soundcloud.com", "SoundCloud");
        NOTABLE_DOMAINS.put("spotify.com", "Spotify");
        NOTABLE_DOMAINS.put("open.spotify.com", "Spotify");
        NOTABLE_DOMAINS.put("music.yandex.ru", "Яндекс Музыка");
        NOTABLE_DOMAINS.put("music.apple.com", "Apple Music");
        NOTABLE_DOMAINS.put("genius.com", "Genius");
        NOTABLE_DOMAINS.put("flickr.com", "Flickr");
        NOTABLE_DOMAINS.put("are.na", "Are.na");
        NOTABLE_DOMAINS.put("pinterest.com", "Pinterest");
        NOTABLE_DOMAINS.put("pin.it", "Pinterest");
        NOTABLE_DOMAINS.put("tumblr.com", "Tumblr");
        NOTABLE_DOMAINS.put("cosmos.so", "Cosmos");
        NOTABLE_DOMAINS.put("store.steampowered.com", "Steam");
        NOTABLE_DOMAINS.put("steamcommunity.com", "Steam");
        NOTABLE_DOMAINS.put("itch.io", "itch.io");
        NOTABLE_DOMAINS.put("backloggd.com", "Backloggd");
        NOTABLE_DOMAINS.put("shikimori.one", "Shikimori");
        NOTABLE_DOMAINS.put("shikimori.me", "Shikimori");
        NOTABLE_DOMAINS.put("myanimelist.net", "MyAnimeList");
        NOTABLE_DOMAINS.put("anilist.co", "AniList");
        NOTABLE_DOMAINS.put("mangalib.me", "MangaLib");
        NOTABLE_DOMAINS.put("goodreads.com", "Goodreads");
        NOTABLE_DOMAINS.put("livelib.ru", "LiveLib");
        NOTABLE_DOMAINS.put("github.com", "GitHub");
        NOTABLE_DOMAINS.put("habr.com", "Habr");
        NOTABLE_DOMAINS.put("stackoverflow.com", "StackOverflow");
        NOTABLE_DOMAINS.put("figma.com", "Figma");
        NOTABLE_DOMAINS.put("behance.net", "Behance");
        NOTABLE_DOMAINS.put("dribbble.com", "Dribbble");
        NOTABLE_DOMAINS.put("reddit.com", "Reddit");
        NOTABLE_DOMAINS.put("youtube.com", "YouTube");
        NOTABLE_DOMAINS.put("youtu.be", "YouTube");
        NOTABLE_DOMAINS.put("twitch.tv", "Twitch");
        NOTABLE_DOMAINS.put("tiktok.com", "TikTok");
        NOTABLE_DOMAINS.put("instagram.com", "Instagram");
        NOTABLE_DOMAINS.put("x.com", "X/Twitter");
        NOTABLE_DOMAINS.put("twitter.com", "X/Twitter");
        NOTABLE_DOMAINS.put("wikipedia.org", "Wikipedia");
        NOTABLE_DOMAINS.put("ru.wikipedia.org", "Wikipedia");
        NOTABLE_DOMAINS.put("en.wikipedia.org", "Wikipedia");
        NOTABLE_DOMAINS.put("avito.ru", "Avito");
        NOTABLE_DOMAINS.put("4pda.to", "4PDA");
        NOTABLE_DOMAINS.put("dtf.ru", "DTF");
        NOTABLE_DOMAINS.put("boosty.to", "Boosty");
        NOTABLE_DOMAINS.put("notion.so", "Notion");
        NOTABLE_DOMAINS.put("obsidian.md", "Obsidian");
        NOTABLE_DOMAINS.put("lichess.org", "Lichess");
        NOTABLE_DOMAINS.put("chess.com", "Chess.com");
    }

    private IosgramWrappedEntities() {
    }

    public static List<EntityDef> allDefinitions() {
        return Collections.unmodifiableList(DEFS);
    }

    public static EntityDef byId(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public static String normalize(String s) {
        if (s == null) return "";
        final StringBuilder sb = new StringBuilder(s.length());
        boolean prevSpace = true;
        for (int i = 0; i < s.length(); i++) {
            char c = Character.toLowerCase(s.charAt(i));
            if (c == 'ё') c = 'е';
            if (Character.isLetterOrDigit(c) || c == '-' || c == '.') {
                sb.append(c);
                prevSpace = false;
            } else if (!prevSpace) {
                sb.append(' ');
                prevSpace = true;
            }
        }
        final int len = sb.length();
        if (len > 0 && sb.charAt(len - 1) == ' ') {
            sb.setLength(len - 1);
        }
        return sb.toString();
    }

    /**
     * Extracts matching cultural entities and notable domains from a single message.
     * Each distinct entity is counted at most once per message.
     */
    public static void extractFromText(String text, Map<String, Integer> entityCountsOut,
                                       Map<String, String> entityKindOut) {
        if (text == null || text.isEmpty() || entityCountsOut == null) return;
        final String trimmed = text.length() > 1600 ? text.substring(0, 1600) : text;
        final String lower = trimmed.toLowerCase(Locale.ROOT);
        final Set<String> seen = new HashSet<>();

        // 1. Notable URL domains
        if (lower.contains("http") || lower.contains(".com") || lower.contains(".ru")
                || lower.contains(".org") || lower.contains(".io") || lower.contains(".fm")
                || lower.contains(".na") || lower.contains(".me") || lower.contains(".to")
                || lower.contains(".tv") || lower.contains(".so") || lower.contains(".be")
                || lower.contains(".it") || lower.contains(".net") || lower.contains(".one")) {
            for (Map.Entry<String, String> e : NOTABLE_DOMAINS.entrySet()) {
                final String dom = e.getKey();
                final int idx = lower.indexOf(dom);
                if (idx >= 0 && isDomainBoundary(lower, idx, dom.length())) {
                    final String key = "dom:" + dom;
                    if (seen.add(key)) {
                        inc(entityCountsOut, e.getValue());
                        if (entityKindOut != null) entityKindOut.put(e.getValue(), KIND_DOMAIN);
                    }
                }
            }
        }

        // 2. Normalized space-separated text
        final String norm = normalize(trimmed);
        if (norm.isEmpty()) return;

        // Multi-word aliases (padded boundary check)
        if (norm.indexOf(' ') >= 0) {
            final String padded = " " + norm + " ";
            for (Map.Entry<String, EntityDef> e : MULTI_ALIAS.entrySet()) {
                if (padded.contains(" " + e.getKey() + " ")) {
                    final EntityDef d = e.getValue();
                    if (seen.add(d.id)) {
                        inc(entityCountsOut, d.displayName);
                        if (entityKindOut != null) entityKindOut.put(d.displayName, d.kind);
                    }
                }
            }
        }

        // Single-word aliases
        int start = 0;
        final int n = norm.length();
        while (start < n) {
            int end = norm.indexOf(' ', start);
            if (end < 0) end = n;
            final String tok = stripEdgePunct(norm.substring(start, end));
            if (tok.length() >= 3) {
                final EntityDef d = SINGLE_ALIAS.get(tok);
                if (d != null && seen.add(d.id)) {
                    inc(entityCountsOut, d.displayName);
                    if (entityKindOut != null) entityKindOut.put(d.displayName, d.kind);
                }
            }
            start = end + 1;
        }
    }

    /**
     * Extracts meaningful 2-word and 3-word phrases (excluding URLs, digits-only, and pure stop-word pairs).
     * Never keeps phrases containing phone-like numbers, emails, or single-char noise.
     */
    public static void extractPhrases(String text, Map<String, Integer> phrasesOut) {
        if (text == null || text.length() < 5 || phrasesOut == null) return;
        final String lower = (text.length() > 600 ? text.substring(0, 600) : text).toLowerCase(Locale.ROOT);
        if (lower.contains("http://") || lower.contains("https://") || lower.contains("@")) {
            return;
        }
        final List<String> tokens = new ArrayList<>();
        final StringBuilder cur = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (c == 'ё') c = 'е';
            if (Character.isLetter(c)) {
                cur.append(c);
            } else {
                if (cur.length() > 0) {
                    if (cur.length() <= 20) tokens.add(cur.toString());
                    cur.setLength(0);
                }
                if (c == '.' || c == '!' || c == '?' || c == '\n' || c == ';' || c == ',') {
                    flushPhraseSegment(tokens, phrasesOut);
                    tokens.clear();
                }
            }
        }
        if (cur.length() > 0 && cur.length() <= 20) tokens.add(cur.toString());
        flushPhraseSegment(tokens, phrasesOut);
    }

    private static void flushPhraseSegment(List<String> tokens, Map<String, Integer> out) {
        final int n = tokens.size();
        if (n < 2) return;
        final Set<String> seen = new HashSet<>();
        for (int i = 0; i < n - 1; i++) {
            final String a = tokens.get(i);
            final String b = tokens.get(i + 1);
            if (a.length() < 2 || b.length() < 2 || a.equals(b)) continue;
            final boolean aStop = PHRASE_STOP.contains(a);
            final boolean bStop = PHRASE_STOP.contains(b);
            if (!aStop || !bStop) {
                if (aStop && a.length() <= 2 && b.length() <= 3) continue;
                if (bStop && b.length() <= 2 && a.length() <= 3) continue;
                final String bi = a + " " + b;
                if (bi.length() >= 7 && bi.length() <= 34 && !isNoisePhrase(bi) && seen.add(bi)) {
                    inc(out, bi);
                }
            }
            if (i < n - 2) {
                final String c = tokens.get(i + 2);
                if (c.length() < 2 || c.equals(b)) continue;
                final boolean cStop = PHRASE_STOP.contains(c);
                int contentCnt = (aStop ? 0 : 1) + (bStop ? 0 : 1) + (cStop ? 0 : 1);
                if (contentCnt >= 2) {
                    final String tri = a + " " + b + " " + c;
                    if (tri.length() >= 11 && tri.length() <= 40 && !isNoisePhrase(tri) && seen.add(tri)) {
                        inc(out, tri);
                    }
                }
            }
        }
    }

    public static MessageHabits analyzeHabits(String text) {
        final MessageHabits h = new MessageHabits();
        if (text == null) return h;
        final String tr = text.trim();
        final int len = tr.length();
        h.isShort = len > 0 && len <= 14;
        h.isLong = len >= 200;
        h.hasEllipsis = tr.contains("...") || tr.indexOf('\u2026') >= 0;
        h.hasQuestion = tr.indexOf('?') >= 0;
        h.hasExclaim = tr.indexOf('!') >= 0;
        int letters = 0;
        int upper = 0;
        boolean firstLetterSeen = false;
        boolean firstIsLower = false;
        for (int i = 0; i < len; i++) {
            final char c = tr.charAt(i);
            if (Character.isLetter(c)) {
                letters++;
                if (Character.isUpperCase(c)) upper++;
                if (!firstLetterSeen) {
                    firstLetterSeen = true;
                    firstIsLower = Character.isLowerCase(c);
                }
            }
        }
        h.isCaps = letters >= 5 && upper * 10 >= letters * 7;
        h.isLowercase = letters >= 4 && firstIsLower && !h.isCaps;
        final String low = tr.toLowerCase(Locale.ROOT);
        h.hasLaugh = low.contains("хах") || low.contains("аха") || low.contains("хех")
            || low.contains("хихи") || low.contains("ржу") || low.contains("ору")
            || low.contains("ахах") || low.contains("haha") || low.contains("hehe")
            || low.contains("lmao") || low.contains("lmfao") || low.contains("лол")
            || low.contains(")))") || low.contains("😂") || low.contains("🤣") || low.contains("💀");
        return h;
    }

    /** Computes 64-bit difference hash from a 9x8 row-major grayscale array (length 72). */
    public static long computeDHash9x8(int[] gray72) {
        if (gray72 == null || gray72.length < 72) return 0L;
        long hash = 0L;
        int bit = 0;
        for (int y = 0; y < 8; y++) {
            final int row = y * 9;
            for (int x = 0; x < 8; x++) {
                if (gray72[row + x] > gray72[row + x + 1]) {
                    hash |= (1L << bit);
                }
                bit++;
            }
        }
        return hash;
    }

    public static int hammingDistance(long a, long b) {
        return Long.bitCount(a ^ b);
    }

    public static boolean isStopPhraseWord(String w) {
        return w == null || w.length() < 2 || PHRASE_STOP.contains(w);
    }

    public static String topKindLabel(String kind, boolean ru) {
        if (KIND_GAME.equals(kind)) return ru ? "Игра" : "Game";
        if (KIND_FILM.equals(kind)) return ru ? "Кино / сериал" : "Film / Series";
        if (KIND_ANIME.equals(kind)) return ru ? "Аниме / манга" : "Anime / Manga";
        if (KIND_BOOK.equals(kind)) return ru ? "Книга" : "Book";
        if (KIND_TECH.equals(kind)) return ru ? "Техника" : "Tech";
        if (KIND_AESTHETIC.equals(kind)) return ru ? "Эстетика" : "Aesthetic";
        if (KIND_DOMAIN.equals(kind)) return ru ? "Площадка" : "Platform";
        return "";
    }

    private static boolean isDomainBoundary(String s, int idx, int len) {
        if (idx > 0) {
            final char before = s.charAt(idx - 1);
            if (Character.isLetterOrDigit(before) || before == '-') return false;
        }
        final int afterIdx = idx + len;
        if (afterIdx < s.length()) {
            final char after = s.charAt(afterIdx);
            if (Character.isLetterOrDigit(after) || after == '-') return false;
        }
        return true;
    }

    private static String stripEdgePunct(String s) {
        int a = 0;
        int b = s.length();
        while (a < b && (s.charAt(a) == '-' || s.charAt(a) == '.')) a++;
        while (b > a && (s.charAt(b - 1) == '-' || s.charAt(b - 1) == '.')) b--;
        return (a == 0 && b == s.length()) ? s : s.substring(a, b);
    }

    private static final String[] NOISE_PHRASE_SUBSTRINGS = {
        "назовите код", "код подтвержден", "одноразов", "код или", "или назовите",
        "действуют только", "действует только", "никому не сообща", "код авторизац",
        "код верификац", "код доступ", "код для входа", "ваш код", "смс код", "sms код",
        "пароль для", "пункт выдач", "пункте выдач", "готов к выдач", "номер заказ",
        "статус заказ", "курьер доставит", "списано со", "зачислено на", "пополнени",
        "баланс карт", "оплатите заказ", "промокод", "срок действия", "код безопасности",
        "подтвердите вход", "введите код", "получите по коду", "показать qr",
        "verification code", "one-time", "passcode", "confirm code", "security code",
        "do not share", "login code", "your code is", "valid for", "order number"
    };

    private static final Set<String> NOISE_PHRASE_WORDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "код", "кода", "коду", "кодом", "пароль", "пароля", "смс", "otp", "pin", "cvv",
        "назовите", "подтверждения", "подтвердите", "авторизации", "верификации",
        "одноразовый", "одноразовые", "действуют", "промокод", "заказа", "курьер", "списано"
    )));

    /** Returns true if a phrase looks like an OTP/delivery/bank/service notification fragment. */
    public static boolean isNoisePhrase(String phrase) {
        if (phrase == null) return true;
        final String p = phrase.trim().toLowerCase(Locale.ROOT);
        if (p.length() < 5) return true;
        for (int i = 0; i < p.length(); i++) {
            if (Character.isDigit(p.charAt(i))) return true;
        }
        for (String sub : NOISE_PHRASE_SUBSTRINGS) {
            if (p.contains(sub)) return true;
        }
        final String[] parts = p.split("\\s+");
        if (parts.length < 2) return true;
        int noiseHits = 0;
        for (String w : parts) {
            if (NOISE_PHRASE_WORDS.contains(w)) noiseHits++;
        }
        return noiseHits >= 1;
    }

    /**
     * Filters out service/OTP/bot noise phrases and deduplicates overlapping/sub-n-grams
     * (e.g. preferring "доброй ночи сладких" over both "доброй ночи" and "ночи сладких"
     * when counts are comparable, and collapsing overlapping word windows).
     */
    public static List<Map.Entry<String, Integer>> cleanAndDedupePhrases(
            Map<String, Integer> raw, int minCount, int maxOut) {
        if (raw == null || raw.isEmpty() || maxOut <= 0) return Collections.emptyList();
        final List<Map.Entry<String, Integer>> entries = new ArrayList<>();
        for (Map.Entry<String, Integer> e : raw.entrySet()) {
            if (e.getKey() == null || e.getValue() == null) continue;
            if (e.getValue() < minCount) continue;
            final String clean = e.getKey().trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (isNoisePhrase(clean)) continue;
            entries.add(new java.util.AbstractMap.SimpleEntry<>(clean, e.getValue()));
        }
        Collections.sort(entries, new Comparator<Map.Entry<String, Integer>>() {
            @Override
            public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                final int ca = a.getValue();
                final int cb = b.getValue();
                // Within 15% of count, prefer the fuller (longer) phrase
                if (Math.abs(ca - cb) <= Math.max(2, Math.max(ca, cb) / 6)) {
                    final int lc = Integer.compare(b.getKey().length(), a.getKey().length());
                    if (lc != 0) return lc;
                }
                final int cc = Integer.compare(cb, ca);
                return cc != 0 ? cc : Integer.compare(b.getKey().length(), a.getKey().length());
            }
        });

        final List<Map.Entry<String, Integer>> kept = new ArrayList<>();
        final List<String[]> keptWords = new ArrayList<>();
        for (Map.Entry<String, Integer> cand : entries) {
            if (kept.size() >= maxOut) break;
            final String cp = cand.getKey();
            final String[] cw = cp.split(" ");
            final String paddedC = " " + cp + " ";
            boolean duplicate = false;
            for (int i = 0; i < kept.size(); i++) {
                final String kp = kept.get(i).getKey();
                final String paddedK = " " + kp + " ";
                if (paddedK.contains(paddedC)) {
                    duplicate = true;
                    break;
                }
                if (paddedC.contains(paddedK)) {
                    // Replace shorter with longer if candidate has strong support
                    if (cand.getValue() * 4 >= kept.get(i).getValue() * 3) {
                        kept.set(i, cand);
                        keptWords.set(i, cw);
                    }
                    duplicate = true;
                    break;
                }
                // Collapse overlapping adjacent n-grams (e.g. "a b c" vs "b c d" or shared content bigram)
                final String[] kw = keptWords.get(i);
                int shared = 0;
                for (String w : cw) {
                    if (w.length() < 3) continue;
                    for (String kw0 : kw) {
                        if (w.equals(kw0)) { shared++; break; }
                    }
                }
                final int minLen = Math.min(cw.length, kw.length);
                if (shared >= 2 || (minLen == 2 && shared >= 1 && (cw[cw.length - 1].equals(kw[0]) || kw[kw.length - 1].equals(cw[0])))) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                kept.add(cand);
                keptWords.add(cw);
            }
        }
        return kept;
    }

    private static void inc(Map<String, Integer> map, String key) {
        final Integer prev = map.get(key);
        map.put(key, prev == null ? 1 : prev + 1);
    }
}
