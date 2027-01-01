package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import android.util.Base64;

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
import org.telegram.tgnet.TLRPC;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import org.telegram.tlgen.*;

/**
 * F5 «Скачать диалог»: the engine of the custom export — loads the history (server, or the device for secret chats),
 * filters it by the options, builds a neutral model ({@link Entry}) and estimates the size of every output file.
 * Writers: {@link IosgramExportWriters} (TXT / HTML / PDF). Everything runs on its own queue; cancellable.
 */
public final class IosgramExport {

    public static final int FORMAT_TXT = 0, FORMAT_HTML = 1, FORMAT_PDF = 2, FORMAT_MD = 3, FORMAT_ZIP = 4; // 32c IMP-04: streaming ZIP (index.html + media/)

    public static boolean isHtmlLike(int format) {
        return format == FORMAT_HTML || format == FORMAT_ZIP;
    }

    /** Text formats: no inline photos, attachment names instead. */
    public static boolean isText(int format) {
        return format == FORMAT_TXT || format == FORMAT_MD;
    }
    public static final int MEDIA_INLINE = 0, MEDIA_NAMES = 1, MEDIA_NONE = 2;

    public static final String KEY_OPENED = "export_opened";
    private static final String KEY_OPTIONS = "export_options";

    public static boolean wasOpened() {
        return IosgramConfig.prefs().getBoolean(KEY_OPENED, false);
    }

    // ---- options --------------------------------------------------------------------------------------------------

    public static class Options {
        public int format = FORMAT_HTML;
        public boolean incoming = true, outgoing = true, service = true;
        public int media = MEDIA_INLINE;
        public boolean links = true, emoji = true, time = true, ids = false;
        /** unix seconds, 0 = unbounded; dateTo is exclusive (the start of the day after the chosen one) */
        public int dateFrom, dateTo;
        public int limit; // 0 = all
        public int splitBy; // 0 = one file
        public boolean stats;
        /** #83 X15: what else goes inside an HTML file besides photos */
        public boolean inStickers = true, inVoice = false, inFiles = false;

        public static Options load() {
            final Options o = new Options();
            try {
                final JSONObject j = new JSONObject(IosgramConfig.prefs().getString(KEY_OPTIONS, "{}"));
                o.format = clamp(j.optInt("f", o.format), 0, 4);
                o.incoming = j.optBoolean("in", true);
                o.outgoing = j.optBoolean("out", true);
                o.service = j.optBoolean("svc", true);
                o.media = clamp(j.optInt("m", o.media), 0, 2);
                o.links = j.optBoolean("l", true);
                o.emoji = j.optBoolean("e", true);
                o.time = j.optBoolean("t", true);
                o.ids = j.optBoolean("id", false);
                o.limit = Math.max(0, j.optInt("lim", 0));
                o.splitBy = Math.max(0, j.optInt("split", 0));
                o.stats = j.optBoolean("st", false);
                o.inStickers = j.optBoolean("is", true);
                o.inVoice = j.optBoolean("iv", false);
                o.inFiles = j.optBoolean("if", false);
                if (!o.incoming && !o.outgoing) o.incoming = o.outgoing = true;
            } catch (Throwable ignore) {
            }
            return o; // the date range is per export, it is not remembered
        }

        public void save() {
            try {
                final JSONObject j = new JSONObject();
                j.put("f", format);
                j.put("in", incoming);
                j.put("out", outgoing);
                j.put("svc", service);
                j.put("m", media);
                j.put("l", links);
                j.put("e", emoji);
                j.put("t", time);
                j.put("id", ids);
                j.put("lim", limit);
                j.put("split", splitBy);
                j.put("st", stats);
                j.put("is", inStickers);
                j.put("iv", inVoice);
                j.put("if", inFiles);
                IosgramConfig.prefs().edit().putString(KEY_OPTIONS, j.toString()).apply();
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }

        private static int clamp(int v, int min, int max) {
            return Math.max(min, Math.min(max, v));
        }
    }

    // ---- model ----------------------------------------------------------------------------------------------------

    public static final int KIND_NONE = 0, KIND_PHOTO = 1, KIND_VIDEO = 2, KIND_VOICE = 3, KIND_ROUND = 4, KIND_MUSIC = 5,
        KIND_FILE = 6, KIND_STICKER = 7, KIND_GIF = 8, KIND_GEO = 9, KIND_CONTACT = 10, KIND_POLL = 11, KIND_OTHER = 12;

