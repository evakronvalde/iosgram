package org.telegram.ui.iosgram;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import androidx.core.content.ContextCompat;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R$drawable;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramMusicGlyph extends Drawable {
    public static final int ALBUMS = 2;
    public static final int ARTISTS = 1;
    public static final int CHECK = 10;
    public static final int CHEVRON = 12;
    public static final int CLOSE_SMALL = 18;
    public static final int DOUBLE_NOTE = 19;
    public static final int DOWNLOADED = 4;
    public static final int FORWARD = 7;
    public static final int HEART = 14;
    public static final int HEART_FILL = 15;
    public static final int MORE = 11;
    public static final int PAUSE = 6;
    public static final int PLAY = 5;
    public static final int PLAYLISTS = 0;
    public static final int PLAY_NEXT = 16;
    public static final int PLUS = 9;
    public static final int SEARCH = 13;
    public static final int SHUFFLE = 8;
    public static final int SONGS = 3;
    public static final int TRASH = 17;
    private ColorFilter externalFilter;
    private final Paint fill;
    private float hop;
    private final Path path;
    private final RectF rect;
    private final int sizePx;
    private final Paint stroke;
    private float strokeUnits;
    private final int type;
    private Drawable vector;
    private int vectorColor;

    @Override // android.graphics.drawable.Drawable
    public int getOpacity() {
        return -3;
    }

    public void setSelectionProgress(float r1) {
        this.hop = r1;
        invalidateSelf();
    }

    public static int iosRes(int r0) {
        switch(r0) {
            case 0: goto L42;
            case 1: goto L40;
            case 2: goto L38;
            case 3: goto L36;
            case 4: goto L34;
            case 5: goto L32;
            case 6: goto L30;
            case 7: goto L28;
            case 8: goto L26;
            case 9: goto L24;
            case 10: goto L22;
            case 11: goto L20;
            case 12: goto L18;
            case 13: goto L16;
            case 14: goto L14;
            case 15: goto L12;
            case 16: goto L10;
            case 17: goto L8;
            case 18: goto L6;
            default: goto L3;
        };
    L3:
        return 0;
    L6:
        return R$drawable.ios_components_search_bar_clear;
    L8:
        return R$drawable.ios_chat_context_menu_delete;
    L10:
        return R$drawable.iosgram_mg_playnext;
    L12:
        return R$drawable.iosgram_menu_heart_fill;
    L14:
        return R$drawable.iosgram_menu_heart;
    L16:
        return R$drawable.ios_chat_context_menu_search;
    L18:
        return R$drawable.ios_item_list_disclosurearrow;
    L20:
        return R$drawable.ios_chat_context_menu_more;
    L22:
        return R$drawable.ios_chat_context_menu_check;
    L24:
        return R$drawable.ios_chat_context_menu_add;
    L26:
        return R$drawable.iosgram_mg_shuffle;
    L28:
        return R$drawable.iosgram_mg_forward;
    L30:
        return R$drawable.iosgram_mg_pause;
    L32:
        return R$drawable.iosgram_mg_play;
    L34:
        return R$drawable.ios_chat_context_menu_download;
    L36:
        return R$drawable.iosgram_mg_note;
    L38:
        return R$drawable.iosgram_mg_albums;
    L40:
        return R$drawable.iosgram_mg_mic;
    L42:
        return R$drawable.iosgram_mg_playlist;
    }

    public IosgramMusicGlyph(int r3, int r4, int r5) {
        this.hop = -1.0f;
        Paint r0 = new Paint(1);
        IosFonts.onNewPaint(r0);
        this.stroke = r0;
        Paint r1 = new Paint(1);
        IosFonts.onNewPaint(r1);
        this.fill = r1;
        this.path = new Path();
        this.rect = new RectF();
        this.strokeUnits = 1.9f;
        this.type = r3;
        this.sizePx = AndroidUtilities.dp(r4);
        int r6 = iosRes(r3);
        if (r6 != 0) goto L14;
    L12:
        this.stroke.setStyle(Paint.Style.STROKE);
        this.stroke.setStrokeCap(Paint.Cap.ROUND);
        this.stroke.setStrokeJoin(Paint.Join.ROUND);
        this.fill.setStyle(Paint.Style.FILL);
        setColor(r5);
        return;
    L14:
        Drawable r7 = ContextCompat.getDrawable(ApplicationLoader.applicationContext, r6);     // Catch: Throwable -> L11
        if (r7 != null) goto L8;
        Drawable r8 = null;
    L9:
        this.vector = r8;     // Catch: Throwable -> L11
        goto L12
    L8:
        r8 = r7.mutate();     // Catch: Throwable -> L11
    L11:
        this.vector = null;
        goto L12
    }

    public IosgramMusicGlyph setStrokeUnits(float r1) {
        this.strokeUnits = r1;
        invalidateSelf();
        return this;
    }

    public void setColor(int r4) {
        this.stroke.setColor(r4);
        this.fill.setColor(r4);
        this.vectorColor = r4;
        Drawable r0 = this.vector;
        if (r0 != null) goto L5;
    L7:
        invalidateSelf();
        return;
    L5:
        if (this.externalFilter != null) goto L7;
        r0.setColorFilter(new PorterDuffColorFilter(r4, PorterDuff.Mode.SRC_IN));
        this.vector.setAlpha(Color.alpha(r4));
        goto L7
    }

    @Override // android.graphics.drawable.Drawable
    public void draw(Canvas r29) {
        Rect r2 = getBounds();
        float r3 = Math.min(r2.width(), r2.height()) / 24.0f;
        float r5 = 1.0f;
        if (this.vector == null) goto L12;
        int r4 = this.type;
        if (r4 != 12) goto L8;
        r5 = 1.6f;
    L10:
        float r7 = (12.0f * r3) * r5;
        int r6 = Math.round(r2.centerX() - r7);
        int r8 = Math.round(r2.centerY() - r7);
        int r9 = Math.round((r3 * 24.0f) * r5);
        this.vector.setBounds(r6, r8, r6 + r9, r9 + r8);
        this.vector.draw(r29);
        return;
    L8:
        if (r4 != 10) goto L10;
        r5 = 1.15f;
        goto L10
    L12:
        r29.save();
        float r10 = r3 * 12.0f;
        r29.translate(r2.centerX() - r10, r2.centerY() - r10);
        r29.scale(r3, r3);
        this.stroke.setStrokeWidth(this.strokeUnits);
        this.path.reset();
        switch(this.type) {
            case 0: goto L42;
            case 1: goto L41;
            case 2: goto L40;
            case 3: goto L39;
            case 4: goto L38;
            case 5: goto L37;
            case 6: goto L36;
            case 7: goto L35;
            case 8: goto L34;
            case 9: goto L33;
            case 10: goto L32;
            case 11: goto L31;
            case 12: goto L30;
            case 13: goto L29;
            case 14: goto L25;
            case 15: goto L25;
            case 16: goto L24;
            case 17: goto L23;
            case 18: goto L22;
            case 19: goto L15;
            default: goto L43;
        };
    L15:
        float r11 = this.hop;
        if (r11 >= 0.0f) goto L18;
    L20:
        float r12 = 0.0f;
        float r13 = 0.0f;
        float r14 = 0.0f;
    L21:
        this.stroke.setStrokeWidth(this.strokeUnits);
        r29.save();
        r29.rotate(-18.0f, 6.6f, 18.4f + r12);
        this.rect.set(3.0f, 16.2f + r12, 10.0f, 20.6f + r12);
        r29.drawOval(this.rect, this.fill);
        r29.restore();
        r29.save();
        r29.rotate(-18.0f, 16.6f, 16.4f + r13);
        this.rect.set(13.0f, 14.2f + r13, 20.0f, 18.6f + r13);
        r29.drawOval(this.rect, this.fill);
        r29.restore();
        r29.drawLine(9.4f, 17.6f + r12, 9.4f, (6.2f + r12) + r14, this.stroke);
        r29.drawLine(19.4f, r13 + 15.6f, 19.4f, (4.2f + r13) - r14, this.stroke);
        this.path.moveTo(9.4f - (this.strokeUnits / 2.0f), (4.4f + r12) + r14);
        this.path.lineTo((this.strokeUnits / 2.0f) + 19.4f, (2.4f + r13) - r14);
        this.path.lineTo((this.strokeUnits / 2.0f) + 19.4f, (r13 + 5.6f) - r14);
        this.path.lineTo(9.4f - (this.strokeUnits / 2.0f), (r12 + 7.6f) + r14);
        this.path.close();
        r29.drawPath(this.path, this.fill);
        goto L43
    L18:
        if (r11 >= 1.0f) goto L20;
        float r15 = ((float) Math.sin(((double) Math.min(1.0f, r11 / 0.6f)) * 3.141592653589793d)) * (-3.2f);
        float r16 = ((float) Math.sin(((double) Math.min(1.0f, Math.max(0.0f, (this.hop - 0.25f) / 0.6f))) * 3.141592653589793d)) * (-3.2f);
        r12 = r15;
        r13 = r16;
        r14 = (r15 - r16) * 0.5f;
        goto L21
    L22:
        r29.drawLine(7.0f, 7.0f, 17.0f, 17.0f, this.stroke);
        r29.drawLine(17.0f, 7.0f, 7.0f, 17.0f, this.stroke);
        goto L43
    L23:
        r29.drawLine(4.0f, 6.5f, 20.0f, 6.5f, this.stroke);
        this.path.moveTo(9.0f, 6.5f);
        this.path.lineTo(9.5f, 3.8f);
        this.path.lineTo(14.5f, 3.8f);
        this.path.lineTo(15.0f, 6.5f);
        this.path.moveTo(6.0f, 6.5f);
        this.path.lineTo(7.0f, 20.2f);
        this.path.lineTo(17.0f, 20.2f);
        this.path.lineTo(18.0f, 6.5f);
        r29.drawPath(this.path, this.stroke);
        goto L43
    L24:
        r29.drawLine(3.0f, 6.0f, 15.0f, 6.0f, this.stroke);
        r29.drawLine(3.0f, 11.5f, 11.0f, 11.5f, this.stroke);
        r29.drawLine(3.0f, 17.0f, 11.0f, 17.0f, this.stroke);
        this.path.moveTo(14.5f, 10.5f);
        this.path.lineTo(21.0f, 14.25f);
        this.path.lineTo(14.5f, 18.0f);
        this.path.close();
        r29.drawPath(this.path, this.fill);
        goto L43
    L25:
        this.path.moveTo(12.0f, 20.2f);
        this.path.cubicTo(5.5f, 15.8f, 3.0f, 12.6f, 3.0f, 9.2f);
        this.path.cubicTo(3.0f, 6.3f, 5.1f, 4.2f, 7.8f, 4.2f);
        this.path.cubicTo(9.6f, 4.2f, 11.1f, 5.2f, 12.0f, 6.8f);
        this.path.cubicTo(12.9f, 5.2f, 14.4f, 4.2f, 16.2f, 4.2f);
        this.path.cubicTo(18.9f, 4.2f, 21.0f, 6.3f, 21.0f, 9.2f);
        this.path.cubicTo(21.0f, 12.6f, 18.5f, 15.8f, 12.0f, 20.2f);
        this.path.close();
        if (this.type != 15) goto L28;
        r29.drawPath(this.path, this.fill);
    L28:
        r29.drawPath(this.path, this.stroke);
        goto L43
    L29:
        r29.drawCircle(10.5f, 10.5f, 6.2f, this.stroke);
        r29.drawLine(15.2f, 15.2f, 20.0f, 20.0f, this.stroke);
        goto L43
    L30:
        this.path.moveTo(9.5f, 5.5f);
        this.path.lineTo(16.0f, 12.0f);
        this.path.lineTo(9.5f, 18.5f);
        r29.drawPath(this.path, this.stroke);
        goto L43
    L31:
        r29.drawCircle(5.5f, 12.0f, 1.75f, this.fill);
        r29.drawCircle(12.0f, 12.0f, 1.75f, this.fill);
        r29.drawCircle(18.5f, 12.0f, 1.75f, this.fill);
        goto L43
    L32:
        this.path.moveTo(6.0f, 12.5f);
        this.path.lineTo(10.0f, 16.5f);
        this.path.lineTo(18.0f, 8.0f);
        r29.drawPath(this.path, this.stroke);
        goto L43
    L33:
        r29.drawLine(12.0f, 5.0f, 12.0f, 19.0f, this.stroke);
        r29.drawLine(5.0f, 12.0f, 19.0f, 12.0f, this.stroke);
        goto L43
    L34:
        this.path.moveTo(3.0f, 7.0f);
        this.path.lineTo(6.0f, 7.0f);
        this.path.cubicTo(11.0f, 7.0f, 12.0f, 17.0f, 17.0f, 17.0f);
        this.path.lineTo(20.5f, 17.0f);
        this.path.moveTo(3.0f, 17.0f);
        this.path.lineTo(6.0f, 17.0f);
        this.path.cubicTo(11.0f, 17.0f, 12.0f, 7.0f, 17.0f, 7.0f);
        this.path.lineTo(20.5f, 7.0f);
        this.path.moveTo(18.2f, 4.6f);
        this.path.lineTo(20.8f, 7.0f);
        this.path.lineTo(18.2f, 9.4f);
        this.path.moveTo(18.2f, 14.6f);
        this.path.lineTo(20.8f, 17.0f);
        this.path.lineTo(18.2f, 19.4f);
        r29.drawPath(this.path, this.stroke);
        goto L43
    L35:
        this.stroke.setStrokeWidth(1.4f);
        this.path.moveTo(2.5f, 6.5f);
        this.path.lineTo(11.5f, 12.0f);
        this.path.lineTo(2.5f, 17.5f);
        this.path.close();
        this.path.moveTo(12.0f, 6.5f);
        this.path.lineTo(21.0f, 12.0f);
        this.path.lineTo(12.0f, 17.5f);
        this.path.close();
        r29.drawPath(this.path, this.fill);
        r29.drawPath(this.path, this.stroke);
        goto L43
    L36:
        this.rect.set(6.2f, 4.5f, 10.2f, 19.5f);
        r29.drawRoundRect(this.rect, 1.2f, 1.2f, this.fill);
        this.rect.set(13.8f, 4.5f, 17.8f, 19.5f);
        r29.drawRoundRect(this.rect, 1.2f, 1.2f, this.fill);
        goto L43
    L37:
        this.path.moveTo(7.0f, 4.2f);
        this.path.lineTo(19.5f, 12.0f);
        this.path.lineTo(7.0f, 19.8f);
        this.path.close();
        this.stroke.setStrokeWidth(1.6f);
        r29.drawPath(this.path, this.fill);
        r29.drawPath(this.path, this.stroke);
        goto L43
    L38:
        r29.drawCircle(12.0f, 12.0f, 9.2f, this.stroke);
        r29.drawLine(12.0f, 7.0f, 12.0f, 16.2f, this.stroke);
        this.path.moveTo(8.2f, 12.6f);
        this.path.lineTo(12.0f, 16.4f);
        this.path.lineTo(15.8f, 12.6f);
        r29.drawPath(this.path, this.stroke);
        goto L43
    L39:
        r29.save();
        r29.rotate(-20.0f, 8.5f, 17.5f);
        this.rect.set(5.0f, 15.2f, 12.0f, 19.8f);
        r29.drawOval(this.rect, this.fill);
        r29.restore();
        r29.drawLine(11.2f, 17.4f, 11.2f, 3.6f, this.stroke);
        this.path.moveTo(11.2f, 3.0f);
        this.path.lineTo(18.5f, 5.6f);
        this.path.lineTo(18.5f, 9.2f);
        this.path.lineTo(11.2f, 6.8f);
        this.path.close();
        r29.drawPath(this.path, this.fill);
        goto L43
    L40:
        this.rect.set(3.5f, 8.5f, 20.5f, 21.0f);
        r29.drawRoundRect(this.rect, 2.5f, 2.5f, this.stroke);
        r29.drawLine(5.5f, 5.4f, 18.5f, 5.4f, this.stroke);
        r29.drawLine(7.5f, 2.4f, 16.5f, 2.4f, this.stroke);
        goto L43
    L41:
        r29.drawCircle(15.0f, 8.5f, 4.6f, this.stroke);
        this.stroke.setStrokeWidth(this.strokeUnits * 1.35f);
        r29.drawLine(11.6f, 12.2f, 5.0f, 19.5f, this.stroke);
        goto L43
    L42:
        r29.drawLine(3.0f, 6.0f, 14.0f, 6.0f, this.stroke);
        r29.drawLine(3.0f, 11.0f, 14.0f, 11.0f, this.stroke);
        r29.drawLine(3.0f, 16.0f, 10.0f, 16.0f, this.stroke);
        r29.drawCircle(16.6f, 18.0f, 2.6f, this.fill);
        r29.drawLine(19.2f, 18.0f, 19.2f, 5.5f, this.stroke);
        r29.drawLine(19.2f, 5.5f, 22.0f, 7.0f, this.stroke);
    L43:
        r29.restore();
    }

    @Override // android.graphics.drawable.Drawable
    public int getIntrinsicWidth() {
        return this.sizePx;
    }

    @Override // android.graphics.drawable.Drawable
    public int getIntrinsicHeight() {
        return this.sizePx;
    }

    @Override // android.graphics.drawable.Drawable
    public void setAlpha(int r2) {
        this.stroke.setAlpha(r2);
        this.fill.setAlpha(r2);
        Drawable r1 = this.vector;
        if (r1 == null) goto L6;
        r1.setAlpha(r2);
        return;
    }

    @Override // android.graphics.drawable.Drawable
    public void setColorFilter(ColorFilter r3) {
        this.stroke.setColorFilter(r3);
        this.fill.setColorFilter(r3);
        this.externalFilter = r3;
        Drawable r0 = this.vector;
        if (r0 == null) goto L8;
        if (r3 != null) goto L6;
        r3 = new PorterDuffColorFilter(this.vectorColor, PorterDuff.Mode.SRC_IN);
    L6:
        r0.setColorFilter(r3);
        return;
    }
}
