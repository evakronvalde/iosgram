package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** Word lists for F3: built-in RU/EN stop words, the editable negation list and the editable exclusion list. */
public final class IosgramStatsWords {

    private IosgramStatsWords() {
    }

    public static final String KEY_NEGATIONS = "stats_negations";
    public static final String KEY_EXCLUDED = "stats_excluded";

    public static final List<String> DEFAULT_NEGATIONS = Collections.unmodifiableList(Arrays.asList(
        "не", "ни", "нет", "без",
        "not", "no", "never", "don't", "dont", "doesn't", "didn't", "can't", "cant", "won't", "isn't", "aren't", "wasn't"
    ));

    private static final HashSet<String> STOP = new HashSet<>(Arrays.asList(
        // RU prepositions, conjunctions, particles, pronouns
        "и", "в", "во", "на", "с", "со", "к", "ко", "по", "за", "из", "от", "до", "о", "об", "обо", "у", "а", "но", "да", "или",
        "не", "ни", "нет", "нету", "неа", "без", "безо",
        "что", "чтобы", "как", "так", "то", "это", "этот", "эта", "эти", "тот", "та", "те", "там", "тут", "здесь", "же", "ли",
        "бы", "б", "уже", "еще", "ещё", "вот", "ну", "если", "когда", "где", "куда", "кто", "чем", "чего", "его", "ее", "её",
        "их", "им", "ему", "ей", "они", "оно", "она", "он", "мы", "вы", "ты", "я", "меня", "мне", "мной", "тебя", "тебе",
        "тобой", "нас", "нам", "вас", "вам", "себя", "себе", "мой", "моя", "мое", "моё", "мои", "твой", "твоя", "твое", "твои",
        "свой", "свою", "свои", "своих", "своим", "наш", "наша", "наши", "ваш", "ваша", "ваши",
        "был", "была", "было", "были", "быть", "есть", "будет", "буду", "будем", "будешь", "будут", "бывает",
        "очень", "просто", "тоже", "также", "только", "для", "при", "про", "над", "под", "через", "после", "перед", "между",
        "около", "возле", "вокруг", "вместо", "кроме", "среди", "против", "мимо", "вдоль", "внутри", "снаружи",
        "все", "всё", "весь", "вся", "всех", "всем", "всеми", "сам", "сама", "само", "сами",
        "который", "которая", "которые", "которого", "которой", "которых", "которому", "которыми",
        "какой", "какая", "какие", "какого", "какому", "каким", "каких", "какими", "чей", "чья", "чье", "чьи",
        "такой", "такая", "такие", "такого", "такой-то", "какой-то", "какая-то", "какие-то", "кто-то", "что-то", "где-то", "как-то", "почему-то",
        "потому", "поэтому", "почему", "зачем", "откуда", "сколько", "насколько", "столько", "несколько",
        "чтоб", "может", "можно", "надо", "нужно", "нельзя", "нужен", "нужна", "нужны",
        // RU conversational fillers, everyday reactions, temporal & modal adverbs, auxiliary verbs
        "вообще", "ага", "угу", "типа", "типо", "короче", "кстати", "впрочем", "однако", "зато", "причем", "причём",
        "хорошо", "ладно", "ладненько", "норм", "нормально", "понятно", "ясно", "конечно", "точно", "правда", "вроде",
        "наверное", "наверно", "кажется", "походу", "похоже", "действительно", "реально", "серьезно", "серьёзно", "естественно",
        "щас", "сейчас", "тогда", "потом", "затем", "сначала", "сразу", "скоро", "давно", "недавно", "теперь", "пока",
        "сегодня", "завтра", "вчера", "послезавтра", "позавчера", "всегда", "иногда", "часто", "редко", "обычно", "снова", "опять",
        "раньше", "позже", "туда", "сюда", "оттуда", "отсюда", "везде", "нигде", "никогда", "никуда", "никто", "ничто", "ничего", "нечего", "некого",
        "много", "мало", "больше", "меньше", "совсем", "слишком", "достаточно", "почти", "чуть", "немного", "немножко",
        "каждый", "каждая", "каждое", "любой", "любая", "другой", "другая", "другие", "других",
        "один", "одна", "одно", "одни", "оба", "обе", "два", "две", "три", "четыре", "пять", "первый", "второй",
        "даже", "лишь", "ведь", "раз", "раза", "этого", "этом", "этой", "этих", "этими", "том", "той", "тем", "того", "тех", "теми",
        "чему", "кого", "кому", "кем", "нибудь", "либо", "ой", "ах", "эх", "хм", "ок", "окей", "пон", "блин",
        "хочу", "хочешь", "хочет", "хотим", "хотел", "хотела", "хотели",
        "могу", "можешь", "можем", "могут", "мог", "могла", "могло", "могли",
        "знаю", "знаешь", "знает", "знаем", "знал", "знала",
        "думаю", "думаешь", "думает", "думал", "думала",
        "вижу", "видел", "видела", "понял", "поняла", "понимаю", "помню", "помнишь",
        "скажи", "сказал", "сказала", "сказать", "говорил", "говорила", "говорить", "говорят", "говорю", "говоришь",
        "делаю", "делаешь", "делать", "сделал", "сделала", "сделать",
        "давай", "давайте", "пошли", "пойду", "пойдет", "пойдёт", "приду",
        "привет", "здравствуйте", "спасибо", "пожалуйста", "извини", "прости", "ладно",
        // EN prepositions, pronouns, auxiliaries & conversational fillers
        "the", "a", "an", "and", "or", "but", "if", "then", "so", "of", "to", "in", "on", "at", "by", "for", "with", "from",
        "about", "as", "into", "like", "through", "after", "over", "between", "out", "against", "during", "without", "before",
        "under", "around", "among", "is", "am", "are", "was", "were", "be", "been", "being", "have", "has", "had", "do",
        "does", "did", "not", "no", "never", "nope", "yep", "yup",
        "i", "me", "my", "mine", "you", "your", "yours", "he", "him", "his", "she", "her", "hers", "it", "its",
        "we", "us", "our", "they", "them", "their", "this", "that", "these", "those", "what", "which", "who", "whom", "there",
        "here", "when", "where", "why", "how", "because", "though", "although", "while", "since", "until",
        "all", "any", "both", "each", "few", "more", "most", "other", "some", "such", "many", "much", "every", "another",
        "only", "own", "same", "than", "too", "very", "can", "will", "just", "should", "would", "could", "also", "yes", "yeah",
        "ok", "okay", "good", "well", "fine", "sure", "maybe", "probably", "really", "actually", "basically", "literally",
        "today", "tomorrow", "yesterday", "now", "later", "already", "still", "always", "again", "soon", "often", "sometimes",
        "something", "nothing", "anything", "someone", "everyone", "everything", "nobody",
        "think", "know", "want", "need", "going", "gonna", "wanna", "make", "made", "take", "took", "come", "came",
        "see", "saw", "say", "said", "tell", "told", "give", "gave", "look", "mean",
        "im", "i'm", "it's", "that's", "you're", "i'll", "i've", "don't", "dont", "can't", "cant", "won't", "didn't", "isn't",
        "oh", "um", "uh", "lol", "get", "got", "hey", "hello", "thanks", "thank", "please", "sorry"
    ));

