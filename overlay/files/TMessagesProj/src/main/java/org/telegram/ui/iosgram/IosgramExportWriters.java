package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.ios.IosFonts;

import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import org.telegram.tlgen.*;

/** F5 writers: Telegram-like HTML (with search and optional statistics), plain TXT and a paginated PDF. */
public final class IosgramExportWriters {

    // ---- look (captured on the UI thread before the export starts) -----------------------------------------------

    public static class Look {
        public boolean dark;
        public int inBubble, outBubble, textIn, textOut, timeIn, timeOut, linkIn, linkOut, replyIn, replyOut, check;
        public int serviceBg, serviceText, accent, background;
        public int[] avatar1 = new int[7], avatar2 = new int[7], names = new int[7];
        public String wallpaper; // data URI or null
        public String avatar; // data URI of the chat avatar (circle PNG)

        public static Look capture(IosgramExport ex) {
            final Look l = new Look();
            l.dark = Theme.isCurrentThemeDark();
            l.inBubble = Theme.getColor(Theme.key_chat_inBubble);
            l.outBubble = Theme.getColor(Theme.key_chat_outBubble);
            l.textIn = Theme.getColor(Theme.key_chat_messageTextIn);
            l.textOut = Theme.getColor(Theme.key_chat_messageTextOut);
            l.timeIn = Theme.getColor(Theme.key_chat_inTimeText);
            l.timeOut = Theme.getColor(Theme.key_chat_outTimeText);
            l.linkIn = Theme.getColor(Theme.key_chat_messageLinkIn);
            l.linkOut = Theme.getColor(Theme.key_chat_messageLinkOut);
            l.replyIn = Theme.getColor(Theme.key_chat_inReplyLine);
            l.replyOut = Theme.getColor(Theme.key_chat_outReplyLine);
            l.check = Theme.getColor(Theme.key_chat_outSentCheck);
            l.serviceBg = Theme.getColor(Theme.key_chat_serviceBackground);
            l.serviceText = Theme.getColor(Theme.key_chat_serviceText);
            l.accent = Theme.getColor(Theme.key_featuredStickers_addButton);
            l.background = l.dark ? 0xFF000000 : 0xFFDCE6EE;
            for (int i = 0; i < 7; i++) {
                l.avatar1[i] = Theme.getColor(Theme.keys_avatar_background[i]);
                l.avatar2[i] = Theme.getColor(Theme.keys_avatar_background2[i]);
                l.names[i] = Theme.getColor(Theme.keys_avatar_nameInMessage[i]);
            }
            if (ex.options.format == IosgramExport.FORMAT_HTML) {
                try {
                    final Drawable wp = Theme.getCachedWallpaperNonBlocking();
                    if (wp != null) {
                        final int w = 540;
                        final int h = Math.round(w * Math.max(1.4f, AndroidUtilities.displaySize.y / (float) Math.max(1, AndroidUtilities.displaySize.x)));
                        final Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                        final Canvas c = new Canvas(b);
                        c.drawColor(l.background);
                        final android.graphics.Rect old = new android.graphics.Rect(wp.getBounds());
                        wp.setBounds(0, 0, w, h);
                        wp.draw(c);
                        wp.setBounds(old);
                        l.wallpaper = "data:image/jpeg;base64," + IosgramExport.base64(compress(b, Bitmap.CompressFormat.JPEG, 72));
                        b.recycle();
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
                try {
                    l.avatar = avatarDataUri(ex, ex.user != null ? ex.user : ex.chat, 120);
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
            return l;
        }
    }

    static byte[] compress(Bitmap b, Bitmap.CompressFormat f, int q) {
        final ByteArrayOutputStream bos = new ByteArrayOutputStream();
        b.compress(f, q, bos);
        return bos.toByteArray();
    }

    /** Circle avatar: the cached small photo or the Telegram initials drawable. */
    static String avatarDataUri(IosgramExport ex, Object peer, int size) {
        if (peer == null) return null;
        File f = null;
        if (peer instanceof TLGen_User && ((TLGen_User) peer).photo != null && ((TLGen_User) peer).photo.photo_small != null) {
            f = FileLoader.getInstance(ex.account).getPathToAttach(((TLGen_User) peer).photo.photo_small, true);
        } else if (peer instanceof TLGen_Chat && ((TLGen_Chat) peer).photo != null && ((TLGen_Chat) peer).photo.photo_small != null) {
            f = FileLoader.getInstance(ex.account).getPathToAttach(((TLGen_Chat) peer).photo.photo_small, true);
        }
        final Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(out);
        Bitmap src = f != null && f.exists() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
        if (src != null) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            final BitmapShader sh = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            final android.graphics.Matrix m = new android.graphics.Matrix();
            final float k = size / (float) Math.min(src.getWidth(), src.getHeight());
            m.setScale(k, k);
            m.postTranslate((size - src.getWidth() * k) / 2f, (size - src.getHeight() * k) / 2f);
            sh.setLocalMatrix(m);
            p.setShader(sh);
            c.drawCircle(size / 2f, size / 2f, size / 2f, p);
            src.recycle();
        } else {
            final AvatarDrawable ad = new AvatarDrawable();
            ad.setInfo(ex.account, (org.telegram.tgnet.TLObject) peer);
            if (peer instanceof TLGen_User && UserObject.isUserSelf((TLGen_User) peer)) {
                ad.setAvatarType(AvatarDrawable.AVATAR_TYPE_SAVED);
            }
            ad.setTextSize(Math.round(size * 0.4f));
            ad.setBounds(0, 0, size, size);
            ad.draw(c);
        }
        final String uri = "data:image/png;base64," + IosgramExport.base64(compress(out, Bitmap.CompressFormat.PNG, 100));
        out.recycle();
        return uri;
    }

    // ---- shared helpers -------------------------------------------------------------------------------------------

    private final IosgramExport ex;
    private final IosgramExport.Options o;
    private final Look look;
    private final Locale locale;
    private final SimpleDateFormat dayFormat, dayShort, fullFormat;
    private final HashMap<Long, String> senderAvatars = new HashMap<>();

    public IosgramExportWriters(IosgramExport ex, Look look) {
        this.ex = ex;
        this.o = ex.options;
        this.look = look;
        Locale l;
        try {
            l = LocaleController.getInstance().getCurrentLocale();
        } catch (Throwable e) {
            l = Locale.getDefault();
        }
        locale = l;
        dayFormat = new SimpleDateFormat("d MMMM yyyy", locale);
        dayShort = new SimpleDateFormat("dd.MM.yyyy", locale);
        fullFormat = new SimpleDateFormat("dd.MM.yyyy HH:mm", locale);
    }

    private String time(int date) {
        try {
            return LocaleController.getInstance().getFormatterDay().format(date * 1000L);
        } catch (Throwable e) {
            return new SimpleDateFormat("HH:mm", locale).format(new Date(date * 1000L));
        }
    }

    private static int dayKey(int date) {
        final java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(date * 1000L);
        return c.get(java.util.Calendar.YEAR) * 1000 + c.get(java.util.Calendar.DAY_OF_YEAR);
    }

    static boolean isEmojiCp(int cp) {
        return cp >= 0x1F000 && cp <= 0x1FAFF || cp >= 0x2600 && cp <= 0x27BF || cp >= 0x2B00 && cp <= 0x2BFF
            || cp == 0xFE0F || cp == 0x200D || cp == 0x20E3 || cp >= 0xE0020 && cp <= 0xE007F || cp == 0x00A9 || cp == 0x00AE
            || cp >= 0x2190 && cp <= 0x21FF || cp >= 0x2300 && cp <= 0x23FF || cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299;
    }

    static String stripEmoji(String s) {
        if (s == null) return null;
        final StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); ) {
            final int cp = s.codePointAt(i);
            if (!isEmojiCp(cp)) b.appendCodePoint(cp);
            i += Character.charCount(cp);
        }
        return b.toString();
    }

    private String clean(String s) {
        if (s == null) return "";
        return o.emoji ? s : stripEmoji(s);
    }

