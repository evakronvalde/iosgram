package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import org.telegram.messenger.MessagesController;

import java.util.Calendar;

/**
 * F8.5 (#74 O10): user ID and approximate registration date in profile username context menu.
 */
public final class IosgramAccountAge {

    private IosgramAccountAge() {
    }

    private static final String KEY = "iosgramShowUserId";

    public static boolean enabled() {
        return MessagesController.getGlobalMainSettings().getBoolean(KEY, true);
    }

    public static void setEnabled(boolean value) {
        MessagesController.getGlobalMainSettings().edit().putBoolean(KEY, value).apply();
    }

    // {user id, unix time}
    private static final long[][] ANCHORS = {
        {1000000L, 1380326400L},
        {7679610L, 1388448000L},
        {15835244L, 1392940000L},
        {44634663L, 1399334000L},
        {54845238L, 1411257000L},
        {63263518L, 1414454000L},
        {101260938L, 1425600000L},
        {109393468L, 1439078000L},
        {143445125L, 1448928000L},
        {171295414L, 1457481000L},
        {222021233L, 1465344000L},
        {278941742L, 1473465000L},
        {337808429L, 1487707000L},
        {400169472L, 1501459000L},
        {805158066L, 1563208000L},
        {1974255900L, 1634000000L},
        {5000000000L, 1641000000L},
        {5500000000L, 1660000000L},
        {6000000000L, 1675000000L},
        {6500000000L, 1695000000L},
        {7000000000L, 1712000000L},
        {7500000000L, 1727000000L},
        {8000000000L, 1741500000L},
        {8500000000L, 1756500000L},
        {9000000000L, 1771500000L},
        {9500000000L, 1786500000L},
    };

    /** Unix seconds, or 0 when the ID is not a user ID. */
    public static long estimate(long userId) {
        if (userId <= 0) return 0;
        if (userId <= ANCHORS[0][0]) return ANCHORS[0][1] - (ANCHORS[0][0] - userId) * 86400L / 20000L;
        for (int i = 1; i < ANCHORS.length; i++) {
            if (userId <= ANCHORS[i][0]) {
                final long[] a = ANCHORS[i - 1], b = ANCHORS[i];
                return a[1] + (long) ((double) (userId - a[0]) / (b[0] - a[0]) * (b[1] - a[1]));
            }
        }
        final long[] a = ANCHORS[ANCHORS.length - 2], b = ANCHORS[ANCHORS.length - 1];
        long time = b[1] + (long) ((double) (userId - b[0]) / (b[0] - a[0]) * (b[1] - a[1]));
        final long now = System.currentTimeMillis() / 1000L;
        return Math.min(time, now);
    }

    private static final String[] MONTHS_RU = {"январь", "февраль", "март", "апрель", "май", "июнь", "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь"};
    private static final String[] MONTHS_EN = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};

    /** «≈ март 2016» */
    public static String formatDate(long userId) {
        final long time = estimate(userId);
        if (time <= 0) return "";
        final Calendar c = Calendar.getInstance();
        c.setTimeInMillis(time * 1000L);
        final int m = c.get(Calendar.MONTH);
        return "≈ " + (IosgramConfig.isRussian() ? MONTHS_RU[m] : MONTHS_EN[m]) + " " + c.get(Calendar.YEAR);
    }

    /** Context-menu info header without middle dots. */
    public static String value(long userId) {
        final String d = formatDate(userId);
        return "ID " + userId + (d.isEmpty() ? "" : "\n" + t("Регистрация: ", "Joined: ") + d);
    }

    public static String title() {
        return t("ID и дата регистрации", "ID and Join Date");
    }
}
