package org.telegram.ui.iosgram.assistant;

import org.telegram.tlgen.*;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.iosgram.IosgramConfig;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Local (zero-token) RU/EN date/time parser, Saved Messages scheduled reminders, and event
 * countdown tracker (e.g. New Year, birthdays, trips) with automatic milestone scheduling.
 */
public final class IosgramAssistantReminders {

    private static final String K_COUNTDOWNS = "countdowns_json";
    private static final String K_SCHED_KEYS = "countdowns_scheduled_keys";

    // Use Unicode letter/digit lookaround instead of ASCII-only \b for Cyrillic tokens.
    private static final Pattern REL_RU = Pattern.compile(
        "(?<![\\p{L}\\p{N}])через\\s+(\\d+|полчаса|полтора|час|минуту|день|неделю)\\s*(минут[уы]?|мин|м(?![\\p{L}\\p{N}])|час(?:ов|а)?|ч(?![\\p{L}\\p{N}])|дн(?:ей|я)?|день|недел[юиь]|нед)?",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern REL_EN = Pattern.compile(
        "in\\s+(\\d+|an?|half\\s+an?)\\s*(minutes?|mins?|m\\b|hours?|hrs?|h\\b|days?|d\\b|weeks?|w\\b)",
        Pattern.CASE_INSENSITIVE
    );
    // Require ":" when written without "в"/"at" so prices like "12.50" are not mistaken for 12:50.
    private static final Pattern TIME_PAT = Pattern.compile("(?:(?<![\\p{L}\\p{N}])(?:в|во|at)\\s+(\\d{1,2})[:.](\\d{2})|(?<!\\d)(\\d{1,2}):(\\d{2})(?!\\d))(?:\\s*(am|pm))?", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern TIME_HOUR_PAT = Pattern.compile("(?<![\\p{L}\\p{N}])(?:в|at)\\s+(\\d{1,2})(?!\\s*[:./-])(?:\\s*(утра|дня|вечера|ночи|am|pm))?(?![\\p{L}\\p{N}])", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern DATE_NUM = Pattern.compile("\\b(\\d{1,2})[./-](\\d{1,2})(?:[./-](\\d{2,4}))?\\b");
    private static final Pattern DATE_ISO = Pattern.compile("\\b(20\\d{2})-(\\d{1,2})-(\\d{1,2})\\b");
    private static final Pattern DATE_RU_MONTH = Pattern.compile(
        "\\b(\\d{1,2})\\s+(январ[яь]|феврал[яь]|март[а]?|апрел[яь]|ма[яй]|июн[яь]|июл[яь]|август[а]?|сентябр[яь]|октябр[яь]|ноябр[яь]|декабр[яь])(?:\\s+(20\\d{2}))?\\b",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private IosgramAssistantReminders() {
    }

    public static final class ParsedReminder {
        public final long triggerMs;
        public final String cleanText;
        public final boolean dateOnly;

        public ParsedReminder(long triggerMs, String cleanText, boolean dateOnly) {
            this.triggerMs = triggerMs;
            this.cleanText = cleanText == null ? "" : cleanText.trim();
            this.dateOnly = dateOnly;
        }
    }

    public static final class Countdown {
        public final String id;
        public final String title;
        public final long targetMs;
        public final boolean repeatYearly;

        public Countdown(String id, String title, long targetMs, boolean repeatYearly) {
            this.id = id;
            this.title = title;
            this.targetMs = targetMs;
            this.repeatYearly = repeatYearly;
        }

        public long effectiveTargetMs() {
            final Calendar now = Calendar.getInstance();
            final Calendar tgt = Calendar.getInstance();
            tgt.setTimeInMillis(targetMs);
            if (repeatYearly) {
                while (daysBetween(now, tgt) < 0) {
                    tgt.add(Calendar.YEAR, 1);
                }
            }
            return tgt.getTimeInMillis();
        }

        public int daysLeft() {
            final Calendar now = Calendar.getInstance();
            final Calendar tgt = Calendar.getInstance();
            tgt.setTimeInMillis(effectiveTargetMs());
            return daysBetween(now, tgt);
        }
    }

    public static int daysBetween(Calendar a, Calendar b) {
        final Calendar ca = (Calendar) a.clone();
        final Calendar cb = (Calendar) b.clone();
        ca.set(Calendar.HOUR_OF_DAY, 0);
        ca.set(Calendar.MINUTE, 0);
        ca.set(Calendar.SECOND, 0);
        ca.set(Calendar.MILLISECOND, 0);
        cb.set(Calendar.HOUR_OF_DAY, 0);
        cb.set(Calendar.MINUTE, 0);
        cb.set(Calendar.SECOND, 0);
        cb.set(Calendar.MILLISECOND, 0);
        return (int) Math.round((cb.getTimeInMillis() - ca.getTimeInMillis()) / 86_400_000.0);
    }

    public static ParsedReminder parse(String raw) {
        if (TextUtils.isEmpty(raw)) return null;
        final String text = raw.trim();
        final String low = text.toLowerCase(new Locale("ru"));
        final Calendar cal = Calendar.getInstance();
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);

        String rest = text;
        rest = rest.replaceAll("(?iu)^\\s*(напомни(\\s+мне)?|напоминание|отсч[её]т|сколько\\s+дней|remind(\\s+me)?|countdown)\\s*", "");

        // 1. Relative Russian
        final Matcher mr = REL_RU.matcher(low);
        if (mr.find()) {
            final String numTok = mr.group(1);
            final String unit = mr.group(2) == null ? "" : mr.group(2);
            int minsToAdd = 0;
            if ("полчаса".equals(numTok)) {
                minsToAdd = 30;
            } else if ("полтора".equals(numTok)) {
                minsToAdd = 90;
            } else if ("час".equals(numTok)) {
                minsToAdd = 60;
            } else if ("минуту".equals(numTok)) {
                minsToAdd = 1;
            } else if ("день".equals(numTok)) {
                minsToAdd = 24 * 60;
            } else if ("неделю".equals(numTok)) {
                minsToAdd = 7 * 24 * 60;
            } else {
                final int n = safeInt(numTok, 0);
                if (n <= 0) return null;
                if (unit.startsWith("н")) minsToAdd = n * 7 * 24 * 60;
                else if (unit.startsWith("д")) minsToAdd = n * 24 * 60;
                else if (unit.startsWith("ч")) minsToAdd = n * 60;
                else minsToAdd = n;
            }
            cal.add(Calendar.MINUTE, Math.max(1, minsToAdd));
            rest = stripSpan(rest, mr.group(0));
            return new ParsedReminder(cal.getTimeInMillis(), cleanReminderBody(rest), false);
        }

        // 2. Relative English
        final Matcher me = REL_EN.matcher(low);
        if (me.find()) {
            final String nt = me.group(1).trim();
            final String u = me.group(2).toLowerCase(Locale.US);
            int mins;
            if (nt.startsWith("half")) mins = 30;
            else {
                final int n = (nt.equals("a") || nt.equals("an")) ? 1 : safeInt(nt, 0);
                if (n <= 0) return null;
                if (u.startsWith("w")) mins = n * 7 * 24 * 60;
                else if (u.startsWith("d")) mins = n * 24 * 60;
                else if (u.startsWith("h")) mins = n * 60;
                else mins = n;
            }
            cal.add(Calendar.MINUTE, Math.max(1, mins));
            rest = stripSpan(rest, me.group(0));
            return new ParsedReminder(cal.getTimeInMillis(), cleanReminderBody(rest), false);
        }

        boolean dateSet = false;
        boolean timeSet = false;

        // 3. Named holidays / keywords
        if (low.contains("нового года") || low.contains("новый год") || low.matches(".*(?<![\\p{L}\\p{N}])нг(?![\\p{L}\\p{N}]).*") || low.contains("new year")) {
            final Calendar ny = Calendar.getInstance();
            ny.set(ny.get(Calendar.YEAR) + 1, Calendar.JANUARY, 1, 9, 0, 0);
            ny.set(Calendar.MILLISECOND, 0);
            cal.setTimeInMillis(ny.getTimeInMillis());
            dateSet = true;
            rest = rest.replaceAll("(?iu)\\b(до\\s+)?(нового\\s+года|новый\\s+год|нг|new\\s+year)\\b", "");
        } else if (low.contains("послезавтра") || low.contains("day after tomorrow")) {
            cal.add(Calendar.DAY_OF_YEAR, 2);
            dateSet = true;
            rest = rest.replaceAll("(?iu)\\b(послезавтра|day\\s+after\\s+tomorrow)\\b", "");
        } else if (low.contains("завтра") || low.contains("tomorrow")) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
            dateSet = true;
            rest = rest.replaceAll("(?iu)\\b(завтра|tomorrow)\\b", "");
        } else if (low.contains("сегодня") || low.contains("today")) {
            dateSet = true;
            rest = rest.replaceAll("(?iu)\\b(сегодня|today)\\b", "");
        } else {
            final Matcher miso = DATE_ISO.matcher(low);
            final Matcher mrm = DATE_RU_MONTH.matcher(low);
            final Matcher mnum = DATE_NUM.matcher(low);
            if (miso.find()) {
                final int yr = safeInt(miso.group(1), -1);
                final int mo = safeInt(miso.group(2), -1) - 1;
                final int dy = safeInt(miso.group(3), -1);
                if (!isValidCalendarDate(yr, mo, dy)) return null;
                cal.set(Calendar.YEAR, yr);
                cal.set(Calendar.MONTH, mo);
                cal.set(Calendar.DAY_OF_MONTH, dy);
                dateSet = true;
                rest = stripSpan(rest, miso.group(0));
            } else if (mrm.find()) {
                final int day = safeInt(mrm.group(1), -1);
                final int month = parseRuMonth(mrm.group(2));
                final int yr = mrm.group(3) != null ? safeInt(mrm.group(3), cal.get(Calendar.YEAR)) : cal.get(Calendar.YEAR);
                if (month >= 0) {
                    if (!isValidCalendarDate(yr, month, day)) return null;
                    final Calendar now = Calendar.getInstance();
                    cal.set(Calendar.YEAR, yr);
                    cal.set(Calendar.MONTH, month);
                    cal.set(Calendar.DAY_OF_MONTH, day);
                    if (mrm.group(3) == null && daysBetween(now, cal) < 0) {
                        cal.add(Calendar.YEAR, 1);
                    }
                    dateSet = true;
                    rest = stripSpan(rest, mrm.group(0));
                }
            } else if (mnum.find()) {
                final String whole = mnum.group(0);
                int day = safeInt(mnum.group(1), 0);
                int mon = safeInt(mnum.group(2), 0);
                // Prefer mm/dd only for slash-separated dates in English locale when unambiguous or ambiguous <=12/<=12.
                if (whole.indexOf('/') >= 0 && !IosgramConfig.isRussian() && day <= 12 && mon <= 31) {
                    final int tmp = day;
                    day = mon;
                    mon = tmp;
                }
                if (!"24/7".equals(whole) && day >= 1 && day <= 31 && mon >= 1 && mon <= 12) {
                    final Calendar now = Calendar.getInstance();
                    int yr = now.get(Calendar.YEAR);
                    if (mnum.group(3) != null) {
                        yr = safeInt(mnum.group(3), yr);
                        if (yr < 100) yr += 2000;
                    }
                    if (!isValidCalendarDate(yr, mon - 1, day)) return null;
                    cal.set(Calendar.YEAR, yr);
                    cal.set(Calendar.MONTH, mon - 1);
                    cal.set(Calendar.DAY_OF_MONTH, day);
                    if (mnum.group(3) == null && daysBetween(now, cal) < 0) {
                        cal.add(Calendar.YEAR, 1);
                    }
                    dateSet = true;
                    rest = stripSpan(rest, whole);
                }
            } else {
                final int dow = detectWeekday(low);
                if (dow > 0) {
                    cal.add(Calendar.DAY_OF_YEAR, IosgramAssistantPromptTools.daysUntilNextWeekday(cal.get(Calendar.DAY_OF_WEEK), dow));
                    dateSet = true;
                    rest = rest.replaceAll("(?iu)\\b(в\\s+|во\\s+|on\\s+)?(понедельник|вторник|среду|четверг|пятницу|субботу|воскресенье|monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b", "");
                }
            }
        }

        // 4. Time (HH:MM or "в HH.MM" or "в HH")
        final Matcher mt = TIME_PAT.matcher(rest);
        if (mt.find()) {
            int hh = safeInt(mt.group(1) != null ? mt.group(1) : mt.group(3), -1);
            final int mm = safeInt(mt.group(2) != null ? mt.group(2) : mt.group(4), -1);
            final String ampm = mt.group(5) == null ? "" : mt.group(5).toLowerCase(Locale.US);
            if (hh >= 0 && hh <= 23 && mm >= 0 && mm <= 59) {
                if ("pm".equals(ampm) && hh < 12) hh += 12;
                if ("am".equals(ampm) && hh == 12) hh = 0;
                cal.set(Calendar.HOUR_OF_DAY, hh);
                cal.set(Calendar.MINUTE, mm);
                timeSet = true;
                rest = stripSpan(rest, mt.group(0));
            }
        } else {
            final Matcher mh = TIME_HOUR_PAT.matcher(rest);
            if (mh.find()) {
                int hh = safeInt(mh.group(1), -1);
                final String part = mh.group(2) == null ? "" : mh.group(2).toLowerCase(new Locale("ru"));
                if (hh >= 0 && hh <= 23) {
                    if ((part.contains("вечер") || part.contains("дня") || "pm".equals(part)) && hh < 12) hh += 12;
                    if (("am".equals(part) || part.contains("ноч")) && hh == 12) hh = 0;
                    cal.set(Calendar.HOUR_OF_DAY, hh);
                    cal.set(Calendar.MINUTE, 0);
                    timeSet = true;
                    rest = stripSpan(rest, mh.group(0));
                }
            }
        }

        if (!dateSet && !timeSet) return null;
        if (dateSet && !timeSet) {
            cal.set(Calendar.HOUR_OF_DAY, 9);
            cal.set(Calendar.MINUTE, 0);
        }
        if (!dateSet && cal.getTimeInMillis() <= System.currentTimeMillis() + 30_000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return new ParsedReminder(cal.getTimeInMillis(), cleanReminderBody(rest), !timeSet);
    }

    private static boolean isValidCalendarDate(int year, int monthZeroBased, int day) {
        return IosgramAssistantPromptTools.isValidCalendarDate(year, monthZeroBased, day);
    }

    private static int parseRuMonth(String s) {
        if (s == null) return -1;
        final String m = s.toLowerCase(new Locale("ru"));
        if (m.startsWith("янв")) return Calendar.JANUARY;
        if (m.startsWith("фев")) return Calendar.FEBRUARY;
        if (m.startsWith("мар")) return Calendar.MARCH;
        if (m.startsWith("апр")) return Calendar.APRIL;
        if (m.startsWith("ма")) return Calendar.MAY;
        if (m.startsWith("июн")) return Calendar.JUNE;
        if (m.startsWith("июл")) return Calendar.JULY;
        if (m.startsWith("авг")) return Calendar.AUGUST;
        if (m.startsWith("сен")) return Calendar.SEPTEMBER;
        if (m.startsWith("окт")) return Calendar.OCTOBER;
        if (m.startsWith("ноя")) return Calendar.NOVEMBER;
        if (m.startsWith("дек")) return Calendar.DECEMBER;
        return -1;
    }

    private static int detectWeekday(String low) {
        if (low.contains("понедельник") || low.contains("monday")) return Calendar.MONDAY;
        if (low.contains("вторник") || low.contains("tuesday")) return Calendar.TUESDAY;
        if (low.contains("среду") || low.contains("wednesday")) return Calendar.WEDNESDAY;
        if (low.contains("четверг") || low.contains("thursday")) return Calendar.THURSDAY;
        if (low.contains("пятницу") || low.contains("friday")) return Calendar.FRIDAY;
        if (low.contains("субботу") || low.contains("saturday")) return Calendar.SATURDAY;
        if (low.contains("воскресенье") || low.contains("sunday")) return Calendar.SUNDAY;
        return 0;
    }

    private static String stripSpan(String src, String token) {
        if (TextUtils.isEmpty(src) || TextUtils.isEmpty(token)) return src;
        return src.replaceFirst("(?iu)" + Pattern.quote(token.trim()), " ");
    }

    private static String cleanReminderBody(String s) {
        if (s == null) return "";
        String out = s.replaceAll("\\s+", " ").trim();
        out = out.replaceAll("(?iu)^(что|о\\s+том|чтобы|до|to|about|that)\\s+", "");
        out = out.replaceAll("^[,.:;\\-–—]+|[,.:;\\-–—]+$", "").trim();
        return out;
    }

    private static int safeInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Throwable ignore) { return def; }
    }

    // ---- Saved Messages scheduling ----

    private static SendMessagesHelper.SendMessageParams buildScheduledSavedParams(long selfId, String text, int schedSec) {
        return SendMessagesHelper.SendMessageParams.of(
            text, selfId, null, null, null, false, null, null, null, true, schedSec, 0, null, false
        );
    }

    public static boolean scheduleSavedReminder(int account, String text, long triggerMs) {
        if (TextUtils.isEmpty(text)) return false;
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        if (selfId == 0L) return false;
        final long nowSec = System.currentTimeMillis() / 1000L;
        final long rawSec = triggerMs / 1000L;
        // Guard against 32-bit int overflow (>2038) and silently clamping far-past/far-future dates.
        final long minSec = nowSec + 65L;
        final long maxSec = nowSec + 365L * 86400L;
        if (rawSec <= 0L || rawSec < nowSec - 60L || rawSec > maxSec) return false;
        final int schedSec = (int) Math.max(minSec, Math.min(maxSec, rawSec));
        try {
            AccountInstance.getInstance(account).getSendMessagesHelper()
                .sendMessage(buildScheduledSavedParams(selfId, text, schedSec));
            return true;
        } catch (Throwable ignore) {
            return false;
        }
    }

    private static java.util.HashSet<String> loadScheduledKeys() {
        final java.util.Set<String> raw = IosgramAssistantConfig.prefs().getStringSet(K_SCHED_KEYS, null);
        return raw == null ? new java.util.HashSet<>() : new java.util.HashSet<>(raw);
    }

    private static void saveScheduledKeys(java.util.HashSet<String> keys) {
        IosgramAssistantConfig.prefs().edit().putStringSet(K_SCHED_KEYS, keys).apply();
    }

    // ---- Countdowns persistence ----

    public static ArrayList<Countdown> listCountdowns() {
        final ArrayList<Countdown> out = new ArrayList<>();
        final String raw = IosgramAssistantConfig.prefs().getString(K_COUNTDOWNS, "");
        if (!TextUtils.isEmpty(raw)) {
            try {
                final JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    final JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    final String id = o.optString("id", "");
                    final String title = o.optString("t", "");
                    final long ms = o.optLong("ms", 0L);
                    if (!id.isEmpty() && !title.isEmpty() && ms > 0L) {
                        out.add(new Countdown(id, title, ms, o.optBoolean("y", false)));
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        Collections.sort(out, (a, b) -> Integer.compare(a.daysLeft(), b.daysLeft()));
        return out;
    }

    public static Countdown addCountdown(String title, long targetMs, boolean repeatYearly) {
        final ArrayList<Countdown> list = listCountdowns();
        final Countdown c = new Countdown("cd" + System.currentTimeMillis(), title.trim(), targetMs, repeatYearly);
        list.add(c);
        saveCountdowns(list);
        return c;
    }

    public static boolean removeCountdown(String id) {
        return removeCountdown(-1, id);
    }

    /** Removes the countdown record, clears dedup keys, and deletes matching scheduled messages in Saved Messages. */
    public static boolean removeCountdown(int account, String id) {
        final ArrayList<Countdown> list = listCountdowns();
        Countdown removedCd = null;
        for (Countdown c : list) {
            if (c.id.equals(id)) {
                removedCd = c;
                break;
            }
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            final Countdown c = list.get(i);
            if (c != null && c.id.equals(id)) list.remove(i);
        }
        saveCountdowns(list);
        final java.util.HashSet<String> keys = loadScheduledKeys();
        final String prefix = (id == null ? "" : id) + "|";
        boolean had = false;
        for (java.util.Iterator<String> it = keys.iterator(); it.hasNext(); ) {
            final String k = it.next();
            if (k != null && k.startsWith(prefix)) {
                it.remove();
                had = true;
            }
        }
        if (had) saveScheduledKeys(keys);
        if (had && account >= 0 && removedCd != null && !TextUtils.isEmpty(removedCd.title)) {
            deleteMatchingScheduledInSaved(account, removedCd.title);
        }
        return had;
    }

    private static void deleteMatchingScheduledInSaved(int account, String countdownTitle) {
        try {
            final long selfId = UserConfig.getInstance(account).getClientUserId();
            if (selfId == 0L || TextUtils.isEmpty(countdownTitle)) return;
            final AccountInstance ai = AccountInstance.getInstance(account);
            final org.telegram.tlgen.TLMethod_messages_getScheduledHistory req = new org.telegram.tlgen.TLMethod_messages_getScheduledHistory();
            req.peer = ai.getMessagesController().getInputPeer(selfId);
            req.hash = 0L;
            ai.getConnectionsManager().sendRequest((org.telegram.tgnet.TLMethod<?>) req, (resp, err) -> {
                if (err != null || !(resp instanceof org.telegram.tlgen.TLGen_messages_Messages)) return;
                final org.telegram.tlgen.TLGen_messages_Messages mm = (org.telegram.tlgen.TLGen_messages_Messages) resp;
                if (mm.messages == null || mm.messages.isEmpty()) return;
                final ArrayList<Integer> delIds = new ArrayList<>();
                final String needle = countdownTitle.trim();
                for (org.telegram.tgnet.TLRPC.Message msg : mm.messages) {
                    if (msg != null && !TextUtils.isEmpty(msg.message) && msg.message.contains(needle)
                        && (msg.message.contains("осталось") || msg.message.contains("Сегодня:")
                            || msg.message.contains("left until") || msg.message.contains("Today:"))) {
                        delIds.add(msg.id);
                    }
                }
                if (delIds.isEmpty()) return;
                final org.telegram.tlgen.TLMethod_messages_deleteScheduledMessages delReq = new org.telegram.tlgen.TLMethod_messages_deleteScheduledMessages();
                delReq.peer = ai.getMessagesController().getInputPeer(selfId);
                delReq.id = delIds;
                ai.getConnectionsManager().sendRequest(delReq, null);
            });
        } catch (Throwable ignore) {
        }
    }

    public static Countdown getCountdown(String id) {
        for (Countdown c : listCountdowns()) {
            if (c.id.equals(id)) return c;
        }
        return null;
    }

    private static void saveCountdowns(ArrayList<Countdown> list) {
        final JSONArray arr = new JSONArray();
        for (Countdown c : list) {
            try {
                arr.put(new JSONObject().put("id", c.id).put("t", c.title).put("ms", c.targetMs).put("y", c.repeatYearly));
            } catch (Throwable ignore) {
            }
        }
        IosgramAssistantConfig.prefs().edit().putString(K_COUNTDOWNS, arr.toString()).apply();
    }

    /** Schedules 7-day, 1-day, and day-of reminders (or daily for the next {@code dailyDays}) in Saved Messages. */
    public static int scheduleCountdownMilestones(int account, Countdown c, boolean daily) {
        if (c == null) return 0;
        final long target = c.effectiveTargetMs();
        final int left = c.daysLeft();
        final java.util.HashSet<String> seen = loadScheduledKeys();
        boolean seenChanged = false;
        int scheduled = 0;
        if (daily) {
            final int count = Math.min(Math.max(1, left + 1), 14);
            for (int d = 0; d < count; d++) {
                final int rem = left - d;
                if (rem < 0) break;
                final Calendar cal = Calendar.getInstance();
                cal.add(Calendar.DAY_OF_YEAR, d);
                cal.set(Calendar.HOUR_OF_DAY, 9);
                cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0);
                cal.set(Calendar.MILLISECOND, 0);
                final long whenMs = cal.getTimeInMillis();
                if (whenMs <= System.currentTimeMillis() + 65_000L) continue;
                final String dedupKey = c.id + "|" + (whenMs / 60_000L);
                if (seen.contains(dedupKey)) continue;
                final String msg = rem == 0
                    ? IosgramConfig.t("Сегодня: " + c.title + "!", "Today: " + c.title + "!")
                    : IosgramConfig.t("До «" + c.title + "» осталось " + formatDaysRu(rem), rem + " day(s) left until " + c.title);
                if (scheduleSavedReminder(account, msg, whenMs)) {
                    seen.add(dedupKey);
                    seenChanged = true;
                    scheduled++;
                }
            }
            if (seenChanged) saveScheduledKeys(seen);
            return scheduled;
        }
        final int[] offsets = {30, 7, 3, 1, 0};
        for (int off : offsets) {
            final Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(target);
            cal.add(Calendar.DAY_OF_YEAR, -off);
            cal.set(Calendar.HOUR_OF_DAY, 9);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            final long whenMs = cal.getTimeInMillis();
            if (whenMs <= System.currentTimeMillis() + 65_000L) continue;
            final String dedupKey = c.id + "|" + (whenMs / 60_000L);
            if (seen.contains(dedupKey)) continue;
            final String msg = off == 0
                ? IosgramConfig.t("Сегодня: " + c.title + "!", "Today: " + c.title + "!")
                : IosgramConfig.t("Напоминание: до «" + c.title + "» осталось " + formatDaysRu(off), "Reminder: " + off + " day(s) left until " + c.title);
            if (scheduleSavedReminder(account, msg, whenMs)) {
                seen.add(dedupKey);
                seenChanged = true;
                scheduled++;
            }
        }
        if (seenChanged) saveScheduledKeys(seen);
        return scheduled;
    }

    public static String formatDaysRu(int days) {
        final int n = Math.abs(days) % 100;
        final int d = n % 10;
        if (n >= 11 && n <= 19) return days + " дней";
        if (d == 1) return days + " день";
        if (d >= 2 && d <= 4) return days + " дня";
        return days + " дней";
    }

    public static String formatDateTime(long ms) {
        final SimpleDateFormat fmt = new SimpleDateFormat(
            IosgramConfig.isRussian() ? "d MMM yyyy, HH:mm" : "MMM d, yyyy, HH:mm",
            IosgramConfig.isRussian() ? new Locale("ru") : Locale.US
        );
        return fmt.format(new Date(ms));
    }

    public static String formatDate(long ms) {
        final SimpleDateFormat fmt = new SimpleDateFormat(
            IosgramConfig.isRussian() ? "d MMM yyyy" : "MMM d, yyyy",
            IosgramConfig.isRussian() ? new Locale("ru") : Locale.US
        );
        return fmt.format(new Date(ms));
    }

    public static String todayKey() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }
}
