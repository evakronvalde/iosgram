package org.telegram.ui.iosgram;

import android.text.TextUtils;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.regex.Pattern;
import org.telegram.tlgen.*;

/**
 * F3: statistics of a private dialog, computed on the device from the local message cache (MessagesStorage),
 * optionally completed with the whole history from the server. Nothing leaves the device.
 */
public class IosgramDialogStats {

    public static final int REPLY_WINDOW_SEC = 12 * 3600;     // a reply counts only within 12 h
    public static final int CONVERSATION_GAP_SEC = 6 * 3600;  // a pause > 6 h starts a new conversation

    // ---- result ----------------------------------------------------------------------------------------------------

    public static class Result implements Cloneable {
        public int total, mine, theirs;
        public long charsMine, charsTheirs, wordsMine, wordsTheirs;
        public int textMine, textTheirs;
        public int photos, videos, voices, rounds, stickers, gifs, files, music, links, calls, forwarded;
        public int photosMine, photosTheirs;
        public int videosMine, videosTheirs;
        public int voicesMine, voicesTheirs;
        public int roundsMine, roundsTheirs;
        public int stickersMine, stickersTheirs;
        public int gifsMine, gifsTheirs;
        public int filesMine, filesTheirs;
        public int musicMine, musicTheirs;
        public int linksMine, linksTheirs;
        public int callsMine, callsTheirs;
        public int forwardedMine, forwardedTheirs;
        public int voiceSeconds, roundSeconds, callSeconds;
        public int voiceSecondsMine, voiceSecondsTheirs;
        public int roundSecondsMine, roundSecondsTheirs;
        public int callSecondsMine, callSecondsTheirs;
        public int[] byHour = new int[24];
        public int[] byWeekday = new int[7]; // Monday = 0
        /** month key (year * 12 + month0) → count */
        public HashMap<Integer, Integer> byMonth = new HashMap<>();
        public int firstDate, lastDate;
        public int activeDays, longestStreak, longestStreakEndDay, currentStreak;
        public int bestDay = -1, bestDayCount;
        public int replyMedianMine = -1, replyMedianTheirs = -1, replyAvgMine = -1, replyAvgTheirs = -1;
        public int startsMine, startsTheirs;
        public ArrayList<Map.Entry<String, Integer>> topWords = new ArrayList<>();
        public ArrayList<Map.Entry<String, Integer>> topPhrases = new ArrayList<>();
        public ArrayList<Map.Entry<String, Integer>> topEmoji = new ArrayList<>();
        /** #97 (15): emoji → {mine, theirs} for the entries of {@link #topEmoji} */
        public HashMap<String, int[]> emojiSplit = new HashMap<>();
        public ArrayList<StickerCount> topStickers = new ArrayList<>();
        public boolean fromServer;
        /** #83 X14: messages kept in iOSgram's own stats archive for this chat (0 = none) */
        public int archived;
        public boolean archiveComplete;

        /** Counters are copied, collections are fresh: the UI never sees a result that is being mutated. */
        Result snapshot() {
            try {
                final Result c = (Result) clone();
                c.byHour = new int[24];
                c.byWeekday = new int[7];
                c.byMonth = new HashMap<>();
                c.topWords = new ArrayList<>();
                c.topPhrases = new ArrayList<>();
                c.topEmoji = new ArrayList<>();
                c.emojiSplit = new HashMap<>();
                c.topStickers = new ArrayList<>();
                return c;
            } catch (CloneNotSupportedException e) {
                throw new RuntimeException(e);
            }
        }
    }

    public static class StickerCount {
        public TLRPC.Document document;
        public String emoji;
        public int count;
        /** 33g: who sent it — the same «you / partner» counter as under the emoji */
        public int mine, theirs;
    }

    public interface Callback {
        void onProgress(int processed, boolean server);

        void onResult(Result result);
    }

    // ---- collector -------------------------------------------------------------------------------------------------

    private final int account;
    private final long dialogId;
    private final long selfId;
    private volatile boolean cancelled;
    private volatile boolean stopServer;

    private final BitSet seen = new BitSet();
    private long[] timeline = new long[1024]; // (date << 32) | ((mid & 0x7FFFFFFF) << 1) | out
    private int timelineSize;
    private int firstCallDate, lastCallDate;
    private double voiceSecMineAcc, voiceSecTheirsAcc;
    private double roundSecMineAcc, roundSecTheirsAcc;
    private final Result r = new Result();
    private final HashMap<String, int[]> words = new HashMap<>();
    private final HashMap<String, int[]> phrases = new HashMap<>();
    private final HashMap<String, int[]> emoji = new HashMap<>();
    private final android.util.LongSparseArray<StickerCount> stickers = new android.util.LongSparseArray<>();
    private final HashSet<String> negations;
    private final HashSet<String> excluded;
    private int processed;

    private static DispatchQueue queue;

    private static synchronized DispatchQueue queue() {
        if (queue == null) {
            queue = new DispatchQueue("iosgramDialogStats");
        }
        return queue;
    }

