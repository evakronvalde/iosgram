package org.telegram.ui.iosgram;

import android.text.TextUtils;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Converts rebuildable Store aggregates into the immutable planner input; performs no network or UI work. */
public final class IosgramWrappedAtlasData {
    private IosgramWrappedAtlasData() {}

    public static IosgramWrappedDeck.Facts personal(IosgramWrappedStore.PeriodStats stats,
                                                    IosgramWrappedStore.SharedCodeRecord duet,
                                                    boolean privacyMask, boolean ru) {
        IosgramWrappedDeck.Facts f = base(stats, privacyMask, ru);
        if (stats == null) return f;
        f.ownChannelPosts = stats.ownChannelsPosts;
        f.ownChannelViews = stats.ownChannelsViews;
        for (IosgramWrappedStore.PeerAgg p : stats.topPeople) {
            if (p == null || p.sentCount <= 0) continue;
            f.people.add(new IosgramWrappedDeck.Item(String.valueOf(p.dialogId), p.name, p.sentCount,
                ru ? "исходящих в диалоге" : "sent in this dialog"));
        }
        for (IosgramWrappedStore.PeerAgg g : stats.topGroups) {
            if (g == null || g.sentCount <= 0) continue;
            f.groups.add(new IosgramWrappedDeck.Item(String.valueOf(g.dialogId), g.name, g.sentCount,
                ru ? "сообщений в группе" : "messages in group"));
        }
        for (IosgramWrappedStore.FavChannelAgg c : stats.favChannels) {
            if (c == null) continue;
            f.channels.add(new IosgramWrappedDeck.Item(String.valueOf(c.channelId), c.title, c.score,
                ru ? "взаимодействий: пересылки, комментарии, реакции" : "forwards, comments and reactions"));
        }
        for (Map.Entry<String, Integer> e : stats.topWords) {
            if (e.getValue() != null && e.getValue() >= 8) {
                f.words.add(new IosgramWrappedDeck.Item(e.getKey(), e.getKey(), e.getValue(), ""));
            }
        }
        for (Map.Entry<String, Integer> e : stats.topEmoji) {
            if (e.getValue() != null && e.getValue() > 0) f.emoji.add(new IosgramWrappedDeck.Item(e.getKey(), e.getKey(), e.getValue(), ""));
        }
        if (stats.interestEvolution != null) {
            for (IosgramWrappedTopics.TopicSummary topic : stats.interestEvolution.topTopics) {
                if (topic == null || topic.def == null || topic.totalCount <= 0) continue;
                f.topics.add(new IosgramWrappedDeck.Item(topic.def.id, topic.def.icon + " " + topic.def.title(ru),
                    topic.totalCount, ru ? topic.sharePercent + "% тем • " + topic.activeMonths + " мес."
                        : topic.sharePercent + "% of topics • " + topic.activeMonths + " mo."));
            }
        }
        IosgramWrappedMusic.MusicYearSummary music = stats.musicSummary;
        if (music != null) {
            f.musicListenedSeconds = music.playerListenedSeconds;
            boolean soundtrackGate = music.topTracks.size() >= 3
                || (music.hasDatedMonthlyHistory && music.playerPlaysCount >= 5);
            if (soundtrackGate) {
                for (IosgramWrappedMusic.TrackRank track : music.topTracks) {
                    if (track == null || TextUtils.isEmpty(track.title)) continue;
                    int observed = track.primarySource == IosgramWrappedMusic.SOURCE_PLAYER_LISTEN
                        ? track.playCount : Math.max(track.chatCount, (track.liked || track.inProfile) ? 1 : 0);
                    String source = track.primarySource == IosgramWrappedMusic.SOURCE_PLAYER_LISTEN ? "player"
                        : track.primarySource == IosgramWrappedMusic.SOURCE_CHAT_AUDIO ? "chat_audio"
                        : track.primarySource == IosgramWrappedMusic.SOURCE_PROFILE_MUSIC ? "profile"
                        : track.primarySource == IosgramWrappedMusic.SOURCE_SAF_LOCAL ? "saf_local" : "library";
                    f.tracks.add(new IosgramWrappedDeck.Item(track.key, track.title, Math.max(1, observed),
                        track.artistOrSource(ru) + " • " + track.metricSubtitle(ru), track.artist, source,
                        IosgramWrappedMusic.isKnownCatalogArtist(track.artist)));
                    if (f.tracks.size() >= 6) break;
                }
            }
            for (IosgramWrappedMusic.ArtistRank artist : music.topArtists) {
                if (artist == null || TextUtils.isEmpty(artist.artist)) continue;
                f.artists.add(new IosgramWrappedDeck.Item(IosgramWrappedMusic.normalizeArtistKey(artist.artist),
                    artist.artist, artist.totalInteractions,
                    IosgramWrappedMusic.sourceBadge(artist.primarySource, ru) + " • " + artist.uniqueTracks
                        + (ru ? " треков" : " tracks"), artist.artist, "artist_catalog",
                    IosgramWrappedMusic.isKnownCatalogArtist(artist.artist)));
                if (f.artists.size() >= 5) break;
            }
        }
        if (duet != null && duet.result != null) {
            f.duet = new IosgramWrappedDeck.Duet(duet.dialogId, duet.peerName, duet.result,
                duet.semanticSampled, duet.scannedMessages);
        }
        return f;
    }

