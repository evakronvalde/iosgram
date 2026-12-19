package org.telegram.ui.iosgram.assistant;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.net.Uri;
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
import android.text.style.UnderlineSpan;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramMarkdown;
import org.telegram.ui.iosgram.IosgramSheet;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Markdown renderer for native chat bubbles, Markdown-to-Telegram {@link TLRPC.MessageEntity}
 * converter (preserving bold, italic, underline, strike, spoiler, code, pre, links, and
 * blockquotes), dot-separator sanitizer, and strictly sandboxed static HTML viewer sheet.
 */
public final class IosgramAssistantMarkdown {

    private IosgramAssistantMarkdown() {
    }

    private static final Pattern INLINE = Pattern.compile(
        "`([^`\\n]+)`|\\*\\*(.+?)\\*\\*|__(.+?)__|~~(.+?)~~|\\|\\|(.+?)\\|\\||\\*([^\\*\\n]+?)\\*|\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)"
    );

    public static final class TelegramParsed {
        public final String text;
        public final ArrayList<TLRPC.MessageEntity> entities;

        public TelegramParsed(String text, ArrayList<TLRPC.MessageEntity> entities) {
            this.text = text == null ? "" : text;
            this.entities = entities == null ? new ArrayList<>() : entities;
        }
    }

    /** Strips middle-dot and bullet glyphs from AI output to match iOSgram typography rules. */
    public static String sanitizeDots(String raw) {
        if (TextUtils.isEmpty(raw)) return "";
        return raw.replace(" \u00B7 ", ", ")
            .replace("\u00B7", ",")
            .replace("\n\u2022 ", "\n- ")
            .replace("\u2022 ", "- ")
            .replace("\u2022", "-");
    }

    /** Converts Markdown into plain text plus native Telegram UTF-16 {@link TLRPC.MessageEntity} list. */
    public static TelegramParsed toTelegramEntities(String raw) {
        final StringBuilder out = new StringBuilder();
        final ArrayList<TLRPC.MessageEntity> entities = new ArrayList<>();
        if (TextUtils.isEmpty(raw)) return new TelegramParsed("", entities);
        final String[] lines = raw.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        boolean inCode = false;
        String codeLang = "";
        int codeStart = -1;

        int i = 0;
        while (i < lines.length) {
            final String line = lines[i];
            final String trimmed = line.trim();
            if (trimmed.startsWith("```")) {
                if (!inCode) {
                    inCode = true;
                    codeLang = trimmed.length() > 3 ? trimmed.substring(3).trim() : "";
                    if (out.length() > 0) out.append('\n');
                    codeStart = out.length();
                } else {
                    inCode = false;
                    final int codeEnd = out.length();
                    if (codeEnd > codeStart && codeStart >= 0) {
                        final TLRPC.TL_messageEntityPre pre = new TLRPC.TL_messageEntityPre();
                        pre.offset = codeStart;
                        pre.length = codeEnd - codeStart;
                        pre.language = codeLang;
                        entities.add(pre);
                    }
                    codeStart = -1;
                    codeLang = "";
                }
                i++;
                continue;
            }
            if (inCode) {
                if (out.length() > codeStart) out.append('\n');
                out.append(line);
                i++;
                continue;
            }
            // Group consecutive blockquote lines (">> " -> collapsed blockquote)
            if (line.startsWith(">> ") || line.startsWith("> ")) {
                final boolean collapsed = line.startsWith(">> ");
                if (out.length() > 0) out.append('\n');
                final int qStart = out.length();
                while (i < lines.length && (lines[i].startsWith(">> ") || lines[i].startsWith("> "))) {
                    if (out.length() > qStart) out.append('\n');
                    final String body = lines[i].startsWith(">> ") ? lines[i].substring(3) : lines[i].substring(2);
                    appendInlineEntities(out, entities, body);
                    i++;
                }
                final int qEnd = out.length();
                if (qEnd > qStart) {
                    final TLRPC.TL_messageEntityBlockquote bq = new TLRPC.TL_messageEntityBlockquote();
                    bq.offset = qStart;
                    bq.length = qEnd - qStart;
                    if (collapsed) {
                        bq.collapsed = true;
                        bq.flags |= org.telegram.tgnet.TLObject.FLAG_0;
                    }
                    entities.add(bq);
                }
                continue;
            }
            if (out.length() > 0) out.append('\n');
            String body = line;
            boolean heading = false;
            if (body.startsWith("### ")) {
                body = body.substring(4);
                heading = true;
            } else if (body.startsWith("## ")) {
                body = body.substring(3);
                heading = true;
            } else if (body.startsWith("# ")) {
                body = body.substring(2);
                heading = true;
            } else if (body.startsWith("- ") || body.startsWith("* ")) {
                body = "\u2013 " + body.substring(2);
            }
            final int lineStart = out.length();
            appendInlineEntities(out, entities, body);
            final int lineEnd = out.length();
            if (heading && lineEnd > lineStart) {
                final TLRPC.TL_messageEntityBold bold = new TLRPC.TL_messageEntityBold();
                bold.offset = lineStart;
                bold.length = lineEnd - lineStart;
                entities.add(bold);
            }
            i++;
        }
        if (inCode && codeStart >= 0 && out.length() > codeStart) {
            final TLRPC.TL_messageEntityPre pre = new TLRPC.TL_messageEntityPre();
            pre.offset = codeStart;
            pre.length = out.length() - codeStart;
            pre.language = codeLang;
            entities.add(pre);
        }
        return new TelegramParsed(out.toString(), entities);
    }

