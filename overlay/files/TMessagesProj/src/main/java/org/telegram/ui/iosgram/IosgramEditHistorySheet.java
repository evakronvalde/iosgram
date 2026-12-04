package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.util.TypedValue;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * #88 F8.2 + 32a D5: «История правок» — earlier versions oldest first, then the current text,
 * with word-level diff highlighting between consecutive edits.
 */
public class IosgramEditHistorySheet extends IosgramSheet {

    private static final Pattern TOKEN_PATTERN = Pattern.compile("\\S+|\\s+");

    public IosgramEditHistorySheet(Context context, MessageObject mo) {
        super(context, IosgramConfig.t("История правок", "Edit History"));
        final ArrayList<IosgramEditHistory.Version> versions = IosgramEditHistory.get(mo);
        final LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);

        String previousText = null;
        for (int i = 0; i < versions.size(); i++) {
            final IosgramEditHistory.Version v = versions.get(i);
            final String label = (i == 0
                ? IosgramConfig.t("Оригинал", "Original")
                : IosgramConfig.t("Правка ", "Edit ") + i) + " · " + format(v.date);
            final CharSequence rendered = previousText == null
                ? v.text
                : buildWordDiff(previousText, v.text);
            addCard(context, list, label, rendered, false);
            previousText = v.text;
        }

        final int now = mo.messageOwner.edit_date != 0 ? mo.messageOwner.edit_date : mo.messageOwner.date;
        final String currentText = mo.messageOwner.message != null ? mo.messageOwner.message : "";
        final CharSequence renderedCurrent = previousText == null
            ? currentText
            : buildWordDiff(previousText, currentText);
        addCard(context, list, IosgramConfig.t("Сейчас", "Current") + " · " + format(now), renderedCurrent, true);

        final ScrollView scroll = new ScrollView(context);
        scroll.addView(list);
        content.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final TextView foot = new TextView(context);
        foot.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        foot.setTypeface(IosFonts.regular());
        foot.setTextColor(secondaryText());
        foot.setText(IosgramConfig.t("Версии хранятся только на этом устройстве.", "Versions are stored only on this device."));
        foot.setPadding(dp(32), dp(4), dp(32), dp(24) + AndroidUtilities.navigationBarHeight);
        content.addView(foot);

        scroll.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                if (scroll.getViewTreeObserver().isAlive()) {
                    scroll.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                }
                final int max = (int) (AndroidUtilities.displaySize.y * 0.65f);
                if (scroll.getHeight() > max) {
                    scroll.getLayoutParams().height = max;
                    scroll.requestLayout();
                }
            }
        });
    }

    private static String format(int date) {
        return LocaleController.formatDateAudio(date, true);
    }

    private static ArrayList<String> tokenize(String s) {
        final ArrayList<String> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        final Matcher m = TOKEN_PATTERN.matcher(s);
        while (m.find()) {
            out.add(m.group());
        }
        return out;
    }

    private CharSequence buildWordDiff(String oldStr, String newStr) {
        if (oldStr == null || newStr == null || oldStr.equals(newStr)) {
            return newStr != null ? newStr : "";
        }
        final ArrayList<String> a = tokenize(oldStr);
        final ArrayList<String> b = tokenize(newStr);
        if (a.size() * b.size() > 90_000) {
            return newStr;
        }
        final int n = a.size();
        final int m = b.size();
        final int[][] dpTable = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            final String ai = a.get(i);
            for (int j = m - 1; j >= 0; j--) {
                if (ai.equals(b.get(j))) {
                    dpTable[i][j] = 1 + dpTable[i + 1][j + 1];
                } else {
                    dpTable[i][j] = Math.max(dpTable[i + 1][j], dpTable[i][j + 1]);
                }
            }
        }

        final int addBg = dark() ? 0x3830D158 : 0x2E34C759;
        final int addFg = dark() ? 0xFF63E683 : 0xFF1B7F37;
        final int delBg = dark() ? 0x38FF453A : 0x26FF3B30;
        final int delFg = dark() ? 0xFFFF6961 : 0xFFB8251E;

        final SpannableStringBuilder sb = new SpannableStringBuilder();
        int i = 0, j = 0;
        while (i < n || j < m) {
            if (i < n && j < m && a.get(i).equals(b.get(j))) {
                sb.append(a.get(i));
                i++;
                j++;
            } else if (j < m && (i == n || dpTable[i][j + 1] >= dpTable[i + 1][j])) {
                final String tok = b.get(j++);
                final int start = sb.length();
                sb.append(tok);
                if (!tok.trim().isEmpty()) {
                    sb.setSpan(new BackgroundColorSpan(addBg), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new ForegroundColorSpan(addFg), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            } else {
                final String tok = a.get(i++);
                if (!tok.trim().isEmpty()) {
                    final int start = sb.length();
                    sb.append(tok);
                    sb.setSpan(new BackgroundColorSpan(delBg), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new ForegroundColorSpan(delFg), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new StrikethroughSpan(), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    if (j < m && !b.get(j).startsWith(" ")) {
                        sb.append(' ');
                    }
                }
            }
        }
        return sb;
    }

    private void addCard(Context context, LinearLayout list, String caption, CharSequence text, boolean current) {
        list.addView(sectionTitle(context, caption), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));
        final TextView body = new TextView(context);
        body.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        body.setTypeface(IosFonts.regular());
        body.setTextColor(current ? textColor() : secondaryText());
        body.setTextIsSelectable(true);
        body.setText(text == null || text.length() == 0 ? IosgramConfig.t("(без текста)", "(no text)") : text);
        body.setPadding(dp(16), dp(11), dp(16), dp(11));
        final GradientDrawable bg = new GradientDrawable();
        bg.setColor(cardColor());
        bg.setCornerRadius(dp(10));
        body.setBackground(bg);
        list.addView(body, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));
    }
}
