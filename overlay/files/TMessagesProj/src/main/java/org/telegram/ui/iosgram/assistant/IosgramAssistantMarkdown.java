package org.telegram.ui.iosgram.assistant;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.URLSpan;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.iosgram.IosgramMarkdown;
import org.telegram.ui.iosgram.IosgramSheet;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight Markdown-to-Spannable renderer for native chat bubbles (no WebView overhead while
 * scrolling) plus a strictly sandboxed HTML widget sheet (JS disabled, no network, no file access).
 */
public final class IosgramAssistantMarkdown {

    private IosgramAssistantMarkdown() {
    }

    private static final Pattern INLINE = Pattern.compile(
        "`([^`\\n]+)`|\\*\\*(.+?)\\*\\*|__(.+?)__|~~(.+?)~~|\\*([^\\*\\n]+?)\\*|\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)"
    );

    public static SpannableStringBuilder render(String raw, int textColor, int accentColor, int codeBgColor) {
        final SpannableStringBuilder out = new SpannableStringBuilder();
        if (TextUtils.isEmpty(raw)) return out;
        final String[] lines = raw.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        boolean inCode = false;
        for (int i = 0; i < lines.length; i++) {
            final String line = lines[i];
            if (line.trim().startsWith("```")) {
                inCode = !inCode;
                continue;
            }
            if (out.length() > 0) out.append('\n');
            if (inCode) {
                final int st = out.length();
                out.append(line.isEmpty() ? " " : line);
                final int en = out.length();
                out.setSpan(new TypefaceSpan("monospace"), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new RelativeSizeSpan(0.88f), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new BackgroundColorSpan(codeBgColor), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }
            String body = line;
            boolean heading = false;
            boolean quote = false;
            if (body.startsWith("### ")) {
                body = body.substring(4);
                heading = true;
            } else if (body.startsWith("## ")) {
                body = body.substring(3);
                heading = true;
            } else if (body.startsWith("# ")) {
                body = body.substring(2);
                heading = true;
            } else if (body.startsWith("> ")) {
                body = body.substring(2);
                quote = true;
            } else if (body.startsWith("- ") || body.startsWith("* ")) {
                body = "\u2013 " + body.substring(2);
            }
            final int lineStart = out.length();
            if (quote) {
                out.append("| ");
                out.setSpan(new ForegroundColorSpan(accentColor), lineStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new StyleSpan(Typeface.BOLD), lineStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            appendInline(out, body, accentColor, codeBgColor);
            final int lineEnd = out.length();
            if (heading && lineEnd > lineStart) {
                out.setSpan(new StyleSpan(Typeface.BOLD), lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new RelativeSizeSpan(1.08f), lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return out;
    }

    private static void appendInline(SpannableStringBuilder out, String text, int accentColor, int codeBgColor) {
        final Matcher m = INLINE.matcher(text);
        int last = 0;
        while (m.find()) {
            if (m.start() > last) {
                out.append(text.substring(last, m.start()));
            }
            final int st = out.length();
            if (m.group(1) != null) {
                out.append(m.group(1));
                final int en = out.length();
                out.setSpan(new TypefaceSpan("monospace"), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new RelativeSizeSpan(0.89f), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new BackgroundColorSpan(codeBgColor), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (m.group(2) != null || m.group(3) != null) {
                final String inner = m.group(2) != null ? m.group(2) : m.group(3);
                out.append(inner);
                out.setSpan(new StyleSpan(Typeface.BOLD), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (m.group(4) != null) {
                out.append(m.group(4));
                out.setSpan(new StrikethroughSpan(), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (m.group(5) != null) {
                out.append(m.group(5));
                out.setSpan(new StyleSpan(Typeface.ITALIC), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (m.group(6) != null && m.group(7) != null) {
                final String label = m.group(6);
                final String url = m.group(7);
                out.append(label);
                out.setSpan(new URLSpan(url) {
                    @Override
                    public void onClick(android.view.View widget) {
                        Browser.openUrl(widget.getContext(), url);
                    }
                }, st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new ForegroundColorSpan(accentColor), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            last = m.end();
        }
        if (last < text.length()) {
            out.append(text.substring(last));
        }
    }

    public static String markdownToFullHtml(String md) {
        return IosgramMarkdown.toHtml(md == null ? "" : md);
    }

    /** Opens a strictly sandboxed WebView inside an iOS form sheet for rich HTML widgets/tables. */
    public static void showHtmlSheet(Context context, String title, String innerHtml) {
        if (context == null) return;
        final boolean dark = Theme.isCurrentThemeDark();
        final String bg = dark ? "#1C1C1E" : "#F2F2F7";
        final String card = dark ? "#2C2C2E" : "#FFFFFF";
        final String fg = dark ? "#FFFFFF" : "#111114";
        final String accent = String.format(Locale.US, "#%06X", IosColors.accent() & 0xFFFFFF);
        final String doc = "<!doctype html><html><head><meta charset='utf-8'>"
            + "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1'>"
            + "<style>"
            + ":root{--bg:" + bg + ";--card:" + card + ";--fg:" + fg + ";--accent:" + accent + ";}"
            + "body{margin:0;padding:8px 16px 24px;background:var(--bg);color:var(--fg);"
            + "font-family:-apple-system,system-ui,sans-serif;font-size:15px;line-height:1.48;}"
            + "h1,h2,h3{margin:14px 0 8px;font-weight:700;}"
            + "a{color:var(--accent);text-decoration:none;}"
            + "pre{background:var(--card);padding:12px;border-radius:12px;overflow-x:auto;font-size:13px;}"
            + "code{background:var(--card);padding:2px 5px;border-radius:6px;font-size:13px;}"
            + "table{width:100%;border-collapse:collapse;background:var(--card);border-radius:12px;overflow:hidden;margin:10px 0;}"
            + "th,td{padding:9px 10px;text-align:left;border-bottom:1px solid rgba(128,128,128,.2);font-size:13px;}"
            + "th{font-weight:600;opacity:.85;}"
            + "blockquote{margin:10px 0;padding:8px 12px;border-left:3px solid var(--accent);background:var(--card);border-radius:0 10px 10px 0;}"
            + "</style></head><body>" + (innerHtml == null ? "" : innerHtml) + "</body></html>";

        final IosgramSheet sheet = new IosgramSheet(context, title == null ? "" : title) {
            {
                final WebView wv = new WebView(context);
                wv.setBackgroundColor(dark ? 0xFF1C1C1E : 0xFFF2F2F7);
                final WebSettings ws = wv.getSettings();
                ws.setJavaScriptEnabled(false);
                ws.setAllowFileAccess(false);
                ws.setAllowContentAccess(false);
                ws.setBlockNetworkLoads(true);
                ws.setBlockNetworkImage(true);
                ws.setBuiltInZoomControls(false);
                ws.setDisplayZoomControls(false);
                wv.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                        if (request != null && request.getUrl() != null) {
                            final String u = request.getUrl().toString();
                            if (u.startsWith("https://") || u.startsWith("http://")) {
                                Browser.openUrl(context, u);
                            }
                        }
                        return true;
                    }
                });
                wv.loadDataWithBaseURL("https://assistant.iosgram.local/", doc, "text/html", "UTF-8", null);
                final int h = Math.max(dp(260), Math.min(dp(560), (int) (AndroidUtilities.displaySize.y * 0.62f)));
                content.addView(wv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, (int) (h / AndroidUtilities.density), 0, 0, 0, 8));
            }
        };
        sheet.show();
    }
}
