package org.telegram.ui.iosgram;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.text.TextUtils;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Companion WAL SQLite database ({@code wrapped_v3_u<account>.db}, {@code DB_VERSION = 1})
 * storing all Wrapped v3 tables.
 *
 * <p>CRITICAL: Kept strictly separate from {@link IosgramWrappedStore}'s {@code wrapped_u<account>.db}
 * (which stays at {@code DB_VERSION = 6}) so installing a rollback APK over this build never triggers
 * an Android SQLite downgrade crash.
 */
public final class IosgramWrappedV3Store {

    private static final int DB_VERSION = 1;
    private static final int MAX_PEER_HISTORY_MSGS = 10_000;
    private static final int MAX_LOCAL_BACKFILL_MSGS = 40_000;
    private static final long QUERY_CACHE_TTL_SEC = 30L * 86400L;

    private static final IosgramWrappedV3Store[] INSTANCES = new IosgramWrappedV3Store[UserConfig.MAX_ACCOUNT_COUNT];

    public static IosgramWrappedV3Store getInstance(int account) {
        final int idx = Math.max(0, Math.min(UserConfig.MAX_ACCOUNT_COUNT - 1, account));
        synchronized (IosgramWrappedV3Store.class) {
            if (INSTANCES[idx] == null) {
                INSTANCES[idx] = new IosgramWrappedV3Store(idx);
            }
            return INSTANCES[idx];
        }
    }

