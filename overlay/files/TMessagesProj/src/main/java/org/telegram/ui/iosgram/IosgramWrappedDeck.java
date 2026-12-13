package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Immutable local-first scene specification and adaptive Reel timeline for Wrapped Atlas.
 * Live Canvas, PNG 9:16/4:5 and MP4 all consume the exact same {@link Slide} objects.
 */
public final class IosgramWrappedDeck {
    public static final int MAX_SCENES = 15;
    public static final int MAX_AI_SCENES = 3;
    public static final int RENDERER_VERSION = 3;

    private IosgramWrappedDeck() {}

    public enum Kind {
        COVER, NUMBERS, MONTHS, RHYTHM, STREAK, CIRCLE, DUET, LANGUAGE, INTERESTS, MEDIA, MUSIC,
        BRANCH, RECORDS, VIBE, PORTRAIT, ATTENTION, FINALE,
        CHANNEL_COVER, CHANNEL_OUTPUT, CHANNEL_REACH, CHANNEL_BEST, CHANNEL_ENGAGEMENT,
        CHANNEL_FORMAT, CHANNEL_STYLE, CHANNEL_FINALE
    }

    public static final class Item {
        public final String id;
        public final String title;
        public final long value;
        public final String subtitle;
        public String artist = "";
        public String source = "";
        public boolean publicCatalog;
        public Item(String id, String title, long value, String subtitle) {
            this.id = id != null ? id : "";
            this.title = title != null ? title : "";
            this.value = value;
            this.subtitle = subtitle != null ? subtitle : "";
        }
        public Item(String id, String title, long value, String subtitle, String artist, String source, boolean publicCatalog) {
            this(id, title, value, subtitle);
            this.artist = artist != null ? artist : "";
            this.source = source != null ? source : "";
            this.publicCatalog = publicCatalog;
        }
    }

    public static final class Metric {
        public final String value;
        public final String label;
        public final String note;
        public Metric(String value, String label, String note) {
            this.value = value != null ? value : "—";
            this.label = label != null ? label : "";
            this.note = note != null ? note : "";
        }
    }

    public static final class HobbyMatch {
        public final String left;
        public final String right;
        public final String label;
        public final float confidence;
        public HobbyMatch(String left, String right, String label, float confidence) {
            this.left = left; this.right = right; this.label = label; this.confidence = confidence;
        }
    }

    public static final class Visual {
        public final List<String> queries;
        public final List<String> fallbackQueries;
        public final int[] palette;
        public final String key;
        public Visual(String key, List<String> queries, List<String> fallbackQueries, int[] palette) {
            this.key = key != null ? key : "";
            this.queries = immutableStrings(queries);
            this.fallbackQueries = immutableStrings(fallbackQueries);
            this.palette = palette != null && palette.length >= 2 ? palette.clone() : new int[]{0xFF091626, 0xFF7565E8, 0xFFFFD38A};
        }
    }

    public static final class VibeCard {
        public final String kind;
        public final String title;
        public final String copy;
        public final List<String> evidence;
        public final Visual visual;
        public VibeCard(String kind, String title, String copy, List<String> evidence, Visual visual) {
            this.kind = kind; this.title = title; this.copy = copy;
            this.evidence = immutableStrings(evidence); this.visual = visual;
        }
    }

    public static final class Manifest {
        public boolean fromAi;
        public String model = "local";
        public int variant;
        public String coverTagline = "";
        public String rhythmName = "";
        public String portraitTitle = "";
        public String roast = "";
        public final List<VibeCard> cards = new ArrayList<>();
        public final List<HobbyMatch> hobbyMatches = new ArrayList<>();
    }

    public static final class Duet {
        public final long dialogId;
        public final String peerName;
        public final IosgramWrappedSharedCode.Result result;
        public final boolean semanticSampled;
        public final int scannedMessages;
        public Duet(long dialogId, String peerName, IosgramWrappedSharedCode.Result result,
                    boolean semanticSampled, int scannedMessages) {
            this.dialogId = dialogId; this.peerName = peerName != null ? peerName : "";
            this.result = result; this.semanticSampled = semanticSampled; this.scannedMessages = scannedMessages;
        }
    }

    public static final class Channel {
        public long dialogId;
        public String title = "";
        public int posts;
        public long views;
        public long forwards;
        public long reactions;
        public int media;
        public long chars;
        public long words;
        public String bestText = "";
        public int bestViews;
        public int bestMid;
        public int bestReactions;
        public int bestDate;
        public long medianViews = -1, p25Views = -1, p75Views = -1;
        public double medianReactionsPer1k = -1, medianForwardsPer1k = -1, medianCommentsPer1k = -1;
        public int activeWeeks, calendarWeeks, longestWeeklyStreak;
        public long medianMediaViews = -1, medianTextViews = -1;
        public int mediaViewsN, textViewsN, textPosts, mediaPosts, pollPosts, peakMonth = -1;
        public String discussedText = "", forwardedText = "";
        public int discussedMid, forwardedMid, discussedReplies, forwardedCount;
        public boolean has24hSnapshots, has7dSnapshots, coverageComplete, reconcileComplete;
        public int snapshots24h, snapshots7d, lateSnapshots24h, lateSnapshots7d;
    }

    /** Plain Java facts. Collectors fill only fields they genuinely measured. */
    public static final class Facts {
        public int year;
        public boolean allTime;
        public boolean ru = true;
        public String timeZonePolicy = "UTC";
        public boolean privacyMask;
        public String rangeLabel = "";
        public String coverageLabel = "";
        public String periodFrom = "";
        public String periodTo = "";
        public boolean completeYear;
        public int eligibleDialogs;
        public int completedDialogs;
        public boolean hasGaps;
        public int sentMessages;
        public long wordsWritten;
        public long charsWritten;
        public int activeDays;
        public int longestStreak;
        public int currentStreak;
        public String busiestDayLabel = "";
        public int busiestDayCount;
        public int peakHour = -1;
        public int peakMonth = -1;
        public int peakWeekday = -1;
        public int nightMessages;
        public int weekendMessages;
        public int questions;
        public int laughs;
        public int replies;
        public int links;
        public int voiceCount;
        public int roundCount;
        public int voiceSeconds;
        public int photos;
        public int videos;
        public int gifs;
        public int stickers;
        public int files;
        public int musicFiles;
        public int totalDialogs;
        public long musicListenedSeconds;
        public int lifetimePlayerPlays;
        public int savedItems, savedForwards, savedMedia;
        public int callsConnected, callsMissed, videoCalls;
        public long callSeconds;
        public int longestCallSeconds;
        public String longestCallPeer = "";
        public int callCoverageDone, callCoverageTotal;
        public int storyCount, storyPhotos, storyVideos, storyMusicCount;
        public long storyViews;
        public boolean storyArchiveKnown, storyArchiveComplete;
        public int ownChannelPosts;
        public long ownChannelViews;
        public final int[] months = new int[12];
        public final int[] hours = new int[24];
        public final int[] weekdays = new int[7];
        public final List<Item> people = new ArrayList<>();
        public final List<Item> groups = new ArrayList<>();
        public final List<Item> channels = new ArrayList<>();
        public final List<Item> observedChannels = new ArrayList<>();
        public long activityCollectorIntroducedAtMs;
        public int activityObservedDays, activityChannelOpens, activityPostImpressions;
        public boolean activityCoverageSufficient;
        public final List<Item> words = new ArrayList<>();
        public final List<Item> emoji = new ArrayList<>();
        public final List<Item> topics = new ArrayList<>();
        public final List<Item> tracks = new ArrayList<>();
        public final List<Item> artists = new ArrayList<>();
        public final List<Item> lifetimeTracks = new ArrayList<>();
        public String firstMessageChat = "";
        public String firstMessageText = "";
        public int longestMessageChars;
        public String longestMessageChat = "";
        public Duet duet;
        public Channel channel;
        public Manifest manifest = new Manifest();
    }

    public static final class Slide {
        public final String id;
        public final Kind kind;
        public String eyebrow = "";
        public String title = "";
        public String subtitle = "";
        public String hero = "";
        public String heroLabel = "";
        public String copy = "";
        public boolean ai;
        public boolean privacySensitive;
        public int[] palette = {0xFF071422, 0xFF7565E8, 0xFFFFD38A};
        public int[] chart = new int[0];
        public int[] secondaryChart = new int[0];
        public final List<Metric> metrics = new ArrayList<>();
        public final List<Item> items = new ArrayList<>();
        public final List<String> chips = new ArrayList<>();
        public Visual visual;
        public Duet duet;
        public List<HobbyMatch> hobbyMatches = Collections.emptyList();
        public long durationMs;

        Slide(String id, Kind kind) { this.id = id; this.kind = kind; }

        public int visibleCharCount() {
            int n = length(title) + length(subtitle) + length(heroLabel) + length(copy);
            for (Metric m : metrics) n += length(m.label) + length(m.note);
            for (Item item : items) n += length(item.title) + length(item.subtitle);
            for (String chip : chips) n += length(chip);
            if (duet != null && duet.result != null) {
                for (IosgramWrappedSharedCode.Evidence e : duet.result.evidence) n += length(e.label) + length(e.detail);
            }
            return n;
        }
    }

    public static final class Deck {
        public final Facts facts;
        public final List<Slide> slides;
        public final String manifestKey;
        Deck(Facts facts, List<Slide> slides, String manifestKey) {
            this.facts = facts;
            this.slides = Collections.unmodifiableList(new ArrayList<>(slides));
            this.manifestKey = manifestKey;
        }
        public boolean isChannelStudio() { return facts.channel != null; }
    }

