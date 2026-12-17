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
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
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
 * Asynchronous high-resolution PNG exporter for every individual Wrapped slide (cover,
 * semantic/typology/music/person cards, compatibility, quiz, and redesigned year dossier poster).
 *
 * <p>Re-layouts tall scrollable slides into clean editorial 4:5 (1080x1350) or 9:16 (1080x1920)
 * posters with multi-column blocks and adaptive typography — never an awkwardly long vertical strip.
 */
public final class IosgramWrappedCardRenderer {

    public static final String SLIDE_COVER = "__cover__";
    public static final String SLIDE_COMPAT = "__compat__";
    public static final String SLIDE_QUIZ = "__quiz__";
    public static final String SLIDE_POSTER = "__poster__";

    private IosgramWrappedCardRenderer() {
    }

    public static void exportCardAsync(Context ctx, IosgramWrappedCoordinator.PreparedYear prepared,
                                       IosgramWrappedNarrative.CardNarrative card,
                                       boolean darkTheme, boolean square45, boolean anonymize,
                                       boolean shareViaSheet) {
        exportSlideAsync(ctx, 0, prepared, card != null ? card.id : SLIDE_POSTER,
            darkTheme, square45, anonymize, shareViaSheet);
    }

    public static void exportSlideAsync(Context ctx, int account,
                                        IosgramWrappedCoordinator.PreparedYear prepared,
                                        String slideId,
                                        boolean darkTheme, boolean square45, boolean anonymize,
                                        boolean shareViaSheet) {
        if (ctx == null || prepared == null) return;
        final boolean ru = IosgramConfig.isRussian();
        final String sid = TextUtils.isEmpty(slideId) ? SLIDE_POSTER : slideId;
        Toast.makeText(ctx, ru ? "Готовим карточку…" : "Rendering card…", Toast.LENGTH_SHORT).show();
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap bmp = null;
            try {
                final int w = 1080;
                final int h = square45 ? 1350 : 1920;
                bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                final Canvas c = new Canvas(bmp);
                if (SLIDE_COVER.equals(sid)) {
                    drawCover(c, w, h, prepared, darkTheme, anonymize, ru);
                } else if (SLIDE_COMPAT.equals(sid)) {
                    drawCompat(c, w, h, prepared, darkTheme, anonymize, ru);
                } else if (SLIDE_QUIZ.equals(sid)) {
                    drawQuiz(c, w, h, prepared, darkTheme, anonymize, ru);
                } else if (SLIDE_POSTER.equals(sid)) {
                    drawPoster(c, w, h, account, prepared, darkTheme, anonymize, ru);
                } else {
                    final IosgramWrappedNarrative.CardNarrative card = prepared.narrative != null
                        ? prepared.narrative.findCard(sid) : null;
                    if (card != null) {
                        drawSemanticCard(c, w, h, prepared, card, darkTheme, anonymize, ru);
                    } else {
                        drawPoster(c, w, h, account, prepared, darkTheme, anonymize, ru);
                    }
                }
                final String safeTag = sid.replaceAll("[^a-zA-Z0-9_-]", "");
                final File out = new File(AndroidUtilities.getCacheDir(),
                    "iosgram_wrapped_" + prepared.year + "_" + (safeTag.isEmpty() ? "slide" : safeTag)
                        + "_" + (square45 ? "4x5" : "9x16") + "_" + System.currentTimeMillis() + ".png");
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, fos);
                }
                final IosgramWrappedNarrative.CardNarrative card = prepared.narrative != null
                    ? prepared.narrative.findCard(sid) : null;
                final String shareText = buildShareText(prepared, card, anonymize, ru);
                AndroidUtilities.runOnUIThread(() -> deliverFile(ctx, out, shareText, shareViaSheet, ru));
            } catch (Throwable e) {
                FileLog.e(e);
                AndroidUtilities.runOnUIThread(() ->
                    Toast.makeText(ctx, ru ? "Не удалось сохранить карточку" : "Failed to export card", Toast.LENGTH_SHORT).show());
            } finally {
                if (bmp != null && !bmp.isRecycled()) bmp.recycle();
            }
        });
    }

    // ---- Shared Festive Winter Backdrop -------------------------------------------------------

    private static void drawWinterBackdrop(Canvas c, int w, int h, int accent, boolean dark, boolean showTrees) {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        final int cTop = blend(dark ? 0xFF050D1C : 0xFFA2C4EC, accent, dark ? 0.16f : 0.12f);
        final int cMid = blend(dark ? 0xFF0D2038 : 0xFFCFE2F7, accent, dark ? 0.22f : 0.14f);
        final int cBot = blend(dark ? 0xFF16324E : 0xFFEBF3FC, accent, dark ? 0.12f : 0.08f);
        p.setShader(new LinearGradient(0, 0, 0, h, new int[]{cTop, cMid, cBot}, new float[]{0f, 0.54f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // Dual soft aurora glows
        final int ar = Color.red(accent), ag = Color.green(accent), ab = Color.blue(accent);
        p.setShader(new RadialGradient(w * 0.78f, h * 0.18f, w * 0.75f,
            Color.argb(dark ? 92 : 56, ar, ag, ab), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(new RadialGradient(w * 0.20f, h * 0.42f, w * 0.68f,
            dark ? 0x4C5C4EE6 : 0x34A7C4F8, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(new RadialGradient(w * 0.50f, h * 0.86f, w * 0.72f,
            dark ? 0x3AF5C26B : 0x40FFE5B4, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        // Subtle deterministic stars / snowflakes
        final float[][] dots = {
            {0.10f, 0.06f, 4f}, {0.26f, 0.04f, 3f}, {0.48f, 0.07f, 4.5f}, {0.68f, 0.04f, 3f}, {0.88f, 0.06f, 4f},
            {0.05f, 0.19f, 3.5f}, {0.95f, 0.22f, 3.5f}, {0.04f, 0.50f, 4f}, {0.96f, 0.48f, 3f},
            {0.07f, 0.78f, 4f}, {0.93f, 0.80f, 4.5f}, {0.16f, 0.96f, 3.5f}, {0.82f, 0.95f, 3.5f},
            {0.38f, 0.97f, 3f}, {0.62f, 0.96f, 4f}
        };
        p.setColor(dark ? 0x88FFFFFF : 0xCCFFFFFF);
        for (float[] d : dots) {
            c.drawCircle(d[0] * w, d[1] * h, d[2], p);
        }

        if (showTrees) {
            drawFirForestLayer(c, w, h, dark, false);
        }

        // Outer frosted iOS 26 glass sheet
        final int padX = 52;
        final int padY = h >= 1800 ? 68 : 50;
        final RectF frame = new RectF(padX, padY, w - padX, h - padY);
        drawGlassBox(c, frame, 58f, dark ? 0xBA0F1E30 : 0xD8FFFFFF, dark ? 0x42FFFFFF : 0xAAFFFFFF, 2.5f);

        // Soft faceted 3-tier fir forest with snow caps & fairy lights inside the lower edge of the glass frame
        if (showTrees) {
            final int sv = c.save();
            final Path fp = new Path();
            fp.addRoundRect(frame, 58f, 58f, Path.Direction.CW);
            c.clipPath(fp);
            drawFirForestLayer(c, w, h - padY, dark, true);
            c.restoreToCount(sv);
        }
    }

    private static void drawFirForestLayer(Canvas c, int w, int baseH, boolean dark, boolean inner) {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float[][] trees = inner ? new float[][]{
            {0.07f, 1.00f, 0.145f, 0.088f}, {0.17f, 1.00f, 0.110f, 0.070f},
            {0.28f, 1.01f, 0.082f, 0.056f}, {0.72f, 1.01f, 0.086f, 0.058f},
            {0.83f, 1.00f, 0.115f, 0.072f}, {0.93f, 1.00f, 0.150f, 0.090f},
            {0.50f, 1.02f, 0.064f, 0.048f}
        } : new float[][]{
            {0.03f, 1.00f, 0.22f, 0.12f}, {0.14f, 1.00f, 0.17f, 0.10f},
            {0.29f, 1.01f, 0.12f, 0.08f}, {0.71f, 1.01f, 0.13f, 0.08f},
            {0.86f, 1.00f, 0.18f, 0.10f}, {0.97f, 1.00f, 0.23f, 0.12f}
        };
        final int leftCol = dark ? (inner ? 0x5C1B4363 : 0xAA17344E) : (inner ? 0x4A7FA9D0 : 0x998EB5DC);
        final int rightCol = dark ? (inner ? 0x5C10293E : 0xAA0D2134) : (inner ? 0x4A5E89B4 : 0x996F9BC7);
        final int snowCol = dark ? (inner ? 0x52DDF0FF : 0x70DDF0FF) : (inner ? 0x8CFFFFFF : 0xB8FFFFFF);
        final int lightGold = dark ? 0xB0FFD87A : 0x99F5A623;
        final int lightIce = dark ? 0x998BE0FF : 0x883DA5FF;
        final float refH = inner ? Math.max(baseH, w * 1.15f) : baseH;
        final Path path = new Path();
        for (int ti = 0; ti < trees.length; ti++) {
            final float[] tr = trees[ti];
            final float cx = tr[0] * w;
            final float by = tr[1] * baseH;
            final float th = tr[2] * refH;
            final float tw = tr[3] * w;
            final int tiers = 3;
            for (int k = 0; k < tiers; k++) {
                final float tTop = k / (float) tiers * 0.72f;
                final float tBot = (k + 1) / (float) tiers;
                final float yTop = by - th * (1.0f - tTop);
                final float yBot = by - th * (1.0f - tBot);
                final float halfW = tw * (0.50f + 0.50f * (k + 1) / tiers);

                path.reset();
                path.moveTo(cx, yTop);
                path.lineTo(cx - halfW, yBot);
                path.lineTo(cx, yBot);
                path.close();
                p.setColor(leftCol);
                c.drawPath(path, p);

                path.reset();
                path.moveTo(cx, yTop);
                path.lineTo(cx, yBot);
                path.lineTo(cx + halfW, yBot);
                path.close();
                p.setColor(rightCol);
                c.drawPath(path, p);

                final float capH = (yBot - yTop) * 0.28f;
                final float capW = halfW * 0.30f;
                path.reset();
                path.moveTo(cx, yTop);
                path.lineTo(cx - capW, yTop + capH);
                path.lineTo(cx, yTop + capH * 0.72f);
                path.lineTo(cx + capW * 0.85f, yTop + capH);
                path.close();
                p.setColor(snowCol);
                c.drawPath(path, p);
            }
            if (inner && th > 95f) {
                p.setColor((ti % 2 == 0) ? lightGold : lightIce);
                c.drawCircle(cx - tw * 0.24f, by - th * 0.54f, 4.2f, p);
                p.setColor((ti % 2 == 0) ? lightIce : lightGold);
                c.drawCircle(cx + tw * 0.28f, by - th * 0.32f, 4.5f, p);
            }
        }
    }

    private static void drawGlassBox(Canvas c, RectF r, float radius, int fillColor, int strokeColor, float strokeW) {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path fp = new Path();
        IosShapes.continuousRoundRect(fp, r, radius);
        p.setStyle(Paint.Style.FILL);
        p.setColor(fillColor);
        c.drawPath(fp, p);
        if (strokeColor != 0 && strokeW > 0f) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(strokeW);
            p.setColor(strokeColor);
            c.drawPath(fp, p);
        }
    }

    private static int drawPill(Canvas c, String text, float x, float y, float maxW,
                                float textSize, int textColor, int bgColor, float padH, float padV) {
        if (TextUtils.isEmpty(text)) return 0;
        final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTextSize(textSize);
        tp.setTypeface(IosFonts.semibold());
        tp.setColor(textColor);
        final String ell = TextUtils.ellipsize(text, tp, Math.max(40f, maxW - padH * 2f), TextUtils.TruncateAt.END).toString();
        final float tw = tp.measureText(ell);
        final Paint.FontMetrics fm = tp.getFontMetrics();
        final float th = fm.descent - fm.ascent;
        final float bw = Math.min(maxW, tw + padH * 2f);
        final float bh = th + padV * 2f;
        drawGlassBox(c, new RectF(x, y, x + bw, y + bh), bh * 0.5f, bgColor, 0, 0f);
        c.drawText(ell, x + padH, y + padV - fm.ascent, tp);
        return Math.round(bw);
    }

    private static int drawChipWrap(Canvas c, List<String> tags, int x, int y, int maxW, int maxY,
                                    int accent, boolean dark, float textSize) {
        if (tags == null || tags.isEmpty() || y >= maxY) return 0;
        final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTextSize(textSize);
        tp.setTypeface(IosFonts.semibold());
        final Paint.FontMetrics fm = tp.getFontMetrics();
        final float padH = 22f, padV = 10f;
        final float rowH = (fm.descent - fm.ascent) + padV * 2f;
        final float gapX = 12f, gapY = 12f;
        final int bg = Color.argb(dark ? 48 : 30, Color.red(accent), Color.green(accent), Color.blue(accent));
        float cx = x, cy = y;
        if (cy + rowH > maxY) return 0;
        for (String raw : tags) {
            if (TextUtils.isEmpty(raw)) continue;
            final String s = raw.trim();
            if (s.isEmpty()) continue;
            final float bw = Math.min(maxW, tp.measureText(s) + padH * 2f);
            if (cx > x && cx + bw > x + maxW) {
                cx = x;
                cy += rowH + gapY;
                if (cy + rowH > maxY) break;
            }
            drawPill(c, s, cx, cy, maxW, textSize, accent, bg, padH, padV);
            cx += bw + gapX;
        }
        return Math.round((cy + rowH) - y);
    }

    // ---- Cover Slide Export -------------------------------------------------------------------

    private static void drawCover(Canvas c, int w, int h, IosgramWrappedCoordinator.PreparedYear prepared,
                                  boolean dark, boolean anonymize, boolean ru) {
        final boolean compact = h < 1600;
        final IosgramWrappedNarrative.WrappedNarrativeV1 nar = prepared.narrative;
        final int accent = IosgramWrappedCore.ImageRanker.ensureReadableAccent(0xFFF3CA7E, dark);
        drawWinterBackdrop(c, w, h, accent, dark, true);

        final int fg = dark ? 0xFFF8FAFC : 0xFF0F1E2C;
        final int fg2 = dark ? 0xFFD4E0EC : 0xFF3A5065;
        final int muted = dark ? 0xFF98ADC0 : 0xFF667C91;
        final int left = 108, contentW = w - 216;
        final int bottomLimit = h - (compact ? 148 : 192);
        int y = compact ? 104 : 165;

        drawPill(c, (ru ? "ИТОГИ ГОДА " : "YEAR IN REVIEW ") + prepared.year,
            left, y, contentW, compact ? 23f : 25f, accent,
            Color.argb(dark ? 52 : 34, Color.red(accent), Color.green(accent), Color.blue(accent)), 22f, 10f);
        y += compact ? 64 : 74;

        final Paint yp = new Paint(Paint.ANTI_ALIAS_FLAG);
        yp.setColor(fg);
        yp.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.HEAVY, false));
        yp.setTextSize(compact ? 118f : 178f);
        final String yrStr = String.valueOf(prepared.year);
        c.drawText(yrStr, left, y - yp.getFontMetrics().ascent * 0.85f, yp);
        y += compact ? 124 : 196;

        final String title = IosgramWrappedCore.replacePeerPlaceholders(nar != null ? nar.coverTitle : "", prepared.summary, anonymize);
        if (!title.isEmpty()) {
            y += drawWrapped(c, title, left, y, contentW, compact ? 42 : 58, accent,
                IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false), 1.10f, compact ? 2 : 3) + (compact ? 10 : 14);
        }
        final String sub = IosgramWrappedCore.replacePeerPlaceholders(nar != null ? nar.coverSubtitle : "", prepared.summary, anonymize);
        if (!sub.isEmpty()) {
            y += drawWrapped(c, sub, left, y, contentW, compact ? 26 : 34, fg2, IosFonts.medium(), 1.20f, compact ? 3 : 4) + (compact ? 18 : 28);
        }

        final List<Bitmap> photos = collectHeroPhotos(prepared, 3);
        final boolean hasHighlights = nar != null && !nar.coverHighlights.isEmpty();
        final boolean hasMood = nar != null && !nar.coverMoodWords.isEmpty();
        if (!photos.isEmpty()) {
            final int reserve = compact ? ((hasHighlights ? 210 : 0) + (hasMood ? 64 : 0)) : 0;
            final int ph = Math.min(compact ? 216 : 380, Math.max(0, bottomLimit - y - reserve - 20));
            if (ph >= 120) {
                drawPhotoStrip(c, photos, left, y, contentW, ph, 14, 26f);
                y += ph + (compact ? 20 : 30);
            }
        }

        if (hasHighlights) {
            final int tileBg = dark ? 0x1DFFFFFF : 0x7AFFFFFF;
            final int tileStroke = dark ? 0x24FFFFFF : 0x55FFFFFF;
            final int boxTop = y;
            final Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
            dp.setColor(accent);
            final float hlSize = compact ? 24f : 31f;
            final int hlGap = compact ? 12 : 16;
            final int maxAvail = bottomLimit - boxTop - (hasMood ? (compact ? 64 : 72) : 8);
            final List<String> fitLines = new ArrayList<>();
            int contentH = compact ? 20 : 26;
            for (int i = 0; i < Math.min(4, nar.coverHighlights.size()); i++) {
                final String ln = IosgramWrappedCore.replacePeerPlaceholders(nar.coverHighlights.get(i), prepared.summary, anonymize);
                final int lh = measureWrapped(ln, contentW - 84, hlSize, IosFonts.medium(), 1.18f, compact ? 2 : 3);
                if (contentH + lh + (compact ? 18 : 24) > maxAvail) break;
                fitLines.add(ln);
                contentH += lh + hlGap;
            }
            if (!fitLines.isEmpty()) {
                final int boxH = contentH - hlGap + (compact ? 20 : 26);
                final RectF boxR = new RectF(left, boxTop, left + contentW, boxTop + boxH);
                drawGlassBox(c, boxR, 28f, tileBg, tileStroke, 1.5f);
                final int sv = c.save();
                c.clipRect(boxR);
                int iy = boxTop + (compact ? 20 : 26);
                for (String ln : fitLines) {
                    c.drawCircle(left + 30, iy + (compact ? 15 : 18), compact ? 5.5f : 6.5f, dp);
                    iy += drawWrapped(c, ln, left + 52, iy, contentW - 80, hlSize, fg, IosFonts.medium(), 1.18f, compact ? 2 : 3) + hlGap;
                }
                c.restoreToCount(sv);
                y = boxTop + boxH + (compact ? 16 : 24);
            }
        }

        if (hasMood && y < bottomLimit - 44) {
            final List<String> resolved = new ArrayList<>();
            for (String w0 : nar.coverMoodWords) {
                resolved.add(IosgramWrappedCore.replacePeerPlaceholders(w0, prepared.summary, anonymize));
            }
            drawChipWrap(c, resolved, left, y, contentW, bottomLimit, accent, dark, compact ? 21f : 26f);
        }

        drawFooter(c, w, h, prepared.year, null, muted, compact, ru);
    }

    // ---- Compatibility & Quiz Slide Exports ---------------------------------------------------

    private static void drawCompat(Canvas c, int w, int h, IosgramWrappedCoordinator.PreparedYear prepared,
                                   boolean dark, boolean anonymize, boolean ru) {
        final boolean compact = h < 1600;
        final int accent = IosgramWrappedCore.ImageRanker.ensureReadableAccent(0xFFFF8A9B, dark);
        drawWinterBackdrop(c, w, h, accent, dark, true);
        final int fg = dark ? 0xFFF8FAFC : 0xFF0F1E2C;
        final int fg2 = dark ? 0xFFD4E0EC : 0xFF3A5065;
        final int muted = dark ? 0xFF98ADC0 : 0xFF667C91;
        final int left = 108, contentW = w - 216;
        final int bottomLimit = h - (compact ? 140 : 185);
        int y = compact ? 120 : 168;

        drawEyebrow(c, ru ? "СОВМЕСТИМОСТЬ" : "COMPATIBILITY", left, y, accent);
        y += 42;
        final String title = !TextUtils.isEmpty(prepared.narrative != null ? prepared.narrative.compatTitle : null)
            ? prepared.narrative.compatTitle : (ru ? "Индекс совместимости" : "Compatibility Index");
        y += drawWrapped(c, IosgramWrappedCore.replacePeerPlaceholders(title, prepared.summary, anonymize),
            left, y, contentW, compact ? 52 : 64, fg, IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false), 1.1f) + 12;
        final String sub = !TextUtils.isEmpty(prepared.narrative != null ? prepared.narrative.compatSubtitle : null)
            ? prepared.narrative.compatSubtitle : (ru ? "По взаимности, часам, регулярности и глубине диалогов" : "By reciprocity, hours, streak & depth");
        y += drawWrapped(c, IosgramWrappedCore.replacePeerPlaceholders(sub, prepared.summary, anonymize),
            left, y, contentW, compact ? 27 : 31, fg2, IosFonts.regular(), 1.22f) + 28;

        final int maxPeers = Math.min(compact ? 4 : 5, prepared.summary.peers.size());
        final int tileBg = dark ? 0x1DFFFFFF : 0x80FFFFFF;
        final int tileStroke = dark ? 0x24FFFFFF : 0x60FFFFFF;
        for (int i = 0; i < maxPeers && y < bottomLimit - 120; i++) {
            final IosgramWrappedCore.PeerSummary ps = prepared.summary.peers.get(i);
            final String nm = anonymize ? (ru ? ("Собеседник #" + (i + 1)) : ("Person #" + (i + 1))) : ps.realName;
            final int score = Math.max(1, Math.min(100, ps.compatScore > 0 ? ps.compatScore : (92 - i * 8)));
            final String verdictRaw = (prepared.narrative != null && prepared.narrative.compatVerdicts != null)
                ? prepared.narrative.compatVerdicts.get(ps.pseudoId) : "";
            final String verdict = IosgramWrappedCore.replacePeerPlaceholders(verdictRaw, prepared.summary, anonymize);
            final int vh = TextUtils.isEmpty(verdict) ? 0 : measureWrapped(verdict, contentW - 56, compact ? 22 : 25, IosFonts.regular(), 1.18f, 2);
            final int rowH = (compact ? 104 : 126) + vh;
            if (y + rowH > bottomLimit - 8) break;
            final RectF rowR = new RectF(left, y, left + contentW, y + rowH);
            drawGlassBox(c, rowR, 26f, tileBg, tileStroke, 1.5f);
            final int sv = c.save();
            c.clipRect(rowR);
            drawWrapped(c, "#" + (i + 1) + "  " + nm, left + 28, y + 20, contentW - 190, compact ? 29 : 35, fg, IosFonts.bold(), 1.1f, 1);
            final Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
            sp.setColor(accent);
            sp.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.HEAVY, false));
            sp.setTextSize(compact ? 34 : 42);
            final String scStr = score + "%";
            c.drawText(scStr, left + contentW - 28 - sp.measureText(scStr), y + 54, sp);
            drawProgressBar(c, left + 28, y + (compact ? 68 : 80), contentW - 56, 11, score / 100f, accent, dark);
            if (!TextUtils.isEmpty(verdict)) {
                drawWrapped(c, verdict, left + 28, y + (compact ? 88 : 102), contentW - 56, compact ? 22 : 25, fg2, IosFonts.regular(), 1.18f, 2);
            }
            c.restoreToCount(sv);
            y += rowH + (compact ? 14 : 18);
        }
        drawFooter(c, w, h, prepared.year, null, muted, compact, ru);
    }

    private static void drawQuiz(Canvas c, int w, int h, IosgramWrappedCoordinator.PreparedYear prepared,
                                 boolean dark, boolean anonymize, boolean ru) {
        final boolean compact = h < 1600;
        final int accent = IosgramWrappedCore.ImageRanker.ensureReadableAccent(0xFF7FD4FF, dark);
        drawWinterBackdrop(c, w, h, accent, dark, true);
        final int fg = dark ? 0xFFF8FAFC : 0xFF0F1E2C;
        final int fg2 = dark ? 0xFFD4E0EC : 0xFF3A5065;
        final int muted = dark ? 0xFF98ADC0 : 0xFF667C91;
        final int left = 108, contentW = w - 216;
        final int bottomLimit = h - (compact ? 140 : 185);
        int y = compact ? 120 : 168;

        drawEyebrow(c, ru ? "ВИКТОРИНА ГОДА" : "YEAR QUIZ", left, y, accent);
        y += 42;
        y += drawWrapped(c, ru ? ("Как хорошо ты помнишь свой " + prepared.year + "-й?") : ("How well do you know your " + prepared.year + "?"),
            left, y, contentW, compact ? 48 : 58, fg, IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false), 1.12f) + 28;

        final List<IosgramWrappedNarrative.QuizQuestionAi> qs = prepared.narrative != null ? prepared.narrative.quiz : null;
        final int tileBg = dark ? 0x1DFFFFFF : 0x80FFFFFF;
        final int tileStroke = dark ? 0x24FFFFFF : 0x60FFFFFF;
        if (qs != null && !qs.isEmpty()) {
            final int lim = Math.min(compact ? 4 : 6, qs.size());
            for (int i = 0; i < lim && y < bottomLimit - 110; i++) {
                final IosgramWrappedNarrative.QuizQuestionAi q = qs.get(i);
                final String prompt = IosgramWrappedCore.replacePeerPlaceholders(q.prompt, prepared.summary, anonymize);
                final String ans = (q.correctIndex >= 0 && q.correctIndex < q.options.size())
                    ? IosgramWrappedCore.replacePeerPlaceholders(q.options.get(q.correctIndex), prepared.summary, anonymize) : "";
                final String qStr = (i + 1) + ". " + prompt;
                final float qSz = compact ? 24f : 28f;
                final float aSz = compact ? 22f : 26f;
                final int ph = measureWrapped(qStr, contentW - 56, qSz, IosFonts.semibold(), 1.18f, 2);
                final String aStr = (ru ? "Ответ: " : "Answer: ") + ans;
                final int ah = measureWrapped(aStr, contentW - 56, aSz, IosFonts.bold(), 1.15f, 1);
                final int boxH = 20 + ph + 12 + ah + 20;
                if (y + boxH > bottomLimit - 8) break;
                final RectF qR = new RectF(left, y, left + contentW, y + boxH);
                drawGlassBox(c, qR, 24f, tileBg, tileStroke, 1.5f);
                final int sv = c.save();
                c.clipRect(qR);
                drawWrapped(c, qStr, left + 28, y + 20, contentW - 56, qSz, fg, IosFonts.semibold(), 1.18f, 2);
                drawWrapped(c, aStr, left + 28, y + 20 + ph + 12, contentW - 56, aSz, accent, IosFonts.bold(), 1.15f, 1);
                c.restoreToCount(sv);
                y += boxH + (compact ? 14 : 16);
            }
        } else {
            drawWrapped(c, ru ? "Открой итоги года, чтобы пройти викторину." : "Open Year in Review to play the quiz.",
                left, y, contentW, 30, fg2, IosFonts.regular(), 1.25f);
        }
        drawFooter(c, w, h, prepared.year, null, muted, compact, ru);
    }

    // ---- Semantic / Typology / Music / Person Card Export (Reflowed into 4:5 or 9:16) ---------

    private static void drawSemanticCard(Canvas c, int w, int h,
                                         IosgramWrappedCoordinator.PreparedYear prepared,
                                         IosgramWrappedNarrative.CardNarrative card,
                                         boolean dark, boolean anonymize, boolean ru) {
        final boolean compact = h < 1600;
        final int accent = IosgramWrappedCore.ImageRanker.ensureReadableAccent(
            IosgramWrappedCore.ImageRanker.parseHexColor(card.accentHex, 0xFF82C6FF), dark);
        drawWinterBackdrop(c, w, h, accent, dark, true);

        final int fg = dark ? 0xFFF8FAFC : 0xFF0F1E2C;
        final int fg2 = dark ? 0xFFD4E0EC : 0xFF3A5065;
        final int muted = dark ? 0xFF98ADC0 : 0xFF667C91;
        final int gold = dark ? 0xFFF5C26B : 0xFFB87914;
        final int tileBg = dark ? 0x1DFFFFFF : 0x82FFFFFF;
        final int tileStroke = dark ? 0x22FFFFFF : 0x62FFFFFF;
        final int left = 104, contentW = w - 208;
        final int bottomLimit = h - (compact ? 148 : 192);
        int y = compact ? 98 : 158;

        drawEyebrow(c, card.eyebrow.isEmpty() ? (ru ? "ИТОГИ ГОДА" : "YEAR IN REVIEW") : card.eyebrow, left, y, accent);
        y += compact ? 36 : 42;

        final String title = IosgramWrappedCore.replacePeerPlaceholders(card.title, prepared.summary, anonymize);
        y += drawWrapped(c, title, left, y, contentW, compact ? 52 : 64, fg,
            IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.BOLD, false), 1.06f, 2) + 12;

        if (!card.subtitle.isEmpty()) {
            final String sub = IosgramWrappedCore.replacePeerPlaceholders(card.subtitle, prepared.summary, anonymize);
            y += drawWrapped(c, sub, left, y, contentW, compact ? 27 : 31, fg2, IosFonts.medium(), 1.2f, 2) + 16;
        }

        // Vibe pill (wrapping up to 2 lines cleanly so it never cuts off)
        if (!TextUtils.isEmpty(card.vibe)) {
            final String rv = (ru ? "Вайб: " : "Vibe: ") + IosgramWrappedCore.replacePeerPlaceholders(card.vibe, prepared.summary, anonymize);
            final int vh = measureWrapped(rv, contentW - 44, compact ? 23 : 26, IosFonts.semibold(), 1.18f, 2);
            final int bh = vh + 22;
            drawGlassBox(c, new RectF(left, y, left + contentW, y + bh), 22f,
                Color.argb(dark ? 44 : 28, Color.red(accent), Color.green(accent), Color.blue(accent)), 0, 0f);
            drawWrapped(c, rv, left + 22, y + 11, contentW - 44, compact ? 23 : 26, accent, IosFonts.semibold(), 1.18f, 2);
            y += bh + 18;
        }

        // Determine content richness so moodboard size adapts instead of pushing content off the card
        final boolean hasDense = !card.facets.isEmpty() || !card.specificTopics.isEmpty() || !card.insideJokes.isEmpty()
            || "music_persona".equals(card.id) || "rhythm_chronotype".equals(card.id);

        // Moodboard photos
        final List<Bitmap> loaded = new ArrayList<>();
        final List<String> imgPaths = prepared.cardImagePaths.get(card.id);
        if (imgPaths != null) {
            for (String ip : imgPaths) {
                final Bitmap b = IosgramWrappedImageResolver.loadCachedBitmap(ip);
                if (b != null) loaded.add(b);
                if (loaded.size() >= 3) break;
            }
        }
        if (!loaded.isEmpty()) {
            final int wantH = compact ? (hasDense ? 168 : 270) : (hasDense ? 310 : 470);
            final int reserve = compact ? (hasDense ? 300 : 180) : 220;
            final int gridH = Math.min(wantH, Math.max(0, bottomLimit - y - reserve));
            if (gridH >= 100) {
                drawPhotoStrip(c, loaded, left, y, contentW, gridH, 14, 24f);
                y += gridH + (compact ? 16 : 22);
            }
        }

        // Music persona 2-column reflow (Top artists | Top tracks)
        if ("music_persona".equals(card.id) && (!prepared.input.topArtists.isEmpty() || !prepared.input.topTracks.isEmpty())) {
            final int gap = 16;
            final int colW = (contentW - gap) / 2;
            final int rowStep = compact ? 40 : 54;
            final int availForMusic = bottomLimit - y - (compact ? 120 : 160);
            final int maxRows = Math.max(0, Math.min(compact ? 4 : 5, (availForMusic - 54) / rowStep));
            final int boxH = 54 + maxRows * rowStep;
            if (maxRows >= 2 && y + boxH <= bottomLimit - 8) {
                final RectF lR = new RectF(left, y, left + colW, y + boxH);
                drawGlassBox(c, lR, 24f, tileBg, tileStroke, 1.5f);
                int sv = c.save();
                c.clipRect(lR);
                drawEyebrow(c, ru ? "ТОП АРТИСТОВ" : "TOP ARTISTS", left + 20, y + 34, accent);
                int ly = y + 50;
                for (int i = 0; i < Math.min(maxRows, prepared.input.topArtists.size()); i++) {
                    final IosgramWrappedCore.CountItem a = prepared.input.topArtists.get(i);
                    drawWrapped(c, "#" + (i + 1) + "  " + a.label, left + 20, ly, colW - 40, compact ? 22 : 27,
                        i == 0 ? accent : fg, i == 0 ? IosFonts.bold() : IosFonts.medium(), 1.12f, 1);
                    ly += rowStep;
                }
                c.restoreToCount(sv);
                final RectF rR = new RectF(left + colW + gap, y, left + contentW, y + boxH);
                drawGlassBox(c, rR, 24f, tileBg, tileStroke, 1.5f);
                sv = c.save();
                c.clipRect(rR);
                drawEyebrow(c, ru ? "ТОП ТРЕКОВ" : "TOP TRACKS", left + colW + gap + 20, y + 34, gold);
                int ry = y + 50;
                for (int i = 0; i < Math.min(maxRows, prepared.input.topTracks.size()); i++) {
                    final IosgramWrappedCore.CountItem t = prepared.input.topTracks.get(i);
                    final String tLbl = !TextUtils.isEmpty(t.extra) ? (t.label + " — " + t.extra) : t.label;
                    drawWrapped(c, (i + 1) + ". " + tLbl, left + colW + gap + 20, ry, colW - 40, compact ? 20 : 25,
                        fg, IosFonts.medium(), 1.12f, 1);
                    ry += rowStep;
                }
                c.restoreToCount(sv);
                y += boxH + (compact ? 14 : 20);
            }
        }

        // 24-hour rhythm mini-bars for rhythm_chronotype
        if ("rhythm_chronotype".equals(card.id) && y < bottomLimit - 220) {
            final int ch = compact ? 130 : 170;
            drawGlassBox(c, new RectF(left, y, left + contentW, y + ch), 26f, tileBg, tileStroke, 1.5f);
            int maxH = 1;
            for (int v : prepared.input.byHour) if (v > maxH) maxH = v;
            final float bw = (contentW - 60f) / 24f;
            final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
            for (int hr = 0; hr < 24; hr++) {
                final float frac = prepared.input.byHour[hr] / (float) maxH;
                final float bh = Math.max(8f, frac * (ch - 56f));
                bp.setColor(hr == prepared.input.peakHour ? gold : accent);
                bp.setAlpha(hr == prepared.input.peakHour ? 255 : Math.round(95 + 140 * frac));
                final float bx = left + 30 + hr * bw + 3;
                c.drawRoundRect(bx, y + ch - 28 - bh, bx + bw - 6, y + ch - 28, 6f, 6f, bp);
            }
            y += ch + 20;
        }

        // Body editorial copy (line count clamped to remaining height so it never clips into footer)
        final String body = IosgramWrappedCore.replacePeerPlaceholders(card.body, prepared.summary, anonymize);
        if (!body.isEmpty() && y < bottomLimit - 90) {
            final float bSize = hasDense ? (compact ? 23f : 29f) : (compact ? 28f : 34f);
            final int lineH = Math.max(24, Math.round(bSize * 1.26f));
            final boolean hasMoreBlocks = !card.facets.isEmpty() || !card.specificTopics.isEmpty() || !card.insideJokes.isEmpty();
            final int reserveAfter = (compact && hasMoreBlocks) ? 140 : 24;
            final int maxFitLines = Math.max(1, (bottomLimit - y - reserveAfter) / lineH);
            final int bMaxLines = Math.min(hasDense ? (compact ? 4 : 8) : (compact ? 8 : 12), maxFitLines);
            final int bh = measureWrapped(body, contentW, bSize, IosFonts.regular(), 1.22f, bMaxLines);
            if (y + bh <= bottomLimit - 8) {
                y += drawWrapped(c, body, left, y, contentW, bSize, fg2, IosFonts.regular(), 1.22f, bMaxLines) + (compact ? 14 : 18);
            }
        }

        // Typology facets (2-column compact glass grid!)
        if (!card.facets.isEmpty() && y < bottomLimit - 140) {
            final int gap = 14;
            final int colW = (contentW - gap) / 2;
            final int maxFacets = Math.min(compact ? 6 : 8, card.facets.size());
            final int tileH = compact ? 102 : 124;
            for (int i = 0; i < maxFacets; i += 2) {
                if (y + tileH > bottomLimit - 60) break;
                for (int k = 0; k < 2 && (i + k) < maxFacets; k++) {
                    final IosgramWrappedNarrative.FacetItem fi = card.facets.get(i + k);
                    final float fx = left + k * (colW + gap);
                    drawGlassBox(c, new RectF(fx, y, fx + colW, y + tileH), 24f, tileBg, tileStroke, 1.5f);
                    final String lbl = (TextUtils.isEmpty(fi.emoji) ? "" : (fi.emoji + " "))
                        + IosgramWrappedCore.replacePeerPlaceholders(fi.label, prepared.summary, anonymize).toUpperCase(Locale.ROOT);
                    drawWrapped(c, lbl, Math.round(fx) + 20, y + 16, colW - 40, compact ? 17 : 19, accent, IosFonts.bold(), 1.1f, 1);
                    final String val = IosgramWrappedCore.replacePeerPlaceholders(fi.value, prepared.summary, anonymize);
                    drawWrapped(c, val, Math.round(fx) + 20, y + (compact ? 42 : 48), colW - 40, compact ? 23 : 26, fg, IosFonts.bold(), 1.14f, 2);
                }
                y += tileH + gap;
            }
            y += 6;
        }

        // Specific topics & inside jokes side-by-side (2 columns!) when both exist
        final boolean hasTopics = !card.specificTopics.isEmpty();
        final boolean hasJokes = !card.insideJokes.isEmpty();
        if ((hasTopics || hasJokes) && y < bottomLimit - 120) {
            final int jokeBg = Color.argb(dark ? 44 : 26, Color.red(gold), Color.green(gold), Color.blue(gold));
            if (hasTopics && hasJokes) {
                final int gap = 16;
                final int colW = (contentW - gap) / 2;
                final int availH = Math.min(compact ? 220 : 380, bottomLimit - y - (compact ? 20 : 70));
                if (availH >= 100) {
                    final RectF lR = new RectF(left, y, left + colW, y + availH);
                    drawGlassBox(c, lR, 24f, tileBg, tileStroke, 1.5f);
                    int sv = c.save();
                    c.clipRect(lR);
                    drawEyebrow(c, ru ? "ОБСУЖДАЛИ ЧАЩЕ ВСЕГО" : "TOP TOPICS", left + 20, y + 32, accent);
                    int ty = y + 48;
                    for (String st : card.specificTopics) {
                        final String rst = IosgramWrappedCore.replacePeerPlaceholders(st, prepared.summary, anonymize);
                        final int lh = measureWrapped(rst, colW - 40, compact ? 19 : 23, IosFonts.medium(), 1.16f, 2);
                        if (ty + lh > y + availH - 14) break;
                        ty += drawWrapped(c, rst, left + 20, ty, colW - 40, compact ? 19 : 23, fg, IosFonts.medium(), 1.16f, 2) + 8;
                    }
                    c.restoreToCount(sv);
                    final int rx = left + colW + gap;
                    final RectF rR = new RectF(rx, y, rx + colW, y + availH);
                    drawGlassBox(c, rR, 24f, jokeBg, 0, 0f);
                    sv = c.save();
                    c.clipRect(rR);
                    drawEyebrow(c, ru ? "ЛОКАЛЬНЫЕ ШУТКИ" : "INSIDE JOKES", rx + 20, y + 32, gold);
                    int jy = y + 48;
                    for (String jk : card.insideJokes) {
                        final String rjk = IosgramWrappedCore.wrapQuotes(
                            IosgramWrappedCore.replacePeerPlaceholders(jk, prepared.summary, anonymize), ru);
                        final int lh = measureWrapped(rjk, colW - 40, compact ? 19 : 23, IosFonts.medium(), 1.16f, 2);
                        if (jy + lh > y + availH - 14) break;
                        jy += drawWrapped(c, rjk, rx + 20, jy, colW - 40, compact ? 19 : 23, fg, IosFonts.medium(), 1.16f, 2) + 8;
                    }
                    c.restoreToCount(sv);
                    y += availH + (compact ? 14 : 18);
                }
            } else if (hasTopics) {
                final int availH = Math.min(compact ? 185 : 280, bottomLimit - y - (compact ? 20 : 70));
                if (availH >= 96) {
                    final RectF bR = new RectF(left, y, left + contentW, y + availH);
                    drawGlassBox(c, bR, 24f, tileBg, tileStroke, 1.5f);
                    final int sv = c.save();
                    c.clipRect(bR);
                    drawEyebrow(c, "own_channel".equals(card.id) ? (ru ? "ТЕМЫ ПОСТОВ" : "POST TOPICS") : (ru ? "ТЕМЫ" : "TOPICS"), left + 24, y + 32, accent);
                    int ty = y + 48;
                    for (String st : card.specificTopics) {
                        final String rst = IosgramWrappedCore.replacePeerPlaceholders(st, prepared.summary, anonymize);
                        final int lh = measureWrapped(rst, contentW - 48, compact ? 20 : 25, IosFonts.medium(), 1.16f, 2);
                        if (ty + lh > y + availH - 14) break;
                        ty += drawWrapped(c, rst, left + 24, ty, contentW - 48, compact ? 20 : 25, fg, IosFonts.medium(), 1.16f, 2) + 8;
                    }
                    c.restoreToCount(sv);
                    y += availH + (compact ? 14 : 18);
                }
            } else {
                final int availH = Math.min(compact ? 185 : 280, bottomLimit - y - (compact ? 20 : 70));
                if (availH >= 96) {
                    final RectF bR = new RectF(left, y, left + contentW, y + availH);
                    drawGlassBox(c, bR, 24f, jokeBg, 0, 0f);
                    final int sv = c.save();
                    c.clipRect(bR);
                    drawEyebrow(c, ru ? "ЛОКАЛЬНЫЕ ШУТКИ И МЕМЫ" : "INSIDE JOKES", left + 24, y + 32, gold);
                    int jy = y + 48;
                    for (String jk : card.insideJokes) {
                        final String rjk = IosgramWrappedCore.wrapQuotes(
                            IosgramWrappedCore.replacePeerPlaceholders(jk, prepared.summary, anonymize), ru);
                        final int lh = measureWrapped(rjk, contentW - 48, compact ? 20 : 25, IosFonts.medium(), 1.16f, 2);
                        if (jy + lh > y + availH - 14) break;
                        jy += drawWrapped(c, rjk, left + 24, jy, contentW - 48, compact ? 20 : 25, fg, IosFonts.medium(), 1.16f, 2) + 8;
                    }
                    c.restoreToCount(sv);
                    y += availH + (compact ? 14 : 18);
                }
            }
        }

        // Candidate match bars (when space remains & no facets crowded the card)
        if (!card.candidates.isEmpty() && card.facets.isEmpty() && y < bottomLimit - 140) {
            for (int i = 0; i < Math.min(3, card.candidates.size()) && y < bottomLimit - 90; i++) {
                final IosgramWrappedNarrative.CandidateScore cs = card.candidates.get(i);
                final String lbl = IosgramWrappedCore.replacePeerPlaceholders(cs.label, prepared.summary, anonymize);
                drawWrapped(c, lbl, left, y, contentW - 90, compact ? 23 : 26, fg, IosFonts.medium(), 1.1f, 1);
                final Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
                sp.setColor(accent);
                sp.setTypeface(IosFonts.bold());
                sp.setTextSize(compact ? 23 : 26);
                final String scStr = cs.score + "%";
                c.drawText(scStr, left + contentW - sp.measureText(scStr), y + 24, sp);
                drawProgressBar(c, left, y + 34, contentW, 10, cs.score / 100f, accent, dark);
                y += 58;
            }
            y += 6;
        }

        // Takeaways
        final Paint dotP = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotP.setColor(accent);
        for (int i = 0; i < Math.min(compact ? 2 : 3, card.takeaways.size()); i++) {
            final String tk = IosgramWrappedCore.replacePeerPlaceholders(card.takeaways.get(i), prepared.summary, anonymize);
            final int lh = measureWrapped(tk, contentW - 30, compact ? 22 : 26, IosFonts.medium(), 1.18f, 2);
            if (y + lh > bottomLimit - 12) break;
            c.drawCircle(left + 10, y + 15, 5.5f, dotP);
            y += drawWrapped(c, tk, left + 30, y, contentW - 30, compact ? 22 : 26, fg, IosFonts.medium(), 1.18f, 2) + 10;
        }

        // Mood tags (resolved peer tokens, never {{p2}})
        if (!card.moodTags.isEmpty() && y < bottomLimit - 44) {
            final List<String> resolvedTags = new ArrayList<>();
            for (String tg : card.moodTags) {
                final String r = IosgramWrappedCore.replacePeerPlaceholders(tg, prepared.summary, anonymize);
                if (!r.isEmpty()) resolvedTags.add(r);
            }
            drawChipWrap(c, resolvedTags, left, y + 4, contentW, bottomLimit, accent, dark, compact ? 20f : 24f);
        }

        drawFooter(c, w, h, prepared.year, card.palette, muted, compact, ru);
    }

    // ---- Redesigned Final Poster Slide (Wrapped Aesthetic) ------------------------------------

    private static void drawPoster(Canvas c, int w, int h, int account,
                                   IosgramWrappedCoordinator.PreparedYear prepared,
                                   boolean dark, boolean anonymize, boolean ru) {
        final boolean compact = h < 1600;
        final IosgramWrappedNarrative.WrappedNarrativeV1 nar = prepared.narrative;
        final IosgramWrappedNarrative.CardNarrative aesCard = nar != null ? nar.findCard("aesthetic_core") : null;
        final IosgramWrappedNarrative.CardNarrative decCard = nar != null ? nar.findCard("decade") : null;
        final IosgramWrappedNarrative.CardNarrative movieCard = nar != null ? nar.findCard("ny_movie_vibe") : null;
        final IosgramWrappedNarrative.CardNarrative cultureCard = nar != null ? nar.findCard("ny_world_culture") : null;

        final int gold = dark ? 0xFFF5C26B : 0xFFB87914;
        final int ice = dark ? 0xFF7FD4FF : 0xFF0A66C2;
        final int mint = dark ? 0xFF7EE2B8 : 0xFF0E7A53;
        final int accent = IosgramWrappedCore.ImageRanker.ensureReadableAccent(
            aesCard != null ? IosgramWrappedCore.ImageRanker.parseHexColor(aesCard.accentHex, 0xFFF5C26B) : 0xFFF5C26B,
            dark);
        drawWinterBackdrop(c, w, h, accent, dark, true);

        final int fg = dark ? 0xFFF8FAFC : 0xFF0F1E2C;
        final int fg2 = dark ? 0xFFD4E0EC : 0xFF3A5065;
        final int muted = dark ? 0xFF98ADC0 : 0xFF667C91;
        final int tileBg = dark ? 0x1EFFFFFF : 0x86FFFFFF;
        final int tileStroke = dark ? 0x26FFFFFF : 0x66FFFFFF;
        final int left = compact ? 88 : 104, contentW = w - left * 2;
        final int bottomLimit = h - (compact ? 132 : 184);
        final NumberFormat nf = NumberFormat.getIntegerInstance(ru ? new Locale("ru") : Locale.US);
        final IosgramWrappedCore.SummaryInput in = prepared.input;
        int y = compact ? 92 : 146;

        // Top eyebrow + year badge header
        final String headline = (nar != null && !TextUtils.isEmpty(nar.posterHeadline))
            ? nar.posterHeadline.toUpperCase(Locale.ROOT)
            : ((ru ? "ИТОГИ ГОДА " : "YEAR IN REVIEW ") + prepared.year);
        drawEyebrow(c, headline, left, y + 12, accent);
        y += compact ? 24 : 36;

        // Big rounded year + right-side aesthetic/era tag block
        final Paint yp = new Paint(Paint.ANTI_ALIAS_FLAG);
        yp.setColor(fg);
        yp.setTypeface(IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.HEAVY, false));
        yp.setTextSize(compact ? 102f : 148f);
        final String yrStr = String.valueOf(prepared.year);
        final float yrW = yp.measureText(yrStr);
        c.drawText(yrStr, left, y - yp.getFontMetrics().ascent * 0.86f, yp);

        final int rx = left + Math.round(yrW) + 24;
        final int rw = Math.max(160, left + contentW - rx);
        int ry = y + (compact ? 8 : 24);
        final String aesTitle = aesCard != null ? aesCard.title : (nar != null ? nar.coverTagline : "");
        if (!TextUtils.isEmpty(aesTitle)) {
            ry += drawWrapped(c, aesTitle, rx, ry, rw, compact ? 26 : 36, accent, IosFonts.bold(), 1.10f, 2) + 4;
        }
        if (decCard != null && !TextUtils.isEmpty(decCard.title)) {
            ry += drawWrapped(c, (ru ? "Эпоха: " : "Era: ") + decCard.title, rx, ry, rw, compact ? 20 : 26, fg2, IosFonts.medium(), 1.14f, 1);
        }
        y = Math.max(y + (compact ? 106 : 162), ry + (compact ? 12 : 16));

        // 3-photo festive hero strip
        final List<Bitmap> photos = collectHeroPhotos(prepared, 3);
        if (!photos.isEmpty()) {
            final int ph = compact ? 220 : 310;
            drawPhotoStrip(c, photos, left, y, contentW, ph, 14, 24f);
            y += ph + (compact ? 20 : 28);
        }

        // 4 KPI glass tiles in 1 row (Messages | Words | Days | Peak)
        final int kGap = 14;
        final int kW = (contentW - kGap * 3) / 4;
        final int kH = compact ? 116 : 138;
        final String[][] kpis = {
            {shortNum(in.sentMessages), ru ? "Сообщений" : "Messages", String.valueOf(gold)},
            {shortNum(in.wordsWritten), ru ? "Слов" : "Words", String.valueOf(mint)},
            {in.activeDays + "", ru ? ("Дней, 🔥" + in.longestStreak) : ("Days, 🔥" + in.longestStreak), String.valueOf(ice)},
            {String.format(Locale.US, "%02d:00", in.peakHour), (ru ? "Пик: " : "Peak: ") + prepared.summary.activityIndex + "/100", String.valueOf(accent)}
        };
        for (int i = 0; i < 4; i++) {
            final float kx = left + i * (kW + kGap);
            drawGlassBox(c, new RectF(kx, y, kx + kW, y + kH), 26f, tileBg, tileStroke, 1.5f);
            final int kc = Integer.parseInt(kpis[i][2]);
            drawCenteredText(c, kpis[i][0], kx + kW * 0.5f, y + (compact ? 52 : 72), kW - 16,
                compact ? 36 : 48, kc, IosFonts.get(IosFonts.Design.ROUNDED, IosFonts.Weight.HEAVY, false));
            drawCenteredText(c, kpis[i][1], kx + kW * 0.5f, y + (compact ? 82 : 112), kW - 12,
                compact ? 16 : 20, fg2, IosFonts.semibold());
        }
        y += kH + (compact ? 18 : 24);

        // 2x2 Highlights matrix: Top Person | Top Artist | Holiday Movie / Topic | World NY Culture / Calls
        final List<String[]> highlights = new ArrayList<>();
        if (!prepared.summary.peers.isEmpty()) {
            final String nm = anonymize ? (ru ? "Собеседник #1" : "Person #1") : prepared.summary.peers.get(0).realName;
            highlights.add(new String[]{ru ? "ГЛАВНЫЙ ДИАЛОГ" : "TOP PERSON", nm,
                prepared.summary.peers.get(0).activeDays + (ru ? " дн. вместе" : " days"), String.valueOf(accent)});
        }
        if (!in.topArtists.isEmpty()) {
            final String tr = !in.topTracks.isEmpty() ? in.topTracks.get(0).label : "";
            highlights.add(new String[]{ru ? "ГЛАВНЫЙ АРТИСТ" : "TOP ARTIST", in.topArtists.get(0).label, tr, String.valueOf(gold)});
        }
        if (movieCard != null && !TextUtils.isEmpty(movieCard.title)) {
            highlights.add(new String[]{ru ? "НОВОГОДНИЙ ФИЛЬМ" : "HOLIDAY MOVIE", movieCard.title, "", String.valueOf(ice)});
        } else if (!in.globalTopics.isEmpty()) {
            final String tid = IosgramWrappedCore.SummaryBuilder.sortMapDesc(in.globalTopics).get(0).getKey();
            highlights.add(new String[]{ru ? "ГЛАВНАЯ ТЕМА" : "TOP TOPIC",
                IosgramWrappedCore.SummaryBuilder.topicTitleWithKeywords(tid, in, ru), "", String.valueOf(ice)});
        }
        if (cultureCard != null && !TextUtils.isEmpty(cultureCard.title)) {
            highlights.add(new String[]{ru ? "КУЛЬТУРА НОВОГО ГОДА" : "NY CULTURE", cultureCard.title, "", String.valueOf(mint)});
        } else if (in.callsCount > 0) {
            highlights.add(new String[]{ru ? "ЗВОНКИ" : "CALLS",
                in.callsCount + (in.callMinutes > 0 ? (" (" + nf.format(in.callMinutes) + (ru ? " мин" : " min") + ")") : ""),
                "", String.valueOf(mint)});
        } else {
            highlights.add(new String[]{ru ? "ДИАЛОГОВ" : "DIALOGS", nf.format(in.totalDialogs), "", String.valueOf(mint)});
        }

        final int hGap = 16;
        final int hW = (contentW - hGap) / 2;
        final int hH = compact ? 120 : 142;
        for (int i = 0; i < Math.min(4, highlights.size()); i += 2) {
            if (y + hH > bottomLimit - 8) break;
            for (int k = 0; k < 2 && (i + k) < highlights.size(); k++) {
                final String[] hi = highlights.get(i + k);
                final float hx = left + k * (hW + hGap);
                final RectF hR = new RectF(hx, y, hx + hW, y + hH);
                drawGlassBox(c, hR, 24f, tileBg, tileStroke, 1.5f);
                final int sv = c.save();
                c.clipRect(hR);
                final int hc = Integer.parseInt(hi[3]);
                drawWrapped(c, hi[0], Math.round(hx) + 20, y + (compact ? 14 : 18), hW - 40, compact ? 16 : 19, hc, IosFonts.bold(), 1.1f, 1);
                drawWrapped(c, hi[1], Math.round(hx) + 20, y + (compact ? 38 : 50), hW - 40, compact ? 23 : 31, fg, IosFonts.bold(), 1.10f, hi[2].isEmpty() ? 2 : 1);
                if (!hi[2].isEmpty()) {
                    drawWrapped(c, hi[2], Math.round(hx) + 20, y + (compact ? 70 : 94), hW - 40, compact ? 18 : 23, muted, IosFonts.medium(), 1.1f, 1);
                }
                c.restoreToCount(sv);
            }
            y += hH + hGap;
        }
        y += 2;

        // Quote of the year (or posterQuote) in tinted glass card
        String quoteText = "";
        String quoteLabel = ru ? "ФРАЗА ГОДА" : "QUOTE OF THE YEAR";
        try {
            final List<IosgramWrappedV3Store.UserQuote> qs = IosgramWrappedV3Store.getInstance(account).loadUserQuotes(prepared.year);
            if (!qs.isEmpty() && !TextUtils.isEmpty(qs.get(0).text)) {
                quoteText = IosgramWrappedCore.wrapQuotes(qs.get(0).text, ru);
            }
        } catch (Throwable ignore) {}
        if (quoteText.isEmpty() && nar != null && !TextUtils.isEmpty(nar.posterQuote)) {
            quoteLabel = ru ? "ИТОГОВАЯ СТРОЧКА" : "SIGNATURE LINE";
            quoteText = IosgramWrappedCore.wrapQuotes(
                IosgramWrappedCore.replacePeerPlaceholders(nar.posterQuote, prepared.summary, anonymize), ru);
        }
        if (!quoteText.isEmpty()) {
            final int qSize = compact ? 25 : 30;
            final int qTextH = measureWrapped(quoteText, contentW - 56, qSize, IosFonts.bold(), 1.18f, compact ? 2 : 3);
            final int qH = qTextH + (compact ? 64 : 78);
            if (y + qH <= bottomLimit - 8) {
                final int qBg = Color.argb(dark ? 48 : 28, Color.red(accent), Color.green(accent), Color.blue(accent));
                final RectF qR = new RectF(left, y, left + contentW, y + qH);
                drawGlassBox(c, qR, 26f, qBg,
                    Color.argb(dark ? 70 : 48, Color.red(accent), Color.green(accent), Color.blue(accent)), 1.5f);
                final int sv = c.save();
                c.clipRect(qR);
                drawEyebrow(c, quoteLabel, left + 26, y + (compact ? 32 : 42), accent);
                drawWrapped(c, quoteText, left + 26, y + (compact ? 42 : 56), contentW - 52, qSize, fg, IosFonts.bold(), 1.18f, compact ? 2 : 3);
                c.restoreToCount(sv);
                y += qH + (compact ? 14 : 22);
            }
        }

        // Top emoji medallions row (when space remains)
        if (!in.topEmoji.isEmpty()) {
            final int eH = compact ? 84 : 96;
            if (y + eH <= bottomLimit - 8) {
                final int cnt = Math.min(5, in.topEmoji.size());
                final int eGap = 14;
                final int eW = (contentW - eGap * (cnt - 1)) / cnt;
                for (int i = 0; i < cnt; i++) {
                    final IosgramWrappedCore.CountItem em = in.topEmoji.get(i);
                    final float ex = left + i * (eW + eGap);
                    drawGlassBox(c, new RectF(ex, y, ex + eW, y + eH), 22f, tileBg, tileStroke, 1.5f);
                    drawCenteredText(c, em.label, ex + eW * 0.5f, y + (compact ? 45 : 52), eW - 10,
                        compact ? 32 : 38, fg, IosFonts.regular());
                    drawCenteredText(c, "×" + shortNum(em.count), ex + eW * 0.5f, y + (compact ? 70 : 80), eW - 10,
                        compact ? 17 : 20, muted, IosFonts.semibold());
                }
                y += eH + (compact ? 18 : 14);
            }
        }

        // Outro + mood words (also shown on 4:5 when space fits)
        if (nar != null && !TextUtils.isEmpty(nar.posterOutro) && y < bottomLimit - (compact ? 58 : 90)) {
            final String outro = IosgramWrappedCore.replacePeerPlaceholders(nar.posterOutro, prepared.summary, anonymize);
            y += drawWrapped(c, outro, left, y, contentW, compact ? 22 : 26, fg2, IosFonts.regular(), 1.22f, compact ? 2 : 3) + (compact ? 14 : 16);
        }
        if (nar != null && !nar.coverMoodWords.isEmpty() && y < bottomLimit - 38) {
            final List<String> resolved = new ArrayList<>();
            for (String mw : nar.coverMoodWords) {
                resolved.add(IosgramWrappedCore.replacePeerPlaceholders(mw, prepared.summary, anonymize));
            }
            drawChipWrap(c, resolved, left, y, contentW, bottomLimit, accent, dark, compact ? 21f : 23f);
        }

        drawFooter(c, w, h, prepared.year, aesCard != null ? aesCard.palette : null, muted, compact, ru);
    }

    // ---- Drawing Utilities --------------------------------------------------------------------

    private static List<Bitmap> collectHeroPhotos(IosgramWrappedCoordinator.PreparedYear prepared, int limit) {
        final List<Bitmap> photos = new ArrayList<>();
        final String[] order = {"ny_movie_vibe", "aesthetic_core", "ny_world_culture", "decade", "culture_shelf", "life_seasons"};
        for (String cid : order) {
            final List<String> ips = prepared.cardImagePaths.get(cid);
            if (ips == null) continue;
            for (String ip : ips) {
                final Bitmap b = IosgramWrappedImageResolver.loadCachedBitmap(ip);
                if (b != null) photos.add(b);
                if (photos.size() >= limit) return photos;
            }
        }
        return photos;
    }

    private static void drawPhotoStrip(Canvas c, List<Bitmap> photos, int x, int y, int w, int h, int gap, float radius) {
        if (photos.size() == 1) {
            drawRoundedBitmap(c, photos.get(0), new RectF(x, y, x + w, y + h), radius);
        } else if (photos.size() == 2) {
            final float cw = (w - gap) * 0.5f;
            drawRoundedBitmap(c, photos.get(0), new RectF(x, y, x + cw, y + h), radius);
            drawRoundedBitmap(c, photos.get(1), new RectF(x + cw + gap, y, x + w, y + h), radius);
        } else {
            final float cw = (w - gap * 2f) / 3f;
            for (int i = 0; i < 3; i++) {
                drawRoundedBitmap(c, photos.get(i), new RectF(x + i * (cw + gap), y, x + i * (cw + gap) + cw, y + h), radius);
            }
        }
    }

    private static void drawProgressBar(Canvas c, float x, float y, float w, float h, float frac, int accent, boolean dark) {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(dark ? 0x24FFFFFF : 0x1E0F1E2C);
        c.drawRoundRect(x, y, x + w, y + h, h * 0.5f, h * 0.5f, p);
        p.setColor(accent);
        final float fw = Math.max(h, w * Math.max(0f, Math.min(1f, frac)));
        c.drawRoundRect(x, y, x + fw, y + h, h * 0.5f, h * 0.5f, p);
    }

    private static void drawEyebrow(Canvas c, String text, int x, int baselineY, int color) {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setTypeface(IosFonts.bold());
        p.setTextSize(22f);
        p.setLetterSpacing(0.08f);
        c.drawText(text.toUpperCase(Locale.ROOT), x, baselineY, p);
    }

    private static void drawCenteredText(Canvas c, String text, float cx, float baselineY, float maxW,
                                         float sizePx, int color, Typeface tf) {
        final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(color);
        tp.setTextSize(sizePx);
        tp.setTypeface(tf);
        final String ell = TextUtils.ellipsize(text, tp, Math.max(20f, maxW), TextUtils.TruncateAt.END).toString();
        c.drawText(ell, cx - tp.measureText(ell) * 0.5f, baselineY, tp);
    }

    private static void drawFooter(Canvas c, int w, int h, int year, List<String> palette, int muted, boolean compact, boolean ru) {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float cy = h - (compact ? 84f : 122f);
        if (palette != null && !palette.isEmpty()) {
            float dx = 118;
            for (int i = 0; i < Math.min(5, palette.size()); i++) {
                p.setColor(IosgramWrappedCore.ImageRanker.parseHexColor(palette.get(i), 0xFF82C6FF));
                c.drawCircle(dx, cy, 11f, p);
                dx += 32f;
            }
        }
        p.setColor(muted);
        p.setTypeface(IosFonts.semibold());
        p.setTextSize(23f);
        final String label = (ru ? "Итоги года " : "Year in Review ") + year;
        c.drawText(label, w - 104 - p.measureText(label), cy + 8f, p);
    }

    private static StaticLayout buildLayout(String text, int width, float sizePx, int color,
                                            Typeface tf, float mult, int maxLines) {
        final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(color);
        tp.setTextSize(sizePx);
        tp.setTypeface(tf);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            final StaticLayout.Builder b = StaticLayout.Builder.obtain(text, 0, text.length(), tp, Math.max(10, width))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, mult);
            if (maxLines > 0) {
                b.setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END);
            }
            return b.build();
        }
        //noinspection deprecation
        return new StaticLayout(text, tp, Math.max(10, width), Layout.Alignment.ALIGN_NORMAL, mult, 0f, false);
    }

    private static int drawWrapped(Canvas c, String text, int x, int y, int width, float sizePx,
                                   int color, Typeface tf, float mult) {
        return drawWrapped(c, text, x, y, width, sizePx, color, tf, mult, 0);
    }

    private static int drawWrapped(Canvas c, String text, int x, int y, int width, float sizePx,
                                   int color, Typeface tf, float mult, int maxLines) {
        if (TextUtils.isEmpty(text)) return 0;
        final StaticLayout sl = buildLayout(text, width, sizePx, color, tf, mult, maxLines);
        c.save();
        c.translate(x, y);
        sl.draw(c);
        c.restore();
        return sl.getHeight();
    }

    private static int measureWrapped(String text, int width, float sizePx, Typeface tf, float mult) {
        return measureWrapped(text, width, sizePx, tf, mult, 0);
    }

    private static int measureWrapped(String text, int width, float sizePx, Typeface tf, float mult, int maxLines) {
        if (TextUtils.isEmpty(text)) return 0;
        return buildLayout(text, width, sizePx, Color.WHITE, tf, mult, maxLines).getHeight();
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

    private static String shortNum(long n) {
        if (n >= 1_000_000L) return String.format(Locale.US, "%.1fM", n / 1_000_000.0);
        if (n >= 10_000L) return String.format(Locale.US, "%.1fK", n / 1_000.0);
        if (n >= 1_000L) return String.format(Locale.US, "%.1fK", n / 1_000.0);
        return String.valueOf(n);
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
        final String prefix = (ru ? "Итоги года " : "Year in Review ") + prepared.year;
        if (card != null) {
            return prefix + " — "
                + IosgramWrappedCore.replacePeerPlaceholders(card.title, prepared.summary, anonymize)
                + "\n" + IosgramWrappedCore.replacePeerPlaceholders(card.subtitle, prepared.summary, anonymize);
        }
        final String pq = prepared.narrative != null
            ? IosgramWrappedCore.replacePeerPlaceholders(prepared.narrative.posterQuote, prepared.summary, anonymize) : "";
        return prefix + (pq.isEmpty() ? "" : (" — " + pq));
    }

    private static int blend(int a, int b, float t) {
        final float it = 1f - t;
        return Color.argb(255,
            Math.round(Color.red(a) * it + Color.red(b) * t),
            Math.round(Color.green(a) * it + Color.green(b) * t),
            Math.round(Color.blue(a) * it + Color.blue(b) * t));
    }
}
