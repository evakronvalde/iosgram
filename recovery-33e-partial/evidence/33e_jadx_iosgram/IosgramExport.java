package org.telegram.ui.iosgram;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC$TL_error;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramExport {
    public static final int FORMAT_HTML = 1;
    public static final int FORMAT_MD = 3;
    public static final int FORMAT_PDF = 2;
    public static final int FORMAT_TXT = 0;
    public static final int FORMAT_ZIP = 4;
    public static final String KEY_OPENED = "export_opened";
    private static final String KEY_OPTIONS = "export_options";
    public static final int KIND_CONTACT = 10;
    public static final int KIND_FILE = 6;
    public static final int KIND_GEO = 9;
    public static final int KIND_GIF = 8;
    public static final int KIND_MUSIC = 5;
    public static final int KIND_NONE = 0;
    public static final int KIND_OTHER = 12;
    public static final int KIND_PHOTO = 1;
    public static final int KIND_POLL = 11;
    public static final int KIND_ROUND = 4;
    public static final int KIND_STICKER = 7;
    public static final int KIND_VIDEO = 2;
    public static final int KIND_VOICE = 3;
    public static final long MAX_DOCS_TOTAL = 157286400;
    public static final long MAX_FILE = 20971520;
    public static final long MAX_VOICE = 8388608;
    public static final int MEDIA_INLINE = 0;
    public static final int MEDIA_NAMES = 1;
    public static final int MEDIA_NONE = 2;
    public static final int STAGE_DOCS = 3;
    public static final int STAGE_LOAD = 0;
    public static final int STAGE_PHOTOS = 1;
    public static final int STAGE_WRITE = 2;
    private static DispatchQueue queue;
    public final int account;
    public final HashMap<Integer, Entry> byId;
    private volatile boolean cancelled;
    public boolean channel;
    public TLRPC.Chat chat;
    private final HashMap<Long, TLRPC.Chat> chats;
    public final long dialogId;
    public final boolean encrypted;
    public final ArrayList<Entry> entries;
    public boolean group;
    public final Options options;
    public final ArrayList<TLRPC.Message> rawKept;
    public final long selfId;
    public IosgramDialogStats.Result stats;
    public Summary summary;
    public String title;
    public TLRPC.User user;
    private final HashMap<Long, TLRPC.User> users;

    public static class Entry {
        public int date;
        public TLRPC.Document doc;
        public File docFile;
        public String docMime;
        public String docName;
        public boolean edited;
        public ArrayList<TLRPC.MessageEntity> entities;
        public String forwardName;
        public long groupedId;
        public int id;
        public int kind;
        public String linkDescription;
        public String linkSite;
        public String linkTitle;
        public String linkUrl;
        public String mediaLabel;
        public String mediaUrl;
        public boolean out;
        public MessageObject parent;
        public TLRPC.Photo photo;
        public File photoFile;
        public TLRPC.PhotoSize photoSize;
        public ArrayList<String> pollOptions;
        public int replyId;
        public String replyName;
        public long replySenderId;
        public String replyText;
        public String sender;
        public long senderId;
        public boolean service;
        public String serviceText;
        public String text;

        public Entry() {
        }
    }

    public static class Options {
        public int dateFrom;
        public int dateTo;
        public boolean emoji;
        public int format;
        public boolean ids;
        public boolean inFiles;
        public boolean inStickers;
        public boolean inVoice;
        public boolean incoming;
        public int limit;
        public boolean links;
        public int media;
        public boolean outgoing;
        public boolean service;
        public int splitBy;
        public boolean stats;
        public boolean time;

        public Options() {
            this.format = 1;
            this.incoming = true;
            this.outgoing = true;
            this.service = true;
            this.media = 0;
            this.links = true;
            this.emoji = true;
            this.time = true;
            this.ids = false;
            this.inStickers = true;
            this.inVoice = false;
            this.inFiles = false;
        }

        public static Options load() {
            Options r0 = new Options();
            JSONObject r1 = new JSONObject(IosgramConfig.prefs().getString("export_options", "{}"));     // Catch: Throwable -> L9
            r0.format = clamp(r1.optInt("f", r0.format), 0, 4);     // Catch: Throwable -> L9
            r0.incoming = r1.optBoolean("in", true);     // Catch: Throwable -> L9
            r0.outgoing = r1.optBoolean("out", true);     // Catch: Throwable -> L9
            r0.service = r1.optBoolean("svc", true);     // Catch: Throwable -> L9
            r0.media = clamp(r1.optInt("m", r0.media), 0, 2);     // Catch: Throwable -> L9
            r0.links = r1.optBoolean("l", true);     // Catch: Throwable -> L9
            r0.emoji = r1.optBoolean("e", true);     // Catch: Throwable -> L9
            r0.time = r1.optBoolean("t", true);     // Catch: Throwable -> L9
            r0.ids = r1.optBoolean("id", false);     // Catch: Throwable -> L9
            r0.limit = Math.max(0, r1.optInt("lim", 0));     // Catch: Throwable -> L9
            r0.splitBy = Math.max(0, r1.optInt("split", 0));     // Catch: Throwable -> L9
            r0.stats = r1.optBoolean("st", false);     // Catch: Throwable -> L9
            r0.inStickers = r1.optBoolean("is", true);     // Catch: Throwable -> L9
            r0.inVoice = r1.optBoolean("iv", false);     // Catch: Throwable -> L9
            r0.inFiles = r1.optBoolean("if", false);     // Catch: Throwable -> L9
            if (r0.incoming == true) goto L8;
            if (r0.outgoing == true) goto L8;
            r0.outgoing = true;     // Catch: Throwable -> L9
            r0.incoming = true;     // Catch: Throwable -> L9
        L8:
            return r0;
        }

        public void save() {
            JSONObject r0 = new JSONObject();     // Catch: Throwable -> L4
            r0.put("f", this.format);     // Catch: Throwable -> L4
            r0.put("in", this.incoming);     // Catch: Throwable -> L4
            r0.put("out", this.outgoing);     // Catch: Throwable -> L4
            r0.put("svc", this.service);     // Catch: Throwable -> L4
            r0.put("m", this.media);     // Catch: Throwable -> L4
            r0.put("l", this.links);     // Catch: Throwable -> L4
            r0.put("e", this.emoji);     // Catch: Throwable -> L4
            r0.put("t", this.time);     // Catch: Throwable -> L4
            r0.put("id", this.ids);     // Catch: Throwable -> L4
            r0.put("lim", this.limit);     // Catch: Throwable -> L4
            r0.put("split", this.splitBy);     // Catch: Throwable -> L4
            r0.put("st", this.stats);     // Catch: Throwable -> L4
            r0.put("is", this.inStickers);     // Catch: Throwable -> L4
            r0.put("iv", this.inVoice);     // Catch: Throwable -> L4
            r0.put("if", this.inFiles);     // Catch: Throwable -> L4
            IosgramConfig.prefs().edit().putString("export_options", r0.toString()).apply();     // Catch: Throwable -> L4
            return;
        L4:
            th = move-exception;
            FileLog.e(th);
        }

        private static int clamp(int r0, int r1, int r2) {
            return Math.max(r1, Math.min(r2, r0));
        }
    }

    public interface Progress {
        void onProgress(int r1, int r2, int r3);
    }

    public static class Summary {
        public int firstDate;
        public int lastDate;
        public int messages;
        public int otherMedia;
        public final ArrayList<int[]> parts;
        public int photos;
        public int service;
        public final ArrayList<Long> sizes;

        public Summary() {
            this.parts = new ArrayList();
            this.sizes = new ArrayList();
        }
    }

    /* JADX INFO: renamed from: $r8$lambda$COW8Y5vtOh6j1VdmD-z8P5oPOjs, reason: not valid java name */
    public static /* synthetic */ void m3737$r8$lambda$COW8Y5vtOh6j1VdmDz8P5oPOjs(IosgramExport r0, TLRPC.messages_Messages r1) {
        r0.lambda$readServer$2(r1);
    }

    public static /* synthetic */ void $r8$lambda$TDLyuJloDB2g1Yj7770KLP0CRoQ(IosgramExport r0, MessagesStorage r1, ArrayList r2, CountDownLatch r3) {
        r0.lambda$readLocal$4(r1, r2, r3);
    }

    public static boolean isHtmlLike(int r2) {
        if (r2 != 1) goto L5;
    L8:
        return true;
    L5:
        if (r2 == 4) goto L8;
        return false;
    }

    public static boolean isText(int r1) {
        if (r1 != 0) goto L4;
        return true;
    L4:
        if (r1 == 3) goto L9;
        return false;
    L9:
        return true;
    }

    public static boolean wasOpened() {
        return IosgramConfig.prefs().getBoolean("export_opened", false);
    }

    public static synchronized DispatchQueue queue() {
        monitor-enter(IosgramExport.class);
        DispatchQueue r1 = queue;     // Catch: Throwable -> L11
        if (r1 != null) goto L7;
        r1 = new DispatchQueue("iosgramExport");     // Catch: Throwable -> L11
        queue = r1;     // Catch: Throwable -> L11
    L7:
        monitor-exit(IosgramExport.class);
        return r1;
    L11:
        th = move-exception;
        throw th;
    }

    public IosgramExport(int r6, long r7, Options r9) {
        this.entries = new ArrayList();
        this.byId = new HashMap();
        this.rawKept = new ArrayList();
        HashMap<Long, TLRPC.User> r0 = new HashMap();
        this.users = r0;
        HashMap<Long, TLRPC.Chat> r1 = new HashMap();
        this.chats = r1;
        this.account = r6;
        this.dialogId = r7;
        this.options = r9;
        this.selfId = UserConfig.getInstance(r6).getClientUserId();
        boolean r10 = DialogObject.isEncryptedDialog(r7);
        this.encrypted = r10;
        MessagesController r2 = MessagesController.getInstance(r6);
        if (r10 == false) goto L10;
        TLRPC.EncryptedChat r8 = r2.getEncryptedChat(Integer.valueOf(DialogObject.getEncryptedChatId(r7)));
        if (r8 == null) goto L7;
        TLRPC.User r11 = r2.getUser(Long.valueOf(r8.user_id));
    L8:
        this.user = r11;
    L13:
        TLRPC.User r12 = this.user;
        if (r12 != null) goto L16;
        TLRPC.Chat r13 = this.chat;
        if (r13 == null) goto L23;
        this.title = r13.title;
        boolean r14 = ChatObject.isChannelAndNotMegaGroup(this.chat);
        this.channel = r14;
        this.group = !r14;
        r1.put(Long.valueOf(this.chat.id), this.chat);
    L24:
        TLRPC.User r5 = UserConfig.getInstance(r6).getCurrentUser();
        if (r5 == null) goto L28;
        r0.put(Long.valueOf(r5.id), r5);
        return;
    L28:
        return;
    L23:
        this.title = "Chat";
        goto L24
    L16:
        if (UserObject.isUserSelf(r12) == false) goto L18;
        String r15 = IosgramConfig.t("Избранное", "Saved Messages");
    L19:
        this.title = r15;
        r0.put(Long.valueOf(this.user.id), this.user);
        goto L24
    L18:
        r15 = UserObject.getUserName(this.user);
        goto L19
    L7:
        r11 = null;
        goto L8
    L10:
        if (r7 <= 0) goto L12;
        this.user = r2.getUser(Long.valueOf(r7));
        goto L13
    L12:
        this.chat = r2.getChat(Long.valueOf(-r7));
        goto L13
    }

    public void cancel() {
        this.cancelled = true;
    }

    public boolean isCancelled() {
        return this.cancelled;
    }

    public static boolean isProtected(int r2, long r3) {
        if (DialogObject.isEncryptedDialog(r3) == false) goto L8;
        return false;
    L8:
        return MessagesController.getInstance(r2).isPeerNoForwards(r3);
    L7:
        return false;
    }

    public void load(Progress r6) throws Exception {
        ArrayList<TLRPC.Message> r0 = new ArrayList();
        if (this.encrypted == false) goto L5;
        readLocal(r0, r6);
    L7:
        if (this.cancelled == true) goto L28;
        HashMap<Integer, TLRPC.Message> r7 = new HashMap();
        Iterator<TLRPC.Message> r1 = r0.iterator();
    L10:
        if (r1.hasNext() == false) goto L12;
        TLRPC.Message r2 = r1.next();
        r7.put(Integer.valueOf(r2.id), r2);
        goto L10
    L12:
        ArrayList r3 = new ArrayList();
        Iterator<TLRPC.Message> r4 = r0.iterator();
    L14:
        if (r4.hasNext() == false) goto L18;
        TLRPC.Message r5 = r4.next();
        if (pass(r5) == false) goto L14;
        r3.add(r5);
        goto L14
    L18:
        Collections.sort(r3, new IosgramExport$$ExternalSyntheticLambda3());
        if (this.options.limit > 0) goto L21;
    L23:
        Collections.reverse(r3);
        this.rawKept.clear();
        this.rawKept.addAll(r3);
        this.entries.clear();
        this.byId.clear();
        Iterator r8 = r3.iterator();
    L25:
        if (r8.hasNext() == false) goto L36;
        TLRPC.Message r9 = (TLRPC.Message) r8.next();
        if (this.cancelled == true) goto L64;
        Entry r10 = build(r9, r7);     // Catch: Throwable -> L33
        if (r10 == null) goto L25;
        this.entries.add(r10);     // Catch: Throwable -> L33
        this.byId.put(Integer.valueOf(r10.id), r10);     // Catch: Throwable -> L33
    L33:
        th = move-exception;
        FileLog.e(th);
        goto L25
    L64:
        return;
    L36:
        if (isHtmlLike(this.options.format) == true) goto L38;
    L45:
        this.summary = summarize();
        return;
    L38:
        if (this.options.stats == false) goto L45;
        if (canStats() == false) goto L45;
        this.stats = IosgramDialogStats.compute(this.account, this.dialogId, r3);     // Catch: Throwable -> L43
    L43:
        th = move-exception;
        FileLog.e(th);
        goto L45
    L21:
        if (r3.size() <= this.options.limit) goto L23;
        r3.subList(this.options.limit, r3.size()).clear();
        goto L23
    L28:
        return;
    L5:
        readServer(r0, r6);
        goto L7
    }

    static /* synthetic */ int lambda$load$0(TLRPC.Message r2, TLRPC.Message r3) {
        if (r2.date == r3.date) goto L7;
        int r4 = r3.date;
        int r5 = r2.date;
    L6:
        return Integer.compare(r4, r5);
    L7:
        r4 = r3.id;
        r5 = r2.id;
        goto L6
    }

    public boolean canStats() {
        TLRPC.User r0 = this.user;
        if (r0 != null) goto L5;
        return false;
    L5:
        if (UserObject.isUserSelf(r0) == true) goto L10;
        return true;
    L10:
        return false;
    }

    private boolean isOut(TLRPC.Message r8) {
        TLRPC.User r0 = this.user;
        if (r0 == null) goto L15;
        if (UserObject.isUserSelf(r0) == false) goto L15;
        if (r8.fwd_from != null) goto L9;
    L13:
        return true;
    L9:
        if (r8.fwd_from.from_id == null) goto L13;
        if (MessageObject.getPeerId(r8.fwd_from.from_id) == this.selfId) goto L13;
        return false;
    L15:
        if (r8.out == false) goto L17;
    L23:
        return true;
    L17:
        if (r8.from_id != null) goto L19;
    L22:
        return false;
    L19:
        if (r8.from_id.user_id != this.selfId) goto L22;
        if (r8.from_id.user_id != 0) goto L23;
        goto L22
    }

    private boolean pass(TLRPC.Message r4) {
        if (r4 != null) goto L5;
    L31:
        return false;
    L5:
        if ((r4 instanceof TLRPC.TL_messageEmpty) == true) goto L31;
        if ((r4 instanceof TLRPC.TL_messageService) == true) goto L9;
        boolean r1 = isOut(r4);
        Options r2 = this.options;
        if (r1 == false) goto L17;
        if (r2.outgoing == true) goto L20;
    L18:
        return false;
    L20:
        if (this.options.dateFrom <= 0) goto L25;
        if (r4.date >= this.options.dateFrom) goto L25;
        return false;
    L25:
        if (this.options.dateTo > 0) goto L27;
        return true;
    L27:
        if (r4.date < this.options.dateTo) goto L32;
        return false;
    L32:
        return true;
    L17:
        if (r2.incoming == true) goto L20;
    L9:
        if (this.options.service == true) goto L20;
        return false;
    }

    private void readServer(ArrayList<TLRPC.Message> r14, final Progress r15) throws Exception {
        TLRPC.InputPeer r0 = MessagesController.getInstance(this.account).getInputPeer(this.dialogId);
        if (r0 == null) goto L77;
        int r2 = 0;
        int r3 = 0;
        final int r4 = 0;
    L6:
        if (this.cancelled == true) goto L111;
        r2 = r2 + 1;
        if (r2 >= 5000) goto L112;
        TLRPC.TL_messages_getHistory r5 = new TLRPC.TL_messages_getHistory();
        r5.peer = r0;
        r5.offset_id = r3;
        if (r3 == 0) goto L12;
    L14:
        int r6 = 0;
    L15:
        r5.offset_date = r6;
        r5.limit = 100;
        final AtomicReference r7 = new AtomicReference();
        final CountDownLatch r8 = new CountDownLatch(1);
        int r9 = ConnectionsManager.getInstance(this.account).sendRequest(r5, new IosgramExport$$ExternalSyntheticLambda7(r7, r8));
    L17:
        if (r8.await(500, TimeUnit.MILLISECONDS) == true) goto L22;
        if (this.cancelled == false) goto L17;
        ConnectionsManager.getInstance(this.account).cancelRequest(r9, true);
        return;
    L22:
        Object r10 = r7.get();
        if ((r10 instanceof TLRPC$TL_error) == true) goto L24;
        if ((r10 instanceof TLRPC.messages_Messages) == false) goto L113;
        final TLRPC.messages_Messages r11 = (TLRPC.messages_Messages) r10;
        Iterator r12 = r11.users.iterator();
    L46:
        if (r12.hasNext() == false) goto L48;
        TLRPC.User r13 = (TLRPC.User) r12.next();
        this.users.put(Long.valueOf(r13.id), r13);
        goto L46
    L48:
        Iterator r16 = r11.chats.iterator();
    L50:
        if (r16.hasNext() == false) goto L52;
        TLRPC.Chat r17 = (TLRPC.Chat) r16.next();
        this.chats.put(Long.valueOf(r17.id), r17);
        goto L50
    L52:
        AndroidUtilities.runOnUIThread(new IosgramExport$$ExternalSyntheticLambda8(this, r11));
        if (r11.messages == null) goto L114;
        if (r11.messages.isEmpty() == true) goto L115;
        Iterator r18 = r11.messages.iterator();
        boolean r19 = false;
        int r20 = Integer.MAX_VALUE;
    L58:
        if (r18.hasNext() == false) goto L67;
        TLRPC.Message r110 = (TLRPC.Message) r18.next();
        r20 = Math.min(r20, r110.id);
        if (this.options.dateFrom > 0) goto L62;
    L64:
        r14.add(r110);
        if (pass(r110) == false) goto L58;
        r4 = r4 + 1;
        goto L58
    L62:
        if (r110.date >= this.options.dateFrom) goto L64;
        r19 = true;
        goto L64
    L67:
        AndroidUtilities.runOnUIThread(new IosgramExport$$ExternalSyntheticLambda9(r15, r4));
        if (r19 == true) goto L116;
        if (this.options.limit > 0) goto L72;
    L73:
        if (r20 == Integer.MAX_VALUE) goto L118;
        if (r20 <= 1) goto L119;
        if (r20 == r3) goto L120;
        Thread.sleep(120);
        r3 = r20;
        goto L6
    L120:
        return;
    L119:
        return;
    L118:
        return;
    L72:
        if (r4 < this.options.limit) goto L73;
        return;
    L116:
        return;
    L115:
        return;
    L114:
        return;
    L113:
        return;
    L24:
        String r21 = ((TLRPC$TL_error) r10).text;
        if (r21 == null) goto L40;
        if (r21.startsWith("FLOOD_WAIT_") == false) goto L40;
        int r22 = Integer.parseInt(r21.substring(11));     // Catch: Exception -> L31
    L32:
        int r23 = 0;
    L34:
        if (r23 >= (Math.min(120, r22 + 1) << 1)) goto L6;
        if (this.cancelled == true) goto L6;
        Thread.sleep(500);
        r23 = r23 + 1;
    L31:
        r22 = 5;
    L40:
        if (r14.isEmpty() == false) goto L109;
        readLocal(r14, r15);
        return;
    L109:
        return;
    L12:
        if (this.options.dateTo <= 0) goto L14;
        r6 = this.options.dateTo;
        goto L15
    L112:
        return;
    L111:
        return;
    }

    static /* synthetic */ void lambda$readServer$1(AtomicReference r0, CountDownLatch r1, TLObject r2, TLRPC$TL_error r3) {
        if (r3 == null) goto L4;
        r2 = r3;
    L4:
        r0.set(r2);
        r1.countDown();
    }

    private /* synthetic */ void lambda$readServer$2(TLRPC.messages_Messages r4) {
        MessagesController.getInstance(this.account).putUsers(r4.users, false);
        MessagesController.getInstance(this.account).putChats(r4.chats, false);
    }

    static /* synthetic */ void lambda$readServer$3(Progress r1, int r2) {
        r1.onProgress(r2, 0, 0);
    }

    private void readLocal(final ArrayList<TLRPC.Message> r5, final Progress r6) throws Exception {
        final MessagesStorage r0 = MessagesStorage.getInstance(this.account);
        final CountDownLatch r1 = new CountDownLatch(1);
        r0.getStorageQueue().postRunnable(new IosgramExport$$ExternalSyntheticLambda4(this, r0, r5, r1));
        r1.await();
        final int r4 = r5.size();
        AndroidUtilities.runOnUIThread(new IosgramExport$$ExternalSyntheticLambda5(r6, r4));
    }

    private /* synthetic */ void lambda$readLocal$4(MessagesStorage r7, ArrayList r8, CountDownLatch r9) {
        SQLiteCursor r0 = null;
        r0 = r7.getDatabase().queryFinalized(String.format(Locale.US, "SELECT data FROM messages_v2 WHERE uid = %d ORDER BY date DESC, mid DESC LIMIT 200000", new Object[]{Long.valueOf(this.dialogId)}), new Object[0]);     // Catch: Throwable -> L17
    L4:
        if (r0.next() == false) goto L15;
        if (this.cancelled == true) goto L15;
        NativeByteBuffer r10 = r0.byteBufferValue(0);     // Catch: Throwable -> L17
        if (r10 == null) goto L4;
        TLRPC.Message r1 = TLRPC.Message.TLdeserialize(r10, r10.readInt32(false), false);     // Catch: Throwable -> L17
        if (r1 == null) goto L13;
        r1.readAttachPath(r10, this.selfId);     // Catch: Throwable -> L17
        r1.dialog_id = this.dialogId;     // Catch: Throwable -> L17
        r8.add(r1);     // Catch: Throwable -> L17
    L13:
        r10.reuse();     // Catch: Throwable -> L17
    L15:
        if (r0 != null) goto L20;
    L21:
        r9.countDown();
        return;
    L20:
        r0.dispose();
    L17:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L23
        if (r0 == null) goto L21;
    L23:
        th = move-exception;
        if (r0 == null) goto L26;
        r0.dispose();
    L26:
        r9.countDown();
        throw th;
    }

    static /* synthetic */ void lambda$readLocal$5(Progress r1, int r2) {
        r1.onProgress(r2, 0, 0);
    }

    private TLRPC.User userOf(long r3) {
        TLRPC.User r0 = this.users.get(Long.valueOf(r3));
        if (r0 == null) goto L5;
        return r0;
    L5:
        return MessagesController.getInstance(this.account).getUser(Long.valueOf(r3));
    }

    private TLRPC.Chat chatOf(long r3) {
        TLRPC.Chat r0 = this.chats.get(Long.valueOf(r3));
        if (r0 == null) goto L5;
        return r0;
    L5:
        return MessagesController.getInstance(this.account).getChat(Long.valueOf(r3));
    }

    public String peerName(long r3) {
        if (r3 <= 0) goto L13;
        TLRPC.User r2 = userOf(r3);
        if (r2 != null) goto L7;
        return "";
    L7:
        if (UserObject.isDeleted(r2) == false) goto L11;
        return IosgramConfig.t("Удалённый аккаунт", "Deleted Account");
    L11:
        return ContactsController.formatName(r2.first_name, r2.last_name);
    L13:
        if (r3 >= 0) goto L18;
        TLRPC.Chat r4 = chatOf(-r3);
        if (r4 == null) goto L18;
        return r4.title;
    L18:
        return "";
    }

    private long senderId(TLRPC.Message r6) {
        if (r6.from_id == null) goto L8;
        long r3 = MessageObject.getPeerId(r6.from_id);
        if (r3 == 0) goto L8;
        return r3;
    L8:
        if (this.encrypted == false) goto L19;
        if (r6.out == true) goto L12;
        TLRPC.User r5 = this.user;
        if (r5 != null) goto L16;
        return 0;
    L16:
        return r5.id;
    L12:
        return this.selfId;
    L19:
        if (r6.peer_id == null) goto L23;
        return MessageObject.getPeerId(r6.peer_id);
    L23:
        return this.dialogId;
    }

    private Entry build(TLRPC.Message r12, HashMap<Integer, TLRPC.Message> r13) {
        Entry r0 = new Entry();
        r0.id = r12.id;
        r0.date = r12.date;
        r0.out = isOut(r12);
        r0.groupedId = r12.grouped_id;
        boolean r2 = true;
        String r3 = "";
        if ((r12 instanceof TLRPC.TL_messageService) == false) goto L16;
        r0.service = true;
        MessageObject r4 = new MessageObject(this.account, r12, this.users, this.chats, false, false);     // Catch: Throwable -> L11
        if (r4.messageText == null) goto L8;
        String r11 = r4.messageText.toString();     // Catch: Throwable -> L11
    L9:
        r0.serviceText = r11;     // Catch: Throwable -> L11
    L13:
        if (TextUtils.isEmpty(r0.serviceText) == false) goto L15;
        r0.serviceText = IosgramConfig.t("Служебное сообщение", "Service message");
    L15:
        return r0;
    L8:
        r11 = "";
    L11:
        r0.serviceText = "";
        goto L13
    L16:
        r0.senderId = senderId(r12);
        TLRPC.User r14 = this.user;
        if (r14 != null) goto L19;
    L25:
        r0.sender = peerName(r0.senderId);
        if (this.channel == false) goto L31;
        if (TextUtils.isEmpty(r12.post_author) == true) goto L31;
        r0.sender += " (" + r12.post_author + ")";
    L31:
        if (r12.message == null) goto L33;
        r3 = r12.message;
    L33:
        r0.text = r3;
        r0.entities = r12.entities;
        if (r12.edit_date != 0) goto L36;
    L37:
        r2 = false;
    L38:
        r0.edited = r2;
        if (r12.fwd_from == null) goto L56;
        TLRPC.User r15 = this.user;
        if (r15 == null) goto L45;
        if (UserObject.isUserSelf(r15) == true) goto L56;
    L45:
        if (r12.fwd_from.from_id == null) goto L47;
        String r16 = peerName(MessageObject.getPeerId(r12.fwd_from.from_id));
    L49:
        if (TextUtils.isEmpty(r16) == false) goto L52;
        r16 = r12.fwd_from.from_name;
    L52:
        if (TextUtils.isEmpty(r16) == false) goto L54;
        r16 = IosgramConfig.t("неизвестного", "unknown");
    L54:
        r0.forwardName = r16;
        goto L56
    L47:
        r16 = null;
    L56:
        if (r12.reply_to != null) goto L58;
    L79:
        fillMedia(r0, r12);
        return r0;
    L58:
        if (r12.reply_to.reply_to_msg_id == 0) goto L79;
        if (r12.reply_to.reply_to_peer_id != null) goto L62;
    L63:
        r0.replyId = r12.reply_to.reply_to_msg_id;
        TLRPC.Message r17 = r13.get(Integer.valueOf(r0.replyId));
        if (r17 == null) goto L70;
        r0.replyName = peerName(senderId(r17));
        r0.replySenderId = senderId(r17);
        if (TextUtils.isEmpty(r17.message) == true) goto L68;
        String r18 = r17.message;
    L69:
        r0.replyText = r18;
    L72:
        if (TextUtils.isEmpty(r12.reply_to.quote_text) == true) goto L75;
        r0.replyText = r12.reply_to.quote_text;
    L75:
        if (r0.replyText == null) goto L79;
        if (r0.replyText.length() <= 120) goto L79;
        r0.replyText = r0.replyText.substring(0, 120) + "…";
        goto L79
    L68:
        r18 = mediaShort(r17);
        goto L69
    L70:
        r0.replyName = IosgramConfig.t("Ответ", "Reply");
        r0.replyText = IosgramConfig.t("Сообщение", "Message");
        goto L72
    L62:
        if (MessageObject.getPeerId(r12.reply_to.reply_to_peer_id) != this.dialogId) goto L79;
    L36:
        if (r12.edit_hide == false) goto L38;
    L19:
        if (UserObject.isUserSelf(r14) == false) goto L25;
        if (r12.fwd_from == null) goto L25;
        if (r12.fwd_from.from_id == null) goto L25;
        r0.senderId = MessageObject.getPeerId(r12.fwd_from.from_id);
        goto L25
    }

    private static String duration(double r0) {
        return AndroidUtilities.formatShortDuration((int) Math.round(r0));
    }

    private String mediaShort(TLRPC.Message r2) {
        Entry r0 = new Entry();
        fillMedia(r0, r2);
        if (r0.mediaLabel == null) goto L7;
        return r0.mediaLabel;
    L7:
        return IosgramConfig.t("Сообщение", "Message");
    }

    private void fillMedia(Entry r11, TLRPC.Message r12) {
        TLRPC.TL_messageMediaPoll r10 = r12.media;
        if (r10 != null) goto L5;
        return;
    L5:
        if ((r10 instanceof TLRPC.TL_messageMediaEmpty) == false) goto L7;
        return;
    L7:
        if ((r10 instanceof TLRPC.TL_messageMediaPhoto) == false) goto L18;
        r11.kind = 1;
        if (((TLRPC.MessageMedia) r10).ttl_seconds == 0) goto L11;
        String r13 = "Исчезающее фото";
        String r0 = "Self-destructing photo";
    L12:
        r11.mediaLabel = IosgramConfig.t(r13, r0);
        if (((TLRPC.MessageMedia) r10).photo != null) goto L15;
        return;
    L15:
        if (((TLRPC.MessageMedia) r10).ttl_seconds != 0) goto L190;
        r11.photo = ((TLRPC.MessageMedia) r10).photo;
        r11.photoSize = FileLoader.getClosestPhotoSizeWithSize(((TLRPC.MessageMedia) r10).photo.sizes, 800);
        return;
    L190:
        return;
    L11:
        r13 = "Фото";
        r0 = "Photo";
        goto L12
    L18:
        String r6 = "";
        if ((r10 instanceof TLRPC.TL_messageMediaDocument) == false) goto L86;
        if (((TLRPC.MessageMedia) r10).document == null) goto L86;
        TLRPC.Document r14 = ((TLRPC.MessageMedia) r10).document;
        if (((TLRPC.MessageMedia) r10).ttl_seconds != 0) goto L25;
        r11.doc = r14;
    L25:
        double r7 = MessageObject.getDocumentDuration(r14);
        if (MessageObject.isStickerDocument(r14) == false) goto L28;
    L72:
        r11.kind = 7;
        Iterator r15 = r14.attributes.iterator();
        String r16 = "";
    L74:
        if (r15.hasNext() == false) goto L80;
        TLRPC.DocumentAttribute r1 = (TLRPC.DocumentAttribute) r15.next();
        if ((r1 instanceof TLRPC.TL_documentAttributeSticker) == false) goto L74;
        if (r1.alt == null) goto L74;
        r16 = r1.alt;
        goto L74
    L80:
        StringBuilder r17 = new StringBuilder();
        r17.append(IosgramConfig.t("Стикер", "Sticker"));
        if (r16.isEmpty() == true) goto L83;
        r6 = " " + r16;
    L83:
        r17.append(r6);
        r11.mediaLabel = r17.toString();
        return;
    L28:
        if (MessageObject.isAnimatedStickerDocument(r14, true) == true) goto L72;
        if (MessageObject.isVideoStickerDocument(r14) == true) goto L72;
        if (MessageObject.isRoundVideoDocument(r14) == false) goto L36;
        r11.kind = 4;
        r11.mediaLabel = IosgramConfig.t("Видеосообщение", "Video message") + " (" + duration(r7) + ")";
        return;
    L36:
        if (MessageObject.isVoiceDocument(r14) == false) goto L40;
        r11.kind = 3;
        r11.mediaLabel = IosgramConfig.t("Голосовое сообщение", "Voice message") + " (" + duration(r7) + ")";
        return;
    L40:
        if (MessageObject.isMusicDocument(r14) == false) goto L63;
        r11.kind = 5;
        Iterator r18 = r14.attributes.iterator();
        String r2 = "";
        String r3 = r2;
    L43:
        if (r18.hasNext() == false) goto L55;
        TLRPC.DocumentAttribute r4 = (TLRPC.DocumentAttribute) r18.next();
        if ((r4 instanceof TLRPC.TL_documentAttributeAudio) == false) goto L43;
        if (r4.performer != null) goto L49;
        r3 = "";
    L51:
        if (r4.title == null) goto L52;
        r2 = r4.title;
        goto L43
    L52:
        r2 = "";
        goto L43
    L49:
        r3 = r4.performer;
        goto L51
    L55:
        if (r2.isEmpty() == false) goto L57;
        r2 = FileLoader.getDocumentFileName(r14);
    L57:
        StringBuilder r19 = new StringBuilder();
        r19.append(IosgramConfig.t("Музыка", "Music"));
        r19.append(": ");
        if (r3.isEmpty() == true) goto L60;
        r6 = r3 + " — ";
    L60:
        r19.append(r6);
        r19.append(r2);
        r19.append(" (");
        r19.append(duration(r7));
        r19.append(")");
        r11.mediaLabel = r19.toString();
        return;
    L63:
        if (MessageObject.isGifDocument(r14) == false) goto L67;
        r11.kind = 8;
        r11.mediaLabel = "GIF";
        return;
    L67:
        if (MessageObject.isVideoDocument(r14) == false) goto L70;
        r11.kind = 2;
        r11.mediaLabel = IosgramConfig.t("Видео", "Video") + " (" + duration(r7) + ", " + AndroidUtilities.formatFileSize(r14.size) + ")";
        return;
    L70:
        r11.kind = 6;
        r11.mediaLabel = IosgramConfig.t("Файл", "File") + ": " + FileLoader.getDocumentFileName(r14) + " (" + AndroidUtilities.formatFileSize(r14.size) + ")";
        return;
    L86:
        if ((r10 instanceof TLRPC.TL_messageMediaGeo) == false) goto L88;
    L154:
        r11.kind = 9;
        if ((r10 instanceof TLRPC.TL_messageMediaGeoLive) == false) goto L157;
        String r110 = "Геопозиция в реальном времени";
        String r5 = "Live location";
    L158:
        String r111 = IosgramConfig.t(r110, r5);
        if ((r10 instanceof TLRPC.TL_messageMediaVenue) == true) goto L161;
    L163:
        r11.mediaLabel = r111;
        if (((TLRPC.MessageMedia) r10).geo != null) goto L166;
        return;
    L166:
        if ((((TLRPC.MessageMedia) r10).geo instanceof TLRPC.TL_geoPointEmpty) == true) goto L194;
        r11.mediaUrl = String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", new Object[]{Double.valueOf(((TLRPC.MessageMedia) r10).geo.lat), Double.valueOf(((TLRPC.MessageMedia) r10).geo._long)});
        return;
    L194:
        return;
    L161:
        if (TextUtils.isEmpty(((TLRPC.MessageMedia) r10).title) == true) goto L163;
        r111 = r111 + ": " + ((TLRPC.MessageMedia) r10).title;
        goto L163
    L157:
        r110 = "Геопозиция";
        r5 = "Location";
        goto L158
    L88:
        if ((r10 instanceof TLRPC.TL_messageMediaGeoLive) == true) goto L154;
        if ((r10 instanceof TLRPC.TL_messageMediaVenue) == true) goto L154;
        if ((r10 instanceof TLRPC.TL_messageMediaContact) == false) goto L99;
        r11.kind = 10;
        StringBuilder r112 = new StringBuilder();
        r112.append(IosgramConfig.t("Контакт", "Contact"));
        r112.append(": ");
        r112.append(ContactsController.formatName(((TLRPC.MessageMedia) r10).first_name, ((TLRPC.MessageMedia) r10).last_name));
        if (TextUtils.isEmpty(((TLRPC.MessageMedia) r10).phone_number) == true) goto L96;
        r6 = ", " + ((TLRPC.MessageMedia) r10).phone_number;
    L96:
        r112.append(r6);
        r11.mediaLabel = r112.toString();
        return;
    L99:
        if ((r10 instanceof TLRPC.TL_messageMediaPoll) == false) goto L123;
        TLRPC.TL_messageMediaPoll r113 = r10;
        r11.kind = 11;
        if (r113.poll != null) goto L103;
    L105:
        String r114 = "";
    L106:
        StringBuilder r8 = new StringBuilder();
        if (r113.poll != null) goto L109;
    L111:
        String r9 = "Опрос";
        String r20 = "Poll";
    L112:
        r8.append(IosgramConfig.t(r9, r20));
        r8.append(": ");
        r8.append(r114);
        r11.mediaLabel = r8.toString();
        r11.pollOptions = new ArrayList();
        if (r113.poll == null) goto L191;
        Iterator r115 = r113.poll.answers.iterator();
    L116:
        if (r115.hasNext() == false) goto L195;
        TLRPC.PollAnswer r116 = (TLRPC.PollAnswer) r115.next();
        ArrayList<String> r21 = r11.pollOptions;
        if (r116.text == null) goto L120;
        String r117 = r116.text.text;
    L121:
        r21.add(r117);
        goto L116
    L120:
        r117 = "";
        goto L121
    L195:
        return;
    L191:
        return;
    L109:
        if (r113.poll.quiz == false) goto L111;
        r9 = "Викторина";
        r20 = "Quiz";
        goto L112
    L103:
        if (r113.poll.question == null) goto L105;
        r114 = r113.poll.question.text;
        goto L106
    L123:
        if ((r10 instanceof TLRPC.TL_messageMediaDice) == false) goto L127;
        r11.kind = 12;
        TLRPC.TL_messageMediaDice r118 = (TLRPC.TL_messageMediaDice) r10;
        r11.mediaLabel = r118.emoticon + " (" + r118.value + ")";
        return;
    L127:
        if ((r10 instanceof TLRPC.TL_messageMediaWebPage) == false) goto L133;
        TLRPC.WebPage r119 = ((TLRPC.MessageMedia) r10).webpage;
        if ((r119 instanceof TLRPC.TL_webPage) == false) goto L192;
        r11.linkUrl = r119.url;
        r11.linkSite = r119.site_name;
        r11.linkTitle = r119.title;
        r11.linkDescription = r119.description;
        return;
    L192:
        return;
    L133:
        if ((r10 instanceof TLRPC.TL_messageMediaGame) == false) goto L142;
        r11.kind = 12;
        StringBuilder r120 = new StringBuilder();
        r120.append(IosgramConfig.t("Игра", "Game"));
        if (((TLRPC.MessageMedia) r10).game != null) goto L137;
    L139:
        r120.append(r6);
        r11.mediaLabel = r120.toString();
        return;
    L137:
        if (((TLRPC.MessageMedia) r10).game.title == null) goto L139;
        r6 = ": " + ((TLRPC.MessageMedia) r10).game.title;
        goto L139
    L142:
        if ((r10 instanceof TLRPC.TL_messageMediaInvoice) == false) goto L149;
        r11.kind = 12;
        StringBuilder r121 = new StringBuilder();
        r121.append(IosgramConfig.t("Счёт", "Invoice"));
        if (TextUtils.isEmpty(((TLRPC.MessageMedia) r10).title) == true) goto L146;
        r6 = ": " + ((TLRPC.MessageMedia) r10).title;
    L146:
        r121.append(r6);
        r11.mediaLabel = r121.toString();
        return;
    L149:
        if ((r10 instanceof TLRPC.TL_messageMediaStory) == false) goto L152;
        r11.kind = 12;
        r11.mediaLabel = IosgramConfig.t("История", "Story");
        return;
    L152:
        r11.kind = 12;
        r11.mediaLabel = IosgramConfig.t("Вложение", "Attachment");
    }

    private Summary summarize() {
        Summary r0 = new Summary();
        r0.messages = this.entries.size();
        Iterator<Entry> r1 = this.entries.iterator();
    L4:
        if (r1.hasNext() == false) goto L15;
        Entry r2 = r1.next();
        if (r2.service == true) goto L7;
        if (r2.kind == 1) goto L10;
        if (r2.kind == 0) goto L4;
        r0.otherMedia++;
        goto L4
    L10:
        r0.photos++;
        goto L4
    L7:
        r0.service++;
        goto L4
    L15:
        if (this.entries.isEmpty() == true) goto L17;
        r0.firstDate = this.entries.get(0).date;
        ArrayList<Entry> r3 = this.entries;
        r0.lastDate = r3.get(r3.size() - 1).date;
    L17:
        int r4 = this.entries.size();
        if (this.options.splitBy <= 0) goto L20;
        int r5 = this.options.splitBy;
    L21:
        int r6 = 0;
    L23:
        if (r6 >= Math.max(1, r4)) goto L31;
        int r7 = r6 + r5;
        int r8 = Math.min(r4, r7);
        r0.parts.add(new int[]{r6, r8});
        ArrayList<Long> r9 = r0.sizes;
        if (r0.parts.size() != 1) goto L27;
        boolean r10 = true;
    L28:
        r9.add(Long.valueOf(estimate(r6, r8, r10)));
        if (r4 == 0) goto L31;
        r6 = r7;
        goto L23
    L27:
        r10 = false;
    L31:
        return r0;
    L20:
        r5 = Math.max(1, r4);
        goto L21
    }

    private long estimate(int r18, int r19, boolean r20) {
        int r2 = 0;
        if (this.options.media == 0) goto L5;
    L7:
        boolean r1 = false;
    L8:
        int r4 = this.options.format;
        if (r4 == 0) goto L19;
        if (r4 == 2) goto L18;
        if (r4 == 3) goto L17;
        if (r20 == true) goto L14;
    L16:
        long r7 = 146000 + r2;
    L20:
        int r3 = r18;
    L21:
        if (r3 >= r19) goto L55;
        Entry r9 = this.entries.get(r3);
        long r10 = (((utf8(r9.text) + utf8(r9.serviceText)) + utf8(r9.mediaLabel)) + utf8(r9.replyText)) + utf8(r9.linkTitle);
        int r12 = this.options.format;
        long r13 = 0;
        if (r12 == 0) goto L40;
        double r11 = r10;
        if (r12 == 2) goto L38;
        if (r12 == 3) goto L30;
        long r14 = ((long) (r11 * 1.1d)) + 230;
        if (r9.entities == null) goto L43;
        long r15 = r9.entities.size();
        long r16 = 24;
    L37:
        r13 = r15 * r16;
    L43:
        long r17 = r14 + r13;
    L39:
        r7 = r7 + r17;
        if (r1 == false) goto L54;
        if (r9.kind != 1) goto L54;
        if (r9.photoSize == null) goto L54;
        if (this.options.format != 2) goto L52;
        long r21 = 160000;
    L53:
        r7 = r7 + r21;
        goto L54
    L52:
        r21 = 95000;
    L54:
        r3 = r3 + 1;
        goto L21
    L30:
        long r110 = ((long) (r11 * 1.05d)) + 40;
        if (r9.sender == null) goto L33;
        long r111 = utf8(r9.sender);
    L34:
        r14 = r110 + r111;
        if (r9.entities == null) goto L43;
        r15 = r9.entities.size();
        r16 = 6;
        goto L37
    L33:
        r111 = 0;
        goto L34
    L38:
        r17 = ((long) (r11 * 1.6d)) + 260;
        goto L39
    L40:
        r14 = r10 + 28;
        if (r9.sender == null) goto L43;
        r13 = utf8(r9.sender);
        goto L43
    L55:
        return r7;
    L14:
        if (this.stats == null) goto L16;
        r2 = 14000;
        goto L16
    L17:
        r7 = 600;
        goto L20
    L18:
        r7 = 6000;
        goto L20
    L19:
        r7 = 300;
        goto L20
    L5:
        if (isText(this.options.format) == true) goto L7;
        r1 = true;
        goto L8
    }

    private static long utf8(String r7) {
        long r0 = 0;
        if (r7 != null) goto L5;
        return 0;
    L5:
        int r2 = 0;
    L7:
        if (r2 >= r7.length()) goto L18;
        char r3 = r7.charAt(r2);
        if (r3 >= 128) goto L12;
        long r4 = 1;
    L17:
        r0 = r0 + r4;
        r2 = r2 + 1;
        goto L7
    L12:
        if (r3 >= 2048) goto L14;
    L15:
        r4 = 2;
        goto L17
    L14:
        if (Character.isSurrogate(r3) == true) goto L15;
        r4 = 3;
        goto L17
    L18:
        return r0;
    }

    public void resolvePhotos(final Progress r7) throws Exception {
        if (this.options.media == 0) goto L5;
        return;
    L5:
        if (isText(this.options.format) == true) goto L32;
        ArrayList r0 = new ArrayList();
        Iterator<Entry> r1 = this.entries.iterator();
    L8:
        if (r1.hasNext() == false) goto L14;
        Entry r2 = r1.next();
        if (r2.kind != 1) goto L8;
        if (r2.photoSize == null) goto L8;
        r0.add(r2);
        goto L8
    L14:
        Iterator r3 = r0.iterator();
        final int r4 = 0;
    L16:
        if (r3.hasNext() == false) goto L20;
        Entry r5 = (Entry) r3.next();
        if (this.cancelled == true) goto L33;
        r5.photoFile = findOrLoad(r5);
        r4 = r4 + 1;
        final int r6 = r0.size();
        AndroidUtilities.runOnUIThread(new IosgramExport$$ExternalSyntheticLambda6(r7, r4, r6));
        goto L16
    L33:
        return;
    L20:
        resolveDocs(r7);
        return;
    }

    static /* synthetic */ void lambda$resolvePhotos$6(Progress r1, int r2, int r3) {
        r1.onProgress(r2, r3, 1);
    }

    private void resolveDocs(final Progress r12) throws Exception {
        if (isHtmlLike(this.options.format) == false) goto L47;
        ArrayList r0 = new ArrayList();
        Iterator<Entry> r1 = this.entries.iterator();
        long r2 = 157286400;
    L6:
        if (r1.hasNext() == false) goto L35;
        Entry r4 = r1.next();
        if (r4.doc == null) goto L6;
        if (r4.kind != 7) goto L14;
        if (this.options.inStickers == false) goto L14;
    L30:
        if (r4.kind == 7) goto L34;
        if ((r2 - r4.doc.size) < 0) goto L6;
        r2 = r2 - r4.doc.size;
    L34:
        r0.add(r4);
    L14:
        if (r4.kind == 3) goto L18;
        if (r4.kind == 4) goto L18;
    L22:
        if (r4.kind == 6) goto L26;
        if (r4.kind != 5) goto L6;
    L26:
        if (this.options.inFiles == false) goto L6;
        if (r4.doc.size > 20971520) goto L6;
    L18:
        if (this.options.inVoice == false) goto L22;
        if (r4.doc.size <= 8388608) goto L30;
    L35:
        Iterator r3 = r0.iterator();
        final int r5 = 0;
    L37:
        if (r3.hasNext() == false) goto L71;
        Entry r6 = (Entry) r3.next();
        if (this.cancelled == true) goto L72;
        loadDoc(r6);     // Catch: Throwable -> L42 InterruptedException -> L45
    L44:
        r5 = r5 + 1;
        final int r7 = r0.size();
        AndroidUtilities.runOnUIThread(new IosgramExport$$ExternalSyntheticLambda1(r12, r5, r7));
    L45:
        e = move-exception;
        throw e;
    L42:
        th = move-exception;
        FileLog.e(th);
        goto L44
    L72:
        return;
    L71:
        return;
    }

    static /* synthetic */ void lambda$resolveDocs$7(Progress r1, int r2, int r3) {
        r1.onProgress(r2, r3, 3);
    }

    private void loadDoc(Entry r13) throws InterruptedException {
        final FileLoader r0 = FileLoader.getInstance(this.account);
        final TLRPC.Document r1 = r13.doc;
        r13.docName = FileLoader.getDocumentFileName(r1);
        TLRPC.Message r2 = findMessage(r13.id);
        int r3 = 0;
        if (r2 == null) goto L5;
        final MessageObject r4 = new MessageObject(this.account, r2, false, false);
    L7:
        if (r13.kind == 7) goto L9;
    L11:
        boolean r5 = false;
    L13:
        if (r13.kind != 7) goto L40;
        if (r5 == true) goto L40;
        TLRPC.PhotoSize r6 = FileLoader.getClosestPhotoSizeWithSize(r1.thumbs, 320);
        if (r6 != null) goto L18;
        return;
    L18:
        if ((r6 instanceof TLRPC.TL_photoStrippedSize) == true) goto L86;
        File r7 = r0.getPathToAttach(r6, true);
        if (r7 != null) goto L22;
    L23:
        final ImageLocation r8 = ImageLocation.getForDocument(r6, r1);
        if (r8 != null) goto L26;
        return;
    L26:
        if (this.encrypted == true) goto L88;
        AndroidUtilities.runOnUIThread(new IosgramExport$$ExternalSyntheticLambda0(r0, r8, r4));
    L28:
        if (r3 >= 40) goto L35;
        if (this.cancelled == true) goto L35;
        if (r7 == null) goto L34;
        if (r7.exists() == true) goto L35;
    L34:
        Thread.sleep(250);
        r3 = r3 + 1;
    L35:
        if (r7 != null) goto L37;
        return;
    L37:
        if (r7.exists() == false) goto L90;
        r13.docFile = r7;
        r13.docMime = "image/webp";
        return;
    L90:
        return;
    L88:
        return;
    L22:
        if (r7.exists() == true) goto L35;
    L86:
        return;
    L40:
        File r9 = r0.getPathToAttach(r1, false);
        if (r9 != null) goto L43;
    L44:
        File r10 = r0.getPathToAttach(r1, true);
        if (r10 != null) goto L47;
    L49:
        if (r9 == null) goto L53;
        if (r9.exists() == false) goto L53;
    L62:
        if (r9 != null) goto L64;
        return;
    L64:
        if (r9.exists() == false) goto L93;
        r13.docFile = r9;
        if (TextUtils.isEmpty(r1.mime_type) == false) goto L68;
        String r12 = "application/octet-stream";
    L69:
        r13.docMime = r12;
        if (r13.kind == 3) goto L72;
        return;
    L72:
        if (r13.docMime.startsWith("audio/") == true) goto L95;
        r13.docMime = "audio/ogg";
        return;
    L95:
        return;
    L68:
        r12 = r1.mime_type;
        goto L69
    L93:
        return;
    L53:
        if (this.encrypted == true) goto L91;
        AndroidUtilities.runOnUIThread(new IosgramExport$$ExternalSyntheticLambda2(r0, r1, r4));
        int r11 = ((int) Math.min(200, r1.size / 262144)) + 40;
    L55:
        if (r3 >= r11) goto L62;
        if (this.cancelled == true) goto L62;
        if (r9 == null) goto L61;
        if (r9.exists() == true) goto L62;
    L61:
        Thread.sleep(250);
        r3 = r3 + 1;
        goto L55
    L91:
        return;
    L47:
        if (r10.exists() == false) goto L49;
        r9 = r10;
        goto L49
    L43:
        if (r9.exists() == true) goto L49;
    L9:
        if ("image/webp".equals(r1.mime_type) == false) goto L11;
        r5 = true;
        goto L13
    L5:
        r4 = null;
        goto L7
    }

    static /* synthetic */ void lambda$loadDoc$8(FileLoader r6, ImageLocation r7, MessageObject r8) {
        r6.loadFile(r7, r8, "webp", 3, 1);
    }

    static /* synthetic */ void lambda$loadDoc$9(FileLoader r2, TLRPC.Document r3, MessageObject r4) {
        r2.loadFile(r3, r4, 3, 1);
    }

    public static String fileBase64(File r3, long r4) {
        if (r3 != null) goto L5;
    L25:
        return null;
    L5:
        if (r3.exists() == false) goto L25;
        if (r3.length() > r4) goto L25;
        FileInputStream r5 = new FileInputStream(r3);     // Catch: Throwable -> L23
        int r6 = (int) r3.length();     // Catch: Throwable -> L17
        byte[] r7 = new byte[r6];     // Catch: Throwable -> L17
        int r1 = 0;
    L10:
        if (r1 >= r6) goto L14;
        int r2 = r5.read(r7, r1, r6 - r1);     // Catch: Throwable -> L17
        if (r2 <= 0) goto L14;
        r1 = r1 + r2;     // Catch: Throwable -> L17
    L14:
        String r8 = base64(r7);     // Catch: Throwable -> L17
        r5.close();     // Catch: Throwable -> L23
        return r8;
    L17:
        th = move-exception;
        r5.close();     // Catch: Throwable -> L20
    L22:
        throw th;     // Catch: Throwable -> L23
    L20:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L23
    L23:
        th = move-exception;
        FileLog.e(th);
        goto L25
    }

    private File findOrLoad(Entry r9) throws InterruptedException {
        final FileLoader r0 = FileLoader.getInstance(this.account);
        int r2 = 0;
        File r1 = r0.getPathToAttach(r9.photoSize, false);
        if (r1 != null) goto L5;
    L7:
        File r3 = r0.getPathToAttach(r9.photoSize, true);
        if (r3 == null) goto L12;
        if (r3.exists() == false) goto L12;
    L52:
        return r3;
    L12:
        if (r9.photo == null) goto L33;
        Iterator r4 = r9.photo.sizes.iterator();
    L15:
        if (r4.hasNext() == false) goto L33;
        TLRPC.PhotoSize r5 = (TLRPC.PhotoSize) r4.next();
        if (r5 == null) goto L15;
        if ((r5 instanceof TLRPC.TL_photoStrippedSize) == true) goto L15;
        if ((r5 instanceof TLRPC.TL_photoCachedSize) == true) goto L15;
        File r6 = r0.getPathToAttach(r5, true);
        if (r6 != null) goto L25;
    L27:
        File r7 = r0.getPathToAttach(r5, false);
        if (r7 == null) goto L15;
        if (r7.exists() == false) goto L15;
        return r7;
    L25:
        if (r6.exists() == false) goto L27;
        return r6;
    L33:
        if (this.encrypted == false) goto L35;
    L54:
        return null;
    L35:
        if (r9.photo == null) goto L54;
        final ImageLocation r8 = ImageLocation.getForPhoto(r9.photoSize, r9.photo);
        if (r8 != null) goto L39;
        return null;
    L39:
        TLRPC.Message r10 = findMessage(r9.id);
        if (r10 == null) goto L42;
        final MessageObject r11 = new MessageObject(this.account, r10, false, false);
    L43:
        AndroidUtilities.runOnUIThread(new IosgramExport$$ExternalSyntheticLambda10(r0, r8, r11));
    L45:
        if (r2 >= 60) goto L54;
        if (this.cancelled == true) goto L54;
        Thread.sleep(250);
        if (r3 == null) goto L53;
        if (r3.exists() == true) goto L52;
    L53:
        r2 = r2 + 1;
        goto L45
    L42:
        r11 = null;
        goto L43
    L5:
        if (r1.exists() == false) goto L7;
        return r1;
    }

    static /* synthetic */ void lambda$findOrLoad$10(FileLoader r6, ImageLocation r7, MessageObject r8) {
        r6.loadFile(r7, r8, "jpg", 3, 1);
    }

    private TLRPC.Message findMessage(int r3) {
        Iterator<TLRPC.Message> r2 = this.rawKept.iterator();
    L4:
        if (r2.hasNext() == false) goto L8;
        TLRPC.Message r0 = r2.next();
        if (r0.id != r3) goto L4;
        return r0;
    L8:
        return null;
    }

    public static byte[] jpeg(File r6, int r7, int r8) {
        if (r6 != null) goto L5;
    L28:
        return null;
    L5:
        if (r6.exists() == false) goto L28;
        BitmapFactory.Options r1 = new BitmapFactory.Options();     // Catch: Throwable -> L26
        r1.inJustDecodeBounds = true;     // Catch: Throwable -> L26
        BitmapFactory.decodeFile(r6.getAbsolutePath(), r1);     // Catch: Throwable -> L26
        if (r1.outWidth > 0) goto L9;
    L25:
        return null;
    L9:
        if (r1.outHeight <= 0) goto L25;
        int r3 = 1;
    L11:
        int r5 = r3 << 1;     // Catch: Throwable -> L26
        if ((Math.max(r1.outWidth, r1.outHeight) / r5) < r7) goto L14;
        r3 = r5;
        goto L11
    L14:
        r1.inJustDecodeBounds = false;     // Catch: Throwable -> L26
        r1.inSampleSize = r3;     // Catch: Throwable -> L26
        Bitmap r9 = BitmapFactory.decodeFile(r6.getAbsolutePath(), r1);     // Catch: Throwable -> L26
        if (r9 != null) goto L17;
        return null;
    L17:
        float r10 = Math.min(1.0f, r7 / Math.max(r9.getWidth(), r9.getHeight()));     // Catch: Throwable -> L26
        if (r10 >= 1.0f) goto L23;
        Bitmap r11 = Bitmap.createScaledBitmap(r9, Math.max(1, Math.round(r9.getWidth() * r10)), Math.max(1, Math.round(r9.getHeight() * r10)), true);     // Catch: Throwable -> L26
        if (r11 == r9) goto L22;
        r9.recycle();     // Catch: Throwable -> L26
    L22:
        r9 = r11;
    L23:
        ByteArrayOutputStream r12 = new ByteArrayOutputStream();     // Catch: Throwable -> L26
        r9.compress(Bitmap.CompressFormat.JPEG, r8, r12);     // Catch: Throwable -> L26
        r9.recycle();     // Catch: Throwable -> L26
        return r12.toByteArray();
    L26:
        th = move-exception;
        FileLog.e(th);
        goto L28
    }

    public static String base64(byte[] r1) {
        return Base64.encodeToString(r1, 2);
    }

    public static File outDir() {
        File r0 = null;
        File r1 = ApplicationLoader.applicationContext.getExternalCacheDir();     // Catch: Throwable -> L5
    L6:
        if (r1 == null) goto L8;
        r0 = new File(r1, "iosgram_export");
    L8:
        if (r0 != null) goto L10;
    L13:
        File r2 = new File(ApplicationLoader.getFilesDirFixed(), "cache/iosgram_export");
        r2.mkdirs();
        return r2;
    L10:
        if (r0.isDirectory() == false) goto L12;
        return r0;
    L12:
        if (r0.mkdirs() == false) goto L13;
        return r0;
    L5:
        r1 = null;
        goto L6
    }

    public static void cleanup() {
        File[] r0 = outDir().listFiles();     // Catch: Throwable -> L11
        if (r0 == null) goto L10;
        long r1 = System.currentTimeMillis();     // Catch: Throwable -> L11
        int r3 = r0.length;     // Catch: Throwable -> L11
        int r4 = 0;
    L5:
        if (r4 >= r3) goto L19;
        File r5 = r0[r4];     // Catch: Throwable -> L11
        if ((r1 - r5.lastModified()) <= 86400000) goto L9;
        deleteRecursive(r5);     // Catch: Throwable -> L11
    L9:
        r4 = r4 + 1;
        goto L5
    L19:
        return;
    L10:
        return;
    L11:
        th = move-exception;
        FileLog.e(th);
    }

    private static void deleteRecursive(File r4) {
        if (r4.isDirectory() == false) goto L9;
        File[] r0 = r4.listFiles();
        if (r0 == null) goto L9;
        int r1 = r0.length;
        int r2 = 0;
    L7:
        if (r2 >= r1) goto L9;
        deleteRecursive(r0[r2]);
        r2 = r2 + 1;
    L9:
        r4.delete();
    }

    public String baseName() {
        String r4 = this.title;
        String r0 = "chat";
        if (r4 != null) goto L5;
        String r5 = "chat";
    L7:
        if (r5.length() <= 60) goto L10;
        r5 = r5.substring(0, 60).trim();
    L10:
        if (r5.isEmpty() == true) goto L13;
        r0 = r5;
    L13:
        return r0 + " " + new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    L5:
        r5 = r4.replaceAll("[\\\\/:*?\"<>|\\n\\r\\t]+", " ").trim();
        goto L7
    }

    public static String extension(int r1) {
        if (r1 != 0) goto L6;
        return "txt";
    L6:
        if (r1 != 3) goto L10;
        return "md";
    L10:
        if (r1 != 2) goto L14;
        return "pdf";
    L14:
        if (r1 != 4) goto L17;
        return "zip";
    L17:
        return "html";
    }

    public static String mime(int r1) {
        if (r1 != 0) goto L6;
        return "text/plain";
    L6:
        if (r1 != 3) goto L10;
        return "text/markdown";
    L10:
        if (r1 != 2) goto L14;
        return "application/pdf";
    L14:
        if (r1 != 4) goto L17;
        return "application/zip";
    L17:
        return "text/html";
    }
}
