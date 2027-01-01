package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC.TL_error;
import org.telegram.tgnet.tl.TL_keyboard;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Switch;
import org.telegram.ui.Components.blur3.drawable.GlassRim;
import org.telegram.ui.Stories.LiveCommentsView;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosListIcons;
import org.telegram.utils.recorder.audio.AudioRecordingSession;
import org.telegram.tlgen.*;

public final class IosgramMusicBots {
    private static final String KEY_CATALOG_ALBUMS = "catalog_album_search_v1";
    private static final String KEY_SOURCES = "custom_search_sources_v1";
    private static final String KEY_YOUTUBE_SOURCES_SEEDED = "youtube_parser_sources_seeded_v1";
    private static final LinkedHashMap<String, Long> RECENT_SILENT_BOT_QUERIES = new LinkedHashMap<String, Long>(64, 0.75f, true) { // from class: org.telegram.ui.iosgram.IosgramMusicBots.1
        @Override // java.util.LinkedHashMap
        protected boolean removeEldestEntry(Map.Entry<String, Long> entry) {
            return size() > 48;
        }
    };

    public static final class AlbumHit {
        public String artist;
        public String artworkUrl;
        public long collectionId;
        public String id;
        public String sourceLabel;
        public final ArrayList<IosgramMusicLibrary.Track> telegramTracks = new ArrayList<>();
        public String title;
        public int trackCount;
        public org.telegram.ui.iosgram.music.IosgramMusicAlbum nativeAlbum;
    }

    public static final class SearchBundle {
        public final ArrayList<IosgramMusicLibrary.Track> botTracks = new ArrayList<>();
        public final ArrayList<AlbumHit> albums = new ArrayList<>();
        public final ArrayList<Source> chatBots = new ArrayList<>();
        public String errorSummary;
    }

    public static final class Source {
        public boolean enabled = true;
        public String label;
        public String username;
    }

    static void lambda_pollCallbackAudioResult_21(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
    }