    public static boolean isStopWord(String word) {
        if (word == null) return true;
        final String norm = word.trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
        if (norm.isEmpty()) return true;
        if (STOP.contains(norm)) return true;
        // Also match original spelling with 'ё' if present in STOP
        return STOP.contains(word.trim().toLowerCase(Locale.ROOT));
    }

    private static SharedPreferences prefs() {
        return IosgramConfig.prefs();
    }

    public static List<String> negations() {
        final String raw = prefs().getString(KEY_NEGATIONS, null);
        if (raw == null) {
            return new ArrayList<>(DEFAULT_NEGATIONS);
        }
        return split(raw);
    }

    public static void setNegations(List<String> list) {
        prefs().edit().putString(KEY_NEGATIONS, join(list)).apply();
    }

    public static void resetNegations() {
        prefs().edit().remove(KEY_NEGATIONS).apply();
    }

    public static boolean negationsCustomized() {
        return prefs().contains(KEY_NEGATIONS);
    }

    public static List<String> excluded() {
        return split(prefs().getString(KEY_EXCLUDED, ""));
    }

    public static void setExcluded(List<String> list) {
        prefs().edit().putString(KEY_EXCLUDED, join(list)).apply();
    }

    public static String normalize(String w) {
        if (w == null) return "";
        return w.trim().toLowerCase(Locale.ROOT).replace('ё', 'е').replace('’', '\'').replaceAll("\\s+", " ");
    }

    private static List<String> split(String raw) {
        final LinkedHashSet<String> out = new LinkedHashSet<>();
        if (!TextUtils.isEmpty(raw)) {
            for (String s : raw.split("\n")) {
                s = normalize(s);
                if (!s.isEmpty()) out.add(s);
            }
        }
        return new ArrayList<>(out);
    }

    private static String join(List<String> list) {
        final LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String s : list) {
            s = normalize(s);
            if (!s.isEmpty()) out.add(s);
        }
        return TextUtils.join("\n", out);
    }
}
