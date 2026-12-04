package org.telegram.ui.iosgram;

import android.text.TextUtils;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC$TL_error;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_stars$TL_payments_savedStarGifts;
import org.telegram.tgnet.tl.TL_stars$getSavedStarGifts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramGiftArchive {
    private static final String BIRTHDAY = "🎂🎈🧁🍰🎉🎊";
    private static final String EASTER = "🐰🐇🐣🐥🥚";
    private static final String FILE = "iosgram_gift_archive.bin";
    public static final int FILTER_ALL = 0;
    public static final int FILTER_DELISTED = 1;
    public static final int FILTER_SOLD_OUT = 2;
    private static final String HALLOWEEN = "🎃👻💀☠🦇🕷🕸🧛🧟🍬";
    public static final int H_BIRTHDAY = 6;
    public static final int H_EASTER = 4;
    public static final int H_HALLOWEEN = 5;
    public static final int H_MARCH8 = 3;
    public static final int H_NEW_YEAR = 1;
    public static final int H_NONE = 0;
    public static final int H_VALENTINE = 2;
    private static final String MARCH8 = "💐🌷🌸🌺🌼";
    private static final String[][] NAMES = null;
    private static final String NEW_YEAR = "🎄🎅⛄☃❄🦌🎆🎇🥂🍾🧣🔔🕯🤶";
    private static final String VALENTINE = "💝💘💖💗💓💞💕💌🌹💋❤";
    private static final int VERSION = 1;
    private static final HashSet<Long> catalogIds = null;
    private static volatile boolean catalogKnown;
    private static final HashMap<Long, Entry> entries = null;
    private static boolean loaded;
    private static final Object lock = null;
    private static final HashSet<Integer> probedDialogs = null;
    private static boolean saveScheduled;

    public static final class Entry {
        public int delistedAt;
        public int firstSeen;
        public TL_stars.StarGift gift;
        public long id;
        public int lastSeen;
        public transient boolean listedNow;
        public boolean wasListed;

        public Entry() {
        }

        public boolean isDelisted() {
            if (this.listedNow == false) goto L5;
            return false;
        L5:
            if (this.delistedAt == 0) goto L7;
            return true;
        L7:
            if (this.wasListed == true) goto L9;
            return false;
        L9:
            if (IosgramGiftArchive.m3767$$Nest$sfgetcatalogKnown() == false) goto L16;
            return true;
        L16:
            return false;
        }

        public boolean isSoldOut() {
            TL_stars.StarGift r0 = this.gift;
            if (r0 != null) goto L5;
            return false;
        L5:
            if (r0.sold_out == false) goto L7;
            return true;
        L7:
            if (this.gift.limited == true) goto L9;
            return false;
        L9:
            if (this.gift.availability_remains > 0) goto L16;
            return true;
        L16:
            return false;
        }
    }

    public static /* synthetic */ void $r8$lambda$tfeeza7wps5iKTONMGiHbAH5EvA() {
        saveNow();
    }

    /* JADX INFO: renamed from: -$$Nest$sfgetcatalogKnown, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3767$$Nest$sfgetcatalogKnown() {
        return catalogKnown;
    }

    private IosgramGiftArchive() {
    }

    static {
        lock = new Object();
        entries = new HashMap();
        catalogIds = new HashSet();
        probedDialogs = new HashSet();
        NAMES = new String[][]{new String[]{"🧸", "Мишка", "Teddy Bear"}, new String[]{"💝", "Сердце в подарок", "Gift Heart"}, new String[]{"🎁", "Подарок", "Gift Box"}, new String[]{"🌹", "Роза", "Rose"}, new String[]{"🎂", "Торт", "Cake"}, new String[]{"💐", "Букет", "Bouquet"}, new String[]{"🚀", "Ракета", "Rocket"}, new String[]{"🏆", "Кубок", "Trophy"}, new String[]{"💍", "Кольцо", "Ring"}, new String[]{"💎", "Бриллиант", "Diamond"}, new String[]{"🍾", "Шампанское", "Champagne"}, new String[]{"🎄", "Ёлка", "Christmas Tree"}, new String[]{"🎅", "Санта", "Santa"}, new String[]{"⛄", "Снеговик", "Snowman"}, new String[]{"☃", "Снеговик", "Snowman"}, new String[]{"❄", "Снежинка", "Snowflake"}, new String[]{"🦌", "Олень", "Reindeer"}, new String[]{"🎆", "Салют", "Fireworks"}, new String[]{"🎇", "Бенгальский огонь", "Sparkler"}, new String[]{"🥂", "Бокалы", "Toast"}, new String[]{"🎃", "Тыква", "Pumpkin"}, new String[]{"👻", "Привидение", "Ghost"}, new String[]{"💀", "Череп", "Skull"}, new String[]{"🦇", "Летучая мышь", "Bat"}, new String[]{"🕷", "Паук", "Spider"}, new String[]{"🐰", "Кролик", "Bunny"}, new String[]{"🐣", "Цыплёнок", "Chick"}, new String[]{"🥚", "Яйцо", "Egg"}, new String[]{"🌷", "Тюльпан", "Tulip"}, new String[]{"🌸", "Сакура", "Blossom"}, new String[]{"💘", "Сердце со стрелой", "Cupid Heart"}, new String[]{"💖", "Сияющее сердце", "Sparkling Heart"}, new String[]{"💌", "Любовное письмо", "Love Letter"}, new String[]{"❤", "Сердце", "Heart"}, new String[]{"🍀", "Клевер", "Clover"}, new String[]{"🍫", "Шоколад", "Chocolate"}, new String[]{"🍰", "Пирожное", "Cake Slice"}, new String[]{"🎈", "Шарик", "Balloon"}, new String[]{"🎉", "Хлопушка", "Party Popper"}, new String[]{"🐸", "Лягушка", "Frog"}, new String[]{"🐶", "Щенок", "Puppy"}, new String[]{"🐱", "Котик", "Kitty"}, new String[]{"⭐", "Звезда", "Star"}, new String[]{"🌟", "Звезда", "Glowing Star"}, new String[]{"🔥", "Огонь", "Fire"}, new String[]{"🍓", "Клубника", "Strawberry"}, new String[]{"🍭", "Леденец", "Lollipop"}, new String[]{"🧁", "Капкейк", "Cupcake"}, new String[]{"🎀", "Бант", "Ribbon"}, new String[]{"👑", "Корона", "Crown"}};
    }

    private static int now() {
        return (int) (System.currentTimeMillis() / 1000);
    }

    private static File file() {
        return new File(ApplicationLoader.getFilesDirFixed(), "iosgram_gift_archive.bin");
    }

    private static void ensureLoaded() {
        Object r0 = lock;
        monitor-enter(r0);
    L49:
        th = move-exception;
        throw th;
    L5:
        if (loaded == false) goto L8;
        monitor-exit(r0);     // Catch: Throwable -> L49
        return;
    L8:
        loaded = true;     // Catch: Throwable -> L49
        File r2 = file();     // Catch: Throwable -> L49
        if (r2.exists() == true) goto L56;
        monitor-exit(r0);     // Catch: Throwable -> L49
        return;
    L56:
        DataInputStream r3 = new DataInputStream(new BufferedInputStream(new FileInputStream(r2)));     // Catch: Throwable -> L43
    L37:
        th = move-exception;
        r3.close();     // Catch: Throwable -> L40
    L42:
        throw th;     // Catch: Throwable -> L43
    L40:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L43
        goto L42
    L14:
        if (r3.readInt() == 1) goto L18;
        r3.close();     // Catch: Throwable -> L43
        monitor-exit(r0);     // Catch: Throwable -> L49
        return;
    L18:
        int r1 = r3.readInt();     // Catch: Throwable -> L37
        int r4 = 0;
    L19:
        if (r4 >= r1) goto L35;
        if (r4 >= 5000) goto L35;
        Entry r5 = new Entry();     // Catch: Throwable -> L37
        r5.id = r3.readLong();     // Catch: Throwable -> L37
        r5.firstSeen = r3.readInt();     // Catch: Throwable -> L37
        r5.lastSeen = r3.readInt();     // Catch: Throwable -> L37
        r5.delistedAt = r3.readInt();     // Catch: Throwable -> L37
        r5.wasListed = r3.readBoolean();     // Catch: Throwable -> L37
        int r6 = r3.readInt();     // Catch: Throwable -> L37
        if (r6 <= 0) goto L35;
        if (r6 > 524288) goto L35;
        byte[] r7 = new byte[r6];     // Catch: Throwable -> L37
        r3.readFully(r7);     // Catch: Throwable -> L37
        SerializedData r8 = new SerializedData(r7);     // Catch: Throwable -> L29
        r5.gift = TL_stars.StarGift.TLdeserialize(r8, r8.readInt32(false), false);     // Catch: Throwable -> L29
        r8.cleanup();     // Catch: Throwable -> L29
    L32:
        if ((r5.gift instanceof TL_stars.TL_starGift) == false) goto L34;
        entries.put(Long.valueOf(r5.id), r5);     // Catch: Throwable -> L37
    L34:
        r4 = r4 + 1;
    L30:
        r5.gift = null;     // Catch: Throwable -> L37
        goto L32
    L35:
        r3.close();     // Catch: Throwable -> L43
    L45:
        monitor-exit(r0);     // Catch: Throwable -> L49
        return;
    L43:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L49
        goto L45
    }

    private static void scheduleSave() {
        Object r0 = lock;
        monitor-enter(r0);
    L14:
        th = move-exception;
        throw th;
    L5:
        if (saveScheduled == false) goto L8;
        monitor-exit(r0);     // Catch: Throwable -> L14
        return;
    L8:
        saveScheduled = true;     // Catch: Throwable -> L14
        monitor-exit(r0);     // Catch: Throwable -> L14
        Utilities.globalQueue.postRunnable(new IosgramGiftArchive$$ExternalSyntheticLambda2(), 1500);
    }

    private static void saveNow() {
        Object r0 = lock;
        monitor-enter(r0);
        int r1 = 0;
        saveScheduled = false;     // Catch: Throwable -> L38
        ArrayList r2 = new ArrayList(entries.values());     // Catch: Throwable -> L38
        monitor-exit(r0);     // Catch: Throwable -> L38
        File r3 = file();
        File r4 = new File(r3.getParentFile(), "iosgram_gift_archive.bin.tmp");
        DataOutputStream r5 = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(r4)));     // Catch: Throwable -> L33
        r5.writeInt(1);     // Catch: Throwable -> L27
        ArrayList r6 = new ArrayList();     // Catch: Throwable -> L27
        ArrayList r7 = new ArrayList();     // Catch: Throwable -> L27
        Iterator r8 = r2.iterator();     // Catch: Throwable -> L27
        int r9 = 0;
    L12:
        if (r8.hasNext() == false) goto L17;
        Entry r10 = (Entry) r8.next();     // Catch: Throwable -> L27
        if (r10.gift == null) goto L12;
        SerializedData r11 = new SerializedData(r10.gift.getObjectSize());     // Catch: Throwable -> L40
        r10.gift.serializeToStream(r11);     // Catch: Throwable -> L40
        r6.add(r11.toByteArray());     // Catch: Throwable -> L40
        r11.cleanup();     // Catch: Throwable -> L40
        r7.add(r10);     // Catch: Throwable -> L40
        r9 = r9 + 1;
        goto L12
    L17:
        r5.writeInt(r9);     // Catch: Throwable -> L27
    L18:
        if (r1 >= r7.size()) goto L22;
        Entry r12 = (Entry) r7.get(r1);     // Catch: Throwable -> L27
        r5.writeLong(r12.id);     // Catch: Throwable -> L27
        r5.writeInt(r12.firstSeen);     // Catch: Throwable -> L27
        r5.writeInt(r12.lastSeen);     // Catch: Throwable -> L27
        r5.writeInt(r12.delistedAt);     // Catch: Throwable -> L27
        r5.writeBoolean(r12.wasListed);     // Catch: Throwable -> L27
        r5.writeInt(((byte[]) r6.get(r1)).length);     // Catch: Throwable -> L27
        r5.write((byte[]) r6.get(r1));     // Catch: Throwable -> L27
        r1 = r1 + 1;
        goto L18
    L22:
        r5.close();     // Catch: Throwable -> L33
        if (r4.renameTo(r3) == true) goto L56;
        r3.delete();
        r4.renameTo(r3);
        return;
    L56:
        return;
    L27:
        th = move-exception;
        r5.close();     // Catch: Throwable -> L30
    L32:
        throw th;     // Catch: Throwable -> L33
    L30:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L33
    L33:
        th = move-exception;
        FileLog.e(th);
        return;
    L38:
        th = move-exception;
        throw th;
    }

    private static Entry upsert(TL_stars.StarGift r4, int r5) {
        HashMap<Long, Entry> r0 = entries;
        Entry r1 = r0.get(Long.valueOf(r4.id));
        if (r1 != null) goto L5;
        r1 = new Entry();
        r1.id = r4.id;
        r1.firstSeen = r5;
        r0.put(Long.valueOf(r4.id), r1);
    L5:
        r1.lastSeen = Math.max(r1.lastSeen, r5);
        r1.gift = r4;
        return r1;
    }

    public static void onCatalog(int r9, List<TL_stars.StarGift> r10, List<TL_stars.StarGift> r11, boolean r12) {
        if (r11 != null) goto L4;
        return;
    L4:
        ensureLoaded();
        ArrayList r0 = new ArrayList();
        Object r1 = lock;
        monitor-enter(r1);
        int r2 = now();     // Catch: Throwable -> L47
        HashSet r3 = new HashSet();     // Catch: Throwable -> L47
        Iterator<TL_stars.StarGift> r13 = r11.iterator();     // Catch: Throwable -> L47
    L8:
        if (r13.hasNext() == false) goto L12;
        TL_stars.StarGift r4 = r13.next();     // Catch: Throwable -> L47
        if ((r4 instanceof TL_stars.TL_starGift) == false) goto L8;
        r3.add(Long.valueOf(r4.id));     // Catch: Throwable -> L47
        Entry r5 = upsert(r4, r2);     // Catch: Throwable -> L47
        r5.wasListed = true;     // Catch: Throwable -> L47
        r5.listedNow = true;     // Catch: Throwable -> L47
        r5.delistedAt = 0;     // Catch: Throwable -> L47
        goto L8
    L12:
        if (r10 == null) goto L25;
        Iterator<TL_stars.StarGift> r14 = r10.iterator();     // Catch: Throwable -> L47
    L15:
        if (r14.hasNext() == false) goto L25;
        TL_stars.StarGift r15 = r14.next();     // Catch: Throwable -> L47
        if ((r15 instanceof TL_stars.TL_starGift) == false) goto L15;
        if (r3.contains(Long.valueOf(r15.id)) == true) goto L15;
        Entry r6 = upsert(r15, r2);     // Catch: Throwable -> L47
        r6.wasListed = true;     // Catch: Throwable -> L47
        if (r12 == false) goto L15;
        if (r6.delistedAt != 0) goto L15;
        r6.delistedAt = r2;     // Catch: Throwable -> L47
        r0.add(r15);     // Catch: Throwable -> L47
    L25:
        if (r12 == false) goto L40;
        Iterator<Entry> r16 = entries.values().iterator();     // Catch: Throwable -> L47
    L28:
        if (r16.hasNext() == false) goto L38;
        Entry r17 = r16.next();     // Catch: Throwable -> L47
        if (r3.contains(Long.valueOf(r17.id)) == true) goto L28;
        r17.listedNow = false;     // Catch: Throwable -> L47
        if (r17.wasListed == false) goto L28;
        if (r17.delistedAt != 0) goto L28;
        r17.delistedAt = r2;     // Catch: Throwable -> L47
        if (r17.gift == null) goto L28;
        r0.add(r17.gift);     // Catch: Throwable -> L47
        goto L28
    L38:
        HashSet<Long> r18 = catalogIds;     // Catch: Throwable -> L47
        r18.clear();     // Catch: Throwable -> L47
        r18.addAll(r3);     // Catch: Throwable -> L47
        catalogKnown = true;     // Catch: Throwable -> L47
    L42:
        monitor-exit(r1);     // Catch: Throwable -> L47
        preload(r9, r0);
        scheduleSave();
        return;
    L40:
        if (catalogKnown == true) goto L42;
        catalogIds.addAll(r3);     // Catch: Throwable -> L47
    L47:
        th = move-exception;
        throw th;
    }

    public static void onSaved(int r9, List<TL_stars.SavedStarGift> r10) {
        if (r10 != null) goto L4;
        return;
    L4:
        if (r10.isEmpty() == true) goto L44;
        ensureLoaded();
        ArrayList r0 = new ArrayList();
        Object r1 = lock;
        monitor-enter(r1);
        int r2 = now();     // Catch: Throwable -> L30
        Iterator<TL_stars.SavedStarGift> r11 = r10.iterator();     // Catch: Throwable -> L30
        boolean r3 = false;
    L9:
        if (r11.hasNext() == false) goto L24;
        TL_stars.SavedStarGift r4 = r11.next();     // Catch: Throwable -> L30
        if (r4 == null) goto L9;
        if ((r4.gift instanceof TL_stars.TL_starGift) == false) goto L9;
        TL_stars.StarGift r5 = r4.gift;     // Catch: Throwable -> L30
        Entry r6 = entries.get(Long.valueOf(r5.id));     // Catch: Throwable -> L30
        if (catalogIds.contains(Long.valueOf(r5.id)) == true) goto L9;
        if (r6 != null) goto L18;
        r0.add(r5);     // Catch: Throwable -> L30
    L18:
        Entry r7 = upsert(r5, r2);     // Catch: Throwable -> L30
        if (catalogKnown == true) goto L21;
    L23:
        r3 = true;
        goto L9
    L21:
        if (r7.delistedAt != 0) goto L23;
        r7.delistedAt = r2;     // Catch: Throwable -> L30
        goto L23
    L24:
        monitor-exit(r1);     // Catch: Throwable -> L30
        if (r3 == false) goto L45;
        preload(r9, r0);
        scheduleSave();
        return;
    L45:
        return;
    L30:
        th = move-exception;
        throw th;
    }

    public static void probe(final int r8, long r9, final Runnable r11) {
        long r0 = UserConfig.getInstance(r8).getClientUserId();
        ArrayList r2 = new ArrayList();
        r2.add(Long.valueOf(r0));
        if (r9 != 0) goto L5;
    L7:
        final int[] r10 = {0};
        Iterator r1 = r2.iterator();
    L9:
        if (r1.hasNext() == false) goto L28;
        Long r3 = (Long) r1.next();
        int r4 = (((int) (r3.longValue() ^ (r3.longValue() >>> 32))) * 31) + r8;
        Object r5 = lock;
        monitor-enter(r5);
        HashSet<Integer> r6 = probedDialogs;     // Catch: Throwable -> L25
        if (r6.contains(Integer.valueOf(r4)) == true) goto L14;
        r6.add(Integer.valueOf(r4));     // Catch: Throwable -> L25
        monitor-exit(r5);     // Catch: Throwable -> L25
        TLRPC.InputPeer r7 = MessagesController.getInstance(r8).getInputPeer(r3.longValue());
        if (r7 == null) goto L9;
        if ((r7 instanceof TLRPC.TL_inputPeerEmpty) == true) goto L9;
        TL_stars$getSavedStarGifts r12 = new TL_stars$getSavedStarGifts();
        r12.peer = r7;
        r12.exclude_unique = true;
        r12.offset = "";
        r12.limit = 100;
        r10[0] = r10[0] + 1;
        ConnectionsManager.getInstance(r8).sendRequest(r12, new IosgramGiftArchive$$ExternalSyntheticLambda4(r8, r10, r11));
        goto L9
    L14:
        monitor-exit(r5);     // Catch: Throwable -> L25
    L25:
        th = move-exception;
        throw th;
    L28:
        if (r10[0] != 0) goto L44;
        if (r11 == null) goto L45;
        AndroidUtilities.runOnUIThread(r11);
        return;
    L45:
        return;
    L44:
        return;
    L5:
        if (r9 == r0) goto L7;
        r2.add(Long.valueOf(r9));
        goto L7
    }

    static /* synthetic */ void lambda$probe$1(final int r0, final int[] r1, final Runnable r2, final TLObject r3, TLRPC$TL_error r4) {
        AndroidUtilities.runOnUIThread(new IosgramGiftArchive$$ExternalSyntheticLambda0(r3, r0, r1, r2));
    }

    static /* synthetic */ void lambda$probe$0(TLObject r3, int r4, int[] r5, Runnable r6) {
        if ((r3 instanceof TL_stars$TL_payments_savedStarGifts) == false) goto L5;
        TL_stars$TL_payments_savedStarGifts r7 = (TL_stars$TL_payments_savedStarGifts) r3;
        MessagesController.getInstance(r4).putUsers(r7.users, false);
        MessagesController.getInstance(r4).putChats(r7.chats, false);
        onSaved(r4, r7.gifts);
    L5:
        int r8 = r5[0] - 1;
        r5[0] = r8;
        if (r8 != 0) goto L10;
        if (r6 == null) goto L11;
        r6.run();
        return;
    L11:
        return;
    }

    private static void preload(final int r1, final List<TL_stars.StarGift> r2) {
        if (r2 != null) goto L4;
        return;
    L4:
        if (r2.isEmpty() == true) goto L8;
        AndroidUtilities.runOnUIThread(new IosgramGiftArchive$$ExternalSyntheticLambda3(r2, r1));
        return;
    }

    static /* synthetic */ void lambda$preload$2(List r5, int r6) {
        Iterator r7 = r5.iterator();
    L4:
        if (r7.hasNext() == false) goto L12;
        TL_stars.StarGift r0 = (TL_stars.StarGift) r7.next();
        TLRPC.Document r1 = r0.getDocument();     // Catch: Throwable -> L13
        if (r1 == null) goto L4;
        if (FileLoader.getInstance(r6).getPathToAttach(r1, true).exists() == true) goto L4;
        FileLoader.getInstance(r6).loadFile(r1, r0, 0, 1);     // Catch: Throwable -> L13
        goto L4
    }

    public static ArrayList<Entry> list(int r7, int r8) {
        ensureLoaded();
        ArrayList<Entry> r0 = new ArrayList();
        Object r1 = lock;
        monitor-enter(r1);
        Iterator<Entry> r2 = entries.values().iterator();     // Catch: Throwable -> L35
    L6:
        if (r2.hasNext() == false) goto L30;
        Entry r3 = r2.next();     // Catch: Throwable -> L35
        if (r3.gift == null) goto L6;
        HashSet<Long> r4 = catalogIds;     // Catch: Throwable -> L35
        r3.listedNow = r4.contains(Long.valueOf(r3.id));     // Catch: Throwable -> L35
        boolean r5 = false;
        if (r4.isEmpty() == false) goto L15;
        if (r3.delistedAt != 0) goto L16;
    L17:
        boolean r6 = r3.isSoldOut();     // Catch: Throwable -> L35
        if (r5 == true) goto L20;
        if (r6 == false) goto L6;
    L20:
        if (r7 != 1) goto L23;
        if (r5 == false) goto L6;
    L23:
        if (r7 != 2) goto L26;
        if (r5 == true) goto L6;
        if (r6 == false) goto L6;
    L26:
        if (r8 == 0) goto L29;
        if (holidayOf(r3) != r8) goto L6;
    L29:
        r0.add(r3);     // Catch: Throwable -> L35
    L16:
        r5 = true;
        goto L17
    L15:
        if (r3.listedNow == true) goto L17;
    L30:
        monitor-exit(r1);     // Catch: Throwable -> L35
        Collections.sort(r0, new IosgramGiftArchive$$ExternalSyntheticLambda1());
        return r0;
    L35:
        th = move-exception;
        throw th;
    }

    static /* synthetic */ int lambda$list$3(Entry r0, Entry r1) {
        return Integer.compare(goneAt(r1), goneAt(r0));
    }

    private static int goneAt(Entry r2) {
        int r0 = r2.delistedAt;
        if (r2.gift != null) goto L5;
    L7:
        if (r0 == 0) goto L10;
        return r0;
    L10:
        return r2.lastSeen;
    L5:
        if (r2.gift.last_sale_date <= r0) goto L7;
        r0 = r2.gift.last_sale_date;
        goto L7
    }

    public static ArrayList<Integer> presentHolidays() {
        ArrayList<Integer> r0 = new ArrayList();
        boolean[] r2 = new boolean[7];
        Iterator<Entry> r3 = list(0, 0).iterator();
    L3:
        int r5 = 1;
        if (r3.hasNext() == false) goto L6;
        r2[holidayOf(r3.next())] = true;
    L6:
        if (r5 >= 7) goto L11;
        if (r2[r5] == false) goto L10;
        r0.add(Integer.valueOf(r5));
    L10:
        r5 = r5 + 1;
        goto L6
    L11:
        return r0;
    }

    public static boolean isEmpty() {
        return list(0, 0).isEmpty();
    }

    public static String emoji(TL_stars.StarGift r3) {
        if (r3 != null) goto L4;
        TLRPC.Document r4 = null;
    L6:
        if (r4 != null) goto L8;
    L20:
        return "";
    L8:
        if (r4.attributes == null) goto L20;
        Iterator r5 = r4.attributes.iterator();
    L11:
        if (r5.hasNext() == false) goto L20;
        TLRPC.DocumentAttribute r1 = (TLRPC.DocumentAttribute) r5.next();
        if ((r1 instanceof TLRPC.TL_documentAttributeSticker) == true) goto L17;
        if ((r1 instanceof TLRPC.TL_documentAttributeCustomEmoji) == false) goto L11;
    L17:
        if (TextUtils.isEmpty(r1.alt) == true) goto L11;
        return r1.alt.trim();
    L4:
        r4 = r3.getDocument();
        goto L6
    }

    private static String base(String r2) {
        if (r2 != null) goto L6;
        return "";
    L6:
        return r2.replace("️", "").replace("\u200d", "");
    }

    public static String name(TL_stars.StarGift r8) {
        String r0 = "";
        if (r8 != null) goto L6;
        return "";
    L6:
        if (TextUtils.isEmpty(r8.title) == false) goto L8;
        String r1 = base(emoji(r8));
        String[][] r2 = NAMES;
        int r3 = r2.length;
        int r5 = 0;
    L10:
        if (r5 >= r3) goto L18;
        String[] r6 = r2[r5];
        if (r1.isEmpty() == true) goto L17;
        if (r1.startsWith(base(r6[0])) == false) goto L17;
        return IosgramConfig.t(r6[1], r6[2]);
    L17:
        r5 = r5 + 1;
        goto L10
    L18:
        StringBuilder r4 = new StringBuilder();
        r4.append(IosgramConfig.t("Подарок", "Gift"));
        if (r1.isEmpty() == true) goto L21;
        r0 = " " + emoji(r8);
    L21:
        r4.append(r0);
        return r4.toString();
    L8:
        return r8.title;
    }

    private static boolean emojiIn(String r2, String r3) {
        if (r2.isEmpty() == false) goto L6;
        return false;
    L6:
        return r3.contains(new String(Character.toChars(r2.codePointAt(0))));
    }

    public static int holidayOf(Entry r12) {
        TL_stars.StarGift r13 = r12.gift;
        if (r13 != null) goto L5;
        return 0;
    L5:
        String r1 = base(emoji(r13));
        if (emojiIn(r1, "🎄🎅⛄☃❄🦌🎆🎇🥂🍾🧣🔔🕯🤶") == false) goto L9;
        return 1;
    L9:
        if (emojiIn(r1, "🎃👻💀☠🦇🕷🕸🧛🧟🍬") == false) goto L12;
        return 5;
    L12:
        if (emojiIn(r1, "🐰🐇🐣🐥🥚") == false) goto L15;
        return 4;
    L15:
        if (emojiIn(r1, "💐🌷🌸🌺🌼") == false) goto L18;
        return 3;
    L18:
        if (emojiIn(r1, "💝💘💖💗💓💞💕💌🌹💋❤") == false) goto L21;
        return 2;
    L21:
        if (r13.birthday == false) goto L23;
    L72:
        return 6;
    L23:
        if (emojiIn(r1, "🎂🎈🧁🍰🎉🎊") == true) goto L72;
        if (r13.title != null) goto L27;
        String r2 = "";
    L29:
        if (r2.matches(".*(new year|christmas|xmas|santa|snow|winter|новог|рожде|ёлк|елк|санта|снег|зим).*") == false) goto L32;
        return 1;
    L32:
        if (r2.matches(".*(valentine|love|heart|cupid|валентин|любов|сердц).*") == false) goto L35;
        return 2;
    L35:
        if (r2.matches(".*(easter|bunny|пасх|кролик).*") == false) goto L38;
        return 4;
    L38:
        if (r2.matches(".*(halloween|pumpkin|ghost|spooky|witch|хэллоуин|хеллоуин|тыкв|призрак|ведьм).*") == false) goto L41;
        return 5;
    L41:
        if (r2.matches(".*(birthday|cake|день рожд|торт).*") == false) goto L44;
        return 6;
    L44:
        if (r13.first_sale_date != 0) goto L46;
    L71:
        return 0;
    L46:
        if (r13.last_sale_date == 0) goto L71;
        if ((r13.last_sale_date - r13.first_sale_date) > 3888000) goto L71;
        Calendar r3 = Calendar.getInstance();
        r3.setTimeInMillis(((long) r13.first_sale_date) * 1000);
        int r14 = r3.get(2);
        int r4 = r3.get(5);
        if (r14 != 11) goto L52;
        if (r4 < 10) goto L52;
    L54:
        return 1;
    L52:
        if (r14 != 0) goto L55;
        if (r4 <= 10) goto L54;
    L55:
        if (r14 == 1) goto L57;
    L59:
        if (r14 == 2) goto L61;
    L62:
        if (r14 != 1) goto L67;
        if (r4 < 25) goto L67;
    L65:
        return 3;
    L67:
        if (r14 != 9) goto L71;
        if (r4 < 15) goto L71;
        return 5;
    L61:
        if (r4 <= 8) goto L65;
    L57:
        if (r4 > 14) goto L59;
        return 2;
    L27:
        r2 = r13.title.toLowerCase(Locale.ROOT);
        goto L29
    }

    public static String holidayName(int r1) {
        switch(r1) {
            case 1: goto L16;
            case 2: goto L14;
            case 3: goto L12;
            case 4: goto L10;
            case 5: goto L8;
            case 6: goto L6;
            default: goto L3;
        };
    L3:
        return "";
    L6:
        return IosgramConfig.t("День рождения", "Birthday");
    L8:
        return IosgramConfig.t("Хэллоуин", "Halloween");
    L10:
        return IosgramConfig.t("Пасха", "Easter");
    L12:
        return IosgramConfig.t("8 марта", "March 8");
    L14:
        return IosgramConfig.t("14 февраля", "Valentine's Day");
    L16:
        return IosgramConfig.t("Новый год", "New Year");
    }

    public static String holidayEmoji(int r0) {
        switch(r0) {
            case 1: goto L15;
            case 2: goto L13;
            case 3: goto L11;
            case 4: goto L9;
            case 5: goto L7;
            case 6: goto L5;
            default: goto L3;
        };
    L3:
        return "";
    L5:
        return "🎂";
    L7:
        return "🎃";
    L9:
        return "🐰";
    L11:
        return "💐";
    L13:
        return "💝";
    L15:
        return "🎄";
    }

    public static Entry get(long r3) {
        ensureLoaded();
        Object r0 = lock;
        monitor-enter(r0);
        Entry r1 = entries.get(Long.valueOf(r3));     // Catch: Throwable -> L11
        if (r1 == null) goto L7;
        r1.listedNow = catalogIds.contains(Long.valueOf(r3));     // Catch: Throwable -> L11
    L7:
        monitor-exit(r0);     // Catch: Throwable -> L11
        return r1;
    L11:
        th = move-exception;
        throw th;
    }

    public static String explainError(String r2) {
        if (r2 != null) goto L4;
        r2 = "";
    L4:
        r2.hashCode();
        byte r1 = -1;
        switch(r2.hashCode()) {
            case -1840358048: goto L29;
            case -1815975654: goto L26;
            case -1470066023: goto L23;
            case -1021885095: goto L20;
            case -417191489: goto L17;
            case -156880859: goto L14;
            case -39123162: goto L11;
            case 869446295: goto L8;
            default: goto L31;
        };
    L31:
        switch(r1) {
            case 0: goto L45;
            case 1: goto L43;
            case 2: goto L41;
            case 3: goto L43;
            case 4: goto L39;
            case 5: goto L37;
            case 6: goto L35;
            case 7: goto L45;
            default: goto L33;
        };
    L33:
        return IosgramConfig.t("Сервер отказал в отправке.", "The server refused to send it.");
    L35:
        return IosgramConfig.t("Недостаточно звёзд.", "Not enough Stars.");
    L37:
        return IosgramConfig.t("Вы уже отправили максимум таких подарков.", "You have already sent the maximum number of these gifts.");
    L39:
        return IosgramConfig.t("Подарок распродан — свободных экземпляров не осталось.", "This gift is sold out — no copies are left.");
    L41:
        return IosgramConfig.t("Этот подарок могут отправлять только подписчики Telegram Premium.", "Only Telegram Premium subscribers can send this gift.");
    L43:
        return IosgramConfig.t("Сервер больше не принимает этот подарок — его сняли с продажи.", "The server no longer accepts this gift — it has been taken off sale.");
    L45:
        return IosgramConfig.t("Получатель не принимает такие подарки.", "The recipient doesn't accept gifts like this.");
    L8:
        if (r2.equals("STARGIFT_PEER_INVALID") == false) goto L31;
        r1 = 7;
        goto L31
    L11:
        if (r2.equals("BALANCE_TOO_LOW") == false) goto L31;
        r1 = 6;
        goto L31
    L14:
        if (r2.equals("STARGIFT_USER_USAGE_LIMITED") == false) goto L31;
        r1 = 5;
        goto L31
    L17:
        if (r2.equals("STARGIFT_USAGE_LIMITED") == false) goto L31;
        r1 = 4;
        goto L31
    L20:
        if (r2.equals("STARGIFT_NOT_FOUND") == false) goto L31;
        r1 = 3;
        goto L31
    L23:
        if (r2.equals("PREMIUM_ACCOUNT_REQUIRED") == false) goto L31;
        r1 = 2;
        goto L31
    L26:
        if (r2.equals("STARGIFT_INVALID") == false) goto L31;
        r1 = 1;
        goto L31
    L29:
        if (r2.equals("USER_DISALLOWED_STARGIFTS") == false) goto L31;
        r1 = 0;
        goto L31
    }
}
