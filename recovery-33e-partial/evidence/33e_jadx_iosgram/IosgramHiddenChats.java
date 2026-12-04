package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Base64;
import j$.util.DesugarCollections;
import j$.util.concurrent.ConcurrentHashMap;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramHiddenChats {
    private static final int FAST_MASK = 511;
    public static final long IDLE_TIMEOUT_MS = 300000;
    private static final int ITERATIONS = 30000;
    public static final int MIN_PHRASE_LENGTH = 8;
    public static final int RESULT_CREATED = 0;
    public static final int RESULT_ERROR = 2;
    public static final int RESULT_EXISTS = 1;
    private static final int SCHEMA = 1;
    private static final Runnable idleCheck = null;
    private static final IosgramHiddenChats[] instances = null;
    private static volatile long lastInteraction;
    private static final CopyOnWriteArrayList<Listener> listeners = null;
    private static DispatchQueue queue;
    private final int account;
    private volatile boolean activeDecoy;
    private final Set<Long> activeIds;
    private volatile int activeIndex;
    private byte[] activeKey;
    private final ConcurrentHashMap<Long, Boolean> cache;
    private volatile int checkToken;
    private volatile int fastEpoch;
    private final long[] fastIds;
    private final byte[] fastVal;
    private final int[] fastVer;
    private volatile Set<String> hiddenHashes;
    private byte[] idSalt;
    private long loadedForUser;
    private Runnable pendingCheck;
    private JSONArray sets;

    private interface Cancelled {
        boolean get();
    }

    public interface CreateCallback {
        void run(int r1);
    }

    public interface Listener {

        /* JADX INFO: renamed from: org.telegram.ui.iosgram.IosgramHiddenChats$Listener$-CC, reason: invalid class name */
        public final /* synthetic */ class CC {
            public static void $default$onHiddenChatsChanged(Listener _this, int r1) {
            }
        }

        void onHiddenChatsChanged(int r1);

        void onHiddenChatsLocked(int r1);
    }

    private static final class Match {
        int index;
        byte[] key;

        /* synthetic */ Match(IosgramHiddenChatsIA r1) {
            this();
        }

        private Match() {
        }
    }

    /* JADX INFO: renamed from: $r8$lambda$J-PCKzZiWeiz1H84JV3uJUOCYSQ, reason: not valid java name */
    public static /* synthetic */ void m3775$r8$lambda$JPCKzZiWeiz1H84JV3uJUOCYSQ(IosgramHiddenChats r0, int r1, String r2, Runnable r3) {
        r0.lambda$checkSearchQuery$2(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$OEu79Pp0E8ZLwV_RE7VnRNziNng(IosgramHiddenChats r0, int r1, Match r2, Runnable r3) {
        r0.lambda$checkSearchQuery$1(r1, r2, r3);
    }

    /* JADX INFO: renamed from: $r8$lambda$PHnsmeXqd-fRNhrjgkLHIIlhuoM, reason: not valid java name */
    public static /* synthetic */ boolean m3776$r8$lambda$PHnsmeXqdfRNhrjgkLHIIlhuoM(IosgramHiddenChats r0, int r1) {
        return r0.lambda$checkSearchQuery$0(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$cSKe1s8KqhYipCBPjs-R0FQtgAc, reason: not valid java name */
    public static /* synthetic */ void m3777$r8$lambda$cSKe1s8KqhYipCBPjsR0FQtgAc(IosgramHiddenChats r0, Match r1, CreateCallback r2) {
        r0.lambda$createSetInternal$5(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$l6EpY2G_0FS4BQK1fHw-vjT1YbY, reason: not valid java name */
    public static /* synthetic */ void m3778$r8$lambda$l6EpY2G_0FS4BQK1fHwvjT1YbY(IosgramHiddenChats r0, Match r1, CreateCallback r2) {
        r0.lambda$createSetInternal$4(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$lJvZXFhU89mA3RsfqJKkfk-JOQ0, reason: not valid java name */
    public static /* synthetic */ void m3779$r8$lambda$lJvZXFhU89mA3RsfqJKkfkJOQ0(IosgramHiddenChats r0, String r1, CreateCallback r2, boolean r3) {
        r0.lambda$createSetInternal$7(r1, r2, r3);
    }

    /* JADX INFO: renamed from: -$$Nest$smanyOpen, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3780$$Nest$smanyOpen() {
        return anyOpen();
    }

    static {
        instances = new IosgramHiddenChats[5];
        listeners = new CopyOnWriteArrayList();
        lastInteraction = SystemClock.elapsedRealtime();
        idleCheck = new AnonymousClass1();
    }

    public static IosgramHiddenChats getInstance(int r3) {
        if (r3 >= 0) goto L4;
    L5:
        r3 = UserConfig.selectedAccount;
    L6:
        IosgramHiddenChats[] r0 = instances;
        IosgramHiddenChats r1 = r0[r3];
        if (r1 == null) goto L9;
        return r1;
    L9:
        monitor-enter(IosgramHiddenChats.class);
        IosgramHiddenChats r2 = r0[r3];     // Catch: Throwable -> L17
        if (r2 != null) goto L13;
        r2 = new IosgramHiddenChats(r3);     // Catch: Throwable -> L17
        r0[r3] = r2;     // Catch: Throwable -> L17
    L13:
        monitor-exit(IosgramHiddenChats.class);     // Catch: Throwable -> L17
        return r2;
    L17:
        th = move-exception;
        throw th;
    L4:
        if (r3 < instances.length) goto L6;
        goto L5
    }

    private static synchronized DispatchQueue queue() {
        monitor-enter(IosgramHiddenChats.class);
        DispatchQueue r1 = queue;     // Catch: Throwable -> L11
        if (r1 != null) goto L7;
        r1 = new DispatchQueue("iosgramHiddenChats");     // Catch: Throwable -> L11
        queue = r1;     // Catch: Throwable -> L11
    L7:
        monitor-exit(IosgramHiddenChats.class);
        return r1;
    L11:
        th = move-exception;
        throw th;
    }

    public static void addListener(Listener r2) {
        if (r2 == null) goto L7;
        CopyOnWriteArrayList<Listener> r0 = listeners;
        if (r0.contains(r2) == true) goto L8;
        r0.add(r2);
        return;
    L8:
        return;
    }

    public static void removeListener(Listener r1) {
        listeners.remove(r1);
    }

    private IosgramHiddenChats(int r3) {
        this.hiddenHashes = Collections.EMPTY_SET;
        this.cache = new ConcurrentHashMap();
        this.fastIds = new long[512];
        this.fastVal = new byte[512];
        this.fastVer = new int[512];
        this.fastEpoch = 1;
        this.sets = new JSONArray();
        this.activeIndex = -1;
        this.activeIds = DesugarCollections.synchronizedSet(new LinkedHashSet());
        this.account = r3;
    }

    private SharedPreferences prefs(long r3) {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_hidden_u" + r3, 0);
    }

    private boolean ensureLoaded() {
        long r1 = UserConfig.getInstance(this.account).getClientUserId();     // Catch: Throwable -> L42
        if (r1 != 0) goto L8;
        return false;
    L8:
        if (r1 != this.loadedForUser) goto L10;
        return true;
    L10:
        monitor-enter(this);
    L40:
        th = move-exception;
        throw th;
    L12:
        if (r1 != this.loadedForUser) goto L15;
        monitor-exit(this);     // Catch: Throwable -> L40
        return true;
    L15:
        lockInternal(false);     // Catch: Throwable -> L40
        this.cache.clear();     // Catch: Throwable -> L40
        this.fastEpoch++;     // Catch: Throwable -> L40
        SharedPreferences r3 = prefs(r1);     // Catch: Throwable -> L33
        String r5 = r3.getString("idsalt", null);     // Catch: Throwable -> L33
        if (r5 != null) goto L20;
        byte[] r6 = new byte[16];     // Catch: Throwable -> L33
        new SecureRandom().nextBytes(r6);     // Catch: Throwable -> L33
        r5 = b64(r6);     // Catch: Throwable -> L33
        r3.edit().putInt("v", 1).putString("idsalt", r5).apply();     // Catch: Throwable -> L33
    L20:
        this.idSalt = unb64(r5);     // Catch: Throwable -> L33
        Set<String> r7 = r3.getStringSet("ids", null);     // Catch: Throwable -> L33
        if (r7 != null) goto L23;
    L25:
        Set<String> r8 = Collections.EMPTY_SET;     // Catch: Throwable -> L33
    L26:
        this.hiddenHashes = r8;     // Catch: Throwable -> L33
        JSONArray r9 = new JSONArray(r3.getString("sets", "[]"));     // Catch: Throwable -> L29
    L31:
        this.sets = r9;     // Catch: Throwable -> L33
    L35:
        this.loadedForUser = r1;     // Catch: Throwable -> L40
        monitor-exit(this);     // Catch: Throwable -> L40
        return true;
    L29:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L33
        r9 = new JSONArray();     // Catch: Throwable -> L33
        goto L31
    L23:
        if (r7.isEmpty() == true) goto L25;
        r8 = DesugarCollections.unmodifiableSet(new HashSet(r7));     // Catch: Throwable -> L33
    L33:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L40
        this.idSalt = new byte[16];     // Catch: Throwable -> L40
        this.hiddenHashes = Collections.EMPTY_SET;     // Catch: Throwable -> L40
        this.sets = new JSONArray();     // Catch: Throwable -> L40
    L42:
        return false;
    }

    private synchronized void save() {
        monitor-enter(this);
        long r0 = this.loadedForUser;     // Catch: Throwable -> L16
        if (r0 != 0) goto L19;
        monitor-exit(this);
        return;
    L19:
        prefs(r0).edit().putInt("v", 1).putStringSet("ids", new HashSet(this.hiddenHashes)).putString("sets", this.sets.toString()).apply();     // Catch: Throwable -> L10
    L12:
        monitor-exit(this);
        return;
    L10:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L16
    L16:
        th = move-exception;
        throw th;
    }

    public boolean isHidden(long r10) {
        if (r10 != 0) goto L5;
    L27:
        return false;
    L5:
        if (ensureLoaded() == false) goto L27;
        Set<String> r0 = this.hiddenHashes;
        if (r0.isEmpty() == false) goto L9;
        return false;
    L9:
        int r2 = this.fastEpoch;
        int r3 = ((int) ((r10 >>> 32) ^ r10)) & 511;
        int r5 = 1;
        if (this.fastVer[r3] == r2) goto L12;
    L18:
        Boolean r1 = (Boolean) this.cache.get(Long.valueOf(r10));
        if (r1 == null) goto L21;
        boolean r4 = r1.booleanValue();
    L22:
        this.fastIds[r3] = r10;
        byte[] r11 = this.fastVal;
        if (r4 == false) goto L25;
        r5 = 2;
    L25:
        r11[r3] = (byte) r5;
        this.fastVer[r3] = r2;
        return r4;
    L21:
        r4 = r0.contains(hashId(r10));
        this.cache.put(Long.valueOf(r10), Boolean.valueOf(r4));
        goto L22
    L12:
        if (this.fastIds[r3] != r10) goto L18;
        byte r6 = this.fastVal[r3];
        if (r6 == 0) goto L18;
        if (r6 != 2) goto L17;
        return true;
    L17:
        return false;
    }

    public boolean isSilenced(long r2) {
        if (isHidden(r2) == true) goto L5;
        return false;
    L5:
        if (this.activeIndex >= 0) goto L7;
        return true;
    L7:
        if (this.activeIds.contains(Long.valueOf(r2)) == true) goto L13;
        return true;
    L13:
        return false;
    }

    public boolean hasSets() {
        if (ensureLoaded() == true) goto L5;
        return false;
    L5:
        if (this.sets.length() <= 0) goto L10;
        return true;
    L10:
        return false;
    }

    public boolean isOpen() {
        if (this.activeIndex < 0) goto L6;
        return true;
    L6:
        return false;
    }

    public ArrayList<Long> getOpenIds() {
        Set<Long> r0 = this.activeIds;
        monitor-enter(r0);
        ArrayList<Long> r1 = new ArrayList(this.activeIds);     // Catch: Throwable -> L9
        monitor-exit(r0);     // Catch: Throwable -> L9
        return r1;
    L9:
        th = move-exception;
        throw th;
    }

    public static boolean isHidden(int r0, long r1) {
        return getInstance(r0).isHidden(r1);
    L4:
        return false;
    }

    public static boolean isSilenced(int r0, long r1) {
        return getInstance(r0).isSilenced(r1);
    L4:
        return false;
    }

    public static boolean isHiddenObject(int r4, Object r5) {
        if ((r5 instanceof TLRPC.User) == false) goto L7;
        return isHidden(r4, ((TLRPC.User) r5).id);
    L7:
        if ((r5 instanceof TLRPC.Chat) == false) goto L11;
        return isHidden(r4, -((TLRPC.Chat) r5).id);
    L11:
        if ((r5 instanceof TLRPC.EncryptedChat) == false) goto L19;
        TLRPC.EncryptedChat r6 = (TLRPC.EncryptedChat) r5;
        if (isHidden(r4, DialogObject.makeEncryptedDialogId(r6.id)) == false) goto L15;
        return true;
    L15:
        if (isHidden(r4, r6.user_id) == true) goto L20;
        return false;
    L20:
        return true;
    L19:
        return false;
    }

    public static void filterTopPeers(int r3, ArrayList<TLRPC.TL_topPeer> r4) {
        if (r4 != null) goto L4;
        return;
    L4:
        if (r4.isEmpty() == true) goto L30;
        IosgramHiddenChats r5 = getInstance(r3);     // Catch: Throwable -> L19
        if (r5.ensureLoaded() == true) goto L8;
        return;
    L8:
        if (r5.hiddenHashes.isEmpty() == true) goto L32;
        int r0 = r4.size() - 1;     // Catch: Throwable -> L19
    L10:
        if (r0 < 0) goto L33;
        TLRPC.TL_topPeer r1 = r4.get(r0);     // Catch: Throwable -> L19
        if (r1 == null) goto L18;
        if (r1.peer == null) goto L18;
        if (r5.isHidden(DialogObject.getPeerDialogId(r1.peer)) == false) goto L18;
        r4.remove(r0);     // Catch: Throwable -> L19
    L18:
        r0 = r0 - 1;
        goto L10
    L33:
        return;
    L32:
        return;
    L19:
        th = move-exception;
        FileLog.e(th);
        return;
    }

    public static boolean isValidPhrase(String r4) {
        if (r4 != null) goto L5;
        return false;
    L5:
        String r5 = r4.trim();
        if (r5.length() >= 8) goto L8;
        return false;
    L8:
        int r1 = 0;
    L10:
        if (r1 >= r5.length()) goto L17;
        char r2 = r5.charAt(r1);
        if (r2 < ' ') goto L16;
        if (r2 > '~') goto L16;
        r1 = r1 + 1;
    L16:
        return false;
    L17:
        return true;
    }

    public static boolean hasNonLatin(String r4) {
        if (r4 != null) goto L5;
        return false;
    L5:
        int r1 = 0;
    L7:
        if (r1 >= r4.length()) goto L15;
        char r2 = r4.charAt(r1);
        if (r2 < ' ') goto L13;
        if (r2 > '~') goto L19;
        r1 = r1 + 1;
        goto L7
    L19:
        return true;
    L13:
        return true;
    L15:
        return false;
    }

    public void checkSearchQuery(String r3, final Runnable r4) {
        this.checkToken++;
        if (this.pendingCheck == null) goto L5;
        queue().cancelRunnable(this.pendingCheck);
        this.pendingCheck = null;
    L5:
        if (r3 != null) goto L7;
        return;
    L7:
        if (isValidPhrase(r3) == true) goto L9;
        return;
    L9:
        if (hasSets() == false) goto L14;
        final String r5 = r3.trim();
        final int r0 = this.checkToken;
        this.pendingCheck = new IosgramHiddenChats$$ExternalSyntheticLambda2(this, r0, r5, r4);
        queue().postRunnable(this.pendingCheck, 200);
        return;
    }

    private /* synthetic */ void lambda$checkSearchQuery$2(final int r2, String r3, final Runnable r4) {
        if (r2 != this.checkToken) goto L6;
        final Match r5 = findMatch(r3, new IosgramHiddenChats$$ExternalSyntheticLambda0(this, r2));
        if (r5 == null) goto L9;
        AndroidUtilities.runOnUIThread(new IosgramHiddenChats$$ExternalSyntheticLambda1(this, r2, r5, r4));
        return;
    L9:
        return;
    }

    private /* synthetic */ boolean lambda$checkSearchQuery$0(int r1) {
        if (r1 == this.checkToken) goto L6;
        return true;
    L6:
        return false;
    }

    private /* synthetic */ void lambda$checkSearchQuery$1(int r2, Match r3, Runnable r4) {
        if (r2 == this.checkToken) goto L7;
        Arrays.fill(r3.key, (byte) 0);
        return;
    L7:
        if (open(r3) == false) goto L11;
        if (r4 == null) goto L12;
        r4.run();
        return;
    L12:
        return;
    }

    public void cancelSearchCheck() {
        this.checkToken++;
        if (this.pendingCheck == null) goto L6;
        queue().cancelRunnable(this.pendingCheck);
        this.pendingCheck = null;
        return;
    }

    public void createSet(String r2, CreateCallback r3) {
        createSetInternal(r2, false, r3);
    }

    public void createDecoySet(String r2, CreateCallback r3) {
        createSetInternal(r2, true, r3);
    }

    private void createSetInternal(String r3, final boolean r4, final CreateCallback r5) {
        if (r3 != null) goto L4;
        final String r6 = "";
    L6:
        if (isValidPhrase(r6) == true) goto L8;
    L11:
        AndroidUtilities.runOnUIThread(new IosgramHiddenChats$$ExternalSyntheticLambda3(r5));
        return;
    L8:
        if (ensureLoaded() == false) goto L11;
        queue().postRunnable(new IosgramHiddenChats$$ExternalSyntheticLambda4(this, r6, r5, r4));
        return;
    L4:
        r6 = r3.trim();
        goto L6
    }

    static /* synthetic */ void lambda$createSetInternal$3(CreateCallback r1) {
        r1.run(2);
    }

    private /* synthetic */ void lambda$createSetInternal$7(String r8, final CreateCallback r9, boolean r10) {
        IosgramHiddenChatsIA r0 = null;
        final Match r1 = findMatch(r8, null);     // Catch: Throwable -> L17
        if (r1 == null) goto L7;
        AndroidUtilities.runOnUIThread(new IosgramHiddenChats$$ExternalSyntheticLambda7(this, r1, r9));     // Catch: Throwable -> L17
        return;
    L7:
        byte[] r2 = new byte[16];     // Catch: Throwable -> L17
        new SecureRandom().nextBytes(r2);     // Catch: Throwable -> L17
        byte[] r11 = pbkdf2(r8.getBytes(StandardCharsets.UTF_8), r2, 30000, 64);     // Catch: Throwable -> L17
        byte[] r6 = sha256(Arrays.copyOfRange(r11, 0, 32));     // Catch: Throwable -> L17
        byte[] r3 = Arrays.copyOfRange(r11, 32, 64);     // Catch: Throwable -> L17
        Arrays.fill(r11, (byte) 0);     // Catch: Throwable -> L17
        JSONObject r12 = new JSONObject();     // Catch: Throwable -> L17
        r12.put("s", b64(r2));     // Catch: Throwable -> L17
        r12.put("v", b64(r6));     // Catch: Throwable -> L17
        r12.put("i", 30000);     // Catch: Throwable -> L17
        r12.put("t", System.currentTimeMillis() / 1000);     // Catch: Throwable -> L17
        encryptInto(r12, r3, new ArrayList(), r10);     // Catch: Throwable -> L17
        final Match r13 = new Match(r0);     // Catch: Throwable -> L17
        r13.key = r3;     // Catch: Throwable -> L17
        monitor-enter(this);     // Catch: Throwable -> L17
        this.sets.put(r12);     // Catch: Throwable -> L15
        r13.index = this.sets.length() - 1;     // Catch: Throwable -> L15
        monitor-exit(this);     // Catch: Throwable -> L15
        save();     // Catch: Throwable -> L17
        AndroidUtilities.runOnUIThread(new IosgramHiddenChats$$ExternalSyntheticLambda8(this, r13, r9));     // Catch: Throwable -> L17
        return;
    L15:
        th = move-exception;
        throw th;     // Catch: Throwable -> L17
    L17:
        th = move-exception;
        FileLog.e(th);
        AndroidUtilities.runOnUIThread(new IosgramHiddenChats$$ExternalSyntheticLambda9(r9));
    }

    private /* synthetic */ void lambda$createSetInternal$4(Match r1, CreateCallback r2) {
        open(r1);
        r2.run(1);
    }

    private /* synthetic */ void lambda$createSetInternal$5(Match r1, CreateCallback r2) {
        open(r1);
        r2.run(0);
    }

    static /* synthetic */ void lambda$createSetInternal$6(CreateCallback r1) {
        r1.run(2);
    }

    private Match findMatch(String r9, Cancelled r10) {
        IosgramHiddenChatsIA r1 = null;
        if (ensureLoaded() == true) goto L5;
        return null;
    L5:
        monitor-enter(this);
        JSONArray r0 = this.sets;     // Catch: Throwable -> L34
        monitor-exit(this);     // Catch: Throwable -> L34
        byte[] r8 = r9.getBytes(StandardCharsets.UTF_8);
        int r2 = 0;
    L36:
    L25:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L29
    L27:
        Arrays.fill(r8, (byte) 0);
        return null;
    L29:
        th = move-exception;
        Arrays.fill(r8, (byte) 0);
        throw th;
    L10:
        if (r2 >= r0.length()) goto L27;
        if (r10 != null) goto L13;
    L16:
        JSONObject r3 = r0.optJSONObject(r2);     // Catch: Throwable -> L25
        if (r3 == null) goto L24;
        byte[] r4 = unb64(r3.optString("s"));     // Catch: Throwable -> L25
        byte[] r5 = unb64(r3.optString("v"));     // Catch: Throwable -> L25
        byte[] r6 = pbkdf2(r8, r4, Math.max(1000, r3.optInt("i", 30000)), 64);     // Catch: Throwable -> L25
        if (MessageDigest.isEqual(sha256(Arrays.copyOfRange(r6, 0, 32)), r5) == true) goto L20;
        Arrays.fill(r6, (byte) 0);     // Catch: Throwable -> L25
        goto L24
    L20:
        Match r11 = new Match(r1);     // Catch: Throwable -> L25
        r11.index = r2;     // Catch: Throwable -> L25
        r11.key = Arrays.copyOfRange(r6, 32, 64);     // Catch: Throwable -> L25
        Arrays.fill(r6, (byte) 0);     // Catch: Throwable -> L25
        Arrays.fill(r8, (byte) 0);
        return r11;
    L24:
        r2 = r2 + 1;
        goto L36
    L13:
        if (r10.get() == false) goto L16;
        Arrays.fill(r8, (byte) 0);
        return null;
    L34:
        th = move-exception;
        throw th;
    }

    private boolean open(Match r7) {
        monitor-enter(this);     // Catch: Throwable -> L26
        JSONObject r1 = this.sets.optJSONObject(r7.index);     // Catch: Throwable -> L24
        monitor-exit(this);     // Catch: Throwable -> L24
        if (r1 != null) goto L9;
        return false;
    L9:
        boolean[] r3 = new boolean[1];     // Catch: Throwable -> L26
        ArrayList<Long> r2 = decrypt(r1, r7.key, r3);     // Catch: Throwable -> L26
        if (r2 != null) goto L12;
        return false;
    L12:
        lockInternal(false);     // Catch: Throwable -> L26
        this.activeKey = r7.key;     // Catch: Throwable -> L26
        Set<Long> r4 = this.activeIds;     // Catch: Throwable -> L26
        monitor-enter(r4);     // Catch: Throwable -> L26
        this.activeIds.clear();     // Catch: Throwable -> L20
        this.activeIds.addAll(r2);     // Catch: Throwable -> L20
        monitor-exit(r4);     // Catch: Throwable -> L20
        this.activeIndex = r7.index;     // Catch: Throwable -> L26
        this.activeDecoy = r3[0];     // Catch: Throwable -> L26
        touch();     // Catch: Throwable -> L26
        scheduleIdleCheck();     // Catch: Throwable -> L26
        NotificationCenter.getInstance(this.account).postNotificationName(NotificationCenter.updateInterfaces, new Object[]{Integer.valueOf(MessagesController.UPDATE_MASK_ALL)});     // Catch: Throwable -> L26
        return true;
    L20:
        th = move-exception;
        throw th;     // Catch: Throwable -> L26
    L24:
        th = move-exception;
        throw th;     // Catch: Throwable -> L26
    L26:
        th = move-exception;
        FileLog.e(th);
        return false;
    }

    public static boolean isFlagSecureEnabled() {
        return IosgramConfig.prefs().getBoolean("hidden_flag_secure", false);
    }

    public static void setFlagSecureEnabled(boolean r2) {
        IosgramConfig.prefs().edit().putBoolean("hidden_flag_secure", r2).apply();
    }

    private HashSet<String> collectHashesFromOtherSets(int r8) {
        HashSet<String> r0 = new HashSet();
        monitor-enter(this);
        int r2 = 0;
    L28:
    L26:
        th = move-exception;
        throw th;
    L6:
        if (r2 >= this.sets.length()) goto L22;
        if (r2 == r8) goto L21;
        JSONObject r3 = this.sets.optJSONObject(r2);     // Catch: Throwable -> L26
        if (r3 == null) goto L21;
        JSONArray r4 = r3.optJSONArray("h");     // Catch: Throwable -> L26
        if (r4 == null) goto L21;
        int r5 = 0;
    L14:
        if (r5 >= r4.length()) goto L21;
        String r6 = r4.optString(r5, null);     // Catch: Throwable -> L26
        if (r6 == null) goto L20;
        if (r6.isEmpty() == true) goto L20;
        r0.add(r6);     // Catch: Throwable -> L26
    L20:
        r5 = r5 + 1;     // Catch: Throwable -> L26
    L21:
        r2 = r2 + 1;     // Catch: Throwable -> L26
        goto L28
    L22:
        monitor-exit(this);     // Catch: Throwable -> L26
        return r0;
    }

    private void storeSetHashes(JSONObject r7, ArrayList<Long> r8) {
        if (r7 != null) goto L19;
        return;
    L19:
        JSONArray r0 = new JSONArray();     // Catch: Throwable -> L16
        if (r8 == null) goto L14;
        Iterator<Long> r9 = r8.iterator();     // Catch: Throwable -> L16
    L8:
        if (r9.hasNext() == false) goto L14;
        Long r1 = r9.next();     // Catch: Throwable -> L16
        if (r1 == null) goto L8;
        if (r1.longValue() == 0) goto L8;
        r0.put(hashId(r1.longValue()));     // Catch: Throwable -> L16
    L14:
        r7.put("h", r0);     // Catch: Throwable -> L16
        return;
    L16:
        th = move-exception;
        FileLog.e(th);
    }

    public boolean isOpenSetDecoy() {
        if (this.activeIndex >= 0) goto L5;
        return false;
    L5:
        if (this.activeDecoy == false) goto L10;
        return true;
    L10:
        return false;
    }

    public void setOpenSetDecoy(boolean r9) {
        if (this.activeIndex >= 0) goto L5;
        return;
    L5:
        if (this.activeDecoy == r9) goto L26;
        this.activeDecoy = r9;
        ArrayList<Long> r0 = getOpenIds();
        HashSet<String> r1 = collectHashesFromOtherSets(this.activeIndex);
        if (r9 == true) goto L16;
        Iterator<Long> r2 = r0.iterator();
    L10:
        if (r2.hasNext() == false) goto L16;
        Long r3 = r2.next();
        if (r3 == null) goto L10;
        if (r3.longValue() == 0) goto L10;
        r1.add(hashId(r3.longValue()));
    L16:
        this.hiddenHashes = DesugarCollections.unmodifiableSet(r1);
        persistOpenSet();
        onHiddenChanged(r0, !r9);
        return;
    }

    public int addToOpenSet(ArrayList<Long> r11) {
        if (this.activeIndex < 0) goto L27;
        if (r11 == null) goto L27;
        if (r11.isEmpty() == true) goto L27;
        long r2 = UserConfig.getInstance(this.account).getClientUserId();
        HashSet r0 = new HashSet(this.hiddenHashes);
        ArrayList<Long> r4 = new ArrayList();
        Iterator<Long> r12 = r11.iterator();
    L9:
        if (r12.hasNext() == false) goto L23;
        Long r5 = r12.next();
        if (r5 == null) goto L9;
        if (r5.longValue() == 0) goto L9;
        if (r5.longValue() == r2) goto L9;
        if (this.activeIds.contains(r5) == true) goto L9;
        this.activeIds.add(r5);
        if (this.activeDecoy == true) goto L21;
        r0.add(hashId(r5.longValue()));
    L21:
        r4.add(r5);
        goto L9
    L23:
        if (r4.isEmpty() == false) goto L25;
        return 0;
    L25:
        this.hiddenHashes = DesugarCollections.unmodifiableSet(r0);
        persistOpenSet();
        onHiddenChanged(r4, !this.activeDecoy);
        return r4.size();
    L27:
        return 0;
    }

    public void removeFromOpenSet(long r5) {
        if (this.activeIndex >= 0) goto L5;
        return;
    L5:
        if (this.activeIds.remove(Long.valueOf(r5)) == false) goto L12;
        String r0 = hashId(r5);
        HashSet<String> r1 = collectHashesFromOtherSets(this.activeIndex);
        HashSet r2 = new HashSet(this.hiddenHashes);
        if (r1.contains(r0) == true) goto L9;
        r2.remove(r0);
    L9:
        this.hiddenHashes = DesugarCollections.unmodifiableSet(r2);
        persistOpenSet();
        ArrayList<Long> r3 = new ArrayList();
        r3.add(Long.valueOf(r5));
        onHiddenChanged(r3, false);
        return;
    }

    public void deleteOpenSet() {
        if (this.activeIndex >= 0) goto L5;
        return;
    L5:
        ArrayList<Long> r0 = getOpenIds();
        HashSet<String> r1 = collectHashesFromOtherSets(this.activeIndex);
        HashSet r2 = new HashSet(this.hiddenHashes);
        Iterator<Long> r3 = r0.iterator();
    L7:
        if (r3.hasNext() == false) goto L11;
        String r4 = hashId(r3.next().longValue());
        if (r1.contains(r4) == true) goto L7;
        r2.remove(r4);
        goto L7
    L11:
        this.hiddenHashes = DesugarCollections.unmodifiableSet(r2);
        monitor-enter(this);
        JSONArray r5 = new JSONArray();     // Catch: Throwable -> L26
        int r6 = 0;
    L15:
        if (r6 >= this.sets.length()) goto L20;
        if (r6 == this.activeIndex) goto L19;
        r5.put(this.sets.opt(r6));     // Catch: Throwable -> L26
    L19:
        r6 = r6 + 1;     // Catch: Throwable -> L26
        goto L15
    L20:
        this.sets = r5;     // Catch: Throwable -> L26
        monitor-exit(this);     // Catch: Throwable -> L26
        this.activeIds.clear();
        save();
        onHiddenChanged(r0, false);
        lock();
        return;
    L26:
        th = move-exception;
        throw th;
    }

    private void persistOpenSet() {
        ArrayList<Long> r0 = getOpenIds();     // Catch: Throwable -> L19
        monitor-enter(this);     // Catch: Throwable -> L19
        JSONObject r1 = this.sets.optJSONObject(this.activeIndex);     // Catch: Throwable -> L17
        if (r1 == null) goto L12;
        byte[] r2 = this.activeKey;     // Catch: Throwable -> L17
        if (r2 == null) goto L12;
        encryptInto(r1, r2, r0, this.activeDecoy);     // Catch: Throwable -> L17
        if (this.activeDecoy == false) goto L11;
        r0 = new ArrayList();     // Catch: Throwable -> L17
    L11:
        storeSetHashes(r1, r0);     // Catch: Throwable -> L17
    L12:
        monitor-exit(this);     // Catch: Throwable -> L17
        save();     // Catch: Throwable -> L19
        return;
    L17:
        th = move-exception;
        throw th;     // Catch: Throwable -> L19
    L19:
        th = move-exception;
        FileLog.e(th);
    }

    private void onHiddenChanged(ArrayList<Long> r7, boolean r8) {
        this.cache.clear();
        this.fastEpoch++;
        MessagesController.getInstance(this.account).sortDialogs(null);     // Catch: Throwable -> L12
        NotificationCenter.getInstance(this.account).postNotificationName(NotificationCenter.dialogsNeedReload, new Object[0]);     // Catch: Throwable -> L12
        final MessagesStorage r0 = MessagesStorage.getInstance(this.account);     // Catch: Throwable -> L12
        r0.getStorageQueue().postRunnable(new IosgramHiddenChats$$ExternalSyntheticLambda5(r0));     // Catch: Throwable -> L12
        NotificationsController r1 = NotificationsController.getInstance(this.account);     // Catch: Throwable -> L12
        if (r8 == false) goto L10;
        Iterator<Long> r9 = r7.iterator();     // Catch: Throwable -> L12
    L7:
        if (r9.hasNext() == false) goto L9;
        r1.removeNotificationsForDialog(r9.next().longValue());     // Catch: Throwable -> L12
        goto L7
    L9:
        int r10 = this.account;     // Catch: Throwable -> L12
        filterTopPeers(r10, MediaDataController.getInstance(r10).hints);     // Catch: Throwable -> L12
        NotificationCenter.getInstance(this.account).postNotificationName(NotificationCenter.reloadHints, new Object[0]);     // Catch: Throwable -> L12
    L10:
        r1.updateBadge();     // Catch: Throwable -> L12
        NotificationCenter.getInstance(this.account).postNotificationName(NotificationCenter.updateInterfaces, new Object[]{Integer.valueOf(MessagesController.UPDATE_MASK_ALL)});     // Catch: Throwable -> L12
    L14:
        Iterator<Listener> r11 = listeners.iterator();
    L16:
        if (r11.hasNext() == false) goto L22;
        r11.next().onHiddenChatsChanged(this.account);     // Catch: Throwable -> L20
    L20:
        th = move-exception;
        FileLog.e(th);
        goto L16
    L22:
        return;
    L12:
        th = move-exception;
        FileLog.e(th);
        goto L14
    }

    static /* synthetic */ void lambda$onHiddenChanged$8(MessagesStorage r1) {
        r1.resetAllUnreadCounters(false);
    }

    public void lock() {
        if (this.activeIndex >= 0) goto L5;
        return;
    L5:
        ArrayList<Long> r0 = getOpenIds();
        lockInternal(true);
        NotificationsController r2 = NotificationsController.getInstance(this.account);     // Catch: Throwable -> L12
        Iterator<Long> r1 = r0.iterator();     // Catch: Throwable -> L12
    L8:
        if (r1.hasNext() == false) goto L10;
        r2.removeNotificationsForDialog(r1.next().longValue());     // Catch: Throwable -> L12
        goto L8
    L10:
        NotificationCenter.getInstance(this.account).postNotificationName(NotificationCenter.updateInterfaces, new Object[]{Integer.valueOf(MessagesController.UPDATE_MASK_ALL)});     // Catch: Throwable -> L12
        return;
    L12:
        th = move-exception;
        FileLog.e(th);
    }

    private void lockInternal(boolean r4) {
        if (this.activeIndex < 0) goto L5;
        boolean r0 = true;
    L6:
        this.activeIndex = -1;
        this.activeDecoy = false;
        byte[] r2 = this.activeKey;
        if (r2 == null) goto L9;
        Arrays.fill(r2, (byte) 0);
        this.activeKey = null;
    L9:
        this.activeIds.clear();
        if (r0 == false) goto L20;
        if (r4 == false) goto L27;
        Iterator<Listener> r5 = listeners.iterator();
    L14:
        if (r5.hasNext() == false) goto L28;
        r5.next().onHiddenChatsLocked(this.account);     // Catch: Throwable -> L18
    L18:
        th = move-exception;
        FileLog.e(th);
        goto L14
    L28:
        return;
    L27:
        return;
    L20:
        return;
    L5:
        r0 = false;
        goto L6
    }

    public static void lockAll() {
        AndroidUtilities.runOnUIThread(new IosgramHiddenChats$$ExternalSyntheticLambda6());
    }

    static /* synthetic */ void lambda$lockAll$9() {
        IosgramHiddenChats[] r0 = instances;
        int r1 = r0.length;
        int r2 = 0;
    L3:
        if (r2 >= r1) goto L8;
        IosgramHiddenChats r3 = r0[r2];
        if (r3 == null) goto L7;
        r3.lock();
    L7:
        r2 = r2 + 1;
        goto L3
    }

    private static boolean anyOpen() {
        IosgramHiddenChats[] r0 = instances;
        int r1 = r0.length;
        int r3 = 0;
    L3:
        if (r3 >= r1) goto L11;
        IosgramHiddenChats r4 = r0[r3];
        if (r4 == null) goto L10;
        if (r4.activeIndex < 0) goto L10;
        return true;
    L10:
        r3 = r3 + 1;
        goto L3
    L11:
        return false;
    }

    public static void touch() {
        lastInteraction = SystemClock.elapsedRealtime();
    }

    public static void checkIdle() {
        if (anyOpen() == true) goto L5;
        return;
    L5:
        if ((SystemClock.elapsedRealtime() - lastInteraction) < 300000) goto L9;
        lockAll();
        return;
    }

    private static void scheduleIdleCheck() {
        Runnable r0 = idleCheck;
        AndroidUtilities.cancelRunOnUIThread(r0);
        AndroidUtilities.runOnUIThread(r0, 15000);
    }

    private String hashId(long r4) {
        MessageDigest r0 = MessageDigest.getInstance("SHA-256");     // Catch: Throwable -> L7
        byte[] r1 = this.idSalt;     // Catch: Throwable -> L7
        if (r1 != null) goto L5;
        r1 = new byte[0];     // Catch: Throwable -> L7
    L5:
        r0.update(r1);     // Catch: Throwable -> L7
        r0.update(longBytes(this.loadedForUser));     // Catch: Throwable -> L7
        r0.update(longBytes(r4));     // Catch: Throwable -> L7
        return b64(Arrays.copyOf(r0.digest(), 16));
    L8:
        return Long.toString(r4);
    }

    private static byte[] longBytes(long r5) {
        byte[] r1 = new byte[8];
        int r2 = 7;
    L3:
        if (r2 < 0) goto L5;
        r1[r2] = (byte) (255 & r5);
        r5 = r5 >> 8;
        r2 = r2 - 1;
        goto L3
    L5:
        return r1;
    }

    private static byte[] sha256(byte[] r1) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(r1);
    }

    static byte[] pbkdf2(byte[] r16, byte[] r17, int r18, int r19) throws Exception {
        Mac r2 = Mac.getInstance("HmacSHA256");
        r2.init(new SecretKeySpec(r16, "HmacSHA256"));
        int r1 = r2.getMacLength();
        int r3 = ((r19 + r1) - 1) / r1;
        byte[] r5 = new byte[r19];
        byte[] r6 = new byte[r1];
        byte[] r7 = new byte[r1];
        int r8 = 1;
    L4:
        if (r8 > r3) goto L12;
        r2.update(r17);
        r2.update(new byte[]{(byte) (r8 >>> 24), (byte) (r8 >>> 16), (byte) (r8 >>> 8), (byte) r8});
        r2.doFinal(r6, 0);
        System.arraycopy(r6, 0, r7, 0, r1);
        int r12 = 1;
    L6:
        if (r12 >= r18) goto L11;
        r2.update(r6);
        r2.doFinal(r6, 0);
        int r13 = 0;
    L8:
        if (r13 >= r1) goto L10;
        r7[r13] = (byte) (r7[r13] ^ r6[r13]);
        r13 = r13 + 1;
        goto L8
    L10:
        r12 = r12 + 1;
        goto L6
    L11:
        int r14 = (r8 - 1) * r1;
        System.arraycopy(r7, 0, r5, r14, Math.min(r1, r19 - r14));
        r8 = r8 + 1;
        goto L4
    L12:
        Arrays.fill(r6, (byte) 0);
        Arrays.fill(r7, (byte) 0);
        return r5;
    }

    private static void encryptInto(JSONObject r4, byte[] r5, ArrayList<Long> r6, boolean r7) throws Exception {
        JSONArray r0 = new JSONArray();
        Iterator<Long> r8 = r6.iterator();
    L4:
        if (r8.hasNext() == false) goto L6;
        r0.put(r8.next().longValue());
        goto L4
    L6:
        JSONObject r9 = new JSONObject();
        r9.put("ids", r0);
        if (r7 == false) goto L9;
        r9.put("decoy", true);
    L9:
        byte[] r10 = new byte[12];
        new SecureRandom().nextBytes(r10);
        Cipher r1 = Cipher.getInstance("AES/GCM/NoPadding");
        r1.init(1, new SecretKeySpec(r5, "AES"), new GCMParameterSpec(128, r10));
        byte[] r11 = r1.doFinal(r9.toString().getBytes(StandardCharsets.UTF_8));
        r4.put("n", b64(r10));
        r4.put("c", b64(r11));
    }

    private static ArrayList<Long> decrypt(JSONObject r4, byte[] r5, boolean[] r6) {
        byte[] r0 = unb64(r4.optString("n"));     // Catch: Throwable -> L16
        byte[] r7 = unb64(r4.optString("c"));     // Catch: Throwable -> L16
        Cipher r1 = Cipher.getInstance("AES/GCM/NoPadding");     // Catch: Throwable -> L16
        r1.init(2, new SecretKeySpec(r5, "AES"), new GCMParameterSpec(128, r0));     // Catch: Throwable -> L16
        JSONObject r8 = new JSONObject(new String(r1.doFinal(r7), StandardCharsets.UTF_8));     // Catch: Throwable -> L16
        int r9 = 0;
        if (r6 != null) goto L5;
    L7:
        JSONArray r10 = r8.optJSONArray("ids");     // Catch: Throwable -> L16
        ArrayList<Long> r11 = new ArrayList();     // Catch: Throwable -> L16
        if (r10 == null) goto L15;
    L9:
        if (r9 >= r10.length()) goto L15;
        long r2 = r10.optLong(r9, 0);     // Catch: Throwable -> L16
        if (r2 == 0) goto L14;
        r11.add(Long.valueOf(r2));     // Catch: Throwable -> L16
    L14:
        r9 = r9 + 1;
    L15:
        return r11;
    L5:
        if (r6.length <= 0) goto L7;
        r6[0] = r8.optBoolean("decoy", false);     // Catch: Throwable -> L16
    L16:
        th = move-exception;
        FileLog.e(th);
        return null;
    }

    private static String b64(byte[] r1) {
        return Base64.encodeToString(r1, 2);
    }

    private static byte[] unb64(String r1) {
        return Base64.decode(r1, 2);
    L6:
        return new byte[0];
    }
}