    public static final class Frame {
        public final Slide slide;
        public final long startMs;
        public final long durationMs;
        Frame(Slide slide, long startMs, long durationMs) {
            this.slide = slide; this.startMs = startMs; this.durationMs = durationMs;
        }
    }

    public static final class Timeline {
        public final List<Frame> frames;
        public final long totalMs;
        Timeline(List<Frame> frames, long totalMs) {
            this.frames = Collections.unmodifiableList(frames); this.totalMs = totalMs;
        }
        public Frame frameAt(long timeMs) {
            if (frames.isEmpty()) return null;
            long t = Math.max(0, Math.min(timeMs, totalMs - 1));
            for (Frame f : frames) if (t >= f.startMs && t < f.startMs + f.durationMs) return f;
            return frames.get(frames.size() - 1);
        }
    }

    private static final class Candidate {
        final Slide slide;
        final int order;
        final int priority;
        Candidate(Slide slide, int order, int priority) { this.slide = slide; this.order = order; this.priority = priority; }
    }

    public static Deck planPersonal(Facts f) {
        if (f == null) throw new IllegalArgumentException("facts");
        if (f.channel != null) return planChannel(f);
        List<Candidate> candidates = new ArrayList<>();
        final boolean hasActivity = hasPersonalActivity(f);
        if (f.sentMessages >= 20 || (f.sentMessages == 0 && hasActivity)) add(candidates, cover(f), 1, 120);
        else if (hasActivity) add(candidates, shortCover(f), 1, 120);
        if (hasActivity) add(candidates, numbers(f), 2, 98);
        if (coveredMonths(f.months) >= (isCurrentYear(f) ? 10 : 11)) add(candidates, months(f), 3, 80);
        if (f.sentMessages >= 100 && f.activeDays >= 20) add(candidates, rhythm(f), 4, 83);
        if (f.longestStreak >= 3 || f.busiestDayCount >= 20) add(candidates, streak(f), 5, 78);
        if (!f.people.isEmpty() || !f.groups.isEmpty()) add(candidates, circle(f), 6, 94);
        if (f.duet != null && f.duet.result != null && (f.duet.result.available
            || f.duet.result.myMessages + f.duet.result.peerMessages >= 20)) add(candidates, duet(f), 7, 99);
        if (!f.words.isEmpty() || !f.emoji.isEmpty() || f.laughs >= 8) add(candidates, language(f), 8, 86);
        if (f.topics.size() >= 2) add(candidates, interests(f), 9, 74);
        if (f.activityCoverageSufficient && !f.observedChannels.isEmpty()) add(candidates, attention(f), 9, 78);
        if (mediaTotal(f) >= 30 || f.storyCount >= 3) add(candidates, media(f), 10, 72);
        if (f.callsConnected >= 2 || f.callSeconds >= 300) add(candidates, calls(f), 10, 76);
        if (!f.tracks.isEmpty() || !f.artists.isEmpty() || !f.lifetimeTracks.isEmpty()) add(candidates, music(f), 11, 91);
        Slide branch = branch(f);
        if (branch != null) add(candidates, branch, 12, 67);
        if (f.wordsWritten >= 1000 || f.longestMessageChars >= 100 || f.longestCallSeconds >= 1800) {
            add(candidates, records(f), 13, 70);
        }

        if (f.manifest != null && f.manifest.fromAi) {
            int aiOrder = 0;
            for (VibeCard card : f.manifest.cards) {
                if (aiOrder >= MAX_AI_SCENES || card == null) break;
                Slide s = vibe(card, aiOrder++);
                add(candidates, s, 20 + aiOrder, aiOrder == 1 ? 93 : (aiOrder == 2 ? 82 : 69));
            }
            if (aiOrder < MAX_AI_SCENES && !empty(f.manifest.roast)) {
                Slide roast = new Slide("ai_roast", Kind.VIBE);
                roast.ai = true;
                roast.eyebrow = tr(f, "AI VIBE • ДРУЖЕСКИЙ РОСТ", "AI VIBE • FRIENDLY ROAST");
                roast.title = tr(f, "Твой секретный режим", "Your secret mode");
                roast.copy = f.manifest.roast;
                roast.visual = proceduralVisual("roast", f);
                roast.palette = roast.visual.palette;
                add(candidates, roast, 25, 69);
            }
        }
        if (f.sentMessages >= 100 && f.activeDays >= 20) add(candidates, portrait(f), 90, 64);
        if (hasActivity) add(candidates, finale(f), 100, 110);

        // Selection is evidence-prioritized, then restored to narrative order. Cover, Duet and finale survive overflow.
        List<Candidate> selected = select(candidates, MAX_SCENES);
        if (selected.isEmpty() && hasActivity) {
            add(candidates, shortCover(f), 0, 120);
            selected = select(candidates, 7);
        }
        List<Slide> slides = new ArrayList<>();
        for (Candidate c : selected) {
            c.slide.durationMs = adaptiveDurationMs(c.slide);
            slides.add(c.slide);
        }
        StringBuilder keyMaterial = new StringBuilder(f.year + ":" + f.sentMessages + ":" + f.wordsWritten + ":" + f.activeDays + ":"
            + (f.duet != null && f.duet.result != null ? f.duet.result.score + ":" + f.duet.result.myMessages + ":" + f.duet.result.peerMessages : "none")
            + ":" + (f.manifest != null ? f.manifest.model + ":" + f.manifest.variant + ":" + f.manifest.cards.size() : "local")
            + ":" + f.savedItems + ":" + f.callsConnected + ":" + f.callSeconds + ":" + f.storyCount + ":" + f.storyViews
            + ":" + f.allTime + ":" + f.storyArchiveKnown + ":" + f.storyArchiveComplete + ":" + f.completeYear + ":" + f.hasGaps
            + ":" + f.activityCollectorIntroducedAtMs + ":" + f.activityObservedDays + ":"
            + f.activityChannelOpens + ":" + f.activityPostImpressions + ":" + f.lifetimePlayerPlays
            + ":" + f.privacyMask + ":" + f.ru + ":" + f.timeZonePolicy + ":" + RENDERER_VERSION);
        // Aggregate totals alone do not identify the visible rankings.
        appendRankingKey(keyMaterial, f.observedChannels);
        appendRankingKey(keyMaterial, f.tracks);
        appendRankingKey(keyMaterial, f.artists);
        appendRankingKey(keyMaterial, f.lifetimeTracks);
        return new Deck(f, slides, IosgramWrappedSanitizer.sha256(keyMaterial.toString()));
    }

    private static void appendRankingKey(StringBuilder out, List<Item> items) {
        out.append('[');
        for (Item item : items) {
            final String id = item.id != null ? item.id : "";
            out.append(id.length()).append('.').append(id).append('/').append(item.value).append(';');
        }
        out.append(']');
    }

    private static boolean hasPersonalActivity(Facts f) {
        return isolatedActivityTotal(f) > 0 || !f.tracks.isEmpty() || !f.artists.isEmpty()
            || !f.lifetimeTracks.isEmpty() || f.activityCoverageSufficient && !f.observedChannels.isEmpty();
    }

    private static long isolatedActivityTotal(Facts f) {
        return Math.max(0, f.sentMessages) + Math.max(0, f.savedItems) + Math.max(0, f.callsConnected)
            + Math.max(0, f.storyCount) + Math.max(0, f.ownChannelPosts)
            + (f.activityCoverageSufficient ? Math.max(0, f.activityChannelOpens) + Math.max(0, f.activityPostImpressions) : 0);
    }

    private static List<Candidate> select(List<Candidate> candidates, int limit) {
        List<Candidate> sorted = new ArrayList<>(candidates);
        Collections.sort(sorted, (a, b) -> a.priority != b.priority ? Integer.compare(b.priority, a.priority) : Integer.compare(a.order, b.order));
        if (sorted.size() > limit) sorted = new ArrayList<>(sorted.subList(0, limit));
        Collections.sort(sorted, Comparator.comparingInt(a -> a.order));
        return sorted;
    }

    private static void add(List<Candidate> list, Slide s, int order, int priority) {
        if (s != null) list.add(new Candidate(s, order, priority));
    }

    private static Slide cover(Facts f) {
        Slide s = base(new Slide("cover", Kind.COVER), f, 0);
        s.eyebrow = f.allTime ? tr(f, "МОЙ TELEGRAM • ВСЁ ВРЕМЯ", "MY TELEGRAM • ALL TIME")
            : tr(f, "МОЙ ГОД В TELEGRAM", "MY YEAR IN TELEGRAM");
        s.title = !f.allTime && f.year > 0 ? String.valueOf(f.year) : tr(f, "Всё время", "All time");
        s.hero = fmt(f.sentMessages > 0 ? f.sentMessages : isolatedActivityTotal(f));
        s.heroLabel = f.sentMessages > 0 ? tr(f, "сообщений в твоём атласе", "messages in your atlas")
            : tr(f, "событий в твоём атласе", "events in your atlas");
        s.subtitle = f.manifest != null && !empty(f.manifest.coverTagline) ? f.manifest.coverTagline : localTagline(f);
        s.chips.add(f.rangeLabel);
        if (f.activeDays > 0) s.chips.add(fmt(f.activeDays) + tr(f, " активных дней", " active days"));
        return s;
    }

    private static Slide shortCover(Facts f) {
        Slide s = cover(f);
        s.title = tr(f, "Короткий год", "A short year");
        s.subtitle = tr(f, "Немного следов — зато все настоящие.", "A smaller trail — every bit of it real.");
        return s;
    }

