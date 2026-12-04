package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramMusicLikes {
    private static LinkedHashMap<Long, Entry> entries;
    private static final CopyOnWriteArrayList<Listener> listeners = null;

    public static class Entry {
        public int account;
        public long dialogId;
        public long documentId;
        public int duration;
        public long likedAt;
        public int messageId;
        public String performer;
        public String title;

        public Entry() {
        }

        JSONObject toJson() throws Exception {
            JSONObject r0 = new JSONObject();
            r0.put("doc", this.documentId);
            r0.put("a", this.account);
            r0.put("d", this.dialogId);
            r0.put("m", this.messageId);
            String r1 = this.title;
            String r2 = "";
            if (r1 != null) goto L5;
            r1 = "";
        L5:
            r0.put("t", r1);
            String r3 = this.performer;
            if (r3 == null) goto L8;
            r2 = r3;
        L8:
            r0.put("p", r2);
            r0.put("dur", this.duration);
            r0.put("ts", this.likedAt);
            return r0;
        }

        static Entry fromJson(JSONObject r5) {
            Entry r0 = new Entry();
            r0.documentId = r5.optLong("doc");
            r0.account = r5.optInt("a");
            r0.dialogId = r5.optLong("d");
            r0.messageId = r5.optInt("m");
            r0.title = r5.optString("t", "");
            r0.performer = r5.optString("p", "");
            r0.duration = r5.optInt("dur");
            r0.likedAt = r5.optLong("ts");
            if (r0.documentId == 0) goto L5;
            return r0;
        L5:
            return null;
        }
    }

    public interface Listener {
        void onLikesChanged();
    }

    private IosgramMusicLikes() {
    }

    static {
        listeners = new CopyOnWriteArrayList();
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_music", 0);
    }

    private static synchronized LinkedHashMap<Long, Entry> load() {
        monitor-enter(IosgramMusicLikes.class);
    L21:
        th = move-exception;
        throw th;
    L5:
        if (entries != null) goto L16;
        entries = new LinkedHashMap();     // Catch: Throwable -> L21
        JSONArray r1 = new JSONArray(prefs().getString("likes", "[]"));     // Catch: Throwable -> L14
        int r2 = 0;
    L9:
        if (r2 >= r1.length()) goto L16;
        Entry r3 = Entry.fromJson(r1.getJSONObject(r2));     // Catch: Exception -> L23 Throwable -> L14
        if (r3 == null) goto L13;
        entries.put(Long.valueOf(r3.documentId), r3);     // Catch: Exception -> L23 Throwable -> L14
    L13:
        r2 = r2 + 1;
    L14:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L21
    L16:
        LinkedHashMap<Long, Entry> r4 = entries;     // Catch: Throwable -> L21
        monitor-exit(IosgramMusicLikes.class);
        return r4;
    }

    private static synchronized void save() {
        monitor-enter(IosgramMusicLikes.class);
        JSONArray r1 = new JSONArray();     // Catch: Throwable -> L10
        Iterator<Entry> r2 = load().values().iterator();     // Catch: Throwable -> L10
    L6:
        if (r2.hasNext() == false) goto L8;
        r1.put(r2.next().toJson());     // Catch: Throwable -> L10
        goto L6
    L8:
        prefs().edit().putString("likes", r1.toString()).apply();     // Catch: Throwable -> L10
    L12:
        monitor-exit(IosgramMusicLikes.class);
        return;
    L10:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L16
    L16:
        th = move-exception;
        throw th;
    }

    public static void addListener(Listener r1) {
        listeners.addIfAbsent(r1);
    }

    public static void removeListener(Listener r1) {
        listeners.remove(r1);
    }

    private static long docId(MessageObject r2) {
        if (r2 == null) goto L4;
        TLRPC.Document r3 = r2.getDocument();
    L5:
        if (r3 != null) goto L7;
        return 0;
    L7:
        return r3.id;
    L4:
        r3 = null;
        goto L5
    }

    public static synchronized boolean isLiked(MessageObject r5) {
        monitor-enter(IosgramMusicLikes.class);
        long r1 = docId(r5);     // Catch: Throwable -> L14
        if (r1 == 0) goto L9;
        if (load().containsKey(Long.valueOf(r1)) == false) goto L9;
        boolean r6 = true;
    L10:
        monitor-exit(IosgramMusicLikes.class);
        return r6;
    L9:
        r6 = false;
    L14:
        th = move-exception;
        throw th;
    }

    public static boolean toggle(MessageObject r9) {
        long r0 = docId(r9);
        boolean r3 = false;
        if (r0 != 0) goto L6;
        return false;
    L6:
        monitor-enter(IosgramMusicLikes.class);
        LinkedHashMap<Long, Entry> r4 = load();     // Catch: Throwable -> L22
        if (r4.containsKey(Long.valueOf(r0)) == false) goto L10;
        r4.remove(Long.valueOf(r0));     // Catch: Throwable -> L22
    L11:
        save();     // Catch: Throwable -> L22
        monitor-exit(IosgramMusicLikes.class);     // Catch: Throwable -> L22
        if (r3 == false) goto L15;
        IosgramMusicLibrary.get(r9.currentAccount).addMessageObject(r9);
    L15:
        Iterator<Listener> r10 = listeners.iterator();
    L17:
        if (r10.hasNext() == false) goto L19;
        r10.next().onLikesChanged();
        goto L17
    L19:
        return r3;
    L10:
        Entry r5 = new Entry();     // Catch: Throwable -> L22
        r5.documentId = r0;     // Catch: Throwable -> L22
        r5.account = r9.currentAccount;     // Catch: Throwable -> L22
        r5.dialogId = r9.getDialogId();     // Catch: Throwable -> L22
        r5.messageId = r9.getId();     // Catch: Throwable -> L22
        r5.title = r9.getMusicTitle();     // Catch: Throwable -> L22
        r5.performer = r9.getMusicAuthor();     // Catch: Throwable -> L22
        r5.duration = (int) r9.getDuration();     // Catch: Throwable -> L22
        r5.likedAt = System.currentTimeMillis() / 1000;     // Catch: Throwable -> L22
        r4.put(Long.valueOf(r0), r5);     // Catch: Throwable -> L22
        r3 = true;
    L22:
        th = move-exception;
        throw th;
    }

    public static synchronized ArrayList<Entry> all() {
        monitor-enter(IosgramMusicLikes.class);
        ArrayList<Entry> r1 = new ArrayList(load().values());     // Catch: Throwable -> L9
        monitor-exit(IosgramMusicLikes.class);
        return r1;
    L9:
        th = move-exception;
        throw th;
    }
}
