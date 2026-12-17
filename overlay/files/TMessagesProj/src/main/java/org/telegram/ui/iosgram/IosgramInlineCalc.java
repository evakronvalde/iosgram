package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.GlassRim;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

public final class IosgramInlineCalc {
    private static final String MAGNITUDE_GROUP = "(?:тыс(?:яч[аи]?)?\\.?|млн\\.?|миллион(?:а|ов)?|лям(?:а|ов)?|млрд\\.?|миллиард(?:а|ов)?|косар(?:ь|я|ей)|[kкmмb](?![a-zа-яё]))";
    private static final Pattern PERCENT_DELTA_PATTERN = Pattern.compile("(?iu)(?:^|\\s)(-?\\d+(?:[.,]\\d+)?)\\s*([+\\-−])\\s*(\\d+(?:[.,]\\d+)?)\\s*%\\s*(=?)\\s*$");
    private static final Pattern DISCOUNT_PATTERN = Pattern.compile("(?iu)(?:^|\\s)(?:скидк[аиу]|discount|минус)\\s*(\\d+(?:[.,]\\d+)?)\\s*%\\s*(?:от|с|на|from|of|off)?\\s*(\\d+(?:[.,]\\d+)?)\\s*(=?)\\s*$");
    private static final Pattern REVERSE_RU_CURR_PATTERN = Pattern.compile("(?iu)(?:сколько\\s+(?:будет\\s+)?(?:в|во)\\s+([a-zа-яё]{2,14})\\s+(\\d+(?:[.,]\\d+)?)(?:\\s*(" + MAGNITUDE_GROUP + "))?\\s*([a-zа-яё$€£¥₽₸₴₺฿₾֏₼₹₩★]{1,14})|(?:поч[её]м|переведи)\\s+(\\d+(?:[.,]\\d+)?)(?:\\s*(" + MAGNITUDE_GROUP + "))?\\s*([a-zа-яё$€£¥₽₸₴₺฿₾֏₼₹₩★]{1,14})(?:\\s+(?:в|во)\\s+([a-zа-яё]{2,14}))?)\\s*\\??\\s*(=?)\\s*$");
    private static final Pattern THOUSANDS_SPACE_PATTERN = Pattern.compile("(\\d)[\\u00A0\\u202F ](\\d{3})(?!\\d)");
    private static final String SYM_PREFIX_GROUP = "(?:HK\\$|NT\\$|NZ\\$|R\\$|C\\$|A\\$|S\\$|S/|E£|[€$£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨])";
    private static final String TOKEN_CHARS = "[a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18}";
    private static final String TRAILING_NOISE = "(?:\\s*(?:это\\s+сколько|сколько\\s+будет|сколько|плиз|пожалуйста|\\?+))?";
    private static final HashMap<String, UnitDef> UNITS;
    private static final Pattern PERCENT_OF_PATTERN = Pattern.compile("(?iu)(?:^|\\s)(-?\\d+(?:[.,]\\d+)?)\\s*%\\s*(?:от|of)\\s*(-?\\d+(?:[.,]\\d+)?)\\s*(=?)\\s*$");
    private static final Pattern TZ_PATTERN = Pattern.compile("(?iu)(?:^|\\s)(\\d{1,2}):(\\d{2})\\s*(am|pm)?\\s+([a-zа-яё_+\\-/]{2,18})(?:\\s+(?:в|to|in|->|→)\\s+([a-zа-яё_+\\-/]{2,18}))?\\s*(=?)\\s*$");
    private static final Pattern TZ_ANYWHERE_PATTERN = Pattern.compile("(?iu)(?:^|\\b)(\\d{1,2}):(\\d{2})\\s*(am|pm)?\\s+([a-zа-яё_+\\-/]{2,16})(?:\\s+(?:в|to|in|->|→)\\s+([a-zа-яё_+\\-/]{2,16}))?(?=\\b|\\s|$|[.,!?])");
    private static final Pattern FEET_INCHES_PATTERN = Pattern.compile("(?iu)(?:^|[\\s:=-])(?:(?:мой\\s+|его\\s+|её\\s+|ее\\s+)?(?:рост|height|size|размер)\\s*[:=-]?\\s*)?(\\d{1,2})\\s*(?:['’′`]|ft\\.?|foot|feet|фут(?:а|ов)?|ф\\.?)\\s*(\\d{1,2}(?:[.,]\\d+)?)?\\s*(?:[\"”″]|in\\.?|inch(?:es)?|дюйм(?:а|ов)?|д\\.?)?(?:\\s+(?:в|to|in|->|→)\\s*(см|cm|м|m))?(?:\\s*(?:это\\s+сколько|сколько\\s+будет|сколько|плиз|пожалуйста|\\?+))?\\s*(=?)\\s*$");
    private static final Pattern FEET_INCHES_ANYWHERE = Pattern.compile("(?iu)(?:^|[\\s:=-])(?:(?:рост|height)\\s*[:=-]?\\s*)?(\\d{1,2})\\s*(?:['’′`]|\\s*(?:ft\\.?|foot|feet|фут(?:а|ов)?))\\s*(\\d{1,2}(?:[.,]\\d+)?)\\s*(?:[\"”″]|in\\.?|inch(?:es)?|дюйм(?:а|ов)?)?(?=\\b|\\s|$|[.,!?])");
    private static final Pattern WORLD_CLOCK_PATTERN = Pattern.compile("(?iu)(?:^|\\s)(?:(?:сколько\\s+(?:сейчас\\s+)?времен[ия]|какое\\s+время|который\\s+час|время|сейчас|time|clock|now)\\s+(?:в|во|на|in|at)?\\s*([a-zа-яё\\-]{2,22})|([a-zа-яё\\-]{2,22})\\s+(?:время|time|сейчас))\\s*\\??\\s*(=?)\\s*$");
    private static final Pattern PREFIX_CURR_PATTERN = Pattern.compile("(?iu)(?:^|\\s)((?:HK\\$|NT\\$|NZ\\$|R\\$|C\\$|A\\$|S\\$|S/|E£|[€$£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨]))\\s*(\\d+(?:[.,]\\d+)?)(?:\\s*((?:тыс(?:яч[аи]?)?\\.?|млн\\.?|миллион(?:а|ов)?|млрд\\.?|миллиард(?:а|ов)?|[kкmм](?![a-zа-яё]))))?(?:\\s+(?:в|во|на|to|in|->|→)\\s+([a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18}))?(?:\\s*(?:это\\s+сколько|сколько\\s+будет|сколько|плиз|пожалуйста|\\?+))?\\s*(=?)\\s*$");
    private static final Pattern PREFIX_CURR_ANYWHERE = Pattern.compile("(?iu)(?:^|\\s)((?:HK\\$|NT\\$|NZ\\$|R\\$|C\\$|A\\$|S\\$|S/|E£|[€$£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨]))\\s*(\\d+(?:[.,]\\d+)?)(?:\\s*((?:тыс(?:яч[аи]?)?\\.?|млн\\.?|миллион(?:а|ов)?|млрд\\.?|миллиард(?:а|ов)?|[kкmм](?![a-zа-яё]))))?(?:\\s+(?:в|во|на|to|in|->|→)\\s+([a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18}))?(?=\\b|\\s|$|[.,!?])");
    private static final Pattern UNIT_OR_CURR_PATTERN = Pattern.compile("(?iu)(?:^|\\s)(-?\\d+(?:[.,]\\d+)?)(?:\\s*((?:тыс(?:яч[аи]?)?\\.?|млн\\.?|миллион(?:а|ов)?|млрд\\.?|миллиард(?:а|ов)?|[kкmм](?![a-zа-яё]))))?\\s*°?\\s*([a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18})(?:\\s+(?:в|во|на|to|in|->|→)\\s+°?([a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18}))?(?:\\s*(?:это\\s+сколько|сколько\\s+будет|сколько|плиз|пожалуйста|\\?+))?\\s*(=?)\\s*$");
    private static final Pattern UNIT_OR_CURR_ANYWHERE = Pattern.compile("(?iu)(?:^|\\s)(-?\\d+(?:[.,]\\d+)?)(?:\\s*((?:тыс(?:яч[аи]?)?\\.?|млн\\.?|миллион(?:а|ов)?|млрд\\.?|миллиард(?:а|ов)?|[kкmм](?![a-zа-яё]))))?\\s*°?\\s*([a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18})(?:\\s+(?:в|во|на|to|in|->|→)\\s+°?([a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18}))?(?=\\b|\\s|$|[.,!?])");
    private static final Pattern TAIL_MATH_PATTERN = Pattern.compile("(?:^|[\\s:;])((?:sqrt|sin|cos|tan)?[\\d().,+\\-*×/÷^%\\s]{3,64})\\s*(=?)\\s*$", 2);
    private static final HashMap<String, String> ZONE_ALIASES = new HashMap<>();
    private static final HashMap<String, String> ZONE_LABELS = new HashMap<>();
    private static final ConcurrentHashMap<String, Double> USD_RATES = new ConcurrentHashMap<>();
    private static final HashMap<String, String> CURR_ALIASES = new HashMap<>();
    private static final HashMap<String, String> CURR_SYMBOLS = new HashMap<>();
    private static final Set<String> NON_FIAT_CODES = new HashSet();
    private static volatile long lastRatesAttemptMs = 0;
    private static volatile long lastRatesSuccessMs = 0;
    private static volatile long lastCryptoSuccessMs = 0;
    private static volatile String ratesSourceLabel = "";
    private static volatile boolean cacheHydrated = false;
    private static final long RATES_TTL_MS = 2L * 60L * 60L * 1000L;       // 2 hours when fresh
    private static final long RATES_RETRY_MS = 2L * 60L * 1000L;          // 2 min retry after failure/offline

    private IosgramInlineCalc() {
    }

    public static final class EvalResult {
        public final String displayChip;
        public final boolean endsWithEquals;
        public final int exprStartIndex;
        public final String sourceSummary;
        public final String valueToInsert;

        EvalResult(String str, String str2, String str3, boolean z, int i) {
            this.sourceSummary = str;
            this.displayChip = str2;
            this.valueToInsert = str3;
            this.endsWithEquals = z;
            this.exprStartIndex = i;
        }
    }

