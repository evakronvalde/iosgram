package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import androidx.collection.LongSparseArray;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.SQLite.SQLiteDatabase;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.telegram.tlgen.*;

/**
 * #88 F8.2 + 32a D4:
 * 1) Keep messages that others delete, with per-chat include/exclude filtering:
 *    - MODE_ALL_EXCEPT (0): save deleted messages everywhere EXCEPT selected chats.
 *    - MODE_ONLY_SELECTED (1): save deleted messages ONLY in selected chats.
 * 2) «Удалить у {Имя собеседника}» (revokeForPeerOnly): sends server revoke=true while keeping the local copy
 *    untouched on this device and marking it «удалено у собеседника».
 * 3) Clean local deletion: when the user explicitly deletes a message locally, unmarkLocalDelete removes its mark.
 */
public final class IosgramDeleted {

    public static final int MODE_ALL_EXCEPT = 0;
    public static final int MODE_ONLY_SELECTED = 1;

    private IosgramDeleted() {
    }

    private static volatile int enabledCache = -1;

    public static boolean enabled() {
        int v = enabledCache;
        if (v < 0) {
            v = IosgramConfig.prefs().getBoolean("keep_deleted", false) ? 1 : 0;
            enabledCache = v;
        }
        return v == 1;
    }

    public static void setEnabled(boolean value) {
        enabledCache = value ? 1 : 0;
        IosgramConfig.prefs().edit().putBoolean("keep_deleted", value).apply();
    }

    private static SharedPreferences filterPrefs(int account) {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_deleted_filter_" + account, Context.MODE_PRIVATE);
    }

    public static int filterMode(int account) {
        return filterPrefs(account).getInt("mode", MODE_ALL_EXCEPT);
    }

    public static void setFilterMode(int account, int mode) {
        filterPrefs(account).edit().putInt("mode", mode == MODE_ONLY_SELECTED ? MODE_ONLY_SELECTED : MODE_ALL_EXCEPT).apply();
    }

    public static HashSet<Long> getFilterDialogIds(int account) {
        final HashSet<Long> out = new HashSet<>();
        final Set<String> raw = filterPrefs(account).getStringSet("dialogs", null);
        if (raw != null) {
            for (String s : raw) {
                try {
                    out.add(Long.parseLong(s));
                } catch (NumberFormatException ignore) {
                }
            }
        }
        return out;
    }

    public static void setFilterDialogIds(int account, Set<Long> ids) {
        final HashSet<String> raw = new HashSet<>();
        if (ids != null) {
            for (Long id : ids) {
                if (id != null && id != 0) {
                    raw.add(String.valueOf(id));
                }
            }
        }
        filterPrefs(account).edit().putStringSet("dialogs", raw).apply();
    }

    public static boolean isDialogInFilterSet(int account, long dialogId) {
        return getFilterDialogIds(account).contains(dialogId);
    }

    public static void toggleDialogInFilterSet(int account, long dialogId) {
        if (dialogId == 0) return;
        final HashSet<Long> ids = getFilterDialogIds(account);
        if (!ids.remove(dialogId)) {
            ids.add(dialogId);
        }
        setFilterDialogIds(account, ids);
    }

    /** True if server deletions in {@code dialogId} should be kept locally when keep_deleted is ON. */
    public static boolean shouldSaveForDialog(int account, long dialogId) {
        if (dialogId == 0) {
            return filterMode(account) == MODE_ALL_EXCEPT;
        }
        final boolean inSet = isDialogInFilterSet(account, dialogId);
        return filterMode(account) == MODE_ONLY_SELECTED ? inSet : !inSet;
    }

    /** Quick toggle from a chat's «⋯» menu so the user can include/exclude that specific chat in one tap. */
    public static void setSaveForDialogQuick(int account, long dialogId, boolean shouldSave) {
        if (dialogId == 0) return;
        final int mode = filterMode(account);
        final HashSet<Long> ids = getFilterDialogIds(account);
        if (mode == MODE_ONLY_SELECTED) {
            if (shouldSave) ids.add(dialogId);
            else ids.remove(dialogId);
        } else {
            if (shouldSave) ids.remove(dialogId);
            else ids.add(dialogId);
        }
        setFilterDialogIds(account, ids);
    }

