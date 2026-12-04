package org.telegram.ui.iosgram;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;
import java.io.BufferedOutputStream;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramExportWriters {
    private static final int MARGIN = 36;
    private static final int PAGE_H = 842;
    private static final int PAGE_W = 595;
    private final TextPaint boldPaint;
    private Canvas canvas;
    private final SimpleDateFormat dayFormat;
    private final SimpleDateFormat dayShort;
    private final IosgramExport ex;
    private final Paint fill;
    private final SimpleDateFormat fullFormat;
    private final Locale locale;
    private final Look look;
    private final IosgramExport.Options o;
    private PdfDocument.Page page;
    private int pageNumber;
    private PdfDocument pdf;
    private int pdfIn;
    private int pdfLink;
    private int pdfOut;
    private int pdfService;
    private int pdfText;
    private int pdfTime;
    private final HashMap<Long, String> senderAvatars;
    private final TextPaint smallPaint;
    private final TextPaint textPaint;
    private float y;
    private HashMap<Integer, String> zipMediaPaths;

    private static final class Ev {
        final TLRPC.MessageEntity e;
        final int end;
        final int start;

        Ev(TLRPC.MessageEntity r1, int r2, int r3) {
            this.e = r1;
            this.start = r2;
            this.end = r3;
        }
    }

    public static class Look {
        public int accent;
        public String avatar;
        public int[] avatar1;
        public int[] avatar2;
        public int background;
        public int check;
        public boolean dark;
        public int inBubble;
        public int linkIn;
        public int linkOut;
        public int[] names;
        public int outBubble;
        public int replyIn;
        public int replyOut;
        public int serviceBg;
        public int serviceText;
        public int textIn;
        public int textOut;
        public int timeIn;
        public int timeOut;
        public String wallpaper;

        public Look() {
            this.avatar1 = new int[7];
            this.avatar2 = new int[7];
            this.names = new int[7];
        }

        public static Look capture(IosgramExport r9) {
            Look r0 = new Look();
            r0.dark = Theme.isCurrentThemeDark();
            r0.inBubble = Theme.getColor(Theme.key_chat_inBubble);
            r0.outBubble = Theme.getColor(Theme.key_chat_outBubble);
            r0.textIn = Theme.getColor(Theme.key_chat_messageTextIn);
            r0.textOut = Theme.getColor(Theme.key_chat_messageTextOut);
            r0.timeIn = Theme.getColor(Theme.key_chat_inTimeText);
            r0.timeOut = Theme.getColor(Theme.key_chat_outTimeText);
            r0.linkIn = Theme.getColor(Theme.key_chat_messageLinkIn);
            r0.linkOut = Theme.getColor(Theme.key_chat_messageLinkOut);
            r0.replyIn = Theme.getColor(Theme.key_chat_inReplyLine);
            r0.replyOut = Theme.getColor(Theme.key_chat_outReplyLine);
            r0.check = Theme.getColor(Theme.key_chat_outSentCheck);
            r0.serviceBg = Theme.getColor(Theme.key_chat_serviceBackground);
            r0.serviceText = Theme.getColor(Theme.key_chat_serviceText);
            r0.accent = Theme.getColor(Theme.key_featuredStickers_addButton);
            if (r0.dark == false) goto L5;
            int r1 = -16777216;
        L6:
            r0.background = r1;
            int r2 = 0;
        L8:
            if (r2 >= 7) goto L11;
            r0.avatar1[r2] = Theme.getColor(Theme.keys_avatar_background[r2]);
            r0.avatar2[r2] = Theme.getColor(Theme.keys_avatar_background2[r2]);
            r0.names[r2] = Theme.getColor(Theme.keys_avatar_nameInMessage[r2]);
            r2 = r2 + 1;
            goto L8
        L11:
            if (r9.options.format == 1) goto L27;
        L26:
            return r0;
        L27:
            Drawable r3 = Theme.getCachedWallpaperNonBlocking();     // Catch: Throwable -> L16
            if (r3 == null) goto L29;
            int r4 = Math.round(Math.max(1.4f, AndroidUtilities.displaySize.y / Math.max(1, AndroidUtilities.displaySize.x)) * 540.0f);     // Catch: Throwable -> L16
            Bitmap r5 = Bitmap.createBitmap(540, r4, Bitmap.Config.ARGB_8888);     // Catch: Throwable -> L16
            Canvas r6 = new Canvas(r5);     // Catch: Throwable -> L16
            r6.drawColor(r0.background);     // Catch: Throwable -> L16
            Rect r7 = new Rect(r3.getBounds());     // Catch: Throwable -> L16
            r3.setBounds(0, 0, 540, r4);     // Catch: Throwable -> L16
            r3.draw(r6);     // Catch: Throwable -> L16
            r3.setBounds(r7);     // Catch: Throwable -> L16
            r0.wallpaper = "data:image/jpeg;base64," + IosgramExport.base64(IosgramExportWriters.compress(r5, Bitmap.CompressFormat.JPEG, 72));     // Catch: Throwable -> L16
            r5.recycle();     // Catch: Throwable -> L16
        L29:
        L24:
            th = move-exception;
            FileLog.e(th);
            goto L26
        L19:
            if (r9.user == null) goto L21;
            TLRPC.User r8 = r9.user;     // Catch: Throwable -> L24
        L22:
            r0.avatar = IosgramExportWriters.avatarDataUri(r9, r8, 120);     // Catch: Throwable -> L24
            goto L26
        L21:
            r8 = r9.chat;     // Catch: Throwable -> L24
        L16:
            th = move-exception;
            FileLog.e(th);
            goto L29
        L5:
            r1 = -2300178;
            goto L6
        }
    }

    private static final class MdMark {
        final boolean close;
        final int end;
        final int kind;
        final int pos;
        final int start;
        final String text;

        MdMark(int r1, int r2, int r3, boolean r4, String r5, int r6) {
            this.pos = r1;
            this.start = r2;
            this.end = r3;
            this.close = r4;
            this.text = r5;
            this.kind = r6;
        }
    }

    private float bottom() {
        return 806.0f;
    }

    static boolean isEmojiCp(int r1) {
        if (r1 < 126976) goto L7;
        if (r1 > 129791) goto L7;
        return true;
    L7:
        if (r1 < 9728) goto L11;
        if (r1 > 10175) goto L11;
        return true;
    L11:
        if (r1 < 11008) goto L15;
        if (r1 > 11263) goto L15;
        return true;
    L15:
        if (r1 != 65039) goto L17;
        return true;
    L17:
        if (r1 != 8205) goto L19;
        return true;
    L19:
        if (r1 != 8419) goto L21;
        return true;
    L21:
        if (r1 < 917536) goto L25;
        if (r1 > 917631) goto L25;
        return true;
    L25:
        if (r1 != 169) goto L27;
        return true;
    L27:
        if (r1 != 174) goto L29;
        return true;
    L29:
        if (r1 < 8592) goto L33;
        if (r1 > 8703) goto L33;
        return true;
    L33:
        if (r1 < 8960) goto L37;
        if (r1 > 9215) goto L37;
        return true;
    L37:
        if (r1 != 12336) goto L39;
        return true;
    L39:
        if (r1 != 12349) goto L41;
        return true;
    L41:
        if (r1 != 12951) goto L43;
        return true;
    L43:
        if (r1 == 12953) goto L61;
        return false;
    L61:
        return true;
    }

    static byte[] compress(Bitmap r1, Bitmap.CompressFormat r2, int r3) {
        ByteArrayOutputStream r0 = new ByteArrayOutputStream();
        r1.compress(r2, r3, r0);
        return r0.toByteArray();
    }

    static String avatarDataUri(IosgramExport r8, Object r9, int r10) {
        Bitmap r0 = null;
        if (r9 != null) goto L5;
        return null;
    L5:
        boolean r1 = r9 instanceof TLRPC.User;
        if (r1 == false) goto L13;
        TLRPC.User r3 = (TLRPC.User) r9;
        if (r3.photo == null) goto L13;
        if (r3.photo.photo_small == null) goto L13;
        File r4 = FileLoader.getInstance(r8.account).getPathToAttach(r3.photo.photo_small, true);
    L20:
        Bitmap r5 = Bitmap.createBitmap(r10, r10, Bitmap.Config.ARGB_8888);
        Canvas r6 = new Canvas(r5);
        if (r4 != null) goto L23;
    L25:
        if (r0 == null) goto L27;
        Paint r11 = new Paint(3);
        IosFonts.onNewPaint(r11);
        BitmapShader r12 = new BitmapShader(r0, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix r2 = new Matrix();
        float r13 = r10;
        float r7 = r13 / Math.min(r0.getWidth(), r0.getHeight());
        r2.setScale(r7, r7);
        r2.postTranslate((r13 - (r0.getWidth() * r7)) / 2.0f, (r13 - (r0.getHeight() * r7)) / 2.0f);
        r12.setLocalMatrix(r2);
        r11.setShader(r12);
        float r14 = r13 / 2.0f;
        r6.drawCircle(r14, r14, r14, r11);
        r0.recycle();
    L33:
        String r15 = "data:image/png;base64," + IosgramExport.base64(compress(r5, Bitmap.CompressFormat.PNG, 100));
        r5.recycle();
        return r15;
    L27:
        AvatarDrawable r16 = new AvatarDrawable();
        r16.setInfo(r8.account, (TLObject) r9);
        if (r1 == true) goto L30;
    L32:
        r16.setTextSize(Math.round(r10 * 0.4f));
        r16.setBounds(0, 0, r10, r10);
        r16.draw(r6);
        goto L33
    L30:
        if (UserObject.isUserSelf((TLRPC.User) r9) == false) goto L32;
        r16.setAvatarType(1);
        goto L32
    L23:
        if (r4.exists() == false) goto L25;
        r0 = BitmapFactory.decodeFile(r4.getAbsolutePath());
    L13:
        if ((r9 instanceof TLRPC.Chat) == false) goto L19;
        TLRPC.Chat r17 = (TLRPC.Chat) r9;
        if (r17.photo == null) goto L19;
        if (r17.photo.photo_small == null) goto L19;
        r4 = FileLoader.getInstance(r8.account).getPathToAttach(r17.photo.photo_small, true);
    L19:
        r4 = null;
        goto L20
    }

    public IosgramExportWriters(IosgramExport r3, Look r4) {
        this.senderAvatars = new HashMap();
        TextPaint r0 = new TextPaint(1);
        IosFonts.onNewPaint(r0);
        this.textPaint = r0;
        TextPaint r1 = new TextPaint(1);
        IosFonts.onNewPaint(r1);
        this.smallPaint = r1;
        TextPaint r2 = new TextPaint(1);
        IosFonts.onNewPaint(r2);
        this.boldPaint = r2;
        Paint r5 = new Paint(1);
        IosFonts.onNewPaint(r5);
        this.fill = r5;
        this.ex = r3;
        this.o = r3.options;
        this.look = r4;
        Locale r6 = LocaleController.getInstance().getCurrentLocale();     // Catch: Throwable -> L5
    L6:
        this.locale = r6;
        this.dayFormat = new SimpleDateFormat("d MMMM yyyy", r6);
        this.dayShort = new SimpleDateFormat("dd.MM.yyyy", r6);
        this.fullFormat = new SimpleDateFormat("dd.MM.yyyy HH:mm", r6);
        return;
    L5:
        r6 = Locale.getDefault();
        goto L6
    }

    private String time(int r6) {
        return LocaleController.getInstance().getFormatterDay().format(((long) r6) * 1000);
    L6:
        return new SimpleDateFormat("HH:mm", this.locale).format(new Date(((long) r6) * 1000));
    }

    private static int dayKey(int r5) {
        Calendar r0 = Calendar.getInstance();
        r0.setTimeInMillis(((long) r5) * 1000);
        return (r0.get(1) * 1000) + r0.get(6);
    }

    static String stripEmoji(String r4) {
        if (r4 != null) goto L5;
        return null;
    L5:
        StringBuilder r0 = new StringBuilder(r4.length());
        int r1 = 0;
    L7:
        if (r1 >= r4.length()) goto L13;
        int r2 = r4.codePointAt(r1);
        if (isEmojiCp(r2) == true) goto L11;
        r0.appendCodePoint(r2);
    L11:
        r1 = r1 + Character.charCount(r2);
        goto L7
    L13:
        return r0.toString();
    }

    private String clean(String r1) {
        if (r1 != null) goto L6;
        return "";
    L6:
        if (this.o.emoji == false) goto L9;
        return r1;
    L9:
        return stripEmoji(r1);
    }

    static String esc(String r4) {
        if (r4 != null) goto L5;
        return "";
    L5:
        StringBuilder r0 = new StringBuilder(r4.length() + 16);
        int r1 = 0;
    L7:
        if (r1 >= r4.length()) goto L25;
        char r2 = r4.charAt(r1);
        if (r2 == '\r') goto L23;
        if (r2 != '\"') goto L13;
        r0.append("&quot;");
        goto L23
    L13:
        if (r2 != '&') goto L15;
        r0.append("&amp;");
        goto L23
    L15:
        if (r2 != '<') goto L17;
        r0.append("&lt;");
        goto L23
    L17:
        if (r2 == '>') goto L19;
        r0.append(r2);
        goto L23
    L19:
        r0.append("&gt;");
    L23:
        r1 = r1 + 1;
        goto L7
    L25:
        return r0.toString();
    }

    private static String hex(int r3) {
        return String.format(Locale.US, "#%06X", new Object[]{Integer.valueOf(r3 & 16777215)});
    }

    private static String rgba(int r5, float r6) {
        return String.format(Locale.US, "rgba(%d,%d,%d,%.3f)", new Object[]{Integer.valueOf(Color.red(r5)), Integer.valueOf(Color.green(r5)), Integer.valueOf(Color.blue(r5)), Float.valueOf((r6 * Color.alpha(r5)) / 255.0f)});
    }

    private static String rgbaRaw(int r1) {
        return rgba(r1, 1.0f);
    }

    private int colorIndex(long r1) {
        return AvatarDrawable.getColorIndex(r1);
    }

    private boolean showNames() {
        return this.ex.group;
    }

    private String openTag(Ev r3, String r4) {
        TLRPC.MessageEntity r0 = r3.e;
        if ((r0 instanceof TLRPC.TL_messageEntityBold) == false) goto L7;
        return "<b>";
    L7:
        if ((r0 instanceof TLRPC.TL_messageEntityItalic) == false) goto L11;
        return "<i>";
    L11:
        if ((r0 instanceof TLRPC.TL_messageEntityUnderline) == false) goto L15;
        return "<u>";
    L15:
        if ((r0 instanceof TLRPC.TL_messageEntityStrike) == false) goto L19;
        return "<s>";
    L19:
        if ((r0 instanceof TLRPC.TL_messageEntityCode) == false) goto L23;
        return "<code>";
    L23:
        if ((r0 instanceof TLRPC.TL_messageEntityPre) == false) goto L27;
        return "<span class=\"pre\">";
    L27:
        if ((r0 instanceof TLRPC.TL_messageEntityBlockquote) == false) goto L31;
        return "<span class=\"q\">";
    L31:
        if ((r0 instanceof TLRPC.TL_messageEntitySpoiler) == false) goto L34;
        return "<span class=\"sp\" onclick=\"this.classList.add('on')\">";
    L34:
        String r5 = r4.substring(r3.start, r3.end);
        if (this.o.links == true) goto L37;
        return null;
    L37:
        if ((r0 instanceof TLRPC.TL_messageEntityTextUrl) == false) goto L43;
        if (r0.url == null) goto L43;
        return "<a href=\"" + esc(r0.url) + "\" target=\"_blank\" rel=\"noopener\">";
    L43:
        if ((r0 instanceof TLRPC.TL_messageEntityUrl) == false) goto L50;
        if (r5.matches("(?i)^[a-z][a-z0-9+.-]*://.*") == true) goto L48;
        r5 = "https://" + r5;
    L48:
        return "<a href=\"" + esc(r5) + "\" target=\"_blank\" rel=\"noopener\">";
    L50:
        if ((r0 instanceof TLRPC.TL_messageEntityEmail) == false) goto L54;
        return "<a href=\"mailto:" + esc(r5) + "\">";
    L54:
        if ((r0 instanceof TLRPC.TL_messageEntityMention) == false) goto L58;
        return "<a href=\"https://t.me/" + esc(r5.replace("@", "")) + "\" target=\"_blank\" rel=\"noopener\">";
    L58:
        if ((r0 instanceof TLRPC.TL_messageEntityPhone) == false) goto L62;
        return "<a href=\"tel:" + esc(r5) + "\">";
    L62:
        if ((r0 instanceof TLRPC.TL_messageEntityHashtag) == false) goto L64;
        return "<span class=\"lk\">";
    L64:
        if ((r0 instanceof TLRPC.TL_messageEntityCashtag) == false) goto L66;
        return "<span class=\"lk\">";
    L66:
        if ((r0 instanceof TLRPC.TL_messageEntityBotCommand) == false) goto L68;
        return "<span class=\"lk\">";
    L68:
        if ((r0 instanceof TLRPC.TL_messageEntityMentionName) == false) goto L70;
        return "<span class=\"lk\">";
    L70:
        if ((r0 instanceof TLRPC.TL_inputMessageEntityMentionName) == false) goto L79;
        return "<span class=\"lk\">";
    L79:
        return null;
    }

    private static String closeTag(String r3) {
        if (r3.startsWith("<a") == false) goto L7;
        return "</a>";
    L7:
        if (r3.startsWith("<span") == false) goto L11;
        return "</span>";
    L11:
        return "</" + r3.substring(1, r3.indexOf(62)).split(" ")[0] + ">";
    }

    String textHtml(String r17, ArrayList<TLRPC.MessageEntity> r18) {
        if (TextUtils.isEmpty(r17) == false) goto L6;
        return "";
    L6:
        int r2 = r17.length();
        ArrayList r3 = new ArrayList();
        if (r18 == null) goto L14;
        Iterator<TLRPC.MessageEntity> r5 = r18.iterator();
    L10:
        if (r5.hasNext() == false) goto L14;
        TLRPC.MessageEntity r6 = r5.next();
        int r7 = Math.max(0, Math.min(r2, r6.offset));
        int r8 = Math.max(r7, Math.min(r2, r6.offset + r6.length));
        if (r8 <= r7) goto L10;
        r3.add(new Ev(r6, r7, r8));
    L14:
        TreeSet r9 = new TreeSet();
        Iterator r10 = r3.iterator();
    L16:
        if (r10.hasNext() == false) goto L18;
        Ev r11 = (Ev) r10.next();
        r9.add(Integer.valueOf(r11.start));
        r9.add(Integer.valueOf(r11.end));
        goto L16
    L18:
        Collections.sort(r3, new IosgramExportWriters$$ExternalSyntheticLambda2());
        StringBuilder r12 = new StringBuilder(r2 + 64);
        ArrayList r13 = new ArrayList();
        ArrayList r14 = new ArrayList();
        int r15 = 0;
        int r16 = 0;
    L19:
        int r19 = 1;
        if (r15 > r2) goto L67;
        if (r9.contains(Integer.valueOf(r15)) == false) goto L59;
        Iterator r110 = r13.iterator();
        boolean r111 = false;
    L25:
        if (r110.hasNext() == false) goto L29;
        if (((Ev) r110.next()).end != r15) goto L25;
        r111 = true;
        goto L25
    L29:
        if (r111 == false) goto L51;
        ArrayList r112 = new ArrayList();
        ArrayList r113 = new ArrayList();
    L32:
        if (r13.isEmpty() == true) goto L45;
        int r114 = r13.size() - r19;
        Ev r115 = (Ev) r13.remove(r114);
        String r116 = (String) r14.remove(r114);
        int r117 = r19;
        r12.append(closeTag(r116));
        if (r115.end == r15) goto L36;
        r112.add(0, r115);
        r113.add(0, r116);
    L36:
        Iterator r118 = r13.iterator();
        int r119 = 0;
    L38:
        if (r118.hasNext() == false) goto L42;
        if (((Ev) r118.next()).end != r15) goto L38;
        r119 = r117;
        goto L38
    L42:
        if (r119 == 0) goto L45;
        r19 = r117;
    L45:
        int r120 = 0;
    L47:
        if (r120 >= r112.size()) goto L51;
        r12.append((String) r113.get(r120));
        r13.add((Ev) r112.get(r120));
        r14.add((String) r113.get(r120));
        r120 = r120 + 1;
    L51:
        if (r16 >= r3.size()) goto L59;
        if (((Ev) r3.get(r16)).start != r15) goto L59;
        int r121 = r16 + 1;
        Ev r122 = (Ev) r3.get(r16);
        String r123 = openTag(r122, r17);
        if (r123 == null) goto L57;
        r12.append(r123);
        r13.add(r122);
        r14.add(r123);
    L57:
        r16 = r121;
    L59:
        if (r15 == r2) goto L67;
        int r124 = r17.codePointAt(r15);
        int r125 = Character.charCount(r124);
        if (this.o.emoji == false) goto L63;
    L64:
        r12.append(esc(r17.substring(r15, r15 + r125)));
    L65:
        r15 = r15 + r125;
        goto L19
    L63:
        if (isEmojiCp(r124) == true) goto L65;
    L67:
        int r0 = r14.size() - 1;
    L68:
        if (r0 < 0) goto L71;
        r12.append(closeTag((String) r14.get(r0)));
        r0 = r0 - 1;
        goto L68
    L71:
        return r12.toString();
    }

    static /* synthetic */ int lambda$textHtml$0(Ev r2, Ev r3) {
        if (r2.start == r3.start) goto L7;
        return Integer.compare(r2.start, r3.start);
    L7:
        return Integer.compare(r3.end, r2.end);
    }

    private static String iconPath(int r0) {
        switch(r0) {
            case 1: goto L21;
            case 2: goto L19;
            case 3: goto L17;
            case 4: goto L19;
            case 5: goto L15;
            case 6: goto L13;
            case 7: goto L11;
            case 8: goto L19;
            case 9: goto L9;
            case 10: goto L7;
            case 11: goto L5;
            default: goto L3;
        };
    L3:
        return "<path d='M21 11l-9 9a5 5 0 0 1-7-7l9-9a3.5 3.5 0 0 1 5 5l-9 9a2 2 0 0 1-3-3l8-8'/>";
    L5:
        return "<path d='M6 20V10M12 20V4M18 20v-6'/>";
    L7:
        return "<circle cx='12' cy='8' r='4'/><path d='M4 21a8 8 0 0 1 16 0'/>";
    L9:
        return "<path d='M12 22s7-7.5 7-12a7 7 0 0 0-14 0c0 4.5 7 12 7 12z'/><circle cx='12' cy='10' r='2.5'/>";
    L11:
        return "<circle cx='12' cy='12' r='9'/><path d='M8 14s1.5 2 4 2 4-2 4-2M9 9h.01M15 9h.01'/>";
    L13:
        return "<path d='M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z'/><path d='M14 2v6h6'/>";
    L15:
        return "<path d='M9 18V5l11-2v13'/><circle cx='6' cy='18' r='3'/><circle cx='17' cy='16' r='3'/>";
    L17:
        return "<rect x='9' y='3' width='6' height='11' rx='3'/><path d='M5 11a7 7 0 0 0 14 0M12 18v3'/>";
    L19:
        return "<path d='M8 5v14l11-7z' fill='#fff' stroke='none'/>";
    L21:
        return "<rect x='3' y='5' width='18' height='14' rx='2'/><path d='M3 16l5-5 4 4 3-3 6 6'/><circle cx='16' cy='9' r='1.5'/>";
    }

    private static String icon(int r2) {
        return "<svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='#fff' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'>" + iconPath(r2) + "</svg>";
    }

    public void writeHtml(File r4, int r5, int r6, int r7, int r8, IosgramExport.Progress r9) throws Exception {
        this.zipMediaPaths = null;
        BufferedWriter r10 = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(r4), StandardCharsets.UTF_8), 65536);
        writeHtmlToWriter(r10, r5, r6, r7, r8, r9);     // Catch: Throwable -> L6
        r10.close();
        return;
    L6:
        th = move-exception;
        r10.close();     // Catch: Throwable -> L10
        throw th;
    L10:
        th = move-exception;
        th.addSuppressed(th);
        throw th;
    }

    public void writeZip(File r12, int r13, int r14, int r15, int r16, IosgramExport.Progress r17) throws Exception {
        this.zipMediaPaths = new HashMap();
        ZipOutputStream r2 = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(r12), 65536));     // Catch: Throwable -> L63
    L55:
        th = move-exception;
        r2.close();     // Catch: Throwable -> L59
    L86:
        throw th;     // Catch: Throwable -> L63
    L59:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L63
        throw th;     // Catch: Throwable -> L63
    L5:
        if (this.o.media != 0) goto L51;
        byte[] r0 = new byte[8192];     // Catch: Throwable -> L55
        int r3 = r13;
    L7:
        if (r3 >= r14) goto L51;
        if (this.ex.isCancelled() == true) goto L52;
        IosgramExport.Entry r4 = this.ex.entries.get(r3);     // Catch: Throwable -> L55
        if (r4.kind != 1) goto L20;
        if (r4.photoFile == null) goto L20;
        if (r4.photoFile.exists() == false) goto L20;
        byte[] r5 = IosgramExport.jpeg(r4.photoFile, 1280, 82);     // Catch: Throwable -> L55
        if (r5 == null) goto L50;
        String r6 = "media/photo_" + r4.id + ".jpg";     // Catch: Throwable -> L55
        r2.putNextEntry(new ZipEntry(r6));     // Catch: Throwable -> L55
        r2.write(r5);     // Catch: Throwable -> L55
        r2.closeEntry();     // Catch: Throwable -> L55
        this.zipMediaPaths.put(Integer.valueOf(r4.id), r6);     // Catch: Throwable -> L55
    L50:
        r3 = r3 + 1;     // Catch: Throwable -> L55
    L20:
        if (r4.docFile == null) goto L50;
        if (r4.docFile.exists() == false) goto L50;
        if (r4.docFile.length() <= 0) goto L50;
        if (r4.docFile.length() > 52428800) goto L50;
        if (r4.docName != null) goto L31;
        String r7 = "doc_" + r4.id;     // Catch: Throwable -> L55
    L33:
        if (r7.isEmpty() == false) goto L35;
        r7 = "doc_" + r4.id;     // Catch: Throwable -> L55
    L35:
        String r8 = "media/" + r4.id + "_" + r7;     // Catch: Throwable -> L55
        r2.putNextEntry(new ZipEntry(r8));     // Catch: Throwable -> L55
        FileInputStream r9 = new FileInputStream(r4.docFile);     // Catch: Throwable -> L55
    L70:
        int r10 = r9.read(r0);     // Catch: Throwable -> L42
        if (r10 <= 0) goto L40;
        r2.write(r0, 0, r10);     // Catch: Throwable -> L42
    L40:
        r9.close();     // Catch: Throwable -> L55
        r2.closeEntry();     // Catch: Throwable -> L55
        this.zipMediaPaths.put(Integer.valueOf(r4.id), r8);     // Catch: Throwable -> L55
    L42:
        th = move-exception;
        r9.close();     // Catch: Throwable -> L46
    L85:
        throw th;     // Catch: Throwable -> L55
    L46:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L55
        throw th;     // Catch: Throwable -> L55
    L31:
        r7 = r4.docName.replaceAll("[\\\\/:*?\"<>|\\r\\n]+", "_");     // Catch: Throwable -> L55
    L52:
        r2.close();     // Catch: Throwable -> L63
        this.zipMediaPaths = null;
        return;
    L51:
        r2.putNextEntry(new ZipEntry("index.html"));     // Catch: Throwable -> L55
        BufferedWriter r11 = new BufferedWriter(new OutputStreamWriter(r2, StandardCharsets.UTF_8), 65536);     // Catch: Throwable -> L55
        writeHtmlToWriter(r11, r13, r14, r15, r16, r17);     // Catch: Throwable -> L55
        r11.flush();     // Catch: Throwable -> L55
        r2.closeEntry();     // Catch: Throwable -> L55
    L63:
        th = move-exception;
        this.zipMediaPaths = null;
        throw th;
    }

    private void writeHtmlToWriter(Writer r19, int r20, int r21, int r22, int r23, final IosgramExport.Progress r24) throws Exception {
        IosgramExport.Summary r3 = this.ex.summary;
        StringBuilder r4 = new StringBuilder("<!DOCTYPE html>\n<html lang=\"");
        if (IosgramConfig.isRussian() == false) goto L5;
        String r5 = "ru";
    L6:
        r4.append(r5);
        r4.append("\"><head><meta charset=\"utf-8\">");
        r19.write(r4.toString());
        r19.write("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,viewport-fit=cover\">");
        r19.write("<meta name=\"generator\" content=\"iOSgram\">");
        StringBuilder r6 = new StringBuilder("<title>");
        r6.append(esc(this.ex.title));
        if (r23 <= 1) goto L9;
        String r10 = " (" + (r22 + 1) + "/" + r23 + ")";
    L10:
        r6.append(r10);
        r6.append("</title><style>");
        r19.write(r6.toString());
        writeCss(r19);
        r19.write("</style></head><body>");
        int r7 = r21 - r20;
        String r8 = r7 + " " + LocaleController.formatPluralString("messages", r7, new Object[0]).replaceAll("^\\d+\\s*", "");
        if (r23 <= 1) goto L13;
        r8 = r8 + ", " + IosgramConfig.t("часть ", "part ") + (r22 + 1) + "/" + r23;
    L13:
        r19.write("<header class=\"top\" id=\"top\"><div class=\"bar\" id=\"bar\">");
        r19.write("<div class=\"gl btn ghost\"></div>");
        r19.write("<div class=\"gl pill\">");
        if (this.look.avatar == null) goto L16;
        r19.write("<img class=\"hav\" alt=\"\" src=\"" + this.look.avatar + "\">");
    L16:
        r19.write("<div class=\"ht\"><div class=\"s1\">" + esc(r8) + "</div></div></div>");
        r19.write("<div class=\"btns\">");
        if (this.ex.stats == null) goto L20;
        if (r22 != 0) goto L20;
        r19.write("<button class=\"gl btn\" title=\"" + esc(IosgramConfig.t("Статистика", "Statistics")) + "\" onclick=\"stats(1)\"><svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='2.2' stroke-linecap='round'><path d='M6 20V11M12 20V5M18 20v-7'/></svg></button>");
    L20:
        r19.write("<button class=\"gl btn\" title=\"" + esc(IosgramConfig.t("Поиск", "Search")) + "\" onclick=\"openSearch()\"><svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='2.2' stroke-linecap='round'><circle cx='10.5' cy='10.5' r='6.5'/><path d='M20 20l-4.8-4.8'/></svg></button>");
        r19.write("</div></div>");
        r19.write("<div class=\"sbar\" id=\"sbar\"><div class=\"gl field\"><svg viewBox='0 0 24 24' width='18' height='18' fill='none' stroke='currentColor' stroke-width='2.4' stroke-linecap='round'><circle cx='10.5' cy='10.5' r='6.5'/><path d='M20 20l-4.8-4.8'/></svg>");
        r19.write("<input id=\"q\" type=\"search\" autocomplete=\"off\" placeholder=\"" + esc(IosgramConfig.t("Поиск", "Search")) + "\"></div>");
        r19.write("<button class=\"gl cancel\" onclick=\"closeSearch()\">" + esc(IosgramConfig.t("Отмена", "Cancel")) + "</button></div>");
        r19.write("</header>");
        r19.write("<main class=\"chat\" id=\"chat\">");
        r19.write("<section class=\"hero\">");
        if (this.look.avatar == null) goto L23;
        r19.write("<img class=\"hbig\" alt=\"\" src=\"" + this.look.avatar + "\">");
    L23:
        r19.write("<div class=\"hn\">" + esc(this.ex.title) + "</div><div class=\"hs\">" + esc(subtitle(r20, r21, r22, r23)) + "</div></section>");
        int r2 = -1;
        final int r9 = r20;
        int r11 = r9;
    L25:
        if (r9 >= r21) goto L88;
        if (this.ex.isCancelled() == true) goto L28;
        IosgramExport.Entry r12 = this.ex.entries.get(r9);
        int r13 = dayKey(r12.date);
        if (r13 == r2) goto L32;
        r19.write("<div class=\"day\"><span>" + esc(this.dayFormat.format(new Date(((long) r12.date) * 1000))) + "</span></div>");
        int r14 = r13;
    L34:
        if (r12.service == false) goto L38;
        r19.write("<div class=\"svc\" id=\"m" + r12.id + "\"><span class=\"tx\">" + esc(clean(r12.serviceText)) + "</span></div>");
        r9 = r9 + 1;
    L36:
        r11 = r11;
    L37:
        r2 = r14;
        goto L25
    L38:
        r9 = r9 + 1;
        if (r12.groupedId != 0) goto L41;
    L50:
        IosgramExport.Entry r15 = null;
        if (r9 >= r21) goto L53;
        IosgramExport.Entry r16 = this.ex.entries.get(r9);
    L54:
        if (r9 <= r20) goto L57;
        r15 = this.ex.entries.get(r9 - 1);
    L57:
        if (r15 != null) goto L59;
    L70:
        int r17 = r13;
        IosgramExport.Entry r18 = r16;
    L71:
        boolean r25 = true;
    L72:
        if (r18 != null) goto L74;
    L84:
        int r26 = r9;
        boolean r27 = true;
    L85:
        writeBubble(r19, r26, r9, r25, r27);
        if ((r9 - r11) < 100) goto L36;
        final int r28 = this.ex.entries.size();
        AndroidUtilities.runOnUIThread(new IosgramExportWriters$$ExternalSyntheticLambda5(r24, r9, r28));
        r11 = r9;
        goto L37
    L74:
        if (r18.service == true) goto L84;
        IosgramExport.Entry r110 = r18;
        if (r18.senderId != r12.senderId) goto L84;
        if (r110.out != r12.out) goto L84;
        if ((r110.date - r12.date) > 300) goto L84;
        if (dayKey(r110.date) != r17) goto L84;
        r26 = r9;
        r27 = false;
        goto L85
    L59:
        if (r15.service == true) goto L70;
        r18 = r16;
        if (r15.senderId == r12.senderId) goto L63;
    L69:
        r17 = r13;
        goto L71
    L63:
        if (r15.out != r12.out) goto L69;
        if ((r12.date - r15.date) > 300) goto L69;
        r17 = r13;
        if (dayKey(r15.date) != r17) goto L71;
        r25 = false;
        goto L72
    L53:
        r16 = null;
        goto L54
    L41:
        if (r12.kind != 1) goto L50;
    L42:
        if (r9 >= r21) goto L50;
        if (this.ex.entries.get(r9).groupedId != r12.groupedId) goto L50;
        if (this.ex.entries.get(r9).kind != 1) goto L50;
        if (dayKey(this.ex.entries.get(r9).date) != r13) goto L50;
        r9 = r9 + 1;
        goto L42
    L32:
        r14 = r2;
        goto L34
    L28:
        return;
    L88:
        if (r21 > r20) goto L90;
        r19.write("<div class=\"svc\"><span>" + esc(IosgramConfig.t("Нет сообщений по выбранным условиям", "No messages match the options")) + "</span></div>");
    L90:
        StringBuilder r29 = new StringBuilder("<div class=\"foot\"><span>");
        r29.append(esc(IosgramConfig.t("Экспортировано из ", "Exported from ") + "iOSgram, " + this.fullFormat.format(new Date())));
        r29.append("</span></div>");
        r19.write(r29.toString());
        r19.write("</main>");
        r19.write("<div class=\"gl nav\" id=\"nav\"><span id=\"cnt\"></span><button onclick=\"go(cur-1)\" aria-label=\"up\"><svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='2.4' stroke-linecap='round' stroke-linejoin='round'><path d='M6 15l6-6 6 6'/></svg></button><button onclick=\"go(cur+1)\" aria-label=\"down\"><svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='2.4' stroke-linecap='round' stroke-linejoin='round'><path d='M6 9l6 6 6-6'/></svg></button></div>");
        if (this.ex.stats == null) goto L94;
        if (r22 != 0) goto L94;
        writeStats(r19, this.ex.stats);
    L94:
        r19.write("<script>");
        writeJs(r19);
        r19.write("</script></body></html>");
        return;
    L9:
        r10 = "";
        goto L10
    L5:
        r5 = "en";
        goto L6
    }

    static /* synthetic */ void lambda$writeHtmlToWriter$1(IosgramExport.Progress r1, int r2, int r3) {
        r1.onProgress(r2, r3, 2);
    }

    private String subtitle(int r11, int r12, int r13, int r14) {
        int r0 = r12 - r11;
        StringBuilder r1 = new StringBuilder();
        r1.append(r0);
        r1.append(" ");
        String r4 = "";
        r1.append(LocaleController.formatPluralString("messages", r0, new Object[0]).replaceAll("^\\d+\\s*", ""));
        String r2 = r1.toString();
        if (r0 <= 0) goto L8;
        int r15 = this.ex.entries.get(r11).date;
        int r16 = this.ex.entries.get(r12 - 1).date;
        StringBuilder r3 = new StringBuilder();
        r3.append(r2);
        r3.append(", ");
        r3.append(this.dayShort.format(new Date(((long) r15) * 1000)));
        if (dayKey(r15) == dayKey(r16)) goto L7;
        r4 = " — " + this.dayShort.format(new Date(((long) r16) * 1000));
    L7:
        r3.append(r4);
        r2 = r3.toString();
    L8:
        if (r14 > 1) goto L10;
        return r2;
    L10:
        return r2 + ", " + IosgramConfig.t("часть ", "part ") + (r13 + 1) + "/" + r14;
    }

    private void writeCss(Writer r6) throws Exception {
        boolean r0 = this.look.dark;
        StringBuilder r1 = new StringBuilder(8000);
        r1.append(":root{--bg:");
        r1.append(hex(this.look.background));
        r1.append(";--in:");
        r1.append(rgbaRaw(this.look.inBubble));
        r1.append(";--out:");
        r1.append(rgbaRaw(this.look.outBubble));
        r1.append(";--tin:");
        r1.append(hex(this.look.textIn));
        r1.append(";--tout:");
        r1.append(hex(this.look.textOut));
        r1.append(";--mi:");
        r1.append(rgbaRaw(this.look.timeIn));
        r1.append(";--mo:");
        r1.append(rgbaRaw(this.look.timeOut));
        r1.append(";--li:");
        r1.append(hex(this.look.linkIn));
        r1.append(";--lo:");
        r1.append(hex(this.look.linkOut));
        r1.append(";--ri:");
        r1.append(hex(this.look.replyIn));
        r1.append(";--ro:");
        r1.append(hex(this.look.replyOut));
        r1.append(";--ck:");
        r1.append(hex(this.look.check));
        r1.append(";--svc:");
        r1.append(rgbaRaw(this.look.serviceBg));
        r1.append(";--svct:");
        r1.append(hex(this.look.serviceText));
        r1.append(";--acc:");
        r1.append(hex(this.look.accent));
        r1.append(";--glass:");
        if (r0 == false) goto L5;
        String r2 = "rgba(30,30,32,.72)";
    L6:
        r1.append(r2);
        r1.append(";--label:");
        String r3 = "#fff";
        String r4 = "#000";
        if (r0 == false) goto L9;
        String r5 = "#fff";
    L10:
        r1.append(r5);
        r1.append(";--sec:");
        if (r0 == false) goto L13;
        String r7 = "rgba(235,235,245,.6)";
    L14:
        r1.append(r7);
        r1.append(";--sheet:");
        if (r0 == false) goto L17;
        String r8 = "#1C1C1E";
    L18:
        r1.append(r8);
        r1.append(";--card:");
        if (r0 == false) goto L21;
        r3 = "#2C2C2E";
    L21:
        r1.append(r3);
        r1.append(";--sep:");
        if (r0 == false) goto L24;
        String r9 = "rgba(84,84,88,.6)";
    L25:
        r1.append(r9);
        r1.append("}*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}html{background:var(--bg)}body{margin:0;min-height:100vh;font:16px/1.32 -apple-system,BlinkMacSystemFont,'SF Pro Text','Helvetica Neue',Roboto,'Segoe UI',Arial,'Noto Sans','Noto Sans Symbols','Noto Sans Symbols 2','Noto Sans Math','STIX Two Math','Cambria Math','Segoe UI Symbol','Apple Symbols','Noto Color Emoji','Apple Color Emoji','Segoe UI Emoji',sans-serif;color:var(--label);-webkit-font-smoothing:antialiased;");
        if (this.look.wallpaper == null) goto L28;
        r1.append("background:var(--bg) url(");
        r1.append(this.look.wallpaper);
        r1.append(") center/cover fixed}");
    L32:
        r1.append(".gl{background:var(--glass);-webkit-backdrop-filter:blur(22px) saturate(1.8);backdrop-filter:blur(22px) saturate(1.8);box-shadow:0 2px 14px rgba(0,0,0,.12),inset 0 0 0 .5px rgba(255,255,255,");
        if (r0 == false) goto L35;
        String r10 = ".08";
    L36:
        r1.append(r10);
        r1.append(")}.top{position:sticky;top:0;z-index:20;padding:8px 10px 6px;padding-top:max(8px,env(safe-area-inset-top))}.bar,.sbar{max-width:780px;margin:0 auto;display:flex;align-items:center;gap:8px}.sbar{display:none}body.s .bar{display:none}body.s .sbar{display:flex}.pill{flex:0 1 auto;min-width:0;margin:0 auto;display:flex;align-items:center;gap:9px;padding:4px 18px 4px 4px;border-radius:26px;height:52px}.hav{width:44px;height:44px;border-radius:50%;flex:none}.ht{min-width:0}.ht .t{font-weight:600;font-size:16px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.ht .s1{font-weight:600;font-size:15px;white-space:nowrap}.hero{text-align:center;padding:16px 20px;margin:6px auto 12px;max-width:420px;border-radius:24px;background:var(--in)}.hbig{width:84px;height:84px;border-radius:50%;display:block;margin:0 auto 10px}.hn{font-weight:700;font-size:22px;line-height:1.2;overflow-wrap:anywhere;color:var(--tin)}.hs{font-size:14px;color:var(--mi);margin-top:3px}.ht .s{font-size:12.5px;color:var(--sec);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.btns{display:flex;gap:8px;flex:none}.btn{width:44px;height:44px;border-radius:22px;border:0;display:flex;align-items:center;justify-content:center;color:var(--label);cursor:pointer;flex:none;padding:0}.ghost{visibility:hidden}.bar .ghost{width:44px}.field{flex:1;display:flex;align-items:center;gap:6px;height:44px;border-radius:22px;padding:0 14px;color:var(--sec)}.field input{flex:1;border:0;background:none;outline:none;font:inherit;font-size:17px;color:var(--label);min-width:0}.field input::-webkit-search-cancel-button{opacity:.6}.cancel{height:44px;border:0;border-radius:22px;padding:0 16px;font:inherit;font-size:17px;color:var(--label);cursor:pointer}.chat{max-width:780px;margin:0 auto;padding:4px 8px 90px}.day{position:sticky;top:72px;z-index:5;text-align:center;margin:10px 0 8px;pointer-events:none}.day span,.svc span,.foot span{display:inline-block;padding:3px 10px;border-radius:13px;background:var(--svc);color:var(--svct);font-size:13.5px;font-weight:500;-webkit-backdrop-filter:blur(12px);backdrop-filter:blur(12px);max-width:86%}.svc,.foot{text-align:center;margin:8px 0}.foot{margin-top:20px;opacity:.85}.row{display:flex;align-items:flex-end;margin:0 0 2px}.row.out{justify-content:flex-end}.row.last{margin-bottom:8px}.av{width:36px;height:36px;border-radius:50%;flex:none;margin:0 6px 0 2px;color:#fff;font-size:14.5px;font-weight:600;display:flex;align-items:center;justify-content:center;overflow:hidden}.av img{width:100%;height:100%}.av.e{visibility:hidden}.b{position:relative;max-width:min(80%,480px);min-width:64px;padding:6px 11px 7px 12px;border-radius:18px;background:var(--in);color:var(--tin);overflow-wrap:anywhere}.out .b{background:var(--out);color:var(--tout)}.in.last .b{border-bottom-left-radius:5px}.out.last .b{border-bottom-right-radius:5px}.last .b::before{content:'';position:absolute;bottom:0;width:17px;height:21px;background:inherit;-webkit-mask:url(\"data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 17 21'%3E%3Cpath d='M17 0v21H4c-2.2 0-3.7-.6-4-1 3.8-1.2 6.7-4.3 7-9.5V0z'/%3E%3C/svg%3E\") no-repeat;mask:url(\"data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 17 21'%3E%3Cpath d='M17 0v21H4c-2.2 0-3.7-.6-4-1 3.8-1.2 6.7-4.3 7-9.5V0z'/%3E%3C/svg%3E\") no-repeat}.in.last .b::before{left:-6px}.out.last .b::before{right:-6px;transform:scaleX(-1)}.nm{font-weight:600;font-size:14.5px;margin-bottom:1px}.stk{display:block;width:160px;height:160px;object-fit:contain;margin:2px 0}.au{display:block;width:240px;max-width:100%;height:36px;margin-top:6px}.rnd{display:block;width:200px;height:200px;border-radius:50%;object-fit:cover;margin-top:6px}.dl{display:inline-block;margin-top:4px;font-weight:600}.tx{white-space:pre-wrap}.b a,.lk{color:var(--li);text-decoration:none}.out .b a,.out .lk{color:var(--lo)}.b a:hover{text-decoration:underline}code{font:14px ui-monospace,'SF Mono',Menlo,Consolas,monospace}.pre{display:block;font:13.5px/1.35 ui-monospace,'SF Mono',Menlo,Consolas,monospace;background:rgba(127,127,127,.14);padding:6px 9px;border-radius:9px;margin:3px 0;white-space:pre-wrap}.q{display:block;border-left:3px solid var(--ri);background:rgba(127,127,127,.1);padding:3px 9px;margin:3px 0;border-radius:5px}.out .q{border-color:var(--ro)}.sp{background:currentColor;border-radius:4px;cursor:pointer;transition:background .25s}.sp.on{background:none}.m{float:right;position:relative;top:7px;margin:0 -3px 0 10px;font-size:11.5px;line-height:15px;color:var(--mi);white-space:nowrap;user-select:none}.out .m{color:var(--mo)}.m .ck{color:var(--ck);margin-left:2px;letter-spacing:-4px}.m.ov{position:absolute;right:8px;bottom:7px;top:auto;float:none;margin:0;background:rgba(0,0,0,.45);color:#fff;border-radius:10px;padding:1px 7px}.m.ov .ck{color:#fff}.fw{font-size:14.5px;color:var(--li);margin-bottom:2px}.out .fw{color:var(--lo)}.fw b{font-weight:600}.rp{display:block;border-left:3px solid var(--ri);border-radius:6px;padding:3px 8px;margin:2px 0 5px;background:");
        r1.append(rgba(this.look.replyIn, 0.12f));
        r1.append(";color:inherit;text-decoration:none!important;font-size:14.5px;line-height:1.25}.out .rp{border-color:var(--ro);background:");
        r1.append(rgba(this.look.replyOut, 0.14f));
        r1.append("}.rp b{display:block;color:var(--ri);font-weight:600}.out .rp b{color:var(--ro)}.rp span{display:block;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;opacity:.85}.b.ph{padding:3px}.b.ph .nm,.b.ph .fw,.b.ph .rp{margin-left:8px;margin-right:8px}.b.ph .cap{padding:4px 8px 3px}.grid{display:grid;gap:2px;border-radius:15px;overflow:hidden}.grid img{width:100%;height:100%;object-fit:cover;display:block;cursor:zoom-in}.grid.n1 img{max-height:520px;object-fit:contain;background:rgba(0,0,0,.05)}.grid.n2{grid-template-columns:1fr 1fr}.grid.n2 img,.grid.n3 img,.grid.nm img{aspect-ratio:1}.grid.n3{grid-template-columns:1fr 1fr 1fr}.grid.nm{grid-template-columns:1fr 1fr}.att{display:flex;align-items:center;gap:10px;margin:2px 0}.att i{width:42px;height:42px;border-radius:50%;background:var(--acc);display:flex;align-items:center;justify-content:center;flex:none}.out .att i{background:var(--lo)}.att b{font-weight:500}.att a{display:block;font-size:13.5px}.poll{margin:6px 0 0;padding:0;list-style:none}.poll li{padding:5px 0;border-top:.5px solid var(--sep)}.poll li::before{content:'';display:inline-block;width:14px;height:14px;border-radius:50%;border:1.5px solid currentColor;opacity:.5;margin-right:8px;vertical-align:-2px}.lp{border-left:3px solid var(--ri);border-radius:6px;padding:4px 8px;margin:5px 0 2px;background:");
        r1.append(rgba(this.look.replyIn, 0.1f));
        r1.append(";font-size:14.5px}.out .lp{border-color:var(--ro);background:");
        r1.append(rgba(this.look.replyOut, 0.12f));
        r1.append("}.lp .ls{color:var(--ri);font-weight:600}.out .lp .ls{color:var(--ro)}.lp .lt{font-weight:600}.mid{font-size:11px;opacity:.55;margin-left:6px}mark{background:rgba(255,214,10,.55);color:inherit;border-radius:3px}mark.cur{background:#FF9F0A;color:#000}.flash .b{animation:fl 1.4s}@keyframes fl{0%,40%{filter:brightness(.8)}100%{filter:none}}.nav{position:fixed;left:50%;transform:translateX(-50%);bottom:max(14px,env(safe-area-inset-bottom));display:none;align-items:center;gap:4px;height:48px;border-radius:24px;padding:0 6px 0 18px;z-index:30;color:var(--label);font-size:15px}body.s .nav{display:flex}.nav span{min-width:110px}.nav button{width:40px;height:40px;border:0;border-radius:20px;background:none;color:var(--acc);cursor:pointer;display:flex;align-items:center;justify-content:center}.lbx{position:fixed;inset:0;background:rgba(0,0,0,.9);display:none;align-items:center;justify-content:center;z-index:50;cursor:zoom-out}.lbx img{max-width:96vw;max-height:94vh}.lbx.on{display:flex}.st{position:fixed;inset:0;z-index:40;display:none;background:rgba(0,0,0,.4)}.st.on{display:block}.sh{position:absolute;left:0;right:0;bottom:0;top:max(24px,env(safe-area-inset-top));max-width:780px;margin:0 auto;background:var(--sheet);border-radius:38px 38px 0 0;overflow:auto;padding:0 0 40px;color:var(--label);animation:up .35s cubic-bezier(.2,.9,.3,1)}@keyframes up{from{transform:translateY(100%)}to{transform:none}}.shh{position:sticky;top:0;display:flex;align-items:center;justify-content:center;height:64px;background:var(--sheet);z-index:2;font-weight:600;font-size:17px}.x{position:absolute;left:16px;top:10px;width:44px;height:44px;border-radius:22px;border:0;background:rgba(120,120,128,.18);color:var(--label);cursor:pointer;display:flex;align-items:center;justify-content:center}.hd{font-size:13px;text-transform:uppercase;color:var(--sec);margin:22px 32px 7px}.cd{background:var(--card);border-radius:26px;margin:0 16px;padding:4px 0;overflow:hidden}.cd.p{padding:16px}.rw{display:flex;justify-content:space-between;align-items:center;min-height:48px;padding:0 20px;position:relative}.rw+.rw::before{content:'';position:absolute;top:0;left:20px;right:0;border-top:.5px solid var(--sep)}.rw .v{color:var(--sec)}.big{display:flex;gap:10px;margin:0 16px}.big>div{flex:1;background:var(--card);border-radius:22px;padding:14px 16px}.big b{display:block;font-size:26px;font-weight:700}.big span{font-size:13px;color:var(--sec)}.bars{display:flex;align-items:flex-end;gap:3px;height:120px}.bars div{flex:1;background:var(--acc);border-radius:4px 4px 2px 2px;min-height:2px;position:relative}.bl{display:flex;gap:3px;margin-top:6px;font-size:10.5px;color:var(--sec)}.bl span{flex:1;text-align:center}.chips{display:flex;flex-wrap:wrap;gap:8px}.chips span{background:rgba(120,120,128,.14);border-radius:16px;padding:6px 12px;font-size:15px}.chips small{color:var(--sec);margin-left:5px}@media (max-width:520px){.b{max-width:86%}.big{flex-wrap:wrap}.big>div{min-width:40%}}");
        r6.write(r1.toString());
        return;
    L35:
        r10 = ".5";
        goto L36
    L28:
        r1.append("background:");
        if (r0 == true) goto L31;
        r4 = "linear-gradient(160deg,#dbe8c4,#a9cba3 40%,#d8d6a2)";
    L31:
        r1.append(r4);
        r1.append(" fixed}");
        goto L32
    L24:
        r9 = "rgba(60,60,67,.29)";
        goto L25
    L17:
        r8 = "#F2F2F7";
        goto L18
    L13:
        r7 = "rgba(60,60,67,.6)";
        goto L14
    L9:
        r5 = "#000";
        goto L10
    L5:
        r2 = "rgba(255,255,255,.72)";
        goto L6
    }

    private String senderAvatar(long r6, String r8) {
        String r1 = this.senderAvatars.get(Long.valueOf(r6));
        if (r1 == null) goto L5;
        return r1;
    L5:
        String r2 = null;
        if (this.o.media == 0) goto L8;
    L39:
        if (r2 != null) goto L51;
        StringBuilder r0 = new StringBuilder();
        if (r8 != null) goto L43;
        r8 = "";
    L43:
        String[] r9 = r8.trim().split("\\s+");
        int r3 = 0;
    L45:
        if (r3 >= Math.min(2, r9.length)) goto L50;
        if (r9[r3].isEmpty() == true) goto L49;
        r0.appendCodePoint(r9[r3].codePointAt(0));
    L49:
        r3 = r3 + 1;
        goto L45
    L50:
        r2 = esc(r0.toString().toUpperCase(this.locale));
    L51:
        int r10 = colorIndex(r6);
        String r11 = "style=\"background:linear-gradient(" + hex(this.look.avatar1[r10]) + "," + hex(this.look.avatar2[r10]) + ")\">" + r2;
        this.senderAvatars.put(Long.valueOf(r6), r11);
        return r11;
    L8:
        if (this.senderAvatars.size() >= 300) goto L39;
        IosgramExport r4 = this.ex;     // Catch: Throwable -> L37
        if (r6 <= 0) goto L13;
        TLRPC.User r5 = MessagesController.getInstance(r4.account).getUser(Long.valueOf(r6));     // Catch: Throwable -> L37
    L15:
        if ((r5 instanceof TLRPC.User) == false) goto L22;
        if (r5.photo == null) goto L22;
        if (r5.photo.photo_small == null) goto L22;
        File r7 = FileLoader.getInstance(this.ex.account).getPathToAttach(r5.photo.photo_small, true);     // Catch: Throwable -> L37
    L29:
        if (r7 != null) goto L31;
    L33:
        byte[] r12 = null;
    L34:
        if (r12 == null) goto L39;
        r2 = "<img alt=\"\" src=\"data:image/jpeg;base64," + IosgramExport.base64(r12) + "\">";     // Catch: Throwable -> L37
        goto L39
    L31:
        if (r7.exists() == false) goto L33;
        r12 = IosgramExport.jpeg(r7, 72, 80);     // Catch: Throwable -> L37
    L22:
        if ((r5 instanceof TLRPC.Chat) == true) goto L24;
    L28:
        r7 = null;
        goto L29
    L24:
        if (((TLRPC.Chat) r5).photo == null) goto L28;
        if (((TLRPC.Chat) r5).photo.photo_small == null) goto L28;
        r7 = FileLoader.getInstance(this.ex.account).getPathToAttach(((TLRPC.Chat) r5).photo.photo_small, true);     // Catch: Throwable -> L37
        goto L29
    L13:
        r5 = MessagesController.getInstance(r4.account).getChat(Long.valueOf(-r6));     // Catch: Throwable -> L37
    L37:
        th = move-exception;
        FileLog.e(th);
        goto L39
    }

    private void writeBubble(Writer r25, int r26, int r27, boolean r28, boolean r29) throws Exception {
        int r1 = r27;
        IosgramExport.Entry r2 = this.ex.entries.get(r26);
        StringBuilder r4 = new StringBuilder(512);
        r4.append("<div class=\"row ");
        if (r2.out == false) goto L5;
        String r5 = "out";
    L6:
        r4.append(r5);
        String r6 = "";
        if (r29 == false) goto L9;
        String r7 = " last";
    L10:
        r4.append(r7);
        r4.append("\" id=\"m");
        r4.append(r2.id);
        r4.append("\">");
        if (showNames() == true) goto L13;
    L15:
        boolean r8 = false;
    L16:
        String r10 = "</div>";
        if (r8 == false) goto L21;
        if (r29 == false) goto L20;
        r4.append("<div class=\"av\" ");
        r4.append(senderAvatar(r2.senderId, r2.sender));
        r4.append("</div>");
        goto L21
    L20:
        r4.append("<div class=\"av e\"></div>");
    L21:
        ArrayList r11 = new ArrayList();
        if (this.o.media != 0) goto L39;
        int r12 = r26;
    L24:
        if (r12 >= r1) goto L39;
        IosgramExport.Entry r14 = this.ex.entries.get(r12);
        if (r14.kind != 1) goto L38;
        if (r14.photoFile == null) goto L38;
        HashMap<Integer, String> r15 = this.zipMediaPaths;
        if (r15 == null) goto L32;
        String r13 = r15.get(Integer.valueOf(r14.id));
    L33:
        if (r13 == null) goto L35;
        r11.add(esc(r13));
        goto L38
    L35:
        byte[] r16 = IosgramExport.jpeg(r14.photoFile, 1080, 80);
        if (r16 == null) goto L38;
        r11.add("data:image/jpeg;base64," + IosgramExport.base64(r16));
        goto L38
    L32:
        r13 = null;
    L38:
        r12 = r12 + 1;
    L39:
        int r17 = r26;
    L40:
        if (r17 >= r1) goto L45;
        if (TextUtils.isEmpty(this.ex.entries.get(r17).text) == false) goto L43;
        r17 = r17 + 1;
        goto L40
    L43:
        IosgramExport.Entry r18 = this.ex.entries.get(r17);
    L46:
        boolean r19 = r11.isEmpty();
        String r110 = textHtml(r18.text, r18.entities);
        r4.append("<div class=\"b");
        if (r19 == true) goto L49;
        String r111 = " ph";
    L50:
        r4.append(r111);
        r4.append("\">");
        if (r8 == false) goto L55;
        if (r28 == false) goto L55;
        r4.append("<div class=\"nm\" style=\"color:");
        r4.append(hex(this.look.names[colorIndex(r2.senderId)]));
        r4.append("\">");
        r4.append(esc(clean(r2.sender)));
        r4.append("</div>");
    L55:
        if (r2.forwardName == null) goto L58;
        r4.append("<div class=\"fw\">");
        r4.append(esc(IosgramConfig.t("Переслано от ", "Forwarded from ")));
        r4.append("<b>");
        r4.append(esc(clean(r2.forwardName)));
        r4.append("</b></div>");
    L58:
        if (r2.replyId == 0) goto L65;
        if (r8 == true) goto L61;
    L63:
        String r3 = "";
        String r9 = r3;
    L64:
        r4.append("<a class=\"rp\"");
        r4.append(r9);
        r4.append(" href=\"#m");
        r4.append(r2.replyId);
        r4.append("\" onclick=\"return jump(");
        r4.append(r2.replyId);
        r4.append(")\"><b");
        r4.append(r3);
        r4.append(">");
        r4.append(esc(clean(r2.replyName)));
        r4.append("</b><span>");
        r4.append(esc(clean(r2.replyText)));
        r4.append("</span></a>");
        goto L65
    L61:
        if (r2.replySenderId == 0) goto L63;
        int r20 = this.look.names[colorIndex(r2.replySenderId)];
        r9 = " style=\"border-left-color:" + hex(r20) + ";background:" + rgba(r20, 0.12f) + "\"";
        r3 = " style=\"color:" + hex(r20) + "\"";
    L65:
        int r21 = 2;
        if (r19 == true) goto L80;
        int r22 = r11.size();
        r4.append("<div class=\"grid ");
        if (r22 != 1) goto L70;
        String r23 = "n1";
    L75:
        r4.append(r23);
        r4.append("\">");
        Iterator r24 = r11.iterator();
    L77:
        if (r24.hasNext() == false) goto L79;
        String r30 = (String) r24.next();
        r4.append("<img alt=\"\" loading=\"lazy\" onclick=\"lb(this)\" src=\"");
        r4.append(r30);
        r4.append("\">");
        goto L77
    L79:
        r4.append("</div>");
    L167:
        String r112 = r6;
        String r210 = r10;
        IosgramExport.Entry r211 = r18;
        boolean r113 = r19;
        String r212 = r110;
        if (r113 == false) goto L170;
    L172:
        boolean r31 = false;
    L173:
        String r32 = meta(r2, r211, r31);
        if (r212.isEmpty() == true) goto L183;
        if (r113 == true) goto L177;
        String r33 = "<div class=\"cap\">";
    L178:
        r4.append(r33);
        r4.append("<div class=\"tx\">");
        r4.append(r212);
        r4.append(r32);
        String r34 = r210;
        r4.append(r34);
        if (r113 == true) goto L181;
        String r35 = r34;
    L182:
        r4.append(r35);
    L188:
        if (r211.linkUrl != null) goto L190;
    L210:
        r4.append("</div></div>");
        r25.write(r4.toString());
        return;
    L190:
        if (this.o.links == false) goto L210;
        if (r211.linkTitle == null) goto L194;
    L197:
        r4.append("<div class=\"lp\">");
        if (TextUtils.isEmpty(r211.linkSite) == true) goto L201;
        r4.append("<div class=\"ls\">");
        r4.append(esc(clean(r211.linkSite)));
        r4.append(r34);
    L201:
        if (TextUtils.isEmpty(r211.linkTitle) == true) goto L204;
        r4.append("<div class=\"lt tx\">");
        r4.append(esc(clean(r211.linkTitle)));
        r4.append(r34);
    L204:
        if (TextUtils.isEmpty(r211.linkDescription) == true) goto L209;
        String r36 = r211.linkDescription;
        if (r36.length() <= 300) goto L208;
        r36 = r36.substring(0, 300) + "…";
    L208:
        r4.append("<div class=\"tx\">");
        r4.append(esc(clean(r36)));
        r4.append(r34);
    L209:
        r4.append(r34);
        goto L210
    L194:
        if (r211.linkDescription != null) goto L197;
        if (r211.linkSite == null) goto L210;
    L181:
        r35 = r112;
        goto L182
    L177:
        r33 = r112;
        goto L178
    L183:
        r34 = r210;
        if (r113 == true) goto L186;
        r4.append(r32);
        goto L188
    L186:
        r4.append("<div>");
        r4.append(r32);
        r4.append("<div style=\"clear:both\"></div></div>");
        goto L188
    L170:
        if (r212.isEmpty() == false) goto L172;
        r31 = true;
        goto L173
    L70:
        if (r22 != 2) goto L72;
        r23 = "n2";
        goto L75
    L72:
        if (r22 != 3) goto L74;
        r23 = "n3";
        goto L75
    L74:
        r23 = "nm";
        goto L75
    L80:
        int r114 = r26;
    L81:
        if (r114 >= r1) goto L167;
        IosgramExport.Entry r115 = this.ex.entries.get(r114);
        if (r115.kind != 0) goto L85;
    L164:
        String r116 = r6;
        String r213 = r10;
        int r214 = r114;
        IosgramExport.Entry r215 = r18;
        boolean r117 = r19;
    L165:
        String r216 = r110;
    L166:
        r114 = r214 + 1;
        r1 = r27;
        r6 = r116;
        r19 = r117;
        r10 = r213;
        r18 = r215;
        r110 = r216;
        r21 = 2;
        goto L81
    L85:
        if (this.o.media == r21) goto L164;
        if (r115.docFile != null) goto L89;
    L148:
        r116 = r6;
        r213 = r10;
        r214 = r114;
        r215 = r18;
        r117 = r19;
    L149:
        r216 = r110;
    L150:
        r4.append("<div class=\"att\"><i>");
        r4.append(icon(r115.kind));
        r4.append("</i><div><b class=\"tx\">");
        r4.append(esc(clean(r115.mediaLabel)));
        r4.append("</b>");
        if (r115.mediaUrl != null) goto L153;
    L155:
        r4.append("</div></div>");
        if (r115.pollOptions == null) goto L166;
        if (r115.pollOptions.isEmpty() == true) goto L166;
        r4.append("<ul class=\"poll\">");
        Iterator<String> r37 = r115.pollOptions.iterator();
    L161:
        if (r37.hasNext() == false) goto L163;
        String r38 = r37.next();
        r4.append("<li class=\"tx\">");
        r4.append(esc(clean(r38)));
        r4.append("</li>");
        goto L161
    L163:
        r4.append("</ul>");
        goto L166
    L153:
        if (this.o.links == false) goto L155;
        r4.append("<a href=\"");
        r4.append(esc(r115.mediaUrl));
        r4.append("\" target=\"_blank\" rel=\"noopener\">");
        r4.append(esc(IosgramConfig.t("Открыть на карте", "Open map")));
        r4.append("</a>");
        goto L155
    L89:
        if (this.o.media != 0) goto L148;
        if (r115.docMime != null) goto L93;
        String r39 = "application/octet-stream";
    L94:
        String r40 = esc(r39);
        r116 = r6;
        HashMap<Integer, String> r41 = this.zipMediaPaths;
        r214 = r114;
        if (r41 == null) goto L97;
        String r42 = r41.get(Integer.valueOf(r115.id));
    L98:
        String r118 = r42;
        r117 = r19;
        r213 = r10;
        if (r115.kind != 7) goto L108;
        if (r118 == null) goto L102;
        String r43 = esc(r118);
        r215 = r18;
    L106:
        if (r43 == null) goto L149;
        r4.append("<img class=\"stk\" alt=\"");
        r4.append(esc(clean(r115.mediaLabel)));
        r4.append("\" loading=\"lazy\" src=\"");
        r4.append(r43);
        r4.append("\">");
        goto L165
    L102:
        r215 = r18;
        if (IosgramExport.fileBase64(r115.docFile, 2097152) == null) goto L105;
        r43 = "data:" + r40 + ";base64," + IosgramExport.fileBase64(r115.docFile, 2097152);
        goto L106
    L105:
        r43 = null;
        goto L106
    L108:
        r215 = r18;
        r216 = r110;
        if (r115.kind == 3) goto L130;
        if (r115.kind == 4) goto L130;
        if (r118 == null) goto L114;
        String r44 = null;
    L115:
        if (r118 == null) goto L117;
        String r45 = esc(r118);
    L120:
        if (r45 == null) goto L150;
        r4.append("<div class=\"att\"><i>");
        r4.append(icon(r115.kind));
        r4.append("</i><div><b class=\"tx\">");
        r4.append(esc(clean(r115.mediaLabel)));
        r4.append("</b>");
        if (r115.kind != 5) goto L124;
        r4.append("<audio class=\"au\" controls preload=\"none\" src=\"");
        r4.append(r45);
        r4.append("\"></audio>");
    L124:
        r4.append("<a class=\"dl\" download=\"");
        if (r115.docName != null) goto L127;
        String r46 = "file";
    L128:
        r4.append(esc(r46));
        r4.append("\" href=\"");
        r4.append(r45);
        r4.append("\">");
        r4.append(esc(IosgramConfig.t("Сохранить файл", "Save file")));
        r4.append("</a></div></div>");
        goto L166
    L127:
        r46 = r115.docName;
        goto L128
    L117:
        if (r44 == null) goto L119;
        r45 = "data:" + r40 + ";base64," + r44;
        goto L120
    L119:
        r45 = null;
        goto L120
    L114:
        r44 = IosgramExport.fileBase64(r115.docFile, 20971520);
    L130:
        if (r118 == null) goto L132;
        String r47 = null;
    L133:
        if (r118 == null) goto L135;
        String r48 = esc(r118);
    L138:
        if (r48 == null) goto L150;
        r4.append("<div class=\"att\"><i>");
        r4.append(icon(r115.kind));
        r4.append("</i><div><b class=\"tx\">");
        r4.append(esc(clean(r115.mediaLabel)));
        r4.append("</b>");
        if (r115.kind != 4) goto L142;
        String r119 = "<video class=\"rnd\" controls preload=\"none\" src=\"";
    L143:
        r4.append(r119);
        r4.append(r48);
        if (r115.kind != 4) goto L146;
        String r120 = "\"></video>";
    L147:
        r4.append(r120);
        r4.append("</div></div>");
        goto L166
    L146:
        r120 = "\"></audio>";
        goto L147
    L142:
        r119 = "<audio class=\"au\" controls preload=\"none\" src=\"";
        goto L143
    L135:
        if (r47 == null) goto L137;
        r48 = "data:" + r40 + ";base64," + r47;
        goto L138
    L137:
        r48 = null;
        goto L138
    L132:
        r47 = IosgramExport.fileBase64(r115.docFile, 8388608);
        goto L133
    L97:
        r42 = null;
        goto L98
    L93:
        r39 = r115.docMime;
        goto L94
    L49:
        r111 = "";
        goto L50
    L45:
        r18 = r2;
        goto L46
    L13:
        if (r2.out == true) goto L15;
        r8 = true;
        goto L16
    L9:
        r7 = "";
        goto L10
    L5:
        r5 = "in";
        goto L6
    }

    private String meta(IosgramExport.Entry r4, IosgramExport.Entry r5, boolean r6) {
        String r1 = "";
        if (this.o.time == false) goto L5;
    L11:
        StringBuilder r0 = new StringBuilder("<span class=\"m");
        if (r6 == false) goto L14;
        r1 = " ov";
    L14:
        r0.append(r1);
        r0.append("\">");
        if (r5.edited == false) goto L18;
        r0.append(esc(IosgramConfig.t("изм. ", "edited ")));
    L18:
        if (this.o.time == false) goto L21;
        r0.append(esc(time(r4.date)));
    L21:
        if (this.o.ids == false) goto L24;
        r0.append("<span class=\"mid\">#");
        r0.append(r4.id);
        r0.append("</span>");
    L24:
        if (r4.out == false) goto L26;
        r0.append("<span class=\"ck\">✓✓</span>");
    L26:
        r0.append("</span>");
        return r0.toString();
    L5:
        if (this.o.ids == true) goto L11;
        if (r4.out == true) goto L11;
        if (r5.edited == true) goto L11;
        return "";
    }

    private void writeStats(Writer r35, IosgramDialogStats.Result r36) throws Exception {
        StringBuilder r2 = new StringBuilder(6000);
        r2.append("<div class=\"st\" id=\"st\" onclick=\"if(event.target===this)stats(0)\"><div class=\"sh\"><div class=\"shh\"><button class=\"x\" onclick=\"stats(0)\" aria-label=\"close\"><svg viewBox='0 0 24 24' width='18' height='18' fill='none' stroke='currentColor' stroke-width='2.6' stroke-linecap='round'><path d='M6 6l12 12M18 6L6 18'/></svg></button>");
        r2.append(esc(IosgramConfig.t("Статистика", "Statistics")));
        r2.append("</div><div class=\"big\"><div><b>");
        String r3 = this.ex.title;
        r2.append(r36.total);
        r2.append("</b><span>");
        r2.append(esc(IosgramConfig.t("всего сообщений", "messages in total")));
        r2.append("</span></div><div><b>");
        r2.append(r36.mine);
        r2.append("</b><span>");
        r2.append(esc(IosgramConfig.t("ваших", "yours")));
        r2.append("</span></div><div><b>");
        r2.append(r36.theirs);
        r2.append("</b><span>");
        r2.append(esc(r3));
        r2.append("</span></div></div><div class=\"hd\">");
        r2.append(esc(IosgramConfig.t("Обзор", "Overview")));
        r2.append("</div><div class=\"cd\">");
        row(r2, IosgramConfig.t("Активных дней", "Active days"), String.valueOf(r36.activeDays));
        row(r2, IosgramConfig.t("Самая длинная серия", "Longest streak"), r36.longestStreak + " " + IosgramConfig.t("дн.", "d"));
        if (r36.bestDay < 0) goto L5;
        row(r2, IosgramConfig.t("Самый активный день", "Busiest day"), this.dayShort.format(new Date(((long) r36.bestDay) * 86400000)) + " (" + r36.bestDayCount + ")");
    L5:
        row(r2, IosgramConfig.t("Слов: вы / собеседник", "Words: you / them"), r36.wordsMine + " / " + r36.wordsTheirs);
        row(r2, IosgramConfig.t("Начинали разговор: вы / собеседник", "Started: you / them"), r36.startsMine + " / " + r36.startsTheirs);
        if (r36.replyMedianMine < 0) goto L8;
    L9:
        row(r2, IosgramConfig.t("Ответ (медиана): вы / собеседник", "Reply (median): you / them"), dur(r36.replyMedianMine) + " / " + dur(r36.replyMedianTheirs));
    L10:
        r2.append("</div>");
        r2.append("<div class=\"hd\">");
        r2.append(esc(IosgramConfig.t("По часам", "By hour")));
        r2.append("</div><div class=\"cd p\">");
        bars(r2, r36.byHour, new String[]{"0", "", "", "", "", "", "6", "", "", "", "", "", "12", "", "", "", "", "", "18", "", "", "", "", "23"});
        r2.append("</div>");
        r2.append("<div class=\"hd\">");
        r2.append(esc(IosgramConfig.t("По дням недели", "By weekday")));
        r2.append("</div><div class=\"cd p\">");
        int[] r8 = r36.byWeekday;
        if (IosgramConfig.isRussian() == false) goto L13;
        String[] r9 = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
    L14:
        bars(r2, r8, r9);
        r2.append("</div>");
        r2.append("<div class=\"hd\">");
        r2.append(esc(IosgramConfig.t("Медиа", "Media")));
        r2.append("</div><div class=\"cd\">");
        row(r2, IosgramConfig.t("Фото", "Photos"), String.valueOf(r36.photos));
        row(r2, IosgramConfig.t("Видео", "Videos"), String.valueOf(r36.videos));
        String r4 = IosgramConfig.t("Голосовые", "Voice messages");
        StringBuilder r7 = new StringBuilder();
        r7.append(r36.voices);
        if (r36.voiceSeconds <= 0) goto L17;
        String r5 = " (" + dur(r36.voiceSeconds) + ")";
    L18:
        r7.append(r5);
        row(r2, r4, r7.toString());
        row(r2, IosgramConfig.t("Кружки", "Video messages"), String.valueOf(r36.rounds));
        row(r2, IosgramConfig.t("Стикеры", "Stickers"), String.valueOf(r36.stickers));
        row(r2, "GIF", String.valueOf(r36.gifs));
        row(r2, IosgramConfig.t("Файлы", "Files"), String.valueOf(r36.files));
        row(r2, IosgramConfig.t("Музыка", "Music"), String.valueOf(r36.music));
        row(r2, IosgramConfig.t("Ссылки", "Links"), String.valueOf(r36.links));
        r2.append("</div>");
        chips(r2, IosgramConfig.t("Частые слова", "Top words"), r36.topWords, 30);
        chips(r2, IosgramConfig.t("Частые фразы", "Top phrases"), r36.topPhrases, 15);
        if (this.o.emoji == false) goto L21;
        chips(r2, IosgramConfig.t("Эмодзи", "Emoji"), r36.topEmoji, 20);
    L21:
        r2.append("</div></div>");
        r35.write(r2.toString());
        return;
    L17:
        r5 = "";
        goto L18
    L13:
        r9 = new String[]{"Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"};
        goto L14
    L8:
        if (r36.replyMedianTheirs < 0) goto L10;
        goto L9
    }

    private static String dur(int r8) {
        if (r8 >= 0) goto L6;
        return "—";
    L6:
        if (r8 >= 60) goto L10;
        return r8 + " " + IosgramConfig.t("с", "s");
    L10:
        if (r8 >= 3600) goto L14;
        return (r8 / 60) + " " + IosgramConfig.t("мин", "min");
    L14:
        if (r8 >= 86400) goto L22;
        StringBuilder r5 = new StringBuilder();
        r5.append(r8 / 3600);
        r5.append(" ");
        r5.append(IosgramConfig.t("ч", "h"));
        int r9 = r8 % 3600;
        if (r9 < 60) goto L18;
        String r10 = " " + (r9 / 60) + " " + IosgramConfig.t("мин", "min");
    L19:
        r5.append(r10);
        return r5.toString();
    L18:
        r10 = "";
        goto L19
    L22:
        return (r8 / 86400) + " " + IosgramConfig.t("дн.", "d");
    }

    private static void row(StringBuilder r1, String r2, String r3) {
        r1.append("<div class=\"rw\"><span>");
        r1.append(esc(r2));
        r1.append("</span><span class=\"v\">");
        r1.append(esc(r3));
        r1.append("</span></div>");
    }

    private static void bars(StringBuilder r6, int[] r7, String[] r8) {
        int r0 = r7.length;
        int r1 = 1;
        int r2 = 0;
        int r3 = 0;
    L3:
        if (r3 >= r0) goto L5;
        r1 = Math.max(r1, r7[r3]);
        r3 = r3 + 1;
        goto L3
    L5:
        r6.append("<div class=\"bars\">");
        int r4 = r7.length;
        int r5 = 0;
    L6:
        if (r5 >= r4) goto L8;
        int r9 = r7[r5];
        r6.append("<div title=\"");
        r6.append(r9);
        r6.append("\" style=\"height:");
        r6.append(Math.max(2, Math.round((r9 * 100.0f) / r1)));
        r6.append("%\"></div>");
        r5 = r5 + 1;
        goto L6
    L8:
        r6.append("</div><div class=\"bl\">");
        int r10 = r8.length;
    L9:
        if (r2 >= r10) goto L11;
        String r11 = r8[r2];
        r6.append("<span>");
        r6.append(esc(r11));
        r6.append("</span>");
        r2 = r2 + 1;
        goto L9
    L11:
        r6.append("</div>");
    }

    private static void chips(StringBuilder r1, String r2, ArrayList<Map.Entry<String, Integer>> r3, int r4) {
        if (r3 != null) goto L4;
        return;
    L4:
        if (r3.isEmpty() == true) goto L13;
        r1.append("<div class=\"hd\">");
        r1.append(esc(r2));
        r1.append("</div><div class=\"cd p\"><div class=\"chips\">");
        int r5 = 0;
    L7:
        if (r5 >= Math.min(r4, r3.size())) goto L9;
        r1.append("<span>");
        r1.append(esc(r3.get(r5).getKey()));
        r1.append("<small>");
        r1.append(r3.get(r5).getValue());
        r1.append("</small></span>");
        r5 = r5 + 1;
        goto L7
    L9:
        r1.append("</div></div>");
        return;
    }

    private void writeJs(Writer r5) throws Exception {
        String r4 = IosgramConfig.t("Нет результатов", "No results");
        r5.write("var hits=[],cur=-1,tm=0,qi=document.getElementById('q');function $(i){return document.getElementById(i)}function openSearch(){document.body.classList.add('s');qi.focus();upd()}function closeSearch(){document.body.classList.remove('s');qi.value='';run('')}function clear(){document.querySelectorAll('mark').forEach(function(m){var p=m.parentNode;p.replaceChild(document.createTextNode(m.textContent),m);p.normalize()})}function run(v){clear();hits=[];cur=-1;var q=v.trim().toLowerCase();if(q){document.querySelectorAll('.tx,.nm,.rp span,.fw b').forEach(function(el){var tw=document.createTreeWalker(el,NodeFilter.SHOW_TEXT,null),n,l=[];while(n=tw.nextNode()){if(!n.parentNode.closest('.m'))l.push(n)}l.forEach(function(n){var s=n.nodeValue,lo=s.toLowerCase(),i=lo.indexOf(q);if(i<0)return;var f=document.createDocumentFragment(),p=0;while(i>=0){f.appendChild(document.createTextNode(s.slice(p,i)));var m=document.createElement('mark');m.textContent=s.substr(i,q.length);f.appendChild(m);hits.push(m);p=i+q.length;i=lo.indexOf(q,p)}f.appendChild(document.createTextNode(s.slice(p)));n.parentNode.replaceChild(f,n)})})}if(hits.length)go(hits.length-1);else upd()}function go(i){if(!hits.length)return;if(cur>=0&&hits[cur])hits[cur].classList.remove('cur');cur=(i+hits.length)%hits.length;var m=hits[cur];m.classList.add('cur');var sp=m.closest('.sp');if(sp)sp.classList.add('on');m.scrollIntoView({block:'center',behavior:'smooth'});upd()}function upd(){$('cnt').textContent=qi.value.trim()?(hits.length?(cur+1)+'" + IosgramConfig.t(" из ", " of ").replace("'", "\\'") + "'+hits.length:'" + r4.replace("'", "\\'") + "'):''}qi.addEventListener('input',function(){clearTimeout(tm);tm=setTimeout(function(){run(qi.value)},180)});qi.addEventListener('keydown',function(e){if(e.key==='Enter'){go(cur+(e.shiftKey?1:-1));e.preventDefault()}else if(e.key==='Escape')closeSearch()});document.addEventListener('keydown',function(e){if((e.ctrlKey||e.metaKey)&&e.key==='f'){e.preventDefault();openSearch()}});function jump(id){var el=$('m'+id);if(!el)return true;el.scrollIntoView({block:'center',behavior:'smooth'});el.classList.remove('flash');void el.offsetWidth;el.classList.add('flash');return false}function stats(on){var s=$('st');if(s)s.classList.toggle('on',!!on)}var bx=document.createElement('div');bx.className='lbx';bx.onclick=function(){bx.classList.remove('on')};bx.appendChild(document.createElement('img'));document.body.appendChild(bx);function lb(img){bx.firstChild.src=img.src;bx.classList.add('on')}window.addEventListener('load',function(){if(!location.hash)window.scrollTo(0,document.body.scrollHeight)});");
    }

    public void writeTxt(File r17, int r18, int r19, int r20, int r21, final IosgramExport.Progress r22) throws Exception {
        BufferedWriter r5 = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(r17), StandardCharsets.UTF_8), 65536);
        r5.write(clean(this.ex.title) + "\n");     // Catch: Throwable -> L77
        r5.write(subtitle(r18, r19, r20, r21) + "\n");     // Catch: Throwable -> L77
        r5.write(IosgramConfig.t("Экспортировано из ", "Exported from ") + "iOSgram, " + this.fullFormat.format(new Date()) + "\n");     // Catch: Throwable -> L77
        r5.write("════════════════════════════════════════\n");     // Catch: Throwable -> L77
        final int r6 = r18;
        int r7 = -1;
    L4:
        if (r6 >= r19) goto L75;
        if (this.ex.isCancelled() == true) goto L75;
        IosgramExport.Entry r8 = this.ex.entries.get(r6);     // Catch: Throwable -> L77
        int r9 = dayKey(r8.date);     // Catch: Throwable -> L77
        if (r9 == r7) goto L10;
        r5.write("\n——— " + this.dayFormat.format(new Date(((long) r8.date) * 1000)) + " ———\n\n");     // Catch: Throwable -> L77
        r7 = r9;
    L10:
        StringBuilder r10 = new StringBuilder();     // Catch: Throwable -> L77
        if (this.o.time == false) goto L14;
        r10.append('[');     // Catch: Throwable -> L77
        r10.append(time(r8.date));     // Catch: Throwable -> L77
        r10.append("] ");     // Catch: Throwable -> L77
    L14:
        if (this.o.ids == false) goto L17;
        r10.append('#');     // Catch: Throwable -> L77
        r10.append(r8.id);     // Catch: Throwable -> L77
        r10.append(' ');     // Catch: Throwable -> L77
    L17:
        if (r8.service == false) goto L20;
        r10.append("— ");     // Catch: Throwable -> L77
        r10.append(clean(r8.serviceText));     // Catch: Throwable -> L77
        r10.append('\n');     // Catch: Throwable -> L77
        r5.write(r10.toString());     // Catch: Throwable -> L77
    L74:
        r6 = r6 + 1;
        goto L4
    L20:
        if (r8.out == false) goto L22;
        String r11 = IosgramConfig.t("Вы", "You");     // Catch: Throwable -> L77
    L23:
        r10.append(clean(r11));     // Catch: Throwable -> L77
        r10.append(':');     // Catch: Throwable -> L77
        if (r8.edited == false) goto L28;
        r10.append(' ');     // Catch: Throwable -> L77
        r10.append(IosgramConfig.t("(изм.)", "(edited)"));     // Catch: Throwable -> L77
    L28:
        if (r8.forwardName == null) goto L30;
        r10.append('\n');     // Catch: Throwable -> L77
        r10.append("    ");     // Catch: Throwable -> L77
        r10.append(IosgramConfig.t("↪ переслано от ", "↪ forwarded from "));     // Catch: Throwable -> L77
        r10.append(clean(r8.forwardName));     // Catch: Throwable -> L77
        boolean r12 = false;
    L32:
        if (r8.replyId == 0) goto L35;
        r10.append('\n');     // Catch: Throwable -> L77
        r10.append("    ");     // Catch: Throwable -> L77
        r10.append(IosgramConfig.t("↩ в ответ ", "↩ reply to "));     // Catch: Throwable -> L77
        r10.append(clean(r8.replyName));     // Catch: Throwable -> L77
        r10.append(": «");     // Catch: Throwable -> L77
        r10.append(clean(r8.replyText));     // Catch: Throwable -> L77
        r10.append(187);     // Catch: Throwable -> L77
        r12 = false;
    L35:
        if (r8.kind == 0) goto L51;
        if (this.o.media == 2) goto L51;
        r10.append('\n');     // Catch: Throwable -> L77
        r10.append("    ");     // Catch: Throwable -> L77
        r10.append('[');     // Catch: Throwable -> L77
        r10.append(clean(r8.mediaLabel));     // Catch: Throwable -> L77
        r10.append(']');     // Catch: Throwable -> L77
        if (r8.mediaUrl == null) goto L44;
        if (this.o.links == false) goto L44;
        r10.append(' ');     // Catch: Throwable -> L77
        r10.append(r8.mediaUrl);     // Catch: Throwable -> L77
    L44:
        if (r8.pollOptions == null) goto L49;
        Iterator<String> r4 = r8.pollOptions.iterator();     // Catch: Throwable -> L77
    L47:
        if (r4.hasNext() == false) goto L49;
        String r13 = r4.next();     // Catch: Throwable -> L77
        r10.append('\n');     // Catch: Throwable -> L77
        r10.append("    ");     // Catch: Throwable -> L77
        r10.append("  ○ ");     // Catch: Throwable -> L77
        r10.append(clean(r13));     // Catch: Throwable -> L77
    L49:
        r12 = false;
    L51:
        if (TextUtils.isEmpty(r8.text) == true) goto L65;
        if (this.o.links == false) goto L55;
        String r14 = withLinks(r8.text, r8.entities);     // Catch: Throwable -> L77
    L56:
        String[] r15 = clean(r14).split("\n", -1);     // Catch: Throwable -> L77
        if (r12 == true) goto L59;
    L61:
        int r16 = r15.length;     // Catch: Throwable -> L77
        int r110 = 0;
    L62:
        if (r110 >= r16) goto L65;
        String r111 = r15[r110];     // Catch: Throwable -> L77
        r10.append('\n');     // Catch: Throwable -> L77
        r10.append("    ");     // Catch: Throwable -> L77
        r10.append(r111);     // Catch: Throwable -> L77
        r110 = r110 + 1;     // Catch: Throwable -> L77
        goto L62
    L59:
        if (r15.length != 1) goto L61;
        r10.append(' ');     // Catch: Throwable -> L77
        r10.append(r15[0]);     // Catch: Throwable -> L77
        goto L65
    L55:
        r14 = r8.text;     // Catch: Throwable -> L77
    L65:
        if (this.o.links == true) goto L67;
    L71:
        r10.append('\n');     // Catch: Throwable -> L77
        r5.write(r10.toString());     // Catch: Throwable -> L77
        if (((r6 - r18) % 500) != 0) goto L74;
        final int r23 = this.ex.entries.size();     // Catch: Throwable -> L77
        AndroidUtilities.runOnUIThread(new IosgramExportWriters$$ExternalSyntheticLambda3(r22, r6, r23));     // Catch: Throwable -> L77
        goto L74
    L67:
        if (r8.linkUrl == null) goto L71;
        if (TextUtils.isEmpty(r8.linkTitle) == true) goto L71;
        r10.append('\n');     // Catch: Throwable -> L77
        r10.append("    ");     // Catch: Throwable -> L77
        r10.append("🔗 ");     // Catch: Throwable -> L77
        r10.append(clean(r8.linkTitle));     // Catch: Throwable -> L77
        goto L71
    L30:
        r12 = true;
        goto L32
    L22:
        r11 = r8.sender;     // Catch: Throwable -> L77
    L75:
        r5.close();
        return;
    L77:
        th = move-exception;
        r5.close();     // Catch: Throwable -> L81
        throw th;
    L81:
        th = move-exception;
        th.addSuppressed(th);
        throw th;
    }

    static /* synthetic */ void lambda$writeTxt$2(IosgramExport.Progress r1, int r2, int r3) {
        r1.onProgress(r2, r3, 2);
    }

    public void writeMd(File r21, int r22, int r23, int r24, int r25, final IosgramExport.Progress r26) throws Exception {
        int r2 = r23;
        String r3 = "]";
        String r4 = "[";
        String r6 = "\n\n";
        BufferedWriter r10 = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(r21), StandardCharsets.UTF_8), 65536);
        r10.write("# " + mdEscape(clean(this.ex.title)) + "\n\n");     // Catch: Throwable -> L108
        r10.write("_" + mdEscape(subtitle(r22, r2, r24, r25)) + "_  \n");     // Catch: Throwable -> L108
        StringBuilder r9 = new StringBuilder("_");     // Catch: Throwable -> L108
        r9.append(mdEscape(IosgramConfig.t("Экспортировано из ", "Exported from ") + "iOSgram, " + this.fullFormat.format(new Date())));     // Catch: Throwable -> L108
        r9.append("_\n\n");     // Catch: Throwable -> L108
        r10.write(r9.toString());     // Catch: Throwable -> L108
        LinkedHashMap r7 = new LinkedHashMap();     // Catch: Throwable -> L108
        int r8 = r22;
    L5:
        int r12 = 1;
        if (r8 >= r2) goto L22;
        IosgramExport.Entry r13 = this.ex.entries.get(r8);     // Catch: Throwable -> L108
        if (r13.service == true) goto L19;
        if (r13.out == false) goto L12;
        String r11 = IosgramConfig.t("Вы", "You");     // Catch: Throwable -> L108
    L13:
        String r14 = clean(r11);     // Catch: Throwable -> L108
        if (TextUtils.isEmpty(r14) == true) goto L19;
        Integer r15 = (Integer) r7.get(r14);     // Catch: Throwable -> L108
        if (r15 == null) goto L18;
        r12 = 1 + r15.intValue();     // Catch: Throwable -> L108
    L18:
        r7.put(r14, Integer.valueOf(r12));     // Catch: Throwable -> L108
        goto L19
    L12:
        r11 = r13.sender;     // Catch: Throwable -> L108
    L19:
        r8 = r8 + 1;     // Catch: Throwable -> L108
        goto L5
    L22:
        if (r7.isEmpty() == true) goto L32;
        r10.write("**" + IosgramConfig.t("Участники", "Participants") + ":**\n\n");     // Catch: Throwable -> L108
        Iterator r16 = r7.entrySet().iterator();     // Catch: Throwable -> L108
    L25:
        if (r16.hasNext() == false) goto L31;
        Map.Entry r17 = (Map.Entry) r16.next();     // Catch: Throwable -> L108
        StringBuilder r18 = new StringBuilder();     // Catch: Throwable -> L108
        r18.append("- **");     // Catch: Throwable -> L108
        r18.append(mdEscape((String) r17.getKey()));     // Catch: Throwable -> L108
        r18.append("** — ");     // Catch: Throwable -> L108
        r18.append(r17.getValue());     // Catch: Throwable -> L108
        r18.append(" ");     // Catch: Throwable -> L108
        if (((Integer) r17.getValue()).intValue() != 1) goto L29;
        String r1 = "message";
    L30:
        r18.append(IosgramConfig.t("сообщ.", r1));     // Catch: Throwable -> L108
        r18.append("\n");     // Catch: Throwable -> L108
        r10.write(r18.toString());     // Catch: Throwable -> L108
        goto L25
    L29:
        r1 = "messages";
        goto L30
    L31:
        r10.write("\n");     // Catch: Throwable -> L108
    L32:
        r10.write("---\n");     // Catch: Throwable -> L108
        int r5 = -1;
        final int r19 = r22;
    L33:
        if (r19 >= r2) goto L105;
        if (this.ex.isCancelled() == true) goto L106;
        IosgramExport.Entry r20 = this.ex.entries.get(r19);     // Catch: Throwable -> L108
        int r110 = dayKey(r20.date);     // Catch: Throwable -> L108
        if (r110 == r5) goto L40;
        r10.write("\n## " + mdEscape(this.dayFormat.format(new Date(((long) r20.date) * 1000))) + "\n");     // Catch: Throwable -> L108
        r5 = r110;
    L40:
        StringBuilder r27 = new StringBuilder("\n");     // Catch: Throwable -> L108
        StringBuilder r28 = new StringBuilder();     // Catch: Throwable -> L108
        if (this.o.time == false) goto L45;
        r28.append(time(r20.date));     // Catch: Throwable -> L108
    L45:
        if (this.o.ids == false) goto L52;
        if (r28.length() <= 0) goto L49;
        String r29 = ", ";
    L50:
        r28.append(r29);     // Catch: Throwable -> L108
        r28.append('#');     // Catch: Throwable -> L108
        r28.append(r20.id);     // Catch: Throwable -> L108
        goto L52
    L49:
        r29 = "";
    L52:
        if (r20.service == false) goto L57;
        r27.append("_— ");     // Catch: Throwable -> L108
        r27.append(mdEscape(clean(r20.serviceText)));     // Catch: Throwable -> L108
        if (r28.length() <= 0) goto L56;
        r27.append(", ");     // Catch: Throwable -> L108
        r27.append(r28);     // Catch: Throwable -> L108
    L56:
        r27.append("_\n");     // Catch: Throwable -> L108
        r10.write(r27.toString());     // Catch: Throwable -> L108
        int r210 = r5;
        String r111 = r4;
        String r112 = r6;
        String r30 = r3;
    L104:
        r19 = r19 + 1;     // Catch: Throwable -> L108
        r2 = r23;
        r5 = r210;
        r3 = r30;
        r4 = r111;
        r6 = r112;
        goto L33
    L57:
        r27.append("**");     // Catch: Throwable -> L108
        if (r20.out == false) goto L60;
        String r31 = IosgramConfig.t("Вы", "You");     // Catch: Throwable -> L108
    L61:
        r27.append(mdEscape(clean(r31)));     // Catch: Throwable -> L108
        r27.append("**");     // Catch: Throwable -> L108
        if (r28.length() <= 0) goto L65;
        r27.append("  ");     // Catch: Throwable -> L108
        r27.append(r28);     // Catch: Throwable -> L108
    L65:
        if (r20.edited == false) goto L67;
        r27.append(" _");     // Catch: Throwable -> L108
        r27.append(IosgramConfig.t("изм.", "edited"));     // Catch: Throwable -> L108
        r27.append('_');     // Catch: Throwable -> L108
    L67:
        r27.append("  \n");     // Catch: Throwable -> L108
        if (r20.forwardName == null) goto L71;
        r27.append("> ↪ ");     // Catch: Throwable -> L108
        r27.append(IosgramConfig.t("переслано от ", "forwarded from "));     // Catch: Throwable -> L108
        r27.append("**");     // Catch: Throwable -> L108
        r27.append(mdEscape(clean(r20.forwardName)));     // Catch: Throwable -> L108
        r27.append("**\n\n");     // Catch: Throwable -> L108
    L71:
        if (r20.replyId == 0) goto L75;
        r27.append("> ↩ **");     // Catch: Throwable -> L108
        r27.append(mdEscape(clean(r20.replyName)));     // Catch: Throwable -> L108
        r27.append("**: ");     // Catch: Throwable -> L108
        r27.append(mdEscape(oneLine(clean(r20.replyText))));     // Catch: Throwable -> L108
        r27.append(r6);     // Catch: Throwable -> L108
    L75:
        if (r20.kind != 0) goto L77;
    L90:
        r210 = r5;
        r111 = r4;
        r112 = r6;
        r30 = r3;
    L92:
        if (TextUtils.isEmpty(r20.text) == true) goto L95;
        r27.append(mdFormatted(r20.text, r20.entities));     // Catch: Throwable -> L108
        r27.append('\n');     // Catch: Throwable -> L108
    L95:
        if (this.o.links == true) goto L97;
    L101:
        r10.write(r27.toString());     // Catch: Throwable -> L108
        if (((r19 - r22) % 500) != 0) goto L104;
        final int r32 = this.ex.entries.size();     // Catch: Throwable -> L108
        AndroidUtilities.runOnUIThread(new IosgramExportWriters$$ExternalSyntheticLambda4(r26, r19, r32));     // Catch: Throwable -> L108
        goto L104
    L97:
        if (r20.linkUrl == null) goto L101;
        if (TextUtils.isEmpty(r20.linkTitle) == true) goto L101;
        r27.append("\n> 🔗 [");     // Catch: Throwable -> L108
        r27.append(mdEscape(oneLine(clean(r20.linkTitle))));     // Catch: Throwable -> L108
        r27.append("](");     // Catch: Throwable -> L108
        r27.append(mdUrl(r20.linkUrl));     // Catch: Throwable -> L108
        r27.append(")\n");     // Catch: Throwable -> L108
        goto L101
    L77:
        if (this.o.media == 2) goto L90;
        StringBuilder r33 = new StringBuilder();     // Catch: Throwable -> L108
        r111 = r4;
        r33.append(r111);     // Catch: Throwable -> L108
        r210 = r5;
        r112 = r6;
        r30 = r3;
        r33.append(mdEscape(clean(r20.mediaLabel)).replace(r111, "(").replace(r30, ")"));     // Catch: Throwable -> L108
        r33.append(r30);     // Catch: Throwable -> L108
        String r34 = r33.toString();     // Catch: Throwable -> L108
        if (r20.mediaUrl != null) goto L81;
    L83:
        r27.append('`');     // Catch: Throwable -> L108
        r27.append(clean(r20.mediaLabel).replace("`", "'"));     // Catch: Throwable -> L108
        r27.append('`');     // Catch: Throwable -> L108
    L84:
        r27.append("  \n");     // Catch: Throwable -> L108
        if (r20.pollOptions == null) goto L92;
        Iterator<String> r35 = r20.pollOptions.iterator();     // Catch: Throwable -> L108
    L88:
        if (r35.hasNext() == false) goto L92;
        String r36 = r35.next();     // Catch: Throwable -> L108
        r27.append("- ○ ");     // Catch: Throwable -> L108
        r27.append(mdEscape(clean(r36)));     // Catch: Throwable -> L108
        r27.append('\n');     // Catch: Throwable -> L108
        goto L88
    L81:
        if (this.o.links == false) goto L83;
        r27.append('[');     // Catch: Throwable -> L108
        r27.append(r34.substring(1, r34.length() - 1));     // Catch: Throwable -> L108
        r27.append("](");     // Catch: Throwable -> L108
        r27.append(mdUrl(r20.mediaUrl));     // Catch: Throwable -> L108
        r27.append(')');     // Catch: Throwable -> L108
        goto L84
    L60:
        r31 = r20.sender;     // Catch: Throwable -> L108
    L106:
        r10.close();
        return;
    L105:
        r10.write("\n");     // Catch: Throwable -> L108
    L108:
        th = move-exception;
        r10.close();     // Catch: Throwable -> L112
        throw th;
    L112:
        th = move-exception;
        th.addSuppressed(th);
        throw th;
    }

    static /* synthetic */ void lambda$writeMd$3(IosgramExport.Progress r1, int r2, int r3) {
        r1.onProgress(r2, r3, 2);
    }

    private static String oneLine(String r2) {
        if (r2 != null) goto L6;
        return "";
    L6:
        return r2.replace('\n', ' ').replace('\r', ' ');
    }

    private static String mdUrl(String r2) {
        if (r2 != null) goto L6;
        return "";
    L6:
        return r2.replace(" ", "%20").replace(")", "%29").replace("(", "%28");
    }

    static String mdEscape(String r4) {
        if (r4 != null) goto L5;
        return "";
    L5:
        StringBuilder r0 = new StringBuilder(r4.length() + 8);
        int r1 = 0;
    L7:
        if (r1 >= r4.length()) goto L31;
        char r2 = r4.charAt(r1);
        if (r2 == '\r') goto L29;
        if (r2 != '#') goto L13;
    L28:
        r0.append('\\');
        r0.append(r2);
        goto L29
    L13:
        if (r2 == '*') goto L28;
        if (r2 == '<') goto L28;
        if (r2 == '>') goto L28;
        if (r2 == '|') goto L28;
        if (r2 == '~') goto L28;
        if (r2 == '_') goto L28;
        if (r2 == '`') goto L28;
        switch(r2) {
            case 91: goto L28;
            case 92: goto L28;
            case 93: goto L28;
            default: goto L27;
        };
    L27:
        r0.append(r2);
    L29:
        r1 = r1 + 1;
        goto L7
    L31:
        return r0.toString();
    }

    private String mdFormatted(String r22, ArrayList<TLRPC.MessageEntity> r23) {
        ArrayList r2 = new ArrayList();
        int r8 = 1;
        if (r23 == null) goto L59;
        Iterator<TLRPC.MessageEntity> r9 = r23.iterator();
    L6:
        if (r9.hasNext() == false) goto L59;
        TLRPC.MessageEntity r10 = r9.next();
        int r11 = Math.max(0, r10.offset);
        int r12 = Math.min(r22.length(), r10.offset + r10.length);
        boolean r13 = r10 instanceof TLRPC.TL_messageEntityPre;
        if (r13 == false) goto L10;
    L19:
        int r15 = r11;
        if (r12 <= r15) goto L6;
        if ((r10 instanceof TLRPC.TL_messageEntityBold) == false) goto L27;
        String r14 = "**";
    L24:
        int r20 = 0;
    L25:
        String r19 = r14;
    L57:
        if (r19 == null) goto L6;
        int r17 = r12;
        r2.add(new MdMark(r15, r15, r17, false, r19, r20));
        r2.add(new MdMark(r17, r15, r17, true, r14, r20));
        goto L6
    L27:
        if ((r10 instanceof TLRPC.TL_messageEntityItalic) == false) goto L30;
        r14 = "*";
        goto L24
    L30:
        if ((r10 instanceof TLRPC.TL_messageEntityUnderline) == false) goto L33;
        r20 = 0;
        r19 = "<u>";
        r14 = "</u>";
        goto L57
    L33:
        if ((r10 instanceof TLRPC.TL_messageEntityStrike) == false) goto L36;
        r14 = "~~";
        goto L24
    L36:
        if ((r10 instanceof TLRPC.TL_messageEntitySpoiler) == false) goto L39;
        r14 = "||";
        goto L24
    L39:
        if ((r10 instanceof TLRPC.TL_messageEntityCode) == false) goto L41;
        r14 = "`";
        r20 = 1;
        goto L25
    L41:
        if (r13 == false) goto L47;
        String r16 = "";
        if (r10.language == null) goto L45;
        r16 = r10.language.replaceAll("[^A-Za-z0-9_+#.-]", "");
    L45:
        r19 = "\n```" + r16 + "\n";
        r14 = "\n```\n";
        r20 = 2;
        goto L57
    L47:
        if ((r10 instanceof TLRPC.TL_messageEntityBlockquote) == false) goto L50;
        r19 = "\n> ";
        r20 = 3;
        r14 = "\n\n";
        goto L57
    L50:
        if ((r10 instanceof TLRPC.TL_messageEntityTextUrl) == true) goto L52;
    L56:
        r14 = null;
        goto L24
    L52:
        if (r10.url == null) goto L56;
        if (this.o.links == false) goto L56;
        r14 = "](" + mdUrl(r10.url) + ")";
        r20 = 0;
        r19 = "[";
        goto L57
    L10:
        if ((r10 instanceof TLRPC.TL_messageEntityBlockquote) == true) goto L19;
    L11:
        if (r11 >= r12) goto L15;
        if (Character.isWhitespace(r22.charAt(r11)) == false) goto L15;
        r11 = r11 + 1;
    L15:
        if (r12 <= r11) goto L19;
        if (Character.isWhitespace(r22.charAt(r12 - 1)) == false) goto L19;
        r12 = r12 - 1;
    L59:
        Collections.sort(r2, new IosgramExportWriters$$ExternalSyntheticLambda1());
        StringBuilder r18 = new StringBuilder(r22.length() + 32);
        int r110 = 0;
        int r111 = 0;
        int r112 = 0;
        int r113 = 0;
        int r114 = 0;
    L61:
        if (r110 > r22.length()) goto L111;
        if (r111 >= r2.size()) goto L65;
        int r115 = ((MdMark) r2.get(r111)).pos;
    L66:
        if (r115 <= r110) goto L86;
        String r7 = r22.substring(r110, Math.min(r115, r22.length()));
        if (r112 > 0) goto L71;
        if (r113 > 0) goto L71;
        r7 = mdEscape(clean(r7));
    L71:
        int r116 = 0;
    L73:
        if (r116 >= r7.length()) goto L84;
        char r4 = r7.charAt(r116);
        if (r4 != '\n') goto L82;
        if (r112 <= 0) goto L78;
        String r5 = "\n";
    L81:
        r18.append(r5);
    L83:
        r116 = r116 + 1;
        goto L73
    L78:
        if (r114 <= 0) goto L80;
        r5 = "  \n> ";
        goto L81
    L80:
        r5 = "  \n";
        goto L81
    L82:
        r18.append(r4);
        goto L83
    L84:
        r110 = Math.min(r115, r22.length());
    L86:
        if (r111 >= r2.size()) goto L111;
        int r6 = r111 + 1;
        MdMark r21 = (MdMark) r2.get(r111);
        int r24 = r21.kind;
        int r117 = -1;
        if (r24 == r8) goto L102;
        if (r24 == 2) goto L98;
        if (r24 == 3) goto L94;
    L105:
        r18.append(r21.text);
        if (r110 < r22.length()) goto L109;
        if (r6 >= r2.size()) goto L111;
    L109:
        r111 = r6;
        r8 = 1;
        goto L61
    L94:
        if (r21.close == true) goto L96;
        r117 = 1;
    L96:
        r114 = r114 + r117;
        goto L105
    L98:
        if (r21.close == true) goto L100;
        r117 = 1;
    L100:
        r112 = r112 + r117;
        goto L105
    L102:
        if (r21.close == true) goto L104;
        r117 = 1;
    L104:
        r113 = r113 + r117;
        goto L105
    L65:
        r115 = r22.length();
    L111:
        return r18.toString().replaceAll("\n{3,}", "\n\n").trim();
    }

    static /* synthetic */ int lambda$mdFormatted$4(MdMark r2, MdMark r3) {
        if (r2.pos == r3.pos) goto L7;
        return Integer.compare(r2.pos, r3.pos);
    L7:
        if (r2.close == r3.close) goto L15;
        if (r2.close == false) goto L12;
        return -1;
    L12:
        return 1;
    L15:
        if (r2.close == false) goto L23;
        if (r2.start == r3.start) goto L21;
        return Integer.compare(r3.start, r2.start);
    L21:
        return Integer.compare(r2.end, r3.end);
    L23:
        if (r2.end == r3.end) goto L27;
        return Integer.compare(r3.end, r2.end);
    L27:
        return Integer.compare(r2.start, r3.start);
    }

    private static String withLinks(String r4, ArrayList<TLRPC.MessageEntity> r5) {
        if (r5 != null) goto L4;
        return r4;
    L4:
        if (r5.isEmpty() == true) goto L36;
        ArrayList r0 = new ArrayList();
        Iterator<TLRPC.MessageEntity> r6 = r5.iterator();
    L7:
        if (r6.hasNext() == false) goto L14;
        TLRPC.MessageEntity r1 = r6.next();
        if ((r1 instanceof TLRPC.TL_messageEntityTextUrl) == false) goto L7;
        if (r1.url == null) goto L7;
        r0.add(r1);
        goto L7
    L14:
        if (r0.isEmpty() == true) goto L37;
        Collections.sort(r0, new IosgramExportWriters$$ExternalSyntheticLambda0());
        StringBuilder r7 = new StringBuilder(r4);
        Iterator r8 = r0.iterator();
    L17:
        if (r8.hasNext() == false) goto L22;
        TLRPC.MessageEntity r2 = (TLRPC.MessageEntity) r8.next();
        int r3 = Math.min(r7.length(), r2.offset + r2.length);
        if (r3 < 0) goto L17;
        r7.insert(r3, " (" + r2.url + ")");
        goto L17
    L22:
        return r7.toString();
    L37:
        return r4;
    L36:
        return r4;
    }

    static /* synthetic */ int lambda$withLinks$5(TLRPC.MessageEntity r0, TLRPC.MessageEntity r1) {
        return Integer.compare(r1.offset, r0.offset);
    }

    public void writePdf(File r15, int r16, int r17, int r18, int r19, final IosgramExport.Progress r20) throws Exception {
        this.pdf = new PdfDocument();
        this.pageNumber = 0;
        IosFonts.paintSetTypeface(this.textPaint, IosFonts.regular());
        IosFonts.paintSetTextSize(this.textPaint, 10.5f);
        IosFonts.paintSetTypeface(this.smallPaint, IosFonts.regular());
        IosFonts.paintSetTextSize(this.smallPaint, 7.5f);
        IosFonts.paintSetTypeface(this.boldPaint, IosFonts.semibold());
        IosFonts.paintSetTextSize(this.boldPaint, 10.0f);
        int r5 = -1966137;
        if (this.look.dark == false) goto L5;
        this.pdfIn = -921100;
        this.pdfOut = -1966137;
        this.pdfText = -16777216;
        this.pdfLink = -14384692;
    L15:
        this.pdfTime = -7697778;
        this.pdfService = -7434605;
        newPage();     // Catch: Throwable -> L64
        TextPaint r6 = new TextPaint(this.boldPaint);     // Catch: Throwable -> L64
        IosFonts.onNewPaint(r6);     // Catch: Throwable -> L64
        IosFonts.paintSetTextSize(r6, 17.0f);     // Catch: Throwable -> L64
        this.canvas.drawText(TextUtils.ellipsize(clean(this.ex.title), r6, 523.0f, TextUtils.TruncateAt.END).toString(), 36.0f, this.y + 16.0f, r6);     // Catch: Throwable -> L64
        this.y += 24.0f;     // Catch: Throwable -> L64
        this.smallPaint.setColor(this.pdfService);     // Catch: Throwable -> L64
        TextPaint r7 = new TextPaint(this.smallPaint);     // Catch: Throwable -> L64
        IosFonts.onNewPaint(r7);     // Catch: Throwable -> L64
        IosFonts.paintSetTextSize(r7, 9.0f);     // Catch: Throwable -> L64
        this.canvas.drawText(subtitle(r16, r17, r18, r19) + " — iOSgram", 36.0f, this.y + 9.0f, r7);     // Catch: Throwable -> L64
        this.y = this.y + 22.0f;     // Catch: Throwable -> L64
        int r2 = -1;
        final int r8 = r16;
    L17:
        if (r8 >= r17) goto L48;
        if (this.ex.isCancelled() == true) goto L20;
        IosgramExport.Entry r9 = this.ex.entries.get(r8);     // Catch: Throwable -> L64
        int r10 = dayKey(r9.date);     // Catch: Throwable -> L64
        boolean r11 = true;
        if (r10 == r2) goto L27;
        pdfPill(this.dayFormat.format(new Date(((long) r9.date) * 1000)), true);     // Catch: Throwable -> L64
        r2 = r10;
    L27:
        if (r9.service == false) goto L29;
        pdfPill(clean(r9.serviceText), false);     // Catch: Throwable -> L64
    L47:
        r8 = r8 + 1;     // Catch: Throwable -> L64
        goto L17
    L29:
        if (r8 <= r16) goto L31;
        IosgramExport.Entry r12 = this.ex.entries.get(r8 - 1);     // Catch: Throwable -> L64
    L32:
        if (r12 != null) goto L34;
    L44:
        pdfBubble(r9, r11);     // Catch: Throwable -> L64
        if (((r8 - r16) % 100) != 0) goto L47;
        final int r13 = this.ex.entries.size();     // Catch: Throwable -> L64
        AndroidUtilities.runOnUIThread(new IosgramExportWriters$$ExternalSyntheticLambda6(r20, r8, r13));     // Catch: Throwable -> L64
        goto L47
    L34:
        if (r12.service == true) goto L44;
        if (r12.senderId != r9.senderId) goto L44;
        if (r12.out != r9.out) goto L44;
        if ((r9.date - r12.date) > 300) goto L44;
        if (dayKey(r12.date) != r10) goto L44;
        r11 = false;
        goto L44
    L31:
        r12 = null;
        goto L32
    L20:
        PdfDocument.Page r110 = this.page;
        if (r110 != null) goto L77;
    L55:
        this.pdf.close();
        this.pdf = null;
        return;
    L77:
        this.pdf.finishPage(r110);     // Catch: Throwable -> L71
    L54:
        this.page = null;
        goto L55
    L48:
        finishPage();     // Catch: Throwable -> L64
        FileOutputStream r1 = new FileOutputStream(r15);     // Catch: Throwable -> L64
        this.pdf.writeTo(r1);     // Catch: Throwable -> L57
        r1.close();     // Catch: Throwable -> L64
        r110 = this.page;
        if (r110 == null) goto L55;
    L57:
        th = move-exception;
        r1.close();     // Catch: Throwable -> L61
    L87:
        throw th;     // Catch: Throwable -> L64
    L61:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L64
        throw th;     // Catch: Throwable -> L64
    L64:
        th = move-exception;
        PdfDocument.Page r0 = this.page;
        if (r0 != null) goto L73;
    L69:
        this.pdf.close();
        this.pdf = null;
        throw th;
    L73:
        this.pdf.finishPage(r0);     // Catch: Throwable -> L72
    L68:
        this.page = null;
        goto L69
    L5:
        if (Color.alpha(this.look.inBubble) >= 255) goto L7;
        int r4 = -921100;
    L8:
        this.pdfIn = r4;
        if (Color.alpha(this.look.outBubble) < 255) goto L11;
        r5 = this.look.outBubble;
    L11:
        this.pdfOut = r5;
        this.pdfText = this.look.textIn;
        this.pdfLink = this.look.linkIn;
        if (AndroidUtilities.computePerceivedBrightness(this.pdfIn) <= 0.95f) goto L15;
        this.pdfIn = -921100;
        goto L15
    L7:
        r4 = this.look.inBubble;
        goto L8
    }

    static /* synthetic */ void lambda$writePdf$6(IosgramExport.Progress r1, int r2, int r3) {
        r1.onProgress(r2, r3, 2);
    }

    private void newPage() {
        if (this.page == null) goto L5;
        finishPage();
    L5:
        this.pageNumber++;
        PdfDocument.Page r0 = this.pdf.startPage(new PdfDocument.PageInfo.Builder(595, 842, this.pageNumber).create());
        this.page = r0;
        this.canvas = r0.getCanvas();
        this.y = 36.0f;
    }

    private void finishPage() {
        if (this.page != null) goto L5;
        return;
    L5:
        this.smallPaint.setColor(this.pdfService);
        String r0 = String.valueOf(this.pageNumber);
        this.canvas.drawText(r0, (595.0f - this.smallPaint.measureText(r0)) / 2.0f, 824.0f, this.smallPaint);
        this.pdf.finishPage(this.page);
        this.page = null;
    }

    private void pdfPill(String r8, boolean r9) {
        if (r9 == false) goto L5;
        TextPaint r10 = this.boldPaint;
    L6:
        TextPaint r0 = new TextPaint(r10);
        IosFonts.onNewPaint(r0);
        IosFonts.paintSetTextSize(r0, 8.5f);
        r0.setColor(-9605774);
        StaticLayout r11 = layout(r8, r0, 443, Layout.Alignment.ALIGN_CENTER);
        float r12 = 0.0f;
        int r1 = 0;
    L8:
        if (r1 >= r11.getLineCount()) goto L10;
        r12 = Math.max(r12, r11.getLineWidth(r1));
        r1 = r1 + 1;
        goto L8
    L10:
        float r2 = r11.getHeight() + 6;
        if (((this.y + r2) + 8.0f) <= bottom()) goto L13;
        newPage();
    L13:
        this.y += 4.0f;
        this.fill.setColor(-1184272);
        float r6 = this.y;
        float r3 = r2 / 2.0f;
        this.canvas.drawRoundRect(new RectF(((595.0f - r12) / 2.0f) - 8.0f, r6, ((r12 + 595.0f) / 2.0f) + 8.0f, r6 + r2), Math.min(9.0f, r3), Math.min(9.0f, r3), this.fill);
        this.canvas.save();
        this.canvas.translate(76.0f, this.y + 3.0f);
        r11.draw(this.canvas);
        this.canvas.restore();
        this.y += r2 + 6.0f;
        return;
    L5:
        r10 = this.textPaint;
        goto L6
    }

    private static StaticLayout layout(CharSequence r8, TextPaint r9, int r10, Layout.Alignment r11) {
        return new StaticLayout(r8, r9, Math.max(10, r10), r11, 1.08f, 0.0f, false);
    }

    private CharSequence spanned(String r8, ArrayList<TLRPC.MessageEntity> r9) {
        if (r8 != null) goto L4;
        r8 = "";
    L4:
        SpannableStringBuilder r0 = new SpannableStringBuilder(r8);
        if (r9 == null) goto L45;
        Iterator<TLRPC.MessageEntity> r10 = r9.iterator();
    L8:
        if (r10.hasNext() == false) goto L45;
        TLRPC.MessageEntity r2 = r10.next();
        int r3 = Math.max(0, Math.min(r8.length(), r2.offset));
        int r4 = Math.max(r3, Math.min(r8.length(), r2.offset + r2.length));
        if (r4 <= r3) goto L8;
        if ((r2 instanceof TLRPC.TL_messageEntityBold) == false) goto L15;
        Object r5 = new StyleSpan(1);
    L42:
        if (r5 == null) goto L8;
        r0.setSpan(r5, r3, r4, 33);
        goto L8
    L15:
        if ((r2 instanceof TLRPC.TL_messageEntityItalic) == false) goto L18;
        r5 = new StyleSpan(2);
        goto L42
    L18:
        if ((r2 instanceof TLRPC.TL_messageEntityUnderline) == false) goto L21;
        r5 = new UnderlineSpan();
        goto L42
    L21:
        if ((r2 instanceof TLRPC.TL_messageEntityStrike) == false) goto L24;
        r5 = new StrikethroughSpan();
        goto L42
    L24:
        if ((r2 instanceof TLRPC.TL_messageEntityCode) == false) goto L26;
    L41:
        r5 = new TypefaceSpan("monospace");
        goto L42
    L26:
        if ((r2 instanceof TLRPC.TL_messageEntityPre) == true) goto L41;
        if (this.o.links == true) goto L30;
    L40:
        r5 = null;
        goto L42
    L30:
        if ((r2 instanceof TLRPC.TL_messageEntityUrl) == false) goto L32;
    L39:
        r5 = new ForegroundColorSpan(this.pdfLink);
        goto L42
    L32:
        if ((r2 instanceof TLRPC.TL_messageEntityTextUrl) == true) goto L39;
        if ((r2 instanceof TLRPC.TL_messageEntityMention) == true) goto L39;
        if ((r2 instanceof TLRPC.TL_messageEntityEmail) == true) goto L39;
        if ((r2 instanceof TLRPC.TL_messageEntityHashtag) == false) goto L40;
    L45:
        if (this.o.emoji == true) goto L61;
        int r7 = r0.length() - 1;
    L47:
        if (r7 < 0) goto L61;
        char r11 = r0.charAt(r7);
        if (Character.isLowSurrogate(r11) == false) goto L58;
        if (r7 <= 0) goto L58;
        int r12 = r7 - 1;
        if (Character.isHighSurrogate(r0.charAt(r12)) == false) goto L58;
        if (isEmojiCp(Character.toCodePoint(r0.charAt(r12), r11)) == false) goto L56;
        r0.delete(r12, r7 + 1);
    L56:
        r7 = r7 - 1;
    L60:
        r7 = r7 - 1;
    L58:
        if (isEmojiCp(r11) == false) goto L60;
        r0.delete(r7, r7 + 1);
    L61:
        return r0;
    }

    /* JADX WARN: Failed to calculate best type for var: r10v11 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r10v11 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r10v13 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r10v13 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r10v17 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r10v17 ??, new type: android.graphics.BitmapShader
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r10v23 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r10v23 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r10v5 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r10v5 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r10v7 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r10v7 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r10v8 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r10v8 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r11v20 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r11v20 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r11v25 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r11v25 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r11v27 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r11v27 ??, new type: android.graphics.Matrix
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r12v17 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r12v17 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r12v22 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r12v22 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r12v24 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r12v24 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r12v6 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r12v6 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r12v7 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r12v7 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r12v8 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r12v8 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r12v9 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r12v9 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v11 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v11 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v12 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v12 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v13 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v13 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v14 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v14 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v15 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v15 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v16 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v16 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v17 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v17 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v20 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v20 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v21 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v21 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v23 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v23 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v25 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v25 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v26 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v26 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v28 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v28 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v29 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v29 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v30 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v30 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v31 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v31 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v32 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v32 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r13v33 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r13v33 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r14v4 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r14v4 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r15v3 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r15v3 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r15v4 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r15v4 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r15v5 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r15v5 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r15v6 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r15v6 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r15v7 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r15v7 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r15v8 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r15v8 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r15v9 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r15v9 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r1v10 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r1v10 ??, new type: android.graphics.Canvas
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r1v15 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r1v15 ??, new type: android.graphics.Canvas
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r1v2 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r1v2 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r1v20 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r1v20 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r1v23 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r1v23 ??, new type: android.graphics.Canvas
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r1v29 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r1v29 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r1v3 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r1v3 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r1v33 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r1v33 ??, new type: android.graphics.Canvas
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r1v4 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r1v4 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r1v8 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r1v8 ??, new type: android.graphics.Canvas
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r20v0 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r20v0 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r20v1 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r20v1 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r20v2 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r20v2 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r21v1 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r21v1 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r23v0 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r23v0 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r23v1 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r23v1 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r23v4 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r23v4 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r30v0 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r30v0 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r35v0 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r35v0 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r35v1 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r35v1 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r35v2 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r35v2 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r37v0 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r37v0 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r37v1 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r37v1 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r37v2 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r37v2 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v1 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v1 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v10 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v10 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v11 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v11 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v14 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v14 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v15 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v15 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v16 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v16 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v17 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v17 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v2 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v2 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v22 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v22 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v25 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v25 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v26 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v26 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v27 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v27 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v28 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v28 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v29 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v29 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v30 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v30 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v34 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v34 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v41 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v41 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v42 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v42 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v44 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v44 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v45 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v45 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v46 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v46 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v47 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v47 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v8 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v8 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r6v9 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r6v9 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v1 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v1 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.calculateFromBounds(FixTypesVisitor.java:159)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.setBestType(FixTypesVisitor.java:136)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.deduceType(FixTypesVisitor.java:241)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryDeduceTypes(FixTypesVisitor.java:224)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.visit(FixTypesVisitor.java:94)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 6 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v1 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v1 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v10 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v10 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v11 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v11 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v12 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v12 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v13 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v13 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v2 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v2 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v21 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v21 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v27 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v27 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v28 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v28 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v29 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v29 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v3 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v3 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v30 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v30 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v34 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v34 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v7 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v7 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r7v9 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v9 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /* JADX WARN: Failed to calculate best type for var: r8v4 ??
    jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r8v4 ??, new type: float
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.calculateFromBounds(TypeInferenceVisitor.java:147)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.setBestType(TypeInferenceVisitor.java:125)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.lambda$runTypePropagation$2(TypeInferenceVisitor.java:103)
    	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.runTypePropagation(TypeInferenceVisitor.java:103)
    	at jadx.core.dex.visitors.typeinference.TypeInferenceVisitor.visit(TypeInferenceVisitor.java:75)
    Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
    	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
    	... 7 more
     */
    /*  JADX ERROR: Types fix failed
        jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r7v1 ??, new type: float
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
        	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryPossibleTypes(FixTypesVisitor.java:186)
        	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.deduceType(FixTypesVisitor.java:245)
        	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryDeduceTypes(FixTypesVisitor.java:224)
        	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.visit(FixTypesVisitor.java:94)
        Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
        	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
        	... 5 more
        */
    private void pdfBubble(org.telegram.ui.iosgram.IosgramExport.Entry r39, boolean r40) {
        /*  JADX ERROR: Simple mode code generation failed
            jadx.core.utils.exceptions.CodegenException: Error generate insn: 0x0280: CAST (r7v27 ?? I:float) = (float) (r7v26 int) in method: org.telegram.ui.iosgram.IosgramExportWriters.pdfBubble(org.telegram.ui.iosgram.IosgramExport$Entry, boolean):void, file: /home/user/workspace/r8_recovery_33e_dex/classes8.dex
            	at jadx.core.codegen.InsnGen.makeInsn(InsnGen.java:310)
            	at jadx.core.codegen.InsnGen.makeInsn(InsnGen.java:273)
            	at jadx.core.codegen.MethodGen.generateSimpleCode(MethodGen.java:348)
            	at jadx.core.codegen.MethodGen.addSimpleMethodCode(MethodGen.java:316)
            	at jadx.core.codegen.MethodGen.addInstructions(MethodGen.java:279)
            	at jadx.core.codegen.ClassGen.addMethodCode(ClassGen.java:420)
            	at jadx.core.codegen.ClassGen.addMethod(ClassGen.java:345)
            	at jadx.core.codegen.ClassGen.lambda$addInnerClsAndMethods$3(ClassGen.java:299)
            	at java.base/java.util.stream.ForEachOps$ForEachOp$OfRef.accept(ForEachOps.java:183)
            	at java.base/java.util.ArrayList.forEach(ArrayList.java:1511)
            	at java.base/java.util.stream.SortedOps$RefSortingSink.end(SortedOps.java:395)
            	at java.base/java.util.stream.Sink$ChainedReference.end(Sink.java:258)
            Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.ArgType.getPrimitiveType()" because "type" is null
            	at jadx.core.codegen.ClassGen.useType(ClassGen.java:564)
            	at jadx.core.codegen.InsnGen.useType(InsnGen.java:269)
            	at jadx.core.codegen.InsnGen.declareVar(InsnGen.java:166)
            	at jadx.core.codegen.InsnGen.declareVar(InsnGen.java:159)
            	at jadx.core.codegen.InsnGen.assignVar(InsnGen.java:152)
            	at jadx.core.codegen.InsnGen.makeInsn(InsnGen.java:299)
            	... 11 more
            */
        /*
            Method dump skipped, instruction units count: 1456
            To view this dump add '--comments-level debug' option
        */
        throw new UnsupportedOperationException("Method not decompiled: org.telegram.ui.iosgram.IosgramExportWriters.pdfBubble(org.telegram.ui.iosgram.IosgramExport$Entry, boolean):void");
    }

    private void drawTail(RectF r8, boolean r9) {
        Path r0 = new Path();
        if (r9 == false) goto L5;
        r0.moveTo(r8.right - 8.0f, r8.bottom - 10.0f);
        r0.quadTo(r8.right - 4.0f, r8.bottom - 2.0f, r8.right + 4.0f, r8.bottom);
        r0.quadTo(r8.right - 6.0f, r8.bottom, r8.right - 14.0f, r8.bottom - 2.0f);
    L6:
        r0.close();
        this.canvas.drawPath(r0, this.fill);
        return;
    L5:
        r0.moveTo(r8.left + 8.0f, r8.bottom - 10.0f);
        r0.quadTo(r8.left + 4.0f, r8.bottom - 2.0f, r8.left - 4.0f, r8.bottom);
        r0.quadTo(r8.left + 6.0f, r8.bottom, r8.left + 14.0f, r8.bottom - 2.0f);
        goto L6
    }

    private static float maxLineWidth(StaticLayout r3) {
        float r0 = 0.0f;
        int r1 = 0;
    L4:
        if (r1 >= r3.getLineCount()) goto L6;
        r0 = Math.max(r0, r3.getLineWidth(r1));
        r1 = r1 + 1;
        goto L4
    L6:
        return r0;
    }
}
