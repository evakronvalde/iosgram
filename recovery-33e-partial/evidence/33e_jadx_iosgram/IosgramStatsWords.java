package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.text.TextUtils;
import j$.util.DesugarCollections;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramStatsWords {
    public static final List<String> DEFAULT_NEGATIONS = null;
    public static final String KEY_EXCLUDED = "stats_excluded";
    public static final String KEY_NEGATIONS = "stats_negations";
    private static final HashSet<String> STOP = null;

    private IosgramStatsWords() {
    }

    static {
        DEFAULT_NEGATIONS = DesugarCollections.unmodifiableList(Arrays.asList(new String[]{"не", "ни", "нет", "без", "not", "no", "never", "don't", "dont", "doesn't", "didn't", "can't", "cant", "won't", "isn't", "aren't", "wasn't"}));
        STOP = new HashSet(Arrays.asList(new String[]{"и", "в", "во", "на", "с", "со", "к", "ко", "по", "за", "из", "от", "до", "о", "об", "обо", "у", "а", "но", "да", "или", "что", "чтобы", "как", "так", "то", "это", "этот", "эта", "эти", "тот", "та", "те", "там", "тут", "здесь", "же", "ли", "бы", "б", "уже", "еще", "ещё", "вот", "ну", "если", "когда", "где", "куда", "кто", "чем", "чего", "его", "ее", "её", "их", "им", "ему", "ей", "они", "оно", "она", "он", "мы", "вы", "ты", "я", "меня", "мне", "мной", "тебя", "тебе", "тобой", "нас", "нам", "вас", "вам", "себя", "себе", "мой", "моя", "мое", "моё", "мои", "твой", "твоя", "твое", "твои", "свой", "свою", "наш", "ваш", "был", "была", "было", "были", "быть", "есть", "будет", "буду", "будем", "очень", "просто", "тоже", "также", "только", "для", "при", "про", "над", "под", "через", "после", "перед", "между", "все", "всё", "весь", "вся", "всех", "всем", "сам", "сама", "само", "который", "которая", "которые", "какой", "какая", "какие", "такой", "такая", "такие", "потому", "поэтому", "чтоб", "может", "можно", "надо", "нужно", "вообще", "ага", "угу", "типа", "короче", "щас", "сейчас", "тогда", "потом", "даже", "лишь", "ведь", "раз", "этого", "этом", "этой", "том", "той", "тем", "того", "чему", "кого", "кому", "нибудь", "либо", "ой", "ах", "эх", "хм", "ок", "окей", "the", "a", "an", "and", "or", "but", "if", "then", "so", "of", "to", "in", "on", "at", "by", "for", "with", "from", "about", "as", "into", "like", "through", "after", "over", "between", "out", "against", "during", "without", "before", "under", "around", "among", "is", "am", "are", "was", "were", "be", "been", "being", "have", "has", "had", "do", "does", "did", "i", "me", "my", "mine", "you", "your", "yours", "he", "him", "his", "she", "her", "hers", "it", "its", "we", "us", "our", "they", "them", "their", "this", "that", "these", "those", "what", "which", "who", "whom", "there", "here", "when", "where", "why", "how", "all", "any", "both", "each", "few", "more", "most", "other", "some", "such", "only", "own", "same", "than", "too", "very", "can", "will", "just", "should", "would", "could", "also", "yes", "yeah", "ok", "okay", "im", "i'm", "it's", "its", "that's", "you're", "i'll", "i've", "oh", "um", "uh", "lol", "get", "got"}));
    }

    public static boolean isStopWord(String r1) {
        return STOP.contains(r1);
    }

    private static SharedPreferences prefs() {
        return IosgramConfig.prefs();
    }

    public static List<String> negations() {
        String r0 = prefs().getString("stats_negations", null);
        if (r0 != null) goto L7;
        return new ArrayList(DEFAULT_NEGATIONS);
    L7:
        return split(r0);
    }

    public static void setNegations(List<String> r2) {
        prefs().edit().putString("stats_negations", join(r2)).apply();
    }

    public static void resetNegations() {
        prefs().edit().remove("stats_negations").apply();
    }

    public static boolean negationsCustomized() {
        return prefs().contains("stats_negations");
    }

    public static List<String> excluded() {
        return split(prefs().getString("stats_excluded", ""));
    }

    public static void setExcluded(List<String> r2) {
        prefs().edit().putString("stats_excluded", join(r2)).apply();
    }

    public static String normalize(String r2) {
        if (r2 != null) goto L6;
        return "";
    L6:
        return r2.trim().toLowerCase(Locale.ROOT).replace(1105, 1077).replace(8217, '\'').replaceAll("\\s+", " ");
    }

    private static List<String> split(String r5) {
        LinkedHashSet r0 = new LinkedHashSet();
        if (TextUtils.isEmpty(r5) == true) goto L11;
        String[] r6 = r5.split("\n");
        int r1 = r6.length;
        int r2 = 0;
    L5:
        if (r2 >= r1) goto L11;
        String r3 = normalize(r6[r2]);
        if (r3.isEmpty() == true) goto L9;
        r0.add(r3);
    L9:
        r2 = r2 + 1;
    L11:
        return new ArrayList(r0);
    }

    private static String join(List<String> r3) {
        LinkedHashSet r0 = new LinkedHashSet();
        Iterator<String> r4 = r3.iterator();
    L4:
        if (r4.hasNext() == false) goto L9;
        String r1 = normalize(r4.next());
        if (r1.isEmpty() == true) goto L4;
        r0.add(r1);
        goto L4
    L9:
        return TextUtils.join("\n", r0);
    }
}
