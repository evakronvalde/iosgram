package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.Theme;

import java.util.Calendar;
import java.util.Random;

/**
 * 32a User Req #7:
 * Simplified, battery-friendly iOS-style seasonal / holiday animations:
 * - Dec 24 – Jan 8: Gentle falling snow in header & chat background.
 * - Feb 14 (Valentine's Day): Soft floating/falling hearts.
 * - Oct 30 – Nov 1 (Halloween): Cute interactive hanging spider on a silk thread in the header!
 * - Apr 30 – May 2 (Spring): Gentle falling cherry petals.
 * Also supports a manual preview override in «Функции iOSgram» so any effect can be tested on any day.
 */
public class IosgramHolidayView extends View {

    public static final int EFFECT_AUTO = 0;
    public static final int EFFECT_NONE = -1;
    public static final int EFFECT_SNOW = 1;
    public static final int EFFECT_HEARTS = 2;
    public static final int EFFECT_HALLOWEEN_SPIDER = 3;
    public static final int EFFECT_PETALS = 4;

    private static final String KEY_PREVIEW_MODE = "holiday_preview_mode";
    private static final long EFFECT_CACHE_TTL_MS = 15_000L;
    private static volatile int cachedEffect = Integer.MIN_VALUE;
    private static volatile long cachedEffectAtMs;

    public static int previewMode() {
        return IosgramConfig.prefs().getInt(KEY_PREVIEW_MODE, EFFECT_AUTO);
    }

    public static void setPreviewMode(int mode) {
        IosgramConfig.prefs().edit().putInt(KEY_PREVIEW_MODE, mode).apply();
        cachedEffectAtMs = 0L;
        cachedEffect = Integer.MIN_VALUE;
    }

    public static void invalidateEffectCache() {
        cachedEffectAtMs = 0L;
        cachedEffect = Integer.MIN_VALUE;
    }

    public static String previewModeName(int mode) {
        switch (mode) {
            case EFFECT_SNOW: return t("Снег (Новый год)", "Snow (New Year)");
            case EFFECT_HEARTS: return t("Сердечки (14 февраля)", "Hearts (Feb 14)");
            case EFFECT_HALLOWEEN_SPIDER: return t("Паучок (Хэллоуин)", "Spider (Halloween)");
            case EFFECT_PETALS: return t("Лепестки (Весна)", "Petals (Spring)");
            case EFFECT_AUTO:
            default:
                return t("По календарю", "By Calendar");
        }
    }

    public static int resolveActiveEffect() {
        if (!IosgramConfig.holidayEffectsEnabled()) {
            return EFFECT_NONE;
        }
        final long now = SystemClock.elapsedRealtime();
        final int prev = cachedEffect;
        if (prev != Integer.MIN_VALUE && now - cachedEffectAtMs < EFFECT_CACHE_TTL_MS) {
            return prev;
        }
        final int resolved = computeActiveEffect();
        cachedEffect = resolved;
        cachedEffectAtMs = now;
        return resolved;
    }

    private static int computeActiveEffect() {
        try {
            final PowerManager pm = (PowerManager) ApplicationLoader.applicationContext.getSystemService(Context.POWER_SERVICE);
            if (pm != null && pm.isPowerSaveMode()) {
                return EFFECT_NONE;
            }
        } catch (Throwable ignore) {
        }
        final int preview = previewMode();
        if (preview != EFFECT_AUTO) {
            return preview;
        }
        final Calendar cal = Calendar.getInstance();
        final int month = cal.get(Calendar.MONTH); // 0-based: 0=Jan, 1=Feb, 9=Oct, 11=Dec
        final int day = cal.get(Calendar.DAY_OF_MONTH);

        // Dec 24 .. Jan 8: New Year / Christmas snow
        if ((month == Calendar.DECEMBER && day >= 24) || (month == Calendar.JANUARY && day <= 8)) {
            return EFFECT_SNOW;
        }
        // Feb 14: Valentine's Day hearts
        if (month == Calendar.FEBRUARY && day == 14) {
            return EFFECT_HEARTS;
        }
        // Oct 30 .. Nov 1: Halloween hanging spider
        if ((month == Calendar.OCTOBER && day >= 30) || (month == Calendar.NOVEMBER && day == 1)) {
            return EFFECT_HALLOWEEN_SPIDER;
        }
        // Apr 30 .. May 2: Spring petals
        if ((month == Calendar.APRIL && day == 30) || (month == Calendar.MAY && day <= 2)) {
            return EFFECT_PETALS;
        }
        return EFFECT_NONE;
    }

