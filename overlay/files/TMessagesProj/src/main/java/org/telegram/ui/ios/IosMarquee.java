package org.telegram.ui.ios;

import android.text.Layout;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

/**
 * Battery-friendly universal auto-marquee helper: any single-line {@link TextView} whose text is
 * truncated behind {@code ...} smoothly scrolls across once ({@code marqueeRepeatLimit = 1}) so
 * the user can read the full label on settings rows, menus, headers, and cards, then stops cleanly.
 */
public final class IosMarquee {

    private static final int TAG_ATTACHED = 0x494F5301;

    private IosMarquee() {
    }

    /** Configures a single-line {@link TextView} to auto-scroll once whenever its text is truncated. */
    public static void enableOnce(final TextView tv) {
        if (tv == null || tv instanceof EditText) {
            return;
        }
        if (Boolean.TRUE.equals(tv.getTag(TAG_ATTACHED))) {
            triggerIfTruncated(tv);
            return;
        }
        tv.setTag(TAG_ATTACHED, Boolean.TRUE);
        // Phase 9 #9: never permit horizontal glyph compression on single-line rows (OEM TextView auto-squeeze guard)
        if (tv.getTextScaleX() != 1.0f) {
            tv.setTextScaleX(1.0f);
        }
        if (tv.getLetterSpacing() < 0f) {
            tv.setLetterSpacing(0f);
        }
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        tv.setMarqueeRepeatLimit(1);
        tv.setHorizontallyScrolling(true);
        tv.setHorizontalFadingEdgeEnabled(true);

        tv.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if ((r - l) != (or - ol) && (r - l) > 0) {
                triggerIfTruncated(tv);
            }
        });
        tv.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                tv.postDelayed(() -> triggerIfTruncated(tv), 650);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                if (tv.isSelected()) {
                    tv.setSelected(false);
                }
            }
        });
        if (tv.isAttachedToWindow()) {
            tv.postDelayed(() -> triggerIfTruncated(tv), 650);
        }
    }

    /** Re-runs the single marquee cycle (e.g., when a recycled RecyclerView row binds new text). */
    public static void triggerIfTruncated(final TextView tv) {
        if (tv == null || !tv.isAttachedToWindow() || tv.getVisibility() != View.VISIBLE) {
            return;
        }
        final int avail = tv.getWidth() - tv.getCompoundPaddingLeft() - tv.getCompoundPaddingRight();
        if (avail <= 0) {
            return;
        }
        final CharSequence cs = tv.getText();
        if (TextUtils.isEmpty(cs)) {
            if (tv.isSelected()) tv.setSelected(false);
            return;
        }
        boolean cut = false;
        final Layout layout = tv.getLayout();
        if (layout != null && layout.getLineCount() > 0) {
            cut = layout.getEllipsisCount(0) > 0 || layout.getLineWidth(0) > avail + 1.5f;
        } else {
            cut = tv.getPaint().measureText(cs, 0, cs.length()) > avail + 1.5f;
        }
        if (cut) {
            if (tv.getEllipsize() != TextUtils.TruncateAt.MARQUEE) {
                tv.setEllipsize(TextUtils.TruncateAt.MARQUEE);
            }
            tv.setMarqueeRepeatLimit(1);
            // Reset selection cleanly so Android starts the 1-pass marquee from the beginning
            tv.setSelected(false);
            tv.setSelected(true);
        } else if (tv.isSelected()) {
            tv.setSelected(false);
        }
    }

    /** Walks a view hierarchy and enables single-pass marquee on single-line END-ellipsized labels. */
    public static void applyToTree(View root) {
        if (root == null) return;
        if (root instanceof org.telegram.ui.ActionBar.SimpleTextView) {
            final org.telegram.ui.ActionBar.SimpleTextView stv = (org.telegram.ui.ActionBar.SimpleTextView) root;
            if (stv.getMaxLines() <= 1) {
                stv.setIosScrollOnce(1);
            }
            return;
        }
        if (root instanceof TextView && !(root instanceof EditText)) {
            final TextView tv = (TextView) root;
            if (tv.getMaxLines() == 1 && tv.getEllipsize() == TextUtils.TruncateAt.END) {
                enableOnce(tv);
            }
            return;
        }
        if (root instanceof ViewGroup) {
            final ViewGroup vg = (ViewGroup) root;
            for (int i = 0, n = vg.getChildCount(); i < n; i++) {
                applyToTree(vg.getChildAt(i));
            }
        }
    }
}