    static {
        putZone("Europe/Moscow", "МСК", "msk", "мск", "moscow", "москва", "москве", "спб", "питер", "питере", "петербург", "петербурге", "spb", "казань", "казани", "сочи");
        putZone("UTC", "UTC", "utc", "gmt", "гринвич", "гринвичу");
        putZone("Europe/Paris", "Париж", "paris", "париж", "париже", "франция", "франции");
        putZone("Europe/Berlin", "Берлин", "cet", "cest", "berlin", "берлин", "берлине", "frankfurt", "франкфурт", "франкфурте", "мюнхен", "мюнхене", "германия", "германии");
        putZone("Europe/Rome", "Рим", "rome", "рим", "риме", "милан", "милане", "италия", "италии");
        putZone("Europe/Madrid", "Мадрид", "madrid", "мадрид", "мадриде", "барселона", "барселоне", "испания", "испании");
        putZone("Europe/Amsterdam", "Амстердам", "amsterdam", "амстердам", "амстердаме", "нидерланды");
        putZone("Europe/Vienna", "Вена", "vienna", "вена", "вене", "австрия", "австрии");
        putZone("Europe/Zurich", "Цюрих", "zurich", "цюрих", "цюрихе", "женева", "женеве", "швейцария", "швейцарии");
        putZone("Europe/Lisbon", "Лиссабон", "lisbon", "лиссабон", "лиссабоне", "португалия", "португалии");
        putZone("Europe/Athens", "Афины", "athens", "афины", "афинах", "греция", "греции", "кипр", "кипре");
        putZone("Europe/Stockholm", "Стокгольм", "stockholm", "стокгольм", "стокгольме", "осло", "oslo", "копенгаген", "copenhagen");
        putZone("Europe/Helsinki", "Хельсинки", "helsinki", "хельсинки", "рига", "риге", "таллин", "таллине", "вильнюс", "вильнюсе");
        putZone("Europe/London", "Лондон", "london", "лондон", "лондоне", "bst", "uk", "англия", "англии", "британия", "британии");
        putZone("America/New_York", "Нью-Йорк", "ny", "nyc", "est", "edt", "нью-йорк", "нью-йорке", "ньюйорк", "ньюйорке", "вашингтон", "вашингтоне", "майами", "бостон", "бостоне");
        putZone("America/Los_Angeles", "Лос-Анджелес", "la", "pst", "pdt", "sf", "лос-анджелес", "лос-анджелесе", "сан-франциско", "сиэтл", "сиэтле", "калифорния", "калифорнии");
        putZone("America/Chicago", "Чикаго", "cst", "cdt", "chicago", "чикаго", "техас", "техасе");
        putZone("America/Toronto", "Торонто", "toronto", "торонто", "ванкувер");
        putZone("America/Mexico_City", "Мехико", "mexico", "мехико", "мексика", "мексике");
        putZone("America/Sao_Paulo", "Сан-Паулу", "brt", "сан-паулу", "рио", "бразилия", "бразилии");
        putZone("America/Argentina/Buenos_Aires", "Буэнос-Айрес", "buenos-aires", "буэнос-айрес", "буэнос-айресе", "аргентина", "аргентине");
        putZone("Asia/Tokyo", "Токио", "tokyo", "токио", "jst", "япония", "японии", "осака", "осаке");
        putZone("Asia/Seoul", "Сеул", "seoul", "сеул", "сеуле", "kst", "корея", "корее");
        putZone("Asia/Shanghai", "Пекин", "beijing", "пекин", "пекине", "cst_cn", "shanghai", "шанхай", "шанхае", "китай", "китае");
        putZone("Asia/Hong_Kong", "Гонконг", "hk", "hkt", "гонконг", "гонконге");
        putZone("Asia/Singapore", "Сингапур", "sg", "sgt", "сингапур", "сингапуре");
        putZone("Asia/Kolkata", "Индия", "ist", "дели", "мумбаи", "индия", "индии", "гоа");
        putZone("Asia/Dubai", "Дубай", "dubai", "дубай", "дубае", "gst", "оаэ", "абу-даби");
        putZone("Asia/Jerusalem", "Тель-Авив", "jerusalem", "иерусалим", "иерусалиме", "тель-авив", "тель-авиве", "израиль", "израиле");
        putZone("Africa/Cairo", "Каир", "cairo", "каир", "каире", "египет", "египте");
        putZone("Asia/Almaty", "Алматы", "almaty", "алматы", "astana", "астана", "астане", "казахстан", "казахстане");
        putZone("Asia/Tashkent", "Ташкент", "tashkent", "ташкент", "ташкенте", "узбекистан", "узбекистане", "самарканд");
        putZone("Asia/Bishkek", "Бишкек", "bishkek", "бишкек", "бишкеке", "кыргызстан");
        putZone("Asia/Baku", "Баку", "baku", "баку", "азербайджан");
        putZone("Europe/Kyiv", "Киев", "kyiv", "kiev", "киев", "киеве");
        putZone("Europe/Minsk", "Минск", "minsk", "минск", "минске", "беларусь", "беларуси");
        putZone("Asia/Yekaterinburg", "Екб", "ekb", "екб", "екатеринбург", "екатеринбурге", "yekaterinburg");
        putZone("Asia/Novosibirsk", "Нск", "nsk", "нск", "новосибирск", "новосибирске", "novosibirsk");
        putZone("Asia/Krasnoyarsk", "Крск", "krsk", "красноярск", "красноярске");
        putZone("Asia/Irkutsk", "Ирк", "irk", "иркутск", "иркутске");
        putZone("Asia/Vladivostok", "Владивосток", "vvo", "владивосток", "владивостоке", "vladivostok", "хабаровск", "хабаровске");
        putZone("Europe/Kaliningrad", "Калининград", "klgd", "калининград", "калининграде");
        putZone("Europe/Samara", "Самара", "samara", "самара", "самаре");
        putZone("Europe/Istanbul", "Стамбул", "istanbul", "стамбул", "стамбуле", "анталья", "анталье", "турция", "турции", "trt");
        putZone("Asia/Bangkok", "Бангкок", "bangkok", "бангкок", "бангкоке", "ict", "пхукет", "пхукете", "таиланд", "таиланде");
        putZone("Asia/Makassar", "Бали", "bali", "бали", "денпасар");
        putZone("Asia/Ho_Chi_Minh", "Хошимин", "hcmc", "вьетнам", "вьетнаме", "ханой", "ханое", "нячанг");
        putZone("Asia/Tbilisi", "Тбилиси", "tbilisi", "тбилиси", "батуми", "грузия", "грузии");
        putZone("Asia/Yerevan", "Ереван", "yerevan", "ереван", "ереване", "армения", "армении");
        putZone("Europe/Warsaw", "Варшава", "warsaw", "варшава", "варшаве", "польша", "польше");
        putZone("Europe/Prague", "Прага", "prague", "прага", "праге", "чехия", "чехии");
        putZone("Europe/Belgrade", "Белград", "belgrade", "белград", "белграде", "сербия", "сербии");
        putZone("Australia/Sydney", "Сидней", "sydney", "сидней", "сиднее", "мельбурн", "мельбурне", "aest");
        regCurr("USD", 1.0d, "$", "$", "usd", "dollar", "dollars", "доллар", "доллара", "долларов", "доллары", "долларах", "бакс", "бакса", "баксов", "баксы", "уе", "у.е.");
        regCurr("EUR", 0.94d, "€", "€", "eur", "euro", "euros", "евро");
        regCurr("GBP", 0.79d, "£", "£", "gbp", "sterling", "фунт_стерлингов", "фунтов_стерлингов");
        regCurr("CHF", 0.885d, "CHF", "chf", "франк", "франка", "франков", "шв.франк");
        regCurr("JPY", 153.5d, "¥", "¥", "jpy", "yen", "иена", "иены", "иен", "йена", "йены", "йен");
        regCurr("CNY", 7.25d, "¥", "cny", "rmb", "yuan", "юань", "юаня", "юаней");
        regCurr("RUB", 97.5d, "₽", "₽", "rub", "rur", "руб", "руб.", "рубли", "рубль", "рубля", "рублей", "рублю", "рублем", "рублём", "рублях", "р", "р.", "деревянных");
        regCurr("UAH", 41.6d, "₴", "₴", "uah", "грн", "грн.", "гривна", "гривны", "гривен", "гривну");
        regCurr("KZT", 498.0d, "₸", "₸", "kzt", "тенге", "тг", "тг.");
        regCurr("BYN", 3.33d, "Br", "byn", "byr", "бел.руб", "белруб", "б.р.");
        regCurr("UZS", 12860.0d, "сум", "uzs", "сум", "сума", "сумов");
        regCurr("KGS", 86.8d, "сом", "kgs", "сом", "сома", "сомов");
        regCurr("TJS", 10.9d, "SM", "tjs", "сомони");
        regCurr("TMT", 3.5d, "TMT", "tmt", "манат_тм");
        regCurr("AZN", 1.7d, "₼", "₼", "azn", "манат", "маната", "манатов");
        regCurr("GEL", 2.74d, "₾", "₾", "gel", "лари");
        regCurr("AMD", 393.0d, "֏", "֏", "amd", "драм", "драма", "драмов");
        regCurr("MDL", 18.2d, "MDL", "mdl", "молд.лей", "леев");
        regCurr("PLN", 4.06d, "zł", "pln", "zł", "zl", "zloty", "злотый", "злотых", "злота");
        regCurr("CZK", 23.8d, "Kč", "czk", "kč", "kc", "koruna", "чеш.крона", "крон", "крона", "кроны");
        regCurr("HUF", 386.0d, "Ft", "huf", "ft", "forint", "форинт", "форинта", "форинтов");
        regCurr("RON", 4.68d, "lei", "ron", "lei", "рум.лей");
        regCurr("BGN", 1.84d, "лв", "bgn", "лв", "лев", "лева", "левов");
        regCurr("RSD", 110.0d, "дин.", "rsd", "дин", "динар", "динара", "динаров");
        regCurr("SEK", 10.9d, "kr", "sek", "kr", "шв.крона");
        regCurr("NOK", 11.1d, "kr", "nok", "норв.крона");
        regCurr("DKK", 7.01d, "kr", "dkk", "дат.крона");
        regCurr("ISK", 138.0d, "kr", "isk", "исл.крона");
        regCurr("ALL", 93.0d, "ALL", "all", "лек", "леков");
        regCurr("MKD", 57.8d, "ден", "mkd", "денар");
        regCurr("BAM", 1.84d, "KM", "bam");
        regCurr("TRY", 34.9d, "₺", "₺", "try", "tl", "lira", "лир", "лира", "лиры");
        regCurr("AED", 3.6725d, "AED", "aed", "dh", "dhs", "дирхам", "дирхама", "дирхамов");
        regCurr("SAR", 3.75d, "SAR", "sar", "риял", "рияла", "риялов", "риал");
        regCurr("ILS", 3.72d, "₪", "₪", "ils", "nis", "шекель", "шекеля", "шекелей");
        regCurr("QAR", 3.64d, "QAR", "qar", "катар.риял");
        regCurr("KWD", 0.307d, "KWD", "kwd", "кув.динар");
        regCurr("BHD", 0.376d, "BHD", "bhd", "бахр.динар");
        regCurr("OMR", 0.385d, "OMR", "omr", "оман.риал");
        regCurr("JOD", 0.709d, "JOD", "jod", "иорд.динар");
        regCurr("IQD", 1310.0d, "IQD", "iqd", "ирак.динар");
        regCurr("IRR", 42100.0d, "IRR", "irr", "иран.риал");
        regCurr("LBP", 89500.0d, "LBP", "lbp");
        regCurr("SYP", 13000.0d, "SYP", "syp");
        regCurr("YER", 250.0d, "YER", "yer");
        regCurr("EGP", 49.6d, "E£", "e£", "egp", "ег.фунт");
        regCurr("MAD", 10.0d, "MAD", "mad", "мар.дирхам");
        regCurr("DZD", 134.0d, "DZD", "dzd");
        regCurr("TND", 3.14d, "TND", "tnd");
        regCurr("LYD", 4.86d, "LYD", "lyd");
        regCurr("KRW", 1405.0d, "₩", "₩", "krw", "won", "вон", "вона", "воны");
        regCurr("INR", 84.5d, "₹", "₹", "inr", "rupee", "rupees", "рупия", "рупии", "рупий");
        regCurr("THB", 34.5d, "฿", "฿", "thb", "baht", "бат", "бата", "батов");
        regCurr("VND", 25400.0d, "₫", "₫", "vnd", "dong", "донг", "донга", "донгов");
        regCurr("IDR", 15900.0d, "Rp", "idr", "rp", "rupiah", "инд.рупия");
        regCurr("MYR", 4.46d, "RM", "myr", "rm", "ringgit", "ринггит", "ринггитов");
        regCurr("SGD", 1.34d, "S$", "s$", "sgd", "синг.доллар");
        regCurr("HKD", 7.78d, "HK$", "hk$", "hkd", "гонк.доллар");
        regCurr("TWD", 32.5d, "NT$", "nt$", "twd", "ntd", "тайв.доллар");
        regCurr("PHP", 58.7d, "₱", "₱", "php", "фил.песо");
        regCurr("PKR", 278.0d, "₨", "₨", "pkr", "пак.рупия");
        regCurr("BDT", 119.5d, "৳", "৳", "bdt", "taka", "така");
        regCurr("LKR", 291.0d, "LKR", "lkr", "шрил.рупия");
        regCurr("NPR", 135.0d, "NPR", "npr", "непал.рупия");
        regCurr("MNT", 3410.0d, "₮", "₮", "mnt", "тугрик", "тугрика", "тугриков");
        regCurr("MMK", 2100.0d, "MMK", "mmk", "кьят");
        regCurr("KHR", 4060.0d, "KHR", "khr", "риель");
        regCurr("LAK", 21900.0d, "₭", "₭", "lak", "кип");
        regCurr("BND", 1.34d, "BND", "bnd");
        regCurr("MOP", 8.01d, "MOP", "mop");
        regCurr("MVR", 15.4d, "MVR", "mvr", "руфия");
        regCurr("AFN", 68.5d, "AFN", "afn", "афгани");
        regCurr("AUD", 1.54d, "A$", "a$", "aud", "австр.доллар");
        regCurr("NZD", 1.7d, "NZ$", "nz$", "nzd", "новозел.доллар");
        regCurr("FJD", 2.27d, "FJD", "fjd");
        regCurr("PGK", 3.98d, "PGK", "pgk");
        regCurr("CAD", 1.4d, "C$", "c$", "cad", "кан.доллар");
        regCurr("MXN", 20.3d, "MXN", "mxn", "мекс.песо", "песо");
        regCurr("BRL", 5.82d, "R$", "r$", "brl", "real", "reais", "реал", "реала", "реалов");
        regCurr("ARS", 1010.0d, "ARS", "ars", "арг.песо");
        regCurr("CLP", 975.0d, "CLP", "clp", "чил.песо");
        regCurr("COP", 4410.0d, "COP", "cop", "колумб.песо");
        regCurr("PEN", 3.77d, "S/", "s/", "pen", "соль", "солей");
        regCurr("UYU", 42.8d, "UYU", "uyu");
        regCurr("PYG", 7800.0d, "₲", "₲", "pyg", "гуарани");
        regCurr("BOB", 6.91d, "BOB", "bob", "боливиано");
        regCurr("VES", 46.5d, "VES", "ves", "боливар");
        regCurr("CRC", 509.0d, "₡", "₡", "crc", "колон");
        regCurr("DOP", 60.3d, "DOP", "dop");
        regCurr("GTQ", 7.72d, "GTQ", "gtq", "кетсаль");
        regCurr("HNL", 25.2d, "HNL", "hnl");
        regCurr("NIO", 36.8d, "NIO", "nio");
        regCurr("PAB", 1.0d, "PAB", "pab", "бальбоа");
        regCurr("JMD", 158.0d, "JMD", "jmd");
        regCurr("TTD", 6.78d, "TTD", "ttd");
        regCurr("BSD", 1.0d, "BSD", "bsd");
        regCurr("BBD", 2.0d, "BBD", "bbd");
        regCurr("CUP", 24.0d, "CUP", "cup");
        regCurr("HTG", 131.0d, "HTG", "htg");
        regCurr("SRD", 35.4d, "SRD", "srd");
        regCurr("GYD", 209.0d, "GYD", "gyd");
        regCurr("BZD", 2.0d, "BZD", "bzd");
        regCurr("AWG", 1.79d, "AWG", "awg");
        regCurr("ANG", 1.79d, "ANG", "ang");
        regCurr("XCD", 2.7d, "XCD", "xcd");
        regCurr("ZAR", 18.1d, "R", "zar", "rand", "рэнд", "рэнда", "рэндов", "ранд");
        regCurr("NGN", 1680.0d, "₦", "₦", "ngn", "naira", "найра");
        regCurr("KES", 129.5d, "KSh", "kes", "ksh", "шиллинг");
        regCurr("GHS", 15.8d, "₵", "₵", "ghs", "седи");
        regCurr("ETB", 123.0d, "ETB", "etb", "быр");
        regCurr("TZS", 2650.0d, "TZS", "tzs");
        regCurr("UGX", 3680.0d, "UGX", "ugx");
        regCurr("RWF", 1380.0d, "RWF", "rwf");
        regCurr("ZMW", 27.2d, "ZMW", "zmw");
        regCurr("BWP", 13.7d, "BWP", "bwp", "пула");
        regCurr("MUR", 46.6d, "MUR", "mur");
        regCurr("SCR", 13.9d, "SCR", "scr");
        regCurr("XOF", 616.0d, "CFA", "xof", "cfa");
        regCurr("XAF", 616.0d, "FCFA", "xaf", "fcfa");
        regCurr("XPF", 112.0d, "XPF", "xpf");
        regCurr("AOA", 915.0d, "AOA", "aoa");
        regCurr("MZN", 63.9d, "MZN", "mzn");
        regCurr("NAD", 18.1d, "NAD", "nad");
        regCurr("MWK", 1735.0d, "MWK", "mwk");
        regCurr("BIF", 2910.0d, "BIF", "bif");
        regCurr("CDF", 2850.0d, "CDF", "cdf");
        regCurr("DJF", 177.7d, "DJF", "djf");
        regCurr("GMD", 71.5d, "GMD", "gmd");
        regCurr("GNF", 8630.0d, "GNF", "gnf");
        regCurr("LSL", 18.1d, "LSL", "lsl");
        regCurr("MGA", 4660.0d, "MGA", "mga");
        regCurr("MRU", 39.8d, "MRU", "mru");
        regCurr("SLL", 22600.0d, "SLL", "sll");
        regCurr("SOS", 571.0d, "SOS", "sos");
        regCurr("SSP", 3200.0d, "SSP", "ssp");
        regCurr("SDG", 601.0d, "SDG", "sdg");
        regCurr("SZL", 18.1d, "SZL", "szl");
        regCurr("CVE", 103.6d, "CVE", "cve");
        regNonFiat("USDT", 1.0d, "USDT", "usdt", "тезер");
        regNonFiat("USDC", 1.0d, "USDC", "usdc");
        regNonFiat("DAI", 1.0d, "DAI", "dai");
        regNonFiat("TON", 0.17857142857142858d, "TON", "ton", "toncoin", "тон", "тона", "тонов");
        regNonFiat("BTC", 1.0638297872340426E-5d, "BTC", "btc", "bitcoin", "биткоин", "биткоина", "биткоинов", "биток");
        regNonFiat("ETH", 2.9850746268656717E-4d, "ETH", "eth", "ethereum", "эфир", "эфира", "эфиров");
        regNonFiat("SOL", 0.00425531914893617d, "SOL", "sol", "solana", "солана");
        regNonFiat("BNB", 0.0015625d, "BNB", "bnb");
        regNonFiat("XRP", 0.6896551724137931d, "XRP", "xrp", "рипл");
        regNonFiat("DOGE", 2.564102564102564d, "DOGE", "doge", "доги");
        regNonFiat("TRX", 5.0d, "TRX", "trx", "трон");
        regNonFiat("LTC", 0.01020408163265306d, "LTC", "ltc", "лайткоин");
        regNonFiat("ADA", 1.0204081632653061d, "ADA", "ada", "кардано");
        regNonFiat("AVAX", 0.024390243902439025d, "AVAX", "avax");
        regNonFiat("LINK", 0.05555555555555555d, "LINK", "link");
        regNonFiat("DOT", 0.12195121951219513d, "DOT", "dot");
        regNonFiat("NOT", 117.6470588235294d, "NOT", "notcoin", "ноткоин");
        regNonFiat(StarsController.currency, 55.55555555555556d, "★", "★", "xtr", "stars", "star", "звезд", "звёзд", "звезды", "звёзды", "звезда");
        regNonFiat("XAU", 3.773584905660377E-4d, "XAU", "xau", "унц.золота");
        regNonFiat("XAG", 0.03225806451612903d, "XAG", "xag", "унц.серебра");
        UNITS = new HashMap<>();
        regUnit("len", 1000.0d, "км", "mi", "mi", "km", "км", "километр", "километра", "километров", "километрах");
        regUnit("len", 1.0d, "м", "ft", "ft", "m", "м", "метр", "метра", "метров", "метрах");
        regUnit("len", 0.01d, "см", "in", "in", "cm", "см", "сантиметр", "сантиметра", "сантиметров", "сантиметрах");
        regUnit("len", 0.001d, "мм", "in", "in", "mm", "мм", "миллиметр", "миллиметров");
        regUnit("len", 1609.344d, "миль", "km", "km", "mi", "mile", "miles", "миля", "мили", "миль", "милях");
        regUnit("len", 0.3048d, "фт", "m", "m", "ft", "foot", "feet", "фут", "фута", "футов", "футах");
        regUnit("len", 0.0254d, "дюйм.", "cm", "cm", "in", "inch", "inches", "дюйм", "дюйма", "дюймов", "дюймах");
        regUnit("len", 0.9144d, "ярд.", "m", "m", "yd", "yard", "yards", "ярд", "ярдов");
        regUnit("mass", 1000000.0d, "т", "lb", "lb", IosgramChatMenu.KIND_TAB, "tonn", "тонна", "тонны", "тонн");
        regUnit("mass", 1000.0d, "кг", "lb", "lb", "kg", "кг", "килограмм", "килограмма", "килограммов");
        regUnit("mass", 1.0d, "г", "oz", "oz", "g", "г", "гр", "грамм", "грамма", "граммов");
        regUnit("mass", 453.59237d, "фунт.", "kg", "kg", "lb", "lbs", "pound", "pounds", "фунт", "фунта", "фунтов");
        regUnit("mass", 28.349523125d, "унц.", "g", "g", "oz", "ounce", "ounces", "унция", "унции", "унций");
        regUnit("temp", 1.0d, "°C", "f", "f", "c", "с", "celsius", "цельсий", "цельсия");
        regUnit("temp", 2.0d, "°F", "c", "c", "f", "ф", "fahrenheit", "фаренгейт", "фаренгейта");
        regUnit("temp", 3.0d, "K", "c", "f", "k", "kelvin", "кельвин");
        regUnit("vol", 1.0d, "л", "gal", "gal", IosgramChatMenu.KIND_LINK, "л", "литр", "литра", "литров");
        regUnit("vol", 0.001d, "мл", "floz", "floz", "ml", "мл", "миллилитр", "миллилитров");
        regUnit("vol", 3.785411784d, "гал.", IosgramChatMenu.KIND_LINK, IosgramChatMenu.KIND_LINK, "gal", "gallon", "gallons", "галлон", "галлона", "галлонов");
        regUnit("vol", 0.0295735296d, "fl oz", "ml", "ml", "floz", "oz_fl");
        regUnit("vol", 0.236588d, "стак.", "ml", "floz", "cup", "cups", "стакан", "стакана", "стаканов");
        regUnit("vol", 0.0147868d, "ст.л.", "ml", "floz", "tbsp", "ст.л");
        regUnit("vol", 0.00492892d, "ч.л.", "ml", "floz", "tsp", "ч.л");
        regUnit("area", 1.0d, "м²", "sqft", "sqft", "m2", "м2", "м²", "кв.м");
        regUnit("area", 10000.0d, "га", "acre", "acre", "ha", "га", "гектар", "гектаров");
        regUnit("area", 100.0d, "сот.", "m2", "sqft", "сотка", "сотки", "соток");
        regUnit("area", 4046.85642d, "акр.", "ha", "ha", "acre", "acres", "акр", "акра", "акров");
        regUnit("area", 0.09290304d, "ft²", "m2", "m2", "sqft", "ft2", "кв.фут");
        regUnit("speed", 0.2777777777777778d, "км/ч", "mph", "mph", "km/h", "kmh", "км/ч", "кмч");
        regUnit("speed", 0.44704d, "миль/ч", "km/h", "km/h", "mph", "миль/ч");
        regUnit("speed", 1.0d, "м/с", "km/h", "mph", "m/s", "мс", "м/с");
        regUnit("speed", 0.514444d, "узл.", "km/h", "mph", "kt", "knots", "узел", "узла", "узлов");
        regUnit(IosgramChatMenu.S_DATA, 1048576.0d, "ТБ", "gb", "gb", "tb", "тб", "терабайт");
        regUnit(IosgramChatMenu.S_DATA, 1024.0d, "ГБ", "mb", "mb", "gb", "гб", "гигабайт");
        regUnit(IosgramChatMenu.S_DATA, 1.0d, "МБ", "gb", "gb", "mb", "мб", "мегабайт");
        regUnit(IosgramChatMenu.S_POWER, 1.0d, "кВт", "hp", "hp", "kw", "квт", "киловатт");
        regUnit(IosgramChatMenu.S_POWER, 0.73549875d, "л.с.", "kw", "kw", "hp", "лс", "л.с", "л.с.");
        regUnit("press", 1.0d, "бар", "psi", "psi", "bar", "бар");
        regUnit("press", 1.01325d, "атм", "bar", "psi", "atm", "атм");
        regUnit("press", 0.0689476d, "psi", "bar", "bar", "psi");
        regUnit("energy", 1.0d, "ккал", "kj", "kj", "kcal", "ккал", "кал");
        regUnit("energy", 0.239006d, "кДж", "kcal", "kcal", "kj", "кдж");
        regUnit("fuel", 1.0d, "л/100км", "mpg", "mpg", "л/100км", "l/100km");
        regUnit("fuel", 2.0d, "mpg", "л/100км", "л/100км", "mpg");
        // Expanded units & RU declensions (audit #6)
        regUnit("len", 0.001d, "мм", "in", "in", "миллиметра", "миллиметрах");
        regUnit("len", 0.9144d, "ярд.", "m", "m", "ярда", "ярдах");
        regUnit("len", 1852.0d, "мор.миль", "km", "mi", "nmi", "мор.миля", "мор.мили", "мор.миль");
        regUnit("len", 1.0E-6d, "мкм", "mm", "in", "um", "мкм", "микрон", "микрона");
        regUnit("mass", 0.001d, "мг", "g", "oz", "mg", "мг", "миллиграмм", "миллиграмма", "миллиграммов");
        regUnit("mass", 0.2d, "кар.", "g", "oz", "ct", "carat", "carats", "карат", "карата", "каратов");
        regUnit("mass", 16380.4964d, "пуд.", "kg", "lb", "пуд", "пуда", "пудов");
        regUnit("mass", 1000.0d, "кг", "lb", "lb", "кило", "килограммах");
        regUnit("vol", 0.001d, "мл", "floz", "floz", "миллилитра", "миллилитрах");
        regUnit("vol", 0.0147868d, "ст.л.", "ml", "floz", "ст.л.");
        regUnit("vol", 0.00492892d, "ч.л.", "ml", "floz", "ч.л.");
        regUnit("vol", 0.473176473d, "пинт.", "l", "floz", "pt", "pint", "pints", "пинта", "пинты", "пинт");
        regUnit("vol", 158.987294928d, "барр.", "l", "gal", "bbl", "barrel", "barrels", "баррель", "барреля", "баррелей");
        regUnit("vol", 1000.0d, "м³", "l", "gal", "m3", "м3", "м³", "куб", "куба", "кубов");
        regUnit("area", 1000000.0d, "км²", "ha", "acre", "km2", "км2", "км²", "кв.км");
        regUnit("area", 1.0E-4d, "см²", "m2", "sqft", "cm2", "см2", "см²", "кв.см");
        regUnit("area", 10000.0d, "га", "acre", "acre", "гектара", "гектарах");
        regUnit(IosgramChatMenu.S_DATA, 0.0009765625d, "КБ", "mb", "mb", "kb", "кб", "килобайт", "килобайта");
        regUnit(IosgramChatMenu.S_DATA, 9.5367431640625E-7d, "Б", "kb", "kb", "byte", "bytes", "байт", "байта", "байтов");
        regUnit(IosgramChatMenu.S_DATA, 1024.0d, "ГБ", "mb", "mb", "гигабайта", "гигабайтов", "гиг", "гига", "гигов");
        regUnit(IosgramChatMenu.S_DATA, 1.0d, "МБ", "gb", "gb", "мегабайта", "мегабайтов");
        regUnit(IosgramChatMenu.S_DATA, 1048576.0d, "ТБ", "gb", "gb", "терабайта", "терабайтов");
        regUnit("bitrate", 1.0d, "Мбит/с", "mb_s", "mb_s", "mbps", "мбит", "мбит/с", "mbit");
        regUnit("bitrate", 1000.0d, "Гбит/с", "mbps", "mbps", "gbps", "гбит", "гбит/с", "gbit");
        regUnit("bitrate", 8.0d, "МБ/с", "mbps", "mbps", "mb_s", "мб/с", "mb/s");
        regUnit("press", 0.00133322368d, "мм рт.ст.", "bar", "psi", "mmhg", "торр", "torr", "ммртст");
        regUnit("press", 0.01d, "кПа", "bar", "psi", "kpa", "кпа");
        regUnit("press", 1.0E-5d, "Па", "kpa", "psi", "pa", "па");
        regUnit(IosgramChatMenu.S_POWER, 0.001d, "Вт", "kw", "hp", "вт", "ватт", "ватта", "watt", "watts");
        regUnit(IosgramChatMenu.S_POWER, 0.745699872d, "hp (US)", "kw", "kw", "bhp");
        regUnit("energy", 0.0002390057d, "Дж", "kj", "kcal", "дж", "джоуль", "джоулей", "joule");
        regUnit("energy", 0.859845d, "Втч", "kcal", "kj", "wh", "втч", "вт\u00b7ч");
        regUnit("energy", 859.845d, "кВтч", "kj", "kcal", "kwh", "квтч", "квт\u00b7ч");
        regUnit("time", 1.0d, "сек", "min", "min", "sec", "secs", "second", "seconds", "сек", "секунд", "секунды", "секунда");
        regUnit("time", 60.0d, "мин", "hr", "hr", "min", "mins", "minute", "minutes", "мин", "минут", "минуты", "минута");
        regUnit("time", 3600.0d, "ч", "min", "min", "hr", "hrs", "hour", "hours", "час", "часа", "часов");
        regUnit("time", 86400.0d, "дн.", "hr", "hr", "day", "days", "день", "дня", "дней", "сут", "суток");
        regUnit("time", 604800.0d, "нед.", "day", "day", "week", "weeks", "нед", "неделя", "недели", "недель");
        // Extra natural RU currency aliases
        CURR_ALIASES.put("бакс", "USD"); CURR_ALIASES.put("бакса", "USD"); CURR_ALIASES.put("баксов", "USD");
        CURR_ALIASES.put("долларах", "USD"); CURR_ALIASES.put("рублях", "RUB"); CURR_ALIASES.put("деревянных", "RUB");
        CURR_ALIASES.put("евриков", "EUR"); CURR_ALIASES.put("юанях", "CNY"); CURR_ALIASES.put("дирхам", "AED");
        CURR_ALIASES.put("дирхама", "AED"); CURR_ALIASES.put("дирхамов", "AED"); CURR_ALIASES.put("лир", "TRY");
        CURR_ALIASES.put("лиры", "TRY"); CURR_ALIASES.put("лира", "TRY"); CURR_ALIASES.put("бат", "THB");
        CURR_ALIASES.put("бата", "THB"); CURR_ALIASES.put("батов", "THB"); CURR_ALIASES.put("лари", "GEL");
        CURR_ALIASES.put("драм", "AMD"); CURR_ALIASES.put("драмов", "AMD"); CURR_ALIASES.put("тенге", "KZT");
        CURR_ALIASES.put("вон", "KRW"); CURR_ALIASES.put("иен", "JPY"); CURR_ALIASES.put("йен", "JPY");
        CURR_ALIASES.put("тонкоин", "TON"); CURR_ALIASES.put("тонкоинов", "TON"); CURR_ALIASES.put("биток", "BTC");
        CURR_ALIASES.put("битка", "BTC"); CURR_ALIASES.put("биткоин", "BTC"); CURR_ALIASES.put("биткоина", "BTC");
        CURR_ALIASES.put("эфир", "ETH"); CURR_ALIASES.put("эфира", "ETH"); CURR_ALIASES.put("солана", "SOL");
        CURR_ALIASES.put("юсдт", "USD"); CURR_ALIASES.put("usdt", "USD"); CURR_ALIASES.put("usdc", "USD");
    }