    private static void appendInlineEntities(StringBuilder out, ArrayList<TLRPC.MessageEntity> entities, String text) {
        final Matcher m = INLINE.matcher(text);
        int last = 0;
        while (m.find()) {
            if (m.start() > last) out.append(text, last, m.start());
            final int st = out.length();
            TLRPC.MessageEntity ent = null;
            if (m.group(1) != null) {
                out.append(m.group(1));
                ent = new TLRPC.TL_messageEntityCode();
            } else if (m.group(2) != null) {
                out.append(m.group(2));
                ent = new TLRPC.TL_messageEntityBold();
            } else if (m.group(3) != null) {
                out.append(m.group(3));
                ent = new TLRPC.TL_messageEntityUnderline();
            } else if (m.group(4) != null) {
                out.append(m.group(4));
                ent = new TLRPC.TL_messageEntityStrike();
            } else if (m.group(5) != null) {
                out.append(m.group(5));
                ent = new TLRPC.TL_messageEntitySpoiler();
            } else if (m.group(6) != null) {
                out.append(m.group(6));
                ent = new TLRPC.TL_messageEntityItalic();
            } else if (m.group(7) != null && m.group(8) != null) {
                out.append(m.group(7));
                final TLRPC.TL_messageEntityTextUrl u = new TLRPC.TL_messageEntityTextUrl();
                u.url = m.group(8);
                ent = u;
            }
            final int len = out.length() - st;
            if (ent != null && len > 0) {
                ent.offset = st;
                ent.length = len;
                entities.add(ent);
            }
            last = m.end();
        }
        if (last < text.length()) out.append(text, last, text.length());
    }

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
            } else if (body.startsWith(">> ")) {
                body = body.substring(3);
                quote = true;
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
            if (m.start() > last) out.append(text.substring(last, m.start()));
            final int st = out.length();
            if (m.group(1) != null) {
                out.append(m.group(1));
                final int en = out.length();
                out.setSpan(new TypefaceSpan("monospace"), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new RelativeSizeSpan(0.89f), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new BackgroundColorSpan(codeBgColor), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (m.group(2) != null) {
                out.append(m.group(2));
                out.setSpan(new StyleSpan(Typeface.BOLD), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (m.group(3) != null) {
                out.append(m.group(3));
                out.setSpan(new UnderlineSpan(), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (m.group(4) != null) {
                out.append(m.group(4));
                out.setSpan(new StrikethroughSpan(), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (m.group(5) != null) {
                out.append(m.group(5));
                out.setSpan(new BackgroundColorSpan(codeBgColor), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new StyleSpan(Typeface.ITALIC), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (m.group(6) != null) {
                out.append(m.group(6));
                out.setSpan(new StyleSpan(Typeface.ITALIC), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (m.group(7) != null && m.group(8) != null) {
                final String label = m.group(7);
                final String url = m.group(8);
                out.append(label);
                out.setSpan(new URLSpan(url) {
                    @Override
                    public void onClick(android.view.View widget) {
                        openExternalUrlConfirmed(widget.getContext(), label, url);
                    }
                }, st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new ForegroundColorSpan(accentColor), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            last = m.end();
        }
        if (last < text.length()) out.append(text.substring(last));
    }

    public static String markdownToFullHtml(String md) {
        return IosgramMarkdown.toHtml(md == null ? "" : md);
    }

    /** Opens a strictly sandboxed WebView inside an iOS form sheet for rich static HTML/tables. */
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
                    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                        final String u = request != null && request.getUrl() != null ? request.getUrl().toString() : "";
                        if (!u.startsWith("https://assistant.iosgram.local/") && !u.startsWith("data:")) {
                            return new WebResourceResponse("text/plain", "utf-8", 403, "Blocked", null,
                                new ByteArrayInputStream(new byte[0]));
                        }
                        return null;
                    }

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                        if (request != null && request.getUrl() != null) {
                            final String u = request.getUrl().toString();
                            if (u.startsWith("https://") || u.startsWith("http://")) {
                                openExternalUrlConfirmed(context, "", u);
                            }
                        }
                        return true;
                    }
                });
                wv.loadDataWithBaseURL("https://assistant.iosgram.local/", doc, "text/html", StandardCharsets.UTF_8.name(), null);
                final int h = Math.max(dp(260), Math.min(dp(560), (int) (AndroidUtilities.displaySize.y * 0.62f)));
                content.addView(wv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, (int) (h / AndroidUtilities.density), 0, 0, 0, 8));
                setOnDismissListener(d -> {
                    try {
                        wv.stopLoading();
                        wv.removeAllViews();
                        wv.destroy();
                    } catch (Throwable ignore) {
                    }
                });
            }
        };
        sheet.show();
    }

    static void openExternalUrlConfirmed(Context context, String label, String url) {
        if (context == null || TextUtils.isEmpty(url)) return;
        final String trimmed = url.trim();
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) return;
        String host = trimmed;
        try {
            final Uri uri = Uri.parse(trimmed);
            if (uri != null && !TextUtils.isEmpty(uri.getHost())) {
                host = uri.getHost();
            }
        } catch (Throwable ignore) {
        }
        final String cleanLabel = label == null ? "" : label.trim().toLowerCase(java.util.Locale.US);
        final String cleanHost = host.toLowerCase(java.util.Locale.US);
        // When the link text exactly matches the destination host (or full URL), open directly;
        // otherwise confirm so spoofed labels like "[google.com](https://evil.example)" are caught.
        if (!cleanLabel.isEmpty() && (cleanLabel.equals(cleanHost) || cleanLabel.equals(trimmed.toLowerCase(java.util.Locale.US)))) {
            Browser.openUrl(context, trimmed);
            return;
        }
        try {
            new AlertDialog.Builder(context)
                .setTitle(IosgramConfig.t("Открыть ссылку?", "Open link?"))
                .setMessage(IosgramConfig.t("Домен: ", "Host: ") + host + "\n\n" + trimmed)
                .setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null)
                .setPositiveButton(IosgramConfig.t("Открыть", "Open"), (d, w) -> Browser.openUrl(context, trimmed))
                .show();
        } catch (Throwable ignore) {
            Browser.openUrl(context, trimmed);
        }
    }
}
