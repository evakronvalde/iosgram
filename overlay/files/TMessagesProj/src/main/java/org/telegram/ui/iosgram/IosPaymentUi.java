package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosInsetGroups;
import org.telegram.ui.ios.chat.IosChatMetrics;

/**
 * iOS 13.5 look for the legacy Android payment screens ({@code PaymentFormActivity}).
 *
 * <p>The Android checkout is a {@code LinearLayout} of full-bleed white rows. The generic
 * {@code IosFragmentAutoStyler} turned <em>every</em> one of those rows into its own rounded card, so a two-row block
 * («100 Звёзд Telegram» / «Итого», «способ оплаты» / «платёжный провайдер») painted two 26 pt capsules stacked on top
 * of each other — the pinched «waist» the screenshots showed. Here a run of rows becomes <b>one</b> card, exactly like
 * {@code ItemListItem}s inside an {@code ItemListSection}: only the first row is rounded at the top, only the last one
 * at the bottom, the rows in between are square, the separators stay inside the card, and the section headers/footers
 * move out of the card (SF Regular 13, gray, 16 + 16 pt inset).
 *
 * <p>The Android «PAY» strip ({@code BottomFrameLayout}: full-bleed accent fill, 14 sp bold uppercase label glued to
 * the bottom edge, and a big expanding circle when the recurring checkbox flips) becomes the iOS 26 filled capsule:
 * 50 pt tall, 25 pt radius, 16 pt side insets, 12 pt above the home indicator, SF Semibold 17 and the onAccent colour.
 *
 * <p>The provider page (Smart Glocal / T-Bank ACS) is a {@link WebView}. Its white flash and the Chromium
 * «ERR_TIMED_OUT» page with the Android robot are replaced: the web view starts on the theme background, and a failed
 * main-frame load is swapped for a native iOS error card with «Повторить» / «Открыть в браузере».
 */
public final class IosPaymentUi {

    private static final int TAG_WEB_ERROR = 0x494F5001;
    private static final int TAG_WEB_LOADING = 0x494F5002;
    private static final int TAG_WEB_HOST = 0x494F5003;

    /** 50 pt pill + 12 pt above the home indicator: how much room the floating button takes at the bottom. */
    private static final int PAY_BAR_HEIGHT_DP = 50;
    private static final int PAY_BAR_BOTTOM_DP = 12;

    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF rect = new RectF();

    private IosPaymentUi() {
    }

    public static boolean enabled() {
        return IosChatMetrics.ENABLED;
    }

    /** Space the floating «Pay» capsule occupies, so the scroll content is not hidden behind it. */
    public static int payBarSpacePx() {
        return dp(PAY_BAR_HEIGHT_DP + PAY_BAR_BOTTOM_DP) + AndroidUtilities.navigationBarHeight;
    }

    // ------------------------------------------------------------------ page

    /**
     * Turns the checkout / card / shipping / password forms into iOS inset grouped sections.
     *
     * @param root    the fragment root (gets the grouped page background)
     * @param content the {@code linearLayout2} that holds the rows
     * @param hasPayBar whether the floating «Pay» capsule is present on this step
     */
    public static void applyPage(View root, LinearLayout content, Theme.ResourcesProvider rp, boolean hasPayBar) {
        if (!enabled() || content == null) {
            return;
        }
        if (root != null) {
            ThemeBind.clear(root);
            ThemeBind.backgroundColor(root, Theme.key_windowBackgroundGray, rp);
        }
        final int fill = Theme.getColor(Theme.key_windowBackgroundWhite, rp);
        final int rippleColor = Theme.getColor(Theme.key_listSelector, rp);

        final int bottomPadding = dp(24) + (hasPayBar ? payBarSpacePx() : 0);
        content.setPadding(content.getPaddingLeft(), Math.max(content.getPaddingTop(), dp(12)), content.getPaddingRight(),
            Math.max(content.getPaddingBottom(), bottomPadding));

        final int count = content.getChildCount();
        int i = 0;
        while (i < count) {
            final View child = content.getChildAt(i);
            if (!isRow(child, fill)) {
                stylePlainChild(child, fill, rp);
                i++;
                continue;
            }
            final int start = i;
            while (i < count && isRow(content.getChildAt(i), fill)) {
                i++;
            }
            final int end = i - 1;
            // hidden rows (address fields of an invoice without shipping) must not take the card's rounded ends
            int firstVisible = -1;
            int lastVisible = -1;
            for (int j = start; j <= end; j++) {
                final View row = content.getChildAt(j);
                if (row != null && row.getVisibility() != View.GONE) {
                    if (firstVisible < 0) {
                        firstVisible = j;
                    }
                    lastVisible = j;
                }
            }
            for (int j = start; j <= end; j++) {
                final View row = content.getChildAt(j);
                if (row == null || row.getVisibility() == View.GONE) {
                    continue;
                }
                styleRow(row, fill, rippleColor, j == firstVisible, j == lastVisible);
            }
        }
    }