    private static void putZone(String str, String str2, String... strArr) {
        ZONE_LABELS.put(str, str2);
        for (String str3 : strArr) {
            ZONE_ALIASES.put(str3.toLowerCase(Locale.ROOT), str);
        }
    }

    private static void regCurr(String str, double d, String str2, String... strArr) {
        USD_RATES.put(str, Double.valueOf(d));
        CURR_SYMBOLS.put(str, str2);
        CURR_ALIASES.put(str.toLowerCase(Locale.ROOT), str);
        for (String str3 : strArr) {
            CURR_ALIASES.put(str3.toLowerCase(Locale.ROOT), str);
        }
    }

    private static void regNonFiat(String str, double d, String str2, String... strArr) {
        NON_FIAT_CODES.add(str);
        regCurr(str, d, str2, strArr);
    }

    private static void hydrateCachedRatesOnce() {
        if (cacheHydrated) return;
        cacheHydrated = true;
        try {
            final android.content.SharedPreferences sp = IosgramConfig.prefs();
            final String fiatStr = sp.getString("inline_calc_rates_json", null);
            if (!TextUtils.isEmpty(fiatStr)) {
                applyRatesJson(new JSONObject(fiatStr));
                lastRatesSuccessMs = sp.getLong("inline_calc_rates_ts", 0L);
                ratesSourceLabel = sp.getString("inline_calc_rates_src", "");
            }
            final String cryptoStr = sp.getString("inline_calc_crypto_json", null);
            if (!TextUtils.isEmpty(cryptoStr)) {
                final JSONObject cj = new JSONObject(cryptoStr);
                final Iterator<String> it = cj.keys();
                while (it.hasNext()) {
                    final String k = it.next();
                    final double v = cj.optDouble(k, 0.0d);
                    if (v > 0.0d) USD_RATES.put(k, Double.valueOf(v));
                }
                lastCryptoSuccessMs = sp.getLong("inline_calc_crypto_ts", 0L);
            }
        } catch (Throwable ignore) {
        }
    }