    private final boolean headerOnly;
    private final int maxParticles;
    private final float[] px, py, pSpeedY, pDriftPhase, pSize, pAlpha;
    private final Random rnd = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path heartPath = new Path();
    private boolean initialized;
    private long lastFrameMs;

    // Interactive spider state (Halloween)
    private float spiderBounceImpulse;
    private float spiderYOffset;
    private float spiderCurrentDrop;

    public IosgramHolidayView(Context context, boolean headerOnly) {
        super(context);
        this.headerOnly = headerOnly;
        this.maxParticles = headerOnly ? 18 : 28;
        this.px = new float[maxParticles];
        this.py = new float[maxParticles];
        this.pSpeedY = new float[maxParticles];
        this.pDriftPhase = new float[maxParticles];
        this.pSize = new float[maxParticles];
        this.pAlpha = new float[maxParticles];
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private void initParticles(int w, int h) {
        if (w <= 0 || h <= 0) return;
        for (int i = 0; i < maxParticles; i++) {
            px[i] = rnd.nextFloat() * w;
            py[i] = rnd.nextFloat() * h;
            pSpeedY[i] = dp(headerOnly ? (14f + rnd.nextFloat() * 18f) : (22f + rnd.nextFloat() * 28f));
            pDriftPhase[i] = rnd.nextFloat() * 6.283f;
            pSize[i] = dp(2.2f + rnd.nextFloat() * 3.4f);
            pAlpha[i] = 0.35f + rnd.nextFloat() * 0.50f;
        }
        initialized = true;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            initParticles(w, h);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        final int eff = resolveActiveEffect();
        if (eff == EFFECT_HALLOWEEN_SPIDER && event.getAction() == MotionEvent.ACTION_DOWN) {
            final float sx = getWidth() - dp(86);
            final float sy = spiderCurrentDrop;
            if (Math.hypot(event.getX() - sx, event.getY() - sy) <= dp(28)) {
                spiderBounceImpulse = -dp(26);
                invalidate();
                return true;
            }
        }
        return false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int effect = resolveActiveEffect();
        if (effect == EFFECT_NONE || !isAttachedToWindow() || !isShown()
                || getWindowVisibility() != View.VISIBLE || !ApplicationLoader.isScreenOn
                || ApplicationLoader.mainInterfacePaused) {
            return;
        }
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (!initialized) {
            initParticles(w, h);
        }

        final long now = SystemClock.uptimeMillis();
        final float dt = lastFrameMs == 0 ? 0.016f : Math.min(0.05f, (now - lastFrameMs) / 1000f);
        lastFrameMs = now;
        final boolean dark = Theme.isCurrentThemeDark();

        if (effect == EFFECT_HALLOWEEN_SPIDER) {
            if (headerOnly) {
                drawHangingSpider(canvas, w, h, now, dt, dark);
                final boolean bouncing = Math.abs(spiderBounceImpulse) > 0.35f || Math.abs(spiderYOffset) > 0.35f;
                postInvalidateDelayed(bouncing ? 32 : 66);
            }
            return;
        }

        for (int i = 0; i < maxParticles; i++) {
            py[i] += pSpeedY[i] * dt;
            px[i] += (float) Math.sin(now * 0.0014 + pDriftPhase[i]) * dp(8f) * dt;
            if (py[i] > h + dp(10)) {
                py[i] = -dp(8);
                px[i] = rnd.nextFloat() * w;
            }
            if (px[i] < -dp(8)) px[i] = w + dp(6);
            else if (px[i] > w + dp(8)) px[i] = -dp(6);

            final int alpha = (int) (255 * pAlpha[i] * (headerOnly ? 0.9f : 0.65f));
            if (effect == EFFECT_SNOW) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor((dark ? 0x00FFFFFF : 0x008FAADC) | (alpha << 24));
                canvas.drawCircle(px[i], py[i], pSize[i] * 0.65f, paint);
            } else if (effect == EFFECT_HEARTS) {
                paint.setStyle(Paint.Style.FILL);
                final int base = (i % 2 == 0) ? 0x00FF375F : 0x00FF6482;
                paint.setColor(base | (alpha << 24));
                drawMiniHeart(canvas, px[i], py[i], pSize[i] * 1.35f);
            } else if (effect == EFFECT_PETALS) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x00FFB3C6 | (alpha << 24));
                canvas.save();
                canvas.translate(px[i], py[i]);
                canvas.rotate((now * 0.04f + i * 37f) % 360f);
                canvas.drawOval(-pSize[i], -pSize[i] * 0.55f, pSize[i], pSize[i] * 0.55f, paint);
                canvas.restore();
            }
        }
        // ~15 fps gentle seasonal cadence -> halves GPU/RenderThread/LiquidGlass wakeups vs 33 fps
        postInvalidateDelayed(66);
    }

    private void drawMiniHeart(Canvas canvas, float cx, float cy, float r) {
        heartPath.reset();
        heartPath.moveTo(cx, cy + r * 0.65f);
        heartPath.cubicTo(cx - r * 1.2f, cy - r * 0.1f, cx - r * 0.65f, cy - r * 1.05f, cx, cy - r * 0.35f);
        heartPath.cubicTo(cx + r * 0.65f, cy - r * 1.05f, cx + r * 1.2f, cy - r * 0.1f, cx, cy + r * 0.65f);
        heartPath.close();
        canvas.drawPath(heartPath, paint);
    }

    private void drawHangingSpider(Canvas canvas, int w, int h, long now, float dt, boolean dark) {
        // Spring-damped bounce when tapped + gentle idle sway
        spiderYOffset += spiderBounceImpulse * dt * 5f;
        spiderBounceImpulse += (-spiderYOffset * 14f - spiderBounceImpulse * 4.5f) * dt;
        final float baseDrop = Math.min(h * 0.72f, dp(42)) + (float) Math.sin(now * 0.0018) * dp(4.5f);
        spiderCurrentDrop = Math.max(dp(12), baseDrop + spiderYOffset);
        final float swayX = (float) Math.sin(now * 0.0013) * dp(3.5f);
        final float anchorX = w - dp(86);
        final float sx = anchorX + swayX;
        final float sy = spiderCurrentDrop;

        // Silk thread
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1f));
        paint.setColor(dark ? 0x66FFFFFF : 0x553C3C43);
        canvas.drawLine(anchorX, 0, sx, sy - dp(4), paint);

        // Spider body & head
        final int bodyColor = dark ? 0xFFE5E5EA : 0xFF2C2C2E;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(bodyColor);
        canvas.drawCircle(sx, sy, dp(4.6f), paint);
        canvas.drawCircle(sx, sy + dp(4.4f), dp(3.1f), paint);

        // 8 tiny legs
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.15f));
        for (int side = -1; side <= 1; side += 2) {
            for (int leg = 0; leg < 4; leg++) {
                final float ly = sy - dp(2.2f) + leg * dp(1.8f);
                final float wiggle = (float) Math.sin(now * 0.006 + leg + side) * dp(0.8f);
                canvas.drawLine(sx + side * dp(3.5f), ly, sx + side * dp(8.5f), ly - dp(1.5f - leg * 0.9f) + wiggle, paint);
            }
        }

        // Two tiny orange Halloween eyes!
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFF9500);
        canvas.drawCircle(sx - dp(1.2f), sy + dp(5.0f), dp(0.9f), paint);
        canvas.drawCircle(sx + dp(1.2f), sy + dp(5.0f), dp(0.9f), paint);
    }
}
