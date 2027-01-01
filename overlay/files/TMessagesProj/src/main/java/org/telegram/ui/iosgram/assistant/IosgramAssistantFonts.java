package org.telegram.ui.iosgram.assistant;

import android.net.Uri;
import android.text.TextUtils;

import org.telegram.ui.iosgram.IosgramConfig;

import java.util.HashMap;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline typography, Unicode font styling, case conversion (including lowercase / "lapslock"),
 * track-title cleanup, URL tracker stripping, and text anonymization.
 */
public final class IosgramAssistantFonts {

    private IosgramAssistantFonts() {
    }

    public static final String CASE_LOWER = "lower";
    public static final String CASE_UPPER = "upper";
    public static final String CASE_TITLE = "title";
    public static final String CASE_SENTENCE = "sentence";
    public static final String CASE_ALTERNATING = "alt";
    public static final String CASE_INVERT = "invert";

    public static final String STYLE_NORMAL = "normal";
    public static final String STYLE_ITALIC = "italic";
    public static final String STYLE_BOLD = "bold";
    public static final String STYLE_BOLD_ITALIC = "bold_italic";
    public static final String STYLE_SANS_BOLD = "sans_bold";
    public static final String STYLE_SANS_ITALIC = "sans_italic";
    public static final String STYLE_SCRIPT = "script";
    public static final String STYLE_BOLD_SCRIPT = "bold_script";
    public static final String STYLE_FRAKTUR = "fraktur";
    public static final String STYLE_BOLD_FRAKTUR = "bold_fraktur";
    public static final String STYLE_DOUBLE = "double";
    public static final String STYLE_MONO = "mono";
    public static final String STYLE_SMALLCAPS = "smallcaps";
    public static final String STYLE_FULLWIDTH = "fullwidth";
    public static final String STYLE_SPACED = "spaced";
    public static final String STYLE_BUBBLE = "bubble";
    public static final String STYLE_TINY = "tiny";
    public static final String STYLE_BRACKETS = "brackets";

    public static final String[] PICKER_STYLES = {
        STYLE_ITALIC, STYLE_SCRIPT, STYLE_BOLD_SCRIPT, STYLE_BOLD,
        STYLE_SMALLCAPS, STYLE_FRAKTUR, STYLE_MONO, STYLE_FULLWIDTH,
        STYLE_SPACED, STYLE_DOUBLE, STYLE_BUBBLE, STYLE_BRACKETS
    };

    private static final String SMALLCAPS_LOWER = "\u1D00\u0299\u1D04\u1D05\u1D07\uA730\u0262\u029C\u026A\u1D0A\u1D0B\u029F\u1D0D\u0274\u1D0F\u1D18\uA7AF\u0280\uA731\u1D1B\u1D1C\u1D20\u1D21\u0078\u028F\u1D22";
    private static final String TINY_LOWER = "\u1D43\u1D47\u1D9C\u1D48\u1D49\u1DA0\u1D4D\u02B0\u2071\u02B2\u1D4F\u02E1\u1D50\u207F\u1D52\u1D56\u0071\u02B3\u02E2\u1D57\u1D58\u1D5B\u02B7\u02E3\u02B8\u1DBB";
    private static final String TINY_DIGITS = "\u2070\u00B9\u00B2\u00B3\u2074\u2075\u2076\u2077\u2078\u2079";

    private static final HashMap<Integer, Character> REVERSE_MAP = new HashMap<>();