    public static IosgramWrappedDeck.Facts channel(IosgramWrappedStore.PeriodStats stats,
                                                   IosgramWrappedStore.OwnChannelAgg channel,
                                                   boolean privacyMask, boolean ru) {
        IosgramWrappedDeck.Facts f = base(stats, privacyMask, ru);
        if (channel == null) return f;
        // Channel Studio is isolated from private-chat interests, people, words and music.
        f.people.clear(); f.groups.clear(); f.channels.clear(); f.words.clear(); f.emoji.clear();
        f.topics.clear(); f.tracks.clear(); f.artists.clear(); f.duet = null;
        IosgramWrappedDeck.Channel c = new IosgramWrappedDeck.Channel();
        c.dialogId = channel.dialogId; c.title = channel.title; c.posts = channel.postCount;
        c.views = channel.viewsSum; c.forwards = channel.forwardsSum; c.reactions = channel.reactionsSum;
        c.media = channel.mediaCnt; c.chars = channel.charsSum; c.words = channel.wordsSum;
        IosgramWrappedChannelStats.Summary cs = IosgramWrappedChannelStats.summarize(channel.postFacts, f.periodFrom, f.periodTo);
        if (!channel.postFacts.isEmpty()) {
            c.bestMid = cs.bestViewed != null ? cs.bestViewed.mid : 0;
            c.posts = cs.posts; c.views = cs.viewsSum; c.medianViews = cs.medianViews; c.p25Views = cs.p25Views; c.p75Views = cs.p75Views;
            c.medianReactionsPer1k = cs.medianReactionsPer1k; c.medianForwardsPer1k = cs.medianForwardsPer1k; c.medianCommentsPer1k = cs.medianCommentsPer1k;
            c.activeWeeks = cs.activeWeeks; c.calendarWeeks = cs.calendarWeeks; c.longestWeeklyStreak = cs.longestWeeklyStreak;
            c.medianMediaViews = cs.medianMediaViews; c.medianTextViews = cs.medianTextViews; c.mediaViewsN = cs.mediaViewsN; c.textViewsN = cs.textViewsN;
            c.mediaPosts = cs.mediaPosts; c.textPosts = cs.textPosts; c.pollPosts = cs.pollPosts; c.peakMonth = cs.peakMonth;
            for (int i = 0; i < 12; i++) f.months[i] = cs.months[i];
            if (cs.bestDiscussed != null) { c.discussedMid = cs.bestDiscussed.mid; c.discussedReplies = cs.bestDiscussed.comments; c.discussedText = cs.bestDiscussed.text; }
            if (cs.bestForwarded != null) { c.forwardedMid = cs.bestForwarded.mid; c.forwardedCount = cs.bestForwarded.forwards; c.forwardedText = cs.bestForwarded.text; }
        }
        c.coverageComplete = channel.backfillDone && channel.factsReady; c.reconcileComplete = channel.reconcileComplete;
        c.snapshots24h = Math.max(0, channel.snapshots24h - channel.lateSnapshots24h);
        c.snapshots7d = Math.max(0, channel.snapshots7d - channel.lateSnapshots7d);
        c.lateSnapshots24h = channel.lateSnapshots24h; c.lateSnapshots7d = channel.lateSnapshots7d;
        c.has24hSnapshots = c.snapshots24h > 0; c.has7dSnapshots = c.snapshots7d > 0;
        c.bestText = channel.bestPostText != null ? channel.bestPostText : "";
        c.bestViews = channel.bestPostViews; c.bestReactions = channel.bestPostReactions; c.bestDate = channel.bestPostDate;
        f.channel = c;
        f.sentMessages = 0; f.nightMessages = 0; f.weekendMessages = 0; f.replies = 0;
        for (int i = 0; i < 24; i++) f.hours[i] = cs.hours[i];
        f.eligibleDialogs = 1; f.completedDialogs = c.coverageComplete ? 1 : 0; f.hasGaps = !c.coverageComplete; f.activeDays = 0;
        f.completeYear = f.year < Calendar.getInstance().get(Calendar.YEAR) && c.coverageComplete;
        if (!c.coverageComplete) f.coverageLabel = ru
            ? "Покрытие канала неполное: посты и счётчики показаны только по фактически собранным интервалам."
            : "Channel coverage is incomplete: posts and counters include only actually collected intervals.";
        else if (!c.reconcileComplete) f.coverageLabel = ru
            ? "История собрана; rolling-tail edits/reactions ещё перепроверяются в пределах сетевого бюджета."
            : "History is complete; rolling-tail edits/reactions are still being verified within the network budget.";
        else f.coverageLabel = ru
            ? "Посты и rolling-tail счётчики сверены; поздние снапшоты не выдаются за +24h/+7d."
            : "Posts and rolling-tail counters reconciled; late observations are not presented as +24h/+7d snapshots.";
        return f;
    }