    public static class Entry {
        public int id, date;
        public boolean out, service, edited;
        public long senderId;
        public String sender;
        public String serviceText;
        public String text;
        public ArrayList<TLRPC.MessageEntity> entities;
        public int kind;
        public String mediaLabel;
        public String mediaUrl;
        public TLRPC.Photo photo;
        public TLRPC.PhotoSize photoSize;
        public File photoFile; // resolved before writing (inline photos)
        public TLRPC.Document doc; // #83 X15: sticker / voice / file to embed
        public File docFile;
        public String docMime, docName;
        public MessageObject parent;
        public int replyId;
        public String replyName, replyText;
        public long replySenderId; // #83 X15: the quoted author's colour in group exports
        public String forwardName;
        public String linkUrl, linkSite, linkTitle, linkDescription;
        public ArrayList<String> pollOptions;
        public long groupedId;
    }

    public static class Summary {
        public int messages, photos, otherMedia, service, firstDate, lastDate;
        public final ArrayList<int[]> parts = new ArrayList<>(); // [from, to) indexes in entries
        public final ArrayList<Long> sizes = new ArrayList<>();
    }

    public interface Progress {
        void onProgress(int done, int total, int stage);
    }

    public static final int STAGE_LOAD = 0, STAGE_PHOTOS = 1, STAGE_WRITE = 2, STAGE_DOCS = 3;

    // ---- state ----------------------------------------------------------------------------------------------------

    public final int account;
    public final long dialogId;
    public final Options options;
    public final long selfId;
    public final boolean encrypted;
    public TLGen_User user;
    public TLGen_Chat chat;
    public String title;
    public boolean group, channel;
    private volatile boolean cancelled;

    public final ArrayList<Entry> entries = new ArrayList<>();
    public final HashMap<Integer, Entry> byId = new HashMap<>();
    public final ArrayList<TLRPC.Message> rawKept = new ArrayList<>();
    private final HashMap<Long, TLGen_User> users = new HashMap<>();
    private final HashMap<Long, TLGen_Chat> chats = new HashMap<>();
    public IosgramDialogStats.Result stats;
    public Summary summary;

    private static DispatchQueue queue;

    public static synchronized DispatchQueue queue() {
        if (queue == null) {
            queue = new DispatchQueue("iosgramExport");
        }
        return queue;
    }

    public IosgramExport(int account, long dialogId, Options options) {
        this.account = account;
        this.dialogId = dialogId;
        this.options = options;
        this.selfId = UserConfig.getInstance(account).getClientUserId();
        this.encrypted = DialogObject.isEncryptedDialog(dialogId);
        final MessagesController mc = MessagesController.getInstance(account);
        if (encrypted) {
            final TLRPC.EncryptedChat ec = mc.getEncryptedChat(DialogObject.getEncryptedChatId(dialogId));
            user = ec != null ? mc.getUser(ec.user_id) : null;
        } else if (dialogId > 0) {
            user = mc.getUser(dialogId);
        } else {
            chat = mc.getChat(-dialogId);
        }
        if (user != null) {
            title = UserObject.isUserSelf(user) ? t("Избранное", "Saved Messages") : UserObject.getUserName(user);
            users.put(user.id, user);
        } else if (chat != null) {
            title = chat.title;
            channel = ChatObject.isChannelAndNotMegaGroup(chat);
            group = !channel;
            chats.put(chat.id, chat);
        } else {
            title = "Chat";
        }
        final TLGen_User self = UserConfig.getInstance(account).getCurrentUser();
        if (self != null) users.put(self.id, self);
    }

