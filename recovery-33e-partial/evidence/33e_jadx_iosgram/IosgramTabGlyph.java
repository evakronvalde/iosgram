package org.telegram.ui.iosgram;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramTabGlyph extends Drawable {
    public static final int GLYPH_NEWSPAPER = -1;
    public static final int MINI_APP_ICON_COUNT = 36;
    private int alpha;
    private final Paint fillPaint;
    private final int kind;
    private final Path path;
    private final RectF rect;
    private final int sizeDp;
    private final Paint strokePaint;

    @Override // android.graphics.drawable.Drawable
    public int getOpacity() {
        return -3;
    }

    public IosgramTabGlyph(int r4, int r5) {
        Paint r0 = new Paint(1);
        IosFonts.onNewPaint(r0);
        this.strokePaint = r0;
        Paint r2 = new Paint(1);
        IosFonts.onNewPaint(r2);
        this.fillPaint = r2;
        this.path = new Path();
        this.rect = new RectF();
        this.alpha = 255;
        this.kind = r4;
        this.sizeDp = r5;
        r0.setStyle(Paint.Style.STROKE);
        r0.setStrokeCap(Paint.Cap.ROUND);
        r0.setStrokeJoin(Paint.Join.ROUND);
        r0.setColor(-1);
        r2.setStyle(Paint.Style.FILL);
        r2.setColor(-1);
    }

    public static Drawable forFeed() {
        return new IosgramTabGlyph(-1, 30);
    }

    public static Drawable forMiniApp(int r2) {
        return new IosgramTabGlyph(normalizeMiniAppIndex(r2), 30);
    }

    public static Drawable forMiniAppPreview(int r1, int r2) {
        return new IosgramTabGlyph(normalizeMiniAppIndex(r1), r2);
    }

    public static int normalizeMiniAppIndex(int r0) {
        if (r0 >= 0) goto L6;
        return 0;
    L6:
        return r0 % 36;
    }

    @Override // android.graphics.drawable.Drawable
    public int getIntrinsicWidth() {
        return AndroidUtilities.dp(this.sizeDp);
    }

    @Override // android.graphics.drawable.Drawable
    public int getIntrinsicHeight() {
        return AndroidUtilities.dp(this.sizeDp);
    }

    @Override // android.graphics.drawable.Drawable
    public void setAlpha(int r2) {
        this.alpha = r2;
        this.strokePaint.setAlpha(r2);
        this.fillPaint.setAlpha(r2);
        invalidateSelf();
    }

    @Override // android.graphics.drawable.Drawable
    public void setColorFilter(ColorFilter r2) {
        this.strokePaint.setColorFilter(r2);
        this.fillPaint.setColorFilter(r2);
        invalidateSelf();
    }

    @Override // android.graphics.drawable.Drawable
    public Drawable mutate() {
        return new IosgramTabGlyph(this.kind, this.sizeDp);
    }

    @Override // android.graphics.drawable.Drawable
    public void draw(Canvas r7) {
        Rect r0 = getBounds();
        if (r0.isEmpty() == false) goto L5;
        return;
    L5:
        float r1 = r0.width();
        float r2 = r0.height();
        float r3 = Math.min(r1, r2) * 0.78f;
        float r4 = r0.left + ((r1 - r3) * 0.5f);
        float r5 = r0.top + ((r2 - r3) * 0.5f);
        float r6 = r3 / 24.0f;
        this.strokePaint.setStrokeWidth(Math.max(AndroidUtilities.dpf2(1.75f), 2.05f * r6));
        this.strokePaint.setAlpha(this.alpha);
        this.fillPaint.setAlpha(this.alpha);
        r7.save();
        r7.translate(r4, r5);
        this.path.reset();
        int r8 = this.kind;
        if (r8 != (-1)) goto L8;
        drawNewspaper(r7, r6);
    L9:
        r7.restore();
        return;
    L8:
        drawMiniAppIcon(r7, r6, normalizeMiniAppIndex(r8));
        goto L9
    }

    private void drawNewspaper(Canvas r14, float r15) {
        float r3 = 18.2f * r15;
        float r4 = 20.5f * r15;
        this.rect.set(2.5f * r15, 3.5f * r15, r3, r4);
        float r1 = 2.4f * r15;
        r14.drawRoundRect(this.rect, r1, r1, this.strokePaint);
        this.path.reset();
        float r2 = 7.2f * r15;
        this.path.moveTo(r3, r2);
        this.path.lineTo(20.6f * r15, r2);
        float r5 = 21.5f * r15;
        this.rect.set(17.8f * r15, r2, r5, r4);
        this.path.moveTo(r3, r2);
        this.path.lineTo(20.2f * r15, r2);
        this.path.quadTo(r5, r2, r5, 8.6f * r15);
        this.path.lineTo(r5, 18.5f * r15);
        this.path.quadTo(r5, r4, 19.5f * r15, r4);
        this.path.lineTo(16.8f * r15, r4);
        r14.drawPath(this.path, this.strokePaint);
        this.rect.set(5.6f * r15, 6.8f * r15, 10.6f * r15, 11.2f * r15);
        float r6 = 1.0f * r15;
        r14.drawRoundRect(this.rect, r6, r6, this.fillPaint);
        float r7 = r15 * 12.6f;
        float r8 = r15 * 7.6f;
        float r9 = r15 * 15.2f;
        r14.drawLine(r7, r8, r9, r8, this.strokePaint);
        float r10 = r15 * 10.8f;
        r14.drawLine(r7, r10, r9, r10, this.strokePaint);
        float r11 = r15 * 5.8f;
        float r12 = r15 * 14.3f;
        r14.drawLine(r11, r12, r9, r12, this.strokePaint);
        float r13 = r15 * 17.3f;
        r14.drawLine(r11, r13, r15 * 13.4f, r13, this.strokePaint);
    }

    private void drawMiniAppIcon(Canvas r43, float r44, int r45) {
        switch(r45) {
            case 0: goto L86;
            case 1: goto L84;
            case 2: goto L82;
            case 3: goto L80;
            case 4: goto L78;
            case 5: goto L76;
            case 6: goto L74;
            case 7: goto L60;
            case 8: goto L58;
            case 9: goto L56;
            case 10: goto L54;
            case 11: goto L52;
            case 12: goto L50;
            case 13: goto L48;
            case 14: goto L46;
            case 15: goto L44;
            case 16: goto L42;
            case 17: goto L40;
            case 18: goto L38;
            case 19: goto L36;
            case 20: goto L34;
            case 21: goto L32;
            case 22: goto L30;
            case 23: goto L28;
            case 24: goto L26;
            case 25: goto L24;
            case 26: goto L22;
            case 27: goto L20;
            case 28: goto L18;
            case 29: goto L16;
            case 30: goto L14;
            case 31: goto L12;
            case 32: goto L10;
            case 33: goto L8;
            case 34: goto L6;
            default: goto L4;
        };
    L4:
        float r3 = r44 * 12.0f;
        this.path.moveTo(r3, 3.2f * r44);
        float r4 = 20.0f * r44;
        float r6 = 7.8f * r44;
        this.path.lineTo(r4, r6);
        float r7 = 16.2f * r44;
        this.path.lineTo(r4, r7);
        this.path.lineTo(r3, 20.8f * r44);
        float r2 = r44 * 4.0f;
        this.path.lineTo(r2, r7);
        this.path.lineTo(r2, r6);
        this.path.close();
        r43.drawPath(this.path, this.strokePaint);
        float r5 = r44 * 8.0f;
        float r8 = r44 * 12.2f;
        r43.drawLine(4.2f * r44, r5, r3, r8, this.strokePaint);
        r43.drawLine(r44 * 19.8f, r5, r3, r8, this.strokePaint);
        r43.drawLine(r3, r8, r3, 20.6f * r44, this.strokePaint);
        return;
    L6:
        float r9 = 7.8f * r44;
        this.rect.set(r44 * 3.0f, r9, 21.0f * r44, 19.8f * r44);
        float r10 = 2.6f * r44;
        r43.drawRoundRect(this.rect, r10, r10, this.strokePaint);
        this.rect.set(8.8f * r44, 4.2f * r44, 15.2f * r44, r9);
        float r11 = 1.4f * r44;
        r43.drawRoundRect(this.rect, r11, r11, this.strokePaint);
        float r12 = 13.0f * r44;
        r43.drawLine(3.2f * r44, r12, 20.8f * r44, r12, this.strokePaint);
        return;
    L8:
        float r13 = 6.2f * r44;
        float r14 = r44 * 4.0f;
        this.path.moveTo(r13, r14);
        float r15 = 17.8f * r44;
        this.path.lineTo(r15, r14);
        float r16 = 20.2f * r44;
        this.path.lineTo(r15, r16);
        this.path.lineTo(r44 * 12.0f, r44 * 15.8f);
        this.path.lineTo(r13, r16);
        this.path.close();
        r43.drawPath(this.path, this.strokePaint);
        return;
    L10:
        float r17 = 6.0f * r44;
        float r18 = 16.5f * r44;
        this.path.moveTo(r17, r18);
        this.path.lineTo(18.0f * r44, r18);
        float r19 = 16.8f * r44;
        float r110 = 14.5f * r44;
        float r20 = 10.2f * r44;
        this.path.quadTo(r19, r110, r19, r20);
        float r21 = 7.2f * r44;
        this.rect.set(r21, 4.8f * r44, r19, 14.4f * r44);
        this.path.arcTo(this.rect, 0.0f, -180.0f, false);
        this.path.quadTo(r21, r110, r17, r18);
        r43.drawPath(this.path, this.strokePaint);
        float r22 = r44 * 19.5f;
        r43.drawLine(r20, r22, 13.8f * r44, r22, this.strokePaint);
        return;
    L12:
        float r23 = 12.2f * r44;
        float r24 = r44 * 3.0f;
        this.path.moveTo(r23, r24);
        float r29 = r44 * 7.5f;
        float r28 = r44 * 11.2f;
        this.path.cubicTo(r44 * 16.8f, r29, r44 * 19.5f, r28, 18.5f * r44, r44 * 15.5f);
        float r34 = r44 * 21.0f;
        this.path.cubicTo(r44 * 17.8f, r44 * 19.0f, r44 * 15.0f, r34, r44 * 12.0f, r34);
        float r37 = r44 * 5.5f;
        this.path.cubicTo(r44 * 8.2f, r34, r37, r44 * 18.2f, r37, r44 * 14.5f);
        float r30 = r44 * 9.2f;
        this.path.cubicTo(r37, r28, r29, r30, r30, r44 * 7.8f);
        this.path.quadTo(9.6f * r44, r28, 11.4f * r44, 11.5f * r44);
        this.path.quadTo(10.5f * r44, 7.0f * r44, r23, r24);
        r43.drawPath(this.path, this.strokePaint);
        return;
    L14:
        float r25 = 18.0f * r44;
        this.path.moveTo(3.5f * r44, r25);
        float r26 = 7.2f * r44;
        this.path.lineTo(5.0f * r44, r26);
        float r27 = 12.2f * r44;
        this.path.lineTo(r44 * 9.5f, r27);
        this.path.lineTo(r44 * 12.0f, 5.5f * r44);
        this.path.lineTo(14.5f * r44, r27);
        this.path.lineTo(19.0f * r44, r26);
        this.path.lineTo(r44 * 20.5f, r25);
        this.path.close();
        r43.drawPath(this.path, this.strokePaint);
        return;
    L16:
        float r31 = r44 * 4.0f;
        float r32 = 9.8f * r44;
        this.path.moveTo(r31, r32);
        float r33 = r44 * 9.2f;
        this.path.lineTo(r33, r32);
        float r35 = r44 * 18.5f;
        this.path.lineTo(r35, 5.2f * r44);
        this.path.lineTo(r35, 18.8f * r44);
        float r36 = 14.2f * r44;
        this.path.lineTo(r33, r36);
        this.path.lineTo(r31, r36);
        this.path.close();
        r43.drawPath(this.path, this.strokePaint);
        r43.drawLine(7.5f * r44, r44 * 14.5f, 8.8f * r44, r44 * 19.5f, this.strokePaint);
        return;
    L18:
        float r38 = r44 * 4.0f;
        float r39 = r44 * 7.5f;
        float r40 = 20.0f * r44;
        r43.drawLine(r38, r39, r40, r39, this.strokePaint);
        float r41 = r44 * 16.5f;
        r43.drawLine(r38, r41, r40, r41, this.strokePaint);
        float r42 = 2.2f * r44;
        r43.drawCircle(r44 * 9.5f, r39, r42, this.fillPaint);
        r43.drawCircle(r44 * 15.0f, r41, r42, this.fillPaint);
        return;
    L20:
        float r46 = r44 * 12.0f;
        r43.drawCircle(r46, r46, r44 * 9.2f, this.strokePaint);
        float r47 = r44 * 9.5f;
        float r48 = 1.3f * r44;
        r43.drawCircle(8.5f * r44, r47, r48, this.fillPaint);
        r43.drawCircle(12.5f * r44, r44 * 7.5f, r48, this.fillPaint);
        r43.drawCircle(16.0f * r44, 10.5f * r44, r48, this.fillPaint);
        r43.drawCircle(r47, 15.0f * r44, 1.5f * r44, this.fillPaint);
        return;
    L22:
        float r49 = 6.0f * r44;
        float r50 = r44 * 19.5f;
        r43.drawLine(r49, r50, r49, r44 * 12.5f, this.strokePaint);
        float r51 = r44 * 12.0f;
        r43.drawLine(r51, r50, r51, r44 * 5.0f, this.strokePaint);
        float r1 = 18.0f * r44;
        r43.drawLine(r1, r50, r1, r44 * 9.5f, this.strokePaint);
        return;
    L24:
        float r52 = r44 * 12.0f;
        float r53 = r44 * 9.2f;
        r43.drawCircle(r52, r52, r53, this.strokePaint);
        this.path.moveTo(8.0f * r44, 12.2f * r44);
        this.path.lineTo(10.8f * r44, 15.0f * r44);
        this.path.lineTo(r44 * 16.2f, r53);
        r43.drawPath(this.path, this.strokePaint);
        return;
    L26:
        float r54 = 3.2f * r44;
        float r55 = 20.8f * r44;
        this.rect.set(r54, 5.2f * r44, r55, 20.5f * r44);
        float r56 = 2.8f * r44;
        r43.drawRoundRect(this.rect, r56, r56, this.strokePaint);
        float r57 = r44 * 10.0f;
        r43.drawLine(r54, r57, r55, r57, this.strokePaint);
        float r58 = r44 * 8.0f;
        float r59 = r44 * 3.0f;
        float r60 = r44 * 6.8f;
        r43.drawLine(r58, r59, r58, r60, this.strokePaint);
        float r61 = 16.0f * r44;
        r43.drawLine(r61, r59, r61, r60, this.strokePaint);
        return;
    L28:
        float r62 = r44 * 3.0f;
        float r63 = 7.2f * r44;
        this.path.moveTo(r62, r63);
        float r64 = r44 * 18.5f;
        this.path.lineTo(r62, r64);
        float r65 = 20.0f * r44;
        float r66 = 4.5f * r44;
        this.path.quadTo(r62, r65, r66, r65);
        float r67 = r44 * 19.5f;
        this.path.lineTo(r67, r65);
        float r68 = 21.0f * r44;
        this.path.quadTo(r68, r65, r68, r64);
        this.path.lineTo(r68, 9.0f * r44);
        float r69 = r44 * 7.5f;
        this.path.quadTo(r68, r69, r67, r69);
        this.path.lineTo(11.6f * r44, r69);
        float r70 = r44 * 5.0f;
        this.path.lineTo(9.4f * r44, r70);
        this.path.lineTo(r66, r70);
        this.path.quadTo(r62, r70, r62, r63);
        r43.drawPath(this.path, this.strokePaint);
        return;
    L30:
        float r71 = 7.0f * r44;
        float r72 = r44 * 18.5f;
        this.path.moveTo(r71, r72);
        this.path.lineTo(17.5f * r44, r72);
        this.path.cubicTo(r44 * 20.5f, r72, r44 * 21.5f, r44 * 14.2f, r72, r44 * 12.8f);
        float r210 = r44 * 10.2f;
        this.path.cubicTo(r72, r44 * 8.0f, r44 * 13.5f, r44 * 5.8f, r210, r44 * 8.2f);
        this.path.cubicTo(r44 * 6.8f, r44 * 7.5f, r44 * 4.2f, r210, r44 * 5.0f, r44 * 13.0f);
        this.path.cubicTo(2.5f * r44, r44 * 14.0f, r44 * 3.2f, r72, r71, r72);
        r43.drawPath(this.path, this.strokePaint);
        return;
    L32:
        float r73 = r44 * 12.0f;
        this.path.moveTo(r73, r44 * 3.0f);
        float r74 = r44 * 19.5f;
        float r75 = 6.0f * r44;
        this.path.lineTo(r74, r75);
        float r111 = 15.8f * r44;
        this.path.quadTo(r74, r111, r73, 21.0f * r44);
        float r76 = 4.5f * r44;
        this.path.quadTo(r76, r111, r76, r75);
        this.path.close();
        r43.drawPath(this.path, this.strokePaint);
        this.path.reset();
        this.path.moveTo(r44 * 9.2f, 12.2f * r44);
        this.path.lineTo(11.2f * r44, 14.2f * r44);
        this.path.lineTo(15.2f * r44, 9.8f * r44);
        r43.drawPath(this.path, this.strokePaint);
        return;
    L34:
        float r112 = r44 * 12.0f;
        float r77 = 20.2f * r44;
        this.path.moveTo(r112, r77);
        float r113 = r44 * 15.0f;
        float r211 = r44 * 9.5f;
        float r310 = r44 * 6.2f;
        this.path.cubicTo(r44 * 4.0f, r113, r44 * 2.5f, r211, r44 * 5.5f, r310);
        float r311 = r44 * 3.8f;
        float r212 = r44 * 4.8f;
        this.path.cubicTo(r44 * 7.8f, r311, r44 * 10.8f, r212, r112, r44 * 7.2f);
        this.path.cubicTo(r44 * 13.2f, r212, r44 * 16.2f, r311, r44 * 18.5f, r310);
        this.path.cubicTo(r44 * 21.5f, r211, r44 * 20.0f, r113, r112, r77);
        r43.drawPath(this.path, this.strokePaint);
        return;
    L36:
        float r78 = 13.2f * r44;
        this.path.moveTo(r78, 2.8f * r44);
        this.path.lineTo(5.5f * r44, r78);
        this.path.lineTo(11.6f * r44, r78);
        float r79 = 10.8f * r44;
        this.path.lineTo(r79, 21.2f * r44);
        this.path.lineTo(r44 * 18.5f, r79);
        this.path.lineTo(12.4f * r44, r79);
        this.path.close();
        r43.drawPath(this.path, this.strokePaint);
        return;
    L38:
        float r80 = r44 * 12.0f;
        r43.drawCircle(r80, r80, r44 * 9.2f, this.strokePaint);
        float r114 = 15.8f * r44;
        float r81 = 8.2f * r44;
        this.path.moveTo(r114, r81);
        float r82 = 13.6f * r44;
        this.path.lineTo(r82, r82);
        this.path.lineTo(r81, r114);
        float r83 = 10.4f * r44;
        this.path.lineTo(r83, r83);
        this.path.close();
        r43.drawPath(this.path, this.strokePaint);
        return;
    L40:
        float r84 = r44 * 12.0f;
        float r85 = 21.0f * r44;
        this.path.moveTo(r84, r85);
        float r86 = 5.2f * r44;
        float r115 = 14.5f * r44;
        float r87 = 9.8f * r44;
        this.path.quadTo(r86, r115, r86, r87);
        float r88 = 18.8f * r44;
        this.rect.set(r86, r44 * 3.0f, r88, 16.6f * r44);
        this.path.arcTo(this.rect, 180.0f, 180.0f, false);
        this.path.quadTo(r88, r115, r84, r85);
        r43.drawPath(this.path, this.strokePaint);
        r43.drawCircle(r84, r87, 2.5f * r44, this.strokePaint);
        return;
    L42:
        float r89 = 7.0f * r44;
        this.rect.set(2.8f * r44, r89, 21.2f * r44, r44 * 19.5f);
        float r90 = r44 * 3.0f;
        r43.drawRoundRect(this.rect, r90, r90, this.strokePaint);
        this.path.moveTo(8.2f * r44, r89);
        float r91 = 4.5f * r44;
        this.path.lineTo(9.8f * r44, r91);
        this.path.lineTo(14.2f * r44, r91);
        this.path.lineTo(15.8f * r44, r89);
        r43.drawPath(this.path, this.strokePaint);
        r43.drawCircle(r44 * 12.0f, 13.2f * r44, 3.4f * r44, this.strokePaint);
        return;
    L44:
        this.rect.set(2.8f * r44, 5.0f * r44, 21.2f * r44, 19.0f * r44);
        float r92 = 3.4f * r44;
        r43.drawRoundRect(this.rect, r92, r92, this.strokePaint);
        float r93 = 10.2f * r44;
        this.path.moveTo(r93, 9.0f * r44);
        this.path.lineTo(15.8f * r44, r44 * 12.0f);
        this.path.lineTo(r93, r44 * 15.0f);
        this.path.close();
        r43.drawPath(this.path, this.fillPaint);
        return;
    L46:
        float r94 = r44 * 9.5f;
        float r95 = r44 * 6.0f;
        r43.drawLine(r94, 17.5f * r44, r94, r95, this.strokePaint);
        float r96 = r44 * 19.0f;
        float r97 = r44 * 4.2f;
        r43.drawLine(r96, r44 * 15.8f, r96, r97, this.strokePaint);
        r43.drawLine(r94, r95, r96, r97, this.strokePaint);
        float r98 = 2.6f * r44;
        r43.drawCircle(7.2f * r44, 17.8f * r44, r98, this.strokePaint);
        r43.drawCircle(16.7f * r44, r44 * 16.2f, r98, this.strokePaint);
        return;
    L48:
        float r99 = r44 * 4.0f;
        float r100 = 20.0f * r44;
        this.rect.set(r99, r99, r100, r100);
        r43.drawArc(this.rect, 180.0f, 180.0f, false, this.strokePaint);
        float r101 = 12.2f * r44;
        float r102 = r44 * 19.5f;
        this.rect.set(3.2f * r44, r101, 7.4f * r44, r102);
        float r103 = 2.0f * r44;
        r43.drawRoundRect(this.rect, r103, r103, this.strokePaint);
        this.rect.set(16.6f * r44, r101, 20.8f * r44, r102);
        r43.drawRoundRect(this.rect, r103, r103, this.strokePaint);
        return;
    L50:
        float r104 = r44 * 12.0f;
        float r105 = 6.0f * r44;
        this.path.moveTo(r104, r105);
        float r106 = r44 * 7.5f;
        float r116 = 4.2f * r44;
        float r107 = r44 * 3.0f;
        float r108 = 5.5f * r44;
        this.path.quadTo(r106, r116, r107, r108);
        float r117 = 19.0f * r44;
        this.path.lineTo(r107, r117);
        float r109 = 17.8f * r44;
        this.path.quadTo(r106, r109, r104, r44 * 19.5f);
        float r118 = 16.5f * r44;
        float r119 = 21.0f * r44;
        this.path.quadTo(r118, r109, r119, r117);
        this.path.lineTo(r119, r108);
        this.path.quadTo(r118, r116, r104, r105);
        r43.drawPath(this.path, this.strokePaint);
        r43.drawLine(r104, 6.2f * r44, r104, 19.3f * r44, this.strokePaint);
        return;
    L52:
        float r120 = 8.0f * r44;
        float r121 = r44 * 7.5f;
        this.path.moveTo(r120, r121);
        float r122 = r44 * 12.0f;
        this.path.lineTo(3.2f * r44, r122);
        float r123 = 16.5f * r44;
        this.path.lineTo(r120, r123);
        float r124 = 16.0f * r44;
        this.path.moveTo(r124, r121);
        this.path.lineTo(20.8f * r44, r122);
        this.path.lineTo(r124, r123);
        r43.drawPath(this.path, this.strokePaint);
        r43.drawLine(13.6f * r44, 5.5f * r44, 10.4f * r44, r44 * 18.5f, this.strokePaint);
        return;
    L54:
        this.path.moveTo(r44 * 3.0f, 17.5f * r44);
        this.path.lineTo(8.5f * r44, r44 * 12.0f);
        this.path.lineTo(13.0f * r44, 15.2f * r44);
        float r125 = 20.5f * r44;
        float r126 = 6.8f * r44;
        this.path.lineTo(r125, r126);
        r43.drawPath(this.path, this.strokePaint);
        this.path.reset();
        this.path.moveTo(15.5f * r44, r126);
        this.path.lineTo(r125, r126);
        this.path.lineTo(r125, 11.8f * r44);
        r43.drawPath(this.path, this.strokePaint);
        return;
    L56:
        float r127 = r44 * 4.0f;
        float r128 = r44 * 7.5f;
        this.rect.set(r127, r128, 20.0f * r44, r44 * 19.5f);
        r43.drawRoundRect(this.rect, r127, r127, this.strokePaint);
        float r129 = r44 * 12.0f;
        r43.drawLine(r129, 3.5f * r44, r129, r128, this.strokePaint);
        r43.drawCircle(r129, 3.2f * r44, 1.3f * r44, this.fillPaint);
        float r130 = 12.8f * r44;
        float r131 = 1.4f * r44;
        r43.drawCircle(9.0f * r44, r130, r131, this.fillPaint);
        r43.drawCircle(15.0f * r44, r130, r131, this.fillPaint);
        float r132 = 16.3f * r44;
        r43.drawLine(9.5f * r44, r132, r44 * 14.5f, r132, this.strokePaint);
        return;
    L58:
        float r133 = r44 * 3.5f;
        float r134 = r44 * 7.5f;
        float r135 = r44 * 20.5f;
        float r136 = 11.5f * r44;
        this.rect.set(r133, r134, r135, r136);
        float r137 = 1.5f * r44;
        r43.drawRoundRect(this.rect, r137, r137, this.strokePaint);
        this.rect.set(5.0f * r44, r136, 19.0f * r44, r135);
        float r138 = 2.0f * r44;
        r43.drawRoundRect(this.rect, r138, r138, this.strokePaint);
        float r139 = r44 * 12.0f;
        r43.drawLine(r139, r134, r139, r135, this.strokePaint);
        this.rect.set(r134, r133, r139, r134);
        r43.drawOval(this.rect, this.strokePaint);
        this.rect.set(r139, r133, 16.5f * r44, r134);
        r43.drawOval(this.rect, this.strokePaint);
        return;
    L60:
        int r140 = 0;
    L62:
        if (r140 >= 10) goto L72;
        double r141 = ((((double) r140) * 3.141592653589793d) / 5.0d) - 1.5707963267948966d;
        if ((r140 % 2) != 0) goto L66;
        float r142 = 9.4f;
    L67:
        float r143 = r142 * r44;
        float r144 = (r44 * 12.0f) + (((float) Math.cos(r141)) * r143);
        float r145 = (12.4f * r44) + (((float) Math.sin(r141)) * r143);
        Path r146 = this.path;
        if (r140 != 0) goto L70;
        r146.moveTo(r144, r145);
    L71:
        r140 = r140 + 1;
        goto L62
    L70:
        r146.lineTo(r144, r145);
        goto L71
    L66:
        r142 = 4.2f;
        goto L67
    L72:
        this.path.close();
        r43.drawPath(this.path, this.strokePaint);
        return;
    L74:
        float r147 = 19.8f * r44;
        float r148 = 4.2f * r44;
        this.path.moveTo(r147, r148);
        float r149 = 12.5f * r44;
        this.path.quadTo(r147, r149, r149, 16.5f * r44);
        float r150 = 11.5f * r44;
        this.path.lineTo(r44 * 7.5f, r150);
        this.path.quadTo(r150, r148, r147, r148);
        this.path.close();
        r43.drawPath(this.path, this.strokePaint);
        r43.drawCircle(14.5f * r44, r44 * 9.5f, 1.5f * r44, this.fillPaint);
        r43.drawLine(5.0f * r44, r44 * 19.0f, 8.2f * r44, r44 * 15.8f, this.strokePaint);
        return;
    L76:
        float r151 = r44 * 12.0f;
        r43.drawCircle(r151, r151, r44 * 9.2f, this.strokePaint);
        this.rect.set(7.8f * r44, 2.8f * r44, 16.2f * r44, 21.2f * r44);
        r43.drawOval(this.rect, this.strokePaint);
        r43.drawLine(3.0f * r44, r151, 21.0f * r44, r151, this.strokePaint);
        return;
    L78:
        drawStar4(r43, r44 * 11.0f, r44 * 12.5f, r44 * 7.2f, this.fillPaint);
        drawStar4(r43, r44 * 18.5f, r44 * 6.0f, r44 * 3.6f, this.fillPaint);
        drawStar4(r43, r44 * 18.2f, r44 * 18.0f, r44 * 2.6f, this.fillPaint);
        return;
    L80:
        this.rect.set(2.2f * r44, 7.0f * r44, 21.8f * r44, r44 * 18.5f);
        float r152 = 5.2f * r44;
        r43.drawRoundRect(this.rect, r152, r152, this.strokePaint);
        float r153 = 12.8f * r44;
        r43.drawLine(6.5f * r44, r153, 10.5f * r44, r153, this.strokePaint);
        float r154 = r44 * 8.5f;
        r43.drawLine(r154, r44 * 10.8f, r154, r44 * 14.8f, this.strokePaint);
        float r155 = 1.25f * r44;
        r43.drawCircle(15.5f * r44, 11.4f * r44, r155, this.fillPaint);
        r43.drawCircle(17.8f * r44, 13.9f * r44, r155, this.fillPaint);
        return;
    L82:
        this.rect.set(r44 * 4.0f, r44 * 7.5f, 20.0f * r44, 20.5f * r44);
        float r156 = 2.6f * r44;
        r43.drawRoundRect(this.rect, r156, r156, this.strokePaint);
        this.rect.set(8.5f * r44, 3.5f * r44, 15.5f * r44, 11.0f * r44);
        r43.drawArc(this.rect, 180.0f, 180.0f, false, this.strokePaint);
        return;
    L84:
        float r157 = 21.5f * r44;
        this.rect.set(2.5f * r44, 5.5f * r44, r157, r44 * 19.5f);
        float r158 = r44 * 3.0f;
        r43.drawRoundRect(this.rect, r158, r158, this.strokePaint);
        float r159 = 14.8f * r44;
        this.rect.set(r159, 10.2f * r44, r157, r159);
        float r160 = 2.0f * r44;
        r43.drawRoundRect(this.rect, r160, r160, this.strokePaint);
        r43.drawCircle(17.4f * r44, 12.5f * r44, 1.1f * r44, this.fillPaint);
        return;
    L86:
        float r161 = r44 * 4.5f;
        this.path.moveTo(6.5f * r44, r161);
        this.path.lineTo(17.5f * r44, r161);
        float r162 = r44 * 9.5f;
        this.path.lineTo(21.5f * r44, r162);
        float r163 = r44 * 12.0f;
        this.path.lineTo(r163, 20.5f * r44);
        this.path.lineTo(2.5f * r44, r162);
        this.path.close();
        r43.drawPath(this.path, this.strokePaint);
        r43.drawLine(r44 * 2.8f, r162, 21.2f * r44, r162, this.strokePaint);
        this.path.reset();
        this.path.moveTo(r44 * 9.2f, r161);
        this.path.lineTo(7.8f * r44, r162);
        this.path.lineTo(r163, 20.2f * r44);
        this.path.lineTo(16.2f * r44, r162);
        this.path.lineTo(14.8f * r44, r161);
        r43.drawPath(this.path, this.strokePaint);
    }

    private void drawStar4(Canvas r8, float r9, float r10, float r11, Paint r12) {
        this.path.reset();
        float r0 = 0.28f * r11;
        float r2 = r10 - r11;
        this.path.moveTo(r9, r2);
        float r3 = r9 + r0;
        float r4 = r10 - r0;
        this.path.quadTo(r3, r4, r9 + r11, r10);
        float r5 = r10 + r0;
        this.path.quadTo(r3, r5, r9, r10 + r11);
        float r1 = r9 - r0;
        this.path.quadTo(r1, r5, r9 - r11, r10);
        this.path.quadTo(r1, r4, r9, r2);
        this.path.close();
        r8.drawPath(this.path, r12);
    }
}
