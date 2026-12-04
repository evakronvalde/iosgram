package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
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
import org.telegram.messenger.R$raw;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC$TL_error;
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
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramMusicBots {
    private static final String KEY_CATALOG_ALBUMS = "catalog_album_search_v1";
    private static final String KEY_SOURCES = "custom_search_sources_v1";
    private static final LinkedHashMap<String, Long> RECENT_SILENT_BOT_QUERIES = null;

    public static final class AlbumHit {
        public String artist;
        public String artworkUrl;
        public long collectionId;
        public String id;
        public String sourceLabel;
        public final ArrayList<IosgramMusicLibrary.Track> telegramTracks;
        public String title;
        public int trackCount;

        public AlbumHit() {
            this.telegramTracks = new ArrayList();
        }
    }

    private static final class ParsedLabel {
        String artist;
        double durationSec;
        String title;

        /* synthetic */ ParsedLabel(IosgramMusicBotsIA r1) {
            this();
        }

        private ParsedLabel() {
        }
    }

    public static final class SearchBundle {
        public final ArrayList<AlbumHit> albums;
        public final ArrayList<IosgramMusicLibrary.Track> botTracks;
        public final ArrayList<Source> chatBots;

        public SearchBundle() {
            this.botTracks = new ArrayList();
            this.albums = new ArrayList();
            this.chatBots = new ArrayList();
        }
    }

    public static final class Source {
        public boolean enabled;
        public String label;
        public String username;

        public Source() {
            this.enabled = true;
        }
    }

    static /* synthetic */ void lambda$pollCallbackAudioResult$21(TLObject r0, TLRPC$TL_error r1) {
    }

    private IosgramMusicBots() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_music", 0);
    }

    public static boolean catalogAlbumSearchEnabled() {
        return prefs().getBoolean("catalog_album_search_v1", true);
    }

    public static void setCatalogAlbumSearchEnabled(boolean r2) {
        prefs().edit().putBoolean("catalog_album_search_v1", r2).apply();
    }

    public static synchronized ArrayList<Source> getSources() {
        monitor-enter(IosgramMusicBots.class);
        ArrayList<Source> r1 = new ArrayList();     // Catch: Throwable -> L22
        JSONArray r3 = new JSONArray(prefs().getString("custom_search_sources_v1", "[]"));     // Catch: Throwable -> L16
        HashSet r2 = new HashSet();     // Catch: Throwable -> L16
        int r4 = 0;
    L7:
        if (r4 >= r3.length()) goto L18;
        JSONObject r5 = r3.optJSONObject(r4);     // Catch: Throwable -> L16
        if (r5 == null) goto L15;
        String r6 = cleanUsername(r5.optString("u", ""));     // Catch: Throwable -> L16
        if (TextUtils.isEmpty(r6) == true) goto L15;
        if (r2.add(r6.toLowerCase(Locale.ROOT)) == false) goto L15;
        Source r7 = new Source();     // Catch: Throwable -> L16
        r7.username = r6;     // Catch: Throwable -> L16
        r7.label = r5.optString("l", "@" + r6);     // Catch: Throwable -> L16
        r7.enabled = r5.optBoolean("e", true);     // Catch: Throwable -> L16
        r1.add(r7);     // Catch: Throwable -> L16
    L15:
        r4 = r4 + 1;
    L18:
        monitor-exit(IosgramMusicBots.class);
        return r1;
    L16:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L22
    L22:
        th = move-exception;
        throw th;
    }

    public static synchronized void saveSources(ArrayList<Source> r9) {
        monitor-enter(IosgramMusicBots.class);
        JSONArray r1 = new JSONArray();     // Catch: Throwable -> L20
        HashSet r2 = new HashSet();     // Catch: Throwable -> L20
        if (r9 == null) goto L18;
        Iterator<Source> r10 = r9.iterator();     // Catch: Throwable -> L20
    L8:
        if (r10.hasNext() == false) goto L18;
        Source r3 = r10.next();     // Catch: Throwable -> L20
        String r4 = cleanUsername(r3.username);     // Catch: Throwable -> L20
        if (TextUtils.isEmpty(r4) == true) goto L8;
        if (r2.add(r4.toLowerCase(Locale.ROOT)) == false) goto L8;
        JSONObject r5 = new JSONObject();     // Catch: Throwable -> L20
        r5.put("u", r4);     // Catch: Throwable -> L20
        if (TextUtils.isEmpty(r3.label) == false) goto L16;
        String r6 = "@" + r4;     // Catch: Throwable -> L20
    L17:
        r5.put("l", r6);     // Catch: Throwable -> L20
        r5.put("e", r3.enabled);     // Catch: Throwable -> L20
        r1.put(r5);     // Catch: Throwable -> L20
        goto L8
    L16:
        r6 = r3.label;     // Catch: Throwable -> L20
    L18:
        prefs().edit().putString("custom_search_sources_v1", r1.toString()).apply();     // Catch: Throwable -> L20
    L22:
        monitor-exit(IosgramMusicBots.class);
        return;
    L20:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L26
    L26:
        th = move-exception;
        throw th;
    }

    public static synchronized boolean addSource(String r6) {
        monitor-enter(IosgramMusicBots.class);
        String r7 = cleanUsername(r6);     // Catch: Throwable -> L22
        if (TextUtils.isEmpty(r7) == false) goto L9;
        monitor-exit(IosgramMusicBots.class);
        return false;
    L9:
        ArrayList<Source> r1 = getSources();     // Catch: Throwable -> L22
        Iterator<Source> r2 = r1.iterator();     // Catch: Throwable -> L22
    L11:
        if (r2.hasNext() == false) goto L17;
        Source r3 = r2.next();     // Catch: Throwable -> L22
        if (r3.username.equalsIgnoreCase(r7) == false) goto L11;
        r3.enabled = true;     // Catch: Throwable -> L22
        saveSources(r1);     // Catch: Throwable -> L22
        monitor-exit(IosgramMusicBots.class);
        return true;
    L17:
        Source r4 = new Source();     // Catch: Throwable -> L22
        r4.username = r7;     // Catch: Throwable -> L22
        r4.label = "@" + r7;     // Catch: Throwable -> L22
        r4.enabled = true;     // Catch: Throwable -> L22
        r1.add(r4);     // Catch: Throwable -> L22
        saveSources(r1);     // Catch: Throwable -> L22
        monitor-exit(IosgramMusicBots.class);
        return true;
    L22:
        th = move-exception;
        throw th;
    }

    public static String summary() {
        Iterator<Source> r0 = getSources().iterator();
        int r1 = 0;
    L4:
        if (r0.hasNext() == false) goto L8;
        if (r0.next().enabled == false) goto L4;
        r1 = r1 + 1;
        goto L4
    L8:
        if (r1 != 0) goto L12;
        return IosgramConfig.t("Стандартный поиск", "Default Search");
    L12:
        return r1 + " " + IosgramConfig.t("источн.", "sources");
    }

    public static String cleanUsername(String r4) {
        if (r4 != null) goto L5;
        return "";
    L5:
        String r5 = r4.trim();
        int r1 = r5.lastIndexOf(47);
        if (r1 < 0) goto L11;
        int r2 = r1 + 1;
        if (r2 >= r5.length()) goto L11;
        r5 = r5.substring(r2);
    L11:
        if (r5.startsWith("@") == false) goto L13;
        r5 = r5.substring(1);
    L13:
        int r3 = r5.indexOf(63);
        if (r3 < 0) goto L16;
        r5 = r5.substring(0, r3);
    L16:
        String r6 = r5.replaceAll("[^A-Za-z0-9_]", "");
        if (r6.length() < 3) goto L19;
        return r6;
    L19:
        return "";
    }

    public static void search(int r11, final String r12, final ArrayList<IosgramMusicLibrary.Track> r13, final Utilities.Callback<SearchBundle> r14) {
        final SearchBundle r3 = new SearchBundle();
        if (TextUtils.isEmpty(r12) == false) goto L6;
        r14.run(r3);
        return;
    L6:
        ArrayList r8 = new ArrayList();
        Iterator<Source> r0 = getSources().iterator();
    L8:
        if (r0.hasNext() == false) goto L14;
        Source r1 = r0.next();
        if (r1.enabled == false) goto L8;
        if (TextUtils.isEmpty(r1.username) == true) goto L8;
        r8.add(r1);
        goto L8
    L14:
        boolean r9 = catalogAlbumSearchEnabled();
        int r2 = r8.size() + (r9 ? 1 : 0);
        if (r2 != 0) goto L18;
        buildTelegramAlbumHits(r12, r13, r3.botTracks, r3.albums);
        r14.run(r3);
        return;
    L18:
        final int[] r4 = {r2};
        final boolean[] r5 = {false};
        HashSet r10 = new HashSet();
        final ArrayList r6 = new ArrayList();
        final Runnable r7 = new IosgramMusicBots$$ExternalSyntheticLambda13(r5, r4, r12, r13, r3, r6, r14);
        final SearchBundle r15 = r3;
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda14(r5, r12, r13, r15, r6, r14), 12000);
        Iterator r16 = r8.iterator();
    L20:
        if (r16.hasNext() == false) goto L22;
        SearchBundle r17 = r15;
        searchSingleSource(r11, (Source) r16.next(), r12, r17, r10, r7);
        r15 = r17;
        goto L20
    L22:
        if (r9 == false) goto L33;
        Utilities.globalQueue.postRunnable(new IosgramMusicBots$$ExternalSyntheticLambda15(r12, r6, r7));
        return;
    }

    static /* synthetic */ void lambda$search$0(boolean[] r3, int[] r4, String r5, ArrayList r6, SearchBundle r7, ArrayList r8, Utilities.Callback r9) {
        if (r3[0] == true) goto L24;
        int r1 = r4[0] - 1;
        r4[0] = r1;
        if (r1 > 0) goto L25;
        r3[0] = true;
        buildTelegramAlbumHits(r5, r6, r7.botTracks, r7.albums);
        HashSet r10 = new HashSet();
        Iterator<AlbumHit> r11 = r7.albums.iterator();
    L8:
        if (r11.hasNext() == false) goto L10;
        AlbumHit r12 = r11.next();
        r10.add((r12.title + "|" + r12.artist).toLowerCase(Locale.ROOT));
        goto L8
    L10:
        Iterator r13 = r8.iterator();
    L12:
        if (r13.hasNext() == false) goto L16;
        AlbumHit r14 = (AlbumHit) r13.next();
        if (r10.add((r14.title + "|" + r14.artist).toLowerCase(Locale.ROOT)) == false) goto L12;
        r7.albums.add(r14);
        goto L12
    L16:
        r9.run(r7);
        return;
    L25:
        return;
    }

    static /* synthetic */ void lambda$search$1(boolean[] r2, String r3, ArrayList r4, SearchBundle r5, ArrayList r6, Utilities.Callback r7) {
        if (r2[0] == false) goto L5;
        return;
    L5:
        r2[0] = true;
        buildTelegramAlbumHits(r3, r4, r5.botTracks, r5.albums);
        Iterator r8 = r6.iterator();
    L7:
        if (r8.hasNext() == false) goto L9;
        AlbumHit r9 = (AlbumHit) r8.next();
        r5.albums.add(r9);
        goto L7
    L9:
        r7.run(r5);
    }

    static /* synthetic */ void lambda$search$3(String r1, final ArrayList r2, final Runnable r3) {
        final ArrayList<AlbumHit> r4 = fetchCatalogAlbums(r1);
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda20(r2, r4, r3));
    }

    static /* synthetic */ void lambda$search$2(ArrayList r0, ArrayList r1, Runnable r2) {
        r0.addAll(r1);
        r2.run();
    }

    private static void searchSingleSource(final int r10, final Source r11, final String r12, final SearchBundle r13, final HashSet<Long> r14, final Runnable r15) {
        final MessagesController r7 = MessagesController.getInstance(r10);
        ConnectionsManager r8 = ConnectionsManager.getInstance(r10);
        TLObject r2 = r7.getUserOrChat(r11.username);
        if (r2 == null) goto L6;
        queryResolvedSource(r10, r11, r2, r12, r13, r14, r15);
        return;
    L6:
        TLRPC.TL_contacts_resolveUsername r9 = new TLRPC.TL_contacts_resolveUsername();
        r9.username = r11.username;
        r8.sendRequest(r9, new IosgramMusicBots$$ExternalSyntheticLambda37(r7, r10, r11, r12, r13, r14, r15));
    }

    static /* synthetic */ void lambda$searchSingleSource$5(final MessagesController r1, final int r2, final Source r3, final String r4, final SearchBundle r5, final HashSet r6, final Runnable r7, final TLObject r8, TLRPC$TL_error r9) {
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda0(r8, r1, r2, r3, r4, r5, r6, r7));
    }

    static /* synthetic */ void lambda$searchSingleSource$4(TLObject r2, MessagesController r3, int r4, Source r5, String r6, SearchBundle r7, HashSet r8, Runnable r9) {
        if ((r2 instanceof TLRPC.TL_contacts_resolvedPeer) == false) goto L14;
        TLRPC.TL_contacts_resolvedPeer r10 = (TLRPC.TL_contacts_resolvedPeer) r2;
        r3.putUsers(r10.users, false);
        r3.putChats(r10.chats, false);
        if (r10.users.isEmpty() == true) goto L8;
        TLObject r11 = (TLObject) r10.users.get(0);
    L11:
        if (r11 == null) goto L14;
        queryResolvedSource(r4, r5, r11, r6, r7, r8, r9);
        return;
    L8:
        if (r10.chats.isEmpty() == true) goto L10;
        r11 = (TLObject) r10.chats.get(0);
        goto L11
    L10:
        r11 = null;
    L14:
        r9.run();
    }

    static {
        final float r1 = 0.75f;
        final boolean r2 = true;
        final int r3 = 64;
        RECENT_SILENT_BOT_QUERIES = new AnonymousClass1(r3, r1, r2);
    }

    private static void queryResolvedSource(final int r13, final Source r14, TLObject r15, final String r16, final SearchBundle r17, final HashSet<Long> r18, final Runnable r19) {
        ConnectionsManager r0 = ConnectionsManager.getInstance(r13);
        final MessagesController r2 = MessagesController.getInstance(r13);
        if ((r15 instanceof TLRPC.User) == false) goto L15;
        final TLRPC.User r5 = (TLRPC.User) r15;
        final int r7 = r17.botTracks.size();
        if (r5.bot == false) goto L7;
        int r110 = 2;
    L8:
        final int[] r4 = {r110};
        final Runnable r12 = new IosgramMusicBots$$ExternalSyntheticLambda4(r4, r5, r17, r7, r16, r13, r14, r18, r19);
        if (r5.bot == false) goto L11;
        TLRPC.TL_messages_getInlineBotResults r111 = new TLRPC.TL_messages_getInlineBotResults();
        r111.bot = r2.getInputUser(r5);
        r111.peer = new TLRPC.TL_inputPeerSelf();
        String r9 = r16;
        r111.query = r9;
        r111.offset = "";
        r0.sendRequest(r111, new IosgramMusicBots$$ExternalSyntheticLambda5(r2, r14, r18, r5, r13, r17, r12));
    L12:
        searchPeerMusic(r13, r2.getInputPeer(r5.id), r14.username, r9, r17, r18, r12);
        return;
    L11:
        r9 = r16;
        goto L12
    L7:
        r110 = 1;
        goto L8
    L15:
        if ((r15 instanceof TLRPC.Chat) == false) goto L18;
        searchPeerMusic(r13, r2.getInputPeer(-((TLRPC.Chat) r15).id), r14.username, r16, r17, r18, r19);
        return;
    L18:
        r19.run();
    }

    static /* synthetic */ void lambda$queryResolvedSource$6(int[] r7, TLRPC.User r8, SearchBundle r9, int r10, String r11, int r12, Source r13, HashSet r14, Runnable r15) {
        int r1 = r7[0] - 1;
        r7[0] = r1;
        if (r1 <= 0) goto L6;
        return;
    L6:
        if (r8.bot == true) goto L8;
    L14:
        r15.run();
        return;
    L8:
        if (r9.botTracks.size() != r10) goto L14;
        if (r11 == null) goto L14;
        if (r11.trim().length() < 2) goto L14;
        queryChatBotSilently(r12, r13, r8, r11.trim(), r9, r14, r15);
    }

    static /* synthetic */ void lambda$queryResolvedSource$8(final MessagesController r1, final Source r2, final HashSet r3, final TLRPC.User r4, final int r5, final SearchBundle r6, final Runnable r7, final TLObject r8, TLRPC$TL_error r9) {
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda27(r8, r1, r2, r3, r4, r5, r6, r7));
    }

    static /* synthetic */ void lambda$queryResolvedSource$7(TLObject r8, MessagesController r9, Source r10, HashSet r11, TLRPC.User r12, int r13, SearchBundle r14, Runnable r15) {
        if ((r8 instanceof TLRPC.messages_BotResults) == false) goto L32;
        TLRPC.messages_BotResults r16 = (TLRPC.messages_BotResults) r8;
        r9.putUsers(r16.users, false);
        int r0 = (-900000) - Math.abs(r10.username.hashCode() % 50000);
        Iterator r17 = r16.results.iterator();
    L6:
        if (r17.hasNext() == false) goto L32;
        TLRPC.BotInlineResult r18 = (TLRPC.BotInlineResult) r17.next();
        TLRPC.Document r2 = extractInlineAudioDocument(r18, r18.title, r18.description);
        if (r2 == null) goto L6;
        if (r11.add(Long.valueOf(r2.id)) == false) goto L6;
        TLRPC.TL_message r3 = new TLRPC.TL_message();
        int r4 = r0 - 1;
        r3.id = r0;
        r3.dialog_id = r12.id;
        r3.peer_id = new TLRPC.TL_peerUser();
        r3.peer_id.user_id = r12.id;
        r3.date = ConnectionsManager.getInstance(r13).getCurrentTime();
        if (r18.title == null) goto L14;
        String r1 = r18.title;
    L15:
        r3.message = r1;
        r3.media = new TLRPC.TL_messageMediaDocument();
        r3.media.flags |= 1;
        r3.media.document = r2;
        MessageObject r5 = new MessageObject(r13, r3, false, false);     // Catch: Throwable -> L34
        IosgramMusicLibrary.Track r6 = new IosgramMusicLibrary.Track();     // Catch: Throwable -> L34
        r6.docId = r2.id;     // Catch: Throwable -> L34
        r6.setTransientMo(r5);     // Catch: Throwable -> L34
        if (TextUtils.isEmpty(r5.getMusicTitle()) == true) goto L20;
        String r7 = r5.getMusicTitle();     // Catch: Throwable -> L34
    L23:
        r6.title = r7;     // Catch: Throwable -> L34
        if (TextUtils.isEmpty(r5.getMusicAuthor(false)) == true) goto L27;
        String r19 = r5.getMusicAuthor(false);     // Catch: Throwable -> L34
    L30:
        r6.artist = r19;     // Catch: Throwable -> L34
        r6.botUsername = r10.username;     // Catch: Throwable -> L34
        r6.date = r3.date;     // Catch: Throwable -> L34
        r14.botTracks.add(r6);     // Catch: Throwable -> L34
        goto L31
    L27:
        if (r18.description == null) goto L29;
        r19 = r18.description;     // Catch: Throwable -> L34
        goto L30
    L29:
        r19 = "@" + r10.username;     // Catch: Throwable -> L34
        goto L30
    L20:
        if (r18.title == null) goto L22;
        r7 = r18.title;     // Catch: Throwable -> L34
        goto L23
    L22:
        r7 = "Track";
    L31:
        r0 = r4;
        goto L6
    L14:
        r1 = "";
    L32:
        r15.run();
    }

    private static boolean isPlayableAudioDoc(TLRPC.Document r4) {
        if (r4 != null) goto L6;
        return false;
    L6:
        if (MessageObject.isMusicDocument(r4) == false) goto L9;
        return true;
    L9:
        if (r4.mime_type == null) goto L15;
        String r1 = r4.mime_type.toLowerCase(Locale.ROOT);
        if (r1.startsWith("audio/") == false) goto L15;
        if ("audio/ogg".equals(r1) == true) goto L15;
        return true;
    L15:
        String r5 = FileLoader.getDocumentFileName(r4);
        if (TextUtils.isEmpty(r5) == true) goto L30;
        String r6 = r5.toLowerCase(Locale.ROOT);
        if (r6.endsWith(".flac") == false) goto L20;
    L29:
        return true;
    L20:
        if (r6.endsWith(".mp3") == true) goto L29;
        if (r6.endsWith(".m4a") == true) goto L29;
        if (r6.endsWith(".wav") == true) goto L29;
        if (r6.endsWith(".alac") == true) goto L29;
        if (r6.endsWith(".aac") == true) goto L29;
    L30:
        return false;
    }

    private static void ensureMusicAttribute(TLRPC.Document r4, String r5, String r6, double r7) {
        if (r4 == null) goto L10;
        int r1 = 0;
    L5:
        if (r1 >= r4.attributes.size()) goto L12;
        if ((r4.attributes.get(r1) instanceof TLRPC.TL_documentAttributeAudio) == false) goto L11;
        if (((TLRPC.DocumentAttribute) r4.attributes.get(r1)).voice == true) goto L11;
        return;
    L11:
        r1 = r1 + 1;
        goto L5
    L12:
        TLRPC.TL_documentAttributeAudio r2 = new TLRPC.TL_documentAttributeAudio();
        r2.voice = false;
        r2.flags |= 3;
        if (TextUtils.isEmpty(r5) == false) goto L24;
        String r3 = FileLoader.getDocumentFileName(r4);
        if (TextUtils.isEmpty(r3) == true) goto L24;
        int r8 = r3.lastIndexOf(46);
        if (r8 <= 0) goto L19;
        r5 = r3.substring(0, r8);
    L20:
        String[] r9 = splitArtistTitle(r5);
        if (r9 == null) goto L24;
        r6 = r9[0];
        r5 = r9[1];
        goto L24
    L19:
        r5 = r3;
    L24:
        if (TextUtils.isEmpty(r5) == false) goto L26;
        r5 = "Track";
    L26:
        r2.title = r5;
        if (TextUtils.isEmpty(r6) == false) goto L29;
        r6 = "";
    L29:
        r2.performer = r6;
        if (r7 > 0.0d) goto L32;
        r7 = 0.0d;
    L32:
        r2.duration = r7;
        r4.attributes.add(r2);
        return;
    }

    private static TLRPC.Document extractInlineAudioDocument(TLRPC.BotInlineResult r3, String r4, String r5) {
        if (r3 != null) goto L5;
    L10:
        return null;
    L5:
        if (r3.document == null) goto L10;
        if (isPlayableAudioDoc(r3.document) == false) goto L10;
        ensureMusicAttribute(r3.document, r4, r5, 0.0d);
        return r3.document;
    }

    private static void searchPeerMusic(final int r8, TLRPC.InputPeer r9, final String r10, final String r11, final SearchBundle r12, final HashSet<Long> r13, final Runnable r14) {
        if (r9 != null) goto L4;
    L7:
        r14.run();
        return;
    L4:
        if ((r9 instanceof TLRPC.TL_inputPeerEmpty) == true) goto L7;
        TLRPC.TL_messages_search r0 = new TLRPC.TL_messages_search();
        r0.peer = r9;
        r0.q = r11;
        r0.filter = new TLRPC.TL_inputMessagesFilterEmpty();
        r0.limit = 40;
        r0.top_msg_id = 0;
        ConnectionsManager.getInstance(r8).sendRequest(r0, new IosgramMusicBots$$ExternalSyntheticLambda34(r8, r10, r11, r12, r13, r14));
    }

    static /* synthetic */ void lambda$searchPeerMusic$10(final int r0, final String r1, final String r2, final SearchBundle r3, final HashSet r4, final Runnable r5, final TLObject r6, TLRPC$TL_error r7) {
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda26(r6, r0, r1, r2, r3, r4, r5));
    }

    static /* synthetic */ void lambda$searchPeerMusic$9(TLObject r9, int r10, String r11, String r12, SearchBundle r13, HashSet r14, Runnable r15) {
        if ((r9 instanceof TLRPC.messages_Messages) == false) goto L5;
        TLRPC.messages_Messages r16 = (TLRPC.messages_Messages) r9;
        MessagesController.getInstance(r10).putUsers(r16.users, false);
        MessagesController.getInstance(r10).putChats(r16.chats, false);
        parseBotReplyMessages(r10, r11, r16.messages, r12, r13, r14);
    L5:
        r15.run();
    }

    private static void queryChatBotSilently(final int r12, final Source r13, final TLRPC.User r14, final String r15, final SearchBundle r16, final HashSet<Long> r17, final Runnable r18) {
        final MessagesController r1 = MessagesController.getInstance(r12);
        final ConnectionsManager r10 = ConnectionsManager.getInstance(r12);
        final TLRPC.InputPeer r9 = r1.getInputPeer(r14.id);
        if (r9 != null) goto L5;
    L8:
        r18.run();
        return;
    L5:
        if ((r9 instanceof TLRPC.TL_inputPeerEmpty) == true) goto L8;
        TLRPC.TL_messages_getHistory r11 = new TLRPC.TL_messages_getHistory();
        r11.peer = r9;
        r11.limit = 6;
        r10.sendRequest(r11, new IosgramMusicBots$$ExternalSyntheticLambda10(r1, r15, r16, r12, r13, r17, r18, r14, r9, r10));
    }

    static /* synthetic */ void lambda$queryChatBotSilently$13(final MessagesController r0, final String r1, final SearchBundle r2, final int r3, final Source r4, final HashSet r5, final Runnable r6, final TLRPC.User r7, final TLRPC.InputPeer r8, final ConnectionsManager r9, final TLObject r10, TLRPC$TL_error r11) {
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda28(r10, r0, r1, r2, r3, r4, r5, r6, r7, r8, r9));
    }

    static /* synthetic */ void lambda$queryChatBotSilently$12(TLObject r14, MessagesController r15, String r16, final SearchBundle r17, final int r18, Source r19, final HashSet r20, final Runnable r21, TLRPC.User r22, final TLRPC.InputPeer r23, ConnectionsManager r24) {
        if ((r14 instanceof TLRPC.messages_Messages) == false) goto L25;
        TLRPC.messages_Messages r110 = (TLRPC.messages_Messages) r14;
        r15.putUsers(r110.users, false);
        r15.putChats(r110.chats, false);
        Iterator r0 = r110.messages.iterator();
        int r8 = 0;
    L6:
        if (r0.hasNext() == false) goto L10;
        TLRPC.Message r2 = (TLRPC.Message) r0.next();
        if (r2.id <= r8) goto L6;
        r8 = r2.id;
        goto L6
    L10:
        Iterator r1 = r110.messages.iterator();
    L12:
        if (r1.hasNext() == false) goto L23;
        TLRPC.Message r3 = (TLRPC.Message) r1.next();
        if (r3.out == false) goto L12;
        if (r3.message == null) goto L12;
        if (r3.message.trim().equalsIgnoreCase(r16) == false) goto L12;
        int r4 = r17.botTracks.size();
        Source r9 = r19;
        parseBotReplyMessages(r18, r9.username, r110.messages, null, r17, r20);
        if (r17.botTracks.size() <= r4) goto L24;
        r21.run();
        return;
    L24:
        final int r5 = r8;
    L26:
        String r111 = r18 + ":" + r22.id + ":" + r16.toLowerCase(Locale.ROOT);
        long r6 = System.currentTimeMillis();
        LinkedHashMap<String, Long> r7 = RECENT_SILENT_BOT_QUERIES;
        monitor-enter(r7);
        Long r10 = r7.get(r111);     // Catch: Throwable -> L41
        if (r10 != null) goto L31;
    L35:
        r7.put(r111, Long.valueOf(r6));     // Catch: Throwable -> L41
        monitor-exit(r7);     // Catch: Throwable -> L41
        TLRPC.TL_messages_sendMessage r112 = new TLRPC.TL_messages_sendMessage();
        r112.peer = r23;
        r112.message = r16;
        r112.random_id = Utilities.random.nextLong();
        r112.silent = true;
        r112.background = true;
        final Source r11 = r9;
        r24.sendRequest(r112, new IosgramMusicBots$$ExternalSyntheticLambda25(r21, r18, r23, r11, r5, r17, r20));
        return;
    L31:
        if ((r6 - r10.longValue()) >= 15000) goto L35;
        r21.run();     // Catch: Throwable -> L41
        monitor-exit(r7);     // Catch: Throwable -> L41
        return;
    L41:
        th = move-exception;
        throw th;
    L23:
        r9 = r19;
        goto L24
    L25:
        r9 = r19;
        r5 = 0;
        goto L26
    }

    static /* synthetic */ void lambda$queryChatBotSilently$11(Runnable r0, int r1, TLRPC.InputPeer r2, Source r3, int r4, SearchBundle r5, HashSet r6, TLObject r7, TLRPC$TL_error r8) {
        if (r8 == null) goto L5;
        AndroidUtilities.runOnUIThread(r0);
        return;
    L5:
        pollBotReplyHistory(r1, r2, r3.username, r4, 0, r5, r6, r0);
    }

    private static void pollBotReplyHistory(final int r10, final TLRPC.InputPeer r11, final String r12, final int r13, final int r14, final SearchBundle r15, final HashSet<Long> r16, final Runnable r17) {
        int[] r9 = {1150, 1300, 1600, 2000};
        if (r14 < 4) goto L6;
        AndroidUtilities.runOnUIThread(r17);
        return;
    L6:
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda29(r11, r10, r13, r15, r12, r16, r17, r14), r9[r14]);
    }

    static /* synthetic */ void lambda$pollBotReplyHistory$16(final TLRPC.InputPeer r11, final int r12, final int r13, final SearchBundle r14, final String r15, final HashSet r16, final Runnable r17, final int r18) {
        TLRPC.TL_messages_getHistory r0 = new TLRPC.TL_messages_getHistory();
        r0.peer = r11;
        r0.limit = 8;
        ConnectionsManager.getInstance(r12).sendRequest(r0, new IosgramMusicBots$$ExternalSyntheticLambda32(r12, r13, r14, r15, r16, r17, r11, r18));
    }

    static /* synthetic */ void lambda$pollBotReplyHistory$15(final int r0, final int r1, final SearchBundle r2, final String r3, final HashSet r4, final Runnable r5, final TLRPC.InputPeer r6, final int r7, final TLObject r8, TLRPC$TL_error r9) {
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda38(r8, r0, r1, r2, r3, r4, r5, r6, r7));
    }

    static /* synthetic */ void lambda$pollBotReplyHistory$14(TLObject r8, int r9, int r10, SearchBundle r11, String r12, HashSet r13, Runnable r14, TLRPC.InputPeer r15, int r16) {
        if ((r8 instanceof TLRPC.messages_Messages) == false) goto L18;
        TLRPC.messages_Messages r0 = (TLRPC.messages_Messages) r8;
        MessagesController.getInstance(r9).putUsers(r0.users, false);
        MessagesController.getInstance(r9).putChats(r0.chats, false);
        ArrayList r2 = new ArrayList();
        Iterator r1 = r0.messages.iterator();
    L6:
        if (r1.hasNext() == false) goto L13;
        TLRPC.Message r3 = (TLRPC.Message) r1.next();
        if (r3.out == true) goto L6;
        if (r3.id <= r10) goto L6;
        r2.add(r3);
        goto L6
    L13:
        if (r2.isEmpty() == true) goto L18;
        int r7 = r11.botTracks.size();
        parseBotReplyMessages(r9, r12, r2, null, r11, r13);
        if (r11.botTracks.size() <= r7) goto L18;
        r14.run();
        return;
    L18:
        pollBotReplyHistory(r9, r15, r12, r10, r16 + 1, r11, r13, r14);
    }

    private static void parseBotReplyMessages(int r21, String r22, ArrayList<TLRPC.Message> r23, String r24, SearchBundle r25, HashSet<Long> r26) {
        if (r23 != null) goto L5;
        return;
    L5:
        if (r23.isEmpty() == true) goto L112;
        String r4 = null;
        if (r24 == null) goto L9;
        String r5 = r24.trim().toLowerCase(Locale.ROOT);
    L10:
        Iterator<TLRPC.Message> r6 = r23.iterator();
    L12:
        if (r6.hasNext() == false) goto L113;
        TLRPC.Message r7 = r6.next();
        if (r7 == null) goto L12;
        long r8 = MessageObject.getDialogId(r7);
        r7.dialog_id = r8;
        TLRPC.Document r10 = MessageObject.getDocument(r7);
        String r11 = "@";
        int r12 = 0;
        if (r10 == null) goto L24;
        if (isPlayableAudioDoc(r10) == false) goto L24;
        ensureMusicAttribute(r10, r4, "@" + r22, 0.0d);
        if (r26.add(Long.valueOf(r10.id)) == false) goto L12;
        MessageObject r9 = new MessageObject(r21, r7, false, false);     // Catch: Throwable -> L89
        IosgramMusicLibrary.Track r13 = new IosgramMusicLibrary.Track();     // Catch: Throwable -> L89
        r13.docId = r10.id;     // Catch: Throwable -> L89
        r13.setTransientMo(r9);     // Catch: Throwable -> L89
        r13.title = r9.getMusicTitle();     // Catch: Throwable -> L89
        r13.artist = r9.getMusicAuthor(false);     // Catch: Throwable -> L89
        r13.botUsername = r22;     // Catch: Throwable -> L89
        r13.date = r7.date;     // Catch: Throwable -> L89
        r13.groupedId = r7.grouped_id;     // Catch: Throwable -> L89
        r25.botTracks.add(r13);     // Catch: Throwable -> L89
    L24:
        if (r7.out == false) goto L26;
    L87:
        r6 = r6;
        r5 = r5;
        r4 = null;
        goto L12
    L26:
        if ((r7.reply_markup instanceof TLRPC.TL_replyInlineMarkup) == false) goto L87;
        if (r8 <= 0) goto L87;
        HashMap<Integer, String> r14 = parseNumberedTrackLines(r7.message);
        Iterator r15 = r7.reply_markup.rows.iterator();
    L31:
        if (r15.hasNext() == false) goto L87;
        TL_keyboard.KeyboardInlineButtonRow r16 = (TL_keyboard.KeyboardInlineButtonRow) r15.next();
        if (r16 == null) goto L86;
        if (r16.buttons == null) goto L86;
        Iterator r17 = r16.buttons.iterator();
    L38:
        if (r17.hasNext() == false) goto L31;
        TL_keyboard.KeyboardInlineButton r18 = (TL_keyboard.KeyboardInlineButton) r17.next();
        r12 = r12 + 1;
        if (r18 != null) goto L42;
    L82:
        Iterator<TLRPC.Message> r27 = r6;
    L83:
        HashMap<Integer, String> r28 = r14;
    L84:
        String r19 = r11;
    L85:
        r6 = r27;
        r14 = r28;
        r11 = r19;
        r5 = r5;
        goto L38
    L42:
        if ((r18.type instanceof TL_keyboard.TL_inlineButtonTypeCallback) == false) goto L82;
        byte[] r20 = r18.type.data;
        if (r20 == null) goto L82;
        r27 = r6;
        if (r20.length == 0) goto L83;
        if (r18.text == null) goto L50;
        String r29 = r18.text.trim();
    L52:
        if (r29.isEmpty() == true) goto L83;
        if (r29.matches("^\\d{1,2}$") == false) goto L57;
        Integer r30 = Utilities.parseInt(r29);
        r30.intValue();
        r29 = r14.get(r30);
    L60:
        if (TextUtils.isEmpty(r29) == true) goto L83;
        if (r5 != null) goto L64;
    L73:
        r28 = r14;
    L74:
        ParsedLabel r31 = parseTrackLabel(r29, r11 + r22);
        if (r31 != null) goto L77;
    L81:
        r5 = r5;
        goto L84
    L77:
        if (TextUtils.isEmpty(r31.title) == true) goto L81;
        r19 = r11;
        r5 = r5;
        long r110 = -(((Math.abs(r7.id) * 1000) + ((long) r12)) + ((Math.abs(r22.hashCode()) % 100000) * 1000000));
        if (r26.add(Long.valueOf(r110)) == false) goto L85;
        IosgramMusicLibrary.Track r32 = new IosgramMusicLibrary.Track();
        r32.account = r21;
        r32.docId = r110;
        r32.title = r31.title;
        r32.artist = r31.artist;
        r32.duration = r31.durationSec;
        r32.date = r7.date;
        r32.botPeerId = r8;
        r32.botMenuMsgId = r7.id;
        r32.botCallbackData = r20;
        r32.botUsername = r22;
        r25.botTracks.add(r32);
        goto L85
    L64:
        if (r5.isEmpty() == true) goto L73;
        if (r29.toLowerCase(Locale.ROOT).contains(r5) == true) goto L73;
        if (r7.message == null) goto L72;
        r28 = r14;
        if (r7.message.toLowerCase(Locale.ROOT).contains(r5) == true) goto L74;
    L72:
        r28 = r14;
        goto L81
    L57:
        if (isNavigationOrControlButton(r29) == false) goto L60;
        r29 = null;
        goto L60
    L50:
        r29 = "";
    L86:
        r6 = r6;
        r14 = r14;
        r11 = r11;
        r5 = r5;
        goto L31
    L113:
        return;
    L9:
        r5 = null;
        goto L10
    }

    private static HashMap<Integer, String> parseNumberedTrackLines(String r8) {
        HashMap<Integer, String> r0 = new HashMap();
        if (TextUtils.isEmpty(r8) == true) goto L16;
        String[] r9 = r8.split("\\r?\\n");
        Pattern r1 = Pattern.compile("^\\s*(?:[\\p{So}\\p{Cn}]\\s*)*(\\d{1,2})[\\.)\\s]+(.{4,})$");
        int r2 = r9.length;
        int r3 = 0;
    L5:
        if (r3 >= r2) goto L16;
        Matcher r4 = r1.matcher(r9[r3].trim());
        if (r4.find() == false) goto L15;
        Integer r5 = Utilities.parseInt(r4.group(1));
        int r6 = r5.intValue();
        if (r6 <= 0) goto L15;
        if (r6 > 30) goto L15;
        if (r0.containsKey(r5) == true) goto L15;
        r0.put(r5, r4.group(2).trim());
    L15:
        r3 = r3 + 1;
    L16:
        return r0;
    }

    private static boolean isNavigationOrControlButton(String r35) {
        String r0 = r35.replaceAll("[\\p{So}\\p{Cn}⬅➡◀▶«»<>❌✖➕🔄🏠🔍⚙]", "").trim().toLowerCase(Locale.ROOT);
        if (r0.length() >= 3) goto L6;
        return true;
    L6:
        if (r0.matches("^\\d+\\s*/\\s*\\d+$") == false) goto L8;
        return true;
    L8:
        String[] r1 = {"далее", "назад", "вперёд", "вперед", "закрыть", "отмена", "меню", "ещё", "еще", "настройки", "помощь", "альбомы", "артисты", "исполнители", "треки", "плейлисты", "скачать все", "next", "prev", "previous", "back", "close", "cancel", "menu", "more", "settings", "help", "albums", "artists", "tracks", "page"};
        int r4 = 0;
    L10:
        if (r4 >= 31) goto L15;
        if (r0.equals(r1[r4]) == true) goto L13;
        r4 = r4 + 1;
        goto L10
    L13:
        return true;
    L15:
        return false;
    }

    private static String[] splitArtistTitle(String r7) {
        String[] r0 = {" — ", " – ", " - ", " —", " -"};
        int r2 = 0;
    L4:
        if (r2 >= 5) goto L12;
        String r3 = r0[r2];
        int r4 = r7.indexOf(r3);
        if (r4 <= 0) goto L11;
        if ((r3.length() + r4) >= r7.length()) goto L11;
        return new String[]{r7.substring(0, r4).trim(), r7.substring(r4 + r3.length()).trim()};
    L11:
        r2 = r2 + 1;
        goto L4
    L12:
        return null;
    }

    private static ParsedLabel parseTrackLabel(String r8, String r9) {
        IosgramMusicBotsIA r1 = null;
        if (TextUtils.isEmpty(r8) == false) goto L5;
        return null;
    L5:
        String r10 = r8.replaceAll("^[\\s🎵🎶💿🎧🔥▶▶️🎼📀🔊•·]+", "").trim().replaceFirst("^\\d{1,2}[\\.)]\\s+", "").trim();
        Matcher r0 = Pattern.compile("(?:\\(|\\[|\\|\\s*)?(\\d{1,2}):(\\d{2})(?:\\)|\\])?\\s*$").matcher(r10);
        if (r0.find() == false) goto L8;
        double r6 = (Utilities.parseInt(r0.group(1)).intValue() * 60) + Utilities.parseInt(r0.group(2)).intValue();
        r10 = r10.substring(0, r0.start()).trim();
    L13:
        if (r10.isEmpty() == false) goto L15;
        return null;
    L15:
        ParsedLabel r2 = new ParsedLabel(r1);
        r2.durationSec = r6;
        String[] r3 = splitArtistTitle(r10);
        if (r3 == null) goto L19;
        r2.artist = r3[0];
        r2.title = r3[1];
        return r2;
    L19:
        r2.artist = r9;
        r2.title = r10;
        return r2;
    L8:
        Matcher r4 = Pattern.compile("^(\\d{1,2}):(\\d{2})\\s*[\\|·-]\\s*").matcher(r10);
        if (r4.find() == false) goto L11;
        r6 = (Utilities.parseInt(r4.group(1)).intValue() * 60) + Utilities.parseInt(r4.group(2)).intValue();
        r10 = r10.substring(r4.end()).trim();
        goto L13
    L11:
        r6 = 0.0d;
        goto L13
    }

    public static void resolveAndPlayCallbackTrack(final BaseFragment r8, final IosgramMusicLibrary.Track r9, final Runnable r10) {
        if (r8 == null) goto L17;
        if (r9 != null) goto L5;
        return;
    L5:
        if (r9.isBotCallbackTrack() == true) goto L7;
        return;
    L7:
        if (r9.botFetching == true) goto L20;
        final int r6 = r8.getCurrentAccount();
        MessagesController r0 = MessagesController.getInstance(r6);
        final ConnectionsManager r4 = ConnectionsManager.getInstance(r6);
        final TLRPC.InputPeer r3 = r0.getInputPeer(r9.botPeerId);
        if (r3 != null) goto L11;
        return;
    L11:
        if ((r3 instanceof TLRPC.TL_inputPeerEmpty) == true) goto L22;
        r9.botFetching = true;
        if (r10 == null) goto L15;
        r10.run();
    L15:
        TLRPC.TL_messages_getHistory r1 = new TLRPC.TL_messages_getHistory();
        r1.peer = r3;
        r1.limit = 3;
        r4.sendRequest(r1, new IosgramMusicBots$$ExternalSyntheticLambda35(r9, r3, r4, r8, r6, r10));
        return;
    L22:
        return;
    L20:
        return;
    }

    static /* synthetic */ void lambda$resolveAndPlayCallbackTrack$20(final IosgramMusicLibrary.Track r1, final TLRPC.InputPeer r2, final ConnectionsManager r3, final BaseFragment r4, final int r5, final Runnable r6, final TLObject r7, TLRPC$TL_error r8) {
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda9(r1, r7, r2, r3, r4, r5, r6));
    }

    static /* synthetic */ void lambda$resolveAndPlayCallbackTrack$19(final IosgramMusicLibrary.Track r8, TLObject r9, final TLRPC.InputPeer r10, ConnectionsManager r11, final BaseFragment r12, final int r13, final Runnable r14) {
        int r0 = r8.botMenuMsgId;
        if ((r9 instanceof TLRPC.messages_Messages) == false) goto L10;
        Iterator r15 = ((TLRPC.messages_Messages) r9).messages.iterator();
    L6:
        if (r15.hasNext() == false) goto L10;
        TLRPC.Message r1 = (TLRPC.Message) r15.next();
        if (r1.id <= r0) goto L6;
        r0 = r1.id;
    L10:
        final int r6 = r0;
        TLRPC.TL_messages_getBotCallbackAnswer r16 = new TLRPC.TL_messages_getBotCallbackAnswer();
        r16.peer = r10;
        r16.msg_id = r8.botMenuMsgId;
        r16.flags |= 1;
        r16.data = r8.botCallbackData;
        r11.sendRequest(r16, new IosgramMusicBots$$ExternalSyntheticLambda6(r12, r13, r10, r8, r6, r14));
    }

    static /* synthetic */ void lambda$resolveAndPlayCallbackTrack$18(final BaseFragment r0, final int r1, final TLRPC.InputPeer r2, final IosgramMusicLibrary.Track r3, final int r4, final Runnable r5, TLObject r6, TLRPC$TL_error r7) {
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda8(r0, r1, r2, r3, r4, r5));
    }

    static /* synthetic */ void lambda$resolveAndPlayCallbackTrack$17(BaseFragment r8, int r9, TLRPC.InputPeer r10, IosgramMusicLibrary.Track r11, int r12, Runnable r13) {
        pollCallbackAudioResult(r8, r9, r10, r11, r12, false, 0, r13);
    }

    private static void pollCallbackAudioResult(final BaseFragment r10, final int r11, final TLRPC.InputPeer r12, final IosgramMusicLibrary.Track r13, final int r14, final boolean r15, final int r16, final Runnable r17) {
        int[] r9 = {800, 1100, 1400, 1800, 2200, 2600};
        if (r16 < 6) goto L12;
        r13.botFetching = false;
        if (r17 == null) goto L7;
        r17.run();
    L7:
        if (r10 != null) goto L9;
        return;
    L9:
        if (r10.getParentActivity() == null) goto L15;
        BulletinFactory.of(r10).createSimpleBulletin(R$raw.error, IosgramConfig.t("Бот @" + r13.botUsername + " долго готовит файл — попробуйте нажать ещё раз через пару секунд", "Bot @" + r13.botUsername + " is still preparing the file — tap again in a moment")).show();
        return;
    L15:
        return;
    L12:
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda12(r12, r11, r14, r13, r17, r15, r10, r16), r9[r16]);
    }

    static /* synthetic */ void lambda$pollCallbackAudioResult$24(final TLRPC.InputPeer r11, final int r12, final int r13, final IosgramMusicLibrary.Track r14, final Runnable r15, final boolean r16, final BaseFragment r17, final int r18) {
        TLRPC.TL_messages_getHistory r0 = new TLRPC.TL_messages_getHistory();
        r0.peer = r11;
        r0.limit = 6;
        ConnectionsManager.getInstance(r12).sendRequest(r0, new IosgramMusicBots$$ExternalSyntheticLambda36(r12, r13, r14, r15, r16, r11, r17, r18));
    }

    static /* synthetic */ void lambda$pollCallbackAudioResult$23(final int r0, final int r1, final IosgramMusicLibrary.Track r2, final Runnable r3, final boolean r4, final TLRPC.InputPeer r5, final BaseFragment r6, final int r7, final TLObject r8, TLRPC$TL_error r9) {
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda7(r8, r0, r1, r2, r3, r4, r5, r6, r7));
    }

    static /* synthetic */ void lambda$pollCallbackAudioResult$22(TLObject r10, int r11, int r12, IosgramMusicLibrary.Track r13, Runnable r14, boolean r15, TLRPC.InputPeer r16, BaseFragment r17, int r18) {
        if ((r10 instanceof TLRPC.messages_Messages) == false) goto L40;
        TLRPC.messages_Messages r19 = (TLRPC.messages_Messages) r10;
        MessagesController.getInstance(r11).putUsers(r19.users, false);
        MessagesController.getInstance(r11).putChats(r19.chats, false);
        Iterator r0 = r19.messages.iterator();
    L6:
        if (r0.hasNext() == false) goto L20;
        TLRPC.Message r1 = (TLRPC.Message) r0.next();
        if (r1.out == true) goto L6;
        if (r1.id <= r12) goto L6;
        TLRPC.Document r3 = MessageObject.getDocument(r1);
        if (r3 == null) goto L6;
        if (isPlayableAudioDoc(r3) == false) goto L6;
        ensureMusicAttribute(r3, r13.title, r13.artist, r13.duration);
        r1.dialog_id = MessageObject.getDialogId(r1);
        MessageObject r4 = new MessageObject(r11, r1, false, false);     // Catch: Throwable -> L42
        r13.docId = r3.id;     // Catch: Throwable -> L42
        r13.botCallbackData = null;     // Catch: Throwable -> L42
        r13.botFetching = false;     // Catch: Throwable -> L42
        r13.setTransientMo(r4);     // Catch: Throwable -> L42
        IosgramMusicLibrary.get(r11).addMessageObject(r4);     // Catch: Throwable -> L42
        ArrayList r2 = new ArrayList();     // Catch: Throwable -> L42
        r2.add(r4);     // Catch: Throwable -> L42
        MediaController.getInstance().iosgramSetPlaylist(r2, r4);     // Catch: Throwable -> L42
        if (r14 == null) goto L19;
        r14.run();     // Catch: Throwable -> L42
        return;
    L19:
        return;
    L20:
        if (r15 == true) goto L40;
        Iterator r110 = r19.messages.iterator();
    L23:
        if (r110.hasNext() == false) goto L40;
        TLRPC.Message r5 = (TLRPC.Message) r110.next();
        if (r5.out == true) goto L23;
        if (r5.id < r13.botMenuMsgId) goto L23;
        if ((r5.reply_markup instanceof TLRPC.TL_replyInlineMarkup) == false) goto L23;
        if (r5.id > r12) goto L34;
        if (r5.edit_date <= 0) goto L23;
    L34:
        byte[] r6 = pickPreferredAudioSubButtonData(r5.reply_markup);
        if (r6 == null) goto L23;
        if (r6.length <= 0) goto L23;
        TLRPC.TL_messages_getBotCallbackAnswer r111 = new TLRPC.TL_messages_getBotCallbackAnswer();
        r111.peer = r16;
        r111.msg_id = r5.id;
        r111.flags |= 1;
        r111.data = r6;
        ConnectionsManager.getInstance(r11).sendRequest(r111, new IosgramMusicBots$$ExternalSyntheticLambda21());
        pollCallbackAudioResult(r17, r11, r16, r13, r12, true, r18 + 1, r14);
        return;
    L40:
        pollCallbackAudioResult(r17, r11, r16, r13, r12, r15, r18 + 1, r14);
    }

    private static byte[] pickPreferredAudioSubButtonData(TLRPC.TL_replyInlineMarkup r6) {
        byte[] r0 = null;
        if (r6 != null) goto L5;
    L45:
        return r0;
    L5:
        if (r6.rows == null) goto L45;
        Iterator r7 = r6.rows.iterator();
    L8:
        if (r7.hasNext() == false) goto L45;
        TL_keyboard.KeyboardInlineButtonRow r1 = (TL_keyboard.KeyboardInlineButtonRow) r7.next();
        if (r1 == null) goto L8;
        if (r1.buttons == null) goto L8;
        Iterator r2 = r1.buttons.iterator();
    L15:
        if (r2.hasNext() == false) goto L8;
        TL_keyboard.KeyboardInlineButton r3 = (TL_keyboard.KeyboardInlineButton) r2.next();
        if (r3 == null) goto L15;
        if (r3.text == null) goto L15;
        if ((r3.type instanceof TL_keyboard.TL_inlineButtonTypeCallback) == false) goto L15;
        byte[] r4 = r3.type.data;
        if (r4 == null) goto L15;
        if (r4.length == 0) goto L15;
        String r5 = r3.text.toLowerCase(Locale.ROOT);
        if (r5.contains("flac") == true) goto L44;
        if (r5.contains("lossless") == true) goto L44;
        if (r5.contains("mp3") == true) goto L44;
        if (r5.contains("320") == true) goto L44;
        if (r5.contains("скачать") == true) goto L44;
        if (r5.contains("download") == true) goto L44;
        if (r5.contains("аудио") == true) goto L44;
        if (r0 != null) goto L15;
        if (isNavigationOrControlButton(r3.text) == true) goto L15;
        r0 = r4;
    L44:
        return r4;
    }

    private static void buildTelegramAlbumHits(String r7, ArrayList<IosgramMusicLibrary.Track> r8, ArrayList<IosgramMusicLibrary.Track> r9, ArrayList<AlbumHit> r10) {
        LinkedHashMap r11 = new LinkedHashMap();
        ArrayList r0 = new ArrayList();
        if (r9 == null) goto L5;
        r0.addAll(r9);
    L5:
        if (r8 == null) goto L7;
        r0.addAll(r8);
    L7:
        Iterator r12 = r0.iterator();
    L9:
        if (r12.hasNext() == false) goto L46;
        IosgramMusicLibrary.Track r13 = (IosgramMusicLibrary.Track) r12.next();
        String r1 = null;
        if (r13 == null) goto L13;
        MessageObject r2 = r13.mo();
    L14:
        if (r13 == null) goto L9;
        if (r2 == null) goto L9;
        String r3 = r13.album;
        if (TextUtils.isEmpty(r3) == false) goto L27;
        if (r2.getDocument() == null) goto L27;
        Iterator r4 = r2.getDocument().attributes.iterator();
    L22:
        if (r4.hasNext() == false) goto L27;
        TLRPC.DocumentAttribute r5 = (TLRPC.DocumentAttribute) r4.next();
        if ((r5 instanceof TLRPC.TL_documentAttributeAudio) == false) goto L22;
        TextUtils.isEmpty(r5.title);
    L27:
        if (TextUtils.isEmpty(r3) == true) goto L30;
        r1 = "tag:" + r3.toLowerCase(Locale.ROOT) + "|" + r13.artistOrUnknown().toLowerCase(Locale.ROOT);
    L32:
        if (r1 == null) goto L9;
        AlbumHit r6 = (AlbumHit) r11.get(r1);
        if (r6 != null) goto L39;
        r6 = new AlbumHit();
        r6.id = r1;
        if (TextUtils.isEmpty(r3) == false) goto L38;
        r3 = r13.artistOrUnknown() + " — " + IosgramConfig.t("Альбом", "Album");
    L38:
        r6.title = r3;
        r6.artist = r13.artistOrUnknown();
        r6.sourceLabel = "Telegram";
        r11.put(r1, r6);
    L39:
        Iterator<IosgramMusicLibrary.Track> r14 = r6.telegramTracks.iterator();
    L41:
        if (r14.hasNext() == false) goto L45;
        if (r14.next().docId != r13.docId) goto L41;
    L45:
        r6.telegramTracks.add(r13);
        r6.trackCount = r6.telegramTracks.size();
        goto L9
    L30:
        if (r13.groupedId == 0) goto L32;
        r1 = "grp:" + r13.groupedId;
        goto L32
    L13:
        r2 = null;
        goto L14
    L46:
        Iterator r15 = r11.values().iterator();
    L48:
        if (r15.hasNext() == false) goto L52;
        AlbumHit r16 = (AlbumHit) r15.next();
        if (r16.telegramTracks.size() < 2) goto L48;
        Collections.sort(r16.telegramTracks, new IosgramMusicBots$$ExternalSyntheticLambda16());
        r10.add(r16);
        goto L48
    }

    static /* synthetic */ int lambda$buildTelegramAlbumHits$25(IosgramMusicLibrary.Track r0, IosgramMusicLibrary.Track r1) {
        return Integer.compare(r0.msgId, r1.msgId);
    }

    private static ArrayList<AlbumHit> fetchCatalogAlbums(String r13) {
        ArrayList<AlbumHit> r2 = new ArrayList();
        if (IosgramConfig.isRussian() == false) goto L6;
        String r3 = "ru";
    L7:
        String r14 = IosgramHttp.getString("https://itunes.apple.com/search?entity=album&limit=8&country=" + r3 + "&term=" + URLEncoder.encode(r13, "UTF-8"), 7000, 524288);     // Catch: Throwable -> L28
        if (TextUtils.isEmpty(r14) == true) goto L27;
        JSONArray r15 = new JSONObject(r14).optJSONArray("results");     // Catch: Throwable -> L28
        if (r15 == null) goto L27;
        int r4 = 0;
    L12:
        if (r4 >= r15.length()) goto L27;
        JSONObject r5 = r15.optJSONObject(r4);     // Catch: Throwable -> L28
        if (r5 == null) goto L26;
        long r8 = r5.optLong("collectionId", 0);     // Catch: Throwable -> L28
        String r6 = r5.optString("collectionName", "").trim();     // Catch: Throwable -> L28
        String r10 = r5.optString("artistName", "").trim();     // Catch: Throwable -> L28
        int r11 = r5.optInt("trackCount", 0);     // Catch: Throwable -> L28
        if (r8 <= 0) goto L26;
        if (TextUtils.isEmpty(r6) == true) goto L26;
        if (r11 <= 1) goto L26;
        AlbumHit r7 = new AlbumHit();     // Catch: Throwable -> L28
        r7.id = "itunes:" + r8;     // Catch: Throwable -> L28
        r7.collectionId = r8;     // Catch: Throwable -> L28
        r7.title = r6;     // Catch: Throwable -> L28
        r7.artist = r10;     // Catch: Throwable -> L28
        r7.trackCount = r11;     // Catch: Throwable -> L28
        r7.sourceLabel = IosgramConfig.t("Каталог альбомов", "Album Catalog");     // Catch: Throwable -> L28
        String r9 = r5.optString("artworkUrl100", "");     // Catch: Throwable -> L28
        if (TextUtils.isEmpty(r9) == true) goto L25;
        r9 = r9.replace("100x100bb", "600x600bb");     // Catch: Throwable -> L28
    L25:
        r7.artworkUrl = r9;     // Catch: Throwable -> L28
        r2.add(r7);     // Catch: Throwable -> L28
    L26:
        r4 = r4 + 1;
        goto L12
    L6:
        r3 = "us";
    L27:
        return r2;
    }

    public static void dispatchToBotChat(final BaseFragment r7, final Source r8, final String r9) {
        if (r7 == null) goto L12;
        if (r8 != null) goto L5;
        return;
    L5:
        if (TextUtils.isEmpty(r8.username) == true) goto L14;
        final int r6 = r7.getCurrentAccount();
        final MessagesController r2 = MessagesController.getInstance(r6);
        final Runnable r1 = new IosgramMusicBots$$ExternalSyntheticLambda23(r2, r8, r7, r9, r6);
        if (r2.getUserOrChat(r8.username) == null) goto L10;
        r1.run();
        return;
    L10:
        TLRPC.TL_contacts_resolveUsername r10 = new TLRPC.TL_contacts_resolveUsername();
        r10.username = r8.username;
        ConnectionsManager.getInstance(r6).sendRequest(r10, new IosgramMusicBots$$ExternalSyntheticLambda24(r2, r1));
        return;
    L14:
        return;
    }

    static /* synthetic */ void lambda$dispatchToBotChat$26(MessagesController r20, Source r21, BaseFragment r22, String r23, int r24) {
        TLRPC.User r1 = r20.getUserOrChat(r21.username);
        if ((r1 instanceof TLRPC.User) == false) goto L7;
        long r2 = r1.id;
    L5:
        long r6 = r2;
    L11:
        if (r6 != 0) goto L15;
        BulletinFactory.of(r22).createSimpleBulletin(R$raw.error, IosgramConfig.t("Бот @" + r21.username + " не найден", "Bot @" + r21.username + " not found")).show();
        return;
    L15:
        if (TextUtils.isEmpty(r23) == true) goto L18;
        if (r6 <= 0) goto L18;
        SendMessagesHelper.getInstance(r24).sendMessage(SendMessagesHelper.SendMessageParams.of(r23, r6, null, null, null, true, null, null, null, true, 0, 0, null, false));
    L18:
        Bundle r0 = new Bundle();
        if (r6 <= 0) goto L21;
        r0.putLong("user_id", r6);
    L22:
        r22.presentFragment(new ChatActivity(r0));
        return;
    L21:
        r0.putLong("chat_id", -r6);
        goto L22
    L7:
        if ((r1 instanceof TLRPC.Chat) == false) goto L9;
        r2 = -((TLRPC.Chat) r1).id;
        goto L5
    L9:
        r6 = 0;
        goto L11
    }

    static /* synthetic */ void lambda$dispatchToBotChat$28(final MessagesController r0, final Runnable r1, final TLObject r2, TLRPC$TL_error r3) {
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda3(r2, r0, r1));
    }

    static /* synthetic */ void lambda$dispatchToBotChat$27(TLObject r2, MessagesController r3, Runnable r4) {
        if ((r2 instanceof TLRPC.TL_contacts_resolvedPeer) == false) goto L5;
        TLRPC.TL_contacts_resolvedPeer r5 = (TLRPC.TL_contacts_resolvedPeer) r2;
        r3.putUsers(r5.users, false);
        r3.putChats(r5.chats, false);
    L5:
        r4.run();
    }

    public static void showRemoteAlbumSheet(BaseFragment r27, final AlbumHit r28, final Utilities.Callback<String> r29) {
        if (r27 != null) goto L5;
        return;
    L5:
        if (r27.getParentActivity() == null) goto L41;
        if (r28 == null) goto L42;
        final Activity r2 = r27.getParentActivity();
        final int r0 = r27.getCurrentAccount();
        if (Theme.isCurrentThemeDark() == false) goto L10;
        int r3 = -14935010;
        int r5 = -7434605;
        final int r6 = -1;
    L11:
        final int r7 = r5;
        BottomSheet.Builder r8 = new BottomSheet.Builder(r2);
        ScrollView r9 = new ScrollView(r2);
        LinearLayout r10 = new LinearLayout(r2);
        r10.setOrientation(1);
        r10.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(24.0f));
        r9.addView(r10);
        LinearLayout r11 = new LinearLayout(r2);
        r11.setOrientation(0);
        r11.setGravity(16);
        View r13 = new BackupImageView(r2);
        r13.setRoundRadius(AndroidUtilities.dp(12.0f));
        if (TextUtils.isEmpty(r28.artworkUrl) == true) goto L15;
        r13.setImage(r28.artworkUrl, "120_120", null);
    L23:
        r11.addView(r13, LayoutHelper.createLinear(76, 76, 0.0f, 0.0f, 14.0f, 0.0f));
        LinearLayout r4 = new LinearLayout(r2);
        r4.setOrientation(1);
        TextView r12 = new TextView(r2);
        r12.setText(r28.title);
        r12.setTextColor(r6);
        IosFonts.textViewSetTypeface(r12, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r12, 1, 18.0f);
        r4.addView(r12);
        TextView r14 = new TextView(r2);
        StringBuilder r15 = new StringBuilder();
        r15.append(r28.artist);
        if (r28.trackCount <= 0) goto L26;
        String r16 = ", " + r28.trackCount + " " + IosgramConfig.t("треков", "tracks");
    L27:
        r15.append(r16);
        r14.setText(r15.toString());
        r14.setTextColor(r7);
        IosFonts.textViewSetTypeface(r14, IosFonts.regular());
        IosFonts.textViewSetTextSize(r14, 1, 14.0f);
        r4.addView(r14, LayoutHelper.createLinear(-1, -2, 0.0f, 4.0f, 0.0f, 0.0f));
        r11.addView(r4, LayoutHelper.createLinear(0, -2, 1.0f));
        r10.addView(r11, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 14.0f));
        final LinearLayout r17 = new LinearLayout(r2);
        r17.setOrientation(1);
        GradientDrawable r18 = new GradientDrawable();
        r18.setColor(r3);
        r18.setCornerRadius(AndroidUtilities.dp(14.0f));
        r17.setBackground(r18);
        r10.addView(r17, LayoutHelper.createLinear(-1, -2));
        final BottomSheet r19 = r8.setCustomView(r9).create();
        if (r28.telegramTracks.isEmpty() == true) goto L34;
        TextView r20 = new TextView(r2);
        r20.setText(IosgramConfig.t("▶ Слушать весь альбом", "▶ Play Full Album"));
        r20.setGravity(17);
        r20.setTextColor(-1);
        IosFonts.textViewSetTypeface(r20, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r20, 1, 15.0f);
        GradientDrawable r21 = new GradientDrawable();
        r21.setColor(IosColors.accent());
        r21.setCornerRadius(AndroidUtilities.dp(24.0f));
        r20.setBackground(r21);
        r20.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(11.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(11.0f));
        r20.setOnClickListener(new IosgramMusicBots$$ExternalSyntheticLambda39(r28, r19));
        r10.addView(r20, 1, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 12.0f));
        int r110 = 0;
    L31:
        if (r110 >= r28.telegramTracks.size()) goto L36;
        final IosgramMusicLibrary.Track r22 = r28.telegramTracks.get(r110);
        StringBuilder r23 = new StringBuilder();
        r110 = r110 + 1;
        r23.append(r110);
        r23.append(". ");
        r23.append(r22.title);
        LinearLayout r24 = r17;
        addSheetTrackRow(r2, r24, r23.toString(), r22.artistOrUnknown(), r6, r7, new IosgramMusicBots$$ExternalSyntheticLambda40(r22, r28, r0, r19));
        r17 = r24;
    L36:
        final BottomSheet r25 = r19;
    L37:
        r25.show();
        return;
    L34:
        if (r28.collectionId <= 0) goto L36;
        final TextView r26 = new TextView(r2);
        r26.setText(IosgramConfig.t("Загрузка списка песен альбома…", "Loading album tracklist…"));
        r26.setTextColor(r7);
        r26.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f));
        r17.addView(r26);
        TextView r111 = new TextView(r2);
        r111.setText(IosgramConfig.t("Найти весь альбом в Telegram и ботах", "Find Full Album on Telegram & Bots"));
        r111.setGravity(17);
        r111.setTextColor(-1);
        IosFonts.textViewSetTypeface(r111, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r111, 1, 15.0f);
        GradientDrawable r30 = new GradientDrawable();
        r30.setColor(IosColors.accent());
        r30.setCornerRadius(AndroidUtilities.dp(12.0f));
        r111.setBackground(r30);
        r111.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(11.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(11.0f));
        r111.setOnClickListener(new IosgramMusicBots$$ExternalSyntheticLambda1(r19, r29, r28));
        r10.addView(r111, 1, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 12.0f));
        r25 = r19;
        Utilities.globalQueue.postRunnable(new IosgramMusicBots$$ExternalSyntheticLambda2(r28, r17, r26, r0, r2, r6, r7, r25, r29));
        goto L37
    L26:
        r16 = "";
        goto L27
    L15:
        if (r28.telegramTracks.isEmpty() == true) goto L23;
        MessageObject r112 = r28.telegramTracks.get(0).mo();
        if (r112 == null) goto L19;
        String r113 = r112.getArtworkUrl(true);
    L21:
        if (TextUtils.isEmpty(r113) == true) goto L23;
        ImageLocation r114 = ImageLocation.getForPath(r113);
        Drawable r115 = (Drawable) null;
        r13.setImage(r114, "120_120", null, r112);
        goto L23
    L19:
        r113 = null;
        goto L21
    L10:
        r5 = -9605774;
        r6 = -16777216;
        r3 = -1;
        goto L11
    L42:
        return;
    }

    static /* synthetic */ void lambda$showRemoteAlbumSheet$29(AlbumHit r1, BottomSheet r2, View r3) {
        ArrayList<MessageObject> r4 = IosgramMusicLibrary.messages(r1.telegramTracks);
        if (r4.isEmpty() == true) goto L5;
        MediaController.getInstance().iosgramSetPlaylist(r4, r4.get(0));
    L5:
        r2.dismiss();
    }

    static /* synthetic */ void lambda$showRemoteAlbumSheet$30(IosgramMusicLibrary.Track r0, AlbumHit r1, int r2, BottomSheet r3, View r4) {
        MessageObject r5 = r0.mo();
        if (r5 != null) goto L5;
        return;
    L5:
        ArrayList<MessageObject> r6 = IosgramMusicLibrary.messages(r1.telegramTracks);
        MediaController.getInstance().iosgramSetPlaylist(r6, r5);
        IosgramMusicLibrary.get(r2).addMessageObject(r5);
        r3.dismiss();
    }

    static /* synthetic */ void lambda$showRemoteAlbumSheet$31(BottomSheet r0, Utilities.Callback r1, AlbumHit r2, View r3) {
        r0.dismiss();
        if (r1 == null) goto L6;
        r1.run(r2.artist + " " + r2.title);
        return;
    }

    static /* synthetic */ void lambda$showRemoteAlbumSheet$34(AlbumHit r11, final LinearLayout r12, final TextView r13, final int r14, final Context r15, final int r16, final int r17, final BottomSheet r18, final Utilities.Callback r19) {
        final ArrayList r3 = new ArrayList();
        if (IosgramConfig.isRussian() == false) goto L6;
        String r1 = "ru";
    L7:
        String r0 = IosgramHttp.getString("https://itunes.apple.com/lookup?id=" + r11.collectionId + "&entity=song&country=" + r1, 8000, 524288);     // Catch: Throwable -> L24
        if (TextUtils.isEmpty(r0) == true) goto L22;
        JSONArray r2 = new JSONObject(r0).optJSONArray("results");     // Catch: Throwable -> L24
        if (r2 == null) goto L22;
        int r4 = 0;
    L13:
        if (r4 >= r2.length()) goto L22;
        JSONObject r5 = r2.optJSONObject(r4);     // Catch: Throwable -> L24
        if (r5 == null) goto L21;
        if ("track".equals(r5.optString("wrapperType")) == false) goto L21;
        String r6 = r5.optString("trackName", "");     // Catch: Throwable -> L24
        String r7 = r5.optString("artistName", r11.artist);     // Catch: Throwable -> L24
        int r8 = r5.optInt("trackNumber", r3.size() + 1);     // Catch: Throwable -> L24
        if (TextUtils.isEmpty(r6) == true) goto L21;
        r3.add(new String[]{r8 + ". " + r6, r7, r6});     // Catch: Throwable -> L24
    L21:
        r4 = r4 + 1;
        goto L13
    L6:
        r1 = "us";
    L22:
        AndroidUtilities.runOnUIThread(new IosgramMusicBots$$ExternalSyntheticLambda30(r12, r3, r13, r14, r15, r16, r17, r18, r19));
    }

    static /* synthetic */ void lambda$showRemoteAlbumSheet$33(LinearLayout r12, ArrayList r13, TextView r14, int r15, Context r16, int r17, int r18, final BottomSheet r19, final Utilities.Callback r20) {
        r12.removeAllViews();
        if (r13.isEmpty() == false) goto L6;
        r14.setText(IosgramConfig.t("Список треков недоступен офлайн — нажмите кнопку выше для поиска.", "Tracklist offline — tap above to search."));
        r12.addView(r14);
        return;
    L6:
        IosgramMusicLibrary r0 = IosgramMusicLibrary.get(r15);
        Iterator r1 = r13.iterator();
    L8:
        if (r1.hasNext() == false) goto L29;
        String[] r2 = (String[]) r1.next();
        final String r10 = r2[2];
        final String r9 = r2[1];
        Iterator<IosgramMusicLibrary.Track> r4 = r0.songs().iterator();
    L11:
        if (r4.hasNext() == false) goto L19;
        IosgramMusicLibrary.Track r5 = r4.next();
        if (r5.title == null) goto L11;
        if (r5.title.equalsIgnoreCase(r10) == false) goto L11;
        if (r5.artistOrUnknown().toLowerCase(Locale.ROOT).contains(r9.toLowerCase(Locale.ROOT)) == false) goto L11;
    L20:
        final IosgramMusicLibrary.Track r7 = r5;
        if (r7 == null) goto L23;
        String r6 = IosgramConfig.t("В медиатеке", "In Library");
    L24:
        String r3 = r2[0];
        if (r7 == null) goto L27;
        int r11 = IosColors.accent();
    L28:
        View.OnClickListener r8 = new IosgramMusicBots$$ExternalSyntheticLambda11(r19, r7, r20, r9, r10);
        String r21 = r6;
        addSheetTrackRow(r16, r12, r3, r21, r17, r11, r8);
        goto L8
    L27:
        r11 = r18;
        goto L28
    L23:
        r6 = r9;
        goto L24
    L19:
        r5 = null;
        goto L20
    }

    static /* synthetic */ void lambda$showRemoteAlbumSheet$32(BottomSheet r0, IosgramMusicLibrary.Track r1, Utilities.Callback r2, String r3, String r4, View r5) {
        r0.dismiss();
        if (r1 != null) goto L5;
    L8:
        if (r2 == null) goto L11;
        r2.run(r3 + " " + r4);
        return;
    L11:
        return;
    L5:
        if (r1.mo() == null) goto L8;
        MessageObject r6 = r1.mo();
        ArrayList r7 = new ArrayList();
        r7.add(r6);
        MediaController.getInstance().iosgramSetPlaylist(r7, r6);
    }

    private static void addSheetTrackRow(Context r7, LinearLayout r8, String r9, String r10, int r11, int r12, View.OnClickListener r13) {
        LinearLayout r0 = new LinearLayout(r7);
        r0.setOrientation(1);
        r0.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(11.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(11.0f));
        r0.setBackground(Theme.getSelectorDrawable(false));
        r0.setOnClickListener(r13);
        TextView r14 = new TextView(r7);
        r14.setText(r9);
        r14.setTextColor(r11);
        IosFonts.textViewSetTypeface(r14, IosFonts.regular());
        IosFonts.textViewSetTextSize(r14, 1, 15.0f);
        r14.setSingleLine(true);
        r14.setEllipsize(TextUtils.TruncateAt.END);
        r0.addView(r14);
        TextView r15 = new TextView(r7);
        r15.setText(r10);
        r15.setTextColor(r12);
        IosFonts.textViewSetTypeface(r15, IosFonts.regular());
        IosFonts.textViewSetTextSize(r15, 1, 12.5f);
        r15.setSingleLine(true);
        r15.setEllipsize(TextUtils.TruncateAt.END);
        r0.addView(r15, LayoutHelper.createLinear(-1, -2, 0.0f, 2.0f, 0.0f, 0.0f));
        r8.addView(r0, LayoutHelper.createLinear(-1, -2));
    }

    public static void showSourcesSheet(BaseFragment r1, Runnable r2) {
        if (r1 != null) goto L4;
        return;
    L4:
        r1.presentFragment(new IosgramMusicSourcesActivity(r2));
    }

    private static void showSourcesSheetLegacyUnused(BaseFragment r24, final Runnable r25) {
        if (r24 != null) goto L4;
        return;
    L4:
        if (r24.getParentActivity() == null) goto L12;
        final Activity r2 = r24.getParentActivity();
        if (Theme.isCurrentThemeDark() == false) goto L8;
        int r0 = -14935010;
        final int r4 = -7434605;
        int r3 = -1;
    L9:
        BottomSheet.Builder r8 = new BottomSheet.Builder(r2);
        ScrollView r9 = new ScrollView(r2);
        LinearLayout r5 = new LinearLayout(r2);
        r5.setOrientation(1);
        r5.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(24.0f));
        r9.addView(r5);
        TextView r10 = new TextView(r2);
        r10.setText(IosgramConfig.t("Источники поиска музыки (@боты)", "Music Search Sources (@bots)"));
        r10.setTextColor(r3);
        IosFonts.textViewSetTypeface(r10, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r10, 1, 19.0f);
        r5.addView(r10);
        TextView r11 = new TextView(r2);
        r11.setText(IosgramConfig.t("Добавьте @username ботов-парсеров музыки или музыкальных каналов. При поиске в «Моей музыке» iOSgram параллельно ищет песни и альбомы через inline-ботов, историю ботов, каналы и каталог альбомов.", "Add @username of music parser bots or music channels. Searching in My Music queries inline bots, bot history, channels, and albums in parallel."));
        r11.setTextColor(r4);
        IosFonts.textViewSetTypeface(r11, IosFonts.regular());
        IosFonts.textViewSetTextSize(r11, 1, 13.5f);
        r5.addView(r11, LayoutHelper.createLinear(-1, -2, 0.0f, 6.0f, 0.0f, 14.0f));
        FrameLayout r12 = new FrameLayout(r2);
        GradientDrawable r13 = new GradientDrawable();
        r13.setColor(r0);
        r13.setCornerRadius(AndroidUtilities.dp(14.0f));
        r12.setBackground(r13);
        r12.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f));
        TextView r7 = new TextView(r2);
        r7.setText(IosgramConfig.t("Искать альбомы наряду с песнями", "Search Albums Alongside Songs"));
        r7.setTextColor(r3);
        IosFonts.textViewSetTypeface(r7, IosFonts.regular());
        IosFonts.textViewSetTextSize(r7, 1, 15.5f);
        r12.addView(r7, LayoutHelper.createFrame(-1, -2.0f, 8388627, 0.0f, 0.0f, 56.0f, 0.0f));
        final View r14 = new Switch(r2);
        r14.setChecked(catalogAlbumSearchEnabled(), false);
        r12.addView(r14, LayoutHelper.createFrame(51, 31, 8388629));
        r12.setOnClickListener(new IosgramMusicBots$$ExternalSyntheticLambda17(r14, r25));
        r5.addView(r12, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 14.0f));
        TextView r15 = new TextView(r2);
        r15.setText(IosgramConfig.t("+ Добавить бота или канал (@username)", "+ Add Music Bot or Channel (@username)"));
        r15.setGravity(17);
        r15.setTextColor(-1);
        IosFonts.textViewSetTypeface(r15, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r15, 1, 15.0f);
        GradientDrawable r16 = new GradientDrawable();
        r16.setColor(IosColors.accent());
        r16.setCornerRadius(AndroidUtilities.dp(24.0f));
        r15.setBackground(r16);
        r15.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f));
        r5.addView(r15, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 14.0f));
        final LinearLayout r17 = new LinearLayout(r2);
        r17.setOrientation(1);
        GradientDrawable r18 = new GradientDrawable();
        r18.setColor(r0);
        r18.setCornerRadius(AndroidUtilities.dp(14.0f));
        r17.setBackground(r18);
        r5.addView(r17, LayoutHelper.createLinear(-1, -2));
        final Runnable[] r6 = new Runnable[1];
        final int r19 = r3;
        r6[0] = new IosgramMusicBots$$ExternalSyntheticLambda18(r17, r2, r4, r19, r25, r6);
        r6[0].run();
        r15.setOnClickListener(new IosgramMusicBots$$ExternalSyntheticLambda19(r2, r19, r4, r6, r25));
        r8.setCustomView(r9).show();
        return;
    L8:
        r4 = -9605774;
        r3 = -16777216;
        r0 = -1;
        goto L9
    }

    static /* synthetic */ void lambda$showSourcesSheetLegacyUnused$35(Switch r1, Runnable r2, View r3) {
        boolean r4 = !catalogAlbumSearchEnabled();
        setCatalogAlbumSearchEnabled(r4);
        r1.setChecked(r4, true);
        if (r2 == null) goto L6;
        r2.run();
        return;
    }

    static /* synthetic */ void lambda$showSourcesSheetLegacyUnused$38(LinearLayout r19, Context r20, int r21, int r22, final Runnable r23, final Runnable[] r24) {
        r19.removeAllViews();
        final ArrayList<Source> r3 = getSources();
        if (r3.isEmpty() == false) goto L6;
        TextView r2 = new TextView(r20);
        r2.setText(IosgramConfig.t("Свои боты пока не добавлены. Нажмите кнопку выше и укажите любого бота-парсера (например, @vkmusic_bot, @ymusicbot, @spotdlbot и т.д.).", "No custom bots added yet. Tap above to add any music parser bot (e.g. @vkmusic_bot, @ymusicbot, @spotdlbot)."));
        r2.setTextColor(r21);
        IosFonts.textViewSetTextSize(r2, 1, 13.5f);
        r2.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f));
        r19.addView(r2);
        return;
    L6:
        final int r7 = 0;
    L8:
        if (r7 >= r3.size()) goto L10;
        final Source r8 = r3.get(r7);
        LinearLayout r9 = new LinearLayout(r20);
        r9.setOrientation(0);
        r9.setGravity(16);
        r9.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(11.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(11.0f));
        TextView r10 = new TextView(r20);
        r10.setText("@" + r8.username);
        r10.setTextColor(r22);
        IosFonts.textViewSetTypeface(r10, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r10, 1, 15.5f);
        r9.addView(r10, LayoutHelper.createLinear(0, -2, 1.0f));
        final View r11 = new Switch(r20);
        r11.setChecked(r8.enabled, false);
        r11.setOnClickListener(new IosgramMusicBots$$ExternalSyntheticLambda22(r8, r3, r11, r23));
        r9.addView(r11, LayoutHelper.createLinear(51, 31, 0.0f, 0.0f, 10.0f, 0.0f));
        TextView r12 = new TextView(r20);
        r12.setText("✕");
        r12.setTextColor(-50384);
        IosFonts.textViewSetTypeface(r12, IosFonts.typefaceDefaultBold());
        IosFonts.textViewSetTextSize(r12, 1, 16.0f);
        r12.setPadding(AndroidUtilities.dp(8.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(4.0f));
        r12.setOnClickListener(new IosgramMusicBots$$ExternalSyntheticLambda33(r3, r7, r24, r23));
        r9.addView(r12);
        r19.addView(r9);
        r7 = r7 + 1;
        goto L8
    }

    static /* synthetic */ void lambda$showSourcesSheetLegacyUnused$36(Source r1, ArrayList r2, Switch r3, Runnable r4, View r5) {
        r1.enabled = !r1.enabled;
        saveSources(r2);
        r3.setChecked(r1.enabled, true);
        if (r4 == null) goto L6;
        r4.run();
        return;
    }

    static /* synthetic */ void lambda$showSourcesSheetLegacyUnused$37(ArrayList r0, int r1, Runnable[] r2, Runnable r3, View r4) {
        r0.remove(r1);
        saveSources(r0);
        r2[0].run();
        if (r3 == null) goto L6;
        r3.run();
        return;
    }

    static /* synthetic */ void lambda$showSourcesSheetLegacyUnused$40(Context r3, int r4, int r5, final Runnable[] r6, final Runnable r7, View r8) {
        final EditTextBoldCursor r9 = new EditTextBoldCursor(r3);
        r9.setHint("@vkmusic_bot");
        r9.setSingleLine(true);
        r9.setInputType(524289);
        r9.setTextColor(r4);
        r9.setHintTextColor(r5);
        IosFonts.textViewSetTextSize(r9, 1, 16.0f);
        FrameLayout r10 = new FrameLayout(r3);
        r10.setPadding(AndroidUtilities.dp(24.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(24.0f), AndroidUtilities.dp(4.0f));
        r10.addView(r9, LayoutHelper.createFrame(-1, -2.0f));
        new AlertDialog.Builder(r3).setTitle(IosgramConfig.t("Добавить источник музыки", "Add Music Source")).setMessage(IosgramConfig.t("Укажите @username или ссылку t.me/... бота-парсера музыки или музыкального канала:", "Enter @username or t.me/... link of a music parser bot or channel:")).setView(r10).setPositiveButton(IosgramConfig.t("Добавить", "Add"), new IosgramMusicBots$$ExternalSyntheticLambda31(r9, r6, r7)).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null).show();
    }

    static /* synthetic */ void lambda$showSourcesSheetLegacyUnused$39(EditTextBoldCursor r0, Runnable[] r1, Runnable r2, AlertDialog r3, int r4) {
        if (addSource(r0.getText().toString()) == false) goto L8;
        r1[0].run();
        if (r2 == null) goto L9;
        r2.run();
        return;
    L9:
        return;
    }
}