    public void cancel() {
        cancelled = true;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    /** Whether the chat forbids copying (protected content) — then the export is not offered. */
    public static boolean isProtected(int account, long dialogId) {
        if (DialogObject.isEncryptedDialog(dialogId)) return false;
        try {
            return MessagesController.getInstance(account).isPeerNoForwards(dialogId);
        } catch (Throwable e) {
            return false;
        }
    }

    // ---- loading --------------------------------------------------------------------------------------------------

    /** Loads and filters the history, builds the entries and the summary. Background thread (see {@link #queue()}). */
    public void load(Progress progress) throws Exception {
        final ArrayList<TLRPC.Message> all = new ArrayList<>();
        if (encrypted) {
            readLocal(all, progress);
        } else {
            readServer(all, progress);
        }
        if (cancelled) return;
        // all → by id (replies may point at messages filtered out), then keep / limit
        final HashMap<Integer, TLRPC.Message> allById = new HashMap<>();
        for (TLRPC.Message m : all) allById.put(m.id, m);
        final ArrayList<TLRPC.Message> kept = new ArrayList<>();
        for (TLRPC.Message m : all) if (pass(m)) kept.add(m);
        // newest first → limit → chronological
        Collections.sort(kept, (a, b) -> a.date != b.date ? Integer.compare(b.date, a.date) : Integer.compare(b.id, a.id));
        if (options.limit > 0 && kept.size() > options.limit) {
            kept.subList(options.limit, kept.size()).clear();
        }
        Collections.reverse(kept);
        rawKept.clear();
        rawKept.addAll(kept);
        entries.clear();
        byId.clear();
        for (TLRPC.Message m : kept) {
            if (cancelled) return;
            try {
                final Entry e = build(m, allById);
                if (e != null) {
                    entries.add(e);
                    byId.put(e.id, e);
                }
            } catch (Throwable ex) {
                FileLog.e(ex);
            }
        }
        if (isHtmlLike(options.format) && options.stats && canStats()) {
            try {
                stats = IosgramDialogStats.compute(account, dialogId, kept);
            } catch (Throwable ex) {
                FileLog.e(ex);
            }
        }
        summary = summarize();
    }

    public boolean canStats() {
        return user != null && !UserObject.isUserSelf(user);
    }

    private boolean isOut(TLRPC.Message m) {
        if (user != null && UserObject.isUserSelf(user)) {
            return m.fwd_from == null || m.fwd_from.from_id == null || MessageObject.getPeerId(m.fwd_from.from_id) == selfId;
        }
        return m.out || m.from_id != null && m.from_id.user_id == selfId && m.from_id.user_id != 0;
    }

    private boolean pass(TLRPC.Message m) {
        if (m == null || m instanceof TLRPC.TL_messageEmpty) return false;
        final boolean service = m instanceof TLRPC.TL_messageService;
        if (service && !options.service) return false;
        if (!service) {
            final boolean out = isOut(m);
            if (out && !options.outgoing || !out && !options.incoming) return false;
        }
        if (options.dateFrom > 0 && m.date < options.dateFrom) return false;
        if (options.dateTo > 0 && m.date >= options.dateTo) return false;
        return true;
    }

    private void readServer(ArrayList<TLRPC.Message> out, Progress progress) throws Exception {
        final TLGen_InputPeer peer = MessagesController.getInstance(account).getInputPeer(dialogId);
        if (peer == null) return;
        int offsetId = 0;
        int kept = 0;
        int guard = 0;
        while (!cancelled && guard++ < 5000) {
            final TLMethod_messages_getHistory req = new TLMethod_messages_getHistory();
            req.peer = peer;
            req.offset_id = offsetId;
            req.offset_date = offsetId == 0 && options.dateTo > 0 ? options.dateTo : 0;
            req.limit = 100;
            final AtomicReference<Object> response = new AtomicReference<>();
            final CountDownLatch latch = new CountDownLatch(1);
            final int reqId = ConnectionsManager.getInstance(account).sendRequest((org.telegram.tgnet.TLMethod<?>) req, (res, err) -> {
                response.set(err != null ? err : res);
                latch.countDown();
            });
            while (!latch.await(500, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                if (cancelled) {
                    ConnectionsManager.getInstance(account).cancelRequest(reqId, true);
                    return;
                }
            }
            final Object o = response.get();
            if (o instanceof TLRPC.TL_error) {
                final String text = ((TLRPC.TL_error) o).text;
                if (text != null && text.startsWith("FLOOD_WAIT_")) {
                    int seconds = 5;
                    try {
                        seconds = Integer.parseInt(text.substring("FLOOD_WAIT_".length()));
                    } catch (Exception ignore) {
                    }
                    for (int i = 0; i < Math.min(120, seconds + 1) * 2 && !cancelled; i++) Thread.sleep(500);
                    continue;
                }
                if (out.isEmpty()) {
                    readLocal(out, progress); // offline: what the device has
                }
                return;
            }
            if (!(o instanceof TLGen_messages_Messages)) break;
            final TLGen_messages_Messages res = (TLGen_messages_Messages) o;
            for (TLGen_User u : res.users) users.put(u.id, u);
            for (TLGen_Chat c : res.chats) chats.put(c.id, c);
            AndroidUtilities.runOnUIThread(() -> {
                MessagesController.getInstance(account).putUsers(res.users, false);
                MessagesController.getInstance(account).putChats(res.chats, false);
            });
            if (res.messages == null || res.messages.isEmpty()) break;
            int minId = Integer.MAX_VALUE;
            boolean reachedStart = false;
            for (TLRPC.Message m : res.messages) {
                minId = Math.min(minId, m.id);
                if (options.dateFrom > 0 && m.date < options.dateFrom) {
                    reachedStart = true;
                }
                out.add(m);
                if (pass(m)) kept++;
            }
            final int p = kept;
            AndroidUtilities.runOnUIThread(() -> progress.onProgress(p, 0, STAGE_LOAD));
            if (reachedStart || options.limit > 0 && kept >= options.limit) break;
            if (minId == Integer.MAX_VALUE || minId <= 1 || minId == offsetId) break;
            offsetId = minId;
            Thread.sleep(120);
        }
    }

    private void readLocal(ArrayList<TLRPC.Message> out, Progress progress) throws Exception {
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        final CountDownLatch latch = new CountDownLatch(1);
        storage.getStorageQueue().postRunnable(() -> {
            SQLiteCursor cursor = null;
            try {
                cursor = storage.getDatabase().queryFinalized(String.format(Locale.US,
                    "SELECT data FROM messages_v2 WHERE uid = %d ORDER BY date DESC, mid DESC LIMIT 200000", dialogId));
                while (cursor.next() && !cancelled) {
                    final NativeByteBuffer data = cursor.byteBufferValue(0);
                    if (data == null) continue;
                    final TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                    if (message != null) {
                        message.readAttachPath(data, selfId);
                        message.dialog_id = dialogId;
                        out.add(message);
                    }
                    data.reuse();
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) cursor.dispose();
                latch.countDown();
            }
        });
        latch.await();
        final int n = out.size();
        AndroidUtilities.runOnUIThread(() -> progress.onProgress(n, 0, STAGE_LOAD));
    }

    // ---- building -------------------------------------------------------------------------------------------------

    private TLGen_User userOf(long id) {
        TLGen_User u = users.get(id);
        if (u == null) u = MessagesController.getInstance(account).getUser(id);
        return u;
    }

    private TLGen_Chat chatOf(long id) {
        TLGen_Chat c = chats.get(id);
        if (c == null) c = MessagesController.getInstance(account).getChat(id);
        return c;
    }

    public String peerName(long peerId) {
        if (peerId > 0) {
            final TLGen_User u = userOf(peerId);
            return u != null ? (UserObject.isDeleted(u) ? t("Удалённый аккаунт", "Deleted Account") : ContactsController.formatName(u.first_name, u.last_name)) : "";
        } else if (peerId < 0) {
            final TLGen_Chat c = chatOf(-peerId);
            return c != null ? c.title : "";
        }
        return "";
    }

    private long senderId(TLRPC.Message m) {
        if (m.from_id != null) {
            final long id = MessageObject.getPeerId(m.from_id);
            if (id != 0) return id;
        }
        if (encrypted) return m.out ? selfId : (user != null ? user.id : 0);
        if (m.peer_id != null) return MessageObject.getPeerId(m.peer_id);
        return dialogId;
    }

    private Entry build(TLRPC.Message m, HashMap<Integer, TLRPC.Message> allById) {
        final Entry e = new Entry();
        e.id = m.id;
        e.date = m.date;
        e.out = isOut(m);
        e.groupedId = m.grouped_id;
        if (m instanceof TLRPC.TL_messageService) {
            e.service = true;
            try {
                final MessageObject mo = new MessageObject(account, m, users, chats, false, false);
                e.serviceText = mo.messageText != null ? mo.messageText.toString() : "";
            } catch (Throwable ex) {
                e.serviceText = "";
            }
            if (TextUtils.isEmpty(e.serviceText)) e.serviceText = t("Служебное сообщение", "Service message");
            return e;
        }
        e.senderId = senderId(m);
        if (user != null && UserObject.isUserSelf(user) && m.fwd_from != null && m.fwd_from.from_id != null) {
            e.senderId = MessageObject.getPeerId(m.fwd_from.from_id);
        }
        e.sender = peerName(e.senderId);
        if (channel && !TextUtils.isEmpty(m.post_author)) e.sender = e.sender + " (" + m.post_author + ")";
        e.text = m.message == null ? "" : m.message;
        e.entities = m.entities;
        e.edited = m.edit_date != 0 && !m.edit_hide;
        if (m.fwd_from != null && !(user != null && UserObject.isUserSelf(user))) {
            String n = null;
            if (m.fwd_from.from_id != null) n = peerName(MessageObject.getPeerId(m.fwd_from.from_id));
            if (TextUtils.isEmpty(n)) n = m.fwd_from.from_name;
            e.forwardName = TextUtils.isEmpty(n) ? t("неизвестного", "unknown") : n;
        }
        if (m.reply_to != null && m.reply_to.reply_to_msg_id != 0 && (m.reply_to.reply_to_peer_id == null || MessageObject.getPeerId(m.reply_to.reply_to_peer_id) == dialogId)) {
            e.replyId = m.reply_to.reply_to_msg_id;
            final TLRPC.Message r = allById.get(e.replyId);
            if (r != null) {
                e.replyName = peerName(senderId(r));
                e.replySenderId = senderId(r);
                String rt = !TextUtils.isEmpty(r.message) ? r.message : mediaShort(r);
                e.replyText = rt;
            } else {
                e.replyName = t("Ответ", "Reply");
                e.replyText = t("Сообщение", "Message");
            }
            if (!TextUtils.isEmpty(m.reply_to.quote_text)) e.replyText = m.reply_to.quote_text;
            if (e.replyText != null && e.replyText.length() > 120) e.replyText = e.replyText.substring(0, 120) + "…";
        }
        fillMedia(e, m);
        return e;
    }

    private static String duration(double seconds) {
        return AndroidUtilities.formatShortDuration((int) Math.round(seconds));
    }

    private String mediaShort(TLRPC.Message m) {
        final Entry tmp = new Entry();
        fillMedia(tmp, m);
        return tmp.mediaLabel != null ? tmp.mediaLabel : t("Сообщение", "Message");
    }

    private void fillMedia(Entry e, TLRPC.Message m) {
        final TLRPC.MessageMedia media = m.media;
        if (media == null || media instanceof TLRPC.TL_messageMediaEmpty) return;
        if (media instanceof TLRPC.TL_messageMediaPhoto) {
            e.kind = KIND_PHOTO;
            e.mediaLabel = media.ttl_seconds != 0 ? t("Исчезающее фото", "Self-destructing photo") : t("Фото", "Photo");
            if (media.photo != null && media.ttl_seconds == 0) {
                e.photo = media.photo;
                e.photoSize = FileLoader.getClosestPhotoSizeWithSize(media.photo.sizes, 800);
            }
        } else if (media instanceof TLRPC.TL_messageMediaDocument && media.document != null) {
            final TLRPC.Document doc = media.document;
            if (media.ttl_seconds == 0) e.doc = doc;
            final double dur = MessageObject.getDocumentDuration(doc);
            if (MessageObject.isStickerDocument(doc) || MessageObject.isAnimatedStickerDocument(doc, true) || MessageObject.isVideoStickerDocument(doc)) {
                e.kind = KIND_STICKER;
                String alt = "";
                for (TLRPC.DocumentAttribute a : doc.attributes) {
                    if (a instanceof TLRPC.TL_documentAttributeSticker && a.alt != null) alt = a.alt;
                }
                e.mediaLabel = t("Стикер", "Sticker") + (alt.isEmpty() ? "" : " " + alt);
            } else if (MessageObject.isRoundVideoDocument(doc)) {
                e.kind = KIND_ROUND;
                e.mediaLabel = t("Видеосообщение", "Video message") + " (" + duration(dur) + ")";
            } else if (MessageObject.isVoiceDocument(doc)) {
                e.kind = KIND_VOICE;
                e.mediaLabel = t("Голосовое сообщение", "Voice message") + " (" + duration(dur) + ")";
            } else if (MessageObject.isMusicDocument(doc)) {
                e.kind = KIND_MUSIC;
                String perf = "", title = "";
                for (TLRPC.DocumentAttribute a : doc.attributes) {
                    if (a instanceof TLRPC.TL_documentAttributeAudio) {
                        perf = a.performer == null ? "" : a.performer;
                        title = a.title == null ? "" : a.title;
                    }
                }
                if (title.isEmpty()) title = FileLoader.getDocumentFileName(doc);
                e.mediaLabel = t("Музыка", "Music") + ": " + (perf.isEmpty() ? "" : perf + " — ") + title + " (" + duration(dur) + ")";
            } else if (MessageObject.isGifDocument(doc)) {
                e.kind = KIND_GIF;
                e.mediaLabel = "GIF";
            } else if (MessageObject.isVideoDocument(doc)) {
                e.kind = KIND_VIDEO;
                e.mediaLabel = t("Видео", "Video") + " (" + duration(dur) + ", " + AndroidUtilities.formatFileSize(doc.size) + ")";
            } else {
                e.kind = KIND_FILE;
                e.mediaLabel = t("Файл", "File") + ": " + FileLoader.getDocumentFileName(doc) + " (" + AndroidUtilities.formatFileSize(doc.size) + ")";
            }
        } else if (media instanceof TLRPC.TL_messageMediaGeo || media instanceof TLRPC.TL_messageMediaGeoLive || media instanceof TLRPC.TL_messageMediaVenue) {
            e.kind = KIND_GEO;
            String label = media instanceof TLRPC.TL_messageMediaGeoLive ? t("Геопозиция в реальном времени", "Live location") : t("Геопозиция", "Location");
            if (media instanceof TLRPC.TL_messageMediaVenue && !TextUtils.isEmpty(media.title)) label += ": " + media.title;
            e.mediaLabel = label;
            if (media.geo != null && !(media.geo instanceof TLGen_GeoPoint_geoPointEmpty)) {
                e.mediaUrl = String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", media.geo.lat, media.geo._long);
            }
        } else if (media instanceof TLRPC.TL_messageMediaContact) {
            e.kind = KIND_CONTACT;
            e.mediaLabel = t("Контакт", "Contact") + ": " + ContactsController.formatName(media.first_name, media.last_name)
                + (TextUtils.isEmpty(media.phone_number) ? "" : ", " + media.phone_number);
        } else if (media instanceof TLRPC.TL_messageMediaPoll) {
            final TLRPC.TL_messageMediaPoll mp = (TLRPC.TL_messageMediaPoll) media;
            e.kind = KIND_POLL;
            final String q = mp.poll != null && mp.poll.question != null ? mp.poll.question.text : "";
            e.mediaLabel = (mp.poll != null && mp.poll.quiz ? t("Викторина", "Quiz") : t("Опрос", "Poll")) + ": " + q;
            e.pollOptions = new ArrayList<>();
            if (mp.poll != null) {
                for (TLRPC.PollAnswer a : mp.poll.answers) e.pollOptions.add(a.text != null ? a.text.text : "");
            }
        } else if (media instanceof TLRPC.TL_messageMediaDice) {
            e.kind = KIND_OTHER;
            final TLRPC.TL_messageMediaDice dice = (TLRPC.TL_messageMediaDice) media;
            e.mediaLabel = dice.emoticon + " (" + dice.value + ")";
        } else if (media instanceof TLRPC.TL_messageMediaWebPage) {
            final TLGen_WebPage wp = media.webpage;
            if (wp instanceof TLGen_WebPage_webPage) {
                e.linkUrl = wp.url;
                e.linkSite = wp.site_name;
                e.linkTitle = wp.title;
                e.linkDescription = wp.description;
            }
        } else if (media instanceof TLRPC.TL_messageMediaGame) {
            e.kind = KIND_OTHER;
            e.mediaLabel = t("Игра", "Game") + (media.game != null && media.game.title != null ? ": " + media.game.title : "");
        } else if (media instanceof TLRPC.TL_messageMediaInvoice) {
            e.kind = KIND_OTHER;
            e.mediaLabel = t("Счёт", "Invoice") + (TextUtils.isEmpty(media.title) ? "" : ": " + media.title);
        } else if (media instanceof TLRPC.TL_messageMediaStory) {
            e.kind = KIND_OTHER;
            e.mediaLabel = t("История", "Story");
        } else {
            e.kind = KIND_OTHER;
            e.mediaLabel = t("Вложение", "Attachment");
        }
    }

    // ---- summary / estimate ---------------------------------------------------------------------------------------

    private Summary summarize() {
        final Summary s = new Summary();
        s.messages = entries.size();
        for (Entry e : entries) {
            if (e.service) s.service++;
            else if (e.kind == KIND_PHOTO) s.photos++;
            else if (e.kind != KIND_NONE) s.otherMedia++;
        }
        if (!entries.isEmpty()) {
            s.firstDate = entries.get(0).date;
            s.lastDate = entries.get(entries.size() - 1).date;
        }
        final int n = entries.size();
        final int split = options.splitBy > 0 ? options.splitBy : Math.max(1, n);
        for (int from = 0; from < Math.max(1, n); from += split) {
            final int to = Math.min(n, from + split);
            s.parts.add(new int[]{from, to});
            s.sizes.add(estimate(from, to, s.parts.size() == 1));
            if (n == 0) break;
        }
        return s;
    }

    private long estimate(int from, int to, boolean first) {
        long size;
        final boolean inline = options.media == MEDIA_INLINE && !isText(options.format);
        switch (options.format) {
            case FORMAT_TXT: size = 300; break;
            case FORMAT_MD: size = 600; break;
            case FORMAT_PDF: size = 6_000; break;
            default: size = 26_000 + 120_000 + (first && stats != null ? 14_000 : 0); break; // css/js + wallpaper (+ stats)
        }
        for (int i = from; i < to; i++) {
            final Entry e = entries.get(i);
            long text = utf8(e.text) + utf8(e.serviceText) + utf8(e.mediaLabel) + utf8(e.replyText) + utf8(e.linkTitle);
            switch (options.format) {
                case FORMAT_TXT: size += text + 28 + (e.sender != null ? utf8(e.sender) : 0); break;
                case FORMAT_MD: size += (long) (text * 1.05) + 40 + (e.sender != null ? utf8(e.sender) : 0) + (e.entities != null ? e.entities.size() * 6L : 0); break;
                case FORMAT_PDF: size += (long) (text * 1.6) + 260; break;
                default: size += (long) (text * 1.1) + 230 + (e.entities != null ? e.entities.size() * 24L : 0); break;
            }
            if (inline && e.kind == KIND_PHOTO && e.photoSize != null) {
                size += options.format == FORMAT_PDF ? 160_000 : 95_000;
            }
        }
        return size;
    }

    private static long utf8(String s) {
        if (s == null) return 0;
        long n = 0;
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            n += c < 0x80 ? 1 : c < 0x800 ? 2 : Character.isSurrogate(c) ? 2 : 3;
        }
        return n;
    }

    // ---- photos ---------------------------------------------------------------------------------------------------

    /** Finds or downloads the inline photos (only with «Фото в файле» for HTML/PDF). */
    public void resolvePhotos(Progress progress) throws Exception {
        if (options.media != MEDIA_INLINE || isText(options.format)) return;
        final ArrayList<Entry> todo = new ArrayList<>();
        for (Entry e : entries) if (e.kind == KIND_PHOTO && e.photoSize != null) todo.add(e);
        int done = 0;
        for (Entry e : todo) {
            if (cancelled) return;
            e.photoFile = findOrLoad(e);
            done++;
            final int d = done, total = todo.size();
            AndroidUtilities.runOnUIThread(() -> progress.onProgress(d, total, STAGE_PHOTOS));
        }
        resolveDocs(progress);
    }

    public static final long MAX_VOICE = 8L << 20, MAX_FILE = 20L << 20, MAX_DOCS_TOTAL = 150L << 20;

    /** #83 X15: stickers (static image or the thumbnail of animated ones), voice messages and small files for HTML. */
    private void resolveDocs(Progress progress) throws Exception {
        if (!isHtmlLike(options.format)) return;
        final ArrayList<Entry> todo = new ArrayList<>();
        long budget = MAX_DOCS_TOTAL;
        for (Entry e : entries) {
            if (e.doc == null) continue;
            if (e.kind == KIND_STICKER && options.inStickers
                || (e.kind == KIND_VOICE || e.kind == KIND_ROUND) && options.inVoice && e.doc.size <= MAX_VOICE
                || (e.kind == KIND_FILE || e.kind == KIND_MUSIC) && options.inFiles && e.doc.size <= MAX_FILE) {
                if (e.kind != KIND_STICKER) {
                    if (budget - e.doc.size < 0) continue;
                    budget -= e.doc.size;
                }
                todo.add(e);
            }
        }
        int done = 0;
        for (Entry e : todo) {
            if (cancelled) return;
            try {
                loadDoc(e);
            } catch (InterruptedException ie) {
                throw ie;
            } catch (Throwable t) {
                FileLog.e(t);
            }
            done++;
            final int d = done, total = todo.size();
            AndroidUtilities.runOnUIThread(() -> progress.onProgress(d, total, STAGE_DOCS));
        }
    }

    private void loadDoc(Entry e) throws InterruptedException {
        final FileLoader fl = FileLoader.getInstance(account);
        final TLRPC.Document doc = e.doc;
        e.docName = FileLoader.getDocumentFileName(doc);
        final TLRPC.Message msg = findMessage(e.id);
        final MessageObject parent = msg != null ? new MessageObject(account, msg, false, false) : null;
        final boolean staticSticker = e.kind == KIND_STICKER && "image/webp".equals(doc.mime_type);
        if (e.kind == KIND_STICKER && !staticSticker) {
            // animated (tgs) / video (webm) stickers can not play in a plain page — their still thumbnail is used
            TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 320);
            if (thumb == null || thumb instanceof TLRPC.TL_photoStrippedSize) return;
            File f = fl.getPathToAttach(thumb, true);
            if (f == null || !f.exists()) {
                final File target = f;
                final ImageLocation loc = ImageLocation.getForDocument(thumb, doc);
                if (loc == null || encrypted) return;
                AndroidUtilities.runOnUIThread(() -> fl.loadFile(loc, parent, "webp", FileLoader.PRIORITY_HIGH, 1));
                for (int i = 0; i < 40 && !cancelled && (target == null || !target.exists()); i++) Thread.sleep(250);
                f = target;
            }
            if (f != null && f.exists()) {
                e.docFile = f;
                e.docMime = "image/webp";
            }
            return;
        }
        File f = fl.getPathToAttach(doc, false);
        if (f == null || !f.exists()) {
            final File g = fl.getPathToAttach(doc, true);
            if (g != null && g.exists()) f = g;
        }
        if (f == null || !f.exists()) {
            if (encrypted) return;
            final File target = f;
            AndroidUtilities.runOnUIThread(() -> fl.loadFile(doc, parent, FileLoader.PRIORITY_HIGH, 1));
            final int steps = 40 + (int) Math.min(200, doc.size / (256 * 1024)); // 10 s + ~1 s per MB
            for (int i = 0; i < steps && !cancelled && (target == null || !target.exists()); i++) Thread.sleep(250);
            f = target;
        }
        if (f != null && f.exists()) {
            e.docFile = f;
            e.docMime = TextUtils.isEmpty(doc.mime_type) ? "application/octet-stream" : doc.mime_type;
            if (e.kind == KIND_VOICE && !e.docMime.startsWith("audio/")) e.docMime = "audio/ogg";
        }
    }