    public static void deleteAllAccounts() {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            final IosgramWrappedV3Store s;
            synchronized (IosgramWrappedV3Store.class) {
                s = INSTANCES[i];
            }
            if (s != null) {
                s.deleteAll();
            } else {
                final File f = new File(IosgramWrappedStore.storageDir(), "wrapped_v3_u" + i + ".db");
                deleteDbFiles(f);
            }
        }
    }

    public interface ProgressCallback {
        void onProgress(int done, int total, int itemsProcessed, String detail);
    }

    /** Cached LLM run + cards loaded from SQLite for instant offline rendering. */
    public static final class UserQuote {
        public final String text;
        public final String chat;
        public final int dateSec;
        public final String tag;

        public UserQuote(String text, String chat, int dateSec, String tag) {
            this.text = text != null ? text.trim() : "";
            this.chat = chat != null ? chat.trim() : "";
            this.dateSec = dateSec;
            this.tag = tag != null ? tag.trim() : "";
        }
    }

    /** Loads user-pinned full-message quotes for {@code year} (stored strictly locally, NEVER sent to LLM). */
    public List<UserQuote> loadUserQuotes(int year) {
        final List<UserQuote> out = new ArrayList<>();
        final String raw = getMeta("user_quotes_" + year);
        if (TextUtils.isEmpty(raw)) return out;
        try {
            final org.json.JSONArray arr = new org.json.JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                final org.json.JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                final String t = o.optString("text", "").trim();
                if (!t.isEmpty()) {
                    out.add(new UserQuote(t, o.optString("chat", ""), o.optInt("date", 0), o.optString("tag", "")));
                }
            }
        } catch (Throwable ignore) {}
        return out;
    }

    /** Saves up to 6 user-pinned full-message quotes for {@code year} in {@code v3_meta} (never exported to AI). */
    public void saveUserQuotes(int year, List<UserQuote> quotes) {
        try {
            final org.json.JSONArray arr = new org.json.JSONArray();
            if (quotes != null) {
                for (int i = 0; i < Math.min(6, quotes.size()); i++) {
                    final UserQuote q = quotes.get(i);
                    if (q == null || q.text.isEmpty()) continue;
                    final org.json.JSONObject o = new org.json.JSONObject();
                    o.put("text", q.text);
                    o.put("chat", q.chat);
                    o.put("date", q.dateSec);
                    o.put("tag", q.tag);
                    arr.put(o);
                }
            }
            setMeta("user_quotes_" + year, arr.toString());
        } catch (Throwable ignore) {}
    }

    /**
     * Scans locally cached outgoing messages in {@code cache4.db} to offer full-message candidates
     * for the user's private "Quote of the Year" picker. Never leaves the device.
     */
    public List<UserQuote> loadQuoteCandidatesBlocking(int year, IosgramWrappedStore.PeriodStats stats, int limit) {
        final int cap = Math.max(10, Math.min(120, limit));
        final List<UserQuote> scored = new ArrayList<>();
        final Set<String> seenNorm = new HashSet<>();

        if (stats != null && stats.highlight != null) {
            if (!TextUtils.isEmpty(stats.highlight.firstText) && stats.highlight.firstText.trim().length() >= 8) {
                final String t = stats.highlight.firstText.trim();
                if (seenNorm.add(t.toLowerCase(Locale.ROOT))) {
                    scored.add(new UserQuote(t, stats.highlight.firstChat, stats.highlight.firstTs, "first"));
                }
            }
            if (!TextUtils.isEmpty(stats.highlight.longestText) && stats.highlight.longestText.trim().length() >= 18) {
                final String t = stats.highlight.longestText.trim();
                if (seenNorm.add(t.toLowerCase(Locale.ROOT))) {
                    scored.add(new UserQuote(t, stats.highlight.longestChat, stats.highlight.longestTs, "longest"));
                }
            }
        }

        final Calendar c0 = Calendar.getInstance();
        c0.set(year, Calendar.JANUARY, 1, 0, 0, 0);
        c0.set(Calendar.MILLISECOND, 0);
        final int startSec = (int) (c0.getTimeInMillis() / 1000L);
        c0.set(year + 1, Calendar.JANUARY, 1, 0, 0, 0);
        final int endSec = (int) (c0.getTimeInMillis() / 1000L) - 1;

        final Set<Long> excluded = IosgramWrappedSecrets.getExcludedDialogs(account);
        final Map<Long, String> titleCache = new HashMap<>();
        final List<UserQuote> pool = new ArrayList<>();
        final int[] monthCounts = new int[12];
        final Calendar mc = Calendar.getInstance();

        final CountDownLatch latch = new CountDownLatch(1);
        IosgramWalReadPool.postRead(account, (org.telegram.SQLite.SQLiteDatabase walDb) -> {
            SQLiteCursor c = null;
            try {
                c = walDb.queryFinalized(String.format(Locale.US,
                    "SELECT uid, date, data FROM messages_v2 WHERE date >= %d AND date <= %d AND out = 1 AND mid > 0 ORDER BY RANDOM() LIMIT 3200",
                    startSec, endSec));
                while (c.next() && pool.size() < cap * 3) {
                    final long uid = c.longValue(0);
                    final int dt = c.intValue(1);
                    if (DialogObject.isEncryptedDialog(uid) || uid == 777000L || uid == 42777L) continue;
                    if (excluded.contains(uid) || IosgramHiddenChats.isHidden(account, uid)) continue;
                    final NativeByteBuffer buf = c.byteBufferValue(2);
                    if (buf == null) continue;
                    TLRPC.Message msg = null;
                    try {
                        msg = TLRPC.Message.TLdeserialize(buf, buf.readInt32(false), false);
                    } catch (Throwable ignore) {
                    } finally {
                        buf.reuse();
                    }
                    if (msg == null || msg.fwd_from != null || TextUtils.isEmpty(msg.message)) continue;
                    final String text = msg.message.replace('\n', ' ').replaceAll("\\s+", " ").trim();
                    if (text.length() < 18 || text.length() > 220) continue;
                    if (text.startsWith("/") || text.contains("http://") || text.contains("https://") || text.contains("t.me/")) continue;
                    if (isQuoteNoise(text)) continue;
                    if (text.indexOf(' ') < 0) continue;
                    final String norm = text.toLowerCase(Locale.ROOT);
                    if (!seenNorm.add(norm)) continue;
                    mc.setTimeInMillis(dt * 1000L);
                    final int mo = Math.max(0, Math.min(11, mc.get(Calendar.MONTH)));
                    if (monthCounts[mo] >= Math.max(4, cap / 6)) continue;
                    monthCounts[mo]++;
                    String chatName = titleCache.get(uid);
                    if (chatName == null) {
                        chatName = resolveLocalChatTitle(uid);
                        titleCache.put(uid, chatName);
                    }
                    if (chatName.isEmpty()) continue; // skip bots
                    pool.add(new UserQuote(text, chatName, dt, ""));
                }
            } catch (Throwable ignore) {
            } finally {
                if (c != null) try { c.dispose(); } catch (Throwable ignore) {}
                latch.countDown();
            }
        }, latch::countDown);
        try { latch.await(8, TimeUnit.SECONDS); } catch (InterruptedException ignore) {}

        Collections.sort(pool, new Comparator<UserQuote>() {
            @Override
            public int compare(UserQuote a, UserQuote b) {
                return Integer.compare(quoteExpressiveness(b.text), quoteExpressiveness(a.text));
            }
        });
        for (UserQuote q : pool) {
            if (scored.size() >= cap) break;
            scored.add(q);
        }
        return scored;
    }

    private static boolean isQuoteNoise(String text) {
        if (text == null || text.isEmpty()) return true;
        final String low = text.toLowerCase(Locale.ROOT);
        if (low.contains("назовите код") || low.contains("код подтверждения") || low.contains("никому не сообщайте")
                || low.contains("одноразов") || low.contains("действуют только") || low.contains("пароль для входа")
                || low.contains("код авторизации") || low.contains("verification code") || low.contains("login code")
                || low.contains("do not share") || low.contains("one-time")) {
            return true;
        }
        int digits = 0;
        for (int i = 0; i < text.length(); i++) {
            final char ch = text.charAt(i);
            if (ch >= '0' && ch <= '9') digits++;
        }
        return digits >= 6 && text.length() < 60;
    }

    private String resolveLocalChatTitle(long uid) {
        try {
            final MessagesController mc = MessagesController.getInstance(account);
            if (uid > 0L) {
                final TLRPC.User u = mc.getUser(uid);
                if (u != null && (u.bot || u.support)) return "";
                if (u != null) {
                    final String fn = u.first_name != null ? u.first_name.trim() : "";
                    final String ln = u.last_name != null ? u.last_name.trim() : "";
                    final String full = (fn + " " + ln).trim();
                    return full.isEmpty() ? "Чат" : full;
                }
            } else {
                final TLRPC.Chat ch = mc.getChat(-uid);
                if (ch != null && !TextUtils.isEmpty(ch.title)) return ch.title.trim();
            }
        } catch (Throwable ignore) {}
        return "Чат";
    }

    private static int quoteExpressiveness(String s) {
        int score = 0;
        final int len = s.length();
        if (len >= 32 && len <= 135) score += 20;
        else if (len >= 22 && len <= 180) score += 10;
        if (s.indexOf('!') >= 0) score += 12;
        if (s.indexOf('?') >= 0) score += 8;
        if (s.indexOf('«') >= 0 || s.indexOf('"') >= 0 || s.indexOf('—') >= 0 || s.indexOf(':') >= 0) score += 8;
        final int words = s.split("\\s+").length;
        if (words >= 5 && words <= 22) score += 14;
        return score;
    }

    public static final class CachedRun {
        public final int year;
        public final String summaryHash;
        public final String summaryJson;
        public final String provider;
        public final String model;
        public final long createdAt;
        public final int sentCount;
        public final IosgramWrappedNarrative.WrappedNarrativeV1 narrative;
        public final Map<String, List<String>> cardImagePaths = new LinkedHashMap<>();
        public final Map<String, List<IosgramWrappedCore.ImageCandidate>> cardCandidates = new LinkedHashMap<>();

        CachedRun(int year, String summaryHash, String summaryJson, String provider, String model,
                  long createdAt, int sentCount, IosgramWrappedNarrative.WrappedNarrativeV1 narrative) {
            this.year = year;
            this.summaryHash = summaryHash;
            this.summaryJson = summaryJson;
            this.provider = provider;
            this.model = model;
            this.createdAt = createdAt;
            this.sentCount = sentCount;
            this.narrative = narrative;
        }
    }

    /** Lightweight in-memory accumulator attached to {@link IosgramWrappedStore} commits. */
    public static final class OutgoingBatch {
        final Map<String, int[]> ext = new HashMap<>(); // dk -> [short, long, caps, ellipsis, lower, burst, dayChars, dayCnt, nightChars, nightCnt]
        final Map<String, Integer> phrases = new HashMap<>();
        final Map<String, Integer> entities = new HashMap<>();
        final Map<String, String> entityKinds = new HashMap<>();
        final Map<String, Integer> dayNightTopics = new HashMap<>(); // "D|tid" or "N|tid" -> cnt
        long lastTs;
        long lastDialogId;

        public void record(String dayKey, int hour, int unixTs, long dialogId, String text) {
            if (TextUtils.isEmpty(text) || TextUtils.isEmpty(dayKey)) return;
            final IosgramWrappedEntities.MessageHabits h = IosgramWrappedEntities.analyzeHabits(text);
            int[] row = ext.get(dayKey);
            if (row == null) ext.put(dayKey, row = new int[10]);
            if (h.isShort) row[0]++;
            if (h.isLong) row[1]++;
            if (h.isCaps) row[2]++;
            if (h.hasEllipsis) row[3]++;
            if (h.isLowercase) row[4]++;
            if (dialogId == lastDialogId && lastTs > 0 && Math.abs(unixTs - lastTs) <= 20) row[5]++;
            lastTs = unixTs;
            lastDialogId = dialogId;

            final boolean isNight = hour >= 0 && hour < 6;
            if (isNight) {
                row[8] += Math.min(2000, text.length());
                row[9]++;
            } else {
                row[6] += Math.min(2000, text.length());
                row[7]++;
            }

            if (phrases.size() < 4000) {
                IosgramWrappedEntities.extractPhrases(text, phrases);
            }
            if (entities.size() < 2000) {
                IosgramWrappedEntities.extractFromText(text, entities, entityKinds);
            }
            final HashMap<String, Integer> tm = new HashMap<>();
            IosgramWrappedTopics.accumulateTextTopics(text, tm, null);
            final String pref = isNight ? "N|" : "D|";
            for (Map.Entry<String, Integer> e : tm.entrySet()) {
                final String k = pref + e.getKey();
                final Integer prev = dayNightTopics.get(k);
                dayNightTopics.put(k, (prev == null ? 0 : prev) + e.getValue());
            }
        }

        public boolean isEmpty() {
            return ext.isEmpty() && phrases.isEmpty() && entities.isEmpty() && dayNightTopics.isEmpty();
        }

        public void clear() {
            ext.clear();
            phrases.clear();
            entities.clear();
            entityKinds.clear();
            dayNightTopics.clear();
        }
    }

    private final int account;
    private final File dbFile;
    private final Object dbLock = new Object();
    private DbHelper dbHelper;

    private IosgramWrappedV3Store(int account) {
        this.account = account;
        this.dbFile = new File(IosgramWrappedStore.storageDir(), "wrapped_v3_u" + account + ".db");
    }

    private SQLiteDatabase db() {
        synchronized (dbLock) {
            if (dbHelper == null) {
                IosgramWrappedStore.storageDir();
                dbHelper = new DbHelper(dbFile.getAbsolutePath());
            }
            return dbHelper.getWritableDatabase();
        }
    }

    public boolean exists() {
        return dbFile.exists() && dbFile.length() > 0L;
    }

    public long getStorageSizeBytes() {
        long sum = 0L;
        final String base = dbFile.getAbsolutePath();
        for (File f : new File[]{dbFile, new File(base + "-wal"), new File(base + "-shm")}) {
            if (f.exists()) sum += f.length();
        }
        return sum;
    }

    public void checkOwnerIsolation(long currentUserId) {
        if (currentUserId == 0L || !dbFile.exists()) return;
        synchronized (dbLock) {
            final String stored = getMetaLocked("owner_user_id");
            if (TextUtils.isEmpty(stored)) {
                setMetaLocked("owner_user_id", String.valueOf(currentUserId));
            } else if (!stored.equals(String.valueOf(currentUserId))) {
                deleteAll();
                setMetaLocked("owner_user_id", String.valueOf(currentUserId));
            }
        }
    }

    public String getMeta(String key) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return null;
            return getMetaLocked(key);
        }
    }

    public void setMeta(String key, String value) {
        synchronized (dbLock) {
            setMetaLocked(key, value);
        }
    }

    private String getMetaLocked(String key) {
        try (Cursor c = db().rawQuery("SELECT v FROM v3_meta WHERE k = ?", new String[]{key})) {
            return c.moveToFirst() ? c.getString(0) : null;
        } catch (Throwable ignore) {
            return null;
        }
    }

    private void setMetaLocked(String key, String value) {
        try {
            final ContentValues cv = new ContentValues();
            cv.put("k", key);
            cv.put("v", value != null ? value : "");
            db().insertWithOnConflict("v3_meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** Flushes an accumulated {@link OutgoingBatch} into v3 tables atomically. */
    public void flushOutgoingBatch(int year, OutgoingBatch batch) {
        if (batch == null || batch.isEmpty()) return;
        synchronized (dbLock) {
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                for (Map.Entry<String, int[]> e : batch.ext.entrySet()) {
                    final int[] r = e.getValue();
                    d.execSQL(
                        "INSERT OR IGNORE INTO daily_totals_ext(day_key,year,short_cnt,long_cnt,caps_cnt,ellipsis_cnt,"
                            + "lower_cnt,burst_cnt,day_chars,day_cnt,night_chars,night_cnt) VALUES(?,?,0,0,0,0,0,0,0,0,0,0)",
                        new Object[]{e.getKey(), year});
                    d.execSQL(
                        "UPDATE daily_totals_ext SET short_cnt=short_cnt+?,long_cnt=long_cnt+?,caps_cnt=caps_cnt+?,"
                            + "ellipsis_cnt=ellipsis_cnt+?,lower_cnt=lower_cnt+?,burst_cnt=burst_cnt+?,"
                            + "day_chars=day_chars+?,day_cnt=day_cnt+?,night_chars=night_chars+?,night_cnt=night_cnt+? "
                            + "WHERE day_key=?",
                        new Object[]{r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8], r[9], e.getKey()});
                }
                for (Map.Entry<String, Integer> e : batch.phrases.entrySet()) {
                    if (e.getValue() == null || e.getValue() <= 0) continue;
                    d.execSQL("INSERT OR IGNORE INTO daily_phrases(year,phrase,cnt) VALUES(?,?,0)",
                        new Object[]{year, e.getKey()});
                    d.execSQL("UPDATE daily_phrases SET cnt=cnt+? WHERE year=? AND phrase=?",
                        new Object[]{e.getValue(), year, e.getKey()});
                }
                for (Map.Entry<String, Integer> e : batch.entities.entrySet()) {
                    if (e.getValue() == null || e.getValue() <= 0) continue;
                    final String kind = batch.entityKinds.get(e.getKey());
                    d.execSQL("INSERT OR IGNORE INTO daily_entities(year,name,kind,cnt) VALUES(?,?,?,0)",
                        new Object[]{year, e.getKey(), kind != null ? kind : ""});
                    d.execSQL("UPDATE daily_entities SET cnt=cnt+? WHERE year=? AND name=?",
                        new Object[]{e.getValue(), year, e.getKey()});
                }
                for (Map.Entry<String, Integer> e : batch.dayNightTopics.entrySet()) {
                    final String k = e.getKey();
                    final int bar = k.indexOf('|');
                    if (bar <= 0 || e.getValue() == null || e.getValue() <= 0) continue;
                    final int isNight = k.charAt(0) == 'N' ? 1 : 0;
                    final String tid = k.substring(bar + 1);
                    d.execSQL("INSERT OR IGNORE INTO day_night_topics(year,is_night,topic_id,cnt) VALUES(?,?,?,0)",
                        new Object[]{year, isNight, tid});
                    d.execSQL("UPDATE day_night_topics SET cnt=cnt+? WHERE year=? AND is_night=? AND topic_id=?",
                        new Object[]{e.getValue(), year, isNight, tid});
                }
                // Keep daily_phrases bounded to avoid unbounded disk bloat
                d.execSQL("DELETE FROM daily_phrases WHERE year=? AND cnt=1 AND rowid NOT IN "
                    + "(SELECT rowid FROM daily_phrases WHERE year=? ORDER BY cnt DESC LIMIT 6000)",
                    new Object[]{year, year});
                d.setTransactionSuccessful();
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                d.endTransaction();
            }
        }
    }

    // ---- Stage 0b: Backfill v3 habits/phrases/entities from local cache4.db if needed ---------

    public void backfillV3FromLocalIfNeeded(int year, AtomicBoolean cancelled, ProgressCallback cb) {
        if (hasExtendedDataForYear(year)) return;
        if ("1".equals(getMeta("v3_backfill_done_" + year))) return;
        final IosgramWrappedStore base = IosgramWrappedStore.getInstance(account);
        final int[] bounds = base.getYearBounds(year);
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        if (selfId == 0L) return;

        final OutgoingBatch batch = new OutgoingBatch();
        final Calendar cal = Calendar.getInstance();
        final Set<Long> excluded = IosgramWrappedSecrets.getExcludedDialogs(account);
        final int[] processed = new int[1];
        int lastDate = bounds[0] - 1;

        while (processed[0] < MAX_LOCAL_BACKFILL_MSGS && !cancelled.get()) {
            final int fromDate = lastDate;
            final int[] batchCount = new int[1];
            final int[] maxDateSeen = new int[]{fromDate};
            final CountDownLatch latch = new CountDownLatch(1);
            IosgramWalReadPool.postRead(account, (org.telegram.SQLite.SQLiteDatabase walDb) -> {
                SQLiteCursor c = null;
                try {
                    c = walDb.queryFinalized(String.format(Locale.US,
                        "SELECT uid, date, out, data FROM messages_v2 WHERE date > %d AND date <= %d AND mid > 0 ORDER BY date ASC LIMIT 2000",
                        fromDate, bounds[1]));
                    while (c.next()) {
                        batchCount[0]++;
                        final long uid = c.longValue(0);
                        final int dt = c.intValue(1);
                        final int isOut = c.intValue(2);
                        if (dt > maxDateSeen[0]) maxDateSeen[0] = dt;
                        if (isOut == 0 || DialogObject.isEncryptedDialog(uid) || uid == 777000L || uid == 42777L) continue;
                        if (excluded.contains(uid) || IosgramHiddenChats.isHidden(account, uid)) continue;
                        final NativeByteBuffer buf = c.byteBufferValue(3);
                        if (buf == null) continue;
                        TLRPC.Message msg = null;
                        try {
                            msg = TLRPC.Message.TLdeserialize(buf, buf.readInt32(false), false);
                        } catch (Throwable ignore) {
                        } finally {
                            buf.reuse();
                        }
                        if (msg != null && !TextUtils.isEmpty(msg.message) && msg.fwd_from == null) {
                            cal.setTimeInMillis(dt * 1000L);
                            final String dk = String.format(Locale.US, "%04d-%02d-%02d",
                                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH));
                            batch.record(dk, cal.get(Calendar.HOUR_OF_DAY), dt, uid, msg.message);
                            processed[0]++;
                        }
                    }
                } catch (Throwable ignore) {
                } finally {
                    if (c != null) c.dispose();
                }
            }, latch::countDown);
            try { latch.await(15, TimeUnit.SECONDS); } catch (InterruptedException ignore) { break; }
            if (cb != null) cb.onProgress(processed[0], MAX_LOCAL_BACKFILL_MSGS, processed[0], "");
            if (batchCount[0] < 2000 || maxDateSeen[0] <= fromDate) break;
            lastDate = maxDateSeen[0];
        }
        flushOutgoingBatch(year, batch);
        setMeta("v3_backfill_done_" + year, "1");
        setMeta("v3_backfill_rev_" + year, "28");
    }

    /**
     * Phase 28 deep context builder: cleans old noisy phrases/entities once, detects gender signals,
     * collects signature words, entity context snippets, personal samples, per-peer topics/samples,
     * own-channel post analysis, and quote candidates into {@code v3_meta} (no DB schema bump).
     */
    public void rebuildDeepContextBlocking(int year, IosgramWrappedStore.PeriodStats stats,
                                           boolean force, AtomicBoolean cancelled, ProgressCallback cb) {
        final String revKey = "v3_deep_rev_" + year;
        if (!force && "28".equals(getMeta(revKey))) return;
        final IosgramWrappedStore base = IosgramWrappedStore.getInstance(account);
        final int[] bounds = base.getYearBounds(year);
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        if (selfId == 0L) return;

        final boolean refillPhrases = !"28".equals(getMeta("v3_backfill_rev_" + year));
        if (refillPhrases) {
            synchronized (dbLock) {
                final SQLiteDatabase d = db();
                final String[] ya = new String[]{String.valueOf(year)};
                d.beginTransactionNonExclusive();
                try {
                    d.delete("daily_phrases", "year=?", ya);
                    d.delete("daily_entities", "year=?", ya);
                    d.delete("daily_peer_phrases", "year=?", ya);
                    d.setTransactionSuccessful();
                } catch (Throwable e) {
                    FileLog.e(e);
                } finally {
                    d.endTransaction();
                }
            }
        }

        final Set<Long> excluded = IosgramWrappedSecrets.getExcludedDialogs(account);
        final OutgoingBatch batch = new OutgoingBatch();
        final IosgramWrappedEntities.GenderCounters gc = new IosgramWrappedEntities.GenderCounters();
        final Map<String, Integer> globalWords = new HashMap<>();
        final Map<String, List<String>> entitySnippets = new LinkedHashMap<>();
        final List<String> personalSamples = new ArrayList<>();
        final int[] personalPerMonth = new int[12];
        final Set<String> seenPersonal = new HashSet<>();
        final Calendar cal = Calendar.getInstance();
        final Map<String, Integer> tmpEnt = new HashMap<>();
        final Map<String, String> tmpKinds = new HashMap<>();
        final int[] scanned = new int[1];
        int lastDate = bounds[0] - 1;
        final int maxScan = 60_000;

        while (scanned[0] < maxScan && !cancelled.get()) {
            final int fromDate = lastDate;
            final int[] batchCount = new int[1];
            final int[] maxDateSeen = new int[]{fromDate};
            final CountDownLatch latch = new CountDownLatch(1);
            IosgramWalReadPool.postRead(account, (org.telegram.SQLite.SQLiteDatabase walDb) -> {
                SQLiteCursor c = null;
                try {
                    c = walDb.queryFinalized(String.format(Locale.US,
                        "SELECT uid, date, out, data FROM messages_v2 WHERE date > %d AND date <= %d AND mid > 0 ORDER BY date ASC LIMIT 2000",
                        fromDate, bounds[1]));
                    while (c.next()) {
                        batchCount[0]++;
                        final long uid = c.longValue(0);
                        final int dt = c.intValue(1);
                        final int isOut = c.intValue(2);
                        if (dt > maxDateSeen[0]) maxDateSeen[0] = dt;
                        if (isOut == 0 || DialogObject.isEncryptedDialog(uid) || uid == 777000L || uid == 42777L) continue;
                        if (excluded.contains(uid) || IosgramHiddenChats.isHidden(account, uid)) continue;
                        final NativeByteBuffer buf = c.byteBufferValue(3);
                        if (buf == null) continue;
                        TLRPC.Message msg = null;
                        try {
                            msg = TLRPC.Message.TLdeserialize(buf, buf.readInt32(false), false);
                        } catch (Throwable ignore) {
                        } finally {
                            buf.reuse();
                        }
                        if (msg == null || TextUtils.isEmpty(msg.message) || msg.fwd_from != null) continue;
                        final String rawText = msg.message;
                        scanned[0]++;
                        if (refillPhrases) {
                            if (batch.phrases.size() < 5000) IosgramWrappedEntities.extractPhrases(rawText, batch.phrases);
                            if (batch.entities.size() < 2500) IosgramWrappedEntities.extractFromText(rawText, batch.entities, batch.entityKinds);
                        }
                        IosgramWrappedEntities.accumulateGenderSignals(rawText, gc);
                        if (globalWords.size() < 8000 || (scanned[0] & 3) == 0) {
                            IosgramWrappedEntities.extractInterestingWords(rawText, globalWords);
                        }
                        final String oneLine = rawText.replace('\n', ' ').replaceAll("\\s+", " ").trim();
                        if (oneLine.length() < 12 || oneLine.length() > 260) continue;
                        if (IosgramWrappedEntities.isSensitiveOrServiceText(oneLine)) continue;
                        if (entitySnippets.size() < 40) {
                            tmpEnt.clear();
                            tmpKinds.clear();
                            IosgramWrappedEntities.extractFromText(oneLine, tmpEnt, tmpKinds);
                            for (Map.Entry<String, Integer> ee : tmpEnt.entrySet()) {
                                final String kd = tmpKinds.get(ee.getKey());
                                if (IosgramWrappedEntities.KIND_DOMAIN.equals(kd)) continue;
                                List<String> sl = entitySnippets.get(ee.getKey());
                                if (sl == null && entitySnippets.size() < 40) {
                                    sl = new ArrayList<>();
                                    entitySnippets.put(ee.getKey(), sl);
                                }
                                if (sl != null && sl.size() < 2) {
                                    sl.add(oneLine.length() > 140 ? oneLine.substring(0, 140) : oneLine);
                                }
                            }
                        }
                        if (personalSamples.size() < 90 && oneLine.length() >= 22 && oneLine.indexOf(' ') >= 0
                                && !oneLine.startsWith("/") && !isQuoteNoise(oneLine)) {
                            cal.setTimeInMillis(dt * 1000L);
                            final int mo = Math.max(0, Math.min(11, cal.get(Calendar.MONTH)));
                            final int expr = quoteExpressiveness(oneLine);
                            if (personalPerMonth[mo] < 8 && (expr >= 2 || (scanned[0] % 37 == 0))) {
                                final String key = oneLine.toLowerCase(Locale.ROOT);
                                if (seenPersonal.add(key)) {
                                    personalPerMonth[mo]++;
                                    personalSamples.add(oneLine.length() > 170 ? oneLine.substring(0, 170) : oneLine);
                                }
                            }
                        }
                    }
                } catch (Throwable ignore) {
                } finally {
                    if (c != null) try { c.dispose(); } catch (Throwable ignore) {}
                }
            }, latch::countDown);
            try { latch.await(15, TimeUnit.SECONDS); } catch (InterruptedException ignore) { break; }
            if (batchCount[0] < 2000 || maxDateSeen[0] <= fromDate) break;
            lastDate = maxDateSeen[0];
        }
        if (cancelled.get()) return;

        if (refillPhrases && !batch.isEmpty()) {
            flushOutgoingBatch(year, batch);
        }

        // Top signature words (count >= 3, top 80)
        final List<Map.Entry<String, Integer>> wordEntries = new ArrayList<>();
        for (Map.Entry<String, Integer> e : globalWords.entrySet()) {
            if (e.getValue() != null && e.getValue() >= 3 && e.getKey().length() >= 3) {
                wordEntries.add(e);
            }
        }
        Collections.sort(wordEntries, (a, b) -> Integer.compare(b.getValue(), a.getValue()));

        try {
            final org.json.JSONObject root = new org.json.JSONObject();
            root.put("fem", gc.fem);
            root.put("masc", gc.masc);
            final org.json.JSONArray wa = new org.json.JSONArray();
            for (int i = 0; i < Math.min(80, wordEntries.size()); i++) {
                final org.json.JSONArray pair = new org.json.JSONArray();
                pair.put(wordEntries.get(i).getKey());
                pair.put(wordEntries.get(i).getValue());
                wa.put(pair);
            }
            root.put("sig_words", wa);
            final org.json.JSONObject eco = new org.json.JSONObject();
            for (Map.Entry<String, List<String>> e : entitySnippets.entrySet()) {
                eco.put(e.getKey(), new org.json.JSONArray(e.getValue()));
            }
            root.put("ent_ctx", eco);
            root.put("samples", new org.json.JSONArray(personalSamples));
            setMeta("deep_ctx_v28_" + year, root.toString());
        } catch (Throwable e) {
            FileLog.e(e);
        }

        // Quote candidate pool (top 30)
        try {
            final List<UserQuote> pool = loadQuoteCandidatesBlocking(year, stats, 30);
            final org.json.JSONArray qa = new org.json.JSONArray();
            for (UserQuote q : pool) {
                if (q == null || TextUtils.isEmpty(q.text)) continue;
                if (IosgramWrappedEntities.isSensitiveOrServiceText(q.text)) continue;
                final org.json.JSONObject qo = new org.json.JSONObject();
                qo.put("t", q.text);
                qo.put("c", q.chat != null ? q.chat : "");
                qo.put("d", q.dateSec);
                qa.put(qo);
            }
            setMeta("quote_pool_v28_" + year, qa.toString());
        } catch (Throwable e) {
            FileLog.e(e);
        }

        // Deep-profile top-5 peers (distinctive words + sample snippets)
        if (stats != null && stats.topPeople != null && !cancelled.get()) {
            final MessagesController mc = MessagesController.getInstance(account);
            final org.json.JSONObject peersObj = new org.json.JSONObject();
            int donePeers = 0;
            for (IosgramWrappedStore.PeerAgg p : stats.topPeople) {
                if (donePeers >= 5 || cancelled.get()) break;
                if (p == null || p.isGroup || p.dialogId <= 0L || p.dialogId == selfId) continue;
                if (p.dialogId == 777000L || p.dialogId == 42777L) continue;
                if (excluded.contains(p.dialogId) || IosgramHiddenChats.isHidden(account, p.dialogId)) continue;
                final TLRPC.User u = mc.getUser(p.dialogId);
                if (u != null && (u.bot || u.support)) continue;
                if (cb != null) cb.onProgress(donePeers + 1, 5, donePeers + 1, p.name != null ? p.name : "");
                final org.json.JSONObject po = collectSinglePeerDeep(year, p.dialogId, selfId, bounds,
                    globalWords, refillPhrases, base, cancelled);
                if (po != null) {
                    try { peersObj.put(String.valueOf(p.dialogId), po); } catch (Throwable ignore) {}
                }
                donePeers++;
            }
            setMeta("peer_deep_v28_" + year, peersObj.toString());
        }

        // Deep-analyze primary own channel posts
        if (stats != null && stats.ownChannels != null && !stats.ownChannels.isEmpty() && !cancelled.get()) {
            final IosgramWrappedStore.OwnChannelAgg oc = stats.ownChannels.get(0);
            if (oc != null && oc.dialogId != 0L) {
                final org.json.JSONObject co = collectOwnChannelDeep(oc, bounds, base, cancelled);
                if (co != null) setMeta("own_ch_v28_" + year, co.toString());
            }
        }

        if (refillPhrases) setMeta("v3_backfill_rev_" + year, "28");
        setMeta(revKey, "28");
    }

    private org.json.JSONObject collectSinglePeerDeep(int year, long dialogId, long selfId, int[] bounds,
                                                      Map<String, Integer> globalWords, boolean refillPhrases,
                                                      IosgramWrappedStore base, AtomicBoolean cancelled) {
        final Map<String, Integer> peerWords = new HashMap<>();
        final Map<String, Integer> peerPhrases = new HashMap<>();
        final List<String> allLines = new ArrayList<>();
        final int[] count = new int[1];
        final CountDownLatch latch = new CountDownLatch(1);
        IosgramWalReadPool.postRead(account, (org.telegram.SQLite.SQLiteDatabase walDb) -> {
            SQLiteCursor c = null;
            try {
                c = walDb.queryFinalized(String.format(Locale.US,
                    "SELECT out, data FROM messages_v2 WHERE uid = %d AND date >= %d AND date <= %d AND mid > 0 ORDER BY date DESC LIMIT 1200",
                    dialogId, bounds[0], bounds[1]));
                while (c.next()) {
                    final boolean isOut = c.intValue(0) != 0;
                    final NativeByteBuffer buf = c.byteBufferValue(1);
                    if (buf == null) continue;
                    TLRPC.Message msg = null;
                    try { msg = TLRPC.Message.TLdeserialize(buf, buf.readInt32(false), false); } catch (Throwable ignore) {}
                    finally { buf.reuse(); }
                    if (msg == null || TextUtils.isEmpty(msg.message) || msg.fwd_from != null) continue;
                    count[0]++;
                    if (isOut && refillPhrases && peerPhrases.size() < 1500) {
                        IosgramWrappedEntities.extractPhrases(msg.message, peerPhrases);
                    }
                    IosgramWrappedEntities.extractInterestingWords(msg.message, peerWords);
                    final String one = msg.message.replace('\n', ' ').replaceAll("\\s+", " ").trim();
                    if (one.length() >= 14 && one.length() <= 190 && !one.startsWith("/")
                            && !IosgramWrappedEntities.isSensitiveOrServiceText(one)) {
                        allLines.add((isOut ? "я: " : "собеседник: ") + one);
                    }
                }
            } catch (Throwable ignore) {
            } finally {
                if (c != null) try { c.dispose(); } catch (Throwable ignore) {}
            }
        }, latch::countDown);
        try { latch.await(8, TimeUnit.SECONDS); } catch (InterruptedException ignore) {}

        // Fallback to MTProto getHistory (up to 4 pages) when local cache is sparse
        if (count[0] < 80 && !cancelled.get()) {
            final TLRPC.InputPeer peer = MessagesController.getInstance(account).getInputPeer(dialogId);
            if (peer != null && !(peer instanceof TLRPC.TL_inputPeerEmpty)) {
                int offsetId = 0;
                for (int page = 0; page < 4 && !cancelled.get(); page++) {
                    base.waitRpcFlood();
                    final TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
                    req.peer = peer;
                    req.offset_id = offsetId;
                    req.offset_date = offsetId == 0 ? (bounds[1] + 1) : 0;
                    req.limit = 100;
                    final Object resp = base.sendRpcSync(req, 18_000L);
                    if (resp instanceof TLRPC.TL_error) {
                        if (base.handleRpcFlood((TLRPC.TL_error) resp)) { page--; continue; }
                        break;
                    }
                    if (!(resp instanceof TLRPC.messages_Messages)) break;
                    final TLRPC.messages_Messages mm = (TLRPC.messages_Messages) resp;
                    if (mm.messages == null || mm.messages.isEmpty()) break;
                    boolean hitOld = false;
                    for (TLRPC.Message m : mm.messages) {
                        if (m == null) continue;
                        offsetId = m.id;
                        if (m.date < bounds[0]) { hitOld = true; break; }
                        if (m.date > bounds[1] || TextUtils.isEmpty(m.message) || m.fwd_from != null) continue;
                        final boolean isOut = m.out || (m.from_id != null && m.from_id.user_id == selfId);
                        if (isOut && refillPhrases && peerPhrases.size() < 1500) {
                            IosgramWrappedEntities.extractPhrases(m.message, peerPhrases);
                        }
                        IosgramWrappedEntities.extractInterestingWords(m.message, peerWords);
                        final String one = m.message.replace('\n', ' ').replaceAll("\\s+", " ").trim();
                        if (one.length() >= 14 && one.length() <= 190 && !one.startsWith("/")
                                && !IosgramWrappedEntities.isSensitiveOrServiceText(one)) {
                            allLines.add((isOut ? "я: " : "собеседник: ") + one);
                        }
                    }
                    if (hitOld || mm.messages.size() < 100) break;
                }
            }
        }

        if (refillPhrases && !peerPhrases.isEmpty()) {
            synchronized (dbLock) {
                final SQLiteDatabase d = db();
                d.beginTransactionNonExclusive();
                try {
                    for (Map.Entry<String, Integer> e : IosgramWrappedEntities.cleanAndDedupePhrases(peerPhrases, 2, 16)) {
                        d.execSQL("INSERT OR REPLACE INTO daily_peer_phrases(year,dialog_id,phrase,cnt) VALUES(?,?,?,?)",
                            new Object[]{year, dialogId, e.getKey(), e.getValue()});
                    }
                    d.setTransactionSuccessful();
                } catch (Throwable ignore) {
                } finally {
                    d.endTransaction();
                }
            }
        }

        // Distinctive words (TF-IDF-like ratio)
        final List<Map.Entry<String, Double>> scoredWords = new ArrayList<>();
        for (Map.Entry<String, Integer> e : peerWords.entrySet()) {
            final int pc = e.getValue() != null ? e.getValue() : 0;
            if (pc < 3 || e.getKey().length() < 3) continue;
            final int gc = globalWords.containsKey(e.getKey()) ? globalWords.get(e.getKey()) : pc;
            final double score = pc * (1.0 + 3.0 * pc / Math.max(3.0, gc));
            scoredWords.add(new java.util.AbstractMap.SimpleEntry<>(e.getKey(), score));
        }
        Collections.sort(scoredWords, (a, b) -> Double.compare(b.getValue(), a.getValue()));

        // Pick up to 24 evenly spaced unique snippets
        final List<String> picked = new ArrayList<>();
        if (!allLines.isEmpty()) {
            final int step = Math.max(1, allLines.size() / 24);
            final Set<String> seen = new HashSet<>();
            for (int i = 0; i < allLines.size() && picked.size() < 24; i += step) {
                final String s = allLines.get(i);
                final String k = s.toLowerCase(Locale.ROOT);
                if (seen.add(k)) picked.add(s);
            }
        }
        try {
            final org.json.JSONObject o = new org.json.JSONObject();
            final org.json.JSONArray wa = new org.json.JSONArray();
            for (int i = 0; i < Math.min(16, scoredWords.size()); i++) wa.put(scoredWords.get(i).getKey());
            o.put("w", wa);
            o.put("s", new org.json.JSONArray(picked));
            return o;
        } catch (Throwable ignore) {
            return null;
        }
    }

    private org.json.JSONObject collectOwnChannelDeep(IosgramWrappedStore.OwnChannelAgg oc, int[] bounds,
                                                      IosgramWrappedStore base, AtomicBoolean cancelled) {
        final Map<String, Integer> chTopics = new HashMap<>();
        final Map<String, Integer> chWords = new HashMap<>();
        final List<String> posts = new ArrayList<>();
        final Set<String> seen = new HashSet<>();
        final CountDownLatch latch = new CountDownLatch(1);
        IosgramWalReadPool.postRead(account, (org.telegram.SQLite.SQLiteDatabase walDb) -> {
            SQLiteCursor c = null;
            try {
                c = walDb.queryFinalized(String.format(Locale.US,
                    "SELECT data FROM messages_v2 WHERE uid = %d AND date >= %d AND date <= %d AND mid > 0 ORDER BY date DESC LIMIT 400",
                    oc.dialogId, bounds[0], bounds[1]));
                while (c.next()) {
                    final NativeByteBuffer buf = c.byteBufferValue(0);
                    if (buf == null) continue;
                    TLRPC.Message msg = null;
                    try { msg = TLRPC.Message.TLdeserialize(buf, buf.readInt32(false), false); } catch (Throwable ignore) {}
                    finally { buf.reuse(); }
                    if (msg == null || TextUtils.isEmpty(msg.message) || msg.fwd_from != null) continue;
                    final String one = msg.message.replace('\n', ' ').replaceAll("\\s+", " ").trim();
                    if (one.length() < 8 || !seen.add(one.toLowerCase(Locale.ROOT))) continue;
                    IosgramWrappedTopics.accumulateTextTopics(one, chTopics, null);
                    IosgramWrappedEntities.extractInterestingWords(one, chWords);
                    if (one.length() >= 15 && !IosgramWrappedEntities.isSensitiveOrServiceText(one)) {
                        posts.add(one.length() > 210 ? one.substring(0, 210) : one);
                    }
                }
            } catch (Throwable ignore) {
            } finally {
                if (c != null) try { c.dispose(); } catch (Throwable ignore) {}
            }
        }, latch::countDown);
        try { latch.await(8, TimeUnit.SECONDS); } catch (InterruptedException ignore) {}

        if (posts.size() < 15 && !cancelled.get()) {
            final TLRPC.InputPeer peer = MessagesController.getInstance(account).getInputPeer(oc.dialogId);
            if (peer != null && !(peer instanceof TLRPC.TL_inputPeerEmpty)) {
                int offsetId = 0;
                for (int page = 0; page < 4 && !cancelled.get(); page++) {
                    base.waitRpcFlood();
                    final TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
                    req.peer = peer;
                    req.offset_id = offsetId;
                    req.offset_date = offsetId == 0 ? (bounds[1] + 1) : 0;
                    req.limit = 100;
                    final Object resp = base.sendRpcSync(req, 18_000L);
                    if (resp instanceof TLRPC.TL_error) {
                        if (base.handleRpcFlood((TLRPC.TL_error) resp)) { page--; continue; }
                        break;
                    }
                    if (!(resp instanceof TLRPC.messages_Messages)) break;
                    final TLRPC.messages_Messages mm = (TLRPC.messages_Messages) resp;
                    if (mm.messages == null || mm.messages.isEmpty()) break;
                    boolean hitOld = false;
                    for (TLRPC.Message m : mm.messages) {
                        if (m == null) continue;
                        offsetId = m.id;
                        if (m.date < bounds[0]) { hitOld = true; break; }
                        if (m.date > bounds[1] || TextUtils.isEmpty(m.message) || m.fwd_from != null) continue;
                        final String one = m.message.replace('\n', ' ').replaceAll("\\s+", " ").trim();
                        if (one.length() < 8 || !seen.add(one.toLowerCase(Locale.ROOT))) continue;
                        IosgramWrappedTopics.accumulateTextTopics(one, chTopics, null);
                        IosgramWrappedEntities.extractInterestingWords(one, chWords);
                        if (one.length() >= 15 && !IosgramWrappedEntities.isSensitiveOrServiceText(one)) {
                            posts.add(one.length() > 210 ? one.substring(0, 210) : one);
                        }
                    }
                    if (hitOld || mm.messages.size() < 100) break;
                }
            }
        }

        final List<Map.Entry<String, Integer>> tList = new ArrayList<>(chTopics.entrySet());
        Collections.sort(tList, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
        final List<Map.Entry<String, Integer>> wList = new ArrayList<>(chWords.entrySet());
        Collections.sort(wList, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
        final List<String> samplePosts = new ArrayList<>();
        if (!posts.isEmpty()) {
            final int step = Math.max(1, posts.size() / 28);
            for (int i = 0; i < posts.size() && samplePosts.size() < 28; i += step) {
                samplePosts.add(posts.get(i));
            }
        }
        String bestPost = !TextUtils.isEmpty(oc.bestPostText) ? oc.bestPostText.replace('\n', ' ').trim() : "";
        if (bestPost.isEmpty() && !samplePosts.isEmpty()) bestPost = samplePosts.get(0);
        if (bestPost.length() > 260) bestPost = bestPost.substring(0, 260);
        try {
            final org.json.JSONObject o = new org.json.JSONObject();
            final org.json.JSONArray ta = new org.json.JSONArray();
            for (int i = 0; i < Math.min(8, tList.size()); i++) ta.put(tList.get(i).getKey());
            o.put("t", ta);
            final org.json.JSONArray wa = new org.json.JSONArray();
            for (int i = 0; i < Math.min(25, wList.size()); i++) {
                final org.json.JSONArray pair = new org.json.JSONArray();
                pair.put(wList.get(i).getKey());
                pair.put(wList.get(i).getValue());
                wa.put(pair);
            }
            o.put("w", wa);
            o.put("s", new org.json.JSONArray(samplePosts));
            o.put("best", bestPost);
            return o;
        } catch (Throwable ignore) {
            return null;
        }
    }

    /** Auto-populates top 3 quotes of the year using AI picks (or expressive deterministic fallback). */
    public void applyAutoQuotesFromNarrative(int year, IosgramWrappedNarrative.WrappedNarrativeV1 narrative) {
        final String raw = getMeta("quote_pool_v28_" + year);
        if (TextUtils.isEmpty(raw)) return;
        try {
            final org.json.JSONArray arr = new org.json.JSONArray(raw);
            final List<UserQuote> pool = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                final org.json.JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                final String t = o.optString("t", "").trim();
                if (!t.isEmpty()) pool.add(new UserQuote(t, o.optString("c", ""), o.optInt("d", 0), ""));
            }
            if (pool.isEmpty()) return;
            final List<UserQuote> picked = new ArrayList<>();
            final Set<Integer> used = new HashSet<>();
            if (narrative != null && narrative.topQuotes != null) {
                for (IosgramWrappedNarrative.QuotePickAi qp : narrative.topQuotes) {
                    if (picked.size() >= 3) break;
                    if (qp != null && qp.idx >= 0 && qp.idx < pool.size() && used.add(qp.idx)) {
                        final UserQuote base = pool.get(qp.idx);
                        picked.add(new UserQuote(base.text, base.chat, base.dateSec,
                            !TextUtils.isEmpty(qp.reason) ? qp.reason : "ai"));
                    }
                }
            }
            for (int i = 0; i < pool.size() && picked.size() < 3; i++) {
                if (used.add(i)) {
                    final UserQuote base = pool.get(i);
                    picked.add(new UserQuote(base.text, base.chat, base.dateSec, "auto"));
                }
            }
            if (!picked.isEmpty()) saveUserQuotes(year, picked);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private boolean hasExtendedDataForYear(int year) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return false;
            try (Cursor c = db().rawQuery("SELECT COUNT(*) FROM daily_totals_ext WHERE year = ?",
                    new String[]{String.valueOf(year)})) {
                return c.moveToFirst() && c.getInt(0) > 0;
            } catch (Throwable ignore) {
                return false;
            }
        }
    }

    // ---- Stage 1: Calls Collection (MTProto + local cache4.db, deduped) -----------------------

    public int collectCallsBlocking(int year, AtomicBoolean cancelled, ProgressCallback cb) {
        final String doneKey = "calls_sync_ts_" + year;
        final String prevTs = getMeta(doneKey);
        final long nowSec = System.currentTimeMillis() / 1000L;
        if (!TextUtils.isEmpty(prevTs)) {
            try {
                final long last = Long.parseLong(prevTs);
                if (nowSec - last < 6 * 3600L) {
                    return countCallsForYear(year);
                }
            } catch (NumberFormatException ignore) {}
        }

        final IosgramWrappedStore base = IosgramWrappedStore.getInstance(account);
        final int[] bounds = base.getYearBounds(year);
        final Set<Long> excluded = IosgramWrappedSecrets.getExcludedDialogs(account);
        int offsetId = 0;
        int pages = 0;
        int callsFound = 0;
        final List<CallRow> buffer = new ArrayList<>();

        while (pages < 40 && !cancelled.get()) {
            base.waitRpcFlood();
            final TLRPC.TL_messages_search req = new TLRPC.TL_messages_search();
            req.peer = new TLRPC.TL_inputPeerEmpty();
            req.q = "";
            req.saved_reaction = null;
            req.filter = new TLRPC.TL_inputMessagesFilterPhoneCalls();
            req.min_date = Math.max(0, bounds[0] - 1);
            req.max_date = bounds[1] + 1;
            req.offset_id = offsetId;
            req.limit = 100;

            final Object resp = base.sendRpcSync(req, 20_000L);
            if (resp instanceof TLRPC.TL_error) {
                if (base.handleRpcFlood((TLRPC.TL_error) resp)) continue;
                break;
            }
            if (!(resp instanceof TLRPC.messages_Messages)) break;
            final TLRPC.messages_Messages mm = (TLRPC.messages_Messages) resp;
            if (mm.messages == null || mm.messages.isEmpty()) break;

            int minId = Integer.MAX_VALUE;
            boolean passedMin = false;
            for (TLRPC.Message m : mm.messages) {
                if (m == null) continue;
                if (m.id < minId) minId = m.id;
                if (m.date < bounds[0]) {
                    passedMin = true;
                    continue;
                }
                if (m.date > bounds[1]) continue;
                if (m instanceof TLRPC.TL_messageService && m.action instanceof TLRPC.TL_messageActionPhoneCall) {
                    final long did = MessageObject.getDialogId(m);
                    if (DialogObject.isEncryptedDialog(did) || excluded.contains(did) || IosgramHiddenChats.isHidden(account, did)) {
                        continue;
                    }
                    final TLRPC.TL_messageActionPhoneCall ac = (TLRPC.TL_messageActionPhoneCall) m.action;
                    final int dur = Math.max(0, ac.duration);
                    buffer.add(new CallRow(did, m.id, year, m.date, dur, m.out ? 1 : 0, ac.video ? 1 : 0));
                    callsFound++;
                }
            }
            pages++;
            if (cb != null) cb.onProgress(pages, Math.max(pages + 1, 10), callsFound, "");
            if (passedMin || mm instanceof TLRPC.TL_messages_messages || mm.messages.size() < 100 || minId == Integer.MAX_VALUE || minId == offsetId) {
                break;
            }
            offsetId = minId;
            if (!base.sleepRpc(180L)) break;
        }
        insertCallRows(buffer);
        setMeta(doneKey, String.valueOf(nowSec));
        return countCallsForYear(year);
    }

    private static final class CallRow {
        final long dialogId;
        final int mid;
        final int year;
        final int date;
        final int duration;
        final int isOut;
        final int isVideo;

        CallRow(long dialogId, int mid, int year, int date, int duration, int isOut, int isVideo) {
            this.dialogId = dialogId; this.mid = mid; this.year = year; this.date = date;
            this.duration = duration; this.isOut = isOut; this.isVideo = isVideo;
        }
    }

    private void insertCallRows(List<CallRow> rows) {
        if (rows == null || rows.isEmpty()) return;
        synchronized (dbLock) {
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                for (CallRow r : rows) {
                    d.execSQL(
                        "INSERT OR IGNORE INTO call_records(dialog_id,mid,year,date,duration_sec,is_out,is_video) VALUES(?,?,?,?,?,?,?)",
                        new Object[]{r.dialogId, r.mid, r.year, r.date, r.duration, r.isOut, r.isVideo});
                }
                d.setTransactionSuccessful();
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                d.endTransaction();
            }
        }
    }

    private int countCallsForYear(int year) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return 0;
            try (Cursor c = db().rawQuery("SELECT COUNT(*) FROM call_records WHERE year = ?", new String[]{String.valueOf(year)})) {
                return c.moveToFirst() ? c.getInt(0) : 0;
            } catch (Throwable ignore) { return 0; }
        }
    }

    // ---- Stage 2: Bidirectional Top-10 DM Profiling (cache4.db + getHistory) ------------------

    public void collectTopPeersBidirectionalBlocking(int year, List<IosgramWrappedStore.PeerAgg> topPeople,
                                                     AtomicBoolean cancelled, ProgressCallback cb) {
        if (topPeople == null || topPeople.isEmpty()) return;
        final IosgramWrappedStore base = IosgramWrappedStore.getInstance(account);
        final MessagesController mc = MessagesController.getInstance(account);
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        final int[] bounds = base.getYearBounds(year);
        final Set<Long> excluded = IosgramWrappedSecrets.getExcludedDialogs(account);

        final List<IosgramWrappedStore.PeerAgg> targets = new ArrayList<>();
        for (IosgramWrappedStore.PeerAgg p : topPeople) {
            if (p == null || p.isGroup || p.dialogId <= 0L || p.dialogId == selfId) continue;
            if (p.dialogId == 777000L || p.dialogId == 42777L) continue;
            if (DialogObject.isEncryptedDialog(p.dialogId) || excluded.contains(p.dialogId) || IosgramHiddenChats.isHidden(account, p.dialogId)) continue;
            final TLRPC.User u = mc.getUser(p.dialogId);
            if (u != null && u.bot) continue;
            targets.add(p);
            if (targets.size() >= 10) break;
        }

        int totalMsgs = 0;
        final long nowSec = System.currentTimeMillis() / 1000L;
        for (int i = 0; i < targets.size() && !cancelled.get(); i++) {
            final IosgramWrappedStore.PeerAgg p = targets.get(i);
            final String metaKey = "peer_bi_ts_" + year + "_" + p.dialogId;
            final String prev = getMeta(metaKey);
            if (!TextUtils.isEmpty(prev)) {
                try {
                    if (nowSec - Long.parseLong(prev) < 12 * 3600L) {
                        if (cb != null) cb.onProgress(i + 1, targets.size(), totalMsgs, p.name);
                        continue;
                    }
                } catch (NumberFormatException ignore) {}
            }
            if (cb != null) cb.onProgress(i, targets.size(), totalMsgs, p.name);
            totalMsgs += profileSinglePeer(year, p.dialogId, selfId, bounds[0], bounds[1], base, mc, cancelled);
            if (!cancelled.get()) {
                setMeta(metaKey, String.valueOf(nowSec));
            }
            if (cb != null) cb.onProgress(i + 1, targets.size(), totalMsgs, p.name);
        }
    }

    private int profileSinglePeer(int year, long dialogId, long selfId, int minDate, int maxDate,
                                  IosgramWrappedStore base, MessagesController mc, AtomicBoolean cancelled) {
        final Map<String, Integer> topics = new HashMap<>();
        final Map<String, Integer> artists = new HashMap<>();
        final Map<String, Integer> phrases = new HashMap<>();
        final List<CallRow> calls = new ArrayList<>();
        final int[] recvCount = new int[1];
        final int[] outCount = new int[1];
        final int[] totalScanned = new int[1];

        // 1. Try MTProto TL_messages_getHistory (contiguous, complete bidirectional, capped at 10k)
        final TLRPC.InputPeer peer = mc.getInputPeer(dialogId);
        if (peer != null && !(peer instanceof TLRPC.TL_inputPeerEmpty)) {
            int offsetId = 0;
            while (totalScanned[0] < MAX_PEER_HISTORY_MSGS && !cancelled.get()) {
                base.waitRpcFlood();
                final TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
                req.peer = peer;
                req.offset_id = offsetId;
                req.offset_date = offsetId == 0 ? (maxDate + 1) : 0;
                req.limit = 100;

                final Object resp = base.sendRpcSync(req, 20_000L);
                if (resp instanceof TLRPC.TL_error) {
                    if (base.handleRpcFlood((TLRPC.TL_error) resp)) continue;
                    break;
                }
                if (!(resp instanceof TLRPC.messages_Messages)) break;
                final TLRPC.messages_Messages mm = (TLRPC.messages_Messages) resp;
                if (mm.messages == null || mm.messages.isEmpty()) break;

                int minId = Integer.MAX_VALUE;
                boolean passedMin = false;
                for (TLRPC.Message m : mm.messages) {
                    if (m == null) continue;
                    if (m.id < minId) minId = m.id;
                    if (m.date < minDate) { passedMin = true; continue; }
                    if (m.date > maxDate) continue;
                    totalScanned[0]++;
                    if (m instanceof TLRPC.TL_messageService && m.action instanceof TLRPC.TL_messageActionPhoneCall) {
                        final TLRPC.TL_messageActionPhoneCall ac = (TLRPC.TL_messageActionPhoneCall) m.action;
                        calls.add(new CallRow(dialogId, m.id, year, m.date, Math.max(0, ac.duration), m.out ? 1 : 0, ac.video ? 1 : 0));
                        continue;
                    }
                    final boolean isOut = m.out || (m.from_id != null && m.from_id.user_id == selfId);
                    if (isOut) outCount[0]++; else recvCount[0]++;
                    if (!TextUtils.isEmpty(m.message) && m.fwd_from == null) {
                        IosgramWrappedTopics.accumulateTextTopics(m.message, topics, null);
                        IosgramWrappedMusic.extractArtistMentionsFromText(m.message, null, artists);
                        if (phrases.size() < 2500) {
                            IosgramWrappedEntities.extractPhrases(m.message, phrases);
                        }
                    }
                }
                if (passedMin || mm instanceof TLRPC.TL_messages_messages || mm.messages.size() < 100 || minId == Integer.MAX_VALUE || minId == offsetId) {
                    break;
                }
                offsetId = minId;
                if (!base.sleepRpc(140L)) break;
            }
        }

        // 2. Fallback to local cache4.db via IosgramWalReadPool if MTProto yielded nothing
        if (totalScanned[0] == 0 && !cancelled.get()) {
            final CountDownLatch latch = new CountDownLatch(1);
            IosgramWalReadPool.postRead(account, (org.telegram.SQLite.SQLiteDatabase walDb) -> {
                SQLiteCursor c = null;
                try {
                    c = walDb.queryFinalized(String.format(Locale.US,
                        "SELECT date, out, data FROM messages_v2 WHERE uid = %d AND date >= %d AND date <= %d AND mid > 0 ORDER BY date DESC LIMIT 4000",
                        dialogId, minDate, maxDate));
                    while (c.next()) {
                        final int isOut = c.intValue(1);
                        final NativeByteBuffer buf = c.byteBufferValue(2);
                        if (buf == null) continue;
                        TLRPC.Message m = null;
                        try {
                            m = TLRPC.Message.TLdeserialize(buf, buf.readInt32(false), false);
                        } catch (Throwable ignore) {
                        } finally {
                            buf.reuse();
                        }
                        if (m == null) continue;
                        totalScanned[0]++;
                        if (isOut != 0) outCount[0]++; else recvCount[0]++;
                        if (!TextUtils.isEmpty(m.message) && m.fwd_from == null) {
                            IosgramWrappedTopics.accumulateTextTopics(m.message, topics, null);
                            IosgramWrappedMusic.extractArtistMentionsFromText(m.message, null, artists);
                            if (phrases.size() < 2500) {
                                IosgramWrappedEntities.extractPhrases(m.message, phrases);
                            }
                        }
                    }
                } catch (Throwable ignore) {
                } finally {
                    if (c != null) c.dispose();
                }
            }, latch::countDown);
            try { latch.await(12, TimeUnit.SECONDS); } catch (InterruptedException ignore) {}
        }

        if (cancelled.get()) return totalScanned[0];

        // Persist aggregated counts only (zero raw messages stored!)
        synchronized (dbLock) {
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                final String[] args = new String[]{String.valueOf(year), String.valueOf(dialogId)};
                d.delete("daily_peer_topics", "year=? AND dialog_id=?", args);
                d.delete("daily_peer_artists", "year=? AND dialog_id=?", args);
                d.delete("daily_peer_phrases", "year=? AND dialog_id=?", args);

                for (Map.Entry<String, Integer> e : topics.entrySet()) {
                    if (e.getValue() != null && e.getValue() > 0) {
                        d.execSQL("INSERT INTO daily_peer_topics(year,dialog_id,topic_id,cnt) VALUES(?,?,?,?)",
                            new Object[]{year, dialogId, e.getKey(), e.getValue()});
                    }
                }
                for (Map.Entry<String, Integer> e : artists.entrySet()) {
                    if (e.getValue() != null && e.getValue() > 0) {
                        d.execSQL("INSERT INTO daily_peer_artists(year,dialog_id,artist,cnt) VALUES(?,?,?,?)",
                            new Object[]{year, dialogId, e.getKey(), e.getValue()});
                    }
                }
                for (Map.Entry<String, Integer> e : IosgramWrappedCore.SummaryBuilder.sortMapDesc(phrases)) {
                    if (e.getValue() == null || e.getValue() < 3) break;
                    d.execSQL("INSERT INTO daily_peer_phrases(year,dialog_id,phrase,cnt) VALUES(?,?,?,?)",
                        new Object[]{year, dialogId, e.getKey(), e.getValue()});
                }
                final ContentValues mv = new ContentValues();
                mv.put("year", year);
                mv.put("dialog_id", dialogId);
                mv.put("bidirectional", recvCount[0] >= 5 ? 1 : 0);
                mv.put("sampled_out", outCount[0]);
                mv.put("sampled_in", recvCount[0]);
                mv.put("updated_ts", System.currentTimeMillis() / 1000L);
                d.insertWithOnConflict("daily_peer_meta", null, mv, SQLiteDatabase.CONFLICT_REPLACE);
                d.setTransactionSuccessful();
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                d.endTransaction();
            }
        }
        insertCallRows(calls);
        return totalScanned[0];
    }

    // ---- Build SummaryInput -------------------------------------------------------------------

    public IosgramWrappedCore.SummaryInput buildSummaryInput(int year, IosgramWrappedStore.PeriodStats stats) {
        final IosgramWrappedStore base = IosgramWrappedStore.getInstance(account);
        final IosgramWrappedCore.SummaryInput in = new IosgramWrappedCore.SummaryInput();
        in.year = year;
        in.ru = IosgramConfig.isRussian();
        in.includePhrases = IosgramWrappedSecrets.includePhrases();
        in.includeChannels = IosgramWrappedSecrets.includeChannels();
        in.includeChatSamples = IosgramWrappedSecrets.includeChatSamples();
        in.includeOwnChannel = IosgramWrappedSecrets.includeOwnChannel();
        final Set<Long> excluded = IosgramWrappedSecrets.getExcludedDialogs(account);

        if (stats != null) {
            in.rangeStart = stats.startDayKey != null ? stats.startDayKey : (year + "-01-01");
            in.rangeEnd = stats.endDayKey != null ? stats.endDayKey : (year + "-12-31");
            in.daysWithData = stats.activeDays;
            in.activeDays = stats.activeDays;
            in.longestStreak = stats.longestStreak;
            in.currentStreak = stats.currentStreak;
            in.totalDialogs = stats.totalDialogs;
            in.sentMessages = stats.sentMessages;
            in.prevYearMessages = stats.prevPeriodMessages;
            in.wordsWritten = stats.wordsWritten;
            in.charsWritten = stats.charsWritten;
            in.busiestDayKey = stats.busiestDayKey != null ? stats.busiestDayKey : "";
            in.busiestDayCount = stats.busiestDayCount;
            in.peakHour = stats.peakHour;
            in.peakMonth = stats.peakMonth;
            in.peakWeekday = stats.peakWeekday;
            in.nightMessages = stats.nightMessages;
            in.morningMessages = stats.morningMessages;
            in.afternoonMessages = stats.afternoonMessages;
            in.eveningMessages = stats.eveningMessages;
            in.weekdayMessages = stats.weekdayMessages;
            in.weekendMessages = stats.weekendMessages;
            in.voiceCount = stats.voiceCount;
            in.roundCount = stats.roundCount;
            in.voiceSeconds = stats.voiceSeconds;
            in.stickersCount = stats.stickersCount;
            in.photosCount = stats.photosCount;
            in.videosCount = stats.videosCount;
            in.gifsCount = stats.gifsCount;
            in.musicCount = stats.musicCount;
            in.linksCount = stats.linksCount;
            in.forwardsCount = stats.forwardsCount;
            in.repliesCount = stats.repliesCount;
            in.editedCount = stats.editedCount;
            in.questionsCount = stats.questionsCount;
            in.exclamationsCount = stats.exclamationsCount;
            in.laughsCount = stats.laughsCount;
            System.arraycopy(stats.byHour, 0, in.byHour, 0, 24);
            System.arraycopy(stats.byMonth, 0, in.byMonth, 0, 12);
            System.arraycopy(stats.byWeekday, 0, in.byWeekday, 0, 7);

            for (Map.Entry<String, Integer> e : stats.topWords) {
                if (e.getKey() != null && e.getValue() != null) in.topWords.add(new IosgramWrappedCore.CountItem(e.getKey(), e.getValue(), ""));
            }
            for (Map.Entry<String, Integer> e : stats.topEmoji) {
                if (e.getKey() != null && e.getValue() != null) in.topEmoji.add(new IosgramWrappedCore.CountItem(e.getKey(), e.getValue(), ""));
            }
            if (stats.musicSummary != null) {
                for (IosgramWrappedMusic.ArtistRank a : stats.musicSummary.topArtists) {
                    in.topArtists.add(new IosgramWrappedCore.CountItem(a.artist, a.totalInteractions, "ranked"));
                }
                for (IosgramWrappedMusic.MentionedArtist ma : stats.musicSummary.mentionedArtists) {
                    boolean dup = false;
                    for (IosgramWrappedCore.CountItem ex : in.topArtists) {
                        if (ex.label.equalsIgnoreCase(ma.artist)) { dup = true; break; }
                    }
                    if (!dup) in.topArtists.add(new IosgramWrappedCore.CountItem(ma.artist, ma.mentionCount, "mention"));
                }
                for (IosgramWrappedMusic.TrackRank tr : stats.musicSummary.topTracks) {
                    in.topTracks.add(new IosgramWrappedCore.CountItem(tr.displayLine(), Math.max(1, tr.playCount + tr.chatCount), tr.genre));
                }
                for (IosgramWrappedMusic.GenreRank g : stats.musicSummary.topGenres) {
                    in.topGenres.add(new IosgramWrappedCore.CountItem(g.genre, g.sharePercent, ""));
                }
                in.musicSources.addAll(stats.musicSummary.activeSourceLabels(in.ru));
            }
            if (stats.interestEvolution != null && stats.interestEvolution.topTopics != null) {
                for (IosgramWrappedTopics.TopicSummary ts : stats.interestEvolution.topTopics) {
                    if (ts == null || ts.def == null || ts.sampleWords == null || ts.sampleWords.isEmpty()) continue;
                    final List<String> kws = new ArrayList<>();
                    for (String w : ts.sampleWords) {
                        if (!TextUtils.isEmpty(w) && kws.size() < 5) kws.add(w);
                    }
                    if (!kws.isEmpty()) in.topicKeywords.put(ts.def.id, kws);
                }
            }
            for (IosgramWrappedStore.PeerAgg g : stats.topGroups) {
                if (!excluded.contains(g.dialogId) && !IosgramHiddenChats.isHidden(account, g.dialogId)) {
                    in.topGroups.add(new IosgramWrappedCore.CountItem(g.name, g.sentCount, String.valueOf(g.dialogId)));
                }
            }
            for (IosgramWrappedStore.FavChannelAgg fc : stats.favChannels) {
                in.favChannels.add(new IosgramWrappedCore.CountItem(fc.title, fc.score, String.valueOf(-Math.abs(fc.channelId))));
            }
            for (IosgramWrappedStore.OwnChannelAgg oc : stats.ownChannels) {
                in.ownChannels.add(new IosgramWrappedCore.CountItem(oc.title, oc.postCount,
                    oc.viewsSum + "|" + oc.reactionsSum));
            }
        }

        // Previous year sent fallback if prevPeriodMessages == 0
        if (in.prevYearMessages == 0 && year > 2014) {
            final IosgramWrappedStore.PeriodStats prev = base.loadYear(year - 1);
            if (prev != null && prev.sentMessages > 0) in.prevYearMessages = prev.sentMessages;
        }

        // Account age label
        try {
            final long uid = UserConfig.getInstance(account).getClientUserId();
            if (uid > 0) in.accountAgeLabel = IosgramAccountAge.formatDate(uid);
        } catch (Throwable ignore) {}

        // Zero-gap days (longest gap between consecutive active day keys in year)
        in.zeroGapDays = computeZeroGapDays(base.loadActiveDayKeys(year));

        // Monthly & global topics from v6 DB
        final Map<Integer, Map<String, Integer>> mt = base.loadMonthlyTopics(year);
        in.monthlyTopics.putAll(mt);
        for (Map<String, Integer> mm : mt.values()) {
            for (Map.Entry<String, Integer> e : mm.entrySet()) {
                final Integer prev = in.globalTopics.get(e.getKey());
                in.globalTopics.put(e.getKey(), (prev == null ? 0 : prev) + (e.getValue() != null ? e.getValue() : 0));
            }
        }

        // Load v3 companion tables
        final Map<Long, int[]> callsByPeer = new HashMap<>();
        synchronized (dbLock) {
            if (dbFile.exists()) {
                final SQLiteDatabase d = db();
                final String ys = String.valueOf(year);
                try (Cursor c = d.rawQuery(
                    "SELECT SUM(short_cnt),SUM(long_cnt),SUM(caps_cnt),SUM(ellipsis_cnt),SUM(lower_cnt),SUM(burst_cnt),"
                        + "SUM(day_chars),SUM(day_cnt),SUM(night_chars),SUM(night_cnt) FROM daily_totals_ext WHERE year=?",
                    new String[]{ys})) {
                    if (c.moveToFirst()) {
                        in.shortMsgs = c.getInt(0);
                        in.longMsgs = c.getInt(1);
                        in.capsMsgs = c.getInt(2);
                        in.ellipsisMsgs = c.getInt(3);
                        in.lowercaseMsgs = c.getInt(4);
                        in.burstMsgs = c.getInt(5);
                        in.dayChars = c.getLong(6);
                        in.dayTextMsgs = c.getInt(7);
                        in.nightChars = c.getLong(8);
                        in.nightTextMsgs = c.getInt(9);
                    }
                } catch (Throwable ignore) {}

                try (Cursor c = d.rawQuery(
                    "SELECT phrase, cnt FROM daily_phrases WHERE year=? AND cnt>=4 ORDER BY cnt DESC LIMIT 120",
                    new String[]{ys})) {
                    while (c.moveToNext() && in.topPhrases.size() < 40) {
                        final String ph = c.getString(0);
                        if (!IosgramWrappedEntities.isGenericStopPhrase(ph)) {
                            in.topPhrases.add(new IosgramWrappedCore.CountItem(ph, c.getInt(1), ""));
                        }
                    }
                } catch (Throwable ignore) {}

                try (Cursor c = d.rawQuery(
                    "SELECT name, kind, cnt FROM daily_entities WHERE year=? ORDER BY cnt DESC LIMIT 60",
                    new String[]{ys})) {
                    while (c.moveToNext()) {
                        final String nm = c.getString(0);
                        final String kd = c.getString(1);
                        final int cnt = c.getInt(2);
                        if (IosgramWrappedEntities.KIND_DOMAIN.equals(kd)) {
                            in.domains.add(new IosgramWrappedCore.CountItem(nm, cnt, kd));
                        } else if (IosgramWrappedEntities.isKnownEntityDisplayName(nm)) {
                            in.entities.add(new IosgramWrappedCore.CountItem(nm, cnt, kd));
                        }
                    }
                } catch (Throwable ignore) {}

                try (Cursor c = d.rawQuery(
                    "SELECT is_night, topic_id, cnt FROM day_night_topics WHERE year=?",
                    new String[]{ys})) {
                    while (c.moveToNext()) {
                        final boolean isN = c.getInt(0) != 0;
                        final Map<String, Integer> target = isN ? in.nightTopics : in.dayTopics;
                        target.put(c.getString(1), c.getInt(2));
                    }
                } catch (Throwable ignore) {}

                try (Cursor c = d.rawQuery(
                    "SELECT dialog_id, COUNT(*), SUM(duration_sec) FROM call_records WHERE year=? GROUP BY dialog_id",
                    new String[]{ys})) {
                    while (c.moveToNext()) {
                        final long did = c.getLong(0);
                        final int cnt = c.getInt(1);
                        final int sec = c.getInt(2);
                        in.callsCount += cnt;
                        in.callMinutes += sec / 60;
                        callsByPeer.put(did, new int[]{cnt, sec / 60});
                    }
                } catch (Throwable ignore) {}
            }
        }

        // Phase 28 deep context (stored in v3_meta)
        try {
            final String deepRaw = getMeta("deep_ctx_v28_" + year);
            if (!TextUtils.isEmpty(deepRaw)) {
                final org.json.JSONObject o = new org.json.JSONObject(deepRaw);
                in.genderFemHits = o.optInt("fem", 0);
                in.genderMascHits = o.optInt("masc", 0);
                final org.json.JSONArray wa = o.optJSONArray("sig_words");
                if (wa != null) {
                    for (int i = 0; i < wa.length(); i++) {
                        final org.json.JSONArray pair = wa.optJSONArray(i);
                        if (pair != null && pair.length() >= 2) {
                            in.signatureWords.add(new IosgramWrappedCore.CountItem(pair.optString(0, ""), pair.optInt(1, 0), ""));
                        }
                    }
                }
                final org.json.JSONObject eco = o.optJSONObject("ent_ctx");
                if (eco != null) {
                    final java.util.Iterator<String> it = eco.keys();
                    while (it.hasNext()) {
                        final String k = it.next();
                        final org.json.JSONArray arr = eco.optJSONArray(k);
                        if (arr == null || arr.length() == 0) continue;
                        final List<String> sl = new ArrayList<>();
                        for (int i = 0; i < arr.length(); i++) {
                            final String s0 = arr.optString(i, "");
                            if (!s0.isEmpty()) sl.add(s0);
                        }
                        if (!sl.isEmpty()) in.entitySnippets.put(k, sl);
                    }
                }
                final org.json.JSONArray sa = o.optJSONArray("samples");
                if (sa != null) {
                    for (int i = 0; i < sa.length(); i++) {
                        final String s0 = sa.optString(i, "");
                        if (!s0.isEmpty()) in.personalSamples.add(s0);
                    }
                }
            }
        } catch (Throwable ignore) {}
        in.gender = IosgramWrappedEntities.resolveGender(in.genderFemHits, in.genderMascHits, IosgramWrappedSecrets.getGenderOverride());

        try {
            final String qRaw = getMeta("quote_pool_v28_" + year);
            if (!TextUtils.isEmpty(qRaw)) {
                final org.json.JSONArray qa = new org.json.JSONArray(qRaw);
                for (int i = 0; i < qa.length(); i++) {
                    final org.json.JSONObject qo = qa.optJSONObject(i);
                    if (qo == null) continue;
                    final String t = qo.optString("t", "");
                    if (!t.isEmpty()) in.quoteCandidates.add(new IosgramWrappedCore.CountItem(t, i, ""));
                }
            }
        } catch (Throwable ignore) {}

        try {
            final String chRaw = getMeta("own_ch_v28_" + year);
            if (!TextUtils.isEmpty(chRaw)) {
                final org.json.JSONObject co = new org.json.JSONObject(chRaw);
                final org.json.JSONArray ta = co.optJSONArray("t");
                if (ta != null) for (int i = 0; i < ta.length(); i++) in.ownChannelTopics.add(ta.optString(i, ""));
                final org.json.JSONArray wa = co.optJSONArray("w");
                if (wa != null) {
                    for (int i = 0; i < wa.length(); i++) {
                        final org.json.JSONArray p = wa.optJSONArray(i);
                        if (p != null && p.length() >= 2) {
                            in.ownChannelWords.add(new IosgramWrappedCore.CountItem(p.optString(0, ""), p.optInt(1, 0), ""));
                        }
                    }
                }
                final org.json.JSONArray sa = co.optJSONArray("s");
                if (sa != null) for (int i = 0; i < sa.length(); i++) in.ownChannelSnippets.add(sa.optString(i, ""));
                in.ownChannelBestPost = co.optString("best", "");
            }
        } catch (Throwable ignore) {}

        org.json.JSONObject peerDeepMap = null;
        try {
            final String pdRaw = getMeta("peer_deep_v28_" + year);
            if (!TextUtils.isEmpty(pdRaw)) peerDeepMap = new org.json.JSONObject(pdRaw);
        } catch (Throwable ignore) {}

        final Map<Long, IosgramWrappedStore.CompatInfo> compatByPeer = new HashMap<>();
        if (stats != null && stats.compatibility != null) {
            for (IosgramWrappedStore.CompatInfo ci : stats.compatibility) {
                if (ci != null && ci.peer != null) compatByPeer.put(ci.peer.dialogId, ci);
            }
        }

        // Top peers enriched with bidirectional v3 data
        if (stats != null) {
            final long selfId = UserConfig.getInstance(account).getClientUserId();
            for (IosgramWrappedStore.PeerAgg p : stats.topPeople) {
                if (p == null || p.isGroup || p.dialogId <= 0L || p.dialogId == selfId) continue;
                if (p.dialogId == 777000L || p.dialogId == 42777L) continue;
                if (excluded.contains(p.dialogId) || IosgramHiddenChats.isHidden(account, p.dialogId)) continue;
                final TLRPC.User u = MessagesController.getInstance(account).getUser(p.dialogId);
                if (u != null && (u.bot || u.support)) continue;
                final IosgramWrappedCore.PeerProfileInput pi = new IosgramWrappedCore.PeerProfileInput();
                pi.dialogId = p.dialogId;
                pi.realName = p.name != null ? p.name : "";
                pi.sentCount = p.sentCount;
                pi.hasBalance = p.totalInDialog > p.sentCount;
                pi.recvCount = pi.hasBalance ? Math.max(0, p.totalInDialog - p.sentCount) : 0;
                pi.activeDays = p.activeDays;
                pi.nightCount = p.nightCnt;
                pi.voiceCount = p.voiceRoundCnt;
                pi.laughsCount = p.laughsCnt;
                pi.questionsCount = p.questionsCnt;
                final int[] cp = callsByPeer.get(p.dialogId);
                if (cp != null) { pi.callsCount = cp[0]; pi.callMinutes = cp[1]; }
                loadPeerV3(year, pi);
                if (peerDeepMap != null) {
                    final org.json.JSONObject po = peerDeepMap.optJSONObject(String.valueOf(p.dialogId));
                    if (po != null) {
                        final org.json.JSONArray wa = po.optJSONArray("w");
                        if (wa != null) for (int i = 0; i < wa.length(); i++) pi.topWords.add(wa.optString(i, ""));
                        final org.json.JSONArray sa = po.optJSONArray("s");
                        if (sa != null) for (int i = 0; i < sa.length(); i++) pi.sampleSnippets.add(sa.optString(i, ""));
                    }
                }
                final IosgramWrappedStore.CompatInfo ci = compatByPeer.get(p.dialogId);
                if (ci != null) {
                    pi.compatScore = ci.score;
                    pi.compatReciprocity = ci.reciprocity;
                    pi.compatRhythm = ci.rhythm;
                    pi.compatConsistency = ci.consistency;
                    pi.compatEmotion = ci.emotion;
                }
                in.topPeers.add(pi);
                if (in.topPeers.size() >= 10) break;
            }
        }
        return in;
    }

    private void loadPeerV3(int year, IosgramWrappedCore.PeerProfileInput pi) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return;
            final SQLiteDatabase d = db();
            final String[] args = new String[]{String.valueOf(year), String.valueOf(pi.dialogId)};
            try (Cursor c = d.rawQuery("SELECT bidirectional, sampled_in FROM daily_peer_meta WHERE year=? AND dialog_id=?", args)) {
                if (c.moveToFirst()) {
                    pi.isBidirectional = c.getInt(0) != 0;
                    final int sampledIn = c.getInt(1);
                    if (!pi.hasBalance && sampledIn > 0) {
                        pi.recvCount = sampledIn;
                        pi.hasBalance = true;
                    }
                }
            } catch (Throwable ignore) {}
            try (Cursor c = d.rawQuery("SELECT topic_id, cnt FROM daily_peer_topics WHERE year=? AND dialog_id=? ORDER BY cnt DESC LIMIT 12", args)) {
                while (c.moveToNext()) pi.topicCounts.put(c.getString(0), c.getInt(1));
            } catch (Throwable ignore) {}
            try (Cursor c = d.rawQuery("SELECT artist, cnt FROM daily_peer_artists WHERE year=? AND dialog_id=? ORDER BY cnt DESC LIMIT 8", args)) {
                while (c.moveToNext()) pi.artistCounts.put(c.getString(0), c.getInt(1));
            } catch (Throwable ignore) {}
            try (Cursor c = d.rawQuery("SELECT phrase, cnt FROM daily_peer_phrases WHERE year=? AND dialog_id=? ORDER BY cnt DESC LIMIT 24", args)) {
                while (c.moveToNext() && pi.phraseCounts.size() < 12) {
                    final String ph = c.getString(0);
                    if (!IosgramWrappedEntities.isGenericStopPhrase(ph)) pi.phraseCounts.put(ph, c.getInt(1));
                }
            } catch (Throwable ignore) {}
        }
    }

    private static int computeZeroGapDays(List<String> sortedDayKeys) {
        if (sortedDayKeys == null || sortedDayKeys.size() < 2) return 0;
        Collections.sort(sortedDayKeys);
        final SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        int maxGap = 0;
        long prevMs = -1L;
        for (String k : sortedDayKeys) {
            try {
                final long ms = fmt.parse(k).getTime();
                if (prevMs > 0L) {
                    final int diff = (int) ((ms - prevMs) / 86_400_000L) - 1;
                    if (diff > maxGap) maxGap = diff;
                }
                prevMs = ms;
            } catch (Throwable ignore) {}
        }
        return maxGap;
    }

    // ---- AI Runs, Cards & Image Query Cache ---------------------------------------------------

    public void saveRun(int year, String summaryHash, String summaryJson, String provider, String model,
                        int sentCount, IosgramWrappedNarrative.WrappedNarrativeV1 narrative,
                        Map<String, List<String>> cardImagePaths,
                        Map<String, List<IosgramWrappedCore.ImageCandidate>> cardCandidates) {
        if (narrative == null) return;
        synchronized (dbLock) {
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                final ContentValues rv = new ContentValues();
                rv.put("year", year);
                rv.put("summary_hash", summaryHash != null ? summaryHash : "");
                rv.put("summary_json", summaryJson != null ? summaryJson : "{}");
                rv.put("narrative_json", narrative.toJson());
                rv.put("provider", provider != null ? provider : "local");
                rv.put("model", model != null ? model : "local-deterministic");
                rv.put("sent_count", sentCount);
                rv.put("created_at", System.currentTimeMillis() / 1000L);
                d.insertWithOnConflict("ai_runs", null, rv, SQLiteDatabase.CONFLICT_REPLACE);

                d.delete("ai_cards", "year=?", new String[]{String.valueOf(year)});
                for (IosgramWrappedNarrative.CardNarrative c : narrative.cards) {
                    final List<String> paths = cardImagePaths != null ? cardImagePaths.get(c.id) : null;
                    final List<IosgramWrappedCore.ImageCandidate> cands = cardCandidates != null ? cardCandidates.get(c.id) : null;
                    final ContentValues cv = new ContentValues();
                    cv.put("year", year);
                    cv.put("card_id", c.id);
                    cv.put("card_json", IosgramWrappedCore.MiniJson.stringify(c.toMap()));
                    cv.put("image_paths_json", IosgramWrappedCore.MiniJson.stringify(paths != null ? paths : Collections.emptyList()));
                    cv.put("candidates_json", encodeCandidates(cands));
                    d.insertWithOnConflict("ai_cards", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                }
                d.setTransactionSuccessful();
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                d.endTransaction();
            }
        }
    }

    public void updateCardImages(int year, String cardId, List<String> paths) {
        synchronized (dbLock) {
            try {
                final ContentValues cv = new ContentValues();
                cv.put("image_paths_json", IosgramWrappedCore.MiniJson.stringify(paths != null ? paths : Collections.emptyList()));
                db().update("ai_cards", cv, "year=? AND card_id=?", new String[]{String.valueOf(year), cardId});
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    public CachedRun loadRun(int year) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return null;
            final SQLiteDatabase d = db();
            CachedRun run = null;
            try (Cursor c = d.rawQuery(
                "SELECT summary_hash, summary_json, narrative_json, provider, model, created_at, sent_count FROM ai_runs WHERE year=?",
                new String[]{String.valueOf(year)})) {
                if (c.moveToFirst()) {
                    final IosgramWrappedNarrative.WrappedNarrativeV1 n =
                        IosgramWrappedNarrative.WrappedNarrativeV1.fromJson(c.getString(2));
                    if (n != null && !n.cards.isEmpty()) {
                        run = new CachedRun(year, c.getString(0), c.getString(1),
                            c.getString(3), c.getString(4), c.getLong(5), c.getInt(6), n);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (run == null) return null;
            try (Cursor c = d.rawQuery("SELECT card_id, image_paths_json, candidates_json FROM ai_cards WHERE year=?",
                    new String[]{String.valueOf(year)})) {
                while (c.moveToNext()) {
                    final String cid = c.getString(0);
                    final List<String> paths = new ArrayList<>();
                    final List<Object> raw = IosgramWrappedCore.MiniJson.asList(IosgramWrappedCore.MiniJson.parse(c.getString(1)));
                    if (raw != null) {
                        for (Object o : raw) {
                            if (o != null) {
                                final String p = String.valueOf(o);
                                paths.add(new File(p).exists() ? p : "");
                            }
                        }
                    }
                    run.cardImagePaths.put(cid, paths);
                    run.cardCandidates.put(cid, decodeCandidates(c.getString(2)));
                }
            } catch (Throwable ignore) {}
            return run;
        }
    }

    public List<IosgramWrappedCore.ImageCandidate> loadCachedImageQuery(String queryKey) {
        if (TextUtils.isEmpty(queryKey)) return null;
        final String hash = IosgramWrappedCore.sha256Hex(queryKey.toLowerCase(Locale.US).trim());
        synchronized (dbLock) {
            if (!dbFile.exists()) return null;
            try (Cursor c = db().rawQuery("SELECT results_json, created_at FROM image_query_cache WHERE query_hash=?",
                    new String[]{hash})) {
                if (c.moveToFirst()) {
                    final long ts = c.getLong(1);
                    if ((System.currentTimeMillis() / 1000L) - ts <= QUERY_CACHE_TTL_SEC) {
                        return decodeCandidates(c.getString(0));
                    }
                }
            } catch (Throwable ignore) {}
            return null;
        }
    }

    public void saveCachedImageQuery(String queryKey, String source, List<IosgramWrappedCore.ImageCandidate> items) {
        if (TextUtils.isEmpty(queryKey) || items == null) return;
        final String hash = IosgramWrappedCore.sha256Hex(queryKey.toLowerCase(Locale.US).trim());
        synchronized (dbLock) {
            try {
                final ContentValues cv = new ContentValues();
                cv.put("query_hash", hash);
                cv.put("query_text", queryKey);
                cv.put("source", source != null ? source : "");
                cv.put("results_json", encodeCandidates(items));
                cv.put("created_at", System.currentTimeMillis() / 1000L);
                db().insertWithOnConflict("image_query_cache", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            } catch (Throwable ignore) {}
        }
    }

    private static String encodeCandidates(List<IosgramWrappedCore.ImageCandidate> list) {
        if (list == null || list.isEmpty()) return "[]";
        final List<Object> out = new ArrayList<>();
        final int lim = Math.min(40, list.size());
        for (int i = 0; i < lim; i++) {
            final IosgramWrappedCore.ImageCandidate c = list.get(i);
            final Map<String, Object> m = new LinkedHashMap<>();
            m.put("u", c.url);
            m.put("t", c.thumbUrl);
            m.put("s", c.source);
            m.put("d", c.domain);
            m.put("tt", c.title);
            m.put("a", c.author);
            m.put("l", c.license);
            m.put("w", c.width);
            m.put("h", c.height);
            out.add(m);
        }
        return IosgramWrappedCore.MiniJson.stringify(out);
    }

    private static List<IosgramWrappedCore.ImageCandidate> decodeCandidates(String json) {
        final List<IosgramWrappedCore.ImageCandidate> out = new ArrayList<>();
        if (TextUtils.isEmpty(json)) return out;
        final List<Object> raw = IosgramWrappedCore.MiniJson.asList(IosgramWrappedCore.MiniJson.parse(json));
        if (raw == null) return out;
        for (Object o : raw) {
            final Map<String, Object> m = IosgramWrappedCore.MiniJson.asMap(o);
            if (m == null) continue;
            final IosgramWrappedCore.ImageCandidate c = new IosgramWrappedCore.ImageCandidate();
            c.url = IosgramWrappedCore.MiniJson.str(m, "u", "");
            c.thumbUrl = IosgramWrappedCore.MiniJson.str(m, "t", "");
            c.source = IosgramWrappedCore.MiniJson.str(m, "s", "");
            c.domain = IosgramWrappedCore.MiniJson.str(m, "d", "");
            c.title = IosgramWrappedCore.MiniJson.str(m, "tt", "");
            c.author = IosgramWrappedCore.MiniJson.str(m, "a", "");
            c.license = IosgramWrappedCore.MiniJson.str(m, "l", "");
            c.width = IosgramWrappedCore.MiniJson.numInt(m, "w", 0);
            c.height = IosgramWrappedCore.MiniJson.numInt(m, "h", 0);
            if (!c.url.isEmpty()) out.add(c);
        }
        return out;
    }

    // ---- Cleanup ------------------------------------------------------------------------------

    public void deleteAiOnly(int year) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return;
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                if (year > 0) {
                    final String[] a = new String[]{String.valueOf(year)};
                    d.delete("ai_runs", "year=?", a);
                    d.delete("ai_cards", "year=?", a);
                } else {
                    d.delete("ai_runs", null, null);
                    d.delete("ai_cards", null, null);
                }
                d.setTransactionSuccessful();
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                d.endTransaction();
            }
        }
    }

    public void clearImageQueryCache() {
        synchronized (dbLock) {
            if (!dbFile.exists()) return;
            try { db().delete("image_query_cache", null, null); } catch (Throwable ignore) {}
        }
    }

    public void deleteYear(int year) {
        synchronized (dbLock) {
            if (!dbFile.exists()) return;
            final SQLiteDatabase d = db();
            d.beginTransactionNonExclusive();
            try {
                final String[] a = new String[]{String.valueOf(year)};
                d.delete("daily_totals_ext", "year=?", a);
                d.delete("daily_phrases", "year=?", a);
                d.delete("daily_entities", "year=?", a);
                d.delete("day_night_topics", "year=?", a);
                d.delete("daily_peer_topics", "year=?", a);
                d.delete("daily_peer_artists", "year=?", a);
                d.delete("daily_peer_phrases", "year=?", a);
                d.delete("daily_peer_meta", "year=?", a);
                d.delete("call_records", "year=?", a);
                d.delete("ai_runs", "year=?", a);
                d.delete("ai_cards", "year=?", a);
                d.delete("v3_meta", "k LIKE ?", new String[]{"%_" + year + "%"});
                d.setTransactionSuccessful();
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                d.endTransaction();
            }
            try { d.execSQL("PRAGMA wal_checkpoint(TRUNCATE)"); } catch (Throwable ignore) {}
        }
    }

    public void deleteAll() {
        synchronized (dbLock) {
            if (dbHelper != null) {
                try { dbHelper.close(); } catch (Throwable ignore) {}
                dbHelper = null;
            }
            deleteDbFiles(dbFile);
        }
    }

    private static void deleteDbFiles(File f) {
        if (f == null) return;
        final String base = f.getAbsolutePath();
        //noinspection ResultOfMethodCallIgnored
        f.delete();
        //noinspection ResultOfMethodCallIgnored
        new File(base + "-wal").delete();
        //noinspection ResultOfMethodCallIgnored
        new File(base + "-shm").delete();
    }

    // ---- DDL ----------------------------------------------------------------------------------

    private static final class DbHelper extends SQLiteOpenHelper {
        DbHelper(String path) {
            super(ApplicationLoader.applicationContext, path, null, DB_VERSION);
        }

        @Override
        public void onConfigure(SQLiteDatabase db) {
            db.enableWriteAheadLogging();
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_totals_ext("
                + "day_key TEXT PRIMARY KEY, year INTEGER NOT NULL, "
                + "short_cnt INTEGER DEFAULT 0, long_cnt INTEGER DEFAULT 0, caps_cnt INTEGER DEFAULT 0, "
                + "ellipsis_cnt INTEGER DEFAULT 0, lower_cnt INTEGER DEFAULT 0, burst_cnt INTEGER DEFAULT 0, "
                + "day_chars INTEGER DEFAULT 0, day_cnt INTEGER DEFAULT 0, "
                + "night_chars INTEGER DEFAULT 0, night_cnt INTEGER DEFAULT 0)");
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_phrases("
                + "year INTEGER NOT NULL, phrase TEXT NOT NULL, cnt INTEGER DEFAULT 0, "
                + "PRIMARY KEY(year, phrase))");
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_entities("
                + "year INTEGER NOT NULL, name TEXT NOT NULL, kind TEXT DEFAULT '', cnt INTEGER DEFAULT 0, "
                + "PRIMARY KEY(year, name))");
            db.execSQL("CREATE TABLE IF NOT EXISTS day_night_topics("
                + "year INTEGER NOT NULL, is_night INTEGER NOT NULL, topic_id TEXT NOT NULL, cnt INTEGER DEFAULT 0, "
                + "PRIMARY KEY(year, is_night, topic_id))");
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_peer_topics("
                + "year INTEGER NOT NULL, dialog_id INTEGER NOT NULL, topic_id TEXT NOT NULL, cnt INTEGER DEFAULT 0, "
                + "PRIMARY KEY(year, dialog_id, topic_id))");
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_peer_artists("
                + "year INTEGER NOT NULL, dialog_id INTEGER NOT NULL, artist TEXT NOT NULL, cnt INTEGER DEFAULT 0, "
                + "PRIMARY KEY(year, dialog_id, artist))");
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_peer_phrases("
                + "year INTEGER NOT NULL, dialog_id INTEGER NOT NULL, phrase TEXT NOT NULL, cnt INTEGER DEFAULT 0, "
                + "PRIMARY KEY(year, dialog_id, phrase))");
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_peer_meta("
                + "year INTEGER NOT NULL, dialog_id INTEGER NOT NULL, bidirectional INTEGER DEFAULT 0, "
                + "sampled_out INTEGER DEFAULT 0, sampled_in INTEGER DEFAULT 0, updated_ts INTEGER DEFAULT 0, "
                + "PRIMARY KEY(year, dialog_id))");
            db.execSQL("CREATE TABLE IF NOT EXISTS call_records("
                + "dialog_id INTEGER NOT NULL, mid INTEGER NOT NULL, year INTEGER NOT NULL, "
                + "date INTEGER DEFAULT 0, duration_sec INTEGER DEFAULT 0, is_out INTEGER DEFAULT 0, is_video INTEGER DEFAULT 0, "
                + "PRIMARY KEY(dialog_id, mid))");
            db.execSQL("CREATE TABLE IF NOT EXISTS ai_runs("
                + "year INTEGER PRIMARY KEY, summary_hash TEXT, summary_json TEXT, narrative_json TEXT, "
                + "provider TEXT, model TEXT, sent_count INTEGER DEFAULT 0, created_at INTEGER DEFAULT 0)");
            db.execSQL("CREATE TABLE IF NOT EXISTS ai_cards("
                + "year INTEGER NOT NULL, card_id TEXT NOT NULL, card_json TEXT, "
                + "image_paths_json TEXT, candidates_json TEXT, "
                + "PRIMARY KEY(year, card_id))");
            db.execSQL("CREATE TABLE IF NOT EXISTS image_query_cache("
                + "query_hash TEXT PRIMARY KEY, query_text TEXT, source TEXT, results_json TEXT, created_at INTEGER DEFAULT 0)");
            db.execSQL("CREATE TABLE IF NOT EXISTS v3_meta(k TEXT PRIMARY KEY, v TEXT)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_phrases_year_cnt ON daily_phrases(year, cnt DESC)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_calls_year ON call_records(year)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_ext_year ON daily_totals_ext(year)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            onCreate(db);
        }

        @Override
        public void onDowngrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            // Companion v3 tables hold purely derived/cached data; rebuild cleanly on schema downgrade.
            final String[] tables = {
                "daily_totals_ext", "daily_phrases", "daily_entities", "day_night_topics",
                "daily_peer_topics", "daily_peer_artists", "daily_peer_phrases", "daily_peer_meta",
                "call_records", "ai_runs", "ai_cards", "image_query_cache", "v3_meta"
            };
            for (String t : tables) {
                try { db.execSQL("DROP TABLE IF EXISTS " + t); } catch (Throwable ignore) {}
            }
            onCreate(db);
        }
    }
}
