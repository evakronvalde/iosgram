package org.telegram.ui.iosgram.assistant;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.EncodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.IosgramConfig;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Local (zero-token) visual studio for the {@code iOSgram} assistant:
 * <ul>
 *   <li>Quote cards ({@code @QuotLyBot}-style): Telegram iOS bubble (transparent WebP/PNG),
 *       «Золотая цитата», 9:16 poster, and book/newspaper card — single message or multi-message thread
 *       with real sender avatars, names, colors, timestamps, and reply headers.</li>
 *   <li>Meme maker: classic top/bottom outlined text, demotivator, white top bar, square caption,
 *       backed by 14 static Cyrillic-ready fonts (bundled SF/Merriweather/Roboto + 8 OFL meme fonts).</li>
 *   <li>Text-to-sticker renderer (transparent 512x512 WebP).</li>
 *   <li>Photo collages (2x1, 1x2, 2x2, 1+2, strip), photo-to-PDF, and watermark stamping.</li>
 *   <li>HD iOS table PNG card (from Markdown or CSV/semicolon text).</li>
 *   <li>Countdown card («Осталось N дней»).</li>
 *   <li>QR code generator (accent-styled, link/text/Wi-Fi) and scanner (ZXing).</li>
 * </ul>
 */
public final class IosgramAssistantCreative {

    public static final class FontOption {
        public final String id;
        public final String label;
        public final String assetPath;

        public FontOption(String id, String label, String assetPath) {
            this.id = id;
            this.label = label;
            this.assetPath = assetPath;
        }
    }

    public static final FontOption[] FONTS = new FontOption[]{
        new FontOption("impact", "Impact", "fonts/meme/impact.ttf"),
        new FontOption("times", "Times New Roman", "fonts/meme/times.ttf"),
        new FontOption("fira_cond", "Fira Condensed", "fonts/meme/impact_alt.ttf"),
        new FontOption("russo", "Russo One", "fonts/meme/russo_one.ttf"),
        new FontOption("rubik_mono", "Rubik Mono", "fonts/meme/rubik_mono.ttf"),
        new FontOption("lobster", "Lobster", "fonts/meme/lobster.ttf"),
        new FontOption("pacifico", "Pacifico", "fonts/meme/pacifico.ttf"),
        new FontOption("amatic", "Amatic Bold", "fonts/meme/amatic_bold.ttf"),
        new FontOption("balsamiq", "Balsamiq Comic", "fonts/meme/balsamiq_bold.ttf"),
        new FontOption("pixel", "Press Start 8-bit", "fonts/meme/press_start.ttf"),
        new FontOption("serif", "Merriweather", "fonts/mw_bold.ttf"),
        new FontOption("serif_it", "Merriweather Italic", "fonts/mw_bolditalic.ttf"),
        new FontOption("condensed", "Roboto Condensed", "fonts/rcondensedbold.ttf"),
        new FontOption("extrabold", "Roboto Black", "fonts/rextrabold.ttf"),
        new FontOption("sf_bold", "SF Pro Display", "fonts/sf/display_bold.otf"),
        new FontOption("mono", "Roboto Mono", "fonts/rmono.ttf")
    };

    private static final Map<String, Typeface> FONT_CACHE = new HashMap<>();

    private IosgramAssistantCreative() {
    }

    public static String customFontFileName(String slotId) {
        if ("impact".equals(slotId)) return "impact.ttf";
        if ("times".equals(slotId)) return "times.ttf";
        return null;
    }

    public static File customFontFile(String slotId) {
        final String name = customFontFileName(slotId);
        if (name == null) return null;
        return new File(IosgramAssistantConfig.fontsDir(), name);
    }

    public static boolean requiresUserFont(String slotId) {
        return "impact".equals(slotId) || "times".equals(slotId);
    }

    public static boolean hasInstalledFont(String id) {
        final String key = TextUtils.isEmpty(id) ? "impact" : id.toLowerCase(Locale.US).trim();
        if (!requiresUserFont(key)) return true;
        final File local = customFontFile(key);
        if (local != null && local.isFile() && local.length() > 4096) return true;
        final String asset = "times".equals(key) ? "fonts/meme/times.ttf" : "fonts/meme/impact.ttf";
        try {
            final Context ctx = ApplicationLoader.applicationContext;
            if (ctx != null) {
                try (java.io.InputStream is = ctx.getAssets().open(asset)) {
                    return true;
                }
            }
        } catch (Throwable ignore) {
        }
        return false;
    }