    static {
        final String[] all = {
            STYLE_ITALIC, STYLE_BOLD, STYLE_BOLD_ITALIC, STYLE_SANS_BOLD, STYLE_SANS_ITALIC,
            STYLE_SCRIPT, STYLE_BOLD_SCRIPT, STYLE_FRAKTUR, STYLE_BOLD_FRAKTUR, STYLE_DOUBLE,
            STYLE_MONO, STYLE_FULLWIDTH, STYLE_BUBBLE, STYLE_SMALLCAPS, STYLE_TINY
        };
        for (String st : all) {
            for (char c = 'A'; c <= 'Z'; c++) {
                final String mapped = mapChar(c, st);
                if (mapped.length() > 0) {
                    final int cp = mapped.codePointAt(0);
                    if (cp != c && !REVERSE_MAP.containsKey(cp)) REVERSE_MAP.put(cp, c);
                }
            }
            for (char c = 'a'; c <= 'z'; c++) {
                final String mapped = mapChar(c, st);
                if (mapped.length() > 0) {
                    final int cp = mapped.codePointAt(0);
                    if (cp != c && !REVERSE_MAP.containsKey(cp)) REVERSE_MAP.put(cp, c);
                }
            }
            for (char c = '0'; c <= '9'; c++) {
                final String mapped = mapChar(c, st);
                if (mapped.length() > 0) {
                    final int cp = mapped.codePointAt(0);
                    if (cp != c && !REVERSE_MAP.containsKey(cp)) REVERSE_MAP.put(cp, c);
                }
            }
        }
        REVERSE_MAP.put(0x3000, ' ');
    }

    public static String styleLabel(String style) {
        if (STYLE_ITALIC.equals(style)) return apply("Italic", STYLE_ITALIC);
        if (STYLE_BOLD.equals(style)) return apply("Bold", STYLE_BOLD);
        if (STYLE_BOLD_ITALIC.equals(style)) return apply("Bold It", STYLE_BOLD_ITALIC);
        if (STYLE_SANS_BOLD.equals(style)) return apply("Sans", STYLE_SANS_BOLD);
        if (STYLE_SANS_ITALIC.equals(style)) return apply("Sans It", STYLE_SANS_ITALIC);
        if (STYLE_SCRIPT.equals(style)) return apply("Script", STYLE_SCRIPT);
        if (STYLE_BOLD_SCRIPT.equals(style)) return apply("Brush", STYLE_BOLD_SCRIPT);
        if (STYLE_FRAKTUR.equals(style)) return apply("Gothic", STYLE_FRAKTUR);
        if (STYLE_BOLD_FRAKTUR.equals(style)) return apply("Dark", STYLE_BOLD_FRAKTUR);
        if (STYLE_DOUBLE.equals(style)) return apply("Double", STYLE_DOUBLE);
        if (STYLE_MONO.equals(style)) return apply("Mono", STYLE_MONO);
        if (STYLE_SMALLCAPS.equals(style)) return apply("small", STYLE_SMALLCAPS);
        if (STYLE_FULLWIDTH.equals(style)) return IosgramConfig.t("Широкий", "Wide");
        if (STYLE_SPACED.equals(style)) return IosgramConfig.t("Р а з р я д к а", "S p a c e d");
        if (STYLE_BUBBLE.equals(style)) return apply("Round", STYLE_BUBBLE);
        if (STYLE_TINY.equals(style)) return apply("tiny", STYLE_TINY);
        if (STYLE_BRACKETS.equals(style)) return "\u300C" + IosgramConfig.t("рамка", "frame") + "\u300D";
        return IosgramConfig.t("Обычный", "Normal");
    }

    public static String styleNameRu(String style) {
        if (STYLE_ITALIC.equals(style)) return IosgramConfig.t("курсив", "italic");
        if (STYLE_BOLD.equals(style)) return IosgramConfig.t("жирный", "bold");
        if (STYLE_BOLD_ITALIC.equals(style)) return IosgramConfig.t("жирный курсив", "bold italic");
        if (STYLE_SANS_BOLD.equals(style)) return IosgramConfig.t("гротеск", "sans bold");
        if (STYLE_SANS_ITALIC.equals(style)) return IosgramConfig.t("гротеск курсив", "sans italic");
        if (STYLE_SCRIPT.equals(style)) return IosgramConfig.t("каллиграфия", "script");
        if (STYLE_BOLD_SCRIPT.equals(style)) return IosgramConfig.t("жирная каллиграфия", "bold script");
        if (STYLE_FRAKTUR.equals(style)) return IosgramConfig.t("готика", "fraktur");
        if (STYLE_BOLD_FRAKTUR.equals(style)) return IosgramConfig.t("жирная готика", "bold fraktur");
        if (STYLE_DOUBLE.equals(style)) return IosgramConfig.t("контурный", "double-struck");
        if (STYLE_MONO.equals(style)) return IosgramConfig.t("моноширинный", "monospace");
        if (STYLE_SMALLCAPS.equals(style)) return IosgramConfig.t("капитель", "small caps");
        if (STYLE_FULLWIDTH.equals(style)) return IosgramConfig.t("широкий", "fullwidth");
        if (STYLE_SPACED.equals(style)) return IosgramConfig.t("разрядка", "spaced");
        if (STYLE_BUBBLE.equals(style)) return IosgramConfig.t("в кружочках", "bubble");
        if (STYLE_TINY.equals(style)) return IosgramConfig.t("маленький", "tiny");
        if (STYLE_BRACKETS.equals(style)) return IosgramConfig.t("эстетичная рамка", "brackets");
        return IosgramConfig.t("обычный", "normal");
    }