    public IosgramDialogStats(int account, long dialogId) {
        this.account = account;
        this.dialogId = dialogId;
        this.selfId = UserConfig.getInstance(account).getClientUserId();
        negations = new HashSet<>(IosgramStatsWords.negations());
        excluded = new HashSet<>(IosgramStatsWords.excluded());
    }

    /** F5: statistics of an already loaded list (export «Добавить статистику»). Call off the UI thread. */
    public static Result compute(int account, long dialogId, java.util.List<TLRPC.Message> messages) {
        final IosgramDialogStats s = new IosgramDialogStats(account, dialogId);
        for (TLRPC.Message m : messages) {
            try {
                s.add(m);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return s.finish(true);
    }

    public void cancel() {
        cancelled = true;
    }

    /** Stops the server pass; the statistics are finished with what has been loaded so far. */
    public void stopServer() {
        stopServer = true;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    // ---- #83 X14: persistent history archive ---------------------------------------------------------------------
    // The Telegram cache only keeps the last ~50 messages of a chat, so every opening started from «51». Messages
    // downloaded for the statistics are now kept in an own append-only file (TL-serialized), the next run reads it and
    // only asks the server for what is newer (and for the older part if the previous download was stopped).

    public static final String KEY_KEEP = "stats_keep_history";

    public static boolean keepHistory() {
        return IosgramConfig.prefs().getBoolean(KEY_KEEP, true);
    }

    public static void setKeepHistory(boolean v) {
        IosgramConfig.prefs().edit().putBoolean(KEY_KEEP, v).apply();
    }

    public static java.io.File archiveDir() {
        final java.io.File d = new java.io.File(org.telegram.messenger.ApplicationLoader.getFilesDirFixed(), "iosgram_stats");
        d.mkdirs();
        return d;
    }

    private static java.io.File archiveFile(int account, long dialogId) {
        return new java.io.File(archiveDir(), account + "_" + dialogId + ".bin");
    }

    private static String completeKey(int account, long dialogId) {
        return "stats_done_" + account + "_" + dialogId;
    }

    public static long archiveSize(int account, long dialogId) {
        final java.io.File f = archiveFile(account, dialogId);
        return f.exists() ? f.length() : 0;
    }

    public static void deleteArchive(int account, long dialogId) {
        archiveFile(account, dialogId).delete();
        IosgramConfig.prefs().edit().remove(completeKey(account, dialogId)).apply();
    }

    /** {files, bytes} of every kept archive. */
    public static long[] archivesTotal() {
        long n = 0, bytes = 0;
        final java.io.File[] files = archiveDir().listFiles();
        if (files != null) for (java.io.File f : files) {
            if (f.getName().endsWith(".bin")) {
                n++;
                bytes += f.length();
            }
        }
        return new long[]{n, bytes};
    }

    public static void deleteAllArchives() {
        final java.io.File[] files = archiveDir().listFiles();
        if (files != null) for (java.io.File f : files) f.delete();
        final android.content.SharedPreferences.Editor e = IosgramConfig.prefs().edit();
        for (String k : IosgramConfig.prefs().getAll().keySet()) if (k.startsWith("stats_done_")) e.remove(k);
        e.apply();
    }

    private int archiveMinId = Integer.MAX_VALUE, archiveMaxId, archiveCount;
    private final BitSet archivedIds = new BitSet();
    private boolean archiveComplete;

    private void readArchive(Callback callback) {
        final java.io.File f = archiveFile(account, dialogId);
        if (!f.exists()) return;
        archiveComplete = IosgramConfig.prefs().getBoolean(completeKey(account, dialogId), false);
        try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(f), 1 << 16))) {
            int n = 0;
            while (!cancelled) {
                final int len;
                try {
                    len = in.readInt();
                } catch (java.io.EOFException eof) {
                    break;
                }
                if (len <= 0 || len > (4 << 20)) break; // broken tail
                final byte[] b = new byte[len];
                in.readFully(b);
                final org.telegram.tgnet.SerializedData sd = new org.telegram.tgnet.SerializedData(b);
                final TLRPC.Message m = TLRPC.Message.TLdeserialize(sd, sd.readInt32(false), false);
                sd.cleanup();
                if (m == null) continue;
                if (m.id > 0) {
                    if (archivedIds.get(m.id)) continue;
                    archivedIds.set(m.id);
                }
                archiveMinId = Math.min(archiveMinId, m.id);
                archiveMaxId = Math.max(archiveMaxId, m.id);
                archiveCount++;
                add(m);
                if (++n % 2000 == 0) {
                    final int p = processed;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!cancelled) callback.onProgress(p, false);
                    });
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void appendArchive(ArrayList<TLRPC.Message> list) {
        if (list.isEmpty() || !keepHistory()) return;
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(archiveFile(account, dialogId), true), 1 << 16))) {
            for (TLRPC.Message m : list) {
                if (m.id <= 0 || archivedIds.get(m.id)) continue;
                archivedIds.set(m.id);
                final org.telegram.tgnet.SerializedData sd = new org.telegram.tgnet.SerializedData(m.getObjectSize());
                m.serializeToStream(sd);
                final byte[] b = sd.toByteArray();
                sd.cleanup();
                out.writeInt(b.length);
                out.write(b);
                archiveMinId = Math.min(archiveMinId, m.id);
                archiveMaxId = Math.max(archiveMaxId, m.id);
                archiveCount++;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** Pass 1: everything cached on the device. */
    public void runLocal(Callback callback) {
        queue().postRunnable(() -> {
            try {
                readLocal(callback);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (cancelled) {
                return;
            }
            final Result result = finish(false);
            AndroidUtilities.runOnUIThread(() -> {
                if (!cancelled) callback.onResult(result);
            });
        });
    }

    /** Pass 2: the whole history from the server (only messages not counted yet are added). */
    public void runServer(Callback callback) {
        stopServer = false;
        // #97 (15): its own thread — it may keep running after the sheet is closed, and must not block the
        // local pass of another chat's statistics on the shared queue
        final Thread th = new Thread(() -> {
            try {
                readServer(callback);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (cancelled) {
                return;
            }
            final Result result = finish(true);
            AndroidUtilities.runOnUIThread(() -> {
                if (!cancelled) callback.onResult(result);
            });
        }, "iosgramStatsServer");
        th.setPriority(Thread.MIN_PRIORITY + 1);
        th.start();
    }

    private void readLocal(Callback callback) throws Exception {
        readArchive(callback);
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        final boolean encrypted = DialogObject.isEncryptedDialog(dialogId);
        // Non-secret chats store unsent/pending local messages with negative mid; skip them to avoid duplicates.
        int lastMid = encrypted ? Integer.MIN_VALUE : 0;
        while (!cancelled) {
            final int fromMid = lastMid;
            final ArrayList<TLRPC.Message> batch = new ArrayList<>();
            final CountDownLatch latch = new CountDownLatch(1);
            storage.getStorageQueue().postRunnable(() -> {
                SQLiteCursor cursor = null;
                try {
                    cursor = storage.getDatabase().queryFinalized(String.format(Locale.US,
                        "SELECT mid, data FROM messages_v2 WHERE uid = %d AND mid > %d ORDER BY mid ASC LIMIT 1500", dialogId, fromMid));
                    while (cursor.next()) {
                        final NativeByteBuffer data = cursor.byteBufferValue(1);
                        if (data == null) continue;
                        final TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                        if (message != null) {
                            message.readAttachPath(data, selfId);
                            batch.add(message);
                        }
                        data.reuse();
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                } finally {
                    if (cursor != null) cursor.dispose();
                    latch.countDown();
                }
            });
            latch.await(20, java.util.concurrent.TimeUnit.SECONDS);
            if (batch.isEmpty()) {
                break;
            }
            for (TLRPC.Message m : batch) {
                lastMid = Math.max(lastMid, m.id);
                add(m);
            }
            final int p = processed;
            AndroidUtilities.runOnUIThread(() -> {
                if (!cancelled) callback.onProgress(p, false);
            });
            if (batch.size() < 1500) {
                break;
            }
        }
    }

    private void readServer(Callback callback) throws Exception {
        final TLGen_InputPeer peer = MessagesController.getInstance(account).getInputPeer(dialogId);
        if (peer == null) {
            return;
        }
        int offsetId = 0;
        int guard = 0;
        // #83 X14: with an archive, first fetch only what is newer than it, then (if the last run was stopped) the
        // part older than the archive
        boolean topPhase = archiveCount > 0;
        boolean reachedEnd = false;
        // Phase 10: adaptive pipelined fetcher (up to 4 concurrent add_offset pages per RTT, 0ms base delay,
        // graceful backoff only on FLOOD_WAIT, and batched archive flushes every 1500 messages -> 8-16x faster!).
        int windowSize = 4;
        int cleanBatches = 0;
        long adaptiveDelayMs = 0L;
        long lastUiPushMs = 0L;
        final ArrayList<TLRPC.Message> archiveBatch = new ArrayList<>(1600);
        try {
            while (!cancelled && !stopServer && guard++ < 100000) {
                if (adaptiveDelayMs > 0L) {
                    if (!sleepInterruptible(adaptiveDelayMs)) break;
                }
                final int batchPages = topPhase ? Math.min(windowSize, 2) : windowSize;
                final Object[] responses = new Object[batchPages];
                final CountDownLatch latch = new CountDownLatch(batchPages);
                final int baseOffsetId = offsetId;
                for (int k = 0; k < batchPages; k++) {
                    final int idx = k;
                    final TLMethod_messages_getHistory req = new TLMethod_messages_getHistory();
                    req.peer = peer;
                    req.offset_id = baseOffsetId;
                    req.add_offset = k * 100;
                    req.limit = 100;
                    ConnectionsManager.getInstance(account).sendRequest((org.telegram.tgnet.TLMethod<?>) req, (res, err) -> {
                        responses[idx] = err != null ? err : res;
                        latch.countDown();
                    });
                }
                latch.await(28, java.util.concurrent.TimeUnit.SECONDS);
                if (cancelled || stopServer) break;

                // Check for FLOOD_WAIT across the batch first
                int maxFloodSec = 0;
                for (int k = 0; k < batchPages; k++) {
                    if (responses[k] instanceof TLRPC.TL_error) {
                        final int fw = parseFloodSeconds(((TLRPC.TL_error) responses[k]).text);
                        if (fw > maxFloodSec) maxFloodSec = fw;
                    }
                }
                if (maxFloodSec > 0) {
                    windowSize = 1;
                    cleanBatches = 0;
                    adaptiveDelayMs = Math.min(200L, adaptiveDelayMs + 40L);
                    if (!sleepInterruptible(Math.min(180, maxFloodSec + 1) * 1000L)) break;
                    continue;
                }

                // Process valid consecutive pages in order starting from k=0
                int minId = Integer.MAX_VALUE;
                boolean reachedArchive = false;
                boolean anyMessages = false;
                boolean shortPage = false;
                boolean fatalError = false;
                for (int k = 0; k < batchPages; k++) {
                    final Object o = responses[k];
                    if (o instanceof TLRPC.TL_error) {
                        if (k == 0) fatalError = true;
                        break;
                    }
                    if (!(o instanceof TLGen_messages_Messages)) {
                        if (k == 0) fatalError = true;
                        break;
                    }
                    final TLGen_messages_Messages res = (TLGen_messages_Messages) o;
                    if (res.messages == null || res.messages.isEmpty()) {
                        shortPage = true;
                        break;
                    }
                    anyMessages = true;
                    for (TLRPC.Message m : res.messages) {
                        if (m.id > 0 && m.id < minId) minId = m.id;
                        if (topPhase && m.id <= archiveMaxId) reachedArchive = true;
                        if (m.id > 0 && !seen.get(m.id)) {
                            add(m);
                        }
                        if (m.id > 0 && !archivedIds.get(m.id) && !(m instanceof TLRPC.TL_messageEmpty)) {
                            archiveBatch.add(m);
                        }
                    }
                    if (topPhase && reachedArchive) {
                        break;
                    }
                    if (res.messages.size() < 100) {
                        // Do not prematurely stop on k > 0 (or slightly short page) — Telegram can return 98-99
                        // items mid-history when deleted/service rows sit inside the window. Only mark end if
                        // an empty page was returned or k == 0 returned < 100 and hit minId <= 1.
                        if (k == 0 && res.messages.size() < 40) {
                            shortPage = true;
                        }
                        break;
                    }
                }

                if (archiveBatch.size() >= 1500) {
                    appendArchive(archiveBatch);
                    archiveBatch.clear();
                }

                final long nowMs = System.currentTimeMillis();
                if (anyMessages && (nowMs - lastUiPushMs >= 120L || shortPage || reachedArchive)) {
                    lastUiPushMs = nowMs;
                    final int p = processed;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!cancelled) callback.onProgress(p, true);
                    });
                }

                if (fatalError) {
                    break;
                }
                if (!anyMessages) {
                    if (!topPhase) reachedEnd = true;
                    if (topPhase && !archiveComplete && archiveMinId != Integer.MAX_VALUE) {
                        topPhase = false;
                        offsetId = archiveMinId;
                        continue;
                    }
                    break;
                }

                cleanBatches++;
                if (cleanBatches >= 8) {
                    if (windowSize < 4) windowSize++;
                    if (adaptiveDelayMs > 0L) adaptiveDelayMs = Math.max(0L, adaptiveDelayMs - 20L);
                    cleanBatches = 0;
                }

                if (topPhase && reachedArchive) {
                    if (archiveComplete) break; // everything older is in the archive already
                    topPhase = false;
                    offsetId = Math.min(minId, archiveMinId);
                    continue;
                }
                if (shortPage || minId == Integer.MAX_VALUE || minId <= 1 || minId == offsetId) {
                    if (!topPhase) reachedEnd = true;
                    if (topPhase && !archiveComplete && archiveMinId != Integer.MAX_VALUE) {
                        topPhase = false;
                        offsetId = archiveMinId;
                        continue;
                    }
                    break;
                }
                offsetId = minId;
            }
        } finally {
            if (!archiveBatch.isEmpty()) {
                appendArchive(archiveBatch);
                archiveBatch.clear();
            }
        }
        if (reachedEnd && !cancelled && !stopServer && keepHistory() && archiveCount > 0) {
            archiveComplete = true;
            IosgramConfig.prefs().edit().putBoolean(completeKey(account, dialogId), true).apply();
        }
    }

    private static int parseFloodSeconds(String text) {
        if (text == null) return 0;
        if (text.startsWith("FLOOD_WAIT_")) {
            try { return Math.max(1, Integer.parseInt(text.substring("FLOOD_WAIT_".length()))); } catch (Exception ignore) { return 5; }
        }
        if (text.startsWith("FLOOD_PREMIUM_WAIT_")) {
            try { return Math.max(1, Integer.parseInt(text.substring("FLOOD_PREMIUM_WAIT_".length()))); } catch (Exception ignore) { return 5; }
        }
        return 0;
    }

    private boolean sleepInterruptible(long totalMs) {
        long rem = totalMs;
        while (rem > 0L && !cancelled && !stopServer) {
            final long step = Math.min(rem, 500L);
            try {
                Thread.sleep(step);
            } catch (InterruptedException ie) {
                return false;
            }
            rem -= step;
        }
        return !cancelled && !stopServer;
    }

    private static final Pattern URL = Pattern.compile("(https?://\\S+|www\\.\\S+|t\\.me/\\S+|@\\w+)", Pattern.CASE_INSENSITIVE);

    private void add(TLRPC.Message m) {
        if (m == null || m instanceof TLRPC.TL_messageEmpty) {
            return;
        }
        if (m.id > 0) {
            if (seen.get(m.id)) return;
            seen.set(m.id);
        }
        final boolean out = m.out || (m.from_id != null && m.from_id.user_id == selfId && selfId != dialogId);
        if (m instanceof TLRPC.TL_messageService) {
            if (m.action instanceof TLGen_MessageAction_messageActionPhoneCall) {
                final int dur = Math.max(0, ((TLGen_MessageAction_messageActionPhoneCall) m.action).duration);
                r.calls++;
                r.callSeconds += dur;
                if (out) {
                    r.callsMine++;
                    r.callSecondsMine += dur;
                } else {
                    r.callsTheirs++;
                    r.callSecondsTheirs += dur;
                }
                // Keep call dates for empty-chat fallback without polluting message timeline / reply times / byHour sums.
                if (m.date > 0) {
                    if (firstCallDate == 0 || m.date < firstCallDate) firstCallDate = m.date;
                    if (m.date > lastCallDate) lastCallDate = m.date;
                }
            }
            return;
        }
        processed++;
        r.total++;
        if (out) r.mine++; else r.theirs++;
        addTimeline(m.date, m.id, out);

        if (m.fwd_from != null) {
            r.forwarded++;
            if (out) r.forwardedMine++; else r.forwardedTheirs++;
        }

        // media & attachments (with per-sender mine/theirs counts, matching stickers)
        final TLRPC.MessageMedia media = MessageObject.getMedia(m);
        boolean hasLink = false;
        if (media instanceof TLRPC.TL_messageMediaPhoto) {
            r.photos++;
            if (out) r.photosMine++; else r.photosTheirs++;
        } else if (media instanceof TLRPC.TL_messageMediaDocument) {
            final TLRPC.Document doc = MessageObject.getDocument(m);
            if (MessageObject.isStickerMessage(m) || MessageObject.isAnimatedStickerMessage(m)) {
                r.stickers++;
                if (out) r.stickersMine++; else r.stickersTheirs++;
                if (doc != null) {
                    StickerCount sc = stickers.get(doc.id);
                    if (sc == null) {
                        sc = new StickerCount();
                        sc.document = doc;
                        for (TLRPC.DocumentAttribute a : doc.attributes) {
                            if (a instanceof TLRPC.TL_documentAttributeSticker) {
                                sc.emoji = a.alt;
                            }
                        }
                        stickers.put(doc.id, sc);
                    }
                    sc.count++;
                    if (out) sc.mine++; else sc.theirs++;
                }
            } else if (MessageObject.isVoiceMessage(m)) {
                r.voices++;
                final double dur = Math.max(0.0, MessageObject.getDocumentDuration(doc));
                if (out) {
                    r.voicesMine++;
                    voiceSecMineAcc += dur;
                } else {
                    r.voicesTheirs++;
                    voiceSecTheirsAcc += dur;
                }
            } else if (MessageObject.isRoundVideoMessage(m)) {
                r.rounds++;
                final double dur = Math.max(0.0, MessageObject.getDocumentDuration(doc));
                if (out) {
                    r.roundsMine++;
                    roundSecMineAcc += dur;
                } else {
                    r.roundsTheirs++;
                    roundSecTheirsAcc += dur;
                }
            } else if (MessageObject.isGifMessage(m) || MessageObject.isNewGifMessage(m)) {
                r.gifs++;
                if (out) r.gifsMine++; else r.gifsTheirs++;
            } else if (MessageObject.isVideoMessage(m)) {
                r.videos++;
                if (out) r.videosMine++; else r.videosTheirs++;
            } else if (MessageObject.isMusicMessage(m)) {
                r.music++;
                if (out) r.musicMine++; else r.musicTheirs++;
            } else if (doc != null) {
                r.files++;
                if (out) r.filesMine++; else r.filesTheirs++;
            }
        } else if (media instanceof TLRPC.TL_messageMediaWebPage) {
            if (media.webpage != null && !(media.webpage instanceof TLGen_WebPage_webPageEmpty)) {
                hasLink = true;
            }
        }
        // Also catch URL entities inside photo/video/file captions and plain messages without double-counting
        if (!hasLink && m.entities != null) {
            for (TLRPC.MessageEntity e : m.entities) {
                if (e instanceof TLRPC.TL_messageEntityUrl || e instanceof TLRPC.TL_messageEntityTextUrl) {
                    hasLink = true;
                    break;
                }
            }
        }
        if (hasLink) {
            r.links++;
            if (out) r.linksMine++; else r.linksTheirs++;
        }

        // text: exclude forwarded posts from text/chars/words/emoji consistently so averages stay accurate
        final String text = m.message;
        if (!TextUtils.isEmpty(text) && m.fwd_from == null) {
            if (out) {
                r.textMine++;
                r.charsMine += text.length();
            } else {
                r.textTheirs++;
                r.charsTheirs += text.length();
            }
            if (m.via_bot_id == 0L && !(m.reply_markup instanceof TLRPC.TL_replyInlineMarkup)) {
                try {
                    final String cleanEmojiText = IosgramWrappedStore.stripCustomEmojiSpans(text, m.entities);
                    final ArrayList<Emoji.EmojiSpanRange> ranges = Emoji.parseEmojis(cleanEmojiText);
                    for (Emoji.EmojiSpanRange range : ranges) {
                        if (range.code == null) continue;
                        final String code = range.code.toString();
                        if (isTextSymbol(code)) continue;
                        int[] c = emoji.get(code);
                        if (c == null) emoji.put(code, c = new int[3]);
                        c[0]++;
                        c[out ? 1 : 2]++;
                    }
                } catch (Throwable ignore) {
                }
            }
            final int wordCount = countWords(text);
            if (out) r.wordsMine += wordCount; else r.wordsTheirs += wordCount;
        }
    }

    /** #97 (15): ©, ®, ™, arrows, ▶, ☺ typed as plain text (no emoji presentation selector) are not emoji. */
    static boolean isTextSymbol(String code) {
        if (code.isEmpty()) return true;
        if (code.indexOf('\uFE0F') >= 0 || code.indexOf('\u20E3') >= 0) return false;
        final int cp = code.codePointAt(0);
        if (Character.charCount(cp) != code.length()) return false; // sequences (skin tones, ZWJ…) are real emoji
        if (cp < 0x2000) return true; // ©, ®, digits, #, *
        if (cp >= 0x2000 && cp <= 0x2BFF) {
            // the few BMP symbols that default to emoji presentation
            switch (cp) {
                case 0x231A: case 0x231B: case 0x23E9: case 0x23EA: case 0x23EB: case 0x23EC: case 0x23F0: case 0x23F3:
                case 0x25FD: case 0x25FE: case 0x2614: case 0x2615: case 0x2648: case 0x2649: case 0x264A: case 0x264B:
                case 0x264C: case 0x264D: case 0x264E: case 0x264F: case 0x2650: case 0x2651: case 0x2652: case 0x2653:
                case 0x267F: case 0x2693: case 0x26A1: case 0x26AA: case 0x26AB: case 0x26BD: case 0x26BE: case 0x26C4:
                case 0x26C5: case 0x26CE: case 0x26D4: case 0x26EA: case 0x26F2: case 0x26F3: case 0x26F5: case 0x26FA:
                case 0x26FD: case 0x2705: case 0x270A: case 0x270B: case 0x2728: case 0x274C: case 0x274E: case 0x2753:
                case 0x2754: case 0x2755: case 0x2757: case 0x2795: case 0x2796: case 0x2797: case 0x27B0: case 0x27BF:
                case 0x2B1B: case 0x2B1C: case 0x2B50: case 0x2B55:
                    return false;
                default:
                    return true;
            }
        }
        return cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299;
    }

    private void addTimeline(int date, int mid, boolean out) {
        if (date <= 0) return;
        if (timelineSize == timeline.length) {
            timeline = Arrays.copyOf(timeline, timeline.length * 2);
        }
        final long idKey = (long) (mid > 0 ? (mid & 0x7FFFFFFF) : 0);
        timeline[timelineSize++] = ((long) date << 32) | (idKey << 1) | (out ? 1L : 0L);
    }

    /** Tokenises, merges negations with the next word, counts words and 2–3-word phrases. Returns the word count. */
    private int countWords(String text) {
        final String clean = URL.matcher(text).replaceAll(" ").toLowerCase(Locale.ROOT).replace('ё', 'е');
        final ArrayList<String> tokens = new ArrayList<>();
        final StringBuilder sb = new StringBuilder();
        for (int i = 0, n = clean.length(); i <= n; i++) {
            final char ch = i < n ? clean.charAt(i) : ' ';
            if (Character.isLetter(ch) || ch == '\'' || ch == '’' || (ch == '-' && sb.length() > 0)) {
                sb.append(ch == '’' ? '\'' : ch);
            } else if (Character.isDigit(ch)) {
                sb.setLength(0);
                // numbers break words and phrases
                tokens.add("");
                while (i + 1 < n && Character.isLetterOrDigit(clean.charAt(i + 1))) i++;
            } else {
                if (sb.length() > 0) {
                    String t = sb.toString();
                    while (t.endsWith("-") || t.endsWith("'")) t = t.substring(0, t.length() - 1);
                    while (t.startsWith("'")) t = t.substring(1);
                    if (!t.isEmpty()) tokens.add(t);
                    sb.setLength(0);
                }
                if (ch == '.' || ch == '!' || ch == '?' || ch == ',' || ch == ';' || ch == ':' || ch == '\n') {
                    tokens.add(""); // punctuation breaks phrases
                }
            }
        }
        int wordCount = 0;
        final ArrayList<String> chain = new ArrayList<>();
        for (int i = 0; i < tokens.size(); i++) {
            String t = tokens.get(i);
            if (t.isEmpty()) {
                flushChain(chain);
                continue;
            }
            wordCount++;
            String unit;
            if (negations.contains(t) && i + 1 < tokens.size() && !tokens.get(i + 1).isEmpty()) {
                final String nxt = tokens.get(i + 1);
                if (nxt.length() >= 3 && !IosgramStatsWords.isStopWord(nxt) && !excluded.contains(nxt)) {
                    unit = t + " " + nxt;
                    i++;
                    wordCount++;
                } else {
                    flushChain(chain);
                    continue;
                }
            } else if (IosgramStatsWords.isStopWord(t) || excluded.contains(t) || t.length() < 3) {
                flushChain(chain);
                continue;
            } else {
                unit = t;
            }
            if (excluded.contains(unit)) {
                flushChain(chain);
                continue;
            }
            inc(words, unit);
            chain.add(unit);
        }
        flushChain(chain);
        if (words.size() > 400000) prune(words);
        if (phrases.size() > 400000) prune(phrases);
        return wordCount;
    }

    private void flushChain(ArrayList<String> chain) {
        final int n = chain.size();
        for (int i = 0; i + 1 < n; i++) {
            inc(phrases, chain.get(i) + " " + chain.get(i + 1));
            if (i + 2 < n) {
                inc(phrases, chain.get(i) + " " + chain.get(i + 1) + " " + chain.get(i + 2));
            }
        }
        chain.clear();
    }

    private static void inc(HashMap<String, int[]> map, String key) {
        int[] c = map.get(key);
        if (c == null) map.put(key, c = new int[1]);
        c[0]++;
    }

    private static void prune(HashMap<String, int[]> map) {
        map.values().removeIf(c -> c[0] <= 1);
    }

    // ---- finishing -------------------------------------------------------------------------------------------------

    private static ArrayList<Map.Entry<String, Integer>> top(HashMap<String, int[]> map, int limit, int min) {
        final ArrayList<Map.Entry<String, Integer>> list = new ArrayList<>();
        for (Map.Entry<String, int[]> e : map.entrySet()) {
            if (e.getValue()[0] >= min) {
                list.add(new java.util.AbstractMap.SimpleEntry<>(e.getKey(), e.getValue()[0]));
            }
        }
        Collections.sort(list, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
        if (list.size() > limit) {
            return new ArrayList<>(list.subList(0, limit));
        }
        return list;
    }

    private Result finish(boolean server) {
        final Result out = r.snapshot();
        out.voiceSecondsMine = (int) Math.round(voiceSecMineAcc);
        out.voiceSecondsTheirs = (int) Math.round(voiceSecTheirsAcc);
        out.voiceSeconds = (int) Math.round(voiceSecMineAcc + voiceSecTheirsAcc);
        out.roundSecondsMine = (int) Math.round(roundSecMineAcc);
        out.roundSecondsTheirs = (int) Math.round(roundSecTheirsAcc);
        out.roundSeconds = (int) Math.round(roundSecMineAcc + roundSecTheirsAcc);
        out.fromServer = server;
        out.archived = archiveCount;
        out.archiveComplete = archiveComplete;

        final long[] tl = Arrays.copyOf(timeline, timelineSize);
        Arrays.sort(tl);
        final TimeZone tz = TimeZone.getDefault();
        final Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        // 32d PERF-29: primitive SparseIntArray avoids Integer boxing across 100k+ messages
        final android.util.SparseIntArray perDay = new android.util.SparseIntArray(512);
        final android.util.SparseIntArray byMonthSparse = new android.util.SparseIntArray(64);
        final ArrayList<Integer> replyMine = new ArrayList<>(), replyTheirs = new ArrayList<>();
        out.startsMine = out.startsTheirs = 0;
        int prevDate = 0;
        boolean prevOut = false;
        boolean havePrev = false;
        for (long v : tl) {
            final int date = (int) (v >>> 32);
            final boolean isOut = (v & 1L) == 1L;
            final int offset = tz.getOffset(date * 1000L) / 1000;
            final int local = date + offset;
            final int day = Math.floorDiv(local, 86400);
            final int hour = Math.floorMod(local, 86400) / 3600;
            out.byHour[hour]++;
            out.byWeekday[Math.floorMod(day + 3, 7)]++; // 1970-01-01 was a Thursday
            perDay.put(day, perDay.get(day, 0) + 1);
            if (!havePrev || date - prevDate > CONVERSATION_GAP_SEC) {
                if (isOut) out.startsMine++; else out.startsTheirs++;
            } else if (isOut != prevOut && date - prevDate <= REPLY_WINDOW_SEC) {
                (isOut ? replyMine : replyTheirs).add(Math.max(0, date - prevDate));
            }
            prevDate = date;
            prevOut = isOut;
            havePrev = true;
        }
        out.firstDate = tl.length > 0 ? (int) (tl[0] >>> 32) : firstCallDate;
        out.lastDate = tl.length > 0 ? (int) (tl[tl.length - 1] >>> 32) : lastCallDate;

        final int dayCount = perDay.size();
        out.activeDays = dayCount;
        out.longestStreak = 0;
        out.bestDay = -1;
        out.bestDayCount = 0;
        int run = 0, prevDay = Integer.MIN_VALUE;
        for (int idx = 0; idx < dayCount; idx++) {
            final int d = perDay.keyAt(idx);
            run = d == prevDay + 1 ? run + 1 : 1;
            if (run > out.longestStreak) {
                out.longestStreak = run;
                out.longestStreakEndDay = d;
            }
            prevDay = d;
            final int c = perDay.valueAt(idx);
            if (c > out.bestDayCount) {
                out.bestDayCount = c;
                out.bestDay = d;
            }
            cal.setTimeInMillis(d * 86400000L);
            final int key = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH);
            byMonthSparse.put(key, byMonthSparse.get(key, 0) + c);
        }
        for (int idx = 0; idx < byMonthSparse.size(); idx++) {
            out.byMonth.put(byMonthSparse.keyAt(idx), byMonthSparse.valueAt(idx));
        }
        final long now = System.currentTimeMillis() / 1000L;
        final int today = Math.floorDiv((int) (now + tz.getOffset(now * 1000L) / 1000), 86400);
        out.currentStreak = 0;
        if (dayCount > 0) {
            final int last = perDay.keyAt(dayCount - 1);
            if (last >= today - 1) {
                int streak = 1;
                for (int i = dayCount - 2; i >= 0 && perDay.keyAt(i) == perDay.keyAt(i + 1) - 1; i--) streak++;
                out.currentStreak = streak;
            }
        }
        out.replyMedianMine = median(replyMine);
        out.replyMedianTheirs = median(replyTheirs);
        out.replyAvgMine = average(replyMine);
        out.replyAvgTheirs = average(replyTheirs);

        out.topWords.addAll(top(words, 15, 2));
        final ArrayList<Map.Entry<String, Integer>> ph = top(phrases, 40, 3);
        // drop a 2-word phrase when a 3-word phrase containing it is as frequent
        for (int i = 0; i < ph.size() && out.topPhrases.size() < 10; i++) {
            final Map.Entry<String, Integer> e = ph.get(i);
            boolean redundant = false;
            for (Map.Entry<String, Integer> other : ph) {
                if (other != e && other.getKey().length() > e.getKey().length() && other.getKey().contains(e.getKey())
                    && other.getValue() >= e.getValue() * 0.8f) {
                    redundant = true;
                    break;
                }
            }
            if (!redundant) out.topPhrases.add(e);
        }
        // #97 (15): an emoji used once in a short history is noise — it must repeat
        out.topEmoji.addAll(top(emoji, 12, r.total > 3000 ? 3 : 2));
        for (Map.Entry<String, Integer> e : out.topEmoji) {
            final int[] c = emoji.get(e.getKey());
            if (c != null && c.length >= 3) out.emojiSplit.put(e.getKey(), new int[]{c[1], c[2]});
        }
        final ArrayList<StickerCount> st = new ArrayList<>(stickers.size());
        for (int i = 0; i < stickers.size(); i++) st.add(stickers.valueAt(i));
        Collections.sort(st, (a, b) -> Integer.compare(b.count, a.count));
        for (int i = 0; i < Math.min(9, st.size()); i++) out.topStickers.add(st.get(i)); // 33g: 3 × 3
        return out;
    }

    private static int median(ArrayList<Integer> list) {
        if (list.isEmpty()) return -1;
        Collections.sort(list);
        final int n = list.size();
        return n % 2 == 1 ? list.get(n / 2) : (list.get(n / 2 - 1) + list.get(n / 2)) / 2;
    }

    private static int average(ArrayList<Integer> list) {
        if (list.isEmpty()) return -1;
        long sum = 0;
        for (int v : list) sum += v;
        return (int) Math.round((double) sum / list.size());
    }
}
