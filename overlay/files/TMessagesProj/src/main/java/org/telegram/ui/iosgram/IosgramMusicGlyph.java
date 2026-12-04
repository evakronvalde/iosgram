package org.telegram.ui.iosgram;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import org.telegram.messenger.AndroidUtilities;

/** F4.4: SF Symbols-like glyphs of the «Моя музыка» screens, drawn in a 24-unit box. */
public class IosgramMusicGlyph extends Drawable {

    public static final int PLAYLISTS = 0, ARTISTS = 1, ALBUMS = 2, SONGS = 3, DOWNLOADED = 4, PLAY = 5, PAUSE = 6,
        FORWARD = 7, SHUFFLE = 8, PLUS = 9, CHECK = 10, MORE = 11, CHEVRON = 12, SEARCH = 13, HEART = 14, HEART_FILL = 15,
        PLAY_NEXT = 16, TRASH = 17, CLOSE_SMALL = 18, DOUBLE_NOTE = 19, FOLDERS = 20;

    /** #70 J6: selection progress of the «Музыка» tab (0…1): the two notes hop one after the other. */
    private float hop = -1f;

    public void setSelectionProgress(float t) {
        hop = t;
        invalidateSelf();
    }

    private final int type;
    private final int sizePx;
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private float strokeUnits = 1.9f;

    /** #73 N12: the iOS asset of a glyph (Telegram-iOS context-menu / music-player set, see tools/gen_music_glyphs.py), 0 = drawn here. */
    public static int iosRes(int type) {
        switch (type) {
            case PLAYLISTS: return org.telegram.messenger.R.drawable.iosgram_mg_playlist;
            case ARTISTS: return org.telegram.messenger.R.drawable.iosgram_mg_mic;
            case ALBUMS: return org.telegram.messenger.R.drawable.iosgram_mg_albums;
            case SONGS: return org.telegram.messenger.R.drawable.iosgram_mg_note;
            case DOWNLOADED: return org.telegram.messenger.R.drawable.ios_chat_context_menu_download;
            case PLAY: return org.telegram.messenger.R.drawable.iosgram_mg_play;
            case PAUSE: return org.telegram.messenger.R.drawable.iosgram_mg_pause;
            case FORWARD: return org.telegram.messenger.R.drawable.iosgram_mg_forward;
            case SHUFFLE: return org.telegram.messenger.R.drawable.iosgram_mg_shuffle;
            case PLUS: return org.telegram.messenger.R.drawable.ios_chat_context_menu_add;
            case CHECK: return org.telegram.messenger.R.drawable.ios_chat_context_menu_check;
            case MORE: return org.telegram.messenger.R.drawable.ios_chat_context_menu_more;
            case CHEVRON: return org.telegram.messenger.R.drawable.ios_item_list_disclosurearrow;
            case SEARCH: return org.telegram.messenger.R.drawable.ios_chat_context_menu_search;
            case HEART: return org.telegram.messenger.R.drawable.iosgram_menu_heart;
            case HEART_FILL: return org.telegram.messenger.R.drawable.iosgram_menu_heart_fill;
            case PLAY_NEXT: return org.telegram.messenger.R.drawable.iosgram_mg_playnext;
            case TRASH: return org.telegram.messenger.R.drawable.ios_chat_context_menu_delete;
            case CLOSE_SMALL: return org.telegram.messenger.R.drawable.ios_components_search_bar_clear;
            case FOLDERS: return org.telegram.messenger.R.drawable.ios_item_list_icons_folder; // 33g: «локальные папки»
        }
        return 0;
    }

    private Drawable vector;
    private int vectorColor;
    private ColorFilter externalFilter;

    public IosgramMusicGlyph(int type, int sizeDp, int color) {
        this.type = type;
        this.sizePx = AndroidUtilities.dp(sizeDp);
        final int res = org.telegram.ui.ios.chat.IosChatMetrics.ENABLED ? iosRes(type) : 0;
        if (res != 0) {
            try {
                final Drawable d = androidx.core.content.ContextCompat.getDrawable(org.telegram.messenger.ApplicationLoader.applicationContext, res);
                vector = d == null ? null : d.mutate();
            } catch (Throwable ignore) {
                vector = null;
            }
        }
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        setColor(color);
    }

    public IosgramMusicGlyph setStrokeUnits(float units) {
        strokeUnits = units;
        invalidateSelf();
        return this;
    }

