package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import org.telegram.tlgen.*;

/**
 * F1: the local gift archive. Every regular gift iOSgram sees (the catalog, profile gift lists, the active probe) is
 * kept with its TL object — sticker, background colours, price, sale dates. A gift that leaves the catalog is
 * «снят с витрины»; a gift the catalog marks sold_out is «распродан». The archive is shared by all accounts
 * (the catalog is the same for everyone).
 */
public final class IosgramGiftArchive {

    private IosgramGiftArchive() {
    }

    public static final int FILTER_ALL = 0, FILTER_DELISTED = 1, FILTER_SOLD_OUT = 2;
    public static final int H_NONE = 0, H_NEW_YEAR = 1, H_VALENTINE = 2, H_MARCH8 = 3, H_EASTER = 4, H_HALLOWEEN = 5, H_BIRTHDAY = 6;

    private static final int VERSION = 1;
    private static final String FILE = "iosgram_gift_archive.bin";

    public static final class Entry {
        public long id;
        public int firstSeen, lastSeen;
        /** when iOSgram noticed the gift is no longer in the catalog (0 — still listed / unknown) */
        public int delistedAt;
        /** the gift was seen in the catalog at least once (only then its absence means «delisted») */
        public boolean wasListed;
        /** the catalog currently has it (live, not saved) */
        public transient boolean listedNow;
        public TL_stars.StarGift gift;

        public boolean isDelisted() {
            return !listedNow && (delistedAt != 0 || (wasListed && catalogKnown));
        }

        public boolean isSoldOut() {
            return gift != null && (gift.sold_out || gift.limited && gift.availability_remains <= 0);
        }
    }

    private static final Object lock = new Object();
    private static final HashMap<Long, Entry> entries = new HashMap<>();
    private static boolean loaded;
    private static volatile boolean catalogKnown;
    private static final HashSet<Long> catalogIds = new HashSet<>();
    private static boolean saveScheduled;
    private static final HashSet<Integer> probedDialogs = new HashSet<>();

    private static int now() {
        return (int) (System.currentTimeMillis() / 1000L);
    }

    // ---- storage ------------------------------------------------------------------------------------------------

    private static File file() {
        return new File(ApplicationLoader.getFilesDirFixed(), FILE);
    }

