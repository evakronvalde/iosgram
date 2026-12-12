package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pure robust Channel Studio metrics over idempotent per-post facts; no sum can masquerade as a median. */
public final class IosgramWrappedChannelStats {
    private IosgramWrappedChannelStats() {}

    public static final class Post {
        public final int mid, dateSec, hour, views, forwards, reactions, comments, chars, words;
        public final String dayKey, kind, text;
        public final boolean media, poll;
        public final String reactionsCsv;

        public Post(int mid, int dateSec, int hour, String dayKey, String kind, String text,
                    int views, int forwards, int reactions, int comments, int chars, int words,
                    boolean media, boolean poll) { this(mid, dateSec, hour, dayKey, kind, text, views, forwards, reactions, comments, chars, words, media, poll, ""); }

        public Post(int mid, int dateSec, int hour, String dayKey, String kind, String text,
                    int views, int forwards, int reactions, int comments, int chars, int words,
                    boolean media, boolean poll, String reactionsCsv) {
            this.mid = mid; this.dateSec = dateSec; this.hour = hour; this.dayKey = safe(dayKey); this.kind = safe(kind);
            this.text = safe(text); this.views = Math.max(0, views); this.forwards = Math.max(0, forwards);
            this.reactions = Math.max(0, reactions); this.comments = Math.max(0, comments);
            this.chars = Math.max(0, chars); this.words = Math.max(0, words); this.media = media; this.poll = poll;
            this.reactionsCsv = safe(reactionsCsv);
        }
        public long epochDay() { return civilEpochDay(dayKey); }
        public int month0() { try { return Integer.parseInt(dayKey.substring(5, 7)) - 1; } catch (Throwable e) { return -1; } }
    }

    public static final class Summary {
        public int posts, mediaPosts, textPosts, pollPosts;
        public long viewsSum;
        public long medianViews = -1, p25Views = -1, p75Views = -1;
        public double medianReactionsPer1k = -1, medianForwardsPer1k = -1, medianCommentsPer1k = -1;
        public int activeWeeks, calendarWeeks, longestWeeklyStreak, peakMonth = -1, peakMonthPosts;
        public long medianMediaViews = -1, medianTextViews = -1;
        public int mediaViewsN, textViewsN;
        public final int[] months = new int[12];
        public final int[] hours = new int[24];
        public Post bestViewed, bestDiscussed, bestForwarded;
    }

