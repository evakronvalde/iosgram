package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.media.MediaMetadataRetriever;
import android.text.TextUtils;
import android.util.LruCache;
import java.util.Objects;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.SQLite.SQLiteCursor;
import org.telegram.SQLite.SQLiteDatabase;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC.TL_error;
import org.telegram.ui.ios.IosColorTokens;

public final class IosgramMusicLibrary {
    public static final int PINK = -381624;
    private static final int SERVER_PAGES = 8;
    private final int account;
    private int freeReqs;
    private int gen;
    private long lastRefresh;
    public String lastSearchError;
    private boolean loaded;
    private boolean loading;
    private boolean onlineAlbumsLoaded;
    private boolean onlineAlbumsRunning;
    private boolean playedLoaded;
    private boolean refreshing;
    private int scanServerReq;
    private int searchGen;
    private int searchPostsReq;
    private int searchReq;
    private static final DispatchQueue QUEUE = new DispatchQueue("iosgramMusic");
    private static final IosgramMusicLibrary[] instances = new IosgramMusicLibrary[5];
    private static final Pattern FEAT_BRACKETS = Pattern.compile("[\\(\\[]\\s*(feat|ft|featuring|при уч|prod)\\b.*?([\\)\\]]|$)");
    private static final Pattern FEAT_TAIL = Pattern.compile("\\s(feat\\.?|ft\\.|featuring|при участии)\\s.*$");
    private static final Pattern BRACKETS = Pattern.compile("[(\\[].*?[)\\]]");
    private static final HashMap<String, String> ARTIST_KEYS = new HashMap<>();
    private static final HashMap<String, String> NORM_NAMES = new HashMap<>();
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final LinkedHashMap<Long, Track> tracks = new LinkedHashMap<>();
    private final HashMap<Long, String> albumTags = new HashMap<>();
    private final HashMap<Long, Integer> trackNumTags = new HashMap<>();
    private final HashMap<Long, AudioTags> audioTags = new HashMap<>();
    private final HashSet<Long> removed = new HashSet<>();
    private final ArrayList<Playlist> playlists = new ArrayList<>();
    private final ArrayList<MessageObject> pending = new ArrayList<>();
    private long indexStamp = Long.MIN_VALUE;
    private long albumsStamp = Long.MIN_VALUE;
    private ArrayList<Track> cSongs = new ArrayList<>();
    private ArrayList<String> cArtists = new ArrayList<>();
    private final HashMap<String, ArrayList<Track>> cByArtist = new HashMap<>();
    private ArrayList<Album> cAlbums = new ArrayList<>();
    private final ArrayList<Long> played = new ArrayList<>();
    private final HashMap<Long, Integer> playCounts = new HashMap<>();
    private Runnable searchTimeout = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda5
        @Override // java.lang.Runnable
        public final void run() {
            IosgramMusicLibrary.lambda_new_10();
        }
    };
    private final HashSet<Long> downloadedDocs = new HashSet<>();
    private final HashMap<Long, String> onlineAlbums = new HashMap<>();

    public static final class Album {
        public String artist;
        public int date;
        public String key;
        public String title;
        public final ArrayList<Track> tracks = new ArrayList<>();
    }

    public interface Listener {
        void onLibraryChanged();
    }

    public static final class Playlist {
        public long created;
        public final ArrayList<Long> docs = new ArrayList<>();
        public long id;
        public String name;
    }

    static void lambda_new_10() {
    }

    private static char latinLook(char c) {
        if (c == 1105) {
            return (char) 1077;
        }
        return c;
    }

    public static final class AudioTags {
        public String album;
        public String albumArtist;
        public String artist;
        public String compilation;
        public String composer;
        public int discNum;
        public String genre;
        public int numTracks;
        public boolean scanned;
        public String title;
        public int trackNum;
        public String writer;
        public String year;
    }

    public static final class Track {
        private static final LruCache<String, MessageObject> MO_CACHE = new LruCache<>(256);
        public int account;
        public String album;
        public String albumArtist;
        public String artist;
        public String compilation;
        public String composer;
        public int discNum;
        public String genre;
        public int numTracks;
        public String writer;
        public byte[] botCallbackData;
        public boolean botFetching;
        public int botMenuMsgId;
        public long botPeerId;
        public String botUsername;
        public int date;
        public long dialogId;
        public long docId;
        public double duration;
        public long groupedId;
        public boolean mediaExists;
        public TLRPC.Message messageOwner;
        public int msgId;
        public boolean safLocal;
        public boolean nativeProvider;
        public String providerId;
        public String providerBadge;
        public boolean isPreview;
        public int previewDurationSec;
        public String title;
        public int trackNum;
        public String year;

        public boolean isBotCallbackTrack() {
            return (this.messageOwner != null || this.botCallbackData == null || this.botPeerId == 0 || this.botMenuMsgId == 0) ? false : true;
        }

        public MessageObject mo() {
            if (this.messageOwner == null) {
                return null;
            }
            String str = this.account + ":" + this.docId + ":" + this.msgId;
            LruCache<String, MessageObject> lruCache = MO_CACHE;
            synchronized (lruCache) {
                MessageObject messageObject = lruCache.get(str);
                if (messageObject != null) {
                    return messageObject;
                }
                try {
                    MessageObject messageObject2 = new MessageObject(this.account, this.messageOwner, false, false);
                    synchronized (lruCache) {
                        lruCache.put(str, messageObject2);
                    }
                    return messageObject2;
                } catch (Throwable unused) {
                    return null;
                }
            }
        }

        public void setTransientMo(MessageObject messageObject) {
            if (messageObject == null) {
                return;
            }
            this.account = messageObject.currentAccount;
            this.messageOwner = messageObject.messageOwner;
            this.dialogId = messageObject.getDialogId();
            this.msgId = messageObject.getId();
            this.duration = messageObject.getDuration();
            this.mediaExists = messageObject.mediaExists;
            if (this.docId == 0 && messageObject.getDocument() != null) {
                this.docId = messageObject.getDocument().id;
            }
            String str = this.account + ":" + this.docId + ":" + this.msgId;
            LruCache<String, MessageObject> lruCache = MO_CACHE;
            synchronized (lruCache) {
                lruCache.put(str, messageObject);
            }
        }

        public static void clearMoCache() {
            LruCache<String, MessageObject> lruCache = MO_CACHE;
            synchronized (lruCache) {
                lruCache.evictAll();
            }
        }

        public String albumArtistOrArtist() {
            return !TextUtils.isEmpty(this.albumArtist) ? this.albumArtist : artistOrUnknown();
        }

        public String artistOrUnknown() {
            return TextUtils.isEmpty(this.artist) ? IosgramConfig.t("Неизвестный артист", "Unknown Artist") : this.artist;
        }
    }

    public static void trimMemory() {
        Track.clearMoCache();
    }

    public static IosgramMusicLibrary get(int i) {
        IosgramMusicLibrary iosgramMusicLibrary;
        IosgramMusicLibrary[] iosgramMusicLibraryArr = instances;
        IosgramMusicLibrary iosgramMusicLibrary2 = iosgramMusicLibraryArr[i];
        if (iosgramMusicLibrary2 != null) {
            return iosgramMusicLibrary2;
        }
        synchronized (IosgramMusicLibrary.class) {
            iosgramMusicLibrary = iosgramMusicLibraryArr[i];
            if (iosgramMusicLibrary == null) {
                iosgramMusicLibrary = new IosgramMusicLibrary(i);
                iosgramMusicLibraryArr[i] = iosgramMusicLibrary;
            }
        }
        return iosgramMusicLibrary;
    }

    private IosgramMusicLibrary(int i) {
        this.account = i;
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_music", 0);
    }

    private File cacheFile() {
        return new File(ApplicationLoader.getFilesDirFixed(), "iosgram_music_" + this.account + ".dat");
    }

    private File tagsFile() {
        return new File(ApplicationLoader.getFilesDirFixed(), "iosgram_music_tags.json");
    }

    public void addListener(Listener listener) {
        this.listeners.addIfAbsent(listener);
    }

    public void removeListener(Listener listener) {
        this.listeners.remove(listener);
    }

    private void notifyChanged() {
        this.gen++;
        Iterator<Listener> it = this.listeners.iterator();
        while (it.hasNext()) {
            it.next().onLibraryChanged();
        }
    }

    private long stamp() {
        long size = (((long) this.gen) * 1000003) + ((long) this.removed.size());
        for (Track track : this.tracks.values()) {
            if (visible(track)) {
                size = (size * 31) + track.docId;
            }
        }
        return size;
    }

    private void ensureIndex() {
        long jStamp = stamp();
        if (jStamp == this.indexStamp) {
            return;
        }
        this.indexStamp = jStamp;
        ArrayList<Track> arrayList = new ArrayList<>();
        for (Track track : this.tracks.values()) {
            if (visible(track)) {
                arrayList.add(track);
            }
        }
        Collections.sort(arrayList, new Comparator() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda22
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return IosgramMusicLibrary.compareText(((IosgramMusicLibrary.Track) obj).title, ((IosgramMusicLibrary.Track) obj2).title);
            }
        });
        this.cSongs = arrayList;
        this.cByArtist.clear();
        HashMap map = new HashMap();
        for (Track track2 : arrayList) {
            String strTrim = track2.artistOrUnknown().trim();
            String strArtistKey = artistKey(strTrim);
            ArrayList<Track> arrayList2 = this.cByArtist.get(strArtistKey);
            if (arrayList2 == null) {
                HashMap<String, ArrayList<Track>> map2 = this.cByArtist;
                ArrayList<Track> arrayList3 = new ArrayList<>();
                map2.put(strArtistKey, arrayList3);
                arrayList2 = arrayList3;
            }
            arrayList2.add(track2);
            HashMap map3 = (HashMap) map.get(strArtistKey);
            if (map3 == null) {
                map3 = new HashMap();
                map.put(strArtistKey, map3);
            }
            Integer num = (Integer) map3.get(strTrim);
            int iIntValue = 1;
            if (num != null) {
                iIntValue = 1 + num.intValue();
            }
            map3.put(strTrim, Integer.valueOf(iIntValue));
        }
        ArrayList<String> arrayList4 = new ArrayList<>(map.size());
        Iterator it = map.values().iterator();
        while (it.hasNext()) {
            String str = null;
            int iIntValue2 = -1;
            for (Object entryObj : ((HashMap) it.next()).entrySet()) { Map.Entry entry = (Map.Entry) entryObj;
                if (((Integer) entry.getValue()).intValue() > iIntValue2 || (((Integer) entry.getValue()).intValue() == iIntValue2 && str != null && ((String) entry.getKey()).length() < str.length())) {
                    str = (String) entry.getKey();
                    iIntValue2 = ((Integer) entry.getValue()).intValue();
                }
            }
            if (str != null) {
                arrayList4.add(str);
            }
        }
        Collections.sort(arrayList4, new Comparator() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda23
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return IosgramMusicLibrary.compareText((String) obj, (String) obj2);
            }
        });
        this.cArtists = arrayList4;
    }

    public boolean isLoaded() {
        return this.loaded;
    }

    public boolean isRefreshing() {
        return this.refreshing || this.loading;
    }

    public void load() {
        if (this.loaded) {
            refresh(false);
        } else {
            if (this.loading) {
                return;
            }
            this.loading = true;
            QUEUE.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda10
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramMusicLibrary.this.lambda_load_2();
                }
            });
        }
    }

        public void lambda_load_2() {
        ArrayList<TLRPC.Message> cache = readCache();
        final ArrayList arrayList = new ArrayList(cache.size());
        Iterator<TLRPC.Message> it = cache.iterator();
        while (it.hasNext()) {
            Track trackBuildDto = buildDto(this.account, it.next());
            if (trackBuildDto != null) {
                arrayList.add(trackBuildDto);
            }
        }
        final HashMap<Long, AudioTags> tags = readTags();
        final HashSet hashSet = new HashSet();
        final ArrayList<Playlist> playlists = readPlaylists();
        try {
            JSONArray jSONArray = new JSONArray(prefs().getString("removed_" + this.account, "[]"));
            for (int i = 0; i < jSONArray.length(); i++) {
                hashSet.add(Long.valueOf(jSONArray.optLong(i)));
            }
        } catch (Throwable unused) {
        }
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda36
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_load_1(tags, hashSet, playlists, arrayList);
            }
        });
    }

        public void lambda_load_1(HashMap<Long, AudioTags> tags, HashSet hashSet, ArrayList arrayList, ArrayList arrayList2) {
        this.audioTags.putAll(tags);
        for (Map.Entry<Long, AudioTags> entry : tags.entrySet()) {
            AudioTags audio = entry.getValue();
            if (audio == null) continue;
            this.albumTags.put(entry.getKey(), TextUtils.isEmpty(audio.album) ? "" : audio.album);
            if (audio.trackNum > 0) this.trackNumTags.put(entry.getKey(), audio.trackNum);
        }
        this.removed.addAll(hashSet);
        this.playlists.clear();
        this.playlists.addAll(arrayList);
        Iterator it = arrayList2.iterator();
        while (it.hasNext()) {
            addPreparedDto((Track) it.next(), false);
        }
        syncSafEntriesInternal();
        syncNativeProviderEntriesInternal();
        this.loading = false;
        this.loaded = true;
        if (!this.pending.isEmpty()) {
            for (MessageObject messageObject : this.pending) {
                this.removed.remove(Long.valueOf(messageObject.getDocument().id));
                addMessage(messageObject.messageOwner, true);
            }
            this.pending.clear();
            saveRemoved();
            saveCacheAsync();
        }
        notifyChanged();
        scanTags();
        refresh(true);
    }

    private boolean visible(Track track) {
        if (track == null || this.removed.contains(Long.valueOf(track.docId))) {
            return false;
        }
        return track.safLocal || track.nativeProvider || !IosgramHiddenChats.isHidden(this.account, track.dialogId);
    }

    public ArrayList<Track> songs() {
        ensureIndex();
        return new ArrayList<>(this.cSongs);
    }

    public ArrayList<Track> recentlyAdded(int i) {
        ArrayList<Track> arrayList = new ArrayList<>();
        for (Track track : this.tracks.values()) {
            if (visible(track)) {
                arrayList.add(track);
            }
        }
        Collections.sort(arrayList, new Comparator() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda25
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return Integer.compare(((IosgramMusicLibrary.Track) obj2).date, ((IosgramMusicLibrary.Track) obj).date);
            }
        });
        return arrayList.size() > i ? new ArrayList<>(arrayList.subList(0, i)) : arrayList;
    }

    private void ensurePlayed() {
        if (this.playedLoaded) {
            return;
        }
        this.playedLoaded = true;
        try {
            JSONArray jSONArray = new JSONArray(prefs().getString("played_" + this.account, "[]"));
            for (int i = 0; i < jSONArray.length(); i++) {
                this.played.add(Long.valueOf(jSONArray.optLong(i)));
            }
        } catch (Throwable unused) {
        }
        try {
            JSONObject jSONObject = new JSONObject(prefs().getString("play_counts_" + this.account, "{}"));
            Iterator<String> itKeys = jSONObject.keys();
            while (itKeys.hasNext()) {
                String next = itKeys.next();
                this.playCounts.put(Long.valueOf(Long.parseLong(next)), Integer.valueOf(jSONObject.optInt(next, 0)));
            }
        } catch (Throwable unused2) {
        }
    }

    public int playCount(long j) {
        ensurePlayed();
        Integer num = this.playCounts.get(Long.valueOf(j));
        if (num != null) {
            return num.intValue();
        }
        return 0;
    }

    /**
     * Метаданные трека для «Итогов года»: {исполнитель, название, жанр}.
     * Только чтение уже известных локальных тегов и атрибутов документа —
     * файл не скачивается, сеть не используется.
     */
    public String[] yearReviewTags(long docId) {
        if (docId == 0) return null;
        final HashMap<Long, AudioTags> tags = this.audioTags;
        final AudioTags t = tags != null ? tags.get(Long.valueOf(docId)) : null;
        String artist = t != null ? t.artist : null;
        String title = t != null ? t.title : null;
        String genre = t != null ? t.genre : null;
        if (TextUtils.isEmpty(artist) || TextUtils.isEmpty(title)) {
            final Track tr = this.tracks.get(Long.valueOf(docId));
            if (tr != null) {
                if (TextUtils.isEmpty(artist)) artist = tr.artist;
                if (TextUtils.isEmpty(title)) title = tr.title;
                if (TextUtils.isEmpty(genre)) genre = tr.genre;
            }
        }
        if (TextUtils.isEmpty(artist) && TextUtils.isEmpty(title) && TextUtils.isEmpty(genre)) return null;
        return new String[]{artist == null ? "" : artist, title == null ? "" : title,
            genre == null ? "" : genre};
    }

    /**
     * Локальные прослушивания для «Итогов года»: docId → сколько раз включали в плеере iOSgram.
     * Часы и даты прослушиваний не сохраняются, поэтому по месяцам они не раскладываются.
     */
    public java.util.Map<Long, Integer> yearReviewPlayCounts() {
        ensurePlayed();
        return new java.util.HashMap<>(this.playCounts);
    }

    /**
     * Жанр рядом с уже известными исполнителем/названием: используется, когда Telegram
     * не хранит жанр в документе, но локальные теги файла его знают.
     */
    public String yearReviewGenre(long docId) {
        final String[] tags = yearReviewTags(docId);
        return tags != null ? tags[2] : "";
    }

    public static void notePlayed(final MessageObject messageObject) {
        if (messageObject != null) {
            try {
                if (!messageObject.isMusic() || messageObject.getDocument() == null || DialogObject.isEncryptedDialog(messageObject.getDialogId())) {
                    return;
                }
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda26
                    @Override // java.lang.Runnable
                    public final void run() {
                        MessageObject messageObject2 = messageObject;
                        IosgramMusicLibrary.get(messageObject2.currentAccount).onPlayed(messageObject2);
                    }
                });
            } catch (Throwable th) {
                FileLog.e(th);
            }
        }
    }

        public void onPlayed(MessageObject messageObject) {
        ensurePlayed();
        long j = messageObject.getDocument().id;
        this.played.remove(Long.valueOf(j));
        this.played.add(0, Long.valueOf(j));
        while (this.played.size() > 60) {
            ArrayList<Long> arrayList = this.played;
            arrayList.remove(arrayList.size() - 1);
        }
        this.playCounts.put(Long.valueOf(j), Integer.valueOf(playCount(j) + 1));
        // Месяц прослушивания — для хронологии вкуса в «Итогах года» (только локально).
        try {
            ensurePlayMonths();
            final java.util.Calendar nowCal = java.util.Calendar.getInstance();
            final int month = nowCal.get(java.util.Calendar.MONTH);
            final int year = nowCal.get(java.util.Calendar.YEAR);
            final String mpKey = year + ":" + month;
            final HashMap<Integer, Integer> byMonth = this.playMonths.get(Long.valueOf(j));
            final HashMap<Integer, Integer> bucket = byMonth != null ? byMonth : new HashMap<>();
            final Integer prev = bucket.get(month);
            bucket.put(month, prev == null ? 1 : prev + 1);
            this.playMonths.put(Long.valueOf(j), bucket);
            savePlayMonthsAsync();
        } catch (Throwable ignore) {
        }
        JSONArray jSONArray = new JSONArray();
        Iterator<Long> it = this.played.iterator();
        while (it.hasNext()) {
            jSONArray.put(it.next());
        }
        JSONObject jSONObject = new JSONObject();
        try {
            for (Map.Entry<Long, Integer> entry : this.playCounts.entrySet()) {
                jSONObject.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        } catch (Throwable unused) {
        }
        prefs().edit().putString("played_" + this.account, jSONArray.toString()).putString("play_counts_" + this.account, jSONObject.toString()).apply();
        if (this.loaded && j > 0 && !this.tracks.containsKey(Long.valueOf(j)) && !this.removed.contains(Long.valueOf(j)) && addMessage(messageObject.messageOwner, false)) {
            saveCacheAsync();
        }
        notifyChanged();
    }

    public ArrayList<Track> smartTop25() {
        ensurePlayed();
        ArrayList<Track> arrayList = new ArrayList<>();
        for (Track track : songs()) {
            if (playCount(track.docId) > 0) {
                arrayList.add(track);
            }
        }
        if (arrayList.isEmpty()) {
            arrayList.addAll(recentlyPlayed(25));
            return arrayList;
        }
        Collections.sort(arrayList, new Comparator() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda37
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return IosgramMusicLibrary.this.lambda_smartTop25_5((IosgramMusicLibrary.Track) obj, (IosgramMusicLibrary.Track) obj2);
            }
        });
        return arrayList.size() > 25 ? new ArrayList<>(arrayList.subList(0, 25)) : arrayList;
    }

        public int lambda_smartTop25_5(Track track, Track track2) {
        int iCompare = Integer.compare(playCount(track2.docId), playCount(track.docId));
        return iCompare != 0 ? iCompare : Integer.compare(track2.date, track.date);
    }

    public ArrayList<Track> smartRarelyPlayed(int i) {
        ensurePlayed();
        ArrayList<Track> arrayList = new ArrayList<>();
        for (Track track : songs()) {
            if (playCount(track.docId) <= 1) {
                arrayList.add(track);
            }
        }
        Collections.sort(arrayList, new Comparator() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda28
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return IosgramMusicLibrary.this.lambda_smartRarelyPlayed_6((IosgramMusicLibrary.Track) obj, (IosgramMusicLibrary.Track) obj2);
            }
        });
        return arrayList.size() > i ? new ArrayList<>(arrayList.subList(0, i)) : arrayList;
    }

        public int lambda_smartRarelyPlayed_6(Track track, Track track2) {
        int iCompare = Integer.compare(playCount(track.docId), playCount(track2.docId));
        return iCompare != 0 ? iCompare : Integer.compare(track.date, track2.date);
    }

    public ArrayList<Track> safTracks() {
        ArrayList<Track> arrayList = new ArrayList<>();
        for (Track track : this.tracks.values()) {
            if (track.safLocal && visible(track)) {
                arrayList.add(track);
            }
        }
        Collections.sort(arrayList, new Comparator() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda32
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return IosgramMusicLibrary.compareText(((IosgramMusicLibrary.Track) obj).title, ((IosgramMusicLibrary.Track) obj2).title);
            }
        });
        return arrayList;
    }

    public void syncSafEntries() {
        syncSafEntriesInternal();
        notifyChanged();
    }

    private void syncSafEntriesInternal() {
        Iterator<Map.Entry<Long, Track>> it = this.tracks.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().safLocal) {
                it.remove();
            }
        }
        long clientUserId = UserConfig.getInstance(this.account).getClientUserId();
        for (IosgramSafMusic.SafEntry safEntry : IosgramSafMusic.entries()) {
            TLRPC.TL_message tL_messageBuildSyntheticMessage = IosgramSafMusic.buildSyntheticMessage(safEntry, clientUserId);
            Track track = new Track();
            track.account = this.account;
            track.docId = safEntry.docId;
            track.dialogId = clientUserId;
            track.msgId = tL_messageBuildSyntheticMessage.id;
            track.duration = safEntry.durationSec;
            track.mediaExists = true;
            track.safLocal = true;
            track.messageOwner = tL_messageBuildSyntheticMessage;
            track.title = safEntry.title;
            track.artist = safEntry.artist != null ? safEntry.artist : "";
            track.album = !TextUtils.isEmpty(safEntry.album) ? safEntry.album : null;
            track.trackNum = safEntry.trackNum;
            track.date = safEntry.dateSec;
            applyEdit(track);
            this.tracks.put(Long.valueOf(track.docId), track);
        }
    }

    public void syncNativeProviderEntries() {
        syncNativeProviderEntriesInternal();
        notifyChanged();
    }

    private void syncNativeProviderEntriesInternal() {
        final Iterator<Map.Entry<Long, Track>> it = this.tracks.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().nativeProvider) {
                it.remove();
            }
        }
        final long clientUserId = UserConfig.getInstance(this.account).getClientUserId();
        for (org.telegram.ui.iosgram.music.IosgramMusicTrack mtr : org.telegram.ui.iosgram.music.IosgramMusicProviders.savedTracks()) {
            final TLRPC.TL_message synth = mtr.buildSyntheticMessage(clientUserId);
            final Track track = new Track();
            track.account = this.account;
            track.docId = mtr.ensureDocId();
            track.dialogId = clientUserId;
            track.msgId = synth.id;
            track.duration = Math.max(1, mtr.durationSec);
            track.mediaExists = org.telegram.ui.iosgram.music.IosgramMusicProviders.getCachedAudioFile(track.docId) != null;
            track.nativeProvider = true;
            track.providerId = mtr.providerId;
            track.providerBadge = mtr.providerBadge();
            track.messageOwner = synth;
            track.title = mtr.title;
            track.artist = mtr.artist != null ? mtr.artist : "";
            track.album = !TextUtils.isEmpty(mtr.album) ? mtr.album : null;
            track.trackNum = mtr.trackNum;
            track.date = mtr.addedDateSec;
            applyEdit(track);
            this.tracks.put(Long.valueOf(track.docId), track);
        }
    }

    public static Track buildNativeTrackDto(int account, org.telegram.ui.iosgram.music.IosgramMusicTrack mtr) {
        if (mtr == null) return null;
        final long clientUserId = UserConfig.getInstance(account).getClientUserId();
        final TLRPC.TL_message synth = mtr.buildSyntheticMessage(clientUserId);
        final Track track = new Track();
        track.account = account;
        track.docId = mtr.ensureDocId();
        track.dialogId = clientUserId;
        track.msgId = synth.id;
        track.duration = Math.max(1, mtr.durationSec);
        track.mediaExists = org.telegram.ui.iosgram.music.IosgramMusicProviders.getCachedAudioFile(track.docId) != null;
        track.nativeProvider = true;
        track.providerId = mtr.providerId;
        track.providerBadge = mtr.providerBadge();
        track.isPreview = mtr.isPreview;
        track.previewDurationSec = mtr.previewDurationSec;
        track.messageOwner = synth;
        track.title = mtr.title;
        track.artist = mtr.artist != null ? mtr.artist : "";
        track.album = !TextUtils.isEmpty(mtr.album) ? mtr.album : null;
        track.trackNum = mtr.trackNum;
        track.date = mtr.addedDateSec;
        return track;
    }

    public ArrayList<Track> recentlyPlayed(int i) {
        ensurePlayed();
        ArrayList<Track> arrayList = new ArrayList<>();
        Iterator<Long> it = this.played.iterator();
        while (it.hasNext()) {
            Track track = this.tracks.get(it.next());
            if (visible(track)) {
                arrayList.add(track);
            }
            if (arrayList.size() >= i) {
                break;
            }
        }
        return arrayList;
    }

    public void searchServer(String str, final Utilities.Callback<ArrayList<MessageObject>> callback) {
        ConnectionsManager connectionsManager = ConnectionsManager.getInstance(this.account);
        int i = this.searchReq;
        if (i != 0) {
            connectionsManager.cancelRequest(i, true);
            this.searchReq = 0;
        }
        int i2 = this.searchPostsReq;
        if (i2 != 0) {
            connectionsManager.cancelRequest(i2, true);
            this.searchPostsReq = 0;
        }
        final int i3 = this.searchGen + 1;
        this.searchGen = i3;
        this.lastSearchError = null;
        if (TextUtils.isEmpty(str)) {
            callback.run(new ArrayList());
            return;
        }
        final ArrayList<MessageObject> arrayList = new ArrayList<>();
        final ArrayList<MessageObject> arrayList2 = new ArrayList<>();
        final int[] iArr = {2};
        HashSet<Long> hashSet = new HashSet<>();
        final boolean[] zArr = {false};
        Runnable runnable = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda29
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_searchServer_8(i3, zArr, iArr, arrayList, arrayList2, callback);
            }
        };
        AndroidUtilities.cancelRunOnUIThread(this.searchTimeout);
        Runnable runnable2 = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda30
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_searchServer_9(i3, zArr, arrayList, arrayList2, callback);
            }
        };
        this.searchTimeout = runnable2;
        AndroidUtilities.runOnUIThread(runnable2, 20000L);
        searchGlobalPage(str, i3, 0, new TLRPC.TL_inputPeerEmpty(), 0, 0, arrayList, hashSet, runnable);
        searchPostsPage(str, i3, 0, new TLRPC.TL_inputPeerEmpty(), 0, 0, arrayList2, hashSet, runnable);
    }

        public void lambda_searchServer_8(int i, boolean[] zArr, int[] iArr, ArrayList arrayList, ArrayList arrayList2, Utilities.Callback callback) {
        if (i != this.searchGen || zArr[0]) {
            return;
        }
        int i2 = iArr[0] - 1;
        iArr[0] = i2;
        if (i2 <= 0) {
            zArr[0] = true;
            AndroidUtilities.cancelRunOnUIThread(this.searchTimeout);
            ArrayList arrayList3 = new ArrayList(arrayList);
            arrayList3.addAll(arrayList2);
            callback.run(arrayList3);
        }
    }

        public void lambda_searchServer_9(int i, boolean[] zArr, ArrayList arrayList, ArrayList arrayList2, Utilities.Callback callback) {
        if (i != this.searchGen || zArr[0]) {
            return;
        }
        zArr[0] = true;
        ArrayList arrayList3 = new ArrayList(arrayList);
        arrayList3.addAll(arrayList2);
        if (arrayList3.isEmpty() && this.lastSearchError == null) {
            this.lastSearchError = IosgramConfig.t("сервер не ответил за 20 с (проверьте сеть / прокси)", "no server reply in 20 s (check the network / proxy)");
        }
        callback.run(arrayList3);
    }

    private static TLRPC.InputPeer lastPeer(TLRPC.messages_Messages messages_messages, int i) {
        if (messages_messages.messages.isEmpty()) {
            return new TLRPC.TL_inputPeerEmpty();
        }
        TLRPC.InputPeer inputPeer = MessagesController.getInstance(i).getInputPeer(MessageObject.getDialogId((TLRPC.Message) messages_messages.messages.get(messages_messages.messages.size() - 1)));
        return inputPeer == null ? new TLRPC.TL_inputPeerEmpty() : inputPeer;
    }

    private void searchGlobalPage(final String str, final int i, int i2, TLRPC.InputPeer inputPeer, int i3, final int i4, final ArrayList<MessageObject> arrayList, final HashSet<Long> hashSet, final Runnable runnable) {
        ConnectionsManager connectionsManager = ConnectionsManager.getInstance(this.account);
        TLRPC.TL_messages_searchGlobal tL_messages_searchGlobal = new TLRPC.TL_messages_searchGlobal();
        tL_messages_searchGlobal.filter = new TLRPC.TL_inputMessagesFilterMusic();
        tL_messages_searchGlobal.q = str;
        tL_messages_searchGlobal.limit = 50;
        tL_messages_searchGlobal.offset_rate = i2;
        tL_messages_searchGlobal.offset_peer = inputPeer;
        tL_messages_searchGlobal.offset_id = i3;
        this.searchReq = connectionsManager.sendRequest(tL_messages_searchGlobal, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda21
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                IosgramMusicLibrary.this.lambda_searchGlobalPage_12(i, i4, arrayList, hashSet, str, runnable, tLObject, tLRPC$TL_error);
            }
        });
    }

        public void lambda_searchGlobalPage_12(final int i, final int i2, final ArrayList arrayList, final HashSet hashSet, final String str, final Runnable runnable, final TLObject tLObject, final TLRPC.TL_error tLRPC$TL_error) {
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda7
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_searchGlobalPage_11(i, tLRPC$TL_error, i2, tLObject, arrayList, hashSet, str, runnable);
            }
        });
    }

        public void lambda_searchGlobalPage_11(int i, TLRPC.TL_error tLRPC$TL_error, int i2, TLObject tLObject, ArrayList arrayList, HashSet hashSet, String str, Runnable runnable) {
        this.searchReq = 0;
        if (i != this.searchGen) {
            return;
        }
        if (tLRPC$TL_error != null && i2 == 0) {
            this.lastSearchError = tLRPC$TL_error.text;
        }
        if (tLObject instanceof TLRPC.messages_Messages) {
            TLRPC.messages_Messages messages_messages = (TLRPC.messages_Messages) tLObject;
            collectMusic(messages_messages, arrayList, hashSet);
            if (i2 < 2 && arrayList.size() < 60 && messages_messages.messages.size() >= 20 && messages_messages.next_rate != 0) {
                searchGlobalPage(str, i, messages_messages.next_rate, lastPeer(messages_messages, this.account), ((TLRPC.Message) messages_messages.messages.get(messages_messages.messages.size() - 1)).id, i2 + 1, arrayList, hashSet, runnable);
                return;
            }
        }
        runnable.run();
    }

    private void searchPostsPage(final String str, final int i, int i2, TLRPC.InputPeer inputPeer, int i3, final int i4, final ArrayList<MessageObject> arrayList, final HashSet<Long> hashSet, final Runnable runnable) {
        ConnectionsManager connectionsManager = ConnectionsManager.getInstance(this.account);
        TLRPC.TL_channels_searchPosts tL_channels_searchPosts = new TLRPC.TL_channels_searchPosts();
        tL_channels_searchPosts.flags |= 2;
        tL_channels_searchPosts.query = str;
        tL_channels_searchPosts.limit = 100;
        tL_channels_searchPosts.offset_rate = i2;
        tL_channels_searchPosts.offset_peer = inputPeer;
        tL_channels_searchPosts.offset_id = i3;
        this.searchPostsReq = connectionsManager.sendRequest(tL_channels_searchPosts, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda3
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                IosgramMusicLibrary.this.lambda_searchPostsPage_14(i, i4, str, arrayList, hashSet, runnable, tLObject, tLRPC$TL_error);
            }
        });
    }

        public void lambda_searchPostsPage_14(final int i, final int i2, final String str, final ArrayList arrayList, final HashSet hashSet, final Runnable runnable, final TLObject tLObject, final TLRPC.TL_error tLRPC$TL_error) {
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda17
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_searchPostsPage_13(i, tLRPC$TL_error, i2, str, arrayList, hashSet, runnable, tLObject);
            }
        });
    }

        public void lambda_searchPostsPage_13(int i, TLRPC.TL_error tLRPC$TL_error, int i2, String str, ArrayList arrayList, HashSet hashSet, Runnable runnable, TLObject tLObject) {
        this.searchPostsReq = 0;
        if (i != this.searchGen) {
            return;
        }
        if (tLRPC$TL_error != null && i2 == 0) {
            if (this.lastSearchError == null && tLRPC$TL_error.text != null && (tLRPC$TL_error.text.startsWith("FLOOD") || tLRPC$TL_error.text.contains("AUTH"))) {
                this.lastSearchError = tLRPC$TL_error.text;
            }
            searchPublicFree(str, i, arrayList, hashSet, runnable);
            return;
        }
        if (tLObject instanceof TLRPC.messages_Messages) {
            TLRPC.messages_Messages messages_messages = (TLRPC.messages_Messages) tLObject;
            collectMusic(messages_messages, arrayList, hashSet);
            if (i2 < 3 && arrayList.size() < 40 && !messages_messages.messages.isEmpty() && messages_messages.next_rate != 0) {
                searchPostsPage(str, i, messages_messages.next_rate, lastPeer(messages_messages, this.account), ((TLRPC.Message) messages_messages.messages.get(messages_messages.messages.size() - 1)).id, i2 + 1, arrayList, hashSet, runnable);
                return;
            }
        }
        runnable.run();
    }

    private void searchPublicFree(String str, final int i, final ArrayList<MessageObject> arrayList, final HashSet<Long> hashSet, final Runnable runnable) {
        final ConnectionsManager connectionsManager = ConnectionsManager.getInstance(this.account);
        ArrayList<String> arrayList2 = new ArrayList();
        String strReplaceAll = str.replaceAll("[^\\p{L}\\p{N}_]", "");
        if (strReplaceAll.length() >= 2) {
            arrayList2.add(strReplaceAll);
        }
        for (String str2 : str.split("[^\\p{L}\\p{N}_]+")) {
            if (str2.length() >= 3 && !arrayList2.contains(str2) && arrayList2.size() < 3) {
                arrayList2.add(str2);
            }
        }
        final int[] iArr = {arrayList2.size() + 1};
        final Runnable runnable2 = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda12
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_searchPublicFree_15(i, iArr, runnable);
            }
        };
        for (String str3 : arrayList2) {
            TLRPC.TL_channels_searchPosts tL_channels_searchPosts = new TLRPC.TL_channels_searchPosts();
            tL_channels_searchPosts.flags |= 1;
            tL_channels_searchPosts.hashtag = str3;
            tL_channels_searchPosts.limit = 100;
            tL_channels_searchPosts.offset_peer = new TLRPC.TL_inputPeerEmpty();
            final Runnable runnable3 = runnable2;
            connectionsManager.sendRequest(tL_channels_searchPosts, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda13
                public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                    IosgramMusicLibrary.this.lambda_searchPublicFree_17(i, arrayList, hashSet, runnable3, tLObject, tLRPC$TL_error);
                }
            });
        }
        TLRPC.TL_contacts_search tL_contacts_search = new TLRPC.TL_contacts_search();
        tL_contacts_search.q = str;
        tL_contacts_search.limit = 20;
        connectionsManager.sendRequest(tL_contacts_search, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda14
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                IosgramMusicLibrary.this.lambda_searchPublicFree_21(i, runnable2, connectionsManager, arrayList, hashSet, tLObject, tLRPC$TL_error);
            }
        });
    }

        public void lambda_searchPublicFree_15(int i, int[] iArr, Runnable runnable) {
        if (i == this.searchGen) {
            int i2 = iArr[0] - 1;
            iArr[0] = i2;
            if (i2 == 0) {
                runnable.run();
            }
        }
    }

        public void lambda_searchPublicFree_17(final int i, final ArrayList arrayList, final HashSet hashSet, final Runnable runnable, final TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda6
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_searchPublicFree_16(i, tLObject, arrayList, hashSet, runnable);
            }
        });
    }

        public void lambda_searchPublicFree_16(int i, TLObject tLObject, ArrayList arrayList, HashSet hashSet, Runnable runnable) {
        if (i != this.searchGen) {
            return;
        }
        if (tLObject instanceof TLRPC.messages_Messages) {
            collectMusic((TLRPC.messages_Messages) tLObject, arrayList, hashSet);
        }
        runnable.run();
    }

        public void lambda_searchPublicFree_21(final int i, final Runnable runnable, final ConnectionsManager connectionsManager, final ArrayList arrayList, final HashSet hashSet, final TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda31
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_searchPublicFree_20(i, tLObject, runnable, connectionsManager, arrayList, hashSet);
            }
        });
    }

        public void lambda_searchPublicFree_20(final int i, TLObject tLObject, final Runnable runnable, ConnectionsManager connectionsManager, final ArrayList arrayList, final HashSet hashSet) {
        if (i == this.searchGen) {
            ArrayList<TLRPC.Chat> arrayList2 = new ArrayList();
            if (tLObject instanceof TLRPC.TL_contacts_found) {
                TLRPC.TL_contacts_found tL_contacts_found = (TLRPC.TL_contacts_found) tLObject;
                MessagesController.getInstance(this.account).putChats(tL_contacts_found.chats, false);
                MessagesController.getInstance(this.account).putUsers(tL_contacts_found.users, false);
                for (TLRPC.Chat chat : tL_contacts_found.chats) {
                    if (ChatObject.isChannelAndNotMegaGroup(chat) && arrayList2.size() < 6) {
                        arrayList2.add(chat);
                    }
                }
            }
            if (arrayList2.isEmpty()) {
                runnable.run();
                return;
            }
            final int[] iArr = {arrayList2.size()};
            for (TLRPC.Chat chat2 : arrayList2) {
                TLRPC.TL_messages_search tL_messages_search = new TLRPC.TL_messages_search();
                tL_messages_search.peer = MessagesController.getInputPeer(chat2);
                tL_messages_search.q = "";
                tL_messages_search.filter = new TLRPC.TL_inputMessagesFilterMusic();
                tL_messages_search.limit = 20;
                connectionsManager.sendRequest(tL_messages_search, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda19
                    public final void run(TLObject tLObject2, TLRPC.TL_error tLRPC$TL_error) {
                        IosgramMusicLibrary.this.lambda_searchPublicFree_19(i, arrayList, hashSet, iArr, runnable, tLObject2, tLRPC$TL_error);
                    }
                });
            }
        }
    }

        public void lambda_searchPublicFree_19(final int i, final ArrayList arrayList, final HashSet hashSet, final int[] iArr, final Runnable runnable, final TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda27
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_searchPublicFree_18(i, tLObject, arrayList, hashSet, iArr, runnable);
            }
        });
    }

        public void lambda_searchPublicFree_18(int i, TLObject tLObject, ArrayList arrayList, HashSet hashSet, int[] iArr, Runnable runnable) {
        if (i == this.searchGen) {
            if (tLObject instanceof TLRPC.messages_Messages) {
                collectMusic((TLRPC.messages_Messages) tLObject, arrayList, hashSet);
            }
            int i2 = iArr[0] - 1;
            iArr[0] = i2;
            if (i2 == 0) {
                runnable.run();
            }
        }
    }

    private void collectMusic(TLRPC.messages_Messages messages_messages, ArrayList<MessageObject> arrayList, HashSet<Long> hashSet) {
        MessagesController messagesController = MessagesController.getInstance(this.account);
        messagesController.putUsers(messages_messages.users, false);
        messagesController.putChats(messages_messages.chats, false);
        for (TLRPC.Message message : messages_messages.messages) {
            TLRPC.Document document = MessageObject.getDocument(message);
            if (document != null && MessageObject.isMusicDocument(document) && hashSet.add(Long.valueOf(document.id))) {
                try {
                    arrayList.add(new MessageObject(this.account, message, false, true));
                } catch (Throwable unused) {
                }
            }
        }
    }

    public ArrayList<Track> downloaded() {
        ArrayList<Track> arrayList = new ArrayList<>();
        for (Track track : songs()) {
            if (isDownloaded(track)) {
                arrayList.add(track);
            }
        }
        return arrayList;
    }

    public boolean isDownloaded(Track track) {
        if (track != null) {
            if (track.nativeProvider) {
                return org.telegram.ui.iosgram.music.IosgramMusicProviders.getCachedAudioFile(track.docId) != null;
            }
            return track.safLocal || this.downloadedDocs.contains(Long.valueOf(track.docId)) || track.mediaExists;
        }
        return false;
    }

    private boolean fileExists(Track track) {
        try {
            if (track.safLocal) {
                return true;
            }
            if (track.nativeProvider) {
                return org.telegram.ui.iosgram.music.IosgramMusicProviders.getCachedAudioFile(track.docId) != null;
            }
            if (track.messageOwner == null) {
                return false;
            }
            if (!TextUtils.isEmpty(track.messageOwner.attachPath) && new File(track.messageOwner.attachPath).exists()) {
                return true;
            }
            File pathToMessage = FileLoader.getInstance(this.account).getPathToMessage(track.messageOwner);
            if (pathToMessage != null && pathToMessage.exists()) {
                return true;
            }
        } catch (Throwable unused) {
        }
        return false;
    }

    public ArrayList<Track> liked() {
        Track track;
        ArrayList<Track> arrayList = new ArrayList<>();
        ArrayList<IosgramMusicLikes.Entry> arrayListAll = IosgramMusicLikes.all();
        for (int size = arrayListAll.size() - 1; size >= 0; size--) {
            IosgramMusicLikes.Entry entry = arrayListAll.get(size);
            if (entry.account == this.account && (track = this.tracks.get(Long.valueOf(entry.documentId))) != null && (track.safLocal || track.nativeProvider || !IosgramHiddenChats.isHidden(this.account, track.dialogId))) {
                arrayList.add(track);
            }
        }
        return arrayList;
    }

    public static String artistKey(String str) {
        if (str == null) {
            return "";
        }
        HashMap<String, String> map = ARTIST_KEYS;
        synchronized (map) {
            String str2 = map.get(str);
            if (str2 != null) {
                return str2;
            }
            String strComputeArtistKey = computeArtistKey(str);
            synchronized (map) {
                if (map.size() > 50000) {
                    map.clear();
                }
                map.put(str, strComputeArtistKey);
            }
            return strComputeArtistKey;
        }
    }

    private static String computeArtistKey(String str) {
        String strReplaceAll = FEAT_TAIL.matcher(FEAT_BRACKETS.matcher(Normalizer.normalize(str, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)).replaceAll(" ")).replaceAll(" ");
        StringBuilder sb = new StringBuilder(strReplaceAll.length());
        boolean z = false;
        for (int i = 0; i < strReplaceAll.length(); i++) {
            char cCharAt = strReplaceAll.charAt(i);
            if (Character.isLetterOrDigit(cCharAt)) {
                if (z && sb.length() > 0) {
                    sb.append(' ');
                }
                sb.append(latinLook(cCharAt));
                z = false;
            } else {
                z = true;
            }
        }
        return sb.toString();
    }

    public ArrayList<String> artists() {
        ensureIndex();
        return new ArrayList<>(this.cArtists);
    }

    public ArrayList<Track> songsOf(String str) {
        ensureIndex();
        ArrayList<Track> arrayList = this.cByArtist.get(artistKey(str == null ? "" : str.trim()));
        return arrayList == null ? new ArrayList<>() : new ArrayList<>(arrayList);
    }

    public Track firstSongOf(String str) {
        ensureIndex();
        ArrayList<Track> arrayList = this.cByArtist.get(artistKey(str == null ? "" : str.trim()));
        if (arrayList == null || arrayList.isEmpty()) {
            return null;
        }
        return arrayList.get(0);
    }

    /** 33f #7: a mix for the «Плейлисты по вкусам» carousel. */
    public static final class Mix {
        public final String key, title, subtitle;
        public final ArrayList<Track> tracks;

        Mix(String key, String title, String subtitle, ArrayList<Track> tracks) {
            this.key = key;
            this.title = title;
            this.subtitle = subtitle;
            this.tracks = tracks;
        }
    }

    /**
     * 33f #7: personal mixes from the library — «Микс дня» (play count + likes, reshuffled daily), the top artist's
     * mix, a time-of-day mix and «Редкие находки». Only mixes with at least 4 songs are returned.
     */
    public ArrayList<Mix> mixes() {
        final ArrayList<Mix> out = new ArrayList<>();
        final ArrayList<Track> all = songs();
        if (all.size() < 6) return out;
        final java.util.Calendar cal = java.util.Calendar.getInstance();
        final long daySeed = cal.get(java.util.Calendar.YEAR) * 1000L + cal.get(java.util.Calendar.DAY_OF_YEAR);
        final HashSet<Long> likedIds = new HashSet<>();
        for (Track t : liked()) likedIds.add(t.docId);
        // Mix of the day
        final java.util.Random rnd = new java.util.Random(daySeed);
        final HashMap<Long, Double> w = new HashMap<>();
        for (Track t : all) w.put(t.docId, playCount(t.docId) * 3.0 + (likedIds.contains(t.docId) ? 6 : 0) + rnd.nextDouble() * 8);
        final ArrayList<Track> day = new ArrayList<>(all);
        Collections.sort(day, (a, b) -> Double.compare(w.get(b.docId), w.get(a.docId)));
        out.add(new Mix("mix:day", IosgramConfig.t("Микс дня", "Daily Mix"), IosgramConfig.t("Обновляется каждый день", "Fresh every day"), cap(day, 25)));
        // top artist
        final HashMap<String, Integer> artistScore = new HashMap<>();
        final HashMap<String, String> artistName = new HashMap<>();
        for (Track t : all) {
            if (TextUtils.isEmpty(t.artist)) continue;
            final String k = artistKey(t.artist);
            artistName.put(k, t.artist);
            final Integer c = artistScore.get(k);
            artistScore.put(k, (c == null ? 0 : c) + 1 + playCount(t.docId) * 2 + (likedIds.contains(t.docId) ? 3 : 0));
        }
        String topKey = null;
        int best = 0;
        for (Map.Entry<String, Integer> e : artistScore.entrySet()) {
            if (e.getValue() > best) {
                best = e.getValue();
                topKey = e.getKey();
            }
        }
        if (topKey != null) {
            final ArrayList<Track> am = new ArrayList<>();
            for (Track t : all) if (!TextUtils.isEmpty(t.artist) && topKey.equals(artistKey(t.artist))) am.add(t);
            Collections.shuffle(am, new java.util.Random(daySeed + 1));
            if (am.size() >= 4) {
                out.add(new Mix("mix:artist", artistName.get(topKey), IosgramConfig.t("Ваш топ-исполнитель", "Your top artist"), cap(am, 30)));
            }
        }
        // time of day
        final int hour = cal.get(java.util.Calendar.HOUR_OF_DAY);
        final boolean evening = hour >= 18 || hour < 5;
        final ArrayList<Track> tod = new ArrayList<>();
        for (Track t : all) {
            final double d = t.duration;
            if (d <= 0 || (evening ? d >= 200 : d < 240)) tod.add(t);
        }
        Collections.shuffle(tod, new java.util.Random(daySeed + (evening ? 2 : 3)));
        if (tod.size() >= 4) {
            out.add(new Mix("mix:tod", evening ? IosgramConfig.t("Вечерний микс", "Evening Mix") : IosgramConfig.t("Дневной микс", "Daytime Mix"),
                evening ? IosgramConfig.t("Спокойнее и длиннее", "Calmer, longer songs") : IosgramConfig.t("Бодрые короткие треки", "Short and upbeat"), cap(tod, 25)));
        }
        // rare finds
        final ArrayList<Track> rare = smartRarelyPlayed(60);
        Collections.shuffle(rare, new java.util.Random(daySeed + 4));
        if (rare.size() >= 4) {
            out.add(new Mix("mix:rare", IosgramConfig.t("Редкие находки", "Rare Finds"), IosgramConfig.t("Почти не слушали", "Barely played"), cap(rare, 25)));
        }
        return out;
    }

    private static ArrayList<Track> cap(ArrayList<Track> list, int n) {
        return list.size() > n ? new ArrayList<>(list.subList(0, n)) : list;
    }

    public ArrayList<Track> recommendations(int limit) {
        final HashMap<String, Integer> score = new HashMap<>();
        final HashSet<Long> known = new HashSet<>();
        for (Track t : recentlyPlayed(200)) {
            known.add(t.docId);
            final String k = artistKey(t.artistOrUnknown());
            final Integer c = score.get(k);
            score.put(k, (c == null ? 0 : c) + 1);
        }
        for (Track t : liked()) {
            known.add(t.docId);
            final String k = artistKey(t.artistOrUnknown());
            final Integer c = score.get(k);
            score.put(k, (c == null ? 0 : c) + 3);
        }
        final ArrayList<Track> out = new ArrayList<>();
        if (score.isEmpty()) {
            // no history yet: the artists your chats send most often
            final HashMap<String, Integer> counts = new HashMap<>();
            for (Track t : songs()) {
                if (TextUtils.isEmpty(t.artist)) continue;
                final String k = artistKey(t.artist);
                final Integer c = counts.get(k);
                counts.put(k, c == null ? 1 : c + 1);
            }
            final ArrayList<java.util.Map.Entry<String, Integer>> top = new ArrayList<>(counts.entrySet());
            Collections.sort(top, (x, y) -> Integer.compare(y.getValue(), x.getValue()));
            for (int i = 0; i < Math.min(8, top.size()); i++) {
                if (top.get(i).getValue() >= 2) score.put(top.get(i).getKey(), top.get(i).getValue());
            }
            if (score.isEmpty()) {
                // 33f #7: a small library must not leave the shelf empty — newest songs first
                final ArrayList<Track> all = songs();
                Collections.sort(all, (x, y) -> Integer.compare(y.date, x.date));
                for (Track t : all) {
                    out.add(t);
                    if (out.size() >= Math.min(limit, 12)) break;
                }
                return all.size() >= 4 ? out : new ArrayList<>();
            }
        }
        final ArrayList<Track> pool = new ArrayList<>();
        for (Track t : songs()) {
            if (known.contains(t.docId) || TextUtils.isEmpty(t.artist)) continue;
            if (score.containsKey(artistKey(t.artist))) pool.add(t);
        }
        // the best-scored artists first, newest songs first inside; at most 3 songs per artist so it stays varied
        Collections.sort(pool, (a, b) -> {
            final int sa = score.get(artistKey(a.artist)), sb = score.get(artistKey(b.artist));
            if (sa != sb) return Integer.compare(sb, sa);
            return Integer.compare(b.date, a.date);
        });
        final HashMap<String, Integer> per = new HashMap<>();
        for (Track t : pool) {
            final String k = artistKey(t.artist);
            final Integer c = per.get(k);
            if (c != null && c >= 3) continue;
            per.put(k, c == null ? 1 : c + 1);
            out.add(t);
            if (out.size() >= limit) break;
        }
        return out;
    }


    private void applyEdit(Track track) {
        IosgramMusicEdits.Edit edit = IosgramMusicEdits.get(track.docId);
        if (edit == null) {
            track.albumArtist = null;
            return;
        }
        if (!TextUtils.isEmpty(edit.title)) {
            track.title = edit.title;
        }
        if (edit.artist != null) {
            track.artist = edit.artist;
        }
        if (edit.album != null) {
            track.album = edit.album.isEmpty() ? null : edit.album;
        }
        track.albumArtist = edit.albumArtist;
        if (edit.ungroup) {
            track.groupedId = 0L;
        }
    }

    public void editsChanged() {
        for (Track track : this.tracks.values()) {
            if (!track.safLocal && !track.nativeProvider && track.messageOwner != null) {
                TLRPC.Document document = MessageObject.getDocument(track.messageOwner);
                if (document != null) {
                    track.title = extractTitle(document, track.messageOwner);
                    track.artist = extractArtist(document);
                }
                String str = this.albumTags.get(Long.valueOf(track.docId));
                if (str == null || str.isEmpty()) {
                    str = null;
                }
                track.album = str;
                track.groupedId = track.messageOwner.grouped_id;
            }
            applyEdit(track);
        }
        notifyChanged();
    }

    private String albumOf(Track track) {
        if (TextUtils.isEmpty(track.album)) {
            return null;
        }
        String strNormName = normName(track.album);
        if (strNormName.isEmpty()) {
            return null;
        }
        if (!strNormName.equals(normName(track.albumArtistOrArtist())) && !strNormName.equals(normName(track.artist))) {
            return track.album;
        }
        if (track.groupedId != 0 || IosgramMusicEdits.get(track.docId) != null) {
            return track.album;
        }
        int i = 0;
        for (Track track2 : this.tracks.values()) {
            if (!TextUtils.isEmpty(track2.album) && strNormName.equals(normName(track2.album)) && (i = i + 1) >= 2) {
                return track.album;
            }
        }
        return null;
    }

    public ArrayList<Album> albums() {
        loadOnlineAlbums();
        long jStamp = (stamp() * 31) + ((long) this.onlineAlbums.size());
        if (jStamp != this.albumsStamp) {
            this.albumsStamp = jStamp;
            this.cAlbums = mergeSameTitle(computeAlbums());
        }
        return new ArrayList<>(this.cAlbums);
    }

    public static String titleKey(String str) {
        return "t:" + normName(str);
    }

    private static ArrayList<Album> mergeSameTitle(ArrayList<Album> arrayList) {
        String strT = IosgramConfig.t("Неизвестный альбом", "Unknown Album");
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        ArrayList<Album> arrayList2 = new ArrayList<>();
        Iterator<Album> it = arrayList.iterator();
        while (true) {
            String str = "__unknown__";
            if (!it.hasNext()) {
                break;
            }
            Album next = it.next();
            if (!TextUtils.isEmpty(next.title) && !strT.equals(next.title)) {
                str = normName(next.title) + "|" + artistKey(next.artist);
            }
            ArrayList arrayList3 = (ArrayList) linkedHashMap.get(str);
            if (arrayList3 == null) {
                arrayList3 = new ArrayList();
                linkedHashMap.put(str, arrayList3);
            }
            arrayList3.add(next);
        }
        for (Object entryObj : linkedHashMap.entrySet()) { Map.Entry entry = (Map.Entry) entryObj;
            ArrayList<Album> arrayList4 = (ArrayList) entry.getValue();
            boolean zEquals = "__unknown__".equals(entry.getKey());
            int iIntValue = 0;
            if (arrayList4.size() == 1 && !zEquals) {
                arrayList2.add((Album) arrayList4.get(0));
            } else {
                Album album = new Album();
                album.key = zEquals ? "t:__unknown__" : "a:" + ((String) entry.getKey());
                album.title = zEquals ? strT : ((Album) arrayList4.get(0)).title;
                HashSet hashSet = new HashSet();
                HashMap map = new HashMap();
                HashMap map2 = new HashMap();
                for (Album album2 : arrayList4) {
                    album.date = Math.max(album.date, album2.date);
                    for (Track track : album2.tracks) {
                        if (hashSet.add(Long.valueOf(track.docId))) {
                            album.tracks.add(track);
                            String strArtistKey = artistKey(track.albumArtistOrArtist());
                            Integer num = (Integer) map.get(strArtistKey);
                            map.put(strArtistKey, Integer.valueOf(num == null ? 1 : num.intValue() + 1));
                            if (!map2.containsKey(strArtistKey)) {
                                map2.put(strArtistKey, track.albumArtistOrArtist());
                            }
                        }
                    }
                }
                String str2 = null;
                for (Object entry2Obj : map.entrySet()) { Map.Entry entry2 = (Map.Entry) entry2Obj;
                    if (((Integer) entry2.getValue()).intValue() > iIntValue) {
                        iIntValue = ((Integer) entry2.getValue()).intValue();
                        str2 = (String) entry2.getKey();
                    }
                }
                album.artist = (str2 == null || (map.size() != 1 && (iIntValue << 1) <= album.tracks.size())) ? IosgramConfig.t("Разные артисты", "Various Artists") : (String) map2.get(str2);
                Collections.sort(album.tracks, new Comparator() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda34
                    @Override // java.util.Comparator
                    public final int compare(Object obj, Object obj2) {
                        return Integer.compare(((IosgramMusicLibrary.Track) obj).msgId, ((IosgramMusicLibrary.Track) obj2).msgId);
                    }
                });
                arrayList2.add(album);
            }
        }
        Collections.sort(arrayList2, new Comparator() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda35
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return IosgramMusicLibrary.compareText(((IosgramMusicLibrary.Album) obj).title, ((IosgramMusicLibrary.Album) obj2).title);
            }
        });
        return arrayList2;
    }

        private ArrayList<Album> computeAlbums() {
        String strMakeAlbumKey;
        String strAlbumOf;
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        HashMap map = new HashMap();
        Iterator<Track> it = this.tracks.values().iterator();
        while (true) {
            if (!it.hasNext()) {
                break;
            }
            Track next = it.next();
            if (visible(next) && next.groupedId != 0) {
                Integer num = (Integer) map.get(Long.valueOf(next.groupedId));
                map.put(Long.valueOf(next.groupedId), Integer.valueOf(num != null ? 1 + num.intValue() : 1));
            }
        }
        HashMap map2 = new HashMap();
        HashMap map3 = new HashMap();
        HashMap map4 = new HashMap();
        for (Track track : this.tracks.values()) {
            if (visible(track) && track.groupedId != 0) {
                if (!TextUtils.isEmpty(albumOf(track)) && !map2.containsKey(Long.valueOf(track.groupedId))) {
                    map2.put(Long.valueOf(track.groupedId), makeAlbumKey(albumOf(track), track.albumArtistOrArtist()));
                    map3.put(Long.valueOf(track.groupedId), albumOf(track));
                }
                HashMap map5 = (HashMap) map4.get(Long.valueOf(track.groupedId));
                if (map5 == null) {
                    Long lValueOf = Long.valueOf(track.groupedId);
                    HashMap map6 = new HashMap();
                    map4.put(lValueOf, map6);
                    map5 = map6;
                }
                String strArtistKey = artistKey(track.albumArtistOrArtist());
                Integer num2 = (Integer) map5.get(strArtistKey);
                map5.put(strArtistKey, Integer.valueOf(num2 == null ? 1 : num2.intValue() + 1));
                if (!map3.containsKey(Long.valueOf(track.groupedId))) {
                    String str = this.onlineAlbums.get(Long.valueOf(track.groupedId));
                    if (!TextUtils.isEmpty(str)) {
                        map3.put(Long.valueOf(track.groupedId), str);
                    }
                }
            }
        }
        for (Track track2 : this.tracks.values()) {
            if (visible(track2)) {
                if (track2.groupedId != 0 && map2.containsKey(Long.valueOf(track2.groupedId))) {
                    strMakeAlbumKey = (String) map2.get(Long.valueOf(track2.groupedId));
                    strAlbumOf = (String) map3.get(Long.valueOf(track2.groupedId));
                } else if (!TextUtils.isEmpty(albumOf(track2))) {
                    strMakeAlbumKey = makeAlbumKey(albumOf(track2), track2.albumArtistOrArtist());
                    strAlbumOf = albumOf(track2);
                } else if (track2.groupedId != 0) {
                    Integer num3 = (Integer) map.get(Long.valueOf(track2.groupedId));
                    HashMap map7 = (HashMap) map4.get(Long.valueOf(track2.groupedId));
                    int iMax = 0;
                    if (map7 != null) {
                        Iterator it2 = map7.values().iterator();
                        while (it2.hasNext()) {
                            iMax = Math.max(iMax, ((Integer) it2.next()).intValue());
                        }
                    }
                    if (num3 == null || num3.intValue() < 2 || iMax * 10 < num3.intValue() * 6) {
                        strMakeAlbumKey = null;
                        strAlbumOf = null;
                    } else {
                        strMakeAlbumKey = "g:" + track2.groupedId;
                        strAlbumOf = (String) map3.get(Long.valueOf(track2.groupedId));
                    }
                } else {
                    strMakeAlbumKey = null;
                    strAlbumOf = null;
                }
                if (strMakeAlbumKey != null) {
                    Album album = (Album) linkedHashMap.get(strMakeAlbumKey);
                    if (album == null) {
                        album = new Album();
                        album.key = strMakeAlbumKey;
                        album.title = strAlbumOf;
                        album.artist = track2.albumArtistOrArtist();
                        linkedHashMap.put(strMakeAlbumKey, album);
                    }
                    if (album.title == null && strAlbumOf != null) {
                        album.title = strAlbumOf;
                    }
                    album.tracks.add(track2);
                    album.date = Math.max(album.date, track2.date);
                }
            }
        }
        ArrayList<Album> arrayList = new ArrayList<>((Collection<? extends Album>) linkedHashMap.values());
        for (Album album2 : arrayList) {
            if (album2.title == null) {
                for (Track track3 : album2.tracks) {
                    if (!TextUtils.isEmpty(albumOf(track3))) {
                        album2.title = albumOf(track3);
                        break;
                    }
                }
                if (album2.title == null) {
                    album2.title = IosgramConfig.t("Неизвестный альбом", "Unknown Album");
                }
            }
            Collections.sort(album2.tracks, new Comparator() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda40
                @Override // java.util.Comparator
                public final int compare(Object obj, Object obj2) {
                    return IosgramMusicLibrary.compareAlbumTracks((IosgramMusicLibrary.Track) obj, (IosgramMusicLibrary.Track) obj2);
                }
            });
        }
        Collections.sort(arrayList, new Comparator() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda41
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return IosgramMusicLibrary.compareText(((IosgramMusicLibrary.Album) obj).title, ((IosgramMusicLibrary.Album) obj2).title);
            }
        });
        return arrayList;
    }

    public static String makeAlbumKey(String str, String str2) {
        StringBuilder sb = new StringBuilder("a:");
        sb.append(str == null ? "" : str.trim().toLowerCase(Locale.ROOT));
        sb.append("|");
        sb.append(artistKey(str2));
        return sb.toString();
    }

        public static int compareAlbumTracks(Track track, Track track2) {
        if (track.trackNum > 0 && track2.trackNum > 0 && track.trackNum != track2.trackNum) {
            return Integer.compare(track.trackNum, track2.trackNum);
        }
        if ((track.trackNum > 0) != (track2.trackNum > 0)) {
            return track.trackNum > 0 ? -1 : 1;
        }
        return Integer.compare(track.msgId, track2.msgId);
    }

    public Album album(String str) {
        if (str == null) {
            return null;
        }
        ArrayList<Album> arrayListAlbums = albums();
        for (Album album : arrayListAlbums) {
            if (album.key.equals(str)) {
                return album;
            }
        }
        if (str.startsWith("a:")) {
            int iLastIndexOf = str.lastIndexOf(IosColorTokens.chat_message_incoming_bubble_withWallpaper_reactionInactiveForeground);
            str = iLastIndexOf > 2 ? str.substring(2, iLastIndexOf) : str.substring(2);
        } else if (str.startsWith("t:")) {
            str = str.substring(2);
        }
        String strTitleKey = titleKey(str);
        String strNormName = normName(str);
        for (Album album2 : arrayListAlbums) {
            if (album2.key.equals(strTitleKey) || (!strNormName.isEmpty() && strNormName.equals(normName(album2.title)))) {
                return album2;
            }
        }
        return null;
    }

    public Track track(long j) {
        return this.tracks.get(Long.valueOf(j));
    }

    public int count() {
        Iterator<Track> it = this.tracks.values().iterator();
        int i = 0;
        while (it.hasNext()) {
            if (visible(it.next())) {
                i++;
            }
        }
        return i;
    }

    public void addMessageObject(MessageObject messageObject) {
        if (messageObject == null || !messageObject.isMusic() || messageObject.getDocument() == null) {
            return;
        }
        final String attach = messageObject.messageOwner != null ? messageObject.messageOwner.attachPath : null;
        if (org.telegram.ui.iosgram.music.IosgramMusicTrack.isMusicUri(attach)) {
            final org.telegram.ui.iosgram.music.IosgramMusicTrack mtr =
                org.telegram.ui.iosgram.music.IosgramMusicProviders.findTrackByUri(attach);
            if (mtr != null) {
                this.removed.remove(Long.valueOf(mtr.ensureDocId()));
                saveRemoved();
                org.telegram.ui.iosgram.music.IosgramMusicProviders.saveTrackToLibrary(mtr);
                syncNativeProviderEntriesInternal();
                notifyChanged();
            }
            return;
        }
        if (messageObject.getId() >= 0 || DialogObject.isEncryptedDialog(messageObject.getDialogId())) {
            if (!this.loaded) {
                this.pending.add(messageObject);
                load();
                return;
            }
            this.removed.remove(Long.valueOf(messageObject.getDocument().id));
            saveRemoved();
            if (addMessage(messageObject.messageOwner, true)) {
                saveCacheAsync();
                notifyChanged();
            }
        }
    }

    public void remove(Track track) {
        this.removed.add(Long.valueOf(track.docId));
        saveRemoved();
        notifyChanged();
    }

    public void removeAll(List<Track> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        Iterator<Track> it = list.iterator();
        while (it.hasNext()) {
            this.removed.add(Long.valueOf(it.next().docId));
        }
        saveRemoved();
        notifyChanged();
    }

    public static ArrayList<MessageObject> messages(ArrayList<Track> arrayList) {
        ArrayList<MessageObject> arrayList2 = new ArrayList<>(arrayList.size());
        Iterator<Track> it = arrayList.iterator();
        while (it.hasNext()) {
            Track next = it.next();
            MessageObject messageObjectMo = next != null ? next.mo() : null;
            if (messageObjectMo != null) {
                arrayList2.add(messageObjectMo);
            }
        }
        return arrayList2;
    }

    public static int compareText(String str, String str2) {
        if (str == null) {
            str = "";
        }
        if (str2 == null) {
            str2 = "";
        }
        boolean z = false;
        boolean z2 = !str.isEmpty() && Character.isLetter(str.charAt(0));
        if (!str2.isEmpty() && Character.isLetter(str2.charAt(0))) {
            z = true;
        }
        if (z2 != z) {
            return z2 ? -1 : 1;
        }
        return str.compareToIgnoreCase(str2);
    }

    public ArrayList<Playlist> playlists() {
        return new ArrayList<>(this.playlists);
    }

    public Playlist playlist(long j) {
        for (Playlist playlist : this.playlists) {
            if (playlist.id == j) {
                return playlist;
            }
        }
        return null;
    }

    public ArrayList<Track> tracksOf(Playlist playlist) {
        ArrayList<Track> arrayList = new ArrayList<>();
        if (playlist != null) {
            Iterator<Long> it = playlist.docs.iterator();
            while (it.hasNext()) {
                Track track = this.tracks.get(it.next());
                if (track != null && (track.safLocal || track.nativeProvider || !IosgramHiddenChats.isHidden(this.account, track.dialogId))) {
                    arrayList.add(track);
                }
            }
        }
        return arrayList;
    }

    public Playlist createPlaylist(String str) {
        Playlist playlist = new Playlist();
        playlist.id = System.currentTimeMillis();
        playlist.name = str;
        playlist.created = playlist.id / 1000;
        this.playlists.add(0, playlist);
        savePlaylists();
        notifyChanged();
        return playlist;
    }

    public void renamePlaylist(Playlist playlist, String str) {
        playlist.name = str;
        savePlaylists();
        notifyChanged();
    }

    public void deletePlaylist(Playlist playlist) {
        this.playlists.remove(playlist);
        savePlaylists();
        notifyChanged();
    }

    public boolean addToPlaylist(Playlist playlist, MessageObject messageObject) {
        if (playlist == null || messageObject == null || messageObject.getDocument() == null) {
            return false;
        }
        addMessageObject(messageObject);
        long j = messageObject.getDocument().id;
        if (playlist.docs.contains(Long.valueOf(j))) {
            return false;
        }
        playlist.docs.add(Long.valueOf(j));
        savePlaylists();
        notifyChanged();
        return true;
    }

    public void removeFromPlaylist(Playlist playlist, long j) {
        playlist.docs.remove(Long.valueOf(j));
        savePlaylists();
        notifyChanged();
    }

    public void movePlaylistTrack(Playlist playlist, int i, int i2) {
        if (playlist != null) {
            ArrayList<Track> arrayListTracksOf = tracksOf(playlist);
            if (i < 0 || i2 < 0 || i >= arrayListTracksOf.size() || i2 >= arrayListTracksOf.size() || i == i2) {
                return;
            }
            long j = arrayListTracksOf.get(i).docId;
            long j2 = arrayListTracksOf.get(i2).docId;
            int iIndexOf = playlist.docs.indexOf(Long.valueOf(j));
            int iIndexOf2 = playlist.docs.indexOf(Long.valueOf(j2));
            if (iIndexOf < 0 || iIndexOf2 < 0) {
                return;
            }
            playlist.docs.remove(iIndexOf);
            int iIndexOf3 = playlist.docs.indexOf(Long.valueOf(j2));
            if (iIndexOf3 < 0) {
                playlist.docs.add(Long.valueOf(j));
            } else {
                ArrayList<Long> arrayList = playlist.docs;
                if (i < i2) {
                    iIndexOf3++;
                }
                arrayList.add(iIndexOf3, Long.valueOf(j));
            }
            savePlaylists();
        }
    }

    private ArrayList<Playlist> readPlaylists() {
        ArrayList<Playlist> arrayList = new ArrayList<>();
        try {
            JSONArray jSONArray = new JSONArray(prefs().getString("playlists_" + this.account, "[]"));
            for (int i = 0; i < jSONArray.length(); i++) {
                try {
                    JSONObject jSONObject = jSONArray.getJSONObject(i);
                    Playlist playlist = new Playlist();
                    playlist.id = jSONObject.optLong("id");
                    playlist.name = jSONObject.optString("n", "");
                    playlist.created = jSONObject.optLong("c");
                    JSONArray jSONArrayOptJSONArray = jSONObject.optJSONArray("d");
                    if (jSONArrayOptJSONArray != null) {
                        for (int i2 = 0; i2 < jSONArrayOptJSONArray.length(); i2++) {
                            playlist.docs.add(Long.valueOf(jSONArrayOptJSONArray.optLong(i2)));
                        }
                    }
                    if (playlist.id != 0) {
                        arrayList.add(playlist);
                    }
                } catch (Throwable unused) {
                }
            }
        } catch (Throwable th) {
            FileLog.e(th);
        }
        return arrayList;
    }

    private void savePlaylists() {
        try {
            JSONArray jSONArray = new JSONArray();
            for (Playlist playlist : this.playlists) {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("id", playlist.id);
                jSONObject.put("n", playlist.name == null ? "" : playlist.name);
                jSONObject.put("c", playlist.created);
                JSONArray jSONArray2 = new JSONArray();
                Iterator<Long> it = playlist.docs.iterator();
                while (it.hasNext()) {
                    jSONArray2.put(it.next());
                }
                jSONObject.put("d", jSONArray2);
                jSONArray.put(jSONObject);
            }
            prefs().edit().putString("playlists_" + this.account, jSONArray.toString()).apply();
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    private void saveRemoved() {
        JSONArray jSONArray = new JSONArray();
        Iterator<Long> it = this.removed.iterator();
        while (it.hasNext()) {
            jSONArray.put(it.next());
        }
        prefs().edit().putString("removed_" + this.account, jSONArray.toString()).apply();
    }

    private boolean addMessage(TLRPC.Message message, boolean z) {
        TLRPC.Document document;
        Track trackBuildDto;
        if (message == null || message.media == null || (document = MessageObject.getDocument(message)) == null || !MessageObject.isMusicDocument(document)) {
            return false;
        }
        Track track = this.tracks.get(Long.valueOf(document.id));
        if ((track == null || z || track.date < message.date) && (trackBuildDto = buildDto(this.account, message)) != null) {
            return addPreparedDto(trackBuildDto, z);
        }
        return false;
    }

    /** 33g/33h5: moved to {@link IosgramMusicTitles} (MessageObject uses it without loading the library). */
    public static String extractTitle(TLRPC.Document document, TLRPC.Message message) {
        return IosgramMusicTitles.extractTitle(document, message);
    }

    public static boolean isMeaninglessTitle(String s) {
        return IosgramMusicTitles.isMeaninglessTitle(s);
    }

    static String extractTitle(TLRPC.Document document) {
        return IosgramMusicTitles.extractTitle(document, null); // 33h7 (#10): the one name everywhere
    }

    static String extractArtist(TLRPC.Document document) {
        if (document != null && document.attributes != null) {
            for (int i = 0; i < document.attributes.size(); i++) {
                TLRPC.DocumentAttribute documentAttribute = (TLRPC.DocumentAttribute) document.attributes.get(i);
                if ((documentAttribute instanceof TLRPC.TL_documentAttributeAudio) && !TextUtils.isEmpty(documentAttribute.performer)) {
                    String strTrim = documentAttribute.performer.trim();
                    if (!strTrim.equals(LocaleController.getString(R.string.AudioUnknownArtist))) {
                        return strTrim;
                    }
                }
            }
            return "";
        }
        return "";
    }

    static Track buildDto(int i, TLRPC.Message message) {
        TLRPC.Document document;
        Track track = null;
        if (message != null && message.media != null && (document = MessageObject.getDocument(message)) != null && MessageObject.isMusicDocument(document)) {
            track = new Track();
            track.account = i;
            track.docId = document.id;
            track.dialogId = MessageObject.getDialogId(message);
            track.msgId = message.id;
            track.duration = MessageObject.getDocumentDuration(document);
            track.mediaExists = !TextUtils.isEmpty(message.attachPath) && new File(message.attachPath).exists();
            track.messageOwner = message;
            track.title = extractTitle(document, message);
            track.artist = extractArtist(document);
            track.date = message.date;
            track.groupedId = message.grouped_id;
        }
        return track;
    }

    private boolean addPreparedDto(Track track, boolean z) {
        if (track == null || track.docId == 0) {
            return false;
        }
        Track track2 = this.tracks.get(Long.valueOf(track.docId));
        if (track2 != null && !z && track2.date >= track.date) {
            return false;
        }
        if (track2 != null) {
            track.date = Math.min(track2.date, track.date);
        }
        track.album = this.albumTags.get(Long.valueOf(track.docId));
        Integer num = this.trackNumTags.get(Long.valueOf(track.docId));
        if (num != null) {
            track.trackNum = num.intValue();
        }
        applyAudioTags(track);
        applyEdit(track);
        this.tracks.put(Long.valueOf(track.docId), track);
        return true;
    }

    private void applyAudioTags(Track track) {
        AudioTags tags = this.audioTags.get(Long.valueOf(track.docId));
        if (tags == null) return;
        if (!TextUtils.isEmpty(tags.title)) track.title = tags.title;
        if (!TextUtils.isEmpty(tags.artist)) track.artist = tags.artist;
        if (!TextUtils.isEmpty(tags.album)) track.album = tags.album;
        if (!TextUtils.isEmpty(tags.albumArtist)) track.albumArtist = tags.albumArtist;
        if (!TextUtils.isEmpty(tags.year)) track.year = tags.year;
        if (!TextUtils.isEmpty(tags.genre)) track.genre = tags.genre;
        if (!TextUtils.isEmpty(tags.composer)) track.composer = tags.composer;
        if (!TextUtils.isEmpty(tags.writer)) track.writer = tags.writer;
        if (!TextUtils.isEmpty(tags.compilation)) track.compilation = tags.compilation;
        if (tags.trackNum > 0) track.trackNum = tags.trackNum;
        if (tags.discNum > 0) track.discNum = tags.discNum;
        if (tags.numTracks > 0) track.numTracks = tags.numTracks;
    }

    public void refresh(boolean z) {
        if (this.refreshing) {
            if (!z) {
                return;
            }
            if (this.scanServerReq != 0) {
                ConnectionsManager.getInstance(this.account).cancelRequest(this.scanServerReq, true);
                this.scanServerReq = 0;
            }
            this.refreshing = false;
        }
        if (this.loaded) {
            if (z || System.currentTimeMillis() - this.lastRefresh >= 900000) {
                this.refreshing = true;
                this.lastRefresh = System.currentTimeMillis();
                final long clientUserId = UserConfig.getInstance(this.account).getClientUserId();
                MessagesStorage.getInstance(this.account);
                IosgramWalReadPool.postRead(this.account, new IosgramWalReadPool.ReadTask() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda8
                    @Override // org.telegram.ui.iosgram.IosgramWalReadPool.ReadTask
                    public final void run(SQLiteDatabase sQLiteDatabase) throws Exception {
                        IosgramMusicLibrary.this.lambda_refresh_29(clientUserId, sQLiteDatabase);
                    }
                }, new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda9
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramMusicLibrary.this.lambda_refresh_31();
                    }
                });
            }
        }
    }

            public void lambda_refresh_29(long j, SQLiteDatabase sQLiteDatabase) throws Exception {
        NativeByteBuffer nativeByteBufferByteBufferValue;
        final ArrayList arrayList = new ArrayList();
        SQLiteCursor sQLiteCursorQueryFinalized = null;
        try {
            sQLiteCursorQueryFinalized = sQLiteDatabase.queryFinalized("SELECT data, uid FROM media_v4 WHERE type = 4 ORDER BY date DESC LIMIT 5000", new Object[0]);
            while (sQLiteCursorQueryFinalized.next()) {
                long jLongValue = sQLiteCursorQueryFinalized.longValue(1);
                if (!DialogObject.isEncryptedDialog(jLongValue) && (nativeByteBufferByteBufferValue = sQLiteCursorQueryFinalized.byteBufferValue(0)) != null) {
                    TLRPC.Message messageTLdeserialize = TLRPC.Message.TLdeserialize(nativeByteBufferByteBufferValue, nativeByteBufferByteBufferValue.readInt32(false), false);
                    if (messageTLdeserialize != null) {
                        messageTLdeserialize.readAttachPath(nativeByteBufferByteBufferValue, j);
                        messageTLdeserialize.dialog_id = jLongValue;
                        arrayList.add(messageTLdeserialize);
                    }
                    nativeByteBufferByteBufferValue.reuse();
                }
            }
            if (sQLiteCursorQueryFinalized != null) {
                sQLiteCursorQueryFinalized.dispose();
            }
        } catch (Throwable th) {
            try {
                FileLog.e(th);
                if (sQLiteCursorQueryFinalized != null) {
                    sQLiteCursorQueryFinalized.dispose();
                }
            } catch (Throwable th2) {
                if (sQLiteCursorQueryFinalized != null) {
                    sQLiteCursorQueryFinalized.dispose();
                }
                throw th2;
            }
        }
        QUEUE.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda24
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_refresh_28(arrayList);
            }
        });
    }

        public void lambda_refresh_28(ArrayList arrayList) {
        final ArrayList arrayList2 = new ArrayList(arrayList.size());
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            Track trackBuildDto = buildDto(this.account, (TLRPC.Message) it.next());
            if (trackBuildDto != null) {
                arrayList2.add(trackBuildDto);
            }
        }
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda20
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_refresh_27(arrayList2);
            }
        });
    }

        public void lambda_refresh_27(ArrayList arrayList) {
        Iterator it = arrayList.iterator();
        boolean zAddPreparedDto = false;
        while (it.hasNext()) {
            zAddPreparedDto |= addPreparedDto((Track) it.next(), false);
        }
        if (zAddPreparedDto) {
            notifyChanged();
        }
        loadServer(0, 0, null, 0, zAddPreparedDto);
    }

        public void lambda_refresh_30() {
        loadServer(0, 0, null, 0, false);
    }

        public void lambda_refresh_31() {
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda11
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_refresh_30();
            }
        });
    }

    private void loadServer(final int i, int i2, TLRPC.InputPeer inputPeer, int i3, final boolean z) {
        TLRPC.TL_messages_searchGlobal tL_messages_searchGlobal = new TLRPC.TL_messages_searchGlobal();
        tL_messages_searchGlobal.filter = new TLRPC.TL_inputMessagesFilterMusic();
        tL_messages_searchGlobal.q = "";
        tL_messages_searchGlobal.limit = 100;
        tL_messages_searchGlobal.offset_rate = i2;
        if (inputPeer == null) {
            inputPeer = new TLRPC.TL_inputPeerEmpty();
        }
        tL_messages_searchGlobal.offset_peer = inputPeer;
        tL_messages_searchGlobal.offset_id = i3;
        ConnectionsManager connectionsManager = ConnectionsManager.getInstance(this.account);
        DispatchQueue dispatchQueue = QUEUE;
        Objects.requireNonNull(dispatchQueue);
        this.scanServerReq = connectionsManager.sendRequestTyped(tL_messages_searchGlobal, dispatchQueue::postRunnable, new Utilities.Callback2() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda18
            public final void run(Object obj, Object obj2) {
                IosgramMusicLibrary.this.lambda_loadServer_33(z, i, (TLRPC.messages_Messages) obj, (TLRPC.TL_error) obj2);
            }
        });
    }

        public void lambda_loadServer_33(final boolean z, final int i, final TLRPC.messages_Messages messages_messages, TLRPC.TL_error tLRPC$TL_error) {
        final ArrayList arrayList = new ArrayList();
        if (messages_messages != null) {
            for (TLRPC.Message message : messages_messages.messages) {
                TLRPC.Document document = MessageObject.getDocument(message);
                if (document != null && MessageObject.getDocumentDuration(document) > 0.0d && MessageObject.getDocumentDuration(document) < 18.0d) {
                    boolean hasPerformer = false;
                    for (int i2 = 0; i2 < document.attributes.size(); i2++) {
                        TLRPC.DocumentAttribute documentAttribute = (TLRPC.DocumentAttribute) document.attributes.get(i2);
                        if ((documentAttribute instanceof TLRPC.TL_documentAttributeAudio) && !TextUtils.isEmpty(documentAttribute.performer)) {
                            hasPerformer = true;
                            break;
                        }
                    }
                    if (!hasPerformer) {
                        continue;
                    }
                }
                Track trackBuildDto = buildDto(this.account, message);
                if (trackBuildDto != null) {
                    arrayList.add(trackBuildDto);
                }
            }
        }
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda16
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_loadServer_32(z, messages_messages, arrayList, i);
            }
        });
    }

        public void lambda_loadServer_32(boolean z, TLRPC.messages_Messages messages_messages, ArrayList arrayList, int i) {
        boolean z2;
        int i2;
        int i3;
        TLRPC.InputPeer inputPeer;
        int i4;
        int i5;
        TLRPC.InputPeer inputPeer2;
        int i6;
        this.scanServerReq = 0;
        if (messages_messages != null) {
            MessagesController messagesController = MessagesController.getInstance(this.account);
            messagesController.putUsers(messages_messages.users, false);
            messagesController.putChats(messages_messages.chats, false);
            MessagesStorage.getInstance(this.account).putUsersAndChats(messages_messages.users, messages_messages.chats, true, true);
            Iterator it = arrayList.iterator();
            boolean z3 = false;
            while (it.hasNext()) {
                if (addPreparedDto((Track) it.next(), false)) {
                    z = true;
                    z3 = true;
                }
            }
            if (messages_messages.messages.isEmpty()) {
                z2 = false;
                i5 = 0;
                inputPeer2 = null;
                i6 = 0;
            } else {
                TLRPC.Message message = (TLRPC.Message) messages_messages.messages.get(messages_messages.messages.size() - 1);
                i6 = messages_messages.next_rate;
                inputPeer2 = messagesController.getInputPeer(MessageObject.getPeerId(message.peer_id));
                i5 = message.id;
                z2 = (z3 || this.tracks.isEmpty()) && messages_messages.messages.size() >= 100 && (messages_messages.next_rate != 0 || messages_messages.count > (i + 1) * 100);
            }
            if (z3 && (i == 0 || !z2)) {
                notifyChanged();
            }
            i3 = i5;
            i2 = i6;
            inputPeer = inputPeer2;
        } else {
            z2 = false;
            i2 = 0;
            i3 = 0;
            inputPeer = null;
        }
        boolean z4 = z;
        if (z2 && (i4 = i + 1) < 8) {
            loadServer(i4, i2, inputPeer, i3, z4);
            return;
        }
        this.refreshing = false;
        saveCacheAsync();
        scanTags();
        notifyChanged();
    }

    private void scanTags() {
        final ArrayList arrayList = new ArrayList(this.tracks.values());
        final HashSet<Long> scanned = new HashSet<>();
        for (Map.Entry<Long, AudioTags> entry : this.audioTags.entrySet()) {
            if (entry.getValue() != null && entry.getValue().scanned) scanned.add(entry.getKey());
        }
        QUEUE.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_scanTags_35(arrayList, scanned);
            }
        });
    }

            public void lambda_scanTags_35(ArrayList arrayList, HashSet scanned) {
        final HashSet<Long> downloaded = new HashSet<>();
        final HashMap<Long, AudioTags> foundTags = new HashMap<>();
        int scannedCount = 0;
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            Track track = (Track) it.next();
            if (fileExists(track)) {
                downloaded.add(Long.valueOf(track.docId));
                if (!scanned.contains(Long.valueOf(track.docId)) && scannedCount < 20) { // Small batches keep metadata scans from spiking CPU or battery.
                    if (track.safLocal || track.messageOwner == null) {
                        continue;
                    }
                    scannedCount++;
                    MediaMetadataRetriever mmr = null;
                    try {
                        File file = !TextUtils.isEmpty(track.messageOwner.attachPath) ? new File(track.messageOwner.attachPath) : null;
                        if (file == null || !file.exists()) {
                            file = FileLoader.getInstance(this.account).getPathToMessage(track.messageOwner);
                        }
                        if (file != null && file.exists()) {
                            mmr = new MediaMetadataRetriever();
                            mmr.setDataSource(file.getAbsolutePath());
                            AudioTags tags = new AudioTags();
                            tags.scanned = true;
                            tags.title = readMetadata(mmr, MediaMetadataRetriever.METADATA_KEY_TITLE);
                            tags.artist = readMetadata(mmr, MediaMetadataRetriever.METADATA_KEY_ARTIST);
                            tags.album = readMetadata(mmr, MediaMetadataRetriever.METADATA_KEY_ALBUM);
                            tags.albumArtist = readMetadata(mmr, MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST);
                            tags.genre = readMetadata(mmr, MediaMetadataRetriever.METADATA_KEY_GENRE);
                            tags.year = readMetadata(mmr, MediaMetadataRetriever.METADATA_KEY_YEAR);
                            if (TextUtils.isEmpty(tags.year)) {
                                tags.year = readMetadata(mmr, MediaMetadataRetriever.METADATA_KEY_DATE);
                            }
                            tags.composer = readMetadata(mmr, MediaMetadataRetriever.METADATA_KEY_COMPOSER);
                            tags.writer = readMetadata(mmr, MediaMetadataRetriever.METADATA_KEY_WRITER);
                            tags.compilation = readMetadata(mmr, MediaMetadataRetriever.METADATA_KEY_COMPILATION);
                            tags.trackNum = parseTagNumber(readMetadata(mmr, MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER));
                            tags.discNum = parseTagNumber(readMetadata(mmr, MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER));
                            tags.numTracks = parseTagNumber(readMetadata(mmr, MediaMetadataRetriever.METADATA_KEY_NUM_TRACKS));
                            foundTags.put(Long.valueOf(track.docId), tags);
                        }
                    } catch (Throwable ignore) {
                    } finally {
                        if (mmr != null) {
                            try {
                                mmr.release();
                            } catch (Throwable ignore) {
                            }
                        }
                    }
                }
            }
        }
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda33
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_scanTags_34(downloaded, foundTags);
            }
        });
    }

    private static String readMetadata(MediaMetadataRetriever retriever, int key) {
        try {
            String value = retriever.extractMetadata(key);
            if (!TextUtils.isEmpty(value)) {
                value = value.trim();
                return value.isEmpty() ? null : value;
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    private static int parseTagNumber(String value) {
        if (TextUtils.isEmpty(value)) return 0;
        int slash = value.indexOf('/');
        if (slash >= 0) value = value.substring(0, slash);
        int space = value.indexOf(' ');
        if (space >= 0) value = value.substring(0, space);
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignore) {
            return 0;
        }
    }

    public void lambda_scanTags_34(HashSet<Long> downloaded, HashMap<Long, AudioTags> foundTags) {
        final boolean downloadedChanged = !this.downloadedDocs.equals(downloaded);
        if (downloadedChanged) {
            this.downloadedDocs.clear();
            this.downloadedDocs.addAll(downloaded);
        }
        if (!foundTags.isEmpty()) {
            this.audioTags.putAll(foundTags);
            for (Map.Entry<Long, AudioTags> entry : foundTags.entrySet()) {
                AudioTags tags = entry.getValue();
                this.albumTags.put(entry.getKey(), TextUtils.isEmpty(tags.album) ? "" : tags.album);
                if (tags.trackNum > 0) this.trackNumTags.put(entry.getKey(), Integer.valueOf(tags.trackNum));
                Track track = this.tracks.get(entry.getKey());
                if (track != null) {
                    String album = this.albumTags.get(entry.getKey());
                    if (album != null) track.album = album.isEmpty() ? null : album;
                    Integer number = this.trackNumTags.get(entry.getKey());
                    if (number != null) track.trackNum = number.intValue();
                    applyAudioTags(track);
                    applyEdit(track);
                }
            }
            saveTagsAsync();
        }
        if (downloadedChanged || !foundTags.isEmpty()) {
            notifyChanged();
            resolveOnlineAlbums();
        }
    }

    private void loadOnlineAlbums() {
        if (this.onlineAlbumsLoaded) {
            return;
        }
        this.onlineAlbumsLoaded = true;
        this.gen++;
        try {
            JSONObject jSONObject = new JSONObject(prefs().getString("online_albums_" + this.account, "{}"));
            Iterator<String> itKeys = jSONObject.keys();
            while (itKeys.hasNext()) {
                String next = itKeys.next();
                this.onlineAlbums.put(Long.valueOf(Long.parseLong(next)), jSONObject.optString(next, ""));
            }
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    private void saveOnlineAlbums() {
        try {
            JSONObject jSONObject = new JSONObject();
            for (Map.Entry<Long, String> entry : this.onlineAlbums.entrySet()) {
                jSONObject.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            prefs().edit().putString("online_albums_" + this.account, jSONObject.toString()).apply();
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    private static String normName(String str) {
        if (str == null) {
            return "";
        }
        HashMap<String, String> map = NORM_NAMES;
        synchronized (map) {
            String str2 = map.get(str);
            if (str2 != null) {
                return str2;
            }
            String strComputeNormName = computeNormName(str);
            synchronized (map) {
                if (map.size() > 50000) {
                    map.clear();
                }
                map.put(str, strComputeNormName);
            }
            return strComputeNormName;
        }
    }

    private static String computeNormName(String str) {
        String lowerCase = BRACKETS.matcher(str).replaceAll(" ").toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lowerCase.length(); i++) {
            char cCharAt = lowerCase.charAt(i);
            if (Character.isLetterOrDigit(cCharAt)) {
                if (cCharAt == 1105) {
                    cCharAt = 1077;
                }
                sb.append(cCharAt);
            }
        }
        return sb.toString();
    }

    private static boolean sameName(String str, String str2) {
        if (!str.isEmpty() && !str2.isEmpty()) {
            if (str.equals(str2)) {
                return true;
            }
            int iMin = Math.min(str.length(), str2.length());
            int iMax = Math.max(str.length(), str2.length());
            if (iMin >= 5 && iMin * 100 >= iMax * 72 && (str.contains(str2) || str2.contains(str))) {
                return true;
            }
        }
        return false;
    }

    private static String lookupAlbum(String str, String str2) {
        HttpURLConnection httpURLConnectionOpen;
        try {
            String strEncode = URLEncoder.encode(str + " " + str2, "UTF-8");
            httpURLConnectionOpen = IosgramHttp.open("https://itunes.apple.com/search?entity=song&limit=15&country=" + (IosgramConfig.isRussian() ? IosgramVoiceSpeech.LANG_RU : "us") + "&term=" + strEncode, 8000, 8000);
            try {
                if (httpURLConnectionOpen.getResponseCode() != 200) {
                    if (httpURLConnectionOpen != null) {
                        httpURLConnectionOpen.disconnect();
                    }
                    return null;
                }
                InputStream inputStream = httpURLConnectionOpen.getInputStream();
                ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                byte[] bArr = new byte[8192];
                while (true) {
                    int i = inputStream.read(bArr);
                    if (i <= 0) {
                        break;
                    }
                    byteArrayOutputStream.write(bArr, 0, i);
                }
                JSONArray jSONArrayOptJSONArray = new JSONObject(byteArrayOutputStream.toString("UTF-8")).optJSONArray("results");
                if (jSONArrayOptJSONArray != null) {
                    String strNormName = normName(str2);
                    String strNormName2 = normName(str);
                    for (int i2 = 0; i2 < jSONArrayOptJSONArray.length(); i2++) {
                        JSONObject jSONObjectOptJSONObject = jSONArrayOptJSONArray.optJSONObject(i2);
                        if (jSONObjectOptJSONObject != null && sameName(normName(jSONObjectOptJSONObject.optString("trackName")), strNormName) && sameName(normName(jSONObjectOptJSONObject.optString("artistName")), strNormName2)) {
                            String strOptString = jSONObjectOptJSONObject.optString("collectionName", "");
                            if (!strOptString.isEmpty() && !strOptString.endsWith(" - Single") && jSONObjectOptJSONObject.optInt("trackCount", 0) != 1) {
                                String strTrim = strOptString.replaceAll("\\s+-\\s+EP$", "").trim();
                                if (httpURLConnectionOpen != null) {
                                    httpURLConnectionOpen.disconnect();
                                }
                                return strTrim;
                            }
                        }
                    }
                    httpURLConnectionOpen.disconnect();
                    return "";
                }
                if (httpURLConnectionOpen == null) {
                    return "";
                }
                httpURLConnectionOpen.disconnect();
                return "";
            } catch (Throwable unused) {
                if (httpURLConnectionOpen != null) {
                    httpURLConnectionOpen.disconnect();
                }
                return null;
            }
        } catch (Throwable unused2) {
            return null;
        }
    }

    private void resolveOnlineAlbums() {
        loadOnlineAlbums();
        if (this.onlineAlbumsRunning) {
            return;
        }
        HashMap map = new HashMap();
        HashSet hashSet = new HashSet();
        for (Track track : this.tracks.values()) {
            if (visible(track) && track.groupedId != 0) {
                if (!TextUtils.isEmpty(albumOf(track))) {
                    hashSet.add(Long.valueOf(track.groupedId));
                }
                ArrayList arrayList = (ArrayList) map.get(Long.valueOf(track.groupedId));
                if (arrayList == null) {
                    Long lValueOf = Long.valueOf(track.groupedId);
                    ArrayList arrayList2 = new ArrayList();
                    map.put(lValueOf, arrayList2);
                    arrayList = arrayList2;
                }
                arrayList.add(track);
            }
        }
        final ArrayList arrayList3 = new ArrayList();
        for (Object entryObj : map.entrySet()) { Map.Entry entry = (Map.Entry) entryObj;
            if (((ArrayList) entry.getValue()).size() >= 2 && !hashSet.contains(entry.getKey()) && !this.onlineAlbums.containsKey(entry.getKey())) {
                arrayList3.add((ArrayList) entry.getValue());
                if (arrayList3.size() >= 20) {
                    break;
                }
            }
        }
        if (arrayList3.isEmpty()) {
            return;
        }
        this.onlineAlbumsRunning = true;
        Thread thread = new Thread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_resolveOnlineAlbums_37(arrayList3);
            }
        }, "iosgramAlbums");
        thread.setPriority(1);
        thread.start();
    }

        public void lambda_resolveOnlineAlbums_37(ArrayList arrayList) {
        String strLookupAlbum;
        final HashMap map = new HashMap();
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            if (!org.telegram.messenger.ApplicationLoader.isScreenOn || org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                break;
            }
            ArrayList arrayList2 = (ArrayList) it.next();
            int i = 0;
            while (true) {
                if (i >= Math.min(2, arrayList2.size())) {
                    strLookupAlbum = "";
                    break;
                }
                Track track = (Track) arrayList2.get(i);
                if (!TextUtils.isEmpty(track.artist) && !TextUtils.isEmpty(track.title)) {
                    strLookupAlbum = lookupAlbum(track.artist, track.title);
                    if (strLookupAlbum != null) {
                        if (!strLookupAlbum.isEmpty()) {
                            break;
                        } else {
                            try {
                                Thread.sleep(350L);
                            } catch (InterruptedException unused) {
                            }
                        }
                    } else {
                        strLookupAlbum = null;
                        break;
                    }
                }
                i++;
            }
            if (strLookupAlbum == null) {
                break;
            }
            map.put(Long.valueOf(((Track) arrayList2.get(0)).groupedId), strLookupAlbum);
            try {
                Thread.sleep(350L);
            } catch (InterruptedException unused2) {
            }
        }
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda15
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_resolveOnlineAlbums_36(map);
            }
        });
    }

        public void lambda_resolveOnlineAlbums_36(HashMap map) {
        this.onlineAlbumsRunning = false;
        if (map.isEmpty()) {
            return;
        }
        this.onlineAlbums.putAll(map);
        saveOnlineAlbums();
        notifyChanged();
    }

    public void rescanFiles() {
        if (this.loaded) {
            scanTags();
        }
    }

    private ArrayList<TLRPC.Message> readCache() {
        ArrayList<TLRPC.Message> arrayList = new ArrayList<>();
        File fileCacheFile = cacheFile();
        if (!fileCacheFile.exists()) {
            return arrayList;
        }
        try {
            final long rawLength = fileCacheFile.length();
            if (rawLength <= 0L || rawLength > 32L * 1024L * 1024L) {
                return arrayList;
            }
            FileInputStream fileInputStream = new FileInputStream(fileCacheFile);
            try {
                int length = (int) rawLength;
                byte[] bArr = new byte[length];
                int i = 0;
                while (i < length) {
                    int i2 = fileInputStream.read(bArr, i, length - i);
                    if (i2 <= 0) {
                        break;
                    }
                    i += i2;
                }
                SerializedData serializedData = new SerializedData(bArr);
                try {
                    if (serializedData.readInt32(false) == 1) {
                        int int32 = serializedData.readInt32(false);
                        for (int i3 = 0; i3 < int32; i3++) {
                            TLRPC.Message messageTLdeserialize = TLRPC.Message.TLdeserialize(serializedData, serializedData.readInt32(false), false);
                            if (messageTLdeserialize == null) {
                                break;
                            }
                            messageTLdeserialize.dialog_id = serializedData.readInt64(false);
                            arrayList.add(messageTLdeserialize);
                        }
                    }
                } finally {
                    serializedData.cleanup();
                }
                fileInputStream.close();
                return arrayList;
            } catch (Throwable th) {
                try {
                    fileInputStream.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (Throwable th3) {
            FileLog.e(th3);
            arrayList.clear();
            fileCacheFile.delete();
            return arrayList;
        }
    }

    private void saveCacheAsync() {
        final ArrayList arrayList = new ArrayList();
        for (Track track : this.tracks.values()) {
            if (!track.safLocal && !track.nativeProvider && track.messageOwner != null) {
                arrayList.add(track.messageOwner);
            }
        }
        QUEUE.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_saveCacheAsync_38(arrayList);
            }
        });
    }

        public void lambda_saveCacheAsync_38(ArrayList arrayList) {
        try {
            SerializedData serializedData = new SerializedData();
            serializedData.writeInt32(1);
            serializedData.writeInt32(arrayList.size());
            Iterator it = arrayList.iterator();
            while (it.hasNext()) {
                TLRPC.Message message = (TLRPC.Message) it.next();
                message.serializeToStream(serializedData);
                serializedData.writeInt64(message.dialog_id);
            }
            File file = new File(cacheFile().getAbsolutePath() + ".tmp");
            FileOutputStream fileOutputStream = new FileOutputStream(file);
            try {
                fileOutputStream.write(serializedData.toByteArray());
                fileOutputStream.close();
                serializedData.cleanup();
                if (file.renameTo(cacheFile())) {
                    return;
                }
                cacheFile().delete();
                file.renameTo(cacheFile());
            } catch (Throwable th) {
                try {
                    fileOutputStream.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (Throwable th3) {
            FileLog.e(th3);
        }
    }

    private HashMap<Long, AudioTags> readTags() {
        HashMap<Long, AudioTags> map = new HashMap<>();
        File fileTagsFile = tagsFile();
        if (fileTagsFile.exists()) {
            try {
                FileInputStream fileInputStream = new FileInputStream(fileTagsFile);
                try {
                    int length = (int) fileTagsFile.length();
                    byte[] bArr = new byte[length];
                    int i = 0;
                    while (i < length) {
                        int i2 = fileInputStream.read(bArr, i, length - i);
                        if (i2 <= 0) {
                            break;
                        }
                        i += i2;
                    }
                    JSONObject root = new JSONObject(new String(bArr, "UTF-8"));
                    Iterator<String> itKeys = root.keys();
                    while (itKeys.hasNext()) {
                        String key = itKeys.next();
                        Object value = root.opt(key);
                        AudioTags tags = new AudioTags();
                        if (value instanceof JSONObject) {
                            JSONObject item = (JSONObject) value;
                            tags.title = storedTag(item, "title");
                            tags.artist = storedTag(item, "artist");
                            tags.album = storedTag(item, "album");
                            tags.albumArtist = storedTag(item, "albumArtist");
                            tags.year = storedTag(item, "year");
                            tags.genre = storedTag(item, "genre");
                            tags.composer = storedTag(item, "composer");
                            tags.writer = storedTag(item, "writer");
                            tags.compilation = storedTag(item, "compilation");
                            tags.trackNum = item.optInt("track", 0);
                            tags.discNum = item.optInt("disc", 0);
                            tags.numTracks = item.optInt("numTracks", 0);
                            tags.scanned = item.optBoolean("scanned", true);
                        } else {
                            tags.album = value == null ? "" : String.valueOf(value);
                            tags.scanned = false;
                        }
                        map.put(Long.valueOf(Long.parseLong(key)), tags);
                    }
                    fileInputStream.close();
                } catch (Throwable th) {
                    try {
                        fileInputStream.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                    throw th;
                }
            } catch (Throwable th3) {
                FileLog.e(th3);
                fileTagsFile.delete();
            }
        }
        return map;
    }

    private static final String PREF_PLAY_MONTHS = "play_months_";

    /** docId → {month: count} для карточки «как менялся музыкальный вкус». */
    private HashMap<Long, HashMap<Integer, Integer>> playMonths;

    private void ensurePlayMonths() {
        if (this.playMonths != null) return;
        this.playMonths = new HashMap<>();
        try {
            final JSONObject root = new JSONObject(prefs().getString(PREF_PLAY_MONTHS + this.account, "{}"));
            final Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                final String docKey = keys.next();
                final JSONObject months = root.optJSONObject(docKey);
                if (months == null) continue;
                final HashMap<Integer, Integer> byMonth = new HashMap<>();
                final Iterator<String> mk = months.keys();
                while (mk.hasNext()) {
                    final String m = mk.next();
                    try {
                        final int month = Integer.parseInt(m);
                        if (month >= 0 && month <= 11) byMonth.put(month, months.optInt(m, 0));
                    } catch (Exception ignore) {
                    }
                }
                if (!byMonth.isEmpty()) {
                    try {
                        this.playMonths.put(Long.valueOf(Long.parseLong(docKey)), byMonth);
                    } catch (Exception ignore) {
                    }
                }
            }
        } catch (Throwable ignore) {
        }
    }

    /**
     * Снимок месяцев прослушиваний: docId → (месяц 0..11 → count). Пустая карта, если
     * эта версия кэша ещё ничего не записала. Только чтение, сеть не используется.
     */
    public java.util.Map<Long, java.util.Map<Integer, Integer>> yearReviewAllPlayMonths() {
        ensurePlayMonths();
        final java.util.HashMap<Long, java.util.Map<Integer, Integer>> out = new java.util.HashMap<>();
        for (Map.Entry<Long, HashMap<Integer, Integer>> e : this.playMonths.entrySet()) {
            out.put(e.getKey(), new java.util.HashMap<>(e.getValue()));
        }
        return out;
    }

    private void savePlayMonthsAsync() {
        final JSONObject root = new JSONObject();
        try {
            for (Map.Entry<Long, HashMap<Integer, Integer>> e : this.playMonths.entrySet()) {
                final JSONObject months = new JSONObject();
                for (Map.Entry<Integer, Integer> m : e.getValue().entrySet()) {
                    months.put(String.valueOf(m.getKey()), m.getValue());
                }
                root.put(String.valueOf(e.getKey()), months);
            }
        } catch (Throwable ignore) {
        }
        final String payload = root.toString();
        QUEUE.postRunnable(new Runnable() {
            @Override
            public void run() {
                try {
                    prefs().edit().putString(PREF_PLAY_MONTHS + IosgramMusicLibrary.this.account, payload).apply();
                } catch (Throwable ignore) {
                }
            }
        });
    }

    /** Месяцы прослушиваний (0..11) конкретного документа; пустая карта, если данных нет. */
    public java.util.Map<Integer, Integer> yearReviewPlayMonths(long docId) {
        ensurePlayMonths();
        final HashMap<Integer, Integer> byMonth = this.playMonths.get(Long.valueOf(docId));
        if (byMonth == null) return java.util.Collections.emptyMap();
        return new java.util.HashMap<>(byMonth);
    }

    private static String storedTag(JSONObject item, String key) {
        String value = item.optString(key, "");
        return TextUtils.isEmpty(value) || "null".equalsIgnoreCase(value) ? null : value.trim();
    }

    private void saveTagsAsync() {
        final HashMap<Long, AudioTags> tags = new HashMap<>(this.audioTags);
        QUEUE.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicLibrary$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicLibrary.this.lambda_saveTagsAsync_39(tags);
            }
        });
    }

    public void lambda_saveTagsAsync_39(HashMap<Long, AudioTags> tags) {
        try {
            JSONObject root = new JSONObject();
            for (Map.Entry<Long, AudioTags> entry : tags.entrySet()) {
                AudioTags audio = entry.getValue();
                if (audio == null) continue;
                JSONObject item = new JSONObject();
                item.put("title", TextUtils.isEmpty(audio.title) ? "" : audio.title);
                item.put("artist", TextUtils.isEmpty(audio.artist) ? "" : audio.artist);
                item.put("album", TextUtils.isEmpty(audio.album) ? "" : audio.album);
                item.put("albumArtist", TextUtils.isEmpty(audio.albumArtist) ? "" : audio.albumArtist);
                item.put("year", TextUtils.isEmpty(audio.year) ? "" : audio.year);
                item.put("genre", TextUtils.isEmpty(audio.genre) ? "" : audio.genre);
                item.put("composer", TextUtils.isEmpty(audio.composer) ? "" : audio.composer);
                item.put("writer", TextUtils.isEmpty(audio.writer) ? "" : audio.writer);
                item.put("compilation", TextUtils.isEmpty(audio.compilation) ? "" : audio.compilation);
                item.put("track", audio.trackNum);
                item.put("disc", audio.discNum);
                item.put("numTracks", audio.numTracks);
                item.put("scanned", audio.scanned);
                root.put(String.valueOf(entry.getKey()), item);
            }
            FileOutputStream fileOutputStream = new FileOutputStream(tagsFile());
            try {
                fileOutputStream.write(root.toString().getBytes("UTF-8"));
                fileOutputStream.close();
            } catch (Throwable th) {
                try {
                    fileOutputStream.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (Throwable th3) {
            FileLog.e(th3);
        }
    }
}
