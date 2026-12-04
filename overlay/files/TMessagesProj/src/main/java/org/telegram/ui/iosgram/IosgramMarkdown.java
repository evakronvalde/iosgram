package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * F9: a compact CommonMark / GitHub-flavoured Markdown → HTML converter for the Quick Look viewer.
 * Blocks: ATX and setext headings, paragraphs, fenced and indented code, block quotes (nested), ordered / unordered /
 * task lists (nested by indentation), GFM tables, horizontal rules, front matter. Inline: code spans, bold, italic,
 * strike, links, images, autolinks, hard breaks, backslash escapes. Raw HTML is shown as text (safe by design).
 */
public final class IosgramMarkdown {

    private IosgramMarkdown() {
    }

    public static String toHtml(String md) {
        if (md == null) return "";
        md = md.replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ");
        if (md.startsWith("\uFEFF")) md = md.substring(1);
        final String[] lines = md.split("\n", -1);
        int start = 0;
        // YAML front matter → a small code block
        final StringBuilder out = new StringBuilder(md.length() * 2);
        if (lines.length > 2 && lines[0].trim().equals("---")) {
            for (int i = 1; i < lines.length; i++) {
                if (lines[i].trim().equals("---") || lines[i].trim().equals("...")) {
                    out.append("<pre class=\"fm\"><code>");
                    for (int k = 1; k < i; k++) out.append(esc(lines[k])).append('\n');
                    out.append("</code></pre>");
                    start = i + 1;
                    break;
                }
            }
        }
        final ArrayList<String> list = new ArrayList<>();
        for (int i = start; i < lines.length; i++) list.add(lines[i]);
        blocks(list, out);
        return out.toString();
    }

    // ---- blocks ---------------------------------------------------------------------------------------------------

    private static final Pattern HEADING = Pattern.compile("^ {0,3}(#{1,6})(?:\\s+(.*?))?\\s*#*\\s*$");
    private static final Pattern FENCE = Pattern.compile("^ {0,3}(`{3,}|~{3,})\\s*([^`\\s]*).*$");
    private static final Pattern HR = Pattern.compile("^ {0,3}((\\*\\s*){3,}|(-\\s*){3,}|(_\\s*){3,})$");
    private static final Pattern UL = Pattern.compile("^( *)([-*+])\\s+(.*)$");
    private static final Pattern OL = Pattern.compile("^( *)(\\d{1,9})[.)]\\s+(.*)$");
    private static final Pattern QUOTE = Pattern.compile("^ {0,3}> ?(.*)$");
    private static final Pattern TABLE_SEP = Pattern.compile("^\\s*\\|?\\s*:?-{1,}:?\\s*(\\|\\s*:?-{1,}:?\\s*)*\\|?\\s*$");

    private static boolean blank(String s) {
        return s.trim().isEmpty();
    }