    private static Slide numbers(Facts f) {
        Slide s = base(new Slide("numbers", Kind.NUMBERS), f, 1);
        s.eyebrow = tr(f, "ГОД В ЧИСЛАХ", "THE YEAR IN NUMBERS");
        s.title = tr(f, "След, который ты оставил(а)", "The trail you left");
        final boolean hasMessages = f.sentMessages > 0;
        s.hero = fmt(hasMessages ? f.sentMessages : isolatedActivityTotal(f));
        s.heroLabel = hasMessages ? tr(f, "исходящих сообщений", "sent messages")
            : tr(f, "изолированных событий года", "separate activity events this year");
        if (hasMessages) {
            s.metrics.add(new Metric(fmt(f.wordsWritten), tr(f, "слов", "words"), tr(f, "в личных чатах и группах", "in DMs and groups")));
            s.metrics.add(new Metric(fmt(f.activeDays), tr(f, "активных дней", "active days"), tr(f, "по отправленным сообщениям", "days with sent messages")));
            s.metrics.add(new Metric(fmt(f.people.size()), tr(f, "людей в круге", "people in your circle"), tr(f, "в покрытой истории", "in covered history")));
            if (f.replies > 0) s.metrics.add(new Metric(fmt(f.replies), tr(f, "ответов", "replies"), tr(f, "связанных реплик", "linked replies")));
            else if (f.ownChannelPosts > 0) s.metrics.add(new Metric(fmt(f.ownChannelPosts), tr(f, "постов в своих каналах", "own-channel posts"), tr(f, "отдельно от личных чатов", "kept separate from DMs")));
        } else {
            if (f.savedItems > 0) s.metrics.add(new Metric(fmt(f.savedItems), tr(f, "в Избранном", "Saved Messages"), tr(f, "не личные сообщения", "not counted as chat messages")));
            if (f.callsConnected > 0) s.metrics.add(new Metric(fmt(f.callsConnected), tr(f, "состоявшихся звонков", "connected calls"), duration(f.callSeconds, f)));
            if (f.storyCount > 0) s.metrics.add(new Metric(fmt(f.storyCount), tr(f, "архивных Stories", "archived Stories"), fmt(f.storyViews) + tr(f, " просмотров", " views")));
            if (f.ownChannelPosts > 0) s.metrics.add(new Metric(fmt(f.ownChannelPosts), tr(f, "постов в своих каналах", "own-channel posts"), tr(f, "отдельная студия", "separate studio")));
        }
        // Separate activity tokens never add to the sent-message hero or people ranking.
        if (hasMessages && f.callsConnected > 0) s.chips.add(fmt(f.callsConnected) + tr(f, " звонков • ", " calls • ") + duration(f.callSeconds, f));
        if (hasMessages && f.storyCount > 0) s.chips.add(fmt(f.storyCount) + tr(f, " архивных Stories", " archived Stories"));
        if (hasMessages && f.savedItems > 0) s.chips.add(fmt(f.savedItems) + tr(f, " в Избранном", " in Saved Messages"));
        s.copy = f.coverageLabel;
        return s;
    }

    private static Slide months(Facts f) {
        Slide s = base(new Slide("months", Kind.MONTHS), f, 2);
        s.eyebrow = tr(f, "12 ВСПЫШЕК ГОДА", "12 FLASHES OF THE YEAR");
        s.title = tr(f, "У года был свой пульс", "Your year had a pulse");
        s.chart = f.months.clone();
        String[] ru = {"январь","февраль","март","апрель","май","июнь","июль","август","сентябрь","октябрь","ноябрь","декабрь"};
        String[] en = {"January","February","March","April","May","June","July","August","September","October","November","December"};
        int peak = clampIndex(f.peakMonth >= 0 ? f.peakMonth : maxIndex(f.months), 12);
        s.hero = f.months[peak] > 0 ? (f.ru ? ru[peak] : en[peak]) : "—";
        s.heroLabel = f.months[peak] > 0 ? fmt(f.months[peak]) + tr(f, " сообщений в абсолютном пике", " messages at the absolute peak") : "";
        int h1 = sum(f.months, 0, 6), h2 = sum(f.months, 6, 12);
        s.copy = h1 == 0 && h2 == 0 ? "" : (h2 > h1 * 1.2
            ? tr(f, "Вторая половина года набрала ход: ", "The second half picked up speed: ") + fmt(h2) + tr(f, " против ", " vs ") + fmt(h1) + tr(f, " в первой.", " in the first.")
            : h1 > h2 * 1.2 ? tr(f, "Самая плотная часть пришлась на первую половину года.", "Your densest stretch was the first half of the year.")
            : tr(f, "Первая и вторая половины оказались неожиданно ровными по темпу.", "Both halves of your year kept a remarkably even pace."));
        return s;
    }

    private static Slide rhythm(Facts f) {
        Slide s = base(new Slide("rhythm", Kind.RHYTHM), f, 3);
        s.eyebrow = tr(f, "ТВОИ ЧАСЫ", "YOUR HOURS");
        s.title = f.manifest != null && !empty(f.manifest.rhythmName) ? f.manifest.rhythmName
            : (f.nightMessages * 3 > f.sentMessages ? tr(f, "Ночной навигатор", "Night navigator") : tr(f, "Ритм твоих сообщений", "Your message rhythm"));
        s.chart = f.hours.clone();
        s.secondaryChart = f.weekdays.clone();
        int peak = clampIndex(f.peakHour >= 0 ? f.peakHour : maxIndex(f.hours), 24);
        s.hero = String.format(Locale.ROOT, "%02d:00–%02d:00", peak, (peak + 1) % 24);
        s.heroLabel = tr(f, "самый активный час", "your busiest hour");
        s.metrics.add(new Metric(pct(f.nightMessages, f.sentMessages), tr(f, "ночью • 00–06", "at night • 00–06"), fmt(f.nightMessages)));
        s.metrics.add(new Metric(pct(f.weekendMessages, f.sentMessages), tr(f, "в выходные", "on weekends"), fmt(f.weekendMessages)));
        s.visual = proceduralVisual("rhythm", f);
        return s;
    }

    private static Slide streak(Facts f) {
        Slide s = base(new Slide("streak", Kind.STREAK), f, 4);
        s.eyebrow = tr(f, "ОГОНЬ И ПАУЗЫ", "STREAKS AND PAUSES");
        s.title = tr(f, "Когда разговор не угасал", "When the conversation kept glowing");
        s.hero = fmt(f.longestStreak);
        s.heroLabel = tr(f, plural(f, "день подряд", "дня подряд", "дней подряд", f.longestStreak), plural(f, "day streak", "day streak", "day streak", f.longestStreak));
        if (f.busiestDayCount > 0) s.metrics.add(new Metric(fmt(f.busiestDayCount), tr(f, "в самый плотный день", "on your busiest day"), f.busiestDayLabel));
        if (f.currentStreak > 0) s.metrics.add(new Metric(fmt(f.currentStreak), tr(f, "текущая серия", "current streak"), tr(f, "по отправленным дням", "sent-day streak")));
        return s;
    }

    private static Slide circle(Facts f) {
        Slide s = base(new Slide("circle", Kind.CIRCLE), f, 5);
        s.privacySensitive = true;
        s.eyebrow = tr(f, "БЛИЖНИЙ КРУГ", "CLOSE CIRCLE");
        s.title = tr(f, "Люди и пространства года", "Your people and spaces");
        if (!f.people.isEmpty()) {
            Item top = f.people.get(0);
            s.hero = mask(f, top.title, tr(f, "Твой человек №1", "Your person #1"));
            s.heroLabel = fmt(top.value) + tr(f, " исходящих сообщений", " sent messages");
        }
        for (int i = 0; i < Math.min(3, f.people.size()); i++) {
            final Item person = f.people.get(i);
            final String fallback = tr(f, "Диалог №" + (i + 1), "Chat #" + (i + 1));
            s.items.add(new Item(person.id, mask(f, person.title, fallback), person.value, person.subtitle));
        }
        if (!f.groups.isEmpty()) s.chips.add(tr(f, "Группа года: ", "Group of the year: ") + mask(f, f.groups.get(0).title, tr(f, "твоя группа", "your group")) + " • " + fmt(f.groups.get(0).value));
        if (!f.channels.isEmpty()) s.chips.add(tr(f, "Канал взаимодействий: ", "Interaction channel: ") + mask(f, f.channels.get(0).title, tr(f, "твой канал", "your channel")));
        return s;
    }

