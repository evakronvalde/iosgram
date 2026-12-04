package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jni_zero.JniPtrImplBase$;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramMarkdown {
    private static final Pattern AUTOLINK = null;
    private static final Pattern BARE_URL = null;
    private static final Pattern FENCE = null;
    private static final Pattern HEADING = null;
    private static final Pattern HR = null;
    private static final Pattern IMAGE = null;
    private static final Pattern LINK = null;
    private static final Pattern OL = null;
    private static final Pattern QUOTE = null;
    private static final Pattern TABLE_SEP = null;
    private static final Pattern UL = null;

    private interface Rep {
        String run(Matcher r1);
    }

    private IosgramMarkdown() {
    }

    public static String toHtml(String r8) {
        if (r8 != null) goto L5;
        return "";
    L5:
        String r9 = r8.replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ");
        if (r9.startsWith("\ufeff") == false) goto L8;
        r9 = r9.substring(1);
    L8:
        String[] r0 = r9.split("\n", -1);
        StringBuilder r1 = new StringBuilder(r9.length() << 1);
        int r5 = 0;
        if (r0.length > 2) goto L11;
    L24:
        ArrayList r10 = new ArrayList();
    L26:
        if (r5 >= r0.length) goto L28;
        r10.add(r0[r5]);
        r5 = r5 + 1;
        goto L26
    L28:
        blocks(r10, r1);
        return r1.toString();
    L11:
        if (r0[0].trim().equals("---") == false) goto L24;
        int r11 = 1;
    L14:
        if (r11 >= r0.length) goto L24;
        if (r0[r11].trim().equals("---") == true) goto L20;
        if (r0[r11].trim().equals("...") == true) goto L20;
        r11 = r11 + 1;
    L20:
        r1.append("<pre class=\"fm\"><code>");
        int r4 = 1;
    L21:
        if (r4 >= r11) goto L23;
        r1.append(esc(r0[r4]));
        r1.append('\n');
        r4 = r4 + 1;
        goto L21
    L23:
        r1.append("</code></pre>");
        r5 = r11 + 1;
        goto L24
    }

    static {
        HEADING = Pattern.compile("^ {0,3}(#{1,6})(?:\\s+(.*?))?\\s*#*\\s*$");
        FENCE = Pattern.compile("^ {0,3}(`{3,}|~{3,})\\s*([^`\\s]*).*$");
        HR = Pattern.compile("^ {0,3}((\\*\\s*){3,}|(-\\s*){3,}|(_\\s*){3,})$");
        UL = Pattern.compile("^( *)([-*+])\\s+(.*)$");
        OL = Pattern.compile("^( *)(\\d{1,9})[.)]\\s+(.*)$");
        QUOTE = Pattern.compile("^ {0,3}> ?(.*)$");
        TABLE_SEP = Pattern.compile("^\\s*\\|?\\s*:?-{1,}:?\\s*(\\|\\s*:?-{1,}:?\\s*)*\\|?\\s*$");
        IMAGE = Pattern.compile("!\\[([^\\]]*)\\]\\(\\s*<?([^)\\s>]+)>?(?:\\s+\"([^\"]*)\")?\\s*\\)");
        LINK = Pattern.compile("\\[((?:[^\\[\\]]|\\[[^\\]]*\\])*)\\]\\(\\s*<?([^)\\s>]*)>?(?:\\s+\"([^\"]*)\")?\\s*\\)");
        AUTOLINK = Pattern.compile("<((?:https?|ftp|mailto):[^>\\s]+)>");
        BARE_URL = Pattern.compile("(?<![\"'=(\\w])((?:https?://|www\\.)[^\\s<]+[^\\s<.,:;\"')\\]!?])");
    }

    private static boolean blank(String r0) {
        return r0.trim().isEmpty();
    }

    private static void blocks(ArrayList<String> r18, StringBuilder r19) {
        int r2 = r18.size();
        int r4 = 0;
    L3:
        if (r4 >= r2) goto L148;
        String r5 = r18.get(r4);
        if (blank(r5) == true) goto L6;
        Matcher r6 = FENCE.matcher(r5);
        String r13 = "";
        if (r6.matches() == false) goto L19;
        String r7 = r6.group(1);
        String r8 = r6.group(2);
        int r9 = r4 + 1;
        StringBuilder r10 = new StringBuilder();
        Pattern r11 = Pattern.compile("^ {0,3}" + Pattern.quote(r7) + Pattern.quote(String.valueOf(r7.charAt(0))) + "*\\s*$");
    L10:
        if (r9 >= r2) goto L14;
        if (r11.matcher(r18.get(r9)).matches() == true) goto L14;
        r10.append(r18.get(r9));
        r10.append('\n');
        r9 = r9 + 1;
    L14:
        r4 = r9 + 1;
        r19.append("<pre><code");
        if (r8.isEmpty() == true) goto L17;
        r13 = " class=\"language-" + esc(r8) + "\"";
    L17:
        r19.append(r13);
        r19.append('>');
        r19.append(esc(r10.toString()));
        r19.append("</code></pre>\n");
        goto L3
    L19:
        if (r5.startsWith("    ") == false) goto L32;
        StringBuilder r12 = new StringBuilder();
    L21:
        if (r4 >= r2) goto L31;
        if (r18.get(r4).startsWith("    ") == true) goto L27;
        if (blank(r18.get(r4)) == false) goto L31;
    L27:
        if (r18.get(r4).length() < 4) goto L29;
        String r14 = r18.get(r4).substring(4);
    L30:
        r12.append(r14);
        r12.append('\n');
        r4 = r4 + 1;
        goto L21
    L29:
        r14 = "";
    L31:
        r19.append("<pre><code>");
        r19.append(esc(r12.toString().replaceAll("\\n+$", "\n")));
        r19.append("</code></pre>\n");
        goto L3
    L32:
        Matcher r15 = HEADING.matcher(r5);
        if (r15.matches() == true) goto L34;
        if (HR.matcher(r5).matches() == true) goto L40;
        if (QUOTE.matcher(r5).matches() == true) goto L43;
        if (UL.matcher(r5).matches() == true) goto L147;
        if (OL.matcher(r5).matches() == true) goto L147;
        if (r5.contains("|") == false) goto L100;
        int r16 = r4 + 1;
        if (r16 >= r2) goto L100;
        if (TABLE_SEP.matcher(r18.get(r16)).matches() == false) goto L100;
        String[] r17 = cells(r5);
        String[] r20 = cells(r18.get(r16));
        String[] r21 = new String[r20.length];
        int r22 = 0;
    L65:
        if (r22 >= r20.length) goto L79;
        String r110 = r20[r22].trim();
        if (r110.startsWith(":") == false) goto L72;
        if (r110.endsWith(":") == false) goto L72;
        String r111 = "center";
    L78:
        r21[r22] = r111;
        r22 = r22 + 1;
    L72:
        if (r110.endsWith(":") == false) goto L75;
        r111 = "right";
        goto L78
    L75:
        if (r110.startsWith(":") == false) goto L77;
        r111 = "left";
        goto L78
    L77:
        r111 = null;
        goto L78
    L79:
        r19.append("<div class=\"tw\"><table><thead><tr>");
        int r23 = 0;
    L81:
        if (r23 >= r17.length) goto L83;
        r19.append("<th");
        r19.append(alignAttr(r21, r23));
        r19.append('>');
        r19.append(inline(r17[r23].trim()));
        r19.append("</th>");
        r23 = r23 + 1;
        goto L81
    L83:
        r19.append("</tr></thead><tbody>");
        r4 = r4 + 2;
    L84:
        if (r4 >= r2) goto L98;
        if (blank(r18.get(r4)) == true) goto L98;
        if (r18.get(r4).contains("|") == false) goto L98;
        String[] r24 = cells(r18.get(r4));
        r19.append("<tr>");
        int r25 = 0;
    L91:
        if (r25 >= r17.length) goto L97;
        r19.append("<td");
        r19.append(alignAttr(r21, r25));
        r19.append('>');
        if (r25 >= r24.length) goto L95;
        String r112 = inline(r24[r25].trim());
    L96:
        r19.append(r112);
        r19.append("</td>");
        r25 = r25 + 1;
        goto L91
    L95:
        r112 = "";
        goto L96
    L97:
        r19.append("</tr>");
        r4 = r4 + 1;
    L98:
        r19.append("</tbody></table></div>\n");
    L100:
        StringBuilder r26 = new StringBuilder();
    L102:
        if (r4 >= r2) goto L145;
        if (blank(r18.get(r4)) == true) goto L145;
        String r27 = r18.get(r4);
        if (r26.length() <= 0) goto L140;
        if (r27.matches("^ {0,3}=+\\s*$") == true) goto L109;
        if (r27.matches("^ {0,3}-+\\s*$") == true) goto L113;
        if (HEADING.matcher(r27).matches() == true) goto L145;
        if (FENCE.matcher(r27).matches() == true) goto L145;
        if (QUOTE.matcher(r27).matches() == true) goto L145;
        if (HR.matcher(r27).matches() == true) goto L145;
        if (UL.matcher(r27).matches() == true) goto L125;
    L126:
        Pattern r113 = OL;
        if (r113.matcher(r27).matches() == false) goto L131;
        if (r113.matcher(r27).replaceAll("$2").equals("1") == true) goto L145;
    L131:
        if (r26.toString().endsWith("  ") == true) goto L135;
        if (r26.toString().endsWith("\\") == true) goto L135;
    L138:
        r26.append('\n');
    L135:
        if (r26.toString().endsWith("\\") == false) goto L137;
        r26.setLength(r26.length() - 1);
    L137:
        r26.append("\u0000BR\u0000");
        goto L138
    L125:
        if (r27.startsWith("    ") == false) goto L145;
    L113:
        r19.append("<h2 id=\"");
        r19.append(slug(r26.toString()));
        r19.append("\">");
        r19.append(inline(r26.toString()));
        r19.append("</h2>\n");
        r26.setLength(0);
    L110:
        r4 = r4 + 1;
        goto L145
    L109:
        r19.append("<h1 id=\"");
        r19.append(slug(r26.toString()));
        r19.append("\">");
        r19.append(inline(r26.toString()));
        r19.append("</h1>\n");
        r26.setLength(0);
    L140:
        if (r27.trim().isEmpty() == false) goto L142;
        String r28 = "";
    L143:
        r26.append(r28);
        r4 = r4 + 1;
        goto L102
    L142:
        r28 = r27.replaceAll("^ {0,3}", "");
    L145:
        if (r26.length() <= 0) goto L3;
        r19.append("<p>");
        r19.append(inline(r26.toString().replaceAll(" +\u0000BR\u0000", "\u0000BR\u0000")).replace("\u0000BR\u0000", "<br>"));
        r19.append("</p>\n");
    L147:
        r4 = list(r18, r4, r19);
        goto L3
    L43:
        ArrayList r29 = new ArrayList();
    L44:
        if (r4 >= r2) goto L52;
        if (blank(r18.get(r4)) == true) goto L52;
        Matcher r30 = QUOTE.matcher(r18.get(r4));
        if (r30.matches() == false) goto L50;
        String r31 = r30.group(1);
    L51:
        r29.add(r31);
        r4 = r4 + 1;
        goto L44
    L50:
        r31 = r18.get(r4);
    L52:
        r19.append("<blockquote>");
        blocks(r29, r19);
        r19.append("</blockquote>\n");
        goto L3
    L40:
        r19.append("<hr>\n");
        goto L6
    L34:
        int r32 = r15.group(1).length();
        if (r15.group(2) == null) goto L37;
        r13 = r15.group(2);
    L37:
        r19.append("<h");
        r19.append(r32);
        r19.append(" id=\"");
        r19.append(slug(r13));
        r19.append("\">");
        r19.append(inline(r13));
        r19.append("</h");
        r19.append(r32);
        r19.append(">\n");
    L6:
        r4 = r4 + 1;
        goto L3
    }

    private static String alignAttr(String[] r2, int r3) {
        if (r3 < r2.length) goto L5;
        return "";
    L5:
        if (r2[r3] != null) goto L7;
        return "";
    L7:
        return " style=\"text-align:" + r2[r3] + "\"";
    }

    private static String[] cells(String r10) {
        String r11 = r10.trim();
        if (r11.startsWith("|") == false) goto L6;
        r11 = r11.substring(1);
    L6:
        if (r11.endsWith("|") == true) goto L8;
    L10:
        ArrayList r0 = new ArrayList();
        StringBuilder r3 = new StringBuilder();
        int r4 = 0;
        boolean r5 = false;
    L12:
        if (r4 >= r11.length()) goto L28;
        char r6 = r11.charAt(r4);
        if (r6 != '\\') goto L21;
        int r7 = r4 + 1;
        if (r7 >= r11.length()) goto L21;
        if (r11.charAt(r7) != '|') goto L21;
        r3.append('|');
        r4 = r7;
    L27:
        r4 = r4 + 1;
    L21:
        if (r6 != '`') goto L23;
        r5 = !r5;
        r3.append(r6);
        goto L27
    L23:
        if (r6 != '|') goto L26;
        if (r5 == true) goto L26;
        r0.add(r3.toString());
        r3.setLength(0);
    L26:
        r3.append(r6);
        goto L27
    L28:
        r0.add(r3.toString());
        return (String[]) r0.toArray(new String[0]);
    L8:
        if (r11.endsWith("\\|") == true) goto L10;
        r11 = r11.substring(0, r11.length() - 1);
        goto L10
    }

    private static int indentOf(String r3) {
        int r0 = 0;
    L4:
        if (r0 >= r3.length()) goto L8;
        if (r3.charAt(r0) != ' ') goto L8;
        r0 = r0 + 1;
    L8:
        return r0;
    }

    private static int list(ArrayList<String> r17, int r18, StringBuilder r19) {
        String r2 = r17.get(r18);
        Pattern r3 = UL;
        boolean r4 = r3.matcher(r2).matches();
        int r5 = indentOf(r2);
        if (r4 == true) goto L5;
        r3 = OL;
    L5:
        Matcher r6 = r3.matcher(r2);
        r6.matches();
        int r7 = 2;
        if (r4 == true) goto L8;
        String r8 = r6.group(2);
    L9:
        if (r4 == true) goto L15;
        if (r8 != null) goto L12;
    L14:
        String r9 = "<ol>";
    L16:
        r19.append(r9);
        int r10 = r17.size();
        int r11 = r18;
        boolean r12 = false;
    L17:
        if (r11 >= r10) goto L99;
        String r13 = r17.get(r11);
        if (r4 == true) goto L21;
        Pattern r14 = OL;
    L22:
        Matcher r15 = r14.matcher(r13);
        if (r15.matches() == false) goto L99;
        if (indentOf(r13) != r5) goto L99;
        int r16 = (r15.group(r7).length() + r5) + 1;
        ArrayList r110 = new ArrayList();
        r110.add(r15.group(3));
        r11 = r11 + 1;
    L27:
        boolean r111 = false;
    L28:
        String r112 = "";
        if (r11 >= r10) goto L65;
        String r113 = r17.get(r11);
        if (blank(r113) == true) goto L32;
        int r20 = indentOf(r113);
        if (r20 > r5) goto L36;
        if (r111 == true) goto L43;
        if (UL.matcher(r113).matches() == true) goto L65;
        if (OL.matcher(r113).matches() == true) goto L65;
        if (HEADING.matcher(r113).matches() == true) goto L65;
        if (FENCE.matcher(r113).matches() == true) goto L65;
        if (QUOTE.matcher(r113).matches() == true) goto L65;
        if (HR.matcher(r113).matches() == true) goto L65;
        r110.add(r113.trim());
        r11 = r11 + 1;
        goto L28
    L43:
        if (r4 == true) goto L45;
        Pattern r21 = OL;
    L47:
        if (r21.matcher(r113).matches() == false) goto L65;
        if (indentOf(r113) != r5) goto L65;
        r12 = true;
        goto L65
    L45:
        r21 = UL;
        goto L47
    L36:
        if (r113.length() < Math.min(r20, r16)) goto L38;
        String r22 = r113.substring(Math.min(r20, r16));
    L39:
        r110.add(r22);
        r11 = r11 + 1;
        if (r111 == false) goto L27;
        r12 = true;
        goto L27
    L38:
        r22 = r113.trim();
        goto L39
    L32:
        r110.add("");
        r11 = r11 + 1;
        r111 = true;
    L65:
        if (r110.isEmpty() == true) goto L70;
        if (blank((String) r110.get(r110.size() - 1)) == false) goto L70;
        r110.remove(r110.size() - 1);
    L70:
        if (r110.isEmpty() == false) goto L72;
        String r23 = "";
    L74:
        if (r23.startsWith("[ ] ") == true) goto L81;
        if (r23.startsWith("[x] ") == true) goto L81;
        if (r23.startsWith("[X] ") == true) goto L81;
        String r24 = null;
    L85:
        if (r24 == null) goto L90;
        StringBuilder r25 = new StringBuilder("<li class=\"task\"><span class=\"cb");
        if (r24.isEmpty() == true) goto L89;
        r112 = " on";
    L89:
        r25.append(r112);
        r25.append("\"></span>");
        String r26 = r25.toString();
    L91:
        r19.append(r26);
        if (r110.size() != 1) goto L94;
    L95:
        if (r12 == true) goto L97;
        r19.append(inline(JniPtrImplBase$.ExternalSyntheticBackport0.m("\n", r110)));
    L98:
        r19.append("</li>");
        r7 = 2;
    L97:
        blocks(r110, r19);
        goto L98
    L94:
        if (containsBlock(r110) == true) goto L97;
    L90:
        r26 = "<li>";
    L81:
        if (r23.charAt(1) != ' ') goto L83;
        r24 = "";
    L84:
        r110.set(0, r23.substring(4));
        goto L85
    L83:
        r24 = "checked";
        goto L84
    L72:
        r23 = (String) r110.get(0);
        goto L74
    L21:
        r14 = UL;
    L99:
        if (r4 == true) goto L101;
        String r0 = "</ol>\n";
    L102:
        r19.append(r0);
        return r11;
    L101:
        r0 = "</ul>\n";
        goto L102
    L12:
        if (r8.equals("1") == true) goto L14;
        r9 = "<ol start=\"" + Integer.parseInt(r8) + "\">";
        goto L16
    L15:
        r9 = "<ul>";
        goto L16
    L8:
        r8 = null;
        goto L9
    }

    private static boolean containsBlock(ArrayList<String> r4) {
        int r1 = 1;
    L4:
        if (r1 >= r4.size()) goto L19;
        String r2 = r4.get(r1);
        if (blank(r2) == true) goto L18;
        if (UL.matcher(r2).matches() == true) goto L18;
        if (OL.matcher(r2).matches() == true) goto L18;
        if (FENCE.matcher(r2).matches() == true) goto L18;
        if (QUOTE.matcher(r2).matches() == true) goto L18;
        if (HEADING.matcher(r2).matches() == true) goto L18;
        r1 = r1 + 1;
    L18:
        return true;
    L19:
        return false;
    }

    static String inline(String r11) {
        final ArrayList r0 = new ArrayList();
        StringBuilder r1 = new StringBuilder();
        int r3 = 0;
    L4:
        if (r3 >= r11.length()) goto L33;
        char r4 = r11.charAt(r3);
        if (r4 != '\\') goto L13;
        int r8 = r3 + 1;
        if (r8 >= r11.length()) goto L13;
        if ("\\`*_{}[]()#+-.!|~<>\"".indexOf(r11.charAt(r8)) < 0) goto L13;
        r0.add(esc(String.valueOf(r11.charAt(r8))));
        r1.append(1);
        r1.append(r0.size() - 1);
        r1.append(2);
        r3 = r8;
    L32:
        r3 = r3 + 1;
    L13:
        if (r4 != '`') goto L31;
        int r5 = 0;
    L15:
        int r9 = r3 + r5;
        if (r9 >= r11.length()) goto L20;
        if (r11.charAt(r9) != '`') goto L20;
        r5 = r5 + 1;
    L20:
        String r10 = r11.substring(r3, r9);
        int r12 = r11.indexOf(r10, r9);
        if (r12 <= 0) goto L30;
        String r6 = r11.substring(r9, r12);
        if (r6.length() > 1) goto L25;
    L29:
        r0.add("<code>" + esc(r6.replace('\n', ' ')) + "</code>");
        r1.append(1);
        r1.append(r0.size() - 1);
        r1.append(2);
        r3 = (r12 + r5) - 1;
        goto L32
    L25:
        if (r6.startsWith(" ") == false) goto L29;
        if (r6.endsWith(" ") == false) goto L29;
        r6 = r6.substring(1, r6.length() - 1);
        goto L29
    L30:
        r1.append(r10);
        r3 = r3 + (r5 - 1);
        goto L32
    L31:
        r1.append(r4);
        goto L32
    L33:
        String r13 = esc(replace(BARE_URL, replace(AUTOLINK, replace(LINK, replace(IMAGE, r1.toString(), new IosgramMarkdown$$ExternalSyntheticLambda0(r0)), new IosgramMarkdown$$ExternalSyntheticLambda1(r0)), new IosgramMarkdown$$ExternalSyntheticLambda2(r0)), new IosgramMarkdown$$ExternalSyntheticLambda3(r0))).replaceAll("(\\*\\*\\*|___)(?=\\S)(.+?)(?<=\\S)\\1", "<strong><em>$2</em></strong>").replaceAll("(\\*\\*|__)(?=\\S)(.+?)(?<=\\S)\\1", "<strong>$2</strong>").replaceAll("(?<![\\w*])\\*(?=[^\\s*])(.+?)(?<=[^\\s*])\\*(?![\\w*])", "<em>$1</em>").replaceAll("(?<![\\w_])_(?=[^\\s_])(.+?)(?<=[^\\s_])_(?![\\w_])", "<em>$1</em>").replaceAll("~~(?=\\S)(.+?)(?<=\\S)~~", "<del>$1</del>").replaceAll("==(?=\\S)(.+?)(?<=\\S)==", "<mark>$1</mark>");
        StringBuilder r2 = new StringBuilder(r13.length() + 32);
        int r7 = 0;
    L35:
        if (r7 >= r13.length()) goto L45;
        char r14 = r13.charAt(r7);
        if (r14 != 1) goto L43;
        int r15 = r13.indexOf(2, r7);
        if (r15 <= r7) goto L43;
        r2.append((String) r0.get(Integer.parseInt(r13.substring(r7 + 1, r15))));     // Catch: Exception -> L65
        r7 = r15;
    L44:
        r7 = r7 + 1;
    L43:
        r2.append(r14);
        goto L44
    L45:
        String r16 = r2.toString();
        int r17 = 0;
    L47:
        if (r17 >= 3) goto L64;
        if (r16.indexOf(1) < 0) goto L64;
        StringBuilder r18 = new StringBuilder();
        int r19 = 0;
    L52:
        if (r19 >= r16.length()) goto L63;
        char r20 = r16.charAt(r19);
        if (r20 != 1) goto L56;
        int r21 = r16.indexOf(2, r19);
    L57:
        if (r21 > r19) goto L67;
    L61:
        r18.append(r20);
    L62:
        r19 = r19 + 1;
        goto L52
    L67:
        r18.append((String) r0.get(Integer.parseInt(r16.substring(r19 + 1, r21))));     // Catch: Exception -> L66
        r19 = r21;
        goto L62
    L56:
        r21 = -1;
        goto L57
    L63:
        r16 = r18.toString();
        r17 = r17 + 1;
    L64:
        return r16;
    }

    static /* synthetic */ String lambda$inline$0(ArrayList r5, Matcher r6) {
        StringBuilder r0 = new StringBuilder("<img src=\"");
        r0.append(safeUrlAttr(r6.group(2), true));
        r0.append("\" alt=\"");
        r0.append(escAttr(r6.group(1)));
        r0.append("\"");
        if (r6.group(3) == null) goto L5;
        String r7 = " title=\"" + escAttr(r6.group(3)) + "\"";
    L6:
        r0.append(r7);
        r0.append(">");
        return stashed(r5, r0.toString());
    L5:
        r7 = "";
        goto L6
    }

    static /* synthetic */ String lambda$inline$1(ArrayList r6, Matcher r7) {
        StringBuilder r0 = new StringBuilder();
        StringBuilder r1 = new StringBuilder("<a href=\"");
        r1.append(safeUrlAttr(r7.group(2), false));
        r1.append("\"");
        if (r7.group(3) == null) goto L5;
        String r2 = " title=\"" + escAttr(r7.group(3)) + "\"";
    L6:
        r1.append(r2);
        r1.append(">");
        r0.append(stashed(r6, r1.toString()));
        r0.append(r7.group(1));
        r0.append(stashed(r6, "</a>"));
        return r0.toString();
    L5:
        r2 = "";
        goto L6
    }

    static /* synthetic */ String lambda$inline$2(ArrayList r4, Matcher r5) {
        return stashed(r4, "<a href=\"" + safeUrlAttr(r5.group(1), false) + "\">" + esc(r5.group(1).replaceFirst("^mailto:", "")) + "</a>");
    }

    static /* synthetic */ String lambda$inline$3(ArrayList r3, Matcher r4) {
        String r5 = r4.group(1);
        StringBuilder r0 = new StringBuilder("<a href=\"");
        if (r5.startsWith("www.") == false) goto L5;
        String r1 = "https://" + r5;
    L6:
        r0.append(escAttr(r1));
        r0.append("\">");
        r0.append(esc(r5));
        r0.append("</a>");
        return stashed(r3, r0.toString());
    L5:
        r1 = r5;
        goto L6
    }

    private static String replace(Pattern r3, String r4, Rep r5) {
        Matcher r6 = r3.matcher(r4);
        StringBuilder r0 = new StringBuilder();
        int r1 = 0;
    L4:
        if (r6.find() == false) goto L6;
        r0.append(r4, r1, r6.start());
        r0.append(r5.run(r6));
        r1 = r6.end();
        goto L4
    L6:
        r0.append(r4.substring(r1));
        return r0.toString();
    }

    private static String stashed(ArrayList<String> r1, String r2) {
        r1.add(r2);
        StringBuilder r3 = new StringBuilder("\u0001");
        r3.append(r1.size() - 1);
        r3.append("\u0002");
        return r3.toString();
    }

    static String slug(String r2) {
        return r2.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}\\s-]", "").trim().replaceAll("\\s+", "-");
    }

    static String esc(String r4) {
        if (r4 != null) goto L5;
        return "";
    L5:
        StringBuilder r0 = new StringBuilder(r4.length() + 16);
        int r1 = 0;
    L7:
        if (r1 >= r4.length()) goto L20;
        char r2 = r4.charAt(r1);
        if (r2 != '&') goto L11;
        r0.append("&amp;");
    L18:
        r1 = r1 + 1;
        goto L7
    L11:
        if (r2 != '<') goto L13;
        r0.append("&lt;");
        goto L18
    L13:
        if (r2 == '>') goto L15;
        r0.append(r2);
        goto L18
    L15:
        r0.append("&gt;");
        goto L18
    L20:
        return r0.toString();
    }

    static String safeUrlAttr(String r3, boolean r4) {
        if (r3 != null) goto L5;
        return "#";
    L5:
        String r1 = r3.trim().toLowerCase(Locale.ROOT);
        if (r1.startsWith("javascript:") == false) goto L8;
    L25:
        return "#";
    L8:
        if (r1.startsWith("vbscript:") == true) goto L25;
        if (r1.startsWith("file:") == true) goto L25;
        if (r1.startsWith("data:") == false) goto L24;
        if (r4 == true) goto L15;
    L22:
        return "#";
    L15:
        if (r1.startsWith("data:image/png") == true) goto L24;
        if (r1.startsWith("data:image/jpeg") == true) goto L24;
        if (r1.startsWith("data:image/gif") == true) goto L24;
        if (r1.startsWith("data:image/webp") == false) goto L22;
    L24:
        return escAttr(r3);
    }

    static String escAttr(String r2) {
        return esc(r2).replace("\"", "&quot;");
    }
}