    private static void blocks(ArrayList<String> lines, StringBuilder out) {
        int i = 0;
        final int n = lines.size();
        while (i < n) {
            final String line = lines.get(i);
            if (blank(line)) {
                i++;
                continue;
            }
            Matcher m;
            // fenced code
            if ((m = FENCE.matcher(line)).matches()) {
                final String fence = m.group(1);
                final String lang = m.group(2);
                i++;
                final StringBuilder code = new StringBuilder();
                final char fc = fence.charAt(0);
                final Pattern closeFence = Pattern.compile("^ {0,3}" + Pattern.quote(fence) + Pattern.quote(String.valueOf(fc)) + "*\\s*$");
                while (i < n && !closeFence.matcher(lines.get(i)).matches()) {
                    code.append(lines.get(i)).append('\n');
                    i++;
                }
                i++;
                out.append("<pre><code").append(lang.isEmpty() ? "" : " class=\"language-" + esc(lang) + "\"").append('>')
                    .append(esc(code.toString())).append("</code></pre>\n");
                continue;
            }
            // indented code
            if (line.startsWith("    ")) {
                final StringBuilder code = new StringBuilder();
                while (i < n && (lines.get(i).startsWith("    ") || blank(lines.get(i)))) {
                    code.append(lines.get(i).length() >= 4 ? lines.get(i).substring(4) : "").append('\n');
                    i++;
                }
                out.append("<pre><code>").append(esc(code.toString().replaceAll("\\n+$", "\n"))).append("</code></pre>\n");
                continue;
            }
            if ((m = HEADING.matcher(line)).matches()) {
                final int level = m.group(1).length();
                final String text = m.group(2) == null ? "" : m.group(2);
                out.append("<h").append(level).append(" id=\"").append(slug(text)).append("\">").append(inline(text)).append("</h").append(level).append(">\n");
                i++;
                continue;
            }
            if (HR.matcher(line).matches()) {
                out.append("<hr>\n");
                i++;
                continue;
            }
            if (QUOTE.matcher(line).matches()) {
                final ArrayList<String> inner = new ArrayList<>();
                while (i < n && !blank(lines.get(i))) {
                    final Matcher q = QUOTE.matcher(lines.get(i));
                    inner.add(q.matches() ? q.group(1) : lines.get(i));
                    i++;
                }
                out.append("<blockquote>");
                blocks(inner, out);
                out.append("</blockquote>\n");
                continue;
            }
            if (UL.matcher(line).matches() || OL.matcher(line).matches()) {
                i = list(lines, i, out);
                continue;
            }
            // table: header row + separator
            if (line.contains("|") && i + 1 < n && TABLE_SEP.matcher(lines.get(i + 1)).matches()) {
                final String[] head = cells(line);
                final String[] seps = cells(lines.get(i + 1));
                final String[] align = new String[seps.length];
                for (int k = 0; k < seps.length; k++) {
                    final String s = seps[k].trim();
                    align[k] = s.startsWith(":") && s.endsWith(":") ? "center" : s.endsWith(":") ? "right" : s.startsWith(":") ? "left" : null;
                }
                out.append("<div class=\"tw\"><table><thead><tr>");
                for (int k = 0; k < head.length; k++) {
                    out.append("<th").append(alignAttr(align, k)).append('>').append(inline(head[k].trim())).append("</th>");
                }
                out.append("</tr></thead><tbody>");
                i += 2;
                while (i < n && !blank(lines.get(i)) && lines.get(i).contains("|")) {
                    final String[] row = cells(lines.get(i));
                    out.append("<tr>");
                    for (int k = 0; k < head.length; k++) {
                        out.append("<td").append(alignAttr(align, k)).append('>').append(k < row.length ? inline(row[k].trim()) : "").append("</td>");
                    }
                    out.append("</tr>");
                    i++;
                }
                out.append("</tbody></table></div>\n");
                continue;
            }
            // paragraph (with setext heading detection)
            final StringBuilder para = new StringBuilder();
            while (i < n && !blank(lines.get(i))) {
                final String l = lines.get(i);
                if (para.length() > 0) {
                    if (l.matches("^ {0,3}=+\\s*$")) {
                        out.append("<h1 id=\"").append(slug(para.toString())).append("\">").append(inline(para.toString())).append("</h1>\n");
                        para.setLength(0);
                        i++;
                        break;
                    }
                    if (l.matches("^ {0,3}-+\\s*$")) {
                        out.append("<h2 id=\"").append(slug(para.toString())).append("\">").append(inline(para.toString())).append("</h2>\n");
                        para.setLength(0);
                        i++;
                        break;
                    }
                    if (HEADING.matcher(l).matches() || FENCE.matcher(l).matches() || QUOTE.matcher(l).matches() || HR.matcher(l).matches()
                        || UL.matcher(l).matches() && !l.startsWith("    ") || OL.matcher(l).matches() && OL.matcher(l).replaceAll("$2").equals("1")) {
                        break;
                    }
                    // hard break: two trailing spaces or a backslash
                    if (para.toString().endsWith("  ") || para.toString().endsWith("\\")) {
                        if (para.toString().endsWith("\\")) para.setLength(para.length() - 1);
                        para.append("\u0000BR\u0000");
                    }
                    para.append('\n');
                }
                para.append(l.trim().isEmpty() ? "" : l.replaceAll("^ {0,3}", ""));
                i++;
            }
            if (para.length() > 0) {
                out.append("<p>").append(inline(para.toString().replaceAll(" +\u0000BR\u0000", "\u0000BR\u0000"))
                    .replace("\u0000BR\u0000", "<br>")).append("</p>\n");
            }
        }
    }

