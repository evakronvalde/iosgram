package org.telegram.ui.iosgram;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewParent;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.R;
import org.telegram.messenger.SvgHelper;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.RLottieDrawable;
import org.telegram.ui.Stars.StarsController;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.telegram.tlgen.*;

/**
 * Android adapter for {@link IosgramProfileV2Orbit}: ProfileGiftOrbitsView + ProfileGiftDropView.
 * All physics runs in dp (iOS points); only drawing converts to pixels. The drop's Metal body and
 * front are the AGSL port in res/raw/ios_profile_gift_drop.agsl, evaluated at a fixed surface size
 * per ring and scaled on the canvas exactly like the iOS layer transform.
 *
 * NFT gifts keep the exact 13.3 selection; when a peer has no orbiting collectible, up to four
 * distinct ordinary gifts orbit instead (see IosgramProfileV2Orbit.selectIds).
 */
public final class IosgramProfileV2OrbitController {
    public interface OnGiftClickListener {
        void onGiftClick(TLGen_SavedStarGift savedStarGift);
    }

    /** Per-frame header state, in dp. */
    public static final class Environment {
        public double dt;
        public double centerX, centerY;
        public double suckCenterX, suckCenterY;
        public double restAvatarRadius = 60.0;
        public double stretch, expand, suction, scroll;
        public boolean expandIsRising = true;
        public boolean reduceMotion;
        public boolean editing, searching, selecting;
        public double shownFade = 1.0;
        public double minX, minY, maxX = 402.0, maxY = 402.0;
        public boolean clockRunning = true;
    }

    private static final int REGULAR_GLASS_TINT = 0xFF98A2B3;

    private final View hostView;
    private int currentAccount = org.telegram.messenger.UserConfig.selectedAccount;
    private OnGiftClickListener clickListener;
    private IosgramProfileV2Orbit.Orbit orbit;
    private final HashMap<String, Drop> drops = new HashMap<>();
    private final HashMap<String, TLGen_SavedStarGift> giftsById = new HashMap<>();
    private final ArrayList<Drop> ordered = new ArrayList<>(8);
    private final IosgramProfileV2Orbit.PlacementInputs placementInputs = new IosgramProfileV2Orbit.PlacementInputs();
    private final IosgramProfileV2Orbit.Gates gates = new IosgramProfileV2Orbit.Gates();
    private final IosgramProfileV2Orbit.Vec pullScratch = new IosgramProfileV2Orbit.Vec();
    private IosgramProfileV2Orbit.Pulse pulse = IosgramProfileV2Orbit.Pulse.SILENCE;
    private float night;
    private double time;
    private double flowPhase;
    private boolean attached;
    private Environment lastEnvironment;

    private Object bodyShader;
    private Object frontShader;
    private Object lightShader;
    private boolean shadersTried;
    private Bitmap emptyIconBitmap;
    private BitmapShader emptyIconShader;

