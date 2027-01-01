package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Crisp SF-Symbol-proportioned vector glyphs for custom iOSgram tab bar items ("Новости" + 36 Mini-App icons).
 * Drawn on a 24x24 virtual grid inside a 30dp canvas (with ~3.5u padding -> ~25dp optical glyph),
 * matching IosgramMusicGlyph ("Музыка") and the native iOS 26 tab bar icons pixel-for-pixel.
 */
public class IosgramTabGlyph extends Drawable {

    public static final int GLYPH_NEWSPAPER = -1;
    public static final int GLYPH_SAVED = -2;
    public static final int GLYPH_ASSISTANT = -3;
    public static final int MINI_APP_ICON_COUNT = 42; // 33h: +6 (wand, apps grid, paper plane, lock, chat, gear) → 7 full rows

    /**
     * Filled iOS SF-symbol animated Lottie icons (res/raw/ios_tab_bot_*.json, 512x512 @ 60fps, 28dp optical in tab bar).
     * Returns 0 for vector-only icons.
     */
    public static int miniAppLottie(int iconIndex) {
        switch (normalizeMiniAppIndex(iconIndex)) {
            case 0: return org.telegram.messenger.R.raw.ios_tab_bot_diamond;
            case 1: return org.telegram.messenger.R.raw.ios_tab_bot_wallet;
            case 2: return org.telegram.messenger.R.raw.ios_tab_bot_bag;
            case 3: return org.telegram.messenger.R.raw.ios_tab_bot_game;
            case 4: return org.telegram.messenger.R.raw.ios_tab_bot_spark;
            case 5: return org.telegram.messenger.R.raw.ios_tab_bot_globe;
            case 6: return org.telegram.messenger.R.raw.ios_tab_bot_rocket;
            case 7: return org.telegram.messenger.R.raw.ios_tab_bot_star;
            case 8: return org.telegram.messenger.R.raw.ios_tab_bot_gift;
            case 9: return org.telegram.messenger.R.raw.ios_tab_bot_robot;
            case 11: return org.telegram.messenger.R.raw.ios_tab_bot_code;
            case 19: return org.telegram.messenger.R.raw.ios_tab_bot_bolt;
            case 20: return org.telegram.messenger.R.raw.ios_tab_bot_heart;
            case 33: return org.telegram.messenger.R.raw.ios_tab_saved;
            case 36: return org.telegram.messenger.R.raw.ios_tab_bot_wand;
            case 37: return org.telegram.messenger.R.raw.ios_tab_bot_grid;
            default: return 0;
        }
    }

    private final int kind;
    private final int sizeDp;
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private int alpha = 255;

    public IosgramTabGlyph(int kind, int sizeDp) {
        this.kind = kind;
        this.sizeDp = sizeDp;
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        strokePaint.setColor(0xFFFFFFFF);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(0xFFFFFFFF);
    }

    public static Drawable forFeed() {
        return new IosgramTabGlyph(GLYPH_NEWSPAPER, 30);
    }

    public static Drawable forSaved() {
        return new IosgramTabGlyph(GLYPH_SAVED, 30);
    }

    public static Drawable forAssistant() {
        return new IosgramTabGlyph(GLYPH_ASSISTANT, 30);
    }

    public static Drawable forMiniApp(int iconIndex) {
        return new IosgramTabGlyph(normalizeMiniAppIndex(iconIndex), 30);
    }

    public static Drawable forMiniAppPreview(int iconIndex, int sizeDp) {
        return new IosgramTabGlyph(normalizeMiniAppIndex(iconIndex), sizeDp);
    }

    public static int normalizeMiniAppIndex(int idx) {
        if (idx < 0) return 0;
        return idx % MINI_APP_ICON_COUNT;
    }

    @Override
    public int getIntrinsicWidth() {
        return dp(sizeDp);
    }