    public static String fileBase64(File f, long max) {
        if (f == null || !f.exists() || f.length() > max) return null;
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            final byte[] data = new byte[(int) f.length()];
            int off = 0, r;
            while (off < data.length && (r = in.read(data, off, data.length - off)) > 0) off += r;
            return base64(data);
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        }
    }

    private File findOrLoad(Entry e) throws InterruptedException {
        final FileLoader fl = FileLoader.getInstance(account);
        File f = fl.getPathToAttach(e.photoSize, false);
        if (f != null && f.exists()) return f;
        f = fl.getPathToAttach(e.photoSize, true);
        if (f != null && f.exists()) return f;
        // the closest bigger size may be cached already (opened in the viewer)
        if (e.photo != null) {
            for (TLRPC.PhotoSize s : e.photo.sizes) {
                if (s == null || s instanceof TLRPC.TL_photoStrippedSize || s instanceof TLRPC.TL_photoCachedSize) continue;
                File g = fl.getPathToAttach(s, true);
                if (g != null && g.exists()) return g;
                g = fl.getPathToAttach(s, false);
                if (g != null && g.exists()) return g;
            }
        }
        if (encrypted || e.photo == null) return null;
        final File target = f;
        final ImageLocation loc = ImageLocation.getForPhoto(e.photoSize, e.photo);
        if (loc == null) return null;
        final TLRPC.Message msg = findMessage(e.id);
        final MessageObject parent = msg != null ? new MessageObject(account, msg, false, false) : null;
        AndroidUtilities.runOnUIThread(() -> fl.loadFile(loc, parent, "jpg", FileLoader.PRIORITY_HIGH, 1));
        for (int i = 0; i < 60 && !cancelled; i++) { // up to 15 s per photo
            Thread.sleep(250);
            if (target != null && target.exists()) return target;
        }
        return null;
    }