    public void setColor(int color) {
        stroke.setColor(color);
        fill.setColor(color);
        vectorColor = color;
        if (vector != null && externalFilter == null) {
            vector.setColorFilter(new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN));
            vector.setAlpha(android.graphics.Color.alpha(color));
        }
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        final android.graphics.Rect b = getBounds();
        final float s = Math.min(b.width(), b.height()) / 24f;
        if (vector != null) {
            // the iOS chevron / check are small inside their 24 box: grow them to the size the drawn ones had
            final float k = type == CHEVRON ? 1.6f : type == CHECK ? 1.15f : 1f;
            final int l = Math.round(b.centerX() - 12 * s * k), t = Math.round(b.centerY() - 12 * s * k), z = Math.round(24 * s * k);
            vector.setBounds(l, t, l + z, t + z);
            vector.draw(canvas);
            return;
        }
        canvas.save();
        canvas.translate(b.centerX() - 12 * s, b.centerY() - 12 * s);
        canvas.scale(s, s);
        stroke.setStrokeWidth(strokeUnits);
        path.reset();
        switch (type) {
            case PLAYLISTS:
                canvas.drawLine(3, 6, 14, 6, stroke);
                canvas.drawLine(3, 11, 14, 11, stroke);
                canvas.drawLine(3, 16, 10, 16, stroke);
                canvas.drawCircle(16.6f, 18f, 2.6f, fill);
                canvas.drawLine(19.2f, 18f, 19.2f, 5.5f, stroke);
                canvas.drawLine(19.2f, 5.5f, 22f, 7f, stroke);
                break;
            case ARTISTS:
                canvas.drawCircle(15f, 8.5f, 4.6f, stroke);
                stroke.setStrokeWidth(strokeUnits * 1.35f);
                canvas.drawLine(11.6f, 12.2f, 5f, 19.5f, stroke);
                break;
            case ALBUMS:
                rect.set(3.5f, 8.5f, 20.5f, 21f);
                canvas.drawRoundRect(rect, 2.5f, 2.5f, stroke);
                canvas.drawLine(5.5f, 5.4f, 18.5f, 5.4f, stroke);
                canvas.drawLine(7.5f, 2.4f, 16.5f, 2.4f, stroke);
                break;
            case DOUBLE_NOTE: { // ♫ (SF music.note.2 proportions): two heads, two stems, one slanted beam
                float h1 = 0, h2 = 0, tilt = 0;
                if (hop >= 0 && hop < 1) {
                    // left note hops first, the right one follows; the beam tilts with them
                    h1 = -3.2f * (float) Math.sin(Math.PI * Math.min(1f, hop / 0.6f));
                    final float t2 = Math.max(0f, (hop - 0.25f) / 0.6f);
                    h2 = -3.2f * (float) Math.sin(Math.PI * Math.min(1f, t2));
                    tilt = (h1 - h2) * 0.5f;
                }
                stroke.setStrokeWidth(strokeUnits);
                canvas.save();
                canvas.rotate(-18, 6.6f, 18.4f + h1);
                rect.set(3.0f, 16.2f + h1, 10.0f, 20.6f + h1);
                canvas.drawOval(rect, fill);
                canvas.restore();
                canvas.save();
                canvas.rotate(-18, 16.6f, 16.4f + h2);
                rect.set(13.0f, 14.2f + h2, 20.0f, 18.6f + h2);
                canvas.drawOval(rect, fill);
                canvas.restore();
                canvas.drawLine(9.4f, 17.6f + h1, 9.4f, 6.2f + h1 + tilt, stroke);
                canvas.drawLine(19.4f, 15.6f + h2, 19.4f, 4.2f + h2 - tilt, stroke);
                path.moveTo(9.4f - strokeUnits / 2f, 4.4f + h1 + tilt);
                path.lineTo(19.4f + strokeUnits / 2f, 2.4f + h2 - tilt);
                path.lineTo(19.4f + strokeUnits / 2f, 5.6f + h2 - tilt);
                path.lineTo(9.4f - strokeUnits / 2f, 7.6f + h1 + tilt);
                path.close();
                canvas.drawPath(path, fill);
                break;
            }
            case SONGS:
                canvas.save();
                canvas.rotate(-20, 8.5f, 17.5f);
                rect.set(5f, 15.2f, 12f, 19.8f);
                canvas.drawOval(rect, fill);
                canvas.restore();
                canvas.drawLine(11.2f, 17.4f, 11.2f, 3.6f, stroke);
                path.moveTo(11.2f, 3f);
                path.lineTo(18.5f, 5.6f);
                path.lineTo(18.5f, 9.2f);
                path.lineTo(11.2f, 6.8f);
                path.close();
                canvas.drawPath(path, fill);
                break;
            case DOWNLOADED:
                canvas.drawCircle(12, 12, 9.2f, stroke);
                canvas.drawLine(12, 7, 12, 16.2f, stroke);
                path.moveTo(8.2f, 12.6f);
                path.lineTo(12, 16.4f);
                path.lineTo(15.8f, 12.6f);
                canvas.drawPath(path, stroke);
                break;
            case PLAY:
                path.moveTo(7, 4.2f);
                path.lineTo(19.5f, 12);
                path.lineTo(7, 19.8f);
                path.close();
                stroke.setStrokeWidth(1.6f);
                canvas.drawPath(path, fill);
                canvas.drawPath(path, stroke);
                break;
            case PAUSE:
                rect.set(6.2f, 4.5f, 10.2f, 19.5f);
                canvas.drawRoundRect(rect, 1.2f, 1.2f, fill);
                rect.set(13.8f, 4.5f, 17.8f, 19.5f);
                canvas.drawRoundRect(rect, 1.2f, 1.2f, fill);
                break;
            case FORWARD:
                stroke.setStrokeWidth(1.4f);
                path.moveTo(2.5f, 6.5f);
                path.lineTo(11.5f, 12);
                path.lineTo(2.5f, 17.5f);
                path.close();
                path.moveTo(12, 6.5f);
                path.lineTo(21, 12);
                path.lineTo(12, 17.5f);
                path.close();
                canvas.drawPath(path, fill);
                canvas.drawPath(path, stroke);
                break;
            case SHUFFLE:
                path.moveTo(3, 7);
                path.lineTo(6, 7);
                path.cubicTo(11, 7, 12, 17, 17, 17);
                path.lineTo(20.5f, 17);
                path.moveTo(3, 17);
                path.lineTo(6, 17);
                path.cubicTo(11, 17, 12, 7, 17, 7);
                path.lineTo(20.5f, 7);
                path.moveTo(18.2f, 4.6f);
                path.lineTo(20.8f, 7);
                path.lineTo(18.2f, 9.4f);
                path.moveTo(18.2f, 14.6f);
                path.lineTo(20.8f, 17);
                path.lineTo(18.2f, 19.4f);
                canvas.drawPath(path, stroke);
                break;
            case PLUS:
                canvas.drawLine(12, 5, 12, 19, stroke);
                canvas.drawLine(5, 12, 19, 12, stroke);
                break;
            case CHECK:
                path.moveTo(6, 12.5f);
                path.lineTo(10, 16.5f);
                path.lineTo(18, 8);
                canvas.drawPath(path, stroke);
                break;
            case MORE:
                canvas.drawCircle(5.5f, 12, 1.75f, fill);
                canvas.drawCircle(12, 12, 1.75f, fill);
                canvas.drawCircle(18.5f, 12, 1.75f, fill);
                break;
            case CHEVRON:
                path.moveTo(9.5f, 5.5f);
                path.lineTo(16, 12);
                path.lineTo(9.5f, 18.5f);
                canvas.drawPath(path, stroke);
                break;
            case SEARCH:
                canvas.drawCircle(10.5f, 10.5f, 6.2f, stroke);
                canvas.drawLine(15.2f, 15.2f, 20f, 20f, stroke);
                break;
            case HEART:
            case HEART_FILL:
                path.moveTo(12, 20.2f);
                path.cubicTo(5.5f, 15.8f, 3, 12.6f, 3, 9.2f);
                path.cubicTo(3, 6.3f, 5.1f, 4.2f, 7.8f, 4.2f);
                path.cubicTo(9.6f, 4.2f, 11.1f, 5.2f, 12, 6.8f);
                path.cubicTo(12.9f, 5.2f, 14.4f, 4.2f, 16.2f, 4.2f);
                path.cubicTo(18.9f, 4.2f, 21, 6.3f, 21, 9.2f);
                path.cubicTo(21, 12.6f, 18.5f, 15.8f, 12, 20.2f);
                path.close();
                if (type == HEART_FILL) {
                    canvas.drawPath(path, fill);
                }
                canvas.drawPath(path, stroke);
                break;
            case PLAY_NEXT:
                canvas.drawLine(3, 6, 15, 6, stroke);
                canvas.drawLine(3, 11.5f, 11, 11.5f, stroke);
                canvas.drawLine(3, 17, 11, 17, stroke);
                path.moveTo(14.5f, 10.5f);
                path.lineTo(21, 14.25f);
                path.lineTo(14.5f, 18f);
                path.close();
                canvas.drawPath(path, fill);
                break;
            case TRASH:
                canvas.drawLine(4, 6.5f, 20, 6.5f, stroke);
                path.moveTo(9, 6.5f);
                path.lineTo(9.5f, 3.8f);
                path.lineTo(14.5f, 3.8f);
                path.lineTo(15, 6.5f);
                path.moveTo(6, 6.5f);
                path.lineTo(7, 20.2f);
                path.lineTo(17, 20.2f);
                path.lineTo(18, 6.5f);
                canvas.drawPath(path, stroke);
                break;
            case CLOSE_SMALL:
                canvas.drawLine(7, 7, 17, 17, stroke);
                canvas.drawLine(17, 7, 7, 17, stroke);
                break;
        }
        canvas.restore();
    }

    @Override
    public int getIntrinsicWidth() {
        return sizePx;
    }

    @Override
    public int getIntrinsicHeight() {
        return sizePx;
    }

    @Override
    public void setAlpha(int alpha) {
        stroke.setAlpha(alpha);
        fill.setAlpha(alpha);
        if (vector != null) vector.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        stroke.setColorFilter(colorFilter);
        fill.setColorFilter(colorFilter);
        externalFilter = colorFilter;
        if (vector != null) {
            vector.setColorFilter(colorFilter != null ? colorFilter : new android.graphics.PorterDuffColorFilter(vectorColor, android.graphics.PorterDuff.Mode.SRC_IN));
        }
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