    /** A white full-bleed row of a section (settings cell, price row, field container). */
    private static boolean isRow(View v, int fill) {
        if (v == null || v.getVisibility() == View.GONE) {
            return true; // hidden rows must not split a section in two
        }
        if (v instanceof WebView) {
            return false;
        }
        final String cls = v.getClass().getSimpleName();
        if (cls.equals("ShadowSectionCell") || cls.equals("HeaderCell") || cls.equals("GraySectionCell")
            || cls.equals("TextInfoPrivacyCell")) {
            return false;
        }
        final Drawable bg = v.getBackground();
        if (bg instanceof ColorDrawable) {
            return ((ColorDrawable) bg).getColor() == fill;
        }
        return bg instanceof RippleDrawable || bg instanceof GradientDrawable;
    }

    private static void styleRow(View v, int fill, int rippleColor, boolean first, boolean last) {
        if (v == null) {
            return;
        }
        final float r = dp(IosInsetGroups.RADIUS);
        final float[] radii = new float[]{
            first ? r : 0f, first ? r : 0f,
            first ? r : 0f, first ? r : 0f,
            last ? r : 0f, last ? r : 0f,
            last ? r : 0f, last ? r : 0f
        };
        final GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(fill);
        bg.setCornerRadii(radii);
        final GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setColor(Color.WHITE);
        mask.setCornerRadii(radii);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor), bg, mask));
        // the generic styler may have clipped the row to its own 26 pt outline; a middle row must be square
        v.setClipToOutline(false);

        final ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            final ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            mlp.leftMargin = dp(IosInsetGroups.INSET);
            mlp.rightMargin = dp(IosInsetGroups.INSET);
            v.setLayoutParams(mlp);
        }
    }

    private static void stylePlainChild(View v, int fill, Theme.ResourcesProvider rp) {
        if (v == null) {
            return;
        }
        final String cls = v.getClass().getSimpleName();
        if (cls.equals("HeaderCell")) {
            // iOS ItemListSectionHeaderItem: outside the card, SF Regular 13, gray, 16 + 16 pt inset
            ThemeBind.clear(v);
            v.setBackground(null);
            final TextView tv = firstTextView(v);
            if (tv != null) {
                tv.setTypeface(IosFonts.regular());
                tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                ThemeBind.textColor(tv, Theme.key_windowBackgroundWhiteGrayText, rp);
                tv.setAllCaps(true);
                final CharSequence text = tv.getText();
                if (text != null) {
                    tv.setText(text.toString().toUpperCase(LocaleController.getInstance().getCurrentLocale()));
                }
                sideInsets(tv, IosInsetGroups.INSET * 2);
            }
            return;
        }
        if (cls.equals("TextInfoPrivacyCell") || cls.equals("GraySectionCell") || cls.equals("ShadowSectionCell")) {
            // iOS ItemListTextItem: a footnote on the page background, not on a card
            ThemeBind.clear(v);
            v.setBackground(null);
            final TextView tv = firstTextView(v);
            if (tv != null && cls.equals("TextInfoPrivacyCell")) {
                tv.setTypeface(IosFonts.regular());
                tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                ThemeBind.textColor(tv, Theme.key_windowBackgroundWhiteGrayText, rp);
                tv.setLineSpacing(dp(2), 1f);
                sideInsets(tv, IosInsetGroups.INSET * 2);
            }
            return;
        }
        if (v instanceof TextView) {
            final TextView tv = (TextView) v;
            final Drawable bg = v.getBackground();
            if (bg instanceof ColorDrawable && ((ColorDrawable) bg).getColor() == fill) {
                ThemeBind.clear(v);
                v.setBackground(null);
            }
            tv.setTypeface(IosFonts.regular());
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            ThemeBind.textColor(tv, Theme.key_windowBackgroundWhiteGrayText, rp);
        }
    }

    private static TextView firstTextView(View v) {
        if (v instanceof TextView) {
            return (TextView) v;
        }
        if (v instanceof ViewGroup) {
            final ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                final TextView tv = firstTextView(vg.getChildAt(i));
                if (tv != null) {
                    return tv;
                }
            }
        }
        return null;
    }

    private static void sideInsets(View v, int sideDp) {
        final ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            final ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            mlp.leftMargin = dp(sideDp);
            mlp.rightMargin = dp(sideDp);
            v.setLayoutParams(mlp);
        }
    }

    // ------------------------------------------------------------------ pay button

    /** iOS 26 «.filled» capsule: 50 pt tall, accent fill, white SF Semibold 17 centred label. */
    public static void stylePayBar(View bar, TextView label, View progress, Theme.ResourcesProvider rp) {
        if (!enabled() || bar == null) {
            return;
        }
        final int accent = Theme.getColor(Theme.key_featuredStickers_addButton, rp);
        final int onAccent = IosColors.onAccent(accent);

        if (label != null) {
            label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            label.setTypeface(IosFonts.semibold());
            label.setTextColor(onAccent);
            label.setLetterSpacing(0f);
            label.setAllCaps(false);
            label.setText(iosLabel(label.getText()));
            label.setShadowLayer(0, 0, 0, 0);
        }
        if (progress instanceof org.telegram.ui.Components.ContextProgressView) {
            ((org.telegram.ui.Components.ContextProgressView) progress).setColors(onAccent & 0x2fffffff, onAccent);
        }

        bar.setBackground(null);
        bar.setClickable(true);
        final ViewGroup.LayoutParams lp = bar.getLayoutParams();
        if (lp instanceof FrameLayout.LayoutParams) {
            final FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) lp;
            flp.height = dp(PAY_BAR_HEIGHT_DP);
            flp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            flp.leftMargin = dp(IosInsetGroups.INSET);
            flp.rightMargin = dp(IosInsetGroups.INSET);
            flp.bottomMargin = dp(PAY_BAR_BOTTOM_DP) + AndroidUtilities.navigationBarHeight;
            flp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            bar.setLayoutParams(flp);
        }
        if (bar instanceof android.view.ViewGroup) ((android.view.ViewGroup) bar).setClipChildren(false);
        bar.invalidate();
    }

    /** Painted from {@code BottomFrameLayout.onDraw}; {@code progress} is the recurring-checkbox reveal. */
    public static void drawPayBar(Canvas canvas, View bar, float progress, Theme.ResourcesProvider rp) {
        if (bar == null || bar.getWidth() <= 0 || bar.getHeight() <= 0) {
            return;
        }
        final int accent = Theme.getColor(Theme.key_featuredStickers_addButton, rp);
        final int track = Theme.getColor(Theme.key_switchTrackBlue, rp);
        final int color = blend(track, accent, Math.max(0f, Math.min(1f, progress)));
        rect.set(0, 0, bar.getWidth(), bar.getHeight());
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawRoundRect(rect, bar.getHeight() / 2f, bar.getHeight() / 2f, paint);
        if (bar.isPressed()) {
            paint.setColor(0x14000000);
            canvas.drawRoundRect(rect, bar.getHeight() / 2f, bar.getHeight() / 2f, paint);
        }
    }

    private static int blend(int from, int to, float t) {
        final int a = Math.round(Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t);
        final int r = Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        final int g = Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        final int b = Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.argb(a, r, g, b);
    }

    /**
     * All-caps Android labels («ЗАПЛАТИТЬ %s», «ИТОГО») become iOS title case («Заплатить %s», «Итого»).
     * Used both for the floating button and for the total row, and whenever the total is recomputed.
     */
    public static CharSequence iosLabel(CharSequence text) {
        return enabled() ? sentenceCase(text) : text;
    }

    /** «ЗАПЛАТИТЬ 181,99 ₽» → «Заплатить 181,99 ₽»: iOS buttons are not all-caps. */
    private static CharSequence sentenceCase(CharSequence text) {
        if (text == null) {
            return null;
        }
        final String s = text.toString();
        int letters = 0;
        int upper = 0;
        int first = -1;
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (Character.isLetter(c)) {
                if (first < 0) {
                    first = i;
                }
                letters++;
                if (Character.isUpperCase(c)) {
                    upper++;
                }
            }
        }
        if (first < 0 || letters < 2 || upper != letters) {
            return text;
        }
        final StringBuilder sb = new StringBuilder(s);
        sb.setCharAt(first, Character.toUpperCase(sb.charAt(first)));
        for (int i = first + 1; i < sb.length(); i++) {
            final char c = sb.charAt(i);
            if (Character.isLetter(c)) {
                sb.setCharAt(i, Character.toLowerCase(c));
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ provider web view

    /** The page has no background of its own while it loads — Android painted it white in every theme. */
    public static int webViewBackground(Theme.ResourcesProvider rp) {
        return Theme.getColor(Theme.key_windowBackgroundWhite, rp);
    }

    /**
     * Wraps the provider {@link WebView} in a host with the iOS activity indicator on top: the page paints nothing
     * until the bank answers, and the Android screen was a plain white rectangle for those seconds.
     */
    public static View hostWebView(Context context, WebView webView, Theme.ResourcesProvider rp, boolean fullScreen) {
        if (!enabled() || webView == null) {
            return webView;
        }
        final FrameLayout host = new FrameLayout(context);
        host.setTag(TAG_WEB_HOST);
        host.setBackgroundColor(webViewBackground(rp));
        host.addView(webView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            fullScreen ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT));

        final FrameLayout loading = new FrameLayout(context);
        loading.setTag(TAG_WEB_LOADING);
        final ImageView spinner = new ImageView(context);
        final org.telegram.ui.ios.IosActivityIndicatorDrawable indicator =
            new org.telegram.ui.ios.IosActivityIndicatorDrawable(dp(28));
        indicator.setColor(Theme.isCurrentThemeDark() ? 0x8AFFFFFF : 0x8A000000);
        spinner.setImageDrawable(indicator);
        loading.addView(spinner, LayoutHelper.createFrame(28, 28, Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL));
        host.addView(loading, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            fullScreen ? ViewGroup.LayoutParams.MATCH_PARENT : dp(140)));
        return host;
    }

    public static void setWebViewLoading(WebView webView, boolean loading) {
        if (!enabled() || webView == null) {
            return;
        }
        android.view.ViewParent parent = webView.getParent();
        while (parent instanceof View) {
            final View v = ((View) parent).findViewWithTag(TAG_WEB_LOADING);
            if (v != null) {
                v.setVisibility(loading ? View.VISIBLE : View.GONE);
                return;
            }
            parent = parent.getParent();
        }
    }

    public static void prepareWebView(WebView webView, Theme.ResourcesProvider rp) {
        if (!enabled() || webView == null) {
            return;
        }
        webView.setBackgroundColor(webViewBackground(rp));
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
    }

    /**
     * Replaces the Chromium «Не удалось открыть веб-страницу» page (Android robot, plain white, no way back) with a
     * native iOS error card in the same slot, offering a retry and an external-browser escape hatch.
     */
    public static void showWebError(WebView webView, String url, Runnable onRetry, Runnable onOpenExternal,
                                    Theme.ResourcesProvider rp) {
        if (!enabled() || webView == null) {
            return;
        }
        final ViewGroup parent = webView.getParent() instanceof ViewGroup ? (ViewGroup) webView.getParent() : null;
        if (parent == null || parent.findViewWithTag(TAG_WEB_ERROR) != null) {
            return;
        }
        setWebViewLoading(webView, false);
        final Context context = webView.getContext();
        final boolean dark = Theme.isCurrentThemeDark();
        final int primary = dark ? 0xFFFFFFFF : 0xFF000000;
        final int secondary = 0xFF8E8E93;
        final int accent = Theme.getColor(Theme.key_featuredStickers_addButton, rp);
        final int onAccent = IosColors.onAccent(accent);

        final LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(32), dp(48), dp(32), dp(32));
        card.setBackgroundColor(webViewBackground(rp));
        card.setMinimumHeight(dp(360));
        card.setTag(TAG_WEB_ERROR);

        final TextView title = new TextView(context);
        title.setText(IosgramConfig.t("Не удалось открыть страницу", "Couldn't Open the Page"));
        title.setTypeface(IosFonts.semibold());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
        title.setTextColor(primary);
        title.setGravity(Gravity.CENTER);
        card.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 8));

        final TextView message = new TextView(context);
        message.setText(IosgramConfig.t(
            "Проверьте подключение к сети и попробуйте ещё раз.",
            "Check your network connection and try again."));
        message.setTypeface(IosFonts.regular());
        message.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        message.setTextColor(secondary);
        message.setGravity(Gravity.CENTER);
        message.setLineSpacing(dp(2), 1f);
        card.addView(message, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));

        if (!TextUtils.isEmpty(url)) {
            final TextView link = new TextView(context);
            link.setText(url);
            link.setTypeface(Typeface.MONOSPACE);
            link.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            link.setTextColor(secondary);
            link.setGravity(Gravity.CENTER);
            link.setSingleLine(true);
            link.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            card.addView(link, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 12, 0, 0));
        }

        final TextView retry = new TextView(context);
        retry.setText(IosgramConfig.t("Повторить", "Try Again"));
        retry.setTypeface(IosFonts.semibold());
        retry.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        retry.setTextColor(onAccent);
        retry.setGravity(Gravity.CENTER);
        retry.setBackground(pill(accent, Theme.getColor(Theme.key_listSelector, rp)));
        retry.setOnClickListener(v -> {
            parent.removeView(card);
            webView.setVisibility(View.VISIBLE);
            if (onRetry != null) {
                onRetry.run();
            } else if (!TextUtils.isEmpty(url)) {
                webView.loadUrl(url);
            } else {
                webView.reload();
            }
        });
        card.addView(retry, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, PAY_BAR_HEIGHT_DP, Gravity.CENTER_HORIZONTAL, 0, 24, 0, 8));

        if (onOpenExternal != null) {
            final TextView external = new TextView(context);
            external.setText(IosgramConfig.t("Открыть в браузере", "Open in Browser"));
            external.setTypeface(IosFonts.regular());
            external.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            external.setTextColor(accent);
            external.setGravity(Gravity.CENTER);
            external.setPadding(0, dp(6), 0, dp(6));
            external.setOnClickListener(v -> onOpenExternal.run());
            card.addView(external, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        }

        final int index = parent.indexOfChild(webView);
        webView.stopLoading();
        webView.setVisibility(View.GONE);
        final ViewGroup.LayoutParams lp = parent instanceof LinearLayout
            ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            : new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        parent.addView(card, index >= 0 ? index : parent.getChildCount(), lp);
    }

    /** Opens the provider (or the failing) URL outside the app; a no-op for an unknown URL. */
    public static void openInBrowser(Context context, String url) {
        if (context == null || TextUtils.isEmpty(url)) {
            return;
        }
        org.telegram.messenger.browser.Browser.openUrl(context, url);
    }

    private static RippleDrawable pill(int fill, int rippleColor) {
        final GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(fill);
        bg.setCornerRadius(dp(PAY_BAR_HEIGHT_DP / 2));
        final GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(PAY_BAR_HEIGHT_DP / 2));
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), bg, mask);
    }
}