    private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.PorterDuffXfermode addXfermode = new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.ADD);
    private final android.graphics.Matrix rimMatrix = new android.graphics.Matrix();
    private final RadialGradient unitRimGradient = new RadialGradient(0f, 0f, 1f, 0xFFFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
    private final int[] rimFilterColors = new int[8];
    private final android.graphics.PorterDuffColorFilter[] rimFilters = new android.graphics.PorterDuffColorFilter[8];
    private final Path clipPath = new Path();
    private final float[] starBuffer = new float[128];
    private final float[] lightBuffer = new float[56];
    private final float[] clubPosBuf = new float[32];
    private final float[] clubTintBuf = new float[32];

    // Touch state (dp).
    private boolean touching;
    private boolean touchOnGift;
    private float downX, downY;
    private long downTimeMs;
    private double downOrbitTime;
    private VelocityTracker velocityTracker;
    private boolean wasDragged;

    /** Maps a MotionEvent uptime timestamp onto the orbit simulation clock so s.pop never diverges. */
    private double touchClockSec(long eventTimeMs) {
        return downOrbitTime + Math.max(0.0, (eventTimeMs - downTimeMs) / 1000.0);
    }

    public IosgramProfileV2OrbitController(View view) {
        hostView = view;
    }

    public void setOnGiftClickListener(OnGiftClickListener listener) {
        clickListener = listener;
    }

    public void setCurrentAccount(int account) {
        currentAccount = account;
    }

    public boolean hasGifts() {
        return orbit != null && !orbit.satellites.isEmpty();
    }

    public void setPulse(IosgramProfileV2Orbit.Pulse value) {
        pulse = value == null ? IosgramProfileV2Orbit.Pulse.SILENCE : value;
    }

    public void setNight(float value) {
        night = Math.max(0.0f, Math.min(1.0f, value));
    }

    public void onAttached() {
        attached = true;
        for (Drop drop : drops.values()) drop.attach();
    }

    public void onDetached() {
        attached = false;
        cancelTouch();
        for (Drop drop : drops.values()) drop.detach();
    }

    private static TLRPC.Document modelDocument(TL_stars.StarGift gift) {
        if (gift instanceof TL_stars.TL_starGiftUnique) {
            if (gift.attributes != null) {
                for (TLGen_StarGiftAttribute attribute : gift.attributes) {
                    if (attribute instanceof TLGen_StarGiftAttribute_starGiftAttributeModel) {
                        return ((TLGen_StarGiftAttribute_starGiftAttributeModel) attribute).document;
                    }
                }
            }
            return null;
        }
        return gift instanceof TL_stars.TL_starGift ? ((TL_stars.TL_starGift) gift).sticker : null;
    }

    private static TLRPC.Document symbolDocument(TL_stars.StarGift gift) {
        if (!(gift instanceof TL_stars.TL_starGiftUnique) || gift.attributes == null) return null;
        for (TLGen_StarGiftAttribute attribute : gift.attributes) {
            if (attribute instanceof TLGen_StarGiftAttribute_starGiftAttributePattern) {
                return ((TLGen_StarGiftAttribute_starGiftAttributePattern) attribute).document;
            }
        }
        return null;
    }

    private static int tintOf(TL_stars.StarGift gift) {
        if (gift instanceof TL_stars.TL_starGiftUnique && gift.attributes != null) {
            for (TLGen_StarGiftAttribute attribute : gift.attributes) {
                if (attribute instanceof TLGen_StarGiftAttribute_starGiftAttributeBackdrop) {
                    TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop = (TLGen_StarGiftAttribute_starGiftAttributeBackdrop) attribute;
                    int color = backdrop.center_color != 0 ? backdrop.center_color : backdrop.edge_color;
                    if (color != 0) return color | 0xFF000000;
                }
            }
        }
        // Phase 31: give ordinary TL_starGift bubbles a soft luminous glass tint instead of uniform dull grey
        // so they glow and cast gentle tinted reflections onto the avatar (matching Telegram iOS 13.5).
        if (gift != null && gift.id != 0) {
            final int[] palette = new int[]{
                0xFF64B5F6, // sky blue
                0xFFF48FB1, // soft rose
                0xFF4DD0E1, // cyan
                0xFFFFCC80, // warm amber
                0xFFB39DDB, // lavender
                0xFF80CBC4  // mint
            };
            int idx = (int) (Math.abs(gift.id ^ (gift.id >>> 17)) % palette.length);
            return androidx.core.graphics.ColorUtils.blendARGB(REGULAR_GLASS_TINT, palette[idx], 0.68f) | 0xFF000000;
        }
        return REGULAR_GLASS_TINT;
    }

    private static String idOf(TLGen_SavedStarGift saved) {
        if (saved.gift instanceof TL_stars.TL_starGiftUnique) {
            return "u" + ((TL_stars.TL_starGiftUnique) saved.gift).id;
        }
        if (saved.saved_id != 0) return "s" + saved.saved_id;
        if (saved.msg_id != 0) return "m" + saved.msg_id;
        return "g" + saved.gift.id + "_" + saved.date;
    }

    public void bindGifts(StarsController.GiftsList giftsList, long wornGiftId) {
        bindGifts(giftsList, wornGiftId, true, 6);
    }

    public void bindGifts(StarsController.GiftsList giftsList, long wornGiftId, boolean allowed, int pinLimit) {
        ArrayList<IosgramProfileV2Orbit.Candidate> candidates = new ArrayList<>();
        HashMap<String, TLGen_SavedStarGift> byId = new HashMap<>();
        if (allowed && giftsList != null && giftsList.gifts != null) {
            for (int i = 0; i < giftsList.gifts.size(); i++) {
                TLGen_SavedStarGift saved = giftsList.gifts.get(i);
                if (saved == null || saved.gift == null || saved.refunded) continue;
                TLRPC.Document model = modelDocument(saved.gift);
                Long uniqueId = saved.gift instanceof TL_stars.TL_starGiftUnique
                        ? ((TL_stars.TL_starGiftUnique) saved.gift).id : null;
                Long regularId = saved.gift instanceof TL_stars.TL_starGift ? saved.gift.id : null;
                String id = idOf(saved);
                candidates.add(new IosgramProfileV2Orbit.Candidate(id, saved.pinned_to_top,
                        saved.unsaved, uniqueId, regularId, model != null));
                if (!byId.containsKey(id)) byId.put(id, saved);
            }
        }
        int limit = Math.max(1, pinLimit);
        List<String> ids = IosgramProfileV2Orbit.selectIds(candidates, wornGiftId != 0 ? wornGiftId : null, limit);
        giftsById.clear();
        giftsById.putAll(byId);
        if (orbit == null) {
            orbit = new IosgramProfileV2Orbit.Orbit(ids);
            orbit.reduceMotion = isReduceMotion();
            orbit.setCruise(orbit.reduceMotion ? 0.0 : 0.35);
            orbit.settleCrowd();
        } else {
            orbit.setIds(ids);
        }
        for (String id : ids) {
            TLGen_SavedStarGift saved = giftsById.get(id);
            if (saved == null) continue;
            Drop existing = drops.get(id);
            if (existing == null) {
                drops.put(id, new Drop(id, saved));
            } else if (existing.modelDocId == 0) {
                TLRPC.Document model = modelDocument(saved.gift);
                if (model != null) {
                    existing.modelDocId = model.id;
                    bindDocument(existing.image, model, saved);
                }
            }
        }
        hostView.invalidate();
    }

    private static boolean isReduceMotion() {
        return !LiteMode.isEnabled(LiteMode.FLAG_ANIMATED_EMOJI_CHAT)
                || android.provider.Settings.Global.getFloat(
                        org.telegram.messenger.ApplicationLoader.applicationContext.getContentResolver(),
                        "animator_duration_scale", 1.0f) == 0.0f;
    }

    /** Advances the formation and resolves every drop's screen placement. Call once per drawn frame. */
    public void update(Environment env) {
        lastEnvironment = env;
        ordered.clear();
        if (orbit == null || orbit.satellites.isEmpty()) return;
        double dt = Math.max(0.0, Math.min(env.dt, 1.0 / 30.0));
        time += dt;
        flowPhase += dt * 0.9;
        orbit.centerX = env.centerX;
        orbit.centerY = env.centerY;
        orbit.avatarRadius = env.restAvatarRadius;
        orbit.minX = env.minX;
        orbit.minY = env.minY;
        orbit.maxX = env.maxX;
        orbit.maxY = env.maxY;
        orbit.reduceMotion = env.reduceMotion;
        orbit.setCruise(env.reduceMotion ? 0.0 : 0.35);

        List<IosgramProfileV2Orbit.Moment> moments = orbit.step(env.dt, time, pulse);
        IosgramProfileV2Orbit.gates(env.editing, env.searching, env.selecting, env.expand,
                env.expandIsRising, env.suction, env.scroll, gates);
        placementInputs.centerX = env.centerX;
        placementInputs.centerY = env.centerY;
        placementInputs.suckCenterX = env.suckCenterX;
        placementInputs.suckCenterY = env.suckCenterY;
        placementInputs.stretch = env.stretch;
        placementInputs.expand = env.expand;
        placementInputs.expandIsRising = env.expandIsRising;
        placementInputs.gates = gates;
        placementInputs.shownFade = env.shownFade;
        placementInputs.reduceMotion = env.reduceMotion;

        for (int i = 0; i < moments.size(); i++) {
            IosgramProfileV2Orbit.Moment moment = moments.get(i);
            Drop drop = drops.get(moment.id);
            if (drop == null) {
                TLGen_SavedStarGift saved = giftsById.get(moment.id);
                if (saved == null) continue;
                drop = new Drop(moment.id, saved);
                drops.put(moment.id, drop);
                if (attached) drop.attach();
            }
            drop.setRing(moment.ringIndex);
            drop.moment = moment;
            IosgramProfileV2Orbit.place(moment, drop.flight, placementInputs, dt,
                    env.clockRunning && !gates.isGone, drop.placement);
            double grow = Math.max(0.0, Math.min(moment.grow, 1.0));
            drop.sparkles.step(dt, drop.placement.x, drop.placement.y, drop.placement.radius, grow, 0.0);
            ordered.add(drop);
        }
        if (!drops.isEmpty()) {
            ArrayList<String> stale = null;
            for (Map.Entry<String, Drop> entry : drops.entrySet()) {
                if (orbit.satellite(entry.getKey()) == null) {
                    if (stale == null) stale = new ArrayList<>();
                    stale.add(entry.getKey());
                }
            }
            if (stale != null) {
                for (String id : stale) {
                    Drop drop = drops.remove(id);
                    if (drop != null) {
                        drop.detach();
                        drop.releaseAtlas();
                    }
                }
            }
        }
    }

    public boolean isInteractive() {
        return hasGifts() && gates.isInteractive;
    }

    public boolean isAnimating() {
        if (orbit == null || orbit.satellites.isEmpty() || gates.isGone) return false;
        if (pulse.on > 0.001) return true;
        return orbit.isMoving();
    }

    /** Hit test in view pixels; used to keep avatar taps from stealing a gift. */
    public boolean hitTest(float xPx, float yPx) {
        if (!isInteractive()) return false;
        float density = AndroidUtilities.density;
        return orbit.hit(xPx / density, yPx / density) != null;
    }

    /** True when the controller owns this gesture stream. */
    public boolean onTouchEvent(MotionEvent event, Environment env) {
        if (orbit == null || orbit.satellites.isEmpty()) return false;
        float density = AndroidUtilities.density;
        float x = event.getX() / density;
        float y = event.getY() / density;
        long nowMs = event.getEventTime();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                if (env != null) updateEnvironmentOnly(env);
                if (!isInteractive()) return false;
                touching = true;
                touchOnGift = orbit.hit(x, y) != null;
                if (!touchOnGift) { touching = false; return false; }
                downX = x;
                downY = y;
                downTimeMs = nowMs;
                downOrbitTime = time;
                wasDragged = false;
                obtainVelocityTracker(event);
                orbit.drag(0.0, 0.0, x, y, downOrbitTime);
                ViewParent parent = hostView.getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                hostView.invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (!touching) return false;
                obtainVelocityTracker(event);
                if (Math.hypot(x - downX, y - downY) > 8.0) wasDragged = true;
                orbit.drag(x - downX, y - downY, downX, downY, touchClockSec(nowMs));
                hostView.invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (!touching) return false;
                obtainVelocityTracker(event);
                velocityTracker.computeCurrentVelocity(1000, 8000.0f);
                double vx = velocityTracker.getXVelocity() / density;
                double vy = velocityTracker.getYVelocity() / density;
                IosgramProfileV2Orbit.TouchEvent result = orbit.release(x - downX, y - downY, vx, vy,
                        touchClockSec(nowMs), wasDragged);
                touching = false;
                recycleVelocityTracker();
                if (result != null && result.kind == IosgramProfileV2Orbit.TouchEvent.TAPPED) {
                    TLGen_SavedStarGift saved = giftsById.get(result.id);
                    if (saved != null && clickListener != null) clickListener.onGiftClick(saved);
                }
                hostView.invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                if (!touching) return false;
                cancelTouch();
                return true;
            }
            default:
                return touching;
        }
    }

    /** Horizontal drag on the empty part of the orbit band spins the whole formation (iOS spin gesture). */
    public boolean beginSpin(MotionEvent event, Environment env) {
        if (orbit == null || touching || !hasGifts()) return false;
        if (env != null) updateEnvironmentOnly(env);
        if (!isInteractive()) return false;
        float density = AndroidUtilities.density;
        downX = event.getX() / density;
        downY = event.getY() / density;
        downTimeMs = event.getEventTime();
        downOrbitTime = time;
        touching = true;
        touchOnGift = false;
        wasDragged = true;
        obtainVelocityTracker(event);
        orbit.drag(0.0, 0.0, downX, downY, downOrbitTime);
        return true;
    }

    public boolean hasTouch() {
        return touching;
    }

    public void cancelTouch() {
        if (orbit != null) orbit.cancelTouch();
        touching = false;
        recycleVelocityTracker();
    }

    private void updateEnvironmentOnly(Environment env) {
        if (orbit == null) return;
        orbit.centerX = env.centerX;
        orbit.centerY = env.centerY;
        orbit.avatarRadius = env.restAvatarRadius;
        orbit.minX = env.minX;
        orbit.minY = env.minY;
        orbit.maxX = env.maxX;
        orbit.maxY = env.maxY;
        IosgramProfileV2Orbit.gates(env.editing, env.searching, env.selecting, env.expand,
                env.expandIsRising, env.suction, env.scroll, gates);
    }

    private void obtainVelocityTracker(MotionEvent event) {
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
        velocityTracker.addMovement(event);
    }

    private void recycleVelocityTracker() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }

    /** iOS clubLights: x, y, radius * alpha, r, g, b, glow (backdrop view pixels here). */
    public void fillClubDrops(IosgramProfileV2Effects.HeaderBackdropView backdrop) {
        if (backdrop == null) return;
        float density = AndroidUtilities.density;
        int out = 0;
        for (int i = 0; i < ordered.size() && out < 8; i++) {
            Drop drop = ordered.get(i);
            IosgramProfileV2Orbit.Placement p = drop.placement;
            if (p.alpha <= 0.01 || p.radius <= 0.5) continue;
            int k = out * 4;
            clubPosBuf[k] = (float) (p.x * density);
            clubPosBuf[k + 1] = (float) (p.y * density);
            clubPosBuf[k + 2] = (float) (p.radius * p.alpha * density);
            clubPosBuf[k + 3] = (float) Math.min(drop.moment.glow, 1.4);
            clubTintBuf[k] = Color.red(drop.tint) / 255.0f;
            clubTintBuf[k + 1] = Color.green(drop.tint) / 255.0f;
            clubTintBuf[k + 2] = Color.blue(drop.tint) / 255.0f;
            clubTintBuf[k + 3] = 0.0f;
            out++;
        }
        backdrop.setClubGiftDrops(out, clubPosBuf, clubTintBuf);
    }

    public void draw(Canvas canvas, boolean front) {
        prepareResources();
        for (int i = 0; i < ordered.size(); i++) {
            Drop drop = ordered.get(i);
            if (drop.placement.isFront != front) continue;
            drawDrop(canvas, drop);
        }
    }

    /** Coloured arcs the drops cast on the avatar's glass rim (profileGiftLightFragment + <API33 fallback). */
    public void drawAvatarLight(Canvas canvas, double cxDp, double cyDp, double radiusDp, double cornerFraction) {
        if (radiusDp <= 0.5 || ordered.isEmpty()) return;
        ensureShaders();
        float density = AndroidUtilities.density;
        int count = 0;
        for (int i = 0; i < ordered.size() && count < 8; i++) {
            Drop drop = ordered.get(i);
            IosgramProfileV2Orbit.Placement p = drop.placement;
            if (!Double.isFinite(p.x) || !Double.isFinite(p.y) || !Double.isFinite(p.radius)
                    || p.alpha <= 0.01 || p.radius <= 0.5) continue;
            int k = count * 7;
            lightBuffer[k] = (float) (p.x - cxDp);
            lightBuffer[k + 1] = (float) (p.y - cyDp);
            lightBuffer[k + 2] = (float) p.radius;
            lightBuffer[k + 3] = Color.red(drop.tint) / 255.0f;
            lightBuffer[k + 4] = Color.green(drop.tint) / 255.0f;
            lightBuffer[k + 5] = Color.blue(drop.tint) / 255.0f;
            double rimWeight = (drop.isUnique ? 1.25 : 0.78) * (p.isFront ? 1.0 : 0.55);
            double musicBoost = 0.42 + 0.58 * night;
            lightBuffer[k + 6] = (float) (p.alpha * rimWeight * Math.min(drop.moment.glow + musicBoost, 1.55));
            count++;
        }
        if (count == 0) return;
        float cx = (float) (cxDp * density), cy = (float) (cyDp * density), r = (float) (radiusDp * density);
        boolean circle = cornerFraction >= 0.49;
        if (lightShader != null && Build.VERSION.SDK_INT >= 33) {
            try {
                android.graphics.RuntimeShader shader = (android.graphics.RuntimeShader) lightShader;
                shader.setFloatUniform("uScale", density);
                shader.setFloatUniform("uHalfSize", (float) radiusDp, (float) radiusDp);
                shader.setFloatUniform("uCorner", (float) (radiusDp * 2.0 * cornerFraction));
                shader.setFloatUniform("uIsCircle", circle ? 1.0f : 0.0f);
                shader.setIntUniform("uDropCount", count);
                shader.setFloatUniform("uDrops", lightBuffer);
                lightPaint.setShader(shader);
                lightPaint.setAlpha(135);
                lightPaint.setBlendMode(BlendMode.PLUS);
                int save = canvas.save();
                canvas.translate(cx, cy);
                clipPath.reset();
                clipPath.addRoundRect(-r, -r, r, r,
                        (float) (r * 2.0 * cornerFraction), (float) (r * 2.0 * cornerFraction), Path.Direction.CW);
                canvas.clipPath(clipPath);
                canvas.drawRect(-r - density * 4, -r - density * 4, r + density * 4, r + density * 4, lightPaint);
                canvas.restoreToCount(save);
                lightPaint.setAlpha(255);
                lightPaint.setShader(null);
                lightPaint.setBlendMode(null);
                return;
            } catch (Throwable ignore) {
                lightShader = null;
                lightPaint.setShader(null);
            }
        }
        // Fallback additive radial rim glow for API < 33 or devices where RuntimeShader failed.
        int save = canvas.save();
        canvas.translate(cx, cy);
        clipPath.reset();
        clipPath.addRoundRect(-r, -r, r, r,
                (float) (r * 2.0 * cornerFraction), (float) (r * 2.0 * cornerFraction), Path.Direction.CW);
        canvas.clipPath(clipPath);
        lightPaint.setXfermode(addXfermode);
        lightPaint.setShader(unitRimGradient);
        final float rimR = r * 0.85f;
        for (int i = 0; i < count && i < 8; i++) {
            int k = i * 7;
            float dx = lightBuffer[k] * density;
            float dy = lightBuffer[k + 1] * density;
            float dist = (float) Math.hypot(dx, dy);
            if (dist < 1f || dist > r * 4.0f) continue;
            float intensity = Math.max(0f, Math.min(1f, lightBuffer[k + 6] * (1.0f - dist / (r * 4.4f))));
            if (intensity < 0.03f) continue;
            float edgeX = (dx / dist) * r;
            float edgeY = (dy / dist) * r;
            int rgb = Color.rgb(
                    Math.round(Math.max(0f, Math.min(1f, lightBuffer[k + 3])) * 255f),
                    Math.round(Math.max(0f, Math.min(1f, lightBuffer[k + 4])) * 255f),
                    Math.round(Math.max(0f, Math.min(1f, lightBuffer[k + 5])) * 255f));
            if (rimFilters[i] == null || rimFilterColors[i] != rgb) {
                rimFilterColors[i] = rgb;
                rimFilters[i] = new android.graphics.PorterDuffColorFilter(rgb, android.graphics.PorterDuff.Mode.SRC_IN);
            }
            rimMatrix.setScale(rimR, rimR);
            rimMatrix.postTranslate(edgeX, edgeY);
            unitRimGradient.setLocalMatrix(rimMatrix);
            lightPaint.setColorFilter(rimFilters[i]);
            lightPaint.setAlpha(Math.round(intensity * 52f));
            canvas.drawCircle(edgeX, edgeY, rimR, lightPaint);
        }
        lightPaint.setAlpha(255);
        lightPaint.setColorFilter(null);
        lightPaint.setShader(null);
        lightPaint.setXfermode(null);
        canvas.restoreToCount(save);
    }

    private void drawDrop(Canvas canvas, Drop drop) {
        IosgramProfileV2Orbit.Placement p = drop.placement;
        if (!Double.isFinite(p.x) || !Double.isFinite(p.y) || !Double.isFinite(p.radius)
                || !Double.isFinite(p.alpha) || p.alpha < 0.01 || p.radius < 0.5
                || p.radius > 400.0 || drop.moment == null) return;
        ensureShaders();
        float density = AndroidUtilities.density;
        IosgramProfileV2Orbit.Moment m = drop.moment;
        IosgramProfileV2Orbit.Surface surface = drop.surface;
        double grow = Math.max(0.0, Math.min(m.grow, 1.0));
        float visualFactor = drop.isUnique ? 1.0f : 0.88f;
        float scale = (float) (p.radius / surface.radius) * visualFactor;
        float sidePx = (float) (surface.side * density);
        float half = sidePx * 0.5f;

        // Keep foreground drops at full visibility in front of the avatar (rear drops are occluded naturally
        // by drawing front=false before drawAvatarAndPhoto; title & status still render above front=true).
        final double drawAlpha = p.alpha;
        int alphaByte = Math.max(0, Math.min(255, Math.round((float) (drawAlpha * 255.0))));
        int glassAlphaByte = Math.max(0, Math.min(255, Math.round((float) (drawAlpha * (drop.isUnique ? 1.0 : (0.52 + 0.48 * grow)) * 255.0))));

        IosgramProfileV2Orbit.surfacePull(m.pullWidth, m.pullHeight, p.radius, surface.radius, pullScratch);
        int save = canvas.save();
        canvas.translate((float) (p.x * density), (float) (p.y * density));
        canvas.scale(scale, scale);

        boolean shader = Build.VERSION.SDK_INT >= 33 && bodyShader != null && frontShader != null
                && LiteMode.isEnabled(LiteMode.FLAG_ANIMATED_EMOJI_CHAT);
        if (shader) {
            updateDropUniforms(drop, surface, grow);
            shaderPaint.setAlpha(glassAlphaByte);
            shaderPaint.setShader((Shader) bodyShader);
            canvas.drawRect(-half, -half, half, half, shaderPaint);
            shaderPaint.setShader(null);
        } else {
            float radiusPx = (float) (surface.radius * density);
            if (drop.fallbackGradient == null || Math.abs(drop.fallbackRadiusPx - radiusPx) > 0.5f) {
                drop.fallbackRadiusPx = radiusPx;
                int c0 = (drop.tint & 0x00FFFFFF) | (drop.isUnique ? 0x59000000 : 0x26000000);
                int c1 = (drop.tint & 0x00FFFFFF) | (drop.isUnique ? 0x73000000 : 0x3D000000);
                drop.fallbackGradient = new RadialGradient(0, 0, Math.max(1.0f, radiusPx),
                        new int[]{c0, c1, 0},
                        new float[]{0.0f, 0.88f, 1.0f}, Shader.TileMode.CLAMP);
            }
            fallbackPaint.setShader(drop.fallbackGradient);
            fallbackPaint.setAlpha(glassAlphaByte);
            canvas.drawCircle(0, 0, radiusPx * 1.1f, fallbackPaint);
            fallbackPaint.setShader(null);
        }

        // The gift's model floats at 0.45 of the pull, sways +/-5 degrees, and plays only while held.
        float shown = (float) (surface.radius * (drop.isUnique ? 0.95 : 1.04) * (1.0 + 0.2 * grow) * density);
        double angle = Math.toRadians(5.0) * Math.sin(time * 0.5);
        float shiftX = (float) (surface.radius * 0.07 * Math.sin(time * 0.43) * density);
        float shiftY = (float) (surface.radius * (0.06 * Math.sin(time * 0.61 + 1.0)
                + 0.03 * Math.sin(time * 1.1)) * density);
        float stickerCx = (float) (pullScratch.dx * 0.45 * density) + shiftX;
        float stickerCy = (float) (pullScratch.dy * 0.45 * density) + shiftY;
        updateStickerPlayback(drop, m.isPlaying);
        drop.image.setAlpha((float) drawAlpha);
        canvas.save();
        canvas.rotate((float) Math.toDegrees(angle), stickerCx, stickerCy);
        drop.image.setImageCoords(stickerCx - shown * 0.5f, stickerCy - shown * 0.5f, shown, shown);
        drop.image.draw(canvas);
        canvas.restore();

        if (shader) {
            shaderPaint.setAlpha(alphaByte);
            shaderPaint.setShader((Shader) frontShader);
            canvas.drawRect(-half, -half, half, half, shaderPaint);
            shaderPaint.setShader(null);
        } else {
            fallbackPaint.setStyle(Paint.Style.STROKE);
            fallbackPaint.setStrokeWidth(Math.max(1.0f, density * 1.4f));
            fallbackPaint.setColor(0x40FFFFFF);
            fallbackPaint.setAlpha(Math.round((float) (drawAlpha * 64.0)));
            canvas.drawCircle(0, 0, (float) (surface.radius * density) - fallbackPaint.getStrokeWidth(), fallbackPaint);
            fallbackPaint.setStyle(Paint.Style.FILL);
        }
        canvas.restoreToCount(save);
    }

    private void updateStickerPlayback(Drop drop, boolean playing) {
        if (playing) {
            if (!drop.playing) {
                drop.image.setAllowStartLottieAnimation(true);
                drop.image.setAutoRepeat(0);
                RLottieDrawable lottie = drop.image.getLottieAnimation();
                if (lottie != null) {
                    lottie.setAutoRepeat(0);
                    lottie.restart();
                }
            }
            drop.releasedAt = -1.0;
        } else if (drop.playing) {
            drop.releasedAt = time;
        } else if (drop.releasedAt >= 0.0 && time - drop.releasedAt > 4.0) {
            drop.releasedAt = -1.0;
            RLottieDrawable lottie = drop.image.getLottieAnimation();
            if (lottie != null) {
                lottie.stop();
                if (lottie.getFramesCount() > 1) {
                    lottie.setCurrentFrame(0, false);
                }
            }
            drop.image.setAllowStartLottieAnimation(false);
            drop.image.setAllowDecodeSingleFrame(true);
        }
        drop.playing = playing;
    }

    private void updateDropUniforms(Drop drop, IosgramProfileV2Orbit.Surface surface, double grow) {
        IosgramProfileV2Orbit.Moment m = drop.moment;
        float density = AndroidUtilities.density;
        float[] packed = drop.sparkles.packed(surface.radius, time, grow, m.beat);
        int starFloats = Math.min(packed.length, starBuffer.length);
        System.arraycopy(packed, 0, starBuffer, 0, starFloats);
        float wobble = (float) (1.05 * (1.0 - 0.45 * grow) * m.liquid);
        float dim = (float) (0.08 * Math.max(0.0, Math.min(-m.z / 100.0, 1.0)));
        float baseFill = drop.isUnique ? 1.0f : 0.64f;
        float fill = (float) (baseFill + Math.max(0.0, Math.min(m.grow, 1.2)));
        float glow = (float) (Math.min(m.glow, 1.4) * (1.0 + 1.3 * night) + 0.25 * night);
        float hasIcon = drop.atlasShader != null ? 1.0f : 0.0f;
        BitmapShader icon = drop.atlasShader != null ? drop.atlasShader : emptyShader();
        for (int pass = 0; pass < 2; pass++) {
            android.graphics.RuntimeShader shader = (android.graphics.RuntimeShader) (pass == 0 ? bodyShader : frontShader);
            shader.setFloatUniform("uScale", density);
            shader.setFloatUniform("uRadius", (float) Math.max(surface.radius, 0.5));
            shader.setFloatUniform("uMotion", (float) (time % 3600.0), (float) (flowPhase % 3600.0), wobble, dim);
            shader.setFloatUniform("uPullSquash", (float) pullScratch.dx, (float) pullScratch.dy,
                    (float) m.squashWidth, (float) m.squashHeight);
            shader.setFloatUniform("uTint", Color.red(drop.tint) / 255.0f,
                    Color.green(drop.tint) / 255.0f, Color.blue(drop.tint) / 255.0f, fill);
            shader.setFloatUniform("uExtra", glow, hasIcon);
            shader.setIntUniform("uPass", pass);
            shader.setIntUniform("uStarFloats", starFloats);
            shader.setFloatUniform("uStars", starBuffer);
            shader.setInputShader("uIcon", icon);
        }
    }

    private BitmapShader emptyShader() {
        if (emptyIconShader == null) {
            emptyIconBitmap = Bitmap.createBitmap(118, 64, Bitmap.Config.ARGB_8888);
            emptyIconShader = new BitmapShader(emptyIconBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        }
        return emptyIconShader;
    }

    private void ensureShaders() {
        if (shadersTried || Build.VERSION.SDK_INT < 33) return;
        shadersTried = true;
        try {
            String dropSource = readRaw(R.raw.ios_profile_gift_drop);
            bodyShader = new android.graphics.RuntimeShader(dropSource);
            frontShader = new android.graphics.RuntimeShader(dropSource);
            lightShader = new android.graphics.RuntimeShader(readRaw(R.raw.ios_profile_gift_light));
        } catch (Throwable ignore) {
            bodyShader = null;
            frontShader = null;
            lightShader = null;
        }
    }

    private String readRaw(int id) throws Exception {
        try (InputStream input = hostView.getResources().openRawResource(id)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[2048];
            int read;
            while ((read = input.read(buffer)) > 0) bytes.write(buffer, 0, read);
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private final class Drop {
        final String id;
        final TLGen_SavedStarGift gift;
        final boolean isUnique;
        final int tint;
        final ImageReceiver image;
        final ImageReceiver symbolImage;
        final IosgramProfileV2Orbit.Sparkles sparkles = new IosgramProfileV2Orbit.Sparkles();
        final IosgramProfileV2Orbit.Flight[] flight = new IosgramProfileV2Orbit.Flight[1];
        final IosgramProfileV2Orbit.Placement placement = new IosgramProfileV2Orbit.Placement();
        IosgramProfileV2Orbit.Moment moment;
        IosgramProfileV2Orbit.Surface surface;
        int ringIndex = -1;
        boolean playing;
        double releasedAt = -1.0;
        Bitmap atlasBitmap;
        BitmapShader atlasShader;
        RadialGradient fallbackGradient;
        float fallbackRadiusPx = -1.0f;
        boolean attachedToWindow;
        long modelDocId;

        Drop(String id, TLGen_SavedStarGift gift) {
            this.id = id;
            this.gift = gift;
            this.isUnique = gift.gift instanceof TL_stars.TL_starGiftUnique;
            this.tint = tintOf(gift.gift);
            TLRPC.Document model = modelDocument(gift.gift);
            TLRPC.Document symbol = symbolDocument(gift.gift);
            this.modelDocId = model != null ? model.id : 0L;
            image = new ImageReceiver(hostView);
            image.setAllowStartLottieAnimation(false);
            // Always decode the first frame of TGS/WebM gift stickers immediately so bubbles never float empty until tapped.
            image.setAllowDecodeSingleFrame(true);
            image.setAutoRepeat(0);
            bindDocument(image, model, gift);
            if (symbol != null) {
                symbolImage = new ImageReceiver(hostView);
                symbolImage.setAllowStartLottieAnimation(false);
                symbolImage.setAllowDecodeSingleFrame(true);
                symbolImage.setAutoRepeat(0);
                bindDocument(symbolImage, symbol, gift);
            } else {
                symbolImage = null;
            }
            setRing(orbit != null && orbit.satellite(id) != null ? orbit.satellite(id).ringIndex : 0);
            if (attached) attach();
        }

        void setRing(int ring) {
            if (ringIndex == ring && surface != null) return;
            ringIndex = ring;
            surface = IosgramProfileV2Orbit.surface(ring);
        }

        void attach() {
            if (attachedToWindow) return;
            attachedToWindow = true;
            image.onAttachedToWindow();
            if (symbolImage != null) symbolImage.onAttachedToWindow();
        }

        void detach() {
            if (!attachedToWindow) return;
            attachedToWindow = false;
            image.onDetachedFromWindow();
            if (symbolImage != null) symbolImage.onDetachedFromWindow();
        }

        void releaseAtlas() {
            atlasShader = null;
            if (atlasBitmap != null) {
                atlasBitmap.recycle();
                atlasBitmap = null;
            }
            fallbackGradient = null;
        }
    }

    private void bindDocument(ImageReceiver receiver, TLRPC.Document document, Object parent) {
        receiver.setCurrentAccount(currentAccount);
        receiver.setAspectFit(true);
        receiver.setInvalidateAll(true);
        receiver.setFileLoadingPriority(FileLoader.PRIORITY_HIGH);
        SvgHelper.SvgDrawable svgThumb = document != null
                ? DocumentObject.getSvgThumb(document, Theme.key_windowBackgroundGray, 0.3f) : null;
        TLRPC.PhotoSize thumb = document != null
                ? FileLoader.getClosestPhotoSizeWithSize(document.thumbs, AndroidUtilities.dp(96)) : null;
        receiver.setImage(ImageLocation.getForDocument(document), "96_96_nolimit",
                thumb != null ? ImageLocation.getForDocument(thumb, document) : null, "96_96",
                svgThumb, 0L, (String) null, parent, 0);
    }

    /** Builds the 118x64 white symbol mip atlas once the pattern sticker has loaded (ProfileGiftSymbolAtlas). */
    private void maybeBuildAtlas(Drop drop) {
        if (drop.atlasShader != null || drop.symbolImage == null || !drop.symbolImage.hasBitmapImage()) return;
        Bitmap bitmap = Bitmap.createBitmap(118, 64, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        PorterDuffColorFilter white = new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN);
        drop.symbolImage.setColorFilter(white);
        drop.symbolImage.setAlpha(1.0f);
        drop.symbolImage.setImageCoords(0, 0, 64, 64);
        drop.symbolImage.draw(canvas);
        drop.symbolImage.setImageCoords(66, 0, 32, 32);
        drop.symbolImage.draw(canvas);
        drop.symbolImage.setImageCoords(100, 0, 16, 16);
        drop.symbolImage.draw(canvas);
        drop.atlasBitmap = bitmap;
        drop.atlasShader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        drop.symbolImage.clearImage();
    }

    /** Called from draw so atlas creation stays on the UI thread. */
    public void prepareResources() {
        for (Drop drop : drops.values()) {
            if (attached && !drop.attachedToWindow) drop.attach();
            maybeBuildAtlas(drop);
        }
    }
}
