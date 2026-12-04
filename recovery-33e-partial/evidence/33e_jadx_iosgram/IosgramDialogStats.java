package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.LongSparseArray;
import android.util.SparseIntArray;
import j$.util.Collection;
import j$.util.DesugarTimeZone;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import org.jni_zero.JniPtrImplBase$;
import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC$TL_error;
import org.telegram.ui.Components.ReplyMessageLine$;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramDialogStats {
    public static final int CONVERSATION_GAP_SEC = 21600;
    public static final String KEY_KEEP = "stats_keep_history";
    public static final int REPLY_WINDOW_SEC = 43200;
    private static final Pattern URL = null;
    private static DispatchQueue queue;
    private final int account;
    private boolean archiveComplete;
    private int archiveCount;
    private int archiveMaxId;
    private int archiveMinId;
    private final BitSet archivedIds;
    private volatile boolean cancelled;
    private final long dialogId;
    private final HashMap<String, int[]> emoji;
    private final HashSet<String> excluded;
    private final HashSet<String> negations;
    private final HashMap<String, int[]> phrases;
    private int processed;
    private final Result r;
    private final BitSet seen;
    private final long selfId;
    private final LongSparseArray<StickerCount> stickers;
    private volatile boolean stopServer;
    private long[] timeline;
    private int timelineSize;
    private final HashMap<String, int[]> words;

    public interface Callback {
        void onProgress(int r1, boolean r2);

        void onResult(Result r1);
    }

    public static class Result implements Cloneable {
        public int activeDays;
        public boolean archiveComplete;
        public int archived;
        public int bestDay;
        public int bestDayCount;
        public int[] byHour;
        public HashMap<Integer, Integer> byMonth;
        public int[] byWeekday;
        public int callSeconds;
        public int calls;
        public long charsMine;
        public long charsTheirs;
        public int currentStreak;
        public HashMap<String, int[]> emojiSplit;
        public int files;
        public int firstDate;
        public boolean fromServer;
        public int gifs;
        public int lastDate;
        public int links;
        public int longestStreak;
        public int longestStreakEndDay;
        public int mine;
        public int music;
        public int photos;
        public int replyAvgMine;
        public int replyAvgTheirs;
        public int replyMedianMine;
        public int replyMedianTheirs;
        public int roundSeconds;
        public int rounds;
        public int startsMine;
        public int startsTheirs;
        public int stickers;
        public int textMine;
        public int textTheirs;
        public int theirs;
        public ArrayList<Map.Entry<String, Integer>> topEmoji;
        public ArrayList<Map.Entry<String, Integer>> topPhrases;
        public ArrayList<StickerCount> topStickers;
        public ArrayList<Map.Entry<String, Integer>> topWords;
        public int total;
        public int videos;
        public int voiceSeconds;
        public int voices;
        public long wordsMine;
        public long wordsTheirs;

        public Result() {
            this.byHour = new int[24];
            this.byWeekday = new int[7];
            this.byMonth = new HashMap();
            this.bestDay = -1;
            this.replyMedianMine = -1;
            this.replyMedianTheirs = -1;
            this.replyAvgMine = -1;
            this.replyAvgTheirs = -1;
            this.topWords = new ArrayList();
            this.topPhrases = new ArrayList();
            this.topEmoji = new ArrayList();
            this.emojiSplit = new HashMap();
            this.topStickers = new ArrayList();
        }

        Result snapshot() {
            Result r0 = (Result) clone();     // Catch: CloneNotSupportedException -> L4
            r0.byHour = Arrays.copyOf(this.byHour, 24);     // Catch: CloneNotSupportedException -> L4
            r0.byWeekday = Arrays.copyOf(this.byWeekday, 7);     // Catch: CloneNotSupportedException -> L4
            r0.byMonth = new HashMap(this.byMonth);     // Catch: CloneNotSupportedException -> L4
            r0.topWords = new ArrayList(this.topWords);     // Catch: CloneNotSupportedException -> L4
            r0.topPhrases = new ArrayList(this.topPhrases);     // Catch: CloneNotSupportedException -> L4
            r0.topEmoji = new ArrayList(this.topEmoji);     // Catch: CloneNotSupportedException -> L4
            r0.emojiSplit = new HashMap(this.emojiSplit);     // Catch: CloneNotSupportedException -> L4
            r0.topStickers = new ArrayList(this.topStickers);     // Catch: CloneNotSupportedException -> L4
            return r0;
        L4:
            e = move-exception;
            throw new RuntimeException(e);
        }
    }

    public static class StickerCount {
        public int count;
        public TLRPC.Document document;
        public String emoji;

        public StickerCount() {
        }
    }

    public static /* synthetic */ void $r8$lambda$3JCaX5OPGOQjWiBSeL2emVUptnU(IosgramDialogStats r0, Callback r1, Result r2) {
        r0.lambda$runServer$3(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$7832s3tTjka0nKgwGsmEP-cnGm8, reason: not valid java name */
    public static /* synthetic */ void m3735$r8$lambda$7832s3tTjka0nKgwGsmEPcnGm8(IosgramDialogStats r0, MessagesStorage r1, int r2, ArrayList r3, CountDownLatch r4) {
        r0.lambda$readLocal$5(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$8a4vg73Y9CMiXSvVKizm7ub8GDQ(IosgramDialogStats r0, Callback r1, int r2) {
        r0.lambda$readArchive$0(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$aLwHFGd8n01tU251E58Rm6JiOXM(IosgramDialogStats r0, Callback r1) {
        r0.lambda$runServer$4(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$fJdiG-pEnfZM-sjgMDN3SYn-uxw, reason: not valid java name */
    public static /* synthetic */ void m3736$r8$lambda$fJdiGpEnfZMsjgMDN3SYnuxw(IosgramDialogStats r0, Callback r1) {
        r0.lambda$runLocal$2(r1);
    }

    public static /* synthetic */ void $r8$lambda$iUsCV59HRbrn_xZC3mEIySlhemM(IosgramDialogStats r0, Callback r1, Result r2) {
        r0.lambda$runLocal$1(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$qVBE5crbdbQSEKabnXiSuLLIyUs(IosgramDialogStats r0, Callback r1, int r2) {
        r0.lambda$readLocal$6(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$vaZlDRJyf5rN0L5RW4rnRPRUuzE(IosgramDialogStats r0, Callback r1, int r2) {
        r0.lambda$readServer$8(r1, r2);
    }

    private static synchronized DispatchQueue queue() {
        monitor-enter(IosgramDialogStats.class);
        DispatchQueue r1 = queue;     // Catch: Throwable -> L11
        if (r1 != null) goto L7;
        r1 = new DispatchQueue("iosgramDialogStats");     // Catch: Throwable -> L11
        queue = r1;     // Catch: Throwable -> L11
    L7:
        monitor-exit(IosgramDialogStats.class);
        return r1;
    L11:
        th = move-exception;
        throw th;
    }

    public IosgramDialogStats(int r2, long r3) {
        this.seen = new BitSet();
        this.timeline = new long[1024];
        this.r = new Result();
        this.words = new HashMap();
        this.phrases = new HashMap();
        this.emoji = new HashMap();
        this.stickers = new LongSparseArray();
        this.archiveMinId = Integer.MAX_VALUE;
        this.archivedIds = new BitSet();
        this.account = r2;
        this.dialogId = r3;
        this.selfId = UserConfig.getInstance(r2).getClientUserId();
        this.negations = new HashSet(IosgramStatsWords.negations());
        this.excluded = new HashSet(IosgramStatsWords.excluded());
    }

    public static Result compute(int r1, long r2, List<TLRPC.Message> r4) {
        IosgramDialogStats r0 = new IosgramDialogStats(r1, r2);
        Iterator<TLRPC.Message> r3 = r4.iterator();
    L4:
        if (r3.hasNext() == false) goto L11;
        r0.add(r3.next());     // Catch: Throwable -> L8
    L8:
        th = move-exception;
        FileLog.e(th);
        goto L4
    L11:
        return r0.finish(true);
    }

    public void cancel() {
        this.cancelled = true;
    }

    public void stopServer() {
        this.stopServer = true;
    }

    public boolean isCancelled() {
        return this.cancelled;
    }

    public static boolean keepHistory() {
        return IosgramConfig.prefs().getBoolean("stats_keep_history", true);
    }

    public static void setKeepHistory(boolean r2) {
        IosgramConfig.prefs().edit().putBoolean("stats_keep_history", r2).apply();
    }

    public static File archiveDir() {
        File r0 = new File(ApplicationLoader.getFilesDirFixed(), "iosgram_stats");
        r0.mkdirs();
        return r0;
    }

    private static File archiveFile(int r3, long r4) {
        return new File(archiveDir(), r3 + "_" + r4 + ".bin");
    }

    private static String completeKey(int r2, long r3) {
        return "stats_done_" + r2 + "_" + r3;
    }

    public static long archiveSize(int r0, long r1) {
        File r2 = archiveFile(r0, r1);
        if (r2.exists() == true) goto L5;
        return 0;
    L5:
        return r2.length();
    }

    public static void deleteArchive(int r1, long r2) {
        archiveFile(r1, r2).delete();
        IosgramConfig.prefs().edit().remove(completeKey(r1, r2)).apply();
    }

    public static long[] archivesTotal() {
        File[] r0 = archiveDir().listFiles();
        long r2 = 0;
        if (r0 == null) goto L10;
        int r4 = r0.length;
        int r7 = 0;
        long r5 = 0;
    L5:
        if (r7 >= r4) goto L12;
        File r8 = r0[r7];
        if (r8.getName().endsWith(".bin") == false) goto L9;
        r2 = r2 + 1;
        r5 = r5 + r8.length();
    L9:
        r7 = r7 + 1;
    L12:
        return new long[]{r2, r5};
    L10:
        r5 = 0;
        goto L12
    }

    public static void deleteAllArchives() {
        File[] r0 = archiveDir().listFiles();
        if (r0 == null) goto L7;
        int r1 = r0.length;
        int r2 = 0;
    L5:
        if (r2 >= r1) goto L7;
        r0[r2].delete();
        r2 = r2 + 1;
    L7:
        SharedPreferences.Editor r3 = IosgramConfig.prefs().edit();
        Iterator<String> r4 = IosgramConfig.prefs().getAll().keySet().iterator();
    L9:
        if (r4.hasNext() == false) goto L13;
        String r5 = r4.next();
        if (r5.startsWith("stats_done_") == false) goto L9;
        r3.remove(r5);
        goto L9
    L13:
        r3.apply();
    }

    private void readArchive(final Callback r7) {
        File r0 = archiveFile(this.account, this.dialogId);
        if (r0.exists() == false) goto L55;
        this.archiveComplete = IosgramConfig.prefs().getBoolean(completeKey(this.account, this.dialogId), false);
        DataInputStream r1 = new DataInputStream(new BufferedInputStream(new FileInputStream(r0), 65536));     // Catch: Throwable -> L32
        int r2 = 0;
    L41:
        if (this.cancelled == true) goto L24;
        int r3 = r1.readInt();     // Catch: EOFException -> L35 Throwable -> L26
        if (r3 <= 0) goto L24;
        if (r3 > 4194304) goto L24;
        byte[] r4 = new byte[r3];     // Catch: Throwable -> L26
        r1.readFully(r4);     // Catch: Throwable -> L26
        SerializedData r5 = new SerializedData(r4);     // Catch: Throwable -> L26
        TLRPC.Message r6 = TLRPC.Message.TLdeserialize(r5, r5.readInt32(false), false);     // Catch: Throwable -> L26
        r5.cleanup();     // Catch: Throwable -> L26
        if (r6 == null) goto L41;
        if (r6.id <= 0) goto L20;
        if (this.archivedIds.get(r6.id) == true) goto L41;
        this.archivedIds.set(r6.id);     // Catch: Throwable -> L26
    L20:
        this.archiveMinId = Math.min(this.archiveMinId, r6.id);     // Catch: Throwable -> L26
        this.archiveMaxId = Math.max(this.archiveMaxId, r6.id);     // Catch: Throwable -> L26
        this.archiveCount++;     // Catch: Throwable -> L26
        add(r6);     // Catch: Throwable -> L26
        r2 = r2 + 1;     // Catch: Throwable -> L26
        if ((r2 % 2000) != 0) goto L41;
        final int r8 = this.processed;     // Catch: Throwable -> L26
        AndroidUtilities.runOnUIThread(new IosgramDialogStats$$ExternalSyntheticLambda10(this, r7, r8));     // Catch: Throwable -> L26
    L24:
        r1.close();     // Catch: Throwable -> L32
        return;
    L26:
        th = move-exception;
        r1.close();     // Catch: Throwable -> L29
    L31:
        throw th;     // Catch: Throwable -> L32
    L29:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L32
    L32:
        th = move-exception;
        FileLog.e(th);
        return;
    }

    private /* synthetic */ void lambda$readArchive$0(Callback r1, int r2) {
        if (this.cancelled == true) goto L6;
        r1.onProgress(r2, false);
        return;
    }

    private void appendArchive(ArrayList<TLRPC.Message> r7) {
        if (r7.isEmpty() == false) goto L5;
        return;
    L5:
        if (keepHistory() == false) goto L40;
        DataOutputStream r0 = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(archiveFile(this.account, this.dialogId), true), 65536));     // Catch: Throwable -> L24
        Iterator<TLRPC.Message> r8 = r7.iterator();     // Catch: Throwable -> L18
    L9:
        if (r8.hasNext() == false) goto L16;
        TLRPC.Message r1 = r8.next();     // Catch: Throwable -> L18
        if (r1.id <= 0) goto L9;
        if (this.archivedIds.get(r1.id) == true) goto L9;
        this.archivedIds.set(r1.id);     // Catch: Throwable -> L18
        SerializedData r2 = new SerializedData(r1.getObjectSize());     // Catch: Throwable -> L18
        r1.serializeToStream(r2);     // Catch: Throwable -> L18
        byte[] r3 = r2.toByteArray();     // Catch: Throwable -> L18
        r2.cleanup();     // Catch: Throwable -> L18
        r0.writeInt(r3.length);     // Catch: Throwable -> L18
        r0.write(r3);     // Catch: Throwable -> L18
        this.archiveMinId = Math.min(this.archiveMinId, r1.id);     // Catch: Throwable -> L18
        this.archiveMaxId = Math.max(this.archiveMaxId, r1.id);     // Catch: Throwable -> L18
        this.archiveCount++;     // Catch: Throwable -> L18
    L16:
        r0.close();     // Catch: Throwable -> L24
        return;
    L18:
        th = move-exception;
        r0.close();     // Catch: Throwable -> L21
    L23:
        throw th;     // Catch: Throwable -> L24
    L21:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L24
    L24:
        th = move-exception;
        FileLog.e(th);
        return;
    }

    public void runLocal(final Callback r3) {
        queue().postRunnable(new IosgramDialogStats$$ExternalSyntheticLambda6(this, r3));
    }

    private /* synthetic */ void lambda$runLocal$2(final Callback r3) {
        readLocal(r3);     // Catch: Throwable -> L4
    L7:
        if (this.cancelled == false) goto L9;
        return;
    L9:
        final Result r0 = finish(false);
        AndroidUtilities.runOnUIThread(new IosgramDialogStats$$ExternalSyntheticLambda7(this, r3, r0));
        return;
    L4:
        th = move-exception;
        FileLog.e(th);
        goto L7
    }

    private /* synthetic */ void lambda$runLocal$1(Callback r1, Result r2) {
        if (this.cancelled == true) goto L6;
        r1.onResult(r2);
        return;
    }

    public void runServer(final Callback r3) {
        this.stopServer = false;
        Thread r0 = new Thread(new IosgramDialogStats$$ExternalSyntheticLambda8(this, r3), "iosgramStatsServer");
        r0.setPriority(2);
        r0.start();
    }

    private /* synthetic */ void lambda$runServer$4(final Callback r3) {
        readServer(r3);     // Catch: Throwable -> L4
    L7:
        if (this.cancelled == false) goto L9;
        return;
    L9:
        final Result r0 = finish(true);
        AndroidUtilities.runOnUIThread(new IosgramDialogStats$$ExternalSyntheticLambda4(this, r3, r0));
        return;
    L4:
        th = move-exception;
        FileLog.e(th);
        goto L7
    }

    private /* synthetic */ void lambda$runServer$3(Callback r1, Result r2) {
        if (this.cancelled == true) goto L6;
        r1.onResult(r2);
        return;
    }

    private void readLocal(final Callback r8) throws Exception {
        readArchive(r8);
        final MessagesStorage r3 = MessagesStorage.getInstance(this.account);
        final int r4 = Integer.MIN_VALUE;
    L4:
        if (this.cancelled == true) goto L14;
        final ArrayList r5 = new ArrayList();
        final CountDownLatch r6 = new CountDownLatch(1);
        final IosgramDialogStats r2 = this;
        r3.getStorageQueue().postRunnable(new IosgramDialogStats$$ExternalSyntheticLambda12(r2, r3, r4, r5, r6));
        r6.await(20, TimeUnit.SECONDS);
        if (r5.isEmpty() == true) goto L19;
        Iterator r7 = r5.iterator();
    L9:
        if (r7.hasNext() == false) goto L11;
        TLRPC.Message r0 = (TLRPC.Message) r7.next();
        r4 = Math.max(r4, r0.id);
        r2.add(r0);
        goto L9
    L11:
        final int r9 = r2.processed;
        AndroidUtilities.runOnUIThread(new IosgramDialogStats$$ExternalSyntheticLambda1(r2, r8, r9));
        if (r5.size() < 1500) goto L20;
        IosgramDialogStats this = r2;
        goto L4
    L20:
        return;
    L19:
        return;
    }

    private /* synthetic */ void lambda$readLocal$5(MessagesStorage r7, int r8, ArrayList r9, CountDownLatch r10) {
        SQLiteCursor r0 = null;
        r0 = r7.getDatabase().queryFinalized(String.format(Locale.US, "SELECT mid, data FROM messages_v2 WHERE uid = %d AND mid > %d ORDER BY mid ASC LIMIT 1500", new Object[]{Long.valueOf(this.dialogId), Integer.valueOf(r8)}), new Object[0]);     // Catch: Throwable -> L15
    L4:
        if (r0.next() == false) goto L13;
        NativeByteBuffer r11 = r0.byteBufferValue(1);     // Catch: Throwable -> L15
        if (r11 == null) goto L4;
        TLRPC.Message r12 = TLRPC.Message.TLdeserialize(r11, r11.readInt32(false), false);     // Catch: Throwable -> L15
        if (r12 == null) goto L11;
        r12.readAttachPath(r11, this.selfId);     // Catch: Throwable -> L15
        r9.add(r12);     // Catch: Throwable -> L15
    L11:
        r11.reuse();     // Catch: Throwable -> L15
        goto L4
    L13:
        if (r0 != null) goto L18;
    L19:
        r10.countDown();
        return;
    L18:
        r0.dispose();
    L15:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L21
        if (r0 == null) goto L19;
    L21:
        th = move-exception;
        if (r0 == null) goto L24;
        r0.dispose();
    L24:
        r10.countDown();
        throw th;
    }

    private /* synthetic */ void lambda$readLocal$6(Callback r1, int r2) {
        if (this.cancelled == true) goto L6;
        r1.onProgress(r2, false);
        return;
    }

    private void readServer(final Callback r17) throws Exception {
        TLRPC.InputPeer r1 = MessagesController.getInstance(this.account).getInputPeer(this.dialogId);
        if (r1 != null) goto L5;
        return;
    L5:
        if (this.archiveCount <= 0) goto L7;
        boolean r2 = true;
    L8:
        int r5 = 0;
        int r6 = 0;
        boolean r7 = false;
    L10:
        if (this.cancelled == true) goto L72;
        if (this.stopServer == true) goto L72;
        r5 = r5 + 1;
        if (r5 >= 100000) goto L72;
        TLRPC.TL_messages_getHistory r8 = new TLRPC.TL_messages_getHistory();
        r8.peer = r1;
        r8.offset_id = r6;
        r8.limit = 100;
        final AtomicReference r9 = new AtomicReference();
        final CountDownLatch r10 = new CountDownLatch(1);
        ConnectionsManager.getInstance(this.account).sendRequest(r8, new IosgramDialogStats$$ExternalSyntheticLambda2(r9, r10));
        r10.await(25, TimeUnit.SECONDS);
        Object r11 = r9.get();
        if ((r11 instanceof TLRPC$TL_error) == true) goto L17;
        if ((r11 instanceof TLRPC.messages_Messages) == false) goto L72;
        TLRPC.messages_Messages r12 = (TLRPC.messages_Messages) r11;
        if (r12.messages == null) goto L63;
        if (r12.messages.isEmpty() == true) goto L63;
        ArrayList<TLRPC.Message> r13 = new ArrayList();
        Iterator r14 = r12.messages.iterator();
        boolean r15 = false;
        int r16 = Integer.MAX_VALUE;
    L34:
        if (r14.hasNext() == false) goto L52;
        TLRPC.Message r18 = (TLRPC.Message) r14.next();
        r16 = Math.min(r16, r18.id);
        if (r2 == false) goto L41;
        if (r18.id > this.archiveMaxId) goto L41;
        r15 = true;
    L41:
        if (r18.id <= 0) goto L46;
        if (this.seen.get(r18.id) == true) goto L46;
        add(r18);
    L46:
        if (r18.id <= 0) goto L34;
        if (this.archivedIds.get(r18.id) == true) goto L34;
        if ((r18 instanceof TLRPC.TL_messageEmpty) == true) goto L34;
        r13.add(r18);
        goto L34
    L52:
        appendArchive(r13);
        final int r19 = this.processed;
        AndroidUtilities.runOnUIThread(new IosgramDialogStats$$ExternalSyntheticLambda3(this, r17, r19));
        if (r2 == false) goto L58;
        if (r15 == false) goto L58;
        if (this.archiveComplete == true) goto L72;
        r6 = Math.min(r16, this.archiveMinId);
        Thread.sleep(250);
    L70:
        r2 = false;
    L58:
        if (r16 == Integer.MAX_VALUE) goto L62;
        if (r16 <= 1) goto L62;
        if (r16 == r6) goto L62;
        Thread.sleep(250);
        r6 = r16;
    L62:
        r7 = true;
    L63:
        if (r2 == true) goto L65;
        r7 = true;
    L65:
        if (r2 == false) goto L72;
        if (this.archiveComplete == true) goto L72;
        r6 = this.archiveMinId;
        if (r6 == Integer.MAX_VALUE) goto L72;
    L17:
        String r20 = ((TLRPC$TL_error) r11).text;
        if (r20 == null) goto L72;
        if (r20.startsWith("FLOOD_WAIT_") == false) goto L72;
        int r21 = Integer.parseInt(r20.substring(11));     // Catch: Exception -> L24
    L25:
        Thread.sleep(((long) Math.min(120, r21 + 1)) * 1000);
    L24:
        r21 = 5;
    L72:
        if (r7 == true) goto L74;
        return;
    L74:
        if (this.cancelled == false) goto L76;
        return;
    L76:
        if (this.stopServer == false) goto L78;
        return;
    L78:
        if (keepHistory() == true) goto L80;
        return;
    L80:
        if (this.archiveCount <= 0) goto L121;
        this.archiveComplete = true;
        IosgramConfig.prefs().edit().putBoolean(completeKey(this.account, this.dialogId), true).apply();
        return;
    L121:
        return;
    L7:
        r2 = false;
        goto L8
    }

    static /* synthetic */ void lambda$readServer$7(AtomicReference r0, CountDownLatch r1, TLObject r2, TLRPC$TL_error r3) {
        if (r3 == null) goto L4;
        r2 = r3;
    L4:
        r0.set(r2);
        r1.countDown();
    }

    private /* synthetic */ void lambda$readServer$8(Callback r1, int r2) {
        if (this.cancelled == true) goto L6;
        r1.onProgress(r2, true);
        return;
    }

    static {
        URL = Pattern.compile("(https?://\\S+|www\\.\\S+|t\\.me/\\S+|@\\w+)", 2);
    }

    private void add(TLRPC.Message r10) {
        if (r10 != null) goto L4;
        return;
    L4:
        if ((r10 instanceof TLRPC.TL_messageEmpty) == false) goto L6;
        return;
    L6:
        if (r10.id <= 0) goto L11;
        if (this.seen.get(r10.id) == true) goto L134;
        this.seen.set(r10.id);
        goto L11
    L134:
        return;
    L11:
        if (r10.out == false) goto L13;
    L19:
        boolean r0 = true;
    L21:
        if ((r10 instanceof TLRPC.TL_messageService) == true) goto L23;
        this.processed++;
        this.r.total++;
        Result r3 = this.r;
        if (r0 == false) goto L29;
        r3.mine++;
    L30:
        addTimeline(r10.date, r0);
        TLRPC.MessageMedia r4 = MessageObject.getMedia(r10);
        if ((r4 instanceof TLRPC.TL_messageMediaPhoto) == false) goto L34;
        this.r.photos++;
    L82:
        String r5 = r10.message;
        if (TextUtils.isEmpty(r5) == true) goto L136;
        Result r6 = this.r;
        if (r0 == false) goto L87;
        r6.textMine++;
        this.r.charsMine += (long) r5.length();
    L89:
        if (r10.fwd_from != null) goto L107;
        Iterator r7 = Emoji.parseEmojis(r5).iterator();     // Catch: Throwable -> L113
    L91:
        if (r7.hasNext() == false) goto L107;
        Emoji.EmojiSpanRange r8 = (Emoji.EmojiSpanRange) r7.next();     // Catch: Throwable -> L113
        if (r8.code == null) goto L91;
        String r9 = r8.code.toString();     // Catch: Throwable -> L113
        if (isTextSymbol(r9) == true) goto L91;
        int[] r11 = this.emoji.get(r9);     // Catch: Throwable -> L113
        if (r11 != null) goto L100;
        int[] r12 = new int[3];     // Catch: Throwable -> L113
        this.emoji.put(r9, r12);     // Catch: Throwable -> L113
        r11 = r12;
    L100:
        r11[0] = r11[0] + 1;     // Catch: Throwable -> L113
        if (r0 == false) goto L103;
        char r13 = 1;
    L104:
        r11[r13] = r11[r13] + 1;     // Catch: Throwable -> L113
        goto L91
    L103:
        r13 = 2;
    L107:
        if (r10.fwd_from != null) goto L137;
        int r14 = countWords(r5);
        Result r15 = this.r;
        if (r0 == false) goto L111;
        r15.wordsMine += (long) r14;
        return;
    L111:
        r15.wordsTheirs += (long) r14;
        return;
    L137:
        return;
    L87:
        r6.textTheirs++;
        this.r.charsTheirs += (long) r5.length();
        goto L89
    L136:
        return;
    L34:
        if ((r4 instanceof TLRPC.TL_messageMediaDocument) == false) goto L70;
        TLRPC.Document r16 = MessageObject.getDocument(r10);
        if (MessageObject.isStickerMessage(r10) == false) goto L38;
    L57:
        this.r.stickers++;
        if (r16 == null) goto L82;
        StickerCount r17 = this.stickers.get(r16.id);
        if (r17 != null) goto L68;
        r17 = new StickerCount();
        r17.document = r16;
        Iterator r18 = r16.attributes.iterator();
    L63:
        if (r18.hasNext() == false) goto L67;
        TLRPC.DocumentAttribute r19 = (TLRPC.DocumentAttribute) r18.next();
        if ((r19 instanceof TLRPC.TL_documentAttributeSticker) == false) goto L63;
        r17.emoji = r19.alt;
        goto L63
    L67:
        this.stickers.put(r16.id, r17);
    L68:
        r17.count++;
        goto L82
    L38:
        if (MessageObject.isAnimatedStickerMessage(r10) == true) goto L57;
        if (MessageObject.isVoiceMessage(r10) == false) goto L43;
        this.r.voices++;
        this.r.voiceSeconds += (int) Math.round(MessageObject.getDocumentDuration(r16));
        goto L82
    L43:
        if (MessageObject.isRoundVideoMessage(r10) == false) goto L46;
        this.r.rounds++;
        this.r.roundSeconds += (int) Math.round(MessageObject.getDocumentDuration(r16));
        goto L82
    L46:
        if (MessageObject.isGifMessage(r10) == false) goto L48;
    L56:
        this.r.gifs++;
        goto L82
    L48:
        if (MessageObject.isNewGifMessage(r10) == true) goto L56;
        if (MessageObject.isVideoMessage(r10) == false) goto L52;
        this.r.videos++;
        goto L82
    L52:
        boolean r20 = MessageObject.isMusicMessage(r10);
        Result r21 = this.r;
        if (r20 == false) goto L55;
        r21.music++;
        goto L82
    L55:
        r21.files++;
        goto L82
    L70:
        if ((r4 instanceof TLRPC.TL_messageMediaWebPage) == false) goto L73;
        this.r.links++;
        goto L82
    L73:
        if (r10.entities == null) goto L82;
        Iterator r22 = r10.entities.iterator();
    L76:
        if (r22.hasNext() == false) goto L82;
        TLRPC.MessageEntity r23 = (TLRPC.MessageEntity) r22.next();
        if ((r23 instanceof TLRPC.TL_messageEntityUrl) == true) goto L81;
        if ((r23 instanceof TLRPC.TL_messageEntityTextUrl) == false) goto L76;
    L81:
        this.r.links++;
        goto L82
    L29:
        r3.theirs++;
        goto L30
    L23:
        if ((r10.action instanceof TLRPC.TL_messageActionPhoneCall) == false) goto L135;
        this.r.calls++;
        this.r.callSeconds += Math.max(0, r10.action.duration);
        addTimeline(r10.date, r0);
        return;
    L135:
        return;
    L13:
        if (r10.from_id == null) goto L18;
        long r24 = r10.from_id.user_id;
        long r25 = this.selfId;
        if (r24 != r25) goto L18;
        if (r25 != this.dialogId) goto L19;
    L18:
        r0 = false;
        goto L21
    }

    static boolean isTextSymbol(String r4) {
        if (r4.isEmpty() == false) goto L6;
        return true;
    L6:
        if (r4.indexOf(65039) < 0) goto L8;
    L31:
        return false;
    L8:
        if (r4.indexOf(8419) >= 0) goto L31;
        int r0 = r4.codePointAt(0);
        if (Character.charCount(r0) == r4.length()) goto L13;
        return false;
    L13:
        if (r0 >= 8192) goto L15;
        return true;
    L15:
        if (r0 < 8192) goto L22;
        if (r0 > 11263) goto L22;
        switch(r0) {
            case 8986: goto L20;
            case 8987: goto L20;
            case 9193: goto L20;
            case 9194: goto L20;
            case 9195: goto L20;
            case 9196: goto L20;
            case 9200: goto L20;
            case 9203: goto L20;
            case 9725: goto L20;
            case 9726: goto L20;
            case 9748: goto L20;
            case 9749: goto L20;
            case 9800: goto L20;
            case 9801: goto L20;
            case 9802: goto L20;
            case 9803: goto L20;
            case 9804: goto L20;
            case 9805: goto L20;
            case 9806: goto L20;
            case 9807: goto L20;
            case 9808: goto L20;
            case 9809: goto L20;
            case 9810: goto L20;
            case 9811: goto L20;
            case 9855: goto L20;
            case 9875: goto L20;
            case 9889: goto L20;
            case 9898: goto L20;
            case 9899: goto L20;
            case 9917: goto L20;
            case 9918: goto L20;
            case 9924: goto L20;
            case 9925: goto L20;
            case 9934: goto L20;
            case 9940: goto L20;
            case 9962: goto L20;
            case 9970: goto L20;
            case 9971: goto L20;
            case 9973: goto L20;
            case 9978: goto L20;
            case 9981: goto L20;
            case 9989: goto L20;
            case 9994: goto L20;
            case 9995: goto L20;
            case 10024: goto L20;
            case 10060: goto L20;
            case 10062: goto L20;
            case 10067: goto L20;
            case 10068: goto L20;
            case 10069: goto L20;
            case 10071: goto L20;
            case 10133: goto L20;
            case 10134: goto L20;
            case 10135: goto L20;
            case 10160: goto L20;
            case 10175: goto L20;
            case 11035: goto L20;
            case 11036: goto L20;
            case 11088: goto L20;
            case 11093: goto L20;
            default: goto L19;
        };
    L19:
        return true;
    L20:
        return false;
    L22:
        if (r0 != 12336) goto L24;
    L30:
        return true;
    L24:
        if (r0 == 12349) goto L30;
        if (r0 == 12951) goto L30;
        if (r0 == 12953) goto L30;
        return false;
    }

    private void addTimeline(int r5, boolean r6) {
        if (r5 > 0) goto L4;
        return;
    L4:
        int r0 = this.timelineSize;
        long[] r1 = this.timeline;
        if (r0 != r1.length) goto L7;
        r1 = Arrays.copyOf(r1, r1.length << 1);
        this.timeline = r1;
    L7:
        int r2 = this.timelineSize;
        this.timelineSize = r2 + 1;
        r1[r2] = (((long) r5) << 1) | (r6 ? 1 : 0);
    }

    private int countWords(String r13) {
        String r14 = URL.matcher(r13).replaceAll(" ").toLowerCase(Locale.ROOT).replace(1105, 1077);
        ArrayList r1 = new ArrayList();
        StringBuilder r2 = new StringBuilder();
        int r3 = r14.length();
        int r4 = 0;
        int r5 = 0;
    L4:
        if (r5 > r3) goto L58;
        if (r5 >= r3) goto L7;
        char r7 = r14.charAt(r5);
    L9:
        if (Character.isLetter(r7) == true) goto L54;
        if (r7 == '\'') goto L54;
        if (r7 == 8217) goto L54;
        if (r7 != '-') goto L17;
        if (r2.length() > 0) goto L54;
    L17:
        if (Character.isDigit(r7) == false) goto L25;
        r2.setLength(0);
        r1.add("");
    L19:
        int r8 = r5 + 1;
        if (r8 >= r3) goto L57;
        if (Character.isLetterOrDigit(r14.charAt(r8)) == false) goto L57;
        r5 = r8;
    L57:
        r5 = r5 + 1;
        goto L4
    L25:
        if (r2.length() <= 0) goto L40;
        String r9 = r2.toString();
    L28:
        if (r9.endsWith("-") == true) goto L38;
        if (r9.endsWith("'") == true) goto L38;
    L32:
        if (r9.startsWith("'") == false) goto L35;
        r9 = r9.substring(1);
        goto L32
    L35:
        if (r9.isEmpty() == true) goto L37;
        r1.add(r9);
    L37:
        r2.setLength(0);
    L38:
        r9 = r9.substring(0, r9.length() - 1);
    L40:
        if (r7 != '.') goto L42;
    L53:
        r1.add("");
        goto L57
    L42:
        if (r7 == '!') goto L53;
        if (r7 == '?') goto L53;
        if (r7 == ',') goto L53;
        if (r7 == ';') goto L53;
        if (r7 == ':') goto L53;
        if (r7 != '\n') goto L57;
    L54:
        if (r7 != 8217) goto L56;
        r7 = '\'';
    L56:
        r2.append(r7);
        goto L57
    L7:
        r7 = ' ';
        goto L9
    L58:
        ArrayList<String> r15 = new ArrayList();
        int r6 = 0;
    L60:
        if (r4 >= r1.size()) goto L84;
        String r10 = (String) r1.get(r4);
        if (r10.isEmpty() == false) goto L64;
        flushChain(r15);
    L83:
        r4 = r4 + 1;
        goto L60
    L64:
        int r11 = r6 + 1;
        if (this.negations.contains(r10) == false) goto L72;
        int r12 = r4 + 1;
        if (r12 >= r1.size()) goto L72;
        if (((String) r1.get(r12)).isEmpty() == true) goto L72;
        r10 = r10 + " " + ((String) r1.get(r12));
        r11 = r6 + 2;
        r4 = r12;
    L78:
        if (this.excluded.contains(r10) == false) goto L80;
        flushChain(r15);
    L82:
        r6 = r11;
        goto L83
    L80:
        inc(this.words, r10);
        r15.add(r10);
    L72:
        if (IosgramStatsWords.isStopWord(r10) == false) goto L74;
    L81:
        flushChain(r15);
        goto L82
    L74:
        if (this.excluded.contains(r10) == true) goto L81;
        if (r10.length() < 3) goto L81;
    L84:
        flushChain(r15);
        if (this.words.size() <= 400000) goto L88;
        prune(this.words);
    L88:
        if (this.phrases.size() <= 400000) goto L90;
        prune(this.phrases);
    L90:
        return r6;
    }

    private void flushChain(ArrayList<String> r8) {
        int r0 = r8.size();
        int r1 = 0;
    L3:
        int r2 = r1 + 1;
        if (r2 >= r0) goto L9;
        inc(this.phrases, r8.get(r1) + " " + r8.get(r2));
        int r3 = r1 + 2;
        if (r3 >= r0) goto L8;
        inc(this.phrases, r8.get(r1) + " " + r8.get(r2) + " " + r8.get(r3));
    L8:
        r1 = r2;
        goto L3
    L9:
        r8.clear();
    }

    private static void inc(HashMap<String, int[]> r2, String r3) {
        int[] r0 = r2.get(r3);
        if (r0 != null) goto L5;
        r0 = new int[1];
        r2.put(r3, r0);
    L5:
        r0[0] = r0[0] + 1;
    }

    static /* synthetic */ boolean lambda$prune$9(int[] r2) {
        if (r2[0] > 1) goto L5;
        return true;
    L5:
        return false;
    }

    private static void prune(HashMap<String, int[]> r1) {
        Collection.-EL.removeIf(r1.values(), new IosgramDialogStats$$ExternalSyntheticLambda9());
    }

    private static ArrayList<Map.Entry<String, Integer>> top(HashMap<String, int[]> r5, int r6, int r7) {
        ArrayList<Map.Entry<String, Integer>> r0 = new ArrayList();
        Iterator<Map.Entry<String, int[]>> r8 = r5.entrySet().iterator();
    L4:
        if (r8.hasNext() == false) goto L8;
        Map.Entry<String, int[]> r1 = r8.next();
        if (r1.getValue()[0] < r7) goto L4;
        r0.add(new AbstractMap.SimpleEntry(r1.getKey(), Integer.valueOf(r1.getValue()[0])));
        goto L4
    L8:
        Collections.sort(r0, new IosgramDialogStats$$ExternalSyntheticLambda5());
        if (r0.size() > r6) goto L11;
        return r0;
    L11:
        return new ArrayList(r0.subList(0, r6));
    }

    static /* synthetic */ int lambda$top$10(Map.Entry r0, Map.Entry r1) {
        return Integer.compare(((Integer) r1.getValue()).intValue(), ((Integer) r0.getValue()).intValue());
    }

    private Result finish(boolean r25) {
        Result r1 = this.r.snapshot();
        r1.fromServer = r25;
        r1.archived = this.archiveCount;
        r1.archiveComplete = this.archiveComplete;
        long[] r2 = Arrays.copyOf(this.timeline, this.timelineSize);
        Arrays.sort(r2);
        TimeZone r3 = TimeZone.getDefault();
        Calendar r4 = Calendar.getInstance(DesugarTimeZone.getTimeZone("UTC"));
        SparseIntArray r5 = new SparseIntArray(512);
        SparseIntArray r6 = new SparseIntArray(64);
        ArrayList r7 = new ArrayList();
        ArrayList r8 = new ArrayList();
        r1.startsTheirs = 0;
        r1.startsMine = 0;
        int r10 = r2.length;
        int r11 = 0;
        boolean r12 = false;
        int r13 = 0;
        boolean r14 = false;
    L4:
        if (r11 >= r10) goto L24;
        long r18 = r2[r11];
        int r20 = r10;
        int r9 = (int) (r18 >> 1);
        if ((r18 & 1) != 1) goto L8;
        boolean r15 = true;
    L9:
        ArrayList r19 = r7;
        ArrayList r110 = r8;
        int r16 = (r3.getOffset(((long) r9) * 1000) / 1000) + r9;
        int r17 = JniPtrImplBase$.ExternalSyntheticBackport0.m$1(r16, 86400);
        int r21 = ReplyMessageLine$.ExternalSyntheticBackport0.m(r16, 86400) / 3600;
        int[] r111 = r1.byHour;
        r111[r21] = r111[r21] + 1;
        int[] r22 = r1.byWeekday;
        int r23 = ReplyMessageLine$.ExternalSyntheticBackport0.m(r17 + 3, 7);
        r22[r23] = r22[r23] + 1;
        r5.put(r17, r5.get(r17, 0) + 1);
        if (r12 == false) goto L20;
        int r24 = r9 - r13;
        if (r24 > 21600) goto L20;
        if (r15 == r14) goto L23;
        if (r24 > 43200) goto L23;
        if (r15 == false) goto L18;
        ArrayList r26 = r19;
    L19:
        r26.add(Integer.valueOf(Math.max(0, r24)));
        goto L23
    L18:
        r26 = r110;
    L23:
        r11 = r11 + 1;
        r13 = r9;
        r14 = r15;
        r7 = r19;
        r8 = r110;
        r10 = r20;
        r12 = true;
    L20:
        if (r15 == false) goto L22;
        r1.startsMine++;
        goto L23
    L22:
        r1.startsTheirs++;
        goto L23
    L8:
        r15 = false;
        goto L9
    L24:
        ArrayList r112 = r7;
        ArrayList r113 = r8;
        int r27 = 1;
        if (r2.length <= 0) goto L27;
        int r28 = (int) (r2[0] >> 1);
    L28:
        r1.firstDate = r28;
        if (r2.length <= 0) goto L31;
        int r29 = (int) (r2[r2.length - 1] >> 1);
    L32:
        r1.lastDate = r29;
        int r30 = r5.size();
        r1.activeDays = r30;
        r1.longestStreak = 0;
        r1.bestDay = -1;
        r1.bestDayCount = 0;
        int r31 = Integer.MIN_VALUE;
        int r32 = 0;
        int r33 = 0;
    L34:
        if (r33 >= r30) goto L46;
        int r114 = r5.keyAt(r33);
        if (r114 != (r31 + 1)) goto L38;
        r32 = r32 + 1;
    L40:
        if (r32 <= r1.longestStreak) goto L42;
        r1.longestStreak = r32;
        r1.longestStreakEndDay = r114;
    L42:
        int r34 = r5.valueAt(r33);
        if (r34 <= r1.bestDayCount) goto L45;
        r1.bestDayCount = r34;
        r1.bestDay = r114;
    L45:
        r4.setTimeInMillis(((long) r114) * 86400000);
        int r115 = (r4.get(r27) * 12) + r4.get(2);
        r6.put(r115, r6.get(r115, 0) + r34);
        r33 = r33 + 1;
        r31 = r114;
        r27 = 1;
        goto L34
    L38:
        r32 = r27;
        goto L40
    L46:
        int r35 = 0;
    L48:
        if (r35 >= r6.size()) goto L50;
        r1.byMonth.put(Integer.valueOf(r6.keyAt(r35)), Integer.valueOf(r6.valueAt(r35)));
        r35 = r35 + 1;
        goto L48
    L50:
        long r36 = System.currentTimeMillis() / 1000;
        int r37 = JniPtrImplBase$.ExternalSyntheticBackport0.m$1((int) (r36 + ((long) (r3.getOffset(r36 * 1000) / 1000))), 86400);
        r1.currentStreak = 0;
        if (r30 > 0) goto L53;
    L60:
        r1.replyMedianMine = median(r112);
        r1.replyMedianTheirs = median(r113);
        r1.replyAvgMine = average(r112);
        r1.replyAvgTheirs = average(r113);
        r1.topWords.addAll(top(this.words, 15, 2));
        ArrayList<Map.Entry<String, Integer>> r38 = top(this.phrases, 40, 3);
        int r39 = 0;
    L62:
        if (r39 >= r38.size()) goto L79;
        if (r1.topPhrases.size() >= 10) goto L79;
        Map.Entry<String, Integer> r40 = r38.get(r39);
        Iterator<Map.Entry<String, Integer>> r41 = r38.iterator();
    L67:
        if (r41.hasNext() == false) goto L77;
        Map.Entry<String, Integer> r42 = r41.next();
        if (r42 == r40) goto L67;
        if (r42.getKey().length() <= r40.getKey().length()) goto L67;
        if (r42.getKey().contains(r40.getKey()) == false) goto L67;
        if (r42.getValue().intValue() < (r40.getValue().intValue() * 0.8f)) goto L67;
    L78:
        r39 = r39 + 1;
        goto L62
    L77:
        r1.topPhrases.add(r40);
    L79:
        ArrayList<Map.Entry<String, Integer>> r43 = r1.topEmoji;
        HashMap<String, int[]> r44 = this.emoji;
        if (this.r.total <= 3000) goto L82;
        int r45 = 3;
    L83:
        r43.addAll(top(r44, 12, r45));
        Iterator<Map.Entry<String, Integer>> r46 = r1.topEmoji.iterator();
    L85:
        if (r46.hasNext() == false) goto L91;
        Map.Entry<String, Integer> r47 = r46.next();
        int[] r48 = this.emoji.get(r47.getKey());
        if (r48 == null) goto L85;
        if (r48.length < 3) goto L85;
        r1.emojiSplit.put(r47.getKey(), new int[]{r48[1], r48[2]});
        goto L85
    L91:
        ArrayList r49 = new ArrayList(this.stickers.size());
        int r50 = 0;
    L93:
        if (r50 >= this.stickers.size()) goto L95;
        r49.add(this.stickers.valueAt(r50));
        r50 = r50 + 1;
        goto L93
    L95:
        Collections.sort(r49, new IosgramDialogStats$$ExternalSyntheticLambda11());
        int r51 = 0;
    L97:
        if (r51 >= Math.min(8, r49.size())) goto L99;
        r1.topStickers.add((StickerCount) r49.get(r51));
        r51 = r51 + 1;
        goto L97
    L99:
        return r1;
    L82:
        r45 = 2;
        goto L83
    L53:
        if (r5.keyAt(r30 - 1) < (r37 - 1)) goto L60;
        int r52 = r30 - 2;
        int r116 = 1;
    L55:
        if (r52 < 0) goto L59;
        if (r5.keyAt(r52) != (r5.keyAt(r52 + 1) - 1)) goto L59;
        r116 = r116 + 1;
        r52 = r52 - 1;
    L59:
        r1.currentStreak = r116;
        goto L60
    L31:
        r29 = 0;
        goto L32
    L27:
        r28 = 0;
        goto L28
    }

    static /* synthetic */ int lambda$finish$11(StickerCount r0, StickerCount r1) {
        return Integer.compare(r1.count, r0.count);
    }

    private static int median(ArrayList<Integer> r3) {
        if (r3.isEmpty() == false) goto L6;
        return -1;
    L6:
        Collections.sort(r3);
        int r0 = r3.size();
        int r1 = r0 % 2;
        int r2 = r0 / 2;
        if (r1 != 1) goto L11;
        return r3.get(r2).intValue();
    L11:
        return (r3.get(r2 - 1).intValue() + r3.get(r2).intValue()) / 2;
    }

    private static int average(ArrayList<Integer> r5) {
        if (r5.isEmpty() == false) goto L6;
        return -1;
    L6:
        Iterator<Integer> r0 = r5.iterator();
        long r1 = 0;
    L8:
        if (r0.hasNext() == false) goto L11;
        r1 = r1 + ((long) r0.next().intValue());
        goto L8
    L11:
        return (int) (r1 / ((long) r5.size()));
    }
}