    public static boolean hasCyrillic(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if ((c >= '\u0400' && c <= '\u04FF') || (c >= '\u0500' && c <= '\u052F')) return true;
        }
        return false;
    }

    public static boolean hasLatin(String s) {
        if (s == null) return false;
        final String plain = normalizeStyled(s);
        for (int i = 0; i < plain.length(); i++) {
            final char c = plain.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) return true;
        }
        return false;
    }

    /** Reverts styled Unicode alphanumeric glyphs back to plain ASCII so styles can be switched cleanly. */
    public static String normalizeStyled(String input) {
        if (TextUtils.isEmpty(input)) return "";
        String s = input.trim();
        if (s.startsWith("\u300C") && s.endsWith("\u300D") && s.length() > 2) {
            s = s.substring(1, s.length() - 1).trim();
        } else if (s.startsWith("\u2727 ") && s.endsWith(" \u2727") && s.length() > 4) {
            s = s.substring(2, s.length() - 2).trim();
        }
        final StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); ) {
            final int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            final Character plain = REVERSE_MAP.get(cp);
            if (plain != null) {
                sb.append(plain.charValue());
            } else {
                sb.appendCodePoint(cp);
            }
        }
        return sb.toString();
    }

    public static String applyCase(String input, String mode) {
        final String s = normalizeStyled(input);
        if (s.isEmpty() || mode == null) return s;
        final Locale loc = new Locale("ru");
        if (CASE_LOWER.equals(mode)) {
            return s.toLowerCase(loc);
        }
        if (CASE_UPPER.equals(mode)) {
            return s.toUpperCase(loc);
        }
        if (CASE_SENTENCE.equals(mode)) {
            final String low = s.toLowerCase(loc);
            final StringBuilder sb = new StringBuilder(low.length());
            boolean cap = true;
            for (int i = 0; i < low.length(); i++) {
                final char c = low.charAt(i);
                if (cap && Character.isLetter(c)) {
                    sb.append(Character.toUpperCase(c));
                    cap = false;
                } else {
                    sb.append(c);
                    if (c == '.' || c == '!' || c == '?') cap = true;
                }
            }
            return sb.toString();
        }
        if (CASE_TITLE.equals(mode)) {
            final String low = s.toLowerCase(loc);
            final StringBuilder sb = new StringBuilder(low.length());
            boolean cap = true;
            for (int i = 0; i < low.length(); i++) {
                final char c = low.charAt(i);
                if (Character.isLetter(c)) {
                    sb.append(cap ? Character.toUpperCase(c) : c);
                    cap = false;
                } else {
                    sb.append(c);
                    cap = Character.isWhitespace(c) || c == '-' || c == '(' || c == '[' || c == '/' || c == '"';
                }
            }
            return sb.toString();
        }
        if (CASE_ALTERNATING.equals(mode)) {
            final StringBuilder sb = new StringBuilder(s.length());
            boolean up = false;
            for (int i = 0; i < s.length(); i++) {
                final char c = s.charAt(i);
                if (Character.isLetter(c)) {
                    sb.append(up ? Character.toUpperCase(c) : Character.toLowerCase(c));
                    up = !up;
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }
        if (CASE_INVERT.equals(mode)) {
            final StringBuilder sb = new StringBuilder(s.length());
            for (int i = 0; i < s.length(); i++) {
                final char c = s.charAt(i);
                if (Character.isUpperCase(c)) sb.append(Character.toLowerCase(c));
                else if (Character.isLowerCase(c)) sb.append(Character.toUpperCase(c));
                else sb.append(c);
            }
            return sb.toString();
        }
        return s;
    }

    public static String apply(String input, String style) {
        final String s = normalizeStyled(input);
        if (s.isEmpty() || style == null || STYLE_NORMAL.equals(style)) return s;
        if (STYLE_BRACKETS.equals(style)) {
            return "\u300C" + s.toLowerCase(new Locale("ru")) + "\u300D";
        }
        if (STYLE_SPACED.equals(style)) {
            final StringBuilder sb = new StringBuilder(s.length() * 2);
            final String compact = s.replaceAll("\\s+", " ").trim();
            for (int i = 0; i < compact.length(); i++) {
                final char c = compact.charAt(i);
                if (i > 0) sb.append(c == ' ' ? "  " : " ");
                if (c != ' ') sb.append(Character.toLowerCase(c));
            }
            return sb.toString().replaceAll(" {4,}", "   ");
        }
        if (STYLE_FULLWIDTH.equals(style) && hasCyrillic(s) && !hasLatin(s)) {
            // Unicode has no fullwidth Cyrillic block; use soft lowercase spacing instead
            return apply(s, STYLE_SPACED);
        }
        final StringBuilder sb = new StringBuilder(s.length() * 2);
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (STYLE_SMALLCAPS.equals(style) && isCyrillicUpper(c)) {
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(mapChar(c, style));
            }
        }
        return sb.toString();
    }

    private static boolean isCyrillicUpper(char c) {
        return (c >= '\u0410' && c <= '\u042F') || c == '\u0401';
    }

    private static String cp(int codePoint) {
        return new String(Character.toChars(codePoint));
    }

    private static String mapChar(char c, String style) {
        final boolean isUp = c >= 'A' && c <= 'Z';
        final boolean isLow = c >= 'a' && c <= 'z';
        final boolean isDig = c >= '0' && c <= '9';
        final int upIdx = c - 'A';
        final int lowIdx = c - 'a';
        final int digIdx = c - '0';

        if (STYLE_BOLD.equals(style)) {
            if (isUp) return cp(0x1D400 + upIdx);
            if (isLow) return cp(0x1D41A + lowIdx);
            if (isDig) return cp(0x1D7CE + digIdx);
        } else if (STYLE_ITALIC.equals(style)) {
            if (isUp) return cp(0x1D434 + upIdx);
            if (isLow) return c == 'h' ? "\u210E" : cp(0x1D44E + lowIdx);
        } else if (STYLE_BOLD_ITALIC.equals(style)) {
            if (isUp) return cp(0x1D468 + upIdx);
            if (isLow) return cp(0x1D482 + lowIdx);
            if (isDig) return cp(0x1D7CE + digIdx);
        } else if (STYLE_SANS_BOLD.equals(style)) {
            if (isUp) return cp(0x1D5D4 + upIdx);
            if (isLow) return cp(0x1D5EE + lowIdx);
            if (isDig) return cp(0x1D7EC + digIdx);
        } else if (STYLE_SANS_ITALIC.equals(style)) {
            if (isUp) return cp(0x1D608 + upIdx);
            if (isLow) return cp(0x1D622 + lowIdx);
        } else if (STYLE_SCRIPT.equals(style)) {
            if (isUp) {
                switch (c) {
                    case 'B': return "\u212C";
                    case 'E': return "\u2130";
                    case 'F': return "\u2131";
                    case 'H': return "\u210B";
                    case 'I': return "\u2110";
                    case 'L': return "\u2112";
                    case 'M': return "\u2133";
                    case 'R': return "\u211B";
                    default: return cp(0x1D49C + upIdx);
                }
            }
            if (isLow) {
                switch (c) {
                    case 'e': return "\u212F";
                    case 'g': return "\u210A";
                    case 'o': return "\u2134";
                    default: return cp(0x1D4B6 + lowIdx);
                }
            }
        } else if (STYLE_BOLD_SCRIPT.equals(style)) {
            if (isUp) return cp(0x1D4D0 + upIdx);
            if (isLow) return cp(0x1D4EA + lowIdx);
            if (isDig) return cp(0x1D7CE + digIdx);
        } else if (STYLE_FRAKTUR.equals(style)) {
            if (isUp) {
                switch (c) {
                    case 'C': return "\u212D";
                    case 'H': return "\u210C";
                    case 'I': return "\u2111";
                    case 'R': return "\u211C";
                    case 'Z': return "\u2128";
                    default: return cp(0x1D504 + upIdx);
                }
            }
            if (isLow) return cp(0x1D51E + lowIdx);
        } else if (STYLE_BOLD_FRAKTUR.equals(style)) {
            if (isUp) return cp(0x1D56C + upIdx);
            if (isLow) return cp(0x1D586 + lowIdx);
            if (isDig) return cp(0x1D7CE + digIdx);
        } else if (STYLE_DOUBLE.equals(style)) {
            if (isUp) {
                switch (c) {
                    case 'C': return "\u2102";
                    case 'H': return "\u210D";
                    case 'N': return "\u2115";
                    case 'P': return "\u2119";
                    case 'Q': return "\u211A";
                    case 'R': return "\u211D";
                    case 'Z': return "\u2124";
                    default: return cp(0x1D538 + upIdx);
                }
            }
            if (isLow) return cp(0x1D552 + lowIdx);
            if (isDig) return cp(0x1D7D8 + digIdx);
        } else if (STYLE_MONO.equals(style)) {
            if (isUp) return cp(0x1D670 + upIdx);
            if (isLow) return cp(0x1D68A + lowIdx);
            if (isDig) return cp(0x1D7F6 + digIdx);
        } else if (STYLE_SMALLCAPS.equals(style)) {
            if (isLow) return String.valueOf(SMALLCAPS_LOWER.charAt(lowIdx));
            if (isUp) return String.valueOf(SMALLCAPS_LOWER.charAt(upIdx));
        } else if (STYLE_TINY.equals(style)) {
            if (isLow) return String.valueOf(TINY_LOWER.charAt(lowIdx));
            if (isUp) return String.valueOf(TINY_LOWER.charAt(upIdx));
            if (isDig) return String.valueOf(TINY_DIGITS.charAt(digIdx));
        } else if (STYLE_FULLWIDTH.equals(style)) {
            if (c == ' ') return "\u3000";
            if (c >= 0x21 && c <= 0x7E) return String.valueOf((char) (c + 0xFEE0));
        } else if (STYLE_BUBBLE.equals(style)) {
            if (isUp) return String.valueOf((char) (0x24B6 + upIdx));
            if (isLow) return String.valueOf((char) (0x24D0 + lowIdx));
            if (c == '0') return "\u24EA";
            if (isDig) return String.valueOf((char) (0x2460 + digIdx - 1));
        }
        return String.valueOf(c);
    }

    public static String detectStyleFromPrompt(String lowerPrompt) {
        if (lowerPrompt == null) return null;
        // Handle corrections like "не готический, а рукописный" or "not script, use gothic":
        // strip the negated clause before checking keywords so priority order doesn't pick the rejected style.
        String p = lowerPrompt;
        final Matcher corr = Pattern.compile("(?:^|[\\s,;])(?:не+|нет+|not)(?=[\\s,;])[^,;]*?(?:,|\\s)+(?:а|но|but|instead|лучше|давай)\\s+(.+)$").matcher(p);
        if (corr.find()) {
            p = corr.group(1);
        }
        if (p.contains("жирн") && (p.contains("курсив") || p.contains("italic"))) return STYLE_BOLD_ITALIC;
        if (p.contains("жирн") && (p.contains("каллигр") || p.contains("script") || p.contains("рукопис"))) return STYLE_BOLD_SCRIPT;
        if (p.contains("жирн") && (p.contains("готи") || p.contains("fraktur"))) return STYLE_BOLD_FRAKTUR;
        if (p.contains("каллигр") || p.contains("рукопис") || p.contains("пропис") || p.contains("script") || p.contains("cursive")) return STYLE_SCRIPT;
        if (p.contains("готи") || p.contains("fraktur") || p.contains("gothic")) return STYLE_FRAKTUR;
        if (p.contains("курсив") || p.contains("наклон") || p.contains("italic")) return STYLE_ITALIC;
        if (p.contains("гротеск") || p.contains("sans")) return STYLE_SANS_BOLD;
        if (p.contains("жирн") || p.contains("bold")) return STYLE_BOLD;
        if (p.contains("контур") || p.contains("double") || p.contains("двойн")) return STYLE_DOUBLE;
        if (p.contains("моно") || p.contains("печатн") || p.contains("машинк") || p.contains("типограф")
            || p.contains("пишущ") || p.contains("кодов") || p.contains("typewriter")
            || p.contains("monospace") || p.contains("mono")) return STYLE_MONO;
        if (p.contains("капител") || p.contains("smallcaps") || p.contains("small caps")) return STYLE_SMALLCAPS;
        if (p.contains("широк") || p.contains("fullwidth") || p.contains("vapor")) return STYLE_FULLWIDTH;
        if (p.contains("разряд") || p.contains("пробел") || p.contains("spaced")) return STYLE_SPACED;
        if (p.contains("круж") || p.contains("bubble")) return STYLE_BUBBLE;
        if (p.contains("крошеч") || p.contains("мелк") || p.contains("tiny")) return STYLE_TINY;
        if (p.contains("рамк") || p.contains("скобк") || p.contains("bracket")) return STYLE_BRACKETS;
        return null;
    }

    public static String detectCaseFromPrompt(String lowerPrompt) {
        if (lowerPrompt == null) return null;
        if (lowerPrompt.contains("лапслок") || lowerPrompt.contains("капслок нет")
            || lowerPrompt.contains("маленьк") || lowerPrompt.contains("строчн")
            || lowerPrompt.contains("нижн") || lowerPrompt.contains("lowercase")
            || lowerPrompt.contains("lapslock")) {
            return CASE_LOWER;
        }
        if (lowerPrompt.contains("капс") || lowerPrompt.contains("заглавн")
            || lowerPrompt.contains("большими") || lowerPrompt.contains("верхн")
            || lowerPrompt.contains("uppercase") || lowerPrompt.contains("caps")) {
            return CASE_UPPER;
        }
        if (lowerPrompt.contains("каждое слово") || lowerPrompt.contains("title")) {
            return CASE_TITLE;
        }
        if (lowerPrompt.contains("лесенк") || lowerPrompt.contains("заборчик")) {
            return CASE_ALTERNATING;
        }
        if (lowerPrompt.contains("наоборот регистр") || lowerPrompt.contains("инверт")) {
            return CASE_INVERT;
        }
        return null;
    }

    private static final Pattern JUNK_BRACKETS = Pattern.compile(
        "(?i)\\s*[(\\[](official(\\s+(music|lyric|lyrics|audio|hd|4k|visualizer))?(\\s+video)?|lyrics?(\\s+video)?|audio(\\s+only)?|hd|hq|4k|1080p|320\\s*kbps|256\\s*kbps|128\\s*kbps|explicit|clean|visualizer|mv|m/v|full\\s+hd|remastered\\s*\\d*|mp3|flac|www\\.[^)\\]]+|t\\.me/[^)\\]]+)[)\\]]"
    );
    private static final Pattern JUNK_SITE = Pattern.compile("(?i)\\b(www\\.|https?://)\\S+|\\(([^)]*\\.(ru|com|net|org|me|cc|to))\\)|\\[([^\\]]*\\.(ru|com|net|org|me|cc|to))\\]|@\\w{3,}");

    public static String cleanTrackText(String raw) {
        if (TextUtils.isEmpty(raw)) return "";
        String s = normalizeStyled(raw);
        s = s.replaceAll("(?i)\\.(mp3|m4a|flac|ogg|opus|wav)$", "");
        s = s.replace('_', ' ');
        s = JUNK_BRACKETS.matcher(s).replaceAll("");
        s = JUNK_SITE.matcher(s).replaceAll("");
        s = s.replaceAll("\\(\\s*\\)|\\[\\s*\\]", "");
        s = s.replaceAll("\\s{2,}", " ").trim();
        s = s.replaceAll("^[-|\\s]+|[-|\\s]+$", "").trim();
        return s.isEmpty() ? raw.trim() : s;
    }

    private static final Pattern URL_PATTERN = Pattern.compile("https?://[^\\s<>\"']+");
    private static final String[] TRACKING_PARAMS = {
        "utm_", "fbclid", "gclid", "yclid", "ymclid", "ysclid", "mc_cid", "mc_eid",
        "si", "igshid", "igsh", "ref", "ref_src", "ref_url", "spm", "scm", "share_id",
        "feature", "pp", "s", "t_id", "_r", "_t", "is_from_webapp", "sender_device"
    };

    public static String extractFirstUrl(String text) {
        if (text == null) return null;
        final Matcher m = URL_PATTERN.matcher(text);
        return m.find() ? m.group() : null;
    }

    public static String cleanUrl(String rawUrl) {
        if (TextUtils.isEmpty(rawUrl)) return "";
        try {
            final Uri uri = Uri.parse(rawUrl.trim());
            final Set<String> names = uri.getQueryParameterNames();
            if (names == null || names.isEmpty()) return rawUrl.trim();
            final Uri.Builder b = uri.buildUpon().clearQuery();
            for (String n : names) {
                if (isTrackingParam(n)) continue;
                for (String val : uri.getQueryParameters(n)) {
                    b.appendQueryParameter(n, val);
                }
            }
            return b.build().toString();
        } catch (Throwable ignore) {
            return rawUrl.trim();
        }
    }

    private static boolean isTrackingParam(String name) {
        if (name == null) return false;
        final String low = name.toLowerCase(Locale.US);
        for (String p : TRACKING_PARAMS) {
            if (p.endsWith("_")) {
                if (low.startsWith(p)) return true;
            } else if (low.equals(p)) {
                return true;
            }
        }
        return false;
    }

    private static final Pattern EMAIL_RE = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern CARD_RE = Pattern.compile("\\b(?:\\d[ -]*?){13,19}\\b");
    private static final Pattern PHONE_RE = Pattern.compile("(?:\\+?\\d[\\s()-]*){10,15}");
    private static final Pattern USER_RE = Pattern.compile("@[A-Za-z0-9_]{4,32}");

    public static String anonymize(String text) {
        if (text == null) return "";
        String s = EMAIL_RE.matcher(text).replaceAll("[email]");
        s = CARD_RE.matcher(s).replaceAll("[card]");
        s = PHONE_RE.matcher(s).replaceAll("[phone]");
        s = USER_RE.matcher(s).replaceAll("[@user]");
        return s;
    }

    public static String sanitizeFilename(String name, String fallback) {
        final String s = sanitizeFilename(name);
        return (s == null || s.isEmpty() || "file".equals(s)) && fallback != null ? fallback : s;
    }

    public static String sanitizeFilename(String name) {
        if (TextUtils.isEmpty(name)) return "file";
        String s = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", "_").trim();
        // Truncate by UTF-8 bytes (<= 120 bytes) so 4-byte mathematical font symbols never exceed
        // the 255-byte filesystem component limit when combined with prefixes/timestamps/extensions.
        final byte[] utf8 = s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (utf8.length > 120) {
            final StringBuilder sb = new StringBuilder();
            int used = 0;
            int i = 0;
            while (i < s.length()) {
                final int cp = s.codePointAt(i);
                final String ch = new String(Character.toChars(cp));
                final int bytes = ch.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                if (used + bytes > 120) break;
                sb.append(ch);
                used += bytes;
                i += Character.charCount(cp);
            }
            s = sb.toString().trim();
        }
        return s.isEmpty() ? "file" : s;
    }
}
