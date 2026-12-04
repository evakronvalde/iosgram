package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

/**
 * #83 X18: «Проверка соединения» as an iOS sheet — every «name: result» line of the diagnostics becomes an inset-grouped
 * row (✓ green, ✗ red), the verdict is the footer, and «Скопировать отчёт» / «Поделиться» are rows of their own card.
 * Replaces the Android AlertDialog with monospace text.
 */
public class IosgramDiagSheet extends IosgramSheet {

    public IosgramDiagSheet(Context context, CharSequence title, String summary, Runnable onCopy, Runnable onShare) {
        super(context, title);
        final ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        final LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, dp(24));
        scroll.addView(list);

        LinearLayout card = null;
        final StringBuilder footer = new StringBuilder();
        boolean firstInCard = true;
        for (String raw : (summary == null ? "" : summary).split("\n")) {
            final String line = raw.trim();
            if (line.isEmpty()) {
                card = null;
                continue;
            }
            final int colon = line.indexOf(": ");
            if (colon <= 0 || colon > 40) {
                if (footer.length() > 0) footer.append('\n');
                footer.append(line);
                continue;
            }
            if (card == null) {
                card = card(context);
                list.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 8, 16, 0));
                firstInCard = true;
            }
            if (!firstInCard) card.addView(separator(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 16, 0, 0, 0));
            firstInCard = false;
            card.addView(row(context, line.substring(0, colon), line.substring(colon + 2)), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
        if (footer.length() > 0) {
            final TextView f = new TextView(context);
            f.setTypeface(IosFonts.regular());
            f.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            f.setTextColor(secondaryText());
            f.setText(footer);
            list.addView(f, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 32, 8, 32, 0));
        }
        final LinearLayout actions = card(context);
        actions.addView(button(context, t("Скопировать отчёт", "Copy Report"), () -> {
            dismiss();
            if (onCopy != null) onCopy.run();
        }), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50));
        actions.addView(separator(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 16, 0, 0, 0));
        actions.addView(button(context, t("Поделиться отчётом", "Share Report"), () -> {
            dismiss();
            if (onShare != null) onShare.run();
        }), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50));
        list.addView(actions, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 20, 16, 0));

        final int maxH = (int) (AndroidUtilities.displaySize.y * 0.72f);
        content.addView(new LimitedFrame(context, scroll, maxH), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private static LinearLayout card(Context context) {
        final LinearLayout c = new LinearLayout(context);
        c.setOrientation(LinearLayout.VERTICAL);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(26));
        bg.setColor(cardColor());
        c.setBackground(bg);
        return c;
    }

    private static View separator(Context context) {
        final View v = new View(context);
        v.setBackgroundColor(dark() ? 0x5C545458 : 0x4A3C3C43);
        return v;
    }

    private static View row(Context context, String title, String value) {
        final LinearLayout r = new LinearLayout(context);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(48));
        r.setPadding(dp(16), dp(6), dp(16), dp(6));
        final TextView l = new TextView(context);
        l.setTypeface(IosFonts.regular());
        l.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        l.setTextColor(textColor());
        l.setSingleLine(true);
        l.setText(title);
        r.addView(l, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0f, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));
        final TextView v = new TextView(context);
        v.setTypeface(IosFonts.regular());
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        final boolean ok = value.startsWith("✓"), bad = value.startsWith("✗");
        v.setTextColor(ok ? 0xFF34C759 : bad ? 0xFFFF453A : secondaryText());
        v.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        v.setMaxLines(3);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setText(value);
        v.setTextIsSelectable(true);
        r.addView(v, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));
        return r;
    }

    private static View button(Context context, String text, Runnable onClick) {
        final TextView b = new TextView(context);
        b.setTypeface(IosFonts.regular());
        b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        b.setTextColor(org.telegram.ui.ios.IosColors.accent());
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setText(text);
        b.setBackground(Theme.createSelectorDrawable(dark() ? 0x14FFFFFF : 0x0F000000, Theme.RIPPLE_MASK_ALL));
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    /** A frame that wraps its scroll view but never grows above {@code maxH}. */
    private static class LimitedFrame extends android.widget.FrameLayout {
        private final int maxH;

        LimitedFrame(Context context, View child, int maxH) {
            super(context);
            this.maxH = maxH;
            addView(child, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
        }
    }
}
