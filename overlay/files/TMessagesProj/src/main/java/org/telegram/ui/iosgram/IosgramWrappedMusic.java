package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Multi-source music summary & temporal taste-evolution analyzer for iOSgram Year in Review.
 *
 * <p>Strictly separates and labels distinct music sources so chat file transfers are NEVER
 * misrepresented as player listens, and non-dated snapshots are explicitly marked as current
 * slices rather than fabricated monthly trends.
 */
public final class IosgramWrappedMusic {

    private IosgramWrappedMusic() {
    }

    public static final int SOURCE_PLAYER_LISTEN = 1; // In-app player plays
    public static final int SOURCE_LIKED_TRACK = 2;   // Heart-liked tracks in iOSgram player
    public static final int SOURCE_PROFILE_MUSIC = 3; // User's own Telegram profile saved music
    public static final int SOURCE_CHAT_AUDIO = 4;    // Music files sent by user in chats / Saved Messages
    public static final int SOURCE_SAF_LOCAL = 5;     // Local device folder connected via SAF

    public static String sourceBadge(int sourceType, boolean ru) {
        switch (sourceType) {
            case SOURCE_PLAYER_LISTEN:
                return ru ? "Плеер iOSgram" : "iOSgram Player";
            case SOURCE_LIKED_TRACK:
                return ru ? "Любимые ♥" : "Liked ♥";
            case SOURCE_PROFILE_MUSIC:
                return ru ? "Музыка профиля" : "Profile Music";
            case SOURCE_CHAT_AUDIO:
                return ru ? "Аудио в чатах" : "Chat Audio";
            case SOURCE_SAF_LOCAL:
                return ru ? "Папка устройства" : "Local Folder";
            default:
                return ru ? "Медиатека" : "Library";
        }
    }

    public static final class RawMusicEvent {
        public final long docId;
        public final String title;
        public final String artist;
        public final String genre;
        public final int durationSec;
        public final int sourceType;
        public final int count;
        public final int monthIndex; // 0..11 if dated within target year; -1 if undated snapshot

        public RawMusicEvent(long docId, String title, String artist, String genre,
                             int durationSec, int sourceType, int count, int monthIndex) {
            this.docId = docId;
            this.title = cleanText(title);
            this.artist = cleanText(artist);
            this.genre = cleanGenre(genre);
            this.durationSec = Math.max(0, durationSec);
            this.sourceType = sourceType;
            this.count = Math.max(1, count);
            this.monthIndex = (monthIndex >= 0 && monthIndex < 12) ? monthIndex : -1;
        }
    }

    public static final class TrackRank {
        public final String key;
        public final String title;
        public final String artist;
        public final String genre;
        public final int durationSec;
        public final int primarySource;
        public final int playCount;
        public final int chatCount;
        public final boolean liked;
        public final boolean inProfile;
        public final int score;

        public TrackRank(String key, String title, String artist, String genre, int durationSec,
                         int primarySource, int playCount, int chatCount, boolean liked, boolean inProfile, int score) {
            this.key = key;
            this.title = title;
            this.artist = artist;
            this.genre = genre;
            this.durationSec = durationSec;
            this.primarySource = primarySource;
            this.playCount = playCount;
            this.chatCount = chatCount;
            this.liked = liked;
            this.inProfile = inProfile;
            this.score = score;
        }

        public String displayLine() {
            if (!artist.isEmpty() && !isUnknownArtist(artist)) {
                return artist + " — " + title;
            }
            return title;
        }