    private static Slide duet(Facts f) {
        Duet d = f.duet;
        IosgramWrappedSharedCode.Result r = d.result;
        Slide s = base(new Slide("duet_" + d.dialogId, Kind.DUET), f, 6);
        s.privacySensitive = true;
        s.duet = d;
        s.hobbyMatches = f.manifest != null ? f.manifest.hobbyMatches : Collections.<HobbyMatch>emptyList();
        s.eyebrow = tr(f, "ВАШ ОБЩИЙ КОД", "YOUR SHARED CODE");
        s.title = tr(f, "Ты × ", "You × ") + mask(f, d.peerName, tr(f, "твой человек", "your person"));
        if (r.available) {
            s.hero = "~" + r.score + "%";
            s.heroLabel = tr(f, "Совместимость • ", "Compatibility • ") + r.verdict(f.ru);
            s.metrics.add(new Metric(r.interests + "%", tr(f, "интересы", "interests"), "45%"));
            s.metrics.add(new Metric(r.phrases + "%", tr(f, "фразы", "phrases"), "25%"));
            s.metrics.add(new Metric(r.media + "%", tr(f, "медиа", "media"), "20%"));
            s.metrics.add(new Metric(r.rhythm + "%", tr(f, "ритм", "rhythm"), "10%"));
            int count = 0;
            for (IosgramWrappedSharedCode.Evidence e : r.evidence) {
                if ("rhythm".equals(e.kind)) continue;
                s.chips.add(e.label);
                if (++count >= 5) break;
            }
            for (HobbyMatch hm : s.hobbyMatches) {
                if (s.chips.size() >= 6) break;
                s.chips.add(tr(f, "Похоже: ", "Similar: ") + hm.label);
            }
            s.copy = r.completeHistory && !d.semanticSampled
                ? fmt(r.myMessages + r.peerMessages) + tr(f, " сообщений • ", " messages • ") + fmt(r.activeDays) + tr(f, " активных дней", " active days")
                : tr(f, "По покрытой двусторонней истории • ", "From covered two-sided history • ") + fmt(r.activeDays) + tr(f, " активных дней", " active days");
        } else {
            s.hero = tr(f, "Пока без %", "No % yet");
            s.heroLabel = tr(f, "конкретные факты уже здесь", "the concrete facts are here");
            s.metrics.add(new Metric(fmt(r.myMessages), tr(f, "твоих сообщений", "your messages"), tr(f, "нужно ≥50", "need ≥50")));
            s.metrics.add(new Metric(fmt(r.peerMessages), tr(f, "ответов собеседника", "their messages"), tr(f, "нужно ≥50", "need ≥50")));
            s.metrics.add(new Metric(fmt(r.activeDays), tr(f, "активных дней", "active days"), tr(f, "нужно ≥15", "need ≥15")));
            s.copy = unavailableReason(f, r.reason);
        }
        return s;
    }

    private static Slide language(Facts f) {
        Slide s = base(new Slide("language", Kind.LANGUAGE), f, 7);
        s.eyebrow = tr(f, "ЯЗЫК ГОДА", "LANGUAGE OF THE YEAR");
        s.title = tr(f, "Слова, которые звучали по-твоему", "The words that sounded like you");
        if (!f.words.isEmpty()) {
            s.hero = "«" + f.words.get(0).title + "»";
            s.heroLabel = fmt(f.words.get(0).value) + tr(f, " повторений в твоих сообщениях", " uses in your messages");
            s.items.addAll(f.words.subList(0, Math.min(6, f.words.size())));
        } else if (f.duet != null && f.duet.result != null) {
            for (IosgramWrappedSharedCode.Evidence e : f.duet.result.evidence) {
                if (e.kind.contains("phrase")) s.chips.add(e.label);
            }
            if (!s.chips.isEmpty()) s.hero = s.chips.get(0);
        }
        for (Item e : f.emoji.subList(0, Math.min(5, f.emoji.size()))) s.chips.add(e.title + " " + fmt(e.value));
        if (f.laughs > 0) s.metrics.add(new Metric(fmt(f.laughs), tr(f, "сообщений со смехом", "messages with laughter"), tr(f, "локальные варианты смеха и emoji", "local laughter and emoji")));
        return s;
    }

    private static Slide interests(Facts f) {
        Slide s = base(new Slide("interests", Kind.INTERESTS), f, 8);
        s.eyebrow = tr(f, "КАРТА ИНТЕРЕСОВ", "INTEREST MAP");
        s.title = tr(f, "Что притягивало внимание", "What pulled your attention");
        s.items.addAll(f.topics.subList(0, Math.min(5, f.topics.size())));
        if (!s.items.isEmpty()) {
            s.hero = s.items.get(0).title;
            s.heroLabel = tr(f, "главная линия года", "your leading thread");
        }
        if (f.duet != null && f.duet.result != null) {
            for (IosgramWrappedSharedCode.Evidence e : f.duet.result.evidence) {
                if ("interest".equals(e.kind) && s.chips.size() < 4) s.chips.add(e.label);
            }
        }
        s.visual = proceduralVisual("interests", f);
        return s;
    }

    private static Slide attention(Facts f) {
        Slide s = base(new Slide("attention_" + f.activityCollectorIntroducedAtMs, Kind.ATTENTION), f, 9);
        s.privacySensitive = true;
        final String since = observedSince(f);
        s.eyebrow = tr(f, "НАБЛЮДАЕМОЕ ВНИМАНИЕ • С " + since, "OBSERVED ATTENTION • SINCE " + since);
        s.title = tr(f, "Куда уходило внимание", "Where your attention went");
        final Item top = f.observedChannels.get(0);
        s.hero = mask(f, top.title, tr(f, "Канал №1", "Channel #1"));
        s.heroLabel = tr(f, "лидер foreground-наблюдений", "leading foreground observation");
        s.metrics.add(new Metric(fmt(f.activityObservedDays), tr(f, "дней с наблюдениями", "observed days"), tr(f, "не весь год", "not the whole year")));
        s.metrics.add(new Metric(fmt(f.activityChannelOpens), tr(f, "открытий каналов", "channel opens"), tr(f, "≥1 сек. foreground", "≥1s foreground")));
        if (f.activityPostImpressions > 0) s.metrics.add(new Metric(fmt(f.activityPostImpressions),
            tr(f, "видимых постов", "visible post impressions"), tr(f, "≥2 сек. и ≥50%", "≥2s and ≥50% visible")));
        for (int i = 0; i < Math.min(5, f.observedChannels.size()); i++) {
            final Item item = f.observedChannels.get(i);
            s.items.add(new Item(item.id, mask(f, item.title, tr(f, "Канал №" + (i + 1), "Channel #" + (i + 1))),
                item.value, item.subtitle));
        }
        s.copy = tr(f, "Только реальные foreground-открытия и видимые посты начиная с " + since
                + ". Месяцы до появления collector и время чтения не экстраполируются.",
            "Only actual foreground opens and visible post impressions since " + since
                + ". Months before the collector and reading time are never extrapolated.");
        s.visual = proceduralVisual("attention", f);
        return s;
    }

    private static String observedSince(Facts f) {
        if (f.activityCollectorIntroducedAtMs <= 0L) return "—";
        final java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
        format.setTimeZone(IosgramWrappedTimePolicy.zone(f.timeZonePolicy));
        return format.format(new java.util.Date(f.activityCollectorIntroducedAtMs));
    }

    private static Slide media(Facts f) {
        Slide s = base(new Slide("media", Kind.MEDIA), f, 9);
        s.eyebrow = tr(f, "ГОЛОС, КАДРЫ И STORIES", "VOICE, FRAMES AND STORIES");
        s.title = tr(f, "Не только текстом", "More than words");
        final int mediaCount = mediaTotal(f);
        s.hero = fmt(mediaCount > 0 ? mediaCount : f.storyCount);
        s.heroLabel = mediaCount > 0 ? tr(f, "медиаследов в твоих сообщениях", "media signals in your messages")
            : tr(f, "собственных Stories в архиве", "of your own Stories in the archive");
        if (f.photos > 0) s.metrics.add(new Metric(fmt(f.photos), tr(f, "фото в сообщениях", "photos in messages"), ""));
        if (f.videos + f.gifs > 0) s.metrics.add(new Metric(fmt(f.videos + f.gifs), tr(f, "видео и GIF", "videos and GIFs"), ""));
        if (f.voiceCount + f.roundCount > 0) s.metrics.add(new Metric(fmt(f.voiceSeconds / 60), tr(f, "минут голоса и кружков", "minutes of voice and rounds"), fmt(f.voiceCount + f.roundCount)));
        if (f.storyCount > 0) {
            s.metrics.add(new Metric(fmt(f.storyCount), tr(f, "архивных Stories", "archived Stories"),
                f.storyPhotos + tr(f, " фото • ", " photo • ") + f.storyVideos + tr(f, " видео", " video")));
            if (f.storyViews > 0) s.chips.add(fmt(f.storyViews) + tr(f, " просмотров Stories", " Story views"));
            if (f.storyMusicCount > 0) s.chips.add(fmt(f.storyMusicCount) + tr(f, " Stories с музыкой", " Stories with music"));
            if (f.allTime) s.copy = tr(f,
                "Stories показаны только по синхронизированным годам собственного архива; непроверенные годы не достраиваются, защищённые медиа не экспортируются.",
                "Stories include only synced years of your own archive. Unscanned years are never inferred, and protected media is never exported.");
            else if (!f.storyArchiveComplete) s.copy = tr(f,
                "Stories показаны только по фактически собранным страницам собственного архива; защищённые медиа не экспортируются.",
                "Stories include only collected pages of your own archive; protected media is never exported.");
        }
        if (f.stickers > 0) {
            if (f.storyCount == 0 && s.metrics.size() < 4) s.metrics.add(new Metric(fmt(f.stickers), tr(f, "стикеров", "stickers"), ""));
            else s.chips.add(fmt(f.stickers) + tr(f, " стикеров", " stickers"));
        }
        return s;
    }

