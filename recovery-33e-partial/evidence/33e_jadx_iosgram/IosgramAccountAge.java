package org.telegram.ui.iosgram;

import java.util.Calendar;
import org.telegram.messenger.MessagesController;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramAccountAge {
    private static final long[][] ANCHORS = null;
    private static final String KEY = "iosgramShowUserId";
    private static final String[] MONTHS_EN = null;
    private static final String[] MONTHS_RU = null;

    private IosgramAccountAge() {
    }

    public static boolean enabled() {
        return MessagesController.getGlobalMainSettings().getBoolean("iosgramShowUserId", true);
    }

    public static void setEnabled(boolean r2) {
        MessagesController.getGlobalMainSettings().edit().putBoolean("iosgramShowUserId", r2).apply();
    }

    static {
        ANCHORS = new long[][]{new long[]{1000000, 1380326400}, new long[]{7679610, 1388448000}, new long[]{15835244, 1392940000}, new long[]{44634663, 1399334000}, new long[]{54845238, 1411257000}, new long[]{63263518, 1414454000}, new long[]{101260938, 1425600000}, new long[]{109393468, 1439078000}, new long[]{143445125, 1448928000}, new long[]{171295414, 1457481000}, new long[]{222021233, 1465344000}, new long[]{278941742, 1473465000}, new long[]{337808429, 1487707000}, new long[]{400169472, 1501459000}, new long[]{805158066, 1563208000}, new long[]{1974255900, 1634000000}, new long[]{5000000000L, 1641000000}, new long[]{5500000000L, 1660000000}, new long[]{6000000000L, 1675000000}, new long[]{6500000000L, 1695000000}, new long[]{7000000000L, 1712000000}, new long[]{7500000000L, 1727000000}, new long[]{8000000000L, 1741500000}, new long[]{8500000000L, 1756500000}, new long[]{9000000000L, 1771500000}, new long[]{9500000000L, 1786500000}};
        MONTHS_RU = new String[]{"январь", "февраль", "март", "апрель", "май", "июнь", "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь"};
        MONTHS_EN = new String[]{"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
    }

    public static long estimate(long r10) {
        if (r10 > 0) goto L5;
        return 0;
    L5:
        long[] r0 = ANCHORS[0];
        long r2 = r0[0];
        if (r10 <= r2) goto L8;
        int r1 = 1;
    L10:
        long[][] r3 = ANCHORS;
        if (r1 >= r3.length) goto L17;
        long[] r4 = r3[r1];
        long r6 = r4[0];
        if (r10 <= r6) goto L14;
        r1 = r1 + 1;
        goto L10
    L14:
        long[] r5 = r3[r1 - 1];
        long r8 = r5[1];
        long r7 = r5[0];
        return r8 + ((long) (((r10 - r7) / (r6 - r7)) * (r4[1] - r8)));
    L17:
        long[] r9 = r3[r3.length - 2];
        long[] r11 = r3[r3.length - 1];
        long r12 = r11[1];
        long r13 = r11[0];
        return Math.min(r12 + ((long) (((r10 - r13) / (r13 - r9[0])) * (r12 - r9[1]))), System.currentTimeMillis() / 1000);
    L8:
        return r0[1] - (((r2 - r10) * 86400) / 20000);
    }

    public static String formatDate(long r3) {
        long r4 = estimate(r3);
        if (r4 > 0) goto L6;
        return "";
    L6:
        Calendar r0 = Calendar.getInstance();
        r0.setTimeInMillis(r4 * 1000);
        int r5 = r0.get(2);
        StringBuilder r6 = new StringBuilder("≈ ");
        if (IosgramConfig.isRussian() == false) goto L9;
        String r7 = MONTHS_RU[r5];
    L10:
        r6.append(r7);
        r6.append(" ");
        r6.append(r0.get(1));
        return r6.toString();
    L9:
        r7 = MONTHS_EN[r5];
        goto L10
    }

    public static String value(long r3) {
        String r0 = formatDate(r3);
        StringBuilder r1 = new StringBuilder("ID ");
        r1.append(r3);
        if (r0.isEmpty() == false) goto L5;
        String r4 = "";
    L6:
        r1.append(r4);
        return r1.toString();
    L5:
        r4 = "\n" + IosgramConfig.t("Регистрация: ", "Joined: ") + r0;
        goto L6
    }

    public static String title() {
        return IosgramConfig.t("ID и дата регистрации", "ID and Join Date");
    }
}