        public String metricSubtitle(boolean ru) {
            final List<String> parts = new ArrayList<>();
            if (playCount > 0) {
                parts.add(playCount + (ru ? " просл. в плеере" : " player plays"));
            }
            if (liked) {
                parts.add(ru ? "♥ в любимых" : "♥ liked");
            }
            if (inProfile) {
                parts.add(ru ? "в профиле" : "on profile");
            }
            if (chatCount > 0) {
                parts.add((ru ? "отправлено ×" : "shared ×") + chatCount);
            }
            if (parts.isEmpty()) {
                parts.add(sourceBadge(primarySource, ru));
            }
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.size(); i++) {
                if (i > 0) sb.append(" • ");
                sb.append(parts.get(i));
            }
            return sb.toString();
        }
    }

    public static final class ArtistRank {
        public final String artist;
        public final int uniqueTracks;
        public final int totalInteractions;
        public final int primarySource;

        public ArtistRank(String artist, int uniqueTracks, int totalInteractions, int primarySource) {
            this.artist = artist;
            this.uniqueTracks = uniqueTracks;
            this.totalInteractions = totalInteractions;
            this.primarySource = primarySource;
        }
    }

    public static final class GenreRank {
        public final String genre;
        public final int count;
        public final int sharePercent;

        public GenreRank(String genre, int count, int sharePercent) {
            this.genre = genre;
            this.count = count;
            this.sharePercent = sharePercent;
        }
    }

    public static final class MusicPeriodShift {
        public final int quarterIndex; // 0..3
        public final String periodLabelRu;
        public final String periodLabelEn;
        public final String topArtistOrTrack;
        public final String topGenre;
        public final int eventCount;
        public final int primarySource;

        public MusicPeriodShift(int quarterIndex, String periodLabelRu, String periodLabelEn,
                                String topArtistOrTrack, String topGenre, int eventCount, int primarySource) {
            this.quarterIndex = quarterIndex;
            this.periodLabelRu = periodLabelRu;
            this.periodLabelEn = periodLabelEn;
            this.topArtistOrTrack = topArtistOrTrack;
            this.topGenre = topGenre;
            this.eventCount = eventCount;
            this.primarySource = primarySource;
        }

        public String periodLabel(boolean ru) {
            return ru ? periodLabelRu : periodLabelEn;
        }
    }

    public static final class MusicYearSummary {
        public final int playerPlaysCount;
        public final int playerUniqueTracks;
        public final int likedTracksCount;
        public final int profileTracksCount;
        public final int chatAudioSentCount;
        public final int safLocalTracksCount;
        public final int totalEstimatedMinutes;
        public final boolean playerCountsAreCumulativeSnapshot;
        public final boolean hasDatedMonthlyHistory;
        public final int[] datedEventsByMonth; // length 12
        public final List<TrackRank> topTracks;
        public final List<ArtistRank> topArtists;
        public final List<GenreRank> topGenres;
        public final List<MusicPeriodShift> tasteShifts;

        public MusicYearSummary(int playerPlaysCount, int playerUniqueTracks, int likedTracksCount,
                                int profileTracksCount, int chatAudioSentCount, int safLocalTracksCount,
                                int totalEstimatedMinutes, boolean playerCountsAreCumulativeSnapshot,
                                boolean hasDatedMonthlyHistory, int[] datedEventsByMonth,
                                List<TrackRank> topTracks, List<ArtistRank> topArtists,
                                List<GenreRank> topGenres, List<MusicPeriodShift> tasteShifts) {
            this.playerPlaysCount = playerPlaysCount;
            this.playerUniqueTracks = playerUniqueTracks;
            this.likedTracksCount = likedTracksCount;
            this.profileTracksCount = profileTracksCount;
            this.chatAudioSentCount = chatAudioSentCount;
            this.safLocalTracksCount = safLocalTracksCount;
            this.totalEstimatedMinutes = totalEstimatedMinutes;
            this.playerCountsAreCumulativeSnapshot = playerCountsAreCumulativeSnapshot;
            this.hasDatedMonthlyHistory = hasDatedMonthlyHistory;
            this.datedEventsByMonth = datedEventsByMonth;
            this.topTracks = topTracks;
            this.topArtists = topArtists;
            this.topGenres = topGenres;
            this.tasteShifts = tasteShifts;
        }

        public boolean hasAnyMusic() {
            return !topTracks.isEmpty()
                || playerPlaysCount > 0
                || likedTracksCount > 0
                || profileTracksCount > 0
                || chatAudioSentCount > 0
                || safLocalTracksCount > 0;
        }

        public List<String> activeSourceLabels(boolean ru) {
            final List<String> out = new ArrayList<>();
            if (playerPlaysCount > 0) {
                out.add(ru ? ("Плеер iOSgram: " + playerPlaysCount + " просл.") : ("iOSgram Player: " + playerPlaysCount + " plays"));
            }
            if (likedTracksCount > 0) {
                out.add(ru ? ("Любимые ♥: " + likedTracksCount) : ("Liked ♥: " + likedTracksCount));
            }
            if (profileTracksCount > 0) {
                out.add(ru ? ("Профиль: " + profileTracksCount) : ("Profile: " + profileTracksCount));
            }
            if (chatAudioSentCount > 0) {
                out.add(ru ? ("Аудио в чатах: " + chatAudioSentCount) : ("Chat audio: " + chatAudioSentCount));
            }
            if (safLocalTracksCount > 0) {
                out.add(ru ? ("Локальная папка: " + safLocalTracksCount) : ("Local folder: " + safLocalTracksCount));
            }
            return out;
        }
    }

    private static final class TrackAcc {
        final String key;
        String title = "";
        String artist = "";
        String genre = "";
        int durationSec;
        int playCount;
        int chatCount;
        boolean liked;
        boolean inProfile;
        boolean safLocal;
        int primarySource;

        TrackAcc(String key, int initialSource) {
            this.key = key;
            this.primarySource = initialSource;
        }
    }

    private static final class ArtistAcc {
        final String displayName;
        final LinkedHashSet<String> trackKeys = new LinkedHashSet<>();
        int weight;
        int primarySource;

        ArtistAcc(String displayName, int primarySource) {
            this.displayName = displayName;
            this.primarySource = primarySource;
        }
    }

    /**
     * Pure deterministic aggregator over separated raw music events.
     */
    public static MusicYearSummary buildSummary(List<RawMusicEvent> events, boolean cumulativePlayerSnapshot) {
        int playerPlays = 0;
        final LinkedHashSet<String> playerTrackKeys = new LinkedHashSet<>();
        final LinkedHashSet<String> likedKeys = new LinkedHashSet<>();
        final LinkedHashSet<String> profileKeys = new LinkedHashSet<>();
        int chatAudioSent = 0;
        final LinkedHashSet<String> safKeys = new LinkedHashSet<>();
        long totalPlayedOrSharedSec = 0L;

        final int[] byMonth = new int[12];
        int datedMonthsMask = 0;

        final LinkedHashMap<String, TrackAcc> trackMap = new LinkedHashMap<>();
        final LinkedHashMap<String, ArtistAcc> artistMap = new LinkedHashMap<>();
        final HashMap<String, Integer> genreCounts = new HashMap<>();

        // Per-quarter dated artist/track & genre accumulators for taste evolution
        final List<HashMap<String, Integer>> qFocus = new ArrayList<>(4);
        final List<HashMap<String, Integer>> qGenre = new ArrayList<>(4);
        final int[] qCounts = new int[4];
        final int[] qPrimarySrc = new int[4];
        for (int q = 0; q < 4; q++) {
            qFocus.add(new HashMap<String, Integer>());
            qGenre.add(new HashMap<String, Integer>());
        }

        if (events != null) {
            for (RawMusicEvent ev : events) {
                if (ev == null) continue;
                final String tKey = canonicalTrackKey(ev.docId, ev.title, ev.artist);
                if (tKey.isEmpty()) continue;

                TrackAcc ta = trackMap.get(tKey);
                if (ta == null) {
                    ta = new TrackAcc(tKey, ev.sourceType);
                    trackMap.put(tKey, ta);
                }
                if (ta.title.isEmpty() && !ev.title.isEmpty()) ta.title = ev.title;
                if ((ta.artist.isEmpty() || isUnknownArtist(ta.artist)) && !ev.artist.isEmpty() && !isUnknownArtist(ev.artist)) {
                    ta.artist = ev.artist;
                }
                if (ta.genre.isEmpty() && !ev.genre.isEmpty()) ta.genre = ev.genre;
                if (ev.durationSec > ta.durationSec) ta.durationSec = ev.durationSec;

                int eventWeight = 1;
                switch (ev.sourceType) {
                    case SOURCE_PLAYER_LISTEN:
                        playerPlays += ev.count;
                        playerTrackKeys.add(tKey);
                        ta.playCount += ev.count;
                        ta.primarySource = SOURCE_PLAYER_LISTEN;
                        eventWeight = ev.count * 3;
                        totalPlayedOrSharedSec += (long) Math.max(120, ev.durationSec) * ev.count;
                        break;
                    case SOURCE_LIKED_TRACK:
                        likedKeys.add(tKey);
                        ta.liked = true;
                        if (ta.primarySource != SOURCE_PLAYER_LISTEN) ta.primarySource = SOURCE_LIKED_TRACK;
                        eventWeight = 4;
                        totalPlayedOrSharedSec += Math.max(150, ev.durationSec);
                        break;
                    case SOURCE_PROFILE_MUSIC:
                        profileKeys.add(tKey);
                        ta.inProfile = true;
                        if (ta.primarySource != SOURCE_PLAYER_LISTEN && ta.primarySource != SOURCE_LIKED_TRACK) {
                            ta.primarySource = SOURCE_PROFILE_MUSIC;
                        }
                        eventWeight = 5;
                        totalPlayedOrSharedSec += Math.max(150, ev.durationSec);
                        break;
                    case SOURCE_CHAT_AUDIO:
                        chatAudioSent += ev.count;
                        ta.chatCount += ev.count;
                        eventWeight = ev.count * 2;
                        totalPlayedOrSharedSec += (long) Math.max(120, ev.durationSec) * ev.count;
                        break;
                    case SOURCE_SAF_LOCAL:
                        safKeys.add(tKey);
                        ta.safLocal = true;
                        eventWeight = 1;
                        break;
                    default:
                        break;
                }

                if (!ev.artist.isEmpty() && !isUnknownArtist(ev.artist)) {
                    final String aKey = normalizeArtistKey(ev.artist);
                    if (!aKey.isEmpty()) {
                        ArtistAcc aa = artistMap.get(aKey);
                        if (aa == null) {
                            aa = new ArtistAcc(ev.artist, ev.sourceType);
                            artistMap.put(aKey, aa);
                        }
                        aa.trackKeys.add(tKey);
                        aa.weight += eventWeight;
                        if (ev.sourceType == SOURCE_PLAYER_LISTEN || ev.sourceType == SOURCE_PROFILE_MUSIC) {
                            aa.primarySource = ev.sourceType;
                        }
                    }
                }

                if (!ev.genre.isEmpty()) {
                    final Integer gPrev = genreCounts.get(ev.genre);
                    genreCounts.put(ev.genre, (gPrev == null ? 0 : gPrev) + Math.max(1, ev.count));
                }

                if (ev.monthIndex >= 0 && ev.monthIndex < 12) {
                    byMonth[ev.monthIndex] += ev.count;
                    datedMonthsMask |= (1 << ev.monthIndex);
                    final int q = ev.monthIndex / 3;
                    qCounts[q] += ev.count;
                    if (qPrimarySrc[q] == 0 || ev.sourceType == SOURCE_PLAYER_LISTEN) {
                        qPrimarySrc[q] = ev.sourceType;
                    }
                    final String focusLabel = (!ev.artist.isEmpty() && !isUnknownArtist(ev.artist))
                        ? ev.artist
                        : ev.title;
                    if (!focusLabel.isEmpty()) {
                        final Integer fp = qFocus.get(q).get(focusLabel);
                        qFocus.get(q).put(focusLabel, (fp == null ? 0 : fp) + Math.max(1, ev.count));
                    }
                    if (!ev.genre.isEmpty()) {
                        final Integer gp = qGenre.get(q).get(ev.genre);
                        qGenre.get(q).put(ev.genre, (gp == null ? 0 : gp) + Math.max(1, ev.count));
                    }
                }
            }
        }

        final List<TrackRank> topTracks = new ArrayList<>();
        for (TrackAcc ta : trackMap.values()) {
            if (ta.title.isEmpty()) continue;
            final int score = ta.playCount * 5
                + (ta.liked ? 8 : 0)
                + (ta.inProfile ? 9 : 0)
                + ta.chatCount * 3
                + (ta.safLocal ? 1 : 0);
            topTracks.add(new TrackRank(
                ta.key, ta.title, ta.artist, ta.genre, ta.durationSec,
                ta.primarySource, ta.playCount, ta.chatCount, ta.liked, ta.inProfile, score
            ));
        }
        Collections.sort(topTracks, new Comparator<TrackRank>() {
            @Override
            public int compare(TrackRank a, TrackRank b) {
                final int c = Integer.compare(b.score, a.score);
                return c != 0 ? c : a.title.compareToIgnoreCase(b.title);
            }
        });

        final List<ArtistRank> topArtists = new ArrayList<>();
        for (ArtistAcc aa : artistMap.values()) {
            topArtists.add(new ArtistRank(aa.displayName, aa.trackKeys.size(), aa.weight, aa.primarySource));
        }
        Collections.sort(topArtists, new Comparator<ArtistRank>() {
            @Override
            public int compare(ArtistRank a, ArtistRank b) {
                final int c = Integer.compare(b.totalInteractions, a.totalInteractions);
                if (c != 0) return c;
                return Integer.compare(b.uniqueTracks, a.uniqueTracks);
            }
        });

        int genreSum = 0;
        for (int v : genreCounts.values()) genreSum += v;
        final List<GenreRank> topGenres = new ArrayList<>();
        if (genreSum > 0) {
            final List<Map.Entry<String, Integer>> gEntries = new ArrayList<>(genreCounts.entrySet());
            Collections.sort(gEntries, new Comparator<Map.Entry<String, Integer>>() {
                @Override
                public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                    return Integer.compare(b.getValue(), a.getValue());
                }
            });
            for (int i = 0; i < Math.min(6, gEntries.size()); i++) {
                final Map.Entry<String, Integer> ge = gEntries.get(i);
                topGenres.add(new GenreRank(ge.getKey(), ge.getValue(),
                    Math.max(1, Math.round(ge.getValue() * 100f / genreSum))));
            }
        }

        final String[] qRu = {"Зима (янв–мар)", "Весна (апр–июн)", "Лето (июл–сен)", "Осень–зима (окт–дек)"};
        final String[] qEn = {"Winter (Jan–Mar)", "Spring (Apr–Jun)", "Summer (Jul–Sep)", "Autumn–Winter (Oct–Dec)"};
        final List<MusicPeriodShift> shifts = new ArrayList<>();
        for (int q = 0; q < 4; q++) {
            if (qCounts[q] <= 0) continue;
            final String bestFocus = pickBestKey(qFocus.get(q));
            final String bestGen = pickBestKey(qGenre.get(q));
            if (!bestFocus.isEmpty()) {
                shifts.add(new MusicPeriodShift(q, qRu[q], qEn[q], bestFocus, bestGen, qCounts[q], qPrimarySrc[q]));
            }
        }

        final boolean hasDatedHistory = Integer.bitCount(datedMonthsMask) >= 2 && shifts.size() >= 2;
        final int estMinutes = (int) Math.round(totalPlayedOrSharedSec / 60.0);

        return new MusicYearSummary(
            playerPlays,
            playerTrackKeys.size(),
            likedKeys.size(),
            profileKeys.size(),
            chatAudioSent,
            safKeys.size(),
            estMinutes,
            cumulativePlayerSnapshot && playerPlays > 0,
            hasDatedHistory,
            byMonth,
            trim(topTracks, 8),
            trim(topArtists, 6),
            topGenres,
            shifts
        );
    }

    public static int monthForUnixInYear(long unixSec, int targetYear) {
        if (unixSec <= 0) return -1;
        final Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(unixSec * 1000L);
        final int y = cal.get(Calendar.YEAR);
        if (targetYear > 0 && y != targetYear) {
            return -1;
        }
        return cal.get(Calendar.MONTH);
    }

    public static String canonicalTrackKey(long docId, String title, String artist) {
        final String cleanTitle = cleanText(title);
        final String cleanArtist = cleanText(artist);
        if (!cleanTitle.isEmpty()) {
            final String normT = cleanTitle.toLowerCase(Locale.ROOT).replace('ё', 'е');
            final String normA = isUnknownArtist(cleanArtist) ? "" : normalizeArtistKey(cleanArtist);
            return normA + "|" + normT;
        }
        if (docId != 0) {
            return "doc:" + docId;
        }
        return "";
    }

    public static String normalizeArtistKey(String artist) {
        if (artist == null) return "";
        String s = artist.trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
        final int featIdx = indexOfFeat(s);
        if (featIdx > 1) {
            s = s.substring(0, featIdx).trim();
        }
        final int commaIdx = s.indexOf(',');
        if (commaIdx > 2) {
            s = s.substring(0, commaIdx).trim();
        }
        return s.replaceAll("\\s+", " ");
    }

    private static int indexOfFeat(String lower) {
        final String[] markers = {" feat.", " feat ", " ft.", " ft ", " (feat", " [feat", " при уч"};
        int best = -1;
        for (String m : markers) {
            final int i = lower.indexOf(m);
            if (i > 1 && (best == -1 || i < best)) {
                best = i;
            }
        }
        return best;
    }

    public static boolean isUnknownArtist(String artist) {
        if (artist == null) return true;
        final String low = artist.trim().toLowerCase(Locale.ROOT);
        return low.isEmpty()
            || low.equals("unknown artist")
            || low.equals("unknown")
            || low.equals("неизвестный артист")
            || low.equals("неизвестен")
            || low.equals("<unknown>");
    }

    private static String cleanText(String s) {
        if (s == null) return "";
        return s.replace('\n', ' ').replace('\r', ' ').replaceAll("\\s+", " ").trim();
    }

    private static String cleanGenre(String g) {
        if (g == null) return "";
        final String c = cleanText(g);
        if (c.isEmpty() || c.length() > 36) return "";
        final String low = c.toLowerCase(Locale.ROOT);
        if (low.equals("other") || low.equals("unknown") || low.equals("другое") || low.matches("^\\(?\\d+\\)?$")) {
            return "";
        }
        return Character.toUpperCase(c.charAt(0)) + c.substring(1);
    }

    private static String pickBestKey(Map<String, Integer> map) {
        String best = "";
        int bestVal = 0;
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (e.getValue() > bestVal) {
                bestVal = e.getValue();
                best = e.getKey();
            }
        }
        return best;
    }

    private static <T> List<T> trim(List<T> list, int limit) {
        if (list.size() <= limit) return list;
        return new ArrayList<>(list.subList(0, limit));
    }
}