    private static Slide calls(Facts f) {
        Slide s = base(new Slide("calls", Kind.RECORDS), f, 10);
        s.eyebrow = tr(f, "ГОЛОСОМ И ВИДЕО", "VOICE AND VIDEO CALLS");
        s.title = tr(f, "Разговоры длиннее сообщений", "Conversations beyond messages");
        s.hero = duration(f.callSeconds, f);
        s.heroLabel = tr(f, "в состоявшихся звонках", "in connected calls");
        s.metrics.add(new Metric(fmt(f.callsConnected), tr(f, "состоявшихся", "connected"), tr(f, "service call history", "service call history")));
        if (f.videoCalls > 0) s.metrics.add(new Metric(fmt(f.videoCalls), tr(f, "видеозвонков", "video calls"), ""));
        if (f.callsMissed > 0) s.metrics.add(new Metric(fmt(f.callsMissed), tr(f, "пропущенных / занято", "missed / busy"), tr(f, "не добавляются к сообщениям", "never added to messages")));
        if (f.longestCallSeconds > 0) s.metrics.add(new Metric(duration(f.longestCallSeconds, f), tr(f, "самый долгий", "longest call"),
            mask(f, f.longestCallPeer, tr(f, "личный звонок", "private call"))));
        s.copy = f.callCoverageTotal > f.callCoverageDone
            ? tr(f, "Покрытие звонков: ", "Call coverage: ") + f.callCoverageDone + "/" + f.callCoverageTotal
                + tr(f, " диалогов; показаны только сохранённые service events.", " dialogs; only preserved service events are shown.")
            : tr(f, "По сохранённым phone-call service events в покрытой истории; текстовые totals не затрагиваются.",
                "From preserved phone-call service events in covered history; text totals are unaffected.");
        return s;
    }

    private static Slide music(Facts f) {
        Slide s = base(new Slide("music", Kind.MUSIC), f, 10);
        s.eyebrow = f.allTime ? tr(f, "МУЗЫКА • ВСЁ ВРЕМЯ", "MUSIC • ALL TIME")
            : tr(f, "САУНДТРЕК ГОДА", "SOUNDTRACK OF THE YEAR");
        s.title = f.allTime ? tr(f, "То, что играло все эти годы", "What played through the years")
            : tr(f, "То, что играло рядом", "What played alongside your year");
        if (!f.tracks.isEmpty()) {
            s.hero = f.tracks.get(0).title;
            s.heroLabel = f.tracks.get(0).subtitle;
            s.items.addAll(f.tracks.subList(0, Math.min(3, f.tracks.size())));
        } else if (!f.artists.isEmpty()) {
            s.hero = f.artists.get(0).title;
            s.heroLabel = f.artists.get(0).subtitle;
            s.items.addAll(f.artists.subList(0, Math.min(3, f.artists.size())));
        } else {
            s.hero = fmt(f.lifetimePlayerPlays);
            s.heroLabel = tr(f, "бездатных запусков за всё время", "undated all-time plays");
            s.items.addAll(f.lifetimeTracks.subList(0, Math.min(3, f.lifetimeTracks.size())));
        }
        if (f.musicListenedSeconds >= 60) {
            long minutes = f.musicListenedSeconds / 60L;
            s.metrics.add(new Metric(minutes >= 60 ? (minutes / 60L) + tr(f, " ч ", " h ") + (minutes % 60L) + tr(f, " мин", " min") : minutes + tr(f, " мин", " min"),
                tr(f, "фактически слушал с audio focus", "actually listened with audio focus"), tr(f, "без пауз, seek и WRAPPED_PREVIEW", "excluding pauses, seeks and WRAPPED_PREVIEW")));
        }
        if (f.lifetimePlayerPlays > 0) {
            if (!f.tracks.isEmpty() || !f.artists.isEmpty()) {
                s.metrics.add(new Metric(fmt(f.lifetimePlayerPlays), tr(f, "запусков в плеере за всё время", "all-time player plays"),
                    tr(f, "бездатный snapshot вне рейтинга периода", "undated snapshot outside the period ranking")));
            }
            s.copy = tr(f, "Бездатные lifetime-запуски показаны отдельно после вычета всех датированных прослушиваний и не влияют на рейтинг периода.",
                "Undated lifetime plays are shown separately after subtracting every dated listen and never affect the period ranking.");
        }
        s.visual = proceduralVisual("music", f);
        return s;
    }

    private static Slide branch(Facts f) {
        String best = "";
        double bestStrength = 0.0;
        // Strict > keeps deterministic tie order while comparing each branch against its own evidence gate.
        if (f.ownChannelPosts >= 10) { best = "creator"; bestStrength = f.ownChannelPosts / 10.0; }
        final double curator = (f.links + f.files) / 10.0;
        if ((f.links >= 10 || f.files >= 10) && curator > bestStrength) { best = "curator"; bestStrength = curator; }
        final double saver = f.savedItems / 10.0;
        if (f.savedItems >= 10 && saver > bestStrength) { best = "saver"; bestStrength = saver; }
        final double stories = f.storyCount / 5.0;
        if (f.storyCount >= 5 && stories > bestStrength) best = "stories";

        if ("creator".equals(best)) {
            Slide s = base(new Slide("creator", Kind.BRANCH), f, 11);
            s.eyebrow = tr(f, "ВЕТКА • CREATOR", "BRANCH • CREATOR");
            s.title = tr(f, "У тебя была своя сцена", "You had a stage of your own");
            s.hero = fmt(f.ownChannelPosts);
            s.heroLabel = tr(f, "постов в собственных каналах", "posts in your own channels");
            if (f.ownChannelViews > 0) s.metrics.add(new Metric(fmt(f.ownChannelViews), tr(f, "просмотров постов", "post views"), tr(f, "по доступным снапшотам", "from available snapshots")));
            s.copy = tr(f, "Channel Studio соберёт отдельный атлас автора — без смешения с личной перепиской.", "Channel Studio builds a separate creator atlas without mixing it with private chats.");
            return s;
        }
        if ("saver".equals(best)) {
            Slide s = base(new Slide("saver", Kind.BRANCH), f, 11);
            s.eyebrow = tr(f, "ВЕТКА • SAVER", "BRANCH • SAVER");
            s.title = tr(f, "Архив для будущего себя", "An archive for your future self");
            s.hero = fmt(f.savedItems);
            s.heroLabel = tr(f, "сохранено в Избранном", "items kept in Saved Messages");
            s.metrics.add(new Metric(fmt(f.savedForwards), tr(f, "пересланных находок", "forwarded finds"), ""));
            s.metrics.add(new Metric(fmt(f.savedMedia), tr(f, "собственных медиа и заметок с медиа", "own media items"), ""));
            s.copy = tr(f, "Избранное — отдельная ветка: оно не раздувает отправленные сообщения и не становится собеседником №1.",
                "Saved Messages is a separate branch: it never inflates sent messages or becomes person number one.");
            return s;
        }
        if ("stories".equals(best)) {
            Slide s = base(new Slide("stories", Kind.BRANCH), f, 11);
            s.eyebrow = tr(f, "ВЕТКА • STORIES", "BRANCH • STORIES");
            s.title = tr(f, "Год в кадрах", "A year in frames");
            s.hero = fmt(f.storyCount);
            s.heroLabel = tr(f, "собственных Stories в архиве", "of your own Stories in the archive");
            s.metrics.add(new Metric(fmt(f.storyViews), tr(f, "просмотров", "views"), ""));
            s.metrics.add(new Metric(f.storyPhotos + " / " + f.storyVideos, tr(f, "фото / видео", "photo / video"), ""));
            if (f.storyMusicCount > 0) s.metrics.add(new Metric(fmt(f.storyMusicCount), tr(f, "с музыкой", "with music"), ""));
            s.copy = f.allTime
                ? tr(f, "По синхронизированным диапазонам собственного архива Stories; непроверенные годы, чужой кэш и protected media не используются.",
                    "From synced ranges of your own Story archive. Unscanned years are never inferred; foreign cache and protected media are not used.")
                : f.storyArchiveComplete
                    ? tr(f, "Собственный архив Stories за этот год собран полностью; чужой недавний кэш и protected media не используются.",
                        "Your own Story archive for this year is complete; foreign recent cache and protected media are not used.")
                    : tr(f, "По собранной части собственного архива Stories; пробелы не достраиваются.",
                        "From the collected part of your own Story archive; gaps are never inferred.");
            return s;
        }
        if ("curator".equals(best)) {
            Slide s = base(new Slide("curator", Kind.BRANCH), f, 11);
            s.eyebrow = tr(f, "ВЕТКА • CURATOR", "BRANCH • CURATOR");
            s.title = tr(f, "Человек-закладка", "The human bookmark");
            s.hero = fmt(f.links + f.files);
            s.heroLabel = tr(f, "ссылок и файлов, которыми ты поделился(ась)", "links and files you shared");
            s.metrics.add(new Metric(fmt(f.links), tr(f, "ссылок", "links"), ""));
            s.metrics.add(new Metric(fmt(f.files), tr(f, "файлов", "files"), ""));
            return s;
        }
        return null;
    }

    private static Slide records(Facts f) {
        Slide s = base(new Slide("records", Kind.RECORDS), f, 12);
        s.eyebrow = tr(f, "РЕКОРДЫ И МАСШТАБ", "RECORDS AND SCALE");
        s.title = tr(f, "Строки складывались в историю", "Lines became a story");
        if (f.wordsWritten >= 1000) {
            s.hero = fmt(f.wordsWritten);
            s.heroLabel = tr(f, "слов — примерно ", "words — roughly ") + fmt(Math.max(1, f.wordsWritten / 450)) + tr(f, " книжных страниц", " book pages");
        } else if (f.longestMessageChars >= 16) {
            s.hero = fmt(f.longestMessageChars);
            s.heroLabel = tr(f, "символов — реальный рекорд сообщения", "characters — your actual message record");
        } else {
            s.hero = duration(f.longestCallSeconds, f);
            s.heroLabel = tr(f, "— реальный рекорд звонка", "— your actual longest call");
        }
        if (f.longestMessageChars >= 16) s.metrics.add(new Metric(fmt(f.longestMessageChars), tr(f, "символов в самом длинном", "characters in your longest"), mask(f, f.longestMessageChat, tr(f, "личный чат", "private chat"))));
        if (f.longestCallSeconds > 0) s.metrics.add(new Metric(duration(f.longestCallSeconds, f), tr(f, "самый долгий звонок", "longest call"), mask(f, f.longestCallPeer, tr(f, "личный звонок", "private call"))));
        if (!empty(f.firstMessageChat)) s.copy = tr(f, "Первый след года — в чате ", "Your first trace of the year was in ") + mask(f, f.firstMessageChat, tr(f, "личном чате", "a private chat")) + ".";
        return s;
    }

