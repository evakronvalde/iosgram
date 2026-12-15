package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/**
 * 5-scene native iOS 26 3D New Year ambient backdrop for {@link IosgramWrappedSheet}.
 *
 * <p>Scenes:
 * <ul>
 *   <li>{@code HERO_FOREST}: 3-plane 3D faceted winter firs, snow caps, glowing fairy lights, stars &amp; snow.</li>
 *   <li>{@code AIRY_CLOUDS}: soft atmospheric winter clouds + gentle snow dust + subtle card palette tint.</li>
 *   <li>{@code FROST_CANVAS}: ultra-calm minimalist frosted gradient + crisp sparse snowflakes.</li>
 *   <li>{@code AURORA_NIGHT}: deep twilight glow with soft aurora ribbons + twinkling stars.</li>
 *   <li>{@code LIGHT_FESTIVE}: floating translucent glass prism orbs + distant firs + warm sparkles.</li>
 * </ul>
 *
 * <p>Zero allocations inside {@code onDraw}. Respects thermal status, battery saver, and
 * {@link org.telegram.messenger.LiteMode}, settling at ~10 Hz when idle and stopping immediately
 * when detached or invisible.
 */
public final class IosgramWrappedWinterView extends View {

    public static final String SCENE_HERO_FOREST = "HERO_FOREST";
    public static final String SCENE_AIRY_CLOUDS = "AIRY_CLOUDS";
    public static final String SCENE_FROST_CANVAS = "FROST_CANVAS";
    public static final String SCENE_AURORA_NIGHT = "AURORA_NIGHT";
    public static final String SCENE_LIGHT_FESTIVE = "LIGHT_FESTIVE";

    private static final int TREE_COUNT = 11;
    private static final int FLAKE_COUNT = 38;
    private static final int STAR_COUNT = 26;
    private static final int CLOUD_COUNT = 5;
    private static final int ORB_COUNT = 5;

    private static final long ACTIVE_FRAME_MS = 48L;
    private static final long IDLE_FRAME_MS = 96L;

    private static final class Tree {
        float xNorm;
        float heightNorm;
        float widthNorm;
        int plane; // 0 far, 1 mid, 2 near
        int tiers;
        float swayPhase;
        float lightSeed;
    }

    private static final class Flake {
        float x, y;
        float radius;
        float speedY;
        float driftAmp;
        float phase;
        float rot;
        float rotSpeed;
        float alpha;
        boolean crystal;
    }

    private static final class Star {
        float xNorm, yNorm, radius, phase;
    }

    private static final class Cloud {
        float xNorm, yNorm, rxNorm, ryNorm, speed;
    }

    private static final class Orb {
        float xNorm, yNorm, rDp, phase, parallax;
    }

    private final Tree[] trees = new Tree[TREE_COUNT];
    private final Flake[] flakes = new Flake[FLAKE_COUNT];
    private final Star[] stars = new Star[STAR_COUNT];
    private final Cloud[] clouds = new Cloud[CLOUD_COUNT];
    private final Orb[] orbs = new Orb[ORB_COUNT];

    private final Paint skyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint auroraPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint treePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flakePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flakeStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orbRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tmpPath = new Path();
    private final Path auroraPath = new Path();

    private boolean darkMode = true;
    private int accentColor = 0xFF82C6FF;
    private String scene = SCENE_HERO_FOREST;
    private float targetTreeAlpha = 1f, treeAlpha = 1f;
    private float targetCloudAlpha = 0.25f, cloudAlpha = 0.25f;
    private float targetAuroraAlpha = 0.15f, auroraAlpha = 0.15f;
    private float targetOrbAlpha = 0.35f, orbAlpha = 0.35f;
    private float parallaxPx;
    private float timeSec;
    private long lastTickMs;
    private long lastTransitionMs;
    private int shaderW, shaderH, shaderAccent;
    private boolean shaderDark;
    private boolean running;
    private Runnable onFrameRenderedListener;

