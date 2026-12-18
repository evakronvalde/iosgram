package org.telegram.ui.iosgram.assistant;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure-Java prompt assembly, bracket/string-aware {@code [[TOOL:...]]} marker parser, streaming
 * fence balancer, and strict date-validation helpers (zero Android framework imports so it runs
 * directly under plain JDK 17 in CI verification tests).
 */
public final class IosgramAssistantPromptTools {

    private static final String MARKER_PREFIX = "[[TOOL:";
    private static final Pattern FAKE_MEDIA_PAT = Pattern.compile(
        "(?im)^\\s*\\[(?:Audio|Image|File|Video|Voice|Sticker|Аудио|Файл|Фото|Видео):[^\\]\\n]*]\\s*$"
    );

    private IosgramAssistantPromptTools() {
    }

    public static final class ParsedToolReply {
        public final String cleanText;
        public final List<String[]> tags;

        public ParsedToolReply(String cleanText, List<String[]> tags) {
            this.cleanText = cleanText == null ? "" : cleanText;
            this.tags = tags;
        }
    }

    /**
     * Extracts {@code [[TOOL:NAME]]} and {@code [[TOOL:NAME:arg]]} markers outside triple-backtick
     * code fences while properly tracking nested {@code [...]} brackets and quoted JSON strings so
     * {@code ]]} inside JSON payloads does not truncate the marker prematurely.
     */
    public static ParsedToolReply extractToolTags(String raw) {
        final ArrayList<String[]> tags = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return new ParsedToolReply("", tags);
        }
        final StringBuilder out = new StringBuilder(raw.length());
        final int n = raw.length();
        boolean inFence = false;
        int i = 0;
        while (i < n) {
            if (raw.startsWith("```", i)) {
                inFence = !inFence;
                out.append("```");
                i += 3;
                continue;
            }
            if (!inFence) {
                int start = i;
                boolean wrappedBacktick = false;
                if (raw.charAt(i) == '`' && raw.startsWith(MARKER_PREFIX, i + 1)) {
                    wrappedBacktick = true;
                    start = i + 1;
                }
                if (raw.startsWith(MARKER_PREFIX, start)) {
                    final int nameStart = start + MARKER_PREFIX.length();
                    int nameEnd = nameStart;
                    while (nameEnd < n) {
                        final char ch = raw.charAt(nameEnd);
                        if ((ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9') || ch == '_') {
                            nameEnd++;
                        } else {
                            break;
                        }
                    }
                    if (nameEnd > nameStart && nameEnd < n) {
                        final String name = raw.substring(nameStart, nameEnd);
                        if (raw.startsWith("]]", nameEnd)) {
                            tags.add(new String[]{name, ""});
                            int after = nameEnd + 2;
                            if (wrappedBacktick && after < n && raw.charAt(after) == '`') after++;
                            i = after;
                            continue;
                        }
                        if (raw.charAt(nameEnd) == ':') {
                            final int closeIdx = findMarkerClose(raw, nameEnd + 1);
                            if (closeIdx >= 0) {
                                final String arg = raw.substring(nameEnd + 1, closeIdx).trim();
                                tags.add(new String[]{name, arg});
                                int after = closeIdx + 2;
                                if (wrappedBacktick && after < n && raw.charAt(after) == '`') after++;
                                i = after;
                                continue;
                            }
                        }
                    }
                }
            }
            out.append(raw.charAt(i));
            i++;
        }
        final String clean = FAKE_MEDIA_PAT.matcher(out.toString()).replaceAll("")
            .replaceAll("(?<!`)``(?!`)", "")
            .replace(" .", ".")
            .replaceAll("\\n{3,}", "\n\n")
            .trim();
        return new ParsedToolReply(clean, tags);
    }

