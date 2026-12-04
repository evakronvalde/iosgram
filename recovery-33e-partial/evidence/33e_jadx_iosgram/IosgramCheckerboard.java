package org.telegram.ui.iosgram;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import java.lang.ref.WeakReference;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageReceiver;
import org.telegram.ui.PhotoViewer$$ExternalSyntheticApiModelOutline0;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramCheckerboard {
    public static final boolean ENABLED = true;
    private static Paint darkPaint;
    private static WeakReference<Bitmap> lastBitmap;
    private static int lastVerdict;
    private static Paint lightPaint;
    private static final RectF rect = null;

    private IosgramCheckerboard() {
    }

    static {
        rect = new RectF();
    }

    public static void drawUnder(Canvas r5, ImageReceiver r6, float r7) {
        if (r6 != null) goto L4;
        return;
    L4:
        if (r7 <= 0.0f) goto L23;
        Bitmap r0 = r6.getBitmap();
        if (r0 != null) goto L8;
        return;
    L8:
        if (r0.isRecycled() == false) goto L10;
        return;
    L10:
        if (r0.hasAlpha() == false) goto L26;
        int r1 = verdict(r0);
        if (r1 == 0) goto L27;
        boolean r2 = true;
        if (r1 == 1) goto L16;
        r2 = false;
    L16:
        Paint r3 = paint(r2);
        RectF r4 = rect;
        r4.set(r6.getImageX(), r6.getImageY(), r6.getImageX2(), r6.getImageY2());
        if (r4.width() > 1.0f) goto L19;
        return;
    L19:
        if (r4.height() <= 1.0f) goto L29;
        r3.setAlpha((int) (Math.min(1.0f, r7) * 255.0f));
        r5.drawRect(r4, r3);
        return;
    L29:
        return;
    L27:
        return;
    L26:
        return;
    }

    private static Paint paint(boolean r9) {
        if (r9 == false) goto L4;
        Paint r0 = lightPaint;
    L5:
        if (r0 != null) goto L15;
        int r1 = AndroidUtilities.dp(8.0f);
        int r2 = r1 << 1;
        Bitmap r3 = Bitmap.createBitmap(r2, r2, Bitmap.Config.ARGB_8888);
        Canvas r4 = new Canvas(r3);
        if (r9 == false) goto L9;
        int r5 = -1;
        int r6 = -3026474;
    L10:
        r4.drawColor(r5);
        Paint r8 = new Paint();
        IosFonts.onNewPaint(r8);
        r8.setColor(r6);
        float r7 = r1;
        float r10 = r2;
        r4.drawRect(r7, 0.0f, r10, r7, r8);
        r4.drawRect(0.0f, r7, r7, r10, r8);
        r0 = new Paint(3);
        IosFonts.onNewPaint(r0);
        r0.setShader(new BitmapShader(r3, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        if (r9 == false) goto L14;
        lightPaint = r0;
        return r0;
    L14:
        darkPaint = r0;
        goto L15
    L9:
        r5 = -13882322;
        r6 = -12040118;
    L15:
        return r0;
    L4:
        r0 = darkPaint;
        goto L5
    }

    private static int verdict(Bitmap r22) {
        WeakReference<Bitmap> r1 = lastBitmap;
        if (r1 == null) goto L5;
        Bitmap r2 = r1.get();
    L6:
        if (r2 != r22) goto L44;
        return lastVerdict;
    L44:
        if (Build.VERSION.SDK_INT >= 26) goto L13;
    L15:
        Bitmap r3 = r22;
    L16:
        int r4 = 24;
        Bitmap r5 = Bitmap.createScaledBitmap(r3, 24, 24, true);     // Catch: Throwable -> L43
        int r13 = 576;
        int[] r6 = new int[576];     // Catch: Throwable -> L43
        r5.getPixels(r6, 0, 24, 0, 0, 24, 24);     // Catch: Throwable -> L43
        if (r5 == r3) goto L19;
        r5.recycle();     // Catch: Throwable -> L43
    L19:
        if (r3 == r22) goto L21;
        r3.recycle();     // Catch: Throwable -> L43
    L21:
        int r7 = 0;
        int r8 = 0;
        double r9 = 0.0d;
        double r11 = 0.0d;
    L22:
        if (r7 >= r13) goto L31;
        int r14 = r6[r7];     // Catch: Throwable -> L43
        int r15 = Color.alpha(r14);     // Catch: Throwable -> L43
        if (r15 >= 250) goto L26;
        r8 = r8 + 1;     // Catch: Throwable -> L43
    L26:
        if (r15 <= r4) goto L29;
        double r10 = r15 / 255.0f;     // Catch: Throwable -> L43
        r11 = r11 + (((((((double) Color.red(r14)) * 0.299d) + (((double) Color.green(r14)) * 0.587d)) + (((double) Color.blue(r14)) * 0.114d)) * r10) / 255.0d);
        r9 = r9 + r10;
    L29:
        r7 = r7 + 1;
        r4 = 24;
        r13 = 576;
        goto L22
    L31:
        if (r8 < 17.279999f) goto L40;
        if (r9 <= 0.0d) goto L35;
        double r12 = r11 / r9;
    L37:
        if (r12 >= 0.5d) goto L39;
        int r16 = 1;
    L41:
        lastBitmap = new WeakReference(r22);
        lastVerdict = r16;
        return r16;
    L39:
        r16 = 2;
        goto L41
    L35:
        r12 = 0.0d;
        goto L37
    L13:
        if (r22.getConfig() != PhotoViewer$$ExternalSyntheticApiModelOutline0.m848m()) goto L15;
        r3 = r22.copy(Bitmap.Config.ARGB_8888, false);     // Catch: Throwable -> L43
    L40:
        r16 = 0;
        goto L41
    L5:
        r2 = null;
        goto L6
    }
}