    private static void ensureFreshRatesAsync() {
        hydrateCachedRatesOnce();
        final long now = System.currentTimeMillis();
        final boolean fiatFresh = lastRatesSuccessMs > 0 && (now - lastRatesSuccessMs) < RATES_TTL_MS;
        final boolean cryptoFresh = lastCryptoSuccessMs > 0 && (now - lastCryptoSuccessMs) < RATES_TTL_MS;
        if (fiatFresh && cryptoFresh) {
            return;
        }
        if (now - lastRatesAttemptMs < RATES_RETRY_MS) {
            return;
        }
        lastRatesAttemptMs = now;
        Utilities.globalQueue.postRunnable(IosgramInlineCalc::lambda_ensureFreshRatesAsync_0);
    }

    static void lambda_ensureFreshRatesAsync_0() {
        final long now = System.currentTimeMillis();
        final boolean isRu = "RUB".equals(regionalCurrency());
        boolean fiatOk = false;
        String src = "";
        final JSONObject mergedFiat = new JSONObject();

        // 1) World rates via open.er-api.com -> jsDelivr fawazahmed0 -> Frankfurter (ECB)
        try {
            final String raw = IosgramHttp.getString("https://open.er-api.com/v6/latest/USD", 4500, 160000);
            if (!TextUtils.isEmpty(raw)) {
                final JSONObject rates = new JSONObject(raw).optJSONObject("rates");
                if (rates != null && rates.optDouble("EUR", 0.0d) > 0.0d) {
                    applyRatesJson(rates);
                    copyJsonNumbers(rates, mergedFiat);
                    fiatOk = true;
                    src = "ER-API";
                }
            }
        } catch (Throwable ignore) {
        }

        if (!fiatOk) {
            try {
                final String raw = IosgramHttp.getString("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.json", 4500, 180000);
                if (!TextUtils.isEmpty(raw)) {
                    final JSONObject usd = new JSONObject(raw).optJSONObject("usd");
                    if (usd != null && usd.optDouble("eur", 0.0d) > 0.0d) {
                        applyRatesJson(usd);
                        copyJsonNumbers(usd, mergedFiat);
                        fiatOk = true;
                        src = "CurrencyAPI";
                    }
                }
            } catch (Throwable ignore) {
            }
        }

        // 2) Central Bank of Russia (always fast & unblocked inside Russia, authoritative RUB pairs!)
        if (isRu || !fiatOk) {
            try {
                final String cbrRaw = IosgramHttp.getString("https://www.cbr-xml-daily.ru/daily_json.js", 4500, 160000);
                if (!TextUtils.isEmpty(cbrRaw)) {
                    final JSONObject valute = new JSONObject(cbrRaw).optJSONObject("Valute");
                    if (valute != null) {
                        final JSONObject usdObj = valute.optJSONObject("USD");
                        final double usdRub = usdObj != null ? usdObj.optDouble("Value", 0.0d) / Math.max(1.0d, usdObj.optDouble("Nominal", 1.0d)) : 0.0d;
                        if (usdRub > 1.0d) {
                            final JSONObject cbrRates = new JSONObject();
                            cbrRates.put("USD", 1.0d);
                            cbrRates.put("RUB", usdRub);
                            final Iterator<String> it = valute.keys();
                            while (it.hasNext()) {
                                final String code = it.next();
                                final JSONObject vo = valute.optJSONObject(code);
                                if (vo == null) continue;
                                final double nom = Math.max(1.0d, vo.optDouble("Nominal", 1.0d));
                                final double valRub = vo.optDouble("Value", 0.0d) / nom;
                                if (valRub > 0.0d) {
                                    // Units of `code` per 1 USD = usdRub / valRub
                                    cbrRates.put(code.toUpperCase(Locale.ROOT), usdRub / valRub);
                                }
                            }
                            applyRatesJson(cbrRates);
                            copyJsonNumbers(cbrRates, mergedFiat);
                            fiatOk = true;
                            src = IosgramConfig.t("ЦБ РФ", "CBR");
                        }
                    }
                }
            } catch (Throwable ignore) {
            }
        }

        if (!fiatOk) {
            try {
                final String raw = IosgramHttp.getString("https://api.frankfurter.app/latest?from=USD", 4500, 64000);
                if (!TextUtils.isEmpty(raw)) {
                    final JSONObject rates = new JSONObject(raw).optJSONObject("rates");
                    if (rates != null) {
                        rates.put("USD", 1.0d);
                        applyRatesJson(rates);
                        copyJsonNumbers(rates, mergedFiat);
                        fiatOk = true;
                        src = "ECB";
                    }
                }
            } catch (Throwable ignore) {
            }
        }

        if (fiatOk) {
            lastRatesSuccessMs = now;
            ratesSourceLabel = src;
            IosgramConfig.prefs().edit()
                .putString("inline_calc_rates_json", mergedFiat.toString())
                .putLong("inline_calc_rates_ts", now)
                .putString("inline_calc_rates_src", src)
                .apply();
        }

        // 3) Crypto rates: CoinGecko -> OKX (reliable in RU!) -> Binance fallback, persisted to prefs!
        boolean cryptoOk = false;
        final JSONObject cryptoSave = new JSONObject();
        try {
            final String cg = IosgramHttp.getString("https://api.coingecko.com/api/v3/simple/price?ids=the-open-network,bitcoin,ethereum,solana,binancecoin,ripple,dogecoin,tron,litecoin,cardano,avalanche-2,chainlink,polkadot,notcoin&vs_currencies=usd", 4500, 64000);
            if (!TextUtils.isEmpty(cg)) {
                final JSONObject j = new JSONObject(cg);
                cryptoOk |= updateCrypto("TON", j.optJSONObject("the-open-network"), cryptoSave);
                cryptoOk |= updateCrypto("BTC", j.optJSONObject("bitcoin"), cryptoSave);
                cryptoOk |= updateCrypto("ETH", j.optJSONObject("ethereum"), cryptoSave);
                cryptoOk |= updateCrypto("SOL", j.optJSONObject("solana"), cryptoSave);
                cryptoOk |= updateCrypto("BNB", j.optJSONObject("binancecoin"), cryptoSave);
                cryptoOk |= updateCrypto("XRP", j.optJSONObject("ripple"), cryptoSave);
                cryptoOk |= updateCrypto("DOGE", j.optJSONObject("dogecoin"), cryptoSave);
                cryptoOk |= updateCrypto("TRX", j.optJSONObject("tron"), cryptoSave);
                cryptoOk |= updateCrypto("LTC", j.optJSONObject("litecoin"), cryptoSave);
                cryptoOk |= updateCrypto("ADA", j.optJSONObject("cardano"), cryptoSave);
                cryptoOk |= updateCrypto("AVAX", j.optJSONObject("avalanche-2"), cryptoSave);
                cryptoOk |= updateCrypto("LINK", j.optJSONObject("chainlink"), cryptoSave);
                cryptoOk |= updateCrypto("DOT", j.optJSONObject("polkadot"), cryptoSave);
                cryptoOk |= updateCrypto("NOT", j.optJSONObject("notcoin"), cryptoSave);
            }
        } catch (Throwable ignore) {
        }

        if (!cryptoOk) {
            try {
                final String okx = IosgramHttp.getString("https://www.okx.com/api/v5/market/tickers?instType=SPOT", 5000, 512000);
                if (!TextUtils.isEmpty(okx)) {
                    final org.json.JSONArray arr = new JSONObject(okx).optJSONArray("data");
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            final JSONObject row = arr.optJSONObject(i);
                            if (row == null) continue;
                            final String id = row.optString("instId", "");
                            if (!id.endsWith("-USDT")) continue;
                            final String sym = id.substring(0, id.length() - 5);
                            if (!NON_FIAT_CODES.contains(sym)) continue;
                            final double px = row.optDouble("last", 0.0d);
                            if (px > 0.0d) {
                                final double inv = 1.0d / px;
                                USD_RATES.put(sym, Double.valueOf(inv));
                                cryptoSave.put(sym, inv);
                                cryptoOk = true;
                            }
                        }
                    }
                }
            } catch (Throwable ignore) {
            }
        }

        if (cryptoOk) {
            lastCryptoSuccessMs = now;
            IosgramConfig.prefs().edit()
                .putString("inline_calc_crypto_json", cryptoSave.toString())
                .putLong("inline_calc_crypto_ts", now)
                .apply();
        }
    }

    private static void copyJsonNumbers(JSONObject src, JSONObject dst) {
        final Iterator<String> it = src.keys();
        while (it.hasNext()) {
            final String k = it.next();
            final double v = src.optDouble(k, 0.0d);
            if (v > 0.0d) {
                try {
                    dst.put(k.toUpperCase(Locale.ROOT), v);
                } catch (Throwable ignore) {
                }
            }
        }
    }

    private static boolean updateCrypto(String str, JSONObject jSONObject, JSONObject save) {
        if (jSONObject != null) {
            double dOptDouble = jSONObject.optDouble("usd", 0.0d);
            if (dOptDouble > 0.0d) {
                double inv = 1.0d / dOptDouble;
                USD_RATES.put(str, Double.valueOf(inv));
                try {
                    save.put(str, inv);
                } catch (Throwable ignore) {
                }
                return true;
            }
        }
        return false;
    }

    private static String rateFreshnessSuffix(boolean isCrypto) {
        final long ts = isCrypto ? lastCryptoSuccessMs : lastRatesSuccessMs;
        if (ts <= 0L) {
            return " (" + IosgramConfig.t("офлайн-курс", "offline rate") + ")";
        }
        final long ageMin = Math.max(0L, (System.currentTimeMillis() - ts) / 60_000L);
        if (ageMin < 180) {
            return "";
        }
        final long ageH = ageMin / 60L;
        if (ageH < 48) {
            return " (~" + ageH + IosgramConfig.t("ч", "h") + ")";
        }
        return " (" + (ageH / 24L) + IosgramConfig.t("д назад", "d old") + ")";
    }

    private static void applyRatesJson(JSONObject jSONObject) {
        Iterator<String> itKeys = jSONObject.keys();
        while (itKeys.hasNext()) {
            String next = itKeys.next();
            if (next != null) {
                String upperCase = next.toUpperCase(Locale.ROOT);
                if (!NON_FIAT_CODES.contains(upperCase)) {
                    double dOptDouble = jSONObject.optDouble(next, 0.0d);
                    if (dOptDouble > 0.0d) {
                        USD_RATES.put(upperCase, Double.valueOf(dOptDouble));
                        HashMap<String, String> map = CURR_SYMBOLS;
                        if (!map.containsKey(upperCase)) {
                            map.put(upperCase, upperCase);
                            CURR_ALIASES.put(upperCase.toLowerCase(Locale.ROOT), upperCase);
                        }
                    }
                }
            }
        }
    }

    private static final String KEY_CALC_COUNTRY = "inline_calc_country_iso2";

    /** Country override options: {@code {iso2, flag, currency, nameRu, nameEn}}. Empty iso2 = Auto (phone number). */
    public static final String[][] COUNTRY_OPTIONS = {
        {"",   "🌐", "",    "Авто (по номеру)", "Auto (Phone Number)"},
        {"RU", "🇷🇺", "RUB", "Россия",           "Russia"},
        {"US", "🇺🇸", "USD", "США (мили, °F)",   "United States (mi, °F)"},
        {"DE", "🇩🇪", "EUR", "Германия",         "Germany"},
        {"FR", "🇫🇷", "EUR", "Франция",          "France"},
        {"ES", "🇪🇸", "EUR", "Испания",          "Spain"},
        {"IT", "🇮🇹", "EUR", "Италия",           "Italy"},
        {"NL", "🇳🇱", "EUR", "Нидерланды",       "Netherlands"},
        {"GB", "🇬🇧", "GBP", "Великобритания",   "United Kingdom"},
        {"KZ", "🇰🇿", "KZT", "Казахстан",        "Kazakhstan"},
        {"BY", "🇧🇾", "BYN", "Беларусь",         "Belarus"},
        {"UA", "🇺🇦", "UAH", "Украина",          "Ukraine"},
        {"TR", "🇹🇷", "TRY", "Турция",           "Turkey"},
        {"AE", "🇦🇪", "AED", "ОАЭ",              "UAE"},
        {"GE", "🇬🇪", "GEL", "Грузия",           "Georgia"},
        {"AM", "🇦🇲", "AMD", "Армения",          "Armenia"},
        {"UZ", "🇺🇿", "UZS", "Узбекистан",       "Uzbekistan"},
        {"AZ", "🇦🇿", "AZN", "Азербайджан",      "Azerbaijan"},
        {"KG", "🇰🇬", "KGS", "Кыргызстан",       "Kyrgyzstan"},
        {"MD", "🇲🇩", "MDL", "Молдова",          "Moldova"},
        {"RS", "🇷🇸", "RSD", "Сербия",           "Serbia"},
        {"PL", "🇵🇱", "PLN", "Польша",           "Poland"},
        {"CZ", "🇨🇿", "CZK", "Чехия",            "Czechia"},
        {"CH", "🇨🇭", "CHF", "Швейцария",        "Switzerland"},
        {"SE", "🇸🇪", "SEK", "Швеция",           "Sweden"},
        {"NO", "🇳🇴", "NOK", "Норвегия",         "Norway"},
        {"IL", "🇮🇱", "ILS", "Израиль",          "Israel"},
        {"TH", "🇹🇭", "THB", "Таиланд",          "Thailand"},
        {"VN", "🇻🇳", "VND", "Вьетнам",          "Vietnam"},
        {"ID", "🇮🇩", "IDR", "Индонезия",        "Indonesia"},
        {"CN", "🇨🇳", "CNY", "Китай",            "China"},
        {"JP", "🇯🇵", "JPY", "Япония",           "Japan"},
        {"KR", "🇰🇷", "KRW", "Южная Корея",      "South Korea"},
        {"CA", "🇨🇦", "CAD", "Канада",           "Canada"},
        {"AU", "🇦🇺", "AUD", "Австралия",        "Australia"},
        {"BR", "🇧🇷", "BRL", "Бразилия",         "Brazil"},
        {"AR", "🇦🇷", "ARS", "Аргентина",        "Argentina"},
        {"MX", "🇲🇽", "MXN", "Мексика",          "Mexico"},
        {"IN", "🇮🇳", "INR", "Индия",            "India"}
    };

    public static String overrideCountryIso2() {
        final String v = IosgramConfig.prefs().getString(KEY_CALC_COUNTRY, "");
        return v == null ? "" : v.trim().toUpperCase(Locale.ROOT);
    }

    public static void setOverrideCountryIso2(String iso2) {
        final String clean = iso2 == null ? "" : iso2.trim().toUpperCase(Locale.ROOT);
        IosgramConfig.prefs().edit().putString(KEY_CALC_COUNTRY, clean).apply();
    }

    public static String effectiveCountryIso2() {
        final String ov = overrideCountryIso2();
        return !ov.isEmpty() ? ov : IosgramPhoneCountry.currentUserIso2();
    }

    public static String countryDisplayLabel(String iso2) {
        final String clean = iso2 == null ? "" : iso2.trim().toUpperCase(Locale.ROOT);
        for (String[] row : COUNTRY_OPTIONS) {
            if (row[0].equals(clean)) {
                final String name = IosgramConfig.t(row[3], row[4]);
                return row[2].isEmpty() ? name : (row[1] + " " + name + " — " + row[2]);
            }
        }
        return clean.isEmpty() ? IosgramConfig.t("Авто (по номеру)", "Auto (Phone Number)") : clean;
    }

    public static String countryShortValue() {
        final String ov = overrideCountryIso2();
        if (ov.isEmpty()) {
            return IosgramConfig.t("Авто", "Auto") + " (" + regionalCurrency() + ")";
        }
        for (String[] row : COUNTRY_OPTIONS) {
            if (row[0].equals(ov)) {
                return row[1] + " " + IosgramConfig.t(row[3], row[4]) + " (" + row[2] + ")";
            }
        }
        return ov + " (" + regionalCurrency() + ")";
    }

    public static String regionalCurrency() {
        String strCurrentUserIso2 = effectiveCountryIso2();
        strCurrentUserIso2.hashCode();
        switch (strCurrentUserIso2) {
            case "AE":
                return "AED";
            case "AM":
                return "AMD";
            case "AR":
                return "ARS";
            case "AT":
            case "BE":
            case "CY":
            case "DE":
            case "EE":
            case "ES":
            case "FI":
            case "FR":
            case "GR":
            case "HR":
            case "IE":
            case "IT":
            case "LT":
            case "LU":
            case "LV":
            case "MT":
            case "NL":
            case "PT":
            case "SI":
            case "SK":
                return "EUR";
            case "AU":
                return "AUD";
            case "AZ":
                return "AZN";
            case "BD":
                return "BDT";
            case "BG":
                return "BGN";
            case "BH":
                return "BHD";
            case "BR":
                return "BRL";
            case "BY":
                return "BYN";
            case "CA":
                return "CAD";
            case "CH":
            case "LI":
                return "CHF";
            case "CL":
                return "CLP";
            case "CN":
                return "CNY";
            case "CO":
                return "COP";
            case "CZ":
                return "CZK";
            case "DK":
                return "DKK";
            case "EC":
            case "PA":
            case "SV":
            case "US":
                return "USD";
            case "EG":
                return "EGP";
            case "GB":
                return "GBP";
            case "GE":
                return "GEL";
            case "GH":
                return "GHS";
            case "HK":
                return "HKD";
            case "HU":
                return "HUF";
            case "ID":
                return "IDR";
            case "IL":
                return "ILS";
            case "IN":
                return "INR";
            case "IQ":
                return "IQD";
            case "IR":
                return "IRR";
            case "IS":
                return "ISK";
            case "JO":
                return "JOD";
            case "JP":
                return "JPY";
            case "KE":
                return "KES";
            case "KG":
                return "KGS";
            case "KR":
                return "KRW";
            case "KW":
                return "KWD";
            case "KZ":
                return "KZT";
            case "LK":
                return "LKR";
            case "MA":
                return "MAD";
            case "MD":
                return "MDL";
            case "MN":
                return "MNT";
            case "MX":
                return "MXN";
            case "MY":
                return "MYR";
            case "NG":
                return "NGN";
            case "NO":
                return "NOK";
            case "NP":
                return "NPR";
            case "NZ":
                return "NZD";
            case "OM":
                return "OMR";
            case "PE":
                return "PEN";
            case "PH":
                return "PHP";
            case "PK":
                return "PKR";
            case "PL":
                return "PLN";
            case "QA":
                return "QAR";
            case "RO":
                return "RON";
            case "RS":
                return "RSD";
            case "RU":
                return "RUB";
            case "SA":
                return "SAR";
            case "SE":
                return "SEK";
            case "SG":
                return "SGD";
            case "TH":
                return "THB";
            case "TJ":
                return "TJS";
            case "TM":
                return "TMT";
            case "TR":
                return "TRY";
            case "TW":
                return "TWD";
            case "UA":
                return "UAH";
            case "UY":
                return "UYU";
            case "UZ":
                return "UZS";
            case "VN":
                return "VND";
            case "ZA":
                return "ZAR";
            default:
                return IosgramConfig.isRussian() ? "RUB" : "USD";
        }
    }

    private static boolean userPrefersImperial() {
        String strCurrentUserIso2 = effectiveCountryIso2();
        return "US".equals(strCurrentUserIso2) || "LR".equals(strCurrentUserIso2) || "MM".equals(strCurrentUserIso2);
    }

    private static final class UnitDef {
        final String canonicalUnit;
        final String category;
        final String imperialTargetKey;
        final String metricTargetKey;
        final double toBase;

        UnitDef(String str, double d, String str2, String str3, String str4) {
            this.category = str;
            this.toBase = d;
            this.canonicalUnit = str2;
            this.metricTargetKey = str3;
            this.imperialTargetKey = str4;
        }
    }

    private static void regUnit(String str, double d, String str2, String str3, String str4, String... strArr) {
        UnitDef unitDef = new UnitDef(str, d, str2, str3, str4);
        for (String str5 : strArr) {
            UNITS.put(str5.toLowerCase(Locale.ROOT), unitDef);
        }
    }

    public static EvalResult evaluate(CharSequence charSequence) {
        if (IosgramConfig.inlineCalcEnabled() && !TextUtils.isEmpty(charSequence)) {
            String string = charSequence.toString();
            if (string.length() <= 400 && !string.startsWith("/")) {
                ensureFreshRatesAsync();
                EvalResult evalResultTryEvalWorldClock = tryEvalWorldClock(string);
                if (evalResultTryEvalWorldClock != null) {
                    return evalResultTryEvalWorldClock;
                }
                EvalResult evalResultTryEvalFeetInches = tryEvalFeetInches(string, false);
                if (evalResultTryEvalFeetInches != null) {
                    return evalResultTryEvalFeetInches;
                }
                EvalResult evalResultTryEvalTimeZone = tryEvalTimeZone(string, false);
                if (evalResultTryEvalTimeZone != null) {
                    return evalResultTryEvalTimeZone;
                }
                EvalResult evalResultTryEvalPrefixCurrency = tryEvalPrefixCurrency(string, false);
                if (evalResultTryEvalPrefixCurrency != null) {
                    return evalResultTryEvalPrefixCurrency;
                }
                EvalResult evalResultTryEvalUnitsOrCurrency = tryEvalUnitsOrCurrency(string, false);
                if (evalResultTryEvalUnitsOrCurrency != null) {
                    return evalResultTryEvalUnitsOrCurrency;
                }
                Matcher mRev = REVERSE_RU_CURR_PATTERN.matcher(normalizeThousands(string));
        if (mRev.find()) {
            try {
                final boolean eq = "=".equals(mRev.group(9));
                final int startIdx = Math.min(mRev.start(), string.length());
                final EvalResult rr = mRev.group(1) != null
                    ? convertCurrency(applyMagnitude(parseDouble(mRev.group(2)), mRev.group(3)), mRev.group(4).toLowerCase(Locale.ROOT), mRev.group(1).toLowerCase(Locale.ROOT), eq, startIdx)
                    : convertCurrency(applyMagnitude(parseDouble(mRev.group(5)), mRev.group(6)), mRev.group(7).toLowerCase(Locale.ROOT), mRev.group(8) != null ? mRev.group(8).toLowerCase(Locale.ROOT) : null, eq, startIdx);
                if (rr != null) return rr;
            } catch (Throwable ignore) {
            }
        }
        Matcher mDisc = DISCOUNT_PATTERN.matcher(normalizeThousands(string));
        if (mDisc.find()) {
            try {
                final double pct = parseDouble(mDisc.group(1));
                final double base = parseDouble(mDisc.group(2));
                final double saved = base * (pct / 100.0d);
                final double fin = base - saved;
                final boolean eq = "=".equals(mDisc.group(3));
                final String chip = "= " + formatNumber(fin, true) + " (−" + formatNumber(saved, true) + ")";
                return new EvalResult(formatNumber(base, true) + " − " + formatNumber(pct, true) + "%", chip, formatNumber(fin, false), eq, mDisc.start(1));
            } catch (Throwable ignore) {
            }
        }
        Matcher mDelta = PERCENT_DELTA_PATTERN.matcher(normalizeThousands(string));
        if (mDelta.find()) {
            try {
                final double base = parseDouble(mDelta.group(1));
                final boolean add = "+".equals(mDelta.group(2));
                final double pct = parseDouble(mDelta.group(3));
                final double diff = base * (pct / 100.0d);
                final double fin = add ? base + diff : base - diff;
                final boolean eq = "=".equals(mDelta.group(4));
                final String sign = add ? "+" : "−";
                return new EvalResult(formatNumber(base, true) + " " + sign + " " + formatNumber(pct, true) + "%", "= " + formatNumber(fin, true) + " (" + sign + formatNumber(diff, true) + ")", formatNumber(fin, false), eq, mDelta.start(1));
            } catch (Throwable ignore) {
            }
        }
        Matcher matcher = PERCENT_OF_PATTERN.matcher(string);
                if (matcher.find()) {
                    try {
                        double d = parseDouble(matcher.group(1));
                        double d2 = parseDouble(matcher.group(2));
                        boolean zEquals = "=".equals(matcher.group(3));
                        double d3 = (d / 100.0d) * d2;
                        String number = formatNumber(d3, false);
                        return new EvalResult(matcher.group(1) + "% " + IosgramConfig.t("от ", "of ") + matcher.group(2), "= " + formatNumber(d3, true), number, zEquals, matcher.start(1));
                    } catch (Throwable unused) {
                    }
                }
                EvalResult evalResultTryEvalMath = tryEvalMath(string);
                if (evalResultTryEvalMath != null) {
                    return evalResultTryEvalMath;
                }
                EvalResult evalResultTryEvalFeetInches2 = tryEvalFeetInches(string, true);
                if (evalResultTryEvalFeetInches2 != null) {
                    return evalResultTryEvalFeetInches2;
                }
                EvalResult evalResultTryEvalPrefixCurrency2 = tryEvalPrefixCurrency(string, true);
                if (evalResultTryEvalPrefixCurrency2 != null) {
                    return evalResultTryEvalPrefixCurrency2;
                }
                EvalResult evalResultTryEvalUnitsOrCurrency2 = tryEvalUnitsOrCurrency(string, true);
                return evalResultTryEvalUnitsOrCurrency2 != null ? evalResultTryEvalUnitsOrCurrency2 : tryEvalTimeZone(string, true);
            }
        }
        return null;
    }

    public static EvalResult evaluateInMessage(CharSequence charSequence) {
        if (TextUtils.isEmpty(charSequence)) {
            return null;
        }
        String string = charSequence.toString();
        if (string.length() > 4000) {
            return null;
        }
        ensureFreshRatesAsync();
        EvalResult evalResultTryEvalFeetInches = tryEvalFeetInches(string, true);
        if (evalResultTryEvalFeetInches != null) {
            return evalResultTryEvalFeetInches;
        }
        EvalResult evalResultTryEvalPrefixCurrency = tryEvalPrefixCurrency(string, true);
        if (evalResultTryEvalPrefixCurrency != null) {
            return evalResultTryEvalPrefixCurrency;
        }
        EvalResult evalResultTryEvalUnitsOrCurrency = tryEvalUnitsOrCurrency(string, true);
        if (evalResultTryEvalUnitsOrCurrency != null) {
            return evalResultTryEvalUnitsOrCurrency;
        }
        EvalResult evalResultTryEvalTimeZone = tryEvalTimeZone(string, true);
        if (evalResultTryEvalTimeZone != null) {
            return evalResultTryEvalTimeZone;
        }
        EvalResult evalResultTryEvalWorldClock = tryEvalWorldClock(string.trim());
        return evalResultTryEvalWorldClock != null ? evalResultTryEvalWorldClock : evaluate(string.trim());
    }

    private static String normalizeThousands(String s) {
        if (s == null || s.length() < 5) return s;
        String cur = s;
        for (int pass = 0; pass < 3; pass++) {
            String next = THOUSANDS_SPACE_PATTERN.matcher(cur).replaceAll("$1$2");
            if (next.equals(cur)) break;
            cur = next;
        }
        return cur;
    }

    private static double applyMagnitude(double d, String str) {
        double d2 = 1.0d;
        if (str != null && !str.isEmpty()) {
            String lowerCase = str.toLowerCase(Locale.ROOT);
            if (lowerCase.startsWith("млрд") || lowerCase.startsWith("миллиард") || lowerCase.equals("b")) {
                d2 = 1.0E9d;
            } else if (lowerCase.startsWith("млн") || lowerCase.startsWith("миллион") || lowerCase.startsWith("лям") || lowerCase.equals("m") || lowerCase.equals("м")) {
                d2 = 1000000.0d;
            } else if (lowerCase.startsWith("тыс") || lowerCase.startsWith("косар") || lowerCase.equals("k") || lowerCase.equals("к")) {
                d2 = 1000.0d;
            }
            return d * d2;
        }
        return d;
    }

    private static EvalResult tryEvalFeetInches(String str, boolean z) {
        StringBuilder sb;
        EvalResult evalResult;
        Matcher matcher = (z ? FEET_INCHES_ANYWHERE : FEET_INCHES_PATTERN).matcher(str);
        EvalResult evalResult2 = null;
        while (matcher.find()) {
            try {
                int i = Integer.parseInt(matcher.group(1));
                double d = (z || matcher.group(2) != null) ? parseDouble(matcher.group(2)) : 0.0d;
                if (i >= 0 && i <= 12 && d >= 0.0d && d < 12.0d) {
                    String lowerCase = (z || matcher.groupCount() < 3 || matcher.group(3) == null) ? "см" : matcher.group(3).toLowerCase(Locale.ROOT);
                    boolean z2 = !z && matcher.groupCount() >= 4 && "=".equals(matcher.group(4));
                    double d2 = ((((double) i) * 12.0d) + d) * 2.54d;
                    boolean z3 = "м".equals(lowerCase) || "m".equals(lowerCase);
                    if (d > 0.0d) {
                        sb = new StringBuilder();
                        sb.append(i);
                        sb.append("′");
                        sb.append(formatNumberScale(d, false, 1));
                        sb.append("″");
                    } else {
                        sb = new StringBuilder();
                        sb.append(i);
                        sb.append("′");
                    }
                    String string = sb.toString();
                    if (z3) {
                        String str2 = formatNumberScale(d2 / 100.0d, false, 2) + " м";
                        evalResult = new EvalResult(string, "= " + str2, str2, z2, matcher.start(1));
                    } else {
                        String str3 = formatNumberScale(d2, true, 1) + " см";
                        evalResult = new EvalResult(string, "= " + str3, formatNumberScale(d2, false, 1) + " см", z2, matcher.start(1));
                    }
                    evalResult2 = evalResult;
                    if (!z) {
                        break;
                    }
                }
            } catch (Throwable unused) {
            }
        }
        return evalResult2;
    }

    private static EvalResult tryEvalWorldClock(String str) {
        String str2;
        Matcher matcher = WORLD_CLOCK_PATTERN.matcher(str);
        if (!matcher.find()) {
            return null;
        }
        try {
            String strTrim = (matcher.group(1) != null ? matcher.group(1) : matcher.group(2)).toLowerCase(Locale.ROOT).trim();
            boolean zEquals = "=".equals(matcher.group(3));
            ZoneId zoneIdResolveZone = resolveZone(strTrim);
            if (zoneIdResolveZone == null) {
                return null;
            }
            ZoneId zoneIdSystemDefault = ZoneId.systemDefault();
            ZonedDateTime zonedDateTimeNow = ZonedDateTime.now(zoneIdResolveZone);
            ZonedDateTime zonedDateTimeWithZoneSameInstant = zonedDateTimeNow.withZoneSameInstant(zoneIdSystemDefault);
            String str3 = zonedDateTimeNow.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US));
            HashMap<String, String> map = ZONE_LABELS;
            String id = map.containsKey(zoneIdResolveZone.getId()) ? map.get(zoneIdResolveZone.getId()) : zoneIdResolveZone.getId();
            int totalSeconds = zonedDateTimeNow.getOffset().getTotalSeconds() - zonedDateTimeWithZoneSameInstant.getOffset().getTotalSeconds();
            if (totalSeconds == 0) {
                str2 = "";
            } else {
                int i = totalSeconds / 3600;
                int iAbs = Math.abs((totalSeconds % 3600) / 60);
                String str4 = totalSeconds > 0 ? "+" : "−";
                if (iAbs == 0) {
                    str2 = " (" + str4 + Math.abs(i) + IosgramConfig.t(" ч)", "h)");
                } else {
                    str2 = String.format(Locale.US, " (%s%d:%02d)", str4, Integer.valueOf(Math.abs(i)), Integer.valueOf(iAbs));
                }
            }
            return new EvalResult(id, id + ": " + str3 + str2, str3 + " (" + id + ")", zEquals, Math.max(0, matcher.group(1) != null ? matcher.start(1) : matcher.start(2)));
        } catch (Throwable unused) {
            return null;
        }
    }

    private static EvalResult tryEvalPrefixCurrency(String str, boolean z) {
        Matcher matcher = (z ? PREFIX_CURR_ANYWHERE : PREFIX_CURR_PATTERN).matcher(str);
        while (matcher.find()) {
            try {
                EvalResult evalResultConvertCurrency = convertCurrency(applyMagnitude(parseDouble(matcher.group(2)), matcher.group(3)), matcher.group(1).toLowerCase(Locale.ROOT), matcher.group(4), !z && matcher.groupCount() >= 5 && "=".equals(matcher.group(5)), matcher.start(1));
                if (evalResultConvertCurrency != null) {
                    return evalResultConvertCurrency;
                }
            } catch (Throwable unused) {
            }
        }
        return null;
    }

    private static EvalResult convertCurrency(double d, String str, String str2, boolean z, int i) {
        HashMap<String, String> map = CURR_ALIASES;
        String str3 = map.get(str.toLowerCase(Locale.ROOT));
        if (str3 == null) {
            return null;
        }
        String strRegionalCurrency = str2 != null ? map.get(str2.toLowerCase(Locale.ROOT)) : null;
        if (strRegionalCurrency == null) {
            strRegionalCurrency = regionalCurrency();
            if (str3.equals(strRegionalCurrency)) {
                strRegionalCurrency = "USD";
                if ("USD".equals(str3)) {
                    strRegionalCurrency = "EUR";
                }
            }
        }
        if (str3.equals(strRegionalCurrency)) {
            return null;
        }
        ConcurrentHashMap<String, Double> concurrentHashMap = USD_RATES;
        Double d2 = (Double) concurrentHashMap.get(str3);
        Double d3 = (Double) concurrentHashMap.get(strRegionalCurrency);
        if (d2 == null || d3 == null || d2.doubleValue() <= 0.0d) {
            return null;
        }
        double dDoubleValue = (d / d2.doubleValue()) * d3.doubleValue();
        HashMap<String, String> map2 = CURR_SYMBOLS;
        String str4 = map2.containsKey(strRegionalCurrency) ? map2.get(strRegionalCurrency) : strRegionalCurrency;
        String str5 = map2.containsKey(str3) ? map2.get(str3) : str3;
        int i2 = ("BTC".equals(strRegionalCurrency) || "ETH".equals(strRegionalCurrency) || "XAU".equals(strRegionalCurrency) || Math.abs(dDoubleValue) < 1.0d) ? 6 : 2;
        String numberScale = formatNumberScale(dDoubleValue, true, i2);
        String numberScale2 = formatNumberScale(dDoubleValue, false, i2);
        boolean isCryptoPair = NON_FIAT_CODES.contains(str3) || NON_FIAT_CODES.contains(strRegionalCurrency);
        return new EvalResult(formatNumberScale(d, true, 2) + " " + str5, "≈ " + (numberScale + " " + str4) + rateFreshnessSuffix(isCryptoPair), numberScale2 + " " + str4, z, i);
    }

    private static EvalResult tryEvalTimeZone(String str, boolean z) {
        String strT;
        String str2;
        String str3;
        Matcher matcher = (z ? TZ_ANYWHERE_PATTERN : TZ_PATTERN).matcher(str);
        while (true) {
            if (!matcher.find()) {
                return null;
            }
            try {
                int i = Integer.parseInt(matcher.group(1));
                int i2 = Integer.parseInt(matcher.group(2));
                if (i2 >= 0 && i2 <= 59 && i >= 0 && i <= 23) {
                    String strGroup = matcher.group(3);
                    if (strGroup != null) {
                        if (i >= 1 && i <= 12) {
                            if (strGroup.equalsIgnoreCase("pm") && i != 12) {
                                i += 12;
                            }
                            if (strGroup.equalsIgnoreCase("am") && i == 12) {
                                i = 0;
                            }
                        }
                    }
                    String lowerCase = matcher.group(4).toLowerCase(Locale.ROOT);
                    String lowerCase2 = matcher.group(5) != null ? matcher.group(5).toLowerCase(Locale.ROOT) : null;
                    boolean z2 = !z && matcher.groupCount() >= 6 && "=".equals(matcher.group(6));
                    ZoneId zoneIdResolveZone = resolveZone(lowerCase);
                    if (zoneIdResolveZone == null) {
                        continue;
                    } else {
                        ZoneId zoneIdResolveZone2 = lowerCase2 != null ? resolveZone(lowerCase2) : ZoneId.systemDefault();
                        if (zoneIdResolveZone2 != null && !zoneIdResolveZone.equals(zoneIdResolveZone2)) {
                            ZonedDateTime zonedDateTimeOf = ZonedDateTime.of(LocalDate.now(zoneIdResolveZone), LocalTime.of(i, i2), zoneIdResolveZone);
                            ZonedDateTime zonedDateTimeWithZoneSameInstant = zonedDateTimeOf.withZoneSameInstant(zoneIdResolveZone2);
                            String str4 = zonedDateTimeWithZoneSameInstant.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US));
                            HashMap<String, String> map = ZONE_LABELS;
                            String id = map.containsKey(zoneIdResolveZone2.getId()) ? map.get(zoneIdResolveZone2.getId()) : zoneIdResolveZone2.getId();
                            String upperCase = map.containsKey(zoneIdResolveZone.getId()) ? map.get(zoneIdResolveZone.getId()) : lowerCase.toUpperCase(Locale.ROOT);
                            int iCompareTo = zonedDateTimeWithZoneSameInstant.toLocalDate().compareTo(zonedDateTimeOf.toLocalDate());
                            if (iCompareTo > 0) {
                                strT = IosgramConfig.t(" (+1 д)", " (+1d)");
                            } else if (iCompareTo < 0) {
                                strT = IosgramConfig.t(" (-1 д)", " (-1d)");
                            } else {
                                strT = "";
                            }
                            String str6 = str4 + " " + id + strT;
                            return new EvalResult(String.format(Locale.US, "%02d:%02d %s", Integer.valueOf(i), Integer.valueOf(i2), upperCase), "= " + str6, str6, z2, matcher.start(1));
                        }
                    }
                }
            } catch (Throwable unused) {
            }
        }
    }

    private static ZoneId resolveZone(String str) {
        String str2 = ZONE_ALIASES.get(str);
        if (str2 != null) {
            try {
                return ZoneId.of(str2);
            } catch (Throwable unused) {
            }
        }
        try {
            return ZoneId.of(str.toUpperCase(Locale.ROOT));
        } catch (Throwable unused2) {
            return null;
        }
    }

    private static EvalResult tryEvalUnitsOrCurrency(String str, boolean z) {
        HashMap<String, UnitDef> map;
        UnitDef unitDef;
        double d;
        String str2;
        String str3;
        Matcher matcher = (z ? UNIT_OR_CURR_ANYWHERE : UNIT_OR_CURR_PATTERN).matcher(str);
        while (true) {
            if (!matcher.find()) {
                return null;
            }
            try {
                String strGroup = matcher.group(2);
                double d2 = parseDouble(matcher.group(1));
                String lowerCase = matcher.group(3).toLowerCase(Locale.ROOT);
                String lowerCase2 = matcher.group(4) != null ? matcher.group(4).toLowerCase(Locale.ROOT) : null;
                boolean z2 = !z && matcher.groupCount() >= 5 && "=".equals(matcher.group(5));
                if (!z || lowerCase2 != null || strGroup != null || (!lowerCase.equals("г") && !lowerCase.equals("м") && !lowerCase.equals("с") && !lowerCase.equals("р") && !lowerCase.equals("л") && !lowerCase.equals("т") && !lowerCase.equals("ч") && !lowerCase.equals("д") && !lowerCase.equals("б") && !lowerCase.equals("r") && !lowerCase.equals("w") && !lowerCase.equals("j") && !lowerCase.equals("c") && !lowerCase.equals("f") && !lowerCase.equals("k") && !lowerCase.equals(IosgramChatMenu.KIND_LINK))) {
                    if (CURR_ALIASES.containsKey(lowerCase)) {
                        boolean z3 = z2;
                        EvalResult evalResultConvertCurrency = convertCurrency(applyMagnitude(d2, strGroup), lowerCase, lowerCase2, z3, matcher.start(1));
                        z2 = z3;
                        if (evalResultConvertCurrency != null) {
                            return evalResultConvertCurrency;
                        }
                    }
                    if ((unitDef = (map = UNITS).get(lowerCase)) != null) {
                        d2 = applyMagnitude(d2, strGroup);
                        if (lowerCase2 == null) {
                            lowerCase2 = userPrefersImperial() ? unitDef.imperialTargetKey : unitDef.metricTargetKey;
                            if (map.get(lowerCase2) == unitDef) {
                                lowerCase2 = userPrefersImperial() ? unitDef.metricTargetKey : unitDef.imperialTargetKey;
                            }
                        }
                        UnitDef unitDef2 = map.get(lowerCase2);
                        if (unitDef2 != null && unitDef.category.equals(unitDef2.category) && unitDef != unitDef2) {
                            if ("temp".equals(unitDef.category)) {
                                if (unitDef.toBase == 1.0d) {
                                    d = d2;
                                } else {
                                    d = unitDef.toBase == 2.0d ? ((d2 - 32.0d) * 5.0d) / 9.0d : d2 - 273.15d;
                                }
                                if (unitDef2.toBase != 1.0d) {
                                    d = unitDef2.toBase == 2.0d ? ((d * 9.0d) / 5.0d) + 32.0d : d + 273.15d;
                                }
                            } else if (!"fuel".equals(unitDef.category)) {
                                d = (unitDef.toBase * d2) / unitDef2.toBase;
                            } else if (d2 > 0.0d) {
                                d = 235.214583d / d2;
                            } else {
                                continue;
                            }
                            String number = formatNumber(d, false);
                            String number2 = formatNumber(d, true);
                            if (unitDef2.canonicalUnit.startsWith("°")) {
                                str2 = unitDef2.canonicalUnit;
                            } else {
                                str2 = " " + unitDef2.canonicalUnit;
                            }
                            if (unitDef.canonicalUnit.startsWith("°")) {
                                str3 = unitDef.canonicalUnit;
                            } else {
                                str3 = " " + unitDef.canonicalUnit;
                            }
                            return new EvalResult(formatNumber(d2, true) + str3, "= " + number2 + str2, number + str2, z2, matcher.start(1));
                        }
                    }
                }
            } catch (Throwable unused) {
            }
        }
    }

    private static EvalResult tryEvalMath(String str) {
        Matcher matcher = TAIL_MATH_PATTERN.matcher(str);
        if (!matcher.find()) {
            return null;
        }
        String strTrim = matcher.group(1).trim();
        boolean zEquals = "=".equals(matcher.group(2));
        if (!hasMathIntent(strTrim, zEquals)) {
            return null;
        }
        try {
            String strReplaceAll = strTrim.replace((char) 215, '*').replace((char) 247, '/').replace(',', '.').replaceAll("\\s+", "");
            double d = new MathParser(strReplaceAll).parse();
            if (Double.isNaN(d) || Double.isInfinite(d) || !containsOperatorOrFunc(strReplaceAll)) {
                return null;
            }
            return new EvalResult(strTrim, "= " + formatNumber(d, true), formatNumber(d, false), zEquals, matcher.start(1));
        } catch (Throwable unused) {
        }
        return null;
    }

    private static boolean hasMathIntent(String str, boolean z) {
        if (z || ((!str.matches("^\\+?\\d[\\d\\s\\-()]{6,}$") || str.contains("*") || str.contains("/") || str.contains("×") || str.contains("÷") || str.contains("^")) && !str.matches("^\\d{1,4}-\\d{1,2}-\\d{1,4}$"))) {
            return containsOperatorOrFunc(str);
        }
        return false;
    }

    private static boolean containsOperatorOrFunc(String str) {
        String lowerCase = str.toLowerCase(Locale.ROOT);
        if (lowerCase.contains("sqrt(") || lowerCase.contains("sin(") || lowerCase.contains("cos(") || lowerCase.contains("tan(")) {
            return true;
        }
        for (int i = 1; i < str.length(); i++) {
            char cCharAt = str.charAt(i);
            if (cCharAt == '+' || cCharAt == '-' || cCharAt == '*' || cCharAt == 215 || cCharAt == '/' || cCharAt == 247 || cCharAt == '^' || cCharAt == '%') {
                return true;
            }
        }
        return false;
    }

    private static double parseDouble(String str) {
        return Double.parseDouble(str.replace(',', '.').trim());
    }

    private static String formatNumber(double d, boolean z) {
        return formatNumberScale(d, z, 4);
    }

    private static String formatNumberScale(double d, boolean z, int i) {
        String string;
        String strSubstring;
        if (Math.abs(d) < 1.0E-12d) {
            d = 0.0d;
        }
        String plainString = ((BigDecimal.valueOf(d).setScale(i, RoundingMode.HALF_UP)).signum() == 0 ? new BigDecimal(BigInteger.ZERO, 0) : (BigDecimal.valueOf(d).setScale(i, RoundingMode.HALF_UP)).stripTrailingZeros()).toPlainString();
        if ("-0".equals(plainString)) {
            plainString = "0";
        }
        boolean zIsRussian = IosgramConfig.isRussian();
        int iIndexOf = plainString.indexOf(46);
        if (iIndexOf >= 0) {
            string = plainString.substring(0, iIndexOf);
            strSubstring = plainString.substring(iIndexOf + 1);
        } else {
            string = plainString;
            strSubstring = "";
        }
        if (z) {
            boolean zStartsWith = string.startsWith("-");
            String strSubstring2 = zStartsWith ? string.substring(1) : string;
            if (strSubstring2.length() >= 4) {
                StringBuilder sb = new StringBuilder();
                if (zStartsWith) {
                    sb.append('-');
                }
                for (int i2 = 0; i2 < strSubstring2.length(); i2++) {
                    if (i2 > 0 && (strSubstring2.length() - i2) % 3 == 0) {
                        sb.append(' ');
                    }
                    sb.append(strSubstring2.charAt(i2));
                }
                string = sb.toString();
            }
        }
        if (strSubstring.isEmpty()) {
            return string;
        }
        StringBuilder sb2 = new StringBuilder();
        sb2.append(string);
        sb2.append(zIsRussian ? ',' : '.');
        sb2.append(strSubstring);
        return sb2.toString();
    }

    public static View createContextMenuRow(Context context, final EvalResult evalResult, final Runnable runnable) {
        boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setMinimumWidth(AndroidUtilities.dp(344.0f));
        linearLayout.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(10.0f));
        linearLayout.setBackground(Theme.getSelectorDrawable(false));
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(1);
        TextView textView = new TextView(context);
        IosFonts.textViewSetTypeface(textView, IosFonts.regular());
        IosFonts.textViewSetTextSize(textView, 1, 12.0f);
        textView.setTextColor(zIsCurrentThemeDark ? -1712591883 : -1724105661);
        textView.setSingleLine(true);
        textView.setEllipsize(TextUtils.TruncateAt.END);
        textView.setText(IosgramConfig.t("Конвертер: ", "Converter: ") + evalResult.sourceSummary);
        linearLayout2.addView(textView);
        TextView textView2 = new TextView(context);
        IosFonts.textViewSetTypeface(textView2, IosFonts.semibold());
        IosFonts.textViewSetTextSize(textView2, 1, 15.5f);
        textView2.setTextColor(IosColors.accent());
        textView2.setSingleLine(true);
        textView2.setEllipsize(TextUtils.TruncateAt.END);
        textView2.setText(evalResult.displayChip.replaceFirst("^[=≈]\\s*", ""));
        linearLayout2.addView(textView2);
        linearLayout.addView(linearLayout2, LayoutHelper.createLinear(0, -2, 1.0f));
        ImageView imageView = new ImageView(context);
        imageView.setImageResource(R.drawable.msg_copy);
        imageView.setColorFilter(IosColors.accent());
        linearLayout.addView(imageView, LayoutHelper.createLinear(20, 20, 16, 8, 0, 2, 0));
        linearLayout.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramInlineCalc$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramInlineCalc.lambda_createContextMenuRow_1(evalResult, runnable, view);
            }
        });
        return linearLayout;
    }

    static void lambda_createContextMenuRow_1(EvalResult evalResult, Runnable runnable, View view) {
        AndroidUtilities.addToClipboard(evalResult.valueToInsert);
        try {
            view.performHapticFeedback(3);
        } catch (Throwable unused) {
        }
        if (runnable != null) {
            runnable.run();
        }
    }

    private static final class MathParser {
        private int ch;
        private int pos = -1;
        private final String s;

        MathParser(String str) {
            this.s = str;
            nextChar();
        }

        private void nextChar() {
            int i = this.pos + 1;
            this.pos = i;
            this.ch = i < this.s.length() ? this.s.charAt(this.pos) : -1;
        }

        private boolean eat(int i) {
            int i2;
            while (true) {
                i2 = this.ch;
                if (i2 != 32) {
                    break;
                }
                nextChar();
            }
            if (i2 != i) {
                return false;
            }
            nextChar();
            return true;
        }

        double parse() {
            double expression = parseExpression();
            if (this.pos >= this.s.length()) {
                return expression;
            }
            throw new IllegalArgumentException("Unexpected: " + ((char) this.ch));
        }

        private double parseExpression() {
            double term = parseTerm();
            while (true) {
                if (eat(43)) {
                    double term2 = parseTerm();
                    if (eat(37)) {
                        term2 = (term2 / 100.0d) * term;
                    }
                    term += term2;
                } else {
                    if (!eat(45)) {
                        return term;
                    }
                    double term3 = parseTerm();
                    if (eat(37)) {
                        term3 = (term3 / 100.0d) * term;
                    }
                    term -= term3;
                }
            }
        }

        private double parseTerm() {
            double factor = parseFactor();
            while (true) {
                if (eat(42)) {
                    double factor2 = parseFactor();
                    if (eat(37)) {
                        factor2 /= 100.0d;
                    }
                    factor *= factor2;
                } else {
                    if (!eat(47)) {
                        return factor;
                    }
                    double factor3 = parseFactor();
                    if (factor3 == 0.0d) {
                        throw new ArithmeticException("div0");
                    }
                    factor /= factor3;
                }
            }
        }

        private double parseFactor() {
            double dCos;
            if (eat(43)) {
                return parseFactor();
            }
            if (eat(45)) {
                return -parseFactor();
            }
            int i = this.pos;
            if (eat(40)) {
                dCos = parseExpression();
                if (!eat(41)) {
                    throw new IllegalArgumentException("Missing ')'");
                }
            } else {
                int i2 = this.ch;
                if ((i2 >= 48 && i2 <= 57) || i2 == 46) {
                    while (true) {
                        int i3 = this.ch;
                        if ((i3 < 48 || i3 > 57) && i3 != 46) {
                            break;
                        }
                        nextChar();
                    }
                    dCos = Double.parseDouble(this.s.substring(i, this.pos));
                } else if ((i2 >= 97 && i2 <= 122) || (i2 >= 65 && i2 <= 90)) {
                    while (true) {
                        int i4 = this.ch;
                        if ((i4 < 97 || i4 > 122) && (i4 < 65 || i4 > 90)) {
                            break;
                        }
                        nextChar();
                    }
                    String lowerCase = this.s.substring(i, this.pos).toLowerCase(Locale.ROOT);
                    if ("pi".equals(lowerCase)) {
                        dCos = 3.141592653589793d;
                    } else {
                        double factor = parseFactor();
                        lowerCase.hashCode();
                        switch (lowerCase) {
                            case "cos":
                                dCos = Math.cos(Math.toRadians(factor));
                                break;
                            case "sin":
                                dCos = Math.sin(Math.toRadians(factor));
                                break;
                            case "tan":
                                dCos = Math.tan(Math.toRadians(factor));
                                break;
                            case "sqrt":
                                dCos = Math.sqrt(factor);
                                break;
                            default:
                                throw new IllegalArgumentException("Unknown fn: " + lowerCase);
                        }
                    }
                } else {
                    throw new IllegalArgumentException("Unexpected");
                }
            }
            return eat(94) ? Math.pow(dCos, parseFactor()) : dCos;
        }
    }

    public static final class PillController {
        private EvalResult currentResult;
        private final EditText editText;
        private final TextView pillView;

        public PillController(Context context, FrameLayout frameLayout, final EditText editText) {
            this.editText = editText;
            TextView textView = new TextView(context);
            this.pillView = textView;
            textView.setSingleLine(true);
            textView.setEllipsize(TextUtils.TruncateAt.END);
            IosFonts.textViewSetTypeface(textView, IosFonts.semibold());
            IosFonts.textViewSetTextSize(textView, 1, 13.5f);
            textView.setPadding(AndroidUtilities.dp(11.0f), AndroidUtilities.dp(5.0f), AndroidUtilities.dp(11.0f), AndroidUtilities.dp(5.0f));
            textView.setElevation(AndroidUtilities.dp(3.0f));
            textView.setVisibility(8);
            updateStyle();
            textView.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramInlineCalc$PillController$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    PillController.this.lambda_new_0(editText, view);
                }
            });
            textView.setOnLongClickListener(new View.OnLongClickListener() { // from class: org.telegram.ui.iosgram.IosgramInlineCalc$PillController$$ExternalSyntheticLambda1
                @Override // android.view.View.OnLongClickListener
                public final boolean onLongClick(View view) {
                    return PillController.this.lambda_new_1(view);
                }
            });
            FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-2, -2, 85);
            layoutParams.rightMargin = AndroidUtilities.dp(56.0f);
            layoutParams.bottomMargin = AndroidUtilities.dp(48.0f);
            frameLayout.addView(textView, layoutParams);
        }

                public void lambda_new_0(EditText editText, View view) {
            if (this.currentResult == null || editText == null) {
                return;
            }
            try {
                view.performHapticFeedback(3);
            } catch (Throwable unused) {
            }
            Editable text = editText.getText();
            if (text != null) {
                String string = text.toString();
                if (this.currentResult.endsWithEquals) {
                    text.append((CharSequence) (string.endsWith(" ") ? "" : " ")).append((CharSequence) this.currentResult.valueToInsert);
                } else {
                    text.append(" = ").append((CharSequence) this.currentResult.valueToInsert);
                }
                editText.setSelection(text.length());
                hide();
            }
        }

                public boolean lambda_new_1(View view) {
            EvalResult evalResult = this.currentResult;
            if (evalResult == null) {
                return false;
            }
            AndroidUtilities.addToClipboard(evalResult.valueToInsert);
            try {
                view.performHapticFeedback(0);
            } catch (Throwable unused) {
            }
            this.pillView.setText(IosgramConfig.t("Скопировано: ", "Copied: ") + this.currentResult.valueToInsert);
            AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramInlineCalc$PillController$$ExternalSyntheticLambda2
                @Override // java.lang.Runnable
                public final void run() {
                    PillController.this.hide();
                }
            }, 900L);
            return true;
        }

        public void updateStyle() {
            boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
            GradientDrawable gradientDrawable = new GradientDrawable();
            gradientDrawable.setCornerRadius(AndroidUtilities.dp(18.0f));
            gradientDrawable.setColor(zIsCurrentThemeDark ? -299094994 : -218103809);
            gradientDrawable.setStroke(AndroidUtilities.dp(0.66f), zIsCurrentThemeDark ? 872415231 : 570425344);
            this.pillView.setBackground(gradientDrawable);
            this.pillView.setTextColor(IosColors.accent());
        }

        public void onTextChanged(CharSequence charSequence) {
            EvalResult evalResultEvaluate = IosgramInlineCalc.evaluate(charSequence);
            if (evalResultEvaluate == null) {
                hide();
                return;
            }
            this.currentResult = evalResultEvaluate;
            updateStyle();
            this.pillView.setText(evalResultEvaluate.displayChip);
            if (this.pillView.getVisibility() != 0) {
                this.pillView.setVisibility(0);
                this.pillView.setAlpha(GlassRim.LIGHT_TOP);
                this.pillView.setTranslationY(AndroidUtilities.dp(6.0f));
                this.pillView.animate().alpha(1.0f).translationY(GlassRim.LIGHT_TOP).setDuration(150L).start();
            }
        }

        public void hide() {
            this.currentResult = null;
            if (this.pillView.getVisibility() == 0) {
                this.pillView.animate().cancel();
                this.pillView.setVisibility(8);
            }
        }
    }
}
