package org.telegram.ui.iosgram;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONObject;
import android.text.TextUtils;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stories;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.regex.Pattern;

/**
 * Persistent daily-aggregated SQLite store & multi-threaded background collector for iOSgram
 * Year in Review (Wrapped) plus optional Day / Week / Month summaries.
 *
 * <p>Design invariants:
 * <ul>
 *   <li>Stored at {@code ApplicationLoader.getFilesDirFixed("iosgram_wrapped")/wrapped_u<account>.db} —
 *       never cleared by Telegram's cache clear or Android Clear Cache; only wiped via explicit
 *       {@link #deleteYear(int)} / {@link #deleteAll()}.</li>
 *   <li>Counts ONLY the user's own sent messages in chats/groups (never downloads full received text).</li>
 *   <li>Full channel stats are collected ONLY for the user's own channels (creator or {@code post_messages}).</li>
 *   <li>Foreign channels are NEVER downloaded; "favorite channel" is inferred strictly from user activity
 *       (forwarded posts in user's own sent messages, user comments in cached {@code linked_chat_id}
 *       discussion groups, and {@code chosen == true} reactions in local {@code messages_v2}).</li>
 *   <li>Stores only compact daily aggregates ({@code yyyy-MM-dd}) — no raw message archives.</li>
 *   <li>Future-proof for 2026, 2027, 2028 and all later years.</li>
 *   <li>Background sync singleton runs independently of UI dialogs/sheets (continues after closing).</li>
 * </ul>
 */
public final class IosgramWrappedStore {

    public static final String KEY_AUTO_DAILY_SYNC = "wrapped_auto_daily_sync";
    // v7: opt-in compact Shared Code finalists, two-sided coverage and sanitized AI/deck/visual manifests.
    private static final int DB_VERSION = 7;
    private final AtomicBoolean genreLookupInFlight = new AtomicBoolean(false);
    private static final long AUTO_SYNC_INTERVAL_MS = 6L * 3600L * 1000L;
    private static final long BALANCE_TTL_SEC = 12L * 3600L;
    private static final int MAX_WORDS_PER_DAY_COMMIT = 120;
    private static final int MAX_DIALOGS_MANUAL = 2000;
    private static final int MAX_DIALOGS_AUTO = 200;
    private static final int MAX_PAGES_PER_DIALOG_YEAR = 5000; // up to 500,000 own sent msgs/dialog/year
    private static final int MAX_PAGES_PER_DIALOG_DAILY = 25;
    private static final int CHECKPOINT_EVERY_PAGES = 10;

    private static final Pattern URL_RE = Pattern.compile("(https?://\\S+|www\\.\\S+|t\\.me/\\S+|@\\w+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern LAUGH_RE = Pattern.compile(
        "(ахах|хаха|хехе|хихи|хпах|пхах|азах|ржу|лол|кек|орнул|ору|haha|hehe|lmao|lmfao|rofl|\\blol\\b|\\bxd+\\b|\\)+\\)+)",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final IosgramWrappedStore[] INSTANCES = new IosgramWrappedStore[UserConfig.MAX_ACCOUNT_COUNT];
    private static final AtomicIntegerArray ACCOUNT_GENERATIONS = new AtomicIntegerArray(UserConfig.MAX_ACCOUNT_COUNT);
    private static final Object[] ACCOUNT_LIFECYCLE_LOCKS = new Object[UserConfig.MAX_ACCOUNT_COUNT];
    static {
        for (int i = 0; i < ACCOUNT_LIFECYCLE_LOCKS.length; i++) ACCOUNT_LIFECYCLE_LOCKS[i] = new Object();
    }
    private static final AtomicBoolean AUTO_HOOKED = new AtomicBoolean(false);

    // ---- Global settings ----------------------------------------------------------------------

    public static boolean isAutoDailySyncEnabled() {
        return IosgramConfig.prefs().getBoolean(KEY_AUTO_DAILY_SYNC, true);
    }

    public static void setAutoDailySyncEnabled(boolean enabled) {
        IosgramConfig.prefs().edit().putBoolean(KEY_AUTO_DAILY_SYNC, enabled).apply();
        if (enabled) {
            scheduleDeferredAutoSync(2500L);
        }
    }

    public static synchronized IosgramWrappedStore getInstance(int account) {
        final int idx = (account >= 0 && account < INSTANCES.length) ? account : 0;
        if (INSTANCES[idx] == null) {
            INSTANCES[idx] = new IosgramWrappedStore(idx);
        }
        return INSTANCES[idx];
    }

    /** Called once from ApplicationLoader.postInitApplication() with deferred background delay. */
    public static void scheduleDeferredAutoSync() {
        scheduleDeferredAutoSync(90_000L);
    }

    public static void scheduleDeferredAutoSync(long delayMs) {
        if (AUTO_HOOKED.compareAndSet(false, true)) {
            AndroidUtilities.runOnUIThread(() -> {
                for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
                    final int acc = i;
                    NotificationCenter.getInstance(acc).addObserver(new NotificationCenter.NotificationCenterDelegate() {
                        @Override
                        public void didReceivedNotification(int id, int account, Object... args) {
                            if (id == NotificationCenter.didUpdateConnectionState && isAutoDailySyncEnabled()) {
                                final int state = ConnectionsManager.getInstance(acc).getConnectionState();
                                if (state == ConnectionsManager.ConnectionStateConnected
                                    && UserConfig.getInstance(acc).isClientActivated()
                                    && ApplicationLoader.isScreenOn
                                    && !ApplicationLoader.mainInterfacePaused) {
                                    getInstance(acc).maybeRunAutoDailySync();
                                }
                            }
                        }
                    }, NotificationCenter.didUpdateConnectionState);
                }
            });
        }
        AndroidUtilities.runOnUIThread(() -> {
            if (!isAutoDailySyncEnabled()) return;
            final int active = UserConfig.selectedAccount;
            if (active >= 0 && active < UserConfig.MAX_ACCOUNT_COUNT
                && UserConfig.getInstance(active).isClientActivated()) {
                getInstance(active).maybeRunAutoDailySync();
            }
        }, Math.max(15_000L, delayMs));
    }

    public static File storageDir() {
        final File dir = ApplicationLoader.getFilesDirFixed("iosgram_wrapped");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static long totalStorageAllAccountsBytes() {
        long sum = 0L;
        final File[] files = storageDir().listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isFile()) sum += f.length();
            }
        }
        return sum;
    }

    public static Object accountLifecycleLock(int account) {
        if (account < 0 || account >= ACCOUNT_LIFECYCLE_LOCKS.length) throw new IllegalArgumentException("account");
        return ACCOUNT_LIFECYCLE_LOCKS[account];
    }

    public static int accountGeneration(int account) {
        return account >= 0 && account < ACCOUNT_GENERATIONS.length() ? ACCOUNT_GENERATIONS.get(account) : -1;
    }

    /** Synchronous slot wipe used by UserConfig.clearConfig without allocating a Store on logout. */
    public static void deleteAccount(int account) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return;
        synchronized (accountLifecycleLock(account)) {
            final IosgramWrappedStore store;
            synchronized (IosgramWrappedStore.class) { store = INSTANCES[account]; }
            if (store != null) store.deleteAllLocked();
            else deleteAccountWithoutInstance(account);
        }
    }

    public static void deleteAllAccounts() {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) deleteAccount(i);
        final File[] files = storageDir().listFiles();
        if (files != null) {
            for (File f : files) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    private static void deleteAccountWithoutInstance(int account) {
        // Logout can race before Store was ever instantiated. Invalidate every lazy subsystem
        // through the exact same generation/lock path, including preferences and export temp files.
        ACCOUNT_GENERATIONS.incrementAndGet(account);
        IosgramWrappedPlayback.clearAccount(account);
        IosgramWrappedAi.clearAccount(account);
        IosgramWrappedReelEncoder.cancelAccount(account);
        IosgramWrappedReelAudio.clearAccount(account);
        IosgramWrappedVisuals.clearAccount(account);
        IosgramWrappedCanvas.clearAccountPreferences(account);
        clearAccountScopedPreferences(account);
        deleteStage2Directory(new File(ApplicationLoader.applicationContext.getCacheDir(), "iosgram_wrapped_exports_" + account));
        final String base = new File(storageDir(), "wrapped_u" + account + ".db").getAbsolutePath();
        new File(base).delete();
        new File(base + "-wal").delete();
        new File(base + "-shm").delete();
        new File(base + ".pre-saved-v7.bak").delete();
        new File(base + ".pre-saved-v7.tmp").delete();
    }

    // ---- Public models ------------------------------------------------------------------------

    public static final class SyncState {
        public final boolean running;
        public final boolean softAuto;
        public final int year;
        public final int dialogsDone;
        public final int dialogsTotal;
        public final int messagesAdded;
        public final String currentName;
        public final int floodWaitSec;
        public final long lastSyncTs;
        public final boolean resumeScheduled;

        public SyncState(boolean running, boolean softAuto, int year, int dialogsDone, int dialogsTotal,
                         int messagesAdded, String currentName, int floodWaitSec, long lastSyncTs) {
            this(running, softAuto, year, dialogsDone, dialogsTotal, messagesAdded, currentName,
                floodWaitSec, lastSyncTs, false);
        }

        public SyncState(boolean running, boolean softAuto, int year, int dialogsDone, int dialogsTotal,
                         int messagesAdded, String currentName, int floodWaitSec, long lastSyncTs,
                         boolean resumeScheduled) {
            this.resumeScheduled = resumeScheduled;
            this.running = running;
            this.softAuto = softAuto;
            this.year = year;
            this.dialogsDone = dialogsDone;
            this.dialogsTotal = dialogsTotal;
            this.messagesAdded = messagesAdded;
            this.currentName = currentName;
            this.floodWaitSec = floodWaitSec;
            this.lastSyncTs = lastSyncTs;
        }
    }

    public interface SyncListener {
        void onSyncProgress(SyncState state);
        void onSyncFinished(int year, int addedMessages, boolean completed);
        default void onSyncFinished(int year, int addedMessages, boolean completed, int runEpoch) {
            onSyncFinished(year, addedMessages, completed);
        }
    }

    public static final class PeerAgg {
        public final long dialogId;
        public final boolean isGroup;
        public final String name;
        public final int sentCount;
        public final int totalInDialog; // 0 if unknown; >0 from lightweight peer_balance search(limit=1)
        public final long charsSum;
        public final int questionsCnt;
        public final int laughsCnt;
        public final int voiceRoundCnt;
        public final int nightCnt;
        public final int mediaStickerCnt;
        public final int hoursMask;
        public final int activeDays;
        public final int longestStreak;

        public PeerAgg(long dialogId, boolean isGroup, String name, int sentCount, int totalInDialog,
                       long charsSum, int questionsCnt, int laughsCnt, int voiceRoundCnt,
                       int nightCnt, int mediaStickerCnt, int hoursMask, int activeDays, int longestStreak) {
            this.dialogId = dialogId;
            this.isGroup = isGroup;
            this.name = name;
            this.sentCount = sentCount;
            this.totalInDialog = totalInDialog;
            this.charsSum = charsSum;
            this.questionsCnt = questionsCnt;
            this.laughsCnt = laughsCnt;
            this.voiceRoundCnt = voiceRoundCnt;
            this.nightCnt = nightCnt;
            this.mediaStickerCnt = mediaStickerCnt;
            this.hoursMask = hoursMask;
            this.activeDays = activeDays;
            this.longestStreak = longestStreak;
        }
    }

    public static final class CompatInfo {
        public final PeerAgg peer;
        public final int score;        // 0..99
        public final int reciprocity;  // 0..100 (50/50 balance)
        public final int rhythm;       // 0..100 (shared active hours)
        public final int consistency;  // 0..100 (active days & streak)
        public final int depth;        // 0..100 (length & questions)
        public final int emotion;      // 0..100 (laughs, voice/round, night, stickers/media)
        public final boolean hasExactBalance;
        public final int mySharePct;   // 0..100 if hasExactBalance
        public final String verdict;
        public final List<String> reasons;
        public final IosgramWrappedSharedCode.Result sharedCode;

        public CompatInfo(PeerAgg peer, int score, int reciprocity, int rhythm, int consistency,
                          int depth, int emotion, boolean hasExactBalance, int mySharePct,
                          String verdict, List<String> reasons) {
            this(peer, score, reciprocity, rhythm, consistency, depth, emotion, hasExactBalance, mySharePct,
                verdict, reasons, null);
        }

        public CompatInfo(PeerAgg peer, int score, int reciprocity, int rhythm, int consistency,
                          int depth, int emotion, boolean hasExactBalance, int mySharePct,
                          String verdict, List<String> reasons, IosgramWrappedSharedCode.Result sharedCode) {
            this.peer = peer;
            this.score = score;
            this.reciprocity = reciprocity;
            this.rhythm = rhythm;
            this.consistency = consistency;
            this.depth = depth;
            this.emotion = emotion;
            this.hasExactBalance = hasExactBalance;
            this.mySharePct = mySharePct;
            this.verdict = verdict;
            this.reasons = reasons;
            this.sharedCode = sharedCode;
        }
    }

    public static final class OwnChannelAgg {
        public final long dialogId;
        public final String title;
        public final int postCount;
        public final long viewsSum;
        public final long forwardsSum;
        public final long reactionsSum;
        public final int mediaCnt;
        public final long charsSum;
        public final long wordsSum;
        public final int bestPostId;
        public final int bestPostViews;
        public final int bestPostReactions;
        public final String bestPostText;
        public final int bestPostDate;
        public final List<IosgramWrappedChannelStats.Post> postFacts = new ArrayList<>();
        public boolean backfillDone, factsReady, reconcileComplete;
        public int snapshots24h, snapshots7d, lateSnapshots24h, lateSnapshots7d;

        public OwnChannelAgg(long dialogId, String title, int postCount, long viewsSum, long forwardsSum,
                             long reactionsSum, int mediaCnt, long charsSum, long wordsSum,
                             int bestPostId, int bestPostViews, int bestPostReactions,
                             String bestPostText, int bestPostDate) {
            this.dialogId = dialogId;
            this.title = title;
            this.postCount = postCount;
            this.viewsSum = viewsSum;
            this.forwardsSum = forwardsSum;
            this.reactionsSum = reactionsSum;
            this.mediaCnt = mediaCnt;
            this.charsSum = charsSum;
            this.wordsSum = wordsSum;
            this.bestPostId = bestPostId;
            this.bestPostViews = bestPostViews;
            this.bestPostReactions = bestPostReactions;
            this.bestPostText = bestPostText;
            this.bestPostDate = bestPostDate;
        }

        public float engagementRatePct() {
            if (viewsSum <= 0) return 0f;
            return Math.min(100f, ((reactionsSum + forwardsSum) * 100f) / viewsSum);
        }
    }

    public static final class FavChannelAgg {
        public final long channelId;
        public final String title;
        public final int fwdCount;
        public final int commentCount;
        public final int reactionCount;
        public final int score;

        public FavChannelAgg(long channelId, String title, int fwdCount, int commentCount, int reactionCount) {
            this.channelId = channelId;
            this.title = title;
            this.fwdCount = fwdCount;
            this.commentCount = commentCount;
            this.reactionCount = reactionCount;
            this.score = fwdCount * 3 + commentCount * 4 + reactionCount;
        }
    }

    public static final class YearHighlight {
        public int firstTs;
        public String firstChat;
        public String firstText;
        public int longestLen;
        public int longestTs;
        public String longestChat;
        public String longestText;
    }

    /** Unified aggregated snapshot for Day, Week, Month, Year, or All-Time ranges. */
    public static final class ObservedChannelAgg {
        public long channelId;
        public String title = "";
        public int opens;
        public int impressions;
        public int observedDays;
    }

    public static final class ActivityCoverage {
        public long collectorIntroducedAtMs;
        public int observedDays;
        public int channelOpens;
        public int postImpressions;
        public boolean truncated;
        public final List<ObservedChannelAgg> channels = new ArrayList<>();

        /** Enough distinct observed days for a separate forward-only card; never extrapolated to the whole year. */
        public boolean hasSufficientCoverage() {
            return !truncated && collectorIntroducedAtMs > 0L && observedDays >= 14
                && channelOpens + postImpressions >= 20;
        }
    }

    public static final class PeriodStats {
        public String startDayKey;
        public String endDayKey;
        public int year; // >0 for year/month, 0 for all-time
        public String timeZonePolicy = "UTC";
        public int sentMessages;
        public int prevPeriodMessages; // for Day vs yesterday, Week vs prev week, Month vs prev month
        public int avgDayMessages;     // baseline average day across last 30 active days
        public long charsWritten;
        public long wordsWritten;
        public int questionsCount;
        public int exclamationsCount;
        public int laughsCount;
        public int voiceCount;
        public int roundCount;
        public int voiceSeconds;
        public int stickersCount;
        public int photosCount;
        public int videosCount;
        public int gifsCount;
        public int filesCount;
        public int musicCount;
        public int linksCount;
        public int forwardsCount;
        public int repliesCount;
        public int editedCount;

        // v7 isolated activity streams: never folded into sentMessages/people/words.
        public int savedItems;
        public int savedForwards;
        public int savedMedia;
        public int callsConnected;
        public int callsMissed;
        public int videoCalls;
        public long callSeconds;
        public int longestCallSeconds;
        public String longestCallPeer = "";
        public int callCoverageDone;
        public int callCoverageTotal;
        public int storyCount;
        public long storyViews;
        public int storyPhotos;
        public int storyVideos;
        public int storyMusicCount;
        public boolean storyArchiveComplete;
        public boolean storyArchiveKnown;
        public ActivityCoverage activityCoverage;
        public boolean migrationBlocked;
        public boolean savedRebuildPending;

        public int activeDays;
        public int longestStreak;
        public int currentStreak;
        public String busiestDayKey;
        public int busiestDayCount;
        public int peakHour;
        public int peakMonth;   // 0..11
        public int peakWeekday; // 0=Mon..6=Sun

        public int nightMessages;     // 00..05
        public int morningMessages;   // 06..11
        public int afternoonMessages; // 12..17
        public int eveningMessages;   // 18..23
        public int weekdayMessages;   // Mon..Fri
        public int weekendMessages;   // Sat..Sun
        public int h1Messages;        // Jan..Jun
        public int h2Messages;        // Jul..Dec

        public final int[] byHour = new int[24];
        public final int[] byWeekday = new int[7]; // 0=Mon..6=Sun
        public final int[] byMonth = new int[12];
        public final int[] byDayOfMonth = new int[31]; // index 0 = day 1
        public int daysInMonth = 31;
        public int totalDialogs;

        public int ownChannelsPosts;
        public long ownChannelsViews;
        public long ownChannelsForwards;
        public long ownChannelsReactions;
        public int ownChannelsMedia;

        public final List<PeerAgg> topPeople = new ArrayList<>();
        public final List<PeerAgg> topGroups = new ArrayList<>();
        public final List<CompatInfo> compatibility = new ArrayList<>();
        public final List<OwnChannelAgg> ownChannels = new ArrayList<>();
        public final List<FavChannelAgg> favChannels = new ArrayList<>();
        public final List<Map.Entry<String, Integer>> topEmoji = new ArrayList<>();
        public final List<IosgramWrappedSheet.StickerStat> topStickers = new ArrayList<>();
        public final List<Map.Entry<String, Integer>> topWords = new ArrayList<>();
        public YearHighlight highlight;
        public IosgramWrappedTopics.InterestEvolution interestEvolution;
        public IosgramWrappedMusic.MusicYearSummary musicSummary;

        public int syncedDialogsDone;
        public int syncedDialogsTotal;
        public long lastSyncTs;

        public IosgramWrappedEngine.SnapshotInput toEngineSnapshot(boolean ru) {
            final IosgramWrappedEngine.SnapshotInput in = new IosgramWrappedEngine.SnapshotInput();
            in.year = year > 0 ? year : currentYear();
            in.ru = ru;
            in.sentMessages = sentMessages;
            in.prevYearMessages = prevPeriodMessages;
            in.charsWritten = charsWritten;
            in.wordsWritten = wordsWritten;
            in.questionsCount = questionsCount;
            in.exclamationsCount = exclamationsCount;
            in.laughsCount = laughsCount;
            in.voiceCount = voiceCount;
            in.roundCount = roundCount;
            in.voiceSeconds = voiceSeconds;
            in.stickersCount = stickersCount;
            in.photosCount = photosCount;
            in.videosCount = videosCount;
            in.gifsCount = gifsCount;
            in.filesCount = filesCount;
            in.musicCount = musicCount;
            in.linksCount = linksCount;
            in.forwardsCount = forwardsCount;
            in.repliesCount = repliesCount;
            in.activeDays = activeDays;
            in.longestStreak = longestStreak;
            in.currentStreak = currentStreak;
            in.busiestDayKey = busiestDayKey != null ? busiestDayKey : "";
            in.busiestDayCount = busiestDayCount;
            in.peakHour = peakHour;
            in.peakMonth = peakMonth;
            in.peakWeekday = peakWeekday;
            in.nightMessages = nightMessages;
            in.morningMessages = morningMessages;
            in.afternoonMessages = afternoonMessages;
            in.eveningMessages = eveningMessages;
            in.weekdayMessages = weekdayMessages;
            in.weekendMessages = weekendMessages;
            in.h1Messages = h1Messages;
            in.h2Messages = h2Messages;
            in.totalDialogs = totalDialogs;
            System.arraycopy(byHour, 0, in.byHour, 0, 24);
            System.arraycopy(byMonth, 0, in.byMonth, 0, 12);
            System.arraycopy(byWeekday, 0, in.byWeekday, 0, 7);
            for (PeerAgg p : topPeople) {
                in.topPeople.add(new IosgramWrappedEngine.NamedCount(p.name, p.sentCount));
            }
            for (PeerAgg g : topGroups) {
                in.topGroups.add(new IosgramWrappedEngine.NamedCount(g.name, g.sentCount));
            }
            for (CompatInfo c : compatibility) {
                in.topCompat.add(new IosgramWrappedEngine.NamedCount(c.peer.name, c.score));
            }
            for (OwnChannelAgg oc : ownChannels) {
                in.ownChannels.add(new IosgramWrappedEngine.NamedCount(oc.title, (int) Math.min(Integer.MAX_VALUE, oc.viewsSum)));
            }
            for (FavChannelAgg fc : favChannels) {
                final IosgramWrappedEngine.NamedCount channel = new IosgramWrappedEngine.NamedCount(fc.title, fc.score);
                channel.reactionOnly = fc.reactionCount > 0 && fc.fwdCount == 0 && fc.commentCount == 0;
                in.favChannels.add(channel);
            }
            for (Map.Entry<String, Integer> em : topEmoji) {
                in.topEmoji.add(new IosgramWrappedEngine.NamedCount(em.getKey(), em.getValue()));
            }
            for (Map.Entry<String, Integer> w : topWords) {
                in.topWords.add(new IosgramWrappedEngine.NamedCount(w.getKey(), w.getValue()));
            }
            if (highlight != null) {
                in.firstMsgChat = highlight.firstChat != null ? highlight.firstChat : "";
                in.firstMsgSnippet = highlight.firstText != null ? highlight.firstText : "";
                in.longestMsgChat = highlight.longestChat != null ? highlight.longestChat : "";
                in.longestMsgChars = highlight.longestLen;
            }
            in.interests = interestEvolution;
            in.music = musicSummary;
            return in;
        }

        public int mediaTotal() {
            return photosCount + videosCount + voiceCount + roundCount
                + stickersCount + gifsCount + filesCount + musicCount;
        }

        public int voiceRoundMinutes() {
            return Math.round(voiceSeconds / 60f);
        }

        public int totalChannelsInteractions() {
            return (int) Math.min(Integer.MAX_VALUE, ownChannelsReactions + ownChannelsForwards);
        }

        /** Percent change vs previous period, or Integer.MIN_VALUE if no previous baseline. */
        public int deltaPercentVsPrev() {
            if (prevPeriodMessages <= 0) return Integer.MIN_VALUE;
            return Math.round(((sentMessages - prevPeriodMessages) * 100f) / prevPeriodMessages);
        }
    }

    // ---- Instance state -----------------------------------------------------------------------

    private final int account;
    private final File dbFile;
    private final Object dbLock = new Object();
    private DbHelper dbHelper;
    private boolean schemaReady;
    private boolean savedSeparationChecked;
    private final AtomicBoolean savedMigrationScheduled = new AtomicBoolean(false);
    private static final String META_SAVED_STATE = "saved_separation_v1";
    private static final String META_SAVED_PENDING = "saved_rebuild_pending";

    private final CopyOnWriteArrayList<SyncListener> listeners = new CopyOnWriteArrayList<>();
    private static final class SyncPermit {
        final int epoch;
        final int generation;
        final AtomicBoolean cancelRequested = new AtomicBoolean(false);
        final AtomicLong authoritativeScanId = new AtomicLong(0L);
        volatile boolean floodYielded;
        volatile boolean authoritativeFactsRebuild;
        volatile boolean dialogTargetsComplete;
        volatile boolean storyArchiveComplete;
        volatile boolean dialogDiscoveryComplete;

        SyncPermit(int epoch, int generation) { this.epoch = epoch; this.generation = generation; }
    }

    private final AtomicReference<SyncPermit> runningSyncPermit = new AtomicReference<>();
    private final Object syncControlLock = new Object();
    private final AtomicInteger syncEpoch = new AtomicInteger(0);
    private final AtomicReference<SyncPermit> activeSyncPermit = new AtomicReference<>();
    // Coordinator-created dialog workers inherit their own immutable permit; queue hops set it explicitly.
    private final InheritableThreadLocal<SyncPermit> syncPermit = new InheritableThreadLocal<>();
    private final AtomicInteger derivedRebuildEpoch = new AtomicInteger(0);
    private final ThreadLocal<Integer> networkGeneration = new ThreadLocal<>();
    private final AtomicInteger duetEpoch = new AtomicInteger(0);
    private final AtomicBoolean duetCancelRequested = new AtomicBoolean(false);
    private final AtomicLong floodUntilMs = new AtomicLong(0L);
    private final Object floodLock = new Object();
    private final AtomicInteger floodScheduleEpoch = new AtomicInteger(0);
    private static final String META_FLOOD_RESUME_MS = "flood_resume_after_ms";
    private final AtomicInteger dataRevision = new AtomicInteger(1);
    private final AtomicReference<SyncPermit> reactionScanPermit = new AtomicReference<>();
    private volatile int cachedYearKey = Integer.MIN_VALUE;
    private volatile int cachedYearRev = -1;
    private volatile PeriodStats cachedYearStats;
    private final Set<Integer> pendingRebuildYears = Collections.synchronizedSet(new HashSet<Integer>());
    private final AtomicBoolean rebuildScheduled = new AtomicBoolean(false);
    private volatile SyncState lastState = new SyncState(false, false, currentYear(), 0, 0, 0, "", 0, 0L);

    /** Persists only tracker-qualified sessions; unqualified play-button taps never reach this method. */
    public static void recordQualifiedPlaybackAsync(final int account, final MessageObject message, final long docId,
                                                    final String title, final String artist,
                                                    final IosgramWrappedPlaybackSession.Event event) {
        if (event == null || account < 0 || account >= ACCOUNT_GENERATIONS.length() || "WRAPPED_PREVIEW".equals(event.origin)) return;
        final int generation = ACCOUNT_GENERATIONS.get(account);
        Utilities.globalQueue.postRunnable(() -> {
            try { getInstance(account).recordQualifiedPlayback(message, docId, title, artist, event, generation); }
            catch (Throwable e) { FileLog.e("Wrapped qualified playback: " + e.getClass().getSimpleName()); }
        });
    }

    private void recordQualifiedPlayback(MessageObject message, long docId, String title, String artist,
                                         IosgramWrappedPlaybackSession.Event event, int generation) {
        synchronized (dbLock) {
            // Checked both before opening SQLite and after taking the lock: wipe invalidates before waiting for this lock.
            if (generation != ACCOUNT_GENERATIONS.get(account)) return;
            IosgramWrappedListenLedger.Stored old = null;
            if (dbFile.exists()) {
                try (Cursor c = db().rawQuery("SELECT listened_ms,play_recorded,last_listen_day,doc_id,title,artist,duration_sec,qualified_at,updated_at "
                    + "FROM music_listen_sessions WHERE session_id=?", new String[]{event.sessionId})) {
                    if (c.moveToFirst()) {
                        old = new IosgramWrappedListenLedger.Stored();
                        old.listenedMs = c.getLong(0); old.playRecorded = c.getInt(1) != 0; old.lastListenDay = c.getString(2);
                        old.docId = c.getLong(3); old.title = c.getString(4); old.artist = c.getString(5);
                        old.durationSec = c.getInt(6); old.qualifiedAtWallMs = c.getLong(7); old.updatedAtWallMs = c.getLong(8);
                    }
                }
            }
            if (old == null && !event.newlyQualified) return;
            Calendar playCal = Calendar.getInstance(); playCal.setTimeInMillis(event.qualifiedAtWallMs);
            String playDay = formatDayKey(event.qualifiedAtWallMs); int playYear = playCal.get(Calendar.YEAR);
            Calendar observedCal = Calendar.getInstance(); observedCal.setTimeInMillis(event.observedAtWallMs);
            String observedDay = formatDayKey(event.observedAtWallMs); int observedYear = observedCal.get(Calendar.YEAR);
            String resolvedTitle = title != null ? title : "", resolvedArtist = artist != null ? artist : "";
            if (message != null) {
                if (TextUtils.isEmpty(resolvedTitle)) resolvedTitle = message.getMusicTitle();
                if (TextUtils.isEmpty(resolvedArtist)) resolvedArtist = message.getMusicAuthor();
            }
            IosgramWrappedListenLedger.Mutation m = IosgramWrappedListenLedger.reduce(account, old, event, docId,
                resolvedTitle, resolvedArtist, generation == ACCOUNT_GENERATIONS.get(account),
                playDay, playYear, observedDay, observedYear);
            if (!m.accepted) return;
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                IosgramWrappedListenLedger.Stored row = m.row;
                d.execSQL("INSERT OR IGNORE INTO music_listen_sessions(session_id,track_key,doc_id,title,artist,duration_sec,"
                    + "playback_origin,qualified_at,updated_at,listened_ms,play_recorded,last_listen_day) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
                    new Object[]{event.sessionId, event.trackKey, row.docId, row.title, row.artist, row.durationSec,
                        event.origin, row.qualifiedAtWallMs, row.updatedAtWallMs, row.listenedMs, row.playRecorded ? 1 : 0, row.lastListenDay});
                d.execSQL("UPDATE music_listen_sessions SET track_key=?,doc_id=?,title=?,artist=?,duration_sec=?,playback_origin=?,"
                    + "qualified_at=?,updated_at=?,listened_ms=?,play_recorded=?,last_listen_day=? WHERE session_id=?",
                    new Object[]{event.trackKey, row.docId, row.title, row.artist, row.durationSec, event.origin,
                        row.qualifiedAtWallMs, row.updatedAtWallMs, row.listenedMs, row.playRecorded ? 1 : 0, row.lastListenDay, event.sessionId});
                if (m.playIncrement > 0 || m.deltaListenedMs > 0) {
                    d.execSQL("INSERT OR IGNORE INTO daily_track_listens(day_key,year,track_key,doc_id,plays,listened_ms) VALUES(?,?,?,?,0,0)",
                        new Object[]{m.listenDay, m.listenYear, event.trackKey, row.docId});
                    d.execSQL("UPDATE daily_track_listens SET plays=plays+?,listened_ms=listened_ms+?,"
                        + "doc_id=CASE WHEN doc_id=0 THEN ? ELSE doc_id END WHERE day_key=? AND track_key=?",
                        new Object[]{m.playIncrement, m.deltaListenedMs, row.docId, m.listenDay, event.trackKey});
                }
                if (m.playIncrement > 0) {
                    // Compatibility for the existing Wrapped v6 reader; Atlas v7 reads daily_track_listens for exact seconds.
                    insertSingleMusicRowInTx(d, m.listenDay, m.listenYear, IosgramWrappedMusic.SOURCE_PLAYER_LISTEN,
                        event.trackKey, row.docId, row.title, row.artist, "", row.durationSec, 1);
                }
                if ((event.qualifiedAtWallMs / 15_000L & 63L) == 0L) {
                    d.execSQL("DELETE FROM music_listen_sessions WHERE qualified_at < ?", new Object[]{event.observedAtWallMs - 400L * 86400_000L});
                }
                d.setTransactionSuccessful();
                if (m.playIncrement > 0 || m.deltaListenedMs > 0) dataRevision.incrementAndGet();
            } finally { d.endTransaction(); }
        }
    }

    private void insertSingleMusicRow(String dayKey, int year, int sourceType, String trackKey,
                                      long docId, String title, String artist, String genre, int durationSec, int cnt) {
        synchronized (dbLock) {
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                insertSingleMusicRowInTx(d, dayKey, year, sourceType, trackKey, docId, title, artist, genre, durationSec, cnt);
                d.setTransactionSuccessful();
                dataRevision.incrementAndGet();
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                d.endTransaction();
            }
        }
    }

    private static void insertSingleMusicRowInTx(SQLiteDatabase d, String dayKey, int year, int sourceType, String trackKey,
                                                 long docId, String title, String artist, String genre, int durationSec, int cnt) {
        d.execSQL("INSERT OR IGNORE INTO daily_music(day_key,year,source_type,track_key,doc_id,title,artist,genre,duration_sec,cnt) "
                + "VALUES(?,?,?,?,?,?,?,?,?,0)",
            new Object[]{dayKey, year, sourceType, trackKey, docId, title != null ? title : "", artist != null ? artist : "",
                genre != null ? genre : "", durationSec});
        d.execSQL("UPDATE daily_music SET cnt=cnt+? WHERE day_key=? AND source_type=? AND track_key=?",
            new Object[]{Math.max(1, cnt), dayKey, sourceType, trackKey});
    }

    private IosgramWrappedStore(int account) {
        this.account = account;
        this.dbFile = new File(storageDir(), "wrapped_u" + account + ".db");
    }

    private SQLiteDatabase db() {
        synchronized (dbLock) {
            if (dbHelper == null) {
                storageDir();
                dbHelper = new DbHelper(dbFile.getAbsolutePath());
            }
            final SQLiteDatabase database = dbHelper.getWritableDatabase();
            if (!schemaReady) {
                ensureV7Schema(database);
                schemaReady = true;
            }
            if (!savedSeparationChecked && UserConfig.getInstance(account).getClientUserId() != 0L) {
                savedSeparationChecked = true;
                detectSavedSeparationMigration(database);
            }
            return database;
        }
    }

    /** Idempotent additive v7 schema for candidate builds that already used user_version=7. */
    private void ensureV7Schema(SQLiteDatabase d) {
        // Existing candidate tables must gain columns BEFORE onCreate reaches their partial indexes.
        // On a fresh DB PRAGMA returns zero columns, so ALTER is skipped and onCreate emits the new shape directly.
        addColumnIfMissing(d, "call_facts", "deleted", "INTEGER DEFAULT 0");
        addColumnIfMissing(d, "call_facts", "tz_offset_min", "INTEGER DEFAULT 0");
        addColumnIfMissing(d, "call_facts", "last_seen_scan", "INTEGER DEFAULT 0");
        addColumnIfMissing(d, "call_watermarks", "scan_id", "INTEGER DEFAULT 0");
        addColumnIfMissing(d, "message_facts", "last_seen_scan", "INTEGER DEFAULT 0");
        addColumnIfMissing(d, "channel_post_facts", "last_seen_scan", "INTEGER DEFAULT 0");
        addColumnIfMissing(d, "dialog_watermarks", "scan_id", "INTEGER DEFAULT 0");
        addColumnIfMissing(d, "story_facts", "deleted", "INTEGER DEFAULT 0");
        addColumnIfMissing(d, "story_facts", "tz_offset_min", "INTEGER DEFAULT 0");
        dbHelper.onCreate(d);
    }

    private static void addColumnIfMissing(SQLiteDatabase d, String table, String column, String definition) {
        boolean found = false;
        int existingColumns = 0;
        try (Cursor c = d.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            final int nameIndex = c.getColumnIndex("name");
            while (c.moveToNext()) {
                existingColumns++;
                if (nameIndex >= 0 && column.equalsIgnoreCase(c.getString(nameIndex))) found = true;
            }
        }
        if (existingColumns > 0 && !found) d.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
    }

    private static String metaInDb(SQLiteDatabase d, String key) {
        try (Cursor c = d.rawQuery("SELECT v FROM sync_meta WHERE k=?", new String[]{key})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    private static void putMetaInDb(SQLiteDatabase d, String key, String value) {
        d.execSQL("INSERT OR REPLACE INTO sync_meta(k,v) VALUES(?,?)", new Object[]{key, value != null ? value : ""});
    }

    private static TreeSet<Integer> readYearSet(String csv) {
        TreeSet<Integer> out = new TreeSet<>();
        if (csv == null || csv.isEmpty()) return out;
        for (String part : csv.split(",")) {
            try {
                int year = Integer.parseInt(part.trim());
                if (year > 2012 && year < 2200) out.add(year);
            } catch (Throwable ignore) {}
        }
        return out;
    }

    private static String joinYears(Collection<Integer> years) {
        StringBuilder out = new StringBuilder();
        for (Integer year : years) {
            if (year == null) continue;
            if (out.length() > 0) out.append(',');
            out.append(year);
        }
        return out.toString();
    }

    private static boolean isSavedSeparationBlockingInDb(SQLiteDatabase d) {
        final String state = metaInDb(d, META_SAVED_STATE);
        return "pending".equals(state) || "blocked".equals(state);
    }

    private boolean isSavedYearPending(int year) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return false;
            final SQLiteDatabase d = db();
            return "rebuilding".equals(metaInDb(d, META_SAVED_STATE))
                && readYearSet(metaInDb(d, META_SAVED_PENDING)).contains(year);
        }
    }

    /** Fast UI-safe detection only; consistent file backup and destructive cache invalidation stay off the UI thread. */
    private void detectSavedSeparationMigration(SQLiteDatabase d) {
        final String existing = metaInDb(d, META_SAVED_STATE);
        if ("complete".equals(existing) || "rebuilding".equals(existing)) return;
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        if (selfId == 0L) return;
        boolean contaminated = false;
        try (Cursor c = d.rawQuery("SELECT 1 FROM daily_peers WHERE dialog_id=? LIMIT 1", new String[]{String.valueOf(selfId)})) {
            contaminated = c.moveToFirst();
        }
        if (!contaminated) {
            putMetaInDb(d, META_SAVED_STATE, "complete");
            putMetaInDb(d, META_SAVED_PENDING, "");
            return;
        }
        TreeSet<Integer> years = new TreeSet<>();
        try (Cursor c = d.rawQuery("SELECT DISTINCT year FROM daily_peers WHERE dialog_id=? AND year>2012", new String[]{String.valueOf(selfId)})) {
            while (c.moveToNext()) years.add(c.getInt(0));
        }
        if (years.isEmpty()) {
            // Never hide a malformed cache by deleting only its visible self peer while leaving inflated totals.
            putMetaInDb(d, META_SAVED_STATE, "blocked");
            putMetaInDb(d, "saved_migration_error", "invalid_year");
            return;
        }
        d.beginTransactionNonExclusive();
        try {
            putMetaInDb(d, META_SAVED_PENDING, joinYears(years));
            putMetaInDb(d, META_SAVED_STATE, "pending");
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
        scheduleSavedSeparationMigration();
    }

    private void scheduleSavedSeparationMigration() {
        if (!savedMigrationScheduled.compareAndSet(false, true)) return;
        final int generation = ACCOUNT_GENERATIONS.get(account);
        Utilities.globalQueue.postRunnable(() -> {
            try { runSavedSeparationMigration(generation); }
            catch (Throwable e) { FileLog.e(e); }
            finally { savedMigrationScheduled.set(false); }
        }, 50L);
    }

    /**
     * Creates a checkpointed, fsynced SQLite backup before removing any contaminated derived row.
     * v6/v7 facts and qualified-listen telemetry stay intact; affected years rebuild from contiguous watermarks.
     */
    private void runSavedSeparationMigration(int generation) {
        synchronized (accountLifecycleLock(account)) {
            synchronized (dbLock) {
                if (generation != ACCOUNT_GENERATIONS.get(account) || !dbFile.exists()) return;
                final SQLiteDatabase d = db();
                final String state = metaInDb(d, META_SAVED_STATE);
                if (!"pending".equals(state) && !"blocked".equals(state)) return;
                final TreeSet<Integer> years = readYearSet(metaInDb(d, META_SAVED_PENDING));
                if (years.isEmpty()) {
                    putMetaInDb(d, META_SAVED_STATE, "complete");
                    return;
                }
                final File backup = new File(dbFile.getAbsolutePath() + ".pre-saved-v7.bak");
                long backupLength = 0L;
                try { backupLength = Long.parseLong(metaInDb(d, "saved_backup_length")); }
                catch (Throwable ignore) {}
                String backupDigest = IosgramWrappedBackup.verifiedBackupDigest(backup,
                    metaInDb(d, "saved_backup_sha256"), backupLength);
                if (backupDigest == null) {
                    try {
                        checkpointWalForBackup(d);
                    } catch (Throwable e) {
                        putMetaInDb(d, META_SAVED_STATE, "blocked");
                        putMetaInDb(d, "saved_migration_error", "wal_checkpoint");
                        FileLog.e(e);
                        return;
                    }
                    final long dbBytes = dbFile.length();
                    final long reserve = Math.max(32L * 1024L * 1024L, dbBytes / 4L);
                    final long required = dbBytes > Long.MAX_VALUE - reserve ? Long.MAX_VALUE : dbBytes + reserve;
                    if (storageDir().getUsableSpace() < required) {
                        putMetaInDb(d, META_SAVED_STATE, "blocked");
                        putMetaInDb(d, "saved_migration_error", "free_space");
                        return;
                    }
                    try {
                        backupDigest = IosgramWrappedBackup.copySQLiteBackup(dbFile, backup);
                        backupLength = backup.length();
                    } catch (Throwable e) {
                        putMetaInDb(d, META_SAVED_STATE, "blocked");
                        putMetaInDb(d, "saved_migration_error", e.getClass().getSimpleName());
                        FileLog.e(e);
                        return;
                    }
                }
                if (generation != ACCOUNT_GENERATIONS.get(account)) return;
                d.beginTransactionNonExclusive();
                try {
                    final String[] derivedYearTables = {"daily_totals", "daily_saved", "daily_peers", "peer_balance",
                        "daily_emoji", "daily_stickers", "daily_words", "daily_topics", "daily_artist_mentions",
                        "profile_music_cache", "daily_own_channels", "daily_fav_channels", "year_highlights",
                        "dialog_watermarks", "dialog_intervals", "pair_results", "pair_watermarks", "pair_phrase_stats",
                        "call_watermarks"};
                    for (Integer year : years) {
                        final String y = String.valueOf(year);
                        final String[] arg = {y};
                        for (String table : derivedYearTables) d.delete(table, "year=?", arg);
                        d.delete("daily_music", "year=? AND source_type<>?", new String[]{y, String.valueOf(IosgramWrappedMusic.SOURCE_PLAYER_LISTEN)});
                        d.delete("concept_facts", "day_key LIKE ?", new String[]{y + "-%"});
                        d.delete("call_facts", "day_key LIKE ?", new String[]{y + "-%"});
                        d.delete("sync_meta", "k IN (?,?,?)", new String[]{"local_seed_" + y, "fav_react_scan_" + y, "profile_music_ts_" + y});
                        d.delete("sync_meta", "k LIKE ?", new String[]{"ch_reconcile_" + y + "_%"});
                        d.delete("sync_meta", "k LIKE ?", new String[]{"ch_reconcile_state_" + y + "_%"});
                        d.delete("reaction_scan_cursors", "year=?", arg);
                    }
                    d.delete("ai_manifests", null, null);
                    d.delete("deck_manifests", null, null);
                    d.execSQL("DELETE FROM sticker_meta WHERE doc_id NOT IN (SELECT DISTINCT doc_id FROM daily_stickers)");
                    putMetaInDb(d, META_SAVED_STATE, "rebuilding");
                    putMetaInDb(d, "saved_backup_sha256", backupDigest);
                    putMetaInDb(d, "saved_backup_length", String.valueOf(backupLength));
                    putMetaInDb(d, "saved_backup_created_at", String.valueOf(System.currentTimeMillis()));
                    d.delete("sync_meta", "k=?", new String[]{"saved_migration_error"});
                    d.setTransactionSuccessful();
                    cachedYearStats = null;
                    dataRevision.incrementAndGet();
                } finally { d.endTransaction(); }
            }
        }
    }

    private void checkpointWalForBackup(SQLiteDatabase d) {
        try (Cursor c = d.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null)) {
            if (!c.moveToFirst() || c.getInt(0) != 0) throw new IllegalStateException("wal_busy");
            if (c.getColumnCount() >= 3) {
                final int logFrames = c.getInt(1), checkpointed = c.getInt(2);
                if (logFrames >= 0 && checkpointed < logFrames) throw new IllegalStateException("wal_incomplete");
            }
        }
        final File wal = new File(dbFile.getAbsolutePath() + "-wal");
        if (wal.isFile() && wal.length() > 0L) throw new IllegalStateException("wal_not_truncated");
    }

    private void markSavedYearRebuiltIfComplete(int year) {
        synchronized (dbLock) {
            if (!isSyncWriteAllowedLocked()) return;
            if (!dbFile.exists()) return;
            final SQLiteDatabase d = db();
            if (!"rebuilding".equals(metaInDb(d, META_SAVED_STATE))) return;
            TreeSet<Integer> pending = readYearSet(metaInDb(d, META_SAVED_PENDING));
            if (!pending.remove(year)) return;
            d.beginTransactionNonExclusive();
            try {
                putMetaInDb(d, META_SAVED_PENDING, joinYears(pending));
                if (pending.isEmpty()) putMetaInDb(d, META_SAVED_STATE, "complete");
                d.setTransactionSuccessful();
                dataRevision.incrementAndGet();
            } finally { d.endTransaction(); }
        }
    }

    public File getDbFile() {
        return dbFile;
    }

    public long getStorageSizeBytes() {
        long sum = 0L;
        final String base = dbFile.getAbsolutePath();
        final File[] trio = new File[]{dbFile, new File(base + "-wal"), new File(base + "-shm")};
        for (File f : trio) {
            if (f.exists()) sum += f.length();
        }
        return sum;
    }

    public int getTotalTrackedDays() {
        synchronized (dbLock) {
            if (!dbFile.exists()) return 0;
            try (Cursor c = db().rawQuery("SELECT COUNT(*) FROM daily_totals WHERE msg_count > 0", null)) {
                return c.moveToFirst() ? c.getInt(0) : 0;
            } catch (Throwable e) {
                return 0;
            }
        }
    }

    public int getTotalTrackedMessages() {
        synchronized (dbLock) {
            if (!dbFile.exists()) return 0;
            try (Cursor c = db().rawQuery("SELECT COALESCE(SUM(msg_count), 0) FROM daily_totals", null)) {
                return c.moveToFirst() ? c.getInt(0) : 0;
            } catch (Throwable e) {
                return 0;
            }
        }
    }

    public long getLastSyncTs() {
        final String v = getMeta("last_sync_ts");
        if (TextUtils.isEmpty(v)) return 0L;
        try { return Long.parseLong(v); } catch (Exception e) { return 0L; }
    }

    private String getMeta(String k) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return null;
            try (Cursor c = db().rawQuery("SELECT v FROM sync_meta WHERE k = ?", new String[]{k})) {
                return c.moveToFirst() ? c.getString(0) : null;
            } catch (Throwable e) {
                return null;
            }
        }
    }

    /** Exact dialog-scoped delete hook from MessagesController/MessagesStorage. */
    public static void noteMessagesDeletedAsync(final int account, final long dialogId, final Collection<Integer> mids) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || dialogId == 0 || mids == null || mids.isEmpty()) return;
        final ArrayList<Integer> copy = new ArrayList<>(mids);
        final int generation = ACCOUNT_GENERATIONS.get(account);
        Utilities.globalQueue.postRunnable(() -> getInstance(account).markDeletedFacts(dialogId, copy, generation));
    }

    /** Exact edited-message hook; untouched messages never cause work. */
    public static void noteMessageEditedAsync(final int account, final TLRPC.Message message) {
        if (message == null || message.id <= 0 || account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return;
        final long dialogId = MessageObject.getDialogId(message);
        final int mid = message.id;
        final int generation = ACCOUNT_GENERATIONS.get(account);
        Utilities.globalQueue.postRunnable(() -> getInstance(account).markEditedFact(dialogId, mid, generation));
    }

    private void markDeletedFacts(long dialogId, List<Integer> mids, int generation) {
        HashSet<Integer> years = new HashSet<>();
        synchronized (dbLock) {
            if (generation != ACCOUNT_GENERATIONS.get(account) || !dbFile.exists()) return;
            SQLiteDatabase d = db(); d.beginTransactionNonExclusive();
            try {
                int minMid = Integer.MAX_VALUE, maxMid = 0;
                for (Integer boxed : mids) {
                    if (boxed == null || boxed <= 0) continue;
                    int mid = boxed; minMid = Math.min(minMid, mid); maxMid = Math.max(maxMid, mid);
                    String day = null;
                    try (Cursor c = d.rawQuery("SELECT local_day FROM message_facts WHERE dialog_id=? AND mid=?",
                        new String[]{String.valueOf(dialogId), String.valueOf(mid)})) {
                        if (c.moveToFirst()) day = c.getString(0);
                    }
                    if (day != null) {
                        d.execSQL("UPDATE message_facts SET deleted=1 WHERE dialog_id=? AND mid=?", new Object[]{dialogId, mid});
                        years.add(parseYearPrefix(day));
                    }
                    try (Cursor c = d.rawQuery("SELECT day_key FROM call_facts WHERE dialog_id=? AND mid=? AND deleted=0",
                        new String[]{String.valueOf(dialogId), String.valueOf(mid)})) {
                        if (c.moveToFirst()) {
                            d.execSQL("UPDATE call_facts SET deleted=1 WHERE dialog_id=? AND mid=?", new Object[]{dialogId, mid});
                            dataRevision.incrementAndGet();
                        }
                    }
                    try (Cursor c = d.rawQuery("SELECT day_key FROM channel_post_facts WHERE dialog_id=? AND mid=?",
                        new String[]{String.valueOf(dialogId), String.valueOf(mid)})) {
                        if (c.moveToFirst()) {
                            String channelDay = c.getString(0); years.add(parseYearPrefix(channelDay));
                            d.execSQL("UPDATE channel_post_facts SET deleted=1,updated_at=? WHERE dialog_id=? AND mid=?",
                                new Object[]{System.currentTimeMillis() / 1000L, dialogId, mid});
                        }
                    }
                }
                long now = System.currentTimeMillis() / 1000L;
                for (Integer year : years) if (year != null && year > 2012 && maxMid >= minMid) {
                    d.execSQL("INSERT INTO dirty_ranges(dialog_id,year,min_mid,max_mid,reason,created_at,resolved_at) VALUES(?,?,?,?, 'delete',?,0)",
                        new Object[]{dialogId, year, minMid, maxMid, now});
                }
                d.setTransactionSuccessful();
            } catch (Throwable e) { FileLog.e(e); }
            finally { d.endTransaction(); }
        }
        if (generation == ACCOUNT_GENERATIONS.get(account)) scheduleDerivedRebuild(years, generation);
    }

    private void markEditedFact(long dialogId, int mid, int generation) {
        int year = 0;
        synchronized (dbLock) {
            if (generation != ACCOUNT_GENERATIONS.get(account) || !dbFile.exists()) return;
            SQLiteDatabase d = db();
            try (Cursor c = d.rawQuery("SELECT substr(local_day,1,4) FROM message_facts WHERE dialog_id=? AND mid=? "
                + "UNION ALL SELECT substr(day_key,1,4) FROM channel_post_facts WHERE dialog_id=? AND mid=? LIMIT 1",
                new String[]{String.valueOf(dialogId), String.valueOf(mid), String.valueOf(dialogId), String.valueOf(mid)})) {
                if (c.moveToFirst()) year = c.getInt(0);
            } catch (Throwable ignore) {}
            if (year <= 2012) return;
            d.beginTransactionNonExclusive();
            try {
                d.execSQL("INSERT INTO dirty_ranges(dialog_id,year,min_mid,max_mid,reason,created_at,resolved_at) VALUES(?,?,?,?, 'edit',?,0)",
                    new Object[]{dialogId, year, mid, mid, System.currentTimeMillis() / 1000L});
                d.setTransactionSuccessful();
            } catch (Throwable e) { FileLog.e(e); }
            finally { d.endTransaction(); }
        }
        if (generation == ACCOUNT_GENERATIONS.get(account)) {
            scheduleDerivedRebuild(Collections.singleton(year), generation);
        }
    }

    private static int parseYearPrefix(String day) {
        if (day == null || day.length() < 4) return 0;
        try { return Integer.parseInt(day.substring(0, 4)); } catch (Throwable ignore) { return 0; }
    }

    private boolean isDerivedRebuildValid(int epoch, int generation) {
        return epoch == derivedRebuildEpoch.get() && generation == ACCOUNT_GENERATIONS.get(account);
    }

    private void postDerivedRebuild(int epoch, int generation, long delayMs) {
        Utilities.globalQueue.postRunnable(() -> runNextDerivedRebuild(epoch, generation), delayMs);
    }

    private void scheduleDerivedRebuild(Collection<Integer> years, int generation) {
        if (years == null || years.isEmpty()) return;
        final int epoch = derivedRebuildEpoch.get();
        boolean schedule = false;
        synchronized (pendingRebuildYears) {
            if (!isDerivedRebuildValid(epoch, generation)) return;
            for (Integer year : years) if (year != null && year > 2012) pendingRebuildYears.add(year);
            if (pendingRebuildYears.isEmpty()) return;
            schedule = rebuildScheduled.compareAndSet(false, true);
        }
        if (schedule) postDerivedRebuild(epoch, generation, 1500L);
    }

    private void runNextDerivedRebuild(int epoch, int generation) {
        final int year;
        synchronized (pendingRebuildYears) {
            if (!isDerivedRebuildValid(epoch, generation)) return;
            if (pendingRebuildYears.isEmpty()) { rebuildScheduled.set(false); return; }
            year = pendingRebuildYears.iterator().next(); pendingRebuildYears.remove(year);
        }
        pauseSync();
        long deadline = System.currentTimeMillis() + 10_000L;
        while (runningSyncPermit.get() != null && System.currentTimeMillis() < deadline && isDerivedRebuildValid(epoch, generation)) {
            try { Thread.sleep(80L); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        }
        if (!isDerivedRebuildValid(epoch, generation)) return;
        if (runningSyncPermit.get() != null) {
            synchronized (pendingRebuildYears) {
                if (!isDerivedRebuildValid(epoch, generation)) return;
                pendingRebuildYears.add(year);
            }
            postDerivedRebuild(epoch, generation, 3000L);
            return;
        }
        invalidateDerivedYearPreservingTelemetry(year, generation, epoch);
        if (!isDerivedRebuildValid(epoch, generation)) { finishRebuildCycle(epoch, generation); return; }
        final AtomicBoolean callbackSeen = new AtomicBoolean(false);
        final AtomicInteger runEpoch = new AtomicInteger(-1);
        SyncListener listener = new SyncListener() {
            @Override public void onSyncProgress(SyncState state) {}
            @Override public void onSyncFinished(int finishedYear, int added, boolean completed) {}
            @Override public void onSyncFinished(int finishedYear, int added, boolean completed, int finishedRunEpoch) {
                if (!isDerivedRebuildValid(epoch, generation)) { removeListener(this); return; }
                if (finishedYear != year || finishedRunEpoch != runEpoch.get()) return;
                if (!callbackSeen.compareAndSet(false, true)) return;
                removeListener(this);
                if (completed && getPendingDialogsCount(year) == 0) {
                    synchronized (dbLock) {
                        if (isDerivedRebuildValid(epoch, generation) && dbFile.exists()) {
                            try { db().execSQL("UPDATE dirty_ranges SET resolved_at=? WHERE year=? AND resolved_at=0",
                                new Object[]{System.currentTimeMillis() / 1000L, year}); } catch (Throwable ignore) {}
                        }
                    }
                }
                Utilities.globalQueue.postRunnable(() -> finishRebuildCycle(epoch, generation), 500L);
            }
        };
        addListener(listener);
        startSyncInternal(year, true, false, 0, true, runEpoch);
        if (runEpoch.get() < 0 || !isDerivedRebuildValid(epoch, generation)) {
            removeListener(listener);
            finishRebuildCycle(epoch, generation);
            return;
        }
    }

    private void finishRebuildCycle(int epoch, int generation) {
        boolean more = false;
        synchronized (pendingRebuildYears) {
            if (!isDerivedRebuildValid(epoch, generation)) return;
            if (pendingRebuildYears.isEmpty()) rebuildScheduled.set(false);
            else more = true;
        }
        if (more) postDerivedRebuild(epoch, generation, 500L);
    }

    /** Rebuilds derived message/channel caches after structural edits/deletes without erasing qualified music source facts. */
    private void invalidateDerivedYearPreservingTelemetry(int year) {
        invalidateDerivedYearPreservingTelemetry(year, ACCOUNT_GENERATIONS.get(account), -1);
    }

    private void invalidateDerivedYearPreservingTelemetry(int year, int generation, int derivedEpoch) {
        synchronized (dbLock) {
            if (generation != ACCOUNT_GENERATIONS.get(account)
                || (derivedEpoch >= 0 && derivedEpoch != derivedRebuildEpoch.get()) || !dbFile.exists()) return;
            SQLiteDatabase d = db(); d.beginTransactionNonExclusive();
            try {
                String y = String.valueOf(year); String[] arg = {y};
                String[] tables = {"daily_totals","daily_saved","daily_peers","peer_balance","daily_emoji","daily_stickers","daily_words",
                    "daily_topics","daily_artist_mentions","profile_music_cache","daily_own_channels","daily_fav_channels",
                    "year_highlights","dialog_watermarks","dialog_intervals","pair_results","pair_watermarks","pair_phrase_stats",
                    "ai_manifests","deck_manifests"};
                for (String table : tables) d.delete(table, "year=?", arg);
                d.delete("daily_music", "year=? AND source_type<>?", new String[]{y, String.valueOf(IosgramWrappedMusic.SOURCE_PLAYER_LISTEN)});
                d.delete("concept_facts", "day_key LIKE ?", new String[]{y + "-%"});
                d.delete("sync_meta", "k IN (?,?,?)", new String[]{"local_seed_" + year, "fav_react_scan_" + year, "profile_music_ts_" + year});
                d.delete("reaction_scan_cursors", "year=?", arg);
                d.delete("call_watermarks", "year=?", arg);
                d.delete("story_watermarks", "year=?", arg);
                d.execSQL("DELETE FROM sticker_meta WHERE doc_id NOT IN (SELECT DISTINCT doc_id FROM daily_stickers)");
                d.setTransactionSuccessful(); dataRevision.incrementAndGet(); cachedYearStats = null;
            } catch (Throwable e) { FileLog.e(e); }
            finally { d.endTransaction(); }
        }
    }

    /** Explicitly wipes a single year (only called from user-confirmed delete button). */
    public void deleteYear(int year) {
        if (year <= 2012) return;
        pauseSync();
        cancelDuet();
        final int generation = ACCOUNT_GENERATIONS.get(account);
        final ArrayList<Integer> remainingRebuilds = new ArrayList<>();
        synchronized (pendingRebuildYears) {
            derivedRebuildEpoch.incrementAndGet();
            for (Integer pending : pendingRebuildYears) {
                if (pending != null && pending != year) remainingRebuilds.add(pending);
            }
            pendingRebuildYears.clear();
            rebuildScheduled.set(false);
        }
        scheduleDerivedRebuild(remainingRebuilds, generation);
        synchronized (dbLock) {
            if (generation != ACCOUNT_GENERATIONS.get(account)) return;
            if (!dbFile.exists()) return;
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                final String[] arg = new String[]{String.valueOf(year)};
                d.delete("daily_totals", "year = ?", arg);
                d.delete("daily_saved", "year = ?", arg);
                d.delete("daily_peers", "year = ?", arg);
                d.delete("peer_balance", "year = ?", arg);
                d.delete("daily_emoji", "year = ?", arg);
                d.delete("daily_stickers", "year = ?", arg);
                d.delete("daily_words", "year = ?", arg);
                d.delete("daily_topics", "year = ?", arg);
                d.delete("daily_music", "year = ?", arg);
                d.delete("daily_track_listens", "year = ?", arg);
                int[] playbackBounds = yearUnixBounds(year);
                d.delete("music_listen_sessions", "last_listen_day LIKE ? OR (last_listen_day='' AND qualified_at>=? AND qualified_at<=?)",
                    new String[]{year + "-%", String.valueOf(playbackBounds[0] * 1000L), String.valueOf((playbackBounds[1] + 1L) * 1000L - 1L)});
                d.delete("message_facts", "local_day LIKE ?", new String[]{year + "-%"});
                d.execSQL("DELETE FROM channel_post_snapshots WHERE EXISTS(SELECT 1 FROM channel_post_facts p "
                    + "WHERE p.dialog_id=channel_post_snapshots.dialog_id AND p.mid=channel_post_snapshots.mid AND p.day_key LIKE ?)",
                    new Object[]{year + "-%"});
                d.delete("channel_post_facts", "day_key LIKE ?", new String[]{year + "-%"});
                d.delete("concept_facts", "day_key LIKE ?", new String[]{year + "-%"});
                d.delete("call_facts", "day_key LIKE ?", new String[]{year + "-%"});
                d.delete("call_watermarks", "year = ?", arg);
                d.delete("story_watermarks", "year = ?", arg);
                d.delete("story_facts", "day_key LIKE ?", new String[]{year + "-%"});
                d.delete("local_reaction_facts", "year=?", arg);
                d.delete("reaction_scan_cursors", "year=?", arg);
                d.delete("dialog_intervals", "year = ?", arg);
                d.delete("dirty_ranges", "year = ?", arg);
                d.delete("daily_artist_mentions", "year = ?", arg);
                d.delete("profile_music_cache", "year = ?", arg);
                d.delete("daily_own_channels", "year = ?", arg);
                d.delete("daily_fav_channels", "year = ?", arg);
                d.delete("year_highlights", "year = ?", arg);
                d.delete("dialog_watermarks", "year = ?", arg);
                d.delete("pair_results", "year = ?", arg);
                d.delete("pair_watermarks", "year = ?", arg);
                d.delete("pair_phrase_stats", "year = ?", arg);
                d.delete("ai_manifests", "year = ?", arg);
                d.delete("deck_manifests", "year = ?", arg);
                d.delete("activity_events", "observed_at>=? AND observed_at<=?",
                    new String[]{String.valueOf(playbackBounds[0]), String.valueOf(playbackBounds[1])});
                d.delete("sync_meta", "k IN (?,?,?)", new String[]{"local_seed_" + year, "fav_react_scan_" + year, "profile_music_ts_" + year});
                d.delete("sync_meta", "k GLOB ? OR k GLOB ?", new String[]{"ch_reconcile_" + year + "_*", "ch_reconcile_state_" + year + "_*"});
                final TreeSet<Integer> savedPending = readYearSet(metaInDb(d, META_SAVED_PENDING));
                if (savedPending.remove(year)) {
                    putMetaInDb(d, META_SAVED_PENDING, joinYears(savedPending));
                    if (savedPending.isEmpty()) {
                        putMetaInDb(d, META_SAVED_STATE, "complete");
                        d.delete("sync_meta", "k IN (?,?,?)", new String[]{"saved_backup_sha256", "saved_backup_length", "saved_migration_error"});
                    }
                }
                d.execSQL("DELETE FROM sticker_meta WHERE doc_id NOT IN (SELECT DISTINCT doc_id FROM daily_stickers)");
                d.setTransactionSuccessful();
                dataRevision.incrementAndGet();
                cachedYearStats = null;
                cachedYearRev = -1;
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                d.endTransaction();
            }
            try { d.execSQL("PRAGMA wal_checkpoint(TRUNCATE)"); } catch (Throwable ignore) {}
            if ("complete".equals(metaInDb(d, META_SAVED_STATE))) {
                new File(dbFile.getAbsolutePath() + ".pre-saved-v7.bak").delete();
                new File(dbFile.getAbsolutePath() + ".pre-saved-v7.tmp").delete();
            }
        }
        IosgramWrappedAi.clearYear(account, year);
    }

    /** Explicitly wipes ALL stored Wrapped / daily statistics for this account. */
    public void deleteAll() {
        synchronized (accountLifecycleLock(account)) { deleteAllLocked(); }
    }

    private void deleteAllLocked() {
        pauseSync();
        cancelDuet();
        ACCOUNT_GENERATIONS.incrementAndGet(account);
        synchronized (pendingRebuildYears) {
            derivedRebuildEpoch.incrementAndGet();
            pendingRebuildYears.clear();
            rebuildScheduled.set(false);
        }
        listeners.clear();
        floodUntilMs.set(0L);
        IosgramWrappedPlayback.clearAccount(account);
        IosgramWrappedAi.clearAccount(account);
        IosgramWrappedReelEncoder.cancelAccount(account);
        IosgramWrappedReelAudio.clearAccount(account);
        IosgramWrappedVisuals.clearAccount(account);
        synchronized (dbLock) {
            if (dbHelper != null) {
                try { dbHelper.close(); } catch (Throwable ignore) {}
                dbHelper = null;
                schemaReady = false;
                savedSeparationChecked = false;
            }
            final String base = dbFile.getAbsolutePath();
            //noinspection ResultOfMethodCallIgnored
            dbFile.delete();
            //noinspection ResultOfMethodCallIgnored
            new File(base + "-wal").delete();
            //noinspection ResultOfMethodCallIgnored
            new File(base + "-shm").delete();
            new File(base + ".pre-saved-v7.bak").delete();
            new File(base + ".pre-saved-v7.tmp").delete();
            dataRevision.incrementAndGet();
            cachedYearStats = null;
        }
        IosgramWrappedCanvas.clearAccountPreferences(account);
        clearAccountScopedPreferences(account);
        deleteStage2Directory(new File(ApplicationLoader.applicationContext.getCacheDir(), "iosgram_wrapped_exports_" + account));
        lastState = new SyncState(false, false, currentYear(), 0, 0, 0, "", 0, 0L);
    }

    private static void clearAccountScopedPreferences(int account) {
        IosgramConfig.prefs().edit()
            .remove("wrapped_atlas_privacy_" + account)
            .remove(KEY_DUET_OPT_IN + "_" + account)
            .remove(KEY_DUET_EXCLUDED + "_" + account)
            .apply();
    }

    private static void deleteStage2Directory(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) {
            if (child.isDirectory()) deleteStage2Directory(child); else child.delete();
        }
        file.delete();
    }

    // ---- Listener & sync status ---------------------------------------------------------------

    public void addListener(SyncListener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public void removeListener(SyncListener l) {
        listeners.remove(l);
    }

    public boolean isSyncing() {
        final SyncPermit permit = runningSyncPermit.get();
        return IosgramWrappedSyncPolicy.isPermitWriteAllowed(permit, activeSyncPermit.get(),
            permit != null ? permit.epoch : 0, syncEpoch.get(), permit != null ? permit.generation : -1,
            ACCOUNT_GENERATIONS.get(account), permit == null || permit.cancelRequested.get());
    }

    public SyncState getSyncState() {
        final SyncState st = lastState;
        final int floodSec = (int) Math.min(Integer.MAX_VALUE,
            Math.max(0L, (floodUntilMs.get() - System.currentTimeMillis() + 999L) / 1000L));
        if (floodSec == st.floodWaitSec) return st;
        return new SyncState(st.running, st.softAuto, st.year, st.dialogsDone, st.dialogsTotal,
            st.messagesAdded, st.currentName, floodSec, st.lastSyncTs, st.resumeScheduled && floodSec > 0);
    }

    public void pauseSync() {
        final SyncState paused;
        synchronized (syncControlLock) {
            floodScheduleEpoch.incrementAndGet();
            syncEpoch.incrementAndGet();
            final SyncPermit active = activeSyncPermit.getAndSet(null);
            final SyncPermit running = runningSyncPermit.getAndSet(null);
            if (active != null) active.cancelRequested.set(true);
            if (running != null && running != active) running.cancelRequested.set(true);
            final SyncState prev = lastState;
            paused = new SyncState(false, prev.softAuto, prev.year, prev.dialogsDone, prev.dialogsTotal,
                prev.messagesAdded, "", 0, prev.lastSyncTs, false);
            lastState = paused;
        }
        final int generation = ACCOUNT_GENERATIONS.get(account);
        final ArrayList<SyncListener> snapshot = new ArrayList<>(listeners);
        if (!snapshot.isEmpty()) AndroidUtilities.runOnUIThread(() -> {
            if (generation != ACCOUNT_GENERATIONS.get(account) || lastState != paused) return;
            for (SyncListener l : snapshot) {
                try { l.onSyncProgress(paused); } catch (Throwable ignore) {}
            }
        });
    }

    private SyncPermit currentSyncPermit() { return syncPermit.get(); }

    private boolean isPermitCurrent(SyncPermit permit) {
        return permit != null && IosgramWrappedSyncPolicy.isPermitWriteAllowed(permit, activeSyncPermit.get(),
            permit.epoch, syncEpoch.get(), permit.generation, ACCOUNT_GENERATIONS.get(account), false);
    }

    private boolean isSyncActive() {
        final SyncPermit permit = currentSyncPermit();
        return IosgramWrappedSyncPolicy.isPermitWriteAllowed(permit, activeSyncPermit.get(),
            permit != null ? permit.epoch : 0, syncEpoch.get(), permit != null ? permit.generation : -1,
            ACCOUNT_GENERATIONS.get(account), permit == null || permit.cancelRequested.get());
    }

    private boolean isSyncCancelled() {
        final SyncPermit permit = currentSyncPermit();
        return permit == null || permit.cancelRequested.get() || !isPermitCurrent(permit);
    }

    private void requestSyncCancellation() {
        final SyncPermit permit = currentSyncPermit();
        if (permit != null) permit.cancelRequested.set(true);
    }

    private void fenceSyncAfterWorkerTimeout() {
        final SyncPermit permit = currentSyncPermit();
        synchronized (syncControlLock) {
            if (!isPermitCurrent(permit)) {
                if (permit != null) permit.cancelRequested.set(true);
                return; // a paused/retired coordinator must never invalidate its successor's epoch
            }
            syncEpoch.incrementAndGet();
            permit.cancelRequested.set(true);
        }
    }

    private boolean isSyncWriteAllowedState(int epoch, int generation) {
        final SyncPermit permit = activeSyncPermit.get();
        return permit != null && permit.epoch == epoch && permit.generation == generation
            && !permit.cancelRequested.get() && isPermitCurrent(permit);
    }

    /** Call only while holding dbLock, before db() can reopen a wiped database. */
    private boolean isSyncWriteAllowedLocked() {
        return isSyncActive();
    }

    private void setSyncMeta(String key, String value) {
        synchronized (dbLock) {
            if (!isSyncWriteAllowedLocked()) return;
            putMetaInDb(db(), key, value);
        }
    }

    private void setMetaForGeneration(String key, String value, int generation) {
        synchronized (dbLock) {
            if (generation != ACCOUNT_GENERATIONS.get(account) || !dbFile.exists()) return;
            putMetaInDb(db(), key, value);
        }
    }

    private void emitProgress(SyncState st) {
        final SyncPermit permit = currentSyncPermit();
        synchronized (syncControlLock) {
            if (!isPermitCurrent(permit) || st.running && permit.cancelRequested.get() && !permit.floodYielded) return;
            lastState = st;
        }
        if (listeners.isEmpty()) return;
        final int generation = ACCOUNT_GENERATIONS.get(account);
        final ArrayList<SyncListener> snapshot = new ArrayList<>(listeners);
        AndroidUtilities.runOnUIThread(() -> {
            if (generation != ACCOUNT_GENERATIONS.get(account) || lastState != st) return;
            for (SyncListener l : snapshot) {
                try { l.onSyncProgress(st); } catch (Throwable ignore) {}
            }
        });
    }

    private void emitFinished(SyncPermit permit, int year, int added, boolean completed, boolean ownsCoordinator,
                              boolean resumeScheduled) {
        if (!ownsCoordinator) return; // pauseSync already published the authoritative paused state
        final int floodSec = (int) Math.min(Integer.MAX_VALUE,
            Math.max(0L, (floodUntilMs.get() - System.currentTimeMillis() + 999L) / 1000L));
        final long lastSyncTs = getLastSyncTs();
        final SyncState st;
        synchronized (syncControlLock) {
            if (!IosgramWrappedSyncPolicy.canPublishFinishedState(activeSyncPermit.get(), runningSyncPermit.get(),
                permit.epoch + 1, syncEpoch.get(), permit.generation, ACCOUNT_GENERATIONS.get(account))) return;
            st = new SyncState(false, false, year, lastState.dialogsDone, lastState.dialogsTotal,
                added, "", floodSec, lastSyncTs, resumeScheduled && floodSec > 0);
            lastState = st;
        }
        if (listeners.isEmpty()) return;
        final ArrayList<SyncListener> snapshot = new ArrayList<>(listeners);
        AndroidUtilities.runOnUIThread(() -> {
            if (permit.generation != ACCOUNT_GENERATIONS.get(account) || lastState != st) return;
            for (SyncListener l : snapshot) {
                try { l.onSyncFinished(year, added, completed, permit.epoch); } catch (Throwable ignore) {}
            }
        });
    }

    // ---- Date key helpers & explicit account-year timezone policy ----------------------------

    public static final class YearTimeZoneInfo {
        public final String zoneId;
        public final boolean assumed;
        public final boolean mismatch;
        YearTimeZoneInfo(String zoneId, boolean assumed, boolean mismatch) {
            this.zoneId = zoneId; this.assumed = assumed; this.mismatch = mismatch;
        }
    }

    public static int currentYear() {
        return Calendar.getInstance().get(Calendar.YEAR);
    }

    public String accountTimeZoneId() {
        return timeZoneInfo(0).zoneId;
    }

    public int currentAccountYear() {
        final Calendar now = Calendar.getInstance(IosgramWrappedTimePolicy.zone(accountTimeZoneId()));
        return now.get(Calendar.YEAR);
    }

    public String todayKeyForAccount() {
        return IosgramWrappedTimePolicy.dayKey(System.currentTimeMillis() / 1000L, accountTimeZoneId());
    }

    /** Wall-clock day of playback observation; intentionally not rewritten after travel. */
    public static String todayKey() {
        return formatDayKey(System.currentTimeMillis());
    }

    public static String formatDayKey(long millis) {
        final Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return String.format(Locale.US, "%04d-%02d-%02d",
            c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    /** Caller supplies the explicit zone on {@code reusable}; this method never adopts the current device zone. */
    public static String dayKeyFromUnix(long unixSec, Calendar reusable) {
        reusable.setTimeInMillis(unixSec * 1000L);
        return String.format(Locale.US, "%04d-%02d-%02d",
            reusable.get(Calendar.YEAR), reusable.get(Calendar.MONTH) + 1, reusable.get(Calendar.DAY_OF_MONTH));
    }

    public static String dayKeyFromUnix(int unixSec, Calendar reusable) {
        return dayKeyFromUnix((long) unixSec, reusable);
    }

    public YearTimeZoneInfo timeZoneInfo(int requestedYear) {
        final int generation = ACCOUNT_GENERATIONS.get(account);
        synchronized (dbLock) {
            if (generation != ACCOUNT_GENERATIONS.get(account)) {
                return new YearTimeZoneInfo("UTC", true, true);
            }
            final SQLiteDatabase d = db();
            try (Cursor c = d.rawQuery("SELECT zone_id,assumed,mismatch FROM account_time_policy WHERE id=1", null)) {
                if (c.moveToFirst()) {
                    final String stored = c.getString(0);
                    if (IosgramWrappedTimePolicy.isValidZoneId(stored)) {
                        return new YearTimeZoneInfo(stored, c.getInt(1) != 0, c.getInt(2) != 0);
                    }
                }
            }
            final ArrayList<IosgramWrappedTimePolicy.Sample> samples = new ArrayList<>();
            try (Cursor c = d.rawQuery("SELECT ts_utc,tz_offset_min FROM message_facts "
                + "WHERE deleted=0 GROUP BY CAST(ts_utc/2592000 AS INTEGER) ORDER BY ts_utc LIMIT 96", null)) {
                while (c.moveToNext()) samples.add(new IosgramWrappedTimePolicy.Sample(c.getLong(0), c.getInt(1)));
            }
            try (Cursor c = d.rawQuery("SELECT ts_utc,tz_offset_min FROM channel_post_facts "
                + "WHERE deleted=0 GROUP BY CAST(ts_utc/2592000 AS INTEGER) ORDER BY ts_utc LIMIT 96", null)) {
                while (c.moveToNext()) samples.add(new IosgramWrappedTimePolicy.Sample(c.getLong(0), c.getInt(1)));
            }
            boolean legacy = !samples.isEmpty();
            if (!legacy) {
                try (Cursor c = d.rawQuery("SELECT 1 FROM daily_totals LIMIT 1", null)) { legacy = c.moveToFirst(); }
                if (!legacy) try (Cursor c = d.rawQuery("SELECT 1 FROM daily_saved LIMIT 1", null)) { legacy = c.moveToFirst(); }
                if (!legacy) try (Cursor c = d.rawQuery("SELECT 1 FROM call_facts LIMIT 1", null)) { legacy = c.moveToFirst(); }
                if (!legacy) try (Cursor c = d.rawQuery("SELECT 1 FROM story_facts LIMIT 1", null)) { legacy = c.moveToFirst(); }
            }
            final IosgramWrappedTimePolicy.Inference inferred = IosgramWrappedTimePolicy.infer(
                legacy, IosgramWrappedTimePolicy.deviceZoneId(), samples);
            final long now = System.currentTimeMillis();
            d.execSQL("INSERT OR REPLACE INTO account_time_policy"
                    + "(id,zone_id,policy,assumed,mismatch,locked_at,updated_at) VALUES(1,?,?,?,?,?,?)",
                new Object[]{inferred.zoneId, inferred.assumed ? "legacy_assumed" : "locked_device",
                    inferred.assumed ? 1 : 0, inferred.mismatch ? 1 : 0, now, now});
            return new YearTimeZoneInfo(inferred.zoneId, inferred.assumed, inferred.mismatch);
        }
    }

    public String timeZoneIdForYear(int year) {
        return timeZoneInfo(year).zoneId;
    }

    public Calendar calendarForYear(int year) {
        return Calendar.getInstance(IosgramWrappedTimePolicy.zone(timeZoneIdForYear(year)));
    }

    public String timeZonePolicySummary(int year) {
        final YearTimeZoneInfo info = timeZoneInfo(year);
        if (info.mismatch) return info.zoneId + " • legacy offsets differ; authoritative resync recommended";
        return info.zoneId + (info.assumed ? " • inferred from legacy offsets" : " • locked at first sync");
    }

    public static int epochDayFromKey(String dayKey) {
        if (dayKey == null || dayKey.length() < 10) return 0;
        try {
            final int y = Integer.parseInt(dayKey.substring(0, 4));
            final int m = Integer.parseInt(dayKey.substring(5, 7));
            final int d = Integer.parseInt(dayKey.substring(8, 10));
            final Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            c.clear();
            c.set(y, m - 1, d, 0, 0, 0);
            return (int) Math.floorDiv(c.getTimeInMillis(), 86_400_000L);
        } catch (Exception e) {
            return 0;
        }
    }

    public static String shiftDayKey(String dayKey, int deltaDays) {
        final int ed = epochDayFromKey(dayKey) + deltaDays;
        final Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.setTimeInMillis(ed * 86_400_000L);
        return String.format(Locale.US, "%04d-%02d-%02d",
            c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    /** Returns yyyy-MM-dd for the Monday of the week containing {@code dayKey}. */
    public static String mondayOfKey(String dayKey) {
        final int ed = epochDayFromKey(dayKey);
        final int wd = Math.floorMod(ed + 3, 7); // 1970-01-01 = Thu -> 0=Mon..6=Sun
        return shiftDayKey(dayKey, -wd);
    }

    public static int daysInMonth(int year, int month1to12) {
        final Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.clear();
        c.set(year, Math.max(0, Math.min(11, month1to12 - 1)), 1);
        return c.getActualMaximum(Calendar.DAY_OF_MONTH);
    }

    private int[] yearUnixBounds(int year) {
        final int target = year > 0 ? year : currentAccountYear();
        return IosgramWrappedTimePolicy.yearBounds(year, timeZoneIdForYear(target), System.currentTimeMillis() / 1000L);
    }

    // ---- Available ranges ---------------------------------------------------------------------

    public List<Integer> getAvailableYears() {
        final List<Integer> res = new ArrayList<>();
        synchronized (dbLock) {
            if (!dbFile.exists()) return res;
            final SQLiteDatabase d = db();
            try (Cursor c = d.rawQuery(
                "SELECT DISTINCT year FROM daily_totals WHERE msg_count > 0 AND year > 2012 "
                    + "UNION SELECT DISTINCT year FROM daily_own_channels WHERE post_count > 0 AND year > 2012 "
                    + "UNION SELECT DISTINCT year FROM daily_saved WHERE item_count > 0 AND year > 2012 "
                    + "UNION SELECT DISTINCT CAST(substr(day_key,1,4) AS INTEGER) FROM call_facts WHERE deleted=0 "
                    + "UNION SELECT DISTINCT CAST(substr(day_key,1,4) AS INTEGER) FROM story_facts WHERE deleted=0 "
                    + "ORDER BY 1 DESC", null)) {
                while (c.moveToNext()) if (c.getInt(0) > 2012) res.add(c.getInt(0));
            } catch (Throwable e) {
                FileLog.e(e);
            }
            for (Integer year : readYearSet(metaInDb(d, META_SAVED_PENDING))) {
                if (!res.contains(year)) res.add(year);
            }
        }
        Collections.sort(res, Collections.reverseOrder());
        return res;
    }

    /** Returns sorted DESC list of {@code "YYYY-MM"} keys that contain activity. */
    public List<String> getAvailableMonths() {
        final List<String> res = new ArrayList<>();
        synchronized (dbLock) {
            if (!dbFile.exists()) return res;
            try (Cursor c = db().rawQuery(
                "SELECT DISTINCT substr(day_key, 1, 7) AS ym FROM daily_totals WHERE msg_count > 0 "
                    + "UNION SELECT DISTINCT substr(day_key, 1, 7) AS ym FROM daily_own_channels WHERE post_count > 0 "
                    + "UNION SELECT DISTINCT substr(day_key, 1, 7) AS ym FROM daily_saved WHERE item_count > 0 "
                    + "UNION SELECT DISTINCT substr(day_key, 1, 7) AS ym FROM call_facts WHERE deleted=0 "
                    + "UNION SELECT DISTINCT substr(day_key, 1, 7) AS ym FROM story_facts WHERE deleted=0 "
                    + "ORDER BY ym DESC", null)) {
                while (c.moveToNext()) res.add(c.getString(0));
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return res;
    }

    /** Returns sorted DESC list of Monday {@code "yyyy-MM-dd"} keys for weeks with activity. */
    public List<String> getAvailableWeeks() {
        final List<String> days = getAvailableDays(400);
        final List<String> weeks = new ArrayList<>();
        final HashSet<String> seen = new HashSet<>();
        for (String d : days) {
            final String mon = mondayOfKey(d);
            if (seen.add(mon)) weeks.add(mon);
        }
        Collections.sort(weeks, Collections.reverseOrder());
        return weeks;
    }

    /** Returns sorted DESC list of {@code "yyyy-MM-dd"} keys with activity. */
    public List<String> getAvailableDays(int limit) {
        final List<String> res = new ArrayList<>();
        synchronized (dbLock) {
            if (!dbFile.exists()) return res;
            try (Cursor c = db().rawQuery(
                "SELECT day_key FROM daily_totals WHERE msg_count > 0 "
                    + "UNION SELECT day_key FROM daily_own_channels WHERE post_count > 0 "
                    + "ORDER BY day_key DESC LIMIT ?",
                new String[]{String.valueOf(Math.max(1, limit))})) {
                while (c.moveToNext()) res.add(c.getString(0));
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return res;
    }

    // ---- Queries: Day / Week / Month / Year / All-time ----------------------------------------

    public PeriodStats loadYearIfCurrent(int year, int expectedGeneration) {
        synchronized (dbLock) {
            if (expectedGeneration != ACCOUNT_GENERATIONS.get(account)) return null;
            final PeriodStats stats = loadYear(year);
            return expectedGeneration == ACCOUNT_GENERATIONS.get(account) ? stats : null;
        }
    }

    public PeriodStats loadYear(int year) {
        synchronized (dbLock) {
            final int rev = dataRevision.get();
            final PeriodStats cached = cachedYearStats;
            if (cached != null && cachedYearKey == year && cachedYearRev == rev) {
                return cached;
            }
            final String start = year > 0 ? String.format(Locale.US, "%04d-01-01", year) : "2010-01-01";
            final String end = year > 0 ? String.format(Locale.US, "%04d-12-31", year) : "2099-12-31";
            final PeriodStats st = queryRange(start, end, year, 10, 12, 18, 28);
            st.year = year;
            if (year > 0) {
                st.prevPeriodMessages = sumMessages(
                    String.format(Locale.US, "%04d-01-01", year - 1),
                    String.format(Locale.US, "%04d-12-31", year - 1));
                st.highlight = loadYearHighlight(year);
                fillWatermarkCounts(st, year);
            } else {
                st.highlight = loadAllTimeHighlight();
                fillWatermarkCounts(st, 0);
            }
            st.interestEvolution = loadInterestEvolution(start, end);
            st.musicSummary = loadMusicSummary(start, end, year);
            st.activityCoverage = loadActivityCoverageLocked(year);
            cachedYearKey = year;
            cachedYearRev = rev;
            cachedYearStats = st;
            return st;
        }
    }

    private IosgramWrappedTopics.InterestEvolution loadInterestEvolution(String startKey, String endKey) {
        final HashMap<Integer, Map<String, Integer>> monthlyTopics = new HashMap<>();
        final HashMap<String, Map<String, Integer>> sampleFreqs = new HashMap<>();
        boolean hadDirectTopicRows = false;

        synchronized (dbLock) {
            if (dbFile.exists()) {
                final SQLiteDatabase d = db();
                try (Cursor c = d.rawQuery(
                    "SELECT day_key, topic_id, sample_words, cnt FROM daily_topics "
                        + "WHERE day_key >= ? AND day_key <= ? AND cnt > 0",
                    new String[]{startKey, endKey})) {
                    while (c.moveToNext()) {
                        hadDirectTopicRows = true;
                        final String dk = c.getString(0);
                        final String topicId = c.getString(1);
                        final String samplesCsv = c.getString(2);
                        final int cnt = c.getInt(3);
                        final int mo = parseMonth0to11(dk);
                        if (mo >= 0 && !TextUtils.isEmpty(topicId) && cnt > 0) {
                            Map<String, Integer> mm = monthlyTopics.get(mo);
                            if (mm == null) monthlyTopics.put(mo, mm = new HashMap<>());
                            final Integer prev = mm.get(topicId);
                            mm.put(topicId, (prev == null ? 0 : prev) + cnt);
                            if (!TextUtils.isEmpty(samplesCsv)) {
                                Map<String, Integer> sf = sampleFreqs.get(topicId);
                                if (sf == null) sampleFreqs.put(topicId, sf = new HashMap<>());
                                for (String sw : samplesCsv.split(",")) {
                                    final String clean = sw.trim();
                                    if (!clean.isEmpty()) {
                                        final Integer sp = sf.get(clean);
                                        sf.put(clean, (sp == null ? 0 : sp) + cnt);
                                    }
                                }
                            }
                        }
                    }
                } catch (Throwable ignore) {}

                // Seamless fallback / supplement from daily_words for v3 databases upgraded in-place
                if (!hadDirectTopicRows) {
                    try (Cursor c = d.rawQuery(
                        "SELECT substr(day_key, 6, 2) AS mo, word, SUM(cnt) FROM daily_words "
                            + "WHERE day_key >= ? AND day_key <= ? GROUP BY mo, word",
                        new String[]{startKey, endKey})) {
                        while (c.moveToNext()) {
                            int mo = -1;
                            try { mo = Integer.parseInt(c.getString(0)) - 1; } catch (Exception ignore) {}
                            final String word = c.getString(1);
                            final int cnt = c.getInt(2);
                            if (mo < 0 || mo >= 12 || cnt <= 0 || TextUtils.isEmpty(word)) continue;
                            final IosgramWrappedTopics.TopicDef def = IosgramWrappedTopics.classifyWord(word);
                            if (def != null) {
                                Map<String, Integer> mm = monthlyTopics.get(mo);
                                if (mm == null) monthlyTopics.put(mo, mm = new HashMap<>());
                                final Integer prev = mm.get(def.id);
                                mm.put(def.id, (prev == null ? 0 : prev) + cnt);
                                Map<String, Integer> sf = sampleFreqs.get(def.id);
                                if (sf == null) sampleFreqs.put(def.id, sf = new HashMap<>());
                                final Integer sp = sf.get(word);
                                sf.put(word, (sp == null ? 0 : sp) + cnt);
                            }
                        }
                    } catch (Throwable ignore) {}
                }
            }
        }
        return IosgramWrappedTopics.analyzeYearEvolution(monthlyTopics, sampleFreqs);
    }

    private IosgramWrappedMusic.MusicYearSummary loadMusicSummary(String startKey, String endKey, int targetYear) {
        final TimeZone musicZone = IosgramWrappedTimePolicy.zone(accountTimeZoneId());
        final int accountYear = Calendar.getInstance(musicZone).get(Calendar.YEAR);
        final boolean includeCurrentSnapshot = targetYear <= 0 || targetYear == accountYear;
        final List<IosgramWrappedMusic.RawMusicEvent> events = new ArrayList<>();
        final HashMap<Long, Integer> allTimeDatedPlayerPlaysByDoc = new HashMap<>();
        final HashMap<String, IosgramWrappedMusic.RawMusicEvent> datedPlayerEvents = new HashMap<>();
        final HashMap<String, Integer> mentionCounts = new HashMap<>();
        final HashMap<String, Integer> periodWords = new HashMap<>();
        final HashMap<String, String> apiGenreCache = new HashMap<>();
        boolean hasUndatedCumulativePlays = false;

        // 1 & 3: Dated daily_music rows, daily_artist_mentions, daily_words fallback, and artist_genre_cache
        synchronized (dbLock) {
            if (dbFile.exists()) {
                final SQLiteDatabase d = db();
                if (includeCurrentSnapshot) {
                    try (Cursor c = d.rawQuery("SELECT doc_id,SUM(cnt) FROM daily_music "
                        + "WHERE source_type=? AND doc_id<>0 GROUP BY doc_id",
                        new String[]{String.valueOf(IosgramWrappedMusic.SOURCE_PLAYER_LISTEN)})) {
                        while (c.moveToNext()) allTimeDatedPlayerPlaysByDoc.put(c.getLong(0), c.getInt(1));
                    } catch (Throwable ignore) {}
                }
                try (Cursor c = d.rawQuery(
                    "SELECT day_key, source_type, doc_id, title, artist, genre, duration_sec, cnt "
                        + "FROM daily_music WHERE day_key >= ? AND day_key <= ? AND cnt > 0",
                    new String[]{startKey, endKey})) {
                    while (c.moveToNext()) {
                        final int mo = parseMonth0to11(c.getString(0));
                        final int src = c.getInt(1);
                        final long docId = c.getLong(2);
                        final String title = c.getString(3);
                        final String artist = c.getString(4);
                        final String genre = c.getString(5);
                        final int dur = c.getInt(6);
                        final int cnt = c.getInt(7);
                        IosgramWrappedMusic.RawMusicEvent raw = new IosgramWrappedMusic.RawMusicEvent(docId, title, artist, genre, dur, src, cnt, mo);
                        events.add(raw);
                        if (src == IosgramWrappedMusic.SOURCE_PLAYER_LISTEN && mo >= 0) {
                            String playerKey = mo + "|" + IosgramWrappedMusic.canonicalTrackKey(docId, title, artist);
                            if (!datedPlayerEvents.containsKey(playerKey)) datedPlayerEvents.put(playerKey, raw);
                        }
                    }
                } catch (Throwable ignore) {}

                // 1b: Exact monotonic listened milliseconds, joined by month + canonical key (never estimated play×duration).
                try (Cursor c = d.rawQuery("SELECT substr(day_key,1,7), track_key, SUM(listened_ms), MAX(doc_id) "
                    + "FROM daily_track_listens WHERE day_key >= ? AND day_key <= ? AND listened_ms > 0 "
                    + "GROUP BY substr(day_key,1,7), track_key", new String[]{startKey, endKey})) {
                    while (c.moveToNext()) {
                        int mo = parseMonth0to11(c.getString(0) + "-01");
                        String trackKey = c.getString(1);
                        long listenedSec = Math.max(0L, c.getLong(2) / 1000L);
                        long docId = c.getLong(3);
                        if (mo < 0 || listenedSec <= 0) continue;
                        IosgramWrappedMusic.RawMusicEvent raw = datedPlayerEvents.get(mo + "|" + trackKey);
                        if (raw != null) { raw.listenedSeconds += listenedSec; continue; }
                        String title = "", artist = ""; int duration = 0;
                        try (Cursor meta = d.rawQuery("SELECT title, artist, duration_sec FROM music_listen_sessions "
                            + "WHERE track_key = ? ORDER BY qualified_at DESC LIMIT 1", new String[]{trackKey})) {
                            if (meta.moveToFirst()) { title = meta.getString(0); artist = meta.getString(1); duration = meta.getInt(2); }
                        }
                        events.add(new IosgramWrappedMusic.RawMusicEvent(docId, title, artist, "", duration,
                            IosgramWrappedMusic.SOURCE_PLAYER_LISTEN, 0, mo, listenedSec));
                    }
                } catch (Throwable ignore) {}

                // 2: User's own Telegram profile saved music cache
                try (Cursor c = targetYear > 0 ? d.rawQuery(
                    "SELECT doc_id, title, artist, genre, duration_sec, date_sec "
                        + "FROM profile_music_cache WHERE year = ? ORDER BY idx ASC",
                    new String[]{String.valueOf(targetYear)}) : d.rawQuery(
                    "SELECT doc_id, title, artist, genre, duration_sec, date_sec "
                        + "FROM profile_music_cache ORDER BY year ASC,idx ASC", null)) {
                    while (c.moveToNext()) {
                        final long docId = c.getLong(0);
                        final String title = c.getString(1);
                        final String artist = c.getString(2);
                        final String genre = c.getString(3);
                        final int dur = c.getInt(4);
                        final int dateSec = c.getInt(5);
                        final int mo = IosgramWrappedMusic.monthForUnixInYear(dateSec, targetYear, musicZone);
                        events.add(new IosgramWrappedMusic.RawMusicEvent(
                            docId, title, artist, genre, dur, IosgramWrappedMusic.SOURCE_PROFILE_MUSIC, 1, mo));
                    }
                } catch (Throwable ignore) {}

                // 2b: Explicit band/artist mentions captured from message text
                try (Cursor c = d.rawQuery(
                    "SELECT display_name, SUM(cnt) s FROM daily_artist_mentions "
                        + "WHERE day_key >= ? AND day_key <= ? GROUP BY artist_key ORDER BY s DESC LIMIT 40",
                    new String[]{startKey, endKey})) {
                    while (c.moveToNext()) {
                        final String disp = c.getString(0);
                        final int s = c.getInt(1);
                        if (!TextUtils.isEmpty(disp) && s > 0) {
                            final Integer prev = mentionCounts.get(disp);
                            mentionCounts.put(disp, (prev == null ? 0 : prev) + s);
                        }
                    }
                } catch (Throwable ignore) {}

                // 2c: Retroactive word scan from daily_words so already-synced chats immediately surface band mentions
                try (Cursor c = d.rawQuery(
                    "SELECT word, SUM(cnt) s FROM daily_words "
                        + "WHERE day_key >= ? AND day_key <= ? GROUP BY word HAVING s >= 1 LIMIT 800",
                    new String[]{startKey, endKey})) {
                    while (c.moveToNext()) {
                        final String w = c.getString(0);
                        final int s = c.getInt(1);
                        if (!TextUtils.isEmpty(w) && s > 0) {
                            periodWords.put(w, s);
                        }
                    }
                } catch (Throwable ignore) {}

                // 2d: Cached external API genre lookups
                try (Cursor c = d.rawQuery("SELECT artist_key, genre FROM artist_genre_cache", null)) {
                    while (c.moveToNext()) {
                        final String ak = c.getString(0);
                        final String g = c.getString(1);
                        if (!TextUtils.isEmpty(ak) && !TextUtils.isEmpty(g) && !"_".equals(g)) {
                            apiGenreCache.put(ak, g);
                        }
                    }
                } catch (Throwable ignore) {}
            }
        }

        // Also include live in-memory SavedMusicList from MediaController if profile_music_cache isn't populated yet
        if (includeCurrentSnapshot) {
            try {
                final long selfId = UserConfig.getInstance(account).getClientUserId();
                final org.telegram.messenger.MediaController mc = org.telegram.messenger.MediaController.getInstance();
                final MessagesController.SavedMusicList sml = (mc != null
                    && mc.currentSavedMusicList != null
                    && mc.currentSavedMusicList.currentAccount == account
                    && mc.currentSavedMusicList.dialogId == selfId) ? mc.currentSavedMusicList : null;
                if (sml != null && sml.list != null && !sml.list.isEmpty()) {
                    boolean alreadyHasProfile = false;
                    for (IosgramWrappedMusic.RawMusicEvent ev : events) {
                        if (ev.sourceType == IosgramWrappedMusic.SOURCE_PROFILE_MUSIC) {
                            alreadyHasProfile = true;
                            break;
                        }
                    }
                    if (!alreadyHasProfile) {
                        for (MessageObject mo : sml.list) {
                            if (mo == null) continue;
                            final TLRPC.Document doc = mo.getDocument();
                            if (doc == null) continue;
                            events.add(new IosgramWrappedMusic.RawMusicEvent(
                                doc.id, mo.getMusicTitle(), mo.getMusicAuthor(), "",
                                (int) Math.round(mo.getDuration()), IosgramWrappedMusic.SOURCE_PROFILE_MUSIC, 1, -1));
                        }
                    }
                }
            } catch (Throwable ignore) {}
        }

        // 4: Residual lifetime counter after subtracting dated plays across ALL years. Kept out of period rankings.
        if (includeCurrentSnapshot) {
            try {
                final IosgramMusicLibrary lib = IosgramMusicLibrary.get(account);
                if (lib != null) {
                    for (IosgramMusicLibrary.Track tr : lib.songs()) {
                        if (tr == null) continue;
                        final int totalPlays = lib.playCount(tr.docId);
                        final Integer datedPlays = allTimeDatedPlayerPlaysByDoc.get(tr.docId);
                        final int undatedPlays = totalPlays - (datedPlays != null ? datedPlays : 0);
                        if (undatedPlays > 0) {
                            hasUndatedCumulativePlays = true;
                            events.add(IosgramWrappedMusic.RawMusicEvent.lifetimePlayerSnapshot(
                                tr.docId, tr.title, tr.artist, (int) Math.round(tr.duration), undatedPlays));
                        }
                    }
                }
            } catch (Throwable ignore) {}
        }

        // 5: Liked tracks in iOSgram player (carry exact likedAt Unix timestamps!)
        try {
            for (IosgramMusicLikes.Entry le : IosgramMusicLikes.all()) {
                if (le == null || le.account != account) continue;
                final int mo = IosgramWrappedMusic.monthForUnixInYear(le.likedAt, targetYear, musicZone);
                if (mo >= 0 || (le.likedAt <= 0 && includeCurrentSnapshot)) {
                    events.add(new IosgramWrappedMusic.RawMusicEvent(
                        le.documentId, le.title, le.performer, "", le.duration,
                        IosgramWrappedMusic.SOURCE_LIKED_TRACK, 1, mo));
                }
            }
        } catch (Throwable ignore) {}

        // 6: Local SAF folder entries connected by user (a current catalog snapshot, not retroactive plays)
        try {
            if (includeCurrentSnapshot) {
                for (IosgramSafMusic.SafEntry se : IosgramSafMusic.entries()) {
                    if (se == null) continue;
                    final int mo = IosgramWrappedMusic.monthForUnixInYear(se.dateSec, targetYear, musicZone);
                    events.add(new IosgramWrappedMusic.RawMusicEvent(
                        se.docId, se.title, se.artist, "", se.durationSec,
                        IosgramWrappedMusic.SOURCE_SAF_LOCAL, 1, mo));
                }
            }
        } catch (Throwable ignore) {}

        // Build map of user's own music library artists for mention matching + async iTunes API genre backfill
        final HashMap<String, String> userKnownArtists = collectUserKnownArtists(events);
        IosgramWrappedMusic.mergeArtistMentionsFromWordTable(periodWords, userKnownArtists, mentionCounts);

        final boolean ru = IosgramConfig.isRussian();
        final IosgramWrappedMusic.MusicYearSummary summary = IosgramWrappedMusic.buildSummary(
            events, hasUndatedCumulativePlays, mentionCounts, apiGenreCache, ru);

        // Non-blocking background Apple Music / iTunes genre lookup for any top artist without a known genre
        maybeResolveGenresViaApiAsync(summary);
        return summary;
    }

    private HashMap<String, String> collectUserKnownArtists(List<IosgramWrappedMusic.RawMusicEvent> events) {
        final HashMap<String, String> map = new HashMap<>();
        if (events != null) {
            for (IosgramWrappedMusic.RawMusicEvent ev : events) {
                if (ev == null || ev.artist.isEmpty() || IosgramWrappedMusic.isUnknownArtist(ev.artist)) continue;
                final String k = IosgramWrappedMusic.normalizeArtistKey(ev.artist);
                if (k.length() >= 4 && !map.containsKey(k)) {
                    map.put(k, ev.artist);
                }
            }
        }
        try {
            final IosgramMusicLibrary lib = IosgramMusicLibrary.get(account);
            if (lib != null) {
                for (IosgramMusicLibrary.Track tr : lib.songs()) {
                    if (tr == null || TextUtils.isEmpty(tr.artist) || IosgramWrappedMusic.isUnknownArtist(tr.artist)) continue;
                    final String k = IosgramWrappedMusic.normalizeArtistKey(tr.artist);
                    if (k.length() >= 4 && !map.containsKey(k)) {
                        map.put(k, tr.artist.trim());
                    }
                }
            }
        } catch (Throwable ignore) {}
        return map;
    }

    private void maybeResolveGenresViaApiAsync(IosgramWrappedMusic.MusicYearSummary summary) {
        if (summary == null) return;
        final List<String> candidates = new ArrayList<>();
        for (IosgramWrappedMusic.ArtistRank ar : summary.topArtists) {
            if (candidates.size() >= 8) break;
            if (!TextUtils.isEmpty(ar.artist) && !IosgramWrappedMusic.isUnknownArtist(ar.artist)) {
                candidates.add(ar.artist);
            }
        }
        for (IosgramWrappedMusic.MentionedArtist ma : summary.mentionedArtists) {
            if (candidates.size() >= 10) break;
            if (!TextUtils.isEmpty(ma.artist) && TextUtils.isEmpty(ma.genre)) {
                candidates.add(ma.artist);
            }
        }
        if (candidates.isEmpty() || !genreLookupInFlight.compareAndSet(false, true)) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            try {
                final long nowSec = System.currentTimeMillis() / 1000L;
                int resolvedAny = 0;
                for (String artist : candidates) {
                    final String normKey = IosgramWrappedMusic.normalizeArtistKey(artist);
                    if (normKey.isEmpty()) continue;
                    if (!IosgramWrappedMusic.inferGenreForArtist(artist, "", null, true).isEmpty()) {
                        continue; // already covered by built-in catalog
                    }
                    boolean skipCached = false;
                    synchronized (dbLock) {
                        if (dbFile.exists()) {
                            try (Cursor c = db().rawQuery(
                                "SELECT genre, updated_at FROM artist_genre_cache WHERE artist_key = ?",
                                new String[]{normKey})) {
                                if (c.moveToFirst()) {
                                    final String cachedG = c.getString(0);
                                    final long ts = c.getLong(1);
                                    if (!"_".equals(cachedG) || (nowSec - ts) < 7L * 86400L) {
                                        skipCached = true;
                                    }
                                }
                            } catch (Throwable ignore) {}
                        }
                    }
                    if (skipCached) continue;

                    String foundGenre = fetchItunesGenre(artist);
                    if (TextUtils.isEmpty(foundGenre)) {
                        foundGenre = "_";
                    } else {
                        resolvedAny++;
                    }
                    synchronized (dbLock) {
                        try {
                            db().execSQL(
                                "INSERT OR REPLACE INTO artist_genre_cache(artist_key, genre, updated_at) VALUES(?, ?, ?)",
                                new Object[]{normKey, foundGenre, nowSec});
                        } catch (Throwable ignore) {}
                    }
                }
                if (resolvedAny > 0) {
                    dataRevision.incrementAndGet();
                }
            } catch (Throwable ignore) {
            } finally {
                genreLookupInFlight.set(false);
            }
        });
    }

    private static String fetchItunesGenre(String artist) {
        if (TextUtils.isEmpty(artist)) return "";
        try {
            final String enc = java.net.URLEncoder.encode(artist, "UTF-8");
            final boolean cyr = IosgramWrappedArtLoader.hasCyrillicChars(artist);
            final String[] countries = cyr ? new String[]{"ru", "us"} : new String[]{"us", "ru"};
            for (String country : countries) {
                final String jsonStr = IosgramHttp.getString(
                    "https://itunes.apple.com/search?entity=musicArtist&limit=8&country=" + country + "&term=" + enc,
                    3500, 65536);
                if (!TextUtils.isEmpty(jsonStr)) {
                    final org.json.JSONObject root = new org.json.JSONObject(jsonStr);
                    final org.json.JSONArray arr = root.optJSONArray("results");
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            final org.json.JSONObject it = arr.optJSONObject(i);
                            if (it == null) continue;
                            final String cand = it.optString("artistName", "");
                            if (!IosgramWrappedArtLoader.isExactArtistMatch(artist, cand)) continue;
                            final String g = it.optString("primaryGenreName", "").trim();
                            if (!g.isEmpty()) return g;
                        }
                    }
                }
                final String songJson = IosgramHttp.getString(
                    "https://itunes.apple.com/search?entity=song&limit=8&country=" + country + "&term=" + enc,
                    3500, 65536);
                if (!TextUtils.isEmpty(songJson)) {
                    final org.json.JSONObject root = new org.json.JSONObject(songJson);
                    final org.json.JSONArray arr = root.optJSONArray("results");
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            final org.json.JSONObject it = arr.optJSONObject(i);
                            if (it == null) continue;
                            final String cand = it.optString("artistName", "");
                            if (!IosgramWrappedArtLoader.isExactArtistMatch(artist, cand)) continue;
                            final String g = it.optString("primaryGenreName", "").trim();
                            if (!g.isEmpty()) return g;
                        }
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        return "";
    }

    private static int parseMonth0to11(String dayKey) {
        if (dayKey == null || dayKey.length() < 7) return -1;
        try {
            final int m = Integer.parseInt(dayKey.substring(5, 7)) - 1;
            return (m >= 0 && m < 12) ? m : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    public PeriodStats loadMonth(int year, int month1to12) {
        final int dim = daysInMonth(year, month1to12);
        final String start = String.format(Locale.US, "%04d-%02d-01", year, month1to12);
        final String end = String.format(Locale.US, "%04d-%02d-%02d", year, month1to12, dim);
        final PeriodStats st = queryRange(start, end, year, 8, 8, 12, 16);
        st.year = year;
        st.daysInMonth = dim;
        final int py = month1to12 == 1 ? year - 1 : year;
        final int pm = month1to12 == 1 ? 12 : month1to12 - 1;
        st.prevPeriodMessages = sumMessages(
            String.format(Locale.US, "%04d-%02d-01", py, pm),
            String.format(Locale.US, "%04d-%02d-%02d", py, pm, daysInMonth(py, pm)));
        return st;
    }

    public PeriodStats loadWeek(String mondayKey) {
        final String mon = mondayOfKey(mondayKey);
        final String sun = shiftDayKey(mon, 6);
        int yr = currentYear();
        try { yr = Integer.parseInt(sun.substring(0, 4)); } catch (Exception ignore) {}
        final PeriodStats st = queryRange(mon, sun, yr, 6, 6, 10, 12);
        st.year = yr;
        st.prevPeriodMessages = sumMessages(shiftDayKey(mon, -7), shiftDayKey(mon, -1));
        return st;
    }

    public PeriodStats loadDay(String dayKey) {
        int yr = currentYear();
        try { yr = Integer.parseInt(dayKey.substring(0, 4)); } catch (Exception ignore) {}
        final PeriodStats st = queryRange(dayKey, dayKey, yr, 5, 4, 8, 8);
        st.year = yr;
        st.prevPeriodMessages = sumMessages(shiftDayKey(dayKey, -1), shiftDayKey(dayKey, -1));
        st.avgDayMessages = averageActiveDayMessages(shiftDayKey(dayKey, -30), shiftDayKey(dayKey, -1));
        return st;
    }

    private int sumMessages(String startKey, String endKey) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return 0;
            try (Cursor c = db().rawQuery(
                "SELECT COALESCE(SUM(msg_count), 0) FROM daily_totals WHERE day_key >= ? AND day_key <= ?",
                new String[]{startKey, endKey})) {
                return c.moveToFirst() ? c.getInt(0) : 0;
            } catch (Throwable e) {
                return 0;
            }
        }
    }

    private int averageActiveDayMessages(String startKey, String endKey) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return 0;
            try (Cursor c = db().rawQuery(
                "SELECT COALESCE(AVG(msg_count), 0) FROM daily_totals WHERE day_key >= ? AND day_key <= ? AND msg_count > 0",
                new String[]{startKey, endKey})) {
                return c.moveToFirst() ? (int) Math.round(c.getDouble(0)) : 0;
            } catch (Throwable e) {
                return 0;
            }
        }
    }

    private void fillWatermarkCounts(PeriodStats st, int year) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return;
            final String self = String.valueOf(UserConfig.getInstance(account).getClientUserId());
            final boolean allYears = year <= 0;
            try (Cursor c = allYears
                ? db().rawQuery("SELECT COUNT(*),COALESCE(SUM(CASE WHEN done_rows=total_rows THEN 1 ELSE 0 END),0) FROM ("
                        + "SELECT dialog_id,COUNT(*) AS total_rows,"
                        + "SUM(CASE WHEN backfill_done=1 AND facts_version>=2 THEN 1 ELSE 0 END) AS done_rows "
                        + "FROM dialog_watermarks WHERE is_own_channel=0 AND dialog_id<>? GROUP BY dialog_id)",
                    new String[]{self})
                : db().rawQuery("SELECT COUNT(*), COALESCE(SUM(CASE WHEN backfill_done=1 AND facts_version>=2 THEN 1 ELSE 0 END), 0) "
                        + "FROM dialog_watermarks WHERE year = ? AND is_own_channel=0 AND dialog_id<>?",
                    new String[]{String.valueOf(year), self})) {
                if (c.moveToFirst()) {
                    st.syncedDialogsTotal = c.getInt(0);
                    st.syncedDialogsDone = c.getInt(1);
                }
            } catch (Throwable ignore) {}
        }
    }

    private YearHighlight loadYearHighlight(int year) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return null;
            try (Cursor c = db().rawQuery(
                "SELECT first_ts, first_chat, first_text, longest_len, longest_ts, longest_chat, longest_text "
                    + "FROM year_highlights WHERE year = ?",
                new String[]{String.valueOf(year)})) {
                if (c.moveToFirst()) {
                    final YearHighlight h = new YearHighlight();
                    h.firstTs = c.getInt(0);
                    h.firstChat = c.getString(1);
                    h.firstText = c.getString(2);
                    h.longestLen = c.getInt(3);
                    h.longestTs = c.getInt(4);
                    h.longestChat = c.getString(5);
                    h.longestText = c.getString(6);
                    return (h.firstTs > 0 || h.longestLen > 0) ? h : null;
                }
            } catch (Throwable ignore) {}
        }
        return null;
    }

    private YearHighlight loadAllTimeHighlight() {
        synchronized (dbLock) {
            if (!dbFile.exists()) return null;
            final YearHighlight h = new YearHighlight();
            try (Cursor c = db().rawQuery(
                "SELECT first_ts, first_chat, first_text FROM year_highlights WHERE first_ts > 0 ORDER BY first_ts ASC LIMIT 1", null)) {
                if (c.moveToFirst()) {
                    h.firstTs = c.getInt(0);
                    h.firstChat = c.getString(1);
                    h.firstText = c.getString(2);
                }
            } catch (Throwable ignore) {}
            try (Cursor c = db().rawQuery(
                "SELECT longest_len, longest_ts, longest_chat, longest_text FROM year_highlights WHERE longest_len > 0 ORDER BY longest_len DESC LIMIT 1", null)) {
                if (c.moveToFirst()) {
                    h.longestLen = c.getInt(0);
                    h.longestTs = c.getInt(1);
                    h.longestChat = c.getString(2);
                    h.longestText = c.getString(3);
                }
            } catch (Throwable ignore) {}
            return (h.firstTs > 0 || h.longestLen > 0) ? h : null;
        }
    }

    private PeriodStats queryRange(String startKey, String endKey, int balanceYear,
                                   int peerLimit, int stickerLimit, int emojiLimit, int wordLimit) {
        final PeriodStats st = new PeriodStats();
        st.startDayKey = startKey;
        st.endDayKey = endKey;
        st.lastSyncTs = getLastSyncTs();

        final String[] rangeArgs = new String[]{startKey, endKey};
        final List<Integer> activeEpochDays = new ArrayList<>();
        final HashMap<Long, Integer> balanceMap = new HashMap<>();

        synchronized (dbLock) {
            if (!dbFile.exists()) return st;
            final SQLiteDatabase d = db();
            if (isSavedSeparationBlockingInDb(d)) {
                st.migrationBlocked = true;
                st.savedRebuildPending = true;
                return st;
            }
            st.timeZonePolicy = accountTimeZoneId();
            final TreeSet<Integer> savedPendingYears = readYearSet(metaInDb(d, META_SAVED_PENDING));
            st.savedRebuildPending = "rebuilding".equals(metaInDb(d, META_SAVED_STATE))
                && (balanceYear > 0 ? savedPendingYears.contains(balanceYear) : !savedPendingYears.isEmpty());

            // 1. Daily totals
            try (Cursor c = d.rawQuery(
                "SELECT day_key, msg_count, chars, words, questions, exclamations, laughs, "
                    + "voice_cnt, round_cnt, voice_sec, stickers_cnt, photos_cnt, videos_cnt, "
                    + "gifs_cnt, files_cnt, music_cnt, links_cnt, forwards_cnt, replies_cnt, edited_cnt, hours_csv "
                    + "FROM daily_totals WHERE day_key >= ? AND day_key <= ? ORDER BY day_key ASC", rangeArgs)) {
                while (c.moveToNext()) {
                    final String dk = c.getString(0);
                    final int cnt = c.getInt(1);
                    st.sentMessages += cnt;
                    st.charsWritten += c.getLong(2);
                    st.wordsWritten += c.getLong(3);
                    st.questionsCount += c.getInt(4);
                    st.exclamationsCount += c.getInt(5);
                    st.laughsCount += c.getInt(6);
                    st.voiceCount += c.getInt(7);
                    st.roundCount += c.getInt(8);
                    st.voiceSeconds += c.getInt(9);
                    st.stickersCount += c.getInt(10);
                    st.photosCount += c.getInt(11);
                    st.videosCount += c.getInt(12);
                    st.gifsCount += c.getInt(13);
                    st.filesCount += c.getInt(14);
                    st.musicCount += c.getInt(15);
                    st.linksCount += c.getInt(16);
                    st.forwardsCount += c.getInt(17);
                    st.repliesCount += c.getInt(18);
                    st.editedCount += c.getInt(19);
                    final String hcsv = c.getString(20);
                    if (!TextUtils.isEmpty(hcsv)) {
                        addHoursCsv(hcsv, st.byHour);
                    }
                    if (cnt > 0 && dk != null && dk.length() >= 10) {
                        st.activeDays++;
                        final int ed = epochDayFromKey(dk);
                        activeEpochDays.add(ed);
                        final int wd = Math.floorMod(ed + 3, 7);
                        st.byWeekday[wd] += cnt;
                        if (wd < 5) st.weekdayMessages += cnt; else st.weekendMessages += cnt;
                        try {
                            final int mo = Integer.parseInt(dk.substring(5, 7)) - 1;
                            final int dom = Integer.parseInt(dk.substring(8, 10)) - 1;
                            if (mo >= 0 && mo < 12) {
                                st.byMonth[mo] += cnt;
                                if (mo < 6) st.h1Messages += cnt; else st.h2Messages += cnt;
                            }
                            if (dom >= 0 && dom < 31) st.byDayOfMonth[dom] += cnt;
                        } catch (Exception ignore) {}
                        if (cnt > st.busiestDayCount) {
                            st.busiestDayCount = cnt;
                            st.busiestDayKey = dk;
                        }
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }

            // Saved Messages are isolated: no active-day, streak, hour, people or channel side effects.
            try (Cursor c = d.rawQuery("SELECT COALESCE(SUM(item_count),0),COALESCE(SUM(forwards_count),0),"
                + "COALESCE(SUM(media_count),0) FROM daily_saved WHERE day_key>=? AND day_key<=?", rangeArgs)) {
                if (c.moveToFirst()) {
                    st.savedItems = c.getInt(0); st.savedForwards = c.getInt(1); st.savedMedia = c.getInt(2);
                }
            } catch (Throwable e) { FileLog.e(e); }

            // Streaks & peaks
            int run = 0, prevEd = Integer.MIN_VALUE;
            for (int i = 0; i < activeEpochDays.size(); i++) {
                final int ed = activeEpochDays.get(i);
                run = (ed == prevEd + 1) ? (run + 1) : 1;
                if (run > st.longestStreak) st.longestStreak = run;
                prevEd = ed;
            }
            if (!activeEpochDays.isEmpty()) {
                final int todayEd = epochDayFromKey(IosgramWrappedTimePolicy.dayKey(
                    System.currentTimeMillis() / 1000L, st.timeZonePolicy));
                final int lastEd = activeEpochDays.get(activeEpochDays.size() - 1);
                if (lastEd >= todayEd - 1) {
                    int cs = 1;
                    for (int i = activeEpochDays.size() - 2; i >= 0
                        && activeEpochDays.get(i) == activeEpochDays.get(i + 1) - 1; i--) {
                        cs++;
                    }
                    st.currentStreak = cs;
                }
            }
            for (int h = 0; h < 24; h++) {
                final int v = st.byHour[h];
                if (v > st.byHour[st.peakHour]) st.peakHour = h;
                if (h < 6) st.nightMessages += v;
                else if (h < 12) st.morningMessages += v;
                else if (h < 18) st.afternoonMessages += v;
                else st.eveningMessages += v;
            }
            for (int m = 0; m < 12; m++) {
                if (st.byMonth[m] > st.byMonth[st.peakMonth]) st.peakMonth = m;
            }
            for (int w = 0; w < 7; w++) {
                if (st.byWeekday[w] > st.byWeekday[st.peakWeekday]) st.peakWeekday = w;
            }

            // Phone calls are service facts, isolated from message/media counts and daily activity.
            try (Cursor c = d.rawQuery("SELECT COALESCE(SUM(CASE WHEN duration_sec>0 THEN 1 ELSE 0 END),0),"
                + "COALESCE(SUM(CASE WHEN duration_sec=0 AND reason IN ('missed','busy') THEN 1 ELSE 0 END),0),"
                + "COALESCE(SUM(CASE WHEN duration_sec>0 AND video=1 THEN 1 ELSE 0 END),0),"
                + "COALESCE(SUM(duration_sec),0),COALESCE(MAX(duration_sec),0) FROM call_facts "
                + "WHERE deleted=0 AND day_key>=? AND day_key<=?", rangeArgs)) {
                if (c.moveToFirst()) {
                    st.callsConnected = c.getInt(0); st.callsMissed = c.getInt(1); st.videoCalls = c.getInt(2);
                    st.callSeconds = c.getLong(3); st.longestCallSeconds = c.getInt(4);
                }
            } catch (Throwable e) { FileLog.e(e); }
            if (st.longestCallSeconds > 0) {
                try (Cursor c = d.rawQuery("SELECT dialog_id FROM call_facts WHERE deleted=0 AND duration_sec=? "
                    + "AND day_key>=? AND day_key<=? ORDER BY dialog_id ASC,mid ASC LIMIT 1",
                    new String[]{String.valueOf(st.longestCallSeconds), startKey, endKey})) {
                    if (c.moveToFirst()) st.longestCallPeer = resolvePeerTitle(c.getLong(0), null);
                } catch (Throwable ignore) {}
            }
            try (Cursor c = balanceYear > 0
                ? d.rawQuery("SELECT COUNT(*),COALESCE(SUM(backfill_done),0) FROM call_watermarks WHERE year=?",
                    new String[]{String.valueOf(balanceYear)})
                : d.rawQuery("SELECT COUNT(*),COALESCE(SUM(backfill_done),0) FROM call_watermarks", null)) {
                if (c.moveToFirst()) { st.callCoverageTotal = c.getInt(0); st.callCoverageDone = c.getInt(1); }
            } catch (Throwable ignore) {}

            try (Cursor c = d.rawQuery("SELECT COUNT(*),COALESCE(SUM(views),0),"
                + "COALESCE(SUM(CASE WHEN kind=1 THEN 1 ELSE 0 END),0),"
                + "COALESCE(SUM(CASE WHEN kind=2 THEN 1 ELSE 0 END),0),"
                + "COALESCE(SUM(CASE WHEN music_key<>'' THEN 1 ELSE 0 END),0) FROM story_facts "
                + "WHERE deleted=0 AND is_archived=1 AND day_key>=? AND day_key<=?", rangeArgs)) {
                if (c.moveToFirst()) {
                    st.storyCount = c.getInt(0); st.storyViews = c.getLong(1); st.storyPhotos = c.getInt(2);
                    st.storyVideos = c.getInt(3); st.storyMusicCount = c.getInt(4);
                }
            } catch (Throwable e) { FileLog.e(e); }
            try (Cursor c = balanceYear > 0
                ? d.rawQuery("SELECT backfill_done,offset_id FROM story_watermarks WHERE year=?", new String[]{String.valueOf(balanceYear)})
                : d.rawQuery("SELECT COUNT(*),COALESCE(SUM(CASE WHEN backfill_done=1 AND offset_id=0 THEN 1 ELSE 0 END),0) FROM story_watermarks", null)) {
                if (c.moveToFirst()) {
                    if (balanceYear > 0) {
                        st.storyArchiveKnown = true;
                        st.storyArchiveComplete = IosgramWrappedSyncPolicy.isStoryArchiveComplete(
                            c.getInt(0) == 1, c.getInt(1));
                    } else {
                        st.storyArchiveKnown = c.getInt(0) > 0;
                        st.storyArchiveComplete = st.storyArchiveKnown && c.getInt(0) == c.getInt(1);
                    }
                }
            } catch (Throwable ignore) {}

            // 2. Peer balance map (lightweight search(limit=1) totals)
            try (Cursor c = balanceYear > 0
                ? d.rawQuery("SELECT dialog_id, total_in_dialog FROM peer_balance WHERE year = ?",
                    new String[]{String.valueOf(balanceYear)})
                : d.rawQuery("SELECT dialog_id, SUM(total_in_dialog) FROM peer_balance GROUP BY dialog_id", null)) {
                while (c.moveToNext()) {
                    final long dialogId = c.getLong(0);
                    if (dialogId != UserConfig.getInstance(account).getClientUserId()) balanceMap.put(dialogId, c.getInt(1));
                }
            } catch (Throwable ignore) {}

            // 3. Peers (with per-peer active days + streak + bitmask for compatibility)
            try (Cursor c = d.rawQuery(
                "SELECT COUNT(DISTINCT dialog_id) FROM daily_peers WHERE day_key >= ? AND day_key <= ? AND msg_count > 0 AND dialog_id<>?",
                new String[]{startKey, endKey, String.valueOf(UserConfig.getInstance(account).getClientUserId())})) {
                if (c.moveToFirst()) st.totalDialogs = c.getInt(0);
            } catch (Throwable ignore) {}

            final HashMap<Long, PeerTemp> pMap = new HashMap<>();
            try (Cursor c = d.rawQuery(
                "SELECT dialog_id, is_group, name, day_key, msg_count, chars_sum, questions_cnt, "
                    + "laughs_cnt, voice_round_cnt, night_cnt, media_sticker_cnt, hours_mask "
                    + "FROM daily_peers WHERE day_key >= ? AND day_key <= ? AND msg_count > 0 AND dialog_id<>? ORDER BY day_key ASC",
                new String[]{startKey, endKey, String.valueOf(UserConfig.getInstance(account).getClientUserId())})) {
                while (c.moveToNext()) {
                    final long did = c.getLong(0);
                    PeerTemp pt = pMap.get(did);
                    if (pt == null) {
                        pt = new PeerTemp(did, c.getInt(1) != 0);
                        pMap.put(did, pt);
                    }
                    final String nm = c.getString(2);
                    if (!TextUtils.isEmpty(nm)) pt.name = nm;
                    final int ed = epochDayFromKey(c.getString(3));
                    pt.addDay(ed);
                    pt.sent += c.getInt(4);
                    pt.chars += c.getLong(5);
                    pt.questions += c.getInt(6);
                    pt.laughs += c.getInt(7);
                    pt.voiceRound += c.getInt(8);
                    pt.night += c.getInt(9);
                    pt.mediaSticker += c.getInt(10);
                    pt.hoursMask |= c.getInt(11);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }

            final long selfId = UserConfig.getInstance(account).getClientUserId();
            final List<PeerAgg> peopleAll = new ArrayList<>();
            final List<PeerAgg> groupsAll = new ArrayList<>();
            for (PeerTemp pt : pMap.values()) {
                if (pt.dialogId == selfId) continue;
                final String title = resolvePeerTitle(pt.dialogId, pt.name);
                final Integer totObj = balanceMap.get(pt.dialogId);
                final int totalInDlg = totObj != null ? totObj : 0;
                final PeerAgg pa = new PeerAgg(pt.dialogId, pt.isGroup, title, pt.sent, totalInDlg,
                    pt.chars, pt.questions, pt.laughs, pt.voiceRound, pt.night, pt.mediaSticker,
                    pt.hoursMask, pt.activeDays, pt.longestStreak);
                if (pt.isGroup) {
                    groupsAll.add(pa);
                } else {
                    peopleAll.add(pa);
                }
            }
            Collections.sort(peopleAll, (a, b) -> Integer.compare(b.sentCount, a.sentCount));
            Collections.sort(groupsAll, (a, b) -> Integer.compare(b.sentCount, a.sentCount));
            for (int i = 0; i < Math.min(peerLimit, peopleAll.size()); i++) st.topPeople.add(peopleAll.get(i));
            for (int i = 0; i < Math.min(peerLimit, groupsAll.size()); i++) st.topGroups.add(groupsAll.get(i));

            // Compatibility for top private non-self human peers (top 6)
            final List<PeerAgg> compatCandidates = new ArrayList<>();
            for (PeerAgg pa : peopleAll) {
                if (pa.dialogId == selfId) continue;
                final TLRPC.User u = MessagesController.getInstance(account).getUser(pa.dialogId);
                if (u != null && u.bot) continue;
                compatCandidates.add(pa);
                if (compatCandidates.size() >= 8) break;
            }
            for (PeerAgg pa : compatCandidates) {
                SharedCodeRecord pair = loadSharedCode(balanceYear > 0 ? balanceYear : currentAccountYear(), pa.dialogId);
                if (pair == null || pair.result == null || !pair.result.available) continue;
                IosgramWrappedSharedCode.Result sc = pair.result;
                int total = Math.max(1, sc.myMessages + sc.peerMessages);
                int myShare = Math.round(sc.myMessages * 100f / total);
                int balance = Math.max(0, 100 - Math.abs(50 - myShare) * 2);
                List<String> concrete = new ArrayList<>();
                for (IosgramWrappedSharedCode.Evidence ev : sc.evidence) {
                    concrete.add(ev.label + " — " + ev.detail);
                    if (concrete.size() >= 4) break;
                }
                st.compatibility.add(new CompatInfo(pa, sc.score, balance, sc.rhythm,
                    Math.min(100, Math.round(sc.activeDays * 100f / 60f)), sc.interests,
                    Math.round((sc.phrases + sc.media) / 2f), true, myShare,
                    sc.verdict(IosgramConfig.isRussian()), concrete, sc));
            }
            Collections.sort(st.compatibility, (a, b) -> Integer.compare(b.score, a.score));
            if (st.compatibility.size() > 6) {
                st.compatibility.subList(6, st.compatibility.size()).clear();
            }

            // 4. Own channels (separate page)
            try (Cursor c = d.rawQuery(
                "SELECT dialog_id, MAX(title), SUM(post_count), SUM(views_sum), SUM(forwards_sum), "
                    + "SUM(reactions_sum), SUM(media_cnt), SUM(chars), SUM(words) "
                    + "FROM daily_own_channels WHERE day_key >= ? AND day_key <= ? "
                    + "GROUP BY dialog_id ORDER BY SUM(views_sum) DESC, SUM(post_count) DESC LIMIT 12",
                rangeArgs)) {
                while (c.moveToNext()) {
                    final long did = c.getLong(0);
                    final String title = resolvePeerTitle(did, c.getString(1));
                    final int posts = c.getInt(2);
                    final long views = c.getLong(3);
                    final long fwds = c.getLong(4);
                    final long reacts = c.getLong(5);
                    final int media = c.getInt(6);
                    final long chars = c.getLong(7);
                    final long words = c.getLong(8);

                    int bpId = 0, bpViews = 0, bpReacts = 0, bpDate = 0;
                    String bpText = "";
                    try (Cursor bc = d.rawQuery(
                        "SELECT best_post_id, best_post_views, best_post_reactions, best_post_text, best_post_date "
                            + "FROM daily_own_channels WHERE dialog_id = ? AND day_key >= ? AND day_key <= ? "
                            + "ORDER BY (best_post_views + best_post_reactions * 12) DESC LIMIT 1",
                        new String[]{String.valueOf(did), startKey, endKey})) {
                        if (bc.moveToFirst()) {
                            bpId = bc.getInt(0);
                            bpViews = bc.getInt(1);
                            bpReacts = bc.getInt(2);
                            bpText = bc.getString(3);
                            bpDate = bc.getInt(4);
                        }
                    } catch (Throwable ignore) {}

                    st.ownChannelsPosts += posts;
                    st.ownChannelsViews += views;
                    st.ownChannelsForwards += fwds;
                    st.ownChannelsReactions += reacts;
                    st.ownChannelsMedia += media;
                    OwnChannelAgg channelAgg = new OwnChannelAgg(did, title, posts, views, fwds, reacts, media,
                        chars, words, bpId, bpViews, bpReacts, bpText, bpDate);
                    if (balanceYear > 0) {
                        try (Cursor wc = d.rawQuery("SELECT backfill_done,facts_version FROM dialog_watermarks WHERE year=? AND dialog_id=?",
                            new String[]{String.valueOf(balanceYear), String.valueOf(did)})) {
                            if (wc.moveToFirst()) { channelAgg.backfillDone = wc.getInt(0) != 0; channelAgg.factsReady = wc.getInt(1) >= 2; }
                        } catch (Throwable ignore) {}
                    }
                    channelAgg.reconcileComplete = "complete".equals(getMeta("ch_reconcile_state_" + balanceYear + "_" + did));
                    try (Cursor sc = d.rawQuery("SELECT s.bucket,COUNT(*),SUM(CASE WHEN ABS(s.age_sec-CASE WHEN s.bucket='24h' THEN 86400 ELSE 604800 END)>21600 THEN 1 ELSE 0 END) "
                        + "FROM channel_post_snapshots s JOIN channel_post_facts p ON p.dialog_id=s.dialog_id AND p.mid=s.mid "
                        + "WHERE s.dialog_id=? AND p.deleted=0 AND p.day_key>=? AND p.day_key<=? GROUP BY s.bucket",
                        new String[]{String.valueOf(did), startKey, endKey})) {
                        while (sc.moveToNext()) {
                            if ("24h".equals(sc.getString(0))) { channelAgg.snapshots24h = sc.getInt(1); channelAgg.lateSnapshots24h = sc.getInt(2); }
                            else if ("7d".equals(sc.getString(0))) { channelAgg.snapshots7d = sc.getInt(1); channelAgg.lateSnapshots7d = sc.getInt(2); }
                        }
                    } catch (Throwable ignore) {}
                    try (Cursor postsCursor = d.rawQuery("SELECT mid,ts_utc,hour,day_key,kind,text,views,forwards,reactions,comments,chars,words,media,poll,reactions_csv "
                        + "FROM channel_post_facts WHERE dialog_id=? AND deleted=0 AND day_key>=? AND day_key<=? ORDER BY mid",
                        new String[]{String.valueOf(did), startKey, endKey})) {
                        while (postsCursor.moveToNext()) {
                            channelAgg.postFacts.add(new IosgramWrappedChannelStats.Post(postsCursor.getInt(0), postsCursor.getInt(1),
                                postsCursor.getInt(2), postsCursor.getString(3), postsCursor.getString(4), postsCursor.getString(5),
                                postsCursor.getInt(6), postsCursor.getInt(7), postsCursor.getInt(8), postsCursor.getInt(9),
                                postsCursor.getInt(10), postsCursor.getInt(11), postsCursor.getInt(12) != 0, postsCursor.getInt(13) != 0,
                                postsCursor.getString(14)));
                        }
                    } catch (Throwable ignore) {}
                    st.ownChannels.add(channelAgg);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }

            // 5. Favorite foreign channels (activity-only, never downloaded!)
            final HashSet<Long> ownChannelIds = new HashSet<>();
            for (OwnChannelAgg oc : st.ownChannels) ownChannelIds.add(Math.abs(oc.dialogId));
            try (Cursor c = d.rawQuery(
                "SELECT channel_id, MAX(title), SUM(fwd_cnt), SUM(comment_cnt), SUM(reaction_cnt) "
                    + "FROM daily_fav_channels WHERE day_key >= ? AND day_key <= ? "
                    + "GROUP BY channel_id "
                    + "ORDER BY (SUM(fwd_cnt) * 3 + SUM(comment_cnt) * 4 + SUM(reaction_cnt)) DESC LIMIT 10",
                rangeArgs)) {
                while (c.moveToNext()) {
                    final long chId = c.getLong(0);
                    if (ownChannelIds.contains(chId)) continue;
                    final TLRPC.Chat ch = MessagesController.getInstance(account).getChat(chId);
                    if (ch != null && isOwnChannel(ch)) continue;
                    final String title = ch != null && !TextUtils.isEmpty(ch.title) ? ch.title : c.getString(1);
                    final FavChannelAgg fc = new FavChannelAgg(chId,
                        !TextUtils.isEmpty(title) ? title : ("#" + chId),
                        c.getInt(2), c.getInt(3), c.getInt(4));
                    if (fc.score > 0) st.favChannels.add(fc);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }

            // 6. Top emoji
            try (Cursor c = d.rawQuery(
                "SELECT emoji, SUM(cnt) AS s FROM daily_emoji WHERE day_key >= ? AND day_key <= ? "
                    + "GROUP BY emoji ORDER BY s DESC LIMIT ?",
                new String[]{startKey, endKey, String.valueOf(emojiLimit)})) {
                while (c.moveToNext()) {
                    st.topEmoji.add(new AbstractMap.SimpleEntry<>(c.getString(0), c.getInt(1)));
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }

            // 7. Top stickers (with cached TL Document metadata)
            try (Cursor c = d.rawQuery(
                "SELECT ds.doc_id, SUM(ds.cnt) AS s, sm.alt_emoji, sm.doc_blob "
                    + "FROM daily_stickers ds LEFT JOIN sticker_meta sm ON sm.doc_id = ds.doc_id "
                    + "WHERE ds.day_key >= ? AND ds.day_key <= ? "
                    + "GROUP BY ds.doc_id ORDER BY s DESC LIMIT ?",
                new String[]{startKey, endKey, String.valueOf(stickerLimit)})) {
                while (c.moveToNext()) {
                    final long docId = c.getLong(0);
                    final int cnt = c.getInt(1);
                    final String alt = c.getString(2);
                    final byte[] blob = c.getBlob(3);
                    final TLRPC.Document doc = deserializeDocument(blob);
                    st.topStickers.add(new IosgramWrappedSheet.StickerStat(docId, doc, alt, cnt));
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }

            // 8. Top words (over-fetch from SQLite so legacy stop/filler words in already-synced DBs
            //    are filtered out cleanly without starving personal vocabulary)
            final HashSet<String> userExcluded = new HashSet<>();
            try {
                userExcluded.addAll(IosgramStatsWords.excluded());
            } catch (Throwable ignore) {
            }
            final int sqlWordFetch = Math.max(600, wordLimit * 12);
            try (Cursor c = d.rawQuery(
                "SELECT word, SUM(cnt) AS s FROM daily_words WHERE day_key >= ? AND day_key <= ? "
                    + "GROUP BY word ORDER BY s DESC LIMIT ?",
                new String[]{startKey, endKey, String.valueOf(sqlWordFetch)})) {
                while (c.moveToNext() && st.topWords.size() < wordLimit) {
                    final String w = c.getString(0);
                    if (TextUtils.isEmpty(w) || w.length() < 3) continue;
                    final String norm = IosgramStatsWords.normalize(w);
                    if (IosgramStatsWords.isStopWord(norm) || userExcluded.contains(norm)) continue;
                    st.topWords.add(new AbstractMap.SimpleEntry<>(w, c.getInt(1)));
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return st;
    }

    private static final class PeerTemp {
        final long dialogId;
        final boolean isGroup;
        String name;
        int sent, questions, laughs, voiceRound, night, mediaSticker, hoursMask;
        long chars;
        int activeDays, longestStreak, run, lastEd = Integer.MIN_VALUE;

        PeerTemp(long dialogId, boolean isGroup) {
            this.dialogId = dialogId;
            this.isGroup = isGroup;
        }

        void addDay(int ed) {
            if (ed == lastEd) return;
            activeDays++;
            run = (ed == lastEd + 1) ? (run + 1) : 1;
            if (run > longestStreak) longestStreak = run;
            lastEd = ed;
        }
    }

    // ---- Automatic daily silent collection ----------------------------------------------------

    private volatile long lastAutoCheckRamMs = 0L;

    public void maybeRunAutoDailySync() {
        if (!isAutoDailySyncEnabled()) return;
        if (isSyncing()) return;
        if (!ApplicationLoader.isScreenOn || ApplicationLoader.mainInterfacePaused) return;
        final long nowRam = android.os.SystemClock.elapsedRealtime();
        if (lastAutoCheckRamMs > 0L && nowRam - lastAutoCheckRamMs < 30L * 60_000L) return;
        lastAutoCheckRamMs = nowRam;
        try {
            final android.os.PowerManager pm = (android.os.PowerManager) ApplicationLoader.applicationContext.getSystemService(android.content.Context.POWER_SERVICE);
            if (pm != null) {
                if (pm.isPowerSaveMode()) return;
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q
                        && pm.getCurrentThermalStatus() >= android.os.PowerManager.THERMAL_STATUS_LIGHT) {
                    return;
                }
            }
        } catch (Throwable ignore) {}
        final String lastStr = getMeta("last_daily_sync_ts");
        long lastMs = 0L;
        if (!TextUtils.isEmpty(lastStr)) {
            try { lastMs = Long.parseLong(lastStr) * 1000L; } catch (Exception ignore) {}
        }
        if (System.currentTimeMillis() - lastMs < AUTO_SYNC_INTERVAL_MS) return;

        final Calendar now = Calendar.getInstance(IosgramWrappedTimePolicy.zone(accountTimeZoneId()));
        final int curYear = now.get(Calendar.YEAR);
        final boolean earlyJan = now.get(Calendar.MONTH) == Calendar.JANUARY && now.get(Calendar.DAY_OF_MONTH) <= 15;
        startSyncInternal(curYear, false, true, earlyJan ? (curYear - 1) : 0);
    }

    /** Starts fast background sync (4 parallel workers) for the requested year. Keeps running after sheet closes. */
    public void startSync(int year, boolean fullBackfill) {
        final int target = year > 0 ? year : currentAccountYear();
        startSyncInternal(target, fullBackfill, false, 0);
    }

    /** Wipes a single year's aggregates/watermarks and immediately rebuilds it completely from server. */
    public void resyncYearFromScratch(int year) {
        final int target = year > 0 ? year : currentAccountYear();
        final int generation = ACCOUNT_GENERATIONS.get(account);
        Utilities.globalQueue.postRunnable(() -> {
            if (generation != ACCOUNT_GENERATIONS.get(account)) return;
            pauseSync();
            final long deadline = System.currentTimeMillis() + 6000L;
            while (runningSyncPermit.get() != null && System.currentTimeMillis() < deadline
                    && generation == ACCOUNT_GENERATIONS.get(account)) {
                try { Thread.sleep(80L); } catch (InterruptedException ignore) { break; }
            }
            if (generation != ACCOUNT_GENERATIONS.get(account) || runningSyncPermit.get() != null) return;
            invalidateDerivedYearPreservingTelemetry(target, generation, -1);
            startSyncInternal(target, true, false, 0, true);
        });
    }

    /** Number of tracked dialogs in {@code year} whose full year backfill is not finished yet. */
    public int getPendingDialogsCount(int year) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return 0;
            try (Cursor c = db().rawQuery(
                "SELECT COUNT(*) FROM dialog_watermarks WHERE year = ? AND (backfill_done = 0 OR facts_version < 2)",
                new String[]{String.valueOf(year)})) {
                return c.moveToFirst() ? c.getInt(0) : 0;
            } catch (Throwable ignore) {
                return 0;
            }
        }
    }

    /**
     * Previously seeded aggregates and [minMid..maxMid] watermarks from sparse Telegram {@code messages_v2},
     * which permanently hid mid-year messages whenever a dialog had cached items near both ends of the year.
     * Now only scans local chosen reactions on foreign channels (lightweight favorite-channel signal);
     * all own sent messages come from contiguous, checkpointed server watermarks with zero mid-range gaps.
     */
    private void seedFromLocalCacheBlocking(int year) {
        if (!isSyncActive() || !UserConfig.getInstance(account).isClientActivated()) return;
        final int target = year > 0 ? year : currentAccountYear();
        final int[] bounds = yearUnixBounds(target);
        scanLocalForeignReactions(target, bounds[0], bounds[1]);
    }

    private void startSyncInternal(int year, boolean fullBackfill, boolean softAuto, int secondaryYear) {
        startSyncInternal(year, fullBackfill, softAuto, secondaryYear, false);
    }

    private void startSyncInternal(int year, boolean fullBackfill, boolean softAuto, int secondaryYear, boolean authoritativeFacts) {
        startSyncInternal(year, fullBackfill, softAuto, secondaryYear, authoritativeFacts, null);
    }

    private void startSyncInternal(int year, boolean fullBackfill, boolean softAuto, int secondaryYear,
                                   boolean authoritativeFacts, AtomicInteger outRunEpoch) {
        if (outRunEpoch != null) outRunEpoch.set(-1);
        final int generation = ACCOUNT_GENERATIONS.get(account);
        if (!UserConfig.getInstance(account).isClientActivated()) return;
        final SyncPermit permit;
        final int runEpoch;
        final int scheduleEpoch;
        synchronized (syncControlLock) {
            if (runningSyncPermit.get() != null || generation != ACCOUNT_GENERATIONS.get(account)
                || !UserConfig.getInstance(account).isClientActivated()) return;
            cancelDuet(); // same critical section as Duet admission: a starting Duet cannot overwrite this cancellation
            runEpoch = syncEpoch.incrementAndGet();
            permit = new SyncPermit(runEpoch, generation);
            scheduleEpoch = floodScheduleEpoch.incrementAndGet();
            runningSyncPermit.set(permit);
            activeSyncPermit.set(permit);
        }
        if (outRunEpoch != null) outRunEpoch.set(runEpoch);
        final Thread coordinator = new Thread(() -> {
            syncPermit.set(permit);
            int totalAdded = 0;
            boolean completed = false;
            try {
                restorePersistentFloodDeadline(year);
                waitForFlood();
                if (!isSyncActive()) return;
                // Retry a space-blocked Saved separation on a worker thread, never on the UI caller.
                runSavedSeparationMigration(generation);
                if (!isSyncActive()) return;
                seedFromLocalCacheBlocking(year);
                syncOwnProfileMusic(year);
                permit.authoritativeFactsRebuild = authoritativeFacts || isSavedYearPending(year);
                totalAdded += runYearSync(year, fullBackfill, softAuto);
                final boolean primaryTargetsComplete = permit.dialogTargetsComplete;
                boolean storiesComplete = permit.storyArchiveComplete;
                final boolean primaryComplete = primaryTargetsComplete && storiesComplete && isSyncActive();
                if (primaryComplete && isSavedYearPending(year)) markSavedYearRebuiltIfComplete(year);
                final boolean hasSecondary = secondaryYear > 2012;
                boolean secondaryTargetsComplete = true;
                if (isSyncActive() && hasSecondary) {
                    seedFromLocalCacheBlocking(secondaryYear);
                    permit.authoritativeFactsRebuild = authoritativeFacts || isSavedYearPending(secondaryYear);
                    totalAdded += runYearSync(secondaryYear, false, true);
                    secondaryTargetsComplete = permit.dialogTargetsComplete;
                    storiesComplete = storiesComplete && permit.storyArchiveComplete;
                    if (secondaryTargetsComplete && permit.storyArchiveComplete && isSavedYearPending(secondaryYear)) {
                        markSavedYearRebuiltIfComplete(secondaryYear);
                    }
                }
                completed = IosgramWrappedSyncPolicy.allPeriodsComplete(primaryTargetsComplete, hasSecondary,
                    secondaryTargetsComplete, storiesComplete, isSyncWriteAllowedState(runEpoch, generation),
                    !isSyncActive(), permit.floodYielded);
                if (isSyncActive()) {
                    final long nowSec = System.currentTimeMillis() / 1000L;
                    setSyncMeta("last_sync_ts", String.valueOf(nowSec));
                    if (softAuto || completed) setSyncMeta("last_daily_sync_ts", String.valueOf(nowSec));
                    dataRevision.incrementAndGet();
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                final boolean finishedCleanly = completed && isSyncWriteAllowedState(runEpoch, generation);
                final boolean ownsCoordinator;
                synchronized (syncControlLock) {
                    ownsCoordinator = activeSyncPermit.get() == permit;
                    if (ownsCoordinator) {
                        activeSyncPermit.set(null);
                        syncEpoch.compareAndSet(runEpoch, runEpoch + 1); // fence workers after a coordinator timeout
                    }
                    runningSyncPermit.compareAndSet(permit, null);
                }
                final boolean resumeScheduled = ownsCoordinator && permit.floodYielded
                    && scheduleFloodResume(year, fullBackfill, softAuto, secondaryYear,
                        authoritativeFacts, generation, scheduleEpoch);
                emitFinished(permit, year, totalAdded, finishedCleanly, ownsCoordinator, resumeScheduled);
                syncPermit.remove();
            }
        }, "iosgramWrappedSync-" + account);
        coordinator.setPriority(softAuto ? Thread.MIN_PRIORITY : (Thread.MIN_PRIORITY + 1));
        coordinator.start();
    }

    private void syncOwnProfileMusic(int year) {
        if (year <= 0 || !isSyncActive()) return;
        try {
            final long nowSec = System.currentTimeMillis() / 1000L;
            final String lastStr = getMeta("profile_music_ts_" + year);
            if (!TextUtils.isEmpty(lastStr)) {
                try {
                    if (nowSec - Long.parseLong(lastStr) < 6L * 3600L) return;
                } catch (Exception ignore) {}
            }
            final TLRPC.TL_getSavedMusic req = new TLRPC.TL_getSavedMusic();
            req.id = new TLRPC.TL_inputUserSelf();
            req.offset = 0;
            req.limit = 30;
            final Object resp = sendSync(req, 12_000L);
            if (!(resp instanceof TLRPC.TL_savedMusic)) return;
            final TLRPC.TL_savedMusic sm = (TLRPC.TL_savedMusic) resp;
            synchronized (dbLock) {
                if (!isSyncWriteAllowedLocked()) return;
                final SQLiteDatabase d = db();
                d.beginTransactionNonExclusive();
                try {
                    d.delete("profile_music_cache", "year = ?", new String[]{String.valueOf(year)});
                    if (sm.documents != null) {
                        int idx = 0;
                        for (TLRPC.Document doc : sm.documents) {
                            if (doc == null) continue;
                            String title = "";
                            String artist = "";
                            int dur = 0;
                            if (doc.attributes != null) {
                                for (TLRPC.DocumentAttribute a : doc.attributes) {
                                    if (a instanceof TLRPC.TL_documentAttributeAudio) {
                                        if (!TextUtils.isEmpty(a.title)) title = a.title;
                                        if (!TextUtils.isEmpty(a.performer)) artist = a.performer;
                                        dur = (int) Math.round(a.duration);
                                    } else if (a instanceof TLRPC.TL_documentAttributeFilename && TextUtils.isEmpty(title)) {
                                        title = a.file_name;
                                    }
                                }
                            }
                            if (TextUtils.isEmpty(title)) continue;
                            d.execSQL(
                                "INSERT OR REPLACE INTO profile_music_cache(year,idx,doc_id,title,artist,genre,duration_sec,date_sec,updated_at) "
                                    + "VALUES(?,?,?,?,?,'',?,?,?)",
                                new Object[]{year, idx++, doc.id, title, artist, dur, doc.date, nowSec});
                        }
                    }
                    d.setTransactionSuccessful();
                    dataRevision.incrementAndGet();
                } finally {
                    d.endTransaction();
                }
            }
            setSyncMeta("profile_music_ts_" + year, String.valueOf(nowSec));
        } catch (Throwable ignore) {}
    }

    private static final class StoryWatermark {
        int offsetId, maxId, totalCount;
        long scanId;
        boolean done;
    }

    private StoryWatermark getStoryWatermark(int year) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return null;
            try (Cursor c = db().rawQuery("SELECT offset_id,max_id,scan_id,backfill_done,total_count FROM story_watermarks WHERE year=?",
                new String[]{String.valueOf(year)})) {
                if (!c.moveToFirst()) return null;
                StoryWatermark w = new StoryWatermark();
                w.offsetId = c.getInt(0); w.maxId = c.getInt(1); w.scanId = c.getLong(2);
                w.done = c.getInt(3) != 0; w.totalCount = c.getInt(4);
                return w;
            }
        }
    }

    static int storyKind(TL_stories.StoryItem item) {
        if (item == null || item.media == null) return 0;
        if (item.media.photo != null) return 1;
        if (item.media.document != null && MessageObject.isVideoDocument(item.media.document)) return 2;
        return 3;
    }

    static String storyPrivacyKey(TL_stories.StoryItem item) {
        if (item == null) return "unknown";
        if (item.isPublic) return "public";
        if (item.close_friends) return "close_friends";
        if (item.selected_contacts) return "selected_contacts";
        if (item.contacts) return "contacts";
        return "private";
    }

    private static String storyMusicKey(TLRPC.Document music) {
        if (music == null) return "";
        if (music.id != 0L) return "doc:" + music.id;
        String title = "", artist = "";
        if (music.attributes != null) for (TLRPC.DocumentAttribute a : music.attributes) {
            if (a instanceof TLRPC.TL_documentAttributeAudio) {
                title = a.title != null ? a.title : ""; artist = a.performer != null ? a.performer : ""; break;
            }
        }
        final String canonical = IosgramWrappedMusic.canonicalTrackKey(0L, title, artist);
        return canonical.isEmpty() ? "" : "local:" + IosgramWrappedSanitizer.sha256(canonical).substring(0, 16);
    }

    /** Own archive only: compact metadata, no media download, no caption text, no foreign-story cache. */
    private void syncOwnStoriesArchive(int year, int minDate, int maxDate, boolean fullBackfill, boolean softAuto) {
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        if (selfId == 0L) return;
        final TLRPC.InputPeer peer = MessagesController.getInstance(account).getInputPeer(selfId);
        if (peer == null || peer instanceof TLRPC.TL_inputPeerEmpty) return;
        StoryWatermark wm = getStoryWatermark(year);
        if (wm == null) wm = new StoryWatermark();
        // A soft pass on a complete archive refreshes only the newest two pages and never deletes unseen old IDs.
        final boolean fullWalk = IosgramWrappedSyncPolicy.requiresFullStoryWalk(fullBackfill, wm.done, wm.offsetId);
        if (wm.done && !fullWalk) {
            final long ageMs = System.currentTimeMillis() - wm.scanId;
            if (ageMs >= 0L && ageMs < AUTO_SYNC_INTERVAL_MS) return;
        }
        int offset = IosgramWrappedSyncPolicy.storyResumeOffset(fullBackfill, wm.done, wm.offsetId, wm.scanId);
        final long scanId = IosgramWrappedSyncPolicy.storyWalkScanId(fullWalk, offset, wm.scanId,
            System.currentTimeMillis());
        int maxId = Math.max(0, wm.maxId), totalCount = Math.max(0, wm.totalCount);
        final int pageLimit = fullWalk ? (softAuto ? 3 : 200) : 2;
        for (int page = 0; page < pageLimit && !isSyncCancelled(); page++) {
            waitForFlood();
            if (isSyncCancelled()) break;
            final TL_stories.TL_stories_getStoriesArchive req = new TL_stories.TL_stories_getStoriesArchive();
            req.peer = peer; req.offset_id = offset; req.limit = 100;
            final Object response = sendSyncWithRetry(req, 24_000L, 2);
            if (response instanceof TLRPC.TL_error) {
                if (handleFlood((TLRPC.TL_error) response)) { page--; continue; }
                break;
            }
            if (!(response instanceof TL_stories.TL_stories_stories)) break;
            final TL_stories.TL_stories_stories res = (TL_stories.TL_stories_stories) response;
            totalCount = Math.max(0, res.count);
            final int size = res.stories != null ? res.stories.size() : 0;
            if (size == 0) {
                commitStoryArchivePage(year, res.stories, minDate, maxDate, scanId, maxId, 0, totalCount, true, fullWalk);
                return;
            }
            int pageMin = Integer.MAX_VALUE;
            boolean passedMinDate = false;
            for (TL_stories.StoryItem item : res.stories) {
                if (item == null || item.id <= 0) continue;
                pageMin = Math.min(pageMin, item.id);
                maxId = Math.max(maxId, item.id);
                if (item.date > 0 && item.date < minDate) passedMinDate = true;
            }
            if (pageMin == Integer.MAX_VALUE || (offset > 0 && pageMin == offset && size > 1)) break;
            final boolean done = passedMinDate || size < req.limit || pageMin <= 1 || pageMin == offset;
            if (!commitStoryArchivePage(year, res.stories, minDate, maxDate, scanId, maxId,
                done ? 0 : pageMin, totalCount, done, fullWalk)) return;
            if (done || !fullWalk) {
                if (!fullWalk && size == req.limit && page + 1 < pageLimit) { offset = pageMin; continue; }
                return;
            }
            offset = pageMin;
        }
    }

    private boolean commitStoryArchivePage(int year, List<TL_stories.StoryItem> stories, int minDate, int maxDate,
                                           long scanId, int maxId, int nextOffset, int totalCount,
                                           boolean done, boolean authoritativeFullWalk) {
        synchronized (dbLock) {
            if (!isSyncWriteAllowedLocked()) return false;
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                final long introducedAt = System.currentTimeMillis();
                final Calendar storyCal = calendarForYear(year);
                if (stories != null) for (TL_stories.StoryItem item : stories) {
                    if (item == null || item.id <= 0) continue;
                    if (item instanceof TL_stories.TL_storyItemDeleted) {
                        d.execSQL("UPDATE story_facts SET deleted=1,updated_at=? WHERE story_id=?", new Object[]{scanId, item.id});
                        continue;
                    }
                    if (!(item instanceof TL_stories.TL_storyItem) || item.date < minDate || item.date > maxDate) continue;
                    final String dayKey = dayKeyFromUnix(item.date, storyCal);
                    final TL_stories.StoryViews views = item.views;
                    final int viewCount = views != null ? Math.max(0, views.views_count) : 0;
                    final int reactions = views != null ? Math.max(0, views.reactions_count) : 0;
                    final int forwards = views != null ? Math.max(0, views.forwards_count) : 0;
                    final int captionChars = item.noforwards || item.caption == null ? 0 : item.caption.length();
                    final int storyOffset = storyCal.getTimeZone().getOffset(item.date * 1000L) / 60_000;
                    d.execSQL("INSERT OR IGNORE INTO story_facts(story_id,ts_utc,day_key,kind,views,reactions,forwards,caption_chars,"
                        + "music_key,privacy,is_archived,is_protected,tz_offset_min,collector_introduced_at,updated_at,deleted) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?,1,?,?,?,?,0)",
                        new Object[]{item.id, item.date, dayKey, storyKind(item), viewCount, reactions, forwards, captionChars,
                            storyMusicKey(item.music), storyPrivacyKey(item), item.noforwards ? 1 : 0, storyOffset, introducedAt, scanId});
                    d.execSQL("UPDATE story_facts SET ts_utc=?,day_key=?,kind=?,views=?,reactions=?,forwards=?,caption_chars=?,"
                        + "music_key=?,privacy=?,is_archived=1,is_protected=?,tz_offset_min=?,updated_at=?,deleted=0 WHERE story_id=?",
                        new Object[]{item.date, dayKey, storyKind(item), viewCount, reactions, forwards, captionChars,
                            storyMusicKey(item.music), storyPrivacyKey(item), item.noforwards ? 1 : 0, storyOffset, scanId, item.id});
                }
                if (done && authoritativeFullWalk) {
                    final String startDay = dayKeyFromUnix(minDate, storyCal);
                    final String endDay = dayKeyFromUnix(maxDate, storyCal);
                    d.execSQL("UPDATE story_facts SET deleted=1,updated_at=? WHERE is_archived=1 AND deleted=0 "
                        + "AND day_key>=? AND day_key<=? AND updated_at<?",
                        new Object[]{System.currentTimeMillis(), startDay, endDay, scanId});
                }
                final boolean watermarkDone = IosgramWrappedSyncPolicy.storyWatermarkDone(done, authoritativeFullWalk);
                d.execSQL("INSERT OR IGNORE INTO story_watermarks(year,offset_id,max_id,scan_id,backfill_done,total_count,updated_at) "
                    + "VALUES(?,?,?,?,?,?,?)", new Object[]{year, 0, 0, scanId, 0, 0, System.currentTimeMillis()});
                d.execSQL("UPDATE story_watermarks SET offset_id=?,max_id=MAX(max_id,?),scan_id=?,"
                    + "backfill_done=MAX(backfill_done,?),total_count=?,updated_at=? WHERE year=?",
                    new Object[]{watermarkDone ? 0 : Math.max(1, nextOffset), Math.max(0, maxId), scanId,
                        watermarkDone ? 1 : 0, Math.max(0, totalCount), System.currentTimeMillis(), year});
                d.setTransactionSuccessful();
                dataRevision.incrementAndGet();
                return true;
            } catch (Throwable e) { FileLog.e(e); return false; }
            finally { d.endTransaction(); }
        }
    }

    private boolean isStoryArchiveComplete(int year) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return false;
            try (Cursor c = db().rawQuery("SELECT backfill_done,offset_id FROM story_watermarks WHERE year=? LIMIT 1",
                new String[]{String.valueOf(year)})) {
                return c.moveToFirst() && IosgramWrappedSyncPolicy.isStoryArchiveComplete(c.getInt(0) == 1, c.getInt(1));
            } catch (Throwable ignore) { return false; }
        }
    }

    private static final class DialogTarget {
        final long dialogId;
        final int topMessage;
        final int topDate;
        final boolean isOwnChannel;
        final boolean isGroup;
        final boolean isForum;
        final String title;

        DialogTarget(long dialogId, int topMessage, int topDate, boolean isOwnChannel, boolean isGroup, boolean isForum, String title) {
            this.dialogId = dialogId;
            this.topMessage = topMessage;
            this.topDate = topDate;
            this.isOwnChannel = isOwnChannel;
            this.isGroup = isGroup;
            this.isForum = isForum;
            this.title = title;
        }
    }

    private boolean allTargetsComplete(int year, List<DialogTarget> targets, int minDate, int maxDate) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return false;
            final SQLiteDatabase d = db();
            final String[] args = {String.valueOf(year), ""};
            for (DialogTarget target : targets) {
                args[1] = String.valueOf(target.dialogId);
                try (Cursor c = d.rawQuery("SELECT max_mid,scan_id,facts_version,backfill_done FROM dialog_watermarks "
                    + "WHERE year=? AND dialog_id=? LIMIT 1", args)) {
                    if (!c.moveToFirst() || !IosgramWrappedSyncPolicy.isDialogTargetFresh(c.getInt(2), c.getInt(3) == 1,
                        c.getLong(1), c.getInt(0), target.topMessage, target.topDate, minDate, maxDate)) return false;
                }
            }
            final long selfId = UserConfig.getInstance(account).getClientUserId();
            if (isSavedYearPending(year) && selfId != 0L) {
                try (Cursor c = d.rawQuery("SELECT 1 FROM dialog_watermarks WHERE year=? AND dialog_id=? AND backfill_done=1 AND facts_version>=2 LIMIT 1",
                    new String[]{String.valueOf(year), String.valueOf(selfId)})) {
                    if (!c.moveToFirst()) return false;
                }
            }
            return true;
        }
    }

    private int runYearSync(int year, boolean fullBackfill, boolean softAuto) {
        final MessagesController mc = MessagesController.getInstance(account);
        final int[] bounds = yearUnixBounds(year);
        final int minDate = bounds[0];
        final int maxDate = bounds[1];

        // 1. Collect candidate dialogs (main + archived folders)
        final List<DialogTarget> targets = fetchCandidateDialogs(minDate, softAuto ? MAX_DIALOGS_AUTO : MAX_DIALOGS_MANUAL);
        final int total = targets.size();
        currentSyncPermit().dialogTargetsComplete = false;

        final HashMap<Long, Long> linkedGroupToChannel = buildLinkedGroupMap(mc);
        final AtomicInteger nextIdx = new AtomicInteger(0);
        final AtomicInteger doneCount = new AtomicInteger(0);
        final AtomicInteger addedCount = new AtomicInteger(0);
        final AtomicLong lastEmitMs = new AtomicLong(0L);
        // Dedicated call search is bounded per year run; completed dialogs cost zero RPC until top_message advances.
        final AtomicInteger callBudget = new AtomicInteger(softAuto ? 9 : 360);
        final AtomicInteger callRefreshBudget = new AtomicInteger(softAuto ? 3 : 40);

        emitProgress(new SyncState(true, softAuto, year, 0, total, 0, "", 0, getLastSyncTs()));

        final int workerCount = total == 0 ? 0 : (softAuto ? 1 : Math.min(4, total));
        final CountDownLatch workersLatch = new CountDownLatch(workerCount);
        for (int w = 0; w < workerCount; w++) {
            final Thread worker = new Thread(() -> {
                try {
                    if (!isSyncActive()) return;
                    final Calendar cal = calendarForYear(year);
                    while (isSyncActive()) {
                        final int i = nextIdx.getAndIncrement();
                        if (i >= total) break;
                        final DialogTarget dt = targets.get(i);
                        syncSingleDialog(dt, year, minDate, maxDate, fullBackfill, softAuto,
                            linkedGroupToChannel, cal, callBudget, callRefreshBudget, delta -> {
                                final int aSum = addedCount.addAndGet(delta);
                                final long now = System.currentTimeMillis();
                                final int fwSec = (int) Math.max(0L, (floodUntilMs.get() - now + 999L) / 1000L);
                                if (now - lastEmitMs.get() >= 250L || fwSec > 0) {
                                    lastEmitMs.set(now);
                                    emitProgress(new SyncState(true, softAuto, year, doneCount.get(), total, aSum, dt.title, fwSec, getLastSyncTs()));
                                }
                            });
                        final int done = doneCount.incrementAndGet();
                        final long now = System.currentTimeMillis();
                        final int fwSec = (int) Math.max(0L, (floodUntilMs.get() - now + 999L) / 1000L);
                        if (now - lastEmitMs.get() >= 140L || done == total || fwSec > 0) {
                            lastEmitMs.set(now);
                            emitProgress(new SyncState(true, softAuto, year, done, total, addedCount.get(), dt.title, fwSec, getLastSyncTs()));
                        }
                        if (softAuto && !isSyncCancelled()) {
                            sleepInterruptible(420L);
                        }
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                } finally {
                    workersLatch.countDown();
                }
            }, "iosgramWrappedW" + w + "-" + account);
            worker.setPriority(softAuto ? Thread.MIN_PRIORITY : (Thread.MIN_PRIORITY + 1));
            worker.start();
        }

        boolean workersFinished = false;
        try { workersFinished = workersLatch.await(90, TimeUnit.MINUTES); }
        catch (InterruptedException ignore) { Thread.currentThread().interrupt(); }
        if (!workersFinished) fenceSyncAfterWorkerTimeout();

        // A successful return is not proof of coverage: every candidate needs a complete v2-facts watermark.
        currentSyncPermit().dialogTargetsComplete = workersFinished && isSyncActive()
            && currentSyncPermit().dialogDiscoveryComplete && allTargetsComplete(year, targets, minDate, maxDate);

        currentSyncPermit().storyArchiveComplete = false;
        if (isSyncActive()) {
            syncOwnStoriesArchive(year, minDate, maxDate, fullBackfill, softAuto);
            currentSyncPermit().storyArchiveComplete = isStoryArchiveComplete(year);
        }

        // 2. Refresh lightweight 50/50 peer_balance (1 RPC limit=1 per top-12 private chat, NO message download!)
        if (isSyncActive()) {
            refreshTopPeerBalances(year, minDate, maxDate);
        }
        return addedCount.get();
    }

    private interface ChunkCallback {
        void onCommitted(int addedDelta);
    }

    private List<DialogTarget> fetchCandidateDialogs(int minDate, int maxDialogs) {
        final MessagesController mc = MessagesController.getInstance(account);
        final HashMap<Long, DialogTarget> map = new HashMap<>();

        // Seed from already-loaded dialogs in memory first (main + archive)
        for (int folder = 0; folder <= 1; folder++) {
            final ArrayList<TLRPC.Dialog> mem = mc.getDialogs(folder);
            if (mem == null) continue;
            for (TLRPC.Dialog d : mem) {
                addCandidateDialog(map, mc, d.id, d.top_message, d.last_message_date, minDate);
            }
        }

        // Also seed from local Telegram dialogs table (covers chats not yet paged into memory)
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        final List<long[]> localDlgs = Collections.synchronizedList(new ArrayList<>());
        final CountDownLatch localLatch = new CountDownLatch(1);
        storage.getStorageQueue().postRunnable(() -> {
            SQLiteCursor c = null;
            try {
                c = storage.getDatabase().queryFinalized(String.format(Locale.US,
                    "SELECT did, date, last_mid FROM dialogs WHERE date >= %d", minDate));
                while (c.next()) {
                    localDlgs.add(new long[]{c.longValue(0), c.intValue(1), c.intValue(2)});
                }
            } catch (Throwable ignore) {
            } finally {
                if (c != null) c.dispose();
                localLatch.countDown();
            }
        });
        try { localLatch.await(4, TimeUnit.SECONDS); } catch (InterruptedException ignore) {}
        synchronized (localDlgs) {
            for (long[] row : localDlgs) {
                addCandidateDialog(map, mc, row[0], (int) row[2], (int) row[1], minDate);
            }
        }

        // Always scan BOTH main (folder=0) and archived (folder=1) folders so main never starves archive.
        // Discovery failure is not an empty year: a Saved migration cannot finish on a partial candidate list.
        currentSyncPermit().dialogDiscoveryComplete = false;
        boolean discoveryComplete = !isSyncCancelled();
        // Paginate strictly on NON-pinned dialogs: a single old pinned chat would otherwise abort on page 0.
        for (int folder = 0; folder <= 1 && !isSyncCancelled(); folder++) {
            boolean folderComplete = false;
            int offsetDate = 0;
            int offsetId = 0;
            TLRPC.InputPeer offsetPeer = new TLRPC.TL_inputPeerEmpty();
            for (int page = 0; page < 60 && !isSyncCancelled(); page++) {
                waitForFlood();
                if (isSyncCancelled()) break;
                final TLRPC.TL_messages_getDialogs req = new TLRPC.TL_messages_getDialogs();
                req.folder_id = folder;
                req.flags |= TLObject.FLAG_1;
                req.exclude_pinned = page > 0;
                req.offset_date = offsetDate;
                req.offset_id = offsetId;
                req.offset_peer = offsetPeer;
                req.limit = 100;
                final Object resp = sendSyncWithRetry(req, 22_000L, 2);
                if (resp instanceof TLRPC.TL_error) {
                    if (!handleFlood((TLRPC.TL_error) resp)) break;
                    page--;
                    continue;
                }
                if (!(resp instanceof TLRPC.messages_Dialogs)) break;
                final TLRPC.messages_Dialogs res = (TLRPC.messages_Dialogs) resp;
                if (res.users != null && !res.users.isEmpty()) mc.putUsers(res.users, false);
                if (res.chats != null && !res.chats.isEmpty()) mc.putChats(res.chats, false);
                if (res.dialogs == null || res.dialogs.isEmpty()) { folderComplete = true; break; }

                final HashMap<Long, Integer> msgDates = new HashMap<>();
                if (res.messages != null) {
                    for (TLRPC.Message m : res.messages) {
                        final long did = MessageObject.getDialogId(m);
                        final Integer prev = msgDates.get(did);
                        if (prev == null || m.date > prev) msgDates.put(did, m.date);
                    }
                }
                int oldestNonPinnedDate = Integer.MAX_VALUE;
                long lastNonPinnedDid = 0;
                int lastNonPinnedTopMid = 0;
                for (TLRPC.Dialog d : res.dialogs) {
                    if (!(d instanceof TLRPC.TL_dialog)) continue;
                    final long did = DialogObject.getPeerDialogId(d.peer);
                    final Integer md = msgDates.get(did);
                    final int topD = md != null ? md : d.last_message_date;
                    addCandidateDialog(map, mc, did, d.top_message, topD, minDate);
                    if (!d.pinned && topD > 0 && topD <= oldestNonPinnedDate) {
                        oldestNonPinnedDate = topD;
                        lastNonPinnedDid = did;
                        lastNonPinnedTopMid = d.top_message;
                    }
                }
                if (!(res instanceof TLRPC.TL_messages_dialogsSlice)) {
                    folderComplete = true;
                    break;
                }
                if (oldestNonPinnedDate < minDate - 86400 * 7) {
                    folderComplete = true;
                    break;
                }
                if (oldestNonPinnedDate == Integer.MAX_VALUE || (oldestNonPinnedDate == offsetDate && lastNonPinnedTopMid == offsetId)) {
                    break; // repeated/pinned-only slice: incomplete, never guessed complete
                }
                offsetDate = oldestNonPinnedDate;
                offsetId = lastNonPinnedTopMid;
                final TLRPC.InputPeer np = mc.getInputPeer(lastNonPinnedDid);
                if (np == null || np instanceof TLRPC.TL_inputPeerEmpty) break;
                offsetPeer = np;
            }
            discoveryComplete &= folderComplete;
        }

        // Ensure Saved Messages (selfId) is included when active in case it scrolled or had empty peer date
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        if (selfId != 0 && !map.containsKey(selfId)) {
            final TLRPC.Dialog selfDlg = mc.dialogs_dict.get(selfId);
            if (selfDlg == null) addCandidateDialog(map, mc, selfId, 0, 0, minDate);
            else if (selfDlg.last_message_date == 0 || selfDlg.last_message_date >= minDate) {
                addCandidateDialog(map, mc, selfId, selfDlg.top_message, selfDlg.last_message_date, minDate);
            }
        }

        final List<DialogTarget> out = new ArrayList<>(map.values());
        Collections.sort(out, (a, b) -> Integer.compare(b.topDate, a.topDate));
        if (out.size() > maxDialogs) {
            discoveryComplete = false;
            out.subList(maxDialogs, out.size()).clear();
        }
        currentSyncPermit().dialogDiscoveryComplete = discoveryComplete && !isSyncCancelled();
        return out;
    }

    private void addCandidateDialog(HashMap<Long, DialogTarget> map, MessagesController mc,
                                    long did, int topMid, int topDate, int minDate) {
        if (did == 0 || DialogObject.isEncryptedDialog(did)) return;
        // Skip Telegram service notifications (777000) and obviously inactive old dialogs
        if (did == 777000L || did == 42777L) return;
        if (topDate > 0 && topDate < minDate) return;

        boolean isOwnCh = false;
        boolean isGroup = false;
        boolean isForum = false;
        if (DialogObject.isChatDialog(did)) {
            final TLRPC.Chat ch = mc.getChat(-did);
            if (ch == null) return;
            if (ChatObject.isChannelAndNotMegaGroup(ch)) {
                if (!isOwnChannel(ch)) {
                    // CRITICAL: Never download foreign channel histories!
                    return;
                }
                isOwnCh = true;
            } else {
                isGroup = true;
                isForum = ch.forum;
            }
        } else {
            final TLRPC.User u = mc.getUser(did);
            if (u != null && u.bot) return; // skip bots by default to keep download lean & personal
        }

        final DialogTarget prev = map.get(did);
        if (prev == null || topMid > prev.topMessage || topDate > prev.topDate) {
            map.put(did, new DialogTarget(did, Math.max(topMid, prev != null ? prev.topMessage : 0),
                Math.max(topDate, prev != null ? prev.topDate : 0),
                isOwnCh, isGroup, isForum, resolvePeerTitle(did, null)));
        }
    }

    private static final class Watermark {
        final int maxMid;
        final int minMid;
        final boolean backfillDone;
        final int factsVersion, factsOffsetMid;
        final long scanId;
        Watermark(int maxMid, int minMid, boolean backfillDone, int factsVersion, int factsOffsetMid, long scanId) {
            this.maxMid = maxMid; this.minMid = minMid; this.backfillDone = backfillDone;
            this.factsVersion = factsVersion; this.factsOffsetMid = factsOffsetMid; this.scanId = scanId;
        }
    }

    private Watermark getWatermark(int year, long dialogId) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return null;
            try (Cursor c = db().rawQuery(
                "SELECT max_mid, min_mid, backfill_done, facts_version, facts_offset_mid, scan_id FROM dialog_watermarks WHERE year = ? AND dialog_id = ?",
                new String[]{String.valueOf(year), String.valueOf(dialogId)})) {
                if (c.moveToFirst()) {
                    return new Watermark(c.getInt(0), c.getInt(1), c.getInt(2) != 0, c.getInt(3), c.getInt(4), c.getLong(5));
                }
            } catch (Throwable ignore) {}
        }
        return null;
    }

    private int syncSingleDialog(DialogTarget dt, int year, int minDate, int maxDate,
                                 boolean fullBackfill, boolean softAuto,
                                 HashMap<Long, Long> linkedGroupToChannel, Calendar cal,
                                 AtomicInteger callBudget, AtomicInteger callRefreshBudget, ChunkCallback onChunk) {
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        final int added = syncMessageHistory(dt, year, minDate, maxDate, fullBackfill, softAuto,
            linkedGroupToChannel, cal, onChunk);
        if (!isSyncCancelled() && !dt.isOwnChannel && !dt.isGroup && dt.dialogId > 0 && dt.dialogId != selfId) {
            ensureCallTarget(year, dt.dialogId);
            syncCallsForDialog(dt, year, minDate, maxDate, softAuto, callBudget, callRefreshBudget, cal);
        }
        return added;
    }

    private int syncMessageHistory(DialogTarget dt, int year, int minDate, int maxDate,
                                   boolean fullBackfill, boolean softAuto,
                                   HashMap<Long, Long> linkedGroupToChannel, Calendar cal,
                                   ChunkCallback onChunk) {
        Watermark wm = getWatermark(year, dt.dialogId);
        final boolean authoritativeWalk = currentSyncPermit().authoritativeFactsRebuild;
        if (authoritativeWalk && (wm == null || wm.scanId <= 0L)) wm = null;
        if (!authoritativeWalk && wm != null && wm.factsVersion < 2) {
            final int migrated = backfillMissingFacts(dt, wm, year, minDate, maxDate,
                softAuto ? MAX_PAGES_PER_DIALOG_DAILY : MAX_PAGES_PER_DIALOG_YEAR, cal);
            wm = getWatermark(year, dt.dialogId);
            if (wm == null || wm.factsVersion < 2) return migrated;
        }
        if (wm != null && wm.scanId <= 0L && dt.isOwnChannel && !authoritativeWalk) {
            reconcileOwnChannel(dt, year, minDate, maxDate, cal);
        }
        // Zero-RPC skip ONLY when backfill is 100% done, v7 facts are present, and no newer message exists.
        if (!authoritativeWalk && wm != null && wm.scanId <= 0L && wm.factsVersion >= 2
            && wm.backfillDone && dt.topMessage > 0 && dt.topMessage <= wm.maxMid) {
            return 0;
        }

        final MessagesController mc = MessagesController.getInstance(account);
        final TLRPC.InputPeer peer = mc.getInputPeer(dt.dialogId);
        if (peer == null || peer instanceof TLRPC.TL_inputPeerEmpty) return 0;

        final long selfId = UserConfig.getInstance(account).getClientUserId();
        final boolean isSavedMessages = (dt.dialogId == selfId);
        final Long linkedChId = linkedGroupToChannel.get(dt.dialogId);
        final int pageBudget = softAuto ? MAX_PAGES_PER_DIALOG_DAILY : MAX_PAGES_PER_DIALOG_YEAR;
        final HashSet<Integer> seenMids = new HashSet<>();
        final long factScanId = wm != null && wm.scanId > 0L ? wm.scanId
            : (authoritativeWalk ? nextAuthoritativeScanId() : 0L);

        int totalAdded = 0;
        int pagesUsed = 0;
        // Own channels & Saved Messages use getHistory directly (100% of items are user's own,
        // and search(from_id=self) can miss forwarded posts inside Saved Messages).
        // Forum search indexes are topic-sharded/inexact on some DCs; getHistory sees every topic and gives a contiguous ID watermark.
        boolean useHistoryFallback = dt.isOwnChannel || isSavedMessages || dt.isForum;

        if (wm == null) {
            // === Initial clean top-down scan: guarantees a strictly contiguous [lastDoneMinMid .. anchorMaxMid] ===
            DayBucketStore acc = newMessageBucket(factScanId);
            YearHighlight hl = new YearHighlight();
            int chunkAdded = 0;
            int chunkPages = 0;
            int anchorMaxMid = dt.topMessage;
            int lastDoneMinMid = Integer.MAX_VALUE;
            int offsetId = 0;
            int expectedSelfCount = -1;
            int ownSearchSeen = 0;
            boolean searchInexact = false;
            boolean reachedOldEnd = false;
            boolean hadError = false;
            boolean everUsedHistory = useHistoryFallback;

            while (!isSyncCancelled() && pagesUsed < pageBudget && (useHistoryFallback || pagesUsed < 200)) {
                waitForFlood();
                if (isSyncCancelled()) break;

                final Object resp = fetchPage(peer, offsetId, minDate, maxDate, useHistoryFallback);
                if (resp instanceof TLRPC.TL_error) {
                    final TLRPC.TL_error err = (TLRPC.TL_error) resp;
                    if (handleFlood(err)) continue;
                    if (!useHistoryFallback) {
                        useHistoryFallback = true;
                        everUsedHistory = true;
                        continue;
                    }
                    hadError = true;
                    break;
                }
                if (!(resp instanceof TLRPC.messages_Messages)) {
                    hadError = true;
                    break;
                }
                pagesUsed++;
                chunkPages++;
                final TLRPC.messages_Messages res = (TLRPC.messages_Messages) resp;
                if (res.chats != null && !res.chats.isEmpty()) mc.putChats(res.chats, false);
                if (!useHistoryFallback && res.inexact) {
                    // Do not commit sparse/inexact search pages as a contiguous history range.
                    everUsedHistory = true;
                }
                if (!useHistoryFallback && expectedSelfCount < 0) {
                    if (res instanceof TLRPC.TL_messages_messagesSlice || res instanceof TLRPC.TL_messages_channelMessages) {
                        expectedSelfCount = res.count;
                        searchInexact = res.inexact;
                    } else if (res.messages != null) {
                        expectedSelfCount = res.messages.size();
                    }
                }
                if (res.messages == null || res.messages.isEmpty()) {
                    reachedOldEnd = true;
                    break;
                }
                int pageMinId = Integer.MAX_VALUE;
                boolean passedMinDate = false;
                for (TLRPC.Message m : res.messages) {
                    if (m.id <= 0) continue;
                    if (m.id < pageMinId) pageMinId = m.id;
                    if (m.id > anchorMaxMid) anchorMaxMid = m.id;
                    if (m.date > maxDate) continue;
                    if (m.date < minDate) {
                        passedMinDate = true;
                        continue;
                    }
                    if (!seenMids.add(m.id)) continue;
                    if (m instanceof TLRPC.TL_messageEmpty) continue;
                    if (!dt.isOwnChannel && !dt.isGroup && !isSavedMessages
                        && acc.captureServiceCall(m, dt.dialogId, selfId, cal)) continue;
                    if (m instanceof TLRPC.TL_messageService) continue;

                    if (dt.isOwnChannel) {
                        acc.addOwnChannelPost(m, year, dt.dialogId, dt.title, cal);
                        chunkAdded++;
                    } else if (isOwnOutgoingMessage(m, selfId, isSavedMessages)) {
                        if (isSavedMessages) acc.addSavedMessage(m, year, dt.dialogId, cal);
                        else acc.addOwnMessage(m, year, dt.dialogId, dt.isGroup, dt.title, linkedChId, mc, cal, hl);
                        chunkAdded++;
                        if (!useHistoryFallback) ownSearchSeen++;
                    }
                }
                if (pageMinId != Integer.MAX_VALUE && pageMinId < lastDoneMinMid) {
                    lastDoneMinMid = pageMinId;
                }

                final boolean isNonSliceFull = (res instanceof TLRPC.TL_messages_messages);
                if (passedMinDate || isNonSliceFull || pageMinId == Integer.MAX_VALUE || pageMinId <= 1 || pageMinId == offsetId) {
                    reachedOldEnd = true;
                    break;
                }
                offsetId = pageMinId;

                if (useHistoryFallback && chunkPages >= CHECKPOINT_EVERY_PAGES && anchorMaxMid > 0 && lastDoneMinMid != Integer.MAX_VALUE) {
                    if (!commitDeltaAndWatermark(acc, year, dt, anchorMaxMid, lastDoneMinMid, false, hl)) return totalAdded;
                    totalAdded += chunkAdded;
                    if (chunkAdded > 0 && onChunk != null) onChunk.onCommitted(chunkAdded);
                    acc = newMessageBucket(factScanId);
                    hl = new YearHighlight();
                    chunkAdded = 0;
                    chunkPages = 0;
                }
            }

            // Safety verification: if server search(from_id=self) stopped early WITHOUT crossing minDate
            // (including inexact/truncated private-chat search indexes) OR returned fewer hits than its own
            // reported count, walk getHistory with the SAME seenMids set so zero own messages are missed
            // and zero incoming messages are ever saved.
            final boolean truncatedSearch = !useHistoryFallback && !hadError && !isSyncCancelled()
                && dt.topDate >= minDate && dt.topMessage > 0
                && (searchInexact || (!reachedOldEnd && pagesUsed >= 200)
                    || (reachedOldEnd && lastDoneMinMid > 1 && lastDoneMinMid != Integer.MAX_VALUE
                        && (ownSearchSeen == 0 || (expectedSelfCount > 0 && ownSearchSeen + 5 < expectedSelfCount))));
            final boolean underCounted = !useHistoryFallback && reachedOldEnd && !hadError && !isSyncCancelled()
                && !searchInexact && expectedSelfCount > 0 && (ownSearchSeen + 5 < expectedSelfCount);
            final boolean emptyActiveDialog = !useHistoryFallback && reachedOldEnd && !hadError
                && !isSyncCancelled() && ownSearchSeen == 0 && dt.topDate >= minDate && dt.topMessage > 0;
            int historyMinMid = Integer.MAX_VALUE;
            boolean mixedHistoryFallback = false;
            if ((underCounted || emptyActiveDialog || truncatedSearch) && pagesUsed < pageBudget) {
                mixedHistoryFallback = true;
                everUsedHistory = true;
                int hOffset = 0;
                int hBudget = pageBudget - pagesUsed;
                int hUsed = 0;
                boolean hEnded = false;
                boolean hError = false;
                while (!isSyncCancelled() && hUsed < hBudget) {
                    waitForFlood();
                    if (isSyncCancelled()) break;
                    final Object resp = fetchPage(peer, hOffset, minDate, maxDate, true);
                    if (resp instanceof TLRPC.TL_error) {
                        if (handleFlood((TLRPC.TL_error) resp)) continue;
                        hError = true;
                        break;
                    }
                    if (!(resp instanceof TLRPC.messages_Messages)) {
                        hError = true;
                        break;
                    }
                    hUsed++;
                    pagesUsed++;
                    chunkPages++;
                    final TLRPC.messages_Messages res = (TLRPC.messages_Messages) resp;
                    if (res.chats != null && !res.chats.isEmpty()) mc.putChats(res.chats, false);
                    if (res.messages == null || res.messages.isEmpty()) {
                        hEnded = true;
                        break;
                    }
                    int pageMinId = Integer.MAX_VALUE;
                    boolean passedMinDate = false;
                    for (TLRPC.Message m : res.messages) {
                        if (m.id <= 0) continue;
                        if (m.id < pageMinId) pageMinId = m.id;
                        if (m.id > anchorMaxMid) anchorMaxMid = m.id;
                        if (m.date > maxDate) continue;
                        if (m.date < minDate) {
                            passedMinDate = true;
                            continue;
                        }
                        if (!seenMids.add(m.id)) continue;
                        if (m instanceof TLRPC.TL_messageEmpty) continue;
                        if (!dt.isOwnChannel && !dt.isGroup && !isSavedMessages
                            && acc.captureServiceCall(m, dt.dialogId, selfId, cal)) continue;
                        if (m instanceof TLRPC.TL_messageService) continue;
                        if (isOwnOutgoingMessage(m, selfId, isSavedMessages)) {
                            if (isSavedMessages) acc.addSavedMessage(m, year, dt.dialogId, cal);
                            else acc.addOwnMessage(m, year, dt.dialogId, dt.isGroup, dt.title, linkedChId, mc, cal, hl);
                            chunkAdded++;
                        }
                    }
                    if (pageMinId != Integer.MAX_VALUE) {
                        if (pageMinId < lastDoneMinMid) lastDoneMinMid = pageMinId;
                        if (pageMinId < historyMinMid) historyMinMid = pageMinId;
                    }
                    if (passedMinDate || (res instanceof TLRPC.TL_messages_messages)
                        || pageMinId == Integer.MAX_VALUE || pageMinId <= 1 || pageMinId == hOffset) {
                        hEnded = true;
                        break;
                    }
                    hOffset = pageMinId;
                    if (chunkPages >= CHECKPOINT_EVERY_PAGES && chunkAdded > 0 && anchorMaxMid > 0 && lastDoneMinMid != Integer.MAX_VALUE) {
                        if (!commitDeltaAndWatermark(acc, year, dt, anchorMaxMid,
                            historyMinMid != Integer.MAX_VALUE ? historyMinMid : lastDoneMinMid, false, hl)) return totalAdded;
                        totalAdded += chunkAdded;
                        if (chunkAdded > 0 && onChunk != null) onChunk.onCommitted(chunkAdded);
                        acc = newMessageBucket(factScanId);
                        hl = new YearHighlight();
                        chunkAdded = 0;
                        chunkPages = 0;
                    }
                }
                if (!hEnded || hError) {
                    // Budget exhaustion or RPC failure is never proof of completeness, for groups and forums either.
                    reachedOldEnd = false;
                    hadError = hadError || hError;
                }
            }

            // Never record a watermark if page 0 failed with a network error!
            if (pagesUsed > 0) {
                final boolean done = reachedOldEnd && !hadError && !isSyncCancelled();
                final int finalMax = anchorMaxMid > 0 ? anchorMaxMid : (lastDoneMinMid != Integer.MAX_VALUE ? lastDoneMinMid : 0);
                final int contiguousMin = mixedHistoryFallback && historyMinMid != Integer.MAX_VALUE ? historyMinMid : lastDoneMinMid;
                final int finalMin = contiguousMin != Integer.MAX_VALUE ? contiguousMin : (done ? 1 : finalMax);
                if (finalMax > 0 || done) {
                    if (!commitDeltaAndWatermark(acc, year, dt,
                        Math.max(1, finalMax), Math.max(1, finalMin), done, hl)) return totalAdded;
                    totalAdded += chunkAdded;
                    if (chunkAdded > 0 && onChunk != null) onChunk.onCommitted(chunkAdded);
                }
            }
            return totalAdded;
        }

        // === Existing contiguous watermark [wm.minMid .. wm.maxMid] ===
        int curMaxMid = wm.maxMid;
        int curMinMid = wm.minMid;
        boolean backfillDone = wm.backfillDone;

        // Phase A: fetch new messages strictly above wm.maxMid.
        // Atomic commit ONLY when Phase A cleanly meets <= wm.maxMid (prevents creating a gap!).
        if (!isSyncCancelled() && (dt.topMessage == 0 || dt.topMessage > wm.maxMid)) {
            final DayBucketStore accA = newMessageBucket(factScanId);
            final YearHighlight hlA = new YearHighlight();
            int addedA = 0;
            int maxSeenA = Math.max(wm.maxMid, dt.topMessage);
            int offsetId = 0;
            boolean phaseAComplete = false;
            boolean phaseAError = false;
            boolean phaseAUseHistory = useHistoryFallback;

            while (!isSyncCancelled() && pagesUsed < pageBudget) {
                waitForFlood();
                if (isSyncCancelled()) break;

                final Object resp = fetchPage(peer, offsetId, minDate, maxDate, phaseAUseHistory);
                if (resp instanceof TLRPC.TL_error) {
                    final TLRPC.TL_error err = (TLRPC.TL_error) resp;
                    if (handleFlood(err)) continue;
                    if (!phaseAUseHistory) {
                        phaseAUseHistory = true;
                        continue;
                    }
                    phaseAError = true;
                    break;
                }
                if (!(resp instanceof TLRPC.messages_Messages)) {
                    phaseAError = true;
                    break;
                }
                pagesUsed++;
                final TLRPC.messages_Messages res = (TLRPC.messages_Messages) resp;
                if (res.chats != null && !res.chats.isEmpty()) mc.putChats(res.chats, false);
                if (!phaseAUseHistory && res.inexact) { phaseAUseHistory = true; continue; }
                if (res.messages == null || res.messages.isEmpty()) {
                    phaseAComplete = true;
                    break;
                }
                int pageMinId = Integer.MAX_VALUE;
                boolean hitWatermark = false;
                boolean passedMinDate = false;
                for (TLRPC.Message m : res.messages) {
                    if (m.id <= 0) continue;
                    if (m.id < pageMinId) pageMinId = m.id;
                    if (m.id <= wm.maxMid) {
                        hitWatermark = true;
                        continue;
                    }
                    if (m.id > maxSeenA) maxSeenA = m.id;
                    if (m.date > maxDate) continue;
                    if (m.date < minDate) {
                        passedMinDate = true;
                        continue;
                    }
                    if (!seenMids.add(m.id)) continue;
                    if (m instanceof TLRPC.TL_messageEmpty) continue;
                    if (!dt.isOwnChannel && !dt.isGroup && !isSavedMessages
                        && accA.captureServiceCall(m, dt.dialogId, selfId, cal)) continue;
                    if (m instanceof TLRPC.TL_messageService) continue;

                    if (dt.isOwnChannel) {
                        accA.addOwnChannelPost(m, year, dt.dialogId, dt.title, cal);
                        addedA++;
                    } else if (isOwnOutgoingMessage(m, selfId, isSavedMessages)) {
                        if (isSavedMessages) accA.addSavedMessage(m, year, dt.dialogId, cal);
                        else accA.addOwnMessage(m, year, dt.dialogId, dt.isGroup, dt.title, linkedChId, mc, cal, hlA);
                        addedA++;
                    }
                }
                if (hitWatermark || passedMinDate || (res instanceof TLRPC.TL_messages_messages)
                    || pageMinId == Integer.MAX_VALUE || pageMinId <= 1 || pageMinId == offsetId) {
                    phaseAComplete = true;
                    break;
                }
                offsetId = pageMinId;
            }

            if (phaseAComplete && !phaseAError && !isSyncCancelled()) {
                curMaxMid = Math.max(curMaxMid, maxSeenA);
                if (addedA > 0 || curMaxMid != wm.maxMid) {
                    if (!commitDeltaAndWatermark(accA, year, dt, curMaxMid, curMinMid, backfillDone, hlA)) return totalAdded;
                    if (addedA > 0) {
                        totalAdded += addedA;
                        if (onChunk != null) onChunk.onCommitted(addedA);
                    }
                }
            }
        }

        // Phase B: resume older backfill strictly below wm.minMid (also advances gently during softAuto!).
        if (!isSyncCancelled() && !backfillDone && curMinMid > 1 && curMinMid != Integer.MAX_VALUE
            && (fullBackfill || softAuto) && pagesUsed < pageBudget) {
            DayBucketStore accB = newMessageBucket(factScanId);
            YearHighlight hlB = new YearHighlight();
            int chunkAdded = 0;
            int chunkPages = 0;
            int offsetId = curMinMid;
            int lastDoneMinMid = curMinMid;
            boolean reachedOldEnd = false;
            boolean phaseBError = false;
            // Private chats use getHistory in Phase B so truncated server search indexes never hide older messages.
            boolean phaseBUseHistory = useHistoryFallback || !dt.isGroup;

            while (!isSyncCancelled() && pagesUsed < pageBudget) {
                waitForFlood();
                if (isSyncCancelled()) break;

                final Object resp = fetchPage(peer, offsetId, minDate, maxDate, phaseBUseHistory);
                if (resp instanceof TLRPC.TL_error) {
                    final TLRPC.TL_error err = (TLRPC.TL_error) resp;
                    if (handleFlood(err)) continue;
                    if (!phaseBUseHistory) {
                        phaseBUseHistory = true;
                        continue;
                    }
                    phaseBError = true;
                    break;
                }
                if (!(resp instanceof TLRPC.messages_Messages)) {
                    phaseBError = true;
                    break;
                }
                pagesUsed++;
                chunkPages++;
                final TLRPC.messages_Messages res = (TLRPC.messages_Messages) resp;
                if (res.chats != null && !res.chats.isEmpty()) mc.putChats(res.chats, false);
                if (!phaseBUseHistory && res.inexact) { phaseBUseHistory = true; continue; }
                if (res.messages == null || res.messages.isEmpty()) {
                    reachedOldEnd = true;
                    break;
                }
                int pageMinId = Integer.MAX_VALUE;
                boolean passedMinDate = false;
                for (TLRPC.Message m : res.messages) {
                    if (m.id <= 0) continue;
                    if (m.id < pageMinId) pageMinId = m.id;
                    if (m.id >= curMinMid) continue;
                    if (m.date > maxDate) continue;
                    if (m.date < minDate) {
                        passedMinDate = true;
                        continue;
                    }
                    if (!seenMids.add(m.id)) continue;
                    if (m instanceof TLRPC.TL_messageEmpty) continue;
                    if (!dt.isOwnChannel && !dt.isGroup && !isSavedMessages
                        && accB.captureServiceCall(m, dt.dialogId, selfId, cal)) continue;
                    if (m instanceof TLRPC.TL_messageService) continue;

                    if (dt.isOwnChannel) {
                        accB.addOwnChannelPost(m, year, dt.dialogId, dt.title, cal);
                        chunkAdded++;
                    } else if (isOwnOutgoingMessage(m, selfId, isSavedMessages)) {
                        if (isSavedMessages) accB.addSavedMessage(m, year, dt.dialogId, cal);
                        else accB.addOwnMessage(m, year, dt.dialogId, dt.isGroup, dt.title, linkedChId, mc, cal, hlB);
                        chunkAdded++;
                    }
                }
                if (pageMinId != Integer.MAX_VALUE && pageMinId < lastDoneMinMid) {
                    lastDoneMinMid = pageMinId;
                }
                if (passedMinDate || (res instanceof TLRPC.TL_messages_messages)
                    || pageMinId == Integer.MAX_VALUE || pageMinId <= 1 || pageMinId == offsetId) {
                    reachedOldEnd = true;
                    break;
                }
                offsetId = pageMinId;

                if (chunkPages >= CHECKPOINT_EVERY_PAGES && lastDoneMinMid < curMinMid) {
                    if (!commitDeltaAndWatermark(accB, year, dt, curMaxMid, lastDoneMinMid, false, hlB)) return totalAdded;
                    curMinMid = lastDoneMinMid;
                    totalAdded += chunkAdded;
                    if (chunkAdded > 0 && onChunk != null) onChunk.onCommitted(chunkAdded);
                    accB = newMessageBucket(factScanId);
                    hlB = new YearHighlight();
                    chunkAdded = 0;
                    chunkPages = 0;
                }
            }

            final boolean nowDone = reachedOldEnd && !phaseBError && !isSyncCancelled();
            if (chunkAdded > 0 || lastDoneMinMid < curMinMid || nowDone) {
                curMinMid = Math.min(curMinMid, lastDoneMinMid);
                backfillDone = backfillDone || nowDone;
                if (!commitDeltaAndWatermark(accB, year, dt, curMaxMid, curMinMid, backfillDone, hlB)) return totalAdded;
                totalAdded += chunkAdded;
                if (chunkAdded > 0 && onChunk != null) onChunk.onCommitted(chunkAdded);
            }
        }

        return totalAdded;
    }

    private static final class CallWatermark {
        int maxMid, offsetMid, checkedTop;
        long scanId;
        boolean done;
    }

    private void ensureCallTarget(int year, long dialogId) {
        synchronized (dbLock) {
            if (!isSyncWriteAllowedLocked()) return;
            try {
                db().execSQL("INSERT OR IGNORE INTO call_watermarks(year,dialog_id,max_mid,offset_mid,checked_top,backfill_done,updated_at) "
                    + "VALUES(?,?,0,0,0,0,?)", new Object[]{year, dialogId, System.currentTimeMillis() / 1000L});
            } catch (Throwable e) { FileLog.e(e); }
        }
    }

    private CallWatermark getCallWatermark(int year, long dialogId) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return null;
            try (Cursor c = db().rawQuery("SELECT max_mid,offset_mid,checked_top,backfill_done,scan_id FROM call_watermarks WHERE year=? AND dialog_id=?",
                new String[]{String.valueOf(year), String.valueOf(dialogId)})) {
                if (!c.moveToFirst()) return null;
                CallWatermark w = new CallWatermark();
                w.maxMid = c.getInt(0); w.offsetMid = c.getInt(1); w.checkedTop = c.getInt(2); w.done = c.getInt(3) != 0; w.scanId = c.getLong(4);
                return w;
            }
        }
    }

    private static boolean reserveCallPage(AtomicInteger budget) {
        while (true) {
            final int left = budget.get();
            if (left <= 0) return false;
            if (budget.compareAndSet(left, left - 1)) return true;
        }
    }

    private static DayBucketStore newCallBucket(long scanId) {
        final DayBucketStore acc = new DayBucketStore();
        acc.callScanId = scanId;
        return acc;
    }

    private Object fetchCallPage(TLRPC.InputPeer peer, int offsetId, int minDate, int maxDate) {
        final TLRPC.TL_messages_search req = new TLRPC.TL_messages_search();
        req.peer = peer; req.q = ""; req.from_id = null; req.saved_peer_id = null; req.saved_reaction = null;
        req.filter = new TLRPC.TL_inputMessagesFilterPhoneCalls();
        req.min_date = Math.max(0, minDate - 1); req.max_date = maxDate + 1;
        req.offset_id = offsetId; req.limit = 100;
        return sendSyncWithRetry(req, 24_000L, 2);
    }

    /** Indexed two-direction phone-call history; never contributes to text totals or people ranking. */
    private void syncCallsForDialog(DialogTarget dt, int year, int minDate, int maxDate, boolean softAuto,
                                    AtomicInteger backfillBudget, AtomicInteger refreshBudget, Calendar cal) {
        final CallWatermark wm = getCallWatermark(year, dt.dialogId);
        if (wm == null) return;
        final boolean incremental = wm.done;
        if (incremental && dt.topMessage <= wm.checkedTop) return;
        final TLRPC.InputPeer peer = MessagesController.getInstance(account).getInputPeer(dt.dialogId);
        if (peer == null || peer instanceof TLRPC.TL_inputPeerEmpty) return;
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        final AtomicInteger budget = incremental ? refreshBudget : backfillBudget;
        final int pageLimit = softAuto ? 3 : 40;
        final int anchorTop = Math.max(Math.max(0, dt.topMessage), wm.checkedTop);
        final int oldMaxMid = wm.maxMid;
        int offset = incremental ? 0 : Math.max(0, wm.offsetMid);
        int contiguousMax = oldMaxMid;
        int pages = 0;
        boolean error = false;
        DayBucketStore pendingIncremental = incremental ? new DayBucketStore() : null;
        final long callScanId = incremental ? 0L : (wm.scanId > 0L ? wm.scanId
            : (currentSyncPermit().authoritativeFactsRebuild ? nextAuthoritativeScanId() : 0L));
        final HashSet<Integer> seen = new HashSet<>();
        while (!isSyncCancelled() && pages < pageLimit) {
            if (!reserveCallPage(budget)) break;
            waitForFlood();
            if (isSyncCancelled()) break;
            final Object response = fetchCallPage(peer, offset, minDate, maxDate);
            if (response instanceof TLRPC.TL_error) {
                if (handleFlood((TLRPC.TL_error) response)) continue;
                error = true; break;
            }
            if (!(response instanceof TLRPC.messages_Messages)) { error = true; break; }
            final TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
            if (res.inexact) { error = true; break; } // sparse search is never proof of complete call coverage
            pages++;
            final DayBucketStore acc = incremental ? pendingIncremental : newCallBucket(callScanId);
            int pageMin = Integer.MAX_VALUE;
            boolean hitOldWatermark = false, passedMinDate = false;
            if (res.messages != null) for (TLRPC.Message m : res.messages) {
                if (m == null || m.id <= 0) continue;
                if (m.id < pageMin) pageMin = m.id;
                if (!seen.add(m.id)) continue;
                if (incremental && oldMaxMid > 0 && m.id <= oldMaxMid) { hitOldWatermark = true; continue; }
                if (m.date > maxDate) continue;
                if (m.date < minDate) { passedMinDate = true; continue; }
                contiguousMax = Math.max(contiguousMax, m.id);
                acc.captureServiceCall(m, dt.dialogId, selfId, cal);
            }
            final boolean empty = res.messages == null || res.messages.isEmpty();
            if (!empty && offset > 0 && pageMin == offset && res.messages.size() > 1) { error = true; break; }
            final boolean done = empty || hitOldWatermark || passedMinDate
                || res instanceof TLRPC.TL_messages_messages || pageMin == Integer.MAX_VALUE
                || pageMin <= 1 || pageMin == offset;
            if (incremental) {
                if (!done) { offset = pageMin; continue; }
                // Publish incremental max_mid only after the contiguous walk met the previous watermark/end.
                commitCallWatermark(pendingIncremental, year, dt.dialogId, contiguousMax, 0, anchorTop, true);
                return;
            }
            contiguousMax = Math.max(contiguousMax, wm.maxMid);
            if (!commitCallWatermark(acc, year, dt.dialogId, contiguousMax, done ? 0 : pageMin, done ? anchorTop : 0, done)) return;
            if (done) return;
            offset = pageMin;
        }
        // Incomplete incremental passes intentionally publish nothing; the next run restarts above oldMaxMid.
        if (error || isSyncCancelled()) return;
    }

    private boolean commitCallWatermark(DayBucketStore acc, int year, long dialogId, int maxMid,
                                        int nextOffset, int checkedTop, boolean done) {
        if (!done && nextOffset == Integer.MAX_VALUE) return false;
        synchronized (dbLock) {
            if (!isSyncWriteAllowedLocked()) return false;
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                insertCompactFactsInTx(d, acc);
                if (done && acc.callScanId > 0L) {
                    final int coveredMax = Math.max(maxMid, checkedTop);
                    d.execSQL("UPDATE call_facts SET deleted=1 WHERE dialog_id=? AND day_key>=? AND day_key<=? "
                        + "AND mid BETWEEN 1 AND ? AND last_seen_scan<>?", new Object[]{dialogId,
                        String.format(Locale.US, "%04d-01-01", year), String.format(Locale.US, "%04d-12-31", year),
                        coveredMax > 0 ? coveredMax : Integer.MAX_VALUE, acc.callScanId});
                }
                d.execSQL("UPDATE call_watermarks SET max_mid=MAX(max_mid,?),offset_mid=?,checked_top=?,backfill_done=?,"
                    + "scan_id=CASE WHEN ?!=0 THEN 0 WHEN ?>0 THEN ? ELSE scan_id END,updated_at=? "
                    + "WHERE year=? AND dialog_id=?",
                    new Object[]{Math.max(0, maxMid), done ? 0 : Math.max(1, nextOffset), done ? Math.max(0, checkedTop) : 0,
                        done ? 1 : 0, done ? 1 : 0, acc.callScanId, acc.callScanId,
                        System.currentTimeMillis() / 1000L, year, dialogId});
                d.setTransactionSuccessful();
                dataRevision.incrementAndGet();
                return true;
            } catch (Throwable e) { FileLog.e(e); return false; }
            finally { d.endTransaction(); }
        }
    }

    static String callReasonKey(TLRPC.PhoneCallDiscardReason reason) {
        if (reason instanceof TLRPC.TL_phoneCallDiscardReasonMissed) return "missed";
        if (reason instanceof TLRPC.TL_phoneCallDiscardReasonBusy) return "busy";
        if (reason instanceof TLRPC.TL_phoneCallDiscardReasonDisconnect) return "disconnect";
        if (reason instanceof TLRPC.TL_phoneCallDiscardReasonHangup) return "hangup";
        return reason != null ? "other" : "";
    }

    private static boolean isOwnOutgoingMessage(TLRPC.Message m, long selfId, boolean isSavedMessages) {
        if (isSavedMessages) return true;
        if (m.out) return true;
        return m.from_id != null && m.from_id.user_id == selfId;
    }

    /** Non-destructive v6→v7 facts backfill; never touches additive private/group aggregates. */
    private int backfillMissingFacts(DialogTarget dt, Watermark wm, int year, int minDate, int maxDate,
                                     int pageBudget, Calendar cal) {
        final MessagesController mc = MessagesController.getInstance(account);
        final TLRPC.InputPeer peer = mc.getInputPeer(dt.dialogId);
        if (peer == null || peer instanceof TLRPC.TL_inputPeerEmpty) return 0;
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        final boolean saved = dt.dialogId == selfId;
        int offset = wm.factsOffsetMid, anchorMax = Math.max(wm.maxMid, dt.topMessage);
        int scanMin = Integer.MAX_VALUE, added = 0, committedAdded = 0, pages = 0, chunkPages = 0;
        boolean ended = false, error = false;
        DayBucketStore acc = new DayBucketStore(); acc.factsOnly = true;
        YearHighlight unusedHighlight = new YearHighlight();
        while (!isSyncCancelled() && pages < pageBudget) {
            waitForFlood(); if (isSyncCancelled()) break;
            Object response = fetchPage(peer, offset, minDate, maxDate, true);
            if (response instanceof TLRPC.TL_error) {
                if (handleFlood((TLRPC.TL_error) response)) continue;
                error = true; break;
            }
            if (!(response instanceof TLRPC.messages_Messages)) { error = true; break; }
            pages++; chunkPages++;
            TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
            if (res.messages == null || res.messages.isEmpty()) { ended = true; break; }
            int pageMin = Integer.MAX_VALUE; boolean passedMinDate = false;
            for (TLRPC.Message m : res.messages) {
                if (m.id <= 0) continue;
                if (m.id < pageMin) pageMin = m.id;
                if (m.id > anchorMax) anchorMax = m.id;
                if (m.date > maxDate) continue;
                if (m.date < minDate) { passedMinDate = true; continue; }
                if (wm.factsOffsetMid > 0 && pages == 1 && m.id >= wm.factsOffsetMid) continue;
                if (m instanceof TLRPC.TL_messageEmpty) continue;
                if (!dt.isOwnChannel && !dt.isGroup && !saved
                    && acc.captureServiceCall(m, dt.dialogId, selfId, cal)) continue;
                if (m instanceof TLRPC.TL_messageService) continue;
                if (dt.isOwnChannel) { acc.captureChannelPost(m, dt.dialogId, cal); added++; }
                else if (isOwnOutgoingMessage(m, selfId, saved)) {
                    if (saved) acc.addSavedMessage(m, year, dt.dialogId, cal);
                    else acc.addOwnMessage(m, year, dt.dialogId, dt.isGroup, dt.title, null, mc, cal, unusedHighlight); added++;
                }
            }
            if (pageMin != Integer.MAX_VALUE && pageMin < scanMin) scanMin = pageMin;
            if (passedMinDate || res instanceof TLRPC.TL_messages_messages || pageMin == Integer.MAX_VALUE
                || pageMin <= 1 || pageMin == offset) { ended = true; break; }
            offset = pageMin;
            if (chunkPages >= CHECKPOINT_EVERY_PAGES) {
                if (!commitFactsMigration(acc, dt, wm, year, anchorMax, scanMin, offset, false)) return committedAdded;
                committedAdded = added;
                acc = new DayBucketStore(); acc.factsOnly = true; chunkPages = 0;
            }
        }
        final boolean done = ended && !error && !isSyncCancelled();
        if (pages > 0 && commitFactsMigration(acc, dt, wm, year, anchorMax, done ? 1 : scanMin, done ? 0 : offset, done)) {
            committedAdded = added;
        }
        return committedAdded;
    }

    private boolean commitFactsMigration(DayBucketStore acc, DialogTarget dt, Watermark original, int year,
                                         int anchorMax, int scanMin, int nextOffset, boolean done) {
        synchronized (dbLock) {
            if (!isSyncWriteAllowedLocked()) return false;
            SQLiteDatabase d = db(); d.beginTransactionNonExclusive();
            try {
                insertCompactFactsInTx(d, acc);
                int minMid = done ? 1 : scanMin != Integer.MAX_VALUE ? scanMin : Math.max(1, original.minMid);
                long now = System.currentTimeMillis() / 1000L;
                d.execSQL("UPDATE dialog_watermarks SET max_mid=MAX(max_mid,?),min_mid=?,facts_offset_mid=?,"
                    + "facts_version=?,backfill_done=MAX(backfill_done,?),last_sync_ts=? WHERE year=? AND dialog_id=?",
                    new Object[]{Math.max(1, anchorMax), Math.max(1, minMid), Math.max(0, nextOffset), done ? 2 : 1,
                        done ? 1 : 0, now, year, dt.dialogId});
                insertDialogIntervalInTx(d, year, dt.dialogId, Math.max(1, minMid), Math.max(1, anchorMax), done ? "complete" : "facts_v7");
                if (done && dt.isOwnChannel) {
                    rebuildOwnChannelYearInTx(d, year, dt, null, timeZoneIdForYear(year));
                    d.execSQL("INSERT OR REPLACE INTO sync_meta(k,v) VALUES(?,?)", new Object[]{"ch_reconcile_" + year + "_" + dt.dialogId, String.valueOf(now)});
                    d.execSQL("INSERT OR REPLACE INTO sync_meta(k,v) VALUES(?,?)", new Object[]{"ch_reconcile_state_" + year + "_" + dt.dialogId, "complete"});
                }
                d.setTransactionSuccessful(); dataRevision.incrementAndGet();
                return true;
            } catch (Throwable e) { FileLog.e(e); return false; }
            finally { d.endTransaction(); }
        }
    }

    /** Rolling 7-day counter reconcile plus genuine +24h/+7d snapshot windows. */
    private void reconcileOwnChannel(DialogTarget dt, int year, int minDate, int maxDate, Calendar cal) {
        final long nowSec = System.currentTimeMillis() / 1000L;
        final String metaKey = "ch_reconcile_" + year + "_" + dt.dialogId;
        String previous = getMeta(metaKey);
        long last = 0; try { last = Long.parseLong(previous); } catch (Throwable ignore) {}
        final ArrayList<Integer> due = new ArrayList<>();
        synchronized (dbLock) {
            if (!isSyncWriteAllowedLocked()) return;
            if (!dbFile.exists()) return;
            try (Cursor c = db().rawQuery("SELECT p.mid FROM channel_post_facts p WHERE p.dialog_id=? AND p.deleted=0 AND ("
                + "(p.ts_utc BETWEEN ? AND ? AND NOT EXISTS(SELECT 1 FROM channel_post_snapshots s WHERE s.dialog_id=p.dialog_id AND s.mid=p.mid AND s.bucket='24h')) OR "
                + "(p.ts_utc BETWEEN ? AND ? AND NOT EXISTS(SELECT 1 FROM channel_post_snapshots s WHERE s.dialog_id=p.dialog_id AND s.mid=p.mid AND s.bucket='7d'))"
                + ") ORDER BY p.ts_utc LIMIT 200", new String[]{String.valueOf(dt.dialogId),
                String.valueOf(nowSec - 8L * 86400L), String.valueOf(nowSec - 86_400L),
                String.valueOf(nowSec - 37L * 86400L), String.valueOf(nowSec - 7L * 86400L)})) {
                while (c.moveToNext()) due.add(c.getInt(0));
            } catch (Throwable ignore) {}
        }
        if (due.isEmpty() && nowSec - last < 6 * 3600L) return;
        MessagesController mc = MessagesController.getInstance(account);
        TLRPC.InputPeer peer = mc.getInputPeer(dt.dialogId);
        if (peer == null || peer instanceof TLRPC.TL_inputPeerEmpty) return;
        DayBucketStore acc = new DayBucketStore(); acc.factsOnly = true;
        ArrayList<Integer> deleted = new ArrayList<>();
        boolean reconcileComplete = true, tailFinished = false;
        int offset = 0;
        // At most 200 newest posts: enough for rolling-tail edits/reactions without unbounded RPC work.
        for (int page = 0; page < 2 && !isSyncCancelled(); page++) {
            waitForFlood(); Object response = fetchPage(peer, offset, minDate, maxDate, true);
            if (!(response instanceof TLRPC.messages_Messages)) { reconcileComplete = false; break; }
            TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
            if (res.messages == null || res.messages.isEmpty()) { tailFinished = true; break; }
            int pageMin = Integer.MAX_VALUE, oldestDate = Integer.MAX_VALUE;
            for (TLRPC.Message m : res.messages) {
                if (m.id <= 0) continue;
                pageMin = Math.min(pageMin, m.id); oldestDate = Math.min(oldestDate, m.date);
                if (m.date >= Math.max(minDate, (int) (nowSec - 8L * 86400L)) && m.date <= maxDate
                    && !(m instanceof TLRPC.TL_messageService) && !(m instanceof TLRPC.TL_messageEmpty)) acc.captureChannelPost(m, dt.dialogId, cal);
            }
            if (oldestDate < nowSec - 8L * 86400L || res instanceof TLRPC.TL_messages_messages
                || pageMin == Integer.MAX_VALUE || pageMin <= 1 || pageMin == offset) { tailFinished = true; break; }
            offset = pageMin;
        }
        if (!tailFinished) reconcileComplete = false;
        if (!due.isEmpty() && !isSyncCancelled()) {
            TLRPC.InputChannel inputChannel = mc.getInputChannel(peer);
            if (inputChannel != null) {
                for (int from = 0; from < due.size(); from += 100) {
                    waitForFlood(); TLRPC.TL_channels_getMessages req = new TLRPC.TL_channels_getMessages();
                    req.channel = inputChannel; req.id.addAll(due.subList(from, Math.min(due.size(), from + 100)));
                    Object response = sendSyncWithRetry(req, 20_000L, 1);
                    if (!(response instanceof TLRPC.messages_Messages)) { reconcileComplete = false; break; }
                    TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
                    HashSet<Integer> seen = new HashSet<>();
                    if (res.messages != null) for (TLRPC.Message m : res.messages) {
                        if (m == null || m.id <= 0) continue; seen.add(m.id);
                        if (m instanceof TLRPC.TL_messageEmpty) deleted.add(m.id);
                        else acc.captureChannelPost(m, dt.dialogId, cal);
                    }
                    for (Integer id : req.id) if (!seen.contains(id)) deleted.add(id);
                }
            } else reconcileComplete = false;
        }
        synchronized (dbLock) {
            if (!isSyncWriteAllowedLocked()) return;
            SQLiteDatabase d = db(); d.beginTransactionNonExclusive();
            try {
                insertCompactFactsInTx(d, acc);
                for (Integer mid : deleted) {
                    d.execSQL("UPDATE channel_post_facts SET deleted=1,updated_at=? WHERE dialog_id=? AND mid=?",
                        new Object[]{nowSec, dt.dialogId, mid});
                }
                rebuildOwnChannelYearInTx(d, year, dt, acc.channelPosts.keySet(), timeZoneIdForYear(year));
                d.execSQL("INSERT OR REPLACE INTO sync_meta(k,v) VALUES(?,?)", new Object[]{metaKey, String.valueOf(nowSec)});
                d.execSQL("INSERT OR REPLACE INTO sync_meta(k,v) VALUES(?,?)",
                    new Object[]{"ch_reconcile_state_" + year + "_" + dt.dialogId, reconcileComplete ? "complete" : "partial"});
                d.setTransactionSuccessful(); dataRevision.incrementAndGet();
            } catch (Throwable e) { FileLog.e(e); }
            finally { d.endTransaction(); }
        }
    }

    private static void rebuildOwnChannelYearInTx(SQLiteDatabase d, int year, DialogTarget dt, Set<String> onlyKeys, String zoneId) {
        int[] bounds = IosgramWrappedTimePolicy.yearBounds(year, zoneId, System.currentTimeMillis() / 1000L);
        final Calendar cal = Calendar.getInstance(IosgramWrappedTimePolicy.zone(zoneId));
        String from = dayKeyFromUnix(bounds[0], cal), to = dayKeyFromUnix(bounds[1], cal);
        HashMap<String, DayOwnChDelta> days = new HashMap<>();
        try (Cursor c = d.rawQuery("SELECT day_key,mid,ts_utc,views,forwards,reactions,chars,words,media,text FROM channel_post_facts "
            + "WHERE dialog_id=? AND deleted=0 AND day_key BETWEEN ? AND ? ORDER BY day_key,mid",
            new String[]{String.valueOf(dt.dialogId), from, to})) {
            while (c.moveToNext()) {
                String day = c.getString(0), key = day + "|" + dt.dialogId;
                DayOwnChDelta agg = days.get(key); if (agg == null) days.put(key, agg = new DayOwnChDelta(day, year, dt.dialogId, dt.title));
                agg.posts++; agg.views += Math.max(0, c.getInt(3)); agg.forwards += Math.max(0, c.getInt(4));
                agg.reactions += Math.max(0, c.getInt(5)); agg.chars += Math.max(0, c.getInt(6)); agg.words += Math.max(0, c.getInt(7));
                if (c.getInt(8) != 0) agg.media++;
                int views = Math.max(0, c.getInt(3)), reactions = Math.max(0, c.getInt(5));
                long score = views + reactions * 12L, best = agg.bestViews + agg.bestReacts * 12L;
                if (agg.bestId == 0 || score > best) {
                    agg.bestId = c.getInt(1); agg.bestDate = c.getInt(2); agg.bestViews = views; agg.bestReacts = reactions; agg.bestText = c.getString(9);
                }
            }
        }
        // ≤366 derived rows per channel-year; full local replacement avoids any partial-day double count.
        d.delete("daily_own_channels", "year=? AND dialog_id=?", new String[]{String.valueOf(year), String.valueOf(dt.dialogId)});
        for (DayOwnChDelta a : days.values()) {
            d.execSQL("INSERT OR REPLACE INTO daily_own_channels(day_key,year,dialog_id,title,post_count,views_sum,forwards_sum,reactions_sum,"
                + "media_cnt,chars,words,best_post_id,best_post_views,best_post_reactions,best_post_text,best_post_date) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                new Object[]{a.dayKey, year, dt.dialogId, dt.title, a.posts, a.views, a.forwards, a.reactions, a.media,
                    a.chars, a.words, a.bestId, a.bestViews, a.bestReacts, a.bestText != null ? a.bestText : "", a.bestDate});
        }
    }

    private static void insertDialogIntervalInTx(SQLiteDatabase d, int year, long dialogId, int minMid, int maxMid, String state) {
        d.execSQL("INSERT OR REPLACE INTO dialog_intervals(year,dialog_id,min_mid,max_mid,state,resume_after,updated_at) VALUES(?,?,?,?,?,0,?)",
            new Object[]{year, dialogId, minMid, maxMid, state, System.currentTimeMillis() / 1000L});
    }

    private Object fetchPage(TLRPC.InputPeer peer, int offsetId, int minDate, int maxDate, boolean useHistory) {
        if (useHistory) {
            final TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
            req.peer = peer;
            req.offset_id = offsetId;
            req.offset_date = offsetId == 0 ? (maxDate + 1) : 0;
            req.limit = 100;
            return sendSyncWithRetry(req, 24_000L, 2);
        }
        final TLRPC.TL_messages_search req = new TLRPC.TL_messages_search();
        req.peer = peer;
        req.q = "";
        req.from_id = new TLRPC.TL_inputPeerSelf();
        req.flags |= TLObject.FLAG_0;
        req.saved_reaction = null; // CRITICAL: default is non-null ArrayList which sets FLAG_3!
        req.filter = new TLRPC.TL_inputMessagesFilterEmpty();
        req.min_date = Math.max(0, minDate - 1); // guard against strict > min_date on some DCs
        req.max_date = maxDate + 1;
        req.offset_id = offsetId;
        req.limit = 100;
        return sendSyncWithRetry(req, 24_000L, 2);
    }

    /**
     * Exact within-year total message count (2 lightweight limit=1 getHistory RPCs using offset_id_offset)
     * in top-12 fully-backfilled private chats for honest 50/50 compatibility reciprocity.
     * Avoids TL_messages_search(q="", Empty) whose mm.count returns the all-time history count on Telegram DCs.
     */
    private void refreshTopPeerBalances(int year, int minDate, int maxDate) {
        final List<long[]> topPrivate = new ArrayList<>(); // [dialogId, mySentCount]
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        final long nowSec = System.currentTimeMillis() / 1000L;
        synchronized (dbLock) {
            if (!isSyncWriteAllowedLocked()) return;
            if (!dbFile.exists()) return;
            try (Cursor c = db().rawQuery(
                "SELECT dp.dialog_id, COALESCE(pb.updated_ts, 0), SUM(dp.msg_count), COALESCE(pb.total_in_dialog, 0), "
                    + "COALESCE(dw.backfill_done, 0) "
                    + "FROM daily_peers dp "
                    + "LEFT JOIN peer_balance pb ON pb.year = ? AND pb.dialog_id = dp.dialog_id "
                    + "LEFT JOIN dialog_watermarks dw ON dw.year = ? AND dw.dialog_id = dp.dialog_id "
                    + "WHERE dp.year = ? AND dp.is_group = 0 AND dp.dialog_id != ? "
                    + "GROUP BY dp.dialog_id ORDER BY SUM(dp.msg_count) DESC LIMIT 12",
                new String[]{String.valueOf(year), String.valueOf(year), String.valueOf(year), String.valueOf(selfId)})) {
                while (c.moveToNext()) {
                    final long did = c.getLong(0);
                    final long upd = c.getLong(1);
                    final int myCnt = c.getInt(2);
                    final int cachedTotal = c.getInt(3);
                    final boolean done = c.getInt(4) != 0;
                    if (!done) continue; // never show bogus partial % before dialog backfill finishes
                    if (nowSec - upd >= BALANCE_TTL_SEC || cachedTotal <= 0 || myCnt > cachedTotal) {
                        topPrivate.add(new long[]{did, myCnt});
                    }
                }
            } catch (Throwable ignore) {}
        }
        final MessagesController mc = MessagesController.getInstance(account);
        for (long[] entry : topPrivate) {
            if (isSyncCancelled()) break;
            final long did = entry[0];
            final int myCnt = (int) entry[1];
            final TLRPC.InputPeer peer = mc.getInputPeer(did);
            if (peer == null || peer instanceof TLRPC.TL_inputPeerEmpty) continue;
            waitForFlood();
            if (isSyncCancelled()) break;
            // Count messages strictly newer than minDate via getHistory(offset_date=minDate, limit=1)
            final TLRPC.TL_messages_getHistory rStart = new TLRPC.TL_messages_getHistory();
            rStart.peer = peer;
            rStart.offset_date = Math.max(1, minDate);
            rStart.limit = 1;
            final Object respStart = sendSyncWithRetry(rStart, 15_000L, 1);
            if (respStart instanceof TLRPC.TL_error) {
                handleFlood((TLRPC.TL_error) respStart);
                continue;
            }
            if (!(respStart instanceof TLRPC.messages_Messages)) continue;
            final TLRPC.messages_Messages msStart = (TLRPC.messages_Messages) respStart;
            final int newerThanStart;
            if (msStart instanceof TLRPC.TL_messages_messagesSlice) {
                newerThanStart = (msStart.messages != null && !msStart.messages.isEmpty())
                    ? msStart.offset_id_offset
                    : msStart.count;
            } else {
                newerThanStart = msStart.messages != null ? msStart.messages.size() : 0;
            }
            int newerThanEnd = 0;
            if (maxDate < (int) (System.currentTimeMillis() / 1000L) - 60) {
                waitForFlood();
                if (isSyncCancelled()) break;
                final TLRPC.TL_messages_getHistory rEnd = new TLRPC.TL_messages_getHistory();
                rEnd.peer = peer;
                rEnd.offset_date = maxDate + 1;
                rEnd.limit = 1;
                final Object respEnd = sendSyncWithRetry(rEnd, 15_000L, 1);
                if (respEnd instanceof TLRPC.TL_error) {
                    handleFlood((TLRPC.TL_error) respEnd);
                    continue;
                }
                if (respEnd instanceof TLRPC.messages_Messages) {
                    final TLRPC.messages_Messages msEnd = (TLRPC.messages_Messages) respEnd;
                    if (msEnd instanceof TLRPC.TL_messages_messagesSlice && msEnd.messages != null && !msEnd.messages.isEmpty()) {
                        newerThanEnd = Math.max(0, msEnd.offset_id_offset);
                    }
                }
            }
            final int tot = Math.max(0, newerThanStart - newerThanEnd);
            if (tot >= myCnt && tot > 0) {
                synchronized (dbLock) {
                if (!isSyncWriteAllowedLocked()) return;
                    try {
                        final ContentValues cv = new ContentValues(4);
                        cv.put("year", year);
                        cv.put("dialog_id", did);
                        cv.put("total_in_dialog", tot);
                        cv.put("updated_ts", nowSec);
                        db().insertWithOnConflict("peer_balance", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                    } catch (Throwable ignore) {}
                }
            }
        }
    }

    private static final class LocalReactionFact {
        long dialogId;
        int mid, date;
        long channelId;
        String title;
        boolean selected;
    }

    /**
     * Deterministic, resumable local-only chosen-reaction walk. No date-only watermark is ever
     * advanced past an unread tail: (date,mid,uid) facts and the cursor commit in one transaction.
     */
    private void scanLocalForeignReactions(int year, int minDate, int maxDate) {
        final SyncPermit permit = currentSyncPermit();
        if (permit == null || !reactionScanPermit.compareAndSet(null, permit)) return;
        final long nowMs = System.currentTimeMillis();
        IosgramWrappedSyncPolicy.ReactionCursor cursor = IosgramWrappedSyncPolicy.ReactionCursor.start(minDate);
        long lastFullScanMs = 0L;
        synchronized (dbLock) {
            if (!isSyncWriteAllowedLocked()) { reactionScanPermit.compareAndSet(permit, null); return; }
            try (Cursor c = db().rawQuery("SELECT cursor,last_full_scan_ms FROM reaction_scan_cursors WHERE year=?",
                new String[]{String.valueOf(year)})) {
                if (c.moveToFirst()) {
                    cursor = IosgramWrappedSyncPolicy.ReactionCursor.parse(c.getString(0), minDate);
                    lastFullScanMs = c.getLong(1);
                }
            } catch (Throwable e) { FileLog.e(e); }
        }
        if (!IosgramWrappedSyncPolicy.reactionCycleDue(cursor.complete, lastFullScanMs, nowMs, year, currentAccountYear())) {
            reactionScanPermit.compareAndSet(permit, null);
            return;
        }
        if (cursor.complete) cursor = IosgramWrappedSyncPolicy.ReactionCursor.start(minDate);
        final IosgramWrappedSyncPolicy.ReactionCursor initial = cursor;
        final int generation = ACCOUNT_GENERATIONS.get(account);
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        final MessagesController mc = MessagesController.getInstance(account);
        if (!isSyncActive()) { reactionScanPermit.compareAndSet(permit, null); return; }
        final Calendar cal = calendarForYear(year);
        final CountDownLatch latch = new CountDownLatch(1);
        storage.getStorageQueue().postRunnable(() -> {
            final SyncPermit previousPermit = syncPermit.get();
            syncPermit.set(permit);
            IosgramWrappedSyncPolicy.ReactionCursor current = initial;
            try {
                final long deadlineMs = System.currentTimeMillis() + 2500L;
                for (int page = 0; page < 8 && !isSyncCancelled()
                        && generation == ACCOUNT_GENERATIONS.get(account); page++) {
                    final ArrayList<LocalReactionFact> rows = new ArrayList<>(1000);
                    SQLiteCursor c = null;
                    try {
                        c = storage.getDatabase().queryFinalized(String.format(Locale.US,
                            "SELECT uid, date, data, mid FROM messages_v2 WHERE uid < 0 AND mid > 0 "
                                + "AND date >= %d AND date <= %d AND (date > %d OR (date = %d "
                                + "AND (mid > %d OR (mid = %d AND uid > %d)))) "
                                + "ORDER BY date ASC, mid ASC, uid ASC LIMIT 1000",
                            minDate, maxDate, current.date, current.date, current.mid, current.mid, current.uid));
                        while (c.next()) {
                            final long uid = c.longValue(0);
                            final int dt = c.intValue(1);
                            final int mid = c.intValue(3);
                            final TLRPC.Chat ch = mc.getChat(-uid);
                            // Advance across non-channel/own-channel rows too; they can never become facts here.
                            current = current.advance(dt, mid, uid, false);
                            if (ch == null || !ChatObject.isChannelAndNotMegaGroup(ch) || isOwnChannel(ch)) continue;
                            final NativeByteBuffer buf = c.byteBufferValue(2);
                            if (buf == null) continue;
                            TLRPC.Message msg = null;
                            try {
                                msg = TLRPC.Message.TLdeserialize(buf, buf.readInt32(false), false);
                            } catch (Throwable parseError) {
                                FileLog.e(parseError);
                            } finally {
                                buf.reuse();
                            }
                            if (msg == null || msg instanceof TLRPC.TL_messageEmpty
                                || msg instanceof TLRPC.TL_messageService || msg.id <= 0) continue;
                            final LocalReactionFact fact = new LocalReactionFact();
                            fact.dialogId = uid; fact.mid = msg.id; fact.date = dt;
                            fact.channelId = ch.id; fact.title = ch.title;
                            fact.selected = hasChosenReaction(msg);
                            rows.add(fact);
                        }
                    } finally {
                        if (c != null) c.dispose();
                    }
                    final boolean complete = rows.size() < 1000 && isLocalReactionRangeExhausted(
                        storage, minDate, maxDate, current);
                    if (complete) current = new IosgramWrappedSyncPolicy.ReactionCursor(
                        current.date, current.mid, current.uid, true);
                    if (generation != ACCOUNT_GENERATIONS.get(account) || isSyncCancelled()) break;
                    if (!commitLocalReactionPage(year, rows, current, complete ? System.currentTimeMillis() : 0L)) break;
                    if (complete || System.currentTimeMillis() >= deadlineMs) break;
                }
            } catch (Throwable e) {
                FileLog.e(e); // current remains at the last committed key; next pass resumes there
            } finally {
                reactionScanPermit.compareAndSet(permit, null);
                if (previousPermit == null) syncPermit.remove(); else syncPermit.set(previousPermit);
                latch.countDown();
            }
        });
        try { latch.await(8, TimeUnit.SECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private static boolean isLocalReactionRangeExhausted(MessagesStorage storage, int minDate, int maxDate,
                                                          IosgramWrappedSyncPolicy.ReactionCursor cursor)
            throws org.telegram.SQLite.SQLiteException {
        SQLiteCursor c = null;
        try {
            c = storage.getDatabase().queryFinalized(String.format(Locale.US,
                "SELECT 1 FROM messages_v2 WHERE uid < 0 AND mid > 0 AND date >= %d AND date <= %d "
                    + "AND (date > %d OR (date = %d AND (mid > %d OR (mid = %d AND uid > %d)))) LIMIT 1",
                minDate, maxDate, cursor.date, cursor.date, cursor.mid, cursor.mid, cursor.uid));
            return !c.next();
        } finally {
            if (c != null) c.dispose();
        }
    }

    private boolean commitLocalReactionPage(int year, List<LocalReactionFact> rows,
                                            IosgramWrappedSyncPolicy.ReactionCursor cursor, long fullScanMs) {
        synchronized (dbLock) {
            if (!isSyncWriteAllowedLocked()) return false;
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                final long now = System.currentTimeMillis();
                final Calendar yearCal = calendarForYear(year);
                for (LocalReactionFact row : rows) {
                    if (row.selected) {
                        final String day = dayKeyFromUnix(row.date, yearCal);
                        final int offset = yearCal.getTimeZone().getOffset(row.date * 1000L) / 60_000;
                        d.execSQL("INSERT OR IGNORE INTO local_reaction_facts"
                                + "(dialog_id,mid,channel_id,ts_utc,day_key,year,tz_offset_min,selected,updated_at) "
                                + "VALUES(?,?,?,?,?,?,?,1,?)",
                            new Object[]{row.dialogId, row.mid, row.channelId, row.date, day, year, offset, now});
                        d.execSQL("UPDATE local_reaction_facts SET channel_id=?,ts_utc=?,day_key=?,year=?,"
                                + "tz_offset_min=?,selected=1,updated_at=? WHERE dialog_id=? AND mid=?",
                            new Object[]{row.channelId, row.date, day, year, offset, now, row.dialogId, row.mid});
                    } else {
                        d.execSQL("UPDATE local_reaction_facts SET selected=0,updated_at=? "
                                + "WHERE dialog_id=? AND mid=? AND selected=1",
                            new Object[]{now, row.dialogId, row.mid});
                    }
                }
                if (fullScanMs > 0L) rebuildLocalReactionAggregatesInTx(d, year);
                d.execSQL("INSERT OR REPLACE INTO reaction_scan_cursors(year,cursor,last_full_scan_ms,updated_at) "
                        + "VALUES(?,?,COALESCE((SELECT last_full_scan_ms FROM reaction_scan_cursors WHERE year=?),0),?)",
                    new Object[]{year, cursor.encode(), year, now});
                if (fullScanMs > 0L) {
                    d.execSQL("UPDATE reaction_scan_cursors SET last_full_scan_ms=? WHERE year=?",
                        new Object[]{fullScanMs, year});
                }
                d.setTransactionSuccessful();
                dataRevision.incrementAndGet();
                return true;
            } catch (Throwable e) {
                FileLog.e(e);
                return false;
            } finally {
                d.endTransaction();
            }
        }
    }

    private static void rebuildLocalReactionAggregatesInTx(SQLiteDatabase d, int year) {
        final String start = String.format(Locale.US, "%04d-01-01", year);
        final String end = String.format(Locale.US, "%04d-12-31", year);
        // Legacy unordered-scan counts are replaced only after a complete v2 walk; forwards/comments survive.
        d.execSQL("UPDATE daily_fav_channels SET reaction_cnt=0 WHERE day_key>=? AND day_key<=?",
            new Object[]{start, end});
        try (Cursor c = d.rawQuery("SELECT channel_id,day_key,COUNT(*) FROM local_reaction_facts "
            + "WHERE year=? AND selected=1 GROUP BY channel_id,day_key", new String[]{String.valueOf(year)})) {
            while (c.moveToNext()) {
                final long channelId = c.getLong(0);
                final String day = c.getString(1);
                final int count = c.getInt(2);
                d.execSQL("INSERT OR IGNORE INTO daily_fav_channels(day_key,year,channel_id,title,fwd_cnt,comment_cnt,reaction_cnt) "
                    + "VALUES(?,?,?,'',0,0,0)", new Object[]{day, year, channelId});
                d.execSQL("UPDATE daily_fav_channels SET reaction_cnt=? WHERE day_key=? AND channel_id=?",
                    new Object[]{count, day, channelId});
            }
        }
    }

    // ---- Network helpers ----------------------------------------------------------------------

    private Object sendSync(TLObject req, long timeoutMs) {
        final SyncPermit permit = currentSyncPermit();
        if (permit != null && !isSyncActive()) return null;
        final int generation = ACCOUNT_GENERATIONS.get(account);
        networkGeneration.set(generation);
        final Object[] box = new Object[1];
        final CountDownLatch latch = new CountDownLatch(1);
        final ConnectionsManager cm = ConnectionsManager.getInstance(account);
        final int reqId = cm.sendRequest(req, (res, err) -> {
            box[0] = err != null ? err : res;
            latch.countDown();
        });
        try {
            if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                cm.cancelRequest(reqId, true);
                return null;
            }
        } catch (InterruptedException e) {
            cm.cancelRequest(reqId, true);
            return null;
        }
        if (generation != ACCOUNT_GENERATIONS.get(account)) return null;
        return permit == null || isSyncActive() ? box[0] : null;
    }

    private Object sendSyncWithRetry(TLObject req, long timeoutMs, int maxRetries) {
        for (int attempt = 0; attempt <= maxRetries && !isSyncCancelled(); attempt++) {
            final Object resp = sendSync(req, timeoutMs);
            if (resp != null) return resp;
            if (attempt < maxRetries && !sleepInterruptible(1400L * (attempt + 1))) {
                return null;
            }
        }
        return null;
    }

    private void restorePersistentFloodDeadline(int year) {
        final String raw = getMeta(META_FLOOD_RESUME_MS);
        if (TextUtils.isEmpty(raw)) return;
        try {
            final long saved = Long.parseLong(raw);
            final long now = System.currentTimeMillis();
            if (saved <= now) {
                synchronized (floodLock) {
                    final long current = floodUntilMs.get();
                    if (!IosgramWrappedSyncPolicy.canClearRestoredFloodDeadline(saved, current, now)) return;
                    floodUntilMs.set(0L);
                    clearFloodMeta();
                }
                return;
            }
            floodUntilMs.updateAndGet(cur -> Math.max(cur, saved));
            final int seconds = (int) Math.min(Integer.MAX_VALUE, (saved - now + 999L) / 1000L);
            emitProgress(new SyncState(true, false, year, lastState.dialogsDone, lastState.dialogsTotal,
                lastState.messagesAdded, "", seconds, getLastSyncTs()));
        } catch (Throwable e) { FileLog.e(e); }
    }

    private boolean recordFloodDeadline(TLRPC.TL_error err) {
        if (err == null || err.text == null) return false;
        int sec = 0;
        if (err.text.startsWith("FLOOD_WAIT_")) {
            try { sec = Math.max(1, Integer.parseInt(err.text.substring("FLOOD_WAIT_".length()))); } catch (Exception e) { sec = 5; }
        } else if (err.text.startsWith("FLOOD_PREMIUM_WAIT_")) {
            try { sec = Math.max(1, Integer.parseInt(err.text.substring("FLOOD_PREMIUM_WAIT_".length()))); } catch (Exception e) { sec = 5; }
        }
        if (sec <= 0) return false;
        final Integer requestGeneration = networkGeneration.get();
        if (requestGeneration == null || requestGeneration != ACCOUNT_GENERATIONS.get(account)) return false;
        synchronized (floodLock) {
            if (requestGeneration != ACCOUNT_GENERATIONS.get(account)) return false;
            final long now = System.currentTimeMillis();
            final long cur = floodUntilMs.get();
            final long until = IosgramWrappedSyncPolicy.floodDeadlineMs(now, cur, sec);
            if (until > cur) {
                floodUntilMs.set(until);
                setMetaForGeneration(META_FLOOD_RESUME_MS, String.valueOf(until), requestGeneration);
            }
        }
        return true;
    }

    private boolean handleFlood(TLRPC.TL_error err) {
        if (!recordFloodDeadline(err)) return false;
        waitForFlood();
        return !isSyncCancelled() && currentSyncPermit() != null && !currentSyncPermit().floodYielded;
    }

    private boolean handleDuetFlood(TLRPC.TL_error err, int epoch, int generation) {
        return recordFloodDeadline(err) && waitForDuetFlood(epoch, generation);
    }

    private void waitForFlood() {
        while (!isSyncCancelled()) {
            final long deadline = floodUntilMs.get();
            if (deadline == 0L) return;
            final long rem = deadline - System.currentTimeMillis();
            if (rem <= 0L) {
                synchronized (floodLock) {
                    if (!IosgramWrappedSyncPolicy.canClearFloodDeadline(deadline, floodUntilMs.get(),
                        System.currentTimeMillis())) continue;
                    floodUntilMs.set(0L);
                    clearFloodMeta();
                    return;
                }
            }
            if (IosgramWrappedSyncPolicy.shouldYieldForFlood(rem)) {
                currentSyncPermit().floodYielded = true;
                requestSyncCancellation(); // cooperative end of this year-sync pass only
                return;
            }
            sleepInterruptible(Math.min(rem, 500L));
        }
    }

    private boolean waitForDuetFlood(int epoch, int generation) {
        while (isDuetActive(epoch, generation)) {
            final long deadline = floodUntilMs.get();
            if (deadline == 0L) return true;
            final long rem = deadline - System.currentTimeMillis();
            if (rem <= 0L) {
                synchronized (floodLock) {
                    if (!IosgramWrappedSyncPolicy.canClearFloodDeadline(deadline, floodUntilMs.get(),
                        System.currentTimeMillis())) continue;
                    floodUntilMs.set(0L);
                    setMetaForGeneration(META_FLOOD_RESUME_MS, "0", generation);
                    return isDuetActive(epoch, generation);
                }
            }
            // A Duet has no year coordinator to resume it; abort honestly and keep the persisted account deadline.
            if (IosgramWrappedSyncPolicy.shouldYieldForFlood(rem)) return false;
            final long slice = Math.min(rem, 300L);
            try { Thread.sleep(slice); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return false; }
        }
        return false;
    }

    private Object fetchDuetPage(TLRPC.InputPeer peer, int offsetId, int maxDate,
                                 int epoch, int generation) {
        final TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
        req.peer = peer; req.offset_id = offsetId;
        req.offset_date = offsetId == 0 ? (maxDate + 1) : 0;
        req.limit = 100; // getHistory has no date fields: bound the first page with offset_date and post-filter below.
        for (int attempt = 0; attempt <= 2 && isDuetActive(epoch, generation); attempt++) {
            final Object response = sendSync(req, 24_000L);
            if (!isDuetActive(epoch, generation)) return null;
            if (response != null) return response;
            try { Thread.sleep(1400L * (attempt + 1)); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return null; }
        }
        return null;
    }

    private void clearFloodMeta() {
        final SyncPermit permit = currentSyncPermit();
        if (permit != null) {
            if (isPermitCurrent(permit)) setMetaForGeneration(META_FLOOD_RESUME_MS, "0", permit.generation);
            return;
        }
        final Integer generation = networkGeneration.get();
        if (generation != null) setMetaForGeneration(META_FLOOD_RESUME_MS, "0", generation);
    }

    private boolean scheduleFloodResume(int year, boolean fullBackfill, boolean softAuto, int secondaryYear,
                                        boolean authoritativeFacts, int generation, int expectedEpoch) {
        if (!IosgramWrappedSyncPolicy.canScheduleResume(generation, ACCOUNT_GENERATIONS.get(account),
            expectedEpoch, floodScheduleEpoch.get())) return false;
        // Re-arm in bounded chunks for multi-day waits; the persisted absolute deadline is never shortened.
        // Every coordinator owns a distinct expectedEpoch, so superseded runnables cannot block a newer resume.
        final long delay = Math.min(6L * 3_600_000L,
            Math.max(1000L, floodUntilMs.get() - System.currentTimeMillis() + 250L));
        Utilities.globalQueue.postRunnable(() -> {
            if (!IosgramWrappedSyncPolicy.canScheduleResume(generation, ACCOUNT_GENERATIONS.get(account),
                expectedEpoch, floodScheduleEpoch.get())) return;
            if (!UserConfig.getInstance(account).isClientActivated()) return;
            if (softAuto) maybeRunAutoDailySync();
            else startSyncInternal(year, fullBackfill, false, secondaryYear, authoritativeFacts);
        }, delay);
        return true;
    }

    private boolean sleepInterruptible(long ms) {
        long rem = ms;
        while (rem > 0L && !isSyncCancelled()) {
            try {
                Thread.sleep(Math.min(rem, 400L));
            } catch (InterruptedException e) {
                return false;
            }
            rem -= 400L;
        }
        return !isSyncCancelled();
    }

    // ---- Forward-only observed channel activity ----------------------------------------------

    private static final String META_ACTIVITY_INTRODUCED = "activity_collector_introduced_ms";
    private static final int MAX_ACTIVITY_BATCH = 64;
    private static final int MAX_ACTIVITY_ROWS_READ = 200_000;

    public static void recordActivityEventsAsync(final int account,
                                                  final List<IosgramWrappedActivityPolicy.Event> events) {
        if (events == null || events.isEmpty() || account < 0 || account >= ACCOUNT_GENERATIONS.length()
            || !isAutoDailySyncEnabled() || !UserConfig.getInstance(account).isClientActivated()) return;
        final ArrayList<IosgramWrappedActivityPolicy.Event> copy = new ArrayList<>(
            events.subList(0, Math.min(events.size(), MAX_ACTIVITY_BATCH)));
        final int generation = ACCOUNT_GENERATIONS.get(account);
        Utilities.globalQueue.postRunnable(() -> {
            if (generation != ACCOUNT_GENERATIONS.get(account) || !isAutoDailySyncEnabled()
                || !UserConfig.getInstance(account).isClientActivated()) return;
            try { getInstance(account).commitActivityEvents(copy, generation); }
            catch (Throwable e) { FileLog.e("Wrapped activity: " + e.getClass().getSimpleName()); }
        });
    }

    private boolean commitActivityEvents(List<IosgramWrappedActivityPolicy.Event> events, int generation) {
        synchronized (dbLock) {
            if (generation != ACCOUNT_GENERATIONS.get(account) || !isAutoDailySyncEnabled()) return false;
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                long introducedAt = 0L;
                try { introducedAt = Long.parseLong(metaInDb(d, META_ACTIVITY_INTRODUCED)); }
                catch (Throwable ignore) {}
                if (introducedAt <= 0L) {
                    introducedAt = System.currentTimeMillis();
                    for (IosgramWrappedActivityPolicy.Event event : events) {
                        if (event != null && event.observedAtSec > 0L) {
                            introducedAt = Math.min(introducedAt, event.observedAtSec * 1000L);
                        }
                    }
                    putMetaInDb(d, META_ACTIVITY_INTRODUCED, String.valueOf(introducedAt));
                }
                int inserted = 0;
                for (IosgramWrappedActivityPolicy.Event event : events) {
                    if (event == null || event.channelId <= 0L || event.observedAtSec <= 0L
                        || event.observedAtSec * 1000L < introducedAt
                        || !IosgramWrappedActivityPolicy.SOURCE_CHAT_FOREGROUND.equals(event.source)) continue;
                    final long dedupeSec = IosgramWrappedActivityPolicy.dedupeWindowSeconds(event.eventType);
                    final int postId = "post_impression".equals(event.eventType) ? event.postId : 0;
                    if (dedupeSec <= 0L || ("post_impression".equals(event.eventType) && postId <= 0)) continue;
                    try (Cursor c = d.rawQuery("SELECT 1 FROM activity_events WHERE event_type=? AND channel_id=? "
                        + "AND post_id=? AND observed_at>=? AND observed_at<=? LIMIT 1", new String[]{event.eventType,
                        String.valueOf(event.channelId), String.valueOf(postId),
                        String.valueOf(Math.max(0L, event.observedAtSec - dedupeSec)),
                        String.valueOf(event.observedAtSec + dedupeSec)})) {
                        if (c.moveToFirst()) continue;
                    }
                    d.execSQL("INSERT INTO activity_events(event_type,channel_id,post_id,observed_at,source,collector_introduced_at) "
                        + "VALUES(?,?,?,?,?,?)", new Object[]{event.eventType, event.channelId, postId,
                        event.observedAtSec, event.source, introducedAt});
                    inserted++;
                }
                if ((System.currentTimeMillis() / 1000L & 63L) == 0L) {
                    d.execSQL("DELETE FROM activity_events WHERE observed_at<?",
                        new Object[]{System.currentTimeMillis() / 1000L - 400L * 86_400L});
                }
                d.setTransactionSuccessful();
                if (inserted > 0) dataRevision.incrementAndGet();
                return true;
            } catch (Throwable e) { FileLog.e(e); return false; }
            finally { d.endTransaction(); }
        }
    }

    /** Caller holds dbLock. Historical post dates are never consulted; only observation timestamps are aggregated. */
    private ActivityCoverage loadActivityCoverageLocked(int year) {
        final ActivityCoverage out = new ActivityCoverage();
        if (!dbFile.exists()) return out;
        final SQLiteDatabase d = db();
        try { out.collectorIntroducedAtMs = Long.parseLong(metaInDb(d, META_ACTIVITY_INTRODUCED)); }
        catch (Throwable ignore) {}
        if (out.collectorIntroducedAtMs <= 0L) return out;
        final int[] bounds = year > 0 ? yearUnixBounds(year)
            : new int[]{1, (int) (System.currentTimeMillis() / 1000L)};
        final Calendar cal = calendarForYear(year > 0 ? year : currentAccountYear());
        final HashSet<String> days = new HashSet<>();
        final HashMap<Long, ObservedChannelAgg> byChannel = new HashMap<>();
        final HashMap<Long, HashSet<String>> channelDays = new HashMap<>();
        try (Cursor c = d.rawQuery("SELECT event_type,channel_id,observed_at FROM activity_events "
            + "WHERE observed_at>=? AND observed_at<=? AND observed_at*1000>=collector_introduced_at "
            + "AND observed_at*1000>=? ORDER BY observed_at ASC LIMIT ?",
            new String[]{String.valueOf(bounds[0]), String.valueOf(bounds[1]),
                String.valueOf(out.collectorIntroducedAtMs), String.valueOf(MAX_ACTIVITY_ROWS_READ + 1)})) {
            while (c.moveToNext()) {
                if (out.channelOpens + out.postImpressions >= MAX_ACTIVITY_ROWS_READ) {
                    out.truncated = true;
                    break;
                }
                final String type = c.getString(0);
                final long channelId = c.getLong(1);
                final long observedAt = c.getLong(2);
                final String day = dayKeyFromUnix(observedAt, cal);
                days.add(day);
                ObservedChannelAgg agg = byChannel.get(channelId);
                if (agg == null) { agg = new ObservedChannelAgg(); agg.channelId = channelId; byChannel.put(channelId, agg); }
                HashSet<String> ownDays = channelDays.get(channelId);
                if (ownDays == null) { ownDays = new HashSet<>(); channelDays.put(channelId, ownDays); }
                ownDays.add(day);
                if ("channel_open".equals(type)) { out.channelOpens++; agg.opens++; }
                else if ("post_impression".equals(type)) { out.postImpressions++; agg.impressions++; }
                else continue;
            }
        } catch (Throwable e) { FileLog.e(e); out.truncated = true; }
        out.observedDays = days.size();
        final ArrayList<ObservedChannelAgg> sorted = new ArrayList<>(byChannel.values());
        for (ObservedChannelAgg agg : sorted) {
            final HashSet<String> ownDays = channelDays.get(agg.channelId);
            agg.observedDays = ownDays != null ? ownDays.size() : 0;
        }
        Collections.sort(sorted, (a, b) -> {
            // Rank by the exact visible event total shown in AtlasData; never hide an unexplained weighting.
            final long left = a.opens + a.impressions;
            final long right = b.opens + b.impressions;
            final int bySignal = Long.compare(right, left);
            return bySignal != 0 ? bySignal : Long.compare(a.channelId, b.channelId);
        });
        final MessagesController mc = MessagesController.getInstance(account);
        for (int i = 0; i < Math.min(10, sorted.size()); i++) {
            final ObservedChannelAgg agg = sorted.get(i);
            final TLRPC.Chat chat = mc.getChat(agg.channelId);
            agg.title = chat != null && chat.title != null ? chat.title : "";
            out.channels.add(agg);
        }
        return out;
    }

    // ---- Stage 2: opt-in transient two-sided DM evidence & cached manifests -------------------

    public static final String KEY_DUET_OPT_IN = "wrapped_duet_two_sided_opt_in_v1";
    private static final String KEY_DUET_EXCLUDED = "wrapped_duet_excluded_peers_v1";
    private static final long DUET_CACHE_TTL_MS = 12L * 3600L * 1000L;
    private static final int DUET_MAX_PAGES = 2000;
    private static final int DUET_RESERVOIR_PER_SIDE_DAY = 48;

    private final AtomicBoolean duetRunning = new AtomicBoolean(false);

    public static final class SharedCodeRecord {
        public final int year;
        public final long dialogId;
        public final String peerName;
        public final IosgramWrappedSharedCode.Result result;
        public final boolean semanticSampled;
        public final int scannedMessages;
        public final int sampledMessages;
        public final long updatedAtMs;
        SharedCodeRecord(int year, long dialogId, String peerName, IosgramWrappedSharedCode.Result result,
                         boolean semanticSampled, int scannedMessages, int sampledMessages, long updatedAtMs) {
            this.year = year; this.dialogId = dialogId; this.peerName = peerName; this.result = result;
            this.semanticSampled = semanticSampled; this.scannedMessages = scannedMessages;
            this.sampledMessages = sampledMessages; this.updatedAtMs = updatedAtMs;
        }
    }

    public interface SharedCodeCallback {
        void onSharedCode(SharedCodeRecord record, String error);
    }

    public boolean isDuetOptedIn() {
        return IosgramConfig.prefs().getBoolean(KEY_DUET_OPT_IN + "_" + account, false);
    }

    public void setDuetOptedIn(boolean enabled) {
        if (!enabled) cancelDuet();
        IosgramConfig.prefs().edit().putBoolean(KEY_DUET_OPT_IN + "_" + account, enabled).apply();
        if (!enabled) {
            dataRevision.incrementAndGet();
            cachedYearRev = -1;
            synchronized (dbLock) {
                if (dbFile.exists()) {
                    try { db().delete("pair_results", null, null); } catch (Throwable ignore) {}
                    try { db().delete("pair_watermarks", null, null); } catch (Throwable ignore) {}
                }
            }
        }
    }

    public Set<Long> duetExcludedPeers() {
        Set<Long> out = new HashSet<>();
        String raw = IosgramConfig.prefs().getString(KEY_DUET_EXCLUDED + "_" + account, "");
        if (!TextUtils.isEmpty(raw)) {
            for (String part : raw.split(",")) {
                try { out.add(Long.parseLong(part.trim())); } catch (Throwable ignore) {}
            }
        }
        return out;
    }

    public void setDuetPeerExcluded(long dialogId, boolean excluded) {
        if (excluded) cancelDuet();
        Set<Long> ids = duetExcludedPeers();
        if (excluded) ids.add(dialogId); else ids.remove(dialogId);
        StringBuilder b = new StringBuilder();
        for (Long id : ids) { if (b.length() > 0) b.append(','); b.append(id); }
        IosgramConfig.prefs().edit().putString(KEY_DUET_EXCLUDED + "_" + account, b.toString()).apply();
        if (excluded) {
            synchronized (dbLock) {
                if (dbFile.exists()) {
                    try {
                        String[] arg = {String.valueOf(dialogId)};
                        db().delete("pair_results", "dialog_id = ?", arg);
                        db().delete("pair_watermarks", "dialog_id = ?", arg);
                    } catch (Throwable ignore) {}
                }
            }
        }
        dataRevision.incrementAndGet();
    }

    private void cancelDuet() {
        synchronized (syncControlLock) {
            duetEpoch.incrementAndGet();
            duetCancelRequested.set(true);
        }
    }

    private boolean isDuetActive(int epoch, int generation) {
        return runningSyncPermit.get() == null && epoch == duetEpoch.get() && !duetCancelRequested.get()
            && generation == ACCOUNT_GENERATIONS.get(account);
    }

    private boolean isDuetCallbackCurrent(int epoch, int generation) {
        return epoch == duetEpoch.get() && generation == ACCOUNT_GENERATIONS.get(account);
    }

    public boolean isDuetRunning() { return duetRunning.get(); }
    public int dataRevision() { return dataRevision.get(); }

    public SharedCodeRecord loadSharedCode(int year, long dialogId) {
        return loadSharedCodeIfCurrent(year, dialogId, ACCOUNT_GENERATIONS.get(account));
    }

    public SharedCodeRecord loadSharedCodeIfCurrent(int year, long dialogId, int expectedGeneration) {
        synchronized (dbLock) {
            if (expectedGeneration != ACCOUNT_GENERATIONS.get(account) || !dbFile.exists()) return null;
            try (Cursor c = db().rawQuery("SELECT result_json, semantic_sampled, scanned_messages, sampled_messages, updated_at "
                    + "FROM pair_results WHERE year = ? AND dialog_id = ?",
                new String[]{String.valueOf(year), String.valueOf(dialogId)})) {
                if (!c.moveToFirst() || expectedGeneration != ACCOUNT_GENERATIONS.get(account)) return null;
                IosgramWrappedSharedCode.Result result = sharedResultFromJson(c.getString(0));
                if (result == null || expectedGeneration != ACCOUNT_GENERATIONS.get(account)) return null;
                return new SharedCodeRecord(year, dialogId, resolvePeerTitle(dialogId, ""), result,
                    c.getInt(1) != 0, c.getInt(2), c.getInt(3), c.getLong(4));
            } catch (Throwable e) {
                FileLog.e(e);
                return null;
            }
        }
    }

    public SharedCodeRecord loadBestSharedCode(int year) {
        return loadBestSharedCodeIfCurrent(year, ACCOUNT_GENERATIONS.get(account));
    }

    public SharedCodeRecord loadBestSharedCodeIfCurrent(int year, int expectedGeneration) {
        SharedCodeRecord best = null;
        List<Long> ids = new ArrayList<>();
        synchronized (dbLock) {
            if (expectedGeneration != ACCOUNT_GENERATIONS.get(account) || !dbFile.exists()) return null;
            try (Cursor c = db().rawQuery("SELECT dialog_id FROM pair_results WHERE year = ? ORDER BY updated_at DESC LIMIT 12",
                new String[]{String.valueOf(year)})) {
                while (c.moveToNext()) ids.add(c.getLong(0));
            } catch (Throwable ignore) { return null; }
        }
        Set<Long> excluded = duetExcludedPeers();
        for (Long id : ids) {
            if (excluded.contains(id)) continue;
            SharedCodeRecord r = loadSharedCodeIfCurrent(year, id, expectedGeneration);
            if (expectedGeneration != ACCOUNT_GENERATIONS.get(account)) return null;
            if (r == null) continue;
            if (best == null || (r.result.available && !best.result.available)
                || (r.result.available == best.result.available && r.result.score > best.result.score)) best = r;
        }
        return expectedGeneration == ACCOUNT_GENERATIONS.get(account) ? best : null;
    }

    /**
     * Reads a contiguous getHistory interval for one explicitly opted-in human DM. Both sides exist only in a
     * bounded deterministic per-day reservoir in RAM; SQLite receives the compact result, never incoming text.
     */
    public boolean syncSharedCode(final int year, final long dialogId, final boolean force, final SharedCodeCallback callback) {
        final int generation = ACCOUNT_GENERATIONS.get(account);
        if (!isDuetOptedIn() || duetExcludedPeers().contains(dialogId) || !DialogObject.isUserDialog(dialogId)
            || dialogId == UserConfig.getInstance(account).getClientUserId()) return false;
        final MessagesController mc = MessagesController.getInstance(account);
        final TLRPC.User user = mc.getUser(dialogId);
        if ((user != null && user.bot) || mc.isPeerNoForwards(dialogId) || isSyncing()) return false;
        final SharedCodeRecord cached = loadSharedCodeIfCurrent(year, dialogId, generation);
        if (generation != ACCOUNT_GENERATIONS.get(account)) return false;
        if (!force && cached != null && System.currentTimeMillis() - cached.updatedAtMs < DUET_CACHE_TTL_MS) {
            final int cacheEpoch = duetEpoch.get();
            if (callback != null) AndroidUtilities.runOnUIThread(() -> {
                if (isDuetCallbackCurrent(cacheEpoch, generation)) callback.onSharedCode(cached, null);
            });
            return true;
        }
        final int epoch;
        synchronized (syncControlLock) {
            if (!duetRunning.compareAndSet(false, true)) return false;
            if (!IosgramWrappedSyncPolicy.canStartDuet(runningSyncPermit.get(), generation,
                    ACCOUNT_GENERATIONS.get(account)) || !UserConfig.getInstance(account).isClientActivated()
                || !isDuetOptedIn() || duetExcludedPeers().contains(dialogId) || mc.isPeerNoForwards(dialogId)) {
                duetRunning.set(false);
                return false;
            }
            epoch = duetEpoch.incrementAndGet();
            duetCancelRequested.set(false);
        }
        final Thread thread = new Thread(() -> {
            SharedCodeRecord resultRecord = null;
            String error = null;
            try {
                resultRecord = collectSharedCodeBlocking(year, dialogId, epoch, generation);
                if (resultRecord == null) error = "history_unavailable";
            } catch (Throwable e) {
                FileLog.e(e);
                error = "history_unavailable";
            } finally {
                duetRunning.set(false);
            }
            if (callback != null) {
                final SharedCodeRecord out = resultRecord != null ? resultRecord : cached;
                final String err = error;
                AndroidUtilities.runOnUIThread(() -> {
                    if (isDuetCallbackCurrent(epoch, generation)) callback.onSharedCode(out, err);
                });
            }
        }, "iosgram-wrapped-duet-" + account);
        thread.setPriority(Thread.MIN_PRIORITY + 1);
        thread.start();
        return true;
    }

    private SharedCodeRecord collectSharedCodeBlocking(int year, long dialogId, int epoch, int generation) {
        if (!isDuetActive(epoch, generation)) return null;
        final int targetYear = year > 0 ? year : currentAccountYear();
        final int[] bounds = yearUnixBounds(targetYear);
        if (!isDuetActive(epoch, generation)) return null;
        final int minDate = year > 0 ? bounds[0] : 1;
        final int maxDate = year > 0 ? bounds[1] : (int) (System.currentTimeMillis() / 1000L);
        final MessagesController mc = MessagesController.getInstance(account);
        final TLRPC.InputPeer peer = mc.getInputPeer(dialogId);
        if (peer == null || peer instanceof TLRPC.TL_inputPeerEmpty) return null;
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        final TimeZone yearZone = IosgramWrappedTimePolicy.zone(timeZoneIdForYear(targetYear));
        final DuetReservoir reservoir = new DuetReservoir(selfId, yearZone);
        int offsetId = 0;
        int pages = 0;
        int anchorMax = 0;
        int coveredMin = Integer.MAX_VALUE;
        boolean reachedOldEnd = false;
        boolean failed = false;
        HashSet<Integer> seen = new HashSet<>();
        while (isDuetActive(epoch, generation) && pages < DUET_MAX_PAGES) {
            if (!waitForDuetFlood(epoch, generation)) break;
            Object response = fetchDuetPage(peer, offsetId, maxDate, epoch, generation);
            if (!isDuetActive(epoch, generation)) return null;
            if (response instanceof TLRPC.TL_error) {
                if (handleDuetFlood((TLRPC.TL_error) response, epoch, generation)) continue;
                failed = true;
                break;
            }
            if (!(response instanceof TLRPC.messages_Messages)) { failed = true; break; }
            pages++;
            TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
            if (res.users != null && !res.users.isEmpty()) mc.putUsers(res.users, false);
            if (res.chats != null && !res.chats.isEmpty()) mc.putChats(res.chats, false);
            if (res.messages == null || res.messages.isEmpty()) { reachedOldEnd = true; break; }
            int pageMin = Integer.MAX_VALUE;
            boolean passedMin = false;
            for (TLRPC.Message m : res.messages) {
                if (m == null || m.id <= 0) continue;
                pageMin = Math.min(pageMin, m.id);
                anchorMax = Math.max(anchorMax, m.id);
                if (m.date > maxDate) continue;
                if (m.date < minDate) { passedMin = true; continue; }
                if (!seen.add(m.id)) continue;
                if (m instanceof TLRPC.TL_messageEmpty || m instanceof TLRPC.TL_messageService) continue;
                reservoir.add(m);
            }
            if (pageMin != Integer.MAX_VALUE) coveredMin = Math.min(coveredMin, pageMin);
            if (passedMin || res instanceof TLRPC.TL_messages_messages || pageMin == Integer.MAX_VALUE
                || pageMin <= 1 || pageMin == offsetId) {
                reachedOldEnd = true;
                break;
            }
            offsetId = pageMin;
        }
        if (pages == 0 || (failed && reservoir.scanned == 0) || !isDuetActive(epoch, generation)) return null;
        final boolean complete = reachedOldEnd && !failed;
        IosgramWrappedSharedCode.Builder builder = new IosgramWrappedSharedCode.Builder()
            .setRussian(IosgramConfig.isRussian())
            .setTimeZone(yearZone)
            .setCompleteHistory(complete && !reservoir.sampled)
            .setObservedCounts(reservoir.observed[0], reservoir.observed[1]);
        addKnownArtistAliases(builder);
        if (!isDuetActive(epoch, generation)) return null;
        if (!addGlobalPhraseDf(builder, targetYear, dialogId, epoch, generation)) return null;
        builder.addAll(reservoir.samples());
        IosgramWrappedSharedCode.Result result = builder.build();
        long now = System.currentTimeMillis();
        String json = sharedResultToJson(result);
        synchronized (dbLock) {
            if (!isDuetActive(epoch, generation)) return null;
            SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                ContentValues cv = new ContentValues();
                cv.put("year", targetYear);
                cv.put("dialog_id", dialogId);
                cv.put("algorithm_version", IosgramWrappedSharedCode.ALGORITHM_VERSION);
                cv.put("result_json", json);
                cv.put("semantic_sampled", reservoir.sampled ? 1 : 0);
                cv.put("scanned_messages", reservoir.scanned);
                cv.put("sampled_messages", reservoir.sampleCount());
                cv.put("updated_at", now);
                d.insertWithOnConflict("pair_results", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                ContentValues wm = new ContentValues();
                wm.put("year", targetYear);
                wm.put("dialog_id", dialogId);
                wm.put("max_mid", anchorMax);
                wm.put("min_mid", coveredMin == Integer.MAX_VALUE ? anchorMax : coveredMin);
                wm.put("backfill_done", complete ? 1 : 0);
                wm.put("last_sync_ts", now / 1000L);
                d.insertWithOnConflict("pair_watermarks", null, wm, SQLiteDatabase.CONFLICT_REPLACE);
                d.setTransactionSuccessful();
            } finally {
                d.endTransaction();
            }
        }
        if (!isDuetActive(epoch, generation)) return null;
        dataRevision.incrementAndGet();
        cachedYearRev = -1;
        return new SharedCodeRecord(targetYear, dialogId, resolvePeerTitle(dialogId, ""), result,
            reservoir.sampled, reservoir.scanned, reservoir.sampleCount(), now);
    }

    private void addKnownArtistAliases(IosgramWrappedSharedCode.Builder builder) {
        Set<String> added = new HashSet<>();
        try {
            ArrayList<IosgramMusicLibrary.Track> songs = IosgramMusicLibrary.get(account).songs();
            for (IosgramMusicLibrary.Track track : songs) {
                if (track == null || TextUtils.isEmpty(track.artist) || IosgramWrappedMusic.isUnknownArtist(track.artist)) continue;
                String artist = IosgramWrappedSanitizer.cleanPublicLabel(track.artist, 80);
                String key = IosgramWrappedMusic.normalizeArtistKey(track.artist);
                if (artist != null && key.length() >= 3 && added.add(key)) builder.addAlias(key, artist, artist);
                if (added.size() >= 120) break;
            }
        } catch (Throwable ignore) {}
    }

    private boolean addGlobalPhraseDf(IosgramWrappedSharedCode.Builder builder, int year, long excludeDialog,
                                      int epoch, int generation) {
        Map<String, Integer> df = new HashMap<>();
        int dialogs = 0;
        synchronized (dbLock) {
            if (!isDuetActive(epoch, generation)) return false;
            if (!dbFile.exists()) return true;
            try (Cursor c = db().rawQuery("SELECT dialog_id, result_json FROM pair_results WHERE year = ? AND dialog_id != ?",
                new String[]{String.valueOf(year), String.valueOf(excludeDialog)})) {
                while (c.moveToNext()) {
                    Set<String> inDialog = new HashSet<>();
                    try {
                        JSONObject root = new JSONObject(c.getString(1));
                        JSONArray ev = root.optJSONArray("evidence");
                        if (ev != null) for (int i = 0; i < ev.length(); i++) {
                            JSONObject item = ev.optJSONObject(i);
                            if (item == null) continue;
                            String kind = item.optString("kind");
                            if (!kind.contains("phrase")) continue;
                            String label = item.optString("label").replace("«", "").replace("»", "");
                            String norm = IosgramWrappedSharedCode.normalizePhrase(label);
                            if (!norm.isEmpty()) inDialog.add(norm);
                        }
                    } catch (Throwable ignore) {}
                    if (!inDialog.isEmpty()) {
                        dialogs++;
                        for (String p : inDialog) { Integer n = df.get(p); df.put(p, n == null ? 1 : n + 1); }
                    }
                }
            } catch (Throwable ignore) {}
        }
        if (!isDuetActive(epoch, generation)) return false;
        if (dialogs >= 3) builder.setGlobalPhraseDf(df, dialogs);
        return true;
    }

    private static String sharedResultToJson(IosgramWrappedSharedCode.Result r) {
        try {
            JSONObject o = new JSONObject();
            o.put("v", IosgramWrappedSharedCode.ALGORITHM_VERSION);
            o.put("available", r.available); o.put("score", r.score); o.put("i", r.interests); o.put("p", r.phrases);
            o.put("m", r.media); o.put("r", r.rhythm); o.put("my", r.myMessages); o.put("peer", r.peerMessages);
            o.put("days", r.activeDays); o.put("complete", r.completeHistory); o.put("reason", r.reason);
            o.put("verdict_ru", r.verdictRu); o.put("verdict_en", r.verdictEn);
            o.put("evidence", evidenceArray(r.evidence));
            o.put("side_a", evidenceArray(r.sideAInterests));
            o.put("side_b", evidenceArray(r.sideBInterests));
            return o.toString();
        } catch (Throwable e) { return ""; }
    }

    private static JSONArray evidenceArray(List<IosgramWrappedSharedCode.Evidence> list) {
        JSONArray a = new JSONArray();
        if (list != null) for (IosgramWrappedSharedCode.Evidence e : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", e.id); o.put("kind", e.kind); o.put("label", e.label); o.put("detail", e.detail); o.put("public", e.publicCatalog); o.put("au", e.aUses); o.put("bu", e.bUses); o.put("ad", e.aDays); o.put("bd", e.bDays);
                a.put(o);
            } catch (Throwable ignore) {}
        }
        return a;
    }

    private static IosgramWrappedSharedCode.Result sharedResultFromJson(String json) {
        try {
            JSONObject o = new JSONObject(json);
            if (o.optInt("v") != IosgramWrappedSharedCode.ALGORITHM_VERSION) return null;
            return new IosgramWrappedSharedCode.Result(o.optBoolean("available"), o.optInt("score", -1),
                o.optInt("i", -1), o.optInt("p", -1), o.optInt("m", -1), o.optInt("r", -1),
                o.optInt("my"), o.optInt("peer"), o.optInt("days"), o.optBoolean("complete"),
                o.optString("reason"), o.optString("verdict_ru"), o.optString("verdict_en"),
                evidenceList(o.optJSONArray("evidence")), evidenceList(o.optJSONArray("side_a")),
                evidenceList(o.optJSONArray("side_b")), Collections.<IosgramWrappedSharedCode.Utterance>emptyList());
        } catch (Throwable e) { return null; }
    }

    private static List<IosgramWrappedSharedCode.Evidence> evidenceList(JSONArray a) {
        List<IosgramWrappedSharedCode.Evidence> out = new ArrayList<>();
        if (a != null) for (int i = 0; i < a.length() && i < 32; i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) out.add(new IosgramWrappedSharedCode.Evidence(o.optString("id"), o.optString("kind"),
                o.optString("label"), o.optString("detail"), o.optBoolean("public", false), o.optInt("au"), o.optInt("bu"), o.optInt("ad"), o.optInt("bd")));
        }
        return out;
    }

    public String getCachedAiManifest(String digestHash) {
        return getCachedAiManifestIfCurrent(digestHash, ACCOUNT_GENERATIONS.get(account));
    }
    public String getCachedAiManifestIfCurrent(String digestHash, int expectedGeneration) {
        return getTextByKey("ai_manifests", "digest_hash", digestHash, expectedGeneration);
    }

    public boolean putCachedAiManifestIfCurrent(int year, String digestHash, String requestKind, String model,
                                                String json, int expectedGeneration) {
        synchronized (dbLock) {
            if (expectedGeneration != ACCOUNT_GENERATIONS.get(account)) return false;
            try {
                ContentValues cv = new ContentValues();
                cv.put("digest_hash", digestHash); cv.put("year", year); cv.put("request_kind", requestKind);
                cv.put("model", model); cv.put("json", json); cv.put("created_at", System.currentTimeMillis());
                SQLiteDatabase d = db();
                d.insertWithOnConflict("ai_manifests", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                d.execSQL("DELETE FROM ai_manifests WHERE rowid NOT IN (SELECT rowid FROM ai_manifests ORDER BY rowid DESC LIMIT ?)", new Object[]{80});
                return expectedGeneration == ACCOUNT_GENERATIONS.get(account);
            } catch (Throwable e) { FileLog.e(e); return false; }
        }
    }

    public String getDeckManifest(String key) {
        return getDeckManifestIfCurrent(key, ACCOUNT_GENERATIONS.get(account));
    }
    public String getDeckManifestIfCurrent(String key, int expectedGeneration) {
        return getTextByKey("deck_manifests", "deck_key", key, expectedGeneration);
    }
    public boolean putDeckManifestIfCurrent(int year, String key, String json, int expectedGeneration) {
        synchronized (dbLock) {
            if (expectedGeneration != ACCOUNT_GENERATIONS.get(account)) return false;
            try {
                ContentValues cv = new ContentValues();
                cv.put("deck_key", key); cv.put("year", year); cv.put("json", json);
                cv.put("updated_at", System.currentTimeMillis());
                SQLiteDatabase d = db();
                d.insertWithOnConflict("deck_manifests", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                d.execSQL("DELETE FROM deck_manifests WHERE rowid NOT IN "
                    + "(SELECT rowid FROM deck_manifests ORDER BY rowid DESC LIMIT ?)", new Object[]{40});
                return expectedGeneration == ACCOUNT_GENERATIONS.get(account);
            } catch (Throwable e) { FileLog.e(e); return false; }
        }
    }
    public String getVisualAsset(String key) {
        return getVisualAssetIfCurrent(key, ACCOUNT_GENERATIONS.get(account));
    }
    public String getVisualAssetIfCurrent(String key, int expectedGeneration) {
        return getTextByKey("visual_assets", "asset_key", key, expectedGeneration);
    }

    /** Returns false when account wipe/logout won the lifecycle race; caller must not publish the bitmap/file. */
    public boolean putVisualAssetIfCurrent(String key, String json, int expectedGeneration) {
        synchronized (dbLock) {
            if (expectedGeneration != ACCOUNT_GENERATIONS.get(account)) return false;
            try {
                ContentValues cv = new ContentValues();
                cv.put("asset_key", key); cv.put("json", json); cv.put("created_at", System.currentTimeMillis());
                SQLiteDatabase d = db();
                d.insertWithOnConflict("visual_assets", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                d.execSQL("DELETE FROM visual_assets WHERE rowid NOT IN (SELECT rowid FROM visual_assets ORDER BY rowid DESC LIMIT ?)", new Object[]{160});
                return expectedGeneration == ACCOUNT_GENERATIONS.get(account);
            } catch (Throwable e) { FileLog.e(e); return false; }
        }
    }

    public void deleteVisualAsset(String key) {
        deleteVisualAssetIfCurrent(key, ACCOUNT_GENERATIONS.get(account));
    }

    public boolean deleteVisualAssetIfCurrent(String key, int expectedGeneration) {
        if (TextUtils.isEmpty(key)) return false;
        synchronized (dbLock) {
            if (expectedGeneration != ACCOUNT_GENERATIONS.get(account) || !dbFile.exists()) return false;
            try {
                db().delete("visual_assets", "asset_key = ?", new String[]{key});
                return expectedGeneration == ACCOUNT_GENERATIONS.get(account);
            } catch (Throwable ignore) { return false; }
        }
    }

    private String getTextByKey(String table, String column, String key, int expectedGeneration) {
        if (TextUtils.isEmpty(key)) return null;
        synchronized (dbLock) {
            if (expectedGeneration != ACCOUNT_GENERATIONS.get(account) || !dbFile.exists()) return null;
            try (Cursor c = db().rawQuery("SELECT json FROM " + table + " WHERE " + column + " = ?", new String[]{key})) {
                if (!c.moveToFirst() || expectedGeneration != ACCOUNT_GENERATIONS.get(account)) return null;
                return c.getString(0);
            } catch (Throwable ignore) { return null; }
        }
    }

    private static final class DuetEntry {
        final long rank;
        final IosgramWrappedSharedCode.MessageSample sample;
        DuetEntry(long rank, IosgramWrappedSharedCode.MessageSample sample) { this.rank = rank; this.sample = sample; }
    }

    private static final class DuetBucket {
        final java.util.PriorityQueue<DuetEntry> queue = new java.util.PriorityQueue<>(DUET_RESERVOIR_PER_SIDE_DAY,
            (a, b) -> Long.compare(b.rank, a.rank));
        void offer(long rank, IosgramWrappedSharedCode.MessageSample sample) {
            if (queue.size() < DUET_RESERVOIR_PER_SIDE_DAY) queue.add(new DuetEntry(rank, sample));
            else if (queue.peek() != null && rank < queue.peek().rank) { queue.poll(); queue.add(new DuetEntry(rank, sample)); }
        }
    }

    private static final class DuetReservoir {
        final long selfId;
        final Map<String, DuetBucket> buckets = new HashMap<>();
        final Calendar cal;
        final int[] observed = new int[2];
        int scanned;
        boolean sampled;
        DuetReservoir(long selfId, TimeZone zone) { this.selfId = selfId; this.cal = Calendar.getInstance(zone); }
        void add(TLRPC.Message m) {
            scanned++;
            if (m.fwd_from != null || m.noforwards) return;
            boolean outgoing = isOwnOutgoingMessage(m, selfId, false);
            String text = textWithoutQuotes(m);
            if (IosgramWrappedSharedCode.isSensitive(text)) return;
            int side = outgoing ? 0 : 1;
            observed[side]++;
            cal.setTimeInMillis(m.date * 1000L);
            int day = cal.get(Calendar.YEAR) * 372 + cal.get(Calendar.MONTH) * 31 + cal.get(Calendar.DAY_OF_MONTH);
            List<String> concepts = new ArrayList<>();
            List<String> media = new ArrayList<>();
            extractDuetMedia(m, concepts, media);
            if (TextUtils.isEmpty(text) && concepts.isEmpty() && media.isEmpty()) return;
            String key = day + ":" + side;
            DuetBucket bucket = buckets.get(key);
            if (bucket == null) buckets.put(key, bucket = new DuetBucket());
            if (bucket.queue.size() >= DUET_RESERVOIR_PER_SIDE_DAY) sampled = true;
            int reply = m.reply_to != null ? m.reply_to.reply_to_msg_id : 0;
            IosgramWrappedSharedCode.MessageSample sample = new IosgramWrappedSharedCode.MessageSample(m.id, m.date,
                outgoing, text, reply, false, false, concepts, media);
            bucket.offer(duetRank(m.id, day, side), sample);
        }
        int sampleCount() { int n = 0; for (DuetBucket b : buckets.values()) n += b.queue.size(); return n; }
        List<IosgramWrappedSharedCode.MessageSample> samples() {
            List<IosgramWrappedSharedCode.MessageSample> out = new ArrayList<>(sampleCount());
            for (DuetBucket b : buckets.values()) for (DuetEntry e : b.queue) out.add(e.sample);
            return out;
        }
        static long duetRank(int id, int day, int side) {
            long x = ((long) id << 21) ^ ((long) day << 3) ^ side ^ 0x9E3779B97F4A7C15L;
            x ^= x >>> 30; x *= 0xBF58476D1CE4E5B9L; x ^= x >>> 27; x *= 0x94D049BB133111EBL; x ^= x >>> 31;
            return x & Long.MAX_VALUE;
        }
    }

    private static String textWithoutQuotes(TLRPC.Message m) {
        String text = m.message != null ? m.message : "";
        if (text.isEmpty() || m.entities == null || m.entities.isEmpty()) return text;
        boolean[] remove = null;
        for (TLRPC.MessageEntity e : m.entities) {
            if (!(e instanceof TLRPC.TL_messageEntityBlockquote) || e.offset < 0 || e.length <= 0) continue;
            int from = Math.min(text.length(), e.offset), to = Math.min(text.length(), e.offset + e.length);
            if (remove == null) remove = new boolean[text.length()];
            Arrays.fill(remove, from, to, true);
        }
        if (remove == null) return text;
        StringBuilder b = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) if (!remove[i]) b.append(text.charAt(i));
        return b.toString().trim();
    }

    private static void extractDuetMedia(TLRPC.Message m, List<String> concepts, List<String> media) {
        TLRPC.Document doc = MessageObject.getDocument(m);
        if (doc != null && MessageObject.isMusicMessage(m)) {
            String artist = "", title = "";
            if (doc.attributes != null) for (TLRPC.DocumentAttribute a : doc.attributes) {
                if (a instanceof TLRPC.TL_documentAttributeAudio) {
                    artist = a.performer != null ? a.performer : "";
                    title = a.title != null ? a.title : "";
                }
            }
            String safeArtist = IosgramWrappedSanitizer.cleanPublicLabel(artist, 80);
            String safeTitle = IosgramWrappedSanitizer.cleanPublicLabel(title, 100);
            if (safeArtist != null) concepts.add(IosgramWrappedMusic.normalizeArtistKey(safeArtist));
            if (safeTitle != null) {
                String stable = doc.id != 0 ? String.valueOf(doc.id) : IosgramWrappedSanitizer.sha256(artist + "|" + title).substring(0, 16);
                media.add((safeArtist != null && IosgramWrappedMusic.isKnownCatalogArtist(safeArtist) ? "music:" : "music_private:")
                    + stable + "|" + (safeArtist != null ? safeArtist + " — " : "") + safeTitle);
            }
        } else if (doc != null && (MessageObject.isStickerMessage(m) || MessageObject.isAnimatedStickerMessage(m)
            || hasCustomEmojiAttribute(doc))) {
            String alt = "";
            if (doc.attributes != null) for (TLRPC.DocumentAttribute a : doc.attributes) {
                if (a instanceof TLRPC.TL_documentAttributeSticker || a instanceof TLRPC.TL_documentAttributeCustomEmoji) {
                    if (!TextUtils.isEmpty(a.alt)) { alt = a.alt; break; }
                }
            }
            String setName = "";
            if (doc.attributes != null) for (TLRPC.DocumentAttribute a : doc.attributes) {
                if ((a instanceof TLRPC.TL_documentAttributeSticker || a instanceof TLRPC.TL_documentAttributeCustomEmoji)
                    && a.stickerset instanceof TLRPC.TL_inputStickerSetShortName) {
                    setName = ((TLRPC.TL_inputStickerSetShortName) a.stickerset).short_name;
                    break;
                }
            }
            String label = (alt.isEmpty() ? "✨" : alt) + (TextUtils.isEmpty(setName) ? " sticker" : " • " + setName);
            media.add("sticker:" + doc.id + "|" + label);
        }
        Set<String> domains = new HashSet<>();
        if (m.entities != null) for (TLRPC.MessageEntity e : m.entities) {
            if (e instanceof TLRPC.TL_messageEntityCustomEmoji) {
                media.add("sticker:" + ((TLRPC.TL_messageEntityCustomEmoji) e).document_id + "|✨ custom emoji");
                continue;
            }
            String url = null;
            if (e instanceof TLRPC.TL_messageEntityTextUrl) url = e.url;
            else if (e instanceof TLRPC.TL_messageEntityUrl && m.message != null
                && e.offset >= 0 && e.offset + e.length <= m.message.length()) url = m.message.substring(e.offset, e.offset + e.length);
            addPublicDomain(url, domains);
        }
        TLRPC.MessageMedia mm = MessageObject.getMedia(m);
        if (mm instanceof TLRPC.TL_messageMediaWebPage && mm.webpage != null) addPublicDomain(mm.webpage.url, domains);
        for (String host : domains) media.add("domain:" + host + "|" + host);
    }

    private static boolean hasCustomEmojiAttribute(TLRPC.Document doc) {
        if (doc != null && doc.attributes != null) for (TLRPC.DocumentAttribute a : doc.attributes) {
            if (a instanceof TLRPC.TL_documentAttributeCustomEmoji) return true;
        }
        return false;
    }

    private static void addPublicDomain(String raw, Set<String> out) {
        if (TextUtils.isEmpty(raw) || out.size() >= 4) return;
        try {
            String value = raw.trim();
            if (!value.contains("://")) value = "https://" + value;
            String host = new java.net.URI(value).getHost();
            if (host == null) return;
            host = host.toLowerCase(Locale.ROOT);
            if (host.startsWith("www.")) host = host.substring(4);
            if (host.length() < 4 || host.length() > 80 || host.matches("[0-9.]+") || host.contains("localhost")
                || host.endsWith(".local") || host.endsWith(".internal")) return;
            out.add(host);
        } catch (Throwable ignore) {}
    }

    // ---- Classification & peer helpers --------------------------------------------------------

    public static boolean isOwnChannel(TLRPC.Chat chat) {
        if (chat == null || !ChatObject.isChannelAndNotMegaGroup(chat)) return false;
        return chat.creator || (chat.admin_rights != null && chat.admin_rights.post_messages);
    }

    private static boolean isOwnChannelDialog(MessagesController mc, long did) {
        return DialogObject.isChatDialog(did) && isOwnChannel(mc.getChat(-did));
    }

    private static boolean hasChosenReaction(TLRPC.Message msg) {
        if (msg == null || msg.reactions == null || msg.reactions.results == null) return false;
        for (TLRPC.ReactionCount rc : msg.reactions.results) {
            if (rc != null && rc.chosen) return true;
        }
        return false;
    }

    private static HashMap<Long, Long> buildLinkedGroupMap(MessagesController mc) {
        final HashMap<Long, Long> map = new HashMap<>();
        for (int folder = 0; folder <= 1; folder++) {
            final ArrayList<TLRPC.Dialog> dlgs = mc.getDialogs(folder);
            if (dlgs == null) continue;
            for (TLRPC.Dialog d : dlgs) {
                if (!DialogObject.isChatDialog(d.id)) continue;
                final TLRPC.Chat ch = mc.getChat(-d.id);
                if (ch == null || !ChatObject.isChannelAndNotMegaGroup(ch) || isOwnChannel(ch)) continue;
                final TLRPC.ChatFull full = mc.getChatFull(ch.id);
                if (full != null && full.linked_chat_id != 0) {
                    map.put(-full.linked_chat_id, ch.id);
                }
            }
        }
        return map;
    }

    private static boolean hasVisibleChars(String s) {
        if (TextUtils.isEmpty(s)) return false;
        final int len = s.length();
        for (int i = 0; i < len; ) {
            final int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) continue;
            final int type = Character.getType(cp);
            if (type == Character.FORMAT || type == Character.CONTROL || type == Character.UNASSIGNED) continue;
            // Common Telegram "blank name" filler code points (Hangul filler, Braille blank, Halfwidth Hangul filler, Mongolian vowel separator)
            if (cp == 0x3164 || cp == 0x2800 || cp == 0xFFA0 || cp == 0x115F || cp == 0x1160 || cp == 0x180E || cp == 0x034F || cp == 0xFEFF) {
                continue;
            }
            return true;
        }
        return false;
    }

    private String resolvePeerTitle(long did, String fallback) {
        final MessagesController mc = MessagesController.getInstance(account);
        if (DialogObject.isUserDialog(did)) {
            if (did == UserConfig.getInstance(account).getClientUserId()) {
                return IosgramConfig.t("Избранное", "Saved Messages");
            }
            final TLRPC.User u = mc.getUser(did);
            if (u != null) {
                final String n = UserObject.getUserName(u);
                if (hasVisibleChars(n)) return n.trim();
                final String uname = UserObject.getPublicUsername(u);
                if (hasVisibleChars(uname)) return "@" + uname.trim();
                if (u.deleted) return IosgramConfig.t("Удалённый аккаунт", "Deleted Account");
            }
        } else if (DialogObject.isChatDialog(did)) {
            final TLRPC.Chat c = mc.getChat(-did);
            if (c != null) {
                if (hasVisibleChars(c.title)) return c.title.trim();
                final String uname = ChatObject.getPublicUsername(c);
                if (hasVisibleChars(uname)) return "@" + uname.trim();
            }
        }
        if (hasVisibleChars(fallback)) return fallback.trim();
        return IosgramConfig.t("Без имени", "Unnamed") + " (#" + Math.abs(did) + ")";
    }

    private static byte[] serializeDocument(TLRPC.Document doc) {
        if (doc == null) return null;
        try {
            final int sz = doc.getObjectSize();
            if (sz <= 0 || sz > 65536) return null;
            final SerializedData sd = new SerializedData(sz);
            doc.serializeToStream(sd);
            final byte[] b = sd.toByteArray();
            sd.cleanup();
            return b;
        } catch (Throwable e) {
            return null;
        }
    }

    private static TLRPC.Document deserializeDocument(byte[] blob) {
        if (blob == null || blob.length < 4) return null;
        SerializedData sd = null;
        try {
            sd = new SerializedData(blob);
            return TLRPC.Document.TLdeserialize(sd, sd.readInt32(false), false);
        } catch (Throwable e) {
            return null;
        } finally {
            if (sd != null) {
                try { sd.cleanup(); } catch (Throwable ignore) {}
            }
        }
    }

    // ---- In-memory daily delta accumulator ----------------------------------------------------

    private static final class DayTotalDelta {
        final int year;
        int msg, questions, exclamations, laughs;
        int voice, round, voiceSec, stickers, photos, videos, gifs, files, music, links, forwards, replies, edited;
        long chars, words;
        final int[] hours = new int[24];
        DayTotalDelta(int year) { this.year = year; }
    }

    private static final class SavedDayDelta {
        final String dayKey;
        final int year;
        int items, forwards, media;
        long chars, words;
        SavedDayDelta(String dayKey, int year) { this.dayKey = dayKey; this.year = year; }
    }

    private static final class CallFactRow {
        long dialogId;
        int mid, ts, direction, durationSec, tzOffset;
        long scanId;
        boolean video;
        String dayKey = "", reason = "";
    }

    private static final class DayPeerDelta {
        final String dayKey;
        final int year;
        final long dialogId;
        final boolean isGroup;
        String name;
        int msg, questions, laughs, voiceRound, night, mediaSticker, hoursMask;
        long chars;
        DayPeerDelta(String dk, int y, long did, boolean grp, String nm) {
            this.dayKey = dk; this.year = y; this.dialogId = did; this.isGroup = grp; this.name = nm;
        }
    }

    private static final class DayOwnChDelta {
        final String dayKey;
        final int year;
        final long dialogId;
        String title;
        int posts, media;
        long views, forwards, reactions, chars, words;
        int bestId, bestViews, bestReacts, bestDate;
        String bestText = "";
        DayOwnChDelta(String dk, int y, long did, String title) {
            this.dayKey = dk; this.year = y; this.dialogId = did; this.title = title;
        }
    }

    private static final class DayFavChDelta {
        final String dayKey;
        final int year;
        final long channelId;
        String title;
        int fwd, comment, reaction;
        DayFavChDelta(String dk, int y, long cid, String title) {
            this.dayKey = dk; this.year = y; this.channelId = cid; this.title = title;
        }
    }

    private static final class StickerMetaEntry {
        final String alt;
        final byte[] blob;
        StickerMetaEntry(String alt, byte[] blob) { this.alt = alt; this.blob = blob; }
    }

    private static final class DayMusicDelta {
        final String dayKey;
        final int year;
        final int sourceType;
        final String trackKey;
        final long docId;
        String title;
        String artist;
        int durationSec;
        int cnt;
        DayMusicDelta(String dk, int y, int src, String tk, long docId, String title, String artist, int dur) {
            this.dayKey = dk;
            this.year = y;
            this.sourceType = src;
            this.trackKey = tk;
            this.docId = docId;
            this.title = title;
            this.artist = artist;
            this.durationSec = dur;
        }
    }

    private static final class MessageFactRow {
        long dialogId; int mid, ts, tzOffset, direction, kind, chars, words, replyTo, threadId, flags, editDate; boolean protectedContent; long peerId; long scanId; String dayKey;
    }

    private static final class ChannelPostRow {
        long dialogId; int mid, ts, hour, tzOffset, views, forwards, reactions, comments, chars, words, ageSec;
        String dayKey, text, reactionsCsv; int kind; long scanId; boolean media, poll, protectedContent;
    }

    private static final class DayBucketStore {
        boolean factsOnly;
        long factScanId, callScanId;
        final HashMap<String, DayTotalDelta> totals = new HashMap<>();
        final HashMap<String, SavedDayDelta> savedRows = new HashMap<>();
        final HashMap<String, CallFactRow> callRows = new HashMap<>();
        final HashMap<String, DayPeerDelta> peers = new HashMap<>();
        final HashMap<String, HashMap<String, Integer>> emojis = new HashMap<>();
        final HashMap<String, HashMap<Long, Integer>> stickers = new HashMap<>();
        final HashMap<Long, StickerMetaEntry> stickerMeta = new HashMap<>();
        final HashMap<String, HashMap<String, Integer>> words = new HashMap<>();
        final HashMap<String, HashMap<String, Integer>> topics = new HashMap<>();
        final HashMap<String, HashMap<String, java.util.LinkedHashSet<String>>> topicSamples = new HashMap<>();
        final HashMap<String, DayMusicDelta> musicRows = new HashMap<>();
        final HashMap<String, HashMap<String, Integer>> artistMentions = new HashMap<>();
        final HashMap<String, DayOwnChDelta> ownChannels = new HashMap<>();
        final HashMap<String, DayFavChDelta> favChannels = new HashMap<>();
        final HashMap<String, MessageFactRow> messageFacts = new HashMap<>();
        final HashMap<String, ChannelPostRow> channelPosts = new HashMap<>();

        void recordTextTopics(String dk, String txt) {
            if (TextUtils.isEmpty(txt)) return;
            HashMap<String, Integer> tm = topics.get(dk);
            if (tm == null) topics.put(dk, tm = new HashMap<>());
            HashMap<String, java.util.LinkedHashSet<String>> sm = topicSamples.get(dk);
            if (sm == null) topicSamples.put(dk, sm = new HashMap<>());
            IosgramWrappedTopics.accumulateTextTopics(txt, tm, sm);
            HashMap<String, Integer> am = artistMentions.get(dk);
            if (am == null) artistMentions.put(dk, am = new HashMap<>());
            IosgramWrappedMusic.extractArtistMentionsFromText(txt, null, am);
        }

        void recordMusicDocument(String dk, int year, TLRPC.Document doc) {
            if (doc == null) return;
            String title = "";
            String artist = "";
            int dur = 0;
            if (doc.attributes != null) {
                for (TLRPC.DocumentAttribute a : doc.attributes) {
                    if (a instanceof TLRPC.TL_documentAttributeAudio) {
                        if (!TextUtils.isEmpty(a.title)) title = a.title;
                        if (!TextUtils.isEmpty(a.performer)) artist = a.performer;
                        dur = (int) Math.round(a.duration);
                    } else if (a instanceof TLRPC.TL_documentAttributeFilename && TextUtils.isEmpty(title)) {
                        title = a.file_name;
                    }
                }
            }
            final String tKey = IosgramWrappedMusic.canonicalTrackKey(doc.id, title, artist);
            if (tKey.isEmpty()) return;
            final String mapKey = dk + "|" + IosgramWrappedMusic.SOURCE_CHAT_AUDIO + "|" + tKey;
            DayMusicDelta md = musicRows.get(mapKey);
            if (md == null) {
                md = new DayMusicDelta(dk, year, IosgramWrappedMusic.SOURCE_CHAT_AUDIO, tKey, doc.id, title, artist, dur);
                musicRows.put(mapKey, md);
            }
            md.cnt++;
        }

        void addFavChannel(String dk, int year, long chId, String title, int fwd, int comment, int react) {
            if (chId <= 0) return;
            final String key = dk + "|" + chId;
            DayFavChDelta f = favChannels.get(key);
            if (f == null) {
                f = new DayFavChDelta(dk, year, chId, title);
                favChannels.put(key, f);
            }
            if (!TextUtils.isEmpty(title)) f.title = title;
            f.fwd += fwd;
            f.comment += comment;
            f.reaction += react;
        }

        private void captureChannelPost(TLRPC.Message m, long did, Calendar cal) {
            String dk = dayKeyFromUnix(m.date, cal);
            String txt = m.message;
            TLRPC.MessageMedia media = MessageObject.getMedia(m);
            int v = Math.max(0, m.views), fw = Math.max(0, m.forwards), reacts = 0;
            if (m.reactions != null && m.reactions.results != null) for (TLRPC.ReactionCount rc : m.reactions.results) if (rc != null && rc.count > 0) reacts += rc.count;
            ChannelPostRow row = new ChannelPostRow();
            row.scanId = factScanId;
            row.dialogId = did; row.mid = m.id; row.ts = m.date;
            cal.setTimeInMillis(m.date * 1000L); row.hour = cal.get(Calendar.HOUR_OF_DAY);
            row.tzOffset = (cal.get(Calendar.ZONE_OFFSET) + cal.get(Calendar.DST_OFFSET)) / 60_000;
            row.dayKey = dk; row.views = v; row.forwards = fw; row.reactions = reacts;
            row.comments = m.replies != null ? Math.max(0, m.replies.replies) : 0;
            row.chars = txt != null ? txt.length() : 0; row.words = !TextUtils.isEmpty(txt) ? countSimpleWords(txt) : 0;
            row.media = media != null && !(media instanceof TLRPC.TL_messageMediaEmpty) && !(media instanceof TLRPC.TL_messageMediaWebPage);
            row.poll = media instanceof TLRPC.TL_messageMediaPoll; row.kind = messageKindCode(m);
            row.protectedContent = m.noforwards; row.text = m.noforwards ? "" : snippet(txt, 260);
            row.reactionsCsv = reactionCsv(m); row.ageSec = (int) Math.max(0L, System.currentTimeMillis() / 1000L - m.date);
            channelPosts.put(did + ":" + m.id, row);
        }

        void addOwnChannelPost(TLRPC.Message m, int year, long did, String title, Calendar cal) {
            captureChannelPost(m, did, cal);
            if (factsOnly) return;
            final String dk = dayKeyFromUnix(m.date, cal);
            final String key = dk + "|" + did;
            DayOwnChDelta d = ownChannels.get(key);
            if (d == null) {
                d = new DayOwnChDelta(dk, year, did, title);
                ownChannels.put(key, d);
            }
            d.posts++;
            final int v = Math.max(0, m.views);
            final int fw = Math.max(0, m.forwards);
            int reacts = 0;
            if (m.reactions != null && m.reactions.results != null) {
                for (TLRPC.ReactionCount rc : m.reactions.results) {
                    if (rc != null && rc.count > 0) reacts += rc.count;
                }
            }
            d.views += v;
            d.forwards += fw;
            d.reactions += reacts;
            final TLRPC.MessageMedia media = MessageObject.getMedia(m);
            if (media != null && !(media instanceof TLRPC.TL_messageMediaEmpty) && !(media instanceof TLRPC.TL_messageMediaWebPage)) {
                d.media++;
            }
            final String txt = m.message;
            if (!TextUtils.isEmpty(txt)) {
                d.chars += txt.length();
                d.words += countSimpleWords(txt);
                recordTextTopics(dk, txt);
            }
            final long curScore = (long) v + (long) reacts * 12L;
            final long bestScore = (long) d.bestViews + (long) d.bestReacts * 12L;
            if (d.bestId == 0 || curScore > bestScore) {
                d.bestId = m.id;
                d.bestViews = v;
                d.bestReacts = reacts;
                d.bestDate = m.date;
                d.bestText = snippet(txt, 140);
            }
        }


        private String captureMessageFact(TLRPC.Message m, long did, Calendar cal, boolean saved) {
            cal.setTimeInMillis(m.date * 1000L);
            final String dk = String.format(Locale.US, "%04d-%02d-%02d",
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH));
            MessageFactRow fact = new MessageFactRow();
            fact.dialogId = did; fact.peerId = did; fact.mid = m.id; fact.ts = m.date; fact.dayKey = dk;
            fact.scanId = factScanId;
            fact.tzOffset = (cal.get(Calendar.ZONE_OFFSET) + cal.get(Calendar.DST_OFFSET)) / 60_000;
            fact.direction = 1; fact.kind = messageKindCode(m);
            fact.chars = m.message != null ? m.message.length() : 0;
            fact.words = !TextUtils.isEmpty(m.message) && m.fwd_from == null ? countSimpleWords(m.message) : 0;
            fact.replyTo = m.reply_to != null ? Math.max(0, m.reply_to.reply_to_msg_id) : 0;
            fact.threadId = m.reply_to != null && m.reply_to.forum_topic ? Math.max(0, m.reply_to.reply_to_top_id) : 0;
            fact.flags = (m.fwd_from != null ? 1 : 0)
                | (!TextUtils.isEmpty(m.message) && IosgramWrappedSharedCode.isSensitive(m.message) ? 2 : 0)
                | (m.reply_to != null && m.reply_to.quote ? 4 : 0)
                | (saved ? 8 : 0)
                | (MessageObject.getMedia(m) instanceof TLRPC.TL_messageMediaPoll ? 16 : 0);
            fact.editDate = Math.max(0, m.edit_date); fact.protectedContent = m.noforwards;
            messageFacts.put(did + ":" + m.id, fact);
            return dk;
        }

        /** Saved Messages are a private bookmark stream, never sent chat activity or a person. */
        void addSavedMessage(TLRPC.Message m, int year, long did, Calendar cal) {
            final String dk = captureMessageFact(m, did, cal, true);
            if (factsOnly) return;
            SavedDayDelta row = savedRows.get(dk);
            if (row == null) savedRows.put(dk, row = new SavedDayDelta(dk, year));
            row.items++;
            if (m.fwd_from != null) { row.forwards++; return; }
            final TLRPC.MessageMedia media = MessageObject.getMedia(m);
            if (media != null && !(media instanceof TLRPC.TL_messageMediaEmpty)
                && !(media instanceof TLRPC.TL_messageMediaWebPage) && !(media instanceof TLRPC.TL_messageMediaPoll)) row.media++;
            if (!TextUtils.isEmpty(m.message)) {
                row.chars += m.message.length();
                row.words += countSimpleWords(m.message);
            }
        }

        boolean captureServiceCall(TLRPC.Message m, long did, long selfId, Calendar cal) {
            if (!(m instanceof TLRPC.TL_messageService)
                || !(((TLRPC.TL_messageService) m).action instanceof TLRPC.TL_messageActionPhoneCall)) return false;
            final TLRPC.TL_messageActionPhoneCall action = (TLRPC.TL_messageActionPhoneCall) ((TLRPC.TL_messageService) m).action;
            CallFactRow row = new CallFactRow();
            row.scanId = callScanId;
            row.dialogId = did; row.mid = m.id; row.ts = m.date; row.dayKey = dayKeyFromUnix(m.date, cal);
            row.direction = m.out || (m.from_id instanceof TLRPC.TL_peerUser
                && ((TLRPC.TL_peerUser) m.from_id).user_id == selfId) ? 1 : 0;
            row.durationSec = Math.max(0, action.duration); row.video = action.video;
            row.tzOffset = cal.getTimeZone().getOffset(m.date * 1000L) / 60_000;
            row.reason = callReasonKey(action.reason);
            callRows.put(did + ":" + m.id, row);
            return true;
        }

        void addOwnMessage(TLRPC.Message m, int year, long did, boolean isGroup, String title,
                           Long linkedForeignChId, MessagesController mc, Calendar cal, YearHighlight hl) {
            final String dk = captureMessageFact(m, did, cal, false);
            cal.setTimeInMillis(m.date * 1000L);
            final int hour = cal.get(Calendar.HOUR_OF_DAY);
            if (factsOnly) return;

            DayTotalDelta t = totals.get(dk);
            if (t == null) totals.put(dk, t = new DayTotalDelta(year));
            t.msg++;
            if (hour >= 0 && hour < 24) t.hours[hour]++;

            final String pk = dk + "|" + did;
            DayPeerDelta p = peers.get(pk);
            if (p == null) peers.put(pk, p = new DayPeerDelta(dk, year, did, isGroup, title));
            p.msg++;
            if (hour >= 0 && hour < 24) p.hoursMask |= (1 << hour);
            if (hour < 6) p.night++;

            if (m.reply_to != null) t.replies++;
            if (m.edit_date > 0) t.edited++;

            // Forwarded post: count forward + infer favorite foreign channel (zero extra RPC!)
            final boolean isFwd = m.fwd_from != null;
            if (isFwd) {
                t.forwards++;
                if (m.fwd_from.from_id instanceof TLRPC.TL_peerChannel) {
                    final long chId = m.fwd_from.from_id.channel_id;
                    final TLRPC.Chat ch = mc.getChat(chId);
                    if (ch == null || !isOwnChannel(ch)) {
                        final String chTitle = ch != null && !TextUtils.isEmpty(ch.title)
                            ? ch.title : m.fwd_from.from_name;
                        addFavChannel(dk, year, chId, chTitle, 1, 0, 0);
                    }
                }
            }

            // Comment in linked discussion group of a foreign channel
            if (linkedForeignChId != null && linkedForeignChId > 0) {
                final TLRPC.Chat fch = mc.getChat(linkedForeignChId);
                addFavChannel(dk, year, linkedForeignChId, fch != null ? fch.title : null, 0, 1, 0);
            }

            // Media classification
            final TLRPC.MessageMedia media = MessageObject.getMedia(m);
            boolean hasLink = false;
            if (media instanceof TLRPC.TL_messageMediaPhoto) {
                t.photos++;
                p.mediaSticker++;
            } else if (media instanceof TLRPC.TL_messageMediaDocument) {
                final TLRPC.Document doc = MessageObject.getDocument(m);
                if (MessageObject.isStickerMessage(m) || MessageObject.isAnimatedStickerMessage(m)) {
                    t.stickers++;
                    p.mediaSticker++;
                    if (doc != null && doc.id != 0) {
                        HashMap<Long, Integer> sm = stickers.get(dk);
                        if (sm == null) stickers.put(dk, sm = new HashMap<>());
                        final Integer prev = sm.get(doc.id);
                        sm.put(doc.id, prev == null ? 1 : prev + 1);
                        if (!stickerMeta.containsKey(doc.id)) {
                            String alt = null;
                            if (doc.attributes != null) {
                                for (TLRPC.DocumentAttribute a : doc.attributes) {
                                    if (a instanceof TLRPC.TL_documentAttributeSticker) {
                                        alt = a.alt;
                                        break;
                                    }
                                }
                            }
                            stickerMeta.put(doc.id, new StickerMetaEntry(alt, serializeDocument(doc)));
                        }
                    }
                } else if (MessageObject.isVoiceMessage(m)) {
                    t.voice++;
                    t.voiceSec += (int) Math.round(Math.max(0.0, MessageObject.getDocumentDuration(doc)));
                    p.voiceRound++;
                } else if (MessageObject.isRoundVideoMessage(m)) {
                    t.round++;
                    t.voiceSec += (int) Math.round(Math.max(0.0, MessageObject.getDocumentDuration(doc)));
                    p.voiceRound++;
                } else if (MessageObject.isGifMessage(m) || MessageObject.isNewGifMessage(m)) {
                    t.gifs++;
                    p.mediaSticker++;
                } else if (MessageObject.isVideoMessage(m)) {
                    t.videos++;
                    p.mediaSticker++;
                } else if (MessageObject.isMusicMessage(m)) {
                    t.music++;
                    recordMusicDocument(dk, year, doc);
                } else if (doc != null) {
                    t.files++;
                }
            } else if (media instanceof TLRPC.TL_messageMediaWebPage
                && media.webpage != null && !(media.webpage instanceof TLRPC.TL_webPageEmpty)) {
                hasLink = true;
            }
            if (!hasLink && m.entities != null) {
                for (TLRPC.MessageEntity e : m.entities) {
                    if (e instanceof TLRPC.TL_messageEntityUrl || e instanceof TLRPC.TL_messageEntityTextUrl) {
                        hasLink = true;
                        break;
                    }
                }
            }
            if (hasLink) t.links++;

            // Own written text (skip forwarded posts so vocabulary, emoji & highlights stay authentic)
            final String txt = m.message;
            if (!TextUtils.isEmpty(txt) && !isFwd) {
                recordTextTopics(dk, txt);
                final int len = txt.length();
                t.chars += len;
                p.chars += len;
                if (txt.indexOf('?') >= 0) {
                    t.questions++;
                    p.questions++;
                }
                if (txt.indexOf('!') >= 0) {
                    t.exclamations++;
                }
                if (LAUGH_RE.matcher(txt).find()) {
                    t.laughs++;
                    p.laughs++;
                }

                // Highlights for Memory Quiz & Year facts
                if (m.date > 0 && (hl.firstTs == 0 || m.date < hl.firstTs)) {
                    hl.firstTs = m.date;
                    hl.firstChat = title;
                    hl.firstText = snippet(txt, 110);
                }
                if (len > hl.longestLen && len >= 16) {
                    hl.longestLen = len;
                    hl.longestTs = m.date;
                    hl.longestChat = title;
                    hl.longestText = snippet(txt, 140);
                }

                // Full grapheme emoji extraction
                HashMap<String, Integer> em = emojis.get(dk);
                if (em == null) emojis.put(dk, em = new HashMap<>());
                collectEmojis(txt, em);

                // Significant words
                HashMap<String, Integer> wm = words.get(dk);
                if (wm == null) words.put(dk, wm = new HashMap<>());
                t.words += collectWords(txt, wm);
            }
        }
    }

    // ---- Atomic SQLite commits ----------------------------------------------------------------

    /** One persistent ID per authoritative coordinator run; clock rollback can never reuse a completed scan. */
    private long nextAuthoritativeScanId() {
        final SyncPermit permit = currentSyncPermit();
        if (permit == null) return 0L;
        if (permit.authoritativeScanId.get() > 0L) return permit.authoritativeScanId.get();
        synchronized (dbLock) {
            if (!isSyncWriteAllowedLocked()) return 0L;
            long previous = 0L;
            final SQLiteDatabase d = db();
            try (Cursor c = d.rawQuery("SELECT v FROM sync_meta WHERE k='last_authoritative_scan_id'", null)) {
                if (c.moveToFirst()) previous = Long.parseLong(c.getString(0));
            } catch (Throwable ignore) {}
            final long next = Math.max(System.currentTimeMillis(), previous + 1L);
            d.execSQL("INSERT OR REPLACE INTO sync_meta(k,v) VALUES('last_authoritative_scan_id',?)",
                new Object[]{String.valueOf(next)});
            permit.authoritativeScanId.compareAndSet(0L, next);
            return permit.authoritativeScanId.get();
        }
    }

    private static DayBucketStore newMessageBucket(long scanId) {
        final DayBucketStore acc = new DayBucketStore();
        acc.factScanId = scanId;
        return acc;
    }

    private boolean commitDeltaAndWatermark(DayBucketStore acc, int year, DialogTarget dt,
                                            int maxMid, int minMid, boolean backfillDone, YearHighlight hl) {
        boolean committed = false;
        final long dialogId = dt.dialogId;
        final boolean isOwnChannel = dt.isOwnChannel;
        synchronized (dbLock) {
            if (!isSyncWriteAllowedLocked()) return false;
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                insertCompactFactsInTx(d, acc);
                for (SavedDayDelta saved : acc.savedRows.values()) {
                    d.execSQL("INSERT OR IGNORE INTO daily_saved(day_key,year,item_count,forwards_count,media_count,chars,words) "
                        + "VALUES(?,?,0,0,0,0,0)", new Object[]{saved.dayKey, saved.year});
                    d.execSQL("UPDATE daily_saved SET item_count=item_count+?,forwards_count=forwards_count+?,"
                        + "media_count=media_count+?,chars=chars+?,words=words+? WHERE day_key=?",
                        new Object[]{saved.items, saved.forwards, saved.media, saved.chars, saved.words, saved.dayKey});
                }
                // 1. daily_totals
                for (Map.Entry<String, DayTotalDelta> e : acc.totals.entrySet()) {
                    final String dk = e.getKey();
                    final DayTotalDelta t = e.getValue();
                    int[] mergedHours = Arrays.copyOf(t.hours, 24);
                    try (Cursor c = d.rawQuery("SELECT hours_csv FROM daily_totals WHERE day_key = ?", new String[]{dk})) {
                        if (c.moveToFirst()) addHoursCsv(c.getString(0), mergedHours);
                    }
                    final String hcsv = formatHoursCsv(mergedHours);
                    d.execSQL(
                        "INSERT OR IGNORE INTO daily_totals(day_key,year,msg_count,chars,words,questions,exclamations,laughs,"
                            + "voice_cnt,round_cnt,voice_sec,stickers_cnt,photos_cnt,videos_cnt,gifs_cnt,files_cnt,"
                            + "music_cnt,links_cnt,forwards_cnt,replies_cnt,edited_cnt,hours_csv) "
                            + "VALUES(?,?,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,'')",
                        new Object[]{dk, t.year});
                    d.execSQL(
                        "UPDATE daily_totals SET "
                            + "msg_count=msg_count+?,"
                            + "chars=chars+?,"
                            + "words=words+?,"
                            + "questions=questions+?,"
                            + "exclamations=exclamations+?,"
                            + "laughs=laughs+?,"
                            + "voice_cnt=voice_cnt+?,"
                            + "round_cnt=round_cnt+?,"
                            + "voice_sec=voice_sec+?,"
                            + "stickers_cnt=stickers_cnt+?,"
                            + "photos_cnt=photos_cnt+?,"
                            + "videos_cnt=videos_cnt+?,"
                            + "gifs_cnt=gifs_cnt+?,"
                            + "files_cnt=files_cnt+?,"
                            + "music_cnt=music_cnt+?,"
                            + "links_cnt=links_cnt+?,"
                            + "forwards_cnt=forwards_cnt+?,"
                            + "replies_cnt=replies_cnt+?,"
                            + "edited_cnt=edited_cnt+?,"
                            + "hours_csv=? WHERE day_key=?",
                        new Object[]{t.msg, t.chars, t.words, t.questions, t.exclamations, t.laughs,
                            t.voice, t.round, t.voiceSec, t.stickers, t.photos, t.videos, t.gifs, t.files,
                            t.music, t.links, t.forwards, t.replies, t.edited, hcsv, dk});
                }

                // 2. daily_peers
                for (DayPeerDelta p : acc.peers.values()) {
                    final String nm = p.name != null ? p.name : "";
                    d.execSQL(
                        "INSERT OR IGNORE INTO daily_peers(day_key,year,dialog_id,is_group,name,msg_count,chars_sum,"
                            + "questions_cnt,laughs_cnt,voice_round_cnt,night_cnt,media_sticker_cnt,hours_mask) "
                            + "VALUES(?,?,?,?,?,0,0,0,0,0,0,0,0)",
                        new Object[]{p.dayKey, p.year, p.dialogId, p.isGroup ? 1 : 0, nm});
                    d.execSQL(
                        "UPDATE daily_peers SET "
                            + "name=CASE WHEN ?!='' THEN ? ELSE name END,"
                            + "msg_count=msg_count+?,"
                            + "chars_sum=chars_sum+?,"
                            + "questions_cnt=questions_cnt+?,"
                            + "laughs_cnt=laughs_cnt+?,"
                            + "voice_round_cnt=voice_round_cnt+?,"
                            + "night_cnt=night_cnt+?,"
                            + "media_sticker_cnt=media_sticker_cnt+?,"
                            + "hours_mask=(hours_mask | ?) WHERE day_key=? AND dialog_id=?",
                        new Object[]{nm, nm, p.msg, p.chars, p.questions, p.laughs, p.voiceRound,
                            p.night, p.mediaSticker, p.hoursMask, p.dayKey, p.dialogId});
                }

                // 3. daily_emoji
                for (Map.Entry<String, HashMap<String, Integer>> de : acc.emojis.entrySet()) {
                    final String dk = de.getKey();
                    for (Map.Entry<String, Integer> ee : de.getValue().entrySet()) {
                        d.execSQL(
                            "INSERT OR IGNORE INTO daily_emoji(day_key,year,emoji,cnt) VALUES(?,?,?,0)",
                            new Object[]{dk, year, ee.getKey()});
                        d.execSQL(
                            "UPDATE daily_emoji SET cnt=cnt+? WHERE day_key=? AND emoji=?",
                            new Object[]{ee.getValue(), dk, ee.getKey()});
                    }
                }

                // 4. sticker_meta & daily_stickers
                for (Map.Entry<Long, StickerMetaEntry> se : acc.stickerMeta.entrySet()) {
                    final ContentValues cv = new ContentValues(3);
                    cv.put("doc_id", se.getKey());
                    cv.put("alt_emoji", se.getValue().alt);
                    cv.put("doc_blob", se.getValue().blob);
                    d.insertWithOnConflict("sticker_meta", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
                }
                for (Map.Entry<String, HashMap<Long, Integer>> ds : acc.stickers.entrySet()) {
                    final String dk = ds.getKey();
                    for (Map.Entry<Long, Integer> se : ds.getValue().entrySet()) {
                        d.execSQL(
                            "INSERT OR IGNORE INTO daily_stickers(day_key,year,doc_id,cnt) VALUES(?,?,?,0)",
                            new Object[]{dk, year, se.getKey()});
                        d.execSQL(
                            "UPDATE daily_stickers SET cnt=cnt+? WHERE day_key=? AND doc_id=?",
                            new Object[]{se.getValue(), dk, se.getKey()});
                    }
                }

                // 5. daily_words (capped to top MAX_WORDS_PER_DAY_COMMIT per day)
                for (Map.Entry<String, HashMap<String, Integer>> dw : acc.words.entrySet()) {
                    final String dk = dw.getKey();
                    final HashMap<String, Integer> map = dw.getValue();
                    if (map.isEmpty()) continue;
                    final List<Map.Entry<String, Integer>> entries = new ArrayList<>(map.entrySet());
                    if (entries.size() > MAX_WORDS_PER_DAY_COMMIT) {
                        Collections.sort(entries, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
                    }
                    final int lim = Math.min(entries.size(), MAX_WORDS_PER_DAY_COMMIT);
                    for (int i = 0; i < lim; i++) {
                        final Map.Entry<String, Integer> we = entries.get(i);
                        d.execSQL(
                            "INSERT OR IGNORE INTO daily_words(day_key,year,word,cnt) VALUES(?,?,?,0)",
                            new Object[]{dk, year, we.getKey()});
                        d.execSQL(
                            "UPDATE daily_words SET cnt=cnt+? WHERE day_key=? AND word=?",
                            new Object[]{we.getValue(), dk, we.getKey()});
                    }
                }

                // 6. daily_own_channels
                for (DayOwnChDelta oc : acc.ownChannels.values()) {
                    final String title = oc.title != null ? oc.title : "";
                    final String bText = oc.bestText != null ? oc.bestText : "";
                    d.execSQL(
                        "INSERT OR IGNORE INTO daily_own_channels(day_key,year,dialog_id,title,post_count,views_sum,"
                            + "forwards_sum,reactions_sum,media_cnt,chars,words,best_post_id,best_post_views,"
                            + "best_post_reactions,best_post_text,best_post_date) "
                            + "VALUES(?,?,?,?,0,0,0,0,0,0,0,0,0,0,'',0)",
                        new Object[]{oc.dayKey, oc.year, oc.dialogId, title});
                    d.execSQL(
                        "UPDATE daily_own_channels SET "
                            + "title=CASE WHEN ?!='' THEN ? ELSE title END,"
                            + "post_count=post_count+?,"
                            + "views_sum=views_sum+?,"
                            + "forwards_sum=forwards_sum+?,"
                            + "reactions_sum=reactions_sum+?,"
                            + "media_cnt=media_cnt+?,"
                            + "chars=chars+?,"
                            + "words=words+? WHERE day_key=? AND dialog_id=?",
                        new Object[]{title, title, oc.posts, oc.views, oc.forwards, oc.reactions,
                            oc.media, oc.chars, oc.words, oc.dayKey, oc.dialogId});
                    if (oc.bestId > 0) {
                        final long score = oc.bestViews + oc.bestReacts * 12L;
                        d.execSQL(
                            "UPDATE daily_own_channels SET "
                                + "best_post_id=?,best_post_views=?,best_post_reactions=?,best_post_text=?,best_post_date=? "
                                + "WHERE day_key=? AND dialog_id=? AND (best_post_id=0 OR ?>(best_post_views+best_post_reactions*12))",
                            new Object[]{oc.bestId, oc.bestViews, oc.bestReacts, bText, oc.bestDate,
                                oc.dayKey, oc.dialogId, score});
                    }
                }

                // 7. daily_fav_channels
                insertFavChannelsInTx(d, acc);

                // 8. year_highlights
                if (hl != null && (hl.firstTs > 0 || hl.longestLen > 0)) {
                    d.execSQL(
                        "INSERT OR IGNORE INTO year_highlights(year,first_ts,first_chat,first_text,longest_len,longest_ts,longest_chat,longest_text) "
                            + "VALUES(?,0,'','',0,0,'','')",
                        new Object[]{year});
                    if (hl.firstTs > 0) {
                        d.execSQL(
                            "UPDATE year_highlights SET first_ts=?,first_chat=?,first_text=? "
                                + "WHERE year=? AND (first_ts=0 OR ?<first_ts)",
                            new Object[]{hl.firstTs, hl.firstChat != null ? hl.firstChat : "",
                                hl.firstText != null ? hl.firstText : "", year, hl.firstTs});
                    }
                    if (hl.longestLen > 0) {
                        d.execSQL(
                            "UPDATE year_highlights SET longest_len=?,longest_ts=?,longest_chat=?,longest_text=? "
                                + "WHERE year=? AND ?>longest_len",
                            new Object[]{hl.longestLen, hl.longestTs,
                                hl.longestChat != null ? hl.longestChat : "",
                                hl.longestText != null ? hl.longestText : "", year, hl.longestLen});
                    }
                }

                // 8b. daily_topics (semantic interest counts + sample user words)
                for (Map.Entry<String, HashMap<String, Integer>> dtEntry : acc.topics.entrySet()) {
                    final String dk = dtEntry.getKey();
                    final HashMap<String, java.util.LinkedHashSet<String>> daySamples = acc.topicSamples.get(dk);
                    for (Map.Entry<String, Integer> te : dtEntry.getValue().entrySet()) {
                        final String topicId = te.getKey();
                        final int cnt = te.getValue();
                        String sampleCsv = "";
                        if (daySamples != null) {
                            final java.util.LinkedHashSet<String> sset = daySamples.get(topicId);
                            if (sset != null && !sset.isEmpty()) {
                                final StringBuilder sb = new StringBuilder();
                                for (String sw : sset) {
                                    if (sb.length() > 0) sb.append(',');
                                    sb.append(sw);
                                }
                                sampleCsv = sb.toString();
                            }
                        }
                        d.execSQL(
                            "INSERT OR IGNORE INTO daily_topics(day_key,year,topic_id,sample_words,cnt) VALUES(?,?,?,'',0)",
                            new Object[]{dk, year, topicId});
                        d.execSQL(
                            "UPDATE daily_topics SET cnt=cnt+?,"
                                + "sample_words=CASE WHEN sample_words='' THEN ? ELSE sample_words END "
                                + "WHERE day_key=? AND topic_id=?",
                            new Object[]{cnt, sampleCsv, dk, topicId});
                    }
                }

                // 8c. daily_music (chat audio shares with exact day_key)
                for (DayMusicDelta md : acc.musicRows.values()) {
                    d.execSQL(
                        "INSERT OR IGNORE INTO daily_music(day_key,year,source_type,track_key,doc_id,title,artist,genre,duration_sec,cnt) "
                            + "VALUES(?,?,?,?,?,?,?,'',?,0)",
                        new Object[]{md.dayKey, md.year, md.sourceType, md.trackKey, md.docId,
                            md.title != null ? md.title : "", md.artist != null ? md.artist : "", md.durationSec});
                    d.execSQL(
                        "UPDATE daily_music SET cnt=cnt+? WHERE day_key=? AND source_type=? AND track_key=?",
                        new Object[]{md.cnt, md.dayKey, md.sourceType, md.trackKey});
                }

                // 8d. daily_artist_mentions (bands/artists mentioned in user's own text messages)
                for (Map.Entry<String, HashMap<String, Integer>> amEntry : acc.artistMentions.entrySet()) {
                    final String dk = amEntry.getKey();
                    for (Map.Entry<String, Integer> ae : amEntry.getValue().entrySet()) {
                        final String disp = ae.getKey();
                        final String aKey = IosgramWrappedMusic.normalizeArtistKey(disp);
                        final int cnt = ae.getValue();
                        if (!aKey.isEmpty() && cnt > 0) {
                            d.execSQL(
                                "INSERT OR IGNORE INTO daily_artist_mentions(day_key,year,artist_key,display_name,cnt) VALUES(?,?,?,?,0)",
                                new Object[]{dk, year, aKey, disp});
                            d.execSQL(
                                "UPDATE daily_artist_mentions SET cnt=cnt+?, display_name=CASE WHEN display_name='' THEN ? ELSE display_name END "
                                    + "WHERE day_key=? AND artist_key=?",
                                new Object[]{cnt, disp, dk, aKey});
                        }
                    }
                }

                // 9. dialog_watermarks
                final long nowSec = System.currentTimeMillis() / 1000L;
                d.execSQL(
                    "INSERT OR IGNORE INTO dialog_watermarks(year,dialog_id,is_own_channel,max_mid,min_mid,backfill_done,last_sync_ts) "
                        + "VALUES(?,?,?,?,?,?,?)",
                    new Object[]{year, dialogId, isOwnChannel ? 1 : 0, maxMid, minMid, backfillDone ? 1 : 0, nowSec});
                d.execSQL(
                    "UPDATE dialog_watermarks SET "
                        + "max_mid=MAX(max_mid,?),"
                        + "min_mid=CASE WHEN min_mid=0 THEN ? WHEN ?=0 THEN min_mid ELSE MIN(min_mid,?) END,"
                        + "backfill_done=MAX(backfill_done,?),"
                        + "scan_id=CASE WHEN ?!=0 THEN 0 WHEN ?>0 THEN ? ELSE scan_id END,"
                        + "last_sync_ts=? WHERE year=? AND dialog_id=?",
                    new Object[]{maxMid, minMid, minMid, minMid, backfillDone ? 1 : 0,
                        backfillDone ? 1 : 0, acc.factScanId, acc.factScanId, nowSec, year, dialogId});

                insertDialogIntervalInTx(d, year, dialogId, Math.max(1, minMid), Math.max(1, maxMid), backfillDone ? "complete" : "covered");
                if (backfillDone && acc.factScanId > 0L) {
                    final String yearStart = String.format(Locale.US, "%04d-01-01", year);
                    final String yearEnd = String.format(Locale.US, "%04d-12-31", year);
                    // A completed year walk proves absence only up to its initial/newest observed MID.
                    // Live handlers may concurrently append a newer MID after the last network page.
                    final boolean emptyDialogWalk = dt.topMessage <= 0 && acc.messageFacts.isEmpty() && acc.channelPosts.isEmpty();
                    final int coveredMaxMid = emptyDialogWalk ? Integer.MAX_VALUE : Math.max(1, maxMid);
                    d.execSQL("UPDATE message_facts SET deleted=1 WHERE dialog_id=? "
                        + "AND local_day>=? AND local_day<=? AND mid BETWEEN 1 AND ? AND last_seen_scan<>?",
                        new Object[]{dialogId, yearStart, yearEnd, coveredMaxMid, acc.factScanId});
                    if (isOwnChannel) {
                        d.execSQL("UPDATE channel_post_facts SET deleted=1,updated_at=? WHERE dialog_id=? "
                            + "AND day_key>=? AND day_key<=? AND mid BETWEEN 1 AND ? AND last_seen_scan<>?",
                            new Object[]{System.currentTimeMillis(), dialogId, yearStart, yearEnd, coveredMaxMid, acc.factScanId});
                    }
                }
                if (backfillDone && isOwnChannel) {
                    rebuildOwnChannelYearInTx(d, year, dt, null, timeZoneIdForYear(year));
                    d.execSQL("INSERT OR REPLACE INTO sync_meta(k,v) VALUES(?,?)", new Object[]{"ch_reconcile_" + year + "_" + dialogId, String.valueOf(nowSec)});
                    d.execSQL("INSERT OR REPLACE INTO sync_meta(k,v) VALUES(?,?)", new Object[]{"ch_reconcile_state_" + year + "_" + dialogId, "complete"});
                }
                d.setTransactionSuccessful();
                dataRevision.incrementAndGet();
                committed = true;
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                d.endTransaction();
            }
        }
        return committed;
    }

    private void insertCompactFactsInTx(SQLiteDatabase d, DayBucketStore acc) {
        final SyncPermit permit = currentSyncPermit();
        final boolean authoritativeWalk = permit != null && permit.authoritativeFactsRebuild;
        for (MessageFactRow f : acc.messageFacts.values()) {
            d.execSQL("INSERT OR IGNORE INTO message_facts(dialog_id,mid,ts_utc,tz_offset_min,direction,peer_id,kind,"
                + "char_count,word_count,reply_to_mid,thread_id,flags,edit_date,is_protected,fact_version,local_day,last_seen_scan,deleted) "
                + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,1,?,?,0)",
                new Object[]{f.dialogId, f.mid, f.ts, f.tzOffset, f.direction, f.peerId, f.kind, f.chars, f.words,
                    f.replyTo, f.threadId, f.flags, f.editDate, f.protectedContent ? 1 : 0, f.dayKey, f.scanId});
            d.execSQL("UPDATE message_facts SET ts_utc=?,tz_offset_min=?,direction=?,peer_id=?,kind=?,char_count=?,word_count=?,"
                + "reply_to_mid=?,thread_id=?,flags=?,edit_date=?,is_protected=?,local_day=?,"
                + "last_seen_scan=CASE WHEN ?>0 THEN ? ELSE last_seen_scan END"
                + (authoritativeWalk || f.scanId > 0L ? ",deleted=0" : "") + " WHERE dialog_id=? AND mid=?",
                new Object[]{f.ts, f.tzOffset, f.direction, f.peerId, f.kind, f.chars, f.words, f.replyTo, f.threadId,
                    f.flags, f.editDate, f.protectedContent ? 1 : 0, f.dayKey, f.scanId, f.scanId, f.dialogId, f.mid});
        }
        for (CallFactRow call : acc.callRows.values()) {
            final long introducedAt = System.currentTimeMillis();
            d.execSQL("INSERT OR IGNORE INTO call_facts(dialog_id,mid,ts_utc,day_key,direction,duration_sec,video,reason,"
                + "tz_offset_min,collector_introduced_at,last_seen_scan,deleted) VALUES(?,?,?,?,?,?,?,?,?,?,?,0)",
                new Object[]{call.dialogId, call.mid, call.ts, call.dayKey, call.direction, call.durationSec,
                    call.video ? 1 : 0, call.reason, call.tzOffset, introducedAt, call.scanId});
            d.execSQL("UPDATE call_facts SET ts_utc=?,day_key=?,direction=?,duration_sec=?,video=?,reason=?,tz_offset_min=?,"
                + "last_seen_scan=CASE WHEN ?>0 THEN ? ELSE last_seen_scan END"
                + (authoritativeWalk || call.scanId > 0L ? ",deleted=0" : "") + " WHERE dialog_id=? AND mid=?",
                new Object[]{call.ts, call.dayKey, call.direction, call.durationSec, call.video ? 1 : 0,
                    call.reason, call.tzOffset, call.scanId, call.scanId, call.dialogId, call.mid});
        }
        final long now = System.currentTimeMillis();
        for (ChannelPostRow p : acc.channelPosts.values()) {
            d.execSQL("INSERT OR IGNORE INTO channel_post_facts(dialog_id,mid,ts_utc,day_key,hour,tz_offset_min,kind,"
                + "views,forwards,reactions,comments,chars,words,media,poll,text,reactions_csv,is_protected,collector_introduced_at,updated_at,last_seen_scan) "
                + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                new Object[]{p.dialogId, p.mid, p.ts, p.dayKey, p.hour, p.tzOffset, p.kind, p.views, p.forwards,
                    p.reactions, p.comments, p.chars, p.words, p.media ? 1 : 0, p.poll ? 1 : 0, p.text,
                    p.reactionsCsv, p.protectedContent ? 1 : 0, now, now, p.scanId});
            d.execSQL("UPDATE channel_post_facts SET ts_utc=?,day_key=?,hour=?,tz_offset_min=?,kind=?,views=?,forwards=?,"
                + "reactions=?,comments=?,chars=?,words=?,media=?,poll=?,text=?,reactions_csv=?,is_protected=?,updated_at=?,"
                + "last_seen_scan=CASE WHEN ?>0 THEN ? ELSE last_seen_scan END "
                + (authoritativeWalk || p.scanId > 0L ? ",deleted=0 " : "") + "WHERE dialog_id=? AND mid=?",
                new Object[]{p.ts, p.dayKey, p.hour, p.tzOffset, p.kind, p.views, p.forwards, p.reactions, p.comments,
                    p.chars, p.words, p.media ? 1 : 0, p.poll ? 1 : 0, p.text, p.reactionsCsv, p.protectedContent ? 1 : 0,
                    now, p.scanId, p.scanId, p.dialogId, p.mid});
            insertSnapshotObservationInTx(d, p, now, "24h", 86_400, 8 * 86_400);
            insertSnapshotObservationInTx(d, p, now, "7d", 604_800, 37 * 86_400);
        }
    }

    private static void insertSnapshotObservationInTx(SQLiteDatabase d, ChannelPostRow p, long nowMs,
                                                       String bucket, int targetSec, int latestAgeSec) {
        if (p.ageSec < targetSec || p.ageSec > latestAgeSec) return;
        d.execSQL("INSERT OR IGNORE INTO channel_post_snapshots(dialog_id,mid,bucket,captured_at,age_sec,views,forwards,reactions,comments) "
            + "VALUES(?,?,?,?,?,?,?,?,?)", new Object[]{p.dialogId, p.mid, bucket, nowMs / 1000L, p.ageSec,
            p.views, p.forwards, p.reactions, p.comments});
        d.execSQL("UPDATE channel_post_snapshots SET captured_at=?,age_sec=?,views=?,forwards=?,reactions=?,comments=? "
            + "WHERE dialog_id=? AND mid=? AND bucket=? AND ABS(age_sec-?)>ABS(?-?)",
            new Object[]{nowMs / 1000L, p.ageSec, p.views, p.forwards, p.reactions, p.comments,
                p.dialogId, p.mid, bucket, targetSec, p.ageSec, targetSec});
    }

    private static void insertFavChannelsInTx(SQLiteDatabase d, DayBucketStore acc) {
        for (DayFavChDelta fc : acc.favChannels.values()) {
            final String title = fc.title != null ? fc.title : "";
            d.execSQL(
                "INSERT OR IGNORE INTO daily_fav_channels(day_key,year,channel_id,title,fwd_cnt,comment_cnt,reaction_cnt) "
                    + "VALUES(?,?,?,?,0,0,0)",
                new Object[]{fc.dayKey, fc.year, fc.channelId, title});
            d.execSQL(
                "UPDATE daily_fav_channels SET "
                    + "title=CASE WHEN ?!='' THEN ? ELSE title END,"
                    + "fwd_cnt=fwd_cnt+?,"
                    + "comment_cnt=comment_cnt+?,"
                    + "reaction_cnt=reaction_cnt+? WHERE day_key=? AND channel_id=?",
                new Object[]{title, title, fc.fwd, fc.comment, fc.reaction, fc.dayKey, fc.channelId});
        }
    }

    // ---- Text, emoji & CSV helpers ------------------------------------------------------------

    private static void addHoursCsv(String csv, int[] out24) {
        if (csv == null || csv.isEmpty()) return;
        int idx = 0, val = 0;
        for (int i = 0, n = csv.length(); i <= n && idx < 24; i++) {
            final char ch = i < n ? csv.charAt(i) : ',';
            if (ch == ',') {
                out24[idx++] += val;
                val = 0;
            } else if (ch >= '0' && ch <= '9') {
                val = val * 10 + (ch - '0');
            }
        }
    }

    private static String formatHoursCsv(int[] h24) {
        final StringBuilder sb = new StringBuilder(64);
        for (int i = 0; i < 24; i++) {
            if (i > 0) sb.append(',');
            sb.append(h24[i]);
        }
        return sb.toString();
    }

    private static int messageKindCode(TLRPC.Message m) {
        if (m == null) return 0;
        TLRPC.MessageMedia media = MessageObject.getMedia(m);
        if (media instanceof TLRPC.TL_messageMediaPoll) return 9;
        if (MessageObject.isVoiceMessage(m)) return 3;
        if (MessageObject.isRoundVideoMessage(m)) return 4;
        if (MessageObject.isStickerMessage(m) || MessageObject.isAnimatedStickerMessage(m)) return 5;
        if (MessageObject.isGifMessage(m) || MessageObject.isNewGifMessage(m)) return 6;
        if (MessageObject.isVideoMessage(m)) return 7;
        if (MessageObject.isMusicMessage(m)) return 8;
        if (media instanceof TLRPC.TL_messageMediaPhoto) return 2;
        if (media instanceof TLRPC.TL_messageMediaDocument) return 10;
        return 1;
    }

    private static String reactionCsv(TLRPC.Message m) {
        if (m == null || m.reactions == null || m.reactions.results == null) return "";
        StringBuilder out = new StringBuilder();
        for (TLRPC.ReactionCount rc : m.reactions.results) {
            if (rc == null || rc.count <= 0 || rc.reaction == null) continue;
            String key = null;
            if (rc.reaction instanceof TLRPC.TL_reactionEmoji) key = ((TLRPC.TL_reactionEmoji) rc.reaction).emoticon;
            else if (rc.reaction instanceof TLRPC.TL_reactionCustomEmoji) key = "custom:" + ((TLRPC.TL_reactionCustomEmoji) rc.reaction).document_id;
            if (TextUtils.isEmpty(key)) continue;
            if (out.length() > 0) out.append(',');
            out.append(key.replace(",", "")).append(':').append(rc.count);
            if (out.length() > 500) break;
        }
        return out.toString();
    }

    private static String snippet(String s, int maxLen) {
        if (TextUtils.isEmpty(s)) return "";
        final String flat = s.replace('\n', ' ').replace('\r', ' ').replaceAll("\\s+", " ").trim();
        if (flat.length() <= maxLen) return flat;
        return flat.substring(0, maxLen - 1).trim() + "…";
    }

    private static int countSimpleWords(String text) {
        int count = 0;
        boolean inWord = false;
        for (int i = 0, n = text.length(); i < n; i++) {
            final boolean isL = Character.isLetterOrDigit(text.charAt(i));
            if (isL && !inWord) {
                count++;
                inWord = true;
            } else if (!isL) {
                inWord = false;
            }
        }
        return count;
    }

    private static int collectWords(String text, HashMap<String, Integer> map) {
        final String clean = URL_RE.matcher(text).replaceAll(" ").toLowerCase(Locale.ROOT).replace('ё', 'е');
        final StringBuilder sb = new StringBuilder();
        int totalWords = 0;
        for (int i = 0, n = clean.length(); i <= n; i++) {
            final char ch = i < n ? clean.charAt(i) : ' ';
            if (Character.isLetter(ch) || ch == '\'' || ch == '’' || (ch == '-' && sb.length() > 0)) {
                sb.append(ch == '’' ? '\'' : ch);
            } else {
                if (sb.length() > 0) {
                    String w = sb.toString();
                    while (w.endsWith("-") || w.endsWith("'")) w = w.substring(0, w.length() - 1);
                    while (w.startsWith("'")) w = w.substring(1);
                    if (!w.isEmpty()) {
                        totalWords++;
                        if (w.length() >= 3 && w.length() <= 32 && !IosgramStatsWords.isStopWord(w)) {
                            final Integer prev = map.get(w);
                            map.put(w, prev == null ? 1 : prev + 1);
                        }
                    }
                    sb.setLength(0);
                }
            }
        }
        return totalWords;
    }

    /** Full Unicode grapheme emoji scanner (handles flags, skin tones, ZWJ sequences, keycaps, BMP+FE0F). */
    public static void collectEmojis(String s, HashMap<String, Integer> map) {
        if (s == null || s.isEmpty()) return;
        final int len = s.length();
        for (int i = 0; i < len; ) {
            final int cp = s.codePointAt(i);
            final int cc = Character.charCount(cp);
            if (isRegionalIndicator(cp) && i + cc < len) {
                final int next = s.codePointAt(i + cc);
                if (isRegionalIndicator(next)) {
                    final int end = i + cc + Character.charCount(next);
                    final String em = s.substring(i, end);
                    final Integer prev = map.get(em);
                    map.put(em, prev == null ? 1 : prev + 1);
                    i = end;
                    continue;
                }
            }
            if (isEmojiStart(cp) && !isSkinTone(cp)) {
                int end = i + cc;
                boolean hasVs = false;
                while (end < len) {
                    final int next = s.codePointAt(end);
                    final int ncc = Character.charCount(next);
                    if (next == 0xFE0F || next == 0xFE0E) {
                        hasVs = true;
                        end += ncc;
                    } else if (isSkinTone(next) || next == 0x20E3) {
                        end += ncc;
                    } else if (next == 0x200D && end + ncc < len) {
                        end += ncc;
                        final int joined = s.codePointAt(end);
                        end += Character.charCount(joined);
                    } else {
                        break;
                    }
                }
                String em = s.substring(i, end);
                if (!hasVs && end == i + cc && cp <= 0x3299) {
                    em = em + "\uFE0F";
                }
                if (!IosgramDialogStats.isTextSymbol(em)) {
                    final Integer prev = map.get(em);
                    map.put(em, prev == null ? 1 : prev + 1);
                }
                i = end;
                continue;
            }
            i += cc;
        }
    }

    private static boolean isRegionalIndicator(int cp) {
        return cp >= 0x1F1E6 && cp <= 0x1F1FF;
    }

    private static boolean isSkinTone(int cp) {
        return cp >= 0x1F3FB && cp <= 0x1F3FF;
    }

    private static boolean isEmojiStart(int cp) {
        return (cp >= 0x1F300 && cp <= 0x1FAFF)
            || (cp >= 0x2600 && cp <= 0x27BF)
            || (cp >= 0x231A && cp <= 0x23FA)
            || cp == 0x2B50 || cp == 0x2B55 || cp == 0x203C || cp == 0x2049
            || cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299;
    }

    // ---- SQLiteOpenHelper ---------------------------------------------------------------------

    private static final class DbHelper extends SQLiteOpenHelper {
        DbHelper(String fullPath) {
            super(ApplicationLoader.applicationContext, fullPath, null, DB_VERSION);
        }

        @Override
        public void onConfigure(SQLiteDatabase db) {
            super.onConfigure(db);
            try {
                db.enableWriteAheadLogging();
                db.execSQL("PRAGMA synchronous=NORMAL");
                db.execSQL("PRAGMA temp_store=MEMORY");
            } catch (Throwable ignore) {}
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS daily_totals("
                    + "day_key TEXT PRIMARY KEY, year INTEGER NOT NULL, "
                    + "msg_count INTEGER DEFAULT 0, chars INTEGER DEFAULT 0, words INTEGER DEFAULT 0, "
                    + "questions INTEGER DEFAULT 0, exclamations INTEGER DEFAULT 0, laughs INTEGER DEFAULT 0, "
                    + "voice_cnt INTEGER DEFAULT 0, round_cnt INTEGER DEFAULT 0, voice_sec INTEGER DEFAULT 0, "
                    + "stickers_cnt INTEGER DEFAULT 0, photos_cnt INTEGER DEFAULT 0, videos_cnt INTEGER DEFAULT 0, "
                    + "gifs_cnt INTEGER DEFAULT 0, files_cnt INTEGER DEFAULT 0, music_cnt INTEGER DEFAULT 0, "
                    + "links_cnt INTEGER DEFAULT 0, forwards_cnt INTEGER DEFAULT 0, replies_cnt INTEGER DEFAULT 0, "
                    + "edited_cnt INTEGER DEFAULT 0, hours_csv TEXT DEFAULT '')");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_dt_year ON daily_totals(year)");
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_saved("
                + "day_key TEXT PRIMARY KEY, year INTEGER NOT NULL, item_count INTEGER DEFAULT 0, "
                + "forwards_count INTEGER DEFAULT 0, media_count INTEGER DEFAULT 0, "
                + "chars INTEGER DEFAULT 0, words INTEGER DEFAULT 0)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_saved_year ON daily_saved(year)");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS daily_peers("
                    + "day_key TEXT NOT NULL, year INTEGER NOT NULL, dialog_id INTEGER NOT NULL, "
                    + "is_group INTEGER DEFAULT 0, name TEXT DEFAULT '', "
                    + "msg_count INTEGER DEFAULT 0, chars_sum INTEGER DEFAULT 0, "
                    + "questions_cnt INTEGER DEFAULT 0, laughs_cnt INTEGER DEFAULT 0, "
                    + "voice_round_cnt INTEGER DEFAULT 0, night_cnt INTEGER DEFAULT 0, "
                    + "media_sticker_cnt INTEGER DEFAULT 0, hours_mask INTEGER DEFAULT 0, "
                    + "PRIMARY KEY(day_key, dialog_id))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_dp_year ON daily_peers(year)");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS peer_balance("
                    + "year INTEGER NOT NULL, dialog_id INTEGER NOT NULL, "
                    + "total_in_dialog INTEGER DEFAULT 0, updated_ts INTEGER DEFAULT 0, "
                    + "PRIMARY KEY(year, dialog_id))");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS daily_emoji("
                    + "day_key TEXT NOT NULL, year INTEGER NOT NULL, emoji TEXT NOT NULL, cnt INTEGER DEFAULT 0, "
                    + "PRIMARY KEY(day_key, emoji))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_de_year ON daily_emoji(year)");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS sticker_meta("
                    + "doc_id INTEGER PRIMARY KEY, alt_emoji TEXT, doc_blob BLOB)");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS daily_stickers("
                    + "day_key TEXT NOT NULL, year INTEGER NOT NULL, doc_id INTEGER NOT NULL, cnt INTEGER DEFAULT 0, "
                    + "PRIMARY KEY(day_key, doc_id))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_ds_year ON daily_stickers(year)");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS daily_words("
                    + "day_key TEXT NOT NULL, year INTEGER NOT NULL, word TEXT NOT NULL, cnt INTEGER DEFAULT 0, "
                    + "PRIMARY KEY(day_key, word))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_dw_year ON daily_words(year)");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS daily_own_channels("
                    + "day_key TEXT NOT NULL, year INTEGER NOT NULL, dialog_id INTEGER NOT NULL, "
                    + "title TEXT DEFAULT '', post_count INTEGER DEFAULT 0, views_sum INTEGER DEFAULT 0, "
                    + "forwards_sum INTEGER DEFAULT 0, reactions_sum INTEGER DEFAULT 0, media_cnt INTEGER DEFAULT 0, "
                    + "chars INTEGER DEFAULT 0, words INTEGER DEFAULT 0, "
                    + "best_post_id INTEGER DEFAULT 0, best_post_views INTEGER DEFAULT 0, "
                    + "best_post_reactions INTEGER DEFAULT 0, best_post_text TEXT DEFAULT '', best_post_date INTEGER DEFAULT 0, "
                    + "PRIMARY KEY(day_key, dialog_id))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_doc_year ON daily_own_channels(year)");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS daily_fav_channels("
                    + "day_key TEXT NOT NULL, year INTEGER NOT NULL, channel_id INTEGER NOT NULL, "
                    + "title TEXT DEFAULT '', fwd_cnt INTEGER DEFAULT 0, comment_cnt INTEGER DEFAULT 0, "
                    + "reaction_cnt INTEGER DEFAULT 0, PRIMARY KEY(day_key, channel_id))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_dfc_year ON daily_fav_channels(year)");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS year_highlights("
                    + "year INTEGER PRIMARY KEY, first_ts INTEGER DEFAULT 0, first_chat TEXT DEFAULT '', "
                    + "first_text TEXT DEFAULT '', longest_len INTEGER DEFAULT 0, longest_ts INTEGER DEFAULT 0, "
                    + "longest_chat TEXT DEFAULT '', longest_text TEXT DEFAULT '')");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS dialog_watermarks("
                    + "year INTEGER NOT NULL, dialog_id INTEGER NOT NULL, is_own_channel INTEGER DEFAULT 0, "
                    + "max_mid INTEGER DEFAULT 0, min_mid INTEGER DEFAULT 0, backfill_done INTEGER DEFAULT 0, "
                    + "last_sync_ts INTEGER DEFAULT 0, facts_version INTEGER DEFAULT 2, facts_offset_mid INTEGER DEFAULT 0, scan_id INTEGER DEFAULT 0, PRIMARY KEY(year, dialog_id))");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS daily_topics("
                    + "day_key TEXT NOT NULL, year INTEGER NOT NULL, topic_id TEXT NOT NULL, "
                    + "sample_words TEXT DEFAULT '', cnt INTEGER DEFAULT 0, "
                    + "PRIMARY KEY(day_key, topic_id))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_dtop_year ON daily_topics(year)");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS daily_music("
                    + "day_key TEXT NOT NULL, year INTEGER NOT NULL, source_type INTEGER NOT NULL, "
                    + "track_key TEXT NOT NULL, doc_id INTEGER DEFAULT 0, title TEXT DEFAULT '', "
                    + "artist TEXT DEFAULT '', genre TEXT DEFAULT '', duration_sec INTEGER DEFAULT 0, "
                    + "cnt INTEGER DEFAULT 0, PRIMARY KEY(day_key, source_type, track_key))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_dmus_year ON daily_music(year)");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS profile_music_cache("
                    + "year INTEGER NOT NULL, idx INTEGER NOT NULL, doc_id INTEGER DEFAULT 0, "
                    + "title TEXT DEFAULT '', artist TEXT DEFAULT '', genre TEXT DEFAULT '', "
                    + "duration_sec INTEGER DEFAULT 0, date_sec INTEGER DEFAULT 0, updated_at INTEGER DEFAULT 0, "
                    + "PRIMARY KEY(year, idx))");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS daily_artist_mentions("
                    + "day_key TEXT NOT NULL, year INTEGER NOT NULL, artist_key TEXT NOT NULL, "
                    + "display_name TEXT DEFAULT '', cnt INTEGER DEFAULT 0, "
                    + "PRIMARY KEY(day_key, artist_key))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_dam_year ON daily_artist_mentions(year)");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS artist_genre_cache("
                    + "artist_key TEXT PRIMARY KEY, genre TEXT DEFAULT '', updated_at INTEGER DEFAULT 0)");

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS pair_watermarks("
                    + "year INTEGER NOT NULL, dialog_id INTEGER NOT NULL, max_mid INTEGER DEFAULT 0, "
                    + "min_mid INTEGER DEFAULT 0, backfill_done INTEGER DEFAULT 0, last_sync_ts INTEGER DEFAULT 0, "
                    + "PRIMARY KEY(year, dialog_id))");
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS pair_results("
                    + "year INTEGER NOT NULL, dialog_id INTEGER NOT NULL, algorithm_version INTEGER NOT NULL, "
                    + "result_json TEXT NOT NULL, semantic_sampled INTEGER DEFAULT 0, scanned_messages INTEGER DEFAULT 0, "
                    + "sampled_messages INTEGER DEFAULT 0, updated_at INTEGER DEFAULT 0, PRIMARY KEY(year, dialog_id))");
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS ai_manifests("
                    + "digest_hash TEXT PRIMARY KEY, year INTEGER DEFAULT 0, request_kind TEXT DEFAULT '', "
                    + "model TEXT DEFAULT '', json TEXT NOT NULL, created_at INTEGER DEFAULT 0)");
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS deck_manifests("
                    + "deck_key TEXT PRIMARY KEY, year INTEGER DEFAULT 0, json TEXT NOT NULL, updated_at INTEGER DEFAULT 0)");
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS visual_assets("
                    + "asset_key TEXT PRIMARY KEY, json TEXT NOT NULL, created_at INTEGER DEFAULT 0)");

            db.execSQL("CREATE TABLE IF NOT EXISTS music_listen_sessions("
                + "session_id TEXT PRIMARY KEY, track_key TEXT NOT NULL, doc_id INTEGER DEFAULT 0, "
                + "title TEXT DEFAULT '', artist TEXT DEFAULT '', duration_sec INTEGER DEFAULT 0, "
                + "playback_origin TEXT NOT NULL, qualified_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, "
                + "listened_ms INTEGER DEFAULT 0, play_recorded INTEGER DEFAULT 0, last_listen_day TEXT DEFAULT '')");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_mls_qualified ON music_listen_sessions(qualified_at)");
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_track_listens("
                + "day_key TEXT NOT NULL, year INTEGER NOT NULL, track_key TEXT NOT NULL, doc_id INTEGER DEFAULT 0, "
                + "plays INTEGER DEFAULT 0, listened_ms INTEGER DEFAULT 0, PRIMARY KEY(day_key, track_key))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_dtl_year ON daily_track_listens(year)");

            db.execSQL("CREATE TABLE IF NOT EXISTS message_facts("
                + "dialog_id INTEGER NOT NULL, mid INTEGER NOT NULL, ts_utc INTEGER NOT NULL, tz_offset_min INTEGER NOT NULL, "
                + "direction INTEGER NOT NULL, peer_id INTEGER NOT NULL, kind INTEGER NOT NULL, char_count INTEGER DEFAULT 0, "
                + "word_count INTEGER DEFAULT 0, reply_to_mid INTEGER DEFAULT 0, thread_id INTEGER DEFAULT 0, flags INTEGER DEFAULT 0, "
                + "edit_date INTEGER DEFAULT 0, is_protected INTEGER DEFAULT 0, fact_version INTEGER DEFAULT 1, "
                + "local_day TEXT DEFAULT '', deleted INTEGER DEFAULT 0, last_seen_scan INTEGER DEFAULT 0, PRIMARY KEY(dialog_id,mid))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_mf_day ON message_facts(local_day,dialog_id) WHERE deleted=0");
            db.execSQL("CREATE TABLE IF NOT EXISTS channel_post_facts("
                + "dialog_id INTEGER NOT NULL, mid INTEGER NOT NULL, ts_utc INTEGER NOT NULL, day_key TEXT NOT NULL, "
                + "hour INTEGER NOT NULL, tz_offset_min INTEGER NOT NULL, kind INTEGER NOT NULL, views INTEGER DEFAULT 0, "
                + "forwards INTEGER DEFAULT 0, reactions INTEGER DEFAULT 0, comments INTEGER DEFAULT 0, chars INTEGER DEFAULT 0, "
                + "words INTEGER DEFAULT 0, media INTEGER DEFAULT 0, poll INTEGER DEFAULT 0, text TEXT DEFAULT '', "
                + "reactions_csv TEXT DEFAULT '', is_protected INTEGER DEFAULT 0, collector_introduced_at INTEGER NOT NULL, "
                + "updated_at INTEGER NOT NULL, deleted INTEGER DEFAULT 0, last_seen_scan INTEGER DEFAULT 0, PRIMARY KEY(dialog_id,mid))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_cpf_day ON channel_post_facts(dialog_id,day_key) WHERE deleted=0");
            db.execSQL("CREATE TABLE IF NOT EXISTS channel_post_snapshots("
                + "dialog_id INTEGER NOT NULL, mid INTEGER NOT NULL, bucket TEXT NOT NULL, captured_at INTEGER NOT NULL, "
                + "age_sec INTEGER NOT NULL, views INTEGER DEFAULT 0, forwards INTEGER DEFAULT 0, reactions INTEGER DEFAULT 0, "
                + "comments INTEGER DEFAULT 0, PRIMARY KEY(dialog_id,mid,bucket))");
            db.execSQL("CREATE TABLE IF NOT EXISTS dialog_intervals("
                + "year INTEGER NOT NULL, dialog_id INTEGER NOT NULL, min_mid INTEGER NOT NULL, max_mid INTEGER NOT NULL, "
                + "state TEXT NOT NULL, resume_after INTEGER DEFAULT 0, updated_at INTEGER NOT NULL, "
                + "PRIMARY KEY(year,dialog_id,min_mid,max_mid))");
            db.execSQL("CREATE TABLE IF NOT EXISTS dirty_ranges("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, dialog_id INTEGER NOT NULL, year INTEGER NOT NULL, min_mid INTEGER NOT NULL, "
                + "max_mid INTEGER NOT NULL, reason TEXT NOT NULL, created_at INTEGER NOT NULL, resolved_at INTEGER DEFAULT 0)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_dirty_open ON dirty_ranges(year,resolved_at)");
            db.execSQL("CREATE TABLE IF NOT EXISTS reply_deltas("
                + "dialog_id INTEGER NOT NULL, mid INTEGER NOT NULL, reply_to_mid INTEGER NOT NULL, delta INTEGER NOT NULL, "
                + "updated_at INTEGER NOT NULL, PRIMARY KEY(dialog_id,mid,reply_to_mid))");
            db.execSQL("CREATE TABLE IF NOT EXISTS peer_first_seen("
                + "dialog_id INTEGER PRIMARY KEY, peer_id INTEGER NOT NULL, first_ts INTEGER NOT NULL, first_mid INTEGER NOT NULL, "
                + "collector_introduced_at INTEGER NOT NULL)");
            db.execSQL("CREATE TABLE IF NOT EXISTS concept_facts("
                + "dialog_id INTEGER NOT NULL, mid INTEGER NOT NULL, side INTEGER NOT NULL, concept_key TEXT NOT NULL, "
                + "day_key TEXT NOT NULL, weight REAL NOT NULL, evidence_mid INTEGER DEFAULT 0, flags INTEGER DEFAULT 0, "
                + "PRIMARY KEY(dialog_id,mid,side,concept_key))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_concept_pair ON concept_facts(dialog_id,side,day_key)");
            db.execSQL("CREATE TABLE IF NOT EXISTS phrase_candidates("
                + "dialog_id INTEGER NOT NULL, phrase_key TEXT NOT NULL, side INTEGER NOT NULL, day_count INTEGER DEFAULT 0, "
                + "first_day TEXT NOT NULL, last_day TEXT NOT NULL, first_mid INTEGER DEFAULT 0, last_mid INTEGER DEFAULT 0, "
                + "idf_bucket INTEGER DEFAULT 0, flags INTEGER DEFAULT 0, PRIMARY KEY(dialog_id,phrase_key,side))");
            db.execSQL("CREATE TABLE IF NOT EXISTS pair_phrase_stats("
                + "year INTEGER NOT NULL, dialog_id INTEGER NOT NULL, phrase_key TEXT NOT NULL, my_days INTEGER DEFAULT 0, "
                + "peer_days INTEGER DEFAULT 0, adopted INTEGER DEFAULT 0, idf_bucket INTEGER DEFAULT 0, evidence_mids TEXT DEFAULT '', "
                + "PRIMARY KEY(year,dialog_id,phrase_key))");
            db.execSQL("CREATE TABLE IF NOT EXISTS call_facts("
                + "dialog_id INTEGER NOT NULL, mid INTEGER NOT NULL, ts_utc INTEGER NOT NULL, day_key TEXT NOT NULL, "
                + "direction INTEGER NOT NULL, duration_sec INTEGER DEFAULT 0, video INTEGER DEFAULT 0, reason TEXT DEFAULT '', "
                + "tz_offset_min INTEGER DEFAULT 0, collector_introduced_at INTEGER NOT NULL, deleted INTEGER DEFAULT 0, "
                + "last_seen_scan INTEGER DEFAULT 0, PRIMARY KEY(dialog_id,mid))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_calls_day ON call_facts(day_key,dialog_id) WHERE deleted=0");
            db.execSQL("CREATE TABLE IF NOT EXISTS call_watermarks("
                + "year INTEGER NOT NULL, dialog_id INTEGER NOT NULL, max_mid INTEGER DEFAULT 0, offset_mid INTEGER DEFAULT 0, "
                + "checked_top INTEGER DEFAULT 0, backfill_done INTEGER DEFAULT 0, scan_id INTEGER DEFAULT 0, updated_at INTEGER DEFAULT 0, "
                + "PRIMARY KEY(year,dialog_id))");
            db.execSQL("CREATE TABLE IF NOT EXISTS story_facts("
                + "story_id INTEGER NOT NULL, ts_utc INTEGER NOT NULL, day_key TEXT NOT NULL, kind INTEGER NOT NULL, "
                + "views INTEGER DEFAULT 0, reactions INTEGER DEFAULT 0, forwards INTEGER DEFAULT 0, caption_chars INTEGER DEFAULT 0, "
                + "music_key TEXT DEFAULT '', privacy TEXT DEFAULT '', is_archived INTEGER DEFAULT 0, is_protected INTEGER DEFAULT 0, "
                + "tz_offset_min INTEGER DEFAULT 0, collector_introduced_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, deleted INTEGER DEFAULT 0, PRIMARY KEY(story_id))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_stories_day ON story_facts(day_key) WHERE deleted=0");
            db.execSQL("CREATE TABLE IF NOT EXISTS story_watermarks("
                + "year INTEGER PRIMARY KEY, offset_id INTEGER DEFAULT 0, max_id INTEGER DEFAULT 0, scan_id INTEGER DEFAULT 0, "
                + "backfill_done INTEGER DEFAULT 0, total_count INTEGER DEFAULT 0, updated_at INTEGER DEFAULT 0)");
            db.execSQL("CREATE TABLE IF NOT EXISTS activity_events("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, event_type TEXT NOT NULL, channel_id INTEGER NOT NULL, post_id INTEGER DEFAULT 0, "
                + "observed_at INTEGER NOT NULL, source TEXT NOT NULL, collector_introduced_at INTEGER NOT NULL)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_activity_time ON activity_events(event_type,observed_at)");
            db.execSQL("CREATE TABLE IF NOT EXISTS wrapped_settings("
                + "key TEXT PRIMARY KEY, value TEXT NOT NULL, updated_at INTEGER NOT NULL)");
            db.execSQL("CREATE TABLE IF NOT EXISTS account_time_policy("
                + "id INTEGER PRIMARY KEY CHECK(id=1), zone_id TEXT NOT NULL, policy TEXT NOT NULL, "
                + "assumed INTEGER DEFAULT 0, mismatch INTEGER DEFAULT 0, locked_at INTEGER NOT NULL, "
                + "updated_at INTEGER NOT NULL)");
            db.execSQL("CREATE TABLE IF NOT EXISTS local_reaction_facts("
                + "dialog_id INTEGER NOT NULL, mid INTEGER NOT NULL, channel_id INTEGER NOT NULL, "
                + "ts_utc INTEGER NOT NULL, day_key TEXT NOT NULL, year INTEGER NOT NULL, "
                + "tz_offset_min INTEGER NOT NULL, selected INTEGER NOT NULL DEFAULT 1, "
                + "updated_at INTEGER NOT NULL, PRIMARY KEY(dialog_id,mid))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_lrf_year ON local_reaction_facts(year,channel_id,day_key) WHERE selected=1");
            db.execSQL("CREATE TABLE IF NOT EXISTS reaction_scan_cursors("
                + "year INTEGER PRIMARY KEY, cursor TEXT NOT NULL, last_full_scan_ms INTEGER DEFAULT 0, "
                + "updated_at INTEGER NOT NULL)");

            db.execSQL("CREATE TABLE IF NOT EXISTS sync_meta(k TEXT PRIMARY KEY, v TEXT)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            if (oldVersion < 2) {
                // One-time clean rebuild: v1 could leave mid-year gaps from sparse messages_v2 seeding
                // and premature search < 40 cutoffs. Future cache clears still never touch this DB.
                final String[] tables = {
                    "daily_totals", "daily_peers", "peer_balance", "daily_emoji",
                    "sticker_meta", "daily_stickers", "daily_words", "daily_own_channels",
                    "daily_fav_channels", "year_highlights", "dialog_watermarks", "sync_meta"
                };
                for (String t : tables) {
                    try { db.execSQL("DELETE FROM " + t); } catch (Throwable ignore) {}
                }
            }
            if (oldVersion < 3) {
                // Phase 15: clear stale all-time peer_balance rows (previously inflated by TL_messages_search count)
                // and allow older backfill verification for dialogs that stopped before min_mid == 1, preserving saved stats.
                try { db.execSQL("DELETE FROM peer_balance"); } catch (Throwable ignore) {}
                try { db.execSQL("UPDATE dialog_watermarks SET backfill_done = 0 WHERE is_own_channel = 0 AND min_mid > 1"); } catch (Throwable ignore) {}
            }
            if (oldVersion < 6) {
                try { db.execSQL("DELETE FROM artist_genre_cache"); } catch (Throwable ignore) {}
            }
            if (oldVersion < 7) {
                // Preserve all v6 aggregates; a dedicated facts-only pass backfills missing rows without additive double-counting.
                try { db.execSQL("ALTER TABLE dialog_watermarks ADD COLUMN facts_version INTEGER DEFAULT 1"); } catch (Throwable ignore) {}
                try { db.execSQL("ALTER TABLE dialog_watermarks ADD COLUMN facts_offset_mid INTEGER DEFAULT 0"); } catch (Throwable ignore) {}
                try { db.execSQL("UPDATE dialog_watermarks SET facts_version = 1"); } catch (Throwable ignore) {}
            }
            onCreate(db);
        }
    }
}
