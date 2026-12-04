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
        // RU
        "и", "в", "во", "на", "с", "со", "к", "ко", "по", "за", "из", "от", "до", "о", "об", "обо", "у", "а", "но", "да", "или",
        "что", "чтобы", "как", "так", "то", "это", "этот", "эта", "эти", "тот", "та", "те", "там", "тут", "здесь", "же", "ли",
        "бы", "б", "уже", "еще", "ещё", "вот", "ну", "если", "когда", "где", "куда", "кто", "чем", "чего", "его", "ее", "её",
        "их", "им", "ему", "ей", "они", "оно", "она", "он", "мы", "вы", "ты", "я", "меня", "мне", "мной", "тебя", "тебе",
        "тобой", "нас", "нам", "вас", "вам", "себя", "себе", "мой", "моя", "мое", "моё", "мои", "твой", "твоя", "твое", "твои",
        "свой", "свою", "наш", "ваш", "был", "была", "было", "были", "быть", "есть", "будет", "буду", "будем", "очень",
        "просто", "тоже", "также", "только", "для", "при", "про", "над", "под", "через", "после", "перед", "между",
        "все", "всё", "весь", "вся", "всех", "всем", "сам", "сама", "само", "который", "которая", "которые", "какой", "какая",
        "какие", "такой", "такая", "такие", "потому", "поэтому", "чтоб", "может", "можно", "надо", "нужно", "вообще", "ага",
        "угу", "типа", "короче", "щас", "сейчас", "тогда", "потом", "даже", "лишь", "ведь", "раз", "этого", "этом", "этой",
        "том", "той", "тем", "того", "чему", "кого", "кому", "нибудь", "либо", "ой", "ах", "эх", "хм", "ок", "окей",
        // EN
        "the", "a", "an", "and", "or", "but", "if", "then", "so", "of", "to", "in", "on", "at", "by", "for", "with", "from",
        "about", "as", "into", "like", "through", "after", "over", "between", "out", "against", "during", "without", "before",
        "under", "around", "among", "is", "am", "are", "was", "were", "be", "been", "being", "have", "has", "had", "do",
        "does", "did", "i", "me", "my", "mine", "you", "your", "yours", "he", "him", "his", "she", "her", "hers", "it", "its",
        "we", "us", "our", "they", "them", "their", "this", "that", "these", "those", "what", "which", "who", "whom", "there",
        "here", "when", "where", "why", "how", "all", "any", "both", "each", "few", "more", "most", "other", "some", "such",
        "only", "own", "same", "than", "too", "very", "can", "will", "just", "should", "would", "could", "also", "yes", "yeah",
        "ok", "okay", "im", "i'm", "it's", "its", "that's", "you're", "i'll", "i've", "oh", "um", "uh", "lol", "get", "got"
    ));

    public static boolean isStopWord(String word) {
        return STOP.contains(word);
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
