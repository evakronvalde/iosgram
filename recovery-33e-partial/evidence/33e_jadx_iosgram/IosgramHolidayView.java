package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.util.Calendar;
import java.util.Random;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramHolidayView extends View {
    public static final int EFFECT_AUTO = 0;
    public static final int EFFECT_HALLOWEEN_SPIDER = 3;
    public static final int EFFECT_HEARTS = 2;
    public static final int EFFECT_NONE = -1;
    public static final int EFFECT_PETALS = 4;
    public static final int EFFECT_SNOW = 1;
    private static final String KEY_PREVIEW_MODE = "holiday_preview_mode";
    private final boolean headerOnly;
    private final Path heartPath;
    private boolean initialized;
    private long lastFrameMs;
    private final int maxParticles;
    private final float[] pAlpha;
    private final float[] pDriftPhase;
    private final float[] pSize;
    private final float[] pSpeedY;
    private final Paint paint;
    private final float[] px;
    private final float[] py;
    private final Random rnd;
    private float spiderBounceImpulse;
    private float spiderCurrentDrop;
    private float spiderYOffset;

    public static int previewMode() {
        return IosgramConfig.prefs().getInt("holiday_preview_mode", 0);
    }

    public static void setPreviewMode(int r2) {
        IosgramConfig.prefs().edit().putInt("holiday_preview_mode", r2).apply();
    }

    public static String previewModeName(int r1) {
        if (r1 == 1) goto L19;
        if (r1 == 2) goto L17;
        if (r1 == 3) goto L15;
        if (r1 == 4) goto L13;
        return IosgramConfig.t("По календарю", "By Calendar");
    L13:
        return IosgramConfig.t("Лепестки (Весна)", "Petals (Spring)");
    L15:
        return IosgramConfig.t("Паучок (Хэллоуин)", "Spider (Halloween)");
    L17:
        return IosgramConfig.t("Сердечки (14 февраля)", "Hearts (Feb 14)");
    L19:
        return IosgramConfig.t("Снег (Новый год)", "Snow (New Year)");
    }

    public static int resolveActiveEffect() {
        if (IosgramConfig.holidayEffectsEnabled() == true) goto L40;
        return -1;
    L40:
        PowerManager r0 = (PowerManager) ApplicationLoader.applicationContext.getSystemService("power");     // Catch: Throwable -> L39
        if (r0 == null) goto L10;
        if (r0.isPowerSaveMode() == false) goto L10;
        return -1;
    L10:
        int r1 = previewMode();
        if (r1 == 0) goto L13;
        return r1;
    L13:
        Calendar r2 = Calendar.getInstance();
        int r3 = r2.get(2);
        int r4 = r2.get(5);
        if (r3 == 11) goto L16;
    L17:
        if (r3 == 0) goto L19;
    L21:
        if (r3 != 1) goto L26;
        if (r4 != 14) goto L26;
        return 2;
    L26:
        if (r3 != 9) goto L29;
        if (r4 < 30) goto L29;
    L31:
        return 3;
    L29:
        if (r3 != 10) goto L33;
        if (r4 == 1) goto L31;
    L33:
        if (r3 != 3) goto L35;
        if (r4 != 30) goto L35;
    L37:
        return 4;
    L35:
        if (r3 != 4) goto L38;
        if (r4 <= 2) goto L37;
    L38:
        return -1;
    L19:
        if (r4 > 8) goto L21;
    L20:
        return 1;
    L16:
        if (r4 >= 24) goto L20;
        goto L17
    }

    public IosgramHolidayView(Context r2, boolean r3) {
        super(r2);
        this.rnd = new Random();
        Paint r4 = new Paint(1);
        IosFonts.onNewPaint(r4);
        this.paint = r4;
        this.heartPath = new Path();
        this.headerOnly = r3;
        if (r3 == false) goto L5;
        int r5 = 18;
    L6:
        this.maxParticles = r5;
        this.px = new float[r5];
        this.py = new float[r5];
        this.pSpeedY = new float[r5];
        this.pDriftPhase = new float[r5];
        this.pSize = new float[r5];
        this.pAlpha = new float[r5];
        setImportantForAccessibility(2);
        return;
    L5:
        r5 = 28;
        goto L6
    }

    private void initParticles(int r5, int r6) {
        if (r5 <= 0) goto L17;
        if (r6 <= 0) goto L18;
        int r0 = 0;
    L6:
        if (r0 >= this.maxParticles) goto L12;
        this.px[r0] = this.rnd.nextFloat() * r5;
        this.py[r0] = this.rnd.nextFloat() * r6;
        float[] r1 = this.pSpeedY;
        boolean r2 = this.headerOnly;
        Random r3 = this.rnd;
        if (r2 == false) goto L10;
        float r4 = r3.nextFloat() * 18.0f;
        float r7 = 14.0f;
    L11:
        r1[r0] = AndroidUtilities.dp(r4 + r7);
        this.pDriftPhase[r0] = this.rnd.nextFloat() * 6.283f;
        this.pSize[r0] = AndroidUtilities.dp((this.rnd.nextFloat() * 3.4f) + 2.2f);
        this.pAlpha[r0] = (this.rnd.nextFloat() * 0.5f) + 0.35f;
        r0 = r0 + 1;
        goto L6
    L10:
        r4 = r3.nextFloat() * 28.0f;
        r7 = 22.0f;
        goto L11
    L12:
        this.initialized = true;
        return;
    L18:
        return;
    }

    @Override // android.view.View
    protected void onSizeChanged(int r1, int r2, int r3, int r4) {
        super.onSizeChanged(r1, r2, r3, r4);
        if (r1 <= 0) goto L7;
        if (r2 <= 0) goto L8;
        initParticles(r1, r2);
        return;
    L8:
        return;
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent r5) {
        if (resolveActiveEffect() == 3) goto L5;
        return false;
    L5:
        if (r5.getAction() == 0) goto L7;
        return false;
    L7:
        if (Math.hypot(r5.getX() - (getWidth() - AndroidUtilities.dp(86.0f)), r5.getY() - this.spiderCurrentDrop) > AndroidUtilities.dp(28.0f)) goto L13;
        this.spiderBounceImpulse = -AndroidUtilities.dp(26.0f);
        invalidate();
        return true;
    L13:
        return false;
    }

    @Override // android.view.View
    protected void onDraw(Canvas r18) {
        int r6 = resolveActiveEffect();
        if (r6 == (-1)) goto L61;
        int r2 = getWidth();
        int r3 = getHeight();
        if (r2 <= 0) goto L62;
        if (r3 > 0) goto L8;
        return;
    L8:
        if (this.initialized == true) goto L10;
        initParticles(r2, r3);
    L10:
        long r4 = SystemClock.uptimeMillis();
        long r7 = this.lastFrameMs;
        if (r7 != 0) goto L13;
        float r1 = 0.016f;
    L14:
        this.lastFrameMs = r4;
        boolean r8 = Theme.isCurrentThemeDark();
        if (r6 == 3) goto L17;
        float r12 = r1;
        int r14 = 0;
    L22:
        if (r14 >= this.maxParticles) goto L54;
        float[] r5 = this.py;
        r5[r14] = r5[r14] + (this.pSpeedY[r14] * r12);
        float[] r9 = this.px;
        r9[r14] = r9[r14] + ((((float) Math.sin((r4 * 0.0014d) + ((double) this.pDriftPhase[r14]))) * AndroidUtilities.dp(8.0f)) * r12);
        if (this.py[r14] <= (AndroidUtilities.dp(10.0f) + r3)) goto L26;
        this.py[r14] = -AndroidUtilities.dp(8.0f);
        this.px[r14] = this.rnd.nextFloat() * r2;
    L26:
        float r10 = this.px[r14];
        float r11 = -AndroidUtilities.dp(8.0f);
        float[] r13 = this.px;
        if (r10 >= r11) goto L30;
        r13[r14] = r2 + AndroidUtilities.dp(6.0f);
    L32:
        float r15 = this.pAlpha[r14] * 255.0f;
        if (this.headerOnly == false) goto L35;
        float r16 = 0.9f;
    L36:
        int r17 = (int) (r15 * r16);
        if (r6 != 1) goto L44;
        this.paint.setStyle(Paint.Style.FILL);
        Paint r19 = this.paint;
        if (r8 == false) goto L41;
        int r20 = 16777215;
    L42:
        r19.setColor(r20 | (r17 << 24));
        r18.drawCircle(this.px[r14], this.py[r14], this.pSize[r14] * 0.65f, this.paint);
    L53:
        r14 = r14 + 1;
        goto L22
    L41:
        r20 = 9415388;
        goto L42
    L44:
        if (r6 != 2) goto L51;
        this.paint.setStyle(Paint.Style.FILL);
        if ((r14 % 2) != 0) goto L48;
        int r21 = 16725855;
    L49:
        this.paint.setColor(r21 | (r17 << 24));
        drawMiniHeart(r18, this.px[r14], this.py[r14], this.pSize[r14] * 1.35f);
        goto L53
    L48:
        r21 = 16737410;
        goto L49
    L51:
        if (r6 != 4) goto L53;
        this.paint.setStyle(Paint.Style.FILL);
        this.paint.setColor((r17 << 24) | 16757702);
        r18.save();
        r18.translate(this.px[r14], this.py[r14]);
        r18.rotate(((r4 * 0.04f) + (r14 * 37.0f)) % 360.0f);
        float r22 = this.pSize[r14];
        r18.drawOval(-r22, (-r22) * 0.55f, r22, 0.55f * r22, this.paint);
        r18.restore();
        goto L53
    L35:
        r16 = 0.65f;
        goto L36
    L30:
        if (r13[r14] <= (AndroidUtilities.dp(8.0f) + r2)) goto L32;
        this.px[r14] = -AndroidUtilities.dp(6.0f);
        goto L32
    L54:
        postInvalidateDelayed(30);
        return;
    L17:
        if (this.headerOnly == false) goto L64;
        drawHangingSpider(r18, r2, r3, r4, r1, r8);
        postInvalidateDelayed(32);
        return;
    L64:
        return;
    L13:
        r1 = Math.min(0.05f, (r4 - r7) / 1000.0f);
        goto L14
    L62:
        return;
    }

    private void drawMiniHeart(Canvas r12, float r13, float r14, float r15) {
        this.heartPath.reset();
        float r8 = r15 * 0.65f;
        float r9 = r14 + r8;
        this.heartPath.moveTo(r13, r9);
        float r10 = r15 * 1.2f;
        float r3 = r14 - (0.1f * r15);
        float r5 = r14 - (1.05f * r15);
        this.heartPath.cubicTo(r13 - r10, r3, r13 - r8, r5, r13, r14 - (0.35f * r15));
        this.heartPath.cubicTo(r13 + r8, r5, r13 + r10, r3, r13, r9);
        this.heartPath.close();
        r12.drawPath(this.heartPath, this.paint);
    }

    private void drawHangingSpider(Canvas r18, int r19, int r20, long r21, float r23, boolean r24) {
        float r1 = this.spiderYOffset;
        float r2 = this.spiderBounceImpulse;
        float r3 = r1 + ((r2 * r23) * 5.0f);
        this.spiderYOffset = r3;
        this.spiderBounceImpulse = r2 + ((((-r3) * 14.0f) - (r2 * 4.5f)) * r23);
        double r8 = r21;
        this.spiderCurrentDrop = Math.max(AndroidUtilities.dp(12.0f), (Math.min(r20 * 0.72f, AndroidUtilities.dp(42.0f)) + (((float) Math.sin(0.0018d * r8)) * AndroidUtilities.dp(4.5f))) + this.spiderYOffset);
        float r4 = ((float) Math.sin(0.0013d * r8)) * AndroidUtilities.dp(3.5f);
        float r5 = r19 - AndroidUtilities.dp(86.0f);
        float r6 = r5 + r4;
        float r11 = this.spiderCurrentDrop;
        this.paint.setStyle(Paint.Style.STROKE);
        this.paint.setStrokeWidth(AndroidUtilities.dp(1.0f));
        Paint r7 = this.paint;
        if (r24 == false) goto L5;
        int r9 = 1728053247;
    L6:
        r7.setColor(r9);
        r18.drawLine(r5, 0.0f, r6, r11 - AndroidUtilities.dp(4.0f), this.paint);
        if (r24 == false) goto L9;
        int r10 = -1710614;
    L10:
        this.paint.setStyle(Paint.Style.FILL);
        this.paint.setColor(r10);
        r18.drawCircle(r6, r11, AndroidUtilities.dp(4.6f), this.paint);
        r18.drawCircle(r6, AndroidUtilities.dp(4.4f) + r11, AndroidUtilities.dp(3.1f), this.paint);
        this.paint.setStyle(Paint.Style.STROKE);
        this.paint.setStrokeWidth(AndroidUtilities.dp(1.15f));
        int r12 = -1;
    L12:
        if (r12 > 1) goto L18;
        int r13 = 0;
    L15:
        if (r13 >= 4) goto L17;
        float r14 = (r11 - AndroidUtilities.dp(2.2f)) + (AndroidUtilities.dp(1.8f) * r13);
        r18.drawLine((AndroidUtilities.dp(3.5f) * r12) + r6, r14, (AndroidUtilities.dp(8.5f) * r12) + r6, (r14 - AndroidUtilities.dp(1.5f - (r13 * 0.9f))) + (((float) Math.sin(((0.006d * r8) + ((double) r13)) + ((double) r12))) * AndroidUtilities.dp(0.8f)), this.paint);
        r13 = r13 + 1;
        goto L15
    L17:
        r12 = r12 + 2;
        goto L12
    L18:
        this.paint.setStyle(Paint.Style.FILL);
        this.paint.setColor(-27392);
        r18.drawCircle(r6 - AndroidUtilities.dp(1.2f), AndroidUtilities.dp(5.0f) + r11, AndroidUtilities.dp(0.9f), this.paint);
        r18.drawCircle(r6 + AndroidUtilities.dp(1.2f), r11 + AndroidUtilities.dp(5.0f), AndroidUtilities.dp(0.9f), this.paint);
        return;
    L9:
        r10 = -13882322;
        goto L10
    L5:
        r9 = 1430010947;
        goto L6
    }
}