    private static Slide vibe(VibeCard card, int index) {
        Slide s = new Slide("ai_" + card.kind + "_" + index, Kind.VIBE);
        s.ai = true;
        s.eyebrow = "AI VIBE • " + card.kind.toUpperCase(Locale.ROOT);
        s.title = card.title;
        s.copy = card.copy;
        s.visual = card.visual;
        if (card.visual != null) s.palette = card.visual.palette;
        s.chips.addAll(card.evidence);
        return s;
    }

    private static Slide portrait(Facts f) {
        Slide s = base(new Slide("portrait", Kind.PORTRAIT), f, 13);
        s.eyebrow = tr(f, "ПОРТРЕТ СТИЛЯ • УСЛОВНЫЙ 2027", "STYLE PORTRAIT • CONDITIONAL 2027");
        s.title = f.manifest != null && !empty(f.manifest.portraitTitle) ? f.manifest.portraitTitle : tr(f, "Твой стиль по цифрам", "Your style in numbers");
        int consistency = Math.round(100f * Math.min(1f, f.activeDays / 240f));
        int night = Math.round(100f * Math.min(1f, (float) f.nightMessages / Math.max(1, f.sentMessages) / 0.4f));
        int social = Math.round(100f * Math.min(1f, f.people.size() / 12f));
        int expressive = Math.round(100f * Math.min(1f, (float) (f.stickers + f.gifs + f.laughs) / Math.max(1, f.sentMessages) / 0.35f));
        int dialogue = Math.round(100f * Math.min(1f, (float) (f.replies + f.questions) / Math.max(1, f.sentMessages) / 0.45f));
        s.chart = new int[]{consistency, night, social, expressive, dialogue};
        s.copy = tr(f, "Пять осей ниже — наблюдаемые пропорции, а не диагноз личности. На 2027-й можно перенести только тот ритм, который захочется сохранить.", "These five axes are observed proportions, not a personality diagnosis. Carry into 2027 only the rhythm you want to keep.");
        return s;
    }

    private static Slide finale(Facts f) {
        Slide s = base(new Slide("finale", Kind.FINALE), f, 14);
        s.eyebrow = tr(f, "ОТКРЫТКА ГОДА", "YEAR POSTCARD");
        s.title = !f.allTime && f.year > 0 ? tr(f, "Твой ", "Your ") + f.year + tr(f, " — в одном атласе", " — in one atlas")
            : f.allTime ? tr(f, "Всё время — в одном атласе", "All time — in one atlas") : tr(f, "Твой атлас", "Your atlas");
        if (f.sentMessages > 0) s.metrics.add(new Metric(fmt(f.sentMessages), tr(f, "сообщений", "messages"), ""));
        if (f.activeDays > 0) s.metrics.add(new Metric(fmt(f.activeDays), tr(f, "активных дней", "active days"), ""));
        if (f.sentMessages == 0 && f.storyCount > 0) s.metrics.add(new Metric(fmt(f.storyCount), tr(f, "архивных Stories", "archived Stories"), ""));
        else if (f.sentMessages == 0 && f.callsConnected > 0) s.metrics.add(new Metric(duration(f.callSeconds, f), tr(f, "в звонках", "in calls"), ""));
        else if (f.sentMessages == 0 && f.savedItems > 0) s.metrics.add(new Metric(fmt(f.savedItems), tr(f, "в Избранном", "in Saved Messages"), ""));
        if (!f.people.isEmpty()) s.metrics.add(new Metric(mask(f, f.people.get(0).title, "№1"), tr(f, "главный диалог", "top dialog"), ""));
        if (!f.tracks.isEmpty()) s.metrics.add(new Metric(f.tracks.get(0).title, tr(f, "саундтрек", "soundtrack"), ""));
        else if (f.duet != null && f.duet.result != null && f.duet.result.available) s.metrics.add(new Metric("~" + f.duet.result.score + "%", tr(f, "общий код", "shared code"), ""));
        s.copy = tr(f, "Сохрани сцену, собери Reel со своей музыкой или поделись открыткой.", "Save a scene, cut a Reel with your own music, or share the postcard.");
        return s;
    }

    /** 5–8 scene Channel Studio driven by robust per-post facts, never private-chat aggregates. */
    private static Deck planChannel(Facts f) {
        Channel c = f.channel;
        List<Slide> slides = new ArrayList<>();
        Slide cover = base(new Slide("channel_cover", Kind.CHANNEL_COVER), f, 1);
        cover.eyebrow = f.allTime ? tr(f, "CHANNEL STUDIO • ВСЁ ВРЕМЯ", "CHANNEL STUDIO • ALL TIME")
            : "CHANNEL STUDIO • " + f.year;
        cover.title = mask(f, c.title, tr(f, "Твой канал", "Your channel"));
        cover.hero = fmt(c.posts); cover.heroLabel = tr(f, "публикаций за период", "posts in this period");
        cover.subtitle = tr(f, "Редакционный атлас твоего канала", "Your channel’s editorial atlas");
        cover.copy = f.coverageLabel;
        cover.chips.add(f.rangeLabel);
        if (c.has24hSnapshots) cover.chips.add(tr(f, "точные +24h: ", "on-time +24h: ") + c.snapshots24h);
        if (c.has7dSnapshots) cover.chips.add(tr(f, "точные +7d: ", "on-time +7d: ") + c.snapshots7d);
        slides.add(cover);

        Slide output = base(new Slide("channel_output", Kind.CHANNEL_OUTPUT), f, 2);
        output.eyebrow = tr(f, "РЕДАКЦИОННЫЙ ПУЛЬС", "EDITORIAL PULSE");
        output.title = tr(f, "Объём и устойчивый темп", "Volume and a sustainable cadence");
        output.hero = fmt(c.words); output.heroLabel = tr(f, "слов в постах канала", "words in channel posts");
        output.chart = f.months.clone();
        output.metrics.add(new Metric(fmt(c.posts), tr(f, "постов", "posts"), ""));
        output.metrics.add(new Metric(c.posts > 0 ? fmt(c.chars / c.posts) : "—", tr(f, "символов на пост • среднее", "characters per post • mean"), ""));
        if (c.activeWeeks > 0) output.metrics.add(new Metric(rate(c.posts * 1.0 / c.activeWeeks), tr(f, "постов / активную неделю", "posts / active week"), c.activeWeeks + "/" + c.calendarWeeks + tr(f, " недель", " weeks")));
        if (c.longestWeeklyStreak >= 2) output.copy = tr(f, "Самая длинная серия без паузы — ", "Longest active-week streak: ") + c.longestWeeklyStreak + tr(f, " нед. подряд.", " weeks.");
        slides.add(output);

        if (c.posts >= 5 && c.medianViews >= 0) {
            Slide reach = base(new Slide("channel_reach", Kind.CHANNEL_REACH), f, 3);
            reach.eyebrow = tr(f, "ОХВАТ БЕЗ ЭФФЕКТА ОДНОГО ХИТА", "REACH BEYOND ONE VIRAL HIT");
            reach.title = tr(f, "Как выглядит типичный пост", "What a typical post really reaches");
            reach.hero = fmt(c.medianViews); reach.heroLabel = tr(f, "медиана просмотров", "median post views");
            reach.metrics.add(new Metric(fmt(c.p25Views), "P25", tr(f, "нижний квартиль", "lower quartile")));
            reach.metrics.add(new Metric(fmt(c.p75Views), "P75", tr(f, "верхний квартиль", "upper quartile")));
            reach.metrics.add(new Metric(fmt(c.views), tr(f, "сумма просмотров", "total views"), tr(f, "не медиана", "kept distinct from median")));
            reach.copy = tr(f, "Медиана и квартили посчитаны по отдельным постам с просмотрами; вирусный выброс не подменяет обычный охват.", "Median and quartiles use individual viewed posts; a viral outlier never substitutes for everyday reach.");
            slides.add(reach);
        }

        if (c.posts >= 5 && (c.medianReactionsPer1k >= 0 || c.mediaViewsN >= 5 || c.textViewsN >= 5)) {
            Slide response = base(new Slide("channel_response", Kind.CHANNEL_ENGAGEMENT), f, 4);
            response.eyebrow = tr(f, "ЖИВОЙ ОТКЛИК", "AUDIENCE RESPONSE");
            response.title = tr(f, "Не только просмотры", "More than a scroll-past");
            if (c.medianReactionsPer1k >= 0) {
                response.hero = rate(c.medianReactionsPer1k); response.heroLabel = tr(f, "реакций на 1 000 просмотров • медиана", "reactions per 1,000 views • median");
                if (c.medianCommentsPer1k >= 0) response.metrics.add(new Metric(rate(c.medianCommentsPer1k), tr(f, "комментариев / 1k", "comments / 1k"), tr(f, "медиана", "median")));
                if (c.medianForwardsPer1k >= 0) response.metrics.add(new Metric(rate(c.medianForwardsPer1k), tr(f, "пересылок / 1k", "forwards / 1k"), tr(f, "медиана", "median")));
            } else { response.hero = tr(f, "Форматы", "Formats"); response.heroLabel = tr(f, "медианный охват", "median reach"); }
            if (c.mediaViewsN >= 5 && c.textViewsN >= 5) response.metrics.add(new Metric(fmt(c.medianMediaViews) + " vs " + fmt(c.medianTextViews), tr(f, "медиа vs текст", "media vs text"), tr(f, "медиана охвата, n≥5", "median reach, n≥5")));
            else response.copy = tr(f, "Сравнение медиа и текста появится при минимум 5 постах с просмотрами в каждой группе.", "Media-versus-text comparison unlocks at 5 viewed posts in each group.");
            if (c.has24hSnapshots) response.chips.add(tr(f, "снапшоты +24h", "+24h snapshots"));
            if (c.has7dSnapshots) response.chips.add(tr(f, "снапшоты +7d", "+7d snapshots"));
            slides.add(response);
        }

        if (c.posts >= 5 && c.bestViews > 0) {
            Slide best = base(new Slide("channel_best", Kind.CHANNEL_BEST), f, 5);
            best.eyebrow = tr(f, "ТРИ ПОБЕДИТЕЛЯ", "THREE WINNERS");
            best.title = tr(f, "Три способа попасть в точку", "Three different ways to land a post");
            best.hero = fmt(c.bestViews); best.heroLabel = tr(f, "просмотров у самого видимого", "views on the most-seen post");
            if (!f.privacyMask && !empty(c.bestText)) best.items.add(new Item("channel_post_" + c.bestMid, trim(c.bestText, 260), c.bestViews, tr(f, "по просмотрам", "by views"), "", "channel_post", false));
            if (!f.privacyMask && c.discussedReplies > 0 && !empty(c.discussedText)) best.items.add(new Item("channel_discussed_" + c.discussedMid, trim(c.discussedText, 260), c.discussedReplies, c.discussedReplies + tr(f, " ответов • обсуждение", " replies • discussion"), "", "channel_post", false));
            if (!f.privacyMask && c.forwardedCount > 0 && !empty(c.forwardedText)) best.items.add(new Item("channel_forwarded_" + c.forwardedMid, trim(c.forwardedText, 260), c.forwardedCount, c.forwardedCount + tr(f, " пересылок • дальше круга", " forwards • beyond the circle"), "", "channel_post", false));
            best.copy = tr(f, "Просмотры, обсуждение и пересылки — три отдельные оси успеха.", "Views, discussion and forwards are three separate axes of success.");
            slides.add(best);
        }

        Slide style = base(new Slide("channel_style", Kind.CHANNEL_STYLE), f, 6);
        style.eyebrow = tr(f, "РЕДАКЦИОННЫЙ СТИЛЬ • УСЛОВНЫЙ 2027", "EDITORIAL STYLE • CONDITIONAL 2027");
        style.title = tr(f, "Что сохранить и усилить", "What to keep and amplify");
        int mediaAxis = c.posts > 0 ? Math.round(100f * c.mediaPosts / c.posts) : 0;
        int depthAxis = c.posts > 0 ? (int) Math.min(100, Math.round((c.chars / (double) c.posts) / 12.0)) : 0;
        int responseAxis = c.medianReactionsPer1k >= 0 ? (int) Math.min(100, Math.round(c.medianReactionsPer1k * 2.0)) : 0;
        style.chart = new int[]{mediaAxis, depthAxis, responseAxis};
        style.copy = tr(f, "Наблюдаемые оси формата, глубины и отклика — не прогноз подписчиков. Усилить стоит устойчивый медианный результат, а не единственный выброс.", "Observed format, depth and response axes—not a follower forecast. Amplify steady median performance rather than a lone outlier.");
        slides.add(style);

        Slide finale = base(new Slide("channel_finale", Kind.CHANNEL_FINALE), f, 7);
        finale.eyebrow = tr(f, "ОТКРЫТКА АВТОРА", "CREATOR POSTCARD");
        finale.title = mask(f, c.title, tr(f, "Твой канал", "Your channel"));
        finale.metrics.add(new Metric(fmt(c.posts), tr(f, "постов", "posts"), ""));
        finale.metrics.add(new Metric(c.medianViews >= 0 ? fmt(c.medianViews) : "N/A", tr(f, "медиана просмотров", "median views"), ""));
        finale.metrics.add(new Metric(fmt(c.reactions), tr(f, "реакций", "reactions"), ""));
        finale.copy = tr(f, "Channel Studio • те же сцены в PNG и Reel", "Channel Studio • the same scenes in PNG and Reel");
        slides.add(finale);
        for (Slide s : slides) s.durationMs = adaptiveDurationMs(s);
        return new Deck(f, slides, channelManifestKey(f, c));
    }