    public static String filterSummary(int account) {
        final int count = getFilterDialogIds(account).size();
        final int mode = filterMode(account);
        if (mode == MODE_ALL_EXCEPT) {
            if (count == 0) {
                return IosgramConfig.t("Все чаты", "All Chats");
            }
            return String.format(Locale.US, IosgramConfig.t("Кроме %d", "Except %d"), count);
        } else {
            if (count == 0) {
                return IosgramConfig.t("Не выбрано", "None Selected");
            }
            return String.format(Locale.US, IosgramConfig.t("Только %d", "Only %d"), count);
        }
    }

    @SuppressWarnings("unchecked")
    private static final HashMap<Long, HashSet<Integer>>[] sets = new HashMap[UserConfig.MAX_ACCOUNT_COUNT];
    @SuppressWarnings("unchecked")
    private static final HashMap<Long, HashSet<Integer>>[] peerSets = new HashMap[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Object lock = new Object();

    private static File dir() {
        final File dir = new File(ApplicationLoader.getFilesDirFixed(), "iosgram_deleted");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return dir;
    }

    private static File file(int account) {
        return new File(dir(), account + ".bin");
    }

    private static File peerFile(int account) {
        return new File(dir(), "peer_" + account + ".bin");
    }

    private static HashMap<Long, HashSet<Integer>> readBinFile(File f) {
        final HashMap<Long, HashSet<Integer>> map = new HashMap<>();
        if (f.exists()) {
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)))) {
                while (in.available() >= 12) {
                    final long key = in.readLong();
                    final int id = in.readInt();
                    HashSet<Integer> s = map.get(key);
                    if (s == null) map.put(key, s = new HashSet<>());
                    s.add(id);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return map;
    }

    private static void rewriteBinFile(File f, HashMap<Long, HashSet<Integer>> map) {
        final File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp, false)))) {
            for (HashMap.Entry<Long, HashSet<Integer>> e : map.entrySet()) {
                final long k = e.getKey();
                final HashSet<Integer> ids = e.getValue();
                if (ids == null) continue;
                for (Integer id : ids) {
                    if (id != null) {
                        out.writeLong(k);
                        out.writeInt(id);
                    }
                }
            }
            out.flush();
            if (!tmp.renameTo(f)) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
                //noinspection ResultOfMethodCallIgnored
                tmp.renameTo(f);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static HashMap<Long, HashSet<Integer>> load(int account) {
        HashMap<Long, HashSet<Integer>> map = sets[account];
        if (map == null) {
            map = readBinFile(file(account));
            sets[account] = map;
        }
        return map;
    }

    private static HashMap<Long, HashSet<Integer>> loadPeer(int account) {
        HashMap<Long, HashSet<Integer>> map = peerSets[account];
        if (map == null) {
            map = readBinFile(peerFile(account));
            peerSets[account] = map;
        }
        return map;
    }

    /** Resolves mid -> uid (dialogId) from messages_v2 for non-channel messages (key == 0). */
    private static HashMap<Integer, Long> resolveDialogIdsFromDb(int account, ArrayList<Integer> mids) {
        final HashMap<Integer, Long> out = new HashMap<>();
        if (mids == null || mids.isEmpty()) return out;
        try {
            final SQLiteDatabase db = MessagesStorage.getInstance(account).getDatabase();
            if (db == null) return out;
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < mids.size(); i++) {
                final Integer id = mids.get(i);
                if (id == null || id <= 0) continue;
                if (sb.length() > 0) sb.append(',');
                sb.append(id.intValue());
            }
            if (sb.length() == 0) return out;
            SQLiteCursor cursor = null;
            try {
                cursor = db.queryFinalized("SELECT mid, uid FROM messages_v2 WHERE mid IN (" + sb + ")");
                while (cursor.next()) {
                    out.put(cursor.intValue(0), cursor.longValue(1));
                }
            } finally {
                if (cursor != null) cursor.dispose();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return out;
    }

    /**
     * Intercepts server deletion updates in MessagesController.processUpdateArray.
     * - Always preserves messages revoked via «Удалить у собеседника» (even if keep_deleted is OFF).
     * - When keep_deleted is ON, preserves messages in dialogs matching shouldSaveForDialog(account, dialogId).
     * Returns the remaining deletions that SHOULD be deleted locally, or null if everything was preserved.
     */
    public static LongSparseArray<ArrayList<Integer>> interceptServerDeletions(int account, LongSparseArray<ArrayList<Integer>> deleted) {
        if (deleted == null || deleted.size() == 0 || account < 0 || account >= sets.length) {
            return deleted;
        }
        final boolean keepEnabled = enabled();
        boolean hasAnyPeerRevoked;
        synchronized (lock) {
            hasAnyPeerRevoked = !loadPeer(account).isEmpty();
        }
        if (!keepEnabled && !hasAnyPeerRevoked) {
            return deleted;
        }

        final boolean hasFilterRestrictions = keepEnabled
            && (filterMode(account) == MODE_ONLY_SELECTED || !getFilterDialogIds(account).isEmpty());

        final LongSparseArray<ArrayList<Integer>> toMarkDeleted = new LongSparseArray<>();
        final LongSparseArray<ArrayList<Integer>> remainingToDelete = new LongSparseArray<>();

        for (int a = 0; a < deleted.size(); a++) {
            final long rawKey = deleted.keyAt(a);
            final long absKey = Math.abs(rawKey);
            final ArrayList<Integer> ids = deleted.valueAt(a);
            if (ids == null || ids.isEmpty()) continue;

            HashMap<Integer, Long> midToDialog = null;
            if (absKey == 0 && keepEnabled && hasFilterRestrictions) {
                midToDialog = resolveDialogIdsFromDb(account, ids);
            }

            for (int i = 0; i < ids.size(); i++) {
                final Integer midObj = ids.get(i);
                if (midObj == null) continue;
                final int mid = midObj;

                boolean peerRevoked;
                synchronized (lock) {
                    final HashSet<Integer> ps = loadPeer(account).get(absKey);
                    peerRevoked = ps != null && ps.contains(mid);
                }
                if (peerRevoked) {
                    // Self-initiated «delete for peer only»: keep local message intact without «удалено» peer-delete tag
                    continue;
                }

                boolean saveThis = false;
                if (keepEnabled) {
                    if (!hasFilterRestrictions) {
                        saveThis = true;
                    } else if (absKey != 0) {
                        saveThis = shouldSaveForDialog(account, -absKey);
                    } else {
                        final Long resolvedDid = midToDialog != null ? midToDialog.get(mid) : null;
                        saveThis = resolvedDid != null
                            ? shouldSaveForDialog(account, resolvedDid)
                            : (filterMode(account) == MODE_ALL_EXCEPT);
                    }
                }

                if (saveThis) {
                    ArrayList<Integer> kept = toMarkDeleted.get(rawKey);
                    if (kept == null) toMarkDeleted.put(rawKey, kept = new ArrayList<>());
                    kept.add(mid);
                } else {
                    ArrayList<Integer> rem = remainingToDelete.get(rawKey);
                    if (rem == null) remainingToDelete.put(rawKey, rem = new ArrayList<>());
                    rem.add(mid);
                }
            }
        }

        if (toMarkDeleted.size() > 0) {
            mark(account, toMarkDeleted);
            clearPhantomUnreadForKeptDeletions(account, toMarkDeleted);
        }
        return remainingToDelete.size() > 0 ? remainingToDelete : null;
    }

    /** 32d FORK-06: decrement unread_count for incoming unread messages kept locally instead of deleted. */
    private static void clearPhantomUnreadForKeptDeletions(int account, LongSparseArray<ArrayList<Integer>> kept) {
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            try {
                final SQLiteDatabase db = storage.getDatabase();
                if (db == null) return;
                final HashMap<Long, Integer> decByDialog = new HashMap<>();
                for (int a = 0; a < kept.size(); a++) {
                    final long rawKey = kept.keyAt(a);
                    final long absKey = Math.abs(rawKey);
                    final ArrayList<Integer> ids = kept.valueAt(a);
                    if (ids == null || ids.isEmpty()) continue;
                    for (int i = 0; i < ids.size(); i++) {
                        final int mid = ids.get(i);
                        long queryMid = absKey != 0 ? (mid | (absKey << 32)) : mid;
                        SQLiteCursor c = null;
                        try {
                            c = db.queryFinalized("SELECT uid, read_state, out FROM messages_v2 WHERE mid = " + queryMid + " LIMIT 1");
                            if (c.next()) {
                                final long did = c.longValue(0);
                                final int readState = c.intValue(1);
                                final int out = c.intValue(2);
                                if (out == 0 && (readState & 1) == 0) {
                                    decByDialog.put(did, (decByDialog.containsKey(did) ? decByDialog.get(did) : 0) + 1);
                                }
                            }
                        } finally {
                            if (c != null) c.dispose();
                        }
                    }
                }
                if (decByDialog.isEmpty()) return;
                for (java.util.Map.Entry<Long, Integer> e : decByDialog.entrySet()) {
                    final long did = e.getKey();
                    final int dec = e.getValue();
                    db.executeFast("UPDATE dialogs SET unread_count = MAX(0, unread_count - " + dec + ") WHERE did = " + did).stepThis().dispose();
                }
                AndroidUtilities.runOnUIThread(() -> {
                    final MessagesController mc = MessagesController.getInstance(account);
                    for (java.util.Map.Entry<Long, Integer> e : decByDialog.entrySet()) {
                        final TLGen_Dialog dlg = mc.dialogs_dict.get(e.getKey());
                        if (dlg != null && dlg.unread_count > 0) {
                            dlg.unread_count = Math.max(0, dlg.unread_count - e.getValue());
                        }
                    }
                    NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload);
                });
            } catch (Throwable ignore) {
            }
        });
    }

    /** Remembers the server deletions (key 0 or -channelDialogId as MessagesController keeps them) and redraws. */
    public static void mark(int account, LongSparseArray<ArrayList<Integer>> deleted) {
        if (account < 0 || account >= sets.length || deleted == null) return;
        final ArrayList<long[]> added = new ArrayList<>();
        synchronized (lock) {
            final HashMap<Long, HashSet<Integer>> map = load(account);
            for (int a = 0; a < deleted.size(); a++) {
                final long key = Math.abs(deleted.keyAt(a)); // MessagesController: -channelId for channels
                final ArrayList<Integer> ids = deleted.valueAt(a);
                if (ids == null) continue;
                HashSet<Integer> s = map.get(key);
                if (s == null) map.put(key, s = new HashSet<>());
                for (Integer id : ids) {
                    if (id != null && s.add(id)) added.add(new long[]{key, id});
                }
            }
        }
        if (added.isEmpty()) return;
        Utilities.globalQueue.postRunnable(() -> {
            synchronized (lock) {
                try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file(account), true)))) {
                    for (long[] e : added) {
                        out.writeLong(e[0]);
                        out.writeInt((int) e[1]);
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        });
        AndroidUtilities.runOnUIThread(() -> NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.iosgramDeletedMarked));
    }

    /**
     * User Req #4: Revokes messages on the server for the peer/everyone while keeping them locally on this device.
     */
    public static void revokeForPeerOnly(int account, long dialogId, ArrayList<Integer> messageIds) {
        if (account < 0 || account >= sets.length || messageIds == null || messageIds.isEmpty()) {
            return;
        }
        final ArrayList<Integer> positiveIds = new ArrayList<>();
        for (Integer id : messageIds) {
            if (id != null && id > 0) {
                positiveIds.add(id);
            }
        }
        if (positiveIds.isEmpty()) {
            return;
        }
        final TLGen_Chat chat = dialogId < 0 ? MessagesController.getInstance(account).getChat(-dialogId) : null;
        final boolean isChannel = ChatObject.isChannel(chat);
        final long key = isChannel ? chat.id : 0L;

        final ArrayList<long[]> added = new ArrayList<>();
        synchronized (lock) {
            final HashMap<Long, HashSet<Integer>> pMap = loadPeer(account);
            HashSet<Integer> s = pMap.get(key);
            if (s == null) pMap.put(key, s = new HashSet<>());
            for (Integer id : positiveIds) {
                if (s.add(id)) {
                    added.add(new long[]{key, id});
                }
            }
        }
        if (!added.isEmpty()) {
            Utilities.globalQueue.postRunnable(() -> {
                synchronized (lock) {
                    try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(peerFile(account), true)))) {
                        for (long[] e : added) {
                            out.writeLong(e[0]);
                            out.writeInt((int) e[1]);
                        }
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                }
            });
        }

        if (isChannel) {
            final TLMethod_channels_deleteMessages req = new TLMethod_channels_deleteMessages();
            req.channel = MessagesController.getInstance(account).getInputChannel(chat.id);
            req.id.addAll(positiveIds);
            ConnectionsManager.getInstance(account).sendRequest((org.telegram.tgnet.TLMethod<?>) req, (response, error) -> {});
        } else {
            final TLMethod_messages_deleteMessages req = new TLMethod_messages_deleteMessages();
            req.revoke = true;
            req.id.addAll(positiveIds);
            ConnectionsManager.getInstance(account).sendRequest((org.telegram.tgnet.TLMethod<?>) req, (response, error) -> {
                if (response instanceof TLGen_messages_AffectedMessages) {
                    final TLGen_messages_AffectedMessages res = (TLGen_messages_AffectedMessages) response;
                    MessagesController.getInstance(account).processNewDifferenceParams(-1, res.pts, -1, res.pts_count);
                }
            });
        }

        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.iosgramDeletedMarked);
            NotificationCenter.getInstance(account).postNotificationName(
                NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_MESSAGE_TEXT);
        });
    }

    /** D4: removes local marks when the user explicitly deletes a message locally on this device. */
    public static void unmarkLocalDelete(int account, long dialogId, ArrayList<Integer> ids) {
        if (account < 0 || account >= sets.length || ids == null || ids.isEmpty()) return;
        final TLGen_Chat chat = dialogId < 0 ? MessagesController.getInstance(account).getChat(-dialogId) : null;
        final long key = ChatObject.isChannel(chat) ? chat.id : 0L;
        boolean changedMain = false;
        boolean changedPeer = false;
        synchronized (lock) {
            final HashSet<Integer> s1 = load(account).get(key);
            if (s1 != null) {
                for (Integer id : ids) {
                    if (id != null && s1.remove(id)) changedMain = true;
                }
            }
            final HashSet<Integer> s2 = loadPeer(account).get(key);
            if (s2 != null) {
                for (Integer id : ids) {
                    if (id != null && s2.remove(id)) changedPeer = true;
                }
            }
        }
        final boolean rewriteMain = changedMain;
        final boolean rewritePeer = changedPeer;
        if (rewriteMain || rewritePeer) {
            Utilities.globalQueue.postRunnable(() -> {
                synchronized (lock) {
                    if (rewriteMain) rewriteBinFile(file(account), load(account));
                    if (rewritePeer) rewriteBinFile(peerFile(account), loadPeer(account));
                }
            });
        }
    }

    public static boolean isDeleted(MessageObject mo) {
        if (mo == null || mo.messageOwner == null || mo.getId() <= 0 || mo.scheduled) return false;
        final int account = mo.currentAccount;
        if (account < 0 || account >= sets.length) return false;
        final long key = mo.messageOwner.peer_id != null && mo.messageOwner.peer_id.channel_id != 0 ? mo.messageOwner.peer_id.channel_id : 0;
        synchronized (lock) {
            final HashMap<Long, HashSet<Integer>> map = load(account);
            if (map.isEmpty()) return false;
            final HashSet<Integer> s = map.get(key);
            return s != null && s.contains(mo.getId());
        }
    }

    public static boolean isPeerRevoked(MessageObject mo) {
        if (mo == null || mo.messageOwner == null || mo.getId() <= 0 || mo.scheduled) return false;
        final int account = mo.currentAccount;
        if (account < 0 || account >= peerSets.length) return false;
        final long key = mo.messageOwner.peer_id != null && mo.messageOwner.peer_id.channel_id != 0 ? mo.messageOwner.peer_id.channel_id : 0;
        synchronized (lock) {
            final HashMap<Long, HashSet<Integer>> map = loadPeer(account);
            if (map.isEmpty()) return false;
            final HashSet<Integer> s = map.get(key);
            return s != null && s.contains(mo.getId());
        }
    }

    public static boolean hasDataForAccount(int account) {
        if (account < 0 || account >= sets.length) return false;
        return file(account).exists() || peerFile(account).exists();
    }

    public static void clearForAccount(int account) {
        if (account < 0 || account >= sets.length) return;
        synchronized (lock) {
            sets[account] = null;
            peerSets[account] = null;
            //noinspection ResultOfMethodCallIgnored
            file(account).delete();
            //noinspection ResultOfMethodCallIgnored
            peerFile(account).delete();
        }
        filterPrefs(account).edit().clear().apply();
    }

    /** «Очистить» in the features screen: forget the marks (the kept messages stay in the chats). */
    public static void clearMarks() {
        synchronized (lock) {
            for (int a = 0; a < sets.length; a++) {
                sets[a] = null;
                peerSets[a] = null;
                //noinspection ResultOfMethodCallIgnored
                file(a).delete();
                //noinspection ResultOfMethodCallIgnored
                peerFile(a).delete();
            }
        }
    }
}
