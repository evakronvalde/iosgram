package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * F4.2 (base): liked tracks ♥. A track is identified by its document id; the entry keeps a link to the message
 * (account, dialog, message id) and the tags so «Моя музыка» (30e) can list it even when the message is not loaded.
 * Stored on this device only (prefs «iosgram_music»), corruption-safe: a broken value is dropped, never crashes.
 */
public final class IosgramMusicLikes {

    private IosgramMusicLikes() {
    }

    public static class Entry {
        public long documentId;
        public int account;
        public long dialogId;
        public int messageId;
        public String title, performer;
        public int duration;
        public long likedAt;

        JSONObject toJson() throws Exception {
            final JSONObject o = new JSONObject();
            o.put("doc", documentId);
            o.put("a", account);
            o.put("d", dialogId);
            o.put("m", messageId);
            o.put("t", title == null ? "" : title);
            o.put("p", performer == null ? "" : performer);
            o.put("dur", duration);
            o.put("ts", likedAt);
            return o;
        }

        static Entry fromJson(JSONObject o) {
            final Entry e = new Entry();
            e.documentId = o.optLong("doc");
            e.account = o.optInt("a");
            e.dialogId = o.optLong("d");
            e.messageId = o.optInt("m");
            e.title = o.optString("t", "");
            e.performer = o.optString("p", "");
            e.duration = o.optInt("dur");
            e.likedAt = o.optLong("ts");
            return e.documentId != 0 ? e : null;
        }
    }

    public interface Listener {
        void onLikesChanged();
    }

    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private static LinkedHashMap<Long, Entry> entries;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_music", Context.MODE_PRIVATE);
    }

    private static synchronized LinkedHashMap<Long, Entry> load() {
        if (entries == null) {
            entries = new LinkedHashMap<>();
            try {
                final JSONArray arr = new JSONArray(prefs().getString("likes", "[]"));
                for (int i = 0; i < arr.length(); i++) {
                    try {
                        final Entry e = Entry.fromJson(arr.getJSONObject(i));
                        if (e != null) entries.put(e.documentId, e);
                    } catch (Exception ignore) {
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return entries;
    }

    private static synchronized void save() {
        try {
            final JSONArray arr = new JSONArray();
            for (Entry e : load().values()) arr.put(e.toJson());
            prefs().edit().putString("likes", arr.toString()).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static void addListener(Listener l) {
        listeners.addIfAbsent(l);
    }

    public static void removeListener(Listener l) {
        listeners.remove(l);
    }

    private static long docId(MessageObject mo) {
        final TLRPC.Document d = mo != null ? mo.getDocument() : null;
        return d != null ? d.id : 0;
    }

    public static synchronized boolean isLiked(MessageObject mo) {
        final long id = docId(mo);
        return id != 0 && load().containsKey(id);
    }

    /** @return the new state */
    public static boolean toggle(MessageObject mo) {
        final long id = docId(mo);
        if (id == 0) return false;
        final boolean liked;
        synchronized (IosgramMusicLikes.class) {
            final LinkedHashMap<Long, Entry> map = load();
            if (map.containsKey(id)) {
                map.remove(id);
                liked = false;
            } else {
                final Entry e = new Entry();
                e.documentId = id;
                e.account = mo.currentAccount;
                e.dialogId = mo.getDialogId();
                e.messageId = mo.getId();
                e.title = mo.getMusicTitle();
                e.performer = mo.getMusicAuthor();
                e.duration = (int) mo.getDuration();
                e.likedAt = System.currentTimeMillis() / 1000L;
                map.put(id, e);
                liked = true;
            }
            save();
        }
        if (liked) {
            // F4.2: a liked track goes to «Моя музыка» (even from a chat that is not in the local database)
            IosgramMusicLibrary.get(mo.currentAccount).addMessageObject(mo);
        }
        for (Listener l : listeners) l.onLikesChanged();
        return liked;
    }

    public static synchronized ArrayList<Entry> all() {
        return new ArrayList<>(load().values());
    }
}
