package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.media.MediaMetadataRetriever;
import android.text.TextUtils;
import android.util.LruCache;
import j$.util.Objects;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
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
import org.telegram.messenger.R$string;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC$TL_error;
import org.telegram.ui.Components.VideoPlayer$;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramMusicLibrary {
    private static final HashMap<String, String> ARTIST_KEYS = null;
    private static final Pattern BRACKETS = null;
    private static final Pattern FEAT_BRACKETS = null;
    private static final Pattern FEAT_TAIL = null;
    private static final HashMap<String, String> NORM_NAMES = null;
    public static final int PINK = -381624;
    private static final DispatchQueue QUEUE = null;
    private static final int SERVER_PAGES = 8;
    private static final IosgramMusicLibrary[] instances = null;
    private final int account;
    private final HashMap<Long, String> albumTags;
    private long albumsStamp;
    private ArrayList<Album> cAlbums;
    private ArrayList<String> cArtists;
    private final HashMap<String, ArrayList<Track>> cByArtist;
    private ArrayList<Track> cSongs;
    private final HashSet<Long> downloadedDocs;
    private int freeReqs;
    private int gen;
    private long indexStamp;
    private long lastRefresh;
    public String lastSearchError;
    private final CopyOnWriteArrayList<Listener> listeners;
    private boolean loaded;
    private boolean loading;
    private final HashMap<Long, String> onlineAlbums;
    private boolean onlineAlbumsLoaded;
    private boolean onlineAlbumsRunning;
    private final ArrayList<MessageObject> pending;
    private final HashMap<Long, Integer> playCounts;
    private final ArrayList<Long> played;
    private boolean playedLoaded;
    private final ArrayList<Playlist> playlists;
    private boolean refreshing;
    private final HashSet<Long> removed;
    private int scanServerReq;
    private int searchGen;
    private int searchPostsReq;
    private int searchReq;
    private Runnable searchTimeout;
    private final HashMap<Long, Integer> trackNumTags;
    private final LinkedHashMap<Long, Track> tracks;

    public static final class Album {
        public String artist;
        public int date;
        public String key;
        public String title;
        public final ArrayList<Track> tracks;

        public Album() {
            this.tracks = new ArrayList();
        }
    }

    public interface Listener {
        void onLibraryChanged();
    }

    public static final class Playlist {
        public long created;
        public final ArrayList<Long> docs;
        public long id;
        public String name;

        public Playlist() {
            this.docs = new ArrayList();
        }
    }

    public static final class Track {
        private static final LruCache<String, MessageObject> MO_CACHE = null;
        public int account;
        public String album;
        public String albumArtist;
        public String artist;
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
        public String title;
        public int trackNum;

        public Track() {
        }

        static {
            MO_CACHE = new LruCache(256);
        }

        public boolean isBotCallbackTrack() {
            if (this.messageOwner == null) goto L5;
            return false;
        L5:
            if (this.botCallbackData != null) goto L7;
            return false;
        L7:
            if (this.botPeerId != 0) goto L9;
            return false;
        L9:
            if (this.botMenuMsgId == 0) goto L16;
            return true;
        L16:
            return false;
        }

        public MessageObject mo() {
            if (this.messageOwner != null) goto L5;
            return null;
        L5:
            String r0 = this.account + ":" + this.docId + ":" + this.msgId;
            LruCache<String, MessageObject> r2 = MO_CACHE;
            monitor-enter(r2);
            MessageObject r3 = r2.get(r0);     // Catch: Throwable -> L24
            if (r3 == null) goto L11;
            monitor-exit(r2);     // Catch: Throwable -> L24
            return r3;
        L11:
            monitor-exit(r2);     // Catch: Throwable -> L24
            MessageObject r4 = new MessageObject(this.account, this.messageOwner, false, false);     // Catch: Throwable -> L21
            monitor-enter(r2);     // Catch: Throwable -> L21
            r2.put(r0, r4);     // Catch: Throwable -> L19
            monitor-exit(r2);     // Catch: Throwable -> L19
            return r4;
        L19:
            th = move-exception;
            throw th;     // Catch: Throwable -> L21
        L21:
            return null;
        L24:
            th = move-exception;
            throw th;
        }

        public void setTransientMo(MessageObject r5) {
            if (r5 != null) goto L4;
            return;
        L4:
            this.account = r5.currentAccount;
            this.messageOwner = r5.messageOwner;
            this.dialogId = r5.getDialogId();
            this.msgId = r5.getId();
            this.duration = r5.getDuration();
            this.mediaExists = r5.mediaExists;
            if (this.docId == 0) goto L7;
        L9:
            String r4 = this.account + ":" + this.docId + ":" + this.msgId;
            LruCache<String, MessageObject> r0 = MO_CACHE;
            monitor-enter(r0);
            r0.put(r4, r5);     // Catch: Throwable -> L16
            monitor-exit(r0);     // Catch: Throwable -> L16
            return;
        L16:
            th = move-exception;
            throw th;
        L7:
            if (r5.getDocument() == null) goto L9;
            this.docId = r5.getDocument().id;
            goto L9
        }

        public static void clearMoCache() {
            LruCache<String, MessageObject> r0 = MO_CACHE;
            monitor-enter(r0);
            r0.evictAll();     // Catch: Throwable -> L9
            monitor-exit(r0);     // Catch: Throwable -> L9
            return;
        L9:
            th = move-exception;
            throw th;
        }

        public String albumArtistOrArtist() {
            if (TextUtils.isEmpty(this.albumArtist) == true) goto L7;
            return this.albumArtist;
        L7:
            return artistOrUnknown();
        }

        public String artistOrUnknown() {
            if (TextUtils.isEmpty(this.artist) == false) goto L7;
            return IosgramConfig.t("Неизвестный артист", "Unknown Artist");
        L7:
            return this.artist;
        }
    }

    public static /* synthetic */ void $r8$lambda$0vXhOGSSmZTohXpuWC2tSUBt6DI(IosgramMusicLibrary r0, HashMap r1, HashSet r2, ArrayList r3, ArrayList r4) {
        r0.lambda$load$1(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$19RORix6SINaL1oBr6YMisubhTs(IosgramMusicLibrary r0, int r1, TLRPC$TL_error r2, int r3, String r4, ArrayList r5, HashSet r6, Runnable r7, TLObject r8) {
        r0.lambda$searchPostsPage$13(r1, r2, r3, r4, r5, r6, r7, r8);
    }

    /* JADX INFO: renamed from: $r8$lambda$2Gv_F8-MDSZNG9vPFGysEt6tMr4, reason: not valid java name */
    public static /* synthetic */ void m3819$r8$lambda$2Gv_F8MDSZNG9vPFGysEt6tMr4(IosgramMusicLibrary r0, int r1, Runnable r2, ConnectionsManager r3, ArrayList r4, HashSet r5, TLObject r6, TLRPC$TL_error r7) {
        r0.lambda$searchPublicFree$21(r1, r2, r3, r4, r5, r6, r7);
    }

    /* JADX INFO: renamed from: $r8$lambda$2ZbvKsY9UKmYu-fC3iwjHCQNE4E, reason: not valid java name */
    public static /* synthetic */ void m3820$r8$lambda$2ZbvKsY9UKmYufC3iwjHCQNE4E(IosgramMusicLibrary r0, int r1, TLObject r2, ArrayList r3, HashSet r4, int[] r5, Runnable r6) {
        r0.lambda$searchPublicFree$18(r1, r2, r3, r4, r5, r6);
    }

    public static /* synthetic */ void $r8$lambda$3zeotHHbThziodq29kXOAv87m1Q(IosgramMusicLibrary r0, ArrayList r1, HashSet r2) {
        r0.lambda$scanTags$35(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$AE4NbZ2nmOtKVHiimzQhGtQPErg(IosgramMusicLibrary r0, int r1, ArrayList r2, HashSet r3, int[] r4, Runnable r5, TLObject r6, TLRPC$TL_error r7) {
        r0.lambda$searchPublicFree$19(r1, r2, r3, r4, r5, r6, r7);
    }

    public static /* synthetic */ void $r8$lambda$API4yaRKmw7fPg6Ox7ZsaLSRcxQ(IosgramMusicLibrary r0, ArrayList r1) {
        r0.lambda$saveCacheAsync$38(r1);
    }

    public static /* synthetic */ int $r8$lambda$AWVGaf9TvCOy12dJgZXZ_IeG5Sg(Track r0, Track r1) {
        return compareAlbumTracks(r0, r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$Ao5JIf_gNhTfK0FwG1BUYj-FgEM, reason: not valid java name */
    public static /* synthetic */ void m3821$r8$lambda$Ao5JIf_gNhTfK0FwG1BUYjFgEM(IosgramMusicLibrary r0, long r1, SQLiteDatabase r3) {
        r0.lambda$refresh$29(r1, r3);
    }

    public static /* synthetic */ void $r8$lambda$E_GIs68mGWwTRM1N9IorDEYqq7A(IosgramMusicLibrary r0, int r1, TLRPC$TL_error r2, int r3, TLObject r4, ArrayList r5, HashSet r6, String r7, Runnable r8) {
        r0.lambda$searchGlobalPage$11(r1, r2, r3, r4, r5, r6, r7, r8);
    }

    public static /* synthetic */ void $r8$lambda$GqM2rQpm9rUatD6Zo3GhqOwxuFg(IosgramMusicLibrary r0, int r1, TLObject r2, Runnable r3, ConnectionsManager r4, ArrayList r5, HashSet r6) {
        r0.lambda$searchPublicFree$20(r1, r2, r3, r4, r5, r6);
    }

    public static /* synthetic */ void $r8$lambda$ID11q456jVpi6rdu7lLQzi_JoC0(IosgramMusicLibrary r0) {
        r0.lambda$refresh$30();
    }

    /* JADX INFO: renamed from: $r8$lambda$JMjLO-i77Cn6lSBGMbzQz8-2bg0, reason: not valid java name */
    public static /* synthetic */ void m3822$r8$lambda$JMjLOi77Cn6lSBGMbzQz82bg0(IosgramMusicLibrary r0, int r1, ArrayList r2, HashSet r3, Runnable r4, TLObject r5, TLRPC$TL_error r6) {
        r0.lambda$searchPublicFree$17(r1, r2, r3, r4, r5, r6);
    }

    /* JADX INFO: renamed from: $r8$lambda$KVK2SQIUBQufhuniKz1qQhw-JRE, reason: not valid java name */
    public static /* synthetic */ void m3823$r8$lambda$KVK2SQIUBQufhuniKz1qQhwJRE(IosgramMusicLibrary r0, int r1, int[] r2, Runnable r3) {
        r0.lambda$searchPublicFree$15(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$VJtAYSv_OTwlPJGCb8zu4NStHBA(IosgramMusicLibrary r0, HashMap r1) {
        r0.lambda$resolveOnlineAlbums$36(r1);
    }

    public static /* synthetic */ void $r8$lambda$W3xRZV4fCDvjLVq3jvSH559uDIk(IosgramMusicLibrary r0) {
        r0.lambda$load$2();
    }

    public static /* synthetic */ void $r8$lambda$WxaGxdjnIktm3mdMYSwen1iF6XM(IosgramMusicLibrary r0) {
        r0.lambda$refresh$31();
    }

    public static /* synthetic */ void $r8$lambda$XENHwDPjwuzrN3ERtRoqDuYSCCQ(IosgramMusicLibrary r0, ArrayList r1) {
        r0.lambda$refresh$28(r1);
    }

    public static /* synthetic */ void $r8$lambda$XzZ1o5InqMsaXGaWX297wo4FDCw(IosgramMusicLibrary r0, int r1, int r2, String r3, ArrayList r4, HashSet r5, Runnable r6, TLObject r7, TLRPC$TL_error r8) {
        r0.lambda$searchPostsPage$14(r1, r2, r3, r4, r5, r6, r7, r8);
    }

    public static /* synthetic */ void $r8$lambda$Y1xu97Cp8hiJiYykBTvMfE9PHKY(IosgramMusicLibrary r0, boolean r1, int r2, TLRPC.messages_Messages r3, TLRPC$TL_error r4) {
        r0.lambda$loadServer$33(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$YMlUX4CY945DPNIGmxpBw1vHR1I(IosgramMusicLibrary r0, ArrayList r1) {
        r0.lambda$resolveOnlineAlbums$37(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$_HaBKRYBU--l__fW7D-COqLRayY, reason: not valid java name */
    public static /* synthetic */ void m3824$r8$lambda$_HaBKRYBUl__fW7DCOqLRayY(IosgramMusicLibrary r0, HashMap r1) {
        r0.lambda$saveTagsAsync$39(r1);
    }

    public static /* synthetic */ int $r8$lambda$bOj3E8lBsyiULI2QDNAGGSQGCyo(IosgramMusicLibrary r0, Track r1, Track r2) {
        return r0.lambda$smartRarelyPlayed$6(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$do2kNU8wr2UJjMhADKiwSpI_M0o(IosgramMusicLibrary r0, HashSet r1, HashMap r2, HashMap r3) {
        r0.lambda$scanTags$34(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$fENTz_MBCqrNry58Q2dwbazJKKE(IosgramMusicLibrary r0, int r1, boolean[] r2, ArrayList r3, ArrayList r4, Utilities.Callback r5) {
        r0.lambda$searchServer$9(r1, r2, r3, r4, r5);
    }

    public static /* synthetic */ void $r8$lambda$hOlKDn6UZJMBpYYyF9wALTCKBcM(IosgramMusicLibrary r0, int r1, int r2, ArrayList r3, HashSet r4, String r5, Runnable r6, TLObject r7, TLRPC$TL_error r8) {
        r0.lambda$searchGlobalPage$12(r1, r2, r3, r4, r5, r6, r7, r8);
    }

    public static /* synthetic */ int $r8$lambda$l_l4Rgf_0oPt6P3O8WVvyy_aaZQ(IosgramMusicLibrary r0, Track r1, Track r2) {
        return r0.lambda$smartTop25$5(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$nyNFOLLa1RlCptrUSp94u5MLgJQ(IosgramMusicLibrary r0, ArrayList r1) {
        r0.lambda$refresh$27(r1);
    }

    public static /* synthetic */ void $r8$lambda$oApjtlxjZ1wZtYGZJXBUO55vB24(IosgramMusicLibrary r0, int r1, boolean[] r2, int[] r3, ArrayList r4, ArrayList r5, Utilities.Callback r6) {
        r0.lambda$searchServer$8(r1, r2, r3, r4, r5, r6);
    }

    public static /* synthetic */ void $r8$lambda$r7PAU62lBurOusSZDsbLBqKGd4I(IosgramMusicLibrary r0, boolean r1, TLRPC.messages_Messages r2, ArrayList r3, int r4) {
        r0.lambda$loadServer$32(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$yb8cSOyt2FafXlubDJwasvy9s2o(IosgramMusicLibrary r0, int r1, TLObject r2, ArrayList r3, HashSet r4, Runnable r5) {
        r0.lambda$searchPublicFree$16(r1, r2, r3, r4, r5);
    }

    static /* synthetic */ void lambda$new$10() {
    }

    private static char latinLook(char r1) {
        if (r1 != 1105) goto L6;
        return 1077;
    L6:
        return r1;
    }

    static {
        QUEUE = new DispatchQueue("iosgramMusic");
        instances = new IosgramMusicLibrary[5];
        FEAT_BRACKETS = Pattern.compile("[\\(\\[]\\s*(feat|ft|featuring|при уч|prod)\\b.*?([\\)\\]]|$)");
        FEAT_TAIL = Pattern.compile("\\s(feat\\.?|ft\\.|featuring|при участии)\\s.*$");
        BRACKETS = Pattern.compile("[(\\[].*?[)\\]]");
        ARTIST_KEYS = new HashMap();
        NORM_NAMES = new HashMap();
    }

    public static void trimMemory() {
        Track.clearMoCache();
    }

    public static IosgramMusicLibrary get(int r3) {
        IosgramMusicLibrary[] r0 = instances;
        IosgramMusicLibrary r1 = r0[r3];
        if (r1 == null) goto L5;
        return r1;
    L5:
        monitor-enter(IosgramMusicLibrary.class);
        IosgramMusicLibrary r2 = r0[r3];     // Catch: Throwable -> L13
        if (r2 != null) goto L9;
        r2 = new IosgramMusicLibrary(r3);     // Catch: Throwable -> L13
        r0[r3] = r2;     // Catch: Throwable -> L13
    L9:
        monitor-exit(IosgramMusicLibrary.class);     // Catch: Throwable -> L13
        return r2;
    L13:
        th = move-exception;
        throw th;
    }

    private IosgramMusicLibrary(int r3) {
        this.listeners = new CopyOnWriteArrayList();
        this.tracks = new LinkedHashMap();
        this.albumTags = new HashMap();
        this.trackNumTags = new HashMap();
        this.removed = new HashSet();
        this.playlists = new ArrayList();
        this.pending = new ArrayList();
        this.indexStamp = Long.MIN_VALUE;
        this.albumsStamp = Long.MIN_VALUE;
        this.cSongs = new ArrayList();
        this.cArtists = new ArrayList();
        this.cByArtist = new HashMap();
        this.cAlbums = new ArrayList();
        this.played = new ArrayList();
        this.playCounts = new HashMap();
        this.searchTimeout = new IosgramMusicLibrary$$ExternalSyntheticLambda5();
        this.downloadedDocs = new HashSet();
        this.onlineAlbums = new HashMap();
        this.account = r3;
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

    public void addListener(Listener r1) {
        this.listeners.addIfAbsent(r1);
    }

    public void removeListener(Listener r1) {
        this.listeners.remove(r1);
    }

    private void notifyChanged() {
        this.gen++;
        Iterator<Listener> r1 = this.listeners.iterator();
    L4:
        if (r1.hasNext() == false) goto L6;
        r1.next().onLibraryChanged();
        goto L4
    }

    private long stamp() {
        long r0 = (((long) this.gen) * 1000003) + ((long) this.removed.size());
        Iterator<Track> r2 = this.tracks.values().iterator();
    L4:
        if (r2.hasNext() == false) goto L8;
        Track r3 = r2.next();
        if (visible(r3) == false) goto L4;
        r0 = (r0 * 31) + r3.docId;
        goto L4
    L8:
        return r0;
    }

    private void ensureIndex() {
        long r0 = stamp();
        if (r0 != this.indexStamp) goto L5;
        return;
    L5:
        this.indexStamp = r0;
        ArrayList<Track> r1 = new ArrayList();
        Iterator<Track> r2 = this.tracks.values().iterator();
    L7:
        if (r2.hasNext() == false) goto L11;
        Track r3 = r2.next();
        if (visible(r3) == false) goto L7;
        r1.add(r3);
        goto L7
    L11:
        Collections.sort(r1, new IosgramMusicLibrary$$ExternalSyntheticLambda22());
        this.cSongs = r1;
        this.cByArtist.clear();
        HashMap r4 = new HashMap();
        Iterator<Track> r5 = r1.iterator();
    L13:
        if (r5.hasNext() == false) goto L24;
        Track r6 = r5.next();
        String r7 = r6.artistOrUnknown().trim();
        String r8 = artistKey(r7);
        ArrayList<Track> r9 = this.cByArtist.get(r8);
        if (r9 != null) goto L17;
        HashMap<String, ArrayList<Track>> r10 = this.cByArtist;
        ArrayList<Track> r11 = new ArrayList();
        r10.put(r8, r11);
        r9 = r11;
    L17:
        r9.add(r6);
        HashMap r12 = (HashMap) r4.get(r8);
        if (r12 != null) goto L20;
        r12 = new HashMap();
        r4.put(r8, r12);
    L20:
        Integer r13 = (Integer) r12.get(r7);
        int r14 = 1;
        if (r13 == null) goto L23;
        r14 = 1 + r13.intValue();
    L23:
        r12.put(r7, Integer.valueOf(r14));
        goto L13
    L24:
        ArrayList<String> r15 = new ArrayList(r4.size());
        Iterator r16 = r4.values().iterator();
    L26:
        if (r16.hasNext() == false) goto L40;
        Iterator r17 = ((HashMap) r16.next()).entrySet().iterator();
        String r18 = null;
        int r19 = -1;
    L29:
        if (r17.hasNext() == false) goto L38;
        Map.Entry r20 = (Map.Entry) r17.next();
        if (((Integer) r20.getValue()).intValue() > r19) goto L37;
        if (((Integer) r20.getValue()).intValue() != r19) goto L29;
        if (r18 == null) goto L29;
        if (((String) r20.getKey()).length() >= r18.length()) goto L29;
    L37:
        r18 = (String) r20.getKey();
        r19 = ((Integer) r20.getValue()).intValue();
        goto L29
    L38:
        if (r18 == null) goto L26;
        r15.add(r18);
        goto L26
    L40:
        Collections.sort(r15, new IosgramMusicLibrary$$ExternalSyntheticLambda23());
        this.cArtists = r15;
    }

    static /* synthetic */ int lambda$ensureIndex$0(Track r0, Track r1) {
        return compareText(r0.title, r1.title);
    }

    public boolean isLoaded() {
        return this.loaded;
    }

    public boolean isRefreshing() {
        if (this.refreshing == false) goto L5;
        return true;
    L5:
        if (this.loading == true) goto L10;
        return false;
    L10:
        return true;
    }

    public void load() {
        if (this.loaded == false) goto L7;
        refresh(false);
        return;
    L7:
        if (this.loading == false) goto L9;
        return;
    L9:
        this.loading = true;
        QUEUE.postRunnable(new IosgramMusicLibrary$$ExternalSyntheticLambda10(this));
    }

    private /* synthetic */ void lambda$load$2() {
        ArrayList<TLRPC.Message> r0 = readCache();
        final ArrayList r6 = new ArrayList(r0.size());
        Iterator<TLRPC.Message> r1 = r0.iterator();
    L4:
        if (r1.hasNext() == false) goto L8;
        Track r2 = buildDto(this.account, r1.next());
        if (r2 == null) goto L4;
        r6.add(r2);
        goto L4
    L8:
        final HashMap<Long, String> r3 = readTags();
        final HashSet r4 = new HashSet();
        final ArrayList<Playlist> r5 = readPlaylists();
        JSONArray r7 = new JSONArray(prefs().getString("removed_" + this.account, "[]"));     // Catch: Throwable -> L16
        int r8 = 0;
    L11:
        if (r8 >= r7.length()) goto L14;
        r4.add(Long.valueOf(r7.optLong(r8)));     // Catch: Throwable -> L16
        r8 = r8 + 1;
    L14:
        AndroidUtilities.runOnUIThread(new IosgramMusicLibrary$$ExternalSyntheticLambda36(this, r3, r4, r5, r6));
    }

    private /* synthetic */ void lambda$load$1(HashMap r3, HashSet r4, ArrayList r5, ArrayList r6) {
        this.albumTags.putAll(r3);
        this.removed.addAll(r4);
        this.playlists.clear();
        this.playlists.addAll(r5);
        Iterator r7 = r6.iterator();
    L4:
        if (r7.hasNext() == false) goto L6;
        addPreparedDto((Track) r7.next(), false);
        goto L4
    L6:
        syncSafEntriesInternal();
        this.loading = false;
        this.loaded = true;
        if (this.pending.isEmpty() == true) goto L13;
        Iterator<MessageObject> r8 = this.pending.iterator();
    L10:
        if (r8.hasNext() == false) goto L12;
        MessageObject r9 = r8.next();
        this.removed.remove(Long.valueOf(r9.getDocument().id));
        addMessage(r9.messageOwner, true);
        goto L10
    L12:
        this.pending.clear();
        saveRemoved();
        saveCacheAsync();
    L13:
        notifyChanged();
        scanTags();
        refresh(true);
    }

    private boolean visible(Track r4) {
        if (r4 != null) goto L4;
        return false;
    L4:
        if (this.removed.contains(Long.valueOf(r4.docId)) == false) goto L6;
        return false;
    L6:
        if (r4.safLocal == false) goto L8;
        return true;
    L8:
        if (IosgramHiddenChats.isHidden(this.account, r4.dialogId) == true) goto L15;
        return true;
    L15:
        return false;
    }

    public ArrayList<Track> songs() {
        ensureIndex();
        return new ArrayList(this.cSongs);
    }

    public ArrayList<Track> recentlyAdded(int r5) {
        ArrayList<Track> r0 = new ArrayList();
        Iterator<Track> r1 = this.tracks.values().iterator();
    L4:
        if (r1.hasNext() == false) goto L8;
        Track r2 = r1.next();
        if (visible(r2) == false) goto L4;
        r0.add(r2);
        goto L4
    L8:
        Collections.sort(r0, new IosgramMusicLibrary$$ExternalSyntheticLambda25());
        if (r0.size() > r5) goto L11;
        return r0;
    L11:
        return new ArrayList(r0.subList(0, r5));
    }

    static /* synthetic */ int lambda$recentlyAdded$3(Track r0, Track r1) {
        return Integer.compare(r1.date, r0.date);
    }

    private void ensurePlayed() {
        if (this.playedLoaded == true) goto L15;
        this.playedLoaded = true;
        JSONArray r2 = new JSONArray(prefs().getString("played_" + this.account, "[]"));     // Catch: Throwable -> L16
        int r0 = 0;
    L7:
        if (r0 >= r2.length()) goto L18;
        this.played.add(Long.valueOf(r2.optLong(r0)));     // Catch: Throwable -> L16
        r0 = r0 + 1;
    L18:
        JSONObject r1 = new JSONObject(prefs().getString("play_counts_" + this.account, "{}"));     // Catch: Throwable -> L17
        Iterator<String> r3 = r1.keys();     // Catch: Throwable -> L17
    L12:
        if (r3.hasNext() == false) goto L25;
        String r4 = r3.next();     // Catch: Throwable -> L17
        this.playCounts.put(Long.valueOf(Long.parseLong(r4)), Integer.valueOf(r1.optInt(r4, 0)));     // Catch: Throwable -> L17
    L25:
        return;
    L24:
        return;
    }

    public int playCount(long r1) {
        ensurePlayed();
        Integer r0 = this.playCounts.get(Long.valueOf(r1));
        if (r0 != null) goto L5;
        return 0;
    L5:
        return r0.intValue();
    }

    public static void notePlayed(final MessageObject r2) {
        if (r2 == null) goto L16;
    L11:
        th = move-exception;
        FileLog.e(th);
        return;
    L4:
        if (r2.isMusic() == true) goto L6;
        return;
    L6:
        if (r2.getDocument() != null) goto L8;
        return;
    L8:
        if (DialogObject.isEncryptedDialog(r2.getDialogId()) == true) goto L19;
        AndroidUtilities.runOnUIThread(new IosgramMusicLibrary$$ExternalSyntheticLambda26(r2));     // Catch: Throwable -> L11
        return;
    L19:
        return;
    }

    static /* synthetic */ void lambda$notePlayed$4(MessageObject r1) {
        get(r1.currentAccount).onPlayed(r1);
    }

    private void onPlayed(MessageObject r9) {
        ensurePlayed();
        long r0 = r9.getDocument().id;
        this.played.remove(Long.valueOf(r0));
        this.played.add(0, Long.valueOf(r0));
    L4:
        if (this.played.size() <= 60) goto L6;
        ArrayList<Long> r2 = this.played;
        r2.remove(r2.size() - 1);
        goto L4
    L6:
        this.playCounts.put(Long.valueOf(r0), Integer.valueOf(playCount(r0) + 1));
        JSONArray r3 = new JSONArray();
        Iterator<Long> r4 = this.played.iterator();
    L8:
        if (r4.hasNext() == false) goto L10;
        r3.put(r4.next());
        goto L8
    L10:
        JSONObject r5 = new JSONObject();
        Iterator<Map.Entry<Long, Integer>> r6 = this.playCounts.entrySet().iterator();     // Catch: Throwable -> L29
    L13:
        if (r6.hasNext() == false) goto L16;
        Map.Entry<Long, Integer> r7 = r6.next();     // Catch: Throwable -> L29
        r5.put(String.valueOf(r7.getKey()), r7.getValue());     // Catch: Throwable -> L29
    L16:
        prefs().edit().putString("played_" + this.account, r3.toString()).putString("play_counts_" + this.account, r5.toString()).apply();
        if (this.loaded == true) goto L19;
    L27:
        notifyChanged();
        return;
    L19:
        if (r0 <= 0) goto L27;
        if (this.tracks.containsKey(Long.valueOf(r0)) == true) goto L27;
        if (this.removed.contains(Long.valueOf(r0)) == true) goto L27;
        if (addMessage(r9.messageOwner, false) == false) goto L27;
        saveCacheAsync();
        goto L27
    }

    public ArrayList<Track> smartTop25() {
        ensurePlayed();
        ArrayList<Track> r0 = new ArrayList();
        Iterator<Track> r1 = songs().iterator();
    L4:
        if (r1.hasNext() == false) goto L9;
        Track r2 = r1.next();
        if (playCount(r2.docId) <= 0) goto L4;
        r0.add(r2);
        goto L4
    L9:
        if (r0.isEmpty() == false) goto L12;
        r0.addAll(recentlyPlayed(25));
        return r0;
    L12:
        Collections.sort(r0, new IosgramMusicLibrary$$ExternalSyntheticLambda37(this));
        if (r0.size() > 25) goto L15;
        return r0;
    L15:
        return new ArrayList(r0.subList(0, 25));
    }

    private /* synthetic */ int lambda$smartTop25$5(Track r4, Track r5) {
        int r3 = Integer.compare(playCount(r5.docId), playCount(r4.docId));
        if (r3 == 0) goto L6;
        return r3;
    L6:
        return Integer.compare(r5.date, r4.date);
    }

    public ArrayList<Track> smartRarelyPlayed(int r6) {
        ensurePlayed();
        ArrayList<Track> r0 = new ArrayList();
        Iterator<Track> r1 = songs().iterator();
    L4:
        if (r1.hasNext() == false) goto L8;
        Track r2 = r1.next();
        if (playCount(r2.docId) > 1) goto L4;
        r0.add(r2);
        goto L4
    L8:
        Collections.sort(r0, new IosgramMusicLibrary$$ExternalSyntheticLambda28(this));
        if (r0.size() > r6) goto L11;
        return r0;
    L11:
        return new ArrayList(r0.subList(0, r6));
    }

    private /* synthetic */ int lambda$smartRarelyPlayed$6(Track r4, Track r5) {
        int r3 = Integer.compare(playCount(r4.docId), playCount(r5.docId));
        if (r3 == 0) goto L6;
        return r3;
    L6:
        return Integer.compare(r4.date, r5.date);
    }

    public ArrayList<Track> safTracks() {
        ArrayList<Track> r0 = new ArrayList();
        Iterator<Track> r1 = this.tracks.values().iterator();
    L4:
        if (r1.hasNext() == false) goto L10;
        Track r2 = r1.next();
        if (r2.safLocal == false) goto L4;
        if (visible(r2) == false) goto L4;
        r0.add(r2);
        goto L4
    L10:
        Collections.sort(r0, new IosgramMusicLibrary$$ExternalSyntheticLambda32());
        return r0;
    }

    static /* synthetic */ int lambda$safTracks$7(Track r0, Track r1) {
        return compareText(r0.title, r1.title);
    }

    public void syncSafEntries() {
        syncSafEntriesInternal();
        notifyChanged();
    }

    private void syncSafEntriesInternal() {
        Iterator<Map.Entry<Long, Track>> r0 = this.tracks.entrySet().iterator();
    L4:
        if (r0.hasNext() == false) goto L8;
        if (r0.next().getValue().safLocal == false) goto L4;
        r0.remove();
        goto L4
    L8:
        long r1 = UserConfig.getInstance(this.account).getClientUserId();
        Iterator<IosgramSafMusic.SafEntry> r2 = IosgramSafMusic.entries().iterator();
    L10:
        if (r2.hasNext() == false) goto L20;
        IosgramSafMusic.SafEntry r3 = r2.next();
        TLRPC.TL_message r4 = IosgramSafMusic.buildSyntheticMessage(r3, r1);
        Track r5 = new Track();
        r5.account = this.account;
        r5.docId = r3.docId;
        r5.dialogId = r1;
        r5.msgId = r4.id;
        r5.duration = r3.durationSec;
        r5.mediaExists = true;
        r5.safLocal = true;
        r5.messageOwner = r4;
        r5.title = r3.title;
        if (r3.artist == null) goto L14;
        String r6 = r3.artist;
    L15:
        r5.artist = r6;
        if (TextUtils.isEmpty(r3.album) == true) goto L18;
        String r7 = r3.album;
    L19:
        r5.album = r7;
        r5.trackNum = r3.trackNum;
        r5.date = r3.dateSec;
        applyEdit(r5);
        this.tracks.put(Long.valueOf(r5.docId), r5);
        goto L10
    L18:
        r7 = null;
        goto L19
    L14:
        r6 = "";
        goto L15
    }

    public ArrayList<Track> recentlyPlayed(int r5) {
        ensurePlayed();
        ArrayList<Track> r0 = new ArrayList();
        Iterator<Long> r1 = this.played.iterator();
    L4:
        if (r1.hasNext() == false) goto L10;
        Long r2 = r1.next();
        Track r3 = this.tracks.get(r2);
        if (visible(r3) == false) goto L9;
        r0.add(r3);
    L9:
        if (r0.size() < r5) goto L4;
    L10:
        return r0;
    }

    public void searchServer(String r12, final Utilities.Callback<ArrayList<MessageObject>> r13) {
        ConnectionsManager r1 = ConnectionsManager.getInstance(this.account);
        int r2 = this.searchReq;
        if (r2 == 0) goto L5;
        r1.cancelRequest(r2, true);
        this.searchReq = 0;
    L5:
        int r3 = this.searchPostsReq;
        if (r3 == 0) goto L8;
        r1.cancelRequest(r3, true);
        this.searchPostsReq = 0;
    L8:
        final int r4 = this.searchGen + 1;
        this.searchGen = r4;
        this.lastSearchError = null;
        if (TextUtils.isEmpty(r12) == false) goto L12;
        r13.run(new ArrayList());
        return;
    L12:
        final ArrayList<MessageObject> r5 = new ArrayList();
        final ArrayList<MessageObject> r7 = new ArrayList();
        final int[] r6 = {2};
        HashSet<Long> r8 = new HashSet();
        final boolean[] r9 = {false};
        Runnable r10 = new IosgramMusicLibrary$$ExternalSyntheticLambda29(this, r4, r9, r6, r5, r7, r13);
        AndroidUtilities.cancelRunOnUIThread(this.searchTimeout);
        Runnable r0 = new IosgramMusicLibrary$$ExternalSyntheticLambda30(this, r4, r9, r5, r7, r13);
        this.searchTimeout = r0;
        AndroidUtilities.runOnUIThread(r0, 20000);
        searchGlobalPage(r12, r4, 0, new TLRPC.TL_inputPeerEmpty(), 0, 0, r5, r8, r10);
        searchPostsPage(r12, r4, 0, new TLRPC.TL_inputPeerEmpty(), 0, 0, r7, r8, r10);
    }

    private /* synthetic */ void lambda$searchServer$8(int r3, boolean[] r4, int[] r5, ArrayList r6, ArrayList r7, Utilities.Callback r8) {
        if (r3 == this.searchGen) goto L5;
        return;
    L5:
        if (r4[0] == true) goto L11;
        int r0 = r5[0] - 1;
        r5[0] = r0;
        if (r0 > 0) goto L12;
        r4[0] = true;
        AndroidUtilities.cancelRunOnUIThread(this.searchTimeout);
        ArrayList r2 = new ArrayList(r6);
        r2.addAll(r7);
        r8.run(r2);
        return;
    L12:
        return;
    }

    private /* synthetic */ void lambda$searchServer$9(int r2, boolean[] r3, ArrayList r4, ArrayList r5, Utilities.Callback r6) {
        if (r2 == this.searchGen) goto L5;
        return;
    L5:
        if (r3[0] == true) goto L14;
        r3[0] = true;
        ArrayList r7 = new ArrayList(r4);
        r7.addAll(r5);
        if (r7.isEmpty() == true) goto L9;
    L11:
        r6.run(r7);
        return;
    L9:
        if (this.lastSearchError != null) goto L11;
        this.lastSearchError = IosgramConfig.t("сервер не ответил за 20 с (проверьте сеть / прокси)", "no server reply in 20 s (check the network / proxy)");
        goto L11
    }

    private static TLRPC.InputPeer lastPeer(TLRPC.messages_Messages r2, int r3) {
        if (r2.messages.isEmpty() == true) goto L5;
        TLRPC.InputPeer r4 = MessagesController.getInstance(r3).getInputPeer(MessageObject.getDialogId((TLRPC.Message) r2.messages.get(r2.messages.size() - 1)));
        if (r4 == null) goto L9;
        return r4;
    L9:
        return new TLRPC.TL_inputPeerEmpty();
    L5:
        return new TLRPC.TL_inputPeerEmpty();
    }

    private void searchGlobalPage(final String r4, final int r5, int r6, TLRPC.InputPeer r7, int r8, final int r9, final ArrayList<MessageObject> r10, final HashSet<Long> r11, final Runnable r12) {
        ConnectionsManager r0 = ConnectionsManager.getInstance(this.account);
        TLRPC.TL_messages_searchGlobal r1 = new TLRPC.TL_messages_searchGlobal();
        r1.filter = new TLRPC.TL_inputMessagesFilterMusic();
        r1.q = r4;
        r1.limit = 50;
        r1.offset_rate = r6;
        r1.offset_peer = r7;
        r1.offset_id = r8;
        this.searchReq = r0.sendRequest(r1, new IosgramMusicLibrary$$ExternalSyntheticLambda21(this, r5, r9, r10, r11, r4, r12));
    }

    private /* synthetic */ void lambda$searchGlobalPage$12(final int r11, final int r12, final ArrayList r13, final HashSet r14, final String r15, final Runnable r16, final TLObject r17, final TLRPC$TL_error r18) {
        AndroidUtilities.runOnUIThread(new IosgramMusicLibrary$$ExternalSyntheticLambda7(this, r11, r18, r12, r17, r13, r14, r15, r16));
    }

    private /* synthetic */ void lambda$searchGlobalPage$11(int r11, TLRPC$TL_error r12, int r13, TLObject r14, ArrayList r15, HashSet r16, String r17, Runnable r18) {
        this.searchReq = 0;
        if (r11 == this.searchGen) goto L5;
        return;
    L5:
        if (r12 == null) goto L9;
        if (r13 != 0) goto L9;
        this.lastSearchError = r12.text;
    L9:
        if ((r14 instanceof TLRPC.messages_Messages) == false) goto L20;
        TLRPC.messages_Messages r19 = (TLRPC.messages_Messages) r14;
        collectMusic(r19, r15, r16);
        if (r13 >= 2) goto L20;
        if (r15.size() >= 60) goto L20;
        if (r19.messages.size() < 20) goto L20;
        if (r19.next_rate == 0) goto L20;
        searchGlobalPage(r17, r11, r19.next_rate, lastPeer(r19, this.account), ((TLRPC.Message) r19.messages.get(r19.messages.size() - 1)).id, r13 + 1, r15, r16, r18);
        return;
    L20:
        r18.run();
    }

    private void searchPostsPage(final String r4, final int r5, int r6, TLRPC.InputPeer r7, int r8, final int r9, final ArrayList<MessageObject> r10, final HashSet<Long> r11, final Runnable r12) {
        ConnectionsManager r0 = ConnectionsManager.getInstance(this.account);
        TLRPC.TL_channels_searchPosts r1 = new TLRPC.TL_channels_searchPosts();
        r1.flags |= 2;
        r1.query = r4;
        r1.limit = 100;
        r1.offset_rate = r6;
        r1.offset_peer = r7;
        r1.offset_id = r8;
        this.searchPostsReq = r0.sendRequest(r1, new IosgramMusicLibrary$$ExternalSyntheticLambda3(this, r5, r9, r4, r10, r11, r12));
    }

    private /* synthetic */ void lambda$searchPostsPage$14(final int r11, final int r12, final String r13, final ArrayList r14, final HashSet r15, final Runnable r16, final TLObject r17, final TLRPC$TL_error r18) {
        AndroidUtilities.runOnUIThread(new IosgramMusicLibrary$$ExternalSyntheticLambda17(this, r11, r18, r12, r13, r14, r15, r16, r17));
    }

    private /* synthetic */ void lambda$searchPostsPage$13(int r11, TLRPC$TL_error r12, int r13, String r14, ArrayList r15, HashSet r16, Runnable r17, TLObject r18) {
        this.searchPostsReq = 0;
        if (r11 == this.searchGen) goto L5;
        return;
    L5:
        if (r12 == null) goto L19;
        if (r13 != 0) goto L19;
        if (this.lastSearchError == null) goto L10;
    L16:
        searchPublicFree(r14, r11, r15, r16, r17);
        return;
    L10:
        if (r12.text == null) goto L16;
        if (r12.text.startsWith("FLOOD") == false) goto L14;
    L15:
        this.lastSearchError = r12.text;
        goto L16
    L14:
        if (r12.text.contains("AUTH") == false) goto L16;
    L19:
        if ((r18 instanceof TLRPC.messages_Messages) == false) goto L30;
        TLRPC.messages_Messages r0 = (TLRPC.messages_Messages) r18;
        collectMusic(r0, r15, r16);
        if (r13 >= 3) goto L30;
        if (r15.size() >= 40) goto L30;
        if (r0.messages.isEmpty() == true) goto L30;
        if (r0.next_rate == 0) goto L30;
        searchPostsPage(r14, r11, r0.next_rate, lastPeer(r0, this.account), ((TLRPC.Message) r0.messages.get(r0.messages.size() - 1)).id, r13 + 1, r15, r16, r17);
        return;
    L30:
        r17.run();
    }

    private void searchPublicFree(String r11, final int r12, final ArrayList<MessageObject> r13, final HashSet<Long> r14, final Runnable r15) {
        final ConnectionsManager r7 = ConnectionsManager.getInstance(this.account);
        ArrayList r0 = new ArrayList();
        String r2 = r11.replaceAll("[^\\p{L}\\p{N}_]", "");
        if (r2.length() < 2) goto L5;
        r0.add(r2);
    L5:
        String[] r3 = r11.split("[^\\p{L}\\p{N}_]+");
        int r4 = r3.length;
        int r5 = 0;
    L6:
        if (r5 >= r4) goto L15;
        String r6 = r3[r5];
        if (r6.length() < 3) goto L14;
        if (r0.contains(r6) == true) goto L14;
        if (r0.size() >= 3) goto L14;
        r0.add(r6);
    L14:
        r5 = r5 + 1;
        goto L6
    L15:
        final int[] r8 = {r0.size() + 1};
        final Runnable r9 = new IosgramMusicLibrary$$ExternalSyntheticLambda12(this, r12, r8, r15);
        Iterator r10 = r0.iterator();
    L17:
        if (r10.hasNext() == false) goto L19;
        String r1 = (String) r10.next();
        TLRPC.TL_channels_searchPosts r16 = new TLRPC.TL_channels_searchPosts();
        r16.flags |= 1;
        r16.hashtag = r1;
        r16.limit = 100;
        r16.offset_peer = new TLRPC.TL_inputPeerEmpty();
        final Runnable r17 = r9;
        r9 = r17;
        r7.sendRequest(r16, new IosgramMusicLibrary$$ExternalSyntheticLambda13(this, r12, r13, r14, r17));
        goto L17
    L19:
        TLRPC.TL_contacts_search r18 = new TLRPC.TL_contacts_search();
        r18.q = r11;
        r18.limit = 20;
        r7.sendRequest(r18, new IosgramMusicLibrary$$ExternalSyntheticLambda14(this, r12, r9, r7, r13, r14));
    }

    private /* synthetic */ void lambda$searchPublicFree$15(int r1, int[] r2, Runnable r3) {
        if (r1 != this.searchGen) goto L8;
        int r4 = r2[0] - 1;
        r2[0] = r4;
        if (r4 != 0) goto L9;
        r3.run();
        return;
    L9:
        return;
    }

    private /* synthetic */ void lambda$searchPublicFree$17(final int r2, final ArrayList r3, final HashSet r4, final Runnable r5, final TLObject r6, TLRPC$TL_error r7) {
        AndroidUtilities.runOnUIThread(new IosgramMusicLibrary$$ExternalSyntheticLambda6(this, r2, r6, r3, r4, r5));
    }

    private /* synthetic */ void lambda$searchPublicFree$16(int r2, TLObject r3, ArrayList r4, HashSet r5, Runnable r6) {
        if (r2 == this.searchGen) goto L6;
        return;
    L6:
        if ((r3 instanceof TLRPC.messages_Messages) == false) goto L8;
        collectMusic((TLRPC.messages_Messages) r3, r4, r5);
    L8:
        r6.run();
    }

    private /* synthetic */ void lambda$searchPublicFree$21(final int r1, final Runnable r2, final ConnectionsManager r3, final ArrayList r4, final HashSet r5, final TLObject r6, TLRPC$TL_error r7) {
        AndroidUtilities.runOnUIThread(new IosgramMusicLibrary$$ExternalSyntheticLambda31(this, r1, r6, r2, r3, r4, r5));
    }

    private /* synthetic */ void lambda$searchPublicFree$20(final int r10, TLObject r11, final Runnable r12, ConnectionsManager r13, final ArrayList r14, final HashSet r15) {
        if (r10 != this.searchGen) goto L22;
        ArrayList r0 = new ArrayList();
        if ((r11 instanceof TLRPC.TL_contacts_found) == false) goto L15;
        TLRPC.TL_contacts_found r16 = (TLRPC.TL_contacts_found) r11;
        MessagesController.getInstance(this.account).putChats(r16.chats, false);
        MessagesController.getInstance(this.account).putUsers(r16.users, false);
        Iterator r17 = r16.chats.iterator();
    L8:
        if (r17.hasNext() == false) goto L15;
        TLRPC.Chat r1 = (TLRPC.Chat) r17.next();
        if (ChatObject.isChannelAndNotMegaGroup(r1) == false) goto L8;
        if (r0.size() >= 6) goto L8;
        r0.add(r1);
    L15:
        if (r0.isEmpty() == false) goto L18;
        r12.run();
        return;
    L18:
        final int[] r6 = {r0.size()};
        Iterator r18 = r0.iterator();
    L20:
        if (r18.hasNext() == false) goto L31;
        TLRPC.Chat r2 = (TLRPC.Chat) r18.next();
        TLRPC.TL_messages_search r8 = new TLRPC.TL_messages_search();
        r8.peer = MessagesController.getInputPeer(r2);
        r8.q = "";
        r8.filter = new TLRPC.TL_inputMessagesFilterMusic();
        r8.limit = 20;
        r13.sendRequest(r8, new IosgramMusicLibrary$$ExternalSyntheticLambda19(this, r10, r14, r15, r6, r12));
        goto L20
    L31:
        return;
    }

    private /* synthetic */ void lambda$searchPublicFree$19(final int r1, final ArrayList r2, final HashSet r3, final int[] r4, final Runnable r5, final TLObject r6, TLRPC$TL_error r7) {
        AndroidUtilities.runOnUIThread(new IosgramMusicLibrary$$ExternalSyntheticLambda27(this, r1, r6, r2, r3, r4, r5));
    }

    private /* synthetic */ void lambda$searchPublicFree$18(int r2, TLObject r3, ArrayList r4, HashSet r5, int[] r6, Runnable r7) {
        if (r2 == this.searchGen) goto L5;
        return;
    L5:
        if ((r3 instanceof TLRPC.messages_Messages) == false) goto L7;
        collectMusic((TLRPC.messages_Messages) r3, r4, r5);
    L7:
        int r8 = r6[0] - 1;
        r6[0] = r8;
        if (r8 != 0) goto L12;
        r7.run();
        return;
    }

    private void collectMusic(TLRPC.messages_Messages r6, ArrayList<MessageObject> r7, HashSet<Long> r8) {
        MessagesController r0 = MessagesController.getInstance(this.account);
        r0.putUsers(r6.users, false);
        r0.putChats(r6.chats, false);
        Iterator r9 = r6.messages.iterator();
    L4:
        if (r9.hasNext() == false) goto L13;
        TLRPC.Message r1 = (TLRPC.Message) r9.next();
        TLRPC.Document r2 = MessageObject.getDocument(r1);
        if (r2 == null) goto L4;
        if (MessageObject.isMusicDocument(r2) == false) goto L4;
        if (r8.add(Long.valueOf(r2.id)) == false) goto L4;
        r7.add(new MessageObject(this.account, r1, false, true));     // Catch: Throwable -> L14
        goto L4
    }

    public ArrayList<Track> downloaded() {
        ArrayList<Track> r0 = new ArrayList();
        Iterator<Track> r1 = songs().iterator();
    L4:
        if (r1.hasNext() == false) goto L8;
        Track r2 = r1.next();
        if (isDownloaded(r2) == false) goto L4;
        r0.add(r2);
        goto L4
    L8:
        return r0;
    }

    public boolean isDownloaded(Track r3) {
        if (r3 != null) goto L4;
        return false;
    L4:
        if (r3.safLocal == false) goto L6;
        return true;
    L6:
        if (this.downloadedDocs.contains(Long.valueOf(r3.docId)) == false) goto L8;
        return true;
    L8:
        if (r3.mediaExists == false) goto L15;
        return true;
    L15:
        return false;
    }

    private boolean fileExists(Track r5) {
        if (r5.safLocal == false) goto L7;
        return true;
    L7:
        if (r5.messageOwner != null) goto L10;
        return false;
    L10:
        if (TextUtils.isEmpty(r5.messageOwner.attachPath) == false) goto L12;
    L14:
        File r4 = FileLoader.getInstance(this.account).getPathToMessage(r5.messageOwner);     // Catch: Throwable -> L20
        if (r4 == null) goto L19;
        if (r4.exists() == false) goto L19;
        return true;
    L12:
        if (new File(r5.messageOwner.attachPath).exists() == false) goto L14;
        return true;
    L19:
        return false;
    }

    public ArrayList<Track> liked() {
        ArrayList<Track> r0 = new ArrayList();
        ArrayList<IosgramMusicLikes.Entry> r1 = IosgramMusicLikes.all();
        int r2 = r1.size() - 1;
    L3:
        if (r2 < 0) goto L14;
        IosgramMusicLikes.Entry r3 = r1.get(r2);
        if (r3.account != this.account) goto L13;
        Track r4 = this.tracks.get(Long.valueOf(r3.documentId));
        if (r4 == null) goto L13;
        if (r4.safLocal == false) goto L11;
    L12:
        r0.add(r4);
        goto L13
    L11:
        if (IosgramHiddenChats.isHidden(this.account, r4.dialogId) == false) goto L12;
    L13:
        r2 = r2 - 1;
        goto L3
    L14:
        return r0;
    }

    public static String artistKey(String r4) {
        if (r4 != null) goto L5;
        return "";
    L5:
        HashMap<String, String> r0 = ARTIST_KEYS;
        monitor-enter(r0);
        String r1 = r0.get(r4);     // Catch: Throwable -> L26
        if (r1 == null) goto L11;
        monitor-exit(r0);     // Catch: Throwable -> L26
        return r1;
    L11:
        monitor-exit(r0);     // Catch: Throwable -> L26
        String r2 = computeArtistKey(r4);
        monitor-enter(r0);
    L22:
        th = move-exception;
        throw th;
    L15:
        if (r0.size() <= 50000) goto L17;
        r0.clear();     // Catch: Throwable -> L22
    L17:
        r0.put(r4, r2);     // Catch: Throwable -> L22
        monitor-exit(r0);     // Catch: Throwable -> L22
        return r2;
    L26:
        th = move-exception;
        throw th;
    }

    private static String computeArtistKey(String r6) {
        String r7 = FEAT_TAIL.matcher(FEAT_BRACKETS.matcher(Normalizer.normalize(r6, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)).replaceAll(" ")).replaceAll(" ");
        StringBuilder r0 = new StringBuilder(r7.length());
        int r2 = 0;
        boolean r3 = false;
    L4:
        if (r2 >= r7.length()) goto L15;
        char r4 = r7.charAt(r2);
        if (Character.isLetterOrDigit(r4) == false) goto L12;
        if (r3 == true) goto L9;
    L11:
        r0.append(latinLook(r4));
        r3 = false;
    L13:
        r2 = r2 + 1;
        goto L4
    L9:
        if (r0.length() <= 0) goto L11;
        r0.append(' ');
        goto L11
    L12:
        r3 = true;
        goto L13
    L15:
        return r0.toString();
    }

    public ArrayList<String> artists() {
        ensureIndex();
        return new ArrayList(this.cArtists);
    }

    public ArrayList<Track> songsOf(String r1) {
        ensureIndex();
        HashMap<String, ArrayList<Track>> r0 = this.cByArtist;
        if (r1 != null) goto L5;
        String r2 = "";
    L6:
        ArrayList<Track> r3 = r0.get(artistKey(r2));
        if (r3 != null) goto L11;
        return new ArrayList();
    L11:
        return new ArrayList(r3);
    L5:
        r2 = r1.trim();
        goto L6
    }

    public Track firstSongOf(String r1) {
        ensureIndex();
        HashMap<String, ArrayList<Track>> r0 = this.cByArtist;
        if (r1 != null) goto L5;
        String r2 = "";
    L6:
        ArrayList<Track> r3 = r0.get(artistKey(r2));
        if (r3 != null) goto L9;
        return null;
    L9:
        if (r3.isEmpty() == false) goto L11;
        return null;
    L11:
        return r3.get(0);
    L5:
        r2 = r1.trim();
        goto L6
    }

    public ArrayList<Track> recommendations(int r11) {
        final HashMap r0 = new HashMap();
        HashSet r1 = new HashSet();
        Iterator<Track> r2 = recentlyPlayed(200).iterator();
    L3:
        int r4 = 0;
        if (r2.hasNext() == false) goto L9;
        Track r3 = r2.next();
        r1.add(Long.valueOf(r3.docId));
        String r5 = artistKey(r3.artistOrUnknown());
        Integer r6 = (Integer) r0.get(r5);
        if (r6 == null) goto L8;
        r4 = r6.intValue();
    L8:
        r0.put(r5, Integer.valueOf(r4 + 1));
        goto L3
    L9:
        Iterator<Track> r7 = liked().iterator();
    L11:
        if (r7.hasNext() == false) goto L17;
        Track r8 = r7.next();
        r1.add(Long.valueOf(r8.docId));
        String r9 = artistKey(r8.artistOrUnknown());
        Integer r10 = (Integer) r0.get(r9);
        if (r10 != null) goto L15;
        int r12 = 0;
    L16:
        r0.put(r9, Integer.valueOf(r12 + 3));
        goto L11
    L15:
        r12 = r10.intValue();
        goto L16
    L17:
        ArrayList<Track> r13 = new ArrayList();
        if (r0.isEmpty() == false) goto L38;
        HashMap r14 = new HashMap();
        Iterator<Track> r15 = songs().iterator();
    L21:
        if (r15.hasNext() == false) goto L29;
        Track r16 = r15.next();
        if (TextUtils.isEmpty(r16.artist) == true) goto L21;
        String r17 = artistKey(r16.artist);
        Integer r18 = (Integer) r14.get(r17);
        if (r18 != null) goto L27;
        int r19 = 1;
    L28:
        r14.put(r17, Integer.valueOf(r19));
        goto L21
    L27:
        r19 = r18.intValue() + 1;
        goto L28
    L29:
        ArrayList r20 = new ArrayList(r14.entrySet());
        Collections.sort(r20, new IosgramMusicLibrary$$ExternalSyntheticLambda38());
    L31:
        if (r4 >= Math.min(8, r20.size())) goto L37;
        if (((Integer) ((Map.Entry) r20.get(r4)).getValue()).intValue() < 2) goto L35;
        r0.put((String) ((Map.Entry) r20.get(r4)).getKey(), (Integer) ((Map.Entry) r20.get(r4)).getValue());
    L35:
        r4 = r4 + 1;
        goto L31
    L37:
        if (r0.isEmpty() == false) goto L38;
    L59:
        return r13;
    L38:
        ArrayList r21 = new ArrayList();
        Iterator<Track> r110 = songs().iterator();
    L40:
        if (r110.hasNext() == false) goto L48;
        Track r22 = r110.next();
        if (r1.contains(Long.valueOf(r22.docId)) == true) goto L40;
        if (TextUtils.isEmpty(r22.artist) == true) goto L40;
        if (r0.containsKey(artistKey(r22.artist)) == false) goto L40;
        r21.add(r22);
        goto L40
    L48:
        Collections.sort(r21, new IosgramMusicLibrary$$ExternalSyntheticLambda39(r0));
        HashMap r111 = new HashMap();
        Iterator r23 = r21.iterator();
    L50:
        if (r23.hasNext() == false) goto L59;
        Track r24 = (Track) r23.next();
        String r25 = artistKey(r24.artist);
        Integer r26 = (Integer) r111.get(r25);
        if (r26 == null) goto L56;
        if (r26.intValue() >= 3) goto L50;
        int r27 = r26.intValue() + 1;
    L57:
        r111.put(r25, Integer.valueOf(r27));
        r13.add(r24);
        if (r13.size() < r11) goto L50;
    L56:
        r27 = 1;
        goto L57
    }

    static /* synthetic */ int lambda$recommendations$22(Map.Entry r0, Map.Entry r1) {
        return Integer.compare(((Integer) r1.getValue()).intValue(), ((Integer) r0.getValue()).intValue());
    }

    static /* synthetic */ int lambda$recommendations$23(HashMap r2, Track r3, Track r4) {
        int r0 = ((Integer) r2.get(artistKey(r3.artist))).intValue();
        int r5 = ((Integer) r2.get(artistKey(r4.artist))).intValue();
        if (r0 == r5) goto L7;
        return Integer.compare(r5, r0);
    L7:
        return Integer.compare(r4.date, r3.date);
    }

    private void applyEdit(Track r3) {
        IosgramMusicEdits.Edit r2 = IosgramMusicEdits.get(r3.docId);
        String r0 = null;
        if (r2 != null) goto L7;
        r3.albumArtist = null;
        return;
    L7:
        if (TextUtils.isEmpty(r2.title) == true) goto L10;
        r3.title = r2.title;
    L10:
        if (r2.artist == null) goto L13;
        r3.artist = r2.artist;
    L13:
        if (r2.album != null) goto L15;
    L18:
        r3.albumArtist = r2.albumArtist;
        if (r2.ungroup == false) goto L22;
        r3.groupedId = 0;
        return;
    L22:
        return;
    L15:
        if (r2.album.isEmpty() == true) goto L17;
        r0 = r2.album;
    L17:
        r3.album = r0;
        goto L18
    }

    public void editsChanged() {
        Iterator<Track> r0 = this.tracks.values().iterator();
    L4:
        if (r0.hasNext() == false) goto L19;
        Track r1 = r0.next();
        if (r1.safLocal == true) goto L18;
        if (r1.messageOwner == null) goto L18;
        TLRPC.Document r2 = MessageObject.getDocument(r1.messageOwner);
        if (r2 == null) goto L12;
        r1.title = extractTitle(r2);
        r1.artist = extractArtist(r2);
    L12:
        String r3 = this.albumTags.get(Long.valueOf(r1.docId));
        if (r3 != null) goto L15;
    L16:
        r3 = null;
    L17:
        r1.album = r3;
        r1.groupedId = r1.messageOwner.grouped_id;
        goto L18
    L15:
        if (r3.isEmpty() == false) goto L17;
    L18:
        applyEdit(r1);
        goto L4
    L19:
        notifyChanged();
    }

    private String albumOf(Track r7) {
        if (TextUtils.isEmpty(r7.album) == false) goto L5;
        return null;
    L5:
        String r0 = normName(r7.album);
        if (r0.isEmpty() == false) goto L9;
        return null;
    L9:
        if (r0.equals(normName(r7.albumArtistOrArtist())) == true) goto L15;
        if (r0.equals(normName(r7.artist)) == true) goto L15;
        return r7.album;
    L15:
        if (r7.groupedId != 0) goto L31;
        if (IosgramMusicEdits.get(r7.docId) != null) goto L31;
        Iterator<Track> r6 = this.tracks.values().iterator();
        int r2 = 0;
    L20:
        if (r6.hasNext() == false) goto L29;
        Track r3 = r6.next();
        if (TextUtils.isEmpty(r3.album) == true) goto L20;
        if (r0.equals(normName(r3.album)) == false) goto L20;
        r2 = r2 + 1;
        if (r2 < 2) goto L20;
        return r7.album;
    L29:
        return null;
    L31:
        return r7.album;
    }

    public ArrayList<Album> albums() {
        loadOnlineAlbums();
        long r0 = (stamp() * 31) + ((long) this.onlineAlbums.size());
        if (r0 == this.albumsStamp) goto L6;
        this.albumsStamp = r0;
        this.cAlbums = mergeSameTitle(computeAlbums());
    L6:
        return new ArrayList(this.cAlbums);
    }

    public static String titleKey(String r2) {
        return "t:" + normName(r2);
    }

    private static ArrayList<Album> mergeSameTitle(ArrayList<Album> r15) {
        String r0 = IosgramConfig.t("Неизвестный альбом", "Unknown Album");
        LinkedHashMap r1 = new LinkedHashMap();
        ArrayList<Album> r2 = new ArrayList();
        Iterator<Album> r16 = r15.iterator();
    L3:
        String r4 = "__unknown__";
        if (r16.hasNext() == false) goto L14;
        Album r3 = r16.next();
        if (TextUtils.isEmpty(r3.title) == false) goto L8;
    L10:
        ArrayList r5 = (ArrayList) r1.get(r4);
        if (r5 != null) goto L13;
        r5 = new ArrayList();
        r1.put(r4, r5);
    L13:
        r5.add(r3);
        goto L3
    L8:
        if (r0.equals(r3.title) == true) goto L10;
        r4 = normName(r3.title) + "|" + artistKey(r3.artist);
        goto L10
    L14:
        Iterator r17 = r1.entrySet().iterator();
    L16:
        if (r17.hasNext() == false) goto L58;
        Map.Entry r6 = (Map.Entry) r17.next();
        ArrayList r7 = (ArrayList) r6.getValue();
        boolean r8 = "__unknown__".equals(r6.getKey());
        int r9 = 0;
        if (r7.size() != 1) goto L21;
        if (r8 == true) goto L21;
        r2.add((Album) r7.get(0));
    L21:
        Album r10 = new Album();
        if (r8 == false) goto L24;
        String r11 = "t:__unknown__";
    L25:
        r10.key = r11;
        if (r8 == false) goto L28;
        String r12 = r0;
    L29:
        r10.title = r12;
        HashSet r13 = new HashSet();
        HashMap r14 = new HashMap();
        HashMap r18 = new HashMap();
        Iterator r19 = r7.iterator();
    L31:
        if (r19.hasNext() == false) goto L44;
        Album r110 = (Album) r19.next();
        r10.date = Math.max(r10.date, r110.date);
        Iterator<Track> r111 = r110.tracks.iterator();
    L34:
        if (r111.hasNext() == false) goto L31;
        Track r112 = r111.next();
        if (r13.add(Long.valueOf(r112.docId)) == false) goto L34;
        r10.tracks.add(r112);
        String r113 = artistKey(r112.albumArtistOrArtist());
        Integer r114 = (Integer) r14.get(r113);
        if (r114 != null) goto L40;
        int r115 = 1;
    L41:
        r14.put(r113, Integer.valueOf(r115));
        if (r18.containsKey(r113) == true) goto L34;
        r18.put(r113, r112.albumArtistOrArtist());
        goto L34
    L40:
        r115 = r114.intValue() + 1;
        goto L41
    L44:
        Iterator r20 = r14.entrySet().iterator();
        String r21 = null;
    L46:
        if (r20.hasNext() == false) goto L50;
        Map.Entry r116 = (Map.Entry) r20.next();
        if (((Integer) r116.getValue()).intValue() <= r9) goto L46;
        int r22 = ((Integer) r116.getValue()).intValue();
        r9 = r22;
        r21 = (String) r116.getKey();
        goto L46
    L50:
        if (r21 != null) goto L52;
    L56:
        String r23 = IosgramConfig.t("Разные артисты", "Various Artists");
    L57:
        r10.artist = r23;
        Collections.sort(r10.tracks, new IosgramMusicLibrary$$ExternalSyntheticLambda34());
        r2.add(r10);
        goto L16
    L52:
        if (r14.size() != 1) goto L54;
    L55:
        r23 = (String) r18.get(r21);
        goto L57
    L54:
        if ((r9 << 1) <= r10.tracks.size()) goto L56;
    L28:
        r12 = ((Album) r7.get(0)).title;
        goto L29
    L24:
        r11 = "a:" + ((String) r6.getKey());
        goto L25
    L58:
        Collections.sort(r2, new IosgramMusicLibrary$$ExternalSyntheticLambda35());
        return r2;
    }

    static /* synthetic */ int lambda$mergeSameTitle$24(Track r0, Track r1) {
        return Integer.compare(r0.msgId, r1.msgId);
    }

    static /* synthetic */ int lambda$mergeSameTitle$25(Album r0, Album r1) {
        return compareText(r0.title, r1.title);
    }

    private ArrayList<Album> computeAlbums() {
        LinkedHashMap r0 = new LinkedHashMap();
        HashMap r1 = new HashMap();
        Iterator<Track> r2 = this.tracks.values().iterator();
    L3:
        int r4 = 1;
        if (r2.hasNext() == false) goto L13;
        Track r3 = r2.next();
        if (visible(r3) == false) goto L3;
        if (r3.groupedId == 0) goto L3;
        Integer r5 = (Integer) r1.get(Long.valueOf(r3.groupedId));
        Long r6 = Long.valueOf(r3.groupedId);
        if (r5 == null) goto L12;
        r4 = 1 + r5.intValue();
    L12:
        r1.put(r6, Integer.valueOf(r4));
        goto L3
    L13:
        HashMap r7 = new HashMap();
        HashMap r8 = new HashMap();
        HashMap r9 = new HashMap();
        Iterator<Track> r10 = this.tracks.values().iterator();
    L15:
        if (r10.hasNext() == false) goto L37;
        Track r11 = r10.next();
        if (visible(r11) == false) goto L15;
        if (r11.groupedId == 0) goto L15;
        if (TextUtils.isEmpty(albumOf(r11)) == false) goto L23;
    L25:
        HashMap r12 = (HashMap) r9.get(Long.valueOf(r11.groupedId));
        if (r12 != null) goto L28;
        Long r13 = Long.valueOf(r11.groupedId);
        HashMap r14 = new HashMap();
        r9.put(r13, r14);
        r12 = r14;
    L28:
        String r15 = artistKey(r11.albumArtistOrArtist());
        Integer r16 = (Integer) r12.get(r15);
        if (r16 != null) goto L31;
        int r17 = 1;
    L32:
        r12.put(r15, Integer.valueOf(r17));
        if (r8.containsKey(Long.valueOf(r11.groupedId)) == true) goto L15;
        String r18 = this.onlineAlbums.get(Long.valueOf(r11.groupedId));
        if (TextUtils.isEmpty(r18) == true) goto L15;
        r8.put(Long.valueOf(r11.groupedId), r18);
        goto L15
    L31:
        r17 = r16.intValue() + 1;
        goto L32
    L23:
        if (r7.containsKey(Long.valueOf(r11.groupedId)) == true) goto L25;
        r7.put(Long.valueOf(r11.groupedId), makeAlbumKey(albumOf(r11), r11.albumArtistOrArtist()));
        r8.put(Long.valueOf(r11.groupedId), albumOf(r11));
        goto L25
    L37:
        Iterator<Track> r19 = this.tracks.values().iterator();
    L39:
        if (r19.hasNext() == false) goto L74;
        Track r20 = r19.next();
        if (visible(r20) == false) goto L39;
        if (r20.groupedId == 0) goto L48;
        if (r7.containsKey(Long.valueOf(r20.groupedId)) == false) goto L48;
        String r21 = (String) r7.get(Long.valueOf(r20.groupedId));
        String r110 = (String) r8.get(Long.valueOf(r20.groupedId));
    L65:
        if (r21 == null) goto L39;
        Album r111 = (Album) r0.get(r21);
        if (r111 != null) goto L70;
        r111 = new Album();
        r111.key = r21;
        r111.title = r110;
        r111.artist = r20.albumArtistOrArtist();
        r0.put(r21, r111);
    L70:
        if (r111.title != null) goto L73;
        if (r110 == null) goto L73;
        r111.title = r110;
    L73:
        r111.tracks.add(r20);
        r111.date = Math.max(r111.date, r20.date);
    L48:
        if (TextUtils.isEmpty(albumOf(r20)) == true) goto L51;
        r21 = makeAlbumKey(albumOf(r20), r20.albumArtistOrArtist());
        r110 = albumOf(r20);
        goto L65
    L51:
        if (r20.groupedId == 0) goto L64;
        Integer r22 = (Integer) r1.get(Long.valueOf(r20.groupedId));
        HashMap r112 = (HashMap) r9.get(Long.valueOf(r20.groupedId));
        int r113 = 0;
        if (r112 == null) goto L58;
        Iterator r114 = r112.values().iterator();
    L56:
        if (r114.hasNext() == false) goto L58;
        r113 = Math.max(r113, ((Integer) r114.next()).intValue());
    L58:
        if (r22 == null) goto L64;
        if (r22.intValue() < 2) goto L64;
        if ((r113 * 10) < (r22.intValue() * 6)) goto L64;
        r21 = "g:" + r20.groupedId;
        r110 = (String) r8.get(Long.valueOf(r20.groupedId));
    L64:
        r21 = null;
        r110 = null;
        goto L65
    L74:
        ArrayList<Album> r23 = new ArrayList(r0.values());
        Iterator<Album> r24 = r23.iterator();
    L76:
        if (r24.hasNext() == false) goto L89;
        Album r25 = r24.next();
        if (r25.title != null) goto L88;
        Iterator<Track> r26 = r25.tracks.iterator();
    L81:
        if (r26.hasNext() == false) goto L86;
        Track r27 = r26.next();
        if (TextUtils.isEmpty(albumOf(r27)) == true) goto L81;
        r25.title = albumOf(r27);
    L86:
        if (r25.title != null) goto L88;
        r25.title = IosgramConfig.t("Неизвестный альбом", "Unknown Album");
    L88:
        Collections.sort(r25.tracks, new IosgramMusicLibrary$$ExternalSyntheticLambda40());
        goto L76
    L89:
        Collections.sort(r23, new IosgramMusicLibrary$$ExternalSyntheticLambda41());
        return r23;
    }

    static /* synthetic */ int lambda$computeAlbums$26(Album r0, Album r1) {
        return compareText(r0.title, r1.title);
    }

    public static String makeAlbumKey(String r2, String r3) {
        StringBuilder r0 = new StringBuilder("a:");
        if (r2 != null) goto L5;
        String r4 = "";
    L6:
        r0.append(r4);
        r0.append("|");
        r0.append(artistKey(r3));
        return r0.toString();
    L5:
        r4 = r2.trim().toLowerCase(Locale.ROOT);
        goto L6
    }

    private static int compareAlbumTracks(Track r4, Track r5) {
        if (r4.trackNum > 0) goto L5;
    L10:
        boolean r1 = false;
        if (r4.trackNum <= 0) goto L13;
        boolean r0 = true;
    L15:
        if (r5.trackNum <= 0) goto L17;
        r1 = true;
    L17:
        if (r0 == r1) goto L24;
        if (r4.trackNum <= 0) goto L22;
        return -1;
    L22:
        return 1;
    L24:
        return Integer.compare(r4.msgId, r5.msgId);
    L13:
        r0 = false;
        goto L15
    L5:
        if (r5.trackNum <= 0) goto L10;
        if (r4.trackNum == r5.trackNum) goto L10;
        return Integer.compare(r4.trackNum, r5.trackNum);
    }

    public Album album(String r5) {
        if (r5 != null) goto L5;
        return null;
    L5:
        ArrayList<Album> r4 = albums();
        Iterator<Album> r1 = r4.iterator();
    L7:
        if (r1.hasNext() == false) goto L12;
        Album r2 = r1.next();
        if (r2.key.equals(r5) == false) goto L7;
        return r2;
    L12:
        if (r5.startsWith("a:") == false) goto L18;
        int r3 = r5.lastIndexOf(124);
        if (r3 <= 2) goto L16;
        r5 = r5.substring(2, r3);
    L20:
        String r6 = titleKey(r5);
        String r7 = normName(r5);
        Iterator<Album> r8 = r4.iterator();
    L22:
        if (r8.hasNext() == false) goto L30;
        Album r9 = r8.next();
        if (r9.key.equals(r6) == true) goto L29;
        if (r7.isEmpty() == true) goto L22;
        if (r7.equals(normName(r9.title)) == false) goto L22;
    L29:
        return r9;
    L30:
        return null;
    L16:
        r5 = r5.substring(2);
        goto L20
    L18:
        if (r5.startsWith("t:") == false) goto L20;
        r5 = r5.substring(2);
        goto L20
    }

    public Track track(long r1) {
        return this.tracks.get(Long.valueOf(r1));
    }

    public int count() {
        Iterator<Track> r0 = this.tracks.values().iterator();
        int r1 = 0;
    L4:
        if (r0.hasNext() == false) goto L8;
        if (visible(r0.next()) == false) goto L4;
        r1 = r1 + 1;
        goto L4
    L8:
        return r1;
    }

    public void addMessageObject(MessageObject r4) {
        if (r4 != null) goto L4;
        return;
    L4:
        if (r4.isMusic() == true) goto L6;
        return;
    L6:
        if (r4.getDocument() != null) goto L8;
        return;
    L8:
        if (r4.getId() >= 0) goto L12;
        if (DialogObject.isEncryptedDialog(r4.getDialogId()) == true) goto L12;
        return;
    L12:
        if (this.loaded == true) goto L15;
        this.pending.add(r4);
        load();
        return;
    L15:
        this.removed.remove(Long.valueOf(r4.getDocument().id));
        saveRemoved();
        if (addMessage(r4.messageOwner, true) == false) goto L23;
        saveCacheAsync();
        notifyChanged();
        return;
    }

    public void remove(Track r4) {
        this.removed.add(Long.valueOf(r4.docId));
        saveRemoved();
        notifyChanged();
    }

    public void removeAll(List<Track> r5) {
        if (r5 != null) goto L4;
        return;
    L4:
        if (r5.isEmpty() == true) goto L13;
        Iterator<Track> r6 = r5.iterator();
    L7:
        if (r6.hasNext() == false) goto L9;
        Track r0 = r6.next();
        this.removed.add(Long.valueOf(r0.docId));
        goto L7
    L9:
        saveRemoved();
        notifyChanged();
        return;
    }

    public static ArrayList<MessageObject> messages(ArrayList<Track> r2) {
        ArrayList<MessageObject> r0 = new ArrayList(r2.size());
        Iterator<Track> r3 = r2.iterator();
    L4:
        if (r3.hasNext() == false) goto L11;
        Track r1 = r3.next();
        if (r1 == null) goto L8;
        MessageObject r4 = r1.mo();
    L9:
        if (r4 == null) goto L4;
        r0.add(r4);
        goto L4
    L8:
        r4 = null;
        goto L9
    L11:
        return r0;
    }

    public static int compareText(String r4, String r5) {
        if (r4 != null) goto L5;
        r4 = "";
    L5:
        if (r5 != null) goto L7;
        r5 = "";
    L7:
        boolean r2 = false;
        if (r4.isEmpty() == false) goto L10;
    L12:
        boolean r0 = false;
    L14:
        if (r5.isEmpty() == false) goto L16;
    L18:
        if (r0 == r2) goto L24;
        if (r0 == false) goto L22;
        return -1;
    L22:
        return 1;
    L24:
        return r4.compareToIgnoreCase(r5);
    L16:
        if (Character.isLetter(r5.charAt(0)) == false) goto L18;
        r2 = true;
        goto L18
    L10:
        if (Character.isLetter(r4.charAt(0)) == false) goto L12;
        r0 = true;
        goto L14
    }

    public ArrayList<Playlist> playlists() {
        return new ArrayList(this.playlists);
    }

    public Playlist playlist(long r4) {
        Iterator<Playlist> r3 = this.playlists.iterator();
    L4:
        if (r3.hasNext() == false) goto L8;
        Playlist r0 = r3.next();
        if (r0.id != r4) goto L4;
        return r0;
    L8:
        return null;
    }

    public ArrayList<Track> tracksOf(Playlist r6) {
        ArrayList<Track> r0 = new ArrayList();
        if (r6 == null) goto L14;
        Iterator<Long> r7 = r6.docs.iterator();
    L6:
        if (r7.hasNext() == false) goto L14;
        Long r1 = r7.next();
        Track r2 = this.tracks.get(r1);
        if (r2 == null) goto L6;
        if (r2.safLocal == true) goto L13;
        if (IosgramHiddenChats.isHidden(this.account, r2.dialogId) == true) goto L6;
    L13:
        r0.add(r2);
    L14:
        return r0;
    }

    public Playlist createPlaylist(String r6) {
        Playlist r0 = new Playlist();
        r0.id = System.currentTimeMillis();
        r0.name = r6;
        r0.created = r0.id / 1000;
        this.playlists.add(0, r0);
        savePlaylists();
        notifyChanged();
        return r0;
    }

    public void renamePlaylist(Playlist r1, String r2) {
        r1.name = r2;
        savePlaylists();
        notifyChanged();
    }

    public void deletePlaylist(Playlist r2) {
        this.playlists.remove(r2);
        savePlaylists();
        notifyChanged();
    }

    public boolean addToPlaylist(Playlist r5, MessageObject r6) {
        if (r5 == null) goto L12;
        if (r6 == null) goto L12;
        if (r6.getDocument() == null) goto L12;
        addMessageObject(r6);
        long r1 = r6.getDocument().id;
        if (r5.docs.contains(Long.valueOf(r1)) == false) goto L10;
        return false;
    L10:
        r5.docs.add(Long.valueOf(r1));
        savePlaylists();
        notifyChanged();
        return true;
    L12:
        return false;
    }

    public void removeFromPlaylist(Playlist r1, long r2) {
        r1.docs.remove(Long.valueOf(r2));
        savePlaylists();
        notifyChanged();
    }

    public void movePlaylistTrack(Playlist r8, int r9, int r10) {
        if (r8 == null) goto L23;
        ArrayList<Track> r0 = tracksOf(r8);
        if (r9 < 0) goto L24;
        if (r10 >= 0) goto L7;
        return;
    L7:
        if (r9 < r0.size()) goto L9;
        return;
    L9:
        if (r10 >= r0.size()) goto L27;
        if (r9 == r10) goto L28;
        long r1 = r0.get(r9).docId;
        long r3 = r0.get(r10).docId;
        int r2 = r8.docs.indexOf(Long.valueOf(r1));
        int r5 = r8.docs.indexOf(Long.valueOf(r3));
        if (r2 < 0) goto L29;
        if (r5 < 0) goto L30;
        r8.docs.remove(r2);
        int r4 = r8.docs.indexOf(Long.valueOf(r3));
        if (r4 >= 0) goto L17;
        r8.docs.add(Long.valueOf(r1));
    L21:
        savePlaylists();
        return;
    L17:
        ArrayList<Long> r11 = r8.docs;
        if (r9 >= r10) goto L20;
        r4 = r4 + 1;
    L20:
        r11.add(r4, Long.valueOf(r1));
        goto L21
    L30:
        return;
    L29:
        return;
    L28:
        return;
    L27:
        return;
    L24:
        return;
    }

    private ArrayList<Playlist> readPlaylists() {
        ArrayList<Playlist> r1 = new ArrayList();
        JSONArray r2 = new JSONArray(prefs().getString("playlists_" + this.account, "[]"));     // Catch: Throwable -> L16
        int r0 = 0;
    L4:
        if (r0 >= r2.length()) goto L18;
        JSONObject r3 = r2.getJSONObject(r0);     // Catch: Throwable -> L19
        Playlist r4 = new Playlist();     // Catch: Throwable -> L19
        r4.id = r3.optLong("id");     // Catch: Throwable -> L19
        r4.name = r3.optString("n", "");     // Catch: Throwable -> L19
        r4.created = r3.optLong("c");     // Catch: Throwable -> L19
        JSONArray r5 = r3.optJSONArray("d");     // Catch: Throwable -> L19
        if (r5 == null) goto L13;
        int r6 = 0;
    L10:
        if (r6 >= r5.length()) goto L13;
        r4.docs.add(Long.valueOf(r5.optLong(r6)));     // Catch: Throwable -> L19
        r6 = r6 + 1;     // Catch: Throwable -> L19
    L13:
        if (r4.id == 0) goto L15;
        r1.add(r4);     // Catch: Throwable -> L19
    L15:
        r0 = r0 + 1;
    L18:
        return r1;
    L16:
        th = move-exception;
        FileLog.e(th);
        goto L18
    }

    private void savePlaylists() {
        JSONArray r0 = new JSONArray();     // Catch: Throwable -> L16
        Iterator<Playlist> r1 = this.playlists.iterator();     // Catch: Throwable -> L16
    L4:
        if (r1.hasNext() == false) goto L14;
        Playlist r2 = r1.next();     // Catch: Throwable -> L16
        JSONObject r3 = new JSONObject();     // Catch: Throwable -> L16
        r3.put("id", r2.id);     // Catch: Throwable -> L16
        if (r2.name != null) goto L8;
        String r5 = "";
    L9:
        r3.put("n", r5);     // Catch: Throwable -> L16
        r3.put("c", r2.created);     // Catch: Throwable -> L16
        JSONArray r4 = new JSONArray();     // Catch: Throwable -> L16
        Iterator<Long> r6 = r2.docs.iterator();     // Catch: Throwable -> L16
    L11:
        if (r6.hasNext() == false) goto L13;
        r4.put(r6.next());     // Catch: Throwable -> L16
        goto L11
    L13:
        r3.put("d", r4);     // Catch: Throwable -> L16
        r0.put(r3);     // Catch: Throwable -> L16
        goto L4
    L8:
        r5 = r2.name;     // Catch: Throwable -> L16
        goto L9
    L14:
        prefs().edit().putString("playlists_" + this.account, r0.toString()).apply();     // Catch: Throwable -> L16
        return;
    L16:
        th = move-exception;
        FileLog.e(th);
    }

    private void saveRemoved() {
        JSONArray r0 = new JSONArray();
        Iterator<Long> r1 = this.removed.iterator();
    L4:
        if (r1.hasNext() == false) goto L6;
        r0.put(r1.next());
        goto L4
    L6:
        prefs().edit().putString("removed_" + this.account, r0.toString()).apply();
    }

    private boolean addMessage(TLRPC.Message r6, boolean r7) {
        if (r6 != null) goto L5;
    L21:
        return false;
    L5:
        if (r6.media == null) goto L21;
        TLRPC.Document r1 = MessageObject.getDocument(r6);
        if (r1 == null) goto L21;
        if (MessageObject.isMusicDocument(r1) == false) goto L21;
        Track r2 = this.tracks.get(Long.valueOf(r1.id));
        if (r2 == null) goto L16;
        if (r7 == true) goto L16;
        if (r2.date < r6.date) goto L16;
        return false;
    L16:
        Track r8 = buildDto(this.account, r6);
        if (r8 != null) goto L20;
        return false;
    L20:
        return addPreparedDto(r8, r7);
    }

    static String extractTitle(TLRPC.Document r5) {
        if (r5 == null) goto L28;
        if (r5.attributes == null) goto L28;
        String r1 = null;
        int r2 = 0;
    L7:
        if (r2 >= r5.attributes.size()) goto L21;
        TLRPC.DocumentAttribute r3 = (TLRPC.DocumentAttribute) r5.attributes.get(r2);
        if ((r3 instanceof TLRPC.TL_documentAttributeAudio) == false) goto L15;
        if (TextUtils.isEmpty(r3.title) == true) goto L15;
        return r3.title.trim();
    L15:
        if ((r3 instanceof TLRPC.TL_documentAttributeFilename) == false) goto L19;
        if (TextUtils.isEmpty(r3.file_name) == true) goto L19;
        r1 = r3.file_name;
    L19:
        r2 = r2 + 1;
        goto L7
    L21:
        if (TextUtils.isEmpty(r1) == true) goto L28;
        int r6 = r1.lastIndexOf(46);
        if (r6 <= 0) goto L26;
        r1 = r1.substring(0, r6);
    L26:
        return r1.trim();
    L28:
        return IosgramConfig.t("Аудиозапись", "Unknown Track");
    }

    static String extractArtist(TLRPC.Document r3) {
        if (r3 != null) goto L4;
        return "";
    L4:
        if (r3.attributes == null) goto L23;
        int r0 = 0;
    L7:
        if (r0 >= r3.attributes.size()) goto L24;
        TLRPC.DocumentAttribute r1 = (TLRPC.DocumentAttribute) r3.attributes.get(r0);
        if ((r1 instanceof TLRPC.TL_documentAttributeAudio) == false) goto L15;
        if (TextUtils.isEmpty(r1.performer) == true) goto L15;
        String r2 = r1.performer.trim();
        if (r2.equals(LocaleController.getString(R$string.AudioUnknownArtist)) == true) goto L15;
        return r2;
    L15:
        r0 = r0 + 1;
        goto L7
    L24:
        return "";
    L23:
        return "";
    }

    static Track buildDto(int r4, TLRPC.Message r5) {
        Track r0 = null;
        if (r5 != null) goto L5;
    L17:
        return r0;
    L5:
        if (r5.media == null) goto L17;
        TLRPC.Document r1 = MessageObject.getDocument(r5);
        if (r1 == null) goto L17;
        if (MessageObject.isMusicDocument(r1) == false) goto L17;
        r0 = new Track();
        r0.account = r4;
        r0.docId = r1.id;
        r0.dialogId = MessageObject.getDialogId(r5);
        r0.msgId = r5.id;
        r0.duration = MessageObject.getDocumentDuration(r1);
        if (TextUtils.isEmpty(r5.attachPath) == false) goto L13;
    L15:
        boolean r6 = false;
    L16:
        r0.mediaExists = r6;
        r0.messageOwner = r5;
        r0.title = extractTitle(r1);
        r0.artist = extractArtist(r1);
        r0.date = r5.date;
        r0.groupedId = r5.grouped_id;
        goto L17
    L13:
        if (new File(r5.attachPath).exists() == false) goto L15;
        r6 = true;
        goto L16
    }

    private boolean addPreparedDto(Track r6, boolean r7) {
        if (r6 != null) goto L5;
    L19:
        return false;
    L5:
        if (r6.docId == 0) goto L19;
        Track r1 = this.tracks.get(Long.valueOf(r6.docId));
        if (r1 == null) goto L12;
        if (r7 == true) goto L12;
        if (r1.date < r6.date) goto L12;
        return false;
    L12:
        if (r1 == null) goto L14;
        r6.date = Math.min(r1.date, r6.date);
    L14:
        r6.album = this.albumTags.get(Long.valueOf(r6.docId));
        Integer r8 = this.trackNumTags.get(Long.valueOf(r6.docId));
        if (r8 == null) goto L17;
        r6.trackNum = r8.intValue();
    L17:
        applyEdit(r6);
        this.tracks.put(Long.valueOf(r6.docId), r6);
        return true;
    }

    public void refresh(boolean r7) {
        if (this.refreshing == false) goto L10;
        if (r7 == true) goto L6;
        return;
    L6:
        if (this.scanServerReq == 0) goto L8;
        ConnectionsManager.getInstance(this.account).cancelRequest(this.scanServerReq, true);
        this.scanServerReq = 0;
    L8:
        this.refreshing = false;
    L10:
        if (this.loaded == false) goto L17;
        if (r7 == false) goto L13;
    L15:
        this.refreshing = true;
        this.lastRefresh = System.currentTimeMillis();
        final long r0 = UserConfig.getInstance(this.account).getClientUserId();
        MessagesStorage.getInstance(this.account);
        IosgramWalReadPool.postRead(this.account, new IosgramMusicLibrary$$ExternalSyntheticLambda8(this, r0), new IosgramMusicLibrary$$ExternalSyntheticLambda9(this));
        return;
    L13:
        if ((System.currentTimeMillis() - this.lastRefresh) >= 900000) goto L15;
        return;
    }

    private /* synthetic */ void lambda$refresh$29(long r7, SQLiteDatabase r9) throws Exception {
        final ArrayList r0 = new ArrayList();
        SQLiteCursor r1 = null;
        r1 = r9.queryFinalized("SELECT data, uid FROM media_v4 WHERE type = 4 ORDER BY date DESC LIMIT 5000", new Object[0]);     // Catch: Throwable -> L17
    L4:
        if (r1.next() == false) goto L15;
        long r4 = r1.longValue(1);     // Catch: Throwable -> L17
        if (DialogObject.isEncryptedDialog(r4) == true) goto L4;
        NativeByteBuffer r10 = r1.byteBufferValue(0);     // Catch: Throwable -> L17
        if (r10 == null) goto L4;
        TLRPC.Message r2 = TLRPC.Message.TLdeserialize(r10, r10.readInt32(false), false);     // Catch: Throwable -> L17
        if (r2 == null) goto L13;
        r2.readAttachPath(r10, r7);     // Catch: Throwable -> L17
        r2.dialog_id = r4;     // Catch: Throwable -> L17
        r0.add(r2);     // Catch: Throwable -> L17
    L13:
        r10.reuse();     // Catch: Throwable -> L17
        goto L4
    L15:
        if (r1 != null) goto L20;
    L21:
        QUEUE.postRunnable(new IosgramMusicLibrary$$ExternalSyntheticLambda24(this, r0));
        return;
    L20:
        r1.dispose();
    L17:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L23
        if (r1 == null) goto L21;
    L23:
        th = move-exception;
        if (r1 == null) goto L26;
        r1.dispose();
    L26:
        throw th;
    }

    private /* synthetic */ void lambda$refresh$28(ArrayList r4) {
        final ArrayList r0 = new ArrayList(r4.size());
        Iterator r5 = r4.iterator();
    L4:
        if (r5.hasNext() == false) goto L8;
        TLRPC.Message r1 = (TLRPC.Message) r5.next();
        Track r2 = buildDto(this.account, r1);
        if (r2 == null) goto L4;
        r0.add(r2);
        goto L4
    L8:
        AndroidUtilities.runOnUIThread(new IosgramMusicLibrary$$ExternalSyntheticLambda20(this, r0));
    }

    private /* synthetic */ void lambda$refresh$27(ArrayList r8) {
        Iterator r9 = r8.iterator();
        boolean r6 = false;
    L4:
        if (r9.hasNext() == false) goto L6;
        r6 = r6 | addPreparedDto((Track) r9.next(), false);
        goto L4
    L6:
        if (r6 == false) goto L8;
        notifyChanged();
    L8:
        loadServer(0, 0, null, 0, r6);
    }

    private /* synthetic */ void lambda$refresh$30() {
        loadServer(0, 0, null, 0, false);
    }

    private /* synthetic */ void lambda$refresh$31() {
        AndroidUtilities.runOnUIThread(new IosgramMusicLibrary$$ExternalSyntheticLambda11(this));
    }

    private void loadServer(final int r3, int r4, TLRPC.InputPeer r5, int r6, final boolean r7) {
        TLRPC.TL_messages_searchGlobal r0 = new TLRPC.TL_messages_searchGlobal();
        r0.filter = new TLRPC.TL_inputMessagesFilterMusic();
        r0.q = "";
        r0.limit = 100;
        r0.offset_rate = r4;
        if (r5 != null) goto L5;
        r5 = new TLRPC.TL_inputPeerEmpty();
    L5:
        r0.offset_peer = r5;
        r0.offset_id = r6;
        ConnectionsManager r8 = ConnectionsManager.getInstance(this.account);
        DispatchQueue r9 = QUEUE;
        Objects.requireNonNull(r9);
        this.scanServerReq = r8.sendRequestTyped(r0, new VideoPlayer$.ExternalSyntheticLambda1(r9), new IosgramMusicLibrary$$ExternalSyntheticLambda18(this, r7, r3));
    }

    private /* synthetic */ void lambda$loadServer$33(final boolean r8, final int r9, final TLRPC.messages_Messages r10, TLRPC$TL_error r11) {
        final ArrayList r4 = new ArrayList();
        if (r10 == null) goto L24;
        Iterator r12 = r10.messages.iterator();
    L6:
        if (r12.hasNext() == false) goto L24;
        TLRPC.Message r0 = (TLRPC.Message) r12.next();
        TLRPC.Document r1 = MessageObject.getDocument(r0);
        if (r1 == null) goto L21;
        if (MessageObject.getDocumentDuration(r1) <= 0.0d) goto L21;
        if (MessageObject.getDocumentDuration(r1) >= 18.0d) goto L21;
        int r2 = 0;
    L15:
        if (r2 >= r1.attributes.size()) goto L6;
        TLRPC.DocumentAttribute r3 = (TLRPC.DocumentAttribute) r1.attributes.get(r2);
        if ((r3 instanceof TLRPC.TL_documentAttributeAudio) == false) goto L20;
        if (TextUtils.isEmpty(r3.performer) == false) goto L21;
    L20:
        r2 = r2 + 1;
    L21:
        Track r5 = buildDto(this.account, r0);
        if (r5 == null) goto L6;
        r4.add(r5);
    L24:
        AndroidUtilities.runOnUIThread(new IosgramMusicLibrary$$ExternalSyntheticLambda16(this, r8, r10, r4, r9));
    }

    private /* synthetic */ void lambda$loadServer$32(boolean r11, TLRPC.messages_Messages r12, ArrayList r13, int r14) {
        this.scanServerReq = 0;
        if (r12 == null) goto L28;
        MessagesController r3 = MessagesController.getInstance(this.account);
        r3.putUsers(r12.users, false);
        r3.putChats(r12.chats, false);
        MessagesStorage.getInstance(this.account).putUsersAndChats(r12.users, r12.chats, true, true);
        Iterator r15 = r13.iterator();
        boolean r4 = false;
    L6:
        if (r15.hasNext() == false) goto L11;
        if (addPreparedDto((Track) r15.next(), false) == false) goto L6;
        r11 = true;
        r4 = true;
        goto L6
    L11:
        if (r12.messages.isEmpty() == true) goto L24;
        TLRPC.Message r16 = (TLRPC.Message) r12.messages.get(r12.messages.size() - 1);
        int r2 = r12.next_rate;
        TLRPC.InputPeer r5 = r3.getInputPeer(MessageObject.getPeerId(r16.peer_id));
        int r17 = r16.id;
        if (r4 == true) goto L17;
        if (this.tracks.isEmpty() == true) goto L17;
    L23:
        boolean r18 = false;
    L25:
        if (r11 == false) goto L27;
        notifyChanged();
    L27:
        int r8 = r17;
        int r6 = r2;
        TLRPC.InputPeer r7 = r5;
    L29:
        boolean r9 = r11;
        if (r18 == false) goto L35;
        int r10 = r14 + 1;
        if (r10 >= 8) goto L35;
        loadServer(r10, r6, r7, r8, r9);
        return;
    L35:
        this.refreshing = false;
        saveCacheAsync();
        scanTags();
        notifyChanged();
        return;
    L17:
        if (r12.messages.size() < 100) goto L23;
        if (r12.next_rate == 0) goto L21;
    L22:
        r18 = true;
        goto L25
    L21:
        if (r12.count <= ((r14 + 1) * 100)) goto L23;
    L24:
        r18 = false;
        r17 = 0;
        r5 = null;
        r2 = 0;
        goto L25
    L28:
        r18 = false;
        r6 = 0;
        r8 = 0;
        r7 = null;
        goto L29
    }

    private void scanTags() {
        final ArrayList r0 = new ArrayList(this.tracks.values());
        final HashSet r1 = new HashSet(this.albumTags.keySet());
        QUEUE.postRunnable(new IosgramMusicLibrary$$ExternalSyntheticLambda4(this, r0, r1));
    }

    private /* synthetic */ void lambda$scanTags$35(ArrayList r10, HashSet r11) {
        final HashSet r0 = new HashSet();
        final HashMap r1 = new HashMap();
        final HashMap r2 = new HashMap();
        Iterator r12 = r10.iterator();
    L4:
        if (r12.hasNext() == false) goto L48;
        Track r3 = (Track) r12.next();
        if (fileExists(r3) == false) goto L4;
        r0.add(Long.valueOf(r3.docId));
        if (r11.contains(Long.valueOf(r3.docId)) == true) goto L4;
        if (r1.size() >= 300) goto L4;
        String r4 = "";
        MediaMetadataRetriever r5 = null;
        int r6 = 0;
        if (r3.safLocal == true) goto L4;
        if (r3.messageOwner == null) goto L4;
        if (TextUtils.isEmpty(r3.messageOwner.attachPath) == true) goto L19;
        File r7 = new File(r3.messageOwner.attachPath);     // Catch: Throwable -> L52
    L20:
        if (r7 != null) goto L22;
    L23:
        r7 = FileLoader.getInstance(this.account).getPathToMessage(r3.messageOwner);     // Catch: Throwable -> L52
    L24:
        if (r7 != null) goto L26;
    L41:
        if (r5 != null) goto L55;
    L45:
        r1.put(Long.valueOf(r3.docId), r4);
        if (r6 <= 0) goto L4;
        r2.put(Long.valueOf(r3.docId), Integer.valueOf(r6));
    L55:
        r5.release();     // Catch: Throwable -> L51
        goto L45
    L26:
        if (r7.exists() == false) goto L41;
        MediaMetadataRetriever r8 = new MediaMetadataRetriever();     // Catch: Throwable -> L52
        r8.setDataSource(r7.getAbsolutePath());     // Catch: Throwable -> L40
        String r9 = r8.extractMetadata(1);     // Catch: Throwable -> L40
        if (r9 == null) goto L31;
        r4 = r9.trim();     // Catch: Throwable -> L40
    L31:
        String r13 = r8.extractMetadata(0);     // Catch: Throwable -> L40
        if (TextUtils.isEmpty(r13) == true) goto L39;
        int r14 = r13.indexOf(47);     // Catch: Throwable -> L40
        if (r14 <= 0) goto L53;
        r13 = r13.substring(0, r14);     // Catch: Throwable -> L40
    L53:
        r6 = Integer.parseInt(r13.trim());     // Catch: NumberFormatException -> L50 Throwable -> L40
    L39:
        r5 = r8;
    L40:
        r5 = r8;
        goto L43
    L22:
        if (r7.exists() == true) goto L24;
    L19:
        r7 = null;
    L43:
        if (r5 == null) goto L45;
    L48:
        AndroidUtilities.runOnUIThread(new IosgramMusicLibrary$$ExternalSyntheticLambda33(this, r0, r1, r2));
    }

    private /* synthetic */ void lambda$scanTags$34(HashSet r4, HashMap r5, HashMap r6) {
        this.downloadedDocs.clear();
        this.downloadedDocs.addAll(r4);
        this.albumTags.putAll(r5);
        this.trackNumTags.putAll(r6);
        Iterator<Track> r7 = this.tracks.values().iterator();
    L4:
        if (r7.hasNext() == false) goto L16;
        Track r8 = r7.next();
        String r0 = this.albumTags.get(Long.valueOf(r8.docId));
        if (r0 != null) goto L8;
    L11:
        Integer r1 = this.trackNumTags.get(Long.valueOf(r8.docId));
        if (r1 == null) goto L14;
        r8.trackNum = r1.intValue();
    L14:
        applyEdit(r8);
        goto L4
    L8:
        if (r0.isEmpty() == false) goto L10;
        r0 = null;
    L10:
        r8.album = r0;
        goto L11
    L16:
        if (r5.isEmpty() == true) goto L18;
        saveTagsAsync();
    L18:
        notifyChanged();
        resolveOnlineAlbums();
    }

    private void loadOnlineAlbums() {
        if (this.onlineAlbumsLoaded == true) goto L10;
        this.onlineAlbumsLoaded = true;
        this.gen++;
        JSONObject r1 = new JSONObject(prefs().getString("online_albums_" + this.account, "{}"));     // Catch: Throwable -> L11
        Iterator<String> r0 = r1.keys();     // Catch: Throwable -> L11
    L7:
        if (r0.hasNext() == false) goto L18;
        String r2 = r0.next();     // Catch: Throwable -> L11
        this.onlineAlbums.put(Long.valueOf(Long.parseLong(r2)), r1.optString(r2, ""));     // Catch: Throwable -> L11
        goto L7
    L18:
        return;
    L11:
        th = move-exception;
        FileLog.e(th);
        return;
    }

    private void saveOnlineAlbums() {
        JSONObject r0 = new JSONObject();     // Catch: Throwable -> L8
        Iterator<Map.Entry<Long, String>> r1 = this.onlineAlbums.entrySet().iterator();     // Catch: Throwable -> L8
    L4:
        if (r1.hasNext() == false) goto L6;
        Map.Entry<Long, String> r2 = r1.next();     // Catch: Throwable -> L8
        r0.put(String.valueOf(r2.getKey()), r2.getValue());     // Catch: Throwable -> L8
        goto L4
    L6:
        prefs().edit().putString("online_albums_" + this.account, r0.toString()).apply();     // Catch: Throwable -> L8
        return;
    L8:
        th = move-exception;
        FileLog.e(th);
    }

    private static String normName(String r4) {
        if (r4 != null) goto L5;
        return "";
    L5:
        HashMap<String, String> r0 = NORM_NAMES;
        monitor-enter(r0);
        String r1 = r0.get(r4);     // Catch: Throwable -> L26
        if (r1 == null) goto L11;
        monitor-exit(r0);     // Catch: Throwable -> L26
        return r1;
    L11:
        monitor-exit(r0);     // Catch: Throwable -> L26
        String r2 = computeNormName(r4);
        monitor-enter(r0);
    L22:
        th = move-exception;
        throw th;
    L15:
        if (r0.size() <= 50000) goto L17;
        r0.clear();     // Catch: Throwable -> L22
    L17:
        r0.put(r4, r2);     // Catch: Throwable -> L22
        monitor-exit(r0);     // Catch: Throwable -> L22
        return r2;
    L26:
        th = move-exception;
        throw th;
    }

    private static String computeNormName(String r4) {
        String r5 = BRACKETS.matcher(r4).replaceAll(" ").toLowerCase(Locale.ROOT);
        StringBuilder r0 = new StringBuilder();
        int r1 = 0;
    L4:
        if (r1 >= r5.length()) goto L13;
        char r2 = r5.charAt(r1);
        if (Character.isLetterOrDigit(r2) == false) goto L11;
        if (r2 != 1105) goto L10;
        r2 = 1077;
    L10:
        r0.append(r2);
    L11:
        r1 = r1 + 1;
        goto L4
    L13:
        return r0.toString();
    }

    private static boolean sameName(String r5, String r6) {
        if (r5.isEmpty() == false) goto L5;
    L18:
        return false;
    L5:
        if (r6.isEmpty() == true) goto L18;
        if (r5.equals(r6) == false) goto L9;
        return true;
    L9:
        int r0 = Math.min(r5.length(), r6.length());
        int r3 = Math.max(r5.length(), r6.length());
        if (r0 < 5) goto L18;
        if ((r0 * 100) < (r3 * 72)) goto L18;
        if (r5.contains(r6) == false) goto L16;
    L17:
        return true;
    L16:
        if (r6.contains(r5) == false) goto L18;
        goto L17
    }

    private static String lookupAlbum(String r9, String r10) {
        String r3 = URLEncoder.encode(r9 + " " + r10, "UTF-8");     // Catch: Throwable -> L46
        if (IosgramConfig.isRussian() == false) goto L6;
        String r4 = "ru";
    L7:
        HttpURLConnection r1 = IosgramHttp.open("https://itunes.apple.com/search?entity=song&limit=15&country=" + r4 + "&term=" + r3, 8000, 8000);     // Catch: Throwable -> L46
        if (r1.getResponseCode() == 200) goto L14;
        if (r1 == null) goto L13;
        r1.disconnect();
    L13:
        return null;
    L14:
        InputStream r5 = r1.getInputStream();     // Catch: Throwable -> L50
        ByteArrayOutputStream r6 = new ByteArrayOutputStream();     // Catch: Throwable -> L50
        byte[] r7 = new byte[8192];     // Catch: Throwable -> L50
    L15:
        int r8 = r5.read(r7);     // Catch: Throwable -> L50
        if (r8 <= 0) goto L18;
        r6.write(r7, 0, r8);     // Catch: Throwable -> L50
        goto L15
    L18:
        JSONArray r0 = new JSONObject(r6.toString("UTF-8")).optJSONArray("results");     // Catch: Throwable -> L50
        if (r0 != null) goto L23;
        if (r1 != null) goto L44;
        return "";
    L44:
        r1.disconnect();
    L45:
        return "";
    L23:
        String r11 = normName(r10);     // Catch: Throwable -> L50
        String r12 = normName(r9);     // Catch: Throwable -> L50
        int r13 = 0;
    L25:
        if (r13 >= r0.length()) goto L43;
        JSONObject r14 = r0.optJSONObject(r13);     // Catch: Throwable -> L50
        if (r14 == null) goto L42;
        if (sameName(normName(r14.optString("trackName")), r11) == false) goto L42;
        if (sameName(normName(r14.optString("artistName")), r12) == false) goto L42;
        String r15 = r14.optString("collectionName", "");     // Catch: Throwable -> L50
        if (r15.isEmpty() == true) goto L42;
        if (r15.endsWith(" - Single") == true) goto L42;
        if (r14.optInt("trackCount", 0) == 1) goto L42;
        String r16 = r15.replaceAll("\\s+-\\s+EP$", "").trim();     // Catch: Throwable -> L50
        if (r1 == null) goto L41;
        r1.disconnect();
    L41:
        return r16;
    L42:
        r13 = r13 + 1;
        goto L25
    L43:
        if (r1 == null) goto L45;
    L47:
        if (r1 == null) goto L49;
        r1.disconnect();
    L49:
        return null;
    L6:
        r4 = "us";
    L46:
        r1 = null;
        goto L47
    }

    private void resolveOnlineAlbums() {
        loadOnlineAlbums();
        if (this.onlineAlbumsRunning == true) goto L31;
        HashMap r0 = new HashMap();
        HashSet r1 = new HashSet();
        Iterator<Track> r2 = this.tracks.values().iterator();
    L6:
        if (r2.hasNext() == false) goto L18;
        Track r3 = r2.next();
        if (visible(r3) == false) goto L6;
        if (r3.groupedId == 0) goto L6;
        if (TextUtils.isEmpty(albumOf(r3)) == true) goto L14;
        r1.add(Long.valueOf(r3.groupedId));
    L14:
        ArrayList r4 = (ArrayList) r0.get(Long.valueOf(r3.groupedId));
        if (r4 != null) goto L17;
        Long r5 = Long.valueOf(r3.groupedId);
        ArrayList r6 = new ArrayList();
        r0.put(r5, r6);
        r4 = r6;
    L17:
        r4.add(r3);
        goto L6
    L18:
        final ArrayList r7 = new ArrayList();
        Iterator r8 = r0.entrySet().iterator();
    L20:
        if (r8.hasNext() == false) goto L30;
        Map.Entry r9 = (Map.Entry) r8.next();
        if (((ArrayList) r9.getValue()).size() < 2) goto L20;
        if (r1.contains(r9.getKey()) == true) goto L20;
        if (this.onlineAlbums.containsKey(r9.getKey()) == true) goto L20;
        r7.add((ArrayList) r9.getValue());
        if (r7.size() < 20) goto L20;
    L30:
        if (r7.isEmpty() == true) goto L51;
        this.onlineAlbumsRunning = true;
        Thread r10 = new Thread(new IosgramMusicLibrary$$ExternalSyntheticLambda2(this, r7), "iosgramAlbums");
        r10.setPriority(1);
        r10.start();
        return;
    L51:
        return;
    }

    private /* synthetic */ void lambda$resolveOnlineAlbums$37(ArrayList r9) {
        final HashMap r0 = new HashMap();
        Iterator r10 = r9.iterator();
    L4:
        if (r10.hasNext() == false) goto L24;
        ArrayList r1 = (ArrayList) r10.next();
        int r3 = 0;
    L7:
        if (r3 >= Math.min(2, r1.size())) goto L19;
        Track r4 = (Track) r1.get(r3);
        if (TextUtils.isEmpty(r4.artist) == true) goto L18;
        if (TextUtils.isEmpty(r4.title) == true) goto L18;
        String r5 = lookupAlbum(r4.artist, r4.title);
        if (r5 == null) goto L14;
        if (r5.isEmpty() == false) goto L20;
        Thread.sleep(350);     // Catch: InterruptedException -> L27
    L20:
        if (r5 == null) goto L24;
        r0.put(Long.valueOf(((Track) r1.get(0)).groupedId), r5);
        Thread.sleep(350);     // Catch: InterruptedException -> L26
        goto L4
    L14:
        r5 = null;
    L18:
        r3 = r3 + 1;
        goto L7
    L19:
        r5 = "";
    L24:
        AndroidUtilities.runOnUIThread(new IosgramMusicLibrary$$ExternalSyntheticLambda15(this, r0));
    }

    private /* synthetic */ void lambda$resolveOnlineAlbums$36(HashMap r2) {
        this.onlineAlbumsRunning = false;
        if (r2.isEmpty() == false) goto L5;
        return;
    L5:
        this.onlineAlbums.putAll(r2);
        saveOnlineAlbums();
        notifyChanged();
    }

    public void rescanFiles() {
        if (this.loaded == false) goto L6;
        scanTags();
        return;
    }

    private ArrayList<TLRPC.Message> readCache() {
        ArrayList<TLRPC.Message> r0 = new ArrayList();
        File r9 = cacheFile();
        if (r9.exists() == true) goto L30;
        return r0;
    L30:
        FileInputStream r1 = new FileInputStream(r9);     // Catch: Throwable -> L27
        int r2 = (int) r9.length();     // Catch: Throwable -> L21
        byte[] r3 = new byte[r2];     // Catch: Throwable -> L21
        int r5 = 0;
    L7:
        if (r5 >= r2) goto L11;
        int r6 = r1.read(r3, r5, r2 - r5);     // Catch: Throwable -> L21
        if (r6 <= 0) goto L11;
        r5 = r5 + r6;     // Catch: Throwable -> L21
    L11:
        SerializedData r4 = new SerializedData(r3);     // Catch: Throwable -> L21
        if (r4.readInt32(false) != 1) goto L19;
        int r7 = r4.readInt32(false);     // Catch: Throwable -> L21
        int r8 = 0;
    L14:
        if (r8 >= r7) goto L18;
        TLRPC.Message r10 = TLRPC.Message.TLdeserialize(r4, r4.readInt32(false), false);     // Catch: Throwable -> L21
        if (r10 == null) goto L18;
        r10.dialog_id = r4.readInt64(false);     // Catch: Throwable -> L21
        r0.add(r10);     // Catch: Throwable -> L21
        r8 = r8 + 1;     // Catch: Throwable -> L21
    L18:
        r4.cleanup();     // Catch: Throwable -> L21
    L19:
        r1.close();     // Catch: Throwable -> L27
        return r0;
    L21:
        th = move-exception;
        r1.close();     // Catch: Throwable -> L24
    L26:
        throw th;     // Catch: Throwable -> L27
    L24:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L27
    L27:
        th = move-exception;
        FileLog.e(th);
        r0.clear();
        r9.delete();
        return r0;
    }

    private void saveCacheAsync() {
        final ArrayList r0 = new ArrayList();
        Iterator<Track> r1 = this.tracks.values().iterator();
    L4:
        if (r1.hasNext() == false) goto L10;
        Track r2 = r1.next();
        if (r2.safLocal == true) goto L4;
        if (r2.messageOwner == null) goto L4;
        r0.add(r2.messageOwner);
        goto L4
    L10:
        QUEUE.postRunnable(new IosgramMusicLibrary$$ExternalSyntheticLambda1(this, r0));
    }

    private /* synthetic */ void lambda$saveCacheAsync$38(ArrayList r4) {
        SerializedData r0 = new SerializedData();     // Catch: Throwable -> L18
        r0.writeInt32(1);     // Catch: Throwable -> L18
        r0.writeInt32(r4.size());     // Catch: Throwable -> L18
        Iterator r5 = r4.iterator();     // Catch: Throwable -> L18
    L4:
        if (r5.hasNext() == false) goto L6;
        TLRPC.Message r1 = (TLRPC.Message) r5.next();     // Catch: Throwable -> L18
        r1.serializeToStream(r0);     // Catch: Throwable -> L18
        r0.writeInt64(r1.dialog_id);     // Catch: Throwable -> L18
        goto L4
    L6:
        File r6 = new File(cacheFile().getAbsolutePath() + ".tmp");     // Catch: Throwable -> L18
        FileOutputStream r2 = new FileOutputStream(r6);     // Catch: Throwable -> L18
        r2.write(r0.toByteArray());     // Catch: Throwable -> L12
        r2.close();     // Catch: Throwable -> L18
        r0.cleanup();     // Catch: Throwable -> L18
        if (r6.renameTo(cacheFile()) == true) goto L27;
        cacheFile().delete();     // Catch: Throwable -> L18
        r6.renameTo(cacheFile());     // Catch: Throwable -> L18
        return;
    L27:
        return;
    L12:
        th = move-exception;
        r2.close();     // Catch: Throwable -> L15
    L17:
        throw th;     // Catch: Throwable -> L18
    L15:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L18
    L18:
        th = move-exception;
        FileLog.e(th);
    }

    private HashMap<Long, String> readTags() {
        HashMap<Long, String> r0 = new HashMap();
        File r7 = tagsFile();
        if (r7.exists() == true) goto L28;
    L26:
        return r0;
    L28:
        FileInputStream r1 = new FileInputStream(r7);     // Catch: Throwable -> L24
        int r2 = (int) r7.length();     // Catch: Throwable -> L18
        byte[] r3 = new byte[r2];     // Catch: Throwable -> L18
        int r4 = 0;
    L6:
        if (r4 >= r2) goto L10;
        int r5 = r1.read(r3, r4, r2 - r4);     // Catch: Throwable -> L18
        if (r5 <= 0) goto L10;
        r4 = r4 + r5;     // Catch: Throwable -> L18
    L10:
        JSONObject r6 = new JSONObject(new String(r3, "UTF-8"));     // Catch: Throwable -> L18
        Iterator<String> r8 = r6.keys();     // Catch: Throwable -> L18
    L11:
        if (r8.hasNext() == false) goto L16;
        String r9 = r8.next();     // Catch: Throwable -> L18
        r0.put(Long.valueOf(Long.parseLong(r9)), r6.optString(r9, ""));     // Catch: Throwable -> L27
        goto L11
    L16:
        r1.close();     // Catch: Throwable -> L24
        goto L26
    L18:
        th = move-exception;
        r1.close();     // Catch: Throwable -> L21
    L23:
        throw th;     // Catch: Throwable -> L24
    L21:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L24
    L24:
        th = move-exception;
        FileLog.e(th);
        r7.delete();
        goto L26
    }

    private void saveTagsAsync() {
        final HashMap r0 = new HashMap(this.albumTags);
        QUEUE.postRunnable(new IosgramMusicLibrary$$ExternalSyntheticLambda0(this, r0));
    }

    private /* synthetic */ void lambda$saveTagsAsync$39(HashMap r4) {
        JSONObject r0 = new JSONObject();     // Catch: Throwable -> L16
        Iterator r5 = r4.entrySet().iterator();     // Catch: Throwable -> L16
    L4:
        if (r5.hasNext() == false) goto L6;
        Map.Entry r1 = (Map.Entry) r5.next();     // Catch: Throwable -> L16
        r0.put(String.valueOf(r1.getKey()), r1.getValue());     // Catch: Throwable -> L16
        goto L4
    L6:
        FileOutputStream r6 = new FileOutputStream(tagsFile());     // Catch: Throwable -> L16
        r6.write(r0.toString().getBytes("UTF-8"));     // Catch: Throwable -> L10
        r6.close();     // Catch: Throwable -> L16
        return;
    L10:
        th = move-exception;
        r6.close();     // Catch: Throwable -> L13
    L15:
        throw th;     // Catch: Throwable -> L16
    L13:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L16
    L16:
        th = move-exception;
        FileLog.e(th);
    }
}
