package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Build;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosShapes;

import java.io.File;
import java.io.FileOutputStream;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Asynchronous high-resolution PNG card and final poster exporter ({@code 1080x1920} 9:16
 * and {@code 1080x1350} 4:5) for Wrapped v3. Runs all rendering and PNG compression off the UI thread.
 */
public final class IosgramWrappedCardRenderer {

    private IosgramWrappedCardRenderer() {
    }

    public static void exportCardAsync(Context ctx, IosgramWrappedCoordinator.PreparedYear prepared,
                                       IosgramWrappedNarrative.CardNarrative card,
                                       boolean darkTheme, boolean square45, boolean anonymize,
                                       boolean shareViaSheet) {
        if (ctx == null || prepared == null) return;
        final boolean ru = IosgramConfig.isRussian();
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap bmp = null;
            try {
                final int w = 1080;
                final int h = square45 ? 1350 : 1920;
                bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                final Canvas c = new Canvas(bmp);
                if (card != null) {
                    drawSemanticCard(c, w, h, prepared, card, darkTheme, anonymize, ru);
                } else {
                    drawPoster(c, w, h, prepared, darkTheme, anonymize, ru);
                }
                final String tag = card != null ? card.id : "poster";
                final File out = new File(AndroidUtilities.getCacheDir(),
                    "iosgram_wrapped_" + prepared.year + "_" + tag + "_" + System.currentTimeMillis() + ".png");
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, fos);
                }
                final File saved = out;
                final String shareText = buildShareText(prepared, card, anonymize, ru);
                AndroidUtilities.runOnUIThread(() -> deliverFile(ctx, saved, shareText, shareViaSheet, ru));
            } catch (Throwable e) {
                FileLog.e(e);
                AndroidUtilities.runOnUIThread(() ->
                    Toast.makeText(ctx, ru ? "Не удалось сохранить карточку" : "Failed to export card", Toast.LENGTH_SHORT).show());
            } finally {
                if (bmp != null && !bmp.isRecycled()) bmp.recycle();
            }
        });
    }

    private static void drawBackdrop(Canvas c, int w, int h, int accent, boolean dark) {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final int cTop = blend(dark ? 0xFF07111F : 0xFFCFE2F8, accent, dark ? 0.20f : 0.14f);
        final int cMid = blend(dark ? 0xFF102238 : 0xFFE5EFFA, accent, dark ? 0.22f : 0.14f);
        final int cBot = blend(dark ? 0xFF18314C : 0xFFF4F8FC, accent, dark ? 0.12f : 0.08f);
        p.setShader(new LinearGradient(0, 0, 0, h, new int[]{cTop, cMid, cBot}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        final RectF frame = new RectF(64, 78, w - 64, h - 78);
        final Path fp = new Path();
        IosShapes.continuousRoundRect(fp, frame, 60f);
        p.setColor(dark ? 0xCC111F30 : 0xE6FFFFFF);
        c.drawPath(fp, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.5f);
        p.setColor(dark ? 0x38FFFFFF : 0x78FFFFFF);
        c.drawPath(fp, p);
    }

    private static void drawSemanticCard(Canvas c, int w, int h,
                                         IosgramWrappedCoordinator.PreparedYear prepared,
                                         IosgramWrappedNarrative.CardNarrative card,
                                         boolean dark, boolean anonymize, boolean ru) {
        final int accent = IosgramWrappedCore.ImageRanker.ensureReadableAccent(
            IosgramWrappedCore.ImageRanker.parseHexColor(card.accentHex, 0xFF82C6FF), dark);
        drawBackdrop(c, w, h, accent, dark);

        final int fg = dark ? 0xFFF8FAFC : 0xFF0F1E2C;
        final int fg2 = dark ? 0xFFD4E0EC : 0xFF3A5065;
        final int muted = dark ? 0xFF98ADC0 : 0xFF667C91;
        final int contentW = w - 240;
        int y = 160;

        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(accent);
        p.setTypeface(IosFonts.semibold());
        p.setTextSize(30);
        c.drawText((card.eyebrow.isEmpty() ? (ru ? "Итоги года" : "Year in Review") : card.eyebrow).toUpperCase(Locale.ROOT), 120, y, p);
        y += 38;

        final String title = IosgramWrappedCore.replacePeerPlaceholders(card.title, prepared.summary, anonymize);
        y += drawWrapped(c, title, 120, y, contentW, 68, fg, IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false), 1.08f) + 18;

        if (!card.subtitle.isEmpty()) {
            final String sub = IosgramWrappedCore.replacePeerPlaceholders(card.subtitle, prepared.summary, anonymize);
            y += drawWrapped(c, sub, 120, y, contentW, 34, fg2, IosFonts.medium(), 1.2f) + 28;
        }

        // Draw up to 3 moodboard photos if available
        final List<String> imgPaths = prepared.cardImagePaths.get(card.id);
        final List<Bitmap> loaded = new ArrayList<>();
        if (imgPaths != null) {
            for (String ip : imgPaths) {
                final Bitmap b = IosgramWrappedImageResolver.loadCachedBitmap(ip);
                if (b != null) loaded.add(b);
                if (loaded.size() >= 3) break;
            }
        }
        if (!loaded.isEmpty()) {
            final int gridH = h >= 1800 ? 520 : 340;
            final int gap = 18;
            if (loaded.size() == 1) {
                drawRoundedBitmap(c, loaded.get(0), new RectF(120, y, w - 120, y + gridH), 36f);
            } else if (loaded.size() == 2) {
                final float cw = (contentW - gap) * 0.5f;
                drawRoundedBitmap(c, loaded.get(0), new RectF(120, y, 120 + cw, y + gridH), 32f);
                drawRoundedBitmap(c, loaded.get(1), new RectF(120 + cw + gap, y, w - 120, y + gridH), 32f);
            } else {
                final float lw = (contentW - gap) * 0.57f;
                final float ch = (gridH - gap) * 0.5f;
                drawRoundedBitmap(c, loaded.get(0), new RectF(120, y, 120 + lw, y + gridH), 32f);
                drawRoundedBitmap(c, loaded.get(1), new RectF(120 + lw + gap, y, w - 120, y + ch), 28f);
                drawRoundedBitmap(c, loaded.get(2), new RectF(120 + lw + gap, y + ch + gap, w - 120, y + gridH), 28f);
            }
            y += gridH + 34;
        }

        final String body = IosgramWrappedCore.replacePeerPlaceholders(card.body, prepared.summary, anonymize);
        y += drawWrapped(c, body, 120, y, contentW, 34, fg2, IosFonts.regular(), 1.28f) + 28;

        for (int i = 0; i < Math.min(4, card.takeaways.size()) && y < h - 240; i++) {
            final String tk = IosgramWrappedCore.replacePeerPlaceholders(card.takeaways.get(i), prepared.summary, anonymize);
            p.setColor(accent);
            c.drawCircle(132, y + 20, 7, p);
            y += drawWrapped(c, tk, 160, y, contentW - 40, 31, fg, IosFonts.medium(), 1.22f) + 16;
        }

        drawFooter(c, w, h, prepared.year, card.palette, muted, ru);
    }

    private static void drawPoster(Canvas c, int w, int h,
                                   IosgramWrappedCoordinator.PreparedYear prepared,
                                   boolean dark, boolean anonymize, boolean ru) {
        final IosgramWrappedNarrative.CardNarrative aesCard = prepared.narrative.findCard("aesthetic_core");
        final IosgramWrappedNarrative.CardNarrative decCard = prepared.narrative.findCard("decade");
        final int accent = IosgramWrappedCore.ImageRanker.ensureReadableAccent(
            aesCard != null ? IosgramWrappedCore.ImageRanker.parseHexColor(aesCard.accentHex, 0xFFF3CA7E) : 0xFFF3CA7E,
            dark);
        drawBackdrop(c, w, h, accent, dark);

        final int fg = dark ? 0xFFF8FAFC : 0xFF0F1E2C;
        final int fg2 = dark ? 0xFFD4E0EC : 0xFF3A5065;
        final int muted = dark ? 0xFF98ADC0 : 0xFF667C91;
        final int contentW = w - 240;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final NumberFormat nf = NumberFormat.getIntegerInstance(ru ? new Locale("ru") : Locale.US);

        p.setColor(accent);
        p.setTypeface(IosFonts.semibold());
        p.setTextSize(32);
        c.drawText("iOSgram   " + (ru ? "ИТОГИ ГОДА" : "YEAR IN REVIEW"), 120, 178, p);

        p.setColor(fg);
        p.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.HEAVY, false));
        p.setTextSize(142);
        c.drawText(String.valueOf(prepared.year), 120, 324, p);

        int y = 365;
        if (aesCard != null) {
            y += drawWrapped(c, aesCard.title, 120, y, contentW, 44, accent, IosFonts.bold(), 1.15f) + 10;
        }
        if (decCard != null) {
            y += drawWrapped(c, (ru ? "Эпоха: " : "Era: ") + decCard.title, 120, y, contentW, 32, fg2, IosFonts.medium(), 1.2f) + 30;
        }

        // Collect 3 hero photos across aesthetic_core / decade / life_seasons
        final List<Bitmap> photos = new ArrayList<>();
        for (String cid : new String[]{"aesthetic_core", "decade", "culture_shelf", "life_seasons"}) {
            final List<String> ips = prepared.cardImagePaths.get(cid);
            if (ips == null) continue;
            for (String ip : ips) {
                final Bitmap b = IosgramWrappedImageResolver.loadCachedBitmap(ip);
                if (b != null) photos.add(b);
                if (photos.size() >= 3) break;
            }
            if (photos.size() >= 3) break;
        }
        if (!photos.isEmpty()) {
            final int ph = h >= 1800 ? 340 : 220;
            final int gap = 16;
            final float cw = (contentW - gap * (photos.size() - 1)) / (float) photos.size();
            for (int i = 0; i < photos.size(); i++) {
                drawRoundedBitmap(c, photos.get(i), new RectF(120 + i * (cw + gap), y, 120 + i * (cw + gap) + cw, y + ph), 30f);
            }
            y += ph + 40;
        }

        final IosgramWrappedCore.SummaryInput in = prepared.input;
        final List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{ru ? "Сообщений" : "Messages", nf.format(in.sentMessages)});
        rows.add(new String[]{ru ? "Слов написано" : "Words written", nf.format(in.wordsWritten)});
        rows.add(new String[]{ru ? "Активных дней / серия" : "Active days / streak", in.activeDays + " / " + in.longestStreak});
        rows.add(new String[]{ru ? "Индекс активности" : "Activity index", prepared.summary.activityIndex + "/100"});
        rows.add(new String[]{ru ? "Пиковый час" : "Peak hour", String.format(Locale.US, "%02d:00", in.peakHour)});
        if (in.callsCount > 0) {
            rows.add(new String[]{ru ? "Звонков" : "Calls", in.callsCount + " (~" + in.callMinutes + (ru ? " мин)" : " min)")});
        }
        if (!prepared.summary.peers.isEmpty()) {
            final String nm = anonymize
                ? (ru ? "Собеседник #1" : "Person #1")
                : prepared.summary.peers.get(0).realName;
            rows.add(new String[]{ru ? "Главный диалог" : "Top person", nm});
        }
        if (!in.topArtists.isEmpty()) {
            rows.add(new String[]{ru ? "Главный артист" : "Top artist", in.topArtists.get(0).label});
        }

        final Paint sep = new Paint(Paint.ANTI_ALIAS_FLAG);
        sep.setColor(dark ? 0x24FFFFFF : 0x1E0F1E2C);
        sep.setStrokeWidth(2f);
        final int stepY = h >= 1800 ? 92 : 64;
        for (String[] r : rows) {
            if (y > h - 220) break;
            p.setColor(fg2);
            p.setTypeface(IosFonts.medium());
            p.setTextSize(31);
            c.drawText(r[0], 120, y, p);
            p.setColor(fg);
            p.setTypeface(IosFonts.bold());
            p.setTextSize(33);
            final String val = r[1].length() > 22 ? r[1].substring(0, 21) + "…" : r[1];
            c.drawText(val, Math.max(520, w - 120 - p.measureText(val)), y, p);
            c.drawLine(120, y + 26, w - 120, y + 26, sep);
            y += stepY;
        }

        drawFooter(c, w, h, prepared.year, aesCard != null ? aesCard.palette : null, muted, ru);
    }

    private static void drawFooter(Canvas c, int w, int h, int year, List<String> palette, int muted, boolean ru) {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (palette != null && !palette.isEmpty()) {
            float dx = 136;
            for (int i = 0; i < Math.min(5, palette.size()); i++) {
                p.setColor(IosgramWrappedCore.ImageRanker.parseHexColor(palette.get(i), 0xFF82C6FF));
                c.drawCircle(dx, h - 146, 15, p);
                dx += 42;
            }
        }
        p.setColor(muted);
        p.setTypeface(IosFonts.medium());
        p.setTextSize(26);
        final String label = "iOSgram   " + year;
        c.drawText(label, w - 120 - p.measureText(label), h - 138, p);
    }

    private static int drawWrapped(Canvas c, String text, int x, int y, int width, float sizePx,
                                   int color, android.graphics.Typeface tf, float mult) {
        if (TextUtils.isEmpty(text)) return 0;
        final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(color);
        tp.setTextSize(sizePx);
        tp.setTypeface(tf);
        final StaticLayout sl;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            sl = StaticLayout.Builder.obtain(text, 0, text.length(), tp, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, mult)
                .build();
        } else {
            //noinspection deprecation
            sl = new StaticLayout(text, tp, width, Layout.Alignment.ALIGN_NORMAL, mult, 0f, false);
        }
        c.save();
        c.translate(x, y);
        sl.draw(c);
        c.restore();
        return sl.getHeight();
    }

    private static void drawRoundedBitmap(Canvas c, Bitmap bmp, RectF dst, float radius) {
        final Path path = new Path();
        IosShapes.continuousRoundRect(path, dst, radius);
        c.save();
        c.clipPath(path);
        final float ba = (float) bmp.getWidth() / Math.max(1, bmp.getHeight());
        final float da = dst.width() / Math.max(1f, dst.height());
        final Rect src;
        if (ba > da) {
            final int cw = Math.round(bmp.getHeight() * da);
            final int l = (bmp.getWidth() - cw) / 2;
            src = new Rect(l, 0, l + cw, bmp.getHeight());
        } else {
            final int ch = Math.round(bmp.getWidth() / da);
            final int t = (bmp.getHeight() - ch) / 2;
            src = new Rect(0, t, bmp.getWidth(), t + ch);
        }
        c.drawBitmap(bmp, src, dst, new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        c.restore();
    }

    private static void deliverFile(Context ctx, File outFile, String shareText, boolean shareViaSheet, boolean ru) {
        try {
            if (shareViaSheet) {
                final Uri uri = FileProvider.getUriForFile(
                    ApplicationLoader.applicationContext,
                    ApplicationLoader.getApplicationId() + ".provider",
                    outFile);
                final Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("image/png");
                share.putExtra(Intent.EXTRA_STREAM, uri);
                share.putExtra(Intent.EXTRA_TEXT, shareText);
                share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                final Intent chooser = Intent.createChooser(share, ru ? "Поделиться итогами года" : "Share Year in Review");
                if (!(ctx instanceof Activity)) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(chooser);
            } else {
                MediaController.saveFile(outFile.getAbsolutePath(), ctx, 0, null, "image/png", uri ->
                    AndroidUtilities.runOnUIThread(() ->
                        Toast.makeText(ctx, ru ? "Сохранено в галерею" : "Saved to gallery", Toast.LENGTH_SHORT).show()));
            }
        } catch (Throwable e) {
            FileLog.e(e);
            Toast.makeText(ctx, ru ? "Ошибка экспорта" : "Export failed", Toast.LENGTH_SHORT).show();
        }
    }

    private static String buildShareText(IosgramWrappedCoordinator.PreparedYear prepared,
                                         IosgramWrappedNarrative.CardNarrative card,
                                         boolean anonymize, boolean ru) {
        if (card != null) {
            return "iOSgram " + prepared.year + " — "
                + IosgramWrappedCore.replacePeerPlaceholders(card.title, prepared.summary, anonymize)
                + "\n" + IosgramWrappedCore.replacePeerPlaceholders(card.subtitle, prepared.summary, anonymize);
        }
        return "iOSgram " + (ru ? "Итоги " : "Wrapped ") + prepared.year + " — " + prepared.narrative.posterQuote;
    }

    private static int blend(int a, int b, float t) {
        final float it = 1f - t;
        return Color.argb(255,
            Math.round(Color.red(a) * it + Color.red(b) * t),
            Math.round(Color.green(a) * it + Color.green(b) * t),
            Math.round(Color.blue(a) * it + Color.blue(b) * t));
    }
}