    /** Finds the closing {@code ]]} matching {@code [[TOOL:}, respecting nested brackets and JSON strings. */
    private static int findMarkerClose(String s, int from) {
        final int n = s.length();
        int bracketDepth = 0;
        int braceDepth = 0;
        boolean inQuote = false;
        boolean escaped = false;
        for (int i = from; i < n; i++) {
            final char c = s.charAt(i);
            if (inQuote) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inQuote = false;
                }
                continue;
            }
            if (c == '"' && (braceDepth > 0 || bracketDepth > 0)) {
                inQuote = true;
            } else if (c == '{') {
                braceDepth++;
            } else if (c == '}') {
                if (braceDepth > 0) braceDepth--;
            } else if (c == '[') {
                bracketDepth++;
            } else if (c == ']') {
                if (bracketDepth > 0) {
                    bracketDepth--;
                } else if (braceDepth == 0 && i + 1 < n && s.charAt(i + 1) == ']') {
                    return i;
                }
            } else if (c == '\n' && braceDepth == 0 && bracketDepth == 0) {
                // Unclosed single-line marker (not a multi-line JSON block): stop scanning.
                return -1;
            }
        }
        return -1;
    }

    /**
     * Strips complete and in-progress {@code [[TOOL:...]]} markers (outside code fences) for live
     * streaming display, and temporarily closes an unclosed triple-backtick code fence so Markdown
     * rendering does not flicker mid-stream.
     */
    public static String formatStreamingPreview(String partial) {
        if (partial == null || partial.isEmpty()) return "";
        String out = extractToolTags(partial).cleanText;
        final int open = out.lastIndexOf(MARKER_PREFIX);
        if (open >= 0 && !isInsideCodeFence(out, open)) {
            out = out.substring(0, open).trim();
        }
        if (countCodeFences(out) % 2 == 1) {
            out = out + "\n```";
        }
        return out;
    }

    public static boolean isInsideCodeFence(String text, int index) {
        if (text == null || index <= 0) return false;
        int count = 0;
        int pos = 0;
        final int lim = Math.min(index, text.length());
        while (pos >= 0 && pos < lim) {
            final int next = text.indexOf("```", pos);
            if (next < 0 || next >= lim) break;
            count++;
            pos = next + 3;
        }
        return (count & 1) == 1;
    }

    public static int countCodeFences(String text) {
        if (text == null || text.isEmpty()) return 0;
        int count = 0;
        int pos = 0;
        while (pos >= 0 && pos < text.length()) {
            final int next = text.indexOf("```", pos);
            if (next < 0) break;
            count++;
            pos = next + 3;
        }
        return count;
    }

    /**
     * Builds the optional knowledge-base and tool-marker tail of the system prompt tailored to the
     * user's prompt so simple conversational turns save prompt tokens (and avoid Groq TPM limits),
     * while domain requests always receive the exact schemas they need.
     */
    public static String buildScopedToolsSection(String userPrompt, boolean hasRecentMedia, String compactKnowledgeBase) {
        final String low = userPrompt == null ? "" : userPrompt.toLowerCase(Locale.ROOT);
        final boolean includeAll = low.isEmpty() || low.length() >= 180;

        final boolean needSettings = includeAll || low.contains("настрой") || low.contains("включ") || low.contains("выключ")
            || low.contains("где ") || low.contains("как ") || low.contains("setting") || low.contains("ключ")
            || low.contains("key") || low.contains("api") || low.contains("wrapped") || low.contains("итог")
            || low.contains("краш") || low.contains("crash") || low.contains("ошибк") || low.contains("iosgram")
            || low.contains("призрак") || low.contains("удален") || low.contains("удалён") || low.contains("экспорт")
            || low.contains("баннер") || low.contains("стикер") || low.contains("vosk") || low.contains("голос")
            || low.contains("пост") || low.contains("канал") || low.contains("истор") || low.contains("меню");

        final boolean needProxy = includeAll || low.contains("прокси") || low.contains("proxy") || low.contains("warp")
            || low.contains("варп") || low.contains("byedpi") || low.contains("dpi") || low.contains("тспу")
            || low.contains("awg") || low.contains("ws-proxy") || low.contains("wsproxy") || low.contains("mtu")
            || low.contains("лог") || low.contains("log") || low.contains("worker") || low.contains("vpn")
            || low.contains("не груз") || low.contains("не работ");

        final boolean needMedia = includeAll || hasRecentMedia || low.contains("трек") || low.contains("песн")
            || low.contains("музык") || low.contains("аудио") || low.contains("шрифт") || low.contains("тег")
            || low.contains("обложк") || low.contains("track") || low.contains("song") || low.contains("music")
            || low.contains("font") || low.contains("mono") || low.contains("готик") || low.contains("типограф")
            || low.contains("регистр") || low.contains("капс") || low.contains("маленьк") || low.contains("файл")
            || low.contains("file") || low.contains("сохран") || low.contains("отправ") || low.contains("скин")
            || low.contains("конфиг") || low.contains("скрипт") || low.contains("код") || low.contains("пост")
            || low.contains("черновик") || low.contains("а где") || low.equals("?") || low.equals("??");

        final boolean needTheme = includeAll || low.contains("тем") || low.contains("theme") || low.contains("attheme")
            || low.contains("amoled") || low.contains("цвет") || low.contains("палитр");

        final boolean needWidget = includeAll || low.contains("виджет") || low.contains("widget") || low.contains("html");

        final boolean needLang = includeAll || low.contains("язык") || low.contains("локализ") || low.contains("перевед")
            || low.contains("переимен") || low.contains("lang") || low.contains("строк") || low.contains("интерфейс");

        final boolean needUrl = includeAll || low.contains("http://") || low.contains("https://") || low.contains("t.me/")
            || low.contains("youtu") || low.contains("сайт") || low.contains("ссылк") || low.contains("скача")
            || low.contains("загруз") || low.contains("download") || low.contains("провер") || low.contains("анализ")
            || low.contains("фишинг") || low.contains("url") || low.contains("видео") || low.contains("тикток")
            || low.contains("tiktok") || low.contains("instagram") || low.contains("vk.com");

        final StringBuilder sb = new StringBuilder();
        if ((needSettings || needProxy || needWidget || needTheme) && compactKnowledgeBase != null && !compactKnowledgeBase.isEmpty()) {
            sb.append("Knowledge base:\n").append(compactKnowledgeBase).append("\n\n");
        }
        sb.append("Optional tool markers (append at the VERY END of your reply on its own line ONLY when genuinely helpful; at most 2 markers):\n");
        if (needSettings) {
            sb.append("- [[TOOL:OPEN_SETTINGS:<setting_id>]] (known IDs: screen_features, screen_appearance, screen_material, screen_privacy, screen_ghost, screen_wsproxy, screen_byedpi, screen_music, screen_wrapped, screen_wrapped_ai, screen_diag, screen_chat_menu, voice_speech, lapslok, adblock, keep_deleted, edit_history, hide_stories, news_feed)\n");
            sb.append("- [[TOOL:FIND_SETTING:<query>]]\n");
            sb.append("- [[TOOL:OPEN_AI_SETTINGS]] | [[TOOL:OPEN_KEYS]] | [[TOOL:OPEN_WRAPPED]] | [[TOOL:OPEN_CRASH]] | [[TOOL:OPEN_POST]]\n");
        }
        if (needProxy) {
            sb.append("- [[TOOL:ANALYZE_PROXY]] | [[TOOL:RETUNE_WARP]] | [[TOOL:SEND_PROXY_LOG]]\n");
            sb.append("- [[TOOL:APPLY_PROXY:<compact_json>]] to propose a one-tap proxy preset card (keys: label, mode [auto|warp|warp_first|cf_first|cf_only|worker_first|worker_only|direct_with_fallback], obf [auto|awg31_stun|awg31_sip|awg31_dns|awg31_dtls|awg31_quic|awg20|junk_only], mtu [1280|1200|1160|1120|1024], worker_transport [chunk_relay|legacy_websocket], worker_use_byedpi [bool], cf_no_tls [bool], byedpi_preset [preset id], byedpi_mode [0..4]).\n");
        }
        if (needMedia) {
            sb.append("- [[TOOL:CREATE_FILE:<filename.ext>]] paired with a single fenced ```...``` block (or [[TOOL:CREATE_FILE:{\"name\":\"file.txt\",\"content\":\"...\"}]]) to save and send a real file into this chat.\n");
            sb.append("- [[TOOL:FIND_TRACK:<query>]] to search My Music and import/download the track (optional JSON: {\"q\":\"artist title\",\"font\":\"mono\",\"case\":\"lower\"}).\n");
            sb.append("- [[TOOL:EDIT_LAST_TRACK:<compact_json>]] to rewrite ID3 tags of the last downloaded audio track and send the edited audio file right back (keys: title, artist, album, font [fraktur|bold_fraktur|script|bold_script|bold|italic|bold_italic|mono|smallcaps|fullwidth|double|normal], case [lower|upper|title|sentence]). IMPORTANT font mapping: \"типографический\" / \"печатная машинка\" / \"моно\" / \"моноширинный\" / \"typewriter\" -> ALWAYS use `mono` (NEVER `fraktur` or `script`!). Use `fraktur` ONLY for gothic/готический, `script` ONLY for cursive/рукописный/каллиграфия.\n");
            sb.append("- [[TOOL:SEND_LAST_FILE]] | [[TOOL:SEND_AS_DRAFT]]\n");
        }
        if (needTheme) {
            sb.append("- [[TOOL:CREATE_THEME:<compact_json>]] (keys: name, base[\"dark\"|\"light\"], monochrome, amoled, bg, surface, chatBg, chatBg2, accent, bubbleOut, bubbleOut2, bubbleIn, textPrimary, textSecondary, danger, success, optional overrides map of #RRGGBB/#AARRGGBB).\n");
        }
        if (needWidget) {
            sb.append("- [[TOOL:CREATE_WIDGET]] followed by a single ```html ... ``` fenced block containing a valid self-contained Telegram Bot API 10.4 HTML widget (<=32KB raw, <=4KB zlib level 9, no NUL byte, inline style/script only, no vh/dvh units, no fetch/XHR/WebSocket, no external URLs, no <input>/<select>/<textarea>/<iframe>/<video>, <=16 filtered/blurred/semi-transparent elements, use official CSS variables --tg-theme-bg-color, --tg-theme-secondary-bg-color, --tg-theme-text-color, --tg-theme-hint-color, --tg-theme-button-color, --tg-theme-button-text-color).\n");
        }
        if (needLang) {
            sb.append("- [[TOOL:EDIT_LANG:<compact_json>]] to propose UI localization edits (always shown to the user with a preview + Apply/Cancel button). Map keys directly {\"Online\":\"Here\"} or bulk replace {\"__find\":\"old\",\"__replace\":\"new\",\"__ignoreCase\":true}. Preserve printf placeholders (%s, %d, %1$s, un1) and HTML tags verbatim.\n");
        }
        if (needUrl) {
            sb.append("- [[TOOL:CHECK_URL:<url>]] (safety/phishing check) | [[TOOL:FETCH_URL:<url>]] (safe read-only text/meta preview) | [[TOOL:DOWNLOAD_URL:<url>]] | [[TOOL:DOWNLOAD_AUDIO:<url>]] (local video/audio/t.me downloader; NEVER echo the link or say \"Готово!\" without emitting the marker!).\n");
        }
        if (!needSettings && !needProxy && !needMedia && !needTheme && !needWidget && !needLang && !needUrl) {
            sb.append("- None needed for ordinary conversation; reply directly without tool markers.\n");
        }
        return sb.toString();
    }

    /** Strict non-lenient Gregorian date check (rejects Feb 30, month 13, day 0, etc.). */
    public static boolean isValidCalendarDate(int year, int monthZeroBased, int day) {
        if (year < 1970 || year > 2200 || monthZeroBased < 0 || monthZeroBased > 11 || day < 1 || day > 31) {
            return false;
        }
        try {
            final Calendar check = Calendar.getInstance();
            check.setLenient(false);
            check.set(year, monthZeroBased, day, 12, 0, 0);
            check.getTimeInMillis();
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    /** Computes positive day offset (1..7) from {@code todayDow} to the next {@code targetDow}. */
    public static int daysUntilNextWeekday(int todayDow, int targetDow) {
        int diff = targetDow - todayDow;
        if (diff <= 0) diff += 7;
        return diff;
    }

    /** Masks API keys, bot tokens, and query-string {@code key=} values before logging or display. */
    public static String redactSecrets(String s) {
        if (s == null || s.isEmpty()) return "";
        String out = s;
        out = out.replaceAll("([?&]key=)[^&\\s\"')]+", "$1***");
        out = out.replaceAll("(?<!\\d)\\d{6,}:[A-Za-z0-9_-]{30,}", "[bot-token-redacted]");
        out = out.replaceAll("\\bAIza[A-Za-z0-9_-]{25,}\\b", "[api-key-redacted]");
        out = out.replaceAll("\\bAQ\\.[A-Za-z0-9._-]{25,}\\b", "[api-key-redacted]");
        out = out.replaceAll("\\b(?:sk|gsk|or)-[A-Za-z0-9_-]{20,}\\b", "[api-key-redacted]");
        out = out.replaceAll("(?i)(Bearer\\s+)[A-Za-z0-9._-]{15,}", "$1***");
        return out;
    }
}