    private static IosgramWrappedDeck.Facts base(IosgramWrappedStore.PeriodStats st, boolean privacyMask, boolean ru) {
        IosgramWrappedDeck.Facts f = new IosgramWrappedDeck.Facts();
        f.ru = ru; f.privacyMask = privacyMask;
        if (st == null) { f.year = Calendar.getInstance().get(Calendar.YEAR); return f; }
        f.year = st.year > 0 ? st.year : Calendar.getInstance().get(Calendar.YEAR);
        f.sentMessages = st.sentMessages; f.wordsWritten = st.wordsWritten; f.charsWritten = st.charsWritten;
        f.activeDays = st.activeDays; f.longestStreak = st.longestStreak; f.currentStreak = st.currentStreak;
        f.busiestDayCount = st.busiestDayCount; f.busiestDayLabel = formatDay(st.busiestDayKey, ru);
        f.peakHour = st.peakHour; f.peakMonth = st.peakMonth; f.peakWeekday = st.peakWeekday;
        f.nightMessages = st.nightMessages; f.weekendMessages = st.weekendMessages;
        f.questions = st.questionsCount; f.laughs = st.laughsCount; f.replies = st.repliesCount; f.links = st.linksCount;
        f.voiceCount = st.voiceCount; f.roundCount = st.roundCount; f.voiceSeconds = st.voiceSeconds;
        f.photos = st.photosCount; f.videos = st.videosCount; f.gifs = st.gifsCount; f.stickers = st.stickersCount;
        f.files = st.filesCount; f.musicFiles = st.musicCount; f.totalDialogs = st.totalDialogs;
        System.arraycopy(st.byMonth, 0, f.months, 0, 12);
        System.arraycopy(st.byHour, 0, f.hours, 0, 24);
        System.arraycopy(st.byWeekday, 0, f.weekdays, 0, 7);
        if (st.highlight != null) {
            f.firstMessageChat = st.highlight.firstChat != null ? st.highlight.firstChat : "";
            f.firstMessageText = st.highlight.firstText != null ? st.highlight.firstText : "";
            f.longestMessageChars = st.highlight.longestLen;
            f.longestMessageChat = st.highlight.longestChat != null ? st.highlight.longestChat : "";
        }
        f.periodFrom = st.startDayKey != null ? st.startDayKey : "";
        f.periodTo = st.endDayKey != null ? st.endDayKey : "";
        Calendar now = Calendar.getInstance();
        if (st.year == now.get(Calendar.YEAR)) {
            f.periodTo = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        }
        f.eligibleDialogs = st.syncedDialogsTotal; f.completedDialogs = st.syncedDialogsDone;
        f.hasGaps = st.syncedDialogsTotal > st.syncedDialogsDone;
        f.completeYear = st.year > 0 && st.year < now.get(Calendar.YEAR) && !f.hasGaps && st.syncedDialogsTotal > 0;
        f.rangeLabel = st.year > 0 ? String.valueOf(st.year) : (ru ? "Всё время" : "All time");
        if (f.hasGaps) {
            f.coverageLabel = ru
                ? "Покрытие: " + st.syncedDialogsDone + " из " + st.syncedDialogsTotal + " диалогов; недоступные промежутки не догадываются."
                : "Coverage: " + st.syncedDialogsDone + " of " + st.syncedDialogsTotal + " dialogs; missing intervals are never inferred.";
        } else {
            f.coverageLabel = ru
                ? "Локальная история Telegram; каналы, Избранное и звонки не раздувают личные сообщения."
                : "Local Telegram history; channels, Saved Messages and calls do not inflate personal totals.";
        }
        return f;
    }

    private static String formatDay(String dayKey, boolean ru) {
        if (dayKey == null || !dayKey.matches("\\d{4}-\\d{2}-\\d{2}")) return "";
        try {
            Date date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dayKey);
            return new SimpleDateFormat(ru ? "d MMMM" : "MMMM d", ru ? new Locale("ru") : Locale.US).format(date);
        } catch (Throwable ignore) { return dayKey; }
    }
}