    static String esc(String s) {
        if (s == null) return "";
        final StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            switch (c) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                case '\r': break;
                default: b.append(c);
            }
        }
        return b.toString();
    }

    private static String hex(int c) {
        return String.format(Locale.US, "#%06X", c & 0xFFFFFF);
    }

    private static String rgba(int c, float a) {
        return String.format(Locale.US, "rgba(%d,%d,%d,%.3f)", Color.red(c), Color.green(c), Color.blue(c), a * Color.alpha(c) / 255f);
    }

    private static String rgbaRaw(int c) {
        return rgba(c, 1f);
    }

    private int colorIndex(long peerId) {
        return AvatarDrawable.getColorIndex(peerId);
    }

    private boolean showNames() {
        return ex.group;
    }

    // ---- entities → HTML ------------------------------------------------------------------------------------------

    private static final class Ev {
        final TLRPC.MessageEntity e;
        final int start, end;

        Ev(TLRPC.MessageEntity e, int start, int end) {
            this.e = e;
            this.start = start;
            this.end = end;
        }
    }

    private String openTag(Ev v, String text) {
        final TLRPC.MessageEntity e = v.e;
        if (e instanceof TLRPC.TL_messageEntityBold) return "<b>";
        if (e instanceof TLRPC.TL_messageEntityItalic) return "<i>";
        if (e instanceof TLRPC.TL_messageEntityUnderline) return "<u>";
        if (e instanceof TLRPC.TL_messageEntityStrike) return "<s>";
        if (e instanceof TLRPC.TL_messageEntityCode) return "<code>";
        if (e instanceof TLRPC.TL_messageEntityPre) return "<span class=\"pre\">";
        if (e instanceof TLRPC.TL_messageEntityBlockquote) return "<span class=\"q\">";
        if (e instanceof TLRPC.TL_messageEntitySpoiler) return "<span class=\"sp\" onclick=\"this.classList.add('on')\">";
        final String piece = text.substring(v.start, v.end);
        if (o.links) {
            if (e instanceof TLRPC.TL_messageEntityTextUrl && e.url != null) return "<a href=\"" + esc(e.url) + "\" target=\"_blank\" rel=\"noopener\">";
            if (e instanceof TLRPC.TL_messageEntityUrl) {
                final String url = piece.matches("(?i)^[a-z][a-z0-9+.-]*://.*") ? piece : "https://" + piece;
                return "<a href=\"" + esc(url) + "\" target=\"_blank\" rel=\"noopener\">";
            }
            if (e instanceof TLRPC.TL_messageEntityEmail) return "<a href=\"mailto:" + esc(piece) + "\">";
            if (e instanceof TLRPC.TL_messageEntityMention) return "<a href=\"https://t.me/" + esc(piece.replace("@", "")) + "\" target=\"_blank\" rel=\"noopener\">";
            if (e instanceof TLRPC.TL_messageEntityPhone) return "<a href=\"tel:" + esc(piece) + "\">";
            if (e instanceof TLRPC.TL_messageEntityHashtag || e instanceof TLRPC.TL_messageEntityCashtag
                || e instanceof TLRPC.TL_messageEntityBotCommand || e instanceof TLRPC.TL_messageEntityMentionName
                || e instanceof TLRPC.TL_inputMessageEntityMentionName) return "<span class=\"lk\">";
        }
        return null;
    }

    private static String closeTag(String open) {
        if (open.startsWith("<a")) return "</a>";
        if (open.startsWith("<span")) return "</span>";
        return "</" + open.substring(1, open.indexOf('>')).split(" ")[0] + ">";
    }

    String textHtml(String text, ArrayList<TLRPC.MessageEntity> entities) {
        if (TextUtils.isEmpty(text)) return "";
        final int len = text.length();
        final ArrayList<Ev> evs = new ArrayList<>();
        if (entities != null) {
            for (TLRPC.MessageEntity e : entities) {
                final int s = Math.max(0, Math.min(len, e.offset));
                final int en = Math.max(s, Math.min(len, e.offset + e.length));
                if (en > s) evs.add(new Ev(e, s, en));
            }
        }
        final TreeSet<Integer> bounds = new TreeSet<>();
        for (Ev v : evs) {
            bounds.add(v.start);
            bounds.add(v.end);
        }
        // starts: longer first so they wrap the shorter ones
        Collections.sort(evs, (a, b) -> a.start != b.start ? Integer.compare(a.start, b.start) : Integer.compare(b.end, a.end));
        final StringBuilder out = new StringBuilder(len + 64);
        final ArrayList<Ev> stack = new ArrayList<>();
        final ArrayList<String> stackTags = new ArrayList<>();
        int evIndex = 0;
        int i = 0;
        while (i <= len) {
            if (bounds.contains(i)) {
                // close the entities ending here (re-opening the ones that must stay open)
                boolean any = false;
                for (Ev v : stack) if (v.end == i) any = true;
                if (any) {
                    final ArrayList<Ev> reopen = new ArrayList<>();
                    final ArrayList<String> reopenTags = new ArrayList<>();
                    while (!stack.isEmpty()) {
                        final int top = stack.size() - 1;
                        final Ev v = stack.remove(top);
                        final String tag = stackTags.remove(top);
                        out.append(closeTag(tag));
                        if (v.end != i) {
                            reopen.add(0, v);
                            reopenTags.add(0, tag);
                        }
                        boolean more = false;
                        for (Ev w : stack) if (w.end == i) more = true;
                        if (!more) break;
                    }
                    for (int k = 0; k < reopen.size(); k++) {
                        out.append(reopenTags.get(k));
                        stack.add(reopen.get(k));
                        stackTags.add(reopenTags.get(k));
                    }
                }
                while (evIndex < evs.size() && evs.get(evIndex).start == i) {
                    final Ev v = evs.get(evIndex++);
                    final String tag = openTag(v, text);
                    if (tag != null) {
                        out.append(tag);
                        stack.add(v);
                        stackTags.add(tag);
                    }
                }
            }
            if (i == len) break;
            final int cp = text.codePointAt(i);
            final int n = Character.charCount(cp);
            if (o.emoji || !isEmojiCp(cp)) {
                out.append(esc(text.substring(i, i + n)));
            }
            i += n;
        }
        for (int k = stackTags.size() - 1; k >= 0; k--) out.append(closeTag(stackTags.get(k)));
        return out.toString();
    }

    // ---- icons ----------------------------------------------------------------------------------------------------

    private static String iconPath(int kind) {
        switch (kind) {
            case IosgramExport.KIND_PHOTO: return "<rect x='3' y='5' width='18' height='14' rx='2'/><path d='M3 16l5-5 4 4 3-3 6 6'/><circle cx='16' cy='9' r='1.5'/>";
            case IosgramExport.KIND_VIDEO:
            case IosgramExport.KIND_ROUND:
            case IosgramExport.KIND_GIF: return "<path d='M8 5v14l11-7z' fill='#fff' stroke='none'/>";
            case IosgramExport.KIND_VOICE: return "<rect x='9' y='3' width='6' height='11' rx='3'/><path d='M5 11a7 7 0 0 0 14 0M12 18v3'/>";
            case IosgramExport.KIND_MUSIC: return "<path d='M9 18V5l11-2v13'/><circle cx='6' cy='18' r='3'/><circle cx='17' cy='16' r='3'/>";
            case IosgramExport.KIND_GEO: return "<path d='M12 22s7-7.5 7-12a7 7 0 0 0-14 0c0 4.5 7 12 7 12z'/><circle cx='12' cy='10' r='2.5'/>";
            case IosgramExport.KIND_CONTACT: return "<circle cx='12' cy='8' r='4'/><path d='M4 21a8 8 0 0 1 16 0'/>";
            case IosgramExport.KIND_POLL: return "<path d='M6 20V10M12 20V4M18 20v-6'/>";
            case IosgramExport.KIND_STICKER: return "<circle cx='12' cy='12' r='9'/><path d='M8 14s1.5 2 4 2 4-2 4-2M9 9h.01M15 9h.01'/>";
            case IosgramExport.KIND_FILE: return "<path d='M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z'/><path d='M14 2v6h6'/>";
            default: return "<path d='M21 11l-9 9a5 5 0 0 1-7-7l9-9a3.5 3.5 0 0 1 5 5l-9 9a2 2 0 0 1-3-3l8-8'/>";
        }
    }

    private static String icon(int kind) {
        return "<svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='#fff' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'>" + iconPath(kind) + "</svg>";
    }

    // ---- HTML -----------------------------------------------------------------------------------------------------

    private HashMap<Integer, String> zipMediaPaths;

    public void writeHtml(File file, int from, int to, int part, int parts, IosgramExport.Progress progress) throws Exception {
        zipMediaPaths = null;
        try (Writer w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8), 1 << 16)) {
            writeHtmlToWriter(w, from, to, part, parts, progress);
        }
    }

    /** 32c IMP-04: streams media files into media/ inside a ZIP archive alongside index.html (0 Base64 inflation). */
    public void writeZip(File file, int from, int to, int part, int parts, IosgramExport.Progress progress) throws Exception {
        zipMediaPaths = new HashMap<>();
        try (java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(new java.io.BufferedOutputStream(new FileOutputStream(file), 1 << 16))) {
            if (o.media == IosgramExport.MEDIA_INLINE) {
                final byte[] copyBuf = new byte[8192];
                for (int i = from; i < to; i++) {
                    if (ex.isCancelled()) return;
                    final IosgramExport.Entry e = ex.entries.get(i);
                    if (e.kind == IosgramExport.KIND_PHOTO && e.photoFile != null && e.photoFile.exists()) {
                        final byte[] jpg = IosgramExport.jpeg(e.photoFile, 1280, 82);
                        if (jpg != null) {
                            final String rel = "media/photo_" + e.id + ".jpg";
                            zos.putNextEntry(new java.util.zip.ZipEntry(rel));
                            zos.write(jpg);
                            zos.closeEntry();
                            zipMediaPaths.put(e.id, rel);
                        }
                    } else if (e.docFile != null && e.docFile.exists() && e.docFile.length() > 0 && e.docFile.length() <= (50L << 20)) {
                        String rawName = e.docName == null ? ("doc_" + e.id) : e.docName.replaceAll("[\\\\/:*?\"<>|\\r\\n]+", "_");
                        if (rawName.isEmpty()) rawName = "doc_" + e.id;
                        final String rel = "media/" + e.id + "_" + rawName;
                        zos.putNextEntry(new java.util.zip.ZipEntry(rel));
                        try (java.io.FileInputStream fin = new java.io.FileInputStream(e.docFile)) {
                            int r;
                            while ((r = fin.read(copyBuf)) > 0) zos.write(copyBuf, 0, r);
                        }
                        zos.closeEntry();
                        zipMediaPaths.put(e.id, rel);
                    }
                }
            }
            zos.putNextEntry(new java.util.zip.ZipEntry("index.html"));
            final Writer w = new BufferedWriter(new OutputStreamWriter(zos, StandardCharsets.UTF_8), 1 << 16);
            writeHtmlToWriter(w, from, to, part, parts, progress);
            w.flush();
            zos.closeEntry();
        } finally {
            zipMediaPaths = null;
        }
    }

    private void writeHtmlToWriter(Writer w, int from, int to, int part, int parts, IosgramExport.Progress progress) throws Exception {
        {
            final IosgramExport.Summary s = ex.summary;
            w.write("<!DOCTYPE html>\n<html lang=\"" + (IosgramConfig.isRussian() ? "ru" : "en") + "\"><head><meta charset=\"utf-8\">");
            w.write("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,viewport-fit=cover\">");
            w.write("<meta name=\"generator\" content=\"" + IosgramConfig.APP_NAME + "\">");
            w.write("<title>" + esc(ex.title) + (parts > 1 ? " (" + (part + 1) + "/" + parts + ")" : "") + "</title><style>");
            writeCss(w);
            w.write("</style></head><body>");
            // header: avatar + name pill, search button (+ statistics)
            // #83 X15: the pill keeps the name and a short line (count, part) — the date range did not fit; the dates are in the separators
            final int nMsgs = to - from;
            String sub = nMsgs + " " + LocaleController.formatPluralString("messages", nMsgs).replaceAll("^\\d+\\s*", "");
            if (parts > 1) sub += ", " + t("часть ", "part ") + (part + 1) + "/" + parts;
            w.write("<header class=\"top\" id=\"top\"><div class=\"bar\" id=\"bar\">");
            w.write("<div class=\"gl btn ghost\"></div>");
            w.write("<div class=\"gl pill\">");
            if (look.avatar != null) w.write("<img class=\"hav\" alt=\"\" src=\"" + look.avatar + "\">");
            w.write("<div class=\"ht\"><div class=\"s1\">" + esc(sub) + "</div></div></div>");
            w.write("<div class=\"btns\">");
            if (ex.stats != null && part == 0) {
                w.write("<button class=\"gl btn\" title=\"" + esc(t("Статистика", "Statistics")) + "\" onclick=\"stats(1)\"><svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='2.2' stroke-linecap='round'><path d='M6 20V11M12 20V5M18 20v-7'/></svg></button>");
            }
            w.write("<button class=\"gl btn\" title=\"" + esc(t("Поиск", "Search")) + "\" onclick=\"openSearch()\"><svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='2.2' stroke-linecap='round'><circle cx='10.5' cy='10.5' r='6.5'/><path d='M20 20l-4.8-4.8'/></svg></button>");
            w.write("</div></div>");
            w.write("<div class=\"sbar\" id=\"sbar\"><div class=\"gl field\"><svg viewBox='0 0 24 24' width='18' height='18' fill='none' stroke='currentColor' stroke-width='2.4' stroke-linecap='round'><circle cx='10.5' cy='10.5' r='6.5'/><path d='M20 20l-4.8-4.8'/></svg>");
            w.write("<input id=\"q\" type=\"search\" autocomplete=\"off\" placeholder=\"" + esc(t("Поиск", "Search")) + "\"></div>");
            w.write("<button class=\"gl cancel\" onclick=\"closeSearch()\">" + esc(t("Отмена", "Cancel")) + "</button></div>");
            w.write("</header>");
            w.write("<main class=\"chat\" id=\"chat\">");
            // #83 X15: the full chat name lives in a hero block (it never fit in the pill)
            w.write("<section class=\"hero\">");
            if (look.avatar != null) w.write("<img class=\"hbig\" alt=\"\" src=\"" + look.avatar + "\">");
            w.write("<div class=\"hn\">" + esc(ex.title) + "</div><div class=\"hs\">" + esc(subtitle(from, to, part, parts)) + "</div></section>");
            int lastDay = -1;
            int i = from;
            int counter = from;
            while (i < to) {
                if (ex.isCancelled()) return;
                final IosgramExport.Entry e = ex.entries.get(i);
                final int day = dayKey(e.date);
                if (day != lastDay) {
                    lastDay = day;
                    w.write("<div class=\"day\"><span>" + esc(dayFormat.format(new Date(e.date * 1000L))) + "</span></div>");
                }
                if (e.service) {
                    w.write("<div class=\"svc\" id=\"m" + e.id + "\"><span class=\"tx\">" + esc(clean(e.serviceText)) + "</span></div>");
                    i++;
                    continue;
                }
                // album: consecutive inline photos with the same grouped id
                int j = i + 1;
                if (e.groupedId != 0 && e.kind == IosgramExport.KIND_PHOTO) {
                    while (j < to && ex.entries.get(j).groupedId == e.groupedId && ex.entries.get(j).kind == IosgramExport.KIND_PHOTO && dayKey(ex.entries.get(j).date) == day) j++;
                }
                final IosgramExport.Entry next = j < to ? ex.entries.get(j) : null;
                final IosgramExport.Entry prev = i > from ? ex.entries.get(i - 1) : null;
                final boolean first = prev == null || prev.service || prev.senderId != e.senderId || prev.out != e.out || e.date - prev.date > 300 || dayKey(prev.date) != day;
                final boolean last = next == null || next.service || next.senderId != e.senderId || next.out != e.out || next.date - e.date > 300 || dayKey(next.date) != day;
                writeBubble(w, i, j, first, last);
                i = j;
                if (i - counter >= 100) {
                    counter = i;
                    final int d = i, total = ex.entries.size();
                    AndroidUtilities.runOnUIThread(() -> progress.onProgress(d, total, IosgramExport.STAGE_WRITE));
                }
            }
            if (to <= from) {
                w.write("<div class=\"svc\"><span>" + esc(t("Нет сообщений по выбранным условиям", "No messages match the options")) + "</span></div>");
            }
            w.write("<div class=\"foot\"><span>" + esc(t("Экспортировано из ", "Exported from ") + IosgramConfig.APP_NAME + ", " + fullFormat.format(new Date())) + "</span></div>");
            w.write("</main>");
            w.write("<div class=\"gl nav\" id=\"nav\"><span id=\"cnt\"></span><button onclick=\"go(cur-1)\" aria-label=\"up\"><svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='2.4' stroke-linecap='round' stroke-linejoin='round'><path d='M6 15l6-6 6 6'/></svg></button><button onclick=\"go(cur+1)\" aria-label=\"down\"><svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='2.4' stroke-linecap='round' stroke-linejoin='round'><path d='M6 9l6 6 6-6'/></svg></button></div>");
            if (ex.stats != null && part == 0) {
                writeStats(w, ex.stats);
            }
            w.write("<script>");
            writeJs(w);
            w.write("</script></body></html>");
        }
    }

    private String subtitle(int from, int to, int part, int parts) {
        final int n = to - from;
        String s = n + " " + LocaleController.formatPluralString("messages", n).replaceAll("^\\d+\\s*", "");
        if (n > 0) {
            final int a = ex.entries.get(from).date, b = ex.entries.get(to - 1).date;
            s += ", " + dayShort.format(new Date(a * 1000L)) + (dayKey(a) != dayKey(b) ? " — " + dayShort.format(new Date(b * 1000L)) : "");
        }
        if (parts > 1) s += ", " + t("часть ", "part ") + (part + 1) + "/" + parts;
        return s;
    }

    private void writeCss(Writer w) throws Exception {
        final boolean d = look.dark;
        final StringBuilder c = new StringBuilder(8000);
        c.append(":root{");
        c.append("--bg:").append(hex(look.background)).append(";--in:").append(rgbaRaw(look.inBubble)).append(";--out:").append(rgbaRaw(look.outBubble));
        c.append(";--tin:").append(hex(look.textIn)).append(";--tout:").append(hex(look.textOut));
        c.append(";--mi:").append(rgbaRaw(look.timeIn)).append(";--mo:").append(rgbaRaw(look.timeOut));
        c.append(";--li:").append(hex(look.linkIn)).append(";--lo:").append(hex(look.linkOut));
        c.append(";--ri:").append(hex(look.replyIn)).append(";--ro:").append(hex(look.replyOut));
        c.append(";--ck:").append(hex(look.check));
        c.append(";--svc:").append(rgbaRaw(look.serviceBg)).append(";--svct:").append(hex(look.serviceText));
        c.append(";--acc:").append(hex(look.accent));
        c.append(";--glass:").append(d ? "rgba(30,30,32,.72)" : "rgba(255,255,255,.72)");
        c.append(";--label:").append(d ? "#fff" : "#000").append(";--sec:").append(d ? "rgba(235,235,245,.6)" : "rgba(60,60,67,.6)");
        c.append(";--sheet:").append(d ? "#1C1C1E" : "#F2F2F7").append(";--card:").append(d ? "#2C2C2E" : "#fff");
        c.append(";--sep:").append(d ? "rgba(84,84,88,.6)" : "rgba(60,60,67,.29)");
        c.append("}");
        c.append("*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}html{background:var(--bg)}");
        c.append("body{margin:0;min-height:100vh;font:16px/1.32 -apple-system,BlinkMacSystemFont,'SF Pro Text','Helvetica Neue',Roboto,'Segoe UI',Arial,'Noto Sans','Noto Sans Symbols','Noto Sans Symbols 2','Noto Sans Math','STIX Two Math','Cambria Math','Segoe UI Symbol','Apple Symbols','Noto Color Emoji','Apple Color Emoji','Segoe UI Emoji',sans-serif;color:var(--label);-webkit-font-smoothing:antialiased;");
        if (look.wallpaper != null) {
            c.append("background:var(--bg) url(").append(look.wallpaper).append(") center/cover fixed}");
        } else {
            c.append("background:").append(d ? "#000" : "linear-gradient(160deg,#dbe8c4,#a9cba3 40%,#d8d6a2)").append(" fixed}");
        }
        c.append(".gl{background:var(--glass);-webkit-backdrop-filter:blur(22px) saturate(1.8);backdrop-filter:blur(22px) saturate(1.8);box-shadow:0 2px 14px rgba(0,0,0,.12),inset 0 0 0 .5px rgba(255,255,255,").append(d ? ".08" : ".5").append(")}");
        c.append(".top{position:sticky;top:0;z-index:20;padding:8px 10px 6px;padding-top:max(8px,env(safe-area-inset-top))}");
        c.append(".bar,.sbar{max-width:780px;margin:0 auto;display:flex;align-items:center;gap:8px}.sbar{display:none}");
        c.append("body.s .bar{display:none}body.s .sbar{display:flex}");
        c.append(".pill{flex:0 1 auto;min-width:0;margin:0 auto;display:flex;align-items:center;gap:9px;padding:4px 18px 4px 4px;border-radius:26px;height:52px}");
        c.append(".hav{width:44px;height:44px;border-radius:50%;flex:none}.ht{min-width:0}.ht .t{font-weight:600;font-size:16px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}");
        c.append(".ht .s1{font-weight:600;font-size:15px;white-space:nowrap}.hero{text-align:center;padding:16px 20px;margin:6px auto 12px;max-width:420px;border-radius:24px;background:var(--in)}.hbig{width:84px;height:84px;border-radius:50%;display:block;margin:0 auto 10px}");
        c.append(".hn{font-weight:700;font-size:22px;line-height:1.2;overflow-wrap:anywhere;color:var(--tin)}.hs{font-size:14px;color:var(--mi);margin-top:3px}");
        c.append(".ht .s{font-size:12.5px;color:var(--sec);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}");
        c.append(".btns{display:flex;gap:8px;flex:none}.btn{width:44px;height:44px;border-radius:22px;border:0;display:flex;align-items:center;justify-content:center;color:var(--label);cursor:pointer;flex:none;padding:0}");
        c.append(".ghost{visibility:hidden}.bar .ghost{width:44px}");
        c.append(".field{flex:1;display:flex;align-items:center;gap:6px;height:44px;border-radius:22px;padding:0 14px;color:var(--sec)}");
        c.append(".field input{flex:1;border:0;background:none;outline:none;font:inherit;font-size:17px;color:var(--label);min-width:0}.field input::-webkit-search-cancel-button{opacity:.6}");
        c.append(".cancel{height:44px;border:0;border-radius:22px;padding:0 16px;font:inherit;font-size:17px;color:var(--label);cursor:pointer}");
        c.append(".chat{max-width:780px;margin:0 auto;padding:4px 8px 90px}");
        c.append(".day{position:sticky;top:72px;z-index:5;text-align:center;margin:10px 0 8px;pointer-events:none}");
        c.append(".day span,.svc span,.foot span{display:inline-block;padding:3px 10px;border-radius:13px;background:var(--svc);color:var(--svct);font-size:13.5px;font-weight:500;-webkit-backdrop-filter:blur(12px);backdrop-filter:blur(12px);max-width:86%}");
        c.append(".svc,.foot{text-align:center;margin:8px 0}.foot{margin-top:20px;opacity:.85}");
        c.append(".row{display:flex;align-items:flex-end;margin:0 0 2px}.row.out{justify-content:flex-end}.row.last{margin-bottom:8px}");
        c.append(".av{width:36px;height:36px;border-radius:50%;flex:none;margin:0 6px 0 2px;color:#fff;font-size:14.5px;font-weight:600;display:flex;align-items:center;justify-content:center;overflow:hidden}.av img{width:100%;height:100%}.av.e{visibility:hidden}");
        c.append(".b{position:relative;max-width:min(80%,480px);min-width:64px;padding:6px 11px 7px 12px;border-radius:18px;background:var(--in);color:var(--tin);overflow-wrap:anywhere}");
        c.append(".out .b{background:var(--out);color:var(--tout)}");
        c.append(".in.last .b{border-bottom-left-radius:5px}.out.last .b{border-bottom-right-radius:5px}");
        final String tail = "url(\"data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 17 21'%3E%3Cpath d='M17 0v21H4c-2.2 0-3.7-.6-4-1 3.8-1.2 6.7-4.3 7-9.5V0z'/%3E%3C/svg%3E\")";
        c.append(".last .b::before{content:'';position:absolute;bottom:0;width:17px;height:21px;background:inherit;-webkit-mask:").append(tail).append(" no-repeat;mask:").append(tail).append(" no-repeat}");
        c.append(".in.last .b::before{left:-6px}.out.last .b::before{right:-6px;transform:scaleX(-1)}");
        c.append(".nm{font-weight:600;font-size:14.5px;margin-bottom:1px}");
        c.append(".stk{display:block;width:160px;height:160px;object-fit:contain;margin:2px 0}.au{display:block;width:240px;max-width:100%;height:36px;margin-top:6px}.rnd{display:block;width:200px;height:200px;border-radius:50%;object-fit:cover;margin-top:6px}.dl{display:inline-block;margin-top:4px;font-weight:600}");
        c.append(".tx{white-space:pre-wrap}.b a,.lk{color:var(--li);text-decoration:none}.out .b a,.out .lk{color:var(--lo)}.b a:hover{text-decoration:underline}");
        c.append("code{font:14px ui-monospace,'SF Mono',Menlo,Consolas,monospace}.pre{display:block;font:13.5px/1.35 ui-monospace,'SF Mono',Menlo,Consolas,monospace;background:rgba(127,127,127,.14);padding:6px 9px;border-radius:9px;margin:3px 0;white-space:pre-wrap}");
        c.append(".q{display:block;border-left:3px solid var(--ri);background:rgba(127,127,127,.1);padding:3px 9px;margin:3px 0;border-radius:5px}.out .q{border-color:var(--ro)}");
        c.append(".sp{background:currentColor;border-radius:4px;cursor:pointer;transition:background .25s}.sp.on{background:none}");
        c.append(".m{float:right;position:relative;top:7px;margin:0 -3px 0 10px;font-size:11.5px;line-height:15px;color:var(--mi);white-space:nowrap;user-select:none}.out .m{color:var(--mo)}.m .ck{color:var(--ck);margin-left:2px;letter-spacing:-4px}");
        c.append(".m.ov{position:absolute;right:8px;bottom:7px;top:auto;float:none;margin:0;background:rgba(0,0,0,.45);color:#fff;border-radius:10px;padding:1px 7px}.m.ov .ck{color:#fff}");
        c.append(".fw{font-size:14.5px;color:var(--li);margin-bottom:2px}.out .fw{color:var(--lo)}.fw b{font-weight:600}");
        c.append(".rp{display:block;border-left:3px solid var(--ri);border-radius:6px;padding:3px 8px;margin:2px 0 5px;background:").append(rgba(look.replyIn, .12f)).append(";color:inherit;text-decoration:none!important;font-size:14.5px;line-height:1.25}");
        c.append(".out .rp{border-color:var(--ro);background:").append(rgba(look.replyOut, .14f)).append("}.rp b{display:block;color:var(--ri);font-weight:600}.out .rp b{color:var(--ro)}");
        c.append(".rp span{display:block;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;opacity:.85}");
        c.append(".b.ph{padding:3px}.b.ph .nm,.b.ph .fw,.b.ph .rp{margin-left:8px;margin-right:8px}.b.ph .cap{padding:4px 8px 3px}");
        c.append(".grid{display:grid;gap:2px;border-radius:15px;overflow:hidden}.grid img{width:100%;height:100%;object-fit:cover;display:block;cursor:zoom-in}.grid.n1 img{max-height:520px;object-fit:contain;background:rgba(0,0,0,.05)}");
        c.append(".grid.n2{grid-template-columns:1fr 1fr}.grid.n2 img,.grid.n3 img,.grid.nm img{aspect-ratio:1}.grid.n3{grid-template-columns:1fr 1fr 1fr}.grid.nm{grid-template-columns:1fr 1fr}");
        c.append(".att{display:flex;align-items:center;gap:10px;margin:2px 0}.att i{width:42px;height:42px;border-radius:50%;background:var(--acc);display:flex;align-items:center;justify-content:center;flex:none}");
        c.append(".out .att i{background:var(--lo)}.att b{font-weight:500}.att a{display:block;font-size:13.5px}");
        c.append(".poll{margin:6px 0 0;padding:0;list-style:none}.poll li{padding:5px 0;border-top:.5px solid var(--sep)}.poll li::before{content:'';display:inline-block;width:14px;height:14px;border-radius:50%;border:1.5px solid currentColor;opacity:.5;margin-right:8px;vertical-align:-2px}");
        c.append(".lp{border-left:3px solid var(--ri);border-radius:6px;padding:4px 8px;margin:5px 0 2px;background:").append(rgba(look.replyIn, .1f)).append(";font-size:14.5px}");
        c.append(".out .lp{border-color:var(--ro);background:").append(rgba(look.replyOut, .12f)).append("}.lp .ls{color:var(--ri);font-weight:600}.out .lp .ls{color:var(--ro)}.lp .lt{font-weight:600}");
        c.append(".mid{font-size:11px;opacity:.55;margin-left:6px}");
        c.append("mark{background:rgba(255,214,10,.55);color:inherit;border-radius:3px}mark.cur{background:#FF9F0A;color:#000}");
        c.append(".flash .b{animation:fl 1.4s}@keyframes fl{0%,40%{filter:brightness(.8)}100%{filter:none}}");
        c.append(".nav{position:fixed;left:50%;transform:translateX(-50%);bottom:max(14px,env(safe-area-inset-bottom));display:none;align-items:center;gap:4px;height:48px;border-radius:24px;padding:0 6px 0 18px;z-index:30;color:var(--label);font-size:15px}");
        c.append("body.s .nav{display:flex}.nav span{min-width:110px}.nav button{width:40px;height:40px;border:0;border-radius:20px;background:none;color:var(--acc);cursor:pointer;display:flex;align-items:center;justify-content:center}");
        c.append(".lbx{position:fixed;inset:0;background:rgba(0,0,0,.9);display:none;align-items:center;justify-content:center;z-index:50;cursor:zoom-out}.lbx img{max-width:96vw;max-height:94vh}.lbx.on{display:flex}");
        // statistics sheet (iOS grouped style)
        c.append(".st{position:fixed;inset:0;z-index:40;display:none;background:rgba(0,0,0,.4)}.st.on{display:block}");
        c.append(".sh{position:absolute;left:0;right:0;bottom:0;top:max(24px,env(safe-area-inset-top));max-width:780px;margin:0 auto;background:var(--sheet);border-radius:38px 38px 0 0;overflow:auto;padding:0 0 40px;color:var(--label);animation:up .35s cubic-bezier(.2,.9,.3,1)}");
        c.append("@keyframes up{from{transform:translateY(100%)}to{transform:none}}");
        c.append(".shh{position:sticky;top:0;display:flex;align-items:center;justify-content:center;height:64px;background:var(--sheet);z-index:2;font-weight:600;font-size:17px}");
        c.append(".x{position:absolute;left:16px;top:10px;width:44px;height:44px;border-radius:22px;border:0;background:rgba(120,120,128,.18);color:var(--label);cursor:pointer;display:flex;align-items:center;justify-content:center}");
        c.append(".hd{font-size:13px;text-transform:uppercase;color:var(--sec);margin:22px 32px 7px}");
        c.append(".cd{background:var(--card);border-radius:26px;margin:0 16px;padding:4px 0;overflow:hidden}.cd.p{padding:16px}");
        c.append(".rw{display:flex;justify-content:space-between;align-items:center;min-height:48px;padding:0 20px;position:relative}.rw+.rw::before{content:'';position:absolute;top:0;left:20px;right:0;border-top:.5px solid var(--sep)}");
        c.append(".rw .v{color:var(--sec)}.big{display:flex;gap:10px;margin:0 16px}.big>div{flex:1;background:var(--card);border-radius:22px;padding:14px 16px}.big b{display:block;font-size:26px;font-weight:700}.big span{font-size:13px;color:var(--sec)}");
        c.append(".bars{display:flex;align-items:flex-end;gap:3px;height:120px}.bars div{flex:1;background:var(--acc);border-radius:4px 4px 2px 2px;min-height:2px;position:relative}");
        c.append(".bl{display:flex;gap:3px;margin-top:6px;font-size:10.5px;color:var(--sec)}.bl span{flex:1;text-align:center}");
        c.append(".chips{display:flex;flex-wrap:wrap;gap:8px}.chips span{background:rgba(120,120,128,.14);border-radius:16px;padding:6px 12px;font-size:15px}.chips small{color:var(--sec);margin-left:5px}");
        c.append("@media (max-width:520px){.b{max-width:86%}.big{flex-wrap:wrap}.big>div{min-width:40%}}");
        w.write(c.toString());
    }

    private String senderAvatar(long peerId, String name) {
        String cached = senderAvatars.get(peerId);
        if (cached != null) return cached;
        String img = null;
        if (o.media == IosgramExport.MEDIA_INLINE && senderAvatars.size() < 300) {
            try {
                final Object peer = peerId > 0 ? MessagesController.getInstance(ex.account).getUser(peerId) : MessagesController.getInstance(ex.account).getChat(-peerId);
                File f = null;
                if (peer instanceof TLGen_User && ((TLGen_User) peer).photo != null && ((TLGen_User) peer).photo.photo_small != null) {
                    f = FileLoader.getInstance(ex.account).getPathToAttach(((TLGen_User) peer).photo.photo_small, true);
                } else if (peer instanceof TLGen_Chat && ((TLGen_Chat) peer).photo != null && ((TLGen_Chat) peer).photo.photo_small != null) {
                    f = FileLoader.getInstance(ex.account).getPathToAttach(((TLGen_Chat) peer).photo.photo_small, true);
                }
                final byte[] jpg = f != null && f.exists() ? IosgramExport.jpeg(f, 72, 80) : null;
                if (jpg != null) img = "<img alt=\"\" src=\"data:image/jpeg;base64," + IosgramExport.base64(jpg) + "\">";
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        if (img == null) {
            final StringBuilder sb = new StringBuilder();
            final String[] parts = (name == null ? "" : name).trim().split("\\s+");
            for (int k = 0; k < Math.min(2, parts.length); k++) {
                if (!parts[k].isEmpty()) sb.appendCodePoint(parts[k].codePointAt(0));
            }
            img = esc(sb.toString().toUpperCase(locale));
        }
        final int ci = colorIndex(peerId);
        cached = "style=\"background:linear-gradient(" + hex(look.avatar1[ci]) + "," + hex(look.avatar2[ci]) + ")\">" + img;
        senderAvatars.put(peerId, cached);
        return cached;
    }

    private void writeBubble(Writer w, int from, int to, boolean first, boolean last) throws Exception {
        final IosgramExport.Entry e = ex.entries.get(from);
        final StringBuilder b = new StringBuilder(512);
        b.append("<div class=\"row ").append(e.out ? "out" : "in").append(last ? " last" : "").append("\" id=\"m").append(e.id).append("\">");
        final boolean names = showNames() && !e.out;
        if (names) {
            if (last) {
                b.append("<div class=\"av\" ").append(senderAvatar(e.senderId, e.sender)).append("</div>");
            } else {
                b.append("<div class=\"av e\"></div>");
            }
        }
        // photos of this bubble (album or single)
        final ArrayList<String> photos = new ArrayList<>();
        if (o.media == IosgramExport.MEDIA_INLINE) {
            for (int k = from; k < to; k++) {
                final IosgramExport.Entry p = ex.entries.get(k);
                if (p.kind == IosgramExport.KIND_PHOTO && p.photoFile != null) {
                    final String zipRel = zipMediaPaths != null ? zipMediaPaths.get(p.id) : null;
                    if (zipRel != null) {
                        photos.add(esc(zipRel));
                    } else {
                        final byte[] jpg = IosgramExport.jpeg(p.photoFile, 1080, 80);
                        if (jpg != null) photos.add("data:image/jpeg;base64," + IosgramExport.base64(jpg));
                    }
                }
            }
        }
        // caption: the first entry of the album that has text
        IosgramExport.Entry cap = e;
        for (int k = from; k < to; k++) {
            if (!TextUtils.isEmpty(ex.entries.get(k).text)) {
                cap = ex.entries.get(k);
                break;
            }
        }
        final boolean hasPhotos = !photos.isEmpty();
        final String textHtml = textHtml(cap.text, cap.entities);
        b.append("<div class=\"b").append(hasPhotos ? " ph" : "").append("\">");
        if (names && first) {
            b.append("<div class=\"nm\" style=\"color:").append(hex(look.names[colorIndex(e.senderId)])).append("\">").append(esc(clean(e.sender))).append("</div>");
        }
        if (e.forwardName != null) {
            b.append("<div class=\"fw\">").append(esc(t("Переслано от ", "Forwarded from "))).append("<b>").append(esc(clean(e.forwardName))).append("</b></div>");
        }
        if (e.replyId != 0) {
            // #83 X15: in groups each quoted author keeps their own name colour (line, tint and name), like in the app
            String rpStyle = "", rpNameStyle = "";
            if (names && e.replySenderId != 0) {
                final int rc = look.names[colorIndex(e.replySenderId)];
                rpStyle = " style=\"border-left-color:" + hex(rc) + ";background:" + rgba(rc, .12f) + "\"";
                rpNameStyle = " style=\"color:" + hex(rc) + "\"";
            }
            b.append("<a class=\"rp\"").append(rpStyle).append(" href=\"#m").append(e.replyId).append("\" onclick=\"return jump(").append(e.replyId).append(")\"><b").append(rpNameStyle).append(">").append(esc(clean(e.replyName)))
                .append("</b><span>").append(esc(clean(e.replyText))).append("</span></a>");
        }
        if (hasPhotos) {
            final int n = photos.size();
            b.append("<div class=\"grid ").append(n == 1 ? "n1" : n == 2 ? "n2" : n == 3 ? "n3" : "nm").append("\">");
            for (String p : photos) {
                b.append("<img alt=\"\" loading=\"lazy\" onclick=\"lb(this)\" src=\"").append(p).append("\">");
            }
            b.append("</div>");
        } else {
            for (int k = from; k < to; k++) {
                final IosgramExport.Entry m = ex.entries.get(k);
                if (m.kind == IosgramExport.KIND_NONE || o.media == IosgramExport.MEDIA_NONE) continue;
                // #83 X15 + 32c IMP-04: embedded sticker / voice / file (relative media/ path in ZIP or data: URI in single HTML)
                if (m.docFile != null && o.media == IosgramExport.MEDIA_INLINE) {
                    final String safeMime = esc(m.docMime == null ? "application/octet-stream" : m.docMime);
                    final String zipRel = zipMediaPaths != null ? zipMediaPaths.get(m.id) : null;
                    if (m.kind == IosgramExport.KIND_STICKER) {
                        final String src = zipRel != null ? esc(zipRel) : (IosgramExport.fileBase64(m.docFile, 2L << 20) != null ? "data:" + safeMime + ";base64," + IosgramExport.fileBase64(m.docFile, 2L << 20) : null);
                        if (src != null) {
                            b.append("<img class=\"stk\" alt=\"").append(esc(clean(m.mediaLabel))).append("\" loading=\"lazy\" src=\"").append(src).append("\">");
                            continue;
                        }
                    } else if (m.kind == IosgramExport.KIND_VOICE || m.kind == IosgramExport.KIND_ROUND) {
                        final String d64 = zipRel != null ? null : IosgramExport.fileBase64(m.docFile, IosgramExport.MAX_VOICE);
                        final String src = zipRel != null ? esc(zipRel) : (d64 != null ? "data:" + safeMime + ";base64," + d64 : null);
                        if (src != null) {
                            b.append("<div class=\"att\"><i>").append(icon(m.kind)).append("</i><div><b class=\"tx\">").append(esc(clean(m.mediaLabel))).append("</b>");
                            b.append(m.kind == IosgramExport.KIND_ROUND ? "<video class=\"rnd\" controls preload=\"none\" src=\"" : "<audio class=\"au\" controls preload=\"none\" src=\"")
                                .append(src).append(m.kind == IosgramExport.KIND_ROUND ? "\"></video>" : "\"></audio>");
                            b.append("</div></div>");
                            continue;
                        }
                    } else {
                        final String d64 = zipRel != null ? null : IosgramExport.fileBase64(m.docFile, IosgramExport.MAX_FILE);
                        final String src = zipRel != null ? esc(zipRel) : (d64 != null ? "data:" + safeMime + ";base64," + d64 : null);
                        if (src != null) {
                            b.append("<div class=\"att\"><i>").append(icon(m.kind)).append("</i><div><b class=\"tx\">").append(esc(clean(m.mediaLabel))).append("</b>");
                            if (m.kind == IosgramExport.KIND_MUSIC) {
                                b.append("<audio class=\"au\" controls preload=\"none\" src=\"").append(src).append("\"></audio>");
                            }
                            b.append("<a class=\"dl\" download=\"").append(esc(m.docName == null ? "file" : m.docName)).append("\" href=\"").append(src).append("\">")
                                .append(esc(t("Сохранить файл", "Save file"))).append("</a>");
                            b.append("</div></div>");
                            continue;
                        }
                    }
                }
                b.append("<div class=\"att\"><i>").append(icon(m.kind)).append("</i><div><b class=\"tx\">").append(esc(clean(m.mediaLabel))).append("</b>");
                if (m.mediaUrl != null && o.links) b.append("<a href=\"").append(esc(m.mediaUrl)).append("\" target=\"_blank\" rel=\"noopener\">").append(esc(t("Открыть на карте", "Open map"))).append("</a>");
                b.append("</div></div>");
                if (m.pollOptions != null && !m.pollOptions.isEmpty()) {
                    b.append("<ul class=\"poll\">");
                    for (String opt : m.pollOptions) b.append("<li class=\"tx\">").append(esc(clean(opt))).append("</li>");
                    b.append("</ul>");
                }
            }
        }
        final String meta = meta(e, cap, hasPhotos && textHtml.isEmpty());
        if (!textHtml.isEmpty()) {
            b.append(hasPhotos ? "<div class=\"cap\">" : "");
            b.append("<div class=\"tx\">").append(textHtml).append(meta).append("</div>");
            b.append(hasPhotos ? "</div>" : "");
        } else if (hasPhotos) {
            b.append(meta);
        } else {
            b.append("<div>").append(meta).append("<div style=\"clear:both\"></div></div>");
        }
        if (cap.linkUrl != null && o.links && (cap.linkTitle != null || cap.linkDescription != null || cap.linkSite != null)) {
            b.append("<div class=\"lp\">");
            if (!TextUtils.isEmpty(cap.linkSite)) b.append("<div class=\"ls\">").append(esc(clean(cap.linkSite))).append("</div>");
            if (!TextUtils.isEmpty(cap.linkTitle)) b.append("<div class=\"lt tx\">").append(esc(clean(cap.linkTitle))).append("</div>");
            if (!TextUtils.isEmpty(cap.linkDescription)) {
                String dsc = cap.linkDescription;
                if (dsc.length() > 300) dsc = dsc.substring(0, 300) + "…";
                b.append("<div class=\"tx\">").append(esc(clean(dsc))).append("</div>");
            }
            b.append("</div>");
        }
        b.append("</div></div>");
        w.write(b.toString());
    }

    private String meta(IosgramExport.Entry e, IosgramExport.Entry cap, boolean overlay) {
        if (!o.time && !o.ids && !e.out && !cap.edited) return "";
        final StringBuilder m = new StringBuilder();
        m.append("<span class=\"m").append(overlay ? " ov" : "").append("\">");
        if (cap.edited) m.append(esc(t("изм. ", "edited ")));
        if (o.time) m.append(esc(time(e.date)));
        if (o.ids) m.append("<span class=\"mid\">#").append(e.id).append("</span>");
        if (e.out) m.append("<span class=\"ck\">✓✓</span>");
        m.append("</span>");
        return m.toString();
    }

    private void writeStats(Writer w, IosgramDialogStats.Result r) throws Exception {
        final StringBuilder b = new StringBuilder(6000);
        b.append("<div class=\"st\" id=\"st\" onclick=\"if(event.target===this)stats(0)\"><div class=\"sh\"><div class=\"shh\"><button class=\"x\" onclick=\"stats(0)\" aria-label=\"close\"><svg viewBox='0 0 24 24' width='18' height='18' fill='none' stroke='currentColor' stroke-width='2.6' stroke-linecap='round'><path d='M6 6l12 12M18 6L6 18'/></svg></button>")
            .append(esc(t("Статистика", "Statistics"))).append("</div>");
        final String other = ex.title;
        b.append("<div class=\"big\"><div><b>").append(r.total).append("</b><span>").append(esc(t("всего сообщений", "messages in total"))).append("</span></div>");
        b.append("<div><b>").append(r.mine).append("</b><span>").append(esc(t("ваших", "yours"))).append("</span></div>");
        b.append("<div><b>").append(r.theirs).append("</b><span>").append(esc(other)).append("</span></div></div>");
        b.append("<div class=\"hd\">").append(esc(t("Обзор", "Overview"))).append("</div><div class=\"cd\">");
        row(b, t("Активных дней", "Active days"), String.valueOf(r.activeDays));
        row(b, t("Самая длинная серия", "Longest streak"), r.longestStreak + " " + t("дн.", "d"));
        if (r.bestDay >= 0) row(b, t("Самый активный день", "Busiest day"), dayShort.format(new Date(r.bestDay * 86400000L)) + " (" + r.bestDayCount + ")");
        row(b, t("Слов: вы / собеседник", "Words: you / them"), r.wordsMine + " / " + r.wordsTheirs);
        row(b, t("Начинали разговор: вы / собеседник", "Started: you / them"), r.startsMine + " / " + r.startsTheirs);
        if (r.replyMedianMine >= 0 || r.replyMedianTheirs >= 0) {
            row(b, t("Ответ (медиана): вы / собеседник", "Reply (median): you / them"), dur(r.replyMedianMine) + " / " + dur(r.replyMedianTheirs));
        }
        b.append("</div>");
        b.append("<div class=\"hd\">").append(esc(t("По часам", "By hour"))).append("</div><div class=\"cd p\">");
        bars(b, r.byHour, new String[]{"0", "", "", "", "", "", "6", "", "", "", "", "", "12", "", "", "", "", "", "18", "", "", "", "", "23"});
        b.append("</div>");
        b.append("<div class=\"hd\">").append(esc(t("По дням недели", "By weekday"))).append("</div><div class=\"cd p\">");
        bars(b, r.byWeekday, IosgramConfig.isRussian() ? new String[]{"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"} : new String[]{"Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"});
        b.append("</div>");
        b.append("<div class=\"hd\">").append(esc(t("Медиа", "Media"))).append("</div><div class=\"cd\">");
        row(b, t("Фото", "Photos"), String.valueOf(r.photos));
        row(b, t("Видео", "Videos"), String.valueOf(r.videos));
        row(b, t("Голосовые", "Voice messages"), r.voices + (r.voiceSeconds > 0 ? " (" + dur(r.voiceSeconds) + ")" : ""));
        row(b, t("Кружки", "Video messages"), String.valueOf(r.rounds));
        row(b, t("Стикеры", "Stickers"), String.valueOf(r.stickers));
        row(b, "GIF", String.valueOf(r.gifs));
        row(b, t("Файлы", "Files"), String.valueOf(r.files));
        row(b, t("Музыка", "Music"), String.valueOf(r.music));
        row(b, t("Ссылки", "Links"), String.valueOf(r.links));
        b.append("</div>");
        chips(b, t("Частые слова", "Top words"), r.topWords, 30);
        chips(b, t("Частые фразы", "Top phrases"), r.topPhrases, 15);
        if (o.emoji) chips(b, t("Эмодзи", "Emoji"), r.topEmoji, 20);
        b.append("</div></div>");
        w.write(b.toString());
    }

    private static String dur(int sec) {
        if (sec < 0) return "—";
        if (sec < 60) return sec + " " + t("с", "s");
        if (sec < 3600) return sec / 60 + " " + t("мин", "min");
        if (sec < 86400) return sec / 3600 + " " + t("ч", "h") + (sec % 3600 >= 60 ? " " + sec % 3600 / 60 + " " + t("мин", "min") : "");
        return sec / 86400 + " " + t("дн.", "d");
    }

    private static void row(StringBuilder b, String k, String v) {
        b.append("<div class=\"rw\"><span>").append(esc(k)).append("</span><span class=\"v\">").append(esc(v)).append("</span></div>");
    }

    private static void bars(StringBuilder b, int[] v, String[] labels) {
        int max = 1;
        for (int x : v) max = Math.max(max, x);
        b.append("<div class=\"bars\">");
        for (int x : v) b.append("<div title=\"").append(x).append("\" style=\"height:").append(Math.max(2, Math.round(100f * x / max))).append("%\"></div>");
        b.append("</div><div class=\"bl\">");
        for (String l : labels) b.append("<span>").append(esc(l)).append("</span>");
        b.append("</div>");
    }

    private static void chips(StringBuilder b, String title, ArrayList<Map.Entry<String, Integer>> list, int max) {
        if (list == null || list.isEmpty()) return;
        b.append("<div class=\"hd\">").append(esc(title)).append("</div><div class=\"cd p\"><div class=\"chips\">");
        for (int i = 0; i < Math.min(max, list.size()); i++) {
            b.append("<span>").append(esc(list.get(i).getKey())).append("<small>").append(list.get(i).getValue()).append("</small></span>");
        }
        b.append("</div></div>");
    }

    private void writeJs(Writer w) throws Exception {
        final String none = t("Нет результатов", "No results");
        final String of = t(" из ", " of ");
        w.write("var hits=[],cur=-1,tm=0,qi=document.getElementById('q');"
            + "function $(i){return document.getElementById(i)}"
            + "function openSearch(){document.body.classList.add('s');qi.focus();upd()}"
            + "function closeSearch(){document.body.classList.remove('s');qi.value='';run('')}"
            + "function clear(){document.querySelectorAll('mark').forEach(function(m){var p=m.parentNode;p.replaceChild(document.createTextNode(m.textContent),m);p.normalize()})}"
            + "function run(v){clear();hits=[];cur=-1;var q=v.trim().toLowerCase();if(q){document.querySelectorAll('.tx,.nm,.rp span,.fw b').forEach(function(el){"
            + "var tw=document.createTreeWalker(el,NodeFilter.SHOW_TEXT,null),n,l=[];while(n=tw.nextNode()){if(!n.parentNode.closest('.m'))l.push(n)}"
            + "l.forEach(function(n){var s=n.nodeValue,lo=s.toLowerCase(),i=lo.indexOf(q);if(i<0)return;var f=document.createDocumentFragment(),p=0;"
            + "while(i>=0){f.appendChild(document.createTextNode(s.slice(p,i)));var m=document.createElement('mark');m.textContent=s.substr(i,q.length);f.appendChild(m);hits.push(m);p=i+q.length;i=lo.indexOf(q,p)}"
            + "f.appendChild(document.createTextNode(s.slice(p)));n.parentNode.replaceChild(f,n)})})}"
            + "if(hits.length)go(hits.length-1);else upd()}"
            + "function go(i){if(!hits.length)return;if(cur>=0&&hits[cur])hits[cur].classList.remove('cur');cur=(i+hits.length)%hits.length;var m=hits[cur];m.classList.add('cur');"
            + "var sp=m.closest('.sp');if(sp)sp.classList.add('on');m.scrollIntoView({block:'center',behavior:'smooth'});upd()}"
            + "function upd(){$('cnt').textContent=qi.value.trim()?(hits.length?(cur+1)+'" + of.replace("'", "\\'") + "'+hits.length:'" + none.replace("'", "\\'") + "'):''}"
            + "qi.addEventListener('input',function(){clearTimeout(tm);tm=setTimeout(function(){run(qi.value)},180)});"
            + "qi.addEventListener('keydown',function(e){if(e.key==='Enter'){go(cur+(e.shiftKey?1:-1));e.preventDefault()}else if(e.key==='Escape')closeSearch()});"
            + "document.addEventListener('keydown',function(e){if((e.ctrlKey||e.metaKey)&&e.key==='f'){e.preventDefault();openSearch()}});"
            + "function jump(id){var el=$('m'+id);if(!el)return true;el.scrollIntoView({block:'center',behavior:'smooth'});el.classList.remove('flash');void el.offsetWidth;el.classList.add('flash');return false}"
            + "function stats(on){var s=$('st');if(s)s.classList.toggle('on',!!on)}"
            + "var bx=document.createElement('div');bx.className='lbx';bx.onclick=function(){bx.classList.remove('on')};bx.appendChild(document.createElement('img'));document.body.appendChild(bx);"
            + "function lb(img){bx.firstChild.src=img.src;bx.classList.add('on')}"
            + "window.addEventListener('load',function(){if(!location.hash)window.scrollTo(0,document.body.scrollHeight)});");
    }

    // ---- TXT ------------------------------------------------------------------------------------------------------

    public void writeTxt(File file, int from, int to, int part, int parts, IosgramExport.Progress progress) throws Exception {
        try (Writer w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8), 1 << 16)) {
            w.write(clean(ex.title) + "\n");
            w.write(subtitle(from, to, part, parts) + "\n");
            w.write(t("Экспортировано из ", "Exported from ") + IosgramConfig.APP_NAME + ", " + fullFormat.format(new Date()) + "\n");
            w.write("════════════════════════════════════════\n");
            int lastDay = -1;
            for (int i = from; i < to; i++) {
                if (ex.isCancelled()) return;
                final IosgramExport.Entry e = ex.entries.get(i);
                final int day = dayKey(e.date);
                if (day != lastDay) {
                    lastDay = day;
                    w.write("\n——— " + dayFormat.format(new Date(e.date * 1000L)) + " ———\n\n");
                }
                final StringBuilder b = new StringBuilder();
                if (o.time) b.append('[').append(time(e.date)).append("] ");
                if (o.ids) b.append('#').append(e.id).append(' ');
                if (e.service) {
                    b.append("— ").append(clean(e.serviceText)).append('\n');
                    w.write(b.toString());
                    continue;
                }
                b.append(clean(e.out ? t("Вы", "You") : e.sender)).append(':');
                if (e.edited) b.append(' ').append(t("(изм.)", "(edited)"));
                final String indent = "    ";
                boolean firstLine = true;
                if (e.forwardName != null) {
                    b.append('\n').append(indent).append(t("↪ переслано от ", "↪ forwarded from ")).append(clean(e.forwardName));
                    firstLine = false;
                }
                if (e.replyId != 0) {
                    b.append('\n').append(indent).append(t("↩ в ответ ", "↩ reply to ")).append(clean(e.replyName)).append(": «").append(clean(e.replyText)).append('»');
                    firstLine = false;
                }
                if (e.kind != IosgramExport.KIND_NONE && o.media != IosgramExport.MEDIA_NONE) {
                    b.append('\n').append(indent).append('[').append(clean(e.mediaLabel)).append(']');
                    if (e.mediaUrl != null && o.links) b.append(' ').append(e.mediaUrl);
                    if (e.pollOptions != null) for (String opt : e.pollOptions) b.append('\n').append(indent).append("  ○ ").append(clean(opt));
                    firstLine = false;
                }
                if (!TextUtils.isEmpty(e.text)) {
                    final String text = o.links ? withLinks(e.text, e.entities) : e.text;
                    final String[] lines = clean(text).split("\n", -1);
                    if (firstLine && lines.length == 1) {
                        b.append(' ').append(lines[0]);
                    } else {
                        for (String l : lines) b.append('\n').append(indent).append(l);
                    }
                }
                if (o.links && e.linkUrl != null && !TextUtils.isEmpty(e.linkTitle)) {
                    b.append('\n').append(indent).append("🔗 ").append(clean(e.linkTitle));
                }
                b.append('\n');
                w.write(b.toString());
                if ((i - from) % 500 == 0) {
                    final int d = i, total = ex.entries.size();
                    AndroidUtilities.runOnUIThread(() -> progress.onProgress(d, total, IosgramExport.STAGE_WRITE));
                }
            }
        }
    }

    // ---- Markdown (#71 L10) -------------------------------------------------------------------------------------

    /**
     * Markdown: the participants are listed and every author is bold, the Telegram formatting is kept — bold, italic,
     * underline, strikethrough, spoiler, code, code blocks, quotes and hidden links.
     */
    public void writeMd(File file, int from, int to, int part, int parts, IosgramExport.Progress progress) throws Exception {
        try (Writer w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8), 1 << 16)) {
            w.write("# " + mdEscape(clean(ex.title)) + "\n\n");
            w.write("_" + mdEscape(subtitle(from, to, part, parts)) + "_  \n");
            w.write("_" + mdEscape(t("Экспортировано из ", "Exported from ") + IosgramConfig.APP_NAME + ", " + fullFormat.format(new Date())) + "_\n\n");
            // participants: everybody who wrote in this part, in order of appearance
            final java.util.LinkedHashMap<String, Integer> people = new java.util.LinkedHashMap<>();
            for (int i = from; i < to; i++) {
                final IosgramExport.Entry e = ex.entries.get(i);
                if (e.service) continue;
                final String name = clean(e.out ? t("Вы", "You") : e.sender);
                if (TextUtils.isEmpty(name)) continue;
                final Integer n = people.get(name);
                people.put(name, n == null ? 1 : n + 1);
            }
            if (!people.isEmpty()) {
                w.write("**" + t("Участники", "Participants") + ":**\n\n");
                for (java.util.Map.Entry<String, Integer> pe : people.entrySet()) {
                    w.write("- **" + mdEscape(pe.getKey()) + "** — " + pe.getValue() + " " + t("сообщ.", pe.getValue() == 1 ? "message" : "messages") + "\n");
                }
                w.write("\n");
            }
            w.write("---\n");
            int lastDay = -1;
            for (int i = from; i < to; i++) {
                if (ex.isCancelled()) return;
                final IosgramExport.Entry e = ex.entries.get(i);
                final int day = dayKey(e.date);
                if (day != lastDay) {
                    lastDay = day;
                    w.write("\n## " + mdEscape(dayFormat.format(new Date(e.date * 1000L))) + "\n");
                }
                final StringBuilder b = new StringBuilder("\n");
                final StringBuilder meta = new StringBuilder();
                if (o.time) meta.append(time(e.date));
                if (o.ids) meta.append(meta.length() > 0 ? ", " : "").append('#').append(e.id);
                if (e.service) {
                    b.append("_— ").append(mdEscape(clean(e.serviceText)));
                    if (meta.length() > 0) b.append(", ").append(meta);
                    b.append("_\n");
                    w.write(b.toString());
                    continue;
                }
                b.append("**").append(mdEscape(clean(e.out ? t("Вы", "You") : e.sender))).append("**");
                if (meta.length() > 0) b.append(", ").append(meta);
                if (e.edited) b.append(", _").append(t("изм.", "edited")).append('_');
                b.append("  \n");
                if (e.forwardName != null) {
                    b.append("> ↪ ").append(t("переслано от ", "forwarded from ")).append("**").append(mdEscape(clean(e.forwardName))).append("**\n\n");
                }
                if (e.replyId != 0) {
                    b.append("> ↩ **").append(mdEscape(clean(e.replyName))).append("**: ").append(mdEscape(oneLine(clean(e.replyText)))).append("\n\n");
                }
                if (e.kind != IosgramExport.KIND_NONE && o.media != IosgramExport.MEDIA_NONE) {
                    final String label = "[" + mdEscape(clean(e.mediaLabel)).replace("[", "(").replace("]", ")") + "]";
                    if (e.mediaUrl != null && o.links) {
                        b.append('[').append(label.substring(1, label.length() - 1)).append("](").append(mdUrl(e.mediaUrl)).append(')');
                    } else {
                        b.append('`').append(clean(e.mediaLabel).replace("`", "'")).append('`');
                    }
                    b.append("  \n");
                    if (e.pollOptions != null) for (String opt : e.pollOptions) b.append("- ○ ").append(mdEscape(clean(opt))).append('\n');
                }
                if (!TextUtils.isEmpty(e.text)) {
                    b.append(mdFormatted(e.text, e.entities)).append('\n');
                }
                if (o.links && e.linkUrl != null && !TextUtils.isEmpty(e.linkTitle)) {
                    b.append("\n> 🔗 [").append(mdEscape(oneLine(clean(e.linkTitle)))).append("](").append(mdUrl(e.linkUrl)).append(")\n");
                }
                w.write(b.toString());
                if ((i - from) % 500 == 0) {
                    final int d = i, total = ex.entries.size();
                    AndroidUtilities.runOnUIThread(() -> progress.onProgress(d, total, IosgramExport.STAGE_WRITE));
                }
            }
            w.write("\n");
        }
    }

    private static String oneLine(String s) {
        return s == null ? "" : s.replace('\n', ' ').replace('\r', ' ');
    }

    private static String mdUrl(String url) {
        return url == null ? "" : url.replace(" ", "%20").replace(")", "%29").replace("(", "%28");
    }

    /** Escapes the characters Markdown would read as formatting. */
    static String mdEscape(String s) {
        if (s == null) return "";
        final StringBuilder b = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            switch (c) {
                case '\\': case '`': case '*': case '_': case '~': case '[': case ']': case '|': case '<': case '>': case '#':
                    b.append('\\').append(c);
                    break;
                case '\r':
                    break;
                default:
                    b.append(c);
            }
        }
        return b.toString();
    }

    private static final class MdMark {
        final int pos, start, end;
        final boolean close;
        final String text;
        final int kind; // 0 inline, 1 code (no escaping inside), 2 pre, 3 quote

        MdMark(int pos, int start, int end, boolean close, String text, int kind) {
            this.pos = pos;
            this.start = start;
            this.end = end;
            this.close = close;
            this.text = text;
            this.kind = kind;
        }
    }

    /** The message text with its entities as Markdown (offsets are UTF-16, as in Java strings). */
    private String mdFormatted(String text, ArrayList<TLRPC.MessageEntity> entities) {
        final ArrayList<MdMark> marks = new ArrayList<>();
        if (entities != null) {
            for (TLRPC.MessageEntity en : entities) {
                int start = Math.max(0, en.offset), end = Math.min(text.length(), en.offset + en.length);
                final boolean block = en instanceof TLRPC.TL_messageEntityPre || en instanceof TLRPC.TL_messageEntityBlockquote;
                if (!block) {
                    // Markdown does not take «** bold**»: the markers go around the non-blank part
                    while (start < end && Character.isWhitespace(text.charAt(start))) start++;
                    while (end > start && Character.isWhitespace(text.charAt(end - 1))) end--;
                }
                if (end <= start) continue;
                String open = null, close = null;
                int kind = 0;
                if (en instanceof TLRPC.TL_messageEntityBold) { open = "**"; close = "**"; }
                else if (en instanceof TLRPC.TL_messageEntityItalic) { open = "*"; close = "*"; }
                else if (en instanceof TLRPC.TL_messageEntityUnderline) { open = "<u>"; close = "</u>"; }
                else if (en instanceof TLRPC.TL_messageEntityStrike) { open = "~~"; close = "~~"; }
                else if (en instanceof TLRPC.TL_messageEntitySpoiler) { open = "||"; close = "||"; }
                else if (en instanceof TLRPC.TL_messageEntityCode) { open = "`"; close = "`"; kind = 1; }
                else if (en instanceof TLRPC.TL_messageEntityPre) {
                    final String lang = en.language == null ? "" : en.language.replaceAll("[^A-Za-z0-9_+#.-]", "");
                    open = "\n```" + lang + "\n"; close = "\n```\n"; kind = 2;
                } else if (en instanceof TLRPC.TL_messageEntityBlockquote) { open = "\n> "; close = "\n\n"; kind = 3; }
                else if (en instanceof TLRPC.TL_messageEntityTextUrl && en.url != null && o.links) { open = "["; close = "](" + mdUrl(en.url) + ")"; }
                if (open == null) continue;
                marks.add(new MdMark(start, start, end, false, open, kind));
                marks.add(new MdMark(end, start, end, true, close, kind));
            }
        }
        // at one position: closes first (the inner — later opened — first), then opens (the outer — longer — first)
        Collections.sort(marks, (a, b) -> {
            if (a.pos != b.pos) return Integer.compare(a.pos, b.pos);
            if (a.close != b.close) return a.close ? -1 : 1;
            if (a.close) return a.start != b.start ? Integer.compare(b.start, a.start) : Integer.compare(a.end, b.end);
            return a.end != b.end ? Integer.compare(b.end, a.end) : Integer.compare(a.start, b.start);
        });
        final StringBuilder out = new StringBuilder(text.length() + 32);
        int code = 0, pre = 0, quote = 0, pos = 0, m = 0;
        while (pos <= text.length()) {
            final int next = m < marks.size() ? marks.get(m).pos : text.length();
            if (next > pos) {
                final String seg = text.substring(pos, Math.min(next, text.length()));
                final String body = pre > 0 || code > 0 ? seg : mdEscape(clean(seg));
                for (int i = 0; i < body.length(); i++) {
                    final char c = body.charAt(i);
                    if (c == '\n') {
                        // a line break inside a paragraph needs two spaces in Markdown; inside a quote the «> » goes on
                        out.append(pre > 0 ? "\n" : quote > 0 ? "  \n> " : "  \n");
                    } else {
                        out.append(c);
                    }
                }
                pos = Math.min(next, text.length());
            }
            if (m >= marks.size()) break;
            final MdMark mk = marks.get(m++);
            switch (mk.kind) {
                case 1: code += mk.close ? -1 : 1; break;
                case 2: pre += mk.close ? -1 : 1; break;
                case 3: quote += mk.close ? -1 : 1; break;
            }
            out.append(mk.text);
            if (pos >= text.length() && m >= marks.size()) break;
        }
        return out.toString().replaceAll("\n{3,}", "\n\n").trim();
    }

    /** Plain text with hidden links written out: «text (https://…)». */
    private static String withLinks(String text, ArrayList<TLRPC.MessageEntity> entities) {
        if (entities == null || entities.isEmpty()) return text;
        final ArrayList<TLRPC.MessageEntity> urls = new ArrayList<>();
        for (TLRPC.MessageEntity e : entities) if (e instanceof TLRPC.TL_messageEntityTextUrl && e.url != null) urls.add(e);
        if (urls.isEmpty()) return text;
        Collections.sort(urls, (a, b) -> Integer.compare(b.offset, a.offset));
        final StringBuilder b = new StringBuilder(text);
        for (TLRPC.MessageEntity e : urls) {
            final int end = Math.min(b.length(), e.offset + e.length);
            if (end >= 0) b.insert(end, " (" + e.url + ")");
        }
        return b.toString();
    }

    // ---- PDF ------------------------------------------------------------------------------------------------------

    private static final int PAGE_W = 595, PAGE_H = 842, MARGIN = 36;
    private PdfDocument pdf;
    private PdfDocument.Page page;
    private Canvas canvas;
    private float y;
    private int pageNumber;
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint smallPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint boldPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int pdfIn, pdfOut, pdfText, pdfTime, pdfLink, pdfService;

    public void writePdf(File file, int from, int to, int part, int parts, IosgramExport.Progress progress) throws Exception {
        pdf = new PdfDocument();
        pageNumber = 0;
        textPaint.setTypeface(IosFonts.regular());
        textPaint.setTextSize(10.5f);
        smallPaint.setTypeface(IosFonts.regular());
        smallPaint.setTextSize(7.5f);
        boldPaint.setTypeface(IosFonts.semibold());
        boldPaint.setTextSize(10f);
        // printable light palette: theme colours in a light theme, Telegram defaults otherwise
        if (!look.dark) {
            pdfIn = Color.alpha(look.inBubble) < 255 ? 0xFFF1F1F4 : look.inBubble;
            pdfOut = Color.alpha(look.outBubble) < 255 ? 0xFFE1FFC7 : look.outBubble;
            pdfText = look.textIn;
            pdfLink = look.linkIn;
            if (AndroidUtilities.computePerceivedBrightness(pdfIn) > 0.95f) pdfIn = 0xFFF1F1F4;
        } else {
            pdfIn = 0xFFF1F1F4;
            pdfOut = 0xFFE1FFC7;
            pdfText = 0xFF000000;
            pdfLink = 0xFF2481CC;
        }
        pdfTime = 0xFF8A8A8E;
        pdfService = 0xFF8E8E93;
        try {
            newPage();
            // title block
            final TextPaint title = new TextPaint(boldPaint);
            title.setTextSize(17f);
            canvas.drawText(TextUtils.ellipsize(clean(ex.title), title, PAGE_W - 2 * MARGIN, TextUtils.TruncateAt.END).toString(), MARGIN, y + 16, title);
            y += 24;
            smallPaint.setColor(pdfService);
            final TextPaint sub = new TextPaint(smallPaint);
            sub.setTextSize(9f);
            canvas.drawText(subtitle(from, to, part, parts) + " — " + IosgramConfig.APP_NAME, MARGIN, y + 9, sub);
            y += 22;
            int lastDay = -1;
            for (int i = from; i < to; i++) {
                if (ex.isCancelled()) return;
                final IosgramExport.Entry e = ex.entries.get(i);
                final int day = dayKey(e.date);
                if (day != lastDay) {
                    lastDay = day;
                    pdfPill(dayFormat.format(new Date(e.date * 1000L)), true);
                }
                if (e.service) {
                    pdfPill(clean(e.serviceText), false);
                    continue;
                }
                final IosgramExport.Entry prev = i > from ? ex.entries.get(i - 1) : null;
                final boolean first = prev == null || prev.service || prev.senderId != e.senderId || prev.out != e.out || e.date - prev.date > 300 || dayKey(prev.date) != day;
                pdfBubble(e, first);
                if ((i - from) % 100 == 0) {
                    final int d = i, total = ex.entries.size();
                    AndroidUtilities.runOnUIThread(() -> progress.onProgress(d, total, IosgramExport.STAGE_WRITE));
                }
            }
            finishPage();
            try (FileOutputStream fos = new FileOutputStream(file)) {
                pdf.writeTo(fos);
            }
        } finally {
            if (page != null) {
                try {
                    pdf.finishPage(page);
                } catch (Throwable ignore) {
                }
                page = null;
            }
            pdf.close();
            pdf = null;
        }
    }

    private void newPage() {
        if (page != null) finishPage();
        pageNumber++;
        page = pdf.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create());
        canvas = page.getCanvas();
        y = MARGIN;
    }

    private void finishPage() {
        if (page == null) return;
        smallPaint.setColor(pdfService);
        final String n = String.valueOf(pageNumber);
        canvas.drawText(n, (PAGE_W - smallPaint.measureText(n)) / 2f, PAGE_H - 18, smallPaint);
        pdf.finishPage(page);
        page = null;
    }

    private float bottom() {
        return PAGE_H - MARGIN;
    }

    private void pdfPill(String text, boolean bold) {
        final TextPaint p = new TextPaint(bold ? boldPaint : textPaint);
        p.setTextSize(bold ? 8.5f : 8.5f);
        p.setColor(0xFF6D6D72);
        final StaticLayout l = layout(text, p, PAGE_W - 2 * MARGIN - 80, Layout.Alignment.ALIGN_CENTER);
        float w = 0;
        for (int k = 0; k < l.getLineCount(); k++) w = Math.max(w, l.getLineWidth(k));
        final float h = l.getHeight() + 6;
        if (y + h + 8 > bottom()) newPage();
        y += 4;
        fill.setColor(0xFFEDEDF0);
        final RectF r = new RectF((PAGE_W - w) / 2f - 8, y, (PAGE_W + w) / 2f + 8, y + h);
        canvas.drawRoundRect(r, Math.min(9, h / 2), Math.min(9, h / 2), fill);
        canvas.save();
        canvas.translate((PAGE_W - (PAGE_W - 2 * MARGIN - 80)) / 2f, y + 3);
        l.draw(canvas);
        canvas.restore();
        y += h + 6;
    }

    private static StaticLayout layout(CharSequence text, TextPaint p, int width, Layout.Alignment align) {
        return new StaticLayout(text, p, Math.max(10, width), align, 1.08f, 0f, false);
    }

    private CharSequence spanned(String text, ArrayList<TLRPC.MessageEntity> entities) {
        final String src = text == null ? "" : text;
        final SpannableStringBuilder sb = new SpannableStringBuilder(src);
        if (entities != null) {
            for (TLRPC.MessageEntity e : entities) {
                final int s = Math.max(0, Math.min(src.length(), e.offset));
                final int en = Math.max(s, Math.min(src.length(), e.offset + e.length));
                if (en <= s) continue;
                Object span = null;
                if (e instanceof TLRPC.TL_messageEntityBold) span = new StyleSpan(Typeface.BOLD);
                else if (e instanceof TLRPC.TL_messageEntityItalic) span = new StyleSpan(Typeface.ITALIC);
                else if (e instanceof TLRPC.TL_messageEntityUnderline) span = new UnderlineSpan();
                else if (e instanceof TLRPC.TL_messageEntityStrike) span = new StrikethroughSpan();
                else if (e instanceof TLRPC.TL_messageEntityCode || e instanceof TLRPC.TL_messageEntityPre) span = new TypefaceSpan("monospace");
                else if (o.links && (e instanceof TLRPC.TL_messageEntityUrl || e instanceof TLRPC.TL_messageEntityTextUrl || e instanceof TLRPC.TL_messageEntityMention
                    || e instanceof TLRPC.TL_messageEntityEmail || e instanceof TLRPC.TL_messageEntityHashtag)) span = new ForegroundColorSpan(pdfLink);
                if (span != null) sb.setSpan(span, s, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        if (!o.emoji) {
            for (int i = sb.length() - 1; i >= 0; i--) {
                final char c = sb.charAt(i);
                if (Character.isLowSurrogate(c) && i > 0 && Character.isHighSurrogate(sb.charAt(i - 1))) {
                    final int cp = Character.toCodePoint(sb.charAt(i - 1), c);
                    if (isEmojiCp(cp)) sb.delete(i - 1, i + 1);
                    i--;
                } else if (isEmojiCp(c)) {
                    sb.delete(i, i + 1);
                }
            }
        }
        return sb;
    }

    private void pdfBubble(IosgramExport.Entry e, boolean first) {
        final int maxW = 340;
        final int pad = 8;
        final int inner = maxW - pad * 2;
        textPaint.setColor(pdfText);
        // pieces
        final ArrayList<Object[]> head = new ArrayList<>(); // {layout, color}
        if (showNames() && !e.out && first) {
            final TextPaint p = new TextPaint(boldPaint);
            p.setColor(look.names[colorIndex(e.senderId)]);
            head.add(new Object[]{layout(clean(e.sender), p, inner, Layout.Alignment.ALIGN_NORMAL), null});
        }
        if (e.forwardName != null) {
            final TextPaint p = new TextPaint(textPaint);
            p.setTextSize(9.5f);
            p.setColor(pdfLink);
            head.add(new Object[]{layout(t("Переслано от ", "Forwarded from ") + clean(e.forwardName), p, inner, Layout.Alignment.ALIGN_NORMAL), null});
        }
        if (e.replyId != 0) {
            final TextPaint p = new TextPaint(textPaint);
            p.setTextSize(9.5f);
            final SpannableStringBuilder sb = new SpannableStringBuilder();
            sb.append(clean(e.replyName));
            sb.setSpan(new ForegroundColorSpan(pdfLink), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.BOLD), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.append('\n').append(TextUtils.ellipsize(clean(e.replyText), p, inner - 10, TextUtils.TruncateAt.END));
            head.add(new Object[]{layout(sb, p, inner - 10, Layout.Alignment.ALIGN_NORMAL), Boolean.TRUE});
        }
        Bitmap photo = null;
        if (o.media == IosgramExport.MEDIA_INLINE && e.kind == IosgramExport.KIND_PHOTO && e.photoFile != null) {
            final byte[] jpg = IosgramExport.jpeg(e.photoFile, 900, 82);
            if (jpg != null) photo = BitmapFactory.decodeByteArray(jpg, 0, jpg.length);
        }
        StaticLayout media = null;
        if (photo == null && e.kind != IosgramExport.KIND_NONE && o.media != IosgramExport.MEDIA_NONE) {
            final TextPaint p = new TextPaint(textPaint);
            p.setColor(pdfLink);
            String label = "▸ " + clean(e.mediaLabel);
            if (e.pollOptions != null) for (String opt : e.pollOptions) label += "\n   ○ " + clean(opt);
            media = layout(label, p, inner, Layout.Alignment.ALIGN_NORMAL);
        }
        String text = e.text == null ? "" : e.text;
        if (o.links && e.linkUrl != null && !TextUtils.isEmpty(e.linkTitle)) text += (text.isEmpty() ? "" : "\n") + "🔗 " + e.linkTitle;
        final StaticLayout body = text.isEmpty() ? null : layout(spanned(text, e.entities), textPaint, inner, Layout.Alignment.ALIGN_NORMAL);
        final String metaText = (e.edited ? t("изм. ", "edited ") : "") + (o.time ? time(e.date) : "") + (o.ids ? "  #" + e.id : "") + (e.out ? " ✓✓" : "");
        smallPaint.setColor(pdfTime);
        final float metaW = smallPaint.measureText(metaText);
        // width of the bubble
        float contentW = metaW + 4;
        for (Object[] h : head) contentW = Math.max(contentW, maxLineWidth((StaticLayout) h[0]) + (h[1] != null ? 10 : 0));
        if (media != null) contentW = Math.max(contentW, maxLineWidth(media));
        if (body != null) contentW = Math.max(contentW, maxLineWidth(body));
        float photoW = 0, photoH = 0;
        if (photo != null) {
            photoW = Math.min(inner + pad * 2 - 6, 260);
            photoH = photoW * photo.getHeight() / (float) photo.getWidth();
            if (photoH > 300) {
                photoH = 300;
                photoW = photoH * photo.getWidth() / photo.getHeight();
            }
            contentW = Math.max(contentW, photoW - pad * 2 + 6);
        }
        final float bw = Math.min(maxW, contentW + pad * 2);
        // the last line of the body must leave room for the meta, else meta goes on its own line
        boolean metaOwnLine = true;
        if (body != null) {
            final float last = body.getLineWidth(body.getLineCount() - 1);
            metaOwnLine = last + metaW + 10 > bw - pad * 2;
        }
        float headH = 0;
        for (Object[] h : head) headH += ((StaticLayout) h[0]).getHeight() + (h[1] != null ? 6 : 2);
        final float metaH = metaText.isEmpty() ? 0 : (metaOwnLine || body == null ? 10 : 0);
        final float mediaH = media != null ? media.getHeight() + 2 : 0;
        final float fullH = pad - 2 + headH + (photo != null ? photoH + 4 : 0) + mediaH + (body != null ? body.getHeight() : 0) + metaH + pad - 2;
        final float x = e.out ? PAGE_W - MARGIN - bw : MARGIN + (showNames() ? 0 : 0);
        final float contentH = bottom() - MARGIN;
        if (y + fullH > bottom()) {
            if (fullH <= contentH || y > MARGIN + 40) newPage();
        }
        // draw (splitting the body over pages if it is taller than a page)
        int line = 0;
        boolean firstPiece = true;
        while (true) {
            float avail = bottom() - y;
            float h = pad - 2;
            if (firstPiece) h += headH + (photo != null ? photoH + 4 : 0) + mediaH;
            int endLine = line;
            if (body != null) {
                while (endLine < body.getLineCount() && h + body.getLineBottom(endLine) - body.getLineTop(line) + pad + metaH <= avail) endLine++;
                if (endLine == line && body.getLineCount() > 0 && !firstPiece) endLine = Math.min(body.getLineCount(), line + 1);
            }
            final boolean lastPiece = body == null || endLine >= body.getLineCount();
            final float bodyH = body != null && endLine > line ? body.getLineBottom(endLine - 1) - body.getLineTop(line) : 0;
            final float pieceH = h + bodyH + (lastPiece ? metaH : 0) + pad - 2;
            fill.setColor(e.out ? pdfOut : pdfIn);
            final RectF r = new RectF(x, y, x + bw, y + pieceH);
            canvas.drawRoundRect(r, 12, 12, fill);
            if (lastPiece) drawTail(r, e.out);
            float cy = y + pad - 2;
            if (firstPiece) {
                for (Object[] hp : head) {
                    final StaticLayout l = (StaticLayout) hp[0];
                    if (hp[1] != null) {
                        fill.setColor(pdfLink);
                        canvas.drawRoundRect(new RectF(x + pad, cy, x + pad + 2, cy + l.getHeight()), 1, 1, fill);
                        canvas.save();
                        canvas.translate(x + pad + 7, cy);
                        l.draw(canvas);
                        canvas.restore();
                        cy += l.getHeight() + 6;
                    } else {
                        canvas.save();
                        canvas.translate(x + pad, cy);
                        l.draw(canvas);
                        canvas.restore();
                        cy += l.getHeight() + 2;
                    }
                }
                if (photo != null) {
                    final RectF pr = new RectF(x + 3, cy, x + 3 + photoW, cy + photoH);
                    final Paint pp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                    final BitmapShader sh = new BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    final android.graphics.Matrix m = new android.graphics.Matrix();
                    m.setScale(photoW / photo.getWidth(), photoH / photo.getHeight());
                    m.postTranslate(pr.left, pr.top);
                    sh.setLocalMatrix(m);
                    pp.setShader(sh);
                    canvas.drawRoundRect(pr, 10, 10, pp);
                    cy += photoH + 4;
                }
                if (media != null) {
                    canvas.save();
                    canvas.translate(x + pad, cy);
                    media.draw(canvas);
                    canvas.restore();
                    cy += media.getHeight() + 2;
                }
            }
            if (body != null && endLine > line) {
                canvas.save();
                canvas.translate(x + pad, cy - body.getLineTop(line));
                canvas.clipRect(0, body.getLineTop(line), bw, body.getLineBottom(endLine - 1));
                body.draw(canvas);
                canvas.restore();
                cy += bodyH;
            }
            if (lastPiece && !metaText.isEmpty()) {
                smallPaint.setColor(pdfTime);
                canvas.drawText(metaText, x + bw - pad - metaW, y + pieceH - pad + 1, smallPaint);
            }
            y += pieceH + 3;
            if (lastPiece) break;
            line = endLine;
            firstPiece = false;
            newPage();
        }
        y += 2;
        if (photo != null) photo.recycle();
    }

    private void drawTail(RectF r, boolean out) {
        final Path p = new Path();
        if (out) {
            p.moveTo(r.right - 8, r.bottom - 10);
            p.quadTo(r.right - 4, r.bottom - 2, r.right + 4, r.bottom);
            p.quadTo(r.right - 6, r.bottom, r.right - 14, r.bottom - 2);
        } else {
            p.moveTo(r.left + 8, r.bottom - 10);
            p.quadTo(r.left + 4, r.bottom - 2, r.left - 4, r.bottom);
            p.quadTo(r.left + 6, r.bottom, r.left + 14, r.bottom - 2);
        }
        p.close();
        canvas.drawPath(p, fill);
    }

    private static float maxLineWidth(StaticLayout l) {
        float w = 0;
        for (int i = 0; i < l.getLineCount(); i++) w = Math.max(w, l.getLineWidth(i));
        return w;
    }
}