    public static Summary summarize(List<Post> input, String coveredFromDay, String coveredToDay) {
        Summary s = new Summary();
        if (input == null || input.isEmpty()) return s;
        List<Long> views = new ArrayList<>(), mediaViews = new ArrayList<>(), textViews = new ArrayList<>();
        List<Double> reacts1k = new ArrayList<>(), fwds1k = new ArrayList<>(), comments1k = new ArrayList<>();
        Set<Long> weeks = new HashSet<>();
        long minDay = Long.MAX_VALUE, maxDay = Long.MIN_VALUE;
        for (Post p : input) {
            if (p == null) continue;
            s.posts++;
            if (p.media) s.mediaPosts++; else s.textPosts++;
            if (p.poll) s.pollPosts++;
            s.viewsSum += p.views;
            if (p.hour >= 0 && p.hour < 24) s.hours[p.hour]++;
            int month = p.month0(); if (month >= 0 && month < 12) s.months[month]++;
            long day = p.epochDay();
            if (day != Long.MIN_VALUE) { weeks.add(weekIndex(day)); minDay = Math.min(minDay, day); maxDay = Math.max(maxDay, day); }
            if (p.views > 0) {
                views.add((long) p.views);
                reacts1k.add(p.reactions * 1000.0 / p.views);
                fwds1k.add(p.forwards * 1000.0 / p.views);
                comments1k.add(p.comments * 1000.0 / p.views);
                if (p.media) mediaViews.add((long) p.views); else textViews.add((long) p.views);
            }
            if (better(p.views, p.mid, s.bestViewed != null ? s.bestViewed.views : -1, s.bestViewed != null ? s.bestViewed.mid : Integer.MAX_VALUE)) s.bestViewed = p;
            if (better(p.comments, p.mid, s.bestDiscussed != null ? s.bestDiscussed.comments : -1, s.bestDiscussed != null ? s.bestDiscussed.mid : Integer.MAX_VALUE)) s.bestDiscussed = p;
            if (better(p.forwards, p.mid, s.bestForwarded != null ? s.bestForwarded.forwards : -1, s.bestForwarded != null ? s.bestForwarded.mid : Integer.MAX_VALUE)) s.bestForwarded = p;
        }
        Collections.sort(views); Collections.sort(mediaViews); Collections.sort(textViews);
        s.medianViews = medianLong(views); s.p25Views = quantileLong(views, 0.25); s.p75Views = quantileLong(views, 0.75);
        s.medianReactionsPer1k = medianDouble(reacts1k); s.medianForwardsPer1k = medianDouble(fwds1k); s.medianCommentsPer1k = medianDouble(comments1k);
        s.mediaViewsN = mediaViews.size(); s.textViewsN = textViews.size();
        if (s.mediaViewsN >= 5) s.medianMediaViews = medianLong(mediaViews);
        if (s.textViewsN >= 5) s.medianTextViews = medianLong(textViews);
        s.activeWeeks = weeks.size();
        long coveredFrom = civilEpochDay(coveredFromDay), coveredTo = civilEpochDay(coveredToDay);
        if (coveredFrom == Long.MIN_VALUE || coveredTo == Long.MIN_VALUE || coveredTo < coveredFrom) { coveredFrom = minDay; coveredTo = maxDay; }
        s.calendarWeeks = coveredFrom != Long.MIN_VALUE && coveredTo >= coveredFrom
            ? (int) Math.min(IntMax(), Math.max(1L, weekIndex(coveredTo) - weekIndex(coveredFrom) + 1L)) : s.activeWeeks;
        List<Long> sortedWeeks = new ArrayList<>(weeks); Collections.sort(sortedWeeks);
        int streak = 0; long previous = Long.MIN_VALUE;
        for (long week : sortedWeeks) { streak = week == previous + 1L ? streak + 1 : 1; s.longestWeeklyStreak = Math.max(s.longestWeeklyStreak, streak); previous = week; }
        for (int i = 0; i < 12; i++) if (s.months[i] > s.peakMonthPosts) { s.peakMonth = i; s.peakMonthPosts = s.months[i]; }
        return s;
    }

    public static long medianLong(List<Long> sorted) {
        if (sorted == null || sorted.isEmpty()) return -1L;
        int n = sorted.size();
        return (n & 1) == 1 ? sorted.get(n / 2) : Math.round((sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0);
    }

    /** Deterministic nearest-rank over the zero-based order statistic floor(q*(n-1)). */
    public static long quantileLong(List<Long> sorted, double q) {
        if (sorted == null || sorted.isEmpty()) return -1L;
        int index = (int) Math.floor(Math.max(0.0, Math.min(1.0, q)) * (sorted.size() - 1));
        return sorted.get(index);
    }

    private static double medianDouble(List<Double> values) {
        if (values.isEmpty()) return -1.0;
        Collections.sort(values); int n = values.size();
        return (n & 1) == 1 ? values.get(n / 2) : (values.get(n / 2 - 1) + values.get(n / 2)) / 2.0;
    }

    private static boolean better(int score, int mid, int oldScore, int oldMid) {
        return score > oldScore || score == oldScore && mid < oldMid;
    }

    public static long weekIndex(long epochDay) { return Math.floorDiv(epochDay + 3L, 7L); }

    /** Howard Hinnant civil-date conversion; Long.MIN_VALUE marks malformed/missing local day. */
    public static long civilEpochDay(String dayKey) {
        try {
            if (dayKey == null || dayKey.length() < 10) return Long.MIN_VALUE;
            int y = Integer.parseInt(dayKey.substring(0, 4));
            int m = Integer.parseInt(dayKey.substring(5, 7));
            int d = Integer.parseInt(dayKey.substring(8, 10));
            if (m < 1 || m > 12 || d < 1 || d > 31) return Long.MIN_VALUE;
            y -= m <= 2 ? 1 : 0;
            long era = Math.floorDiv(y, 400);
            int yoe = y - (int) era * 400;
            int doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
            int doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
            return era * 146097L + doe - 719468L;
        } catch (Throwable ignore) { return Long.MIN_VALUE; }
    }

    private static long IntMax() { return Integer.MAX_VALUE; }
    private static String safe(String value) { return value != null ? value : ""; }
}
