package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/**
 * Editorial New Year backdrop for {@link IosgramWrappedSheet} supporting both Light and Dark themes:
 * soft aurora glow, subtle warm garland lights along the top edge, and calm floating snow crystals.
 *
 * <p>Zero per-frame allocations inside {@link #onDraw(Canvas)}, ~30 fps frame cadence,
 * and automatic pause when detached or hidden.
 */
public final class IosgramWrappedWinterView extends View {

    private static final int FLAKE_COUNT = 34;
    private static final int BULB_COUNT = 9;
    private static final long FRAME_DELAY_MS = 33L;

    private final float[] fx = new float[FLAKE_COUNT];
    private final float[] fy = new float[FLAKE_COUNT];
    private final float[] fr = new float[FLAKE_COUNT];
    private final float[] fvy = new float[FLAKE_COUNT];
    private final float[] fphase = new float[FLAKE_COUNT];
    private final int[] falpha = new int[FLAKE_COUNT];
    private final boolean[] fgold = new boolean[FLAKE_COUNT];

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint auroraPaintA = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint auroraPaintB = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wirePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bulbGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bulbCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flakePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wirePath = new Path();

    private boolean darkMode = true;
    private int lastW;
    private int lastH;
    private long lastTickMs;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow() || getVisibility() != VISIBLE) return;
            invalidate();
            postDelayed(this, FRAME_DELAY_MS);
        }
    };

    public IosgramWrappedWinterView(Context context) {
        super(context);
        final Random rnd = new Random(20261231L);
        for (int i = 0; i < FLAKE_COUNT; i++) {
            fx[i] = rnd.nextFloat();
            fy[i] = rnd.nextFloat();
            fr[i] = 1.4f + rnd.nextFloat() * 2.8f;
            fvy[i] = 0.011f + rnd.nextFloat() * 0.022f;
            fphase[i] = rnd.nextFloat() * 6.283f;
            falpha[i] = 48 + rnd.nextInt(96);
            fgold[i] = (i % 5 == 0);
        }
        wirePaint.setStyle(Paint.Style.STROKE);
        wirePaint.setStrokeWidth(2.0f);
        applyPalette();
    }

    public void setDarkMode(boolean dark) {
        if (this.darkMode == dark) return;
        this.darkMode = dark;
        applyPalette();
        if (lastW > 0 && lastH > 0) {
            rebuildShaders(lastW, lastH);
        }
        invalidate();
    }

    public boolean isDarkMode() {
        return darkMode;
    }

    private void applyPalette() {
        wirePaint.setColor(darkMode ? 0x26FFFFFF : 0x1E1F3A32);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        lastTickMs = SystemClock.uptimeMillis();
        removeCallbacks(ticker);
        post(ticker);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(ticker);
        super.onDetachedFromWindow();
    }

    private void rebuildShaders(int w, int h) {
        if (w <= 0 || h <= 0) return;
        final float d = getResources().getDisplayMetrics().density;
        wirePaint.setStrokeWidth(1.25f * d);
        if (darkMode) {
            bgPaint.setShader(new LinearGradient(
                0, 0, 0, h,
                new int[]{0xFF0A1219, 0xFF0F1C22, 0xFF091017},
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
            auroraPaintA.setShader(new RadialGradient(
                w * 0.84f, h * 0.11f, Math.max(w, h) * 0.56f,
                new int[]{0x2CF2C97D, 0x142A6F5B, 0x00000000},
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
            auroraPaintB.setShader(new RadialGradient(
                w * 0.14f, h * 0.78f, Math.max(w, h) * 0.58f,
                new int[]{0x223B82F6, 0x121E5647, 0x00000000},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        } else {
            bgPaint.setShader(new LinearGradient(
                0, 0, 0, h,
                new int[]{0xFFF7F9FC, 0xFFF1F5F9, 0xFFF8F6F1},
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
            auroraPaintA.setShader(new RadialGradient(
                w * 0.86f, h * 0.10f, Math.max(w, h) * 0.54f,
                new int[]{0x30F5C97B, 0x16BFE3D7, 0x00FFFFFF},
                new float[]{0f, 0.54f, 1f},
                Shader.TileMode.CLAMP));
            auroraPaintB.setShader(new RadialGradient(
                w * 0.14f, h * 0.80f, Math.max(w, h) * 0.56f,
                new int[]{0x24B8D4F8, 0x12CBE5DB, 0x00FFFFFF},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        }

        wirePath.reset();
        final float topY = 4f * d;
        final float sag = 11f * d;
        final float segW = (float) w / BULB_COUNT;
        wirePath.moveTo(0f, topY);
        for (int i = 0; i < BULB_COUNT; i++) {
            final float xMid = (i + 0.5f) * segW;
            final float xEnd = (i + 1f) * segW;
            wirePath.quadTo(xMid, topY + sag, xEnd, topY);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;
        if (w != lastW || h != lastH) {
            lastW = w;
            lastH = h;
            rebuildShaders(w, h);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) return;

        final long now = SystemClock.uptimeMillis();
        final float dt = Math.min(0.08f, Math.max(0.005f, (now - lastTickMs) / 1000f));
        lastTickMs = now;
        final float t = now / 1000f;
        final float d = getResources().getDisplayMetrics().density;

        canvas.drawRect(0, 0, w, h, bgPaint);
        canvas.drawRect(0, 0, w, h, auroraPaintA);
        canvas.drawRect(0, 0, w, h, auroraPaintB);

        // Subtle warm holiday garland along top edge
        canvas.drawPath(wirePath, wirePaint);
        final float topY = 4f * d;
        final float sag = 11f * d;
        final float segW = (float) w / BULB_COUNT;
        final int[] darkBulbs = {0xFFF4CE82, 0xFF6CD4B2, 0xFFF29B8E, 0xFF8CC5FF};
        final int[] lightBulbs = {0xFFD99B26, 0xFF2B8A6E, 0xFFD96B5C, 0xFF3B7DDD};
        final int[] palette = darkMode ? darkBulbs : lightBulbs;

        for (int i = 0; i < BULB_COUNT; i++) {
            final float bx = (i + 0.5f) * segW;
            final float by = topY + sag * 0.56f;
            final float pulse = 0.62f + 0.38f * (float) Math.sin(t * 1.9f + i * 1.15f);
            final int rgb = palette[i % palette.length] & 0x00FFFFFF;
            final int glowAlpha = Math.round((darkMode ? 44 : 28) * pulse);
            final int coreAlpha = Math.round((darkMode ? 210 : 175) * pulse);
            bulbGlowPaint.setColor((glowAlpha << 24) | rgb);
            bulbCorePaint.setColor((coreAlpha << 24) | rgb);
            canvas.drawCircle(bx, by, 8.5f * d, bulbGlowPaint);
            canvas.drawCircle(bx, by, 2.4f * d, bulbCorePaint);
        }

        // Gentle snow & golden dust particles
        for (int i = 0; i < FLAKE_COUNT; i++) {
            fy[i] += fvy[i] * dt;
            if (fy[i] > 1.03f) {
                fy[i] -= 1.06f;
            }
            final float sway = (float) Math.sin(t * 0.75f + fphase[i]) * 0.011f;
            float px = (fx[i] + sway) * w;
            if (px < 0f) px += w;
            if (px > w) px -= w;
            final float py = fy[i] * h;
            final int baseAlpha = darkMode ? falpha[i] : Math.round(falpha[i] * 0.68f);
            final int rgb;
            if (fgold[i]) {
                rgb = darkMode ? 0xF3CF82 : 0xC98D24;
            } else {
                rgb = darkMode ? 0xE8F1FF : 0x8BA5C4;
            }
            flakePaint.setColor((Math.min(255, baseAlpha) << 24) | rgb);
            canvas.drawCircle(px, py, fr[i] * (d * 0.52f), flakePaint);
        }
    }
}