    private static String alignAttr(String[] align, int k) {
        return k < align.length && align[k] != null ? " style=\"text-align:" + align[k] + "\"" : "";
    }

    private static String[] cells(String line) {
        String s = line.trim();
        if (s.startsWith("|")) s = s.substring(1);
        if (s.endsWith("|") && !s.endsWith("\\|")) s = s.substring(0, s.length() - 1);
        final ArrayList<String> out = new ArrayList<>();
        final StringBuilder cur = new StringBuilder();
        boolean code = false;
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length() && s.charAt(i + 1) == '|') {
                cur.append('|');
                i++;
            } else if (c == '`') {
                code = !code;
                cur.append(c);
            } else if (c == '|' && !code) {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        out.add(cur.toString());
        return out.toArray(new String[0]);
    }

    private static int indentOf(String s) {
        int k = 0;
        while (k < s.length() && s.charAt(k) == ' ') k++;
        return k;
    }

    /** A list starting at {@code start}; returns the index after it. Nested lists are handled recursively. */
    private static int list(ArrayList<String> lines, int start, StringBuilder out) {
        final String first = lines.get(start);
        final boolean ordered = !UL.matcher(first).matches();
        final int baseIndent = indentOf(first);
        Matcher fm = (ordered ? OL : UL).matcher(first);
        fm.matches();
        final String startNum = ordered ? fm.group(2) : null;
        out.append(ordered ? (startNum != null && !startNum.equals("1") ? "<ol start=\"" + Integer.parseInt(startNum) + "\">" : "<ol>") : "<ul>");
        int i = start;
        final int n = lines.size();
        boolean loose = false;
        while (i < n) {
            final String line = lines.get(i);
            final Matcher m = (ordered ? OL : UL).matcher(line);
            if (!m.matches() || indentOf(line) != baseIndent) break;
            // item content: the first line + continuation lines indented deeper than the marker
            final int contentIndent = baseIndent + (m.group(2).length()) + 1;
            final ArrayList<String> item = new ArrayList<>();
            item.add(m.group(3));
            i++;
            boolean sawBlank = false;
            while (i < n) {
                final String l = lines.get(i);
                if (blank(l)) {
                    sawBlank = true;
                    item.add("");
                    i++;
                    continue;
                }
                final int ind = indentOf(l);
                if (ind > baseIndent) {
                    item.add(l.length() >= Math.min(ind, contentIndent) ? l.substring(Math.min(ind, contentIndent)) : l.trim());
                    i++;
                    if (sawBlank) loose = true;
                    sawBlank = false;
                    continue;
                }
                if (sawBlank) {
                    // a blank line followed by a sibling item → loose list; otherwise the list ends
                    final Matcher sib = (ordered ? OL : UL).matcher(l);
                    if (sib.matches() && indentOf(l) == baseIndent) loose = true;
                    break;
                }
                // lazy continuation of a paragraph
                if (!UL.matcher(l).matches() && !OL.matcher(l).matches() && !HEADING.matcher(l).matches() && !FENCE.matcher(l).matches() && !QUOTE.matcher(l).matches() && !HR.matcher(l).matches()) {
                    item.add(l.trim());
                    i++;
                    continue;
                }
                break;
            }
            while (!item.isEmpty() && blank(item.get(item.size() - 1))) item.remove(item.size() - 1);
            String head = item.isEmpty() ? "" : item.get(0);
            String task = null;
            if (head.startsWith("[ ] ") || head.startsWith("[x] ") || head.startsWith("[X] ")) {
                task = head.charAt(1) == ' ' ? "" : "checked";
                head = head.substring(4);
                item.set(0, head);
            }
            out.append(task != null ? "<li class=\"task\"><span class=\"cb" + (task.isEmpty() ? "" : " on") + "\"></span>" : "<li>");
            final boolean simple = item.size() == 1 || !containsBlock(item);
            if (simple && !loose) {
                out.append(inline(String.join("\n", item)));
            } else {
                blocks(item, out);
            }
            out.append("</li>");
        }
        out.append(ordered ? "</ol>\n" : "</ul>\n");
        return i;
    }

