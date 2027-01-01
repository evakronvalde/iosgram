package org.telegram.ui.iosgram;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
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

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import org.telegram.tlgen.*;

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
    // v6: purges stale limit=1 artist_genre_cache entries and enforces exact artistName verification.
    private static final int DB_VERSION = 6;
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

    public static void trimMemoryAll() {
        for (int i = 0; i < INSTANCES.length; i++) {
            final IosgramWrappedStore s;
            synchronized (IosgramWrappedStore.class) {
                s = INSTANCES[i];
            }
            if (s != null) {
                s.trimMemory();
            }
        }
    }

    public void trimMemory() {
        cachedYearStats = null;
        cachedYearKey = Integer.MIN_VALUE;
        cachedYearRev = -1;
        synchronized (dbLock) {
            if (dbHelper != null) {
                try {
                    final SQLiteDatabase d = dbHelper.getWritableDatabase();
                    if (d != null && d.isOpen()) {
                        d.execSQL("PRAGMA shrink_memory");
                    }
                } catch (Throwable ignore) {}
            }
        }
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

    public static void deleteAllAccounts() {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            final IosgramWrappedStore s;
            synchronized (IosgramWrappedStore.class) {
                s = INSTANCES[i];
            }
            if (s != null) {
                s.deleteAll();
            }
        }
        final File[] files = storageDir().listFiles();
        if (files != null) {
            for (File f : files) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
        IosgramWrappedV3Store.deleteAllAccounts();
        IosgramWrappedImageResolver.clearAll();
        IosgramWrappedArtLoader.clearCache();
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

        public SyncState(boolean running, boolean softAuto, int year, int dialogsDone, int dialogsTotal,
                         int messagesAdded, String currentName, int floodWaitSec, long lastSyncTs) {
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

        public CompatInfo(PeerAgg peer, int score, int reciprocity, int rhythm, int consistency,
                          int depth, int emotion, boolean hasExactBalance, int mySharePct,
                          String verdict, List<String> reasons) {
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
    public static final class PeriodStats {
        public String startDayKey;
        public String endDayKey;
        public int year; // >0 for year/month, 0 for all-time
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
                in.favChannels.add(new IosgramWrappedEngine.NamedCount(fc.title, fc.score));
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

    private final CopyOnWriteArrayList<SyncListener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean syncRunning = new AtomicBoolean(false);
    private final AtomicBoolean cancelRequested = new AtomicBoolean(false);
    private final AtomicLong floodUntilMs = new AtomicLong(0L);
    private final AtomicInteger dataRevision = new AtomicInteger(1);
    private volatile int cachedYearKey = Integer.MIN_VALUE;
    private volatile int cachedYearRev = -1;
    private volatile PeriodStats cachedYearStats;
    private volatile SyncState lastState = new SyncState(false, false, currentYear(), 0, 0, 0, "", 0, 0L);

    /** Asynchronously logs a dated in-app player listen for honest monthly music evolution. */
    public static void recordPlayerListenAsync(final int account, final MessageObject mo, final IosgramMusicLibrary.Track track) {
        if (mo == null && track == null) return;
        Utilities.globalQueue.postRunnable(() -> {
            try {
                final IosgramWrappedStore store = getInstance(account);
                final long docId = track != null && track.docId != 0
                    ? track.docId
                    : (mo != null && mo.getDocument() != null ? mo.getDocument().id : 0L);
                String title = track != null && !TextUtils.isEmpty(track.title) ? track.title : (mo != null ? mo.getMusicTitle() : "");
                String artist = track != null && !TextUtils.isEmpty(track.artist) ? track.artist : (mo != null ? mo.getMusicAuthor() : "");
                final int dur = track != null && track.duration > 0 ? (int) Math.round(track.duration) : (mo != null ? (int) Math.round(mo.getDuration()) : 0);
                final String tKey = IosgramWrappedMusic.canonicalTrackKey(docId, title, artist);
                if (tKey.isEmpty()) return;
            final Calendar cal = Calendar.getInstance();
            final int yr = cal.get(Calendar.YEAR);
            final String dk = String.format(Locale.US, "%04d-%02d-%02d", yr, cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH));
            final String rawGenre = (track != null && !TextUtils.isEmpty(track.genre)) ? track.genre.trim() : "";
            final String genre = !rawGenre.isEmpty()
                ? rawGenre
                : IosgramWrappedMusic.inferGenreForArtist(artist, "", null, false);
            store.insertSingleMusicRow(dk, yr, IosgramWrappedMusic.SOURCE_PLAYER_LISTEN, tKey, docId, title, artist, genre != null ? genre : "", dur, 1);
            } catch (Throwable ignore) {}
        });
    }

    private void insertSingleMusicRow(String dayKey, int year, int sourceType, String trackKey,
                                      long docId, String title, String artist, String genre, int durationSec, int cnt) {
        synchronized (dbLock) {
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                d.execSQL(
                    "INSERT OR IGNORE INTO daily_music(day_key,year,source_type,track_key,doc_id,title,artist,genre,duration_sec,cnt) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,0)",
                    new Object[]{dayKey, year, sourceType, trackKey, docId,
                        title != null ? title : "", artist != null ? artist : "", genre != null ? genre : "", durationSec});
                d.execSQL(
                    "UPDATE daily_music SET cnt=cnt+? WHERE day_key=? AND source_type=? AND track_key=?",
                    new Object[]{Math.max(1, cnt), dayKey, sourceType, trackKey});
                d.setTransactionSuccessful();
                dataRevision.incrementAndGet();
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                d.endTransaction();
            }
        }
    }

    private IosgramWrappedStore(int account) {
        this.account = account;
        this.dbFile = new File(storageDir(), "wrapped_u" + account + ".db");
    }

    private boolean ownerChecked;

    private SQLiteDatabase db() {
        synchronized (dbLock) {
            if (dbHelper == null) {
                storageDir();
                dbHelper = new DbHelper(dbFile.getAbsolutePath());
                ownerChecked = false;
            }
            SQLiteDatabase d;
            try {
                d = dbHelper.getWritableDatabase();
            } catch (android.database.sqlite.SQLiteException ex) {
                FileLog.e("IosgramWrappedStore: failed opening DB (resetting cleanly)", ex);
                try { dbHelper.close(); } catch (Throwable ignore) {}
                dbHelper = null;
                final String base = dbFile.getAbsolutePath();
                //noinspection ResultOfMethodCallIgnored
                dbFile.delete();
                //noinspection ResultOfMethodCallIgnored
                new File(base + "-wal").delete();
                //noinspection ResultOfMethodCallIgnored
                new File(base + "-shm").delete();
                dbHelper = new DbHelper(dbFile.getAbsolutePath());
                d = dbHelper.getWritableDatabase();
                ownerChecked = false;
            }
            if (!ownerChecked) {
                ownerChecked = true;
                try {
                    final long uid = UserConfig.getInstance(account).getClientUserId();
                    if (uid != 0L) {
                        String stored = null;
                        try (Cursor c = d.rawQuery("SELECT v FROM sync_meta WHERE k = 'owner_user_id'", null)) {
                            if (c.moveToFirst()) stored = c.getString(0);
                        }
                        if (TextUtils.isEmpty(stored)) {
                            d.execSQL("INSERT OR REPLACE INTO sync_meta(k,v) VALUES('owner_user_id',?)",
                                new Object[]{String.valueOf(uid)});
                        } else if (!stored.equals(String.valueOf(uid))) {
                            // Different Telegram account logged into same slot: isolate cleanly
                            try { dbHelper.close(); } catch (Throwable ignore) {}
                            dbHelper = null;
                            final String base = dbFile.getAbsolutePath();
                            //noinspection ResultOfMethodCallIgnored
                            dbFile.delete();
                            //noinspection ResultOfMethodCallIgnored
                            new File(base + "-wal").delete();
                            //noinspection ResultOfMethodCallIgnored
                            new File(base + "-shm").delete();
                            IosgramWrappedV3Store.getInstance(account).deleteAll();
                            dbHelper = new DbHelper(dbFile.getAbsolutePath());
                            d = dbHelper.getWritableDatabase();
                            d.execSQL("INSERT OR REPLACE INTO sync_meta(k,v) VALUES('owner_user_id',?)",
                                new Object[]{String.valueOf(uid)});
                        }
                    }
                } catch (Throwable ignore) {}
            }
            return d;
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
        sum += IosgramWrappedV3Store.getInstance(account).getStorageSizeBytes();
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

    private void setMeta(String k, String v) {
        synchronized (dbLock) {
            try {
                final ContentValues cv = new ContentValues(2);
                cv.put("k", k);
                cv.put("v", v);
                db().insertWithOnConflict("sync_meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    /** Explicitly wipes a single year (only called from user-confirmed delete button). */
    public void deleteYear(int year) {
        pauseSync();
        synchronized (dbLock) {
            if (dbFile.exists()) {
                final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                final String[] arg = new String[]{String.valueOf(year)};
                d.delete("daily_totals", "year = ?", arg);
                d.delete("daily_peers", "year = ?", arg);
                d.delete("peer_balance", "year = ?", arg);
                d.delete("daily_emoji", "year = ?", arg);
                d.delete("daily_stickers", "year = ?", arg);
                d.delete("daily_words", "year = ?", arg);
                d.delete("daily_topics", "year = ?", arg);
                d.delete("daily_music", "year = ?", arg);
                d.delete("daily_artist_mentions", "year = ?", arg);
                d.delete("profile_music_cache", "year = ?", arg);
                d.delete("daily_own_channels", "year = ?", arg);
                d.delete("daily_fav_channels", "year = ?", arg);
                d.delete("year_highlights", "year = ?", arg);
                d.delete("dialog_watermarks", "year = ?", arg);
                d.delete("sync_meta", "k = ?", new String[]{"local_seed_" + year});
                d.execSQL("DELETE FROM sticker_meta WHERE doc_id NOT IN (SELECT DISTINCT doc_id FROM daily_stickers)");
                d.setTransactionSuccessful();
                dataRevision.incrementAndGet();
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                d.endTransaction();
            }
            try { d.execSQL("PRAGMA wal_checkpoint(TRUNCATE)"); } catch (Throwable ignore) {}
            }
        }
        IosgramWrappedV3Store.getInstance(account).deleteYear(year);
        IosgramWrappedImageResolver.clearMediaForYear(year);
    }

    /** Explicitly wipes ALL stored Wrapped / daily statistics for this account. */
    public void deleteAll() {
        pauseSync();
        synchronized (dbLock) {
            if (dbHelper != null) {
                try { dbHelper.close(); } catch (Throwable ignore) {}
                dbHelper = null;
            }
            ownerChecked = false;
            final String base = dbFile.getAbsolutePath();
            //noinspection ResultOfMethodCallIgnored
            dbFile.delete();
            //noinspection ResultOfMethodCallIgnored
            new File(base + "-wal").delete();
            //noinspection ResultOfMethodCallIgnored
            new File(base + "-shm").delete();
            dataRevision.incrementAndGet();
            cachedYearStats = null;
        }
        IosgramWrappedV3Store.getInstance(account).deleteAll();
        IosgramWrappedImageResolver.clearAll();
        IosgramWrappedArtLoader.clearCache();
        lastState = new SyncState(false, false, currentYear(), 0, 0, 0, "", 0, 0L);
    }

    // ---- Listener & sync status ---------------------------------------------------------------

    public void addListener(SyncListener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public void removeListener(SyncListener l) {
        listeners.remove(l);
    }

    public boolean isSyncing() {
        return syncRunning.get();
    }

    public SyncState getSyncState() {
        return lastState;
    }

    public void pauseSync() {
        cancelRequested.set(true);
    }

    private void emitProgress(SyncState st) {
        lastState = st;
        if (listeners.isEmpty()) return;
        AndroidUtilities.runOnUIThread(() -> {
            for (SyncListener l : listeners) {
                try { l.onSyncProgress(st); } catch (Throwable ignore) {}
            }
        });
    }

    private void emitFinished(int year, int added, boolean completed) {
        final SyncState st = new SyncState(false, false, year, lastState.dialogsDone, lastState.dialogsTotal,
            added, "", 0, getLastSyncTs());
        lastState = st;
        if (listeners.isEmpty()) return;
        AndroidUtilities.runOnUIThread(() -> {
            for (SyncListener l : listeners) {
                try { l.onSyncFinished(year, added, completed); } catch (Throwable ignore) {}
            }
        });
    }

    // ---- Date key helpers (local timezone, yyyy-MM-dd) ----------------------------------------

    public static int currentYear() {
        return Calendar.getInstance().get(Calendar.YEAR);
    }

    public static String todayKey() {
        return formatDayKey(System.currentTimeMillis());
    }

    public static String formatDayKey(long millis) {
        final Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return String.format(Locale.US, "%04d-%02d-%02d",
            c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    public static String dayKeyFromUnix(int unixSec, Calendar reusable) {
        reusable.setTimeInMillis(unixSec * 1000L);
        return String.format(Locale.US, "%04d-%02d-%02d",
            reusable.get(Calendar.YEAR), reusable.get(Calendar.MONTH) + 1, reusable.get(Calendar.DAY_OF_MONTH));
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

    private static int[] yearUnixBounds(int year) {
        if (year <= 0) {
            return new int[]{1, (int) (System.currentTimeMillis() / 1000L) + 86400};
        }
        final Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, Calendar.JANUARY, 1, 0, 0, 0);
        final int min = (int) Math.max(1L, c.getTimeInMillis() / 1000L);
        c.set(year + 1, Calendar.JANUARY, 1, 0, 0, 0);
        final int max = (int) (c.getTimeInMillis() / 1000L) - 1;
        return new int[]{min, max};
    }

    // ---- Available ranges ---------------------------------------------------------------------

    public List<Integer> getAvailableYears() {
        final List<Integer> res = new ArrayList<>();
        synchronized (dbLock) {
            if (!dbFile.exists()) return res;
            try (Cursor c = db().rawQuery(
                "SELECT DISTINCT year FROM daily_totals WHERE msg_count > 0 AND year > 2012 "
                    + "UNION SELECT DISTINCT year FROM daily_own_channels WHERE post_count > 0 AND year > 2012 "
                    + "ORDER BY year DESC", null)) {
                while (c.moveToNext()) res.add(c.getInt(0));
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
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

    public PeriodStats loadYear(int year) {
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
            fillWatermarkCounts(st, currentYear());
        }
        st.interestEvolution = loadInterestEvolution(start, end);
        st.musicSummary = loadMusicSummary(start, end, year > 0 ? year : currentYear());
        cachedYearKey = year;
        cachedYearRev = rev;
        cachedYearStats = st;
        return st;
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

    /** Returns normalized track titles associated with {@code artist} from Wrapped SQLite history (chats + profile). */
    public java.util.Set<String> findTrackTitlesByArtist(String artist) {
        final java.util.HashSet<String> out = new java.util.HashSet<>();
        final String want = IosgramWrappedMusic.normalizeArtistMatchKey(artist);
        if (want.isEmpty()) return out;
        synchronized (dbLock) {
            if (!dbFile.exists()) return out;
            try {
                final SQLiteDatabase d = db();
                try (Cursor c = d.rawQuery(
                    "SELECT artist, title FROM daily_music WHERE title != '' LIMIT 2000", null)) {
                    while (c.moveToNext()) {
                        if (IosgramWrappedMusic.isExactArtistMatch(artist, c.getString(0))) {
                            final String nt = IosgramWrappedArtLoader.normalizeTrackTitleForMatch(c.getString(1));
                            if (nt.length() >= 3) out.add(nt);
                        }
                    }
                } catch (Throwable ignore) {}
                try (Cursor c = d.rawQuery(
                    "SELECT artist, title FROM profile_music_cache WHERE title != '' LIMIT 500", null)) {
                    while (c.moveToNext()) {
                        if (IosgramWrappedMusic.isExactArtistMatch(artist, c.getString(0))) {
                            final String nt = IosgramWrappedArtLoader.normalizeTrackTitleForMatch(c.getString(1));
                            if (nt.length() >= 3) out.add(nt);
                        }
                    }
                } catch (Throwable ignore) {}
            } catch (Throwable ignore) {}
        }
        return out;
    }

    private IosgramWrappedMusic.MusicYearSummary loadMusicSummary(String startKey, String endKey, int targetYear) {
        final List<IosgramWrappedMusic.RawMusicEvent> events = new ArrayList<>();
        final HashMap<Long, Integer> datedPlayerPlaysByDoc = new HashMap<>();
        final HashMap<String, Integer> mentionCounts = new HashMap<>();
        final HashMap<String, Integer> periodWords = new HashMap<>();
        final HashMap<String, String> apiGenreCache = new HashMap<>();
        boolean hasUndatedCumulativePlays = false;

        // 1 & 3: Dated daily_music rows, daily_artist_mentions, daily_words fallback, and artist_genre_cache
        synchronized (dbLock) {
            if (dbFile.exists()) {
                final SQLiteDatabase d = db();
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
                        events.add(new IosgramWrappedMusic.RawMusicEvent(docId, title, artist, genre, dur, src, cnt, mo));
                        if (src == IosgramWrappedMusic.SOURCE_PLAYER_LISTEN && docId != 0) {
                            final Integer prev = datedPlayerPlaysByDoc.get(docId);
                            datedPlayerPlaysByDoc.put(docId, (prev == null ? 0 : prev) + cnt);
                        }
                    }
                } catch (Throwable ignore) {}

                // 2: User's own Telegram profile saved music cache (only for the current year)
                if (targetYear == currentYear()) {
                    try (Cursor c = d.rawQuery(
                        "SELECT doc_id, title, artist, genre, duration_sec, date_sec "
                            + "FROM profile_music_cache WHERE year = ? ORDER BY idx ASC",
                        new String[]{String.valueOf(targetYear)})) {
                        while (c.moveToNext()) {
                            final long docId = c.getLong(0);
                            final String title = c.getString(1);
                            final String artist = c.getString(2);
                            final String genre = c.getString(3);
                            final int dur = c.getInt(4);
                            final int dateSec = c.getInt(5);
                            final int mo = IosgramWrappedMusic.monthForUnixInYear(dateSec, targetYear);
                            events.add(new IosgramWrappedMusic.RawMusicEvent(
                                docId, title, artist, genre, dur, IosgramWrappedMusic.SOURCE_PROFILE_MUSIC, 1, mo));
                        }
                    } catch (Throwable ignore) {}
                }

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
        if (targetYear == currentYear()) {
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

        // 4: In-app iOSgram Music Library cumulative playCounts (subtracting any already-dated plays)
        try {
            final IosgramMusicLibrary lib = IosgramMusicLibrary.get(account);
            if (lib != null) {
                for (IosgramMusicLibrary.Track tr : lib.songs()) {
                    if (tr == null) continue;
                    final int totalPlays = lib.playCount(tr.docId);
                    final Integer datedPlays = datedPlayerPlaysByDoc.get(tr.docId);
                    final int undatedPlays = totalPlays - (datedPlays != null ? datedPlays : 0);
                    if (undatedPlays > 0 && targetYear == currentYear()) {
                        hasUndatedCumulativePlays = true;
                        events.add(new IosgramWrappedMusic.RawMusicEvent(
                            tr.docId, tr.title, tr.artist, "", (int) Math.round(tr.duration),
                            IosgramWrappedMusic.SOURCE_PLAYER_LISTEN, undatedPlays, -1));
                    }
                }
            }
        } catch (Throwable ignore) {}

        // 5: Liked tracks in iOSgram player (carry exact likedAt Unix timestamps!)
        try {
            for (IosgramMusicLikes.Entry le : IosgramMusicLikes.all()) {
                if (le == null || le.account != account) continue;
                final int mo = IosgramWrappedMusic.monthForUnixInYear(le.likedAt, targetYear);
                if (mo >= 0 || (le.likedAt <= 0 && targetYear == currentYear())) {
                    events.add(new IosgramWrappedMusic.RawMusicEvent(
                        le.documentId, le.title, le.performer, "", le.duration,
                        IosgramWrappedMusic.SOURCE_LIKED_TRACK, 1, mo));
                }
            }
        } catch (Throwable ignore) {}

        // 6: Local SAF folder entries connected by user
        try {
            if (targetYear == currentYear()) {
                for (IosgramSafMusic.SafEntry se : IosgramSafMusic.entries()) {
                    if (se == null) continue;
                    final int mo = IosgramWrappedMusic.monthForUnixInYear(se.dateSec, targetYear);
                    events.add(new IosgramWrappedMusic.RawMusicEvent(
                        se.docId, se.title, se.artist, "", se.durationSec,
                        IosgramWrappedMusic.SOURCE_SAF_LOCAL, 1, mo));
                }
            }
        } catch (Throwable ignore) {}

        // Build map of user's own music library artists for mention matching + async iTunes API genre backfill
        final HashMap<String, String> userKnownArtists = collectUserKnownArtists(events, targetYear == currentYear());
        IosgramWrappedMusic.mergeArtistMentionsFromWordTable(periodWords, userKnownArtists, mentionCounts);

        final boolean ru = IosgramConfig.isRussian();
        final IosgramWrappedMusic.MusicYearSummary summary = IosgramWrappedMusic.buildSummary(
            events, hasUndatedCumulativePlays, mentionCounts, apiGenreCache, ru);

        // Non-blocking background Apple Music / iTunes genre lookup for any top artist without a known genre
        maybeResolveGenresViaApiAsync(summary);
        return summary;
    }

    private HashMap<String, String> collectUserKnownArtists(List<IosgramWrappedMusic.RawMusicEvent> events, boolean includeLiveLibrary) {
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
        if (includeLiveLibrary) {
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
        }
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

    static String stripCustomEmojiSpans(String txt, ArrayList<TLRPC.MessageEntity> entities) {
        if (txt == null || txt.isEmpty() || entities == null || entities.isEmpty()) return txt;
        char[] buf = null;
        final int n = txt.length();
        for (int i = 0; i < entities.size(); i++) {
            final TLRPC.MessageEntity e = entities.get(i);
            if (!(e instanceof TLRPC.TL_messageEntityCustomEmoji)) continue;
            final int start = Math.max(0, Math.min(n, e.offset));
            int end = Math.max(start, Math.min(n, e.offset + e.length));
            if (start >= end) continue;
            while (end < n) {
                final int cp = txt.codePointAt(end);
                final int cc = Character.charCount(cp);
                if (cp == 0xFE0F || cp == 0xFE0E || cp == 0x20E3) {
                    end += cc;
                } else if (cp == 0x200D && end + cc < n) {
                    end += cc;
                    end += Character.charCount(txt.codePointAt(end));
                } else {
                    break;
                }
            }
            if (buf == null) buf = txt.toCharArray();
            for (int k = start; k < end; k++) buf[k] = ' ';
        }
        return buf == null ? txt : new String(buf);
    }

    private static String fetchItunesGenre(String artist) {
        if (TextUtils.isEmpty(artist)) return "";
        try {
            final String enc = java.net.URLEncoder.encode(artist, "UTF-8");
            final boolean cyr = IosgramWrappedArtLoader.hasCyrillicChars(artist);
            final String[] countries = cyr ? new String[]{"ru", "us"} : new String[]{"ru", "us"};
            // Prefer majority genre across matching songs (avoids obscure namesake artist collisions like Country)
            final java.util.LinkedHashMap<String, Integer> votes = new java.util.LinkedHashMap<>();
            for (String country : countries) {
                final String songJson = IosgramHttp.getString(
                    "https://itunes.apple.com/search?entity=song&limit=12&country=" + country + "&term=" + enc,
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
                            if (!g.isEmpty()) {
                                final Integer prev = votes.get(g);
                                votes.put(g, prev == null ? 1 : prev + 1);
                            }
                        }
                    }
                }
                if (!votes.isEmpty()) break;
            }
            if (!votes.isEmpty()) {
                String best = "";
                int bestCnt = 0;
                for (Map.Entry<String, Integer> e : votes.entrySet()) {
                    if (e.getValue() > bestCnt) {
                        bestCnt = e.getValue();
                        best = e.getKey();
                    }
                }
                if (!best.isEmpty()) return best;
            }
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
            try (Cursor c = db().rawQuery(
                "SELECT COUNT(*), COALESCE(SUM(backfill_done), 0) FROM dialog_watermarks WHERE year = ?",
                new String[]{String.valueOf(year)})) {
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

            // Streaks & peaks
            int run = 0, prevEd = Integer.MIN_VALUE;
            for (int i = 0; i < activeEpochDays.size(); i++) {
                final int ed = activeEpochDays.get(i);
                run = (ed == prevEd + 1) ? (run + 1) : 1;
                if (run > st.longestStreak) st.longestStreak = run;
                prevEd = ed;
            }
            if (!activeEpochDays.isEmpty()) {
                final int todayEd = epochDayFromKey(todayKey());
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

            // 2. Peer balance map (lightweight search(limit=1) totals)
            try (Cursor c = balanceYear > 0
                ? d.rawQuery("SELECT dialog_id, total_in_dialog FROM peer_balance WHERE year = ?",
                    new String[]{String.valueOf(balanceYear)})
                : d.rawQuery("SELECT dialog_id, SUM(total_in_dialog) FROM peer_balance GROUP BY dialog_id", null)) {
                while (c.moveToNext()) {
                    balanceMap.put(c.getLong(0), c.getInt(1));
                }
            } catch (Throwable ignore) {}

            // 3. Peers (with per-peer active days + streak + bitmask for compatibility)
            try (Cursor c = d.rawQuery(
                "SELECT COUNT(DISTINCT dialog_id) FROM daily_peers WHERE day_key >= ? AND day_key <= ? AND msg_count > 0",
                rangeArgs)) {
                if (c.moveToFirst()) st.totalDialogs = c.getInt(0);
            } catch (Throwable ignore) {}

            final HashMap<Long, PeerTemp> pMap = new HashMap<>();
            try (Cursor c = d.rawQuery(
                "SELECT dialog_id, is_group, name, day_key, msg_count, chars_sum, questions_cnt, "
                    + "laughs_cnt, voice_round_cnt, night_cnt, media_sticker_cnt, hours_mask "
                    + "FROM daily_peers WHERE day_key >= ? AND day_key <= ? AND msg_count > 0 ORDER BY day_key ASC",
                rangeArgs)) {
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
                final TLGen_User u = MessagesController.getInstance(account).getUser(pa.dialogId);
                if (u != null && u.bot) continue;
                compatCandidates.add(pa);
                if (compatCandidates.size() >= 8) break;
            }
            final boolean isFullYearScope = startKey.endsWith("-01-01") && endKey.endsWith("-12-31");
            for (PeerAgg pa : compatCandidates) {
                st.compatibility.add(computeCompatibility(pa, st, isFullYearScope));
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
                    st.ownChannels.add(new OwnChannelAgg(did, title, posts, views, fwds, reacts, media,
                        chars, words, bpId, bpViews, bpReacts, bpText, bpDate));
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
                    final TLGen_Chat ch = MessagesController.getInstance(account).getChat(chId);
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

    private static CompatInfo computeCompatibility(PeerAgg p, PeriodStats st, boolean useExactBalance) {
        final boolean ru = IosgramConfig.isRussian();
        final int msgs = Math.max(1, p.sentCount);

        // 1. Reciprocity (50/50 balance from lightweight peer_balance search(limit=1))
        final boolean hasBal = useExactBalance && p.totalInDialog >= p.sentCount && p.totalInDialog >= 6;
        final int mySharePct;
        final int reciprocity;
        if (hasBal) {
            final float ratio = (float) p.sentCount / Math.max(1, p.totalInDialog);
            mySharePct = Math.max(1, Math.min(99, Math.round(ratio * 100f)));
            final float dist = Math.abs(ratio - 0.50f); // 0 = perfect 50/50, 0.5 = one-sided
            reciprocity = Math.max(18, Math.min(100, Math.round(100f - dist * 165f)));
        } else {
            mySharePct = 50;
            final int maxSent = st.topPeople.isEmpty() ? msgs : Math.max(1, st.topPeople.get(0).sentCount);
            reciprocity = Math.max(40, Math.min(90, 48 + Math.round(40f * Math.min(1f, (float) Math.log1p(msgs) / (float) Math.log1p(maxSent)))));
        }

        // 2. Hour-rhythm overlap (24-bit mask vs user's active hours)
        int userMask = 0;
        int maxH = 1;
        for (int h = 0; h < 24; h++) if (st.byHour[h] > maxH) maxH = st.byHour[h];
        final int thresh = Math.max(1, maxH / 10);
        for (int h = 0; h < 24; h++) if (st.byHour[h] >= thresh) userMask |= (1 << h);
        final int inter = Integer.bitCount(userMask & p.hoursMask);
        final int union = Math.max(1, Integer.bitCount(userMask | p.hoursMask));
        final int peerHours = Integer.bitCount(p.hoursMask);
        final float jaccard = (float) inter / union;
        final float coverage = Math.min(1f, peerHours / 14f);
        final int rhythm = Math.max(25, Math.min(100, Math.round((jaccard * 0.65f + coverage * 0.35f) * 100f)));

        // 3. Consistency (active days & streak together)
        final float dayShare = st.activeDays > 0 ? Math.min(1f, (float) p.activeDays / Math.max(1, st.activeDays)) : 0.3f;
        final float streakNorm = Math.min(1f, p.longestStreak / (float) Math.max(5, Math.min(45, st.activeDays)));
        final int consistency = Math.max(20, Math.min(100, Math.round((dayShare * 0.62f + streakNorm * 0.38f) * 100f)));

        // 4. Depth (avg message length & curiosity/questions)
        final float avgLen = (float) p.charsSum / msgs;
        final float qRate = (float) p.questionsCnt / msgs;
        final float lenScore = Math.min(1f, avgLen / 42f);
        final float qScore = Math.min(1f, qRate / 0.16f);
        final int depth = Math.max(22, Math.min(100, Math.round((lenScore * 0.55f + qScore * 0.45f) * 100f)));

        // 5. Emotion & liveliness (laughs, voice/round, night chats, stickers/media)
        final float laughRate = Math.min(1f, ((float) p.laughsCnt / msgs) / 0.12f);
        final float voiceRate = Math.min(1f, ((float) p.voiceRoundCnt / msgs) / 0.10f);
        final float nightRate = Math.min(1f, ((float) p.nightCnt / msgs) / 0.18f);
        final float mediaRate = Math.min(1f, ((float) p.mediaStickerCnt / msgs) / 0.25f);
        final int emotion = Math.max(20, Math.min(100, Math.round((laughRate * 0.34f + voiceRate * 0.24f + nightRate * 0.20f + mediaRate * 0.22f) * 100f)));

        // Slight volume confidence factor so a 2-message chat doesn't beat a 3000-message best friend
        final float confidence = Math.min(1f, (float) (Math.log1p(msgs) / Math.log1p(Math.max(25, Math.min(250, st.sentMessages / 5 + 15)))));
        final float raw = reciprocity * 0.26f + rhythm * 0.20f + consistency * 0.26f + depth * 0.13f + emotion * 0.15f;
        final int score = Math.max(18, Math.min(99, Math.round(raw * (0.72f + 0.28f * confidence))));

        final String verdict;
        if (score >= 88) verdict = ru ? "идеальный мэтч ✨" : "soulmate signal ✨";
        else if (score >= 76) verdict = ru ? "на одной волне 💫" : "same wavelength 💫";
        else if (score >= 63) verdict = ru ? "надёжный союзник 🤝" : "trusted ally 🤝";
        else if (score >= 48) verdict = ru ? "тёплый контакт ☀️" : "warm connection ☀️";
        else verdict = ru ? "точечное общение ⚡" : "focused contact ⚡";

        final List<String> reasons = new ArrayList<>();
        if (hasBal) {
            final int theirShare = 100 - mySharePct;
            if (Math.abs(mySharePct - 50) <= 10) {
                reasons.add(ru
                    ? ("Почти идеальный баланс: " + mySharePct + "% ты / " + theirShare + "% собеседник")
                    : ("Near-perfect balance: " + mySharePct + "% you / " + theirShare + "% them"));
            } else {
                reasons.add(ru
                    ? ("Баланс диалога: " + mySharePct + "% твоих сообщений из " + p.totalInDialog)
                    : ("Dialog balance: " + mySharePct + "% your messages out of " + p.totalInDialog));
            }
        }
        if (p.longestStreak >= 3) {
            reasons.add(ru
                ? ("Общались " + p.activeDays + " дн., лучшая серия подряд — " + p.longestStreak + " дн.")
                : ("Chatted on " + p.activeDays + " days, best streak: " + p.longestStreak + " days"));
        } else if (p.activeDays >= 2) {
            reasons.add(ru
                ? ("Были на связи " + p.activeDays + " активных дней")
                : ("Connected across " + p.activeDays + " active days"));
        }
        if (peerHours >= 8) {
            reasons.add(ru
                ? ("Совпадаете по ритму: активность в " + peerHours + " из 24 часов суток")
                : ("Strong rhythm overlap: active in " + peerHours + " of 24 hours"));
        }
        if (p.laughsCnt >= 5) {
            reasons.add(ru
                ? ("Много смеха: " + p.laughsCnt + " весёлых сообщений")
                : ("Lots of laughs: " + p.laughsCnt + " playful messages"));
        }
        if (p.voiceRoundCnt >= 3) {
            reasons.add(ru
                ? ("Живой формат: " + p.voiceRoundCnt + " голосовых и кружков")
                : ("Live vibe: " + p.voiceRoundCnt + " voice & video notes"));
        }
        if (p.nightCnt >= 8) {
            reasons.add(ru
                ? ("Ночные разговоры: " + p.nightCnt + " сообщений после полуночи")
                : ("Late-night talks: " + p.nightCnt + " messages after midnight"));
        }
        if (p.questionsCnt >= 5 && reasons.size() < 4) {
            reasons.add(ru
                ? ("Живой интерес: ты задал(а) " + p.questionsCnt + " вопросов")
                : ("Real curiosity: you asked " + p.questionsCnt + " questions"));
        }
        if (reasons.size() > 4) reasons.subList(4, reasons.size()).clear();
        if (reasons.isEmpty()) {
            reasons.add(ru
                ? ("Отправлено " + p.sentCount + " сообщений за выбранный период")
                : ("Sent " + p.sentCount + " messages in this period"));
        }
        return new CompatInfo(p, score, reciprocity, rhythm, consistency, depth, emotion,
            hasBal, mySharePct, verdict, reasons);
    }

    // ---- Automatic daily silent collection ----------------------------------------------------

    private volatile long lastAutoCheckRamMs = 0L;

    public void maybeRunAutoDailySync() {
        if (!isAutoDailySyncEnabled()) return;
        if (syncRunning.get()) return;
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

        final Calendar now = Calendar.getInstance();
        final int curYear = now.get(Calendar.YEAR);
        final boolean earlyJan = now.get(Calendar.MONTH) == Calendar.JANUARY && now.get(Calendar.DAY_OF_MONTH) <= 20;
        startSyncInternal(curYear, false, true, earlyJan ? (curYear - 1) : 0);
    }

    /** Starts fast background sync (4 parallel workers) for the requested year. Keeps running after sheet closes. */
    public void startSync(int year, boolean fullBackfill) {
        final int target = year > 0 ? year : currentYear();
        startSyncInternal(target, fullBackfill, false, 0);
    }

    /** Wipes a single year's aggregates/watermarks and immediately rebuilds it completely from server. */
    public void resyncYearFromScratch(int year) {
        final int target = year > 0 ? year : currentYear();
        Utilities.globalQueue.postRunnable(() -> {
            pauseSync();
            final long deadline = System.currentTimeMillis() + 6000L;
            while (syncRunning.get() && System.currentTimeMillis() < deadline) {
                try { Thread.sleep(80L); } catch (InterruptedException ignore) { break; }
            }
            deleteYear(target);
            startSyncInternal(target, true, false, 0);
        });
    }

    /** Number of tracked dialogs in {@code year} whose full year backfill is not finished yet. */
    public int getPendingDialogsCount(int year) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return 0;
            try (Cursor c = db().rawQuery(
                "SELECT COUNT(*) FROM dialog_watermarks WHERE year = ? AND backfill_done = 0",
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
    public void seedFromLocalCacheBlocking(int year) {
        final int target = year > 0 ? year : currentYear();
        if (!UserConfig.getInstance(account).isClientActivated()) return;
        final int[] bounds = yearUnixBounds(target);
        scanLocalForeignReactions(target, bounds[0], bounds[1]);
    }

    private void startSyncInternal(int year, boolean fullBackfill, boolean softAuto, int secondaryYear) {
        if (!UserConfig.getInstance(account).isClientActivated()) return;
        if (!syncRunning.compareAndSet(false, true)) {
            return;
        }
        cancelRequested.set(false);
        final Thread coordinator = new Thread(() -> {
            int totalAdded = 0;
            boolean completed = false;
            try {
                // Fast initial seed from local cache if never seeded
                seedFromLocalCacheBlocking(year);
                syncOwnProfileMusic(year);
                totalAdded += runYearSync(year, fullBackfill, softAuto);
                if (!cancelRequested.get() && secondaryYear > 2012) {
                    seedFromLocalCacheBlocking(secondaryYear);
                    totalAdded += runYearSync(secondaryYear, false, true);
                }
                completed = !cancelRequested.get();
                final long nowSec = System.currentTimeMillis() / 1000L;
                setMeta("last_sync_ts", String.valueOf(nowSec));
                if (softAuto || completed) {
                    setMeta("last_daily_sync_ts", String.valueOf(nowSec));
                }
                dataRevision.incrementAndGet();
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                syncRunning.set(false);
                emitFinished(year, totalAdded, completed);
            }
        }, "iosgramWrappedSync-" + account);
        coordinator.setPriority(softAuto ? Thread.MIN_PRIORITY : (Thread.MIN_PRIORITY + 1));
        coordinator.start();
    }

    private void syncOwnProfileMusic(int year) {
        if (year <= 0 || year != currentYear()) return;
        try {
            final long nowSec = System.currentTimeMillis() / 1000L;
            final String lastStr = getMeta("profile_music_ts_" + year);
            if (!TextUtils.isEmpty(lastStr)) {
                try {
                    if (nowSec - Long.parseLong(lastStr) < 6L * 3600L) return;
                } catch (Exception ignore) {}
            }
            final TLMethod_users_getSavedMusic req = new TLMethod_users_getSavedMusic();
            req.id = new TLGen_InputUser_inputUserSelf();
            req.offset = 0;
            req.limit = 30;
            req.hash = 0L;
            final Object resp = sendSync(req, 12_000L);
            if (!(resp instanceof TLGen_users_SavedMusic_savedMusic)) return;
            final TLGen_users_SavedMusic_savedMusic sm = (TLGen_users_SavedMusic_savedMusic) resp;
            synchronized (dbLock) {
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
            setMeta("profile_music_ts_" + year, String.valueOf(nowSec));
        } catch (Throwable ignore) {}
    }

    private static final class DialogTarget {
        final long dialogId;
        final int topMessage;
        final int topDate;
        final boolean isOwnChannel;
        final boolean isGroup;
        final String title;

        DialogTarget(long dialogId, int topMessage, int topDate, boolean isOwnChannel, boolean isGroup, String title) {
            this.dialogId = dialogId;
            this.topMessage = topMessage;
            this.topDate = topDate;
            this.isOwnChannel = isOwnChannel;
            this.isGroup = isGroup;
            this.title = title;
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
        if (total == 0) return 0;

        // Also scan local messages_v2 for chosen reactions on foreign channels (once per sync, very fast)
        scanLocalForeignReactions(year, minDate, maxDate);

        final HashMap<Long, Long> linkedGroupToChannel = buildLinkedGroupMap(mc);
        final AtomicInteger nextIdx = new AtomicInteger(0);
        final AtomicInteger doneCount = new AtomicInteger(0);
        final AtomicInteger addedCount = new AtomicInteger(0);
        final AtomicLong lastEmitMs = new AtomicLong(0L);

        emitProgress(new SyncState(true, softAuto, year, 0, total, 0, "", 0, getLastSyncTs()));

        final int workerCount = softAuto ? 1 : Math.min(4, total);
        final CountDownLatch workersLatch = new CountDownLatch(workerCount);
        for (int w = 0; w < workerCount; w++) {
            final Thread worker = new Thread(() -> {
                final Calendar cal = Calendar.getInstance();
                try {
                    while (!cancelRequested.get()) {
                        final int i = nextIdx.getAndIncrement();
                        if (i >= total) break;
                        final DialogTarget dt = targets.get(i);
                        syncSingleDialog(dt, year, minDate, maxDate, fullBackfill, softAuto,
                            linkedGroupToChannel, cal, delta -> {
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
                        if (softAuto && !cancelRequested.get()) {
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

        try { workersLatch.await(90, TimeUnit.MINUTES); } catch (InterruptedException ignore) {}

        // 2. Refresh lightweight 50/50 peer_balance (1 RPC limit=1 per top-12 private chat, NO message download!)
        if (!cancelRequested.get()) {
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
            final ArrayList<TLGen_Dialog> mem = mc.getDialogs(folder);
            if (mem == null) continue;
            for (TLGen_Dialog d : mem) {
                addCandidateDialog(map, mc, d.id, d.top_message, d.last_message_date, minDate);
            }
        }

        // Also seed from local Telegram dialogs table (covers chats not yet paged into memory)
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        final ArrayList<long[]> localDlgs = new ArrayList<>();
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
        for (long[] row : localDlgs) {
            addCandidateDialog(map, mc, row[0], (int) row[2], (int) row[1], minDate);
        }

        // Always scan BOTH main (folder=0) and archived (folder=1) folders so main never starves archive.
        // Paginate strictly on NON-pinned dialogs: a single old pinned chat would otherwise abort on page 0.
        for (int folder = 0; folder <= 1 && !cancelRequested.get(); folder++) {
            int offsetDate = 0;
            int offsetId = 0;
            TLGen_InputPeer offsetPeer = new TLGen_InputPeer_inputPeerEmpty();
            for (int page = 0; page < 60 && !cancelRequested.get(); page++) {
                waitForFlood();
                if (cancelRequested.get()) break;
                final TLMethod_messages_getDialogs req = new TLMethod_messages_getDialogs();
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
                if (!(resp instanceof TLGen_messages_Dialogs)) break;
                final TLGen_messages_Dialogs res = (TLGen_messages_Dialogs) resp;
                if (res.users != null && !res.users.isEmpty()) mc.putUsers(res.users, false);
                if (res.chats != null && !res.chats.isEmpty()) mc.putChats(res.chats, false);
                if (res.dialogs == null || res.dialogs.isEmpty()) break;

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
                for (TLGen_Dialog d : res.dialogs) {
                    if (!(d instanceof TLGen_Dialog_dialog)) continue;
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
                if (!(res instanceof TLGen_messages_Dialogs_dialogsSlice)) {
                    break;
                }
                if (oldestNonPinnedDate == Integer.MAX_VALUE || (oldestNonPinnedDate < minDate - 86400 * 7)) {
                    break;
                }
                if (oldestNonPinnedDate == offsetDate && lastNonPinnedTopMid == offsetId) {
                    break;
                }
                offsetDate = oldestNonPinnedDate;
                offsetId = lastNonPinnedTopMid;
                final TLGen_InputPeer np = mc.getInputPeer(lastNonPinnedDid);
                if (np == null || np instanceof TLGen_InputPeer_inputPeerEmpty) break;
                offsetPeer = np;
            }
        }

        // Ensure Saved Messages (selfId) is included when active in case it scrolled or had empty peer date
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        if (selfId != 0 && !map.containsKey(selfId)) {
            final TLGen_Dialog selfDlg = mc.dialogs_dict.get(selfId);
            if (selfDlg != null && (selfDlg.last_message_date == 0 || selfDlg.last_message_date >= minDate)) {
                addCandidateDialog(map, mc, selfId, selfDlg.top_message, selfDlg.last_message_date, minDate);
            }
        }

        final List<DialogTarget> out = new ArrayList<>(map.values());
        Collections.sort(out, (a, b) -> Integer.compare(b.topDate, a.topDate));
        if (out.size() > maxDialogs) out.subList(maxDialogs, out.size()).clear();
        return out;
    }

    private void addCandidateDialog(HashMap<Long, DialogTarget> map, MessagesController mc,
                                    long did, int topMid, int topDate, int minDate) {
        if (did == 0 || DialogObject.isEncryptedDialog(did)) return;
        // Skip Telegram service notifications (777000), hidden chats, and user-excluded chats
        if (did == 777000L || did == 42777L) return;
        if (IosgramHiddenChats.isHidden(account, did) || IosgramWrappedSecrets.isExcludedDialog(account, did)) return;
        if (topDate > 0 && topDate < minDate) return;

        boolean isOwnCh = false;
        boolean isGroup = false;
        if (DialogObject.isChatDialog(did)) {
            final TLGen_Chat ch = mc.getChat(-did);
            if (ch == null) return;
            if (ChatObject.isChannelAndNotMegaGroup(ch)) {
                if (!isOwnChannel(ch)) {
                    // CRITICAL: Never download foreign channel histories!
                    return;
                }
                isOwnCh = true;
            } else {
                isGroup = true;
            }
        } else {
            final TLGen_User u = mc.getUser(did);
            if (u != null && u.bot) return; // skip bots by default to keep download lean & personal
        }

        final DialogTarget prev = map.get(did);
        if (prev == null || topMid > prev.topMessage || topDate > prev.topDate) {
            map.put(did, new DialogTarget(did, Math.max(topMid, prev != null ? prev.topMessage : 0),
                Math.max(topDate, prev != null ? prev.topDate : 0),
                isOwnCh, isGroup, resolvePeerTitle(did, null)));
        }
    }

    private static final class Watermark {
        final int maxMid;
        final int minMid;
        final boolean backfillDone;
        Watermark(int maxMid, int minMid, boolean backfillDone) {
            this.maxMid = maxMid;
            this.minMid = minMid;
            this.backfillDone = backfillDone;
        }
    }

    private Watermark getWatermark(int year, long dialogId) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return null;
            try (Cursor c = db().rawQuery(
                "SELECT max_mid, min_mid, backfill_done FROM dialog_watermarks WHERE year = ? AND dialog_id = ?",
                new String[]{String.valueOf(year), String.valueOf(dialogId)})) {
                if (c.moveToFirst()) {
                    return new Watermark(c.getInt(0), c.getInt(1), c.getInt(2) != 0);
                }
            } catch (Throwable ignore) {}
        }
        return null;
    }

    private int syncSingleDialog(DialogTarget dt, int year, int minDate, int maxDate,
                                 boolean fullBackfill, boolean softAuto,
                                 HashMap<Long, Long> linkedGroupToChannel, Calendar cal,
                                 ChunkCallback onChunk) {
        final Watermark wm = getWatermark(year, dt.dialogId);
        // Zero-RPC skip ONLY when backfill is 100% done and no newer message exists
        if (wm != null && wm.backfillDone && dt.topMessage > 0 && dt.topMessage <= wm.maxMid) {
            return 0;
        }

        final MessagesController mc = MessagesController.getInstance(account);
        final TLGen_InputPeer peer = mc.getInputPeer(dt.dialogId);
        if (peer == null || peer instanceof TLGen_InputPeer_inputPeerEmpty) return 0;

        final long selfId = UserConfig.getInstance(account).getClientUserId();
        final boolean isSavedMessages = (dt.dialogId == selfId);
        final Long linkedChId = linkedGroupToChannel.get(dt.dialogId);
        final int pageBudget = softAuto ? MAX_PAGES_PER_DIALOG_DAILY : MAX_PAGES_PER_DIALOG_YEAR;
        final HashSet<Integer> seenMids = new HashSet<>();

        int totalAdded = 0;
        int pagesUsed = 0;
        // Own channels & Saved Messages use getHistory directly (100% of items are user's own,
        // and search(from_id=self) can miss forwarded posts inside Saved Messages).
        boolean useHistoryFallback = dt.isOwnChannel || isSavedMessages;

        if (wm == null) {
            // === Initial clean top-down scan: guarantees a strictly contiguous [lastDoneMinMid .. anchorMaxMid] ===
            DayBucketStore acc = new DayBucketStore();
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

            while (!cancelRequested.get() && pagesUsed < pageBudget) {
                waitForFlood();
                if (cancelRequested.get()) break;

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
                if (!(resp instanceof TLGen_messages_Messages)) {
                    hadError = true;
                    break;
                }
                pagesUsed++;
                chunkPages++;
                final TLGen_messages_Messages res = (TLGen_messages_Messages) resp;
                if (res.chats != null && !res.chats.isEmpty()) mc.putChats(res.chats, false);
                if (!useHistoryFallback && expectedSelfCount < 0) {
                    if (res instanceof TLGen_messages_Messages_messagesSlice || res instanceof TLGen_messages_Messages_channelMessages) {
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
                    if (m instanceof TLRPC.TL_messageEmpty || m instanceof TLRPC.TL_messageService) continue;

                    if (dt.isOwnChannel) {
                        acc.addOwnChannelPost(m, year, dt.dialogId, dt.title, cal);
                        chunkAdded++;
                        totalAdded++;
                    } else if (isOwnOutgoingMessage(m, selfId, isSavedMessages)) {
                        acc.addOwnMessage(m, year, dt.dialogId, dt.isGroup, dt.title, linkedChId, mc, cal, hl);
                        chunkAdded++;
                        totalAdded++;
                        if (!useHistoryFallback) ownSearchSeen++;
                    }
                }
                if (pageMinId != Integer.MAX_VALUE && pageMinId < lastDoneMinMid) {
                    lastDoneMinMid = pageMinId;
                }

                final boolean isNonSliceFull = (res instanceof TLGen_messages_Messages_messages);
                if (passedMinDate || isNonSliceFull || pageMinId == Integer.MAX_VALUE || pageMinId <= 1 || pageMinId == offsetId) {
                    reachedOldEnd = true;
                    break;
                }
                offsetId = pageMinId;

                if (chunkPages >= CHECKPOINT_EVERY_PAGES && anchorMaxMid > 0 && lastDoneMinMid != Integer.MAX_VALUE) {
                    commitDeltaAndWatermark(acc, year, dt.dialogId, dt.isOwnChannel, anchorMaxMid, lastDoneMinMid, false, hl);
                    if (chunkAdded > 0 && onChunk != null) onChunk.onCommitted(chunkAdded);
                    acc = new DayBucketStore();
                    hl = new YearHighlight();
                    chunkAdded = 0;
                    chunkPages = 0;
                }
            }

            // Safety verification: if server search(from_id=self) stopped early WITHOUT crossing minDate
            // (including inexact/truncated private-chat search indexes) OR returned fewer hits than its own
            // reported count, walk getHistory with the SAME seenMids set so zero own messages are missed
            // and zero incoming messages are ever saved.
            final boolean truncatedPrivateSearch = !everUsedHistory && !dt.isGroup && reachedOldEnd && !hadError
                && !cancelRequested.get() && dt.topDate >= minDate && dt.topMessage > 0
                && lastDoneMinMid > 1 && lastDoneMinMid != Integer.MAX_VALUE
                && (ownSearchSeen == 0 || (expectedSelfCount > 0 && ownSearchSeen + 5 < expectedSelfCount) || searchInexact);
            final boolean underCounted = !everUsedHistory && reachedOldEnd && !hadError && !cancelRequested.get()
                && !searchInexact && expectedSelfCount > 0 && (ownSearchSeen + 5 < expectedSelfCount)
                && (!dt.isGroup || expectedSelfCount <= 20_000);
            final boolean emptyActivePrivate = !everUsedHistory && !dt.isGroup && reachedOldEnd && !hadError
                && !cancelRequested.get() && ownSearchSeen == 0 && dt.topDate >= minDate && dt.topMessage > 0;
            if ((underCounted || emptyActivePrivate || truncatedPrivateSearch) && pagesUsed < pageBudget) {
                int hOffset = 0;
                int hBudget = dt.isGroup ? Math.min(pageBudget - pagesUsed, 250) : (pageBudget - pagesUsed);
                int hUsed = 0;
                boolean hEnded = false;
                boolean hError = false;
                while (!cancelRequested.get() && hUsed < hBudget) {
                    waitForFlood();
                    if (cancelRequested.get()) break;
                    final Object resp = fetchPage(peer, hOffset, minDate, maxDate, true);
                    if (resp instanceof TLRPC.TL_error) {
                        if (handleFlood((TLRPC.TL_error) resp)) continue;
                        hError = true;
                        break;
                    }
                    if (!(resp instanceof TLGen_messages_Messages)) {
                        hError = true;
                        break;
                    }
                    hUsed++;
                    pagesUsed++;
                    chunkPages++;
                    final TLGen_messages_Messages res = (TLGen_messages_Messages) resp;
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
                        if (m instanceof TLRPC.TL_messageEmpty || m instanceof TLRPC.TL_messageService) continue;
                        if (isOwnOutgoingMessage(m, selfId, isSavedMessages)) {
                            acc.addOwnMessage(m, year, dt.dialogId, dt.isGroup, dt.title, linkedChId, mc, cal, hl);
                            chunkAdded++;
                            totalAdded++;
                        }
                    }
                    if (pageMinId != Integer.MAX_VALUE && pageMinId < lastDoneMinMid) {
                        lastDoneMinMid = pageMinId;
                    }
                    if (passedMinDate || (res instanceof TLGen_messages_Messages_messages)
                        || pageMinId == Integer.MAX_VALUE || pageMinId <= 1 || pageMinId == hOffset) {
                        hEnded = true;
                        break;
                    }
                    hOffset = pageMinId;
                    if (chunkPages >= CHECKPOINT_EVERY_PAGES && chunkAdded > 0 && anchorMaxMid > 0 && lastDoneMinMid != Integer.MAX_VALUE) {
                        commitDeltaAndWatermark(acc, year, dt.dialogId, dt.isOwnChannel, anchorMaxMid, lastDoneMinMid, false, hl);
                        if (onChunk != null) onChunk.onCommitted(chunkAdded);
                        acc = new DayBucketStore();
                        hl = new YearHighlight();
                        chunkAdded = 0;
                        chunkPages = 0;
                    }
                }
                if (underCounted && !dt.isGroup && (!hEnded || hError)) {
                    reachedOldEnd = false;
                    hadError = hadError || hError;
                }
            }

            // Never record a watermark if page 0 failed with a network error!
            if (pagesUsed > 0) {
                final boolean done = reachedOldEnd && !hadError && !cancelRequested.get();
                final int finalMax = anchorMaxMid > 0 ? anchorMaxMid : (lastDoneMinMid != Integer.MAX_VALUE ? lastDoneMinMid : 0);
                final int finalMin = lastDoneMinMid != Integer.MAX_VALUE ? lastDoneMinMid : (done ? 1 : finalMax);
                if (finalMax > 0 || done) {
                    commitDeltaAndWatermark(acc, year, dt.dialogId, dt.isOwnChannel,
                        Math.max(1, finalMax), Math.max(1, finalMin), done, hl);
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
        if (!cancelRequested.get() && (dt.topMessage == 0 || dt.topMessage > wm.maxMid)) {
            final DayBucketStore accA = new DayBucketStore();
            final YearHighlight hlA = new YearHighlight();
            int addedA = 0;
            int maxSeenA = Math.max(wm.maxMid, dt.topMessage);
            int offsetId = 0;
            boolean phaseAComplete = false;
            boolean phaseAError = false;
            boolean phaseAUseHistory = useHistoryFallback;

            while (!cancelRequested.get() && pagesUsed < pageBudget) {
                waitForFlood();
                if (cancelRequested.get()) break;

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
                if (!(resp instanceof TLGen_messages_Messages)) {
                    phaseAError = true;
                    break;
                }
                pagesUsed++;
                final TLGen_messages_Messages res = (TLGen_messages_Messages) resp;
                if (res.chats != null && !res.chats.isEmpty()) mc.putChats(res.chats, false);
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
                    if (m instanceof TLRPC.TL_messageEmpty || m instanceof TLRPC.TL_messageService) continue;

                    if (dt.isOwnChannel) {
                        accA.addOwnChannelPost(m, year, dt.dialogId, dt.title, cal);
                        addedA++;
                    } else if (isOwnOutgoingMessage(m, selfId, isSavedMessages)) {
                        accA.addOwnMessage(m, year, dt.dialogId, dt.isGroup, dt.title, linkedChId, mc, cal, hlA);
                        addedA++;
                    }
                }
                if (hitWatermark || passedMinDate || (res instanceof TLGen_messages_Messages_messages)
                    || pageMinId == Integer.MAX_VALUE || pageMinId <= 1 || pageMinId == offsetId) {
                    phaseAComplete = true;
                    break;
                }
                offsetId = pageMinId;
            }

            if (phaseAComplete && !phaseAError && !cancelRequested.get()) {
                curMaxMid = Math.max(curMaxMid, maxSeenA);
                if (addedA > 0 || curMaxMid != wm.maxMid) {
                    commitDeltaAndWatermark(accA, year, dt.dialogId, dt.isOwnChannel, curMaxMid, curMinMid, backfillDone, hlA);
                    if (addedA > 0) {
                        totalAdded += addedA;
                        if (onChunk != null) onChunk.onCommitted(addedA);
                    }
                }
            }
        }

        // Phase B: resume older backfill strictly below wm.minMid (also advances gently during softAuto!).
        if (!cancelRequested.get() && !backfillDone && curMinMid > 1 && curMinMid != Integer.MAX_VALUE
            && (fullBackfill || softAuto) && pagesUsed < pageBudget) {
            DayBucketStore accB = new DayBucketStore();
            YearHighlight hlB = new YearHighlight();
            int chunkAdded = 0;
            int chunkPages = 0;
            int offsetId = curMinMid;
            int lastDoneMinMid = curMinMid;
            boolean reachedOldEnd = false;
            boolean phaseBError = false;
            // Private chats use getHistory in Phase B so truncated server search indexes never hide older messages.
            boolean phaseBUseHistory = useHistoryFallback || !dt.isGroup;

            while (!cancelRequested.get() && pagesUsed < pageBudget) {
                waitForFlood();
                if (cancelRequested.get()) break;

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
                if (!(resp instanceof TLGen_messages_Messages)) {
                    phaseBError = true;
                    break;
                }
                pagesUsed++;
                chunkPages++;
                final TLGen_messages_Messages res = (TLGen_messages_Messages) resp;
                if (res.chats != null && !res.chats.isEmpty()) mc.putChats(res.chats, false);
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
                    if (m instanceof TLRPC.TL_messageEmpty || m instanceof TLRPC.TL_messageService) continue;

                    if (dt.isOwnChannel) {
                        accB.addOwnChannelPost(m, year, dt.dialogId, dt.title, cal);
                        chunkAdded++;
                        totalAdded++;
                    } else if (isOwnOutgoingMessage(m, selfId, isSavedMessages)) {
                        accB.addOwnMessage(m, year, dt.dialogId, dt.isGroup, dt.title, linkedChId, mc, cal, hlB);
                        chunkAdded++;
                        totalAdded++;
                    }
                }
                if (pageMinId != Integer.MAX_VALUE && pageMinId < lastDoneMinMid) {
                    lastDoneMinMid = pageMinId;
                }
                if (passedMinDate || (res instanceof TLGen_messages_Messages_messages)
                    || pageMinId == Integer.MAX_VALUE || pageMinId <= 1 || pageMinId == offsetId) {
                    reachedOldEnd = true;
                    break;
                }
                offsetId = pageMinId;

                if (chunkPages >= CHECKPOINT_EVERY_PAGES && lastDoneMinMid < curMinMid) {
                    curMinMid = lastDoneMinMid;
                    commitDeltaAndWatermark(accB, year, dt.dialogId, dt.isOwnChannel, curMaxMid, curMinMid, false, hlB);
                    if (chunkAdded > 0 && onChunk != null) onChunk.onCommitted(chunkAdded);
                    accB = new DayBucketStore();
                    hlB = new YearHighlight();
                    chunkAdded = 0;
                    chunkPages = 0;
                }
            }

            final boolean nowDone = reachedOldEnd && !phaseBError && !cancelRequested.get();
            if (chunkAdded > 0 || lastDoneMinMid < curMinMid || nowDone) {
                curMinMid = Math.min(curMinMid, lastDoneMinMid);
                backfillDone = backfillDone || nowDone;
                commitDeltaAndWatermark(accB, year, dt.dialogId, dt.isOwnChannel, curMaxMid, curMinMid, backfillDone, hlB);
                if (chunkAdded > 0 && onChunk != null) onChunk.onCommitted(chunkAdded);
            }
        }

        return totalAdded;
    }

    private static boolean isOwnOutgoingMessage(TLRPC.Message m, long selfId, boolean isSavedMessages) {
        if (isSavedMessages) return true;
        if (m.out) return true;
        return m.from_id != null && m.from_id.user_id == selfId;
    }

    private Object fetchPage(TLGen_InputPeer peer, int offsetId, int minDate, int maxDate, boolean useHistory) {
        if (useHistory) {
            final TLMethod_messages_getHistory req = new TLMethod_messages_getHistory();
            req.peer = peer;
            req.offset_id = offsetId;
            req.offset_date = offsetId == 0 ? (maxDate + 1) : 0;
            req.limit = 100;
            return sendSyncWithRetry(req, 24_000L, 2);
        }
        final TLMethod_messages_search req = new TLMethod_messages_search();
        req.peer = peer;
        req.q = "";
        req.from_id = new TLGen_InputPeer_inputPeerSelf();
        req.flags |= TLObject.FLAG_0;
        req.saved_reaction = null; // CRITICAL: default is non-null ArrayList which sets FLAG_3!
        req.filter = new TLGen_MessagesFilter_inputMessagesFilterEmpty();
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
            if (cancelRequested.get()) break;
            final long did = entry[0];
            final int myCnt = (int) entry[1];
            final TLGen_InputPeer peer = mc.getInputPeer(did);
            if (peer == null || peer instanceof TLGen_InputPeer_inputPeerEmpty) continue;
            waitForFlood();
            if (cancelRequested.get()) break;
            // Count messages strictly newer than minDate via getHistory(offset_date=minDate, limit=1)
            final TLMethod_messages_getHistory rStart = new TLMethod_messages_getHistory();
            rStart.peer = peer;
            rStart.offset_date = Math.max(1, minDate);
            rStart.limit = 1;
            final Object respStart = sendSyncWithRetry(rStart, 15_000L, 1);
            if (respStart instanceof TLRPC.TL_error) {
                handleFlood((TLRPC.TL_error) respStart);
                continue;
            }
            if (!(respStart instanceof TLGen_messages_Messages)) continue;
            final TLGen_messages_Messages msStart = (TLGen_messages_Messages) respStart;
            final int newerThanStart;
            if (msStart instanceof TLGen_messages_Messages_messagesSlice) {
                newerThanStart = (msStart.messages != null && !msStart.messages.isEmpty())
                    ? msStart.offset_id_offset
                    : msStart.count;
            } else {
                newerThanStart = msStart.messages != null ? msStart.messages.size() : 0;
            }
            int newerThanEnd = 0;
            if (maxDate < (int) (System.currentTimeMillis() / 1000L) - 60) {
                waitForFlood();
                if (cancelRequested.get()) break;
                final TLMethod_messages_getHistory rEnd = new TLMethod_messages_getHistory();
                rEnd.peer = peer;
                rEnd.offset_date = maxDate + 1;
                rEnd.limit = 1;
                final Object respEnd = sendSyncWithRetry(rEnd, 15_000L, 1);
                if (respEnd instanceof TLRPC.TL_error) {
                    handleFlood((TLRPC.TL_error) respEnd);
                    continue;
                }
                if (respEnd instanceof TLGen_messages_Messages) {
                    final TLGen_messages_Messages msEnd = (TLGen_messages_Messages) respEnd;
                    if (msEnd instanceof TLGen_messages_Messages_messagesSlice && msEnd.messages != null && !msEnd.messages.isEmpty()) {
                        newerThanEnd = Math.max(0, msEnd.offset_id_offset);
                    }
                }
            }
            final int tot = Math.max(0, newerThanStart - newerThanEnd);
            if (tot >= myCnt && tot > 0) {
                synchronized (dbLock) {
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

    /** Scans only local messages_v2 for chosen reactions on foreign channels (never touches network). */
    private void scanLocalForeignReactions(int year, int minDate, int maxDate) {
        final String metaKey = "fav_react_scan_" + year;
        final String prevStr = getMeta(metaKey);
        int lastScanDate = minDate;
        if (!TextUtils.isEmpty(prevStr)) {
            try { lastScanDate = Math.max(minDate, Integer.parseInt(prevStr)); } catch (Exception ignore) {}
        }
        final int fromDate = lastScanDate;
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        final MessagesController mc = MessagesController.getInstance(account);
        final DayBucketStore acc = new DayBucketStore();
        final Calendar cal = Calendar.getInstance();
        final AtomicInteger maxSeenDate = new AtomicInteger(fromDate);
        final CountDownLatch latch = new CountDownLatch(1);
        storage.getStorageQueue().postRunnable(() -> {
            SQLiteCursor c = null;
            try {
                c = storage.getDatabase().queryFinalized(String.format(Locale.US,
                    "SELECT uid, date, data FROM messages_v2 WHERE uid < 0 AND mid > 0 AND date > %d AND date <= %d ORDER BY date ASC LIMIT 4000",
                    fromDate, maxDate));
                while (c.next()) {
                    final long uid = c.longValue(0);
                    final int dt = c.intValue(1);
                    if (dt > maxSeenDate.get()) maxSeenDate.set(dt);
                    final TLGen_Chat ch = mc.getChat(-uid);
                    if (ch == null || !ChatObject.isChannelAndNotMegaGroup(ch) || isOwnChannel(ch)) continue;
                    final NativeByteBuffer buf = c.byteBufferValue(2);
                    if (buf == null) continue;
                    TLRPC.Message msg = null;
                    try {
                        msg = TLRPC.Message.TLdeserialize(buf, buf.readInt32(false), false);
                    } catch (Throwable ignore) {
                    } finally {
                        buf.reuse();
                    }
                    if (msg != null && hasChosenReaction(msg)) {
                        acc.addFavChannel(dayKeyFromUnix(dt, cal), year, ch.id, ch.title, 0, 0, 1);
                    }
                }
            } catch (Throwable ignore) {
            } finally {
                if (c != null) c.dispose();
                latch.countDown();
            }
        });
        try { latch.await(8, TimeUnit.SECONDS); } catch (InterruptedException ignore) {}
        if (!acc.favChannels.isEmpty()) {
            commitFavChannelsOnly(acc);
        }
        if (maxSeenDate.get() > fromDate) {
            setMeta(metaKey, String.valueOf(maxSeenDate.get()));
        }
    }

    // ---- Package helpers reused by IosgramWrappedV3Store --------------------------------------

    public int[] getYearBounds(int year) {
        return yearUnixBounds(year);
    }

    public Object sendRpcSync(TLObject req, long timeoutMs) {
        return sendSyncWithRetry(req, timeoutMs, 2);
    }

    public boolean handleRpcFlood(TLRPC.TL_error err) {
        return handleFlood(err);
    }

    public void waitRpcFlood() {
        waitForFlood();
    }

    public boolean sleepRpc(long ms) {
        return sleepInterruptible(ms);
    }

    public Map<Integer, Map<String, Integer>> loadMonthlyTopics(int year) {
        final Map<Integer, Map<String, Integer>> out = new LinkedHashMap<>();
        synchronized (dbLock) {
            if (!dbFile.exists()) return out;
            try (Cursor c = db().rawQuery(
                "SELECT SUBSTR(day_key,6,2), topic_id, SUM(cnt) FROM daily_topics WHERE year=? GROUP BY 1,2",
                new String[]{String.valueOf(year)})) {
                while (c.moveToNext()) {
                    try {
                        final int m = Integer.parseInt(c.getString(0)) - 1;
                        if (m < 0 || m >= 12) continue;
                        final String tid = c.getString(1);
                        final int cnt = c.getInt(2);
                        if (tid == null || cnt <= 0) continue;
                        Map<String, Integer> mm = out.get(m);
                        if (mm == null) out.put(m, mm = new LinkedHashMap<>());
                        mm.put(tid, cnt);
                    } catch (NumberFormatException ignore) {}
                }
            } catch (Throwable ignore) {}
        }
        return out;
    }

    public List<String> loadActiveDayKeys(int year) {
        final List<String> out = new ArrayList<>();
        synchronized (dbLock) {
            if (!dbFile.exists()) return out;
            try (Cursor c = db().rawQuery(
                "SELECT day_key FROM daily_totals WHERE year=? AND msg_count>0 ORDER BY day_key ASC",
                new String[]{String.valueOf(year)})) {
                while (c.moveToNext()) {
                    final String dk = c.getString(0);
                    if (!TextUtils.isEmpty(dk)) out.add(dk);
                }
            } catch (Throwable ignore) {}
        }
        return out;
    }

    // ---- Network helpers ----------------------------------------------------------------------

    private Object sendSync(TLObject req, long timeoutMs) {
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
        return box[0];
    }

    private Object sendSyncWithRetry(TLObject req, long timeoutMs, int maxRetries) {
        for (int attempt = 0; attempt <= maxRetries && !cancelRequested.get(); attempt++) {
            final Object resp = sendSync(req, timeoutMs);
            if (resp != null) return resp;
            if (attempt < maxRetries && !sleepInterruptible(1400L * (attempt + 1))) {
                return null;
            }
        }
        return null;
    }

    private boolean handleFlood(TLRPC.TL_error err) {
        if (err == null || err.text == null) return false;
        int sec = 0;
        if (err.text.startsWith("FLOOD_WAIT_")) {
            try { sec = Math.max(1, Integer.parseInt(err.text.substring("FLOOD_WAIT_".length()))); } catch (Exception e) { sec = 5; }
        } else if (err.text.startsWith("FLOOD_PREMIUM_WAIT_")) {
            try { sec = Math.max(1, Integer.parseInt(err.text.substring("FLOOD_PREMIUM_WAIT_".length()))); } catch (Exception e) { sec = 5; }
        }
        if (sec <= 0) return false;
        final long until = System.currentTimeMillis() + Math.min(180, sec + 1) * 1000L;
        while (true) {
            final long cur = floodUntilMs.get();
            if (until <= cur || floodUntilMs.compareAndSet(cur, until)) break;
        }
        waitForFlood();
        return !cancelRequested.get();
    }

    private void waitForFlood() {
        while (!cancelRequested.get()) {
            final long rem = floodUntilMs.get() - System.currentTimeMillis();
            if (rem <= 0L) return;
            sleepInterruptible(Math.min(rem, 500L));
        }
    }

    private boolean sleepInterruptible(long ms) {
        long rem = ms;
        while (rem > 0L && !cancelRequested.get()) {
            try {
                Thread.sleep(Math.min(rem, 400L));
            } catch (InterruptedException e) {
                return false;
            }
            rem -= 400L;
        }
        return !cancelRequested.get();
    }

    // ---- Classification & peer helpers --------------------------------------------------------

    public static boolean isOwnChannel(TLGen_Chat chat) {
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
            final ArrayList<TLGen_Dialog> dlgs = mc.getDialogs(folder);
            if (dlgs == null) continue;
            for (TLGen_Dialog d : dlgs) {
                if (!DialogObject.isChatDialog(d.id)) continue;
                final TLGen_Chat ch = mc.getChat(-d.id);
                if (ch == null || !ChatObject.isChannelAndNotMegaGroup(ch) || isOwnChannel(ch)) continue;
                final TLGen_ChatFull full = mc.getChatFull(ch.id);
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
            final TLGen_User u = mc.getUser(did);
            if (u != null) {
                final String n = UserObject.getUserName(u);
                if (hasVisibleChars(n)) return n.trim();
                final String uname = UserObject.getPublicUsername(u);
                if (hasVisibleChars(uname)) return "@" + uname.trim();
                if (u.deleted) return IosgramConfig.t("Удалённый аккаунт", "Deleted Account");
            }
        } else if (DialogObject.isChatDialog(did)) {
            final TLGen_Chat c = mc.getChat(-did);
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

    private static final class DayBucketStore {
        final HashMap<String, DayTotalDelta> totals = new HashMap<>();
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
        final IosgramWrappedV3Store.OutgoingBatch v3Batch = new IosgramWrappedV3Store.OutgoingBatch();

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

        void addOwnChannelPost(TLRPC.Message m, int year, long did, String title, Calendar cal) {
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

        void addOwnMessage(TLRPC.Message m, int year, long did, boolean isGroup, String title,
                           Long linkedForeignChId, MessagesController mc, Calendar cal, YearHighlight hl) {
            cal.setTimeInMillis(m.date * 1000L);
            final int hour = cal.get(Calendar.HOUR_OF_DAY);
            final String dk = String.format(Locale.US, "%04d-%02d-%02d",
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH));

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
                if (m.fwd_from.from_id instanceof TLGen_Peer_peerChannel) {
                    final long chId = m.fwd_from.from_id.channel_id;
                    final TLGen_Chat ch = mc.getChat(chId);
                    if (ch == null || !isOwnChannel(ch)) {
                        final String chTitle = ch != null && !TextUtils.isEmpty(ch.title)
                            ? ch.title : m.fwd_from.from_name;
                        addFavChannel(dk, year, chId, chTitle, 1, 0, 0);
                    }
                }
            }

            // Comment in linked discussion group of a foreign channel
            if (linkedForeignChId != null && linkedForeignChId > 0) {
                final TLGen_Chat fch = mc.getChat(linkedForeignChId);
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
                && media.webpage != null && !(media.webpage instanceof TLGen_WebPage_webPageEmpty)) {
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
                v3Batch.record(dk, hour, m.date, did, txt);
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

                // Full grapheme emoji extraction (skip TL_messageEntityCustomEmoji alt chars,
                // inline-bot outputs, and bot messages with inline keyboards)
                if (m.via_bot_id == 0L && !(m.reply_markup instanceof TLRPC.TL_replyInlineMarkup)) {
                    HashMap<String, Integer> em = emojis.get(dk);
                    if (em == null) emojis.put(dk, em = new HashMap<>());
                    collectEmojis(stripCustomEmojiSpans(txt, m.entities), em);
                }

                // Significant words
                HashMap<String, Integer> wm = words.get(dk);
                if (wm == null) words.put(dk, wm = new HashMap<>());
                t.words += collectWords(txt, wm);
            }
        }
    }

    // ---- Atomic SQLite commits ----------------------------------------------------------------

    private void commitDeltaAndWatermark(DayBucketStore acc, int year, long dialogId, boolean isOwnChannel,
                                         int maxMid, int minMid, boolean backfillDone, YearHighlight hl) {
        synchronized (dbLock) {
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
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
                        + "last_sync_ts=? WHERE year=? AND dialog_id=?",
                    new Object[]{maxMid, minMid, minMid, minMid, backfillDone ? 1 : 0, nowSec, year, dialogId});

                d.setTransactionSuccessful();
                dataRevision.incrementAndGet();
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                d.endTransaction();
            }
        }
        if (acc.v3Batch != null && !acc.v3Batch.isEmpty()) {
            IosgramWrappedV3Store.getInstance(account).flushOutgoingBatch(year, acc.v3Batch);
            acc.v3Batch.clear();
        }
    }

    private void commitFavChannelsOnly(DayBucketStore acc) {
        synchronized (dbLock) {
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                insertFavChannelsInTx(d, acc);
                d.setTransactionSuccessful();
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                d.endTransaction();
            }
        }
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
                    + "last_sync_ts INTEGER DEFAULT 0, PRIMARY KEY(year, dialog_id))");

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
            onCreate(db);
        }

        @Override
        public void onOpen(SQLiteDatabase db) {
            super.onOpen(db);
            if (db == null || db.isReadOnly()) return;
            try {
                boolean done = false;
                try (Cursor c = db.rawQuery("SELECT v FROM sync_meta WHERE k = 'pm_year_scoped_v1'", null)) {
                    done = c.moveToFirst();
                }
                if (!done) {
                    final int curYear = Calendar.getInstance().get(Calendar.YEAR);
                    db.execSQL("DELETE FROM profile_music_cache WHERE year < ?", new Object[]{curYear});
                    db.execSQL("INSERT OR REPLACE INTO sync_meta(k, v) VALUES('pm_year_scoped_v1', '1')");
                }
            } catch (Throwable ignore) {}
        }

        @Override
        public void onDowngrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            FileLog.d("IosgramWrappedStore: downgrading wrapped DB from v" + oldVersion + " to v" + newVersion + " (preserving compatible tables)");
            // Preserve user's collected v6 stats if an experimental v7+ build only added tables or columns.
            // Recreate any individual core table only if a required v6 column is missing.
            final String[][] required = {
                {"daily_totals", "day_key", "year", "msg_count", "chars", "words", "hours_csv"},
                {"daily_peers", "day_key", "year", "dialog_id", "is_group", "name", "msg_count"},
                {"peer_balance", "year", "dialog_id", "total_in_dialog"},
                {"daily_emoji", "day_key", "year", "emoji", "cnt"},
                {"sticker_meta", "doc_id", "alt_emoji", "doc_blob"},
                {"daily_stickers", "day_key", "year", "doc_id", "cnt"},
                {"daily_words", "day_key", "year", "word", "cnt"},
                {"daily_own_channels", "day_key", "year", "dialog_id", "title", "post_count"},
                {"daily_fav_channels", "day_key", "year", "channel_id", "title"},
                {"year_highlights", "year", "first_ts", "longest_len"},
                {"dialog_watermarks", "year", "dialog_id", "max_mid", "min_mid", "backfill_done"},
                {"daily_topics", "day_key", "year", "topic_id", "sample_words", "cnt"},
                {"daily_music", "day_key", "year", "source_type", "track_key", "title", "artist", "genre", "cnt"},
                {"profile_music_cache", "year", "idx", "title", "artist"},
                {"daily_artist_mentions", "day_key", "year", "artist_key", "display_name", "cnt"},
                {"artist_genre_cache", "artist_key", "genre"},
                {"sync_meta", "k", "v"}
            };
            for (String[] spec : required) {
                final String table = spec[0];
                boolean ok = false;
                try (Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
                    final HashSet<String> cols = new HashSet<>();
                    while (c.moveToNext()) {
                        cols.add(c.getString(1));
                    }
                    if (!cols.isEmpty()) {
                        ok = true;
                        for (int i = 1; i < spec.length; i++) {
                            if (!cols.contains(spec[i])) {
                                ok = false;
                                break;
                            }
                        }
                    }
                } catch (Throwable ignore) {
                    ok = false;
                }
                if (!ok) {
                    try { db.execSQL("DROP TABLE IF EXISTS " + table); } catch (Throwable ignore) {}
                }
            }
            onCreate(db);
        }
    }
}