    @Override
    public int getIntrinsicHeight() {
        return dp(sizeDp);
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = alpha;
        strokePaint.setAlpha(alpha);
        fillPaint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        strokePaint.setColorFilter(colorFilter);
        fillPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @NonNull
    @Override
    public Drawable mutate() {
        return new IosgramTabGlyph(kind, sizeDp);
    }

    @Override
    public void draw(@NonNull Canvas c) {
        final Rect b = getBounds();
        if (b.isEmpty()) return;
        final float w = b.width();
        final float h = b.height();
        // 33h5 #4: in the tab bar (30 dp slot) the glyph-only icons came out ~23 dp — visibly smaller and thinner than the
        // 28-dp SF lotties next to them («bot» looked odd); 0.9 → ~27 dp, the lotties' optical size
        final float side = Math.min(w, h) * (sizeDp == 30 ? 0.9f : 0.78f);
        final float ox = b.left + (w - side) * 0.5f;
        final float oy = b.top + (h - side) * 0.5f;
        final float u = side / 24f;

        strokePaint.setStrokeWidth(Math.max(dpf2(1.75f), 2.05f * u));
        strokePaint.setAlpha(alpha);
        fillPaint.setAlpha(alpha);

        c.save();
        c.translate(ox, oy);
        path.reset();

        if (kind == GLYPH_NEWSPAPER) {
            drawNewspaper(c, u);
        } else if (kind == GLYPH_SAVED) {
            drawSaved(c, u);
        } else if (kind == GLYPH_ASSISTANT) {
            drawAssistant(c, u);
        } else {
            drawMiniAppIcon(c, u, normalizeMiniAppIndex(kind));
        }
        c.restore();
    }

    private void drawNewspaper(Canvas c, float u) {
        // Apple SF Symbol "newspaper": main page + folded right spine + headline block + article lines
        rect.set(2.5f * u, 3.5f * u, 18.2f * u, 20.5f * u);
        c.drawRoundRect(rect, 2.4f * u, 2.4f * u, strokePaint);

        // Right folded sheet
        path.reset();
        path.moveTo(18.2f * u, 7.2f * u);
        path.lineTo(20.6f * u, 7.2f * u);
        rect.set(17.8f * u, 7.2f * u, 21.5f * u, 20.5f * u);
        path.moveTo(18.2f * u, 7.2f * u);
        path.lineTo(20.2f * u, 7.2f * u);
        path.quadTo(21.5f * u, 7.2f * u, 21.5f * u, 8.6f * u);
        path.lineTo(21.5f * u, 18.5f * u);
        path.quadTo(21.5f * u, 20.5f * u, 19.5f * u, 20.5f * u);
        path.lineTo(16.8f * u, 20.5f * u);
        c.drawPath(path, strokePaint);

        // Headline box top-left
        rect.set(5.6f * u, 6.8f * u, 10.6f * u, 11.2f * u);
        c.drawRoundRect(rect, 1.0f * u, 1.0f * u, fillPaint);

        // Lines next to & below headline
        c.drawLine(12.6f * u, 7.6f * u, 15.2f * u, 7.6f * u, strokePaint);
        c.drawLine(12.6f * u, 10.8f * u, 15.2f * u, 10.8f * u, strokePaint);
        c.drawLine(5.8f * u, 14.3f * u, 15.2f * u, 14.3f * u, strokePaint);
        c.drawLine(5.8f * u, 17.3f * u, 13.4f * u, 17.3f * u, strokePaint);
    }

    private void drawSaved(Canvas c, float u) {
        path.reset();
        path.moveTo(7.2f * u, 2.8f * u);
        path.lineTo(16.8f * u, 2.8f * u);
        path.quadTo(19.6f * u, 2.8f * u, 19.6f * u, 5.6f * u);
        path.lineTo(19.6f * u, 20.6f * u);
        path.quadTo(19.6f * u, 21.5f * u, 18.7f * u, 20.9f * u);
        path.lineTo(12.0f * u, 16.2f * u);
        path.lineTo(5.3f * u, 20.9f * u);
        path.quadTo(4.4f * u, 21.5f * u, 4.4f * u, 20.6f * u);
        path.lineTo(4.4f * u, 5.6f * u);
        path.quadTo(4.4f * u, 2.8f * u, 7.2f * u, 2.8f * u);
        path.close();
        c.drawPath(path, fillPaint);
    }

    private void drawAssistant(Canvas c, float u) {
        // Matches res/raw/ios_tab_assistant.json (Outer bubble + inner 5-point Star cutout, no top-right 4-point sparkles)
        path.reset();
        path.setFillType(Path.FillType.EVEN_ODD);
        // Outer (33 bezier nodes from ios_tab_assistant.json)
        path.moveTo(3.31f * u, 22.74f * u);
        path.cubicTo(3.51f * u, 22.71f * u, 3.6f * u, 22.7f * u, 4.04f * u, 22.59f * u);
        path.cubicTo(4.95f * u, 22.37f * u, 6.06f * u, 21.95f * u, 7.03f * u, 21.46f * u);
        path.cubicTo(7.33f * u, 21.3f * u, 7.86f * u, 21.02f * u, 8.11f * u, 20.87f * u);
        path.cubicTo(8.31f * u, 20.75f * u, 8.32f * u, 20.74f * u, 8.42f * u, 20.75f * u);
        path.cubicTo(8.47f * u, 20.76f * u, 8.61f * u, 20.79f * u, 8.72f * u, 20.82f * u);
        path.cubicTo(9.28f * u, 20.97f * u, 10.2f * u, 21.12f * u, 10.92f * u, 21.18f * u);
        path.cubicTo(11.42f * u, 21.22f * u, 12.58f * u, 21.22f * u, 13.05f * u, 21.18f * u);
        path.cubicTo(14.15f * u, 21.08f * u, 15.01f * u, 20.92f * u, 16.03f * u, 20.59f * u);
        path.cubicTo(16.67f * u, 20.39f * u, 17.18f * u, 20.19f * u, 17.71f * u, 19.92f * u);
        path.cubicTo(18.98f * u, 19.29f * u, 19.86f * u, 18.66f * u, 20.78f * u, 17.74f * u);
        path.cubicTo(21.32f * u, 17.19f * u, 21.62f * u, 16.83f * u, 22.02f * u, 16.23f * u);
        path.cubicTo(22.85f * u, 15.02f * u, 23.35f * u, 13.68f * u, 23.53f * u, 12.24f * u);
        path.cubicTo(23.6f * u, 11.64f * u, 23.6f * u, 10.75f * u, 23.53f * u, 10.17f * u);
        path.cubicTo(23.32f * u, 8.56f * u, 22.78f * u, 7.19f * u, 21.82f * u, 5.85f * u);
        path.cubicTo(21.45f * u, 5.33f * u, 20.99f * u, 4.83f * u, 20.44f * u, 4.31f * u);
        path.cubicTo(19.4f * u, 3.35f * u, 18.07f * u, 2.54f * u, 16.65f * u, 2.02f * u);
        path.cubicTo(15.46f * u, 1.57f * u, 14.37f * u, 1.33f * u, 13.05f * u, 1.22f * u);
        path.cubicTo(12.68f * u, 1.19f * u, 11.27f * u, 1.19f * u, 10.9f * u, 1.22f * u);
        path.cubicTo(9.47f * u, 1.34f * u, 8.26f * u, 1.64f * u, 6.92f * u, 2.18f * u);
        path.cubicTo(6.51f * u, 2.34f * u, 6.32f * u, 2.43f * u, 5.84f * u, 2.7f * u);
        path.cubicTo(5.18f * u, 3.06f * u, 4.87f * u, 3.26f * u, 4.39f * u, 3.61f * u);
        path.cubicTo(3.41f * u, 4.35f * u, 2.54f * u, 5.26f * u, 1.91f * u, 6.21f * u);
        path.cubicTo(1.23f * u, 7.25f * u, 0.79f * u, 8.3f * u, 0.55f * u, 9.53f * u);
        path.cubicTo(0.43f * u, 10.13f * u, 0.4f * u, 10.45f * u, 0.4f * u, 11.17f * u);
        path.cubicTo(0.4f * u, 11.82f * u, 0.41f * u, 11.96f * u, 0.49f * u, 12.5f * u);
        path.cubicTo(0.7f * u, 13.86f * u, 1.16f * u, 15.04f * u, 1.94f * u, 16.21f * u);
        path.cubicTo(2.26f * u, 16.7f * u, 2.63f * u, 17.16f * u, 3.06f * u, 17.61f * u);
        path.cubicTo(3.16f * u, 17.71f * u, 3.23f * u, 17.8f * u, 3.23f * u, 17.8f * u);
        path.cubicTo(3.23f * u, 17.84f * u, 3.05f * u, 18.43f * u, 2.95f * u, 18.74f * u);
        path.cubicTo(2.75f * u, 19.34f * u, 2.57f * u, 19.77f * u, 1.99f * u, 21.04f * u);
        path.cubicTo(1.79f * u, 21.46f * u, 1.75f * u, 21.6f * u, 1.74f * u, 21.84f * u);
        path.cubicTo(1.73f * u, 22.19f * u, 1.82f * u, 22.4f * u, 2.09f * u, 22.57f * u);
        path.cubicTo(2.36f * u, 22.75f * u, 2.84f * u, 22.81f * u, 3.31f * u, 22.74f * u);
        path.close();
        // Star (52 bezier nodes from ios_tab_assistant.json)
        path.moveTo(8.93f * u, 16.3f * u);
        path.cubicTo(8.84f * u, 16.28f * u, 8.76f * u, 16.23f * u, 8.65f * u, 16.13f * u);
        path.cubicTo(8.46f * u, 15.95f * u, 8.41f * u, 15.73f * u, 8.45f * u, 15.28f * u);
        path.cubicTo(8.47f * u, 14.99f * u, 8.5f * u, 14.73f * u, 8.52f * u, 14.5f * u);
        path.cubicTo(8.54f * u, 14.35f * u, 8.55f * u, 14.29f * u, 8.59f * u, 14.0f * u);
        path.cubicTo(8.74f * u, 13.04f * u, 8.77f * u, 12.84f * u, 8.77f * u, 12.67f * u);
        path.cubicTo(8.77f * u, 12.38f * u, 8.85f * u, 12.47f * u, 7.7f * u, 11.37f * u);
        path.cubicTo(6.94f * u, 10.65f * u, 6.62f * u, 10.3f * u, 6.45f * u, 10.04f * u);
        path.cubicTo(6.33f * u, 9.85f * u, 6.31f * u, 9.78f * u, 6.32f * u, 9.62f * u);
        path.cubicTo(6.33f * u, 9.38f * u, 6.47f * u, 9.17f * u, 6.68f * u, 9.08f * u);
        path.cubicTo(6.87f * u, 8.99f * u, 7.41f * u, 8.88f * u, 8.17f * u, 8.79f * u);
        path.cubicTo(8.34f * u, 8.77f * u, 8.57f * u, 8.74f * u, 8.69f * u, 8.72f * u);
        path.cubicTo(8.8f * u, 8.7f * u, 8.97f * u, 8.69f * u, 9.05f * u, 8.68f * u);
        path.cubicTo(9.37f * u, 8.65f * u, 9.79f * u, 8.59f * u, 9.86f * u, 8.56f * u);
        path.cubicTo(9.99f * u, 8.53f * u, 10.07f * u, 8.48f * u, 10.13f * u, 8.39f * u);
        path.cubicTo(10.19f * u, 8.28f * u, 10.37f * u, 7.92f * u, 10.61f * u, 7.41f * u);
        path.cubicTo(10.87f * u, 6.85f * u, 11.32f * u, 5.97f * u, 11.45f * u, 5.74f * u);
        path.cubicTo(11.61f * u, 5.49f * u, 11.72f * u, 5.37f * u, 11.84f * u, 5.3f * u);
        path.cubicTo(11.93f * u, 5.25f * u, 11.96f * u, 5.24f * u, 12.11f * u, 5.24f * u);
        path.cubicTo(12.24f * u, 5.24f * u, 12.28f * u, 5.25f * u, 12.35f * u, 5.29f * u);
        path.cubicTo(12.53f * u, 5.37f * u, 12.69f * u, 5.58f * u, 12.95f * u, 6.07f * u);
        path.cubicTo(13.11f * u, 6.4f * u, 13.52f * u, 7.22f * u, 13.69f * u, 7.58f * u);
        path.cubicTo(13.85f * u, 7.95f * u, 14.09f * u, 8.41f * u, 14.14f * u, 8.46f * u);
        path.cubicTo(14.2f * u, 8.52f * u, 14.37f * u, 8.58f * u, 14.58f * u, 8.61f * u);
        path.cubicTo(14.66f * u, 8.61f * u, 14.79f * u, 8.63f * u, 14.87f * u, 8.64f * u);
        path.cubicTo(14.94f * u, 8.65f * u, 15.08f * u, 8.67f * u, 15.18f * u, 8.68f * u);
        path.cubicTo(15.27f * u, 8.69f * u, 15.41f * u, 8.7f * u, 15.47f * u, 8.71f * u);
        path.cubicTo(15.54f * u, 8.73f * u, 15.66f * u, 8.74f * u, 15.74f * u, 8.75f * u);
        path.cubicTo(15.98f * u, 8.77f * u, 16.46f * u, 8.84f * u, 16.52f * u, 8.85f * u);
        path.cubicTo(16.55f * u, 8.86f * u, 16.7f * u, 8.88f * u, 16.86f * u, 8.9f * u);
        path.cubicTo(17.35f * u, 8.99f * u, 17.56f * u, 9.05f * u, 17.69f * u, 9.18f * u);
        path.cubicTo(17.83f * u, 9.31f * u, 17.89f * u, 9.46f * u, 17.89f * u, 9.66f * u);
        path.cubicTo(17.89f * u, 9.75f * u, 17.88f * u, 9.8f * u, 17.84f * u, 9.89f * u);
        path.cubicTo(17.73f * u, 10.13f * u, 17.37f * u, 10.53f * u, 16.73f * u, 11.15f * u);
        path.cubicTo(16.55f * u, 11.32f * u, 16.21f * u, 11.64f * u, 15.97f * u, 11.88f * u);
        path.cubicTo(15.74f * u, 12.11f * u, 15.52f * u, 12.33f * u, 15.49f * u, 12.37f * u);
        path.cubicTo(15.46f * u, 12.43f * u, 15.44f * u, 12.49f * u, 15.44f * u, 12.57f * u);
        path.cubicTo(15.43f * u, 12.69f * u, 15.43f * u, 12.71f * u, 15.54f * u, 13.47f * u);
        path.cubicTo(15.65f * u, 14.22f * u, 15.68f * u, 14.44f * u, 15.71f * u, 14.67f * u);
        path.cubicTo(15.79f * u, 15.5f * u, 15.79f * u, 15.73f * u, 15.7f * u, 15.93f * u);
        path.cubicTo(15.64f * u, 16.05f * u, 15.51f * u, 16.19f * u, 15.38f * u, 16.25f * u);
        path.cubicTo(15.28f * u, 16.3f * u, 15.24f * u, 16.31f * u, 15.14f * u, 16.31f * u);
        path.cubicTo(14.97f * u, 16.3f * u, 14.78f * u, 16.24f * u, 14.53f * u, 16.12f * u);
        path.cubicTo(14.47f * u, 16.08f * u, 14.32f * u, 16.0f * u, 14.19f * u, 15.94f * u);
        path.cubicTo(13.92f * u, 15.8f * u, 13.6f * u, 15.63f * u, 13.29f * u, 15.45f * u);
        path.cubicTo(13.17f * u, 15.38f * u, 13.01f * u, 15.3f * u, 12.94f * u, 15.26f * u);
        path.cubicTo(12.86f * u, 15.21f * u, 12.75f * u, 15.16f * u, 12.69f * u, 15.12f * u);
        path.cubicTo(12.63f * u, 15.09f * u, 12.51f * u, 15.02f * u, 12.41f * u, 14.97f * u);
        path.cubicTo(12.25f * u, 14.9f * u, 12.22f * u, 14.89f * u, 12.11f * u, 14.89f * u);
        path.cubicTo(11.99f * u, 14.89f * u, 11.96f * u, 14.89f * u, 11.75f * u, 15.0f * u);
        path.cubicTo(11.63f * u, 15.06f * u, 11.47f * u, 15.14f * u, 11.4f * u, 15.18f * u);
        path.cubicTo(10.3f * u, 15.8f * u, 9.57f * u, 16.17f * u, 9.31f * u, 16.26f * u);
        path.cubicTo(9.18f * u, 16.3f * u, 9.01f * u, 16.32f * u, 8.93f * u, 16.3f * u);
        path.close();
        c.drawPath(path, fillPaint);
        path.setFillType(Path.FillType.WINDING);
    }

    private void drawMiniAppIcon(Canvas c, float u, int idx) {
        switch (idx) {
            case 0: { // Diamond / Gem
                path.moveTo(6.5f * u, 4.5f * u);
                path.lineTo(17.5f * u, 4.5f * u);
                path.lineTo(21.5f * u, 9.5f * u);
                path.lineTo(12f * u, 20.5f * u);
                path.lineTo(2.5f * u, 9.5f * u);
                path.close();
                c.drawPath(path, strokePaint);
                c.drawLine(2.8f * u, 9.5f * u, 21.2f * u, 9.5f * u, strokePaint);
                path.reset();
                path.moveTo(9.2f * u, 4.5f * u);
                path.lineTo(7.8f * u, 9.5f * u);
                path.lineTo(12f * u, 20.2f * u);
                path.lineTo(16.2f * u, 9.5f * u);
                path.lineTo(14.8f * u, 4.5f * u);
                c.drawPath(path, strokePaint);
                break;
            }
            case 1: { // Wallet
                rect.set(2.5f * u, 5.5f * u, 21.5f * u, 19.5f * u);
                c.drawRoundRect(rect, 3.0f * u, 3.0f * u, strokePaint);
                rect.set(14.8f * u, 10.2f * u, 21.5f * u, 14.8f * u);
                c.drawRoundRect(rect, 2.0f * u, 2.0f * u, strokePaint);
                c.drawCircle(17.4f * u, 12.5f * u, 1.1f * u, fillPaint);
                break;
            }
            case 2: { // Shopping Bag
                rect.set(4.0f * u, 7.5f * u, 20.0f * u, 20.5f * u);
                c.drawRoundRect(rect, 2.6f * u, 2.6f * u, strokePaint);
                rect.set(8.5f * u, 3.5f * u, 15.5f * u, 11.0f * u);
                c.drawArc(rect, 180f, 180f, false, strokePaint);
                break;
            }
            case 3: { // Gamepad
                rect.set(2.2f * u, 7.0f * u, 21.8f * u, 18.5f * u);
                c.drawRoundRect(rect, 5.2f * u, 5.2f * u, strokePaint);
                c.drawLine(6.5f * u, 12.8f * u, 10.5f * u, 12.8f * u, strokePaint);
                c.drawLine(8.5f * u, 10.8f * u, 8.5f * u, 14.8f * u, strokePaint);
                c.drawCircle(15.5f * u, 11.4f * u, 1.25f * u, fillPaint);
                c.drawCircle(17.8f * u, 13.9f * u, 1.25f * u, fillPaint);
                break;
            }
            case 4: { // Sparkles / AI
                drawStar4(c, 11.0f * u, 12.5f * u, 7.2f * u, fillPaint);
                drawStar4(c, 18.5f * u, 6.0f * u, 3.6f * u, fillPaint);
                drawStar4(c, 18.2f * u, 18.0f * u, 2.6f * u, fillPaint);
                break;
            }
            case 5: { // Globe / Web
                c.drawCircle(12f * u, 12f * u, 9.2f * u, strokePaint);
                rect.set(7.8f * u, 2.8f * u, 16.2f * u, 21.2f * u);
                c.drawOval(rect, strokePaint);
                c.drawLine(3.0f * u, 12f * u, 21.0f * u, 12f * u, strokePaint);
                break;
            }
            case 6: { // Rocket
                path.moveTo(19.8f * u, 4.2f * u);
                path.quadTo(19.8f * u, 12.5f * u, 12.5f * u, 16.5f * u);
                path.lineTo(7.5f * u, 11.5f * u);
                path.quadTo(11.5f * u, 4.2f * u, 19.8f * u, 4.2f * u);
                path.close();
                c.drawPath(path, strokePaint);
                c.drawCircle(14.5f * u, 9.5f * u, 1.5f * u, fillPaint);
                c.drawLine(5.0f * u, 19.0f * u, 8.2f * u, 15.8f * u, strokePaint);
                break;
            }
            case 7: { // Star
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI / 2 + i * Math.PI / 5;
                    float r = (i % 2 == 0 ? 9.4f : 4.2f) * u;
                    float x = 12f * u + (float) Math.cos(a) * r;
                    float y = 12.4f * u + (float) Math.sin(a) * r;
                    if (i == 0) path.moveTo(x, y);
                    else path.lineTo(x, y);
                }
                path.close();
                c.drawPath(path, strokePaint);
                break;
            }
            case 8: { // Gift
                rect.set(3.5f * u, 7.5f * u, 20.5f * u, 11.5f * u);
                c.drawRoundRect(rect, 1.5f * u, 1.5f * u, strokePaint);
                rect.set(5.0f * u, 11.5f * u, 19.0f * u, 20.5f * u);
                c.drawRoundRect(rect, 2.0f * u, 2.0f * u, strokePaint);
                c.drawLine(12f * u, 7.5f * u, 12f * u, 20.5f * u, strokePaint);
                rect.set(7.5f * u, 3.5f * u, 12f * u, 7.5f * u);
                c.drawOval(rect, strokePaint);
                rect.set(12f * u, 3.5f * u, 16.5f * u, 7.5f * u);
                c.drawOval(rect, strokePaint);
                break;
            }
            case 9: { // Robot / Bot
                rect.set(4.0f * u, 7.5f * u, 20.0f * u, 19.5f * u);
                c.drawRoundRect(rect, 4.0f * u, 4.0f * u, strokePaint);
                c.drawLine(12f * u, 3.5f * u, 12f * u, 7.5f * u, strokePaint);
                c.drawCircle(12f * u, 3.2f * u, 1.3f * u, fillPaint);
                c.drawCircle(9.0f * u, 12.8f * u, 1.4f * u, fillPaint);
                c.drawCircle(15.0f * u, 12.8f * u, 1.4f * u, fillPaint);
                c.drawLine(9.5f * u, 16.3f * u, 14.5f * u, 16.3f * u, strokePaint);
                break;
            }
            case 10: { // Crypto / Trend Chart
                path.moveTo(3.0f * u, 17.5f * u);
                path.lineTo(8.5f * u, 12.0f * u);
                path.lineTo(13.0f * u, 15.2f * u);
                path.lineTo(20.5f * u, 6.8f * u);
                c.drawPath(path, strokePaint);
                path.reset();
                path.moveTo(15.5f * u, 6.8f * u);
                path.lineTo(20.5f * u, 6.8f * u);
                path.lineTo(20.5f * u, 11.8f * u);
                c.drawPath(path, strokePaint);
                break;
            }
            case 11: { // Terminal / Code
                path.moveTo(8.0f * u, 7.5f * u);
                path.lineTo(3.2f * u, 12.0f * u);
                path.lineTo(8.0f * u, 16.5f * u);
                path.moveTo(16.0f * u, 7.5f * u);
                path.lineTo(20.8f * u, 12.0f * u);
                path.lineTo(16.0f * u, 16.5f * u);
                c.drawPath(path, strokePaint);
                c.drawLine(13.6f * u, 5.5f * u, 10.4f * u, 18.5f * u, strokePaint);
                break;
            }
            case 12: { // Book / Articles
                path.moveTo(12f * u, 6.0f * u);
                path.quadTo(7.5f * u, 4.2f * u, 3.0f * u, 5.5f * u);
                path.lineTo(3.0f * u, 19.0f * u);
                path.quadTo(7.5f * u, 17.8f * u, 12f * u, 19.5f * u);
                path.quadTo(16.5f * u, 17.8f * u, 21.0f * u, 19.0f * u);
                path.lineTo(21.0f * u, 5.5f * u);
                path.quadTo(16.5f * u, 4.2f * u, 12f * u, 6.0f * u);
                c.drawPath(path, strokePaint);
                c.drawLine(12f * u, 6.2f * u, 12f * u, 19.3f * u, strokePaint);
                break;
            }
            case 13: { // Headphones
                rect.set(4.0f * u, 4.0f * u, 20.0f * u, 20.0f * u);
                c.drawArc(rect, 180f, 180f, false, strokePaint);
                rect.set(3.2f * u, 12.2f * u, 7.4f * u, 19.5f * u);
                c.drawRoundRect(rect, 2.0f * u, 2.0f * u, strokePaint);
                rect.set(16.6f * u, 12.2f * u, 20.8f * u, 19.5f * u);
                c.drawRoundRect(rect, 2.0f * u, 2.0f * u, strokePaint);
                break;
            }
            case 14: { // Music Note
                c.drawLine(9.5f * u, 17.5f * u, 9.5f * u, 6.0f * u, strokePaint);
                c.drawLine(19.0f * u, 15.8f * u, 19.0f * u, 4.2f * u, strokePaint);
                c.drawLine(9.5f * u, 6.0f * u, 19.0f * u, 4.2f * u, strokePaint);
                c.drawCircle(7.2f * u, 17.8f * u, 2.6f * u, strokePaint);
                c.drawCircle(16.7f * u, 16.2f * u, 2.6f * u, strokePaint);
                break;
            }
            case 15: { // Play / Video
                rect.set(2.8f * u, 5.0f * u, 21.2f * u, 19.0f * u);
                c.drawRoundRect(rect, 3.4f * u, 3.4f * u, strokePaint);
                path.moveTo(10.2f * u, 9.0f * u);
                path.lineTo(15.8f * u, 12.0f * u);
                path.lineTo(10.2f * u, 15.0f * u);
                path.close();
                c.drawPath(path, fillPaint);
                break;
            }
            case 16: { // Camera
                rect.set(2.8f * u, 7.0f * u, 21.2f * u, 19.5f * u);
                c.drawRoundRect(rect, 3.0f * u, 3.0f * u, strokePaint);
                path.moveTo(8.2f * u, 7.0f * u);
                path.lineTo(9.8f * u, 4.5f * u);
                path.lineTo(14.2f * u, 4.5f * u);
                path.lineTo(15.8f * u, 7.0f * u);
                c.drawPath(path, strokePaint);
                c.drawCircle(12f * u, 13.2f * u, 3.4f * u, strokePaint);
                break;
            }
            case 17: { // Map Pin
                path.moveTo(12f * u, 21.0f * u);
                path.quadTo(5.2f * u, 14.5f * u, 5.2f * u, 9.8f * u);
                rect.set(5.2f * u, 3.0f * u, 18.8f * u, 16.6f * u);
                path.arcTo(rect, 180f, 180f, false);
                path.quadTo(18.8f * u, 14.5f * u, 12f * u, 21.0f * u);
                c.drawPath(path, strokePaint);
                c.drawCircle(12f * u, 9.8f * u, 2.5f * u, strokePaint);
                break;
            }
            case 18: { // Compass
                c.drawCircle(12f * u, 12f * u, 9.2f * u, strokePaint);
                path.moveTo(15.8f * u, 8.2f * u);
                path.lineTo(13.6f * u, 13.6f * u);
                path.lineTo(8.2f * u, 15.8f * u);
                path.lineTo(10.4f * u, 10.4f * u);
                path.close();
                c.drawPath(path, strokePaint);
                break;
            }
            case 19: { // Lightning Bolt
                path.moveTo(13.2f * u, 2.8f * u);
                path.lineTo(5.5f * u, 13.2f * u);
                path.lineTo(11.6f * u, 13.2f * u);
                path.lineTo(10.8f * u, 21.2f * u);
                path.lineTo(18.5f * u, 10.8f * u);
                path.lineTo(12.4f * u, 10.8f * u);
                path.close();
                c.drawPath(path, strokePaint);
                break;
            }
            case 20: { // Heart
                path.moveTo(12f * u, 20.2f * u);
                path.cubicTo(4.0f * u, 15.0f * u, 2.5f * u, 9.5f * u, 5.5f * u, 6.2f * u);
                path.cubicTo(7.8f * u, 3.8f * u, 10.8f * u, 4.8f * u, 12f * u, 7.2f * u);
                path.cubicTo(13.2f * u, 4.8f * u, 16.2f * u, 3.8f * u, 18.5f * u, 6.2f * u);
                path.cubicTo(21.5f * u, 9.5f * u, 20.0f * u, 15.0f * u, 12f * u, 20.2f * u);
                c.drawPath(path, strokePaint);
                break;
            }
            case 21: { // Shield / VPN
                path.moveTo(12f * u, 3.0f * u);
                path.lineTo(19.5f * u, 6.0f * u);
                path.quadTo(19.5f * u, 15.8f * u, 12f * u, 21.0f * u);
                path.quadTo(4.5f * u, 15.8f * u, 4.5f * u, 6.0f * u);
                path.close();
                c.drawPath(path, strokePaint);
                path.reset();
                path.moveTo(9.2f * u, 12.2f * u);
                path.lineTo(11.2f * u, 14.2f * u);
                path.lineTo(15.2f * u, 9.8f * u);
                c.drawPath(path, strokePaint);
                break;
            }
            case 22: { // Cloud
                path.moveTo(7.0f * u, 18.5f * u);
                path.lineTo(17.5f * u, 18.5f * u);
                path.cubicTo(20.5f * u, 18.5f * u, 21.5f * u, 14.2f * u, 18.5f * u, 12.8f * u);
                path.cubicTo(18.5f * u, 8.0f * u, 13.5f * u, 5.8f * u, 10.2f * u, 8.2f * u);
                path.cubicTo(6.8f * u, 7.5f * u, 4.2f * u, 10.2f * u, 5.0f * u, 13.0f * u);
                path.cubicTo(2.5f * u, 14.0f * u, 3.2f * u, 18.5f * u, 7.0f * u, 18.5f * u);
                c.drawPath(path, strokePaint);
                break;
            }
            case 23: { // Folder
                path.moveTo(3.0f * u, 7.2f * u);
                path.lineTo(3.0f * u, 18.5f * u);
                path.quadTo(3.0f * u, 20.0f * u, 4.5f * u, 20.0f * u);
                path.lineTo(19.5f * u, 20.0f * u);
                path.quadTo(21.0f * u, 20.0f * u, 21.0f * u, 18.5f * u);
                path.lineTo(21.0f * u, 9.0f * u);
                path.quadTo(21.0f * u, 7.5f * u, 19.5f * u, 7.5f * u);
                path.lineTo(11.6f * u, 7.5f * u);
                path.lineTo(9.4f * u, 5.0f * u);
                path.lineTo(4.5f * u, 5.0f * u);
                path.quadTo(3.0f * u, 5.0f * u, 3.0f * u, 7.2f * u);
                c.drawPath(path, strokePaint);
                break;
            }
            case 24: { // Calendar
                rect.set(3.2f * u, 5.2f * u, 20.8f * u, 20.5f * u);
                c.drawRoundRect(rect, 2.8f * u, 2.8f * u, strokePaint);
                c.drawLine(3.2f * u, 10.0f * u, 20.8f * u, 10.0f * u, strokePaint);
                c.drawLine(8.0f * u, 3.0f * u, 8.0f * u, 6.8f * u, strokePaint);
                c.drawLine(16.0f * u, 3.0f * u, 16.0f * u, 6.8f * u, strokePaint);
                break;
            }
            case 25: { // Checkmark Circle
                c.drawCircle(12f * u, 12f * u, 9.2f * u, strokePaint);
                path.moveTo(8.0f * u, 12.2f * u);
                path.lineTo(10.8f * u, 15.0f * u);
                path.lineTo(16.2f * u, 9.2f * u);
                c.drawPath(path, strokePaint);
                break;
            }
            case 26: { // Poll / Bar Chart
                c.drawLine(6.0f * u, 19.5f * u, 6.0f * u, 12.5f * u, strokePaint);
                c.drawLine(12.0f * u, 19.5f * u, 12.0f * u, 5.0f * u, strokePaint);
                c.drawLine(18.0f * u, 19.5f * u, 18.0f * u, 9.5f * u, strokePaint);
                break;
            }
            case 27: { // Palette
                c.drawCircle(12f * u, 12f * u, 9.2f * u, strokePaint);
                c.drawCircle(8.5f * u, 9.5f * u, 1.3f * u, fillPaint);
                c.drawCircle(12.5f * u, 7.5f * u, 1.3f * u, fillPaint);
                c.drawCircle(16.0f * u, 10.5f * u, 1.3f * u, fillPaint);
                c.drawCircle(9.5f * u, 15.0f * u, 1.5f * u, fillPaint);
                break;
            }
            case 28: { // Sliders / Controls
                c.drawLine(4.0f * u, 7.5f * u, 20.0f * u, 7.5f * u, strokePaint);
                c.drawLine(4.0f * u, 16.5f * u, 20.0f * u, 16.5f * u, strokePaint);
                c.drawCircle(9.5f * u, 7.5f * u, 2.2f * u, fillPaint);
                c.drawCircle(15.0f * u, 16.5f * u, 2.2f * u, fillPaint);
                break;
            }
            case 29: { // Megaphone / Channel
                path.moveTo(4.0f * u, 9.8f * u);
                path.lineTo(9.2f * u, 9.8f * u);
                path.lineTo(18.5f * u, 5.2f * u);
                path.lineTo(18.5f * u, 18.8f * u);
                path.lineTo(9.2f * u, 14.2f * u);
                path.lineTo(4.0f * u, 14.2f * u);
                path.close();
                c.drawPath(path, strokePaint);
                c.drawLine(7.5f * u, 14.5f * u, 8.8f * u, 19.5f * u, strokePaint);
                break;
            }
            case 30: { // Crown
                path.moveTo(3.5f * u, 18.0f * u);
                path.lineTo(5.0f * u, 7.2f * u);
                path.lineTo(9.5f * u, 12.2f * u);
                path.lineTo(12.0f * u, 5.5f * u);
                path.lineTo(14.5f * u, 12.2f * u);
                path.lineTo(19.0f * u, 7.2f * u);
                path.lineTo(20.5f * u, 18.0f * u);
                path.close();
                c.drawPath(path, strokePaint);
                break;
            }
            case 31: { // Flame / Trending
                path.moveTo(12.2f * u, 3.0f * u);
                path.cubicTo(16.8f * u, 7.5f * u, 19.5f * u, 11.2f * u, 18.5f * u, 15.5f * u);
                path.cubicTo(17.8f * u, 19.0f * u, 15.0f * u, 21.0f * u, 12.0f * u, 21.0f * u);
                path.cubicTo(8.2f * u, 21.0f * u, 5.5f * u, 18.2f * u, 5.5f * u, 14.5f * u);
                path.cubicTo(5.5f * u, 11.2f * u, 7.5f * u, 9.2f * u, 9.2f * u, 7.8f * u);
                path.quadTo(9.6f * u, 11.2f * u, 11.4f * u, 11.5f * u);
                path.quadTo(10.5f * u, 7.0f * u, 12.2f * u, 3.0f * u);
                c.drawPath(path, strokePaint);
                break;
            }
            case 32: { // Bell
                path.moveTo(6.0f * u, 16.5f * u);
                path.lineTo(18.0f * u, 16.5f * u);
                path.quadTo(16.8f * u, 14.5f * u, 16.8f * u, 10.2f * u);
                rect.set(7.2f * u, 4.8f * u, 16.8f * u, 14.4f * u);
                path.arcTo(rect, 0f, -180f, false);
                path.quadTo(7.2f * u, 14.5f * u, 6.0f * u, 16.5f * u);
                c.drawPath(path, strokePaint);
                c.drawLine(10.2f * u, 19.5f * u, 13.8f * u, 19.5f * u, strokePaint);
                break;
            }
            case 33: { // Bookmark
                path.moveTo(6.2f * u, 4.0f * u);
                path.lineTo(17.8f * u, 4.0f * u);
                path.lineTo(17.8f * u, 20.2f * u);
                path.lineTo(12.0f * u, 15.8f * u);
                path.lineTo(6.2f * u, 20.2f * u);
                path.close();
                c.drawPath(path, strokePaint);
                break;
            }
            case 34: { // Briefcase
                rect.set(3.0f * u, 7.8f * u, 21.0f * u, 19.8f * u);
                c.drawRoundRect(rect, 2.6f * u, 2.6f * u, strokePaint);
                rect.set(8.8f * u, 4.2f * u, 15.2f * u, 7.8f * u);
                c.drawRoundRect(rect, 1.4f * u, 1.4f * u, strokePaint);
                c.drawLine(3.2f * u, 13.0f * u, 20.8f * u, 13.0f * u, strokePaint);
                break;
            }
            case 36: { // Magic wand (33h)
                c.drawLine(4.2f * u, 19.8f * u, 14.6f * u, 9.4f * u, strokePaint);
                final float sw = strokePaint.getStrokeWidth();
                strokePaint.setStrokeWidth(sw * 1.5f);
                c.drawLine(14.6f * u, 9.4f * u, 17.0f * u, 7.0f * u, strokePaint);
                strokePaint.setStrokeWidth(sw);
                drawStar4(c, 19.4f * u, 11.6f * u, 2.2f * u, fillPaint);
                drawStar4(c, 12.6f * u, 4.2f * u, 2.0f * u, fillPaint);
                drawStar4(c, 19.8f * u, 3.6f * u, 1.6f * u, fillPaint);
                break;
            }
            case 37: { // Apps grid (33h)
                for (int k = 0; k < 4; k++) {
                    final float x = (k % 2 == 0 ? 3.4f : 13.0f) * u, y = (k < 2 ? 3.4f : 13.0f) * u;
                    rect.set(x, y, x + 7.6f * u, y + 7.6f * u);
                    c.drawRoundRect(rect, 2.2f * u, 2.2f * u, strokePaint);
                }
                break;
            }
            case 38: { // Paper plane (33h)
                path.moveTo(21.0f * u, 3.0f * u);
                path.lineTo(2.8f * u, 10.6f * u);
                path.lineTo(10.0f * u, 13.8f * u);
                path.lineTo(13.2f * u, 21.0f * u);
                path.close();
                c.drawPath(path, strokePaint);
                c.drawLine(10.0f * u, 13.8f * u, 21.0f * u, 3.0f * u, strokePaint);
                break;
            }
            case 39: { // Lock (33h)
                rect.set(5.0f * u, 10.6f * u, 19.0f * u, 21.0f * u);
                c.drawRoundRect(rect, 2.6f * u, 2.6f * u, strokePaint);
                rect.set(8.0f * u, 3.4f * u, 16.0f * u, 13.0f * u);
                c.drawArc(rect, 180f, 180f, false, strokePaint);
                c.drawLine(8.0f * u, 8.2f * u, 8.0f * u, 10.6f * u, strokePaint);
                c.drawLine(16.0f * u, 8.2f * u, 16.0f * u, 10.6f * u, strokePaint);
                c.drawCircle(12f * u, 15.8f * u, 1.3f * u, fillPaint);
                break;
            }
            case 40: { // Chat bubble (33h)
                path.moveTo(12f * u, 3.6f * u);
                path.cubicTo(17.3f * u, 3.6f * u, 21.2f * u, 7.0f * u, 21.2f * u, 11.4f * u);
                path.cubicTo(21.2f * u, 15.8f * u, 17.3f * u, 19.2f * u, 12f * u, 19.2f * u);
                path.cubicTo(10.9f * u, 19.2f * u, 9.9f * u, 19.0f * u, 9.0f * u, 18.8f * u);
                path.lineTo(4.6f * u, 21.0f * u);
                path.lineTo(5.4f * u, 16.8f * u);
                path.cubicTo(3.8f * u, 15.4f * u, 2.8f * u, 13.5f * u, 2.8f * u, 11.4f * u);
                path.cubicTo(2.8f * u, 7.0f * u, 6.7f * u, 3.6f * u, 12f * u, 3.6f * u);
                path.close();
                c.drawPath(path, strokePaint);
                break;
            }
            case 41: { // Gear (33h)
                c.drawCircle(12f * u, 12f * u, 3.0f * u, strokePaint);
                c.drawCircle(12f * u, 12f * u, 7.0f * u, strokePaint);
                for (int k = 0; k < 8; k++) {
                    final double a = Math.PI / 4 * k;
                    final float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
                    c.drawLine((12f + 7.0f * cs) * u, (12f + 7.0f * sn) * u, (12f + 9.3f * cs) * u, (12f + 9.3f * sn) * u, strokePaint);
                }
                break;
            }
            case 35:
            default: { // 3D Cube / Mini-App
                path.moveTo(12f * u, 3.2f * u);
                path.lineTo(20.0f * u, 7.8f * u);
                path.lineTo(20.0f * u, 16.2f * u);
                path.lineTo(12f * u, 20.8f * u);
                path.lineTo(4.0f * u, 16.2f * u);
                path.lineTo(4.0f * u, 7.8f * u);
                path.close();
                c.drawPath(path, strokePaint);
                c.drawLine(4.2f * u, 8.0f * u, 12f * u, 12.2f * u, strokePaint);
                c.drawLine(19.8f * u, 8.0f * u, 12f * u, 12.2f * u, strokePaint);
                c.drawLine(12f * u, 12.2f * u, 12f * u, 20.6f * u, strokePaint);
                break;
            }
        }
    }

    private void drawStar4(Canvas c, float cx, float cy, float r, Paint p) {
        path.reset();
        final float k = r * 0.28f;
        path.moveTo(cx, cy - r);
        path.quadTo(cx + k, cy - k, cx + r, cy);
        path.quadTo(cx + k, cy + k, cx, cy + r);
        path.quadTo(cx - k, cy + k, cx - r, cy);
        path.quadTo(cx - k, cy - k, cx, cy - r);
        path.close();
        c.drawPath(path, p);
    }
}