    private static boolean containsBlock(ArrayList<String> item) {
        for (int k = 1; k < item.size(); k++) {
            final String l = item.get(k);
            if (blank(l) || UL.matcher(l).matches() || OL.matcher(l).matches() || FENCE.matcher(l).matches() || QUOTE.matcher(l).matches() || HEADING.matcher(l).matches()) {
                return true;
            }
        }
        return false;
    }

    // ---- inline ---------------------------------------------------------------------------------------------------

    private static final Pattern IMAGE = Pattern.compile("!\\[([^\\]]*)\\]\\(\\s*<?([^)\\s>]+)>?(?:\\s+\"([^\"]*)\")?\\s*\\)");
    private static final Pattern LINK = Pattern.compile("\\[((?:[^\\[\\]]|\\[[^\\]]*\\])*)\\]\\(\\s*<?([^)\\s>]*)>?(?:\\s+\"([^\"]*)\")?\\s*\\)");
    private static final Pattern AUTOLINK = Pattern.compile("<((?:https?|ftp|mailto):[^>\\s]+)>");
    private static final Pattern BARE_URL = Pattern.compile("(?<![\"'=(\\w])((?:https?://|www\\.)[^\\s<]+[^\\s<.,:;\"')\\]!?])");

    static String inline(String text) {
        // 1) code spans and escapes are protected with placeholders
        final ArrayList<String> stash = new ArrayList<>();
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            final char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length() && "\\`*_{}[]()#+-.!|~<>\"".indexOf(text.charAt(i + 1)) >= 0) {
                stash.add(esc(String.valueOf(text.charAt(i + 1))));
                sb.append('\u0001').append(stash.size() - 1).append('\u0002');
                i++;
            } else if (c == '`') {
                int ticks = 0;
                while (i + ticks < text.length() && text.charAt(i + ticks) == '`') ticks++;
                final String fence = text.substring(i, i + ticks);
                final int end = text.indexOf(fence, i + ticks);
                if (end > 0) {
                    String code = text.substring(i + ticks, end);
                    if (code.length() > 1 && code.startsWith(" ") && code.endsWith(" ")) code = code.substring(1, code.length() - 1);
                    stash.add("<code>" + esc(code.replace('\n', ' ')) + "</code>");
                    sb.append('\u0001').append(stash.size() - 1).append('\u0002');
                    i = end + ticks - 1;
                } else {
                    sb.append(fence);
                    i += ticks - 1;
                }
            } else {
                sb.append(c);
            }
        }
        String s = sb.toString();
        // 2) links and images (32b FORK-09: block dangerous schemes like javascript:/vbscript:/data:text/html)
        s = replace(IMAGE, s, m -> stashed(stash, "<img src=\"" + safeUrlAttr(m.group(2), true) + "\" alt=\"" + escAttr(m.group(1)) + "\"" + (m.group(3) != null ? " title=\"" + escAttr(m.group(3)) + "\"" : "") + ">"));
        s = replace(LINK, s, m -> stashed(stash, "<a href=\"" + safeUrlAttr(m.group(2), false) + "\"" + (m.group(3) != null ? " title=\"" + escAttr(m.group(3)) + "\"" : "") + ">")
            + m.group(1) + stashed(stash, "</a>"));
        s = replace(AUTOLINK, s, m -> stashed(stash, "<a href=\"" + safeUrlAttr(m.group(1), false) + "\">" + esc(m.group(1).replaceFirst("^mailto:", "")) + "</a>"));
        s = replace(BARE_URL, s, m -> {
            final String url = m.group(1);
            return stashed(stash, "<a href=\"" + escAttr(url.startsWith("www.") ? "https://" + url : url) + "\">" + esc(url) + "</a>");
        });
        // 3) escape the rest, then emphasis
        s = esc(s);
        s = s.replaceAll("(\\*\\*\\*|___)(?=\\S)(.+?)(?<=\\S)\\1", "<strong><em>$2</em></strong>");
        s = s.replaceAll("(\\*\\*|__)(?=\\S)(.+?)(?<=\\S)\\1", "<strong>$2</strong>");
        s = s.replaceAll("(?<![\\w*])\\*(?=[^\\s*])(.+?)(?<=[^\\s*])\\*(?![\\w*])", "<em>$1</em>");
        s = s.replaceAll("(?<![\\w_])_(?=[^\\s_])(.+?)(?<=[^\\s_])_(?![\\w_])", "<em>$1</em>");
        s = s.replaceAll("~~(?=\\S)(.+?)(?<=\\S)~~", "<del>$1</del>");
        s = s.replaceAll("==(?=\\S)(.+?)(?<=\\S)==", "<mark>$1</mark>");
        // 4) restore
        final StringBuilder r = new StringBuilder(s.length() + 32);
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (c == '\u0001') {
                final int end = s.indexOf('\u0002', i);
                if (end > i) {
                    try {
                        r.append(stash.get(Integer.parseInt(s.substring(i + 1, end))));
                        i = end;
                        continue;
                    } catch (Exception ignore) {
                    }
                }
            }
            r.append(c);
        }
        // nested placeholders (link text containing code)
        String result = r.toString();
        for (int guard = 0; guard < 3 && result.indexOf('\u0001') >= 0; guard++) {
            final StringBuilder again = new StringBuilder();
            for (int i = 0; i < result.length(); i++) {
                final char c = result.charAt(i);
                final int end = c == '\u0001' ? result.indexOf('\u0002', i) : -1;
                if (end > i) {
                    try {
                        again.append(stash.get(Integer.parseInt(result.substring(i + 1, end))));
                        i = end;
                        continue;
                    } catch (Exception ignore) {
                    }
                }
                again.append(c);
            }
            result = again.toString();
        }
        return result;
    }

    private interface Rep {
        String run(Matcher m);
    }

    private static String replace(Pattern p, String s, Rep rep) {
        final Matcher m = p.matcher(s);
        final StringBuilder sb = new StringBuilder();
        int last = 0;
        while (m.find()) {
            sb.append(s, last, m.start());
            sb.append(rep.run(m));
            last = m.end();
        }
        sb.append(s.substring(last));
        return sb.toString();
    }

    private static String stashed(ArrayList<String> stash, String html) {
        stash.add(html);
        return "\u0001" + (stash.size() - 1) + "\u0002";
    }

    static String slug(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}\\s-]", "").trim().replaceAll("\\s+", "-");
    }

    static String esc(String s) {
        if (s == null) return "";
        final StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            switch (c) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                default: b.append(c);
            }
        }
        return b.toString();
    }

    static String safeUrlAttr(String url, boolean allowImageData) {
        if (url == null) return "#";
        final String low = url.trim().toLowerCase(java.util.Locale.ROOT);
        if (low.startsWith("javascript:") || low.startsWith("vbscript:") || low.startsWith("file:")) return "#";
        if (low.startsWith("data:") && !(allowImageData && (low.startsWith("data:image/png") || low.startsWith("data:image/jpeg") || low.startsWith("data:image/gif") || low.startsWith("data:image/webp")))) return "#";
        return escAttr(url);
    }

    static String escAttr(String s) {
        return esc(s).replace("\"", "&quot;");
    }
}
