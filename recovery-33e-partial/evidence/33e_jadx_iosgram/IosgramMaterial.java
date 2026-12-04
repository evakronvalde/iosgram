package org.telegram.ui.iosgram;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.HardwareRenderer;
import android.graphics.Paint;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.hardware.HardwareBuffer;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import androidx.media3.common.C$;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLoader$7$;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity$;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosFonts$$ExternalSyntheticApiModelOutline1;
import org.telegram.utils.glass.GlassEngine;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramMaterial {
    public static final int BLUR = 0;
    public static final int GLASS = 1;
    private static final String KEY = "surface_material";
    private static final int SCALE = 6;
    public static final int SOLID = 2;

    public static final class Backdrop {
        public final Bitmap bitmap;
        private final int[] loc;
        private final int originX;
        private final int originY;
        private final Paint paint;
        private final int screenH;
        private final int screenW;

        /* synthetic */ Backdrop(Bitmap r1, int r2, int r3, int r4, int r5, IosgramMaterialIA r6) {
            this(r1, r2, r3, r4, r5);
        }

        private Backdrop(Bitmap r3, int r4, int r5, int r6, int r7) {
            Paint r0 = new Paint(2);
            IosFonts.onNewPaint(r0);
            this.paint = r0;
            this.loc = new int[2];
            this.bitmap = r3;
            this.screenW = r4;
            this.screenH = r5;
            this.originX = r6;
            this.originY = r7;
            ColorMatrix r2 = new ColorMatrix();
            r2.setSaturation(1.9f);
            r0.setColorFilter(new ColorMatrixColorFilter(r2));
        }

        public void draw(Canvas r5, View r6, float r7) {
            Bitmap r0 = this.bitmap;
            if (r0 != null) goto L5;
            return;
        L5:
            if (r0.isRecycled() == false) goto L7;
            return;
        L7:
            if (r7 <= 0.0f) goto L12;
            r6.getLocationOnScreen(this.loc);
            r5.save();
            int r8 = this.originX;
            int[] r1 = this.loc;
            r5.translate(r8 - r1[0], this.originY - r1[1]);
            r5.scale(this.screenW / this.bitmap.getWidth(), this.screenH / this.bitmap.getHeight());
            this.paint.setAlpha((int) (Math.min(1.0f, r7) * 255.0f));
            r5.drawBitmap(this.bitmap, 0.0f, 0.0f, this.paint);
            r5.restore();
            return;
        }
    }

    public interface Callback {
        void onBackdrop(Backdrop r1);
    }

    public static int fallbackTint(boolean r0) {
        if (r0 == false) goto L5;
        return -350479330;
    L5:
        return -336399625;
    }

    public static int solid(boolean r0) {
        if (r0 == false) goto L5;
        return -14935010;
    L5:
        return -855305;
    }

    private IosgramMaterial() {
    }

    public static int get() {
        if (LiteMode.isEnabledSetting(256) == true) goto L8;
        return 2;
    L8:
        if (glassSupported() == false) goto L13;
        if (LiteMode.isEnabledSetting(262144) == false) goto L18;
        return 1;
    L18:
        return 0;
    L13:
        return 0;
    L19:
        return 0;
    }

    public static boolean glassSupported() {
        if (Build.VERSION.SDK_INT < 33) goto L6;
        return true;
    L6:
        return false;
    }

    public static void set(int r3) {
        int r1 = LiteMode.getValue(true);
        if (r3 != 2) goto L6;
        int r0 = -262401;
    L5:
        int r2 = r1 & r0;
    L9:
        LiteMode.setAllFlags(r2);
        GlassEngine.getCurrentGlassSettings();     // Catch: Throwable -> L13
    L11:
        IosgramConfig.prefs().edit().putInt("surface_material", r3).apply();
        return;
    L6:
        if (r3 != 1) goto L8;
        r2 = r1 | 262400;
        goto L9
    L8:
        r1 = r1 | 256;
        r0 = -262145;
        goto L5
    }

    public static boolean isBlur() {
        if (get() != 0) goto L6;
        return true;
    L6:
        return false;
    }

    public static boolean isGlass() {
        if (get() != 1) goto L5;
        return true;
    L5:
        return false;
    }

    public static boolean isSolid() {
        if (get() != 2) goto L6;
        return true;
    L6:
        return false;
    }

    public static String name(int r1) {
        if (r1 == 1) goto L11;
        if (r1 == 2) goto L9;
        return IosgramConfig.t("Размытие", "Blur");
    L9:
        return IosgramConfig.t("Без прозрачности", "Solid");
    L11:
        return IosgramConfig.t("Жидкое стекло", "Liquid Glass");
    }

    public static String description(int r1) {
        if (r1 == 1) goto L11;
        if (r1 == 2) goto L9;
        return IosgramConfig.t("Нижняя панель, кнопки и плашки — матовое размытие без эффекта линзы.", "The bottom bar, buttons and pills are frosted blur without the lens effect.");
    L9:
        return IosgramConfig.t("Нижняя панель, кнопки и плашки — плотные, без размытия (как «Понижение прозрачности» на iPhone). Экономит батарею.", "The bottom bar, buttons and pills are opaque, without blur (like «Reduce Transparency» on iPhone). Saves battery.");
    L11:
        return IosgramConfig.t("Нижняя панель, круглые кнопки и плашки в чате — прозрачное стекло с преломлением по краям, как в iOS 26 (Android 13+).", "The bottom bar, round buttons and chat pills are clear glass with refracting edges, as in iOS 26 (Android 13+).");
    }

    public static int blurTint(boolean r5) {
        int r1 = -953866971;
        int r0 = IosColors.get(294);     // Catch: Throwable -> L5
    L9:
        if (AndroidUtilities.computePerceivedBrightness((-16777216) | r0) >= 0.5f) goto L11;
        boolean r3 = true;
    L12:
        if (r5 == r3) goto L17;
        if (r5 == true) goto L15;
        r1 = -939918855;
    L15:
        r0 = r1;
    L17:
        if (Color.alpha(r0) > 173) goto L19;
        return r0;
    L19:
        return (r0 & 16777215) | (-1392508928);
    L11:
        r3 = false;
    L5:
        if (r5 == false) goto L7;
        r0 = -953866971;
        goto L9
    L7:
        r0 = -939918855;
        goto L9
    }

    public static void watchLocation(final View r3) {
        if (r3 != null) goto L4;
        return;
    L4:
        final int[] r0 = {Integer.MIN_VALUE, Integer.MIN_VALUE};
        final int[] r1 = new int[2];
        final ViewTreeObserver.OnPreDrawListener r2 = new IosgramMaterial$$ExternalSyntheticLambda15(r3, r1, r0);
        if (r3.isAttachedToWindow() == false) goto L7;
        r3.getViewTreeObserver().addOnPreDrawListener(r2);
    L7:
        r3.addOnAttachStateChangeListener(new AnonymousClass1(r2));
    }

    static /* synthetic */ boolean lambda$watchLocation$0(View r5, int[] r6, int[] r7) {
        if (r5.isAttachedToWindow() == false) goto L9;
        r5.getLocationOnScreen(r6);
        int r2 = r6[0];
        if (r2 == r7[0]) goto L7;
    L8:
        r7[0] = r2;
        r7[1] = r6[1];
        r5.invalidate();
        goto L9
    L7:
        if (r6[1] != r7[1]) goto L8;
    L9:
        return true;
    }

    private static boolean isPowerSaverActive(Activity r2) {
        PowerManager r3 = (PowerManager) r2.getSystemService("power");     // Catch: Throwable -> L10
        if (r3 == null) goto L9;
        if (r3.isPowerSaveMode() == false) goto L9;
        return true;
    L9:
        return false;
    }

    public static void capture(Activity r1, Callback r2) {
        capture(r1, 1.0f, r2);
    }

    public static void capture(Activity r13, final float r14, final Callback r15) {
        if (r13 != null) goto L5;
    L30:
        r15.onBackdrop(null);
        return;
    L5:
        if (r13.getWindow() == null) goto L30;
        if (isSolid() == true) goto L30;
        if (isPowerSaverActive(r13) == true) goto L30;
        Window r16 = r13.getWindow();
        final View r4 = r16.getDecorView();
        final int r6 = r4.getWidth();
        final int r7 = r4.getHeight();
        if (r6 <= 0) goto L28;
        if (r7 <= 0) goto L28;
        final int[] r11 = new int[2];
        r4.getLocationOnScreen(r11);
        final int r0 = Math.max(1, r6 / 6);
        int r2 = Math.max(1, r7 / 6);
        final Bitmap r5 = Bitmap.createBitmap(r0, r2, Bitmap.Config.ARGB_8888);     // Catch: Throwable -> L26
        final Runnable r3 = new IosgramMaterial$$ExternalSyntheticLambda11(r0, r14, r5, r6, r7, r11, r15);
        if (Build.VERSION.SDK_INT < 26) goto L22;
        ImageLoader$7$.ExternalSyntheticApiModelOutline0.m(r16, r5, new IosgramMaterial$$ExternalSyntheticLambda12(r3, r4, r5, r6, r7, r15), new Handler(Looper.getMainLooper()));     // Catch: Throwable -> L19
        return;
    L19:
        th = move-exception;
        FileLog.e(th);
    L22:
        if (drawFallback(r4, r5, r6, r7) == false) goto L24;
        r3.run();
        return;
    L24:
        r15.onBackdrop(null);
        return;
    L26:
        r15.onBackdrop(null);
        return;
    L28:
        r15.onBackdrop(null);
    }

    static /* synthetic */ void lambda$capture$4(final int r9, final float r10, final Bitmap r11, final int r12, final int r13, final int[] r14, final Callback r15) {
        Utilities.globalQueue.postRunnable(new IosgramMaterial$$ExternalSyntheticLambda10(r9, r10, r11, r12, r13, r14, r15));
    }

    static /* synthetic */ void lambda$capture$3(int r11, float r12, Bitmap r13, int r14, int r15, int[] r16, final Callback r17) {
        float r18 = r11;
        int r0 = Math.max(6, Math.round((r18 / 22.0f) * r12));     // Catch: Throwable -> L9
        if (r12 <= 1.3f) goto L6;
        int r19 = Math.max(4, Math.round((r18 / 30.0f) * r12));     // Catch: Throwable -> L9
    L7:
        final Backdrop r4 = new Backdrop(blurBitmapGpuOrCpu(r13, r0 + r19), r14, r15, r16[0], r16[1], null);     // Catch: Throwable -> L9
        AndroidUtilities.runOnUIThread(new IosgramMaterial$$ExternalSyntheticLambda13(r17, r4));     // Catch: Throwable -> L9
        return;
    L6:
        r19 = 0;
    L9:
        th = move-exception;
        FileLog.e(th);
        AndroidUtilities.runOnUIThread(new IosgramMaterial$$ExternalSyntheticLambda14(r17));
    }

    static /* synthetic */ void lambda$capture$1(Callback r0, Backdrop r1) {
        r0.onBackdrop(r1);
    }

    static /* synthetic */ void lambda$capture$2(Callback r1) {
        r1.onBackdrop(null);
    }

    static /* synthetic */ void lambda$capture$5(Runnable r0, View r1, Bitmap r2, int r3, int r4, Callback r5, int r6) {
        if (r6 != 0) goto L6;
        r0.run();
        return;
    L6:
        if (drawFallback(r1, r2, r3, r4) == false) goto L9;
        r0.run();
        return;
    L9:
        r5.onBackdrop(null);
    }

    private static boolean drawFallback(View r2, Bitmap r3, int r4, int r5) {
        Canvas r0 = new Canvas(r3);     // Catch: Throwable -> L5
        r0.drawColor(Theme.getColor(Theme.key_windowBackgroundWhite));     // Catch: Throwable -> L5
        r0.scale(r3.getWidth() / r4, r3.getHeight() / r5);     // Catch: Throwable -> L5
        r2.draw(r0);     // Catch: Throwable -> L5
        return true;
    L5:
        th = move-exception;
        FileLog.e(th);
        return false;
    }

    public static Bitmap blurBitmapGpuOrCpu(Bitmap r7, int r8) {
        if (r7 != null) goto L4;
    L53:
        return r7;
    L4:
        if (r7.isRecycled() == true) goto L53;
        if (r8 <= 0) goto L53;
        if (Build.VERSION.SDK_INT < 31) goto L52;
        HardwareRenderer r0 = null;
        int r1 = r7.getWidth();     // Catch: Throwable -> L47
        int r2 = r7.getHeight();     // Catch: Throwable -> L47
        if (r1 <= 0) goto L42;
        if (r2 <= 0) goto L42;
        ImageReader r3 = IosFonts$$ExternalSyntheticApiModelOutline1.m(r1, r2, 1, 1, 768);     // Catch: Throwable -> L47
        ChatActivity$.ExternalSyntheticApiModelOutline0.m$3();     // Catch: Throwable -> L57
        RenderNode r4 = ImageLoader$7$.ExternalSyntheticApiModelOutline0.m("IosgramBlur");     // Catch: Throwable -> L57
        ImageLoader$7$.ExternalSyntheticApiModelOutline0.m(r4, 0, 0, r1, r2);     // Catch: Throwable -> L57
        float r5 = Math.max(1.0f, Math.min(80.0f, r8));     // Catch: Throwable -> L57
        ImageLoader$7$.ExternalSyntheticApiModelOutline0.m(r4, ImageLoader$7$.ExternalSyntheticApiModelOutline0.m(r5, r5, Shader.TileMode.CLAMP));     // Catch: Throwable -> L57
        IosFonts$$ExternalSyntheticApiModelOutline1.m(ChatActivity$.ExternalSyntheticApiModelOutline0.m(r4, r1, r2), r7, 0.0f, 0.0f, null);     // Catch: Throwable -> L57
        ImageLoader$7$.ExternalSyntheticApiModelOutline0.m(r4);     // Catch: Throwable -> L57
        IosFonts$$ExternalSyntheticApiModelOutline1.m3633m$3();     // Catch: Throwable -> L57
        HardwareRenderer r6 = IosFonts$$ExternalSyntheticApiModelOutline1.m3613m();     // Catch: Throwable -> L57
        IosFonts$$ExternalSyntheticApiModelOutline1.m(r6, r3.getSurface());     // Catch: Throwable -> L41
        IosFonts$$ExternalSyntheticApiModelOutline1.m(r6, r4);     // Catch: Throwable -> L41
        if ((IosFonts$$ExternalSyntheticApiModelOutline1.m(IosFonts$$ExternalSyntheticApiModelOutline1.m(IosFonts$$ExternalSyntheticApiModelOutline1.m(r6), true)) & 6) != 0) goto L40;
        Image r9 = r3.acquireNextImage();     // Catch: Throwable -> L41
        if (r9 == null) goto L40;
        HardwareBuffer r10 = C$.ExternalSyntheticApiModelOutline0.m(r9);     // Catch: Throwable -> L37
        if (r10 != null) goto L73;
    L36:
        r9.close();     // Catch: Throwable -> L41
        goto L40
    L73:
        Bitmap r11 = C$.ExternalSyntheticApiModelOutline0.m(r10, null);     // Catch: Throwable -> L33
        if (r11 == null) goto L32;
        Bitmap r12 = r11.copy(Bitmap.Config.ARGB_8888, true);     // Catch: Throwable -> L33
        r11.recycle();     // Catch: Throwable -> L33
        if (r12 == null) goto L32;
        r7.recycle();     // Catch: Throwable -> L33
        C$.ExternalSyntheticApiModelOutline0.m(r10);     // Catch: Throwable -> L37
        r9.close();     // Catch: Throwable -> L41
        if (r6 != null) goto L62;
    L29:
        if (r3 != null) goto L67;
    L31:
        return r12;
    L67:
        r3.close();     // Catch: Throwable -> L55
        goto L31
    L62:
        IosFonts$$ExternalSyntheticApiModelOutline1.m3619m(r6);     // Catch: Throwable -> L54
        goto L29
    L32:
        C$.ExternalSyntheticApiModelOutline0.m(r10);     // Catch: Throwable -> L37
    L33:
        th = move-exception;
        C$.ExternalSyntheticApiModelOutline0.m(r10);     // Catch: Throwable -> L37
        throw th;     // Catch: Throwable -> L37
    L37:
        th = move-exception;
        r9.close();     // Catch: Throwable -> L41
        throw th;     // Catch: Throwable -> L41
    L40:
        r0 = r6;
    L43:
        if (r0 != null) goto L64;
    L45:
        if (r3 == null) goto L52;
    L60:
        r3.close();     // Catch: Throwable -> L59
        goto L52
    L64:
        IosFonts$$ExternalSyntheticApiModelOutline1.m3619m(r0);     // Catch: Throwable -> L56
    L41:
        r0 = r6;
    L48:
        if (r0 != null) goto L76;
    L50:
        if (r3 == null) goto L52;
    L76:
        IosFonts$$ExternalSyntheticApiModelOutline1.m3619m(r0);     // Catch: Throwable -> L58
    L42:
        r3 = null;
    L47:
        r3 = null;
    L52:
        Utilities.stackBlurBitmap(r7, r8);
        goto L53
    }
}