    private static String channelManifestKey(Facts f, Channel c) {
        StringBuilder b = new StringBuilder("channel-v3:");
        appendKeyString(b, c.title); appendKeyString(b, c.bestText);
        appendKeyString(b, c.discussedText); appendKeyString(b, c.forwardedText);
        b.append(c.dialogId).append(':').append(f.year).append(':').append(f.allTime).append(':')
            .append(f.privacyMask).append(':').append(f.ru).append(':');
        appendKeyString(b, f.timeZonePolicy);
        b.append(c.posts).append(':').append(c.views).append(':').append(c.forwards).append(':').append(c.reactions)
            .append(':').append(c.words).append(':').append(c.chars).append(':').append(c.media)
            .append(':').append(c.medianViews).append(':').append(c.p25Views).append(':').append(c.p75Views)
            .append(':').append(c.medianReactionsPer1k).append(':').append(c.medianForwardsPer1k)
            .append(':').append(c.medianCommentsPer1k).append(':').append(c.activeWeeks).append(':').append(c.calendarWeeks)
            .append(':').append(c.longestWeeklyStreak).append(':').append(c.medianMediaViews).append(':').append(c.medianTextViews)
            .append(':').append(c.mediaViewsN).append(':').append(c.textViewsN).append(':').append(c.textPosts)
            .append(':').append(c.mediaPosts).append(':').append(c.pollPosts).append(':').append(c.peakMonth)
            .append(':').append(c.bestMid).append(':').append(c.bestViews).append(':').append(c.bestReactions).append(':').append(c.bestDate)
            .append(':').append(c.discussedMid).append(':').append(c.discussedReplies)
            .append(':').append(c.forwardedMid).append(':').append(c.forwardedCount)
            .append(':').append(c.has24hSnapshots).append(':').append(c.has7dSnapshots)
            .append(':').append(c.snapshots24h).append(':').append(c.snapshots7d)
            .append(':').append(c.lateSnapshots24h).append(':').append(c.lateSnapshots7d)
            .append(':').append(c.coverageComplete).append(':').append(c.reconcileComplete).append(':').append(RENDERER_VERSION);
        for (int v : f.months) b.append(':').append(v);
        for (int v : f.hours) b.append(':').append(v);
        return IosgramWrappedSanitizer.sha256(b.toString());
    }

    private static void appendKeyString(StringBuilder out, String value) {
        final String safe = value != null ? value : "";
        out.append(safe.length()).append('.').append(safe).append(':');
    }

    public static long adaptiveDurationMs(Slide slide) {
        if (slide == null) return 3000L;
        int chars = slide.visibleCharCount();
        long duration = 2200L + Math.min(2300L, chars * 22L) + Math.min(600L, slide.metrics.size() * 120L);
        if (slide.kind == Kind.DUET) duration += 500L;
        if (slide.kind == Kind.COVER || slide.kind == Kind.FINALE) duration = Math.max(2800L, duration - 300L);
        return Math.max(2600L, Math.min(5400L, duration));
    }

    /** 24–45 s vertical reel. Selection keeps cover, Duet/music/AI evidence and finale; durations are text-weighted. */
    public static Timeline buildReelTimeline(Deck deck) {
        if (deck == null || deck.slides.isEmpty()) return new Timeline(Collections.<Frame>emptyList(), 0);
        List<Slide> pool = new ArrayList<>(deck.slides);
        int cap = deck.isChannelStudio() ? 8 : 9;
        if (pool.size() > cap) {
            List<Slide> middle = new ArrayList<>();
            for (int i = 1; i < pool.size() - 1; i++) middle.add(pool.get(i));
            Collections.sort(middle, (a, b) -> Integer.compare(reelPriority(b), reelPriority(a)));
            List<Slide> picked = new ArrayList<>();
            picked.add(pool.get(0));
            picked.addAll(middle.subList(0, Math.min(cap - 2, middle.size())));
            picked.add(pool.get(pool.size() - 1));
            Map<String, Integer> order = new HashMap<>();
            for (int i = 0; i < pool.size(); i++) order.put(pool.get(i).id, i);
            Collections.sort(picked, Comparator.comparingInt(s -> order.get(s.id)));
            pool = picked;
        }
        long[] raw = new long[pool.size()];
        long sum = 0;
        for (int i = 0; i < pool.size(); i++) { raw[i] = adaptiveDurationMs(pool.get(i)); sum += raw[i]; }
        long target = Math.max(24_000L, Math.min(42_000L, sum));
        if (pool.size() * 2600L > target) target = Math.min(45_000L, pool.size() * 2600L);
        long[] durations = new long[pool.size()];
        long assigned = 0;
        for (int i = 0; i < pool.size(); i++) {
            durations[i] = Math.max(2400L, Math.round(raw[i] * (double) target / Math.max(1, sum)));
            assigned += durations[i];
        }
        // Correct rounding on the finale while preserving per-scene readability and the 24–45 s contract.
        long diff = target - assigned;
        durations[durations.length - 1] = Math.max(2400L, durations[durations.length - 1] + diff);
        long total = 0;
        for (long d : durations) total += d;
        if (total > 45_000L) durations[durations.length - 1] -= (total - 45_000L);
        total = 0;
        List<Frame> frames = new ArrayList<>();
        for (int i = 0; i < pool.size(); i++) {
            frames.add(new Frame(pool.get(i), total, durations[i]));
            total += durations[i];
        }
        return new Timeline(frames, total);
    }

