package org.telegram.ui.iosgram.assistant;

import java.util.Calendar;

/**
 * Pure-JVM verification suite for iOSgram Assistant helpers (compiled and executed directly under
 * JDK 17 by {@code tools/run_phase18_tests.sh} during CI builds).
 */
public final class AssistantVerificationTest {

    private static int passed = 0;

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError("FAIL: " + msg);
        }
        passed++;
    }

    public static void main(String[] args) {
        testToolTagExtraction();
        testStreamingFenceBalancer();
        testScopedPromptSelection();
        testCalendarValidation();
        testWeekdayOffset();
        testSecretRedaction();
        System.out.println("AssistantVerificationTest: ALL " + passed + " assertions PASSED.");
    }

    private static void testToolTagExtraction() {
        // Simple tag with no arg
        IosgramAssistantPromptTools.ParsedToolReply r1 =
            IosgramAssistantPromptTools.extractToolTags("Привет!\n[[TOOL:OPEN_AI_SETTINGS]]");
        check("Привет!".equals(r1.cleanText), "simple tag clean text");
        check(r1.tags.size() == 1 && "OPEN_AI_SETTINGS".equals(r1.tags.get(0)[0]) && r1.tags.get(0)[1].isEmpty(), "simple tag parsed");

        // JSON payload containing nested arrays with `]]`
        String jsonArg = "{\"name\":\"m.json\",\"content\":\"[[1,2],[3,4]]\",\"arr\":[[\"a\",\"b\"]]}";
        IosgramAssistantPromptTools.ParsedToolReply r2 =
            IosgramAssistantPromptTools.extractToolTags("Готово [[TOOL:CREATE_FILE:" + jsonArg + "]]");
        check(r2.tags.size() == 1, "nested ]] tag count");
        check("CREATE_FILE".equals(r2.tags.get(0)[0]), "nested ]] tag name");
        check(jsonArg.equals(r2.tags.get(0)[1]), "nested ]] JSON payload intact: " + r2.tags.get(0)[1]);
        check("Готово".equals(r2.cleanText), "nested ]] clean text");

        // Backtick-wrapped tag stripped cleanly
        IosgramAssistantPromptTools.ParsedToolReply r3 =
            IosgramAssistantPromptTools.extractToolTags("Качаю `[[TOOL:DOWNLOAD_URL:https://youtu.be/dQw4w9WgXcQ]]`");
        check(r3.tags.size() == 1 && "DOWNLOAD_URL".equals(r3.tags.get(0)[0]), "backtick tag name");
        check("https://youtu.be/dQw4w9WgXcQ".equals(r3.tags.get(0)[1]), "backtick tag url");

        // Tag inside triple-backtick code fence MUST NOT be extracted
        String fenced = "Пример:\n```txt\n[[TOOL:EDIT_LANG:{\"Online\":\"X\"}]]\n```\nВсё.";
        IosgramAssistantPromptTools.ParsedToolReply r4 =
            IosgramAssistantPromptTools.extractToolTags(fenced);
        check(r4.tags.isEmpty(), "fenced tag must be ignored");
        check(r4.cleanText.contains("```txt"), "triple backtick code fence preserved");
        check(r4.cleanText.contains("[[TOOL:EDIT_LANG"), "fenced tag kept in code block");

        // Multi-line JSON inside tag
        String multi = "Меняю:\n[[TOOL:EDIT_LANG:{\n  \"Online\": \"Тут\",\n  \"Offline\": \"Нет\"\n}]]";
        IosgramAssistantPromptTools.ParsedToolReply r5 =
            IosgramAssistantPromptTools.extractToolTags(multi);
        check(r5.tags.size() == 1 && "EDIT_LANG".equals(r5.tags.get(0)[0]), "multiline JSON tag");

        // Unclosed tag on single line is ignored rather than swallowing the reply
        IosgramAssistantPromptTools.ParsedToolReply r6 =
            IosgramAssistantPromptTools.extractToolTags("Текст [[TOOL:OPEN_SETTINGS:oops\nСледующая строка");
        check(r6.tags.isEmpty(), "unclosed single-line tag ignored");

        // Fake [Audio: ...] line is stripped
        IosgramAssistantPromptTools.ParsedToolReply r7 =
            IosgramAssistantPromptTools.extractToolTags("Вот трек:\n[Audio: test.mp3]\nСлушай!");
        check(!r7.cleanText.contains("[Audio:"), "fake media line stripped");

        // Escaped quote inside JSON string containing ]]
        String esc = "{\"k\":\"say \\\"hi]]\\\"\"}";
        IosgramAssistantPromptTools.ParsedToolReply r8 =
            IosgramAssistantPromptTools.extractToolTags("[[TOOL:EDIT_LANG:" + esc + "]]");
        check(r8.tags.size() == 1 && esc.equals(r8.tags.get(0)[1]), "escaped quote with ]] inside JSON");
    }

    private static void testStreamingFenceBalancer() {
        String open = "Вот код:\n```python\nprint(1)";
        String balanced = IosgramAssistantPromptTools.formatStreamingPreview(open);
        check(IosgramAssistantPromptTools.countCodeFences(balanced) == 2, "unclosed fence balanced");
        check(balanced.endsWith("```"), "balanced ends with fence");

        String closed = "Вот код:\n```python\nprint(1)\n```";
        check(IosgramAssistantPromptTools.countCodeFences(IosgramAssistantPromptTools.formatStreamingPreview(closed)) == 2, "closed fence stays balanced");

        String partialTag = "Привет [[TOOL:OPEN_SET";
        check("Привет".equals(IosgramAssistantPromptTools.formatStreamingPreview(partialTag)), "partial trailing tag hidden");
    }

    private static void testScopedPromptSelection() {
        String kb = "KB_SENTINEL";
        String simple = IosgramAssistantPromptTools.buildScopedToolsSection("привет, сколько будет 2+2?", false, kb);
        check(!simple.contains("KB_SENTINEL"), "simple chat omits KB");
        check(!simple.contains("APPLY_PROXY"), "simple chat omits proxy schema");
        check(!simple.contains("CREATE_THEME"), "simple chat omits theme schema");
        check(!simple.contains("CREATE_WIDGET"), "simple chat omits widget schema");
        check(!simple.contains("EDIT_LANG"), "simple chat omits lang schema");

        String proxy = IosgramAssistantPromptTools.buildScopedToolsSection("почему не работает warp и byedpi?", false, kb);
        check(proxy.contains("APPLY_PROXY") && proxy.contains("KB_SENTINEL"), "proxy query includes proxy tools + KB");
        check(!proxy.contains("CREATE_WIDGET"), "proxy query omits widget schema");

        String track = IosgramAssistantPromptTools.buildScopedToolsSection("смени шрифт трека на типографический", false, kb);
        check(track.contains("EDIT_LAST_TRACK") && track.contains("mono"), "track query includes font mapping");

        String url = IosgramAssistantPromptTools.buildScopedToolsSection("скачай https://youtu.be/abc", false, kb);
        check(url.contains("DOWNLOAD_URL") && url.contains("DOWNLOAD_AUDIO"), "url query includes downloader");

        String widget = IosgramAssistantPromptTools.buildScopedToolsSection("сделай html виджет", false, kb);
        check(widget.contains("CREATE_WIDGET") && widget.contains("vh/dvh"), "widget query includes Bot API 10.4 rules");

        String withMedia = IosgramAssistantPromptTools.buildScopedToolsSection("сделай красиво", true, kb);
        check(withMedia.contains("EDIT_LAST_TRACK"), "recent media enables media tools");
    }

    private static void testCalendarValidation() {
        check(IosgramAssistantPromptTools.isValidCalendarDate(2026, Calendar.JANUARY, 1), "2026-01-01 valid");
        check(IosgramAssistantPromptTools.isValidCalendarDate(2024, Calendar.FEBRUARY, 29), "leap 2024-02-29 valid");
        check(IosgramAssistantPromptTools.isValidCalendarDate(2028, Calendar.FEBRUARY, 29), "leap 2028-02-29 valid");
        check(!IosgramAssistantPromptTools.isValidCalendarDate(2026, Calendar.FEBRUARY, 29), "2026-02-29 invalid");
        check(!IosgramAssistantPromptTools.isValidCalendarDate(2026, Calendar.FEBRUARY, 30), "2026-02-30 invalid");
        check(!IosgramAssistantPromptTools.isValidCalendarDate(2026, Calendar.FEBRUARY, 31), "2026-02-31 invalid");
        check(!IosgramAssistantPromptTools.isValidCalendarDate(2026, Calendar.APRIL, 31), "2026-04-31 invalid");
        check(!IosgramAssistantPromptTools.isValidCalendarDate(2026, Calendar.JUNE, 31), "2026-06-31 invalid");
        check(!IosgramAssistantPromptTools.isValidCalendarDate(2026, Calendar.SEPTEMBER, 31), "2026-09-31 invalid");
        check(!IosgramAssistantPromptTools.isValidCalendarDate(2026, Calendar.NOVEMBER, 31), "2026-11-31 invalid");
        check(IosgramAssistantPromptTools.isValidCalendarDate(2026, Calendar.DECEMBER, 31), "2026-12-31 valid");
        check(!IosgramAssistantPromptTools.isValidCalendarDate(2026, 12, 1), "month 13 invalid");
        check(!IosgramAssistantPromptTools.isValidCalendarDate(2026, -1, 1), "month -1 invalid");
        check(!IosgramAssistantPromptTools.isValidCalendarDate(2026, Calendar.MARCH, 0), "day 0 invalid");
        check(!IosgramAssistantPromptTools.isValidCalendarDate(1969, Calendar.DECEMBER, 31), "year 1969 invalid");
        check(!IosgramAssistantPromptTools.isValidCalendarDate(2201, Calendar.JANUARY, 1), "year 2201 invalid");
    }

    private static void testWeekdayOffset() {
        // Sunday (1) -> Monday (2) = 1
        check(IosgramAssistantPromptTools.daysUntilNextWeekday(Calendar.SUNDAY, Calendar.MONDAY) == 1, "Sun->Mon=1");
        // Sunday (1) -> Sunday (1) = 7
        check(IosgramAssistantPromptTools.daysUntilNextWeekday(Calendar.SUNDAY, Calendar.SUNDAY) == 7, "Sun->Sun=7");
        // Saturday (7) -> Sunday (1) = 1
        check(IosgramAssistantPromptTools.daysUntilNextWeekday(Calendar.SATURDAY, Calendar.SUNDAY) == 1, "Sat->Sun=1");
        // Friday (6) -> Monday (2) = 3
        check(IosgramAssistantPromptTools.daysUntilNextWeekday(Calendar.FRIDAY, Calendar.MONDAY) == 3, "Fri->Mon=3");
        // Wednesday (4) -> Friday (6) = 2
        check(IosgramAssistantPromptTools.daysUntilNextWeekday(Calendar.WEDNESDAY, Calendar.FRIDAY) == 2, "Wed->Fri=2");
        // Monday (2) -> Sunday (1) = 6
        check(IosgramAssistantPromptTools.daysUntilNextWeekday(Calendar.MONDAY, Calendar.SUNDAY) == 6, "Mon->Sun=6");
    }

    private static void testSecretRedaction() {
        String botUrl = "https://api.telegram.org/bot123456789:AAH_abcdefghijklmnopqrstuvwxyz123456/sendWidget";
        String redBot = IosgramAssistantPromptTools.redactSecrets(botUrl);
        check(!redBot.contains("AAH_abcdef"), "bot token masked in bot<id>:<token>");
        check(redBot.contains("[bot-token-redacted]"), "bot token placeholder present");

        String gem = "https://generativelanguage.googleapis.com/v1beta/models?key=AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz12345";
        String redGem = IosgramAssistantPromptTools.redactSecrets(gem);
        check(!redGem.contains("AIzaSyAbCd"), "gemini query key masked");

        String bearer = "Authorization: Bearer sk-proj-1234567890abcdefghijklmnopqrstuv";
        String redB = IosgramAssistantPromptTools.redactSecrets(bearer);
        check(!redB.contains("1234567890abc"), "bearer key masked");

        String aq = "key AQ.AbCdEfGhIjKlMnOpQrStUvWxYz0123456789._-x";
        check(!IosgramAssistantPromptTools.redactSecrets(aq).contains("AbCdEfGhIj"), "AQ key masked");

        String safe = "Error 429: retry after 60s on model gemini-3.5-flash-lite";
        check(safe.equals(IosgramAssistantPromptTools.redactSecrets(safe)), "safe text unchanged");
    }
}
