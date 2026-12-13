package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ios.IosFonts;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Random;

/** Single deterministic scene renderer for live Atlas, 9:16 / 4:5 PNG and Musical Reel. */
public final class IosgramWrappedCanvas {
    private static final float VW = 1080f;
    private static final int WHITE = Color.WHITE;
    private static final int SECONDARY = 0xCCFFFFFF;
    private static final int MUTED = 0x99FFFFFF;

    public interface AssetProvider {
        Bitmap bitmap(IosgramWrappedDeck.Slide slide);
        IosgramWrappedVisuals.Asset asset(IosgramWrappedDeck.Slide slide);
    }

    public static final class State {
        public int index, total = 1;
        public float progress;
        public long timeMs;
        public float fontScale = 1f;
        public boolean export;
        public float topInset, bottomInset;
        public Bitmap photo;
        public IosgramWrappedVisuals.Asset asset;
        public AssetProvider provider;

        public Bitmap photoFor(IosgramWrappedDeck.Slide slide) { return photo != null ? photo : provider != null ? provider.bitmap(slide) : null; }
        public IosgramWrappedVisuals.Asset assetFor(IosgramWrappedDeck.Slide slide) { return asset != null ? asset : provider != null ? provider.asset(slide) : null; }
    }

    public static final class PngResult {
        public final File image;
        public final File credits;
        PngResult(File image, File credits) { this.image = image; this.credits = credits; }
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private Bitmap atlasCache;
    private String atlasCacheKey = "";

    /** Canvas may have any aspect ratio. Layout uses a 1080-wide editorial coordinate system and a fluid height. */
    public void render(Canvas canvas, IosgramWrappedDeck.Slide slide, State state, int width, int height) {
        if (canvas == null || slide == null || width <= 0 || height <= 0) return;
        if (state == null) state = new State();
        float scale = width / VW;
        float h = height / scale;
        canvas.save();
        canvas.scale(scale, scale);
        canvas.clipRect(0, 0, VW, h);
        drawBackground(canvas, slide, state, VW, h);
        float contentH = Math.max(900f, h - Math.max(0, state.topInset) - Math.max(0, state.bottomInset));
        canvas.save();
        canvas.translate(0, Math.max(0, state.topInset));
        canvas.clipRect(0, 0, VW, contentH);
        if (slide.kind == IosgramWrappedDeck.Kind.VIBE) drawVibe(canvas, slide, state, contentH);
        else if (slide.kind == IosgramWrappedDeck.Kind.COVER || slide.kind == IosgramWrappedDeck.Kind.CHANNEL_COVER
            || slide.kind == IosgramWrappedDeck.Kind.FINALE || slide.kind == IosgramWrappedDeck.Kind.CHANNEL_FINALE) {
            drawCoverOrFinale(canvas, slide, state, contentH);
        } else if (slide.kind == IosgramWrappedDeck.Kind.DUET) drawDuet(canvas, slide, state, contentH);
        else drawStandard(canvas, slide, state, contentH);
        drawChrome(canvas, slide, state, contentH);
        canvas.restore();
        canvas.restore();
    }