    private static int reelPriority(Slide s) {
        if (s.kind == Kind.DUET) return 100;
        if (s.ai) return 92;
        if (s.kind == Kind.MUSIC) return 90;
        if (s.kind == Kind.CIRCLE) return 86;
        if (s.kind == Kind.NUMBERS) return 84;
        if (s.kind == Kind.RHYTHM || s.kind == Kind.MONTHS) return 76;
        return 60;
    }

    public static Visual proceduralVisual(String prefix, Facts f) {
        List<String> queries = new ArrayList<>();
        String seed = prefix + ":" + f.year + ":" + f.peakHour + ":" + f.peakMonth + ":";
        for (Item topic : f.topics) seed += topic.title + ";";
        for (Item artist : f.artists) seed += artist.title + ";";
        if (prefix.startsWith("cover") || prefix.startsWith("interests") || prefix.startsWith("music") || prefix.startsWith("rhythm") || prefix.startsWith("c1")) {
            if (prefix.startsWith("rhythm") && f.nightMessages * 3 > f.sentMessages) {
                queries.add("night train"); queries.add("city night lights");
            } else if (prefix.startsWith("music") && (!f.tracks.isEmpty() || !f.lifetimeTracks.isEmpty())) {
                queries.add("vinyl record player"); queries.add("concert lights");
            } else if (!f.topics.isEmpty()) {
                addLocalTopicQueries(f.topics.get(0).id, queries);
            }
        }
        // No canned archetype deck: the palette is a stable hash of this user's observed axes.
        long hash = 1125899906842597L;
        for (int i = 0; i < seed.length(); i++) hash = 31 * hash + seed.charAt(i);
        int hue1 = (int) Math.floorMod(hash, 360L);
        int hue2 = Math.floorMod(hue1 + 68 + (int) Math.floorMod(hash >>> 9, 96L), 360);
        int c1 = hsv(hue1, 0.62f, 0.18f);
        int c2 = hsv(hue2, 0.58f, 0.86f);
        int c3 = hsv(Math.floorMod(hue2 + 42, 360), 0.45f, 0.98f);
        List<String> safeQueries = IosgramWrappedSanitizer.cleanQueries(queries, 2);
        List<String> fallback = new ArrayList<>();
        if (!safeQueries.isEmpty()) {
            String[] words = safeQueries.get(0).split(" ");
            if (words.length >= 2) fallback.add(words[0] + " " + words[words.length - 1]);
        }
        return new Visual(IosgramWrappedSanitizer.sha256(seed + safeQueries).substring(0, 20), safeQueries,
            IosgramWrappedSanitizer.cleanQueries(fallback, 1), new int[]{c1, c2, c3});
    }

    /** Broad dictionary categories only; sensitive/local compound concepts never become remote search terms. */
    private static void addLocalTopicQueries(String id, List<String> out) {
        if ("work_career".equals(id)) { out.add("architect desk"); out.add("studio window"); }
        else if ("tech_code".equals(id)) { out.add("computer terminal glow"); out.add("mechanical keyboard"); }
        else if ("study_books".equals(id)) { out.add("open book library"); out.add("reading lamp"); }
        else if ("music_sound".equals(id)) { out.add("vinyl record player"); out.add("concert lights"); }
        else if ("cinema_games".equals(id)) { out.add("cinema projector light"); out.add("game controller"); }
        else if ("travel_city".equals(id)) { out.add("night train window"); out.add("mountain railway"); }
        else if ("sport_health".equals(id)) { out.add("running track dawn"); out.add("forest trail"); }
        else if ("food_coffee".equals(id)) { out.add("coffee cup window"); out.add("espresso cafe"); }
        else if ("creative_design".equals(id)) { out.add("artist studio canvas"); out.add("color swatches"); }
        else if ("social_events".equals(id)) { out.add("picnic blanket sunset"); }
    }

    private static Slide base(Slide s, Facts f, int salt) {
        Visual v = proceduralVisual(s.id + ":" + salt, f);
        s.palette = v.palette;
        if (s.kind == Kind.COVER || s.kind == Kind.INTERESTS || s.kind == Kind.MUSIC || s.kind == Kind.RHYTHM || s.kind == Kind.CHANNEL_COVER) {
            s.visual = v;
        }
        return s;
    }

    private static String localTagline(Facts f) {
        if (f.nightMessages * 3 > f.sentMessages) return tr(f, "Атлас поздних мыслей, неожиданных планов и своих людей.", "An atlas of late thoughts, spontaneous plans and your people.");
        if (f.longestStreak >= 30) return tr(f, "Год длинных линий связи и маленьких ежедневных орбит.", "A year of lasting connections and small daily orbits.");
        if (!f.tracks.isEmpty()) return tr(f, "Переписки, музыка и маршруты, из которых собрался этот год.", "Chats, music and routes that made this year yours.");
        return tr(f, "Не сводка ради цифр — карта твоего настоящего года.", "Not numbers for numbers’ sake — a map of your real year.");
    }

    private static String unavailableReason(Facts f, String reason) {
        if ("insufficient_two_sided_messages".equals(reason)) return tr(f, "Для игрового процента нужно минимум по 50 сообщений с каждой стороны.", "The playful percentage needs at least 50 messages from each side.");
        if ("insufficient_active_days".equals(reason)) return tr(f, "Нужно минимум 15 общих активных дней и по 7 дней с каждой стороны.", "You need 15 active days together and at least 7 from each side.");
        return tr(f, "Нужно ещё немного общих интересов, фраз или медиа в разные дни.", "A few more repeated interests, phrases or media across different days will unlock it.");
    }

    private static int coveredMonths(int[] months) {
        int n = 0;
        for (int v : months) if (v > 0) n++;
        return n;
    }

    private static boolean isCurrentYear(Facts f) {
        return IosgramWrappedTimePolicy.isCurrentYear(f.year, f.timeZonePolicy, System.currentTimeMillis() / 1000L);
    }

    private static int mediaTotal(Facts f) {
        return f.photos + f.videos + f.gifs + f.stickers + f.files + f.musicFiles + f.voiceCount + f.roundCount;
    }

    private static String mask(Facts f, String value, String fallback) {
        return f.privacyMask || empty(value) ? fallback : value;
    }

    private static String tr(Facts f, String ru, String en) { return f.ru ? ru : en; }

    private static String duration(long seconds, Facts f) {
        final long safe = Math.max(0L, seconds);
        final long minutes = safe / 60L;
        if (minutes == 0L) return safe + tr(f, " сек", " s");
        if (minutes < 60L) return minutes + tr(f, " мин", " min");
        return (minutes / 60L) + tr(f, " ч ", " h ") + (minutes % 60L) + tr(f, " мин", " min");
    }

    private static String rate(double value) { return String.format(Locale.ROOT, value >= 10 ? "%.1f" : "%.1f", value); }

    private static String plural(Facts f, String one, String few, String many, int n) {
        if (!f.ru) return n == 1 ? one : many;
        int a = Math.abs(n) % 100, b = a % 10;
        return a > 10 && a < 20 ? many : (b == 1 ? one : (b >= 2 && b <= 4 ? few : many));
    }

    public static String fmt(long value) {
        return String.format(Locale.US, "%,d", value).replace(',', ' ');
    }

    public static String pct(long part, long total) {
        return total <= 0 ? "—" : Math.round(part * 100.0 / total) + "%";
    }

    private static int maxIndex(int[] values) {
        int best = 0;
        for (int i = 1; i < values.length; i++) if (values[i] > values[best]) best = i;
        return best;
    }

    private static int clampIndex(int i, int n) { return Math.max(0, Math.min(n - 1, i)); }
    private static int sum(int[] values, int from, int to) { int s = 0; for (int i = from; i < to && i < values.length; i++) s += values[i]; return s; }
    private static int length(String s) { return s != null ? s.length() : 0; }
    private static boolean empty(String s) { return s == null || s.trim().isEmpty(); }
    private static String trim(String s, int max) { if (s == null) return ""; String t = s.replaceAll("\\s+", " ").trim(); return t.length() <= max ? t : t.substring(0, max - 1) + "…"; }
    private static List<String> immutableStrings(List<String> in) { return in == null ? Collections.<String>emptyList() : Collections.unmodifiableList(new ArrayList<>(new LinkedHashSet<>(in))); }

    private static int hsv(int hue, float saturation, float value) {
        float h = (hue % 360) / 60f;
        int i = (int) Math.floor(h);
        float f = h - i;
        float p = value * (1 - saturation), q = value * (1 - saturation * f), t = value * (1 - saturation * (1 - f));
        float r, g, b;
        switch (i % 6) {
            case 0: r = value; g = t; b = p; break;
            case 1: r = q; g = value; b = p; break;
            case 2: r = p; g = value; b = t; break;
            case 3: r = p; g = q; b = value; break;
            case 4: r = t; g = p; b = value; break;
            default: r = value; g = p; b = q; break;
        }
        return 0xFF000000 | (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
    }
}
