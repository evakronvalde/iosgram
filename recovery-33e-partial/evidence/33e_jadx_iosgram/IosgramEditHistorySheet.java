package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramEditHistorySheet extends IosgramSheet {
    private static final Pattern TOKEN_PATTERN = null;

    static {
        TOKEN_PATTERN = Pattern.compile("\\S+|\\s+");
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r11v0, types: [org.telegram.ui.iosgram.IosgramEditHistorySheet] */
    /* JADX WARN: Type inference failed for: r13v16, types: [java.lang.CharSequence] */
    /* JADX WARN: Type inference failed for: r13v19 */
    /* JADX WARN: Type inference failed for: r13v2, types: [java.lang.String] */
    /* JADX WARN: Type inference failed for: r13v20 */
    /* JADX WARN: Type inference failed for: r13v3 */
    /* JADX WARN: Type inference failed for: r5v0, types: [java.lang.CharSequence] */
    public IosgramEditHistorySheet(Context r12, MessageObject r13) {
        super(r12, IosgramConfig.t("История правок", "Edit History"));
        ArrayList<IosgramEditHistory.Version> r0 = IosgramEditHistory.get(r13);
        LinearLayout r3 = new LinearLayout(r12);
        r3.setOrientation(1);
        String r1 = null;
        int r8 = 0;
    L4:
        if (r8 >= r0.size()) goto L15;
        IosgramEditHistory.Version r9 = r0.get(r8);
        StringBuilder r2 = new StringBuilder();
        if (r8 != 0) goto L8;
        String r5 = IosgramConfig.t("Оригинал", "Original");
    L9:
        r2.append(r5);
        r2.append(", ");
        r2.append(format(r9.date));
        String r4 = r2.toString();
        if (r1 != null) goto L12;
        CharSequence r6 = r9.text;
    L13:
        addCard(r12, r3, r4, r6, false);
        r1 = r9.text;
        r8 = r8 + 1;
        goto L4
    L12:
        r6 = buildWordDiff(r1, r9.text);
        goto L13
    L8:
        r5 = IosgramConfig.t("Правка ", "Edit ") + r8;
        goto L9
    L15:
        if (r13.messageOwner.edit_date == 0) goto L17;
        int r14 = r13.messageOwner.edit_date;
    L19:
        if (r13.messageOwner.message == null) goto L21;
        ?? r15 = r13.messageOwner.message;
    L22:
        if (r1 == null) goto L24;
        r15 = buildWordDiff(r1, r15);
    L24:
        addCard(r12, r3, IosgramConfig.t("Текущая версия", "Current") + ", " + format(r14), r15, true);
        final ScrollView r11 = new ScrollView(r12);
        r11.addView(r3);
        this.content.addView(r11, LayoutHelper.createLinear(-1, -2));
        TextView r16 = new TextView(r12);
        IosFonts.textViewSetTextSize(r16, 1, 13.0f);
        IosFonts.textViewSetTypeface(r16, IosFonts.regular());
        r16.setTextColor(secondaryText());
        r16.setText(IosgramConfig.t("Версии хранятся только на этом устройстве.", "Versions are stored only on this device."));
        r16.setPadding(AndroidUtilities.dp(32.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(32.0f), AndroidUtilities.dp(24.0f) + AndroidUtilities.navigationBarHeight);
        this.content.addView(r16);
        r11.getViewTreeObserver().addOnGlobalLayoutListener(new AnonymousClass1(this, r11));
        return;
    L21:
        r15 = "";
        goto L22
    L17:
        r14 = r13.messageOwner.date;
        goto L19
    }

    private static String format(int r2) {
        return LocaleController.formatDateAudio(r2, true);
    }

    private static ArrayList<String> tokenize(String r2) {
        ArrayList<String> r0 = new ArrayList();
        if (r2 != null) goto L5;
    L10:
        return r0;
    L5:
        if (r2.isEmpty() == true) goto L10;
        Matcher r3 = TOKEN_PATTERN.matcher(r2);
    L8:
        if (r3.find() == false) goto L10;
        r0.add(r3.group());
        goto L8
    }

    private CharSequence buildWordDiff(String r14, String r15) {
        if (r14 == null) goto L59;
        if (r15 == null) goto L59;
        if (r14.equals(r15) == true) goto L59;
        ArrayList<String> r13 = tokenize(r14);
        ArrayList<String> r16 = tokenize(r15);
        if ((r13.size() * r16.size()) > 90000) goto L60;
        int r0 = r13.size();
        int r1 = r16.size();
        int r2 = 0;
        int[][] r3 = (int[][]) Array.newInstance(Integer.TYPE, new int[]{r0 + 1, r1 + 1});
        int r17 = r0 - 1;
    L9:
        if (r17 < 0) goto L19;
        String r5 = r13.get(r17);
        int r6 = r1 - 1;
    L11:
        if (r6 < 0) goto L17;
        if (r5.equals(r16.get(r6)) == false) goto L15;
        r3[r17][r6] = r3[r17 + 1][r6 + 1] + 1;
    L16:
        r6 = r6 - 1;
        goto L11
    L15:
        int[] r7 = r3[r17];
        r7[r6] = Math.max(r3[r17 + 1][r6], r7[r6 + 1]);
        goto L16
    L17:
        r17 = r17 - 1;
        goto L9
    L19:
        if (dark() == false) goto L21;
        int r18 = 942723416;
    L22:
        int r4 = r18;
        if (dark() == false) goto L25;
        int r19 = -10230141;
    L26:
        int r8 = r19;
        if (dark() == false) goto L29;
        int r110 = 956253498;
    L30:
        int r9 = r110;
        if (dark() == false) goto L33;
        int r111 = -38559;
    L34:
        int r10 = r111;
        SpannableStringBuilder r11 = new SpannableStringBuilder();
        int r112 = 0;
    L35:
        if (r2 >= r0) goto L36;
        if (r112 >= r1) goto L43;
        if (r13.get(r2).equals(r16.get(r112)) == false) goto L43;
        r11.append(r13.get(r2));
        r2 = r2 + 1;
        r112 = r112 + 1;
    L43:
        if (r112 >= r1) goto L51;
        if (r2 == r0) goto L47;
        if (r3[r2][r112 + 1] < r3[r2 + 1][r112]) goto L51;
    L47:
        int r12 = r112 + 1;
        String r113 = r16.get(r112);
        int r114 = r11.length();
        r11.append(r113);
        if (r113.trim().isEmpty() == true) goto L50;
        r11.setSpan(new BackgroundColorSpan(r4), r114, r11.length(), 33);
        r11.setSpan(new ForegroundColorSpan(r8), r114, r11.length(), 33);
    L50:
        r112 = r12;
    L51:
        int r115 = r2 + 1;
        String r20 = r13.get(r2);
        if (r20.trim().isEmpty() == true) goto L58;
        int r116 = r11.length();
        r11.append(r20);
        r11.setSpan(new BackgroundColorSpan(r9), r116, r11.length(), 33);
        r11.setSpan(new ForegroundColorSpan(r10), r116, r11.length(), 33);
        r11.setSpan(new StrikethroughSpan(), r116, r11.length(), 33);
        if (r112 >= r1) goto L58;
        if (r16.get(r112).startsWith(" ") == true) goto L58;
        r11.append(' ');
    L58:
        r2 = r115;
        goto L35
    L36:
        if (r112 < r1) goto L43;
        return r11;
    L33:
        r111 = -4709090;
        goto L34
    L29:
        r110 = 654261040;
        goto L30
    L25:
        r19 = -14975177;
        goto L26
    L21:
        r18 = 775210841;
    L60:
        return r15;
    L59:
        if (r15 != null) goto L60;
        return "";
    }

    private void addCard(Context r7, LinearLayout r8, String r9, CharSequence r10, boolean r11) {
        r8.addView(sectionTitle(r7, r9), LayoutHelper.createLinear(-1, -2, 0.0f, 10.0f, 0.0f, 0.0f));
        TextView r6 = new TextView(r7);
        IosFonts.textViewSetTextSize(r6, 1, 17.0f);
        IosFonts.textViewSetTypeface(r6, IosFonts.regular());
        if (r11 == false) goto L5;
        int r12 = textColor();
    L6:
        r6.setTextColor(r12);
        r6.setTextIsSelectable(true);
        if (r10 != null) goto L9;
    L10:
        r10 = IosgramConfig.t("(без текста)", "(no text)");
    L11:
        r6.setText(r10);
        r6.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(11.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(11.0f));
        GradientDrawable r13 = new GradientDrawable();
        r13.setColor(cardColor());
        r13.setCornerRadius(AndroidUtilities.dp(10.0f));
        r6.setBackground(r13);
        r8.addView(r6, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 0.0f));
        return;
    L9:
        if (r10.length() != 0) goto L11;
    L5:
        r12 = secondaryText();
        goto L6
    }
}