    private void drawBackground(Canvas c, IosgramWrappedDeck.Slide s, State st, float w, float h) {
        Bitmap photo = st.photoFor(s);
        if (photo != null && !photo.isRecycled()) {
            paint.setShader(null); paint.setColor(s.palette[0]); c.drawRect(0, 0, w, h, paint);
            float base = Math.max(w / photo.getWidth(), h / photo.getHeight());
            float zoom = st.export ? 1.02f : 1.015f + 0.035f * clamp01(st.progress);
            float drift = st.export ? 0 : (st.progress - 0.5f) * 18f;
            Matrix m = new Matrix();
            m.setScale(base * zoom, base * zoom);
            float drawW = photo.getWidth() * base * zoom, drawH = photo.getHeight() * base * zoom;
            m.postTranslate((w - drawW) * 0.5f + drift, (h - drawH) * 0.43f);
            paint.setAlpha(255);
            c.drawBitmap(photo, m, paint);
            paint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{withAlpha(s.palette[0], 175), 0x6607131F, 0xB8071220, 0xF2050D18},
                new float[]{0f, 0.28f, 0.64f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(new RadialGradient(w * 0.78f, h * 0.18f, w * 0.55f,
                withAlpha(s.palette[1], 95), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h * 0.7f, paint);
            paint.setShader(null);
            return;
        }
        int cacheW = 540;
        int cacheH = Math.max(600, Math.round(h * cacheW / w));
        String key = s.id + ":" + cacheW + "x" + cacheH + ":" + java.util.Arrays.toString(s.palette);
        if (!key.equals(atlasCacheKey) || atlasCache == null || atlasCache.isRecycled()) {
            if (atlasCache != null) atlasCache.recycle();
            atlasCache = Bitmap.createBitmap(cacheW, cacheH, Bitmap.Config.ARGB_8888);
            Canvas bc = new Canvas(atlasCache);
            bc.scale(cacheW / w, cacheW / w);
            paintProceduralAtlas(bc, s, w, h);
            atlasCacheKey = key;
        }
        paint.setShader(null); paint.setAlpha(255);
        c.drawBitmap(atlasCache, null, new RectF(0, 0, w, h), paint);
        // Fine moving caustic stays lightweight in live and makes Reel crystals breathe.
        if (!st.export) {
            float cx = w * (0.18f + 0.64f * (0.5f + 0.5f * (float) Math.sin(st.timeMs / 5200.0)));
            paint.setShader(new RadialGradient(cx, h * 0.42f, w * 0.5f,
                withAlpha(s.palette[1], 22), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
        }
    }

    private void paintProceduralAtlas(Canvas c, IosgramWrappedDeck.Slide s, float w, float h) {
        int dark = blend(s.palette[0], 0xFF030812, 0.46f);
        paint.setShader(new LinearGradient(0, 0, w * 0.8f, h,
            new int[]{dark, s.palette[0], blend(s.palette[0], 0xFF02060E, 0.62f)}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(new RadialGradient(w * 0.78f, h * 0.15f, w * 0.72f,
            withAlpha(s.palette[1], 145), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(new RadialGradient(w * 0.1f, h * 0.72f, w * 0.7f,
            withAlpha(s.palette[2], 82), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        Random random = new Random(stableSeed(s.id));
        // Broad out-of-focus light shafts.
        for (int i = 0; i < 7; i++) {
            float x = random.nextFloat() * w, y = random.nextFloat() * h;
            float radius = w * (0.16f + random.nextFloat() * 0.32f);
            paint.setColor(withAlpha(i % 2 == 0 ? s.palette[1] : s.palette[2], 24 + random.nextInt(28)));
            paint.setMaskFilter(new BlurMaskFilter(45f + random.nextFloat() * 45f, BlurMaskFilter.Blur.NORMAL));
            c.drawCircle(x, y, radius, paint);
        }
        paint.setMaskFilter(null);
        // Crystalline facets: unique geometry from slide seed, never an archetype lookup.
        for (int i = 0; i < 18; i++) {
            float cx = random.nextFloat() * w * 1.25f - w * 0.12f;
            float cy = random.nextFloat() * h;
            float rw = w * (0.10f + random.nextFloat() * 0.34f);
            float rh = rw * (1.0f + random.nextFloat() * 1.8f);
            path.reset();
            path.moveTo(cx, cy - rh);
            path.lineTo(cx + rw, cy - rh * 0.12f);
            path.lineTo(cx + rw * 0.25f, cy + rh);
            path.lineTo(cx - rw * 0.8f, cy + rh * 0.25f);
            path.close();
            int color = i % 3 == 0 ? s.palette[2] : (i % 2 == 0 ? s.palette[1] : Color.WHITE);
            paint.setShader(new LinearGradient(cx - rw, cy - rh, cx + rw, cy + rh,
                withAlpha(color, 10 + random.nextInt(20)), withAlpha(color, 42 + random.nextInt(34)), Shader.TileMode.CLAMP));
            c.drawPath(path, paint);
            stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeWidth(1.2f); stroke.setColor(withAlpha(Color.WHITE, 24));
            c.drawPath(path, stroke);
        }
        paint.setShader(null);
        // Sparse editorial star points.
        for (int i = 0; i < 48; i++) {
            float x = random.nextFloat() * w, y = random.nextFloat() * h;
            paint.setColor(withAlpha(Color.WHITE, 18 + random.nextInt(60)));
            c.drawCircle(x, y, 0.8f + random.nextFloat() * 1.8f, paint);
        }
    }

    private void drawChrome(Canvas c, IosgramWrappedDeck.Slide s, State st, float h) {
        TextPaint label = text(25, IosFonts.Weight.SEMIBOLD, WHITE, st.fontScale);
        label.setLetterSpacing(0.12f);
        c.drawText("iOSgram  /  " + (s.ai ? "AI ATLAS" : "CRYSTALLINE ATLAS"), 62, 82, label);
        if (st.total > 1) {
            TextPaint count = text(25, IosFonts.Weight.MEDIUM, SECONDARY, st.fontScale);
            String value = String.format(Locale.US, "%02d / %02d", st.index + 1, st.total);
            c.drawText(value, VW - 62 - count.measureText(value), 82, count);
        }
        float progressY = 112;
        paint.setColor(0x26FFFFFF); c.drawRoundRect(new RectF(62, progressY, VW - 62, progressY + 4), 2, 2, paint);
        if (st.total > 1) {
            float fraction = (st.index + clamp01(st.progress)) / st.total;
            paint.setColor(withAlpha(s.palette[2], 235));
            c.drawRoundRect(new RectF(62, progressY, 62 + (VW - 124) * clamp01(fraction), progressY + 4), 2, 2, paint);
        }
        IosgramWrappedVisuals.Asset asset = st.assetFor(s);
        TextPaint foot = text(asset != null && st.export ? 19 : 21, IosFonts.Weight.REGULAR, MUTED, st.fontScale);
        String credit = asset != null ? asset.compactCredit() + (st.export && !"local".equals(asset.provider) ? " · Openverse" : "")
            : (st.export ? "iOSgram • Crystalline Atlas" : "");
        if (!TextUtils.isEmpty(credit)) drawFittedLine(c, credit, 62, h - 46, VW - 124, foot, 17f * st.fontScale);
    }

    private void drawCoverOrFinale(Canvas c, IosgramWrappedDeck.Slide s, State st, float h) {
        boolean finale = s.kind == IosgramWrappedDeck.Kind.FINALE || s.kind == IosgramWrappedDeck.Kind.CHANNEL_FINALE;
        float crystalY = finale ? h * 0.27f : h * 0.38f;
        drawCrystal(c, VW * 0.5f, crystalY, Math.min(250f, h * 0.15f), s, st.timeMs);
        drawEyebrow(c, s.eyebrow, 62, 172, st);
        if (finale) {
            float y = h * 0.43f;
            y += drawAdaptiveText(c, s.title, 62, y, VW - 124, 82, 52, 220, IosFonts.Weight.BOLD, WHITE, st.fontScale, Layout.Alignment.ALIGN_CENTER);
            y += 30;
            y = drawMetrics(c, s, y, Math.min(330f, h * 0.25f), st);
            if (!TextUtils.isEmpty(s.copy) && y < h - 190) drawCopyPanel(c, s.copy, 62, h - 235, VW - 124, 150, st);
        } else {
            float titleSize = s.title.matches("\\d{4}") ? 228 : 88;
            float titleY = crystalY + Math.min(250f, h * 0.15f) + (titleSize > 150 ? 18 : 58);
            float titleH = drawAdaptiveText(c, s.title, 62, titleY, VW - 124, titleSize, 62, titleSize > 150 ? 250 : 190,
                IosFonts.Weight.HEAVY, WHITE, st.fontScale, Layout.Alignment.ALIGN_CENTER);
            float heroY = titleY + titleH + 16;
            if (!TextUtils.isEmpty(s.hero)) {
                TextPaint hero = text(38, IosFonts.Weight.MEDIUM, s.palette[2], st.fontScale);
                hero.setTextAlign(Paint.Align.CENTER);
                String line = s.hero + (TextUtils.isEmpty(s.heroLabel) ? "" : "  ·  " + s.heroLabel);
                drawFittedLine(c, line, 100, heroY + 42, VW - 200, hero, 27f * st.fontScale);
                hero.setTextAlign(Paint.Align.LEFT);
            }
            float panelH = Math.min(230f, h * 0.19f);
            float panelY = h - panelH - 128;
            glass(c, 62, panelY, VW - 124, panelH, 42, s.palette[1]);
            float used = drawAdaptiveText(c, s.subtitle, 100, panelY + 34, VW - 200, 44, 32, panelH - 70,
                IosFonts.Weight.MEDIUM, WHITE, st.fontScale, Layout.Alignment.ALIGN_CENTER);
            if (!s.chips.isEmpty() && used + 80 < panelH) {
                drawCenteredChips(c, s, panelY + 46 + used, VW - 190, st);
            }
        }
    }

    private void drawVibe(Canvas c, IosgramWrappedDeck.Slide s, State st, float h) {
        TextPaint badge = text(24, IosFonts.Weight.SEMIBOLD, WHITE, st.fontScale);
        badge.setLetterSpacing(0.09f);
        glass(c, 62, 158, Math.min(VW - 124, badge.measureText(s.eyebrow) + 54), 54, 27, s.palette[1]);
        c.drawText(s.eyebrow, 88, 194, badge);

        float available = Math.min(h * 0.55f, 850f);
        float panelY = h - available - 112;
        glass(c, 48, panelY, VW - 96, available, 48, s.palette[1]);
        float innerY = panelY + 48;
        float copyReserve = TextUtils.isEmpty(s.copy) ? 0 : Math.min(300f, available * 0.43f);
        float titleH = drawAdaptiveText(c, s.title, 92, innerY, VW - 184, 80, 48, available - copyReserve - 80,
            IosFonts.Weight.BOLD, WHITE, st.fontScale, Layout.Alignment.ALIGN_NORMAL);
        float copyY = panelY + available - copyReserve - 34;
        if (copyReserve > 0) {
            paint.setColor(withAlpha(s.palette[2], 210));
            c.drawRoundRect(new RectF(92, copyY - 28, 170, copyY - 22), 3, 3, paint);
            drawAdaptiveText(c, s.copy, 92, copyY, VW - 184, 39, 30, copyReserve,
                IosFonts.Weight.REGULAR, 0xEAFFFFFF, st.fontScale, Layout.Alignment.ALIGN_NORMAL);
        }
        if (!s.chips.isEmpty() && innerY + titleH + 35 < copyY - 40) {
            drawWrappedChips(c, s, innerY + titleH + 26, copyY - innerY - titleH - 52, st);
        }
    }

    private void drawDuet(Canvas c, IosgramWrappedDeck.Slide s, State st, float h) {
        float y = drawHeading(c, s, st);
        IosgramWrappedSharedCode.Result r = s.duet != null ? s.duet.result : null;
        boolean score = r != null && r.available;
        float compact = h < 1550 ? 0.78f : 1f;
        float ringR = 116f * compact;
        float ringY = y + ringR + 22;
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(18 * compact); paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0x24FFFFFF); c.drawCircle(VW / 2, ringY, ringR, paint);
        if (score) {
            paint.setShader(new LinearGradient(VW / 2 - ringR, ringY, VW / 2 + ringR, ringY, s.palette[1], s.palette[2], Shader.TileMode.CLAMP));
            RectF arc = new RectF(VW / 2 - ringR, ringY - ringR, VW / 2 + ringR, ringY + ringR);
            c.drawArc(arc, -90, 360f * r.score / 100f, false, paint);
            paint.setShader(null);
        }
        paint.setStyle(Paint.Style.FILL); paint.setStrokeCap(Paint.Cap.BUTT);
        TextPaint hero = text(score ? 92 * compact : 54 * compact, IosFonts.Weight.BOLD, WHITE, st.fontScale);
        hero.setTextAlign(Paint.Align.CENTER);
        c.drawText(s.hero, VW / 2, ringY + (score ? 24 : 6) * compact, hero);
        TextPaint sub = text(25 * compact, IosFonts.Weight.MEDIUM, SECONDARY, st.fontScale);
        sub.setTextAlign(Paint.Align.CENTER);
        String verdict = score ? s.heroLabel.replaceFirst("^.*?•\\s*", "") : s.heroLabel;
        c.drawText(verdict, VW / 2, ringY + 62 * compact, sub);
        hero.setTextAlign(Paint.Align.LEFT); sub.setTextAlign(Paint.Align.LEFT);
        y = ringY + ringR + 34 * compact;

        if (!s.metrics.isEmpty()) {
            float barsH = s.metrics.size() * 58f * compact + 34 * compact;
            glass(c, 62, y, VW - 124, barsH, 32, s.palette[1]);
            float by = y + 22 * compact;
            for (IosgramWrappedDeck.Metric m : s.metrics) {
                TextPaint t = text(27 * compact, IosFonts.Weight.MEDIUM, WHITE, st.fontScale);
                c.drawText(m.label, 94, by + 26 * compact, t);
                String val = m.value;
                c.drawText(val, VW - 96 - t.measureText(val), by + 26 * compact, t);
                float trackY = by + 40 * compact;
                paint.setColor(0x22FFFFFF); c.drawRoundRect(new RectF(94, trackY, VW - 94, trackY + 7 * compact), 4, 4, paint);
                int value = parsePercent(val);
                paint.setColor(s.palette[2]); c.drawRoundRect(new RectF(94, trackY, 94 + (VW - 188) * value / 100f, trackY + 7 * compact), 4, 4, paint);
                by += 58 * compact;
            }
            y += barsH + 22 * compact;
        }
        float copyH = TextUtils.isEmpty(s.copy) ? 0 : 104 * compact;
        if (copyH > 0) drawCopyPanel(c, s.copy, 62, h - 112 - copyH, VW - 124, copyH, st);
        float chipsBottom = h - 126 - copyH;
        if (!s.chips.isEmpty() && chipsBottom > y + 50) drawWrappedChips(c, s, y, chipsBottom - y, st);
    }

    private void drawStandard(Canvas c, IosgramWrappedDeck.Slide s, State st, float h) {
        float y = drawHeading(c, s, st);
        float footer = h - 126;
        float copyH = 0;
        if (!TextUtils.isEmpty(s.copy)) {
            copyH = Math.min(h < 1550 ? 142 : 188, Math.max(96, measureAdaptive(s.copy, VW - 184, 36, 29, IosFonts.Weight.REGULAR, st.fontScale) + 52));
            footer -= copyH + 20;
        }
        if (s.chart != null && s.chart.length > 0) {
            float chartH = Math.min(h < 1550 ? 260 : 370, Math.max(220, (footer - y) * 0.43f));
            if (s.kind == IosgramWrappedDeck.Kind.PORTRAIT || s.kind == IosgramWrappedDeck.Kind.CHANNEL_STYLE) {
                drawAxes(c, s, y, chartH, st);
            } else if (s.kind == IosgramWrappedDeck.Kind.CHANNEL_FORMAT) {
                drawDonut(c, s, y, chartH, st);
            } else {
                drawBars(c, s, y, chartH, st);
            }
            y += chartH + 24;
        } else if (!TextUtils.isEmpty(s.hero)) {
            float heroMax = Math.min(h < 1550 ? 140 : 188, Math.max(96, (footer - y) * 0.28f));
            float heroSize = s.kind == IosgramWrappedDeck.Kind.MUSIC || s.hero.length() > 18 ? 78 : 116;
            y += drawAdaptiveText(c, s.hero, 62, y, VW - 124, heroSize, 46, heroMax,
                IosFonts.Weight.BOLD, s.kind == IosgramWrappedDeck.Kind.MUSIC ? WHITE : s.palette[2], st.fontScale, Layout.Alignment.ALIGN_NORMAL);
            if (!TextUtils.isEmpty(s.heroLabel) && y < footer - 40) {
                y += 8;
                y += drawAdaptiveText(c, s.heroLabel, 64, y, VW - 128, 34, 28, 84,
                    IosFonts.Weight.MEDIUM, SECONDARY, st.fontScale, Layout.Alignment.ALIGN_NORMAL);
            }
            y += 22;
        }

        if (!s.metrics.isEmpty() && footer - y > 130) {
            float reserveItems = s.items.isEmpty() ? 0 : Math.min(s.items.size() * 92f, (footer - y) * 0.48f);
            float metricSpace = Math.min(h < 1550 ? 238 : 306, footer - y - reserveItems);
            if (metricSpace >= 118) {
                y = drawMetrics(c, s, y, metricSpace, st) + 20;
            }
        }
        if (!s.items.isEmpty() && footer - y > 70) y = drawItems(c, s, y, footer - y, st);
        if (!s.chips.isEmpty() && footer - y > 48) drawWrappedChips(c, s, y, footer - y, st);
        if (copyH > 0) drawCopyPanel(c, s.copy, 62, h - 112 - copyH, VW - 124, copyH, st);
    }

    private float drawHeading(Canvas c, IosgramWrappedDeck.Slide s, State st) {
        drawEyebrow(c, s.eyebrow, 62, 174, st);
        return 208 + drawAdaptiveText(c, s.title, 62, 208, VW - 124, 76, 48, 220,
            IosFonts.Weight.BOLD, WHITE, st.fontScale, Layout.Alignment.ALIGN_NORMAL) + 30;
    }

    private void drawEyebrow(Canvas c, String value, float x, float baseline, State st) {
        if (TextUtils.isEmpty(value)) return;
        TextPaint p = text(24, IosFonts.Weight.SEMIBOLD, SECONDARY, st.fontScale);
        p.setLetterSpacing(0.13f);
        drawFittedLine(c, value.toUpperCase(Locale.ROOT), x, baseline, VW - x * 2, p, 18 * st.fontScale);
    }

    private float drawMetrics(Canvas c, IosgramWrappedDeck.Slide s, float y, float maxHeight, State st) {
        int count = Math.min(4, s.metrics.size());
        if (count == 0) return y;
        int cols = count == 1 ? 1 : 2;
        int rows = (count + cols - 1) / cols;
        float gap = 18;
        float cellH = Math.min(146, (maxHeight - gap * (rows - 1)) / rows);
        if (cellH < 96) { rows = 1; count = Math.min(2, count); cols = count; cellH = maxHeight; }
        float cellW = (VW - 124 - gap * (cols - 1)) / cols;
        for (int i = 0; i < count; i++) {
            IosgramWrappedDeck.Metric m = s.metrics.get(i);
            int col = i % cols, row = i / cols;
            float x = 62 + col * (cellW + gap), top = y + row * (cellH + gap);
            glass(c, x, top, cellW, cellH, 30, s.palette[1]);
            drawAdaptiveText(c, m.value, x + 26, top + 20, cellW - 52, 52, 32, cellH * 0.48f,
                IosFonts.Weight.BOLD, WHITE, st.fontScale, Layout.Alignment.ALIGN_NORMAL);
            drawAdaptiveText(c, m.label + (TextUtils.isEmpty(m.note) ? "" : " · " + m.note), x + 26, top + cellH * 0.56f,
                cellW - 52, 25, 20, cellH * 0.36f, IosFonts.Weight.MEDIUM, SECONDARY, st.fontScale, Layout.Alignment.ALIGN_NORMAL);
        }
        return y + rows * cellH + (rows - 1) * gap;
    }

    private float drawItems(Canvas c, IosgramWrappedDeck.Slide s, float y, float available, State st) {
        float used = 0;
        int count = Math.min(6, s.items.size());
        for (int i = 0; i < count; i++) {
            IosgramWrappedDeck.Item item = s.items.get(i);
            TextPaint title = text(31, IosFonts.Weight.SEMIBOLD, WHITE, st.fontScale);
            String value = item.value > 0 ? IosgramWrappedDeck.fmt(item.value) : "";
            float numberW = TextUtils.isEmpty(value) ? 0 : title.measureText(value) + 22;
            StaticLayout layout = layout(item.title, title, VW - 188 - numberW, Layout.Alignment.ALIGN_NORMAL);
            float rowH = Math.max(74, layout.getHeight() + (TextUtils.isEmpty(item.subtitle) ? 18 : 44));
            if (used + rowH > available || i >= 5) break;
            if (i > 0) {
                paint.setColor(0x1FFFFFFF); c.drawRect(88, y + used, VW - 88, y + used + 1, paint);
            }
            TextPaint idx = text(23, IosFonts.Weight.MEDIUM, MUTED, st.fontScale);
            c.drawText(String.format(Locale.US, "%02d", i + 1), 66, y + used + 38, idx);
            c.save(); c.translate(124, y + used + 10); layout.draw(c); c.restore();
            if (!TextUtils.isEmpty(value)) c.drawText(value, VW - 64 - title.measureText(value), y + used + 42, title);
            if (!TextUtils.isEmpty(item.subtitle)) {
                TextPaint sub = text(23, IosFonts.Weight.REGULAR, MUTED, st.fontScale);
                drawFittedLine(c, item.subtitle, 124, y + used + rowH - 13, VW - 190, sub, 19 * st.fontScale);
            }
            used += rowH;
        }
        return y + used + 8;
    }

    private void drawBars(Canvas c, IosgramWrappedDeck.Slide s, float y, float height, State st) {
        glass(c, 62, y, VW - 124, height, 38, s.palette[1]);
        float top = y + 26;
        if (!TextUtils.isEmpty(s.hero)) {
            TextPaint hero = text(48, IosFonts.Weight.BOLD, WHITE, st.fontScale);
            c.drawText(s.hero, 96, top + 48, hero);
            TextPaint sub = text(23, IosFonts.Weight.REGULAR, SECONDARY, st.fontScale);
            drawFittedLine(c, s.heroLabel, 96, top + 82, VW - 192, sub, 19 * st.fontScale);
            top += 104;
        }
        int[] values = s.chart;
        int max = 1; for (int v : values) max = Math.max(max, v);
        float chartBottom = y + height - 42;
        float chartTop = Math.max(top + 12, chartBottom - (height * 0.52f));
        float gap = values.length > 12 ? 5 : 10;
        float barW = (VW - 192 - gap * (values.length - 1)) / values.length;
        for (int i = 0; i < values.length; i++) {
            float bh = Math.max(values[i] > 0 ? 7 : 2, (chartBottom - chartTop) * values[i] / max);
            float x = 96 + i * (barW + gap);
            paint.setColor(values[i] == max && values[i] > 0 ? s.palette[2] : withAlpha(s.palette[1], 190));
            c.drawRoundRect(new RectF(x, chartBottom - bh, x + barW, chartBottom), barW / 2, barW / 2, paint);
            if (values.length == 12 || (values.length == 7)) {
                TextPaint tick = text(18, IosFonts.Weight.MEDIUM, MUTED, st.fontScale);
                String label = values.length == 12 ? String.valueOf(i + 1) : new String[]{"П","В","С","Ч","П","С","В"}[i];
                c.drawText(label, x + barW / 2 - tick.measureText(label) / 2, chartBottom + 27, tick);
            }
        }
        if (s.secondaryChart != null && s.secondaryChart.length == 7 && height > 320) {
            // Hourly slide carries a compact weekday signature along the top-right.
            float wx = VW - 330, wy = y + 36;
            int weekMax = 1; for (int v : s.secondaryChart) weekMax = Math.max(weekMax, v);
            for (int i = 0; i < 7; i++) {
                float bh = 52f * s.secondaryChart[i] / weekMax;
                paint.setColor(i >= 5 ? s.palette[2] : 0x70FFFFFF);
                c.drawRoundRect(new RectF(wx + i * 28, wy + 54 - bh, wx + i * 28 + 16, wy + 54), 8, 8, paint);
            }
        }
    }

    private void drawAxes(Canvas c, IosgramWrappedDeck.Slide s, float y, float height, State st) {
        glass(c, 62, y, VW - 124, height, 38, s.palette[1]);
        int n = Math.min(5, s.chart.length);
        if (n < 3) return;
        float cx = VW * 0.33f, cy = y + height * 0.52f, radius = Math.min(height * 0.35f, 142);
        stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeWidth(1.5f);
        for (int ring = 1; ring <= 4; ring++) {
            polygon(path, cx, cy, radius * ring / 4f, n);
            stroke.setColor(0x28FFFFFF); c.drawPath(path, stroke);
        }
        path.reset();
        for (int i = 0; i < n; i++) {
            double a = -Math.PI / 2 + i * Math.PI * 2 / n;
            float r = radius * Math.max(0.04f, Math.min(100, s.chart[i]) / 100f);
            float px = cx + (float) Math.cos(a) * r, py = cy + (float) Math.sin(a) * r;
            if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
        }
        path.close();
        paint.setShader(new LinearGradient(cx - radius, cy, cx + radius, cy, withAlpha(s.palette[1], 145), withAlpha(s.palette[2], 165), Shader.TileMode.CLAMP));
        c.drawPath(path, paint); paint.setShader(null);
        stroke.setColor(s.palette[2]); stroke.setStrokeWidth(4); c.drawPath(path, stroke);
        String[] ru = {"Ритм", "Ночь", "Круг", "Эмоции", "Диалог"};
        String[] en = {"Rhythm", "Night", "Circle", "Spark", "Dialogue"};
        if (s.kind == IosgramWrappedDeck.Kind.CHANNEL_STYLE) { ru = new String[]{"Медиа", "Глубина", "Отклик"}; en = new String[]{"Media", "Depth", "Response"}; }
        float lx = VW * 0.60f, ly = cy - (n - 1) * 28;
        for (int i = 0; i < n; i++) {
            TextPaint t = text(27, IosFonts.Weight.MEDIUM, WHITE, st.fontScale);
            c.drawText(IosgramConfig.isRussian() ? ru[i] : en[i], lx, ly + i * 58, t);
            String value = s.chart[i] + "%";
            c.drawText(value, VW - 96 - t.measureText(value), ly + i * 58, t);
        }
    }

    private void drawDonut(Canvas c, IosgramWrappedDeck.Slide s, float y, float height, State st) {
        glass(c, 62, y, VW - 124, height, 38, s.palette[1]);
        float total = Math.max(1, s.chart[0] + s.chart[1]);
        float cx = VW * 0.30f, cy = y + height / 2, r = Math.min(108, height * 0.34f);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(30); paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setColor(0x35FFFFFF); c.drawCircle(cx, cy, r, paint);
        paint.setColor(s.palette[2]);
        c.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), -90, 360f * s.chart[1] / total, false, paint);
        paint.setStyle(Paint.Style.FILL);
        TextPaint hero = text(48, IosFonts.Weight.BOLD, WHITE, st.fontScale); hero.setTextAlign(Paint.Align.CENTER);
        c.drawText(s.hero, cx, cy + 16, hero); hero.setTextAlign(Paint.Align.LEFT);
        drawAdaptiveText(c, s.heroLabel, VW * 0.53f, cy - 58, VW * 0.39f, 39, 28, 130,
            IosFonts.Weight.SEMIBOLD, WHITE, st.fontScale, Layout.Alignment.ALIGN_NORMAL);
    }

    private float drawWrappedChips(Canvas c, IosgramWrappedDeck.Slide s, float y, float available, State st) {
        TextPaint p = text(26, IosFonts.Weight.MEDIUM, WHITE, st.fontScale);
        float x = 62, rowY = y, rowH = 54;
        int shown = 0;
        for (String raw : s.chips) {
            if (TextUtils.isEmpty(raw) || shown >= 7) break;
            String chip = raw.length() > 42 ? raw.substring(0, 41) + "…" : raw;
            float w = Math.min(VW - 124, p.measureText(chip) + 42);
            if (x + w > VW - 62) { x = 62; rowY += rowH + 12; }
            if (rowY + rowH > y + available) break;
            paint.setColor(0x24FFFFFF); c.drawRoundRect(new RectF(x, rowY, x + w, rowY + rowH), rowH / 2, rowH / 2, paint);
            stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeWidth(1.2f); stroke.setColor(withAlpha(s.palette[2], 105));
            c.drawRoundRect(new RectF(x, rowY, x + w, rowY + rowH), rowH / 2, rowH / 2, stroke);
            drawFittedLine(c, chip, x + 21, rowY + 36, w - 42, p, 20 * st.fontScale);
            x += w + 12; shown++;
        }
        return rowY + rowH;
    }

    private void drawCenteredChips(Canvas c, IosgramWrappedDeck.Slide s, float y, float maxWidth, State st) {
        TextPaint p = text(23, IosFonts.Weight.MEDIUM, SECONDARY, st.fontScale);
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < Math.min(2, s.chips.size()); i++) {
            if (TextUtils.isEmpty(s.chips.get(i))) continue;
            if (joined.length() > 0) joined.append("   ·   ");
            joined.append(s.chips.get(i));
        }
        p.setTextAlign(Paint.Align.CENTER);
        drawFittedLine(c, joined.toString(), (VW - maxWidth) / 2, y + 28, maxWidth, p, 18 * st.fontScale);
        p.setTextAlign(Paint.Align.LEFT);
    }

    private void drawCopyPanel(Canvas c, String copy, float x, float y, float w, float h, State st) {
        glass(c, x, y, w, h, 30, 0xFF7182A8);
        drawAdaptiveText(c, copy, x + 28, y + 22, w - 56, 34, 26, h - 38,
            IosFonts.Weight.REGULAR, 0xE6FFFFFF, st.fontScale, Layout.Alignment.ALIGN_NORMAL);
    }

    private void drawCrystal(Canvas c, float cx, float cy, float r, IosgramWrappedDeck.Slide s, long timeMs) {
        c.save();
        c.translate(cx, cy);
        c.rotate((timeMs % 24000L) / 24000f * 360f);
        paint.setShader(new RadialGradient(0, 0, r * 1.65f, withAlpha(s.palette[1], 90), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawCircle(0, 0, r * 1.65f, paint); paint.setShader(null);
        int[] colors = {s.palette[1], s.palette[2], blend(s.palette[1], Color.WHITE, 0.45f), blend(s.palette[0], s.palette[1], 0.6f)};
        Path diamond = new Path();
        diamond.moveTo(0, -r); diamond.lineTo(r * 0.76f, -r * 0.12f); diamond.lineTo(0, r); diamond.lineTo(-r * 0.76f, -r * 0.12f); diamond.close();
        float[][] facets = {{0,-1, .76f,-.12f, 0,.12f}, {.76f,-.12f, 0,1, 0,.12f}, {0,1, -.76f,-.12f, 0,.12f}, {-.76f,-.12f, 0,-1, 0,.12f}};
        for (int i = 0; i < facets.length; i++) {
            float[] f = facets[i]; path.reset(); path.moveTo(f[0]*r,f[1]*r); path.lineTo(f[2]*r,f[3]*r); path.lineTo(f[4]*r,f[5]*r); path.close();
            paint.setShader(new LinearGradient(-r, -r, r, r, withAlpha(colors[i], 190), withAlpha(colors[(i+1)%4], 95), Shader.TileMode.CLAMP));
            c.drawPath(path, paint);
        }
        paint.setShader(null);
        stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeWidth(2.2f); stroke.setColor(0x88FFFFFF); c.drawPath(diamond, stroke);
        c.restore();
    }

    private void glass(Canvas c, float x, float y, float w, float h, float radius, int tint) {
        if (w <= 0 || h <= 0) return;
        rect.set(x, y, x + w, y + h);
        paint.setShader(null); paint.setColor(0x25000000); c.drawRoundRect(new RectF(x, y + 8, x + w, y + h + 10), radius, radius, paint);
        paint.setShader(new LinearGradient(x, y, x + w * 0.7f, y + h,
            new int[]{0x32FFFFFF, withAlpha(blend(tint, 0xFF102039, 0.65f), 118), 0x54101A2B}, null, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, radius, radius, paint); paint.setShader(null);
        stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeWidth(1.5f); stroke.setColor(0x3FFFFFFF); c.drawRoundRect(rect, radius, radius, stroke);
        paint.setShader(new LinearGradient(x, y, x + w, y, 0x65FFFFFF, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(x + radius, y + 1, x + w - radius, y + 2.5f), 1, 1, paint); paint.setShader(null);
    }

    private TextPaint text(float size, IosFonts.Weight weight, int color, float fontScale) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(IosFonts.system(size / 3.2f, weight));
        p.setTextSize(size * Math.max(0.85f, Math.min(1.35f, fontScale)));
        p.setColor(color); p.setTextAlign(Paint.Align.LEFT);
        return p;
    }

    private StaticLayout layout(CharSequence text, TextPaint paint, float width, Layout.Alignment align) {
        String safe = TextUtils.isEmpty(text) ? " " : text.toString();
        int w = Math.max(1, Math.round(width));
        if (Build.VERSION.SDK_INT >= 23) {
            return StaticLayout.Builder.obtain(safe, 0, safe.length(), paint, w)
                .setAlignment(align).setIncludePad(false).setLineSpacing(0, 1.02f)
                .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).build();
        }
        return new StaticLayout(safe, paint, w, align, 1.02f, 0, false);
    }

    private float drawAdaptiveText(Canvas c, String value, float x, float y, float w, float maxSize, float minSize,
                                   float maxHeight, IosFonts.Weight weight, int color, float fontScale, Layout.Alignment align) {
        if (TextUtils.isEmpty(value) || w <= 0 || maxHeight <= 0) return 0;
        float size = maxSize;
        StaticLayout layout;
        while (true) {
            layout = layout(value, text(size, weight, color, fontScale), w, align);
            if (layout.getHeight() <= maxHeight || size <= minSize) break;
            size = Math.max(minSize, size - Math.max(2, (size - minSize) / 5f));
        }
        c.save(); c.translate(x, y); layout.draw(c); c.restore();
        return layout.getHeight();
    }

    private float measureAdaptive(String value, float w, float maxSize, float minSize, IosFonts.Weight weight, float fontScale) {
        float size = maxSize;
        while (size >= minSize) {
            int h = layout(value, text(size, weight, WHITE, fontScale), w, Layout.Alignment.ALIGN_NORMAL).getHeight();
            if (h <= maxSize * 3.2f || size <= minSize) return h;
            size -= 2;
        }
        return layout(value, text(minSize, weight, WHITE, fontScale), w, Layout.Alignment.ALIGN_NORMAL).getHeight();
    }

    private void drawFittedLine(Canvas c, String value, float x, float baseline, float maxWidth, TextPaint p, float minSize) {
        if (TextUtils.isEmpty(value)) return;
        float original = p.getTextSize();
        while (p.measureText(value) > maxWidth && p.getTextSize() > minSize) p.setTextSize(Math.max(minSize, p.getTextSize() - 1f));
        String draw = value;
        if (p.measureText(draw) > maxWidth) draw = TextUtils.ellipsize(draw, p, maxWidth, TextUtils.TruncateAt.END).toString();
        float left = p.getTextAlign() == Paint.Align.CENTER ? x + maxWidth / 2 : x;
        c.drawText(draw, left, baseline, p);
        p.setTextSize(original);
    }

    /** Worker-thread PNG export using already cached visual assets; never triggers AI or network. */
    public static PngResult renderPngBlocking(int account, IosgramWrappedDeck.Slide slide, int index, int total,
                                              boolean fourByFive, float fontScale) throws Exception {
        return renderPngBlocking(account, slide, index, total, fourByFive, fontScale, cachedProvider(account));
    }

    public static PngResult renderPngBlocking(int account, IosgramWrappedDeck.Slide slide, int index, int total,
                                              boolean fourByFive, float fontScale, AssetProvider provider) throws Exception {
        final int width = 1080, height = fourByFive ? 1350 : 1920;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "iosgram_wrapped_exports_" + account);
        if (!dir.exists()) dir.mkdirs();
        String base = "wrapped_" + slide.id.replaceAll("[^a-zA-Z0-9_-]", "_") + "_" + height
            + "_" + IosgramWrappedStore.accountGeneration(account) + "_" + System.nanoTime();
        File image = new File(dir, base + ".png");
        File credits = new File(dir, base + ".credits.txt");
        try {
            State state = new State(); state.index = index; state.total = total; state.progress = 0.65f;
            state.fontScale = fontScale; state.export = true; state.provider = provider != null ? provider : cachedProvider(account);
            IosgramWrappedVisuals.Asset asset = state.provider.asset(slide);
            new IosgramWrappedCanvas().render(new Canvas(bitmap), slide, state, width, height);
            try (FileOutputStream out = new FileOutputStream(image)) {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IllegalStateException("png_encode");
                out.getFD().sync();
            }
            try (FileWriter writer = new FileWriter(credits, false)) {
                writer.write(asset != null ? asset.fullAttribution(IosgramConfig.isRussian()) : "iOSgram Crystalline Atlas — procedural artwork");
            }
            return new PngResult(image, credits);
        } finally { bitmap.recycle(); }
    }

    /** Freezes visual alternatives and already-displayed asset pairs at the moment export is requested. */
    public static AssetProvider frozenProvider(final int account, List<IosgramWrappedDeck.Slide> slides,
                                               Map<String, IosgramWrappedVisuals.Asset> displayedAssets,
                                               Map<String, Bitmap> displayedBitmaps) {
        final Map<String, Integer> alternatives = new HashMap<>();
        final Map<String, IosgramWrappedVisuals.Asset> assets = new HashMap<>();
        final Map<String, Bitmap> bitmaps = new HashMap<>();
        final Set<String> resolved = Collections.synchronizedSet(new HashSet<String>());
        if (slides != null) for (IosgramWrappedDeck.Slide slide : slides) {
            if (slide == null) continue;
            alternatives.put(slide.id, visualAlternative(account, slide));
            String key = slide.id + ":" + (slide.visual != null ? slide.visual.key : "procedural");
            if (displayedAssets != null && displayedAssets.containsKey(key)) assets.put(slide.id, displayedAssets.get(key));
            if (displayedBitmaps != null && displayedBitmaps.containsKey(key)) bitmaps.put(slide.id, displayedBitmaps.get(key));
        }
        return new AssetProvider() {
            private synchronized void resolve(IosgramWrappedDeck.Slide slide) {
                if (slide == null || resolved.contains(slide.id)) return;
                IosgramWrappedVisuals.Asset personal = personalAsset(account, slide);
                int alt = alternatives.containsKey(slide.id) ? alternatives.get(slide.id) : 0;
                IosgramWrappedVisuals.Asset asset = personal != null ? personal
                    : assets.containsKey(slide.id) ? assets.get(slide.id)
                    : IosgramWrappedVisuals.cachedAsset(account, slide.visual, alt);
                assets.put(slide.id, asset);
                if (personal != null) bitmaps.remove(slide.id);
                if (!bitmaps.containsKey(slide.id) && asset != null) {
                    Bitmap b = "local".equals(asset.provider) ? IosgramWrappedVisuals.bitmapForAsset(asset, 2200)
                        : IosgramWrappedVisuals.cachedBitmap(account, slide.visual, alt);
                    if (b != null) bitmaps.put(slide.id, b);
                }
                resolved.add(slide.id);
            }
            @Override public Bitmap bitmap(IosgramWrappedDeck.Slide slide) { resolve(slide); return slide == null ? null : bitmaps.get(slide.id); }
            @Override public IosgramWrappedVisuals.Asset asset(IosgramWrappedDeck.Slide slide) { resolve(slide); return slide == null ? null : assets.get(slide.id); }
        };
    }

    public static AssetProvider cachedProvider(final int account) {
        return new AssetProvider() {
            @Override public Bitmap bitmap(IosgramWrappedDeck.Slide slide) {
                IosgramWrappedVisuals.Asset personal = personalAsset(account, slide);
                if (personal != null) return IosgramWrappedVisuals.bitmapForAsset(personal, 2200);
                return IosgramWrappedVisuals.cachedBitmap(account, slide.visual, visualAlternative(account, slide));
            }
            @Override public IosgramWrappedVisuals.Asset asset(IosgramWrappedDeck.Slide slide) {
                IosgramWrappedVisuals.Asset personal = personalAsset(account, slide);
                return personal != null ? personal : IosgramWrappedVisuals.cachedAsset(account, slide.visual, visualAlternative(account, slide));
            }
        };
    }

    private static IosgramWrappedVisuals.Asset personalAsset(int account, IosgramWrappedDeck.Slide slide) {
        return IosgramWrappedVisuals.Asset.forAccount(account, IosgramWrappedStore.getInstance(account).getVisualAsset(slide.id + ":personal"));
    }

    public static int visualAlternative(int account, IosgramWrappedDeck.Slide slide) {
        return IosgramConfig.prefs().getInt("wrapped_visual_alt_" + account + "_" + slide.id, 0);
    }

    public static void nextVisualAlternative(int account, IosgramWrappedDeck.Slide slide) {
        String key = "wrapped_visual_alt_" + account + "_" + slide.id;
        int next = (IosgramConfig.prefs().getInt(key, 0) + 1) % 4;
        IosgramConfig.prefs().edit().putInt(key, next).apply();
    }

    public static void clearAccountPreferences(int account) {
        SharedPreferences prefs = IosgramConfig.prefs();
        SharedPreferences.Editor editor = prefs.edit();
        String prefix = "wrapped_visual_alt_" + account + "_";
        for (String key : prefs.getAll().keySet()) if (key.startsWith(prefix)) editor.remove(key);
        editor.apply();
    }

    public void release() {
        if (atlasCache != null) { atlasCache.recycle(); atlasCache = null; }
        atlasCacheKey = "";
    }

    private static void polygon(Path p, float cx, float cy, float r, int n) {
        p.reset();
        for (int i = 0; i < n; i++) {
            double a = -Math.PI / 2 + i * Math.PI * 2 / n;
            float x = cx + (float) Math.cos(a) * r, y = cy + (float) Math.sin(a) * r;
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
    }

    private static int parsePercent(String s) {
        try { return Math.max(0, Math.min(100, Integer.parseInt(s.replaceAll("[^0-9]", "")))); } catch (Throwable ignore) { return 0; }
    }
    private static long stableSeed(String value) { long h = 1125899906842597L; for (int i = 0; i < value.length(); i++) h = 31 * h + value.charAt(i); return h; }
    private static int withAlpha(int color, int alpha) { return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24); }
    private static int blend(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        return Color.rgb(Math.round(Color.red(a) * (1-t) + Color.red(b) * t), Math.round(Color.green(a) * (1-t) + Color.green(b) * t), Math.round(Color.blue(a) * (1-t) + Color.blue(b) * t)) | 0xFF000000;
    }
    private static float clamp01(float v) { return Math.max(0, Math.min(1, v)); }
}