    private IosgramMusicBots() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_music", 0);
    }

    public static boolean catalogAlbumSearchEnabled() {
        return prefs().getBoolean(KEY_CATALOG_ALBUMS, true);
    }

    public static void setCatalogAlbumSearchEnabled(boolean z) {
        prefs().edit().putBoolean(KEY_CATALOG_ALBUMS, z).apply();
    }

    public static boolean hasEnabledSources() {
        return org.telegram.ui.iosgram.music.IosgramMusicProviders.hasAnyActiveProvider();
    }

    public static synchronized ArrayList<Source> getSources() {
        return new ArrayList<>();
    }

    private static boolean addDefaultSource(ArrayList<Source> sources, String username, String label) {
        for (Source source : sources) {
            if (source.username != null && source.username.equalsIgnoreCase(username)) {
                return false;
            }
        }
        Source source = new Source();
        source.username = username;
        source.label = label;
        source.enabled = true;
        sources.add(source);
        return true;
    }

    public static synchronized void saveSources(ArrayList<Source> arrayList) {
        try {
            JSONArray jSONArray = new JSONArray();
            HashSet hashSet = new HashSet();
            if (arrayList != null) {
                for (Source source : arrayList) {
                    String strCleanUsername = cleanUsername(source.username);
                    if (!TextUtils.isEmpty(strCleanUsername) && hashSet.add(strCleanUsername.toLowerCase(Locale.ROOT))) {
                        JSONObject jSONObject = new JSONObject();
                        jSONObject.put("u", strCleanUsername);
                        jSONObject.put(IosgramChatMenu.KIND_LINK, TextUtils.isEmpty(source.label) ? "@" + strCleanUsername : source.label);
                        jSONObject.put("e", source.enabled);
                        jSONArray.put(jSONObject);
                    }
                }
            }
            prefs().edit().putString(KEY_SOURCES, jSONArray.toString()).apply();
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    public static synchronized boolean addSource(String str) {
        String strCleanUsername = cleanUsername(str);
        if (TextUtils.isEmpty(strCleanUsername)) {
            return false;
        }
        ArrayList<Source> sources = getSources();
        for (Source source : sources) {
            if (source.username.equalsIgnoreCase(strCleanUsername)) {
                source.enabled = true;
                saveSources(sources);
                return true;
            }
        }
        Source source2 = new Source();
        source2.username = strCleanUsername;
        source2.label = "@" + strCleanUsername;
        source2.enabled = true;
        sources.add(source2);
        saveSources(sources);
        return true;
    }

    public static String summary() {
        return IosgramMusicSourcesActivity.summary();
    }

    public static String cleanUsername(String str) {
        int i;
        if (str == null) {
            return "";
        }
        String strTrim = str.trim();
        int iLastIndexOf = strTrim.lastIndexOf(47);
        if (iLastIndexOf >= 0 && (i = iLastIndexOf + 1) < strTrim.length()) {
            strTrim = strTrim.substring(i);
        }
        if (strTrim.startsWith("@")) {
            strTrim = strTrim.substring(1);
        }
        int iIndexOf = strTrim.indexOf(63);
        if (iIndexOf >= 0) {
            strTrim = strTrim.substring(0, iIndexOf);
        }
        String strReplaceAll = strTrim.replaceAll("[^A-Za-z0-9_]", "");
        return strReplaceAll.length() >= 3 ? strReplaceAll : "";
    }

    public static void search(final int i, final String str, final ArrayList<IosgramMusicLibrary.Track> arrayList, final Utilities.Callback<SearchBundle> callback) {
        final SearchBundle searchBundle = new SearchBundle();
        if (TextUtils.isEmpty(str)) {
            callback.run(searchBundle);
            return;
        }
        // Native Multi-Source Music Engine (Yandex, VK, SoundCloud, YouTube Music) — zero bots
        org.telegram.ui.iosgram.music.IosgramMusicProviders.searchFederated(str, fed -> {
            if (fed != null) {
                searchBundle.errorSummary = fed.errorSummary;
                for (org.telegram.ui.iosgram.music.IosgramMusicTrack mtr : fed.tracks) {
                    final IosgramMusicLibrary.Track dto = IosgramMusicLibrary.buildNativeTrackDto(i, mtr);
                    if (dto != null) {
                        searchBundle.botTracks.add(dto);
                    }
                }
                if (catalogAlbumSearchEnabled()) {
                    for (org.telegram.ui.iosgram.music.IosgramMusicAlbum mal : fed.albums) {
                        final AlbumHit hit = new AlbumHit();
                        hit.id = mal.albumId;
                        hit.title = mal.title;
                        hit.artist = mal.artist;
                        hit.artworkUrl = mal.coverUrl;
                        hit.sourceLabel = mal.providerBadge();
                        hit.trackCount = mal.trackCount;
                        hit.collectionId = Math.abs(mal.albumId != null ? mal.albumId.hashCode() : 0);
                        hit.nativeAlbum = mal;
                        if (!mal.tracks.isEmpty()) {
                            for (org.telegram.ui.iosgram.music.IosgramMusicTrack mtr : mal.tracks) {
                                final IosgramMusicLibrary.Track dto = IosgramMusicLibrary.buildNativeTrackDto(i, mtr);
                                if (dto != null) hit.telegramTracks.add(dto);
                            }
                        }
                        searchBundle.albums.add(hit);
                    }
                }
            }
            buildTelegramAlbumHits(str, arrayList, searchBundle.botTracks, searchBundle.albums);
            callback.run(searchBundle);
        });
    }

    @SuppressWarnings("unused")
    private static void searchLegacyUnused(int i, final String str, final ArrayList<IosgramMusicLibrary.Track> arrayList, final Utilities.Callback<SearchBundle> callback) {
        final SearchBundle searchBundle = new SearchBundle();
        if (TextUtils.isEmpty(str)) {
            callback.run(searchBundle);
            return;
        }
        ArrayList arrayList2 = new ArrayList();
        for (Source source : getSources()) {
            if (source.enabled && !TextUtils.isEmpty(source.username)) {
                arrayList2.add(source);
            }
        }
        boolean zCatalogAlbumSearchEnabled = catalogAlbumSearchEnabled();
        int size = arrayList2.size() + (zCatalogAlbumSearchEnabled ? 1 : 0);
        if (size == 0) {
            buildTelegramAlbumHits(str, arrayList, searchBundle.botTracks, searchBundle.albums);
            callback.run(searchBundle);
            return;
        }
        final int[] iArr = {size};
        final boolean[] zArr = {false};
        HashSet hashSet = new HashSet();
        final ArrayList arrayList3 = new ArrayList();
        final Runnable runnable = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda13
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicBots.lambda_search_0(zArr, iArr, str, arrayList, searchBundle, arrayList3, callback);
            }
        };
        SearchBundle searchBundle2 = searchBundle;
        final SearchBundle searchBundleTimeout = searchBundle;
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda14
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicBots.lambda_search_1(zArr, str, arrayList, searchBundleTimeout, arrayList3, callback);
            }
        }, 9000L); // 33f #7: 9 s for the bots to answer
        Iterator it = arrayList2.iterator();
        while (it.hasNext()) {
            SearchBundle searchBundle3 = searchBundle2;
            searchSingleSource(i, (Source) it.next(), str, searchBundle3, hashSet, runnable);
            searchBundle2 = searchBundle3;
        }
        if (zCatalogAlbumSearchEnabled) {
            Utilities.globalQueue.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda15
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramMusicBots.lambda_search_3(str, arrayList3, runnable);
                }
            });
        }
    }

    static void lambda_search_0(boolean[] zArr, int[] iArr, String str, ArrayList arrayList, SearchBundle searchBundle, ArrayList arrayList2, Utilities.Callback callback) {
        if (zArr[0]) {
            return;
        }
        int i = iArr[0] - 1;
        iArr[0] = i;
        if (i <= 0) {
            zArr[0] = true;
            buildTelegramAlbumHits(str, arrayList, searchBundle.botTracks, searchBundle.albums);
            HashSet hashSet = new HashSet();
            for (AlbumHit albumHit : searchBundle.albums) {
                hashSet.add((albumHit.title + "|" + albumHit.artist).toLowerCase(Locale.ROOT));
            }
            Iterator it = arrayList2.iterator();
            while (it.hasNext()) {
                AlbumHit albumHit2 = (AlbumHit) it.next();
                if (hashSet.add((albumHit2.title + "|" + albumHit2.artist).toLowerCase(Locale.ROOT))) {
                    searchBundle.albums.add(albumHit2);
                }
            }
            callback.run(searchBundle);
        }
    }

    static void lambda_search_1(boolean[] zArr, String str, ArrayList arrayList, SearchBundle searchBundle, ArrayList arrayList2, Utilities.Callback callback) {
        if (zArr[0]) {
            return;
        }
        zArr[0] = true;
        buildTelegramAlbumHits(str, arrayList, searchBundle.botTracks, searchBundle.albums);
        Iterator it = arrayList2.iterator();
        while (it.hasNext()) {
            searchBundle.albums.add((AlbumHit) it.next());
        }
        callback.run(searchBundle);
    }

    static void lambda_search_3(String str, final ArrayList arrayList, final Runnable runnable) {
        final ArrayList<AlbumHit> arrayListFetchCatalogAlbums = fetchCatalogAlbums(str);
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda20
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicBots.lambda_search_2(arrayList, arrayListFetchCatalogAlbums, runnable);
            }
        });
    }

    static void lambda_search_2(ArrayList arrayList, ArrayList arrayList2, Runnable runnable) {
        arrayList.addAll(arrayList2);
        runnable.run();
    }

    private static void searchSingleSource(final int i, final Source source, final String str, final SearchBundle searchBundle, final HashSet<Long> hashSet, final Runnable runnable) {
        final MessagesController messagesController = MessagesController.getInstance(i);
        ConnectionsManager connectionsManager = ConnectionsManager.getInstance(i);
        TLObject userOrChat = messagesController.getUserOrChat(source.username);
        if (userOrChat != null) {
            queryResolvedSource(i, source, userOrChat, str, searchBundle, hashSet, runnable);
            return;
        }
        TLMethod_contacts_resolveUsername tL_contacts_resolveUsername = new TLMethod_contacts_resolveUsername();
        tL_contacts_resolveUsername.username = source.username;
        connectionsManager.sendRequest(tL_contacts_resolveUsername, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda37
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda0
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramMusicBots.lambda_searchSingleSource_4(tLObject, messagesController, i, source, str, searchBundle, hashSet, runnable);
                    }
                });
            }
        });
    }

    static void lambda_searchSingleSource_4(TLObject tLObject, MessagesController messagesController, int i, Source source, String str, SearchBundle searchBundle, HashSet hashSet, Runnable runnable) {
        TLObject tLObject2;
        if (tLObject instanceof TLGen_contacts_ResolvedPeer) {
            TLGen_contacts_ResolvedPeer tL_contacts_resolvedPeer = (TLGen_contacts_ResolvedPeer) tLObject;
            messagesController.putUsers(tL_contacts_resolvedPeer.users, false);
            messagesController.putChats(tL_contacts_resolvedPeer.chats, false);
            if (tL_contacts_resolvedPeer.users.isEmpty()) {
                tLObject2 = !tL_contacts_resolvedPeer.chats.isEmpty() ? (TLObject) tL_contacts_resolvedPeer.chats.get(0) : null;
            } else {
                tLObject2 = (TLObject) tL_contacts_resolvedPeer.users.get(0);
            }
            if (tLObject2 != null) {
                queryResolvedSource(i, source, tLObject2, str, searchBundle, hashSet, runnable);
                return;
            }
        }
        runnable.run();
    }

    private static void queryResolvedSource(final int i, final Source source, TLObject tLObject, final String str, final SearchBundle searchBundle, final HashSet<Long> hashSet, final Runnable runnable) {
        String str2;
        ConnectionsManager connectionsManager = ConnectionsManager.getInstance(i);
        final MessagesController messagesController = MessagesController.getInstance(i);
        if (tLObject instanceof TLGen_User) {
            final TLGen_User user = (TLGen_User) tLObject;
            final int size = searchBundle.botTracks.size();
            final int[] iArr = {user.bot ? 2 : 1};
            final Runnable runnable2 = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda4
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramMusicBots.lambda_queryResolvedSource_6(iArr, user, searchBundle, size, str, i, source, hashSet, runnable);
                }
            };
            if (user.bot) {
                TLMethod_messages_getInlineBotResults tL_messages_getInlineBotResults = new TLMethod_messages_getInlineBotResults();
                tL_messages_getInlineBotResults.bot = messagesController.getInputUser(user);
                tL_messages_getInlineBotResults.peer = new TLGen_InputPeer_inputPeerSelf();
                str2 = str;
                tL_messages_getInlineBotResults.query = str2;
                tL_messages_getInlineBotResults.offset = "";
                connectionsManager.sendRequest(tL_messages_getInlineBotResults, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda5
                    public final void run(TLObject tLObject2, TLRPC.TL_error tLRPC$TL_error) {
                        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda27
                            @Override // java.lang.Runnable
                            public final void run() {
                                IosgramMusicBots.lambda_queryResolvedSource_7(tLObject2, messagesController, source, hashSet, user, i, searchBundle, runnable);
                            }
                        });
                    }
                });
            } else {
                str2 = str;
            }
            searchPeerMusic(i, messagesController.getInputPeer(user.id), source.username, str2, searchBundle, hashSet, runnable2);
            return;
        }
        if (tLObject instanceof TLGen_Chat) {
            searchPeerMusic(i, messagesController.getInputPeer(-((TLGen_Chat) tLObject).id), source.username, str, searchBundle, hashSet, runnable);
        } else {
            runnable.run();
        }
    }

    static void lambda_queryResolvedSource_6(int[] iArr, TLGen_User user, SearchBundle searchBundle, int i, String str, int i2, Source source, HashSet hashSet, Runnable runnable) {
        int i3 = iArr[0] - 1;
        iArr[0] = i3;
        if (i3 > 0) {
            return;
        }
        if (user.bot && searchBundle.botTracks.size() == i && str != null && str.trim().length() >= 2) {
            queryChatBotSilently(i2, source, user, str.trim(), searchBundle, hashSet, runnable);
        } else {
            runnable.run();
        }
    }

    static void lambda_queryResolvedSource_7(TLObject tLObject, MessagesController messagesController, Source source, HashSet hashSet, TLGen_User user, int i, SearchBundle searchBundle, Runnable runnable) {
        String musicAuthor;
        if (tLObject instanceof TLGen_messages_BotResults) {
            TLGen_messages_BotResults messages_botresults = (TLGen_messages_BotResults) tLObject;
            messagesController.putUsers(messages_botresults.users, false);
            int iAbs = (-900000) - Math.abs(source.username.hashCode() % 50000);
            for (TLGen_BotInlineResult botInlineResult : messages_botresults.results) {
                TLRPC.Document documentExtractInlineAudioDocument = extractInlineAudioDocument(botInlineResult, botInlineResult.title, botInlineResult.description);
                if (documentExtractInlineAudioDocument != null && hashSet.add(Long.valueOf(documentExtractInlineAudioDocument.id))) {
                    TLRPC.TL_message tL_message = new TLRPC.TL_message();
                    int i2 = iAbs - 1;
                    tL_message.id = iAbs;
                    tL_message.dialog_id = user.id;
                    tL_message.peer_id = new TLGen_Peer_peerUser();
                    tL_message.peer_id.user_id = user.id;
                    tL_message.date = ConnectionsManager.getInstance(i).getCurrentTime();
                    tL_message.message = botInlineResult.title != null ? botInlineResult.title : "";
                    tL_message.media = new TLRPC.TL_messageMediaDocument();
                    tL_message.media.flags |= 1;
                    tL_message.media.document = documentExtractInlineAudioDocument;
                    try {
                        MessageObject messageObject = new MessageObject(i, tL_message, false, false);
                        IosgramMusicLibrary.Track track = new IosgramMusicLibrary.Track();
                        track.docId = documentExtractInlineAudioDocument.id;
                        track.setTransientMo(messageObject);
                        track.title = TextUtils.isEmpty(messageObject.getMusicTitle()) ? botInlineResult.title != null ? botInlineResult.title : "Track" : messageObject.getMusicTitle();
                        if (!TextUtils.isEmpty(messageObject.getMusicAuthor(false))) {
                            musicAuthor = messageObject.getMusicAuthor(false);
                        } else if (botInlineResult.description != null) {
                            musicAuthor = botInlineResult.description;
                        } else {
                            musicAuthor = "@" + source.username;
                        }
                        track.artist = musicAuthor;
                        track.botUsername = source.username;
                        track.date = tL_message.date;
                        searchBundle.botTracks.add(track);
                    } catch (Throwable unused) {
                    }
                    iAbs = i2;
                }
            }
        }
        runnable.run();
    }

    private static boolean isPlayableAudioDoc(TLRPC.Document document) {
        if (document == null) {
            return false;
        }
        if (MessageObject.isMusicDocument(document)) {
            return true;
        }
        if (document.mime_type != null) {
            String lowerCase = document.mime_type.toLowerCase(Locale.ROOT);
            if (lowerCase.startsWith("audio/") && !AudioRecordingSession.MIME_TYPE.equals(lowerCase)) {
                return true;
            }
        }
        String documentFileName = FileLoader.getDocumentFileName(document);
        if (!TextUtils.isEmpty(documentFileName)) {
            String lowerCase2 = documentFileName.toLowerCase(Locale.ROOT);
            if (lowerCase2.endsWith(".flac") || lowerCase2.endsWith(".mp3") || lowerCase2.endsWith(".m4a") || lowerCase2.endsWith(".wav") || lowerCase2.endsWith(".alac") || lowerCase2.endsWith(".aac")) {
                return true;
            }
        }
        return false;
    }

    private static void ensureMusicAttribute(TLRPC.Document document, String str, String str2, double d) {
        if (document != null) {
            for (int i = 0; i < document.attributes.size(); i++) {
                if ((document.attributes.get(i) instanceof TLRPC.TL_documentAttributeAudio) && !((TLRPC.DocumentAttribute) document.attributes.get(i)).voice) {
                    return;
                }
            }
            TLRPC.TL_documentAttributeAudio tL_documentAttributeAudio = new TLRPC.TL_documentAttributeAudio();
            tL_documentAttributeAudio.voice = false;
            tL_documentAttributeAudio.flags |= 3;
            if (TextUtils.isEmpty(str)) {
                String documentFileName = FileLoader.getDocumentFileName(document);
                if (!TextUtils.isEmpty(documentFileName)) {
                    int iLastIndexOf = documentFileName.lastIndexOf(46);
                    str = iLastIndexOf > 0 ? documentFileName.substring(0, iLastIndexOf) : documentFileName;
                    String[] strArrSplitArtistTitle = splitArtistTitle(str);
                    if (strArrSplitArtistTitle != null) {
                        str2 = strArrSplitArtistTitle[0];
                        str = strArrSplitArtistTitle[1];
                    }
                }
            }
            if (TextUtils.isEmpty(str)) {
                str = "Track";
            }
            tL_documentAttributeAudio.title = str;
            if (TextUtils.isEmpty(str2)) {
                str2 = "";
            }
            tL_documentAttributeAudio.performer = str2;
            if (d <= 0.0d) {
                d = 0.0d;
            }
            tL_documentAttributeAudio.duration = d;
            document.attributes.add(tL_documentAttributeAudio);
        }
    }

    private static TLRPC.Document extractInlineAudioDocument(TLGen_BotInlineResult botInlineResult, String str, String str2) {
        if (botInlineResult == null || botInlineResult.document == null || !isPlayableAudioDoc(botInlineResult.document)) {
            return null;
        }
        ensureMusicAttribute(botInlineResult.document, str, str2, 0.0d);
        return botInlineResult.document;
    }

    private static void searchPeerMusic(final int i, TLGen_InputPeer inputPeer, final String str, final String str2, final SearchBundle searchBundle, final HashSet<Long> hashSet, final Runnable runnable) {
        if (inputPeer == null || (inputPeer instanceof TLGen_InputPeer_inputPeerEmpty)) {
            runnable.run();
            return;
        }
        TLMethod_messages_search tL_messages_search = new TLMethod_messages_search();
        tL_messages_search.peer = inputPeer;
        tL_messages_search.q = str2;
        tL_messages_search.filter = new TLGen_MessagesFilter_inputMessagesFilterEmpty();
        tL_messages_search.limit = 40;
        tL_messages_search.top_msg_id = 0;
        ConnectionsManager.getInstance(i).sendRequest(tL_messages_search, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda34
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda26
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramMusicBots.lambda_searchPeerMusic_9(tLObject, i, str, str, searchBundle, hashSet, runnable);
                    }
                });
            }
        });
    }

    static void lambda_searchPeerMusic_9(TLObject tLObject, int i, String str, String str2, SearchBundle searchBundle, HashSet hashSet, Runnable runnable) {
        if (tLObject instanceof TLGen_messages_Messages) {
            TLGen_messages_Messages messages_messages = (TLGen_messages_Messages) tLObject;
            MessagesController.getInstance(i).putUsers(messages_messages.users, false);
            MessagesController.getInstance(i).putChats(messages_messages.chats, false);
            parseBotReplyMessages(i, str, messages_messages.messages, str2, searchBundle, hashSet);
        }
        runnable.run();
    }

    private static void queryChatBotSilently(final int i, final Source source, final TLGen_User user, final String str, final SearchBundle searchBundle, final HashSet<Long> hashSet, final Runnable runnable) {
        final MessagesController messagesController = MessagesController.getInstance(i);
        final ConnectionsManager connectionsManager = ConnectionsManager.getInstance(i);
        final TLGen_InputPeer inputPeer = messagesController.getInputPeer(user.id);
        if (inputPeer == null || (inputPeer instanceof TLGen_InputPeer_inputPeerEmpty)) {
            runnable.run();
            return;
        }
        TLMethod_messages_getHistory tL_messages_getHistory = new TLMethod_messages_getHistory();
        tL_messages_getHistory.peer = inputPeer;
        tL_messages_getHistory.limit = 6;
        connectionsManager.sendRequest(tL_messages_getHistory, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda10
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda28
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramMusicBots.lambda_queryChatBotSilently_12(tLObject, messagesController, str, searchBundle, i, source, hashSet, runnable, user, inputPeer, connectionsManager);
                    }
                });
            }
        });
    }

    static void lambda_queryChatBotSilently_12(TLObject tLObject, MessagesController messagesController, String str, final SearchBundle searchBundle, final int i, Source source, final HashSet hashSet, final Runnable runnable, TLGen_User user, final TLGen_InputPeer inputPeer, ConnectionsManager connectionsManager) {
        Source source2;
        final int i2;
        if (tLObject instanceof TLGen_messages_Messages) {
            TLGen_messages_Messages messages_messages = (TLGen_messages_Messages) tLObject;
            messagesController.putUsers(messages_messages.users, false);
            messagesController.putChats(messages_messages.chats, false);
            int i3 = 0;
            for (TLRPC.Message message : messages_messages.messages) {
                if (message.id > i3) {
                    i3 = message.id;
                }
            }
            Iterator it = messages_messages.messages.iterator();
            while (true) {
                if (!it.hasNext()) {
                    source2 = source;
                    break;
                }
                TLRPC.Message message2 = (TLRPC.Message) it.next();
                if (message2.out && message2.message != null && message2.message.trim().equalsIgnoreCase(str)) {
                    int size = searchBundle.botTracks.size();
                    source2 = source;
                    parseBotReplyMessages(i, source2.username, messages_messages.messages, null, searchBundle, hashSet);
                    if (searchBundle.botTracks.size() <= size) {
                        break;
                    }
                    runnable.run();
                    return;
                }
            }
            i2 = i3;
        } else {
            source2 = source;
            i2 = 0;
        }
        String str2 = i + ":" + user.id + ":" + str.toLowerCase(Locale.ROOT);
        long jCurrentTimeMillis = System.currentTimeMillis();
        LinkedHashMap<String, Long> linkedHashMap = RECENT_SILENT_BOT_QUERIES;
        synchronized (linkedHashMap) {
            Long l = linkedHashMap.get(str2);
            if (l != null && jCurrentTimeMillis - l.longValue() < 15000) {
                runnable.run();
                return;
            }
            linkedHashMap.put(str2, Long.valueOf(jCurrentTimeMillis));
            TLRPC.TL_messages_sendMessage tL_messages_sendMessage = new TLRPC.TL_messages_sendMessage();
            tL_messages_sendMessage.peer = inputPeer;
            tL_messages_sendMessage.message = str;
            tL_messages_sendMessage.random_id = Utilities.random.nextLong();
            tL_messages_sendMessage.silent = true;
            tL_messages_sendMessage.background = true;
            final Source source3 = source2;
            connectionsManager.sendRequest(tL_messages_sendMessage, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda25
                public final void run(TLObject tLObject2, TLRPC.TL_error tLRPC$TL_error) {
                    IosgramMusicBots.lambda_queryChatBotSilently_11(runnable, i, inputPeer, source3, i2, searchBundle, hashSet, tLObject2, tLRPC$TL_error);
                }
            });
        }
    }

    static void lambda_queryChatBotSilently_11(Runnable runnable, int i, TLGen_InputPeer inputPeer, Source source, int i2, SearchBundle searchBundle, HashSet hashSet, TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
        if (tLRPC$TL_error != null) {
            AndroidUtilities.runOnUIThread(runnable);
        } else {
            pollBotReplyHistory(i, inputPeer, source.username, i2, 0, searchBundle, hashSet, runnable);
        }
    }

    private static void pollBotReplyHistory(final int i, final TLGen_InputPeer inputPeer, final String str, final int i2, final int i3, final SearchBundle searchBundle, final HashSet<Long> hashSet, final Runnable runnable) {
        int[] iArr = {1150, 1300, 1600, LiveCommentsView.MAX_MESSAGES_COUNT};
        if (i3 >= 4) {
            AndroidUtilities.runOnUIThread(runnable);
        } else {
            AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda29
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramMusicBots.lambda_pollBotReplyHistory_16(inputPeer, i, i2, searchBundle, str, hashSet, runnable, i3);
                }
            }, iArr[i3]);
        }
    }

    static void lambda_pollBotReplyHistory_16(final TLGen_InputPeer inputPeer, final int i, final int i2, final SearchBundle searchBundle, final String str, final HashSet hashSet, final Runnable runnable, final int i3) {
        TLMethod_messages_getHistory tL_messages_getHistory = new TLMethod_messages_getHistory();
        tL_messages_getHistory.peer = inputPeer;
        tL_messages_getHistory.limit = 8;
        ConnectionsManager.getInstance(i).sendRequest(tL_messages_getHistory, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda32
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda38
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramMusicBots.lambda_pollBotReplyHistory_14(tLObject, i, i, searchBundle, str, hashSet, runnable, inputPeer, i);
                    }
                });
            }
        });
    }

    static void lambda_pollBotReplyHistory_14(TLObject tLObject, int i, int i2, SearchBundle searchBundle, String str, HashSet hashSet, Runnable runnable, TLGen_InputPeer inputPeer, int i3) {
        if (tLObject instanceof TLGen_messages_Messages) {
            TLGen_messages_Messages messages_messages = (TLGen_messages_Messages) tLObject;
            MessagesController.getInstance(i).putUsers(messages_messages.users, false);
            MessagesController.getInstance(i).putChats(messages_messages.chats, false);
            ArrayList arrayList = new ArrayList();
            for (TLRPC.Message message : messages_messages.messages) {
                if (!message.out && message.id > i2) {
                    arrayList.add(message);
                }
            }
            if (!arrayList.isEmpty()) {
                int size = searchBundle.botTracks.size();
                parseBotReplyMessages(i, str, arrayList, null, searchBundle, hashSet);
                if (searchBundle.botTracks.size() > size) {
                    runnable.run();
                    return;
                }
            }
        }
        pollBotReplyHistory(i, inputPeer, str, i2, i3 + 1, searchBundle, hashSet, runnable);
    }

    private static void parseBotReplyMessages(int i, String str, ArrayList<TLRPC.Message> arrayList, String str2, SearchBundle searchBundle, HashSet<Long> hashSet) {
        if (arrayList == null || arrayList.isEmpty()) {
            return;
        }
        // Note: str2 (the query) is lowercased like in 33e but, as in the 33e bytecode, it does not filter buttons.
        final String lowerCase = str2 != null ? str2.trim().toLowerCase(Locale.ROOT) : null;
        for (TLRPC.Message next : arrayList) {
            if (next == null) {
                continue;
            }
            long dialogId = MessageObject.getDialogId(next);
            next.dialog_id = dialogId;
            TLRPC.Document document = MessageObject.getDocument(next);
            if (document != null && isPlayableAudioDoc(document)) {
                ensureMusicAttribute(document, null, "@" + str, 0.0d);
                if (hashSet.add(Long.valueOf(document.id))) {
                    try {
                        MessageObject messageObject = new MessageObject(i, next, false, false);
                        IosgramMusicLibrary.Track track = new IosgramMusicLibrary.Track();
                        track.docId = document.id;
                        track.setTransientMo(messageObject);
                        track.title = messageObject.getMusicTitle();
                        track.artist = messageObject.getMusicAuthor(false);
                        track.botUsername = str;
                        track.date = next.date;
                        track.groupedId = next.grouped_id;
                        searchBundle.botTracks.add(track);
                    } catch (Throwable unused) {
                    }
                }
                continue;
            }
            if (next.out || !(next.reply_markup instanceof TLRPC.TL_replyInlineMarkup) || dialogId <= 0) {
                continue;
            }
            HashMap<Integer, String> numberedTrackLines = parseNumberedTrackLines(next.message);
            int i2 = 0;
            for (TL_keyboard.KeyboardInlineButtonRow row : ((TLRPC.TL_replyInlineMarkup) next.reply_markup).rows) {
                if (row == null || row.buttons == null) {
                    continue;
                }
                for (TL_keyboard.KeyboardInlineButton button : row.buttons) {
                    i2++;
                    if (button == null || !(button.type instanceof TL_keyboard.TL_inlineButtonTypeCallback)) {
                        continue;
                    }
                    byte[] bArr = ((TL_keyboard.TL_inlineButtonTypeCallback) button.type).data;
                    if (bArr == null || bArr.length == 0) {
                        continue;
                    }
                    String strTrim = button.text != null ? button.text.trim() : "";
                    if (strTrim.isEmpty()) {
                        continue;
                    }
                    if (strTrim.matches("^\\d{1,2}$")) {
                        strTrim = numberedTrackLines.get(Utilities.parseInt(strTrim));
                    } else if (isNavigationOrControlButton(strTrim)) {
                        strTrim = null;
                    }
                    if (TextUtils.isEmpty(strTrim)) {
                        continue;
                    }
                    ParsedLabel trackLabel = parseTrackLabel(strTrim, "@" + str);
                    if (trackLabel == null || TextUtils.isEmpty(trackLabel.title)) {
                        continue;
                    }
                    long j = -((Math.abs(next.id) * 1000) + ((long) i2) + ((Math.abs(str.hashCode()) % 100000) * 1000000));
                    if (hashSet.add(Long.valueOf(j))) {
                        IosgramMusicLibrary.Track track2 = new IosgramMusicLibrary.Track();
                        track2.account = i;
                        track2.docId = j;
                        track2.title = trackLabel.title;
                        track2.artist = trackLabel.artist;
                        track2.duration = trackLabel.durationSec;
                        track2.date = next.date;
                        track2.botPeerId = dialogId;
                        track2.botMenuMsgId = next.id;
                        track2.botCallbackData = bArr;
                        track2.botUsername = str;
                        searchBundle.botTracks.add(track2);
                    }
                }
            }
        }
    }

    private static HashMap<Integer, String> parseNumberedTrackLines(String str) {
        Integer num;
        int iIntValue;
        HashMap<Integer, String> map = new HashMap<>();
        if (!TextUtils.isEmpty(str)) {
            String[] strArrSplit = str.split("\\r?\\n");
            Pattern patternCompile = Pattern.compile("^\\s*(?:[\\p{So}\\p{Cn}]\\s*)*(\\d{1,2})[\\.)\\s]+(.{4,})$");
            for (String str2 : strArrSplit) {
                Matcher matcher = patternCompile.matcher(str2.trim());
                if (matcher.find() && (iIntValue = (num = Utilities.parseInt(matcher.group(1))).intValue()) > 0 && iIntValue <= 30 && !map.containsKey(num)) {
                    map.put(num, matcher.group(2).trim());
                }
            }
        }
        return map;
    }

    private static boolean isNavigationOrControlButton(String str) {
        String lowerCase = str.replaceAll("[\\p{So}\\p{Cn}⬅➡◀▶«»<>❌✖➕🔄🏠🔍⚙]", "").trim().toLowerCase(Locale.ROOT);
        if (lowerCase.length() < 3 || lowerCase.matches("^\\d+\\s*/\\s*\\d+$")) {
            return true;
        }
        String[] strArr = {"далее", "назад", "вперёд", "вперед", "закрыть", "отмена", "меню", "ещё", "еще", "настройки", "помощь", "альбомы", "артисты", "исполнители", "треки", "плейлисты", "скачать все", "next", "prev", "previous", "back", "close", "cancel", "menu", "more", IosgramTabs.SETTINGS, "help", "albums", "artists", "tracks", "page"};
        for (int i = 0; i < 31; i++) {
            if (lowerCase.equals(strArr[i])) {
                return true;
            }
        }
        return false;
    }

    private static final class ParsedLabel {
        String artist;
        double durationSec;
        String title;

        private ParsedLabel() {
        }
    }

    private static String[] splitArtistTitle(String str) {
        String[] strArr = {" — ", " – ", " - ", " —", " -"};
        for (int i = 0; i < 5; i++) {
            String str2 = strArr[i];
            int iIndexOf = str.indexOf(str2);
            if (iIndexOf > 0 && str2.length() + iIndexOf < str.length()) {
                return new String[]{str.substring(0, iIndexOf).trim(), str.substring(iIndexOf + str2.length()).trim()};
            }
        }
        return null;
    }

    private static ParsedLabel parseTrackLabel(String str, String str2) {
        double dIntValue;
        if (TextUtils.isEmpty(str)) {
            return null;
        }
        String strTrim = str.replaceAll("^[\\s🎵🎶💿🎧🔥▶▶️🎼📀🔊•·]+", "").trim().replaceFirst("^\\d{1,2}[\\.)]\\s+", "").trim();
        Matcher matcher = Pattern.compile("(?:\\(|\\[|\\|\\s*)?(\\d{1,2}):(\\d{2})(?:\\)|\\])?\\s*$").matcher(strTrim);
        if (matcher.find()) {
            dIntValue = (Utilities.parseInt(matcher.group(1)).intValue() * 60) + Utilities.parseInt(matcher.group(2)).intValue();
            strTrim = strTrim.substring(0, matcher.start()).trim();
        } else {
            Matcher matcher2 = Pattern.compile("^(\\d{1,2}):(\\d{2})\\s*[\\|·-]\\s*").matcher(strTrim);
            if (matcher2.find()) {
                dIntValue = (Utilities.parseInt(matcher2.group(1)).intValue() * 60) + Utilities.parseInt(matcher2.group(2)).intValue();
                strTrim = strTrim.substring(matcher2.end()).trim();
            } else {
                dIntValue = 0.0d;
            }
        }
        if (strTrim.isEmpty()) {
            return null;
        }
        ParsedLabel parsedLabel = new ParsedLabel();
        parsedLabel.durationSec = dIntValue;
        String[] strArrSplitArtistTitle = splitArtistTitle(strTrim);
        if (strArrSplitArtistTitle != null) {
            parsedLabel.artist = strArrSplitArtistTitle[0];
            parsedLabel.title = strArrSplitArtistTitle[1];
            return parsedLabel;
        }
        parsedLabel.artist = str2;
        parsedLabel.title = strTrim;
        return parsedLabel;
    }

    public static void resolveAndPlayCallbackTrack(final BaseFragment baseFragment, final IosgramMusicLibrary.Track track, final Runnable runnable) {
        if (baseFragment == null || track == null || !track.isBotCallbackTrack() || track.botFetching) {
            return;
        }
        final int currentAccount = baseFragment.getCurrentAccount();
        MessagesController messagesController = MessagesController.getInstance(currentAccount);
        final ConnectionsManager connectionsManager = ConnectionsManager.getInstance(currentAccount);
        final TLGen_InputPeer inputPeer = messagesController.getInputPeer(track.botPeerId);
        if (inputPeer == null || (inputPeer instanceof TLGen_InputPeer_inputPeerEmpty)) {
            return;
        }
        track.botFetching = true;
        if (runnable != null) {
            runnable.run();
        }
        TLMethod_messages_getHistory tL_messages_getHistory = new TLMethod_messages_getHistory();
        tL_messages_getHistory.peer = inputPeer;
        tL_messages_getHistory.limit = 3;
        connectionsManager.sendRequest(tL_messages_getHistory, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda35
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda9
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramMusicBots.lambda_resolveAndPlayCallbackTrack_19(track, tLObject, inputPeer, connectionsManager, baseFragment, currentAccount, runnable);
                    }
                });
            }
        });
    }

    static void lambda_resolveAndPlayCallbackTrack_19(final IosgramMusicLibrary.Track track, TLObject tLObject, final TLGen_InputPeer inputPeer, ConnectionsManager connectionsManager, final BaseFragment baseFragment, final int i, final Runnable runnable) {
        int i2 = track.botMenuMsgId;
        if (tLObject instanceof TLGen_messages_Messages) {
            for (TLRPC.Message message : ((TLGen_messages_Messages) tLObject).messages) {
                if (message.id > i2) {
                    i2 = message.id;
                }
            }
        }
        final int i3 = i2;
        TLMethod_messages_getBotCallbackAnswer tL_messages_getBotCallbackAnswer = new TLMethod_messages_getBotCallbackAnswer();
        tL_messages_getBotCallbackAnswer.peer = inputPeer;
        tL_messages_getBotCallbackAnswer.msg_id = track.botMenuMsgId;
        tL_messages_getBotCallbackAnswer.flags |= 1;
        tL_messages_getBotCallbackAnswer.data = track.botCallbackData;
        connectionsManager.sendRequest(tL_messages_getBotCallbackAnswer, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda6
            public final void run(TLObject tLObject2, TLRPC.TL_error tLRPC$TL_error) {
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda8
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramMusicBots.pollCallbackAudioResult(baseFragment, i, inputPeer, track, i, false, 0, runnable);
                    }
                });
            }
        });
    }

        public static void pollCallbackAudioResult(final BaseFragment baseFragment, final int i, final TLGen_InputPeer inputPeer, final IosgramMusicLibrary.Track track, final int i2, final boolean z, final int i3, final Runnable runnable) {
        int[] iArr = {800, 1100, 1400, 1800, 2200, 2600};
        if (i3 >= 6) {
            track.botFetching = false;
            if (runnable != null) {
                runnable.run();
            }
            if (baseFragment == null || baseFragment.getParentActivity() == null) {
                return;
            }
            BulletinFactory.of(baseFragment).createSimpleBulletin(R.raw.error, IosgramConfig.t("Бот @" + track.botUsername + " долго готовит файл — попробуйте нажать ещё раз через пару секунд", "Bot @" + track.botUsername + " is still preparing the file — tap again in a moment")).show();
            return;
        }
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda12
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicBots.lambda_pollCallbackAudioResult_24(inputPeer, i, i2, track, runnable, z, baseFragment, i3);
            }
        }, iArr[i3]);
    }

    static void lambda_pollCallbackAudioResult_24(final TLGen_InputPeer inputPeer, final int i, final int i2, final IosgramMusicLibrary.Track track, final Runnable runnable, final boolean z, final BaseFragment baseFragment, final int i3) {
        TLMethod_messages_getHistory tL_messages_getHistory = new TLMethod_messages_getHistory();
        tL_messages_getHistory.peer = inputPeer;
        tL_messages_getHistory.limit = 6;
        ConnectionsManager.getInstance(i).sendRequest(tL_messages_getHistory, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda36
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda7
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramMusicBots.lambda_pollCallbackAudioResult_22(tLObject, i, i, track, runnable, z, inputPeer, baseFragment, i);
                    }
                });
            }
        });
    }

    static void lambda_pollCallbackAudioResult_22(TLObject tLObject, int i, int i2, IosgramMusicLibrary.Track track, Runnable runnable, boolean z, TLGen_InputPeer inputPeer, BaseFragment baseFragment, int i3) {
        TLRPC.Document document;
        if (tLObject instanceof TLGen_messages_Messages) {
            TLGen_messages_Messages messages_messages = (TLGen_messages_Messages) tLObject;
            MessagesController.getInstance(i).putUsers(messages_messages.users, false);
            MessagesController.getInstance(i).putChats(messages_messages.chats, false);
            for (TLRPC.Message message : messages_messages.messages) {
                if (!message.out && message.id > i2 && (document = MessageObject.getDocument(message)) != null && isPlayableAudioDoc(document)) {
                    ensureMusicAttribute(document, track.title, track.artist, track.duration);
                    message.dialog_id = MessageObject.getDialogId(message);
                    try {
                        MessageObject messageObject = new MessageObject(i, message, false, false);
                        track.docId = document.id;
                        track.botCallbackData = null;
                        track.botFetching = false;
                        track.setTransientMo(messageObject);
                        IosgramMusicLibrary.get(i).addMessageObject(messageObject);
                        ArrayList arrayList = new ArrayList();
                        arrayList.add(messageObject);
                        MediaController.getInstance().iosgramSetPlaylist(arrayList, messageObject);
                        if (runnable != null) {
                            runnable.run();
                            return;
                        }
                        return;
                    } catch (Throwable unused) {
                        continue;
                    }
                }
            }
            if (!z) {
                for (TLRPC.Message message2 : messages_messages.messages) {
                    if (!message2.out && message2.id >= track.botMenuMsgId && (message2.reply_markup instanceof TLRPC.TL_replyInlineMarkup) && (message2.id > i2 || message2.edit_date > 0)) {
                        byte[] bArrPickPreferredAudioSubButtonData = pickPreferredAudioSubButtonData((TLRPC.TL_replyInlineMarkup) message2.reply_markup);
                        if (bArrPickPreferredAudioSubButtonData != null && bArrPickPreferredAudioSubButtonData.length > 0) {
                            TLMethod_messages_getBotCallbackAnswer tL_messages_getBotCallbackAnswer = new TLMethod_messages_getBotCallbackAnswer();
                            tL_messages_getBotCallbackAnswer.peer = inputPeer;
                            tL_messages_getBotCallbackAnswer.msg_id = message2.id;
                            tL_messages_getBotCallbackAnswer.flags |= 1;
                            tL_messages_getBotCallbackAnswer.data = bArrPickPreferredAudioSubButtonData;
                            ConnectionsManager.getInstance(i).sendRequest(tL_messages_getBotCallbackAnswer, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda21
                                public final void run(TLObject tLObject2, TLRPC.TL_error tLRPC$TL_error) {
                                    IosgramMusicBots.lambda_pollCallbackAudioResult_21(tLObject2, tLRPC$TL_error);
                                }
                            });
                            pollCallbackAudioResult(baseFragment, i, inputPeer, track, i2, true, i3 + 1, runnable);
                            return;
                        }
                    }
                }
            }
        }
        pollCallbackAudioResult(baseFragment, i, inputPeer, track, i2, z, i3 + 1, runnable);
    }

    private static byte[] pickPreferredAudioSubButtonData(TLRPC.TL_replyInlineMarkup tL_replyInlineMarkup) {
        byte[] bArr;
        byte[] bArr2 = null;
        if (tL_replyInlineMarkup != null && tL_replyInlineMarkup.rows != null) {
            for (TL_keyboard.KeyboardInlineButtonRow keyboardInlineButtonRow : tL_replyInlineMarkup.rows) {
                if (keyboardInlineButtonRow != null && keyboardInlineButtonRow.buttons != null) {
                    for (TL_keyboard.KeyboardInlineButton keyboardInlineButton : keyboardInlineButtonRow.buttons) {
                        if (keyboardInlineButton != null && keyboardInlineButton.text != null && (keyboardInlineButton.type instanceof TL_keyboard.TL_inlineButtonTypeCallback) && (bArr = ((TL_keyboard.TL_inlineButtonTypeCallback) keyboardInlineButton.type).data) != null && bArr.length != 0) {
                            String lowerCase = keyboardInlineButton.text.toLowerCase(Locale.ROOT);
                            if (lowerCase.contains("flac") || lowerCase.contains("lossless") || lowerCase.contains("mp3") || lowerCase.contains("320") || lowerCase.contains("скачать") || lowerCase.contains("download") || lowerCase.contains("аудио")) {
                                return bArr;
                            }
                            if (bArr2 == null && !isNavigationOrControlButton(keyboardInlineButton.text)) {
                                bArr2 = bArr;
                            }
                        }
                    }
                }
            }
        }
        return bArr2;
    }

    private static void buildTelegramAlbumHits(String str, ArrayList<IosgramMusicLibrary.Track> arrayList, ArrayList<IosgramMusicLibrary.Track> arrayList2, ArrayList<AlbumHit> arrayList3) {
        if (!org.telegram.ui.iosgram.music.IosgramMusicProviders.telegramChannelSearchEnabled()) {
            return;
        }
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        ArrayList<IosgramMusicLibrary.Track> arrayList4 = new ArrayList();
        if (arrayList2 != null) {
            arrayList4.addAll(arrayList2);
        }
        if (arrayList != null) {
            arrayList4.addAll(arrayList);
        }
        for (IosgramMusicLibrary.Track track : arrayList4) {
            String str2 = null;
            MessageObject messageObjectMo = track != null ? track.mo() : null;
            if (track != null && messageObjectMo != null) {
                String str3 = track.album;
                if (TextUtils.isEmpty(str3) && messageObjectMo.getDocument() != null) {
                    for (TLRPC.DocumentAttribute documentAttribute : messageObjectMo.getDocument().attributes) {
                        if (documentAttribute instanceof TLRPC.TL_documentAttributeAudio) {
                            TextUtils.isEmpty(documentAttribute.title);
                        }
                    }
                }
                if (!TextUtils.isEmpty(str3)) {
                    str2 = "tag:" + str3.toLowerCase(Locale.ROOT) + "|" + track.artistOrUnknown().toLowerCase(Locale.ROOT);
                } else if (track.groupedId != 0) {
                    str2 = "grp:" + track.groupedId;
                }
                if (str2 != null) {
                    AlbumHit albumHit = (AlbumHit) linkedHashMap.get(str2);
                    if (albumHit == null) {
                        albumHit = new AlbumHit();
                        albumHit.id = str2;
                        if (TextUtils.isEmpty(str3)) {
                            str3 = track.artistOrUnknown() + " — " + IosgramConfig.t("Альбом", "Album");
                        }
                        albumHit.title = str3;
                        albumHit.artist = track.artistOrUnknown();
                        albumHit.sourceLabel = "Telegram";
                        linkedHashMap.put(str2, albumHit);
                    }
                    Iterator<IosgramMusicLibrary.Track> it = albumHit.telegramTracks.iterator();
                    do {
                        if (!it.hasNext()) {
                            albumHit.telegramTracks.add(track);
                            albumHit.trackCount = albumHit.telegramTracks.size();
                            break;
                        }
                    } while (it.next().docId != track.docId);
                }
            }
        }
        for (Object albumHit2Obj : linkedHashMap.values()) { AlbumHit albumHit2 = (AlbumHit) albumHit2Obj;
            if (albumHit2.telegramTracks.size() >= 2) {
                Collections.sort(albumHit2.telegramTracks, new Comparator() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda16
                    @Override // java.util.Comparator
                    public final int compare(Object obj, Object obj2) {
                        return Integer.compare(((IosgramMusicLibrary.Track) obj).msgId, ((IosgramMusicLibrary.Track) obj2).msgId);
                    }
                });
                arrayList3.add(albumHit2);
            }
        }
    }

    private static ArrayList<AlbumHit> fetchCatalogAlbums(String str) {
        JSONArray jSONArrayOptJSONArray;
        ArrayList<AlbumHit> arrayList = new ArrayList<>();
        try {
            String string = IosgramHttp.getString("https://itunes.apple.com/search?entity=album&limit=8&country=" + (IosgramConfig.isRussian() ? IosgramVoiceSpeech.LANG_RU : "us") + "&term=" + URLEncoder.encode(str, "UTF-8"), 7000, 524288);
            if (!TextUtils.isEmpty(string) && (jSONArrayOptJSONArray = new JSONObject(string).optJSONArray("results")) != null) {
                for (int i = 0; i < jSONArrayOptJSONArray.length(); i++) {
                    JSONObject jSONObjectOptJSONObject = jSONArrayOptJSONArray.optJSONObject(i);
                    if (jSONObjectOptJSONObject != null) {
                        long jOptLong = jSONObjectOptJSONObject.optLong("collectionId", 0L);
                        String strTrim = jSONObjectOptJSONObject.optString("collectionName", "").trim();
                        String strTrim2 = jSONObjectOptJSONObject.optString("artistName", "").trim();
                        int iOptInt = jSONObjectOptJSONObject.optInt("trackCount", 0);
                        if (jOptLong > 0 && !TextUtils.isEmpty(strTrim) && iOptInt > 1) {
                            AlbumHit albumHit = new AlbumHit();
                            albumHit.id = "itunes:" + jOptLong;
                            albumHit.collectionId = jOptLong;
                            albumHit.title = strTrim;
                            albumHit.artist = strTrim2;
                            albumHit.trackCount = iOptInt;
                            albumHit.sourceLabel = IosgramConfig.t("Каталог альбомов", "Album Catalog");
                            String strOptString = jSONObjectOptJSONObject.optString("artworkUrl100", "");
                            if (!TextUtils.isEmpty(strOptString)) {
                                strOptString = strOptString.replace("100x100bb", "600x600bb");
                            }
                            albumHit.artworkUrl = strOptString;
                            arrayList.add(albumHit);
                        }
                    }
                }
            }
        } catch (Throwable unused) {
        }
        return arrayList;
    }

    public static void dispatchToBotChat(final BaseFragment baseFragment, final Source source, final String str) {
        if (baseFragment == null || source == null || TextUtils.isEmpty(source.username)) {
            return;
        }
        final int currentAccount = baseFragment.getCurrentAccount();
        final MessagesController messagesController = MessagesController.getInstance(currentAccount);
        final Runnable runnable = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda23
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicBots.lambda_dispatchToBotChat_26(messagesController, source, baseFragment, str, currentAccount);
            }
        };
        if (messagesController.getUserOrChat(source.username) != null) {
            runnable.run();
            return;
        }
        TLMethod_contacts_resolveUsername tL_contacts_resolveUsername = new TLMethod_contacts_resolveUsername();
        tL_contacts_resolveUsername.username = source.username;
        ConnectionsManager.getInstance(currentAccount).sendRequest(tL_contacts_resolveUsername, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda24
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda3
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramMusicBots.lambda_dispatchToBotChat_27(tLObject, messagesController, runnable);
                    }
                });
            }
        });
    }

                        static void lambda_dispatchToBotChat_26(MessagesController messagesController, Source source, BaseFragment baseFragment, String str, int i) {
        long j;
        long j2;
        Bundle bundle;
        TLObject userOrChat = messagesController.getUserOrChat(source.username);
        if (userOrChat instanceof TLGen_User) {
            j = ((TLGen_User) userOrChat).id;
        } else if (userOrChat instanceof TLGen_Chat) {
            j = -((TLGen_Chat) userOrChat).id;
        } else {
            j = 0;
        }
        if (j == 0) {
            BulletinFactory.of(baseFragment).createSimpleBulletin(R.raw.error, IosgramConfig.t("Бот @" + source.username + " не найден", "Bot @" + source.username + " not found")).show();
            return;
        }
        if (!TextUtils.isEmpty(str) && j > 0) {
            SendMessagesHelper.getInstance(i).sendMessage(SendMessagesHelper.SendMessageParams.of(str, j, (MessageObject) null, (MessageObject) null, (TLGen_WebPage) null, true, (ArrayList) null, (TLRPC.ReplyMarkup) null, (HashMap) null, true, 0, 0, (MessageObject.SendAnimationData) null, false));
        }
        bundle = new Bundle();
        if (j > 0) {
            bundle.putLong("user_id", j);
        } else {
            bundle.putLong("chat_id", -j);
        }
        baseFragment.presentFragment(new ChatActivity(bundle));
    }

    static void lambda_dispatchToBotChat_27(TLObject tLObject, MessagesController messagesController, Runnable runnable) {
        if (tLObject instanceof TLGen_contacts_ResolvedPeer) {
            TLGen_contacts_ResolvedPeer tL_contacts_resolvedPeer = (TLGen_contacts_ResolvedPeer) tLObject;
            messagesController.putUsers(tL_contacts_resolvedPeer.users, false);
            messagesController.putChats(tL_contacts_resolvedPeer.chats, false);
        }
        runnable.run();
    }

    public static void showRemoteAlbumSheet(BaseFragment var0, final IosgramMusicBots.AlbumHit var1, final Utilities.Callback<String> var2) {
       // 33e: Vineflower port (jadx removed an instruction from a duplicated block here)
       if (var0 != null && var0.getParentActivity() != null && var1 != null) {
          Activity var7 = var0.getParentActivity();
          int var6 = var0.getCurrentAccount();
          int var3;
          int var4;
          int var5;
          if (Theme.isCurrentThemeDark()) {
             var5 = -14935010;
             var4 = -7434605;
             var3 = -1;
          } else {
             var4 = -9605774;
             var3 = -16777216;
             var5 = -1;
          }

          final int fv3 = var3, fv4 = var4;
          org.telegram.ui.ActionBar.BottomSheet.Builder var10 = new org.telegram.ui.ActionBar.BottomSheet.Builder(var7);
          ScrollView var9 = new ScrollView(var7);
          LinearLayout var8 = new LinearLayout(var7);
          var8.setOrientation(1);
          var8.setPadding(AndroidUtilities.dp(16.0F), AndroidUtilities.dp(16.0F), AndroidUtilities.dp(16.0F), AndroidUtilities.dp(24.0F));
          var9.addView(var8);
          LinearLayout var11 = new LinearLayout(var7);
          var11.setOrientation(0);
          var11.setGravity(16);
          BackupImageView var12 = new BackupImageView(var7);
          var12.setRoundRadius(AndroidUtilities.dp(12.0F));
          if (!TextUtils.isEmpty(var1.artworkUrl)) {
             var12.setImage(var1.artworkUrl, "120_120", (Drawable) null);
          } else if (!var1.telegramTracks.isEmpty()) {
             MessageObject var13 = var1.telegramTracks.get(0).mo();
             String var15;
             if (var13 != null) {
                var15 = var13.getArtworkUrl(true);
             } else {
                var15 = null;
             }

             if (!TextUtils.isEmpty(var15)) {
                ImageLocation var16 = ImageLocation.getForPath(var15);
                var12.setImage(var16, "120_120", (Drawable) null, var13);
             }
          }

          var11.addView(var12, LayoutHelper.createLinear(76, 76, 0.0F, 0.0F, 14.0F, 0.0F));
          LinearLayout var30 = new LinearLayout(var7);
          var30.setOrientation(1);
          TextView var17 = new TextView(var7);
          var17.setText(var1.title);
          var17.setTextColor(var3);
          IosFonts.textViewSetTypeface(var17, IosFonts.semibold());
          IosFonts.textViewSetTextSize(var17, 1, 18.0F);
          var30.addView(var17);
          TextView var32 = new TextView(var7);
          StringBuilder var33 = new StringBuilder();
          var33.append(var1.artist);
          String var19;
          if (var1.trackCount > 0) {
             StringBuilder var18 = new StringBuilder(", ");
             var18.append(var1.trackCount);
             var18.append(" ");
             var18.append(IosgramConfig.t("треков", "tracks"));
             var19 = var18.toString();
          } else {
             var19 = "";
          }

          var33.append(var19);
          var32.setText(var33.toString());
          var32.setTextColor(var4);
          IosFonts.textViewSetTypeface(var32, IosFonts.regular());
          IosFonts.textViewSetTextSize(var32, 1, 14.0F);
          var30.addView(var32, LayoutHelper.createLinear(-1, -2, 0.0F, 4.0F, 0.0F, 0.0F));
          var11.addView(var30, LayoutHelper.createLinear(0, -2, 1.0F));
          var8.addView(var11, LayoutHelper.createLinear(-1, -2, 0.0F, 0.0F, 0.0F, 14.0F));
          LinearLayout var20 = new LinearLayout(var7);
          var20.setOrientation(1);
          GradientDrawable var28 = new GradientDrawable();
          var28.setColor(var5);
          var28.setCornerRadius(AndroidUtilities.dp(14.0F));
          var20.setBackground(var28);
          var8.addView(var20, LayoutHelper.createLinear(-1, -2));
          BottomSheet var25 = var10.setCustomView(var9).create();
          if (!var1.telegramTracks.isEmpty()) {
             TextView var21 = new TextView(var7);
             var21.setText(IosgramConfig.t("▶ Слушать весь альбом", "▶ Play Full Album"));
             var21.setGravity(17);
             var21.setTextColor(-1);
             IosFonts.textViewSetTypeface(var21, IosFonts.semibold());
             IosFonts.textViewSetTextSize(var21, 1, 15.0F);
             GradientDrawable var27 = new GradientDrawable();
             var27.setColor(IosColors.accent());
             var27.setCornerRadius(AndroidUtilities.dp(24.0F));
             var21.setBackground(var27);
             var21.setPadding(AndroidUtilities.dp(16.0F), AndroidUtilities.dp(11.0F), AndroidUtilities.dp(16.0F), AndroidUtilities.dp(11.0F));
             var21.setOnClickListener(((android.view.View.OnClickListener) (p0) -> IosgramMusicBots.lambda_showRemoteAlbumSheet_29(var1, var25, p0)));
             var8.addView(var21, 1, LayoutHelper.createLinear(-1, -2, 0.0F, 0.0F, 0.0F, 12.0F));
             var5 = 0;

             while (var5 < var1.telegramTracks.size()) {
                IosgramMusicLibrary.Track var22 = var1.telegramTracks.get(var5);
                StringBuilder var24 = new StringBuilder();
                var24.append(++var5);
                var24.append(". ");
                var24.append(var22.title);
                addSheetTrackRow(
                   var7, var20, var24.toString(), var22.artistOrUnknown(), var3, var4, ((android.view.View.OnClickListener) (p0) -> IosgramMusicBots.lambda_showRemoteAlbumSheet_30(var22, var1, var6, var25, p0))
                );
             }
          } else if (var1.nativeAlbum != null) {
             TextView var31 = new TextView(var7);
             var31.setText(IosgramConfig.t("Загрузка списка песен альбома…", "Loading album tracklist…"));
             var31.setTextColor(var4);
             var31.setPadding(AndroidUtilities.dp(16.0F), AndroidUtilities.dp(16.0F), AndroidUtilities.dp(16.0F), AndroidUtilities.dp(16.0F));
             var20.addView(var31);
             org.telegram.ui.iosgram.music.IosgramMusicProviders.fetchAlbumAsync(var1.nativeAlbum, fullAlbum -> {
                var20.removeAllViews();
                var1.telegramTracks.clear();
                if (fullAlbum != null && !fullAlbum.tracks.isEmpty()) {
                   for (org.telegram.ui.iosgram.music.IosgramMusicTrack mtr : fullAlbum.tracks) {
                      final IosgramMusicLibrary.Track dto = IosgramMusicLibrary.buildNativeTrackDto(var6, mtr);
                      if (dto != null) var1.telegramTracks.add(dto);
                   }
                   TextView playAllBtn = new TextView(var7);
                   playAllBtn.setText(IosgramConfig.t("▶ Слушать весь альбом", "▶ Play Full Album"));
                   playAllBtn.setGravity(17);
                   playAllBtn.setTextColor(-1);
                   IosFonts.textViewSetTypeface(playAllBtn, IosFonts.semibold());
                   IosFonts.textViewSetTextSize(playAllBtn, 1, 15.0F);
                   GradientDrawable btnBg = new GradientDrawable();
                   btnBg.setColor(IosColors.accent());
                   btnBg.setCornerRadius(AndroidUtilities.dp(24.0F));
                   playAllBtn.setBackground(btnBg);
                   playAllBtn.setPadding(AndroidUtilities.dp(16.0F), AndroidUtilities.dp(11.0F), AndroidUtilities.dp(16.0F), AndroidUtilities.dp(11.0F));
                   playAllBtn.setOnClickListener(p0 -> IosgramMusicBots.lambda_showRemoteAlbumSheet_29(var1, var25, p0));
                   var8.addView(playAllBtn, 1, LayoutHelper.createLinear(-1, -2, 0.0F, 0.0F, 0.0F, 12.0F));
                   for (int idx = 0; idx < var1.telegramTracks.size(); idx++) {
                      final IosgramMusicLibrary.Track tr = var1.telegramTracks.get(idx);
                      addSheetTrackRow(var7, var20, (idx + 1) + ". " + tr.title, tr.artistOrUnknown(), fv3, fv4,
                         p0 -> IosgramMusicBots.lambda_showRemoteAlbumSheet_30(tr, var1, var6, var25, p0));
                   }
                } else {
                   var31.setText(IosgramConfig.t("Список треков недоступен", "Tracklist unavailable"));
                   var20.addView(var31);
                }
             });
          } else if (var1.collectionId > 0L) {
             TextView var31 = new TextView(var7);
             var31.setText(IosgramConfig.t("Загрузка списка песен альбома…", "Loading album tracklist…"));
             var31.setTextColor(var4);
             var31.setPadding(AndroidUtilities.dp(16.0F), AndroidUtilities.dp(16.0F), AndroidUtilities.dp(16.0F), AndroidUtilities.dp(16.0F));
             var20.addView(var31);
             TextView var29 = new TextView(var7);
             var29.setText(IosgramConfig.t("Найти весь альбом в источниках", "Find Full Album in Sources"));
             var29.setGravity(17);
             var29.setTextColor(-1);
             IosFonts.textViewSetTypeface(var29, IosFonts.semibold());
             IosFonts.textViewSetTextSize(var29, 1, 15.0F);
             GradientDrawable var26 = new GradientDrawable();
             var26.setColor(IosColors.accent());
             var26.setCornerRadius(AndroidUtilities.dp(12.0F));
             var29.setBackground(var26);
             var29.setPadding(AndroidUtilities.dp(16.0F), AndroidUtilities.dp(11.0F), AndroidUtilities.dp(16.0F), AndroidUtilities.dp(11.0F));
             var29.setOnClickListener(((android.view.View.OnClickListener) (p0) -> IosgramMusicBots.lambda_showRemoteAlbumSheet_31(var25, var2, var1, p0)));
             var8.addView(var29, 1, LayoutHelper.createLinear(-1, -2, 0.0F, 0.0F, 0.0F, 12.0F));
             Utilities.globalQueue.postRunnable(((Runnable) () -> IosgramMusicBots.lambda_showRemoteAlbumSheet_34(var1, var20, var31, var6, var7, fv3, fv4, var25, var2)));
          }

          var25.show();
       }
    }


    static void lambda_showRemoteAlbumSheet_29(AlbumHit albumHit, BottomSheet bottomSheet, View view) {
        ArrayList<MessageObject> arrayListMessages = IosgramMusicLibrary.messages(albumHit.telegramTracks);
        if (!arrayListMessages.isEmpty()) {
            MediaController.getInstance().iosgramSetPlaylist(arrayListMessages, arrayListMessages.get(0));
        }
        bottomSheet.dismiss();
    }

    static void lambda_showRemoteAlbumSheet_30(IosgramMusicLibrary.Track track, AlbumHit albumHit, int i, BottomSheet bottomSheet, View view) {
        MessageObject messageObjectMo = track.mo();
        if (messageObjectMo == null) {
            return;
        }
        MediaController.getInstance().iosgramSetPlaylist(IosgramMusicLibrary.messages(albumHit.telegramTracks), messageObjectMo);
        IosgramMusicLibrary.get(i).addMessageObject(messageObjectMo);
        bottomSheet.dismiss();
    }

    static void lambda_showRemoteAlbumSheet_31(BottomSheet bottomSheet, Utilities.Callback callback, AlbumHit albumHit, View view) {
        bottomSheet.dismiss();
        if (callback != null) {
            callback.run(albumHit.artist + " " + albumHit.title);
        }
    }

    static void lambda_showRemoteAlbumSheet_34(AlbumHit albumHit, final LinearLayout linearLayout, final TextView textView, final int i, final Context context, final int i2, final int i3, final BottomSheet bottomSheet, final Utilities.Callback callback) {
        JSONArray jSONArrayOptJSONArray;
        final ArrayList arrayList = new ArrayList();
        try {
            String string = IosgramHttp.getString("https://itunes.apple.com/lookup?id=" + albumHit.collectionId + "&entity=song&country=" + (IosgramConfig.isRussian() ? IosgramVoiceSpeech.LANG_RU : "us"), 8000, 524288);
            if (!TextUtils.isEmpty(string) && (jSONArrayOptJSONArray = new JSONObject(string).optJSONArray("results")) != null) {
                for (int i4 = 0; i4 < jSONArrayOptJSONArray.length(); i4++) {
                    JSONObject jSONObjectOptJSONObject = jSONArrayOptJSONArray.optJSONObject(i4);
                    if (jSONObjectOptJSONObject != null && "track".equals(jSONObjectOptJSONObject.optString("wrapperType"))) {
                        String strOptString = jSONObjectOptJSONObject.optString("trackName", "");
                        String strOptString2 = jSONObjectOptJSONObject.optString("artistName", albumHit.artist);
                        int iOptInt = jSONObjectOptJSONObject.optInt("trackNumber", arrayList.size() + 1);
                        if (TextUtils.isEmpty(strOptString)) {
                            continue;
                        } else {
                            arrayList.add(new String[]{iOptInt + ". " + strOptString, strOptString2, strOptString});
                        }
                    }
                }
            }
        } catch (Throwable unused) {
        }
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda30
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicBots.lambda_showRemoteAlbumSheet_33(linearLayout, arrayList, textView, i, context, i2, i3, bottomSheet, callback);
            }
        });
    }

    static void lambda_showRemoteAlbumSheet_33(LinearLayout linearLayout, ArrayList arrayList, TextView textView, int i, Context context, int i2, int i3, final BottomSheet bottomSheet, final Utilities.Callback callback) {
        IosgramMusicLibrary.Track next;
        linearLayout.removeAllViews();
        if (arrayList.isEmpty()) {
            textView.setText(IosgramConfig.t("Список треков недоступен офлайн — нажмите кнопку выше для поиска.", "Tracklist offline — tap above to search."));
            linearLayout.addView(textView);
            return;
        }
        IosgramMusicLibrary iosgramMusicLibrary = IosgramMusicLibrary.get(i);
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            String[] strArr = (String[]) it.next();
            final String str = strArr[2];
            final String str2 = strArr[1];
            Iterator<IosgramMusicLibrary.Track> it2 = iosgramMusicLibrary.songs().iterator();
            while (true) {
                if (!it2.hasNext()) {
                    next = null;
                    break;
                }
                next = it2.next();
                if (next.title != null && next.title.equalsIgnoreCase(str) && next.artistOrUnknown().toLowerCase(Locale.ROOT).contains(str2.toLowerCase(Locale.ROOT))) {
                    break;
                }
            }
            final IosgramMusicLibrary.Track track = next;
            String strT = track != null ? IosgramConfig.t("В медиатеке", "In Library") : str2;
            addSheetTrackRow(context, linearLayout, strArr[0], strT, i2, track != null ? IosColors.accent() : i3, new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda11
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    IosgramMusicBots.lambda_showRemoteAlbumSheet_32(bottomSheet, track, callback, str2, str, view);
                }
            });
        }
    }

    static void lambda_showRemoteAlbumSheet_32(BottomSheet bottomSheet, IosgramMusicLibrary.Track track, Utilities.Callback callback, String str, String str2, View view) {
        bottomSheet.dismiss();
        if (track != null && track.mo() != null) {
            MessageObject messageObjectMo = track.mo();
            ArrayList arrayList = new ArrayList();
            arrayList.add(messageObjectMo);
            MediaController.getInstance().iosgramSetPlaylist(arrayList, messageObjectMo);
            return;
        }
        if (callback != null) {
            callback.run(str + " " + str2);
        }
    }

    private static void addSheetTrackRow(Context context, LinearLayout linearLayout, String str, String str2, int i, int i2, View.OnClickListener onClickListener) {
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(1);
        linearLayout2.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(11.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(11.0f));
        linearLayout2.setBackground(Theme.getSelectorDrawable(false));
        linearLayout2.setOnClickListener(onClickListener);
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextColor(i);
        IosFonts.textViewSetTypeface(textView, IosFonts.regular());
        IosFonts.textViewSetTextSize(textView, 1, 15.0f);
        textView.setSingleLine(true);
        textView.setEllipsize(TextUtils.TruncateAt.END);
        linearLayout2.addView(textView);
        TextView textView2 = new TextView(context);
        textView2.setText(str2);
        textView2.setTextColor(i2);
        IosFonts.textViewSetTypeface(textView2, IosFonts.regular());
        IosFonts.textViewSetTextSize(textView2, 1, 12.5f);
        textView2.setSingleLine(true);
        textView2.setEllipsize(TextUtils.TruncateAt.END);
        linearLayout2.addView(textView2, LayoutHelper.createLinear(-1, -2, GlassRim.LIGHT_TOP, 2.0f, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP));
        linearLayout.addView(linearLayout2, LayoutHelper.createLinear(-1, -2));
    }

    public static void showSourcesSheet(BaseFragment baseFragment, Runnable runnable) {
        if (baseFragment == null) {
            return;
        }
        baseFragment.presentFragment(new IosgramMusicSourcesActivity(runnable));
    }

    private static void showSourcesSheetLegacyUnused(BaseFragment baseFragment, final Runnable runnable) {
        final int i;
        int i2;
        int i3;
        if (baseFragment == null || baseFragment.getParentActivity() == null) {
            return;
        }
        final Activity parentActivity = baseFragment.getParentActivity();
        if (Theme.isCurrentThemeDark()) {
            i3 = -14935010;
            i = -7434605;
            i2 = -1;
        } else {
            i = -9605774;
            i2 = -16777216;
            i3 = -1;
        }
        BottomSheet.Builder builder = new BottomSheet.Builder(parentActivity);
        ScrollView scrollView = new ScrollView(parentActivity);
        LinearLayout linearLayout = new LinearLayout(parentActivity);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(24.0f));
        scrollView.addView(linearLayout);
        TextView textView = new TextView(parentActivity);
        textView.setText(IosgramConfig.t("Источники поиска музыки (@боты)", "Music Search Sources (@bots)"));
        textView.setTextColor(i2);
        IosFonts.textViewSetTypeface(textView, IosFonts.semibold());
        IosFonts.textViewSetTextSize(textView, 1, 19.0f);
        linearLayout.addView(textView);
        TextView textView2 = new TextView(parentActivity);
        textView2.setText(IosgramConfig.t("Добавьте @username ботов-парсеров музыки или музыкальных каналов. При поиске в «Моей музыке» iOSgram параллельно ищет песни и альбомы через inline-ботов, историю ботов, каналы и каталог альбомов.", "Add @username of music parser bots or music channels. Searching in My Music queries inline bots, bot history, channels, and albums in parallel."));
        textView2.setTextColor(i);
        IosFonts.textViewSetTypeface(textView2, IosFonts.regular());
        IosFonts.textViewSetTextSize(textView2, 1, 13.5f);
        linearLayout.addView(textView2, LayoutHelper.createLinear(-1, -2, GlassRim.LIGHT_TOP, 6.0f, GlassRim.LIGHT_TOP, 14.0f));
        FrameLayout frameLayout = new FrameLayout(parentActivity);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i3);
        gradientDrawable.setCornerRadius(AndroidUtilities.dp(14.0f));
        frameLayout.setBackground(gradientDrawable);
        frameLayout.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f));
        TextView textView3 = new TextView(parentActivity);
        textView3.setText(IosgramConfig.t("Искать альбомы наряду с песнями", "Search Albums Alongside Songs"));
        textView3.setTextColor(i2);
        IosFonts.textViewSetTypeface(textView3, IosFonts.regular());
        IosFonts.textViewSetTextSize(textView3, 1, 15.5f);
        frameLayout.addView(textView3, LayoutHelper.createFrame(-1, -2.0f, 8388627, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, 56.0f, GlassRim.LIGHT_TOP));
        final Switch view = new Switch(parentActivity);
        view.setChecked(catalogAlbumSearchEnabled(), false);
        frameLayout.addView(view, LayoutHelper.createFrame(51, 31, 8388629));
        frameLayout.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda17
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                IosgramMusicBots.lambda_showSourcesSheetLegacyUnused_35(view, runnable, view2);
            }
        });
        linearLayout.addView(frameLayout, LayoutHelper.createLinear(-1, -2, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, 14.0f));
        TextView textView4 = new TextView(parentActivity);
        textView4.setText(IosgramConfig.t("+ Добавить бота или канал (@username)", "+ Add Music Bot or Channel (@username)"));
        textView4.setGravity(17);
        textView4.setTextColor(-1);
        IosFonts.textViewSetTypeface(textView4, IosFonts.semibold());
        IosFonts.textViewSetTextSize(textView4, 1, 15.0f);
        GradientDrawable gradientDrawable2 = new GradientDrawable();
        gradientDrawable2.setColor(IosColors.accent());
        gradientDrawable2.setCornerRadius(AndroidUtilities.dp(24.0f));
        textView4.setBackground(gradientDrawable2);
        textView4.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f));
        linearLayout.addView(textView4, LayoutHelper.createLinear(-1, -2, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, 14.0f));
        final LinearLayout linearLayout2 = new LinearLayout(parentActivity);
        linearLayout2.setOrientation(1);
        GradientDrawable gradientDrawable3 = new GradientDrawable();
        gradientDrawable3.setColor(i3);
        gradientDrawable3.setCornerRadius(AndroidUtilities.dp(14.0f));
        linearLayout2.setBackground(gradientDrawable3);
        linearLayout.addView(linearLayout2, LayoutHelper.createLinear(-1, -2));
        final Runnable[] runnableArr = new Runnable[1];
        final int i4 = i2;
        runnableArr[0] = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda18
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMusicBots.lambda_showSourcesSheetLegacyUnused_38(linearLayout2, parentActivity, i, i4, runnable, runnableArr);
            }
        };
        runnableArr[0].run();
        textView4.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda19
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                IosgramMusicBots.lambda_showSourcesSheetLegacyUnused_40(parentActivity, i4, i, runnableArr, runnable, view2);
            }
        });
        builder.setCustomView(scrollView).show();
    }

    static void lambda_showSourcesSheetLegacyUnused_35(Switch r1, Runnable runnable, View view) {
        boolean z = !catalogAlbumSearchEnabled();
        setCatalogAlbumSearchEnabled(z);
        r1.setChecked(z, true);
        if (runnable != null) {
            runnable.run();
        }
    }

    static void lambda_showSourcesSheetLegacyUnused_38(LinearLayout linearLayout, Context context, int i, int i2, final Runnable runnable, final Runnable[] runnableArr) {
        linearLayout.removeAllViews();
        final ArrayList<Source> sources = getSources();
        if (sources.isEmpty()) {
            TextView textView = new TextView(context);
            textView.setText(IosgramConfig.t("Свои боты пока не добавлены. Нажмите кнопку выше и укажите любого бота-парсера (например, @vkmusic_bot, @ymusicbot, @spotdlbot и т.д.).", "No custom bots added yet. Tap above to add any music parser bot (e.g. @vkmusic_bot, @ymusicbot, @spotdlbot)."));
            textView.setTextColor(i);
            IosFonts.textViewSetTextSize(textView, 1, 13.5f);
            textView.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f));
            linearLayout.addView(textView);
            return;
        }
        for (int i3 = 0; i3 < sources.size(); i3++) {
            final Source source = sources.get(i3);
            final int sourceIndex = i3;
            LinearLayout linearLayout2 = new LinearLayout(context);
            linearLayout2.setOrientation(0);
            linearLayout2.setGravity(16);
            linearLayout2.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(11.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(11.0f));
            TextView textView2 = new TextView(context);
            textView2.setText("@" + source.username);
            textView2.setTextColor(i2);
            IosFonts.textViewSetTypeface(textView2, IosFonts.semibold());
            IosFonts.textViewSetTextSize(textView2, 1, 15.5f);
            linearLayout2.addView(textView2, LayoutHelper.createLinear(0, -2, 1.0f));
            final Switch view = new Switch(context);
            view.setChecked(source.enabled, false);
            view.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda22
                @Override // android.view.View.OnClickListener
                public final void onClick(View view2) {
                    IosgramMusicBots.lambda_showSourcesSheetLegacyUnused_36(source, sources, view, runnable, view2);
                }
            });
            linearLayout2.addView(view, LayoutHelper.createLinear(51, 31, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, 10.0f, GlassRim.LIGHT_TOP));
            TextView textView3 = new TextView(context);
            textView3.setText("✕");
            textView3.setTextColor(-50384);
            IosFonts.textViewSetTypeface(textView3, IosFonts.typefaceDefaultBold());
            IosFonts.textViewSetTextSize(textView3, 1, 16.0f);
            textView3.setPadding(AndroidUtilities.dp(8.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(4.0f));
            textView3.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda33
                @Override // android.view.View.OnClickListener
                public final void onClick(View view2) {
                    IosgramMusicBots.lambda_showSourcesSheetLegacyUnused_37(sources, sourceIndex, runnableArr, runnable, view2);
                }
            });
            linearLayout2.addView(textView3);
            linearLayout.addView(linearLayout2);
        }
    }

    static void lambda_showSourcesSheetLegacyUnused_36(Source source, ArrayList arrayList, Switch r3, Runnable runnable, View view) {
        source.enabled = !source.enabled;
        saveSources(arrayList);
        r3.setChecked(source.enabled, true);
        if (runnable != null) {
            runnable.run();
        }
    }

    static void lambda_showSourcesSheetLegacyUnused_37(ArrayList arrayList, int i, Runnable[] runnableArr, Runnable runnable, View view) {
        arrayList.remove(i);
        saveSources(arrayList);
        runnableArr[0].run();
        if (runnable != null) {
            runnable.run();
        }
    }

    static void lambda_showSourcesSheetLegacyUnused_40(Context context, int i, int i2, final Runnable[] runnableArr, final Runnable runnable, View view) {
        final EditTextBoldCursor editTextBoldCursor = new EditTextBoldCursor(context);
        editTextBoldCursor.setHint("@vkmusic_bot");
        editTextBoldCursor.setSingleLine(true);
        editTextBoldCursor.setInputType(524289);
        editTextBoldCursor.setTextColor(i);
        editTextBoldCursor.setHintTextColor(i2);
        IosFonts.textViewSetTextSize(editTextBoldCursor, 1, 16.0f);
        FrameLayout frameLayout = new FrameLayout(context);
        frameLayout.setPadding(AndroidUtilities.dp(24.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(24.0f), AndroidUtilities.dp(4.0f));
        frameLayout.addView((View) editTextBoldCursor, (ViewGroup.LayoutParams) LayoutHelper.createFrame(-1, -2.0f));
        new AlertDialog.Builder(context).setTitle(IosgramConfig.t("Добавить источник музыки", "Add Music Source")).setMessage(IosgramConfig.t("Укажите @username или ссылку t.me/... бота-парсера музыки или музыкального канала:", "Enter @username or t.me/... link of a music parser bot or channel:")).setView(frameLayout).setPositiveButton(IosgramConfig.t("Добавить", "Add"), new AlertDialog.OnButtonClickListener() { // from class: org.telegram.ui.iosgram.IosgramMusicBots$$ExternalSyntheticLambda31
            public final void onClick(AlertDialog alertDialog, int i3) {
                IosgramMusicBots.lambda_showSourcesSheetLegacyUnused_39(editTextBoldCursor, runnableArr, runnable, alertDialog, i3);
            }
        }).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), (AlertDialog.OnButtonClickListener) null).show();
    }

    static void lambda_showSourcesSheetLegacyUnused_39(EditTextBoldCursor editTextBoldCursor, Runnable[] runnableArr, Runnable runnable, AlertDialog alertDialog, int i) {
        if (addSource(editTextBoldCursor.getText().toString())) {
            runnableArr[0].run();
            if (runnable != null) {
                runnable.run();
            }
        }
    }
}