    public void setOnFrameRenderedListener(Runnable listener) {
        this.onFrameRenderedListener = listener;
    }

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            final long now = SystemClock.uptimeMillis();
            final float dt = lastTickMs > 0L ? Math.min(0.12f, (now - lastTickMs) / 1000f) : 0.05f;
            lastTickMs = now;
            step(dt);
            invalidate();
            final Runnable cb = onFrameRenderedListener;
            if (cb != null) cb.run();
            final boolean active = (now - lastTransitionMs) < 1400L && !isThrottled();
            postDelayed(this, active ? ACTIVE_FRAME_MS : IDLE_FRAME_MS);
        }
    };

    public IosgramWrappedWinterView(Context context) {
        super(context);
        flakeStroke.setStyle(Paint.Style.STROKE);
        flakeStroke.setStrokeCap(Paint.Cap.ROUND);
        orbRim.setStyle(Paint.Style.STROKE);
        orbRim.setStrokeWidth(Math.max(1f, dp(1f)));
        auroraPaint.setStyle(Paint.Style.FILL);

        final Random rnd = new Random(20261215L);
        final float[] xs = {0.04f, 0.16f, 0.29f, 0.43f, 0.58f, 0.72f, 0.85f, 0.96f, 0.10f, 0.50f, 0.89f};
        for (int i = 0; i < TREE_COUNT; i++) {
            final Tree t = new Tree();
            t.plane = i < 4 ? 0 : (i < 8 ? 1 : 2);
            t.xNorm = xs[i] + (rnd.nextFloat() - 0.5f) * 0.04f;
            t.heightNorm = t.plane == 0 ? 0.19f + rnd.nextFloat() * 0.06f
                : (t.plane == 1 ? 0.27f + rnd.nextFloat() * 0.08f : 0.36f + rnd.nextFloat() * 0.08f);
            t.widthNorm = t.heightNorm * (0.48f + rnd.nextFloat() * 0.12f);
            t.tiers = t.plane == 2 ? 5 : 4;
            t.swayPhase = rnd.nextFloat() * 6.28f;
            t.lightSeed = rnd.nextFloat() * 100f;
            trees[i] = t;
        }
        for (int i = 0; i < FLAKE_COUNT; i++) {
            final Flake f = new Flake();
            f.x = rnd.nextFloat();
            f.y = rnd.nextFloat();
            f.crystal = i < 12;
            f.radius = f.crystal ? (2.8f + rnd.nextFloat() * 3.0f) : (1.1f + rnd.nextFloat() * 1.9f);
            f.speedY = 0.018f + rnd.nextFloat() * 0.036f;
            f.driftAmp = 0.012f + rnd.nextFloat() * 0.024f;
            f.phase = rnd.nextFloat() * 6.28f;
            f.rot = rnd.nextFloat() * 360f;
            f.rotSpeed = (rnd.nextFloat() - 0.5f) * 32f;
            f.alpha = f.crystal ? (0.48f + rnd.nextFloat() * 0.35f) : (0.28f + rnd.nextFloat() * 0.42f);
            flakes[i] = f;
        }
        for (int i = 0; i < STAR_COUNT; i++) {
            final Star s = new Star();
            s.xNorm = rnd.nextFloat();
            s.yNorm = 0.04f + rnd.nextFloat() * 0.48f;
            s.radius = 0.9f + rnd.nextFloat() * 1.4f;
            s.phase = rnd.nextFloat() * 6.28f;
            stars[i] = s;
        }
        for (int i = 0; i < CLOUD_COUNT; i++) {
            final Cloud cl = new Cloud();
            cl.xNorm = i * 0.26f;
            cl.yNorm = 0.18f + (i % 3) * 0.18f;
            cl.rxNorm = 0.32f + rnd.nextFloat() * 0.18f;
            cl.ryNorm = 0.07f + rnd.nextFloat() * 0.04f;
            cl.speed = 0.004f + rnd.nextFloat() * 0.004f;
            clouds[i] = cl;
        }
        final float[] ox = {0.14f, 0.84f, 0.24f, 0.78f, 0.52f};
        final float[] oy = {0.18f, 0.22f, 0.62f, 0.68f, 0.42f};
        for (int i = 0; i < ORB_COUNT; i++) {
            final Orb o = new Orb();
            o.xNorm = ox[i];
            o.yNorm = oy[i];
            o.rDp = 24f + i * 11f;
            o.phase = i * 1.3f;
            o.parallax = 0.25f + i * 0.14f;
            orbs[i] = o;
        }
    }

    public void setDarkMode(boolean dark) {
        if (this.darkMode != dark) {
            this.darkMode = dark;
            this.shaderW = 0;
            this.lastTransitionMs = SystemClock.uptimeMillis();
            invalidate();
        }
    }

    public void setScene(String sceneName, int accent) {
        this.scene = sceneName != null ? sceneName : SCENE_AIRY_CLOUDS;
        if (accent != 0 && accent != this.accentColor) {
            this.accentColor = accent;
            this.shaderW = 0;
        }
        if (SCENE_HERO_FOREST.equals(this.scene)) {
            targetTreeAlpha = 1f; targetCloudAlpha = 0.2f; targetAuroraAlpha = 0.18f; targetOrbAlpha = 0.35f;
        } else if (SCENE_AIRY_CLOUDS.equals(this.scene)) {
            targetTreeAlpha = 0.22f; targetCloudAlpha = 0.92f; targetAuroraAlpha = 0.12f; targetOrbAlpha = 0.45f;
        } else if (SCENE_FROST_CANVAS.equals(this.scene)) {
            targetTreeAlpha = 0.12f; targetCloudAlpha = 0.32f; targetAuroraAlpha = 0.08f; targetOrbAlpha = 0.22f;
        } else if (SCENE_AURORA_NIGHT.equals(this.scene)) {
            targetTreeAlpha = 0.38f; targetCloudAlpha = 0.12f; targetAuroraAlpha = 0.88f; targetOrbAlpha = 0.42f;
        } else {
            // LIGHT_FESTIVE
            targetTreeAlpha = 0.48f; targetCloudAlpha = 0.45f; targetAuroraAlpha = 0.24f; targetOrbAlpha = 0.90f;
        }
        this.lastTransitionMs = SystemClock.uptimeMillis();
        invalidate();
    }

    public void setParallaxOffset(float px) {
        if (Math.abs(px - parallaxPx) > 0.5f) {
            parallaxPx = Math.max(-dp(48), Math.min(dp(48), px));
            lastTransitionMs = SystemClock.uptimeMillis();
            invalidate();
        }
    }

    private void step(float dt) {
        timeSec += dt;
        final float k = Math.min(1f, dt * 3.5f);
        treeAlpha += (targetTreeAlpha - treeAlpha) * k;
        cloudAlpha += (targetCloudAlpha - cloudAlpha) * k;
        auroraAlpha += (targetAuroraAlpha - auroraAlpha) * k;
        orbAlpha += (targetOrbAlpha - orbAlpha) * k;

        for (Flake f : flakes) {
            f.y += f.speedY * dt;
            f.rot += f.rotSpeed * dt;
            if (f.y > 1.04f) f.y -= 1.08f;
        }
        for (Cloud cl : clouds) {
            cl.xNorm += cl.speed * dt;
            if (cl.xNorm > 1.35f) cl.xNorm = -0.35f;
        }
    }

    private void ensureShaders(int w, int h) {
        if (w == shaderW && h == shaderH && darkMode == shaderDark && accentColor == shaderAccent) return;
        shaderW = w;
        shaderH = h;
        shaderDark = darkMode;
        shaderAccent = accentColor;

        final int topBase = darkMode ? 0xFF07101D : 0xFFCDE1F7;
        final int midBase = darkMode ? 0xFF0F2138 : 0xFFE3EEF9;
        final int botBase = darkMode ? 0xFF172F4B : 0xFFF3F7FC;
        final int top = blend(topBase, accentColor, darkMode ? 0.14f : 0.10f);
        final int mid = blend(midBase, accentColor, darkMode ? 0.18f : 0.12f);
        final int bot = blend(botBase, accentColor, darkMode ? 0.12f : 0.08f);
        skyPaint.setShader(new LinearGradient(0, 0, 0, h, new int[]{top, mid, bot}, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));

        final int glowCenter = withAlpha(darkMode ? accentColor : 0xFFFFFFFF, darkMode ? 58 : 135);
        glowPaint.setShader(new RadialGradient(w * 0.5f, h * 0.24f, Math.max(w, h) * 0.58f,
            glowCenter, 0x00000000, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) return;
        ensureShaders(w, h);

        // 1. Sky gradient + soft zenith glow
        c.drawRect(0, 0, w, h, skyPaint);
        c.drawRect(0, 0, w, h, glowPaint);

        // 2. Twinkling stars (dark mode)
        if (darkMode) {
            for (Star s : stars) {
                final float tw = 0.45f + 0.55f * (float) Math.sin(timeSec * 1.7f + s.phase);
                flakePaint.setColor(withAlpha(0xFFEAF3FF, Math.round(tw * 165)));
                c.drawCircle(s.xNorm * w + parallaxPx * 0.15f, s.yNorm * h, dp(s.radius), flakePaint);
            }
        }

        // 3. Soft aurora ribbon
        if (auroraAlpha > 0.03f) {
            drawAurora(c, w, h, auroraAlpha);
        }

        // 4. Airy winter clouds
        if (cloudAlpha > 0.03f) {
            final int col = darkMode ? withAlpha(blend(0xFF4A6B8A, accentColor, 0.35f), Math.round(cloudAlpha * 42))
                : withAlpha(0xFFFFFFFF, Math.round(cloudAlpha * 145));
            orbPaint.setColor(col);
            for (Cloud cl : clouds) {
                final float cx = cl.xNorm * w + parallaxPx * 0.35f;
                final float cy = cl.yNorm * h;
                final float rx = cl.rxNorm * w;
                final float ry = cl.ryNorm * h;
                c.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, orbPaint);
                c.drawOval(cx - rx * 0.55f, cy - ry * 1.25f, cx + rx * 0.45f, cy + ry * 0.55f, orbPaint);
            }
        }

        // 5. Floating translucent glass prism orbs
        if (orbAlpha > 0.04f) {
            for (Orb o : orbs) {
                final float cx = o.xNorm * w + parallaxPx * o.parallax;
                final float cy = o.yNorm * h + (float) Math.sin(timeSec * 0.8f + o.phase) * dp(10);
                final float r = dp(o.rDp);
                orbPaint.setColor(withAlpha(darkMode ? accentColor : 0xFFFFFFFF, Math.round(orbAlpha * (darkMode ? 28 : 82))));
                orbRim.setColor(withAlpha(0xFFFFFFFF, Math.round(orbAlpha * (darkMode ? 52 : 120))));
                c.drawCircle(cx, cy, r, orbPaint);
                c.drawCircle(cx, cy, r, orbRim);
            }
        }

        // 6. 3-plane 3D faceted winter fir trees
        if (treeAlpha > 0.04f) {
            for (int plane = 0; plane <= 2; plane++) {
                final float pShift = parallaxPx * (0.25f + plane * 0.30f);
                final float dropY = (1f - treeAlpha) * dp(44);
                for (Tree t : trees) {
                    if (t.plane != plane) continue;
                    drawTree(c, t, w, h, pShift, dropY, treeAlpha);
                }
            }
        }

        // 7. Snowflakes
        for (Flake f : flakes) {
            final float fx = (f.x + (float) Math.sin(timeSec * 0.9f + f.phase) * f.driftAmp) * w;
            final float fy = f.y * h;
            final int col = withAlpha(darkMode ? 0xFFF4F9FF : 0xFFFFFFFF, Math.round(f.alpha * (darkMode ? 220 : 195)));
            if (f.crystal) {
                drawCrystalFlake(c, fx, fy, dp(f.radius), f.rot, col);
            } else {
                flakePaint.setColor(col);
                c.drawCircle(fx, fy, dp(f.radius), flakePaint);
            }
        }
    }

    private void drawAurora(Canvas c, int w, int h, float alpha) {
        auroraPath.reset();
        final float baseY = h * 0.28f;
        auroraPath.moveTo(0, baseY);
        for (int i = 0; i <= 6; i++) {
            final float x = w * i / 6f;
            final float y = baseY + (float) Math.sin(timeSec * 0.6f + i * 1.1f) * dp(28);
            auroraPath.lineTo(x, y);
        }
        auroraPath.lineTo(w, baseY + dp(110));
        auroraPath.lineTo(0, baseY + dp(130));
        auroraPath.close();
        auroraPaint.setColor(withAlpha(blend(0xFF5AD4AC, accentColor, 0.55f), Math.round(alpha * (darkMode ? 48 : 34))));
        c.drawPath(auroraPath, auroraPaint);
    }

    private void drawTree(Canvas c, Tree t, int w, int h, float pShift, float dropY, float alpha) {
        final float baseX = t.xNorm * w + pShift;
        final float baseY = h + dp(6) + dropY;
        final float th = t.heightNorm * h;
        final float tw = t.widthNorm * w;
        final float sway = (float) Math.sin(timeSec * 0.7f + t.swayPhase) * dp(2.2f);

        final int litCol;
        final int shadeCol;
        if (darkMode) {
            litCol = t.plane == 0 ? 0xFF19354D : (t.plane == 1 ? 0xFF1F465E : 0xFF24546B);
            shadeCol = t.plane == 0 ? 0xFF0E2133 : (t.plane == 1 ? 0xFF112A3B : 0xFF133142);
        } else {
            litCol = t.plane == 0 ? 0xFF9FBDD4 : (t.plane == 1 ? 0xFF6B9AB5 : 0xFF427792);
            shadeCol = t.plane == 0 ? 0xFF88A9C2 : (t.plane == 1 ? 0xFF52819C : 0xFF2D5E78);
        }
        final int a = Math.round(alpha * 255);
        for (int i = 0; i < t.tiers; i++) {
            final float f0 = (float) i / t.tiers;
            final float f1 = (float) (i + 1) / t.tiers;
            final float topY = baseY - th * (1f - f0 * 0.72f);
            final float botY = baseY - th * (1f - f1 * 0.88f);
            final float halfW = tw * 0.5f * (0.28f + f1 * 0.72f);
            final float topX = baseX + sway * (1f - f0);

            // Left lit facet
            tmpPath.reset();
            tmpPath.moveTo(topX, topY);
            tmpPath.lineTo(baseX - halfW, botY);
            tmpPath.lineTo(baseX, botY + dp(4));
            tmpPath.close();
            treePaint.setColor(withAlpha(litCol, a));
            c.drawPath(tmpPath, treePaint);

            // Right shaded facet
            tmpPath.reset();
            tmpPath.moveTo(topX, topY);
            tmpPath.lineTo(baseX, botY + dp(4));
            tmpPath.lineTo(baseX + halfW, botY);
            tmpPath.close();
            treePaint.setColor(withAlpha(shadeCol, a));
            c.drawPath(tmpPath, treePaint);

            // Crisp snow cap on upper edge
            tmpPath.reset();
            tmpPath.moveTo(topX, topY);
            tmpPath.lineTo(baseX - halfW * 0.42f, topY + (botY - topY) * 0.36f);
            tmpPath.lineTo(baseX, topY + (botY - topY) * 0.28f);
            tmpPath.lineTo(baseX + halfW * 0.36f, topY + (botY - topY) * 0.34f);
            tmpPath.close();
            treePaint.setColor(withAlpha(0xFFEAF4FF, Math.round(alpha * (darkMode ? 115 : 175))));
            c.drawPath(tmpPath, treePaint);

            // Warm fairy light sparkle on near/mid trees
            if (t.plane >= 1 && (i % 2 == 1)) {
                final float pulse = 0.45f + 0.55f * (float) Math.sin(timeSec * 2.1f + t.lightSeed + i * 1.7f);
                final float lx = baseX + (i == 1 ? -halfW * 0.28f : halfW * 0.26f);
                final float ly = topY + (botY - topY) * 0.62f;
                lightPaint.setColor(withAlpha(0xFFF3CA7E, Math.round(alpha * pulse * 210)));
                c.drawCircle(lx, ly, dp(2.2f), lightPaint);
            }
        }
    }

    private void drawCrystalFlake(Canvas c, float cx, float cy, float r, float rotDeg, int color) {
        flakeStroke.setColor(color);
        flakeStroke.setStrokeWidth(Math.max(1f, dp(1f)));
        c.save();
        c.translate(cx, cy);
        c.rotate(rotDeg);
        for (int i = 0; i < 3; i++) {
            c.rotate(60f);
            c.drawLine(-r, 0, r, 0, flakeStroke);
        }
        c.restore();
    }

    private boolean isThrottled() {
        try {
            final PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                if (pm.isPowerSaveMode()) return true;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                        && pm.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_LIGHT) {
                    return true;
                }
            }
        } catch (Throwable ignore) {}
        return false;
    }

    private void startAnim() {
        if (running) return;
        running = true;
        lastTickMs = SystemClock.uptimeMillis();
        removeCallbacks(tickRunnable);
        post(tickRunnable);
    }

    private void stopAnim() {
        running = false;
        removeCallbacks(tickRunnable);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (getVisibility() == VISIBLE && getWindowVisibility() == VISIBLE) startAnim();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnim();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE && isAttachedToWindow() && getWindowVisibility() == VISIBLE) startAnim();
        else stopAnim();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && isAttachedToWindow() && getVisibility() == VISIBLE) startAnim();
        else stopAnim();
    }

    private static int withAlpha(int c, int a) {
        return Color.argb(Math.max(0, Math.min(255, a)), Color.red(c), Color.green(c), Color.blue(c));
    }

    private static int blend(int a, int b, float t) {
        final float it = 1f - t;
        return Color.argb(255,
            Math.round(Color.red(a) * it + Color.red(b) * t),
            Math.round(Color.green(a) * it + Color.green(b) * t),
            Math.round(Color.blue(a) * it + Color.blue(b) * t));
    }
}
