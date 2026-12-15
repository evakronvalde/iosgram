package org.telegram.ui.iosgram;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.SharedConfig;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Purely visual decorative floating gifts displayed around a Profile V2 avatar strictly when the
 * profile has ZERO pinned collectible (NFT) gifts.
 *
 * <p>Architectural isolation contract:
 * <ul>
 *   <li>Zero dependency on Telegram Stars, collectible ownership, gift inventory, balance,
 *       collections, account data, or network fetches.</li>
 *   <li>Never opens a gift ownership sheet, never presents itself as an NFT, and never substitutes
 *       for real pinned collectible gifts.</li>
 *   <li>Extensible catalog: add new {@link DecorativeGiftDef} entries via {@link #registerVariant}
 *       without modifying layout, scheduling, or animation code.</li>
 *   <li>Caps simultaneous active items at {@link #MAX_ACTIVE_DEFAULT} (or {@link #MAX_ACTIVE_NARROW}
 *       on narrow screens) and prevents duplicates across both currently active and recently shown
 *       variants via {@link VariantPicker}.</li>
 * </ul>
 */
public final class IosgramProfileV2DecorativeGifts {

    public static final int MAX_ACTIVE_DEFAULT = 6;
    public static final int MAX_ACTIVE_NARROW = 5;
    public static final float NARROW_SCREEN_DP = 360.0f;
    private static final int BITMAP_SIZE_PX = 96;

    /** Broad silhouette group used to keep neighbouring gifts visually diverse. */
    public static final int GROUP_BOX = 0;
    public static final int GROUP_PLUSH_FLOWER = 1;
    public static final int GROUP_TREAT = 2;
    public static final int GROUP_JEWEL = 3;
    public static final int GROUP_PARTY = 4;

    public interface GiftGlyphRenderer {
        void draw(Canvas canvas, float size);
    }

    public static final class DecorativeGiftDef {
        public final String id;
        public final int shapeGroup;
        public final int tintColor;
        public final float sizeWeight; // 0.88 .. 1.14 visual scale factor
        public final GiftGlyphRenderer renderer;

        public DecorativeGiftDef(String id, int shapeGroup, int tintColor, float sizeWeight, GiftGlyphRenderer renderer) {
            this.id = id;
            this.shapeGroup = shapeGroup;
            this.tintColor = tintColor | 0xFF000000;
            this.sizeWeight = sizeWeight;
            this.renderer = renderer;
        }
    }

    private static final ArrayList<DecorativeGiftDef> CATALOG = new ArrayList<>(24);
    private static boolean catalogInitialized;

    public static synchronized void registerVariant(DecorativeGiftDef def) {
        ensureCatalog();
        if (def == null || def.id == null) {
            return;
        }
        for (int i = 0; i < CATALOG.size(); i++) {
            if (CATALOG.get(i).id.equals(def.id)) {
                CATALOG.set(i, def);
                return;
            }
        }
        CATALOG.add(def);
    }

    public static synchronized List<DecorativeGiftDef> getCatalog() {
        ensureCatalog();
        return Collections.unmodifiableList(new ArrayList<>(CATALOG));
    }

    private static void ensureCatalog() {
        if (catalogInitialized) {
            return;
        }
        catalogInitialized = true;
        // 18 visually distinct ordinary (non-NFT) gifts: varied silhouettes, palettes, ribbons, and finishes.
        CATALOG.add(new DecorativeGiftDef("coral_ribbon_box", GROUP_BOX, 0xFFFF6B7A, 1.02f, IosgramProfileV2DecorativeGifts::drawCoralRibbonBox));
        CATALOG.add(new DecorativeGiftDef("emerald_stripe_tall", GROUP_BOX, 0xFF34C77B, 0.98f, IosgramProfileV2DecorativeGifts::drawEmeraldStripeTall));
        CATALOG.add(new DecorativeGiftDef("lavender_hatbox", GROUP_BOX, 0xFFB185FF, 0.96f, IosgramProfileV2DecorativeGifts::drawLavenderHatbox));
        CATALOG.add(new DecorativeGiftDef("mint_polka_cube", GROUP_BOX, 0xFF47D7C8, 0.94f, IosgramProfileV2DecorativeGifts::drawMintPolkaCube));
        CATALOG.add(new DecorativeGiftDef("plush_teddy", GROUP_PLUSH_FLOWER, 0xFFE39E5C, 1.08f, IosgramProfileV2DecorativeGifts::drawPlushTeddy));
        CATALOG.add(new DecorativeGiftDef("rose_bouquet", GROUP_PLUSH_FLOWER, 0xFFFF4D6D, 1.04f, IosgramProfileV2DecorativeGifts::drawRoseBouquet));
        CATALOG.add(new DecorativeGiftDef("sakura_blossom", GROUP_PLUSH_FLOWER, 0xFFFF9EC4, 0.95f, IosgramProfileV2DecorativeGifts::drawSakuraBlossom));
        CATALOG.add(new DecorativeGiftDef("birthday_cake", GROUP_TREAT, 0xFFFFA857, 1.04f, IosgramProfileV2DecorativeGifts::drawBirthdayCake));
        CATALOG.add(new DecorativeGiftDef("berry_cupcake", GROUP_TREAT, 0xFFFF7EB6, 0.96f, IosgramProfileV2DecorativeGifts::drawBerryCupcake));
        CATALOG.add(new DecorativeGiftDef("swirl_lollipop", GROUP_TREAT, 0xFFFF6E91, 0.94f, IosgramProfileV2DecorativeGifts::drawSwirlLollipop));
        CATALOG.add(new DecorativeGiftDef("cozy_cocoa", GROUP_TREAT, 0xFFE07A5F, 0.96f, IosgramProfileV2DecorativeGifts::drawCozyCocoa));
        CATALOG.add(new DecorativeGiftDef("ruby_heart", GROUP_JEWEL, 0xFFFF3B5C, 1.00f, IosgramProfileV2DecorativeGifts::drawRubyHeart));
        CATALOG.add(new DecorativeGiftDef("golden_star", GROUP_JEWEL, 0xFFFFCC33, 1.00f, IosgramProfileV2DecorativeGifts::drawGoldenStar));
        CATALOG.add(new DecorativeGiftDef("sapphire_gem", GROUP_JEWEL, 0xFF4DA6FF, 0.98f, IosgramProfileV2DecorativeGifts::drawSapphireGem));
        CATALOG.add(new DecorativeGiftDef("golden_crown", GROUP_JEWEL, 0xFFFFBF29, 1.02f, IosgramProfileV2DecorativeGifts::drawGoldenCrown));
        CATALOG.add(new DecorativeGiftDef("velvet_ring_box", GROUP_JEWEL, 0xFF5E7CE2, 0.96f, IosgramProfileV2DecorativeGifts::drawVelvetRingBox));
        CATALOG.add(new DecorativeGiftDef("pastel_balloons", GROUP_PARTY, 0xFF5AC8FA, 1.06f, IosgramProfileV2DecorativeGifts::drawPastelBalloons));
        CATALOG.add(new DecorativeGiftDef("party_popper", GROUP_PARTY, 0xFFFFB340, 1.02f, IosgramProfileV2DecorativeGifts::drawPartyPopper));
    }

    /**
     * Pure-Java duplicate-free selector used both at runtime and in unit verification tests.
     * Guarantees no variant repeats among currently active slots, and avoids recently shown
     * variants for as long as other variants remain available.
     */
    public static final class VariantPicker {
        private final int totalCount;
        private final int[] shapeGroups;
        private final int recentWindow;
        private final Random random;
        private final Deque<Integer> recent = new ArrayDeque<>();
        private final Set<Integer> active = new HashSet<>();

        public void cancel(int index) {
            active.remove(index);
        }

        public VariantPicker(int totalCount, int[] shapeGroups, int maxActive, long seed) {
            this.totalCount = Math.max(1, totalCount);
            this.shapeGroups = shapeGroups;
            this.random = new Random(seed);
            // Leave comfortable headroom so the pool stays unpredictable without starving.
            this.recentWindow = Math.max(0, Math.min(10, this.totalCount - Math.max(1, maxActive) - 2));
        }

        public int pickNext(int[] activeGroupCounts) {
            final ArrayList<Integer> fresh = new ArrayList<>(totalCount);
            final ArrayList<Integer> nonActive = new ArrayList<>(totalCount);
            for (int i = 0; i < totalCount; i++) {
                if (active.contains(i)) {
                    continue;
                }
                nonActive.add(i);
                if (!recent.contains(i)) {
                    fresh.add(i);
                }
            }
            final ArrayList<Integer> pool;
            if (!fresh.isEmpty()) {
                pool = fresh;
            } else if (!nonActive.isEmpty()) {
                pool = nonActive;
            } else {
                return random.nextInt(totalCount);
            }

            // Prefer under-represented shape groups so several boxes or treats do not cluster.
            int chosen = pool.get(random.nextInt(pool.size()));
            if (shapeGroups != null && activeGroupCounts != null && pool.size() > 1) {
                int minGroupCount = Integer.MAX_VALUE;
                for (int i = 0; i < pool.size(); i++) {
                    final int idx = pool.get(i);
                    final int g = idx < shapeGroups.length ? shapeGroups[idx] : 0;
                    final int c = (g >= 0 && g < activeGroupCounts.length) ? activeGroupCounts[g] : 0;
                    if (c < minGroupCount) {
                        minGroupCount = c;
                    }
                }
                final ArrayList<Integer> diverse = new ArrayList<>(pool.size());
                for (int i = 0; i < pool.size(); i++) {
                    final int idx = pool.get(i);
                    final int g = idx < shapeGroups.length ? shapeGroups[idx] : 0;
                    final int c = (g >= 0 && g < activeGroupCounts.length) ? activeGroupCounts[g] : 0;
                    if (c <= minGroupCount) {
                        diverse.add(idx);
                    }
                }
                if (!diverse.isEmpty()) {
                    chosen = diverse.get(random.nextInt(diverse.size()));
                }
            }
            active.add(chosen);
            return chosen;
        }

        public void release(int index) {
            active.remove(index);
            if (recentWindow <= 0 || index < 0 || index >= totalCount) {
                return;
            }
            recent.remove(index);
            recent.addLast(index);
            while (recent.size() > recentWindow) {
                recent.removeFirst();
            }
        }

        public void clear() {
            active.clear();
            recent.clear();
        }
    }

    private static final int STATE_COOLDOWN = 0;
    private static final int STATE_FADE_IN = 1;
    private static final int STATE_ALIVE = 2;
    private static final int STATE_FADE_OUT = 3;

    private static final class FloatingSlot {
        int state = STATE_COOLDOWN;
        int variantIndex = -1;
        DecorativeGiftDef def;

        // Anchor relative to avatar centre at rest (px)
        float anchorX;
        float anchorY;
        float baseSizePx;

        // Independent organic Lissajous drift parameters
        float ampX;
        float ampY;
        float freqX;
        float freqY;
        float phaseX;
        float phaseY;
        float tiltAmpDeg;
        float tiltFreq;
        float tiltPhase;
        float breathePhase;
        float depthPhase;

        // Lifecycle timers (seconds)
        float stateAge;
        float stateDuration;
        float lifeAge;

        // Current projected values (px)
        float drawX;
        float drawY;
        float drawScale;
        float drawAlpha;
        float drawRotation;
        float drawGlow;
        float depthZ; // < 0 slightly behind, >= 0 in front
        boolean visible;

        // Gentle spring reaction on tap (purely playful, never opens NFT sheet)
        float nudgeX;
        float nudgeY;
        float nudgeVelX;
        float nudgeVelY;
        float tapFlash;
    }

    public static final class DecorativeGiftsController {
        private final View hostView;
        private final List<DecorativeGiftDef> catalog;
        private final int[] shapeGroups;
        private final LruCache<String, Bitmap> bitmapCache = new LruCache<>(24);
        private final ArrayList<FloatingSlot> slots = new ArrayList<>(MAX_ACTIVE_DEFAULT);
        private final Random rng;
        private final VariantPicker picker;

        private boolean enabled;
        private boolean paused;
        private boolean reduceMotion;
        private boolean staticInitialized;
        private int activeCap = MAX_ACTIVE_DEFAULT;
        private float globalFade; // 0 .. 1 smooth master envelope when toggling on/off
        private long lastStepMs;
        private float elapsedSec;

        private float clubFactor;
        private float clubBass;
        private float clubBeat;

        private final float[] clubPosBuf = new float[48];
        private final float[] clubTintBuf = new float[48];

        // Reusable zero-allocation drawing primitives
        private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF dstRect = new RectF();
        private final Matrix shaderMatrix = new Matrix();
        private final RadialGradient unitWhiteGlow;
        private final RadialGradient unitSoftShade;
        private final Path clipCircle = new Path();
        private final int[] groupCounts = new int[5];

        public DecorativeGiftsController(View hostView, long profileSeed) {
            this.hostView = hostView;
            this.catalog = getCatalog();
            this.shapeGroups = new int[this.catalog.size()];
            for (int i = 0; i < this.catalog.size(); i++) {
                this.shapeGroups[i] = this.catalog.get(i).shapeGroup;
            }
            final long mixedSeed = profileSeed ^ (System.nanoTime() & 0xFFFFL) ^ 0x51F15E3DL;
            this.rng = new Random(mixedSeed);
            this.picker = new VariantPicker(this.catalog.size(), this.shapeGroups, MAX_ACTIVE_DEFAULT, mixedSeed ^ 0x9E3779B9L);

            this.unitWhiteGlow = new RadialGradient(0f, 0f, 1f,
                new int[]{0xFFFFFFFF, 0x66FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
            this.unitSoftShade = new RadialGradient(0f, 0.25f, 1f,
                new int[]{0x00000000, 0x22000000, 0x44000000},
                new float[]{0f, 0.72f, 1f}, Shader.TileMode.CLAMP);
            this.strokePaint.setStyle(Paint.Style.STROKE);

            for (int i = 0; i < MAX_ACTIVE_DEFAULT; i++) {
                final FloatingSlot s = new FloatingSlot();
                s.state = STATE_COOLDOWN;
                s.stateAge = 0f;
                // Stagger initial appearances so gifts drift in naturally one by one.
                s.stateDuration = 0.14f + i * 0.30f + rng.nextFloat() * 0.18f;
                slots.add(s);
            }
        }

        public void setEnabled(boolean enabled) {
            if (this.enabled == enabled) {
                return;
            }
            this.enabled = enabled;
            if (!enabled) {
                // Keep globalFade smoothly collapsing; clear active picker if already hidden.
                if (this.globalFade <= 0.01f) {
                    resetSlots();
                }
            } else {
                this.lastStepMs = 0L;
                this.staticInitialized = false;
                if (hostView.isAttachedToWindow()) {
                    hostView.invalidate();
                }
            }
        }

        /** Immediately hides decorative gifts (for example when real pinned NFTs arrive). */
        public void hideImmediately() {
            this.enabled = false;
            this.globalFade = 0f;
            resetSlots();
        }

        public boolean isActive() {
            return enabled || globalFade > 0.005f;
        }

        public void setPaused(boolean paused) {
            this.paused = paused;
            if (!paused) {
                this.lastStepMs = 0L;
                if (isActive() && hostView.isAttachedToWindow()) {
                    hostView.invalidate();
                }
            }
        }

        public void setClubPulse(float club, float bass, float beat) {
            this.clubFactor = IosgramProfileV2Effects.UtilitiesClamp01(club);
            this.clubBass = IosgramProfileV2Effects.UtilitiesClamp01(bass);
            this.clubBeat = IosgramProfileV2Effects.UtilitiesClamp01(beat);
        }

        public void onAttached() {
            this.lastStepMs = 0L;
            if (isActive()) {
                hostView.invalidate();
            }
        }

        public void onDetached() {
            this.lastStepMs = 0L;
        }

        public void release() {
            resetSlots();
            bitmapCache.evictAll();
        }

        private void resetSlots() {
            picker.clear();
            for (int i = 0; i < slots.size(); i++) {
                final FloatingSlot s = slots.get(i);
                s.state = STATE_COOLDOWN;
                s.variantIndex = -1;
                s.def = null;
                s.visible = false;
                s.drawAlpha = 0f;
                s.stateAge = 0f;
                s.stateDuration = 0.14f + i * 0.28f + rng.nextFloat() * 0.16f;
                s.nudgeX = s.nudgeY = s.nudgeVelX = s.nudgeVelY = 0f;
                s.tapFlash = 0f;
            }
            staticInitialized = false;
        }

        public void stepAndProject(float cx, float cy, float avatarRadius, float minY, float collapse, float expand) {
            final int width = hostView.getWidth();
            final int height = hostView.getHeight();
            if (width <= 0 || height <= 0 || !isActive()) {
                return;
            }

            final long now = SystemClock.uptimeMillis();
            final float dt;
            if (paused || lastStepMs == 0L) {
                dt = 0f;
            } else {
                dt = Math.min(0.06f, Math.max(0f, (now - lastStepMs) / 1000f));
            }
            if (!paused) {
                lastStepMs = now;
                elapsedSec += dt;
            }

            final float widthDp = width / Math.max(0.5f, AndroidUtilities.density);
            activeCap = widthDp < NARROW_SCREEN_DP ? MAX_ACTIVE_NARROW : MAX_ACTIVE_DEFAULT;
            reduceMotion = SharedConfig.getDevicePerformanceClass() == SharedConfig.PERFORMANCE_CLASS_LOW
                || !LiteMode.isEnabled(LiteMode.FLAG_ANIMATED_EMOJI_CHAT);

            // Smooth master envelope
            final float fadeTarget = enabled ? 1f : 0f;
            if (dt > 0f) {
                final float rate = enabled ? (dt / 0.45f) : (dt / 0.25f);
                if (globalFade < fadeTarget) {
                    globalFade = Math.min(1f, globalFade + rate);
                } else if (globalFade > fadeTarget) {
                    globalFade = Math.max(0f, globalFade - rate);
                }
            }
            if (globalFade <= 0.004f && !enabled) {
                resetSlots();
                return;
            }

            // Gates aligned with ProfileGiftOrbits.swift: scatter on expand, suck away on collapse.
            final float collapseK = IosgramProfileV2Effects.UtilitiesClamp01(collapse / 0.70f);
            final float suck = collapseK * collapseK * (3f - 2f * collapseK);
            final float expandK = IosgramProfileV2Effects.UtilitiesClamp01((expand - 0.02f) / 0.42f);
            final float scatter = expandK * expandK * (3f - 2f * expandK);
            final float gateVis = globalFade * (1f - suck) * (1f - scatter);

            if (gateVis <= 0.005f) {
                for (int i = 0; i < slots.size(); i++) {
                    slots.get(i).visible = false;
                }
                return;
            }

            // Reduced-motion mode: place up to 4 varied decorative gifts gently without continuous ticks.
            if (reduceMotion) {
                final int staticCap = Math.min(4, activeCap);
                if (!staticInitialized) {
                    staticInitialized = true;
                    for (int i = 0; i < staticCap; i++) {
                        final FloatingSlot s = slots.get(i);
                        if (s.variantIndex < 0) {
                            spawnSlot(s, i, cx, cy, avatarRadius, width, height);
                        }
                        s.state = STATE_ALIVE;
                        s.stateAge = 0f;
                    }
                }
            }

            final float topSafe = Math.max(AndroidUtilities.dpf2(8f), AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(8f));
            final float edgePad = AndroidUtilities.dpf2(10f);
            final float liveGlow = Math.min(1f, 0.22f * clubFactor * clubBass + 0.50f * clubFactor * clubBeat);
            final float scatterReach = AndroidUtilities.dpf2(180f);

            for (int i = 0; i < slots.size(); i++) {
                final FloatingSlot s = slots.get(i);
                if (i >= activeCap || (reduceMotion && i >= 4)) {
                    if (s.variantIndex >= 0) {
                        picker.release(s.variantIndex);
                        s.variantIndex = -1;
                        s.def = null;
                    }
                    s.visible = false;
                    continue;
                }

                if (!reduceMotion && !paused && dt > 0f) {
                    s.stateAge += dt;
                    if (s.state != STATE_COOLDOWN) {
                        s.lifeAge += dt;
                    }
                    switch (s.state) {
                        case STATE_COOLDOWN:
                            if (enabled && s.stateAge >= s.stateDuration) {
                                if (spawnSlot(s, i, cx, cy, avatarRadius, width, height)) {
                                    s.state = STATE_FADE_IN;
                                    s.stateAge = 0f;
                                    s.stateDuration = 0.65f + rng.nextFloat() * 0.28f;
                                    s.lifeAge = 0f;
                                } else {
                                    s.stateAge = 0f;
                                    s.stateDuration = 0.5f;
                                }
                            }
                            break;
                        case STATE_FADE_IN:
                            if (s.stateAge >= s.stateDuration) {
                                s.state = STATE_ALIVE;
                                s.stateAge = 0f;
                                s.stateDuration = 7.5f + rng.nextFloat() * 6.0f;
                            }
                            break;
                        case STATE_ALIVE:
                            if (s.stateAge >= s.stateDuration) {
                                s.state = STATE_FADE_OUT;
                                s.stateAge = 0f;
                                s.stateDuration = 0.78f + rng.nextFloat() * 0.30f;
                            }
                            break;
                        case STATE_FADE_OUT:
                            if (s.stateAge >= s.stateDuration) {
                                if (s.variantIndex >= 0) {
                                    picker.release(s.variantIndex);
                                    s.variantIndex = -1;
                                    s.def = null;
                                }
                                s.state = STATE_COOLDOWN;
                                s.stateAge = 0f;
                                s.stateDuration = 0.55f + rng.nextFloat() * 1.25f;
                            }
                            break;
                    }
                }

                if (s.def == null || s.state == STATE_COOLDOWN) {
                    s.visible = false;
                    continue;
                }

                float lifeAlpha = 1f;
                float lifeScale = 1f;
                if (s.state == STATE_FADE_IN) {
                    final float t = IosgramProfileV2Effects.UtilitiesClamp01(s.stateAge / Math.max(0.01f, s.stateDuration));
                    final float ease = 1f - (float) Math.pow(1f - t, 3.0);
                    lifeAlpha = ease;
                    lifeScale = 0.42f + 0.58f * ease;
                } else if (s.state == STATE_FADE_OUT) {
                    final float t = IosgramProfileV2Effects.UtilitiesClamp01(s.stateAge / Math.max(0.01f, s.stateDuration));
                    final float ease = t * t * (3f - 2f * t);
                    lifeAlpha = 1f - ease;
                    lifeScale = 1f - 0.46f * ease;
                }

                // Organic multi-frequency drift (non-mechanical, distinct per gift)
                final float t = reduceMotion ? 0f : s.lifeAge;
                final float speedBoost = 1f + 0.30f * clubFactor;
                final float driftX = reduceMotion ? 0f
                    : (float) (Math.sin(t * s.freqX * speedBoost + s.phaseX) * s.ampX
                    + Math.cos(t * s.freqX * 0.53f + s.phaseY) * (s.ampX * 0.32f));
                final float driftY = reduceMotion ? 0f
                    : (float) (Math.cos(t * s.freqY * speedBoost + s.phaseY) * s.ampY
                    + Math.sin(t * s.freqY * 0.47f + s.phaseX) * (s.ampY * 0.28f));

                // Gentle spring nudge decay after tap
                if (dt > 0f && (Math.abs(s.nudgeX) > 0.05f || Math.abs(s.nudgeY) > 0.05f
                        || Math.abs(s.nudgeVelX) > 0.05f || Math.abs(s.nudgeVelY) > 0.05f)) {
                    final float k = 120f;
                    final float damp = 14f;
                    s.nudgeVelX += (-k * s.nudgeX - damp * s.nudgeVelX) * dt;
                    s.nudgeVelY += (-k * s.nudgeY - damp * s.nudgeVelY) * dt;
                    s.nudgeX += s.nudgeVelX * dt;
                    s.nudgeY += s.nudgeVelY * dt;
                }
                if (dt > 0f && s.tapFlash > 0f) {
                    s.tapFlash = Math.max(0f, s.tapFlash - dt / 0.35f);
                }

                // Spiral pull toward avatar on collapse + outward drift on photo expand
                float ox = s.anchorX + driftX + s.nudgeX;
                float oy = s.anchorY + driftY + s.nudgeY;
                if (suck > 0.001f) {
                    final float angle = IosgramProfileV2Effects.GiftOrbitsController.GiftDropPlacement.suckTurn(suck, ox) * 0.55f;
                    final float cs = (float) Math.cos(angle);
                    final float sn = (float) Math.sin(angle);
                    final float rx = ox * cs - oy * sn;
                    final float ry = ox * sn + oy * cs;
                    final float pull = 1f - 0.72f * suck;
                    ox = rx * pull;
                    oy = ry * pull;
                }
                if (scatter > 0.001f) {
                    final float dist = Math.max(1f, (float) Math.hypot(ox, oy));
                    ox += (ox / dist) * scatter * scatterReach;
                    oy += (oy / dist) * scatter * scatterReach;
                }

                // Beat pulse outward
                if (clubFactor > 0.01f && !reduceMotion) {
                    final float pulse = 1f + 0.045f * clubFactor * clubBeat;
                    ox *= pulse;
                    oy *= pulse;
                }

                final float breathe = reduceMotion ? 1f : (1f + 0.045f * (float) Math.sin(t * 1.15f + s.breathePhase));
                final float beatScale = 1f + 0.07f * liveGlow + 0.14f * s.tapFlash;
                final float shrink = 1f - 0.52f * suck;
                final float half = s.baseSizePx * 0.5f * lifeScale;

                s.drawX = Math.max(edgePad + half, Math.min(width - edgePad - half, cx + ox));
                s.drawY = Math.max(topSafe + half, Math.min(height - edgePad - half, cy + oy));
                s.drawScale = lifeScale * breathe * beatScale * shrink;
                s.depthZ = reduceMotion ? 0.3f : (float) Math.sin(t * 0.38f + s.depthPhase);
                final float depthAlpha = s.depthZ < -0.25f ? 0.84f : 0.96f;
                s.drawAlpha = gateVis * lifeAlpha * depthAlpha;
                s.drawRotation = reduceMotion ? ((i % 2 == 0 ? 1f : -1f) * 5f)
                    : (float) Math.sin(t * s.tiltFreq + s.tiltPhase) * (s.tiltAmpDeg + 2.5f * clubFactor);
                s.drawGlow = Math.min(1f, liveGlow + 0.45f * s.tapFlash);
                s.visible = s.drawAlpha > 0.015f;
            }

            // Soft pairwise separation & avatar clearance so drifting bubbles never overlap each other or the avatar.
            resolveSoftSeparation(cx, cy, avatarRadius, width);

            // Schedule next frame at ~30 fps when visibly animated and resumed (0 ticks in background or reduceMotion).
            if (!paused && !reduceMotion && hostView.isAttachedToWindow()
                    && hostView.getVisibility() == View.VISIBLE
                    && hostView.getWindowVisibility() == View.VISIBLE
                    && ApplicationLoader.isScreenOn
                    && !ApplicationLoader.mainInterfacePaused) {
                hostView.postInvalidateDelayed(33L);
            }
        }

        private void resolveSoftSeparation(float cx, float cy, float avatarRadius, int width) {
            final float cushion = AndroidUtilities.dpf2(10f);
            final float avatarPad = AndroidUtilities.dpf2(8f);
            final float edge = AndroidUtilities.dpf2(10f);
            for (int i = 0; i < slots.size(); i++) {
                final FloatingSlot a = slots.get(i);
                if (!a.visible) continue;
                final float ra = a.baseSizePx * a.drawScale * 0.5f;
                for (int j = i + 1; j < slots.size(); j++) {
                    final FloatingSlot b = slots.get(j);
                    if (!b.visible) continue;
                    final float rb = b.baseSizePx * b.drawScale * 0.5f;
                    final float dx = b.drawX - a.drawX;
                    final float dy = b.drawY - a.drawY;
                    final float dist = (float) Math.hypot(dx, dy);
                    final float minDist = ra + rb + cushion;
                    if (dist < minDist && dist > 0.01f) {
                        final float push = (minDist - dist) * 0.5f;
                        final float nx = dx / dist;
                        final float ny = dy / dist;
                        a.drawX -= nx * push;
                        a.drawY -= ny * push;
                        b.drawX += nx * push;
                        b.drawY += ny * push;
                    }
                }
                final float adx = a.drawX - cx;
                final float ady = a.drawY - cy;
                final float adist = (float) Math.hypot(adx, ady);
                final float minAv = avatarRadius + ra + avatarPad;
                if (adist < minAv && adist > 0.01f) {
                    final float push = minAv - adist;
                    a.drawX += (adx / adist) * push;
                    a.drawY += (ady / adist) * push;
                }
                a.drawX = Math.max(edge + ra, Math.min(width - edge - ra, a.drawX));
            }
        }

        private boolean spawnSlot(FloatingSlot slot, int slotIdx, float cx, float cy, float avatarRadius, int width, int height) {
            // Count active shape groups for visual diversity.
            for (int g = 0; g < groupCounts.length; g++) {
                groupCounts[g] = 0;
            }
            int leftCount = 0;
            int rightCount = 0;
            for (int i = 0; i < slots.size(); i++) {
                final FloatingSlot o = slots.get(i);
                if (o == slot || o.def == null || o.state == STATE_COOLDOWN) continue;
                final int g = o.def.shapeGroup;
                if (g >= 0 && g < groupCounts.length) {
                    groupCounts[g]++;
                }
                if (o.anchorX < 0f) leftCount++; else rightCount++;
            }

            final int variantIdx = picker.pickNext(groupCounts);
            final DecorativeGiftDef def = catalog.get(variantIdx);
            final float sizeDp = (30f + rng.nextFloat() * 8f) * def.sizeWeight;
            final float sizePx = AndroidUtilities.dpf2(sizeDp);
            final float half = sizePx * 0.5f;

            final float edgePad = AndroidUtilities.dpf2(16f);
            final float topSafe = Math.max(AndroidUtilities.dpf2(12f), AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(10f));
            final float navCornerBottom = AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(70f);
            final float navCornerLeft = AndroidUtilities.dpf2(80f);
            final float navCornerRight = width - AndroidUtilities.dpf2(118f); // leave room for Edit/More/Story pills
            final float titleHalfW = Math.min(width * 0.40f, AndroidUtilities.dpf2(132f));
            final float titleTop = cy + avatarRadius - AndroidUtilities.dpf2(2f);
            final float maxY = Math.min(height - AndroidUtilities.dpf2(140f), cy + avatarRadius + AndroidUtilities.dpf2(78f));

            final float minR = avatarRadius + half + AndroidUtilities.dpf2(20f);
            final float maxR = Math.max(minR + AndroidUtilities.dpf2(18f), Math.min(width * 0.46f - half, AndroidUtilities.dpf2(168f)));
            final float minPeerGap = AndroidUtilities.dpf2(24f);

            float bestX = 0f;
            float bestY = 0f;
            boolean found = false;

            for (int attempt = 0; attempt < 90; attempt++) {
                // Mildly balance left/right sides while keeping asymmetry organic (not mirrored).
                final boolean preferLeft;
                if (Math.abs(leftCount - rightCount) >= 2) {
                    preferLeft = leftCount < rightCount;
                } else {
                    preferLeft = (attempt < 50) ? (leftCount <= rightCount && rng.nextFloat() < 0.72f) : rng.nextBoolean();
                }
                // Flank arcs around avatar: upper-left/lower-left or upper-right/lower-right
                final float angle;
                if (preferLeft) {
                    // 128 deg .. 248 deg (left side, slightly above/below avatar centre)
                    angle = (float) Math.toRadians(126f + rng.nextFloat() * 124f);
                } else {
                    // -68 deg .. +54 deg (right side)
                    angle = (float) Math.toRadians(-68f + rng.nextFloat() * 122f);
                }
                final float r = minR + rng.nextFloat() * (maxR - minR);
                final float ax = (float) Math.cos(angle) * r;
                // Slightly squash vertical spread to sit gracefully in the Profile V2 header
                final float ay = (float) Math.sin(angle) * r * 0.72f - AndroidUtilities.dpf2(4f);
                final float px = cx + ax;
                final float py = cy + ay;

                if (px - half < edgePad || px + half > width - edgePad) continue;
                if (py - half < topSafe || py + half > maxY) continue;
                if (py - half < navCornerBottom && (px - half < navCornerLeft || px + half > navCornerRight)) continue;
                if (py + half > titleTop && Math.abs(px - cx) < titleHalfW + half) continue;
                if (Math.hypot(ax, ay) < avatarRadius + half + AndroidUtilities.dpf2(16f)) continue;

                boolean overlaps = false;
                for (int j = 0; j < slots.size(); j++) {
                    final FloatingSlot o = slots.get(j);
                    if (o == slot || o.def == null || o.state == STATE_COOLDOWN) continue;
                    final float otherHalf = o.baseSizePx * 0.5f;
                    final float dist = (float) Math.hypot(o.anchorX - ax, o.anchorY - ay);
                    if (dist < half + otherHalf + minPeerGap) {
                        overlaps = true;
                        break;
                    }
                }
                if (!overlaps) {
                    bestX = ax;
                    bestY = ay;
                    found = true;
                    break;
                }
            }

            if (!found) {
                // Cancel back without polluting the recent-shown queue when placement failed.
                picker.cancel(variantIdx);
                return false;
            }

            slot.variantIndex = variantIdx;
            slot.def = def;
            slot.anchorX = bestX;
            slot.anchorY = bestY;
            slot.baseSizePx = sizePx;
            slot.ampX = AndroidUtilities.dpf2(6.5f + rng.nextFloat() * 7.5f);
            slot.ampY = AndroidUtilities.dpf2(5.5f + rng.nextFloat() * 7.0f);
            slot.freqX = 0.42f + rng.nextFloat() * 0.42f;
            slot.freqY = 0.36f + rng.nextFloat() * 0.40f;
            slot.phaseX = rng.nextFloat() * (float) (Math.PI * 2.0);
            slot.phaseY = rng.nextFloat() * (float) (Math.PI * 2.0);
            slot.tiltAmpDeg = 5.5f + rng.nextFloat() * 8.0f;
            slot.tiltFreq = 0.70f + rng.nextFloat() * 0.75f;
            slot.tiltPhase = rng.nextFloat() * (float) (Math.PI * 2.0);
            slot.breathePhase = rng.nextFloat() * (float) (Math.PI * 2.0);
            slot.depthPhase = rng.nextFloat() * (float) (Math.PI * 2.0);
            slot.nudgeX = slot.nudgeY = slot.nudgeVelX = slot.nudgeVelY = 0f;
            slot.tapFlash = 0f;
            return true;
        }

        /** Feeds decorative drop positions into the Profile V2 club-light shader during music playback. */
        public void fillClubDrops(IosgramProfileV2Effects.HeaderBackdropView backdrop) {
            if (backdrop == null) return;
            int out = 0;
            for (int i = 0; i < slots.size() && out < 12; i++) {
                final FloatingSlot s = slots.get(i);
                if (!s.visible || s.def == null || s.drawAlpha <= 0.05f) continue;
                final float r = s.baseSizePx * s.drawScale * 0.5f;
                clubPosBuf[out * 4] = s.drawX;
                clubPosBuf[out * 4 + 1] = s.drawY;
                clubPosBuf[out * 4 + 2] = r;
                clubPosBuf[out * 4 + 3] = Math.min(1f, s.drawAlpha * (0.28f + 0.72f * s.drawGlow));
                clubTintBuf[out * 4] = Color.red(s.def.tintColor) / 255f;
                clubTintBuf[out * 4 + 1] = Color.green(s.def.tintColor) / 255f;
                clubTintBuf[out * 4 + 2] = Color.blue(s.def.tintColor) / 255f;
                clubTintBuf[out * 4 + 3] = 0f;
                out++;
            }
            backdrop.setClubGiftDrops(out, clubPosBuf, clubTintBuf);
        }

        /** Draws delicate coloured rim reflections cast onto the avatar circle by nearby decorative gifts. */
        public void drawAvatarRimLight(Canvas canvas, float cx, float cy, float avatarRadius, float alpha) {
            if (alpha <= 0.02f || avatarRadius <= 1f) return;
            for (int i = 0; i < slots.size(); i++) {
                final FloatingSlot s = slots.get(i);
                if (!s.visible || s.def == null || s.drawAlpha <= 0.08f) continue;
                IosgramProfileV2Effects.drawSingleAvatarRimArc(
                    canvas, cx, cy, avatarRadius,
                    s.drawX, s.drawY, s.baseSizePx * s.drawScale * 0.5f,
                    s.def.tintColor, s.drawAlpha * alpha * (0.55f + 0.45f * s.drawGlow)
                );
            }
        }

        public void drawHemisphere(Canvas canvas, boolean front, boolean isDark, boolean overColor) {
            if (!isActive()) return;
            for (int i = 0; i < slots.size(); i++) {
                final FloatingSlot s = slots.get(i);
                if (!s.visible || s.def == null || s.drawAlpha <= 0.02f) continue;
                final boolean isNear = s.depthZ >= -0.25f;
                if (isNear != front) continue;

                final float size = s.baseSizePx * s.drawScale;
                final float r = size * 0.5f;
                final float cx = s.drawX;
                final float cy = s.drawY;
                final float a = s.drawAlpha;

                // Soft tinted glass bubble behind the gift glyph (zero-alloc via unit shader + matrix)
                final boolean usedAgsl = Build.VERSION.SDK_INT >= 33 && !reduceMotion
                    && IosgramProfileV2Effects.drawGiftDropShader(
                        canvas, cx, cy, r, elapsedSec + i * 1.1f, 0.35f,
                        isNear ? 0f : 0.14f, s.tapFlash * 0.35f, s.drawGlow, a * 0.90f,
                        false, s.def.tintColor
                    );
                if (!usedAgsl) {
                    drawBubbleBackFallback(canvas, cx, cy, r, s.def.tintColor, a, s.drawGlow, isDark, overColor);
                }

                // Cached HD procedural gift illustration
                final Bitmap bmp = getOrRenderBitmap(s.def);
                if (bmp != null && !bmp.isRecycled()) {
                    final float iconHalf = r * 0.72f;
                    dstRect.set(cx - iconHalf, cy - iconHalf, cx + iconHalf, cy + iconHalf);
                    bitmapPaint.setAlpha(Math.round(255f * a));
                    canvas.save();
                    if (Math.abs(s.drawRotation) > 0.1f) {
                        canvas.rotate(s.drawRotation, cx, cy);
                    }
                    canvas.drawBitmap(bmp, null, dstRect, bitmapPaint);
                    canvas.restore();
                }

                // Front specular / Fresnel glass dome
                if (usedAgsl) {
                    IosgramProfileV2Effects.drawGiftDropShader(
                        canvas, cx, cy, r, elapsedSec + i * 1.1f, 0.35f,
                        isNear ? 0f : 0.14f, s.tapFlash * 0.35f, s.drawGlow, a * 0.85f,
                        true, s.def.tintColor
                    );
                } else {
                    drawBubbleFrontFallback(canvas, cx, cy, r, a, s.tapFlash, isDark, overColor);
                }
            }
        }

        private void drawBubbleBackFallback(Canvas canvas, float cx, float cy, float r, int tint, float alpha, float glow, boolean isDark, boolean overColor) {
            if (glow > 0.02f) {
                final float haloR = r * (1.55f + 0.35f * glow);
                shaderPaint.setShader(null);
                shaderPaint.setColor(ColorUtils.setAlphaComponent(tint, Math.round(22f * glow * alpha)));
                canvas.drawCircle(cx, cy, haloR, shaderPaint);
                shaderPaint.setColor(ColorUtils.setAlphaComponent(tint, Math.round(34f * glow * alpha)));
                canvas.drawCircle(cx, cy, haloR * 0.72f, shaderPaint);
                shaderPaint.setColor(ColorUtils.setAlphaComponent(tint, Math.round(44f * glow * alpha)));
                canvas.drawCircle(cx, cy, haloR * 0.48f, shaderPaint);
            }
            // Subtle translucent drop body adapted to backdrop polarity
            final int fillAlpha = overColor ? 58 : (isDark ? 64 : 44);
            final int bodyTint = overColor ? ColorUtils.blendARGB(tint, Color.WHITE, 0.25f) : tint;
            shaderPaint.setShader(null);
            shaderPaint.setColor(ColorUtils.setAlphaComponent(bodyTint, Math.round(fillAlpha * alpha)));
            canvas.drawCircle(cx, cy, r, shaderPaint);

            // Inner soft shading at the bottom
            shaderMatrix.reset();
            shaderMatrix.setScale(r, r);
            shaderMatrix.postTranslate(cx, cy);
            unitSoftShade.setLocalMatrix(shaderMatrix);
            shaderPaint.setShader(unitSoftShade);
            shaderPaint.setAlpha(Math.round(255f * alpha));
            canvas.drawCircle(cx, cy, r, shaderPaint);
            shaderPaint.setShader(null);
        }

        private void drawBubbleFrontFallback(Canvas canvas, float cx, float cy, float r, float alpha, float flash, boolean isDark, boolean overColor) {
            // Crisp thin Fresnel rim
            final float rimA = (overColor || isDark ? 120f : 145f) + 75f * flash;
            strokePaint.setStrokeWidth(Math.max(1f, r * 0.075f));
            strokePaint.setColor(ColorUtils.setAlphaComponent(Color.WHITE, Math.min(255, Math.round(rimA * alpha))));
            canvas.drawCircle(cx, cy, r - strokePaint.getStrokeWidth() * 0.5f, strokePaint);

            // Oval specular at (-0.42, -0.55) matching ProfileGiftDrop.metal
            canvas.save();
            clipCircle.rewind();
            clipCircle.addCircle(cx, cy, r, Path.Direction.CW);
            canvas.clipPath(clipCircle);

            final float sx = cx - r * 0.42f;
            final float sy = cy - r * 0.55f;
            shaderMatrix.reset();
            shaderMatrix.setScale(r * 0.34f, r * 0.20f);
            shaderMatrix.postRotate(-34f);
            shaderMatrix.postTranslate(sx, sy);
            unitWhiteGlow.setLocalMatrix(shaderMatrix);
            shaderPaint.setShader(unitWhiteGlow);
            shaderPaint.setAlpha(Math.min(255, Math.round((135f + 85f * flash) * alpha)));
            canvas.drawCircle(sx, sy, r * 0.38f, shaderPaint);

            // Bottom-right bounce highlight at (0.42, 0.52)
            final float bx = cx + r * 0.42f;
            final float by = cy + r * 0.52f;
            shaderMatrix.reset();
            shaderMatrix.setScale(r * 0.22f, r * 0.14f);
            shaderMatrix.postTranslate(bx, by);
            unitWhiteGlow.setLocalMatrix(shaderMatrix);
            shaderPaint.setAlpha(Math.round(55f * alpha));
            canvas.drawCircle(bx, by, r * 0.24f, shaderPaint);

            shaderPaint.setShader(null);
            canvas.restore();
        }

        /**
         * Playful spring tap feedback only. Never opens an ownership sheet or presents fake NFT info.
         */
        public boolean onTouchEvent(MotionEvent event, float collapse, float expand) {
            if (!isActive() || paused || collapse > 0.5f || expand > 0.3f) {
                return false;
            }
            if (event.getActionMasked() != MotionEvent.ACTION_DOWN) {
                return false;
            }
            final float x = event.getX();
            final float y = event.getY();
            final float extraHit = AndroidUtilities.dpf2(8f);
            for (int i = slots.size() - 1; i >= 0; i--) {
                final FloatingSlot s = slots.get(i);
                if (!s.visible || s.drawAlpha < 0.25f) continue;
                final float hitR = s.baseSizePx * s.drawScale * 0.5f + extraHit;
                final float dx = x - s.drawX;
                final float dy = y - s.drawY;
                if (dx * dx + dy * dy <= hitR * hitR) {
                    // Gently bounce away from the touch point with a glint.
                    final float dist = Math.max(1f, (float) Math.hypot(dx, dy));
                    final float impulse = AndroidUtilities.dpf2(78f);
                    s.nudgeVelX -= (dx / dist) * impulse * 0.65f + (rng.nextFloat() - 0.5f) * impulse * 0.35f;
                    s.nudgeVelY -= (dy / dist) * impulse * 0.65f + impulse * 0.30f;
                    s.tapFlash = 1f;
                    try {
                        hostView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    } catch (Throwable ignored) {
                    }
                    hostView.invalidate();
                    return true;
                }
            }
            return false;
        }

        public boolean hasHitAt(float x, float y, float collapse, float expand) {
            if (!isActive() || paused || collapse > 0.5f || expand > 0.3f) {
                return false;
            }
            final float extraHit = AndroidUtilities.dpf2(6f);
            for (int i = 0; i < slots.size(); i++) {
                final FloatingSlot s = slots.get(i);
                if (!s.visible || s.drawAlpha < 0.25f) continue;
                final float hitR = s.baseSizePx * s.drawScale * 0.5f + extraHit;
                final float dx = x - s.drawX;
                final float dy = y - s.drawY;
                if (dx * dx + dy * dy <= hitR * hitR) {
                    return true;
                }
            }
            return false;
        }

        private Bitmap getOrRenderBitmap(DecorativeGiftDef def) {
            Bitmap cached = bitmapCache.get(def.id);
            if (cached != null && !cached.isRecycled()) {
                return cached;
            }
            try {
                final Bitmap bmp = Bitmap.createBitmap(BITMAP_SIZE_PX, BITMAP_SIZE_PX, Bitmap.Config.ARGB_8888);
                final Canvas c = new Canvas(bmp);
                def.renderer.draw(c, BITMAP_SIZE_PX);
                bitmapCache.put(def.id, bmp);
                return bmp;
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    // -------------------------------------------------------------------------
    // Procedural HD ordinary (non-NFT) gift renderers — 18 distinct silhouettes
    // -------------------------------------------------------------------------

    private static Paint fillPaint(int color) {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        return p;
    }

    private static Paint strokeP(int color, float width) {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(color);
        p.setStrokeWidth(width);
        return p;
    }

    private static void drawBow(Canvas c, float cx, float cy, float rx, float ry, int main, int shade, int highlight) {
        final Paint p = fillPaint(main);
        final Path left = new Path();
        left.moveTo(cx, cy);
        left.cubicTo(cx - rx * 0.45f, cy - ry * 1.45f, cx - rx * 1.35f, cy - ry * 0.65f, cx - rx * 1.10f, cy + ry * 0.15f);
        left.cubicTo(cx - rx * 0.85f, cy + ry * 0.65f, cx - rx * 0.25f, cy + ry * 0.25f, cx, cy + ry * 0.10f);
        left.close();
        c.drawPath(left, p);

        final Path right = new Path();
        right.moveTo(cx, cy);
        right.cubicTo(cx + rx * 0.45f, cy - ry * 1.45f, cx + rx * 1.35f, cy - ry * 0.65f, cx + rx * 1.10f, cy + ry * 0.15f);
        right.cubicTo(cx + rx * 0.85f, cy + ry * 0.65f, cx + rx * 0.25f, cy + ry * 0.25f, cx, cy + ry * 0.10f);
        right.close();
        p.setColor(shade);
        c.drawPath(right, p);

        // Specular loops
        p.setColor(highlight);
        c.drawOval(new RectF(cx - rx * 0.82f, cy - ry * 0.72f, cx - rx * 0.28f, cy - ry * 0.22f), p);
        c.drawOval(new RectF(cx + rx * 0.28f, cy - ry * 0.72f, cx + rx * 0.82f, cy - ry * 0.22f), p);

        // Centre knot
        p.setColor(main);
        c.drawRoundRect(new RectF(cx - rx * 0.22f, cy - ry * 0.28f, cx + rx * 0.22f, cy + ry * 0.28f), ry * 0.18f, ry * 0.18f, p);
    }

    private static void drawSoftGroundShadow(Canvas c, float s) {
        final Paint p = fillPaint(0x28000000);
        c.drawOval(new RectF(s * 0.22f, s * 0.82f, s * 0.78f, s * 0.90f), p);
    }

    // 1. Classic coral square gift box with golden ribbon & bow
    private static void drawCoralRibbonBox(Canvas c, float s) {
        drawSoftGroundShadow(c, s);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, s * 0.40f, s, s * 0.86f, 0xFFFF7A8A, 0xFFE63956, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(s * 0.18f, s * 0.42f, s * 0.82f, s * 0.85f), s * 0.08f, s * 0.08f, p);

        // Lid
        p.setShader(new LinearGradient(0, s * 0.30f, 0, s * 0.48f, 0xFFFF96A3, 0xFFFF596E, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(s * 0.14f, s * 0.31f, s * 0.86f, s * 0.46f), s * 0.07f, s * 0.07f, p);
        p.setShader(null);

        // Under-lid shadow
        p.setColor(0x26000000);
        c.drawRect(s * 0.18f, s * 0.46f, s * 0.82f, s * 0.495f, p);

        // Golden ribbons
        p.setShader(new LinearGradient(s * 0.43f, 0, s * 0.57f, 0, 0xFFFFE57F, 0xFFFFB300, Shader.TileMode.CLAMP));
        c.drawRect(s * 0.43f, s * 0.31f, s * 0.57f, s * 0.85f, p);
        c.drawRect(s * 0.18f, s * 0.59f, s * 0.82f, s * 0.69f, p);
        p.setShader(null);

        drawBow(c, s * 0.50f, s * 0.29f, s * 0.19f, s * 0.11f, 0xFFFFD54F, 0xFFFFB300, 0x66FFFFFF);
    }

    // 2. Tall emerald striped gift box with scarlet ribbon
    private static void drawEmeraldStripeTall(Canvas c, float s) {
        drawSoftGroundShadow(c, s);
        final RectF body = new RectF(s * 0.25f, s * 0.34f, s * 0.75f, s * 0.85f);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, s * 0.34f, s, s * 0.85f, 0xFF4CD98B, 0xFF1F9D5B, Shader.TileMode.CLAMP));
        c.drawRoundRect(body, s * 0.07f, s * 0.07f, p);
        p.setShader(null);

        // Diagonal stripes
        c.save();
        final Path clip = new Path();
        clip.addRoundRect(body, s * 0.07f, s * 0.07f, Path.Direction.CW);
        c.clipPath(clip);
        final Paint sp = strokeP(0x38FFFFFF, s * 0.055f);
        for (float x = -s * 0.2f; x < s * 1.1f; x += s * 0.16f) {
            c.drawLine(x, s * 0.30f, x + s * 0.42f, s * 0.90f, sp);
        }
        c.restore();

        // Lid
        p.setShader(new LinearGradient(0, s * 0.23f, 0, s * 0.39f, 0xFF6BE8A3, 0xFF2CB56B, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(s * 0.21f, s * 0.24f, s * 0.79f, s * 0.38f), s * 0.06f, s * 0.06f, p);
        p.setShader(null);

        // Scarlet vertical ribbon
        p.setColor(0xFFFF4D5A);
        c.drawRect(s * 0.44f, s * 0.24f, s * 0.56f, s * 0.85f, p);
        drawBow(c, s * 0.50f, s * 0.22f, s * 0.17f, s * 0.095f, 0xFFFF6673, 0xFFE63946, 0x55FFFFFF);
    }

    // 3. Round lavender hatbox with cream lid and pearl dots
    private static void drawLavenderHatbox(Canvas c, float s) {
        drawSoftGroundShadow(c, s);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(s * 0.20f, 0, s * 0.80f, 0, 0xFFC59BFF, 0xFF8A5CF6, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(s * 0.20f, s * 0.40f, s * 0.80f, s * 0.80f), s * 0.14f, s * 0.14f, p);
        c.drawOval(new RectF(s * 0.20f, s * 0.70f, s * 0.80f, s * 0.86f), p);

        // Cream ribbon band
        p.setShader(null);
        p.setColor(0xFFFFF3E0);
        c.drawRect(s * 0.20f, s * 0.56f, s * 0.80f, s * 0.65f, p);

        // Lid cylinder
        p.setShader(new LinearGradient(0, s * 0.28f, 0, s * 0.48f, 0xFFFFFFFF, 0xFFF3E5F5, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(s * 0.16f, s * 0.31f, s * 0.84f, s * 0.46f), s * 0.10f, s * 0.10f, p);
        c.drawOval(new RectF(s * 0.16f, s * 0.26f, s * 0.84f, s * 0.40f), fillPaint(0xFFFFF9FF));
        p.setShader(null);

        // Pearls along band
        p.setColor(0xFFFFFFFF);
        for (int i = 0; i < 4; i++) {
            c.drawCircle(s * (0.30f + i * 0.133f), s * 0.605f, s * 0.025f, p);
        }
        drawBow(c, s * 0.50f, s * 0.27f, s * 0.16f, s * 0.09f, 0xFFFF85B3, 0xFFE85D96, 0x66FFFFFF);
    }

    // 4. Mint polka-dot cube with peach ribbon
    private static void drawMintPolkaCube(Canvas c, float s) {
        drawSoftGroundShadow(c, s);
        final RectF body = new RectF(s * 0.20f, s * 0.40f, s * 0.80f, s * 0.85f);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, s * 0.40f, 0, s * 0.85f, 0xFF6FF0E2, 0xFF22B8A6, Shader.TileMode.CLAMP));
        c.drawRoundRect(body, s * 0.10f, s * 0.10f, p);
        p.setShader(null);

        // Polka dots
        p.setColor(0x88FFFFFF);
        final float[][] dots = {{0.30f, 0.52f}, {0.70f, 0.52f}, {0.32f, 0.72f}, {0.68f, 0.72f}, {0.26f, 0.62f}, {0.74f, 0.62f}};
        for (float[] d : dots) {
            c.drawCircle(s * d[0], s * d[1], s * 0.042f, p);
        }
        // Lid
        p.setColor(0xFF47DFCE);
        c.drawRoundRect(new RectF(s * 0.16f, s * 0.30f, s * 0.84f, s * 0.44f), s * 0.08f, s * 0.08f, p);
        // Peach ribbon
        p.setColor(0xFFFF9E7D);
        c.drawRect(s * 0.44f, s * 0.30f, s * 0.56f, s * 0.85f, p);
        drawBow(c, s * 0.50f, s * 0.28f, s * 0.18f, s * 0.10f, 0xFFFFB299, 0xFFFF855E, 0x66FFFFFF);
    }

    // 5. Plush teddy bear holding a tiny red heart
    private static void drawPlushTeddy(Canvas c, float s) {
        drawSoftGroundShadow(c, s);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // Ears
        p.setColor(0xFFC97B3A);
        c.drawCircle(s * 0.30f, s * 0.28f, s * 0.11f, p);
        c.drawCircle(s * 0.70f, s * 0.28f, s * 0.11f, p);
        p.setColor(0xFFF3C69F);
        c.drawCircle(s * 0.30f, s * 0.28f, s * 0.06f, p);
        c.drawCircle(s * 0.70f, s * 0.28f, s * 0.06f, p);

        // Body
        p.setShader(new RadialGradient(s * 0.46f, s * 0.64f, s * 0.26f, 0xFFE6A15C, 0xFFB86B2B, Shader.TileMode.CLAMP));
        c.drawOval(new RectF(s * 0.26f, s * 0.48f, s * 0.74f, s * 0.86f), p);
        // Paws
        c.drawCircle(s * 0.30f, s * 0.80f, s * 0.085f, p);
        c.drawCircle(s * 0.70f, s * 0.80f, s * 0.085f, p);
        // Head
        c.drawCircle(s * 0.50f, s * 0.40f, s * 0.22f, p);
        p.setShader(null);

        // Muzzle & eyes
        p.setColor(0xFFF7D5B5);
        c.drawOval(new RectF(s * 0.39f, s * 0.40f, s * 0.61f, s * 0.54f), p);
        p.setColor(0xFF3E2414);
        c.drawCircle(s * 0.41f, s * 0.37f, s * 0.028f, p);
        c.drawCircle(s * 0.59f, s * 0.37f, s * 0.028f, p);
        c.drawOval(new RectF(s * 0.46f, s * 0.42f, s * 0.54f, s * 0.47f), p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(s * 0.402f, s * 0.362f, s * 0.010f, p);
        c.drawCircle(s * 0.582f, s * 0.362f, s * 0.010f, p);

        // Small red heart on belly
        drawHeartPath(c, s * 0.50f, s * 0.68f, s * 0.13f, fillPaint(0xFFFF3B5C));
        // Arms hugging heart
        p.setColor(0xFFD98B43);
        c.drawOval(new RectF(s * 0.22f, s * 0.56f, s * 0.39f, s * 0.68f), p);
        c.drawOval(new RectF(s * 0.61f, s * 0.56f, s * 0.78f, s * 0.68f), p);
    }

    // 6. Bouquet of roses in kraft paper wrap
    private static void drawRoseBouquet(Canvas c, float s) {
        drawSoftGroundShadow(c, s);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // Leaves
        p.setColor(0xFF2EAD62);
        c.drawOval(new RectF(s * 0.18f, s * 0.28f, s * 0.42f, s * 0.52f), p);
        c.drawOval(new RectF(s * 0.58f, s * 0.28f, s * 0.82f, s * 0.52f), p);
        c.drawOval(new RectF(s * 0.38f, s * 0.14f, s * 0.62f, s * 0.38f), p);

        // Kraft cone wrap
        final Path cone = new Path();
        cone.moveTo(s * 0.24f, s * 0.44f);
        cone.lineTo(s * 0.76f, s * 0.44f);
        cone.lineTo(s * 0.56f, s * 0.86f);
        cone.lineTo(s * 0.44f, s * 0.86f);
        cone.close();
        p.setShader(new LinearGradient(s * 0.24f, s * 0.44f, s * 0.76f, s * 0.86f, 0xFFF2C99D, 0xFFD19A66, Shader.TileMode.CLAMP));
        c.drawPath(cone, p);
        p.setShader(null);

        // Three roses
        drawMiniRose(c, s * 0.36f, s * 0.36f, s * 0.13f, 0xFFFF3B6B, 0xFFFF85A2);
        drawMiniRose(c, s * 0.64f, s * 0.36f, s * 0.13f, 0xFFE62E5C, 0xFFFF7597);
        drawMiniRose(c, s * 0.50f, s * 0.28f, s * 0.15f, 0xFFFF2454, 0xFFFF99B3);

        // Ribbon around wrap waist
        p.setColor(0xFFFFD166);
        c.drawRoundRect(new RectF(s * 0.36f, s * 0.62f, s * 0.64f, s * 0.70f), s * 0.03f, s * 0.03f, p);
    }

    private static void drawMiniRose(Canvas c, float cx, float cy, float r, int outer, int inner) {
        c.drawCircle(cx, cy, r, fillPaint(outer));
        c.drawCircle(cx - r * 0.18f, cy - r * 0.16f, r * 0.58f, fillPaint(inner));
        c.drawCircle(cx + r * 0.12f, cy + r * 0.10f, r * 0.32f, fillPaint(outer));
    }

    // 7. Sakura five-petal blossom
    private static void drawSakuraBlossom(Canvas c, float s) {
        final float cx = s * 0.50f;
        final float cy = s * 0.52f;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < 5; i++) {
            c.save();
            c.rotate(i * 72f - 18f, cx, cy);
            p.setShader(new LinearGradient(cx, cy - s * 0.34f, cx, cy, 0xFFFFD1E3, 0xFFFF7EB3, Shader.TileMode.CLAMP));
            final Path petal = new Path();
            petal.moveTo(cx, cy);
            petal.cubicTo(cx - s * 0.18f, cy - s * 0.12f, cx - s * 0.17f, cy - s * 0.34f, cx - s * 0.04f, cy - s * 0.34f);
            petal.lineTo(cx, cy - s * 0.27f);
            petal.lineTo(cx + s * 0.04f, cy - s * 0.34f);
            petal.cubicTo(cx + s * 0.17f, cy - s * 0.34f, cx + s * 0.18f, cy - s * 0.12f, cx, cy);
            petal.close();
            c.drawPath(petal, p);
            c.restore();
        }
        p.setShader(null);
        c.drawCircle(cx, cy, s * 0.095f, fillPaint(0xFFFFD54F));
        c.drawCircle(cx, cy, s * 0.048f, fillPaint(0xFFFF9800));
    }

    // 8. Birthday cake with frosting drips and lit candle
    private static void drawBirthdayCake(Canvas c, float s) {
        drawSoftGroundShadow(c, s);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // Sponge base
        p.setShader(new LinearGradient(0, s * 0.46f, 0, s * 0.84f, 0xFFFFDF9E, 0xFFF2B35E, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(s * 0.16f, s * 0.46f, s * 0.84f, s * 0.83f), s * 0.09f, s * 0.09f, p);
        p.setShader(null);

        // Jam stripe
        p.setColor(0xFFFF5C8A);
        c.drawRect(s * 0.16f, s * 0.65f, s * 0.84f, s * 0.72f, p);

        // Strawberry frosting top + drips
        p.setColor(0xFFFF8FB1);
        c.drawRoundRect(new RectF(s * 0.14f, s * 0.39f, s * 0.86f, s * 0.54f), s * 0.09f, s * 0.09f, p);
        for (int i = 0; i < 4; i++) {
            final float dx = s * (0.24f + i * 0.17f);
            c.drawCircle(dx, s * (i % 2 == 0 ? 0.56f : 0.54f), s * 0.065f, p);
        }

        // Candle
        p.setColor(0xFF5AC8FA);
        c.drawRoundRect(new RectF(s * 0.45f, s * 0.22f, s * 0.55f, s * 0.42f), s * 0.03f, s * 0.03f, p);
        // Flame
        final Path flame = new Path();
        flame.moveTo(s * 0.50f, s * 0.09f);
        flame.quadTo(s * 0.59f, s * 0.18f, s * 0.50f, s * 0.23f);
        flame.quadTo(s * 0.41f, s * 0.18f, s * 0.50f, s * 0.09f);
        c.drawPath(flame, fillPaint(0xFFFFB300));
        c.drawCircle(s * 0.50f, s * 0.185f, s * 0.032f, fillPaint(0xFFFFF59D));
    }

    // 9. Berry cupcake with swirled frosting and cherry
    private static void drawBerryCupcake(Canvas c, float s) {
        drawSoftGroundShadow(c, s);
        final Path cup = new Path();
        cup.moveTo(s * 0.24f, s * 0.56f);
        cup.lineTo(s * 0.76f, s * 0.56f);
        cup.lineTo(s * 0.67f, s * 0.85f);
        cup.lineTo(s * 0.33f, s * 0.85f);
        cup.close();
        final Paint p = fillPaint(0xFFFFC15E);
        c.drawPath(cup, p);
        final Paint rib = strokeP(0x55C97B2B, s * 0.025f);
        c.drawLine(s * 0.37f, s * 0.58f, s * 0.42f, s * 0.83f, rib);
        c.drawLine(s * 0.50f, s * 0.58f, s * 0.50f, s * 0.83f, rib);
        c.drawLine(s * 0.63f, s * 0.58f, s * 0.58f, s * 0.83f, rib);

        // Swirl cream layers
        c.drawOval(new RectF(s * 0.17f, s * 0.42f, s * 0.83f, s * 0.62f), fillPaint(0xFFFF9EC7));
        c.drawOval(new RectF(s * 0.24f, s * 0.31f, s * 0.76f, s * 0.50f), fillPaint(0xFFFFB8D6));
        c.drawOval(new RectF(s * 0.34f, s * 0.23f, s * 0.66f, s * 0.39f), fillPaint(0xFFFFD6E8));

        // Cherry
        c.drawCircle(s * 0.50f, s * 0.21f, s * 0.085f, fillPaint(0xFFE62249));
        c.drawCircle(s * 0.47f, s * 0.18f, s * 0.026f, fillPaint(0xAAFFFFFF));
    }

    // 10. Swirl lollipop
    private static void drawSwirlLollipop(Canvas c, float s) {
        c.drawRoundRect(new RectF(s * 0.46f, s * 0.55f, s * 0.54f, s * 0.88f), s * 0.03f, s * 0.03f, fillPaint(0xFFF5F5F7));
        final float cx = s * 0.50f;
        final float cy = s * 0.39f;
        final float r = s * 0.25f;
        c.drawCircle(cx, cy, r, fillPaint(0xFFFF4F81));
        c.drawCircle(cx, cy, r * 0.76f, fillPaint(0xFFFFFFFF));
        c.drawCircle(cx, cy, r * 0.52f, fillPaint(0xFFFFC233));
        c.drawCircle(cx, cy, r * 0.28f, fillPaint(0xFF4ADEDE));
        c.drawOval(new RectF(cx - r * 0.58f, cy - r * 0.68f, cx - r * 0.12f, cy - r * 0.36f), fillPaint(0x66FFFFFF));
        drawBow(c, s * 0.50f, s * 0.64f, s * 0.12f, s * 0.065f, 0xFFFF85A2, 0xFFE64973, 0x55FFFFFF);
    }

    // 11. Cozy mug of hot cocoa with latte heart
    private static void drawCozyCocoa(Canvas c, float s) {
        drawSoftGroundShadow(c, s);
        // Handle
        c.drawOval(new RectF(s * 0.64f, s * 0.47f, s * 0.84f, s * 0.71f), strokeP(0xFFD96B4F, s * 0.075f));
        // Cup
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(s * 0.20f, 0, s * 0.72f, 0, 0xFFF08A6C, 0xFFC85A3F, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(s * 0.20f, s * 0.38f, s * 0.72f, s * 0.84f), s * 0.14f, s * 0.14f, p);
        p.setShader(null);
        // Rim & cocoa
        c.drawOval(new RectF(s * 0.20f, s * 0.32f, s * 0.72f, s * 0.47f), fillPaint(0xFFFFF5EB));
        c.drawOval(new RectF(s * 0.25f, s * 0.35f, s * 0.67f, s * 0.44f), fillPaint(0xFF6B3E26));
        // Heart emblem on mug
        drawHeartPath(c, s * 0.46f, s * 0.63f, s * 0.12f, fillPaint(0xFFFFE8D6));
        // Steam wisps
        final Paint steam = strokeP(0x99FFFFFF, s * 0.032f);
        c.drawLine(s * 0.38f, s * 0.26f, s * 0.41f, s * 0.16f, steam);
        c.drawLine(s * 0.52f, s * 0.26f, s * 0.49f, s * 0.14f, steam);
    }

    private static void drawHeartPath(Canvas c, float cx, float cy, float r, Paint paint) {
        final Path path = new Path();
        path.moveTo(cx, cy + r * 0.88f);
        path.cubicTo(cx - r * 1.45f, cy + r * 0.10f, cx - r * 1.15f, cy - r * 1.05f, cx, cy - r * 0.32f);
        path.cubicTo(cx + r * 1.15f, cy - r * 1.05f, cx + r * 1.45f, cy + r * 0.10f, cx, cy + r * 0.88f);
        path.close();
        c.drawPath(path, paint);
    }

    // 12. Faceted ruby heart
    private static void drawRubyHeart(Canvas c, float s) {
        drawSoftGroundShadow(c, s);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(s * 0.42f, s * 0.38f, s * 0.42f, 0xFFFF7A95, 0xFFD4143D, Shader.TileMode.CLAMP));
        drawHeartPath(c, s * 0.50f, s * 0.50f, s * 0.32f, p);
        p.setShader(null);
        c.drawOval(new RectF(s * 0.28f, s * 0.30f, s * 0.42f, s * 0.42f), fillPaint(0x88FFFFFF));
    }

    // 13. Plump golden star
    private static void drawGoldenStar(Canvas c, float s) {
        final float cx = s * 0.50f;
        final float cy = s * 0.52f;
        final float outer = s * 0.36f;
        final float inner = s * 0.17f;
        final Path star = new Path();
        for (int i = 0; i < 10; i++) {
            final double a = Math.toRadians(-90 + i * 36);
            final float r = (i % 2 == 0) ? outer : inner;
            final float x = cx + (float) Math.cos(a) * r;
            final float y = cy + (float) Math.sin(a) * r;
            if (i == 0) star.moveTo(x, y); else star.lineTo(x, y);
        }
        star.close();
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(s * 0.2f, s * 0.16f, s * 0.8f, s * 0.86f, 0xFFFFF07C, 0xFFFF9F0A, Shader.TileMode.CLAMP));
        c.drawPath(star, p);
        p.setShader(null);
        c.drawCircle(s * 0.43f, s * 0.42f, s * 0.065f, fillPaint(0x88FFFFFF));
    }

    // 14. Sapphire faceted diamond
    private static void drawSapphireGem(Canvas c, float s) {
        final Path outer = new Path();
        outer.moveTo(s * 0.28f, s * 0.22f);
        outer.lineTo(s * 0.72f, s * 0.22f);
        outer.lineTo(s * 0.88f, s * 0.44f);
        outer.lineTo(s * 0.50f, s * 0.86f);
        outer.lineTo(s * 0.12f, s * 0.44f);
        outer.close();
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(s * 0.12f, s * 0.22f, s * 0.88f, s * 0.86f, 0xFF9BE7FF, 0xFF1A73E8, Shader.TileMode.CLAMP));
        c.drawPath(outer, p);
        p.setShader(null);

        final Path top = new Path();
        top.moveTo(s * 0.28f, s * 0.22f);
        top.lineTo(s * 0.72f, s * 0.22f);
        top.lineTo(s * 0.62f, s * 0.44f);
        top.lineTo(s * 0.38f, s * 0.44f);
        top.close();
        c.drawPath(top, fillPaint(0x66FFFFFF));

        final Paint f = strokeP(0x88FFFFFF, s * 0.02f);
        c.drawLine(s * 0.12f, s * 0.44f, s * 0.88f, s * 0.44f, f);
        c.drawLine(s * 0.38f, s * 0.44f, s * 0.50f, s * 0.86f, f);
        c.drawLine(s * 0.62f, s * 0.44f, s * 0.50f, s * 0.86f, f);
    }

    // 15. Golden crown with ruby gem
    private static void drawGoldenCrown(Canvas c, float s) {
        drawSoftGroundShadow(c, s);
        final Path crown = new Path();
        crown.moveTo(s * 0.16f, s * 0.74f);
        crown.lineTo(s * 0.14f, s * 0.34f);
        crown.lineTo(s * 0.34f, s * 0.50f);
        crown.lineTo(s * 0.50f, s * 0.22f);
        crown.lineTo(s * 0.66f, s * 0.50f);
        crown.lineTo(s * 0.86f, s * 0.34f);
        crown.lineTo(s * 0.84f, s * 0.74f);
        crown.close();
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, s * 0.22f, 0, s * 0.78f, 0xFFFFE566, 0xFFE69500, Shader.TileMode.CLAMP));
        c.drawPath(crown, p);
        p.setShader(null);
        c.drawRoundRect(new RectF(s * 0.16f, s * 0.68f, s * 0.84f, s * 0.80f), s * 0.05f, s * 0.05f, fillPaint(0xFFCC7A00));
        c.drawCircle(s * 0.50f, s * 0.20f, s * 0.05f, fillPaint(0xFFFFF3B0));
        c.drawCircle(s * 0.50f, s * 0.56f, s * 0.06f, fillPaint(0xFFFF2E5B));
        c.drawCircle(s * 0.31f, s * 0.60f, s * 0.04f, fillPaint(0xFF4DA6FF));
        c.drawCircle(s * 0.69f, s * 0.60f, s * 0.04f, fillPaint(0xFF4DA6FF));
    }

    // 16. Open royal-blue velvet ring box with golden ring
    private static void drawVelvetRingBox(Canvas c, float s) {
        drawSoftGroundShadow(c, s);
        // Open lid
        final Paint p = fillPaint(0xFF3F51B5);
        c.drawRoundRect(new RectF(s * 0.20f, s * 0.18f, s * 0.80f, s * 0.54f), s * 0.12f, s * 0.12f, p);
        c.drawRoundRect(new RectF(s * 0.27f, s * 0.24f, s * 0.73f, s * 0.50f), s * 0.09f, s * 0.09f, fillPaint(0xFF283593));
        // Base box
        p.setColor(0xFF5C6BC0);
        c.drawRoundRect(new RectF(s * 0.18f, s * 0.52f, s * 0.82f, s * 0.84f), s * 0.10f, s * 0.10f, p);
        c.drawRect(s * 0.18f, s * 0.62f, s * 0.82f, s * 0.65f, fillPaint(0xFFFFD54F));
        // Ring band & diamond
        c.drawCircle(s * 0.50f, s * 0.44f, s * 0.10f, strokeP(0xFFFFD54F, s * 0.045f));
        final Path gem = new Path();
        gem.moveTo(s * 0.50f, s * 0.25f);
        gem.lineTo(s * 0.57f, s * 0.33f);
        gem.lineTo(s * 0.50f, s * 0.39f);
        gem.lineTo(s * 0.43f, s * 0.33f);
        gem.close();
        c.drawPath(gem, fillPaint(0xFFB3E5FC));
    }

    // 17. Pair of glossy pastel balloons
    private static void drawPastelBalloons(Canvas c, float s) {
        final Paint str = strokeP(0xAAFFFFFF, s * 0.025f);
        c.drawLine(s * 0.37f, s * 0.58f, s * 0.48f, s * 0.88f, str);
        c.drawLine(s * 0.63f, s * 0.54f, s * 0.52f, s * 0.88f, str);

        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(s * 0.57f, s * 0.30f, s * 0.22f, 0xFFFFE57F, 0xFFFFB300, Shader.TileMode.CLAMP));
        c.drawOval(new RectF(s * 0.44f, s * 0.16f, s * 0.82f, s * 0.56f), p);
        p.setShader(new RadialGradient(s * 0.31f, s * 0.34f, s * 0.22f, 0xFF8BE9FD, 0xFF0099E5, Shader.TileMode.CLAMP));
        c.drawOval(new RectF(s * 0.18f, s * 0.22f, s * 0.56f, s * 0.62f), p);
        p.setShader(null);
        c.drawOval(new RectF(s * 0.25f, s * 0.29f, s * 0.34f, s * 0.40f), fillPaint(0x88FFFFFF));
        c.drawOval(new RectF(s * 0.52f, s * 0.23f, s * 0.61f, s * 0.33f), fillPaint(0x88FFFFFF));
    }

    // 18. Festive party popper with confetti
    private static void drawPartyPopper(Canvas c, float s) {
        final Path cone = new Path();
        cone.moveTo(s * 0.20f, s * 0.82f);
        cone.lineTo(s * 0.36f, s * 0.42f);
        cone.lineTo(s * 0.60f, s * 0.66f);
        cone.close();
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(s * 0.20f, s * 0.82f, s * 0.55f, s * 0.48f, 0xFFFF9800, 0xFFFFE066, Shader.TileMode.CLAMP));
        c.drawPath(cone, p);
        p.setShader(null);

        c.drawLine(s * 0.29f, s * 0.61f, s * 0.41f, s * 0.73f, strokeP(0xFFFF4D6D, s * 0.045f));
        // Confetti burst
        c.drawCircle(s * 0.56f, s * 0.30f, s * 0.045f, fillPaint(0xFFFF4D6D));
        c.drawCircle(s * 0.74f, s * 0.44f, s * 0.042f, fillPaint(0xFF4DA6FF));
        c.drawCircle(s * 0.72f, s * 0.24f, s * 0.036f, fillPaint(0xFF34C77B));
        c.drawCircle(s * 0.46f, s * 0.22f, s * 0.032f, fillPaint(0xFFB185FF));
        c.drawLine(s * 0.54f, s * 0.42f, s * 0.66f, s * 0.34f, strokeP(0xFFFFD54F, s * 0.035f));
        c.drawLine(s * 0.62f, s * 0.52f, s * 0.78f, s * 0.56f, strokeP(0xFFFF6B9D, s * 0.035f));
    }

    private IosgramProfileV2DecorativeGifts() {
    }
}