    public static synchronized boolean importCustomFont(String slotId, File src) {
        final String key = TextUtils.isEmpty(slotId) ? "" : slotId.toLowerCase(Locale.US).trim();
        final File dst = customFontFile(key);
        if (dst == null || src == null || !src.isFile()) return false;
        final long len = src.length();
        if (len < 4096 || len > 30L * 1024L * 1024L) return false;
        try {
            final byte[] hdr = new byte[4];
            try (java.io.FileInputStream fis = new java.io.FileInputStream(src)) {
                if (fis.read(hdr) != 4) return false;
            }
            final boolean isTtf = (hdr[0] == 0 && hdr[1] == 1 && hdr[2] == 0 && hdr[3] == 0)
                || (hdr[0] == 't' && hdr[1] == 'r' && hdr[2] == 'u' && hdr[3] == 'e')
                || (hdr[0] == 'O' && hdr[1] == 'T' && hdr[2] == 'T' && hdr[3] == 'O')
                || (hdr[0] == 't' && hdr[1] == 't' && hdr[2] == 'c' && hdr[3] == 'f');
            if (!isTtf) return false;
            final Typeface probe = Typeface.createFromFile(src);
            if (probe == null) return false;
            final File parent = dst.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            final File tmp = new File(dst.getParentFile(), dst.getName() + ".tmp");
            try (java.io.InputStream in = new java.io.FileInputStream(src);
                 java.io.OutputStream out = new java.io.FileOutputStream(tmp)) {
                final byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            if (dst.exists()) dst.delete();
            if (!tmp.renameTo(dst)) return false;
            FONT_CACHE.remove(key);
            final Typeface loaded = Typeface.createFromFile(dst);
            if (loaded != null) FONT_CACHE.put(key, loaded);
            return loaded != null;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    public static synchronized Typeface loadFont(String id) {
        final String key = TextUtils.isEmpty(id) ? "impact" : id.toLowerCase(Locale.US).trim();
        final Typeface cached = FONT_CACHE.get(key);
        if (cached != null) return cached;
        final File local = customFontFile(key);
        if (local != null && local.isFile() && local.length() > 4096) {
            try {
                final Typeface tf = Typeface.createFromFile(local);
                if (tf != null) {
                    FONT_CACHE.put(key, tf);
                    return tf;
                }
            } catch (Throwable ignore) {
            }
        }
        String asset = "fonts/meme/impact_alt.ttf";
        for (FontOption fo : FONTS) {
            if (fo.id.equals(key)) {
                asset = fo.assetPath;
                break;
            }
        }
        final Context ctx = ApplicationLoader.applicationContext;
        if (ctx != null) {
            try {
                final Typeface tf = Typeface.createFromAsset(ctx.getAssets(), asset);
                if (tf != null) {
                    FONT_CACHE.put(key, tf);
                    return tf;
                }
            } catch (Throwable ignore) {
            }
            if ("impact".equals(key)) {
                try {
                    final Typeface fb = Typeface.createFromAsset(ctx.getAssets(), "fonts/meme/impact_alt.ttf");
                    if (fb != null) return fb;
                } catch (Throwable ignore) {
                }
            }
        }
        if ("times".equals(key)) {
            return Typeface.SERIF;
        }
        return IosFonts.bold() != null ? IosFonts.bold() : Typeface.DEFAULT_BOLD;
    }

    // ---- Quotes (@QuotLyBot style) ----

    public static final class QuoteItem {
        public final String author;
        public final String text;
        public final String time;
        public final String replyAuthor;
        public final String replyText;
        public final String avatarPath;
        public final int avatarColor;

        public QuoteItem(String author, String text, String time, String replyAuthor, String replyText,
                         String avatarPath, int avatarColor) {
            this.author = TextUtils.isEmpty(author) ? "iOSgram" : author;
            this.text = text == null ? "" : text.trim();
            this.time = time == null ? "" : time;
            this.replyAuthor = replyAuthor == null ? "" : replyAuthor;
            this.replyText = replyText == null ? "" : replyText;
            this.avatarPath = avatarPath == null ? "" : avatarPath;
            this.avatarColor = avatarColor != 0 ? (avatarColor | 0xFF000000) : IosColors.accent();
        }
    }

    /** Styles: {@code bubble_dark}, {@code bubble_light}, {@code gold}, {@code poster}, {@code paper}. */
    public static File renderQuote(List<QuoteItem> items, String style) {
        if (items == null || items.isEmpty()) return null;
        final String st = TextUtils.isEmpty(style) ? "bubble_dark" : style.toLowerCase(Locale.US);
        try {
            if ("gold".equals(st)) return renderGoldQuote(items.get(0));
            if ("poster".equals(st)) return renderPosterQuote(items.get(0));
            if ("paper".equals(st)) return renderPaperQuote(items.get(0));
            return renderBubbleQuote(items, "bubble_light".equals(st));
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static File renderBubbleQuote(List<QuoteItem> items, boolean light) throws Exception {
        final int canvasW = 512;
        final int padX = 16;
        final int avSize = 68;
        final int gap = 12;
        final int bubblePadX = 20;
        final int bubblePadY = 14;
        final int maxBubbleW = canvasW - padX * 2 - avSize - gap;

        final TextPaint namePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        namePaint.setTypeface(IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD);
        namePaint.setTextSize(22f);

        final TextPaint bodyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setTypeface(Typeface.DEFAULT);
        bodyPaint.setTextSize(24f);
        bodyPaint.setColor(light ? 0xFF111114 : 0xFFF5F5F7);

        final TextPaint replyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        replyPaint.setTextSize(17f);
        replyPaint.setColor(light ? 0xFF5A5A60 : 0xFFB0B0B8);

        final TextPaint timePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        timePaint.setTextSize(15f);
        timePaint.setColor(light ? 0xFF8E8E93 : 0xFF8E8E96);

        final int limit = Math.min(items.size(), 5);
        final StaticLayout[] layouts = new StaticLayout[limit];
        final int[] bubbleH = new int[limit];
        final int[] bubbleW = new int[limit];
        int totalH = 20;
        for (int i = 0; i < limit; i++) {
            final QuoteItem q = items.get(i);
            final String body = q.text.length() > 360 ? q.text.substring(0, 357) + "..." : q.text;
            final StaticLayout sl = makeLayout(body, bodyPaint, maxBubbleW - bubblePadX * 2, Layout.Alignment.ALIGN_NORMAL);
            layouts[i] = sl;
            float maxLine = namePaint.measureText(q.author) + 28;
            for (int l = 0; l < sl.getLineCount(); l++) maxLine = Math.max(maxLine, sl.getLineWidth(l));
            if (!q.replyText.isEmpty()) maxLine = Math.max(maxLine, Math.min(maxBubbleW - bubblePadX * 2, replyPaint.measureText(q.replyAuthor + " " + q.replyText) + 18));
            bubbleW[i] = Math.min(maxBubbleW, Math.max(180, (int) Math.ceil(maxLine) + bubblePadX * 2));
            final int replyH = q.replyText.isEmpty() ? 0 : 48;
            bubbleH[i] = bubblePadY + 28 + replyH + sl.getHeight() + (q.time.isEmpty() ? 10 : 22);
            totalH += Math.max(avSize, bubbleH[i]) + 14;
        }
        totalH = Math.max(120, Math.min(512, totalH + 10));

        final Bitmap bmp = Bitmap.createBitmap(canvasW, totalH, Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(bmp);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final int bgBubble = light ? 0xFFF4F4F6 : 0xFF1F1F24;

        int y = 16;
        for (int i = 0; i < limit; i++) {
            final QuoteItem q = items.get(i);
            final int bh = bubbleH[i];
            final int bw = bubbleW[i];
            final int rowH = Math.max(avSize, bh);
            final float avTop = y + rowH - avSize;
            drawAvatarCircle(c, q.avatarPath, q.author, q.avatarColor, padX, avTop, avSize);

            final float bx = padX + avSize + gap;
            final RectF br = new RectF(bx, y, bx + bw, y + bh);
            p.setColor(bgBubble);
            c.drawRoundRect(br, 26f, 26f, p);

            float ty = y + bubblePadY + 20f;
            namePaint.setColor(q.avatarColor);
            c.drawText(TextUtils.ellipsize(q.author, namePaint, bw - bubblePadX * 2, TextUtils.TruncateAt.END).toString(), bx + bubblePadX, ty, namePaint);
            ty += 10f;

            if (!q.replyText.isEmpty()) {
                p.setColor(q.avatarColor);
                c.drawRoundRect(new RectF(bx + bubblePadX, ty, bx + bubblePadX + 4f, ty + 38f), 2f, 2f, p);
                final String ra = TextUtils.ellipsize(q.replyAuthor, replyPaint, bw - bubblePadX * 2 - 14, TextUtils.TruncateAt.END).toString();
                final String rt = TextUtils.ellipsize(q.replyText.replace('\n', ' '), replyPaint, bw - bubblePadX * 2 - 14, TextUtils.TruncateAt.END).toString();
                c.drawText(ra, bx + bubblePadX + 12f, ty + 16f, replyPaint);
                c.drawText(rt, bx + bubblePadX + 12f, ty + 34f, replyPaint);
                ty += 46f;
            }

            c.save();
            c.translate(bx + bubblePadX, ty);
            layouts[i].draw(c);
            c.restore();

            if (!q.time.isEmpty()) {
                final float tw = timePaint.measureText(q.time);
                c.drawText(q.time, bx + bw - bubblePadX - tw, y + bh - 10f, timePaint);
            }
            y += rowH + 14;
            if (y > totalH - 40) break;
        }

        final File out = new File(IosgramAssistantConfig.mediaDir(), "quote_" + System.currentTimeMillis() + ".webp");
        IosgramAssistantMedia.saveWebp(bmp, out, 94, false);
        bmp.recycle();
        return out;
    }

    private static File renderGoldQuote(QuoteItem q) throws Exception {
        final int w = 1080;
        final int h = 1080;
        final Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(bmp);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, w, h, 0xFF14110B, 0xFF2B2112, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        // Subtle gold border frame
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4f);
        p.setColor(0xFFD4AF37);
        c.drawRoundRect(new RectF(56, 56, w - 56, h - 56), 44f, 44f, p);
        p.setStyle(Paint.Style.FILL);

        // Title header
        final TextPaint head = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        head.setTypeface(loadFont("serif"));
        head.setTextSize(34f);
        head.setColor(0xFFE6C667);
        head.setTextAlign(Paint.Align.CENTER);
        c.drawText(IosgramConfig.t("ЗОЛОТЫЕ ЦИТАТЫ", "GOLDEN QUOTES"), w * 0.5f, 150f, head);

        // Avatar centered
        drawAvatarCircle(c, q.avatarPath, q.author, q.avatarColor, w * 0.5f - 88f, 200f, 176f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5f);
        p.setColor(0xFFD4AF37);
        c.drawCircle(w * 0.5f, 288f, 92f, p);
        p.setStyle(Paint.Style.FILL);

        // Quote body
        final String text = "«" + (q.text.length() > 280 ? q.text.substring(0, 277) + "..." : q.text) + "»";
        final TextPaint body = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        body.setTypeface(loadFont("serif_it"));
        body.setColor(0xFFFDF6E3);
        body.setTextSize(text.length() > 160 ? 38f : (text.length() > 80 ? 48f : 58f));
        final StaticLayout sl = makeLayout(text, body, w - 200, Layout.Alignment.ALIGN_CENTER);
        final float by = 430f + Math.max(0f, (420f - sl.getHeight()) * 0.45f);
        c.save();
        c.translate(100f, by);
        sl.draw(c);
        c.restore();

        // Author signature
        head.setTextSize(38f);
        head.setColor(0xFFD4AF37);
        c.drawText("© " + q.author, w * 0.5f, h - 130f, head);

        final File out = new File(IosgramAssistantConfig.mediaDir(), "quote_gold_" + System.currentTimeMillis() + ".jpg");
        IosgramAssistantMedia.saveJpeg(bmp, out, 95);
        bmp.recycle();
        return out;
    }

    private static File renderPosterQuote(QuoteItem q) throws Exception {
        final int w = 1080;
        final int h = 1920;
        final Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(bmp);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final int acc = IosColors.accent();
        final int c1 = Color.rgb((Color.red(acc) / 4) + 12, (Color.green(acc) / 4) + 12, (Color.blue(acc) / 4) + 18);
        p.setShader(new LinearGradient(0, 0, w, h, c1, 0xFF0A0A0E, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        // Frosted card in center safe zone (260..1560)
        p.setColor(0x28FFFFFF);
        c.drawRoundRect(new RectF(72, 460, w - 72, 1440), 56f, 56f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.5f);
        p.setColor(0x44FFFFFF);
        c.drawRoundRect(new RectF(72, 460, w - 72, 1440), 56f, 56f, p);
        p.setStyle(Paint.Style.FILL);

        final TextPaint body = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        body.setTypeface(loadFont("sf_bold"));
        body.setColor(Color.WHITE);
        final String txt = q.text.length() > 340 ? q.text.substring(0, 337) + "..." : q.text;
        body.setTextSize(txt.length() > 200 ? 44f : (txt.length() > 100 ? 56f : 68f));
        final StaticLayout sl = makeLayout("«" + txt + "»", body, w - 240, Layout.Alignment.ALIGN_CENTER);
        c.save();
        c.translate(120f, 540f + Math.max(0f, (640f - sl.getHeight()) * 0.5f));
        sl.draw(c);
        c.restore();

        drawAvatarCircle(c, q.avatarPath, q.author, q.avatarColor, 132f, 1255f, 108f);
        body.setTextSize(38f);
        c.drawText(q.author, 266f, 1315f, body);
        body.setTextSize(26f);
        body.setColor(0xAAFFFFFF);
        body.setTypeface(Typeface.DEFAULT);
        c.drawText(q.time.isEmpty() ? IosgramConfig.APP_NAME : q.time, 266f, 1352f, body);

        final File out = new File(IosgramAssistantConfig.mediaDir(), "quote_poster_" + System.currentTimeMillis() + ".jpg");
        IosgramAssistantMedia.saveJpeg(bmp, out, 95);
        bmp.recycle();
        return out;
    }

    private static File renderPaperQuote(QuoteItem q) throws Exception {
        final int w = 1080;
        final int h = 1080;
        final Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(bmp);
        c.drawColor(0xFFF4EFE6);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF22201E);
        c.drawRect(88, 120, w - 88, 124, p);
        c.drawRect(88, h - 140, w - 88, h - 136, p);

        final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(loadFont("serif"));
        tp.setColor(0xFF1A1917);
        final String txt = q.text.length() > 360 ? q.text.substring(0, 357) + "..." : q.text;
        tp.setTextSize(txt.length() > 180 ? 38f : 50f);
        final StaticLayout sl = makeLayout("“" + txt + "”", tp, w - 216, Layout.Alignment.ALIGN_NORMAL);
        c.save();
        c.translate(108f, 190f + Math.max(0f, (660f - sl.getHeight()) * 0.5f));
        sl.draw(c);
        c.restore();

        tp.setTypeface(loadFont("serif_it"));
        tp.setTextSize(32f);
        tp.setColor(0xFF544F48);
        c.drawText("— " + q.author + (q.time.isEmpty() ? "" : ", " + q.time), 108f, h - 88f, tp);

        final File out = new File(IosgramAssistantConfig.mediaDir(), "quote_paper_" + System.currentTimeMillis() + ".jpg");
        IosgramAssistantMedia.saveJpeg(bmp, out, 95);
        bmp.recycle();
        return out;
    }

    // ---- Meme maker ----

    /** Templates: {@code classic}, {@code demotivator}, {@code whitebar}. */
    public static File renderMeme(String imagePath, String topText, String bottomText, String template, String fontId) {
        if (TextUtils.isEmpty(imagePath)) return null;
        final Bitmap src = decodeSampled(imagePath, 1280);
        if (src == null) return null;
        final String tpl = TextUtils.isEmpty(template) ? "classic" : template.toLowerCase(Locale.US);
        final String top = topText == null ? "" : topText.trim();
        final String bot = bottomText == null ? "" : bottomText.trim();
        final Typeface tf = loadFont(TextUtils.isEmpty(fontId) ? ("demotivator".equals(tpl) ? "times" : "impact") : fontId);
        try {
            final Bitmap out;
            if ("demotivator".equals(tpl)) {
                final int pad = Math.max(64, src.getWidth() / 12);
                final int w = src.getWidth() + pad * 2;
                final TextPaint tp1 = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                tp1.setTypeface(tf);
                tp1.setColor(Color.WHITE);
                tp1.setTextSize(Math.max(44f, w * 0.064f));
                final StaticLayout l1 = top.isEmpty() ? null : makeLayout(top, tp1, w - pad * 2, Layout.Alignment.ALIGN_CENTER);
                final TextPaint tp2 = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                tp2.setTypeface(tf);
                tp2.setColor(0xFFDCDCDC);
                tp2.setTextSize(Math.max(28f, w * 0.036f));
                final StaticLayout l2 = bot.isEmpty() ? null : makeLayout(bot, tp2, w - pad * 2, Layout.Alignment.ALIGN_CENTER);
                final int textH = 36 + (l1 != null ? l1.getHeight() + 14 : 0) + (l2 != null ? l2.getHeight() + 12 : 0) + 48;
                final int h = pad + src.getHeight() + textH;
                out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                final Canvas c = new Canvas(out);
                c.drawColor(Color.BLACK);
                final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                c.drawBitmap(src, pad, pad, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(4f);
                p.setColor(Color.WHITE);
                c.drawRect(pad - 8, pad - 8, pad + src.getWidth() + 8, pad + src.getHeight() + 8, p);
                float ty = pad + src.getHeight() + 34f;
                if (l1 != null) {
                    c.save(); c.translate(pad, ty); l1.draw(c); c.restore();
                    ty += l1.getHeight() + 14f;
                }
                if (l2 != null) {
                    c.save(); c.translate(pad, ty); l2.draw(c); c.restore();
                }
            } else if ("whitebar".equals(tpl)) {
                final int w = src.getWidth();
                final int pad = Math.max(32, w / 20);
                final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                tp.setTypeface(tf);
                tp.setColor(0xFF111114);
                tp.setTextSize(Math.max(38f, w * 0.056f));
                final String caption = top.isEmpty() ? bot : (bot.isEmpty() ? top : top + "\n" + bot);
                final StaticLayout sl = makeLayout(caption, tp, w - pad * 2, Layout.Alignment.ALIGN_NORMAL);
                final int barH = Math.max(110, sl.getHeight() + pad * 2);
                out = Bitmap.createBitmap(w, barH + src.getHeight(), Bitmap.Config.ARGB_8888);
                final Canvas c = new Canvas(out);
                c.drawColor(Color.WHITE);
                c.save(); c.translate(pad, pad); sl.draw(c); c.restore();
                c.drawBitmap(src, 0, barH, new Paint(Paint.FILTER_BITMAP_FLAG));
            } else {
                // Classic outlined meme
                out = src.copy(Bitmap.Config.ARGB_8888, true);
                final Canvas c = new Canvas(out);
                final int w = out.getWidth();
                final int h = out.getHeight();
                final int pad = Math.max(24, w / 26);
                final float sz = Math.max(40f, w * 0.092f);
                if (!top.isEmpty()) drawOutlinedText(c, top.toUpperCase(new Locale("ru")), tf, sz, pad, pad, w - pad * 2);
                if (!bot.isEmpty()) {
                    final TextPaint measure = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                    measure.setTypeface(tf);
                    measure.setTextSize(fitFontSize(bot.toUpperCase(new Locale("ru")), tf, sz, w - pad * 2, 3));
                    final StaticLayout sl = makeLayout(bot.toUpperCase(new Locale("ru")), measure, w - pad * 2, Layout.Alignment.ALIGN_CENTER);
                    drawOutlinedText(c, bot.toUpperCase(new Locale("ru")), tf, measure.getTextSize(), pad, Math.max(pad, h - pad - sl.getHeight()), w - pad * 2);
                }
            }
            final File f = new File(IosgramAssistantConfig.mediaDir(), "meme_" + System.currentTimeMillis() + ".jpg");
            IosgramAssistantMedia.saveJpeg(out, f, 94);
            out.recycle();
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            src.recycle();
        }
    }

    // ---- Text-to-sticker (512x512 WebP) ----

    public static File renderTextSticker(String text, String fontId, int textColor, int bgColor, boolean outlined) {
        if (TextUtils.isEmpty(text)) return null;
        final int size = 512;
        final Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        try {
            final Canvas c = new Canvas(bmp);
            if (Color.alpha(bgColor) > 0) {
                final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
                bp.setColor(bgColor);
                c.drawRoundRect(new RectF(20, 120, size - 20, size - 120), 64f, 64f, bp);
            }
            final Typeface tf = loadFont(fontId);
            final String clean = text.trim();
            final float sz = fitFontSize(clean, tf, clean.length() <= 8 ? 132f : 86f, size - 64, 5);
            final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            tp.setTypeface(tf);
            tp.setTextSize(sz);
            final StaticLayout sl = makeLayout(clean, tp, size - 64, Layout.Alignment.ALIGN_CENTER);
            final float y = (size - sl.getHeight()) * 0.5f;
            if (outlined) {
                tp.setStyle(Paint.Style.STROKE);
                tp.setStrokeWidth(Math.max(10f, sz * 0.16f));
                tp.setStrokeJoin(Paint.Join.ROUND);
                tp.setColor(IosgramAssistantAvatarDrawable.contrastForeground(textColor));
                c.save(); c.translate(32f, y); sl.draw(c); c.restore();
            }
            tp.setStyle(Paint.Style.FILL);
            tp.setColor(textColor | 0xFF000000);
            c.save(); c.translate(32f, y); sl.draw(c); c.restore();

            final File out = new File(IosgramAssistantConfig.mediaDir(), "txt_sticker_" + System.currentTimeMillis() + ".webp");
            IosgramAssistantMedia.saveWebp(bmp, out, 94, false);
            return out;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            bmp.recycle();
        }
    }

    // ---- Countdown card («Осталось N дней») ----

    public static File renderCountdownCard(IosgramAssistantReminders.Countdown cd) {
        if (cd == null) return null;
        final int w = 1080;
        final int h = 1080;
        final Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        try {
            final Canvas c = new Canvas(bmp);
            final int acc = IosColors.accent();
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new LinearGradient(0, 0, w, h, 0xFF10121A, Color.rgb(
                Math.min(255, Color.red(acc) / 2 + 12),
                Math.min(255, Color.green(acc) / 2 + 12),
                Math.min(255, Color.blue(acc) / 2 + 18)), Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);

            final int left = cd.daysLeft();
            final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTypeface(loadFont("sf_bold"));
            tp.setColor(0xB8FFFFFF);
            tp.setTextSize(40f);
            c.drawText(left <= 0 ? IosgramConfig.t("СЕГОДНЯ", "TODAY") : IosgramConfig.t("ОСТАЛОСЬ", "COUNTDOWN"), w * 0.5f, 260f, tp);

            tp.setColor(Color.WHITE);
            tp.setTextSize(left >= 100 ? 290f : 360f);
            c.drawText(String.valueOf(Math.max(0, left)), w * 0.5f, 600f, tp);

            tp.setColor(acc | 0xFF000000);
            tp.setTextSize(56f);
            final String unit = IosgramConfig.isRussian()
                ? IosgramAssistantReminders.formatDaysRu(Math.max(0, left)).replaceFirst("^\\d+\\s*", "").toUpperCase(new Locale("ru"))
                : (left == 1 ? "DAY" : "DAYS");
            c.drawText(left <= 0 ? IosgramConfig.t("ДЕНЬ НАСТАЛ!", "IT'S TIME!") : unit, w * 0.5f, 688f, tp);

            tp.setColor(Color.WHITE);
            float titleSize = 54f;
            tp.setTextSize(titleSize);
            final String titleTxt = cd.title == null ? "" : cd.title;
            final float maxTitleW = w - 160f;
            while (titleSize > 26f && tp.measureText(titleTxt) > maxTitleW) {
                titleSize -= 3f;
                tp.setTextSize(titleSize);
            }
            c.drawText(TextUtils.ellipsize(titleTxt, tp, maxTitleW, TextUtils.TruncateAt.END).toString(), w * 0.5f, 820f, tp);

            tp.setColor(0x99FFFFFF);
            tp.setTextSize(32f);
            tp.setTypeface(Typeface.DEFAULT);
            c.drawText(IosgramAssistantReminders.formatDate(cd.effectiveTargetMs()), w * 0.5f, 890f, tp);

            final File out = new File(IosgramAssistantConfig.mediaDir(), "countdown_" + System.currentTimeMillis() + ".jpg");
            IosgramAssistantMedia.saveJpeg(bmp, out, 95);
            return out;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            bmp.recycle();
        }
    }

    // ---- HD Table PNG card ----

    public static File renderTableCard(List<String[]> rows, boolean dark) {
        if (rows == null || rows.isEmpty()) return null;
        int cols = 0;
        for (String[] r : rows) cols = Math.max(cols, r.length);
        if (cols == 0) return null;
        final int w = 1080;
        final int pad = 44;
        final int cellPad = 18;
        final int colW = (w - pad * 2) / cols;
        final TextPaint headP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        headP.setTypeface(loadFont("sf_bold"));
        headP.setTextSize(26f);
        headP.setColor(dark ? 0xFFFFFFFF : 0xFF111114);
        final TextPaint cellP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        cellP.setTypeface(Typeface.DEFAULT);
        cellP.setTextSize(24f);
        cellP.setColor(dark ? 0xFFE5E5EA : 0xFF222226);

        final int[] rowH = new int[rows.size()];
        int totalH = pad * 2;
        for (int r = 0; r < rows.size(); r++) {
            int maxH = 56;
            final String[] line = rows.get(r);
            for (int c = 0; c < cols; c++) {
                final String v = c < line.length ? line[c] : "";
                final StaticLayout sl = makeLayout(v, r == 0 ? headP : cellP, Math.max(60, colW - cellPad * 2), Layout.Alignment.ALIGN_NORMAL);
                maxH = Math.max(maxH, sl.getHeight() + cellPad * 2);
            }
            rowH[r] = maxH;
            totalH += maxH;
        }
        final Bitmap bmp = Bitmap.createBitmap(w, Math.min(2800, totalH), Bitmap.Config.ARGB_8888);
        try {
            final Canvas c = new Canvas(bmp);
            c.drawColor(dark ? 0xFF111114 : 0xFFF2F2F7);
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(dark ? 0xFF1C1C1E : 0xFFFFFFFF);
            c.drawRoundRect(new RectF(pad, pad, w - pad, bmp.getHeight() - pad), 28f, 28f, p);
            int y = pad;
            for (int r = 0; r < rows.size(); r++) {
                if (y + rowH[r] > bmp.getHeight()) break;
            if (r == 0) {
                p.setColor(dark ? 0xFF2C2C2E : 0xFFE9E9EE);
                c.drawRoundRect(new RectF(pad, y, w - pad, y + rowH[r]), 28f, 28f, p);
                if (rows.size() > 1) {
                    c.drawRect(pad, y + Math.max(0, rowH[r] - 28f), w - pad, y + rowH[r], p);
                }
            } else {
                    p.setColor(dark ? 0xFF323236 : 0xFFE0E0E5);
                    c.drawRect(pad + 16, y, w - pad - 16, y + 1.5f, p);
                }
                final String[] line = rows.get(r);
                for (int col = 0; col < cols; col++) {
                    final String v = col < line.length ? line[col] : "";
                    final StaticLayout sl = makeLayout(v, r == 0 ? headP : cellP, Math.max(60, colW - cellPad * 2), Layout.Alignment.ALIGN_NORMAL);
                    c.save();
                    c.translate(pad + col * colW + cellPad, y + (rowH[r] - sl.getHeight()) * 0.5f);
                    sl.draw(c);
                    c.restore();
                }
                y += rowH[r];
            }
            final File out = new File(IosgramAssistantConfig.mediaDir(), "table_" + System.currentTimeMillis() + ".png");
            IosgramAssistantMedia.savePng(bmp, out);
            return out;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            bmp.recycle();
        }
    }

    public static List<String[]> parseTableText(String raw) {
        final List<String[]> rows = new ArrayList<>();
        if (TextUtils.isEmpty(raw)) return rows;
        for (String ln : raw.replace("\r\n", "\n").split("\n")) {
            final String t = ln.trim();
            if (t.isEmpty() || t.matches("^[|:\\-\\s]+$")) continue;
            final String sep = t.contains("|") ? "\\|" : (t.contains(";") ? ";" : "\t");
            String clean = t;
            if (clean.startsWith("|")) clean = clean.substring(1);
            if (clean.endsWith("|")) clean = clean.substring(0, clean.length() - 1);
            final String[] parts = clean.split(sep, -1);
            for (int i = 0; i < parts.length; i++) parts[i] = parts[i].trim();
            if (parts.length > 0) rows.add(parts);
        }
        return rows;
    }

    // ---- Collage / PDF / Watermark ----

    /** Layouts: {@code 2x1}, {@code 1x2}, {@code 2x2}, {@code 1+2}. */
    public static File renderCollage(List<String> paths, String layout) {
        if (paths == null || paths.size() < 2) return null;
        final List<Bitmap> bmps = new ArrayList<>();
        try {
            final int max = Math.min(paths.size(), 4);
            for (int i = 0; i < max; i++) {
                final Bitmap b = decodeSampled(paths.get(i), 900);
                if (b != null) bmps.add(b);
            }
            if (bmps.size() < 2) return null;
            final int size = 1440;
            final int gap = 12;
            final Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(out);
            c.drawColor(Color.WHITE);
            final String l = TextUtils.isEmpty(layout) ? (bmps.size() >= 4 ? "2x2" : (bmps.size() == 3 ? "1+2" : "2x1")) : layout;
            if ("2x2".equals(l) && bmps.size() >= 4) {
                final int hw = (size - gap * 3) / 2;
                drawCrop(c, bmps.get(0), new RectF(gap, gap, gap + hw, gap + hw));
                drawCrop(c, bmps.get(1), new RectF(gap * 2 + hw, gap, size - gap, gap + hw));
                drawCrop(c, bmps.get(2), new RectF(gap, gap * 2 + hw, gap + hw, size - gap));
                drawCrop(c, bmps.get(3), new RectF(gap * 2 + hw, gap * 2 + hw, size - gap, size - gap));
            } else if ("1+2".equals(l) && bmps.size() >= 3) {
                final int hw = (size - gap * 3) / 2;
                drawCrop(c, bmps.get(0), new RectF(gap, gap, gap + hw, size - gap));
                drawCrop(c, bmps.get(1), new RectF(gap * 2 + hw, gap, size - gap, gap + hw));
                drawCrop(c, bmps.get(2), new RectF(gap * 2 + hw, gap * 2 + hw, size - gap, size - gap));
            } else if ("1x2".equals(l)) {
                final int hh = (size - gap * 3) / 2;
                drawCrop(c, bmps.get(0), new RectF(gap, gap, size - gap, gap + hh));
                drawCrop(c, bmps.get(1), new RectF(gap, gap * 2 + hh, size - gap, size - gap));
            } else {
                final int hw = (size - gap * 3) / 2;
                drawCrop(c, bmps.get(0), new RectF(gap, gap, gap + hw, size - gap));
                drawCrop(c, bmps.get(1), new RectF(gap * 2 + hw, gap, size - gap, size - gap));
            }
            final File f = new File(IosgramAssistantConfig.mediaDir(), "collage_" + System.currentTimeMillis() + ".jpg");
            IosgramAssistantMedia.saveJpeg(out, f, 94);
            out.recycle();
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            for (Bitmap b : bmps) b.recycle();
        }
    }

    public static File imagesToPdf(List<String> paths) {
        if (paths == null || paths.isEmpty()) return null;
        final PdfDocument pdf = new PdfDocument();
        int added = 0;
        try {
            final int pageW = 1240;
            final int pageH = 1754; // A4 @ 150dpi
            for (String path : paths) {
                final Bitmap b = decodeSampled(path, 1600);
                if (b == null) continue;
                try {
                    final PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(pageW, pageH, added + 1).create();
                    final PdfDocument.Page page = pdf.startPage(info);
                    final Canvas c = page.getCanvas();
                    c.drawColor(Color.WHITE);
                    final float margin = 48f;
                    final float scale = Math.min((pageW - margin * 2) / b.getWidth(), (pageH - margin * 2) / b.getHeight());
                    final float dw = b.getWidth() * scale;
                    final float dh = b.getHeight() * scale;
                    c.drawBitmap(b, null, new RectF((pageW - dw) * 0.5f, (pageH - dh) * 0.5f, (pageW + dw) * 0.5f, (pageH + dh) * 0.5f), new Paint(Paint.FILTER_BITMAP_FLAG));
                    pdf.finishPage(page);
                    added++;
                } finally {
                    b.recycle();
                }
            }
            if (added == 0) return null;
            final File f = new File(IosgramAssistantConfig.mediaDir(), "document_" + System.currentTimeMillis() + ".pdf");
            try (FileOutputStream fos = new FileOutputStream(f)) {
                pdf.writeTo(fos);
            }
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            pdf.close();
        }
    }

    public static File applyWatermark(String imagePath, String label, boolean cornerOnly) {
        if (TextUtils.isEmpty(imagePath) || TextUtils.isEmpty(label)) return null;
        final Bitmap src = decodeSampled(imagePath, 1600);
        if (src == null) return null;
        try {
            final Bitmap out = src.copy(Bitmap.Config.ARGB_8888, true);
            final Canvas c = new Canvas(out);
            final int w = out.getWidth();
            final int h = out.getHeight();
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTypeface(loadFont("sf_bold"));
            if (cornerOnly) {
                p.setTextSize(Math.max(24f, w * 0.036f));
                p.setColor(0x99FFFFFF);
                p.setShadowLayer(4f, 0f, 2f, 0x88000000);
                p.setTextAlign(Paint.Align.RIGHT);
                c.drawText(label.trim(), w - Math.max(24f, w * 0.03f), h - Math.max(24f, h * 0.03f), p);
            } else {
                p.setTextSize(Math.max(30f, w * 0.048f));
                p.setColor(0x36FFFFFF);
                p.setTextAlign(Paint.Align.CENTER);
                final float stepX = Math.max(220f, p.measureText(label) + 120f);
                final float stepY = Math.max(180f, p.getTextSize() * 3.6f);
                c.save();
                c.rotate(-28f, w * 0.5f, h * 0.5f);
                for (float y = -h * 0.4f; y < h * 1.4f; y += stepY) {
                    for (float x = -w * 0.4f; x < w * 1.4f; x += stepX) {
                        c.drawText(label.trim(), x, y, p);
                    }
                }
                c.restore();
            }
            final File f = new File(IosgramAssistantConfig.mediaDir(), "wm_" + System.currentTimeMillis() + ".jpg");
            IosgramAssistantMedia.saveJpeg(out, f, 94);
            out.recycle();
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            src.recycle();
        }
    }

    // ---- QR Code generate & scan ----

    public static File generateQr(String payload, boolean accentStyle) {
        if (TextUtils.isEmpty(payload)) return null;
        try {
            final Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 1);
            final BitMatrix mx = new QRCodeWriter().encode(payload.trim(), BarcodeFormat.QR_CODE, 720, 720, hints);
            final int w = mx.getWidth();
            final int h = mx.getHeight();
            final int pad = 72;
            final Bitmap bmp = Bitmap.createBitmap(w + pad * 2, h + pad * 2, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(bmp);
            c.drawColor(Color.WHITE);
            final int fg = accentStyle ? IosColors.accent() : 0xFF111114;
            final int[] px = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    px[y * w + x] = mx.get(x, y) ? fg : Color.WHITE;
                }
            }
            bmp.setPixels(px, 0, w, pad, pad, w, h);
            final File f = new File(IosgramAssistantConfig.mediaDir(), "qr_" + System.currentTimeMillis() + ".png");
            IosgramAssistantMedia.savePng(bmp, f);
            bmp.recycle();
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    public static String scanQr(String imagePath) {
        if (TextUtils.isEmpty(imagePath)) return null;
        final Bitmap bmp = decodeSampled(imagePath, 1024);
        if (bmp == null) return null;
        try {
            final int w = bmp.getWidth();
            final int h = bmp.getHeight();
            final int[] px = new int[w * h];
            bmp.getPixels(px, 0, w, 0, 0, w, h);
            final LuminanceSource src = new RGBLuminanceSource(w, h, px);
            final BinaryBitmap bb = new BinaryBitmap(new HybridBinarizer(src));
            final Result res = new MultiFormatReader().decode(bb);
            return res == null ? null : res.getText();
        } catch (Throwable ignore) {
            return null;
        } finally {
            bmp.recycle();
        }
    }

    // ---- Helpers ----

    public static Bitmap decodeSampled(String path, int maxDim) {
        try {
            final BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, opts);
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null;
            int sample = 1;
            while (Math.max(opts.outWidth, opts.outHeight) / sample > maxDim * 2) sample *= 2;
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = sample;
            final Bitmap b = BitmapFactory.decodeFile(path, opts);
            if (b == null) return null;
            final int m = Math.max(b.getWidth(), b.getHeight());
            if (m <= maxDim) return b;
            final float s = (float) maxDim / m;
            final Bitmap scaled = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * s)), Math.max(1, Math.round(b.getHeight() * s)), true);
            if (scaled != b) b.recycle();
            return scaled;
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static void drawAvatarCircle(Canvas c, String avatarPath, String name, int bgColor, float x, float y, float size) {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float r = size * 0.5f;
        Bitmap av = null;
        if (!TextUtils.isEmpty(avatarPath) && new File(avatarPath).exists()) {
            av = decodeSampled(avatarPath, 256);
        }
        if (av != null) {
            try {
                final BitmapShader sh = new BitmapShader(av, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                final Matrix mx = new Matrix();
                final float scale = Math.max(size / av.getWidth(), size / av.getHeight());
                mx.setScale(scale, scale);
                mx.postTranslate(x + (size - av.getWidth() * scale) * 0.5f, y + (size - av.getHeight() * scale) * 0.5f);
                sh.setLocalMatrix(mx);
                p.setShader(sh);
                c.drawCircle(x + r, y + r, r, p);
                return;
            } finally {
                av.recycle();
            }
        }
        p.setColor(bgColor | 0xFF000000);
        c.drawCircle(x + r, y + r, r, p);
        p.setColor(IosgramAssistantAvatarDrawable.contrastForeground(bgColor));
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD);
        p.setTextSize(size * 0.42f);
        final String init = TextUtils.isEmpty(name) ? "?" : name.trim().substring(0, 1).toUpperCase(Locale.US);
        final Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText(init, x + r, y + r - (fm.ascent + fm.descent) * 0.5f, p);
    }

    private static void drawCrop(Canvas c, Bitmap src, RectF dst) {
        final float scale = Math.max(dst.width() / src.getWidth(), dst.height() / src.getHeight());
        final float sw = dst.width() / scale;
        final float sh = dst.height() / scale;
        final int sx = Math.max(0, Math.round((src.getWidth() - sw) * 0.5f));
        final int sy = Math.max(0, Math.round((src.getHeight() - sh) * 0.5f));
        c.drawBitmap(src, new Rect(sx, sy, Math.min(src.getWidth(), sx + Math.round(sw)), Math.min(src.getHeight(), sy + Math.round(sh))), dst, new Paint(Paint.FILTER_BITMAP_FLAG));
    }

    private static void drawOutlinedText(Canvas c, String text, Typeface tf, float startSize, float x, float y, int maxW) {
        final float sz = fitFontSize(text, tf, startSize, maxW, 3);
        final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(tf);
        tp.setTextSize(sz);
        final StaticLayout sl = makeLayout(text, tp, maxW, Layout.Alignment.ALIGN_CENTER);
        tp.setStyle(Paint.Style.STROKE);
        tp.setStrokeWidth(Math.max(8f, sz * 0.14f));
        tp.setStrokeJoin(Paint.Join.ROUND);
        tp.setColor(Color.BLACK);
        c.save(); c.translate(x, y); sl.draw(c); c.restore();
        tp.setStyle(Paint.Style.FILL);
        tp.setColor(Color.WHITE);
        c.save(); c.translate(x, y); sl.draw(c); c.restore();
    }

    private static float fitFontSize(String text, Typeface tf, float maxSize, int maxW, int maxLines) {
        final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(tf);
        float sz = maxSize;
        while (sz > 20f) {
            tp.setTextSize(sz);
            final StaticLayout sl = makeLayout(text, tp, maxW, Layout.Alignment.ALIGN_CENTER);
            if (sl.getLineCount() <= maxLines) break;
            sz -= 4f;
        }
        return sz;
    }

    private static StaticLayout makeLayout(String text, TextPaint paint, int width, Layout.Alignment align) {
        final int w = Math.max(40, width);
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, w)
            .setAlignment(align)
            .setLineSpacing(0f, 1.08f)
            .setIncludePad(false)
            .build();
    }
}