    private static void ensureLoaded() {
        synchronized (lock) {
            if (loaded) return;
            loaded = true;
            final File f = file();
            if (!f.exists()) return;
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)))) {
                final int version = in.readInt();
                if (version != VERSION) return;
                final int count = in.readInt();
                for (int i = 0; i < count && i < 5000; i++) {
                    final Entry e = new Entry();
                    e.id = in.readLong();
                    e.firstSeen = in.readInt();
                    e.lastSeen = in.readInt();
                    e.delistedAt = in.readInt();
                    e.wasListed = in.readBoolean();
                    final int len = in.readInt();
                    if (len <= 0 || len > 512 * 1024) break;
                    final byte[] data = new byte[len];
                    in.readFully(data);
                    try {
                        final SerializedData sd = new SerializedData(data);
                        e.gift = TL_stars.StarGift.TLdeserialize(sd, sd.readInt32(false), false);
                        sd.cleanup();
                    } catch (Throwable t) {
                        e.gift = null;
                    }
                    if (e.gift instanceof TL_stars.TL_starGift) {
                        entries.put(e.id, e);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    private static void scheduleSave() {
        synchronized (lock) {
            if (saveScheduled) return;
            saveScheduled = true;
        }
        Utilities.globalQueue.postRunnable(IosgramGiftArchive::saveNow, 1500);
    }

    private static void saveNow() {
        final ArrayList<Entry> copy;
        synchronized (lock) {
            saveScheduled = false;
            copy = new ArrayList<>(entries.values());
        }
        final File f = file();
        final File tmp = new File(f.getParentFile(), FILE + ".tmp");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))) {
            out.writeInt(VERSION);
            int count = 0;
            final ArrayList<byte[]> blobs = new ArrayList<>();
            final ArrayList<Entry> ok = new ArrayList<>();
            for (Entry e : copy) {
                if (e.gift == null) continue;
                try {
                    final SerializedData sd = new SerializedData(e.gift.getObjectSize());
                    e.gift.serializeToStream(sd);
                    blobs.add(sd.toByteArray());
                    sd.cleanup();
                    ok.add(e);
                    count++;
                } catch (Throwable ignore) {
                }
            }
            out.writeInt(count);
            for (int i = 0; i < ok.size(); i++) {
                final Entry e = ok.get(i);
                out.writeLong(e.id);
                out.writeInt(e.firstSeen);
                out.writeInt(e.lastSeen);
                out.writeInt(e.delistedAt);
                out.writeBoolean(e.wasListed);
                out.writeInt(blobs.get(i).length);
                out.write(blobs.get(i));
            }
        } catch (Throwable e) {
            FileLog.e(e);
            return;
        }
        if (!tmp.renameTo(f)) {
            f.delete();
            tmp.renameTo(f);
        }
    }

    // ---- sources ------------------------------------------------------------------------------------------------

    private static Entry upsert(TL_stars.StarGift gift, int time) {
        Entry e = entries.get(gift.id);
        if (e == null) {
            e = new Entry();
            e.id = gift.id;
            e.firstSeen = time;
            entries.put(gift.id, e);
        }
        e.lastSeen = Math.max(e.lastSeen, time);
        e.gift = gift;
        return e;
    }

    /**
     * The catalog (payments.getStarGifts). {@code previous} — what the app had before (cache), {@code current} — the
     * new list; {@code authoritative} — {@code current} came from the server, so a missing gift really left the catalog.
     */
    public static void onCatalog(int account, List<TL_stars.StarGift> previous, List<TL_stars.StarGift> current, boolean authoritative) {
        if (current == null) return;
        ensureLoaded();
        final ArrayList<TL_stars.StarGift> toPreload = new ArrayList<>();
        synchronized (lock) {
            final int time = now();
            final HashSet<Long> ids = new HashSet<>();
            for (TL_stars.StarGift g : current) {
                if (!(g instanceof TL_stars.TL_starGift)) continue;
                ids.add(g.id);
                final Entry e = upsert(g, time);
                e.wasListed = true;
                e.listedNow = true;
                e.delistedAt = 0;
            }
            if (previous != null) {
                for (TL_stars.StarGift g : previous) {
                    if (!(g instanceof TL_stars.TL_starGift) || ids.contains(g.id)) continue;
                    final Entry e = upsert(g, time);
                    e.wasListed = true;
                    if (authoritative && e.delistedAt == 0) {
                        e.delistedAt = time; // F1.3: was in the last snapshot, gone now — «recently delisted»
                        toPreload.add(g);
                    }
                }
            }
            if (authoritative) {
                for (Entry e : entries.values()) {
                    if (!ids.contains(e.id)) {
                        e.listedNow = false;
                        if (e.wasListed && e.delistedAt == 0) {
                            e.delistedAt = time;
                            if (e.gift != null) toPreload.add(e.gift);
                        }
                    }
                }
                catalogIds.clear();
                catalogIds.addAll(ids);
                catalogKnown = true;
            } else if (!catalogKnown) {
                catalogIds.addAll(ids);
            }
        }
        preload(account, toPreload);
        scheduleSave();
    }

    /** Gifts seen outside the catalog (profile gift lists, the probe): unknown ones not on sale go to the archive. */
    public static void onSaved(int account, List<TLGen_SavedStarGift> gifts) {
        if (gifts == null || gifts.isEmpty()) return;
        ensureLoaded();
        final ArrayList<TL_stars.StarGift> toPreload = new ArrayList<>();
        boolean changed = false;
        synchronized (lock) {
            final int time = now();
            for (TLGen_SavedStarGift sg : gifts) {
                if (sg == null || !(sg.gift instanceof TL_stars.TL_starGift)) continue;
                final TL_stars.StarGift g = sg.gift;
                final Entry existing = entries.get(g.id);
                if (catalogIds.contains(g.id)) {
                    continue; // on sale — the catalog copy is fresher
                }
                if (existing == null) {
                    toPreload.add(g);
                }
                final Entry e = upsert(g, time);
                if (catalogKnown && e.delistedAt == 0) {
                    e.delistedAt = time;
                }
                changed = true;
            }
        }
        if (changed) {
            preload(account, toPreload);
            scheduleSave();
        }
    }

    /** F1.3 active search: the user's own gifts and the recipient's public gifts (regular ones only), first page. */
    public static void probe(int account, long dialogId, Runnable done) {
        final long self = UserConfig.getInstance(account).getClientUserId();
        final ArrayList<Long> peers = new ArrayList<>();
        peers.add(self);
        if (dialogId != 0 && dialogId != self) peers.add(dialogId);
        final int[] left = {0};
        for (Long peerId : peers) {
            final int key = (int) (peerId ^ (peerId >>> 32)) * 31 + account;
            synchronized (lock) {
                if (probedDialogs.contains(key)) continue;
                probedDialogs.add(key);
            }
            final TLGen_InputPeer peer = MessagesController.getInstance(account).getInputPeer(peerId);
            if (peer == null || peer instanceof TLGen_InputPeer_inputPeerEmpty) continue;
            final TLMethod_payments_getSavedStarGifts req = new TLMethod_payments_getSavedStarGifts();
            req.peer = peer;
            req.exclude_unique = true;
            req.offset = "";
            req.limit = 100;
            left[0]++;
            ConnectionsManager.getInstance(account).sendRequest((org.telegram.tgnet.TLMethod<?>) req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                if (res instanceof TLGen_payments_SavedStarGifts) {
                    final TLGen_payments_SavedStarGifts r = (TLGen_payments_SavedStarGifts) res;
                    MessagesController.getInstance(account).putUsers(r.users, false);
                    MessagesController.getInstance(account).putChats(r.chats, false);
                    onSaved(account, r.gifts);
                }
                if (--left[0] == 0 && done != null) done.run();
            }));
        }
        if (left[0] == 0 && done != null) {
            AndroidUtilities.runOnUIThread(done);
        }
    }

    /** F1 K7: the sticker of a gift that left the catalog is fetched now — its file reference may not refresh later. */
    private static void preload(int account, List<TL_stars.StarGift> gifts) {
        if (gifts == null || gifts.isEmpty()) return;
        AndroidUtilities.runOnUIThread(() -> {
            for (TL_stars.StarGift g : gifts) {
                try {
                    final TLRPC.Document d = g.getDocument();
                    if (d == null) continue;
                    if (!FileLoader.getInstance(account).getPathToAttach(d, true).exists()) {
                        FileLoader.getInstance(account).loadFile(d, g, FileLoader.PRIORITY_LOW, 1);
                    }
                } catch (Throwable ignore) {
                }
            }
        });
    }

    // ---- query --------------------------------------------------------------------------------------------------

    /** Gifts not on sale: delisted and sold out; the most recently gone first. */
    public static ArrayList<Entry> list(int filter, int holiday) {
        ensureLoaded();
        final ArrayList<Entry> result = new ArrayList<>();
        synchronized (lock) {
            for (Entry e : entries.values()) {
                if (e.gift == null) continue;
                e.listedNow = catalogIds.contains(e.id);
                final boolean delisted = catalogIds.isEmpty() ? e.delistedAt != 0 : !e.listedNow;
                final boolean soldOut = e.isSoldOut();
                if (!delisted && !soldOut) continue;
                if (filter == FILTER_DELISTED && !delisted) continue;
                if (filter == FILTER_SOLD_OUT && (delisted || !soldOut)) continue;
                if (holiday != H_NONE && holidayOf(e) != holiday) continue;
                result.add(e);
            }
        }
        Collections.sort(result, (a, b) -> Integer.compare(goneAt(b), goneAt(a)));
        return result;
    }

    private static int goneAt(Entry e) {
        int t = e.delistedAt;
        if (e.gift != null && e.gift.last_sale_date > t) t = e.gift.last_sale_date;
        return t != 0 ? t : e.lastSeen;
    }

    /** holidays that actually occur in the archive, in calendar order */
    public static ArrayList<Integer> presentHolidays() {
        final ArrayList<Integer> result = new ArrayList<>();
        final boolean[] seen = new boolean[7];
        for (Entry e : list(FILTER_ALL, H_NONE)) {
            seen[holidayOf(e)] = true;
        }
        for (int h = 1; h < seen.length; h++) {
            if (seen[h]) result.add(h);
        }
        return result;
    }

    public static boolean isEmpty() {
        return list(FILTER_ALL, H_NONE).isEmpty();
    }

    // ---- presentation -------------------------------------------------------------------------------------------

    public static String emoji(TL_stars.StarGift gift) {
        final TLRPC.Document d = gift == null ? null : gift.getDocument();
        if (d == null || d.attributes == null) return "";
        for (TLRPC.DocumentAttribute a : d.attributes) {
            if ((a instanceof TLRPC.TL_documentAttributeSticker || a instanceof TLRPC.TL_documentAttributeCustomEmoji) && !TextUtils.isEmpty(a.alt)) {
                return a.alt.trim();
            }
        }
        return "";
    }

    private static String base(String emoji) {
        return emoji == null ? "" : emoji.replace("\uFE0F", "").replace("\u200D", "");
    }

    private static final String[][] NAMES = {
        // emoji, ru, en
        {"🧸", "Мишка", "Teddy Bear"}, {"💝", "Сердце в подарок", "Gift Heart"}, {"🎁", "Подарок", "Gift Box"},
        {"🌹", "Роза", "Rose"}, {"🎂", "Торт", "Cake"}, {"💐", "Букет", "Bouquet"}, {"🚀", "Ракета", "Rocket"},
        {"🏆", "Кубок", "Trophy"}, {"💍", "Кольцо", "Ring"}, {"💎", "Бриллиант", "Diamond"}, {"🍾", "Шампанское", "Champagne"},
        {"🎄", "Ёлка", "Christmas Tree"}, {"🎅", "Санта", "Santa"}, {"⛄", "Снеговик", "Snowman"}, {"☃", "Снеговик", "Snowman"},
        {"❄", "Снежинка", "Snowflake"}, {"🦌", "Олень", "Reindeer"}, {"🎆", "Салют", "Fireworks"}, {"🎇", "Бенгальский огонь", "Sparkler"},
        {"🥂", "Бокалы", "Toast"}, {"🎃", "Тыква", "Pumpkin"}, {"👻", "Привидение", "Ghost"}, {"💀", "Череп", "Skull"},
        {"🦇", "Летучая мышь", "Bat"}, {"🕷", "Паук", "Spider"}, {"🐰", "Кролик", "Bunny"}, {"🐣", "Цыплёнок", "Chick"},
        {"🥚", "Яйцо", "Egg"}, {"🌷", "Тюльпан", "Tulip"}, {"🌸", "Сакура", "Blossom"}, {"💘", "Сердце со стрелой", "Cupid Heart"},
        {"💖", "Сияющее сердце", "Sparkling Heart"}, {"💌", "Любовное письмо", "Love Letter"}, {"❤", "Сердце", "Heart"},
        {"🍀", "Клевер", "Clover"}, {"🍫", "Шоколад", "Chocolate"}, {"🍰", "Пирожное", "Cake Slice"}, {"🎈", "Шарик", "Balloon"},
        {"🎉", "Хлопушка", "Party Popper"}, {"🐸", "Лягушка", "Frog"}, {"🐶", "Щенок", "Puppy"}, {"🐱", "Котик", "Kitty"},
        {"⭐", "Звезда", "Star"}, {"🌟", "Звезда", "Glowing Star"}, {"🔥", "Огонь", "Fire"}, {"🍓", "Клубника", "Strawberry"},
        {"🍭", "Леденец", "Lollipop"}, {"🧁", "Капкейк", "Cupcake"}, {"🎀", "Бант", "Ribbon"}, {"👑", "Корона", "Crown"},
    };

    /** F1.5 local name: the server title when there is one, otherwise a name from the sticker's emoji. */
    public static String name(TL_stars.StarGift gift) {
        if (gift == null) return "";
        if (!TextUtils.isEmpty(gift.title)) return gift.title;
        final String e = base(emoji(gift));
        for (String[] n : NAMES) {
            if (!e.isEmpty() && e.startsWith(base(n[0]))) {
                return t(n[1], n[2]); // #97: follows the lowercase language file
            }
        }
        return t("Подарок", "Gift") + (e.isEmpty() ? "" : " " + emoji(gift));
    }

    private static final String NEW_YEAR = "🎄🎅⛄☃❄🦌🎆🎇🥂🍾🧣🔔🕯🤶";
    private static final String VALENTINE = "💝💘💖💗💓💞💕💌🌹💋❤";
    private static final String MARCH8 = "💐🌷🌸🌺🌼";
    private static final String EASTER = "🐰🐇🐣🐥🥚";
    private static final String HALLOWEEN = "🎃👻💀☠🦇🕷🕸🧛🧟🍬";
    private static final String BIRTHDAY = "🎂🎈🧁🍰🎉🎊";

    private static boolean emojiIn(String e, String set) {
        if (e.isEmpty()) return false;
        final int cp = e.codePointAt(0);
        return set.contains(new String(Character.toChars(cp)));
    }

    /** F1.4: by the sticker's emoji, then title keywords, then a short sale window around the holiday. */
    public static int holidayOf(Entry entry) {
        final TL_stars.StarGift g = entry.gift;
        if (g == null) return H_NONE;
        final String e = base(emoji(g));
        if (emojiIn(e, NEW_YEAR)) return H_NEW_YEAR;
        if (emojiIn(e, HALLOWEEN)) return H_HALLOWEEN;
        if (emojiIn(e, EASTER)) return H_EASTER;
        if (emojiIn(e, MARCH8)) return H_MARCH8;
        if (emojiIn(e, VALENTINE)) return H_VALENTINE;
        if (g.birthday || emojiIn(e, BIRTHDAY)) return H_BIRTHDAY;
        final String title = g.title == null ? "" : g.title.toLowerCase(Locale.ROOT);
        if (title.matches(".*(new year|christmas|xmas|santa|snow|winter|новог|рожде|ёлк|елк|санта|снег|зим).*")) return H_NEW_YEAR;
        if (title.matches(".*(valentine|love|heart|cupid|валентин|любов|сердц).*")) return H_VALENTINE;
        if (title.matches(".*(easter|bunny|пасх|кролик).*")) return H_EASTER;
        if (title.matches(".*(halloween|pumpkin|ghost|spooky|witch|хэллоуин|хеллоуин|тыкв|призрак|ведьм).*")) return H_HALLOWEEN;
        if (title.matches(".*(birthday|cake|день рожд|торт).*")) return H_BIRTHDAY;
        // a short sale (≤ 45 days) right around a fixed-date holiday
        if (g.first_sale_date != 0 && g.last_sale_date != 0 && g.last_sale_date - g.first_sale_date <= 45 * 86400) {
            final Calendar c = Calendar.getInstance();
            c.setTimeInMillis(g.first_sale_date * 1000L);
            final int m = c.get(Calendar.MONTH), d = c.get(Calendar.DAY_OF_MONTH);
            if (m == Calendar.DECEMBER && d >= 10 || m == Calendar.JANUARY && d <= 10) return H_NEW_YEAR;
            if (m == Calendar.FEBRUARY && d <= 14) return H_VALENTINE;
            if (m == Calendar.MARCH && d <= 8 || m == Calendar.FEBRUARY && d >= 25) return H_MARCH8;
            if (m == Calendar.OCTOBER && d >= 15) return H_HALLOWEEN;
        }
        return H_NONE;
    }

    public static String holidayName(int h) {
        switch (h) {
            case H_NEW_YEAR: return t("Новый год", "New Year");
            case H_VALENTINE: return t("14 февраля", "Valentine's Day");
            case H_MARCH8: return t("8 марта", "March 8");
            case H_EASTER: return t("Пасха", "Easter");
            case H_HALLOWEEN: return t("Хэллоуин", "Halloween");
            case H_BIRTHDAY: return t("День рождения", "Birthday");
        }
        return "";
    }

    public static String holidayEmoji(int h) {
        switch (h) {
            case H_NEW_YEAR: return "🎄";
            case H_VALENTINE: return "💝";
            case H_MARCH8: return "💐";
            case H_EASTER: return "🐰";
            case H_HALLOWEEN: return "🎃";
            case H_BIRTHDAY: return "🎂";
        }
        return "";
    }

    /** the archive entry for a gift (when it's there) */
    public static Entry get(long id) {
        ensureLoaded();
        synchronized (lock) {
            final Entry e = entries.get(id);
            if (e != null) e.listedNow = catalogIds.contains(id);
            return e;
        }
    }

    /** F1.5: what the server said when we tried to send an archived gift, in words. */
    public static String explainError(String code) {
        if (code == null) code = "";
        switch (code) {
            case "STARGIFT_INVALID":
            case "STARGIFT_NOT_FOUND":
                return t("Сервер больше не принимает этот подарок — его сняли с продажи.", "The server no longer accepts this gift — it has been taken off sale.");
            case "STARGIFT_USAGE_LIMITED":
                return t("Подарок распродан — свободных экземпляров не осталось.", "This gift is sold out — no copies are left.");
            case "STARGIFT_USER_USAGE_LIMITED":
                return t("Вы уже отправили максимум таких подарков.", "You have already sent the maximum number of these gifts.");
            case "PREMIUM_ACCOUNT_REQUIRED":
                return t("Этот подарок могут отправлять только подписчики Telegram Premium.", "Only Telegram Premium subscribers can send this gift.");
            case "USER_DISALLOWED_STARGIFTS":
            case "STARGIFT_PEER_INVALID":
                return t("Получатель не принимает такие подарки.", "The recipient doesn't accept gifts like this.");
            case "BALANCE_TOO_LOW":
                return t("Недостаточно звёзд.", "Not enough Stars.");
        }
        return t("Сервер отказал в отправке.", "The server refused to send it.");
    }
}
