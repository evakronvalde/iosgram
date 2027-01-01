package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Base64;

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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.telegram.tlgen.*;

/**
 * F2: hidden chats opened by a secret phrase (Telegram macOS 13.2 beta «Hidden Chats»).
 *
 * <ul>
 *   <li>Several phrases; each phrase opens its own set of chats. A phrase is typed in the normal chat search.</li>
 *   <li>The phrase itself is never stored: per set only a random salt, PBKDF2-HMAC-SHA256 verifier and the set's
 *       chat ids encrypted with AES-GCM under a key derived from the phrase.</li>
 *   <li>To hide chats while every set is closed, a salted SHA-256 of each hidden dialog id is kept (union of all
 *       sets) — enough to recognise a hidden chat, not to list them.</li>
 *   <li>Device-only: per account (by user id) in app-private prefs, survives log-out / log-in, never synced.</li>
 *   <li>Outside the open set: excluded from the chat list, folders, archive, search, share, the unread counters,
 *       notifications and the badge; calls are declined silently.</li>
 *   <li>The open set closes on screen lock / sleep, after 5 minutes without touches, or when leaving the screen.</li>
 * </ul>
 */
public final class IosgramHiddenChats {

    public static final int MIN_PHRASE_LENGTH = 8;
    public static final long IDLE_TIMEOUT_MS = 5 * 60 * 1000L;
    private static final int ITERATIONS = 30000;
    private static final int SCHEMA = 1;

    public interface Listener {
        /** The open set of {@code account} was closed (lock, idle, screen off, deleted). */
        void onHiddenChatsLocked(int account);

        /** Chats were added to / removed from the open set of {@code account}. */
        default void onHiddenChatsChanged(int account) {
        }
    }

    private static final IosgramHiddenChats[] instances = new IosgramHiddenChats[UserConfig.MAX_ACCOUNT_COUNT];
    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private static DispatchQueue queue;
    private static volatile long lastInteraction = SystemClock.elapsedRealtime();

    public static IosgramHiddenChats getInstance(int account) {
        if (account < 0 || account >= instances.length) {
            account = UserConfig.selectedAccount;
        }
        IosgramHiddenChats local = instances[account];
        if (local == null) {
            synchronized (IosgramHiddenChats.class) {
                local = instances[account];
                if (local == null) {
                    instances[account] = local = new IosgramHiddenChats(account);
                }
            }
        }
        return local;
    }

    private static synchronized DispatchQueue queue() {
        if (queue == null) {
            queue = new DispatchQueue("iosgramHiddenChats");
        }
        return queue;
    }