    private TLRPC.Message findMessage(int id) {
        for (TLRPC.Message m : rawKept) if (m.id == id) return m;
        return null;
    }

    /** JPEG bytes of a photo scaled to {@code maxSide}, or null. */
    public static byte[] jpeg(File f, int maxSide, int quality) {
        if (f == null || !f.exists()) return null;
        try {
            final BitmapFactory.Options bo = new BitmapFactory.Options();
            bo.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), bo);
            if (bo.outWidth <= 0 || bo.outHeight <= 0) return null;
            int sample = 1;
            while (Math.max(bo.outWidth, bo.outHeight) / (sample * 2) >= maxSide) sample *= 2;
            bo.inJustDecodeBounds = false;
            bo.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), bo);
            if (b == null) return null;
            final float k = Math.min(1f, maxSide / (float) Math.max(b.getWidth(), b.getHeight()));
            if (k < 1f) {
                final Bitmap s = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true);
                if (s != b) b.recycle();
                b = s;
            }
            final ByteArrayOutputStream bos = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, quality, bos);
            b.recycle();
            return bos.toByteArray();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    public static String base64(byte[] bytes) {
        return Base64.encodeToString(bytes, Base64.NO_WRAP);
    }

    // ---- output ---------------------------------------------------------------------------------------------------

    public static File outDir() {
        // app-specific external storage: MediaController.saveFile refuses /data/data paths, and the FileProvider
        // shares /storage/ (root-path); files/cache/ only as a fallback (still shareable, provider_paths «cache»)
        File base = null;
        try {
            base = ApplicationLoader.applicationContext.getExternalCacheDir();
        } catch (Throwable ignore) {
        }
        File d = base != null ? new File(base, "iosgram_export") : null;
        if (d == null || !(d.isDirectory() || d.mkdirs())) {
            d = new File(ApplicationLoader.getFilesDirFixed(), "cache/iosgram_export");
            d.mkdirs();
        }
        return d;
    }

    /** Removes exports older than a day. */
    public static void cleanup() {
        try {
            final File[] list = outDir().listFiles();
            if (list == null) return;
            final long now = System.currentTimeMillis();
            for (File f : list) {
                if (now - f.lastModified() > 24L * 3600_000L) deleteRecursive(f);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void deleteRecursive(File f) {
        if (f.isDirectory()) {
            final File[] l = f.listFiles();
            if (l != null) for (File c : l) deleteRecursive(c);
        }
        f.delete();
    }

    public String baseName() {
        String n = title == null ? "chat" : title.replaceAll("[\\\\/:*?\"<>|\\n\\r\\t]+", " ").trim();
        if (n.length() > 60) n = n.substring(0, 60).trim();
        if (n.isEmpty()) n = "chat";
        return n + " " + new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    public static String extension(int format) {
        return format == FORMAT_TXT ? "txt" : format == FORMAT_MD ? "md" : format == FORMAT_PDF ? "pdf" : format == FORMAT_ZIP ? "zip" : "html";
    }

    public static String mime(int format) {
        return format == FORMAT_TXT ? "text/plain" : format == FORMAT_MD ? "text/markdown" : format == FORMAT_PDF ? "application/pdf" : format == FORMAT_ZIP ? "application/zip" : "text/html";
    }
}