    public static void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) {
            listeners.add(l);
        }
    }

    public static void removeListener(Listener l) {
        listeners.remove(l);
    }

    // ---------------------------------------------------------------------------------------------------------------

    private final int account;
    private long loadedForUser;
    private byte[] idSalt;
    private volatile Set<String> hiddenHashes = Collections.emptySet();
    private final ConcurrentHashMap<Long, Boolean> cache = new ConcurrentHashMap<>();
    // 32c PERF-19: zero-allocation direct-mapped primitive ring cache (512 slots) for DialogsAdapter hot path
    private static final int FAST_MASK = 511;
    private final long[] fastIds = new long[FAST_MASK + 1];
    private final byte[] fastVal = new byte[FAST_MASK + 1]; // 0 = empty, 1 = false, 2 = true
    private final int[] fastVer = new int[FAST_MASK + 1];
    private volatile int fastEpoch = 1;
    private JSONArray sets = new JSONArray();

    private volatile int activeIndex = -1;
    private volatile boolean activeDecoy;
    private byte[] activeKey;
    private final Set<Long> activeIds = Collections.synchronizedSet(new LinkedHashSet<>());

    private volatile int checkToken;
    private Runnable pendingCheck;

    private IosgramHiddenChats(int account) {
        this.account = account;
    }

    private SharedPreferences prefs(long userId) {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_hidden_u" + userId, Context.MODE_PRIVATE);
    }

    /** Loads the account's data (once per logged-in user). Never throws. */
    private boolean ensureLoaded() {
        final long userId;
        try {
            userId = UserConfig.getInstance(account).getClientUserId();
        } catch (Throwable e) {
            return false;
        }
        if (userId == 0) {
            return false;
        }
        if (userId == loadedForUser) {
            return true;
        }
        synchronized (this) {
            if (userId == loadedForUser) {
                return true;
            }
            lockInternal(false);
            cache.clear();
            fastEpoch++;
            try {
                final SharedPreferences p = prefs(userId);
                String salt = p.getString("idsalt", null);
                if (salt == null) {
                    final byte[] s = new byte[16];
                    new SecureRandom().nextBytes(s);
                    salt = b64(s);
                    p.edit().putInt("v", SCHEMA).putString("idsalt", salt).apply();
                }
                idSalt = unb64(salt);
                final Set<String> stored = p.getStringSet("ids", null);
                hiddenHashes = stored == null || stored.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(new HashSet<>(stored));
                JSONArray parsed;
                try {
                    parsed = new JSONArray(p.getString("sets", "[]"));
                } catch (Throwable e) {
                    FileLog.e(e);
                    parsed = new JSONArray();
                }
                sets = parsed;
            } catch (Throwable e) {
                FileLog.e(e);
                idSalt = new byte[16];
                hiddenHashes = Collections.emptySet();
                sets = new JSONArray();
            }
            loadedForUser = userId;
            return true;
        }
    }

    private synchronized void save() {
        if (loadedForUser == 0) {
            return;
        }
        try {
            prefs(loadedForUser).edit()
                .putInt("v", SCHEMA)
                .putStringSet("ids", new HashSet<>(hiddenHashes))
                .putString("sets", sets.toString())
                .apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    // ---- queries (any thread, fast) -------------------------------------------------------------------------------

    /** True when the dialog belongs to any hidden set (it is then never shown in the regular lists). */
    public boolean isHidden(long dialogId) {
        if (dialogId == 0 || !ensureLoaded()) {
            return false;
        }
        final Set<String> hashes = hiddenHashes;
        if (hashes.isEmpty()) {
            return false;
        }
        final int ep = fastEpoch;
        final int slot = ((int) (dialogId ^ (dialogId >>> 32))) & FAST_MASK;
        if (fastVer[slot] == ep && fastIds[slot] == dialogId) {
            final byte v = fastVal[slot];
            if (v != 0) {
                return v == 2;
            }
        }
        final Boolean cached = cache.get(dialogId);
        final boolean result;
        if (cached != null) {
            result = cached;
        } else {
            result = hashes.contains(hashId(dialogId));
            cache.put(dialogId, result);
        }
        fastIds[slot] = dialogId;
        fastVal[slot] = (byte) (result ? 2 : 1);
        fastVer[slot] = ep;
        return result;
    }

    /** True when the dialog is hidden and its set is not open now: silent (no notifications, no calls). */
    public boolean isSilenced(long dialogId) {
        return isHidden(dialogId) && !(activeIndex >= 0 && activeIds.contains(dialogId));
    }

    public boolean hasSets() {
        return ensureLoaded() && sets.length() > 0;
    }

    public boolean isOpen() {
        return activeIndex >= 0;
    }

    public ArrayList<Long> getOpenIds() {
        synchronized (activeIds) {
            return new ArrayList<>(activeIds);
        }
    }

    public static boolean isHidden(int account, long dialogId) {
        try {
            return getInstance(account).isHidden(dialogId);
        } catch (Throwable e) {
            return false;
        }
    }

    public static boolean isSilenced(int account, long dialogId) {
        try {
            return getInstance(account).isSilenced(dialogId);
        } catch (Throwable e) {
            return false;
        }
    }

    public static boolean isHiddenObject(int account, Object obj) {
        if (obj instanceof TLGen_User) {
            return isHidden(account, ((TLGen_User) obj).id);
        } else if (obj instanceof TLGen_Chat) {
            return isHidden(account, -((TLGen_Chat) obj).id);
        } else if (obj instanceof TLRPC.EncryptedChat) {
            final TLRPC.EncryptedChat enc = (TLRPC.EncryptedChat) obj;
            return isHidden(account, DialogObject.makeEncryptedDialogId(enc.id)) || isHidden(account, enc.user_id);
        }
        return false;
    }

    /** Removes hidden peers from top-peer hints (search / share suggestions). */
    public static void filterTopPeers(int account, ArrayList<TLGen_TopPeer> peers) {
        if (peers == null || peers.isEmpty()) {
            return;
        }
        try {
            final IosgramHiddenChats c = getInstance(account);
            if (!c.ensureLoaded() || c.hiddenHashes.isEmpty()) {
                return;
            }
            for (int i = peers.size() - 1; i >= 0; i--) {
                final TLGen_TopPeer p = peers.get(i);
                if (p != null && p.peer != null && c.isHidden(DialogObject.getPeerDialogId(p.peer))) {
                    peers.remove(i);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    // ---- phrases ---------------------------------------------------------------------------------------------------

    /** ≥ 8 characters, Latin only: letters, digits, space and ASCII punctuation. */
    public static boolean isValidPhrase(String phrase) {
        if (phrase == null) {
            return false;
        }
        final String p = phrase.trim();
        if (p.length() < MIN_PHRASE_LENGTH) {
            return false;
        }
        for (int i = 0; i < p.length(); i++) {
            final char c = p.charAt(i);
            if (c < 0x20 || c > 0x7E) {
                return false;
            }
        }
        return true;
    }

    public static boolean hasNonLatin(String phrase) {
        if (phrase == null) {
            return false;
        }
        for (int i = 0; i < phrase.length(); i++) {
            final char c = phrase.charAt(i);
            if (c < 0x20 || c > 0x7E) {
                return true;
            }
        }
        return false;
    }

    private static final class Match {
        int index;
        byte[] key;
    }

    /** Checks a search query against the phrases in the background; {@code onOpen} runs on the UI thread. */
    public void checkSearchQuery(String text, Runnable onOpen) {
        checkToken++;
        if (pendingCheck != null) {
            queue().cancelRunnable(pendingCheck);
            pendingCheck = null;
        }
        if (text == null || !isValidPhrase(text) || !hasSets()) {
            return;
        }
        final String phrase = text.trim();
        final int token = checkToken;
        pendingCheck = () -> {
            if (token != checkToken) {
                return;
            }
            final Match m = findMatch(phrase, () -> token != checkToken);
            if (m == null) {
                return;
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (token != checkToken) {
                    Arrays.fill(m.key, (byte) 0);
                    return;
                }
                if (open(m) && onOpen != null) {
                    onOpen.run();
                }
            });
        };
        queue().postRunnable(pendingCheck, 200);
    }

    public void cancelSearchCheck() {
        checkToken++;
        if (pendingCheck != null) {
            queue().cancelRunnable(pendingCheck);
            pendingCheck = null;
        }
    }

    public interface CreateCallback {
        /** @param result RESULT_CREATED, RESULT_EXISTS (an existing phrase — its set is opened) or RESULT_ERROR */
        void run(int result);
    }

    public static final int RESULT_CREATED = 0, RESULT_EXISTS = 1, RESULT_ERROR = 2;

    /** Creates a new (empty) set for the phrase and opens it. The callback runs on the UI thread. */
    public void createSet(String phraseRaw, CreateCallback callback) {
        createSetInternal(phraseRaw, false, callback);
    }

    /** 32d C8-03: creates a Decoy Vault ("Двойное дно") set whose decoy flag lives encrypted inside AES-GCM. */
    public void createDecoySet(String phraseRaw, CreateCallback callback) {
        createSetInternal(phraseRaw, true, callback);
    }

    private void createSetInternal(String phraseRaw, boolean decoy, CreateCallback callback) {
        final String phrase = phraseRaw == null ? "" : phraseRaw.trim();
        if (!isValidPhrase(phrase) || !ensureLoaded()) {
            AndroidUtilities.runOnUIThread(() -> callback.run(RESULT_ERROR));
            return;
        }
        queue().postRunnable(() -> {
            try {
                final Match existing = findMatch(phrase, null);
                if (existing != null) {
                    AndroidUtilities.runOnUIThread(() -> {
                        open(existing);
                        callback.run(RESULT_EXISTS);
                    });
                    return;
                }
                final SecureRandom rnd = new SecureRandom();
                final byte[] salt = new byte[16];
                rnd.nextBytes(salt);
                final byte[] dk = pbkdf2(phrase.getBytes(StandardCharsets.UTF_8), salt, ITERATIONS, 64);
                final byte[] verifier = sha256(Arrays.copyOfRange(dk, 0, 32));
                final byte[] key = Arrays.copyOfRange(dk, 32, 64);
                Arrays.fill(dk, (byte) 0);
                final JSONObject set = new JSONObject();
                set.put("s", b64(salt));
                set.put("v", b64(verifier));
                set.put("i", ITERATIONS);
                set.put("t", System.currentTimeMillis() / 1000L);
                encryptInto(set, key, new ArrayList<>(), decoy);
                final Match m = new Match();
                m.key = key;
                synchronized (this) {
                    sets.put(set);
                    m.index = sets.length() - 1;
                }
                save();
                AndroidUtilities.runOnUIThread(() -> {
                    open(m);
                    callback.run(RESULT_CREATED);
                });
            } catch (Throwable e) {
                FileLog.e(e);
                AndroidUtilities.runOnUIThread(() -> callback.run(RESULT_ERROR));
            }
        });
    }

    private interface Cancelled {
        boolean get();
    }

    private Match findMatch(String phrase, Cancelled cancelled) {
        if (!ensureLoaded()) {
            return null;
        }
        final JSONArray snapshot;
        synchronized (this) {
            snapshot = sets;
        }
        final byte[] pw = phrase.getBytes(StandardCharsets.UTF_8);
        try {
            for (int i = 0; i < snapshot.length(); i++) {
                if (cancelled != null && cancelled.get()) {
                    return null;
                }
                final JSONObject set = snapshot.optJSONObject(i);
                if (set == null) {
                    continue;
                }
                final byte[] salt = unb64(set.optString("s"));
                final byte[] verifier = unb64(set.optString("v"));
                final int iterations = Math.max(1000, set.optInt("i", ITERATIONS));
                final byte[] dk = pbkdf2(pw, salt, iterations, 64);
                final byte[] v = sha256(Arrays.copyOfRange(dk, 0, 32));
                if (MessageDigest.isEqual(v, verifier)) {
                    final Match m = new Match();
                    m.index = i;
                    m.key = Arrays.copyOfRange(dk, 32, 64);
                    Arrays.fill(dk, (byte) 0);
                    return m;
                }
                Arrays.fill(dk, (byte) 0);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            Arrays.fill(pw, (byte) 0);
        }
        return null;
    }

    /** UI thread. */
    private boolean open(Match m) {
        try {
            final JSONObject set;
            synchronized (this) {
                set = sets.optJSONObject(m.index);
            }
            if (set == null) {
                return false;
            }
            final boolean[] decoyOut = new boolean[1];
            final ArrayList<Long> ids = decrypt(set, m.key, decoyOut);
            if (ids == null) {
                return false;
            }
            lockInternal(false);
            activeKey = m.key;
            synchronized (activeIds) {
                activeIds.clear();
                activeIds.addAll(ids);
            }
            activeIndex = m.index;
            activeDecoy = decoyOut[0];
            touch();
            scheduleIdleCheck();
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    /** True when the user enabled FLAG_SECURE screenshot/Recents protection for open hidden sets (D2). */
    public static boolean isFlagSecureEnabled() {
        return IosgramConfig.prefs().getBoolean("hidden_flag_secure", false);
    }

    public static void setFlagSecureEnabled(boolean enabled) {
        IosgramConfig.prefs().edit().putBoolean("hidden_flag_secure", enabled).apply();
    }

    private HashSet<String> collectHashesFromOtherSets(int excludeIndex) {
        final HashSet<String> out = new HashSet<>();
        synchronized (this) {
            for (int i = 0; i < sets.length(); i++) {
                if (i == excludeIndex) continue;
                final JSONObject s = sets.optJSONObject(i);
                if (s == null) continue;
                final JSONArray hArr = s.optJSONArray("h");
                if (hArr != null) {
                    for (int j = 0; j < hArr.length(); j++) {
                        final String h = hArr.optString(j, null);
                        if (h != null && !h.isEmpty()) out.add(h);
                    }
                }
            }
        }
        return out;
    }

    private void storeSetHashes(JSONObject set, ArrayList<Long> ids) {
        if (set == null) return;
        try {
            final JSONArray hArr = new JSONArray();
            if (ids != null) {
                for (Long did : ids) {
                    if (did != null && did != 0) {
                        hArr.put(hashId(did));
                    }
                }
            }
            set.put("h", hArr);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    // ---- editing the open set (UI thread) --------------------------------------------------------------------------

    public boolean isOpenSetDecoy() {
        return activeIndex >= 0 && activeDecoy;
    }

    /** 32d C8-03: toggles Decoy Vault mode on the open set (decoy chats stay visible in the main chat list). */
    public void setOpenSetDecoy(boolean decoy) {
        if (activeIndex < 0 || activeDecoy == decoy) return;
        activeDecoy = decoy;
        final ArrayList<Long> ids = getOpenIds();
        final HashSet<String> hashes = collectHashesFromOtherSets(activeIndex);
        if (!decoy) {
            for (Long did : ids) {
                if (did != null && did != 0) hashes.add(hashId(did));
            }
        }
        hiddenHashes = Collections.unmodifiableSet(hashes);
        persistOpenSet();
        onHiddenChanged(ids, !decoy);
    }

    /** @return how many chats were moved into the open set */
    public int addToOpenSet(ArrayList<Long> dialogIds) {
        if (activeIndex < 0 || dialogIds == null || dialogIds.isEmpty()) {
            return 0;
        }
        final long self = UserConfig.getInstance(account).getClientUserId();
        final HashSet<String> hashes = new HashSet<>(hiddenHashes);
        final ArrayList<Long> added = new ArrayList<>();
        for (Long did : dialogIds) {
            if (did == null || did == 0 || did == self || activeIds.contains(did)) {
                continue;
            }
            activeIds.add(did);
            if (!activeDecoy) {
                hashes.add(hashId(did));
            }
            added.add(did);
        }
        if (added.isEmpty()) {
            return 0;
        }
        hiddenHashes = Collections.unmodifiableSet(hashes);
        persistOpenSet();
        onHiddenChanged(added, !activeDecoy);
        return added.size();
    }

    public void removeFromOpenSet(long dialogId) {
        if (activeIndex < 0 || !activeIds.remove(dialogId)) {
            return;
        }
        final String targetHash = hashId(dialogId);
        final HashSet<String> otherHashes = collectHashesFromOtherSets(activeIndex);
        final HashSet<String> hashes = new HashSet<>(hiddenHashes);
        if (!otherHashes.contains(targetHash)) {
            hashes.remove(targetHash);
        }
        hiddenHashes = Collections.unmodifiableSet(hashes);
        persistOpenSet();
        final ArrayList<Long> changed = new ArrayList<>();
        changed.add(dialogId);
        onHiddenChanged(changed, false);
    }

    /** Deletes the open phrase: its chats return to the regular list unless present in another phrase set. */
    public void deleteOpenSet() {
        if (activeIndex < 0) {
            return;
        }
        final ArrayList<Long> ids = getOpenIds();
        final HashSet<String> otherHashes = collectHashesFromOtherSets(activeIndex);
        final HashSet<String> hashes = new HashSet<>(hiddenHashes);
        for (Long did : ids) {
            final String h = hashId(did);
            if (!otherHashes.contains(h)) {
                hashes.remove(h);
            }
        }
        hiddenHashes = Collections.unmodifiableSet(hashes);
        synchronized (this) {
            final JSONArray rest = new JSONArray();
            for (int i = 0; i < sets.length(); i++) {
                if (i != activeIndex) {
                    rest.put(sets.opt(i));
                }
            }
            sets = rest;
        }
        activeIds.clear();
        save();
        onHiddenChanged(ids, false);
        lock();
    }

    private void persistOpenSet() {
        try {
            final ArrayList<Long> openIds = getOpenIds();
            synchronized (this) {
                final JSONObject set = sets.optJSONObject(activeIndex);
                if (set != null && activeKey != null) {
                    encryptInto(set, activeKey, openIds, activeDecoy);
                    storeSetHashes(set, activeDecoy ? new ArrayList<>() : openIds);
                }
            }
            save();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void onHiddenChanged(ArrayList<Long> ids, boolean hiding) {
        cache.clear();
        fastEpoch++;
        try {
            final MessagesController mc = MessagesController.getInstance(account);
            mc.sortDialogs(null);
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload);
            final MessagesStorage storage = MessagesStorage.getInstance(account);
            storage.getStorageQueue().postRunnable(() -> storage.resetAllUnreadCounters(false));
            final NotificationsController nc = NotificationsController.getInstance(account);
            if (hiding) {
                for (Long did : ids) {
                    nc.removeNotificationsForDialog(did);
                }
                filterTopPeers(account, MediaDataController.getInstance(account).hints);
                NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.reloadHints);
            }
            nc.updateBadge();
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
        } catch (Throwable e) {
            FileLog.e(e);
        }
        for (Listener l : listeners) {
            try {
                l.onHiddenChatsChanged(account);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    // ---- closing -------------------------------------------------------------------------------------------------

    /** Closes the open set (UI thread). */
    public void lock() {
        if (activeIndex < 0) {
            return;
        }
        final ArrayList<Long> ids = getOpenIds();
        lockInternal(true);
        try {
            final NotificationsController nc = NotificationsController.getInstance(account);
            for (Long did : ids) {
                nc.removeNotificationsForDialog(did);
            }
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void lockInternal(boolean notify) {
        final boolean wasOpen = activeIndex >= 0;
        activeIndex = -1;
        activeDecoy = false;
        if (activeKey != null) {
            Arrays.fill(activeKey, (byte) 0);
            activeKey = null;
        }
        activeIds.clear();
        if (wasOpen && notify) {
            for (Listener l : listeners) {
                try {
                    l.onHiddenChatsLocked(account);
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        }
    }

    /** Screen off / sleep. */
    public static void lockAll() {
        AndroidUtilities.runOnUIThread(() -> {
            for (IosgramHiddenChats c : instances) {
                if (c != null) {
                    c.lock();
                }
            }
        });
    }

    private static boolean anyOpen() {
        for (IosgramHiddenChats c : instances) {
            if (c != null && c.activeIndex >= 0) {
                return true;
            }
        }
        return false;
    }

    /** Any touch in the app. */
    public static void touch() {
        lastInteraction = SystemClock.elapsedRealtime();
    }

    /** Locks every open set after {@link #IDLE_TIMEOUT_MS} without touches (also checked on app resume). */
    public static void checkIdle() {
        if (!anyOpen()) {
            AndroidUtilities.cancelRunOnUIThread(idleCheck);
            return;
        }
        final long elapsed = SystemClock.elapsedRealtime() - lastInteraction;
        if (elapsed >= IDLE_TIMEOUT_MS) {
            AndroidUtilities.cancelRunOnUIThread(idleCheck);
            lockAll();
        } else if (org.telegram.messenger.ApplicationLoader.isScreenOn && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
            scheduleIdleCheck();
        }
    }

    private static final Runnable idleCheck = new Runnable() {
        @Override
        public void run() {
            if (!anyOpen()) {
                return;
            }
            final long elapsed = SystemClock.elapsedRealtime() - lastInteraction;
            if (elapsed >= IDLE_TIMEOUT_MS) {
                lockAll();
                return;
            }
            if (!org.telegram.messenger.ApplicationLoader.isScreenOn || org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                // Re-evaluated immediately via checkIdle() on resume — avoid waking the app in background.
                return;
            }
            final long remaining = Math.max(15000L, IDLE_TIMEOUT_MS - elapsed + 250L);
            AndroidUtilities.runOnUIThread(this, remaining);
        }
    };

    private static void scheduleIdleCheck() {
        AndroidUtilities.cancelRunOnUIThread(idleCheck);
        if (!anyOpen()) {
            return;
        }
        if (!org.telegram.messenger.ApplicationLoader.isScreenOn || org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
            return;
        }
        final long elapsed = Math.max(0L, SystemClock.elapsedRealtime() - lastInteraction);
        final long remaining = Math.max(15000L, IDLE_TIMEOUT_MS - elapsed + 250L);
        AndroidUtilities.runOnUIThread(idleCheck, remaining);
    }

    // ---- crypto ------------------------------------------------------------------------------------------------------

    private String hashId(long dialogId) {
        try {
            final MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(idSalt != null ? idSalt : new byte[0]);
            md.update(longBytes(loadedForUser));
            md.update(longBytes(dialogId));
            return b64(Arrays.copyOf(md.digest(), 16));
        } catch (Throwable e) {
            return Long.toString(dialogId);
        }
    }

    private static byte[] longBytes(long v) {
        final byte[] b = new byte[8];
        for (int i = 7; i >= 0; i--) {
            b[i] = (byte) (v & 0xFF);
            v >>= 8;
        }
        return b;
    }

    private static byte[] sha256(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    /** PBKDF2-HMAC-SHA256 (RFC 8018). */
    static byte[] pbkdf2(byte[] password, byte[] salt, int iterations, int length) throws Exception {
        final Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(password, "HmacSHA256"));
        final int hLen = mac.getMacLength();
        final int blocks = (length + hLen - 1) / hLen;
        final byte[] out = new byte[length];
        final byte[] u = new byte[hLen];
        final byte[] t = new byte[hLen];
        for (int block = 1; block <= blocks; block++) {
            mac.update(salt);
            mac.update(new byte[]{(byte) (block >>> 24), (byte) (block >>> 16), (byte) (block >>> 8), (byte) block});
            mac.doFinal(u, 0);
            System.arraycopy(u, 0, t, 0, hLen);
            for (int i = 1; i < iterations; i++) {
                mac.update(u);
                mac.doFinal(u, 0);
                for (int j = 0; j < hLen; j++) {
                    t[j] ^= u[j];
                }
            }
            final int offset = (block - 1) * hLen;
            System.arraycopy(t, 0, out, offset, Math.min(hLen, length - offset));
        }
        Arrays.fill(u, (byte) 0);
        Arrays.fill(t, (byte) 0);
        return out;
    }

    private static void encryptInto(JSONObject set, byte[] key, ArrayList<Long> ids, boolean decoy) throws Exception {
        final JSONArray arr = new JSONArray();
        for (Long id : ids) {
            arr.put((long) id);
        }
        final JSONObject payload = new JSONObject();
        payload.put("ids", arr);
        if (decoy) {
            payload.put("decoy", true);
        }
        final byte[] nonce = new byte[12];
        new SecureRandom().nextBytes(nonce);
        final Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        final byte[] encrypted = cipher.doFinal(payload.toString().getBytes(StandardCharsets.UTF_8));
        set.put("n", b64(nonce));
        set.put("c", b64(encrypted));
    }

    private static ArrayList<Long> decrypt(JSONObject set, byte[] key, boolean[] decoyOut) {
        try {
            final byte[] nonce = unb64(set.optString("n"));
            final byte[] data = unb64(set.optString("c"));
            final Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
            final JSONObject payload = new JSONObject(new String(cipher.doFinal(data), StandardCharsets.UTF_8));
            if (decoyOut != null && decoyOut.length > 0) {
                decoyOut[0] = payload.optBoolean("decoy", false);
            }
            final JSONArray arr = payload.optJSONArray("ids");
            final ArrayList<Long> ids = new ArrayList<>();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    final long id = arr.optLong(i, 0);
                    if (id != 0) {
                        ids.add(id);
                    }
                }
            }
            return ids;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static String b64(byte[] b) {
        return Base64.encodeToString(b, Base64.NO_WRAP);
    }

    private static byte[] unb64(String s) {
        try {
            return Base64.decode(s, Base64.NO_WRAP);
        } catch (Throwable e) {
            return new byte[0];
        }
    }
}
